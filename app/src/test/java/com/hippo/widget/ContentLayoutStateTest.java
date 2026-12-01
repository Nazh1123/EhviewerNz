package com.hippo.widget;

import android.content.Context;
import android.os.Bundle;
import android.view.ContextThemeWrapper;

import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.client.parser.GalleryListParser;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.List;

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
