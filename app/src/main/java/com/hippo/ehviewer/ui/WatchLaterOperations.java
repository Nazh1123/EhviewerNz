package com.hippo.ehviewer.ui;

import android.content.Context;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import com.hippo.ehviewer.EhDB;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.client.data.GalleryInfo;

import java.util.ArrayList;
import java.util.List;

/** Adds galleries to or removes them from the watch later list, with the matching tip. */
public final class WatchLaterOperations {

    private WatchLaterOperations() {
    }

    /** Only online galleries can be opened again from the list. */
    public static boolean canAdd(GalleryInfo info) {
        return info != null && info.gid > 0 && !TextUtils.isEmpty(info.token);
    }

    @StringRes
    public static int menuLabel(long gid) {
        return EhDB.containWatchLater(gid) ? R.string.watch_later_remove : R.string.watch_later_add;
    }

    @DrawableRes
    public static int menuIcon(long gid) {
        return EhDB.containWatchLater(gid) ? R.drawable.v_watch_later_remove_x24
                : R.drawable.v_watch_later_x24;
    }

    /** @return whether the gallery is in the list afterwards. */
    public static boolean toggle(@NonNull Context context, @NonNull GalleryInfo info) {
        boolean added;
        if (EhDB.containWatchLater(info.gid)) {
            EhDB.removeWatchLater(info.gid);
            added = false;
        } else if (canAdd(info)) {
            EhDB.putWatchLater(info);
            added = true;
        } else {
            return false;
        }
        Toast.makeText(context, added ? R.string.watch_later_added : R.string.watch_later_removed,
                Toast.LENGTH_SHORT).show();
        return added;
    }

    /** Adds the galleries in the given order, newest first, and tells how many were new. */
    public static void addAll(@NonNull Context context, @NonNull List<? extends GalleryInfo> galleries) {
        List<GalleryInfo> addable = new ArrayList<>();
        for (GalleryInfo info : galleries) {
            if (canAdd(info)) addable.add(info);
        }
        int added = EhDB.putWatchLater(addable);
        Toast.makeText(context, added > 0
                ? context.getString(R.string.watch_later_added_count, added)
                : context.getString(R.string.watch_later_none_added), Toast.LENGTH_SHORT).show();
    }
}
