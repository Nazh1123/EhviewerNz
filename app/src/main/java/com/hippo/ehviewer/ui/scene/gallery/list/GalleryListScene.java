/*
 * Copyright 2016 Hippo Seven
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.hippo.ehviewer.ui.scene.gallery.list;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.style.ImageSpan;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupWindow;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.IntDef;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;
import androidx.viewpager.widget.ViewPager;

import com.github.amlcurran.showcaseview.ShowcaseView;
import com.github.amlcurran.showcaseview.SimpleShowcaseEventListener;
import com.github.amlcurran.showcaseview.targets.PointTarget;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import androidx.appcompat.widget.TooltipCompat;
import com.hippo.android.resource.AttrResources;
import com.hippo.app.CheckBoxDialogBuilder;
import com.hippo.app.EditTextDialogBuilder;
import com.hippo.drawable.AddDeleteDrawable;
import com.hippo.drawable.DrawerArrowDrawable;
import com.hippo.drawable.GalleryCountDrawable;
import com.hippo.drawerlayout.DrawerLayout;
import com.hippo.easyrecyclerview.EasyRecyclerView;
import com.hippo.easyrecyclerview.FastScroller;
import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.EhDB;
import com.hippo.ehviewer.FavouriteStatusRouter;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.widget.HoldThumbnailPreview;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.widget.GalleryListActions;
import com.hippo.ehviewer.gallery.ReadingHistory;
import com.hippo.ehviewer.callBack.SubscriptionCallback;
import com.hippo.ehviewer.client.EhCacheKeyFactory;
import com.hippo.ehviewer.client.EhClient;
import com.hippo.ehviewer.client.EhRequest;
import com.hippo.ehviewer.client.GalleryListRequestPipeline;
import com.hippo.ehviewer.client.SubscriptionUpdateManager;
import com.hippo.ehviewer.client.SubscriptionSearchContext;
import com.hippo.ehviewer.client.YesterdayTopListReadState;
import com.hippo.ehviewer.client.SearchRating;
import com.hippo.ehviewer.client.SubscriptionGallerySnapshot;
import com.hippo.ehviewer.client.SubscriptionDisplaySnapshot;
import com.hippo.ehviewer.client.SeenGalleryHistory;
import com.hippo.ehviewer.client.SearchUpdateSession;
import com.hippo.ehviewer.client.SearchUpdateStore;
import com.hippo.ehviewer.client.GallerySeenProjection;
import com.hippo.ehviewer.client.GallerySeenState;
import com.hippo.ehviewer.client.EhTagDatabase;
import com.hippo.ehviewer.client.EhUrl;
import com.hippo.ehviewer.client.EhUtils;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.client.data.ListUrlBuilder;
import com.hippo.ehviewer.client.data.userTag.UserTag;
import com.hippo.ehviewer.client.data.userTag.UserTagList;
import com.hippo.ehviewer.client.exception.EhException;
import com.hippo.ehviewer.client.parser.GalleryDetailUrlParser;
import com.hippo.ehviewer.client.parser.GalleryListParser;
import com.hippo.ehviewer.client.parser.GalleryPageUrlParser;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.dao.QuickSearch;
import com.hippo.ehviewer.download.DownloadManager;
import com.hippo.ehviewer.download.DownloadService;
import com.hippo.ehviewer.event.SomethingNeedRefresh;
import com.hippo.ehviewer.ui.CommonOperations;
import com.hippo.ehviewer.ui.GalleryRangeSelection;
import com.hippo.ehviewer.ui.WatchLaterOperations;
import com.hippo.ehviewer.ui.DownloadRemovalDialog;
import com.hippo.ehviewer.ui.GalleryActivity;
import com.hippo.ehviewer.ui.MainActivity;
import com.hippo.ehviewer.ui.TagSelectorActivity;
import com.hippo.ehviewer.ui.dialog.SelectItemWithIconAdapter;
import com.hippo.ehviewer.ui.scene.BaseScene;
import com.hippo.ehviewer.ui.scene.EhCallback;
import com.hippo.ehviewer.ui.scene.ProgressScene;
import com.hippo.ehviewer.ui.scene.gallery.detail.GalleryDetailScene;
import com.hippo.ehviewer.util.TagTranslationUtil;
import com.hippo.ehviewer.widget.GalleryInfoContentHelper;
import com.hippo.ehviewer.widget.JumpDateSelector;
import com.hippo.ehviewer.widget.SearchBar;
import com.hippo.ehviewer.widget.SearchLayout;
import com.hippo.ehviewer.widget.RatingFilterControl;
import com.hippo.ehviewer.ui.dialog.DialogActionLayout;
import com.hippo.lib.yorozuya.AnimationUtils;
import com.hippo.lib.yorozuya.AssertUtils;
import com.hippo.lib.yorozuya.MathUtils;
import com.hippo.lib.yorozuya.SimpleAnimatorListener;
import com.hippo.lib.yorozuya.StringUtils;
import com.hippo.lib.yorozuya.ViewUtils;
import com.hippo.lib.yorozuya.collect.LongList;
import com.hippo.refreshlayout.RefreshLayout;
import com.hippo.ripple.Ripple;
import com.hippo.scene.Announcer;
import com.hippo.scene.SceneFragment;
import com.hippo.util.AppHelper;
import com.hippo.util.DrawableManager;
import com.hippo.view.ViewTransition;
import com.hippo.widget.ContentLayout;
import com.hippo.widget.FabLayout;
import com.hippo.widget.LoadImageViewNew;
import com.hippo.widget.SearchBarMover;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.io.File;
import java.time.ZonedDateTime;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class GalleryListScene extends BaseScene
        implements EasyRecyclerView.OnItemClickListener, EasyRecyclerView.OnItemLongClickListener,
        SearchBar.Helper, SearchBar.OnStateChangeListener, FastScroller.OnDragHandlerListener,
        SearchLayout.Helper, SearchBarMover.Helper, View.OnClickListener, FabLayout.OnClickFabListener,
        FabLayout.OnExpandListener, SubscriptionCallback,
        BookmarkSubscriptionCoordinator.Listener {

    private static final String TAG = "GalleryListScene";
    private final HoldThumbnailPreview mThumbnailPreview = new HoldThumbnailPreview();

    @IntDef({STATE_NORMAL, STATE_SIMPLE_SEARCH, STATE_SEARCH, STATE_SEARCH_SHOW_LIST})
    @Retention(RetentionPolicy.SOURCE)
    private @interface State {
    }

    private static final int BACK_PRESSED_INTERVAL = 2000;
    private static final long QUICK_DOWNLOAD_NOTICE_DURATION_MS = 3500L;
    private static final long QUICK_DOWNLOAD_NOTICE_ENTER_DURATION_MS = 300L;
    private static final long QUICK_DOWNLOAD_NOTICE_REPEAT_DURATION_MS = 320L;
    private static final long QUICK_DOWNLOAD_NOTICE_EXIT_DURATION_MS = 200L;

    public final static int REQUEST_CODE_SELECT_IMAGE = 0;

    public final static String KEY_ACTION = "action";
    public final static String ACTION_HOMEPAGE = "action_homepage";
    public final static String ACTION_SUBSCRIPTION = "action_subscription";
    public final static String ACTION_BOOKMARK_SUBSCRIPTION = "action_bookmark_subscription";
    public final static String ACTION_GLOBAL_SUBSCRIPTION = "action_global_subscription";
    public final static String KEY_SUBSCRIPTION_REUSE_POLICY = "subscription_reuse_policy";
    public static final int SUBSCRIPTION_REUSE_AVAILABLE = 0;
    public static final int SUBSCRIPTION_REUSE_RECENT = 1;
    public static final int SUBSCRIPTION_FORCE_REFRESH = 2;
    public final static String ACTION_WHATS_HOT = "action_whats_hot";
    public final static String ACTION_TOP_LIST = "action_top_list";
    public final static String ACTION_LIST_URL_BUILDER = "action_list_url_builder";

    public final static String KEY_LIST_URL_BUILDER = "list_url_builder";
    public final static String KEY_HAS_FIRST_REFRESH = "has_first_refresh";
    public final static String KEY_STATE = "state";
    private static final String KEY_MULTI_SELECT_MODE = "multi_select_mode";
    private static final String KEY_SELECTED_GIDS = "selected_gids";
    private static final String KEY_DOWNLOADED_ONLY_MODE = "downloaded_only_mode";
    private static final String KEY_RATING_SORT_MODE = "rating_sort_mode";
    private static final String KEY_POPULAR_VIEW_MODE = "popular_view_mode";
    public static final String KEY_POPULAR_UPDATES_ONLY = "popular_updates_only";
    private static final String KEY_POPULAR_REPEATED_EXPANDED = "popular_repeated_expanded";
    private static final String KEY_SUBSCRIPTION_NEW_GIDS = "subscription_new_gids";

    final static int STATE_NORMAL = 0;
    final static int STATE_SIMPLE_SEARCH = 1;
    final static int STATE_SEARCH = 2;
    // Keep advanced criteria active while hiding the options panel to show suggestions.
    final static int STATE_SEARCH_SHOW_LIST = 3;

    private static final int FAB_MULTI_SELECT_RANGE = 0;
    private static final int FAB_MULTI_SELECT_DOWNLOAD = 1;
    private static final int FAB_MULTI_SELECT_DELETE = 2;
    private static final int FAB_MULTI_SELECT_WATCH_LATER = 3;
    private static final int FAB_MULTI_SELECT = 4;
    private static final int FAB_TAG_FILTER = 5;
    private static final int FAB_GO_TO = 6;
    private static final int FAB_REFRESH = 7;
    private static final int FAB_RANDOM = 8;
    private static final int FAB_DOWNLOADED_ONLY = 9;
    private static final int FAB_POPULAR_UPDATES = 10;
    private static final int FAB_POPULAR_PREVIOUS = 11;
    private static final int FAB_RATING_SORT = 12;

    private static final int RATING_SORT_SHORTCUT_VIEWPORT_PERCENT = 70;
    private static final int DOWNLOADED_SCAN_PAGE_LIMIT = 5;
    private static final int DOWNLOADED_SUBSCRIPTION_SCAN_PAGE_LIMIT = 2;

    private static final long ANIMATE_TIME = 300L;

    private boolean showReadProgress = false;
    private boolean filterOpen = false;
    private final List<String> filterTagList = new ArrayList<>();

    /*---------------
     Whole life cycle
     ---------------*/

    @Nullable
    private EhClient mClient;
    @Nullable
    ListUrlBuilder mUrlBuilder;

    /*---------------
     View life cycle
     ---------------*/
    @Nullable
    private EasyRecyclerView mRecyclerView;
    @Nullable
    private SearchLayout mSearchLayout;
    @Nullable
    private SearchBar mSearchBar;
    @Nullable
    private View mSearchFab;
    @Nullable
    private FloatingActionButton mSearchOptionsFab;
    @Nullable
    private AddDeleteDrawable mSearchOptionsDrawable;
    @Nullable
    private ObjectAnimator mSearchOptionsIconAnimator;
    @Nullable
    private FabLayout mFabLayout;
    @Nullable
    private FloatingActionButton mFloatingActionButton;
    @Nullable
    private FloatingActionButton mMultiSelectFab;
    @Nullable
    private FloatingActionButton mDownloadedOnlyFab;
    private FloatingActionButton mRatingSortFab;
    private GalleryListActions mOutsideActions;
    private boolean mRatingSortMode;
    private int mRestoredRatingPages;
    private String mRestoredRatingCutoff;
    private int mRatingSortMonths = 1;
    private final RatingSearchCoverage mRatingSearchCoverage = new RatingSearchCoverage();
    private boolean mRetainsRatingCandidates;
    private boolean mRatingConditionOnly;
    private boolean mRatingHistoryRebindPending;
    private boolean mRestartRatingSortAfterRefresh;
    private int mPendingRatingPages;
    private String mPendingRatingCutoff;
    private boolean mRatingLoading;
    private boolean mRatingBrowseGestureArmed;
    private boolean mRatingSortScrollToTop;
    private final List<GalleryInfo> mRatingOrder = new ArrayList<>();
    private GalleryRatingSortController mRatingSortController;
    private AlertDialog mRatingProgressDialog;
    private EhRequest mListRequest;
    private GalleryListRequestPipeline mRatingPagePipeline;
    private FloatingActionButton mPopularUpdates;
    private FloatingActionButton mPopularPrevious;
    private FloatingActionButton mPopularUpdatesMenu;
    private FloatingActionButton mPopularPreviousMenu;
    private PopularGalleryHistory mPopularHistory;
    private int mPopularHistorySite = -1;
    private int mPopularViewMode = PopularGalleryHistory.CURRENT;
    @Nullable
    private Boolean mPopularUpdatesOnlyOverride;
    private boolean mPopularRepeatedExpanded;
    private boolean mPopularResponseReady;
    private boolean mPopularRequestInFlight;
    @Nullable
    private ViewTransition mViewTransition;
    @Nullable
    private GalleryListAdapter mAdapter;
    @Nullable
    public GalleryListHelper mHelper;
    @Nullable
    private DrawerArrowDrawable mLeftDrawable;
    @Nullable
    private AddDeleteDrawable mRightDrawable;
    @Nullable
    private SearchBarMover mSearchBarMover;
    @Nullable
    private AddDeleteDrawable mActionFabDrawable;
    @Nullable
    private PopupWindow popupWindow;
    @Nullable
    private AlertDialog alertDialog;
    @Nullable
    private AlertDialog jumpSelectorDialog;
    @NonNull
    ViewPager drawPager;
    @NonNull
    private View bookmarksView;
    @Nullable
    private View subscriptionView;

    private JumpDateSelector mJumpDateSelector;

    private EhTagDatabase ehTags;

    private ExecutorService executorService;

    private BookmarksDraw mBookmarksDraw;
    private SubscriptionDraw mSubscriptionDraw;

    @Nullable
    private final Animator.AnimatorListener mActionFabAnimatorListener = new SimpleAnimatorListener() {
        @Override
        public void onAnimationEnd(Animator animation) {
            if (null != mFabLayout && !mShowActionFab) {
                mFabLayout.getPrimaryFab().setVisibility(View.INVISIBLE);
            }
        }
    };

    private int mHideActionFabSlop;
    private boolean mShowActionFab = true;
    private boolean mRatingSortShortcutInRange;
    private final View.OnLayoutChangeListener mRatingSortShortcutLayoutListener =
            (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                if (updateRatingSortShortcutRange((RecyclerView) view)) updateOutsideActions(true);
            };

    @Nullable
    private final RecyclerView.OnScrollListener mOnScrollListener = new RecyclerView.OnScrollListener() {
        @Override
        public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
            if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                mDownloadedBrowseGestureArmed = false;
                mRatingBrowseGestureArmed = false;
            }
        }

        @Override
        public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
            boolean rangeChanged = updateRatingSortShortcutRange(recyclerView);
            if (mMultiSelectMode) {
                return;
            }
            boolean wasShowingActionFab = mShowActionFab;
            if (dy >= mHideActionFabSlop) {
                hideActionFab();
            } else if (dy <= -mHideActionFabSlop / 2) {
                showActionFab();
            }
            // A change to the main FAB already updates the stack.
            if (rangeChanged && wasShowingActionFab && mShowActionFab && !mRatingSortMode) {
                updateOutsideActions(true);
            }
        }
    };

    @State
    private int mState = STATE_NORMAL;

    // Double click back exit
    private long mPressBackTime = 0;

    private boolean mHasFirstRefresh = false;
    private int mLastRequestedRatingMinimum = -1;
    private boolean mLastRequestedPreciseRating;

    private int mNavCheckedId = 0;

    private int popupWindowPosition = -1;

    private ShowcaseView mShowcaseView;
    private GalleryListSceneDialog tagDialog;
    private DownloadManager mDownloadManager;
    private DownloadManager.DownloadInfoListener mDownloadInfoListener;
    @Nullable
    private View mQuickDownloadNotice;
    @Nullable
    private ImageView mQuickDownloadNoticeIcon;
    @Nullable
    private AnimatorSet mQuickDownloadNoticeAnimator;
    private long mQuickDownloadUndoGid = -1L;
    private boolean mQuickDownloadUndoRemovesEntry;
    private int mQuickDownloadNoticeGeneration;
    private final Runnable mHideQuickDownloadNoticeRunnable =
            this::hideQuickDownloadNotice;
    private boolean mMultiSelectMode;
    private final GalleryRangeSelection mRangeSelection = new GalleryRangeSelection();
    private final Set<Long> mSelectedGids = new HashSet<>();
    private boolean mDownloadedOnlyMode;
    private boolean mDownloadedPageScanActive;
    private int mDownloadedPageScanRemaining;
    private int mDownloadedPageScanLimit;
    private final Set<Long> mDownloadedPageScanBaselineGids = new HashSet<>();
    private float mDownloadedBrowseTouchDownY = Float.NaN;
    private boolean mDownloadedBrowseGestureArmed;
    private FavouriteStatusRouter mFavouriteStatusRouter;
    private FavouriteStatusRouter.Listener mFavouriteStatusRouterListener;
    @Nullable
    private BookmarkSubscriptionCoordinator mBookmarkSubscriptionCoordinator;
    @Nullable
    private SubscriptionUpdateManager mSubscriptionUpdateManager;
    private final Set<Long> mSubscriptionNewGids = new HashSet<>();
    private SeenGalleryHistory.Search mSeenSearch;
    private SearchUpdateSession mEhSearchSession;
    private boolean mHistoryContinuation;
    private CompletableFuture<GalleryHistory> mPendingGalleryHistory;
    private int mGalleryHistoryGeneration;
    private final Handler mHistoryHandler = new Handler(Looper.getMainLooper());
    private final Executor mHistoryMain = command -> {
        if (Looper.myLooper() == Looper.getMainLooper()) command.run();
        else mHistoryHandler.post(command);
    };

    private record GalleryHistory(String scope, SeenGalleryHistory.Search search,
                                  SearchUpdateSession subscription, Set<Long> unread, boolean continuation) {
        boolean tracksPages() { return search != null || subscription != null; }
    }

    private record PreparedGalleryHistory(GalleryHistory history, Set<Long> confirmed) { }
    private final Set<Long> mSeenNewGids = new HashSet<>();
    private final GallerySeenProjection mSeenProjection = new GallerySeenProjection();
    private boolean mProjectionResetPending;
    private boolean mSubscriptionHasResponse;
    private boolean mSubscriptionPreserveSnapshot;
    private boolean mSubscriptionRefreshPending;
    private final Set<Long> mSubscriptionPendingUnread = new HashSet<>();
    @Nullable
    private CompletableFuture<SubscriptionUpdateManager.RecentCheckResult> mSavedSubscriptionResult;
    private int mSubscriptionReusePolicy = SUBSCRIPTION_REUSE_AVAILABLE;
    @Nullable private String mSubscriptionReusedTitle;
    private boolean mSubscriptionStaleResult;
    private int mBorrowedEhTaskId = -1;
    private long mYesterdayTopListRequestPeriod = YesterdayTopListReadState.NO_PERIOD;
    private long mLoadedYesterdayTopListPeriod = YesterdayTopListReadState.NO_PERIOD;

    @Override
    public int getNavCheckedItem() {
        return mNavCheckedId;
    }

    private void handleArgs(Bundle args) {
        if (null == args || null == mUrlBuilder) {
            return;
        }

        mYesterdayTopListRequestPeriod = YesterdayTopListReadState.NO_PERIOD;
        mLoadedYesterdayTopListPeriod = YesterdayTopListReadState.NO_PERIOD;

        String action = args.getString(KEY_ACTION);
        mSubscriptionReusePolicy = args.getInt(KEY_SUBSCRIPTION_REUSE_POLICY,
                SUBSCRIPTION_REUSE_AVAILABLE);
        mSubscriptionReusedTitle = null;
        mSubscriptionStaleResult = false;
        mBorrowedEhTaskId = -1;
        mPopularUpdatesOnlyOverride = ACTION_WHATS_HOT.equals(action)
                && args.containsKey(KEY_POPULAR_UPDATES_ONLY)
                ? args.getBoolean(KEY_POPULAR_UPDATES_ONLY) : null;
        if (ACTION_HOMEPAGE.equals(action)) {
            mUrlBuilder.reset();
        } else if (ACTION_SUBSCRIPTION.equals(action)) {
            mUrlBuilder.reset();
            mUrlBuilder.setMode(ListUrlBuilder.MODE_SUBSCRIPTION);
        } else if (ACTION_BOOKMARK_SUBSCRIPTION.equals(action)) {
            mUrlBuilder.reset();
            mUrlBuilder.setMode(ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION);
        } else if (ACTION_GLOBAL_SUBSCRIPTION.equals(action)) {
            mUrlBuilder.reset();
            mUrlBuilder.setMode(ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
        } else if (ACTION_WHATS_HOT.equals(action)) {
            mUrlBuilder.reset();
            mUrlBuilder.setMode(ListUrlBuilder.MODE_WHATS_HOT);
        } else if (ACTION_LIST_URL_BUILDER.equals(action)) {
            ListUrlBuilder builder = args.getParcelable(KEY_LIST_URL_BUILDER);
            if (builder != null) {
                mUrlBuilder.set(builder);
            }
        } else if (ACTION_TOP_LIST.equals(action)) {
            mUrlBuilder.reset();
            mUrlBuilder.setMode(ListUrlBuilder.MODE_NORMAL);
        }
    }

    @Override
    public void onNewArguments(@NonNull Bundle args) {
        if (mMultiSelectMode) {
            exitMultiSelectMode();
        }
        resetDownloadedOnlyModeForNewSearch();
        handleArgs(args);
        markSubscriptionOpened();
        onUpdateUrlBuilder();
        if (null != mHelper) {
            mHelper.refresh();
        }
        setState(STATE_NORMAL);
        if (null != mSearchBarMover) {
            mSearchBarMover.showSearchBar();
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Context context = getEHContext();
        assert context != null;
        AssertUtils.assertNotNull(context);
        executorService = EhApplication.getExecutorService(context);
        mClient = EhApplication.getEhClient(context);
        mSubscriptionUpdateManager =
                EhApplication.getSubscriptionUpdateManager(context);
        mDownloadManager = EhApplication.getDownloadManager(context);
        mFavouriteStatusRouter = EhApplication.getFavouriteStatusRouter(context);

        mDownloadInfoListener = new DownloadManager.DownloadInfoListener() {

            @Override
            public void onAdd(@NonNull DownloadInfo info, @NonNull List<DownloadInfo> list, int position) {
                onDownloadMembershipChanged();
            }

            @Override
            public void onReplace(@NonNull DownloadInfo newInfo, @NonNull DownloadInfo oldInfo) {
                onDownloadMembershipChanged();
            }

            @Override
            public void onUpdate(@NonNull DownloadInfo info, @NonNull List<DownloadInfo> list, LinkedList<DownloadInfo> mWaitList) {
            }

            @Override
            public void onUpdateAll() {
            }

            @Override
            public void onReload() {
                onDownloadMembershipChanged();
            }

            @Override
            public void onChange() {
                onDownloadMembershipChanged();
            }

            @Override
            public void onRenameLabel(String from, String to) {
            }

            @Override
            public void onRemove(@NonNull DownloadInfo info, @NonNull List<DownloadInfo> list, int position) {
                onDownloadMembershipChanged();
            }

            @Override
            public void onUpdateLabels() {
            }
        };
        mDownloadManager.addDownloadInfoListener(mDownloadInfoListener);

        mFavouriteStatusRouterListener = (gid, slot) -> {
            if (mPopularHistory != null) mPopularHistory.updateFavorite(gid, slot);
            if (mAdapter != null) {
                mAdapter.notifyDataSetChanged();
            }
        };
        mFavouriteStatusRouter.addListener(mFavouriteStatusRouterListener);
        if (ehTags == null) {
            ehTags = EhTagDatabase.getInstance(context);
        }


        if (savedInstanceState == null) {
            onInit();
        } else {
            onRestore(savedInstanceState);
        }
        markSubscriptionOpened(savedInstanceState == null
                || !savedInstanceState.containsKey(KEY_SUBSCRIPTION_NEW_GIDS));
        showReadProgress = Settings.getShowReadProgress();
    }

    public void onInit() {
        mUrlBuilder = new ListUrlBuilder();
        handleArgs(getArguments());
    }

    @SuppressWarnings("WrongConstant")
    private void onRestore(Bundle savedInstanceState) {
        mHasFirstRefresh = savedInstanceState.getBoolean(KEY_HAS_FIRST_REFRESH);
        mUrlBuilder = savedInstanceState.getParcelable(KEY_LIST_URL_BUILDER);
        mSubscriptionReusePolicy = savedInstanceState.getInt(KEY_SUBSCRIPTION_REUSE_POLICY,
                SUBSCRIPTION_REUSE_AVAILABLE);
        mState = savedInstanceState.getInt(KEY_STATE);
        mMultiSelectMode = savedInstanceState.getBoolean(KEY_MULTI_SELECT_MODE);
        mDownloadedOnlyMode = savedInstanceState.getBoolean(KEY_DOWNLOADED_ONLY_MODE);
        mRatingSortMode = savedInstanceState.getBoolean(KEY_RATING_SORT_MODE);
        mRestoredRatingPages = savedInstanceState.getInt("rating_sort_pages");
        mRestoredRatingCutoff = savedInstanceState.getString("rating_sort_cutoff");
        mRatingSortMonths = savedInstanceState.getInt("rating_sort_months", 1);
        mRatingSearchCoverage.restore(savedInstanceState.getInt("rating_search_coverage", -1));
        mRetainsRatingCandidates = savedInstanceState.getBoolean("rating_search_candidates");
        mRestartRatingSortAfterRefresh = savedInstanceState.getBoolean("rating_restart_pending");
        mPendingRatingPages = savedInstanceState.getInt("rating_pending_pages");
        mPendingRatingCutoff = savedInstanceState.getString("rating_pending_cutoff");
        mPopularViewMode = savedInstanceState.getInt(KEY_POPULAR_VIEW_MODE, PopularGalleryHistory.CURRENT);
        mPopularUpdatesOnlyOverride = savedInstanceState.containsKey(KEY_POPULAR_UPDATES_ONLY)
                ? savedInstanceState.getBoolean(KEY_POPULAR_UPDATES_ONLY) : null;
        mPopularRepeatedExpanded = savedInstanceState.getBoolean(KEY_POPULAR_REPEATED_EXPANDED);
        mPopularResponseReady = mHasFirstRefresh && isPopularMode();
        mSeenProjection.restore(savedInstanceState);
        long[] seenNew = savedInstanceState.getLongArray("seen_search_new_gids");
        if (seenNew != null) for (long gid : seenNew) mSeenNewGids.add(gid);
        String seenKey = savedInstanceState.getString("seen_search_key");
        if (seenKey != null) mSeenSearch = new SeenGalleryHistory.Search(seenKey,
                GallerySeenState.parse(savedInstanceState.getString("seen_search_state_v2")),
                savedInstanceState.getBoolean("seen_search_bookmarked"),
                savedInstanceState.getBoolean("seen_search_subscribed"));
        mSubscriptionHasResponse = savedInstanceState.getBoolean("subscription_response_ready_v2");
        mSubscriptionPreserveSnapshot = mSubscriptionHasResponse && !mHasFirstRefresh;
        long[] subscriptionNewGids = savedInstanceState.getLongArray(KEY_SUBSCRIPTION_NEW_GIDS);
        if (subscriptionNewGids != null) {
            for (long gid : subscriptionNewGids) mSubscriptionNewGids.add(gid);
        }
        long[] selectedGids = savedInstanceState.getLongArray(KEY_SELECTED_GIDS);
        if (selectedGids != null) {
            for (long gid : selectedGids) {
                mSelectedGids.add(gid);
            }
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        boolean hasFirstRefresh;
        if (mHelper != null && 1 == mHelper.getShownViewIndex()) {
            hasFirstRefresh = false;
        } else {
            hasFirstRefresh = mHasFirstRefresh;
        }
        outState.putBoolean(KEY_HAS_FIRST_REFRESH,
                !isBookmarkSubscriptionMode() && hasFirstRefresh
                        && !(isPopularMode() && mPopularRequestInFlight));
        outState.putParcelable(KEY_LIST_URL_BUILDER, mUrlBuilder);
        outState.putInt(KEY_SUBSCRIPTION_REUSE_POLICY, mSubscriptionReusePolicy);
        outState.putInt(KEY_STATE, mState);
        outState.putBoolean(KEY_MULTI_SELECT_MODE, mMultiSelectMode);
        outState.putBoolean(KEY_DOWNLOADED_ONLY_MODE, mDownloadedOnlyMode);
        outState.putBoolean(KEY_RATING_SORT_MODE, mRatingSortMode);
        outState.putInt("rating_sort_months", mRatingSortMonths);
        outState.putInt("rating_search_coverage", mRatingSearchCoverage.minimum());
        outState.putBoolean("rating_search_candidates", mRetainsRatingCandidates);
        outState.putBoolean("rating_restart_pending", mRestartRatingSortAfterRefresh);
        outState.putInt("rating_pending_pages", mPendingRatingPages);
        outState.putString("rating_pending_cutoff", mPendingRatingCutoff);
        outState.putInt("rating_sort_pages", mRatingSortController == null
                ? mRestoredRatingPages : mRatingSortController.targetPages());
        outState.putString("rating_sort_cutoff", mRatingSortController == null
                ? mRestoredRatingCutoff : mRatingSortController.cutoff());
        outState.putInt(KEY_POPULAR_VIEW_MODE, mPopularViewMode);
        if (mPopularUpdatesOnlyOverride != null) {
            outState.putBoolean(KEY_POPULAR_UPDATES_ONLY, mPopularUpdatesOnlyOverride);
        }
        outState.putBoolean(KEY_POPULAR_REPEATED_EXPANDED, mPopularRepeatedExpanded);
        mSeenProjection.save(outState);
        long[] seenNew = new long[mSeenNewGids.size()];
        int seenIndex = 0;
        for (long gid : mSeenNewGids) seenNew[seenIndex++] = gid;
        outState.putLongArray("seen_search_new_gids", seenNew);
        if (mSeenSearch != null) {
            outState.putString("seen_search_key", mSeenSearch.key());
            outState.putString("seen_search_state_v2", mSeenSearch.baseline().serialize());
            outState.putBoolean("seen_search_bookmarked", mSeenSearch.bookmarked());
            outState.putBoolean("seen_search_subscribed", mSeenSearch.subscribed());
        }
        outState.putBoolean("subscription_response_ready_v2", mSubscriptionHasResponse);
        long[] subscriptionNewGids = new long[mSubscriptionNewGids.size()];
        int subscriptionIndex = 0;
        for (long gid : mSubscriptionNewGids) subscriptionNewGids[subscriptionIndex++] = gid;
        outState.putLongArray(KEY_SUBSCRIPTION_NEW_GIDS, subscriptionNewGids);
        long[] selectedGids = new long[mSelectedGids.size()];
        int selectedIndex = 0;
        for (long gid : mSelectedGids) {
            selectedGids[selectedIndex++] = gid;
        }
        outState.putLongArray(KEY_SELECTED_GIDS, selectedGids);
    }

    @Override
    public void onDestroy() {
        if (mHelper != null && isLeavingForGood()) {
            // Saving the view state parks the list in the application until a restore claims it.
            mHelper.releaseSavedData();
        }
        super.onDestroy();
        if (mBookmarkSubscriptionCoordinator != null) {
            mBookmarkSubscriptionCoordinator.cancel();
            mBookmarkSubscriptionCoordinator = null;
        }
        mClient = null;
        mUrlBuilder = null;
        mSavedSubscriptionResult = null;
        mSubscriptionUpdateManager = null;
        mDownloadManager.removeDownloadInfoListener(mDownloadInfoListener);
        mFavouriteStatusRouter.removeListener(mFavouriteStatusRouterListener);
        EventBus.getDefault().unregister(this);
    }


    private void setSearchBarHint(Context context, SearchBar searchBar) {
        Resources resources = context.getResources();
        Drawable searchImage = DrawableManager.getVectorDrawable(context, R.drawable.v_magnify_x24);
        SpannableStringBuilder ssb = new SpannableStringBuilder("   ");
        ssb.append(resources.getString(EhUrl.SITE_EX == Settings.getGallerySite() ?
                R.string.gallery_list_search_bar_hint_exhentai :
                R.string.gallery_list_search_bar_hint_e_hentai));
        int textSize = (int) (searchBar.getEditTextTextSize() * 1.25);
        if (searchImage != null) {
            searchImage.setBounds(0, 0, textSize, textSize);
            ssb.setSpan(new ImageSpan(searchImage), 1, 2, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        searchBar.setEditTextHint(ssb);
    }

    private void setSearchBarSuggestionProvider(SearchBar searchBar) {

        searchBar.setSuggestionProvider(text -> {
            GalleryDetailUrlParser.Result result1 = GalleryDetailUrlParser.parse(text, false);
            if (result1 != null) {
                return Collections.singletonList(new GalleryDetailUrlSuggestion(result1.gid, result1.token));
            }
            GalleryPageUrlParser.Result result2 = GalleryPageUrlParser.parse(text, false);
            if (result2 != null) {
                return Collections.singletonList(new GalleryPageUrlSuggestion(result2.gid, result2.pToken, result2.page));
            }
            return null;
        });


    }

    /**
     * [New Feature] Tag Selector Result Handler
     * Registers an asynchronous callback to process results returned from the TagSelectorActivity.
     * 注册异步回调，用于处理标签选择器返回的数据并触发搜索。
     */
    private final ActivityResultLauncher<Intent> mTagSelectorLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                // Validate result status and data integrity
                if (result.getResultCode() == android.app.Activity.RESULT_OK && result.getData() != null) {
                    // Extract the constructed tag query string from intent payload
                    // 从 Intent 载荷中提取拼接好的标签字符串
                    String selectedTags = result.getData().getStringExtra("selected_tags");

                    if (mSearchBar != null && !TextUtils.isEmpty(selectedTags)) {
                        // 1. Update SearchBar UI state
                        mSearchBar.setText(selectedTags);
                        // 2. Trigger search execution immediately
                        // 直接调用核心搜索逻辑
                        onApplySearch(selectedTags);
                    }
                }
            }
    );


    @Nullable
    private static String getSuitableTitleForUrlBuilder(
            Resources resources, ListUrlBuilder urlBuilder, boolean appName) {
        String keyword = urlBuilder.getKeyword();
        int category = urlBuilder.getCategory();

        if (ListUrlBuilder.MODE_NORMAL == urlBuilder.getMode() &&
                EhUtils.NONE == category &&
                TextUtils.isEmpty(keyword) &&
                urlBuilder.getAdvanceSearch() == -1 &&
                urlBuilder.getMinRating() == -1 && urlBuilder.getMinRatingHundredths() == 0 &&
                urlBuilder.getPageFrom() == -1 &&
                urlBuilder.getPageTo() == -1) {
            return resources.getString(appName ? R.string.app_name : R.string.homepage);
        } else if (ListUrlBuilder.MODE_SUBSCRIPTION == urlBuilder.getMode() &&
                EhUtils.NONE == category &&
                TextUtils.isEmpty(keyword) &&
                urlBuilder.getAdvanceSearch() == -1 &&
                urlBuilder.getMinRating() == -1 && urlBuilder.getMinRatingHundredths() == 0 &&
                urlBuilder.getPageFrom() == -1 &&
                urlBuilder.getPageTo() == -1) {
            return resources.getString(R.string.subscription);
        } else if (ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION == urlBuilder.getMode()) {
            return resources.getString(R.string.bookmark_subscription);
        } else if (ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION == urlBuilder.getMode()) {
            return resources.getString(R.string.global_subscription);
        } else if (ListUrlBuilder.MODE_WHATS_HOT == urlBuilder.getMode()) {
            return resources.getString(R.string.whats_hot);
        } else if (ListUrlBuilder.MODE_TOP_LIST == urlBuilder.getMode()) {
            String topList = Uri.parse("?" + urlBuilder.getFollow()).getQueryParameter("tl");
            int period;
            switch (topList == null ? "" : topList) {
                case "11":
                    period = R.string.all_time_top_list;
                    break;
                case "12":
                    period = R.string.past_year_top_list;
                    break;
                case "13":
                    period = R.string.past_month_top_list;
                    break;
                case "15":
                    period = R.string.yesterday_top_list;
                    break;
                default:
                    return resources.getString(R.string.top_lists);
            }
            return resources.getString(R.string.top_list_period_title, resources.getString(period));
        } else if (!TextUtils.isEmpty(keyword)) {
            return keyword;
        } else if (MathUtils.hammingWeight(category) == 1) {
            return EhUtils.getCategory(category);
        } else {
            return null;
        }
    }

    private String wrapTagKeyword(String keyword) {
        keyword = keyword.trim();

        int index1 = keyword.indexOf(':');
        if (index1 == -1 || index1 >= keyword.length() - 1) {
            // Can't find :, or : is the last char
            return keyword;
        }
        if (keyword.charAt(index1 + 1) == '"') {
            // The char after : is ", the word must be quoted
            return keyword;
        }
        int index2 = keyword.indexOf(' ');
        if (index2 <= index1) {
            // Can't find space, or space is before :
            return keyword;
        }

        return keyword.substring(0, index1 + 1) + "\"" + keyword.substring(index1 + 1) + "$\"";
    }

    // Update search bar title, drawer checked item
    void onUpdateUrlBuilder() {
        ListUrlBuilder builder = mUrlBuilder;
        Resources resources = getResources2();
        if (resources == null || builder == null || mSearchLayout == null) {
            return;
        }

        String keyword = builder.getKeyword();
        int category = builder.getCategory();

        // Update normal search mode
        mSearchLayout.setNormalSearchMode(builder.getMode() == ListUrlBuilder.MODE_SUBSCRIPTION
                ? R.id.search_subscription_search
                : R.id.search_normal_search);
        mSearchLayout.setSourceMode(builder.getMode());
        mSearchLayout.setRatingFromBuilder(builder);

        // Update search edit text
        if (!TextUtils.isEmpty(keyword) && null != mSearchBar) {
            if (builder.getMode() == ListUrlBuilder.MODE_TAG) {
                keyword = wrapTagKeyword(keyword);
            }
            mSearchBar.setText(keyword);
            mSearchBar.cursorToEnd();
        } else if (SearchRating.isClientOnlyMode(builder.getMode()) && mSearchBar != null) {
            mSearchBar.setText("");
        }

        // Update title
        String title = getSuitableTitleForUrlBuilder(resources, builder, true);
        if (null == title) {
            title = resources.getString(R.string.search);
        }
        if (null != mSearchBar) {
            mSearchBar.setTitle(title);
        }
        updateSubscriptionResultTitle();

        // Update nav checked item
        int checkedItemId;
        if (ListUrlBuilder.MODE_NORMAL == builder.getMode() &&
                EhUtils.NONE == category &&
                TextUtils.isEmpty(keyword)) {
            checkedItemId = R.id.nav_homepage;
        } else if (ListUrlBuilder.MODE_SUBSCRIPTION == builder.getMode()) {
            checkedItemId = R.id.nav_subscription;
        } else if (ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION == builder.getMode()) {
            checkedItemId = R.id.nav_bookmark_subscription;
        } else if (ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION == builder.getMode()) {
            checkedItemId = R.id.nav_global_subscription;
        } else if (ListUrlBuilder.MODE_WHATS_HOT == builder.getMode()) {
            checkedItemId = R.id.nav_whats_hot;
        } else if (ListUrlBuilder.MODE_TOP_LIST == builder.getMode()) {
            checkedItemId = R.id.nav_top_lists;
        } else {
            checkedItemId = 0;
        }
        setNavCheckedItem(checkedItemId);
        mNavCheckedId = checkedItemId;
        if (!isPopularMode()) {
            mPopularResponseReady = false;
            mPopularViewMode = PopularGalleryHistory.CURRENT;
            mPopularRepeatedExpanded = false;
        }
        if (mFabLayout != null && !mMultiSelectMode) showNormalFabs(mFabLayout);
        updatePopularActions();
    }

    @NonNull
    @Override
    public View onCreateView2(LayoutInflater inflater, @Nullable ViewGroup container,
                              @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.scene_gallery_list, container, false);

        Context context = getEHContext();
        assert context != null;
        AssertUtils.assertNotNull(context);
        Resources resources = context.getResources();

        mHideActionFabSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        mShowActionFab = true;
        mRatingSortShortcutInRange = false;

        View mainLayout = ViewUtils.$$(view, R.id.main_layout);
        boolean longPressQuickDownload = Settings.getGalleryLongPressQuickDownload();
        if (longPressQuickDownload) {
            mQuickDownloadNotice = ViewUtils.$$(mainLayout, R.id.quick_download_notice);
            mQuickDownloadNoticeIcon = (ImageView) ViewUtils.$$(
                    mainLayout, R.id.quick_download_notice_icon);
            mQuickDownloadNotice.setOnClickListener(ignored -> undoQuickDownload());
        }
        ContentLayout contentLayout = (ContentLayout) ViewUtils.$$(mainLayout, R.id.content_layout);
        mRecyclerView = contentLayout.getRecyclerView();
        FastScroller fastScroller = contentLayout.getFastScroller();
        RefreshLayout refreshLayout = contentLayout.getRefreshLayout();
        mSearchLayout = (SearchLayout) ViewUtils.$$(mainLayout, R.id.search_layout);
        mSearchBar = (SearchBar) ViewUtils.$$(mainLayout, R.id.search_bar);
        mFabLayout = (FabLayout) ViewUtils.$$(mainLayout, R.id.fab_layout);
        mFloatingActionButton = (FloatingActionButton) ViewUtils.$$(mFabLayout, R.id.tag_filter);
        mMultiSelectFab = (FloatingActionButton) ViewUtils.$$(mFabLayout, R.id.multi_select_fab);
        mDownloadedOnlyFab = (FloatingActionButton) ViewUtils.$$(mFabLayout,
                R.id.downloaded_only_fab);
        mRatingSortFab = mainLayout.findViewById(R.id.rating_sort_fab);
        mOutsideActions = mainLayout.findViewById(R.id.gallery_list_actions);
        View ratingActive = mainLayout.findViewById(R.id.rating_sort_active);
        View downloadedActive = mainLayout.findViewById(R.id.downloaded_only_active);
        View subscriptionRefresh = mainLayout.findViewById(R.id.subscription_refresh_active);
        ratingActive.setOnClickListener(v -> onRatingSortClick());
        downloadedActive.setOnClickListener(v -> setDownloadedOnlyMode(false, false));
        subscriptionRefresh.setOnClickListener(v -> {
            if (mHelper != null) mHelper.refresh();
        });
        TooltipCompat.setTooltipText(subscriptionRefresh, getString(R.string.refresh));
        TooltipCompat.setTooltipText(ratingActive, getString(R.string.gallery_rating_sort_active));
        TooltipCompat.setTooltipText(downloadedActive, getString(R.string.gallery_downloaded_only_active));
        mPopularUpdates = mainLayout.findViewById(R.id.popular_updates);
        mPopularPrevious = mainLayout.findViewById(R.id.popular_previous);
        mPopularUpdatesMenu = mainLayout.findViewById(R.id.popular_updates_menu);
        mPopularPreviousMenu = mainLayout.findViewById(R.id.popular_previous_menu);
        mPopularUpdates.setOnClickListener(v -> togglePopularView(PopularGalleryHistory.UPDATES));
        mPopularPrevious.setOnClickListener(v -> togglePopularView(PopularGalleryHistory.PREVIOUS));

        onFilter(filterOpen, filterTagList.size());

        mSearchFab = ViewUtils.$$(mainLayout, R.id.search_fab);
        mSearchOptionsFab = (FloatingActionButton) ViewUtils.$$(mainLayout, R.id.search_options_fab);

        int paddingTopSB = resources.getDimensionPixelOffset(R.dimen.gallery_padding_top_search_bar);
        int paddingBottomFab = resources.getDimensionPixelOffset(R.dimen.gallery_padding_bottom_fab);


        mViewTransition = new ViewTransition(contentLayout, mSearchLayout);

        mHelper = new GalleryListHelper();
        contentLayout.setHelper(mHelper);
        contentLayout.getFastScroller().setOnDragHandlerListener(this);

        mAdapter = new GalleryListAdapter(inflater, resources,
                mRecyclerView, Settings.getListMode());
        mAdapter.onDownloadedOnlyModeChanged();

        mAdapter.setThumbItemClickListener(this::onThumbItemClick);
        if (longPressQuickDownload) {
            mAdapter.setThumbItemLongClickListener(this::onThumbItemLongClick);
        }
        mRecyclerView.setSelector(Ripple.generateRippleDrawable(context, !AttrResources.getAttrBoolean(context, androidx.appcompat.R.attr.isLightTheme), new ColorDrawable(Color.TRANSPARENT)));
        mRecyclerView.setDrawSelectorOnTop(true);
        mRecyclerView.setClipToPadding(false);
        mRecyclerView.setOnItemClickListener(this);
        mRecyclerView.setOnItemLongClickListener(this);
        mThumbnailPreview.attachToRecyclerView(mRecyclerView);
        assert mOnScrollListener != null;
        mRecyclerView.addOnScrollListener(mOnScrollListener);
        mRecyclerView.addOnLayoutChangeListener(mRatingSortShortcutLayoutListener);
        mRecyclerView.addOnItemTouchListener(new RecyclerView.SimpleOnItemTouchListener() {
            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView recyclerView,
                                                 @NonNull MotionEvent event) {
                handleDownloadedOnlyBrowseTouch(event);
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) mRatingBrowseGestureArmed = true;
                if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) mRatingBrowseGestureArmed = false;
                return false;
            }
        });
//        mRecyclerView.setOnGenericMotionListener(this::onGenericMotion);
        fastScroller.setPadding(fastScroller.getPaddingLeft(), fastScroller.getPaddingTop() + paddingTopSB,
                fastScroller.getPaddingRight(), fastScroller.getPaddingBottom());

        refreshLayout.setHeaderTranslationY(paddingTopSB);

        mLeftDrawable = new DrawerArrowDrawable(context, AttrResources.getAttrColor(context, R.attr.drawableColorPrimary));
        mRightDrawable = new AddDeleteDrawable(context, AttrResources.getAttrColor(context, R.attr.drawableColorPrimary));
        mSearchBar.setLeftDrawable(mLeftDrawable);
        mSearchBar.setRightDrawable(mRightDrawable);
        mSearchBar.setHelper(this);
        mSearchBar.setOnStateChangeListener(this);
        setSearchBarHint(context, mSearchBar);
        setSearchBarSuggestionProvider(mSearchBar);

        mSearchLayout.setHelper(this);
        mSearchLayout.setPadding(mSearchLayout.getPaddingLeft(), mSearchLayout.getPaddingTop() + paddingTopSB,
                mSearchLayout.getPaddingRight(), mSearchLayout.getPaddingBottom() + paddingBottomFab);

        mFabLayout.setAutoCancel(true);
        mFabLayout.setWrapSecondaryFabs(true);
        mFabLayout.setExpanded(false);
        mFabLayout.setHidePrimaryFab(false);
        mFabLayout.setOnClickFabListener(this);
        mFabLayout.setOnExpandListener(this);
        addAboveSnackView(mFabLayout);

        mActionFabDrawable = new AddDeleteDrawable(context, resources.getColor(R.color.primary_drawable_dark, null));
        mFabLayout.getPrimaryFab().setImageDrawable(mActionFabDrawable);
        updateMultiSelectFabState(false);
        updateDownloadedOnlyFabState();

        mSearchFab.setOnClickListener(this);
        mSearchOptionsFab.setOnClickListener(this);

        mSearchBarMover = new SearchBarMover(this, mSearchBar, mRecyclerView, mSearchLayout);

        // Update list url builder
        onUpdateUrlBuilder();

        // Restore state
        int newState = mState;
        mState = STATE_NORMAL;
        setState(newState, false);

        // Only refresh for the first time
        if (!mHasFirstRefresh) {
            mHasFirstRefresh = true;
            mHelper.firstRefresh();
        } else if (isPopularMode()) {
            loadPopularHistory(Settings.getGallerySite(), () -> {
                mPopularResponseReady = mPopularHistory.hasCurrent();
                if (!mPopularRequestInFlight) updatePopularProjection();
                if (mRatingSortMode && !mRatingLoading) getRatingSortController().stopAndSort();
            });
        }

        guideQuickSearch();

        mainLayout.post(() -> {
            if (mRatingSortMode && mHelper != null && !mHelper.isRefreshing() && mHelper.size() > 0) {
                getRatingSortController().stopAndSort();
            }
        });

        return view;
    }


    private void onThumbItemClick(int position, View view, GalleryInfo gi) {
        if (mMultiSelectMode) {
            if (gi != null) {
                toggleGallerySelection(gi);
            }
            return;
        }

        LoadImageViewNew thumb = view.findViewById(R.id.thumb_new);
        if (thumb.mFailed) {
            thumb.load();
            return;
        }

        if (popupWindow != null) {
            if (popupWindowPosition == position) {
                popupWindowPosition = -1;
                popupWindow.dismiss();
                return;
            }
            popupWindowPosition = -1;
            popupWindow.dismiss();
        }

        if (gi != null && (gi.tgList == null || gi.tgList.isEmpty())) {
            onItemClick(view, gi);
            return;
        }

        if (position != popupWindowPosition) {

            @SuppressLint("InflateParams") LinearLayout popView = (LinearLayout) getLayoutInflater().inflate(R.layout.list_thumb_popupwindow, null);
            ChipGroup tagFlowLayout = buildChipGroup(gi, popView.findViewById(R.id.tab_tag_flow));

            popupWindow = new PopupWindow(popView, view.getWidth() - thumb.getWidth(), thumb.getHeight());
            popupWindow.setOutsideTouchable(true);
            popupWindow.setAnimationStyle(R.style.PopupWindow);

            tagFlowLayout.setOnClickListener(l -> {
                popupWindowPosition = -1;
                popupWindow.dismiss();
                onItemClick(view, gi);
            });
            tagFlowLayout.setOnLongClickListener(l -> onItemLongClick(gi, view));
            int[] location = new int[2];
            thumb.getLocationOnScreen(location);
            popupWindow.showAtLocation(thumb, Gravity.NO_GRAVITY, location[0] + thumb.getWidth(), location[1]);
            popupWindowPosition = position;
        }
    }

    private boolean onThumbItemLongClick(int position, View view, GalleryInfo galleryInfo) {
        if (!Settings.getGalleryLongPressQuickDownload()) {
            return false;
        }
        if (mMultiSelectMode) {
            return onItemLongClick(galleryInfo, view);
        }
        return startGalleryDownload(galleryInfo);
    }

    private ChipGroup buildChipGroup(GalleryInfo gi, ChipGroup tagFlowLayout) {
        int colorTag = AttrResources.getAttrColor(getContext(), R.attr.tagBackgroundColor);
        if (null == gi.tgList) {
            String tagName = "暂无预览标签";
            @SuppressLint("InflateParams") Chip chip = (Chip) getLayoutInflater().inflate(R.layout.item_chip_tag, null);
            chip.setChipBackgroundColor(ColorStateList.valueOf(colorTag));
            chip.setTextColor(Color.WHITE);
            if (Settings.getShowTagTranslations()) {
                if (ehTags == null) {
                    ehTags = EhTagDatabase.getInstance(getContext());
                }
                chip.setText(TagTranslationUtil.getTagCNBody(tagName.split(":"), ehTags));
            } else {
                String[] tagSplit = tagName.split(":");
                chip.setText(tagSplit.length > 1 ? tagSplit[1] : tagSplit[0]);
            }
            tagFlowLayout.addView(chip, 0);
            return tagFlowLayout;
        }
        for (int i = 0; i < gi.tgList.size(); i++) {
            String tagName = gi.tgList.get(i);
            @SuppressLint("InflateParams") Chip chip = (Chip) getLayoutInflater().inflate(R.layout.item_chip_tag, null);
            chip.setChipBackgroundColor(ColorStateList.valueOf(colorTag));
            chip.setTextColor(Color.WHITE);
            if (Settings.getShowTagTranslations()) {
                if (ehTags == null) {
                    ehTags = EhTagDatabase.getInstance(getContext());
                }
                chip.setText(TagTranslationUtil.getTagCNBody(tagName.split(":"), ehTags));
            } else {
                chip.setText(tagName.split(":")[1]);
            }
            chip.setOnClickListener(l -> onTagClick(tagName));
            chip.setOnLongClickListener(l -> onTagLongClick(tagName));
            tagFlowLayout.addView(chip, i);
        }

        return tagFlowLayout;
    }

    private boolean onTagLongClick(String tagName) {
        if (tagDialog == null) {
            tagDialog = new GalleryListSceneDialog(this);
        }
        if (ehTags == null) {
            ehTags = EhTagDatabase.getInstance(getContext());
        }
        tagDialog.setTagName(tagName);
        tagDialog.showTagLongPressDialog(ehTags);
        return true;
    }


    private void onTagClick(String tagName) {
        if (isDrawersVisible()) {
            closeDrawer(Gravity.RIGHT);
        }
        if (null == mHelper || null == mUrlBuilder) {
            return;
        }
        popupWindowPosition = -1;
        if (null != popupWindow) {
            popupWindow.dismiss();
        }

        if (null != alertDialog) {
            alertDialog.dismiss();
        }

        resetDownloadedOnlyModeForNewSearch();

        if (filterOpen) {
            mUrlBuilder.set(searchTagBuild(tagName), ListUrlBuilder.MODE_FILTER);
            onFilter(filterOpen, filterTagList.size());
        } else {
            mUrlBuilder.set(tagName);
        }

        mUrlBuilder.setPageIndex(0);
        onUpdateUrlBuilder();
        mHelper.refresh();
        setState(STATE_NORMAL);
    }

    private String searchTagBuild(String tagName) {

        String[] list = tagName.split(":");

        String key;
        if (list.length == 2) {
            key = list[1];
        } else {
            key = list[0];
        }

        if (!filterTagList.contains(key)) {
            filterTagList.add(key);
        }
        return listToString(filterTagList);
    }

    private String listToString(List<String> list) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i == 0) {
                result.append(list.get(i));
            } else {
                result.append("  ").append(list.get(i));
            }
        }
        return result.toString();
    }

    private void guideQuickSearch() {
        Activity activity = getActivity2();
        if (null == activity || !Settings.getGuideQuickSearch()) {
            return;
        }

        Display display = activity.getWindowManager().getDefaultDisplay();
        Point point = new Point();
        display.getSize(point);

        mShowcaseView = new ShowcaseView.Builder(activity)
                .withMaterialShowcase()
                .setStyle(R.style.Guide)
                .setTarget(new PointTarget(point.x, point.y / 3))
                .blockAllTouches()
                .setContentTitle(R.string.guide_quick_search_title)
                .setContentText(R.string.guide_quick_search_text)
                .replaceEndButton(R.layout.button_guide)
                .setShowcaseEventListener(new SimpleShowcaseEventListener() {
                    @SuppressLint("RtlHardcoded")
                    @Override
                    public void onShowcaseViewDidHide(ShowcaseView showcaseView) {
                        mShowcaseView = null;
                        ViewUtils.removeFromParent(showcaseView);
                        Settings.putGuideQuickSearch(false);
                        openDrawer(Gravity.RIGHT);
                    }
                }).build();
    }

    @Override public void onPause() {
        mThumbnailPreview.dismiss();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        mThumbnailPreview.dispose();
        stopRatingLoading();
        if (mListRequest != null) mListRequest.cancel();
        mListRequest = null;
        mGalleryHistoryGeneration++;
        mPendingGalleryHistory = null;
        super.onDestroyView();
        cancelPopularNoUpdatesNotice();
        if (isPopularMode() && mPopularRequestInFlight) {
            mHasFirstRefresh = false;
            mPopularRequestInFlight = false;
        }
        stopDownloadedPageScan(false);
        destroyQuickDownloadNotice();
        mDownloadedBrowseTouchDownY = Float.NaN;
        mDownloadedBrowseGestureArmed = false;

        if (null != mShowcaseView) {
            ViewUtils.removeFromParent(mShowcaseView);
            mShowcaseView = null;
        }
        if (null != mSearchBarMover) {
            mSearchBarMover.cancelAnimation();
            mSearchBarMover = null;
        }
        if (null != mHelper) {
            mHelper.destroy();
            if (1 == mHelper.getShownViewIndex()) {
                mHasFirstRefresh = false;
            }
        }
        if (mBookmarkSubscriptionCoordinator != null
                && mBookmarkSubscriptionCoordinator.isLoading()) {
            mBookmarkSubscriptionCoordinator.cancel();
            mHasFirstRefresh = false;
        }
        if (null != mRecyclerView) {
            mRecyclerView.removeOnScrollListener(mOnScrollListener);
            mRecyclerView.removeOnLayoutChangeListener(mRatingSortShortcutLayoutListener);
            mRecyclerView.stopScroll();
            mRecyclerView = null;
        }
        if (null != mFabLayout) {
            removeAboveSnackView(mFabLayout);
            mFabLayout = null;
        }

        mAdapter = null;
        mSearchLayout = null;
        mSearchBar = null;
        mSearchFab = null;
        if (mSearchOptionsFab != null) mSearchOptionsFab.animate().cancel();
        if (mSearchOptionsIconAnimator != null) mSearchOptionsIconAnimator.cancel();
        mSearchOptionsIconAnimator = null;
        mSearchOptionsDrawable = null;
        mSearchOptionsFab = null;
        mFloatingActionButton = null;
        mMultiSelectFab = null;
        mDownloadedOnlyFab = null;
        mRatingSortFab = null;
        if (mOutsideActions != null) mOutsideActions.destroy();
        mOutsideActions = null;
        mPopularUpdates = null;
        mPopularPrevious = null;
        mPopularUpdatesMenu = null;
        mPopularPreviousMenu = null;
        mViewTransition = null;
        mLeftDrawable = null;
        mRightDrawable = null;
        mActionFabDrawable = null;
    }

    void showQuickSearchTipDialog(final List<QuickSearch> list,
                                  final ArrayAdapter<QuickSearch> adapter, final ListView listView, final TextView tip) {
        Context context = getEHContext();
        if (null == context) {
            return;
        }
        final CheckBoxDialogBuilder builder = new CheckBoxDialogBuilder(
                context, getString(R.string.add_quick_search_tip), getString(R.string.get_it), false);
        builder.setTitle(R.string.readme);
        builder.setPositiveButton(android.R.string.ok, (dialog, which) -> {
            if (builder.isChecked()) {
                Settings.putQuickSearchTip(false);
            }
            showAddQuickSearchDialog(list, adapter, listView, tip);
        }).show();
    }

    void showAddQuickSearchDialog(final List<QuickSearch> list,
                                  final ArrayAdapter<QuickSearch> adapter, final ListView listView, final TextView tip) {
        Context context = getEHContext();
        final ListUrlBuilder urlBuilder = mUrlBuilder;
        if (null == context || null == urlBuilder) {
            return;
        }

        // Can't add image search as quick search
        if (ListUrlBuilder.MODE_IMAGE_SEARCH == urlBuilder.getMode()) {
            showTip(R.string.image_search_not_quick_search, LENGTH_LONG);
            return;
        }

        // Check duplicate
        for (QuickSearch q : list) {
            if (urlBuilder.equalsQuickSearch(q)) {
                showTip(getString(R.string.duplicate_quick_search, q.name), LENGTH_LONG);
                return;
            }
        }

        final EditTextDialogBuilder builder = new EditTextDialogBuilder(context,
                getSuitableTitleForUrlBuilder(context.getResources(), urlBuilder, false), getString(R.string.quick_search));
        builder.setTitle(R.string.add_quick_search_dialog_title);
        builder.setPositiveButton(android.R.string.ok, null);
        final AlertDialog dialog = builder.show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            String text = builder.getText().trim();

            // Check name empty
            if (TextUtils.isEmpty(text)) {
                builder.setError(getString(R.string.name_is_empty));
                return;
            }

            // Check name duplicate
            for (QuickSearch q : list) {
                if (text.equals(q.name)) {
                    builder.setError(getString(R.string.duplicate_name));
                    return;
                }
            }

            builder.setError(null);
            builder.dismiss(() -> {
                QuickSearch quickSearch = urlBuilder.toQuickSearch();

                // Keep the user's label verbatim; tag translation belongs to rendering.
                quickSearch.name = text;
                EhDB.insertQuickSearch(quickSearch);
                list.add(quickSearch);
                adapter.notifyDataSetChanged();

                if (0 == list.size()) {
                    tip.setVisibility(View.VISIBLE);
                    listView.setVisibility(View.GONE);
                } else {
                    tip.setVisibility(View.GONE);
                    listView.setVisibility(View.VISIBLE);
                }
            });
        });
    }

    @SuppressLint({"RtlHardcoded", "NonConstantResourceId"})
    @Override
    public View onCreateDrawerView(LayoutInflater inflater, @Nullable ViewGroup container,
                                   @Nullable Bundle savedInstanceState) {

        View view = inflater.inflate(R.layout.drawer_list, container, false);

        drawPager = view.findViewById(R.id.drawer_list_pager);

        bookmarksView = bookmarksViewBuild(inflater);
        subscriptionView = subscriptionViewBuild(inflater);

        List<View> views = new ArrayList<>();

        views.add(bookmarksView);
        views.add(subscriptionView);

        DrawViewPagerAdapter pagerAdapter = new DrawViewPagerAdapter(views);

        drawPager.setAdapter(pagerAdapter);

        return view;
    }

    @SuppressLint({"RtlHardcoded", "NonConstantResourceId"})
    private View bookmarksViewBuild(LayoutInflater inflater) {
        Context context = getEHContext();
        if (context == null) {
            return new View(null);
        }
        mBookmarksDraw = new BookmarksDraw(getEHContext(), inflater, ehTags);
        return mBookmarksDraw.onCreate(this);
    }

    private View subscriptionViewBuild(LayoutInflater inflater) {
        Context context = getEHContext();
        if (context == null) {
            return null;
        }
        mSubscriptionDraw = new SubscriptionDraw(getEHContext(), inflater, mClient, getTag(), ehTags);
        return mSubscriptionDraw.onCreate(drawPager, getActivity2(), this);
    }

    @Override
    public void setTagList(UserTagList tagList) {
        if (mSubscriptionDraw == null) {
            return;
        }
        mSubscriptionDraw.setUserTagList(tagList);
    }

    @Override
    public void onSubscriptionItemClick(String name) {
        onTagClick(name);
    }

    @Override
    public String getAddTagName(UserTagList userTagList) {
        Context context = getEHContext();
        final ListUrlBuilder urlBuilder = mUrlBuilder;
        if (null == context || null == urlBuilder) {
            return null;
        }

        // Can't add image search as quick search
        if (ListUrlBuilder.MODE_IMAGE_SEARCH == urlBuilder.getMode()) {
            showTip(R.string.image_search_not_quick_search, LENGTH_LONG);
            return null;
        }

        if (urlBuilder.getKeyword() == null) {
            return null;
        }

        if (userTagList == null || userTagList.userTags == null) {
            return getSuitableTitleForUrlBuilder(getEHContext().getResources(), urlBuilder, false);
        }
        // Check duplicate
        for (UserTag q : userTagList.userTags) {
            if (urlBuilder.equalKeyWord(q.tagName)) {
                showTip(getString(R.string.duplicate_quick_search, q.tagName), LENGTH_LONG);
                return null;
            }
        }
        return getSuitableTitleForUrlBuilder(getEHContext().getResources(), urlBuilder, false);
    }

    /**
     * eventBus 通知书签数据修改
     */
    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onQuickSearchDataChanged(SomethingNeedRefresh refresh) {
        if (!refresh.isBookmarkDrawNeed()) {
            return;
        }
        LayoutInflater inflater = getLayoutInflater();
        bookmarksView = bookmarksViewBuild(inflater);
        if (subscriptionView == null) {
            subscriptionView = subscriptionViewBuild(inflater);
        }
        List<View> views = new ArrayList<>();

        views.add(bookmarksView);
        views.add(subscriptionView);

        DrawViewPagerAdapter pagerAdapter = new DrawViewPagerAdapter(views);

        drawPager.setAdapter(pagerAdapter);
    }

    private boolean checkDoubleClickExit() {
        if (getStackIndex() != 0) {
            return false;
        }

        long time = System.currentTimeMillis();
        if (time - mPressBackTime > BACK_PRESSED_INTERVAL) {
            // It is the last scene
            mPressBackTime = time;
            showTip(R.string.press_twice_exit, LENGTH_SHORT);
            return true;
        } else {
            return false;
        }
    }


    @Override
    public void onResume() {
        super.onResume();
        markYesterdayTopListReadIfVisible();
        updateOutsideActions(true);
        if (mSearchLayout != null && mSearchBar != null) {
            mSearchLayout.syncPresetTags(mSearchBar.getText());
        }
        // Rebinding below picks up shared per-gallery reader/reset changes without
        // discarding every successful progress lookup after visiting any detail page.
        if (mAdapter != null && mHelper != null) mAdapter.onSourceDataSetChanged();
        boolean showingSubscriptionSnapshot = isBookmarkSubscriptionMode() && mBookmarkSubscriptionCoordinator != null
                && mBookmarkSubscriptionCoordinator.getRestoredSnapshot() != null;
        boolean ratingPolicyChanged = !showingSubscriptionSnapshot && mLastRequestedRatingMinimum >= 0 && mUrlBuilder != null
                && (mLastRequestedRatingMinimum != mUrlBuilder.getEffectiveMinRatingHundredths()
                || mLastRequestedPreciseRating != Settings.getEnablePreciseRatingFilter());
        if (ratingPolicyChanged && mHelper != null) {
            // A lower default needs galleries excluded by the earlier request; cached list stars
            // also cannot supply exact decimals when precise filtering has just been enabled.
            mHasFirstRefresh = true;
            mHelper.refresh();
        } else if (isBookmarkSubscriptionMode() && mBookmarkSubscriptionCoordinator != null
                && !showingSubscriptionSnapshot
                && !mBookmarkSubscriptionCoordinator.isLoading()
                && !mBookmarkSubscriptionCoordinator.matchesSubscriptions(
                EhDB.getSubscribedQuickSearch(), isGlobalSubscriptionMode()) && mHelper != null) {
            mHasFirstRefresh = true;
            mHelper.refresh();
        }
        if (mBookmarksDraw == null) {
            return;
        }
        mBookmarksDraw.resume();
        if (mSubscriptionDraw == null) {
            return;
        }
        mSubscriptionDraw.resume();
    }

    @Override
    public void onBackPressed() {
        if (popupWindow != null) {
            popupWindow.dismiss();
        }
        if (null != mShowcaseView) {
            return;
        }

        if (mMultiSelectMode) {
            exitMultiSelectMode();
            return;
        }

        if (null != mFabLayout && mFabLayout.isExpanded()) {
            mFabLayout.setExpanded(false);
            return;
        }

        if (filterOpen && filterTagList.size() > 1) {
            resetDownloadedOnlyModeForNewSearch();
            filterTagList.remove(filterTagList.size() - 1);
            mUrlBuilder.set(listToString(filterTagList), ListUrlBuilder.MODE_FILTER);
            onFilter(filterOpen, filterTagList.size());

            mUrlBuilder.setPageIndex(0);
            onUpdateUrlBuilder();
            mHelper.refresh();
            setState(STATE_NORMAL);
            return;
        }

        boolean handle;
        switch (mState) {
            default:
            case STATE_NORMAL:
                handle = checkDoubleClickExit();
                break;
            case STATE_SIMPLE_SEARCH:
            case STATE_SEARCH:
            case STATE_SEARCH_SHOW_LIST:
                setState(STATE_NORMAL);
                handle = true;
                break;
        }

        if (!handle) {
            finish();
        }
    }

    @Override
    public boolean onItemClick(EasyRecyclerView parent, View view, int position, long id) {
        return onItemClick(view, mAdapter != null ? mAdapter.getDataAt(position) : null);
    }

    public boolean onItemClick(View view, GalleryInfo gi) {
        if (null == mHelper || null == mRecyclerView) {
            return false;
        }
        if (gi == null) {
            return true;
        }
        if (null != alertDialog) {
            alertDialog.dismiss();
        }

        if (mMultiSelectMode) {
            toggleGallerySelection(gi);
            return true;
        }

        Bundle args = new Bundle();
        args.putString(GalleryDetailScene.KEY_ACTION, GalleryDetailScene.ACTION_GALLERY_INFO);
        args.putParcelable(GalleryDetailScene.KEY_GALLERY_INFO, gi);
        Announcer announcer = new Announcer(GalleryDetailScene.class).setArgs(args);
        View thumb;
        if (null != view && null != (thumb = EnterGalleryDetailTransaction.findCover(view))) {
            announcer.setTranHelper(new EnterGalleryDetailTransaction(thumb));
        }
        startScene(announcer);
        return true;
    }

    @Override
    public boolean onItemLongClick(EasyRecyclerView parent, View view, int position, long id) {
        GalleryInfo galleryInfo = mAdapter != null ? mAdapter.getDataAt(position) : null;
        if (Settings.getGalleryLongPressQuickDownload()
                && !mMultiSelectMode && galleryInfo != null && mAdapter != null
                && mAdapter.getType() == GalleryAdapterNew.TYPE_GRID
                && Settings.isThumbnailInfoBarEffective()
                && isInThumbnailActionZone(parent, view, true)) {
            LoadImageViewNew cover = view.findViewById(R.id.thumb_new);
            // Reserve this area for preview even if its image has not loaded yet.
            if (cover != null && !cover.mFailed) mThumbnailPreview.show(cover);
            return true;
        }
        if (tryStartDownloadFromLongPress(parent, view, galleryInfo)) {
            return true;
        }
        return onItemLongClick(galleryInfo, view);
    }

    private boolean tryStartDownloadFromLongPress(@NonNull EasyRecyclerView parent,
                                                  @Nullable View itemView,
                                                  @Nullable GalleryInfo galleryInfo) {
        if (!Settings.getGalleryLongPressQuickDownload() || mMultiSelectMode
                || itemView == null || galleryInfo == null || mAdapter == null) {
            return false;
        }

        int type = mAdapter.getType();
        boolean downloadFromWholeCover = type == GalleryAdapterNew.TYPE_LIST;
        boolean downloadFromThumbnailZones = type == GalleryAdapterNew.TYPE_GRID
                && Settings.isThumbnailInfoBarEffective();
        if (!downloadFromWholeCover && !downloadFromThumbnailZones) {
            return false;
        }

        View cover = itemView.findViewById(R.id.thumb_new);
        if (cover == null || cover.getWidth() <= 0 || cover.getHeight() <= 0) {
            return false;
        }

        Rect coverBounds = new Rect();
        cover.getDrawingRect(coverBounds);
        parent.offsetDescendantRectToMyCoords(cover, coverBounds);
        float touchX = parent.getTouchStartX();
        float touchY = parent.getTouchStartY();
        boolean insideCover = touchX >= coverBounds.left && touchX < coverBounds.right
                && touchY >= coverBounds.top && touchY < coverBounds.bottom;
        if (downloadFromWholeCover) {
            return insideCover && startGalleryDownload(galleryInfo);
        }

        return isInThumbnailActionZone(parent, itemView, false)
                && startGalleryDownload(galleryInfo);
    }

    // The bottom 18% of the cover and the entire information bar each split at the midpoint.
    private static boolean isInThumbnailActionZone(EasyRecyclerView parent, View itemView,
                                                    boolean leftHalf) {
        if (itemView == null) return false;
        float touchX = parent.getTouchStartX();
        float touchY = parent.getTouchStartY();
        View cover = itemView.findViewById(R.id.thumb_new);
        if (cover != null && cover.getWidth() > 0 && cover.getHeight() > 0) {
            Rect bounds = new Rect();
            cover.getDrawingRect(bounds);
            parent.offsetDescendantRectToMyCoords(cover, bounds);
            if (insideHorizontalHalf(bounds, touchX, leftHalf)
                    && touchY >= bounds.top + bounds.height() * 0.82f
                    && touchY < bounds.bottom) return true;
        }
        View infoBar = itemView.findViewById(R.id.thumbnail_info_bar);
        if (infoBar != null && infoBar.getVisibility() == View.VISIBLE
                && infoBar.getWidth() > 0 && infoBar.getHeight() > 0) {
            Rect infoBarBounds = new Rect();
            infoBar.getDrawingRect(infoBarBounds);
            parent.offsetDescendantRectToMyCoords(infoBar, infoBarBounds);
            return insideHorizontalHalf(infoBarBounds, touchX, leftHalf)
                    && touchY >= infoBarBounds.top && touchY < infoBarBounds.bottom;
        }
        return false;
    }

    private static boolean insideHorizontalHalf(Rect bounds, float x, boolean leftHalf) {
        float midpoint = bounds.left + bounds.width() * 0.5f;
        return x >= bounds.left && x < bounds.right
                && (leftHalf ? x < midpoint : x >= midpoint);
    }

    private boolean startGalleryDownload(@Nullable GalleryInfo galleryInfo) {
        MainActivity activity = getActivity2();
        if (!Settings.getGalleryLongPressQuickDownload()
                || galleryInfo == null || activity == null || mHelper == null) {
            return false;
        }
        CommonOperations.startDownload(activity, galleryInfo, false,
                newDownload -> showQuickDownloadNotice(galleryInfo.gid, newDownload));
        return true;
    }

    private void showQuickDownloadNotice(long gid, boolean newDownload) {
        View notice = mQuickDownloadNotice;
        ImageView icon = mQuickDownloadNoticeIcon;
        if (notice == null || icon == null) {
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        boolean repeated = notice.getVisibility() == View.VISIBLE
                && notice.getAlpha() > 0.0f;

        mQuickDownloadNoticeGeneration++;
        notice.removeCallbacks(mHideQuickDownloadNoticeRunnable);
        cancelQuickDownloadNoticeAnimation();
        mQuickDownloadUndoGid = gid;
        mQuickDownloadUndoRemovesEntry = newDownload;
        notice.setClickable(true);
        notice.setFocusable(true);
        notice.setVisibility(View.VISIBLE);
        CharSequence accessibilityMessage = getString(
                R.string.quick_download_undo_description);
        notice.setContentDescription(accessibilityMessage);
        notice.announceForAccessibility(accessibilityMessage);

        AnimatorSet animator = new AnimatorSet();
        if (repeated) {
            ObjectAnimator alpha = ObjectAnimator.ofFloat(
                    notice, View.ALPHA, notice.getAlpha(), 1.0f);
            ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                    notice, View.SCALE_X, notice.getScaleX(), 1.16f, 0.96f, 1.0f);
            ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                    notice, View.SCALE_Y, notice.getScaleY(), 1.16f, 0.96f, 1.0f);
            ObjectAnimator translationX = ObjectAnimator.ofFloat(
                    notice, View.TRANSLATION_X, notice.getTranslationX(), 0.0f);
            ObjectAnimator translationY = ObjectAnimator.ofFloat(
                    notice, View.TRANSLATION_Y, notice.getTranslationY(),
                    4.0f * density, 0.0f);
            ObjectAnimator iconAlpha = ObjectAnimator.ofFloat(
                    icon, View.ALPHA, icon.getAlpha(), 0.92f, 0.5f);
            animator.playTogether(alpha, scaleX, scaleY, translationX,
                    translationY, iconAlpha);
            animator.setDuration(QUICK_DOWNLOAD_NOTICE_REPEAT_DURATION_MS);
        } else {
            notice.setAlpha(0.0f);
            notice.setScaleX(0.76f);
            notice.setScaleY(0.76f);
            notice.setTranslationX(10.0f * density);
            notice.setTranslationY(-10.0f * density);
            icon.setAlpha(0.5f);

            ObjectAnimator alpha = ObjectAnimator.ofFloat(
                    notice, View.ALPHA, 0.0f, 1.0f);
            ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                    notice, View.SCALE_X, 0.76f, 1.08f, 1.0f);
            ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                    notice, View.SCALE_Y, 0.76f, 1.08f, 1.0f);
            ObjectAnimator translationX = ObjectAnimator.ofFloat(
                    notice, View.TRANSLATION_X, 10.0f * density, 0.0f);
            ObjectAnimator translationY = ObjectAnimator.ofFloat(
                    notice, View.TRANSLATION_Y, -10.0f * density, 0.0f);
            animator.playTogether(alpha, scaleX, scaleY, translationX, translationY);
            animator.setDuration(QUICK_DOWNLOAD_NOTICE_ENTER_DURATION_MS);
        }
        animator.setInterpolator(AnimationUtils.SLOW_FAST_SLOW_INTERPOLATOR);
        mQuickDownloadNoticeAnimator = animator;
        animator.start();
        notice.postDelayed(mHideQuickDownloadNoticeRunnable,
                QUICK_DOWNLOAD_NOTICE_DURATION_MS);
    }

    private void undoQuickDownload() {
        long gid = mQuickDownloadUndoGid;
        MainActivity activity = getActivity2();
        if (gid == -1L || activity == null) {
            return;
        }

        Intent intent = new Intent(activity, DownloadService.class);
        intent.setAction(mQuickDownloadUndoRemovesEntry
                ? DownloadService.ACTION_DELETE : DownloadService.ACTION_STOP);
        intent.putExtra(DownloadService.KEY_GID, gid);
        activity.startService(intent);
        hideQuickDownloadNotice();
        showTip(R.string.quick_download_undone, LENGTH_SHORT);
    }

    private void hideQuickDownloadNotice() {
        View notice = mQuickDownloadNotice;
        if (notice == null || notice.getVisibility() != View.VISIBLE) {
            clearQuickDownloadUndoAction();
            return;
        }

        notice.removeCallbacks(mHideQuickDownloadNoticeRunnable);
        cancelQuickDownloadNoticeAnimation();
        clearQuickDownloadUndoAction();
        final int generation = mQuickDownloadNoticeGeneration;
        float density = getResources().getDisplayMetrics().density;
        AnimatorSet animator = new AnimatorSet();
        animator.playTogether(
                ObjectAnimator.ofFloat(notice, View.ALPHA, notice.getAlpha(), 0.0f),
                ObjectAnimator.ofFloat(notice, View.SCALE_X, notice.getScaleX(), 0.84f),
                ObjectAnimator.ofFloat(notice, View.SCALE_Y, notice.getScaleY(), 0.84f),
                ObjectAnimator.ofFloat(notice, View.TRANSLATION_X,
                        notice.getTranslationX(), 6.0f * density),
                ObjectAnimator.ofFloat(notice, View.TRANSLATION_Y,
                        notice.getTranslationY(), -6.0f * density));
        animator.setDuration(QUICK_DOWNLOAD_NOTICE_EXIT_DURATION_MS);
        animator.setInterpolator(AnimationUtils.SLOW_FAST_INTERPOLATOR);
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (generation == mQuickDownloadNoticeGeneration
                        && mQuickDownloadNotice == notice) {
                    notice.setVisibility(View.GONE);
                }
            }
        });
        mQuickDownloadNoticeAnimator = animator;
        animator.start();
    }

    private void clearQuickDownloadUndoAction() {
        mQuickDownloadUndoGid = -1L;
        mQuickDownloadUndoRemovesEntry = false;
        if (mQuickDownloadNotice != null) {
            mQuickDownloadNotice.setClickable(false);
            mQuickDownloadNotice.setFocusable(false);
        }
    }

    private void cancelQuickDownloadNoticeAnimation() {
        AnimatorSet animator = mQuickDownloadNoticeAnimator;
        mQuickDownloadNoticeAnimator = null;
        if (animator != null) {
            animator.cancel();
        }
    }

    private void destroyQuickDownloadNotice() {
        View notice = mQuickDownloadNotice;
        if (notice != null) {
            notice.removeCallbacks(mHideQuickDownloadNoticeRunnable);
        }
        mQuickDownloadNoticeGeneration++;
        cancelQuickDownloadNoticeAnimation();
        clearQuickDownloadUndoAction();
        mQuickDownloadNotice = null;
        mQuickDownloadNoticeIcon = null;
    }

    public boolean onItemLongClick(GalleryInfo gi, View view) {
        final Context context = getEHContext();
        final MainActivity activity = getActivity2();
        if (null == context || null == activity || null == mHelper) {
            return false;
        }

        if (gi == null) {
            return true;
        }

        if (mMultiSelectMode) {
            toggleGallerySelection(gi);
            return true;
        }

        boolean downloaded = mDownloadManager.getDownloadState(gi.gid) != DownloadInfo.STATE_INVALID;
        boolean favourited = gi.favoriteSlot != -2;
        boolean hasMatchingBookmark = isBookmarkSubscriptionMode()
                && mBookmarkSubscriptionCoordinator != null
                && mBookmarkSubscriptionCoordinator.hasSearchForGallery(gi.gid);

        boolean watchLater = WatchLaterOperations.canAdd(gi) || EhDB.containWatchLater(gi.gid);
        final int watchLaterIndex = watchLater ? 3 : -1;
        final int bookmarkIndex = hasMatchingBookmark ? (watchLater ? 4 : 3) : -1;
        int menuSize = 3 + (watchLater ? 1 : 0) + (hasMatchingBookmark ? 1 : 0);
        CharSequence[] items = new CharSequence[menuSize];
        items[0] = context.getString(R.string.read);
        items[1] = context.getString(downloaded
                ? R.string.delete_downloads : R.string.download);
        items[2] = context.getString(favourited
                ? R.string.remove_from_favourites : R.string.add_to_favourites);

        int[] icons = new int[menuSize];
        icons[0] = R.drawable.v_book_open_x24;
        icons[1] = downloaded ? R.drawable.v_delete_x24 : R.drawable.v_download_x24;
        icons[2] = favourited ? R.drawable.v_heart_broken_x24 : R.drawable.v_heart_x24;

        if (watchLater) {
            items[watchLaterIndex] = context.getString(WatchLaterOperations.menuLabel(gi.gid));
            icons[watchLaterIndex] = WatchLaterOperations.menuIcon(gi.gid);
        }
        if (hasMatchingBookmark) {
            items[bookmarkIndex] = context.getString(R.string.search_corresponding_bookmarks);
            icons[bookmarkIndex] = R.drawable.v_magnify_x24;
        }

        @SuppressLint("InflateParams") LinearLayout linearLayout = (LinearLayout) getLayoutInflater2().inflate(R.layout.gallery_item_dialog_coustom_title, null);

        linearLayout.setOnClickListener(l -> onItemClick(view, gi));

        LoadImageViewNew imageViewNew = linearLayout.findViewById(R.id.dialog_thumb);

        imageViewNew.load(EhCacheKeyFactory.getThumbKey(gi.gid), gi.thumb);

        imageViewNew.setOnClickListener(l -> onItemClick(view, gi));

        buildChipGroup(gi, linearLayout.findViewById(R.id.tab_tag_flow));

        TextView textView = linearLayout.findViewById(R.id.title_text);
        textView.setText(EhUtils.getSuitableTitle(gi));
        textView.setOnClickListener(l -> {
            AppHelper.copyPlainText(EhUtils.getSuitableTitle(gi), getEHContext());
            Toast toast = Toast.makeText(getEHContext(), "标题文本已复制", Toast.LENGTH_SHORT);
            toast.setGravity(Gravity.CENTER, 0, 0);
            toast.show();
        });


        alertDialog = new AlertDialog.Builder(context)
//                .setTitle(EhUtils.getSuitableTitle(gi))
//                .setView(imageViewNew)
                .setCustomTitle(linearLayout)
                .setAdapter(new SelectItemWithIconAdapter(context, items, icons), (dialog, which) -> {
                    if (which == watchLaterIndex) {
                        WatchLaterOperations.toggle(context, gi);
                        return;
                    }
                    if (which == bookmarkIndex) {
                        if (mBookmarkSubscriptionCoordinator != null) {
                            ListUrlBuilder builder = mBookmarkSubscriptionCoordinator.searchForGallery(gi.gid);
                            if (builder != null) searchMatchingBookmarks(builder);
                            else showTip(R.string.gallery_list_no_more_data, LENGTH_SHORT);
                        }
                        return;
                    }
                    switch (which) {
                        case 0: // Read
                            Intent intent = new Intent(activity, GalleryActivity.class);
                            intent.putExtra(ReadingHistory.KEY_SOURCE, ReadingHistory.LIST);
                            intent.setAction(GalleryActivity.ACTION_EH);
                            intent.putExtra(GalleryActivity.KEY_GALLERY_INFO, gi);
                            startActivity(intent);
                            break;
                        case 1: // Download
                            if (downloaded) {
                                DownloadRemovalDialog.show(context, gi, mDownloadManager);
                            } else {
                                CommonOperations.startDownload(activity, gi, false);
                            }
                            break;
                        case 2: // Favorites
                            if (favourited) {
                                CommonOperations.removeFromFavorites(activity, gi, new RemoveFromFavoriteListener(context, activity.getStageId(), getTag()));
                            } else {
                                CommonOperations.addToFavorites(activity, gi, new AddToFavoriteListener(context, activity.getStageId(), getTag()), false);
                            }
                            break;
                    }
                }).show();
        return true;
    }

    private void onDownloadMembershipChanged() {
        if (mAdapter != null) {
            mAdapter.onSourceDataSetChanged();
        }
        if (isPopularMode() && mPopularResponseReady) updatePopularActions();
    }

    private void setDownloadedOnlyMode(boolean enabled, boolean showEmptyTip) {
        if (mDownloadedOnlyMode == enabled) {
            if (!enabled) {
                stopDownloadedPageScan(false);
            }
            return;
        }

        mDownloadedOnlyMode = enabled;
        stopDownloadedPageScan(false);
        mDownloadedBrowseGestureArmed = false;
        if (mAdapter != null) {
            mAdapter.onDownloadedOnlyModeChanged();
        }
        updateDownloadedOnlyFabState();

        if (mFabLayout != null && !mMultiSelectMode) {
            showNormalFabs(mFabLayout);
        }
        if (enabled && mHelper != null
                && (!mHelper.getData().isEmpty() || mHelper.hasNextPage())) {
            // Keep the recycler visible even when the projection is empty so an upward swipe at
            // the bottom can request the next group of result pages.
            mHelper.showContent();
        } else if (!enabled && mHelper != null && mHelper.getData().isEmpty()) {
            mHelper.showEmptyString();
        }
        if (enabled && showEmptyTip && mAdapter != null && mAdapter.getItemCount() == 0) {
            showTip(R.string.gallery_list_downloaded_only_empty, LENGTH_SHORT);
        }
        if (isPopularMode() && mPopularResponseReady) updatePopularProjection();
    }

    private void updateModeActions() {
        if (mAdapter != null) mAdapter.setBulkMetadata(mRatingLoading || mRatingSortMode);
        if (mFabLayout == null) return;
        int activeSortLabel = isPopularMode() ? R.string.gallery_rating_sort_restore
                : R.string.gallery_rating_sort_active;
        int sortIcon = mRatingSortMode ? R.drawable.v_star_x16 : R.drawable.v_star_outline_x16;
        int sortLabel = mRatingSortMode ? activeSortLabel : R.string.gallery_rating_sort;
        if (mRatingSortFab != null) {
            mRatingSortFab.setImageResource(sortIcon);
            CharSequence label = mRatingSortFab.getContext().getText(sortLabel);
            mRatingSortFab.setContentDescription(label);
            TooltipCompat.setTooltipText(mRatingSortFab, label);
        }
        if (mOutsideActions != null) {
            FloatingActionButton ratingActive = mOutsideActions.findViewById(R.id.rating_sort_active);
            ratingActive.setImageResource(sortIcon);
            CharSequence label = ratingActive.getContext().getText(sortLabel);
            ratingActive.setContentDescription(label);
            TooltipCompat.setTooltipText(ratingActive, label);
        }
        updateOutsideActions(true);
    }

    private void updateOutsideActions(boolean animate) {
        if (mOutsideActions == null || mFabLayout == null) return;
        boolean outside = canShowOutsideActions();
        boolean popular = outside && canUsePopularActions();
        boolean current = mPopularViewMode == PopularGalleryHistory.CURRENT;
        boolean menuVisible = hasVisibleMenuActions();
        boolean waitForOtherActions = outside && (menuVisible || isFabVisible(mSearchFab)
                || isFabVisible(mSearchOptionsFab));
        boolean showRatingShortcut = mShowActionFab && mRatingSortShortcutInRange && !mRatingLoading
                && mUrlBuilder != null && (!isPopularMode() || popular);
        boolean showSort = outside && (mRatingSortMode || showRatingShortcut);
        boolean showRefresh = outside && mShowActionFab && isBookmarkSubscriptionMode() && mSubscriptionStaleResult;
        mOutsideActions.update(mFabLayout.getPrimaryFab(), mPopularUpdatesMenu, mShowActionFab,
                animate && mState == STATE_NORMAL && !(mFabLayout.isExpanded() && menuVisible),
                waitForOtherActions, showSort, outside && mDownloadedOnlyMode, showRefresh,
                popular && (mPopularViewMode == PopularGalleryHistory.PREVIOUS || (current && mShowActionFab)),
                popular && (mPopularViewMode == PopularGalleryHistory.UPDATES || (current && mShowActionFab)));
    }

    private boolean hasVisibleMenuActions() {
        for (int i = 0; i < mFabLayout.getSecondaryFabCount(); i++) {
            View button = mFabLayout.getSecondaryFabAt(i);
            if (isFabVisible(button)) return true;
        }
        return false;
    }

    private static boolean isFabVisible(View button) {
        return button != null && button.getVisibility() == View.VISIBLE
                && button.getAlpha() > 0f && button.getScaleY() > 0f;
    }

    private boolean canShowOutsideActions() {
        return mFabLayout != null && mState == STATE_NORMAL && !mMultiSelectMode && !mFabLayout.isExpanded();
    }

    private boolean updateRatingSortShortcutRange(RecyclerView recyclerView) {
        int viewportHeight = recyclerView.getHeight() - recyclerView.getPaddingTop() - recyclerView.getPaddingBottom();
        int shortcutRange = viewportHeight * RATING_SORT_SHORTCUT_VIEWPORT_PERCENT / 100;
        boolean inRange = viewportHeight > 0 && recyclerView.getLayoutManager() != null
                && recyclerView.computeVerticalScrollOffset() <= shortcutRange;
        boolean changed = mRatingSortShortcutInRange != inRange;
        mRatingSortShortcutInRange = inRange;
        return changed;
    }

    private String ratingSortStatus() {
        String status = getString(isBookmarkSubscriptionMode() ? R.string.gallery_rating_sort_batch_status
                        : R.string.gallery_rating_sort_status,
                mHelper == null ? 0 : mHelper.getLoadedSourcePages(),
                mAdapter == null ? 0 : mAdapter.getRatingSourceData().size(),
                mAdapter == null ? 0 : mAdapter.getGalleryCount());
        if (isBookmarkSubscriptionMode() && mBookmarkSubscriptionCoordinator != null) {
            status += "\n" + getString(R.string.gallery_rating_sort_sources,
                    mBookmarkSubscriptionCoordinator.getSourcePagesRead());
        }
        return status;
    }

    private boolean supportsRatingMonthRange() {
        if (mUrlBuilder == null || mHelper == null || !mHelper.isLoadedFromStart()
                || !GalleryRatingSort.validTime(mHelper.getOldestLoadedPosted())) return false;
        int mode = mUrlBuilder.getMode();
        return mode == ListUrlBuilder.MODE_NORMAL || mode == ListUrlBuilder.MODE_TAG
                || mode == ListUrlBuilder.MODE_UPLOADER || mode == ListUrlBuilder.MODE_FILTER
                || mode == ListUrlBuilder.MODE_SUBSCRIPTION;
    }

    private GalleryRatingSortController getRatingSortController() {
        if (mRatingSortController == null) {
            mRatingSortController = new GalleryRatingSortController(new GalleryRatingSortController.Host() {
                @Override public List<GalleryInfo> galleries() {
                    return mAdapter == null ? Collections.emptyList() : mAdapter.getRatingSourceData();
                }
                @Override public boolean filterAllLoadedRatings() {
                    return mRetainsRatingCandidates && currentRatingMinimum() > 0;
                }
                @Override public List<GalleryInfo> galleriesInRange(int pages, String cutoff) {
                    if (mAdapter == null || mHelper == null) return Collections.emptyList();
                    if (pages <= 0 && cutoff == null) return mAdapter.getRatingSourceData();
                    Set<Long> included = new HashSet<>();
                    for (GalleryInfo gallery : mHelper.getLoadedRangeData(pages, cutoff)) included.add(gallery.gid);
                    List<GalleryInfo> result = new ArrayList<>();
                    for (GalleryInfo gallery : mAdapter.getRatingSourceData()) {
                        if (included.contains(gallery.gid)) result.add(gallery);
                    }
                    return result;
                }
                @Override public int loadedPages() { return mHelper == null ? 0 : mHelper.getLoadedSourcePages(); }
                @Override public String oldestPosted() { return mHelper == null ? null : mHelper.getOldestLoadedPosted(); }
                @Override public boolean hasNextPage() { return mHelper != null && mHelper.hasNextPage(); }
                @Override public boolean requestNextPage() { return mHelper != null && mHelper.requestNextPage(); }
                @Override public void cancelPageRequest() {
                    if (mRatingPagePipeline != null) mRatingPagePipeline.cancel();
                    if (mListRequest != null) mListRequest.cancel();
                    mListRequest = null;
                    if (mBookmarkSubscriptionCoordinator != null) mBookmarkSubscriptionCoordinator.pauseLoading();
                    if (mHelper != null) mHelper.cancelPageTask();
                }
                @Override public void loadingChanged(boolean loading) {
                    // Flush a partial subscription batch while the transition still suppresses
                    // automatic re-sorting of source callbacks.
                    if (!loading && mBookmarkSubscriptionCoordinator != null) {
                        mBookmarkSubscriptionCoordinator.pauseLoading();
                    }
                    mRatingLoading = loading;
                    if (!loading && mRatingPagePipeline != null) {
                        mRatingPagePipeline.cancel();
                        mRatingPagePipeline = null;
                    }
                    if (mAdapter != null) mAdapter.setMetadataRequestsPaused(loading);
                    if (mHelper != null) mHelper.setEnable(!loading);
                    if (mBookmarkSubscriptionCoordinator != null) {
                        mBookmarkSubscriptionCoordinator.setBulk(loading || mRatingSortMode);
                    }
                    updatePopularActions();
                }
                @Override public void progressChanged() {
                    if (mRatingProgressDialog != null) {
                        mRatingProgressDialog.setTitle(mRatingSortController.isReadingRatings()
                                ? R.string.gallery_rating_sort_ratings : R.string.gallery_rating_sort_loading);
                        mRatingProgressDialog.setMessage(ratingSortStatus());
                    }
                }
                @Override public void sorted(List<GalleryInfo> order, boolean incomplete) {
                    if (mAdapter == null || mRecyclerView == null) return;
                    commitRetainedRatingHistory();
                    if (mRatingConditionOnly) {
                        mRatingConditionOnly = false;
                        mAdapter.onSourceDataSetChanged();
                        if (mRatingProgressDialog != null) mRatingProgressDialog.dismiss();
                        mRatingProgressDialog = null;
                        updateModeActions();
                        if (incomplete) showTip(R.string.gallery_rating_sort_incomplete, LENGTH_LONG);
                        return;
                    }
                    int first = com.hippo.easyrecyclerview.LayoutManagerUtils
                            .getFirstVisibleItemPosition(mRecyclerView.getLayoutManager());
                    GalleryInfo anchor = mAdapter.getDataAt(first);
                    View anchorView = mRecyclerView.getLayoutManager().findViewByPosition(first);
                    int offset = anchorView == null ? 0 : anchorView.getTop() - mRecyclerView.getPaddingTop();
                    mRatingSortMode = true;
                    mRatingBrowseGestureArmed = false;
                    mRatingOrder.clear();
                    mRatingOrder.addAll(order);
                    mAdapter.onSourceDataSetChanged();
                    if (mRatingSortScrollToTop) {
                        mRecyclerView.scrollToPosition(0);
                        if (mSearchBarMover != null) mSearchBarMover.showSearchBar();
                        showActionFab();
                    }
                    else if (anchor != null) {
                        int position = mAdapter.findVisiblePosition(anchor.gid);
                        if (position >= 0) com.hippo.easyrecyclerview.LayoutManagerUtils.scrollToPositionWithOffset(
                                mRecyclerView.getLayoutManager(), position, offset);
                    }
                    mRatingSortScrollToTop = false;
                    if (mRatingProgressDialog != null) mRatingProgressDialog.dismiss();
                    mRatingProgressDialog = null;
                    updateModeActions();
                    if (mBookmarkSubscriptionCoordinator != null) mBookmarkSubscriptionCoordinator.setBulk(true);
                    if (incomplete) showTip(R.string.gallery_rating_sort_incomplete, LENGTH_LONG);
                }
            }, request -> mClient.execute(request), executorService);
            mRatingSortController.setRange(mRestoredRatingPages, mRestoredRatingCutoff);
        }
        return mRatingSortController;
    }

    private void stopRatingLoading() {
        if (mRatingSortController != null) mRatingSortController.cancel();
        if (mRatingProgressDialog != null) mRatingProgressDialog.dismiss();
        mRatingProgressDialog = null;
    }

    private void restoreRatingOrder() {
        boolean wasSorted = mRatingSortMode;
        mRestartRatingSortAfterRefresh = false;
        // Cancelling may publish a buffered subscription batch synchronously. Disable
        // the projection first so that its callback cannot start another sort.
        mRatingSortMode = false;
        mRatingConditionOnly = false;
        mRatingHistoryRebindPending = false;
        mRatingOrder.clear();
        mRestoredRatingPages = 0;
        mRestoredRatingCutoff = null;
        stopRatingLoading();
        if (mRatingSortController != null) mRatingSortController.setRange(0, null);
        if (mBookmarkSubscriptionCoordinator != null) mBookmarkSubscriptionCoordinator.setBulk(false);
        if (wasSorted && mAdapter != null) mAdapter.onSourceDataSetChanged();
        updateModeActions();
    }

    private void showRatingProgress() {
        if (mRatingProgressDialog != null && mRatingProgressDialog.isShowing()) return;
        Context context = getEHContext();
        if (context == null) return;
        mRatingProgressDialog = new AlertDialog.Builder(context)
                .setTitle(R.string.gallery_rating_sort_loading).setMessage(ratingSortStatus())
                .setNegativeButton(R.string.gallery_rating_sort_stop, (dialog, which) -> {
                    mRatingProgressDialog = null;
                    getRatingSortController().stopAndSort();
                }).create();
        mRatingProgressDialog.setCanceledOnTouchOutside(false);
        mRatingProgressDialog.setOnCancelListener(dialog -> {
            mRatingProgressDialog = null;
            getRatingSortController().stopAndSort();
        });
        mRatingProgressDialog.show();
    }

    private void onRatingSortClick() {
        if (!isPopularMode()) {
            showRatingSortDialog();
            return;
        }
        if (mHelper == null || mAdapter == null || mClient == null || mMultiSelectMode
                || !mPopularResponseReady || mPopularRequestInFlight || mRatingLoading
                || mHelper.isRefreshing()) return;
        if (mRatingSortMode) {
            restoreRatingOrder();
            return;
        }
        // Popular is one bounded snapshot. Sort its current projection (including updates-only)
        // without asking for a page/date range or showing a progress dialog.
        stopDownloadedPageScan(false);
        mRatingSortScrollToTop = true;
        getRatingSortController().start(0, null);
    }

    private void showRatingSortDialog() {
        Context context = getEHContext();
        if (context == null || mHelper == null || mAdapter == null || mClient == null) return;
        if (mRatingLoading) { showRatingProgress(); return; }
        if (mHelper.isRefreshing()) return;
        View content = LayoutInflater.from(context).inflate(R.layout.gallery_rating_sort_dialog, null);
        ((TextView) content.findViewById(R.id.rating_sort_status)).setText(ratingSortStatus());
        RadioGroup range = content.findViewById(R.id.rating_sort_range);
        RatingSortCountInput pages = new RatingSortCountInput(content.findViewById(R.id.rating_sort_page_count),
                content.findViewById(R.id.rating_sort_page_decrease), content.findViewById(R.id.rating_sort_page_increase),
                GalleryRatingSort.MAX_PAGES);
        RatingSortCountInput months = new RatingSortCountInput(content.findViewById(R.id.rating_sort_month_count),
                content.findViewById(R.id.rating_sort_month_decrease), content.findViewById(R.id.rating_sort_month_increase),
                GalleryRatingSort.MAX_MONTHS);
        boolean canLoad = mHelper.getLoadedSourcePages() > 0 && !isPopularMode()
                && mUrlBuilder.getMode() != ListUrlBuilder.MODE_IMAGE_SEARCH;
        boolean canUseMonths = supportsRatingMonthRange();
        content.findViewById(R.id.rating_sort_pages).setEnabled(canLoad);
        content.findViewById(R.id.rating_sort_months).setEnabled(canLoad && canUseMonths);
        if (isBookmarkSubscriptionMode()) ((TextView) content.findViewById(R.id.rating_sort_page_unit))
                .setText(R.string.gallery_rating_sort_batches);
        GalleryRatingSortController controller = getRatingSortController();
        pages.input.setText(String.valueOf(controller.targetPages() > 0 ? controller.targetPages()
                : Math.min(GalleryRatingSort.MAX_PAGES, mHelper.getLoadedSourcePages() + 5)));
        months.input.setText(String.valueOf(mRatingSortMonths));
        pages.input.setEnabled(false);
        months.input.setEnabled(false);
        // Include the native site filter when precise rating filtering is disabled.
        int searchMinimum = Math.max(mUrlBuilder.getEffectiveMinRatingHundredths(),
                mUrlBuilder.getSubscriptionMinRatingHundredths());
        RatingFilterControl ratingFilter = new RatingFilterControl(content,
                Math.max(275, searchMinimum),
                ignored -> {});
        ((TextView) content.findViewById(R.id.search_rating_current)).setText(
                getString(R.string.search_rating_current, SearchRating.format(searchMinimum)));
        content.findViewById(R.id.search_rating_current).setVisibility(View.VISIBLE);
        content.findViewById(R.id.search_rating_row).setVisibility(
                Settings.getEnablePreciseRatingFilter() ? View.VISIBLE : View.GONE);
        range.setOnCheckedChangeListener((group, id) -> {
            pages.input.setEnabled(canLoad && id == R.id.rating_sort_pages);
            months.input.setEnabled(canLoad && canUseMonths && id == R.id.rating_sort_months);
        });
        if (mRatingSortMode) {
            if (controller.cutoff() != null && canLoad && canUseMonths) range.check(R.id.rating_sort_months);
            else if (controller.targetPages() > 0 && canLoad) range.check(R.id.rating_sort_pages);
        }
        // RadioGroup only observes direct children; forward radio clicks from the inline rows.
        View.OnClickListener selectRange = view -> range.check(view.getId());
        content.findViewById(R.id.rating_sort_pages).setOnClickListener(selectRange);
        content.findViewById(R.id.rating_sort_months).setOnClickListener(selectRange);
        AlertDialog.Builder builder = new AlertDialog.Builder(context).setTitle(R.string.gallery_rating_sort)
                .setView(content).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.gallery_rating_sort_execute, null);
        if (mRatingSortMode) builder.setNeutralButton(R.string.dialog_action_restore,
                (dialog, which) -> restoreRatingOrder());
        AlertDialog dialog = builder.create();
        dialog.show();
        DialogActionLayout.placeNeutralAtStart(dialog);
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(view -> {
            int selection = range.getCheckedRadioButtonId();
            int target = 0;
            String date = null;
            if (selection != R.id.rating_sort_loaded) {
                RatingSortCountInput count = selection == R.id.rating_sort_pages ? pages : months;
                int value = count.readValue();
                if (value == 0) return;
                if (selection == R.id.rating_sort_pages) target = value;
                else {
                    mRatingSortMonths = value;
                    date = GalleryRatingSort.cutoff(ZonedDateTime.now(), value);
                }
            }
            stopDownloadedPageScan(false);
            mRatingSortScrollToTop = true;
            AppHelper.hideSoftInput(dialog);
            dialog.dismiss();
            ListUrlBuilder next = new ListUrlBuilder();
            next.set(mUrlBuilder);
            if (Settings.getEnablePreciseRatingFilter())
                next.setMinRatingHundredths(ratingFilter.getMinimumRating());
            applyRatingSearch(next, true, target, date);
        });
    }

    private static final class RatingSortCountInput {
        final EditText input;
        private final int maximum;

        RatingSortCountInput(EditText input, View decrease, View increase, int maximum) {
            this.input = input;
            this.maximum = maximum;
            decrease.setOnClickListener(v -> step(-1));
            increase.setOnClickListener(v -> step(1));
        }

        private int parseValue() {
            return Integer.parseInt(input.getText().toString().trim());
        }

        int readValue() {
            try {
                int value = parseValue();
                if (value >= 1 && value <= maximum) return value;
                input.setError(input.getContext().getText(R.string.error_out_of_range));
            } catch (NumberFormatException error) {
                input.setError(input.getContext().getText(R.string.error_invalid_number));
            }
            return 0;
        }

        private void step(int delta) {
            int value;
            try {
                value = parseValue() + delta;
            } catch (NumberFormatException error) {
                value = 1;
            }
            input.setText(String.valueOf(Math.max(1, Math.min(maximum, value))));
            input.setSelection(input.length());
        }
    }

    private int currentRatingMinimum() {
        return mUrlBuilder == null ? 0 : Math.max(mUrlBuilder.getEffectiveMinRatingHundredths(),
                mUrlBuilder.getSubscriptionMinRatingHundredths());
    }

    /** Both entry points commit the same search value, retaining candidates whenever complete. */
    private void applyRatingSearch(ListUrlBuilder next, boolean sort, int pages, String cutoff) {
        int minimum = Math.max(next.getEffectiveMinRatingHundredths(), next.getSubscriptionMinRatingHundredths());
        boolean changed = currentRatingMinimum() != minimum;
        boolean reuse = !changed || (mRetainsRatingCandidates && mRatingSearchCoverage.contains(minimum));
        int loadedPages = mHelper.getLoadedSourcePages();
        stopRatingLoading();
        if (mListRequest != null) mListRequest.cancel();
        mListRequest = null;
        mHelper.cancelPageTask();
        mUrlBuilder.set(next);
        mLastRequestedRatingMinimum = mUrlBuilder.getEffectiveMinRatingHundredths();
        mLastRequestedPreciseRating = Settings.getEnablePreciseRatingFilter();
        onUpdateUrlBuilder();
        mRatingConditionOnly = false;
        if (!reuse) {
            mRatingSortMode = false;
            mRatingOrder.clear();
            mRestartRatingSortAfterRefresh = sort;
            // Rebuild the same amount of already-loaded work when sorting "loaded results".
            mPendingRatingPages = pages > 0 || cutoff != null ? pages : loadedPages;
            mPendingRatingCutoff = cutoff;
            mHelper.refresh();
            return;
        }
        mHelper.firstHref = next.applyRatingToContinuation(mHelper.firstHref);
        mHelper.prevHref = next.applyRatingToContinuation(mHelper.prevHref);
        mHelper.nextHref = next.applyRatingToContinuation(mHelper.nextHref);
        mHelper.lastHref = next.applyRatingToContinuation(mHelper.lastHref);
        if (changed && SeenGalleryHistory.supports(mUrlBuilder)) {
            mSeenSearch = null;
            mRatingHistoryRebindPending = true;
            mSeenProjection.reset();
            mSeenNewGids.clear();
            startGalleryHistory(false);
        }
        if (mAdapter != null) mAdapter.onSourceDataSetChanged();
        if (sort) {
            showRatingProgress();
            getRatingSortController().start(pages, cutoff);
        } else if (minimum > 0 && mAdapter != null && mAdapter.getRatingSourceData().stream()
                .anyMatch(gallery -> !gallery.hasApiRating() || gallery.firstGid == null)) {
            // Enrich candidates without replacing the website order or repeating the HTML search.
            mRatingConditionOnly = true;
            showRatingProgress();
            getRatingSortController().start(0, null);
        } else {
            commitRetainedRatingHistory();
            if (mAdapter != null) mAdapter.onSourceDataSetChanged();
        }
    }

    /** Seed the new logical search with its cached prefix before committing later pages to it. */
    private void commitRetainedRatingHistory() {
        if (!mRatingHistoryRebindPending || mHelper == null) return;
        mRatingHistoryRebindPending = false;
        GalleryListParser.Result cached = new GalleryListParser.Result();
        cached.rawGalleries = new ArrayList<>(mHelper.getData());
        cached.galleryInfoList = new ArrayList<>();
        for (GalleryInfo gallery : cached.rawGalleries) {
            cached.rawPublicationTimes.put(gallery.gid, gallery.posted);
            if (SearchRating.matches(gallery.rating, currentRatingMinimum())) cached.galleryInfoList.add(gallery);
        }
        cached.rawSeenState = GallerySeenState.empty().observe(cached.rawGalleries);
        cached.rawTailPosted = mHelper.getOldestLoadedPosted();
        boolean hasMore = mHelper.hasNextPage();
        GalleryListHelper helper = mHelper;
        withGalleryHistory(cached, () -> mHelper == helper && mAdapter != null, confirmed -> {
            if (!recordSeenGalleryPage(cached, hasMore, confirmed)) return;
            mSeenProjection.reset();
            mSeenNewGids.clear();
            mSeenNewGids.addAll(mSeenSearch.newGids());
            mAdapter.onSourceDataSetChanged();
        });
    }

    private void executeListRequest(EhRequest request) {
        if (mListRequest != null) mListRequest.cancel();
        mListRequest = request.setBulk(mRatingLoading || mRatingSortMode);
        if (mRatingLoading && request.getMethod() == EhClient.METHOD_GET_GALLERY_LIST
                && !isPopularMode() && !isBookmarkSubscriptionMode()) {
            if (mRatingPagePipeline == null) mRatingPagePipeline = new GalleryListRequestPipeline(
                    next -> mClient.execute(next), raw -> mRatingSortController != null
                            && mRatingSortController.shouldPrefetch(raw));
            mRatingPagePipeline.execute(request);
        } else mClient.execute(request);
    }

    void resetDownloadedOnlyModeForNewSearch() {
        restoreRatingOrder();
        if (mRatingSortController != null) mRatingSortController.clearRatings();
        setDownloadedOnlyMode(false, false);
    }

    private void updateDownloadedOnlyFabState() {
        if (mDownloadedOnlyFab == null) {
            return;
        }
        mDownloadedOnlyFab.setImageResource(mDownloadedOnlyMode
                ? R.drawable.v_download_box_dark_x24
                : R.drawable.v_download_box_outline_dark_x24);
    }

    private boolean isPopularMode() {
        return mUrlBuilder != null && mUrlBuilder.getMode() == ListUrlBuilder.MODE_WHATS_HOT;
    }

    private boolean canUsePopularActions() {
        return isPopularMode() && mPopularResponseReady && !mPopularRequestInFlight
                && !mMultiSelectMode && !mRatingLoading;
    }

    private void updatePopularActions() {
        if (mFabLayout == null) return;
        if (!isPopularMode() || mPopularRequestInFlight) cancelPopularNoUpdatesNotice();
        if (mOutsideActions == null) return;
        boolean popular = isPopularMode();
        mFabLayout.setSecondaryFabVisibilityAt(FAB_POPULAR_UPDATES, popular);
        mFabLayout.setSecondaryFabVisibilityAt(FAB_POPULAR_PREVIOUS, popular);
        boolean enabled = canUsePopularActions();
        int updatesText = mPopularViewMode == PopularGalleryHistory.UPDATES
                ? R.string.popular_show_all : R.string.popular_updates_only;
        int previousText = mPopularViewMode == PopularGalleryHistory.PREVIOUS
                ? R.string.popular_return_current : R.string.popular_previous;
        mPopularUpdatesMenu.setEnabled(enabled);
        mPopularPreviousMenu.setEnabled(enabled);
        int previousIcon = mPopularViewMode == PopularGalleryHistory.PREVIOUS
                ? R.drawable.v_history_off_x24 : R.drawable.v_history_dark_x24;
        if (mPopularViewMode == PopularGalleryHistory.UPDATES) {
            int total = mPopularHistory != null
                    ? mPopularHistory.galleries(PopularGalleryHistory.CURRENT).size()
                    : mHelper != null ? mHelper.size() : 0;
            int filtered = mAdapter != null ? mAdapter.getGalleryCount()
                    : mPopularHistory != null ? mPopularHistory.galleries(PopularGalleryHistory.UPDATES).size() : 0;
            updatePopularCountAction(mPopularUpdates, filtered, total);
            updatePopularCountAction(mPopularUpdatesMenu, filtered, total);
        } else {
            updatePopularAction(mPopularUpdates, R.drawable.v_popular_updates_x24, updatesText);
            updatePopularAction(mPopularUpdatesMenu, R.drawable.v_popular_updates_x24, updatesText);
        }
        updatePopularAction(mPopularPrevious, previousIcon, previousText);
        updatePopularAction(mPopularPreviousMenu, previousIcon, previousText);
        updateModeActions();
    }

    private void updatePopularAction(FloatingActionButton button, int icon, int description) {
        button.setMaxImageSize(Math.round(24 * button.getResources().getDisplayMetrics().density));
        button.setImageResource(icon);
        CharSequence label = button.getContext().getText(description);
        button.setContentDescription(label);
        TooltipCompat.setTooltipText(button, label);
    }

    private void updatePopularCountAction(FloatingActionButton button, int filtered, int total) {
        GalleryCountDrawable icon = button.getDrawable() instanceof GalleryCountDrawable
                ? (GalleryCountDrawable) button.getDrawable() : new GalleryCountDrawable(button.getContext());
        icon.setCounts(filtered, total);
        int size = button.getSize() == FloatingActionButton.SIZE_MINI ? 28 : 32;
        button.setMaxImageSize(Math.round(size * button.getResources().getDisplayMetrics().density));
        if (button.getDrawable() != icon) button.setImageDrawable(icon);
        CharSequence label = button.getContext().getString(R.string.popular_show_all_count, filtered, total);
        button.setContentDescription(label);
        TooltipCompat.setTooltipText(button, label);
    }

    private void cancelPopularNoUpdatesNotice() {
        if (mOutsideActions != null) mOutsideActions.cancelNoUpdatesNotice();
    }

    private void showPopularNoUpdatesNotice() {
        if (mOutsideActions != null) mOutsideActions.showNoUpdatesNotice();
    }

    private void loadPopularHistory(int site, Runnable continuation) {
        if (mPopularHistory != null && mPopularHistorySite == site) {
            continuation.run();
            return;
        }
        MainActivity activity = getActivity2();
        if (activity == null) return;
        File directory = activity.getFilesDir();
        PopularGalleryHistory.IO.execute(() -> {
            PopularGalleryHistory history = new PopularGalleryHistory(directory, site);
            history.load();
            activity.runOnUiThread(() -> {
                if (mRecyclerView == null || !isPopularMode() || Settings.getGallerySite() != site) return;
                if (mPopularHistory == null || mPopularHistorySite != site) {
                    if (mPopularHistorySite != -1 && mPopularHistorySite != site) {
                        mPopularRepeatedExpanded = false;
                    }
                    mPopularHistory = history;
                    mPopularHistorySite = site;
                }
                continuation.run();
            });
        });
    }

    private void togglePopularView(int mode) {
        if (!isPopularMode() || !mPopularResponseReady || mPopularHistory == null
                || mPopularRequestInFlight || mMultiSelectMode) return;
        if (mPopularViewMode != mode && !mPopularHistory.hasPrevious()) {
            showTip(R.string.popular_no_previous, LENGTH_SHORT);
            return;
        }
        if (mPopularViewMode != mode && mPopularHistory.galleries(PopularGalleryHistory.UPDATES).isEmpty()) {
            showTip(R.string.popular_page_no_updates, LENGTH_SHORT);
            return;
        }
        cancelPopularNoUpdatesNotice();
        mPopularRepeatedExpanded = false;
        mPopularViewMode = mPopularViewMode == mode ? PopularGalleryHistory.CURRENT : mode;
        updatePopularProjection();
        if (mRatingSortMode) getRatingSortController().restart();
        if (mRecyclerView != null) {
            mRecyclerView.stopScroll();
            mRecyclerView.scrollToPosition(0);
        }
        showActionFab();
    }

    private List<GalleryInfo> getPopularDisplayGalleries() {
        List<GalleryInfo> galleries = mPopularHistory.galleries(mPopularViewMode);
        if (mPopularViewMode == PopularGalleryHistory.UPDATES && mPopularRepeatedExpanded) {
            galleries.addAll(mPopularHistory.repeatedGalleries());
        }
        galleries.removeIf(gallery -> !SearchRating.matches(
                gallery.rating, mUrlBuilder.getEffectiveMinRatingHundredths()));
        return galleries;
    }

    private void updatePopularProjection() {
        if (mAdapter == null || mHelper == null) return;
        mAdapter.onSourceDataSetChanged();
        mHelper.setEmptyString(getString(mPopularViewMode == PopularGalleryHistory.UPDATES
                ? R.string.popular_no_updates : R.string.gallery_list_empty_hit));
        if (mAdapter.getItemCount() == 0 && !mDownloadedOnlyMode) mHelper.showEmptyString(false);
        else mHelper.showContent(false);
        updatePopularActions();
    }

    private int getDownloadedPageScanLimit() {
        return isBookmarkSubscriptionMode()
                ? DOWNLOADED_SUBSCRIPTION_SCAN_PAGE_LIMIT
                : DOWNLOADED_SCAN_PAGE_LIMIT;
    }

    private void prepareDownloadedPageScan() {
        if (mRatingLoading || mRatingSortMode || !mDownloadedOnlyMode || mDownloadedPageScanActive || mAdapter == null) {
            return;
        }
        mDownloadedPageScanActive = true;
        mDownloadedBrowseGestureArmed = false;
        mDownloadedPageScanLimit = getDownloadedPageScanLimit();
        mDownloadedPageScanRemaining = mDownloadedPageScanLimit;
        mDownloadedPageScanBaselineGids.clear();
        mAdapter.addVisibleGidsTo(mDownloadedPageScanBaselineGids);
    }

    private void startDownloadedPageScan() {
        if (mRatingLoading || !mDownloadedOnlyMode || mDownloadedPageScanActive || mHelper == null) {
            return;
        }
        if (!mHelper.hasNextPage()) {
            showTip(R.string.gallery_list_no_more_data, LENGTH_SHORT);
            return;
        }
        if (mRatingSortMode) {
            mDownloadedBrowseGestureArmed = false;
            mRatingBrowseGestureArmed = false;
            mHelper.requestNextPage();
            return;
        }
        prepareDownloadedPageScan();
        if (!mDownloadedPageScanActive || !mHelper.requestNextPage()) {
            stopDownloadedPageScan(false);
        }
    }

    private void onDownloadedPageScanPageLoaded() {
        if (!mDownloadedPageScanActive || !mDownloadedOnlyMode || mAdapter == null) {
            return;
        }

        mDownloadedPageScanRemaining--;
        if (mAdapter.hasVisibleGidOutside(mDownloadedPageScanBaselineGids)) {
            stopDownloadedPageScan(false);
            return;
        }

        if (mDownloadedPageScanRemaining <= 0 || mHelper == null
                || !mHelper.hasNextPage()) {
            stopDownloadedPageScan(true);
            return;
        }

        EasyRecyclerView recyclerView = mRecyclerView;
        if (recyclerView == null) {
            stopDownloadedPageScan(false);
            return;
        }
        recyclerView.post(() -> {
            if (mDownloadedPageScanActive && mDownloadedOnlyMode
                    && mHelper != null && !mHelper.requestNextPage()) {
                stopDownloadedPageScan(true);
            }
        });
    }

    private void stopDownloadedPageScan(boolean showNotFoundTip) {
        int attemptedPages = mDownloadedPageScanLimit - mDownloadedPageScanRemaining;
        boolean wasActive = mDownloadedPageScanActive;
        mDownloadedPageScanActive = false;
        mDownloadedPageScanRemaining = 0;
        mDownloadedPageScanLimit = 0;
        mDownloadedPageScanBaselineGids.clear();
        if (showNotFoundTip && mDownloadedOnlyMode && mHelper != null
                && mHelper.hasNextPage()) {
            mHelper.showContent();
        }
        if (showNotFoundTip && wasActive && attemptedPages > 0) {
            showTip(getString(R.string.gallery_list_downloaded_only_not_found,
                    attemptedPages), LENGTH_SHORT);
        }
    }

    private void handleDownloadedOnlyBrowseTouch(@NonNull MotionEvent event) {
        if (!mDownloadedOnlyMode || mDownloadedPageScanActive || mRecyclerView == null) {
            mDownloadedBrowseTouchDownY = Float.NaN;
            return;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mDownloadedBrowseTouchDownY = event.getY();
                mDownloadedBrowseGestureArmed = true;
                break;
            case MotionEvent.ACTION_UP:
                if (!Float.isNaN(mDownloadedBrowseTouchDownY)
                        && mDownloadedBrowseTouchDownY - event.getY() >= mHideActionFabSlop
                        && !mRecyclerView.canScrollVertically(1)) {
                    startDownloadedPageScan();
                }
                if (mRecyclerView.getScrollState() == RecyclerView.SCROLL_STATE_IDLE) {
                    mDownloadedBrowseGestureArmed = false;
                }
                mDownloadedBrowseTouchDownY = Float.NaN;
                break;
            case MotionEvent.ACTION_CANCEL:
                mDownloadedBrowseTouchDownY = Float.NaN;
                mDownloadedBrowseGestureArmed = false;
                break;
            default:
                break;
        }
    }

    private void enterMultiSelectMode() {
        mMultiSelectMode = true;
        updateMultiSelectFabState(true);
    }

    private void toggleGallerySelection(@NonNull GalleryInfo galleryInfo) {
        if (mRangeSelection.isPending()) {
            mRangeSelection.onGalleryClick(galleryInfo.gid, getDisplayedGalleryGids(), mSelectedGids);
            refreshRangeSelection();
            return;
        }
        if (!mSelectedGids.remove(galleryInfo.gid)) {
            mSelectedGids.add(galleryInfo.gid);
        }
        notifyGallerySelectionChanged(galleryInfo.gid);
    }

    @SuppressLint("NotifyDataSetChanged")
    private void exitMultiSelectMode() {
        mMultiSelectMode = false;
        mRangeSelection.clear();
        mSelectedGids.clear();
        if (mAdapter != null) {
            mAdapter.notifyDataSetChanged();
        }
        updateMultiSelectFabState(true);
    }

    private void updateMultiSelectFabState(boolean animation) {
        FabLayout fabLayout = mFabLayout;
        FloatingActionButton multiSelectFab = mMultiSelectFab;
        if (fabLayout == null || multiSelectFab == null) {
            return;
        }

        multiSelectFab.setImageResource(mMultiSelectMode
                ? R.drawable.v_return_curve_dark_x24 : R.drawable.v_check_all_dark_x24);

        if (mMultiSelectMode) {
            fabLayout.setSecondaryFabVisibilityAt(FAB_MULTI_SELECT_RANGE, true);
            fabLayout.setSecondaryFabVisibilityAt(FAB_MULTI_SELECT_DOWNLOAD, true);
            fabLayout.setSecondaryFabVisibilityAt(FAB_MULTI_SELECT_DELETE, true);
            fabLayout.setSecondaryFabVisibilityAt(FAB_MULTI_SELECT_WATCH_LATER, true);
            fabLayout.setSecondaryFabVisibilityAt(FAB_MULTI_SELECT, true);
            fabLayout.setSecondaryFabVisibilityAt(FAB_TAG_FILTER, false);
            fabLayout.setSecondaryFabVisibilityAt(FAB_GO_TO, false);
            fabLayout.setSecondaryFabVisibilityAt(FAB_REFRESH, false);
            fabLayout.setSecondaryFabVisibilityAt(FAB_RANDOM, false);
            fabLayout.setSecondaryFabVisibilityAt(FAB_DOWNLOADED_ONLY, false);
            fabLayout.setSecondaryFabVisibilityAt(FAB_RATING_SORT, false);
            fabLayout.setAutoCancel(false);
            updatePopularActions();
            fabLayout.setExpanded(true, animation);
        } else {
            fabLayout.setAutoCancel(true);
            fabLayout.setExpanded(false, animation);
            if (animation) {
                fabLayout.postDelayed(() -> {
                    if (!mMultiSelectMode && mFabLayout == fabLayout) {
                        showNormalFabs(fabLayout);
                    }
                }, ANIMATE_TIME);
            } else {
                showNormalFabs(fabLayout);
            }
        }
    }

    private void showNormalFabs(@NonNull FabLayout fabLayout) {
        fabLayout.setSecondaryFabVisibilityAt(FAB_MULTI_SELECT_RANGE, false);
        fabLayout.setSecondaryFabVisibilityAt(FAB_MULTI_SELECT_DOWNLOAD, false);
        fabLayout.setSecondaryFabVisibilityAt(FAB_MULTI_SELECT_DELETE, false);
        fabLayout.setSecondaryFabVisibilityAt(FAB_MULTI_SELECT_WATCH_LATER, false);
        fabLayout.setSecondaryFabVisibilityAt(FAB_MULTI_SELECT, true);
        fabLayout.setSecondaryFabVisibilityAt(FAB_TAG_FILTER, !isPopularMode());
        fabLayout.setSecondaryFabVisibilityAt(FAB_GO_TO, !mDownloadedOnlyMode && !isPopularMode());
        fabLayout.setSecondaryFabVisibilityAt(FAB_REFRESH, true);
        fabLayout.setSecondaryFabVisibilityAt(FAB_RANDOM, true);
        fabLayout.setSecondaryFabVisibilityAt(FAB_DOWNLOADED_ONLY, true);
        fabLayout.setSecondaryFabVisibilityAt(FAB_RATING_SORT, true);
        updatePopularActions();
    }

    private List<Long> getDisplayedGalleryGids() {
        List<Long> gids = new ArrayList<>();
        if (mAdapter != null) {
            for (int i = 0; i < mAdapter.getItemCount(); i++) {
                GalleryInfo gallery = mAdapter.getDataAt(i);
                gids.add(gallery != null ? gallery.gid : null);
            }
        }
        return gids;
    }

    @SuppressLint("NotifyDataSetChanged")
    private void refreshRangeSelection() {
        if (mAdapter != null) mAdapter.notifyDataSetChanged();
        Context context = getEHContext();
        if (mRangeSelection.isPending() && context != null) {
            Toast.makeText(context, mRangeSelection.getHint(), Toast.LENGTH_SHORT).show();
        }
    }

    private void notifyGallerySelectionChanged(long gid) {
        if (mAdapter == null) {
            return;
        }
        int position = mAdapter.findVisiblePosition(gid);
        if (position >= 0) {
            mAdapter.notifyItemChanged(position);
        }
    }

    @NonNull
    private List<GalleryInfo> getSelectedGalleriesInDisplayOrder() {
        List<GalleryInfo> galleries = new ArrayList<>();
        if (mHelper == null) {
            return galleries;
        }
        List<GalleryInfo> source = isPopularMode() && mPopularResponseReady && mPopularHistory != null
                ? getPopularDisplayGalleries() : mHelper.getData();
        for (GalleryInfo galleryInfo : source) {
            if (galleryInfo != null && mSelectedGids.contains(galleryInfo.gid)) {
                galleries.add(galleryInfo);
            }
        }
        return galleries;
    }

    @NonNull
    private List<GalleryInfo> getSelectedGalleriesOldestFirst() {
        List<GalleryInfo> galleries = getSelectedGalleriesInDisplayOrder();
        Collections.sort(galleries, (first, second) -> {
            if (TextUtils.isEmpty(first.posted)) {
                return TextUtils.isEmpty(second.posted) ? 0 : -1;
            }
            if (TextUtils.isEmpty(second.posted)) {
                return 1;
            }
            return first.posted.compareTo(second.posted);
        });
        return galleries;
    }

    private void batchDownloadSelected(@NonNull MainActivity activity) {
        List<GalleryInfo> galleries = getSelectedGalleriesOldestFirst();
        if (galleries.isEmpty()) {
            return;
        }
        exitMultiSelectMode();
        CommonOperations.restartDownload(activity, galleries, false);
    }

    private void showBatchDeleteDownloadDialog(@NonNull Context context) {
        List<DownloadInfo> downloadInfos = new ArrayList<>();
        for (long gid : mSelectedGids) {
            DownloadInfo downloadInfo = mDownloadManager.getDownloadInfo(gid);
            if (downloadInfo != null) {
                downloadInfos.add(downloadInfo);
            }
        }
        DownloadRemovalDialog.show(context, downloadInfos, mDownloadManager,
                this::exitMultiSelectMode);
    }

    private void searchMatchingBookmarks(ListUrlBuilder builder) {
        builder.setPageIndex(0);
        Bundle args = new Bundle();
        args.putString(KEY_ACTION, ACTION_LIST_URL_BUILDER);
        args.putParcelable(KEY_LIST_URL_BUILDER, builder);
        startScene(new Announcer(BookmarkSearchResultScene.class).setArgs(args));
    }


    @Override
    public void onClick(View v) {
        if (v == mSearchOptionsFab) {
            if (!mMultiSelectMode && mState != STATE_NORMAL) {
                setState(mState == STATE_SEARCH ? STATE_SEARCH_SHOW_LIST : STATE_SEARCH);
            }
            return;
        }
        if (STATE_NORMAL != mState && null != mSearchBar) {
            mSearchBar.applySearch(false);
            hideSoftInput();
        }
    }

    @Override
    public void onClickPrimaryFab(FabLayout view, FloatingActionButton fab) {
        if (mMultiSelectMode) {
            exitMultiSelectMode();
            return;
        }
        if (STATE_NORMAL == mState) {
            view.toggle();
        }

    }

    private void showGoToDialog() {
        Context context = getEHContext();

        if (null == context || null == mHelper) {
            return;
        }

        if (mHelper.mPages < 0) {
            showDateJumpDialog(context);
        } else {
            showPageJumpDialog(context);
        }
    }

    private void showDateJumpDialog(Context context) {
        if (mHelper == null) {
            return;
        }
        if (mHelper.nextHref == null || mHelper.nextHref.isEmpty()) {
//            if ((mHelper.nextHref == null || mHelper.nextHref.isEmpty())&&(mHelper.prevHref == null || mHelper.prevHref.isEmpty())) {
            Toast.makeText(getEHContext(), R.string.gallery_list_no_more_data, Toast.LENGTH_LONG).show();
            return;
        }
        if (jumpSelectorDialog == null) {
            LinearLayout linearLayout = (LinearLayout) getLayoutInflater().inflate(R.layout.gallery_list_date_jump_dialog, null);
            mJumpDateSelector = linearLayout.findViewById(R.id.gallery_list_jump_date);
            mJumpDateSelector.setOnTimeSelectedListener(this::onTimeSelected);
            jumpSelectorDialog = new AlertDialog.Builder(context).setView(linearLayout).create();
        }
        mJumpDateSelector.setFoundMessage(mHelper.resultCount);
        jumpSelectorDialog.show();
    }

    private void showPageJumpDialog(Context context) {
        final int page = mHelper.getPageForTop();
        final int pages = mHelper.getPages();
        String hint = getString(R.string.go_to_hint, page + 1, pages);
        final EditTextDialogBuilder builder = new EditTextDialogBuilder(context, null, hint);
        builder.getEditText().setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        final AlertDialog dialog = builder.setTitle(R.string.go_to)
                .setPositiveButton(android.R.string.ok, null)
                .show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (null == mHelper) {
                dialog.dismiss();
                return;
            }

            String text = builder.getText().trim();
            int goTo;
            try {
                goTo = Integer.parseInt(text) - 1;
            } catch (NumberFormatException e) {
                builder.setError(getString(R.string.error_invalid_number));
                return;
            }
            if (goTo < 0 || goTo >= pages) {
                builder.setError(getString(R.string.error_out_of_range));
                return;
            }
            builder.setError(null);
            mHelper.goTo(goTo);
            AppHelper.hideSoftInput(dialog);
            dialog.dismiss();
        });
    }

    private void onTimeSelected(String urlAppend) {
        Log.d(TAG, urlAppend);
        if (urlAppend.isEmpty() || mHelper == null || jumpSelectorDialog == null || mUrlBuilder == null) {
            return;
        }
        jumpSelectorDialog.dismiss();
        mHelper.nextHref = mUrlBuilder.jumpHrefBuild(mHelper.nextHref, urlAppend);
        mHelper.goTo(-996);
    }

    @Override
    public void onClickSecondaryFab(FabLayout view, FloatingActionButton fab, int position) {
        if (null == mHelper) {
            return;
        }

        switch (position) {
            case FAB_MULTI_SELECT_RANGE:
                if (mMultiSelectMode) {
                    mRangeSelection.start(getDisplayedGalleryGids(), mSelectedGids);
                    refreshRangeSelection();
                }
                return;
            case FAB_MULTI_SELECT_DOWNLOAD: {
                MainActivity activity = getActivity2();
                if (mMultiSelectMode && activity != null) {
                    batchDownloadSelected(activity);
                }
                return;
            }
            case FAB_MULTI_SELECT_DELETE: {
                Context context = getEHContext();
                if (mMultiSelectMode && context != null) {
                    showBatchDeleteDownloadDialog(context);
                }
                return;
            }
            case FAB_MULTI_SELECT_WATCH_LATER: {
                Context context = getEHContext();
                if (mMultiSelectMode && context != null) {
                    List<GalleryInfo> galleries = getSelectedGalleriesInDisplayOrder();
                    if (!galleries.isEmpty()) {
                        WatchLaterOperations.addAll(context, galleries);
                        exitMultiSelectMode();
                    }
                }
                return;
            }
            case FAB_MULTI_SELECT:
                if (mMultiSelectMode) {
                    exitMultiSelectMode();
                } else {
                    enterMultiSelectMode();
                }
                return;
            case FAB_TAG_FILTER: // 开启\关闭多标签搜索
                filterOpen = !filterOpen;
                onFilter(filterOpen, filterTagList.size());
                break;
            case FAB_GO_TO: // Go to
                if (mHelper.canGoTo()) {
                    if (mUrlBuilder != null &&
                            (mUrlBuilder.getMode() == ListUrlBuilder.MODE_TOP_LIST
                                    || isBookmarkSubscriptionMode()))
                        break;
                    showGoToDialog();
                }
                break;
            case FAB_REFRESH: // Refresh
                mHelper.refresh();
                break;
            case FAB_RANDOM:
                if (mAdapter == null || mAdapter.getGalleryCount() == 0) {
                    return;
                }
                onItemClick(null, mAdapter.getGalleryAtIndex(
                        (int) (Math.random() * mAdapter.getGalleryCount())));
                break;
            case FAB_DOWNLOADED_ONLY:
                setDownloadedOnlyMode(!mDownloadedOnlyMode, true);
                break;
            case FAB_RATING_SORT:
                view.setExpanded(false);
                onRatingSortClick();
                return;
            case FAB_POPULAR_UPDATES:
                togglePopularView(PopularGalleryHistory.UPDATES);
                break;
            case FAB_POPULAR_PREVIOUS:
                togglePopularView(PopularGalleryHistory.PREVIOUS);
                break;
        }

        view.setExpanded(false);
    }

    public void onFilter(boolean open, int num) {
        if (null == mFloatingActionButton) {
            return;
        }
        if (!open) {
            mFloatingActionButton.setImageResource(R.drawable.ic_baseline_filter_none_24);
            filterTagList.clear();
            return;
        }

        switch (num) {
            case 0:
                mFloatingActionButton.setImageResource(R.drawable.ic_baseline_filter_24);
                break;
            case 1:
                mFloatingActionButton.setImageResource(R.drawable.ic_baseline_filter_1_24);
                break;
            case 2:
                mFloatingActionButton.setImageResource(R.drawable.ic_baseline_filter_2_24);
                break;
            case 3:
                mFloatingActionButton.setImageResource(R.drawable.ic_baseline_filter_3_24);
                break;
            case 4:
                mFloatingActionButton.setImageResource(R.drawable.ic_baseline_filter_4_24);
                break;
            case 5:
                mFloatingActionButton.setImageResource(R.drawable.ic_baseline_filter_5_24);
                break;
            case 6:
                mFloatingActionButton.setImageResource(R.drawable.ic_baseline_filter_6_24);
                break;
            case 7:
                mFloatingActionButton.setImageResource(R.drawable.ic_baseline_filter_7_24);
                break;
            case 8:
                mFloatingActionButton.setImageResource(R.drawable.ic_baseline_filter_8_24);
                break;
            case 9:
                mFloatingActionButton.setImageResource(R.drawable.ic_baseline_filter_9_24);
                break;
            default:
                mFloatingActionButton.setImageResource(R.drawable.ic_baseline_filter_9_plus_24);
                break;
        }

    }

    @SuppressLint("RtlHardcoded")
    @Override
    public void onExpand(boolean expanded) {
        updatePopularActions();
        if (null == mActionFabDrawable) {
            return;
        }

        if (expanded) {
            setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, Gravity.LEFT);
            setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, Gravity.RIGHT);
            mActionFabDrawable.setDelete(ANIMATE_TIME);
        } else {
            setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, Gravity.LEFT);
            setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, Gravity.RIGHT);
            mActionFabDrawable.setAdd(ANIMATE_TIME);
        }
    }

    private void showActionFab() {
        if (null != mFabLayout && STATE_NORMAL == mState && !mShowActionFab) {
            mShowActionFab = true;
            updateOutsideActions(true);
            long delay = mOutsideActions != null ? mOutsideActions.primaryShowDelay() : 0L;
            View fab = mFabLayout.getPrimaryFab();
            fab.animate().setListener(null);
            fab.animate().cancel();
            fab.setVisibility(View.VISIBLE);
            fab.setRotation(-45.0f);
            fab.animate().scaleX(1.0f).scaleY(1.0f).rotation(0.0f).setListener(null)
                    .setDuration(ANIMATE_TIME).setStartDelay(delay)
                    .setInterpolator(AnimationUtils.FAST_SLOW_INTERPOLATOR).start();
        }
    }

    private void hideActionFab() {
        if (null != mFabLayout && STATE_NORMAL == mState && mShowActionFab) {
            mShowActionFab = false;
            View fab = mFabLayout.getPrimaryFab();
            fab.animate().setListener(null);
            fab.animate().cancel();
            fab.animate().scaleX(0.0f).scaleY(0.0f).setListener(mActionFabAnimatorListener)
                    .setDuration(ANIMATE_TIME).setStartDelay(0L)
                    .setInterpolator(AnimationUtils.SLOW_FAST_INTERPOLATOR).start();
            updateOutsideActions(true);
        }
    }

    private void selectSearchFab(boolean animation) {
        if (null == mFabLayout || null == mSearchFab) {
            return;
        }

        mShowActionFab = false;

        if (animation) {
            View fab = mFabLayout.getPrimaryFab();
            long delay;
            if (View.INVISIBLE == fab.getVisibility()) {
                delay = 0L;
            } else {
                delay = ANIMATE_TIME;
                fab.animate().scaleX(0.0f).scaleY(0.0f).setListener(mActionFabAnimatorListener)
                        .setDuration(ANIMATE_TIME).setStartDelay(0L)
                        .setInterpolator(AnimationUtils.SLOW_FAST_INTERPOLATOR).start();
            }
            setSearchFabsVisible(true, true, delay);
        } else {
            mFabLayout.setExpanded(false, false);
            View fab = mFabLayout.getPrimaryFab();
            fab.setVisibility(View.INVISIBLE);
            fab.setScaleX(0.0f);
            fab.setScaleY(0.0f);
            setSearchFabsVisible(true, false, 0L);
        }
    }

    private void selectActionFab(boolean animation) {
        if (null == mFabLayout || null == mSearchFab) {
            return;
        }

        mShowActionFab = true;

        if (animation) {
            long delay;
            if (View.INVISIBLE == mSearchFab.getVisibility()) {
                delay = 0L;
            } else {
                delay = ANIMATE_TIME;
            }
            setSearchFabsVisible(false, true, 0L);
            View fab = mFabLayout.getPrimaryFab();
            updateOutsideActions(true);
            if (mOutsideActions != null) delay = Math.max(delay, mOutsideActions.primaryShowDelay());
            fab.animate().setListener(null);
            fab.animate().cancel();
            fab.setVisibility(View.VISIBLE);
            fab.setRotation(-45.0f);
            fab.animate().scaleX(1.0f).scaleY(1.0f).rotation(0.0f).setListener(null)
                    .setDuration(ANIMATE_TIME).setStartDelay(delay)
                    .setInterpolator(AnimationUtils.FAST_SLOW_INTERPOLATOR).start();

        } else {
            mFabLayout.setExpanded(false, false);
            View fab = mFabLayout.getPrimaryFab();
            fab.setVisibility(View.VISIBLE);
            fab.animate().setListener(null);
            fab.animate().cancel();
            updateOutsideActions(false);
            fab.setScaleX(1.0f);
            fab.setScaleY(1.0f);
            setSearchFabsVisible(false, false, 0L);
        }
    }

    private void setSearchFabsVisible(boolean visible, boolean animation, long delay) {
        for (View fab : new View[]{mSearchFab, mSearchOptionsFab}) {
            if (fab == null) continue;
            fab.animate().setListener(null);
            fab.animate().cancel();
            float scale = visible ? 1.0f : 0.0f;
            if (!animation) {
                fab.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
                fab.setScaleX(scale);
                fab.setScaleY(scale);
                fab.setRotation(0.0f);
                continue;
            }
            if (visible) {
                fab.setVisibility(View.VISIBLE);
                fab.setRotation(-45.0f);
            }
            fab.animate().scaleX(scale).scaleY(scale).rotation(0.0f)
                    .setDuration(ANIMATE_TIME).setStartDelay(delay)
                    .setInterpolator(visible ? AnimationUtils.FAST_SLOW_INTERPOLATOR
                            : AnimationUtils.SLOW_FAST_INTERPOLATOR)
                    .setListener(visible ? null : new SimpleAnimatorListener() {
                        @Override
                        public void onAnimationEnd(Animator animator) {
                            fab.setVisibility(View.INVISIBLE);
                        }
                    }).start();
        }
    }

    void setState(@State int state) {
        setState(state, true);
    }

    private void updateSearchOptionsFab(boolean animation) {
        if (mSearchOptionsFab == null) return;
        Context context = mSearchOptionsFab.getContext();
        // Like the search vector, use the FAB theme's tint when present, then iconColor.
        // AddDeleteDrawable draws with Paint and does not apply image tint lists itself.
        ColorStateList iconTint = mSearchOptionsFab.getImageTintList();
        if (iconTint == null) iconTint = mSearchOptionsFab.getSupportImageTintList();
        int iconColor = iconTint != null
                ? iconTint.getColorForState(mSearchOptionsFab.getDrawableState(), iconTint.getDefaultColor())
                : AttrResources.getAttrColor(context, R.attr.iconColor);
        if (mSearchOptionsDrawable == null) {
            mSearchOptionsDrawable = new AddDeleteDrawable(context, iconColor);
            mSearchOptionsFab.setImageDrawable(mSearchOptionsDrawable);
        } else {
            mSearchOptionsDrawable.setColor(iconColor);
        }
        boolean expanded = mState == STATE_SEARCH;
        mSearchOptionsFab.setContentDescription(mSearchOptionsFab.getContext().getString(
                expanded ? R.string.search_hide_options : R.string.search_more_options));
        // Cancel even at an endpoint: a second tap can arrive before the first animation frame.
        if (mSearchOptionsIconAnimator != null) {
            mSearchOptionsIconAnimator.cancel();
            mSearchOptionsIconAnimator = null;
        }
        float progress = expanded ? 1f : 0f;
        if (animation && mSearchOptionsDrawable.getProgress() != progress) {
            // Match the search bar's shape animation while retaining the FAB's icon color.
            mSearchOptionsIconAnimator = ObjectAnimator.ofFloat(mSearchOptionsDrawable, "progress", progress);
            mSearchOptionsIconAnimator.setDuration(ANIMATE_TIME);
            mSearchOptionsIconAnimator.start();
        } else {
            mSearchOptionsDrawable.setProgress(progress);
        }
    }

    private void setState(@State int state, boolean animation) {
        if (null == mSearchBar || null == mSearchBarMover ||
                null == mViewTransition || null == mSearchLayout) {
            return;
        }

        if (mState != state) {
            int oldState = mState;
            mState = state;

            switch (oldState) {
                case STATE_NORMAL:
                    if (state == STATE_SIMPLE_SEARCH) {
                        mSearchBar.setState(SearchBar.STATE_SEARCH_LIST, animation);
                        mSearchBarMover.returnSearchBarPosition();
                        selectSearchFab(animation);
                    } else if (state == STATE_SEARCH) {
                        mViewTransition.showView(1, animation);
                        mSearchLayout.scrollSearchContainerToTop();
                        mSearchBar.setState(SearchBar.STATE_SEARCH, animation);
                        mSearchBarMover.returnSearchBarPosition();
                        selectSearchFab(animation);
                    } else if (state == STATE_SEARCH_SHOW_LIST) {
                        mSearchBar.setState(SearchBar.STATE_SEARCH_LIST, animation);
                        mSearchBarMover.returnSearchBarPosition();
                        selectSearchFab(animation);
                    }
                    break;
                case STATE_SIMPLE_SEARCH:
                    if (state == STATE_NORMAL) {
                        mSearchBar.setState(SearchBar.STATE_NORMAL, animation);
                        mSearchBarMover.returnSearchBarPosition();
                        selectActionFab(animation);
                    } else if (state == STATE_SEARCH) {
                        mViewTransition.showView(1, animation);
                        mSearchLayout.scrollSearchContainerToTop();
                        mSearchBar.setState(SearchBar.STATE_SEARCH, animation);
                        mSearchBarMover.returnSearchBarPosition();
                    } else if (state == STATE_SEARCH_SHOW_LIST) {
                        mSearchBar.setState(SearchBar.STATE_SEARCH_LIST, animation);
                        mSearchBarMover.returnSearchBarPosition();
                    }
                    break;
                case STATE_SEARCH:
                    if (state == STATE_NORMAL) {
                        mViewTransition.showView(0, animation);
                        mSearchBar.setState(SearchBar.STATE_NORMAL, animation);
                        mSearchBarMover.returnSearchBarPosition();
                        selectActionFab(animation);
                    } else if (state == STATE_SIMPLE_SEARCH) {
                        mViewTransition.showView(0, animation);
                        mSearchBar.setState(SearchBar.STATE_SEARCH_LIST, animation);
                        mSearchBarMover.returnSearchBarPosition();
                    } else if (state == STATE_SEARCH_SHOW_LIST) {
                        mViewTransition.showView(0, animation);
                        mSearchBar.setState(SearchBar.STATE_SEARCH_LIST, animation);
                        mSearchBarMover.returnSearchBarPosition();
                    }
                    break;
                case STATE_SEARCH_SHOW_LIST:
                    if (state == STATE_NORMAL) {
                        mViewTransition.showView(0, animation);
                        mSearchBar.setState(SearchBar.STATE_NORMAL, animation);
                        mSearchBarMover.returnSearchBarPosition();
                        selectActionFab(animation);
                    } else if (state == STATE_SIMPLE_SEARCH) {
                        mViewTransition.showView(0, animation);
                        mSearchBar.setState(SearchBar.STATE_SEARCH_LIST, animation);
                        mSearchBarMover.returnSearchBarPosition();
                    } else if (state == STATE_SEARCH) {
                        mViewTransition.showView(1, animation);
                        mSearchBar.setState(SearchBar.STATE_SEARCH, animation);
                        mSearchBarMover.returnSearchBarPosition();
                    }
                    break;
            }
        }
        if (state == STATE_SEARCH || state == STATE_SEARCH_SHOW_LIST) {
            mSearchLayout.syncPresetTags(mSearchBar.getText());
        }
        updateSearchOptionsFab(animation);
        updatePopularActions();
    }

    @Override
    public void onClickTitle() {
        if (mMultiSelectMode) {
            return;
        }
        if (mState == STATE_NORMAL) {
            setState(STATE_SIMPLE_SEARCH);
        }
    }

    @SuppressLint("RtlHardcoded")
    @Override
    public void onClickLeftIcon() {
        if (null == mSearchBar) {
            return;
        }
        if (mMultiSelectMode) {
            exitMultiSelectMode();
            return;
        }

        if (mSearchBar.getState() == SearchBar.STATE_NORMAL) {
            toggleDrawer(Gravity.LEFT);
        } else {
            setState(STATE_NORMAL);
        }
    }

    @Override
    public void onClickRightIcon() {
        if (null == mSearchBar) {
            return;
        }
        if (mMultiSelectMode) {
            return;
        }
        if (mSearchBar.getState() == SearchBar.STATE_NORMAL) {
            setState(STATE_SEARCH);
        } else {
            // 右侧图标恢复为原本的：清空搜索框内容
            mSearchBar.setText("");
        }
    }

    @Override
    public void onSearchEditTextClick() {
        if (mMultiSelectMode) {
            return;
        }
        if (mState == STATE_SEARCH) {
            setState(STATE_SEARCH_SHOW_LIST);
        }
    }

    @Override
    public void onApplySearch(String query) {
        if (mMultiSelectMode || null == mUrlBuilder || null == mHelper || null == mSearchLayout) {
            return;
        }

        // 过滤搜索文本中的换行符，避免影响搜索语法
        if (query != null) {
            query = query.replace("\r", "").replace("\n", "");
        }

        ListUrlBuilder previous = new ListUrlBuilder();
        previous.set(mUrlBuilder);

        if (mState == STATE_SEARCH || mState == STATE_SEARCH_SHOW_LIST) {
            try {
                mSearchLayout.formatListUrlBuilder(mUrlBuilder, query);
            } catch (EhException e) {
                showTip(e.getMessage(), LENGTH_LONG);
                return;
            }
        } else {
            int oldMode = mUrlBuilder.getMode();
            // If it's MODE_SUBSCRIPTION, keep it
            int newMode = oldMode == ListUrlBuilder.MODE_SUBSCRIPTION
                    ? ListUrlBuilder.MODE_SUBSCRIPTION
                    : ListUrlBuilder.MODE_NORMAL;
            mUrlBuilder.reset();
            mUrlBuilder.setMode(newMode);
            mUrlBuilder.setKeyword(query);
        }
        if (!mHelper.isRefreshing() && mHelper.getLoadedSourcePages() > 0
                && previous.sameSearchExceptRating(mUrlBuilder)
                && Math.max(previous.getEffectiveMinRatingHundredths(), previous.getSubscriptionMinRatingHundredths())
                != currentRatingMinimum()) {
            ListUrlBuilder next = new ListUrlBuilder();
            next.set(mUrlBuilder);
            mUrlBuilder.set(previous);
            GalleryRatingSortController controller = getRatingSortController();
            applyRatingSearch(next, mRatingSortMode, controller.targetPages(), controller.cutoff());
            setState(STATE_NORMAL);
            return;
        }
        mRestartRatingSortAfterRefresh = false;
        resetDownloadedOnlyModeForNewSearch();
        onUpdateUrlBuilder();
        mHelper.refresh();
        setState(STATE_NORMAL);
    }

    @Override
    public void onSearchEditTextBackPressed() {
        onBackPressed();
    }

    @SuppressLint("RtlHardcoded")
    @Override
    public void onStartDragHandler() {
        // Lock right drawer
        setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, Gravity.RIGHT);
    }

    @SuppressLint("RtlHardcoded")
    @Override
    public void onEndDragHandler() {
        // Restore right drawer
        setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, Gravity.RIGHT);

        if (null != mSearchBarMover) {
            mSearchBarMover.returnSearchBarPosition();
        }
    }

    @SuppressLint("RtlHardcoded")
    @Override
    public void onStateChange(SearchBar searchBar, int newState, int oldState, boolean animation) {
        if (null == mLeftDrawable || null == mRightDrawable) {
            return;
        }

        switch (oldState) {
            default:
            case SearchBar.STATE_NORMAL:
                mLeftDrawable.setArrow(animation ? ANIMATE_TIME : 0);
                mRightDrawable.setDelete(animation ? ANIMATE_TIME : 0);
                break;
            case SearchBar.STATE_SEARCH:
                if (newState == SearchBar.STATE_NORMAL) {
                    mLeftDrawable.setMenu(animation ? ANIMATE_TIME : 0);
                    mRightDrawable.setAdd(animation ? ANIMATE_TIME : 0);
                }
                break;
            case SearchBar.STATE_SEARCH_LIST:
                if (newState == STATE_NORMAL) {
                    mLeftDrawable.setMenu(animation ? ANIMATE_TIME : 0);
                    mRightDrawable.setAdd(animation ? ANIMATE_TIME : 0);
                }
                break;
        }

        if (newState == STATE_NORMAL || newState == STATE_SIMPLE_SEARCH) {
            setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, Gravity.LEFT);
            setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, Gravity.RIGHT);
        } else {
            setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, Gravity.LEFT);
            setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, Gravity.RIGHT);
        }
    }

    @Override
    public void onSearchInputResize(int extraHeight) {
        if (mSearchLayout != null) mSearchLayout.setSearchBarExtraHeight(extraHeight);
    }

    @Override
    public void onSearchQueryChanged(String query) {
        if (mSearchLayout != null) mSearchLayout.syncPresetTags(query);
    }

    @Override
    public void onSearchPresetQueryChanged(String query) {
        if (mSearchBar != null) {
            mSearchBar.setTextForEditing(query);
        }
    }

    @Override
    public void onChangeSearchMode() {
        if (null != mSearchBarMover) {
            mSearchBarMover.showSearchBar();
        }
    }

    @Override
    public void onSelectImage() {
        Intent intent = new Intent();
        intent.setType("image/*");
        intent.setAction(Intent.ACTION_GET_CONTENT);
        startActivityForResult(Intent.createChooser(intent,
                getString(R.string.select_image)), REQUEST_CODE_SELECT_IMAGE);
    }

    @Override
    public void onOpenTagSelector() {
        Context context = getContext();
        if (context != null) {
            Intent intent = new Intent(context, TagSelectorActivity.class);
            // Launch the visual tag selector interface via the registered launcher
            // 通过注册的启动器打开可视化标签选择界面
            mTagSelectorLauncher.launch(intent);
        }
    }

    // SearchBarMover.Helper
    @Override
    public boolean isValidView(RecyclerView recyclerView) {
        return (mState == STATE_NORMAL && recyclerView == mRecyclerView) ||
                (mState == STATE_SEARCH && recyclerView == mSearchLayout);
    }

    // SearchBarMover.Helper
    @Override
    public RecyclerView getValidRecyclerView() {
        if (mState == STATE_NORMAL || mState == STATE_SIMPLE_SEARCH) {
            return mRecyclerView;
        } else {
            return mSearchLayout;
        }
    }

    // SearchBarMover.Helper
    @Override
    public boolean forceShowSearchBar() {
        return mState == STATE_SIMPLE_SEARCH || mState == STATE_SEARCH_SHOW_LIST;
    }

    public static void startScene(SceneFragment scene, ListUrlBuilder lub) {
        scene.startScene(getStartAnnouncer(lub));
    }

    public static Announcer getStartAnnouncer(ListUrlBuilder lub) {
        Bundle args = new Bundle();
        args.putString(KEY_ACTION, ACTION_LIST_URL_BUILDER);
        args.putParcelable(KEY_LIST_URL_BUILDER, lub);
        return new Announcer(GalleryListScene.class).setArgs(args);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (REQUEST_CODE_SELECT_IMAGE == requestCode) {
            if (Activity.RESULT_OK == resultCode && null != mSearchLayout && null != data) {
                mSearchLayout.setImageUri(data.getData());
            }
        } else if (requestCode == 1001 && resultCode == Activity.RESULT_OK && data != null) {
            // Handle legacy request codes or fallback scenarios
            // 处理传统的 Activity 返回结果
            String tags = data.getStringExtra("selected_tags");
            if (!TextUtils.isEmpty(tags) && mSearchBar != null) {
                // Sync UI and trigger application logic
                // 同步 UI 状态并应用搜索
                mSearchBar.setText(tags);
                onApplySearch(tags);
            }
        } else {
            super.onActivityResult(requestCode, resultCode, data);
        }
    }


    private void prepareYesterdayTopListRequest(int page) {
        mYesterdayTopListRequestPeriod = page == 0
                && YesterdayTopListReadState.isYesterdayTopList(mUrlBuilder)
                ? YesterdayTopListReadState.periodAt(System.currentTimeMillis())
                : YesterdayTopListReadState.NO_PERIOD;
        if (page == 0) mLoadedYesterdayTopListPeriod = YesterdayTopListReadState.NO_PERIOD;
    }

    private void markYesterdayTopListReadIfVisible() {
        MainActivity activity = getActivity2();
        if (mLoadedYesterdayTopListPeriod != YesterdayTopListReadState.NO_PERIOD
                && YesterdayTopListReadState.isYesterdayTopList(mUrlBuilder)
                && isResumed() && getView() != null && activity != null
                && activity.getTopScene() == this) {
            activity.onYesterdayTopListRead(mLoadedYesterdayTopListPeriod);
        }
    }

    private void startGalleryHistory(boolean captureUnread) {
        startGalleryHistory(captureUnread, false);
    }

    private void startGalleryHistory(boolean captureUnread, boolean continuation) {
        mGalleryHistoryGeneration++;
        mPendingGalleryHistory = null;
        ListUrlBuilder builder = mUrlBuilder.clone();
        int mode = builder.getMode();
        boolean ordinarySearch = SeenGalleryHistory.supports(builder);
        boolean websiteSubscription = mode == ListUrlBuilder.MODE_SUBSCRIPTION;
        SubscriptionUpdateManager manager = captureUnread ? mSubscriptionUpdateManager : null;
        if (!ordinarySearch && !websiteSubscription && manager == null) return;
        String scope = SubscriptionSearchContext.key();
        mPendingGalleryHistory = CompletableFuture.supplyAsync(() -> {
            SeenGalleryHistory.Search search = ordinarySearch ? SeenGalleryHistory.open(builder, scope) : null;
            SearchUpdateSession session = websiteSubscription
                    ? new SearchUpdateSession(builder, null, true, scope) : null;
            Set<Long> unread = manager == null ? Set.of() : manager.loadUnreadGalleryGids(scope, mode);
            return new GalleryHistory(scope, search, session, unread, continuation);
        }, EhApplication.getSearchHistoryExecutor());
    }

    private void withGalleryHistory(@Nullable GalleryListParser.Result page, BooleanSupplier isCurrent,
                                    Consumer<Set<Long>> display) {
        if (!isCurrent.getAsBoolean()) return;
        if (page != null && page.customErrorString != null) {
            display.accept(Set.of());
            return;
        }

        boolean ordinarySearch = SeenGalleryHistory.supports(mUrlBuilder);
        boolean websiteSubscription = mUrlBuilder.getMode() == ListUrlBuilder.MODE_SUBSCRIPTION;
        if (mPendingGalleryHistory == null && ((ordinarySearch && mSeenSearch != null && mSeenSearch.session() == null)
                || (websiteSubscription && mEhSearchSession == null))) {
            // A resumed cursor never saw the new head that may have arrived since saving.
            startGalleryHistory(false, true);
        }
        CompletableFuture<GalleryHistory> loading = mPendingGalleryHistory;
        CompletableFuture<GalleryHistory> history = loading;
        if (history == null) {
            SeenGalleryHistory.Search search = ordinarySearch ? mSeenSearch : null;
            SearchUpdateSession subscription = websiteSubscription ? mEhSearchSession : null;
            SearchUpdateSession session = search == null ? subscription : search.session();
            if (session == null || page == null) {
                display.accept(Set.of());
                return;
            }
            history = CompletableFuture.completedFuture(new GalleryHistory(
                    session.scope(), search, subscription, Set.of(), mHistoryContinuation));
        }

        int generation = mGalleryHistoryGeneration;
        history.thenCompose(state -> {
            if (page == null || !state.tracksPages()) {
                return CompletableFuture.completedFuture(new PreparedGalleryHistory(state, Set.of()));
            }
            return CompletableFuture.supplyAsync(() -> new PreparedGalleryHistory(state,
                    SearchUpdateSession.loadPageConfirmations(state.scope(), page)),
                    EhApplication.getSearchHistoryExecutor());
        }).whenCompleteAsync((prepared, error) -> {
            if (generation != mGalleryHistoryGeneration || !isCurrent.getAsBoolean()) return;
            if (error != null) {
                Log.w(TAG, "Unable to prepare gallery browsing state", error);
                mPendingGalleryHistory = null;
                mSeenSearch = null;
                mEhSearchSession = null;
                display.accept(Set.of());
                return;
            }
            GalleryHistory state = prepared.history();
            if (!state.scope().equals(SubscriptionSearchContext.key())) {
                mHelper.refresh();
                return;
            }
            if (loading != null && loading == mPendingGalleryHistory) {
                mPendingGalleryHistory = null;
                mSeenSearch = state.search();
                mEhSearchSession = state.subscription();
                mHistoryContinuation = state.continuation();
                mSubscriptionPendingUnread.addAll(state.unread());
            }
            display.accept(prepared.confirmed());
        }, mHistoryMain);
    }

    private void saveGalleryBrowsing(Runnable save) {
        SearchUpdateStore.saveBrowsingInBackground(save);
        if (mSubscriptionUpdateManager != null) mSubscriptionUpdateManager.onSearchStatesChanged();
    }

    private boolean recordSeenGalleryPage(GalleryListParser.Result result, boolean hasMore, Set<Long> confirmed) {
        if (mSeenSearch == null || mSeenSearch.session() == null
                || !Settings.getShowViewedGalleries() && !mSeenSearch.subscribed()) return false;
        mSeenSearch.session().observe(result, hasMore, confirmed);
        saveGalleryBrowsing(SeenGalleryHistory.captureSave(mSeenSearch, mHistoryContinuation));
        return true;
    }

    private boolean isCurrentGalleryTask(int taskId) {
        return mHelper != null && mSearchBarMover != null && mHelper.isCurrentTask(taskId);
    }

    private void onGetGalleryListSuccess(GalleryListParser.Result result, int taskId) {
        withGalleryHistory(result, () -> isCurrentGalleryTask(taskId),
                confirmed -> showGalleryList(result, taskId, confirmed));
    }

    private void showGalleryList(GalleryListParser.Result result, int taskId, Set<Long> confirmed) {
        if (mHelper != null && mSearchBarMover != null &&
                mHelper.isCurrentTask(taskId)) {
            mListRequest = null;
            long loadedYesterdayPeriod = result.customErrorString == null
                    && result.galleryInfoList != null && !result.galleryInfoList.isEmpty()
                    && YesterdayTopListReadState.isYesterdayTopList(mUrlBuilder)
                    ? mYesterdayTopListRequestPeriod : YesterdayTopListReadState.NO_PERIOD;
            boolean noPopularUpdates = false;
            if (isPopularMode() && mPopularHistory != null && result.customErrorString == null) {
                mPopularRepeatedExpanded = false;
                mPopularHistory.updateRatings(result.ratingMetadata);
                mPopularHistory.record(result.galleryInfoList);
                mPopularHistory.persist();
                mPopularResponseReady = true;
                mPopularRequestInFlight = false;
                boolean updatesOnly = mPopularUpdatesOnlyOverride != null
                        ? mPopularUpdatesOnlyOverride : Settings.getPopularUpdatesOnly();
                mPopularViewMode = updatesOnly
                        ? PopularGalleryHistory.UPDATES : PopularGalleryHistory.CURRENT;
                if (mPopularUpdatesOnlyOverride == null
                        && mPopularViewMode == PopularGalleryHistory.UPDATES && mPopularHistory.hasPrevious()
                        && mPopularHistory.galleries(PopularGalleryHistory.UPDATES).isEmpty()) {
                    // Keep the current list readable when the default filter has no new galleries.
                    mPopularViewMode = PopularGalleryHistory.CURRENT;
                    noPopularUpdates = true;
                }
                // Popular is a single snapshot, without list pagination.
                result.pages = 1;
                result.nextPage = 0;
                result.firstHref = result.prevHref = result.nextHref = result.lastHref = null;
            }
            if (result.customErrorString == null && mProjectionResetPending
                    && mHelper.isCurrentTaskRefresh(taskId)) {
                mSeenProjection.reset();
                mSeenNewGids.clear();
                mProjectionResetPending = false;
            }
            boolean hasMoreResults = !TextUtils.isEmpty(result.nextHref)
                    || mUrlBuilder != null && result.pages > 0 && mUrlBuilder.getPageIndex() + 1 < result.pages;
            if (result.customErrorString == null && isSubscriptionMode()) beginSubscriptionResponse(taskId);
            if (result.customErrorString == null && mUrlBuilder != null
                    && mUrlBuilder.getMode() == ListUrlBuilder.MODE_SUBSCRIPTION) {
                if (mEhSearchSession != null) {
                    mEhSearchSession.observe(result, hasMoreResults, confirmed);
                    mSubscriptionNewGids.addAll(mEhSearchSession.displayNewGids());
                    boolean continuation = mHistoryContinuation;
                    Runnable save = mEhSearchSession.captureBrowsingCommit(continuation);
                    String scope = mEhSearchSession.scope();
                    saveGalleryBrowsing(() -> {
                        save.run();
                        if (!continuation && scope.equals(SubscriptionSearchContext.key())) {
                            try (SearchUpdateStore store = SearchUpdateStore.open()) {
                                store.acknowledgeLegacy(scope, "eh");
                            }
                        }
                    });
                }
                if (mSubscriptionUpdateManager != null && mHelper.isCurrentTaskRefresh(taskId)
                        && taskId != mBorrowedEhTaskId) {
                    mSubscriptionUpdateManager.rememberDisplayedSource(
                            com.hippo.ehviewer.client.SubscriptionSearchContext.key(),
                            com.hippo.ehviewer.client.SubscriptionSearchContext.cacheKey(),
                            SubscriptionUpdateManager.RecentCheckSource.fromDisplay(
                                    mUrlBuilder, null, result, mUrlBuilder.getEffectiveMinRatingHundredths()));
                }
            }
            if (result.customErrorString == null && SeenGalleryHistory.supports(mUrlBuilder)
                    && recordSeenGalleryPage(result, hasMoreResults, confirmed)) {
                mSeenNewGids.addAll(mSeenSearch.newGids());
            }
            String emptyString;
            if (result.customErrorString == null) {
                emptyString = getResources2().getString(mUrlBuilder.getMode() == ListUrlBuilder.MODE_SUBSCRIPTION && result.noWatchedTags
                        ? R.string.gallery_list_empty_hit_subscription
                        : R.string.gallery_list_empty_hit);
            } else {
                emptyString = result.customErrorString;
            }

            mHelper.setEmptyString(emptyString);
//            mHelper.onGetPageData(taskId, result.pages, result.nextPage, result.galleryInfoList);
            if (result.customErrorString == null && SearchRating.retainsSearchCandidates(mUrlBuilder.getMode())) {
                boolean replace = mHelper.isCurrentTaskRefresh(taskId) || mHelper.getLoadedSourcePages() == 0;
                if (replace) mRetainsRatingCandidates = result.ratingCandidates != null;
                mRatingSearchCoverage.record(result.ratingCandidates == null ? -1 : result.ratingCandidateFloor, replace);
            }
            List<GalleryInfo> candidates = mRetainsRatingCandidates && result.ratingCandidates != null
                    ? result.ratingCandidates : result.galleryInfoList;
            mHelper.onGetPageData(taskId, result, candidates);
            if (loadedYesterdayPeriod != YesterdayTopListReadState.NO_PERIOD) {
                mLoadedYesterdayTopListPeriod = loadedYesterdayPeriod;
                markYesterdayTopListReadIfVisible();
            }
            onDownloadedPageScanPageLoaded();
            if (isPopularMode()) {
                mPopularRequestInFlight = false;
                if (result.customErrorString == null) updatePopularProjection();
                else updatePopularActions();
                if (noPopularUpdates) {
                    showActionFab();
                    showPopularNoUpdatesNotice();
                }
            }
            if (mRestartRatingSortAfterRefresh && result.customErrorString == null) {
                mRestartRatingSortAfterRefresh = false;
                showRatingProgress();
                getRatingSortController().start(mPendingRatingPages, mPendingRatingCutoff);
            } else if (mRatingSortController != null && mRatingSortController.isActive()) {
                if (mRatingSortController.isWaitingForPage()) mRatingSortController.pageLoaded(result);
                else mRatingSortController.restart();
            } else if (mRatingSortMode && !mRatingLoading && result.customErrorString == null) {
                getRatingSortController().restart();
            }
        }
    }

    private void onGetGalleryListFailure(Exception e, int taskId) {
        if (mHelper != null && mSearchBarMover != null &&
                mHelper.isCurrentTask(taskId)) {
            mListRequest = null;
            mPendingGalleryHistory = null;
            mRestartRatingSortAfterRefresh = false;
            stopDownloadedPageScan(false);
            mHelper.onGetException(taskId, e);
            if (mRatingSortController != null) mRatingSortController.pageFailed();
            mPopularRequestInFlight = false;
            updatePopularActions();
        }
    }

    private boolean isBookmarkSubscriptionMode() {
        return mUrlBuilder != null
                && (mUrlBuilder.getMode() == ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION
                || mUrlBuilder.getMode() == ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION);
    }

    private void markSubscriptionOpened() {
        markSubscriptionOpened(true);
    }

    private void markSubscriptionOpened(boolean captureUnread) {
        if (captureUnread) {
            mSubscriptionNewGids.clear();
            mSubscriptionHasResponse = false;
            mSubscriptionPreserveSnapshot = false;
            mSubscriptionRefreshPending = false;
            mSubscriptionPendingUnread.clear();
        }
        if (mUrlBuilder == null || mSubscriptionUpdateManager == null) {
            return;
        }
        int mode = mUrlBuilder.getMode();
        mSavedSubscriptionResult = null;
        if (mSubscriptionReusePolicy != SUBSCRIPTION_FORCE_REFRESH && isBookmarkSubscriptionMode()) {
            mSavedSubscriptionResult = mSubscriptionUpdateManager.loadSavedCheckResult(
                    mode, mSubscriptionReusePolicy != SUBSCRIPTION_REUSE_RECENT);
        }
        if (mode == ListUrlBuilder.MODE_SUBSCRIPTION
                || mode == ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION
                || mode == ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION) {
            if (captureUnread) {
                mSubscriptionNewGids.addAll(mSubscriptionUpdateManager.getCachedUnreadGalleryGids(mode));
            }
            if (mSavedSubscriptionResult == null) mSubscriptionUpdateManager.onSubscriptionOpened(mode);
        }
    }

    private void updateSubscriptionResultTitle() {
        if (mSearchBar == null) return;
        if (!isBookmarkSubscriptionMode()) return;
        mSearchBar.setTitle(mSubscriptionReusedTitle != null ? mSubscriptionReusedTitle
                : getString(isGlobalSubscriptionMode()
                        ? R.string.subscription_global_short : R.string.subscription_bookmarks_short));
    }

    /** Keep the displayed update markers intact until a refresh actually succeeds. */
    private void beginSubscriptionResponse(int taskId) {
        if (mSubscriptionRefreshPending && mHelper != null && mHelper.isCurrentTaskRefresh(taskId)) {
            mSubscriptionNewGids.clear();
            mSubscriptionNewGids.addAll(mSubscriptionPendingUnread);
            mSubscriptionRefreshPending = false;
            mSubscriptionHasResponse = true;
        }
    }

    private boolean isSubscriptionMode() {
        return mUrlBuilder != null && (mUrlBuilder.getMode() == ListUrlBuilder.MODE_SUBSCRIPTION
                || isBookmarkSubscriptionMode());
    }

    private boolean isGlobalSubscriptionMode() {
        return mUrlBuilder != null
                && mUrlBuilder.getMode() == ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION;
    }

    @Nullable
    private BookmarkSubscriptionCoordinator getBookmarkSubscriptionCoordinator() {
        if (mBookmarkSubscriptionCoordinator == null && mClient != null) {
            mBookmarkSubscriptionCoordinator = new BookmarkSubscriptionCoordinator(mClient, this);
        }
        return mBookmarkSubscriptionCoordinator;
    }

    @Override
    public void onBookmarkSubscriptionBatch(int taskId, List<GalleryInfo> data,
                                            boolean hasMore, boolean refresh,
                                            boolean noSubscriptions,
                                            boolean partialFailure) {
        onBookmarkSubscriptionBatch(taskId, data, hasMore, refresh, noSubscriptions, partialFailure, List.of());
    }

    @Override
    public void onBookmarkSubscriptionBatch(int taskId, List<GalleryInfo> data, boolean hasMore,
            boolean refresh, boolean noSubscriptions, boolean partialFailure, List<Runnable> browsingSaves) {
        withGalleryHistory(null, () -> isBookmarkSubscriptionMode() && isCurrentGalleryTask(taskId),
                ignored -> showBookmarkSubscriptionBatch(taskId, data, hasMore, refresh,
                        noSubscriptions, partialFailure, browsingSaves));
    }

    private void showBookmarkSubscriptionBatch(int taskId, List<GalleryInfo> data, boolean hasMore,
            boolean refresh, boolean noSubscriptions, boolean partialFailure, List<Runnable> browsingSaves) {
        browsingSaves.forEach(SearchUpdateStore::saveBrowsingInBackground);
        GalleryListParser.Result result = new GalleryListParser.Result();
        result.pages = hasMore ? -1 : (refresh ? 1 : 0);
        result.nextPage = -1;
        result.nextHref = hasMore ? "bookmark-subscription-next" : "";
        result.galleryInfoList = data;
        result.partialFailure = partialFailure;
        if (noSubscriptions) {
            result.customErrorString = getString(R.string.bookmark_subscription_empty);
        } else if (isGlobalSubscriptionMode() && refresh && data.isEmpty()
                && !hasMore && !partialFailure) {
            result.customErrorString = getString(R.string.global_subscription_empty);
        }
        if (partialFailure) {
            showTip(isGlobalSubscriptionMode()
                    ? R.string.global_subscription_partial_failure
                    : R.string.bookmark_subscription_partial_failure, LENGTH_SHORT);
        }
        if (mBookmarkSubscriptionCoordinator != null) {
            if (refresh) {
                long reusedAt = mBookmarkSubscriptionCoordinator.getReusedResultCompletedTimeMillis();
                long now = System.currentTimeMillis();
                mSubscriptionStaleResult = SubscriptionResultAge.shouldOfferRefresh(reusedAt, now);
                mSubscriptionReusedTitle = reusedAt < 0L ? null : SubscriptionResultAge.title(
                        getResources(), getString(isGlobalSubscriptionMode()
                                ? R.string.subscription_global_short : R.string.subscription_bookmarks_short),
                        now - reusedAt);
                updateSubscriptionResultTitle();
                updateModeActions();
            }
            beginSubscriptionResponse(taskId);
            SubscriptionDisplaySnapshot snapshot = refresh ? mBookmarkSubscriptionCoordinator.getRestoredSnapshot() : null;
            if (snapshot != null) {
                mSubscriptionNewGids.clear();
                mSubscriptionNewGids.addAll(snapshot.unreadGids());
            }
            for (GalleryInfo gallery : data) {
                if (mBookmarkSubscriptionCoordinator.isNewGallery(gallery)) {
                    mSubscriptionNewGids.add(gallery.gid);
                }
            }
            if (mBookmarkSubscriptionCoordinator.getRestoredSnapshot() == null && !partialFailure) {
                String scope = SubscriptionSearchContext.key();
                boolean global = isGlobalSubscriptionMode();
                saveGalleryBrowsing(() -> {
                    if (!scope.equals(SubscriptionSearchContext.key())) return;
                    try (SearchUpdateStore store = SearchUpdateStore.open()) {
                        store.acknowledgeLegacy(scope, "bookmark");
                        if (global) store.acknowledgeLegacy(scope, "eh");
                    }
                });
            } else if (snapshot == null && mSubscriptionUpdateManager != null) {
                mSubscriptionUpdateManager.onSearchStatesChanged();
            }
        }
        showGalleryList(result, taskId, Set.of());
        if (refresh && mBookmarkSubscriptionCoordinator != null && mSubscriptionUpdateManager != null
                && mBookmarkSubscriptionCoordinator.getRestoredSnapshot() != null) {
            mSubscriptionUpdateManager.acknowledgeSnapshot(mBookmarkSubscriptionCoordinator.getRestoredSnapshot());
        }
        if (data.isEmpty() && hasMore) {
            mHelper.showContent();
        }
    }

    @Override
    public void onBookmarkSubscriptionFailure(int taskId, Exception error) {
        if (isBookmarkSubscriptionMode()) {
            onGetGalleryListFailure(error, taskId);
        }
    }

    @Override
    public void onBookmarkSubscriptionContextChanged(int taskId) {
        if (isBookmarkSubscriptionMode() && mHelper != null && mHelper.isCurrentTask(taskId)) {
            mHelper.refreshChangedSubscription();
        }
    }

    @Override public void onBookmarkSubscriptionProgress() {
        if (mRatingProgressDialog != null) mRatingProgressDialog.setMessage(ratingSortStatus());
    }

    @Override public void onBookmarkSubscriptionSourcesLoaded(String contextKey, String displayKey,
            List<SubscriptionUpdateManager.RecentCheckSource> sources) {
        if (mSubscriptionUpdateManager != null) {
            mSubscriptionUpdateManager.rememberDisplayedSources(contextKey, displayKey, sources);
        }
    }

    @Override public void onBookmarkSubscriptionSnapshots(List<SubscriptionDisplaySnapshot> snapshots,
            List<SubscriptionUpdateManager.RecentCheckSource> sources) {
        if (mSubscriptionUpdateManager != null) mSubscriptionUpdateManager.rememberDisplayedSnapshots(snapshots, sources);
    }

    private abstract class UrlSuggestion extends SearchBar.Suggestion {
        @Override
        public CharSequence getText(float textSize) {
            Drawable bookImage = DrawableManager.getVectorDrawable(getEHContext(), R.drawable.v_book_open_x24);
            SpannableStringBuilder ssb = new SpannableStringBuilder("    ");
            ssb.append(getResources2().getString(R.string.gallery_list_search_bar_open_gallery));
            int imageSize = (int) (textSize * 1.25);
            if (bookImage != null) {
                bookImage.setBounds(0, 0, imageSize, imageSize);
                ssb.setSpan(new ImageSpan(bookImage), 1, 2, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            return ssb;
        }

        @Override
        public void onClick() {
            startScene(createAnnouncer());

            if (mState == STATE_SIMPLE_SEARCH || mState == STATE_SEARCH_SHOW_LIST) {
                setState(STATE_NORMAL);
            }
        }

        public abstract Announcer createAnnouncer();

        @Override
        public void onLongClick() {
        }
    }

    private class GalleryDetailUrlSuggestion extends UrlSuggestion {
        private final long mGid;
        private final String mToken;

        private GalleryDetailUrlSuggestion(long gid, String token) {
            mGid = gid;
            mToken = token;
        }

        @Override
        public Announcer createAnnouncer() {
            Bundle args = new Bundle();
            args.putString(GalleryDetailScene.KEY_ACTION, GalleryDetailScene.ACTION_GID_TOKEN);
            args.putLong(GalleryDetailScene.KEY_GID, mGid);
            args.putString(GalleryDetailScene.KEY_TOKEN, mToken);
            return new Announcer(GalleryDetailScene.class).setArgs(args);
        }

        @Override
        public CharSequence getText(TextView textView) {
            return null;
        }
    }

    private class GalleryPageUrlSuggestion extends UrlSuggestion {
        private final long mGid;
        private final String mPToken;
        private final int mPage;

        private GalleryPageUrlSuggestion(long gid, String pToken, int page) {
            mGid = gid;
            mPToken = pToken;
            mPage = page;
        }

        @Override
        public Announcer createAnnouncer() {
            Bundle args = new Bundle();
            args.putString(ProgressScene.KEY_ACTION, ProgressScene.ACTION_GALLERY_TOKEN);
            args.putLong(ProgressScene.KEY_GID, mGid);
            args.putString(ProgressScene.KEY_PTOKEN, mPToken);
            args.putInt(ProgressScene.KEY_PAGE, mPage);
            return new Announcer(ProgressScene.class).setArgs(args);
        }

        @Override
        public CharSequence getText(TextView textView) {
            return null;
        }
    }

    private class GalleryListAdapter extends GalleryAdapterNew {

        private static final int TYPE_SECTION_DIVIDER = 2;
        private final List<GalleryInfo> mDownloadedData = new ArrayList<>();
        private final List<GalleryInfo> mPopularData = new ArrayList<>();
        private final List<GalleryInfo> mViewedData = new ArrayList<>();
        private final List<GalleryInfo> mSearchRatingData = new ArrayList<>();
        private List<GalleryInfo> mRatingData = Collections.emptyList();
        private int mPopularNewCount;
        private int mSectionDividerPosition = -1;

        private boolean hasPopularProjection() {
            return isPopularMode() && mPopularResponseReady && mPopularHistory != null
                    && mPopularHistorySite == Settings.getGallerySite();
        }

        private List<GalleryInfo> getSourceData() {
            if (hasSearchRatingProjection()) return mSearchRatingData;
            return getRatingSourceData();
        }

        private List<GalleryInfo> getRatingSourceData() {
            if (hasPopularProjection()) return mPopularData;
            return hasViewedProjection() ? mViewedData : mHelper.getData();
        }

        private boolean hasSearchRatingProjection() {
            return mRetainsRatingCandidates && mUrlBuilder != null
                    && SearchRating.retainsSearchCandidates(mUrlBuilder.getMode())
                    && currentRatingMinimum() > 0;
        }

        private void rebuildSearchRatingData() {
            mSearchRatingData.clear();
            if (!hasSearchRatingProjection()) return;
            int minimum = currentRatingMinimum();
            for (GalleryInfo gallery : getRatingSourceData()) {
                if (gallery.hasApiRating() && gallery.firstGid != null && gallery.firstGid >= 0
                        && SearchRating.matches(gallery.apiRating, minimum)) mSearchRatingData.add(gallery);
            }
        }

        private boolean hasDisplayProjection() {
            return mRatingSortMode || mDownloadedOnlyMode || hasPopularProjection() || hasViewedProjection()
                    || hasSearchRatingProjection();
        }

        private boolean hasViewedProjection() {
            return Settings.getShowViewedGalleries() && mHelper != null
                    && (isSubscriptionMode() || hasSearchBaseline());
        }

        private boolean hasSearchBaseline() {
            return SeenGalleryHistory.supports(mUrlBuilder) && mSeenSearch != null && mSeenSearch.baseline().initialized();
        }

        private boolean isNewGallery(GalleryInfo gallery) {
            return hasSearchBaseline() ? mSeenNewGids.contains(gallery.gid)
                    : mSubscriptionNewGids.contains(gallery.gid);
        }

        private void rebuildViewedData() {
            mViewedData.clear();
            if (!hasViewedProjection()) return;
            mViewedData.addAll(mSeenProjection.project(mHelper.getData(), this::isNewGallery));
        }

        private void rebuildPopularData() {
            mPopularData.clear();
            mPopularNewCount = 0;
            if (hasPopularProjection()) {
                mPopularData.addAll(getPopularDisplayGalleries());
                for (GalleryInfo gallery : mPopularHistory.galleries(PopularGalleryHistory.UPDATES)) {
                    if (SearchRating.matches(gallery.rating,
                            mUrlBuilder.getEffectiveMinRatingHundredths())) mPopularNewCount++;
                }
            }
        }

        private void rebuildSectionDivider() {
            mRatingData = mRatingSortMode ? GalleryRatingSort.project(
                    mDownloadedOnlyMode ? mDownloadedData : getSourceData(), mRatingOrder,
                    currentRatingMinimum()) : Collections.emptyList();
            mSectionDividerPosition = -1;
            if (mRatingSortMode) return;
            Set<Long> newGids = new HashSet<>();
            if (hasPopularProjection() && mPopularViewMode == PopularGalleryHistory.UPDATES
                    && mPopularRepeatedExpanded) {
                for (int i = 0; i < mPopularNewCount; i++) newGids.add(mPopularData.get(i).gid);
            } else if (hasViewedProjection()) {
                for (GalleryInfo gallery : mViewedData) if (mSeenProjection.inPrefix(gallery.gid)) newGids.add(gallery.gid);
            } else {
                return;
            }
            List<GalleryInfo> visible = mDownloadedOnlyMode ? mDownloadedData : getSourceData();
            int newCount = 0;
            for (GalleryInfo gallery : visible) {
                if (newGids.contains(gallery.gid)) newCount++;
            }
            if (newCount < visible.size()) mSectionDividerPosition = newCount;
        }

        private boolean hasSectionDivider() {
            return !mRatingSortMode && mSectionDividerPosition >= 0 && (hasViewedProjection()
                    || (hasPopularProjection() && mPopularViewMode == PopularGalleryHistory.UPDATES
                    && mPopularRepeatedExpanded));
        }

        public GalleryListAdapter(@NonNull LayoutInflater inflater,
                                  @NonNull Resources resources, @NonNull RecyclerView recyclerView, int type) {
            super(inflater, resources, recyclerView, type, true, executorService, showReadProgress);
        }

        @Override
        public int getItemCount() {
            return getGalleryCount() + (hasSectionDivider() ? 1 : 0);
        }

        int getGalleryCount() {
            if (mRatingSortMode) return mRatingData == null ? 0 : mRatingData.size();
            if (mDownloadedOnlyMode) {
                return mDownloadedData != null ? mDownloadedData.size() : 0;
            }
            if (hasPopularProjection()) return mPopularData != null ? mPopularData.size() : 0;
            if (hasSearchRatingProjection()) return mSearchRatingData.size();
            if (hasViewedProjection()) return mViewedData.size();
            return null != mHelper ? mHelper.size() : 0;
        }

        @Nullable
        @Override
        public GalleryInfo getDataAt(int position) {
            if (position < 0) return null;
            if (hasSectionDivider()) {
                if (position == mSectionDividerPosition) return null;
                if (position > mSectionDividerPosition) position--;
            }
            return getGalleryAtIndex(position);
        }

        @Nullable
        GalleryInfo getGalleryAtIndex(int position) {
            if (mRatingSortMode) return mRatingData != null && position >= 0 && position < mRatingData.size()
                    ? mRatingData.get(position) : null;
            if (mDownloadedOnlyMode) {
                return mDownloadedData != null && position >= 0
                        && position < mDownloadedData.size()
                        ? mDownloadedData.get(position) : null;
            }
            if (hasPopularProjection()) {
                return position >= 0 && position < mPopularData.size() ? mPopularData.get(position) : null;
            }
            if (hasSearchRatingProjection()) {
                return position >= 0 && position < mSearchRatingData.size() ? mSearchRatingData.get(position) : null;
            }
            if (hasViewedProjection()) {
                return position >= 0 && position < mViewedData.size() ? mViewedData.get(position) : null;
            }
            return null != mHelper ? mHelper.getDataAtEx(position) : null;
        }

        @Override
        public int getItemViewType(int position) {
            return hasSectionDivider() && position == mSectionDividerPosition
                    ? TYPE_SECTION_DIVIDER : super.getItemViewType(position);
        }

        @Override
        public GalleryHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            if (viewType != TYPE_SECTION_DIVIDER) return super.onCreateViewHolder(parent, viewType);
            View divider = LayoutInflater.from(parent.getContext()).inflate(
                    R.layout.item_popular_history_divider, parent, false);
            StaggeredGridLayoutManager.LayoutParams params = new StaggeredGridLayoutManager.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setFullSpan(true);
            divider.setLayoutParams(params);
            divider.setOnClickListener(v -> {
                if (mHelper != null) mHelper.refresh();
            });
            return new GalleryHolder(divider, null, null, TYPE_INVALID);
        }

        @Override
        public void onBindViewHolder(GalleryHolder holder, int position) {
            if (getItemViewType(position) != TYPE_SECTION_DIVIDER) super.onBindViewHolder(holder, position);
        }

        boolean appendPopularRepeatedGalleries() {
            int oldCount = getItemCount();
            rebuildPopularData();
            if (mDownloadedOnlyMode) rebuildDownloadedData();
            rebuildSectionDivider();
            int added = getItemCount() - oldCount;
            if (added > 0) notifyItemRangeInserted(oldCount, added);
            return added > 0;
        }

        void onDownloadedOnlyModeChanged() {
            rebuildPopularData();
            rebuildViewedData();
            rebuildSearchRatingData();
            rebuildDownloadedData();
            rebuildSectionDivider();
            notifyDataSetChanged();
        }

        void onSourceDataSetChanged() {
            rebuildPopularData();
            rebuildViewedData();
            rebuildSearchRatingData();
            if (mDownloadedOnlyMode) {
                rebuildDownloadedData();
            }
            rebuildSectionDivider();
            notifyDataSetChanged();
        }

        void onSourceItemRangeInserted(int positionStart, int itemCount) {
            if (mRatingSortMode || hasPopularProjection() || hasViewedProjection() || hasSearchRatingProjection()) {
                onSourceDataSetChanged();
                return;
            }
            if (mDownloadedOnlyMode) {
                rebuildDownloadedData();
                notifyDataSetChanged();
            } else {
                notifyItemRangeInserted(positionStart, itemCount);
            }
        }

        void onSourceItemRangeRemoved(int positionStart, int itemCount) {
            if (mRatingSortMode || hasPopularProjection() || hasViewedProjection() || hasSearchRatingProjection()) {
                onSourceDataSetChanged();
                return;
            }
            if (mDownloadedOnlyMode) {
                rebuildDownloadedData();
                notifyDataSetChanged();
            } else {
                notifyItemRangeRemoved(positionStart, itemCount);
            }
        }

        private void rebuildDownloadedData() {
            mDownloadedData.clear();
            DownloadManager downloadManager = GalleryListScene.this.mDownloadManager;
            if (!mDownloadedOnlyMode || mHelper == null || downloadManager == null) {
                return;
            }
            for (GalleryInfo galleryInfo : getSourceData()) {
                if (galleryInfo == null) {
                    continue;
                }
                boolean downloaded = downloadManager.containDownloadInfo(galleryInfo.gid);
                // Match the update badge using the existing local gallery version index.
                boolean updateAvailable = !downloaded && galleryInfo.firstGid != null
                        && galleryInfo.firstGid > 0L
                        && downloadManager.hasOlderGalleryVersion(galleryInfo.firstGid, galleryInfo.gid);
                if (downloaded || updateAvailable) {
                    mDownloadedData.add(galleryInfo);
                }
            }
        }

        int findVisiblePosition(long gid) {
            int size = getItemCount();
            for (int i = 0; i < size; i++) {
                GalleryInfo galleryInfo = getDataAt(i);
                if (galleryInfo != null && galleryInfo.gid == gid) {
                    return i;
                }
            }
            return -1;
        }

        void addVisibleGidsTo(@NonNull Set<Long> gids) {
            int size = getItemCount();
            for (int i = 0; i < size; i++) {
                GalleryInfo galleryInfo = getDataAt(i);
                if (galleryInfo != null) {
                    gids.add(galleryInfo.gid);
                }
            }
        }

        boolean hasVisibleGidOutside(@NonNull Set<Long> gids) {
            for (GalleryInfo galleryInfo : mDownloadedData) {
                if (!gids.contains(galleryInfo.gid)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        protected boolean isGallerySelected(@NonNull GalleryInfo galleryInfo) {
            return mMultiSelectMode && mSelectedGids.contains(galleryInfo.gid);
        }

    }

    class GalleryListHelper extends GalleryInfoContentHelper {

        void cancelPageTask() { cancelCurrentTask(); }

        @Override
        protected int getAdapterPosition(int dataPosition) {
            if (mAdapter == null || !mAdapter.hasDisplayProjection()) return dataPosition;
            GalleryInfo gallery = getDataAtEx(dataPosition);
            int position = gallery == null ? -1 : mAdapter.findVisiblePosition(gallery.gid);
            return Math.max(0, position);
        }

        @Override
        protected int getDataPosition(int adapterPosition) {
            if (mAdapter == null || !mAdapter.hasDisplayProjection()) return adapterPosition;
            if (adapterPosition < 0) return -1;
            GalleryInfo gallery = mAdapter.getDataAt(adapterPosition);
            if (gallery == null) gallery = mAdapter.getDataAt(adapterPosition + 1);
            return gallery == null ? -1 : getData().indexOf(gallery);
        }

        @Override
        protected boolean onInterceptFooterRefresh() {
            if (mRatingSortMode && !mRatingLoading) {
                GalleryRatingSortController controller = getRatingSortController();
                boolean cached = getLoadedRangeData(controller.targetPages(), controller.cutoff()).size() < size();
                controller.setRange(0, null);
                if (cached) {
                    controller.restart();
                    return true;
                }
            }
            if (!isPopularMode() || !mPopularResponseReady
                    || mPopularViewMode != PopularGalleryHistory.UPDATES) return false;
            if (!mPopularRequestInFlight && !mMultiSelectMode && !mPopularRepeatedExpanded
                    && mPopularHistory != null && mPopularHistorySite == Settings.getGallerySite()
                    && mAdapter != null) {
                mPopularRepeatedExpanded = true;
                if (mAdapter.appendPopularRepeatedGalleries()) scrollToRevealNewContent();
                if (mRatingSortMode && !mRatingLoading) getRatingSortController().restart();
                updatePopularActions();
            }
            return true;
        }

        private boolean mRefreshChangedSubscription;

        private void refreshChangedSubscription() {
            mSavedSubscriptionResult = null;
            mRefreshChangedSubscription = true;
            refresh();
        }

        @Override
        public void refresh() {
            mRatingSearchCoverage.clear();
            mSubscriptionReusedTitle = null;
            mSubscriptionStaleResult = false;
            updateSubscriptionResultTitle();
            updateModeActions();
            stopRatingLoading();
            if (mRatingSortController != null) mRatingSortController.clearRatings();
            stopDownloadedPageScan(false);
            super.refresh();
        }

        @Override public void goTo(int page) {
            mRatingSearchCoverage.clear();
            boolean wasSorted = mRatingSortMode;
            restoreRatingOrder();
            if (wasSorted) showTip(R.string.gallery_rating_sort_jump_reset, LENGTH_SHORT);
            super.goTo(page);
        }

        @Override protected boolean shouldRevealNextPage() {
            return !mRatingLoading && !mRatingSortMode;
        }

        private void prepareSeenState(int taskId, boolean restoringSavedResult) {
            if (!isCurrentTaskRefresh(taskId) || mUrlBuilder == null) return;
            mProjectionResetPending = true;
            boolean captureUnread = isSubscriptionMode() && mSubscriptionUpdateManager != null
                    && !mSubscriptionPreserveSnapshot && !restoringSavedResult;
            if (isSubscriptionMode()) {
                mSubscriptionPendingUnread.clear();
                if (!captureUnread) {
                    mSubscriptionPendingUnread.addAll(mSubscriptionNewGids);
                }
                mSubscriptionRefreshPending = true;
            }
            mSubscriptionPreserveSnapshot = false;
            startGalleryHistory(captureUnread);
        }

        @Override
        protected void getPageData(int taskId, int type, int page) {
            boolean refreshChangedSubscription = mRefreshChangedSubscription;
            mRefreshChangedSubscription = false;
            CompletableFuture<SubscriptionUpdateManager.RecentCheckResult> saved = mSavedSubscriptionResult;
            mSavedSubscriptionResult = null;
            MainActivity activity = getActivity2();
            if (null == activity || null == mClient || null == mUrlBuilder) {
                prepareSeenState(taskId, false);
                return;
            }
            if (saved == null) prepareSeenState(taskId, false);
            prepareYesterdayTopListRequest(page);
            mLastRequestedRatingMinimum = mUrlBuilder.getEffectiveMinRatingHundredths();
            mLastRequestedPreciseRating = Settings.getEnablePreciseRatingFilter();

            if (!refreshChangedSubscription && isSubscriptionMode() && mSubscriptionUpdateManager != null) {
                int mode = mUrlBuilder.getMode();
                if (mSubscriptionUpdateManager.awaitCurrentCheck(result -> {
                    if (mHelper != this || !isCurrentTask(taskId) || mUrlBuilder == null
                            || mUrlBuilder.getMode() != mode || getActivity2() == null) return;
                    if (result == null || !result.hasCheckedResultForMode(mode)) {
                        onGetGalleryListFailure(new IllegalStateException(
                                getString(R.string.subscription_updates_failed)), taskId);
                    } else if (isBookmarkSubscriptionMode()) {
                        loadBookmarkSubscriptions(taskId, activity, isGlobalSubscriptionMode(), result, true);
                    } else {
                        for (var source : result.sources) {
                            if (source.isEhSubscription() && !source.requiresDisplayPreparation
                                    && source.ratingMinimumHundredths == mUrlBuilder.getEffectiveMinRatingHundredths()) {
                                mBorrowedEhTaskId = taskId;
                                onGetGalleryListSuccess(source.asPageResult(), taskId);
                                return;
                            }
                        }
                        onGetGalleryListFailure(new IllegalStateException(
                                getString(R.string.subscription_updates_failed)), taskId);
                    }
                })) {
                    // A retry should fetch again after a failed wait. Reopening can still select the saved result.
                    if (saved != null) prepareSeenState(taskId, false);
                    return;
                }
            }

            if (isPopularMode()) {
                mPopularRequestInFlight = true;
                updatePopularActions();
                String url = mUrlBuilder.build();
                int site = Settings.getGallerySite();
                loadPopularHistory(site, () -> {
                    if (mHelper != this || !isCurrentTask(taskId) || !isPopularMode()) return;
                    EhRequest request = new EhRequest();
                    request.setMethod(EhClient.METHOD_GET_GALLERY_LIST);
                    request.setCallback(new GetGalleryListListener(getContext(),
                            activity.getStageId(), getTag(), taskId));
                    request.setArgs(url, ListUrlBuilder.MODE_WHATS_HOT, false, false,
                            mUrlBuilder.getEffectiveMinRatingHundredths(), false,
                            SubscriptionGallerySnapshot.copy(
                                    mPopularHistory.galleries(PopularGalleryHistory.CURRENT)));
                    executeListRequest(request);
                });
                return;
            }

            if (isBookmarkSubscriptionMode()) {
                boolean includeEh = isGlobalSubscriptionMode();
                if (saved == null) {
                    loadBookmarkSubscriptions(taskId, activity, includeEh, null, false);
                } else {
                    int mode = mUrlBuilder.getMode();
                    saved.exceptionally(error -> null).thenAccept(result -> activity.runOnUiThread(() -> {
                        if (!isCurrentSubscriptionTask(taskId, includeEh, activity)) return;
                        boolean hasSnapshot = result != null && result.displaySnapshot(mode) != null;
                        prepareSeenState(taskId, hasSnapshot);
                        if (!hasSnapshot && mSubscriptionUpdateManager != null) {
                            mSubscriptionUpdateManager.onSubscriptionOpened(mode);
                        }
                        loadBookmarkSubscriptions(taskId, activity, includeEh, result, false);
                    }));
                }
                return;
            } else if (mBookmarkSubscriptionCoordinator != null
                    && mBookmarkSubscriptionCoordinator.isLoading()) {
                mBookmarkSubscriptionCoordinator.cancel();
            }

            mUrlBuilder.setPageIndex(page);
            if (ListUrlBuilder.MODE_IMAGE_SEARCH == mUrlBuilder.getMode()) {
                EhRequest request = new EhRequest();
                request.setMethod(EhClient.METHOD_IMAGE_SEARCH);
                request.setCallback(new GetGalleryListListener(getContext(),
                        activity.getStageId(), getTag(), taskId));
                request.setArgs(new File(StringUtils.avoidNull(mUrlBuilder.getImagePath())),
                        mUrlBuilder.isUseSimilarityScan(),
                        mUrlBuilder.isOnlySearchCovers(), mUrlBuilder.isShowExpunged());
                executeListRequest(request);
            } else {
                String url = mUrlBuilder.build();
                EhRequest request = new EhRequest();
                request.setMethod(EhClient.METHOD_GET_GALLERY_LIST);
                request.setCallback(new GetGalleryListListener(getContext(),
                        activity.getStageId(), getTag(), taskId));
                request.setArgs(url, mUrlBuilder.getMode(), false, false,
                        mUrlBuilder.getEffectiveMinRatingHundredths(), !mRatingLoading);
                executeListRequest(request);
            }
        }

        private boolean isCurrentSubscriptionTask(int taskId, boolean includeEh, MainActivity activity) {
            return mHelper == this && isCurrentTask(taskId) && getActivity2() == activity
                    && isBookmarkSubscriptionMode() && isGlobalSubscriptionMode() == includeEh;
        }

        private void loadBookmarkSubscriptions(int taskId, @NonNull MainActivity activity,
                boolean includeEhSubscription, @Nullable SubscriptionUpdateManager.RecentCheckResult recentCheckResult,
                boolean completedCheckOnly) {
            if (recentCheckResult != null && recentCheckResult.displaySnapshot(includeEhSubscription
                    ? ListUrlBuilder.MODE_GLOBAL_SUBSCRIPTION : ListUrlBuilder.MODE_BOOKMARK_SUBSCRIPTION) != null) {
                BookmarkSubscriptionCoordinator coordinator = getBookmarkSubscriptionCoordinator();
                if (coordinator != null) coordinator.refresh(taskId, Collections.emptyList(), includeEhSubscription,
                        recentCheckResult, mUrlBuilder.getEffectiveMinRatingHundredths(), completedCheckOnly);
                return;
            }
            executorService.execute(() -> {
                final List<QuickSearch> subscriptions;
                try {
                    subscriptions = EhDB.getSubscribedQuickSearch();
                } catch (Exception e) {
                    activity.runOnUiThread(() -> {
                        if (isCurrentSubscriptionTask(taskId, includeEhSubscription, activity)) {
                            onGetGalleryListFailure(e, taskId);
                        }
                    });
                    return;
                }

                activity.runOnUiThread(() -> {
                    if (!isCurrentSubscriptionTask(taskId, includeEhSubscription, activity)) return;
                    BookmarkSubscriptionCoordinator coordinator =
                            getBookmarkSubscriptionCoordinator();
                    if (coordinator != null) {
                        coordinator.refresh(taskId, subscriptions, includeEhSubscription,
                                recentCheckResult, mUrlBuilder.getEffectiveMinRatingHundredths(), completedCheckOnly);
                    }
                });
            });
        }

        @Override
        protected void getPageData(int taskId, int type, int page, String append) {
            // empty
        }

        @Override
        protected void getExPageData(int pageAction, int taskId, int page) {
            MainActivity activity = getActivity2();
            if (null == activity || null == mClient || null == mUrlBuilder) {
                return;
            }
            prepareYesterdayTopListRequest(page);
            if (isPopularMode()) {
                getPageData(taskId, pageAction, page);
                return;
            }
            prepareSeenState(taskId, false);
            if (isBookmarkSubscriptionMode()) {
                BookmarkSubscriptionCoordinator coordinator =
                        getBookmarkSubscriptionCoordinator();
                if (coordinator != null) {
                    coordinator.loadMore(taskId, mUrlBuilder.getEffectiveMinRatingHundredths());
                }
                return;
            }
            mUrlBuilder.setPageIndex(page);
            String url = mUrlBuilder.build(pageAction, mHelper);
            if (url == null || url.isEmpty()) {
                Toast.makeText(getContext(), R.string.gallery_list_action_url_missed, Toast.LENGTH_LONG).show();
                if (mHelper != null) {
                    mHelper.cancelCurrentTask();
                }
                return;
            }
            EhRequest request = new EhRequest();
            request.setMethod(EhClient.METHOD_GET_GALLERY_LIST);
            request.setCallback(new GetGalleryListListener(getContext(),
                    activity.getStageId(), getTag(), taskId));
            request.setArgs(url, mUrlBuilder.getMode(), false, false,
                    mUrlBuilder.getEffectiveMinRatingHundredths(), pageAction == GOTO_NEXT_PAGE && !mRatingLoading);
            executeListRequest(request);
        }


        @Override
        protected Context getContext() {
            return GalleryListScene.this.getEHContext();
        }

        @SuppressLint("NotifyDataSetChanged")
        @Override
        protected void notifyDataSetChanged() {
            if (null != mAdapter) {
                mAdapter.onSourceDataSetChanged();
            }
        }

        @Override
        protected void notifyItemRangeRemoved(int positionStart, int itemCount) {
            if (null != mAdapter) {
                mAdapter.onSourceItemRangeRemoved(positionStart, itemCount);
            }
        }

        @Override
        protected void notifyItemRangeInserted(int positionStart, int itemCount) {
            if (null != mAdapter) {
                mAdapter.onSourceItemRangeInserted(positionStart, itemCount);
            }
        }

        @Override
        protected boolean shouldRequestNextPageOnScroll(int dy) {
            if (mRatingLoading) return false;
            if (isPopularMode()) return false;
            if (mRatingSortMode) return mRatingBrowseGestureArmed && dy > 0 && hasNextPage();
            return !mDownloadedOnlyMode || (mDownloadedBrowseGestureArmed
                    && !mDownloadedPageScanActive && dy > 0 && hasNextPage());
        }

        @Override
        protected void onNextPageRequestFromScroll() {
            if (mRatingSortMode) {
                mRatingBrowseGestureArmed = false;
                return;
            }
            if (mDownloadedOnlyMode) {
                prepareDownloadedPageScan();
            }
        }

        @Override
        public void onShowView(View hiddenView, View shownView) {
            if (null != mSearchBarMover) {
                mSearchBarMover.showSearchBar();
            }
            showActionFab();
        }

        @Override
        protected boolean isDuplicate(GalleryInfo d1, GalleryInfo d2) {
            return d1.gid == d2.gid;
        }

        @Override
        protected void onScrollToPosition(int postion) {
            if (0 == postion) {
                if (null != mSearchBarMover) {
                    mSearchBarMover.showSearchBar();
                }
                showActionFab();
            }
        }
    }

    private static class GetGalleryListListener extends EhCallback<GalleryListScene, GalleryListParser.Result> {

        private final int mTaskId;

        public GetGalleryListListener(Context context, int stageId, String sceneTag, int taskId) {
            super(context, stageId, sceneTag);
            mTaskId = taskId;
        }

        @Override
        public void onSuccess(GalleryListParser.Result result) {
            GalleryListScene scene = getScene();
            if (scene != null) {
                scene.onGetGalleryListSuccess(result, mTaskId);
            }
        }

        @Override
        public void onFailure(Exception e) {
            GalleryListScene scene = getScene();
            if (scene != null) {
                scene.onGetGalleryListFailure(e, mTaskId);
            }
        }

        @Override
        public void onCancel() {
        }

        @Override
        public boolean isInstance(SceneFragment scene) {
            return scene instanceof GalleryListScene;
        }
    }

    private static class AddToFavoriteListener extends EhCallback<GalleryListScene, Void> {

        public AddToFavoriteListener(Context context, int stageId, String sceneTag) {
            super(context, stageId, sceneTag);
        }

        @Override
        public void onSuccess(Void result) {
            showTip(R.string.add_to_favorite_success, LENGTH_SHORT);
        }

        @Override
        public void onFailure(Exception e) {
            showTip(R.string.add_to_favorite_failure, LENGTH_LONG);
        }

        @Override
        public void onCancel() {
        }

        @Override
        public boolean isInstance(SceneFragment scene) {
            return scene instanceof GalleryListScene;
        }
    }

    private static class RemoveFromFavoriteListener extends EhCallback<GalleryListScene, Void> {

        public RemoveFromFavoriteListener(Context context, int stageId, String sceneTag) {
            super(context, stageId, sceneTag);
        }

        @Override
        public void onSuccess(Void result) {
            showTip(R.string.remove_from_favorite_success, LENGTH_SHORT);
        }

        @Override
        public void onFailure(Exception e) {
            showTip(R.string.remove_from_favorite_failure, LENGTH_LONG);
        }

        @Override
        public void onCancel() {
        }

        @Override
        public boolean isInstance(SceneFragment scene) {
            return scene instanceof GalleryListScene;
        }
    }
}
