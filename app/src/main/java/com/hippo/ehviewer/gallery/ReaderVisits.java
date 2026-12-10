package com.hippo.ehviewer.gallery;

import android.os.SystemClock;

/**
 * The gallery the reader opened last in this process, so a list can tell, once shown again,
 * whether the gallery it opened (directly or through the details) was read meanwhile.
 */
public final class ReaderVisits {
    private static long sGid;
    private static long sOpenedAt;

    private ReaderVisits() {}

    public static synchronized void opened(long gid) {
        sGid = gid;
        sOpenedAt = SystemClock.elapsedRealtime();
    }

    /** @param since an {@link SystemClock#elapsedRealtime()} time */
    public static synchronized boolean openedSince(long gid, long since) {
        return gid != 0 && sGid == gid && sOpenedAt >= since;
    }
}
