package com.hippo.lib.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import java.io.FileInputStream

/**
 * The encoded file behind a page that was decoded smaller than its source, so zooming in can
 * read full-resolution regions instead of magnifying the sampled bitmap.
 *
 * Holds its own descriptor: the file may already be unlinked (archive pages) or replaced.
 * Reference counted by the image and by every texture that draws its regions.
 */
class ImageRegionSource private constructor(
    private val descriptor: ParcelFileDescriptor,
    /** Oriented source size, as the page decoder reported it. */
    val width: Int,
    val height: Int,
) {
    private var references = 1
    private var decoding = false
    private var unusable = false
    private var decoder: BitmapRegionDecoder? = null

    @Synchronized
    fun retain(): ImageRegionSource? {
        if (references <= 0) return null
        references++
        return this
    }

    fun close() {
        synchronized(this) {
            if (references <= 0) return
            references--
            // A region read in progress releases the decoder when it returns.
            if (references > 0 || decoding) return
        }
        release()
    }

    /** IO thread only. Returns null once the source turned out unusable or was closed. */
    fun decode(region: Rect, sample: Int): Bitmap? {
        val current = synchronized(this) {
            if (references <= 0 || unusable) return null
            val opened = decoder ?: open() ?: return null
            decoding = true
            opened
        }
        try {
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            return current.decodeRegion(region, options)
        } catch (_: Exception) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        } finally {
            val closed = synchronized(this) {
                decoding = false
                references <= 0
            }
            if (closed) release()
        }
    }

    @Synchronized
    fun isUsable(): Boolean = references > 0 && !unusable

    /**
     * Drops the decoder between batches of reads. A progressive JPEG decoder keeps buffers for
     * the whole image after a region read, hundreds of megabytes for a large photo, and every
     * region read decodes the whole file again anyway.
     */
    fun trim() {
        val opened = synchronized(this) {
            if (decoding) return
            val current = decoder
            decoder = null
            current
        }
        opened?.recycle()
    }

    /** Called with the lock held; only the first region read pays for it. */
    @Suppress("DEPRECATION")
    private fun open(): BitmapRegionDecoder? {
        try {
            // The page decoder applies EXIF orientation, the region decoder does not.
            rewind()
            val orientation = try {
                ExifInterface(descriptor.fileDescriptor)
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } catch (_: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }
            if (orientation != ExifInterface.ORIENTATION_NORMAL &&
                orientation != ExifInterface.ORIENTATION_UNDEFINED
            ) {
                unusable = true
                return null
            }
            rewind()
            val opened = BitmapRegionDecoder.newInstance(descriptor.fileDescriptor, false)
            if (opened == null || opened.width != width || opened.height != height) {
                opened?.recycle()
                unusable = true
                return null
            }
            decoder = opened
            return opened
        } catch (_: Exception) {
            unusable = true
            return null
        } catch (_: OutOfMemoryError) {
            unusable = true
            return null
        }
    }

    /** Readers that stream from the shared descriptor rather than map it start at its offset. */
    private fun rewind() {
        try {
            Os.lseek(descriptor.fileDescriptor, 0L, OsConstants.SEEK_SET)
        } catch (_: Exception) {
        }
    }

    private fun release() {
        val opened = synchronized(this) {
            val current = decoder
            decoder = null
            current
        }
        opened?.recycle()
        try {
            descriptor.close()
        } catch (_: Exception) {
        }
    }

    companion object {
        /** Null where the stream has no descriptor to share, such as in host unit tests. */
        @JvmStatic
        fun create(source: FileInputStream, width: Int, height: Int): ImageRegionSource? {
            if (width <= 0 || height <= 0) return null
            return try {
                ImageRegionSource(ParcelFileDescriptor.dup(source.fd), width, height)
            } catch (_: Exception) {
                null
            } catch (_: LinkageError) {
                null
            }
        }
    }
}
