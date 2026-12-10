package com.hippo.ehviewer.ui.fragment;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;

import androidx.fragment.app.FragmentActivity;
import androidx.preference.PreferenceManager;
import androidx.preference.TwoStatePreference;

import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.ui.MainActivity;
import com.hippo.ehviewer.ui.scene.history.GalleryUpdateHistoryScene;
import com.hippo.ehviewer.ui.scene.history.ReadingHistoryScene;
import com.hippo.ehviewer.ui.scene.watchlater.WatchLaterScene;
import com.hippo.preference.ListPreference;
import com.hippo.scene.StageActivity;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 28, manifest = Config.NONE, qualifiers = "zh-rCN")
public class HistoryFragmentTest {
    private FragmentActivity host;
    private HistoryFragment fragment;

    @Before public void setUp() {
        PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.getApplication())
                .edit().clear()
                .putBoolean(Settings.KEY_RECORD_READING_HISTORY, false)
                .putBoolean(Settings.KEY_SHOW_VIEWED_GALLERIES, false)
                .putString(Settings.KEY_READING_HISTORY_SIZE, "500")
                .putString(Settings.KEY_GALLERY_UPDATE_RECORD_LIMIT, "200")
                .commit();
        Settings.initialize(RuntimeEnvironment.getApplication());
        host = Robolectric.buildActivity(FragmentActivity.class).setup().get();
        host.setTheme(R.style.AppTheme_Settings);
        fragment = new HistoryFragment();
        host.getSupportFragmentManager().beginTransaction().add(fragment, "history").commitNow();
    }

    @Test public void movedPreferencesKeepExistingValuesAndNotifyGalleryRefresh() {
        TwoStatePreference recording = fragment.findPreference(Settings.KEY_RECORD_READING_HISTORY);
        TwoStatePreference viewed = fragment.findPreference(Settings.KEY_SHOW_VIEWED_GALLERIES);
        assertFalse(recording.isChecked());
        assertFalse(viewed.isChecked());
        assertEquals("500", ((ListPreference) fragment.findPreference(
                Settings.KEY_READING_HISTORY_SIZE)).getValue());
        assertEquals("200", ((ListPreference) fragment.findPreference(
                Settings.KEY_GALLERY_UPDATE_RECORD_LIMIT)).getValue());
        assertTrue(recording.callChangeListener(true));
        recording.setChecked(true);
        assertTrue(Settings.isReadingHistoryEnabled());
        assertEquals(Activity.RESULT_OK, shadowOf(host).getResultCode());
        host.setResult(Activity.RESULT_CANCELED);
        assertTrue(viewed.callChangeListener(true));
        viewed.setChecked(true);
        assertTrue(Settings.getShowViewedGalleries());
        assertEquals(Activity.RESULT_OK, shadowOf(host).getResultCode());
    }

    @Test public void readingHistoryOpensEvenWhenRecordingIsDisabled() {
        fragment.findPreference("view_reading_history").performClick();
        assertHistoryIntent(ReadingHistoryScene.class);
        assertFalse(Settings.isReadingHistoryEnabled());
    }

    @Test public void updateHistoryOpensExistingRecordPage() {
        fragment.findPreference("view_gallery_update_history").performClick();
        assertHistoryIntent(GalleryUpdateHistoryScene.class);
    }

    @Test public void sidebarButtonListsFollowTheirSwitchesAndPersist() {
        TwoStatePreference recording = fragment.findPreference(Settings.KEY_RECORD_READING_HISTORY);
        ListPreference reading = fragment.findPreference(Settings.KEY_READING_HISTORY_SIDEBAR);
        ListPreference updates = fragment.findPreference(Settings.KEY_UPDATE_HISTORY_SIDEBAR);
        ListPreference watchLater = fragment.findPreference(Settings.KEY_WATCH_LATER_SIDEBAR);
        assertSame(recording, recording.getParent().getPreference(0));
        assertSame(reading, reading.getParent().getPreference(1));
        assertSame(updates, updates.getParent().getPreference(0));
        assertSame(watchLater, watchLater.getParent().getPreference(0));
        assertEquals("稍后再看", watchLater.getParent().getTitle().toString());
        assertEquals("在侧边栏显示按钮", reading.getTitle().toString());
        assertArrayEquals(new CharSequence[]{"不显示", "独立显示", "放进“历史”下拉菜单"},
                reading.getEntries());
        // Recording was off, which used to hide the button too.
        assertEquals("0", reading.getValue());
        assertEquals("不显示", reading.getSummary().toString());
        assertEquals("0", updates.getValue());
        assertEquals("1", watchLater.getValue());
        assertEquals("独立显示", watchLater.getSummary().toString());
        assertTrue(watchLater.callChangeListener("2"));
        watchLater.setValue("2");
        assertEquals(Settings.SIDEBAR_BUTTON_IN_HISTORY, Settings.getWatchLaterSidebar());
        assertTrue(Settings.isHistorySidebarGrouped());
        assertEquals(Activity.RESULT_OK, shadowOf(host).getResultCode());
        assertNull(fragment.findPreference("collapse_history_in_sidebar"));
        assertNull(fragment.findPreference("show_update_history_in_sidebar"));
    }

    @Test public void watchLaterOpensItsList() {
        assertEquals("可长按“稍后再看”按钮进入",
                fragment.findPreference("view_watch_later").getSummary().toString());
        fragment.findPreference("view_watch_later").performClick();
        assertHistoryIntent(WatchLaterScene.class);
    }

    private void assertHistoryIntent(Class<?> scene) {
        Intent intent = shadowOf(host).getNextStartedActivity();
        assertNotNull(intent);
        assertEquals(MainActivity.class.getName(), intent.getComponent().getClassName());
        assertEquals(StageActivity.ACTION_START_SCENE, intent.getAction());
        assertEquals(scene.getName(), intent.getStringExtra(StageActivity.KEY_SCENE_NAME));
        assertTrue((intent.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TOP) != 0);
        assertTrue((intent.getFlags() & Intent.FLAG_ACTIVITY_SINGLE_TOP) != 0);
        assertTrue(host.isFinishing());
    }
}
