package com.hippo.ehviewer.translation

import android.app.Application
import android.content.Context
import android.os.Looper
import com.hippo.lib.glview.glrenderer.GLCanvas
import com.hippo.lib.glview.view.GLRootView
import java.lang.reflect.Proxy
import javax.microedition.khronos.opengles.GL10
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.util.concurrent.atomic.AtomicReference

/** Deterministic queue/frame ordering; does not simulate the native EGL pause handshake. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28], manifest = Config.NONE)
class GLIdleLifecycleTest {
    @Test fun frameworkEglFailureReachesTheOwningViewOnTheMainThread() {
        val root = TestRoot(RuntimeEnvironment.getApplication())
        val otherRoot = TestRoot(RuntimeEnvironment.getApplication())
        val fallbackThread = AtomicReference<Thread>()
        val otherFallbackThread = AtomicReference<Thread>()
        try {
            root.setEglStartupFailureListener { fallbackThread.set(Thread.currentThread()) }
            otherRoot.setEglStartupFailureListener { otherFallbackThread.set(Thread.currentThread()) }
            val failure = RuntimeException("eglInitialize failed").apply {
                stackTrace = arrayOf(StackTraceElement(
                    "android.opengl.GLSurfaceView\$EglHelper", "start", "GLSurfaceView.java", 985))
            }
            assertNull(runRenderFailure(root, failure))
            shadowOf(Looper.getMainLooper()).idle()
            assertSame(Looper.getMainLooper().thread, fallbackThread.get())
            assertNull(otherFallbackThread.get())
        } finally {
            root.dispose()
            otherRoot.dispose()
        }
    }

    @Test fun unrelatedRenderExceptionsKeepTheirPreviousHandler() {
        val root = TestRoot(RuntimeEnvironment.getApplication())
        try {
            root.setEglStartupFailureListener { fail("Unexpected fallback") }
            val failure = IllegalStateException("eglInitialize failed")
            assertSame(failure, runRenderFailure(root, failure))
            shadowOf(Looper.getMainLooper()).idle()
        } finally { root.dispose() }
    }

    private fun runRenderFailure(root: TestRoot, failure: RuntimeException): Throwable? {
        root.surfaceCreated(root.holder)
        val armHandler = root.events.removeFirst()
        val previousError = AtomicReference<Throwable>()
        val renderer = Thread {
            armHandler.run()
            throw failure
        }
        renderer.uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { _, error ->
            previousError.set(error)
        }
        renderer.start()
        renderer.join(5000)
        assertFalse(renderer.isAlive)
        return previousError.get()
    }

    @Test fun queuedAndNewIdleWorkWaitForTheFirstResumedFrame() {
        val root = TestRoot(RuntimeEnvironment.getApplication())
        val canvas = Proxy.newProxyInstance(GLCanvas::class.java.classLoader, arrayOf(GLCanvas::class.java)) {
            _, _, _ -> null
        } as GLCanvas
        ReflectionHelpers.setField(root, "mCanvas", canvas)
        var calls = 0
        try {
            root.addOnGLIdleListener { _, _ -> calls++; false }
            assertEquals(1, root.events.size)
            root.onPause()
            root.events.removeFirst().run() // queued before pause, delivered after it
            assertEquals(0, calls)
            root.addOnGLIdleListener { _, _ -> calls++; false }
            assertTrue(root.events.isEmpty())
            // Simulate a render request left pending when the old surface was paused.
            ReflectionHelpers.setField(root, "mRenderRequested", true)
            root.onResume()
            assertEquals(1, root.forcedFrames)
            root.addOnGLIdleListener { _, _ -> calls++; false }
            assertTrue("Old canvas allowed idle work before the resumed frame", root.events.isEmpty())
            ReflectionHelpers.callInstanceMethod<Unit>(root, "onDrawFrameLocked",
                ReflectionHelpers.ClassParameter.from(GL10::class.java, null))
            while (root.events.isNotEmpty()) root.events.removeFirst().run()
            assertEquals(3, calls)
        } finally { root.dispose() }
    }

    private class TestRoot(context: Context) : GLRootView(context) {
        val events = ArrayDeque<Runnable>()
        var forcedFrames = 0
        override fun queueEvent(event: Runnable) { events.addLast(event) }
        override fun requestRenderForced() { forcedFrames++ }
        fun dispose() = super.onDetachedFromWindow()
    }
}
