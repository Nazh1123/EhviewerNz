package com.hippo.ehviewer.ui.dialog;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.RadioGroup;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.ui.fragment.SubscriptionUpdatePreferences;
import com.hippo.ehviewer.widget.RatingFilterControl;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DialogActionLayoutTest {
    private Activity activity;

    @Before public void setUp() {
        Settings.initialize(RuntimeEnvironment.getApplication());
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
    }

    @Test public void ratingAndSubscriptionActionsFitOneRowAcrossLanguagesAndFontSizes() throws Exception {
        for (String language : new String[]{"en", "de", "es", "fr", "ja", "ko", "th", "zh-CN", "zh-TW", "zh-HK"}) {
            for (float scale : new float[]{1f, 1.3f}) {
                Configuration config = new Configuration(activity.getResources().getConfiguration());
                config.setLocale(Locale.forLanguageTag(language));
                config.fontScale = scale;
                Context context = new ContextThemeWrapper(activity.createConfigurationContext(config), R.style.AppTheme);
                for (boolean subscription : new boolean[]{false, true}) {
                    AlertDialog dialog;
                    if (subscription) {
                        dialog = SubscriptionUpdatePreferences.showDialog(context, () -> {}, () -> {}, () -> {});
                    } else {
                        View content = LayoutInflater.from(context).inflate(R.layout.gallery_rating_sort_dialog, null);
                        new RatingFilterControl(content, 275, ignored -> {});
                        dialog = new AlertDialog.Builder(context)
                                .setTitle(R.string.gallery_rating_sort).setView(content)
                                .setNeutralButton(R.string.dialog_action_restore, null)
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(R.string.gallery_rating_sort_execute, null).create();
                        dialog.show();
                        DialogActionLayout.placeNeutralAtStart(dialog);
                    }
                    ViewGroup decor = layout(dialog, context);
                    String description = language + " scale=" + scale + " subscription=" + subscription;
                    if (subscription) assertSubscriptionActions(dialog, decor, description);
                    else assertRatingActions(dialog, decor, description);
                    if ((language.equals("en") && scale == 1f) || (language.equals("de") && scale == 1.3f)) {
                        save(decor, (subscription ? "subscription-" : "rating-") + language + ".png");
                    }
                    dialog.dismiss();
                }
            }
        }
    }

    private void assertSubscriptionActions(AlertDialog dialog, ViewGroup decor, String description) {
        int[] ids = {R.id.subscription_update_settings_action, R.id.subscription_update_manage_action,
                R.id.subscription_update_cancel_action, R.id.subscription_update_confirm_action};
        int[] labels = {R.string.settings, R.string.manage_subscription_bookmarks,
                android.R.string.cancel, android.R.string.ok};
        int minSize = Math.round(48 * decor.getResources().getDisplayMetrics().density);
        Rect previous = null;
        for (int i = 0; i < ids.length; i++) {
            ImageButton button = dialog.findViewById(ids[i]);
            assertNotNull(description, button.getDrawable());
            CharSequence label = button.getContext().getText(labels[i]);
            assertEquals(description, label, button.getContentDescription());
            assertEquals(description, label, button.getTooltipText());
            Rect position = bounds(decor, button);
            assertEquals(description, minSize, position.width());
            assertEquals(description, minSize, position.height());
            assertTrue(description, position.left >= 0 && position.right <= decor.getWidth());
            assertTrue(description, position.bottom <= decor.getHeight());
            if (previous != null) {
                assertEquals(description, previous.top, position.top);
                assertTrue(description, previous.right <= position.left);
            }
            previous = position;
        }
    }

    private void assertRatingActions(AlertDialog dialog, ViewGroup decor, String description) {
        Button neutral = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        Button cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        Button confirm = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        Rect n = bounds(decor, neutral), c = bounds(decor, cancel), p = bounds(decor, confirm);
        assertEquals(description, n.exactCenterY(), c.exactCenterY(), 1f);
        assertTrue(description, n.right <= c.left);
        assertEquals(description, c.exactCenterY(), p.exactCenterY(), 1f);
        assertTrue(description, c.right <= p.left);
        ViewGroup panel = (ViewGroup) neutral.getParent();
        assertEquals(description, panel.getPaddingLeft(), neutral.getLeft());
        assertEquals(neutral.getContext().getString(R.string.dialog_action_restore), neutral.getText().toString());
        Rect panelBounds = bounds(decor, panel);
        assertTrue(description + " buttons=" + n + "," + c + "," + p + " panel=" + panelBounds,
                n.left >= panelBounds.left && p.right <= panelBounds.right - panel.getPaddingRight());
        assertTrue(description, p.bottom <= decor.getHeight());
        for (Button button : new Button[]{neutral, cancel, confirm}) {
            assertEquals(description, 1, button.getLineCount());
            assertTrue(description + " clipped button: " + button.getText(),
                    button.getLayout().getLineWidth(0) <= button.getWidth()
                            - button.getCompoundPaddingLeft() - button.getCompoundPaddingRight() + 1);
            assertTrue(description, button.getLayout().getHeight() <= button.getHeight()
                    - button.getCompoundPaddingTop() - button.getCompoundPaddingBottom());
            for (int line = 0; line < button.getLineCount(); line++) {
                assertEquals(description, 0, button.getLayout().getEllipsisCount(line));
            }
        }
    }

    @Test public void movingButtonsPreservesCallbacksAndAutomaticDismissal() {
        AtomicInteger restored = new AtomicInteger();
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setMessage("Dialog content")
                .setNeutralButton(R.string.dialog_action_restore, (d, which) -> restored.incrementAndGet())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null).create();
        dialog.show();
        android.text.method.TransformationMethod transformation = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
                .getTransformationMethod();
        DialogActionLayout.placeNeutralAtStart(dialog);
        assertSame(transformation, dialog.getButton(AlertDialog.BUTTON_NEUTRAL).getTransformationMethod());
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(1, restored.get());
        assertFalse(dialog.isShowing());
    }

    @Test public void ratingStepButtonsContrastWithBlackDialogBackground() throws Exception {
        Context context = new ContextThemeWrapper(activity, R.style.AppTheme_Black);
        View content = LayoutInflater.from(context).inflate(R.layout.gallery_rating_sort_dialog, null);
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.gallery_rating_sort).setView(content)
                .setPositiveButton(R.string.gallery_rating_sort_execute, null).show();
        RadioGroup range = content.findViewById(R.id.rating_sort_range);
        for (int selection : new int[]{R.id.rating_sort_loaded, R.id.rating_sort_pages, R.id.rating_sort_months}) {
            range.check(selection);
            for (int id : new int[]{R.id.rating_sort_page_decrease, R.id.rating_sort_page_increase,
                    R.id.rating_sort_month_decrease, R.id.rating_sort_month_increase}) {
                Button step = content.findViewById(id);
                assertTrue(ColorUtils.calculateContrast(step.getCurrentTextColor(), Color.BLACK) >= 4.5);
            }
        }
        save(layout(dialog, context), "rating-black.png");
        dialog.dismiss();
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    public void blackDialogOutlineIsOneDpAndLimitedToBlackTheme() throws Exception {
        Context black = new ContextThemeWrapper(activity, R.style.AppTheme_Black);
        AlertDialog subscription = SubscriptionUpdatePreferences.showDialog(black, () -> {}, () -> {}, () -> {});
        try {
            ViewGroup decor = layout(subscription, black);
            assertBlackDialogOutline(decor);
            save(decor, "subscription-black.png");
        } finally {
            subscription.dismiss();
        }

        android.app.AlertDialog framework = new android.app.AlertDialog.Builder(black)
                .setTitle(R.string.gallery_history_title)
                .setSingleChoiceItems(new String[]{"Version 1", "Version 2"}, 0, null)
                .show();
        try {
            assertBlackDialogOutline(layout(framework, black));
        } finally {
            framework.dismiss();
        }

        for (int theme : new int[]{R.style.AppTheme, R.style.AppTheme_Dark}) {
            Context context = new ContextThemeWrapper(activity, theme);
            Context compat = new AlertDialog.Builder(context).getContext();
            Context nativeDialog = new android.app.AlertDialog.Builder(context).getContext();
            for (Context dialog : new Context[]{compat, nativeDialog}) {
                TypedValue background = new TypedValue();
                assertTrue(dialog.getTheme().resolveAttribute(android.R.attr.windowBackground, background, true));
                assertNotEquals(R.drawable.dialog_background_black, background.resourceId);
            }
        }
    }

    private void assertBlackDialogOutline(ViewGroup decor) {
        Rect padding = new Rect();
        assertTrue(decor.getBackground().getPadding(padding));
        assertEquals(new Rect(16, 16, 16, 16), padding);
        Bitmap bitmap = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            decor.draw(new Canvas(bitmap));
            int middle = bitmap.getWidth() / 2;
            assertEquals(0xff262626, bitmap.getPixel(middle, padding.top));
            assertEquals(Color.BLACK, bitmap.getPixel(middle, padding.top + 1));
            assertEquals(0xff262626, bitmap.getPixel(middle, bitmap.getHeight() - padding.bottom - 1));
        } finally {
            bitmap.recycle();
        }
    }

    private ViewGroup layout(Dialog dialog, Context context) {
        int width = Math.round(320 * context.getResources().getDisplayMetrics().density);
        int height = Math.round(640 * context.getResources().getDisplayMetrics().density);
        dialog.getWindow().setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
        ViewGroup decor = (ViewGroup) dialog.getWindow().getDecorView();
        ShadowLooper.idleMainLooper();
        decor.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST));
        decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
        return decor;
    }

    private Rect bounds(ViewGroup root, View view) {
        Rect rect = new Rect();
        view.getDrawingRect(rect);
        root.offsetDescendantRectToMyCoords(view, rect);
        return rect;
    }

    private void save(View view, String name) throws Exception {
        File directory = new File("build/qa-dialog-layout");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        try (FileOutputStream output = new FileOutputStream(new File(directory, name))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        }
        bitmap.recycle();
    }
}
