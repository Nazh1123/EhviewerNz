package com.hippo.ehviewer.client;

import com.hippo.ehviewer.EhDB;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.client.data.ListUrlBuilder;
import com.hippo.ehviewer.client.parser.GalleryListParser;
import com.hippo.ehviewer.dao.QuickSearch;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/** One execution source may serve several logical queries, without sharing their checkpoints. */
public final class SearchUpdateSession {
    private final String scope;
    private final BookmarkSubscriptionPlanner.Source plan;
    private final Map<String, SearchUpdateStore.Pass> passes = new LinkedHashMap<>();
    private final Map<QuickSearch, String> owners = new LinkedHashMap<>();
    private final boolean subscription;
    private final ActiveBookmarks activeBookmarks;

    /** Shared by sources of one check or list. Revalidate after edits, including mid-check removals. */
    public static final class ActiveBookmarks {
        private long revision = -1;
        private Set<String> keys;

        synchronized Set<String> keys() {
            long current = EhDB.getQuickSearchRevision();
            if (keys == null || current != revision) {
                Set<String> updated = new HashSet<>();
                for (QuickSearch bookmark : EhDB.getSubscribedQuickSearch()) {
                    ListUrlBuilder builder = new ListUrlBuilder();
                    builder.set(bookmark);
                    updated.add(SearchUpdateStore.queryKey(builder));
                }
                keys = Set.copyOf(updated);
                revision = current;
            }
            return keys;
        }
    }

    /** An empty child's unbounded historical frontier must not force a populated union to EOF. */
    public static List<BookmarkSubscriptionPlanner.Source> plan(List<QuickSearch> bookmarks) {
        return plan(bookmarks, SubscriptionSearchContext.key());
    }

    public static List<BookmarkSubscriptionPlanner.Source> plan(List<QuickSearch> bookmarks, String scope) {
        List<QuickSearch> normal = new ArrayList<>();
        Map<String, List<QuickSearch>> empty = new LinkedHashMap<>();
        try (SearchUpdateStore store = SearchUpdateStore.open()) {
            for (QuickSearch bookmark : bookmarks) {
                if (!bookmark.subscribed || !BookmarkSubscriptionPlanner.isSupported(bookmark)) continue;
                ListUrlBuilder builder = new ListUrlBuilder(); builder.set(bookmark);
                String key = SearchUpdateStore.queryKey(builder);
                if (store.isInitializedEmpty(scope, key)) {
                    empty.computeIfAbsent(key, ignored -> new ArrayList<>()).add(bookmark);
                } else normal.add(bookmark);
            }
        }
        List<BookmarkSubscriptionPlanner.Source> result = new ArrayList<>(BookmarkSubscriptionPlanner.planExact(normal));
        for (List<QuickSearch> group : empty.values()) result.addAll(BookmarkSubscriptionPlanner.planExact(group));
        return result;
    }

    public SearchUpdateSession(ListUrlBuilder builder, BookmarkSubscriptionPlanner.Source plan) {
        this(builder, plan, true);
    }

    public SearchUpdateSession(ListUrlBuilder builder, BookmarkSubscriptionPlanner.Source plan, boolean subscription) {
        this(builder, plan, subscription, SubscriptionSearchContext.key());
    }

    public SearchUpdateSession(ListUrlBuilder builder, BookmarkSubscriptionPlanner.Source plan,
                               boolean subscription, String scope) {
        this(builder, plan, subscription, scope, new ActiveBookmarks());
    }

    public SearchUpdateSession(ListUrlBuilder builder, BookmarkSubscriptionPlanner.Source plan,
                               boolean subscription, String scope, ActiveBookmarks activeBookmarks) {
        this.scope = scope;
        this.activeBookmarks = activeBookmarks;
        this.plan = plan;
        this.subscription = subscription;
        try (SearchUpdateStore store = SearchUpdateStore.open()) {
            if (plan == null) {
                String key = SearchUpdateStore.queryKey(builder);
                passes.put(key, new SearchUpdateStore.Pass(store.read(scope, key)));
            } else for (QuickSearch bookmark : plan.getBookmarks()) {
                ListUrlBuilder query = new ListUrlBuilder(); query.set(bookmark);
                String key = SearchUpdateStore.queryKey(query);
                owners.put(bookmark, key);
                passes.computeIfAbsent(key, ignored -> new SearchUpdateStore.Pass(store.read(scope, key)));
            }
        }
    }

    SearchUpdateSession(SearchUpdateStore.Snapshot baseline) {
        scope = baseline.context;
        plan = null;
        subscription = false;
        activeBookmarks = null;
        passes.put(baseline.query, new SearchUpdateStore.Pass(baseline));
    }

    public void observe(GalleryListParser.Result result, boolean hasMore) {
        observe(result, hasMore, loadPageConfirmations(scope, result));
    }

    public static Set<Long> loadPageConfirmations(String scope, GalleryListParser.Result result) {
        Set<Long> ids = new HashSet<>();
        for (GalleryInfo gallery : rawGalleries(result)) ids.add(gallery.gid);
        for (GalleryInfo gallery : qualifiedGalleries(result)) ids.add(gallery.gid);
        if (ids.isEmpty()) return Set.of();
        try (SearchUpdateStore store = SearchUpdateStore.open()) {
            return store.confirmed(scope, ids);
        }
    }

    private static final class QueryPage {
        final List<GalleryInfo> raw = new ArrayList<>(), qualified = new ArrayList<>();
        final Set<Long> confirmed = new HashSet<>();
    }

    public void observe(GalleryListParser.Result result, boolean hasMore, Set<Long> confirmed) {
        List<GalleryInfo> raw = rawGalleries(result);
        List<GalleryInfo> qualified = qualifiedGalleries(result);
        String tail = result.rawTailPosted;
        if (tail == null && !raw.isEmpty()) tail = raw.get(raw.size() - 1).posted;

        if (plan == null || !plan.isCombined() && passes.size() == 1) {
            List<GalleryInfo> all = new ArrayList<>(raw.size()), visible = new ArrayList<>(qualified.size());
            for (GalleryInfo gallery : raw) all.add(identity(result, gallery));
            for (GalleryInfo gallery : qualified) visible.add(identity(result, gallery));
            passes.values().iterator().next().observe(all, visible, tail, hasMore, confirmed);
            return;
        }
        Map<String, QueryPage> pages = new LinkedHashMap<>();
        for (String key : passes.keySet()) pages.put(key, new QueryPage());
        // A filtered row can be a different object with enriched uploader/category information.
        // Reuse attribution only for the same object, never just for a matching GID.
        Map<GalleryInfo, Set<QueryPage>> matches = new IdentityHashMap<>();
        distribute(result, raw, false, confirmed, pages, matches);
        distribute(result, qualified, true, confirmed, pages, matches);
        for (var entry : pages.entrySet()) {
            QueryPage page = entry.getValue();
            // Even an empty child advances through the shared source's publication window.
            passes.get(entry.getKey()).observe(page.raw, page.qualified, tail, hasMore, page.confirmed);
        }
    }

    private void distribute(GalleryListParser.Result result, List<GalleryInfo> galleries, boolean qualified,
                            Set<Long> confirmed, Map<String, QueryPage> pages,
                            Map<GalleryInfo, Set<QueryPage>> matches) {
        for (GalleryInfo gallery : galleries) {
            Set<QueryPage> targets = matches.computeIfAbsent(gallery, row -> {
                Set<QueryPage> unique = new HashSet<>();
                for (QuickSearch bookmark : plan.matchingGalleryBookmarks(row)) {
                    unique.add(pages.get(owners.get(bookmark)));
                }
                return unique;
            });
            if (targets.isEmpty()) continue;
            GalleryInfo value = identity(result, gallery);
            for (QueryPage page : targets) {
                (qualified ? page.qualified : page.raw).add(value);
                if (confirmed.contains(gallery.gid)) page.confirmed.add(gallery.gid);
            }
        }
    }

    private static List<GalleryInfo> rawGalleries(GalleryListParser.Result result) {
        return result.rawGalleries != null ? result.rawGalleries
                : result.subscriptionRawGalleries != null ? result.subscriptionRawGalleries : result.galleryInfoList;
    }

    private static List<GalleryInfo> qualifiedGalleries(GalleryListParser.Result result) {
        return result.subscriptionDisplayGalleries != null ? result.subscriptionDisplayGalleries : result.galleryInfoList;
    }

    private static GalleryInfo identity(GalleryListParser.Result page, GalleryInfo gallery) {
        GalleryInfo identity = new GalleryInfo();
        identity.gid = gallery.gid;
        identity.posted = page.rawPublicationTimes.getOrDefault(gallery.gid, gallery.posted);
        return identity;
    }

    public boolean complete() {
        for (SearchUpdateStore.Pass pass : passes.values()) if (!pass.complete()) return false;
        return true;
    }

    public Set<Long> newGids() {
        Set<Long> result = new HashSet<>();
        for (SearchUpdateStore.Pass pass : passes.values()) result.addAll(pass.newGids());
        return result;
    }

    public Set<Long> displayNewGids() {
        Set<Long> result = new HashSet<>();
        for (SearchUpdateStore.Pass pass : passes.values()) result.addAll(pass.displayNewGids());
        return result;
    }

    public Set<Long> queryDisplayNewGids() {
        Set<Long> result = new HashSet<>();
        for (SearchUpdateStore.Pass pass : passes.values()) result.addAll(pass.queryDisplayNewGids());
        return result;
    }

    public String scope() { return scope; }

    /** Capture the accepted page before the display thread can append another one. */
    public Runnable captureBrowsingCommit() {
        return captureBrowsingCommit(false);
    }

    /** A restored cursor only confirms galleries fetched by this continuation. */
    public Runnable captureBrowsingCommit(boolean continuation) {
        return captureBrowsingCommit(continuation, null);
    }

    Runnable captureBrowsingCommit(boolean continuation, Runnable onQueryInserted) {
        Map<String, SearchUpdateStore.Pass> captured = new LinkedHashMap<>();
        passes.forEach((query, pass) -> captured.put(query, pass.snapshotForCommit()));
        return () -> commit(captured, (store, pass) -> {
            boolean inserted = store.commitCapturedPage(pass, continuation);
            if (inserted && onQueryInserted != null) onQueryInserted.run();
        });
    }

    public void commit(boolean browsing) {
        commit(passes, (store, pass) -> store.commit(pass, browsing));
    }

    private void commit(Map<String, SearchUpdateStore.Pass> pending,
                        BiConsumer<SearchUpdateStore, SearchUpdateStore.Pass> save) {
        if (!scope.equals(SubscriptionSearchContext.key())) return;
        Set<String> active = plan != null && subscription ? activeBookmarks.keys() : null;
        try (SearchUpdateStore store = SearchUpdateStore.open()) {
            for (Map.Entry<String, SearchUpdateStore.Pass> entry : pending.entrySet()) {
                if (active != null && !active.contains(entry.getKey())) continue;
                save.accept(store, entry.getValue());
            }
        }
    }

}
