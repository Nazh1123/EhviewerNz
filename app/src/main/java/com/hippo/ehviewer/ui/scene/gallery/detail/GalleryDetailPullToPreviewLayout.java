/*
 * Copyright 2026 Hippo Seven
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.hippo.ehviewer.ui.scene.gallery.detail;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.hippo.ehviewer.R;

import java.util.function.BooleanSupplier;

/**
 * Lets the detail content be pulled past its bottom. The content follows the finger with
 * growing resistance and reveals a hint; releasing past the threshold opens the previews,
 * releasing short of it bounces the content back.
 *
 * <p>The scroll view hands over the travel it cannot use through nested scrolling, so one
 * gesture can scroll to the bottom and carry on into the pull. Content too short to scroll
 * never takes the gesture from a clickable child, so that case is intercepted here.
 */
public final class GalleryDetailPullToPreviewLayout extends FrameLayout {

    public interface OnPullToPreviewListener {
        void onPullToPreview();
    }

    private static final float THRESHOLD_DP = 84f;
    private static final float MAX_OFFSET_DP = 160f;
    private static final float HYSTERESIS_DP = 8f;
    /** Opening previews already shown in full gains little, so it takes a longer pull. */
    static final float ALL_PREVIEWS_DISPLAYED_SCALE = 1.5f;
    private static final long ICON_ROTATION_DURATION = 150L;
    private static final long BOUNCE_MIN_DURATION = 180L;
    private static final long BOUNCE_EXTRA_DURATION = 120L;

    private final GalleryDetailPullToPreview mPull;
    private final int mTouchSlop;
    private final View mIndicator;
    private final ImageView mIcon;
    private final TextView mText;

    private BooleanSupplier mCanPull = () -> true;
    private BooleanSupplier mAllPreviewsDisplayed = () -> false;
    @Nullable
    private OnPullToPreviewListener mListener;
    @Nullable
    private ValueAnimator mBounceAnimator;

    private boolean mTouching;
    private boolean mPullAllowed;
    /** Keeps the hint as it was released while the content bounces back. */
    private boolean mReleasing;
    private boolean mShownArmed;

    // Pull taken over here because the content cannot scroll.
    private boolean mDirectPull;
    private int mActivePointerId = MotionEvent.INVALID_POINTER_ID;
    private float mDownX;
    private float mDownY;
    private float mLastY;

    public GalleryDetailPullToPreviewLayout(Context context) {
        this(context, null);
    }

    public GalleryDetailPullToPreviewLayout(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        float density = getResources().getDisplayMetrics().density;
        mPull = new GalleryDetailPullToPreview(
                THRESHOLD_DP * density, MAX_OFFSET_DP * density, HYSTERESIS_DP * density);
        mTouchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        mIndicator = LayoutInflater.from(context)
                .inflate(R.layout.gallery_detail_pull_to_preview_indicator, this, false);
        mIcon = mIndicator.findViewById(R.id.pull_to_preview_icon);
        mText = mIndicator.findViewById(R.id.pull_to_preview_text);
        // Index 0 keeps the hint behind the content added from the layout file.
        addView(mIndicator, 0);
    }

    public void setOnPullToPreviewListener(@Nullable OnPullToPreviewListener listener) {
        mListener = listener;
    }

    /** Whether a new pull may start; checked when a gesture begins. */
    public void setCanPullSupplier(@Nullable BooleanSupplier supplier) {
        mCanPull = supplier != null ? supplier : () -> true;
    }

    public void setAllPreviewsDisplayedSupplier(@Nullable BooleanSupplier supplier) {
        mAllPreviewsDisplayed = supplier != null ? supplier : () -> false;
    }

    /** Drops any pull or bounce at once, without opening the previews. */
    public void reset() {
        cancelBounce();
        mPull.reset();
        mDirectPull = false;
        applyOffset();
    }

    float getPullOffset() {
        return mPull.offset();
    }

    float getPullThreshold() {
        return mPull.threshold();
    }

    boolean isPullArmed() {
        return mPull.isArmed();
    }

    @Nullable
    private View getTarget() {
        for (int i = 0, n = getChildCount(); i < n; i++) {
            View child = getChildAt(i);
            if (child != mIndicator) return child;
        }
        return null;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            startGesture();
        }
        boolean handled = super.dispatchTouchEvent(ev);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            mTouching = false;
            finishPull(action == MotionEvent.ACTION_CANCEL);
        }
        return handled;
    }

    private void startGesture() {
        mTouching = true;
        mDirectPull = false;
        // A new touch catches the content where the bounce left it.
        cancelBounce();
        mPullAllowed = isEnabled() && mCanPull.getAsBoolean();
        if (!mPull.isPulled()) {
            mPull.setScale(mAllPreviewsDisplayed.getAsBoolean() ? ALL_PREVIEWS_DISPLAYED_SCALE : 1f);
        }
        applyOffset();
    }

    private void finishPull(boolean cancelled) {
        mDirectPull = false;
        mActivePointerId = MotionEvent.INVALID_POINTER_ID;
        if (!mPull.isPulled()) {
            mPull.reset();
            applyOffset();
            return;
        }
        boolean open = mPull.release() && !cancelled;
        bounceBack();
        if (open && mListener != null) {
            mListener.onPullToPreview();
        }
    }

    private void bounceBack() {
        cancelBounce();
        mReleasing = true;
        float start = mPull.offset();
        ValueAnimator animator = ValueAnimator.ofFloat(start, 0f);
        animator.setDuration(BOUNCE_MIN_DURATION
                + (long) (BOUNCE_EXTRA_DURATION * Math.min(1f, start / mPull.maxOffset())));
        animator.setInterpolator(new DecelerateInterpolator(1.5f));
        animator.addUpdateListener(animation -> {
            mPull.setOffset((float) animation.getAnimatedValue());
            applyOffset();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (mBounceAnimator != animation) return;
                mBounceAnimator = null;
                mReleasing = false;
                mPull.reset();
                applyOffset();
            }
        });
        mBounceAnimator = animator;
        animator.start();
    }

    private void cancelBounce() {
        ValueAnimator animator = mBounceAnimator;
        mBounceAnimator = null;
        if (animator != null) animator.cancel();
        mReleasing = false;
    }

    private void applyOffset() {
        float offset = mPull.offset();
        View target = getTarget();
        if (target != null) target.setTranslationY(-offset);

        if (offset <= 0f) {
            mIndicator.setVisibility(INVISIBLE);
            mIcon.animate().cancel();
            mIcon.setRotation(0f);
            mText.setText(R.string.gallery_detail_pull_to_preview);
            mShownArmed = false;
            return;
        }
        mIndicator.setVisibility(VISIBLE);
        // Ride under the content's bottom edge, then stay centred in the gap once it fits.
        int height = mIndicator.getHeight();
        mIndicator.setTranslationY(offset < height ? height - offset : (height - offset) / 2f);
        mIndicator.setAlpha(mPull.progress());
        if (!mReleasing) showArmed(mPull.isArmed());
    }

    private void showArmed(boolean armed) {
        if (armed == mShownArmed) return;
        mShownArmed = armed;
        mText.setText(armed
                ? R.string.gallery_detail_release_to_preview
                : R.string.gallery_detail_pull_to_preview);
        mIcon.animate().rotation(armed ? 180f : 0f).setDuration(ICON_ROTATION_DURATION).start();
    }

    // Nested scrolling from the detail scroll view.

    @Override
    public boolean onStartNestedScroll(View child, View target, int nestedScrollAxes) {
        return (nestedScrollAxes & SCROLL_AXIS_VERTICAL) != 0 && target == getTarget()
                && (mPullAllowed || mPull.isPulled());
    }

    @Override
    public void onNestedPreScroll(View target, int dx, int dy, int[] consumed) {
        // Moving back toward the content first gives back the pull.
        if (dy < 0 && mPull.isPulled() && !mReleasing) {
            consumed[1] = Math.round(mPull.pull(dy));
            applyOffset();
        }
    }

    @Override
    public void onNestedScroll(View target, int dxConsumed, int dyConsumed,
                               int dxUnconsumed, int dyUnconsumed) {
        // Flings never reach here from ScrollView; only a dragging finger pulls.
        if (dyUnconsumed > 0 && mTouching && mPullAllowed && !mReleasing) {
            mPull.pull(dyUnconsumed);
            applyOffset();
        }
    }

    @Override
    public boolean onNestedPreFling(View target, float velocityX, float velocityY) {
        // The release decides what happens to a pulled content; it must not fling as well.
        return mPull.isPulled();
    }

    @Override
    public boolean onNestedFling(View target, float velocityX, float velocityY, boolean consumed) {
        return false;
    }

    // Pull on content too short to scroll.

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mActivePointerId = ev.getPointerId(0);
                mDownX = ev.getX();
                mDownY = ev.getY();
                break;
            case MotionEvent.ACTION_MOVE: {
                if (mDirectPull || !mPullAllowed || mReleasing || targetCanScroll()) break;
                int index = ev.findPointerIndex(mActivePointerId);
                if (index < 0) break;
                float up = mDownY - ev.getY(index);
                float sideways = Math.abs(ev.getX(index) - mDownX);
                if (up > mTouchSlop && up > sideways) {
                    mDirectPull = true;
                    mLastY = ev.getY(index);
                }
                break;
            }
            case MotionEvent.ACTION_POINTER_UP:
                onSecondaryPointerUp(ev);
                break;
            default:
                break;
        }
        return mDirectPull;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!mDirectPull) return false;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: {
                int index = ev.findPointerIndex(mActivePointerId);
                if (index < 0) break;
                float y = ev.getY(index);
                mPull.pull(mLastY - y);
                mLastY = y;
                applyOffset();
                break;
            }
            case MotionEvent.ACTION_POINTER_DOWN: {
                int index = ev.getActionIndex();
                mActivePointerId = ev.getPointerId(index);
                mLastY = ev.getY(index);
                break;
            }
            case MotionEvent.ACTION_POINTER_UP:
                onSecondaryPointerUp(ev);
                break;
            default:
                break;
        }
        return true;
    }

    private boolean targetCanScroll() {
        View target = getTarget();
        return target != null
                && (target.canScrollVertically(1) || target.canScrollVertically(-1));
    }

    private void onSecondaryPointerUp(MotionEvent ev) {
        int index = ev.getActionIndex();
        if (ev.getPointerId(index) != mActivePointerId) return;
        int newIndex = index == 0 ? 1 : 0;
        mActivePointerId = ev.getPointerId(newIndex);
        mLastY = ev.getY(newIndex);
    }

    @Override
    protected void onDetachedFromWindow() {
        reset();
        super.onDetachedFromWindow();
    }
}
