package com.hippo.ehviewer.ui.scene.gallery.detail;

import android.content.Context;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * The detail quick actions drawer, shown over the previews of a gallery.
 * <p>
 * The detail page records its drawer as it opens the previews, and the previews show that record.
 * Back to top scrolls the previews themselves. Every grid action returns to the detail page,
 * which runs it there: the detail views it acts on exist only while that page is shown.
 */
public final class GalleryPreviewsQuickActions {

    /** The previews' argument holding the record of the detail drawer. */
    public static final String KEY_SNAPSHOT = "quick_actions_snapshot";
    /** The result of the previews: the grid action to run on the detail page. */
    public static final String KEY_ACTION = "quick_action";
    /** The result of the previews: whether to run the long press of the action. */
    public static final String KEY_LONG_CLICK = "quick_action_long_click";

    public interface Callback {
        void onBackToTop();

        /** Leave the previews and run the action, or its long press, on the detail page. */
        void onDetailAction(int action, boolean longClick);
    }

    private final GalleryDetailQuickActions mQuickActions;

    private GalleryPreviewsQuickActions(@NonNull Bundle snapshot, @NonNull Callback callback) {
        mQuickActions = new GalleryDetailQuickActions(new SnapshotHost(snapshot, callback));
    }

    /** Whether the previews were opened from a detail page, which recorded its drawer. */
    public static boolean isAvailable(@Nullable Bundle args) {
        return args != null && args.getBundle(KEY_SNAPSHOT) != null;
    }

    /** Null when the previews were not opened from a detail page. */
    @Nullable
    public static GalleryPreviewsQuickActions from(@Nullable Bundle args, @NonNull Callback callback) {
        Bundle snapshot = args != null ? args.getBundle(KEY_SNAPSHOT) : null;
        return snapshot != null ? new GalleryPreviewsQuickActions(snapshot, callback) : null;
    }

    public static int getWidth(@NonNull Context context) {
        return GalleryDetailQuickActions.getWidth(context);
    }

    @NonNull
    public View create(@NonNull Context context) {
        return mQuickActions.create(context);
    }

    public void onDrawerSlide(float percent) {
        mQuickActions.onDrawerSlide(percent);
    }

    /** The result that has the detail page run the action. */
    @NonNull
    public static Bundle result(int action, boolean longClick) {
        Bundle result = new Bundle();
        result.putInt(KEY_ACTION, action);
        result.putBoolean(KEY_LONG_CLICK, longClick);
        return result;
    }

    /** Shows the recorded detail drawer; the previews themselves are never offered. */
    private static final class SnapshotHost implements GalleryDetailQuickActions.Host {
        private final Callback mCallback;
        @Nullable
        private final boolean[] mVisible;
        @Nullable
        private final boolean[] mEnabled;
        @Nullable
        private final boolean[] mLongClickable;
        @Nullable
        private final String[] mText;
        private final boolean mFavorited;
        private final boolean mWatchLater;
        @Nullable
        private final String mReadProgress;

        SnapshotHost(@NonNull Bundle snapshot, @NonNull Callback callback) {
            mCallback = callback;
            mVisible = snapshot.getBooleanArray(GalleryDetailQuickActions.KEY_VISIBLE);
            mEnabled = snapshot.getBooleanArray(GalleryDetailQuickActions.KEY_ENABLED);
            mLongClickable = snapshot.getBooleanArray(GalleryDetailQuickActions.KEY_LONG_CLICKABLE);
            mText = snapshot.getStringArray(GalleryDetailQuickActions.KEY_TEXT);
            mFavorited = snapshot.getBoolean(GalleryDetailQuickActions.KEY_FAVORITED);
            mWatchLater = snapshot.getBoolean(GalleryDetailQuickActions.KEY_WATCH_LATER);
            mReadProgress = snapshot.getString(GalleryDetailQuickActions.KEY_READ_PROGRESS);
        }

        private static boolean get(@Nullable boolean[] values, int action) {
            return values != null && action >= 0 && action < values.length && values[action];
        }

        @Override
        public void onQuickAction(int action) {
            if (action == GalleryDetailQuickActions.BACK_TO_TOP) {
                mCallback.onBackToTop();
            } else if (action != GalleryDetailQuickActions.PREVIEWS) {
                mCallback.onDetailAction(action, false);
            }
        }

        @Override
        public boolean onQuickActionLongClick(int action) {
            if (!isQuickActionLongClickable(action)) return false;
            mCallback.onDetailAction(action, true);
            return true;
        }

        @Override
        public boolean isQuickActionLongClickable(int action) {
            return get(mLongClickable, action);
        }

        @Override
        public boolean isQuickActionVisible(int action) {
            return action != GalleryDetailQuickActions.PREVIEWS && get(mVisible, action);
        }

        @Override
        public boolean isQuickActionEnabled(int action) {
            return get(mEnabled, action);
        }

        @Nullable
        @Override
        public CharSequence getQuickActionText(int action) {
            return mText != null && action >= 0 && action < mText.length ? mText[action] : null;
        }

        @Override
        public boolean isFavorited() {
            return mFavorited;
        }

        @Override
        public boolean isInWatchLater() {
            return mWatchLater;
        }

        @Nullable
        @Override
        public CharSequence getReadProgressText() {
            return mReadProgress;
        }
    }
}
