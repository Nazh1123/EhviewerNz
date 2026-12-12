package com.hippo.ehviewer.gallery

import android.content.Context
import android.graphics.BitmapFactory
import com.hippo.ehviewer.client.data.GalleryInfo
import com.hippo.lib.yorozuya.FileUtils
import com.hippo.unifile.UniFile
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import org.json.JSONObject

/** Per-gallery result manifests. All file work runs on IO; a missing manifest never creates files. */
class GalleryResultIndex private constructor(
    private val context: Context, val identity: String, private val gid: Long?,
    private var local: UniFile?, private val persist: Boolean,
) {
    enum class Kind(val key: String, val directory: String, val suffix: String) {
        TL("tl", "_translated", "_tl"), SR("sr", "_super_resolution", "_sr"),
        ORIGINAL("orn", "_original", "_orn")
    }
    data class Source(val name: String, val stamp: String = "", val uri: String = "")
    data class Hit(val file: UniFile?, val state: String, val width: Int, val height: Int,
                   val scale: Int, val persistent: Boolean, val fromOriginal: Boolean = false)
    private val cache = File(root(context), digest(identity))
    private val localParent = local?.parentFile
    private val localName = local?.name
    // Device URIs are session/cache identities, never archive-side manifest locators.
    private val manifestIdentity get() = if (identity.startsWith("archive:")) "archive" else identity
    internal val applicationContext get() = context
    private val cacheDirectory get() = checkNotNull(UniFile.fromFile(cache))
    private val locks = ResultIndexLocks.states(listOfNotNull(cacheDirectory.uri.toString(), local?.uri?.toString()))
    private fun <T> locked(block: () -> T): T = ResultIndexLocks.withStates(locks, block)
    private fun invalidateWrites(kind: Kind) { locks.forEach { it.deleted[kind.ordinal]++ } }

    /** Another stage may finish after empty archive results were deleted, including opaque SAF IDs. */
    private fun localDirectory(create: Boolean = false): UniFile? {
        val previous = local ?: return null
        if (previous.isDirectory) return previous
        val parent = localParent ?: return null
        val name = localName ?: return null
        val resolved = parent.findFile(name) ?: if (create) parent.createDirectory(name) else null
        if (resolved?.isDirectory != true) return null
        documents.remove(previous.uri.toString())
        local = resolved
        return resolved
    }

    private fun manifest(directory: UniFile): JSONObject {
        val key = directory.uri.toString()
        return documents.getOrPut(key) {
            listOf(MANIFEST, "$MANIFEST.bak").firstNotNullOfOrNull { name ->
                runCatching { directory.findFile(name)?.openInputStream()?.use {
                    val bytes = it.readBytesBounded()
                    JSONObject(String(bytes, Charsets.UTF_8)).also { json -> require(json.getInt("version") == 1); json.getJSONObject("pages") }
                } }.getOrNull()
            } ?: JSONObject().put("version", 1).put("gallery", manifestIdentity).put("pages", JSONObject())
        }
    }
    private fun commit(directory: UniFile, json: JSONObject, source: Source, kind: Kind) {
        if (identity.isNotEmpty()) json.put("gallery", manifestIdentity)
        if (json.getJSONObject("pages").length() == 0) {
            for (name in listOf(MANIFEST, "$MANIFEST.bak", "$MANIFEST.part")) directory.findFile(name)?.let { check(it.delete()) }
            documents[directory.uri.toString()] = json
            changed(json, source, kind)
            return
        }
        val temp = checkNotNull(directory.createFile("$MANIFEST.part"))
        var backup: UniFile? = null
        var published = false
        try {
            temp.openOutputStream(false).use { it.write(json.toString().toByteArray(Charsets.UTF_8)) }
            directory.findFile(MANIFEST)?.let { previous ->
                directory.findFile("$MANIFEST.bak")?.let { check(it.delete()) }
                check(previous.renameTo("$MANIFEST.bak")); backup = previous
            }
            check(temp.renameTo(MANIFEST))
            published = true
        } catch (error: Throwable) {
            backup?.renameTo(MANIFEST)
            documents.remove(directory.uri.toString())
            throw error
        } finally {
            if (!published) temp.delete() else backup?.delete()
        }
        documents[directory.uri.toString()] = json
        changed(json, source, kind)
    }
    private fun changed(json: JSONObject, source: Source, kind: Kind) {
        synchronized(documents) { revision++ }
        val changed = identity.ifEmpty { json.optString("gallery", identity) }
        val event = Change(changed, source.name, kind)
        android.os.Handler(android.os.Looper.getMainLooper()).post { listeners.forEach { it(event) } }
    }
    private fun row(json: JSONObject, source: Source, kind: Kind) =
        json.getJSONObject("pages").optJSONObject(source.name)?.optJSONObject(kind.key)
    internal data class Entry(val state: String, val stamp: String, val width: Int, val height: Int,
                              val scale: Int, val locator: String, val persistent: Boolean)
    internal data class Snapshot(val pages: Map<String, Map<Kind, List<Entry>>>) {
        fun contains(source: Source, kind: Kind) = pages[source.name]?.containsKey(kind) == true
        fun counts(): GalleryProcessingProgress.Counts {
            fun complete(kind: Kind) = pages.values.count { page ->
                page[kind]?.any { it.state == "complete" && (kind != Kind.SR || it.scale in listOf(2, 4, 8)) } == true
            }
            return GalleryProcessingProgress.Counts(complete(Kind.TL), complete(Kind.SR), complete(Kind.ORIGINAL))
        }
    }
    /** Copy metadata only. Never resolves result files or enumerates source pages. */
    internal fun snapshot(refresh: Boolean = false, names: Set<String>? = null): Snapshot = locked {
        val directories = listOfNotNull(localDirectory()?.let { it to true }, cacheDirectory to false)
        if (refresh) directories.forEach { documents.remove(it.first.uri.toString()) }
        val pages = mutableMapOf<String, MutableMap<Kind, MutableList<Entry>>>()
        for ((directory, persistent) in directories) {
            val manifest = manifest(directory).getJSONObject("pages")
            for (name in names ?: manifest.keys().asSequence().toSet()) for (kind in Kind.entries) {
                val entry = manifest.optJSONObject(name)?.optJSONObject(kind.key) ?: continue
                pages.getOrPut(name) { mutableMapOf() }.getOrPut(kind) { mutableListOf() }.add(
                    Entry(entry.optString("state", "complete"), entry.optString("stamp"),
                        entry.optInt("width"), entry.optInt("height"), entry.optInt("scale", 1),
                        entry.optString("uri"), persistent))
            }
        }
        Snapshot(pages)
    }
    private fun file(directory: UniFile, source: Source, kind: Kind, entry: JSONObject): UniFile? {
        val locator = entry.getString("uri")
        return if (locator == "done") directory.findFile(kind.directory)?.findFile(filename(source.name, kind, entry.getString("format")))
        else {
            require(locator.matches(Regex("[a-f0-9]{64}/[a-z]+\\.[a-z]+")))
            val parts = locator.split('/')
            directory.findFile(parts[0])?.findFile(parts[1])
        }
    }
    fun find(source: Source, kind: Kind): Hit? = locked {
        val localDir = localDirectory()
        val directories = listOfNotNull(localDir?.let { it to true }, cacheDirectory to false)
        val cachedFirst = kind == Kind.TL && localDir != null &&
            row(manifest(cacheDirectory), source, kind)?.optBoolean("replacement") == true
        for ((directory, persistent) in if (cachedFirst) directories.asReversed() else directories) {
            val json = manifest(directory)
            val entry = row(json, source, kind) ?: continue
            if (source.stamp.isNotEmpty() && entry.optString("stamp").isNotEmpty() && source.stamp != entry.optString("stamp")) {
                remove(directory, json, source, kind)
                continue
            }
            val image = file(directory, source, kind, entry)
            if (image == null || !image.isFile) {
                remove(directory, json, source, kind)
                continue
            }
            if (persist && local != null && !persistent) {
                if (entry.optString("state") == "partial") {
                    image.parentFile?.findFile("${kind.key}.regions")?.let { checkpoint ->
                        write(source, kind, "regions") { out -> checkpoint.openInputStream().use { it.copyTo(out) } }
                    }
                }
                write(source, kind, entry.getString("format"), entry.optInt("scale", 1),
                    entry.optBoolean("fromOriginal")) { out -> image.openInputStream().use { it.copyTo(out) } }
                return@locked find(source, kind)
            }
            if (!persistent && kind == Kind.TL) {
                TranslationCacheBudget.touch(image.uri)
                // Preserve recency across restarts without rewriting a gallery manifest on each read.
                image.uri.path?.let { File(it).setLastModified(System.currentTimeMillis()) }
            }
            if (entry.optString("state") == "skip") return@locked Hit(null, "skip", 0, 0, 1, persistent)
            return@locked Hit(image, entry.optString("state", "complete"), entry.optInt("width"),
                entry.optInt("height"), entry.optInt("scale", 1), persistent, entry.optBoolean("fromOriginal"))
        }
        null
    }
    /** Encode outside manifest locks. Deletion invalidates pending bytes before they can be published. */
    @JvmOverloads
    fun write(source: Source, kind: Kind, format: String, scale: Int = 1, fromOriginal: Boolean = false,
              writer: (OutputStream) -> Unit): UniFile =
        writeStaged(source, kind, format, scale, fromOriginal, writer)

    internal fun replaceTranslation(source: Source, format: String, writer: (OutputStream) -> Unit) =
        writeStaged(source, Kind.TL, format, 1, false, writer, replacement = true)

    fun writeOriginal(source: Source, writer: (OutputStream) -> Unit): UniFile =
        writeStaged(source, Kind.ORIGINAL, null, 1, false, writer)

    private fun writeStaged(source: Source, kind: Kind, format: String?, scale: Int, fromOriginal: Boolean,
                            writer: (OutputStream) -> Unit, replacement: Boolean = false): UniFile {
        require(if (kind == Kind.ORIGINAL) format == null || format in originalFormats.values
            else format in resultFormats)
        val epochs = locked { locks.map { it.deleted[kind.ordinal] } to cacheDeleted[kind.ordinal] }
        val staged = File.createTempFile("gallery-result-", ".part", context.cacheDir)
        try {
            staged.outputStream().use(writer)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (kind == Kind.ORIGINAL || format in setOf("png", "webp", "partial")) BitmapFactory.decodeFile(staged.path, bounds)
            if (kind == Kind.ORIGINAL || format in setOf("png", "webp")) {
                check(bounds.outWidth > 0 && bounds.outHeight > 0) { "Invalid result image" }
            }
            val extension = if (kind == Kind.ORIGINAL) {
                originalExtension(bounds)
            } else checkNotNull(format)
            return locked {
                check(locks.map { it.deleted[kind.ordinal] } == epochs.first &&
                    (persist && local != null || cacheDeleted[kind.ordinal] == epochs.second)) { "Result was deleted during encoding" }
                publish(source, kind, extension, scale, fromOriginal, staged, bounds, replacement)
            }
        } finally { staged.delete() }
    }

    /** Processing uses the saved bytes independently of the reader's current display selection. */
    internal fun copyOriginal(source: Source, target: File): Boolean {
        val hit = try {
            val result = find(source, Kind.ORIGINAL)?.takeIf { it.state == "complete" } ?: return false
            val image = result.file ?: return false
            image.openInputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
            result
        } catch (_: java.io.IOException) {
            return false
        } catch (_: SecurityException) {
            return false
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(target.path, bounds)
        if (bounds.outWidth > 0 && bounds.outHeight > 0) return true
        discardUnreadable(source, Kind.ORIGINAL, hit)
        return false
    }

    internal fun discardUnreadable(source: Source, kind: Kind, hit: Hit) = locked {
        val image = hit.file ?: return@locked
        val directory = (if (hit.persistent) localDirectory() else cacheDirectory) ?: return@locked
        val json = manifest(directory)
        val entry = row(json, source, kind) ?: return@locked
        val current = file(directory, source, kind, entry)
        if (current == null || current.uri == image.uri && !current.isFile) {
            remove(directory, json, source, kind)
            return@locked
        }
        if (current.uri != image.uri) return@locked
        // Recheck bytes under the manifest lock, so an old decode cannot discard a fresh replacement.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            current.openInputStream().use { BitmapFactory.decodeStream(it, null, bounds) }
        } catch (_: java.io.IOException) {
            return@locked
        } catch (_: SecurityException) {
            return@locked
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            GalleryProcessingProgress.forget(context, listOf(current.uri))
            removeRow(directory, json, source, kind)
        }
    }

    private fun publish(source: Source, kind: Kind, format: String, scale: Int, fromOriginal: Boolean, staged: File,
                        bounds: BitmapFactory.Options, replacement: Boolean): UniFile {
        val persistent = persist && local != null
        val directory = if (persistent) checkNotNull(localDirectory(true)) { "Result directory unavailable" } else {
            check(cache.isDirectory || cache.mkdirs()); cacheDirectory
        }
        val namedFile = persistent || kind == Kind.ORIGINAL
        val target = if (namedFile) checkNotNull(directory.createDirectory(kind.directory))
            else checkNotNull(directory.createDirectory(digest(source.name)))
        val name = if (namedFile) filename(source.name, kind, format) else "${kind.key}.$format"
        val temporary = checkNotNull(target.createFile("$name.part"))
        var backup: UniFile? = null
        var published = false
        try {
            // Native files on the same filesystem can publish staged bytes without a second copy.
            val moved = temporary.uri.takeIf { it.scheme == "file" }?.path?.let { path ->
                runCatching {
                    java.nio.file.Files.move(staged.toPath(), File(path).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                }.isSuccess
            } == true
            if (!moved) temporary.openOutputStream(false).use { out -> staged.inputStream().use { it.copyTo(out) } }
            target.findFile(name)?.let {
                target.findFile("$name.bak")?.let { oldBackup -> check(oldBackup.delete()) }
                check(it.renameTo("$name.bak")); backup = it
            }
            check(temporary.renameTo(name))
            if (format != "regions") {
                val json = manifest(directory)
                val pages = json.getJSONObject("pages")
                val page = pages.optJSONObject(source.name) ?: JSONObject().also { pages.put(source.name, it) }
                val old = page.optJSONObject(kind.key)
                val entry = JSONObject().put("uri", if (namedFile) "done" else "${digest(source.name)}/$name")
                    .put("format", format).put("state", when (format) { "partial" -> "partial"; "skip" -> "skip"; else -> "complete" })
                    .put("width", bounds.outWidth).put("height", bounds.outHeight).put("scale", scale)
                    .put("stamp", source.stamp).put("sourceId", source.uri.takeIf { it.isNotEmpty() }?.let(::digest).orEmpty())
                    .put("used", System.currentTimeMillis())
                if (replacement && !persistent && localDirectory()?.let { row(manifest(it), source, kind) } != null)
                    entry.put("replacement", true)
                if (kind == Kind.SR) entry.put("fromOriginal", fromOriginal)
                page.put(kind.key, entry)
                commit(directory, json, source, kind)
                published = true
                if (old != null && old.optString("format") != format) file(directory, source, kind, old)?.delete()
                if (kind != Kind.ORIGINAL && format != "partial") {
                    target.findFile(if (persistent) filename(source.name, kind, "regions") else "${kind.key}.regions")?.delete()
                }
                if (persistent) removeCache(source, kind)
                else if (kind == Kind.TL) {
                    val checkpoint = if (format == "partial") target.findFile("tl.regions")?.length() ?: 0L else 0L
                    TranslationCacheBudget.put(TranslationCacheBudget.Page(directory, source.name, temporary.uri,
                        temporary.length() + checkpoint, entry.getLong("used")))
                }
                record(source, kind, temporary.takeIf { kind == Kind.ORIGINAL || format in setOf("png", "webp") })
            } else published = true
        } catch (error: Throwable) {
            if (!published) {
                temporary.delete()
                backup?.renameTo(name)
                documents.remove(directory.uri.toString())
            }
            throw error
        } finally {
            if (!published) temporary.takeIf { it.name?.endsWith(".part") == true }?.delete()
            else backup?.delete()
        }
        return temporary
    }
    fun invalidate(source: Source, kind: Kind) = locked {
        invalidateWrites(kind)
        for (directory in listOfNotNull(localDirectory(), cacheDirectory)) {
            val json = manifest(directory)
            if (row(json, source, kind) != null) remove(directory, json, source, kind)
        }
    }
    /** Explicit import: merge without replacing a current result or recompressing old pixels. */
    internal fun importComplete(source: Source, kind: Kind, image: UniFile, scale: Int,
                                persistent: Boolean): Boolean = locked {
        if (find(source, kind) != null) return@locked false
        val format = image.name!!.substringAfterLast('.')
        require(format in setOf("png", "webp"))
        val directory = localDirectory(persistent)
        val target = GalleryResultIndex(context, identity, gid, directory, persistent && directory != null)
        val existing = directory?.findFile(kind.directory)?.findFile(filename(source.name, kind, format))
        if (persistent && existing?.uri == image.uri) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            image.openInputStream().use { BitmapFactory.decodeStream(it, null, bounds) }
            check(bounds.outWidth > 0 && bounds.outHeight > 0)
            val json = target.manifest(checkNotNull(directory))
            val pages = json.getJSONObject("pages")
            val page = pages.optJSONObject(source.name) ?: JSONObject().also { pages.put(source.name, it) }
            page.put(kind.key, JSONObject().put("uri", "done").put("format", format).put("state", "complete")
                .put("width", bounds.outWidth).put("height", bounds.outHeight).put("scale", scale)
                .put("stamp", source.stamp).put("sourceId", source.uri.takeIf { it.isNotEmpty() }?.let(::digest).orEmpty())
                .put("used", System.currentTimeMillis()))
            try { target.commit(directory, json, source, kind) }
            catch (error: Throwable) { documents.remove(directory.uri.toString()); throw error }
            target.record(source, kind, image)
        } else target.write(source, kind, format, scale) { out -> image.openInputStream().use { it.copyTo(out) } }
        true
    }
    private fun removeCache(source: Source, kind: Kind) {
        val json = manifest(cacheDirectory)
        if (row(json, source, kind) != null) remove(cacheDirectory, json, source, kind)
    }
    private fun remove(directory: UniFile, json: JSONObject, source: Source, kind: Kind) {
        val entry = row(json, source, kind) ?: return
        if (!directory.isDirectory) { documents.remove(directory.uri.toString()); return }
        file(directory, source, kind, entry)?.let { image ->
            if (image.exists()) check(image.delete())
            GalleryProcessingProgress.forget(context, listOf(image.uri))
        }
        val target = if (kind == Kind.ORIGINAL) null
            else if (directory.uri == local?.uri) directory.findFile(kind.directory) else directory.findFile(digest(source.name))
        target?.let { page ->
            for (extension in listOf("regions", "partial", "skip", "png", "webp"))
                page.findFile(if (directory.uri == local?.uri) filename(source.name, kind, extension) else "${kind.key}.$extension")?.delete()
            if (directory.uri != local?.uri && page.listFiles()?.isEmpty() == true) page.delete()
        }
        if (kind == Kind.ORIGINAL) directory.findFile(kind.directory)?.deleteIfEmpty()
        removeRow(directory, json, source, kind)
        if (directory.uri != local?.uri && directory.listFiles()?.isEmpty() == true) directory.delete()
    }
    private fun removeRow(directory: UniFile, json: JSONObject, source: Source, kind: Kind) {
        val pages = json.getJSONObject("pages")
        val page = pages.getJSONObject(source.name)
        if (kind == Kind.TL && page.optJSONObject(kind.key)?.optString("uri") != "done")
            TranslationCacheBudget.remove(directory, source.name)
        page.remove(kind.key)
        if (page.length() == 0) pages.remove(source.name)
        commit(directory, json, source, kind)
    }
    private fun record(source: Source, kind: Kind, file: UniFile?) {
        val galleryId = gid ?: return
        val progress = when (kind) {
            Kind.TL -> GalleryProcessingProgress.Kind.TRANSLATION
            Kind.SR -> GalleryProcessingProgress.Kind.SUPER_RESOLUTION
            Kind.ORIGINAL -> GalleryProcessingProgress.Kind.ORIGINAL
        }
        GalleryProcessingProgress.record(context, galleryId, progress, source.name, file)
    }

    /** Local scans already know URI/mtime/size. Renames with stable document IDs are preserved; deletions expire. */
    fun reconcile(sources: List<Source>) = locked {
        val byName = sources.associateBy { it.name }
        val byDocument = sources.filter { it.uri.isNotEmpty() }.groupBy { digest(it.uri) to it.stamp }
        for (directory in listOfNotNull(localDirectory(), cacheDirectory)) {
            val json = manifest(directory)
            val pages = json.getJSONObject("pages")
            for (name in pages.keys().asSequence().toList()) {
                val current = byName[name]
                if (current != null) {
                    for (kind in Kind.entries) {
                        val entry = row(json, current, kind) ?: continue
                        if (current.stamp.isNotEmpty() && entry.optString("stamp").isNotEmpty() && current.stamp != entry.optString("stamp"))
                            remove(directory, json, current, kind)
                    }
                    continue
                }
                for (kind in Kind.entries) {
                    val old = pages.optJSONObject(name)?.optJSONObject(kind.key) ?: continue
                    val matches = byDocument[old.optString("sourceId") to old.optString("stamp")].orEmpty()
                    val source = Source(name)
                    if (matches.size == 1) {
                        val next = matches.single()
                        val image = file(directory, source, kind, old)
                        if (image != null && old.optString("state") in setOf("complete", "skip")) {
                            val destination = GalleryResultIndex(context, identity, gid, local, directory.uri == local?.uri)
                            destination.write(next, kind, old.getString("format"), old.optInt("scale", 1),
                                old.optBoolean("fromOriginal")) { out -> image.openInputStream().use { it.copyTo(out) } }
                        }
                    }
                    remove(directory, json, source, kind)
                }
            }
        }
    }
    /** Only providers exposing a complete local listing may remove pages absent from that listing. */
    fun reconcile(provider: GalleryProvider2) {
        if (provider is EhGalleryProvider || provider is UpdatedGalleryProvider || provider is RangeGalleryProvider || provider.size() <= 0) return
        if (hasEntries()) reconcile((0 until provider.size()).map { source(provider, it, gid) })
    }
    fun hasEntries(): Boolean = locked {
        listOfNotNull(localDirectory(), cacheDirectory).any { manifest(it).getJSONObject("pages").length() > 0 }
    }
    companion object {
        const val MANIFEST = ".ehviewer-results.json"
        const val PREFER_EXISTING = "reader_prefer_existing_results"
        private val cacheDeleted = LongArray(Kind.entries.size)
        private val resultFormats = setOf("png", "webp", "partial", "skip", "regions")
        private val originalFormats = mapOf("image/jpeg" to "jpg", "image/png" to "png",
            "image/gif" to "gif", "image/webp" to "webp", "image/bmp" to "bmp",
            "image/heif" to "heif", "image/heic" to "heic", "image/avif" to "avif")
        private fun originalExtension(bounds: BitmapFactory.Options): String {
            check(bounds.outWidth > 0 && bounds.outHeight > 0) { "Invalid original image" }
            return checkNotNull(originalFormats[bounds.outMimeType]) { "Unsupported original image format" }
        }
        internal fun originalExtension(file: File): String {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            return originalExtension(bounds)
        }
        internal data class Change(val identity: String, val source: String, val kind: Kind)
        internal val listeners = java.util.concurrent.CopyOnWriteArraySet<(Change) -> Unit>()
        // Includes negative entries. Bounded so reading many empty galleries cannot grow this indefinitely.
        private val documents = java.util.Collections.synchronizedMap(object : LinkedHashMap<String, JSONObject>(16, .75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, JSONObject>?) = size > 48
        })
        @Volatile var revision = 0L
            private set
        internal fun dropMemory() = ResultIndexLocks.exclusive {
            documents.clear()
            TranslationCacheBudget.reset()
        }
        fun root(context: Context) = File(context.cacheDir, "gallery-results")
        internal fun digest(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }
        internal fun filename(name: String, kind: Kind, extension: String): String {
            require(if (kind == Kind.ORIGINAL) extension in originalFormats.values else extension in resultFormats)
            if (name.matches(Regex("[0-9]{1,8}"))) return name + kind.suffix + ".$extension"
            var base = FileUtils.sanitizeFilename(name.substringAfterLast('/'))
            while (base.toByteArray(Charsets.UTF_8).size > 180)
                base = base.substring(0, base.offsetByCodePoints(base.length, -1))
            return base + "-" + digest(name).take(12) + kind.suffix + ".$extension"
        }
        private fun java.io.InputStream.readBytesBounded(): ByteArray {
            val out = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
            while (true) { val n = read(buffer); if (n < 0) break; require(out.size() + n <= 16 * 1024 * 1024); out.write(buffer, 0, n) }
            return out.toByteArray()
        }
        fun source(provider: GalleryProvider2, page: Int, gid: Long?): Source {
            val image = provider.getPreviewFile(page)
            val remote = provider is EhGalleryProvider || provider is UpdatedGalleryProvider || provider is RangeGalleryProvider
            val name = if (gid != null && gid > 0) image?.name?.takeIf { it.matches(Regex("\\d{8}\\.[^.]+")) }?.substringBefore('.')
                ?: if (remote) provider.getTranslationFilename(page) else provider.getResultPageName(page)
                else provider.getResultPageName(page)
            return Source(name, if (remote) "" else image?.let { "${it.length()}:${it.lastModified()}" }
                ?: provider.getResultSourceStamp(page), image?.uri?.toString().orEmpty())
        }
        fun open(context: Context, identity: String, gid: Long?, local: UniFile?, persist: Boolean) =
            GalleryResultIndex(context.applicationContext, identity, gid, local, persist)
        // Workers use visible offsets, persisted results always use the original gallery and page.
        internal fun taskIdentity(provider: GalleryProvider2, info: GalleryInfo?): String {
            val gallery = identity(provider, info)
            if (info == null) return gallery
            return when (provider) {
                is RangeGalleryProvider, is UpdatedGalleryProvider -> checkNotNull(provider.translationIdentity)
                is EhGalleryProvider -> if (provider.isUpdatesOnly) checkNotNull(provider.translationIdentity) else gallery
                else -> gallery
            }
        }
        fun identity(provider: GalleryProvider2, info: GalleryInfo?) = info?.let { "gallery:${it.gid}" }
            ?: provider.translationIdentity ?: "reader:${System.identityHashCode(provider)}"
        @JvmStatic fun clearCache(context: Context, kind: Kind) = ResultIndexLocks.exclusive {
            cacheDeleted[kind.ordinal]++
            if (kind == Kind.TL) TranslationCacheBudget.reset()
            for (gallery in root(context).listFiles().orEmpty()) {
                val index = GalleryResultIndex(context, "", null, null, false)
                val directory = checkNotNull(UniFile.fromFile(gallery))
                index.clearDirectory(directory, kind)
                cleanOrphans(gallery, index.manifest(directory), kind)
            }
        }
        private fun cleanOrphans(gallery: File, json: JSONObject, kind: Kind) {
            if (kind == Kind.ORIGINAL) {
                val pages = json.getJSONObject("pages")
                val expected = pages.keys().asSequence().mapNotNull { name ->
                    pages.getJSONObject(name).optJSONObject(kind.key)?.let { filename(name, kind, it.getString("format")) }
                }.toSet()
                val folder = File(gallery, kind.directory)
                for (file in folder.listFiles().orEmpty()) if (file.isFile && file.name !in expected) {
                    check(file.delete()) { "Cannot remove orphan original result" }
                }
                if (folder.listFiles()?.isEmpty() == true) folder.delete()
                return
            }
            val expected = mutableMapOf<String, Set<String>>()
            val pages = json.getJSONObject("pages")
            for (name in pages.keys()) pages.getJSONObject(name).optJSONObject(kind.key)?.let {
                expected[digest(name)] = setOf("${kind.key}.${it.getString("format")}") +
                    if (it.optString("state") == "partial") setOf("${kind.key}.regions") else emptySet()
            }
            for (page in gallery.listFiles().orEmpty().filter { it.isDirectory && it.name.matches(Regex("[a-f0-9]{64}")) }) {
                for (file in page.listFiles().orEmpty()) if (file.name.startsWith("${kind.key}.") && file.name !in expected[page.name].orEmpty())
                    check(file.delete()) { "Cannot remove orphan result" }
                if (page.listFiles()?.isEmpty() == true) page.delete()
            }
            if (gallery.listFiles()?.isEmpty() == true) gallery.delete()
        }
        private fun GalleryResultIndex.clearDirectory(directory: UniFile, kind: Kind) {
            invalidateWrites(kind)
            val json = manifest(directory)
            for (name in json.getJSONObject("pages").keys().asSequence().toList()) remove(directory, json, Source(name), kind)
            // Also retire a pre-existing empty manifest (there may be no rows to visit).
            if (directory.isDirectory && json.getJSONObject("pages").length() == 0) {
                val stored = directory.findFile(MANIFEST) ?: directory.findFile("$MANIFEST.bak")
                val empty = stored == null || runCatching {
                    stored.openInputStream().use { input ->
                        val persisted = JSONObject(String(input.readBytesBounded(), Charsets.UTF_8))
                        persisted.getInt("version") == 1 && persisted.getJSONObject("pages").length() == 0
                    }
                }.getOrDefault(false)
                if (empty) commit(directory, json, Source(""), kind)
            }
        }

        /** Files are never removed here. Indexed writers share this guard with directory cleanup. */
        private fun pruneEmptyTree(directory: UniFile) {
            if (!directory.exists()) return
            check(directory.isDirectory) { "Expected a result directory" }
            val children = checkNotNull(directory.listFiles()) { "Cannot inspect result directory" }
            for (child in children) if (child.isDirectory) pruneEmptyTree(child)
            if (checkNotNull(directory.listFiles()) { "Cannot inspect result directory" }.isEmpty()) {
                check(directory.deleteIfEmpty() || !directory.exists()) { "Cannot remove empty result directory" }
                documents.remove(directory.uri.toString())
            }
        }

        internal fun pruneEmptyDirectories(directory: UniFile) = ResultIndexLocks.exclusive { pruneEmptyTree(directory) }
        internal fun trimTranslations(context: Context, limit: Long) {
            if (!TranslationCacheBudget.scanDue() && TranslationCacheBudget.oldestOver(limit) == null) return
            ResultIndexLocks.exclusive {
                if (TranslationCacheBudget.scanDue()) prune(context, Kind.TL, limit)
                else evictTranslations(context, limit)
            }
        }

        private fun evictTranslations(context: Context, limit: Long) {
            val index = GalleryResultIndex(context, "", null, null, false)
            while (true) {
                val page = TranslationCacheBudget.oldestOver(limit) ?: break
                index.remove(page.directory, index.manifest(page.directory), Source(page.name), Kind.TL)
                // The system may already have removed this cache folder.
                TranslationCacheBudget.remove(page.directory, page.name)
            }
        }

        @JvmStatic fun prune(context: Context, kind: Kind, limit: Long) = ResultIndexLocks.exclusive {
            data class Candidate(val index: GalleryResultIndex, val dir: UniFile, val json: JSONObject, val source: Source, val image: android.net.Uri, val size: Long, val used: Long)
            val candidates = mutableListOf<Candidate>()
            for (gallery in root(context).listFiles().orEmpty()) {
                val index = GalleryResultIndex(context, "", null, null, false)
                val dir = checkNotNull(UniFile.fromFile(gallery)); val json = index.manifest(dir)
                cleanOrphans(gallery, json, kind)
                for (name in json.getJSONObject("pages").keys().asSequence().toList()) {
                    val source = Source(name); val entry = index.row(json, source, kind) ?: continue
                    val image = index.file(dir, source, kind, entry)
                    if (image?.isFile != true) {
                        index.remove(dir, json, source, kind); continue
                    }
                    val bytes = if (kind == Kind.ORIGINAL) image.length() else dir.findFile(digest(name))?.listFiles().orEmpty()
                        .filter { it.name?.startsWith("${kind.key}.") == true }.sumOf { it.length() }
                    val used = if (kind == Kind.TL) maxOf(image.lastModified(), entry.optLong("used")) else entry.optLong("used")
                    candidates += Candidate(index, dir, json, source, image.uri, bytes, used)
                }
            }
            if (kind == Kind.TL) {
                TranslationCacheBudget.replace(candidates.map { TranslationCacheBudget.Page(it.dir, it.source.name, it.image, it.size, it.used) })
                evictTranslations(context, limit)
                return@exclusive
            }
            var size = candidates.sumOf { it.size }
            for (candidate in candidates.sortedBy { it.used }) if (size > limit) {
                candidate.index.remove(candidate.dir, candidate.json, candidate.source, kind); size -= candidate.size
            }
        }
        /** Called only after a pToken-verified original was copied into its new numbered position. */
        @JvmStatic fun copyPage(context: Context, sourceGid: Long, targetGid: Long, oldName: String, newName: String,
                                sourceDir: UniFile, targetDir: UniFile) = ResultIndexLocks.exclusive {
            val source = open(context, "gallery:$sourceGid", sourceGid, sourceDir, false)
            for (kind in Kind.entries) {
                val hit = source.find(Source(oldName), kind) ?: continue
                val target = open(context, "gallery:$targetGid", targetGid, targetDir, hit.persistent)
                if (hit.state == "skip") {
                    target.write(Source(newName), kind, "skip") { it.write("skipped".toByteArray()) }
                    continue
                }
                if (hit.state != "complete") continue
                val file = hit.file ?: continue
                target.write(Source(newName), kind, file.name!!.substringAfterLast('.'), hit.scale, hit.fromOriginal) {
                    out -> file.openInputStream().use { it.copyTo(out) }
                }
            }
        }
        @JvmStatic fun clearCachedGallery(context: Context, gid: Long) = ResultIndexLocks.exclusive {
            val index = open(context, "gallery:$gid", gid, null, false)
            Kind.entries.forEach(index::invalidateWrites)
            if (index.cache.isDirectory) for (kind in Kind.entries) index.clearDirectory(index.cacheDirectory, kind)
        }
        @JvmStatic fun invalidatePage(context: Context, gid: Long, page: Int, directory: UniFile?) {
            val index = open(context, "gallery:$gid", gid, directory, false)
            val source = Source(com.hippo.ehviewer.spider.SpiderDen.generateImageFilename(page, ""))
            for (kind in listOf(Kind.TL, Kind.SR)) index.invalidate(source, kind)
        }
        @JvmStatic @JvmOverloads fun deleteKind(context: Context, gid: Long, directory: UniFile?, kind: Kind,
                                              deleteEmptyRoot: Boolean = false) = ResultIndexLocks.exclusive {
            val index = open(context, "gallery:$gid", gid, directory, false)
            index.invalidateWrites(kind)
            for (root in listOfNotNull(directory, index.cacheDirectory.takeIf { index.cache.isDirectory })) {
                index.clearDirectory(root, kind)
                if (kind == Kind.ORIGINAL) {
                    val extras = originalResultFiles(root)
                    for (file in extras) check(file.delete() || !file.exists()) { "Cannot remove original result" }
                    if (extras.isNotEmpty()) GalleryProcessingProgress.forget(context, extras.map { it.uri })
                    root.findFile(kind.directory)?.let(::pruneEmptyTree)
                }
            }
            directory?.findFile(kind.directory)?.let(::pruneEmptyTree)
            if (deleteEmptyRoot && directory?.isDirectory == true) {
                // Clean old empty type directories too; retain every non-result/other-result file.
                for (other in Kind.entries) directory.findFile(other.directory)?.let(::pruneEmptyTree)
                val children = checkNotNull(directory.listFiles()) { "Cannot inspect archive results" }
                if (children.isEmpty()) {
                    check(directory.deleteIfEmpty() || !directory.exists()) { "Cannot remove empty archive results" }
                    documents.remove(directory.uri.toString())
                }
            }
        }
        internal fun deleteCachedKind(context: Context, identity: String, kind: Kind) = ResultIndexLocks.exclusive {
            val index = open(context, identity, null, null, false)
            index.invalidateWrites(kind)
            if (index.cache.isDirectory) {
                index.clearDirectory(index.cacheDirectory, kind)
                if (index.cache.isDirectory) pruneEmptyTree(index.cacheDirectory)
            }
        }
        internal fun files(context: Context, gid: Long?, directory: UniFile?, kind: Kind,
                           identity: String = "gallery:$gid"): List<UniFile> = ResultIndexLocks.exclusive {
            val index = open(context, identity, gid, directory, false)
            val files = mutableListOf<UniFile>()
            for (dir in listOfNotNull(directory, index.cacheDirectory)) {
                if (kind == Kind.ORIGINAL) {
                    files.addAll(originalResultFiles(dir))
                    continue
                }
                val json = index.manifest(dir)
                for (name in json.getJSONObject("pages").keys()) {
                    index.row(json, Source(name), kind)?.let { index.file(dir, Source(name), kind, it)?.let(files::add) }
                    if (dir.uri != directory?.uri) dir.findFile(digest(name))?.findFile("${kind.key}.regions")?.let(files::add)
                }
            }
            files
        }
        private fun originalResultFiles(root: UniFile): List<UniFile> {
            val folder = root.findFile(Kind.ORIGINAL.directory)?.takeIf { it.isDirectory } ?: return emptyList()
            return checkNotNull(folder.listFiles()) { "Original results unavailable" }.filter { file ->
                val name = file.name?.removeSuffix(".part")?.removeSuffix(".bak") ?: return@filter false
                file.isFile && name.substringBeforeLast('.').endsWith(Kind.ORIGINAL.suffix) &&
                    name.substringAfterLast('.') in originalFormats.values
            }
        }
        @JvmStatic fun deleteGallery(context: Context, gid: Long, directory: UniFile?) = ResultIndexLocks.exclusive {
            val index = open(context, "gallery:$gid", gid, directory, false)
            Kind.entries.forEach(index::invalidateWrites)
            for (kind in Kind.entries) {
                directory?.let { index.clearDirectory(it, kind) }
                if (index.cache.isDirectory) index.clearDirectory(index.cacheDirectory, kind)
            }
        }
    }
}
