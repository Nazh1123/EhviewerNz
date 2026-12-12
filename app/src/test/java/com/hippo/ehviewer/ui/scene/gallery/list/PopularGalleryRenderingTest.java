package com.hippo.ehviewer.ui.scene.gallery.list;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Rect;
import android.os.Looper;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.hippo.conaco.Conaco;
import com.hippo.easyrecyclerview.EasyRecyclerView;
import com.hippo.drawable.GalleryCountDrawable;
import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.EhDB;
import com.hippo.ehviewer.dao.QuickSearch;
import com.hippo.ehviewer.FavouriteStatusRouter;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.client.data.ListUrlBuilder;
import com.hippo.ehviewer.client.EhClient;
import com.hippo.ehviewer.client.GallerySeenState;
import com.hippo.ehviewer.client.SubscriptionUpdateManager;
import com.hippo.ehviewer.client.SearchUpdateStore;
import com.hippo.ehviewer.client.SubscriptionSearchContext;
import com.hippo.ehviewer.client.parser.GalleryListParser;
import com.hippo.ehviewer.download.DownloadManager;
import com.hippo.lib.image.Image;
import com.hippo.lib.yorozuya.LayoutUtils;
import com.hippo.refreshlayout.RefreshLayout;
import com.hippo.widget.ContentLayout;
import com.hippo.widget.FabLayout;
import com.hippo.widget.LoadImageViewNew;
import com.hippo.widget.SearchBarMover;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 28, shadows = {
        PopularGalleryRenderingTest.AppShadow.class, PopularGalleryRenderingTest.DownloadShadow.class,
        PopularGalleryRenderingTest.ImageShadow.class, PopularGalleryRenderingTest.DbShadow.class,
        PopularGalleryRenderingTest.ContextShadow.class, PopularGalleryRenderingTest.ClientShadow.class})
public class PopularGalleryRenderingTest {
    private static final List<QuickSearch> bookmarks = new ArrayList<>();
    private static FavouriteStatusRouter router;
    private static DownloadManager downloads;
    private static Executor historyExecutor;
    private static final Set<Long> downloadedGids = new HashSet<>();
    private TestScene scene;
    private ContentLayout content;
    private GalleryListScene.GalleryListHelper helper;
    private GalleryAdapterNew adapter;
    private ListUrlBuilder builder;
    private RecyclerView recycler;
    private int revealScrollCount;

    @Before public void setUp() throws Exception {
        historyExecutor = Runnable::run;
        Context app = RuntimeEnvironment.getApplication();
        SearchUpdateStore.deleteDatabase(app);
        SearchUpdateStore.initialize(app);
        ReflectionHelpers.setStaticField(Settings.class,"sEhConfig",new com.hippo.ehviewer.client.EhConfig());
        ReflectionHelpers.setStaticField(Settings.class, "sSettingsPre",
                app.getSharedPreferences("popular-render-test", Context.MODE_PRIVATE));
        bookmarks.clear();
        router = new FavouriteStatusRouter();
        downloads = Shadow.newInstanceOf(DownloadManager.class);
        downloadedGids.clear();
        Context context = new ContextThemeWrapper(app, R.style.AppTheme);
        scene = new TestScene(context);
        ReflectionHelpers.setField(scene, "mDownloadManager", downloads);
        content = new ContentLayout(context);
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setContentView(content);
        recycler = content.getRecyclerView();
        builder = new ListUrlBuilder();
        builder.setMode(ListUrlBuilder.MODE_WHATS_HOT);
        ReflectionHelpers.setField(scene, "mUrlBuilder", builder);
        ReflectionHelpers.setField(scene, "mRecyclerView", recycler);
        ReflectionHelpers.setField(scene, "executorService", Executors.newSingleThreadExecutor());
        revealScrollCount = 0;
        helper = scene.new GalleryListHelper() {
            @Override protected void scrollToRevealNewContent() {
                revealScrollCount++;
                super.scrollToRevealNewContent();
            }
        };
        ReflectionHelpers.setField(scene, "mHelper", helper);
        content.setHelper(helper);
        ReflectionHelpers.setField(scene, "mSearchBarMover", new SearchBarMover(scene, new View(context), recycler));
        PopularGalleryHistory history = new PopularGalleryHistory(context.getCacheDir(), Settings.getGallerySite());
        history.record(galleries(1, 2));
        ReflectionHelpers.setField(scene, "mPopularHistory", history);
        ReflectionHelpers.setField(scene, "mPopularHistorySite", Settings.getGallerySite());
        Class<?> adapterClass = Class.forName(GalleryListScene.class.getName() + "$GalleryListAdapter");
        adapter = (GalleryAdapterNew) ReflectionHelpers.callConstructor(adapterClass,
                ClassParameter.from(GalleryListScene.class, scene),
                ClassParameter.from(LayoutInflater.class, LayoutInflater.from(context)),
                ClassParameter.from(android.content.res.Resources.class, context.getResources()),
                ClassParameter.from(RecyclerView.class, recycler),
                ClassParameter.from(int.class, GalleryAdapterNew.TYPE_LIST));
        ReflectionHelpers.setField(scene, "mAdapter", adapter);
        refresh(1, 2);
        assertRendered(2);
    }

    @Test @Config(sdk = 34)
    public void leftCoverAndInfoBarPreviewFollowQuickDownloadSwitchAndRestoreLongPress() {
        Settings.putString(Settings.KEY_LIST_MODE, "1");
        Settings.putString(Settings.KEY_THUMB_SIZE, "0");
        Settings.putBoolean(Settings.KEY_SHOW_THUMBNAIL_INFO_BAR, true);
        Settings.putBoolean(Settings.KEY_SHOW_THUMBNAIL_INFO_DETAILS, true);
        assertTrue(Settings.isThumbnailInfoBarEffective());
        adapter.setType(GalleryAdapterNew.TYPE_GRID);
        layout();
        EasyRecyclerView parent = (EasyRecyclerView) recycler;
        View item = recycler.findViewHolderForAdapterPosition(0).itemView;
        GalleryInfo gallery = adapter.getDataAt(0);
        for (int targetId : new int[]{R.id.thumb_new, R.id.thumbnail_info_bar}) {
            View target = item.findViewById(targetId);
            assertEquals(View.VISIBLE, target.getVisibility());
            assertTrue(target.getWidth() > 0 && target.getHeight() > 0);
            Rect bounds = new Rect();
            target.getDrawingRect(bounds);
            parent.offsetDescendantRectToMyCoords(target, bounds);
            ReflectionHelpers.setField(parent, "mStartX", bounds.left + bounds.width() * 0.25f);
            ReflectionHelpers.setField(parent, "mStartY", bounds.top + bounds.height() * 0.9f);
            for (boolean enabled : new boolean[]{false, true, false}) {
                Settings.putBoolean(Settings.KEY_GALLERY_LONG_PRESS_QUICK_DOWNLOAD, enabled);
                int before = scene.originalLongPresses;
                assertTrue(scene.onItemLongClick(parent, item, 0, gallery.gid));
                assertEquals(before + (enabled ? 0 : 1), scene.originalLongPresses);
                if (!enabled) assertSame(gallery, scene.lastLongPressedGallery);
            }
            Settings.putBoolean(Settings.KEY_GALLERY_LONG_PRESS_QUICK_DOWNLOAD, true);
            ReflectionHelpers.setField(scene, "mMultiSelectMode", true);
            int before = scene.originalLongPresses;
            assertTrue(scene.onItemLongClick(parent, item, 0, gallery.gid));
            assertEquals(before + 1, scene.originalLongPresses);
            ReflectionHelpers.setField(scene, "mMultiSelectMode", false);
        }
    }

    @Test public void noUpdatesActionsShowTipAndCurrentRefreshAndNewSearchAllRender() {
        toggle(PopularGalleryHistory.UPDATES);
        assertEquals(R.string.popular_page_no_updates, scene.lastTip);
        assertEquals(PopularGalleryHistory.CURRENT, (int) ReflectionHelpers.<Integer>getField(scene, "mPopularViewMode"));
        assertRendered(2);
        scene.lastTip = 0;
        toggle(PopularGalleryHistory.PREVIOUS);
        assertEquals(R.string.popular_page_no_updates, scene.lastTip);
        assertEquals(PopularGalleryHistory.CURRENT, (int) ReflectionHelpers.<Integer>getField(scene, "mPopularViewMode"));
        assertRendered(2);
        refresh(3, 4, 5);
        assertRendered(3);
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setKeyword("new search");
        refresh(6, 7);
        assertRendered(2);
    }

    @Test public void nonEmptyUpdatesAndPreviousCanBothReturnToCurrent() {
        refresh(2, 3, 4);
        toggle(PopularGalleryHistory.UPDATES);
        assertRendered(2);
        toggle(PopularGalleryHistory.UPDATES);
        assertRendered(3);
        toggle(PopularGalleryHistory.PREVIOUS);
        assertRendered(2);
        toggle(PopularGalleryHistory.PREVIOUS);
        assertRendered(3);
    }

    @Test public void exactRatingFiltersProjectionWithoutRemovingSnapshotsOrBreakingDividers() {
        refresh(2, 3, 4);
        PopularGalleryHistory history = ReflectionHelpers.getField(scene, "mPopularHistory");
        for (GalleryInfo gallery : history.galleries(PopularGalleryHistory.CURRENT)) {
            gallery.rating = gallery.gid == 3 ? 4.74f : 4.75f;
        }
        builder.setMinRatingHundredths(475);
        ReflectionHelpers.callInstanceMethod(scene, "updatePopularProjection");
        assertRendered(2);
        assertEquals(3, history.galleries(PopularGalleryHistory.CURRENT).size());
        toggle(PopularGalleryHistory.UPDATES);
        assertRendered(1);
        ReflectionHelpers.setField(scene, "mPopularRepeatedExpanded", true);
        ReflectionHelpers.callInstanceMethod(scene, "updatePopularProjection");
        assertEquals(3, adapter.getItemCount()); // one new, one divider, one repeated gallery
        assertEquals(1, (int) ReflectionHelpers.<Integer>getField(adapter, "mPopularNewCount"));
        builder.setMinRatingHundredths(0);
        ReflectionHelpers.callInstanceMethod(scene, "updatePopularProjection");
        assertEquals(3, history.galleries(PopularGalleryHistory.CURRENT).size());
        assertEquals(4, adapter.getItemCount());
    }

    @Test public void defaultRatingFiltersPopularSnapshotAndTemporaryZeroRestoresAllItems() {
        refresh(2, 3, 4);
        PopularGalleryHistory history = ReflectionHelpers.getField(scene, "mPopularHistory");
        for (GalleryInfo gallery : history.galleries(PopularGalleryHistory.CURRENT)) {
            gallery.rating = gallery.gid == 3 ? 3.99f : 4f;
        }
        Settings.putPersistentMinRatingHundredths(400);
        ReflectionHelpers.callInstanceMethod(scene, "updatePopularProjection");
        assertRendered(2);
        builder.setMinRatingHundredths(0);
        ReflectionHelpers.callInstanceMethod(scene, "updatePopularProjection");
        assertRendered(3);
        assertEquals(400, Settings.getPersistentMinRatingHundredths());
        assertEquals(3, history.galleries(PopularGalleryHistory.CURRENT).size());
    }

    @Test public void returningFromSettingsRefetchesChangedDefaultButKeepsBrowseOverride() {
        List<Integer> requestedRatings = new ArrayList<>();
        GalleryListScene.GalleryListHelper requestRecorder = scene.new GalleryListHelper() {
            @Override protected void getPageData(int taskId, int type, int page) {
                requestedRatings.add(builder.getEffectiveMinRatingHundredths());
            }
        };
        ReflectionHelpers.setField(scene, "mHelper", requestRecorder);
        content.setHelper(requestRecorder);
        ReflectionHelpers.setField(scene, "mLastRequestedRatingMinimum", 0);
        ReflectionHelpers.setField(scene, "mLastRequestedPreciseRating", true);
        Settings.putPersistentMinRatingHundredths(400);
        scene.onResume();
        assertEquals(java.util.List.of(400), requestedRatings);
        builder.setMinRatingHundredths(0);
        Settings.putPersistentMinRatingHundredths(350);
        scene.onResume();
        assertEquals(java.util.List.of(400), requestedRatings);
        Settings.putBoolean(Settings.KEY_ENABLE_PRECISE_RATING_FILTER, false);
        scene.onResume();
        assertEquals(java.util.List.of(400, 0), requestedRatings);
    }

    @Test public void countButtonsFollowVisibleUpdatesAndKeepTheCurrentSnapshotTotal() {
        View actions = bindPopularActions();
        refresh(2, 3, 4);
        toggle(PopularGalleryHistory.UPDATES);
        assertCountButtons(actions, 2, 3);
        ReflectionHelpers.callInstanceMethod(scene, "setDownloadedOnlyMode",
                ClassParameter.from(boolean.class, true), ClassParameter.from(boolean.class, false));
        assertCountButtons(actions, 0, 3);
        downloadedGids.add(3L);
        ReflectionHelpers.callInstanceMethod(scene, "onDownloadMembershipChanged");
        assertCountButtons(actions, 1, 3);
        ReflectionHelpers.callInstanceMethod(scene, "setDownloadedOnlyMode",
                ClassParameter.from(boolean.class, false), ClassParameter.from(boolean.class, false));
        assertCountButtons(actions, 2, 3);
        setDefaultUpdates(true);
        refresh(2, 3, 4, 5);
        assertCountButtons(actions, 1, 4);
        toggle(PopularGalleryHistory.UPDATES);
        for (int id : new int[]{R.id.popular_updates, R.id.popular_updates_menu}) {
            FloatingActionButton button = actions.findViewById(id);
            assertFalse(button.getDrawable() instanceof GalleryCountDrawable);
            assertEquals(scene.getContext().getString(R.string.popular_updates_only), button.getContentDescription());
        }
        assertRendered(4);
        ReflectionHelpers.setField(scene, "mPopularHistory",
                new PopularGalleryHistory(scene.getContext().getCacheDir(), Settings.getGallerySite()));
        refresh(7, 8);
        assertCountButtons(actions, 2, 2);
    }

    private void assertCountButtons(View actions, int filtered, int total) {
        assertEquals(filtered, (int) ReflectionHelpers.callInstanceMethod(adapter, "getGalleryCount"));
        for (int id : new int[]{R.id.popular_updates, R.id.popular_updates_menu}) {
            FloatingActionButton button = actions.findViewById(id);
            assertTrue(button.getDrawable() instanceof GalleryCountDrawable);
            assertEquals(Integer.toString(filtered), ReflectionHelpers.getField(button.getDrawable(), "filtered"));
            assertEquals(Integer.toString(total), ReflectionHelpers.getField(button.getDrawable(), "total"));
            assertEquals(scene.getContext().getString(R.string.popular_show_all_count, filtered, total),
                    button.getContentDescription());
        }
    }

    @Test public void rapidNoUpdateActionsDoNotLeaveContentHidden() {
        for (int i = 0; i < 4; i++) {
            toggle(PopularGalleryHistory.UPDATES);
            toggle(PopularGalleryHistory.UPDATES);
        }
        assertRendered(2);
        refresh(3, 4);
        assertRendered(2);
    }

    @Test public void restoredSpecialModeCanStillExitWhenCurrentHasNoUpdates() {
        for (int mode : new int[]{PopularGalleryHistory.UPDATES, PopularGalleryHistory.PREVIOUS}) {
            ReflectionHelpers.setField(scene, "mPopularViewMode", mode);
            scene.lastTip = 0;
            toggle(mode);
            assertEquals(0, scene.lastTip);
            assertEquals(PopularGalleryHistory.CURRENT, (int) ReflectionHelpers.<Integer>getField(scene, "mPopularViewMode"));
            assertRendered(2);
        }
    }

    @Test public void defaultUpdatesFilterCanExitAndDisablingSettingRestoresNormalResponses() {
        assertFalse(Settings.getPopularUpdatesOnly());
        setDefaultUpdates(true);
        refresh(2, 3, 4);
        assertRendered(2);
        assertEquals("Gallery 3", ((TextView) recycler.getChildAt(0).findViewById(R.id.title)).getText().toString());
        toggle(PopularGalleryHistory.UPDATES);
        assertRendered(3);
        setDefaultUpdates(false);
        refresh(2, 3, 4);
        assertRendered(3);
    }

    @Test public void defaultUpdatesWithNoNewGalleriesShowsCurrentListAndSignalsWithButton() {
        View actions = bindPopularActions();
        ReflectionHelpers.setField(scene, "mShowActionFab", false);
        setDefaultUpdates(true);
        refresh(1, 2);
        assertNotNull(ReflectionHelpers.getField(actions.findViewById(R.id.gallery_list_actions), "mNoticeAnimator"));
        assertEquals(View.VISIBLE, actions.findViewById(R.id.gallery_list_actions).getVisibility());
        assertEquals(PopularGalleryHistory.CURRENT,
                (int) ReflectionHelpers.<Integer>getField(scene, "mPopularViewMode"));
        assertEquals(0, scene.lastTip);
        assertEquals(2, helper.getData().size());
        assertRendered(2);
        toggle(PopularGalleryHistory.UPDATES);
        assertRendered(2);
        refresh(2, 3);
        assertRendered(1);
        toggle(PopularGalleryHistory.UPDATES);
        assertRendered(2);
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setKeyword("new search");
        refresh(5, 6);
        assertRendered(2);
    }

    private View bindPopularActions() {
        View actions = LayoutInflater.from(scene.getContext()).inflate(R.layout.scene_gallery_list, null);
        FabLayout menu = actions.findViewById(R.id.fab_layout);
        menu.setExpanded(false, false);
        ReflectionHelpers.setField(scene, "mFabLayout", menu);
        ReflectionHelpers.setField(scene, "mOutsideActions", actions.findViewById(R.id.gallery_list_actions));
        ReflectionHelpers.setField(scene, "mPopularUpdates", actions.findViewById(R.id.popular_updates));
        ReflectionHelpers.setField(scene, "mPopularPrevious", actions.findViewById(R.id.popular_previous));
        ReflectionHelpers.setField(scene, "mPopularUpdatesMenu", actions.findViewById(R.id.popular_updates_menu));
        ReflectionHelpers.setField(scene, "mPopularPreviousMenu", actions.findViewById(R.id.popular_previous_menu));
        return actions;
    }

    @Test public void footerAppendsRepeatedGalleriesOnceWithoutARequestOrBaselineChange() {
        View actions = bindPopularActions();
        refresh(2, 3, 1, 4);
        toggle(PopularGalleryHistory.UPDATES);
        layout();
        List<String> notifications = new ArrayList<>();
        adapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            @Override public void onChanged() { notifications.add("changed"); }
            @Override public void onItemRangeInserted(int start, int count) {
                notifications.add(start + ":" + count);
            }
        });
        int task = ReflectionHelpers.getField(helper, "mCurrentTaskId");
        int firstTop = recycler.getChildAt(0).getTop();
        footer();
        layout();
        assertEquals(task, (int) ReflectionHelpers.<Integer>getField(helper, "mCurrentTaskId"));
        assertFalse(content.getRefreshLayout().isRefreshing());
        assertEquals(Arrays.asList(3L, 4L, null, 2L, 1L), visibleIds());
        assertEquals(Arrays.asList("2:3"), notifications);
        assertEquals(1, revealScrollCount);
        assertEquals(firstTop, recycler.getChildAt(0).getTop());
        assertNull(adapter.getDataAt(2));
        assertEquals(4, (int) ReflectionHelpers.callInstanceMethod(adapter, "getGalleryCount"));
        assertEquals(2L, ((GalleryInfo) ReflectionHelpers.callInstanceMethod(adapter, "getGalleryAtIndex",
                ClassParameter.from(int.class, 2))).gid);
        assertCountButtons(actions, 4, 4);
        PopularGalleryHistory history = ReflectionHelpers.getField(scene, "mPopularHistory");
        assertEquals(Arrays.asList(1L, 2L), ids(history.galleries(PopularGalleryHistory.PREVIOUS)));
        assertEquals(Arrays.asList(2L, 3L, 1L, 4L), ids(history.galleries(PopularGalleryHistory.CURRENT)));
        assertEquals(Arrays.asList(3L, 4L), ids(history.galleries(PopularGalleryHistory.UPDATES)));
        footer();
        assertEquals(Arrays.asList(3L, 4L, null, 2L, 1L), visibleIds());
        assertEquals(Arrays.asList("2:3"), notifications);
        assertEquals(1, revealScrollCount);
        assertEquals(task, (int) ReflectionHelpers.<Integer>getField(helper, "mCurrentTaskId"));
        assertFalse(content.getRefreshLayout().isRefreshing());
        ReflectionHelpers.<Set<Long>>getField(scene, "mSelectedGids").add(2L);
        assertEquals(Arrays.asList(2L), ids(ReflectionHelpers.callInstanceMethod(
                scene, "getSelectedGalleriesOldestFirst")));
    }

    @Test @Config(sdk = 34, qualifiers = "600dpi")
    public void dividerUsesConfiguredRoundLinesAndGapAtDeviceDensity() {
        refresh(2, 3, 4);
        toggle(PopularGalleryHistory.UPDATES);
        adapter.setType(GalleryAdapterNew.TYPE_GRID);
        footer();
        layout();
        View divider = recycler.findViewHolderForAdapterPosition(2).itemView;
        assertEquals(R.id.popular_history_divider, divider.getId());
        assertTrue(((StaggeredGridLayoutManager.LayoutParams) divider.getLayoutParams()).isFullSpan());
        assertEquals(recycler.getWidth() - recycler.getPaddingLeft() - recycler.getPaddingRight(),
                divider.getWidth());
        assertEquals(34, divider.getPaddingTop());
        assertEquals(34, divider.getPaddingBottom());
        assertEquals(92, divider.getHeight());
        assertTrue(divider instanceof com.hippo.ehviewer.widget.GallerySectionDivider);

        int task = ReflectionHelpers.getField(helper, "mCurrentTaskId");
        assertEquals(scene.getContext().getString(R.string.refresh), divider.getContentDescription());
        assertTrue(divider.performClick());
        assertNotEquals(task, (int) ReflectionHelpers.<Integer>getField(helper, "mCurrentTaskId"));
        assertSame(helper, ReflectionHelpers.getField(scene, "mHelper"));
        assertSame(builder, ReflectionHelpers.getField(scene, "mUrlBuilder"));
    }

    @Test public void headerRefreshAndModeSwitchResetExpansion() {
        setDefaultUpdates(true);
        refresh(2, 3, 4);
        footer();
        assertEquals(Arrays.asList(3L, 4L, null, 2L), visibleIds());
        refresh(2, 3, 4, 5);
        assertEquals(Arrays.asList(5L), visibleIds());
        assertFalse(ReflectionHelpers.getField(scene, "mPopularRepeatedExpanded"));
        footer();
        assertEquals(Arrays.asList(5L, null, 2L, 3L, 4L), visibleIds());
        toggle(PopularGalleryHistory.UPDATES);
        assertEquals(Arrays.asList(2L, 3L, 4L, 5L), visibleIds());
        toggle(PopularGalleryHistory.UPDATES);
        assertEquals(Arrays.asList(5L), visibleIds());
        footer();
        toggle(PopularGalleryHistory.PREVIOUS);
        assertEquals(Arrays.asList(2L, 3L, 4L), visibleIds());
        assertFalse(ReflectionHelpers.getField(scene, "mPopularRepeatedExpanded"));
    }

    @Test public void footerWithNoRepeatedGalleriesFinishesWithoutADividerOrRequest() {
        refresh(3, 4);
        toggle(PopularGalleryHistory.UPDATES);
        int task = ReflectionHelpers.getField(helper, "mCurrentTaskId");
        footer();
        assertEquals(Arrays.asList(3L, 4L), visibleIds());
        assertEquals(task, (int) ReflectionHelpers.<Integer>getField(helper, "mCurrentTaskId"));
        assertFalse(content.getRefreshLayout().isRefreshing());
        assertEquals(0, revealScrollCount);
    }

    @Test @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    public void appendingAtTheBottomScrollsDownByTheNormalNextPageDistance() {
        long[] gids = new long[32];
        for (int i = 0; i < 30; i++) gids[i] = i + 3;
        gids[30] = 2;
        gids[31] = 1;
        refresh(gids);
        toggle(PopularGalleryHistory.UPDATES);
        layout();
        ((StaggeredGridLayoutManager) recycler.getLayoutManager()).scrollToPositionWithOffset(29, 0);
        content.requestLayout();
        layout();
        RecyclerView.ViewHolder anchor = recycler.findViewHolderForAdapterPosition(29);
        assertNotNull("The end-of-list anchor must be laid out before testing the reveal scroll", anchor);
        int oldTop = anchor.itemView.getTop();
        footer();
        layout();
        assertEquals(oldTop - LayoutUtils.dp2pix(recycler.getContext(), 48),
                recycler.findViewHolderForAdapterPosition(29).itemView.getTop());
        assertEquals(1, revealScrollCount);
        assertEquals(33, adapter.getItemCount());
        assertEquals(32L, adapter.getDataAt(29).gid);
        assertNull(adapter.getDataAt(30));
        assertEquals(2L, adapter.getDataAt(31).gid);
        assertEquals(1L, adapter.getDataAt(32).gid);
        int newTop = recycler.findViewHolderForAdapterPosition(29).itemView.getTop();
        footer();
        layout();
        assertEquals(newTop, recycler.findViewHolderForAdapterPosition(29).itemView.getTop());
        assertEquals(1, revealScrollCount);
    }

    @Test public void normalSearchWithRetainedCandidatesInsertsOnlyTheNextPage() {
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        ReflectionHelpers.setField(scene, "mRetainsRatingCandidates", true);
        refresh(1, 2);
        assertEquals(0, builder.getEffectiveMinRatingHundredths());

        List<List<Integer>> insertions = new ArrayList<>();
        adapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            @Override public void onChanged() {
                fail("Appending an unfiltered page must not refresh the whole adapter");
            }

            @Override public void onItemRangeInserted(int positionStart, int itemCount) {
                insertions.add(List.of(positionStart, itemCount));
            }
        });
        helper.doGetData(ContentLayout.ContentHelper.TYPE_NEXT_PAGE_KEEP_POS, 1,
                ContentLayout.ContentHelper.REFRESH_TYPE_FOOTER);
        GalleryListParser.Result result = new GalleryListParser.Result();
        result.pages = 2;
        result.galleryInfoList = galleries(3, 4);
        result.ratingCandidates = new ArrayList<>(result.galleryInfoList);
        result.ratingCandidateFloor = 0;
        ReflectionHelpers.callInstanceMethod(scene, "onGetGalleryListSuccess",
                ClassParameter.from(GalleryListParser.Result.class, result),
                ClassParameter.from(int.class, ReflectionHelpers.getField(helper, "mCurrentTaskId")));

        assertEquals(List.of(List.of(2, 2)), insertions);
        assertEquals(List.of(1L, 2L, 3L, 4L), visibleIds());
        assertEquals(1, revealScrollCount);
        assertFalse(content.getRefreshLayout().isRefreshing());
    }

    @Test public void cursorPaginationNeedsANextLinkAfterJumpingToTheLastPage() {
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        helper.goTo(-996);
        int lastPageTask = ReflectionHelpers.getField(helper, "mCurrentTaskId");
        GalleryListParser.Result result = new GalleryListParser.Result();
        result.pages = -1;
        result.nextPage = -1;
        result.nextHref = "";
        result.galleryInfoList = galleries(3, 4);
        helper.onGetPageData(lastPageTask, result, result.galleryInfoList);
        layout();

        RefreshLayout refreshLayout = content.getRefreshLayout();
        assertTrue(refreshLayout.isAlmostBottom());
        RecyclerView.OnScrollListener scroll = ReflectionHelpers.getField(helper, "mOnScrollListener");
        scroll.onScrolled(recycler, 0, 10);
        assertEquals(lastPageTask, (int) ReflectionHelpers.<Integer>getField(helper, "mCurrentTaskId"));
        assertFalse(refreshLayout.isRefreshing());
        assertFalse(helper.hasNextPage());

        helper.nextHref = "https://e-hentai.org/?next=123";
        scroll.onScrolled(recycler, 0, 10);
        assertNotEquals(lastPageTask, (int) ReflectionHelpers.<Integer>getField(helper, "mCurrentTaskId"));
        assertTrue(refreshLayout.isRefreshing());
    }

    @Test public void footerInAllPopularKeepsTheNormalLastPageRefresh() {
        refresh(2, 3, 4);
        int task = ReflectionHelpers.getField(helper, "mCurrentTaskId");
        footer();
        assertNotEquals(task, (int) ReflectionHelpers.<Integer>getField(helper, "mCurrentTaskId"));
        assertEquals(ContentLayout.ContentHelper.TYPE_REFRESH_PAGE,
                (int) ReflectionHelpers.<Integer>getField(helper, "mCurrentTaskType"));
        assertFalse(ReflectionHelpers.getField(scene, "mPopularRepeatedExpanded"));
        helper.onGetPageData(ReflectionHelpers.getField(helper, "mCurrentTaskId"), 1, 0, galleries(2, 3, 4));
        assertFalse(content.getRefreshLayout().isRefreshing());
    }

    @Test public void leavingExpandedPopularDoesNotShiftNormalGalleryPositions() {
        refresh(2, 3, 1, 4);
        toggle(PopularGalleryHistory.UPDATES);
        footer();
        assertEquals(Arrays.asList(3L, 4L, null, 2L, 1L), visibleIds());
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        assertEquals(Arrays.asList(2L, 3L, 1L, 4L), visibleIds());
        assertEquals(GalleryAdapterNew.TYPE_LIST, adapter.getItemViewType(2));
        refresh(7, 8);
        assertEquals(Arrays.asList(7L, 8L), visibleIds());
    }

    @Test public void downloadedFilterKeepsReadBoundaryWhenVisibleUpdatesDisappear() {
        View actions = bindPopularActions();
        refresh(2, 3, 1, 4);
        toggle(PopularGalleryHistory.UPDATES);
        downloadedGids.addAll(Arrays.asList(3L, 1L));
        ReflectionHelpers.callInstanceMethod(scene, "setDownloadedOnlyMode",
                ClassParameter.from(boolean.class, true), ClassParameter.from(boolean.class, false));
        assertEquals(Arrays.asList(3L), visibleIds());
        footer();
        assertEquals(Arrays.asList(3L, null, 1L), visibleIds());
        assertCountButtons(actions, 2, 4);
        downloadedGids.remove(3L);
        ReflectionHelpers.callInstanceMethod(scene, "onDownloadMembershipChanged");
        assertEquals(Arrays.asList(null, 1L), visibleIds());
        ReflectionHelpers.callInstanceMethod(scene, "setDownloadedOnlyMode",
                ClassParameter.from(boolean.class, false), ClassParameter.from(boolean.class, false));
        assertEquals(Arrays.asList(3L, 4L, null, 2L, 1L), visibleIds());
    }

    @Test @Config(sdk = 34, qualifiers = "600dpi")
    public void allSubscriptionEntriesUseSidebarGidsAndKeepTheBoundaryAfterClearingBadges() {
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES_EH, true);
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES_BOOKMARK, true);
        for (int mode : new int[]{ListUrlBuilder.MODE_SUBSCRIPTION,
                ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION, ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION}) {
            adapter.setType(GalleryAdapterNew.TYPE_LIST);
            SubscriptionUpdateManager manager = subscriptionManager(mode, 3, 5);
            assertEquals(new HashSet<>(Arrays.asList(3L, 5L)), manager.getUnreadGalleryGids(mode));
            ReflectionHelpers.callInstanceMethod(scene, "markSubscriptionOpened");
            assertEquals(new HashSet<>(Arrays.asList(3L,5L)),manager.getUnreadGalleryGids(mode)); // Opening alone does not acknowledge.
            // A backdated update appears after an old item in server order; GID membership wins.
            refresh(7, 5, 4, 3, 2);
            assertEquals(Arrays.asList(5L, 3L, null, 7L, 4L, 2L), visibleIds());
            assertRendered(6);
            adapter.setType(GalleryAdapterNew.TYPE_GRID);
            layout();
            View divider = recycler.findViewHolderForAdapterPosition(2).itemView;
            assertEquals(92, divider.getHeight());
            assertTrue(((StaggeredGridLayoutManager.LayoutParams) divider.getLayoutParams()).isFullSpan());
            assertEquals(3, helper.getAdapterPosition(0));
            assertEquals(1, helper.getDataPosition(0));
            assertEquals(0, helper.getDataPosition(2));
        }
    }

    @Test public void subscriptionBoundaryAppearsWhenPaginationReachesOldGalleries() {
        subscriptionManager(ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION, 5, 4);
        ReflectionHelpers.callInstanceMethod(scene, "markSubscriptionOpened");
        refresh(5, 4);
        assertEquals(Arrays.asList(5L, 4L), visibleIds());
        helper.getData().addAll(galleries(3, 2));
        ReflectionHelpers.callInstanceMethod(adapter, "onSourceItemRangeInserted",
                ClassParameter.from(int.class, 2), ClassParameter.from(int.class, 2));
        assertEquals(Arrays.asList(5L, 4L, null, 3L, 2L), visibleIds());
        assertEquals(3, helper.getAdapterPosition(2));
        assertEquals(2, helper.getDataPosition(3));
    }

    @Test public void subscriptionDownloadedFilterKeepsReadBoundaryAndNewSearchDropsIt() {
        subscriptionManager(ListUrlBuilder.MODE_SUBSCRIPTION, 5, 4);
        ReflectionHelpers.callInstanceMethod(scene, "markSubscriptionOpened");
        refresh(5, 4, 3, 2);
        downloadedGids.addAll(Arrays.asList(5L, 3L));
        ReflectionHelpers.callInstanceMethod(scene, "setDownloadedOnlyMode",
                ClassParameter.from(boolean.class, true), ClassParameter.from(boolean.class, false));
        assertEquals(Arrays.asList(5L, null, 3L), visibleIds());
        downloadedGids.remove(5L);
        ReflectionHelpers.callInstanceMethod(scene, "onDownloadMembershipChanged");
        assertEquals(Arrays.asList(null, 3L), visibleIds());
        ReflectionHelpers.callInstanceMethod(scene, "setDownloadedOnlyMode",
                ClassParameter.from(boolean.class, false), ClassParameter.from(boolean.class, false));
        assertEquals(Arrays.asList(5L, 4L, null, 3L, 2L), visibleIds());
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        refresh(9, 8);
        assertEquals(Arrays.asList(9L, 8L), visibleIds());
    }

    @Test @Config(sdk = 34, qualifiers = "600dpi")
    public void allSubscriptionModesWithoutVisibleUpdatesRenderDividerAtTop() {
        for (int mode : new int[]{ListUrlBuilder.MODE_SUBSCRIPTION,
                ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION, ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION}) {
            for (long[] unread : new long[][]{new long[0], new long[]{9}}) {
                subscriptionManager(mode, unread);
                ReflectionHelpers.callInstanceMethod(scene, "markSubscriptionOpened");
                refresh(5, 4, 3);
                assertEquals(Arrays.asList(null, 5L, 4L, 3L), visibleIds());
                assertEquals(1, helper.getAdapterPosition(0));
                assertEquals(0, helper.getDataPosition(0));
                assertEquals(0, helper.getDataPosition(1));
                for (int type : new int[]{GalleryAdapterNew.TYPE_LIST, GalleryAdapterNew.TYPE_GRID}) {
                    adapter.setType(type);
                    layout();
                    View divider = recycler.findViewHolderForAdapterPosition(0).itemView;
                    assertTrue(divider instanceof com.hippo.ehviewer.widget.GallerySectionDivider);
                    assertTrue(((StaggeredGridLayoutManager.LayoutParams) divider.getLayoutParams()).isFullSpan());
                    assertNotNull(recycler.findViewHolderForAdapterPosition(1).itemView.findViewById(R.id.thumb_new));
                }
                refresh();
                assertEquals(0, adapter.getItemCount());
            }
        }
    }

    @Test public void viewedSearchWithoutUpdatesKeepsTopDividerThroughPaginationAndRestore() {
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setKeyword("all-viewed-search");
        refresh(5, 4);
        assertEquals(Arrays.asList(5L, 4L), visibleIds());
        refresh(5, 4);
        assertEquals(Arrays.asList(null, 5L, 4L), visibleIds());
        assertEquals(1, helper.getAdapterPosition(0));
        assertEquals(0, helper.getDataPosition(0));
        helper.getData().addAll(galleries(3, 2));
        ReflectionHelpers.callInstanceMethod(adapter, "onSourceItemRangeInserted",
                ClassParameter.from(int.class, 2), ClassParameter.from(int.class, 2));
        assertEquals(Arrays.asList(null, 5L, 4L, 3L, 2L), visibleIds());
        android.os.Bundle saved = new android.os.Bundle();
        scene.onSaveInstanceState(saved);
        ReflectionHelpers.setField(scene, "mSeenSearch", null);
        ReflectionHelpers.callInstanceMethod(scene, "onRestore", ClassParameter.from(android.os.Bundle.class, saved));
        builder = ReflectionHelpers.getField(scene, "mUrlBuilder");
        ReflectionHelpers.callInstanceMethod(adapter, "onSourceDataSetChanged");
        assertEquals(Arrays.asList(null, 5L, 4L, 3L, 2L), visibleIds());
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, false);
        ReflectionHelpers.callInstanceMethod(adapter, "onSourceDataSetChanged");
        assertEquals(Arrays.asList(5L, 4L, 3L, 2L), visibleIds());
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        refresh();
        assertEquals(0, adapter.getItemCount());
    }

    @Test public void subscriptionUnreadSnapshotSurvivesSceneStateRestoration() {
        subscriptionManager(ListUrlBuilder.MODE_SUBSCRIPTION, 5);
        ReflectionHelpers.callInstanceMethod(scene, "markSubscriptionOpened");
        refresh(5, 4);
        android.os.Bundle state = new android.os.Bundle();
        scene.onSaveInstanceState(state);
        ReflectionHelpers.<Set<Long>>getField(scene, "mSubscriptionNewGids").clear();
        ReflectionHelpers.callInstanceMethod(scene, "onRestore", ClassParameter.from(android.os.Bundle.class, state));
        builder = ReflectionHelpers.getField(scene, "mUrlBuilder");
        ReflectionHelpers.callInstanceMethod(scene, "markSubscriptionOpened", ClassParameter.from(boolean.class, false));
        refresh(5, 4);
        assertEquals(Arrays.asList(5L, null, 4L), visibleIds());
    }

    private SubscriptionUpdateManager subscriptionManager(int mode, long... gids) {
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        builder.setMode(mode);
        SearchUpdateStore.deleteDatabase(scene.getContext());
        String ids=java.util.Arrays.stream(gids).mapToObj(Long::toString).collect(java.util.stream.Collectors.joining(","));
        Settings.putString("subscription_updates_unread_eh_gids",mode==ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION?"":ids);
        Settings.putString("subscription_updates_unread_bookmark_gids",mode==ListUrlBuilder.MODE_SUBSCRIPTION?"":ids);
        SubscriptionUpdateManager manager = new SubscriptionUpdateManager(scene.getContext());
        ReflectionHelpers.setField(scene, "mSubscriptionUpdateManager", manager);
        return manager;
    }

    @Test public void searchResponseWaitsForItsHistoryButRendersBeforeSaving() {
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setKeyword("delayed-history");
        refresh(3, 2);

        List<Runnable> historyJobs = new ArrayList<>();
        historyExecutor = historyJobs::add;
        refresh(5, 3, 2);
        assertEquals(List.of(3L, 2L), visibleIds());

        historyJobs.remove(0).run(); // Open the history snapshot while the request can complete.
        assertEquals(List.of(3L, 2L), visibleIds());
        historyJobs.remove(0).run(); // Resolve the received page against that snapshot.
        assertEquals(Arrays.asList(5L, null, 3L, 2L), visibleIds());
        assertEquals(seen(3).minute(),
                com.hippo.ehviewer.client.SeenGalleryHistory.open(builder).baseline().minute());

        ListUrlBuilder acceptedSearch = builder.clone();
        builder.setKeyword("another search");
        helper.refresh();
        historyJobs.remove(0).run(); // The already displayed search still saves after switching queries.
        assertEquals(seen(5).minute(),
                com.hippo.ehviewer.client.SeenGalleryHistory.open(acceptedSearch).baseline().minute());
    }

    @Test public void bookmarkEditsCoalesceHistoryCleanupInBackground() {
        List<Runnable> historyJobs = new ArrayList<>();
        historyExecutor = historyJobs::add;
        com.hippo.ehviewer.client.SeenGalleryHistory.scheduleBookmarkTrim();
        com.hippo.ehviewer.client.SeenGalleryHistory.scheduleBookmarkTrim();
        assertEquals(1, historyJobs.size());
        historyJobs.remove(0).run();
        com.hippo.ehviewer.client.SeenGalleryHistory.scheduleBookmarkTrim();
        assertEquals(1, historyJobs.size());
        historyJobs.remove(0).run();
    }

    @Test public void historyForAReplacedSearchCannotPublishOrAcknowledgeItsPage() {
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setKeyword("discarded");
        ListUrlBuilder discarded = builder.clone();
        List<Runnable> historyJobs = new ArrayList<>();
        historyExecutor = historyJobs::add;
        refresh(80);
        builder.setKeyword("current");
        refresh(90);
        while (!historyJobs.isEmpty()) historyJobs.remove(0).run();
        assertEquals(List.of(90L), visibleIds());
        assertFalse(com.hippo.ehviewer.client.SeenGalleryHistory.open(discarded).baseline().initialized());
    }

    @Test public void subscriptionDividerRemainsThroughSuccessivePagesAfterUnreadAcknowledgement() {
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES_EH, true);
        SubscriptionUpdateManager manager = subscriptionManager(ListUrlBuilder.MODE_SUBSCRIPTION, 7);
        assertEquals(1, manager.getSnapshot().ehCount);
        List<Runnable> historyJobs = new ArrayList<>();
        historyExecutor = historyJobs::add;
        ReflectionHelpers.callInstanceMethod(scene, "markSubscriptionOpened");
        helper.refresh();
        deliverSubscriptionPage(true, 6, 7, 5);
        historyJobs.remove(0).run();
        historyJobs.remove(0).run();

        assertEquals(Arrays.asList(7L, null, 6L, 5L), visibleIds());
        assertEquals(1, manager.getCachedSnapshot().ehCount);
        historyJobs.remove(0).run(); // Persist the displayed page and acknowledge the captured unread.
        assertEquals(1, manager.getCachedSnapshot().ehCount);
        historyJobs.remove(0).run(); // Recompute the sidebar badge from the saved database state.
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(0, manager.getCachedSnapshot().ehCount);

        assertTrue(helper.requestNextPage());
        deliverSubscriptionPage(true, 5, 4, 3);
        while (!historyJobs.isEmpty()) historyJobs.remove(0).run();
        assertEquals(Arrays.asList(7L, null, 6L, 5L, 4L, 3L), visibleIds());

        assertTrue(helper.requestNextPage());
        deliverSubscriptionPage(false, 3, 2, 1);
        while (!historyJobs.isEmpty()) historyJobs.remove(0).run();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(Arrays.asList(7L, null, 6L, 5L, 4L, 3L, 2L, 1L), visibleIds());
        assertEquals(0, manager.getCachedSnapshot().ehCount);
        assertFalse(helper.hasNextPage());
        try (SearchUpdateStore store = SearchUpdateStore.open()) {
            assertTrue(store.read(SubscriptionSearchContext.key(), "eh-subscription").exhausted);
            try (var rows = store.getReadableDatabase().rawQuery("SELECT count(*) FROM galleries WHERE posted>0", null)) {
                assertTrue(rows.moveToFirst());
                assertEquals(7, rows.getInt(0));
            }
        }
    }

    private void deliverSubscriptionPage(boolean hasNext, long... gids) {
        GalleryListParser.Result page = new GalleryListParser.Result();
        page.pages = -1;
        page.nextPage = -1;
        page.nextHref = hasNext ? "https://e-hentai.org/watched?next=" + gids[gids.length - 1] : "";
        page.galleryInfoList = galleries(gids);
        page.rawTailPosted = page.galleryInfoList.get(page.galleryInfoList.size() - 1).posted;
        ReflectionHelpers.callInstanceMethod(scene, "onGetGalleryListSuccess",
                ClassParameter.from(GalleryListParser.Result.class, page),
                ClassParameter.from(int.class, ReflectionHelpers.getField(helper, "mCurrentTaskId")));
    }

    @Test public void restoredSubscribedSearchPaginationCannotClearANewerUpdate() {
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setKeyword("restored");
        QuickSearch bookmark = builder.toQuickSearch();
        bookmark.subscribed = true;
        bookmarks.add(bookmark);
        assertRestoredPagePreservesUpdates();
    }

    @Test public void restoredEhSubscriptionPaginationCannotClearANewerUpdate() {
        builder.setMode(ListUrlBuilder.MODE_SUBSCRIPTION);
        assertRestoredPagePreservesUpdates();
    }

    private void assertRestoredPagePreservesUpdates() {
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        helper.refresh();
        deliverSubscriptionPage(true, 100, 90);
        assertEquals(List.of(100L, 90L), ids(helper.getData()));
        Bundle saved = new Bundle();
        scene.onSaveInstanceState(saved);
        ReflectionHelpers.setField(scene, "mSeenSearch", null);
        ReflectionHelpers.setField(scene, "mEhSearchSession", null);
        try (SearchUpdateStore store = SearchUpdateStore.open()) {
            String key = SearchUpdateStore.queryKey(builder);
            String scope = SubscriptionSearchContext.key();
            var check = new SearchUpdateStore.Pass(store.read(scope, key));
            var fresh = galleries(200, 100, 90, 80, 70);
            check.observe(fresh, fresh, fresh.get(4).posted, false);
            store.commit(check, false);
            var before = store.read(scope, key);
            assertEquals(java.util.Set.of(200L), before.unread());
            ReflectionHelpers.callInstanceMethod(scene, "onRestore", ClassParameter.from(Bundle.class, saved));
            builder = ReflectionHelpers.getField(scene, "mUrlBuilder");
            ReflectionHelpers.callInstanceMethod(adapter, "onSourceDataSetChanged");
            assertTrue(helper.requestNextPage());
            deliverSubscriptionPage(true, 80);
            assertTrue(helper.requestNextPage());
            deliverSubscriptionPage(false, 70);
            assertEquals(List.of(100L, 90L, 80L, 70L), ids(helper.getData()));
            var after = store.read(scope, key);
            assertEquals(before.unread(), after.unread());
            assertEquals(before.checked, after.checked);
            assertEquals(before.viewed, after.viewed);
            assertEquals(before.floor, after.floor);
            refresh(200, 100, 90);
            assertEquals(Arrays.asList(200L, null, 100L, 90L), visibleIds());
            assertTrue(store.read(scope, key).unread().isEmpty());
        }
    }

    @Test public void viewedSearchUsesPreviousMaximumAndPaginationKeepsTheBoundary() {
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setKeyword("seen-search");
        refresh(4, 3);
        assertEquals(Arrays.asList(4L, 3L), visibleIds());
        refresh(6, 4, 5, 3);
        assertEquals(Arrays.asList(6L, 5L, null, 4L, 3L), visibleIds());
        assertEquals(3, helper.getAdapterPosition(1));
        assertEquals(1, helper.getDataPosition(2));
        helper.getData().addAll(galleries(2, 1));
        ReflectionHelpers.callInstanceMethod(adapter, "onSourceItemRangeInserted",
                ClassParameter.from(int.class, 4), ClassParameter.from(int.class, 2));
        assertEquals(Arrays.asList(6L, 5L, null, 4L, 3L, 2L, 1L), visibleIds());
        layout();
        assertTrue(recycler.findViewHolderForAdapterPosition(2).itemView
                instanceof com.hippo.ehviewer.widget.GallerySectionDivider);
        android.os.Bundle saved = new android.os.Bundle();
        scene.onSaveInstanceState(saved);
        ReflectionHelpers.setField(scene, "mSeenSearch", null);
        ReflectionHelpers.callInstanceMethod(scene, "onRestore", ClassParameter.from(android.os.Bundle.class, saved));
        builder = ReflectionHelpers.getField(scene, "mUrlBuilder");
        ReflectionHelpers.callInstanceMethod(adapter, "onSourceDataSetChanged");
        assertEquals(Arrays.asList(6L, 5L, null, 4L, 3L, 2L, 1L), visibleIds());
        builder.setKeyword("different-search");
        refresh(8, 3);
        assertEquals(Arrays.asList(8L, 3L), visibleIds());
    }

    @Test public void disabledSwitchHidesSubscriptionBoundaryButStillAdvancesSubscriptionBaseline() {
        subscriptionManager(ListUrlBuilder.MODE_SUBSCRIPTION, 5);
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, false);
        ReflectionHelpers.callInstanceMethod(scene, "markSubscriptionOpened");
        refresh(5, 4);
        assertEquals(Arrays.asList(5L, 4L), visibleIds());
        try(SearchUpdateStore store=SearchUpdateStore.open()) {
            var state=store.read(SubscriptionSearchContext.key(),"eh-subscription");
            assertEquals(seen(5).minute(),state.head);assertTrue(state.viewed>0);
        }
        assertEquals("", Settings.getString("seen_gallery_searches_v2", ""));
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setKeyword("disabled-search");
        refresh(9, 5);
        assertEquals(Arrays.asList(9L, 5L), visibleIds());
        assertEquals("", Settings.getString("seen_gallery_searches_v2", ""));
    }

    @Test public void latePublishedLowerGidAppearsAboveViewedDivider() throws Exception {
        String resource = "/com/hippo/ehviewer/client/parser/GalleryListUploader.html";
        org.jsoup.nodes.Document page;
        try (java.io.InputStream input = getClass().getResourceAsStream(resource)) {
            assertNotNull(input);
            page = org.jsoup.Jsoup.parse(input, "UTF-8", "");
        }
        // Existing website fixture: publication order is the reverse of GID order.
        assertEquals("2021-08-31 22:20", page.getElementById("posted_1992853").text());
        assertEquals("2021-08-31 14:28", page.getElementById("posted_1997697").text());
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setKeyword("late-publication-characterization");
        refresh(1997697);
        assertEquals(Arrays.asList(1997697L), visibleIds());

        // Replay a later response containing that previously absent, later-published GID.
        // 1999000 is a synthetic newer control. null denotes the section divider.
        refresh(1992853, 1999000, 1997697);
        assertEquals(Arrays.asList(1992853L, 1999000L, 1997697L), ids(helper.getData()));
        assertEquals(Arrays.asList(1992853L, 1999000L, null, 1997697L), visibleIds());
    }

    @Test public void olderUnknownGalleryOutsideRetainedTimeWindowRemainsBelowDivider() {
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setKeyword("unloaded-gallery-characterization");
        refresh(110, 109);
        // GID 108 was never returned to this scene, but the maximum already covers it.
        refresh(111, 110, 109, 108);
        assertEquals(Arrays.asList(111L, null, 110L, 109L, 108L), visibleIds());
    }

    @Test public void subscribedBookmarksKeepIndependentAcknowledgementTime() {
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setKeyword("subscription-a-characterization");
        QuickSearch first = builder.toQuickSearch();
        first.subscribed = true;
        bookmarks.add(first);
        builder.setKeyword("subscription-b-characterization");
        QuickSearch second = builder.toQuickSearch();
        second.subscribed = true;
        bookmarks.add(second);
        SubscriptionUpdateManager manager = new SubscriptionUpdateManager(scene.getContext());
        ReflectionHelpers.setField(scene, "mSubscriptionUpdateManager", manager);
        builder.set(first);
        refresh(200);
        assertEquals(seen(200).minute(),com.hippo.ehviewer.client.SeenGalleryHistory.open(builder).baseline().minute());

        // A first visit to B establishes its own baseline instead of inheriting A.
        builder.set(second);
        refresh(190, 180);
        assertEquals(Arrays.asList(190L, 180L), visibleIds());
    }

    @Test public void overlappingBookmarksKeepTheirOwnViewedDividerAndGalleryOrder() {
        assertOverlappingBookmarkBoundaries(false);
    }

    @Test public void overlappingSubscribedBookmarksKeepTheirOwnViewedDividerAndGalleryOrder() {
        assertOverlappingBookmarkBoundaries(true);
    }

    private void assertOverlappingBookmarkBoundaries(boolean subscribed) {
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setKeyword("bookmark-b");
        QuickSearch second = builder.toQuickSearch();
        second.subscribed = subscribed;
        bookmarks.add(second);
        refresh(100, 90);

        builder.setKeyword("bookmark-a");
        QuickSearch first = builder.toQuickSearch();
        first.subscribed = subscribed;
        bookmarks.add(first);
        refresh(110, 100, 90);

        builder.set(second);
        refresh(120, 110, 100, 95, 90);
        // 110 was displayed under A, but is still new relative to B's own last visit.
        assertEquals(Arrays.asList(120L, 110L, 95L, null, 100L, 90L), visibleIds());
        assertEquals(Arrays.asList(120L, 110L, 100L, 95L, 90L), ids(helper.getData()));
        Bundle saved = new Bundle();
        scene.onSaveInstanceState(saved);
        ReflectionHelpers.callInstanceMethod(scene, "onRestore", ClassParameter.from(Bundle.class, saved));
        builder = ReflectionHelpers.getField(scene, "mUrlBuilder");
        ReflectionHelpers.callInstanceMethod(adapter, "onSourceDataSetChanged");
        assertEquals(Arrays.asList(120L, 110L, 95L, null, 100L, 90L), visibleIds());
        refresh(120, 110, 100, 95, 90);
        assertEquals(Arrays.asList(null, 120L, 110L, 100L, 95L, 90L), visibleIds());
    }

    @Test public void subscriptionRefreshRecomputesUpdatesAgainstPreviousPublicationState() {
        subscriptionManager(ListUrlBuilder.MODE_SUBSCRIPTION, 200);
        ReflectionHelpers.callInstanceMethod(scene, "markSubscriptionOpened");
        refresh(200, 190);
        assertEquals(Arrays.asList(200L, null, 190L), visibleIds());

        // A new successful refresh gets a new comparison snapshot before advancing it.
        refresh(210, 200, 190);
        assertEquals(Arrays.asList(210L, null, 200L, 190L), visibleIds());
    }

    @Test public void failedSubscriptionRefreshKeepsDisplayedUpdatesAndStoredPublicationState() {
        subscriptionManager(ListUrlBuilder.MODE_SUBSCRIPTION, 200);
        ReflectionHelpers.callInstanceMethod(scene, "markSubscriptionOpened");
        refresh(200, 190);
        long previous;
        try(SearchUpdateStore store=SearchUpdateStore.open()) { previous=store.read(SubscriptionSearchContext.key(),"eh-subscription").version; }
        helper.refresh();
        assertTrue(ReflectionHelpers.<Set<Long>>getField(scene, "mSubscriptionNewGids").contains(200L));
        int task = ReflectionHelpers.getField(helper, "mCurrentTaskId");
        ReflectionHelpers.callInstanceMethod(scene, "onGetGalleryListFailure",
                ClassParameter.from(Exception.class, new java.io.IOException("offline")),
                ClassParameter.from(int.class, task));
        assertTrue(ReflectionHelpers.<Set<Long>>getField(scene, "mSubscriptionNewGids").contains(200L));
        try(SearchUpdateStore store=SearchUpdateStore.open()) { assertEquals(previous,store.read(SubscriptionSearchContext.key(),"eh-subscription").version); }
    }

    @Test public void subscribedBookmarkUsesItsOwnCheckpointAndAcknowledgement() {
        Settings.putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, true);
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setKeyword("subscribed-bookmark");
        QuickSearch bookmark = builder.toQuickSearch();
        bookmark.subscribed = true;
        bookmarks.add(bookmark);
        SubscriptionUpdateManager manager = new SubscriptionUpdateManager(scene.getContext());
        ReflectionHelpers.setField(scene, "mSubscriptionUpdateManager", manager);
        refresh(100,95);
        refresh(110, 100, 95);
        assertEquals(Arrays.asList(110L, null, 100L, 95L), visibleIds());
        assertEquals(seen(110).minute(),com.hippo.ehviewer.client.SeenGalleryHistory.open(builder).baseline().minute());
        builder.setKeyword("another-search");refresh(120);builder.set(bookmark);
        refresh(125, 115, 100);
        assertEquals(Arrays.asList(125L, 115L, null, 100L), visibleIds());
    }

    private void footer() {
        content.getRefreshLayout().setFooterRefreshing(true);
        RefreshLayout.OnRefreshListener listener = ReflectionHelpers.getField(helper, "mOnRefreshListener");
        listener.onFooterRefresh();
    }

    private List<Long> visibleIds() {
        List<Long> result = new ArrayList<>();
        for (int i = 0; i < adapter.getItemCount(); i++) {
            GalleryInfo gallery = adapter.getDataAt(i);
            result.add(gallery == null ? null : gallery.gid);
        }
        return result;
    }

    private static List<Long> ids(List<GalleryInfo> galleries) {
        List<Long> result = new ArrayList<>();
        for (GalleryInfo gallery : galleries) result.add(gallery.gid);
        return result;
    }

    @Test public void defaultUpdatesWithNoHistoryShowsAllAndCanExitWithoutPreviousSnapshot() {
        setDefaultUpdates(true);
        ReflectionHelpers.setField(scene, "mPopularHistory",
                new PopularGalleryHistory(scene.getContext().getCacheDir(), Settings.getGallerySite()));
        refresh(7, 8);
        assertRendered(2);
        assertEquals(PopularGalleryHistory.UPDATES,
                (int) ReflectionHelpers.<Integer>getField(scene, "mPopularViewMode"));
        toggle(PopularGalleryHistory.UPDATES);
        assertRendered(2);
        assertEquals(PopularGalleryHistory.CURRENT,
                (int) ReflectionHelpers.<Integer>getField(scene, "mPopularViewMode"));
    }

    private void setDefaultUpdates(boolean enabled) {
        Settings.putBoolean(Settings.KEY_POPULAR_UPDATES_ONLY, enabled);
    }

    @Test public void explicitPopularModeOverridesDefaultUntilAnotherNavigation() {
        for (boolean defaultUpdates : new boolean[]{false, true}) {
            setDefaultUpdates(defaultUpdates);
            Bundle args = new Bundle();
            args.putString(GalleryListScene.KEY_ACTION, GalleryListScene.ACTION_WHATS_HOT);
            args.putBoolean(GalleryListScene.KEY_POPULAR_UPDATES_ONLY, !defaultUpdates);
            ReflectionHelpers.callInstanceMethod(scene, "handleArgs", ClassParameter.from(Bundle.class, args));
            refresh(1, 2, 3);
            assertEquals(defaultUpdates ? PopularGalleryHistory.CURRENT : PopularGalleryHistory.UPDATES,
                    (int) ReflectionHelpers.<Integer>getField(scene, "mPopularViewMode"));
            assertEquals(defaultUpdates ? Arrays.asList(1L, 2L, 3L) : Arrays.asList(3L), visibleIds());
            refresh(1, 2, 3, 4);
            assertEquals(defaultUpdates ? PopularGalleryHistory.CURRENT : PopularGalleryHistory.UPDATES,
                    (int) ReflectionHelpers.<Integer>getField(scene, "mPopularViewMode"));
            assertEquals(defaultUpdates, Settings.getPopularUpdatesOnly());

            args.remove(GalleryListScene.KEY_POPULAR_UPDATES_ONLY);
            ReflectionHelpers.callInstanceMethod(scene, "handleArgs", ClassParameter.from(Bundle.class, args));
            refresh(1, 2, 3, 4, 5);
            assertEquals(defaultUpdates ? PopularGalleryHistory.UPDATES : PopularGalleryHistory.CURRENT,
                    (int) ReflectionHelpers.<Integer>getField(scene, "mPopularViewMode"));
            // Restore a known snapshot for the next setting combination.
            refresh(1, 2);
        }
    }

    @Test public void explicitUpdatesModeStaysActiveWhenThereAreNoUpdates() {
        Bundle args = new Bundle();
        args.putString(GalleryListScene.KEY_ACTION, GalleryListScene.ACTION_WHATS_HOT);
        args.putBoolean(GalleryListScene.KEY_POPULAR_UPDATES_ONLY, true);
        ReflectionHelpers.callInstanceMethod(scene, "handleArgs", ClassParameter.from(Bundle.class, args));
        refresh(1, 2);
        assertEquals(PopularGalleryHistory.UPDATES,
                (int) ReflectionHelpers.<Integer>getField(scene, "mPopularViewMode"));
        assertTrue(visibleIds().isEmpty());
    }

    @Test public void explicitPopularModeSurvivesSavedState() {
        for (boolean updatesOnly : new boolean[]{false, true}) {
            Bundle args = new Bundle();
            args.putString(GalleryListScene.KEY_ACTION, GalleryListScene.ACTION_WHATS_HOT);
            args.putBoolean(GalleryListScene.KEY_POPULAR_UPDATES_ONLY, updatesOnly);
            ReflectionHelpers.callInstanceMethod(scene, "handleArgs", ClassParameter.from(Bundle.class, args));
            Bundle saved = new Bundle();
            scene.onSaveInstanceState(saved);
            GalleryListScene restored = new GalleryListScene();
            ReflectionHelpers.callInstanceMethod(restored, "onRestore", ClassParameter.from(Bundle.class, saved));
            assertEquals(Boolean.valueOf(updatesOnly),
                    ReflectionHelpers.<Boolean>getField(restored, "mPopularUpdatesOnlyOverride"));
        }
    }

    @Test @Config(sdk = 34)
    @org.robolectric.annotation.LooperMode(org.robolectric.annotation.LooperMode.Mode.PAUSED)
    public void updateSnapshotRefreshesOnlyMatchingBadgeAtItsCurrentPosition() {
        Settings.putString(Settings.KEY_LIST_MODE, "1");
        Settings.putString(Settings.KEY_THUMB_SIZE, "0");
        Settings.putBoolean(Settings.KEY_SHOW_THUMBNAIL_INFO_BAR, true);
        Settings.putBoolean(Settings.KEY_SHOW_THUMBNAIL_INFO_DETAILS, true);
        Settings.putBoolean(Settings.KEY_SHOW_THUMBNAIL_INFO_HIGHLIGHT, true);
        coldFailureRecord(200);
        downloadedGids.addAll(List.of(200L, 201L));
        ManualProgressExecutor jobs = new ManualProgressExecutor();
        List<GalleryInfo> data = galleries(200, 201);
        RecyclerView parent = new RecyclerView(scene.getContext());
        GalleryAdapterNew badges = new GalleryAdapterNew(LayoutInflater.from(scene.getContext()),
                scene.getContext().getResources(), parent, GalleryAdapterNew.TYPE_GRID, false, jobs, true) {
            @Override public int getItemCount() { return data.size(); }
            @Override public GalleryInfo getDataAt(int position) { return data.get(position); }
        };
        List<Integer> changed = new ArrayList<>();
        badges.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            @Override public void onItemRangeChanged(int position, int count, Object payload) {
                assertSame(GalleryVersionBadge.PAYLOAD, payload);
                assertEquals(1, count);
                changed.add(position);
            }
        });
        GalleryAdapterNew.GalleryHolder target = badges.onCreateViewHolder(parent, GalleryAdapterNew.TYPE_GRID);
        GalleryAdapterNew.GalleryHolder other = badges.onCreateViewHolder(parent, GalleryAdapterNew.TYPE_GRID);
        badges.onBindViewHolder(target, 0);
        badges.onBindViewHolder(other, 1);
        assertEquals(0f, target.thumbnailDownloaded.getRotation(), 0f);
        target.thumbnailPages.setText("Preserved reading progress");
        java.util.Collections.swap(data, 0, 1); // A pending callback must not retain an old position.
        jobs.runAll();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of(1), changed);
        badges.onBindViewHolder(target, 1, List.of(GalleryVersionBadge.PAYLOAD));
        assertEquals(180f, target.thumbnailDownloaded.getRotation(), 0f);
        assertEquals(scene.getContext().getString(R.string.gallery_updated),
                target.thumbnailDownloaded.getContentDescription());
        assertEquals(GalleryListDisplayHelper.ratingHighlightColor(3.85f,
                        ReflectionHelpers.getField(badges, "mDarkTheme")),
                target.thumbnailDownloaded.getImageTintList().getDefaultColor());
        assertEquals("Preserved reading progress", target.thumbnailPages.getText().toString());
        assertEquals(0f, other.thumbnailDownloaded.getRotation(), 0f);
        assertTrue(jobs.jobs.isEmpty());
        Settings.putBoolean(Settings.KEY_SHOW_THUMBNAIL_INFO_HIGHLIGHT, false);
        badges.onBindViewHolder(target, 1, List.of(GalleryVersionBadge.PAYLOAD));
        assertNull(target.thumbnailDownloaded.getImageTintList());
        // Recycled holders must lose the rotation when displaying an ordinary download.
        badges.onBindViewHolder(target, 0, List.of(GalleryVersionBadge.PAYLOAD));
        assertEquals(0f, target.thumbnailDownloaded.getRotation(), 0f);
        assertEquals(scene.getContext().getString(R.string.download_state_downloaded),
                target.thumbnailDownloaded.getContentDescription());
    }

    @Test public void legacyListBadgeAlsoUsesFailureRecordsAndOnlyRebindsItsIcon() {
        coldFailureRecord(200);
        downloadedGids.add(200L);
        ManualProgressExecutor jobs = new ManualProgressExecutor();
        List<GalleryInfo> data = galleries(200);
        RecyclerView parent = new RecyclerView(scene.getContext());
        GalleryAdapter badges = new GalleryAdapter(LayoutInflater.from(scene.getContext()),
                scene.getContext().getResources(), parent, GalleryAdapter.TYPE_LIST, false, jobs) {
            @Override public int getItemCount() { return data.size(); }
            @Override public GalleryInfo getDataAt(int position) { return data.get(position); }
        };
        com.hippo.ehviewer.ui.scene.GalleryHolder holder = badges.onCreateViewHolder(parent, GalleryAdapter.TYPE_LIST);
        holder.title.setText("Preserved title");
        badges.onBindViewHolder(holder, 0, List.of(GalleryVersionBadge.PAYLOAD));
        jobs.runAll();
        shadowOf(Looper.getMainLooper()).idle();
        badges.onBindViewHolder(holder, 0, List.of(GalleryVersionBadge.PAYLOAD));
        assertEquals(180f, holder.downloaded.getRotation(), 0f);
        assertEquals("Preserved title", holder.title.getText().toString());
        assertEquals(scene.getContext().getString(R.string.gallery_updated), holder.downloaded.getContentDescription());
    }

    private void coldFailureRecord(long gid) {
        com.hippo.ehviewer.download.GalleryUpdateRecordStore records =
                com.hippo.ehviewer.download.GalleryUpdateRecordStore.get(scene.getContext());
        assertTrue(records.saveFailure(com.hippo.ehviewer.download.GalleryUpdateRecord.failure(
                gid, 100, 1234, "Gallery", "Failed", new long[]{100})));
        android.util.LruCache<?, ?> snapshots = ReflectionHelpers.getField(records, "actionSnapshots");
        snapshots.evictAll();
    }

    @Test @Config(sdk = 34)
    @org.robolectric.annotation.LooperMode(org.robolectric.annotation.LooperMode.Mode.PAUSED)
    public void unrelatedGalleryReturnAndOlderCallbacksCannotOverrideReaderOrReset() {
        ManualProgressExecutor jobs = new ManualProgressExecutor();
        java.util.concurrent.atomic.AtomicInteger page = new java.util.concurrent.atomic.AtomicInteger(1);
        GalleryAdapterNew progressAdapter = new GalleryAdapterNew(LayoutInflater.from(scene.getContext()),
                scene.getContext().getResources(), recycler, GalleryAdapterNew.TYPE_GRID, false, jobs, true) {
            @Override public int getItemCount() { return 0; }
        };
        ReflectionHelpers.setField(progressAdapter, "mReadingProgress",
                new com.hippo.ehviewer.gallery.ReadingProgressCache(jobs, gid -> page.get()));
        GalleryInfo gallery = galleries(123).get(0);
        gallery.pages = 134;
        android.util.LruCache<?, ?> snapshots = ReflectionHelpers.getStaticField(
                com.hippo.ehviewer.spider.SpiderQueen.class, "sStartPages");
        com.hippo.ehviewer.spider.SpiderQueen.recordReadingProgress(gallery.gid, 1);
        GalleryAdapterNew.GalleryHolder holder = progressAdapter.onCreateViewHolder(recycler, GalleryAdapterNew.TYPE_GRID);
        holder.boundGid = gallery.gid;
        bindProgress(progressAdapter, holder, gallery);
        assertEquals("2/134", holder.thumbnailPages.getText().toString());
        // Another gallery was visited; the list rebinds without clearing progress.
        progressAdapter.notifyDataSetChanged();
        bindProgress(progressAdapter, holder, gallery);
        assertEquals("2/134", holder.thumbnailPages.getText().toString());
        jobs.runAll();
        // The old lookup's UI callback has not run yet when the reader advances.
        com.hippo.ehviewer.spider.SpiderQueen.recordReadingProgress(gallery.gid, 5);
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals("6/134", holder.thumbnailPages.getText().toString());
        bindProgress(progressAdapter, holder, gallery);
        assertEquals("6/134", holder.thumbnailPages.getText().toString());
        // Explicit reset wins over a still-fresh positive adapter cache entry.
        com.hippo.ehviewer.spider.SpiderQueen.resetReadingProgress(gallery.gid);
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals("134p", holder.thumbnailPages.getText().toString());
        snapshots.evictAll();
    }

    private void bindProgress(GalleryAdapterNew progressAdapter, GalleryAdapterNew.GalleryHolder holder, GalleryInfo gallery) {
        ReflectionHelpers.callInstanceMethod(progressAdapter, "bindPageProgress",
                ClassParameter.from(GalleryAdapterNew.GalleryHolder.class, holder),
                ClassParameter.from(TextView.class, holder.thumbnailPages),
                ClassParameter.from(GalleryInfo.class, gallery),
                ClassParameter.from(boolean.class, true), ClassParameter.from(boolean.class, false),
                ClassParameter.from(boolean.class, true));
    }

    private static class ManualProgressExecutor extends java.util.concurrent.AbstractExecutorService {
        final java.util.ArrayDeque<Runnable> jobs = new java.util.ArrayDeque<>();
        @Override public void execute(Runnable job) { jobs.add(job); }
        void runAll() { while (!jobs.isEmpty()) jobs.remove().run(); }
        @Override public void shutdown() {}
        @Override public List<Runnable> shutdownNow() { return List.of(); }
        @Override public boolean isShutdown() { return false; }
        @Override public boolean isTerminated() { return false; }
        @Override public boolean awaitTermination(long timeout, java.util.concurrent.TimeUnit unit) { return true; }
    }

    @Test @Config(sdk = 34) public void ratingSortKeepsSourceOrderAndMapsClicksAndPagePositions() {
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        refresh(1, 2, 3);
        helper.getDataAt(0).rating = 4;
        helper.getDataAt(1).rating = 2;
        helper.getDataAt(2).rating = 5;
        enableRatingSort();
        assertEquals(List.of(3L, 1L, 2L), visibleIds());
        assertEquals(List.of(1L, 2L, 3L), GalleryRatingSortTest.ids(helper.getData()));
        assertEquals(1, helper.getAdapterPosition(0));
        assertEquals(2, helper.getDataPosition(0));
        scene.captureClick = true;
        scene.onItemClick((EasyRecyclerView) recycler, null, 0, 0);
        assertEquals(3, scene.lastClickedGallery.gid);
        scene.onItemLongClick((EasyRecyclerView) recycler, null, 1, 0);
        assertEquals(1, scene.lastLongPressedGallery.gid);
        assertRendered(3);
        adapter.setType(GalleryAdapterNew.TYPE_GRID);
        layout();
        assertEquals(3, adapter.getItemCount());
        assertNotNull(recycler.findViewHolderForAdapterPosition(0).itemView.findViewById(R.id.thumb_new));
        ReflectionHelpers.callInstanceMethod(scene, "restoreRatingOrder");
        assertEquals(List.of(1L, 2L, 3L), visibleIds());
    }

    @Test public void ratingDialogDefaultKeepsFloorAndShowsCurrentSearchWithoutCommittingOnCancel() {
        prepareLocalRatingFilter();
        ReflectionHelpers.callInstanceMethod(scene, "showRatingSortDialog");
        androidx.appcompat.app.AlertDialog dialog = latestRatingDialog();
        assertEquals("2.75", ((TextView) dialog.findViewById(R.id.search_rating_value)).getText().toString());
        assertEquals(scene.getContext().getString(R.string.search_rating_current, "0.00"),
                ((TextView) dialog.findViewById(R.id.search_rating_current)).getText().toString());
        dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick();
        assertEquals(0, builder.getEffectiveMinRatingHundredths());
    }

    @Test public void bothEntryPointsShareRatingAndRestoreHiddenCandidatesWithoutHtmlRequests() {
        builder.setCategory(com.hippo.ehviewer.client.EhConfig.ALL_CATEGORY);
        ManualProgressExecutor jobs = prepareLocalRatingFilter();
        com.hippo.ehviewer.widget.SearchLayout options = new com.hippo.ehviewer.widget.SearchLayout(scene.getContext(), null);
        ReflectionHelpers.setField(scene, "mSearchLayout", options);
        applyRatingFilter(jobs, 4f);
        ListUrlBuilder submitted = new ListUrlBuilder();
        try { options.formatListUrlBuilder(submitted, ""); } catch (Exception error) { throw new AssertionError(error); }
        assertEquals(400, submitted.getEffectiveMinRatingHundredths());
        assertEquals(List.of(3L, 2L), visibleIds());
        options.setMinimumRating(350);
        ReflectionHelpers.setField(scene, "mState", GalleryListScene.STATE_SEARCH);
        scene.onApplySearch("");
        finishPopularRatingSort(jobs);
        assertEquals(350, builder.getEffectiveMinRatingHundredths());
        assertEquals(List.of(3L, 2L, 1L), visibleIds());
        assertEquals(3, helper.size());
        assertFalse(ReflectionHelpers.getField(scene, "mRestartRatingSortAfterRefresh"));
    }

    @Test public void stricterSearchUpdatesContinuationAndLoweringBeforeMorePagesStaysLocal() {
        ManualProgressExecutor jobs = prepareLocalRatingFilter();
        helper.nextHref = "https://e-hentai.org/?f_search=test&next=123";
        applyRatingFilter(jobs, 4f);
        assertEquals("123", android.net.Uri.parse(helper.nextHref).getQueryParameter("next"));
        assertEquals("4", android.net.Uri.parse(helper.nextHref).getQueryParameter("f_srdd"));
        applyRatingFilter(jobs, 3.5f);
        assertEquals("3", android.net.Uri.parse(helper.nextHref).getQueryParameter("f_srdd"));
        assertEquals(List.of(3L, 2L, 1L), visibleIds());
        assertFalse(helper.isRefreshing());
    }

    @Test public void narrowerCommittedPageRequiresRestartWhenLoweringAcrossItsCoverage() {
        ManualProgressExecutor jobs = prepareLocalRatingFilter();
        applyRatingFilter(jobs, 4f);
        helper.doGetData(ContentLayout.ContentHelper.TYPE_NEXT_PAGE_KEEP_POS, 1,
                ContentLayout.ContentHelper.REFRESH_TYPE_FOOTER);
        GalleryListParser.Result page = new GalleryListParser.Result();
        page.pages = -1; page.nextPage = -1;
        page.nextHref = "https://e-hentai.org/?next=100&f_sr=on&f_srdd=4";
        page.galleryInfoList = new ArrayList<>();
        page.ratingCandidates = new ArrayList<>(); // Empty pages still certify a restricted search range.
        page.ratingCandidateFloor = 375;
        int task = ReflectionHelpers.getField(helper, "mCurrentTaskId");
        ReflectionHelpers.callInstanceMethod(scene, "onGetGalleryListSuccess",
                ClassParameter.from(GalleryListParser.Result.class, page), ClassParameter.from(int.class, task));
        finishPopularRatingSort(jobs);
        applyRatingSearchValue(350, true);
        assertEquals(350, builder.getEffectiveMinRatingHundredths());
        assertEquals(1, helper.getShownViewIndex());
        assertTrue(ReflectionHelpers.getField(scene, "mRestartRatingSortAfterRefresh"));
        assertEquals(2, (int) ReflectionHelpers.<Integer>getField(scene, "mPendingRatingPages"));
        assertFalse(ReflectionHelpers.getField(scene, "mRatingSortMode"));
        GalleryListParser.Result restarted = new GalleryListParser.Result();
        restarted.pages = 1;
        restarted.galleryInfoList = galleries(1, 3);
        for (GalleryInfo gallery : restarted.galleryInfoList) {
            gallery.firstGid = gallery.gid;
            gallery.apiRating = gallery.rating = gallery.gid == 1 ? 3.5f : 5f;
        }
        restarted.ratingCandidates = new ArrayList<>(restarted.galleryInfoList);
        restarted.ratingCandidateFloor = 275;
        int freshTask = ReflectionHelpers.getField(helper, "mCurrentTaskId");
        ReflectionHelpers.callInstanceMethod(scene, "onGetGalleryListSuccess",
                ClassParameter.from(GalleryListParser.Result.class, restarted), ClassParameter.from(int.class, freshTask));
        finishPopularRatingSort(jobs);
        assertEquals(List.of(3L, 1L), visibleIds());
        assertFalse(ReflectionHelpers.getField(scene, "mRestartRatingSortAfterRefresh"));
    }

    @Test public void coverageAndSharedConditionSurviveSavedSceneState() {
        ManualProgressExecutor jobs = prepareLocalRatingFilter();
        applyRatingFilter(jobs, 4f);
        Bundle saved = new Bundle(); scene.onSaveInstanceState(saved);
        ReflectionHelpers.callInstanceMethod(scene, "onRestore", ClassParameter.from(Bundle.class, saved));
        applyRatingSearchValue(350, true);
        finishPopularRatingSort(jobs);
        assertEquals(List.of(3L, 2L, 1L), visibleIds());
        assertEquals(350, builder.getEffectiveMinRatingHundredths());
    }

    private void applyRatingSearchValue(int value, boolean sorted) {
        ListUrlBuilder next = new ListUrlBuilder(); next.set(builder); next.setMinRatingHundredths(value);
        ReflectionHelpers.callInstanceMethod(scene, "applyRatingSearch",
                ClassParameter.from(ListUrlBuilder.class, next), ClassParameter.from(boolean.class, sorted),
                ClassParameter.from(int.class, 0), ClassParameter.from(String.class, null));
    }

    @Test public void ratingDialogCommitsSharedSearchAndRestoreKeepsTheMinimum() {
        ManualProgressExecutor jobs = prepareLocalRatingFilter();
        builder.setMinRatingHundredths(350);
        Settings.putPersistentMinRatingHundredths(300);
        String originalSearch = builder.build();
        ReflectionHelpers.callInstanceMethod(scene, "showRatingSortDialog");
        androidx.appcompat.app.AlertDialog dialog = latestRatingDialog();
        assertEquals("3.50", ((TextView) dialog.findViewById(R.id.search_rating_value)).getText().toString());
        ((android.widget.RatingBar) dialog.findViewById(R.id.search_rating_stars))
                .getOnRatingBarChangeListener().onRatingChanged(
                        dialog.findViewById(R.id.search_rating_stars), 5f, true);
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        finishPopularRatingSort(jobs);
        assertEquals(List.of(3L), visibleIds());
        assertNotEquals(originalSearch, builder.build());
        assertEquals(500, builder.getMinRatingHundredths());
        assertEquals(300, Settings.getConfiguredPersistentMinRatingHundredths());
        assertEquals(List.of(1L, 2L, 3L), GalleryRatingSortTest.ids(helper.getData()));
        ReflectionHelpers.callInstanceMethod(scene, "showRatingSortDialog");
        latestRatingDialog().getButton(android.content.DialogInterface.BUTTON_NEUTRAL).performClick();
        jobs.runAll();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(ReflectionHelpers.getField(scene, "mRatingSortMode"));
        assertEquals(List.of(3L), visibleIds());
        assertNotEquals(originalSearch, builder.build());
        assertEquals(300, Settings.getConfiguredPersistentMinRatingHundredths());
    }

    @Test @Config(sdk = 36)
    public void emptyRatingLayoutDuringPendingScrollDoesNotKeepDetachedSpanViews() {
        ManualProgressExecutor jobs = prepareLocalRatingFilter();
        refresh(java.util.stream.LongStream.rangeClosed(1, 50).toArray());
        for (GalleryInfo gallery : helper.getData()) gallery.apiRating = gallery.rating = 4.5f;
        adapter.setType(GalleryAdapterNew.TYPE_GRID);
        assertRatingRowsRendered(50);
        StaggeredGridLayoutManager manager = (StaggeredGridLayoutManager) recycler.getLayoutManager();
        manager.scrollToPosition(0);
        builder.setMinRatingHundredths(500);
        enableRatingSort();
        assertEquals(0, adapter.getItemCount());
        // Exercise the empty pending-scroll layout directly, independently of frame scheduling.
        RecyclerView.State empty = new RecyclerView.State();
        RecyclerView.Recycler cached = ReflectionHelpers.getField(recycler, "mRecycler");
        manager.onLayoutChildren(cached, empty);
        manager.onLayoutCompleted(empty);
        assertEquals(0, recycler.getChildCount());
        Object[] spans = ReflectionHelpers.getField(manager, "mSpans");
        for (Object span : spans) {
            List<View> spanViews = ReflectionHelpers.getField(span, "mViews");
            assertTrue("Empty layout must release detached span views", spanViews.isEmpty());
        }
        applyRatingFilter(jobs, 3.5f);
        assertRatingRowsRendered(50);
    }

    @Test @Config(sdk = 36)
    public void emptyRatingProjectionCanShowResultsAgainAfterLoweringTheMinimum() {
        for (int type : new int[]{GalleryAdapterNew.TYPE_LIST, GalleryAdapterNew.TYPE_GRID}) {
            ManualProgressExecutor jobs = prepareEmptyRatingFilter(type);
            applyRatingFilter(jobs, 3.5f);
            assertEquals(GalleryRatingSortTest.ids(helper.getData()), visibleIds());
            assertRatingRowsRendered(50);
            ReflectionHelpers.callInstanceMethod(scene, "restoreRatingOrder");
        }
    }

    @Test @Config(sdk = 36)
    public void restoringOrderPreservesEmptySharedFilterAndClearingItRestoresRows() {
        for (int type : new int[]{GalleryAdapterNew.TYPE_LIST, GalleryAdapterNew.TYPE_GRID}) {
            ManualProgressExecutor jobs = prepareEmptyRatingFilter(type);
            ReflectionHelpers.callInstanceMethod(scene, "showRatingSortDialog");
            latestRatingDialog().getButton(android.content.DialogInterface.BUTTON_NEUTRAL).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(visibleIds().isEmpty());
            assertEquals(500, builder.getMinRatingHundredths());
            applyRatingFilter(jobs, 0f);
            assertEquals(GalleryRatingSortTest.ids(helper.getData()), visibleIds());
            assertRatingRowsRendered(50);
        }
    }

    @Test @Config(sdk = 36)
    public void emptyRatingProjectionDoesNotLeaveANewSearchVisuallyEmpty() {
        for (int type : new int[]{GalleryAdapterNew.TYPE_LIST, GalleryAdapterNew.TYPE_GRID}) {
            ManualProgressExecutor jobs = prepareEmptyRatingFilter(type);
            ListUrlBuilder next = new ListUrlBuilder();
            next.setKeyword("another search");
            Bundle args = new Bundle();
            args.putString(GalleryListScene.KEY_ACTION, GalleryListScene.ACTION_LIST_URL_BUILDER);
            args.putParcelable(GalleryListScene.KEY_LIST_URL_BUILDER, next);
            scene.onNewArguments(args);
            jobs.runAll();
            refresh(4, 5);
            assertEquals(List.of(4L, 5L), visibleIds());
            assertRatingRowsRendered(2);
        }
    }

    private ManualProgressExecutor prepareEmptyRatingFilter(int type) {
        ReflectionHelpers.callInstanceMethod(scene, "restoreRatingOrder");
        ReflectionHelpers.setField(scene, "mRatingSortController", null);
        ManualProgressExecutor jobs = prepareLocalRatingFilter();
        refresh(java.util.stream.LongStream.rangeClosed(1, 50).toArray());
        for (GalleryInfo gallery : helper.getData()) gallery.apiRating = gallery.rating = 4.5f;
        adapter.setType(type);
        assertRatingRowsRendered(50);
        applyRatingFilter(jobs, 5f);
        layout();
        assertEquals(0, adapter.getItemCount());
        assertEquals(0, recycler.getChildCount());
        assertEquals(50, helper.size());
        Object[] spans = ReflectionHelpers.getField(recycler.getLayoutManager(), "mSpans");
        for (Object span : spans) {
            List<View> spanViews = ReflectionHelpers.getField(span, "mViews");
            assertTrue("Empty layout must release detached span views", spanViews.isEmpty());
        }
        return jobs;
    }

    private void assertRatingRowsRendered(int count) {
        layout();
        assertEquals(count, adapter.getItemCount());
        assertEquals(0, helper.getShownViewIndex());
        assertTrue(recycler.isShown());
        assertEquals(1f, content.findViewById(R.id.content_view).getAlpha(), 0f);
        assertTrue("Recycler must attach visible gallery rows", recycler.getChildCount() > 0);
        GalleryAdapterNew.GalleryHolder holder = (GalleryAdapterNew.GalleryHolder)
                recycler.getChildViewHolder(recycler.getChildAt(0));
        assertTrue(holder.boundGid > 0);
        assertTrue(holder.itemView.getHeight() > 0);
    }

    @Test public void fullRefreshPreservesRatingFilterForTheSameSearch() {
        ManualProgressExecutor jobs = prepareLocalRatingFilter();
        applyLocalRatingFilter(jobs);
        helper.refresh();
        assertTrue(ReflectionHelpers.getField(scene, "mRatingSortMode"));
        assertEquals(500, builder.getMinRatingHundredths());
        finishRatingFilterRefresh(jobs);
    }

    @Test public void pullToRefreshPreservesRatingFilterForTheSameSearch() {
        ManualProgressExecutor jobs = prepareLocalRatingFilter();
        applyLocalRatingFilter(jobs);
        RefreshLayout.OnRefreshListener listener = ReflectionHelpers.getField(helper, "mOnRefreshListener");
        listener.onHeaderRefresh();
        assertTrue(ReflectionHelpers.getField(scene, "mRatingSortMode"));
        assertEquals(500, builder.getMinRatingHundredths());
        finishRatingFilterRefresh(jobs);
    }

    private void finishRatingFilterRefresh(ManualProgressExecutor jobs) {
        GalleryListParser.Result result = new GalleryListParser.Result();
        result.pages = 1;
        result.galleryInfoList = galleries(4, 5);
        for (GalleryInfo gallery : result.galleryInfoList) {
            gallery.apiRating = gallery.rating = gallery.gid == 4 ? 5f : 4f;
            gallery.firstGid = gallery.gid;
        }
        result.ratingCandidates = new ArrayList<>(result.galleryInfoList);
        result.ratingCandidateFloor = 475;
        int task = ReflectionHelpers.getField(helper, "mCurrentTaskId");
        ReflectionHelpers.callInstanceMethod(scene, "onGetGalleryListSuccess",
                ClassParameter.from(GalleryListParser.Result.class, result), ClassParameter.from(int.class, task));
        finishPopularRatingSort(jobs);
        assertEquals(500, builder.getMinRatingHundredths());
        assertEquals(List.of(4L), visibleIds());
        assertEquals(List.of(4L, 5L), GalleryRatingSortTest.ids(helper.getData()));
        assertEquals(500, builder.getMinRatingHundredths());
        assertEquals(0, Settings.getConfiguredPersistentMinRatingHundredths());
    }

    @Test public void newSearchDoesNotInheritRatingDialogFilterOrQueuedSortCallbacks() {
        ManualProgressExecutor jobs = prepareLocalRatingFilter();
        applyLocalRatingFilter(jobs);
        GalleryRatingSortController controller = ReflectionHelpers.callInstanceMethod(scene, "getRatingSortController");
        controller.restart(); // Leave an old sort pending when another search is opened.
        ListUrlBuilder next = new ListUrlBuilder();
        next.setKeyword("another search");
        Bundle args = new Bundle();
        args.putString(GalleryListScene.KEY_ACTION, GalleryListScene.ACTION_LIST_URL_BUILDER);
        args.putParcelable(GalleryListScene.KEY_LIST_URL_BUILDER, next);
        scene.onNewArguments(args);
        jobs.runAll();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(ReflectionHelpers.getField(scene, "mRatingSortMode"));
        assertEquals(0, builder.getMinRatingHundredths());
        assertEquals("another search", builder.getKeyword());
        assertEquals(0, builder.getMinRatingHundredths());
        assertEquals(0, Settings.getConfiguredPersistentMinRatingHundredths());
        refresh(4, 5);
        assertEquals(List.of(4L, 5L), visibleIds());
    }

    @Test public void restoringRatingFilterCannotBeReenabledByFlushedSubscriptionBatch() {
        ManualProgressExecutor jobs = prepareLocalRatingFilter();
        applyLocalRatingFilter(jobs);
        helper.doGetData(ContentLayout.ContentHelper.TYPE_NEXT_PAGE_KEEP_POS, 1,
                ContentLayout.ContentHelper.REFRESH_TYPE_FOOTER);
        int task = ReflectionHelpers.getField(helper, "mCurrentTaskId");
        BookmarkSubscriptionCoordinator coordinator = new BookmarkSubscriptionCoordinator(
                new EhClient(scene.getContext()), new BookmarkSubscriptionCoordinator.Listener() {
            @Override public void onBookmarkSubscriptionBatch(int taskId, List<GalleryInfo> data,
                    boolean hasMore, boolean refresh, boolean noSubscriptions, boolean partialFailure) {
                GalleryListParser.Result result = new GalleryListParser.Result();
                result.pages = 2;
                result.galleryInfoList = data;
                ReflectionHelpers.callInstanceMethod(scene, "onGetGalleryListSuccess",
                        ClassParameter.from(GalleryListParser.Result.class, result),
                        ClassParameter.from(int.class, taskId));
            }
            @Override public void onBookmarkSubscriptionFailure(int taskId, Exception error) {
                throw new AssertionError(error);
            }
        });
        List<GalleryInfo> pending = ReflectionHelpers.getField(coordinator, "mPendingBatch");
        GalleryInfo extra = galleries(4).get(0);
        extra.apiRating = extra.rating = 1;
        pending.add(extra);
        ReflectionHelpers.setField(coordinator, "mTaskId", task);
        ReflectionHelpers.setField(coordinator, "mLoading", true);
        ReflectionHelpers.setField(scene, "mBookmarkSubscriptionCoordinator", coordinator);
        ReflectionHelpers.callInstanceMethod(scene, "restoreRatingOrder");
        jobs.runAll();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(ReflectionHelpers.getField(scene, "mRatingSortMode"));
        assertEquals(List.of(3L), visibleIds());
        assertEquals(500, builder.getMinRatingHundredths());
    }

    private ManualProgressExecutor prepareLocalRatingFilter() {
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        builder.setMinRatingHundredths(0);
        refresh(1, 2, 3);
        for (GalleryInfo gallery : helper.getData()) {
            gallery.apiRating = gallery.rating = gallery.gid == 3 ? 5f : gallery.gid == 2 ? 4f : 3.5f;
        }
        retainRatingCandidates();
        ManualProgressExecutor jobs = new ManualProgressExecutor();
        ReflectionHelpers.setField(scene, "executorService", jobs);
        ReflectionHelpers.setField(scene, "mClient", new EhClient(scene.getContext()));
        return jobs;
    }

    private void retainRatingCandidates() {
        for (GalleryInfo gallery : helper.getData()) gallery.firstGid = gallery.gid;
        ReflectionHelpers.setField(scene, "mRetainsRatingCandidates", true);
        RatingSearchCoverage coverage = ReflectionHelpers.getField(scene, "mRatingSearchCoverage");
        coverage.restore(0);
        ReflectionHelpers.callInstanceMethod(adapter, "onSourceDataSetChanged");
    }

    private void applyLocalRatingFilter(ManualProgressExecutor jobs) {
        applyRatingFilter(jobs, 5f);
        assertEquals(List.of(3L), visibleIds());
    }

    private void applyRatingFilter(ManualProgressExecutor jobs, float rating) {
        ReflectionHelpers.callInstanceMethod(scene, "showRatingSortDialog");
        androidx.appcompat.app.AlertDialog dialog = latestRatingDialog();
        android.widget.RatingBar stars = dialog.findViewById(R.id.search_rating_stars);
        stars.getOnRatingBarChangeListener().onRatingChanged(stars, rating, true);
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        finishPopularRatingSort(jobs);
    }

    private androidx.appcompat.app.AlertDialog latestRatingDialog() {
        return (androidx.appcompat.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
    }

    @Test public void ratingSortCombinesWithDownloadedFilterAndRestoresReadDivider() {
        subscriptionManager(ListUrlBuilder.MODE_SUBSCRIPTION, 3);
        ReflectionHelpers.callInstanceMethod(scene, "markSubscriptionOpened");
        refresh(3, 2, 1);
        helper.getDataAt(0).rating = 1;
        helper.getDataAt(1).rating = 5;
        helper.getDataAt(2).rating = 4;
        enableRatingSort();
        assertEquals(List.of(2L, 1L, 3L), visibleIds());
        downloadedGids.addAll(List.of(3L, 1L));
        ReflectionHelpers.callInstanceMethod(scene, "setDownloadedOnlyMode",
                ClassParameter.from(boolean.class, true), ClassParameter.from(boolean.class, false));
        assertEquals(List.of(1L, 3L), visibleIds());
        ReflectionHelpers.callInstanceMethod(scene, "restoreRatingOrder");
        assertEquals(Arrays.asList(3L, null, 1L), visibleIds());
        assertTrue(ReflectionHelpers.getField(scene, "mDownloadedOnlyMode"));
    }

    @Test public void jumpingExitsRatingSortAndRetainsOriginalPaginationData() {
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        refresh(1, 2, 3);
        enableRatingSort();
        helper.goTo(0);
        assertFalse(ReflectionHelpers.getField(scene, "mRatingSortMode"));
        assertEquals(List.of(1L, 2L, 3L), visibleIds());
        assertEquals(R.string.gallery_rating_sort_jump_reset, scene.lastTip);
        assertEquals(1, helper.getLoadedSourcePages());
    }

    @Test public void sortedPaginationRequiresUserGestureAndRetainsDownloadModeOnExit() {
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        refresh(1, 2);
        helper.mPages = -1;
        helper.nextHref = "https://example.com/?next=1";
        enableRatingSort();
        assertFalse(helper.shouldRequestNextPageOnScroll(10));
        ReflectionHelpers.setField(scene, "mRatingBrowseGestureArmed", true);
        assertTrue(helper.shouldRequestNextPageOnScroll(10));
        helper.onNextPageRequestFromScroll();
        assertFalse(helper.shouldRequestNextPageOnScroll(10));
        ReflectionHelpers.setField(scene, "mRatingLoading", true);
        ReflectionHelpers.setField(scene, "mRatingBrowseGestureArmed", true);
        assertFalse(helper.shouldRequestNextPageOnScroll(10));
        ReflectionHelpers.setField(scene, "mRatingLoading", false);
        ReflectionHelpers.setField(scene, "mDownloadedOnlyMode", true);
        ReflectionHelpers.callInstanceMethod(scene, "restoreRatingOrder");
        assertTrue(ReflectionHelpers.getField(scene, "mDownloadedOnlyMode"));
    }

    @Test public void explicitSortReturningToTopRestoresTheHiddenMoreButton() {
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        refresh(1, 2, 3);
        View controls = LayoutInflater.from(scene.getContext()).inflate(R.layout.scene_gallery_list, null);
        FabLayout menu = controls.findViewById(R.id.fab_layout);
        menu.setExpanded(false, false);
        ReflectionHelpers.setField(scene, "mFabLayout", menu);
        ReflectionHelpers.setField(scene, "mShowActionFab", false);
        menu.getPrimaryFab().setVisibility(View.INVISIBLE);
        menu.getPrimaryFab().setScaleX(0);
        menu.getPrimaryFab().setScaleY(0);
        ReflectionHelpers.setField(scene, "mRatingSortScrollToTop", true);
        ManualProgressExecutor jobs = new ManualProgressExecutor();
        ReflectionHelpers.setField(scene, "executorService", jobs);
        GalleryRatingSortController controller = ReflectionHelpers.callInstanceMethod(scene, "getRatingSortController");
        controller.stopAndSort();
        jobs.runAll();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertTrue(ReflectionHelpers.getField(scene, "mShowActionFab"));
        assertEquals(View.VISIBLE, menu.getPrimaryFab().getVisibility());
        assertEquals(1f, menu.getPrimaryFab().getScaleX(), 0f);
    }

    @Test public void ratingRangeShrinksTwentyPagesAndReusesThemWhenExpanded() {
        cacheRatingPages(20);
        ManualProgressExecutor jobs = new ManualProgressExecutor();
        ReflectionHelpers.setField(scene, "executorService", jobs);
        GalleryRatingSortController controller = ReflectionHelpers.callInstanceMethod(scene, "getRatingSortController");
        int task = ReflectionHelpers.getField(helper, "mCurrentTaskId");
        sortRange(controller, jobs, 20, null);
        assertEquals(20, adapter.getItemCount());
        assertEquals(20L, adapter.getDataAt(0).gid);
        sortRange(controller, jobs, 10, null);
        assertEquals(List.of(10L, 9L, 8L, 7L, 6L, 5L, 4L, 3L, 2L, 1L), visibleIds());
        assertEquals(20, helper.size());
        assertEquals(20, helper.getLoadedSourcePages());
        sortRange(controller, jobs, 20, null);
        assertEquals(20, adapter.getItemCount());
        assertEquals(20L, adapter.getDataAt(0).gid);
        assertEquals(task, (int) ReflectionHelpers.<Integer>getField(helper, "mCurrentTaskId"));
        ReflectionHelpers.callInstanceMethod(scene, "restoreRatingOrder");
        assertEquals(1L, adapter.getDataAt(0).gid);
        assertEquals(20, adapter.getItemCount());
    }

    @Test public void ratingMonthRangeUsesCachedRawPageBoundariesAndKeepsTheWholeBoundaryPage() {
        cacheRatingPages(4);
        // A gallery's publication date may differ from its list order (for example an update).
        helper.getDataAtEx(0).posted = "1970-01-01 00:00";
        ManualProgressExecutor jobs = new ManualProgressExecutor();
        ReflectionHelpers.setField(scene, "executorService", jobs);
        GalleryRatingSortController controller = ReflectionHelpers.callInstanceMethod(scene, "getRatingSortController");
        int task = ReflectionHelpers.getField(helper, "mCurrentTaskId");
        sortRange(controller, jobs, 0, "2026-09-06 00:00");
        assertEquals(List.of(4L, 3L, 2L, 1L), visibleIds());
        sortRange(controller, jobs, 0, "2026-10-06 00:00");
        assertEquals(List.of(3L, 2L, 1L), visibleIds());
        controller.restart();
        jobs.runAll();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of(3L, 2L, 1L), visibleIds());
        sortRange(controller, jobs, 0, "2026-09-06 00:00");
        assertEquals(List.of(4L, 3L, 2L, 1L), visibleIds());
        assertEquals(task, (int) ReflectionHelpers.<Integer>getField(helper, "mCurrentTaskId"));
    }

    @Test public void ratingRangeCountsEmptyFilteredPagesAndPreservesDownloadIntersection() {
        cacheRatingPages(3);
        // Removing a row leaves its original source page represented by an empty divider.
        helper.removeAt(1);
        assertEquals(List.of(1L), GalleryRatingSortTest.ids(helper.getLoadedRangeData(2, null)));
        ManualProgressExecutor jobs = new ManualProgressExecutor();
        ReflectionHelpers.setField(scene, "executorService", jobs);
        GalleryRatingSortController controller = ReflectionHelpers.callInstanceMethod(scene, "getRatingSortController");
        sortRange(controller, jobs, 1, null);
        downloadedGids.addAll(List.of(1L, 3L));
        ReflectionHelpers.callInstanceMethod(scene, "setDownloadedOnlyMode",
                ClassParameter.from(boolean.class, true), ClassParameter.from(boolean.class, false));
        assertEquals(List.of(1L), visibleIds());
        sortRange(controller, jobs, 3, null);
        assertEquals(List.of(3L, 1L), visibleIds());
    }

    @Test public void ratingRangeSurvivesSceneStateRestoration() {
        cacheRatingPages(3);
        ManualProgressExecutor jobs = new ManualProgressExecutor();
        ReflectionHelpers.setField(scene, "executorService", jobs);
        GalleryRatingSortController controller = ReflectionHelpers.callInstanceMethod(scene, "getRatingSortController");
        sortRange(controller, jobs, 1, null);
        Bundle saved = new Bundle();
        scene.onSaveInstanceState(saved);
        ReflectionHelpers.setField(scene, "mRatingSortController", null);
        ReflectionHelpers.callInstanceMethod(scene, "onRestore", ClassParameter.from(Bundle.class, saved));
        controller = ReflectionHelpers.callInstanceMethod(scene, "getRatingSortController");
        controller.stopAndSort();
        jobs.runAll();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of(1L), visibleIds());
        assertEquals(3, helper.size());
    }

    @Test public void popularRatingFabSortsImmediatelyAndRestoresWithoutDialogs() {
        setDefaultUpdates(false);
        refresh(2, 3, 4);
        ManualProgressExecutor jobs = preparePopularRatingSort();
        android.app.Dialog previousDialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        clickRatingFab();
        assertTrue(ReflectionHelpers.getField(scene, "mRatingLoading"));
        assertEquals(1, jobs.jobs.size());
        clickRatingFab(); // A second tap while sorting must not start another operation.
        assertEquals(1, jobs.jobs.size());
        finishPopularRatingSort(jobs);
        assertEquals(List.of(2L, 4L, 3L), visibleIds());
        assertEquals(List.of(2L, 3L, 4L), ids(helper.getData()));
        assertSame(previousDialog, org.robolectric.shadows.ShadowDialog.getLatestDialog());
        assertNull(ReflectionHelpers.getField(scene, "mRatingProgressDialog"));

        clickRatingFab();
        assertFalse(ReflectionHelpers.getField(scene, "mRatingSortMode"));
        assertEquals(List.of(2L, 3L, 4L), visibleIds());
        assertSame(previousDialog, org.robolectric.shadows.ShadowDialog.getLatestDialog());
    }

    @Test public void directPopularSortRespectsUpdatesModeSwitchesAndRepeatedExpansion() {
        setDefaultUpdates(true);
        refresh(2, 3, 4);
        ManualProgressExecutor jobs = preparePopularRatingSort();
        clickRatingFab();
        finishPopularRatingSort(jobs);
        assertEquals(List.of(4L, 3L), visibleIds());
        assertEquals(PopularGalleryHistory.UPDATES,
                (int) ReflectionHelpers.<Integer>getField(scene, "mPopularViewMode"));
        assertFalse(ReflectionHelpers.getField(scene, "mPopularRepeatedExpanded"));

        toggle(PopularGalleryHistory.UPDATES);
        finishPopularRatingSort(jobs);
        assertEquals(List.of(2L, 4L, 3L), visibleIds());
        toggle(PopularGalleryHistory.PREVIOUS);
        finishPopularRatingSort(jobs);
        assertEquals(List.of(2L, 1L), visibleIds());
        toggle(PopularGalleryHistory.UPDATES);
        finishPopularRatingSort(jobs);
        assertEquals(List.of(4L, 3L), visibleIds());
        footer();
        finishPopularRatingSort(jobs);
        assertEquals(List.of(2L, 4L, 3L), visibleIds());

        clickRatingFab();
        assertEquals(Arrays.asList(3L, 4L, null, 2L), visibleIds());
        assertEquals(PopularGalleryHistory.UPDATES,
                (int) ReflectionHelpers.<Integer>getField(scene, "mPopularViewMode"));
        assertTrue(Settings.getPopularUpdatesOnly());
    }

    @Test public void popularSortIgnoresClicksBeforeTheSnapshotIsReadyOrDuringRefresh() {
        ManualProgressExecutor jobs = preparePopularRatingSort();
        ReflectionHelpers.setField(scene, "mPopularResponseReady", false);
        clickRatingFab();
        assertTrue(jobs.jobs.isEmpty());
        ReflectionHelpers.setField(scene, "mPopularResponseReady", true);
        ReflectionHelpers.setField(scene, "mPopularRequestInFlight", true);
        clickRatingFab();
        assertTrue(jobs.jobs.isEmpty());
        assertFalse(ReflectionHelpers.getField(scene, "mRatingSortMode"));
        assertNull(ReflectionHelpers.getField(scene, "mRatingProgressDialog"));
    }

    private ManualProgressExecutor preparePopularRatingSort() {
        PopularGalleryHistory history = ReflectionHelpers.getField(scene, "mPopularHistory");
        for (int mode : new int[]{PopularGalleryHistory.CURRENT, PopularGalleryHistory.PREVIOUS}) {
            for (GalleryInfo gallery : history.galleries(mode)) {
                gallery.apiRating = gallery.rating = gallery.gid == 2 ? 5f : gallery.gid == 4 ? 4f : 2f;
            }
        }
        ManualProgressExecutor jobs = new ManualProgressExecutor();
        ReflectionHelpers.setField(scene, "executorService", jobs);
        ReflectionHelpers.setField(scene, "mClient", new EhClient(scene.getContext()));
        return jobs;
    }

    @Test public void rangeFabAppearsAboveDownloadAndFillsSelectedEndpoints() {
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        refresh(1, 2, 3, 4, 5);
        FabLayout menu = prepareRangeMenu();
        FloatingActionButton range = menu.findViewById(R.id.multi_select_range_fab);
        assertEquals(View.GONE, range.getVisibility());
        menu.findViewById(R.id.multi_select_fab).performClick();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertEquals(View.VISIBLE, range.getVisibility());
        menu.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY));
        menu.layout(0, 0, 600, 1000);
        assertTrue(range.getBottom() <= menu.findViewById(R.id.multi_select_download_fab).getTop());
        scene.onItemClick(null, adapter.getDataAt(1));
        scene.onItemClick(null, adapter.getDataAt(3));
        range.performClick();
        assertEquals(Set.of(2L, 3L, 4L), ReflectionHelpers.getField(scene, "mSelectedGids"));
        menu.findViewById(R.id.multi_select_fab).performClick();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertEquals(View.GONE, range.getVisibility());
    }

    @Test public void rangeUsesFilteredDisplayOrderAndAcceptsReverseEndpoints() {
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        refresh(1, 2, 3, 4, 5, 6);
        downloadedGids.addAll(List.of(1L, 3L, 5L, 6L));
        ReflectionHelpers.callInstanceMethod(scene, "setDownloadedOnlyMode",
                ClassParameter.from(boolean.class, true), ClassParameter.from(boolean.class, false));
        FabLayout menu = prepareRangeMenu();
        menu.findViewById(R.id.multi_select_fab).performClick();
        menu.findViewById(R.id.multi_select_range_fab).performClick();
        scene.onItemClick(null, adapter.getDataAt(3));
        scene.onItemClick(null, adapter.getDataAt(1));
        assertEquals(Set.of(3L, 5L, 6L), ReflectionHelpers.getField(scene, "mSelectedGids"));
    }

    private FabLayout prepareRangeMenu() {
        View controls = LayoutInflater.from(scene.getContext()).inflate(R.layout.scene_gallery_list, null);
        Robolectric.buildActivity(Activity.class).setup().get().setContentView(controls);
        FabLayout menu = controls.findViewById(R.id.fab_layout);
        menu.setExpanded(false, false);
        menu.setOnClickFabListener(scene);
        ReflectionHelpers.setField(scene, "mFabLayout", menu);
        ReflectionHelpers.setField(scene, "mMultiSelectFab", controls.findViewById(R.id.multi_select_fab));
        menu.setExpanded(true, false);
        return menu;
    }

    @Test public void rangeSelectionSkipsTheGallerySectionDivider() {
        refresh(2, 3, 4);
        toggle(PopularGalleryHistory.UPDATES);
        ReflectionHelpers.setField(scene, "mPopularRepeatedExpanded", true);
        ReflectionHelpers.callInstanceMethod(scene, "updatePopularProjection");
        assertEquals(Arrays.asList(3L, 4L, null, 2L), visibleIds());
        FabLayout menu = prepareRangeMenu();
        menu.findViewById(R.id.multi_select_fab).performClick();
        scene.onItemClick(null, adapter.getDataAt(0));
        scene.onItemClick(null, adapter.getDataAt(3));
        menu.findViewById(R.id.multi_select_range_fab).performClick();
        assertEquals(Set.of(2L, 3L, 4L), ReflectionHelpers.getField(scene, "mSelectedGids"));
    }

    private void clickRatingFab() {
        View controls = LayoutInflater.from(scene.getContext()).inflate(R.layout.scene_gallery_list, null);
        scene.onClickSecondaryFab(controls.findViewById(R.id.fab_layout),
                controls.findViewById(R.id.rating_sort_fab), 11);
    }

    private void finishPopularRatingSort(ManualProgressExecutor jobs) {
        jobs.runAll();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(ReflectionHelpers.getField(scene, "mRatingLoading"));
        assertTrue(ReflectionHelpers.getField(scene, "mRatingSortMode"));
    }

    @Test public void ratingPageRangeRemainsAvailableWhenAllPagesAreAlreadyLoaded() {
        cacheRatingPages(3);
        ManualProgressExecutor jobs = new ManualProgressExecutor();
        ReflectionHelpers.setField(scene, "executorService", jobs);
        ReflectionHelpers.setField(scene, "mClient", new EhClient(scene.getContext()));
        GalleryRatingSortController controller = ReflectionHelpers.callInstanceMethod(scene, "getRatingSortController");
        sortRange(controller, jobs, 1, null);
        assertFalse(helper.hasNextPage());
        ReflectionHelpers.callInstanceMethod(scene, "onRatingSortClick");
        androidx.appcompat.app.AlertDialog dialog = (androidx.appcompat.app.AlertDialog)
                org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertTrue(dialog.findViewById(R.id.rating_sort_pages).isEnabled());
        assertEquals("1", ((TextView) dialog.findViewById(R.id.rating_sort_page_count)).getText().toString());
        assertEquals(R.id.rating_sort_pages, ((android.widget.RadioGroup)
                dialog.findViewById(R.id.rating_sort_range)).getCheckedRadioButtonId());
        dialog.dismiss();
    }

    @Test public void ratingDialogStepsBothRangesWithoutChangingSelectionAndKeepsValuesInBounds() {
        cacheRatingPages(1);
        ReflectionHelpers.setField(scene, "mClient", new EhClient(scene.getContext()));
        ReflectionHelpers.callInstanceMethod(scene, "showRatingSortDialog");
        androidx.appcompat.app.AlertDialog dialog = latestRatingDialog();
        EditText pages = dialog.findViewById(R.id.rating_sort_page_count);
        View pageDecrease = dialog.findViewById(R.id.rating_sort_page_decrease);
        View pageIncrease = dialog.findViewById(R.id.rating_sort_page_increase);
        EditText months = dialog.findViewById(R.id.rating_sort_month_count);
        View monthDecrease = dialog.findViewById(R.id.rating_sort_month_decrease);
        View monthIncrease = dialog.findViewById(R.id.rating_sort_month_increase);
        android.widget.RadioGroup range = dialog.findViewById(R.id.rating_sort_range);
        assertFalse(pages.isEnabled());
        assertFalse(months.isEnabled());
        assertTrue(pageIncrease.isEnabled());
        assertTrue(monthIncrease.isEnabled());
        pageIncrease.performClick();
        monthIncrease.performClick();
        assertEquals("7", pages.getText().toString());
        assertEquals("2", months.getText().toString());
        assertEquals(R.id.rating_sort_loaded, range.getCheckedRadioButtonId());

        dialog.findViewById(R.id.rating_sort_pages).performClick();
        assertTrue(pages.isEnabled());
        assertTrue(pageDecrease.isEnabled());
        assertTrue(pageIncrease.isEnabled());
        pages.setText("198");
        pageIncrease.performClick();
        assertEquals("199", pages.getText().toString());
        pageIncrease.performClick();
        pageIncrease.performClick();
        assertEquals("200", pages.getText().toString());

        dialog.findViewById(R.id.rating_sort_months).performClick();
        assertFalse(pages.isEnabled());
        assertTrue(pageDecrease.isEnabled());
        pageDecrease.performClick();
        assertEquals("199", pages.getText().toString());
        assertEquals(R.id.rating_sort_months, range.getCheckedRadioButtonId());
        assertTrue(months.isEnabled());
        assertTrue(monthDecrease.isEnabled());
        assertTrue(monthIncrease.isEnabled());
        monthDecrease.performClick();
        assertEquals("1", months.getText().toString());
        months.setText("240");
        monthIncrease.performClick();
        assertEquals("240", months.getText().toString());
        monthDecrease.performClick();
        assertEquals("239", months.getText().toString());
        months.setText("");
        monthIncrease.performClick();
        assertEquals("1", months.getText().toString());
        dialog.dismiss();
    }

    private void cacheRatingPages(int count) {
        builder.setMode(ListUrlBuilder.MODE_NORMAL);
        for (int page = 1; page <= count; page++) {
            helper.doGetData(page == 1 ? ContentLayout.ContentHelper.TYPE_REFRESH
                            : ContentLayout.ContentHelper.TYPE_NEXT_PAGE_KEEP_POS, page - 1,
                    ContentLayout.ContentHelper.REFRESH_TYPE_FOOTER);
            GalleryListParser.Result result = new GalleryListParser.Result();
            result.pages = count;
            result.galleryInfoList = galleries(page);
            result.galleryInfoList.get(0).apiRating = result.galleryInfoList.get(0).rating = page / 5f;
            result.rawTailPosted = switch (page) {
                case 1 -> "2026-11-05 00:00";
                case 2 -> "2026-10-20 00:00";
                case 3 -> "2026-10-01 00:00";
                default -> "2026-09-01 00:00";
            };
            helper.onGetPageData(ReflectionHelpers.getField(helper, "mCurrentTaskId"), result, result.galleryInfoList);
        }
    }

    private void sortRange(GalleryRatingSortController controller, ManualProgressExecutor jobs, int pages, String cutoff) {
        controller.start(pages, cutoff);
        jobs.runAll();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(controller.isActive());
    }

    private void enableRatingSort() {
        List<GalleryInfo> order = ReflectionHelpers.getField(scene, "mRatingOrder");
        order.clear();
        order.addAll(GalleryRatingSort.sort(GalleryRatingSort.snapshot(helper.getData())));
        ReflectionHelpers.setField(scene, "mRatingSortMode", true);
        ReflectionHelpers.callInstanceMethod(adapter, "onSourceDataSetChanged");
    }

    private void refresh(long... gids) {
        helper.refresh();
        GalleryListParser.Result result = new GalleryListParser.Result();
        result.galleryInfoList = galleries(gids);
        if (ReflectionHelpers.<Boolean>getField(scene, "mRetainsRatingCandidates")) {
            result.ratingCandidates = new ArrayList<>(result.galleryInfoList);
            result.ratingCandidateFloor = 0;
            for (GalleryInfo gallery : result.ratingCandidates) gallery.firstGid = gallery.gid;
        }
        result.pages = 1;
        int task = ReflectionHelpers.getField(helper, "mCurrentTaskId");
        ReflectionHelpers.callInstanceMethod(scene, "onGetGalleryListSuccess",
                ClassParameter.from(GalleryListParser.Result.class, result), ClassParameter.from(int.class, task));
    }

    private void toggle(int mode) {
        ReflectionHelpers.callInstanceMethod(scene, "togglePopularView", ClassParameter.from(int.class, mode));
    }

    private void layout() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        content.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, 1080, 1920);
    }

    private void assertRendered(int count) {
        layout();
        assertEquals(count, adapter.getItemCount());
        assertEquals(0, helper.getShownViewIndex());
        assertTrue(recycler.isShown());
        assertEquals(1f, content.findViewById(R.id.content_view).getAlpha(), 0f);
        assertTrue("Recycler must attach visible gallery rows", recycler.getChildCount() > 0);
        TextView title = recycler.getChildAt(0).findViewById(R.id.title);
        assertFalse(title.getText().toString().isEmpty());
    }

    private static GallerySeenState seen(long... gids) {
        return GallerySeenState.empty().observe(galleries(gids));
    }

    private static List<GalleryInfo> galleries(long... gids) {
        List<GalleryInfo> result = new ArrayList<>();
        for (long gid : gids) {
            GalleryInfo gallery = new GalleryInfo();
            gallery.gid = gid;
            gallery.posted = com.hippo.ehviewer.client.parser.ParserUtils.formatPostedDate(
                    1767225600000L + gid * 60000L);
            if (gid == 1992853) gallery.posted = "2021-08-31 22:20";
            if (gid == 1997697) gallery.posted = "2021-08-31 14:28";
            if (gid == 1999000) gallery.posted = "2021-08-31 23:00";
            gallery.token = "token" + gid;
            gallery.title = "Gallery " + gid;
            gallery.thumb = "https://example.com/" + gid;
            result.add(gallery);
        }
        return result;
    }

    private static class TestScene extends GalleryListScene {
        private final Context context;
        int lastTip;
        int originalLongPresses;
        GalleryInfo lastLongPressedGallery;
        GalleryInfo lastClickedGallery;
        boolean captureClick;
        TestScene(Context context) { this.context = context; }
        @Override public Context getContext() { return context; }
        @Override public Context getEHContext() { return context; }
        @Override public void showTip(int id, int length) { lastTip = id; }
        @Override public boolean onItemClick(View view, GalleryInfo gallery) {
            if (!captureClick) return super.onItemClick(view, gallery);
            lastClickedGallery = gallery;
            return true;
        }
        @Override public boolean onItemLongClick(GalleryInfo gallery, View view) {
            originalLongPresses++;
            lastLongPressedGallery = gallery;
            return true;
        }
    }

    @Implements(EhClient.class)
    public static class ClientShadow {
        @Implementation protected void __constructor__(Context context) {}
        @Implementation protected void execute(com.hippo.ehviewer.client.EhRequest request) {
            throw new AssertionError("Cached range changes must not request the network");
        }
    }

    @Implements(EhApplication.class)
    public static class AppShadow extends org.robolectric.shadows.ShadowApplication {
        @Implementation protected static EhClient getEhClient(Context context) { return null; }
        @Implementation protected static ExecutorService getExecutorService(Context context) { return null; }
        @Implementation protected static Executor getSearchHistoryExecutor() { return historyExecutor; }
        @Implementation protected static DownloadManager getDownloadManager(Context context) { return downloads; }
        @Implementation protected static FavouriteStatusRouter getFavouriteStatusRouter() { return router; }
        @Implementation protected static Conaco<Image> getConaco(Context context) { return null; }
    }
    @Implements(SubscriptionSearchContext.class)
    public static class ContextShadow {
        @Implementation protected static String key() { return "account/site-"+Settings.getGallerySite(); }
    }
    @Implements(EhDB.class)
    public static class DbShadow {
        @Implementation protected static List<QuickSearch> getAllQuickSearch() { return bookmarks; }
        @Implementation protected static List<QuickSearch> getSubscribedQuickSearch() { return bookmarks.stream().filter(q->q.subscribed).toList(); }
    }
    @Implements(DownloadManager.class)
    public static class DownloadShadow {
        @Implementation protected boolean containDownloadInfo(long gid) { return downloadedGids.contains(gid); }
        @Implementation protected boolean hasOlderGalleryVersion(long firstGid, long gid) { return false; }
    }
    @Implements(LoadImageViewNew.class)
    public static class ImageShadow extends org.robolectric.shadows.ShadowView {
        @Implementation protected void load(String key, String url, boolean network) {}
        @Implementation protected void unload() {}
    }
}
