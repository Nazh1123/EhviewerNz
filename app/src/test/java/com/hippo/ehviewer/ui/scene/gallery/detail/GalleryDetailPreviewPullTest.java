package com.hippo.ehviewer.ui.scene.gallery.detail;

import android.app.Activity;
import android.content.Context;
import android.os.Looper;
import android.os.SystemClock;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.client.data.GalleryDetail;
import com.hippo.ehviewer.ui.scene.GalleryPreviewsScene;
import com.hippo.scene.Announcer;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.time.Duration;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(application = GalleryDetailPreviewPullTest.TestApplication.class, sdk = 28)
public class GalleryDetailPreviewPullTest {
    private static final int WIDTH = 480;
    private static final int HEIGHT = 800;

    private Context context;
    private FrameLayout root;
    private GalleryDetailPullToPreviewLayout pullLayout;
    private GalleryDetailScrollView scrollView;
    private View content;
    private TestScene scene;
    private long downTime;
    private long eventTime;
    private float fingerY;

    @Before public void setUp() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        context = new ContextThemeWrapper(activity, R.style.AppTheme);
        ReflectionHelpers.setStaticField(Settings.class, "sSettingsPre",
                context.getSharedPreferences("detail-preview-pull-test", Context.MODE_PRIVATE));
        context.getSharedPreferences("detail-preview-pull-test", Context.MODE_PRIVATE).edit().clear().commit();
        root = new FrameLayout(context);
        pullLayout = new GalleryDetailPullToPreviewLayout(context);
        scrollView = new GalleryDetailScrollView(context);
        content = new View(context);
        // ScrollView measures its child unbounded, so the height has to come from the child.
        content.setMinimumHeight(1600);
        scrollView.addView(content, new ScrollView.LayoutParams(WIDTH, 1600));
        pullLayout.addView(scrollView, new FrameLayout.LayoutParams(-1, -1));
        root.addView(pullLayout, new FrameLayout.LayoutParams(-1, -1));
        // Attached, so the scroll view can tell how far the pull moved it within the window.
        activity.setContentView(root, new FrameLayout.LayoutParams(WIDTH, HEIGHT));
        layout();
        scrollView.scrollTo(0, 800);
        assertEquals(800, scrollView.getScrollY());
        assertFalse(scrollView.canScrollVertically(1));

        scene = new TestScene(context);
        GalleryDetail detail = new GalleryDetail();
        detail.gid = 123;
        detail.token = "token";
        detail.previewPages = 3;
        ReflectionHelpers.setField(scene, "mGalleryDetail", detail);
        ReflectionHelpers.callInstanceMethod(scene, "initPreviewPull",
                ReflectionHelpers.ClassParameter.from(GalleryDetailPullToPreviewLayout.class, pullLayout));
    }

    @After public void tearDown() {
        ReflectionHelpers.setStaticField(Settings.class, "sSettingsPre", null);
    }

    @Test public void detailLayoutWrapsScrollViewWithPullLayout() {
        View inflated = LayoutInflater.from(context).inflate(R.layout.scene_gallery_detail, null);
        View pull = inflated.findViewById(R.id.preview_pull_layout);
        assertTrue(pull instanceof GalleryDetailPullToPreviewLayout);
        assertSame(pull, inflated.findViewById(R.id.scroll_view).getParent());
        assertTrue(inflated.findViewById(R.id.scroll_view).isNestedScrollingEnabled());
        assertEquals(View.INVISIBLE, hint().getVisibility());
    }

    @Test public void contentFollowsPullWithResistanceAndReleaseOpensPreviewsOnce() {
        Settings.putGalleryPreviewImmediateJump(false);
        down(600);
        dragBy(-60);
        float offset = pullLayout.getPullOffset();
        assertTrue(offset > 0f && offset < 60f);
        assertEquals(-offset, scrollView.getTranslationY(), 0.5f);
        assertEquals(800, scrollView.getScrollY());
        assertEquals(View.VISIBLE, hint().getVisibility());
        assertEquals(context.getString(R.string.gallery_detail_pull_to_preview), hintText());

        dragUntilArmed();
        assertEquals(context.getString(R.string.gallery_detail_release_to_preview), hintText());
        assertEquals(0, scene.launches);

        up();
        assertEquals(1, scene.launches);
        assertEquals(GalleryPreviewsScene.class, scene.launched.getClazz());
        assertFalse(scene.launched.getArgs().containsKey(GalleryPreviewsScene.KEY_INITIAL_PAGE));
        // The hint keeps its armed text while the content bounces back.
        assertTrue(pullLayout.getPullOffset() > 0f);
        assertEquals(context.getString(R.string.gallery_detail_release_to_preview), hintText());
        finishBounce();
        assertBouncedBack();
        assertEquals(1, scene.launches);
    }

    @Test public void completedPullHonorsSecondPageSetting() {
        Settings.putGalleryPreviewImmediateJump(true);
        completePull();
        assertEquals(1, scene.launches);
        assertEquals(1, scene.launched.getArgs().getInt(GalleryPreviewsScene.KEY_INITIAL_PAGE, -1));
    }

    @Test public void shortPullBouncesBackWithoutNavigating() {
        down(600);
        dragBy(-80);
        assertTrue(pullLayout.getPullOffset() > 0f);
        assertFalse(pullLayout.isPullArmed());
        up();
        assertEquals(0, scene.launches);
        finishBounce();
        assertBouncedBack();
    }

    @Test public void retreatBelowThresholdDoesNotNavigate() {
        down(600);
        dragUntilArmed();
        dragBy(80);
        assertFalse(pullLayout.isPullArmed());
        assertEquals(context.getString(R.string.gallery_detail_pull_to_preview), hintText());
        up();
        assertEquals(0, scene.launches);
    }

    @Test public void cancelledPullDoesNotNavigate() {
        down(600);
        dragUntilArmed();
        touch(MotionEvent.ACTION_CANCEL, 240, fingerY);
        assertEquals(0, scene.launches);
        finishBounce();
        assertBouncedBack();
    }

    @Test public void singlePreviewPageNeedsALongerPull() {
        down(600);
        float normalTravel = dragUntilArmed();
        float normalThreshold = pullLayout.getPullThreshold();
        up();
        finishBounce();

        ReflectionHelpers.<GalleryDetail>getField(scene, "mGalleryDetail").previewPages = 1;
        down(600);
        dragBy(-normalTravel - 10);
        assertFalse(pullLayout.isPullArmed());
        assertTrue(dragUntilArmed() > 0f);
        assertEquals(GalleryDetailPullToPreviewLayout.ALL_PREVIEWS_DISPLAYED_SCALE * normalThreshold,
                pullLayout.getPullThreshold(), 0.01f);
    }

    @Test public void singlePreviewPageStartsOnFirstPageEvenWithSettingEnabled() {
        Settings.putGalleryPreviewImmediateJump(true);
        ReflectionHelpers.<GalleryDetail>getField(scene, "mGalleryDetail").previewPages = 1;
        completePull();
        assertEquals(1, scene.launches);
        assertFalse(scene.launched.getArgs().containsKey(GalleryPreviewsScene.KEY_INITIAL_PAGE));
    }

    @Test public void oneGestureScrollsToTheBottomAndCarriesOnIntoThePull() {
        scrollView.scrollTo(0, 700);
        down(700);
        dragBy(-180);
        assertEquals(800, scrollView.getScrollY());
        assertTrue(pullLayout.getPullOffset() > 0f);
        dragUntilArmed();
        up();
        assertEquals(1, scene.launches);
    }

    @Test public void draggingBackGivesUpThePullBeforeScrolling() {
        down(600);
        dragBy(-100);
        assertTrue(pullLayout.getPullOffset() > 0f);
        dragBy(60);
        assertTrue(pullLayout.getPullOffset() > 0f);
        assertEquals(800, scrollView.getScrollY());
        dragBy(200);
        assertEquals(0f, pullLayout.getPullOffset(), 0f);
        assertEquals(0f, scrollView.getTranslationY(), 0f);
        assertTrue(scrollView.getScrollY() < 800);
        up();
        assertEquals(0, scene.launches);
    }

    @Test public void regularScrollAboveBottomDoesNotPull() {
        scrollView.scrollTo(0, 0);
        down(700);
        dragBy(-400);
        assertEquals(0f, pullLayout.getPullOffset(), 0f);
        assertTrue(scrollView.getScrollY() > 0);
        up();
        assertEquals(0, scene.launches);
    }

    @Test public void horizontalSwipeDoesNotPull() {
        touch(MotionEvent.ACTION_DOWN, 400, 600);
        touch(MotionEvent.ACTION_MOVE, 380, 599);
        touch(MotionEvent.ACTION_MOVE, 160, 597);
        touch(MotionEvent.ACTION_UP, 160, 597);
        assertEquals(0, scene.launches);
        assertEquals(0f, pullLayout.getPullOffset(), 0f);
    }

    @Test public void pullDownAtTopDoesNothing() {
        scrollView.scrollTo(0, 0);
        down(200);
        dragBy(300);
        assertEquals(0f, pullLayout.getPullOffset(), 0f);
        up();
        assertEquals(0, scene.launches);
    }

    @Test public void noPullBeforeTheDetailLoads() {
        ReflectionHelpers.setField(scene, "mGalleryDetail", null);
        down(600);
        dragBy(-400);
        assertEquals(0f, pullLayout.getPullOffset(), 0f);
        up();
        assertEquals(0, scene.launches);
    }

    @Test public void contentTooShortToScrollStillPullsFromAClickableChild() {
        scrollView.removeAllViews();
        Button button = new Button(context);
        int[] clicks = {0};
        button.setOnClickListener(v -> clicks[0]++);
        button.setMinHeight(HEIGHT);
        scrollView.addView(button, new ScrollView.LayoutParams(WIDTH, HEIGHT));
        layout();
        assertFalse(scrollView.canScrollVertically(1));
        assertFalse(scrollView.canScrollVertically(-1));

        down(600);
        dragUntilArmed();
        up();
        assertEquals(1, scene.launches);
        assertEquals(0, clicks[0]);
        finishBounce();
        assertBouncedBack();
    }

    @Test public void newTouchCatchesTheBounce() {
        down(600);
        dragBy(-120);
        up();
        // The bounce has started but not yet drawn a frame.
        float caught = pullLayout.getPullOffset();
        assertTrue(caught > 0f);
        down(600);
        finishBounce();
        assertEquals(caught, pullLayout.getPullOffset(), 0.01f);
        dragUntilArmed();
        up();
        assertEquals(1, scene.launches);
        finishBounce();
        assertBouncedBack();
    }

    private TextView hintText0() {
        return pullLayout.findViewById(R.id.pull_to_preview_text);
    }

    private String hintText() {
        return hintText0().getText().toString();
    }

    private View hint() {
        return (View) hintText0().getParent();
    }

    private void layout() {
        root.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, WIDTH, HEIGHT);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(HEIGHT, scrollView.getHeight());
    }

    private void completePull() {
        down(600);
        dragUntilArmed();
        up();
    }

    /** Pulls up in small steps until armed; returns the finger travel the pull took. */
    private float dragUntilArmed() {
        float start = fingerY;
        for (int i = 0; i < 200 && !pullLayout.isPullArmed(); i++) dragBy(-5);
        assertTrue(pullLayout.isPullArmed());
        return start - fingerY;
    }

    private void dragBy(float dy) {
        float step = Math.signum(dy) * 5;
        int steps = Math.round(Math.abs(dy) / 5);
        for (int i = 0; i < steps; i++) {
            fingerY += step;
            touch(MotionEvent.ACTION_MOVE, 240, fingerY);
        }
    }

    private void down(float y) {
        fingerY = y;
        touch(MotionEvent.ACTION_DOWN, 240, y);
    }

    private void up() {
        touch(MotionEvent.ACTION_UP, 240, fingerY);
    }

    private void finishBounce() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
    }

    private void assertBouncedBack() {
        assertEquals(0f, pullLayout.getPullOffset(), 0f);
        assertEquals(0f, scrollView.getTranslationY(), 0f);
        assertEquals(View.INVISIBLE, hint().getVisibility());
        assertEquals(context.getString(R.string.gallery_detail_pull_to_preview), hintText());
    }

    private void touch(int action, float x, float y) {
        if (action == MotionEvent.ACTION_DOWN) {
            downTime = SystemClock.uptimeMillis();
            eventTime = downTime;
        }
        MotionEvent event = MotionEvent.obtain(downTime, eventTime += 16, action, x, y, 0);
        pullLayout.dispatchTouchEvent(event);
        event.recycle();
    }

    private static class TestScene extends GalleryDetailScene {
        final Context context;
        Announcer launched;
        int launches;
        TestScene(Context context) { this.context = context; }
        @Override public Context getContext() { return context; }
        @Override public Context getEHContext() { return context; }
        @Override public void startScene(Announcer announcer) { launched = announcer; launches++; }
    }

    public static class TestApplication extends EhApplication {
        @Override public void onCreate() {}
    }
}
