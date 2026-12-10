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

package com.hippo.ehviewer.ui;

import static android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION;
import static android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION;

import static com.hippo.ehviewer.util.ClipboardUtil.createAnnouncerFromClipboardUrl;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.PersistableBundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.TabStopSpan;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
//补一下，不然编译不通过
import android.os.Build;
import android.os.Environment;
//
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.navigation.NavigationView;
import com.google.android.material.snackbar.Snackbar;
import com.hippo.drawerlayout.DrawerLayout;
import com.hippo.ehviewer.AppConfig;
import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.callBack.ImageChangeCallBack;
import com.hippo.ehviewer.client.EhCookieStore;
import com.hippo.ehviewer.client.EhTagDatabase;
import com.hippo.ehviewer.client.EhUrl;
import com.hippo.ehviewer.client.EhUrlOpener;
import com.hippo.ehviewer.client.EhUtils;
import com.hippo.ehviewer.client.SubscriptionUpdateManager;
import com.hippo.ehviewer.client.YesterdayTopListReadState;
import com.hippo.ehviewer.client.data.ListUrlBuilder;
import com.hippo.ehviewer.ui.fragment.GalleryVersionMaintenance;
import com.hippo.ehviewer.ui.fragment.SubscriptionUpdatePreferences;
import com.hippo.ehviewer.ui.main.UserImageChange;
import com.hippo.ehviewer.ui.scene.AnalyticsScene;
import com.hippo.ehviewer.ui.scene.BaseScene;
import com.hippo.ehviewer.ui.scene.sign.CookieSignInScene;
import com.hippo.ehviewer.ui.scene.download.DownloadLabelsScene;
import com.hippo.ehviewer.ui.scene.download.DownloadsScene;
import com.hippo.ehviewer.ui.scene.download.SingleLabelDownloadsScene;
import com.hippo.ehviewer.ui.scene.gallery.list.BookmarkSearchResultScene;
import com.hippo.ehviewer.ui.scene.gallery.list.FavoritesScene;
import com.hippo.ehviewer.ui.scene.GalleryCommentsScene;
import com.hippo.ehviewer.ui.scene.gallery.detail.GalleryDetailScene;
import com.hippo.ehviewer.ui.scene.GalleryInfoScene;
import com.hippo.ehviewer.ui.scene.gallery.list.GalleryListScene;
import com.hippo.ehviewer.ui.scene.GalleryPreviewsScene;
import com.hippo.ehviewer.widget.EhDrawerView;
import com.hippo.ehviewer.ui.scene.gallery.list.SubscriptionListScene;
import com.hippo.ehviewer.ui.scene.gallery.list.SubscriptionsScene;
import com.hippo.ehviewer.ui.scene.sign.GetProfileScene;
import com.hippo.ehviewer.ui.scene.topList.EhTopListScene;
import com.hippo.ehviewer.ui.scene.history.HistoryScene;
import com.hippo.ehviewer.ui.scene.watchlater.WatchLaterScene;
import com.hippo.ehviewer.ui.scene.history.ReadingHistoryScene;
import com.hippo.ehviewer.ui.scene.history.GalleryUpdateHistoryScene;
import com.hippo.ehviewer.ui.scene.ProgressScene;
import com.hippo.ehviewer.ui.scene.gallery.list.QuickSearchScene;
import com.hippo.ehviewer.ui.scene.SecurityScene;
import com.hippo.ehviewer.ui.scene.SelectSiteScene;
import com.hippo.ehviewer.ui.scene.sign.SignInScene;
import com.hippo.ehviewer.ui.scene.SolidScene;
import com.hippo.ehviewer.ui.scene.WarningScene;
import com.hippo.ehviewer.ui.scene.sign.WebViewSignInScene;
import com.hippo.ehviewer.ui.splash.SplashActivity;
import com.hippo.ehviewer.updater.AppUpdater;
import com.hippo.ehviewer.widget.EhDrawerLayout;
import com.hippo.ehviewer.widget.LimitsCountView;
import com.hippo.ehviewer.widget.NavigationReachHelper;
import com.hippo.ehviewer.widget.RecyclerBlankTapAligner;
import com.hippo.ehviewer.widget.ShowcaseGuide;
import com.hippo.io.UniFileInputStreamPipe;
import com.hippo.network.Network;
import com.hippo.scene.Announcer;
import com.hippo.scene.SceneFragment;
import com.hippo.scene.StageActivity;
import com.hippo.unifile.UniFile;
import com.hippo.util.BitmapUtils;
import com.hippo.util.GifHandler;
import com.hippo.util.PermissionRequester;
import com.hippo.widget.AvatarImageView;
import com.hippo.lib.yorozuya.IOUtils;
import com.hippo.lib.yorozuya.ResourcesUtils;
import com.hippo.lib.yorozuya.SimpleHandler;
import com.hippo.lib.yorozuya.ViewUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.time.Clock;
import java.util.LinkedList;
import java.util.List;

import okhttp3.Cookie;
import okhttp3.HttpUrl;

public final class MainActivity extends StageActivity
        implements NavigationView.OnNavigationItemSelectedListener, ImageChangeCallBack, DrawerLayout.DrawerListener,
        EhDrawerLayout.RightDrawerPushCallback {

    private static final int PERMISSION_REQUEST_WRITE_EXTERNAL_STORAGE = 0;

    private static final int REQUEST_CODE_SETTINGS = 0;

    private static final String KEY_NAV_CHECKED_ITEM = "nav_checked_item";
//    private static final String KEY_CLIP_TEXT_HASH_CODE = "clip_text_hash_code";

    /*---------------
     Whole life cycle
     ---------------*/
    @Nullable
    private EhDrawerLayout mDrawerLayout;
    @Nullable
    private NavigationView mNavView;
    @Nullable
    private NavigationReachHelper mNavigationReach;
    @Nullable
    private ShowcaseGuide mPopularGuide;
    @Nullable
    private FrameLayout mRightDrawer;
    @Nullable
    private AvatarImageView mAvatar;
    @Nullable
    private ImageView mHeaderBackground;
    @Nullable
    private TextView mDisplayName;
    @Nullable
    private LimitsCountView limitsCountView;
    @Nullable
    UserImageChange userImageChange;
    @Nullable
    private SubscriptionUpdateManager mSubscriptionUpdateManager;
    @Nullable
    private TextView mEhSubscriptionBadge;
    @Nullable
    private TextView mBookmarkSubscriptionBadge;
    @Nullable
    private TextView mGlobalSubscriptionBadge;
    @Nullable
    private TextView mSubscriptionUpdateCountdown;
    @Nullable
    private TextView mYesterdayTopListBadge;
    private boolean mYesterdayTopListBadgeRunning;
    private final Clock mYesterdayTopListClock = Clock.systemUTC();
    @Nullable
    private AlertDialog mGalleryVersionUpdatePrompt;
    @Nullable
    private AlertDialog mSubscriptionUpdateSettingsDialog;
    private boolean mSubscriptionUpdatesStarted;
    private boolean mSubscriptionCountdownRunning;

    private final Handler mSubscriptionUpdateHandler =
            new Handler(Looper.getMainLooper());
    private final Runnable mSubscriptionUpdateRunnable = () -> {
        SubscriptionUpdateManager manager = mSubscriptionUpdateManager;
        if (!mSubscriptionUpdatesStarted || manager == null
                || !Settings.getAutoSubscriptionUpdates()) {
            return;
        }
        if (!Settings.getAutoSubscriptionUpdatesEh()
                && !Settings.getAutoSubscriptionUpdatesBookmark()) {
            scheduleSubscriptionUpdateCheckAfterInterval();
            return;
        }
        manager.checkForUpdates(false);
        scheduleSubscriptionUpdateCheck();
    };

    private final Runnable mSubscriptionCountdownRunnable =
            this::renderSubscriptionUpdateCountdown;

    private final Runnable mYesterdayTopListBadgeRunnable = this::renderYesterdayTopListBadge;
    private final BroadcastReceiver mYesterdayTopListClockReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            renderYesterdayTopListBadge();
        }
    };

    private final SubscriptionUpdateManager.Listener mSubscriptionUpdateListener =
            new SubscriptionUpdateManager.Listener() {
                @Override
                public void onSubscriptionUpdateStateChanged() {
                    renderSubscriptionUpdateState();
                    scheduleSubscriptionUpdateCheck();
                }

                @Override
                public void onSubscriptionUpdateCheckFinished(
                        @NonNull SubscriptionUpdateManager.CheckResult result) {
                    renderSubscriptionUpdateState();
                    scheduleSubscriptionUpdateCheck();
                    showSubscriptionUpdateResult(result);
                }
            };

    private int mNavCheckedItem = 0;
    private boolean mHistorySidebarExpanded;

    GifHandler gifHandler;

    Bitmap backgroundBit;

    Handler handlerB = new Handler(Looper.getMainLooper()) {
        @Override
        public void handleMessage(@NonNull Message msg) {
            int mNextFrame = gifHandler.updateFrame(backgroundBit);
            handlerB.sendEmptyMessageDelayed(1, mNextFrame);
            mHeaderBackground.setImageBitmap(backgroundBit);
        }
    };

    static {
        registerLaunchMode(SecurityScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TASK);
        registerLaunchMode(WarningScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TASK);
        registerLaunchMode(AnalyticsScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TASK);
        registerLaunchMode(SignInScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TASK);
        registerLaunchMode(WebViewSignInScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TASK);
        registerLaunchMode(CookieSignInScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TASK);
        registerLaunchMode(GetProfileScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TASK);
        registerLaunchMode(SelectSiteScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TASK);
        registerLaunchMode(GalleryListScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TOP);
        registerLaunchMode(BookmarkSearchResultScene.class, SceneFragment.LAUNCH_MODE_STANDARD);
        registerLaunchMode(EhTopListScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TOP);
        registerLaunchMode(QuickSearchScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TASK);
        registerLaunchMode(SubscriptionsScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TASK);
        registerLaunchMode(SubscriptionListScene.class, SceneFragment.LAUNCH_MODE_SHARED);
        registerLaunchMode(GalleryDetailScene.class, SceneFragment.LAUNCH_MODE_STANDARD);
        registerLaunchMode(GalleryInfoScene.class, SceneFragment.LAUNCH_MODE_STANDARD);
        registerLaunchMode(GalleryCommentsScene.class, SceneFragment.LAUNCH_MODE_STANDARD);
        registerLaunchMode(GalleryPreviewsScene.class, SceneFragment.LAUNCH_MODE_STANDARD);
        registerLaunchMode(DownloadsScene.class, SceneFragment.LAUNCH_MODE_SHARED);
        registerLaunchMode(SingleLabelDownloadsScene.class, SceneFragment.LAUNCH_MODE_STANDARD);
        registerLaunchMode(DownloadLabelsScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TASK);
        registerLaunchMode(FavoritesScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TASK);
        registerLaunchMode(HistoryScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TOP);
        registerLaunchMode(WatchLaterScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TOP);
        registerLaunchMode(ReadingHistoryScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TOP);
        registerLaunchMode(GalleryUpdateHistoryScene.class, SceneFragment.LAUNCH_MODE_SINGLE_TOP);
        registerLaunchMode(ProgressScene.class, SceneFragment.LAUNCH_MODE_STANDARD);
    }

    @Override
    protected int getThemeResId(int theme) {
        switch (theme) {
            case Settings.THEME_LIGHT:
            default:
                return R.style.AppTheme_Main;
            case Settings.THEME_DARK:
                return R.style.AppTheme_Main_Dark;
            case Settings.THEME_BLACK:
                return R.style.AppTheme_Main_Black;
        }
    }

    @Override
    public int getContainerViewId() {
        return R.id.fragment_container;
    }

    @NonNull
    @Override
    protected Announcer getLaunchAnnouncer() {
        if (!TextUtils.isEmpty(Settings.getSecurity())) {
            return new Announcer(SecurityScene.class);
        } else if (Settings.getShowWarning()) {
            return new Announcer(WarningScene.class);
        } else if (Settings.getAskAnalytics()) {
            return new Announcer(AnalyticsScene.class);
        } else if (EhUtils.needSignedIn(this)) {
            return new Announcer(SignInScene.class);
        } else if (Settings.getSelectSite()) {
            return new Announcer(SelectSiteScene.class);
        } else {
            Bundle args = new Bundle();
            args.putString(GalleryListScene.KEY_ACTION, Settings.getLaunchPageGalleryListSceneAction());
            return new Announcer(GalleryListScene.class).setArgs(args);
        }
    }

    // Sometimes scene can't show directly
    private Announcer processAnnouncer(Announcer announcer) {
        if (0 == getSceneCount()) {
            if (!TextUtils.isEmpty(Settings.getSecurity())) {
                Bundle newArgs = new Bundle();
                newArgs.putString(SecurityScene.KEY_TARGET_SCENE, announcer.getClazz().getName());
                newArgs.putBundle(SecurityScene.KEY_TARGET_ARGS, announcer.getArgs());
                return new Announcer(SecurityScene.class).setArgs(newArgs);
            } else if (Settings.getShowWarning()) {
                Bundle newArgs = new Bundle();
                newArgs.putString(WarningScene.KEY_TARGET_SCENE, announcer.getClazz().getName());
                newArgs.putBundle(WarningScene.KEY_TARGET_ARGS, announcer.getArgs());
                return new Announcer(WarningScene.class).setArgs(newArgs);
            } else if (Settings.getAskAnalytics()) {
                Bundle newArgs = new Bundle();
                newArgs.putString(AnalyticsScene.KEY_TARGET_SCENE, announcer.getClazz().getName());
                newArgs.putBundle(AnalyticsScene.KEY_TARGET_ARGS, announcer.getArgs());
                return new Announcer(AnalyticsScene.class).setArgs(newArgs);
            } else if (EhUtils.needSignedIn(this)) {
                Bundle newArgs = new Bundle();
                newArgs.putString(SignInScene.KEY_TARGET_SCENE, announcer.getClazz().getName());
                newArgs.putBundle(SignInScene.KEY_TARGET_ARGS, announcer.getArgs());
                return new Announcer(SignInScene.class).setArgs(newArgs);
            } else if (Settings.getSelectSite()) {
                Bundle newArgs = new Bundle();
                newArgs.putString(SelectSiteScene.KEY_TARGET_SCENE, announcer.getClazz().getName());
                newArgs.putBundle(SelectSiteScene.KEY_TARGET_ARGS, announcer.getArgs());
                return new Announcer(SelectSiteScene.class).setArgs(newArgs);
            }
        }
        return announcer;
    }

    private File saveImageToTempFile(UniFile file) {
        if (null == file) {
            return null;
        }

        Bitmap bitmap = null;
        try {
            bitmap = BitmapUtils.decodeStream(new UniFileInputStreamPipe(file),
                    -1, -1, 500 * 500, false, false, null);
        } catch (OutOfMemoryError e) {
            // Ignore
        }
        if (null == bitmap) {
            return null;
        }

        File temp = AppConfig.createTempFile();
        if (null == temp) {
            return null;
        }

        OutputStream os = null;
        try {
            os = new FileOutputStream(temp);
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, os);
            return temp;
        } catch (IOException e) {
            return null;
        } finally {
            IOUtils.closeQuietly(os);
        }
    }

    private boolean handleIntent(Intent intent) {
        if (intent == null) {
            return false;
        }

        String action = intent.getAction();
        if (Intent.ACTION_VIEW.equals(action)) {
            Uri uri = intent.getData();
            if (uri == null) {
                return false;
            }
            Announcer announcer = EhUrlOpener.parseUrl(uri.toString());
            if (announcer != null) {
                startScene(processAnnouncer(announcer));
                return true;
            }
        } else if (Intent.ACTION_SEND.equals(action)) {
            String type = intent.getType();
            if ("text/plain".equals(type)) {
                ListUrlBuilder builder = new ListUrlBuilder();
                builder.setKeyword(intent.getStringExtra(Intent.EXTRA_TEXT));
                startScene(processAnnouncer(GalleryListScene.getStartAnnouncer(builder)));
                return true;
            } else {
                assert type != null;
                if (type.startsWith("image/")) {
                    Uri uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
                    if (null != uri) {
                        UniFile file = UniFile.fromUri(this, uri);
                        File temp = saveImageToTempFile(file);
                        if (null != temp) {
                            ListUrlBuilder builder = new ListUrlBuilder();
                            builder.setMode(ListUrlBuilder.MODE_IMAGE_SEARCH);
                            builder.setImagePath(temp.getPath());
                            builder.setUseSimilarityScan(true);
                            builder.setShowExpunged(true);
                            startScene(processAnnouncer(GalleryListScene.getStartAnnouncer(builder)));
                            return true;
                        }
                    }
                }
            }
        }

        return false;
    }

    @Override
    protected void onUnrecognizedIntent(@Nullable Intent intent) {
        Class<?> clazz = getTopSceneClass();
        if (clazz != null && SolidScene.class.isAssignableFrom(clazz)) {
            // TODO the intent lost
            return;
        }

        if (!handleIntent(intent)) {
            boolean handleUrl = false;
            if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction())) {
                handleUrl = true;
                Toast.makeText(this, R.string.error_cannot_parse_the_url, Toast.LENGTH_SHORT).show();
            }

            if (0 == getSceneCount()) {
                if (handleUrl) {
                    finish();
                } else {
                    Bundle args = new Bundle();
                    args.putString(GalleryListScene.KEY_ACTION, Settings.getLaunchPageGalleryListSceneAction());
                    startScene(processAnnouncer(new Announcer(GalleryListScene.class).setArgs(args)));
                }
            }
        }
    }

    @Nullable
    @Override
    protected Announcer onStartSceneFromIntent(@NonNull Class<?> clazz, @Nullable Bundle args) {
        return processAnnouncer(new Announcer(clazz).setArgs(args));
    }

    @Override
    protected void onCreate2(@Nullable Bundle savedInstanceState) {
        Intent intent = getIntent();
        if (intent != null) {
            boolean res = intent.getBooleanExtra(SplashActivity.KEY_RESTART,false);
            if (res){
                savedInstanceState = null;
            }
        }
        setContentView(R.layout.activity_main);

        mDrawerLayout = (EhDrawerLayout) ViewUtils.$$(this, R.id.draw_view);
        mDrawerLayout.setDrawerListener(this);
        mDrawerLayout.setRightDrawerPushCallback(this);
        mNavView = (NavigationView) ViewUtils.$$(this, R.id.nav_view);
        mSubscriptionUpdateManager =
                EhApplication.getSubscriptionUpdateManager(this);
        initSubscriptionUpdateBadges();
        mYesterdayTopListBadge = initNavigationBadge(R.id.nav_top_lists);
        renderYesterdayTopListBadge();
        mRightDrawer = (FrameLayout) ViewUtils.$$(this, R.id.right_drawer);
        View headerLayout = mNavView.getHeaderView(0);
        configureOneHandedNavigation(headerLayout);
        configureNavigationLongPress();
        mAvatar = (AvatarImageView) ViewUtils.$$(headerLayout, R.id.avatar);
        mAvatar.setOnClickListener(l -> onAvatarChange());
        mHeaderBackground = (ImageView) ViewUtils.$$(headerLayout, R.id.header_background);
        mHeaderBackground.setOnClickListener(l -> onBackgroundChange());
        initUserImage();
        updateProfile();
        mDisplayName = (TextView) ViewUtils.$$(headerLayout, R.id.display_name);
        TextView mChangeTheme = (TextView) ViewUtils.$$(this, R.id.change_theme);

        limitsCountView = (LimitsCountView) ViewUtils.$$(this, R.id.limits_count_view);

        mDrawerLayout.setStatusBarColor(ResourcesUtils.getAttrColor(this, androidx.appcompat.R.attr.colorPrimaryDark));
//        mDrawerLayout.setStatusBarColor(0);

        if (mNavView != null) {
//            if (Settings.isLogin()){
//                MenuItem newsItem = mNavView.getMenu().findItem(R.id.nav_eh_news);
//                newsItem.setVisible(true);
//            }
            mNavView.setNavigationItemSelectedListener(this);
        }
        if (Settings.getTheme() == 0) {
            mChangeTheme.setTextColor(getColor(R.color.theme_change_light));

            mChangeTheme.setBackgroundColor(getColor(R.color.white));
        } else if (Settings.getTheme() == 1) {
            mChangeTheme.setTextColor(getColor(R.color.theme_change_other));
            mChangeTheme.setBackgroundColor(getColor(R.color.grey_850));
        } else {
            mChangeTheme.setTextColor(getColor(R.color.theme_change_other));
            mChangeTheme.setBackgroundColor(getColor(R.color.black));
        }

        mChangeTheme.setText(getThemeText());
        mChangeTheme.setOnClickListener(v -> {
            Settings.putTheme(getNextTheme());
            ((EhApplication) getApplication()).recreate();
        });

        if (savedInstanceState == null) {
            onInit();
            checkDownloadLocation();
            if (Settings.getCellularNetworkWarning()) {
                checkCellularNetwork();
            }
        } else {
            onRestore(savedInstanceState);
        }
        EhTagDatabase.update(this);
    }

    private void configureOneHandedNavigation(View headerLayout) {
        RecyclerView menuView = findRecyclerView(mNavView);
        if (menuView == null) {
            return;
        }

        // Keep NavigationView's native scrolling, fling and edge feedback. The final item's
        // decoration is real scroll range, allowing it to stop 35% into the button-only area.
        menuView.setVerticalScrollBarEnabled(false);
        menuView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        menuView.setSaveEnabled(false);
        menuView.addItemDecoration(new RecyclerView.ItemDecoration() {
            @Override
            public void getItemOffsets(@NonNull Rect outRect, @NonNull View view,
                    @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
                RecyclerView.Adapter<?> adapter = parent.getAdapter();
                int position = parent.getChildAdapterPosition(view);
                if (adapter == null || position == RecyclerView.NO_POSITION ||
                        position != adapter.getItemCount() - 1) {
                    return;
                }

                int buttonAreaHeight = Math.max(0, parent.getHeight() - headerLayout.getHeight());
                int targetTop = headerLayout.getHeight() + Math.round(buttonAreaHeight * 0.35f);
                outRect.bottom = Math.max(0,
                        parent.getHeight() - targetTop - view.getMeasuredHeight());
            }
        });
        // Pulling past the top separates the rows from the header card and brings the first
        // row down to the middle of the drawer, within thumb reach.
        mNavigationReach = NavigationReachHelper.attach(menuView);
        // A tap on the blank space past the last row brings that row to the finger.
        RecyclerBlankTapAligner.attach(menuView);
    }

    @Nullable
    private static RecyclerView findRecyclerView(View view) {
        if (view instanceof RecyclerView) {
            return (RecyclerView) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                RecyclerView recyclerView = findRecyclerView(group.getChildAt(i));
                if (recyclerView != null) {
                    return recyclerView;
                }
            }
        }
        return null;
    }

    private void configureNavigationLongPress() {
        RecyclerView menuView = findRecyclerView(mNavView);
        if (menuView == null) {
            return;
        }
        menuView.addOnChildAttachStateChangeListener(
                new RecyclerView.OnChildAttachStateChangeListener() {
                    @Override
                    public void onChildViewAttachedToWindow(@NonNull View view) {
                        bindNavigationLongPress(view);
                    }

                    @Override
                    public void onChildViewDetachedFromWindow(@NonNull View view) {
                    }
                });
        for (int i = 0; i < menuView.getChildCount(); i++) {
            bindNavigationLongPress(menuView.getChildAt(i));
        }
        // Menu rows can be rebound without being detached. Apply indentation after
        // layout too, once the presenter has restored its default row padding.
        menuView.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            for (int i = 0; i < menuView.getChildCount(); i++) {
                updateHistoryNavigationIndent(menuView.getChildAt(i));
            }
        });
    }

    private void bindNavigationLongPress(View view) {
        // Read the current ID on each gesture because menu rows are recycled.
        view.setOnLongClickListener(v -> onNavigationItemLongClick(v.getId()));
        updateHistoryNavigationIndent(view);
    }

    private void updateHistoryNavigationIndent(View view) {
        if (mNavView == null || mNavView.getMenu().findItem(view.getId()) == null) return;
        int padding = mNavView.getItemHorizontalPadding();
        int indent = isHistoryNavigationGrouped() && isHistoryNavigationItem(view.getId())
                ? Math.round(24 * getResources().getDisplayMetrics().density) : 0;
        view.setPaddingRelative(padding + indent, view.getPaddingTop(),
                padding, view.getPaddingBottom());
    }

    private boolean onNavigationItemLongClick(@IdRes int itemId) {
        switch (itemId) {
            case R.id.nav_subscription:
                startScene(new Announcer(SubscriptionsScene.class));
                break;
            case R.id.nav_history_group:
                startScene(new Announcer(HistoryScene.class));
                break;
            case R.id.nav_whats_hot:
                Bundle args = new Bundle();
                args.putString(GalleryListScene.KEY_ACTION, GalleryListScene.ACTION_WHATS_HOT);
                args.putBoolean(GalleryListScene.KEY_POPULAR_UPDATES_ONLY,
                        !Settings.getPopularUpdatesOnly());
                startSceneFirstly(new Announcer(GalleryListScene.class).setArgs(args));
                break;
            case R.id.nav_top_lists:
                Bundle nav_top_lists = new Bundle();
                nav_top_lists.putString(EhTopListScene.KEY_ACTION, EhTopListScene.ACTION_TOP_LIST);
                startSceneFirstly(new Announcer(EhTopListScene.class)
                        .setArgs(nav_top_lists));
                break;
            case R.id.nav_bookmark_subscription:
            case R.id.nav_global_subscription:
                openBookmarkSubscription(itemId, true);
                break;
            case R.id.nav_update_subscription:
                showSubscriptionUpdateSettings();
                return true;
            default:
                return false;
        }
        if (mDrawerLayout != null) {
            mDrawerLayout.closeDrawers();
        }
        return true;
    }

    private void showSubscriptionUpdateSettings() {
        if (mSubscriptionUpdateSettingsDialog != null) {
            return;
        }
        AlertDialog dialog = SubscriptionUpdatePreferences.showDialog(this, () -> {
            if (mSubscriptionUpdateManager != null) mSubscriptionUpdateManager.onSearchStatesChanged();
            renderSubscriptionUpdateState();
            scheduleSubscriptionUpdateCheck();
        }, () -> {
            startScene(new Announcer(QuickSearchScene.class));
            if (mDrawerLayout != null) {
                mDrawerLayout.closeDrawers();
            }
        }, () -> {
            Intent intent = new Intent(this, SettingsActivity.class)
                    .putExtra(SettingsActivity.EXTRA_SUBSCRIPTIONS, true);
            startActivityForResult(intent, REQUEST_CODE_SETTINGS);
            if (mDrawerLayout != null) {
                mDrawerLayout.closeDrawers();
            }
        });
        mSubscriptionUpdateSettingsDialog = dialog;
        dialog.setOnDismissListener(ignored -> mSubscriptionUpdateSettingsDialog = null);
    }

    private void openBookmarkSubscription(@IdRes int itemId, boolean longClick) {
        Bundle args = new Bundle();
        args.putString(GalleryListScene.KEY_ACTION, itemId == R.id.nav_global_subscription
                ? GalleryListScene.ACTION_GLOBAL_SUBSCRIPTION
                : GalleryListScene.ACTION_BOOKMARK_SUBSCRIPTION);
        int reusePolicy;
        if (Settings.getUpdateBookmarkSubscriptionsOnOpen()) {
            reusePolicy = longClick ? GalleryListScene.SUBSCRIPTION_REUSE_AVAILABLE
                    : GalleryListScene.SUBSCRIPTION_REUSE_RECENT;
        } else {
            reusePolicy = longClick ? GalleryListScene.SUBSCRIPTION_FORCE_REFRESH
                    : GalleryListScene.SUBSCRIPTION_REUSE_AVAILABLE;
        }
        args.putInt(GalleryListScene.KEY_SUBSCRIPTION_REUSE_POLICY, reusePolicy);
        startScene(new Announcer(SubscriptionListScene.class).setArgs(args));
    }

    private boolean isHistoryNavigationGrouped() {
        return Settings.isHistorySidebarGrouped();
    }

    /** Rows inside the "History" drop-down, indented under it. */
    private static boolean isHistoryNavigationItem(@IdRes int itemId) {
        return itemId == R.id.nav_history || itemId == R.id.nav_reading_history_in_history
                || itemId == R.id.nav_update_history_in_history
                || itemId == R.id.nav_watch_later_in_history;
    }

    /** The sidebar setting of a button that can sit in the drop-down, or -1 for other rows. */
    private static int getSidebarButton(@IdRes int itemId) {
        if (itemId == R.id.nav_reading_history) return Settings.getReadingHistorySidebar();
        if (itemId == R.id.nav_update_history) return Settings.getUpdateHistorySidebar();
        if (itemId == R.id.nav_watch_later) return Settings.getWatchLaterSidebar();
        return -1;
    }

    /** The drop-down copy of a button's row. */
    @IdRes
    private static int getInHistoryItem(@IdRes int itemId) {
        if (itemId == R.id.nav_reading_history) return R.id.nav_reading_history_in_history;
        if (itemId == R.id.nav_update_history) return R.id.nav_update_history_in_history;
        if (itemId == R.id.nav_watch_later) return R.id.nav_watch_later_in_history;
        return itemId;
    }

    /** The destination a row opens: drop-down copies open the same pages as their buttons. */
    @IdRes
    private static int getNavigationDestination(@IdRes int itemId) {
        if (itemId == R.id.nav_reading_history_in_history) return R.id.nav_reading_history;
        if (itemId == R.id.nav_update_history_in_history) return R.id.nav_update_history;
        if (itemId == R.id.nav_watch_later_in_history) return R.id.nav_watch_later;
        return itemId;
    }

    private void updateHistoryNavigationItems() {
        if (mNavView == null) return;
        Menu menu = mNavView.getMenu();
        int reading = Settings.getReadingHistorySidebar();
        int updates = Settings.getUpdateHistorySidebar();
        int watchLater = Settings.getWatchLaterSidebar();
        boolean grouped = isHistoryNavigationGrouped();
        boolean expanded = mHistorySidebarExpanded;
        boolean showChildren = !grouped || expanded;
        MenuItem group = menu.findItem(R.id.nav_history_group);
        group.setContentDescription(grouped ? getString(expanded
                ? R.string.history_sidebar_collapse : R.string.history_sidebar_expand) : null);
        group.setVisible(grouped);
        MenuItem history = menu.findItem(R.id.nav_history);
        history.setTitle(grouped ? R.string.browsing_history : R.string.history);
        history.setVisible(showChildren);
        menu.findItem(R.id.nav_reading_history_in_history)
                .setVisible(expanded && reading == Settings.SIDEBAR_BUTTON_IN_HISTORY);
        menu.findItem(R.id.nav_update_history_in_history)
                .setVisible(expanded && updates == Settings.SIDEBAR_BUTTON_IN_HISTORY);
        menu.findItem(R.id.nav_watch_later_in_history)
                .setVisible(expanded && watchLater == Settings.SIDEBAR_BUTTON_IN_HISTORY);
        menu.findItem(R.id.nav_reading_history)
                .setVisible(reading == Settings.SIDEBAR_BUTTON_STANDALONE);
        menu.findItem(R.id.nav_update_history)
                .setVisible(updates == Settings.SIDEBAR_BUTTON_STANDALONE);
        menu.findItem(R.id.nav_watch_later)
                .setVisible(watchLater == Settings.SIDEBAR_BUTTON_STANDALONE);

        int checkedId = mNavCheckedItem;
        boolean inHistory = getSidebarButton(checkedId) == Settings.SIDEBAR_BUTTON_IN_HISTORY;
        if (inHistory) checkedId = getInHistoryItem(checkedId);
        if (grouped && !expanded && (inHistory || checkedId == R.id.nav_history)) {
            checkedId = R.id.nav_history_group;
        }
        MenuItem checked = menu.findItem(checkedId);
        mNavView.setCheckedItem(checked != null && checked.isVisible() ? checkedId : R.id.nav_stub);
    }

    @Override
    protected void onStart() {
        super.onStart();
        mSubscriptionUpdatesStarted = true;
        renderSubscriptionUpdateState();
        scheduleSubscriptionUpdateCheck();
        if (!Settings.getCloseAutoUpdate()){
            AppUpdater.update(this,false);
        }
    }

    private void initUserImage() {
        File headerBackgroundFile = Settings.getUserImageFile(Settings.USER_BACKGROUND_IMAGE);
        initBackgroundImageData(headerBackgroundFile);
    }

    private void initBackgroundImageData(File file) {
        if (file != null) {
            String name = file.getName();
            String[] ns = name.split("\\.");
            if (ns[1].equals("gif") || ns[1].equals("GIF")) {
                gifHandler = new GifHandler(file.getAbsolutePath());
                int width = gifHandler.getWidth();
                int height = gifHandler.getHeight();
                backgroundBit = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                int nextFrame = gifHandler.updateFrame(backgroundBit);
                handlerB.sendEmptyMessageDelayed(1, nextFrame);
            } else {
                backgroundBit = BitmapFactory.decodeFile(file.getPath());
                assert mHeaderBackground != null;
                mHeaderBackground.setImageBitmap(backgroundBit);
            }
        }
    }

    @Override
    public void backgroundSourceChange(File file) {
        initBackgroundImageData(file);
    }

    private String getThemeText() {
        int resId;
        switch (Settings.getTheme()) {
            default:
            case Settings.THEME_LIGHT:
                resId = R.string.theme_light;
                break;
            case Settings.THEME_DARK:
                resId = R.string.theme_dark;
                break;
            case Settings.THEME_BLACK:
                resId = R.string.theme_black;
                break;
        }
        return getString(resId);
    }

    private int getNextTheme() {
        switch (Settings.getTheme()) {
            default:
            case Settings.THEME_LIGHT:
                return Settings.THEME_DARK;
            case Settings.THEME_DARK:
                return Settings.THEME_BLACK;
            case Settings.THEME_BLACK:
                return Settings.THEME_LIGHT;
        }
    }

    private void checkDownloadLocation() {
        UniFile uniFile = Settings.getDownloadLocation();
        // null == uniFile for first start
        if (null == uniFile || uniFile.ensureDir()) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.waring)
                .setMessage(R.string.invalid_download_location)
                .setPositiveButton(R.string.get_it, null)
                .show();
    }

    private void checkCellularNetwork() {
        if (Network.getActiveNetworkType(this) == ConnectivityManager.TYPE_MOBILE) {
            showTip(R.string.cellular_network_warning, BaseScene.LENGTH_SHORT);
        }
    }

    private void onInit() {
        // Check permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                requestAllFilesAccessPermissionSafely();
            }
        } else {
            PermissionRequester.request(this, Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    getString(R.string.write_rationale), PERMISSION_REQUEST_WRITE_EXTERNAL_STORAGE);
        }
        EhCookieStore store = EhApplication.getEhCookieStore(getApplicationContext());
        List<Cookie> eCookies = store.getCookies(HttpUrl.get(EhUrl.HOST_E));
        List<Cookie> exCookies = store.getCookies(HttpUrl.get(EhUrl.HOST_EX));
        List<Cookie> cookies = new LinkedList<>(eCookies);
        cookies.addAll(exCookies);

        String ipbMemberId = null;
        String ipbPassHash = null;
        String igneous = null;

        for (int i = 0, n = cookies.size(); i < n; i++) {
            Cookie cookie = cookies.get(i);
            switch (cookie.name()) {
                case EhCookieStore.KEY_IPD_MEMBER_ID:
                    ipbMemberId = cookie.value();
                    break;
                case EhCookieStore.KEY_IPD_PASS_HASH:
                    ipbPassHash = cookie.value();
                    break;
                case EhCookieStore.KEY_IGNEOUS:
                    igneous = cookie.value();
                    break;
            }
        }
//        if (ipbMemberId != null || ipbPassHash != null || igneous != null) {
//            Settings.setLoginState(true);
//        } else {
//            Settings.setLoginState(false);
//        }
        Settings.setLoginState(ipbMemberId != null || ipbPassHash != null || igneous != null);
    }

    /**
     * Some ROMs reject the app-specific all-files-access page with SecurityException.
     * Try app-specific page first, then fallback to global management page.
     */
    private void requestAllFilesAccessPermissionSafely() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R){
            Intent appSpecificIntent = new Intent(ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
            appSpecificIntent.setData(Uri.parse("package:" + getPackageName()));
            if (startActivityQuietly(appSpecificIntent)) {
                return;
            }

            Intent globalIntent = new Intent(ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
            startActivityQuietly(globalIntent);
        }
    }

    private boolean startActivityQuietly(@NonNull Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException ignored) {
            return false;
        }
    }

    private void onRestore(Bundle savedInstanceState) {
        mNavCheckedItem = savedInstanceState.getInt(KEY_NAV_CHECKED_ITEM);
    }

    @Override
    public void onSaveInstanceState(Bundle outState, @NonNull PersistableBundle outPersistentState) {
//        super.onSaveInstanceState(outState, outPersistentState);
        outState.putInt(KEY_NAV_CHECKED_ITEM, mNavCheckedItem);
    }

    @Override
    protected void onDestroy() {
        dismissPopularGuide();
        if (mSubscriptionUpdateSettingsDialog != null) {
            mSubscriptionUpdateSettingsDialog.dismiss();
            mSubscriptionUpdateSettingsDialog = null;
        }
        if (mGalleryVersionUpdatePrompt != null) {
            mGalleryVersionUpdatePrompt.dismiss();
            mGalleryVersionUpdatePrompt = null;
        }

        mSubscriptionUpdateHandler.removeCallbacks(mSubscriptionUpdateRunnable);
        mSubscriptionUpdateHandler.removeCallbacks(
                mSubscriptionCountdownRunnable);
        mSubscriptionUpdateHandler.removeCallbacks(mYesterdayTopListBadgeRunnable);

        mDrawerLayout = null;
        mNavView = null;
        mRightDrawer = null;
        mAvatar = null;
        mDisplayName = null;
        mEhSubscriptionBadge = null;
        mBookmarkSubscriptionBadge = null;
        mGlobalSubscriptionBadge = null;
        mSubscriptionUpdateCountdown = null;
        mYesterdayTopListBadge = null;
        mSubscriptionUpdateManager = null;
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();

        mYesterdayTopListBadgeRunning = true;
        registerReceiver(mYesterdayTopListClockReceiver, new IntentFilter(Intent.ACTION_TIME_CHANGED));
        renderYesterdayTopListBadge();

        if (mSubscriptionUpdateManager != null) {
            mSubscriptionUpdateManager.setListener(mSubscriptionUpdateListener);
        }

        setNavCheckedItem(mNavCheckedItem);
        renderSubscriptionUpdateState();
        scheduleSubscriptionUpdateCheck();
        if (mDrawerLayout != null && mDrawerLayout.isDrawerOpen(Gravity.LEFT)) {
            showPopularGuide();
        }

        checkClipboardUrl();
        showGalleryVersionUpdatePromptIfNeeded();
    }

    private void showGalleryVersionUpdatePromptIfNeeded() {
        if (!Settings.isGalleryVersionUpdatePromptPending()
                || mGalleryVersionUpdatePrompt != null || isFinishing()
                || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1
                && isDestroyed())) {
            return;
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setIcon(R.mipmap.ic_launcher)
                .setTitle(R.string.settings_update_downloaded_gallery_versions)
                .setMessage(R.string.gallery_version_database_upgrade_prompt)
                .setNegativeButton(R.string.cancel, (ignored, which) ->
                        Settings.setGalleryVersionUpdatePromptPending(false))
                .setPositiveButton(R.string.gallery_version_update_in_background,
                        (ignored, which) -> {
                            Settings.setGalleryVersionUpdatePromptPending(false);
                            GalleryVersionMaintenance.startBackgroundUpdate(this);
                        })
                .setCancelable(false)
                .create();
        mGalleryVersionUpdatePrompt = dialog;
        dialog.setOnDismissListener(ignored -> {
            if (mGalleryVersionUpdatePrompt == dialog) {
                mGalleryVersionUpdatePrompt = null;
            }
        });
        dialog.show();
    }

    @Override
    protected void onPause() {
        dismissPopularGuide();
        mYesterdayTopListBadgeRunning = false;
        unregisterReceiver(mYesterdayTopListClockReceiver);
        mSubscriptionUpdateHandler.removeCallbacks(mYesterdayTopListBadgeRunnable);
        if (mSubscriptionUpdateManager != null) {
            mSubscriptionUpdateManager.setListener(null);
        }
        super.onPause();
    }

    @Override
    protected void onStop() {
        mSubscriptionUpdatesStarted = false;
        mSubscriptionUpdateHandler.removeCallbacks(mSubscriptionUpdateRunnable);
        stopSubscriptionUpdateCountdown();
        super.onStop();
    }

    @Override
    protected void onTransactScene() {
        super.onTransactScene();

        checkClipboardUrl();
    }

    private void checkClipboardUrl() {
        SimpleHandler.getInstance().postDelayed(() -> {
            if (!isSolid()) {
                checkClipboardUrlInternal();
            }
        }, 300);
    }

    private boolean isSolid() {
        Class<?> topClass = getTopSceneClass();
        return topClass == null || SolidScene.class.isAssignableFrom(topClass);
    }

    private String getTextFromClipboard() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        try {
            if (clipboard != null) {
                ClipData clip = clipboard.getPrimaryClip();
                if (clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).getText() != null) {
                    return clip.getItemAt(0).getText().toString();
                }
            }
        } catch (RuntimeException ignore) {
        }
        return null;
    }



    private void checkClipboardUrlInternal() {
        String text = getTextFromClipboard();
        int hashCode = text != null ? text.hashCode() : 0;

        if (text != null && hashCode != 0 && Settings.getClipboardTextHashCode() != hashCode) {
            Announcer announcer = createAnnouncerFromClipboardUrl(text);
            if (announcer != null && mDrawerLayout != null) {
                Snackbar snackbar = Snackbar.make(mDrawerLayout, R.string.clipboard_gallery_url_snack_message, Snackbar.LENGTH_INDEFINITE);
                snackbar.setAction(R.string.clipboard_gallery_url_snack_action, v -> startScene(announcer));
                snackbar.show();
            }
        }

        Settings.putClipboardTextHashCode(hashCode);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions, @NonNull int[] grantResults) {
        if (requestCode == PERMISSION_REQUEST_WRITE_EXTERNAL_STORAGE) {
            if (grantResults.length == 1 && grantResults[0] != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, R.string.you_rejected_me, Toast.LENGTH_SHORT).show();
            }
        } else {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        }
    }

    @SuppressLint("RtlHardcoded")
    @Override
    public void onSceneViewCreated(SceneFragment scene, Bundle savedInstanceState) {
        super.onSceneViewCreated(scene, savedInstanceState);

        if (scene instanceof BaseScene && mRightDrawer != null && mDrawerLayout != null) {
            BaseScene baseScene = (BaseScene) scene;
            EhDrawerView rightDrawer = (EhDrawerView) mRightDrawer;
            if (rightDrawer.isFullWidth() || mDrawerLayout.hasRightDrawerPushPanel()) {
                mDrawerLayout.closeRightDrawerImmediately();
            }
            rightDrawer.setFullWidth(baseScene.isDrawerFullWidth());
            rightDrawer.setFixedWidth(baseScene.getDrawerFixedWidth());
            mRightDrawer.removeAllViews();
            View drawerView = baseScene.createDrawerView(
                    baseScene.getLayoutInflater2(), mRightDrawer, savedInstanceState);
            if (drawerView != null) {
                mRightDrawer.addView(drawerView);
                mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, Gravity.RIGHT);
            } else {
                mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, Gravity.RIGHT);
            }
        }
    }

    @Override
    public void onSceneViewDestroyed(SceneFragment scene) {
        super.onSceneViewDestroyed(scene);

        if (scene instanceof BaseScene) {
            BaseScene baseScene = (BaseScene) scene;
            baseScene.destroyDrawerView();
        }
    }

    public void updateProfile() {
        if (null != mAvatar) {
            String avatarUrl = Settings.getAvatar();
            if (TextUtils.isEmpty(avatarUrl)) {
                File userAvatarFile = Settings.getUserImageFile(Settings.USER_AVATAR_IMAGE);
                if (userAvatarFile != null) {
                    Bitmap bitmap = BitmapFactory.decodeFile(userAvatarFile.getPath());
                    Drawable drawable = new BitmapDrawable(mAvatar.getResources(), bitmap);
                    mAvatar.load(drawable);
                } else {
                    mAvatar.load(R.drawable.default_avatar);
                }
            } else {
                mAvatar.load(avatarUrl, avatarUrl);
            }
        }

        if (null != mDisplayName) {
            String displayName = Settings.getDisplayName();
            if (TextUtils.isEmpty(displayName)) {
                displayName = getString(R.string.default_display_name);
            }
            Toast.makeText(this, displayName, Toast.LENGTH_LONG).show();
            mDisplayName.setText(displayName);
        }

    }

    public void addAboveSnackView(View view) {
        if (mDrawerLayout != null) {
            mDrawerLayout.addAboveSnackView(view);
        }
    }

    public void removeAboveSnackView(View view) {
        if (mDrawerLayout != null) {
            mDrawerLayout.removeAboveSnackView(view);
        }
    }

    /**
     * 更换壁纸
     */
    public void onBackgroundChange() {
        if (userImageChange != null) {
            userImageChange = null;
        }
        userImageChange = new UserImageChange(MainActivity.this,
                UserImageChange.CHANGE_BACKGROUND,
                getLayoutInflater(),
                LayoutInflater.from(MainActivity.this),
                this
        );
        userImageChange.showImageChangeDialog();
    }

    /**
     * 更换头像
     */
    public void onAvatarChange() {
        if (userImageChange != null) {
            userImageChange = null;
        }
        userImageChange = new UserImageChange(MainActivity.this,
                UserImageChange.CHANGE_AVATAR,
                getLayoutInflater(),
                LayoutInflater.from(MainActivity.this),
                this
        );

        userImageChange.showImageChangeDialog();
    }

    public void setDrawerLockMode(int lockMode, int edgeGravity) {
        if (mDrawerLayout != null) {
            mDrawerLayout.setDrawerLockMode(lockMode, edgeGravity);
        }
    }

    public void openDrawer(int drawerGravity) {
        if (mDrawerLayout != null) {
            mDrawerLayout.openDrawer(drawerGravity);
        }
    }

    public void closeDrawer(int drawerGravity) {
        if (mDrawerLayout != null) {
            mDrawerLayout.closeDrawer(drawerGravity);
        }
    }

    public void toggleDrawer(int drawerGravity) {
        if (mDrawerLayout != null) {
            if (mDrawerLayout.isDrawerOpen(drawerGravity)) {
                mDrawerLayout.closeDrawer(drawerGravity);
            } else {
                mDrawerLayout.openDrawer(drawerGravity);
            }
        }
    }

    public void setDrawerGestureBlocker(DrawerLayout.GestureBlocker gestureBlocker) {
        if (mDrawerLayout != null) {
            mDrawerLayout.setGestureBlocker(gestureBlocker);
        }
    }

    public boolean isDrawersVisible() {
        if (mDrawerLayout != null) {
            return mDrawerLayout.isDrawersVisible();
        } else {
            return false;
        }
    }

    public void setNavCheckedItem(@IdRes int resId) {
        mNavCheckedItem = resId;
        updateHistoryNavigationItems();
    }

    private void initSubscriptionUpdateBadges() {
        if (mNavView == null) {
            return;
        }
        mEhSubscriptionBadge = initNavigationBadge(
                R.id.nav_subscription);
        mBookmarkSubscriptionBadge = initNavigationBadge(
                R.id.nav_bookmark_subscription);
        mGlobalSubscriptionBadge = initNavigationBadge(
                R.id.nav_global_subscription);
        mSubscriptionUpdateCountdown = initSubscriptionUpdateCountdown();
    }

    @Nullable
    private TextView initNavigationBadge(@IdRes int itemId) {
        if (mNavView == null) {
            return null;
        }
        MenuItem item = mNavView.getMenu().findItem(itemId);
        if (item == null) {
            return null;
        }
        item.setActionView(R.layout.nav_subscription_badge);
        View actionView = item.getActionView();
        return actionView == null ? null
                : actionView.findViewById(R.id.subscription_update_badge);
    }

    @Nullable
    private TextView initSubscriptionUpdateCountdown() {
        if (mNavView == null) {
            return null;
        }
        MenuItem item = mNavView.getMenu().findItem(
                R.id.nav_update_subscription);
        if (item == null) {
            return null;
        }
        item.setActionView(R.layout.nav_subscription_countdown);
        View actionView = item.getActionView();
        return actionView == null ? null
                : actionView.findViewById(
                        R.id.subscription_update_countdown);
    }

    private void renderSubscriptionUpdateState() {
        if (mNavView != null) {
            mEhSubscriptionBadge = updateSubscriptionNavigationItem(
                    R.id.nav_subscription, Settings.getShowEhSubscription(),
                    R.layout.nav_subscription_badge, R.id.subscription_update_badge);
            mBookmarkSubscriptionBadge = updateSubscriptionNavigationItem(
                    R.id.nav_bookmark_subscription, Settings.getShowBookmarkSubscription(),
                    R.layout.nav_subscription_badge, R.id.subscription_update_badge);
            mGlobalSubscriptionBadge = updateSubscriptionNavigationItem(
                    R.id.nav_global_subscription, Settings.getShowGlobalSubscription(),
                    R.layout.nav_subscription_badge, R.id.subscription_update_badge);
            mSubscriptionUpdateCountdown = updateSubscriptionNavigationItem(
                    R.id.nav_update_subscription, Settings.getShowUpdateSubscription(),
                    R.layout.nav_subscription_countdown, R.id.subscription_update_countdown);
            if (mSubscriptionUpdateCountdown == null) {
                mSubscriptionUpdateHandler.removeCallbacks(mSubscriptionCountdownRunnable);
            }
        }
        SubscriptionUpdateManager manager = mSubscriptionUpdateManager;
        if (manager == null) {
            return;
        }
        SubscriptionUpdateManager.Snapshot snapshot = manager.getCachedSnapshot();
        setSubscriptionUpdateBadge(mEhSubscriptionBadge,
                snapshot.ehCount, snapshot.ehEnabled);
        setSubscriptionUpdateBadge(mBookmarkSubscriptionBadge,
                snapshot.bookmarkCount, snapshot.bookmarkEnabled);
        setSubscriptionUpdateBadge(mGlobalSubscriptionBadge,
                snapshot.globalCount,
                snapshot.ehEnabled && snapshot.bookmarkEnabled);
        if (mNavView != null) {
            MenuItem updateItem = mNavView.getMenu().findItem(
                    R.id.nav_update_subscription);
            if (updateItem != null) {
                updateItem.setEnabled(!manager.isChecking());
            }
        }
        renderSubscriptionUpdateCountdown();
    }

    @Nullable
    private TextView updateSubscriptionNavigationItem(@IdRes int itemId, boolean visible,
                                                       int layoutRes, @IdRes int textId) {
        MenuItem item = mNavView.getMenu().findItem(itemId);
        if (item == null) return null;
        View actionView = item.getActionView();
        if (!visible) {
            // NavigationView can reuse a hidden row without clearing its old action area.
            // Remove the view before hiding the item so it cannot follow the row to Hot.
            if (actionView != null) {
                TextView text = actionView.findViewById(textId);
                if (text != null) text.setText(null);
                actionView.setVisibility(View.GONE);
                if (actionView.getParent() instanceof ViewGroup parent) {
                    parent.removeView(actionView);
                }
                item.setActionView(null);
            }
            item.setVisible(false);
            return null;
        }
        if (actionView == null) {
            item.setActionView(layoutRes);
            actionView = item.getActionView();
        }
        item.setVisible(true);
        return actionView == null ? null : actionView.findViewById(textId);
    }

    private void renderYesterdayTopListBadge() {
        mSubscriptionUpdateHandler.removeCallbacks(mYesterdayTopListBadgeRunnable);
        if (mYesterdayTopListBadge == null) return;
        long now = mYesterdayTopListClock.millis();
        boolean unread = YesterdayTopListReadState.isUnread(now);
        mYesterdayTopListBadge.setText(unread ? getString(R.string.top_list_new_badge) : null);
        mYesterdayTopListBadge.setVisibility(unread ? View.VISIBLE : View.GONE);
        if (mYesterdayTopListBadgeRunning && Settings.getShowYesterdayTopListNewBadge()) {
            mSubscriptionUpdateHandler.postDelayed(mYesterdayTopListBadgeRunnable,
                    YesterdayTopListReadState.nextPeriodStartAt(now) - now);
        }
    }

    public void onYesterdayTopListRead(long loadedPeriod) {
        if (YesterdayTopListReadState.markRead(loadedPeriod, mYesterdayTopListClock.millis())) {
            renderYesterdayTopListBadge();
        }
    }

    private void startSubscriptionUpdateCountdown() {
        mSubscriptionCountdownRunning = true;
        renderSubscriptionUpdateCountdown();
    }

    private void stopSubscriptionUpdateCountdown() {
        mSubscriptionCountdownRunning = false;
        mSubscriptionUpdateHandler.removeCallbacks(
                mSubscriptionCountdownRunnable);
    }

    private void renderSubscriptionUpdateCountdown() {
        mSubscriptionUpdateHandler.removeCallbacks(
                mSubscriptionCountdownRunnable);
        TextView countdown = mSubscriptionUpdateCountdown;
        SubscriptionUpdateManager manager = mSubscriptionUpdateManager;
        boolean hasEnabledSource = Settings.getAutoSubscriptionUpdatesEh()
                || Settings.getAutoSubscriptionUpdatesBookmark();
        if (countdown == null || manager == null
                || !Settings.getShowUpdateSubscription()
                || !Settings.getAutoSubscriptionUpdates()
                || !hasEnabledSource) {
            if (countdown != null) {
                countdown.setText(null);
                countdown.setVisibility(View.GONE);
            }
            return;
        }

        long remainingMillis = manager.isChecking() ? 0L
                : Math.max(0L, manager.getNextAutomaticCheckTime()
                        - System.currentTimeMillis());
        long remainingSeconds = (remainingMillis + 999L) / 1000L;
        long minutes = remainingSeconds / 60L;
        long seconds = remainingSeconds % 60L;
        countdown.setText(getString(
                R.string.subscription_update_countdown_format,
                minutes, seconds));
        countdown.setVisibility(View.VISIBLE);

        if (mSubscriptionUpdatesStarted && mSubscriptionCountdownRunning
                && !manager.isChecking() && remainingMillis > 0L) {
            long delay = remainingMillis % 1000L;
            mSubscriptionUpdateHandler.postDelayed(
                    mSubscriptionCountdownRunnable,
                    delay == 0L ? 1000L : delay);
        }
    }

    private static void setSubscriptionUpdateBadge(@Nullable TextView badge,
                                                    int count,
                                                    boolean enabled) {
        if (badge == null) {
            return;
        }
        if (enabled && count > 0) {
            badge.setText(String.valueOf(count));
            badge.setVisibility(View.VISIBLE);
        } else {
            badge.setText(null);
            badge.setVisibility(View.GONE);
        }
    }

    private void scheduleSubscriptionUpdateCheck() {
        mSubscriptionUpdateHandler.removeCallbacks(mSubscriptionUpdateRunnable);
        SubscriptionUpdateManager manager = mSubscriptionUpdateManager;
        if (!mSubscriptionUpdatesStarted || manager == null
                || !Settings.getAutoSubscriptionUpdates()) {
            return;
        }
        if (manager.isChecking()) {
            scheduleSubscriptionUpdateCheckAfterInterval();
            return;
        }
        long nextCheckTime = manager.getNextAutomaticCheckTime();
        long delay = nextCheckTime <= 0L ? 0L
                : Math.max(0L, nextCheckTime - System.currentTimeMillis());
        mSubscriptionUpdateHandler.postDelayed(
                mSubscriptionUpdateRunnable, delay);
    }

    private void scheduleSubscriptionUpdateCheckAfterInterval() {
        mSubscriptionUpdateHandler.removeCallbacks(mSubscriptionUpdateRunnable);
        if (mSubscriptionUpdatesStarted
                && Settings.getAutoSubscriptionUpdates()) {
            mSubscriptionUpdateHandler.postDelayed(
                    mSubscriptionUpdateRunnable,
                    Settings.getAutoSubscriptionUpdateIntervalMillis());
        }
    }

    private void showSubscriptionUpdateResult(
            @NonNull SubscriptionUpdateManager.CheckResult result) {
        CharSequence message = formatSubscriptionUpdateCounts(result.snapshot);
        if (!result.manual) {
            if (result.hasNewGalleries() && !TextUtils.isEmpty(message)) {
                showTip(message, BaseScene.LENGTH_LONG);
            }
            return;
        }
        if (!TextUtils.isEmpty(message)) {
            showTip(message, BaseScene.LENGTH_LONG);
        } else if (result.failed) {
            showTip(R.string.subscription_updates_failed,
                    BaseScene.LENGTH_SHORT);
        } else {
            showTip(R.string.subscription_updates_none,
                    BaseScene.LENGTH_SHORT);
        }
    }

    @NonNull
    private CharSequence formatSubscriptionUpdateCounts(
            @NonNull SubscriptionUpdateManager.Snapshot snapshot) {
        SpannableStringBuilder builder = new SpannableStringBuilder();
        boolean hasEhUpdates = snapshot.ehEnabled && snapshot.ehCount > 0;
        boolean hasBookmarkUpdates = snapshot.bookmarkEnabled
                && snapshot.bookmarkCount > 0;
        if (hasEhUpdates) {
            builder.append(getString(R.string.subscription_updates_eh_message,
                    snapshot.ehCount));
            if (hasBookmarkUpdates && snapshot.globalCount > 0) {
                builder.append('\t').append(getString(
                        R.string.subscription_updates_global_message,
                        snapshot.globalCount));
            }
        }
        if (hasBookmarkUpdates) {
            appendSubscriptionUpdateLine(builder, getString(
                    R.string.subscription_updates_bookmark_message,
                    snapshot.bookmarkCount));
        }
        if (hasEhUpdates && hasBookmarkUpdates) {
            float density = getResources().getDisplayMetrics().density;
            float screenWidthDp = getResources().getDisplayMetrics().widthPixels
                    / density;
            float contentWidthDp = Math.min(screenWidthDp - 48f, 600f);
            setTabStop(builder, 128, density);
            setTabStop(builder, Math.round(Math.max(176f,
                    contentWidthDp - 120f)), density);
            setTabStop(builder, Math.round(contentWidthDp - 24f), density);
        }
        return builder;
    }

    private static void setTabStop(@NonNull SpannableStringBuilder builder,
                                   int positionDp, float density) {
        builder.setSpan(new TabStopSpan.Standard(Math.round(positionDp * density)),
                0, builder.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
    }

    private static void appendSubscriptionUpdateLine(
            @NonNull SpannableStringBuilder builder, @NonNull String line) {
        if (builder.length() > 0) {
            builder.append('\n');
        }
        builder.append(line);
    }

    public void showTip(@StringRes int id, int length) {
        showTip(getString(id), length);
    }

    /**
     * If activity is running, show snack bar, otherwise show toast
     */
    public void showTip(CharSequence message, int length) {
        if (null != mDrawerLayout) {
            Snackbar.make(mDrawerLayout, message,
                    length == BaseScene.LENGTH_LONG ? 5000 : 3000).show();
        } else {
            Toast.makeText(this, message,
                    length == BaseScene.LENGTH_LONG ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressLint("RtlHardcoded")
    @Override
    public void onBackPressed() {
        if (mPopularGuide != null && mPopularGuide.isShowing()) {
            return;
        }
        if (mDrawerLayout != null && (mDrawerLayout.isDrawerOpen(Gravity.LEFT) ||
                mDrawerLayout.isDrawerOpen(Gravity.RIGHT))) {
            mDrawerLayout.closeDrawers();
        } else {
            super.onBackPressed();
        }
    }

    @SuppressLint({"NonConstantResourceId", "RtlHardcoded"})
    @Override
    public boolean onNavigationItemSelected(MenuItem item) {
        int id = getNavigationDestination(item.getItemId());

        if (id == R.id.nav_history_group) {
            if (isHistoryNavigationGrouped()) {
                mHistorySidebarExpanded = !mHistorySidebarExpanded;
                // NavigationView suspends adapter updates during its row-click callback.
                // Refresh after it resumes, while preserving the current scene selection.
                if (mNavView != null) mNavView.post(this::updateHistoryNavigationItems);
            }
            // This is a disclosure control: keep the drawer open and the scene selected.
            return false;
        }

        // Selecting the current gallery-list destination again is an explicit refresh. Running
        // its normal navigation branch below delivers fresh arguments to GalleryListScene, which
        // resets that destination's query and calls GalleryListHelper.refresh().
        if (item.isChecked() && !isRefreshableGalleryListNavigationItem(id)) {
            return false;
        }

        switch (id) {
            case R.id.nav_homepage:
                Bundle nav_homepage = new Bundle();
                nav_homepage.putString(GalleryListScene.KEY_ACTION, GalleryListScene.ACTION_HOMEPAGE);
                startSceneFirstly(new Announcer(GalleryListScene.class)
                        .setArgs(nav_homepage));
                break;
            case R.id.nav_subscription:
                Bundle nav_subscription = new Bundle();
                nav_subscription.putString(GalleryListScene.KEY_ACTION, GalleryListScene.ACTION_SUBSCRIPTION);
                // Subscription lists are usually glanced at, so keep the page they were opened from.
                startScene(new Announcer(SubscriptionListScene.class)
                        .setArgs(nav_subscription));
                break;
            case R.id.nav_bookmark_subscription:
            case R.id.nav_global_subscription:
                openBookmarkSubscription(item.getItemId(), false);
                break;
            case R.id.nav_update_subscription:
                if (!Settings.getAutoSubscriptionUpdatesEh()
                        && !Settings.getAutoSubscriptionUpdatesBookmark()) {
                    showTip(R.string.subscription_updates_no_sources,
                            BaseScene.LENGTH_SHORT);
                } else if (mSubscriptionUpdateManager == null
                        || !mSubscriptionUpdateManager.checkForUpdates(true)) {
                    showTip(R.string.subscription_updates_already_checking,
                            BaseScene.LENGTH_SHORT);
                } else {
                    showTip(R.string.subscription_updates_checking,
                            BaseScene.LENGTH_SHORT);
                }
                break;
            case R.id.nav_whats_hot:
                Bundle nav_whats_hot = new Bundle();
                nav_whats_hot.putString(GalleryListScene.KEY_ACTION, GalleryListScene.ACTION_WHATS_HOT);
                startSceneFirstly(new Announcer(GalleryListScene.class)
                        .setArgs(nav_whats_hot));
                break;
            case R.id.nav_top_lists:
                ListUrlBuilder topList = new ListUrlBuilder();
                topList.setMode(ListUrlBuilder.MODE_TOP_LIST);
                topList.setFollow("tl=15");
                startSceneFirstly(GalleryListScene.getStartAnnouncer(topList));
                break;
            case R.id.nav_favourite:
                startScene(new Announcer(FavoritesScene.class));
                break;
            case R.id.nav_watch_later:
                startScene(new Announcer(WatchLaterScene.class));
                break;
            case R.id.nav_history:
                startScene(new Announcer(HistoryScene.class));
                break;
            case R.id.nav_reading_history:
                startScene(new Announcer(ReadingHistoryScene.class));
                break;
            case R.id.nav_update_history:
                startScene(new Announcer(GalleryUpdateHistoryScene.class));
                break;
            case R.id.nav_downloads:
                startScene(new Announcer(DownloadsScene.class));
                break;
            case R.id.nav_settings:
                Intent intent = new Intent(this, SettingsActivity.class);
                startActivityForResult(intent, REQUEST_CODE_SETTINGS);
                break;
            default:
                throw new IllegalStateException("Unexpected value: " + item.getItemId());
        }

        if (id != R.id.nav_stub && mDrawerLayout != null) {
            mDrawerLayout.closeDrawers();
        }

        if (limitsCountView != null) {
            limitsCountView.hide();
        }
        return true;
    }

    private static boolean isRefreshableGalleryListNavigationItem(@IdRes int itemId) {
        return itemId == R.id.nav_homepage
                || itemId == R.id.nav_subscription
                || itemId == R.id.nav_bookmark_subscription
                || itemId == R.id.nav_global_subscription
                || itemId == R.id.nav_whats_hot
                || itemId == R.id.nav_top_lists;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_CODE_SETTINGS) {
            if (RESULT_OK == resultCode) {
                refreshTopScene();
            }
            return;
        }
        if (resultCode == RESULT_OK)
            if ((requestCode == UserImageChange.TAKE_CAMERA || requestCode == UserImageChange.PICK_PHOTO) && userImageChange != null) {
                userImageChange.saveImageForResult(requestCode, resultCode, data, mAvatar);
                return;
            }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Nullable
    @Override
    public View onCreateRightDrawerPushPanel(ViewGroup parent) {
        return getTopScene() instanceof BaseScene scene
                ? scene.onCreateDrawerPushPanel(scene.getLayoutInflater2(), parent) : null;
    }

    @Override
    public boolean onRightDrawerPushCommitted() {
        return getTopScene() instanceof BaseScene scene && scene.onDrawerPushCommitted();
    }

    @Override
    public void onDrawerSlide(View drawerView, float percent) {
        if (drawerView == mRightDrawer && getTopScene() instanceof BaseScene scene) {
            scene.onRightDrawerSlide(percent);
        }
        if (percent > 0f && isSubscriptionDrawer(drawerView)
                && !mSubscriptionCountdownRunning) {
            startSubscriptionUpdateCountdown();
            renderYesterdayTopListBadge();
        }
    }

    /**
     * 返回侧栏图片配额控件。归档对话框在页面没有余额时从这里读取。
     */
    @Nullable
    public LimitsCountView getLimitsCountView() {
        return limitsCountView;
    }

    @Override
    public void onDrawerOpened(View drawerView) {
        if (isSubscriptionDrawer(drawerView)) {
            startSubscriptionUpdateCountdown();
            renderYesterdayTopListBadge();
            showPopularGuide();
        }
        if (limitsCountView != null) {
            limitsCountView.onLoadData(drawerView, true);
        }
        if (drawerView == mRightDrawer && getTopScene() instanceof BaseScene scene) {
            scene.onDrawerOpened();
        }
    }

    @Override
    public void onDrawerClosed(View drawerView) {
        if (drawerView == mRightDrawer && getTopScene() instanceof BaseScene scene) {
            scene.onRightDrawerSlide(0f);
        }
        if (isSubscriptionDrawer(drawerView)) {
            dismissPopularGuide();
            stopSubscriptionUpdateCountdown();
        }
        if (limitsCountView != null) {
            limitsCountView.hide();
        }
        if (mNavView != null && drawerView.findViewById(R.id.nav_view) == mNavView) {
            // Reset while hidden so the next opening starts collapsed without a layout jump.
            if (mHistorySidebarExpanded) {
                mHistorySidebarExpanded = false;
                updateHistoryNavigationItems();
            }
            if (mNavigationReach != null) {
                mNavigationReach.reset();
            }
            RecyclerView menuView = findRecyclerView(mNavView);
            if (menuView != null) {
                menuView.stopScroll();
                menuView.scrollToPosition(0);
            }
        }
    }

    @Override
    public void onDrawerStateChanged(View drawerView, int newState) {

    }

    private void showPopularGuide() {
        NavigationView navigation = mNavView;
        if (mPopularGuide != null || navigation == null || !Settings.getGuideDrawerLongPress()) {
            return;
        }
        int message = Settings.getPopularUpdatesOnly() ? R.string.guide_drawer_popular_reversed
                : R.string.guide_drawer_popular;
        String text = getString(message, getText(R.string.settings_search),
                getText(R.string.settings_popular_updates_only)) + "\n"
                + getText(R.string.guide_drawer_other_long_press);
        mPopularGuide = new ShowcaseGuide(this, navigation, () -> findPopularGuideTarget(navigation),
                R.string.whats_hot, text, () -> {
                    Settings.finishGuideDrawerLongPress();
                    mPopularGuide = null;
                });
    }

    @Nullable
    private static View findPopularGuideTarget(NavigationView navigation) {
        MenuItem item = navigation.getMenu().findItem(R.id.nav_whats_hot);
        View row = navigation.findViewById(R.id.nav_whats_hot);
        if (item == null || !item.isVisible() || row == null) {
            return null;
        }
        View title = row.findViewById(com.google.android.material.R.id.design_menu_item_text);
        return title != null ? title : row;
    }

    private void dismissPopularGuide() {
        if (mPopularGuide != null) {
            mPopularGuide.dismiss();
            mPopularGuide = null;
        }
    }

    private boolean isSubscriptionDrawer(@NonNull View drawerView) {
        return mNavView != null
                && drawerView.findViewById(R.id.nav_view) == mNavView;
    }
}
