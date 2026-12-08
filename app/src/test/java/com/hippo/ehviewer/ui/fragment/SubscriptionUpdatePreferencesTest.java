package com.hippo.ehviewer.ui.fragment;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.FragmentActivity;
import androidx.preference.EditTextPreference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.TwoStatePreference;

import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 28, manifest = Config.NONE)
public class SubscriptionUpdatePreferencesTest {
    private Activity activity;
    private AtomicInteger saves;
    private AtomicInteger managements;

    @Before
    public void setUp() {
        Settings.initialize(RuntimeEnvironment.getApplication());
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES, false);
        Settings.putBoolean("subscription_homepage_scan", false);
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES_EH, true);
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES_BOOKMARK, true);
        Settings.putString(Settings.KEY_AUTO_SUBSCRIPTION_UPDATE_INTERVAL, "60");
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        saves = new AtomicInteger();
        managements = new AtomicInteger();
    }

    @Test
    public void parentSwitchControlsAllThreeChildrenAndCancelDoesNotPersistEdits() {
        AlertDialog dialog = SubscriptionUpdatePreferences.showDialog(activity,
                saves::incrementAndGet, managements::incrementAndGet, () -> fail("Settings opened"));
        SwitchCompat automatic = dialog.findViewById(R.id.auto_subscription_updates);
        SwitchCompat eh = dialog.findViewById(R.id.auto_subscription_updates_eh);
        SwitchCompat bookmark = dialog.findViewById(R.id.auto_subscription_updates_bookmark);
        EditText interval = dialog.findViewById(R.id.auto_subscription_update_interval);
        TextView intervalLabel = dialog.findViewById(R.id.auto_subscription_update_interval_label);
        assertEquals(bookmark.getTextSize(), intervalLabel.getTextSize(), 0.01f);
        assertEquals(bookmark.getTextSize(), interval.getTextSize(), 0.01f);
        assertEquals(bookmark.getCurrentTextColor(), intervalLabel.getCurrentTextColor());
        assertEquals(bookmark.getCurrentTextColor(), interval.getCurrentTextColor());
        assertFalse(eh.isEnabled());
        assertFalse(bookmark.isEnabled());
        assertFalse(interval.isEnabled());
        assertEquals("60", interval.getText().toString());
        automatic.setChecked(true);
        assertTrue(eh.isEnabled());
        assertTrue(bookmark.isEnabled());
        assertTrue(interval.isEnabled());
        assertEquals(bookmark.getCurrentTextColor(), intervalLabel.getCurrentTextColor());
        assertEquals(bookmark.getCurrentTextColor(), interval.getCurrentTextColor());
        eh.setChecked(false);
        interval.setText("15");
        dialog.findViewById(R.id.subscription_update_cancel_action).performClick();
        ShadowLooper.idleMainLooper();
        assertFalse(Settings.getAutoSubscriptionUpdates());
        assertTrue(Settings.getAutoSubscriptionUpdatesEh());
        assertEquals(60, Settings.getAutoSubscriptionUpdateIntervalMinutes());
        assertEquals(0, saves.get());
    }

    @Test
    public void invalidIntervalKeepsDialogOpenAndValidSaveUpdatesAllSharedSettings() {
        AlertDialog dialog = SubscriptionUpdatePreferences.showDialog(activity,
                saves::incrementAndGet, managements::incrementAndGet, () -> fail("Settings opened"));
        ((SwitchCompat) dialog.findViewById(R.id.auto_subscription_updates)).setChecked(true);
        ((SwitchCompat) dialog.findViewById(R.id.auto_subscription_updates_eh)).setChecked(false);
        EditText interval = dialog.findViewById(R.id.auto_subscription_update_interval);
        interval.setText("0");
        dialog.findViewById(R.id.subscription_update_confirm_action).performClick();
        assertTrue(dialog.isShowing());
        assertNotNull(interval.getError());
        assertFalse(Settings.getAutoSubscriptionUpdates());
        assertEquals(0, saves.get());
        interval.setText("0015");
        dialog.findViewById(R.id.subscription_update_confirm_action).performClick();
        assertFalse(dialog.isShowing());
        assertTrue(Settings.getAutoSubscriptionUpdates());
        assertFalse(Settings.getAutoSubscriptionUpdatesEh());
        assertTrue(Settings.getAutoSubscriptionUpdatesBookmark());
        assertEquals("15", Settings.getString(Settings.KEY_AUTO_SUBSCRIPTION_UPDATE_INTERVAL, null));
        assertEquals(1, saves.get());
    }

    @Test
    public void forkPreferenceAndDialogReadAndWriteTheSameIntervalAndDependency() {
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES, true);
        FragmentActivity host = Robolectric.buildActivity(FragmentActivity.class).setup().get();
        host.setTheme(R.style.AppTheme);
        Harness fragment = new Harness();
        host.getSupportFragmentManager().beginTransaction().add(fragment, "settings").commitNow();
        EditTextPreference interval = fragment.findPreference(Settings.KEY_AUTO_SUBSCRIPTION_UPDATE_INTERVAL);
        assertEquals(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES, interval.getDependency());
        assertEquals("60", interval.getText());
        assertFalse(interval.callChangeListener("0"));
        assertEquals("60", interval.getText());
        interval.callChangeListener("0030");
        assertEquals("30", interval.getText());
        assertEquals(30, Settings.getAutoSubscriptionUpdateIntervalMinutes());
        AlertDialog dialog = SubscriptionUpdatePreferences.showDialog(activity,
                saves::incrementAndGet, managements::incrementAndGet, () -> fail("Settings opened"));
        assertEquals("30", ((EditText) dialog.findViewById(R.id.auto_subscription_update_interval))
                .getText().toString());
        dialog.dismiss();
        TwoStatePreference automatic = fragment.findPreference(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES);
        automatic.setChecked(false);
        assertFalse(interval.isEnabled());
        host.finish();
    }

    @Test public void homepageModeIsAbsentAndLegacyEnabledPreferenceIsIgnored() {
        Settings.putBoolean("subscription_homepage_scan", true);
        FragmentActivity host = Robolectric.buildActivity(FragmentActivity.class).setup().get();
        host.setTheme(R.style.AppTheme);
        Harness fragment = new Harness();
        host.getSupportFragmentManager().beginTransaction()
                .replace(android.R.id.content, fragment).commitNow();
        assertNull(fragment.findPreference("subscription_homepage_scan"));
        AlertDialog dialog = SubscriptionUpdatePreferences.showDialog(activity,
                saves::incrementAndGet, managements::incrementAndGet, () -> fail("Settings opened"));
        String resourcePackage = activity.getResources().getResourcePackageName(R.id.auto_subscription_updates);
        assertEquals(0, activity.getResources().getIdentifier("subscription_homepage_scan", "id", resourcePackage));
        dialog.findViewById(R.id.subscription_update_confirm_action).performClick();
        assertFalse(Settings.getAutoSubscriptionUpdates());
        assertEquals(1, saves.get());
        host.finish();
    }

    @Test
    public void managementOpensWithoutSavingPendingChangesEvenWhenIntervalIsInvalid() {
        AlertDialog dialog = SubscriptionUpdatePreferences.showDialog(activity,
                saves::incrementAndGet, managements::incrementAndGet, () -> fail("Settings opened"));
        ((SwitchCompat) dialog.findViewById(R.id.auto_subscription_updates)).setChecked(true);
        ((SwitchCompat) dialog.findViewById(R.id.auto_subscription_updates_eh)).setChecked(false);
        ((EditText) dialog.findViewById(R.id.auto_subscription_update_interval)).setText("0");
        dialog.findViewById(R.id.subscription_update_manage_action).performClick();
        ShadowLooper.idleMainLooper();
        assertFalse(dialog.isShowing());
        assertEquals(1, managements.get());
        assertEquals(0, saves.get());
        assertFalse(Settings.getAutoSubscriptionUpdates());
        assertTrue(Settings.getAutoSubscriptionUpdatesEh());
        assertEquals(60, Settings.getAutoSubscriptionUpdateIntervalMinutes());
    }

    public static class Harness extends PreferenceFragmentCompat {
        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            addPreferencesFromResource(R.xml.subscription_settings);
            SubscriptionUpdatePreferences.bind(this);
        }
    }
}
