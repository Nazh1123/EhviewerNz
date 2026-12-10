package com.hippo.ehviewer.widget;

import android.animation.ValueAnimator;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import androidx.annotation.NonNull;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.recyclerview.widget.RecyclerView;

/**
 * One-handed reach for the navigation drawer's menu list.
 *
 * <p>Pulling down while the list is already at its top keeps the header card in place and moves
 * the menu rows away from it, until the first row sits in the vertical center of the list. The
 * gap is real layout space (a bottom inset on the header row), so recycling, item animations and
 * hit testing all keep working. Releasing past a threshold holds the rows there; dragging up,
 * tapping the gap or {@link #reset()} return them under the header.</p>
 */
public final class NavigationReachHelper extends RecyclerView.ItemDecoration
        implements RecyclerView.OnItemTouchListener {

    private static final int HEADER_POSITION = 0;
    /** Fraction of the full reach that a slow release must pass to stay open. */
    private static final float HOLD_THRESHOLD = 0.35f;
    /** A downward fling opens from this fraction on; an upward fling always closes. */
    private static final float FLING_HOLD_THRESHOLD = 0.12f;
    private static final long SETTLE_DURATION = 240L;

    private final RecyclerView mList;
    private final int mTouchSlop;
    private final int mMinFlingVelocity;
    private final int mMaxFlingVelocity;
    private final int mFallbackRowHeight;

    private float mOffset;
    private int mHeaderHeight;
    private int mRowHeight;
    private int mActivePointerId = MotionEvent.INVALID_POINTER_ID;
    private float mDownX;
    private float mDownY;
    private float mLastY;
    private boolean mDragging;
    private boolean mInterruptedSettle;
    private VelocityTracker mVelocityTracker;
    private ValueAnimator mSettleAnimator;

    private NavigationReachHelper(@NonNull RecyclerView list) {
        mList = list;
        ViewConfiguration config = ViewConfiguration.get(list.getContext());
        mTouchSlop = config.getScaledTouchSlop();
        mMinFlingVelocity = config.getScaledMinimumFlingVelocity();
        mMaxFlingVelocity = config.getScaledMaximumFlingVelocity();
        mFallbackRowHeight = Math.round(48 * list.getResources().getDisplayMetrics().density);
    }

    @NonNull
    public static NavigationReachHelper attach(@NonNull RecyclerView list) {
        NavigationReachHelper helper = new NavigationReachHelper(list);
        list.addItemDecoration(helper);
        list.addOnItemTouchListener(helper);
        return helper;
    }

    /** Returns the rows under the header at once, e.g. while the drawer is hidden. */
    public void reset() {
        cancelSettle();
        endDrag();
        setOffset(0f);
    }

    // ---- Layout ----

    @Override
    public void getItemOffsets(@NonNull Rect outRect, @NonNull View view,
            @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        int position = parent.getChildAdapterPosition(view);
        if (position == HEADER_POSITION) {
            if (view.getMeasuredHeight() > 0) {
                mHeaderHeight = view.getMeasuredHeight();
            }
            if (mOffset > 0f) {
                outRect.bottom += Math.round(Math.min(mOffset, getMaxOffset()));
            }
        } else if (position == HEADER_POSITION + 1 && view.getMeasuredHeight() > 0) {
            mRowHeight = view.getMeasuredHeight();
        }
    }

    /**
     * Distance that puts the first menu row's center on the list's vertical center. Uses cached
     * sizes because rows are detached (and unfindable) while the list lays them out.
     */
    private float getMaxOffset() {
        if (mHeaderHeight <= 0) {
            return 0f;
        }
        int rowHeight = mRowHeight > 0 ? mRowHeight : mFallbackRowHeight;
        int listHeight = mList.getHeight() - mList.getPaddingTop() - mList.getPaddingBottom();
        return Math.max(0f, listHeight / 2f - rowHeight / 2f - mHeaderHeight);
    }

    private void setOffset(float offset) {
        float clamped = Math.max(0f, Math.min(offset, getMaxOffset()));
        if (clamped == mOffset) {
            return;
        }
        mOffset = clamped;
        if (!mList.isComputingLayout()) {
            mList.invalidateItemDecorations();
        }
    }

    private boolean isListAtTop() {
        return !mList.canScrollVertically(-1);
    }

    // ---- Touch ----

    @Override
    public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
        trackVelocity(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mActivePointerId = e.getPointerId(0);
                mDownX = e.getX();
                mDownY = e.getY();
                mLastY = mDownY;
                mDragging = false;
                mInterruptedSettle = cancelSettle();
                return false;
            case MotionEvent.ACTION_POINTER_UP:
                onPointerUp(e);
                return false;
            case MotionEvent.ACTION_MOVE: {
                int index = e.findPointerIndex(mActivePointerId);
                if (index < 0) {
                    return false;
                }
                float x = e.getX(index);
                float y = e.getY(index);
                float dy = y - mLastY;
                if (shouldStartDrag(x, y, dy)) {
                    mDragging = true;
                    ViewParent parent = rv.getParent();
                    if (parent != null) {
                        parent.requestDisallowInterceptTouchEvent(true);
                    }
                    // The claiming move is not delivered to onTouchEvent, so apply it here.
                    applyDrag(dy);
                    mLastY = y;
                    return true;
                }
                mLastY = y;
                return false;
            }
            case MotionEvent.ACTION_UP:
                if (!mDragging) {
                    onUnclaimedUp(e);
                }
                endDrag();
                return false;
            case MotionEvent.ACTION_CANCEL:
                if (mInterruptedSettle) {
                    settle(0f);
                }
                endDrag();
                return false;
            default:
                return false;
        }
    }

    private boolean shouldStartDrag(float x, float y, float dy) {
        float totalDx = Math.abs(x - mDownX);
        float totalDy = y - mDownY;
        if (Math.abs(totalDy) <= totalDx) {
            return false;
        }
        if (mOffset > 0f) {
            // While separated, any vertical drag belongs to the reach first.
            return Math.abs(totalDy) > mTouchSlop;
        }
        // Pull past the top edge: either a fresh pull or a scroll that has just reached the top.
        return dy > 0f && totalDy > mTouchSlop && isListAtTop() && getMaxOffset() > 0f;
    }

    @Override
    public void onTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
        trackVelocity(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_POINTER_DOWN: {
                int index = e.getActionIndex();
                mActivePointerId = e.getPointerId(index);
                mLastY = e.getY(index);
                break;
            }
            case MotionEvent.ACTION_POINTER_UP:
                onPointerUp(e);
                break;
            case MotionEvent.ACTION_MOVE: {
                int index = e.findPointerIndex(mActivePointerId);
                if (index >= 0) {
                    float y = e.getY(index);
                    applyDrag(y - mLastY);
                    mLastY = y;
                }
                break;
            }
            case MotionEvent.ACTION_UP:
                onRelease();
                endDrag();
                break;
            case MotionEvent.ACTION_CANCEL:
                settle(mOffset >= getMaxOffset() * HOLD_THRESHOLD ? getMaxOffset() : 0f);
                endDrag();
                break;
            default:
                break;
        }
    }

    @Override
    public void onRequestDisallowInterceptTouchEvent(boolean disallowIntercept) {
    }

    private void applyDrag(float dy) {
        if (dy == 0f) {
            return;
        }
        if (mOffset > 0f || (dy > 0f && isListAtTop())) {
            // The rows follow the finger 1:1, stopping once the first row is centered.
            setOffset(mOffset + dy);
        } else if (dy < 0f) {
            // Back under the header: hand the rest of the drag to the list itself.
            mList.scrollBy(0, Math.round(-dy));
        }
    }

    private void onRelease() {
        float velocity = 0f;
        if (mVelocityTracker != null) {
            mVelocityTracker.computeCurrentVelocity(1000, mMaxFlingVelocity);
            velocity = mVelocityTracker.getYVelocity(mActivePointerId);
        }
        if (mOffset <= 0f) {
            if (velocity < -mMinFlingVelocity) {
                mList.fling(0, Math.round(-velocity));
            }
            return;
        }
        float max = getMaxOffset();
        boolean hold;
        if (velocity > mMinFlingVelocity) {
            hold = mOffset >= max * FLING_HOLD_THRESHOLD;
        } else if (velocity < -mMinFlingVelocity) {
            hold = false;
        } else {
            hold = mOffset >= max * HOLD_THRESHOLD;
        }
        settle(hold ? max : 0f);
    }

    private void onUnclaimedUp(@NonNull MotionEvent e) {
        if (mOffset <= 0f) {
            return;
        }
        if (mInterruptedSettle) {
            settle(mOffset >= getMaxOffset() * HOLD_THRESHOLD ? getMaxOffset() : 0f);
            return;
        }
        // A tap on the empty gap below the header puts the rows back.
        RecyclerView.ViewHolder header = mList.findViewHolderForAdapterPosition(HEADER_POSITION);
        if (header == null) {
            return;
        }
        float gapTop = header.itemView.getBottom();
        float y = e.getY();
        if (y >= gapTop && y < gapTop + mOffset) {
            settle(0f);
        }
    }

    private void onPointerUp(@NonNull MotionEvent e) {
        int index = e.getActionIndex();
        if (e.getPointerId(index) != mActivePointerId) {
            return;
        }
        int newIndex = index == 0 ? 1 : 0;
        mActivePointerId = e.getPointerId(newIndex);
        mLastY = e.getY(newIndex);
    }

    private void trackVelocity(@NonNull MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && mVelocityTracker != null) {
            mVelocityTracker.clear();
        }
        if (mVelocityTracker == null) {
            mVelocityTracker = VelocityTracker.obtain();
        }
        mVelocityTracker.addMovement(e);
    }

    private void endDrag() {
        mDragging = false;
        mInterruptedSettle = false;
        mActivePointerId = MotionEvent.INVALID_POINTER_ID;
        if (mVelocityTracker != null) {
            mVelocityTracker.recycle();
            mVelocityTracker = null;
        }
    }

    // ---- Animation ----

    private void settle(float target) {
        cancelSettle();
        if (target == mOffset) {
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(mOffset, target);
        animator.setDuration(SETTLE_DURATION);
        animator.setInterpolator(new FastOutSlowInInterpolator());
        animator.addUpdateListener(a -> setOffset((float) a.getAnimatedValue()));
        mSettleAnimator = animator;
        animator.start();
    }

    /** @return whether a settle animation was running. */
    private boolean cancelSettle() {
        ValueAnimator animator = mSettleAnimator;
        mSettleAnimator = null;
        if (animator != null && animator.isRunning()) {
            animator.cancel();
            return true;
        }
        return false;
    }
}
