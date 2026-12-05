package com.hippo.ehviewer.download;

import android.app.Application;
import android.content.Context;

import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.spider.SpiderInfo;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 28, manifest = Config.NONE)
public class GalleryUpdateRecordStoreTest {
    private Context context;
    private GalleryUpdateRecordStore store;

    @Before public void setup() {
        context = RuntimeEnvironment.getApplication();
        context.deleteDatabase("gallery_update_records.db");
        ReflectionHelpers.setStaticField(Settings.class, "sSettingsPre",
                context.getSharedPreferences("update-record-tests", Context.MODE_PRIVATE));
        Settings.putIntToStr(Settings.KEY_GALLERY_UPDATE_RECORD_LIMIT, 500);
        store = new GalleryUpdateRecordStore(context);
    }

    @After public void close() { store.close(); }

    private void stage(long gid, long source) {
        GalleryUpdateManager.UpdatePlan plan = new GalleryUpdateManager.UpdatePlan(gid, source, List.of(source));
        assertTrue(store.stage(plan, () -> new GalleryUpdateRecord(gid, source, 0,
                2, 5, true, new int[]{1, 3, 4}, new int[0], 0)));
    }

    @Test public void previewSurvivesReopenAndOnlyEntersHistoryOnCompletion() {
        var old = new com.hippo.ehviewer.spider.SpiderInfo();
        old.gid = 100;
        old.token = "source";
        old.pages = 1;
        old.pTokenMap = new android.util.SparseArray<>();
        old.pTokenMap.put(0, "before");
        var target = new com.hippo.ehviewer.spider.SpiderInfo();
        target.pages = 1;
        target.token = "target";
        target.pTokenMap = new android.util.SparseArray<>();
        target.pTokenMap.put(0, "after");
        var record = GalleryUpdateRecord.compare(200, 100, old, target);
        store.savePreview(record, old);
        store.close();
        store = new GalleryUpdateRecordStore(context);
        assertNull(store.find(200));
        assertTrue(store.listSummaries().isEmpty());
        assertTrue(store.findHistory(200, 100).isEmpty());
        assertNull(store.findPreview(200, "target", 99, "source"));
        assertNull(store.findPreview(200, "target", 100, "other"));
        assertNull(store.findPreview(200, "other", 100, "source"));
        var cached = store.findPreview(200, "target", 100, "source");
        assertNotNull(cached);
        assertArrayEquals(new int[]{0}, cached.addedPages);
        old.pTokenMap.clear();
        store.fillPreviewSource(200, "other", old);
        assertNull(old.pTokenMap.get(0));
        store.fillPreviewSource(200, "target", old);
        assertEquals("before", old.pTokenMap.get(0));
        assertTrue(store.stage(new GalleryUpdateManager.UpdatePlan(200, 100, List.of(100L)), () -> cached));
        assertTrue(store.listSummaries().isEmpty());
        assertTrue(store.complete(200, 100));
        assertEquals(1, store.listSummaries().size());
        assertTrue(store.find(200).completedAt >= cached.completedAt);
        assertNull(store.findPreview(200, "target", 100, "source"));
    }

    @Test public void parentPreviewsAreKeptPerParentAndApartFromUpdatePreviews() {
        SpiderInfo target = new SpiderInfo();
        target.gid = 300;
        target.token = "target";
        target.pages = 3;
        target.pTokenMap = new android.util.SparseArray<>();
        target.pTokenMap.put(0, "a");
        target.pTokenMap.put(1, "b");
        target.pTokenMap.put(2, "c");
        SpiderInfo parent = new SpiderInfo();
        parent.gid = 200;
        parent.token = "parent";
        parent.pages = 2;
        parent.pTokenMap = new android.util.SparseArray<>();
        parent.pTokenMap.put(0, "a");
        parent.pTokenMap.put(1, "x");
        SpiderInfo first = new SpiderInfo();
        first.gid = 100;
        first.token = "first";
        first.pages = 1;
        first.pTokenMap = new android.util.SparseArray<>();
        first.pTokenMap.put(0, "a");
        var sinceParent = GalleryUpdateRecord.compareSources(300, 200,
                List.of(new GalleryUpdateRecord.Source(200, 2, null, parent)), target);
        var sinceFirst = GalleryUpdateRecord.compareSources(300, 100,
                List.of(new GalleryUpdateRecord.Source(100, 1, null, first)), target);
        store.saveParentPreview(sinceParent, "parent");
        store.saveParentPreview(sinceFirst, "first");
        store.close();
        store = new GalleryUpdateRecordStore(context);

        assertArrayEquals(new int[]{1, 2}, store.findParentPreview(300, "target", 200, "parent").addedPages);
        assertArrayEquals(new int[]{1}, store.findParentPreview(300, "target", 200, "parent").deletedPages);
        assertArrayEquals(new int[]{1, 2}, store.findParentPreview(300, "target", 100, "first").addedPages);
        assertNull(store.findParentPreview(300, "other", 200, "parent"));
        assertNull(store.findParentPreview(300, "target", 200, "other"));
        assertNull(store.findPreview(300, "target", 200, "parent"));
    }

    @Test public void versionFiveUpgradeClearsOldPreviewsButKeepsHistoryAndConfirmedDrafts() throws Exception {
        SpiderInfo source = new SpiderInfo();
        source.gid = 100;
        source.token = "source";
        source.pages = 2;
        source.pTokenMap = new android.util.SparseArray<>();
        source.pTokenMap.put(0, "old");
        SpiderInfo target = new SpiderInfo();
        target.pages = 1;
        target.token = "target";
        target.pTokenMap = new android.util.SparseArray<>();
        target.pTokenMap.put(0, "new");
        var oldRangePreview = GalleryUpdateRecord.compareSources(200, 100, List.of(
                new GalleryUpdateRecord.Source(100, 2, GalleryPageRange.parse("1", 2), source)), target);
        assertFalse(oldRangePreview.hasKnownAdditions());
        assertTrue(store.saveConfirmed(oldRangePreview, source));
        stage(300, 100);
        assertTrue(store.complete(300, 100));
        store.savePreview(oldRangePreview, source, "range");
        assertNotNull(store.findPreview(200, "target", 100, "source", "range"));
        store.getWritableDatabase().setVersion(5);
        store.close();
        store = new GalleryUpdateRecordStore(context);

        assertNull(store.findPreview(200, "target", 100, "source", "range"));
        assertEquals(oldRangePreview.toJson(), store.findConfirmed(200, 100).toJson());
        assertArrayEquals(new int[]{1, 3, 4}, store.find(300).addedPages);
    }

    @Test public void actionMetadataIsPublishedAtCompletionButNotForDrafts() {
        java.util.ArrayDeque<Runnable> jobs = new java.util.ArrayDeque<>();
        store.prefetchActionSnapshot(200, jobs::add);
        store.prefetchActionSnapshot(200, jobs::add);
        assertEquals(1, jobs.size());
        jobs.remove().run();
        assertNull(store.peekActionSnapshot(200).summary());
        stage(200, 100);
        assertNull(store.peekActionSnapshot(200).summary());
        assertTrue(store.complete(200, 100));
        assertEquals(200, store.peekActionSnapshot(200).summary().targetGid());
        assertTrue(store.peekActionSnapshot(200).summary().completedAt() > 0);
        assertFalse("A legacy record without page tokens cannot open the update reader",
                store.peekActionSnapshot(200).readable());
    }

    @Test public void actionMetadataPrefetchIsBoundedAndRetentionInvalidatesDeletedRecords() {
        java.util.ArrayDeque<Runnable> jobs = new java.util.ArrayDeque<>();
        for (int i = 0; i < 100; i++) store.prefetchActionSnapshot(1000 + i, jobs::add);
        assertEquals(64, jobs.size());
        while (!jobs.isEmpty()) jobs.remove().run();
        stage(200, 100); assertTrue(store.complete(200, 100));
        stage(300, 200); assertTrue(store.complete(300, 200));
        store.getWritableDatabase().execSQL("UPDATE records SET completed_at=1 WHERE gid=200");
        store.trim(1);
        assertNull(store.peekActionSnapshot(200).summary());
        assertEquals(300, store.peekActionSnapshot(300).summary().targetGid());
    }

    @Test public void sharedPrefetchNotifiesEachListenerOnceAfterSnapshotIsAvailable() {
        assertTrue(store.saveFailure(GalleryUpdateRecord.failure(200, 100, 1234,
                "Gallery", "Failed", new long[]{100})));
        store.close();
        store = new GalleryUpdateRecordStore(context);
        java.util.ArrayDeque<Runnable> jobs = new java.util.ArrayDeque<>();
        java.util.ArrayList<Long> delivered = new java.util.ArrayList<>();
        java.util.function.LongConsumer first = gid -> {
            assertTrue(store.peekActionSnapshot(gid).summary().failure());
            delivered.add(gid);
        };
        store.prefetchActionSnapshot(200, jobs::add);
        store.prefetchActionSnapshot(200, jobs::add, first);
        store.prefetchActionSnapshot(200, jobs::add, first);
        store.prefetchActionSnapshot(200, jobs::add, gid -> delivered.add(-gid));
        assertEquals(1, jobs.size());
        assertTrue(delivered.isEmpty());
        jobs.remove().run();
        assertEquals(2, delivered.size());
        assertTrue(delivered.contains(200L));
        assertTrue(delivered.contains(-200L));
        store.prefetchActionSnapshot(200, jobs::add, first);
        assertTrue(jobs.isEmpty());
        assertEquals(2, delivered.size());
    }

    @Test public void coldMetadataReaderKeepsSnapshotCapabilityWithoutKeepingPageArrays() {
        com.hippo.ehviewer.spider.SpiderInfo oldInfo = new com.hippo.ehviewer.spider.SpiderInfo();
        oldInfo.pages = 1;
        oldInfo.pTokenMap = new android.util.SparseArray<>();
        oldInfo.pTokenMap.put(0, "same");
        com.hippo.ehviewer.spider.SpiderInfo target = new com.hippo.ehviewer.spider.SpiderInfo();
        target.token = "target-token";
        target.pages = 2;
        target.pTokenMap = new android.util.SparseArray<>();
        target.pTokenMap.put(0, "same");
        target.pTokenMap.put(1, "addition");
        GalleryUpdateRecord record = GalleryUpdateRecord.compare(200, 100, oldInfo, target);
        assertTrue(store.stage(new GalleryUpdateManager.UpdatePlan(200, 100, List.of(100L)), () -> record));
        assertTrue(store.complete(200, 100));
        assertTrue(store.peekActionSnapshot(200).readable());
        store.close();
        store = new GalleryUpdateRecordStore(context);
        assertNull(store.peekActionSnapshot(200));
        store.prefetchActionSnapshot(200, Runnable::run);
        assertTrue(store.peekActionSnapshot(200).readable());
        assertEquals("target-token", store.peekActionSnapshot(200).summary().targetToken());
    }

    @Test public void draftIsInvisibleAndSurvivesReopeningBeforeParentCleanupRetry() {
        stage(200, 100);
        assertNull(store.find(200));
        store.close();
        store = new GalleryUpdateRecordStore(context);
        GalleryUpdateManager.UpdatePlan plan = new GalleryUpdateManager.UpdatePlan(200, 100, List.of(100L));
        assertTrue(store.stage(plan, () -> { throw new AssertionError("Old directory was already deleted"); }));
        assertTrue(store.complete(200, 100));
        assertArrayEquals(new int[]{1, 3, 4}, store.find(200).addedPages);
    }

    @Test public void historyGroupsByFirstGidAndIncludesConnectedLegacyRecords() {
        stage(200, 100); assertTrue(store.complete(200, 100));
        GalleryUpdateManager.UpdatePlan plan = new GalleryUpdateManager.UpdatePlan(300, 200, List.of(200L));
        assertTrue(store.stage(plan, () -> new GalleryUpdateRecord(300, 200, 0,
                1, 2, true, new int[]{1}, new int[0], 0).withFirstGid(50)));
        assertTrue(store.complete(300, 200));
        // An update can skip local versions; first_gid still joins its history.
        plan = new GalleryUpdateManager.UpdatePlan(500, 450, List.of(450L));
        assertTrue(store.stage(plan, () -> new GalleryUpdateRecord(500, 450, 0,
                1, 2, true, new int[]{1}, new int[0], 0).withFirstGid(50)));
        assertTrue(store.complete(500, 450));
        stage(900, 800); assertTrue(store.complete(900, 800));
        for (long gid : new long[]{200, 300, 500, 900}) {
            store.getWritableDatabase().execSQL("UPDATE records SET completed_at=? WHERE gid=?",
                    new Object[]{1000 - gid, gid});
        }
        assertEquals(List.of(500L, 300L, 200L), store.findHistory(500, 50).stream()
                .map(record -> record.targetGid).toList());
        assertEquals(50, store.find(500).firstGid);
        stage(600, 500); assertTrue(store.complete(600, 500));
        assertEquals(50, store.find(600).firstGid);
        assertEquals(List.of(600L, 500L, 300L, 200L), store.findHistory(300, 0).stream()
                .map(record -> record.targetGid).toList());
    }

    @Test public void databaseUpgradeKeepsOriginalLogsAndResumePositions() throws Exception {
        store.close();
        context.deleteDatabase("gallery_update_records.db");
        GalleryUpdateRecord legacy = new GalleryUpdateRecord(200, 100, 123,
                2, 5, true, new int[]{1, 3, 4}, new int[0], 2);
        try (android.database.sqlite.SQLiteDatabase db = context.openOrCreateDatabase(
                "gallery_update_records.db", Context.MODE_PRIVATE, null)) {
            for (String table : new String[]{"records", "pending"}) {
                db.execSQL("CREATE TABLE " + table + " (gid INTEGER PRIMARY KEY, source_gid INTEGER NOT NULL, "
                        + "completed_at INTEGER NOT NULL, reading_page INTEGER NOT NULL DEFAULT 0, payload TEXT NOT NULL)");
            }
            db.execSQL("INSERT INTO records VALUES(200,100,123,2,?)", new Object[]{legacy.toJson()});
            db.setVersion(1);
        }
        store = new GalleryUpdateRecordStore(context);
        assertEquals(7, store.getReadableDatabase().getVersion());
        assertEquals(123, store.find(200).completedAt);
        assertEquals(2, store.find(200).readingPage);
        assertEquals(0, store.find(200).firstGid);
        assertArrayEquals(new int[]{1, 3, 4}, store.find(200).addedPages);
        assertEquals(1, store.findHistory(200, 0).size());
    }

    @Test public void successfulRetryDoesNotResetTimeOrIndependentReadingProgress() {
        stage(200, 100);
        assertTrue(store.complete(200, 100));
        long time = store.find(200).completedAt;
        store.saveReadingPage(200, time, 1);
        assertTrue(store.complete(200, 100));
        assertEquals(time, store.find(200).completedAt);
        assertEquals(1, store.find(200).readingPage);
        store.discardPending(200);
        assertNotNull(store.find(200));
    }

    @Test public void confirmedTimeIdentifiesRunningUpdateAndKeepsItsReadingProgress() {
        GalleryUpdateManager.UpdatePlan plan = new GalleryUpdateManager.UpdatePlan(200, 100, List.of(100L));
        assertTrue(store.stage(plan, () -> new GalleryUpdateRecord(200, 100, 0,
                2, 5, true, new int[]{1, 3, 4}, new int[0], 0), 777L));
        assertNull(store.find(200));
        assertEquals(777L, store.findPending(200).completedAt);
        assertNotNull(store.findReadable(200, 777L));
        assertNull(store.findReadable(200, 778L));
        store.saveReadingPage(200, 777L, 2);
        assertEquals(2, store.findPending(200).readingPage);

        // A failed attempt shares the time but is never readable; the draft still is.
        assertTrue(store.saveFailure(GalleryUpdateRecord.failure(200, 100, 777L, "", "Failed", new long[0])));
        assertTrue(store.findReadable(200, 777L).complete);

        assertTrue(store.complete(200, 100));
        assertEquals(777L, store.find(200).completedAt);
        assertEquals(2, store.find(200).readingPage);
        assertArrayEquals(new int[]{1, 3, 4}, store.findReadable(200, 777L).addedPages);
    }

    @Test public void eachGidHasOneRecordAndRelatedVersionsRemainIndependent() {
        stage(200, 100); assertTrue(store.complete(200, 100));
        stage(300, 200); assertTrue(store.complete(300, 200));
        assertNotNull(store.find(200));
        assertNotNull(store.find(300));
        stage(200, 50); assertTrue(store.complete(200, 50));
        assertEquals(50, store.find(200).sourceGid);
        try (android.database.Cursor c = store.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM records", null)) {
            assertTrue(c.moveToFirst()); assertEquals(2, c.getInt(0));
        }
    }

    @Test public void capEvictsOldestCompletionAndReadingDoesNotRefreshRecency() {
        Settings.putIntToStr(Settings.KEY_GALLERY_UPDATE_RECORD_LIMIT, 100);
        for (long gid = 1; gid <= 101; gid++) {
            stage(gid, 1000 + gid);
            assertTrue(store.complete(gid, 1000 + gid));
            store.getWritableDatabase().execSQL("UPDATE records SET completed_at=? WHERE gid=?",
                    new Object[]{gid, gid});
        }
        assertNull(store.find(1));
        assertNotNull(store.find(2));
        store.saveReadingPage(2, 2, 0);
        assertEquals(2, store.find(2).completedAt);
        store.trim(50);
        assertNull(store.find(51));
        assertNotNull(store.find(52));
    }

    @Test public void failedOrCancelledDraftDoesNotReplaceSuccessfulLog() {
        stage(200, 100); assertTrue(store.complete(200, 100));
        stage(200, 50);
        assertFalse(store.complete(200, 999));
        store.discardPending(200);
        assertEquals(100, store.find(200).sourceGid);
    }

    @Test public void configuredLimitsHaveDefaultAndRejectInvalidValues() {
        context.getSharedPreferences("update-record-tests", Context.MODE_PRIVATE)
                .edit().remove(Settings.KEY_GALLERY_UPDATE_RECORD_LIMIT).commit();
        assertEquals(200, Settings.getGalleryUpdateRecordLimit());
        for (int limit : new int[]{50, 100, 200, 500, 1000}) {
            Settings.putIntToStr(Settings.KEY_GALLERY_UPDATE_RECORD_LIMIT, limit);
            assertEquals(limit, Settings.getGalleryUpdateRecordLimit());
        }
        for (int limit : new int[]{-1, 2000}) {
            Settings.putIntToStr(Settings.KEY_GALLERY_UPDATE_RECORD_LIMIT, limit);
            assertEquals(200, Settings.getGalleryUpdateRecordLimit());
        }
    }

    @Test public void failedAttemptIsVisibleAfterReopenAndSuccessfulRetryUsesOriginalDraft() {
        stage(200, 100);
        assertTrue(store.saveFailure(GalleryUpdateRecord.failure(200, 100, 123,
                "Original title", "Cleanup failed", new long[]{100})));
        store.close();
        store = new GalleryUpdateRecordStore(context);
        GalleryUpdateRecord failure = store.find(200);
        assertTrue(failure.isFailure());
        assertEquals(123, failure.completedAt);
        assertEquals("Original title", failure.sourceTitle);
        GalleryUpdateManager.UpdatePlan plan = new GalleryUpdateManager.UpdatePlan(200, 100, List.of(100L));
        assertTrue(store.stage(plan, () -> { throw new AssertionError("Must keep original comparison"); }));
        assertTrue(store.complete(200, 100));
        assertFalse(store.find(200).isFailure());
        assertArrayEquals(new int[]{1, 3, 4}, store.find(200).addedPages);
    }

    @Test public void globalCardsSortByTimeAndGidIncludeFailuresAndKeepIndependentProgress() {
        stage(200, 100); assertTrue(store.complete(200, 100));
        stage(300, 200); assertTrue(store.complete(300, 200));
        store.getWritableDatabase().execSQL("UPDATE records SET completed_at=100 WHERE gid=200");
        store.getWritableDatabase().execSQL("UPDATE records SET completed_at=50 WHERE gid=300");
        store.saveReadingPage(200, 100, 2);
        assertTrue(store.saveFailure(GalleryUpdateRecord.failure(150, 120, 100,
                "Old title", "Failed", new long[]{120}).withTargetToken("token150")));
        List<GalleryUpdateRecordStore.Summary> cards = store.listSummaries();
        assertEquals(List.of(200L, 150L, 300L), cards.stream().map(card -> card.targetGid()).toList());
        assertEquals(3, cards.get(0).addedPages());
        assertEquals(2, cards.get(0).readingPage());
        assertEquals(0, cards.get(2).readingPage());
        assertTrue(cards.get(1).failure());
        assertEquals("token150", cards.get(1).targetToken());
    }

    @Test public void targetTokenSurvivesCleanupFailureAndReopening() {
        GalleryUpdateManager.UpdatePlan plan = new GalleryUpdateManager.UpdatePlan(200, 100, List.of(100L));
        assertTrue(store.stage(plan, () -> new GalleryUpdateRecord(200, 100, 0,
                2, 5, true, new int[]{1, 3, 4}, new int[0], 0).withTargetToken("target200")));
        assertTrue(store.saveFailure(GalleryUpdateRecord.failure(200, 100, 123,
                "", "Target removed", new long[0])));
        assertEquals("target200", store.find(200).targetToken);
        assertTrue(store.complete(200, 100));
        store.close();
        store = new GalleryUpdateRecordStore(context);
        assertEquals("target200", store.find(200).targetToken);
        assertEquals("target200", store.listSummaries().get(0).targetToken());
    }

    @Test public void failureReplacesPreviousAttemptAndSharesRecordLimit() {
        stage(200, 100); assertTrue(store.complete(200, 100));
        assertTrue(store.saveFailure(GalleryUpdateRecord.failure(200, 50, 999,
                "Another source", "Download failed", new long[]{50})));
        assertTrue(store.find(200).isFailure());
        assertEquals(50, store.find(200).sourceGid);
        assertTrue(store.saveFailure(GalleryUpdateRecord.failure(300, 200, 1000,
                "", "Preparation failed", new long[0])));
        store.trim(1);
        assertNull(store.find(200));
        assertNotNull(store.find(300));
    }
}
