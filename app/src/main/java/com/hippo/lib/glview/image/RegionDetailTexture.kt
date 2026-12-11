package com.hippo.lib.glview.image

import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.RectF
import android.os.Process
import com.hippo.lib.glview.glrenderer.BitmapTexture
import com.hippo.lib.glview.glrenderer.GLCanvas
import com.hippo.lib.glview.view.GLRoot
import com.hippo.lib.image.ImageRegionSource
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Full-resolution detail over a sampled page. Drawn only while the view is zoomed in beyond the
 * page bitmap's resolution; tiles that are not ready yet leave the page bitmap visible.
 *
 * Missing visible tiles are read in one region per batch: a progressive JPEG decodes its whole
 * file for every region read, so reading one tile at a time would repeat that work per tile.
 * GL thread only, except the loader.
 */
class RegionDetailTexture(
    private val source: ImageRegionSource,
    private val baseWidth: Int,
    private val baseHeight: Int,
) {
    private class Tile(val bitmap: Bitmap, val region: Rect) {
        // Upload textures default to opaque, which would draw transparent pixels as black.
        val texture = BitmapTexture(bitmap).apply { setOpaque(!bitmap.hasAlpha()) }
        fun close() {
            texture.recycle()
            bitmap.recycle()
        }
    }

    private class Pixels(val bitmap: Bitmap, val region: Rect)

    private val textures = HashMap<Long, Tile>()
    private val ready = HashMap<Long, Pixels>()
    private var desired = emptySet<Long>()
    private var loading = false
    private var disabled = false
    /** Batches in a row that left requested tiles unread, such as reads failing for memory. */
    private var failures = 0
    @Volatile private var closed = false
    private val sourceRect = RectF()
    private val cropped = RectF()
    private val destination = RectF()
    private val visibleCore = RectF()

    var callback: Runnable? = null
    var root: GLRoot? = null

    /** [baseSource] is in page-bitmap pixels; [target] is where that part is drawn. */
    @Synchronized
    fun draw(canvas: GLCanvas, baseSource: RectF, target: RectF) {
        if (closed || disabled || baseSource.isEmpty || target.isEmpty) return
        val scaleX = source.width.toFloat() / baseWidth
        val scaleY = source.height.toFloat() / baseHeight
        val src = sourceRect.apply {
            set(baseSource.left * scaleX, baseSource.top * scaleY,
                baseSource.right * scaleX, baseSource.bottom * scaleY)
        }
        // Source pixels per screen pixel. Pick the nearest power of two on a log scale, so a
        // tile is magnified at most about 1.4 times, like the page bitmap at its own scale.
        val ratio = min(src.width() / target.width(), src.height() / target.height())
        var sample = 1
        while (sample * 2 <= ratio * SQRT2) sample *= 2
        val baseScale = min(scaleX, scaleY)
        val count = { s: Int -> tiles(src, s).let { (x0, x1, y0, y1) -> (x1 - x0 + 1L) * (y1 - y0 + 1) } }
        while (count(sample) * TILE_BYTES > MAX_TILE_BYTES && sample * 2 < baseScale * USEFUL) sample *= 2
        if (sample >= baseScale * USEFUL || count(sample) * TILE_BYTES > MAX_TILE_BYTES) {
            // The page bitmap is already as sharp as tiles would be at this zoom.
            clear()
            return
        }

        val columns = columns(sample)
        val (x0, x1, y0, y1) = tiles(src, sample)
        val wanted = HashSet<Long>()
        for (y in y0..y1) for (x in x0..x1) wanted.add(key(sample, y * columns + x))
        desired = wanted
        val unused = textures.entries.iterator()
        while (unused.hasNext()) {
            val entry = unused.next()
            if (entry.key !in wanted) {
                entry.value.close()
                unused.remove()
            }
        }
        val stale = ready.entries.iterator()
        while (stale.hasNext()) {
            val entry = stale.next()
            if (entry.key !in wanted) {
                entry.value.bitmap.recycle()
                stale.remove()
            }
        }

        var uploads = 0
        val missing = ArrayList<Int>()
        for (y in y0..y1) for (x in x0..x1) {
            val index = y * columns + x
            val key = key(sample, index)
            var tile = textures[key]
            if (tile == null && uploads < MAX_UPLOADS_PER_FRAME) {
                ready.remove(key)?.let {
                    tile = Tile(it.bitmap, it.region).also { created -> textures[key] = created }
                    uploads++
                }
            }
            val current = tile
            if (current == null) {
                if (key !in ready) missing.add(index)
                continue
            }
            val coreRect = core(index, sample, columns)
            val core = visibleCore.apply { set(coreRect) }
            if (!core.intersect(src)) continue
            val region = current.region
            val pixelsX = current.bitmap.width.toFloat() / region.width()
            val pixelsY = current.bitmap.height.toFloat() / region.height()
            cropped.set((core.left - region.left) * pixelsX, (core.top - region.top) * pixelsY,
                (core.right - region.left) * pixelsX, (core.bottom - region.top) * pixelsY)
            destination.set(
                target.left + (core.left - src.left) / src.width() * target.width(),
                target.top + (core.top - src.top) / src.height() * target.height(),
                target.left + (core.right - src.left) / src.width() * target.width(),
                target.top + (core.bottom - src.top) / src.height() * target.height())
            current.texture.draw(canvas, cropped, destination)
        }
        if (missing.isNotEmpty() && !loading) load(sample, columns, missing)
        if (ready.isNotEmpty()) root?.requestRenderForced()
    }

    private fun columns(sample: Int) = (source.width + CORE * sample - 1) / (CORE * sample)

    private fun rows(sample: Int) = (source.height + CORE * sample - 1) / (CORE * sample)

    private data class Span(val x0: Int, val x1: Int, val y0: Int, val y1: Int)

    private fun tiles(src: RectF, sample: Int): Span {
        val edge = (CORE * sample).toFloat()
        val columns = columns(sample)
        val rows = rows(sample)
        return Span(
            (src.left / edge).toInt().coerceIn(0, columns - 1),
            ((src.right - .01f) / edge).toInt().coerceIn(0, columns - 1),
            (src.top / edge).toInt().coerceIn(0, rows - 1),
            ((src.bottom - .01f) / edge).toInt().coerceIn(0, rows - 1))
    }

    /** Source pixels the tile covers when drawn. */
    private fun core(index: Int, sample: Int, columns: Int): Rect {
        val edge = CORE * sample
        val left = index % columns * edge
        val top = index / columns * edge
        return Rect(left, top, min(source.width, left + edge), min(source.height, top + edge))
    }

    /** Decoded pixels: the core and a one-pixel gutter that keeps filtering seamless. */
    private fun region(index: Int, sample: Int, columns: Int): Rect = core(index, sample, columns).apply {
        left = maxOf(0, left - sample)
        top = maxOf(0, top - sample)
        right = min(source.width, right + sample)
        bottom = min(source.height, bottom + sample)
    }

    private fun load(sample: Int, columns: Int, indexes: List<Int>) {
        loading = true
        val regions = indexes.map { it to region(it, sample, columns) }
        try {
            loader.execute { read(sample, regions) }
        } catch (_: RejectedExecutionException) {
            loading = false
        }
    }

    /** Loader thread. Reads rows of tiles together while one read stays within its budget. */
    private fun read(sample: Int, regions: List<Pair<Int, Rect>>) {
        val results = HashMap<Long, Pixels>()
        var failed = false
        try {
            val batches = ArrayList<List<Pair<Int, Rect>>>()
            var batch = ArrayList<Pair<Int, Rect>>()
            val bounds = Rect()
            for (row in regions.groupBy { it.second.top }.toSortedMap().values) {
                val grown = Rect(bounds)
                row.forEach { if (grown.isEmpty) grown.set(it.second) else grown.union(it.second) }
                val bytes = (grown.width().toLong() / sample + 1) * (grown.height() / sample + 1) * 4
                if (batch.isNotEmpty() && bytes > MAX_READ_BYTES) {
                    batches.add(batch)
                    batch = ArrayList()
                    bounds.setEmpty()
                    row.forEach { if (bounds.isEmpty) bounds.set(it.second) else bounds.union(it.second) }
                } else {
                    bounds.set(grown)
                }
                batch.addAll(row)
            }
            if (batch.isNotEmpty()) batches.add(batch)

            for (part in batches) {
                if (closed) break
                val union = Rect(part[0].second)
                part.forEach { union.union(it.second) }
                val bitmap = source.decode(union, sample)
                if (bitmap == null) {
                    failed = !source.isUsable()
                    break
                }
                try {
                    for ((index, region) in part) {
                        val x = (region.left - union.left) / sample
                        val y = (region.top - union.top) / sample
                        if (x >= bitmap.width || y >= bitmap.height) continue
                        val width = min((region.width() + sample - 1) / sample, bitmap.width - x)
                        val height = min((region.height() + sample - 1) / sample, bitmap.height - y)
                        val tile = Bitmap.createBitmap(bitmap, x, y, width, height)
                        // Never hand out the read bitmap itself; it is recycled below.
                        val owned = if (tile === bitmap) bitmap.copy(Bitmap.Config.ARGB_8888, false) else tile
                        results[key(sample, index)] = Pixels(owned, region)
                    }
                } finally {
                    bitmap.recycle()
                }
            }
        } catch (_: Exception) {
        } catch (_: OutOfMemoryError) {
        } finally {
            source.trim()
        }
        synchronized(this) {
            loading = false
            // Without a limit the next frame would read the same failing region again at once.
            if (closed || results.size >= regions.size) failures = 0 else failures++
            if (failed || failures >= MAX_FAILED_BATCHES) disabled = true
            for ((key, pixels) in results) {
                if (!closed && !disabled && key in desired) ready.put(key, pixels)?.bitmap?.recycle()
                else pixels.bitmap.recycle()
            }
        }
        invalidate()
    }

    private fun invalidate() {
        val current = root
        current?.lockRenderThread()
        try {
            if (!closed) callback?.run()
        } finally {
            current?.unlockRenderThread()
        }
        if (!closed) current?.requestRenderForced()
    }

    private fun clear() {
        desired = emptySet()
        textures.values.forEach { it.close() }
        textures.clear()
        ready.values.forEach { it.bitmap.recycle() }
        ready.clear()
    }

    /** Frees the tiles while something else, such as a super-resolution result, is drawn. */
    @Synchronized
    fun hide() {
        if (!closed) clear()
    }

    @Synchronized
    fun recycle() {
        if (closed) return
        closed = true
        callback = null
        clear()
        source.close()
    }

    companion object {
        /** A tile with its gutter fits one 512 x 512 texture. */
        private const val CORE = 510
        private const val TILE_BYTES = 512L * 512 * 4
        private const val MAX_TILE_BYTES = 48L * 1024 * 1024
        private const val MAX_READ_BYTES = 40L * 1024 * 1024
        private const val MAX_UPLOADS_PER_FRAME = 6
        private const val MAX_FAILED_BATCHES = 3
        private const val SQRT2 = 1.4142135f
        /** Tiles must be clearly sharper than the page bitmap to be worth reading. */
        private const val USEFUL = 0.9f

        private fun key(sample: Int, index: Int) = (sample.toLong() shl 32) or index.toLong()

        private val loader = ThreadPoolExecutor(1, 1, 30L, TimeUnit.SECONDS, LinkedBlockingQueue(16)) { task ->
            Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                task.run()
            }, "Region-detail").apply { isDaemon = true }
        }.apply { allowCoreThreadTimeOut(true) }
    }
}
