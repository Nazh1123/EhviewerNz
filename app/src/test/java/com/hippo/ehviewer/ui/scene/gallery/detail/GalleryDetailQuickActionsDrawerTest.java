package com.hippo.ehviewer.ui.scene.gallery.detail;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;

import com.hippo.drawerlayout.DrawerLayout;
import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.client.data.GalleryDetail;
import com.hippo.ehviewer.ui.MainActivity;
import com.hippo.ehviewer.ui.scene.BaseScene;
import com.hippo.ehviewer.ui.scene.GalleryPreviewsScene;
import com.hippo.ehviewer.widget.EhDrawerLayout;
import com.hippo.ehviewer.widget.EhDrawerView;
import com.hippo.scene.Announcer;
import com.hippo.scene.SceneFragment;
import com.hippo.scene.StageActivity;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application = GalleryDetailQuickActionsDrawerTest.TestApplication.class, sdk = 28, qualifiers = "w480dp-h800dp-mdpi",
        shadows = GalleryDetailQuickActionsDrawerTest.StageShadow.class, instrumentedPackages = "com.hippo.scene")
public class GalleryDetailQuickActionsDrawerTest {
    private MainActivity host;
    private Activity window;
    private EhDrawerLayout layout;
    private EhDrawerView right;
    private TestScene scene;
    private View root;

    @Before public void setUp() throws Exception {
        host = Robolectric.buildActivity(MainActivity.class).get();
        host.setTheme(R.style.AppTheme_Main);
        window = Robolectric.buildActivity(Activity.class).setup().get();
        root = LayoutInflater.from(host).inflate(R.layout.activity_main, null);
        layout = root.findViewById(R.id.draw_view);
        right = root.findViewById(R.id.right_drawer);
        ReflectionHelpers.setField(host, "mDrawerLayout", layout);
        ReflectionHelpers.setField(host, "mRightDrawer", right);
        layout.setDrawerListener(host);
        layout.setRightDrawerPushCallback(host);
        scene = new TestScene(host);
        StageShadow.top = scene;
        GalleryDetail detail = new GalleryDetail();
        detail.gid = 123;
        detail.token = "token";
        detail.previewPages = 3;
        ReflectionHelpers.setField(scene, "mGalleryDetail", detail);
        // The scene is current and resumed; its heavy detail data binding is outside this test.
        java.lang.reflect.Field fragmentState = androidx.fragment.app.Fragment.class.getDeclaredField("mState");
        fragmentState.setAccessible(true);
        fragmentState.setInt(scene, 7);
        right.setFullWidth(scene.isDrawerFullWidth());
        right.setFixedWidth(scene.getDrawerFixedWidth());
        right.addView(scene.onCreateDrawerView(LayoutInflater.from(host), right, null));
        window.setContentView(root);
        measure();
        assertSame(scene, host.getTopScene());
        assertTrue(scene.isResumed());
        assertTrue(right.isAttachedToWindow());
    }

    @Test public void drawerIsTwoColumnGridWithLabelsBelowIcons() {
        assertEquals(GalleryDetailQuickActions.getWidth(host), right.getMeasuredWidth());
        List<TextView> buttons = gridButtons();
        assertFalse(buttons.isEmpty());
        for (TextView button : buttons) {
            assertNotNull("icon above the label", button.getCompoundDrawables()[1]);
            assertNull(button.getCompoundDrawables()[0]);
            assertNull("no tooltip text", button.getTooltipText());
            assertFalse("no long press of its own", button.performLongClick());
        }
        assertEquals(host.getString(R.string.refresh), buttons.get(0).getText());
        // Back to top runs from the top bar and the previews open from the bottom bar.
        for (TextView button : buttons) {
            assertNotEquals(host.getString(R.string.gallery_detail_back_to_top), button.getText().toString());
            assertNotEquals(host.getString(R.string.gallery_previews), button.getText().toString());
        }
        // Left to right, then top to bottom.
        ViewGroup firstRow = (ViewGroup) grid().getChildAt(0);
        assertEquals(2, firstRow.getChildCount());
        assertTrue(firstRow.getChildAt(0).getLeft() < firstRow.getChildAt(1).getLeft());
        assertEquals(firstRow.getChildAt(0).getTop(), firstRow.getChildAt(1).getTop());
    }

    @Test public void gridMirrorsDetailButtonsIncludingUpdateActions() {
        TextView download = new TextView(host);
        download.setText(R.string.download_state_downloaded);
        TextView read = new TextView(host);
        read.setText(R.string.read);
        View updateGroup = new View(host);
        TextView update = new TextView(host);
        update.setText(R.string.gallery_read_updates);
        TextView history = new TextView(host);
        history.setText(R.string.gallery_update_log);
        ReflectionHelpers.setField(scene, "mDownload", download);
        ReflectionHelpers.setField(scene, "mRead", read);
        ReflectionHelpers.setField(scene, "mUpdateActionGroup", updateGroup);
        ReflectionHelpers.setField(scene, "mUpdateGallery", update);
        ReflectionHelpers.setField(scene, "mGalleryHistory", history);
        scene.onRightDrawerSlide(1f);
        List<TextView> buttons = gridButtons();
        assertEquals(host.getString(R.string.download_state_downloaded), buttons.get(0).getText());
        assertEquals(host.getString(R.string.read), buttons.get(1).getText());
        assertEquals(host.getString(R.string.gallery_read_updates), buttons.get(2).getText());
        assertEquals(host.getString(R.string.gallery_update_log), buttons.get(3).getText());

        updateGroup.setVisibility(View.GONE);
        read.setEnabled(false);
        // The grid refreshes each time the drawer starts to open.
        scene.onRightDrawerSlide(0f);
        scene.onRightDrawerSlide(0.1f);
        buttons = gridButtons();
        assertEquals(host.getString(R.string.refresh), buttons.get(2).getText());
        assertFalse(buttons.get(1).isEnabled());
    }

    @Test public void torrentButtonShowsPlainLabelWithoutCount() {
        TextView torrent = new TextView(host);
        torrent.setText(host.getString(R.string.torrent_count, 5));
        ReflectionHelpers.setField(scene, "mTorrent", torrent);
        scene.onRightDrawerSlide(1f);
        Object quickActions = ReflectionHelpers.getField(scene, "mQuickActions");
        int[] actions = ReflectionHelpers.getStaticField(GalleryDetailQuickActions.class, "ACTIONS");
        TextView[] buttons = ReflectionHelpers.getField(quickActions, "mButtons");
        TextView button = null;
        for (int i = 0; i < actions.length; i++) {
            if (actions[i] == GalleryDetailQuickActions.TORRENT) button = buttons[i];
        }
        assertNotNull(button);
        assertTrue(gridButtons().contains(button));
        assertEquals(host.getString(R.string.torrents), button.getText().toString());
    }

    @Test public void shortGridOpensCenteredAndBothEndsReachTheMiddle() {
        openBar();
        androidx.core.widget.NestedScrollView scroll = scroll();
        ViewGroup grid = grid();
        View firstRow = grid.getChildAt(0);
        View lastRow = grid.getChildAt(grid.getChildCount() - 1);
        int middle = scroll.getHeight() / 2;
        // Centered on opening.
        int center = (firstRow.getTop() + lastRow.getBottom()) / 2 - scroll.getScrollY();
        assertTrue(Math.abs(center - middle) <= 1);
        // The first row can scroll down to the middle, the last row up to it.
        scroll.scrollTo(0, 0);
        assertTrue(Math.abs(firstRow.getTop() + firstRow.getHeight() / 2 - middle) <= 1);
        scroll.scrollTo(0, 100_000);
        assertTrue(Math.abs(lastRow.getTop() + lastRow.getHeight() / 2 - scroll.getScrollY() - middle) <= 1);
    }

    @Test public void tallGridOpensWithFirstRowAtTheTop() {
        ViewGroup grid = grid();
        // Many rows: centering would push the first row above the screen.
        int rows = grid.getChildCount();
        for (int i = 0; i < 12; i++) {
            View filler = new View(host);
            grid.addView(filler, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, grid.getChildAt(0).getHeight() > 0
                            ? grid.getChildAt(0).getHeight() : 100));
        }
        openBar();
        androidx.core.widget.NestedScrollView scroll = scroll();
        int edge = Math.round(8 * host.getResources().getDisplayMetrics().density);
        assertTrue(grid.getChildCount() > rows);
        // Just under the back to top bar, not behind it.
        assertTrue(topBar().getHeight() > 0);
        assertEquals(edge + topBar().getHeight(), grid.getChildAt(0).getTop() - scroll.getScrollY());
    }

    @Test public void reopeningCentersTheGridAgain() {
        openBar();
        androidx.core.widget.NestedScrollView scroll = scroll();
        int centered = scroll.getScrollY();
        scroll.scrollTo(0, 0);
        layout.closeDrawer(right);
        ShadowLooper.getShadowMainLooper().idleFor(Duration.ofMillis(400));
        openBar();
        assertEquals(centered, scroll.getScrollY());
    }

    @Test public void allIconsUseTheActionColor() {
        Object quickActions = ReflectionHelpers.getField(scene, "mQuickActions");
        Context iconContext = ReflectionHelpers.getField(quickActions, "mIconContext");
        assertOpaqueIconMask(iconContext);
        android.content.res.ColorStateList tint = ReflectionHelpers.getField(quickActions, "mTint");
        assertEquals(com.hippo.lib.yorozuya.ResourcesUtils.getAttrColor(host, R.attr.drawableColorThemePrimary),
                tint.getDefaultColor());
        assertEquals(0xff, android.graphics.Color.alpha(tint.getDefaultColor()));
    }

    @Test public void blackThemeIconsKeepOnlyTheTintAlpha() {
        Context black = new android.view.ContextThemeWrapper(host.getApplicationContext(), R.style.AppTheme_Main_Black);
        // The tint carries the black theme's 80% white; the mask under it stays opaque, so the
        // icons end at 80% instead of 80% of 80%.
        assertEquals(0xcc, android.graphics.Color.alpha(
                com.hippo.lib.yorozuya.ResourcesUtils.getAttrColor(black, R.attr.drawableColorThemePrimary)));
        assertOpaqueIconMask(new android.view.ContextThemeWrapper(black, R.style.ThemeOverlay_GalleryDetailQuickActionIcon));
    }

    /** Every attr the icon vectors fill with is opaque, so the SRC_IN tint keeps its own alpha. */
    private static void assertOpaqueIconMask(Context iconContext) {
        for (int attr : new int[]{R.attr.drawableColorThemePrimary, R.attr.drawableColorPrimary, R.attr.iconColor}) {
            assertEquals(0xff, android.graphics.Color.alpha(
                    com.hippo.lib.yorozuya.ResourcesUtils.getAttrColor(iconContext, attr)));
        }
    }

    @Test public void openingTheBarNeverNavigates() {
        layout.openDrawer(right);
        ShadowLooper.getShadowMainLooper().idleFor(Duration.ofMillis(400));
        assertTrue(layout.isDrawerOpen(right));
        assertEquals(0, scene.launches);
        assertFalse(layout.hasRightDrawerPushPanel());
    }

    @Test public void leftSwipeOnOpenBarPullsPreviewsPanelAndOpensPreviewsOnce() {
        openBar();
        touch(MotionEvent.ACTION_DOWN, 300, 400);
        touch(MotionEvent.ACTION_MOVE, 280, 400);
        touch(MotionEvent.ACTION_MOVE, 100, 400);
        assertTrue(layout.hasRightDrawerPushPanel());
        // Only the black theme outlines the pulled page.
        assertNull(((View) ReflectionHelpers.getField(layout, "mPushPanel")).getForeground());
        assertEquals(0, scene.launches);
        touch(MotionEvent.ACTION_UP, 100, 400);
        ShadowLooper.getShadowMainLooper().idleFor(Duration.ofMillis(400));
        assertEquals(1, scene.launches);
        assertEquals(GalleryPreviewsScene.class, scene.launched.getClazz());
        assertNotNull(ReflectionHelpers.getField(scene.launched, "tranHelper"));
        assertTrue("open bar stays while the destination loads", layout.isDrawerOpen(right));

        EmptyScene destination = new EmptyScene(host);
        StageShadow.top = destination;
        host.onSceneViewCreated(destination, null);
        assertFalse(layout.hasRightDrawerPushPanel());
        assertFalse(layout.isDrawerOpen(right));
        assertFalse(layout.isDrawersVisible());
        assertNull(right.findViewById(R.id.toolbar));
        assertEquals(DrawerLayout.LOCK_MODE_UNLOCKED, layout.getDrawerLockMode(Gravity.RIGHT));
    }

    @Test public void shortOrRetreatedSwipeSlidesPanelBackWithoutNavigating() {
        openBar();
        touch(MotionEvent.ACTION_DOWN, 300, 400);
        touch(MotionEvent.ACTION_MOVE, 280, 400);
        touch(MotionEvent.ACTION_MOVE, 200, 400);
        assertTrue(layout.hasRightDrawerPushPanel());
        touch(MotionEvent.ACTION_MOVE, 230, 400);
        touch(MotionEvent.ACTION_MOVE, 260, 400);
        touch(MotionEvent.ACTION_MOVE, 280, 400);
        touch(MotionEvent.ACTION_MOVE, 290, 400);
        touch(MotionEvent.ACTION_UP, 290, 400);
        ShadowLooper.getShadowMainLooper().idleFor(Duration.ofMillis(400));
        assertEquals(0, scene.launches);
        assertFalse(layout.hasRightDrawerPushPanel());
        assertTrue(layout.isDrawerOpen(right));
    }

    @Test public void swipeWithoutOpenBarOnlyOpensTheBar() {
        touch(MotionEvent.ACTION_DOWN, 470, 400);
        touch(MotionEvent.ACTION_MOVE, 450, 400);
        touch(MotionEvent.ACTION_MOVE, 100, 400);
        touch(MotionEvent.ACTION_UP, 100, 400);
        ShadowLooper.getShadowMainLooper().idleFor(Duration.ofMillis(400));
        assertEquals(0, scene.launches);
        assertFalse(layout.hasRightDrawerPushPanel());
    }

    @Test public void replacedSceneCannotNavigateFromCommittedPanel() {
        openBar();
        StageShadow.top = new EmptyScene(host);
        touch(MotionEvent.ACTION_DOWN, 300, 400);
        touch(MotionEvent.ACTION_MOVE, 280, 400);
        touch(MotionEvent.ACTION_MOVE, 50, 400);
        touch(MotionEvent.ACTION_UP, 50, 400);
        ShadowLooper.getShadowMainLooper().idleFor(Duration.ofMillis(800));
        assertEquals(0, scene.launches);
        assertFalse(layout.hasRightDrawerPushPanel());
    }

    @Test public void topBarIsPinnedToTheTopOverTheGrid() {
        openBar();
        ViewGroup bar = topBar();
        assertEquals(View.VISIBLE, bar.getVisibility());
        assertEquals(right.getPaddingTop(), ((View) bar.getParent()).getTop() + bar.getTop());
        // Floats over the grid, drawn after it.
        assertSame(scroll(), ((ViewGroup) bar.getParent()).getChildAt(0));
        ViewGroup row = topRow();
        assertEquals(3, row.getChildCount());
        assertTrue(row.getChildAt(0) instanceof android.widget.ImageView);
        assertEquals(host.getString(R.string.gallery_detail_back_to_top),
                ((TextView) row.getChildAt(1)).getText().toString());
        assertTrue(row.getChildAt(2) instanceof android.widget.ImageView);
        assertEquals(View.VISIBLE, row.getChildAt(0).getVisibility());
        assertEquals(View.VISIBLE, row.getChildAt(2).getVisibility());
    }

    @Test public void tappingTopBarScrollsTheDetailPageToTheTop() {
        GalleryDetailScrollView detail = new GalleryDetailScrollView(host);
        View content = new View(host);
        // A scroll view measures its child unbounded, so only the minimum gives it a height.
        content.setMinimumHeight(5000);
        detail.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 5000));
        window.addContentView(detail, new ViewGroup.LayoutParams(480, 800));
        ShadowLooper.getShadowMainLooper().idle();
        ReflectionHelpers.setField(scene, "mDetailScrollView", detail);
        openBar();
        detail.scrollTo(0, 1200);
        assertEquals(1200, detail.getScrollY());
        assertTrue(topRow().performClick());
        assertScrollingToTop(detail);
        // The scrim around the row runs it too, rather than the buttons under it.
        ((android.widget.OverScroller) ReflectionHelpers.getField(detail, "mScroller")).abortAnimation();
        detail.scrollTo(0, 600);
        ShadowLooper.getShadowMainLooper().idleFor(Duration.ofMillis(300));
        assertTrue(topBar().performClick());
        assertScrollingToTop(detail);
        assertEquals(0, scene.launches);
    }

    /** Robolectric draws no frames, so check where the smooth scroll is headed. */
    private static void assertScrollingToTop(android.widget.ScrollView view) {
        android.widget.OverScroller scroller = ReflectionHelpers.getField(view, "mScroller");
        assertTrue(view.getScrollY() == 0 || (!scroller.isFinished() && scroller.getFinalY() == 0));
    }

    @Test public void progressBarIsPinnedToTheBottomOverTheGrid() {
        setPages("0/108P");
        openBar();
        ViewGroup bar = progressBar();
        assertEquals(View.VISIBLE, bar.getVisibility());
        assertEquals(right.getHeight() - right.getPaddingBottom(),
                ((View) bar.getParent()).getTop() + bar.getBottom());
        // Floats over the grid, drawn after it.
        assertSame(scroll(), ((ViewGroup) bar.getParent()).getChildAt(0));
        ViewGroup row = progressRow();
        assertEquals(3, row.getChildCount());
        assertTrue(row.getChildAt(0) instanceof android.widget.ImageView);
        assertEquals("0/108P", ((TextView) row.getChildAt(1)).getText().toString());
        assertTrue(row.getChildAt(2) instanceof android.widget.ImageView);
        assertEquals(View.VISIBLE, row.getChildAt(0).getVisibility());
        assertEquals(View.VISIBLE, row.getChildAt(2).getVisibility());
    }

    @Test public void progressBarFollowsTheDetailPageCount() {
        setPages("");
        openBar();
        assertEquals(View.GONE, progressBar().getVisibility());
        TextView pages = ReflectionHelpers.getField(scene, "mPages");
        pages.setText("12/108P");
        scene.onRightDrawerSlide(0f);
        scene.onRightDrawerSlide(0.1f);
        assertEquals(View.VISIBLE, progressBar().getVisibility());
        assertEquals("12/108P", ((TextView) progressRow().getChildAt(1)).getText().toString());
        // A later progress lookup updates the open bar right away.
        ReflectionHelpers.callInstanceMethod(scene, "setPagesText",
                ReflectionHelpers.ClassParameter.from(CharSequence.class, "13/108P"));
        assertEquals("13/108P", ((TextView) progressRow().getChildAt(1)).getText().toString());
    }

    @Test public void tappingProgressBarOpensPreviews() {
        setPages("0/108P");
        openBar();
        assertTrue(progressRow().performClick());
        assertEquals(1, scene.launches);
        assertEquals(GalleryPreviewsScene.class, scene.launched.getClazz());
        // The scrim around the row opens them too, rather than the buttons under it.
        assertTrue(progressBar().performClick());
        assertEquals(2, scene.launches);
    }

    @Test public void progressBarWithoutPreviewsOnlyShowsTheCount() {
        ReflectionHelpers.setField(scene, "mGalleryDetail", null);
        setPages("0/108P");
        openBar();
        assertEquals(View.VISIBLE, progressBar().getVisibility());
        assertEquals(View.GONE, progressRow().getChildAt(0).getVisibility());
        assertEquals(View.GONE, progressRow().getChildAt(2).getVisibility());
        progressBar().performClick();
        progressRow().performClick();
        assertEquals(0, scene.launches);
    }

    @Test public void previewsShowTheDetailDrawerAndHandGridActionsBack() {
        TextView download = new TextView(host);
        download.setText(R.string.download_state_downloaded);
        download.setOnLongClickListener(v -> true);
        ReflectionHelpers.setField(scene, "mDownload", download);
        ReflectionHelpers.setField(scene, "mHeartOutline", new TextView(host));
        setPages("12/108P");
        ReflectionHelpers.callInstanceMethod(scene, "openGalleryPreviews",
                ReflectionHelpers.ClassParameter.from(boolean.class, false));
        assertEquals(1, scene.launches);
        assertEquals(GalleryPreviewsScene.class, scene.launched.getClazz());
        // The previews report back to this page.
        assertSame(scene, ReflectionHelpers.getField(scene.launched, "requestFrom"));
        Bundle args = scene.launched.getArgs();
        assertTrue(GalleryPreviewsQuickActions.isAvailable(args));
        assertFalse(GalleryPreviewsQuickActions.isAvailable(new Bundle()));

        // The detail views are gone while the previews show; the drawer keeps their record.
        ReflectionHelpers.setField(scene, "mDownload", null);
        ReflectionHelpers.setField(scene, "mPages", null);
        List<String> calls = new ArrayList<>();
        GalleryPreviewsQuickActions previews = GalleryPreviewsQuickActions.from(args,
                new GalleryPreviewsQuickActions.Callback() {
                    @Override public void onBackToTop() { calls.add("top"); }
                    @Override public void onDetailAction(int action, boolean longClick) {
                        calls.add(action + (longClick ? "L" : ""));
                    }
                });
        assertNotNull(previews);
        ViewGroup drawer = (ViewGroup) previews.create(host);
        drawer.measure(View.MeasureSpec.makeMeasureSpec(GalleryPreviewsQuickActions.getWidth(host),
                View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY));
        drawer.layout(0, 0, drawer.getMeasuredWidth(), 800);
        ViewGroup grid = (ViewGroup) ((ViewGroup) drawer.getChildAt(0)).getChildAt(0);
        TextView first = (TextView) ((ViewGroup) grid.getChildAt(0)).getChildAt(0);
        assertEquals(host.getString(R.string.download_state_downloaded), first.getText().toString());
        assertTrue(first.performClick());
        assertTrue(first.performLongClick());
        assertEquals(List.of(GalleryDetailQuickActions.DOWNLOAD + "",
                GalleryDetailQuickActions.DOWNLOAD + "L"), calls);
        // A button without a long press keeps it to itself.
        TextView second = (TextView) ((ViewGroup) grid.getChildAt(0)).getChildAt(1);
        assertEquals(host.getString(R.string.refresh), second.getText().toString());
        assertFalse(second.performLongClick());

        calls.clear();
        ViewGroup topRow = (ViewGroup) ((ViewGroup) drawer.getChildAt(1)).getChildAt(0);
        assertTrue(topRow.performClick());
        assertEquals(List.of("top"), calls);
        // Already in the previews: the bottom bar only shows the count.
        ViewGroup progressBar = (ViewGroup) drawer.getChildAt(2);
        ViewGroup progressRow = (ViewGroup) progressBar.getChildAt(0);
        assertEquals(View.VISIBLE, progressBar.getVisibility());
        assertEquals("12/108P", ((TextView) progressRow.getChildAt(1)).getText().toString());
        assertEquals(View.GONE, progressRow.getChildAt(0).getVisibility());
        assertEquals(View.GONE, progressRow.getChildAt(2).getVisibility());
        calls.clear();
        progressBar.performClick();
        progressRow.performClick();
        assertTrue(calls.isEmpty());
    }

    @Test public void actionPickedInPreviewsRunsOnceThisPageShows() {
        GalleryDetailScrollView detail = new GalleryDetailScrollView(host);
        View content = new View(host);
        content.setMinimumHeight(5000);
        detail.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 5000));
        window.addContentView(detail, new ViewGroup.LayoutParams(480, 800));
        ShadowLooper.getShadowMainLooper().idle();
        ReflectionHelpers.setField(scene, "mDetailScrollView", detail);
        scene.view = detail;

        // Backing out of the previews runs nothing.
        scene.onSceneResult(1, SceneFragment.RESULT_CANCELED, null);
        assertEquals(-1, (int) ReflectionHelpers.getField(scene, "mPendingQuickAction"));

        scene.onSceneResult(1, SceneFragment.RESULT_OK,
                GalleryPreviewsQuickActions.result(GalleryDetailQuickActions.BACK_TO_TOP, false));
        detail.scrollTo(0, 1200);
        ShadowLooper.getShadowMainLooper().idleFor(Duration.ofMillis(300));
        ReflectionHelpers.callInstanceMethod(scene, "runPendingQuickActionWhenShown");
        assertEquals("waits for the page to be laid out", 1200, detail.getScrollY());
        ShadowLooper.getShadowMainLooper().idle();
        assertScrollingToTop(detail);
        assertEquals(-1, (int) ReflectionHelpers.getField(scene, "mPendingQuickAction"));
    }

    @Test public void pushPanelShowsPreviewsTitle() {
        View panel = scene.onCreateDrawerPushPanel(LayoutInflater.from(host), layout);
        assertNotNull(panel);
        assertEquals(host.getString(R.string.gallery_previews),
                ((Toolbar) panel.findViewById(R.id.toolbar)).getTitle());
    }

    private void openBar() {
        layout.openDrawer(right);
        ShadowLooper.getShadowMainLooper().idleFor(Duration.ofMillis(400));
        assertTrue(layout.isDrawerOpen(right));
        measure();
        assertEquals(480 - right.getWidth(), right.getLeft());
    }

    private androidx.core.widget.NestedScrollView scroll() {
        return (androidx.core.widget.NestedScrollView) ((ViewGroup) right.getChildAt(0)).getChildAt(0);
    }

    private ViewGroup grid() {
        return (ViewGroup) scroll().getChildAt(0);
    }

    private ViewGroup topBar() {
        return (ViewGroup) ((ViewGroup) right.getChildAt(0)).getChildAt(1);
    }

    private ViewGroup topRow() {
        return (ViewGroup) topBar().getChildAt(0);
    }

    private ViewGroup progressBar() {
        return (ViewGroup) ((ViewGroup) right.getChildAt(0)).getChildAt(2);
    }

    private ViewGroup progressRow() {
        return (ViewGroup) progressBar().getChildAt(0);
    }

    private void setPages(CharSequence text) {
        TextView pages = new TextView(host);
        pages.setText(text);
        ReflectionHelpers.setField(scene, "mPages", pages);
    }

    private List<TextView> gridButtons() {
        measure();
        List<TextView> out = new ArrayList<>();
        ViewGroup grid = grid();
        for (int i = 0; i < grid.getChildCount(); i++) {
            ViewGroup row = (ViewGroup) grid.getChildAt(i);
            assertTrue(row.getChildCount() <= 2);
            for (int j = 0; j < row.getChildCount(); j++) {
                if (row.getChildAt(j) instanceof TextView button) out.add(button);
            }
        }
        return out;
    }

    private void measure() {
        root.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 480, 800);
    }

    private void touch(int action, float x, float y) {
        long now = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(now, now, action, x, y, 0);
        layout.dispatchTouchEvent(event);
        event.recycle();
        // Give the velocity tracker real time between samples.
        ShadowLooper.getShadowMainLooper().idleFor(Duration.ofMillis(16));
    }

    @Implements(StageActivity.class)
    public static class StageShadow extends org.robolectric.shadows.ShadowActivity {
        static SceneFragment top;
        @Implementation protected SceneFragment getTopScene() { return top; }
    }

    private static class TestScene extends GalleryDetailScene {
        final MainActivity host;
        int launches;
        Announcer launched;
        View view;
        TestScene(MainActivity host) { this.host = host; }
        @Override public View getView() { return view; }
        @Override protected void onSceneResult(int requestCode, int resultCode, Bundle data) {
            super.onSceneResult(requestCode, resultCode, data);
        }
        @Override public Context getContext() { return host; }
        @Override public Context getEHContext() { return host; }
        @Override public MainActivity getActivity2() { return host; }
        @Override public LayoutInflater getLayoutInflater2() { return LayoutInflater.from(host); }
        @Override public void startScene(Announcer announcer) { launched = announcer; launches++; }
    }

    private static class EmptyScene extends BaseScene {
        final Context context;
        EmptyScene(Context context) { this.context = context; }
        @Override public Context getContext() { return context; }
        @Override public Context getEHContext() { return context; }
        @Override public View onCreateDrawerView(LayoutInflater inflater, ViewGroup parent, Bundle state) {
            return new View(context);
        }
    }

    public static class TestApplication extends EhApplication {
        @Override public void onCreate() { Settings.initialize(this); }
    }
}
