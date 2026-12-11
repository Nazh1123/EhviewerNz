package com.hippo.lib.image

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.hippo.ehviewer.Settings
import java.io.File
import java.io.FileInputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageRegionSourceTest {
    private lateinit var file: File

    @Before fun setup() {
        val context = RuntimeEnvironment.getApplication()
        ReflectionHelpers.setStaticField(Settings::class.java, "sSettingsPre",
            context.getSharedPreferences("image-region", Context.MODE_PRIVATE))
        Settings.putExperimentalAnimatedWebpEnabled(false)
        val bitmap = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED)
        Canvas(bitmap).drawRect(300f, 0f, 600f, 400f, Paint().apply { color = Color.BLUE })
        file = File.createTempFile("region-", ".png", context.cacheDir)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    @After fun cleanup() {
        ReflectionHelpers.setStaticField(Settings::class.java, "sSettingsPre", null)
        file.delete()
    }

    private fun decode(screen: Int): Image {
        Image.screenWidth = screen
        Image.screenHeight = screen
        return FileInputStream(file).use { checkNotNull(Image.decode(it, false)) }
    }

    @Test fun sampledPagesKeepFullResolutionRegionsUntilRecycled() {
        val image = decode(100)
        try {
            assertTrue("${image.width}", image.width < 600)
            assertEquals(600, image.sourceWidth)
            assertEquals(400, image.sourceHeight)
            val source = image.retainRegionSource()
            assumeTrue("The host cannot share file descriptors", source != null)
            try {
                // Robolectric's region decoder returns a blank region-sized bitmap and ignores the
                // sample, so only reading is checked here; the reader checks pixels on a device.
                val left = checkNotNull(source!!.decode(Rect(0, 0, 300, 400), 1))
                try {
                    assertEquals(300, left.width)
                    assertEquals(400, left.height)
                } finally {
                    left.recycle()
                }
                // Reopening after trim() is checked on a device: Robolectric's region decoder
                // closes the shared descriptor when it is recycled, the platform one maps it.
            } finally {
                source?.close()
            }
        } finally {
            image.recycle()
        }
        assertNull(image.retainRegionSource())
    }

    @Test fun fullSizePagesNeedNoRegions() {
        val image = decode(4000)
        try {
            assertEquals(600, image.width)
            assertNull(image.retainRegionSource())
        } finally {
            image.recycle()
        }
    }

    @Test fun aClosedSourceReadsNothing() {
        val image = decode(100)
        val source = image.retainRegionSource()
        assumeTrue(source != null)
        image.recycle()
        source!!.close()
        assertNull(source.decode(Rect(0, 0, 10, 10), 1))
    }
}
