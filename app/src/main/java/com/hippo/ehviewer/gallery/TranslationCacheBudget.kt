package com.hippo.ehviewer.gallery

import android.net.Uri
import android.os.SystemClock
import com.hippo.unifile.UniFile

/** The preview and its optional text checkpoint share one eviction slot. All changes to
 * membership run under ResultIndexLocks. A full rebuild also repairs out-of-process edits. */
internal object TranslationCacheBudget {
    data class Page(val directory: UniFile, val name: String, val image: Uri, val bytes: Long, val used: Long) {
        val key = directory.uri to name
    }

    private val pages = LinkedHashMap<Pair<Uri, String>, Page>(64, .75f, true)
    private val keysByImage = mutableMapOf<Uri, Pair<Uri, String>>()
    private var bytes = 0L
    private var nextScan = 0L

    @Synchronized fun reset() {
        pages.clear()
        keysByImage.clear()
        bytes = 0
        nextScan = 0
    }

    @Synchronized fun replace(all: List<Page>) {
        reset()
        nextScan = SystemClock.elapsedRealtime() + 30 * 60_000L
        all.sortedBy { it.used }.forEach(::put)
    }

    @Synchronized fun put(page: Page) {
        if (nextScan == 0L) return
        remove(page.directory, page.name)
        pages[page.key] = page
        keysByImage[page.image] = page.key
        bytes += page.bytes
    }

    @Synchronized fun remove(directory: UniFile, name: String) {
        val removed = pages.remove(directory.uri to name) ?: return
        keysByImage.remove(removed.image)
        bytes -= removed.bytes
    }

    @Synchronized fun touch(image: Uri) {
        keysByImage[image]?.let { pages[it] } // access-order map
    }

    @Synchronized fun scanDue() = SystemClock.elapsedRealtime() >= nextScan
    @Synchronized fun oldestOver(limit: Long) = if (bytes > limit) pages.values.firstOrNull() else null
}
