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

import static com.hippo.ehviewer.ui.scene.download.DownloadsScene.LOCAL_GALLERY_INFO_CHANGE;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.StrictMode;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.OrientationEventListener;
import android.view.Surface;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.MimeTypeMap;
import android.widget.ArrayAdapter;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.snackbar.Snackbar;
import com.hippo.android.resource.AttrResources;
import com.hippo.ehviewer.AppConfig;
import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.ReaderKeyProfiles;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.download.GalleryUpdateManager;
import com.hippo.ehviewer.download.GalleryUpdateRecord;
import com.hippo.ehviewer.download.GalleryUpdateRecordStore;
import com.hippo.ehviewer.event.GalleryActivityEvent;
import com.hippo.ehviewer.gallery.ReaderVisits;
import com.hippo.ehviewer.gallery.ArchiveGalleryProvider;
import com.hippo.ehviewer.gallery.DirGalleryProvider;
import com.hippo.ehviewer.gallery.EhGalleryProvider;
import com.hippo.ehviewer.gallery.ExternalImageFileResolver;
import com.hippo.ehviewer.gallery.GalleryProvider2;
import com.hippo.ehviewer.gallery.GalleryResultIndex;
import com.hippo.ehviewer.translation.ReaderTranslationController;
import com.hippo.ehviewer.gallery.ImportedGalleryProgress;
import com.hippo.ehviewer.gallery.LocalGalleryHistory;
import com.hippo.ehviewer.gallery.ReadingHistory;
import com.hippo.ehviewer.gallery.LocalFolderGalleryProvider;
import com.hippo.ehviewer.gallery.LocalFolderGallerySource;
import com.hippo.ehviewer.gallery.SingleImageGalleryProvider;
import com.hippo.ehviewer.gallery.UpdatedGalleryProvider;
import com.hippo.ehviewer.gallery.RangeGalleryProvider;
import com.hippo.ehviewer.download.GalleryDownloadRangeStore;
import android.provider.DocumentsContract;
import com.hippo.ehviewer.widget.GalleryGuideView;
import com.hippo.ehviewer.widget.GalleryHeader;
import com.hippo.ehviewer.widget.ReversibleSeekBar;
import com.hippo.ehviewer.widget.TouchThroughSeekBar;
import com.hippo.ehviewer.widget.ReaderKeyProfileDrawable;
import com.hippo.lib.glgallery.GalleryProvider;
import com.hippo.lib.glgallery.GalleryPageView;
import com.hippo.lib.glgallery.GalleryView;
import com.hippo.lib.glgallery.ReaderKeyMap;
import com.hippo.lib.glgallery.SimpleAdapter;
import com.hippo.lib.glview.view.GLRootView;
import com.hippo.lib.glview.image.ImageTexture;
import com.hippo.unifile.UniFile;
import com.hippo.ehviewer.util.ReadingRefreshRate;
import com.hippo.util.ExceptionUtils;
import com.hippo.util.SystemUiHelper;
import com.hippo.widget.ColorView;
import com.hippo.lib.yorozuya.AnimationUtils;
import com.hippo.lib.yorozuya.ConcurrentPool;
import com.hippo.lib.yorozuya.IOUtils;
import com.hippo.lib.yorozuya.MathUtils;
import com.hippo.lib.yorozuya.ResourcesUtils;
import com.hippo.lib.yorozuya.SimpleAnimatorListener;
import com.hippo.lib.yorozuya.SimpleHandler;
import com.hippo.lib.yorozuya.ViewUtils;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.Executors;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLContext;
import javax.microedition.khronos.egl.EGLDisplay;

public class GalleryActivity extends EhActivity implements SeekBar.OnSeekBarChangeListener,
        GalleryView.Listener, ImageTexture.PlaybackListener {

    private static final String TAG = "GalleryActivity";
    private boolean mReadingHistoryRecorded;

    public static final String ACTION_DIR = "dir";
    public static final String ACTION_EH = "eh";
    public static final String ACTION_LOCAL_FOLDER = "local_folder";

    public static final String KEY_ACTION = "action";
    public static final String KEY_FILENAME = "filename";
    public static final String KEY_LOCAL_RESUME_FILENAME = "local_resume_filename";
    public static final String KEY_URI = "uri";
    public static final String KEY_GALLERY_INFO = "gallery_info";
    public static final String DATA_IN_EVENT = "data_in_event";
    public static final String KEY_PAGE = "page";
    public static final String KEY_CURRENT_INDEX = "current_index";
    public static final String KEY_UPDATE_RECORD_TIME = "update_record_time";
    public static final String KEY_UPDATE_RECORD_GID = "update_record_gid";
    public static final String KEY_RANGE_READER_MODE = "range_reader_mode";
    /** "View updates": read only the pages added since this parent version, loaded online. */
    public static final String KEY_PARENT_PREVIEW_GID = "parent_preview_gid";
    public static final String KEY_PARENT_PREVIEW_TOKEN = "parent_preview_token";
    private static final String KEY_RANGE_SOURCE_PAGE = "range_source_page";
    private boolean mRangeReaderMode;
    private boolean mResumeTranslation;
    private boolean mResumeSuperResolution;
    private static final String KEY_UPDATE_SOURCE_PAGE = "update_source_page";
    private static final String KEY_READER_UPDATE_RECORD_GID = "reader_update_record_gid";
    private static final String KEY_READER_UPDATE_RECORD_TIME = "reader_update_record_time";
    private static final String KEY_RESUME_SUPER_RESOLUTION = "resume_super_resolution";
    private static final String KEY_RESUME_TRANSLATION = "resume_translation";
    private static final String KEY_READER_MODE_SWITCH = "reader_mode_switch";
    private long mUpdateRecordGid;
    private long mUpdateRecordTime;
    private long mParentPreviewGid;
    @Nullable private String mParentPreviewToken;
    private boolean mPendingUpdateStart;
    @Nullable private GalleryUpdateRecord mReaderUpdateRecord;
    private boolean mReaderUpdateRecordLoaded;
    @Nullable private ArrayAdapter<CharSequence> mPageDialogItems;
    @Nullable private Intent mPendingReaderModeSwitch;
    private boolean mReaderModeSwitchLoading;
    private static final String KEY_ANIMATED_WEBP_GALLERY_PLAYING =
            "animated_webp_gallery_playing";
    private static final String KEY_ANIMATED_WEBP_GALLERY_SPEED =
            "animated_webp_gallery_speed";

    private static final long SLIDER_ANIMATION_DURING = 150;
    private static final long HIDE_SLIDER_DELAY = 3000;
    private static final long LONG_PRESS_SAVE_DEBOUNCE_MS = 1000L;
    private static final long SAVE_NOTICE_DURATION_MS = 3500L;
    private static final long SAVE_NOTICE_ENTER_DURATION_MS = 300L;
    private static final long SAVE_NOTICE_REPEAT_DURATION_MS = 320L;
    private static final long SAVE_NOTICE_EXIT_DURATION_MS = 200L;
    private static final float ORIENTATION_SWIPE_MIN_SCREEN_FRACTION = 0.08f;
    private static final float ORIENTATION_SWIPE_DIRECTION_RATIO = 1.25f;
    private static final long ORIENTATION_SWIPE_UNDO_WINDOW_MS = 3_000L;
    private static final double ANIMATED_WEBP_RELATIVE_SEEK_GAIN = 2.0;
    private static final int WRITE_REQUEST_CODE = 43;
    private static final int IMAGE_FOLDER_REQUEST_CODE = 44;
    public static final String KEY_LOCAL_SELECTED_IMAGE_URI = "selected_image_uri";

    private String mAction;
    private String mFilename;
    private Uri mUri;
    private GalleryInfo mGalleryInfo;
    private int mPage;
    private String mCacheFileName;
    private java.util.function.Consumer<Boolean> mImageSaveToCallback;
    private boolean mExternalImage;
    private boolean mPendingExternalImageStart;
    @Nullable
    private String mLocalGalleryDirectory;
    @Nullable
    private LocalGalleryHistory.Entry mLocalGalleryResumeEntry;
    private int mCurrentLocalGalleryHistoryPage = -1;
    @Nullable
    private Snackbar mLocalGalleryHistorySnackbar;

    @Nullable
    private GLRootView mGLRootView;
    private boolean mGlFallbackShown;
    @Nullable
    private GalleryView mGalleryView;
    @Nullable
    private GalleryProvider2 mGalleryProvider;
    private ReaderTranslationController mTranslationController;
    @Nullable private com.hippo.ehviewer.gallery.ReaderOriginalController mOriginalController;
    private com.hippo.ehviewer.gallery.ReaderExistingResults mExistingResults;
    private com.hippo.ehviewer.superresolution.ReaderSuperResolutionController mSuperResolutionController;
    @Nullable
    private GalleryAdapter mGalleryAdapter;

    @Nullable
    private SystemUiHelper mSystemUiHelper;
    private boolean mShowSystemUi;

    @Nullable
    private ColorView mMaskView;
    @Nullable
    private View mClock;
    @Nullable
    private TextView mProgress;
    @Nullable
    private View mBattery;
    @Nullable
    private View mQuickSettingsPanel;
    @Nullable
    private ImageButton mQuickScreenOrientation;
    @Nullable
    private ImageButton mQuickReadingDirection;
    @Nullable
    private ImageButton mQuickReaderKeyProfile;
    // @Nullable
    // private ImageButton mQuickDirectSave;
    // @Nullable
    // private ImageButton mQuickPageTurn;
    @Nullable
    private ImageButton mQuickAnimatedWebp;
    @Nullable
    private View mSeekBarPanel;
    @Nullable
    private ImageView mAutoTransferButton;
    @Nullable
    private TextView mLeftText;
    @Nullable
    private TextView mRightText;
    @Nullable
    private ReversibleSeekBar mSeekBar;
    private ReaderPagePreview mPagePreview;
    private boolean mPageSeeking;
    private boolean mDismissingPagePreviewTouch;
    @Nullable
    private View mSaveNotice;
    @Nullable
    private ImageView mSaveNoticeIcon;
    @Nullable
    private UniFile mSaveNoticeUndoFile;
    private int mSaveNoticeUndoPage = -1;
    @Nullable
    private View mAnimatedWebpPanel;
    @Nullable
    private View mAnimatedWebpControls;
    @Nullable
    private TextView mAnimatedWebpTime;
    @Nullable
    private TouchThroughSeekBar mAnimatedWebpSeek;
    @Nullable
    private ImageButton mAnimatedWebpPlayPause;
    @Nullable
    private TextView mAnimatedWebpSpeed;
    @Nullable
    private ImageButton mAnimatedWebpSequential;
    @Nullable
    private ImageButton mAnimatedWebpStallWarning;
    @Nullable
    private volatile ImageTexture mAnimatedWebpTexture;
    // These are the gallery's user choices; individual textures only own position.
    private boolean mAnimatedWebpGalleryPlaying = true;
    private float mAnimatedWebpGallerySpeed = 1.0f;
    private final WeakHashMap<ImageTexture, AnimatedPagePlayback> mAnimatedPagePlayback =
            new WeakHashMap<>();

    private static final class AnimatedPagePlayback {
        final AnimatedWebpVisibilityPolicy visibility = new AnimatedWebpVisibilityPolicy();
    }
    @Nullable
    private ImageTexture mAnimatedWebpStallWarningTexture;
    @Nullable
    private ImageTexture mAnimatedWebpLongPressTexture;
    private boolean mAnimatedWebpLongPressActive;
    @Nullable
    private TextView mAnimatedWebpLongPressNotice;
    @Nullable
    private AnimatedWebpLongPressSpeed mAnimatedWebpLongPressSpeedSelection;
    private volatile int mReaderOrientationSwipe = ReaderKeyProfiles.SWIPE_DOWN;
    // Guarded by this, including the callbacks made on the GL thread.
    private boolean mAnimatedWebpLongPressTouchDown;
    private boolean mAnimatedWebpLongPressCaptured;
    private float mAnimatedWebpLongPressTouchX;
    private float mAnimatedWebpLongPressTouchY;
    private volatile boolean mAnimatedWebpLifecycleResumed;
    private volatile int mAnimatedWebpLifecycleGeneration;
    private volatile boolean mAnimatedWebpSeeking;
    private volatile boolean mAnimatedWebpSeekAwaitingFrame;
    private long mAnimatedWebpSeekRequestId;
    private volatile boolean mAnimatedWebpProgressVisible;
    private int mAnimatedWebpRequestedPosition;
    private boolean mAnimatedWebpTouchCandidate;
    private boolean mAnimatedWebpTouchDragging;
    private float mAnimatedWebpTouchDownX;
    private float mAnimatedWebpTouchDownY;
    private int mAnimatedWebpTouchStartPosition;
    private boolean mAnimatedWebpSeekBarTouchActive;
    private boolean mAnimatedWebpSeekBarTouchDragging;
    private float mAnimatedWebpSeekBarTouchDownX;
    private float mAnimatedWebpSeekBarTouchDownY;
    private int mAnimatedWebpSeekBarTouchStartPosition;
    private int mAnimatedWebpTouchSlop;
    private boolean mOrientationSwipeCandidate;
    private boolean mOrientationSwipeActive;
    private long mOrientationSwipeUndoUntil;
    private float mOrientationSwipeDownX;
    private float mOrientationSwipeDownY;
    @Nullable
    private OrientationEventListener mOrientationEventListener;
    private int mDeviceOrientation = OrientationEventListener.ORIENTATION_UNKNOWN;
    private boolean mPendingLandscapeSensorOrientation;
    private boolean mNaturalLandscapeForSwipe;
    @Nullable
    private ImageTexture mAnimatedWebpReloadSourceTexture;
    @Nullable
    private ColorStateList mPageSliderDefaultProgressTint;
    @Nullable
    private ColorStateList mPageSliderDefaultProgressBackgroundTint;
    @Nullable
    private ColorStateList mPageSliderDefaultSecondaryProgressTint;
    @Nullable
    private ColorStateList mPageSliderDefaultThumbTint;
    @Nullable
    private Drawable.ConstantState mPageSliderDefaultProgressDrawableState;
    @Nullable
    private Drawable.ConstantState mPageSliderDefaultThumbDrawableState;
    private boolean mPageSliderAnimatedTintApplied;

    private ObjectAnimator mSeekBarPanelAnimator;
    private ObjectAnimator mQuickSettingsAnimator;
    @Nullable
    private AnimatorSet mSaveNoticeAnimator;

    private int mLayoutMode;
    private int mSize;
    private int mCurrentIndex;
    private long mLastLongPressSaveAt;
    private int mLastLongPressSaveIndex = -1;
    private int mSaveNoticeGeneration;
    // One accepted save/undo at a time; file I/O never runs on the UI thread.
    private boolean mImageFileOperationPending;
    private final ThreadPoolExecutor mImageFileExecutor = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1),
            runnable -> new Thread(runnable, "GalleryImageSave"));

    private boolean canFinish = false;
    private boolean autoTransferring = false;

    private final ConcurrentPool<NotifyTask> mNotifyTaskPool = new ConcurrentPool<>(3);

    private ScheduledExecutorService transferService = Executors.newSingleThreadScheduledExecutor();
    private final Handler transHandle = new Handler(Looper.getMainLooper());
    private final Handler mAnimatedWebpHandler = new Handler(Looper.getMainLooper());
    private final Object mAnimatedWebpUiUpdateLock = new Object();
    private ImageTexture mAnimatedWebpUiUpdateTexture;
    private boolean mAnimatedWebpUiStateChanged;
    private int mAnimatedWebpUiUpdateGeneration;
    private long mAnimatedWebpLastUiUpdateAt;
    private final Runnable mAnimatedWebpUiUpdater = this::dispatchAnimatedWebpUiUpdate;
    private final Runnable mAnimatedWebpLongPressNoticeUpdater =
            this::updateAnimatedWebpLongPressNotice;
    private final ValueAnimator.AnimatorUpdateListener mUpdateSliderListener = new ValueAnimator.AnimatorUpdateListener() {
        @Override
        public void onAnimationUpdate(ValueAnimator animation) {
            if (null != mSeekBarPanel) {
                mSeekBarPanel.requestLayout();
            }
            if (null != mQuickSettingsPanel) {
                mQuickSettingsPanel.requestLayout();
            }
            updateTranslationProgressPosition();
        }
    };

    private final SimpleAnimatorListener mShowSliderListener = new SimpleAnimatorListener() {
        @Override
        public void onAnimationEnd(Animator animation) {
            mSeekBarPanelAnimator = null;
            mQuickSettingsAnimator = null;
        }
    };

    private final SimpleAnimatorListener mHideSliderListener = new SimpleAnimatorListener() {
        @Override
        public void onAnimationEnd(Animator animation) {
            boolean pageSliderWasVisible = mSeekBarPanel != null &&
                    mSeekBarPanel.getVisibility() == View.VISIBLE;
            mSeekBarPanelAnimator = null;
            if (mSeekBarPanel != null) {
                mSeekBarPanel.setVisibility(View.INVISIBLE);
            }
            mQuickSettingsAnimator = null;
            if (mQuickSettingsPanel != null) {
                mQuickSettingsPanel.setVisibility(View.INVISIBLE);
            }
            updateTranslationProgressPosition();
            if (pageSliderWasVisible) {
                updateAnimatedWebpUi();
            }
        }
    };

    private final Runnable mHideSliderRunnable = new Runnable() {
        @Override
        public void run() {
            if (mSeekBarPanel != null) {
                hideSlider(mSeekBarPanel, mSeekBarPanelAnimator);
                hideSlider(mQuickSettingsPanel, mQuickSettingsAnimator);
            }
        }
    };

    private final Runnable mHideSaveNoticeRunnable = this::hideSaveNotice;

    @Override
    protected int getThemeResId(int theme) {
        switch (theme) {
            case Settings.THEME_LIGHT:
            default:
                return R.style.AppTheme_Gallery;
            case Settings.THEME_DARK:
                return R.style.AppTheme_Gallery_Dark;
            case Settings.THEME_BLACK:
                return R.style.AppTheme_Gallery_Black;
        }
    }

    private void buildProvider() {
        if (mGalleryProvider != null) {
            return;
        }

        mExternalImage = false;
        mLocalGalleryDirectory = null;
        mLocalGalleryResumeEntry = null;

        if (ACTION_DIR.equals(mAction)) {
            if (mFilename != null) {
                File directory = new File(mFilename);
                mLocalGalleryDirectory = directoryHistoryKey(directory);
                String resumeFilename = getIntent().getStringExtra(KEY_LOCAL_RESUME_FILENAME);
                mGalleryProvider = new DirGalleryProvider(UniFile.fromFile(directory),
                        resumeFilename, true);
            }
        } else if (ACTION_LOCAL_FOLDER.equals(mAction)) {
            if (mFilename != null) {
                mGalleryProvider = new LocalFolderGalleryProvider(this, mFilename,
                        getIntent().getParcelableExtra(KEY_LOCAL_SELECTED_IMAGE_URI),
                        getIntent().getStringExtra(KEY_LOCAL_RESUME_FILENAME));
            }
        } else if (ACTION_EH.equals(mAction)) {
            if (mGalleryInfo != null) {
                GalleryDownloadRangeStore.get(this);
                mRangeReaderMode = mUpdateRecordTime <= 0 && mParentPreviewGid <= 0
                        && (getIntent().hasExtra(KEY_RANGE_READER_MODE)
                        ? getIntent().getBooleanExtra(KEY_RANGE_READER_MODE, false)
                        : GalleryDownloadRangeStore.isRange(mGalleryInfo.gid));
                getIntent().putExtra(KEY_RANGE_READER_MODE, mRangeReaderMode);
                // While the update is running, new pages are fetched on demand like a normal download.
                boolean updateRunning = mUpdateRecordTime > 0
                        && GalleryUpdateManager.getPlan(mGalleryInfo.gid) != null;
                mGalleryProvider = mParentPreviewGid > 0
                        ? EhGalleryProvider.forParentPreview(this, mGalleryInfo,
                                mParentPreviewGid, mParentPreviewToken)
                        : updateRunning
                        ? new EhGalleryProvider(this, mGalleryInfo, mUpdateRecordTime)
                        : mUpdateRecordTime > 0
                        ? new UpdatedGalleryProvider(this, mGalleryInfo,
                                mUpdateRecordGid, mUpdateRecordTime,
                                getIntent().getIntExtra(KEY_UPDATE_SOURCE_PAGE, -1))
                        : mRangeReaderMode ? new RangeGalleryProvider(this, mGalleryInfo,
                                getIntent().getIntExtra(KEY_RANGE_SOURCE_PAGE, mPage))
                        : new EhGalleryProvider(this, mGalleryInfo);
                if (mRangeReaderMode) { mPage = -1; mPendingUpdateStart = true; }
                loadReaderUpdateRecord();
            }
        } else if (Intent.ACTION_VIEW.equals(mAction)) {
            if (mUri != null) {
                if (ExternalImageFileResolver.isImageUri(this, mUri, getIntent().getType())) {
                    File imageFile = ExternalImageFileResolver.resolve(this, mUri);
                    File parent = imageFile != null ? imageFile.getParentFile() : null;
                    if (imageFile != null && ExternalImageFileResolver.isSupportedImageName(imageFile.getName())
                            && ExternalImageFileResolver.isReadableDirectory(parent)) {
                        mExternalImage = true;
                        mLocalGalleryDirectory = directoryHistoryKey(parent);
                        mLocalGalleryResumeEntry = LocalGalleryHistory.get(
                                getApplicationContext(), mLocalGalleryDirectory);
                        mGalleryProvider = new DirGalleryProvider(
                                UniFile.fromFile(parent), imageFile.getName());
                    } else {
                        mGalleryProvider = new SingleImageGalleryProvider(this, mUri, getIntent().getType());
                    }
                } else {
                    mGalleryProvider = new ArchiveGalleryProvider(this, mUri);
                }
            }
        }
        if (mGalleryProvider != null && !mReadingHistoryRecorded) {
            mReadingHistoryRecorded = true;
            Intent visit = new Intent(getIntent()).setAction(mAction).setDataAndType(mUri, getIntent().getType());
            visit.putExtra(KEY_FILENAME, mFilename);
            visit.putExtra(KEY_GALLERY_INFO, mGalleryInfo);
            visit.putExtra(KEY_PAGE, mPage);
            try {
                ReadingHistory.record(getApplicationContext(), visit);
            } catch (RuntimeException e) {
                Log.w(TAG, "Unable to record reader visit", e);
            }
        }
    }

    @NonNull
    private static String directoryHistoryKey(@NonNull File directory) {
        try {
            return directory.getCanonicalPath();
        } catch (IOException ignored) {
            return directory.getAbsolutePath();
        }
    }

    private void showLocalGalleryHistoryPrompt(int selectedPage) {
        if (!(mGalleryProvider instanceof DirGalleryProvider)
                || mLocalGalleryDirectory == null
                || mLocalGalleryResumeEntry == null) {
            return;
        }

        DirGalleryProvider provider = (DirGalleryProvider) mGalleryProvider;
        int historyPage = provider.findPageAtOrBeforeFilename(mLocalGalleryResumeEntry.filename);
        if (historyPage < 0) {
            mLocalGalleryResumeEntry = null;
            return;
        }
        if (historyPage == selectedPage) {
            return;
        }

        View root = findViewById(R.id.main);
        if (root == null) {
            return;
        }
        Snackbar snackbar = Snackbar.make(
                root, R.string.local_gallery_resume_prompt, Snackbar.LENGTH_LONG);
        View.OnClickListener jumpListener = view -> {
            if (mGalleryView != null && historyPage < mSize) {
                mGalleryView.setCurrentPage(historyPage);
            }
            snackbar.dismiss();
        };
        snackbar.setAction(R.string.local_gallery_resume_action, jumpListener);
        snackbar.getView().setOnClickListener(jumpListener);
        mLocalGalleryHistorySnackbar = snackbar;
        snackbar.show();
    }

    private void updateLocalGalleryHistoryPage(int page) {
        if (mLocalGalleryDirectory == null
                || !(mGalleryProvider instanceof DirGalleryProvider)) {
            return;
        }
        mCurrentLocalGalleryHistoryPage = page;
    }

    private void persistLocalGalleryHistoryNow() {
        int page = mCurrentLocalGalleryHistoryPage;
        if (page < 0 || mLocalGalleryDirectory == null
                || !(mGalleryProvider instanceof DirGalleryProvider)) {
            return;
        }
        String filename = ((DirGalleryProvider) mGalleryProvider).getFilename(page);
        if (filename == null) {
            return;
        }
        LocalGalleryHistory.put(getApplicationContext(), mLocalGalleryDirectory, filename);
        mCurrentLocalGalleryHistoryPage = -1;
    }

    private boolean isImportedGallery() {
        return mGalleryInfo instanceof DownloadInfo
                && ImportedGalleryProgress.isImportedGallery((DownloadInfo) mGalleryInfo);
    }

    private void persistImportedGalleryProgressNow() {
        if (mGlFallbackShown || !isImportedGallery() || mGalleryInfo == null) {
            return;
        }
        int page = mCurrentIndex;
        int visiblePage = mGalleryView == null ? -1 : mGalleryView.getCurrentIndex();
        if (visiblePage >= 0) {
            page = visiblePage;
        }
        if (page < 0) {
            return;
        }
        ImportedGalleryProgress.save(
                getApplicationContext(), mGalleryInfo.gid, page, mSize);
    }

    private void persistReadingHistoryProgressNow() {
        // Reading the added pages of "View updates" keeps no progress: its positions are not gallery pages.
        if (mParentPreviewGid > 0) return;
        if (mGalleryProvider == null || mGalleryProvider.size() <= 0) return;
        int page = mGalleryView == null ? mCurrentIndex : mGalleryView.getCurrentIndex();
        if (page < 0) page = mCurrentIndex;
        if (page < 0 || page >= mGalleryProvider.size()) return;
        Intent visit = new Intent(getIntent()).setAction(mAction).setDataAndType(mUri, getIntent().getType());
        visit.putExtra(KEY_FILENAME, mFilename);
        visit.putExtra(KEY_GALLERY_INFO, mGalleryInfo);
        String filename = mGalleryProvider instanceof DirGalleryProvider
                ? ((DirGalleryProvider) mGalleryProvider).getFilename(page) : null;
        try {
            ReadingHistory.saveProgress(getApplicationContext(), visit, page, mGalleryProvider.size(), filename);
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to save reading history progress", e);
        }
    }

    private void updateImportedGalleryPageCount(int pages) {
        if (!isImportedGallery() || mGalleryInfo == null || pages <= 0) {
            return;
        }
        ImportedGalleryProgress.updatePageCount(
                getApplicationContext(), mGalleryInfo.gid, pages);
        mGalleryInfo.pages = pages;
        EhApplication.getDownloadManager(this)
                .updateImportedGalleryPageCount(mGalleryInfo.gid, pages);
    }

    /**
     * eventbus 通知，用于修复跳转奔溃的问题
     *
     * @param event 通知数据对象
     */
    @Subscribe(threadMode = ThreadMode.MAIN, sticky = true)
    public void onGalleryActivityEvent(GalleryActivityEvent event) {
        if (mGlFallbackShown || mGalleryProvider != null) {
            return;
        }
        mGalleryInfo = event.galleryInfo;
        if (mGalleryInfo != null) ReaderVisits.opened(mGalleryInfo.gid);
        mPage = event.pagePosition;
        buildProvider();
        onCreateView(null);
    }

    private void onInit() {
        Intent intent = getIntent();
        if (intent == null) {
            canFinish = true;
            return;
        }

        mAction = intent.getAction();
        mFilename = intent.getStringExtra(KEY_FILENAME);
        mUri = intent.getData();
        mGalleryInfo = intent.getParcelableExtra(KEY_GALLERY_INFO);
        if (mGalleryInfo != null) ReaderVisits.opened(mGalleryInfo.gid);
        boolean onEvent = intent.getBooleanExtra(DATA_IN_EVENT, false);
        if (!onEvent) {
            canFinish = true;
        }
        mPage = intent.getIntExtra(KEY_PAGE, -1);
        mUpdateRecordTime = intent.getLongExtra(KEY_UPDATE_RECORD_TIME, 0L);
        mUpdateRecordGid = intent.getLongExtra(KEY_UPDATE_RECORD_GID, 0L);
        mParentPreviewGid = mUpdateRecordTime > 0 ? 0L : intent.getLongExtra(KEY_PARENT_PREVIEW_GID, 0L);
        mParentPreviewToken = mParentPreviewGid > 0 ? intent.getStringExtra(KEY_PARENT_PREVIEW_TOKEN) : null;
        mPendingUpdateStart = mUpdateRecordTime > 0 || mParentPreviewGid > 0;
        buildProvider();
    }

    private void onRestore(@NonNull Bundle savedInstanceState) {
        // A configuration change is the same reader visit, not a new history entry.
        mReadingHistoryRecorded = true;
        mAction = savedInstanceState.getString(KEY_ACTION);
        mFilename = savedInstanceState.getString(KEY_FILENAME);
        mUri = savedInstanceState.getParcelable(KEY_URI);
        mGalleryInfo = savedInstanceState.getParcelable(KEY_GALLERY_INFO);
        mPage = savedInstanceState.getInt(KEY_PAGE, -1);
        mCurrentIndex = savedInstanceState.getInt(KEY_CURRENT_INDEX);
        mCacheFileName = savedInstanceState.getString("save_to_cache_file");
        mUpdateRecordTime = savedInstanceState.getLong(KEY_UPDATE_RECORD_TIME, 0L);
        mUpdateRecordGid = savedInstanceState.getLong(KEY_UPDATE_RECORD_GID, 0L);
        mParentPreviewGid = savedInstanceState.getLong(KEY_PARENT_PREVIEW_GID, 0L);
        mParentPreviewToken = savedInstanceState.getString(KEY_PARENT_PREVIEW_TOKEN);
        mPendingUpdateStart = false;
        if (savedInstanceState.containsKey(KEY_RANGE_SOURCE_PAGE)) getIntent().putExtra(KEY_RANGE_SOURCE_PAGE,
                savedInstanceState.getInt(KEY_RANGE_SOURCE_PAGE));
        mAnimatedWebpGalleryPlaying = savedInstanceState.getBoolean(
                KEY_ANIMATED_WEBP_GALLERY_PLAYING, true);
        mAnimatedWebpGallerySpeed = savedInstanceState.getFloat(
                KEY_ANIMATED_WEBP_GALLERY_SPEED, 1.0f);
        buildProvider();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_ACTION, mAction);
        outState.putString(KEY_FILENAME, mFilename);
        outState.putParcelable(KEY_URI, mUri);
        if (mGalleryInfo != null) {
            outState.putParcelable(KEY_GALLERY_INFO, mGalleryInfo);
        }
        outState.putInt(KEY_PAGE, mPage);
        outState.putInt(KEY_CURRENT_INDEX, mCurrentIndex);
        outState.putString("save_to_cache_file", mCacheFileName);
        outState.putLong(KEY_UPDATE_RECORD_TIME, mUpdateRecordTime);
        outState.putLong(KEY_UPDATE_RECORD_GID, mUpdateRecordGid);
        outState.putLong(KEY_PARENT_PREVIEW_GID, mParentPreviewGid);
        outState.putString(KEY_PARENT_PREVIEW_TOKEN, mParentPreviewToken);
        if (mRangeReaderMode && mGalleryProvider != null) outState.putInt(KEY_RANGE_SOURCE_PAGE,
                mGalleryProvider.getSourcePage(mCurrentIndex));
        outState.putBoolean(KEY_ANIMATED_WEBP_GALLERY_PLAYING,
                mAnimatedWebpGalleryPlaying);
        outState.putFloat(KEY_ANIMATED_WEBP_GALLERY_SPEED,
                mAnimatedWebpGallerySpeed);
        if (mPendingReaderModeSwitch != null) {
            outState.putParcelable(KEY_READER_MODE_SWITCH, mPendingReaderModeSwitch);
            outState.putBoolean(KEY_RESUME_SUPER_RESOLUTION, mSuperResolutionController != null
                    && mSuperResolutionController.isAutomaticReading());
            outState.putBoolean(KEY_RESUME_TRANSLATION, mTranslationController != null && mTranslationController.isTranslating());
        }
    }

    @Override
    @SuppressWarnings({"WrongConstant"})
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        if (savedInstanceState != null) {
            Intent modeSwitch = savedInstanceState.getParcelable(KEY_READER_MODE_SWITCH);
            if (modeSwitch != null) {
                setIntent(modeSwitch);
                mResumeSuperResolution = savedInstanceState.getBoolean(KEY_RESUME_SUPER_RESOLUTION);
                mResumeTranslation = savedInstanceState.getBoolean(KEY_RESUME_TRANSLATION);
                mAnimatedWebpGalleryPlaying = savedInstanceState.getBoolean(
                        KEY_ANIMATED_WEBP_GALLERY_PLAYING, true);
                mAnimatedWebpGallerySpeed = savedInstanceState.getFloat(
                        KEY_ANIMATED_WEBP_GALLERY_SPEED, 1.0f);
                // A mode switch opens a new provider and uses its explicit page anchor.
                savedInstanceState = null;
            }
        }
        if (Settings.getReadingFullscreen()) {
            Window w = getWindow();
            w.setFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION, WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
            w.setFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS, WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
        }
        super.onCreate(savedInstanceState);
        mOrientationEventListener = new OrientationEventListener(this) {
            @Override
            public void onOrientationChanged(int orientation) {
                mDeviceOrientation = orientation;
                if (mPendingLandscapeSensorOrientation
                        && isLandscapeGravity(orientation, mNaturalLandscapeForSwipe)) {
                    mPendingLandscapeSensorOrientation = false;
                    setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                }
            }
        };
        StrictMode.VmPolicy.Builder builder = new StrictMode.VmPolicy.Builder();
        StrictMode.setVmPolicy(builder.build());
        builder.detectFileUriExposure();

        if (savedInstanceState == null) {
            onInit();
        } else {
            onRestore(savedInstanceState);
        }
        onCreateView(savedInstanceState);
        //注册事件
        EventBus.getDefault().register(this);
    }

    private void onCreateView(@Nullable Bundle savedInstanceState) {
        if (mGalleryProvider == null) {
            if (!canFinish) {
                return;
            }
            finish();
            return;
        }
        boolean deferProviderStart = mGalleryProvider instanceof DirGalleryProvider
                || mGalleryProvider instanceof LocalFolderGalleryProvider;
        mPendingExternalImageStart = savedInstanceState == null
                && mPage < 0 && (mGalleryProvider instanceof DirGalleryProvider
                || (mGalleryProvider instanceof LocalFolderGalleryProvider
                && getIntent().hasExtra(KEY_LOCAL_SELECTED_IMAGE_URI)));
        if (!deferProviderStart) {
            mGalleryProvider.start();
        }

        // Get start page
        int startPage;
        if (savedInstanceState == null) {
            if (mPage >= 0) {
                startPage = mPage;
            } else if (isImportedGallery() && mGalleryInfo != null) {
                startPage = ImportedGalleryProgress.getStartPage(
                        getApplicationContext(), mGalleryInfo.gid);
            } else {
                startPage = mGalleryProvider.getStartPage();
            }
        } else {
            startPage = mCurrentIndex;
        }

        if (!isEglAvailable()) {
            showGlFallbackView();
            return;
        }

        View reader = getLayoutInflater().inflate(R.layout.activity_gallery, null);
        mGLRootView = reader.findViewById(R.id.gl_root_view);
        mGLRootView.setEglStartupFailureListener(this::showGlFallbackView);
        setContentView(reader);
        com.hippo.ehviewer.widget.ReaderProgressLayout progressLayout =
                new com.hippo.ehviewer.widget.ReaderProgressLayout(this);
        mTranslationController = new ReaderTranslationController(
                this, mGalleryProvider, findViewById(R.id.quick_translation), mGalleryInfo, progressLayout);
        mSuperResolutionController = new com.hippo.ehviewer.superresolution.ReaderSuperResolutionController(
                this, mGalleryProvider, findViewById(R.id.quick_super_resolution), mGalleryInfo, progressLayout);
        mExistingResults = new com.hippo.ehviewer.gallery.ReaderExistingResults(this, mGalleryProvider, mGalleryInfo);
        if (ACTION_EH.equals(mAction) && mGalleryInfo != null && mGalleryInfo.gid > 0
                && !TextUtils.isEmpty(mGalleryInfo.token) && !isImportedGallery()) {
            mOriginalController = new com.hippo.ehviewer.gallery.ReaderOriginalController(
                    this, mGalleryProvider, mGalleryInfo, mExistingResults.getResultIndex(), progressLayout);
        }
        if (mGalleryProvider instanceof ArchiveGalleryProvider archive &&
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(this).getBoolean(
                        com.hippo.ehviewer.gallery.GalleryResultIndex.PREFER_EXISTING, false)) {
            com.hippo.ehviewer.gallery.ArchiveResultPermission.request(this,
                    archive.getArchiveUri(), this::onArchiveResultDirectoryChanged);
        }
        mGalleryAdapter = new GalleryAdapter(mGLRootView, mGalleryProvider);
        Resources resources = getResources();
        mGalleryView = new GalleryView.Builder(this, mGalleryAdapter).setListener(this).setLayoutMode(Settings.getReadingDirection()).setScaleMode(Settings.getPageScaling()).setStartPosition(Settings.getStartPosition()).setStartPage(startPage).setBackgroundColor(AttrResources.getAttrColor(this, android.R.attr.colorBackground)).setEdgeColor(AttrResources.getAttrColor(this, R.attr.colorEdgeEffect) & 0xffffff | 0x33000000).setPagerInterval(Settings.getShowPageInterval() ? resources.getDimensionPixelOffset(R.dimen.gallery_pager_interval) : 0).setScrollInterval(Settings.getShowPageInterval() ? resources.getDimensionPixelOffset(R.dimen.gallery_scroll_interval) : 0).setPageMinHeight(resources.getDimensionPixelOffset(R.dimen.gallery_page_min_height)).setPageInfoInterval(resources.getDimensionPixelOffset(R.dimen.gallery_page_info_interval)).setProgressColor(ResourcesUtils.getAttrColor(this, androidx.appcompat.R.attr.colorPrimary)).setProgressSize(resources.getDimensionPixelOffset(R.dimen.gallery_progress_size)).setPageTextColor(AttrResources.getAttrColor(this, android.R.attr.textColorSecondary)).setPageTextSize(resources.getDimensionPixelOffset(R.dimen.gallery_page_text_size)).setPageTextTypeface(Typeface.DEFAULT).setErrorTextColor(resources.getColor(R.color.red_500, null)).setErrorTextSize(resources.getDimensionPixelOffset(R.dimen.gallery_error_text_size)).setDefaultErrorString(resources.getString(R.string.error_unknown)).setEmptyString(resources.getString(R.string.error_empty)).build();
        mGLRootView.setContentPane(mGalleryView);
        mGLRootView.setOnGenericMotionListener(this::onGenericMotion);
        mAnimatedWebpTouchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        mGalleryProvider.setListener(mGalleryAdapter);
        mGalleryProvider.setGLRoot(mGLRootView);
        if (deferProviderStart) {
            // The selected page is known only after the directory scan. Starting here
            // ensures that its first size notification cannot race ahead of the listener.
            mGalleryProvider.start();
        }

        // System UI helper
        if (Settings.getReadingFullscreen()) {
            Window w = getWindow();
            w.setFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION, WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
            w.setFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS, WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
            mSystemUiHelper = new SystemUiHelper(this, SystemUiHelper.LEVEL_IMMERSIVE, SystemUiHelper.FLAG_LAYOUT_IN_SCREEN_OLDER_DEVICES | SystemUiHelper.FLAG_IMMERSIVE_STICKY);
            mSystemUiHelper.hide();
            mShowSystemUi = false;
        }

        mMaskView = (ColorView) ViewUtils.$$(this, R.id.mask);
        mClock = ViewUtils.$$(this, R.id.clock);
        mProgress = (TextView) ViewUtils.$$(this, R.id.progress);
        mBattery = ViewUtils.$$(this, R.id.battery);
        mClock.setVisibility(Settings.getShowClock() ? View.VISIBLE : View.GONE);
        mProgress.setVisibility(Settings.getShowProgress() ? View.VISIBLE : View.GONE);
        mBattery.setVisibility(Settings.getShowBattery() ? View.VISIBLE : View.GONE);

        mQuickSettingsPanel = ViewUtils.$$(this, R.id.quick_settings_panel);
        setQuickSettingsBackgroundAlpha(mQuickSettingsPanel, getStatusBarBackgroundAlpha(getWindow()));
        mQuickScreenOrientation = (ImageButton) ViewUtils.$$(
                mQuickSettingsPanel, R.id.quick_screen_orientation);
        mQuickReadingDirection = (ImageButton) ViewUtils.$$(
                mQuickSettingsPanel, R.id.quick_reading_direction);
        // mQuickDirectSave = (ImageButton) ViewUtils.$$(
                // mQuickSettingsPanel, R.id.quick_direct_save);
        // mQuickPageTurn = (ImageButton) ViewUtils.$$(
                // mQuickSettingsPanel, R.id.quick_page_turn);
        mQuickAnimatedWebp = (ImageButton) ViewUtils.$$(
                mQuickSettingsPanel, R.id.quick_animated_webp);
        mQuickScreenOrientation.setOnClickListener(this::toggleQuickScreenOrientation);
        mQuickReadingDirection.setOnClickListener(this::toggleQuickReadingDirection);
        mQuickReadingDirection.setOnLongClickListener(view -> {
            setQuickReadingDirection(GalleryView.LAYOUT_TOP_TO_BOTTOM);
            return true;
        });
        // mQuickDirectSave.setOnClickListener(this::toggleQuickDirectSave);
        // mQuickPageTurn.setOnClickListener(this::toggleQuickPageTurn);
        mQuickAnimatedWebp.setOnClickListener(this::toggleQuickAnimatedWebp);
        mQuickReaderKeyProfile = mQuickSettingsPanel.findViewById(R.id.quick_reader_key_profile);
        bindQuickReaderKeyProfile();
        ViewCompat.setOnApplyWindowInsetsListener(mQuickSettingsPanel, (view, insets) -> {
            int statusBarInset = insets.getInsets(
                    WindowInsetsCompat.Type.statusBars()).top;
            FrameLayout.LayoutParams layoutParams =
                    (FrameLayout.LayoutParams) view.getLayoutParams();
            if (layoutParams.topMargin != statusBarInset) {
                layoutParams.topMargin = statusBarInset;
                view.setLayoutParams(layoutParams);
            }
            return insets;
        });
        mQuickSettingsPanel.addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> updateTranslationProgressPosition());
        updateQuickSettingsButtons();

        mSeekBarPanel = ViewUtils.$$(this, R.id.seek_bar_panel);
        setQuickSettingsBackgroundAlpha(mSeekBarPanel, 190);
        setQuickSettingsBackgroundAlpha(findViewById(R.id.page_preview_strip), 190);
        mAutoTransferButton = (ImageView) ViewUtils.$$(mSeekBarPanel, R.id.auto_transfer);
        mLeftText = (TextView) ViewUtils.$$(mSeekBarPanel, R.id.left);
        mRightText = (TextView) ViewUtils.$$(mSeekBarPanel, R.id.right);
        mSeekBar = (ReversibleSeekBar) ViewUtils.$$(mSeekBarPanel, R.id.seek_bar);
        mSeekBar.setOnSeekBarChangeListener(this);
        applyPagePreviewSetting();
        mPageSliderDefaultProgressTint = mSeekBar.getProgressTintList();
        mPageSliderDefaultProgressBackgroundTint =
                mSeekBar.getProgressBackgroundTintList();
        mPageSliderDefaultSecondaryProgressTint =
                mSeekBar.getSecondaryProgressTintList();
        mPageSliderDefaultThumbTint = mSeekBar.getThumbTintList();
        if (mSeekBar.getProgressDrawable() != null) {
            mPageSliderDefaultProgressDrawableState =
                    mSeekBar.getProgressDrawable().getConstantState();
        }
        if (mSeekBar.getThumb() != null) {
            mPageSliderDefaultThumbDrawableState = mSeekBar.getThumb().getConstantState();
        }
        mAutoTransferButton.setOnClickListener(this::autoRead);

        mSaveNotice = ViewUtils.$$(this, R.id.save_notice);
        mSaveNoticeIcon = (ImageView) ViewUtils.$$(this, R.id.save_notice_icon);
        mSaveNotice.setOnClickListener(view -> undoLastImageSave());
        mAnimatedWebpStallWarning = findViewById(R.id.animated_webp_stall_warning);
        mAnimatedWebpStallWarning.setOnClickListener(
                view -> degradeCurrentAnimatedWebpDecoder());
        ViewCompat.setOnApplyWindowInsetsListener(mAnimatedWebpStallWarning,
                (view, insets) -> {
                    int statusBarInset = insets.getInsets(
                            WindowInsetsCompat.Type.statusBars()).top;
                    FrameLayout.LayoutParams layoutParams =
                            (FrameLayout.LayoutParams) view.getLayoutParams();
                    int margin = getResources().getDimensionPixelSize(R.dimen.gallery_widget_margin_v);
                    if (layoutParams.topMargin != statusBarInset + margin) {
                        layoutParams.topMargin = statusBarInset + margin;
                        view.setLayoutParams(layoutParams);
                    }
                    return insets;
                });

        mAnimatedWebpPanel = findViewById(R.id.animated_webp_panel);
        mAnimatedWebpLongPressNotice = findViewById(R.id.animated_webp_long_press_notice);
        ViewCompat.setOnApplyWindowInsetsListener(mAnimatedWebpLongPressNotice,
                (view, insets) -> {
                    androidx.core.graphics.Insets safeInsets = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                                    | WindowInsetsCompat.Type.displayCutout());
                    FrameLayout.LayoutParams params =
                            (FrameLayout.LayoutParams) view.getLayoutParams();
                    params.topMargin = safeInsets.top + getResources().getDimensionPixelSize(
                            R.dimen.gallery_widget_margin_v);
                    params.leftMargin = safeInsets.left + (int) (16 * getResources()
                            .getDisplayMetrics().density);
                    view.setLayoutParams(params);
                    return insets;
                });
        mAnimatedWebpControls = findViewById(R.id.animated_webp_controls);
        mAnimatedWebpTime = findViewById(R.id.animated_webp_time);
        mAnimatedWebpSeek = findViewById(R.id.animated_webp_seek);
        mAnimatedWebpPlayPause = findViewById(R.id.animated_webp_play_pause);
        mAnimatedWebpSpeed = findViewById(R.id.animated_webp_speed);
        mAnimatedWebpSequential = findViewById(R.id.animated_webp_sequential);
        mAnimatedWebpPlayPause.setOnClickListener(v -> {
            if (mAnimatedWebpTexture != null) toggleAnimatedWebpPlayback();
        });
        mAnimatedWebpSpeed.setOnClickListener(v -> cycleAnimatedWebpSpeed());
        mAnimatedWebpSequential.setOnClickListener(v -> {
            Settings.putAnimatedWebpAutoAdvance(!Settings.getAnimatedWebpAutoAdvance());
            updateAnimatedWebpSequentialButton();
        });
        mAnimatedWebpSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) requestAnimatedWebpSeekPreview(progress, false);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                beginAnimatedWebpSeek();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                finishAnimatedWebpSeek(seekBar.getProgress());
            }
        });
        mAnimatedWebpSeek.setOnTouchListener(this::handleAnimatedWebpSeekBarTouch);
        mSize = mGalleryProvider.size();
        mCurrentIndex = startPage;
        if (mTranslationController != null) mTranslationController.onPageChanged(startPage);
        if (mResumeTranslation && mTranslationController != null) {
            mResumeTranslation = false;
            mTranslationController.resumeTranslation();
        }
        if (mSuperResolutionController != null) mSuperResolutionController.onPageChanged(startPage);
        if (mResumeSuperResolution && mSuperResolutionController != null) {
            mResumeSuperResolution = false;
            mSuperResolutionController.resumeAutomaticReading();
        }
        if (mExistingResults != null) mExistingResults.onPageChanged(startPage);
        if (mOriginalController != null) mOriginalController.onPageChanged(startPage);
        if (mGalleryView != null) {
            mLayoutMode = mGalleryView.getLayoutMode();
        }
        updateSlider();
        updateAnimatedWebpUi();

        // Update keep screen on
        if (Settings.getKeepScreenOn()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }

        applyReadingRefreshRate();

        // Orientation
        int orientation;
        switch (Settings.getScreenRotation()) {
            default:
            case 0:
                orientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
                break;
            case 1:
                orientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT;
                break;
            case 2:
                orientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
                break;
            case 3:
                orientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR;
                break;
        }
        setRequestedOrientation(orientation);

        // Screen lightness
        setScreenLightness(Settings.getCustomScreenLightness(), Settings.getScreenLightness());

        // Cutout
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;

            GalleryHeader galleryHeader = findViewById(R.id.gallery_header);
            galleryHeader.setOnApplyWindowInsetsListener((v, insets) -> {
                galleryHeader.setDisplayCutout(insets.getDisplayCutout());
                return insets;
            });
        }

        if (Settings.getGuideGallery()) {
            FrameLayout mainLayout = (FrameLayout) ViewUtils.$$(this, R.id.main);
            mainLayout.addView(new GalleryGuideView(this));
        }
    }

    /**
     * 只确认系统能拿到默认 EGL display。
     * 不能在主线程调用 eglInitialize 或 eglTerminate：EGL_DEFAULT_DISPLAY 是进程级的，
     * eglTerminate 会把 GL 线程正在使用的 display 拆掉，随后 eglChooseConfig 返回 0x3001。
     */
    private boolean isEglAvailable() {
        try {
            EGL10 egl = (EGL10) EGLContext.getEGL();
            EGLDisplay display = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY);
            return display != null && display != EGL10.EGL_NO_DISPLAY;
        } catch (Throwable e) {
            return false;
        }
    }

    private void showGlFallbackView() {
        if (mGlFallbackShown || isFinishing() || isDestroyed()) return;
        mGlFallbackShown = true;
        if (mOrientationEventListener != null) mOrientationEventListener.disable();
        if (autoTransferring) autoRead(mAutoTransferButton);
        mAnimatedWebpLifecycleResumed = false;
        mAnimatedWebpLifecycleGeneration++;
        restoreAnimatedWebpLongPressPlayback();
        clearAnimatedWebpCallbacks();
        SimpleHandler.getInstance().removeCallbacks(mHideSliderRunnable);
        closeReaderControllers(true);
        releaseGalleryRendering();
        if (mSystemUiHelper != null) {
            mSystemUiHelper.show();
            mSystemUiHelper = null;
        }
        setContentView(R.layout.activity_gallery_fallback);
        View close = ViewUtils.$$(this, R.id.gl_fallback_close);
        close.setOnClickListener(v -> finish());
        Log.w("GalleryActivity", "EGL init failed, switch to non-GL fallback page");
        Toast.makeText(this, R.string.gallery_gl_fallback_toast, Toast.LENGTH_LONG).show();
    }

    private void closeReaderControllers(boolean leavingGallery) {
        if (mOriginalController != null) { mOriginalController.close(); mOriginalController = null; }
        if (mExistingResults != null) { mExistingResults.close(); mExistingResults = null; }
        if (mSuperResolutionController != null) {
            mSuperResolutionController.close(leavingGallery);
            mSuperResolutionController = null;
        }
        if (mPagePreview != null) { mPagePreview.close(); mPagePreview = null; }
        if (mTranslationController != null) {
            mTranslationController.close(leavingGallery);
            mTranslationController = null;
        }
    }

    private void releaseGalleryRendering() {
        if (mAnimatedWebpTexture != null) {
            mAnimatedWebpTexture.setPlaybackListener(null);
            mAnimatedWebpTexture = null;
        }
        if (mGLRootView != null) {
            mGLRootView.setEglStartupFailureListener(null);
            mGLRootView = null;
        }
        mGalleryView = null;
        if (mGalleryAdapter != null) {
            mGalleryAdapter.clearUploader();
            mGalleryAdapter = null;
        }
        if (mGalleryProvider != null) {
            mGalleryProvider.setListener(null);
            mGalleryProvider.setGLRoot(null);
            mGalleryProvider.stop();
            mGalleryProvider = null;
        }
    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && mCacheFileName != null) {
            new File(getCacheDir(), mCacheFileName).delete();
            mCacheFileName = null;
        }
        mImageSaveToCallback = null;
        closeReaderControllers(isFinishing() || mPendingReaderModeSwitch != null);
        mImageFileExecutor.shutdownNow();
        mAnimatedWebpLifecycleResumed = false;
        mAnimatedWebpLifecycleGeneration++;
        persistLocalGalleryHistoryNow();
        persistImportedGalleryProgressNow();
        persistReadingHistoryProgressNow();
        if (mLocalGalleryHistorySnackbar != null) {
            mLocalGalleryHistorySnackbar.dismiss();
            mLocalGalleryHistorySnackbar = null;
        }
        clearAnimatedWebpCallbacks();
        restoreAnimatedWebpLongPressPlayback();
        synchronized (this) {
            mAnimatedPagePlayback.clear();
        }
        if (!transferService.isShutdown()) {
            transferService.shutdown();
            transferService = null;
        }
        releaseGalleryRendering();

        mMaskView = null;
        mClock = null;
        mProgress = null;
        mBattery = null;
        mQuickSettingsPanel = null;
        mQuickScreenOrientation = null;
        mQuickReadingDirection = null;
        mQuickReaderKeyProfile = null;
        // mQuickDirectSave = null;
        // mQuickPageTurn = null;
        mQuickAnimatedWebp = null;
        mSeekBarPanel = null;
        mAutoTransferButton = null;
        mLeftText = null;
        mRightText = null;
        mSeekBar = null;
        if (mSaveNotice != null) {
            mSaveNotice.removeCallbacks(mHideSaveNoticeRunnable);
        }
        mSaveNoticeGeneration++;
        cancelSaveNoticeAnimation();
        clearSaveNoticeAction();
        mSaveNotice = null;
        mSaveNoticeIcon = null;
        mAnimatedWebpPanel = null;
        mAnimatedWebpLongPressNotice = null;
        mAnimatedWebpControls = null;
        mAnimatedWebpTime = null;
        mAnimatedWebpSeek = null;
        mAnimatedWebpPlayPause = null;
        mAnimatedWebpSpeed = null;
        mAnimatedWebpSequential = null;
        mAnimatedWebpStallWarning = null;
        mAnimatedWebpStallWarningTexture = null;

        if (transferService != null && !transferService.isShutdown()) {
            transferService.shutdown();
            transferService = null;
        }

        super.onDestroy();
        SimpleHandler.getInstance().removeCallbacks(mHideSliderRunnable);
        //销毁事件
        EventBus.getDefault().unregister(this);
    }

    @Override
    public void onBackPressed() {
        if (mPagePreview != null && mPagePreview.isVisible()) {
            cancelPagePreview();
            SimpleHandler.getInstance().postDelayed(mHideSliderRunnable, HIDE_SLIDER_DELAY);
            return;
        }
        Intent intent = new Intent();
        intent.putExtra("info", mGalleryInfo);
        setResult(LOCAL_GALLERY_INFO_CHANGE, intent);
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        if (mGlFallbackShown) {
            super.onPause();
            return;
        }
        mDismissingPagePreviewTouch = false;
        cancelPagePreview();
        if (mTranslationController != null) mTranslationController.pause(isFinishing());
        if (mSuperResolutionController != null) mSuperResolutionController.pause(isFinishing());
        if (mExistingResults != null) mExistingResults.pause();
        if (mOrientationEventListener != null) {
            mOrientationEventListener.disable();
        }
        mDeviceOrientation = OrientationEventListener.ORIENTATION_UNKNOWN;
        mAnimatedWebpLifecycleResumed = false;
        mAnimatedWebpLifecycleGeneration++;
        persistLocalGalleryHistoryNow();
        persistImportedGalleryProgressNow();
        persistReadingHistoryProgressNow();
        restoreAnimatedWebpLongPressPlayback();
        updateAllAnimatedPagePlayback();
        clearAnimatedWebpCallbacks();
        super.onPause();

        if (mGLRootView != null) {
            mGLRootView.onPause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mGlFallbackShown) return;
        applyPagePreviewSetting();
        applyReaderKeyProfile();
        if (mTranslationController != null) mTranslationController.resume();
        if (mSuperResolutionController != null) mSuperResolutionController.resume();
        if (mExistingResults != null) mExistingResults.resume();
        if (mOriginalController != null) mOriginalController.reloadDisplay();
        if (mOrientationEventListener != null && mOrientationEventListener.canDetectOrientation()) {
            mOrientationEventListener.enable();
        }

        applyReadingRefreshRate();
        if (mGLRootView != null) {
            mGLRootView.onResume();
        }
        mAnimatedWebpLifecycleGeneration++;
        mAnimatedWebpLifecycleResumed = true;
        updateAllAnimatedPagePlayback();
        updateAnimatedWebpUi();
        updateQuickSettingsButtons();
        updateSlider();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (!mOrientationSwipeActive) {
            mOrientationSwipeCandidate = false;
        }
        updateQuickSettingsButtons();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);

        SimpleHandler.getInstance().postDelayed(() -> {
            if (hasFocus && mSystemUiHelper != null) {
                if (mShowSystemUi) {
                    mSystemUiHelper.show();
                } else {
                    mSystemUiHelper.hide();
                }
            }
        }, 300);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (mGalleryView == null) {
            return super.onKeyDown(keyCode, event);
        }
        boolean unReverse = !Settings.getReverseVolumePage();
        // Check volume
        if (Settings.getVolumePage()) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                if (mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT && unReverse) {
                    mGalleryView.pageRight();
                } else {
                    mGalleryView.pageLeft();
                }
                return true;
            } else if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                if (mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT && unReverse) {
                    mGalleryView.pageLeft();
                } else {
                    mGalleryView.pageRight();
                }
                return true;
            }
        }

        // Check keyboard and Dpad
        switch (keyCode) {
            case KeyEvent.KEYCODE_PAGE_UP:
            case KeyEvent.KEYCODE_DPAD_UP:
                if (mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT) {
                    mGalleryView.pageRight();
                } else {
                    mGalleryView.pageLeft();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                mGalleryView.pageLeft();
                return true;
            case KeyEvent.KEYCODE_PAGE_DOWN:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT) {
                    mGalleryView.pageLeft();
                } else {
                    mGalleryView.pageRight();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                mGalleryView.pageRight();
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_MENU:
                onTapMenuArea();
                return true;
        }

        return super.onKeyDown(keyCode, event);
    }


    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        // Check volume
        if (Settings.getVolumePage()) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                return true;
            }
        }

        // Check keyboard and Dpad
        if (keyCode == KeyEvent.KEYCODE_PAGE_UP || keyCode == KeyEvent.KEYCODE_PAGE_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_SPACE || keyCode == KeyEvent.KEYCODE_MENU) {
            return true;
        }

        return super.onKeyUp(keyCode, event);
    }

//    private GalleryPageView findPageByIndex(int index) {
//        if (mGalleryView != null) {
//            return mGalleryView.findPageByIndex(index);
//        } else {
//            return null;
//        }
//    }

    private void autoRead(View view) {
        autoTransferring = !autoTransferring;
        if (mAutoTransferButton == null) {
            return;
        }

        if (!autoTransferring) {
            mAutoTransferButton.setImageResource(R.drawable.v_play_x24);
            transferService.shutdown();
        } else {
            mAutoTransferButton.setImageResource(R.drawable.v_pause_x24);
            if (transferService.isShutdown()) {
                transferService = Executors.newSingleThreadScheduledExecutor();
            }
            long initialDelay = Settings.getStartTransferTime();
            long waitTime = initialDelay * 2L;
            try {
                transferService.scheduleWithFixedDelay(() -> transHandle.post(() -> {
                    if (mGalleryView == null || mPageSeeking || !autoTransferring) {
                        return;
                    }
                    if (mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT) {
                        mGalleryView.pageLeft();
                    } else {
                        mGalleryView.pageRight();
                    }
                }), initialDelay, waitTime, TimeUnit.MILLISECONDS);
            } catch (IllegalArgumentException ignore) {

            }
        }
    }

    public boolean onGenericMotion(View view, MotionEvent motionEvent) {
        if (mGalleryView == null) {
            return false;
        }

        if (motionEvent.isFromSource(InputDevice.SOURCE_CLASS_POINTER)) {
            if (motionEvent.getAction() == MotionEvent.ACTION_SCROLL) {
                float scrollY = motionEvent.getAxisValue(MotionEvent.AXIS_VSCROLL);
                if (scrollY == 0) return false;  // wrong input
                if (mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT) {
                    if (scrollY > 0) {
                        mGalleryView.pageLeft();
                    } else {
                        mGalleryView.pageRight();
                    }
                } else {
                    if (scrollY < 0) {
                        mGalleryView.pageLeft();
                    } else {
                        mGalleryView.pageRight();
                    }
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (mGlFallbackShown) return super.dispatchTouchEvent(event);
        if (mDismissingPagePreviewTouch) {
            if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL) mDismissingPagePreviewTouch = false;
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && mPagePreview != null
                && mPagePreview.isVisible()
                && !isPointInsideView(event.getRawX(), event.getRawY(), findViewById(R.id.page_preview_strip))
                && (mSeekBarPanel == null || !isPointInsideView(event.getRawX(), event.getRawY(), mSeekBarPanel))) {
            cancelPagePreview();
            SimpleHandler.getInstance().postDelayed(mHideSliderRunnable, HIDE_SLIDER_DELAY);
            mDismissingPagePreviewTouch = true;
            return true;
        }
        if (mPagePreview != null && mPagePreview.isVisible()) {
            // Thumbnail gestures belong to the carousel, including over animated reader pages.
            return super.dispatchTouchEvent(event);
        }
        if (handleAnimatedWebpLongPressGesture(event)) {
            if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                // Finish the original GL gesture without dispatching a tap or a fling.
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
            }
            return true;
        }
        if (handleOrientationSwipeGesture(event)) {
            return true;
        }
        if (handleAnimatedWebpScrubGesture(event)) {
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    private synchronized boolean handleAnimatedWebpLongPressGesture(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            restoreAnimatedWebpLongPressPlayback();
            mAnimatedWebpLongPressTouchDown = true;
            mAnimatedWebpLongPressCaptured = false;
            mAnimatedWebpLongPressTouchX = event.getX();
            mAnimatedWebpLongPressTouchY = event.getY();
            return false;
        }
        mAnimatedWebpLongPressTouchX = event.getX();
        mAnimatedWebpLongPressTouchY = event.getY();
        boolean captured = mAnimatedWebpLongPressCaptured;
        if (captured) {
            clearAnimatedWebpTouchGesture();
            clearOrientationSwipeGesture();
            if (action == MotionEvent.ACTION_MOVE && event.getPointerCount() == 1
                    && mAnimatedWebpLongPressActive
                    && mAnimatedWebpLongPressSpeedSelection != null
                    && mAnimatedWebpLongPressSpeedSelection.move(
                            event.getX(), event.getY(), SystemClock.uptimeMillis())) {
                if (mAnimatedWebpLongPressTexture != null) {
                    mAnimatedWebpLongPressTexture.setPlaybackSpeed(
                            mAnimatedWebpLongPressSpeedSelection.getSpeed());
                }
                postAnimatedWebpLongPressNoticeUpdate();
            }
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                || action == MotionEvent.ACTION_POINTER_DOWN) {
            mAnimatedWebpLongPressTouchDown = false;
            restoreAnimatedWebpLongPressPlayback();
            // After a second pointer, swallow the remainder of this gesture as well.
            if (action != MotionEvent.ACTION_POINTER_DOWN) {
                mAnimatedWebpLongPressCaptured = false;
            }
        }
        return captured;
    }

    private boolean handleOrientationSwipeGesture(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mOrientationSwipeActive = false;
                mOrientationSwipeCandidate = mReaderOrientationSwipe != ReaderKeyProfiles.SWIPE_OFF
                        && canSwitchOrientationForCurrentImage();
                if (mOrientationSwipeCandidate) {
                    mOrientationSwipeDownX = event.getX();
                    mOrientationSwipeDownY = event.getY();
                }
                return false;
            case MotionEvent.ACTION_MOVE:
                if (!mOrientationSwipeCandidate || event.getPointerCount() != 1) {
                    return mOrientationSwipeActive;
                }
                if (mReaderOrientationSwipe == ReaderKeyProfiles.SWIPE_OFF || !isHorizontalReadingDirection()) {
                    mOrientationSwipeCandidate = false;
                    return false;
                }
                float dx = event.getX() - mOrientationSwipeDownX;
                float dy = event.getY() - mOrientationSwipeDownY;
                float directedY = mReaderOrientationSwipe == ReaderKeyProfiles.SWIPE_UP ? -dy : dy;
                float minDistance = Math.max(mAnimatedWebpTouchSlop * 4.0f,
                        getWindow().getDecorView().getHeight()
                                * ORIENTATION_SWIPE_MIN_SCREEN_FRACTION);
                if (directedY < -minDistance || (Math.abs(dx) > minDistance && Math.abs(dx) > directedY)) {
                    mOrientationSwipeCandidate = false;
                    return false;
                }
                if (directedY < minDistance
                        || directedY < Math.abs(dx) * ORIENTATION_SWIPE_DIRECTION_RATIO) {
                    return false;
                }

                mOrientationSwipeCandidate = false;
                mOrientationSwipeActive = true;
                cancelAnimatedWebpLongPressTouch();
                clearAnimatedWebpTouchGesture();
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                switchOrientationForCurrentImage();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                boolean handled = mOrientationSwipeActive;
                clearOrientationSwipeGesture();
                return handled;
            case MotionEvent.ACTION_POINTER_DOWN:
                boolean wasActive = mOrientationSwipeActive;
                clearOrientationSwipeGesture();
                return wasActive;
            default:
                return mOrientationSwipeActive;
        }
    }

    private boolean isViewportLandscape() {
        View decorView = getWindow().getDecorView();
        int width = decorView.getWidth();
        int height = decorView.getHeight();
        if (width > 0 && height > 0 && width != height) {
            return width > height;
        }
        return getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
    }

    private boolean isCurrentImageOrientationDifferent() {
        GalleryView galleryView = mGalleryView;
        if (galleryView == null) {
            return false;
        }
        return galleryView.isCurrentImageOrientationDifferent(isViewportLandscape());
    }

    private boolean isHorizontalReadingDirection() {
        if (mGalleryView == null) {
            return false;
        }
        int layoutMode = mGalleryView.getLayoutMode();
        return layoutMode == GalleryView.LAYOUT_LEFT_TO_RIGHT
                || layoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT;
    }

    private boolean canSwitchOrientationForCurrentImage() {
        // Allow a quick undo even after rotation or a page change removes the image mismatch.
        return isHorizontalReadingDirection()
                && (SystemClock.elapsedRealtime() < mOrientationSwipeUndoUntil
                        || isCurrentImageOrientationDifferent());
    }

    private void switchOrientationForCurrentImage() {
        if (!canSwitchOrientationForCurrentImage()) {
            return;
        }
        if (isViewportLandscape()) {
            setPortraitOrientationForSwipe();
        } else {
            setLandscapeOrientationForReadingDirection();
        }
        mOrientationSwipeUndoUntil = SystemClock.elapsedRealtime() + ORIENTATION_SWIPE_UNDO_WINDOW_MS;
    }

    private void setLandscapeOrientationForReadingDirection() {
        int layoutMode = mGalleryView != null ? mGalleryView.getLayoutMode() : mLayoutMode;
        int preferredOrientation = layoutMode == GalleryView.LAYOUT_LEFT_TO_RIGHT
                ? ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
        mNaturalLandscapeForSwipe = isNaturalLandscape();
        boolean sensorAvailable = mOrientationEventListener != null
                && mOrientationEventListener.canDetectOrientation();
        boolean gravityShowsLandscape = sensorAvailable
                && isLandscapeGravity(mDeviceOrientation, mNaturalLandscapeForSwipe);
        mPendingLandscapeSensorOrientation = sensorAvailable && !gravityShowsLandscape;

        Settings.putScreenRotation(2);
        updateQuickSettingsButtons();
        setRequestedOrientation(gravityShowsLandscape
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : preferredOrientation);
    }

    private boolean isNaturalLandscape() {
        int rotation = getWindowManager().getDefaultDisplay().getRotation();
        boolean unrotatedDisplay = rotation == Surface.ROTATION_0
                || rotation == Surface.ROTATION_180;
        return isViewportLandscape() == unrotatedDisplay;
    }

    private static boolean isLandscapeGravity(int orientation, boolean naturalLandscape) {
        if (orientation == OrientationEventListener.ORIENTATION_UNKNOWN) {
            return false;
        }
        // In the natural landscape position, 0 and 180 degrees are the landscape sides.
        int angle = (orientation + (naturalLandscape ? 90 : 0)) % 180;
        return angle >= 30 && angle <= 150;
    }

    private void setPortraitOrientationForSwipe() {
        mPendingLandscapeSensorOrientation = false;
        Settings.putScreenRotation(1);
        updateQuickSettingsButtons();
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
    }

    private void clearOrientationSwipeGesture() {
        mOrientationSwipeCandidate = false;
        mOrientationSwipeActive = false;
    }

    private boolean handleAnimatedWebpScrubGesture(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mAnimatedWebpTouchDragging = false;
                mAnimatedWebpTouchCandidate = canStartAnimatedWebpScrub(event);
                if (mAnimatedWebpTouchCandidate) {
                    mAnimatedWebpTouchDownX = event.getX();
                    mAnimatedWebpTouchDownY = event.getY();
                    mAnimatedWebpTouchStartPosition = mAnimatedWebpTexture.getPlaybackPosition();
                }
                return false;
            case MotionEvent.ACTION_MOVE:
                if (!mAnimatedWebpTouchCandidate || event.getPointerCount() != 1) {
                    return false;
                }
                if (!mAnimatedWebpTouchDragging) {
                    float dx = event.getX() - mAnimatedWebpTouchDownX;
                    float dy = event.getY() - mAnimatedWebpTouchDownY;
                    if (Math.abs(dx) <= mAnimatedWebpTouchSlop ||
                            Math.abs(dx) <= Math.abs(dy)) {
                        return false;
                    }
                    mAnimatedWebpTouchDragging = true;
                    cancelAnimatedWebpLongPressTouch();
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                    beginAnimatedWebpSeek();
                }
                requestAnimatedWebpSeekPreview(animatedWebpPositionForDrag(event.getX()), false);
                return true;
            case MotionEvent.ACTION_UP:
                if (mAnimatedWebpTouchDragging) {
                    finishAnimatedWebpSeek(animatedWebpPositionForDrag(event.getX()));
                    clearAnimatedWebpTouchGesture();
                    return true;
                }
                clearAnimatedWebpTouchGesture();
                return false;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                if (mAnimatedWebpTouchDragging) {
                    finishAnimatedWebpSeek(mAnimatedWebpRequestedPosition);
                    clearAnimatedWebpTouchGesture();
                    return true;
                }
                clearAnimatedWebpTouchGesture();
                return false;
            default:
                return false;
        }
    }

    private boolean handleAnimatedWebpSeekBarTouch(View view, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (mAnimatedWebpTexture == null || !Settings.getAnimatedWebpAllowSeek()
                    || (mSeekBarPanel != null
                    && mSeekBarPanel.getVisibility() == View.VISIBLE)) {
                return false;
            }
            mAnimatedWebpSeekBarTouchActive = true;
            mAnimatedWebpSeekBarTouchDragging = false;
            mAnimatedWebpSeekBarTouchDownX = event.getX();
            mAnimatedWebpSeekBarTouchDownY = event.getY();
            mAnimatedWebpSeekBarTouchStartPosition =
                    mAnimatedWebpTexture.getPlaybackPosition();
            mAnimatedWebpRequestedPosition = mAnimatedWebpSeekBarTouchStartPosition;
            return true;
        }
        if (!mAnimatedWebpSeekBarTouchActive) return true;

        switch (action) {
            case MotionEvent.ACTION_MOVE:
                if (event.getPointerCount() != 1) return true;
                float dx = event.getX() - mAnimatedWebpSeekBarTouchDownX;
                if (!mAnimatedWebpSeekBarTouchDragging) {
                    float dy = event.getY() - mAnimatedWebpSeekBarTouchDownY;
                    if (Math.abs(dx) <= mAnimatedWebpTouchSlop
                            || Math.abs(dx) <= Math.abs(dy)) return true;
                    mAnimatedWebpSeekBarTouchDragging = true;
                    beginAnimatedWebpSeek();
                }
                requestAnimatedWebpSeekPreview(animatedWebpSeekBarPositionForDrag(dx), false);
                return true;
            case MotionEvent.ACTION_UP:
                if (mAnimatedWebpSeekBarTouchDragging) {
                    finishAnimatedWebpSeek(animatedWebpSeekBarPositionForDrag(
                            event.getX() - mAnimatedWebpSeekBarTouchDownX));
                } else {
                    // Preserve SeekBar's native tap-to-position behavior without letting
                    // ACTION_DOWN move the thumb before a drag has been recognized.
                    MotionEvent down = MotionEvent.obtain(event.getDownTime(),
                            event.getDownTime(), MotionEvent.ACTION_DOWN,
                            mAnimatedWebpSeekBarTouchDownX,
                            mAnimatedWebpSeekBarTouchDownY, event.getMetaState());
                    try {
                        view.onTouchEvent(down);
                        view.onTouchEvent(event);
                    } finally {
                        down.recycle();
                    }
                }
                mAnimatedWebpSeekBarTouchActive = false;
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                if (mAnimatedWebpSeekBarTouchDragging) {
                    finishAnimatedWebpSeek(mAnimatedWebpRequestedPosition);
                }
                mAnimatedWebpSeekBarTouchActive = false;
                return true;
            default:
                return true;
        }
    }

    private boolean canStartAnimatedWebpScrub(MotionEvent event) {
        if (mAnimatedWebpTexture == null || !Settings.getAnimatedWebpAllowSeek()
                || mGalleryView == null || mGLRootView == null) {
            return false;
        }
        int[] location = new int[2];
        mGLRootView.getLocationOnScreen(location);
        android.graphics.Rect viewport = mGalleryView.bounds();
        if (!mGalleryView.isAnimatedPageControlArea(event.getRawX() - location[0] - viewport.left,
                event.getRawY() - location[1] - viewport.top)) return false;
        if (mSeekBarPanel != null && mSeekBarPanel.getVisibility() == View.VISIBLE &&
                isPointInsideView(event.getRawX(), event.getRawY(), mSeekBarPanel)) {
            return false;
        }
        // The visible seek bar distinguishes taps from relative drags itself.
        // The takeover region uses the same viewport coordinates as double taps and long presses.
        return mAnimatedWebpSeek == null || !isPointInsideView(
                event.getRawX(), event.getRawY(), mAnimatedWebpSeek);
    }

    private static boolean isPointInsideView(float rawX, float rawY, View view) {
        if (view.getVisibility() != View.VISIBLE) return false;
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return rawX >= location[0] && rawX < location[0] + view.getWidth() &&
                rawY >= location[1] && rawY < location[1] + view.getHeight();
    }

    private int animatedWebpPositionForDrag(float x) {
        ImageTexture texture = mAnimatedWebpTexture;
        View decor = getWindow().getDecorView();
        if (texture == null) return mAnimatedWebpTouchStartPosition;
        return calculateAnimatedWebpSeekPosition(mAnimatedWebpTouchStartPosition,
                x - mAnimatedWebpTouchDownX, decor.getWidth(),
                texture.getPlaybackDuration());
    }

    private int animatedWebpSeekBarPositionForDrag(float dragDistance) {
        ImageTexture texture = mAnimatedWebpTexture;
        if (texture == null) return mAnimatedWebpSeekBarTouchStartPosition;
        return calculateAnimatedWebpSeekPosition(mAnimatedWebpSeekBarTouchStartPosition,
                dragDistance, getWindow().getDecorView().getWidth(),
                texture.getPlaybackDuration());
    }

    static int calculateAnimatedWebpSeekPosition(int startPosition, float dragDistance,
                                                 int screenWidth, int duration) {
        if (duration <= 0) return 0;
        int maxPosition = duration - 1;
        if (screenWidth <= 0) return Math.max(0, Math.min(maxPosition, startPosition));
        // Half a screen of dragging changes the position by one full duration.
        long offset = Math.round(maxPosition * ANIMATED_WEBP_RELATIVE_SEEK_GAIN
                * ((double) dragDistance / screenWidth));
        return (int) Math.max(0L, Math.min(maxPosition, (long) startPosition + offset));
    }

    private void clearAnimatedWebpTouchGesture() {
        mAnimatedWebpTouchCandidate = false;
        mAnimatedWebpTouchDragging = false;
    }

    @SuppressLint("SetTextI18n")
    private void updateProgress() {
        if (mProgress == null) {
            return;
        }
        if (mSize <= 0 || mCurrentIndex < 0) {
            mProgress.setText(null);
        } else {
            if ((mUpdateRecordTime > 0 || mParentPreviewGid > 0 || mRangeReaderMode)
                    && mGalleryProvider != null) {
                int format = mRangeReaderMode ? R.string.range_reader_progress
                        : R.string.gallery_update_reader_progress;
                // The counter is marked with a language-neutral icon instead of a translated word.
                mProgress.setText(com.hippo.ehviewer.widget.ReaderProgressText.centerSeparator(
                        getString(format,
                        mCurrentIndex + 1, mSize,
                        mGalleryProvider.getSourcePage(mCurrentIndex) + 1,
                        mGalleryProvider.getSourcePageCount()),
                        androidx.appcompat.content.res.AppCompatResources.getDrawable(this,
                                mRangeReaderMode ? R.drawable.v_download_x24 : R.drawable.v_updatable_x24)));
            } else {
                mProgress.setText((mCurrentIndex + 1) + "/" + mSize);
            }
        }
    }

    static void setQuickSettingsBackgroundAlpha(View panel, int alpha) {
        int color = AttrResources.getAttrColor(panel.getContext(), R.attr.gallerySliderBackgroundColor);
        // Set through View so its cached opacity matches the translucent background.
        panel.setBackgroundColor(ColorUtils.setAlphaComponent(color, alpha));
    }

    @SuppressLint("DiscouragedApi")
    static int getStatusBarBackgroundAlpha(Window window) {
        int flags = window.getAttributes().flags;
        if ((flags & WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS) != 0) {
            // Translucent system bars use this device resource, not Window.statusBarColor.
            Resources resources = window.getContext().getResources();
            int colorId = resources.getIdentifier(
                    "system_bar_background_semi_transparent", "color", "android");
            int color = colorId != 0 ? resources.getColor(colorId, null) : 0x66000000;
            return Color.alpha(color);
        }
        if ((flags & WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS) == 0) {
            return 255;
        }
        return Color.alpha(window.getStatusBarColor());
    }

    private void updateQuickSettingsButtons() {
        updateQuickReaderKeyProfile();
        if (mQuickScreenOrientation == null || mQuickReadingDirection == null
                // || mQuickDirectSave == null || mQuickPageTurn == null
                || mQuickAnimatedWebp == null) {
            return;
        }

        int screenRotation = Settings.getScreenRotation();
        boolean landscape;
        if (screenRotation == 1) {
            landscape = false;
        } else if (screenRotation == 2) {
            landscape = true;
        } else {
            landscape = getResources().getConfiguration().orientation
                    == Configuration.ORIENTATION_LANDSCAPE;
        }
        mQuickScreenOrientation.setImageResource(landscape
                ? R.drawable.v_screen_landscape_x24
                : R.drawable.v_screen_portrait_x24);

        int readingDirection = Settings.getReadingDirection();
        switch (readingDirection) {
            case GalleryView.LAYOUT_RIGHT_TO_LEFT:
                mQuickReadingDirection.setImageResource(R.drawable.v_arrow_left_x24);
                mQuickReadingDirection.setContentDescription(
                        getString(R.string.settings_read_reading_direction_right_to_Left));
                break;
            case GalleryView.LAYOUT_TOP_TO_BOTTOM:
                mQuickReadingDirection.setImageResource(R.drawable.v_arrow_down_x24);
                mQuickReadingDirection.setContentDescription(
                        getString(R.string.settings_read_reading_direction_top_to_bottom));
                break;
            case GalleryView.LAYOUT_LEFT_TO_RIGHT:
            default:
                mQuickReadingDirection.setImageResource(R.drawable.v_arrow_right_x24);
                mQuickReadingDirection.setContentDescription(
                        getString(R.string.settings_read_reading_direction_left_to_right));
                break;
        }

        // updateQuickToggleButton(mQuickDirectSave, Settings.getDirectSave());
        // updateQuickToggleButton(mQuickPageTurn, Settings.getQuickPageTurn());
        updateQuickToggleButton(mQuickAnimatedWebp,
                Settings.getExperimentalAnimatedWebpEnabled());
    }

    private static void updateQuickToggleButton(ImageButton button, boolean enabled) {
        button.setSelected(enabled);
        button.setImageAlpha(enabled ? 255 : 115);
    }

    private void keepQuickSettingsVisible() {
        SimpleHandler.getInstance().removeCallbacks(mHideSliderRunnable);
        SimpleHandler.getInstance().postDelayed(mHideSliderRunnable, HIDE_SLIDER_DELAY);
    }

    private void toggleQuickScreenOrientation(View view) {
        int screenRotation = Settings.getScreenRotation();
        boolean currentlyLandscape;
        if (screenRotation == 1) {
            currentlyLandscape = false;
        } else if (screenRotation == 2) {
            currentlyLandscape = true;
        } else {
            currentlyLandscape = getResources().getConfiguration().orientation
                    == Configuration.ORIENTATION_LANDSCAPE;
        }

        boolean useLandscape = !currentlyLandscape;
        setScreenOrientation(useLandscape);
        keepQuickSettingsVisible();
    }

    private void setScreenOrientation(boolean useLandscape) {
        mPendingLandscapeSensorOrientation = false;
        Settings.putScreenRotation(useLandscape ? 2 : 1);
        updateQuickSettingsButtons();
        setRequestedOrientation(useLandscape
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
    }

    private void toggleQuickReadingDirection(View view) {
        if (mGalleryView == null) {
            return;
        }
        int currentDirection = Settings.getReadingDirection();
        int newDirection;
        if (currentDirection == GalleryView.LAYOUT_LEFT_TO_RIGHT) {
            newDirection = GalleryView.LAYOUT_RIGHT_TO_LEFT;
        } else {
            // The quick action intentionally toggles only the two horizontal modes. Entering it
            // from top-to-bottom (or an invalid persisted value) starts at left-to-right.
            newDirection = GalleryView.LAYOUT_LEFT_TO_RIGHT;
        }
        setQuickReadingDirection(newDirection);
    }

    private void setQuickReadingDirection(int newDirection) {
        if (mGalleryView == null) {
            return;
        }
        Settings.putReadingDirection(newDirection);
        mLayoutMode = newDirection;
        mGalleryView.setLayoutMode(newDirection);
        updateSlider();
        updateQuickSettingsButtons();
        keepQuickSettingsVisible();
    }

    /* Retired toggles: use key bindings instead.
    private void toggleQuickDirectSave(View view) {
        Settings.putDirectSave(!Settings.getDirectSave());
        updateQuickSettingsButtons();
        keepQuickSettingsVisible();
    }

    private void toggleQuickPageTurn(View view) {
        boolean enabled = !Settings.getQuickPageTurn();
        Settings.putQuickPageTurn(enabled);
        if (mGalleryView != null) {
        }
        updateQuickSettingsButtons();
        keepQuickSettingsVisible();
    }

    */

    private void toggleQuickAnimatedWebp(View view) {
        Settings.putExperimentalAnimatedWebpEnabled(
                !Settings.getExperimentalAnimatedWebpEnabled());
        updateQuickSettingsButtons();
        if (!reloadCurrentAnimatedWebpForDecoderModeIfNeeded()) {
            updateAnimatedWebpUi();
        }
        keepQuickSettingsVisible();
    }

    @SuppressLint("SetTextI18n")
    private void updateSlider() {
        if (mSeekBar == null || mRightText == null || mLeftText == null || mSize <= 0 || mCurrentIndex < 0) {
            return;
        }

        TextView start;
        TextView end;
        if (mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT) {
            start = mRightText;
            end = mLeftText;
            mSeekBar.setReverse(true);
        } else {
            start = mLeftText;
            end = mRightText;
            mSeekBar.setReverse(false);
        }
        int displayedIndex = mPageSeeking ? Math.min(mSeekBar.getProgress(), mSize - 1) : mCurrentIndex;
        start.setText(Integer.toString(displayedIndex + 1));
        end.setText(Integer.toString(mSize));
        mSeekBar.setMax(mSize - 1);
        mSeekBar.setProgress(displayedIndex);
        if (Settings.getReaderPagePreview() && mPageSeeking && mPagePreview != null) {
            mPagePreview.update(displayedIndex, mSize, mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT);
        }
    }

    @Override
    @SuppressLint("SetTextI18n")
    public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
        TextView start;
        if (mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT) {
            start = mRightText;
        } else {
            start = mLeftText;
        }
        if (fromUser && null != start) {
            start.setText(Integer.toString(progress + 1));
        }
        if (fromUser && Settings.getReaderPagePreview()) {
            // Keyboard/accessibility changes may arrive without onStartTrackingTouch.
            if (!mPageSeeking) onStartTrackingTouch(seekBar);
            if (mPagePreview != null) mPagePreview.update(progress, mSize,
                    mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT);
        }
    }

    @Override
    public void onStartTrackingTouch(SeekBar seekBar) {
        SimpleHandler.getInstance().removeCallbacks(mHideSliderRunnable);
        mPageSeeking = true;
        if (autoTransferring) autoRead(mAutoTransferButton);
        if (Settings.getReaderPagePreview() && mPagePreview != null) mPagePreview.show(seekBar.getProgress(), mSize,
                mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT);
        updateAnimatedWebpUi();
    }

    @Override
    public void onStopTrackingTouch(SeekBar seekBar) {
        int progress = seekBar.getProgress();
        boolean commit = mPageSeeking && (!(seekBar instanceof ReversibleSeekBar)
                || !((ReversibleSeekBar) seekBar).wasTouchCancelled());
        if (Settings.getReaderPagePreview() && commit) {
            // Keep browsing after release. Only a thumbnail click commits a reader page.
            if (mPagePreview != null) mPagePreview.update(progress, mSize,
                    mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT);
            return;
        }
        SimpleHandler.getInstance().postDelayed(mHideSliderRunnable, HIDE_SLIDER_DELAY);
        mPageSeeking = false;
        if (mPagePreview != null) mPagePreview.hide();
        if (commit && progress != mCurrentIndex && null != mGalleryView) {
            mGalleryView.setCurrentPage(progress);
        } else updateSlider();
        updateAnimatedWebpUi();
    }

    private void cancelPagePreview() {
        mPageSeeking = false;
        if (mPagePreview != null) mPagePreview.hide();
        updateSlider();
        updateAnimatedWebpUi();
    }

    private void applyPagePreviewSetting() {
        if (!Settings.getReaderPagePreview()) {
            if (mPagePreview != null) {
                cancelPagePreview();
                mPagePreview.close();
                mPagePreview = null;
            }
            return;
        }
        androidx.recyclerview.widget.RecyclerView strip = findViewById(R.id.page_preview_strip);
        if (mPagePreview == null && mGalleryProvider != null && strip != null) {
            mPagePreview = new ReaderPagePreview(this, strip, mGalleryProvider,
                    this::onPreviewPageSelected, this::onPreviewPageBrowsed);
            if (mExistingResults != null) mPagePreview.setResultIndex(mExistingResults.getResultIndex());
            updateSlider();
        }
    }

    void onPreviewPageSelected(int page) {
        if (!Settings.getReaderPagePreview() || !mPageSeeking || page < 0 || page >= mSize) return;
        cancelPagePreview();
        if (mGalleryView != null && page != mCurrentIndex) mGalleryView.setCurrentPage(page);
        SimpleHandler.getInstance().postDelayed(mHideSliderRunnable, HIDE_SLIDER_DELAY);
    }

    void onPreviewPageBrowsed(int page) {
        if (!mPageSeeking || mSeekBar == null) return;
        mSeekBar.setProgress(page);
        TextView label = mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT ? mRightText : mLeftText;
        if (label != null) label.setText(Integer.toString(page + 1));
    }

    @Override
    public void onUpdateCurrentIndex(int index) {
        if (null != mGalleryProvider) {
            mGalleryProvider.putStartPage(index);
        }

        NotifyTask task = mNotifyTaskPool.pop();
        if (task == null) {
            task = new NotifyTask();
        }
        task.setData(NotifyTask.KEY_CURRENT_INDEX, index);
        SimpleHandler.getInstance().post(task);
    }

    @Override
    public void onPageImageReady(int index) {
        SimpleHandler.getInstance().post(() -> {
            if (mTranslationController != null) mTranslationController.onPageReady(index);
            if (mSuperResolutionController != null) mSuperResolutionController.onPageReady(index);
            if (mExistingResults != null) mExistingResults.onPageReady(index);
        });
        boolean lifecycleResumed = mAnimatedWebpLifecycleResumed;
        int lifecycleGeneration = mAnimatedWebpLifecycleGeneration;
        mAnimatedWebpHandler.post(() -> {
            if (lifecycleResumed && mAnimatedWebpLifecycleResumed &&
                    lifecycleGeneration == mAnimatedWebpLifecycleGeneration &&
                    index == mCurrentIndex) {
                updateAnimatedWebpUi();
            }
        });
    }

    private void bindQuickReaderKeyProfile() {
        mQuickReaderKeyProfile.setOnClickListener(view -> {
            cycleReaderKeyProfile();
            keepQuickSettingsVisible();
        });
        mQuickReaderKeyProfile.setOnLongClickListener(view -> {
            chooseReaderKeyProfile();
            keepQuickSettingsVisible();
            return true;
        });
    }

    private void cycleReaderKeyProfile() {
        ReaderKeyProfiles profiles = ReaderKeyProfiles.load();
        switchReaderKeyProfile(profiles, (profiles.selected + 1) % profiles.profiles.size());
    }

    private void updateQuickReaderKeyProfile() {
        if (mQuickReaderKeyProfile == null) return;
        ReaderKeyProfiles profiles = ReaderKeyProfiles.load();
        String name = profiles.active().displayName(this, profiles.selected);
        String label = getString(R.string.reader_keys_profile_label, profiles.selected + 1, name);
        mQuickReaderKeyProfile.setImageDrawable(new ReaderKeyProfileDrawable(this, profiles.selected + 1));
        String description = getString(R.string.reader_keys_quick_profile, label);
        mQuickReaderKeyProfile.setContentDescription(description);
        ViewCompat.setTooltipText(mQuickReaderKeyProfile, description);
    }

    private void applyReaderKeyProfile() {
        updateQuickReaderKeyProfile();
        if (mGalleryView == null) return;
        ReaderKeyProfiles.Profile profile = ReaderKeyProfiles.load().active();
        restoreAnimatedWebpLongPressPlayback();
        synchronized (this) {
            mAnimatedWebpLongPressSpeedSelection = null;
        }
        clearOrientationSwipeGesture();
        mReaderOrientationSwipe = profile.orientationSwipe;
        mGalleryView.setReaderKeyMap(profile.map());
    }

    private void chooseReaderKeyProfile() {
        ReaderKeyProfiles profiles = ReaderKeyProfiles.load();
        String[] names = new String[profiles.profiles.size()];
        for (int i = 0; i < names.length; i++) {
            String name = profiles.profiles.get(i).displayName(this, i);
            names[i] = getString(R.string.reader_keys_profile_label, i + 1, name);
        }
        new AlertDialog.Builder(this).setTitle(R.string.reader_keys_select_profile)
                .setSingleChoiceItems(names, profiles.selected, (dialog, which) -> {
                    switchReaderKeyProfile(profiles, which);
                    dialog.dismiss();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void switchReaderKeyProfile(ReaderKeyProfiles profiles, int selected) {
        profiles.selected = selected;
        profiles.save();
        applyReaderKeyProfile();
        String name = profiles.active().displayName(this, selected);
        int message = name.contains(getString(R.string.reader_keys_profile_keyword))
                ? R.string.reader_keys_switched_named : R.string.reader_keys_switched_custom;
        Toast.makeText(this, getString(message, name), Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean isSequentialPlaybackEnabled() {
        return Settings.getExperimentalAnimatedWebpEnabled() && Settings.getAnimatedWebpAutoAdvance();
    }

    @Override
    public void onReaderKeyAction(int action, int index) {
        int generation = mAnimatedWebpLifecycleGeneration;
        SimpleHandler.getInstance().post(() -> {
            if (!mAnimatedWebpLifecycleResumed || generation != mAnimatedWebpLifecycleGeneration
                    || isFinishing() || isDestroyed() || index != mCurrentIndex
                    || index < 0 || index >= mSize) return;
            switch (action) {
                case ReaderKeyMap.SWITCH_PROFILE -> cycleReaderKeyProfile();
                case ReaderKeyMap.TOGGLE_TRANSLATION -> {
                    if (mTranslationController != null) mTranslationController.toggle();
                }
                case ReaderKeyMap.PAGE_MENU -> showPageDialog(index);
                case ReaderKeyMap.SAVE -> saveImage(index, false, false, true);
                case ReaderKeyMap.SAVE_NEXT -> saveImage(index, false, true, true, true);
                case ReaderKeyMap.SAVE_PREVIOUS -> performPreviousPageSave(index);
                case ReaderKeyMap.SAVE_PREVIOUS_SEQUENTIAL -> {
                    if (isSequentialPlaybackEnabled()
                            && mLayoutMode != GalleryView.LAYOUT_TOP_TO_BOTTOM && index > 0) {
                        performPreviousPageSave(index);
                    }
                }
            }
        });
    }

    @Override
    public void onTapSliderArea() {
        NotifyTask task = mNotifyTaskPool.pop();
        if (task == null) {
            task = new NotifyTask();
        }
        task.setData(NotifyTask.KEY_TAP_SLIDER_AREA, 0);
        SimpleHandler.getInstance().post(task);
    }

    @Override
    public void onTapMenuArea() {
        NotifyTask task = mNotifyTaskPool.pop();
        if (task == null) {
            task = new NotifyTask();
        }
        task.setData(NotifyTask.KEY_TAP_MENU_AREA, 0);
        SimpleHandler.getInstance().post(task);
    }

    @Override
    public void onTapErrorText(int index) {
        NotifyTask task = mNotifyTaskPool.pop();
        if (task == null) {
            task = new NotifyTask();
        }
        task.setData(NotifyTask.KEY_TAP_ERROR_TEXT, index);
        SimpleHandler.getInstance().post(task);
    }

    @Override
    public void onLongPressPage(int index) {
        NotifyTask task = mNotifyTaskPool.pop();
        if (task == null) task = new NotifyTask();
        task.setData(NotifyTask.KEY_LONG_PRESS_PAGE, index);
        SimpleHandler.getInstance().post(task);
    }

    @Override
    public void onAutoTransferDone() {
        if (autoTransferring) {
            autoRead(mAutoTransferButton);
        }
    }

//    @Override
//    public boolean onGenericMotionEvent(MotionEvent event) {
//        //The input source is a pointing device associated with a display.
//        //输入源为可显示的指针设备，如：mouse pointing device(鼠标指针),stylus pointing device(尖笔设备)
//        if (0 != (event.getSource() & InputDevice.SOURCE_CLASS_POINTER)) {
//            switch (event.getAction()) {
//                // process the scroll wheel movement...处理滚轮事件
//                case MotionEvent.ACTION_SCROLL:
//                    //获得垂直坐标上的滚动方向,也就是滚轮向下滚
//                    if (event.getAxisValue(MotionEvent.AXIS_VSCROLL) < 0.0f) {
//                        Log.i("fortest::onGenericMotionEvent", "down");
//                    }
//                    //获得垂直坐标上的滚动方向,也就是滚轮向上滚
//                    else {
//                        Log.i("fortest::onGenericMotionEvent", "up");
//                    }
//                    return true;
//            }
//        }
//        return super.onGenericMotionEvent(event);
//    }


    private void updateTranslationProgressPosition() {
        if (mTranslationController != null && mQuickSettingsPanel != null) {
            mTranslationController.onQuickSettingsPositionChanged(
                    mQuickSettingsPanel.getVisibility() == View.VISIBLE,
                    mQuickSettingsPanel.getBottom() + mQuickSettingsPanel.getTranslationY());
        }
    }

    private void showSlider(View sliderPanel, ObjectAnimator animator) {
        if (null != animator) {
            animator.cancel();
        }
        if (sliderPanel == mQuickSettingsPanel) {
            setQuickSettingsBackgroundAlpha(sliderPanel, getStatusBarBackgroundAlpha(getWindow()));
            sliderPanel.setTranslationY(-sliderPanel.getHeight());
            animator = ObjectAnimator.ofFloat(sliderPanel, "translationY", 0.0f);
        } else {
            sliderPanel.setTranslationY(sliderPanel.getHeight());
            animator = ObjectAnimator.ofFloat(sliderPanel, "translationY", 0.0f);
        }

        sliderPanel.setVisibility(View.VISIBLE);
        updateTranslationProgressPosition();


        animator.setDuration(SLIDER_ANIMATION_DURING);
        animator.setInterpolator(AnimationUtils.FAST_SLOW_INTERPOLATOR);
        animator.addUpdateListener(mUpdateSliderListener);
        animator.addListener(mShowSliderListener);
        animator.start();

        if (null != mSystemUiHelper) {
            mSystemUiHelper.show();
            mShowSystemUi = true;
        }
    }


    private void hideSlider(View sliderPanel, ObjectAnimator animator) {
        if (sliderPanel == mSeekBarPanel) cancelPagePreview();
        if (null != animator) {
            animator.cancel();
        }
        if (sliderPanel == mQuickSettingsPanel) {
            animator = ObjectAnimator.ofFloat(sliderPanel, "translationY", -sliderPanel.getHeight());
        } else {
            animator = ObjectAnimator.ofFloat(sliderPanel, "translationY", sliderPanel.getHeight());
        }

        animator.setDuration(SLIDER_ANIMATION_DURING);
        animator.setInterpolator(AnimationUtils.SLOW_FAST_INTERPOLATOR);
        animator.addUpdateListener(mUpdateSliderListener);
        animator.addListener(mHideSliderListener);
        animator.start();

        if (null != mSystemUiHelper) {
            mSystemUiHelper.hide();
            mShowSystemUi = false;
        }
    }

    /**
     * @param lightness 0 - 200
     */
    private void setScreenLightness(boolean enable, int lightness) {
        if (null == mMaskView) {
            return;
        }

        Window w = getWindow();
        WindowManager.LayoutParams lp = w.getAttributes();
        if (enable) {
            lightness = MathUtils.clamp(lightness, 0, 200);
            if (lightness > 100) {
                mMaskView.setColor(0);
                // Avoid BRIGHTNESS_OVERRIDE_OFF,
                // screen may be off when lp.screenBrightness is 0.0f
                lp.screenBrightness = Math.max((lightness - 100) / 100.0f, 0.01f);
            } else {
                mMaskView.setColor(MathUtils.lerp(0xde, 0x00, lightness / 100.0f) << 24);
                lp.screenBrightness = 0.01f;
            }
        } else {
            mMaskView.setColor(0);
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        }
        w.setAttributes(lp);
    }

    private void applyReadingRefreshRate() {
        if (!ReadingRefreshRate.isSupported()) {
            return;
        }
        Window window = getWindow();
        WindowManager.LayoutParams lp = window.getAttributes();
        int setting = Settings.getReadingRefreshRateHz();
        if (setting == ReadingRefreshRate.SYSTEM_DEFAULT) {
            lp.preferredRefreshRate = 0f;
            lp.preferredDisplayModeId = 0;
        } else {
            Display.Mode mode = ReadingRefreshRate.findBestMode(getDisplay(), setting);
            if (mode != null) {
                lp.preferredDisplayModeId = mode.getModeId();
                lp.preferredRefreshRate = 0f;
            } else {
                lp.preferredRefreshRate = 0f;
                lp.preferredDisplayModeId = 0;
            }
        }
        window.setAttributes(lp);
    }

    private void shareImage(int page) {
        if (null == mGalleryProvider) {
            return;
        }

        File dir = AppConfig.getExternalTempDir();
        if (null == dir) {
            Toast.makeText(this, R.string.error_cant_create_temp_file, Toast.LENGTH_SHORT).show();
            return;
        }
        prepareImageExport(page, UniFile.fromFile(dir), file -> {
            String filename = file.getName();
            if (filename == null) {
                Toast.makeText(this, R.string.error_cant_save_image, Toast.LENGTH_SHORT).show();
                return;
            }


            String mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(MimeTypeMap.getFileExtensionFromUrl(filename));
            if (TextUtils.isEmpty(mimeType)) {
                mimeType = "image/jpeg";
            }

            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.putExtra(Intent.EXTRA_STREAM, file.getUri());
            intent.setType(mimeType);

            try {
                startActivity(Intent.createChooser(intent, getString(R.string.share_image)));
            } catch (Throwable e) {
                ExceptionUtils.throwIfFatal(e);
                Toast.makeText(this, R.string.error_cant_find_activity, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void saveImage(int page) {
        saveImage(page, false, false, false);
    }

    private void performPreviousPageSave(int index) {
        int previousIndex = index - 1;
        if (previousIndex < 0 || previousIndex >= mSize) return;
        long now = SystemClock.elapsedRealtime();
        if (previousIndex == mLastLongPressSaveIndex && mLastLongPressSaveAt != 0L
                && now - mLastLongPressSaveAt < LONG_PRESS_SAVE_DEBOUNCE_MS) return;
        saveImage(previousIndex, true, false, true);
    }

    private void saveImage(int page, boolean previousPageSave,
                           boolean turnPageAfterSave, boolean longPress) {
        saveImage(page, previousPageSave, turnPageAfterSave, longPress, false);
    }

    private void saveImage(int page, boolean previousPageSave,
                           boolean turnPageAfterSave, boolean longPress, boolean explicitTurn) {
        GalleryProvider2 provider = mGalleryProvider;
        if (provider == null || mImageFileOperationPending || mImageFileExecutor.isShutdown()) return;
        // boolean shouldTurn = turnPageAfterSave && (explicitTurn || Settings.getLongPressSaveTurnPage());
        boolean shouldTurn = turnPageAfterSave && explicitTurn;
        UniFile original = provider.getDisplayedOriginalFile(page);
        mImageFileOperationPending = true;
        mImageFileExecutor.execute(() -> {
            GalleryProvider2.SaveResult saved = null;
            try {
                // Resolving the directory can itself access SAF/storage.
                UniFile directory = Settings.getManualImageSaveLocation();
                if (directory != null) {
                    saved = original != null ? saveOriginalCopy(original, directory, provider.getImageFilename(page))
                            : saveImageInDirectory(provider, page, directory);
                }
            } catch (Throwable e) {
                ExceptionUtils.throwIfFatal(e);
                Log.w(TAG, "Unable to save gallery image", e);
            }
            GalleryProvider2.SaveResult result = saved;
            SimpleHandler.getInstance().post(() -> {
                mImageFileOperationPending = false;
                if (isFinishing() || isDestroyed() || mGalleryProvider != provider) return;
                if (result == null) {
                    showSaveErrorNotice(getText(R.string.error_cant_save_image));
                    return;
                }
                if (result.skipped) {
                    hideSaveNotice();
                    Toast.makeText(this, R.string.image_save_skipped, Toast.LENGTH_SHORT).show();
                    return;
                }
                showSaveNotice(getString(result.overwritten
                                ? R.string.image_overwritten : R.string.image_saved,
                        result.file.getUri()), result.file,
                        page, previousPageSave, result.overwritten);
                sendBroadcast(new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE,
                        result.file.getUri()));
                if (longPress) {
                    mLastLongPressSaveIndex = page;
                    mLastLongPressSaveAt = SystemClock.elapsedRealtime();
                }
                // Do not turn an unrelated page if the reader moved or left during the copy.
                if (shouldTurn && mAnimatedWebpLifecycleResumed
                        && mCurrentIndex == page && mGalleryView != null) {
                    if (explicitTurn) {
                        if (page + 1 < mSize) mGalleryView.setCurrentPage(page + 1);
                    } else if (mLayoutMode == GalleryView.LAYOUT_RIGHT_TO_LEFT) mGalleryView.pageLeft();
                    else mGalleryView.pageRight();
                }
            });
        });
    }

    private void showSaveNotice(CharSequence message) {
        showSaveNotice(message, null, -1, false, false);
    }

    private void showSaveNotice(CharSequence message, @Nullable UniFile undoFile,
                                int savedPage, boolean previousPageSave, boolean overwritten) {
        View notice = mSaveNotice;
        ImageView icon = mSaveNoticeIcon;
        if (notice == null || icon == null) {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        boolean repeated = notice.getVisibility() == View.VISIBLE && notice.getAlpha() > 0.0f;

        mSaveNoticeGeneration++;
        notice.removeCallbacks(mHideSaveNoticeRunnable);
        cancelSaveNoticeAnimation();
        icon.setImageResource(previousPageSave ? R.drawable.v_save_previous_x24
                : overwritten ? R.drawable.v_save_overwrite_x24
                : R.drawable.v_save_x24);
        mSaveNoticeUndoFile = undoFile;
        mSaveNoticeUndoPage = undoFile != null ? savedPage : -1;
        notice.setClickable(undoFile != null);
        notice.setFocusable(undoFile != null);
        notice.setVisibility(View.VISIBLE);
        CharSequence accessibilityMessage = undoFile != null
                ? getString(R.string.image_save_undo_description, message)
                : message;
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
            animator.setDuration(SAVE_NOTICE_REPEAT_DURATION_MS);
        } else {
            notice.setAlpha(0.0f);
            notice.setScaleX(0.76f);
            notice.setScaleY(0.76f);
            notice.setTranslationX(10.0f * density);
            notice.setTranslationY(-10.0f * density);
            icon.setAlpha(0.5f);

            ObjectAnimator alpha = ObjectAnimator.ofFloat(notice, View.ALPHA, 0.0f, 1.0f);
            ObjectAnimator scaleX = ObjectAnimator.ofFloat(
                    notice, View.SCALE_X, 0.76f, 1.08f, 1.0f);
            ObjectAnimator scaleY = ObjectAnimator.ofFloat(
                    notice, View.SCALE_Y, 0.76f, 1.08f, 1.0f);
            ObjectAnimator translationX = ObjectAnimator.ofFloat(
                    notice, View.TRANSLATION_X, 10.0f * density, 0.0f);
            ObjectAnimator translationY = ObjectAnimator.ofFloat(
                    notice, View.TRANSLATION_Y, -10.0f * density, 0.0f);
            animator.playTogether(alpha, scaleX, scaleY, translationX, translationY);
            animator.setDuration(SAVE_NOTICE_ENTER_DURATION_MS);
        }
        animator.setInterpolator(AnimationUtils.SLOW_FAST_SLOW_INTERPOLATOR);
        mSaveNoticeAnimator = animator;
        animator.start();
        notice.postDelayed(mHideSaveNoticeRunnable, SAVE_NOTICE_DURATION_MS);
    }

    private void undoLastImageSave() {
        UniFile file = mSaveNoticeUndoFile;
        if (file == null || mImageFileOperationPending || mImageFileExecutor.isShutdown()) return;
        int generation = mSaveNoticeGeneration;
        int undonePage = mSaveNoticeUndoPage;
        mImageFileOperationPending = true;
        if (mSaveNotice != null) mSaveNotice.setClickable(false);
        mImageFileExecutor.execute(() -> {
            boolean removed = false;
            try {
                removed = !file.exists() || file.delete() || !file.exists();
            } catch (Throwable e) {
                ExceptionUtils.throwIfFatal(e);
                Log.w(TAG, "Failed to undo image save at " + file.getUri(), e);
            }
            boolean success = removed;
            SimpleHandler.getInstance().post(() -> {
                mImageFileOperationPending = false;
                if (isFinishing() || isDestroyed()) return;
                if (!success) {
                    if (mSaveNoticeUndoFile == file && mSaveNotice != null) {
                        mSaveNotice.setClickable(true);
                    }
                    Toast.makeText(this, R.string.error_cant_undo_image_save,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                if (undonePage == mLastLongPressSaveIndex) {
                    mLastLongPressSaveIndex = -1;
                    mLastLongPressSaveAt = 0L;
                }
                sendBroadcast(new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, file.getUri()));
                if (generation == mSaveNoticeGeneration) hideSaveNotice();
                Toast.makeText(this, R.string.image_save_undone, Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void showSaveErrorNotice(CharSequence message) {
        hideSaveNotice();
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void hideSaveNotice() {
        View notice = mSaveNotice;
        if (notice == null || notice.getVisibility() != View.VISIBLE) {
            clearSaveNoticeAction();
            return;
        }

        notice.removeCallbacks(mHideSaveNoticeRunnable);
        cancelSaveNoticeAnimation();
        clearSaveNoticeAction();
        final int generation = mSaveNoticeGeneration;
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
        animator.setDuration(SAVE_NOTICE_EXIT_DURATION_MS);
        animator.setInterpolator(AnimationUtils.SLOW_FAST_INTERPOLATOR);
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (generation == mSaveNoticeGeneration && mSaveNotice == notice) {
                    notice.setVisibility(View.GONE);
                }
            }
        });
        mSaveNoticeAnimator = animator;
        animator.start();
    }

    private void clearSaveNoticeAction() {
        mSaveNoticeUndoFile = null;
        mSaveNoticeUndoPage = -1;
        if (mSaveNotice != null) {
            mSaveNotice.setClickable(false);
            mSaveNotice.setFocusable(false);
        }
    }

    private void cancelSaveNoticeAnimation() {
        AnimatorSet animator = mSaveNoticeAnimator;
        mSaveNoticeAnimator = null;
        if (animator != null) {
            animator.cancel();
        }
    }

    @Nullable
    private static GalleryProvider2.SaveResult saveImageInDirectory(
            @NonNull GalleryProvider2 provider, int page, @NonNull UniFile dir) {
        try {
            return provider.saveWithResult(page, dir, provider.getImageFilename(page));
        } catch (Throwable e) {
            ExceptionUtils.throwIfFatal(e);
            Log.w(TAG, "Failed to save image to " + dir.getUri(), e);
            return null;
        }
    }

    private void prepareImageExport(int page, UniFile directory, java.util.function.Consumer<UniFile> ready) {
        prepareImageExport(page, directory, false, ready);
    }

    @Nullable
    private static GalleryProvider2.SaveResult saveOriginalCopy(UniFile original, UniFile directory, String filename)
            throws java.io.IOException {
        String name = original.getName();
        if (name == null || name.lastIndexOf('.') < 0) return null;
        GalleryProvider2.SaveResult result = null;
        try (java.io.InputStream input = original.openInputStream()) {
            result = GalleryProvider2.prepareSaveDestination(directory, filename + "_orn" + name.substring(name.lastIndexOf('.')));
            if (result == null) return null;
            if (original.getUri().equals(result.file.getUri())) return result.skipped();
            try (java.io.OutputStream output = result.file.openOutputStream(false)) {
                IOUtils.copy(input, output);
            }
            return result;
        } catch (java.io.IOException | RuntimeException error) {
            if (result != null) result.deleteIfCreated();
            throw error;
        }
    }

    private void prepareImageExport(int page, UniFile directory, boolean useDisplayedOriginal,
                                    java.util.function.Consumer<UniFile> ready) {
        GalleryProvider2 provider = mGalleryProvider;
        if (provider == null || directory == null || mImageFileOperationPending || mImageFileExecutor.isShutdown()) return;
        UniFile original = useDisplayedOriginal ? provider.getDisplayedOriginalFile(page) : null;
        mImageFileOperationPending = true;
        mImageFileExecutor.execute(() -> {
            UniFile saved = null;
            try {
                String filename = provider.getImageFilename(page);
                if (original == null) saved = provider.save(page, directory, filename);
                else {
                    GalleryProvider2.SaveResult result = saveOriginalCopy(original, directory, filename);
                    if (result != null) saved = result.file;
                }
            } catch (java.io.IOException | RuntimeException failure) {
                Log.w(TAG, "Unable to export gallery image", failure);
            }
            UniFile result = saved;
            SimpleHandler.getInstance().post(() -> {
                mImageFileOperationPending = false;
                if (isFinishing() || isDestroyed() || mGalleryProvider != provider) return;
                if (result == null) showSaveErrorNotice(getText(R.string.error_cant_save_image));
                else ready.accept(result);
            });
        });
    }

    private void saveImageTo(int page) {
        if (mGalleryProvider == null || mCacheFileName != null) {
            return;
        }
        File dir = getCacheDir();
        prepareImageExport(page, UniFile.fromFile(dir), true, file -> {
            String filename = file.getName();
            if (filename == null) {
                showSaveErrorNotice(getText(R.string.error_cant_save_image));
                return;
            }
            File staged = new File(dir, filename);
            if (!launchImageSaveTo(staged, filename, null)) staged.delete();
        });
    }

    /** On success the picker owns the cache file until it returns, including on rotation. */
    public boolean launchImageSaveTo(File staged, String filename, @Nullable java.util.function.Consumer<Boolean> callback) {
        if (isFinishing() || isDestroyed() || mCacheFileName != null) return false;
        mCacheFileName = staged.getName();
        mImageSaveToCallback = callback;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        String extension = com.hippo.lib.yorozuya.FileUtils.getExtensionFromFilename(filename);
        String mime = extension == null ? null : android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        intent.setType(mime != null && mime.startsWith("image/") ? mime : "image/*");
        intent.putExtra(Intent.EXTRA_TITLE, filename);
        try {
            startActivityForResult(intent, WRITE_REQUEST_CODE);
            return true;
        } catch (RuntimeException error) {
            mCacheFileName = null;
            mImageSaveToCallback = null;
            Toast.makeText(this, R.string.error_cant_find_activity, Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent resultData) {
        super.onActivityResult(requestCode, resultCode, resultData);
        if (requestCode == IMAGE_FOLDER_REQUEST_CODE) {
            if (resultCode == Activity.RESULT_OK && resultData != null && resultData.getData() != null) {
                Uri tree = resultData.getData();
                int flags = resultData.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
                try {
                    if ((resultData.getFlags() & Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) != 0)
                        getContentResolver().takePersistableUriPermission(tree, flags);
                } catch (SecurityException failure) {
                    Log.w(TAG, "Folder permission is available only for this visit", failure);
                }
                Intent open = new Intent(this, LocalViewerActivity.class).setAction(ACTION_LOCAL_FOLDER)
                        .setData(tree).addFlags(flags | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
                        .putExtra(KEY_FILENAME, LocalFolderGallerySource.create(tree, "").encode())
                        .putExtra(KEY_LOCAL_SELECTED_IMAGE_URI, mUri)
                        .putExtra(KEY_LOCAL_RESUME_FILENAME, ExternalImageFileResolver.queryDisplayName(this, mUri));
                startActivity(open);
                finish();
            }
            return;
        }
        if (requestCode != WRITE_REQUEST_CODE || mCacheFileName == null) return;
        File staged = new File(getCacheDir(), mCacheFileName);
        java.util.function.Consumer<Boolean> callback = mImageSaveToCallback;
        mCacheFileName = null;
        mImageSaveToCallback = null;
        Uri uri = resultCode == Activity.RESULT_OK && resultData != null ? resultData.getData() : null;
        if (uri == null) {
            staged.delete();
            if (callback != null) callback.accept(false);
            return;
        }
        Context app = getApplicationContext();
        EhApplication.getExecutorService(app).execute(() -> {
            boolean written = false;
            try (InputStream input = new FileInputStream(staged);
                 OutputStream output = app.getContentResolver().openOutputStream(uri, "wt")) {
                if (output == null) throw new IOException("No output stream for selected document");
                IOUtils.copy(input, output);
                output.flush();
                written = true;
            } catch (IOException | RuntimeException error) {
                written = false;
                Log.w(TAG, "Unable to write selected document", error);
            } finally {
                staged.delete();
            }
            boolean success = written;
            if (success) app.sendBroadcast(new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, uri));
            else {
                try {
                    if (android.provider.DocumentsContract.isDocumentUri(app, uri)) {
                        android.provider.DocumentsContract.deleteDocument(app.getContentResolver(), uri);
                    }
                } catch (IOException | RuntimeException error) {
                    Log.w(TAG, "Unable to remove incomplete document", error);
                }
            }
            SimpleHandler.getInstance().post(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    if (success) showSaveNotice(getString(R.string.image_saved, uri.getPath()));
                    else showSaveErrorNotice(getText(R.string.error_cant_save_image));
                }
                if (callback != null) callback.accept(success);
            });
        });
    }


    private void showPageDialog(final int page) {
        Resources resources = GalleryActivity.this.getResources();
        AlertDialog.Builder builder = new AlertDialog.Builder(GalleryActivity.this);
        builder.setTitle(resources.getString(R.string.page_menu_title, page + 1));

        final CharSequence[] items;
        CharSequence[] baseItems = new CharSequence[]{getString(R.string.page_menu_refresh), getString(R.string.page_menu_share), getString(R.string.page_menu_save), getString(R.string.page_menu_save_to), getString(R.string.translation_title), getString(R.string.sr_title)};
        if (mGalleryProvider instanceof ArchiveGalleryProvider) {
            items = java.util.Arrays.copyOf(baseItems, baseItems.length + 1);
            items[baseItems.length] = getString(R.string.archive_results_directory);
        } else items = baseItems;
        // Match AlertDialog.setItems(): both the row layout and Context come from the dialog theme.
        TypedArray dialogStyle = builder.getContext().obtainStyledAttributes(null,
                androidx.appcompat.R.styleable.AlertDialog, androidx.appcompat.R.attr.alertDialogStyle, 0);
        int itemLayout = dialogStyle.getResourceId(androidx.appcompat.R.styleable.AlertDialog_listItemLayout,
                androidx.appcompat.R.layout.select_dialog_item_material);
        dialogStyle.recycle();
        ArrayAdapter<CharSequence> adapter = new ArrayAdapter<>(builder.getContext(), itemLayout,
                android.R.id.text1, new java.util.ArrayList<>(java.util.Arrays.asList(items))) {
            @Override public boolean hasStableIds() { return true; }
        };
        mPageDialogItems = adapter;
        if (mOriginalController != null) adapter.add(getString(R.string.original_title));
        addReaderModeActions();
        pageDialogListener(builder, adapter, page);
        builder.setOnDismissListener(dialog -> {
            if (mPageDialogItems == adapter) mPageDialogItems = null;
        });
        builder.show();
    }

    private void pageDialogListener(AlertDialog.Builder builder, ArrayAdapter<CharSequence> items, int page) {
        builder.setAdapter(items, (dialog, which) -> {
            if (mGalleryProvider == null) {
                return;
            }
            if (which >= 6 && !(mGalleryProvider instanceof ArchiveGalleryProvider)) {
                String action = items.getItem(which).toString();
                if (mOriginalController != null && action.equals(getString(R.string.original_title))) {
                    mOriginalController.showMenu(page);
                } else if (action.equals(getString(R.string.range_read_downloaded))
                        || (mRangeReaderMode && action.equals(getString(R.string.gallery_read_full)))) {
                    switchRangeReaderMode(page);
                } else if (canSwitchReaderMode()) switchReaderMode(page);
                return;
            }

            switch (which) {
                case 0: // Refresh
                    if (mTranslationController != null) mTranslationController.onPageReload(page);
                    if (mSuperResolutionController != null) mSuperResolutionController.onPageReload(page);
                    mGalleryProvider.removeCache(page);
                    mGalleryProvider.forceRequest(page);
                    break;
                case 1: // Share
                    shareImage(page);
                    break;
                case 2: // Save
                    saveImage(page);
                    break;
                case 3: // Save to
                    saveImageTo(page);
                    break;
                case 4:
                    if (mTranslationController != null) mTranslationController.showMenu(page);
                    break;
                case 5:
                    if (mSuperResolutionController != null) mSuperResolutionController.showMenu(page);
                    break;
                case 6:
                    if (mGalleryProvider instanceof ArchiveGalleryProvider archive) {
                        com.hippo.ehviewer.gallery.ArchiveResultPermission.request(this,
                                archive.getArchiveUri(), this::onArchiveResultDirectoryChanged);
                    } else if (canSwitchReaderMode()) switchReaderMode(page);
                    break;
            }
        });
    }

    private void loadReaderUpdateRecord() {
        if (!ACTION_EH.equals(mAction) || mGalleryInfo == null || mGalleryInfo.gid <= 0) return;
        Context application = getApplicationContext();
        long gid = getIntent().getLongExtra(KEY_READER_UPDATE_RECORD_GID,
                mUpdateRecordGid > 0 ? mUpdateRecordGid : mGalleryInfo.gid);
        long time = getIntent().getLongExtra(KEY_READER_UPDATE_RECORD_TIME, mUpdateRecordTime);
        EhApplication.getExecutorService(application).execute(() -> {
            GalleryUpdateRecord loaded = null;
            try {
                loaded = GalleryUpdateRecordStore.get(application).find(gid);
            } catch (RuntimeException e) {
                Log.w(TAG, "Unable to read reader update record", e);
            }
            GalleryUpdateRecord record = loaded;
            SimpleHandler.getInstance().post(() -> {
                if (isFinishing() || isDestroyed()) return;
                mReaderUpdateRecordLoaded = true;
                mReaderUpdateRecord = record != null && (time <= 0 || record.completedAt == time)
                        ? record : null;
                // The first menu may already be open while the initial lookup finishes.
                addReaderModeActions();
            });
        });
    }

    private void addReaderModeActions() {
        if (mPageDialogItems == null || !ACTION_EH.equals(mAction) || mGalleryInfo == null) return;
        if (canSwitchReaderMode()) {
            String action = getString(mUpdateRecordTime > 0 || mParentPreviewGid > 0
                    ? R.string.gallery_read_full
                    : R.string.gallery_read_updates);
            if (mPageDialogItems.getPosition(action) < 0) mPageDialogItems.add(action);
        }
        if (mRangeReaderMode || GalleryDownloadRangeStore.isRange(mGalleryInfo.gid)) {
            String action = getString(mRangeReaderMode ? R.string.gallery_read_full : R.string.range_read_downloaded);
            if (mPageDialogItems.getPosition(action) < 0) mPageDialogItems.add(action);
        }
    }

    private void switchRangeReaderMode(int page) {
        if (mGalleryProvider == null || mGalleryInfo == null || mReaderModeSwitchLoading
                || mPendingReaderModeSwitch != null || page < 0 || page >= mGalleryProvider.size()) return;
        int sourcePage = mGalleryProvider.getSourcePage(page);
        if (mRangeReaderMode) { restartReaderForMode(rangeReaderIntent(false, sourcePage)); return; }
        mReaderModeSwitchLoading = true;
        GalleryInfo gallery = mGalleryInfo;
        Context application = getApplicationContext();
        EhApplication.getExecutorService(application).execute(() -> {
            boolean valid = false;
            try { valid = new RangeGalleryProvider(application, gallery, sourcePage).hasSelectedPages(); }
            catch (RuntimeException e) { Log.w(TAG, "Unable to read downloaded range", e); }
            boolean readable = valid;
            SimpleHandler.getInstance().post(() -> {
                mReaderModeSwitchLoading = false;
                if (isFinishing() || isDestroyed()) return;
                if (!readable) Toast.makeText(this, R.string.range_download_no_pages, Toast.LENGTH_SHORT).show();
                else restartReaderForMode(rangeReaderIntent(true, sourcePage));
            });
        });
    }

    private Intent rangeReaderIntent(boolean range, int sourcePage) {
        Intent intent = new Intent(getIntent()).setAction(ACTION_EH);
        intent.putExtra(KEY_GALLERY_INFO, mGalleryInfo);
        intent.removeExtra(DATA_IN_EVENT);
        intent.putExtra(KEY_RANGE_READER_MODE, range);
        intent.putExtra(KEY_RANGE_SOURCE_PAGE, sourcePage);
        intent.putExtra(KEY_PAGE, range ? -1 : sourcePage);
        intent.putExtra(KEY_UPDATE_RECORD_TIME, 0L);
        intent.putExtra(KEY_UPDATE_RECORD_GID, 0L);
        intent.removeExtra(KEY_PARENT_PREVIEW_GID);
        intent.removeExtra(KEY_PARENT_PREVIEW_TOKEN);
        intent.putExtra(ReadingHistory.KEY_SOURCE, ReadingHistory.DOWNLOAD);
        return intent;
    }

    private boolean canSwitchReaderMode() {
        return ACTION_EH.equals(mAction) && mGalleryInfo != null && mGalleryInfo.gid > 0
                && (mUpdateRecordTime > 0 || mParentPreviewGid > 0 || mReaderUpdateRecord != null
                || (mReaderUpdateRecordLoaded
                && getIntent().getLongExtra(KEY_READER_UPDATE_RECORD_TIME, 0L) > 0));
    }

    private void switchReaderMode(int page) {
        if (!canSwitchReaderMode() || mReaderModeSwitchLoading || mPendingReaderModeSwitch != null
                || mGalleryProvider == null || page < 0 || page >= mGalleryProvider.size()) return;
        int sourcePage = mGalleryProvider.getSourcePage(page);
        if (mParentPreviewGid > 0) {
            restartReaderForMode(readerModeIntent(false, sourcePage, 0L, 0L));
            return;
        }
        if (mUpdateRecordTime > 0) {
            Intent intent = readerModeIntent(false, sourcePage, mUpdateRecordGid, mUpdateRecordTime);
            restartReaderForMode(intent);
            return;
        }
        GalleryUpdateRecord record = mReaderUpdateRecord;
        if (record == null || record.isFailure()) {
            Toast.makeText(this, R.string.gallery_update_record_invalid, Toast.LENGTH_SHORT).show();
            return;
        }
        mReaderModeSwitchLoading = true;
        Context application = getApplicationContext();
        GalleryInfo gallery = mGalleryInfo;
        EhApplication.getExecutorService(application).execute(() -> {
            boolean readable = false;
            try {
                DownloadInfo local = EhApplication.getDownloadManager(application).getDownloadInfo(gallery.gid);
                readable = local != null && local.state == DownloadInfo.STATE_FINISH
                        && local.archiveUri == null && GalleryUpdateManager.getPlan(gallery.gid) == null
                        && new UpdatedGalleryProvider(application, gallery, record.targetGid,
                                record.completedAt).hasReadablePages();
            } catch (RuntimeException e) {
                Log.w(TAG, "Unable to validate reader update pages", e);
            }
            boolean valid = readable;
            SimpleHandler.getInstance().post(() -> {
                mReaderModeSwitchLoading = false;
                if (isFinishing() || isDestroyed()) return;
                if (!valid) {
                    Toast.makeText(this, R.string.gallery_update_record_invalid, Toast.LENGTH_SHORT).show();
                    return;
                }
                restartReaderForMode(readerModeIntent(true, sourcePage,
                        record.targetGid, record.completedAt));
            });
        });
    }

    private Intent readerModeIntent(boolean updates, int sourcePage, long gid, long time) {
        Intent intent = new Intent(getIntent());
        intent.setAction(ACTION_EH);
        intent.putExtra(KEY_RANGE_READER_MODE, false);
        intent.putExtra(KEY_GALLERY_INFO, mGalleryInfo);
        intent.removeExtra(DATA_IN_EVENT);
        intent.putExtra(KEY_READER_UPDATE_RECORD_GID, gid > 0 ? gid : mGalleryInfo.gid);
        intent.putExtra(KEY_READER_UPDATE_RECORD_TIME, time);
        intent.putExtra(KEY_UPDATE_RECORD_GID, updates ? gid : 0L);
        intent.putExtra(KEY_UPDATE_RECORD_TIME, updates ? time : 0L);
        intent.removeExtra(KEY_PARENT_PREVIEW_GID);
        intent.removeExtra(KEY_PARENT_PREVIEW_TOKEN);
        intent.putExtra(KEY_PAGE, updates ? -1 : sourcePage);
        if (updates) {
            intent.putExtra(KEY_UPDATE_SOURCE_PAGE, sourcePage);
            intent.putExtra(ReadingHistory.KEY_SOURCE, ReadingHistory.UPDATE);
        } else {
            intent.removeExtra(KEY_UPDATE_SOURCE_PAGE);
            if (ReadingHistory.UPDATE.equals(intent.getStringExtra(ReadingHistory.KEY_SOURCE))) {
                intent.putExtra(ReadingHistory.KEY_SOURCE, ReadingHistory.DOWNLOAD);
            }
        }
        return intent;
    }

    void restartReaderForMode(Intent intent) {
        // Keep the old Intent until onDestroy has saved progress for the old mode.
        mPendingReaderModeSwitch = intent;
        recreate();
    }

    public void onArchiveResultDirectoryChanged() {
        if (mExistingResults != null) mExistingResults.resume();
    }

    private class GalleryMenuHelper implements DialogInterface.OnClickListener {

        private final View mView;
        private final ReaderKeyProfiles mReaderKeyProfiles;
        private final Spinner mReaderKeyProfile;
        private final Spinner mScreenRotation;
        private final Spinner mReadingDirection;
        private final Spinner mScaleMode;
        private final Spinner mStartPosition;
        private final SeekBar mStartTransferTime;
        private final EditText mStartTransferTimeInput;
        // private final SwitchCompat mDirectSave;
        // private final SwitchCompat mLongPressSaveTurnPage;
        // private final SwitchCompat mQuickPageTurn;
        private final SwitchCompat mKeepScreenOn;
        private final SwitchCompat mShowClock;
        private final SwitchCompat mShowProgress;
        private final SwitchCompat mShowBattery;
        private final SwitchCompat mShowPageInterval;
        private final SwitchCompat mPreferExistingResults;
        private final SwitchCompat mVolumePage;
        private final SwitchCompat mReverseVolumePage;
        private final SwitchCompat mReadingFullscreen;
        private final SwitchCompat mCustomScreenLightness;
        private final SeekBar mScreenLightness;
        private final SwitchCompat mAnimatedWebpEnabled;
        private final View mAnimatedWebpSettings;
        private final SwitchCompat mAnimatedWebpShowTime;
        private final SwitchCompat mAnimatedWebpAllowSeek;
        private final SwitchCompat mAnimatedWebpAutoAdvance;
        private final SwitchCompat mAnimatedWebpAutoTransferButton;
        private final EditText mAnimatedWebpLongPressSpeed;

        @SuppressLint("InflateParams")
        public GalleryMenuHelper(Context context) {
            mView = LayoutInflater.from(context).inflate(R.layout.dialog_gallery_menu, null);
            mReaderKeyProfiles = ReaderKeyProfiles.load();
            mReaderKeyProfile = mView.findViewById(R.id.reader_key_profile);
            String[] profileNames = new String[mReaderKeyProfiles.profiles.size()];
            for (int i = 0; i < profileNames.length; i++) {
                String name = mReaderKeyProfiles.profiles.get(i).displayName(context, i);
                profileNames[i] = context.getString(R.string.reader_keys_profile_label, i + 1, name);
            }
            ArrayAdapter<String> profileAdapter = new ArrayAdapter<>(context,
                    R.layout.item_cute_spinner_item, profileNames);
            profileAdapter.setDropDownViewResource(
                    androidx.appcompat.R.layout.support_simple_spinner_dropdown_item);
            mReaderKeyProfile.setAdapter(profileAdapter);
            mReaderKeyProfile.setSelection(mReaderKeyProfiles.selected);
            mScreenRotation = mView.findViewById(R.id.screen_rotation);
            mReadingDirection = mView.findViewById(R.id.reading_direction);
            mScaleMode = mView.findViewById(R.id.page_scaling);
            mStartPosition = mView.findViewById(R.id.start_position);
            mStartTransferTime = mView.findViewById(R.id.start_transfer_time);
            mStartTransferTimeInput = mView.findViewById(R.id.start_transfer_time_input);
            // mDirectSave = mView.findViewById(R.id.direct_save);
            // mLongPressSaveTurnPage = mView.findViewById(R.id.long_press_save_turn_page);
            // mQuickPageTurn = mView.findViewById(R.id.quick_page_turn);
            mKeepScreenOn = mView.findViewById(R.id.keep_screen_on);
            mShowClock = mView.findViewById(R.id.show_clock);
            mShowProgress = mView.findViewById(R.id.show_progress);
            mShowBattery = mView.findViewById(R.id.show_battery);
            mShowPageInterval = mView.findViewById(R.id.show_page_interval);
            mPreferExistingResults = mView.findViewById(R.id.prefer_existing_results);
            mVolumePage = mView.findViewById(R.id.volume_page);
            mReverseVolumePage = mView.findViewById(R.id.reverse_volume_page);
            mReadingFullscreen = mView.findViewById(R.id.reading_fullscreen);
            mCustomScreenLightness = mView.findViewById(R.id.custom_screen_lightness);
            mScreenLightness = mView.findViewById(R.id.screen_lightness);
            mAnimatedWebpEnabled = mView.findViewById(R.id.animated_webp_enabled);
            mAnimatedWebpSettings = mView.findViewById(R.id.animated_webp_settings);
            mAnimatedWebpShowTime = mView.findViewById(R.id.animated_webp_show_time);
            mAnimatedWebpAllowSeek = mView.findViewById(R.id.animated_webp_allow_seek);
            mAnimatedWebpAutoAdvance = mView.findViewById(R.id.animated_webp_auto_advance);
            mAnimatedWebpAutoTransferButton =
                    mView.findViewById(R.id.animated_webp_auto_transfer_button);
            mAnimatedWebpLongPressSpeed =
                    mView.findViewById(R.id.animated_webp_long_press_speed);

            mScreenRotation.setSelection(Settings.getScreenRotation());
            mReadingDirection.setSelection(Settings.getReadingDirection());
            mScaleMode.setSelection(Settings.getPageScaling());
            mStartPosition.setSelection(Settings.getStartPosition());
            configureStartTransferTime();
            // mDirectSave.setChecked(Settings.getDirectSave());
            // mLongPressSaveTurnPage.setChecked(Settings.getLongPressSaveTurnPage());
            // mQuickPageTurn.setChecked(Settings.getQuickPageTurn());
            mKeepScreenOn.setChecked(Settings.getKeepScreenOn());
            mShowClock.setChecked(Settings.getShowClock());
            mShowProgress.setChecked(Settings.getShowProgress());
            mShowBattery.setChecked(Settings.getShowBattery());
            mShowPageInterval.setChecked(Settings.getShowPageInterval());
            mPreferExistingResults.setChecked(Settings.getBoolean(GalleryResultIndex.PREFER_EXISTING, false));
            mVolumePage.setChecked(Settings.getVolumePage());
            mReverseVolumePage.setChecked(Settings.getReverseVolumePage());
            mReadingFullscreen.setChecked(Settings.getReadingFullscreen());
            mCustomScreenLightness.setChecked(Settings.getCustomScreenLightness());
            mScreenLightness.setProgress(Settings.getScreenLightness());
            mScreenLightness.setEnabled(Settings.getCustomScreenLightness());
            mAnimatedWebpEnabled.setChecked(Settings.getExperimentalAnimatedWebpEnabled());
            mAnimatedWebpShowTime.setChecked(Settings.getAnimatedWebpShowTime());
            mAnimatedWebpAllowSeek.setChecked(Settings.getAnimatedWebpAllowSeek());
            mAnimatedWebpAutoAdvance.setChecked(Settings.getAnimatedWebpAutoAdvance());
            mAnimatedWebpAutoTransferButton.setChecked(
                    Settings.getAnimatedWebpAutoTransferButton());
            setAnimatedWebpLongPressSpeedInput(
                    Settings.getAnimatedWebpLongPressSpeed());
            mAnimatedWebpLongPressSpeed.setOnFocusChangeListener((view, hasFocus) -> {
                if (!hasFocus) {
                    setAnimatedWebpLongPressSpeedInput(
                            getAnimatedWebpLongPressSpeedInput());
                }
            });
            updateAnimatedWebpSettingsVisibility(mAnimatedWebpEnabled.isChecked());

            // mDirectSave.setOnCheckedChangeListener(this::onDirectSaveChange);
            mVolumePage.setOnCheckedChangeListener(this::onVolumePageChange);

            // mLongPressSaveTurnPage.setVisibility(
                    // Settings.getDirectSave() ? View.VISIBLE : View.GONE);

            if (Settings.getVolumePage()) {
                mReverseVolumePage.setVisibility(View.VISIBLE);

            } else {
                mReverseVolumePage.setVisibility(View.GONE);
            }

            mCustomScreenLightness.setOnCheckedChangeListener((buttonView, isChecked) -> mScreenLightness.setEnabled(isChecked));
            mAnimatedWebpEnabled.setOnCheckedChangeListener((buttonView, isChecked) ->
                    updateAnimatedWebpSettingsVisibility(isChecked));
        }

        private void updateAnimatedWebpSettingsVisibility(boolean enabled) {
            mAnimatedWebpSettings.setVisibility(enabled ? View.VISIBLE : View.GONE);
        }

        private float getAnimatedWebpLongPressSpeedInput() {
            String normalized = Settings.normalizeAnimatedWebpLongPressSpeed(
                    mAnimatedWebpLongPressSpeed.getText().toString());
            if (normalized == null) {
                return Settings.getAnimatedWebpLongPressSpeed();
            }
            return Float.parseFloat(normalized);
        }

        private void setAnimatedWebpLongPressSpeedInput(float speed) {
            String value = Settings.normalizeAnimatedWebpLongPressSpeed(
                    String.format(Locale.US, "%.1f", speed));
            if (value == null) value = "2.0";
            if (!value.contentEquals(mAnimatedWebpLongPressSpeed.getText())) {
                mAnimatedWebpLongPressSpeed.setText(value);
                mAnimatedWebpLongPressSpeed.setSelection(value.length());
            }
        }

        private void configureStartTransferTime() {
            int transferTime = Settings.getStartTransferTime();
            mStartTransferTime.setMax(
                    Settings.startTransferTimeToProgress(
                            Settings.MAX_START_TRANSFER_SLIDER_TIME_MS));
            mStartTransferTime.setProgress(
                    Settings.startTransferTimeToProgress(transferTime));
            setTransferTimeInput(transferTime);

            mStartTransferTime.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser) {
                        setTransferTimeInput(Settings.startTransferProgressToTime(progress));
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                }
            });
            mStartTransferTimeInput.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    Integer transferTime = parseTransferTime(s.toString());
                    if (transferTime != null) {
                        mStartTransferTime.setProgress(
                                Settings.startTransferTimeToProgress(transferTime));
                    }
                }
            });
            mStartTransferTimeInput.setOnFocusChangeListener((view, hasFocus) -> {
                if (!hasFocus) {
                    setTransferTimeInput(getTransferTimeInput());
                }
            });
        }

        @Nullable
        private Integer parseTransferTime(String value) {
            if (TextUtils.isEmpty(value)) {
                return null;
            }
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException e) {
                return null;
            }
        }

        private int getTransferTimeInput() {
            Integer transferTime = parseTransferTime(mStartTransferTimeInput.getText().toString());
            if (transferTime == null) {
                return Settings.getStartTransferTime();
            }
            return MathUtils.clamp(transferTime,
                    Settings.MIN_START_TRANSFER_TIME_MS, Settings.MAX_START_TRANSFER_TIME_MS);
        }

        private void setTransferTimeInput(int transferTime) {
            String value = Integer.toString(transferTime);
            if (!value.contentEquals(mStartTransferTimeInput.getText())) {
                mStartTransferTimeInput.setText(value);
                mStartTransferTimeInput.setSelection(value.length());
            }
        }

        private void onVolumePageChange(CompoundButton compoundButton, boolean b) {
            if (compoundButton.isChecked()) {
                mReverseVolumePage.setVisibility(View.VISIBLE);
            } else {
                mReverseVolumePage.setVisibility(View.GONE);
            }
        }

        /* Replaced by SAVE / SAVE_NEXT bindings.
        private void onDirectSaveChange(CompoundButton compoundButton, boolean checked) {
            // mLongPressSaveTurnPage.setVisibility(checked ? View.VISIBLE : View.GONE);
        }
        */

        public View getView() {
            return mView;
        }

        @Override
        public void onClick(DialogInterface dialog, int which) {
            if (mGalleryView == null) {
                return;
            }

            int readerKeyProfile = mReaderKeyProfile.getSelectedItemPosition();
            int screenRotation = mScreenRotation.getSelectedItemPosition();
            int layoutMode = GalleryView.sanitizeLayoutMode(mReadingDirection.getSelectedItemPosition());
            int scaleMode = GalleryView.sanitizeScaleMode(mScaleMode.getSelectedItemPosition());
            int startPosition = GalleryView.sanitizeStartPosition(mStartPosition.getSelectedItemPosition());
            // boolean directSave = mDirectSave.isChecked();
            // boolean longPressSaveTurnPage = mLongPressSaveTurnPage.isChecked();
            // boolean quickPageTurn = mQuickPageTurn.isChecked();
            boolean keepScreenOn = mKeepScreenOn.isChecked();
            boolean showClock = mShowClock.isChecked();
            boolean showProgress = mShowProgress.isChecked();
            boolean showBattery = mShowBattery.isChecked();
            boolean showPageInterval = mShowPageInterval.isChecked();
            boolean volumePage = mVolumePage.isChecked();
            boolean reverseVolumePage = mReverseVolumePage.isChecked();
            boolean readingFullscreen = mReadingFullscreen.isChecked();
            boolean customScreenLightness = mCustomScreenLightness.isChecked();
            boolean animatedWebpEnabled = mAnimatedWebpEnabled.isChecked();
            boolean animatedWebpShowTime = mAnimatedWebpShowTime.isChecked();
            boolean animatedWebpAllowSeek = mAnimatedWebpAllowSeek.isChecked();
            boolean animatedWebpAutoAdvance = mAnimatedWebpAutoAdvance.isChecked();
            boolean animatedWebpAutoTransferButton =
                    mAnimatedWebpAutoTransferButton.isChecked();
            float animatedWebpLongPressSpeed =
                    getAnimatedWebpLongPressSpeedInput();

            int screenLightness = mScreenLightness.getProgress();
            int transferTime = getTransferTimeInput();

            boolean oldReadingFullscreen = Settings.getReadingFullscreen();

            mPendingLandscapeSensorOrientation = false;
            Settings.putScreenRotation(screenRotation);
            Settings.putReadingDirection(layoutMode);
            Settings.putPageScaling(scaleMode);
            Settings.putStartPosition(startPosition);
            Settings.putStartTransferTime(transferTime);
            // Settings.putDirectSave(directSave);
            // Settings.putLongPressSaveTurnPage(longPressSaveTurnPage);
            // Settings.putQuickPageTurn(quickPageTurn);
            Settings.putKeepScreenOn(keepScreenOn);
            Settings.putShowClock(showClock);
            Settings.putShowProgress(showProgress);
            Settings.putShowBattery(showBattery);
            Settings.putShowPageInterval(showPageInterval);
            boolean preferExistingResults = mPreferExistingResults.isChecked();
            if (preferExistingResults != Settings.getBoolean(GalleryResultIndex.PREFER_EXISTING, false)) {
                Settings.putBoolean(GalleryResultIndex.PREFER_EXISTING, preferExistingResults);
                if (mExistingResults != null) mExistingResults.resume();
            }
            Settings.putVolumePage(volumePage);
            Settings.putReadingFullscreen(readingFullscreen);
            Settings.putCustomScreenLightness(customScreenLightness);
            Settings.putScreenLightness(screenLightness);
            Settings.putReverseVolumePage(reverseVolumePage);
            Settings.putExperimentalAnimatedWebpEnabled(animatedWebpEnabled);
            Settings.putAnimatedWebpShowTime(animatedWebpShowTime);
            Settings.putAnimatedWebpAllowSeek(animatedWebpAllowSeek);
            Settings.putAnimatedWebpAutoAdvance(animatedWebpAutoAdvance);
            Settings.putAnimatedWebpAutoTransferButton(animatedWebpAutoTransferButton);
            Settings.putAnimatedWebpLongPressSpeed(animatedWebpLongPressSpeed);
            if (!volumePage) {
                mReverseVolumePage.setVisibility(View.GONE);
            } else {
                mReverseVolumePage.setVisibility(View.VISIBLE);
            }

            if (readerKeyProfile != mReaderKeyProfiles.selected) {
                switchReaderKeyProfile(mReaderKeyProfiles, readerKeyProfile);
            }

            int orientation;
            switch (screenRotation) {
                default:
                case 0:
                    orientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
                    break;
                case 1:
                    orientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT;
                    break;
                case 2:
                    orientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
                    break;
                case 3:
                    orientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR;
                    break;
            }
            setRequestedOrientation(orientation);
            mGalleryView.setLayoutMode(layoutMode);
            mGalleryView.setScaleMode(scaleMode);
            mGalleryView.setStartPosition(startPosition);
            if (keepScreenOn) {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            } else {
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
            if (mClock != null) {
                mClock.setVisibility(showClock ? View.VISIBLE : View.GONE);
            }
            if (mProgress != null) {
                mProgress.setVisibility(showProgress ? View.VISIBLE : View.GONE);
            }
            if (mBattery != null) {
                mBattery.setVisibility(showBattery ? View.VISIBLE : View.GONE);
            }
            mGalleryView.setPagerInterval(showPageInterval ? getResources().getDimensionPixelOffset(R.dimen.gallery_pager_interval) : 0);
            mGalleryView.setScrollInterval(showPageInterval ? getResources().getDimensionPixelOffset(R.dimen.gallery_scroll_interval) : 0);
            setScreenLightness(customScreenLightness, screenLightness);

            // Update slider
            mLayoutMode = layoutMode;
            updateSlider();
            updateQuickSettingsButtons();
            if (!reloadCurrentAnimatedWebpForDecoderModeIfNeeded()) {
                updateAnimatedWebpUi();
            }

            if (oldReadingFullscreen != readingFullscreen) {
                recreate();
            }
        }
    }

    private void beginAnimatedWebpSeek() {
        ImageTexture texture = mAnimatedWebpTexture;
        if (texture == null || !Settings.getAnimatedWebpAllowSeek()) return;
        if (!mAnimatedWebpSeeking) {
            mAnimatedWebpSeeking = true;
            mAnimatedWebpSeekAwaitingFrame = false;
            texture.setPlaybackPlaying(false);
        }
    }

    private void requestAnimatedWebpSeekPreview(int position, boolean force) {
        ImageTexture texture = mAnimatedWebpTexture;
        if (texture == null || !Settings.getAnimatedWebpAllowSeek()) return;
        int duration = texture.getPlaybackDuration();
        int target = Math.max(0, Math.min(Math.max(0, duration - 1), position));
        mAnimatedWebpRequestedPosition = target;
        if (mAnimatedWebpSeek != null && mAnimatedWebpSeek.getProgress() != target) {
            mAnimatedWebpSeek.setProgress(target);
        }
        updateAnimatedWebpTime(target, duration);
        // All motion events update one live target. Decoding samples it at
        // frame boundaries, so there are no replay jobs or trailing timers.
        mAnimatedWebpSeekRequestId = force ? texture.seekTo(target) : texture.previewSeekTo(target);
    }

    private void finishAnimatedWebpSeek(int position) {
        ImageTexture texture = mAnimatedWebpTexture;
        if (texture == null || !mAnimatedWebpSeeking) return;
        requestAnimatedWebpSeekPreview(position, true);
        mAnimatedWebpSeeking = false;
        mAnimatedWebpSeekAwaitingFrame = mAnimatedWebpSeekRequestId > 0L;
        updateAllAnimatedPagePlayback();
        // A fast decoder may finish before awaitingFrame was set, including
        // while hidden controls were dropping ordinary frame callbacks.
        updateAnimatedWebpProgress(texture);
    }

    private void toggleAnimatedWebpPlayback() {
        if (mAnimatedWebpTexture == null) return;
        synchronized (this) {
            mAnimatedWebpGalleryPlaying = !mAnimatedWebpGalleryPlaying;
            updateAllAnimatedPagePlayback();
        }
        updateAnimatedWebpUi();
    }

    private void cycleAnimatedWebpSpeed() {
        ImageTexture texture = mAnimatedWebpTexture;
        if (texture == null) return;
        float speed = mAnimatedWebpGallerySpeed;
        if (speed < 0.75f) speed = 1.0f;
        else if (speed < 1.25f) speed = 1.5f;
        else if (speed < 1.75f) speed = 2.0f;
        else speed = 0.5f;
        synchronized (this) {
            mAnimatedWebpGallerySpeed = speed;
            updateAllAnimatedPagePlayback();
        }
        updateAnimatedWebpSpeedButton(speed);
    }

    private void updateAnimatedWebpSpeedButton(float speed) {
        if (mAnimatedWebpSpeed == null) return;
        String text = speed == (int) speed
                ? Integer.toString((int) speed) + "x"
                : String.format(Locale.US, "%.1fx", speed);
        mAnimatedWebpSpeed.setText(text);
    }

    private void updateAnimatedWebpSequentialButton() {
        if (mAnimatedWebpSequential == null) return;
        mAnimatedWebpSequential.setImageResource(Settings.getAnimatedWebpAutoAdvance()
                ? R.drawable.v_animated_webp_repeat_next_x24
                : R.drawable.v_animated_webp_repeat_one_x24);
        mAnimatedWebpSequential.setSelected(Settings.getAnimatedWebpAutoAdvance());
    }

    private static String formatAnimatedWebpTime(int positionMs, int durationMs) {
        StringBuilder builder = new StringBuilder(17);
        appendAnimatedWebpTimestamp(builder, positionMs);
        builder.append('/');
        appendAnimatedWebpTimestamp(builder, durationMs);
        return builder.toString();
    }

    private static void appendAnimatedWebpTimestamp(StringBuilder builder, int timeMs) {
        int clampedTime = Math.max(0, timeMs);
        int seconds = clampedTime / 1000;
        int centiseconds = clampedTime % 1000 / 10;
        if (seconds < 10) builder.append('0');
        builder.append(seconds).append(':');
        if (centiseconds < 10) builder.append('0');
        builder.append(centiseconds);
    }

    private void updateAnimatedWebpTime(int positionMs, int durationMs) {
        if (mAnimatedWebpTime != null) {
            String time = formatAnimatedWebpTime(positionMs, durationMs);
            if (!TextUtils.equals(mAnimatedWebpTime.getText(), time)) {
                mAnimatedWebpTime.setText(time);
            }
        }
    }

    private void updateAnimatedWebpProgress(ImageTexture texture) {
        if (texture != mAnimatedWebpTexture) return;
        if (mAnimatedWebpSeekAwaitingFrame &&
                (texture.hasCompletedSeek(mAnimatedWebpSeekRequestId)
                        || texture.hasPlaybackDecodeFailed())) {
            mAnimatedWebpSeekAwaitingFrame = false;
        }
        if (!mAnimatedWebpSeeking && !mAnimatedWebpSeekAwaitingFrame) {
            // Read position after the acknowledgement, so an old position
            // cannot be paired with a seek that completed between the reads.
            int duration = texture.getPlaybackDuration();
            int position = texture.getPlaybackPosition();
            if (mAnimatedWebpTime != null &&
                    mAnimatedWebpTime.getVisibility() == View.VISIBLE) {
                updateAnimatedWebpTime(position, duration);
            }
            if (mAnimatedWebpSeek != null) {
                int progress = Math.min(duration, position);
                if (mAnimatedWebpSeek.getProgress() != progress) {
                    mAnimatedWebpSeek.setProgress(progress);
                }
            }
        }
    }

    private void updatePageSliderTint(boolean animatedWebp) {
        if (mSeekBar == null || mPageSliderAnimatedTintApplied == animatedWebp) return;
        mPageSliderAnimatedTintApplied = animatedWebp;
        if (animatedWebp) {
            ColorStateList tint = ColorStateList.valueOf(0xffb8c9bb);
            ColorStateList backgroundTint = ColorStateList.valueOf(0x80b8c9bb);
            mSeekBar.setProgressTintList(tint);
            mSeekBar.setProgressBackgroundTintList(backgroundTint);
            mSeekBar.setSecondaryProgressTintList(tint);
            mSeekBar.setThumbTintList(tint);
        } else {
            if (mPageSliderDefaultProgressDrawableState != null) {
                mSeekBar.setProgressDrawable(mPageSliderDefaultProgressDrawableState
                        .newDrawable(getResources(), getTheme()).mutate());
            }
            if (mPageSliderDefaultThumbDrawableState != null) {
                mSeekBar.setThumb(mPageSliderDefaultThumbDrawableState
                        .newDrawable(getResources(), getTheme()).mutate());
            }
            mSeekBar.setProgressTintList(mPageSliderDefaultProgressTint);
            mSeekBar.setProgressBackgroundTintList(
                    mPageSliderDefaultProgressBackgroundTint);
            mSeekBar.setSecondaryProgressTintList(
                    mPageSliderDefaultSecondaryProgressTint);
            mSeekBar.setThumbTintList(mPageSliderDefaultThumbTint);
        }
        mSeekBar.invalidate();
    }

    private boolean reloadCurrentAnimatedWebpForDecoderModeIfNeeded() {
        if (mGalleryView == null || mGalleryProvider == null || mCurrentIndex < 0) {
            return false;
        }
        GalleryPageView page = mGalleryView.findPageByIndex(mCurrentIndex);
        ImageTexture texture = page != null ? page.getImageTexture() : null;
        if (texture == null || !texture.isControllableAnimationSource()) {
            mAnimatedWebpReloadSourceTexture = null;
            return false;
        }

        boolean forceSystemDecoder = mGalleryProvider.getAnimatedWebpDecodeMode(
                mCurrentIndex) == com.hippo.lib.image.Image.ANIMATED_WEBP_MODE_SYSTEM;
        boolean targetEnabled = Settings.getExperimentalAnimatedWebpEnabled() &&
                mLayoutMode != GalleryView.LAYOUT_TOP_TO_BOTTOM && !forceSystemDecoder;
        if (texture.wasAnimationControlRequested() == targetEnabled) {
            mAnimatedWebpReloadSourceTexture = null;
            return false;
        }
        if (mAnimatedWebpReloadSourceTexture == texture) {
            return false;
        }

        mAnimatedWebpReloadSourceTexture = texture;
        restoreAnimatedWebpLongPressPlayback();
        if (mAnimatedWebpTexture != null) {
            mAnimatedWebpTexture.setPlaybackListener(null);
            mAnimatedWebpTexture = null;
        }
        mAnimatedWebpSeeking = false;
        mAnimatedWebpSeekAwaitingFrame = false;
        clearAnimatedWebpTouchGesture();
        mGalleryView.setAnimatedPageControlAreasEnabled(false);
        if (mAnimatedWebpPanel != null) mAnimatedWebpPanel.setVisibility(View.GONE);

        // Animated pages are normally excluded from GalleryProvider's LRU cache.
        // Removing the entry is still useful if a decoder reported the image as
        // static. The provider then decodes the already downloaded/local source
        // again without recreating the complete gallery.
        mGalleryProvider.removeCache(mCurrentIndex);
        mGalleryProvider.notifyDataChanged(mCurrentIndex);
        return true;
    }

    private void updateAnimatedWebpUi() {
        if (reloadCurrentAnimatedWebpForDecoderModeIfNeeded()) return;

        ImageTexture candidate = null;
        if (mLayoutMode != GalleryView.LAYOUT_TOP_TO_BOTTOM && mGalleryView != null &&
                mCurrentIndex >= 0) {
            GalleryPageView page = mGalleryView.findPageByIndex(mCurrentIndex);
            ImageTexture texture = page != null ? page.getImageTexture() : null;
            if (texture != null && texture.isControllableAnimation()) candidate = texture;
        }

        if (!Settings.getExperimentalAnimatedWebpEnabled()) candidate = null;

        if (candidate != mAnimatedWebpTexture) {
            if (mAnimatedWebpTexture != null) mAnimatedWebpTexture.setPlaybackListener(null);
            transferAnimatedWebpLongPressPlayback(candidate);
            mAnimatedWebpTexture = candidate;
            mAnimatedWebpSeeking = false;
            mAnimatedWebpSeekAwaitingFrame = false;
            updateAllAnimatedPagePlayback();
            if (candidate != null) candidate.setPlaybackListener(this);
            if (candidate == null || candidate != mAnimatedWebpStallWarningTexture) {
                hideAnimatedWebpStallWarning();
            }
        }

        // Failure may occur before this listener is attached, or while the Activity is paused.
        if (candidate != null && candidate.hasPlaybackDecodeFailed()
                && candidate != mAnimatedWebpStallWarningTexture) {
            onPlaybackStalled(candidate);
        }

        boolean showTime = Settings.getAnimatedWebpShowTime();
        boolean allowSeek = Settings.getAnimatedWebpAllowSeek();
        boolean sliderVisible = mSeekBarPanel != null &&
                mSeekBarPanel.getVisibility() == View.VISIBLE;
        // The gallery play choice keeps animation controls available until playback resumes.
        // Seeking and visibility pauses do not change this choice.
        boolean keepControlsVisible = !mAnimatedWebpGalleryPlaying;
        boolean showControlButtons = sliderVisible || keepControlsVisible;
        int sliderOffset = sliderVisible && mSeekBarPanel != null
                ? mSeekBarPanel.getHeight() : 0;
        boolean visible = candidate != null;
        updatePageSliderTint(visible);
        if (mGalleryView != null) {
            // Both mappings and playback gestures belong to the current controllable page.
            mGalleryView.setAnimatedPageControlAreasEnabled(visible);
        }
        if (mAnimatedWebpPanel != null) {
            mAnimatedWebpPanel.setVisibility(visible && !mPageSeeking ? View.VISIBLE : View.GONE);
        }
        mAnimatedWebpProgressVisible = visible && !mPageSeeking
                && mAnimatedWebpPanel != null
                && (mAnimatedWebpSeek != null || (showTime && mAnimatedWebpTime != null));
        if (!visible) {
            if (mAutoTransferButton != null && sliderVisible) {
                mAutoTransferButton.setVisibility(View.VISIBLE);
            }
            return;
        }

        if (mAnimatedWebpTime != null) {
            mAnimatedWebpTime.setVisibility(showTime ? View.VISIBLE : View.INVISIBLE);
        }
        if (mAnimatedWebpSeek != null) {
            mAnimatedWebpSeek.setVisibility(View.VISIBLE);
            // The page slider occupies the higher-priority touch layer while visible.
            mAnimatedWebpSeek.setEnabled(allowSeek);
            mAnimatedWebpSeek.setTouchHandlingEnabled(!sliderVisible);
            int max = Math.max(1, candidate.getPlaybackDuration());
            if (mAnimatedWebpSeek.getMax() != max) {
                mAnimatedWebpSeek.setMax(max);
            }
        }
        if (mAnimatedWebpControls != null) {
            mAnimatedWebpControls.setVisibility(showTime || showControlButtons
                    ? View.VISIBLE : View.GONE);
            ViewGroup.LayoutParams raw = mAnimatedWebpControls.getLayoutParams();
            if (raw instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) raw;
                int baseMargin = Math.round(18 * getResources().getDisplayMetrics().density);
                if (params.bottomMargin != baseMargin + sliderOffset) {
                    params.bottomMargin = baseMargin + sliderOffset;
                    mAnimatedWebpControls.setLayoutParams(params);
                }
                if (mAnimatedWebpPanel != null) {
                    ViewGroup.LayoutParams panelParams = mAnimatedWebpPanel.getLayoutParams();
                    int height = Math.round(58 * getResources().getDisplayMetrics().density)
                            + sliderOffset;
                    if (panelParams.height != height) {
                        panelParams.height = height;
                        mAnimatedWebpPanel.setLayoutParams(panelParams);
                    }
                }
            }
        }
        if (mAnimatedWebpPlayPause != null) {
            mAnimatedWebpPlayPause.setVisibility(
                    showControlButtons ? View.VISIBLE : View.INVISIBLE);
            mAnimatedWebpPlayPause.setImageResource(mAnimatedWebpGalleryPlaying
                    ? R.drawable.v_pause_x24 : R.drawable.v_play_x24);
        }
        if (mAnimatedWebpSpeed != null) {
            mAnimatedWebpSpeed.setVisibility(
                    showControlButtons ? View.VISIBLE : View.INVISIBLE);
        }
        if (mAnimatedWebpSequential != null) {
            mAnimatedWebpSequential.setVisibility(
                    showControlButtons ? View.VISIBLE : View.INVISIBLE);
        }
        if (mAutoTransferButton != null && sliderVisible) {
            mAutoTransferButton.setVisibility(Settings.getAnimatedWebpAutoTransferButton()
                    ? View.VISIBLE : View.INVISIBLE);
        }
        updateAnimatedWebpSpeedButton(mAnimatedWebpGallerySpeed);
        updateAnimatedWebpSequentialButton();
        updateAnimatedWebpProgress(candidate);
    }

    @Override
    public void onPlaybackChanged(ImageTexture texture, boolean frameChanged) {
        synchronized (mAnimatedWebpUiUpdateLock) {
            if (!mAnimatedWebpLifecycleResumed || texture != mAnimatedWebpTexture) return;
            if (frameChanged && !mAnimatedWebpProgressVisible
                    && !mAnimatedWebpSeekAwaitingFrame) return;
            boolean pending = mAnimatedWebpUiUpdateTexture != null;
            if (pending && (mAnimatedWebpUiUpdateTexture != texture
                    || mAnimatedWebpUiUpdateGeneration != mAnimatedWebpLifecycleGeneration)) {
                mAnimatedWebpHandler.removeCallbacks(mAnimatedWebpUiUpdater);
                mAnimatedWebpUiStateChanged = false;
                pending = false;
            }
            mAnimatedWebpUiUpdateTexture = texture;
            mAnimatedWebpUiUpdateGeneration = mAnimatedWebpLifecycleGeneration;
            mAnimatedWebpUiStateChanged |= !frameChanged;
            if (!pending || !frameChanged) {
                mAnimatedWebpHandler.removeCallbacks(mAnimatedWebpUiUpdater);
                long delay = frameChanged && !mAnimatedWebpSeekAwaitingFrame
                        ? Math.max(0L, 50L - (SystemClock.uptimeMillis() - mAnimatedWebpLastUiUpdateAt))
                        : 0L;
                mAnimatedWebpHandler.postDelayed(mAnimatedWebpUiUpdater, delay);
            }
        }
    }

    private void dispatchAnimatedWebpUiUpdate() {
        ImageTexture texture;
        boolean stateChanged;
        int generation;
        synchronized (mAnimatedWebpUiUpdateLock) {
            texture = mAnimatedWebpUiUpdateTexture;
            stateChanged = mAnimatedWebpUiStateChanged;
            generation = mAnimatedWebpUiUpdateGeneration;
            mAnimatedWebpUiUpdateTexture = null;
            mAnimatedWebpUiStateChanged = false;
            mAnimatedWebpLastUiUpdateAt = SystemClock.uptimeMillis();
        }
        if (!mAnimatedWebpLifecycleResumed || generation != mAnimatedWebpLifecycleGeneration
                || texture == null || texture != mAnimatedWebpTexture) return;
        if (stateChanged) updateAnimatedWebpUi();
        else if (mAnimatedWebpProgressVisible || mAnimatedWebpSeekAwaitingFrame) {
            updateAnimatedWebpProgress(texture);
        }
    }

    private void clearAnimatedWebpCallbacks() {
        synchronized (mAnimatedWebpUiUpdateLock) {
            mAnimatedWebpHandler.removeCallbacksAndMessages(null);
            mAnimatedWebpUiUpdateTexture = null;
            mAnimatedWebpUiStateChanged = false;
            mAnimatedWebpProgressVisible = false;
        }
    }

    @Override
    public void onPlaybackCycleCompleted(ImageTexture texture, long playbackGeneration) {
        boolean lifecycleResumed = mAnimatedWebpLifecycleResumed;
        int lifecycleGeneration = mAnimatedWebpLifecycleGeneration;
        boolean seeking = mAnimatedWebpSeeking;
        boolean playing = texture.isPlaybackPlaying();
        // The decoder callback can outlive a swipe before the main thread handles it.
        boolean swipeInProgress = mGalleryView != null && mGalleryView.isPageSwipeInProgress();
        mAnimatedWebpHandler.post(() -> {
            if (!lifecycleResumed || !mAnimatedWebpLifecycleResumed ||
                    lifecycleGeneration != mAnimatedWebpLifecycleGeneration ||
                    texture != mAnimatedWebpTexture || seeking || mAnimatedWebpSeeking ||
                    !playing || !texture.isPlaybackPlaying() ||
                    playbackGeneration != texture.getPlaybackGeneration()) return;
            if (Settings.getAnimatedWebpAutoAdvance() && mGalleryView != null &&
                    !mPageSeeking &&
                    !swipeInProgress && !mGalleryView.isPageSwipeInProgress() &&
                    mCurrentIndex >= 0 && mCurrentIndex + 1 < mSize) {
                mGalleryView.setCurrentPage(mCurrentIndex + 1);
            }
        });
    }

    @Override
    public void onDoubleTapSliderArea() {
        mAnimatedWebpHandler.post(this::toggleAnimatedWebpPlayback);
    }

    @Override
    public void onPlaybackStalled(ImageTexture texture) {
        boolean lifecycleResumed = mAnimatedWebpLifecycleResumed;
        int lifecycleGeneration = mAnimatedWebpLifecycleGeneration;
        mAnimatedWebpHandler.post(() -> {
            if (!lifecycleResumed || !mAnimatedWebpLifecycleResumed ||
                    lifecycleGeneration != mAnimatedWebpLifecycleGeneration ||
                    texture != mAnimatedWebpTexture || mCurrentIndex < 0 ||
                    mLayoutMode == GalleryView.LAYOUT_TOP_TO_BOTTOM) return;
            mAnimatedWebpStallWarningTexture = texture;
            if (mAnimatedWebpStallWarning != null) {
                mAnimatedWebpStallWarning.setVisibility(View.VISIBLE);
            }
        });
    }

    private void hideAnimatedWebpStallWarning() {
        mAnimatedWebpStallWarningTexture = null;
        if (mAnimatedWebpStallWarning != null) {
            mAnimatedWebpStallWarning.setVisibility(View.GONE);
        }
    }

    private void degradeCurrentAnimatedWebpDecoder() {
        ImageTexture texture = mAnimatedWebpStallWarningTexture;
        if (texture == null || texture != mAnimatedWebpTexture ||
                mGalleryProvider == null || mCurrentIndex < 0) return;
        int nextMode = !texture.isAnimatedWebpSource() ||
                texture.getAnimatedWebpSampleSize() >= 2
                ? com.hippo.lib.image.Image.ANIMATED_WEBP_MODE_SYSTEM
                : com.hippo.lib.image.Image.ANIMATED_WEBP_MODE_SAMPLE_2;
        mGalleryProvider.setAnimatedWebpDecodeMode(mCurrentIndex, nextMode);
        hideAnimatedWebpStallWarning();
        mAnimatedWebpReloadSourceTexture = texture;
        restoreAnimatedWebpLongPressPlayback();
        texture.setPlaybackListener(null);
        texture.stop();
        mAnimatedWebpTexture = null;
        mAnimatedWebpSeeking = false;
        mAnimatedWebpSeekAwaitingFrame = false;
        clearAnimatedWebpTouchGesture();
        if (mGalleryView != null) mGalleryView.setAnimatedPageControlAreasEnabled(false);
        if (mAnimatedWebpPanel != null) mAnimatedWebpPanel.setVisibility(View.GONE);
        mGalleryProvider.removeCache(mCurrentIndex);
        mGalleryProvider.notifyDataChanged(mCurrentIndex);
    }

    @Override
    public synchronized boolean onLongPressSliderArea(@NonNull ImageTexture texture) {
        float speed = Settings.getAnimatedWebpLongPressSpeed();
        if (!Settings.getExperimentalAnimatedWebpEnabled()
                || mLayoutMode == GalleryView.LAYOUT_TOP_TO_BOTTOM
                || texture != mAnimatedWebpTexture
                || Math.abs(speed - 1.0f) < 0.0001f
                || !mAnimatedWebpLongPressTouchDown
                || !mAnimatedWebpLifecycleResumed
                || mAnimatedWebpLongPressActive) {
            return false;
        }
        if (mAnimatedWebpLongPressSpeedSelection == null) {
            mAnimatedWebpLongPressSpeedSelection = new AnimatedWebpLongPressSpeed(
                    speed, getResources().getDisplayMetrics().density);
        }
        mAnimatedWebpLongPressSpeedSelection.begin(
                mAnimatedWebpLongPressTouchX, mAnimatedWebpLongPressTouchY,
                SystemClock.uptimeMillis());
        mAnimatedWebpLongPressActive = true;
        mAnimatedWebpLongPressCaptured = true;
        applyAnimatedWebpLongPressPlayback(texture,
                mAnimatedWebpLongPressSpeedSelection.getSpeed());
        postAnimatedWebpLongPressNoticeUpdate();
        return true;
    }

    @Override
    public synchronized void onAnimatedPageVisibility(ImageTexture texture,
                                                       float visibleFraction) {
        float fraction = Math.max(0f, Math.min(1f, visibleFraction));
        AnimatedPagePlayback page = mAnimatedPagePlayback.get(texture);
        if (page != null && page.visibility.getVisibleFraction() == fraction) return;
        if (page == null) mAnimatedPagePlayback.put(texture, page = new AnimatedPagePlayback());
        page.visibility.update(fraction);
        updateAnimatedPagePlayback(texture, page);
    }

    private synchronized void updateAllAnimatedPagePlayback() {
        for (Map.Entry<ImageTexture, AnimatedPagePlayback> entry
                : mAnimatedPagePlayback.entrySet()) {
            updateAnimatedPagePlayback(entry.getKey(), entry.getValue());
        }
    }

    private void updateAnimatedPagePlayback(ImageTexture texture, AnimatedPagePlayback page) {
        if (texture == mAnimatedWebpLongPressTexture && mAnimatedWebpLongPressActive) {
            return; // The held finger temporarily overrides the gallery choice.
        }
        if (texture.getPlaybackSpeed() != mAnimatedWebpGallerySpeed) {
            texture.setPlaybackSpeed(mAnimatedWebpGallerySpeed);
        }
        if (texture == mAnimatedWebpTexture && mAnimatedWebpSeeking) {
            return; // Seeking pauses this page without changing the user's choice.
        }
        boolean playing = mAnimatedWebpLifecycleResumed && mAnimatedWebpGalleryPlaying
                && page.visibility.isPlaying();
        if (texture.isPlaybackPlaying() != playing) {
            texture.setPlaybackPlaying(playing);
        }
    }

    private synchronized void cancelAnimatedWebpLongPressTouch() {
        mAnimatedWebpLongPressTouchDown = false;
        restoreAnimatedWebpLongPressPlayback();
    }

    private void postAnimatedWebpLongPressNoticeUpdate() {
        mAnimatedWebpHandler.removeCallbacks(mAnimatedWebpLongPressNoticeUpdater);
        if (Looper.myLooper() == Looper.getMainLooper()) {
            updateAnimatedWebpLongPressNotice();
        } else {
            mAnimatedWebpHandler.post(mAnimatedWebpLongPressNoticeUpdater);
        }
    }

    private synchronized void updateAnimatedWebpLongPressNotice() {
        mAnimatedWebpHandler.removeCallbacks(mAnimatedWebpLongPressNoticeUpdater);
        if (mAnimatedWebpLongPressNotice == null) return;
        if (!mAnimatedWebpLongPressActive || mAnimatedWebpLongPressSpeedSelection == null) {
            mAnimatedWebpLongPressNotice.setVisibility(View.GONE);
            return;
        }
        boolean adjustable = mAnimatedWebpLongPressSpeedSelection.isAdjustable(
                SystemClock.uptimeMillis());
        String speed = String.format(Locale.US, "%.1f",
                mAnimatedWebpLongPressSpeedSelection.getSpeed());
        mAnimatedWebpLongPressNotice.setText(getString(adjustable
                ? R.string.animated_webp_long_press_speed_hint
                : R.string.animated_webp_long_press_speed_value, speed));
        mAnimatedWebpLongPressNotice.setVisibility(View.VISIBLE);
        if (adjustable) {
            mAnimatedWebpHandler.postAtTime(mAnimatedWebpLongPressNoticeUpdater,
                    mAnimatedWebpLongPressSpeedSelection.getDeadline());
        }
    }

    @Override
    public void onLongPressSliderAreaReleased() {
        restoreAnimatedWebpLongPressPlayback();
    }

    private synchronized void restoreAnimatedWebpLongPressPlayback() {
        mAnimatedWebpLongPressActive = false;
        restoreAnimatedWebpLongPressTexture();
        postAnimatedWebpLongPressNoticeUpdate();
    }

    private synchronized void transferAnimatedWebpLongPressPlayback(
            @Nullable ImageTexture nextTexture) {
        if (!mAnimatedWebpLongPressActive || nextTexture == mAnimatedWebpLongPressTexture) {
            return;
        }

        restoreAnimatedWebpLongPressTexture();
        if (nextTexture == null) {
            // The next page may still be decoding. Keep the physical long-press session alive;
            // updateAnimatedWebpUi() will apply it as soon as that texture becomes available.
            return;
        }
        if (!Settings.getAnimatedWebpAutoAdvance()
                || !Settings.getExperimentalAnimatedWebpEnabled()
                || mLayoutMode == GalleryView.LAYOUT_TOP_TO_BOTTOM) {
            restoreAnimatedWebpLongPressPlayback();
            return;
        }

        applyAnimatedWebpLongPressPlayback(nextTexture,
                mAnimatedWebpLongPressSpeedSelection.getSpeed());
    }

    private void applyAnimatedWebpLongPressPlayback(@NonNull ImageTexture texture,
                                                    float speed) {
        mAnimatedWebpLongPressTexture = texture;
        texture.setStallDetectionSuppressed(true);
        texture.setPlaybackSpeed(speed);
        texture.setPlaybackPlaying(true);
    }

    private void restoreAnimatedWebpLongPressTexture() {
        ImageTexture texture = mAnimatedWebpLongPressTexture;
        if (texture == null) return;
        mAnimatedWebpLongPressTexture = null;
        texture.setStallDetectionSuppressed(false);
        AnimatedPagePlayback page = mAnimatedPagePlayback.get(texture);
        if (page != null) updateAnimatedPagePlayback(texture, page);
    }

    private class NotifyTask implements Runnable {

        public static final int KEY_LAYOUT_MODE = 0;
        public static final int KEY_SIZE = 1;
        public static final int KEY_CURRENT_INDEX = 2;
        public static final int KEY_TAP_SLIDER_AREA = 3;
        public static final int KEY_TAP_MENU_AREA = 4;
        public static final int KEY_TAP_ERROR_TEXT = 5;
        public static final int KEY_LONG_PRESS_PAGE = 6;
        public static final int KEY_SIZE_RETAINED = 7;

        private int mKey;
        private int mValue;

        public void setData(int key, int value) {
            mKey = key;
            mValue = value;
        }

        private void onTapMenuArea() {
            AlertDialog.Builder builder = new AlertDialog.Builder(GalleryActivity.this);
            GalleryMenuHelper helper = new GalleryMenuHelper(builder.getContext());
            if (mGalleryProvider instanceof SingleImageGalleryProvider) {
                builder.setNeutralButton(R.string.open_image_folder, (dialog, which) -> {
                    Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                                    | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                    picker.putExtra(DocumentsContract.EXTRA_INITIAL_URI, mUri);
                    try { startActivityForResult(picker, IMAGE_FOLDER_REQUEST_CODE); }
                    catch (android.content.ActivityNotFoundException failure) {
                        Toast.makeText(GalleryActivity.this, R.string.error_cant_find_activity, Toast.LENGTH_SHORT).show();
                    }
                });
            }
            builder.setTitle(R.string.gallery_menu_title).setView(helper.getView()).setPositiveButton(android.R.string.ok, helper).show();
        }

        private void onTapSliderArea() {
            if (mSeekBarPanel == null || mSize <= 0 || mCurrentIndex < 0
                    || mAutoTransferButton == null || mQuickSettingsPanel == null) {
                return;
            }

            SimpleHandler.getInstance().removeCallbacks(mHideSliderRunnable);

            if (mSeekBarPanel.getVisibility() == View.VISIBLE) {
                hideSlider(mSeekBarPanel, mSeekBarPanelAnimator);
                hideSlider(mQuickSettingsPanel, mQuickSettingsAnimator);
            } else {
                updateQuickSettingsButtons();
                showSlider(mSeekBarPanel, mSeekBarPanelAnimator);
                showSlider(mQuickSettingsPanel, mQuickSettingsAnimator);
                updateAnimatedWebpUi();
                SimpleHandler.getInstance().postDelayed(mHideSliderRunnable, HIDE_SLIDER_DELAY);
            }
        }

        private void onTapErrorText(int index) {
            if (mGalleryProvider != null) {
                mGalleryProvider.forceRequest(index);
            }
        }

        private void onLongPressPage(final int index) {
            showPageDialog(index);
        }

        @Override
        public void run() {
            if (mGlFallbackShown) {
                mNotifyTaskPool.push(this);
                return;
            }
            switch (mKey) {
                case KEY_LAYOUT_MODE:
                    GalleryActivity.this.mLayoutMode = mValue;
                    updateSlider();
                    if (!reloadCurrentAnimatedWebpForDecoderModeIfNeeded()) {
                        updateAnimatedWebpUi();
                    }
                    break;
                case KEY_SIZE:
                case KEY_SIZE_RETAINED:
                    GalleryActivity.this.mSize = mValue;
                    if (mGalleryProvider instanceof RangeGalleryProvider range
                            && !GalleryDownloadRangeStore.isRange(mGalleryInfo.gid)
                            && EhApplication.getDownloadManager(GalleryActivity.this).containDownloadInfo(mGalleryInfo.gid)
                            && mPendingReaderModeSwitch == null) {
                        restartReaderForMode(rangeReaderIntent(false, range.getAnchorSourcePage()));
                        break;
                    }
                    if (mGalleryProvider instanceof RangeGalleryProvider && mValue > 0) {
                        if (mExistingResults != null) mExistingResults.getResultIndex().reload();
                        if (mKey == KEY_SIZE) {
                            mCurrentIndex = Math.min(mValue - 1, mGalleryProvider.getStartPage());
                            if (mGalleryView != null) mGalleryView.setCurrentPage(mCurrentIndex);
                        }
                    }
                    if (mPendingUpdateStart && mValue > 0 && mGalleryProvider != null) {
                        mPendingUpdateStart = false;
                        mCurrentIndex = Math.min(mValue - 1, mGalleryProvider.getStartPage());
                        if (mGalleryView != null) mGalleryView.setCurrentPage(mCurrentIndex);
                    }
                    updateImportedGalleryPageCount(mValue);
                    if (isImportedGallery() && mValue > 0 && mCurrentIndex >= mValue) {
                        mCurrentIndex = mValue - 1;
                        if (mGalleryView != null) {
                            mGalleryView.setCurrentPage(mCurrentIndex);
                        }
                    }
                    if (mPendingExternalImageStart && mValue >= 0) {
                        mPendingExternalImageStart = false;
                        int startPage = mGalleryProvider != null
                                ? mGalleryProvider.getStartPage() : 0;
                        if (mGalleryView != null && startPage >= 0 && startPage < mValue) {
                            mGalleryView.setCurrentPage(startPage);
                            if (mExternalImage) showLocalGalleryHistoryPrompt(startPage);
                            updateLocalGalleryHistoryPage(startPage);
                        }
                    }
                    updateSlider();
                    updateProgress();
                    if (mOriginalController != null) mOriginalController.onPageChanged(mCurrentIndex);
                    break;
                case KEY_CURRENT_INDEX:
                    GalleryActivity.this.mCurrentIndex = mValue;
                    if (mTranslationController != null) mTranslationController.onPageChanged(mValue);
                    if (mSuperResolutionController != null) mSuperResolutionController.onPageChanged(mValue);
                    if (mExistingResults != null) mExistingResults.onPageChanged(mValue);
                    if (mOriginalController != null) mOriginalController.onPageChanged(mValue);
                    updateLocalGalleryHistoryPage(mValue);
                    updateSlider();
                    updateProgress();
                    if (!reloadCurrentAnimatedWebpForDecoderModeIfNeeded()) {
                        updateAnimatedWebpUi();
                    }
                    break;
                case KEY_TAP_MENU_AREA:
                    onTapMenuArea();
                    break;
                case KEY_TAP_SLIDER_AREA:
                    onTapSliderArea();
                    break;
                case KEY_TAP_ERROR_TEXT:
                    onTapErrorText(mValue);
                    break;
                case KEY_LONG_PRESS_PAGE:
                    onLongPressPage(mValue);
                    break;
            }
            mNotifyTaskPool.push(this);
        }
    }

    private class GalleryAdapter extends SimpleAdapter {

        public GalleryAdapter(@NonNull GLRootView glRootView, @NonNull GalleryProvider provider) {
            super(glRootView, provider);
        }

        @Override
        public void onDataChanged() {
            super.onDataChanged();

            notifySizeChanged(NotifyTask.KEY_SIZE);
        }

        @Override
        public void onDataChanged(int[] newPositions) {
            super.onDataChanged(newPositions);
            notifySizeChanged(NotifyTask.KEY_SIZE_RETAINED);
        }

        private void notifySizeChanged(int key) {
            if (mGalleryProvider != null) {
                int size = mGalleryProvider.size();
                NotifyTask task = mNotifyTaskPool.pop();
                if (task == null) {
                    task = new NotifyTask();
                }
                task.setData(key, size);
                SimpleHandler.getInstance().post(task);
            }
        }
    }

}
