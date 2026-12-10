package com.hippo.ehviewer.ui.scene.gallery.detail;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.os.Looper;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.RatingBar;

import androidx.appcompat.widget.PopupMenu;
import androidx.appcompat.app.AlertDialog;

import com.hippo.beerbelly.SimpleDiskCache;
import com.hippo.conaco.Conaco;
import com.hippo.conaco.DataContainer;
import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.EhDB;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.client.EhClient;
import com.hippo.ehviewer.client.EhRequest;
import com.hippo.ehviewer.client.data.GalleryComment;
import com.hippo.ehviewer.client.data.GalleryCommentList;
import com.hippo.ehviewer.client.data.GalleryDetail;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.client.data.GalleryTagGroup;
import com.hippo.ehviewer.client.data.NormalPreviewSet;
import com.hippo.ehviewer.client.data.ListUrlBuilder;
import com.hippo.ehviewer.client.exception.EhException;
import com.hippo.ehviewer.dao.DaoMaster;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.download.DownloadManager;
import com.hippo.ehviewer.download.DownloadService;
import com.hippo.ehviewer.download.GalleryUpdateManager;
import com.hippo.ehviewer.download.GalleryUpdateRecord;
import com.hippo.ehviewer.download.GalleryUpdateRecordStore;
import com.hippo.ehviewer.ui.MainActivity;
import com.hippo.ehviewer.ui.DownloadRemovalDialog;
import com.hippo.ehviewer.ui.GalleryActivity;
import com.hippo.ehviewer.ui.scene.GalleryInfoScene;
import com.hippo.ehviewer.ui.scene.gallery.list.GalleryListScene;
import com.hippo.ehviewer.spider.SpiderInfo;
import com.hippo.ehviewer.spider.SpiderQueen;
import com.hippo.scene.Announcer;
import com.hippo.streampipe.OutputStreamPipe;
import com.hippo.lib.image.Image;
import com.hippo.unifile.UniFile;
import com.hippo.view.ViewTransition;
import com.hippo.widget.LoadImageView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import org.greenrobot.greendao.database.StandardDatabase;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application = OfflineGalleryDetailSceneTest.TestApplication.class, sdk = 28, shadows = {
        OfflineGalleryDetailSceneTest.AppShadow.class,
        OfflineGalleryDetailSceneTest.ClientShadow.class,
        OfflineGalleryDetailSceneTest.ImageShadow.class})
public class OfflineGalleryDetailSceneTest {
    @Rule public TemporaryFolder temporaryFolder = new TemporaryFolder();
    private static DownloadManager manager;
    private static EhClient client;
    private static QueuedExecutor executor;
    private static final List<EhRequest> requests = new ArrayList<>();
    private static final List<Boolean> imageNetworkLoads = new ArrayList<>();
    private SQLiteDatabase database;
    private GalleryUpdateRecordStore recordStore;
    private TestScene scene;
    private View sceneView;
    private View content;
    private Context context;

    @Before public void setUp() throws Exception {
        context = new ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.AppTheme);
        ReflectionHelpers.setStaticField(Settings.class, "sSettingsPre", context.getSharedPreferences("offline-test", Context.MODE_PRIVATE));
        ReflectionHelpers.setStaticField(Settings.class, "sArchiverPre", context.getSharedPreferences("offline-archiver-test", Context.MODE_PRIVATE));
        context.getSharedPreferences("offline-test", Context.MODE_PRIVATE).edit().clear().commit();
        context.deleteDatabase("gallery_update_records.db");
        recordStore = GalleryUpdateRecordStore.get(context);
        database = SQLiteDatabase.create(null);
        DaoMaster.createAllTables(new StandardDatabase(database), false);
        ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", new DaoMaster(database).newSession());
        manager = new DownloadManager(context);
        client = Shadow.newInstanceOf(EhClient.class);
        executor = new QueuedExecutor();
        ReflectionHelpers.setField(RuntimeEnvironment.getApplication(), "mSpiderInfoCache",
                new SimpleDiskCache(temporaryFolder.newFolder("progress"), 1024 * 1024));
        ((android.util.LruCache<?, ?>) ReflectionHelpers.getStaticField(SpiderQueen.class, "sStartPages")).evictAll();
        requests.clear();
        imageNetworkLoads.clear();
        scene = new TestScene(context);
        ReflectionHelpers.setField(scene, "mDownloadState", DownloadInfo.STATE_INVALID);
        sceneView = LayoutInflater.from(context).inflate(R.layout.scene_gallery_detail, null);
        content = sceneView.findViewById(R.id.below_header);
        String[] fields = {"mThumb", "mTitle", "mUploader", "mCategory", "mDownload", "mRead", "mHaveNewVersion",
                "mArchiverDownloadProgress", "mUpdateActionGroup", "mUpdateGallery", "mGalleryHistory", "mUpdateActionDivider",
                "mLanguage", "mPages", "mSize", "mPosted", "mFavoredTimes", "mHeartGroup", "mRatingGroup", "mShare", "mTorrent",
                "mArchiver", "mHaH", "mSearchCover", "mRating", "mRatingText", "mComments", "mCommentsText",
                "mOfflineNotice", "mTags", "mNoTags", "mGridLayout", "mPreviewText", "mHeart", "mHeartOutline"};
        int[] ids = {R.id.thumb, R.id.title, R.id.uploader, R.id.category, R.id.download, R.id.read, R.id.new_version,
                R.id.archiver_download_progress, R.id.update_action_card, R.id.update_gallery, R.id.gallery_history, R.id.update_action_divider,
                R.id.language, R.id.pages, R.id.size, R.id.posted, R.id.favoredTimes, R.id.heart_group, R.id.rating_group, R.id.share, R.id.torrent,
                R.id.archiver, R.id.h_h, R.id.search_cover, R.id.rating, R.id.rating_text, R.id.comments, R.id.comments_text,
                R.id.offline_notice, R.id.tags, R.id.no_tags, R.id.grid_layout, R.id.preview_text, R.id.heart, R.id.heart_outline};
        for (int i = 0; i < fields.length; i++) ReflectionHelpers.setField(scene, fields[i], content.findViewById(ids[i]));
        TextView tip = new TextView(context);
        ReflectionHelpers.setField(scene, "mTip", tip);
        ReflectionHelpers.setField(scene, "mViewTransition", new ViewTransition(
                sceneView.findViewById(R.id.preview_pull_layout), sceneView.findViewById(R.id.progress_view), tip));
        ReflectionHelpers.setField(scene, "mViewTransition2", new ViewTransition(
                content.findViewById(R.id.detail_body), sceneView.findViewById(R.id.progress)));
        ReflectionHelpers.setField(scene, "mProgress", sceneView.findViewById(R.id.progress));
        ReflectionHelpers.setField(scene, "mProgressView", sceneView.findViewById(R.id.progress_view));
        ReflectionHelpers.setField(scene, "mInfo", content.findViewById(R.id.info));
        ReflectionHelpers.setField(scene, "mArtist", content.findViewById(R.id.artist));
        ReflectionHelpers.setField(scene, "mSimilar", content.findViewById(R.id.similar));
        ReflectionHelpers.setField(scene, "mGalleryInfo", source());
    }

    @After public void tearDown() {
        ReflectionHelpers.callInstanceMethod(scene, "cancelLoadingIndicator");
        ReflectionHelpers.callInstanceMethod(scene, "cancelPreviewLoads");
        recordStore.close();
        ReflectionHelpers.setStaticField(GalleryUpdateRecordStore.class, "instance", null);
        database.close();
        ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", null);
    }

    private GalleryInfo source() {
        GalleryInfo info = new GalleryInfo();
        info.gid = 123;
        info.token = "token";
        info.title = "Saved title";
        info.titleJpn = "保存的标题";
        info.thumb = "https://example.invalid/cover.jpg";
        info.pages = 10;
        return info;
    }

    private void fail(String message) {
        scene.onGetGalleryDetailFailure(new EhException(message));
        executor.runAll();
        ShadowLooper.idleMainLooper();
    }

    private GalleryDetail online() {
        GalleryDetail detail = new GalleryDetail();
        detail.gid = 123;
        detail.token = "token";
        detail.title = "Online title";
        detail.thumb = "https://example.invalid/cover.jpg";
        detail.firstGid = 123L;
        detail.pages = 12;
        detail.tags = new GalleryTagGroup[0];
        detail.comments = new GalleryCommentList(new GalleryComment[0], false);
        detail.previewSet = new NormalPreviewSet();
        return detail;
    }

    private void bindPendingHeader() {
        ReflectionHelpers.setField(scene, "mAction", GalleryDetailScene.ACTION_GALLERY_INFO);
        ReflectionHelpers.callInstanceMethod(scene, "bindViewFirst");
        ReflectionHelpers.callInstanceMethod(scene, "adjustViewVisibility",
                ReflectionHelpers.ClassParameter.from(int.class, 2),
                ReflectionHelpers.ClassParameter.from(boolean.class, false));
    }

    private void setState(int state) {
        ReflectionHelpers.callInstanceMethod(scene, "adjustViewVisibility",
                ReflectionHelpers.ClassParameter.from(int.class, state),
                ReflectionHelpers.ClassParameter.from(boolean.class, false));
    }

    private void advanceMillis(long millis) {
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis));
    }

    @Test public void bothInitialLoadingIndicatorsWaitExactly175Millis() {
        for (int state : new int[]{1, 2}) {
            setState(0);
            setState(state);
            View indicator = sceneView.findViewById(state == 1 ? R.id.progress_view : R.id.progress)
                    .findViewById(R.id.detail_loading_indicator);
            assertEquals(View.INVISIBLE, indicator.getVisibility());
            advanceMillis(174);
            assertEquals(View.INVISIBLE, indicator.getVisibility());
            advanceMillis(1);
            assertEquals(View.VISIBLE, indicator.getVisibility());
        }
    }

    @Test public void fastCompletionAndFailureNeverShowTheirCancelledIndicator() {
        for (int loadingState : new int[]{1, 2}) {
            for (int finalState : new int[]{0, 3}) {
                setState(loadingState);
                advanceMillis(100);
                setState(finalState);
                advanceMillis(200);
                for (int id : new int[]{R.id.progress, R.id.progress_view}) {
                    View loading = sceneView.findViewById(id);
                    assertEquals(View.GONE, loading.getVisibility());
                    assertEquals(View.INVISIBLE, loading.findViewById(R.id.detail_loading_indicator).getVisibility());
                }
            }
        }
    }

    @Test public void replacingLoadingStateStartsANew175MillisDelay() {
        setState(1);
        advanceMillis(100);
        setState(2);
        advanceMillis(75);
        View indicator = sceneView.findViewById(R.id.progress).findViewById(R.id.detail_loading_indicator);
        assertEquals(View.INVISIBLE, indicator.getVisibility());
        advanceMillis(100);
        assertEquals(View.VISIBLE, indicator.getVisibility());
        assertEquals(View.INVISIBLE, sceneView.findViewById(R.id.progress_view)
                .findViewById(R.id.detail_loading_indicator).getVisibility());
    }

    @Test public void destroyedViewCannotShowItsPendingIndicatorOrLoadPreviews() {
        bindPendingHeader();
        RecordingPreviews previews = bindRecordingPreviews(24);
        View indicator = sceneView.findViewById(R.id.progress).findViewById(R.id.detail_loading_indicator);
        scene.onDestroyView();
        advanceMillis(1000);
        assertEquals(View.INVISIBLE, indicator.getVisibility());
        assertTrue(previews.loaded.isEmpty());
    }

    private RecordingPreviews bindRecordingPreviews(int count) {
        RecordingPreviews previews = new RecordingPreviews();
        for (int i = 0; i < count; i++) {
            previews.addItem(i, "https://example.invalid/preview-" + i, 0, 0, 100, 150,
                    "https://example.invalid/page-" + i);
        }
        GalleryDetail detail = online();
        detail.previewPages = 1;
        detail.previewSet = previews;
        ReflectionHelpers.callInstanceMethod(scene, "bindPreviews",
                ReflectionHelpers.ClassParameter.from(GalleryDetail.class, detail));
        return previews;
    }

    @Test public void rebindingPreviewsCancelsOldImmediateAndDelayedLoads() {
        RecordingPreviews old = bindRecordingPreviews(24);
        View oldImage = ((ViewGroup) content.findViewById(R.id.grid_layout)).getChildAt(23).findViewById(R.id.image);
        RecordingPreviews current = bindRecordingPreviews(24);
        assertNotNull(oldImage.getParent()); // A removed item's image still has its own container.
        advanceMillis(1000);
        assertTrue(old.loaded.isEmpty());
        assertEquals(24, current.loaded.size());
    }

    @Test public void removingPreviewContainerPreventsItsPendingLoad() {
        RecordingPreviews previews = bindRecordingPreviews(24);
        ViewGroup grid = content.findViewById(R.id.grid_layout);
        grid.removeViewAt(23);
        advanceMillis(1000);
        assertEquals(23, previews.loaded.size());
        assertFalse(previews.loaded.contains(23));
    }

    private static class RecordingPreviews extends NormalPreviewSet {
        final List<Integer> loaded = new ArrayList<>();
        @Override public void load(LoadImageView view, long gid, int index) { loaded.add(index); }
    }

    @Test public void knownSummaryRendersOutsideLoadingBodyWithoutRequestingMoreData() {
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.rating = 4.5f;
        info.firstGid = 100L;
        info.posted = "2026-01-01 16:00";
        bindPendingHeader();
        // onResume/download callbacks also refresh version actions while HTML is pending.
        ReflectionHelpers.callInstanceMethod(scene, "updateGalleryVersionActionsVisibility");
        assertEquals("Saved title", text(R.id.title));
        assertEquals(4.5f, ((RatingBar) content.findViewById(R.id.rating)).getRating(), 0.001f);
        assertTrue(text(R.id.rating_text).contains(String.format(java.util.Locale.getDefault(), "%.2f", 4.5f)));
        assertEquals("0/10P", text(R.id.pages));
        assertEquals(View.VISIBLE, content.findViewById(R.id.header).getVisibility());
        assertEquals(View.VISIBLE, content.findViewById(R.id.actions).getVisibility());
        assertEquals(View.VISIBLE, content.getVisibility());
        assertEquals(View.GONE, content.findViewById(R.id.detail_body).getVisibility());
        assertEquals(View.VISIBLE, sceneView.findViewById(R.id.progress).getVisibility());
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
        for (int id : new int[]{R.id.update_gallery, R.id.info, R.id.rating_group, R.id.heart_group,
                R.id.torrent, R.id.h_h, R.id.archiver, R.id.artist, R.id.similar}) {
            assertTrue(content.findViewById(id).isEnabled());
        }
        assertTrue(content.findViewById(R.id.download).isEnabled());
        assertTrue(content.findViewById(R.id.read).isEnabled());
        assertTrue(imageNetworkLoads.contains(true));
        assertTrue(requests.isEmpty());
        // Hiding the body cannot hide any part of the visible summary.
        for (int id : new int[]{R.id.header, R.id.info, R.id.actions}) {
            assertSame(content, content.findViewById(id).getParent());
        }
    }

    @Test public void missingLanguageDefaultsToJapaneseAndMissingTokenDisablesGalleryOperations() {
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.token = null;
        info.rating = -1;
        info.pages = 0;
        bindPendingHeader();
        assertEquals("", text(R.id.rating_text));
        assertEquals("", text(R.id.pages));
        assertEquals("MiB", text(R.id.size));
        assertEquals("Japanese", text(R.id.language));
        assertEquals(context.getString(R.string.not_favorited), text(R.id.heart_outline));
        assertEquals(context.getString(R.string.favored_times, 0).replace("0", " "), text(R.id.favoredTimes));
        assertEquals(context.getString(R.string.torrent_count, 0).replace("0", " "), visibleText(R.id.torrent));
        assertEquals(View.GONE, content.findViewById(R.id.tags).getVisibility());
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
        assertFalse(content.findViewById(R.id.download).isEnabled());
        assertFalse(content.findViewById(R.id.read).isEnabled());
    }

    @Test public void loadingFloatsAtLowerQuarterWithoutTakingContentSpaceAndClearsOnStateChange() {
        View loading = sceneView.findViewById(R.id.progress);
        View indicator = loading.findViewById(R.id.detail_loading_indicator);
        assertNull(content.findViewById(R.id.progress));
        assertSame(sceneView, loading.getParent());
        assertSame(content, content.findViewById(R.id.detail_body).getParent());
        for (int[] size : new int[][]{{1080, 1920}, {1920, 1080}, {800, 600}}) {
            bindPendingHeader();
            sceneView.measure(View.MeasureSpec.makeMeasureSpec(size[0], View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(size[1], View.MeasureSpec.EXACTLY));
            sceneView.layout(0, 0, size[0], size[1]);
            assertEquals(size[0] / 2f, indicator.getLeft() + indicator.getWidth() / 2f, 1f);
            assertEquals(size[1] * 0.75f, indicator.getTop() + indicator.getHeight() / 2f, 1f);
            assertFalse(loading.isClickable());
            assertFalse(indicator.isClickable());
        }
        for (int state : new int[]{0, 1, 3}) {
            bindPendingHeader();
            ReflectionHelpers.callInstanceMethod(scene, "adjustViewVisibility",
                    ReflectionHelpers.ClassParameter.from(int.class, state),
                    ReflectionHelpers.ClassParameter.from(boolean.class, false));
            assertEquals(View.GONE, loading.getVisibility());
            assertEquals(state == 1 ? View.VISIBLE : View.GONE,
                    sceneView.findViewById(R.id.progress_view).getVisibility());
        }
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void pendingCountsPreserveFinalLocalizedFormatAndHideUnknownCounts() {
        for (java.util.Locale locale : new java.util.Locale[]{java.util.Locale.ENGLISH,
                java.util.Locale.SIMPLIFIED_CHINESE, java.util.Locale.JAPANESE,
                java.util.Locale.GERMAN, java.util.Locale.forLanguageTag("ar")}) {
            android.content.res.Configuration configuration =
                    new android.content.res.Configuration(context.getResources().getConfiguration());
            configuration.setLocale(locale);
            // The themed context can use a different language from the base Fragment context.
            scene.themeContext = new ContextThemeWrapper(context.createConfigurationContext(configuration), R.style.AppTheme);
            ReflectionHelpers.setField(scene, "mGalleryDetail", null);
            GalleryInfo summary = source();
            summary.rating = 4.5f;
            ReflectionHelpers.setField(scene, "mGalleryInfo", summary);
            bindPendingHeader();
            String favorites = text(R.id.favoredTimes);
            String torrents = visibleText(R.id.torrent);
            String rating = visibleText(R.id.rating_text);
            assertHiddenCount(content.findViewById(R.id.torrent));
            assertHiddenCount(content.findViewById(R.id.rating_text));
            assertEquals(torrents, content.findViewById(R.id.torrent).getContentDescription());
            assertEquals(rating, content.findViewById(R.id.rating_text).getContentDescription());
            GalleryDetail detail = online();
            detail.rating = 4.5f;
            detail.ratingCount = 123;
            detail.favoriteCount = 987;
            detail.torrentCount = 64;
            ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
            scene.onGetGalleryDetailSuccess(detail);
            assertEquals(locale.toLanguageTag(),
                    text(R.id.favoredTimes).replace(String.format(locale, "%d", 987), " "), favorites);
            assertEquals(locale.toLanguageTag(),
                    text(R.id.torrent).replace(String.format(locale, "%d", 64), " "), torrents);
            assertEquals(locale.toLanguageTag(),
                    text(R.id.rating_text).replace(String.format(locale, "%d", 123), " "), rating);
            assertSameParenthesisWidths(content.findViewById(R.id.torrent), torrents, text(R.id.torrent));
            assertSameParenthesisWidths(content.findViewById(R.id.rating_text), rating, text(R.id.rating_text));
            assertNull(content.findViewById(R.id.torrent).getContentDescription());
            assertNull(content.findViewById(R.id.rating_text).getContentDescription());
        }
    }

    private static void assertSameParenthesisWidths(TextView view, String pending, String loaded) {
        float[] pendingWidths = new float[pending.length()];
        float[] loadedWidths = new float[loaded.length()];
        view.getPaint().getTextWidths(pending, pendingWidths);
        view.getPaint().getTextWidths(loaded, loadedWidths);
        for (char bracket : new char[]{'(', ')'}) {
            assertTrue(pending.indexOf(bracket) >= 0);
            assertTrue(loaded.indexOf(bracket) >= 0);
            assertEquals("Bracket " + bracket + ": " + pending + " -> " + loaded,
                    pendingWidths[pending.indexOf(bracket)], loadedWidths[loaded.indexOf(bracket)], 0.01f);
        }
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void singleDigitTorrentCountsKeepButtonWidthAndFollowingActionPosition() {
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        TextView torrent = content.findViewById(R.id.torrent);
        // Exercise a proportional-number font instead of relying on equal-width default digits.
        torrent.setFontFeatureSettings("'pnum' 1, 'tnum' 0");
        assertNotEquals(torrent.getPaint().measureText("1"), torrent.getPaint().measureText("2"), 0.01f);
        View actions = content.findViewById(R.id.actions);
        bindPendingHeader();
        measureActions(actions);
        int pendingWidth = torrent.getWidth();
        Integer followingPosition = null;
        for (int count = 0; count < 10; count++) {
            GalleryDetail detail = online();
            detail.torrentCount = count;
            scene.onGetGalleryDetailSuccess(detail);
            measureActions(actions);
            assertEquals("Torrent count=" + count, pendingWidth, torrent.getWidth());
            View following = content.findViewById(R.id.archiver);
            int position = following.getLeft();
            for (View parent = (View) following.getParent(); parent != actions; parent = (View) parent.getParent()) {
                position += parent.getLeft() - parent.getScrollX();
            }
            if (followingPosition == null) followingPosition = position;
            assertEquals("Following action, count=" + count, followingPosition.intValue(), position);
        }
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void multipleDigitTorrentCountsReleaseReservedWidthAndDisplayNormally() {
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        TextView torrent = content.findViewById(R.id.torrent);
        View actions = content.findViewById(R.id.actions);
        bindPendingHeader();
        assertTrue(torrent.getMinWidth() > 0);
        for (int count : new int[]{10, 12, 100, Integer.MAX_VALUE}) {
            GalleryDetail detail = online();
            detail.torrentCount = count;
            scene.onGetGalleryDetailSuccess(detail);
            measureActions(actions);
            assertEquals(0, torrent.getMinWidth());
            assertEquals(context.getString(R.string.torrent_count, count), torrent.getText().toString());
            assertNull(torrent.getContentDescription());
        }
        GalleryDetail detail = online();
        detail.torrentCount = 1;
        scene.onGetGalleryDetailSuccess(detail);
        assertTrue(torrent.getMinWidth() > 0);
    }

    private void measureActions(View actions) {
        int width = Math.round(1000 * context.getResources().getDisplayMetrics().density);
        actions.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        actions.layout(0, 0, width, actions.getMeasuredHeight());
    }

    private static void assertHiddenCount(TextView view) {
        android.text.Spanned text = (android.text.Spanned) view.getText();
        android.text.style.ForegroundColorSpan[] hidden = text.getSpans(0, text.length(),
                android.text.style.ForegroundColorSpan.class);
        assertEquals(1, hidden.length);
        assertEquals(android.graphics.Color.TRANSPARENT, hidden[0].getForegroundColor());
        int start = text.getSpanStart(hidden[0]);
        int end = text.getSpanEnd(hidden[0]);
        assertTrue(text.subSequence(start, end).toString().matches("\\p{Nd}+"));
    }

    @Test public void ratingResponseBeforeHtmlReplacesTheHiddenCountAndItsAccessibleDescription() {
        GalleryInfo info = source();
        info.rating = 4.5f;
        ReflectionHelpers.setField(scene, "mGalleryInfo", info);
        bindPendingHeader();
        TextView rating = content.findViewById(R.id.rating_text);
        assertNotNull(rating.getContentDescription());
        com.hippo.ehviewer.client.parser.RateGalleryParser.Result result =
                new com.hippo.ehviewer.client.parser.RateGalleryParser.Result();
        result.rating = 4.5f;
        result.ratingCount = 123;
        ReflectionHelpers.callInstanceMethod(scene, "onRateGallerySuccess",
                ReflectionHelpers.ClassParameter.from(com.hippo.ehviewer.client.parser.RateGalleryParser.Result.class, result));
        assertNull(rating.getContentDescription());
        assertEquals(context.getString(R.string.rating_text,
                ReflectionHelpers.<String>callStaticMethod(GalleryDetailScene.class, "getRatingText",
                        ReflectionHelpers.ClassParameter.from(float.class, result.rating),
                        ReflectionHelpers.ClassParameter.from(android.content.res.Resources.class, context.getResources())),
                result.rating, result.ratingCount), rating.getText().toString());
    }

    private String visibleText(int id) {
        CharSequence text = ((TextView) content.findViewById(id)).getText();
        StringBuilder visible = new StringBuilder(text);
        if (text instanceof android.text.Spanned spanned) {
            for (android.text.style.ForegroundColorSpan span : spanned.getSpans(0, text.length(),
                    android.text.style.ForegroundColorSpan.class)) {
                if (span.getForegroundColor() == android.graphics.Color.TRANSPARENT) {
                    for (int i = spanned.getSpanStart(span); i < spanned.getSpanEnd(span); i++) visible.setCharAt(i, ' ');
                }
            }
        }
        return visible.toString();
    }

    private DownloadInfo addKnownDownload(long gid, Long firstGid, int state) {
        DownloadInfo download = new DownloadInfo(source());
        download.gid = gid;
        download.firstGid = firstGid;
        download.state = state;
        ReflectionHelpers.callInstanceMethod(manager, "addToAllDownloads",
                ReflectionHelpers.ClassParameter.from(DownloadInfo.class, download),
                ReflectionHelpers.ClassParameter.from(boolean.class, false));
        return download;
    }

    @Test public void pendingUpdateNeedsKnownLocalOlderVersionAndRespondsToItsRemoval() {
        GalleryInfo summary = ReflectionHelpers.getField(scene, "mGalleryInfo");
        summary.firstGid = 100L;
        bindPendingHeader();
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
        // A gallery from a different family is not an update source.
        addKnownDownload(90, 90L, DownloadInfo.STATE_FINISH);
        ReflectionHelpers.callInstanceMethod(scene, "updateGalleryVersionActionsVisibility");
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
        DownloadInfo older = addKnownDownload(100, 100L, DownloadInfo.STATE_FINISH);
        ReflectionHelpers.callInstanceMethod(scene, "updateGalleryVersionActionsVisibility");
        assertEquals(View.VISIBLE, content.findViewById(R.id.update_gallery).getVisibility());
        assertEquals(View.VISIBLE, content.findViewById(R.id.update_action_card).getVisibility());
        assertTrue(content.findViewById(R.id.update_gallery).isEnabled());
        ReflectionHelpers.callInstanceMethod(manager, "removeFromAllDownloads",
                ReflectionHelpers.ClassParameter.from(DownloadInfo.class, older));
        ReflectionHelpers.callInstanceMethod(scene, "updateGalleryVersionActionsVisibility");
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
        assertTrue(requests.isEmpty());
    }

    @Test public void pendingUpdateDefaultsHiddenWhenVersionMetadataIsUnknown() {
        addKnownDownload(100, 100L, DownloadInfo.STATE_FINISH);
        GalleryInfo summary = ReflectionHelpers.getField(scene, "mGalleryInfo");
        for (Long family : new Long[]{null, 0L, 123L}) {
            summary.firstGid = family;
            bindPendingHeader();
            ReflectionHelpers.callInstanceMethod(scene, "updateGalleryVersionActionsVisibility");
            assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
        }
        assertTrue(requests.isEmpty());
    }

    @Test public void pendingUpdateDoesNotOfferAnExistingTargetOrActiveSource() {
        GalleryInfo summary = ReflectionHelpers.getField(scene, "mGalleryInfo");
        summary.firstGid = 100L;
        DownloadInfo older = addKnownDownload(100, 100L, DownloadInfo.STATE_WAIT);
        for (int state : new int[]{DownloadInfo.STATE_WAIT, DownloadInfo.STATE_DOWNLOAD, DownloadInfo.STATE_UPDATE}) {
            older.state = state;
            bindPendingHeader();
            assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
        }
        older.state = DownloadInfo.STATE_FINISH;
        bindPendingHeader();
        assertEquals(View.VISIBLE, content.findViewById(R.id.update_action_card).getVisibility());
        addKnownDownload(123, 100L, DownloadInfo.STATE_FINISH);
        ReflectionHelpers.callInstanceMethod(scene, "updateGalleryVersionActionsVisibility");
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
        assertTrue(requests.isEmpty());
    }

    private GalleryDetail updatableDetail() {
        GalleryDetail detail = online();
        detail.firstGid = 100L;
        detail.parent = "https://e-hentai.org/g/100/old-token/";
        return detail;
    }

    private void assertUpdateCardVisible() {
        assertEquals(View.VISIBLE, content.findViewById(R.id.update_action_card).getVisibility());
        assertEquals(View.VISIBLE, content.findViewById(R.id.update_gallery).getVisibility());
    }

    private void finishLocalLookups() {
        executor.runAll();
        ShadowLooper.idleMainLooper();
    }

    private void refreshUpdateRecord() {
        // Exercise the same invalidation/rebind used on return to the scene.
        ReflectionHelpers.callInstanceMethod(scene, "invalidateUpdateRecord");
        ReflectionHelpers.callInstanceMethod(scene, "updateGalleryVersionActionsVisibility");
    }

    @Test public void updateCardStaysVisibleAcrossHtmlAndRecordLookupAndRefresh() {
        GalleryInfo summary = ReflectionHelpers.getField(scene, "mGalleryInfo");
        summary.firstGid = 100L;
        addKnownDownload(100, 100L, DownloadInfo.STATE_FINISH);
        bindPendingHeader();
        assertUpdateCardVisible();
        GalleryDetail detail = updatableDetail();
        detail.firstGid = null; // The response must inherit the already known family.
        scene.onGetGalleryDetailSuccess(detail);
        assertEquals(Long.valueOf(100), detail.firstGid);
        assertTrue(ReflectionHelpers.<Boolean>getField(scene, "mUpdateRecordLookupPending"));
        assertUpdateCardVisible();
        finishLocalLookups();
        assertUpdateCardVisible();
        refreshUpdateRecord();
        assertTrue(ReflectionHelpers.<Boolean>getField(scene, "mUpdateRecordLookupPending"));
        assertUpdateCardVisible();
        finishLocalLookups();
        assertUpdateCardVisible();
        assertEquals(context.getString(R.string.update), text(R.id.update_gallery));
        assertTrue(requests.isEmpty());
    }

    @Test public void pendingRecordLookupStillHidesAnUpdateWhoseSourceWasRemoved() {
        DownloadInfo older = addKnownDownload(100, 100L, DownloadInfo.STATE_FINISH);
        scene.onGetGalleryDetailSuccess(updatableDetail());
        assertUpdateCardVisible();
        ReflectionHelpers.callInstanceMethod(manager, "removeFromAllDownloads",
                ReflectionHelpers.ClassParameter.from(DownloadInfo.class, older));
        scene.onRemove(older, List.of(), 0);
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
        finishLocalLookups();
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
    }

    @Test public void pendingRecordLookupRespectsCompletedTargetAndAuthoritativeMissingParent() {
        addKnownDownload(100, 100L, DownloadInfo.STATE_FINISH);
        scene.onGetGalleryDetailSuccess(updatableDetail());
        assertUpdateCardVisible();
        DownloadInfo target = addKnownDownload(123, 100L, DownloadInfo.STATE_FINISH);
        scene.onAdd(target, List.of(target), 0);
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
        ReflectionHelpers.callInstanceMethod(manager, "removeFromAllDownloads",
                ReflectionHelpers.ClassParameter.from(DownloadInfo.class, target));
        GalleryDetail detail = updatableDetail();
        detail.parent = "";
        scene.onGetGalleryDetailSuccess(detail);
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
        finishLocalLookups();
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
    }

    @Test public void unknownFamilyStaysHiddenAndWaitsForRecordBeforeParentLookup() {
        GalleryDetail detail = updatableDetail();
        detail.firstGid = null;
        detail.parent = "https://e-hentai.org/g/50/unknown/";
        scene.onGetGalleryDetailSuccess(detail);
        assertTrue(ReflectionHelpers.<Boolean>getField(scene, "mUpdateRecordLookupPending"));
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
        assertNull(ReflectionHelpers.getField(scene, "mGalleryVersionLookup"));
        assertTrue(requests.isEmpty());
    }

    @Test public void updateRecordReplacesButtonInPlaceAndRemainsVisibleDuringRefresh() {
        GalleryUpdateRecord failure = GalleryUpdateRecord.failure(123, 100, 1234,
                "Old title", "Download failed", new long[]{100}).withTargetToken("token");
        assertTrue(recordStore.saveFailure(failure));
        addKnownDownload(100, 100L, DownloadInfo.STATE_FINISH);
        scene.onGetGalleryDetailSuccess(updatableDetail());
        assertUpdateCardVisible();
        assertEquals(context.getString(R.string.update), text(R.id.update_gallery));
        finishLocalLookups();
        assertUpdateCardVisible();
        assertEquals(context.getString(R.string.gallery_update_state_failed), text(R.id.update_gallery));
        assertEquals(context.getString(R.string.gallery_update_error_log), text(R.id.gallery_history));
        refreshUpdateRecord();
        assertTrue(ReflectionHelpers.<Boolean>getField(scene, "mUpdateRecordLookupPending"));
        assertUpdateCardVisible();
        assertEquals(context.getString(R.string.gallery_update_state_failed), text(R.id.update_gallery));
        assertEquals(context.getString(R.string.gallery_update_error_log), text(R.id.gallery_history));
        finishLocalLookups();
        assertUpdateCardVisible();
        GalleryDetail replacement = online();
        replacement.token = "replacement-token";
        scene.onGetGalleryDetailSuccess(replacement);
        assertNull(ReflectionHelpers.getField(scene, "mGalleryUpdateRecord"));
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
    }

    private void saveCompletedUpdateRecord() {
        SpiderInfo source = new SpiderInfo();
        source.gid = 100;
        source.token = "old-token";
        source.pages = 1;
        source.pTokenMap = new android.util.SparseArray<>();
        source.pTokenMap.put(0, "shared-page");
        SpiderInfo target = new SpiderInfo();
        target.gid = 123;
        target.token = "token";
        target.pages = 2;
        target.pTokenMap = new android.util.SparseArray<>();
        target.pTokenMap.put(0, "shared-page");
        target.pTokenMap.put(1, "new-page");
        GalleryUpdateRecord record = ReflectionHelpers.callStaticMethod(GalleryUpdateRecord.class, "compare",
                ReflectionHelpers.ClassParameter.from(long.class, 123L),
                ReflectionHelpers.ClassParameter.from(long.class, 100L),
                ReflectionHelpers.ClassParameter.from(SpiderInfo.class, source),
                ReflectionHelpers.ClassParameter.from(SpiderInfo.class, target));
        GalleryUpdateManager.UpdatePlan plan = ReflectionHelpers.callConstructor(GalleryUpdateManager.UpdatePlan.class,
                ReflectionHelpers.ClassParameter.from(long.class, 123L),
                ReflectionHelpers.ClassParameter.from(long.class, 100L),
                ReflectionHelpers.ClassParameter.from(List.class, List.of(100L)));
        assertTrue(recordStore.stage(plan, () -> record.withFirstGid(100)));
        assertTrue(recordStore.complete(123, 100));
    }

    @Test public void oldGalleryProgressDoesNotResetWhenDetailOrResumeRebindsIt() throws Exception {
        cacheProgress(100, 0, 145);
        DownloadInfo older = addKnownDownload(100, 100L, DownloadInfo.STATE_FINISH);
        older.pages = older.total = 0;
        GalleryInfo summary = ReflectionHelpers.getField(scene, "mGalleryInfo");
        summary.firstGid = 100L;
        bindPendingHeader();
        assertFalse(text(R.id.gallery_history).contains("0/0"));
        finishLocalLookups();
        String expected = context.getString(R.string.gallery_old_version_progress, 0, 145);
        assertEquals(expected, text(R.id.gallery_history));
        scene.onGetGalleryDetailSuccess(updatableDetail());
        assertEquals(expected, text(R.id.gallery_history));
        finishLocalLookups();
        ReflectionHelpers.setField(scene, "mVersionProgressTargetGid", -1L);
        ReflectionHelpers.setField(scene, "mVersionProgressSourceGid", -1L);
        refreshUpdateRecord();
        assertEquals(expected, text(R.id.gallery_history));
        finishLocalLookups();
        assertEquals(expected, text(R.id.gallery_history));
    }

    @Test public void completedUpdateActionsAndReaderAreAvailableBeforeHtmlOrRecordArrays() {
        saveCompletedUpdateRecord();
        addKnownDownload(123, 100L, DownloadInfo.STATE_FINISH);
        bindPendingHeader();
        assertUpdateCardVisible();
        assertEquals(context.getString(R.string.gallery_read_updates), text(R.id.update_gallery));
        assertTrue(content.findViewById(R.id.update_gallery).isEnabled());
        assertNull(ReflectionHelpers.getField(scene, "mGalleryDetail"));
        assertNull(ReflectionHelpers.getField(scene, "mGalleryUpdateRecord"));
        scene.onClick(content.findViewById(R.id.update_gallery));
        assertNotNull(scene.startedActivity);
        assertEquals(123L, scene.startedActivity.getLongExtra(GalleryActivity.KEY_UPDATE_RECORD_GID, -1));
        assertTrue(scene.startedActivity.getLongExtra(GalleryActivity.KEY_UPDATE_RECORD_TIME, 0) > 0);
        assertTrue(requests.isEmpty());
        scene.onGetGalleryDetailSuccess(updatableDetail());
        assertUpdateCardVisible();
        finishLocalLookups();
        assertUpdateCardVisible();
    }

    @Test public void coldUpdateRecordLoadsDuringPlaceholderInsteadOfWaitingForHtml() {
        saveCompletedUpdateRecord();
        addKnownDownload(123, 100L, DownloadInfo.STATE_FINISH);
        recordStore.close();
        ReflectionHelpers.setStaticField(GalleryUpdateRecordStore.class, "instance", null);
        recordStore = GalleryUpdateRecordStore.get(context);
        assertNull(recordStore.peekActionSnapshot(123));
        bindPendingHeader();
        finishLocalLookups();
        assertNull(ReflectionHelpers.getField(scene, "mGalleryDetail"));
        assertUpdateCardVisible();
        assertEquals(context.getString(R.string.gallery_read_updates), text(R.id.update_gallery));
        assertTrue(requests.isEmpty());
    }

    @Test public void prefetchedCompletedUpdateAvoidsHiddenInitialFrameAfterReopeningStore() {
        saveCompletedUpdateRecord();
        addKnownDownload(123, 100L, DownloadInfo.STATE_FINISH);
        recordStore.close();
        ReflectionHelpers.setStaticField(GalleryUpdateRecordStore.class, "instance", null);
        recordStore = GalleryUpdateRecordStore.get(context);
        recordStore.prefetchActionSnapshot(123, executor);
        finishLocalLookups();
        bindPendingHeader();
        assertUpdateCardVisible();
        assertEquals(context.getString(R.string.gallery_read_updates), text(R.id.update_gallery));
        assertNull(ReflectionHelpers.getField(scene, "mGalleryUpdateRecord"));
    }

    @Test public void readUpdatesStaysVisibleDuringRefreshIncludingTemporaryReadFailure() {
        saveCompletedUpdateRecord();
        addKnownDownload(123, 100L, DownloadInfo.STATE_FINISH);
        scene.onGetGalleryDetailSuccess(updatableDetail());
        finishLocalLookups();
        assertUpdateCardVisible();
        assertEquals(context.getString(R.string.gallery_read_updates), text(R.id.update_gallery));
        assertTrue(content.findViewById(R.id.update_gallery).isEnabled());
        refreshUpdateRecord();
        assertUpdateCardVisible();
        assertEquals(context.getString(R.string.gallery_read_updates), text(R.id.update_gallery));
        finishLocalLookups();
        assertUpdateCardVisible();
        recordStore.getWritableDatabase().execSQL("ALTER TABLE records RENAME TO unavailable_records");
        refreshUpdateRecord();
        finishLocalLookups();
        assertUpdateCardVisible();
        assertEquals(context.getString(R.string.gallery_read_updates), text(R.id.update_gallery));
        assertTrue(content.findViewById(R.id.update_gallery).isEnabled());
        recordStore.getWritableDatabase().execSQL("ALTER TABLE unavailable_records RENAME TO records");
    }

    @Test public void tokenChangeRejectsQueuedRecordCallback() {
        assertTrue(recordStore.saveFailure(GalleryUpdateRecord.failure(123, 100, 1234,
                "Old title", "Old failure", new long[]{100}).withTargetToken("token")));
        scene.onGetGalleryDetailSuccess(updatableDetail());
        executor.runAll(); // Queue the old callback, but do not deliver it yet.
        GalleryDetail replacement = online();
        replacement.token = "replacement-token";
        scene.onGetGalleryDetailSuccess(replacement);
        ShadowLooper.idleMainLooper();
        assertNull(ReflectionHelpers.getField(scene, "mGalleryUpdateRecord"));
        assertTrue(ReflectionHelpers.<Boolean>getField(scene, "mUpdateRecordLookupPending"));
        assertEquals(View.GONE, content.findViewById(R.id.update_action_card).getVisibility());
    }

    @Test public void staleDetailsRefreshOnceWithoutHidingCachedBodyAndKeepUnchangedPreviewViews() {
        GalleryDetail original = online();
        NormalPreviewSet previews = new NormalPreviewSet();
        previews.addItem(0, "https://example.invalid/preview", 0, 0, 100, 150, "https://example.invalid/page");
        original.previewSet = previews; original.previewPages = 1;
        scene.onGetGalleryDetailSuccess(original);
        ViewGroup grid = content.findViewById(R.id.grid_layout);
        View first = grid.getChildAt(0);
        requests.clear();
        ReflectionHelpers.callInstanceMethod(scene, "maybeRefreshCachedDetail");
        assertTrue(requests.isEmpty());
        advanceMillis(180_000);
        ReflectionHelpers.callInstanceMethod(scene, "maybeRefreshCachedDetail");
        ReflectionHelpers.callInstanceMethod(scene, "maybeRefreshCachedDetail");
        assertEquals(1, requests.size());
        assertSame(first, grid.getChildAt(0));
        assertEquals(View.GONE, sceneView.findViewById(R.id.progress).getVisibility());
        GalleryDetail updated = online(); updated.previewSet = previews; updated.previewPages = 1; updated.rating = 4.5f;
        scene.onGetGalleryDetailSuccess(updated);
        assertSame(first, grid.getChildAt(0));
        assertEquals(4.5f, ((RatingBar) content.findViewById(R.id.rating)).getRating(), 0f);
    }

    @Test public void failedAutomaticRefreshRetainsDetailsAndThrottlesImmediateRetry() {
        GalleryDetail detail = online();
        scene.onGetGalleryDetailSuccess(detail);
        detail.fetchedAtElapsed = -1;
        requests.clear();
        ReflectionHelpers.callInstanceMethod(scene, "maybeRefreshCachedDetail");
        assertEquals(1, requests.size());
        ((EhApplication) context.getApplicationContext()).removeGlobalStuff(requests.get(0).getCallback());
        scene.onGetGalleryDetailFailure(new IOException("offline"));
        ReflectionHelpers.callInstanceMethod(scene, "maybeRefreshCachedDetail");
        assertEquals(1, requests.size());
        assertSame(detail, ReflectionHelpers.getField(scene, "mGalleryDetail"));
        assertEquals(View.GONE, sceneView.findViewById(R.id.progress).getVisibility());
        advanceMillis(30_000);
        ReflectionHelpers.callInstanceMethod(scene, "maybeRefreshCachedDetail");
        assertEquals(2, requests.size());
    }

    @Test public void linkEntryUsesLocalSummaryWhileHtmlIsPending() throws Exception {
        GalleryInfo saved = source(); saved.uploader = "Local uploader";
        saved.simpleTags = new String[]{"artist:local"};
        EhDB.putHistoryInfo(saved);
        com.hippo.ehviewer.dao.GalleryTags tags = new com.hippo.ehviewer.dao.GalleryTags(123);
        tags.artist = "local";
        EhDB.insertGalleryTags(tags);
        cacheProgress(4);
        ReflectionHelpers.setField(scene, "mAction", GalleryDetailScene.ACTION_GID_TOKEN);
        ReflectionHelpers.setField(scene, "mGid", 123L);
        ReflectionHelpers.setField(scene, "mToken", "token");
        ReflectionHelpers.setField(scene, "mGalleryInfo", null);
        ReflectionHelpers.callInstanceMethod(scene, "loadPendingSummary");
        assertNull(ReflectionHelpers.getField(scene, "mGalleryInfo"));
        executor.runAll(); ShadowLooper.idleMainLooper();
        assertEquals("Local uploader", text(R.id.uploader));
        assertEquals("5/12P", text(R.id.pages));
        GalleryInfo summary = ReflectionHelpers.getField(scene, "mGalleryInfo");
        assertArrayEquals(new String[]{"artist:local"}, summary.simpleTags);
        assertNull(ReflectionHelpers.getField(scene, "mGalleryDetail"));
        assertFalse(ReflectionHelpers.<Boolean>getField(scene, "mOffline"));
        assertTrue(requests.isEmpty());
    }

    @Test public void localSummaryCannotReplaceOnlineSuccessOrDestroyedView() {
        EhDB.putHistoryInfo(source());
        ReflectionHelpers.callInstanceMethod(scene, "loadPendingSummary");
        GalleryDetail detail = online();
        scene.onGetGalleryDetailSuccess(detail);
        executor.runAll(); ShadowLooper.idleMainLooper();
        assertSame(detail, ReflectionHelpers.getField(scene, "mGalleryDetail"));
        assertEquals("Online title", ((TextView) sceneView.findViewById(R.id.title)).getText().toString());
        ReflectionHelpers.setField(scene, "mGalleryDetail", null);
        ReflectionHelpers.callInstanceMethod(scene, "loadPendingSummary");
        ReflectionHelpers.setField(scene, "mTitle", null);
        executor.runAll(); ShadowLooper.idleMainLooper();
        assertNull(ReflectionHelpers.getField(scene, "mGalleryDetail"));
    }

    @Test public void localSummaryFillsHolesWithoutOverwritingEntryOrCrossingTokens() {
        GalleryInfo entry = source(); entry.pages = 0; entry.title = "Current title";
        GalleryInfo saved = source(); saved.title = "Older title"; saved.pages = 99;
        LocalGallerySummary.fillMissing(entry, saved);
        assertEquals("Current title", entry.title); assertEquals(99, entry.pages);
        entry.pages = 0; saved.token = "different";
        LocalGallerySummary.fillMissing(entry, saved);
        assertEquals(0, entry.pages);
    }

    @Test public void completeHtmlProvidedAsArgumentsIsReusedWithoutAnotherDetailRequest() {
        GalleryDetail detail = online();
        ReflectionHelpers.setField(scene, "mGalleryInfo", detail);
        assertTrue(ReflectionHelpers.<Boolean>callInstanceMethod(scene, "prepareData"));
        assertSame(detail, ReflectionHelpers.getField(scene, "mGalleryDetail"));
        assertTrue(requests.isEmpty());
    }

    private void cacheProgress(int page) throws Exception {
        cacheProgress(123, page, 12);
    }

    private void cacheProgress(long gid, int page, int pages) throws Exception {
        SpiderInfo info = new SpiderInfo();
        info.gid = gid;
        info.token = "token";
        info.pages = pages;
        info.startPage = page;
        info.pTokenMap = new android.util.SparseArray<>();
        OutputStreamPipe pipe = EhApplication.getSpiderInfoCache(context).getOutputStreamPipe(Long.toString(gid));
        try { pipe.obtain(); info.write(pipe.open()); }
        finally { pipe.close(); pipe.release(); }
    }

    @Test public void prefetchedProgressAndLanguageAreVisibleBeforeHtmlAndUseFinalPageCount() throws Exception {
        cacheProgress(4);
        // The list prefetch populates the same bounded snapshot used by details.
        assertEquals(4, SpiderQueen.findStartPage(context, 123));
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.simpleLanguage = "ZH";
        bindPendingHeader();
        assertEquals("Chinese", text(R.id.language));
        assertEquals("5/10P", text(R.id.pages));
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        GalleryDetail detail = online();
        detail.language = "Chinese";
        scene.onGetGalleryDetailSuccess(detail);
        assertEquals("5/12P", text(R.id.pages));
        executor.runAll();
        ShadowLooper.idleMainLooper();
        assertEquals("Chinese", text(R.id.language));
        assertEquals("5/12P", text(R.id.pages));
    }

    @Test public void pendingProgressDoesNotReadDiskAndNormalDetailsStillCan() throws Exception {
        cacheProgress(6);
        bindPendingHeader();
        assertEquals("0/10P", text(R.id.pages));
        assertTrue(executor.queue.isEmpty());
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        scene.onGetGalleryDetailSuccess(online());
        executor.runAll();
        ShadowLooper.idleMainLooper();
        assertEquals("7/12P", text(R.id.pages));
        assertTrue(requests.isEmpty());
        SpiderQueen.resetReadingProgress(123);
        assertEquals(Integer.valueOf(0), SpiderQueen.peekStartPage(123));
    }

    @Test public void delayedOnlineProgressCannotOverwriteOfflineFallback() {
        bindPendingHeader();
        GalleryDetail detail = online();
        ReflectionHelpers.setField(scene, "mGalleryDetail", detail);
        ReflectionHelpers.callInstanceMethod(scene, "bindReadProgress",
                ReflectionHelpers.ClassParameter.from(GalleryInfo.class, detail));
        Runnable delayed = executor.queue.remove(0);
        detail.pages = 20;
        // Exercise fallback directly: a failed refresh now retains complete online details.
        ReflectionHelpers.callInstanceMethod(scene, "loadOfflineDetail",
                ReflectionHelpers.ClassParameter.from(Exception.class, new EhException("Offline")));
        executor.runAll();
        ShadowLooper.idleMainLooper();
        assertEquals("0/20P", text(R.id.pages));
        delayed.run();
        ShadowLooper.idleMainLooper();
        assertEquals("0/20P", text(R.id.pages));
    }

    @Test public void pendingRenderingNeedsNeitherDatabaseNorBackgroundMetadataLookup() {
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.favoriteSlot = -1;
        Object session = ReflectionHelpers.getStaticField(EhDB.class, "sDaoSession");
        ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", null);
        try {
            bindPendingHeader();
            assertEquals(context.getString(R.string.local_favorites), text(R.id.heart));
            assertTrue(executor.queue.isEmpty());
            assertTrue(requests.isEmpty());
        } finally { ReflectionHelpers.setStaticField(EhDB.class, "sDaoSession", session); }
    }

    @Test public void alreadyDisplayedProgressSurvivesSharedCacheEvictionWithoutAnotherLookup() throws Exception {
        cacheProgress(4);
        SpiderQueen.findStartPage(context, 123);
        bindPendingHeader();
        ((android.util.LruCache<?, ?>) ReflectionHelpers.getStaticField(SpiderQueen.class, "sStartPages")).evictAll();
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        scene.onGetGalleryDetailSuccess(online());
        assertEquals("5/12P", text(R.id.pages));
        assertTrue(executor.queue.isEmpty());
    }

    @Test public void downloadEntryReusesItsExistingProgressAndPageCountWithoutLoadingSpiderInfo() {
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.pages = 0;
        Bundle args = new Bundle();
        args.putString(GalleryDetailScene.KEY_ACTION, GalleryDetailScene.ACTION_GALLERY_INFO);
        args.putParcelable(GalleryDetailScene.KEY_GALLERY_INFO, info);
        args.putInt(GalleryDetailScene.KEY_KNOWN_START_PAGE, 4);
        args.putInt(GalleryDetailScene.KEY_KNOWN_PAGE_COUNT, 20);
        ReflectionHelpers.callInstanceMethod(scene, "handleArgs",
                ReflectionHelpers.ClassParameter.from(Bundle.class, args));
        assertEquals(1, executor.queue.size()); // The existing history write, now off the UI thread.
        bindPendingHeader();
        assertEquals("5/20P", text(R.id.pages));
        assertEquals(1, executor.queue.size()); // No reading-progress lookup added.
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        scene.onGetGalleryDetailSuccess(online());
        assertEquals("5/12P", text(R.id.pages));
        assertEquals(1, executor.queue.size());
    }

    @Test public void sameCoverDoesNotRestartWhenDetailsArriveAndChangedCoverUsesAnotherKey() {
        bindPendingHeader();
        assertEquals(1, imageNetworkLoads.size());
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        scene.onGetGalleryDetailSuccess(online());
        assertEquals(1, imageNetworkLoads.size());
        GalleryDetail changed = online();
        changed.thumb = "https://example.invalid/new-cover.jpg";
        scene.onGetGalleryDetailSuccess(changed);
        assertEquals(2, imageNetworkLoads.size());
        assertTrue(imageNetworkLoads.get(1));
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void entryCoverIsAdoptedBeforePendingRenderingAndNeedsNoLoadOnSuccess() {
        LoadImageView source = new LoadImageView(context);
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        ReflectionHelpers.setField(source, "mKey", com.hippo.ehviewer.client.EhCacheKeyFactory.getThumbKey(info.gid));
        ReflectionHelpers.setField(source, "mUrl", info.thumb);
        Image image = Image.create(android.graphics.Bitmap.createBitmap(100, 150,
                android.graphics.Bitmap.Config.ARGB_8888));
        source.onGetValue(image, Conaco.SOURCE_MEMORY);
        scene.setEntryCover(source.snapshot());
        ReflectionHelpers.callInstanceMethod(source, "clearDrawable");
        bindPendingHeader();
        LoadImageView cover = content.findViewById(R.id.thumb);
        assertTrue(cover.hasImage());
        assertTrue(imageNetworkLoads.isEmpty());
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        scene.onGetGalleryDetailSuccess(online());
        assertTrue(imageNetworkLoads.isEmpty());
        ReflectionHelpers.callInstanceMethod(cover, "clearDrawable");
        assertTrue(image.isRecycled());
    }

    private GalleryTagGroup group(String name, String... tags) {
        GalleryTagGroup group = new GalleryTagGroup();
        group.groupName = name;
        for (String tag : tags) group.addTag(tag);
        return group;
    }

    private void renderTags(GalleryTagGroup... groups) {
        ReflectionHelpers.callInstanceMethod(scene, "bindTags",
                ReflectionHelpers.ClassParameter.from(GalleryTagGroup[].class, groups));
    }

    @Test public void tagsReuseRowsAndLabelsAcrossInsertDeleteAndReorder() {
        renderTags(group("artist", "a", "b"), group("language", "chinese"));
        ViewGroup tags = content.findViewById(R.id.tags);
        ViewGroup artist = (ViewGroup) tags.getChildAt(1);
        View language = tags.getChildAt(2);
        ViewGroup labels = (ViewGroup) artist.getChildAt(1);
        View a = labels.getChildAt(0);
        View b = labels.getChildAt(1);
        renderTags(group("artist", "a", "b"), group("language", "chinese"));
        assertSame(artist, tags.getChildAt(1));
        assertSame(a, labels.getChildAt(0));
        renderTags(group("language", "chinese"), group("artist", "b", "c", "a"));
        assertSame(language, tags.getChildAt(1));
        assertSame(artist, tags.getChildAt(2));
        assertSame(b, labels.getChildAt(0));
        assertSame(a, labels.getChildAt(2));
        renderTags(group("artist", "a"));
        assertNull(language.getParent());
        assertNull(b.getParent());
        assertSame(a, labels.getChildAt(0));
        assertEquals(1, labels.getChildCount());
        renderTags();
        assertEquals(1, tags.getChildCount());
        assertEquals(View.VISIBLE, content.findViewById(R.id.no_tags).getVisibility());
    }

    @Test public void identicalFullTagsKeepTheAlreadyRenderedTagViews() {
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.simpleTags = new String[]{"artist:a", "language:chinese"};
        bindPendingHeader();
        ViewGroup tags = content.findViewById(R.id.tags);
        View artist = tags.getChildAt(2);
        GalleryDetail detail = online();
        detail.tags = new GalleryTagGroup[]{group("language", "chinese"), group("artist", "a")};
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        scene.onGetGalleryDetailSuccess(detail);
        assertSame(artist, tags.getChildAt(2));
    }

    private List<String> tagKeys(View view) {
        List<String> result = new ArrayList<>();
        if (view.getTag(R.id.tag) instanceof String tag) result.add(tag);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) result.addAll(tagKeys(group.getChildAt(i)));
        }
        return result;
    }

    @Test public void pendingNamespaceRowsKeepTheirPositionsWhenCurrentHtmlArrives() throws Exception {
        GalleryTagGroup[] onlineTags = OfflineGalleryDetailTest.currentOnlineTags();
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.simpleTags = new String[onlineTags.length];
        for (int i = 0; i < onlineTags.length; i++) {
            GalleryTagGroup group = onlineTags[i];
            info.simpleTags[onlineTags.length - 1 - i] = group.groupName + ":" + group.getTagAt(0);
        }
        bindPendingHeader();
        ViewGroup tags = content.findViewById(R.id.tags);
        List<View> rows = new ArrayList<>();
        assertEquals(onlineTags.length + 1, tags.getChildCount());
        for (int i = 0; i < onlineTags.length; i++) {
            View row = tags.getChildAt(i + 1);
            assertEquals(onlineTags[i].groupName, row.getTag());
            rows.add(row);
        }
        List<String> pendingTags = tagKeys(tags);
        GalleryDetail detail = online();
        detail.tags = onlineTags;
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        scene.onGetGalleryDetailSuccess(detail);
        assertEquals(pendingTags, tagKeys(tags));
        for (int i = 0; i < rows.size(); i++) assertSame(rows.get(i), tags.getChildAt(i + 1));
    }

    @Test public void knownTagsShowAboveSpinnerThenHtmlReplacesThem() {
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.simpleTags = new String[]{"female:glasses", "artist:known", "language:chinese"};
        info.tgList = new ArrayList<>(List.of("artist:known", ":full color", "cosplayer:known"));
        bindPendingHeader();
        View tags = content.findViewById(R.id.tags);
        assertSame(content, tags.getParent());
        assertEquals(View.VISIBLE, tags.getVisibility());
        assertEquals(List.of("language:chinese", "artist:known", "cosplayer:known",
                "female:glasses", "misc:full color"), tagKeys(tags));
        assertEquals(View.VISIBLE, sceneView.findViewById(R.id.progress).getVisibility());
        assertEquals("Chinese", text(R.id.language));
        GalleryDetail detail = online();
        GalleryTagGroup group = new GalleryTagGroup();
        group.groupName = "artist";
        group.addTag("complete");
        detail.tags = new GalleryTagGroup[]{group};
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        scene.onGetGalleryDetailSuccess(detail);
        assertEquals(List.of("artist:complete"), tagKeys(tags));
    }

    @Test public void htmlListTagsAndLanguageWorkWithoutApiMetadata() {
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.tgList = new ArrayList<>(List.of("artist:list artist", "language:korean"));
        bindPendingHeader();
        assertEquals("Korean", text(R.id.language));
        assertEquals(List.of("language:korean", "artist:list artist"), tagKeys(content.findViewById(R.id.tags)));
    }

    @Test public void titleSearchActionsWorkWithoutHtmlOrNetwork() {
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.title = "[Author] Example title [Chinese]";
        bindPendingHeader();
        scene.onClick(content.findViewById(R.id.artist));
        assertNotNull(scene.opened);
        assertEquals(GalleryListScene.class, scene.opened.getClazz());
        ListUrlBuilder artist = scene.opened.getArgs().getParcelable(GalleryListScene.KEY_LIST_URL_BUILDER);
        assertTrue(artist.getKeyword().contains("Author"));
        scene.opened = null;
        scene.onClick(content.findViewById(R.id.similar));
        assertNotNull(scene.opened);
        ListUrlBuilder similar = scene.opened.getArgs().getParcelable(GalleryListScene.KEY_LIST_URL_BUILDER);
        assertTrue(similar.getKeyword().contains("Example title"));
        assertTrue(requests.isEmpty());
    }

    @Test public void titleKeywordSearchCombinesBothTitlesInSourceOrder() {
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.title = "[Alice-Smith] First story!";
        info.titleJpn = "【作家】 日本語タイトル";
        Settings.putBoolean("show_jpn_title", true);
        AlertDialog dialog = openTitleKeywordDialog();
        ChipGroup primary = dialog.findViewById(R.id.title_keyword_group);
        ChipGroup japanese = dialog.findViewById(R.id.title_keyword_jpn_group);
        assertEquals("[", ((Chip) primary.getChildAt(0)).getText().toString());
        assertFalse(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
        assertFalse(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled());
        japanese.check(japanese.getChildAt(3).getId());
        assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
        for (int i = 4; i >= 0; i--) primary.check(primary.getChildAt(i).getId());
        primary.clearCheck();
        assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
        japanese.clearCheck();
        assertFalse(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
        assertFalse(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled());
        japanese.check(japanese.getChildAt(3).getId());
        for (int i = 4; i >= 0; i--) primary.check(primary.getChildAt(i).getId());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ListUrlBuilder builder = scene.opened.getArgs().getParcelable(GalleryListScene.KEY_LIST_URL_BUILDER);
        assertEquals("[Alice-Smith] 日本語タイトル", builder.getKeyword());
        assertEquals(ListUrlBuilder.MODE_NORMAL, builder.getMode());
        assertTrue(requests.isEmpty());
    }

    @Test public void titleKeywordCopyPreservesFormattingAndSearchEscapesQuotes() {
        ReflectionHelpers.setStaticField(EhApplication.class, "instance", RuntimeEnvironment.getApplication());
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.title = "A\"B\\C  D";
        info.titleJpn = null;
        AlertDialog dialog = openTitleKeywordDialog();
        assertEquals(View.GONE, dialog.findViewById(R.id.title_keyword_jpn_section).getVisibility());
        assertEquals(View.GONE, dialog.findViewById(R.id.title_keyword_divider).getVisibility());
        selectAllTitleKeywords(dialog, R.id.title_keyword_group);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                context.getSystemService(Context.CLIPBOARD_SERVICE);
        assertEquals(info.title, clipboard.getPrimaryClip().getItemAt(0).getText().toString());
        dialog = openTitleKeywordDialog();
        selectAllTitleKeywords(dialog, R.id.title_keyword_group);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ListUrlBuilder builder = scene.opened.getArgs().getParcelable(GalleryListScene.KEY_LIST_URL_BUILDER);
        assertEquals("A\\\"B\\\\C  D", builder.getKeyword());
    }

    @Test public void titleKeywordDialogSupportsJapaneseTitleAlone() {
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.title = " \u3000";
        info.titleJpn = "【作家】 日本語タイトル";
        AlertDialog dialog = openTitleKeywordDialog();
        assertEquals(View.GONE, dialog.findViewById(R.id.title_keyword_primary_section).getVisibility());
        assertEquals(View.VISIBLE, dialog.findViewById(R.id.title_keyword_jpn_section).getVisibility());
        assertEquals(View.GONE, dialog.findViewById(R.id.title_keyword_divider).getVisibility());
        selectAllTitleKeywords(dialog, R.id.title_keyword_jpn_group);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ListUrlBuilder builder = scene.opened.getArgs().getParcelable(GalleryListScene.KEY_LIST_URL_BUILDER);
        assertEquals(info.titleJpn, builder.getKeyword());
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void titleKeywordDialogKeepsChipsCompactAndLongTitlesScrollable() throws Exception {
        RuntimeEnvironment.setQualifiers("zh-rCN-w360dp-h640dp-mdpi");
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.title = "(C104) [Circle (Alice-Smith)] A story! [Chinese]";
        info.titleJpn = "(C104) [サークル (作家)] 日本語タイトル！ 第1話";
        for (boolean dark : new boolean[]{false, true}) {
            scene.themeContext = new ContextThemeWrapper(context, dark ? R.style.AppTheme_Dark : R.style.AppTheme);
            AlertDialog dialog = openTitleKeywordDialog();
            selectAllTitleKeywords(dialog, R.id.title_keyword_jpn_group);
            ChipGroup primary = dialog.findViewById(R.id.title_keyword_group);
            for (int i = 3; i <= 10; i++) primary.check(primary.getChildAt(i).getId());
            saveTitleKeywordPreview(dialog, dark ? "dark" : "light", 360, 600);
            assertTrue(primary.getChildAt(0).getWidth() < 40);
            assertTrue(primary.getChildAt(0).getHeight() < 40);
            dialog.dismiss();
        }
        info.title = info.title.repeat(12);
        info.titleJpn = info.titleJpn.repeat(12);
        AlertDialog dialog = openTitleKeywordDialog();
        saveTitleKeywordPreview(dialog, "long-titles", 320, 520);
        android.widget.ScrollView scroll = dialog.findViewById(R.id.title_keyword_scroll);
        assertTrue(scroll.getHeight() > 32);
        assertTrue(scroll.getChildAt(0).getHeight() > scroll.getHeight());
        android.graphics.Rect visible = new android.graphics.Rect();
        assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).getGlobalVisibleRect(visible));
        scroll.fullScroll(View.FOCUS_DOWN);
        selectAllTitleKeywords(dialog, R.id.title_keyword_jpn_group);
        assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
        dialog.dismiss();
    }

    private AlertDialog openTitleKeywordDialog() {
        ReflectionHelpers.callInstanceMethod(scene, "showTitleKeywordSearchDialog");
        ShadowLooper.idleMainLooper();
        return (AlertDialog) ShadowDialog.getLatestDialog();
    }

    private void selectAllTitleKeywords(AlertDialog dialog, int groupId) {
        ChipGroup group = dialog.findViewById(groupId);
        for (int i = 0; i < group.getChildCount(); i++) group.check(group.getChildAt(i).getId());
    }

    private void saveTitleKeywordPreview(AlertDialog dialog, String name, int width, int maxHeight)
            throws Exception {
        ShadowLooper.idleMainLooper();
        View decor = dialog.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST));
        decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(
                decor.getWidth(), decor.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        decor.draw(new android.graphics.Canvas(bitmap));
        File directory = new File("build/title-keyword-previews");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(new File(directory, name + ".png"))) {
            assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output));
        }
        bitmap.recycle();
    }

    @Test public void ratingDialogOpensImmediatelyAndSubmissionReusesPendingHtmlRequest() {
        bindPendingHeader();
        ReflectionHelpers.callInstanceMethod(scene, "refreshDetail");
        scene.onClick(content.findViewById(R.id.rating_group));
        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        assertTrue(dialog.isShowing());
        assertNotNull(dialog.findViewById(R.id.rating_view));
        ((com.hippo.ehviewer.widget.GalleryRatingBar) dialog.findViewById(R.id.rating_view)).setRating(4f);
        assertEquals(1, requests.size());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(1, requests.size());
        assertEquals(1, ((java.util.Map<?, ?>) ReflectionHelpers.getField(scene, "mPendingDetailActions")).size());
        GalleryDetail detail = online();
        detail.apiUid = 99;
        detail.apiKey = "key";
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        scene.onGetGalleryDetailSuccess(detail);
        assertEquals(2, requests.size());
        assertEquals(EhClient.METHOD_GET_RATE_GALLERY, requests.get(1).getMethod());
        assertEquals(99L, requests.get(1).getArgs()[0]);
        assertEquals("key", requests.get(1).getArgs()[1]);
        assertEquals(4f, requests.get(1).getArgs()[4]);
        assertTrue(((java.util.Map<?, ?>) ReflectionHelpers.getField(scene, "mPendingDetailActions")).isEmpty());
    }

    @Test public void torrentClickLoadsOnlyTorrentEndpointBeforeHtml() {
        bindPendingHeader();
        TorrentDownloadController controller = new TorrentDownloadController(new TorrentDownloadController.Host() {
            @Override public Context getEHContext() { return context; }
            @Override public boolean isHostActive() { return true; }
            @Override public void retryTorrentDownload() {}
        }, 123, "token");
        ReflectionHelpers.setField(scene, "torrentDownloadController", controller);
        scene.onClick(content.findViewById(R.id.torrent));
        assertTrue(ShadowDialog.getLatestDialog().isShowing());
        assertEquals(1, requests.size());
        EhRequest request = requests.get(0);
        assertEquals(EhClient.METHOD_GET_TORRENT_LIST, request.getMethod());
        assertTrue(request.getArgs()[0].toString().endsWith("gallerytorrents.php?gid=123&t=token"));
        assertEquals(123L, request.getArgs()[1]);
        assertEquals("token", request.getArgs()[2]);
        android.app.Dialog dialog = ShadowDialog.getLatestDialog();
        scene.onClick(content.findViewById(R.id.torrent));
        assertSame(dialog, ShadowDialog.getLatestDialog());
        assertEquals(1, requests.size());
        controller.release();
        ShadowLooper.idleMainLooper();
        assertFalse(dialog.isShowing());
        assertTrue(request.isCancelled());
    }

    @Test public void htmlFailureDropsPendingActionsAndDoesNotSubmitRating() {
        bindPendingHeader();
        ReflectionHelpers.callInstanceMethod(scene, "submitRating", ReflectionHelpers.ClassParameter.from(float.class, 4f));
        assertEquals(1, requests.size());
        fail("Offline");
        assertTrue(((java.util.Map<?, ?>) ReflectionHelpers.getField(scene, "mPendingDetailActions")).isEmpty());
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        scene.onGetGalleryDetailSuccess(online());
        assertEquals(1, requests.size());
    }

    @Test public void completedEarlyFavoriteChangeSurvivesOlderHtmlResponse() {
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.favoriteSlot = 2;
        info.favoriteName = "My favorites";
        ReflectionHelpers.callInstanceMethod(scene, "onModifyFavoritesSuccess",
                ReflectionHelpers.ClassParameter.from(GalleryInfo.class, info));
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        GalleryDetail detail = online();
        scene.onGetGalleryDetailSuccess(detail);
        assertTrue(detail.isFavorited);
        assertEquals(2, detail.favoriteSlot);
        assertEquals("My favorites", text(R.id.heart));
        assertEquals(View.VISIBLE, content.findViewById(R.id.heart).getVisibility());
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void detailSuccessFillsRatingCountAndKeepsActionsEnabled() {
        bindPendingHeader();
        assertTrue(content.findViewById(R.id.info).isEnabled());
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        GalleryDetail detail = online();
        detail.rating = 4.5f;
        detail.ratingCount = 123;
        scene.onGetGalleryDetailSuccess(detail);
        assertEquals("Online title", text(R.id.title));
        assertTrue(text(R.id.rating_text).contains("123"));
        assertTrue(content.findViewById(R.id.info).isEnabled());
        assertTrue(content.findViewById(R.id.rating_group).isEnabled());
        assertEquals(View.VISIBLE, content.findViewById(R.id.detail_body).getVisibility());
        assertEquals(View.GONE, sceneView.findViewById(R.id.progress).getVisibility());

        View ratingGroup = content.findViewById(R.id.rating_group);
        TextView ratingText = content.findViewById(R.id.rating_text);
        ratingText.setText("Exceptional rating with a very long description (4.50, 2147483647)".repeat(3));
        float density = context.getResources().getDisplayMetrics().density;
        for (int widthDp : new int[]{280, 320, 360, 600}) {
            int width = Math.round(widthDp * density);
            ratingGroup.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            ratingGroup.layout(0, 0, ratingGroup.getMeasuredWidth(), ratingGroup.getMeasuredHeight());
            assertTrue(ratingGroup.getWidth() <= width);
            assertTrue(ratingText.getWidth() > 0);
            assertTrue("screen=" + width + ", group=" + ratingGroup.getWidth()
                            + ", text=" + ratingText.getLeft() + ".." + ratingText.getRight(),
                    ratingText.getRight() <= ratingGroup.getWidth() - ratingGroup.getPaddingRight());
            assertTrue("screen=" + width + ", text width=" + ratingText.getWidth(),
                    ratingText.getLayout().getEllipsisCount(0) > 0);
        }
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void ratingStarsKeepTheirPositionWhenRatingTextChanges() {
        View ratingGroup = content.findViewById(R.id.rating_group);
        View actions = (View) ratingGroup.getParent();
        View rating = content.findViewById(R.id.rating);
        View stars = (View) rating.getParent();
        TextView ratingText = content.findViewById(R.id.rating_text);
        GalleryInfo summary = source();
        summary.rating = 4.5f;
        ReflectionHelpers.setField(scene, "mGalleryInfo", summary);
        bindPendingHeader();
        CharSequence pending = ratingText.getText();
        List<CharSequence> labels = new ArrayList<>();
        labels.add("");
        labels.add(pending);
        for (int count : new int[]{1, 123, Integer.MAX_VALUE}) {
            labels.add(ReflectionHelpers.callInstanceMethod(scene, "getAllRatingText",
                    ReflectionHelpers.ClassParameter.from(float.class, 4.5f),
                    ReflectionHelpers.ClassParameter.from(int.class, count)));
        }
        labels.add("Exceptional rating with a very long description (4.50, 2147483647)".repeat(3));
        float density = context.getResources().getDisplayMetrics().density;
        for (int widthDp : new int[]{280, 320, 360, 600}) {
            int width = Math.round(widthDp * density);
            Integer initialLeft = null;
            Integer initialTop = null;
            for (CharSequence label : labels) {
                ratingText.setText(label);
                actions.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                actions.layout(0, 0, actions.getMeasuredWidth(), actions.getMeasuredHeight());
                int left = ratingGroup.getLeft() + stars.getLeft() + rating.getLeft();
                int top = ratingGroup.getTop() + stars.getTop() + rating.getTop();
                if (initialLeft == null) {
                    initialLeft = left;
                    initialTop = top;
                }
                assertEquals("Star horizontal position at " + widthDp + "dp: " + label,
                        initialLeft.intValue(), left);
                assertEquals("Star vertical position at " + widthDp + "dp: " + label,
                        initialTop.intValue(), top);
            }
        }
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void pendingAndLoadedRatingTextKeepTheirStartPosition() {
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        TextView ratingText = content.findViewById(R.id.rating_text);
        View actions = content.findViewById(R.id.actions);
        float density = context.getResources().getDisplayMetrics().density;
        for (int widthDp : new int[]{600, 360, 320, 280}) {
            GalleryInfo summary = source();
            summary.rating = 4.5f;
            ReflectionHelpers.setField(scene, "mGalleryInfo", summary);
            ReflectionHelpers.setField(scene, "mGalleryDetail", null);
            bindPendingHeader();
            int width = Math.round(widthDp * density);
            actions.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            actions.layout(0, 0, width, actions.getMeasuredHeight());
            float pendingTextStart = ratingText.getLeft() + ratingText.getTotalPaddingLeft()
                    + ratingText.getLayout().getLineLeft(0);
            assertEquals("Pending rating text start at " + widthDp + "dp",
                    ratingText.getLeft() + ratingText.getTotalPaddingLeft(), pendingTextStart, 1f);
            int pendingBaseline = ratingText.getTop() + ratingText.getBaseline();

            for (int count : new int[]{1, 123, 9999}) {
                GalleryDetail detail = online();
                detail.rating = summary.rating;
                detail.ratingCount = count;
                scene.onGetGalleryDetailSuccess(detail);
                actions.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                actions.layout(0, 0, width, actions.getMeasuredHeight());
                assertEquals("Loaded rating text start at " + widthDp + "dp, count=" + count, pendingTextStart,
                        ratingText.getLeft() + ratingText.getTotalPaddingLeft()
                                + ratingText.getLayout().getLineLeft(0), 1f);
                assertEquals("Rating text baseline at " + widthDp + "dp, count=" + count, pendingBaseline,
                        ratingText.getTop() + ratingText.getBaseline());
            }
        }
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void longKnownRatingReservesFourDigitsAndOnlyOverflowingRealCountsCompressFurther() {
        android.content.res.Configuration configuration =
                new android.content.res.Configuration(context.getResources().getConfiguration());
        configuration.setLocale(java.util.Locale.SIMPLIFIED_CHINESE);
        scene.themeContext = new ContextThemeWrapper(context.createConfigurationContext(configuration), R.style.AppTheme);
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        GalleryInfo summary = source();
        summary.rating = 4.97f;
        ReflectionHelpers.setField(scene, "mGalleryInfo", summary);
        TextView text = content.findViewById(R.id.rating_text);
        View actions = content.findViewById(R.id.actions);
        View stars = (View) content.findViewById(R.id.rating).getParent();
        View row = content.findViewById(R.id.rating_group);
        int width = Math.round(400 * context.getResources().getDisplayMetrics().density);
        bindPendingHeader();
        actions.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        actions.layout(0, 0, width, actions.getMeasuredHeight());
        assertTrue(visibleText(R.id.rating_text).startsWith("根本把持不住 (4.97,"));
        int pendingStart = text.getLeft();
        int pendingStarStart = stars.getLeft();
        int pendingSpacing = stars.getLeft() + (text.getLeft() - stars.getRight()) + row.getPaddingEnd();
        assertTrue(pendingSpacing < Math.round(78 * context.getResources().getDisplayMetrics().density));
        for (int count : new int[]{1, 1234, 9999}) {
            GalleryDetail detail = online();
            detail.rating = summary.rating;
            detail.ratingCount = count;
            scene.onGetGalleryDetailSuccess(detail);
            actions.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            actions.layout(0, 0, width, actions.getMeasuredHeight());
            assertEquals(pendingStart, text.getLeft());
            assertEquals(pendingStarStart, stars.getLeft());
            assertEquals(0, text.getLayout().getEllipsisCount(0));
        }
        GalleryDetail detail = online();
        detail.rating = summary.rating;
        detail.ratingCount = 88888;
        scene.onGetGalleryDetailSuccess(detail);
        actions.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        actions.layout(0, 0, width, actions.getMeasuredHeight());
        int loadedSpacing = stars.getLeft() + (text.getLeft() - stars.getRight()) + row.getPaddingEnd();
        assertTrue(loadedSpacing < pendingSpacing);
        assertEquals(0, text.getLayout().getEllipsisCount(0));
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void localizedRatingsStayWithinTheInsetRow() {
        for (String language : new String[]{"en", "zh-CN", "zh-TW", "zh-HK", "ja", "ko", "fr", "de", "es", "th"}) {
            android.content.res.Configuration configuration =
                    new android.content.res.Configuration(context.getResources().getConfiguration());
            configuration.setLocale(java.util.Locale.forLanguageTag(language));
            scene.themeContext = new ContextThemeWrapper(context.createConfigurationContext(configuration), R.style.AppTheme);
            View actions = LayoutInflater.from(scene.themeContext).inflate(R.layout.gallery_detail_actions, null);
            View ratingGroup = actions.findViewById(R.id.rating_group);
            com.hippo.ripple.Ripple.addRipple(ratingGroup, false);
            TextView ratingText = actions.findViewById(R.id.rating_text);
            View stars = (View) actions.findViewById(R.id.rating).getParent();
            float density = scene.themeContext.getResources().getDisplayMetrics().density;
            for (int widthDp : new int[]{280, 320, 360, 600}) {
                int width = Math.round(widthDp * density);
                for (int score = 0; score <= 10; score++) {
                    ratingText.setText(ReflectionHelpers.<String>callInstanceMethod(scene, "getAllRatingText",
                            ReflectionHelpers.ClassParameter.from(float.class, score / 2f),
                            ReflectionHelpers.ClassParameter.from(int.class, Integer.MAX_VALUE)));
                    actions.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                    actions.layout(0, 0, width, actions.getMeasuredHeight());
                    String message = language + ", " + widthDp + "dp, rating " + score / 2f;
                    assertEquals(message, Math.round(40 * density), stars.getLeft());
                    assertTrue(message, ratingText.getWidth() > 0);
                    assertTrue(message, ratingText.getLeft() >= stars.getRight());
                    assertTrue(message, ratingText.getRight() <= ratingGroup.getWidth() - ratingGroup.getPaddingRight());
                    assertTrue(message, ratingText.getLayout().getLineLeft(0) >= 0);
                    assertTrue(message, ratingText.getLayout().getLineRight(0) <= ratingText.getWidth());
                    assertEquals(message, 0f, ratingText.getLayout().getLineLeft(0), 1f);
                }
            }
        }
    }

    @Test public void refreshingKeepsKnownSummaryVisible() {
        bindPendingHeader();
        ReflectionHelpers.callInstanceMethod(scene, "refreshDetail");
        assertEquals(1, requests.size());
        assertEquals(View.VISIBLE, content.getVisibility());
        assertEquals(View.VISIBLE, content.findViewById(R.id.header).getVisibility());
        assertEquals("Saved title", text(R.id.title));
    }

    @Test public void refreshingFullDetailKeepsBodyAndScrollPositionEvenWhenRequestFails() {
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        GalleryDetail detail = online();
        scene.onGetGalleryDetailSuccess(detail);
        View body = content.findViewById(R.id.detail_body);
        ViewGroup.LayoutParams params = body.getLayoutParams();
        params.height = 2000;
        body.setLayoutParams(params);
        sceneView.measure(View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY));
        sceneView.layout(0, 0, 800, 600);
        android.widget.ScrollView scroll = sceneView.findViewById(R.id.scroll_view);
        scroll.scrollTo(0, 900);
        int previousScroll = scroll.getScrollY();
        assertTrue(previousScroll > 0);

        ReflectionHelpers.callInstanceMethod(scene, "refreshDetail");
        assertEquals(1, requests.size());
        assertEquals(View.VISIBLE, body.getVisibility());
        advanceMillis(174);
        View indicator = sceneView.findViewById(R.id.progress).findViewById(R.id.detail_loading_indicator);
        assertEquals(View.INVISIBLE, indicator.getVisibility());
        advanceMillis(1);
        assertEquals(View.VISIBLE, indicator.getVisibility());
        fail("Refresh failed");
        assertSame(detail, ReflectionHelpers.getField(scene, "mGalleryDetail"));
        assertFalse(ReflectionHelpers.<Boolean>getField(scene, "mOffline"));
        assertEquals(View.VISIBLE, body.getVisibility());
        assertEquals(previousScroll, scroll.getScrollY());
        assertEquals(View.GONE, sceneView.findViewById(R.id.progress).getVisibility());
        assertEquals("Online title", text(R.id.title));
    }

    @Test public void successfulRefreshRestoresNormalStateAndCancelsDelayedIndicator() {
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        scene.onGetGalleryDetailSuccess(online());
        ReflectionHelpers.callInstanceMethod(scene, "refreshDetail");
        GalleryDetail updated = online();
        updated.title = "Refreshed title";
        scene.onGetGalleryDetailSuccess(updated);
        advanceMillis(500);
        assertEquals("Refreshed title", text(R.id.title));
        assertEquals(View.VISIBLE, content.findViewById(R.id.detail_body).getVisibility());
        assertEquals(View.GONE, sceneView.findViewById(R.id.progress).getVisibility());
        assertEquals(View.INVISIBLE, sceneView.findViewById(R.id.progress)
                .findViewById(R.id.detail_loading_indicator).getVisibility());
    }

    @Test public void detailRendersBeforeDownloadMetadataIsPersistedAndKeepsCurrentDownloadState() {
        DownloadInfo downloaded = addKnownDownload(123, 100L, DownloadInfo.STATE_DOWNLOAD);
        EhDB.putDownloadInfo(downloaded);
        ReflectionHelpers.setField(scene, "mDownloadInfo", downloaded);
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        GalleryDetail detail = online();
        detail.thumb = "https://example.invalid/updated-cover";
        scene.onGetGalleryDetailSuccess(detail);
        assertEquals("Online title", text(R.id.title));
        assertEquals(View.VISIBLE, content.findViewById(R.id.detail_body).getVisibility());
        assertEquals(detail.thumb, downloaded.thumb);
        assertEquals(Long.valueOf(123), downloaded.firstGid);
        try (Cursor row = database.rawQuery("SELECT THUMB, FIRST_GID FROM DOWNLOADS WHERE GID=123", null)) {
            assertTrue(row.moveToFirst());
            assertEquals("https://example.invalid/cover.jpg", row.getString(0));
            assertEquals(100L, row.getLong(1));
        }
        downloaded.state = DownloadInfo.STATE_FINISH;
        EhDB.putDownloadInfo(downloaded);
        executor.runAll();
        try (Cursor row = database.rawQuery("SELECT THUMB, FIRST_GID, STATE FROM DOWNLOADS WHERE GID=123", null)) {
            assertTrue(row.moveToFirst());
            assertEquals(detail.thumb, row.getString(0));
            assertEquals(123L, row.getLong(1));
            assertEquals(DownloadInfo.STATE_FINISH, row.getInt(2));
        }
    }

    @Test public void queuedMetadataSavesCannotRestoreOlderMetadataOrDeletedDownloads() {
        DownloadInfo downloaded = addKnownDownload(123, 100L, DownloadInfo.STATE_FINISH);
        EhDB.putDownloadInfo(downloaded);
        GalleryDetail first = online();
        first.thumb = "first-cover";
        manager.updateGalleryMetadata(first);
        GalleryDetail latest = online();
        latest.thumb = "latest-cover";
        manager.updateGalleryMetadata(latest);
        java.util.Collections.reverse(executor.queue);
        executor.runAll();
        try (Cursor row = database.rawQuery("SELECT THUMB FROM DOWNLOADS WHERE GID=123", null)) {
            assertTrue(row.moveToFirst());
            assertEquals("latest-cover", row.getString(0));
        }
        first.thumb = "deleted-cover";
        manager.updateGalleryMetadata(first);
        EhDB.removeDownloadInfo(123);
        executor.runAll();
        try (Cursor row = database.rawQuery("SELECT GID FROM DOWNLOADS WHERE GID=123", null)) {
            assertFalse(row.moveToFirst());
        }
    }

    @Test public void queuedMetadataDoesNotOverwriteReplacementDownload() {
        DownloadInfo old = addKnownDownload(123, 100L, DownloadInfo.STATE_FINISH);
        EhDB.putDownloadInfo(old);
        GalleryDetail detail = online();
        detail.thumb = "old-task-cover";
        manager.updateGalleryMetadata(detail);
        ReflectionHelpers.callInstanceMethod(manager, "removeFromAllDownloads",
                ReflectionHelpers.ClassParameter.from(DownloadInfo.class, old));
        EhDB.removeDownloadInfo(123);
        DownloadInfo replacement = addKnownDownload(123, 456L, DownloadInfo.STATE_NONE);
        replacement.thumb = "replacement-cover";
        EhDB.putDownloadInfo(replacement);
        executor.runAll();
        try (Cursor row = database.rawQuery("SELECT THUMB, FIRST_GID FROM DOWNLOADS WHERE GID=123", null)) {
            assertTrue(row.moveToFirst());
            assertEquals("replacement-cover", row.getString(0));
            assertEquals(456L, row.getLong(1));
        }
    }

    @Test public void offlineFallbackRestoresInformationActionAfterPartialHeader() {
        bindPendingHeader();
        assertTrue(content.findViewById(R.id.info).isEnabled());
        fail("Offline");
        assertTrue(content.findViewById(R.id.info).isEnabled());
        assertEquals(View.VISIBLE, content.findViewById(R.id.detail_body).getVisibility());
    }

    @Test public void uploadTimePreferenceAppliesToOnlineAndOfflineDetailsWithoutMutatingSource() {
        java.util.TimeZone previous = java.util.TimeZone.getDefault();
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Shanghai"));
            GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
            info.posted = "2026-01-01 16:00";
            fail("Offline");
            assertEquals("2026-01-02 00:00", text(R.id.posted));
            assertEquals("2026-01-01 16:00", info.posted);
            Settings.putBoolean(Settings.KEY_USE_LOCAL_TIMEZONE, false);
            ReflectionHelpers.callInstanceMethod(scene, "bindOfflineDetail");
            assertEquals("2026-01-01 16:00", text(R.id.posted));

            GalleryDetail detail = online();
            detail.posted = "2026-01-01 16:00";
            ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
            Settings.putBoolean(Settings.KEY_USE_LOCAL_TIMEZONE, true);
            scene.onGetGalleryDetailSuccess(detail);
            assertEquals("2026-01-02 00:00", text(R.id.posted));
            assertEquals("2026-01-01 16:00", detail.posted);
            Settings.putBoolean(Settings.KEY_USE_LOCAL_TIMEZONE, false);
            scene.onGetGalleryDetailSuccess(detail);
            assertEquals("2026-01-01 16:00", text(R.id.posted));
        } finally {
            java.util.TimeZone.setDefault(previous);
        }
    }

    @Test public void failureShowsLocalContentErrorAndArtistSimilarActions() {
        Settings.setShowGalleryComment(false);
        Settings.setShowGalleryRating(false);
        fail("Gallery removed");
        assertEquals("Saved title", text(R.id.title));
        assertEquals(context.getString(R.string.refresh), text(R.id.download));
        assertEquals(context.getString(R.string.offline_gallery_notice) + "\n\nGallery removed", text(R.id.offline_notice));
        assertEquals(context.getString(R.string.offline_gallery_refresh), text(R.id.comments_text));
        for (int id : new int[]{R.id.artist, R.id.similar, R.id.comments, R.id.offline_notice}) assertEquals(View.VISIBLE, content.findViewById(id).getVisibility());
        assertEquals(View.INVISIBLE, content.findViewById(R.id.rating_group).getVisibility());
        assertFalse(content.findViewById(R.id.rating_group).isEnabled());
        for (int id : new int[]{R.id.heart_group, R.id.share, R.id.torrent, R.id.archiver, R.id.h_h, R.id.search_cover,
                R.id.favoredTimes, R.id.update_action_card}) assertEquals(View.GONE, content.findViewById(id).getVisibility());
        assertFalse(imageNetworkLoads.isEmpty());
        assertFalse(imageNetworkLoads.contains(true));
        assertNull(ReflectionHelpers.getField(scene, "mGalleryDetail"));
        assertTrue(requests.isEmpty());
    }

    @Test public void tappingOfflineNoticeCopiesTheError() {
        fail("Gallery removed");
        View notice = content.findViewById(R.id.offline_notice);
        assertTrue(notice.isClickable());
        EhApplication previous = EhApplication.getInstance();
        // ClipboardUtil reaches the clipboard through the application instance.
        ReflectionHelpers.setStaticField(EhApplication.class, "instance", RuntimeEnvironment.getApplication());
        try {
            scene.onClick(notice);
        } finally {
            ReflectionHelpers.setStaticField(EhApplication.class, "instance", previous);
        }
        android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                context.getSystemService(Context.CLIPBOARD_SERVICE);
        assertEquals("Gallery removed", clipboard.getPrimaryClip().getItemAt(0).getText().toString());
    }

    @Test public void offlineNoticeAppearsBetweenSavedRatingAndTags() {
        GalleryInfo info = ReflectionHelpers.getField(scene, "mGalleryInfo");
        info.rating = 4.5f;
        fail("Offline");

        ViewGroup sections = (ViewGroup) content;
        View notice = content.findViewById(R.id.offline_notice);
        int noticeIndex = sections.indexOfChild(notice);
        assertSame(content.findViewById(R.id.actions), sections.getChildAt(noticeIndex - 1));
        assertSame(content.findViewById(R.id.tags), sections.getChildAt(noticeIndex + 1));
        assertEquals(View.VISIBLE, notice.getVisibility());
        View ratingGroup = content.findViewById(R.id.rating_group);
        RatingBar stars = content.findViewById(R.id.rating);
        assertEquals(View.VISIBLE, ratingGroup.getVisibility());
        assertEquals(View.VISIBLE, stars.getVisibility());
        assertEquals(4.5f, stars.getRating(), 0f);
        assertEquals(context.getString(R.string.rating_text_without_count,
                context.getString(R.string.rating9), info.rating), text(R.id.rating_text));
        assertFalse(ratingGroup.isEnabled());
    }

    @Test public void downloadAndLongPressRefreshOnceWithoutDeletingLocalDownload() {
        fail("Offline");
        ReflectionHelpers.callInstanceMethod(scene, "onDownload");
        assertTrue(scene.onLongClick(content.findViewById(R.id.download)));
        scene.onClick(content.findViewById(R.id.comments));
        assertEquals(1, requests.size());
        assertEquals(EhClient.METHOD_GET_GALLERY_DETAIL, requests.get(0).getMethod());
        assertTrue(requests.get(0).getArgs()[0].toString().contains("123/token"));
        assertFalse(content.findViewById(R.id.download).isEnabled());
        ((EhApplication) RuntimeEnvironment.getApplication()).removeGlobalStuff(requests.get(0).getCallback());
        fail("Another error");
        assertTrue(content.findViewById(R.id.download).isEnabled());
        assertEquals(context.getString(R.string.offline_gallery_notice) + "\n\nAnother error", text(R.id.offline_notice));
    }

    @Test public void removeRecordButtonKeepsLocalFilesRegardlessOfOldPreference() throws Exception {
        File directory = prepareDownloadedGallery();
        Settings.putRemoveImageFiles(true);
        scene.onClick(content.findViewById(R.id.download));
        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNull(dialog.findViewById(R.id.checkbox));
        View recordButton = dialog.findViewById(R.id.download_remove_record);
        LinearLayout buttons = (LinearLayout) recordButton.getParent();
        assertEquals(LinearLayout.VERTICAL, buttons.getOrientation());
        assertEquals(3, buttons.getChildCount());
        assertEquals(R.id.download_redownload, buttons.getChildAt(1).getId());
        assertEquals(R.id.download_remove_files, buttons.getChildAt(2).getId());
        recordButton.performClick();
        ShadowLooper.idleMainLooper();
        assertFalse(manager.containDownloadInfo(123));
        assertTrue(new File(directory, "001.jpg").exists());
        assertEquals(directory.getName(), EhDB.getDownloadDirname(123));
        assertTrue(Settings.getRemoveImageFiles());
    }

    @Test public void removeFilesButtonDeletesRecordAndLocalFiles() throws Exception {
        File directory = prepareDownloadedGallery();
        Settings.putRemoveImageFiles(false);
        scene.onClick(content.findViewById(R.id.download));
        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        dialog.findViewById(R.id.download_remove_files).performClick();
        ShadowLooper.idleMainLooper();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (directory.exists() && System.nanoTime() < deadline) {
            ShadowLooper.idleMainLooper();
            Thread.sleep(10);
        }
        assertFalse(manager.containDownloadInfo(123));
        assertFalse(directory.exists());
        assertNull(EhDB.getDownloadDirname(123));
        assertFalse(Settings.getRemoveImageFiles());
    }

    @Test public void dismissingDownloadedDeleteDialogKeepsRecordFilesAndPreference() throws Exception {
        File directory = prepareDownloadedGallery();
        Settings.putRemoveImageFiles(false);
        scene.onClick(content.findViewById(R.id.download));
        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        dialog.cancel();
        ShadowLooper.idleMainLooper();
        assertTrue(manager.containDownloadInfo(123));
        assertTrue(new File(directory, "001.jpg").exists());
        assertEquals(directory.getName(), EhDB.getDownloadDirname(123));
        assertFalse(Settings.getRemoveImageFiles());
    }

    @Test public void redownloadRemovesRecordThenQueuesGalleryWithOriginalLabelAndKeepsFiles() throws Exception {
        File directory = prepareDownloadedGallery();
        DownloadInfo original = manager.getDownloadInfo(123);
        manager.addLabel("saved-label");
        manager.changeLabel(List.of(original), "saved-label");
        scene.onClick(content.findViewById(R.id.download));
        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        dialog.findViewById(R.id.download_redownload).performClick();
        assertFalse(manager.containDownloadInfo(123));
        assertTrue(new File(directory, "001.jpg").exists());
        assertEquals(directory.getName(), EhDB.getDownloadDirname(123));
        Intent intent = org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication())
                .getNextStartedService();
        assertNotNull(intent);
        assertEquals(DownloadService.ACTION_START, intent.getAction());
        assertEquals(DownloadService.class.getName(), intent.getComponent().getClassName());
        assertEquals("saved-label", intent.getStringExtra(DownloadService.KEY_LABEL));
        GalleryInfo gallery = intent.getParcelableExtra(DownloadService.KEY_GALLERY_INFO);
        assertEquals(123, gallery.gid);
        assertEquals(original.token, gallery.token);
    }

    @Test public void batchRedownloadSnapshotsSelectionAndPreservesEachLabel() {
        DownloadInfo first = addKnownDownload(123, null, DownloadInfo.STATE_FINISH);
        DownloadInfo second = addKnownDownload(456, null, DownloadInfo.STATE_NONE);
        manager.addLabel("first-label");
        manager.addLabel("second-label");
        manager.changeLabel(List.of(first), "first-label");
        manager.changeLabel(List.of(second), "second-label");
        List<DownloadInfo> selected = new ArrayList<>(List.of(first, second));
        DownloadRemovalDialog.show(context, selected, manager, selected::clear);
        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        dialog.findViewById(R.id.download_redownload).performClick();
        assertTrue(selected.isEmpty());
        assertFalse(manager.containDownloadInfo(123));
        assertFalse(manager.containDownloadInfo(456));
        for (DownloadInfo expected : List.of(first, second)) {
            Intent intent = org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication())
                    .getNextStartedService();
            assertNotNull(intent);
            GalleryInfo gallery = intent.getParcelableExtra(DownloadService.KEY_GALLERY_INFO);
            assertEquals(expected.gid, gallery.gid);
            assertEquals(expected.label, intent.getStringExtra(DownloadService.KEY_LABEL));
        }
    }

    @Test public void importedGalleryOnlyAllowsRemovingRecord() {
        DownloadInfo imported = addKnownDownload(123, null, DownloadInfo.STATE_FINISH);
        imported.archiveUri = "content://test/local-gallery";
        DownloadRemovalDialog.show(context, imported, manager);
        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        assertFalse(dialog.findViewById(R.id.download_redownload).isEnabled());
        assertFalse(dialog.findViewById(R.id.download_remove_files).isEnabled());
        dialog.findViewById(R.id.download_remove_record).performClick();
        assertFalse(manager.containDownloadInfo(123));
    }

    private File prepareDownloadedGallery() throws Exception {
        ReflectionHelpers.setStaticField(Settings.class, "sContext", context);
        File root = temporaryFolder.newFolder("downloads");
        Settings.putDownloadLocation(UniFile.fromFile(root));
        File directory = new File(root, "123-saved");
        assertTrue(directory.mkdir());
        Files.write(new File(directory, "001.jpg").toPath(), new byte[]{1});
        EhDB.putDownloadDirname(123, directory.getName());
        addKnownDownload(123, null, DownloadInfo.STATE_FINISH);
        ReflectionHelpers.setField(scene, "mDownloadState", DownloadInfo.STATE_FINISH);
        ReflectionHelpers.callInstanceMethod(scene, "updateDownloadText");
        assertEquals(context.getString(R.string.download_state_downloaded), text(R.id.download));
        return directory;
    }

    @Test public void onlineSuccessRestoresActionsAndRejectsQueuedOfflineResult() {
        fail("Offline");
        scene.onGetGalleryDetailFailure(new EhException("Stale failure"));
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", null);
        scene.onGetGalleryDetailSuccess(online());
        executor.runAll();
        ShadowLooper.idleMainLooper();
        assertFalse(ReflectionHelpers.<Boolean>getField(scene, "mOffline"));
        assertEquals("Online title", text(R.id.title));
        assertEquals(View.VISIBLE, content.findViewById(R.id.share).getVisibility());
        assertEquals(View.VISIBLE, content.findViewById(R.id.rating).getVisibility());
        assertEquals(View.GONE, content.findViewById(R.id.offline_notice).getVisibility());
        assertTrue(content.findViewById(R.id.rating_group).isEnabled());
        assertEquals(context.getString(R.string.download), text(R.id.download));
    }

    @Test public void offlineStatusErrorAndTokenSurviveSavedState() {
        fail("Gallery removed");
        ReflectionHelpers.setField(scene, "mToken", "original-token");
        Bundle saved = new Bundle();
        scene.onSaveInstanceState(saved);
        TestScene restored = new TestScene(context);
        ReflectionHelpers.callInstanceMethod(restored, "onRestore", ReflectionHelpers.ClassParameter.from(Bundle.class, saved));
        assertTrue(ReflectionHelpers.<Boolean>getField(restored, "mOffline"));
        assertEquals("Gallery removed", ReflectionHelpers.getField(restored, "mOfflineError"));
        assertEquals("original-token", ReflectionHelpers.getField(restored, "mToken"));
    }

    @Test public void noLocalInformationKeepsTheOriginalFailureView() {
        GalleryInfo empty = new GalleryInfo();
        empty.gid = 123;
        empty.token = "token";
        ReflectionHelpers.setField(scene, "mGalleryInfo", empty);
        fail("Original error");
        assertFalse(ReflectionHelpers.<Boolean>getField(scene, "mOffline"));
        assertEquals("Original error", ((TextView) ReflectionHelpers.getField(scene, "mTip")).getText().toString());
        assertEquals(3, ReflectionHelpers.<Integer>getField(scene, "mState").intValue());
    }

    @Test public void offlineInformationOmitsUnavailableWebsiteCounters() {
        GalleryInfoScene infoScene = new GalleryInfoScene();
        ReflectionHelpers.setField(infoScene, "mThemeContext", context);
        ReflectionHelpers.setField(infoScene, "mKeys", new ArrayList<String>());
        ReflectionHelpers.setField(infoScene, "mValues", new ArrayList<String>());
        Bundle args = new Bundle();
        args.putParcelable(GalleryInfoScene.KEY_GALLERY_DETAIL, OfflineGalleryDetail.read(source(), null, null).info);
        args.putBoolean(GalleryInfoScene.KEY_OFFLINE, true);
        ReflectionHelpers.callInstanceMethod(infoScene, "handlerArgs", ReflectionHelpers.ClassParameter.from(Bundle.class, args));
        List<String> keys = ReflectionHelpers.getField(infoScene, "mKeys");
        assertTrue(keys.contains(context.getString(R.string.key_title)));
        assertTrue(keys.contains(context.getString(R.string.key_title_jpn)));
        assertFalse(keys.contains(context.getString(R.string.key_favorite_count)));
        assertFalse(keys.contains(context.getString(R.string.key_rating_count)));
        assertFalse(keys.contains(context.getString(R.string.key_torrents)));
        assertFalse(keys.contains(context.getString(R.string.key_parent)));
    }

    @Test public void localMenuActionsFollowDownloadStateOnlineAndOffline() {
        ReflectionHelpers.setField(scene, "mOtherActions", new ImageView(context));
        ReflectionHelpers.callInstanceMethod(scene, "ensurePopMenu");
        PopupMenu popup = ReflectionHelpers.getField(scene, "mPopupMenu");
        assertFalse(popup.getMenu().findItem(R.id.action_view_local_gallery_size).isVisible());
        for (boolean offline : new boolean[]{false, true}) {
            ReflectionHelpers.setField(scene, "mOffline", offline);
            for (int state : new int[]{DownloadInfo.STATE_FINISH, DownloadInfo.STATE_NONE,
                    DownloadInfo.STATE_INVALID, DownloadInfo.STATE_WAIT, DownloadInfo.STATE_DOWNLOAD,
                    DownloadInfo.STATE_FAILED, DownloadInfo.STATE_UPDATE, DownloadInfo.GOTO_NEW}) {
                ReflectionHelpers.setField(scene, "mDownloadState", state);
                ReflectionHelpers.callInstanceMethod(scene, "updateDownloadText");
                boolean visible = state == DownloadInfo.STATE_FINISH || state == DownloadInfo.STATE_NONE
                        || state == DownloadInfo.STATE_DOWNLOAD || state == DownloadInfo.STATE_FAILED;
                for (int id : new int[]{R.id.action_open_local_gallery_image,
                        R.id.action_copy_local_gallery_path, R.id.action_view_local_gallery_size,
                        R.id.action_enhance_local_gallery, R.id.action_translate_local_gallery}) {
                    assertEquals("offline=" + offline + ", state=" + state, visible, popup.getMenu().findItem(id).isVisible());
                }
                assertTrue(popup.getMenu().findItem(R.id.action_refresh).isVisible());
                assertTrue(popup.getMenu().findItem(R.id.action_open_in_other_app).isVisible());
            }
        }
    }

    @Test public void localFolderSizeIncludesNestedFilesAndMetadataWithoutRequiringImages() throws Exception {
        File directory = temporaryFolder.newFolder("gallery");
        File nested = new File(directory, "translations");
        assertTrue(nested.mkdir());
        Files.write(new File(directory, ".ehviewer").toPath(), new byte[13]);
        Files.write(new File(nested, "translated.png").toPath(), new byte[1024]);
        Files.write(new File(nested, "empty").toPath(), new byte[0]);
        assertEquals(1037L, calculateSize(directory));
        Files.write(new File(directory, ".ehviewer").toPath(), new byte[26]);
        assertEquals(1050L, calculateSize(directory));
        assertEquals(0L, calculateSize(temporaryFolder.newFolder("empty")));
    }

    @Test public void missingLocalFolderDoesNotReportZeroSize() throws Exception {
        InvocationTargetException error = assertThrows(InvocationTargetException.class,
                () -> calculateSize(new File(temporaryFolder.getRoot(), "missing")));
        assertTrue(error.getCause() instanceof IOException);
    }

    private long calculateSize(File directory) throws Exception {
        Method method = GalleryDetailScene.class.getDeclaredMethod("calculateLocalGallerySize", UniFile.class);
        method.setAccessible(true);
        return (long) method.invoke(null, UniFile.fromFile(directory));
    }

    private DownloadInfo importedFolder(File directory) {
        com.hippo.ehviewer.gallery.LocalFolderGallerySource source =
                com.hippo.ehviewer.gallery.LocalFolderGallerySource.create(android.net.Uri.fromFile(directory), "");
        DownloadInfo info = new DownloadInfo();
        info.gid = source.stableGalleryId();
        info.token = "";
        info.title = "Folder title";
        info.uploader = "Local Folder";
        info.category = com.hippo.ehviewer.client.EhUtils.UNKNOWN;
        info.rating = -1f;
        info.state = DownloadInfo.STATE_FINISH;
        info.time = 1_700_000_000_000L;
        info.pages = info.total = 2;
        info.archiveUri = source.encode();
        ReflectionHelpers.callInstanceMethod(manager, "addToAllDownloads",
                ReflectionHelpers.ClassParameter.from(DownloadInfo.class, info),
                ReflectionHelpers.ClassParameter.from(boolean.class, false));
        return info;
    }

    private File folderWithImages() throws IOException {
        File directory = temporaryFolder.newFolder("imported");
        File nested = new File(directory, "chapter");
        assertTrue(nested.mkdir());
        Files.write(new File(directory, "cover.jpg").toPath(), new byte[100]);
        Files.write(new File(nested, "page.png").toPath(), new byte[200]);
        return directory;
    }

    private boolean readerCanScan(DownloadInfo info) {
        try {
            return !com.hippo.ehviewer.gallery.LocalFolderGalleryScanner.scan(context,
                    com.hippo.ehviewer.gallery.LocalFolderGallerySource.parse(info.archiveUri)).images.isEmpty();
        } catch (com.hippo.ehviewer.gallery.LocalFolderGalleryScanner.ScanException e) {
            return false;
        }
    }

    private void openLocal(DownloadInfo info) {
        for (String field : new String[]{"mActions", "mPreviews", "mRangeDownload", "mWatchLater"}) {
            int id = switch (field) {
                case "mActions" -> R.id.actions;
                case "mPreviews" -> R.id.previews;
                case "mRangeDownload" -> R.id.range_download;
                default -> R.id.watch_later;
            };
            ReflectionHelpers.setField(scene, field, content.findViewById(id));
        }
        Bundle args = new Bundle();
        args.putString(GalleryDetailScene.KEY_ACTION, GalleryDetailScene.ACTION_LOCAL_GALLERY_INFO);
        args.putParcelable(GalleryDetailScene.KEY_GALLERY_INFO, info);
        ReflectionHelpers.callInstanceMethod(scene, "handleArgs", ReflectionHelpers.ClassParameter.from(Bundle.class, args));
        ReflectionHelpers.setField(scene, "mDownloadState", manager.getDownloadState(info.gid));
        ReflectionHelpers.callInstanceMethod(scene, "loadOfflineDetail",
                ReflectionHelpers.ClassParameter.from(Exception.class, null));
        executor.runAll();
        ShadowLooper.idleMainLooper();
    }

    @Test public void importedFolderOpensLocalPageWithoutRequestsHistoryOrPreviews() throws Exception {
        File directory = folderWithImages();
        DownloadInfo info = importedFolder(directory);
        openLocal(info);

        assertTrue(requests.isEmpty());
        assertNull(EhDB.getHistoryInfo(info.gid));
        assertTrue(ReflectionHelpers.<Boolean>getField(scene, "mOffline"));
        assertEquals("Folder title", text(R.id.title));
        // The uploader slot names the download label: the default one here.
        assertEquals(context.getString(R.string.default_download_label_name), text(R.id.uploader));
        assertEquals(context.getString(R.string.imported_folder_category), text(R.id.category));
        // One information row of plain values: import time, progress, size.
        String imported = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                .format(new java.util.Date(info.time));
        assertEquals(imported, text(R.id.language));
        assertEquals("0/2P", text(R.id.pages));
        assertEquals(View.GONE, ((View) content.findViewById(R.id.posted).getParent()).getVisibility());
        assertEquals(View.GONE, content.findViewById(R.id.info_more_indicator).getVisibility());
        assertFalse(content.findViewById(R.id.info).isClickable());
        assertTrue(text(R.id.offline_notice).startsWith(
                context.getString(R.string.local_gallery_notice) + "\n\n"));
        assertTrue(text(R.id.offline_notice).contains(directory.getName()));
        // The action row keeps what works without the website page.
        for (int id : new int[]{R.id.actions, R.id.watch_later, R.id.similar, R.id.artist, R.id.search_cover}) {
            assertEquals(View.VISIBLE, content.findViewById(id).getVisibility());
        }
        for (int id : new int[]{R.id.rating_group, R.id.heart_group, R.id.share, R.id.torrent,
                R.id.archiver, R.id.h_h, R.id.range_download}) {
            assertEquals(View.GONE, content.findViewById(id).getVisibility());
        }
        // The page follows the reader's own scanner (which cannot map file URIs on a Windows host).
        if (readerCanScan(info)) {
            assertEquals(android.text.format.Formatter.formatFileSize(context, 300), text(R.id.size));
            assertTrue(content.findViewById(R.id.read).isEnabled());
            assertFalse(text(R.id.offline_notice).contains(
                    context.getString(R.string.local_gallery_source_unavailable)));
        } else {
            assertFalse(content.findViewById(R.id.read).isEnabled());
            assertTrue(text(R.id.offline_notice).contains(
                    context.getString(R.string.local_gallery_source_unavailable)));
        }
        for (int id : new int[]{R.id.previews, R.id.download, R.id.comments, R.id.update_action_card,
                R.id.tags}) {
            assertEquals(View.GONE, content.findViewById(id).getVisibility());
        }
        assertEquals(0, ((ViewGroup) content.findViewById(R.id.grid_layout)).getChildCount());
        assertFalse(imageNetworkLoads.contains(true));

        // Neither the bottom pull, the side drawer push nor quick actions open previews.
        assertFalse(ReflectionHelpers.<Boolean>callInstanceMethod(scene, "canOpenGalleryPreviews"));
        assertNull(scene.onCreateDrawerPushPanel(LayoutInflater.from(context), (ViewGroup) sceneView));
        for (int action : new int[]{GalleryDetailQuickActions.PREVIEWS, GalleryDetailQuickActions.REFRESH}) {
            assertFalse(ReflectionHelpers.<Boolean>callInstanceMethod(scene, "isDetailQuickActionVisible",
                    ReflectionHelpers.ClassParameter.from(int.class, action)));
        }
        scene.onClick(content.findViewById(R.id.previews));
        assertNull(scene.opened);

        // Website actions stay inert and reading uses the folder reader.
        ReflectionHelpers.callInstanceMethod(scene, "onDownload");
        ReflectionHelpers.callInstanceMethod(scene, "refreshDetail");
        scene.onClick(content.findViewById(R.id.uploader));
        assertNull(scene.opened);
        assertTrue(requests.isEmpty());
        scene.onClick(content.findViewById(R.id.read));
        assertEquals(GalleryActivity.ACTION_LOCAL_FOLDER, scene.startedActivity.getAction());
        assertEquals(info.archiveUri, scene.startedActivity.getStringExtra(GalleryActivity.KEY_FILENAME));
    }

    @Test public void localQuickActionsShowSearchToolsAndALoneLastButtonKeepsItsHeight() throws Exception {
        openLocal(importedFolder(folderWithImages()));
        GalleryDetailQuickActions.Host host = ReflectionHelpers.getField(scene, "mQuickActionsHost");
        for (int action : new int[]{GalleryDetailQuickActions.READ, GalleryDetailQuickActions.WATCH_LATER,
                GalleryDetailQuickActions.SIMILAR, GalleryDetailQuickActions.ARTIST,
                GalleryDetailQuickActions.SEARCH_COVER, GalleryDetailQuickActions.SUPER_RESOLUTION,
                GalleryDetailQuickActions.TRANSLATE}) {
            assertTrue("action " + action, host.isQuickActionVisible(action));
        }
        for (int action : new int[]{GalleryDetailQuickActions.DOWNLOAD, GalleryDetailQuickActions.RATE,
                GalleryDetailQuickActions.FAVORITE, GalleryDetailQuickActions.SHARE,
                GalleryDetailQuickActions.RANGE_DOWNLOAD, GalleryDetailQuickActions.REFRESH,
                GalleryDetailQuickActions.PREVIEWS}) {
            assertFalse("action " + action, host.isQuickActionVisible(action));
        }

        // Seven buttons in two columns: the last row holds one button and a spacer.
        GalleryDetailQuickActions actions = new GalleryDetailQuickActions(host);
        View root = actions.create(context);
        root.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 400, 1600);
        ViewGroup grid = ReflectionHelpers.getField(actions, "mGrid");
        ViewGroup first = (ViewGroup) grid.getChildAt(0);
        ViewGroup last = (ViewGroup) grid.getChildAt(grid.getChildCount() - 1);
        assertEquals(4, grid.getChildCount());
        TextView lone = (TextView) last.getChildAt(0);
        assertEquals(context.getString(R.string.translation_gallery), lone.getText().toString());
        assertTrue(lone.getHeight() > 0);
        assertEquals(first.getChildAt(0).getHeight(), lone.getHeight());
    }

    @Test public void localTagSectionAppearsOnlyWhenTagsExist() throws Exception {
        DownloadInfo info = importedFolder(folderWithImages());
        com.hippo.ehviewer.dao.GalleryTags tags = new com.hippo.ehviewer.dao.GalleryTags(info.gid);
        tags.artist = "someone";
        EhDB.insertGalleryTags(tags);
        openLocal(info);
        assertEquals(View.VISIBLE, content.findViewById(R.id.tags).getVisibility());
        assertEquals(View.GONE, content.findViewById(R.id.no_tags).getVisibility());
    }

    @Test public void localPageShowsItsDownloadLabelAndFollowsItsChanges() throws Exception {
        DownloadInfo info = importedFolder(folderWithImages());
        info.label = "Comics";
        openLocal(info);
        assertEquals("Comics", text(R.id.uploader));
        info.label = "Moved";
        scene.onRenameLabel("Comics", "Moved");
        assertEquals("Moved", text(R.id.uploader));
        // The uploader marker of an import is no website user to search for.
        GalleryInfo shown = ReflectionHelpers.getField(scene, "mGalleryInfo");
        assertNull(shown.uploader);
    }

    @Test public void watchLaterKeepsLocalCoverAndReopensTheLocalPage() throws Exception {
        DownloadInfo info = importedFolder(folderWithImages());
        openLocal(info);
        scene.onClick(content.findViewById(R.id.watch_later));
        assertTrue(EhDB.containWatchLater(info.gid));
        com.hippo.ehviewer.dao.WatchLaterInfo saved = EhDB.getAllWatchLater().get(0);
        assertNull(saved.uploader);
        assertFalse(saved.thumb != null && saved.thumb.startsWith("http"));

        // The watch later list passes a plain copy: the page still opens locally, offline.
        TestScene reopened = new TestScene(context);
        Bundle args = new Bundle();
        args.putString(GalleryDetailScene.KEY_ACTION, GalleryDetailScene.ACTION_GALLERY_INFO);
        args.putParcelable(GalleryDetailScene.KEY_GALLERY_INFO, saved);
        ReflectionHelpers.callInstanceMethod(reopened, "handleArgs", ReflectionHelpers.ClassParameter.from(Bundle.class, args));
        assertTrue(ReflectionHelpers.<Boolean>callInstanceMethod(reopened, "isLocalGallery"));
        assertEquals(info.archiveUri, ReflectionHelpers.<DownloadInfo>getField(reopened, "mLocalSource").archiveUri);
        assertNull(EhDB.getHistoryInfo(info.gid));

        scene.onClick(content.findViewById(R.id.watch_later));
        assertFalse(EhDB.containWatchLater(info.gid));
        assertTrue(requests.isEmpty());
    }

    @Test public void localSummaryLeavesCoverEmptyUntilTheRealCoverIsKnown() throws Exception {
        // The shared-element image transform keeps the matrix of the drawable it captured; a
        // placeholder replaced by the real cover mid-animation would show the cover cropped.
        DownloadInfo info = importedFolder(folderWithImages());
        Bundle args = new Bundle();
        args.putString(GalleryDetailScene.KEY_ACTION, GalleryDetailScene.ACTION_LOCAL_GALLERY_INFO);
        args.putParcelable(GalleryDetailScene.KEY_GALLERY_INFO, info);
        ReflectionHelpers.callInstanceMethod(scene, "handleArgs", ReflectionHelpers.ClassParameter.from(Bundle.class, args));
        ReflectionHelpers.callInstanceMethod(scene, "bindLocalSummary");
        assertEquals("Folder title", text(R.id.title));
        assertNull(((ImageView) content.findViewById(R.id.thumb)).getDrawable());
    }

    @Test public void importedArchiveWithTimestampGidNeverRequestsAndReportsUnavailableSource() {
        DownloadInfo info = new DownloadInfo();
        info.gid = 1_700_000_000_000L; // Looks like a website gid.
        info.token = "";
        info.title = "Archive";
        info.uploader = "Local Archive";
        info.rating = -1f;
        info.state = DownloadInfo.STATE_FINISH;
        info.pages = info.total = 5;
        info.archiveUri = "content://com.example.missing/document/archive.zip";
        ReflectionHelpers.callInstanceMethod(manager, "addToAllDownloads",
                ReflectionHelpers.ClassParameter.from(DownloadInfo.class, info),
                ReflectionHelpers.ClassParameter.from(boolean.class, false));
        openLocal(info);

        assertTrue(requests.isEmpty());
        assertFalse(ReflectionHelpers.<Boolean>callInstanceMethod(scene, "request"));
        assertTrue(requests.isEmpty());
        assertEquals(context.getString(R.string.default_download_label_name), text(R.id.uploader));
        assertEquals(context.getString(R.string.local_gallery_kind_archive), text(R.id.category));
        assertEquals("0/5P", text(R.id.pages));
        assertTrue(text(R.id.offline_notice).contains(context.getString(R.string.local_gallery_source_unavailable)));
        assertFalse(content.findViewById(R.id.read).isEnabled());
        assertEquals(View.GONE, content.findViewById(R.id.previews).getVisibility());
    }

    @Test public void localPageSurvivesSavedStateAndRemovalDisablesReading() throws Exception {
        DownloadInfo info = importedFolder(folderWithImages());
        openLocal(info);
        Bundle saved = new Bundle();
        scene.onSaveInstanceState(saved);
        TestScene restored = new TestScene(context);
        ReflectionHelpers.callInstanceMethod(restored, "onRestore", ReflectionHelpers.ClassParameter.from(Bundle.class, saved));
        assertTrue(ReflectionHelpers.<Boolean>getField(restored, "mOffline"));
        assertEquals(info.archiveUri, ReflectionHelpers.<DownloadInfo>getField(restored, "mLocalSource").archiveUri);
        assertTrue(ReflectionHelpers.<Boolean>callInstanceMethod(restored, "isLocalGallery"));

        ReflectionHelpers.callInstanceMethod(manager, "removeFromAllDownloads",
                ReflectionHelpers.ClassParameter.from(DownloadInfo.class, info));
        scene.onRemove(info, List.of(), 0);
        assertFalse(content.findViewById(R.id.read).isEnabled());
        assertTrue(text(R.id.offline_notice).contains(context.getString(R.string.local_gallery_removed)));
        assertTrue(requests.isEmpty());
    }

    @Test public void localMenuHidesWebsiteActionsAndKeepsLocalTools() throws Exception {
        openLocal(importedFolder(folderWithImages()));
        ReflectionHelpers.setField(scene, "mOtherActions", new ImageView(context));
        ReflectionHelpers.callInstanceMethod(scene, "ensurePopMenu");
        PopupMenu popup = ReflectionHelpers.getField(scene, "mPopupMenu");
        assertFalse(popup.getMenu().findItem(R.id.action_open_in_other_app).isVisible());
        assertFalse(popup.getMenu().findItem(R.id.action_refresh).isVisible());
        for (int id : new int[]{R.id.action_open_local_gallery_image, R.id.action_copy_local_gallery_path,
                R.id.action_view_local_gallery_size, R.id.action_enhance_local_gallery,
                R.id.action_translate_local_gallery}) {
            assertTrue(popup.getMenu().findItem(id).isVisible());
        }
    }

    private String text(int id) { return ((TextView) content.findViewById(id)).getText().toString(); }

    public static class TestApplication extends EhApplication {
        @Override public void onCreate() {}
    }

    private static class TestScene extends GalleryDetailScene {
        final Context context;
        Context themeContext;
        final MainActivity activity = Shadow.newInstanceOf(MainActivity.class);
        Announcer opened;
        Intent startedActivity;
        TestScene(Context context) {
            this.context = context;
            this.themeContext = context;
            ReflectionHelpers.setField(activity, "mBase", context);
        }
        @Override public Context getContext() { return context; }
        @Override public Context getEHContext() { return themeContext; }
        @Override public MainActivity getActivity2() { return activity; }
        @Override public void startScene(Announcer announcer) { opened = announcer; }
        @Override public void startActivity(Intent intent) { startedActivity = intent; }
    }

    @Implements(EhApplication.class)
    public static class AppShadow extends org.robolectric.shadows.ShadowApplication {
        @Implementation protected static Conaco<Image> getConaco(Context context) { return null; }
        @Implementation protected static DownloadManager getDownloadManager(Context context) { return manager; }
        @Implementation protected static EhClient getEhClient(Context context) { return client; }
        @Implementation protected static ExecutorService getExecutorService(Context context) { return executor; }
        @Implementation protected static okhttp3.OkHttpClient getOkHttpClient(Context context) { return new okhttp3.OkHttpClient(); }
    }

    @Implements(EhClient.class)
    public static class ClientShadow {
        @Implementation protected void execute(EhRequest request) { requests.add(request); }
    }

    @Implements(LoadImageView.class)
    public static class ImageShadow extends org.robolectric.shadows.ShadowView {
        @Implementation protected void unload() {}
        @Implementation protected void load(String key, String url, DataContainer container, boolean network, boolean hardware) {
            imageNetworkLoads.add(network);
        }
    }

    private static class QueuedExecutor extends AbstractExecutorService {
        final List<Runnable> queue = new ArrayList<>();
        @Override public void execute(Runnable task) { queue.add(task); }
        void runAll() { while (!queue.isEmpty()) queue.remove(0).run(); }
        @Override public void shutdown() {}
        @Override public List<Runnable> shutdownNow() { return new ArrayList<>(); }
        @Override public boolean isShutdown() { return false; }
        @Override public boolean isTerminated() { return false; }
        @Override public boolean awaitTermination(long timeout, TimeUnit unit) { return true; }
    }
}
