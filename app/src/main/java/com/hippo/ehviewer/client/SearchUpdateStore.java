package com.hippo.ehviewer.client;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;

import androidx.annotation.VisibleForTesting;

import com.hippo.ehviewer.EhApplication;

import com.hippo.ehviewer.EhDB;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.client.data.ListUrlBuilder;
import com.hippo.ehviewer.dao.QuickSearch;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Query-local checkpoints/browsing and shared notification confirmations. No per-check history is retained. */
public final class SearchUpdateStore extends SQLiteOpenHelper {
    public static final String DATABASE = "search-updates.db";
    public static final int HISTORY_LIMIT = 1000;
    private static Context defaultContext;
    private static SearchUpdateStore shared;
    private final Context appContext;

    public static synchronized void initialize(Context context) { defaultContext = context.getApplicationContext(); }

    public SearchUpdateStore(Context context) {
        super(context.getApplicationContext(), DATABASE, null, 3);
        appContext = context.getApplicationContext();
    }

    /** One helper per process: its synchronized ledger methods only exclude each other when callers
     * share the instance, and reopening the database for every page check is wasted work. */
    public static synchronized SearchUpdateStore open() {
        Context context = (defaultContext != null ? defaultContext : Settings.getApplicationContext())
                .getApplicationContext();
        if (shared == null || shared.appContext != context) {
            if (shared != null) shared.release();
            shared = new SearchUpdateStore(context);
        }
        return shared;
    }

    /** The shared instance stays open for the life of the process; try-with-resources callers are no-ops. */
    @Override public void close() {
        synchronized (SearchUpdateStore.class) {
            if (this == shared) return;
        }
        super.close();
    }

    private void release() { super.close(); }

    /** Closes the shared connection first: an open database file cannot be deleted on every platform. */
    @VisibleForTesting
    public static synchronized boolean deleteDatabase(Context context) {
        if (shared != null) {
            shared.release();
            shared = null;
        }
        return context.deleteDatabase(DATABASE);
    }

    public static void saveBrowsingInBackground(Runnable save) {
        EhApplication.getSearchHistoryExecutor().execute(() -> {
            try {
                save.run();
            } catch (RuntimeException error) {
                Log.w("SearchUpdateStore", "Unable to save browsing state", error);
            }
        });
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE queries (id TEXT PRIMARY KEY, scope TEXT NOT NULL, "
                + "version INTEGER NOT NULL DEFAULT 0, checked INTEGER NOT NULL DEFAULT 0, viewed INTEGER NOT NULL DEFAULT 0, "
                + "initialized INTEGER NOT NULL DEFAULT 0, head INTEGER NOT NULL DEFAULT 0, "
                + "floor INTEGER NOT NULL DEFAULT 0, complete INTEGER NOT NULL DEFAULT 0, "
                + "exhausted INTEGER NOT NULL DEFAULT 0, touched INTEGER NOT NULL DEFAULT 0, "
                + "conditions TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE TABLE galleries (query_id TEXT NOT NULL, gid INTEGER NOT NULL, "
                + "posted INTEGER NOT NULL, qualified INTEGER NOT NULL DEFAULT 0, "
                + "active INTEGER NOT NULL DEFAULT 0, "
                + "detected INTEGER NOT NULL DEFAULT 0, acknowledged INTEGER NOT NULL DEFAULT 0, "
                + "browsed INTEGER NOT NULL DEFAULT 0, "
                + "snapshot INTEGER NOT NULL DEFAULT 0, touched INTEGER NOT NULL, "
                + "PRIMARY KEY(query_id,gid)) WITHOUT ROWID");
        db.execSQL("CREATE INDEX galleries_identity ON galleries(gid,acknowledged)");
        db.execSQL("CREATE INDEX queries_scope ON queries(scope)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 1 || oldVersion > 2 || newVersion != 3) {
            throw new IllegalStateException("Unsupported search state version: " + oldVersion);
        }
        if (oldVersion == 1) {
            db.execSQL("ALTER TABLE galleries ADD COLUMN browsed INTEGER NOT NULL DEFAULT 0");
            // Recover query-local browsing from its own frontier, never from shared acknowledgements.
            db.execSQL("UPDATE galleries SET browsed=1 WHERE EXISTS (SELECT 1 FROM queries q "
                    + "WHERE q.id=galleries.query_id AND q.viewed>0 AND galleries.detected<=q.viewed)");
        }
        if (!hasColumn(db, "queries", "conditions")) {
            db.execSQL("ALTER TABLE queries ADD COLUMN conditions TEXT NOT NULL DEFAULT ''");
        }
        migrateScopes(db);
    }

    private static boolean hasColumn(SQLiteDatabase db, String table, String column) {
        try (Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            int name = c.getColumnIndexOrThrow("name");
            while (c.moveToNext()) if (column.equals(c.getString(name))) return true;
        }
        return false;
    }

    /** Inputs for moving version 2 rows, keyed by the single-layer context, to the durable scope. */
    record ScopeMigration(String scope, String conditions, String legacyKey, Set<String> queries) { }

    @VisibleForTesting
    static Supplier<ScopeMigration> scopeMigration = SearchUpdateStore::currentScopeMigration;

    static ScopeMigration currentScopeMigration() {
        Set<String> queries = new HashSet<>();
        for (QuickSearch bookmark : EhDB.getAllQuickSearch()) {
            ListUrlBuilder builder = new ListUrlBuilder(); builder.set(bookmark);
            queries.add(queryKey(builder));
        }
        ListUrlBuilder eh = new ListUrlBuilder();
        eh.setMode(ListUrlBuilder.MODE_SUBSCRIPTION);
        queries.add(queryKey(eh));
        String key = SubscriptionSearchContext.key();
        return new ScopeMigration(SubscriptionSearchContext.scopeOf(key), SubscriptionSearchContext.conditionsOf(key),
                SubscriptionSearchContext.legacyKey(), queries);
    }

    /**
     * A v2 key hashes the account, site and filters together. Only an exact match proves
     * ownership. Keep unverified rows under their old keys, even if they were touched last.
     */
    private static void migrateScopes(SQLiteDatabase db) {
        ScopeMigration migration;
        try {
            migration = scopeMigration.get();
        } catch (RuntimeException error) {
            Log.w("SearchUpdateStore", "Search state kept under legacy scopes", error);
            return;
        }
        // SQLiteOpenHelper runs the upgrade in a transaction. Let a failed move roll back.
        Set<String> queries = new HashSet<>(migration.queries());
        queries.add("eh-subscription");
        queries.add("legacy-unread:eh");
        queries.add("legacy-unread:bookmark");
        for (String query : queries) {
            String from = SubscriptionProgressStore.key(migration.legacyKey(), query);
            String to = id(migration.scope(), query);
            ContentValues state = new ContentValues();
            state.put("id", to);
            state.put("scope", migration.scope());
            state.put("conditions", migration.conditions());
            if (db.updateWithOnConflict("queries", state, "id=? AND scope=?",
                    new String[]{from, migration.legacyKey()}, SQLiteDatabase.CONFLICT_IGNORE) == 0) continue;
            ContentValues owner = new ContentValues();
            owner.put("query_id", to);
            db.update("galleries", owner, "query_id=?", new String[]{from});
        }
    }

    /** Pagination and presentation do not define the identity of a logical search. */
    public static String queryKey(ListUrlBuilder builder) {
        int rating = Math.max(builder.getEffectiveMinRatingHundredths(), builder.getSubscriptionMinRatingHundredths());
        if (builder.getMode() == ListUrlBuilder.MODE_SUBSCRIPTION) {
            int defaultRating = Settings.getEnablePreciseRatingFilter()
                    ? Settings.getPersistentMinRatingHundredths() : 0;
            return rating == defaultRating ? "eh-subscription" : "eh-subscription#rating=" + rating;
        }
        ListUrlBuilder first = builder.clone();
        first.setPageIndex(0);
        URI url = URI.create(first.buildWithoutRatingFilter());
        return SubscriptionProgressStore.key("query-v3", url.getRawPath()
                + (url.getRawQuery() == null ? "" : "?" + url.getRawQuery())
                + "#rating=" + rating);
    }

    /** Rows belong to the durable scope; callers may pass a full context key. */
    private static String durable(String scope) {
        return SubscriptionSearchContext.scopeOf(scope);
    }

    private static String id(String scope, String query) {
        return SubscriptionProgressStore.key(durable(scope), query);
    }

    public boolean isInitializedEmpty(String scope, String query) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT initialized,floor FROM queries WHERE id=?", new String[]{id(scope, query)})) {
            return c.moveToFirst() && c.getInt(0) != 0 && c.getLong(1) == 0;
        }
    }

    private record Entry(long posted, boolean qualified, long detected, boolean acknowledged,
                         long snapshot, boolean active, boolean browsed) { }

    public static final class Snapshot {
        /** Durable scope owning the rows. */
        public final String scope;
        /** The context the caller read with: a full key, or a plain scope. */
        public final String context;
        public final String query;
        public final boolean initialized;
        /** version is an optimistic revision; checked/viewed are independent committed frontiers. */
        public final long version, checked, viewed, head, floor;
        public final boolean complete, exhausted;
        /** Conditions of the stored checkpoint, and those this pass's results are fetched under. */
        public final String conditions;
        @androidx.annotation.Nullable public final String expectedConditions;
        private final Map<Long, Entry> entries;
        private final Set<Long> confirmed;

        private Snapshot(String scope, String context, String query, boolean initialized, long version,
                         long checked, long viewed, long head, long floor, boolean complete, boolean exhausted,
                         String conditions, @androidx.annotation.Nullable String expectedConditions,
                         Map<Long, Entry> entries, Set<Long> confirmed) {
            this.scope = scope; this.context = context; this.query = query; this.initialized = initialized;
            this.version = version; this.checked = checked; this.viewed = viewed; this.head = head; this.floor = floor;
            this.complete = complete; this.exhausted = exhausted;
            this.conditions = conditions; this.expectedConditions = expectedConditions;
            this.entries = entries; this.confirmed = confirmed;
        }

        /**
         * The checkpoint was made under other filters or search settings. Results older than its
         * newest gallery may only have become visible now, so this pass rebases the timeline:
         * only later arrivals are new, and the progress itself is kept.
         */
        public boolean rebasing() {
            return initialized && expectedConditions != null && !expectedConditions.equals(conditions);
        }

        public boolean isNew(GalleryInfo gallery) {
            return !confirmed.contains(gallery.gid) && isNewInQuery(gallery);
        }

        private boolean isNewInQuery(GalleryInfo gallery) {
            if (!initialized || gallery.gid <= 0) return false;
            Entry entry = entries.get(gallery.gid);
            if (entry != null && entry.qualified) return false;
            long posted = GallerySeenState.postedMinute(gallery.posted);
            if (rebasing()) {
                // A gallery recorded at the head minute was seen then (filtered out locally, if not
                // qualified); an unrecorded one in that minute may have arrived after the check.
                return head > 0 && (posted > head || posted == head && entry == null);
            }
            // An initialized empty query has already covered its entire (empty) result set.
            return posted == 0 || floor == 0 || posted > floor || (complete && posted == floor);
        }

        public Set<Long> unread() {
            Set<Long> result = new HashSet<>();
            entries.forEach((gid, row) -> {
                if (row.active && row.detected > 0 && !row.acknowledged && !confirmed.contains(gid)) result.add(gid);
            });
            return result;
        }

        public boolean isUnconfirmed(GalleryInfo gallery) {
            Entry entry = entries.get(gallery.gid);
            return entry != null && entry.detected > 0 && !entry.acknowledged
                    && !confirmed.contains(gallery.gid) || isNew(gallery);
        }

        // Shared acknowledgements suppress duplicate alerts, but cannot advance another query's divider.
        private Set<Long> unviewedInQuery() {
            Set<Long> result = new HashSet<>();
            entries.forEach((gid, row) -> {
                if (row.active && row.detected > 0 && !row.browsed) result.add(gid);
            });
            return result;
        }

        private boolean isUnviewedInQuery(GalleryInfo gallery) {
            Entry entry = entries.get(gallery.gid);
            return (entry != null && entry.detected > 0 && !entry.browsed) || isNewInQuery(gallery);
        }

        /** Legacy UI bundle adapter only; durable membership lives in the SQLite ledger. */
        public GallerySeenState displayWatermark() {
            if (!initialized) return GallerySeenState.empty();
            List<GalleryInfo> galleries = new ArrayList<>();
            entries.forEach((gid, row) -> {
                if (row.posted > 0) {
                    GalleryInfo gallery = new GalleryInfo(); gallery.gid = gid;
                    gallery.posted = java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", java.util.Locale.US)
                            .withZone(java.time.ZoneOffset.UTC)
                            .format(java.time.Instant.ofEpochSecond(row.posted * 60));
                    galleries.add(gallery);
                }
            });
            return GallerySeenState.empty().observe(galleries);
        }
    }

    /** A full context key also states the conditions under which the caller fetches results. */
    public synchronized Snapshot read(String scope, String query) {
        SQLiteDatabase db = getReadableDatabase();
        db.beginTransactionNonExclusive();
        try {
            Snapshot result = readSnapshot(durable(scope), scope, query,
                    SubscriptionSearchContext.conditionsOf(scope));
            db.setTransactionSuccessful();
            return result;
        } finally { db.endTransaction(); }
    }

    private Snapshot readSnapshot(String scope, String context, String query,
                                  @androidx.annotation.Nullable String expectedConditions) {
        SQLiteDatabase db = getReadableDatabase();
        String key = id(scope, query);
        long version = 0, checked = 0, viewed = 0, head = 0, floor = 0;
        boolean initialized = false, complete = false, exhausted = false;
        String conditions = "";
        try (Cursor c = db.rawQuery("SELECT version,viewed,initialized,head,floor,complete,exhausted,checked,conditions "
                + "FROM queries WHERE id=?", new String[]{key})) {
            if (c.moveToFirst()) {
                version = c.getLong(0); viewed = c.getLong(1); initialized = c.getInt(2) != 0;
                head = c.getLong(3); floor = c.getLong(4); complete = c.getInt(5) != 0;
                exhausted = c.getInt(6) != 0;
                checked = c.getLong(7);
                conditions = c.getString(8);
            }
        }
        Map<Long, Entry> entries = new HashMap<>();
        try (Cursor c = db.rawQuery("SELECT gid,posted,qualified,detected,acknowledged,snapshot,active,browsed "
                + "FROM galleries WHERE query_id=?", new String[]{key})) {
            while (c.moveToNext()) entries.put(c.getLong(0), new Entry(c.getLong(1),
                    c.getInt(2) != 0, c.getLong(3), c.getInt(4) != 0, c.getLong(5), c.getInt(6) != 0,
                    c.getInt(7) != 0));
        }
        Set<Long> confirmed = new HashSet<>();
        try (Cursor c = db.rawQuery("SELECT DISTINCT g.gid FROM galleries g JOIN queries q "
                + "ON q.id=g.query_id WHERE q.scope=? AND g.acknowledged=1 "
                + "AND g.gid IN (SELECT gid FROM galleries WHERE query_id=?)", new String[]{scope,key})) {
            while (c.moveToNext()) confirmed.add(c.getLong(0));
        }
        return new Snapshot(scope, context, query, initialized, version, checked, viewed, head, floor,
                complete, exhausted, conditions, expectedConditions, entries, confirmed);
    }

    /** A pass owns the immutable baseline captured before its first request. */
    public static final class Pass {
        public final Snapshot baseline;
        private final Map<Long, GalleryInfo> raw = new LinkedHashMap<>();
        private final Map<Long, GalleryInfo> eligible = new LinkedHashMap<>();
        private final Set<Long> pendingGids = new HashSet<>();
        private final Set<Long> pageConfirmed = new HashSet<>();
        private Pass previousPage;
        private int pageNumber;
        private boolean continuation;
        private long floor, head, scannedFloor;
        private boolean first = true, done, exhausted;
        // Successive queued snapshots share the last successful write of this browsing pass.
        private final CommitVersion commitVersion;

        private static final class CommitVersion {
            long expected;
            long savedFloor = -1;
            int savedPage;
            // Writer-owned history for checkpoint reconciliation and conflicts. No UI reads.
            final Map<Long, GalleryInfo> savedRaw = new HashMap<>();
            final Map<Long, GalleryInfo> savedEligible = new HashMap<>();
            final Set<Long> savedConfirmed = new HashSet<>();
            boolean superseded;
            CommitVersion(long expected) { this.expected = expected; }
        }

        public Pass(Snapshot baseline) {
            this(baseline, new CommitVersion(baseline.version));
        }

        private Pass(Snapshot baseline, CommitVersion commitVersion) {
            this.baseline = baseline;
            this.commitVersion = commitVersion;
        }

        Pass snapshotForCommit() {
            // Only copy this page. The baseline is immutable and the writer owns previous saves.
            Pass copy = new Pass(baseline, commitVersion);
            copy.pageNumber = ++pageNumber;
            copy.previousPage = previousPage;
            previousPage = copy;
            for (Long gid : pendingGids) {
                copy.raw.put(gid, raw.get(gid));
                if (eligible.containsKey(gid)) copy.eligible.put(gid, eligible.get(gid));
                if (pageConfirmed.contains(gid)) copy.pageConfirmed.add(gid);
            }
            pendingGids.clear();
            copy.floor = floor;
            copy.head = head;
            copy.scannedFloor = scannedFloor;
            copy.done = done;
            copy.exhausted = exhausted;
            return copy;
        }

        public void observe(List<GalleryInfo> rawPage, List<GalleryInfo> qualifiedPage,
                            String rawTailPosted, boolean hasMore) {
            Set<Long> ids = new HashSet<>();
            for (GalleryInfo gallery : rawPage) ids.add(gallery.gid);
            for (GalleryInfo gallery : qualifiedPage) ids.add(gallery.gid);
            try (SearchUpdateStore store = SearchUpdateStore.open()) {
                observe(rawPage, qualifiedPage, rawTailPosted, hasMore, store.confirmed(baseline.scope, ids));
            }
        }

        void observe(List<GalleryInfo> rawPage, List<GalleryInfo> qualifiedPage,
                     String rawTailPosted, boolean hasMore, Set<Long> confirmed) {
            for (GalleryInfo gallery : rawPage) {
                if (gallery.gid <= 0) continue;
                raw.put(gallery.gid, gallery);
                pendingGids.add(gallery.gid);
                head = Math.max(head, GallerySeenState.postedMinute(gallery.posted));
            }
            for (GalleryInfo gallery : qualifiedPage) if (gallery.gid > 0) {
                eligible.put(gallery.gid, gallery);
                raw.putIfAbsent(gallery.gid, gallery);
                pendingGids.add(gallery.gid);
            }
            pageConfirmed.addAll(confirmed);
            long tail = GallerySeenState.postedMinute(rawTailPosted);
            if (tail > 0) scannedFloor = tail;
            if (first) { floor = tail; first = false; }
            if (floor == 0 && tail > 0) floor = tail;
            exhausted = !hasMore;
            long required;
            if (baseline.rebasing()) {
                // Only arrivals after the old head can be new, so the scan need not reach the old floor.
                required = baseline.head > 0 ? Math.min(baseline.head, floor) : floor;
            } else {
                required = baseline.initialized && baseline.floor > 0 ? Math.min(baseline.floor, floor) : floor;
            }
            done = !hasMore || (tail > 0 && required > 0 && tail < required);
            // An empty baseline needs to cover every newly matching old result, not just page one.
            if (baseline.initialized && !baseline.rebasing() && baseline.floor == 0 && hasMore) done = false;
        }

        public boolean complete() { return done; }

        public Set<Long> newGids() {
            Set<Long> result = new HashSet<>();
            for (GalleryInfo gallery : eligible.values()) {
                if (!pageConfirmed.contains(gallery.gid) && baseline.isNew(gallery)) result.add(gallery.gid);
            }
            return result;
        }

        @VisibleForTesting int capturedRowCount() { return raw.size(); }

        // A skipped or rolled-back write is included in the next successful save. Newest rows win.
        private void includeUnsavedPages() {
            for (Pass page = previousPage; page != null && page.pageNumber > commitVersion.savedPage;
                    page = page.previousPage) {
                page.raw.forEach(raw::putIfAbsent);
                page.eligible.forEach(eligible::putIfAbsent);
                pageConfirmed.addAll(page.pageConfirmed);
            }
        }

        private boolean isInCheckpoint(GalleryInfo gallery) {
            return floor == 0 || GallerySeenState.postedMinute(gallery.posted) >= floor;
        }

        /** The divider describes this query's last visit; notification deduplication is separate. */
        public Set<Long> queryDisplayNewGids() {
            Set<Long> result = baseline.unviewedInQuery();
            for (GalleryInfo gallery : eligible.values()) {
                if (baseline.isUnviewedInQuery(gallery)) result.add(gallery.gid);
            }
            return result;
        }

        public Set<Long> displayNewGids() {
            Set<Long> result = baseline.unread();
            for (GalleryInfo gallery : eligible.values()) {
                if (baseline.isUnconfirmed(gallery)) result.add(gallery.gid);
            }
            result.removeAll(pageConfirmed);
            return result;
        }
    }

    /** A completed source advances atomically. Browsing may confirm a partial page without
     * advancing a newer check checkpoint past results which it has not actually scanned. */
    public synchronized void commit(Pass pass, boolean browsing) {
        if (browsing) {
            commitCapturedPage(pass.snapshotForCommit());
        } else {
            if (!pass.complete()) throw new IllegalStateException("Incomplete check");
            commitPage(pass, false);
        }
    }

    synchronized void commitCapturedPage(Pass page) {
        commitCapturedPage(page, false);
    }

    /** Returns true only if this write created a query, which can grow the history budget. */
    synchronized boolean commitCapturedPage(Pass page, boolean continuation) {
        synchronized (page.commitVersion) {
            if (page.pageNumber <= page.commitVersion.savedPage) return false;
            page.continuation = continuation;
            page.includeUnsavedPages();
            return commitPage(page, true);
        }
    }

    private boolean commitPage(Pass pass, boolean browsing) {
        Pass.CommitVersion progress = pass.commitVersion;
        SQLiteDatabase db = getWritableDatabase();
        String key = id(pass.baseline.scope, pass.baseline.query);
        long version;
        boolean stale, replaceCheckpoint;
        db.beginTransaction();
        try {
            Snapshot current = readSnapshot(pass.baseline.scope, pass.baseline.scope, pass.baseline.query, null);
            version = current.version + 1;
            boolean conflict = current.version != progress.expected;
            // Later pages of a superseded pass can acknowledge what they show but cannot
            // replace the newer check's coverage or deactivate its results.
            stale = conflict || browsing && progress.superseded;
            replaceCheckpoint = (pass.complete() || !current.initialized) && !stale && !pass.continuation;
            Set<Long> gidsToSave = pass.raw.keySet();
            if (browsing && (conflict || replaceCheckpoint && progress.savedFloor != pass.floor)) {
                gidsToSave = new HashSet<>(gidsToSave);
                if (conflict) {
                    gidsToSave.addAll(progress.savedRaw.keySet());
                } else {
                    // Earlier pages can enter or leave the checkpoint when a partial scan completes.
                    for (GalleryInfo gallery : progress.savedRaw.values()) {
                        Entry old = current.entries.get(gallery.gid);
                        if (pass.isInCheckpoint(gallery) != (old != null && old.snapshot != 0)) {
                            gidsToSave.add(gallery.gid);
                        }
                    }
                }
            }
            current.confirmed.addAll(confirmed(pass.baseline.scope, gidsToSave));
            ContentValues state = new ContentValues();
            state.put("id", key); state.put("scope", pass.baseline.scope);
            state.put("touched", System.currentTimeMillis());
            db.insertWithOnConflict("queries", null, state, SQLiteDatabase.CONFLICT_IGNORE);
            if (browsing && replaceCheckpoint) {
                reconcileMissingGalleries(db, key, pass, current);
            } else if (replaceCheckpoint && pass.complete()) {
                // Unless exhausted, the next page can still contain other IDs in the tail minute.
                // Keep qualified/discovery history so restoring a tag cannot trigger a new reminder.
                if (pass.exhausted) db.execSQL("UPDATE galleries SET active=0 WHERE query_id=? AND active=1", new Object[]{key});
                else if (pass.scannedFloor > 0) db.execSQL(
                        "UPDATE galleries SET active=0 WHERE query_id=? AND active=1 AND posted>?",
                        new Object[]{key, pass.scannedFloor});
            }
            for (long gid : gidsToSave) {
                GalleryInfo gallery = pass.raw.getOrDefault(gid, progress.savedRaw.get(gid));
                Entry old = current.entries.get(gid);
                GalleryInfo eligible = pass.eligible.getOrDefault(gid, progress.savedEligible.get(gid));
                boolean qualified = eligible != null;
                long firstDetected = old == null ? 0 : old.detected;
                if (qualified && firstDetected == 0 && (old == null || !old.qualified)
                        && pass.baseline.isNewInQuery(eligible)) firstDetected = version;
                // Only this browsing pass's results are confirmed; unrelated newer checks survive.
                boolean acknowledged = browsing && qualified || current.confirmed.contains(gid)
                        || old != null && old.acknowledged;
                long snapshot = old == null ? 0 : old.snapshot;
                if (replaceCheckpoint) {
                    if (!pass.isInCheckpoint(gallery)) snapshot = 0;
                    else if (!browsing || snapshot == 0) snapshot = version;
                }
                Entry next = new Entry(GallerySeenState.postedMinute(gallery.posted),
                        qualified || old != null && old.qualified, firstDetected, acknowledged, snapshot,
                        qualified || (stale || pass.continuation) && old != null && old.active, browsing && qualified || old != null && old.browsed);
                if (!browsing || !next.equals(old)) writeGallery(db, key, gid, next);
            }
            if (browsing && !pass.continuation) {
                // Overall acknowledgement includes captured unread entries outside the display batch.
                Set<Long> unread = pass.baseline.unread();
                unread.removeAll(pass.pageConfirmed);
                unread.removeAll(progress.savedConfirmed);
                List<Long> captured = new ArrayList<>(unread);
                for (int start = 0; start < captured.size(); start += 400) {
                    List<Object> args = new ArrayList<>(); args.add(key); args.add(pass.baseline.version);
                    args.addAll(captured.subList(start, Math.min(start + 400, captured.size())));
                    String placeholders = String.join(",", java.util.Collections.nCopies(args.size() - 2, "?"));
                    db.execSQL("UPDATE galleries SET acknowledged=1 WHERE query_id=? AND acknowledged=0 AND detected<=? "
                            + "AND gid IN (" + placeholders + ")", args.toArray());
                }
                List<Long> unviewed = new ArrayList<>(pass.baseline.unviewedInQuery());
                for (int start = 0; start < unviewed.size(); start += 400) {
                    List<Object> args = new ArrayList<>(); args.add(key); args.add(pass.baseline.version);
                    args.addAll(unviewed.subList(start, Math.min(start + 400, unviewed.size())));
                    String placeholders = String.join(",", java.util.Collections.nCopies(args.size() - 2, "?"));
                    db.execSQL("UPDATE galleries SET browsed=1 WHERE query_id=? AND browsed=0 AND detected<=? "
                            + "AND gid IN (" + placeholders + ")", args.toArray());
                }
                db.execSQL("UPDATE galleries SET acknowledged=1 WHERE acknowledged=0 AND gid IN (SELECT gid FROM galleries "
                                + "WHERE query_id=? AND acknowledged=1) AND query_id IN "
                                + "(SELECT id FROM queries WHERE scope=?)",
                        new Object[]{key, pass.baseline.scope});
            }
            state.clear();
            state.put("version", version);
            if (browsing && !pass.continuation) state.put("viewed", version);
            // Never replace a completed newer checkpoint with a stale browsing response.
            if (replaceCheckpoint) {
                if (pass.complete()) state.put("checked", version);
                state.put("initialized", 1); state.put("head", Math.max(current.head, pass.head));
                // In a merged request, a child with no matches at EOF is an initialized empty
                // query, even when other children supplied a nonzero raw tail timestamp.
                state.put("floor", pass.exhausted && pass.raw.isEmpty() && progress.savedRaw.isEmpty() ? 0 : pass.floor);
                state.put("complete", pass.complete() ? 1 : 0);
                state.put("exhausted", pass.exhausted ? 1 : 0);
                // The new checkpoint is interpreted under the conditions its results were fetched with.
                if (pass.baseline.expectedConditions != null) state.put("conditions", pass.baseline.expectedConditions);
                if (!browsing) db.execSQL("UPDATE galleries SET snapshot=0 WHERE query_id=? AND snapshot<>0 AND snapshot<>?",
                        new Object[]{key, version});
            }
            db.update("queries", state, "id=?", new String[]{key});
            db.execSQL("DELETE FROM galleries WHERE query_id=? AND snapshot=0 "
                            + "AND (acknowledged=1 OR detected=0 OR active=0) AND gid NOT IN "
                            + "(SELECT gid FROM galleries WHERE query_id=? AND active=1 AND detected>0 AND browsed=0) "
                            + "AND gid NOT IN "
                            + "(SELECT gid FROM galleries WHERE query_id=? AND snapshot=0 "
                            + "AND (acknowledged=1 OR detected=0 OR active=0) ORDER BY touched DESC,gid DESC LIMIT ?)",
                    new Object[]{key, key, key, HISTORY_LIMIT});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        progress.expected = version;
        if (browsing) {
            progress.superseded = stale;
            // Partial pages may have added more IDs in the first page's boundary minute.
            progress.savedFloor = replaceCheckpoint ? pass.floor : -1;
            progress.savedPage = pass.pageNumber;
            progress.savedRaw.putAll(pass.raw);
            progress.savedEligible.putAll(pass.eligible);
            progress.savedConfirmed.addAll(pass.pageConfirmed);
            pass.previousPage = null;
        }
        return version == 1;
    }

    private static void reconcileMissingGalleries(SQLiteDatabase db, String key, Pass pass, Snapshot current) {
        for (Map.Entry<Long, Entry> row : current.entries.entrySet()) {
            long gid = row.getKey();
            if (pass.raw.containsKey(gid) || pass.commitVersion.savedRaw.containsKey(gid)) continue;
            Entry old = row.getValue();
            boolean covered = pass.exhausted || pass.scannedFloor > 0 && old.posted > pass.scannedFloor;
            boolean deactivate = old.active && pass.complete() && covered;
            if (!deactivate && old.snapshot == 0) continue;
            ContentValues values = new ContentValues();
            if (deactivate) values.put("active", 0);
            if (old.snapshot != 0) values.put("snapshot", 0);
            db.update("galleries", values, "query_id=? AND gid=?", new String[]{key, Long.toString(gid)});
        }
    }

    private static void writeGallery(SQLiteDatabase db, String key, long gid, Entry entry) {
        ContentValues row = new ContentValues();
        row.put("query_id", key); row.put("gid", gid);
        row.put("posted", entry.posted); row.put("qualified", entry.qualified ? 1 : 0);
        row.put("active", entry.active ? 1 : 0); row.put("detected", entry.detected);
        row.put("acknowledged", entry.acknowledged ? 1 : 0); row.put("browsed", entry.browsed ? 1 : 0);
        row.put("snapshot", entry.snapshot); row.put("touched", System.currentTimeMillis());
        if (db.insertWithOnConflict("galleries", null, row, SQLiteDatabase.CONFLICT_REPLACE) < 0) {
            throw new SQLiteException("Unable to save gallery browsing state");
        }
    }

    public Set<Long> unread(String scope, List<String> queries) {
        scope = durable(scope);
        Set<Long> result = new HashSet<>();
        for (int start = 0; start < queries.size(); start += 400) {
            List<String> keys = new ArrayList<>();
            for (String query : queries.subList(start, Math.min(start + 400, queries.size()))) keys.add(id(scope, query));
            String placeholders = String.join(",", java.util.Collections.nCopies(keys.size(), "?"));
            keys.add(scope);
            try (Cursor c = getReadableDatabase().rawQuery("SELECT DISTINCT g.gid FROM galleries g "
                    + "WHERE g.query_id IN (" + placeholders + ") AND g.active=1 AND g.detected>0 AND g.acknowledged=0 "
                    + "AND NOT EXISTS (SELECT 1 FROM galleries a JOIN queries q ON q.id=a.query_id "
                    + "WHERE a.gid=g.gid AND a.acknowledged=1 AND q.scope=?)", keys.toArray(new String[0]))) {
                while (c.moveToNext()) result.add(c.getLong(0));
            }
        }
        return result;
    }

    Set<Long> confirmed(String scope, Set<Long> gids) {
        scope = durable(scope);
        List<Long> ids = new ArrayList<>(gids);
        Set<Long> result = new HashSet<>();
        for (int start = 0; start < ids.size(); start += 400) {
            List<String> args = new ArrayList<>(); args.add(scope);
            for (long gid : ids.subList(start, Math.min(start + 400, ids.size()))) args.add(Long.toString(gid));
            String placeholders = String.join(",", java.util.Collections.nCopies(args.size() - 1, "?"));
            try (Cursor c = getReadableDatabase().rawQuery("SELECT DISTINCT g.gid FROM galleries g "
                    + "JOIN queries q ON q.id=g.query_id WHERE q.scope=? AND g.acknowledged=1 "
                    + "AND g.gid IN (" + placeholders + ")", args.toArray(new String[0]))) {
                while (c.moveToNext()) result.add(c.getLong(0));
            }
        }
        return result;
    }

    void acknowledgeSnapshot(String scope, Set<String> queries, Set<Long> captured) {
        if (captured.isEmpty()) return;
        scope = durable(scope);
        SQLiteDatabase db = getWritableDatabase();
        List<Long> gids = new ArrayList<>(captured);
        db.beginTransaction();
        try {
            for (int start = 0; start < gids.size(); start += 400) {
                List<Long> batch = gids.subList(start, Math.min(start + 400, gids.size()));
                String placeholders = String.join(",", java.util.Collections.nCopies(batch.size(), "?"));
                Object[] args = new Object[batch.size() + 1];
                for (int i = 0; i < batch.size(); i++) args[i + 1] = batch.get(i);
                args[0] = scope;
                db.execSQL("UPDATE galleries SET acknowledged=1 WHERE acknowledged=0 AND query_id IN "
                        + "(SELECT id FROM queries WHERE scope=?) AND gid IN (" + placeholders + ")", args);
                for (String query : queries) {
                    args[0] = id(scope, query);
                    db.execSQL("UPDATE galleries SET browsed=1 WHERE browsed=0 AND query_id=? AND gid IN ("
                            + placeholders + ")", args);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void acknowledgeLegacy(String scope, String group) {
        Snapshot baseline = read(scope, "legacy-unread:" + group);
        if (baseline.initialized && baseline.unread().isEmpty() && baseline.unviewedInQuery().isEmpty()) return;
        Pass pass = new Pass(baseline);
        pass.observe(List.of(), List.of(), null, false);
        commit(pass, true);
    }

    /** Ordinary queries use the existing history LRU budget; bookmarks are retained. */
    public synchronized void trim(String scope, Set<String> bookmarkQueries, int limit) {
        scope = durable(scope);
        SQLiteDatabase db = getWritableDatabase();
        List<String> remove = new ArrayList<>();
        int ordinary = 0;
        try (Cursor c = db.rawQuery("SELECT id FROM queries WHERE scope=? ORDER BY touched DESC,id",
                new String[]{scope})) {
            Set<String> retained = new HashSet<>();
            for (String query : bookmarkQueries) retained.add(id(scope, query));
            retained.add(id(scope, "eh-subscription"));
            retained.add(id(scope, "legacy-unread:eh"));
            retained.add(id(scope, "legacy-unread:bookmark"));
            while (c.moveToNext()) {
                String key = c.getString(0);
                if (!retained.contains(key) && ++ordinary > limit) remove.add(key);
            }
        }
        db.beginTransaction();
        try {
            for (String key : remove) {
                db.delete("galleries", "query_id=?", new String[]{key});
                db.delete("queries", "id=?", new String[]{key});
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    /** Legacy unread IDs have no exact bookmark attribution: retain them once per scope/group. */
    public synchronized void migrateUnread(String scope, String group, Set<Long> gids) {
        scope = durable(scope);
        String query = "legacy-unread:" + group;
        if (read(scope, query).initialized) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues state = new ContentValues();
            state.put("id", id(scope, query)); state.put("scope", scope);
            state.put("initialized", 1); state.put("version", 1);
            db.insertOrThrow("queries", null, state);
            for (long gid : gids) {
                ContentValues row = new ContentValues();
                row.put("query_id", id(scope, query)); row.put("gid", gid); row.put("posted", 0);
                row.put("qualified", 1); row.put("active", 1); row.put("detected", 1); row.put("touched", 0);
                db.insertOrThrow("galleries", null, row);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
}
