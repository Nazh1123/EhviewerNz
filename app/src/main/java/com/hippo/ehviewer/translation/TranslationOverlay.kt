package com.hippo.ehviewer.translation

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.hippo.unifile.UniFile

/** Turns an owned full render into a sparse overlay, retaining repaired background and glyphs. */
internal object TranslationOverlay {
    /** Only the texture copy is sampled. Disk output and inference keep their source resolution. */
    fun decode(file: UniFile, limit: Int): Bitmap? {
        require(limit >= 4)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        file.openInputStream().use { BitmapFactory.decodeStream(it, null, options) }
        val w = options.outWidth.toLong()
        val h = options.outHeight.toLong()
        if (w <= 0 || h <= 0) return null
        var sample = 1
        while (((w + sample - 1) / sample) * ((h + sample - 1) / sample) > limit / 4) {
            if (sample > Int.MAX_VALUE / 2) return null
            sample *= 2
        }
        options.inJustDecodeBounds = false
        options.inSampleSize = sample
        return file.openInputStream().use { BitmapFactory.decodeStream(it, null, options) }
    }

    fun extract(original: Bitmap, rendered: Bitmap): Bitmap {
        require(original.width == rendered.width && original.height == rendered.height)
        require(original !== rendered)
        val width = rendered.width
        val source = IntArray(width)
        val output = IntArray(width)
        rendered.setHasAlpha(true)
        for (y in 0 until rendered.height) {
            original.getPixels(source, 0, width, 0, y, width, 1)
            rendered.getPixels(output, 0, width, 0, y, width, 1)
            for (x in 0 until width) if (output[x] == source[x]) output[x] = 0
            rendered.setPixels(output, 0, width, 0, y, width, 1)
        }
        return rendered
    }
}
