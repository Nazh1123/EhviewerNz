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

package com.hippo.ehviewer.ui.scene.gallery.detail;


import com.hippo.ehviewer.util.GalleryTimeFormatter;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.Pair;
import android.content.res.TypedArray;
import android.view.Display;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.Toast;
import android.webkit.MimeTypeMap;

import androidx.annotation.IntDef;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.PopupMenu;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.transition.TransitionInflater;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.hippo.android.resource.AttrResources;
import com.hippo.beerbelly.BeerBelly;
import com.hippo.content.FileProvider;
import com.hippo.drawable.RoundSideRectDrawable;
import com.hippo.drawerlayout.DrawerLayout;
import com.hippo.ehviewer.Analytics;
import com.hippo.ehviewer.AppConfig;
import com.hippo.ehviewer.BuildConfig;
import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.EhDB;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.gallery.LocalGalleryKind;
import com.hippo.ehviewer.gallery.ReadingHistory;
import com.hippo.ehviewer.UrlOpener;
import com.hippo.ehviewer.client.EhCacheKeyFactory;
import com.hippo.ehviewer.client.EhClient;
import com.hippo.ehviewer.client.EhFilter;
import com.hippo.ehviewer.client.EhRequest;
import com.hippo.ehviewer.client.EhTagDatabase;
import com.hippo.ehviewer.client.EhUrl;
import com.hippo.ehviewer.client.EhUtils;
import com.hippo.ehviewer.client.GalleryTagSearchKeywordResolver;
import com.hippo.ehviewer.client.GalleryTitleKeywordExtractor;
import com.hippo.ehviewer.client.data.GalleryComment;
import com.hippo.ehviewer.client.data.GalleryCommentList;
import com.hippo.ehviewer.client.data.GalleryDetail;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.client.data.GalleryPreview;
import com.hippo.ehviewer.client.data.GalleryTagGroup;
import com.hippo.ehviewer.client.data.ListUrlBuilder;
import com.hippo.ehviewer.client.data.PreviewSet;
import com.hippo.ehviewer.client.data.userTag.UserTagList;
import com.hippo.ehviewer.client.exception.NoHAtHClientException;
import com.hippo.ehviewer.client.parser.RateGalleryParser;
import com.hippo.ehviewer.client.parser.GalleryDetailUrlParser;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.dao.Filter;
import com.hippo.ehviewer.download.DownloadManager;
import com.hippo.ehviewer.download.GalleryUpdateManager;
import com.hippo.ehviewer.download.GalleryUpdateRecord;
import com.hippo.ehviewer.download.GalleryUpdatePreviewCheck;
import com.hippo.ehviewer.download.GalleryUpdateRecordStore;
import com.hippo.ehviewer.download.GalleryUpdateState;
import com.hippo.ehviewer.download.GalleryVersionMetadataTask;
import com.hippo.ehviewer.spider.SpiderDen;
import com.hippo.ehviewer.spider.SpiderQueen;
import com.hippo.ehviewer.ui.CommonOperations;
import com.hippo.ehviewer.ui.GalleryActivity;
import com.hippo.ehviewer.ui.MainActivity;
import com.hippo.ehviewer.ui.annotation.WholeLifeCircle;
import com.hippo.ehviewer.ui.dialog.ArchiverDownloadDialog;
import com.hippo.ehviewer.ui.scene.BaseScene;
import com.hippo.ehviewer.ui.scene.EhCallback;
import com.hippo.ehviewer.ui.scene.GalleryCommentsScene;
import com.hippo.ehviewer.ui.scene.GalleryInfoScene;
import com.hippo.ehviewer.ui.scene.GalleryParentChainDialog;
import com.hippo.ehviewer.ui.scene.GalleryPreviewsScene;
import com.hippo.ehviewer.widget.HoldThumbnailPreview;
import com.hippo.ehviewer.ui.scene.TransitionNameFactory;
import com.hippo.ehviewer.ui.scene.download.DownloadsScene;
import com.hippo.ehviewer.ui.DownloadRemovalDialog;
import com.hippo.ehviewer.ui.scene.download.part.ThumbDataContainer;
import com.hippo.ehviewer.ui.scene.gallery.list.FavoritesScene;
import com.hippo.ehviewer.ui.scene.gallery.list.GalleryListScene;
import com.hippo.ehviewer.ui.scene.gallery.list.GalleryListSceneDialog;
import com.hippo.ehviewer.ui.scene.history.HistoryScene;
import com.hippo.ehviewer.util.ClipboardUtil;
import com.hippo.ehviewer.widget.ArchiverDownloadProgress;
import com.hippo.ehviewer.widget.GalleryRatingBar;
import com.hippo.ehviewer.widget.LocalImageLoader;
import com.hippo.lib.yorozuya.AssertUtils;
import com.hippo.lib.yorozuya.IOUtils;
import com.hippo.lib.yorozuya.IntIdGenerator;
import com.hippo.lib.yorozuya.LayoutUtils;
import com.hippo.lib.yorozuya.SimpleHandler;
import com.hippo.lib.yorozuya.ViewUtils;
import com.github.amlcurran.showcaseview.ShowcaseView;
import com.github.amlcurran.showcaseview.SimpleShowcaseEventListener;
import com.github.amlcurran.showcaseview.targets.PointTarget;
import com.hippo.reveal.ViewAnimationUtils;
import com.hippo.ripple.Ripple;
import com.hippo.scene.Announcer;
import com.hippo.ehviewer.ui.scene.watchlater.WatchLaterScene;
import com.hippo.scene.SceneFragment;
import com.hippo.scene.TransitionHelper;
import com.hippo.text.Html;
import com.hippo.text.URLImageGetter;
import com.hippo.unifile.UniFile;
import com.hippo.util.AppHelper;
import com.hippo.util.DrawableManager;
import com.hippo.util.ExceptionUtils;
import com.hippo.util.ReadableTime;
import com.hippo.view.ViewTransition;
import com.hippo.widget.AutoWrapLayout;
import com.hippo.widget.LoadImageView;
import com.hippo.widget.MaxSizeContainer;
import com.hippo.widget.ObservedTextView;
import com.hippo.widget.ProgressView;
import com.hippo.widget.SimpleGridAutoSpanLayout;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;

import okhttp3.OkHttpClient;

public class GalleryDetailScene extends BaseScene implements View.OnClickListener,
        com.hippo.ehviewer.download.DownloadManager.DownloadInfoListener,
        GalleryUpdateManager.UpdateStateListener,
        View.OnLongClickListener {

    @IntDef({STATE_INIT, STATE_NORMAL, STATE_REFRESH, STATE_REFRESH_HEADER, STATE_FAILED, STATE_REFRESH_CONTENT})
    @Retention(RetentionPolicy.SOURCE)
    private @interface State {
    }

    private static final int REQUEST_CODE_COMMENT_GALLERY = 0;
    private static final int REQUEST_CODE_PREVIEWS = 1;

    private static final int STATE_INIT = -1;
    private static final int STATE_NORMAL = 0;
    private static final int STATE_REFRESH = 1;
    private static final int STATE_REFRESH_HEADER = 2;
    private static final int STATE_FAILED = 3;
    private static final int STATE_REFRESH_CONTENT = 4;
    private static final long LOADING_INDICATOR_DELAY_MS = 175L;

    private static final int LOCAL_ACTION_OPEN_IMAGE = 1;
    private static final int LOCAL_ACTION_COPY_PATH = 2;
    private static final int LOCAL_ACTION_VIEW_SIZE = 3;

    public final static String KEY_ACTION = "action";
    public static final String ACTION_GALLERY_INFO = "action_gallery_info";
    public static final String ACTION_DOWNLOAD_GALLERY_INFO = "action_download_gallery_info";
    public static final String ACTION_GID_TOKEN = "action_gid_token";
    /** A {@link DownloadInfo} imported from local storage (folder, archive or album). */
    public static final String ACTION_LOCAL_GALLERY_INFO = "action_local_gallery_info";

    public static final String KEY_GALLERY_INFO = "gallery_info";
    public static final String KEY_KNOWN_START_PAGE = "known_start_page";
    public static final String KEY_KNOWN_PAGE_COUNT = "known_page_count";
    private static final String KEY_KNOWN_PROGRESS_GID = "known_progress_gid";
    public static final String KEY_GID = "gid";
    public static final String KEY_TOKEN = "token";
    public static final String KEY_PAGE = "page";

    private static final String KEY_GALLERY_DETAIL = "gallery_detail";
    private static final String KEY_OFFLINE = "offline";
    private static final String KEY_OFFLINE_ERROR = "offline_error";
    private static final String KEY_LOCAL_SOURCE = "local_source";
    private static final String KEY_REQUEST_ID = "request_id";
    private static final String KEY_GALLERY_UPDATE_SESSION_GID = "gallery_update_session_gid";
    private static final String KEY_GALLERY_UPDATE_BUTTON_STATE = "gallery_update_button_state";

    private static final int GALLERY_UPDATE_BUTTON_AVAILABLE = 0;
    private static final int GALLERY_UPDATE_BUTTON_UPDATING = 1;
    private static final int GALLERY_UPDATE_BUTTON_FAILED = 2;
    private static final int GALLERY_UPDATE_BUTTON_UPDATED = 3;

    private static final boolean TRANSITION_ANIMATION_DISABLED = true;

    /*---------------
     View life cycle
     ---------------*/
    @Nullable
    private TextView mTip;
    @Nullable
    private ViewTransition mViewTransition;
    // Header
    @Nullable
    private View mHeader;
    @Nullable
    private View mColorBg;
    @Nullable
    private LoadImageView mThumb;
    private final HoldThumbnailPreview mThumbnailPreview = new HoldThumbnailPreview();
    @Nullable
    private TextView mTitle;
    @Nullable
    private TextView mUploader;
    @Nullable
    private TextView mCategory;
    @Nullable
    private ImageView mOtherActions;
    @Nullable
    private ViewGroup mActionGroup;
    @Nullable
    private TextView mDownload;
    @Nullable
    private TextView mHaveNewVersion;
    @Nullable
    private View mRead;
    @Nullable
    private View mUpdateActionGroup;
    @Nullable
    private TextView mUpdateGallery;
    @Nullable
    private TextView mGalleryHistory;
    @Nullable
    private View mUpdateActionDivider;
    // Below header
    @Nullable
    private View mBelowHeader;
    // Info
    @Nullable
    private View mInfo;
    @Nullable
    private TextView mLanguage;
    @Nullable
    private TextView mPages;
    @Nullable
    private TextView mSize;
    @Nullable
    private TextView mPosted;
    @Nullable
    private TextView mFavoredTimes;
    // Actions
    @Nullable
    private View mActions;
    @Nullable
    private TextView mRatingText;
    @Nullable
    private RatingBar mRating;
    @Nullable
    private View mHeartGroup;
    @Nullable
    private TextView mHeart;
    @Nullable
    private TextView mHeartOutline;
    @Nullable
    private TextView mTorrent;
    @Nullable
    private TextView mHaH;
    @Nullable
    private TextView mArchiver;
    private TextView mRangeDownload;
    /** Shown while this gallery has its own entry in the download list. */
    @Nullable
    private TextView mLocateInDownloads;
    @Nullable
    private TextView mShare;
    @Nullable
    private TextView mWatchLater;
    /** The icon shown on {@link #mWatchLater}: null before the first bind. */
    @Nullable
    private Boolean mShownWatchLater;
    @Nullable
    private View mRatingGroup;
    @Nullable
    private TextView mArtist;
    @Nullable
    private TextView mSimilar;
    @Nullable
    private TextView mSearchCover;
    private TextView mViewUpdates;
    @Nullable
    private TextView mOfflineNotice;
    // Tags
    @Nullable
    private LinearLayout mTags;
    @Nullable
    private TextView mNoTags;
    // Comments
    @Nullable
    private LinearLayout mComments;
    @Nullable
    private TextView mCommentsText;
    // Previews
    @Nullable
    private GalleryDetailScrollView mDetailScrollView;
    @Nullable
    private GalleryDetailPullToPreviewLayout mPreviewPullLayout;
    @Nullable
    private View mBackToTop;
    @Nullable
    private GalleryDetailQuickActions mQuickActions;
    private final GalleryDetailQuickActions.Host mQuickActionsHost = new QuickActionsHost();
    /** A grid action picked in the previews' drawer, run once this page is shown again. */
    private int mPendingQuickAction = -1;
    private boolean mPendingQuickActionLongClick;
    @Nullable
    private ShowcaseView mShowcaseView;
    @Nullable
    private View mPreviews;
    @Nullable
    private SimpleGridAutoSpanLayout mGridLayout;
    @Nullable
    private TextView mPreviewText;
    // Progress
    @Nullable
    private View mProgress;
    @Nullable
    private View mProgressView;
    @Nullable
    private View mLoadingIndicator;
    private final Runnable mShowLoadingIndicator = () -> {
        if (mLoadingIndicator != null) mLoadingIndicator.setVisibility(View.VISIBLE);
    };
    private final Object mPreviewLoadToken = new Object();
    private int mPreviewGeneration;
    @Nullable
    private ArchiverDownloadProgress mArchiverDownloadProgress;
    @Nullable
    private ViewTransition mViewTransition2;
    @Nullable
    private PopupMenu mPopupMenu;

    @WholeLifeCircle
    private int mDownloadState;

    @Nullable
    private String mAction;
    @Nullable
    private GalleryInfo mGalleryInfo;
    private final Map<Integer, Runnable> mPendingDetailActions = new java.util.LinkedHashMap<>();
    private int mReadProgressGeneration;
    private long mReadProgressLookupGid = -1L;
    private long mKnownReadProgressGid = -1L;
    @Nullable private Integer mKnownReadProgress;
    private int mKnownPageCount;
    @Nullable private LoadImageView.ImageSnapshot mEntryCover;
    private long mCoverGid = -1L;
    @Nullable private String mCoverUrl;
    @Nullable private List<String> mBoundTagSignature;
    @Nullable private EhTagDatabase mBoundTagDatabase;
    @Nullable private GalleryInfo mFavoriteOverride;
    private DownloadInfo mDownloadInfo;
    private long mGid;
    private String mToken;

    @Nullable
    private GalleryDetail mGalleryDetail;
    private boolean mOffline;
    private String mOfflineError;
    private OfflineGalleryDetail mOfflineDetail;
    private int mOfflineGeneration;
    /** The imported download this page shows; null for website galleries. */
    @Nullable
    private DownloadInfo mLocalSource;
    @Nullable
    private GalleryVersionMetadataTask mGalleryVersionLookup;
    private long mVersionInfoTipShownForGid = -1L;
    private long mVersionProgressTargetGid = -1L;
    private long mVersionProgressSourceGid = -1L;
    private int mVersionProgressGeneration;
    private final android.util.LruCache<Long, GalleryUpdateManager.LocalReadingProgress>
            mVersionProgressSnapshots = new android.util.LruCache<>(8);
    private GalleryUpdateRecord mGalleryUpdateRecord;
    private long mUpdateRecordLookupGid = -1L;
    @Nullable private String mUpdateRecordLookupToken;
    private int mUpdateRecordGeneration;
    private boolean mUpdateRecordLookupPending;
    private boolean mPendingUpdateLog;
    private AlertDialog mUpdateLogDialog;
    private UpdatePreview updatePreview;
    private ParentUpdatePreview mParentUpdatePreview;
    private long mGalleryUpdateSessionGid = -1L;
    private int mGalleryUpdateButtonState = GALLERY_UPDATE_BUTTON_AVAILABLE;
    /** Confirmed preview of the running update; it shares its time with the final record. */
    @Nullable private GalleryUpdateRecord mRunningUpdateRecord;
    @Nullable private GalleryUpdateManager.UpdatePlan mRunningUpdateLookupPlan;
    private boolean mRunningUpdateLookupPending;
    private boolean mDownloadShowsUpdating;
    private int mRequestId = IntIdGenerator.INVALID_ID;
    private int mPendingSummaryGeneration;
    private boolean mRefreshingCachedDetail;
    private long mLastAutomaticRefresh = -1L;

    @Nullable
    private TorrentDownloadController torrentDownloadController;

    private String mArchiveFormParamOr;
    private Pair<String, String>[] mArchiveList;

    @Nullable
    private Map<String, String> properties;

    @State
    private int mState = STATE_INIT;

    private boolean mModifingFavorites;

    private GalleryUpdateDialog myUpdateDialog;
    @Nullable
    private GalleryParentChainDialog mParentChainDialog;
    private GalleryListSceneDialog tagDialog;


    private Context mContext;
    private MainActivity activity;

    private ExecutorService executorService;
    private EhTagDatabase ehTags;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private void handleArgs(Bundle args) {
        if (args == null) {
            return;
        }

        String action = args.getString(KEY_ACTION);
        mAction = action;
        if (enterLocalGallery(args)) {
            return;
        }
        if (ACTION_GALLERY_INFO.equals(action)) {
            mGalleryInfo = args.getParcelable(KEY_GALLERY_INFO);
            // Add history
            if (null != mGalleryInfo) {
                recordHistory(mGalleryInfo);
            }
        } else if (ACTION_GID_TOKEN.equals(action)) {
            mGid = args.getLong(KEY_GID);
            mToken = args.getString(KEY_TOKEN);
        } else if (ACTION_DOWNLOAD_GALLERY_INFO.equals(action)) {
            try {
                mDownloadInfo = args.getParcelable(KEY_GALLERY_INFO);
                mGalleryInfo = mDownloadInfo;
                if (null != mGalleryInfo) {
                    recordHistory(mGalleryInfo);
                }
            } catch (ClassCastException e) {
                mGalleryInfo = args.getParcelable(KEY_GALLERY_INFO);
                if (null != mGalleryInfo) {
                    recordHistory(mGalleryInfo);
                }
            }
            // Add history

        }
        if (mGalleryInfo != null && args.containsKey(KEY_KNOWN_START_PAGE)) {
            mKnownReadProgressGid = mGalleryInfo.gid;
            mKnownReadProgress = Math.max(0, args.getInt(KEY_KNOWN_START_PAGE));
            mKnownPageCount = Math.max(0, args.getInt(KEY_KNOWN_PAGE_COUNT));
        }
    }

    /**
     * Imported galleries never reach the website: they open directly in the local mode, which
     * reuses the offline page without previews, history records or any request.
     */
    private boolean enterLocalGallery(Bundle args) {
        String action = args.getString(KEY_ACTION);
        if (!ACTION_LOCAL_GALLERY_INFO.equals(action) && !ACTION_DOWNLOAD_GALLERY_INFO.equals(action)
                && !ACTION_GALLERY_INFO.equals(action)) {
            return false;
        }
        android.os.Parcelable passed = args.getParcelable(KEY_GALLERY_INFO);
        DownloadInfo download = passed instanceof DownloadInfo d && LocalGalleryKind.of(d) != null
                ? d : null;
        Context context = getEHContext();
        if (download == null && passed instanceof GalleryInfo info && context != null) {
            // Watch later and other lists keep a plain copy: find the import by its id. Import
            // ids (negative, or a millisecond timestamp) never collide with website gids.
            DownloadInfo known = EhApplication.getDownloadManager(context).getDownloadInfo(info.gid);
            if (LocalGalleryKind.of(known) != null) download = known;
        }
        if (download == null) {
            return false;
        }
        mLocalSource = download;
        mDownloadInfo = download;
        mGalleryInfo = download;
        mOffline = true;
        return true;
    }

    private boolean isLocalGallery() {
        return mLocalSource != null && LocalGalleryKind.of(mLocalSource) != null;
    }

    @Nullable
    private String getGalleryDetailUrl() {
        long gid;
        String token;
        if (mGalleryDetail != null) {
            gid = mGalleryDetail.gid;
            token = mGalleryDetail.token;
        } else if (mGalleryInfo != null) {
            gid = mGalleryInfo.gid;
            token = mGalleryInfo.token;
        } else if (ACTION_GID_TOKEN.equals(mAction)) {
            gid = mGid;
            token = mToken;
        } else {
            return null;
        }
        return TextUtils.isEmpty(token) ? null : EhUrl.getGalleryDetailUrl(gid, token, 0, false);
    }

    // -1 for error
    private long getGid() {
        if (mGalleryDetail != null) {
            return mGalleryDetail.gid;
        } else if (mGalleryInfo != null) {
            return mGalleryInfo.gid;
        } else if (ACTION_GID_TOKEN.equals(mAction)) {
            return mGid;
        } else {
            return -1;
        }
    }

    private String getToken() {
        if (mGalleryDetail != null) {
            return mGalleryDetail.token;
        } else if (mGalleryInfo != null) {
            return mGalleryInfo.token;
        } else if (ACTION_GID_TOKEN.equals(mAction)) {
            return mToken;
        } else {
            return null;
        }
    }

    private String getUploader() {
        if (mGalleryDetail != null) {
            return mGalleryDetail.uploader;
        } else if (mGalleryInfo != null) {
            return mGalleryInfo.uploader;
        } else {
            return null;
        }
    }

    // -1 for error
    private int getCategory() {
        if (mGalleryDetail != null) {
            return mGalleryDetail.category;
        } else if (mGalleryInfo != null) {
            return mGalleryInfo.category;
        } else {
            return -1;
        }
    }

    private GalleryInfo getGalleryInfo() {
        if (null != mGalleryDetail) {
            return mGalleryDetail;
        } else if (null != mGalleryInfo) {
            return mGalleryInfo;
        } else {
            return null;
        }
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState == null) {
            onInit();
        } else {
            onRestore(savedInstanceState);
        }

        if (null == properties && mGalleryInfo != null) {

            Date date = new Date();
            @SuppressLint("SimpleDateFormat") DateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            properties = new HashMap<>();
            properties.put("Title", mGalleryInfo.title);
            properties.put("Time", dateFormat.format(date));
        }

        torrentDownloadController = new TorrentDownloadController(new TorrentDownloadController.Host() {
            @Override
            public @Nullable Context getEHContext() {
                return GalleryDetailScene.this.getEHContext();
            }

            @Override
            public boolean isHostActive() {
                return isAdded() && getActivity() != null;
            }

            @Override
            public void retryTorrentDownload() {
                showTorrentListDialog();
            }
        }, getGid(), getToken());
    }

    private void onInit() {
        handleArgs(getArguments());
    }

    private void recordHistory(GalleryInfo info) {
        // Record visits independently of initial view creation and metadata rendering.
        com.hippo.ehviewer.dao.HistoryInfo snapshot = new com.hippo.ehviewer.dao.HistoryInfo(info);
        Context context = getEHContext();
        if (context != null) EhApplication.getExecutorService(context).execute(() -> EhDB.putHistoryInfo(snapshot));
    }

    public void setEntryCover(@Nullable LoadImageView.ImageSnapshot cover) {
        if (mEntryCover != null) mEntryCover.close();
        mEntryCover = cover;
    }

    @Override public void onDestroy() {
        setEntryCover(null);
        super.onDestroy();
    }

    private void bindCover(GalleryInfo info) {
        if (mThumb == null) return;
        if (mEntryCover != null) {
            try {
                String key = mEntryCover.key;
                if ((EhCacheKeyFactory.getThumbKey(info.gid).equals(key)
                        || (key != null && key.startsWith("cover:v1:" + info.gid + ":")))
                        && mThumb.adopt(mEntryCover)) {
                    mCoverGid = info.gid;
                    mCoverUrl = mEntryCover.url;
                }
            } finally { setEntryCover(null); }
        }
        if (TextUtils.isEmpty(info.thumb)) return;
        if (mCoverGid == info.gid && !mThumb.mFailed
                && !EhCacheKeyFactory.needsCoverUpdate(mCoverUrl, info.thumb)) return;
        boolean replacing = mCoverGid == info.gid || (mGalleryInfo != null
                && mGalleryInfo.gid == info.gid
                && EhCacheKeyFactory.needsCoverUpdate(mGalleryInfo.thumb, info.thumb));
        String key = replacing ? EhCacheKeyFactory.getCoverKey(info.gid, info.thumb)
                : EhCacheKeyFactory.getThumbKey(info.gid);
        mCoverGid = info.gid;
        mCoverUrl = info.thumb;
        // The download list already uses this source for .thumb; never scan the gallery for a placeholder.
        mThumb.loadKeepingImage(key, info.thumb,
                !replacing && mDownloadInfo != null ? new ThumbDataContainer(mDownloadInfo) : null);
    }

    private void onRestore(Bundle savedInstanceState) {
        mAction = savedInstanceState.getString(KEY_ACTION);
        mGalleryInfo = savedInstanceState.getParcelable(KEY_GALLERY_INFO);
        mGid = savedInstanceState.getLong(KEY_GID);
        mToken = savedInstanceState.getString(KEY_TOKEN);
        mGalleryDetail = savedInstanceState.getParcelable(KEY_GALLERY_DETAIL);
        if (mGalleryDetail != null) mGalleryDetail.fetchedAtElapsed = savedInstanceState.getLong("detail_fetched_time", -1L);
        mKnownReadProgressGid = savedInstanceState.getLong(KEY_KNOWN_PROGRESS_GID, -1L);
        mKnownReadProgress = savedInstanceState.containsKey(KEY_KNOWN_START_PAGE)
                ? savedInstanceState.getInt(KEY_KNOWN_START_PAGE) : null;
        mKnownPageCount = savedInstanceState.getInt(KEY_KNOWN_PAGE_COUNT);
        mOffline = savedInstanceState.getBoolean(KEY_OFFLINE);
        mOfflineError = savedInstanceState.getString(KEY_OFFLINE_ERROR);
        android.os.Parcelable localSource = savedInstanceState.getParcelable(KEY_LOCAL_SOURCE);
        if (localSource instanceof DownloadInfo download && LocalGalleryKind.of(download) != null) {
            mLocalSource = download;
            mDownloadInfo = download;
            mOffline = true;
        }
        mRequestId = savedInstanceState.getInt(KEY_REQUEST_ID);
        mRefreshingCachedDetail = savedInstanceState.getBoolean("detail_background_refresh");
        mLastAutomaticRefresh = savedInstanceState.getLong("detail_automatic_refresh_time", -1L);
        mGalleryUpdateSessionGid = savedInstanceState.getLong(
                KEY_GALLERY_UPDATE_SESSION_GID, -1L);
        mGalleryUpdateButtonState = savedInstanceState.getInt(
                KEY_GALLERY_UPDATE_BUTTON_STATE, GALLERY_UPDATE_BUTTON_AVAILABLE);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        if (mAction != null) {
            outState.putString(KEY_ACTION, mAction);
        }
        if (mGalleryInfo != null) {
            outState.putParcelable(KEY_GALLERY_INFO, mGalleryInfo);
        }
        outState.putLong(KEY_GID, mGid);
        if (mToken != null) {
            outState.putString(KEY_TOKEN, mToken);
        }
        if (mGalleryDetail != null) {
            outState.putParcelable(KEY_GALLERY_DETAIL, mGalleryDetail);
            outState.putLong("detail_fetched_time", mGalleryDetail.fetchedAtElapsed);
        }
        outState.putInt(KEY_REQUEST_ID, mRequestId);
        outState.putBoolean("detail_background_refresh", mRefreshingCachedDetail);
        outState.putLong("detail_automatic_refresh_time", mLastAutomaticRefresh);
        outState.putBoolean(KEY_OFFLINE, mOffline);
        if (mKnownReadProgress != null) {
            outState.putLong(KEY_KNOWN_PROGRESS_GID, mKnownReadProgressGid);
            outState.putInt(KEY_KNOWN_START_PAGE, mKnownReadProgress);
            outState.putInt(KEY_KNOWN_PAGE_COUNT, mKnownPageCount);
        }
        outState.putString(KEY_OFFLINE_ERROR, mOfflineError);
        if (mLocalSource != null) {
            outState.putParcelable(KEY_LOCAL_SOURCE, mLocalSource);
        }
        if (mGalleryUpdateSessionGid > 0L) {
            outState.putLong(KEY_GALLERY_UPDATE_SESSION_GID, mGalleryUpdateSessionGid);
            outState.putInt(KEY_GALLERY_UPDATE_BUTTON_STATE, mGalleryUpdateButtonState);
        }
    }

    @Nullable
    @Override
    public View onCreateView2(LayoutInflater inflater, @Nullable ViewGroup container,
                              @Nullable Bundle savedInstanceState) {
        Context context = getEHContext();
        // Get download state
        long gid = getGid();
        if (gid != -1) {
            AssertUtils.assertNotNull(context);
            mDownloadState = EhApplication.getDownloadManager(context).getDownloadState(gid);
        } else {
            mDownloadState = DownloadInfo.STATE_INVALID;
        }

        View view = inflater.inflate(R.layout.scene_gallery_detail, container, false);

        ViewGroup main = (ViewGroup) ViewUtils.$$(view, R.id.main);
        mDetailScrollView = (GalleryDetailScrollView) ViewUtils.$$(main, R.id.scroll_view);
        mBackToTop = ViewUtils.$$(main, R.id.back_to_top);
        mBackToTop.setOnClickListener(v -> {
            if (mDetailScrollView != null) {
                mDetailScrollView.smoothScrollTo(0, 0);
            }
        });
        mDetailScrollView.setOnScrollChangeListener(
                (v, scrollX, scrollY, oldScrollX, oldScrollY) -> updateBackToTopVisibility());
        GalleryDetailPullToPreviewLayout previewPullLayout =
                (GalleryDetailPullToPreviewLayout) ViewUtils.$$(main, R.id.preview_pull_layout);
        initPreviewPull(previewPullLayout);
        View mainView = previewPullLayout;
        View progressView = ViewUtils.$$(main, R.id.progress_view);
        mProgressView = progressView;
        mTip = (TextView) ViewUtils.$$(main, R.id.tip);
        mViewTransition = new ViewTransition(mainView, progressView, mTip);

        assert context != null;
        AssertUtils.assertNotNull(context);

        main.addOnLayoutChangeListener((v, left, top, right, bottom,
                                        oldLeft, oldTop, oldRight, oldBottom) -> updateBackToTopVisibility());

        View actionsScrollView = ViewUtils.$$(view, R.id.actions_scroll_view);
        setDrawerGestureBlocker(new DrawerLayout.GestureBlocker() {
            private void transformPointToViewLocal(int[] point, View child) {
                ViewParent viewParent = child.getParent();

                while (viewParent instanceof View view) {
                    point[0] += view.getScrollX() - child.getLeft();
                    point[1] += view.getScrollY() - child.getTop();

                    if (view instanceof DrawerLayout) {
                        break;
                    }

                    child = view;
                    viewParent = child.getParent();
                }
            }

            @Override
            public boolean shouldBlockGesture(MotionEvent ev) {
                int[] point = new int[]{(int) ev.getX(), (int) ev.getY()};
                transformPointToViewLocal(point, actionsScrollView);
                boolean blockForActions = point[0] > 0
                        && point[0] < actionsScrollView.getWidth()
                        && point[1] > 0
                        && point[1] < actionsScrollView.getHeight();
                return !isDrawersVisible() && blockForActions;
            }
        });
        Drawable drawable = DrawableManager.getVectorDrawable(context, R.drawable.big_sad_pandroid);
        drawable.setBounds(0, 0, drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight());
        mTip.setCompoundDrawables(null, drawable, null, null);
        mTip.setOnClickListener(this);

        mBelowHeader = mainView.findViewById(R.id.below_header);
        View belowHeader = mBelowHeader;

        boolean isDarkTheme = !AttrResources.getAttrBoolean(context, androidx.appcompat.R.attr.isLightTheme);
        mHeader = ViewUtils.$$(belowHeader, R.id.header);
        mColorBg = ViewUtils.$$(mHeader, R.id.color_bg);
        mThumb = (LoadImageView) ViewUtils.$$(mHeader, R.id.thumb);
        mTitle = (TextView) ViewUtils.$$(mHeader, R.id.title);
        mUploader = (TextView) ViewUtils.$$(mHeader, R.id.uploader);
        mCategory = (TextView) ViewUtils.$$(mHeader, R.id.category);
        mOtherActions = (ImageView) ViewUtils.$$(mHeader, R.id.other_actions);
        mActionGroup = (ViewGroup) ViewUtils.$$(mHeader, R.id.action_card);
        mDownload = (TextView) ViewUtils.$$(mActionGroup, R.id.download);
        mHaveNewVersion = (TextView) ViewUtils.$$(mHeader, R.id.new_version);
        mArchiverDownloadProgress = (ArchiverDownloadProgress) ViewUtils.$$(mHeader, R.id.archiver_download_progress);
        mRead = ViewUtils.$$(mActionGroup, R.id.read);
        mUpdateActionGroup = ViewUtils.$$(mHeader, R.id.update_action_card);
        mUpdateGallery = (TextView) ViewUtils.$$(mHeader, R.id.update_gallery);
        mGalleryHistory = (TextView) ViewUtils.$$(mHeader, R.id.gallery_history);
        mUpdateActionDivider = ViewUtils.$$(mHeader, R.id.update_action_divider);
        Ripple.addRipple(mThumb, isDarkTheme);
        Ripple.addRipple(mOtherActions, isDarkTheme);
        Ripple.addRipple(mDownload, isDarkTheme);
        Ripple.addRipple(mRead, isDarkTheme);
        Ripple.addRipple(mUpdateGallery, isDarkTheme);
        Ripple.addRipple(mGalleryHistory, isDarkTheme);
        mThumb.setOnClickListener(this);
        mThumbnailPreview.bind(mThumb);
        mUploader.setOnClickListener(this);
        mCategory.setOnClickListener(this);
        mOtherActions.setOnClickListener(this);
        mDownload.setOnClickListener(this);
        mDownload.setOnLongClickListener(this);
        mHaveNewVersion.setOnClickListener(this);
        mRead.setOnClickListener(this);
        mUpdateGallery.setOnClickListener(this);
        mUpdateGallery.setOnLongClickListener(this);
        mGalleryHistory.setOnClickListener(this);
        mTitle.setOnClickListener(this);
        mTitle.setOnLongClickListener(this);

        mUploader.setOnLongClickListener(this);


        mInfo = ViewUtils.$$(belowHeader, R.id.info);
        mLanguage = (TextView) ViewUtils.$$(mInfo, R.id.language);
        mPages = (TextView) ViewUtils.$$(mInfo, R.id.pages);
        mSize = (TextView) ViewUtils.$$(mInfo, R.id.size);
        mPosted = (TextView) ViewUtils.$$(mInfo, R.id.posted);
        mFavoredTimes = (TextView) ViewUtils.$$(mInfo, R.id.favoredTimes);
        Ripple.addRipple(mInfo, isDarkTheme);
        mInfo.setOnClickListener(this);

        mActions = ViewUtils.$$(belowHeader, R.id.actions);
        mRatingText = (TextView) ViewUtils.$$(mActions, R.id.rating_text);
        mRating = (RatingBar) ViewUtils.$$(mActions, R.id.rating);
        mRatingGroup = ViewUtils.$$(mActions, R.id.rating_group);
        mHeartGroup = ViewUtils.$$(mActions, R.id.heart_group);
        mHeart = (TextView) ViewUtils.$$(mHeartGroup, R.id.heart);
        mHeartOutline = (TextView) ViewUtils.$$(mHeartGroup, R.id.heart_outline);
        mTorrent = (TextView) ViewUtils.$$(mActions, R.id.torrent);
        mHaH = (TextView) ViewUtils.$$(mActions, R.id.h_h);
        mArchiver = (TextView) ViewUtils.$$(mActions, R.id.archiver);
        mRangeDownload = (TextView) ViewUtils.$$(mActions, R.id.range_download);
        mLocateInDownloads = (TextView) ViewUtils.$$(mActions, R.id.locate_in_downloads);
        mShare = (TextView) ViewUtils.$$(mActions, R.id.share);
        mWatchLater = (TextView) ViewUtils.$$(mActions, R.id.watch_later);
        mArtist = (TextView) ViewUtils.$$(mActions, R.id.artist);
        mSimilar = (TextView) ViewUtils.$$(mActions, R.id.similar);
        mSearchCover = (TextView) ViewUtils.$$(mActions, R.id.search_cover);
        mViewUpdates = (TextView) ViewUtils.$$(mActions, R.id.view_updates);
        Ripple.addRipple(mHeartGroup, isDarkTheme);
        Ripple.addRipple(mTorrent, isDarkTheme);
        Ripple.addRipple(mHaH, isDarkTheme);
        Ripple.addRipple(mArchiver, isDarkTheme);
        Ripple.addRipple(mRangeDownload, isDarkTheme);
        Ripple.addRipple(mLocateInDownloads, isDarkTheme);
        Ripple.addRipple(mShare, isDarkTheme);
        Ripple.addRipple(mWatchLater, isDarkTheme);
        Ripple.addRipple(mRatingGroup, isDarkTheme);
        Ripple.addRipple(mArtist, isDarkTheme);
        Ripple.addRipple(mSimilar, isDarkTheme);
        Ripple.addRipple(mSearchCover, isDarkTheme);
        Ripple.addRipple(mViewUpdates, isDarkTheme);
        mHeartGroup.setOnClickListener(this);
        mHeartGroup.setOnLongClickListener(this);
        mTorrent.setOnClickListener(this);
        mHaH.setOnClickListener(this);
        mArchiver.setOnClickListener(this);
        mRangeDownload.setOnClickListener(this);
        mLocateInDownloads.setOnClickListener(this);
        mShare.setOnClickListener(this);
        mWatchLater.setOnClickListener(this);
        mWatchLater.setOnLongClickListener(this);
        mRatingGroup.setOnClickListener(this);
        mArtist.setOnClickListener(this);
        mArtist.setOnLongClickListener(this);
        mSimilar.setOnClickListener(this);
        mSearchCover.setOnClickListener(this);
        mViewUpdates.setOnClickListener(this);
        ensureActionDrawable(context);

        mOfflineNotice = belowHeader.findViewById(R.id.offline_notice);
        // Tapping the notice copies its detail: the source path of a local gallery, or why an
        // offline page could not load the website.
        Ripple.addRipple(mOfflineNotice, isDarkTheme);
        mOfflineNotice.setOnClickListener(this);
        mOfflineNotice.setClickable(isLocalGallery());
        mTags = (LinearLayout) ViewUtils.$$(belowHeader, R.id.tags);
        mNoTags = (TextView) ViewUtils.$$(mTags, R.id.no_tags);

        mComments = (LinearLayout) ViewUtils.$$(belowHeader, R.id.comments);
        mCommentsText = (TextView) ViewUtils.$$(mComments, R.id.comments_text);
        if (!Settings.getShowGalleryComment()) {
            mComments.setVisibility(View.GONE);
            mCommentsText.setVisibility(View.GONE);
        }
        if (!Settings.getShowGalleryRating()) {
            mRatingGroup.setVisibility(View.INVISIBLE);
        }

        Ripple.addRipple(mComments, isDarkTheme);
        mComments.setOnClickListener(this);

        mPreviews = ViewUtils.$$(belowHeader, R.id.previews);
        mGridLayout = (SimpleGridAutoSpanLayout) ViewUtils.$$(mPreviews, R.id.grid_layout);
        mPreviewText = (TextView) ViewUtils.$$(mPreviews, R.id.preview_text);
        Ripple.addRipple(mPreviews, isDarkTheme);
        mPreviews.setOnClickListener(this);
        mDetailScrollView.setPreviewEndView(mPreviewText);

        mProgress = ViewUtils.$$(main, R.id.progress);
        for (View loading : new View[]{progressView, mProgress}) {
            GradientDrawable background = new GradientDrawable();
            background.setColor(AttrResources.getAttrColor(context, android.R.attr.colorBackground));
            background.setAlpha(125);
            background.setCornerRadius(LayoutUtils.dp2pix(context, 12));
            loading.findViewById(R.id.detail_loading_indicator).setBackground(background);
        }

        // Loading the body must not hide the already-known cover, actions and rating.
        mViewTransition2 = new ViewTransition(mainView.findViewById(R.id.detail_body), mProgress);
        mState = STATE_INIT;

        if (prepareData()) {
            if (mOffline) {
                if (mOfflineDetail != null) bindOfflineDetail();
                else {
                    if (isLocalGallery()) bindLocalSummary();
                    loadOfflineDetail(null);
                }
                setTransitionName();
                adjustViewVisibility(mOfflineDetail == null ? STATE_REFRESH_HEADER : STATE_NORMAL, false);
            } else if (mGalleryDetail != null) {
                bindViewSecond();
                setTransitionName();
                adjustViewVisibility(STATE_NORMAL, false);
            } else if (mGalleryInfo != null) {
                bindViewFirst();
                setTransitionName();
                adjustViewVisibility(STATE_REFRESH_HEADER, false);
            } else {
                adjustViewVisibility(STATE_REFRESH, false);
            }
        } else {
            mTip.setText(getGid() > 0 && TextUtils.isEmpty(getToken())
                    ? getString(R.string.gallery_update_history_missing_token, getGid())
                    : getString(R.string.error_cannot_find_gallery));
            adjustViewVisibility(STATE_FAILED, false);
        }

        if (mGalleryDetail == null && !mOffline) loadPendingSummary();
        else maybeRefreshCachedDetail();
        EhApplication.getDownloadManager(context).addDownloadInfoListener(this);
        GalleryUpdateManager.addUpdateStateListener(this);
        if (myUpdateDialog == null) {
            myUpdateDialog = new GalleryUpdateDialog(this, context);
        }
        guideQuickActions();
        return view;
    }

    private void guideQuickActions() {
        Activity activity = getActivity2();
        if (null == activity || mShowcaseView != null || !Settings.getGuideDetailQuickActions()) {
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
                .setContentTitle(R.string.guide_detail_quick_actions_title)
                .setContentText(R.string.guide_detail_quick_actions_text)
                .replaceEndButton(R.layout.button_guide)
                .setShowcaseEventListener(new SimpleShowcaseEventListener() {
                    @SuppressLint("RtlHardcoded")
                    @Override
                    public void onShowcaseViewDidHide(ShowcaseView showcaseView) {
                        mShowcaseView = null;
                        ViewUtils.removeFromParent(showcaseView);
                        Settings.putGuideDetailQuickActions(false);
                        if (isResumed()) openDrawer(Gravity.RIGHT);
                    }
                }).build();
    }

    @Override
    public void onViewCreated(View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
    }

    @Override
    public void onResume() {
        super.onResume();
        runPendingQuickActionWhenShown();
        // The watch later page can remove this gallery while the detail page is covered.
        updateWatchLaterDrawable();
        if (isLocalGallery()) {
            // Returning from the reader changes only the progress; never rescan the source here.
            refreshLocalProgress();
            return;
        }
        GalleryInfo postedInfo = getGalleryInfo();
        if (mPosted != null && postedInfo != null) {
            mPosted.setText(GalleryTimeFormatter.format(postedInfo.posted));
        }
        if (mOffline) {
            if (mOfflineDetail != null && !isDetailRequestPending()) loadOfflineDetail(null);
            return;
        }
        invalidateUpdateRecord();
        GalleryInfo info = getGalleryInfo();
        if (info != null && mPages != null) {
            bindReadProgress(info);
        }
        mVersionProgressTargetGid = -1L;
        mVersionProgressSourceGid = -1L;
        mVersionProgressGeneration++;
        updateGalleryVersionActionsVisibility();
        maybeRefreshCachedDetail();
    }

    private void runPendingQuickActionWhenShown() {
        View view = getView();
        if (mPendingQuickAction < 0 || view == null) return;
        // After the return transition has laid the page out.
        view.post(() -> {
            int action = mPendingQuickAction;
            boolean longClick = mPendingQuickActionLongClick;
            if (action < 0 || !isResumed() || getView() == null) return;
            mPendingQuickAction = -1;
            mPendingQuickActionLongClick = false;
            if (longClick) {
                mQuickActionsHost.onQuickActionLongClick(action);
            } else {
                onDetailQuickAction(action);
            }
        });
    }

    @Override public void onPause() {
        mThumbnailPreview.dismiss();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        ++mPendingSummaryGeneration;
        cancelLoadingIndicator();
        cancelPreviewLoads();
        mPendingDetailActions.clear();
        ++mReadProgressGeneration;
        mReadProgressLookupGid = -1L;
        mThumbnailPreview.dismiss();
        super.onDestroyView();
        mOfflineGeneration++;

        Context context = getEHContext();
        AssertUtils.assertNotNull(context);
        EhApplication.getDownloadManager(context).removeDownloadInfoListener(this);
        GalleryUpdateManager.removeUpdateStateListener(this);

        setDrawerGestureBlocker(null);
        if (null != mShowcaseView) {
            ViewUtils.removeFromParent(mShowcaseView);
            mShowcaseView = null;
        }
        if (mPreviewPullLayout != null) {
            mPreviewPullLayout.setOnPullToPreviewListener(null);
            mPreviewPullLayout.setCanPullSupplier(null);
            mPreviewPullLayout.setAllPreviewsDisplayedSupplier(null);
            mPreviewPullLayout.reset();
            mPreviewPullLayout = null;
        }
        if (mDetailScrollView != null) {
            mDetailScrollView.setOnScrollChangeListener(null);
            mDetailScrollView.setPreviewEndView(null);
            mDetailScrollView = null;
        }
        if (mBackToTop != null) {
            mBackToTop.setOnClickListener(null);
            mBackToTop = null;
        }
        mTip = null;
        mViewTransition = null;

        mHeader = null;
        mColorBg = null;
        if (mThumb != null) mThumb.unload();
        mThumb = null;
        mCoverGid = -1L;
        mCoverUrl = null;
        setEntryCover(null);
        mTitle = null;
        mUploader = null;
        mCategory = null;
        mOtherActions = null;
        mActionGroup = null;
        mDownload = null;
        mHaveNewVersion = null;
        mRead = null;
        mUpdateActionGroup = null;
        mUpdateGallery = null;
        mGalleryHistory = null;
        invalidateUpdateRecord();
        mGalleryUpdateRecord = null;
        mUpdateRecordLookupToken = null;
        mPendingUpdateLog = false;
        if (updatePreview != null) updatePreview.close();
        if (mParentUpdatePreview != null) mParentUpdatePreview.close();
        if (mUpdateLogDialog != null) {
            mUpdateLogDialog.dismiss();
            mUpdateLogDialog = null;
        }
        mVersionProgressTargetGid = -1L;
        mVersionProgressSourceGid = -1L;
        mVersionProgressGeneration++;
        mUpdateActionDivider = null;
        if (mGalleryVersionLookup != null) {
            mGalleryVersionLookup.cancel();
            mGalleryVersionLookup = null;
        }
        if (mParentChainDialog != null) {
            mParentChainDialog.destroy();
            mParentChainDialog = null;
        }
        if (myUpdateDialog != null) {
            myUpdateDialog.destroy();
            myUpdateDialog = null;
        }
        mBelowHeader = null;
        mArchiverDownloadProgress = null;

        mInfo = null;
        mLanguage = null;
        mPages = null;
        mSize = null;
        mPosted = null;
        mFavoredTimes = null;

        mActions = null;
        mRatingText = null;
        mRating = null;
        mHeartGroup = null;
        mHeart = null;
        mHeartOutline = null;
        mTorrent = null;
        mHaH = null;
        mArchiver = null;
        mRangeDownload = null;
        mLocateInDownloads = null;
        mShare = null;
        mWatchLater = null;
        mShownWatchLater = null;
        mRatingGroup = null;
        mArtist = null;
        mSimilar = null;
        mSearchCover = null;
        mViewUpdates = null;

        mOfflineNotice = null;
        mTags = null;
        mNoTags = null;
        mBoundTagSignature = null;
        mBoundTagDatabase = null;

        mComments = null;
        mCommentsText = null;

        mPreviews = null;
        mGridLayout = null;
        mPreviewText = null;

        mProgress = null;
        mProgressView = null;

        mViewTransition2 = null;

        mPopupMenu = null;

        properties = null;
        if (torrentDownloadController != null) {
            torrentDownloadController.release();
        }
    }

    private boolean prepareData() {
        Context context = getEHContext();
        AssertUtils.assertNotNull(context);

        if (mOffline || mGalleryDetail != null) {
            return true;
        }

        if (mGalleryInfo instanceof GalleryDetail detail && detail.tags != null
                && detail.comments != null && detail.previewSet != null) {
            mGalleryDetail = detail;
            return true;
        }

        long gid = getGid();
        if (gid == -1) {
            return false;
        }

        // Get from cache
        GalleryDetail cached = EhApplication.getGalleryDetailCache(context).get(gid);
        if (cached != null && TextUtils.equals(cached.token, getToken())) mGalleryDetail = cached;
        if (mGalleryDetail != null) {
            return true;
        }

        EhApplication application = (EhApplication) context.getApplicationContext();
        if (application.containGlobalStuff(mRequestId)) {
            // request exist
            return true;
        }

        // Do request
        return request();
    }

    private boolean request(String url, int resultMode) {
        Context context = getEHContext();
        MainActivity activity = getActivity2();

        // An imported gallery has no website page; its gid may even look like a real one.
        if (null == context || null == activity || null == url || isLocalGallery()) {
            return false;
        }

        EhClient.Callback<GalleryDetail> callback = new GetGalleryDetailListener(context,
                activity.getStageId(), getTag(), resultMode);
        mRequestId = ((EhApplication) context.getApplicationContext()).putGlobalStuff(callback);
        EhRequest request = new EhRequest()
                .setMethod(EhClient.METHOD_GET_GALLERY_DETAIL)
                .setArgs(url)
                .setCallback(callback);
        EhApplication.getEhClient(context).execute(request);

        return true;
    }

    private boolean request() {
        mRefreshingCachedDetail = false;
        String url = getGalleryDetailUrl();
        return request(url, GetGalleryDetailListener.RESULT_DETAIL);
    }

    private void maybeRefreshCachedDetail() {
        if (mOffline || mGalleryDetail == null || mTitle == null || isDetailRequestPending()) return;
        long now = SystemClock.elapsedRealtime();
        if (com.hippo.ehviewer.client.data.GalleryDetailState.isFresh(mGalleryDetail, now)) return;
        // A failing network must not cause a request on every short resume/settings round trip.
        if (mLastAutomaticRefresh >= 0 && now >= mLastAutomaticRefresh && now - mLastAutomaticRefresh < 30_000) return;
        if (request()) {
            mLastAutomaticRefresh = now;
            mRefreshingCachedDetail = true;
        }
    }

    private void setActionDrawable(TextView text, Drawable drawable) {
        int size = LayoutUtils.dp2pix(text.getContext(), 42);
        drawable.setBounds(0, 0, size, size);
        text.setCompoundDrawables(null, drawable, null, null);
    }

    private void ensureActionDrawable(Context context) {
        Drawable heart = DrawableManager.getVectorDrawable(context, R.drawable.v_heart_primary_x48);
        if (mHeart != null) {
            setActionDrawable(mHeart, heart);
        }
        Drawable heartOutline = DrawableManager.getVectorDrawable(context, R.drawable.v_heart_outline_primary_x48);
        if (mHeartOutline != null) {
            setActionDrawable(mHeartOutline, heartOutline);
        }
        Drawable torrent = DrawableManager.getVectorDrawable(context, R.drawable.v_utorrent_primary_x48);
        if (mTorrent != null) {
            setActionDrawable(mTorrent, torrent);
        }
        Drawable archiver = DrawableManager.getVectorDrawable(context, R.drawable.v_archiver_primary_x48);
        if (mRangeDownload != null) setActionDrawable(mRangeDownload,
                DrawableManager.getVectorDrawable(context, R.drawable.v_range_download_primary_x48));
        if (mLocateInDownloads != null) setActionDrawable(mLocateInDownloads,
                DrawableManager.getVectorDrawable(context, R.drawable.v_locate_in_downloads_primary_x48));
        if (mArchiver != null) {
            setActionDrawable(mArchiver, archiver);
        }
        Drawable archiveHH = DrawableManager.getVectorDrawable(context, R.drawable.v_archive_hh_primary_x48);
        if (mHaH != null) {
            setActionDrawable(mHaH, archiveHH);
        }

        Drawable share = DrawableManager.getVectorDrawable(context, R.drawable.v_share_primary_x48);
        if (mShare != null) {
            setActionDrawable(mShare, share);
        }
        mShownWatchLater = null;
        updateWatchLaterDrawable();
        Drawable artist = DrawableManager.getVectorDrawable(context, R.drawable.v_artist_primary_x48);
        if (mArtist != null) {
            setActionDrawable(mArtist, artist);
        }
        Drawable similar = DrawableManager.getVectorDrawable(context, R.drawable.v_similar_primary_x48);
        if (mSimilar != null) {
            setActionDrawable(mSimilar, similar);
        }
        Drawable searchCover = DrawableManager.getVectorDrawable(context, R.drawable.v_file_find_primary_x48);
        if (mSearchCover != null) {
            setActionDrawable(mSearchCover, searchCover);
        }
        if (mViewUpdates != null) {
            setActionDrawable(mViewUpdates,
                    DrawableManager.getVectorDrawable(context, R.drawable.v_view_updates_primary_x48));
        }
    }

    private boolean createCircularReveal() {
        if (mColorBg == null) {
            return false;
        }

        int w = mColorBg.getWidth();
        int h = mColorBg.getHeight();
        if (ViewCompat.isAttachedToWindow(mColorBg) && w != 0 && h != 0) {
            Context context = getEHContext();
            if (context == null) {
                return false;
            }
            Resources resources = context.getResources();
            int keylineMargin = resources.getDimensionPixelSize(R.dimen.keyline_margin);
            int thumbWidth = resources.getDimensionPixelSize(R.dimen.gallery_detail_thumb_width);
            int thumbHeight = resources.getDimensionPixelSize(R.dimen.gallery_detail_thumb_height);

            int x = thumbWidth / 2 + keylineMargin;
            int y = thumbHeight / 2 + keylineMargin;

            int radiusX = Math.max(Math.abs(x), Math.abs(w - x));
            int radiusY = Math.max(Math.abs(y), Math.abs(h - y));
            float radius = (float) Math.hypot(radiusX, radiusY);

            ViewAnimationUtils.createCircularReveal(mColorBg, x, y, 0, radius).setDuration(300).start();
            return true;
        } else {
            return false;
        }
    }

    private void updateBackToTopVisibility() {
        if (mBackToTop == null || mDetailScrollView == null) {
            return;
        }
        // Only compare distances on scroll/layout events; no polling or view traversal.
        int viewportHeight = mDetailScrollView.getHeight();
        boolean visible = (mState == STATE_NORMAL || mState == STATE_REFRESH_CONTENT) && viewportHeight > 0
                && mDetailScrollView.getScrollY() >= viewportHeight;
        int visibility = visible ? View.VISIBLE : View.GONE;
        if (mBackToTop.getVisibility() != visibility) {
            mBackToTop.setVisibility(visibility);
        }
    }

    private void adjustViewVisibility(int state, boolean animation) {
        if (state == mState) {
            return;
        }
        if (mViewTransition == null || mViewTransition2 == null) {
            return;
        }

        int oldState = mState;
        cancelLoadingIndicator();
        mState = state;
        updateBackToTopVisibility();

        animation = !TRANSITION_ANIMATION_DISABLED && animation;

        switch (state) {
            case STATE_NORMAL:
                // Show mMainView
                mViewTransition.showView(0, animation);
                // Show the comments and preview body.
                mViewTransition2.showView(0, animation);
                break;
            case STATE_REFRESH:
                // Show mProgressView
                mViewTransition2.showView(0, false);
                mViewTransition.showView(1, animation);
                scheduleLoadingIndicator(mProgressView);
                break;
            case STATE_REFRESH_HEADER:
                // Show mMainView
                mViewTransition.showView(0, animation);
                // Keep the known summary visible while loading the body.
                mViewTransition2.showView(1, animation);
                scheduleLoadingIndicator(mProgress);
                break;
            case STATE_REFRESH_CONTENT:
                mViewTransition.showView(0, false);
                mViewTransition2.showView(0, false);
                // Refresh feedback floats above the existing body without changing its height.
                if (mProgress != null) {
                    mProgress.setAlpha(1f);
                    mProgress.setVisibility(View.VISIBLE);
                }
                scheduleLoadingIndicator(mProgress);
                break;
            default:
            case STATE_INIT:
            case STATE_FAILED:
                // Show mFailedView
                mViewTransition2.showView(0, false);
                mViewTransition.showView(2, animation);
                break;
        }
        Context context = getEHContext();
        if (context == null) {
            return;
        }
        if ((oldState == STATE_INIT || oldState == STATE_FAILED || oldState == STATE_REFRESH) &&
                (state == STATE_NORMAL || state == STATE_REFRESH_HEADER) && AttrResources.getAttrBoolean(context, androidx.appcompat.R.attr.isLightTheme)) {
            if (!createCircularReveal()) {
                SimpleHandler.getInstance().post(this::createCircularReveal);
            }
        }
    }

    private void scheduleLoadingIndicator(@Nullable View loading) {
        if (loading == null) return;
        mLoadingIndicator = loading.findViewById(R.id.detail_loading_indicator);
        if (mLoadingIndicator != null) {
            mLoadingIndicator.setVisibility(View.INVISIBLE);
            handler.postDelayed(mShowLoadingIndicator, LOADING_INDICATOR_DELAY_MS);
        }
    }

    private void cancelLoadingIndicator() {
        handler.removeCallbacks(mShowLoadingIndicator);
        if (mLoadingIndicator != null) mLoadingIndicator.setVisibility(View.INVISIBLE);
        mLoadingIndicator = null;
    }

    private void bindViewFirst() {
        if (mGalleryDetail != null) {
            return;
        }
        if (mThumb == null || mTitle == null || mUploader == null || mCategory == null) {
            return;
        }
        Resources resources = getResources2();
        if (resources == null) return;

        if (mGalleryInfo != null) {
            GalleryInfo gi = mGalleryInfo;
            bindCover(gi);
            mTitle.setText(EhUtils.getSuitableTitle(gi));
            mUploader.setText(gi.uploader);
            mCategory.setText(EhUtils.getCategory(gi.category));
            mCategory.setTextColor(EhUtils.getCategoryColor(gi.category));
            updateDownloadText();
            boolean canOpenGallery = gi.gid > 0 && !TextUtils.isEmpty(gi.token);
            mDownload.setEnabled(canOpenGallery);
            mRead.setEnabled(canOpenGallery);
            mLanguage.setText(getPendingLanguage(gi));
            bindReadProgress(gi);
            mSize.setText(R.string.gallery_detail_size_placeholder);
            mPosted.setText(GalleryTimeFormatter.format(gi.posted));
            mFavoredTimes.setText(blankLastCount(resources.getString(R.string.favored_times, 0), " "));
            boolean hasRating = Float.isFinite(gi.rating) && gi.rating >= 0 && gi.rating <= 5;
            mRating.setRating(hasRating ? gi.rating : 0);
            // The list/API provides the rating value, but not necessarily its vote count.
            if (hasRating) {
                reservePendingRatingWidth(gi.rating);
                bindPendingCountText(mRatingText, getAllRatingText(gi.rating, 0));
            } else {
                reserveRatingTextWidth(0);
                mRatingText.setText("");
                mRatingText.setContentDescription(null);
            }
            updateTorrentMinWidth(resources, 0);
            bindPendingCountText(mTorrent, resources.getString(R.string.torrent_count, 0));
            updateFavoriteDrawable();
            setDetailActionsEnabled(true);
            bindPendingVersionActions(gi);
            GalleryTagGroup[] tags = getDisplayTags();
            bindTags(tags);
            mTags.setVisibility(tags.length == 0 ? View.GONE : View.VISIBLE);
        }
    }

    private static String getPendingLanguage(GalleryInfo info) {
        if (TextUtils.isEmpty(info.simpleLanguage)) info.generateSLang();
        String code = info.simpleLanguage == null ? null : info.simpleLanguage.trim();
        if (TextUtils.isEmpty(code)) {
            for (String tag : getKnownTags(info)) {
                for (int i = 0; i < GalleryInfo.S_LANG_TAGS.length; i++) {
                    if (GalleryInfo.S_LANG_TAGS[i].equals(tag)) code = GalleryInfo.S_LANGS[i];
                }
                if ("language:japanese".equals(tag)) code = GalleryInfo.S_LANG_JA;
                if (!TextUtils.isEmpty(code)) break;
            }
        }
        return TextUtils.isEmpty(code) ? "Japanese" : Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH);
    }

    private void reservePendingRatingWidth(float rating) {
        String zero = getAllRatingText(rating, 0);
        java.util.regex.Matcher count = java.util.regex.Pattern.compile("\\p{Nd}+(?=[^\\p{Nd}]*$)").matcher(zero);
        float width = mRatingText.getPaint().measureText(zero);
        if (count.find()) {
            String digit = count.group();
            String fourZeros = zero.substring(0, count.start()) + digit + digit + digit + digit + zero.substring(count.end());
            width = mRatingText.getPaint().measureText(fourZeros);
        }
        // Measure full localized strings, including punctuation and the widest four-digit form.
        for (int digit = 1; digit <= 9; digit++) {
            width = Math.max(width, mRatingText.getPaint().measureText(getAllRatingText(rating, digit * 1111)));
        }
        reserveRatingTextWidth(width + 2 * mRatingText.getResources().getDisplayMetrics().density);
    }

    private void reserveRatingTextWidth(float width) {
        if (mRatingGroup instanceof GalleryRatingLayout layout) layout.reserveTextWidth(getGid(), width);
    }

    private void updateTorrentMinWidth(Resources resources, int count) {
        int minWidth = 0;
        if (count >= 0 && count < 10) {
            float widest = 0;
            for (int digit = 0; digit < 10; digit++) {
                widest = Math.max(widest, mTorrent.getPaint().measureText(resources.getString(R.string.torrent_count, digit)));
            }
            minWidth = (int) Math.ceil(widest) + mTorrent.getCompoundPaddingLeft() + mTorrent.getCompoundPaddingRight();
        }
        mTorrent.setMinWidth(minWidth);
    }

    private static void bindPendingCountText(TextView view, String formatted) {
        java.util.regex.Matcher count = java.util.regex.Pattern.compile("\\p{Nd}+(?=[^\\p{Nd}]*$)").matcher(formatted);
        if (!count.find()) {
            view.setText(formatted);
            view.setContentDescription(null);
            return;
        }
        // Retain numeric context for fonts that shape punctuation differently around blank text.
        SpannableString pending = new SpannableString(formatted);
        pending.setSpan(new ForegroundColorSpan(Color.TRANSPARENT), count.start(), count.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        view.setText(pending);
        // Screen readers must not announce the placeholder as a real count.
        view.setContentDescription(blankLastCount(formatted, " "));
    }

    private static String blankLastCount(String formatted, String spaces) {
        // Start with the normal localized text, preserving its symbol, punctuation and spacing.
        return formatted.replaceFirst("\\p{Nd}+(?=[^\\p{Nd}]*$)", spaces);
    }

    private void setDetailActionsEnabled(boolean enabled) {
        for (View action : new View[]{mInfo, mHeartGroup, mRatingGroup, mTorrent, mHaH, mArchiver, mRangeDownload,
                mArtist, mSimilar, mUpdateGallery, mGalleryHistory, mViewUpdates}) {
            if (action != null) action.setEnabled(enabled);
        }
    }

    private void bindPendingVersionActions(@Nullable GalleryInfo info) {
        if (mUpdateActionGroup == null || mUpdateGallery == null || mGalleryHistory == null) return;
        if (isLocalGallery()) {
            setGalleryVersionActionVisibility(false, false);
            return;
        }
        // A version family alone does not imply a usable local version to update from.
        // Reuse the in-memory download index also used by the list; unknown stays hidden.
        Context context = getEHContext();
        if (context != null && info != null) {
            DownloadManager manager = EhApplication.getDownloadManager(context);
            if (manager.containDownloadInfo(info.gid)
                    || GalleryUpdateRecordStore.get(context).peekActionSnapshot(info.gid) != null) {
                loadUpdateRecord(context, info);
            }
            if (bindCachedCompletedUpdate(context, info)) return;
        }
        DownloadInfo source = context != null ? findLocalUpdateSource(
                EhApplication.getDownloadManager(context), info) : null;
        boolean updateAvailable = source != null;
        setGalleryVersionActionVisibility(updateAvailable, updateAvailable);
        mUpdateGallery.setText(R.string.update);
        mUpdateGallery.setEnabled(true);
        mGalleryHistory.setEnabled(true);
        if (source != null) bindGalleryVersionSourceProgress(context, info.gid, source);
    }

    @Nullable
    private GalleryUpdateRecordStore.ActionSnapshot getCompletedUpdateSnapshot(Context context, GalleryInfo info) {
        GalleryUpdateRecordStore.ActionSnapshot snapshot =
                GalleryUpdateRecordStore.get(context).peekActionSnapshot(info.gid);
        if (snapshot == null || snapshot.summary() == null || snapshot.summary().failure()
                || (!TextUtils.isEmpty(snapshot.summary().targetToken())
                    && !TextUtils.equals(snapshot.summary().targetToken(), info.token))) return null;
        DownloadManager manager = EhApplication.getDownloadManager(context);
        return GalleryUpdateManager.getPlan(info.gid) == null && !manager.isDownloadActive(info.gid)
                ? snapshot : null;
    }

    private boolean bindCachedCompletedUpdate(Context context, GalleryInfo info) {
        GalleryUpdateRecordStore.ActionSnapshot snapshot = getCompletedUpdateSnapshot(context, info);
        if (snapshot == null) return false;
        DownloadInfo local = EhApplication.getDownloadManager(context).getDownloadInfo(info.gid);
        mUpdateGallery.setText(R.string.gallery_read_updates);
        mUpdateGallery.setEnabled(snapshot.readable() && local != null && local.state == DownloadInfo.STATE_FINISH);
        mGalleryHistory.setText(R.string.gallery_update_log);
        mGalleryHistory.setEnabled(true);
        mVersionProgressTargetGid = -1;
        mVersionProgressSourceGid = -1;
        ++mVersionProgressGeneration;
        setGalleryVersionActionVisibility(true, true);
        return true;
    }

    private static boolean isUpdateTargetBlocked(DownloadManager manager, long gid) {
        DownloadInfo target = manager.getDownloadInfo(gid);
        return target != null && (target.state == DownloadInfo.STATE_FINISH
                || manager.isDownloadActive(gid));
    }

    @Nullable
    private static DownloadInfo findLocalUpdateSource(DownloadManager manager, @Nullable GalleryInfo info) {
        if (info == null || info.firstGid == null || info.firstGid <= 0
                || isUpdateTargetBlocked(manager, info.gid)) return null;
        return manager.findClosestOlderGalleryVersion(info.firstGid, info.gid);
    }

    /** Filled while the gallery is in the watch later list, outlined otherwise. */
    private void updateWatchLaterDrawable() {
        Context context = getEHContext();
        GalleryInfo info = getGalleryInfo();
        if (mWatchLater == null || context == null || info == null) {
            return;
        }
        boolean added = EhDB.containWatchLater(info.gid);
        if (mShownWatchLater != null && mShownWatchLater == added) {
            return;
        }
        mShownWatchLater = added;
        setActionDrawable(mWatchLater, DrawableManager.getVectorDrawable(context, added
                ? R.drawable.v_watch_later_primary_x48 : R.drawable.v_watch_later_outline_primary_x48));
        mWatchLater.setContentDescription(getString(added
                ? R.string.watch_later_remove : R.string.watch_later_add));
    }

    private void toggleWatchLater() {
        Context context = getEHContext();
        GalleryInfo info = getGalleryInfo();
        boolean local = isLocalGallery();
        // A website entry reopens the online detail, so it needs the token; an import reopens
        // this local page by its download entry instead.
        if (context == null || info == null
                || (!local && (info.gid <= 0 || TextUtils.isEmpty(info.token)))) {
            return;
        }
        boolean added = EhDB.containWatchLater(info.gid);
        if (added) {
            EhDB.removeWatchLater(info.gid);
        } else {
            EhDB.putWatchLater(local ? createLocalWatchLaterInfo(info) : info);
        }
        updateWatchLaterDrawable();
        if (mQuickActions != null) mQuickActions.sync();
        Toast.makeText(context, added ? R.string.watch_later_removed : R.string.watch_later_added,
                Toast.LENGTH_SHORT).show();
    }

    /** The card shows the local cover file; an archive without one shows its icon. */
    private GalleryInfo createLocalWatchLaterInfo(GalleryInfo info) {
        GalleryInfo entry = LocalGallerySummary.copy(info);
        OfflineGalleryDetail local = mOfflineDetail;
        UniFile cover = local == null ? null : local.cover != null ? local.cover : local.firstImage;
        entry.thumb = cover != null ? cover.getUri().toString() : null;
        entry.uploader = null;
        return entry;
    }

    private void updateFavoriteDrawable() {
        updateWatchLaterDrawable();
        GalleryInfo info = getGalleryInfo();
        if (info == null) {
            return;
        }
        if (mHeart == null || mHeartOutline == null) {
            return;
        }

        // Pending rendering only consumes the status already carried by the entry snapshot.
        boolean local = mGalleryDetail == null ? info.favoriteSlot == -1 : EhDB.containLocalFavorites(info.gid);
        boolean favorited = mGalleryDetail != null ? mGalleryDetail.isFavorited : info.favoriteSlot >= 0;
        if (favorited || local) {
            mHeart.setVisibility(View.VISIBLE);
            if (info.favoriteName == null) {
                mHeart.setText(local ? R.string.local_favorites : R.string.favorited);
            } else {
                mHeart.setText(info.favoriteName);
            }
            mHeartOutline.setVisibility(View.GONE);
        } else {
            mHeart.setVisibility(View.GONE);
            mHeartOutline.setText(R.string.not_favorited);
            mHeartOutline.setVisibility(View.VISIBLE);
        }
    }

    private void bindViewSecond() {
        bindViewSecond(null);
    }

    private void bindViewSecond(@Nullable GalleryDetail previous) {
        GalleryDetail gd = mGalleryDetail;
        if (gd == null) {
            return;
        }
        setOfflineVisibility(false);
        if (mThumb == null || mTitle == null || mUploader == null || mCategory == null ||
                mLanguage == null || mPages == null || mSize == null || mPosted == null ||
                mFavoredTimes == null || mRatingText == null || mRating == null || mTorrent == null) {
            return;
        }
        Resources resources = getResources2();
        updateGalleryVersionActionsVisibility();
        if (gd.newVersions != null && mHaveNewVersion != null && resources != null) {
            mHaveNewVersion.setVisibility(View.VISIBLE);
            mHaveNewVersion.setBackground(ResourcesCompat.getDrawable(resources, R.drawable.new_version_style, null));
        } else {
            if (mHaveNewVersion != null) {
                mHaveNewVersion.setVisibility(View.GONE);
            }
        }
        bindCover(gd);

        mTitle.setText(EhUtils.getSuitableTitle(gd));
        mUploader.setText(gd.uploader);
        mCategory.setText(EhUtils.getCategory(gd.category));
        mCategory.setTextColor(EhUtils.getCategoryColor(gd.category));
        updateDownloadText();

        mLanguage.setText(gd.language);
        bindReadProgress(gd);

//        mPages.setText(startPage + "/" + resources.getQuantityString(
//                R.plurals.page_count, gd.pages, gd.pages));
//        mPages.setText(resources.getQuantityString(
//                R.plurals.page_count, gd.pages, gd.pages));
        mSize.setText(gd.size);
        mPosted.setText(GalleryTimeFormatter.format(gd.posted));

        String ratingText = getAllRatingText(gd.rating, gd.ratingCount);
        reserveRatingTextWidth(mRatingText.getPaint().measureText(ratingText));
        mRatingText.setText(ratingText);
        mRating.setRating(gd.rating);

        if (resources != null) {
            mFavoredTimes.setText(resources.getString(R.string.favored_times, gd.favoriteCount));
            updateTorrentMinWidth(resources, gd.torrentCount);
            mTorrent.setText(resources.getString(R.string.torrent_count, gd.torrentCount));
        }

        updateFavoriteDrawable();
        bindArchiverProgress(gd);
        bindTags(gd.tags);
        if (!com.hippo.ehviewer.client.data.GalleryDetailState.sameComments(previous, gd))
            bindComments(gd.comments.comments);
        if (!com.hippo.ehviewer.client.data.GalleryDetailState.samePreviews(previous, gd)) bindPreviews(gd);
    }

    public void bindArchiverProgress(GalleryDetail gd) {
        if (mArchiverDownloadProgress != null) {
            mArchiverDownloadProgress.initThread(gd);
        }
    }

    private boolean isDetailRequestPending() {
        Context context = getEHContext();
        return context != null && ((EhApplication) context.getApplicationContext()).containGlobalStuff(mRequestId);
    }

    /** Reuse the current HTML request for operations whose credentials/URLs it supplies. */
    private boolean awaitDetail(int actionId, Runnable action) {
        if (mGalleryDetail != null) return false;
        mPendingDetailActions.put(actionId, action);
        if (!isDetailRequestPending() && !request()) {
            mPendingDetailActions.remove(actionId);
            return true;
        }
        showTip(R.string.please_wait, LENGTH_SHORT);
        return true;
    }

    private void refreshDetail() {
        mRefreshingCachedDetail = false;
        if (isLocalGallery() || isDetailRequestPending()) return;
        mOfflineGeneration++;
        if (request()) {
            if (mOffline) {
                mDownload.setEnabled(false);
                mDownload.setText(R.string.offline_gallery_refreshing);
                mCommentsText.setText(R.string.offline_gallery_refreshing);
            } else {
                adjustViewVisibility(mGalleryDetail != null ? STATE_REFRESH_CONTENT
                        : getGalleryInfo() != null ? STATE_REFRESH_HEADER : STATE_REFRESH, true);
            }
        }
    }

    private void loadPendingSummary() {
        Context context = getEHContext();
        final long gid = getGid();
        if (context == null || gid <= 0 || mGalleryDetail != null || mOffline) return;
        final String token = getToken();
        final GalleryInfo entry = mGalleryInfo == null ? null : LocalGallerySummary.copy(mGalleryInfo);
        final int generation = ++mPendingSummaryGeneration;
        final Context app = context.getApplicationContext();
        EhApplication.getExecutorService(app).execute(() -> {
            try {
                LocalGallerySummary.Snapshot snapshot = LocalGallerySummary.read(app, gid, token, entry);
                handler.post(() -> {
                    if (generation != mPendingSummaryGeneration || mTitle == null || mGalleryDetail != null
                            || mOffline || getGid() != gid || !TextUtils.equals(getToken(), token)) return;
                    GalleryInfo info = mGalleryInfo == null ? snapshot.info() : LocalGallerySummary.copy(mGalleryInfo);
                    LocalGallerySummary.fillMissing(info, snapshot.info());
                    if (TextUtils.isEmpty(info.title) && TextUtils.isEmpty(info.titleJpn)
                            && TextUtils.isEmpty(info.thumb) && getKnownTags(info).length == 0) return;
                    mGalleryInfo = info;
                    if (mKnownReadProgressGid != gid || mKnownReadProgress == null) {
                        mKnownReadProgressGid = gid;
                        mKnownReadProgress = snapshot.startPage();
                    }
                    mKnownPageCount = info.pages;
                    if (mFavoriteOverride != null) applyFavoriteStatus(mFavoriteOverride);
                    bindViewFirst();
                    adjustViewVisibility(STATE_REFRESH_HEADER, false);
                    if (TextUtils.isEmpty(token) && !TextUtils.isEmpty(info.token) && !isDetailRequestPending()) request();
                });
            } catch (Exception error) {
                android.util.Log.w("GalleryDetailScene", "Local summary unavailable", error);
            }
        });
    }

    /** Reads an imported gallery off the UI thread; it never falls back to the website. */
    private void loadLocalDetail() {
        ++mPendingSummaryGeneration;
        Context context = getEHContext();
        final DownloadInfo source = mLocalSource;
        final LocalGalleryKind kind = LocalGalleryKind.of(source);
        if (context == null || mTip == null || source == null || kind == null) return;
        final Context app = context.getApplicationContext();
        final long gid = source.gid;
        final int generation = ++mOfflineGeneration;
        EhApplication.getExecutorService(context).execute(() -> {
            OfflineGalleryDetail local = null;
            try {
                // A folder sync may have refreshed the entry since this page was opened.
                DownloadInfo current = EhApplication.getDownloadManager(app).getDownloadInfo(gid);
                DownloadInfo info = current != null
                        && TextUtils.equals(current.archiveUri, source.archiveUri) ? current : source;
                local = OfflineGalleryDetail.readLocal(app, info, kind, EhDB.queryGalleryTags(gid));
            } catch (Exception failure) {
                android.util.Log.w("GalleryDetailScene", "Unable to read imported gallery " + gid, failure);
            }
            final OfflineGalleryDetail result = local;
            handler.post(() -> {
                if (generation != mOfflineGeneration || mTip == null || gid != getGid()) return;
                if (result == null) {
                    mTip.setText(R.string.no_local_gallery_files);
                    adjustViewVisibility(STATE_FAILED, true);
                    return;
                }
                mOfflineDetail = result;
                mGalleryInfo = result.info;
                mGalleryDetail = null;
                bindOfflineDetail();
                adjustViewVisibility(STATE_NORMAL, true);
            });
        });
    }

    /** Known list data, shown at once while a folder may still be scanned. */
    private void bindLocalSummary() {
        DownloadInfo source = mLocalSource;
        LocalGalleryKind kind = LocalGalleryKind.of(source);
        if (source == null || kind == null || mTitle == null || mThumb == null) return;
        setOfflineVisibility(true);
        applyLocalVisibility();
        mOfflineNotice.setText(R.string.local_gallery_notice);
        mTitle.setText(EhUtils.getSuitableTitle(source));
        bindLocalKind(kind);
        // Only a final cover may be shown before the shared-element transition captures the thumb:
        // its image transform keeps the matrix computed for that drawable, so a placeholder icon
        // replaced mid-animation would leave the real cover drawn at the icon's scale (cropped).
        Bitmap listCover = kind == LocalGalleryKind.ARCHIVE && source.archiveUri != null
                ? com.hippo.ehviewer.ui.scene.download.part.DownloadAdapter.peekArchiveThumbnail(source.archiveUri)
                : null;
        if (listCover != null) {
            mThumb.load(new android.graphics.drawable.BitmapDrawable(mThumb.getResources(), listCover));
        }
        int pages = Math.max(source.pages, source.total);
        setPagesText(pages > 0 ? formatReadProgress(0, pages) : "");
        mSize.setText(null);
        mLanguage.setText(formatImportTime(source.time));
        mRead.setEnabled(false);
    }

    /** The uploader slot shows the download label; the category tells the kind of import. */
    private void bindLocalKind(LocalGalleryKind kind) {
        if (mUploader == null || mCategory == null) return;
        mUploader.setText(getLocalLabelText());
        mCategory.setText(com.hippo.ehviewer.ui.LocalGalleryLauncher.getCategoryText(kind));
        mCategory.setTextColor(com.hippo.ehviewer.ui.LocalGalleryLauncher.CATEGORY_COLOR);
    }

    /** The label of the list entry now: it can be renamed or moved while this page is open. */
    private String getLocalLabelText() {
        DownloadInfo source = mLocalSource;
        Context context = getEHContext();
        DownloadInfo current = source != null && context != null
                ? EhApplication.getDownloadManager(context).getDownloadInfo(source.gid) : null;
        String label = current != null && TextUtils.equals(current.archiveUri, source.archiveUri)
                ? current.label : source != null ? source.label : null;
        return TextUtils.isEmpty(label) ? getString(R.string.default_download_label_name) : label;
    }

    private void bindLocalLabel() {
        if (isLocalGallery() && mUploader != null) mUploader.setText(getLocalLabelText());
    }

    private void bindLocalFallbackCover(LocalGalleryKind kind, @Nullable String archiveUri) {
        if (mThumb == null) return;
        Bitmap archiveCover = kind == LocalGalleryKind.ARCHIVE && archiveUri != null
                ? com.hippo.ehviewer.ui.scene.download.part.DownloadAdapter.peekArchiveThumbnail(archiveUri)
                : null;
        if (archiveCover != null) {
            mThumb.load(new android.graphics.drawable.BitmapDrawable(mThumb.getResources(), archiveCover));
        } else {
            mThumb.load(kind == LocalGalleryKind.ARCHIVE
                    ? R.drawable.v_archive_hh_primary_x48 : R.drawable.v_folders_import_dark_x24);
        }
    }

    private static String formatImportTime(long time) {
        return time <= 0 ? "" : new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                .format(new Date(time));
    }

    /**
     * Hides everything that needs the website page, and the previews, which local pages never
     * offer. The action row keeps the actions that work from the title, tags and cover alone.
     */
    private void applyLocalVisibility() {
        // Tags are hidden until the read shows some (bindOfflineDetail).
        for (View view : new View[]{mDownload, mRatingGroup, mRangeDownload, mFavoredTimes, mTags,
                mComments, mCommentsText, mPreviews, mHaveNewVersion, mArchiverDownloadProgress}) {
            if (view != null) view.setVisibility(View.GONE);
        }
        for (View view : new View[]{mActions, mWatchLater, mSimilar, mArtist, mSearchCover}) {
            if (view != null) view.setVisibility(View.VISIBLE);
        }
        // A single information row: import time, progress, size. It opens nothing more.
        if (mPosted != null && mPosted.getParent() instanceof View secondRow) {
            secondRow.setVisibility(View.GONE);
        }
        if (mInfo != null) {
            View more = mInfo.findViewById(R.id.info_more_indicator);
            if (more != null) more.setVisibility(View.GONE);
            mInfo.setClickable(false);
        }
        if (mUpdateActionGroup != null && mUpdateGallery != null && mGalleryHistory != null) {
            setGalleryVersionActionVisibility(false, false);
        }
        if (mPreviewPullLayout != null) mPreviewPullLayout.reset();
    }

    /** Source location, availability and whether the entry is still in the download list. */
    private void bindLocalState() {
        OfflineGalleryDetail local = mOfflineDetail;
        Context context = getEHContext();
        if (local == null || !local.isLocalGallery() || context == null
                || mOfflineNotice == null || mRead == null) return;
        boolean removed = mDownloadState == DownloadInfo.STATE_INVALID;
        StringBuilder notice = new StringBuilder(getString(R.string.local_gallery_notice));
        String location = formatLocalSource(context, local);
        if (!TextUtils.isEmpty(location)) notice.append("\n\n").append(location);
        if (removed) notice.append('\n').append(getString(R.string.local_gallery_removed));
        else if (!local.sourceAvailable) notice.append('\n').append(getString(R.string.local_gallery_source_unavailable));
        mOfflineNotice.setText(notice);
        mOfflineNotice.setVisibility(View.VISIBLE);
        mRead.setEnabled(local.sourceAvailable && !removed);
        if (mQuickActions != null) mQuickActions.sync();
    }

    @Nullable
    static String formatLocalSource(Context context, OfflineGalleryDetail local) {
        Uri uri = local.sourceUri;
        if (uri == null) return null;
        String base = null;
        if (local.localKind == LocalGalleryKind.FOLDER && "content".equals(uri.getScheme())) {
            try {
                base = getLocalGalleryPath(context, DocumentsContract.buildDocumentUriUsingTree(
                        uri, DocumentsContract.getTreeDocumentId(uri)));
            } catch (RuntimeException ignored) {
                // Not a tree: show the stored address.
            }
        } else {
            base = getLocalGalleryPath(context, uri);
        }
        if (TextUtils.isEmpty(base)) base = uri.toString();
        String relative = local.sourceRelativePath;
        return TextUtils.isEmpty(relative) ? base : base + "/" + relative;
    }

    private void refreshLocalProgress() {
        OfflineGalleryDetail local = mOfflineDetail;
        Context context = getEHContext();
        if (local == null || !local.isLocalGallery() || context == null) return;
        final long gid = local.info.gid;
        final int pages = local.info.pages;
        final LocalGalleryKind kind = local.localKind;
        final int generation = mOfflineGeneration;
        final Context app = context.getApplicationContext();
        EhApplication.getExecutorService(context).execute(() -> {
            int page = kind == LocalGalleryKind.ALBUM ? SpiderQueen.findStartPage(app, gid)
                    : com.hippo.ehviewer.gallery.ImportedGalleryProgress.getStartPage(app, gid);
            handler.post(() -> {
                if (generation != mOfflineGeneration || mOfflineDetail != local || mPages == null) return;
                mKnownReadProgressGid = gid;
                mKnownReadProgress = page;
                if (pages > 0) setPagesText(formatReadProgress(page, pages));
            });
        });
    }

    /** Disk and database work stays off the UI thread; stale results cannot replace an online success. */
    private void loadOfflineDetail(@Nullable Exception error) {
        if (isLocalGallery()) {
            loadLocalDetail();
            return;
        }
        ++mPendingSummaryGeneration;
        Context context = getEHContext();
        if (context == null || mTip == null) return;
        if (error != null) mOfflineError = ExceptionUtils.getReadableString(error);
        final long gid = getGid();
        final String token = getToken();
        final GalleryInfo passedInfo = getGalleryInfo();
        final int generation = ++mOfflineGeneration;
        EhApplication.getExecutorService(context).execute(() -> {
            OfflineGalleryDetail local = null;
            try {
                GalleryInfo source = EhApplication.getDownloadManager(context).getDownloadInfo(gid);
                if (source == null) source = passedInfo;
                if (source == null) source = EhDB.getHistoryInfo(gid);
                if (source == null) source = EhDB.searchLocalFavorites(gid);
                if (source == null) {
                    source = new GalleryInfo();
                    source.gid = gid;
                    source.token = token;
                }
                local = OfflineGalleryDetail.read(source, EhDB.queryGalleryTags(gid),
                        SpiderDen.getExistingGalleryDownloadDir(source));
            } catch (Exception failure) {
                android.util.Log.w("GalleryDetailScene", "Unable to read local gallery " + gid, failure);
            }
            final OfflineGalleryDetail result = local;
            handler.post(() -> {
                if (generation != mOfflineGeneration || mTip == null || gid != getGid()) return;
                if (result == null) {
                    if (error != null) mTip.setText(ExceptionUtils.getReadableString(error));
                    else mTip.setText(R.string.error_cannot_find_gallery);
                    mOffline = false;
                    adjustViewVisibility(STATE_FAILED, true);
                    return;
                }
                mOffline = true;
                mOfflineDetail = result;
                mGalleryInfo = result.info;
                mGalleryDetail = null;
                if (mGalleryVersionLookup != null) {
                    mGalleryVersionLookup.cancel();
                    mGalleryVersionLookup = null;
                }
                bindOfflineDetail();
                adjustViewVisibility(STATE_NORMAL, true);
            });
        });
    }

    private void setOfflineVisibility(boolean offline) {
        mRatingText.setContentDescription(null);
        mTorrent.setContentDescription(null);
        setDetailActionsEnabled(true);
        GalleryInfo rangeInfo = getGalleryInfo();
        if (mRangeDownload != null) mRangeDownload.setVisibility(getGid() > 0
                && rangeInfo != null && !TextUtils.isEmpty(rangeInfo.token) ? View.VISIBLE : View.GONE);
        // An entry opens the online detail again, so it needs the gallery token.
        if (mWatchLater != null) mWatchLater.setVisibility(getGid() > 0
                && rangeInfo != null && !TextUtils.isEmpty(rangeInfo.token) ? View.VISIBLE : View.GONE);
        for (View action : new View[]{mHeartGroup, mShare, mTorrent, mArchiver, mHaH, mSearchCover,
                mViewUpdates}) {
            if (action != null) action.setVisibility(offline ? View.GONE : View.VISIBLE);
        }
        updateLocalActionsVisibility();
        mRatingGroup.setVisibility(Settings.getShowGalleryRating() ? View.VISIBLE : View.INVISIBLE);
        mRatingGroup.setEnabled(!offline);
        mOfflineNotice.setVisibility(offline ? View.VISIBLE : View.GONE);
        mComments.setVisibility(offline || Settings.getShowGalleryComment() ? View.VISIBLE : View.GONE);
        if (offline) mCommentsText.setVisibility(View.VISIBLE);
        mFavoredTimes.setVisibility(offline ? View.GONE : View.VISIBLE);
        mDownload.setEnabled(true);
        mRead.setEnabled(true);
        mNoTags.setText(R.string.no_tags);
        if (offline) {
            mHaveNewVersion.setVisibility(View.GONE);
            mArchiverDownloadProgress.setVisibility(View.GONE);
            setGalleryVersionActionVisibility(false, false);
        }
    }

    @SuppressLint("SetTextI18n")
    private void bindOfflineDetail() {
        if (mOfflineDetail == null || mThumb == null) return;
        cancelPreviewLoads();
        ++mReadProgressGeneration;
        OfflineGalleryDetail local = mOfflineDetail;
        GalleryDetail info = local.info;
        setOfflineVisibility(true);
        mTitle.setText(EhUtils.getSuitableTitle(info));
        mUploader.setText(info.uploader);
        mCategory.setText(EhUtils.getCategory(info.category));
        mCategory.setTextColor(EhUtils.getCategoryColor(info.category));
        String coverUrl = local.cover != null ? local.cover.getUri().toString() : info.thumb;
        if (!mThumb.hasImage() || mCoverGid != info.gid || !TextUtils.equals(mCoverUrl, coverUrl)) {
            mThumb.unload();
            if (local.cover != null) {
                LocalImageLoader.load(mThumb, local.cover);
            } else if (local.isLocalGallery()) {
                // An imported gallery's thumb is a file, a marker or nothing: never a URL.
                bindLocalFallbackCover(local.localKind,
                        mLocalSource != null ? mLocalSource.archiveUri : null);
            }
            else mThumb.load(EhCacheKeyFactory.getThumbKey(info.gid), info.thumb, false);
            mCoverGid = info.gid;
            mCoverUrl = coverUrl;
        }
        mKnownReadProgressGid = info.gid;
        mKnownReadProgress = local.startPage;
        mKnownPageCount = info.pages;
        mLanguage.setText(info.language);
        mPosted.setText(GalleryTimeFormatter.format(info.posted));
        setPagesText(info.pages > 0 ? (local.startPage > 0 ? local.startPage + 1 : 0) + "/" + info.pages + "P"
                : local.previews.isEmpty() ? "" : getString(R.string.offline_gallery_local_pages, local.previews.size()));
        info.size = local.imageBytes > 0 ? getString(R.string.offline_gallery_local_size,
                android.text.format.Formatter.formatFileSize(getEHContext(), local.imageBytes)) : null;
        mSize.setText(info.size);
        boolean hasRating = Float.isFinite(info.rating) && info.rating >= 0 && info.rating <= 5;
        String ratingText = hasRating ? getString(R.string.rating_text_without_count,
                getRatingText(info.rating, getResources()), info.rating) : "";
        reserveRatingTextWidth(mRatingText.getPaint().measureText(ratingText));
        mRatingText.setText(ratingText);
        mRating.setRating(hasRating ? info.rating : 0);
        mOfflineNotice.setText(getString(R.string.offline_gallery_notice)
                + (TextUtils.isEmpty(mOfflineError) ? "" : "\n\n" + mOfflineError));
        mOfflineNotice.setClickable(local.isLocalGallery() || !TextUtils.isEmpty(mOfflineError));
        updateDownloadText();
        mRead.setEnabled(local.sourceAvailable);
        bindTags(info.tags);
        if (info.tags.length == 0) mNoTags.setText(R.string.offline_gallery_no_tags);
        bindComments(null);
        mCommentsText.setText(R.string.offline_gallery_refresh);
        mGridLayout.removeAllViews();
        if (local.isLocalGallery()) {
            // Local galleries offer no previews: no grid, no thumbnail decoding.
            bindLocalKind(local.localKind);
            // Plain values: the single row shows import time, progress and size.
            mLanguage.setText(formatImportTime(local.importTime));
            mSize.setText(local.imageBytes > 0 ? android.text.format.Formatter.formatFileSize(
                    getEHContext(), local.imageBytes) : null);
            applyLocalVisibility();
            // Tags are only saved from website responses, which imports never get: the section
            // stays hidden unless some exist.
            mTags.setVisibility(info.tags.length == 0 ? View.GONE : View.VISIBLE);
            bindLocalState();
            return;
        }
        mGridLayout.setColumnSize(getResources().getDimensionPixelOffset(
                Settings.getThumbSizeResId(Settings.getPreviewThumbSize())));
        mGridLayout.setPortraitSpanCount(Settings.getThumbPortraitColumns(Settings.getPreviewThumbSize()));
        mGridLayout.setStrategy(SimpleGridAutoSpanLayout.STRATEGY_SUITABLE_SIZE);
        int count = Math.min(27, local.previews.size());
        for (int i = 0; i < count; i++) {
            GalleryPreview preview = local.previews.get(i);
            View view = getLayoutInflater2().inflate(R.layout.item_gallery_preview, mGridLayout, false);
            LoadImageView image = view.findViewById(R.id.image);
            image.setTag(R.id.index, preview.getPosition());
            image.setOnClickListener(this);
            mThumbnailPreview.bind(image);
            ((TextView) view.findViewById(R.id.text)).setText(Integer.toString(preview.getPosition() + 1));
            mGridLayout.addView(view);
            preview.load(image);
        }
        mPreviewText.setText(count == 0 ? R.string.offline_gallery_no_images : R.string.offline_gallery_previews);
        if (isDetailRequestPending()) {
            mDownload.setEnabled(false);
            mDownload.setText(R.string.offline_gallery_refreshing);
            mCommentsText.setText(R.string.offline_gallery_refreshing);
        }
    }

    private GalleryDetail getDisplayDetail() {
        return mOffline && mOfflineDetail != null ? mOfflineDetail.info : mGalleryDetail;
    }

    private GalleryInfo getDisplayInfo() {
        GalleryDetail detail = getDisplayDetail();
        return detail != null ? detail : getGalleryInfo();
    }

    private GalleryTagGroup[] getDisplayTags() {
        GalleryDetail detail = getDisplayDetail();
        if (detail != null && detail.tags != null) return detail.tags;
        return OfflineGalleryDetail.tags(null, getKnownTags(mGalleryInfo));
    }

    private static String[] getKnownTags(@Nullable GalleryInfo info) {
        List<String> tags = new ArrayList<>();
        if (info != null) {
            if (info.simpleTags != null) java.util.Collections.addAll(tags, info.simpleTags);
            if (info.tgList != null) tags.addAll(info.tgList);
        }
        return tags.toArray(new String[0]);
    }

    private void bindReadProgress(GalleryInfo info) {
        final long gid = info.gid;
        final int pages = info.pages > 0 ? info.pages
                : mGalleryDetail == null && mKnownReadProgressGid == gid ? mKnownPageCount : 0;
        if (pages <= 0) {
            setPagesText("");
            return;
        }
        Integer cached = SpiderQueen.peekStartPage(gid);
        if (cached != null) {
            mKnownReadProgressGid = gid;
            mKnownReadProgress = cached;
        } else if (mKnownReadProgressGid == gid) {
            cached = mKnownReadProgress;
        }
        if (mKnownReadProgressGid == gid) mKnownPageCount = pages;
        setPagesText(formatReadProgress(cached == null ? 0 : cached, pages));
        // List-prefetched progress is authoritative for the initial display. Do not query for placeholders.
        if (mGalleryDetail == null || cached != null || mReadProgressLookupGid == gid) return;
        final int generation = ++mReadProgressGeneration;
        mReadProgressLookupGid = gid;
        if (mContext == null) {
            mContext = getEHContext();
            if (mContext == null) {
                return;
            }
        }
        if (executorService == null) {
            executorService = EhApplication.getExecutorService(mContext);
        }

        final Context context = mContext.getApplicationContext();
        executorService.submit(() -> {
            int startPage = SpiderQueen.findStartPage(context, gid);
            handler.post(() -> {
                if (mPages != null && generation == mReadProgressGeneration && gid == getGid()) {
                    mReadProgressLookupGid = -1L;
                    mKnownReadProgressGid = gid;
                    mKnownReadProgress = startPage;
                    GalleryInfo current = getGalleryInfo();
                    setPagesText(formatReadProgress(startPage, current != null ? current.pages : pages));
                }
            });
        });
    }

    /** Sets the page count and read progress, also on the quick actions drawer's bottom bar. */
    private void setPagesText(CharSequence text) {
        if (mPages == null) return;
        mPages.setText(text);
        if (mQuickActions != null) mQuickActions.syncReadProgress();
    }

    private static String formatReadProgress(int startPage, int pages) {
        return (startPage > 0 ? Math.min((long) startPage + 1, pages) : 0) + "/" + pages + "P";
    }

    @SuppressWarnings("deprecation")
    private void bindTags(GalleryTagGroup[] tagGroups) {
        Context context = getEHContext();
        LayoutInflater inflater = getLayoutInflater2();
        Resources resources = getResources2();
        if (null == context || null == resources || null == mTags || null == mNoTags) {
            return;
        }

        ehTags = Settings.getShowTagTranslations() ? EhTagDatabase.getInstance(context) : null;
        List<String> signature = new ArrayList<>();
        if (tagGroups != null) for (GalleryTagGroup group : tagGroups) {
            signature.add("group:" + group.groupName);
            for (int i = 0; i < group.size(); i++) signature.add("tag:" + group.getTagAt(i));
        }
        mTags.setVisibility(View.VISIBLE);
        if (signature.equals(mBoundTagSignature) && ehTags == mBoundTagDatabase) return;
        mBoundTagSignature = signature;
        mBoundTagDatabase = ehTags;
        mNoTags.setVisibility(signature.isEmpty() ? View.VISIBLE : View.GONE);

        int colorTag = AttrResources.getAttrColor(context, R.attr.tagBackgroundColor);
        int colorName = AttrResources.getAttrColor(context, R.attr.tagGroupBackgroundColor);
        Map<String, LinearLayout> rows = new HashMap<>();
        for (int i = 1; i < mTags.getChildCount(); i++) {
            LinearLayout row = (LinearLayout) mTags.getChildAt(i);
            rows.put((String) row.getTag(), row);
        }
        int rowPosition = 1;
        if (tagGroups != null) for (GalleryTagGroup tg : tagGroups) {
            LinearLayout ll = rows.remove(tg.groupName);
            if (ll == null) {
                ll = (LinearLayout) inflater.inflate(R.layout.gallery_tag_group, mTags, false);
                ll.setTag(tg.groupName);
                TextView name = (TextView) inflater.inflate(R.layout.item_gallery_tag, ll, false);
                name.setBackgroundDrawable(new RoundSideRectDrawable(colorName));
                ll.addView(name);
                ll.addView(new AutoWrapLayout(context), ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            placeChild(mTags, ll, rowPosition++);
            TextView tgName = (TextView) ll.getChildAt(0);
            String readableTagName = ehTags == null ? null : ehTags.getTranslation("n:" + tg.groupName);
            setTagText(tgName, readableTagName != null ? readableTagName : tg.groupName);

            String prefix = EhTagDatabase.namespaceToPrefix(tg.groupName);
            if (prefix == null) prefix = "";
            AutoWrapLayout awl = (AutoWrapLayout) ll.getChildAt(1);
            Map<String, TextView> tags = new HashMap<>();
            for (int i = 0; i < awl.getChildCount(); i++) {
                TextView tag = (TextView) awl.getChildAt(i);
                tags.put((String) tag.getTag(R.id.tag), tag);
            }
            for (int j = 0, z = tg.size(); j < z; j++) {
                String tagStr = tg.getTagAt(j);
                String key = tg.groupName + ":" + tagStr;
                TextView tag = tags.remove(key);
                if (tag == null) {
                    tag = (TextView) inflater.inflate(R.layout.item_gallery_tag, awl, false);
                    tag.setBackgroundDrawable(new RoundSideRectDrawable(colorTag));
                    tag.setTag(R.id.tag, key);
                    tag.setOnClickListener(this);
                    tag.setOnLongClickListener(this);
                }
                placeChild(awl, tag, j);
                String readableTag = ehTags == null ? null : ehTags.getTranslation(prefix + tagStr);
                setTagText(tag, readableTag != null ? readableTag : tagStr);
            }
            for (TextView removed : tags.values()) awl.removeView(removed);
        }
        for (LinearLayout removed : rows.values()) mTags.removeView(removed);
    }

    private static void placeChild(ViewGroup parent, View child, int index) {
        if (child.getParent() == parent) {
            if (parent.indexOfChild(child) == index) return;
            parent.removeView(child);
        }
        parent.addView(child, index);
    }

    private static void setTagText(TextView view, String text) {
        if (!TextUtils.equals(view.getText(), text)) view.setText(text);
    }

    private void bindComments(GalleryComment[] comments) {
        Context context = getEHContext();
        LayoutInflater inflater = getLayoutInflater2();
        if (null == context || null == mComments || null == mCommentsText) {
            return;
        }

        // Keep the empty/offline message and the shared more indicator at the end.
        mComments.removeViews(0, mComments.getChildCount() - 2);

        final int maxShowCount = 2;
        boolean hasComments = comments != null && comments.length > 0;
        boolean hasMore = hasComments && comments.length > maxShowCount;
        View more = mComments.findViewById(R.id.comments_more);
        more.setVisibility(hasMore ? View.VISIBLE : View.GONE);
        more.setContentDescription(context.getString(R.string.more_comment));
        mCommentsText.setVisibility(hasComments ? View.GONE : View.VISIBLE);

        Resources resources = context.getResources();
        LinearLayout.LayoutParams moreParams = (LinearLayout.LayoutParams) more.getLayoutParams();
        moreParams.topMargin = resources.getDimensionPixelSize(R.dimen.gallery_detail_comments_more_spacing);
        int padding = resources.getDimensionPixelSize(R.dimen.gallery_detail_comments_padding_vertical);
        mComments.setPadding(mComments.getPaddingLeft(), padding, mComments.getPaddingRight(),
                hasMore ? 0 : padding);
        if (!hasComments) {
            mCommentsText.setText(R.string.no_comments);
            return;
        }

        int length = Math.min(maxShowCount, comments.length);
        int commentSpacing = resources.getDimensionPixelSize(R.dimen.gallery_detail_comment_spacing);
        for (int i = 0; i < length; i++) {
            GalleryComment comment = comments[i];
            View v = inflater.inflate(R.layout.item_gallery_comment, mComments, false);
            // Let the section own vertical spacing; keep the full comments page's item layout intact.
            v.setPadding(v.getPaddingLeft(), 0, v.getPaddingRight(), 0);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
            lp.topMargin = i == 0 ? 0 : commentSpacing;
            mComments.addView(v, i);
            TextView user = v.findViewById(R.id.user);
            user.setText(comment.user);
            TextView time = v.findViewById(R.id.time);
            time.setText(ReadableTime.getTimeAgo(comment.time));
            ObservedTextView c = v.findViewById(R.id.comment);
            c.setMaxLines(5);
            c.setText(Html.fromHtml(comment.comment,
                    new URLImageGetter(c, EhApplication.getConaco(context)), null));
        }
    }

    @SuppressLint("SetTextI18n")
    private void bindPreviews(GalleryDetail gd) {
        cancelPreviewLoads();
        LayoutInflater inflater = getLayoutInflater2();
        Resources resources = getResources2();
        if (null == resources || null == mGridLayout || null == mPreviewText) {
            return;
        }

        final SimpleGridAutoSpanLayout grid = mGridLayout;
        final int generation = mPreviewGeneration;
        grid.removeAllViews();
        PreviewSet previewSet = gd.previewSet;


        int columnWidth = resources.getDimensionPixelOffset(
                Settings.getThumbSizeResId(Settings.getPreviewThumbSize()));
        mGridLayout.setColumnSize(columnWidth);
        mGridLayout.setPortraitSpanCount(Settings.getThumbPortraitColumns(Settings.getPreviewThumbSize()));
        mGridLayout.setStrategy(SimpleGridAutoSpanLayout.STRATEGY_SUITABLE_SIZE);

        // 限制初始显示的预览数量，避免创建过多视图导致滚动卡顿
        // 只显示前27个预览（约3-4行，每行约6-9个），其余通过点击"查看更多"跳转
        final int totalSize = previewSet != null ? previewSet.size() : 0;
//        final int maxDisplayCount = 40; // 限制显示数量
//        final int displayCount = Math.min(totalSize, maxDisplayCount);
        final long gid = gd.gid;

        if (gd.previewPages <= 0 || totalSize == 0) {
            mPreviewText.setText(R.string.no_previews);
            return;
        } else if (gd.previewPages == 1 ) {
            mPreviewText.setText(R.string.no_more_previews);
        } else {
            mPreviewText.setText(resources.getString(R.string.gallery_detail_preview_count,
                    resources.getString(R.string.more_previews), totalSize, gd.pages));
        }

        // 只创建限制数量的视图，大幅减少视图数量以提升滚动性能
        for (int i = 0; i < totalSize; i++) {
            View view = inflater.inflate(R.layout.item_gallery_preview, mGridLayout, false);
            LoadImageView image = view.findViewById(R.id.image);
            image.setTag(R.id.index, i);
            image.setOnClickListener(this);
            mThumbnailPreview.bind(image);
            TextView text = view.findViewById(R.id.text);
            text.setText(Integer.toString(previewSet.getPosition(i) + 1));
            mGridLayout.addView(view);
        }

        // 分批加载图片：优先加载前12个（约前2行，通常可见），延迟加载后面的
        // 这样可以减少初始加载压力，提升滚动性能
        final int immediateLoadCount = 12; // 立即加载的数量

        for (int i = 0; i < totalSize; i++) {
            View view = mGridLayout.getChildAt(i);
            if (view == null) {
                continue;
            }

            LoadImageView image = view.findViewById(R.id.image);
            if (image == null) {
                continue;
            }

            final int index = i;

            int delay = i < immediateLoadCount ? 0 : Math.min((i - immediateLoadCount) * 50, 500);
            handler.postAtTime(() -> {
                if (generation == mPreviewGeneration && mGridLayout == grid
                        && view.getParent() == grid) {
                    previewSet.load(image, gid, index);
                }
            }, mPreviewLoadToken, SystemClock.uptimeMillis() + delay);
        }
    }

    private void cancelPreviewLoads() {
        ++mPreviewGeneration;
        handler.removeCallbacksAndMessages(mPreviewLoadToken);
    }

    private static String getRatingText(float rating, Resources resources) {
        int resId;
        switch (Math.round(rating * 2)) {
            case 0:
                resId = R.string.rating0;
                break;
            case 1:
                resId = R.string.rating1;
                break;
            case 2:
                resId = R.string.rating2;
                break;
            case 3:
                resId = R.string.rating3;
                break;
            case 4:
                resId = R.string.rating4;
                break;
            case 5:
                resId = R.string.rating5;
                break;
            case 6:
                resId = R.string.rating6;
                break;
            case 7:
                resId = R.string.rating7;
                break;
            case 8:
                resId = R.string.rating8;
                break;
            case 9:
                resId = R.string.rating9;
                break;
            case 10:
                resId = R.string.rating10;
                break;
            default:
                resId = R.string.rating_none;
                break;
        }

        return resources.getString(resId);
    }

    private String getAllRatingText(float rating, int ratingCount) {
        Resources resources = getResources2();
        assert resources != null;
        AssertUtils.assertNotNull(resources);
        return resources.getString(R.string.rating_text, getRatingText(rating, resources), rating, ratingCount);
    }

    private void setTransitionName() {
        long gid = getGid();

        if (gid != -1 && mThumb != null &&
                mTitle != null && mUploader != null && mCategory != null) {
            ViewCompat.setTransitionName(mThumb, TransitionNameFactory.getThumbTransitionName(gid));
            ViewCompat.setTransitionName(mTitle, TransitionNameFactory.getTitleTransitionName(gid));
            ViewCompat.setTransitionName(mUploader, TransitionNameFactory.getUploaderTransitionName(gid));
            ViewCompat.setTransitionName(mCategory, TransitionNameFactory.getCategoryTransitionName(gid));
        }
    }

    @SuppressLint("NonConstantResourceId")
    private void ensurePopMenu() {
        if (mPopupMenu != null || mOtherActions == null) {
            return;
        }

        Context context = getEHContext();
        AssertUtils.assertNotNull(context);
        PopupMenu popup = new PopupMenu(context, mOtherActions, Gravity.TOP);
        mPopupMenu = popup;
        popup.getMenuInflater().inflate(R.menu.scene_gallery_detail, popup.getMenu());
        popup.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case R.id.action_open_in_other_app:
                    String url = getGalleryDetailUrl();
                    Activity activity = getActivity2();
                    if (null != url && null != activity) {
                        UrlOpener.openUrl(activity, url, false);
                    }
                    break;
                case R.id.action_refresh:
                    refreshDetail();
                    break;
                case R.id.action_open_local_gallery_image:
                    handleLocalGalleryAction(LOCAL_ACTION_OPEN_IMAGE);
                    break;
                case R.id.action_copy_local_gallery_path:
                    handleLocalGalleryAction(LOCAL_ACTION_COPY_PATH);
                    break;
                case R.id.action_view_local_gallery_size:
                    handleLocalGalleryAction(LOCAL_ACTION_VIEW_SIZE);
                    break;
                case R.id.action_enhance_local_gallery:
                    processLocalGallery(true);
                    break;
                case R.id.action_translate_local_gallery:
                    processLocalGallery(false);
                    break;
            }
            return true;
        });
        updateLocalActionsVisibility();
    }

    @Nullable
    private static String getArtist(GalleryTagGroup[] tagGroups) {
        if (null == tagGroups) {
            return null;
        }
        for (GalleryTagGroup tagGroup : tagGroups) {
            if ("artist".equals(tagGroup.groupName) && tagGroup.size() > 0) {
                return tagGroup.getTagAt(0);
            }
        }
        return null;
    }

    private void showArtistGalleryList() {
        GalleryInfo gd = getDisplayInfo();
        if (null == gd) {
            return;
        }

        String tagKeyword = GalleryTagSearchKeywordResolver.resolveArtistActionTag(getDisplayTags());
        if (null != tagKeyword) {
            ListUrlBuilder lub = new ListUrlBuilder();
            lub.setMode(ListUrlBuilder.MODE_TAG);
            lub.setKeyword(tagKeyword);
            GalleryListScene.startScene(this, lub);
            return;
        }

        String keyword = GalleryTitleKeywordExtractor.extractArtistKeyword(gd.title);
        if (null != keyword) {
            ListUrlBuilder lub = new ListUrlBuilder();
            lub.setMode(ListUrlBuilder.MODE_NORMAL);
            lub.setKeyword(keyword);
            GalleryListScene.startScene(this, lub);
            return;
        }

        String uploader = gd.uploader != null ? gd.uploader.trim() : null;
        if (!TextUtils.isEmpty(uploader)) {
            ListUrlBuilder lub = new ListUrlBuilder();
            lub.setMode(ListUrlBuilder.MODE_NORMAL);
            lub.setKeyword("uploader:\"" + uploader.replace("\"", "\\\"") + "\"");
            GalleryListScene.startScene(this, lub);
        }
    }

    /** Selectable entry shown at the top of the Artist long-press dialog. */
    private static final class ArtistShortcut {
        final String label;
        final String value;
        /** Search used when this is the only selected chip (keeps the Artist button's behavior). */
        final int mode;
        final String keyword;
        /** Term used when combined with other selections in a normal search. */
        final String combinedTerm;

        ArtistShortcut(String label, String value, int mode, String keyword,
                String combinedTerm) {
            this.label = label;
            this.value = value;
            this.mode = mode;
            this.keyword = keyword;
            this.combinedTerm = combinedTerm;
        }
    }

    @Nullable
    private static String findFirstTag(GalleryTagGroup[] tagGroups, String... namespaces) {
        if (tagGroups == null) {
            return null;
        }
        for (String namespace : namespaces) {
            for (GalleryTagGroup tagGroup : tagGroups) {
                if (tagGroup != null && namespace.equalsIgnoreCase(tagGroup.groupName)
                        && tagGroup.size() > 0) {
                    return tagGroup.getTagAt(0);
                }
            }
        }
        return null;
    }

    private List<ArtistShortcut> buildArtistShortcuts(Context context, GalleryInfo gd) {
        List<ArtistShortcut> shortcuts = new ArrayList<>();
        GalleryTagGroup[] tags = getDisplayTags();

        String artist = findFirstTag(tags, "artist");
        if (!TextUtils.isEmpty(artist)) {
            shortcuts.add(new ArtistShortcut(context.getString(R.string.gallery_artist),
                    artist, ListUrlBuilder.MODE_TAG, "artist:" + artist,
                    "artist:\"" + artist + "$\""));
        }

        String coser = findFirstTag(tags, "cosplayer", "coser");
        if (!TextUtils.isEmpty(coser)) {
            shortcuts.add(new ArtistShortcut(context.getString(R.string.artist_shortcut_coser),
                    coser, ListUrlBuilder.MODE_TAG, "cosplayer:" + coser,
                    "cosplayer:\"" + coser + "$\""));
        }

        String titleKeyword = GalleryTitleKeywordExtractor.extractArtistKeyword(gd.title);
        if (titleKeyword != null && !titleKeyword.trim().isEmpty()) {
            shortcuts.add(new ArtistShortcut(context.getString(R.string.artist_shortcut_title),
                    titleKeyword.trim(), ListUrlBuilder.MODE_NORMAL, titleKeyword,
                    buildTitleKeywordSearchQuery(titleKeyword.trim())));
        }

        String uploader = gd.uploader != null ? gd.uploader.trim() : null;
        if (!TextUtils.isEmpty(uploader)) {
            String uploaderTerm = "uploader:\"" + uploader.replace("\"", "\\\"") + "\"";
            shortcuts.add(new ArtistShortcut(context.getString(R.string.key_uploader),
                    uploader, ListUrlBuilder.MODE_NORMAL, uploaderTerm, uploaderTerm));
        }
        return shortcuts;
    }

    private static List<Chip> addArtistShortcutRows(ViewGroup container,
            List<ArtistShortcut> shortcuts) {
        Context context = container.getContext();
        LayoutInflater inflater = LayoutInflater.from(context);
        int firstRowSpacing = LayoutUtils.dp2pix(context, 2);
        int rowSpacing = LayoutUtils.dp2pix(context, 8);
        List<Chip> chips = new ArrayList<>();
        for (ArtistShortcut shortcut : shortcuts) {
            View row = inflater.inflate(R.layout.item_artist_shortcut_row, container, false);
            ((ViewGroup.MarginLayoutParams) row.getLayoutParams()).topMargin =
                    container.getChildCount() == 0 ? firstRowSpacing : rowSpacing;
            ((TextView) row.findViewById(R.id.artist_shortcut_label)).setText(shortcut.label);
            Chip chip = row.findViewById(R.id.artist_shortcut_value);
            chip.setText(shortcut.value);
            chip.setTag(shortcut);
            chips.add(chip);
            container.addView(row);
        }
        return chips;
    }

    private static List<ArtistShortcut> getCheckedShortcuts(List<Chip> chips) {
        List<ArtistShortcut> checked = new ArrayList<>();
        for (Chip chip : chips) {
            if (chip.isChecked()) {
                checked.add((ArtistShortcut) chip.getTag());
            }
        }
        return checked;
    }

    private void showTitleKeywordSearchDialog(boolean withArtistShortcuts) {
        Context context = getEHContext();
        GalleryInfo galleryDetail = getDisplayInfo();
        if (context == null || galleryDetail == null) {
            return;
        }

        List<GalleryTitleKeywordExtractor.SearchToken> candidates =
                GalleryTitleKeywordExtractor.extractSearchTokens(galleryDetail.title);
        List<GalleryTitleKeywordExtractor.SearchToken> japaneseCandidates =
                GalleryTitleKeywordExtractor.extractSearchTokens(galleryDetail.titleJpn);
        List<ArtistShortcut> shortcuts = withArtistShortcuts
                ? buildArtistShortcuts(context, galleryDetail) : new ArrayList<>();
        boolean hasTitleCandidates = !candidates.isEmpty() || !japaneseCandidates.isEmpty();
        if (!hasTitleCandidates && shortcuts.isEmpty()) {
            showTip(R.string.title_keyword_search_empty, LENGTH_SHORT);
            return;
        }

        View content = LayoutInflater.from(context)
                .inflate(R.layout.dialog_title_keyword_selection, null);
        // Cap the content height; anything taller scrolls inside the dialog.
        int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
        ((MaxSizeContainer) content).setMaxHeight(Math.min(
                (int) (screenHeight * 0.55f), LayoutUtils.dp2pix(context, 480)));

        ViewGroup shortcutSection = content.findViewById(R.id.artist_shortcut_section);
        List<Chip> shortcutChips = addArtistShortcutRows(shortcutSection, shortcuts);
        shortcutSection.setVisibility(shortcuts.isEmpty() ? View.GONE : View.VISIBLE);
        content.findViewById(R.id.artist_shortcut_divider).setVisibility(
                shortcuts.isEmpty() || !hasTitleCandidates ? View.GONE : View.VISIBLE);

        ChipGroup chipGroup = content.findViewById(R.id.title_keyword_group);
        ChipGroup japaneseChipGroup = content.findViewById(R.id.title_keyword_jpn_group);
        chipGroup.setTag(galleryDetail.title);
        japaneseChipGroup.setTag(galleryDetail.titleJpn);
        addTitleKeywordChips(chipGroup, candidates);
        addTitleKeywordChips(japaneseChipGroup, japaneseCandidates);
        content.findViewById(R.id.title_keyword_primary_section)
                .setVisibility(candidates.isEmpty() ? View.GONE : View.VISIBLE);
        content.findViewById(R.id.title_keyword_jpn_section)
                .setVisibility(japaneseCandidates.isEmpty() ? View.GONE : View.VISIBLE);
        content.findViewById(R.id.title_keyword_divider).setVisibility(
                candidates.isEmpty() || japaneseCandidates.isEmpty() ? View.GONE : View.VISIBLE);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.title_keyword_search)
                .setView(content)
                .setNeutralButton(android.R.string.cancel, null)
                .setNegativeButton(android.R.string.copy, null)
                .setPositiveButton(R.string.title_keyword_search_action, null)
                .create();
        dialog.setOnShowListener(ignored -> {
            GradientDrawable background = new GradientDrawable();
            background.setColor(AttrResources.getAttrColor(
                    context, R.attr.titleKeywordDialogBackgroundColor));
            background.setCornerRadius(LayoutUtils.dp2pix(context, 4));
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(background);
            }

            Button searchButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
            Button copyButton = dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
            searchButton.setEnabled(false);
            copyButton.setEnabled(false);
            Runnable updateButtons = () -> {
                boolean hasSelection = !chipGroup.getCheckedChipIds().isEmpty()
                        || !japaneseChipGroup.getCheckedChipIds().isEmpty()
                        || !getCheckedShortcuts(shortcutChips).isEmpty();
                searchButton.setEnabled(hasSelection);
                copyButton.setEnabled(hasSelection);
            };
            ChipGroup.OnCheckedStateChangeListener selectionListener =
                    (group, checkedIds) -> updateButtons.run();
            chipGroup.setOnCheckedStateChangeListener(selectionListener);
            japaneseChipGroup.setOnCheckedStateChangeListener(selectionListener);
            for (Chip chip : shortcutChips) {
                chip.setOnCheckedChangeListener((button, isChecked) -> updateButtons.run());
            }
            copyButton.setOnClickListener(button -> {
                List<String> parts = new ArrayList<>();
                for (ArtistShortcut shortcut : getCheckedShortcuts(shortcutChips)) {
                    parts.add(shortcut.value);
                }
                String titleSelected = getSelectedTitleKeywords(chipGroup, japaneseChipGroup);
                if (!titleSelected.isEmpty()) {
                    parts.add(titleSelected);
                }
                if (parts.isEmpty()) {
                    return;
                }
                ClipboardUtil.copyText(TextUtils.join(" ", parts));
                showTip(R.string.copied_to_clipboard, LENGTH_SHORT);
                dialog.dismiss();
            });
            searchButton.setOnClickListener(button -> {
                List<ArtistShortcut> checkedShortcuts = getCheckedShortcuts(shortcutChips);
                String titleSelected = getSelectedTitleKeywords(chipGroup, japaneseChipGroup);
                ListUrlBuilder lub = new ListUrlBuilder();
                if (checkedShortcuts.size() == 1 && titleSelected.isEmpty()) {
                    // A single shortcut searches exactly like the Artist button's fallback.
                    lub.setMode(checkedShortcuts.get(0).mode);
                    lub.setKeyword(checkedShortcuts.get(0).keyword);
                } else {
                    List<String> terms = new ArrayList<>();
                    for (ArtistShortcut shortcut : checkedShortcuts) {
                        terms.add(shortcut.combinedTerm);
                    }
                    if (!titleSelected.isEmpty()) {
                        terms.add(buildTitleKeywordSearchQuery(titleSelected));
                    }
                    if (terms.isEmpty()) {
                        return;
                    }
                    lub.setMode(ListUrlBuilder.MODE_NORMAL);
                    lub.setKeyword(TextUtils.join(" ", terms));
                }
                dialog.dismiss();
                GalleryListScene.startScene(this, lub);
            });
        });
        dialog.show();
    }

    private static void addTitleKeywordChips(ChipGroup chipGroup,
            List<GalleryTitleKeywordExtractor.SearchToken> candidates) {
        LayoutInflater inflater = LayoutInflater.from(chipGroup.getContext());
        for (GalleryTitleKeywordExtractor.SearchToken candidate : candidates) {
            Chip chip = (Chip) inflater.inflate(
                    R.layout.item_title_keyword_chip, chipGroup, false);
            chip.setId(View.generateViewId());
            chip.setText(candidate.text);
            chip.setTag(candidate);
            chipGroup.addView(chip);
        }
    }

    private static String getSelectedTitleKeywords(ChipGroup... chipGroups) {
        List<String> sections = new ArrayList<>();
        for (ChipGroup chipGroup : chipGroups) {
            List<GalleryTitleKeywordExtractor.SearchToken> selected = new ArrayList<>();
            for (int i = 0; i < chipGroup.getChildCount(); i++) {
                View child = chipGroup.getChildAt(i);
                if (child instanceof Chip chip && chip.isChecked()) {
                    selected.add((GalleryTitleKeywordExtractor.SearchToken) chip.getTag());
                }
            }
            if (!selected.isEmpty()) {
                sections.add(GalleryTitleKeywordExtractor.joinSearchTokens(
                        (String) chipGroup.getTag(), selected));
            }
        }
        return TextUtils.join(" ", sections);
    }

    private static String buildTitleKeywordSearchQuery(String selected) {
        return selected.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private void showSimilarGalleryList() {
        GalleryInfo gd = getDisplayInfo();
        if (null == gd) {
            return;
        }
        String keyword = EhUtils.extractTitle(gd.title);
        if (null != keyword) {
            ListUrlBuilder lub = new ListUrlBuilder();
            lub.setMode(ListUrlBuilder.MODE_NORMAL);
            lub.setKeyword("\"" + keyword + "\"");
            GalleryListScene.startScene(this, lub);
            return;
        }
        String artist = getArtist(getDisplayTags());
        if (null != artist) {
            ListUrlBuilder lub = new ListUrlBuilder();
            lub.setMode(ListUrlBuilder.MODE_TAG);
            lub.setKeyword("artist:" + artist);
            GalleryListScene.startScene(this, lub);
            return;
        }
        if (null != gd.uploader) {
            ListUrlBuilder lub = new ListUrlBuilder();
            lub.setMode(ListUrlBuilder.MODE_UPLOADER);
            lub.setKeyword(gd.uploader);
            GalleryListScene.startScene(this, lub);
        }
    }

    private void showCoverGalleryList() {
        Context context = getEHContext();
        if (null == context) {
            return;
        }
        long gid = getGid();
        if (-1L == gid) {
            return;
        }
        File temp = AppConfig.createTempFile();
        if (null == temp) {
            return;
        }
        BeerBelly beerBelly = EhApplication.getConaco(context).getBeerBelly();

        OutputStream os = null;
        try {
            os = new FileOutputStream(temp);
            if (beerBelly.pullFromDiskCache(EhCacheKeyFactory.getThumbKey(gid), os)) {
//            if (beerBelly.pullRawFromDisk(EhCacheKeyFactory.getThumbKey(gid), os)) {
                ListUrlBuilder lub = new ListUrlBuilder();
                lub.setMode(ListUrlBuilder.MODE_IMAGE_SEARCH);
                lub.setImagePath(temp.getPath());
                lub.setUseSimilarityScan(true);
                lub.setShowExpunged(true);
                GalleryListScene.startScene(this, lub);
            }
        } catch (FileNotFoundException e) {
            // Ignore
        } finally {
            IOUtils.closeQuietly(os);
        }
    }

    /** The detail buttons, as the quick actions drawer shows them. */
    private final class QuickActionsHost implements GalleryDetailQuickActions.Host {
        @Override
        public void onQuickAction(int action) {
            onDetailQuickAction(action);
        }

        @Override
        public boolean isQuickActionLongClickable(int action) {
            View source = getQuickActionSource(action);
            return source != null && source.isEnabled() && source.isLongClickable();
        }

        @Override
        public boolean onQuickActionLongClick(int action) {
            if (!isQuickActionLongClickable(action)) return false;
            closeDrawer(Gravity.RIGHT);
            onLongClick(getQuickActionSource(action));
            return true;
        }

        @Override
        public boolean isQuickActionVisible(int action) {
            return isDetailQuickActionVisible(action);
        }

        @Nullable
        @Override
        public CharSequence getQuickActionText(int action) {
            View source = action == GalleryDetailQuickActions.FAVORITE
                    ? (mHeart != null && mHeart.getVisibility() == View.VISIBLE ? mHeart : mHeartOutline)
                    : getQuickActionSource(action);
            return source instanceof TextView text ? text.getText() : null;
        }

        @Override
        public boolean isQuickActionEnabled(int action) {
            View source = getQuickActionSource(action);
            return source == null || source.isEnabled();
        }

        @Override
        public boolean isFavorited() {
            return mHeart != null && mHeart.getVisibility() == View.VISIBLE;
        }

        @Override
        public boolean isInWatchLater() {
            return Boolean.TRUE.equals(mShownWatchLater);
        }

        @Nullable
        @Override
        public CharSequence getReadProgressText() {
            return mPages != null ? mPages.getText() : null;
        }
    }

    @Override
    public View onCreateDrawerView(LayoutInflater inflater, @Nullable ViewGroup container,
                                   @Nullable Bundle savedInstanceState) {
        mQuickActions = new GalleryDetailQuickActions(mQuickActionsHost);
        return mQuickActions.create(inflater.getContext());
    }

    @Override
    public int getDrawerFixedWidth() {
        Context context = getEHContext();
        return context != null ? GalleryDetailQuickActions.getWidth(context) : 0;
    }

    @Override
    public void onRightDrawerSlide(float percent) {
        if (mQuickActions != null) mQuickActions.onDrawerSlide(percent);
    }

    @Override
    public void onDestroyDrawerView() {
        mQuickActions = null;
        super.onDestroyDrawerView();
    }

    @Nullable
    private View getQuickActionSource(int action) {
        return switch (action) {
            case GalleryDetailQuickActions.DOWNLOAD -> mDownload;
            case GalleryDetailQuickActions.READ -> mRead;
            case GalleryDetailQuickActions.UPDATE -> mUpdateGallery;
            case GalleryDetailQuickActions.UPDATE_HISTORY -> mGalleryHistory;
            case GalleryDetailQuickActions.FAVORITE -> mHeartGroup;
            case GalleryDetailQuickActions.RATE -> mRatingGroup;
            case GalleryDetailQuickActions.SHARE -> mShare;
            case GalleryDetailQuickActions.WATCH_LATER -> mWatchLater;
            case GalleryDetailQuickActions.SIMILAR -> mSimilar;
            case GalleryDetailQuickActions.ARTIST -> mArtist;
            case GalleryDetailQuickActions.TORRENT -> mTorrent;
            case GalleryDetailQuickActions.ARCHIVER -> mArchiver;
            case GalleryDetailQuickActions.RANGE_DOWNLOAD -> mRangeDownload;
            case GalleryDetailQuickActions.LOCATE_IN_DOWNLOADS -> mLocateInDownloads;
            case GalleryDetailQuickActions.VIEW_UPDATES -> mViewUpdates;
            case GalleryDetailQuickActions.HAH -> mHaH;
            case GalleryDetailQuickActions.SEARCH_COVER -> mSearchCover;
            default -> null;
        };
    }

    private boolean isDetailQuickActionVisible(int action) {
        switch (action) {
            case GalleryDetailQuickActions.BACK_TO_TOP:
                return true;
            case GalleryDetailQuickActions.REFRESH:
                return !isLocalGallery();
            case GalleryDetailQuickActions.SUPER_RESOLUTION:
            case GalleryDetailQuickActions.TRANSLATE:
                return hasLocalDownloadState();
            case GalleryDetailQuickActions.PREVIEWS:
                return canOpenGalleryPreviews();
            case GalleryDetailQuickActions.UPDATE:
            case GalleryDetailQuickActions.UPDATE_HISTORY:
                if (mUpdateActionGroup == null || mUpdateActionGroup.getVisibility() != View.VISIBLE) {
                    return false;
                }
                // Fall through to the button itself.
            default:
                View source = getQuickActionSource(action);
                return source != null && source.getVisibility() == View.VISIBLE;
        }
    }

    private void onDetailQuickAction(int action) {
        closeDrawer(Gravity.RIGHT);
        switch (action) {
            case GalleryDetailQuickActions.BACK_TO_TOP:
                if (mDetailScrollView != null) mDetailScrollView.smoothScrollTo(0, 0);
                break;
            case GalleryDetailQuickActions.REFRESH:
                refreshDetail();
                break;
            case GalleryDetailQuickActions.SUPER_RESOLUTION:
                processLocalGallery(true);
                break;
            case GalleryDetailQuickActions.TRANSLATE:
                processLocalGallery(false);
                break;
            case GalleryDetailQuickActions.PREVIEWS:
                openGalleryPreviews(Settings.getGalleryPreviewImmediateJump());
                break;
            default:
                View source = getQuickActionSource(action);
                if (source != null && source.isEnabled()) onClick(source);
                break;
        }
    }

    /** Also gates the bottom pull and the side drawer push that open the previews. */
    private boolean canOpenGalleryPreviews() {
        if (isLocalGallery()) return false;
        return mOffline && mOfflineDetail != null ? !mOfflineDetail.previews.isEmpty()
                : mGalleryDetail != null;
    }

    @Nullable
    @Override
    public View onCreateDrawerPushPanel(LayoutInflater inflater, ViewGroup parent) {
        if (!canOpenGalleryPreviews()) return null;
        // Only the destination's toolbar follows the drag; no preview grid or image request yet.
        View panel = inflater.inflate(R.layout.scene_toolbar, parent, false);
        TypedArray a = panel.getContext().obtainStyledAttributes(
                new int[]{android.R.attr.windowBackground});
        try {
            panel.setBackground(a.getDrawable(0));
        } finally {
            a.recycle();
        }
        Toolbar toolbar = panel.findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.gallery_previews);
        toolbar.setNavigationIcon(R.drawable.v_arrow_left_dark_x24);
        return panel;
    }

    @Override
    public boolean onDrawerPushCommitted() {
        MainActivity activity = getActivity2();
        if (activity == null || activity.getTopScene() != this || !isResumed()
                || !canOpenGalleryPreviews()) {
            return false;
        }
        boolean jumpToNewContent = mDetailScrollView != null
                && mDetailScrollView.canJumpToNewContent()
                && Settings.getGalleryPreviewImmediateJump();
        openGalleryPreviews(jumpToNewContent, true);
        return true;
    }

    private void initPreviewPull(GalleryDetailPullToPreviewLayout pullLayout) {
        mPreviewPullLayout = pullLayout;
        pullLayout.setCanPullSupplier(this::canOpenGalleryPreviews);
        pullLayout.setAllPreviewsDisplayedSupplier(() ->
                mOffline && mOfflineDetail != null
                        ? !mOfflineDetail.previews.isEmpty() && mOfflineDetail.previews.size() <= 27
                        : mGalleryDetail != null && mGalleryDetail.previewPages == 1);
        pullLayout.setOnPullToPreviewListener(() ->
                openGalleryPreviews(Settings.getGalleryPreviewImmediateJump()));
    }

    private void openGalleryPreviews(boolean jumpToNewContent) {
        openGalleryPreviews(jumpToNewContent, false);
    }

    private void openGalleryPreviews(boolean jumpToNewContent, boolean fromDrawer) {
        if (!canOpenGalleryPreviews()) return;
        if (mOffline && mOfflineDetail != null) {
            if (mOfflineDetail.previews.isEmpty()) return;
            Bundle args = new Bundle();
            args.putParcelable(GalleryPreviewsScene.KEY_GALLERY_INFO, mOfflineDetail.info);
            args.putString(GalleryPreviewsScene.KEY_LOCAL_DIRECTORY, mOfflineDetail.directory.getUri().toString());
            startGalleryPreviews(args, fromDrawer);
            return;
        }
        if (mGalleryDetail == null) {
            return;
        }

        Bundle args = new Bundle();
        args.putParcelable(GalleryPreviewsScene.KEY_GALLERY_INFO, mGalleryDetail);
        if (jumpToNewContent && mGalleryDetail.previewPages > 1) {
            args.putInt(GalleryPreviewsScene.KEY_INITIAL_PAGE, 1);
        }
        startGalleryPreviews(args, fromDrawer);
    }

    /** The previews show this page's quick actions and may return one of them to run here. */
    private void startGalleryPreviews(Bundle args, boolean fromDrawer) {
        args.putBundle(GalleryPreviewsQuickActions.KEY_SNAPSHOT,
                GalleryDetailQuickActions.snapshot(mQuickActionsHost));
        Announcer announcer = new Announcer(GalleryPreviewsScene.class).setArgs(args)
                .setRequestCode(this, REQUEST_CODE_PREVIEWS);
        if (fromDrawer) {
            announcer.setTranHelper(new OpenGalleryPreviewsFromDrawer());
        }
        startScene(announcer);
    }

    @Override
    public void onClick(View v) {
        mContext = getEHContext();
        activity = getActivity2();
        if (null == mContext || null == activity) {
            return;
        }

        GalleryInfo currentInfo = getGalleryInfo();
        if (v == mUpdateGallery && currentInfo != null) {
            GalleryUpdateRecordStore.ActionSnapshot snapshot = getCompletedUpdateSnapshot(mContext, currentInfo);
            if (snapshot != null && snapshot.readable()) {
                openUpdatedGallery(currentInfo, snapshot.summary().targetGid(), snapshot.summary().completedAt());
                return;
            }
        }

        if ((v == mInfo || v == mHaH || v == mArchiver || v == mUpdateGallery || v == mGalleryHistory
                || v == mViewUpdates)
                && !mOffline && awaitDetail(v.getId(), () -> onClick(v))) {
            return;
        }
        if (v == mGalleryHistory && mGalleryDetail != null && mGalleryUpdateRecord == null
                && getCompletedUpdateSnapshot(mContext, mGalleryDetail) != null) {
            mPendingUpdateLog = true;
            if (!mUpdateRecordLookupPending) {
                invalidateUpdateRecord();
                loadUpdateRecord(mContext, mGalleryDetail);
            }
            showTip(R.string.please_wait, LENGTH_SHORT);
            return;
        }

        if (isLocalGallery() && onLocalGalleryClick(v)) {
            return;
        }

        if (mTip == v) {
            if (request()) {
                adjustViewVisibility(STATE_REFRESH, true);
            }
        } else if (mThumb == v) {
            showCoverImageDialog();
        } else if (mOfflineNotice == v) {
            copyOfflineError();
        } else if (mOtherActions == v) {
            ensurePopMenu();
            if (mPopupMenu != null) {
                updateLocalActionsVisibility();
                mPopupMenu.show();
            }
        } else if (mUploader == v) {
            String uploader = getUploader();
            if (TextUtils.isEmpty(uploader)) {
                return;
            }
            ListUrlBuilder lub = new ListUrlBuilder();
            lub.setMode(ListUrlBuilder.MODE_UPLOADER);
            lub.setKeyword(uploader);
            GalleryListScene.startScene(this, lub);
        } else if (mCategory == v) {
            int category = getCategory();
            if (category == -1) {
                return;
            }
            ListUrlBuilder lub = new ListUrlBuilder();
            lub.setCategory(category);
            GalleryListScene.startScene(this, lub);
        } else if (mViewUpdates == v) {
            showParentUpdatePreview();
        } else if (mLocateInDownloads == v) {
            locateInDownloads();
        } else if (mRangeDownload == v) {
            GalleryInfo info = getGalleryInfo();
            if (info != null) com.hippo.ehviewer.ui.RangeDownloadDialog.show(mContext, info,
                    EhApplication.getDownloadManager(mContext));
        } else if (mDownload == v) {
            onDownload();
        } else if (mHaveNewVersion == v) {
            if (mGalleryDetail == null) {
                return;
            }
            myUpdateDialog.showSelectDialog(mGalleryDetail);
        } else if (mUpdateGallery == v) {
            if (isGalleryUpdateRunning()) {
                readRunningUpdate();
                return;
            }
            if (mGalleryUpdateRecord != null && mGalleryDetail != null
                    && mGalleryUpdateRecord.targetGid == mGalleryDetail.gid
                    && !mGalleryUpdateRecord.isFailure()
                    && GalleryUpdateManager.getPlan(mGalleryDetail.gid) == null) {
                readGalleryUpdates();
                return;
            }
            if (mGalleryDetail == null || TextUtils.isEmpty(mGalleryDetail.parent)) {
                return;
            }
            if (GalleryUpdateManager.getPlan(mGalleryDetail.gid) != null) {
                startConfirmedUpdate(mGalleryDetail, 0, false);
            } else if (updatePreview == null) {
                updatePreview = new UpdatePreview(mGalleryDetail);
                updatePreview.check();
            }
        } else if (mGalleryHistory == v) {
            if (isGalleryUpdateRunning()) {
                showRunningUpdatePreview();
                return;
            }
            if (mGalleryUpdateRecord != null && mGalleryDetail != null
                    && mGalleryUpdateRecord.targetGid == mGalleryDetail.gid
                    && (mGalleryUpdateRecord.isFailure()
                        || GalleryUpdateManager.getPlan(mGalleryDetail.gid) == null)) {
                showGalleryUpdateLog();
                return;
            }
            if (mGalleryDetail == null || TextUtils.isEmpty(mGalleryDetail.parent)) {
                showTip(R.string.gallery_history_empty, LENGTH_SHORT);
                return;
            }
            if (mParentChainDialog == null) {
                mParentChainDialog = new GalleryParentChainDialog(this, mContext, mGalleryDetail);
            }
            mParentChainDialog.show();
        } else if (mRead == v) {
            GalleryInfo galleryInfo = null;
            if (mGalleryInfo != null) {
                galleryInfo = mGalleryInfo;
            } else if (mGalleryDetail != null) {
                galleryInfo = mGalleryDetail;
            }
            if (galleryInfo != null) {
                Intent intent = new Intent(activity, GalleryActivity.class);
                intent.putExtra(ReadingHistory.KEY_SOURCE, ReadingHistory.DETAIL);
                intent.setAction(GalleryActivity.ACTION_EH);
                intent.putExtra(GalleryActivity.KEY_GALLERY_INFO, galleryInfo);
                startActivity(intent);
            }
        } else if (mInfo == v) {
            Bundle args = new Bundle();
            args.putParcelable(GalleryInfoScene.KEY_GALLERY_DETAIL, getDisplayDetail());
            args.putBoolean(GalleryInfoScene.KEY_OFFLINE, mOffline);
            startScene(new Announcer(GalleryInfoScene.class).setArgs(args));
        } else if (mHeartGroup == v) {
            GalleryInfo info = getGalleryInfo();
            if (info != null && !mModifingFavorites) {
                boolean remove = false;
                if (EhDB.containLocalFavorites(info.gid) || info.favoriteSlot >= 0
                        || (mGalleryDetail != null && mGalleryDetail.isFavorited)) {
                    mModifingFavorites = true;
                    CommonOperations.removeFromFavorites(activity, info,
                            new ModifyFavoritesListener(mContext,
                                    activity.getStageId(), getTag(), true, info));
                    remove = true;
                }
                if (!remove) {
                    mModifingFavorites = true;
                    CommonOperations.addToFavorites(activity, info,
                            new ModifyFavoritesListener(mContext,
                                    activity.getStageId(), getTag(), false, info), false);
                }
                // Update UI
                updateFavoriteDrawable();
            }
        } else if (mWatchLater == v) {
            toggleWatchLater();
        } else if (mShare == v) {
            String url = getGalleryDetailUrl();
            if (url != null) {
                AppHelper.share(activity, url);
            }
        } else if (mTorrent == v) {
            showTorrentListDialog();
        } else if (mHaH == v) {
            if (mGalleryDetail == null) {
                return;
            }
            if (mGalleryDetail.apiUid < 0) {
                showTip(R.string.sign_in_first, LENGTH_LONG);
                return;
            }
            ArchiveListDialogHelper helper = new ArchiveListDialogHelper();
            Dialog dialog = new AlertDialog.Builder(mContext)
                    .setTitle(R.string.dialog_archive_title)
                    .setView(R.layout.dialog_archive_list)
                    .setOnDismissListener(helper)
                    .show();
            helper.setDialog(dialog, mGalleryDetail.archiveUrl);
        } else if (mArchiver == v) {
            if (mGalleryDetail == null) {
                return;
            }
            if (mGalleryDetail.apiUid < 0) {
                showTip(R.string.sign_in_first, LENGTH_LONG);
                return;
            }

            ArchiverDownloadDialog archiverDownloadDialog = new ArchiverDownloadDialog(mGalleryDetail, this);
            archiverDownloadDialog.showDialog();

        } else if (mRatingGroup == v) {
            if (mOffline) return;
            RateDialogHelper helper = new RateDialogHelper();
            Dialog dialog = new AlertDialog.Builder(mContext)
                    .setTitle(R.string.rate)
                    .setView(R.layout.dialog_rate)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok, helper)
                    .show();
            GalleryInfo info = getGalleryInfo();
            float rating = info != null && Float.isFinite(info.rating) ? info.rating : 0;
            helper.setDialog(dialog, Math.max(0, Math.min(5, rating)));
        } else if (mArtist == v) {
            showArtistGalleryList();
        } else if (mSimilar == v) {
            showSimilarGalleryList();
        } else if (mSearchCover == v) {
            showCoverGalleryList();
        } else if (mComments == v) {
            if (mOffline) {
                refreshDetail();
                return;
            }
            if (mGalleryDetail == null) {
                return;
            }
            Bundle args = new Bundle();
            args.putLong(GalleryCommentsScene.KEY_API_UID, mGalleryDetail.apiUid);
            args.putString(GalleryCommentsScene.KEY_API_KEY, mGalleryDetail.apiKey);
            args.putLong(GalleryCommentsScene.KEY_GID, mGalleryDetail.gid);
            args.putString(GalleryCommentsScene.KEY_TOKEN, mGalleryDetail.token);
            args.putParcelable(GalleryCommentsScene.KEY_COMMENT_LIST, mGalleryDetail.comments);
            startScene(new Announcer(GalleryCommentsScene.class)
                    .setArgs(args)
                    .setRequestCode(this, REQUEST_CODE_COMMENT_GALLERY));
        } else if (mPreviews == v) {
            openGalleryPreviews(Settings.getGalleryPreviewImmediateJump());
        } else if (mTitle == v) {
            GalleryInfo detail = getDisplayInfo();
            if (detail != null && detail.title != null) {
                ClipboardUtil.copyText(detail.title);
                Toast.makeText(getContext(), R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show();
            }
        } else {
            Object o = v.getTag(R.id.tag);
            if (o instanceof String tag) {
                ListUrlBuilder lub = new ListUrlBuilder();
                lub.setMode(ListUrlBuilder.MODE_TAG);
                lub.setKeyword(tag);
                GalleryListScene.startScene(this, lub);
                return;
            }

            GalleryInfo galleryInfo = getGalleryInfo();
            o = v.getTag(R.id.index);
            if (null != galleryInfo && o instanceof Integer) {
                int index = (Integer) o;
                Intent intent = new Intent(mContext, GalleryActivity.class);
                intent.putExtra(ReadingHistory.KEY_SOURCE, ReadingHistory.PREVIEW);
                intent.setAction(GalleryActivity.ACTION_EH);
                intent.putExtra(GalleryActivity.KEY_GALLERY_INFO, galleryInfo);
                intent.putExtra(GalleryActivity.KEY_PAGE, index);
                startActivity(intent);
            }
        }
    }

    /** Clicks that would search or open the website do something local, or nothing. */
    private boolean onLocalGalleryClick(View v) {
        if (mTip == v) {
            loadOfflineDetail(null);
            adjustViewVisibility(STATE_REFRESH, true);
            return true;
        }
        if (mRead == v) {
            readLocalGallery();
            return true;
        }
        if (mSearchCover == v) {
            searchLocalCover();
            return true;
        }
        if (mOfflineNotice == v) {
            copyLocalSourcePath();
            return true;
        }
        // The information row has nothing more to show; the source is in the notice.
        return mInfo == v || mUploader == v || mCategory == v || mDownload == v || mComments == v
                || mPreviews == v;
    }

    private void readLocalGallery() {
        DownloadInfo source = mLocalSource;
        Context context = getEHContext();
        if (source == null || context == null) return;
        // Prefer the list's current entry: a folder sync may have changed its page count.
        DownloadInfo current = EhApplication.getDownloadManager(context).getDownloadInfo(source.gid);
        if (current == null || !TextUtils.equals(current.archiveUri, source.archiveUri)) {
            showNoLocalGalleryFiles();
            return;
        }
        Intent intent = com.hippo.ehviewer.ui.LocalGalleryLauncher.createReadIntent(
                context, current, ReadingHistory.DETAIL);
        if (intent != null) startActivity(intent);
    }

    /**
     * Searches by the imported cover. The website cover cache has nothing for an import, so the
     * local cover (or the archive cover the list extracted) is reduced into a temporary file.
     */
    private void searchLocalCover() {
        Context context = getEHContext();
        OfflineGalleryDetail local = mOfflineDetail;
        if (context == null || local == null) {
            showTip(R.string.please_wait, LENGTH_SHORT);
            return;
        }
        final UniFile cover = local.cover != null ? local.cover : local.firstImage;
        final Bitmap archiveCover = cover == null && mLocalSource != null
                && local.localKind == LocalGalleryKind.ARCHIVE && mLocalSource.archiveUri != null
                ? com.hippo.ehviewer.ui.scene.download.part.DownloadAdapter.peekArchiveThumbnail(mLocalSource.archiveUri)
                : null;
        if (cover == null && archiveCover == null) {
            showTip(R.string.no_local_gallery_files, LENGTH_SHORT);
            return;
        }
        final long gid = getGid();
        EhApplication.getExecutorService(context).execute(() -> {
            File image = writeSearchImage(cover, archiveCover);
            handler.post(() -> {
                if (!isAdded() || getGid() != gid) return;
                if (image == null) {
                    showTip(R.string.no_local_gallery_files, LENGTH_SHORT);
                    return;
                }
                ListUrlBuilder lub = new ListUrlBuilder();
                lub.setMode(ListUrlBuilder.MODE_IMAGE_SEARCH);
                lub.setImagePath(image.getPath());
                lub.setUseSimilarityScan(true);
                lub.setShowExpunged(true);
                GalleryListScene.startScene(this, lub);
            });
        });
    }

    /** At most 1280px on the long side: enough for a similarity scan, small enough to upload. */
    @Nullable
    private static File writeSearchImage(@Nullable UniFile cover, @Nullable Bitmap decoded) {
        File temp = AppConfig.createTempFile();
        if (temp == null) return null;
        Bitmap bitmap = decoded;
        boolean owned = false;
        try {
            if (bitmap == null && cover != null) {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                try (InputStream stream = cover.openInputStream()) {
                    BitmapFactory.decodeStream(stream, null, options);
                }
                if (options.outWidth <= 0 || options.outHeight <= 0) return null;
                options.inSampleSize = 1;
                while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 1280) {
                    options.inSampleSize *= 2;
                }
                options.inJustDecodeBounds = false;
                try (InputStream stream = cover.openInputStream()) {
                    bitmap = BitmapFactory.decodeStream(stream, null, options);
                }
                owned = true;
            }
            if (bitmap == null) return null;
            try (OutputStream out = new FileOutputStream(temp)) {
                return bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out) ? temp : null;
            }
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return null;
        } finally {
            if (owned && bitmap != null) bitmap.recycle();
        }
    }

    @SuppressLint("InflateParams")
    private void showCoverImageDialog() {
        Context context = getEHContext();
        GalleryInfo galleryInfo = getGalleryInfo();
        if (context == null || galleryInfo == null || (TextUtils.isEmpty(galleryInfo.thumb)
                && !(mOffline && mOfflineDetail != null && mOfflineDetail.cover != null))) {
            return;
        }

        LayoutInflater inflater = getLayoutInflater2();
        if (inflater == null) {
            return;
        }

        View content = inflater.inflate(R.layout.dialog_gallery_cover, null);
        LoadImageView cover = content.findViewById(R.id.cover);
        if (mOffline && mOfflineDetail != null && mOfflineDetail.cover != null) {
            LocalImageLoader.load(cover, mOfflineDetail.cover);
        } else {
            cover.load(EhCacheKeyFactory.getThumbKey(galleryInfo.gid), galleryInfo.thumb, !mOffline);
        }

        Dialog dialog = new Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.setContentView(content);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);

        View.OnClickListener dismissListener = v -> dialog.dismiss();
        content.setOnClickListener(dismissListener);
        cover.setOnClickListener(dismissListener);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawableResource(android.R.color.black);
            window.setWindowAnimations(R.style.CoverImageDialogAnimation);
        }

        dialog.show();
    }

    private void showTorrentListDialog() {
        Context context = getEHContext();
        if (context == null || torrentDownloadController == null || getGid() <= 0 || TextUtils.isEmpty(getToken())) {
            return;
        }
        String url = mGalleryDetail != null && !TextUtils.isEmpty(mGalleryDetail.torrentUrl)
                ? mGalleryDetail.torrentUrl : EhUrl.getGalleryTorrentUrl(getGid(), getToken());
        torrentDownloadController.showTorrentList(context, url, EhApplication.getOkHttpClient(context));
    }

    private void showFilterUploaderDialog() {
        Context context = getEHContext();
        String uploader = getUploader();
        if (context == null || uploader == null) {
            return;
        }

        new AlertDialog.Builder(context)
                .setMessage(getString(R.string.filter_the_uploader, uploader))
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    if (which != DialogInterface.BUTTON_POSITIVE) {
                        return;
                    }

                    Filter filter = new Filter();
                    filter.mode = EhFilter.MODE_UPLOADER;
                    filter.text = uploader;
                    EhFilter.getInstance().addFilter(filter);

                    showTip(R.string.filter_added, LENGTH_SHORT);
                }).show();
    }

    private void showFilterTagDialog(String tag) {
        Context context = getEHContext();
        if (context == null) {
            return;
        }

        new AlertDialog.Builder(context)
                .setMessage(getString(R.string.filter_the_tag, tag))
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    if (which != DialogInterface.BUTTON_POSITIVE) {
                        return;
                    }

                    Filter filter = new Filter();
                    filter.mode = EhFilter.MODE_TAG;
                    filter.text = tag;
                    EhFilter.getInstance().addFilter(filter);

                    showTip(R.string.filter_added, LENGTH_SHORT);
                }).show();
    }

    private void showTagDialog(final String tag) {
        if (tagDialog == null) {
            tagDialog = new GalleryListSceneDialog(this);
        }
        if (ehTags == null) {
            ehTags = EhTagDatabase.getInstance(mContext);
        }
        tagDialog.setTagName(tag);
        tagDialog.showTagLongPressDialog(ehTags);
    }

    @Override
    public void setTagList(UserTagList result) {
        super.setTagList(result);
    }

    @Override
    public boolean onLongClick(View v) {
        mContext = getEHContext();
        activity = getActivity2();
        if (null == activity) {
            return false;
        }

        if (mUploader == v) {
            // The uploader of an imported gallery is its kind, not a website user.
            if (!isLocalGallery()) showFilterUploaderDialog();
        } else if (mArtist == v || mTitle == v) {
            showTitleKeywordSearchDialog(mArtist == v);
            return true;
        } else if (mDownload == v) {
//            GalleryInfo galleryInfo = getGalleryInfo();
//            if (galleryInfo != null) {
//                CommonOperations.startDownload(activity, galleryInfo, true);
//            }
            onDownload();
            return true;
        } else if (mUpdateGallery == v) {
            return startUpdateWithoutPreview();
        } else if (mWatchLater == v) {
            // Tapping adds or removes the gallery; holding opens the list.
            startScene(new Announcer(WatchLaterScene.class));
            return true;
        } else if (v == mHeartGroup) {
            GalleryInfo info = getGalleryInfo();
            if (info != null && !mModifingFavorites) {
                if (!(EhDB.containLocalFavorites(info.gid) || info.favoriteSlot >= 0
                        || (mGalleryDetail != null && mGalleryDetail.isFavorited))) {
                    mModifingFavorites = true;
                    CommonOperations.addToFavorites(activity, info,
                            new ModifyFavoritesListener(mContext,
                                    activity.getStageId(), getTag(), false, info), true);
                }
                // Update UI
                updateFavoriteDrawable();
            }
        } else {
            String tag = (String) v.getTag(R.id.tag);
            if (null != tag) {
                showTagDialog(tag);
                return true;
            }
        }

        return false;
    }

    private void onDownload() {
        if (mOffline && !com.hippo.ehviewer.download.GalleryDownloadRangeStore.isRange(getGid())) {
            refreshDetail();
            return;
        }
        GalleryInfo galleryInfo = getGalleryInfo();
        if (galleryInfo != null) {
            int state = EhApplication.getDownloadManager(mContext).getDownloadState(galleryInfo.gid);
            if (state == DownloadInfo.STATE_INVALID && isGalleryUpdateRunning()) {
                // The update is still preparing its download; a plain download would compete with it.
                showTip(R.string.gallery_update_preview_loading, LENGTH_SHORT);
                return;
            }
            if (state == DownloadInfo.STATE_INVALID) {
                CommonOperations.startDownload(activity, galleryInfo, false);
            } else {
                DownloadRemovalDialog.show(mContext, galleryInfo,
                        EhApplication.getDownloadManager(mContext));
            }
        }
    }

    private static class LocalGalleryFiles {
        final UniFile directory;
        final UniFile firstImage;

        LocalGalleryFiles(UniFile directory, UniFile firstImage) {
            this.directory = directory;
            this.firstImage = firstImage;
        }
    }

    private boolean hasLocalDownloadState() {
        return mDownloadState == DownloadInfo.STATE_FINISH
                || mDownloadState == DownloadInfo.STATE_NONE
                || mDownloadState == DownloadInfo.STATE_DOWNLOAD
                || mDownloadState == DownloadInfo.STATE_FAILED;
    }

    private void updateLocalActionsVisibility() {
        boolean visible = hasLocalDownloadState();
        if (mPopupMenu != null) {
            for (int id : new int[]{R.id.action_open_local_gallery_image,
                    R.id.action_copy_local_gallery_path, R.id.action_view_local_gallery_size,
                    R.id.action_enhance_local_gallery, R.id.action_translate_local_gallery}) {
                mPopupMenu.getMenu().findItem(id).setVisible(visible);
            }
            // An imported gallery has no website page to open or refresh.
            boolean online = !isLocalGallery();
            mPopupMenu.getMenu().findItem(R.id.action_open_in_other_app).setVisible(online);
            mPopupMenu.getMenu().findItem(R.id.action_refresh).setVisible(online);
        }
        if (mLocateInDownloads != null) {
            mLocateInDownloads.setVisibility(findOwnDownload() != null ? View.VISIBLE : View.GONE);
        }
    }

    @Nullable
    private DownloadInfo findOwnDownload() {
        Context context = getEHContext();
        long gid = getGid();
        return context == null || gid == -1L
                ? null : EhApplication.getDownloadManager(context).getDownloadInfo(gid);
    }

    /** Opens the download list at this gallery's own entry. */
    private void locateInDownloads() {
        DownloadInfo download = findOwnDownload();
        if (download == null) return;
        Bundle args = new Bundle();
        args.putLong(DownloadsScene.KEY_GID, download.gid);
        startScene(new Announcer(DownloadsScene.class).setArgs(args));
    }

    private void handleLocalGalleryAction(int action) {
        Context context = getEHContext();
        GalleryInfo galleryInfo = getGalleryInfo();
        if (context == null || galleryInfo == null) {
            showNoLocalGalleryFiles();
            return;
        }
        if (!hasLocalDownloadState()) {
            showNoLocalGalleryFiles();
            return;
        }

        OfflineGalleryDetail imported = mOfflineDetail;
        if (isLocalGallery() && LocalGalleryKind.of(mLocalSource) != LocalGalleryKind.ALBUM) {
            // Folders and archives live outside the download directory.
            if (imported == null) {
                showTip(R.string.please_wait, LENGTH_SHORT);
            } else {
                handleImportedGalleryAction(context, imported, action);
            }
            return;
        }

        if (action == LOCAL_ACTION_VIEW_SIZE) {
            showLocalGallerySize(galleryInfo);
            return;
        }

        if (executorService == null) {
            executorService = EhApplication.getExecutorService(context);
        }
        executorService.submit(() -> {
            LocalGalleryFiles localFiles = findLocalGalleryFiles(galleryInfo);
            handler.post(() -> {
                if (!isAdded() || mActions == null) {
                    return;
                }
                if (localFiles == null) {
                    showNoLocalGalleryFiles();
                    return;
                }
                switch (action) {
                    case LOCAL_ACTION_OPEN_IMAGE:
                        openLocalGalleryImage(localFiles.firstImage);
                        break;
                    case LOCAL_ACTION_COPY_PATH:
                        copyLocalGalleryPath(localFiles.directory);
                        break;
                }
            });
        });
    }

    private void handleImportedGalleryAction(Context context, OfflineGalleryDetail local, int action) {
        switch (action) {
            case LOCAL_ACTION_OPEN_IMAGE:
                if (local.firstImage == null || !local.sourceAvailable) showNoLocalGalleryFiles();
                else openLocalGalleryImage(local.firstImage);
                break;
            case LOCAL_ACTION_COPY_PATH:
                copyLocalSourcePath(context, local);
                break;
            case LOCAL_ACTION_VIEW_SIZE:
                if (!local.sourceAvailable) {
                    showNoLocalGalleryFiles();
                    break;
                }
                new AlertDialog.Builder(context)
                        .setTitle(R.string.view_local_gallery_size)
                        .setMessage(getString(R.string.local_gallery_size_message,
                                android.text.format.Formatter.formatFileSize(context, local.imageBytes)))
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
                break;
        }
    }

    private void processLocalGallery(boolean enhance) {
        Context context = getEHContext();
        GalleryInfo info = getGalleryInfo();
        if (context == null || info == null || !hasLocalDownloadState()) {
            showNoLocalGalleryFiles();
            return;
        }
        if (enhance) {
            com.hippo.ehviewer.gallery.DownloadedGalleryTasks.enhance(context, info);
        } else {
            com.hippo.ehviewer.gallery.DownloadedGalleryTasks.translate(context, info);
        }
    }

    private void showLocalGallerySize(GalleryInfo galleryInfo) {
        Context context = getEHContext();
        if (context == null) {
            return;
        }
        Toast.makeText(context, R.string.calculating_local_gallery_size, Toast.LENGTH_SHORT).show();
        EhApplication.getExecutorService(context).execute(() -> {
            long size;
            try {
                UniFile directory = SpiderDen.getExistingGalleryDownloadDir(galleryInfo);
                if (directory == null || !directory.exists() || !directory.isDirectory()) {
                    handler.post(() -> {
                        if (isAdded() && mActions != null) showNoLocalGalleryFiles();
                    });
                    return;
                }
                size = calculateLocalGallerySize(directory);
            } catch (Throwable e) {
                ExceptionUtils.throwIfFatal(e);
                handler.post(() -> {
                    if (isAdded() && mActions != null) {
                        Toast.makeText(context, R.string.cannot_get_local_gallery_size,
                                Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }
            handler.post(() -> {
                if (!isAdded() || mActions == null) {
                    return;
                }
                new AlertDialog.Builder(context)
                        .setTitle(R.string.view_local_gallery_size)
                        .setMessage(getString(R.string.local_gallery_size_message,
                                android.text.format.Formatter.formatFileSize(context, size)))
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            });
        });
    }

    private static long calculateLocalGallerySize(UniFile directory) throws IOException {
        ArrayDeque<UniFile> pending = new ArrayDeque<>();
        pending.add(directory);
        long size = 0;
        while (!pending.isEmpty()) {
            UniFile file = pending.removeLast();
            if (file.isDirectory()) {
                UniFile[] children = file.listFiles();
                if (children == null) {
                    throw new IOException("Cannot list gallery directory");
                }
                for (UniFile child : children) pending.add(child);
            } else {
                long length = file.length();
                if (!file.isFile() || length < 0) {
                    throw new IOException("Cannot read gallery file size");
                }
                size += length;
            }
        }
        return size;
    }

    @Nullable
    private LocalGalleryFiles findLocalGalleryFiles(GalleryInfo galleryInfo) {
        try {
            UniFile directory = SpiderDen.getExistingGalleryDownloadDir(galleryInfo);
            if (directory == null || !directory.exists() || !directory.isDirectory()) {
                return null;
            }
            UniFile[] files = directory.listFiles();
            if (files == null) {
                return null;
            }
            UniFile firstImage = null;
            String firstImageName = null;
            for (UniFile file : files) {
                if (!isImageFile(file)) {
                    continue;
                }
                String name = file.getName();
                if (firstImage == null || (name != null
                        && (firstImageName == null || name.compareTo(firstImageName) < 0))) {
                    firstImage = file;
                    firstImageName = name;
                }
            }
            return firstImage != null
                    ? new LocalGalleryFiles(directory, firstImage)
                    : null;
        } catch (Throwable e) {
            ExceptionUtils.throwIfFatal(e);
            return null;
        }
    }

    private static boolean isImageFile(UniFile file) {
        if (!file.isFile()) {
            return false;
        }
        String name = file.getName();
        if (name != null) {
            String extension = MimeTypeMap.getFileExtensionFromUrl(name).toLowerCase(Locale.US);
            if ("jpg".equals(extension) || "jpeg".equals(extension)
                    || "png".equals(extension) || "gif".equals(extension)
                    || "webp".equals(extension) || "bmp".equals(extension)
                    || "avif".equals(extension)) {
                return true;
            }
        }
        String type = file.getType();
        return type != null && type.startsWith("image/");
    }

    private void showNoLocalGalleryFiles() {
        Context context = getEHContext();
        if (context != null) {
            Toast.makeText(context, R.string.no_local_gallery_files, Toast.LENGTH_SHORT).show();
        }
    }

    private void openLocalGalleryImage(UniFile image) {
        Context context = getEHContext();
        if (context == null) {
            return;
        }
        try {
            Uri uri = getShareableUri(context, image);
            String type = image.getType();
            if (TextUtils.isEmpty(type)) {
                type = "image/*";
            }
            Intent intent = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, type)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri("gallery_image", uri));
            startActivity(intent);
        } catch (Throwable e) {
            ExceptionUtils.throwIfFatal(e);
            Toast.makeText(context, R.string.cannot_open_local_gallery,
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void copyOfflineError() {
        Context context = getEHContext();
        if (context == null || TextUtils.isEmpty(mOfflineError)) return;
        ClipboardUtil.copyText(mOfflineError);
        Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show();
    }

    private void copyLocalSourcePath() {
        Context context = getEHContext();
        OfflineGalleryDetail local = mOfflineDetail;
        if (context != null && local != null && local.isLocalGallery()) {
            copyLocalSourcePath(context, local);
        }
    }

    private static void copyLocalSourcePath(Context context, OfflineGalleryDetail local) {
        String path = formatLocalSource(context, local);
        if (TextUtils.isEmpty(path)) {
            Toast.makeText(context, R.string.cannot_get_local_gallery_path, Toast.LENGTH_SHORT).show();
        } else {
            ClipboardUtil.copyText(path);
            Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show();
        }
    }

    private void copyLocalGalleryPath(UniFile directory) {
        Context context = getEHContext();
        if (context == null) {
            return;
        }
        String path = getLocalGalleryPath(context, directory.getUri());
        if (TextUtils.isEmpty(path)) {
            Toast.makeText(context, R.string.cannot_get_local_gallery_path,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardUtil.copyText(path);
        Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show();
    }

    private static Uri getShareableUri(Context context, UniFile file) {
        Uri uri = file.getUri();
        if ("file".equals(uri.getScheme())) {
            return FileProvider.getUriForFile(context, BuildConfig.FILE_PROVIDER_AUTHORITY,
                    new File(uri.getPath()));
        }
        return uri;
    }

    @Nullable
    private static String getLocalGalleryPath(Context context, Uri uri) {
        if ("file".equals(uri.getScheme())) {
            return usePrimaryStoragePath(uri.getPath());
        }
        if ("com.android.externalstorage.documents".equals(uri.getAuthority())
                && DocumentsContract.isDocumentUri(context, uri)) {
            try {
                String documentId = DocumentsContract.getDocumentId(uri);
                int colon = documentId.indexOf(':');
                String volume = colon >= 0 ? documentId.substring(0, colon) : documentId;
                String relative = colon >= 0 ? documentId.substring(colon + 1) : "";
                String root = "primary".equalsIgnoreCase(volume)
                        ? Environment.getExternalStorageDirectory().getAbsolutePath()
                        : "/storage/" + volume;
                return relative.isEmpty() ? root : root + "/" + relative;
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        return null;
    }

    @Nullable
    private static String usePrimaryStoragePath(@Nullable String path) {
        if (path == null) {
            return null;
        }
        String externalPath = Environment.getExternalStorageDirectory().getAbsolutePath();
        if (path.equals("/sdcard")) {
            return externalPath;
        }
        if (path.startsWith("/sdcard/")) {
            return externalPath + path.substring("/sdcard".length())
                    .replace(File.separatorChar, '/');
        }
        return path.replace(File.separatorChar, '/');
    }

    @Override
    public void onBackPressed() {
        if (mViewTransition != null && mThumb != null &&
                mViewTransition.getShownViewIndex() == 0 && mThumb.isShown()) {
            int[] location = new int[2];
            mThumb.getLocationInWindow(location);
            // Only show transaction when thumb can be seen
            if (location[1] + mThumb.getHeight() > 0) {
                setTransitionName();
                finish(new ExitTransaction(mThumb));
                return;
            }
        }
        finish();
    }

    @Override
    protected void onSceneResult(int requestCode, int resultCode, Bundle data) {
        if (requestCode == REQUEST_CODE_COMMENT_GALLERY) {
            if (resultCode != RESULT_OK || data == null) {
                return;
            }
            GalleryCommentList comments = data.getParcelable(GalleryCommentsScene.KEY_COMMENT_LIST);
            if (mGalleryDetail == null || comments == null) {
                return;
            }
            mGalleryDetail.comments = comments;
            bindComments(comments.comments);
        } else if (requestCode == REQUEST_CODE_PREVIEWS) {
            // This page is not shown yet; run the action once it is.
            int action = resultCode == RESULT_OK && data != null
                    ? data.getInt(GalleryPreviewsQuickActions.KEY_ACTION, -1) : -1;
            mPendingQuickAction = GalleryDetailQuickActions.isAction(action) ? action : -1;
            mPendingQuickActionLongClick = mPendingQuickAction >= 0
                    && data.getBoolean(GalleryPreviewsQuickActions.KEY_LONG_CLICK);
        } else {
            super.onSceneResult(requestCode, resultCode, data);
        }
    }

    private void updateDownloadText() {
        mDownloadShowsUpdating = false;
        if (mDownload != null && com.hippo.ehviewer.download.GalleryDownloadRangeStore.isRange(getGid())
                && mDownloadState == DownloadInfo.STATE_FINISH) {
            mDownload.setText(R.string.range_downloaded);
            mDownload.setEnabled(true);
            return;
        }
        updateLocalActionsVisibility();
        if (null == mDownload) {
            return;
        }
        if (mOffline && !com.hippo.ehviewer.download.GalleryDownloadRangeStore.isRange(getGid())) {
            mDownload.setText(isDetailRequestPending() ? R.string.offline_gallery_refreshing : R.string.refresh);
            mDownload.setEnabled(!isDetailRequestPending());
            return;
        }
        if (isGalleryUpdateRunning()) {
            mDownload.setText(R.string.gallery_update_state_updating);
            mDownloadShowsUpdating = true;
            return;
        }
        switch (mDownloadState) {
            default:
            case DownloadInfo.STATE_INVALID:
                mDownload.setText(R.string.download);
                break;
            case DownloadInfo.STATE_NONE:
                mDownload.setText(R.string.download_state_none);
                break;
            case DownloadInfo.STATE_WAIT:
                mDownload.setText(R.string.download_state_wait);
                break;
            case DownloadInfo.STATE_DOWNLOAD:
                mDownload.setText(R.string.download_state_downloading);
                break;
            case DownloadInfo.STATE_FINISH:
                mDownload.setText(R.string.download_state_downloaded);
                break;
            case DownloadInfo.STATE_FAILED:
                mDownload.setText(R.string.download_state_failed);
                break;
//            case DownloadInfo.STATE_UPDATE:
//                mDownload.setText(R.string.update);
//                break;
//            case DownloadInfo.GOTO_NEW:
//                mDownload.setText(R.string.new_version);
//                break;
        }
    }

    private void updateDownloadState() {
        Context context = getEHContext();
        long gid = getGid();
        if (null == context || -1L == gid) {
            return;
        }

        updateGalleryVersionActionsVisibility();
        // The entry may have moved to another label.
        bindLocalLabel();
        int downloadState = EhApplication.getDownloadManager(context).getDownloadState(gid);
        if (downloadState == mDownloadState) {
            return;
        }
        mDownloadState = downloadState;
        updateDownloadText();
        if (isLocalGallery()) {
            // Removal from the download list disables reading; nothing else is reloaded.
            bindLocalState();
            return;
        }
        if (mOffline && !isDetailRequestPending() && (downloadState == DownloadInfo.STATE_FINISH
                || downloadState == DownloadInfo.STATE_FAILED)) loadOfflineDetail(null);
    }

    private void updateGalleryVersionActionsVisibility() {
        bindGalleryVersionActions();
        syncDownloadUpdatingText();
    }

    private void bindGalleryVersionActions() {
        if (mUpdateActionGroup == null || mUpdateGallery == null || mGalleryHistory == null) {
            return;
        }
        if (isLocalGallery()) {
            // Imported galleries have no website versions to update from.
            setGalleryVersionActionVisibility(false, false);
            return;
        }
        Context context = getEHContext();
        GalleryDetail detail = mGalleryDetail;
        if (detail == null && context != null) {
            bindPendingVersionActions(mGalleryInfo);
            return;
        }
        if (context == null || detail == null) {
            setGalleryVersionActionVisibility(false, false);
            return;
        }
        boolean hasParent = !TextUtils.isEmpty(detail.parent);
        DownloadManager downloadManager = EhApplication.getDownloadManager(context);
        DownloadInfo exactDownload = downloadManager.getDownloadInfo(detail.gid);
        GalleryUpdateManager.UpdatePlan updatePlan =
                GalleryUpdateManager.getPlan(detail.gid);
        loadUpdateRecord(context, detail);
        // Pending disk reads do not invalidate the known record or local update eligibility.
        if (mGalleryUpdateRecord == null && bindCachedCompletedUpdate(context, detail)) return;
        if (mGalleryUpdateRecord != null && mGalleryUpdateRecord.targetGid == detail.gid
                && mGalleryUpdateRecord.isFailure()) {
            mVersionProgressTargetGid = -1L;
            mVersionProgressSourceGid = -1L;
            mVersionProgressGeneration++;
            mGalleryUpdateSessionGid = detail.gid;
            Integer reported = GalleryUpdateManager.getUpdateState(detail.gid);
            updateGalleryUpdateButtonState(downloadManager.isDownloadActive(detail.gid)
                    ? GalleryUpdateManager.UPDATE_STATE_UPDATING
                    : reported != null ? reported : GalleryUpdateManager.UPDATE_STATE_FAILED);
            if (mGalleryUpdateButtonState == GALLERY_UPDATE_BUTTON_UPDATING) {
                // A retry is running: show it like any other running update.
                bindRunningUpdateActions(context, updatePlan);
                return;
            }
            bindGalleryUpdateButtonState();
            mGalleryHistory.setText(R.string.gallery_update_error_log);
            setGalleryVersionActionVisibility(hasParent, true);
            return;
        }
        if (mGalleryUpdateRecord != null && mGalleryUpdateRecord.targetGid == detail.gid
                && updatePlan == null && !downloadManager.isDownloadActive(detail.gid)) {
            mVersionProgressTargetGid = -1L;
            mVersionProgressSourceGid = -1L;
            mVersionProgressGeneration++;
            mUpdateGallery.setText(R.string.gallery_read_updates);
            mUpdateGallery.setEnabled(mGalleryUpdateRecord.complete
                    && mGalleryUpdateRecord.hasTokenSnapshot()
                    && mGalleryUpdateRecord.addedPages.length > 0
                    && exactDownload != null && exactDownload.state == DownloadInfo.STATE_FINISH);
            mGalleryHistory.setText(R.string.gallery_update_log);
            setGalleryVersionActionVisibility(true, true);
            return;
        }
        if (mGalleryUpdateSessionGid != detail.gid && (updatePlan != null && exactDownload != null
                || Integer.valueOf(GalleryUpdateManager.UPDATE_STATE_PREPARING)
                        .equals(GalleryUpdateManager.getUpdateState(detail.gid)))) {
            // Recover an interrupted update after returning to or recreating the detail page.
            mGalleryUpdateSessionGid = detail.gid;
        }
        if (mGalleryUpdateSessionGid == detail.gid) {
            Integer updateState = GalleryUpdateManager.getUpdateState(detail.gid);
            updateGalleryUpdateButtonState(GalleryUpdateState.resolve(
                    updateState, exactDownload, updatePlan != null));
            if (!Integer.valueOf(GalleryUpdateManager.UPDATE_STATE_PREPARING).equals(updateState)
                    && exactDownload != null && exactDownload.state != DownloadInfo.STATE_FINISH
                    && !downloadManager.isDownloadActive(detail.gid)) {
                mGalleryUpdateButtonState = GALLERY_UPDATE_BUTTON_FAILED;
            }
            if (mGalleryUpdateButtonState == GALLERY_UPDATE_BUTTON_UPDATING) {
                bindRunningUpdateActions(context, updatePlan);
                return;
            }
            bindGalleryUpdateButtonState();
            setGalleryVersionActionVisibility(true, true);

            DownloadInfo source = null;
            if (updatePlan != null) {
                source = downloadManager.getDownloadInfo(updatePlan.sourceGid);
            }
            if (source == null && detail.firstGid != null && detail.firstGid > 0L) {
                source = downloadManager.findClosestOlderGalleryVersion(
                        detail.firstGid, detail.gid);
            }
            if (source != null) {
                bindGalleryVersionSourceProgress(context, detail.gid, source);
            }
            return;
        }

        mGalleryUpdateButtonState = GALLERY_UPDATE_BUTTON_AVAILABLE;
        bindGalleryUpdateButtonState();
        if (!hasParent || isUpdateTargetBlocked(downloadManager, detail.gid)) {
            setGalleryVersionActionVisibility(false, false);
            return;
        }

        if (detail.firstGid == null) {
            GalleryDetailUrlParser.Result parent = GalleryDetailUrlParser.parse(
                    detail.parent, false);
            DownloadInfo parentInfo = parent != null
                    ? downloadManager.getDownloadInfo(parent.gid) : null;
            if (parentInfo != null && parentInfo.firstGid != null
                    && parentInfo.firstGid > 0L) {
                detail.firstGid = parentInfo.firstGid;
            }
        }

        if (detail.firstGid != null) {
            DownloadInfo source = findLocalUpdateSource(downloadManager, detail);
            boolean updateAvailable = source != null;
            setGalleryVersionActionVisibility(updateAvailable, updateAvailable);
            if (source != null) {
                bindGalleryVersionSourceProgress(context, detail.gid, source);
            }
            maybeShowMissingVersionInformationTip(downloadManager, detail, updateAvailable);
            return;
        }

        setGalleryVersionActionVisibility(false, false);
        // Resolve local records before starting a parent-chain lookup for an unknown family.
        if (mUpdateRecordLookupPending) return;
        if (mGalleryVersionLookup != null) {
            return;
        }

        final long targetGid = detail.gid;
        GalleryVersionMetadataTask lookup = new GalleryVersionMetadataTask(context, detail,
                new GalleryVersionMetadataTask.Listener() {
                    @Override
                    public void onSuccess(long firstGid) {
                        if (mGalleryVersionLookup == null || mGalleryDetail == null
                                || mGalleryDetail.gid != targetGid) {
                            return;
                        }
                        mGalleryVersionLookup = null;
                        mGalleryDetail.firstGid = firstGid;
                        DownloadInfo downloaded = downloadManager.getDownloadInfo(targetGid);
                        if (downloaded != null) {
                            downloadManager.updateGalleryVersionInfo(downloaded, firstGid);
                        }
                        updateGalleryVersionActionsVisibility();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        if (mGalleryVersionLookup != null && mGalleryDetail != null
                                && mGalleryDetail.gid == targetGid) {
                            mGalleryVersionLookup = null;
                        }
                    }
                });
        mGalleryVersionLookup = lookup;
        lookup.start();
    }

    private void updateGalleryUpdateButtonState(int state) {
        switch (state) {
            case GalleryUpdateManager.UPDATE_STATE_PREPARING:
            case GalleryUpdateManager.UPDATE_STATE_UPDATING:
                mGalleryUpdateButtonState = GALLERY_UPDATE_BUTTON_UPDATING;
                break;
            case GalleryUpdateManager.UPDATE_STATE_FAILED:
                mGalleryUpdateButtonState = GALLERY_UPDATE_BUTTON_FAILED;
                break;
            case GalleryUpdateManager.UPDATE_STATE_UPDATED:
                mGalleryUpdateButtonState = GALLERY_UPDATE_BUTTON_UPDATED;
                break;
            default:
                break;
        }
    }

    private void invalidateUpdateRecord() {
        mUpdateRecordLookupGid = -1L;
        mUpdateRecordGeneration++;
        mUpdateRecordLookupPending = false;
        // Keep the last record for this gallery visible until its replacement is available.
    }

    private void loadUpdateRecord(Context context, GalleryInfo detail) {
        long gid = detail.gid;
        String token = detail.token;
        if (mUpdateRecordLookupGid == gid && TextUtils.equals(mUpdateRecordLookupToken, token)) return;
        if (mGalleryUpdateRecord != null && (mGalleryUpdateRecord.targetGid != gid
                || !TextUtils.equals(mUpdateRecordLookupToken, token))) mGalleryUpdateRecord = null;
        mUpdateRecordLookupGid = gid;
        mUpdateRecordLookupToken = token;
        mUpdateRecordLookupPending = true;
        int generation = ++mUpdateRecordGeneration;
        Context application = context.getApplicationContext();
        EhApplication.getExecutorService(application).execute(() -> {
            GalleryUpdateRecord loaded = null;
            boolean succeeded = false;
            try {
                loaded = GalleryUpdateRecordStore.get(application).find(gid);
                succeeded = true;
            } catch (RuntimeException e) {
                android.util.Log.w("GalleryUpdateRecords", "Unable to read update record " + gid, e);
            }
            GalleryUpdateRecord record = loaded;
            boolean replaceRecord = succeeded;
            handler.post(() -> {
                GalleryInfo current = getGalleryInfo();
                if (generation != mUpdateRecordGeneration || mUpdateGallery == null
                        || current == null || current.gid != gid
                        || !TextUtils.equals(current.token, token)) return;
                if (replaceRecord) mGalleryUpdateRecord = record;
                mUpdateRecordLookupPending = false;
                updateGalleryVersionActionsVisibility();
                if (mPendingUpdateLog) {
                    mPendingUpdateLog = false;
                    if (mGalleryUpdateRecord != null && mGalleryDetail != null) showGalleryUpdateLog();
                }
            });
        });
    }

    private void readGalleryUpdates() {
        readGalleryUpdates(mGalleryUpdateRecord);
    }

    private void readGalleryUpdates(GalleryUpdateRecord record) {
        if (record == null || !record.complete || !record.hasTokenSnapshot() || record.addedPages.length == 0
                || mGalleryDetail == null || getActivity2() == null) return;
        openUpdatedGallery(mGalleryDetail, record.targetGid, record.completedAt);
    }

    private void openUpdatedGallery(GalleryInfo info, long recordGid, long completedAt) {
        if (getEHContext() == null || getActivity2() == null) return;
        DownloadInfo local = EhApplication.getDownloadManager(getEHContext()).getDownloadInfo(info.gid);
        if (local == null || local.state != DownloadInfo.STATE_FINISH
                || GalleryUpdateManager.getPlan(local.gid) != null) {
            showTip(R.string.gallery_update_history_no_local, LENGTH_SHORT);
            return;
        }
        startUpdateReader(info, recordGid, completedAt);
    }

    private void startUpdateReader(GalleryInfo info, long recordGid, long recordTime) {
        if (getActivity2() == null) return;
        if (mUpdateLogDialog != null) mUpdateLogDialog.dismiss();
        Intent intent = new Intent(getActivity2(), GalleryActivity.class);
        intent.putExtra(ReadingHistory.KEY_SOURCE, ReadingHistory.UPDATE);
        intent.setAction(GalleryActivity.ACTION_EH);
        intent.putExtra(GalleryActivity.KEY_GALLERY_INFO, info);
        // Resolve the record in the reader, avoiding large Intent page arrays.
        intent.putExtra(GalleryActivity.KEY_UPDATE_RECORD_TIME, recordTime);
        intent.putExtra(GalleryActivity.KEY_UPDATE_RECORD_GID, recordGid);
        startActivity(intent);
    }

    private boolean isGalleryUpdateRunning() {
        long gid = getGid();
        return gid != -1L && mGalleryUpdateSessionGid == gid
                && mGalleryUpdateButtonState == GALLERY_UPDATE_BUTTON_UPDATING;
    }

    /** Running update: download shows "updating"; the update row offers "read updates" and "update preview". */
    private void bindRunningUpdateActions(@NonNull Context context,
                                          @Nullable GalleryUpdateManager.UpdatePlan plan) {
        mVersionProgressTargetGid = -1L;
        mVersionProgressSourceGid = -1L;
        mVersionProgressGeneration++;
        loadRunningUpdateRecord(context, plan);
        bindGalleryUpdateButtonState();
        mGalleryHistory.setText(R.string.gallery_update_preview);
        mGalleryHistory.setEnabled(true);
        setGalleryVersionActionVisibility(true, true);
    }

    /** The confirmed preview is saved before the update starts; read it once per plan. */
    private void loadRunningUpdateRecord(@NonNull Context context,
                                         @Nullable GalleryUpdateManager.UpdatePlan plan) {
        if (plan == null) {
            // Still checking: the preview has not been confirmed and saved yet.
            mRunningUpdateLookupPlan = null;
            mRunningUpdateLookupPending = false;
            mRunningUpdateRecord = null;
            return;
        }
        if (mRunningUpdateLookupPlan == plan) return;
        mRunningUpdateLookupPlan = plan;
        mRunningUpdateLookupPending = true;
        mRunningUpdateRecord = null;
        Context application = context.getApplicationContext();
        EhApplication.getExecutorService(application).execute(() -> {
            GalleryUpdateRecord pending = GalleryUpdateRecordStore.get(application).findPending(plan.targetGid);
            GalleryUpdateRecord record = pending != null && pending.sourceGid == plan.sourceGid ? pending : null;
            handler.post(() -> {
                if (mRunningUpdateLookupPlan != plan) return;
                mRunningUpdateLookupPending = false;
                mRunningUpdateRecord = record;
                if (isGalleryUpdateRunning() && getGid() == plan.targetGid) bindGalleryUpdateButtonState();
            });
        });
    }

    @Nullable
    private GalleryUpdateRecord currentRunningUpdateRecord() {
        GalleryUpdateRecord record = mRunningUpdateRecord;
        return record != null && record.targetGid == getGid() ? record : null;
    }

    private boolean isRunningUpdateReadable() {
        GalleryUpdateRecord record = currentRunningUpdateRecord();
        return record != null && record.completedAt > 0 && record.complete && !record.isFailure()
                && record.hasTokenSnapshot() && record.addedPages.length > 0;
    }

    private int runningUpdateUnavailableTip() {
        if (mRunningUpdateLookupPlan == null || mRunningUpdateLookupPending) {
            return R.string.gallery_update_preview_loading;
        }
        GalleryUpdateRecord record = currentRunningUpdateRecord();
        if (record == null) return R.string.gallery_update_preview_unavailable;
        return record.addedPages.length == 0 && record.showsLocalCoverage()
                ? R.string.gallery_update_all_pages_reusable : R.string.gallery_update_log_no_added;
    }

    private void readRunningUpdate() {
        GalleryInfo info = getGalleryInfo();
        GalleryUpdateRecord record = currentRunningUpdateRecord();
        if (info == null || record == null || !isRunningUpdateReadable()) {
            showTip(runningUpdateUnavailableTip(), LENGTH_SHORT);
            return;
        }
        startUpdateReader(info, record.targetGid, record.completedAt);
    }

    private void showRunningUpdatePreview() {
        Context context = getEHContext();
        GalleryUpdateRecord record = currentRunningUpdateRecord();
        if (context == null) return;
        if (record == null) {
            showTip(runningUpdateUnavailableTip(), LENGTH_SHORT);
            return;
        }
        if (mUpdateLogDialog != null && mUpdateLogDialog.isShowing()) return;
        mUpdateLogDialog = GalleryUpdateLogDialog.show(context, record, R.string.gallery_update_preview,
                isRunningUpdateReadable() ? this::readRunningUpdate : null,
                this::showGalleryUpdateHistory, this::showVersionChain);
    }

    private void startConfirmedUpdate(GalleryDetail target, long sourceGid, boolean awaitCheck) {
        mGalleryUpdateSessionGid = target.gid;
        mGalleryUpdateButtonState = GALLERY_UPDATE_BUTTON_UPDATING;
        Context context = getEHContext();
        if (context != null) {
            bindRunningUpdateActions(context, GalleryUpdateManager.getPlan(target.gid));
        } else {
            bindGalleryUpdateButtonState();
            setGalleryVersionActionVisibility(true, true);
        }
        GalleryUpdateManager.notifyUpdateStateChanged(target.gid, GalleryUpdateManager.UPDATE_STATE_PREPARING);
        CommonOperations.startGalleryUpdate(activity, target, sourceGid, awaitCheck);
    }

    /**
     * Holding "Update" starts the update straight away: the same check the preview window runs is
     * handed to the download service, which starts the update once the check succeeds. Returns
     * false whenever the button does something other than start an update, so a tap behaves as usual.
     */
    private boolean startUpdateWithoutPreview() {
        GalleryDetail detail = mGalleryDetail;
        if (detail == null || TextUtils.isEmpty(detail.parent) || isLocalGallery()
                || isGalleryUpdateRunning() || updatePreview != null) {
            return false;
        }
        GalleryUpdateRecordStore.ActionSnapshot snapshot = getCompletedUpdateSnapshot(mContext, detail);
        if (snapshot != null && snapshot.readable()) return false;
        if (mGalleryUpdateRecord != null && mGalleryUpdateRecord.targetGid == detail.gid
                && !mGalleryUpdateRecord.isFailure()
                && GalleryUpdateManager.getPlan(detail.gid) == null) {
            return false;
        }
        if (GalleryUpdateManager.getPlan(detail.gid) != null) {
            startConfirmedUpdate(detail, 0, false);
            return true;
        }
        DownloadInfo source = findLocalUpdateSource(EhApplication.getDownloadManager(mContext), detail);
        if (source == null || source.token == null) {
            showTip(R.string.gallery_update_no_downloaded_parent, LENGTH_SHORT);
            return true;
        }
        GalleryUpdatePreviewCheck check = new GalleryUpdatePreviewCheck(mContext, source, detail);
        check.start(result -> { });
        check.handOff();
        startConfirmedUpdate(detail, source.gid, true);
        return true;
    }

    private final class UpdatePreview {
        private final GalleryDetail target;
        private final GalleryUpdateLogDialog.Preview window;
        private GalleryUpdatePreviewCheck task;
        private DownloadInfo source;

        UpdatePreview(GalleryDetail target) {
            this.target = target;
            window = new GalleryUpdateLogDialog.Preview(getEHContext(), target.gid, this::confirm,
                    GalleryDetailScene.this::showGalleryUpdateHistory, GalleryDetailScene.this::showVersionChain,
                    this::release);
        }

        void check() {
            if (task != null) task.cancel();
            window.checking();
            source = findLocalUpdateSource(EhApplication.getDownloadManager(getEHContext()), target);
            if (source == null || source.token == null) {
                window.failed(getString(R.string.gallery_update_no_downloaded_parent), this::check);
                return;
            }
            task = new GalleryUpdatePreviewCheck(getEHContext(), source, target);
            task.start(result -> {
                if (!window.dialog.isShowing()) return;
                if (result.record() != null) window.ready(result.record(), GalleryTimeFormatter.format(target.posted));
                else window.failed(result.error(), this::check);
            });
        }

        private void confirm() {
            if (task == null || source == null) return;
            task.handOff();
            task = null;
            startConfirmedUpdate(target, source.gid, true);
        }

        void close() {
            release();
            window.dialog.dismiss();
        }

        private void release() {
            if (task != null) task.cancel();
            task = null;
            if (updatePreview == this) updatePreview = null;
        }
    }

    /** "View updates": compare this gallery with a parent version online, without any local files. */
    private void showParentUpdatePreview() {
        GalleryDetail detail = mGalleryDetail;
        if (detail == null || getEHContext() == null) return;
        GalleryDetailUrlParser.Result parent = TextUtils.isEmpty(detail.parent)
                ? null : GalleryDetailUrlParser.parse(detail.parent, false);
        if (parent == null || parent.gid <= 0 || TextUtils.isEmpty(parent.token)) {
            showTip(R.string.gallery_history_empty, LENGTH_SHORT);
            return;
        }
        if (mParentUpdatePreview != null) return;
        GalleryInfo source = new GalleryInfo();
        source.gid = parent.gid;
        source.token = parent.token;
        mParentUpdatePreview = new ParentUpdatePreview(detail);
        mParentUpdatePreview.check(source, Long.toString(parent.gid));
    }

    private final class ParentUpdatePreview {
        private final GalleryDetail target;
        private final GalleryUpdateLogDialog.Preview window;
        private GalleryParentChainDialog versions;
        private GalleryUpdatePreviewCheck task;
        private GalleryInfo source;
        private GalleryUpdateRecord record;

        ParentUpdatePreview(GalleryDetail target) {
            this.target = target;
            window = GalleryUpdateLogDialog.Preview.forReading(getEHContext(), target.gid, this::read,
                    GalleryDetailScene.this::showGalleryUpdateHistory, this::chooseVersion, this::release);
        }

        void check(GalleryInfo next, String label) {
            Context context = getEHContext();
            if (context == null) return;
            if (task != null) task.cancel();
            source = next;
            record = null;
            window.source(getString(R.string.gallery_view_updates_source, label));
            window.checking();
            GalleryUpdatePreviewCheck check = GalleryUpdatePreviewCheck.parent(context, next, target);
            task = check;
            check.setProgress(window::progress);
            check.start(result -> {
                if (task != check || !window.dialog.isShowing()) return;
                if (result.record() != null) {
                    record = result.record();
                    window.ready(record, GalleryTimeFormatter.format(target.posted));
                } else {
                    window.failed(result.error(), () -> check(next, label));
                }
            });
        }

        /** Tapping a version compares it here; a long press still opens it. */
        private void chooseVersion() {
            if (versions == null) {
                versions = new GalleryParentChainDialog(GalleryDetailScene.this, mContext, target, item -> {
                    GalleryInfo info = new GalleryInfo();
                    info.gid = item.gid;
                    info.token = item.token;
                    info.pages = item.pages;
                    check(info, TextUtils.isEmpty(item.posted)
                            ? Long.toString(item.gid) : item.gid + " · " + item.posted);
                });
            }
            versions.show();
        }

        private void read() {
            GalleryUpdateRecord current = record;
            GalleryInfo from = source;
            if (current == null || from == null || getActivity2() == null) return;
            GalleryInfo info = mGalleryInfo != null && mGalleryInfo.gid == target.gid ? mGalleryInfo : target;
            Intent intent = new Intent(getActivity2(), GalleryActivity.class);
            intent.putExtra(ReadingHistory.KEY_SOURCE, ReadingHistory.DETAIL);
            intent.setAction(GalleryActivity.ACTION_EH);
            intent.putExtra(GalleryActivity.KEY_GALLERY_INFO, info);
            intent.putExtra(GalleryActivity.KEY_PARENT_PREVIEW_GID, from.gid);
            intent.putExtra(GalleryActivity.KEY_PARENT_PREVIEW_TOKEN, from.token);
            startActivity(intent);
        }

        void close() {
            release();
            window.dialog.dismiss();
        }

        private void release() {
            if (task != null) task.cancel();
            task = null;
            if (versions != null) {
                versions.destroy();
                versions = null;
            }
            if (mParentUpdatePreview == this) mParentUpdatePreview = null;
        }
    }

    private void showVersionChain() {
        if (mGalleryDetail == null || getEHContext() == null) return;
        if (TextUtils.isEmpty(mGalleryDetail.parent)) {
            showTip(R.string.gallery_history_empty, LENGTH_SHORT);
            return;
        }
        if (mParentChainDialog == null) {
            mParentChainDialog = new GalleryParentChainDialog(this, mContext, mGalleryDetail);
        }
        mParentChainDialog.show();
    }

    private void showGalleryUpdateLog() {
        showGalleryUpdateLog(mGalleryUpdateRecord);
    }

    private void showGalleryUpdateLog(GalleryUpdateRecord record) {
        if (record == null || getEHContext() == null) return;
        if (mUpdateLogDialog != null && mUpdateLogDialog.isShowing()) return;
        DownloadInfo local = EhApplication.getDownloadManager(getEHContext()).getDownloadInfo(getGid());
        Runnable read = local != null && local.state == DownloadInfo.STATE_FINISH
                && GalleryUpdateManager.getPlan(local.gid) == null ? () -> readGalleryUpdates(record) : null;
        mUpdateLogDialog = GalleryUpdateLogDialog.show(getEHContext(), record, read,
                this::showGalleryUpdateHistory, this::showVersionChain);
    }

    private void showGalleryUpdateHistory() {
        Context context = getEHContext();
        GalleryDetail detail = mGalleryDetail;
        if (context == null || detail == null) return;
        if (mUpdateLogDialog != null) mUpdateLogDialog.dismiss();
        long gid = detail.gid;
        long firstGid = detail.firstGid != null && detail.firstGid > 0 ? detail.firstGid
                : mGalleryUpdateRecord != null ? mGalleryUpdateRecord.firstGid : 0;
        AlertDialog loading = new AlertDialog.Builder(context)
                .setTitle(R.string.gallery_update_log_history)
                .setMessage(R.string.gallery_update_log_loading)
                .setPositiveButton(android.R.string.cancel, null).create();
        mUpdateLogDialog = loading;
        loading.show();
        Context application = context.getApplicationContext();
        EhApplication.getExecutorService(application).execute(() -> {
            java.util.List<GalleryUpdateRecord> loaded;
            try {
                loaded = GalleryUpdateRecordStore.get(application).findHistory(gid, firstGid);
            } catch (RuntimeException e) {
                android.util.Log.w("GalleryUpdateRecords", "Unable to load update history", e);
                handler.post(() -> {
                    if (mUpdateLogDialog == loading && loading.isShowing()) {
                        loading.dismiss();
                        showTip(R.string.gallery_update_log_unavailable, LENGTH_SHORT);
                    }
                });
                return;
            }
            java.util.List<GalleryUpdateRecord> records = loaded;
            handler.post(() -> {
                if (mUpdateLogDialog != loading || !loading.isShowing() || getEHContext() == null
                        || mGalleryDetail == null || mGalleryDetail.gid != gid) return;
                loading.dismiss();
                AlertDialog.Builder builder = new AlertDialog.Builder(getEHContext())
                        .setTitle(R.string.gallery_update_log_history)
                        .setPositiveButton(android.R.string.ok, null);
                if (records.isEmpty()) builder.setMessage(R.string.gallery_update_history_empty);
                else {
                    CharSequence[] names = new CharSequence[records.size()];
                    for (int i = 0; i < names.length; i++)
                        names[i] = GalleryUpdateLogDialog.historyName(getEHContext(), records.get(i), i + 1);
                    builder.setItems(names, (dialog, index) -> {
                        dialog.dismiss();
                        showGalleryUpdateLog(records.get(index));
                    });
                }
                mUpdateLogDialog = builder.show();
            });
        });
    }

    private void bindGalleryUpdateButtonState() {
        if (mUpdateGallery == null) {
            return;
        }
        switch (mGalleryUpdateButtonState) {
            case GALLERY_UPDATE_BUTTON_UPDATING:
                // The running state is shown on the download button; this one reads the new pages.
                mUpdateGallery.setText(R.string.gallery_read_updates);
                mUpdateGallery.setEnabled(isRunningUpdateReadable());
                break;
            case GALLERY_UPDATE_BUTTON_FAILED:
                mUpdateGallery.setText(R.string.gallery_update_state_failed);
                mUpdateGallery.setEnabled(true);
                break;
            case GALLERY_UPDATE_BUTTON_UPDATED:
                mUpdateGallery.setText(R.string.gallery_update_state_updated);
                mUpdateGallery.setEnabled(false);
                break;
            default:
                mUpdateGallery.setText(R.string.update);
                mUpdateGallery.setEnabled(true);
                break;
        }
        syncDownloadUpdatingText();
    }

    /** Refreshes the download button only when its "updating" label must appear or disappear. */
    private void syncDownloadUpdatingText() {
        if (mDownloadShowsUpdating != isGalleryUpdateRunning()) updateDownloadText();
    }

    private void setGalleryVersionActionVisibility(boolean update, boolean history) {
        mUpdateGallery.setVisibility(update ? View.VISIBLE : View.GONE);
        mGalleryHistory.setVisibility(history ? View.VISIBLE : View.GONE);
        if (mUpdateActionDivider != null) {
            mUpdateActionDivider.setVisibility(update && history ? View.VISIBLE : View.GONE);
        }
        mUpdateActionGroup.setVisibility(update || history ? View.VISIBLE : View.GONE);
        if (!history) {
            mVersionProgressTargetGid = -1L;
            mVersionProgressSourceGid = -1L;
            mVersionProgressGeneration++;
        }
    }

    private void bindGalleryVersionSourceProgress(@NonNull Context context, long targetGid,
                                                  @NonNull DownloadInfo source) {
        if (mVersionProgressTargetGid == targetGid
                && mVersionProgressSourceGid == source.gid) {
            return;
        }
        mVersionProgressTargetGid = targetGid;
        mVersionProgressSourceGid = source.gid;
        final int generation = ++mVersionProgressGeneration;

        int localTotal = Math.max(0, Math.max(source.pages, source.total));
        GalleryUpdateManager.LocalReadingProgress known = mVersionProgressSnapshots.get(source.gid);
        if (known != null) {
            mGalleryHistory.setText(context.getString(R.string.gallery_old_version_progress,
                    known.currentPage, known.totalPages));
        } else if (localTotal > 0) {
            Integer startPage = SpiderQueen.peekStartPage(source.gid);
            int current = startPage != null && startPage > 0 ? Math.min(startPage + 1, localTotal) : 0;
            mGalleryHistory.setText(context.getString(R.string.gallery_old_version_progress, current, localTotal));
        } else {
            mGalleryHistory.setText(R.string.gallery_old_version);
        }

        Context application = context.getApplicationContext();
        String targetToken = getToken();
        EhApplication.getExecutorService(application).execute(() -> {
            GalleryUpdateManager.LocalReadingProgress progress =
                    GalleryUpdateManager.loadLocalReadingProgress(application, source);
            handler.post(() -> {
                GalleryInfo current = getGalleryInfo();
                Context localizedContext = getEHContext();
                if (localizedContext == null || mGalleryHistory == null || current == null
                        || current.gid != targetGid
                        || !TextUtils.equals(current.token, targetToken)
                        || mVersionProgressTargetGid != targetGid
                        || mVersionProgressSourceGid != source.gid
                        || mVersionProgressGeneration != generation) {
                    return;
                }
                if (progress.totalPages <= 0) {
                    if (mVersionProgressSnapshots.get(source.gid) == null) {
                        mGalleryHistory.setText(R.string.gallery_old_version);
                    }
                    return;
                }
                mVersionProgressSnapshots.put(source.gid, progress);
                mGalleryHistory.setText(localizedContext.getString(
                        R.string.gallery_old_version_progress,
                        progress.currentPage, progress.totalPages));
            });
        });
    }

    private void maybeShowMissingVersionInformationTip(DownloadManager manager,
                                                        GalleryDetail detail,
                                                        boolean updateAvailable) {
        if (!updateAvailable && detail.firstGid != null && detail.firstGid > 0L
                && mVersionInfoTipShownForGid != detail.gid
                && manager.hasUnknownGalleryVersionBefore(detail.gid)) {
            mVersionInfoTipShownForGid = detail.gid;
            Toast.makeText(getEHContext(), R.string.gallery_version_information_unavailable,
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onGalleryUpdateStateChanged(long targetGid, int state) {
        handler.post(() -> {
            if (mGalleryUpdateSessionGid != targetGid) {
                if (mGalleryDetail == null || mGalleryDetail.gid != targetGid) return;
            }
            if (state == GalleryUpdateManager.UPDATE_STATE_UPDATED
                    || state == GalleryUpdateManager.UPDATE_STATE_FAILED) invalidateUpdateRecord();
            updateGalleryUpdateButtonState(state);
            updateGalleryVersionActionsVisibility();
        });
    }

    @Override
    public void onAdd(@NonNull DownloadInfo info, @NonNull List<DownloadInfo> list, int position) {
        updateDownloadState();
    }

    @Override
    public void onReplace(@NonNull DownloadInfo newInfo, @NonNull DownloadInfo oldInfo) {
        updateGalleryVersionActionsVisibility();
    }

    @Override
    public void onUpdate(@NonNull DownloadInfo info, @NonNull List<DownloadInfo> list, LinkedList<DownloadInfo> mWaitList) {
        updateDownloadState();
    }

    @Override
    public void onUpdateAll() {
        updateDownloadState();
    }

    @Override
    public void onReload() {
        updateDownloadState();
    }

    @Override
    public void onChange() {
        updateDownloadState();
    }

    @Override
    public void onRemove(@NonNull DownloadInfo info, @NonNull List<DownloadInfo> list, int position) {
        updateDownloadState();
    }

    @Override
    public void onRenameLabel(String from, String to) {
        bindLocalLabel();
    }

    @Override
    public void onUpdateLabels() {
        bindLocalLabel();
    }

    protected void onGetGalleryDetailSuccess(GalleryDetail result) {
        GalleryDetail previous = mRefreshingCachedDetail ? mGalleryDetail : null;
        mRefreshingCachedDetail = false;
        result.fetchedAtElapsed = SystemClock.elapsedRealtime();
        ++mPendingSummaryGeneration;
        ++mOfflineGeneration;
        mOffline = false;
        mOfflineError = null;
        mOfflineDetail = null;
        if (mGalleryDetail == null || mGalleryDetail.gid != result.gid
                || !TextUtils.equals(mGalleryDetail.token, result.token)) {
            if (mGalleryDetail != null) {
                mPendingUpdateLog = false;
                mGalleryUpdateSessionGid = -1L;
                mGalleryUpdateButtonState = GALLERY_UPDATE_BUTTON_AVAILABLE;
            }
            if (mGalleryVersionLookup != null) {
                mGalleryVersionLookup.cancel();
                mGalleryVersionLookup = null;
            }
        }
        if (result.firstGid == null && mGalleryInfo != null
                && mGalleryInfo.gid == result.gid) {
            result.firstGid = mGalleryInfo.firstGid;
        }
        if (result.firstGid == null && TextUtils.isEmpty(result.parent)) {
            result.firstGid = result.gid;
        }
        mGalleryDetail = result;
        if (mFavoriteOverride != null) applyFavoriteStatus(mFavoriteOverride);
        updateDownloadState();
        bindViewSecond(previous);
        adjustViewVisibility(STATE_NORMAL, true);
        Context context = getEHContext();
        if (context != null) {
            EhApplication.getDownloadManager(context).updateGalleryMetadata(result);
        }
        List<Runnable> pending = new ArrayList<>(mPendingDetailActions.values());
        mPendingDetailActions.clear();
        for (Runnable action : pending) action.run();
    }

    protected void onGetGalleryDetailFailure(Exception e) {
        boolean background = mRefreshingCachedDetail;
        mRefreshingCachedDetail = false;
        mPendingDetailActions.clear();
        e.printStackTrace();
        if (mGalleryDetail != null && !mOffline) {
            ++mOfflineGeneration;
            adjustViewVisibility(STATE_NORMAL, false);
            if (!background) showTip(ExceptionUtils.getReadableString(e), LENGTH_LONG);
            return;
        }
        Context context = getEHContext();
        if (null != context && null != mTip) {
            loadOfflineDetail(e);
        }
    }

    private void onRateGallerySuccess(RateGalleryParser.Result result) {
        if (mGalleryDetail != null) {
            mGalleryDetail.rating = result.rating;
            mGalleryDetail.ratingCount = result.ratingCount;
        }

        // Update UI
        if (mRatingText != null && mRating != null) {
            mRatingText.setContentDescription(null);
            String ratingText = getAllRatingText(result.rating, result.ratingCount);
            reserveRatingTextWidth(mRatingText.getPaint().measureText(ratingText));
            mRatingText.setText(ratingText);
            mRating.setRating(result.rating);
        }
    }

    private void onModifyFavoritesSuccess(GalleryInfo info) {
        mModifingFavorites = false;
        mFavoriteOverride = info;
        applyFavoriteStatus(info);
        updateFavoriteDrawable();
    }

    private void applyFavoriteStatus(GalleryInfo info) {
        for (GalleryInfo target : new GalleryInfo[]{mGalleryInfo, mGalleryDetail}) {
            if (target == null || target.gid != info.gid) continue;
            target.favoriteSlot = info.favoriteSlot;
            target.favoriteName = info.favoriteName;
            if (target instanceof GalleryDetail detail) detail.isFavorited = info.favoriteSlot >= 0;
        }
    }

    private void onModifyFavoritesFailure(boolean addOrRemove) {
        mModifingFavorites = false;
    }

    private void onModifyFavoritesCancel(boolean addOrRemove) {
        mModifingFavorites = false;
    }

    private record ExitTransaction(View mThumb) implements TransitionHelper {

        @Override
            public boolean onTransition(Context context,
                                        FragmentTransaction transaction, Fragment exit, Fragment enter) {
                if (!(enter instanceof GalleryListScene) && !(enter instanceof DownloadsScene) &&
                        !(enter instanceof FavoritesScene) && !(enter instanceof HistoryScene)) {
                    return false;
                }

                String transitionName = ViewCompat.getTransitionName(mThumb);
                if (transitionName != null) {
                    exit.setSharedElementReturnTransition(
                            TransitionInflater.from(context).inflateTransition(R.transition.trans_move));
                    exit.setExitTransition(
                            TransitionInflater.from(context).inflateTransition(R.transition.trans_fade));
                    enter.setSharedElementEnterTransition(
                            TransitionInflater.from(context).inflateTransition(R.transition.trans_move));
                    enter.setEnterTransition(
                            TransitionInflater.from(context).inflateTransition(R.transition.trans_fade));
                    transaction.addSharedElement(mThumb, transitionName);
                }
                return true;
            }
        }

    private static class OpenGalleryPreviewsFromDrawer implements TransitionHelper {

        @Override
        public boolean onTransition(Context context, FragmentTransaction transaction,
                                    Fragment exit, Fragment enter) {
            if (!(enter instanceof GalleryPreviewsScene)) {
                return false;
            }

            exit.setSharedElementEnterTransition(null);
            exit.setSharedElementReturnTransition(null);
            exit.setEnterTransition(null);
            exit.setExitTransition(null);
            enter.setSharedElementEnterTransition(null);
            enter.setSharedElementReturnTransition(null);
            enter.setEnterTransition(null);
            enter.setExitTransition(null);
            transaction.setCustomAnimations(0, 0);
            return true;
        }
    }

    private static class ModifyFavoritesListener extends EhCallback<GalleryDetailScene, Void> {

        private final boolean mAddOrRemove;
        private final GalleryInfo mInfo;

        /**
         * @param addOrRemove false for add, true for remove
         */
        public ModifyFavoritesListener(Context context, int stageId, String sceneTag, boolean addOrRemove, GalleryInfo info) {
            super(context, stageId, sceneTag);
            mAddOrRemove = addOrRemove;
            mInfo = info;
        }

        @Override
        public void onSuccess(Void result) {
            showTip(mAddOrRemove ? R.string.remove_from_favorite_success :
                    R.string.add_to_favorite_success, LENGTH_SHORT);
            GalleryDetailScene scene = getScene();
            if (scene != null) {
                scene.onModifyFavoritesSuccess(mInfo);
            }
        }

        @Override
        public void onFailure(Exception e) {
            showTip(mAddOrRemove ? R.string.remove_from_favorite_failure :
                    R.string.add_to_favorite_failure, LENGTH_LONG);
            GalleryDetailScene scene = getScene();
            if (scene != null) {
                scene.onModifyFavoritesFailure(mAddOrRemove);
            }
        }

        @Override
        public void onCancel() {
            GalleryDetailScene scene = getScene();
            if (scene != null) {
                scene.onModifyFavoritesCancel(mAddOrRemove);
            }
        }

        @Override
        public boolean isInstance(SceneFragment scene) {
            return scene instanceof GalleryDetailScene;
        }
    }

    private static class DownloadArchiveListener extends EhCallback<GalleryDetailScene, Void> {

        public DownloadArchiveListener(Context context, int stageId, String sceneTag) {
            super(context, stageId, sceneTag);
        }

        @Override
        public void onSuccess(Void result) {
            showTip(R.string.download_archive_started, LENGTH_SHORT);
        }

        @Override
        public void onFailure(Exception e) {
            if (e instanceof NoHAtHClientException) {
                showTip(R.string.download_h_h_failure_no_hath, LENGTH_LONG);
            } else {
                showTip(R.string.download_archive_failure, LENGTH_LONG);
            }
        }

        @Override
        public void onCancel() {
        }

        @Override
        public boolean isInstance(SceneFragment scene) {
            return scene instanceof GalleryDetailScene;
        }
    }

    private class ArchiveListDialogHelper implements AdapterView.OnItemClickListener,
            DialogInterface.OnDismissListener, EhClient.Callback<Pair<String, Pair<String, String>[]>> {

        @Nullable
        private ProgressView mProgressView;
        @Nullable
        private TextView mErrorText;
        @Nullable
        private ListView mListView;
        @Nullable
        private EhRequest mRequest;
        @Nullable
        private Dialog mDialog;

        public void setDialog(@Nullable Dialog dialog, String url) {
            if (dialog == null) {
                return;
            }
            mDialog = dialog;
            mProgressView = (ProgressView) ViewUtils.$$(dialog, R.id.progress);
            mErrorText = (TextView) ViewUtils.$$(dialog, R.id.text);
            mListView = (ListView) ViewUtils.$$(dialog, R.id.list_view);
            mListView.setOnItemClickListener(this);

            Context context = getEHContext();
            if (context != null) {
                if (mArchiveList == null) {
                    mErrorText.setVisibility(View.GONE);
                    mListView.setVisibility(View.GONE);
                    mRequest = new EhRequest().setMethod(EhClient.METHOD_ARCHIVE_LIST)
                            .setArgs(url, mGid, mToken)
                            .setCallback(this);
                    assert mRequest != null;
                    EhApplication.getEhClient(context).execute(mRequest);
                } else {
                    bind(mArchiveList);
                }
            }
        }

        private void bind(Pair<String, String>[] data) {
            if (null == mDialog || null == mProgressView || null == mErrorText || null == mListView) {
                return;
            }

            if (0 == data.length) {
                mProgressView.setVisibility(View.GONE);
                mErrorText.setVisibility(View.VISIBLE);
                mListView.setVisibility(View.GONE);
                mErrorText.setText(R.string.no_archives);
            } else {
                String[] nameArray = new String[data.length];
                for (int i = 0, n = data.length; i < n; i++) {
                    nameArray[i] = data[i].second;
                }
                mProgressView.setVisibility(View.GONE);
                mErrorText.setVisibility(View.GONE);
                mListView.setVisibility(View.VISIBLE);
                mListView.setAdapter(new ArrayAdapter<>(mDialog.getContext(), R.layout.item_select_dialog, nameArray));
            }
        }

        @Override
        public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
            Context context = getEHContext();
            MainActivity activity = getActivity2();
            if (null != context && null != activity && null != mArchiveList && position < mArchiveList.length) {
                if (mGalleryDetail == null)
                    return;
                String res = mArchiveList[position].first;
                EhRequest request = new EhRequest();
                request.setMethod(EhClient.METHOD_DOWNLOAD_ARCHIVE);
                request.setArgs(mGalleryDetail.gid, mGalleryDetail.token, mArchiveFormParamOr, res);
                request.setCallback(new DownloadArchiveListener(context, activity.getStageId(), getTag()));
                EhApplication.getEhClient(context).execute(request);
            }

            if (mDialog != null) {
                mDialog.dismiss();
                mDialog = null;
            }
        }

        @Override
        public void onDismiss(DialogInterface dialog) {
            if (mRequest != null) {
                mRequest.cancel();
                mRequest = null;
            }
            mDialog = null;
            mProgressView = null;
            mErrorText = null;
            mListView = null;
        }

        @Override
        public void onSuccess(Pair<String, Pair<String, String>[]> result) {
            if (mRequest != null) {
                mRequest = null;
                mArchiveFormParamOr = result.first;
                mArchiveList = result.second;
                bind(result.second);
            }
        }

        @Override
        public void onFailure(Exception e) {
            mRequest = null;
            Context context = getEHContext();
            if (null != context && null != mProgressView && null != mErrorText && null != mListView) {
                mProgressView.setVisibility(View.GONE);
                mErrorText.setVisibility(View.VISIBLE);
                mListView.setVisibility(View.GONE);
                mErrorText.setText(ExceptionUtils.getReadableString(e));
            }
        }

        @Override
        public void onCancel() {
            mRequest = null;
        }
    }

    private class RateDialogHelper implements GalleryRatingBar.OnUserRateListener,
            DialogInterface.OnClickListener {

        @Nullable
        private GalleryRatingBar mRatingBar;
        @Nullable
        private TextView mRatingText;

        public void setDialog(Dialog dialog, float rating) {
            mRatingText = (TextView) ViewUtils.$$(dialog, R.id.rating_text);
            mRatingBar = (GalleryRatingBar) ViewUtils.$$(dialog, R.id.rating_view);
            mRatingText.setText(getRatingText(rating, getResources2()));
            mRatingBar.setRating(rating);
            mRatingBar.setOnUserRateListener(this);
        }

        @Override
        public void onUserRate(float rating) {
            if (null != mRatingText) {
                mRatingText.setText(getRatingText(rating, getResources2()));
            }
        }

        @Override
        public void onClick(DialogInterface dialog, int which) {
            if (which != DialogInterface.BUTTON_POSITIVE || mRatingBar == null) {
                return;
            }
            submitRating(mRatingBar.getRating());
        }
    }

    private void submitRating(float rating) {
        Context context = getEHContext();
        MainActivity activity = getActivity2();
        if (context == null || activity == null) return;
        if (awaitDetail(R.id.rating_group, () -> submitRating(rating))) return;
        if (mGalleryDetail.apiUid < 0 || TextUtils.isEmpty(mGalleryDetail.apiKey)) {
            showTip(R.string.sign_in_first, LENGTH_LONG);
            return;
        }
        EhRequest request = new EhRequest()
                .setMethod(EhClient.METHOD_GET_RATE_GALLERY)
                .setArgs(mGalleryDetail.apiUid, mGalleryDetail.apiKey,
                        mGalleryDetail.gid, mGalleryDetail.token, rating)
                .setCallback(new RateGalleryListener(context,
                        activity.getStageId(), getTag(), mGalleryDetail.gid));
        EhApplication.getEhClient(context).execute(request);
    }

    private static class RateGalleryListener extends EhCallback<GalleryDetailScene, RateGalleryParser.Result> {

        private final long mGid;

        public RateGalleryListener(Context context, int stageId, String sceneTag, long gid) {
            super(context, stageId, sceneTag);
            mGid = gid;
        }

        @Override
        public void onSuccess(RateGalleryParser.Result result) {
            showTip(R.string.rate_successfully, LENGTH_SHORT);

            GalleryDetailScene scene = getScene();
            if (scene != null) {
                scene.onRateGallerySuccess(result);
            } else {
                // Update rating in cache
                GalleryDetail gd = EhApplication.getGalleryDetailCache(getApplication()).get(mGid);
                if (gd != null) {
                    gd.rating = result.rating;
                    gd.ratingCount = result.ratingCount;
                }
            }
        }

        @Override
        public void onFailure(Exception e) {
            e.printStackTrace();
            showTip(R.string.rate_failed, LENGTH_LONG);
        }

        @Override
        public void onCancel() {
        }

        @Override
        public boolean isInstance(SceneFragment scene) {
            return scene instanceof GalleryDetailScene;
        }
    }
}
