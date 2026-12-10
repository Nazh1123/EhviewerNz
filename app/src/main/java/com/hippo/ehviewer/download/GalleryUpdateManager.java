/*
 * Copyright 2026 EhViewer contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package com.hippo.ehviewer.download;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hippo.beerbelly.SimpleDiskCache;
import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.client.EhUtils;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.spider.SpiderDen;
import com.hippo.ehviewer.spider.SpiderInfo;
import com.hippo.ehviewer.spider.SpiderQueen;
import com.hippo.streampipe.InputStreamPipe;
import com.hippo.unifile.UniFile;
import com.hippo.lib.yorozuya.SimpleHandler;
import com.hippo.util.IoThreadPoolExecutor;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/**
 * Persists gallery-update plans and reuses parent pages by pToken.
 *
 * <p>The old page number is deliberately not used as identity. A new gallery page is reused only
 * when a suitable old version has a readable local image with the same pToken.</p>
 */
public final class GalleryUpdateManager {

    private static final String TAG = GalleryUpdateManager.class.getSimpleName();
    private static final String PREFS_NAME = "gallery_update_plans";
    private static final String KEY_PREFIX = "target_";
    private static final String JSON_SOURCE_GID = "source_gid";
    private static final String JSON_PARENT_GIDS = "parent_gids";
    private static final String JSON_PROGRESS_MIGRATED = "progress_migrated";
    private static final String JSON_CONFIRMED_PREVIEW = "confirmed_preview";
    private static final String JSON_CONFIRMED_AT = "confirmed_at";
    private static final String FAILED_PTOKEN = "failed";

    private static final Map<Long, UpdatePlan> PLAN_CACHE = new ConcurrentHashMap<>();
    private static final Map<Long, Integer> UPDATE_STATE_CACHE = new ConcurrentHashMap<>();
    private static final Map<Long, Object> FAILURE_REQUESTS = new ConcurrentHashMap<>();
    private static final Set<Long> CLEANUP_IN_PROGRESS =
            Collections.synchronizedSet(new HashSet<>());
    private static final CopyOnWriteArrayList<UpdateStateListener> UPDATE_STATE_LISTENERS =
            new CopyOnWriteArrayList<>();

    public static final int UPDATE_STATE_PREPARING = 0;
    public static final int UPDATE_STATE_UPDATING = 1;
    public static final int UPDATE_STATE_FAILED = 2;
    public static final int UPDATE_STATE_UPDATED = 3;

    private GalleryUpdateManager() {
    }

    /** Receives transient state changes for gallery updates running in this app process. */
    public interface UpdateStateListener {
        void onGalleryUpdateStateChanged(long targetGid, int state);
    }

    public static void addUpdateStateListener(@NonNull UpdateStateListener listener) {
        UPDATE_STATE_LISTENERS.addIfAbsent(listener);
    }

    public static void removeUpdateStateListener(@NonNull UpdateStateListener listener) {
        UPDATE_STATE_LISTENERS.remove(listener);
    }

    @Nullable
    public static Integer getUpdateState(long targetGid) {
        return UPDATE_STATE_CACHE.get(targetGid);
    }

    public static void notifyUpdateStateChanged(long targetGid, int state) {
        if (state != UPDATE_STATE_FAILED) FAILURE_REQUESTS.remove(targetGid);
        UPDATE_STATE_CACHE.put(targetGid, state);
        for (UpdateStateListener listener : UPDATE_STATE_LISTENERS) {
            listener.onGalleryUpdateStateChanged(targetGid, state);
        }
    }

    /** Reading position resolved entirely from the downloaded gallery and local cache. */
    public static final class LocalReadingProgress {
        public final int currentPage;
        public final int totalPages;

        LocalReadingProgress(int currentPage, int totalPages) {
            this.currentPage = currentPage;
            this.totalPages = totalPages;
        }
    }

    /**
     * Returns the progress that would be migrated from a gallery-update source.
     * This performs local file/cache reads only and must be called off the main thread.
     */
    @NonNull
    public static LocalReadingProgress loadLocalReadingProgress(
            @NonNull Context context, @NonNull DownloadInfo info) {
        SpiderInfo downloaded = readDownloadedSpiderInfoHeader(info.gid);
        SpiderInfo cached = readCachedSpiderInfo(context, info.gid);

        int startPage = 0;
        int totalPages = Math.max(info.pages, info.total);
        if (downloaded != null) {
            startPage = Math.max(startPage, downloaded.startPage);
            totalPages = Math.max(totalPages, downloaded.pages);
        }
        if (cached != null) {
            startPage = Math.max(startPage, cached.startPage);
            totalPages = Math.max(totalPages, cached.pages);
        }

        totalPages = Math.max(0, totalPages);
        int currentPage = startPage > 0 && totalPages > 0
                ? Math.min(startPage, totalPages - 1) + 1 : 0;
        return new LocalReadingProgress(currentPage, totalPages);
    }

    public static final class UpdatePlan {
        public final long targetGid;
        public final long sourceGid;
        @NonNull
        public final List<Long> parentGids;
        final boolean confirmedPreview;
        /** When the update was confirmed; every record of this update uses it as its time. 0 if unknown. */
        public final long confirmedAt;
        private volatile SourcePages sourcePages;
        public volatile boolean progressMigrated;
        @NonNull
        public volatile String sourceTitle;

        UpdatePlan(long targetGid, long sourceGid, @NonNull List<Long> parentGids) {
            this(targetGid, sourceGid, parentGids, "");
        }

        UpdatePlan(long targetGid, long sourceGid, @NonNull List<Long> parentGids, String sourceTitle) {
            this(targetGid, sourceGid, parentGids, sourceTitle, false, 0L);
        }

        private UpdatePlan(long targetGid, long sourceGid, List<Long> parentGids, String sourceTitle,
                           boolean confirmedPreview, long confirmedAt) {
            this.targetGid = targetGid;
            this.sourceGid = sourceGid;
            this.parentGids = Collections.unmodifiableList(parentGids);
            this.sourceTitle = sourceTitle != null ? sourceTitle : "";
            this.confirmedPreview = confirmedPreview;
            this.confirmedAt = Math.max(0L, confirmedAt);
        }

        /** The record time for this update, falling back to {@code fallback} for older plans. */
        public long recordTime(long fallback) {
            return confirmedAt > 0L ? confirmedAt : fallback;
        }
    }

    record SourcePage(long gid, int index, UniFile file) {}

    record SourcePages(Map<String, List<SourcePage>> filesByPToken) {}

    @Nullable
    private static SharedPreferences preferences() {
        EhApplication application = EhApplication.getInstance();
        return application != null
                ? application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) : null;
    }

    public static synchronized void register(long targetGid, long sourceGid,
                                             @NonNull List<Long> parentGids) {
        register(targetGid, sourceGid, parentGids, "");
    }

    static synchronized boolean registerConfirmed(Context context, long targetGid, long sourceGid,
                                                   List<Long> parentGids, String sourceTitle,
                                                   @Nullable GalleryUpdatePreviewCheck.Result checked) {
        long confirmedAt = System.currentTimeMillis();
        boolean confirmed = checked != null && !checked.record().sourceDeletions.isEmpty();
        if (confirmed && !GalleryUpdateRecordStore.get(context)
                .saveConfirmed(checked.record(), checked.sourceInfo(), confirmedAt)) {
            return false;
        }
        return register(targetGid, sourceGid, parentGids, sourceTitle, confirmed, confirmedAt);
    }

    public static synchronized void register(long targetGid, long sourceGid,
                                             @NonNull List<Long> parentGids, String sourceTitle) {
        register(targetGid, sourceGid, parentGids, sourceTitle, false, System.currentTimeMillis());
    }

    private static boolean register(long targetGid, long sourceGid, List<Long> parentGids,
                                    String sourceTitle, boolean confirmedPreview, long confirmedAt) {
        SharedPreferences preferences = preferences();
        if (preferences == null || targetGid <= 0L || sourceGid <= 0L) {
            return false;
        }

        JSONArray parents = new JSONArray();
        ArrayList<Long> normalizedParents = new ArrayList<>();
        HashSet<Long> seen = new HashSet<>();
        for (Long gid : parentGids) {
            if (gid != null && gid > 0L && gid != targetGid && seen.add(gid)) {
                parents.put(gid);
                normalizedParents.add(gid);
            }
        }
        if (!seen.contains(sourceGid)) {
            parents.put(sourceGid);
            normalizedParents.add(sourceGid);
        }

        try {
            JSONObject json = new JSONObject();
            json.put(JSON_SOURCE_GID, sourceGid);
            json.put(JSON_PARENT_GIDS, parents);
            json.put("source_title", sourceTitle != null ? sourceTitle : "");
            if (confirmedPreview) json.put(JSON_CONFIRMED_PREVIEW, true);
            json.put(JSON_CONFIRMED_AT, confirmedAt);
            SharedPreferences.Editor edit = preferences.edit().putString(KEY_PREFIX + targetGid, json.toString());
            if (confirmedPreview) {
                if (!edit.commit()) return false;
            } else {
                edit.apply();
            }
            UpdatePlan plan = new UpdatePlan(targetGid, sourceGid, normalizedParents, sourceTitle,
                    confirmedPreview, confirmedAt);
            PLAN_CACHE.put(targetGid, plan);
            CLEANUP_IN_PROGRESS.remove(targetGid);
            notifyUpdateStateChanged(targetGid, UPDATE_STATE_UPDATING);
            return true;
        } catch (JSONException e) {
            Log.w(TAG, "Unable to persist gallery update plan", e);
            return false;
        }
    }

    @Nullable
    public static UpdatePlan getPlan(long targetGid) {
        UpdatePlan cached = PLAN_CACHE.get(targetGid);
        if (cached != null) {
            return cached;
        }
        SharedPreferences preferences = preferences();
        if (preferences == null) {
            return null;
        }
        String raw = preferences.getString(KEY_PREFIX + targetGid, null);
        if (TextUtils.isEmpty(raw)) {
            return null;
        }

        try {
            JSONObject json = new JSONObject(raw);
            long sourceGid = json.getLong(JSON_SOURCE_GID);
            JSONArray parents = json.getJSONArray(JSON_PARENT_GIDS);
            ArrayList<Long> parentGids = new ArrayList<>(parents.length());
            HashSet<Long> seen = new HashSet<>();
            for (int i = 0; i < parents.length(); i++) {
                long gid = parents.getLong(i);
                if (gid > 0L && gid != targetGid && seen.add(gid)) {
                    parentGids.add(gid);
                }
            }
            if (sourceGid <= 0L || parentGids.isEmpty()) {
                cancel(targetGid);
                return null;
            }
            UpdatePlan plan = new UpdatePlan(targetGid, sourceGid, parentGids,
                    json.optString("source_title", ""), json.optBoolean(JSON_CONFIRMED_PREVIEW),
                    json.optLong(JSON_CONFIRMED_AT, 0L));
            plan.progressMigrated = json.optBoolean(JSON_PROGRESS_MIGRATED, false);
            PLAN_CACHE.put(targetGid, plan);
            return plan;
        } catch (JSONException e) {
            Log.w(TAG, "Invalid gallery update plan for " + targetGid, e);
            cancel(targetGid);
            return null;
        }
    }

    @NonNull
    public static List<Long> getPlannedTargetGids() {
        SharedPreferences preferences = preferences();
        if (preferences == null) {
            return Collections.emptyList();
        }
        ArrayList<Long> result = new ArrayList<>();
        for (String key : preferences.getAll().keySet()) {
            if (!key.startsWith(KEY_PREFIX)) {
                continue;
            }
            try {
                result.add(Long.parseLong(key.substring(KEY_PREFIX.length())));
            } catch (NumberFormatException ignored) {
            }
        }
        return result;
    }

    public static boolean tryReuse(long targetGid, int targetIndex, @Nullable String pToken,
                                   @NonNull SpiderDen targetDen) {
        if (TextUtils.isEmpty(pToken) || FAILED_PTOKEN.equals(pToken)) {
            return false;
        }
        UpdatePlan plan = getPlan(targetGid);
        if (plan == null) {
            return false;
        }

        SourcePages source = plan.sourcePages;
        if (source == null) {
            synchronized (plan) {
                source = plan.sourcePages;
                if (source == null) {
                    source = loadSourcePages(plan.parentGids, () -> false);
                    if (getPlan(targetGid) != plan) return false;
                    plan.sourcePages = source;
                }
            }
        }

        List<SourcePage> matches = source.filesByPToken.get(pToken);
        if (matches == null) return false;
        for (SourcePage page : matches) {
            if (getPlan(targetGid) != plan) return false;
            UniFile file = page.file;
            var read = GalleryDownloadRangeStore.lock(page.gid).readLock();
            read.lock();
            try {
                if (!GalleryDownloadRangeStore.canPersist(page.gid, page.index)
                        || !file.exists() || file.length() <= 0L || !SpiderDen.isReadableImage(file)
                        || !targetDen.copyImageFrom(file, targetIndex)) continue;
            } finally {
                read.unlock();
            }
            copyIndexedResults(targetGid, targetIndex, targetDen, page);
            return true;
        }
        return false;
    }

    private static void copyIndexedResults(long targetGid, int targetIndex, SpiderDen targetDen, SourcePage page) {
        if (EhApplication.getInstance() == null) return;
        try {
            DownloadInfo parent = EhApplication.getDownloadManager().getDownloadInfo(page.gid);
            UniFile parentDir = parent != null ? SpiderDen.getExistingGalleryDownloadDir(parent) : null;
            UniFile targetDir = targetDen.getDownloadDir();
            if (parentDir != null && targetDir != null) {
                com.hippo.ehviewer.gallery.GalleryResultIndex.copyPage(EhApplication.getInstance(),
                        page.gid, targetGid, SpiderDen.generateImageFilename(page.index, ""),
                        SpiderDen.generateImageFilename(targetIndex, ""), parentDir, targetDir);
            }
        } catch (Exception error) {
            Log.w(TAG, "Cannot copy indexed results for updated page " + targetIndex, error);
        }
    }

    static Set<String> findLocallyCoveredTokens(List<Long> parentGids, BooleanSupplier cancelled) {
        return loadSourcePages(parentGids, cancelled).filesByPToken.keySet();
    }

    private static SourcePages loadSourcePages(List<Long> parentGids, BooleanSupplier cancelled) {
        DownloadManager manager = EhApplication.getDownloadManager();
        Map<String, List<SourcePage>> pages = new HashMap<>();
        List<Long> gids = new ArrayList<>(parentGids);
        gids.sort(Collections.reverseOrder());
        for (long gid : gids) {
            if (cancelled.getAsBoolean()) throw new CancellationException();
            DownloadInfo source = manager.getDownloadInfo(gid);
            if (source == null || source.state == DownloadInfo.STATE_WAIT
                    || source.state == DownloadInfo.STATE_DOWNLOAD || source.state == DownloadInfo.STATE_UPDATE) continue;
            var read = GalleryDownloadRangeStore.lock(gid).readLock();
            read.lock();
            try {
                if (indexSourcePages(source, pages, cancelled)) break;
            } finally {
                read.unlock();
            }
        }
        return new SourcePages(pages);
    }

    private static boolean indexSourcePages(DownloadInfo source, Map<String, List<SourcePage>> pages,
                                            BooleanSupplier cancelled) {
        long gid = source.gid;
        GalleryDownloadRangeStore.Entry range = GalleryDownloadRangeStore.peek(gid);
        if (GalleryDownloadRangeStore.isEditing(gid) || (range != null && range.pending())) return false;
        UniFile sourceDir = SpiderDen.getExistingGalleryDownloadDir(source);
        if (sourceDir == null || !sourceDir.isDirectory()) return false;
        SpiderInfo info = SpiderInfo.read(sourceDir.findFile(SpiderQueen.SPIDER_INFO_FILENAME));
        if (info == null || info.gid != gid || !TextUtils.equals(info.token, source.token)
                || info.pTokenMap == null || info.pages <= 0) return false;

        boolean complete = range == null && source.state == DownloadInfo.STATE_FINISH
                && source.legacy == 0 && info.pTokenMap.size() == info.pages;
        for (int i = 0; i < info.pTokenMap.size(); i++) {
            if (cancelled.getAsBoolean()) throw new CancellationException();
            int oldIndex = info.pTokenMap.keyAt(i);
            String pToken = info.pTokenMap.valueAt(i);
            if (oldIndex < 0 || oldIndex >= info.pages || !GalleryUpdateRecord.usableToken(pToken)
                    || (range != null && !range.range().contains(oldIndex))) {
                complete = false;
                continue;
            }
            UniFile image = SpiderDen.findImageFile(sourceDir, oldIndex);
            if (image == null || !image.exists() || image.length() <= 0L
                    || !SpiderDen.isReadableImage(image)) {
                complete = false;
                continue;
            }
            pages.computeIfAbsent(pToken, ignored -> new ArrayList<>()).add(new SourcePage(gid, oldIndex, image));
        }
        return complete;
    }

    /**
     * Transfers reading progress from the selected parent using pToken identity.
     *
     * <p>This method performs storage I/O and must run on a worker thread. Existing target
     * progress always wins. If the exact source page was removed, the nearest source page still
     * present in the target is used; the next page is preferred when both sides are equally
     * close.</p>
     */
    public static boolean migrateReadingProgress(@NonNull Context context,
                                                 @NonNull GalleryInfo targetInfo) {
        UpdatePlan plan = getPlan(targetInfo.gid);
        if (plan == null) {
            return false;
        }

        return migrateReadingProgress(context, plan.sourceGid, targetInfo);
    }

    /** Transfers reading progress without creating a persistent update plan. */
    public static boolean migrateReadingProgress(@NonNull Context context, long sourceGid,
                                                 @NonNull GalleryInfo targetInfo) {
        return readingProgressFailure(context, sourceGid, targetInfo) == null;
    }

    @Nullable
    static String readingProgressFailure(Context context, long sourceGid, GalleryInfo targetInfo) {

        SpiderInfo source = readDownloadedSpiderInfo(sourceGid);
        SpiderInfo target = readDownloadedSpiderInfo(targetInfo.gid);
        if (source == null || target == null || source.pTokenMap == null
                || target.pTokenMap == null) {
            Log.w(TAG, "Missing update metadata for reading progress: source=" + sourceGid
                    + " available=" + (source != null) + ", target=" + targetInfo.gid
                    + " available=" + (target != null));
            return metadataFailure(context, source == null || source.pTokenMap == null
                    ? sourceGid : targetInfo.gid, source == null || source.pTokenMap == null);
        }

        fillPreviewSource(context, targetInfo.gid, targetInfo.token, source);

        // Reading progress is also kept in the spider-info cache. Merge only startPage here:
        // page identities are obtained from the download and the checked preview above.
        GalleryDownloadRangeStore.Entry rangeEntry = GalleryDownloadRangeStore.peek(sourceGid);
        GalleryPageRange range = rangeEntry != null ? rangeEntry.range() : null;
        if (range != null) {
            source.startPage = range.contains(rangeEntry.readingPage())
                    ? rangeEntry.readingPage() : range.pages()[0];
        } else {
            source.startPage = Math.max(source.startPage, readCachedStartPage(context, sourceGid));
        }
        target.startPage = Math.max(target.startPage,
                readCachedStartPage(context, targetInfo.gid));

        // A non-zero target page means the user has already read the new gallery. Never replace
        // that newer, gallery-specific choice with progress inherited from its parent.
        if (target.startPage > 0 || (range == null && source.startPage <= 0)) {
            return null;
        }

        int mappedPage = findMappedStartPage(source, target, range);
        if (mappedPage < 0) {
            // The target's pToken table can still be incomplete after a failed download. Leave
            // the plan intact so a later continuation can retry the migration.
            // A fully replaced gallery has no surviving anchor. There is nothing to
            // migrate once both token tables are complete; partial tables must retry.
            boolean sourceComplete = GalleryUpdateRecord.hasTokens(source, range);
            return sourceComplete && GalleryUpdateRecord.hasAllTokens(target) ? null
                    : context.getString(R.string.gallery_update_error_tokens,
                            !sourceComplete ? sourceGid : targetInfo.gid);
        }

        // Re-read before writing to narrow the race with a reader opened while the background
        // update was finishing. Any progress made on the target since the first read wins.
        SpiderInfo latestTarget = readDownloadedSpiderInfo(targetInfo.gid);
        if (latestTarget == null || latestTarget.pTokenMap == null) {
            return metadataFailure(context, targetInfo.gid, false);
        }
        latestTarget.startPage = Math.max(latestTarget.startPage,
                readCachedStartPage(context, targetInfo.gid));
        if (latestTarget.startPage > 0) {
            return null;
        }

        latestTarget.startPage = mappedPage;
        latestTarget.writeNewSpiderInfoToLocal(new SpiderDen(targetInfo), context);
        // The legacy writer swallows I/O errors. Verify persistence before allowing
        // cleanup to destroy the only copy of the parent's reading position.
        SpiderInfo persisted = readDownloadedSpiderInfo(targetInfo.gid);
        if (persisted == null || persisted.startPage != mappedPage
                || persisted.pages != latestTarget.pages
                || persisted.pTokenMap == null
                || persisted.pTokenMap.size() != latestTarget.pTokenMap.size()
                || readCachedStartPage(context, targetInfo.gid) != mappedPage) {
            Log.w(TAG, "Reading progress checkpoint failed for " + targetInfo.gid
                    + ": expected=" + mappedPage + ", disk="
                    + (persisted == null ? -1 : persisted.startPage)
                    + ", cache=" + readCachedStartPage(context, targetInfo.gid));
            return context.getString(R.string.gallery_update_error_progress_save);
        }
        SpiderQueen.recordReadingProgress(targetInfo.gid, mappedPage);
        Log.i(TAG, "Migrated reading progress from " + sourceGid + " page "
                + source.startPage + " to " + targetInfo.gid + " page " + mappedPage);
        return null;
    }

    /** Worker-thread checkpoint: retries must not need an already removed source folder. */
    public static synchronized boolean markProgressMigrated(@NonNull UpdatePlan plan) {
        SharedPreferences prefs = preferences();
        if (prefs == null || getPlan(plan.targetGid) != plan) return false;
        try {
            String raw = prefs.getString(KEY_PREFIX + plan.targetGid, null);
            if (raw == null) return false;
            JSONObject json = new JSONObject(raw);
            json.put(JSON_PROGRESS_MIGRATED, true);
            if (!prefs.edit().putString(KEY_PREFIX + plan.targetGid, json.toString()).commit()) {
                return false;
            }
            plan.progressMigrated = true;
            return true;
        } catch (JSONException e) {
            Log.w(TAG, "Unable to checkpoint gallery reading progress", e);
            return false;
        }
    }

    /** Returns -1 until a source progress anchor can be matched to the target pToken table. */
    static int findMappedStartPage(@NonNull SpiderInfo source, @NonNull SpiderInfo target) {
        return findMappedStartPage(source, target, null);
    }

    private static int findMappedStartPage(SpiderInfo source, SpiderInfo target, GalleryPageRange range) {
        if (source.pages <= 0 || target.pages <= 0 || source.pTokenMap == null
                || target.pTokenMap == null || target.pTokenMap.size() == 0) {
            return -1;
        }

        HashMap<String, ArrayList<Integer>> targetIndexes = new HashMap<>();
        for (int i = 0; i < target.pTokenMap.size(); i++) {
            int index = target.pTokenMap.keyAt(i);
            String pToken = target.pTokenMap.valueAt(i);
            if (index < 0 || index >= target.pages || !isUsablePToken(pToken)) {
                continue;
            }
            ArrayList<Integer> indexes = targetIndexes.get(pToken);
            if (indexes == null) {
                indexes = new ArrayList<>(1);
                targetIndexes.put(pToken, indexes);
            }
            indexes.add(index);
        }
        if (targetIndexes.isEmpty()) {
            return -1;
        }

        int sourcePage = Math.max(0, Math.min(source.startPage, source.pages - 1));
        for (int distance = 0; distance < source.pages; distance++) {
            int forward = sourcePage + distance;
            int mapped = range == null || range.contains(forward)
                    ? findTargetIndex(source, target, targetIndexes, forward) : -1;
            if (mapped >= 0) {
                return mapped;
            }
            // Prefer the following surviving page for an exact tie. It is the least surprising
            // continuation when the page being read was deleted by the update.
            if (distance > 0 && (range == null || range.contains(sourcePage - distance))) {
                int backward = sourcePage - distance;
                mapped = findTargetIndex(source, target, targetIndexes, backward);
                if (mapped >= 0) {
                    return mapped;
                }
            }
            if (forward >= source.pages && sourcePage - distance < 0) {
                break;
            }
        }
        return -1;
    }

    private static int findTargetIndex(@NonNull SpiderInfo source, @NonNull SpiderInfo target,
                                       @NonNull Map<String, ArrayList<Integer>> targetIndexes,
                                       int sourceIndex) {
        if (sourceIndex < 0 || sourceIndex >= source.pages) {
            return -1;
        }
        String pToken = source.pTokenMap.get(sourceIndex);
        if (!isUsablePToken(pToken)) {
            return -1;
        }
        ArrayList<Integer> matches = targetIndexes.get(pToken);
        if (matches == null || matches.isEmpty()) {
            return -1;
        }

        int expected = source.pages > 1
                ? (int) Math.round((double) sourceIndex * (target.pages - 1)
                / (source.pages - 1)) : 0;
        int best = matches.get(0);
        int bestDistance = Math.abs(best - expected);
        for (int i = 1; i < matches.size(); i++) {
            int candidate = matches.get(i);
            int candidateDistance = Math.abs(candidate - expected);
            if (candidateDistance < bestDistance) {
                best = candidate;
                bestDistance = candidateDistance;
            }
        }
        return best;
    }

    private static boolean isUsablePToken(@Nullable String pToken) {
        return !TextUtils.isEmpty(pToken) && !FAILED_PTOKEN.equals(pToken);
    }

    @Nullable
    public static SpiderInfo readDownloadedSpiderInfo(long gid) {
        GalleryInfo placeholder = new GalleryInfo();
        placeholder.gid = gid;
        UniFile dir = SpiderDen.getExistingGalleryDownloadDir(placeholder);
        if (dir == null || !dir.isDirectory()) {
            return null;
        }
        SpiderInfo result = SpiderInfo.read(dir.findFile(SpiderQueen.SPIDER_INFO_FILENAME));
        return result != null && result.gid == gid ? result : null;
    }

    @Nullable
    private static SpiderInfo readDownloadedSpiderInfoHeader(long gid) {
        GalleryInfo placeholder = new GalleryInfo();
        placeholder.gid = gid;
        UniFile dir = SpiderDen.getExistingGalleryDownloadDir(placeholder);
        if (dir == null || !dir.isDirectory()) {
            return null;
        }
        SpiderInfo result = SpiderInfo.readHeader(
                dir.findFile(SpiderQueen.SPIDER_INFO_FILENAME));
        return result != null && result.gid == gid ? result : null;
    }

    private static int readCachedStartPage(@NonNull Context context, long gid) {
        SpiderInfo cached = readCachedSpiderInfo(context, gid);
        return cached != null ? cached.startPage : 0;
    }

    @Nullable
    private static SpiderInfo readCachedSpiderInfo(@NonNull Context context, long gid) {
        SimpleDiskCache cache = EhApplication.getSpiderInfoCache(context);
        InputStreamPipe pipe = cache.getInputStreamPipe(Long.toString(gid));
        if (pipe == null) {
            return null;
        }
        try {
            pipe.obtain();
            SpiderInfo cached = SpiderInfo.readHeader(pipe.open());
            return cached != null && cached.gid == gid ? cached : null;
        } catch (IOException e) {
            return null;
        } finally {
            pipe.close();
            pipe.release();
        }
    }

    public static boolean beginCleanup(long targetGid) {
        return getPlan(targetGid) != null && CLEANUP_IN_PROGRESS.add(targetGid);
    }

    /** Worker-thread failure publication. A replaced/cancelled plan must not overwrite its retry. */
    public static void reportFailure(Context context, UpdatePlan plan, String reason) {
        if (plan == null || getPlan(plan.targetGid) != plan) return;
        Object request = new Object();
        FAILURE_REQUESTS.put(plan.targetGid, request);
        publishPlannedFailure(context, plan, reason, System.currentTimeMillis(), request);
    }

    private static void publishPlannedFailure(Context context, UpdatePlan plan, String reason,
                                              long failedAt, Object request) {
        if (getPlan(plan.targetGid) != plan || FAILURE_REQUESTS.get(plan.targetGid) != request) return;
        GalleryUpdateRecord record = failureSnapshot(plan, reason, failedAt);
        synchronized (GalleryUpdateManager.class) {
            if (getPlan(plan.targetGid) != plan || FAILURE_REQUESTS.get(plan.targetGid) != request) return;
            saveFailure(context, record);
        }
        SimpleHandler.getInstance().post(() -> {
            if (getPlan(plan.targetGid) == plan && FAILURE_REQUESTS.get(plan.targetGid) == request)
                notifyUpdateStateChanged(plan.targetGid, UPDATE_STATE_FAILED);
        });
    }

    public static void reportFailureAsync(Context context, UpdatePlan plan, String reason) {
        if (plan == null || getPlan(plan.targetGid) != plan) return;
        Object request = new Object();
        long failedAt = System.currentTimeMillis();
        FAILURE_REQUESTS.put(plan.targetGid, request);
        IoThreadPoolExecutor.Companion.getInstance().execute(() ->
                publishPlannedFailure(context, plan, reason, failedAt, request));
    }

    /** Also record failures before a plan exists, or after an explicit cancellation. */
    public static void reportUnplannedFailure(Context context, long targetGid,
                                              @Nullable DownloadInfo source, String reason) {
        UpdatePlan snapshot = new UpdatePlan(targetGid, source != null ? source.gid : 0,
                source != null ? List.of(source.gid) : List.of(),
                source != null ? EhUtils.getSuitableTitle(source) : "");
        reportUnplannedFailure(context, snapshot, reason);
    }

    public static void reportUnplannedFailure(Context context, UpdatePlan snapshot, String reason) {
        long failedAt = System.currentTimeMillis();
        Object request = new Object();
        FAILURE_REQUESTS.put(snapshot.targetGid, request);
        IoThreadPoolExecutor.Companion.getInstance().execute(() -> {
            GalleryUpdateRecord record = failureSnapshot(snapshot, reason, failedAt);
            synchronized (GalleryUpdateManager.class) {
                if (getPlan(snapshot.targetGid) != null
                        || FAILURE_REQUESTS.get(snapshot.targetGid) != request) return;
                saveFailure(context, record);
            }
            SimpleHandler.getInstance().post(() -> {
                if (getPlan(snapshot.targetGid) == null
                        && FAILURE_REQUESTS.get(snapshot.targetGid) == request)
                    notifyUpdateStateChanged(snapshot.targetGid, UPDATE_STATE_FAILED);
            });
        });
    }

    private static GalleryUpdateRecord failureSnapshot(UpdatePlan plan, String reason, long failedAt) {
        ArrayList<Long> retained = new ArrayList<>();
        for (Long gid : plan.parentGids) {
            GalleryInfo placeholder = new GalleryInfo();
            placeholder.gid = gid;
            try {
                UniFile dir = SpiderDen.getExistingGalleryDownloadDir(placeholder);
                if (dir != null && dir.exists()) retained.add(gid);
            } catch (RuntimeException e) {
                // Storage access failed, so removal cannot be confirmed.
                retained.add(gid);
            }
        }
        String title = plan.sourceTitle;
        if (title.isEmpty() && plan.sourceGid > 0) {
            DownloadInfo source = EhApplication.getDownloadManager().getDownloadInfo(plan.sourceGid);
            if (source != null) title = EhUtils.getSuitableTitle(source);
        }
        DownloadInfo target = EhApplication.getDownloadManager().getDownloadInfo(plan.targetGid);
        // A failed attempt belongs to the confirmed update, so it shares that update's time.
        return GalleryUpdateRecord.failure(plan.targetGid, plan.sourceGid, plan.recordTime(failedAt), title, reason,
                retained.stream().mapToLong(Long::longValue).toArray()).withFirstGid(recordFirstGid(plan))
                .withTargetToken(target != null ? target.token : "");
    }

    private static long recordFirstGid(UpdatePlan plan) {
        DownloadManager manager = EhApplication.getDownloadManager();
        DownloadInfo target = manager.getDownloadInfo(plan.targetGid);
        DownloadInfo source = manager.getDownloadInfo(plan.sourceGid);
        if (target != null && target.firstGid != null && target.firstGid > 0) return target.firstGid;
        return source != null && source.firstGid != null && source.firstGid > 0 ? source.firstGid : 0;
    }

    private static void saveFailure(Context context, GalleryUpdateRecord record) {
        try {
            if (!GalleryUpdateRecordStore.get(context).saveFailure(record))
                Log.e(TAG, "Unable to persist update failure for " + record.targetGid);
        } catch (RuntimeException e) {
            Log.e(TAG, "Unable to persist update failure for " + record.targetGid, e);
        }
    }

    /** Explain disk metadata failures without substituting a potentially stale cache. */
    static String metadataFailure(Context context, long gid, boolean source) {
        GalleryInfo placeholder = new GalleryInfo();
        placeholder.gid = gid;
        UniFile dir = SpiderDen.getExistingGalleryDownloadDir(placeholder);
        String problem;
        if (dir == null || !dir.isDirectory()) {
            problem = context.getString(R.string.gallery_update_error_directory);
        } else {
            UniFile file = dir.findFile(SpiderQueen.SPIDER_INFO_FILENAME);
            problem = context.getString(file == null || !file.exists()
                    ? R.string.gallery_update_error_metadata_missing
                    : R.string.gallery_update_error_metadata_invalid);
        }
        return context.getString(source ? R.string.gallery_update_error_source_metadata
                : R.string.gallery_update_error_target_metadata, gid, problem);
    }

    @Nullable public static GalleryUpdateRecord getPlanPreview(Context context, UpdatePlan plan, String token) {
        GalleryUpdateRecordStore store = GalleryUpdateRecordStore.get(context);
        if (plan.confirmedPreview) {
            GalleryUpdateRecord confirmed = store.findConfirmed(plan.targetGid, plan.sourceGid);
            return confirmed != null && confirmed.targetToken.equals(token) ? confirmed : null;
        }
        DownloadInfo source = EhApplication.getDownloadManager(context).getDownloadInfo(plan.sourceGid);
        return source == null || source.token == null ? null
                : store.findPreview(plan.targetGid, token, plan.sourceGid, source.token);
    }

    private static void fillPreviewSource(Context context, long targetGid, String targetToken, SpiderInfo source) {
        if (source != null && source.token != null && source.pTokenMap != null && targetToken != null
                && !GalleryUpdateRecord.hasAllTokens(source)) {
            GalleryUpdateRecordStore store = GalleryUpdateRecordStore.get(context);
            if (!store.fillConfirmedSource(targetGid, targetToken, source))
                store.fillPreviewSource(targetGid, targetToken, source);
        }
    }

    /** Worker-thread checkpoint; source metadata must survive retries after partial cleanup. */
    public static boolean stageUpdateRecord(Context context, UpdatePlan plan) {
        if (getPlan(plan.targetGid) != plan) return false;
        SpiderInfo target = readDownloadedSpiderInfo(plan.targetGid);
        GalleryUpdateRecordStore store = GalleryUpdateRecordStore.get(context);
        if (plan.confirmedPreview) {
            GalleryUpdateRecord confirmed = store.findConfirmed(plan.targetGid, plan.sourceGid);
            return confirmed != null && getPlan(plan.targetGid) == plan && confirmed.matchesTarget(target);
        }
        SpiderInfo sourcePages = readDownloadedSpiderInfo(plan.sourceGid);
        if (target != null) fillPreviewSource(context, plan.targetGid, target.token, sourcePages);
        GalleryUpdateRecord snapshot = GalleryUpdateRecord.compare(plan.targetGid, plan.sourceGid,
                sourcePages, target).withFirstGid(recordFirstGid(plan));
        synchronized (GalleryUpdateManager.class) {
            if (getPlan(plan.targetGid) != plan) return false;
            // Older app versions did not save titles in plans. Snapshot one before cleanup
            // removes its download entry, including when progress was already migrated.
            if (plan.sourceTitle.isEmpty()) {
                DownloadInfo source = EhApplication.getDownloadManager().getDownloadInfo(plan.sourceGid);
                String title = source != null ? EhUtils.getSuitableTitle(source) : null;
                if (!TextUtils.isEmpty(title)) {
                    SharedPreferences prefs = preferences();
                    if (prefs == null) return false;
                    try {
                        JSONObject json = new JSONObject(prefs.getString(KEY_PREFIX + plan.targetGid, "{}"));
                        json.put("source_title", title);
                        if (!prefs.edit().putString(KEY_PREFIX + plan.targetGid, json.toString()).commit()) return false;
                        plan.sourceTitle = title;
                    } catch (JSONException e) { return false; }
                }
            }
            return store.stage(plan, () -> snapshot, plan.confirmedAt);
        }
    }

    public static synchronized boolean completeUpdateRecord(Context context, UpdatePlan plan) {
        return getPlan(plan.targetGid) == plan
                && GalleryUpdateRecordStore.get(context).complete(plan.targetGid, plan.sourceGid);
    }

    public static void finishCleanup(long targetGid, boolean success) {
        CLEANUP_IN_PROGRESS.remove(targetGid);
        if (success) {
            cancel(targetGid);
        }
    }

    public static synchronized void cancel(long targetGid) {
        SharedPreferences preferences = preferences();
        if (preferences != null) {
            preferences.edit().remove(KEY_PREFIX + targetGid).apply();
        }
        PLAN_CACHE.remove(targetGid);
        CLEANUP_IN_PROGRESS.remove(targetGid);
        EhApplication application = EhApplication.getInstance();
        if (application != null) {
            EhApplication.getExecutorService(application).execute(() -> {
                synchronized (GalleryUpdateManager.class) {
                    if (getPlan(targetGid) == null) {
                        GalleryUpdateRecordStore.get(application).discardPending(targetGid);
                    }
                }
            });
        }
    }
}
