package com.hippo.ehviewer;

import static org.junit.Assert.*;

import android.app.Application;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.os.Handler;
import android.os.Looper;

import com.hippo.ehviewer.dao.DaoMaster;
import com.hippo.ehviewer.dao.DaoSession;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class EhDBCompatibilityTest {

    private SQLiteDatabase upstream(int version) throws Exception {
        return upstream(version, null);
    }

    private SQLiteDatabase upstream(int version, File file) throws Exception {
        SQLiteDatabase db = file == null ? SQLiteDatabase.create(null)
                : SQLiteDatabase.openOrCreateDatabase(file, null);
        try (InputStream input = getClass().getResourceAsStream("upstream-schema-8.sql")) {
            assertNotNull(input);
            String schema = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            if (version == 7) {
                schema = schema.replace(",\"LOCATION\" TEXT", "");
            }
            for (String sql : schema.split(";")) {
                if (!sql.trim().isEmpty()) {
                    db.execSQL(sql);
                }
            }
        }
        db.setVersion(version);
        db.execSQL("INSERT INTO QUICK_SEARCH (_id, NAME, MODE, CATEGORY, ADVANCE_SEARCH, "
                + "MIN_RATING, PAGE_FROM, PAGE_TO, TIME) VALUES (1, 'test', 0, 0, 0, 0, -1, -1, 123)");
        db.execSQL("INSERT INTO DOWNLOADS (GID, TOKEN, TITLE, CATEGORY, RATING, STATE, LEGACY, "
                + "TIME, ARCHIVE_URI) VALUES (42, 'token', 'title', 0, 4.5, 0, 0, 123, 'file:///test.zip')");
        db.execSQL("INSERT INTO Gallery_Tags (GID, ARTIST) VALUES (42, 'artist')");
        if (version == 8) {
            db.execSQL("UPDATE Gallery_Tags SET LOCATION = 'beach'");
        }
        return db;
    }

    private void assertImportedRows(SQLiteDatabase db, boolean subscribed, Long firstGid) {
        DaoSession session = new DaoMaster(db).newSession();
        assertEquals("test", session.getQuickSearchDao().load(1L).name);
        assertEquals(subscribed, session.getQuickSearchDao().load(1L).subscribed);
        assertEquals("title", session.getDownloadsDao().load(42L).title);
        assertEquals("file:///test.zip", session.getDownloadsDao().load(42L).getArchiveUri());
        assertEquals(firstGid, session.getDownloadsDao().load(42L).getFirstGid());
        assertEquals("artist", session.getGalleryTagsDao().load(42L).getArtist());
        assertEquals(DaoMaster.SCHEMA_VERSION, db.getVersion());
    }

    @Test
    public void upgradesPreviousForkAndPersistsExactSearchRating() throws Exception {
        try (SQLiteDatabase db = upstream(8)) {
            db.setVersion(1_000_010);
            EhDB.prepareImportDatabase(db);
            DaoSession session = new DaoMaster(db).newSession();
            com.hippo.ehviewer.dao.QuickSearch search = session.getQuickSearchDao().load(1L);
            assertEquals(0, search.minRatingHundredths);
            search.minRatingHundredths = 451;
            session.getQuickSearchDao().update(search);
            session.clear();
            assertEquals(451, session.getQuickSearchDao().load(1L).minRatingHundredths);
            search.minRatingHundredths = 0;
            search.ratingOverride = true;
            session.getQuickSearchDao().update(search);
            session.clear();
            search = session.getQuickSearchDao().load(1L);
            assertTrue(search.ratingOverride);
            assertEquals(0, search.minRatingHundredths);
            assertTrue(com.hippo.ehviewer.dao.QuickSearch.quickSearchFromJson(search.toJson()).ratingOverride);
        }
    }

    @Test
    public void migratesPreciseRatingWithoutOverrideColumnAndKeepsItsValue() throws Exception {
        try (SQLiteDatabase db = upstream(8)) {
            db.execSQL("ALTER TABLE QUICK_SEARCH ADD COLUMN MIN_RATING_HUNDREDTHS INTEGER NOT NULL DEFAULT 0");
            db.execSQL("UPDATE QUICK_SEARCH SET MIN_RATING_HUNDREDTHS=451");
            db.setVersion(1_000_011);
            EhDB.prepareImportDatabase(db);
            var search = new DaoMaster(db).newSession().getQuickSearchDao().load(1L);
            assertEquals(451, search.minRatingHundredths);
            var builder = new com.hippo.ehviewer.client.data.ListUrlBuilder();
            builder.set(search);
            assertTrue(builder.hasRatingOverride());
            assertEquals(451, builder.getMinRatingHundredths());
        }
    }

    @Test
    public void migratesFlatLabelsAndPersistsFolderOwnership() throws Exception {
        try (SQLiteDatabase db = upstream(8)) {
            db.setVersion(1_000_012);
            db.execSQL("INSERT INTO DOWNLOAD_LABELS (_id, LABEL, TIME) VALUES (11, 'existing', 1)");
            EhDB.prepareImportDatabase(db);
            DaoSession session = new DaoMaster(db).newSession();
            var existing = session.getDownloadLabelDao().load(11L);
            assertFalse(existing.getFolder());
            assertNull(existing.getParentId());
            var folder = new com.hippo.ehviewer.dao.DownloadLabel(12L, "folder", 0, true, null);
            session.getDownloadLabelDao().insert(folder);
            existing.setParentId(12L);
            session.getDownloadLabelDao().update(existing);
            session.clear();
            assertTrue(session.getDownloadLabelDao().load(12L).getFolder());
            assertEquals(Long.valueOf(12), session.getDownloadLabelDao().load(11L).getParentId());
            EhDB.prepareImportDatabase(db);
            assertEquals(2, session.getDownloadLabelDao().count());
        }
    }

    @Test
    public void importsUpstream7And8() throws Exception {
        for (int version : new int[] {7, 8}) {
            try (SQLiteDatabase db = upstream(version)) {
                assertTrue(EhDB.prepareImportDatabase(db));
                assertImportedRows(db, false, null);
                assertEquals(version == 8 ? "beach" : null,
                        new DaoMaster(db).newSession().getGalleryTagsDao().load(42L).location);
                // Repeat preparation must neither add duplicate columns nor lose rows.
                assertFalse(EhDB.prepareImportDatabase(db));
                assertImportedRows(db, false, null);
            }
        }
    }

    @Test
    public void preservesLegacyFork8And9Data() throws Exception {
        for (int version : new int[] {8, 9}) {
            try (SQLiteDatabase db = upstream(7)) {
                db.execSQL("ALTER TABLE QUICK_SEARCH ADD COLUMN SUBSCRIBED INTEGER NOT NULL DEFAULT 0");
                db.execSQL("UPDATE QUICK_SEARCH SET SUBSCRIBED = 1");
                if (version == 9) {
                    db.execSQL("ALTER TABLE DOWNLOADS ADD COLUMN FIRST_GID INTEGER");
                    db.execSQL("UPDATE DOWNLOADS SET FIRST_GID = 40");
                }
                db.setVersion(version);
                assertEquals(version == 8, EhDB.prepareImportDatabase(db));
                assertImportedRows(db, true, version == 9 ? 40L : null);
            }
        }
    }

    @Test
    public void repairsPreviouslyMislabelledUpstreamImport() throws Exception {
        try (SQLiteDatabase db = upstream(8)) {
            // The old importer upgraded upstream 8 to fork 9 but omitted SUBSCRIBED.
            db.execSQL("ALTER TABLE DOWNLOADS ADD COLUMN FIRST_GID INTEGER");
            db.setVersion(9);
            assertFalse(EhDB.prepareImportDatabase(db));
            assertImportedRows(db, false, null);
        }
    }

    @Test
    public void rejectsUnknownVersionsWithoutChangingThem() throws Exception {
        for (int version : new int[] {0, 1, 10, 1_000_008, DaoMaster.SCHEMA_VERSION + 1}) {
            try (SQLiteDatabase db = upstream(8)) {
                db.setVersion(version);
                try {
                    EhDB.prepareImportDatabase(db);
                    fail("Accepted unsupported version " + version);
                } catch (SQLiteException expected) {
                    assertEquals(version, db.getVersion());
                }
            }
        }
    }

    @Test
    public void rejectsMissingColumnsAndRollsBackMigration() throws Exception {
        try (SQLiteDatabase db = upstream(8)) {
            db.execSQL("ALTER TABLE HISTORY RENAME TO OLD_HISTORY");
            db.execSQL("CREATE TABLE HISTORY (GID INTEGER PRIMARY KEY)");
            try {
                EhDB.prepareImportDatabase(db);
                fail("Accepted a history table missing required columns");
            } catch (SQLiteException expected) {
                assertEquals(8, db.getVersion());
                try (Cursor cursor = db.rawQuery("PRAGMA table_info(QUICK_SEARCH)", null)) {
                    while (cursor.moveToNext()) {
                        assertNotEquals("SUBSCRIBED", cursor.getString(cursor.getColumnIndexOrThrow("name")));
                    }
                }
            }
        }
    }

    public static class ImportTestApplication extends EhApplication {
        @Override
        public void onCreate() {
            // Database import does not need the production network/native image initialization.
        }
    }

    private void initializePreferences(Context context) {
        ReflectionHelpers.setStaticField(Settings.class, "sSettingsPre",
                context.getSharedPreferences("compatibility-test", Context.MODE_PRIVATE));
    }

    private void importBackup(int version) throws Exception {
        importBackup(version, false);
    }

    private void importBackup(int version, boolean existingTags) throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        initializePreferences(context);
        File backup = new File(context.getCacheDir(), "upstream.db");
        try (SQLiteDatabase source = upstream(version, backup)) {
            assertEquals(version, source.getVersion());
        }
        byte[] original = Files.readAllBytes(backup.toPath());
        try (SQLiteDatabase destination = SQLiteDatabase.create(null)) {
            DaoMaster.createAllTables(new org.greenrobot.greendao.database.StandardDatabase(destination), false);
            DaoSession session = new DaoMaster(destination).newSession();
            if (existingTags) {
                destination.execSQL("INSERT INTO Gallery_Tags (GID, ARTIST) VALUES (42, 'existing')");
            }
            ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", session);
            assertNull(EhDB.importDB(context, backup, new Handler(Looper.getMainLooper())));
            assertEquals("title", session.getDownloadsDao().load(42L).title);
            assertEquals("test", session.getQuickSearchDao().loadAll().get(0).name);
            assertFalse(session.getQuickSearchDao().loadAll().get(0).subscribed);
            assertEquals(existingTags ? "existing" : "artist", session.getGalleryTagsDao().load(42L).getArtist());
            assertEquals(version == 8 ? "beach" : null, session.getGalleryTagsDao().load(42L).location);
            assertTrue(Settings.isGalleryVersionUpdatePromptPending());
            assertNull(EhDB.importDB(context, backup, new Handler(Looper.getMainLooper())));
            assertEquals(1, session.getGalleryTagsDao().count());
        } finally {
            ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", null);
        }
        assertArrayEquals(original, Files.readAllBytes(backup.toPath()));
        assertEquals(0, context.getCacheDir().list((dir, name) -> name.startsWith("eh-import-")).length);
    }

    @Test
    @Config(application = ImportTestApplication.class)
    public void importsUpstream7WithoutChangingBackup() throws Exception {
        importBackup(7);
    }

    @Test
    @Config(application = ImportTestApplication.class)
    public void importsUpstream8WithoutChangingBackup() throws Exception {
        importBackup(8);
    }

    @Test
    @Config(application = ImportTestApplication.class)
    public void importsLocationIntoExistingTagCache() throws Exception {
        importBackup(8, true);
    }

    @Test
    public void rejectsMalformedBackupBeforeTouchingLiveData() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        File backup = new File(context.getCacheDir(), "malformed.db");
        try (SQLiteDatabase source = upstream(8, backup)) {
            source.execSQL("DROP TABLE HISTORY");
        }
        byte[] original = Files.readAllBytes(backup.toPath());
        // No live DaoSession/DownloadManager: schema rejection must happen before accessing them.
        assertNotNull(EhDB.importDB(context, backup, null));
        assertArrayEquals(original, Files.readAllBytes(backup.toPath()));
        assertEquals(0, context.getCacheDir().list((dir, name) -> name.startsWith("eh-import-")).length);
    }

    @Test
    public void upgradesInstalledLegacyForkDatabases() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        initializePreferences(context);
        for (int version : new int[] {8, 9, 1_000_009}) {
            File installed = context.getDatabasePath("eh.db");
            installed.getParentFile().mkdirs();
            try (SQLiteDatabase source = upstream(7, installed)) {
                source.execSQL("ALTER TABLE QUICK_SEARCH ADD COLUMN SUBSCRIBED INTEGER NOT NULL DEFAULT 0");
                source.execSQL("UPDATE QUICK_SEARCH SET SUBSCRIBED = 1");
                if (version >= 9) {
                    source.execSQL("ALTER TABLE DOWNLOADS ADD COLUMN FIRST_GID INTEGER");
                    source.execSQL("UPDATE DOWNLOADS SET FIRST_GID = 40");
                }
                source.setVersion(version);
            }
            Settings.setGalleryVersionUpdatePromptPending(false);
            EhDB.initialize(context);
            DaoSession session = ReflectionHelpers.getStaticField(EhDB.class, "sDaoSession");
            try {
                assertImportedRows((SQLiteDatabase) session.getDatabase().getRawDatabase(),
                        true, version >= 9 ? 40L : null);
                assertNull(session.getGalleryTagsDao().load(42L).location);
                assertEquals(version == 8, Settings.isGalleryVersionUpdatePromptPending());
            } finally {
                session.getDatabase().close();
                ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", null);
                context.deleteDatabase("eh.db");
            }
        }
    }

    @Test
    public void compatibleExportKeepsVersion8ShapeAndCanBeReimported() throws Exception {
        try (SQLiteDatabase db = upstream(7)) {
            EhDB.prepareImportDatabase(db);
            db.execSQL("UPDATE QUICK_SEARCH SET SUBSCRIBED = 1");
            db.execSQL("UPDATE DOWNLOADS SET FIRST_GID = 40");
            db.execSQL("UPDATE Gallery_Tags SET LOCATION = 'beach'");
            Method export = EhDB.class.getDeclaredMethod("makeUpstreamCompatible", SQLiteDatabase.class);
            export.setAccessible(true);
            export.invoke(null, db);
            assertEquals(8, db.getVersion());
            try (Cursor cursor = db.rawQuery("SELECT * FROM QUICK_SEARCH", null)) {
                assertEquals(-1, cursor.getColumnIndex("SUBSCRIBED"));
            }
            try (Cursor cursor = db.rawQuery("SELECT * FROM DOWNLOADS", null)) {
                assertEquals(-1, cursor.getColumnIndex("FIRST_GID"));
            }
            // Match all upstream 8 table columns, including LOCATION.
            try (SQLiteDatabase expected = upstream(8)) {
                for (org.greenrobot.greendao.AbstractDao<?, ?> dao : new DaoMaster(db).newSession().getAllDaos()) {
                    if (!hasTable(expected, dao.getTablename())) {
                        // Fork-only tables are left out of a compatible export.
                        assertFalse(dao.getTablename(), hasTable(db, dao.getTablename()));
                        continue;
                    }
                    String query = "SELECT * FROM \"" + dao.getTablename() + "\" LIMIT 0";
                    try (Cursor actualColumns = db.rawQuery(query, null);
                            Cursor expectedColumns = expected.rawQuery(query, null)) {
                        assertArrayEquals(expectedColumns.getColumnNames(), actualColumns.getColumnNames());
                    }
                }
            }
            assertTrue(EhDB.prepareImportDatabase(db));
            assertImportedRows(db, false, null);
            assertEquals("beach", new DaoMaster(db).newSession().getGalleryTagsDao().load(42L).location);
        }
    }

    @Test
    public void importsPreviousFork1000009Backup() throws Exception {
        try (SQLiteDatabase db = upstream(7)) {
            db.execSQL("ALTER TABLE QUICK_SEARCH ADD COLUMN SUBSCRIBED INTEGER NOT NULL DEFAULT 0");
            db.execSQL("UPDATE QUICK_SEARCH SET SUBSCRIBED = 1");
            db.execSQL("ALTER TABLE DOWNLOADS ADD COLUMN FIRST_GID INTEGER");
            db.execSQL("UPDATE DOWNLOADS SET FIRST_GID = 40");
            db.setVersion(1_000_009);
            assertFalse(EhDB.prepareImportDatabase(db));
            assertImportedRows(db, true, 40L);
            assertNull(new DaoMaster(db).newSession().getGalleryTagsDao().load(42L).location);
        }
    }

    @Test
    public void normalAndCompatibleBackupsPreserveLocation() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        try (SQLiteDatabase source = upstream(8)) {
            EhDB.prepareImportDatabase(source);
            ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", new DaoMaster(source).newSession());
            for (boolean compatible : new boolean[] {false, true}) {
                File backup = new File(context.getCacheDir(), "export-" + compatible + ".db");
                assertTrue(compatible ? EhDB.exportDBCompatible(context, backup) : EhDB.exportDB(context, backup));
                try (SQLiteDatabase exported = SQLiteDatabase.openDatabase(backup.getPath(), null, 0)) {
                    assertEquals(compatible ? 8 : DaoMaster.SCHEMA_VERSION, exported.getVersion());
                    EhDB.prepareImportDatabase(exported);
                    assertImportedRows(exported, false, null);
                    assertEquals("beach", new DaoMaster(exported).newSession().getGalleryTagsDao().load(42L).location);
                }
            }
        } finally {
            ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", null);
        }
    }

    @Test
    @Config(application = ImportTestApplication.class)
    public void forkFieldsRoundTripAndCompatibleExportLeavesLiveFieldsIntact() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        initializePreferences(context);
        for (boolean compatible : new boolean[] {false, true}) {
            File backup = new File(context.getCacheDir(), "fork-round-trip-" + compatible + ".db");
            try (SQLiteDatabase source = upstream(8)) {
                EhDB.prepareImportDatabase(source);
                source.execSQL("UPDATE QUICK_SEARCH SET SUBSCRIBED = 1");
                source.execSQL("UPDATE DOWNLOADS SET FIRST_GID = 40");
                DaoSession sourceSession = new DaoMaster(source).newSession();
                ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", sourceSession);
                // Insert directly: a backup keeps the time an entry was added.
                sourceSession.getWatchLaterDao().insert(watchLaterGallery());
                assertTrue(compatible ? EhDB.exportDBCompatible(context, backup) : EhDB.exportDB(context, backup));
                assertEquals(1, sourceSession.getWatchLaterDao().count());
                // Removing fork columns must apply to the export only.
                assertEquals(DaoMaster.SCHEMA_VERSION, source.getVersion());
                assertTrue(sourceSession.getQuickSearchDao().load(1L).subscribed);
                assertEquals(Long.valueOf(40), sourceSession.getDownloadsDao().load(42L).getFirstGid());
                assertEquals("beach", sourceSession.getGalleryTagsDao().load(42L).location);
            }
            byte[] original = Files.readAllBytes(backup.toPath());
            try (SQLiteDatabase destination = SQLiteDatabase.create(null)) {
                DaoMaster.createAllTables(new org.greenrobot.greendao.database.StandardDatabase(destination), false);
                DaoSession session = new DaoMaster(destination).newSession();
                ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", session);
                ReflectionHelpers.setField(context, "mDownloadManager", null);
                Settings.setGalleryVersionUpdatePromptPending(false);
                for (int repeat = 0; repeat < 2; repeat++) {
                    assertNull(EhDB.importDB(context, backup, new Handler(Looper.getMainLooper())));
                    assertEquals(1, session.getDownloadsDao().count());
                    assertEquals(1, session.getQuickSearchDao().count());
                    assertEquals(1, session.getGalleryTagsDao().count());
                    assertEquals(compatible ? null : Long.valueOf(40), session.getDownloadsDao().load(42L).getFirstGid());
                    assertEquals(!compatible, session.getQuickSearchDao().loadAll().get(0).subscribed);
                    assertEquals("file:///test.zip", session.getDownloadsDao().load(42L).getArchiveUri());
                    assertEquals("beach", session.getGalleryTagsDao().load(42L).location);
                    // Upstream has no watch later list; a normal backup keeps it without duplicates.
                    assertEquals(compatible ? 0 : 1, session.getWatchLaterDao().count());
                    if (!compatible) {
                        com.hippo.ehviewer.dao.WatchLaterInfo restored = session.getWatchLaterDao().load(7L);
                        assertEquals("later", restored.title);
                        assertEquals(30, restored.pages);
                        assertEquals(1_000L, restored.time);
                    }
                    assertEquals(compatible, Settings.isGalleryVersionUpdatePromptPending());
                }
            } finally {
                ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", null);
                ReflectionHelpers.setField(context, "mDownloadManager", null);
            }
            assertArrayEquals(original, Files.readAllBytes(backup.toPath()));
            assertEquals(0, context.getCacheDir().list((dir, name) -> name.startsWith("eh-import-")).length);
        }
    }

    private static com.hippo.ehviewer.dao.WatchLaterInfo watchLaterGallery() {
        com.hippo.ehviewer.client.data.GalleryInfo gallery = new com.hippo.ehviewer.client.data.GalleryInfo();
        gallery.gid = 7L;
        gallery.token = "token7";
        gallery.title = "later";
        gallery.pages = 30;
        com.hippo.ehviewer.dao.WatchLaterInfo info = new com.hippo.ehviewer.dao.WatchLaterInfo(gallery);
        info.time = 1_000L;
        return info;
    }

    private static boolean hasTable(SQLiteDatabase db, String table) {
        try (Cursor cursor = db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", new String[] {table})) {
            return cursor.moveToFirst();
        }
    }

    @Test
    public void watchLaterIsCreatedForOlderBackupsAndLeftOutOfCompatibleOnes() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        try (SQLiteDatabase source = upstream(8)) {
            source.setVersion(1_000_013);
            assertFalse(hasTable(source, "WATCH_LATER"));
            EhDB.prepareImportDatabase(source);
            assertTrue(hasTable(source, "WATCH_LATER"));
            DaoSession live = new DaoMaster(source).newSession();
            ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", live);
            assertTrue(EhDB.putWatchLater(watchLaterGallery()));
            assertFalse(EhDB.putWatchLater(watchLaterGallery()));
            assertTrue(EhDB.containWatchLater(7L));
            // Adding again, even from a listed entry, counts as a new addition.
            assertTrue(live.getWatchLaterDao().load(7L).time > 1_000L);
            live.getWatchLaterDao().update(watchLaterGallery());
            live.clear();
            for (boolean compatible : new boolean[] {false, true}) {
                File backup = new File(context.getCacheDir(), "watch-later-" + compatible + ".db");
                assertTrue(compatible ? EhDB.exportDBCompatible(context, backup) : EhDB.exportDB(context, backup));
                try (SQLiteDatabase exported = SQLiteDatabase.openDatabase(backup.getPath(), null, 0)) {
                    assertEquals(!compatible, hasTable(exported, "WATCH_LATER"));
                    if (compatible) assertUpstream8Schema(exported);
                    EhDB.prepareImportDatabase(exported);
                    assertEquals(compatible ? 0 : 1,
                            new DaoMaster(exported).newSession().getWatchLaterDao().count());
                }
            }
            // The live list is untouched by either export.
            assertEquals(1, live.getWatchLaterDao().count());
        } finally {
            ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", null);
        }
    }

    @Test
    public void watchLaterBatchKeepsTheGivenOrderNewestFirst() throws Exception {
        try (SQLiteDatabase source = upstream(8)) {
            EhDB.prepareImportDatabase(source);
            ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", new DaoMaster(source).newSession());
            java.util.List<com.hippo.ehviewer.client.data.GalleryInfo> batch = new java.util.ArrayList<>();
            for (long gid : new long[] {3L, 1L, 2L}) {
                com.hippo.ehviewer.client.data.GalleryInfo gallery = new com.hippo.ehviewer.client.data.GalleryInfo();
                gallery.gid = gid;
                gallery.token = "t" + gid;
                batch.add(gallery);
            }
            assertEquals(3, EhDB.putWatchLater(batch));
            assertEquals(0, EhDB.putWatchLater(batch));
            java.util.List<com.hippo.ehviewer.dao.WatchLaterInfo> all = EhDB.getAllWatchLater();
            assertEquals(3L, all.get(0).gid);
            assertEquals(1L, all.get(1).gid);
            assertEquals(2L, all.get(2).gid);
            EhDB.removeWatchLater(java.util.Arrays.asList(3L, 2L));
            assertEquals(1, EhDB.getWatchLaterCount());
            EhDB.clearWatchLater();
            assertEquals(0, EhDB.getWatchLaterCount());
        } finally {
            ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", null);
        }
    }

    private void assertUpstream8Schema(SQLiteDatabase actual) throws Exception {
        assertEquals(8, actual.getVersion());
        try (SQLiteDatabase expected = upstream(8)) {
            for (org.greenrobot.greendao.AbstractDao<?, ?> dao : new DaoMaster(expected).newSession().getAllDaos()) {
                String query = "PRAGMA table_info(\"" + dao.getTablename() + "\")";
                try (Cursor expectedColumns = expected.rawQuery(query, null);
                        Cursor actualColumns = actual.rawQuery(query, null)) {
                    assertEquals(dao.getTablename(), expectedColumns.getCount(), actualColumns.getCount());
                    while (expectedColumns.moveToNext()) {
                        assertTrue(actualColumns.moveToNext());
                        for (int i = 0; i < expectedColumns.getColumnCount(); i++) {
                            assertEquals(dao.getTablename() + "." + expectedColumns.getColumnName(i),
                                    expectedColumns.getString(i), actualColumns.getString(i));
                        }
                    }
                }
            }
        }
        try (Cursor integrity = actual.rawQuery("PRAGMA integrity_check", null)) {
            assertTrue(integrity.moveToFirst());
            assertEquals("ok", integrity.getString(0));
        }
    }

    @Test
    public void normalBackupKeepsFoldersAndCompatibleBackupFlattensWithoutChangingLiveData() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        try (SQLiteDatabase source = upstream(8)) {
            EhDB.prepareImportDatabase(source);
            DaoSession live = new DaoMaster(source).newSession();
            live.getDownloadLabelDao().insert(new com.hippo.ehviewer.dao.DownloadLabel(11L, "folder", 0, true, null));
            live.getDownloadLabelDao().insert(new com.hippo.ehviewer.dao.DownloadLabel(12L, "child", 1, false, 11L));
            source.execSQL("UPDATE DOWNLOADS SET LABEL='child'");
            ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", live);
            for (boolean compatible : new boolean[] {false, true}) {
                File backup = new File(context.getCacheDir(), "folders-" + compatible + ".db");
                assertTrue(compatible ? EhDB.exportDBCompatible(context, backup) : EhDB.exportDB(context, backup));
                try (SQLiteDatabase exported = SQLiteDatabase.openDatabase(backup.getPath(), null, 0)) {
                    if (compatible) assertUpstream8Schema(exported);
                    EhDB.prepareImportDatabase(exported);
                    DaoSession restored = new DaoMaster(exported).newSession();
                    assertEquals(compatible ? 1 : 2, restored.getDownloadLabelDao().count());
                    assertEquals(compatible ? null : Long.valueOf(11), restored.getDownloadLabelDao().load(12L).getParentId());
                    assertEquals("child", restored.getDownloadsDao().load(42L).label);
                }
                live.clear();
                assertTrue(live.getDownloadLabelDao().load(11L).getFolder());
                assertEquals(Long.valueOf(11), live.getDownloadLabelDao().load(12L).getParentId());
            }
        } finally { ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", null); }
    }

    @Test
    public void compatibleExportAfterInstalledForkUpgradesMatchesUpstream8() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        initializePreferences(context);
        for (int version : new int[] {8, 9, 1_000_009}) {
            File installed = context.getDatabasePath("eh.db");
            installed.getParentFile().mkdirs();
            try (SQLiteDatabase source = upstream(7, installed)) {
                source.execSQL("ALTER TABLE QUICK_SEARCH ADD COLUMN SUBSCRIBED INTEGER NOT NULL DEFAULT 0");
                source.execSQL("UPDATE QUICK_SEARCH SET SUBSCRIBED = 1");
                if (version >= 9) {
                    source.execSQL("ALTER TABLE DOWNLOADS ADD COLUMN FIRST_GID INTEGER");
                    source.execSQL("UPDATE DOWNLOADS SET FIRST_GID = 40");
                }
                source.setVersion(version);
            }
            EhDB.initialize(context);
            DaoSession session = ReflectionHelpers.getStaticField(EhDB.class, "sDaoSession");
            try {
                File backup = new File(context.getCacheDir(), "upgraded-compatible-" + version + ".db");
                assertTrue(EhDB.exportDBCompatible(context, backup));
                try (SQLiteDatabase exported = SQLiteDatabase.openDatabase(backup.getPath(), null, 0)) {
                    assertUpstream8Schema(exported);
                    assertTrue(EhDB.prepareImportDatabase(exported));
                    assertImportedRows(exported, false, null);
                    assertNull(new DaoMaster(exported).newSession().getGalleryTagsDao().load(42L).location);
                }
                // Exporting does not downgrade the installed fork database.
                assertTrue(session.getQuickSearchDao().load(1L).subscribed);
                assertEquals(version >= 9 ? Long.valueOf(40) : null, session.getDownloadsDao().load(42L).getFirstGid());
            } finally {
                session.getDatabase().close();
                ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", null);
                context.deleteDatabase("eh.db");
            }
        }
    }

    @Test
    public void compatibleExportReadsLiveWalRowsAndProducesStandaloneUpstream8File() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        File sourceFile = new File(context.getCacheDir(), "fork-wal-source.db");
        try (SQLiteDatabase source = upstream(8, sourceFile)) {
            EhDB.prepareImportDatabase(source);
            assertTrue(source.enableWriteAheadLogging());
            source.execSQL("UPDATE DOWNLOADS SET TITLE = 'committed in WAL', FIRST_GID = 40");
            source.execSQL("UPDATE QUICK_SEARCH SET SUBSCRIBED = 1");
            ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", new DaoMaster(source).newSession());
            File backup = new File(context.getCacheDir(), "fork-wal-compatible.db");
            assertTrue(EhDB.exportDBCompatible(context, backup));
            assertFalse(new File(backup.getPath() + "-wal").exists());
            assertFalse(new File(backup.getPath() + "-shm").exists());
            try (SQLiteDatabase exported = SQLiteDatabase.openDatabase(backup.getPath(), null,
                    SQLiteDatabase.OPEN_READONLY);
                    Cursor row = exported.rawQuery("SELECT TITLE, ARCHIVE_URI FROM DOWNLOADS WHERE GID = 42", null)) {
                assertUpstream8Schema(exported);
                assertTrue(row.moveToFirst());
                assertEquals("committed in WAL", row.getString(0));
                assertEquals("file:///test.zip", row.getString(1));
            }
        } finally {
            ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", null);
        }
    }

    @Test
    public void rejectsFutureForkBackupWithoutRewritingItOrTouchingLiveData() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        File backup = new File(context.getCacheDir(), "future-fork.db");
        try (SQLiteDatabase source = upstream(8, backup)) {
            source.setVersion(DaoMaster.SCHEMA_VERSION + 1);
        }
        byte[] original = Files.readAllBytes(backup.toPath());
        // Rejection must occur before obtaining a live DAO session or DownloadManager.
        ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", null);
        assertNotNull(EhDB.importDB(context, backup, new Handler(Looper.getMainLooper())));
        assertArrayEquals(original, Files.readAllBytes(backup.toPath()));
        assertEquals(0, context.getCacheDir().list((dir, name) -> name.startsWith("eh-import-")).length);
    }
}
