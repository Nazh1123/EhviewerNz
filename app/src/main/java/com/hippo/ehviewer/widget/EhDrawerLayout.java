/*
 * Copyright 2016 Hippo Seven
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

package com.hippo.ehviewer.widget;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.os.Build;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import androidx.annotation.Nullable;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.view.ViewCompat;
import com.google.android.material.snackbar.Snackbar;
import com.hippo.drawerlayout.DrawerLayout;
import com.hippo.ehviewer.R;
import com.hippo.lib.yorozuya.AnimationUtils;
import java.util.ArrayList;
import java.util.List;

@CoordinatorLayout.DefaultBehavior(EhDrawerLayout.Behavior.class)
public class EhDrawerLayout extends DrawerLayout {

    private static final float OPEN_GESTURE_DIRECTION_RATIO = 1.2f;
    private static final float PUSH_COMMIT_FRACTION = 0.4f;
    private static final int PUSH_MAX_ANIMATION_MS = 250;

    /** Lets a leftward drag over the open right drawer pull in a full page panel. */
    public interface RightDrawerPushCallback {
        /** Returns the panel that follows the drag, or null when the open drawer has no such page. */
        @Nullable
        View onCreateRightDrawerPushPanel(ViewGroup parent);

        /**
         * The panel now covers the layout. Return true when a destination takes over; it must
         * call {@link #closeRightDrawerImmediately()} once shown. False slides the panel back.
         */
        boolean onRightDrawerPushCommitted();
    }

    private final int mTouchSlop;
    private final int mMinFlingVelocity;
    private float mGestureStartX;
    private float mGestureStartY;
    private List<View> mAboveSnackViewList;

    @Nullable
    private RightDrawerPushCallback mPushCallback;
    private boolean mPushCandidate;
    private boolean mPushing;
    private boolean mPushCommitted;
    private float mPushDownX;
    private float mPushDownY;
    @Nullable
    private View mPushPanel;
    @Nullable
    private VelocityTracker mPushVelocity;
    @Nullable
    private ValueAnimator mPushAnimator;

    public EhDrawerLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        mTouchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        mMinFlingVelocity = ViewConfiguration.get(context).getScaledMinimumFlingVelocity() * 4;
    }

    public EhDrawerLayout(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        mTouchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        mMinFlingVelocity = ViewConfiguration.get(context).getScaledMinimumFlingVelocity() * 4;
    }

    public void setRightDrawerPushCallback(@Nullable RightDrawerPushCallback callback) {
        mPushCallback = callback;
    }

    /** Whether a pushed page panel is shown or still settling. */
    public boolean hasRightDrawerPushPanel() {
        return mPushPanel != null;
    }

    /** Remove the completed transition shell when its destination scene takes over. */
    public void closeRightDrawerImmediately() {
        View drawer = findViewById(R.id.right_drawer);
        if (drawer != null && isDrawerOpen(drawer)) {
            // At the closed position the existing closeDrawer updates state without animating.
            drawer.offsetLeftAndRight(getWidth() - drawer.getLeft());
            closeDrawer(drawer);
        }
        removePushPanel();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (mPushAnimator != null || mPushCommitted) {
            // The panel is settling or handing over; the layout below must not react meanwhile.
            return true;
        }
        if (mPushing) {
            handlePushTouch(event);
            return true;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mPushDownX = event.getX();
                mPushDownY = event.getY();
                mPushCandidate = mPushCallback != null && isRightDrawerSettledOpen();
                break;
            case MotionEvent.ACTION_MOVE:
                if (!mPushCandidate) break;
                float leftward = mPushDownX - event.getX();
                float vertical = Math.abs(event.getY() - mPushDownY);
                if (-leftward > mTouchSlop || (vertical > mTouchSlop && vertical >= leftward)) {
                    mPushCandidate = false;
                } else if (leftward > mTouchSlop
                        && leftward > vertical * OPEN_GESTURE_DIRECTION_RATIO) {
                    mPushCandidate = false;
                    if (startPush(event)) return true;
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                mPushCandidate = false;
                break;
        }
        return super.dispatchTouchEvent(event);
    }

    private boolean isRightDrawerSettledOpen() {
        View drawer = findViewById(R.id.right_drawer);
        return drawer != null && isDrawerOpen(drawer)
                && drawer.getLeft() + drawer.getWidth() <= getWidth();
    }

    private boolean startPush(MotionEvent event) {
        RightDrawerPushCallback callback = mPushCallback;
        View drawer = findViewById(R.id.right_drawer);
        if (callback == null || drawer == null || getWidth() <= 0) return false;
        View panel = callback.onCreateRightDrawerPushPanel(this);
        if (panel == null) return false;

        // Release the drawer and its children without the tap-outside close: the cancel lands
        // inside the open drawer, where the base layout keeps it open.
        MotionEvent cancel = MotionEvent.obtain(event);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        cancel.setLocation(drawer.getLeft() + drawer.getWidth() / 2f,
                drawer.getTop() + drawer.getHeight() / 2f);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();

        int width = getWidth();
        int top = drawer.getTop();
        int bottom = drawer.getBottom();
        panel.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(bottom - top, MeasureSpec.EXACTLY));
        panel.layout(0, top, width, bottom);
        panel.setTranslationX(width);
        // In the black theme its left edge, which leads it over the content, gets the drawer outline.
        DrawerOutline outline = DrawerOutline.from(getContext());
        if (outline != null && panel.getForeground() == null) {
            panel.setForeground(outline.newLeftEdgeDrawable());
        }
        getOverlay().add(panel);
        mPushPanel = panel;
        mPushing = true;
        mPushVelocity = VelocityTracker.obtain();
        handlePushTouch(event);
        return true;
    }

    private void handlePushTouch(MotionEvent event) {
        View panel = mPushPanel;
        if (panel == null) {
            mPushing = false;
            return;
        }
        if (mPushVelocity != null) mPushVelocity.addMovement(event);
        int width = getWidth();
        float distance = Math.max(0f, Math.min(width, mPushDownX - event.getX()));
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                panel.setTranslationX(width - distance);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                float velocity = 0f;
                if (mPushVelocity != null) {
                    mPushVelocity.computeCurrentVelocity(1000);
                    velocity = mPushVelocity.getXVelocity();
                    mPushVelocity.recycle();
                    mPushVelocity = null;
                }
                mPushing = false;
                boolean commit = event.getActionMasked() == MotionEvent.ACTION_UP
                        && (velocity < -mMinFlingVelocity
                        || (velocity <= mMinFlingVelocity && distance > width * PUSH_COMMIT_FRACTION));
                settlePush(commit);
                break;
            }
        }
    }

    private void settlePush(boolean commit) {
        View panel = mPushPanel;
        if (panel == null) return;
        float start = panel.getTranslationX();
        float end = commit ? 0f : getWidth();
        ValueAnimator animator = ValueAnimator.ofFloat(start, end);
        int width = Math.max(1, getWidth());
        animator.setDuration((long) (PUSH_MAX_ANIMATION_MS * Math.abs(end - start) / width));
        animator.setInterpolator(AnimationUtils.FAST_SLOW_INTERPOLATOR);
        animator.addUpdateListener(a -> panel.setTranslationX((Float) a.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter() {
            private boolean mCanceled;

            @Override
            public void onAnimationCancel(Animator animation) {
                mCanceled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (mPushAnimator != animation) return;
                mPushAnimator = null;
                if (mCanceled || mPushPanel != panel) return;
                if (!commit) {
                    removePushPanel();
                    return;
                }
                mPushCommitted = true;
                RightDrawerPushCallback callback = mPushCallback;
                if (callback == null || !callback.onRightDrawerPushCommitted()) {
                    mPushCommitted = false;
                    settlePush(false);
                }
            }
        });
        mPushAnimator = animator;
        animator.start();
    }

    private void removePushPanel() {
        ValueAnimator animator = mPushAnimator;
        mPushAnimator = null;
        if (animator != null) animator.cancel();
        if (mPushVelocity != null) {
            mPushVelocity.recycle();
            mPushVelocity = null;
        }
        if (mPushPanel != null) {
            getOverlay().remove(mPushPanel);
            mPushPanel = null;
        }
        mPushing = false;
        mPushCommitted = false;
        mPushCandidate = false;
    }

    @Override
    protected void onDetachedFromWindow() {
        removePushPanel();
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            mGestureStartX = event.getX();
            mGestureStartY = event.getY();
        } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE && !isDrawersVisible()) {
            float distanceX = Math.abs(event.getX() - mGestureStartX);
            float distanceY = Math.abs(event.getY() - mGestureStartY);
            // Defer ambiguous diagonals before the parent cancels the content gesture.
            // Still forward vertical moves so its existing vertical lock takes effect.
            if (distanceX > distanceY
                    && distanceX / distanceY < OPEN_GESTURE_DIRECTION_RATIO) {
                return false;
            }
        }
        return super.onInterceptTouchEvent(event);
    }

    public void addAboveSnackView(View view) {
        if (null == mAboveSnackViewList) {
            mAboveSnackViewList = new ArrayList<>();
        }
        mAboveSnackViewList.add(view);
    }

    public void removeAboveSnackView(View view) {
        if (null == mAboveSnackViewList) {
            return;
        }
        mAboveSnackViewList.remove(view);
    }

    public int getAboveSnackViewCount() {
        return null == mAboveSnackViewList ? 0 : mAboveSnackViewList.size();
    }

    @Nullable
    public View getAboveSnackViewAt(int index) {
        if (null == mAboveSnackViewList || index < 0 || index >= mAboveSnackViewList.size()) {
            return null;
        } else {
            return mAboveSnackViewList.get(index);
        }
    }

    public static class Behavior extends CoordinatorLayout.Behavior<EhDrawerLayout> {
        // We only support the FAB <> Snackbar shift movement on Honeycomb and above. This is
        // because we can use view translation properties which greatly simplifies the code.
        private static final boolean SNACKBAR_BEHAVIOR_ENABLED = Build.VERSION.SDK_INT >= 11;

        @Override
        public boolean layoutDependsOn(CoordinatorLayout parent,
                EhDrawerLayout child, View dependency) {
            // We're dependent on all SnackbarLayouts (if enabled)
            return SNACKBAR_BEHAVIOR_ENABLED && dependency instanceof Snackbar.SnackbarLayout;
        }

        @Override
        public boolean onDependentViewChanged(CoordinatorLayout parent, EhDrawerLayout child,
                View dependency) {
            if (dependency instanceof Snackbar.SnackbarLayout) {
                for (int i = 0, n = child.getAboveSnackViewCount(); i < n; i++) {
                    View view = child.getAboveSnackViewAt(i);
                    updateChildTranslationForSnackbar(parent, child, view);
                }
            }
            return false;
        }

        private void updateChildTranslationForSnackbar(CoordinatorLayout parent,
                EhDrawerLayout view, final View child) {
            final float targetTransY = getChildTranslationYForSnackbar(parent, view);
            float childTranslationY = 0.0f;
            Object obj = child.getTag(R.id.fab_translation_y);
            if (obj instanceof Float) {
                childTranslationY = (Float) obj;
            }
            if (childTranslationY == targetTransY) {
                // We're already at (or currently animating to) the target value, return...
                return;
            }

            ValueAnimator fabTranslationYAnimator = null;
            obj = child.getTag(R.id.fab_translation_y_animator);
            if (obj instanceof ValueAnimator) {
                fabTranslationYAnimator = (ValueAnimator) obj;
            }
            // Make sure that any current animation is cancelled
            if (fabTranslationYAnimator != null && fabTranslationYAnimator.isRunning()) {
                fabTranslationYAnimator.cancel();
            }

            final float currentTransY = ViewCompat.getTranslationY(child);

            if (child.isShown()
                    && Math.abs(currentTransY - targetTransY) > (child.getHeight() * 0.667f)) {
                // If the FAB will be travelling by more than 2/3 of it's height, let's animate
                // it instead
                if (fabTranslationYAnimator == null) {
                    fabTranslationYAnimator = ValueAnimator.ofFloat();
                    fabTranslationYAnimator.setInterpolator(AnimationUtils.FAST_SLOW_INTERPOLATOR);
                    fabTranslationYAnimator.addUpdateListener(
                            new ValueAnimator.AnimatorUpdateListener() {
                                @Override
                                public void onAnimationUpdate(ValueAnimator animation) {
                                    ViewCompat.setTranslationY(child, (Float) animation.getAnimatedValue());
                                }
                            });
                    child.setTag(R.id.fab_translation_y_animator, fabTranslationYAnimator);
                }
                fabTranslationYAnimator.setFloatValues(currentTransY, targetTransY);
                fabTranslationYAnimator.start();
            } else {
                // Now update the translation Y
                ViewCompat.setTranslationY(child, targetTransY);
            }

            child.setTag(R.id.fab_translation_y, targetTransY);
        }

        private float getChildTranslationYForSnackbar(CoordinatorLayout parent,
                EhDrawerLayout child) {
            float minOffset = 0;
            final List<View> dependencies = parent.getDependencies(child);
            for (int i = 0, z = dependencies.size(); i < z; i++) {
                final View view = dependencies.get(i);
                if (view instanceof Snackbar.SnackbarLayout && parent.doViewsOverlap(child, view)) {
                    minOffset = Math.min(minOffset,
                            ViewCompat.getTranslationY(view) - view.getHeight());
                }
            }

            return minOffset;
        }
    }
}
