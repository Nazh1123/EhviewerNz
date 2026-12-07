package com.hippo.widget;

import android.content.Context;
import android.os.Bundle;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;

import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.client.parser.GalleryListParser;
import com.hippo.scene.SceneFragment;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = ContentLayoutStateTest.TestApplication.class)
public class ContentLayoutStateTest {
    @Test
    public void savedListAndRatingRangeStayInSyncWhenTheLiveListChanges() {
        TestHelper original = createHelper();
        original.load(11, 2);
        Bundle state = (Bundle) original.saveInstanceState(null);
        original.load(22, 1);

        TestHelper restored = createHelper();
        restored.restoreInstanceState(state);
        assertEquals(0, restored.requests);
        assertEquals(11L, restored.getData().get(0).gid);
        assertEquals(2, restored.getLoadedSourcePages());
        assertTrue(restored.getLoadedRangeData(1, null).isEmpty());
        assertEquals(11L, restored.getLoadedRangeData(2, null).get(0).gid);
    }

    @Test
    public void invalidPageBoundariesClearTheRatingRangeBeforeRefreshing() {
        TestHelper original = createHelper();
        original.load(11, 2);
        Bundle state = (Bundle) original.saveInstanceState(null);
        state.remove("page_divider");

        TestHelper restored = createHelper();
        restored.restoreInstanceState(state);
        assertEquals(1, restored.requests);
        assertTrue(restored.getData().isEmpty());
        assertFalse(restored.isLoadedFromStart());
        assertEquals(0, restored.getLoadedSourcePages());
        assertNull(restored.getOldestLoadedPosted());
        assertNull(restored.nextHref);
    }

    @Test
    public void cursorPagesRestoreWithoutRefreshingAndKeepTheNextCursor() {
        TestHelper original = createHelper();
        original.firstRefresh();
        original.deliverPage(11, 1, -1, "next");
        assertTrue(original.requestNextPage());
        original.deliverPage(22, 1, -1, "following");
        Bundle state = (Bundle) original.saveInstanceState(null);

        TestHelper restored = createHelper();
        restored.restoreInstanceState(state);
        assertEquals(0, restored.requests);
        assertEquals(2, restored.getData().size());
        assertEquals(22L, restored.getData().get(1).gid);
        assertEquals(2, restored.getLoadedSourcePages());
        assertEquals(1, restored.getLoadedRangeData(1, null).size());
        assertEquals("following", restored.nextHref);
        assertTrue(restored.requestNextPage());
        assertEquals(1, restored.requests);
        restored.deliverPage(33, 1, -1, null);
        assertEquals(3, restored.getData().size());
        assertFalse(restored.hasNextPage());
    }

    @Test
    public void releasingTheSavedStateDropsTheParkedSnapshotAndRestoreRefreshes() {
        TestHelper original = createHelper();
        original.load(11, 1);
        Bundle state = (Bundle) original.saveInstanceState(null);
        assertEquals(1, globalStuffCount());

        original.releaseSavedData();
        assertEquals(0, globalStuffCount());
        original.releaseSavedData();

        TestHelper restored = createHelper();
        restored.restoreInstanceState(state);
        assertTrue(restored.getData().isEmpty());
        assertEquals(1, restored.requests);
    }

    @Test
    public void sceneReleasesItsParkedListOnlyWhenItLeavesForGood() {
        ActivityController<FragmentActivity> controller =
                Robolectric.buildActivity(FragmentActivity.class).setup();
        FragmentManager fm = controller.get().getSupportFragmentManager();

        // Without a release, removing a scene leaves its list in the application.
        fm.beginTransaction().add(android.R.id.content, ListScene.create(false), "leaky").commitNow();
        fm.beginTransaction().remove(fm.findFragmentByTag("leaky")).commitNow();
        assertEquals(1, globalStuffCount());
        clearGlobalStuff();

        fm.beginTransaction().add(android.R.id.content, ListScene.create(true), "scene").commitNow();
        ListScene scene = (ListScene) fm.findFragmentByTag("scene");
        fm.beginTransaction().detach(scene).commitNow();
        assertEquals(1, globalStuffCount());
        fm.beginTransaction().attach(scene).commitNow();
        assertEquals(0, globalStuffCount());
        assertEquals(11L, scene.helper.getData().get(0).gid);

        // A recreated activity still restores the list parked by the destroyed one.
        fm.beginTransaction().detach(scene).commitNow();
        controller.recreate();
        fm = controller.get().getSupportFragmentManager();
        scene = (ListScene) fm.findFragmentByTag("scene");
        fm.beginTransaction().attach(scene).commitNow();
        assertEquals(0, globalStuffCount());
        assertEquals(11L, scene.helper.getData().get(0).gid);

        fm.beginTransaction().detach(scene).commitNow();
        fm.beginTransaction().remove(scene).commitNow();
        assertEquals(0, globalStuffCount());

        fm.beginTransaction().add(android.R.id.content, ListScene.create(true), "last").commitNow();
        fm.beginTransaction().detach(fm.findFragmentByTag("last")).commitNow();
        controller.get().finish();
        controller.pause().stop().destroy();
        assertEquals(0, globalStuffCount());
    }

    private static Map<?, ?> globalStuff() {
        return ReflectionHelpers.getField(RuntimeEnvironment.getApplication(), "mGlobalStuffMap");
    }

    private static int globalStuffCount() {
        return globalStuff().size();
    }

    private static void clearGlobalStuff() {
        globalStuff().clear();
    }

    public static class ListScene extends SceneFragment {
        private static final String KEY_RELEASE = "release";
        private static final String KEY_LOADED = "loaded";
        TestHelper helper;
        private boolean loaded;

        static ListScene create(boolean release) {
            ListScene scene = new ListScene();
            Bundle args = new Bundle();
            args.putBoolean(KEY_RELEASE, release);
            scene.setArguments(args);
            return scene;
        }

        @Override
        public void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            loaded = savedInstanceState != null && savedInstanceState.getBoolean(KEY_LOADED);
        }

        @Override
        public void onSaveInstanceState(@NonNull Bundle outState) {
            super.onSaveInstanceState(outState);
            outState.putBoolean(KEY_LOADED, loaded);
        }

        @Override
        public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                                 Bundle savedInstanceState) {
            Context context = new ContextThemeWrapper(requireContext(), R.style.AppTheme);
            ContentLayout layout = new ContentLayout(context);
            layout.setId(R.id.content_layout);
            helper = new TestHelper(context);
            layout.setHelper(helper);
            // Later views get other data, so the first list can only come back through a restore.
            helper.load(loaded ? 99 : 11, 1);
            loaded = true;
            return layout;
        }

        @Override
        public void onDestroy() {
            if (requireArguments().getBoolean(KEY_RELEASE) && isLeavingForGood()) {
                helper.releaseSavedData();
            }
            super.onDestroy();
        }
    }

    private static TestHelper createHelper() {
        Context context = new ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.AppTheme);
        TestHelper helper = new TestHelper(context);
        new ContentLayout(context).setHelper(helper);
        return helper;
    }

    public static class TestApplication extends EhApplication {
        @Override public void onCreate() {
            ReflectionHelpers.setStaticField(Settings.class, "sSettingsPre",
                    getSharedPreferences("content-layout-test", MODE_PRIVATE));
        }
    }

    private static class TestHelper extends ContentLayout.ContentHelper<GalleryInfo> {
        private final Context context;
        private int taskId;
        private int requests;

        TestHelper(Context context) {
            this.context = context;
        }

        void load(long gid, int sourcePages) {
            firstRefresh();
            deliverPage(gid, sourcePages, 5, "next");
        }

        void deliverPage(long gid, int sourcePages, int pages, String nextHref) {
            GalleryListParser.Result result = new GalleryListParser.Result();
            result.pages = pages;
            result.nextPage = -1;
            result.nextHref = nextHref;
            result.rawTailPosted = "2026-11-30";
            result.sourcePages = sourcePages;
            GalleryInfo gallery = new GalleryInfo();
            gallery.gid = gid;
            onGetPageData(taskId, result, new ArrayList<>(List.of(gallery)));
        }

        @Override protected Context getContext() { return context; }
        @Override protected void getPageData(int taskId, int type, int page) {
            this.taskId = taskId;
            requests++;
        }
        @Override protected void getPageData(int taskId, int type, int page, String append) {
            getPageData(taskId, type, page);
        }
        @Override protected void getExPageData(int action, int taskId, int page) {
            this.taskId = taskId;
            requests++;
        }
        @Override protected void notifyDataSetChanged() {}
        @Override protected void notifyItemRangeRemoved(int position, int count) {}
        @Override protected void notifyItemRangeInserted(int position, int count) {}
        @Override protected boolean isDuplicate(GalleryInfo first, GalleryInfo second) {
            return first.gid == second.gid;
        }
    }
}
