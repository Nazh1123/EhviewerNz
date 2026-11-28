package com.hippo.ehviewer.ui;

import android.app.Application;
import android.content.Intent;
import android.preference.PreferenceManager;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.view.menu.MenuItemImpl;
import androidx.appcompat.widget.SwitchCompat;

import com.google.android.material.internal.NavigationMenuItemView;
import com.google.android.material.navigation.NavigationView;
import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.ui.fragment.SettingsHeaders;
import com.hippo.ehviewer.ui.fragment.SubscriptionFragment;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 28, manifest = Config.NONE)
public class SubscriptionNavigationVisibilityTest {
    public static class SettingsTestApplication extends EhApplication {
        @Override public void onCreate() { }
    }

    private MainActivity activity;
    private NavigationView navigation;

    @Before public void setUp() {
        PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.getApplication())
                .edit().clear().putBoolean("show_subscription_buttons", false).commit();
        Settings.initialize(RuntimeEnvironment.getApplication());
        Settings.putBoolean(Settings.KEY_SHOW_BOOKMARK_SUBSCRIPTION, true);
        activity = Robolectric.buildActivity(MainActivity.class).get();
        activity.setTheme(R.style.AppTheme_Main);
        navigation = new NavigationView(activity);
        navigation.inflateMenu(R.menu.nav_drawer_main);
        ReflectionHelpers.setField(activity, "mNavView", navigation);
        ReflectionHelpers.callInstanceMethod(activity, "initSubscriptionUpdateBadges");
    }

    private MenuItem item(int id) { return navigation.getMenu().findItem(id); }

    private NavigationMenuItemView bindRow(int id, String text) {
        TextView action = (TextView) item(id).getActionView();
        action.setText(text);
        action.setVisibility(View.VISIBLE);
        NavigationMenuItemView row = new NavigationMenuItemView(activity);
        row.initialize((MenuItemImpl) item(id), 0);
        assertNotNull(action.getParent());
        return row;
    }

    private void render() {
        ReflectionHelpers.callInstanceMethod(activity, "renderSubscriptionUpdateState");
    }

    @Test @Config(application = SettingsTestApplication.class)
    public void longPressUpdateSubscriptionSettingsOpensSubscriptionPageWithoutSavingDraft() {
        Settings.putBoolean(Settings.KEY_AUTO_SUBSCRIPTION_UPDATES, false);
        assertTrue(ReflectionHelpers.callInstanceMethod(activity, "onNavigationItemLongClick",
                ReflectionHelpers.ClassParameter.from(int.class, R.id.nav_update_subscription)));
        AlertDialog dialog = ReflectionHelpers.getField(activity, "mSubscriptionUpdateSettingsDialog");
        SwitchCompat automatic = dialog.findViewById(R.id.auto_subscription_updates);
        automatic.setChecked(true);
        dialog.findViewById(R.id.subscription_update_settings_action).performClick();
        ShadowLooper.idleMainLooper();
        assertFalse(dialog.isShowing());
        assertFalse(Settings.getAutoSubscriptionUpdates());

        Intent intent = Shadows.shadowOf(activity).getNextStartedActivityForResult().intent;
        assertEquals(SettingsActivity.class.getName(), intent.getComponent().getClassName());
        assertTrue(intent.getBooleanExtra(SettingsActivity.EXTRA_SUBSCRIPTIONS, false));
        try (var controller = Robolectric.buildActivity(SettingsActivity.class, intent).setup()) {
            SettingsActivity settings = controller.get();
            var fragments = settings.getSupportFragmentManager();
            fragments.executePendingTransactions();
            assertTrue(fragments.findFragmentById(R.id.settings) instanceof SubscriptionFragment);
            assertEquals(settings.getString(R.string.settings_fork_category_subscriptions),
                    settings.getSupportActionBar().getTitle());
            assertTrue(fragments.popBackStackImmediate());
            assertTrue(fragments.findFragmentById(R.id.settings) instanceof SettingsHeaders);
        }
    }

    @Test public void hidingUpdateRemovesCountdownBeforeItsRowIsReusedForHot() {
        NavigationMenuItemView row = bindRow(R.id.nav_update_subscription, "12:34");
        TextView countdown = (TextView) item(R.id.nav_update_subscription).getActionView();
        Settings.putSubscriptionButtonVisibility(Settings.KEY_SHOW_UPDATE_SUBSCRIPTION, false);
        render();
        assertFalse(item(R.id.nav_update_subscription).isVisible());
        assertNull(item(R.id.nav_update_subscription).getActionView());
        assertNull(countdown.getParent());
        assertEquals("", countdown.getText().toString());
        assertEquals(View.GONE, countdown.getVisibility());
        assertNull(ReflectionHelpers.getField(activity, "mSubscriptionUpdateCountdown"));
        row.initialize((MenuItemImpl) item(R.id.nav_whats_hot), 0);
        assertNull(row.findViewById(R.id.subscription_update_countdown));
        assertNull(item(R.id.nav_whats_hot).getActionView());
    }

    @Test public void reenablingUpdateInSameActivityCreatesAndBindsAFreshCountdown() {
        NavigationMenuItemView row = bindRow(R.id.nav_update_subscription, "12:34");
        View oldCountdown = item(R.id.nav_update_subscription).getActionView();
        Settings.putSubscriptionButtonVisibility(Settings.KEY_SHOW_UPDATE_SUBSCRIPTION, false);
        render();
        row.initialize((MenuItemImpl) item(R.id.nav_whats_hot), 0);
        Settings.putSubscriptionButtonVisibility(Settings.KEY_SHOW_UPDATE_SUBSCRIPTION, true);
        render();
        TextView countdown = (TextView) item(R.id.nav_update_subscription).getActionView();
        assertTrue(item(R.id.nav_update_subscription).isVisible());
        assertNotSame(oldCountdown, countdown);
        assertSame(countdown, ReflectionHelpers.getField(activity, "mSubscriptionUpdateCountdown"));
        assertEquals("", countdown.getText().toString());
        row.initialize((MenuItemImpl) item(R.id.nav_update_subscription), 0);
        assertSame(countdown, row.findViewById(R.id.subscription_update_countdown));
    }

    @Test public void hidingEhRemovesItsBadgeAndLeavesOtherRowsVisible() {
        NavigationMenuItemView row = bindRow(R.id.nav_subscription, "42");
        View ehBadge = item(R.id.nav_subscription).getActionView();
        int[] ids = {R.id.nav_bookmark_subscription, R.id.nav_global_subscription,
                R.id.nav_update_subscription};
        View[] actions = new View[ids.length];
        for (int i = 0; i < ids.length; i++) actions[i] = item(ids[i]).getActionView();
        Settings.putSubscriptionButtonVisibility(Settings.KEY_SHOW_EH_SUBSCRIPTION, false);
        render();
        assertFalse(item(R.id.nav_subscription).isVisible());
        assertNull(item(R.id.nav_subscription).getActionView());
        assertNull(ReflectionHelpers.getField(activity, "mEhSubscriptionBadge"));
        assertEquals(View.GONE, ehBadge.getVisibility());
        assertNull(ehBadge.getParent());
        for (int i = 0; i < ids.length; i++) {
            assertTrue(item(ids[i]).isVisible());
            assertSame(actions[i], item(ids[i]).getActionView());
        }
        row.initialize((MenuItemImpl) item(R.id.nav_whats_hot), 0);
        assertNull(row.findViewById(R.id.subscription_update_badge));
        Settings.putSubscriptionButtonVisibility(Settings.KEY_SHOW_EH_SUBSCRIPTION, true);
        render();
        assertTrue(item(R.id.nav_subscription).isVisible());
        assertNotSame(ehBadge, item(R.id.nav_subscription).getActionView());
        row.initialize((MenuItemImpl) item(R.id.nav_subscription), 0);
        assertNotNull(row.findViewById(R.id.subscription_update_badge));
    }

    @Test public void reenablingOnlyUpdateLeavesOtherSubscriptionsHidden() {
        String[] keys = {Settings.KEY_SHOW_EH_SUBSCRIPTION, Settings.KEY_SHOW_BOOKMARK_SUBSCRIPTION,
                Settings.KEY_SHOW_GLOBAL_SUBSCRIPTION, Settings.KEY_SHOW_UPDATE_SUBSCRIPTION};
        int[] ids = {R.id.nav_subscription, R.id.nav_bookmark_subscription,
                R.id.nav_global_subscription, R.id.nav_update_subscription};
        for (String key : keys) Settings.putSubscriptionButtonVisibility(key, false);
        render();
        for (int id : ids) {
            assertFalse(item(id).isVisible());
            assertNull(item(id).getActionView());
        }
        Settings.putSubscriptionButtonVisibility(Settings.KEY_SHOW_UPDATE_SUBSCRIPTION, true);
        render();
        assertTrue(item(R.id.nav_update_subscription).isVisible());
        assertNotNull(item(R.id.nav_update_subscription).getActionView());
        for (int i = 0; i < ids.length - 1; i++) assertFalse(item(ids[i]).isVisible());
    }
}
