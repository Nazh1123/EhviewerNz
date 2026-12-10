package com.hippo.ehviewer.widget;

import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

/**
 * For lists whose scroll range runs past their items: a tap on the blank space above the first
 * item or below the last one scrolls that nearest item until its center sits under the finger.
 * Taps that land on an item, or that only stop a running fling, are left alone.
 */
public final class RecyclerBlankTapAligner implements RecyclerView.OnItemTouchListener {

    private final RecyclerView mList;
    private final GestureDetector mDetector;
    private boolean mDownStoppedScroll;

    private RecyclerBlankTapAligner(@NonNull RecyclerView list) {
        mList = list;
        mDetector = new GestureDetector(list.getContext(),
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onSingleTapUp(@NonNull MotionEvent e) {
                        if (!mDownStoppedScroll) {
                            alignNearestItem(e.getY());
                        }
                        return false;
                    }
                });
    }

    @NonNull
    public static RecyclerBlankTapAligner attach(@NonNull RecyclerView list) {
        RecyclerBlankTapAligner aligner = new RecyclerBlankTapAligner(list);
        list.addOnItemTouchListener(aligner);
        return aligner;
    }

    @Override
    public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            // Checked before the list handles the down, which would stop the fling.
            mDownStoppedScroll = rv.getScrollState() != RecyclerView.SCROLL_STATE_IDLE;
        }
        // Only observes: the list and its rows keep handling every event.
        mDetector.onTouchEvent(e);
        return false;
    }

    @Override
    public void onTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
    }

    @Override
    public void onRequestDisallowInterceptTouchEvent(boolean disallowIntercept) {
    }

    private void alignNearestItem(float y) {
        RecyclerView.Adapter<?> adapter = mList.getAdapter();
        int count = adapter != null ? adapter.getItemCount() : 0;
        if (count == 0) {
            return;
        }
        View target = null;
        View first = findItemView(0);
        if (first != null && y < first.getTop() + first.getTranslationY()) {
            target = first;
        } else {
            View last = findItemView(count - 1);
            if (last != null && y >= last.getBottom() + last.getTranslationY()) {
                target = last;
            }
        }
        if (target == null) {
            return;
        }
        float center = target.getTop() + target.getTranslationY() + target.getHeight() / 2f;
        int dy = Math.round(center - y);
        if (dy != 0) {
            // The tap is seen before the list handles its up, which settles the list to idle
            // and would stop a scroll started now. The list clamps it to its scroll range.
            mList.post(() -> mList.smoothScrollBy(0, dy));
        }
    }

    @Nullable
    private View findItemView(int position) {
        RecyclerView.ViewHolder holder = mList.findViewHolderForAdapterPosition(position);
        return holder != null ? holder.itemView : null;
    }
}
