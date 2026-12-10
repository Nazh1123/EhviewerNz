package com.hippo.ehviewer.ui.scene.gallery.detail;

import android.app.Activity;
import android.app.Application;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.hippo.ehviewer.R;
import com.hippo.ehviewer.download.GalleryUpdateRecord;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 28, manifest = Config.NONE)
public class GalleryUpdateLogDialogTest {
    private GalleryUpdateRecord record(boolean complete) {
        return record(complete, true);
    }

    private GalleryUpdateRecord record(boolean complete, boolean hasTokens) {
        return record(complete, hasTokens, new int[]{99,100,101,102,103,104,105,106,107,119,120});
    }

    private GalleryUpdateRecord record(boolean complete, boolean hasTokens, int[] additions) {
        return record(complete, hasTokens, additions, List.of(), complete);
    }

    private GalleryUpdateRecord record(boolean complete, boolean hasTokens, int[] additions,
                                       List<GalleryUpdateRecord.SourceDeletion> deletions, boolean additionsKnown) {
        return record(complete, hasTokens, additions, deletions, additionsKnown, false);
    }

    private GalleryUpdateRecord record(boolean complete, boolean hasTokens, int[] additions,
                                       List<GalleryUpdateRecord.SourceDeletion> deletions,
                                       boolean additionsKnown, boolean localCoverage) {
        return ReflectionHelpers.callConstructor(GalleryUpdateRecord.class,
                ReflectionHelpers.ClassParameter.from(long.class, 200L),
                ReflectionHelpers.ClassParameter.from(long.class, 100L),
                ReflectionHelpers.ClassParameter.from(long.class, 1791076310000L),
                ReflectionHelpers.ClassParameter.from(int.class, 100),
                ReflectionHelpers.ClassParameter.from(int.class, 121),
                ReflectionHelpers.ClassParameter.from(boolean.class, complete),
                ReflectionHelpers.ClassParameter.from(int[].class, additions),
                ReflectionHelpers.ClassParameter.from(int[].class, new int[]{0,1}),
                ReflectionHelpers.ClassParameter.from(int.class, 0),
                ReflectionHelpers.ClassParameter.from(String.class, ""),
                ReflectionHelpers.ClassParameter.from(String.class, ""),
                ReflectionHelpers.ClassParameter.from(long[].class, new long[0]),
                ReflectionHelpers.ClassParameter.from(long.class, 50L),
                ReflectionHelpers.ClassParameter.from(String[].class, hasTokens
                        ? IntStream.range(0, 121).mapToObj(i -> "token" + i).toArray(String[]::new)
                        : new String[0]),
                ReflectionHelpers.ClassParameter.from(String.class, "gallery-token"),
                ReflectionHelpers.ClassParameter.from(List.class, deletions),
                ReflectionHelpers.ClassParameter.from(boolean.class, additionsKnown),
                ReflectionHelpers.ClassParameter.from(boolean.class, localCoverage));
    }

    @Test @Config(qualifiers = "zh-rCN")
    public void checkingRendersEmptyFieldsAndAllowsEarlyConfirmation() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        AtomicInteger confirms = new AtomicInteger();
        AtomicInteger dismisses = new AtomicInteger();
        var preview = new GalleryUpdateLogDialog.Preview(activity, 200, confirms::incrementAndGet,
                () -> fail("History opened"), () -> fail("Versions opened"), dismisses::incrementAndGet);
        View root = preview.dialog.getWindow().getDecorView();
        assertNotNull(findText(root, "更新预览"));
        assertNotNull(findText(root, activity.getString(R.string.gallery_update_log_added)));
        assertNotNull(findText(root, activity.getString(R.string.gallery_update_log_deleted)));
        assertTrue(checkingButton(root).isShown());
        assertTrue(root.findViewById(R.id.gallery_update_preview_spinner).isShown());
        assertNull(findText(root, "+0"));
        assertTrue(iconAction(root, R.id.gallery_update_log_history_action, R.string.gallery_update_log_history).isEnabled());
        assertTrue(iconAction(root, R.id.gallery_update_log_versions_action, R.string.gallery_update_log_versions).isEnabled());
        assertTrue(iconAction(root, R.id.gallery_update_log_close_action, R.string.gallery_update_preview_later).isEnabled());
        View confirm = findText(root, activity.getString(R.string.gallery_update_preview_confirm));
        assertNotNull(confirm);
        assertTrue(confirm.isEnabled());
        confirm.performClick();
        ShadowLooper.idleMainLooper();
        assertFalse(preview.dialog.isShowing());
        assertEquals(1, confirms.get());
        assertEquals(1, dismisses.get());
        activity.finish();
    }

    @Test public void previewCloseIconDismissesWithoutConfirmingOrOpeningHistory() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        AtomicInteger dismisses = new AtomicInteger();
        var preview = new GalleryUpdateLogDialog.Preview(activity, 200, () -> fail("Update confirmed"),
                () -> fail("History opened"), () -> fail("Versions opened"), dismisses::incrementAndGet);
        iconAction(preview.dialog.getWindow().getDecorView(), R.id.gallery_update_log_close_action,
                R.string.gallery_update_preview_later).performClick();
        ShadowLooper.idleMainLooper();
        assertFalse(preview.dialog.isShowing());
        assertEquals(1, dismisses.get());
        activity.finish();
    }

    @Test public void failedPreviewAllowsConfirmationAgainAfterStartingRetry() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        AtomicInteger confirms = new AtomicInteger();
        var preview = new GalleryUpdateLogDialog.Preview(activity, 200, confirms::incrementAndGet,
                () -> {}, () -> {}, () -> {});
        preview.failed("Comparison failed", preview::checking);
        View root = preview.dialog.getWindow().getDecorView();
        View confirm = root.findViewById(R.id.gallery_update_log_read_action);
        ImageButton cancel = checkingButton(root);
        assertFalse(cancel.isShown());
        assertFalse(root.findViewById(R.id.gallery_update_preview_spinner).isShown());
        assertFalse(confirm.isEnabled());
        confirm.performClick();
        assertEquals(0, confirms.get());
        findText(root, activity.getString(R.string.try_again)).performClick();
        assertTrue(cancel.isShown());
        assertTrue(root.findViewById(R.id.gallery_update_preview_spinner).isShown());
        assertTrue(confirm.isEnabled());
        confirm.performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(1, confirms.get());
        assertFalse(preview.dialog.isShowing());
        activity.finish();
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-mdpi")
    public void checkingCancelAndDeletionOnlyPreviewHaveDistinctActions() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        AtomicInteger confirms = new AtomicInteger();
        AtomicInteger dismisses = new AtomicInteger();
        var preview = new GalleryUpdateLogDialog.Preview(activity, 200, confirms::incrementAndGet,
                () -> {}, () -> {}, dismisses::incrementAndGet);
        checkingButton(preview.dialog.getWindow().getDecorView()).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(0, confirms.get());
        assertEquals(1, dismisses.get());
        preview = new GalleryUpdateLogDialog.Preview(activity, 200, confirms::incrementAndGet,
                () -> {}, () -> {}, dismisses::incrementAndGet);
        ShadowLooper.idleMainLooper();
        View root = preview.dialog.getWindow().getDecorView();
        ImageButton cancel = checkingButton(root);
        View title = findText(root, activity.getString(R.string.gallery_update_preview_title));
        ProgressBar spinner = root.findViewById(R.id.gallery_update_preview_spinner);
        View scroll = root.findViewById(R.id.gallery_update_log_scroll);
        int widthSpec = View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY);
        int heightSpec = View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.AT_MOST);
        root.measure(widthSpec, heightSpec);
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        ShadowLooper.idleMainLooper(350, TimeUnit.MILLISECONDS);
        savePreview(root, "preview-checking");
        assertEquals(48, cancel.getMeasuredWidth());
        assertEquals(48, cancel.getMeasuredHeight());
        assertTrue(spinner.isIndeterminate());
        assertEquals(22, spinner.getMeasuredWidth());
        Rect titleBounds = new Rect(), buttonBounds = new Rect(), scrollBounds = new Rect();
        assertTrue("Title must be visible", title.getGlobalVisibleRect(titleBounds));
        assertTrue("Cancel must be visible", cancel.getGlobalVisibleRect(buttonBounds));
        assertTrue("Page list must be visible", scroll.getGlobalVisibleRect(scrollBounds));
        assertTrue(titleBounds.right < buttonBounds.left);
        assertTrue(buttonBounds.bottom <= scrollBounds.top);
        assertEquals(titleBounds.centerY(), buttonBounds.centerY(), 1);
        int loadingHeight = root.getMeasuredHeight();
        preview.ready(record(true, true, new int[0]), "2026-11-26");
        root.measure(widthSpec, heightSpec);
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        savePreview(root, "preview-ready");
        assertFalse(cancel.isShown());
        assertFalse(spinner.isShown());
        assertEquals(loadingHeight, root.getMeasuredHeight());
        assertNotNull(findText(root, "+0"));
        assertNotNull(findText(root, "-2"));
        assertNotNull(findText(root, activity.getString(R.string.gallery_update_log_deleted) + "\u2003100[p100]"));
        assertNotNull(findText(root, "p1–2"));
        assertNull(findText(root, activity.getString(R.string.gallery_update_preview_totals, 100, 121)));
        root.findViewById(R.id.gallery_update_log_read_action).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(1, confirms.get());
        assertEquals(2, dismisses.get());
        activity.finish();
    }

    @Test public void previewAndLogRenderSameDeletionRowsAndKeepUnknownSeparateFromNone() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        GalleryUpdateRecord record = record(true, true, new int[0], List.of(
                new GalleryUpdateRecord.SourceDeletion(100, 4, 3, true, true, new int[]{0, 2, 3}),
                new GalleryUpdateRecord.SourceDeletion(90, 3, 3, false, true, new int[0]),
                new GalleryUpdateRecord.SourceDeletion(80, 3, -1, true, false, new int[0])), false);
        var preview = new GalleryUpdateLogDialog.Preview(activity, 200, () -> {}, () -> {}, () -> {}, () -> {});
        preview.ready(record, "2026-11-26");
        String rows = "100[p3]:p1,p3–4\n90[p3]:" + activity.getString(R.string.gallery_update_log_none)
                + "\n80[p—]:" + activity.getString(R.string.gallery_update_history_incomplete);
        assertNotNull(findText(preview.dialog.getWindow().getDecorView(), rows));
        assertNotNull(findText(preview.dialog.getWindow().getDecorView(),
                activity.getString(R.string.gallery_update_log_deleted)));
        assertNotNull(findText(preview.dialog.getWindow().getDecorView(), "+—"));
        preview.dialog.dismiss();
        AlertDialog log = GalleryUpdateLogDialog.show(activity, record, () -> fail("Cannot read"), () -> {}, () -> {});
        assertNotNull(findText(log.getWindow().getDecorView(), rows));
        assertFalse(log.findViewById(R.id.gallery_update_log_read_action).isEnabled());
        log.dismiss();
        activity.finish();
    }

    @Test @Config(qualifiers = "zh-rCN")
    public void rangeLogLabelsUpdatePagesAndEnablesReadingThem() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        GalleryUpdateRecord record = record(true, true, new int[]{8}, List.of(
                new GalleryUpdateRecord.SourceDeletion(100, 1159, 100, true, true, new int[0])), true, true);
        AtomicInteger reads = new AtomicInteger();
        AlertDialog log = GalleryUpdateLogDialog.show(activity, record, reads::incrementAndGet, () -> {}, () -> {});
        View decor = log.getWindow().getDecorView();
        assertNotNull(findText(decor, activity.getString(R.string.gallery_update_log_added)));
        assertNotNull(findText(decor, activity.getString(R.string.gallery_update_log_deleted) + "\u2003100[p100]"));
        assertNotNull(findText(decor, "+1"));
        assertNotNull(findText(decor, "p9"));
        assertNotNull(findText(decor, activity.getString(R.string.gallery_update_log_none)));
        assertEquals(View.GONE, log.findViewById(R.id.gallery_update_log_read_notice).getVisibility());
        assertTrue(GalleryUpdateLogDialog.historyName(activity, record, 1).toString().contains("+1"));
        TextView read = log.findViewById(R.id.gallery_update_log_read_action);
        assertEquals(activity.getString(R.string.gallery_read_updates), read.getText().toString());
        assertTrue(read.isEnabled());
        read.performClick();
        assertEquals(1, reads.get());
        log.dismiss();
        activity.finish();
    }

    @Test public void versionHistoryIsIdleUntilClickedAndLogUsesCorrectPageRanges() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        AtomicInteger historyLoads = new AtomicInteger();
        AlertDialog dialog = GalleryUpdateLogDialog.show(activity, record(true), historyLoads::incrementAndGet);
        ShadowLooper.idleMainLooper();
        assertEquals(0, historyLoads.get());
        String text = text(dialog.getWindow().getDecorView());
        assertTrue(text.contains(activity.getString(R.string.gallery_update_log_added)));
        assertTrue(text.contains(activity.getString(R.string.gallery_update_log_deleted)));
        assertTrue(text.contains("+11"));
        assertTrue(text.contains("-2"));
        assertTrue(text.contains("p100–108,p120–121"));
        assertTrue(text.contains("p1–2"));
        dialog.findViewById(R.id.gallery_update_log_versions_action).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(1, historyLoads.get());
        activity.finish();
    }

    @Test public void incompleteMetadataDisplaysNoticeInsteadOfDefinitiveCounts() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        AlertDialog dialog = GalleryUpdateLogDialog.show(activity, record(false), () -> {});
        String text = text(dialog.getWindow().getDecorView());
        assertTrue(text.contains(activity.getString(R.string.gallery_update_log_incomplete)));
        assertFalse(text.contains("p100"));
        dialog.dismiss(); activity.finish();
    }

    @Test public void fourActionsAreAvailableAndLocalActionsRunOnlyAfterClick() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        AtomicInteger reads = new AtomicInteger(), histories = new AtomicInteger(), versions = new AtomicInteger();
        AlertDialog dialog = GalleryUpdateLogDialog.show(activity, record(true), reads::incrementAndGet,
                histories::incrementAndGet, versions::incrementAndGet);
        assertEquals(0, reads.get() + histories.get() + versions.get());
        View decor = dialog.getWindow().getDecorView();
        assertNull(findText(decor, activity.getString(R.string.gallery_update_history_local_notice)));
        findText(decor, activity.getString(R.string.gallery_read_updates)).performClick();
        assertEquals(1, reads.get());
        iconAction(decor, R.id.gallery_update_log_history_action, R.string.gallery_update_log_history).performClick();
        assertEquals(1, histories.get());
        iconAction(decor, R.id.gallery_update_log_versions_action, R.string.gallery_update_log_versions).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(1, versions.get());
        assertFalse(dialog.isShowing());
        AlertDialog closable = GalleryUpdateLogDialog.show(activity, record(true), () -> fail("Read started"),
                () -> fail("History opened"), () -> fail("Versions opened"));
        iconAction(closable.getWindow().getDecorView(), R.id.gallery_update_log_close_action,
                android.R.string.ok).performClick();
        ShadowLooper.idleMainLooper();
        assertFalse(closable.isShowing());
        activity.finish();
    }

    @Test public void legacyRecordWithoutTokenSnapshotDisablesReadButKeepsHistoryAccessible() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        AtomicInteger reads = new AtomicInteger(), histories = new AtomicInteger();
        AlertDialog dialog = GalleryUpdateLogDialog.show(activity, record(true, false),
                reads::incrementAndGet, histories::incrementAndGet, () -> {});
        View decor = dialog.getWindow().getDecorView();
        View read = findText(decor, activity.getString(R.string.gallery_read_updates));
        assertFalse(read.isEnabled());
        TextView notice = decor.findViewById(R.id.gallery_update_log_read_notice);
        assertEquals(View.VISIBLE, notice.getVisibility());
        assertEquals(activity.getString(R.string.gallery_update_log_legacy_notice), notice.getText().toString());
        read.performClick();
        assertEquals(0, reads.get());
        View history = decor.findViewById(R.id.gallery_update_log_history_action);
        assertTrue(history.isEnabled());
        history.performClick();
        assertEquals(1, histories.get());
        dialog.dismiss(); activity.finish();
    }

    @Test public void historyRowsKeepNumberTimeAndColoredCountsInDialogList() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        CharSequence name = GalleryUpdateLogDialog.historyName(activity, record(true), 3);
        String time = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                .format(new java.util.Date(record(true).completedAt));
        assertEquals("3. " + time + "   +11 -2", name.toString());
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setItems(new CharSequence[]{name}, (ignored, index) -> {}).show();
        TextView row = (TextView) dialog.getListView().getAdapter().getView(0, null, dialog.getListView());
        assertTrue(row.getText() instanceof Spanned);
        Spanned label = (Spanned) row.getText();
        ForegroundColorSpan[] spans = label.getSpans(0, label.length(), ForegroundColorSpan.class);
        assertEquals(2, spans.length);
        assertEquals("+11", label.subSequence(label.getSpanStart(spans[0]), label.getSpanEnd(spans[0])).toString());
        assertEquals(activity.getColor(R.color.deep_green_600), spans[0].getForegroundColor());
        assertEquals("-2", label.subSequence(label.getSpanStart(spans[1]), label.getSpanEnd(spans[1])).toString());
        assertEquals(activity.getColor(R.color.red_500), spans[1].getForegroundColor());
        assertTrue(GalleryUpdateLogDialog.historyName(activity, record(false), 4).toString()
                .startsWith("4. " + time + " · "));
        // A known zero count is hidden, so only the deletions remain.
        assertEquals("5. " + time + "   -2", GalleryUpdateLogDialog.historyName(activity,
                record(true, true, new int[0]), 5).toString());
        dialog.dismiss(); activity.finish();
    }

    @Test public void incompleteOrUnavailableLocalUpdatesKeepHistoryAccessible() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        AlertDialog dialog = GalleryUpdateLogDialog.show(activity, record(false), () -> fail("Cannot read"),
                () -> {}, () -> {});
        assertFalse(findText(dialog.getWindow().getDecorView(),
                activity.getString(R.string.gallery_read_updates)).isEnabled());
        assertTrue(dialog.findViewById(R.id.gallery_update_log_history_action).isEnabled());
        dialog.dismiss();
        dialog = GalleryUpdateLogDialog.show(activity, record(true), null, () -> {}, () -> {});
        assertFalse(findText(dialog.getWindow().getDecorView(),
                activity.getString(R.string.gallery_read_updates)).isEnabled());
        dialog.dismiss(); activity.finish();
    }

    private ImageButton iconAction(View root, int id, int label) {
        View button = root.findViewById(id);
        assertTrue(button instanceof ImageButton);
        CharSequence text = root.getContext().getText(label);
        assertEquals(text, button.getContentDescription());
        assertEquals(text, button.getTooltipText());
        assertNull(findText(root, text.toString()));
        ImageButton icon = (ImageButton) button;
        assertNotNull(icon.getDrawable());
        return icon;
    }

    private ImageButton checkingButton(View root) {
        ImageButton button = root.findViewById(R.id.gallery_update_preview_cancel_check);
        assertNotNull(button);
        String checking = root.getContext().getString(R.string.gallery_update_preview_checking);
        String cancel = root.getContext().getString(R.string.gallery_update_preview_cancel);
        assertEquals(cancel, button.getTooltipText());
        assertEquals(checking + "\n" + cancel, button.getContentDescription());
        assertNull(findText(root, checking));
        assertNull(findText(root, checking + "\n" + cancel));
        return button;
    }

    private View findText(View view, String value) {
        if (view instanceof TextView label && value.contentEquals(label.getText())) return view;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = findText(group.getChildAt(i), value);
                if (match != null) return match;
            }
        }
        return null;
    }

    @Test public void failureUsesSameDialogWithTimeSourceReasonAndRetainedParents() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        GalleryUpdateRecord record = GalleryUpdateRecord.failure(200, 12341255, 1791076310000L,
                "qweifoaeofj", "Missing .ehviewer", new long[]{12341255, 100});
        AtomicInteger historyLoads = new AtomicInteger();
        AlertDialog dialog = GalleryUpdateLogDialog.show(activity, record, historyLoads::incrementAndGet);
        String text = text(dialog.getWindow().getDecorView());
        assertTrue(text.contains(activity.getString(R.string.gallery_update_error_log)));
        assertTrue(text.contains(activity.getString(R.string.gallery_update_log_time)));
        assertTrue(text.contains("GID: 12341255"));
        assertTrue(text.contains("qweifoaeofj"));
        assertTrue(text.contains("Missing .ehviewer"));
        assertTrue(text.contains(activity.getString(R.string.gallery_update_error_parents_retained,
                "12341255, 100")));
        assertFalse(text.contains(activity.getString(R.string.gallery_update_log_incomplete)));
        assertEquals(0, historyLoads.get());
        dialog.findViewById(R.id.gallery_update_log_versions_action).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(1, historyLoads.get());
        dialog.dismiss(); activity.finish();
    }

    @Test public void failureBeforeSourceSelectionAndAfterCleanupDoesNotClaimParentsRetained() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.AppTheme);
        AlertDialog dialog = GalleryUpdateLogDialog.show(activity,
                GalleryUpdateRecord.failure(200, 0, 123, "", "Version lookup failed", new long[0]), () -> {});
        String text = text(dialog.getWindow().getDecorView());
        assertTrue(text.contains(activity.getString(R.string.gallery_update_error_source_unknown)));
        assertFalse(text.contains("GID: 0"));
        assertFalse(text.contains(activity.getString(R.string.gallery_update_error_parents_retained, "")));
        dialog.dismiss(); activity.finish();
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void longLogsKeepActionsVisibleAcrossThemesAndSmallScreens() throws Exception {
        RuntimeEnvironment.setQualifiers("zh-rCN-w360dp-h640dp-mdpi");
        GalleryUpdateRecord longRecord = record(true, true,
                IntStream.range(0, 61).map(i -> i * 2).toArray());
        render("light", R.style.AppTheme, record(true), 360, 720, 1f, false);
        render("dark", R.style.AppTheme_Dark, record(true), 360, 720, 1f, false);
        render("legacy", R.style.AppTheme, record(true, false), 320, 600, 1f, false);
        render("landscape-large-text", R.style.AppTheme_Dark, longRecord, 600, 360, 1.3f, true);
        render("failure", R.style.AppTheme_Black, GalleryUpdateRecord.failure(200, 100,
                1791076310000L, "Old gallery", "Unable to read local images.\n".repeat(30),
                new long[]{100, 50}), 360, 600, 1f, true);
    }

    private void render(String name, int theme, GalleryUpdateRecord record, int width, int maxHeight,
                        float fontScale, boolean expectScrolling) throws Exception {
        RuntimeEnvironment.setQualifiers("zh-rCN-w" + width + "dp-h" + (maxHeight + 80) + "dp-mdpi");
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(theme);
        Configuration configuration = new Configuration(activity.getResources().getConfiguration());
        configuration.fontScale = fontScale;
        activity.getResources().updateConfiguration(configuration, activity.getResources().getDisplayMetrics());
        AlertDialog dialog = GalleryUpdateLogDialog.show(activity, record, () -> {}, () -> {}, () -> {});
        ShadowLooper.idleMainLooper();
        View decor = dialog.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST));
        decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
        savePreview(decor, name);
        assertTrue(decor.getHeight() <= maxHeight);
        View scroll = decor.findViewById(R.id.gallery_update_log_scroll);
        View content = decor.findViewById(R.id.gallery_update_log_content);
        View actions = decor.findViewById(R.id.gallery_update_log_actions);
        assertTrue("Log viewport must remain visible: " + name, scroll.getHeight() >= 48);
        assertTrue("Actions must sit outside the log viewport: " + name, scroll.getBottom() <= actions.getTop());
        if (expectScrolling) assertTrue("Long logs must scroll: " + name, content.getHeight() > scroll.getHeight());
        for (int id : new int[]{R.id.gallery_update_log_read_action, R.id.gallery_update_log_history_action,
                R.id.gallery_update_log_versions_action, R.id.gallery_update_log_close_action}) {
            View button = decor.findViewById(id);
            Rect visible = new Rect();
            assertTrue(button.getGlobalVisibleRect(visible));
            assertEquals("Action must not be clipped: " + name, button.getHeight(), visible.height());
            assertTrue(button.getHeight() >= 48);
        }
        View history = decor.findViewById(R.id.gallery_update_log_history_action);
        View versions = decor.findViewById(R.id.gallery_update_log_versions_action);
        View close = decor.findViewById(R.id.gallery_update_log_close_action);
        assertEquals(history.getTop(), versions.getTop());
        assertEquals(history.getTop(), close.getTop());
        assertTrue(history.getRight() < versions.getLeft());
        assertTrue(versions.getRight() < close.getLeft());
        dialog.dismiss(); activity.finish();
    }

    private void savePreview(View decor, String name) throws Exception {
        Bitmap image = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
        decor.draw(new Canvas(image));
        File directory = new File("build/update-log-previews");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        try (FileOutputStream output = new FileOutputStream(new File(directory, name + ".png"))) {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, output));
        }
        image.recycle();
    }

    private String text(View view) {
        StringBuilder text = new StringBuilder();
        if (view instanceof TextView label) text.append(label.getText()).append('\n');
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) text.append(text(group.getChildAt(i)));
        }
        return text.toString();
    }
}
