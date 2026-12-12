package com.hippo.ehviewer.gallery

import android.app.Application
import android.graphics.Bitmap
import com.hippo.unifile.UniFile
import java.io.File
import java.io.ByteArrayOutputStream
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryResultIndexTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private lateinit var gallery: File
    private val source = GalleryResultIndex.Source("chapter/001.jpg", "123:456", "content://document/one")
    private val tl = GalleryResultIndex.Kind.TL
    private val sr = GalleryResultIndex.Kind.SR
    @Before fun setUp() {
        GalleryResultIndex.root(app).deleteRecursively()
        GalleryResultIndex.dropMemory()
        gallery = File(app.filesDir, "test-gallery").apply { deleteRecursively(); mkdirs() }
    }
    private fun index(persist: Boolean = false, id: String = "test") = GalleryResultIndex.open(
        app, id, null, checkNotNull(UniFile.fromFile(gallery)), persist)
    private fun png(width: Int = 16, height: Int = 24): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return try { ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray() }
        finally { bitmap.recycle() }
    }

    @Test fun originalDownloadKeepsSourceBytesAndUsesTheSharedManifest() {
        val source = GalleryResultIndex.Source("00000024")
        val readingFile = File(gallery, "00000024.png").apply { writeBytes(png(8, 8)) }
        val readingBytes = readingFile.readBytes()
        val originalBytes = png(24, 32)
        val writer = index(persist = true)
        writer.write(source, tl, "png") { it.write(png()) }
        writer.writeOriginal(source) { it.write(originalBytes) }

        val downloaded = File(gallery, "_original/00000024_orn.png")
        assertArrayEquals(originalBytes, downloaded.readBytes())
        assertArrayEquals(readingBytes, readingFile.readBytes())
        GalleryResultIndex.dropMemory()
        val reader = index()
        assertNotNull(reader.find(source, tl)?.file)
        assertEquals(downloaded.name, reader.find(source, GalleryResultIndex.Kind.ORIGINAL)?.file?.name)

        assertThrows(IllegalStateException::class.java) {
            writer.writeOriginal(source) { it.write("<html>Download error</html>".toByteArray()) }
        }
        assertArrayEquals(originalBytes, downloaded.readBytes())
        assertArrayEquals(readingBytes, readingFile.readBytes())
    }

    @Test fun downloadedOriginalIsCopiedForProcessingAndEnhancementRetainsItsProvenance() {
        val original = png(16, 24)
        val input = File(app.cacheDir, "processing-input")
        val local = index(persist = true)
        val cached = index()
        assertFalse(local.copyOriginal(source, input))
        local.writeOriginal(source) { it.write(original) }
        assertTrue(cached.copyOriginal(source, input))
        assertArrayEquals(original, input.readBytes())

        cached.write(source, sr, "png", scale = 2, fromOriginal = true) { it.write(png(32, 48)) }
        assertTrue(local.find(source, sr)?.persistent == true)
        GalleryResultIndex.dropMemory()
        assertTrue(index().find(source, sr)?.fromOriginal == true)
        local.write(source, sr, "png", scale = 2) { it.write(png(32, 48)) }
        assertFalse(index().find(source, sr)?.fromOriginal == true)
    }

    @Test fun manifestCountsDeduplicateCompletedPagesAcrossStorageAndIgnoreCheckpoints() {
        val page = GalleryResultIndex.Source("00000001")
        val other = GalleryResultIndex.Source("00000002")
        val original = GalleryResultIndex.Kind.ORIGINAL
        val local = index(persist = true)
        val cached = index()
        local.write(page, tl, "png") { it.write(png()) }
        cached.write(page, tl, "png") { it.write(png()) }
        cached.write(other, tl, "partial") { it.write(png()) }
        local.write(page, sr, "png", 2) { it.write(png()) }
        local.writeOriginal(page) { it.write(png()) }
        cached.writeOriginal(other) { it.write(png()) }
        assertEquals(GalleryProcessingProgress.Counts(1, 1, 2), local.snapshot(refresh = true).counts())

        val hit = checkNotNull(local.find(page, original))
        File(gallery, "_original/00000001_orn.png").writeText("invalid image")
        local.discardUnreadable(page, original, hit)
        assertEquals(GalleryProcessingProgress.Counts(1, 1, 1), local.snapshot(refresh = true).counts())
        assertNotNull(local.find(page, tl))
        assertTrue(File(gallery, "_original/00000001_orn.png").isFile)

        local.writeOriginal(page) { it.write(png(48, 32)) }
        local.discardUnreadable(page, original, hit)
        assertEquals(GalleryProcessingProgress.Counts(1, 1, 2), local.snapshot(refresh = true).counts())
    }

    @Test fun cachedOriginalUsesTheSameNamedFileAndSurvivesClearingOtherKinds() {
        val page = GalleryResultIndex.Source("00000003")
        val original = GalleryResultIndex.Kind.ORIGINAL
        val writer = index()
        val image = writer.writeOriginal(page) { it.write(png()) }
        assertEquals("_original", image.parentFile?.name)
        assertEquals("00000003_orn.png", image.name)
        GalleryResultIndex.clearCache(app, sr)
        assertTrue(image.isFile)
        assertNotNull(index().find(page, original)?.file)
        GalleryResultIndex.clearCache(app, original)
        assertNull(index().find(page, original))
    }

    @Test fun publishingJpegOriginalRecordsDownloadListProgress() = kotlinx.coroutines.runBlocking {
        val gid = 81924L
        val writer = GalleryResultIndex.open(app, "gallery:$gid", gid, UniFile.fromFile(gallery), true)
        val bitmap = Bitmap.createBitmap(8, 12, Bitmap.Config.ARGB_8888)
        try {
            writer.writeOriginal(GalleryResultIndex.Source("00000003")) {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it))
            }
        } finally {
            bitmap.recycle()
        }
        val saved = GalleryProcessingProgress.savedResults(app, gid).single()
        assertEquals(GalleryProcessingProgress.Kind.ORIGINAL, saved.kind)
        assertEquals(1, legacyCounts(app, gid).originals)
        assertTrue(File(gallery, "_original/00000003_orn.jpg").isFile)
    }
    @Test fun encodingDoesNotBlockReadingSameOrOtherGalleryAndDeleteWinsBeforePublication() {
        val index = GalleryResultIndex.open(app, "gallery:991", 991, UniFile.fromFile(gallery), true)
        val other = GalleryResultIndex.open(app, "other", null, null, false)
        val bytes = png()
        val entered = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val pool = java.util.concurrent.Executors.newFixedThreadPool(2)
        try {
            val writing = pool.submit<Boolean> {
                try {
                    index.write(source, tl, "png") {
                        entered.countDown()
                        check(release.await(10, java.util.concurrent.TimeUnit.SECONDS))
                        it.write(bytes)
                    }
                    true
                } catch (expected: IllegalStateException) { false }
            }
            assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
            pool.submit<Boolean> {
                assertNull(index.find(source, tl))
                assertNull(other.find(source, sr))
                GalleryResultIndex.deleteKind(app, 991, UniFile.fromFile(gallery), tl)
                true
            }.get(3, java.util.concurrent.TimeUnit.SECONDS)
            release.countDown()
            assertFalse("Deletion must invalidate encoded-but-unpublished results", writing.get(5, java.util.concurrent.TimeUnit.SECONDS))
            assertNull(index.find(source, tl))
            assertFalse(File(gallery, "_translated").exists())
            assertTrue(app.cacheDir.listFiles().orEmpty().none { it.name.startsWith("gallery-result-") })
        } finally { release.countDown(); pool.shutdownNow() }
    }

    @Test fun missesDoNotCreateAnyFilesEvenAcrossManyPages() {
        val index = index()
        repeat(100) { assertNull(index.find(GalleryResultIndex.Source("$it"), tl)) }
        assertFalse(GalleryResultIndex.root(app).exists())
        assertTrue(gallery.listFiles()!!.isEmpty())
    }

    @Test fun deletingKindsPrunesTheirDirectoriesAndLastManifestButPreservesOrdinaryGallery() {
        val original = File(gallery, "001.jpg").apply { writeText("original") }
        val index = GalleryResultIndex.open(app, "gallery:81", 81, UniFile.fromFile(gallery), true)
        val translated = index.write(source, tl, "png") { it.write(png()) }
        val enhanced = index.write(source, sr, "png", 2) { it.write(png(32, 48)) }
        File(gallery, "_translated/old/empty").mkdirs()
        GalleryResultIndex.deleteKind(app, 81, UniFile.fromFile(gallery), tl)
        assertFalse(translated.exists()); assertFalse(File(gallery, "_translated").exists())
        assertTrue(enhanced.isFile); assertTrue(File(gallery, GalleryResultIndex.MANIFEST).isFile)
        GalleryResultIndex.deleteKind(app, 81, UniFile.fromFile(gallery), sr)
        assertFalse(File(gallery, "_super_resolution").exists())
        assertFalse(File(gallery, GalleryResultIndex.MANIFEST).exists())
        assertTrue(gallery.isDirectory); assertEquals("original", original.readText())
    }

    @Test fun lastArchiveKindRemovesEmptyResultsRootAndAnInflightOtherStageCanRecreateIt() {
        val parent = checkNotNull(UniFile.fromFile(gallery))
        val archive = File(gallery, "book.zip").apply { writeText("original archive") }
        val root = checkNotNull(parent.createDirectory("book.zip.results"))
        val index = GalleryResultIndex.open(app, "gallery:82", 82, root, true)
        val pendingOtherStage = GalleryResultIndex.open(app, "gallery:82", 82, root, true)
        index.write(source, tl, "skip") { it.write("no text".toByteArray()) }
        root.createDirectory("_super_resolution")!!.createDirectory("old-empty")
        GalleryResultIndex.deleteKind(app, 82, root, tl, true)
        assertFalse(root.exists()); assertEquals("original archive", archive.readText())
        val output = pendingOtherStage.write(source, sr, "png", 2) { it.write(png(32, 48)) }
        assertTrue(output.isFile)
        assertNull(index.find(source, tl)); assertNotNull(index.find(source, sr))
        GalleryResultIndex.deleteKind(app, 82, parent.findFile("book.zip.results"), sr, true)
        assertNull(parent.findFile("book.zip.results"))
        assertTrue(archive.isFile)
    }

    @Test fun archiveCleanupPreservesUnrecognizedFilesAndOtherKindCache() {
        val root = UniFile.fromFile(gallery)!!.createDirectory("book.cbz.results")!!
        val index = GalleryResultIndex.open(app, "gallery:83", 83, root, true)
        index.write(source, tl, "skip") { it.write("skipped".toByteArray()) }
        root.findFile("_translated")!!.createFile("keep.txt")!!.openOutputStream().use { it.write(byteArrayOf(1)) }
        GalleryResultIndex.deleteKind(app, 83, root, tl, true)
        assertTrue(root.findFile("_translated")!!.findFile("keep.txt")!!.isFile)
        assertNull(root.findFile(GalleryResultIndex.MANIFEST))
        root.findFile("_translated")!!.findFile("keep.txt")!!.delete()
        val cache = GalleryResultIndex.open(app, "gallery:83", 83, null, false)
        val cachedOther = cache.write(source, sr, "png", 2) { it.write(png(32, 48)) }
        GalleryResultIndex.deleteKind(app, 83, root, tl, true)
        assertFalse(root.exists()); assertTrue(cachedOther.isFile)
    }

    @Test fun emptyManifestAndItsBackupsAreRemovedEvenWithoutIndexedRows() {
        val root = UniFile.fromFile(gallery)!!.createDirectory("book.rar.results")!!
        for (suffix in listOf("", ".bak", ".part")) {
            root.createFile(GalleryResultIndex.MANIFEST + suffix)!!.openOutputStream().use {
                it.write("{\"version\":1,\"gallery\":\"gallery:84\",\"pages\":{}}".toByteArray())
            }
        }
        GalleryResultIndex.deleteKind(app, 84, root, sr, true)
        assertFalse(root.exists())
    }

    @Test fun emptyDirectoryRemovalNeverDeletesANonemptyFolderOrAnOrdinaryFile() {
        val directory = UniFile.fromFile(gallery)!!
        val original = File(gallery, "original.jpg").apply { writeText("original") }
        assertFalse(directory.deleteIfEmpty())
        assertFalse(UniFile.fromFile(original)!!.deleteIfEmpty())
        assertEquals("original", original.readText())
        val empty = directory.createDirectory("empty")!!
        assertTrue(empty.deleteIfEmpty()); assertFalse(empty.exists())
    }

    @Test fun anUnreadableManifestIsNotMistakenForAnEmptyIndex() {
        val root = UniFile.fromFile(gallery)!!.createDirectory("book.zip.results")!!
        val manifest = root.createFile(GalleryResultIndex.MANIFEST)!!
        manifest.openOutputStream().use { it.write("damaged index".toByteArray()) }
        val other = root.createDirectory("_super_resolution")!!.createFile("keep_sr.png")!!
        GalleryResultIndex.deleteKind(app, 86, root, tl, true)
        assertTrue(root.isDirectory); assertTrue(manifest.isFile); assertTrue(other.isFile)
    }

    @Test fun deletionDoesNotWaitForOppositeEncodingAndPreservesItsLaterPublishedResult() {
        val root = UniFile.fromFile(gallery)!!.createDirectory("book.zip.results")!!
        val index = GalleryResultIndex.open(app, "gallery:85", 85, root, true)
        index.write(source, tl, "skip") { it.write("skipped".toByteArray()) }
        val entered = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val deleted = java.util.concurrent.CountDownLatch(1)
        val failure = java.util.concurrent.atomic.AtomicReference<Throwable>()
        val bytes = png(32, 48)
        val writer = Thread {
            try { index.write(source, sr, "png", 2) { output ->
                entered.countDown()
                check(release.await(5, java.util.concurrent.TimeUnit.SECONDS))
                output.write(bytes)
            } } catch (error: Throwable) { failure.set(error) }
        }
        val cleaner = Thread {
            try { GalleryResultIndex.deleteKind(app, 85, root, tl, true) }
            catch (error: Throwable) { failure.set(error) }
            finally { deleted.countDown() }
        }
        writer.start()
        try {
            assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
            cleaner.start()
            assertTrue(deleted.await(3, java.util.concurrent.TimeUnit.SECONDS))
        } finally { release.countDown(); writer.join(5000); cleaner.join(5000) }
        assertNull(failure.get()); assertFalse(writer.isAlive); assertFalse(cleaner.isAlive)
        assertTrue(root.isDirectory); assertNull(index.find(source, tl)); assertNotNull(index.find(source, sr))
    }
    @Test fun removingTheLastLocalEntryDeletesTheManifestAndItsTemporaryFiles() {
        val index = index(true)
        index.write(source, tl, "png") { it.write(png()) }
        index.write(source, sr, "png", 2) { it.write(png(32, 48)) }
        index.invalidate(source, tl)
        assertTrue(File(gallery, GalleryResultIndex.MANIFEST).isFile)
        index.invalidate(source, sr)
        assertFalse(index.hasEntries())
        for (suffix in listOf("", ".bak", ".part"))
            assertFalse(File(gallery, GalleryResultIndex.MANIFEST + suffix).exists())
    }
    @Test fun localFinalUsesDoneAndSurvivesDirectoryMoveWithoutAbsoluteUris() {
        val image = index(true).write(source, sr, "png", 2) { it.write(png(32, 48)) }
        assertTrue(image.isFile)
        val text = File(gallery, GalleryResultIndex.MANIFEST).readText()
        val row = JSONObject(text).getJSONObject("pages").getJSONObject(source.name).getJSONObject("sr")
        assertEquals("done", row.getString("uri"))
        assertFalse(text.contains(gallery.absolutePath))
        val moved = File(app.filesDir, "moved-gallery").apply { deleteRecursively() }
        assertTrue(gallery.renameTo(moved))
        GalleryResultIndex.dropMemory()
        val reopened = GalleryResultIndex.open(app, "test", null, UniFile.fromFile(moved), false)
        val hit = checkNotNull(reopened.find(source, sr))
        assertEquals(32, hit.width); assertEquals(48, hit.height); assertEquals(2, hit.scale)
    }
    @Test fun pageNamesWithDifferentExtensionsAndDirectoriesNeverCollide() {
        val index = index(true)
        val names = listOf("a/001.jpg", "a/001.png", "b/001.jpg")
        val files = names.map { name -> index.write(GalleryResultIndex.Source(name), tl, "png") { it.write(png()) }.uri }
        assertEquals(3, files.toSet().size)
        assertTrue(names.all { index.find(GalleryResultIndex.Source(it), tl)?.file?.isFile == true })
    }
    @Test fun cachePromotionUpdatesLocalManifestAndRetiresCachedCopy() {
        val cached = index().write(source, tl, "png") { it.write(png()) }
        val hit = checkNotNull(index(true).find(source, tl))
        assertTrue(hit.persistent); assertFalse(cached.exists())
        GalleryResultIndex.clearCache(app, tl)
        assertTrue(hit.file!!.isFile)
    }
    @Test fun skippedAndPartialResultsPromoteWithTheirCheckpointsAndCompletionRetiresCheckpoint() {
        val cached = index()
        cached.write(source, tl, "skip") { it.write("skipped".toByteArray()) }
        assertTrue(checkNotNull(index(true).find(source, tl)).persistent)
        index(true).invalidate(source, tl)
        cached.write(source, tl, "regions") { it.write("checkpoint".toByteArray()) }
        cached.write(source, tl, "partial") { it.write(png()) }
        val partial = checkNotNull(index(true).find(source, tl)).file!!
        val checkpoint = partial.parentFile!!.findFile(partial.name!!.substringBeforeLast('.') + ".regions")!!
        assertTrue(checkpoint.isFile)
        index(true).write(source, tl, "png") { it.write(png()) }
        assertFalse(checkpoint.exists()); assertFalse(partial.exists())
    }
    @Test fun clearingCacheRemovesEmptyManifestAndOrphanBytesButPreservesTheOtherKind() {
        val index = index()
        val file = index.write(source, tl, "png") { it.write(png()) }
        val enhanced = index.write(source, sr, "png", 2) { it.write(png()) }
        file.parentFile!!.createFile("tl.regions")!!.openOutputStream().use { it.write(byteArrayOf(1)) }
        GalleryResultIndex.clearCache(app, tl)
        assertFalse(file.exists()); assertTrue(enhanced.isFile)
        GalleryResultIndex.clearCache(app, sr)
        assertTrue(GalleryResultIndex.root(app).listFiles().orEmpty().isEmpty())
    }
    @Test fun translationBudgetTracksReplacementsTouchesAndPartialCheckpointsWithoutRescanning() {
        val cache = index()
        val image = png()
        val other = source.copy(name = "other")
        val third = source.copy(name = "third")
        val first = cache.write(source, tl, "png") { it.write(image) }
        GalleryResultIndex.trimTranslations(app, image.size * 2L)
        val orphan = first.parentFile!!.createFile("tl.orphan")!!
        cache.write(source, tl, "png") { it.write(image) }
        val second = cache.write(other, tl, "png") { it.write(image) }
        GalleryResultIndex.trimTranslations(app, image.size * 2L)
        assertTrue(orphan.exists())
        assertNotNull(cache.find(source, tl))
        val checkpoint = cache.write(third, tl, "regions") { it.write(1) }
        val preview = cache.write(third, tl, "partial") { it.write(image) }
        GalleryResultIndex.trimTranslations(app, image.size * 2L + 1)
        assertTrue(first.exists())
        assertFalse(second.exists())
        assertTrue(preview.exists())
        GalleryResultIndex.trimTranslations(app, image.size.toLong())
        assertFalse(preview.exists())
        assertFalse(checkpoint.exists())
    }

    @Test fun cachedRetryReplacesTheViewOnlyAfterSuccessfulEncoding() {
        val saved = index(true).write(source, tl, "png") { it.write(png()) }
        val cache = index()
        assertThrows(IllegalStateException::class.java) {
            cache.write(source, tl, "png") { error("encoding failed") }
        }
        assertEquals(saved.uri, cache.find(source, tl)!!.file!!.uri)
        val replacement = cache.replaceTranslation(source, "png") { it.write(png(24, 24)) }
        assertEquals(replacement.uri, cache.find(source, tl)!!.file!!.uri)
        assertTrue(saved.isFile)
        assertEquals(24, index(true).find(source, tl)!!.width)
        assertFalse(replacement.exists())
    }

    @Test fun cacheBudgetsAndDeletionAreIndependentForEachKindAndNeverDeleteOriginals() {
        val original = File(gallery, "001.jpg").apply { writeText("original") }
        val index = index()
        val a = index.write(source, tl, "png") { it.write(png()) }
        val b = index.write(source, sr, "png", 2) { it.write(png(32, 48)) }
        GalleryResultIndex.prune(app, tl, 0)
        assertFalse(a.exists()); assertTrue(b.isFile); assertNull(index.find(source, tl))
        assertEquals("original", original.readText())
        GalleryResultIndex.clearCache(app, sr)
        assertFalse(b.exists()); assertNull(index.find(source, sr))
    }
    @Test fun deletedResultsExpireTheirEntriesAndChangedSourcesCannotReuseOldPixels() {
        val index = index(true)
        index.write(source, tl, "png") { it.write(png()) }.delete()
        assertNull(index.find(source, tl))
        index.write(source, tl, "png") { it.write(png()) }
        assertNull(index.find(source.copy(stamp = "changed"), tl))
    }
    @Test fun localRenameWithStableDocumentIdentityRenamesResultsAndDeletesRemovedPages() {
        val index = index(true)
        val old = index.write(source, tl, "png") { it.write(png()) }
        val removed = GalleryResultIndex.Source("removed.jpg", "old", "content://document/removed")
        val discarded = index.write(removed, sr, "png", 2) { it.write(png(32, 48)) }
        val renamed = source.copy(name = "new/002.jpg")
        index.reconcile(listOf(renamed))
        assertFalse(old.exists()); assertFalse(discarded.exists())
        assertNull(index.find(source, tl)); assertNotNull(index.find(renamed, tl))
        assertNull(index.find(removed, sr))
    }
    @Test fun verifiedUpdateCopiesBothKindsToNewPageNamesBeforeParentRemoval() {
        val parent = GalleryResultIndex.open(app, "gallery:71", 71, UniFile.fromFile(gallery), true)
        val old = GalleryResultIndex.Source("00000002")
        parent.write(old, tl, "png") { it.write(png()) }
        parent.write(old, sr, "png", 2) { it.write(png(32, 48)) }
        val target = File(app.filesDir, "target").apply { mkdirs() }
        GalleryResultIndex.copyPage(app, 71, 72, old.name, "00000005", checkNotNull(UniFile.fromFile(gallery)), checkNotNull(UniFile.fromFile(target)))
        parent.write(GalleryResultIndex.Source("00000003"), tl, "skip") { it.write("skipped".toByteArray()) }
        GalleryResultIndex.copyPage(app, 71, 72, "00000003", "00000007", checkNotNull(UniFile.fromFile(gallery)), checkNotNull(UniFile.fromFile(target)))
        gallery.deleteRecursively(); GalleryResultIndex.dropMemory()
        val index = GalleryResultIndex.open(app, "gallery:72", 72, UniFile.fromFile(target), false)
        assertNotNull(index.find(GalleryResultIndex.Source("00000005"), tl))
        assertNotNull(index.find(GalleryResultIndex.Source("00000005"), sr))
        assertNull(index.find(old, tl))
        assertEquals("skip", index.find(GalleryResultIndex.Source("00000007"), tl)?.state)
    }
    @Test fun concurrentTranslationAndSuperResolutionPublishDoNotLoseEntries() {
        val index = index()
        val bytes = png()
        val jobs = listOf(tl, sr).map { kind -> Thread { index.write(source, kind, "png", if (kind == sr) 2 else 1) { it.write(bytes) } }.apply { start() } }
        jobs.forEach { it.join() }
        assertNotNull(index.find(source, tl)); assertNotNull(index.find(source, sr))
    }
    @Test fun failedImageEncodingDoesNotReplaceAnExistingGoodResult() {
        val index = index(true)
        val file = index.write(source, tl, "png") { it.write(png()) }
        try { index.write(source, tl, "png") { it.write("invalid".toByteArray()) }; fail() }
        catch (_: IllegalStateException) { }
        assertTrue(file.isFile); assertNotNull(index.find(source, tl))
    }
    @Test fun enhancedNeighborWarmsOnlyAScreenScaleRegionAndReleasesItsPixelCache() {
        val image = index(true).write(source, sr, "png", 2) { it.write(png(1200, 1800)) }
        val page = com.hippo.ehviewer.superresolution.EnhancedTilePage(File(app.cacheDir, "warm-test"), 600, 900, 2)
        page.useFinalImage(image)
        try {
            page.warmFirstRegion(300, 450)
            // Robolectric's region decoder ignores inSampleSize; verify the requested cache key
            // and a single region budget rather than asserting its simulated sampled dimensions.
            val cached = org.robolectric.util.ReflectionHelpers.getField<Map<String, com.hippo.ehviewer.superresolution.EnhancedTilePage.Pixels>>(page, "cache")
            assertEquals(setOf("0:4"), cached.keys)
            assertTrue(page.cachedBytes() in 1..(512L * 512 * 4))
            val warmed = cached.getValue("0:4").bitmap
            val first = checkNotNull(page.acquire(0, 4))
            val second = checkNotNull(page.acquire(0, 4))
            try { assertSame(warmed, first.bitmap); assertSame(first.bitmap, second.bitmap) } finally { first.close(); second.close() }
        } finally { page.trim() }
        assertEquals(0L, page.cachedBytes())
    }
}
