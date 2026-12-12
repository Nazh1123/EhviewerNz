package com.hippo.ehviewer.ui.scene.gallery.list;

import android.app.Application;
import android.content.Context;
import android.os.Looper;

import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.EhDB;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.client.EhClient;
import com.hippo.ehviewer.client.GallerySeenState;
import com.hippo.ehviewer.client.SearchUpdateStore;
import com.hippo.ehviewer.client.EhRequest;
import com.hippo.ehviewer.client.EhUtils;
import com.hippo.ehviewer.client.SubscriptionSearchContext;
import com.hippo.ehviewer.client.SubscriptionGallerySnapshot;
import com.hippo.ehviewer.client.SubscriptionUpdateManager;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.client.data.ListUrlBuilder;
import com.hippo.ehviewer.client.parser.GalleryListParser;
import com.hippo.ehviewer.dao.QuickSearch;

import org.junit.Before;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowSystemClock;
import org.robolectric.util.ReflectionHelpers;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 28, shadows = {
        SubscriptionCheckReuseTest.AppShadow.class,
        SubscriptionCheckReuseTest.ClientShadow.class,
        SubscriptionCheckReuseTest.ContextShadow.class,
        SubscriptionCheckReuseTest.DbShadow.class})
public class SubscriptionCheckReuseTest {
    private static final List<EhRequest> requests = new ArrayList<>();
    private static final List<QuickSearch> bookmarks = new ArrayList<>();
    private static String contextKey;
    private static EhClient client;
    private static Executor historyExecutor;
    private SubscriptionUpdateManager manager;

    @Before public void setUp() throws Exception {
        flushResultWrites();
        requests.clear();
        bookmarks.clear();
        historyExecutor = Runnable::run;
        contextKey = "account-a";
        Context context = RuntimeEnvironment.getApplication();
        context.deleteFile("subscription-results-v1.json");
        SearchUpdateStore.deleteDatabase(context);
        ReflectionHelpers.setStaticField(Settings.class,"sEhConfig",new com.hippo.ehviewer.client.EhConfig());
        context.getSharedPreferences("reuse-test", Context.MODE_PRIVATE).edit().clear().commit();
        ReflectionHelpers.setStaticField(Settings.class, "sSettingsPre",
                context.getSharedPreferences("reuse-test", Context.MODE_PRIVATE));
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES_BOOKMARK, false);
        Settings.putBoolean("subscription_homepage_scan", false);
        client = Shadow.newInstanceOf(EhClient.class);
        manager = new SubscriptionUpdateManager(context);
    }

    @After public void flushResultWrites() throws Exception {
        ExecutorService io = ReflectionHelpers.getStaticField(
                Class.forName("com.hippo.ehviewer.client.SubscriptionResultStore"), "IO");
        io.submit(() -> {}).get();
    }

    @Test public void dividerSnapshotMatchesActualSidebarCheckAndSurvivesBadgeClearing() {
        enableBookmark();
        seedEh(page(100,null).galleryInfoList);
        try(SearchUpdateStore store=SearchUpdateStore.open()) {
            var builder=new ListUrlBuilder();builder.set(bookmarks.get(0));
            var pass=new SearchUpdateStore.Pass(store.read(contextKey,SearchUpdateStore.queryKey(builder)));
            pass.observe(page(100,null).galleryInfoList,page(100,null).galleryInfoList,page(100,null).rawTailPosted,false);
            store.commit(pass,false);
        }
        start(true);
        succeed(0, page(200, null));
        succeed(1, page(200, null));
        java.util.Set<Long> eh = manager.getUnreadGalleryGids(ListUrlBuilder.MODE_SUBSCRIPTION);
        java.util.Set<Long> bookmark = manager.getUnreadGalleryGids(ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION);
        java.util.Set<Long> global = manager.getUnreadGalleryGids(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        assertEquals(Collections.singleton(200L), eh);
        assertEquals(eh, bookmark);
        assertEquals(eh, global);
        assertEquals(eh.size(), manager.getSnapshot().ehCount);
        assertEquals(bookmark.size(), manager.getSnapshot().bookmarkCount);
        assertEquals(global.size(), manager.getSnapshot().globalCount);
        manager.onSubscriptionOpened(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        assertEquals(global,manager.getUnreadGalleryGids(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        seedEh(page(200,null).galleryInfoList);
        assertTrue(manager.getUnreadGalleryGids(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION).isEmpty());
        assertEquals(Collections.singleton(200L), global);
    }

    @Test public void subscriptionChecksDoNotClaimInteractiveBrowsingPriority() {
        assertFalse(new EhRequest().isBackground());
        assertTrue(manager.checkForUpdates(false));
        assertFalse(requests.isEmpty());
        for (EhRequest request : requests) assertTrue(request.isBackground());
    }

    @Test public void backgroundHistoryFinishesBeforePublishingCountsAndReleasesTheSources() throws Exception {
        seedEh(page(100, null).galleryInfoList);
        List<SubscriptionUpdateManager.CheckResult> delivered = new ArrayList<>();
        manager.setListener(listener(delivered));
        ArrayDeque<Runnable> history = new ArrayDeque<>();
        historyExecutor = history::addLast;

        start(false);
        assertTrue(requests.isEmpty());
        runHistoryTask(history);
        assertTrue(requests.isEmpty());
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, requests.size());

        succeed(0, page(200, null));
        assertTrue(manager.isChecking());
        assertEquals(0, manager.getSnapshot().ehCount);
        runHistoryTask(history);
        assertTrue(manager.isChecking());
        assertEquals(1, manager.getSnapshot().ehCount);
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(((List<?>) ReflectionHelpers.getField(manager, "mSources")).isEmpty());
        assertTrue(delivered.isEmpty());

        runHistoryTask(history);
        assertTrue(manager.isChecking());
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(manager.isChecking());
        assertEquals(1, delivered.size());
        assertEquals(1, delivered.get(0).snapshot.ehCount);
        assertEquals(1, delivered.get(0).newEhCount);
        assertTrue(history.isEmpty());
    }

    @Test public void cancellationDiscardsQueuedHistoryBeforeStartingAnotherCheck() throws Exception {
        seedEh(page(100, null).galleryInfoList);
        start(false);
        ArrayDeque<Runnable> history = new ArrayDeque<>();
        historyExecutor = history::addLast;
        List<SubscriptionUpdateManager.RecentCheckResult> delivered = new ArrayList<>();
        assertTrue(manager.awaitCurrentCheck(delivered::add));

        succeed(0, page(200, null));
        manager.cancelCheck();
        start(true);
        assertEquals(Collections.singletonList(null), delivered);
        runHistoryTask(history); // Cancelled page.
        runHistoryTask(history); // Refresh badges after cancelling.
        runHistoryTask(history); // Prepare the new round.
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(2, requests.size());
        assertTrue(manager.getUnreadGalleryGids(ListUrlBuilder.MODE_SUBSCRIPTION).isEmpty());

        succeed(1, page(300, null));
        runHistoryTask(history);
        shadowOf(Looper.getMainLooper()).idle();
        runHistoryTask(history);
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(manager.isChecking());
        assertEquals(Set.of(300L), manager.getCachedUnreadGalleryGids(ListUrlBuilder.MODE_SUBSCRIPTION));
        assertTrue(history.isEmpty());
    }

    private static void runHistoryTask(ArrayDeque<Runnable> history) throws Exception {
        FutureTask<Void> task = new FutureTask<>(history.removeFirst(), null);
        new Thread(task, "TestSearchHistory").start();
        task.get(5, TimeUnit.SECONDS);
    }

    @Test public void checkFinishedWithoutVisibleActivityIsDeliveredOnceOnReturn() {
        seedEh(page(100, null).galleryInfoList);
        List<SubscriptionUpdateManager.CheckResult> delivered = new ArrayList<>();
        SubscriptionUpdateManager.Listener listener = listener(delivered);
        manager.setListener(listener);
        start(false);
        manager.setListener(null);
        succeed(0, page(200, null));
        assertTrue(delivered.isEmpty());
        manager.setListener(listener);
        assertEquals(1, delivered.size());
        assertEquals(1, delivered.get(0).newEhCount);
        assertTrue(delivered.get(0).hasNewGalleries());
        manager.setListener(null);
        manager.setListener(listener);
        assertEquals(1, delivered.size());
    }

    @Test public void returningAfterReadingOrChangingAccountDoesNotReplayStaleCounts() {
        for (boolean changeAccount : new boolean[]{false, true}) {
            seedEh(page(100, null).galleryInfoList);
            start(true);
            succeed(requests.size() - 1, page(200, null));
            if (changeAccount) contextKey = "account-b";
            else seedEh(page(200,null).galleryInfoList);
            List<SubscriptionUpdateManager.CheckResult> delivered = new ArrayList<>();
            manager.setListener(listener(delivered));
            if (changeAccount) assertTrue(delivered.isEmpty());
            else {
                assertEquals(1, delivered.size());
                assertFalse(delivered.get(0).hasNewGalleries());
                assertEquals(0, delivered.get(0).snapshot.ehCount);
            }
            manager.setListener(null);
        }
    }

    private static SubscriptionUpdateManager.Listener listener(
            List<SubscriptionUpdateManager.CheckResult> delivered) {
        return new SubscriptionUpdateManager.Listener() {
            @Override public void onSubscriptionUpdateStateChanged() { }
            @Override public void onSubscriptionUpdateCheckFinished(
                    SubscriptionUpdateManager.CheckResult result) { delivered.add(result); }
        };
    }

    @Test public void manualAndAutomaticChecksAreReusableByGlobalEntryOnly() {
        for (boolean manual : new boolean[]{false, true}) {
            assertTrue(manager.checkForUpdates(manual));
            succeed(requests.size() - 1, page(200, null));
            assertFalse(manager.isChecking());
            manager.onSubscriptionOpened(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
            assertNull(manager.getRecentCheckResult(ListUrlBuilder.MODE_SUBSCRIPTION));
            SubscriptionUpdateManager.RecentCheckResult cached =
                    manager.getRecentCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
            assertNotNull(cached);
            assertEquals(200, cached.sources.get(0).galleryInfoList.get(0).gid);
            int before = requests.size();
            refresh(true, cached);
            refresh(true, manager.getRecentCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
            assertEquals(before, requests.size());
        }
    }

    @Test public void bookmarkAndGlobalEntriesShareManualResultsButExplicitRefreshRequestsAgain() {
        enableBookmark();
        start(true);
        succeed(0, page(200, null));
        succeed(1, page(199, null));
        refresh(false, manager.getRecentCheckResult(ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION));
        refresh(true, manager.getRecentCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        assertEquals(2, requests.size());
        refresh(true, null);
        assertEquals(4, requests.size());
    }

    @Test public void sidebarRefreshArgumentBypassesReusableResultsForBothSubscriptionModes() {
        enableBookmark();
        start(true);
        succeed(0, page(200, null));
        succeed(1, page(199, null));
        for (int mode : new int[]{ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION,
                ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION}) {
            for (boolean force : new boolean[]{false, true}) {
                GalleryListScene scene = new GalleryListScene();
                ReflectionHelpers.setField(scene, "mUrlBuilder", new ListUrlBuilder());
                ReflectionHelpers.setField(scene, "mSubscriptionUpdateManager", manager);
                android.os.Bundle args = new android.os.Bundle();
                args.putString(GalleryListScene.KEY_ACTION,
                        mode == ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION
                                ? GalleryListScene.ACTION_GLOBAL_SUBSCRIPTION
                                : GalleryListScene.ACTION_BOOKMARK_SUBSCRIPTION);
                args.putInt(GalleryListScene.KEY_SUBSCRIPTION_REUSE_POLICY, force
                        ? GalleryListScene.SUBSCRIPTION_FORCE_REFRESH
                        : GalleryListScene.SUBSCRIPTION_REUSE_AVAILABLE);
                ReflectionHelpers.callInstanceMethod(scene, "handleArgs",
                        ReflectionHelpers.ClassParameter.from(android.os.Bundle.class, args));
                ReflectionHelpers.callInstanceMethod(scene, "markSubscriptionOpened");
                SubscriptionUpdateManager.RecentCheckResult cached = savedEntryResult(scene);
                int before = requests.size();
                var coordinator = refresh(mode == ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION, cached);
                if (force) {
                    assertNull(cached);
                    assertTrue(requests.size() > before);
                    assertEquals(-1L, coordinator.getReusedResultCompletedTimeMillis());
                } else {
                    assertNotNull(cached);
                    assertEquals(before, requests.size());
                    assertEquals(reusedTime(cached, mode == ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION),
                            coordinator.getReusedResultCompletedTimeMillis());
                }
                coordinator.cancel();
            }
        }
    }

    @Test public void reuseIgnoresChangedBookmarksButExplicitRefreshStillRequests() {
        enableBookmark();
        start(true);
        succeed(0, page(200, null)); succeed(1, page(199, null));
        var cached = manager.getReusableCheckResult(ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION);
        bookmarks.get(0).keyword = "changed";
        var coordinator = refresh(false, cached);
        assertEquals(reusedTime(cached, false), coordinator.getReusedResultCompletedTimeMillis());
        assertEquals(2, requests.size());
        coordinator.refresh(2, bookmarks, false, null);
        assertEquals(-1L, coordinator.getReusedResultCompletedTimeMillis());
        assertEquals(3, requests.size());
        assertTrue(((String) requests.get(2).getArgs()[0]).contains("changed"));
        coordinator.cancel();
    }

    @Test public void recentOnlyEntryReusesAtSixtySecondsButOlderResultsRemainAvailableToOtherEntries() {
        enableBookmark();
        start(true);
        succeed(0, page(200, null));
        succeed(1, page(199, null));
        ShadowSystemClock.advanceBy(Duration.ofSeconds(60));
        for (int mode : new int[]{ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION,
                ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION}) {
            assertNotNull(resultForEntry(mode, GalleryListScene.SUBSCRIPTION_REUSE_RECENT));
        }
        ShadowSystemClock.advanceBy(Duration.ofMillis(1));
        for (int mode : new int[]{ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION,
                ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION}) {
            assertNull(resultForEntry(mode, GalleryListScene.SUBSCRIPTION_REUSE_RECENT));
            assertNotNull(resultForEntry(mode, GalleryListScene.SUBSCRIPTION_REUSE_AVAILABLE));
            assertNull(resultForEntry(mode, GalleryListScene.SUBSCRIPTION_FORCE_REFRESH));
        }
    }

    @Test public void successfulInteractiveRefreshReplacesTheResultsReusedOnTheNextVisit() {
        enableBookmark();
        GalleryListScene scene = new GalleryListScene();
        ReflectionHelpers.setField(scene, "mSubscriptionUpdateManager", manager);
        var coordinator = new BookmarkSubscriptionCoordinator(client, scene);
        coordinator.refresh(1, bookmarks, true, null);
        assertEquals(2, requests.size());
        succeed(0, page(200, null));
        assertNull(manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2));
        succeed(1, page(199, null));
        var cached = manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        assertNotNull(cached);
        assertEquals(2, cached.sources.size());
        long ehCompletedAt = reusedTime(cached, true);
        var reused = refresh(true, cached);
        assertEquals(ehCompletedAt, reused.getReusedResultCompletedTimeMillis());
        reused.cancel();
        reused = refresh(false, cached);
        assertEquals(cached.sources.get(1).completedTimeMillis, reused.getReusedResultCompletedTimeMillis());
        reused.cancel();
        assertEquals(2, requests.size());

        coordinator.refresh(2, bookmarks, true, null);
        assertEquals(4, requests.size());
        succeed(2, page(300, null));
        var updated = page(299, null);
        succeed(3, updated);
        updated.galleryInfoList.get(0).gid = 999; // Cache owns a separate copy of displayed objects.
        cached = manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        assertEquals(2, cached.sources.size());
        assertEquals(300, cached.sources.get(0).galleryInfoList.get(0).gid);
        assertEquals(299, cached.sources.get(1).galleryInfoList.get(0).gid);
        assertEquals(299, cached.displaySnapshot(ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION).galleries.get(0).gid);
        refresh(true, cached).cancel();
        assertEquals(4, requests.size());
        coordinator.cancel();
    }

    private long reusedTime(SubscriptionUpdateManager.RecentCheckResult result, boolean includeEh) {
        var snapshot = result.displaySnapshot(includeEh ? ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION
                : ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION);
        return snapshot != null ? snapshot.completedTimeMillis : result.sources.stream()
                .filter(source -> includeEh || !source.isEhSubscription())
                .mapToLong(source -> source.completedTimeMillis).min().orElse(-1L);
    }

    private SubscriptionUpdateManager.RecentCheckResult resultForEntry(int mode, int policy) {
        GalleryListScene scene = new GalleryListScene();
        ReflectionHelpers.setField(scene, "mUrlBuilder", new ListUrlBuilder());
        ReflectionHelpers.setField(scene, "mSubscriptionUpdateManager", manager);
        android.os.Bundle args = new android.os.Bundle();
        args.putString(GalleryListScene.KEY_ACTION,
                mode == ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION
                        ? GalleryListScene.ACTION_GLOBAL_SUBSCRIPTION
                        : GalleryListScene.ACTION_BOOKMARK_SUBSCRIPTION);
        args.putInt(GalleryListScene.KEY_SUBSCRIPTION_REUSE_POLICY, policy);
        ReflectionHelpers.callInstanceMethod(scene, "handleArgs",
                ReflectionHelpers.ClassParameter.from(android.os.Bundle.class, args));
        ReflectionHelpers.callInstanceMethod(scene, "markSubscriptionOpened");
        return savedEntryResult(scene);
    }

    private static SubscriptionUpdateManager.RecentCheckResult savedEntryResult(GalleryListScene scene) {
        CompletableFuture<SubscriptionUpdateManager.RecentCheckResult> pending =
                ReflectionHelpers.getField(scene, "mSavedSubscriptionResult");
        return pending == null ? null : pending.join();
    }

    @Test public void openingDuringEitherCheckWaitsWithoutCancellingOrAddingRequests() {
        enableBookmark();
        for (boolean manual : new boolean[]{false, true}) {
            int before = requests.size();
            start(manual);
            succeed(before, page(200, null));
            assertTrue(manager.isChecking());
            manager.onSubscriptionOpened(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
            assertFalse(requests.get(before + 1).isCancelled());
            List<SubscriptionUpdateManager.RecentCheckResult> delivered = new ArrayList<>();
            assertTrue(manager.awaitCurrentCheck(delivered::add));
            assertTrue(delivered.isEmpty());
            assertEquals(before + 2, requests.size());
            succeed(before + 1, page(199, null));
            shadowOf(Looper.getMainLooper()).idle();
            assertFalse(manager.isChecking());
            assertEquals(1, delivered.size());
            assertNotNull(delivered.get(0));
            refresh(true, delivered.get(0)).cancel();
            assertEquals(before + 2, requests.size());
        }
    }

    @Test public void failedCheckReleasesAllWaitersOnceWithoutStartingAnotherTask() {
        enableBookmark();
        start(false);
        List<SubscriptionUpdateManager.RecentCheckResult> delivered = new ArrayList<>();
        assertTrue(manager.awaitCurrentCheck(delivered::add));
        assertTrue(manager.awaitCurrentCheck(delivered::add));
        manager.onSubscriptionOpened(ListUrlBuilder.MODE_SUBSCRIPTION);
        assertTrue(manager.isChecking());
        for (EhRequest request : requests) assertFalse(request.isCancelled());
        requests.get(0).getCallback().onFailure(new IllegalArgumentException("failed EH"));
        requests.get(1).getCallback().onFailure(new IllegalArgumentException("failed bookmark"));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(2, delivered.size());
        assertNull(delivered.get(0));
        assertNull(delivered.get(1));
        assertEquals(2, requests.size());
        assertFalse(manager.awaitCurrentCheck(delivered::add));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(2, delivered.size());
    }

    @Test public void consumingAnExistingCheckDoesNotRequestSourcesThatWereNotInItsResults() {
        enableBookmark();
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES_BOOKMARK, false);
        start(false);
        List<SubscriptionUpdateManager.RecentCheckResult> delivered = new ArrayList<>();
        assertTrue(manager.awaitCurrentCheck(delivered::add));
        succeed(0, page(200, "https://e-hentai.org/watched?next=100"));
        if (manager.isChecking()) succeed(1, page(100, null));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, delivered.size());
        int before = requests.size();
        List<Long> shown = new ArrayList<>();
        var coordinator = new BookmarkSubscriptionCoordinator(client, new BookmarkSubscriptionCoordinator.Listener() {
            @Override public void onBookmarkSubscriptionBatch(int task, List<GalleryInfo> data,
                    boolean more, boolean refresh, boolean empty, boolean partial) {
                for (GalleryInfo gallery : data) shown.add(gallery.gid);
                assertTrue(partial);
            }
            @Override public void onBookmarkSubscriptionFailure(int task, Exception error) {
                throw new AssertionError(error);
            }
        });
        coordinator.refresh(1, bookmarks, true, delivered.get(0), 0, true);
        assertEquals(before, requests.size());
        assertEquals(List.of(200L), shown);
        coordinator.cancel();
    }

    @Test public void waitingForAnotherKindOfCheckDoesNotReturnTheSavedBookmarkSnapshot() {
        enableBookmark();
        start(true);
        succeed(0, page(200, null));
        succeed(1, page(199, null));
        int bookmarkMode = ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION;
        var previous = manager.getReusableCheckResult(bookmarkMode).displaySnapshot(bookmarkMode);

        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES_BOOKMARK, false);
        start(false);
        List<SubscriptionUpdateManager.RecentCheckResult> delivered = new ArrayList<>();
        assertTrue(manager.awaitCurrentCheck(delivered::add));
        succeed(2, page(300, null));
        shadowOf(Looper.getMainLooper()).idle();

        assertEquals(1, delivered.size());
        var result = delivered.get(0);
        assertTrue(result.hasCheckedResultForMode(ListUrlBuilder.MODE_SUBSCRIPTION));
        assertFalse(result.hasCheckedResultForMode(bookmarkMode));
        assertNull(result.displaySnapshot(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        assertSame(previous, manager.getReusableCheckResult(bookmarkMode).displaySnapshot(bookmarkMode));
    }

    @Test public void bothSubscriptionSourcesRestoreAcrossManagerRestartWithoutChangingTheTimer() {
        enableBookmark();
        start(true);
        succeed(0, page(200, null));
        succeed(1, page(199, null));
        long lastCheck = manager.getLastCheckTime();
        long deadline = manager.getNextAutomaticCheckTime();
        ShadowSystemClock.advanceBy(Duration.ofMinutes(90));
        manager = new SubscriptionUpdateManager(RuntimeEnvironment.getApplication());
        assertNotNull(manager.getReusableCheckResult(ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION));
        var restored = manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        assertNotNull(restored);
        assertEquals(2, restored.sources.size());
        manager.onSubscriptionOpened(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        refresh(true, restored).cancel();
        assertEquals(2, requests.size());
        assertEquals(lastCheck, manager.getLastCheckTime());
        assertEquals(deadline, manager.getNextAutomaticCheckTime());
    }

    @Test public void scanningAndBrowsingLaterPagesNeverReplaceThePersistedFirstPage() throws Exception {
        seedEh(page(100, null).galleryInfoList);
        start(true);
        var first = datedPage(200, "2026-09-21 00:00", "https://e-hentai.org/watched?next=90");
        first.rawResultCount = 25;
        first.rawTailPosted = "2026-09-19 00:00"; first.rawTailGid = 90;
        first.subscriptionRawGalleries = SubscriptionGallerySnapshot.copy(first.galleryInfoList);
        first.subscriptionDisplayGalleries = SubscriptionGallerySnapshot.copy(first.galleryInfoList);
        succeed(0, first);
        var closing = datedPage(80, "2026-09-18 00:00", "https://e-hentai.org/watched?next=80");
        closing.rawGalleries = new ArrayList<>(closing.galleryInfoList);
        closing.galleryInfoList.clear();
        succeed(1, closing);
        assertFalse(manager.isChecking());
        flushResultWrites();
        java.io.File file = new java.io.File(RuntimeEnvironment.getApplication().getFilesDir(),
                "subscription-results-v1.json");
        byte[] saved = java.nio.file.Files.readAllBytes(file.toPath());
        manager = new SubscriptionUpdateManager(RuntimeEnvironment.getApplication());
        var restored = manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        assertEquals(List.of(200L), restored.sources.get(0).galleryInfoList.stream().map(g -> g.gid).toList());
        assertEquals("https://e-hentai.org/watched?next=90", restored.sources.get(0).nextHref);
        GalleryListScene scene = new GalleryListScene();
        ReflectionHelpers.setField(scene, "mSubscriptionUpdateManager", manager);
        var coordinator = new BookmarkSubscriptionCoordinator(client, scene);
        coordinator.refresh(1, bookmarks, true, restored);
        int before = requests.size();
        coordinator.loadMore(2, 0);
        assertEquals("https://e-hentai.org/watched?next=90", requests.get(before).getArgs()[0]);
        succeed(before, page(70, null));
        flushResultWrites();
        assertArrayEquals(saved, java.nio.file.Files.readAllBytes(file.toPath()));
        coordinator.cancel();
    }

    @Test public void partiallySuccessfulFirstRoundDoesNotPublishAReusableSnapshot() {
        enableBookmark(); start(true);
        succeed(0, page(200, null));
        requests.get(1).getCallback().onFailure(new IllegalArgumentException("invalid query"));
        assertFalse(manager.isChecking());
        assertNull(manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        assertNull(manager.getReusableCheckResult(ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION));
        assertTrue(manager.getUnreadGalleryGids(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION).isEmpty());
    }

    @Test public void freshnessStillStartsAtTheOriginalRequestAndIsRechecked() {
        start(true);
        ShadowSystemClock.advanceBy(Duration.ofSeconds(59));
        succeed(0, page(200, null));
        var cached = manager.getRecentCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        refresh(true, cached).cancel();
        assertEquals(1, requests.size());
        ShadowSystemClock.advanceBy(Duration.ofMillis(1));
        assertNull(manager.getRecentCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        refresh(true, cached).cancel();
        assertEquals(2, requests.size());
        assertNotNull(manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
    }

    @Test public void completedSnapshotRemainsReusableAfterContextChanges() {
        start(true); succeed(0, page(200, null));
        var cached = manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        contextKey = "account-b";
        assertNotNull(manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        refresh(true, cached).cancel();
        assertEquals(1, requests.size());
    }

    @Test public void explicitReuseRetainsOlderCompatibleResultsAndTheirOriginalTime() {
        enableBookmark();
        start(true);
        succeed(0, page(200, null));
        succeed(1, page(199, null));
        long checkedAt = manager.getRecentCheckResult(
                ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION).completedTimeMillis;
        ShadowSystemClock.advanceBy(Duration.ofMinutes(90));
        assertNull(manager.getRecentCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        for (int mode : new int[]{ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION,
                ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION}) {
            var cached = manager.getReusableCheckResult(mode);
            assertNotNull(cached);
            assertEquals(checkedAt, cached.completedTimeMillis);
            int before = requests.size();
            var coordinator = refresh(mode == ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION, cached);
            assertEquals(before, requests.size());
            assertEquals(reusedTime(cached, mode == ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION),
                    coordinator.getReusedResultCompletedTimeMillis());
            coordinator.cancel();
        }
        contextKey = "account-b";
        assertNotNull(manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
    }

    @Test public void reusingBothAggregatedEntriesPreservesLastCheckAndAutomaticDeadline() {
        enableBookmark();
        start(true);
        succeed(0, page(200, null));
        succeed(1, page(199, null));
        long lastCheck = manager.getLastCheckTime();
        long deadline = manager.getNextAutomaticCheckTime();
        ShadowSystemClock.advanceBy(Duration.ofMinutes(5));
        for (int mode : new int[]{ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION,
                ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION}) {
            var cached = resultForEntry(mode, GalleryListScene.SUBSCRIPTION_REUSE_AVAILABLE);
            assertNotNull(cached);
            refresh(mode == ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION, cached).cancel();
            assertEquals(2, requests.size());
            assertEquals(lastCheck, manager.getLastCheckTime());
            assertEquals(deadline, manager.getNextAutomaticCheckTime());
        }
    }

    @Test public void displayingFrozenResultsDoesNotAdvanceTheAutomaticDeadline() {
        var cached = lightweightCheck();
        long lastCheck = manager.getLastCheckTime(), deadline = manager.getNextAutomaticCheckTime();
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2));
        var coordinator = refresh(true, manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        assertNotNull(coordinator.getRestoredSnapshot());
        assertEquals(2, requests.size());
        assertEquals(lastCheck, manager.getLastCheckTime());
        assertEquals(deadline, manager.getNextAutomaticCheckTime());
        coordinator.cancel();
    }

    @Test public void fetchingFreshAggregatedListsAdvancesTheTimerOnlyAfterSuccess() {
        enableBookmark();
        manager.resetCheckTimer();
        long previousCheck = manager.getLastCheckTime();
        long previousDeadline = manager.getNextAutomaticCheckTime();
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2));
        GalleryListScene scene = new GalleryListScene();
        ReflectionHelpers.setField(scene, "mSubscriptionUpdateManager", manager);
        manager.onSubscriptionOpened(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        var coordinator = new BookmarkSubscriptionCoordinator(client, scene);
        coordinator.refresh(1, bookmarks, true, null);
        assertEquals(previousCheck, manager.getLastCheckTime());
        assertEquals(previousDeadline, manager.getNextAutomaticCheckTime());
        succeed(0, page(200, null));
        succeed(1, page(199, null));
        assertTrue(manager.getLastCheckTime() > previousCheck);
        assertTrue(manager.getNextAutomaticCheckTime() > previousDeadline);
        assertEquals(manager.getLastCheckTime() + Settings.getAutoSubscriptionUpdateIntervalMillis(),
                manager.getNextAutomaticCheckTime());
        coordinator.cancel();
    }

    @Test public void bookmarkChecksUseOnlyExactClientRatingAndKeepItWhenReusingResults() {
        enableBookmark();
        bookmarks.get(0).minRatingHundredths = 480;
        start(true);
        for (EhRequest request : requests) assertFalse(((String) request.getArgs()[0]).contains("f_sr"));
        assertEquals(480, requests.get(1).getArgs()[4]);
        succeed(0, page(200, null));
        succeed(1, page(199, null));
        int before = requests.size();
        refresh(false, manager.getRecentCheckResult(ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION));
        assertEquals(before, requests.size());
    }

    @Test public void filteredGlobalFeedLoadsExactMetadataAndStripsRatingFromPagination() {
        enableBookmark();
        bookmarks.get(0).minRatingHundredths = 480;
        start(true);
        succeed(0, page(200, null));
        succeed(1, page(199, null));
        List<Boolean> more = new ArrayList<>();
        BookmarkSubscriptionCoordinator coordinator = new BookmarkSubscriptionCoordinator(client,
                new BookmarkSubscriptionCoordinator.Listener() {
                    @Override public void onBookmarkSubscriptionBatch(int taskId, List<GalleryInfo> data,
                            boolean hasMore, boolean refresh, boolean noSubscriptions, boolean partialFailure) {
                        assertTrue(data.isEmpty());
                        more.add(hasMore);
                    }
                    @Override public void onBookmarkSubscriptionFailure(int taskId, Exception error) {
                        throw new AssertionError(error);
                    }
                });
        coordinator.refresh(1, bookmarks, true,
                null, 490);
        // An explicit fresh request still applies the current exact rating and pagination rules.
        assertEquals(4, requests.size());
        assertEquals(490, requests.get(2).getArgs()[4]);
        assertEquals(490, requests.get(3).getArgs()[4]);
        for (int i = 2; i < 4; i++) {
            assertFalse(((String) requests.get(i).getArgs()[0]).contains("f_sr"));
            GalleryListParser.Result empty = page(180 - i, "https://e-hentai.org/?next=100&f_sr=on&f_srdd=5");
            empty.galleryInfoList.clear();
            empty.ratingFilteredAll = true;
            succeed(i, empty);
        }
        assertEquals(Collections.singletonList(true), more);
        assertEquals(4, requests.size()); // do not scan indefinitely when both extra pages were empty
        coordinator.loadMore(2, 0);
        assertEquals(5, requests.size());
        assertFalse(((String) requests.get(4).getArgs()[0]).contains("f_sr"));
        coordinator.cancel();
    }

    @Test public void legacyBookmarkSiteOptionBecomesEquivalentClientBoundary() {
        enableBookmark();
        bookmarks.get(0).advanceSearch = ListUrlBuilder.DEFAULT_ADVANCE;
        bookmarks.get(0).minRating = 4;
        start(true);
        assertFalse(((String) requests.get(1).getArgs()[0]).contains("f_sr"));
        assertEquals(375, requests.get(1).getArgs()[4]);
    }

    @Test public void nativeBookmarkRatingStillAppliesWhenPreciseControlIsDisabled() {
        Settings.putPersistentMinRatingHundredths(450);
        Settings.putBoolean(Settings.KEY_ENABLE_PRECISE_RATING_FILTER, false);
        enableBookmark();
        bookmarks.get(0).advanceSearch = ListUrlBuilder.DEFAULT_ADVANCE;
        bookmarks.get(0).minRating = 4;
        bookmarks.get(0).minRatingHundredths = 480;
        start(true);
        assertFalse(((String) requests.get(1).getArgs()[0]).contains("f_sr"));
        assertEquals(0, requests.get(0).getArgs()[4]);
        assertEquals(375, requests.get(1).getArgs()[4]);
    }

    @Test public void defaultRatingAppliesToChecksAndLowerBrowseOverrideRefetches() {
        Settings.putPersistentMinRatingHundredths(400);
        enableBookmark();
        start(true);
        assertEquals(2, requests.size());
        for (EhRequest request : requests) {
            assertFalse(((String) request.getArgs()[0]).contains("f_sr"));
            assertEquals(400, request.getArgs()[4]);
        }
        succeed(0, page(200, null));
        succeed(1, page(199, null));
        var cached = manager.getRecentCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        refresh(true, cached);
        assertEquals(2, requests.size());
        BookmarkSubscriptionCoordinator coordinator = new BookmarkSubscriptionCoordinator(client,
                new BookmarkSubscriptionCoordinator.Listener() {
                    @Override public void onBookmarkSubscriptionBatch(int taskId, List<GalleryInfo> data,
                            boolean hasMore, boolean refresh, boolean noSubscriptions, boolean partialFailure) { }
                    @Override public void onBookmarkSubscriptionFailure(int taskId, Exception error) {
                        throw new AssertionError(error);
                    }
                });
        coordinator.refresh(2, bookmarks, true, cached, 0);
        assertEquals(2, requests.size()); // Reuse deliberately ignores changed rating conditions.
        coordinator.refresh(3, bookmarks, true, null, 0);
        assertEquals(4, requests.size());
        for (int i = 2; i < 4; i++) assertEquals(0, requests.get(i).getArgs()[4]);
        assertEquals(400, Settings.getPersistentMinRatingHundredths());
        coordinator.cancel();
        assertNotNull(manager.getRecentCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        Settings.putPersistentMinRatingHundredths(350);
        assertNotNull(manager.getRecentCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        assertTrue(manager.getUnreadGalleryGids(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION).isEmpty());
        start(true);
        for (int i = 4; i < 6; i++) assertEquals(350, requests.get(i).getArgs()[4]);
    }

    private void seedEh(List<GalleryInfo> galleries) {
        try(SearchUpdateStore store=SearchUpdateStore.open()) {
            var pass=new SearchUpdateStore.Pass(store.read(contextKey,"eh-subscription"));
            pass.observe(galleries,galleries,galleries.isEmpty()?null:galleries.get(galleries.size()-1).posted,false);
            store.commit(pass,true);
        }
    }

    private void start(boolean manual) {
        assertTrue(manager.checkForUpdates(manual));
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void scannerDisablesAutomaticExtraPagesAndPassesItsPublicationCursor() {
        seedEh(page(100, null).galleryInfoList);
        start(true);
        Object[] args = requests.get(0).getArgs();
        assertEquals(false, args[5]);
        assertNull(args[7]); // No pre-filtering with a shared cursor before per-query attribution.
        assertEquals(true, args[8]);
    }

    @Test public void preparedCheckResultsOpenImmediatelyWithoutAnotherDisplayRequest() {
        enableBookmark();
        start(true);
        for (int i = 0; i < 2; i++) {
            var checked = page(200 - i, null);
            checked.subscriptionRawGalleries = SubscriptionGallerySnapshot.copy(checked.galleryInfoList);
            checked.subscriptionDisplayGalleries = SubscriptionGallerySnapshot.copy(checked.galleryInfoList);
            checked.galleryInfoList.clear(); // No new candidates still leaves a complete display page.
            succeed(i, checked);
        }
        var cached = manager.getRecentCheckResult(ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION);
        assertNotNull(cached);
        for (var source : cached.sources) assertFalse(source.requiresDisplayPreparation);
        refresh(false, cached);
        refresh(true, manager.getRecentCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        assertEquals(2, requests.size());
    }

    @Test public void filteredCacheShowsItsAvailablePrefixBeforeLoadingAnotherPage() {
        seedEh(page(100, null).galleryInfoList);
        start(true);
        var checked = datedPage(200, "2026-09-21 00:00", "https://e-hentai.org/watched?next=90");
        checked.rawResultCount = 25;
        checked.rawTailPosted = "2026-09-19 00:00";
        checked.rawTailGid = 90;
        checked.subscriptionRawGalleries = SubscriptionGallerySnapshot.copy(checked.galleryInfoList);
        checked.subscriptionDisplayGalleries = SubscriptionGallerySnapshot.copy(checked.galleryInfoList);
        succeed(0, checked);
        assertTrue(manager.isChecking());
        GalleryListParser.Result closing=datedPage(80,"2026-09-18 00:00","https://e-hentai.org/watched?next=80");
        closing.rawGalleries=new ArrayList<>(closing.galleryInfoList);
        closing.galleryInfoList.clear();
        succeed(1,closing);
        assertFalse(manager.isChecking());
        List<Long> displayed = new ArrayList<>();
        var coordinator = new BookmarkSubscriptionCoordinator(client,
                new BookmarkSubscriptionCoordinator.Listener() {
                    @Override public void onBookmarkSubscriptionBatch(int taskId, List<GalleryInfo> data,
                            boolean hasMore, boolean refresh, boolean noSubscriptions, boolean partialFailure) {
                        assertTrue(hasMore);
                        for (var gallery : data) displayed.add(gallery.gid);
                    }
                    @Override public void onBookmarkSubscriptionFailure(int taskId, Exception error) {
                        throw new AssertionError(error);
                    }
                });
        coordinator.refresh(1, bookmarks, true,
                manager.getRecentCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        assertEquals(Collections.singletonList(200L), displayed);
        assertEquals(2, requests.size());
        coordinator.loadMore(2, 0);
        assertEquals(3, requests.size());
        assertEquals("https://e-hentai.org/watched?next=90", requests.get(2).getArgs()[0]);
        coordinator.cancel();
    }

    private SubscriptionUpdateManager.RecentCheckResult lightweightCheck() {
        seedEh(page(100, null).galleryInfoList);
        start(true);
        var checked = datedPage(200, "2026-09-21 00:00", "https://e-hentai.org/watched?next=90");
        checked.galleryInfoList.addAll(datedPage(90, "2026-09-19 00:00", null).galleryInfoList);
        checked.subscriptionRawGalleries = SubscriptionGallerySnapshot.copy(checked.galleryInfoList);
        checked.rawSeenState = GallerySeenState.empty().observe(checked.subscriptionRawGalleries);
        checked.rawResultCount = 2;
        checked.rawTailPosted = "2026-09-19 00:00";
        checked.rawTailGid = 90;
        checked.subscriptionDisplayGalleries = SubscriptionGallerySnapshot.copy(checked.galleryInfoList);
        succeed(0, checked);
        assertTrue(manager.isChecking());
        GalleryListParser.Result closing=datedPage(80,"2026-09-18 00:00","https://e-hentai.org/watched?next=80");
        closing.rawGalleries=new ArrayList<>(closing.galleryInfoList);
        closing.galleryInfoList.clear();
        succeed(1,closing);
        assertFalse(manager.isChecking());
        return manager.getRecentCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
    }

    @Test public void snapshotDisplaysWithoutPreparationAndRetainsPagination() {
        var cached = lightweightCheck();
        assertFalse(cached.sources.get(0).requiresDisplayPreparation);
        List<List<Long>> shown = new ArrayList<>();
        var coordinator = recordingCoordinator(shown);
        coordinator.refresh(1, bookmarks, true, cached, 0);
        assertEquals(List.of(List.of(200L, 90L)), shown);
        assertEquals(2, requests.size());
        assertTrue(((List<?>) ReflectionHelpers.getField(coordinator, "mSources")).isEmpty());
        coordinator.loadMore(2, 0);
        assertEquals(3, requests.size());
        assertEquals(EhClient.METHOD_GET_GALLERY_LIST, requests.get(2).getMethod());
        assertEquals("https://e-hentai.org/watched?next=90", requests.get(2).getArgs()[0]);
        succeed(2, page(70, null));
        assertEquals(List.of(List.of(200L, 90L), List.of(70L)), shown);
        assertEquals(List.of(200L, 90L), cached.displaySnapshot(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION)
                .chronologicalGalleries.stream().map(g -> g.gid).toList());
        coordinator.cancel();
    }

    @Test public void cancelledPaginationDoesNotChangeTheFrozenFirstBatch() {
        var cached = lightweightCheck();
        var coordinator = refresh(true, cached);
        coordinator.loadMore(2, 0);
        requests.get(2).getCallback().onFailure(new java.io.IOException("offline"));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertEquals(4, requests.size());
        coordinator.cancel();
        assertTrue(requests.get(3).isCancelled());
        succeed(3, page(999, null));
        List<List<Long>> shown = new ArrayList<>();
        coordinator = recordingCoordinator(shown);
        coordinator.refresh(3, List.of(), true, manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        assertEquals(List.of(List.of(200L, 90L)), shown);
        assertEquals(4, requests.size());
        coordinator.cancel();
    }

    @Test public void scannerUsesPublicationTimeAndScansAcrossSameMinuteAndLowGidTail() {
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES_EH, true);
        seedEh(page(100, null).galleryInfoList);
        start(true);
        GalleryListParser.Result first = page(110, "https://e-hentai.org/watched?next=90");
        first.galleryInfoList.get(0).posted = "2026-09-20 00:01";
        first.galleryInfoList.addAll(page(90, null).galleryInfoList);
        first.rawResultCount = 2;
        first.rawTailGid = 90;
        succeed(0, first);
        assertTrue(manager.isChecking());
        assertEquals(2, requests.size());
        GalleryListParser.Result second = page(105, null);
        succeed(1, second);
        assertFalse(manager.isChecking());
        assertEquals(new java.util.HashSet<>(java.util.Arrays.asList(110L, 90L, 105L)),
                manager.getUnreadGalleryGids(ListUrlBuilder.MODE_SUBSCRIPTION));
    }

    @Test public void changedFiltersKeepUnreadAndOnlyLaterArrivalsCountAsNew() {
        contextKey = "account-a|filters-1";
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES_EH, true);
        seedEh(datedPage(100, "2026-09-20 00:00", null).galleryInfoList);
        start(true);
        GalleryListParser.Result first = datedPage(110, "2026-09-20 00:10", null);
        first.galleryInfoList.addAll(datedPage(100, "2026-09-20 00:00", null).galleryInfoList);
        first.rawResultCount = 2; first.rawTailPosted = "2026-09-20 00:00"; first.rawTailGid = 100;
        succeed(0, first);
        assertFalse(manager.isChecking());
        assertEquals(java.util.Set.of(110L), manager.getUnreadGalleryGids(ListUrlBuilder.MODE_SUBSCRIPTION));

        contextKey = "account-a|filters-2"; // A filter was added or removed.
        assertEquals(java.util.Set.of(110L), manager.getUnreadGalleryGids(ListUrlBuilder.MODE_SUBSCRIPTION));
        start(true);
        // 105 was published before the last check but only passes the new filters; 120 really arrived later.
        GalleryListParser.Result second = datedPage(120, "2026-09-20 00:20", null);
        second.galleryInfoList.addAll(datedPage(110, "2026-09-20 00:10", null).galleryInfoList);
        second.galleryInfoList.addAll(datedPage(105, "2026-09-20 00:05", null).galleryInfoList);
        second.galleryInfoList.addAll(datedPage(100, "2026-09-20 00:00", null).galleryInfoList);
        second.rawResultCount = 4; second.rawTailPosted = "2026-09-20 00:00"; second.rawTailGid = 100;
        succeed(requests.size() - 1, second);
        assertFalse(manager.isChecking());
        assertEquals(java.util.Set.of(110L, 120L), manager.getUnreadGalleryGids(ListUrlBuilder.MODE_SUBSCRIPTION));
    }

    @Test public void failedSourceDoesNotSeedPublicationProgress() {
        start(true);
        requests.get(0).getCallback().onFailure(new IllegalArgumentException("invalid query"));
        assertEquals("", Settings.getString("subscription_source_progress_v2", ""));
        assertTrue(manager.getUnreadGalleryGids(ListUrlBuilder.MODE_SUBSCRIPTION).isEmpty());
    }

    @Test public void scannerIncludesOldestRetainedMinuteAndStopsStrictlyBeforeIt() {
        List<GalleryInfo> seed = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            seed.add(datedPage(100 - i, String.format(java.util.Locale.US,
                    "2026-09-20 00:%02d", 10 - i), null).galleryInfoList.get(0));
        }
        seedEh(seed);
        start(true);
        GalleryListParser.Result first = datedPage(110, "2026-09-20 00:11", "https://e-hentai.org/watched?next=90");
        first.galleryInfoList.addAll(datedPage(90, "2026-09-20 00:05", null).galleryInfoList);
        first.rawResultCount = 2;
        first.rawTailPosted = "2026-09-20 00:05";
        succeed(0, first);
        assertEquals(2, requests.size());
        assertTrue(manager.isChecking());
        succeed(1, datedPage(80, "2026-09-20 00:04", "https://e-hentai.org/watched?next=80"));
        assertFalse(manager.isChecking());
        assertEquals(2, requests.size());
        assertEquals(new java.util.HashSet<>(java.util.Arrays.asList(110L, 90L)),
                manager.getUnreadGalleryGids(ListUrlBuilder.MODE_SUBSCRIPTION));
    }

    @Test public void legacyCheckedGidDoesNotSuppressTheFirstPublicationSeed() {
        Settings.putLong("subscription_updates_last_checked_eh_gid", 9999999);
        Settings.putBoolean("subscription_updates_eh_baseline_initialized", true);
        start(true);
        succeed(0, page(100, null));
        assertTrue(manager.getUnreadGalleryGids(ListUrlBuilder.MODE_SUBSCRIPTION).isEmpty());
        try(SearchUpdateStore store=SearchUpdateStore.open()) {
            assertTrue(store.read(contextKey,"eh-subscription").initialized);
        }
        assertEquals(9999999, Settings.getLong("subscription_updates_last_checked_eh_gid", 0));
    }

    @Test public void firstOpeningCanCompareArrivalsAfterTheInitialBackgroundCheck() {
        start(true);
        succeed(0, page(100, null));
        try(SearchUpdateStore store=SearchUpdateStore.open()) {
            assertEquals(0,store.read(contextKey,"eh-subscription").viewed);
        }
        assertTrue(SubscriptionUpdateManager.getEhDisplayBaseline().initialized());
        assertTrue(SubscriptionUpdateManager.getEhDisplayBaseline().isNew(page(200, null).galleryInfoList.get(0)));
    }

    private void enableNineUploaderBookmarks() {
        enableBookmark();
        bookmarks.get(0).keyword = "uploader:tester";
        for (int i = 1; i < 9; i++) {
            enableBookmark();
            bookmarks.get(i).keyword = "uploader:tester";
        }
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES_EH, false);
        // A preference left behind by the removed homepage scan must not change the check.
        Settings.putBoolean("subscription_homepage_scan", true);
        manager.resetCheckTimer();
    }

    @Test public void legacyHomepagePreferenceUsesOrdinarySearchForManualAndAutomaticChecks() {
        enableNineUploaderBookmarks();
        for (boolean manual : new boolean[]{true, false}) {
            int before = requests.size();
            start(manual);
            // The nine identical subscriptions still merge into one ordinary search.
            assertEquals(before + 1, requests.size());
            assertEquals(EhClient.METHOD_GET_GALLERY_LIST, requests.get(before).getMethod());
            assertEquals(ListUrlBuilder.MODE_NORMAL, requests.get(before).getArgs()[1]);
            succeed(before, page(manual ? 100 : 200, null));
            assertFalse(manager.isChecking());
            assertNotNull(manager.getRecentCheckResult(ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION));
        }
    }

    private static GalleryListParser.Result datedPage(long gid, String posted, String next) {
        GalleryListParser.Result result = page(gid, next);
        result.galleryInfoList.get(0).posted = posted;
        result.rawTailPosted = posted;
        return result;
    }

    private void enableBookmark() {
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES_BOOKMARK, true);
        QuickSearch bookmark = new QuickSearch();
        bookmark.subscribed = true;
        bookmark.mode = ListUrlBuilder.MODE_NORMAL;
        bookmark.category = EhUtils.NONE;
        bookmark.advanceSearch = bookmark.minRating = bookmark.pageFrom = bookmark.pageTo = -1;
        bookmark.keyword = "test";
        bookmarks.add(bookmark);
    }

    private static GalleryListParser.Result page(long gid, String nextHref) {
        GalleryListParser.Result result = new GalleryListParser.Result();
        GalleryInfo gallery = new GalleryInfo();
        gallery.gid = gid;
        gallery.title = "gallery";
        gallery.posted = "2026-09-20 00:00";
        result.galleryInfoList.add(gallery);
        result.rawResultCount = 1;
        result.rawHeadGid = result.rawTailGid = gid;
        result.rawTailPosted = gallery.posted;
        result.nextHref = nextHref;
        return result;
    }

    @SuppressWarnings("unchecked")
    private static void succeed(int index, GalleryListParser.Result page) {
        EhRequest request = requests.get(index);
        requests.get(index).getCallback().onSuccess(page);
    }

    private BookmarkSubscriptionCoordinator refresh(boolean includeEh, SubscriptionUpdateManager.RecentCheckResult cached) {
        var coordinator = new BookmarkSubscriptionCoordinator(client, new BookmarkSubscriptionCoordinator.Listener() {
            @Override public void onBookmarkSubscriptionBatch(int taskId, List<GalleryInfo> data,
                    boolean hasMore, boolean refresh, boolean noSubscriptions, boolean partialFailure) {
                assertFalse(partialFailure);
            }
            @Override public void onBookmarkSubscriptionFailure(int taskId, Exception error) {
                throw new AssertionError(error);
            }
        });
        coordinator.refresh(1, bookmarks, includeEh, cached);
        return coordinator;
    }

    @Test public void failedOrCancelledRoundKeepsTheLastWhollySuccessfulSnapshot() {
        enableBookmark(); start(true);
        succeed(0, page(200, null)); succeed(1, page(199, null));
        var previous = manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION)
                .displaySnapshot(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        List<SubscriptionUpdateManager.RecentCheckResult> delivered = new ArrayList<>();
        start(true);
        assertTrue(manager.awaitCurrentCheck(delivered::add));
        succeed(2, page(300, null));
        requests.get(3).getCallback().onFailure(new IllegalArgumentException("bad query"));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, delivered.size());
        assertNull(delivered.get(0));
        assertSame(previous, manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION)
                .displaySnapshot(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        start(true);
        assertTrue(manager.awaitCurrentCheck(delivered::add));
        succeed(4, page(400, null));
        manager.cancelCheck();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(2, delivered.size());
        assertNull(delivered.get(1));
        assertSame(previous, manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION)
                .displaySnapshot(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        succeed(5, page(399, null)); // A late response cannot publish a cancelled round.
        assertSame(previous, manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION)
                .displaySnapshot(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));

        start(true);
        assertTrue(manager.awaitCurrentCheck(delivered::add));
        succeed(6, page(500, null));
        succeed(7, page(499, null));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(3, delivered.size());
        var replacement = delivered.get(2).displaySnapshot(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        assertEquals(500L, replacement.galleries.get(0).gid);
        assertSame(replacement, manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION)
                .displaySnapshot(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
    }

    @Test public void restoredSnapshotContinuesFromUnconsumedBuffersWithoutDuplicatesOrRewriting() throws Exception {
        enableBookmark(); start(true);
        succeed(0, listPage("https://e-hentai.org/watched?next=80", 100L, 90L, 80L));
        succeed(1, listPage("https://e-hentai.org/?next=79", 99L, 89L, 79L));
        succeed(2, listPage(null, 70L)); succeed(3, listPage(null, 69L));
        assertFalse(manager.isChecking()); flushResultWrites();
        var file = new java.io.File(RuntimeEnvironment.getApplication().getFilesDir(), "subscription-results-v1.json");
        byte[] saved = java.nio.file.Files.readAllBytes(file.toPath());
        manager = new SubscriptionUpdateManager(RuntimeEnvironment.getApplication());
        var cached = manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        List<List<Long>> shown = new ArrayList<>(); var coordinator = recordingCoordinator(shown);
        coordinator.refresh(1, List.of(), true, cached);
        assertEquals(List.of(List.of(100L, 99L, 90L)), shown);
        assertEquals(4, requests.size());
        coordinator.loadMore(2, 0);
        assertEquals("https://e-hentai.org/watched?next=80", requests.get(4).getArgs()[0]);
        succeed(4, listPage(null, 70L));
        assertEquals(List.of(89L, 80L, 79L), shown.get(1));
        coordinator.loadMore(3, 0);
        assertEquals("https://e-hentai.org/?next=79", requests.get(5).getArgs()[0]);
        succeed(5, listPage(null, 69L));
        assertEquals(List.of(70L, 69L), shown.get(2));
        flushResultWrites(); assertArrayEquals(saved, java.nio.file.Files.readAllBytes(file.toPath()));
        coordinator.cancel();
        shown.clear(); coordinator = recordingCoordinator(shown);
        coordinator.refresh(4, List.of(), true, manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        assertEquals(List.of(List.of(100L, 99L, 90L)), shown);
        assertEquals(6, requests.size()); coordinator.cancel();
    }

    @Test public void savedDividerSurvivesAcknowledgementRestartAndChangedConditions() throws Exception {
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        seedEh(page(100, null).galleryInfoList); start(true);
        var result = datedPage(200, "2026-09-21 00:00", null);
        result.galleryInfoList.addAll(page(100, null).galleryInfoList);
        result.rawResultCount = 2; result.rawTailPosted = "2026-09-20 00:00"; result.rawTailGid = 100;
        succeed(0, result);
        var snapshot = manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION)
                .displaySnapshot(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        assertEquals(1, snapshot.unreadCount); assertEquals(java.util.Set.of(200L), snapshot.unreadGids());
        flushResultWrites();
        assertEquals(java.util.Set.of(200L), manager.getUnreadGalleryGids(ListUrlBuilder.MODE_SUBSCRIPTION));
        manager.acknowledgeSnapshot(snapshot);
        assertTrue(manager.getUnreadGalleryGids(ListUrlBuilder.MODE_SUBSCRIPTION).isEmpty());
        manager = new SubscriptionUpdateManager(RuntimeEnvironment.getApplication());
        contextKey = "different-account";
        Settings.putPersistentMinRatingHundredths(490);
        var cached = manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        List<List<Long>> shown = new ArrayList<>(); var coordinator = recordingCoordinator(shown);
        coordinator.refresh(1, List.of(), true, cached, 490);
        assertEquals(List.of(List.of(200L, 100L)), shown);
        assertEquals(1, coordinator.getRestoredSnapshot().unreadCount);
        assertTrue(coordinator.isNewGallery(result.galleryInfoList.get(0)));
        assertFalse(coordinator.isNewGallery(result.galleryInfoList.get(1)));
        assertEquals(1, requests.size()); coordinator.cancel();
    }

    @Test public void restoredBookmarkBufferKeepsCapturedUnreadBeyondFirstBatch() throws Exception {
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES_EH, false);
        enableBookmark();
        enableBookmark();
        bookmarks.get(1).keyword = "second";
        start(true);
        succeed(0, page(100, null));
        succeed(1, page(100, null));
        start(true);
        succeed(2, page(200, null));
        succeed(3, page(150, null));
        int mode = ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION;
        assertEquals(Set.of(200L, 150L), manager.getUnreadGalleryGids(mode));
        flushResultWrites();
        manager = new SubscriptionUpdateManager(RuntimeEnvironment.getApplication());
        var saved = manager.getReusableCheckResult(mode);
        var snapshot = saved.displaySnapshot(mode);
        assertEquals(Set.of(200L), snapshot.unreadGids());
        var shown = new ArrayList<List<Long>>();
        var coordinator = recordingCoordinator(shown);
        coordinator.refresh(1, List.of(), false, saved);
        manager.acknowledgeSnapshot(snapshot);
        assertTrue(manager.getUnreadGalleryGids(mode).isEmpty());
        coordinator.loadMore(2, 0);
        assertEquals(List.of(List.of(200L), List.of(150L)), shown);
        assertTrue(coordinator.isNewGallery(page(150, null).galleryInfoList.get(0)));
        assertEquals(Set.of(200L), snapshot.unreadGids());
        assertEquals(4, requests.size());
        coordinator.cancel();
    }

    @Test public void reopeningAndPagingAnOlderSnapshotPreserveLaterUnreadResults() throws Exception {
        enableBookmark();
        seedEh(page(100, null).galleryInfoList);
        start(true);
        String next = "https://e-hentai.org/watched?next=200";
        succeed(0, datedPage(200, "2026-09-21 00:00", next));
        succeed(1, page(190, null));
        var older = datedPage(150, "2026-09-20 00:01", null);
        succeed(2, older);
        int mode = ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION;
        var first = manager.getReusableCheckResult(mode).displaySnapshot(mode);
        assertEquals(Set.of(200L), first.unreadGids());
        assertEquals(Set.of(150L, 200L), manager.getUnreadGalleryGids(mode));

        start(true);
        var newer = datedPage(300, "2026-09-22 00:00", null);
        newer.galleryInfoList.addAll(first.galleries);
        newer.galleryInfoList.addAll(older.galleryInfoList);
        newer.rawResultCount = 3;
        newer.rawTailPosted = older.rawTailPosted;
        newer.rawTailGid = older.rawTailGid;
        succeed(3, newer);
        requests.get(4).getCallback().onFailure(new IllegalArgumentException("bad query"));
        assertFalse(manager.isChecking());
        assertEquals(Set.of(150L, 200L, 300L), manager.getUnreadGalleryGids(mode));

        flushResultWrites();
        manager = new SubscriptionUpdateManager(RuntimeEnvironment.getApplication());
        var saved = manager.getReusableCheckResult(mode);
        var snapshot = saved.displaySnapshot(mode);
        assertEquals(Set.of(200L), snapshot.unreadGids());
        manager.acknowledgeSnapshot(snapshot);
        assertEquals(Set.of(300L), manager.getUnreadGalleryGids(mode));

        var coordinator = refresh(true, saved);
        coordinator.loadMore(2, 0);
        assertEquals(next, requests.get(5).getArgs()[0]);
        succeed(5, older);
        assertEquals(Set.of(300L), manager.getUnreadGalleryGids(mode));
        try (SearchUpdateStore store = SearchUpdateStore.open()) {
            assertEquals(GallerySeenState.postedMinute("2026-09-22 00:00"),
                    store.read(contextKey, "eh-subscription").head);
        }
        coordinator.cancel();
    }

    @Test public void exhaustedAutomaticRetriesKeepTheFailedPageAvailableForManualRetry() {
        var errors = new ArrayList<Exception>();
        var batches = new ArrayList<List<Long>>();
        var coordinator = new BookmarkSubscriptionCoordinator(client, new BookmarkSubscriptionCoordinator.Listener() {
            @Override public void onBookmarkSubscriptionBatch(int task, List<GalleryInfo> data,
                    boolean more, boolean refresh, boolean empty, boolean partial) {
                assertFalse(partial);
                batches.add(data.stream().map(g -> g.gid).toList());
            }
            @Override public void onBookmarkSubscriptionFailure(int task, Exception error) { errors.add(error); }
        });
        coordinator.refresh(1, List.of(), true, null, 0);
        var first = page(200, null);
        first.pages = 3;
        succeed(0, first);
        coordinator.loadMore(2, 0);
        String failedUrl = (String) requests.get(1).getArgs()[0];
        for (int i = 1; i <= 3; i++) {
            assertEquals(failedUrl, requests.get(i).getArgs()[0]);
            requests.get(i).getCallback().onFailure(new java.io.IOException("offline"));
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6));
        }
        assertEquals(1, errors.size());
        assertEquals(4, requests.size());
        coordinator.loadMore(3, 0);
        assertEquals(failedUrl, requests.get(4).getArgs()[0]);
        var recovered = page(150, null);
        recovered.pages = 3;
        succeed(4, recovered);
        coordinator.loadMore(4, 0);
        assertNotEquals(failedUrl, requests.get(5).getArgs()[0]);
        succeed(5, page(100, null));
        assertEquals(List.of(List.of(200L), List.of(150L), List.of(100L)), batches);
        coordinator.cancel();
    }

    @Test public void failedInteractiveRefreshDoesNotReplaceTheFrozenSnapshot() {
        enableBookmark(); start(true);
        succeed(0, page(200, null)); succeed(1, page(199, null));
        var previous = manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION)
                .displaySnapshot(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        GalleryListScene scene = new GalleryListScene();
        ReflectionHelpers.setField(scene, "mSubscriptionUpdateManager", manager);
        var coordinator = new BookmarkSubscriptionCoordinator(client, scene);
        coordinator.refresh(1, bookmarks, true, null);
        succeed(2, page(300, null));
        requests.get(3).getCallback().onFailure(new IllegalArgumentException("bad query"));
        assertSame(previous, manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION)
                .displaySnapshot(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION));
        coordinator.cancel();
    }

    @Test public void restoredSearchAttributionSurvivesRestartAndChangedBookmarks() throws Exception {
        enableBookmark();
        start(true);
        succeed(0, page(200, null));
        succeed(1, page(199, null));
        flushResultWrites();
        manager = new SubscriptionUpdateManager(RuntimeEnvironment.getApplication());
        var cached = manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        bookmarks.get(0).keyword = "edited";
        var coordinator = refresh(true, cached);
        assertFalse(coordinator.hasSearchForGallery(200L));
        assertTrue(coordinator.hasSearchForGallery(199L));
        assertEquals("test", coordinator.buildSearchForGallery(199L).getKeyword());
        assertEquals(2, requests.size());
    }

    @Test public void changedConditionsAllowBufferedResultsButRefreshBeforeRequestingAnotherPage() {
        enableBookmark();
        start(true);
        var watched = page(200, "https://e-hentai.org/watched?next=180");
        watched.rawTailGid = 180;
        succeed(0, watched);
        succeed(1, page(199, null));
        succeed(2, page(179, null));
        var cached = manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        List<List<Long>> batches = new ArrayList<>();
        List<Integer> refreshTasks = new ArrayList<>();
        var coordinator = new BookmarkSubscriptionCoordinator(client, new BookmarkSubscriptionCoordinator.Listener() {
            @Override public void onBookmarkSubscriptionBatch(int task, List<GalleryInfo> data,
                    boolean more, boolean refresh, boolean empty, boolean partial) {
                batches.add(data.stream().map(g -> g.gid).toList());
            }
            @Override public void onBookmarkSubscriptionContextChanged(int task) { refreshTasks.add(task); }
            @Override public void onBookmarkSubscriptionFailure(int task, Exception error) { throw new AssertionError(error); }
        });
        // Changing only the subscribed query also invalidates its old cursor.
        bookmarks.get(0).keyword = "edited";
        coordinator.refresh(1, List.of(), true, cached, 0);
        assertEquals(List.of(List.of(200L)), batches);
        coordinator.loadMore(2, 0);
        assertEquals(List.of(List.of(200L), List.of(199L)), batches);
        assertTrue(refreshTasks.isEmpty());
        coordinator.loadMore(3, 0);
        assertEquals(List.of(3), refreshTasks);
        assertEquals(3, requests.size());
    }

    @Test public void freshSnapshotKeepsBookmarkAttributionFromAnAlreadyConsumedPage() throws Exception {
        enableBookmark();
        var scene = new GalleryListScene();
        ReflectionHelpers.setField(scene, "mSubscriptionUpdateManager", manager);
        var coordinator = new BookmarkSubscriptionCoordinator(client, scene);
        coordinator.refresh(1, bookmarks, true, null);
        succeed(0, listPage(null, 200L, 100L));
        succeed(1, page(200L, "https://e-hentai.org/?next=200"));
        assertEquals(3, requests.size());
        succeed(2, page(150L, null));
        flushResultWrites();
        manager = new SubscriptionUpdateManager(RuntimeEnvironment.getApplication());
        var cached = manager.getReusableCheckResult(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        var restored = refresh(true, cached);
        assertTrue(restored.hasSearchForGallery(200L));
        assertTrue(restored.hasSearchForGallery(150L));
        assertEquals("test", restored.buildSearchForGallery(200L).getKeyword());
    }

    private static GalleryListParser.Result listPage(String next, Long... gids) {
        var result = page(gids[0], next);
        for (int i = 1; i < gids.length; i++) result.galleryInfoList.addAll(page(gids[i], null).galleryInfoList);
        result.rawResultCount = gids.length; result.rawTailGid = gids[gids.length - 1];
        return result;
    }

    private BookmarkSubscriptionCoordinator recordingCoordinator(List<List<Long>> batches) {
        return new BookmarkSubscriptionCoordinator(client, new BookmarkSubscriptionCoordinator.Listener() {
            @Override public void onBookmarkSubscriptionBatch(int task, List<GalleryInfo> data,
                    boolean more, boolean refresh, boolean empty, boolean partial) {
                assertFalse(partial);
                batches.add(data.stream().map(g -> g.gid).toList());
            }
            @Override public void onBookmarkSubscriptionFailure(int task, Exception error) { throw new AssertionError(error); }
        });
    }

    @Implements(EhApplication.class)
    public static class AppShadow {
        @Implementation protected static EhClient getEhClient(Context context) { return client; }
        @Implementation protected static Executor getSearchHistoryExecutor() { return historyExecutor; }
        @Implementation protected static ExecutorService getExecutorService(Context context) {
            return new AbstractExecutorService() {
                @Override public void execute(Runnable command) { command.run(); }
                @Override public void shutdown() { }
                @Override public List<Runnable> shutdownNow() { return Collections.emptyList(); }
                @Override public boolean isShutdown() { return false; }
                @Override public boolean isTerminated() { return false; }
                @Override public boolean awaitTermination(long timeout, TimeUnit unit) { return false; }
            };
        }
    }

    @Implements(EhClient.class)
    public static class ClientShadow {
        @Implementation protected void execute(EhRequest request) { requests.add(request); }
    }

    @Implements(SubscriptionSearchContext.class)
    public static class ContextShadow {
        @Implementation protected static String key() { return contextKey; }
    }

    @Implements(EhDB.class)
    public static class DbShadow {
        @Implementation protected static List<QuickSearch> getSubscribedQuickSearch() { return bookmarks; }
    }
}
