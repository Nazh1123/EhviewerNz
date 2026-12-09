package com.hippo.ehviewer.ui.scene.watchlater;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.download.DownloadReadingProgress;
import com.hippo.ehviewer.download.GalleryDownloadRangeStore;
import com.hippo.ehviewer.gallery.ImportedGalleryProgress;
import com.hippo.ehviewer.spider.SpiderInfo;
import com.hippo.ehviewer.spider.SpiderQueen;

/** The reading progress a watch later card shows, counted like the download list: "current/total". */
public record WatchLaterProgress(int current, int total) {

    /** At least this share of the pages has been reached. */
    static final int MOSTLY_READ_PERCENT = 95;

    @NonNull
    public String text() {
        return current + "/" + total;
    }

    public boolean isMostlyRead() {
        return total > 0 && current * 100L >= total * (long) MOSTLY_READ_PERCENT;
    }

    /**
     * @param startPage the zero-based page the reader resumes at
     * @param pages     the page count, from the reader's records or else from the gallery
     * @return null when the page count is unknown
     */
    @Nullable
    static WatchLaterProgress of(int startPage, int pages) {
        if (pages <= 0) return null;
        return new WatchLaterProgress(Math.max(0, Math.min(startPage, pages - 1)) + 1, pages);
    }

    /** Null for a gallery never opened in the reader. Reads only small headers from disk. */
    @WorkerThread
    @Nullable
    public static WatchLaterProgress resolve(@NonNull Context context, @NonNull GalleryInfo info) {
        long gid = info.gid;
        if (GalleryDownloadRangeStore.peek(gid) != null) {
            DownloadReadingProgress range = DownloadReadingProgress.resolve(gid, null);
            return range != null ? new WatchLaterProgress(range.current(), range.total()) : null;
        }
        // Imported folders and archives keep their own progress, under ids no website gallery uses.
        ImportedGalleryProgress.Entry imported = ImportedGalleryProgress.get(context, gid);
        if (imported != null) {
            return of(imported.page, imported.pages > 0 ? imported.pages : info.pages);
        }
        int startPage = SpiderQueen.findStartPage(context, gid);
        if (SpiderQueen.peekStartPage(gid) == null) {
            // Neither the reader nor its stored records know this gallery.
            return null;
        }
        int pages = SpiderQueen.peekPageCount(gid);
        if (pages <= 0) pages = info.pages;
        if (pages <= 0) {
            SpiderInfo spiderInfo = SpiderQueen.readSpiderInfoFromCache(context, gid);
            if (spiderInfo != null && spiderInfo.gid == gid) pages = spiderInfo.pages;
        }
        return of(startPage, pages);
    }
}
