package com.hippo.ehviewer.download

import android.os.Handler
import android.os.Looper
import android.os.Message
import com.hippo.ehviewer.EhApplication
import com.hippo.ehviewer.client.data.TorrentDownloadMessage
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(application = DownloadTorrentManagerTest.TestApplication::class, sdk = [28])
class DownloadTorrentManagerTest {
    @get:Rule val temporary = TemporaryFolder()
    private val app get() = RuntimeEnvironment.getApplication()
    private val manager get() = DownloadTorrentManager.get(OkHttpClient.Builder()
        .readTimeout(2, TimeUnit.SECONDS).retryOnConnectionFailure(false).build())

    @Test
    fun concurrentDownloadsWithCollidingTitlesKeepSeparateFilesAndCallbacks() {
        val dir = temporary.newFolder()
        val oldFile = File(dir, "AB.torrent").apply { writeText("legacy") }
        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) = if (request.path == "/first") {
                    MockResponse().setBody("first").setBodyDelay(250, TimeUnit.MILLISECONDS)
                } else {
                    MockResponse().setBody("second")
                }
            }
            val firstUrl = server.url("/first").toString()
            val secondUrl = server.url("/second").toString()
            val first = download(firstUrl, dir, "A:B")
            assertFalse(EhApplication.addDownloadTorrent(app, firstUrl))
            val second = download(secondUrl, dir, "AB")

            val firstFile = first.completedFile()
            val secondFile = second.completedFile()
            assertNotEquals(firstFile, secondFile)
            assertEquals("first", firstFile.readText())
            assertEquals("second", secondFile.readText())
            assertEquals("legacy", oldFile.readText())
            assertEquals(firstFile, download(firstUrl, dir, "A:B").completedFile())
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun incompleteResponseLeavesNoReusableFileAndCanBeRetried() {
        val dir = temporary.newFolder()
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("partial".repeat(1024))
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
            val url = server.url("/torrent").toString()
            assertTrue(download(url, dir, "gallery").terminalMessage().failed)
            assertTrue(dir.listFiles()!!.isEmpty())

            server.enqueue(MockResponse().setBody("complete"))
            assertEquals("complete", download(url, dir, "gallery").completedFile().readText())
        }
    }

    private fun download(url: String, dir: File, title: String): DownloadObserver {
        val observer = DownloadObserver()
        assertTrue(EhApplication.addDownloadTorrent(app, url))
        manager.download(url, dir.path, title, observer, app)
        return observer
    }

    private class DownloadObserver : Handler(Looper.getMainLooper()) {
        private val terminal = LinkedBlockingQueue<TorrentDownloadMessage>()

        override fun sendMessageAtTime(msg: Message, uptimeMillis: Long): Boolean {
            val result = msg.data.getParcelable<TorrentDownloadMessage>("torrent_download_message")!!
            if (result.failed || result.progress == 100) terminal.add(result)
            return true
        }

        fun terminalMessage(): TorrentDownloadMessage =
            checkNotNull(terminal.poll(8, TimeUnit.SECONDS)) { "Torrent download did not finish" }

        fun completedFile(): File {
            val result = terminalMessage()
            assertFalse(result.failed)
            return File(checkNotNull(result.path))
        }
    }

    class TestApplication : EhApplication() {
        override fun onCreate() = Unit
    }
}
