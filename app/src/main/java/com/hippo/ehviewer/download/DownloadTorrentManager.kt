package com.hippo.ehviewer.download

import android.content.Context
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.util.Log
import com.hippo.ehviewer.EhApplication
import com.hippo.ehviewer.client.data.TorrentDownloadMessage
import com.hippo.lib.yorozuya.FileUtils as YorozuyaFileUtils
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.ByteString.Companion.encodeUtf8
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets

/**
 * 文件下载工具
 */
class DownloadTorrentManager private constructor(private val okHttpClient: OkHttpClient) {
    fun download(url: String, saveDir: String, title: String?, handler: Handler?, context: Context) {
        val name = createTorrentFileName(title, url)
        val dir = File(saveDir)
        val file = File(dir, name)
        val application = context.applicationContext

        fun report(progress: Int, failed: Boolean = false) {
            sendMessage(handler, file.path, saveDir, name, progress, failed)
        }

        fun finish(failed: Boolean) {
            EhApplication.removeDownloadTorrent(application, url)
            report(if (failed) -1 else 100, failed)
        }

        try {
            if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) {
                throw IOException("Unable to create the torrent directory")
            }
            if (file.isFile && file.length() > 0L) {
                finish(false)
                return
            }
            val request = Request.Builder().url(url).build()
            report(0)
            okHttpClient.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = finish(true)

                override fun onResponse(call: Call, response: Response) {
                    var published = false
                    try {
                        response.use {
                            if (!it.isSuccessful) throw IOException("Torrent download returned HTTP ${it.code()}")
                            val body = it.body() ?: throw IOException("Missing torrent body")
                            val temp = File.createTempFile(".torrent-", ".part", dir)
                            try {
                                val total = body.contentLength()
                                val buffer = ByteArray(8192)
                                var received = 0L
                                temp.outputStream().use { output ->
                                    val input = body.byteStream()
                                    while (true) {
                                        val count = input.read(buffer)
                                        if (count == -1) break
                                        output.write(buffer, 0, count)
                                        received += count
                                        if (total > 0) {
                                            report((received.toDouble() / total * 100).toInt().coerceAtMost(99))
                                        }
                                    }
                                }
                                if (received == 0L || (total >= 0L && received != total)) {
                                    throw IOException("Incomplete torrent")
                                }
                                if (!temp.renameTo(file)) throw IOException("Unable to publish the torrent")
                                published = true
                            } finally {
                                if (!published) temp.delete()
                            }
                        }
                    } catch (e: IOException) {
                        Log.w(TAG, "Unable to save torrent", e)
                    } catch (e: SecurityException) {
                        Log.w(TAG, "Unable to access torrent storage", e)
                    } finally {
                        finish(!published)
                    }
                }
            })
        } catch (e: IOException) {
            finish(true)
        } catch (e: SecurityException) {
            finish(true)
        } catch (e: IllegalArgumentException) {
            finish(true)
        }
    }

    private fun sendMessage(
        handler: Handler?,
        path: String,
        dir: String,
        name: String,
        progress: Int,
        failed: Boolean
    ) {
        val result = handler?.obtainMessage() ?: return
        val data = Bundle()

        val message = TorrentDownloadMessage()

        message.failed = failed
        message.progress = progress
        message.dir = dir
        message.path = path
        message.name = name

        data.putParcelable("torrent_download_message", message)

        result.data = data

        result.sendToTarget()
    }

    companion object {
        private val TAG: String = DownloadTorrentManager::class.java.name
        private var downloadTorrentManager: DownloadTorrentManager? = null
        @JvmStatic
        fun get(okHttpClient: OkHttpClient): DownloadTorrentManager {
            if (downloadTorrentManager == null) {
                downloadTorrentManager = DownloadTorrentManager(okHttpClient)
            }
            return downloadTorrentManager!!
        }

        val sDCardPath: String
            /**
             * 获取SD卡路径
             *
             * @return
             */
            get() {
                val sdCardPath = Environment.getExternalStorageDirectory()
                    .absolutePath + File.separator
                Log.i(
                    TAG,
                    "getSDCardPath:$sdCardPath"
                )
                return sdCardPath
            }

        /**
         * url
         * 从下载连接中解析出文件名
         */
        fun getNameFromUrl(url: String): String {
            return url.substring(url.lastIndexOf("/") + 1)
        }

        private const val TORRENT_SUFFIX = ".torrent"
        /**
         * 为地址摘要留出空间，避免同名或截断后的标题复用另一份种子。
         */
        @JvmStatic
        fun createTorrentFileName(displayName: String?, url: String): String {
            val suffix = " [${url.encodeUtf8().sha256().hex()}]$TORRENT_SUFFIX"
            val title = YorozuyaFileUtils.sanitizeFilename(displayName.orEmpty()).trim().ifEmpty {
                val urlName = getNameFromUrl(url.substringBefore('#').substringBefore('?'))
                    .removeSuffix(TORRENT_SUFFIX)
                YorozuyaFileUtils.sanitizeFilename(urlName).trim().ifEmpty { "torrent" }
            }
            val base = truncateUtf8ToMaxBytes(title, 255 - suffix.length).trimEnd()
            return base + suffix
        }

        /**
         * 按 UTF-8 字节截断标题，并保持代理对完整，给 `.torrent` 留出后缀空间。
         */
        private fun truncateUtf8ToMaxBytes(s: String?, maxBytes: Int): String {
            if (s.isNullOrEmpty() || maxBytes <= 0) {
                return s ?: ""
            }
            var byteCount = 0
            var cutCharEnd = 0
            var i = 0
            while (i < s.length) {
                val ch = s[i]
                val charUtf8Bytes: Int
                val charWidth: Int
                when {
                    ch.code <= 0x7F -> {
                        charUtf8Bytes = 1
                        charWidth = 1
                    }
                    ch.code <= 0x7FF -> {
                        charUtf8Bytes = 2
                        charWidth = 1
                    }
                    Character.isHighSurrogate(ch) -> {
                        charUtf8Bytes = 4
                        charWidth = 2
                        if (i + 1 >= s.length) {
                            break
                        }
                    }
                    else -> {
                        charUtf8Bytes = 3
                        charWidth = 1
                    }
                }
                if (byteCount + charUtf8Bytes > maxBytes) {
                    break
                }
                byteCount += charUtf8Bytes
                i += charWidth
                cutCharEnd = i
            }
            return if (cutCharEnd < s.length) s.substring(0, cutCharEnd) else s
        }
    }
}
