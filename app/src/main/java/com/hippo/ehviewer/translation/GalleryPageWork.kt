package com.hippo.ehviewer.translation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** Main-thread page admission. Never wait here while holding an inference/model lock. */
internal class GalleryPageWork(
    private val identity: String = "",
    private val galleryQueue: GalleryTaskQueue = GalleryTaskQueue(),
) {
    enum class Stage { TRANSLATION, SUPER_RESOLUTION }
    class Queue(val active: () -> Boolean, val pages: () -> List<Int>, val settled: (Int) -> Boolean,
                val ready: () -> Boolean = { true },
                val fullGallery: () -> Boolean = { false },
                val foregroundPages: () -> List<Int> = { emptyList() },
                val ordered: () -> Sequence<Int> = { pages().asSequence() },
                val contains: (Int) -> Boolean = { it in pages() },
                val candidates: () -> Sequence<Int> = ordered)

    private val queues = mutableMapOf<Stage, Queue>()
    private val revision = MutableStateFlow(0L)
    private val changes = combine(revision, galleryQueue.revision) { _, _ -> Unit }
    private var page: Int? = null
    val empty: Boolean get() = queues.isEmpty()
    @Volatile var coupled = false
        private set

    fun register(stage: Stage, queue: Queue) { queues[stage] = queue; changed() }
    fun remove(stage: Stage, queue: Queue) { if (queues[stage] === queue) queues.remove(stage); changed() }
    fun changed() {
        coupled = queues.values.count { it.active() } == 2
        // Keep the slot until BOTH full-gallery stages have finished or been stopped.
        galleryQueue.changed(identity, queues.values.any { it.active() && it.fullGallery() })
        revision.value++
    }

    fun admits(stage: Stage, page: Int): Boolean = queues[stage]?.let {
        !it.fullGallery() || galleryQueue.admits(identity) || queues.values.any { queue ->
            // Both stages of a visible page must be admitted, even with different lookaheads.
            queue.active() && page in queue.foregroundPages()
        }
    } == true

    /** Unknown sources must wait outside model locks too, before their page list is known. */
    suspend fun awaitAdmission(stage: Stage) {
        awaitChangeUntil {
            queues[stage]?.let { queue ->
                !queue.active() || !queue.fullGallery() || galleryQueue.admits(identity) ||
                    queues.values.any { it.active() && it.foregroundPages().isNotEmpty() }
            } != false
        }
    }

    private suspend fun awaitChangeUntil(ready: () -> Boolean) {
        if (!ready()) changes.first { ready() }
    }

    private fun pending(stage: Stage, position: Int): Boolean {
        val queue = queues[stage] ?: return false
        return queue.active() && queue.contains(position) && !queue.settled(position) && admits(stage, position)
    }

    fun next(stage: Stage): Int? {
        if (!coupled) {
            val queue = queues[stage]?.takeIf { it.active() } ?: return null
            return queue.candidates().firstOrNull { !queue.settled(it) && admits(stage, it) }.also { page = it }
        }
        if (queues.values.any { it.active() && !it.ready() }) return null
        // Keep the selected page until both stages finish. A cached translation still gives
        // its enhancement priority over the next page. Stop at the first matching position.
        fun outstanding(position: Int) = Stage.entries.any { pending(it, position) }
        val selected = page?.takeIf(::outstanding) ?: Stage.entries.asSequence()
            .flatMap { queues.getValue(it).ordered() }.firstOrNull(::outstanding).also { page = it }
            ?: return null
        if (!pending(stage, selected)) return null
        if (stage == Stage.SUPER_RESOLUTION && pending(Stage.TRANSLATION, selected)) return null
        return selected
    }

    suspend fun await(stage: Stage): Int? {
        awaitChangeUntil { next(stage) != null || queues[stage]?.let {
            // A queued gallery has unfinished pages even when none are admitted yet.
            !it.active() || it.ready() && it.candidates().all(it.settled)
        } != false }
        return next(stage)
    }
}

/** Sessions for the same source identity share ordering, but keep independent windows/results. */
internal object GalleryPageWorkRegistry {
    private val galleries = mutableMapOf<String, GalleryPageWork>()
    private val galleryQueue = GalleryTaskQueue()
    fun fullGalleryOrder(): List<String> = galleryQueue.identities
    fun acquire(identity: String) = galleries.getOrPut(identity) { GalleryPageWork(identity, galleryQueue) }
    fun release(identity: String, work: GalleryPageWork) {
        if (work.empty && galleries[identity] === work) galleries.remove(identity)
    }
}
