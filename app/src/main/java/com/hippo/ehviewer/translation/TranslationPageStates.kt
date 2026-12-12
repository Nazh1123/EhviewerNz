package com.hippo.ehviewer.translation

import com.hippo.ehviewer.R
import java.util.BitSet

/** Main-thread page states. Keep terminal counts and skip finished runs during a gallery sweep. */
internal class TranslationPageStates : HashMap<Int, Int>() {
    private val settled = BitSet()
    var completed = 0
        private set
    var failed = 0
        private set
    var partial = 0
        private set

    private fun adjust(page: Int, state: Int?, delta: Int) {
        if (page < 0 || state !in GalleryTranslationSession.completedStates) return
        settled.set(page, delta > 0)
        completed += delta
        when (state) {
            R.string.translation_failed, R.string.translation_models_required -> failed += delta
            R.string.translation_partial -> partial += delta
        }
    }

    override fun put(key: Int, value: Int): Int? {
        val previous = super.put(key, value)
        if (previous != value) {
            adjust(key, previous, -1)
            adjust(key, value, 1)
        }
        return previous
    }

    override fun putAll(from: Map<out Int, Int>) = from.forEach { (page, state) -> put(page, state) }
    override fun remove(key: Int): Int? = super.remove(key).also { adjust(key, it, -1) }
    override fun clear() {
        super.clear()
        settled.clear()
        completed = 0
        failed = 0
        partial = 0
    }

    fun unfinished(start: Int, count: Int): Sequence<Int> = sequence {
        val anchor = start.takeIf { it in 0 until count } ?: 0
        var page = settled.nextClearBit(anchor)
        while (page < count) {
            yield(page)
            page = settled.nextClearBit(page + 1)
        }
        page = settled.nextClearBit(0)
        while (page < anchor) {
            yield(page)
            page = settled.nextClearBit(page + 1)
        }
    }
}
