package com.hippo.ehviewer.ui.scene.gallery.detail;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.graphics.ColorUtils;

import com.hippo.android.resource.AttrResources;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.download.GalleryUpdateRecord;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Entirely local; even constructing the version-history dialog waits for the button click. */
final class GalleryUpdateLogDialog {
    private GalleryUpdateLogDialog() {}

    static AlertDialog show(Context context, GalleryUpdateRecord record, Runnable showVersions) {
        return show(context, record, null, null, showVersions);
    }

    static AlertDialog show(Context context, GalleryUpdateRecord record, Runnable readUpdate,
                            Runnable showHistory, Runnable showVersions) {
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        Context themed = builder.getContext();
        View root = LayoutInflater.from(themed).inflate(R.layout.dialog_gallery_update_log, null);
        LinearLayout content = root.findViewById(R.id.gallery_update_log_content);
        int primary = AttrResources.getAttrColor(themed, android.R.attr.textColorPrimary);
        int secondary = AttrResources.getAttrColor(themed, android.R.attr.textColorSecondary);
        int addedColor = themed.getColor(R.color.deep_green_600);
        int deletedColor = themed.getColor(R.color.red_500);

        content.addView(label(themed, themed.getString(R.string.gallery_update_log_time), 12, secondary));
        TextView time = label(themed, new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                .format(new Date(record.completedAt)), 16, primary);
        time.setTextIsSelectable(true);
        time.setPadding(0, dp(themed, 4), 0, dp(themed, 4));
        content.addView(time);
        TextView target = label(themed, themed.getString(R.string.gallery_update_log_target, record.targetGid),
                12, secondary);
        target.setTextIsSelectable(true);
        target.setPadding(0, 0, 0, dp(themed, 16));
        content.addView(target);
        if (record.isFailure()) {
            section(themed, content, themed.getString(R.string.gallery_update_error_source),
                    record.sourceGid > 0 ? themed.getString(R.string.gallery_update_error_source_info,
                            record.sourceGid, record.sourceTitle.isEmpty()
                                    ? themed.getString(R.string.gallery_update_error_title_unknown) : record.sourceTitle)
                            : themed.getString(R.string.gallery_update_error_source_unknown), primary);
            String reason = record.errorReason;
            if (record.retainedParentGids.length > 0) {
                StringBuilder gids = new StringBuilder();
                for (long gid : record.retainedParentGids) {
                    if (gids.length() > 0) gids.append(", ");
                    gids.append(gid);
                }
                reason += "\n\n" + themed.getString(R.string.gallery_update_error_parents_retained, gids);
            }
            section(themed, content, themed.getString(R.string.gallery_update_error_reason),
                    reason, deletedColor);
        } else if (record.complete || !record.sourceDeletions.isEmpty()) {
            pageSection(themed, content, R.string.gallery_update_log_added, "+", addedColor)
                    .bindAdditions(record);
            pageSection(themed, content, R.string.gallery_update_log_deleted, "-", deletedColor)
                    .bindDeletions(record);
        } else {
            section(themed, content, themed.getString(R.string.gallery_update_history_incomplete),
                    themed.getString(R.string.gallery_update_log_incomplete), primary);
        }
        Button read = root.findViewById(R.id.gallery_update_log_read_action);
        if (readUpdate == null && showHistory == null) {
            read.setVisibility(View.GONE);
            root.findViewById(R.id.gallery_update_log_history_action).setVisibility(View.GONE);
        } else {
            if (record.showsLocalCoverage()) read.setText(R.string.gallery_update_read_uncovered);
            read.setEnabled(readUpdate != null && record.complete && !record.isFailure()
                    && record.hasTokenSnapshot() && record.addedPages.length > 0);
            read.setOnClickListener(view -> {
                if (read.isEnabled() && readUpdate != null) readUpdate.run();
            });
            TextView notice = root.findViewById(R.id.gallery_update_log_read_notice);
            if ((record.complete || !record.sourceDeletions.isEmpty()) && !record.isFailure()) {
                int reason = !record.hasKnownAdditions() ? R.string.gallery_update_log_additions_unknown
                        : !record.hasTokenSnapshot() ? R.string.gallery_update_log_legacy_notice
                        : record.addedPages.length == 0 ? (record.showsLocalCoverage()
                            ? R.string.gallery_update_no_uncovered : R.string.gallery_update_log_no_added)
                        : readUpdate == null ? R.string.gallery_update_history_no_local : 0;
                if (reason != 0) {
                    notice.setText(reason);
                    notice.setVisibility(View.VISIBLE);
                }
            }
        }
        AlertDialog dialog = builder
                .setTitle(record.isFailure() ? R.string.gallery_update_error_log : R.string.gallery_update_log)
                .setView(root)
                .create();
        bindFooter(root, dialog, showHistory, showVersions, android.R.string.ok);
        dialog.show();
        return dialog;
    }

    private static void bindFooter(View root, AlertDialog dialog, Runnable showHistory,
                                   Runnable showVersions, int closeLabel) {
        bindIconAction(root, R.id.gallery_update_log_history_action, R.string.gallery_update_log_history,
                showHistory);
        bindIconAction(root, R.id.gallery_update_log_versions_action, R.string.gallery_update_log_versions,
                showVersions == null ? null : () -> {
                    showVersions.run();
                    dialog.dismiss();
                });
        bindIconAction(root, R.id.gallery_update_log_close_action, closeLabel, dialog::dismiss);
    }

    private static void bindIconAction(View root, int id, int label, Runnable action) {
        View button = root.findViewById(id);
        CharSequence text = button.getContext().getText(label);
        button.setContentDescription(text);
        TooltipCompat.setTooltipText(button, text);
        button.setEnabled(action != null);
        if (action != null) button.setOnClickListener(view -> action.run());
        else button.setAlpha(0.38f);
    }

    static final class Preview {
        final AlertDialog dialog;
        private final TextView time;
        private final PageFields added;
        private final PageFields deleted;
        private final Button cancelCheck;
        private final LinearLayout failureCard;
        private final TextView failureMessage;
        private final Button retryCheck;
        private final Button update;

        Preview(Context host, long gid, Runnable confirm, Runnable history, Runnable versions,
                Runnable onDismiss) {
            AlertDialog.Builder builder = new AlertDialog.Builder(host);
            Context context = builder.getContext();
            View root = LayoutInflater.from(context).inflate(R.layout.dialog_gallery_update_log, null);
            LinearLayout content = root.findViewById(R.id.gallery_update_log_content);
            int secondary = AttrResources.getAttrColor(context, android.R.attr.textColorSecondary);
            int primary = AttrResources.getAttrColor(context, android.R.attr.textColorPrimary);
            content.addView(label(context, context.getString(R.string.gallery_update_log_time), 12, secondary));
            time = label(context, "", 16, primary);
            content.addView(time);
            TextView target = label(context, context.getString(R.string.gallery_update_log_target, gid), 12, secondary);
            target.setPadding(0, 0, 0, dp(context, 12));
            content.addView(target);
            added = pageSection(context, content, R.string.gallery_update_log_added,
                    "+", context.getColor(R.color.deep_green_600));
            deleted = pageSection(context, content, R.string.gallery_update_log_deleted,
                    "-", context.getColor(R.color.red_500));
            FrameLayout statusArea = new FrameLayout(context);
            cancelCheck = new Button(context);
            cancelCheck.setAllCaps(false);
            cancelCheck.setText(context.getString(R.string.gallery_update_preview_checking) + "\n"
                    + context.getString(R.string.gallery_update_preview_cancel));
            cancelCheck.setTextSize(14);
            cancelCheck.setTextColor(primary);
            cancelCheck.setGravity(Gravity.CENTER);
            cancelCheck.setBackgroundTintList(null);
            cancelCheck.setBackground(new RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(primary, 32)),
                    cardBackground(context, primary, 0), null));
            cancelCheck.setStateListAnimator(null);
            int padding = dp(context, 12);
            cancelCheck.setPadding(padding, padding, padding, padding);
            statusArea.addView(cancelCheck, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);

            failureCard = card(context, 0);
            failureCard.setGravity(Gravity.CENTER);
            failureMessage = label(context, "", 14, primary);
            failureMessage.setGravity(Gravity.CENTER);
            failureCard.addView(failureMessage);
            retryCheck = new Button(context);
            retryCheck.setText(R.string.try_again);
            failureCard.addView(retryCheck, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            statusArea.addView(failureCard, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
            addCard(context, content, statusArea);

            update = root.findViewById(R.id.gallery_update_log_read_action);
            update.setText(R.string.gallery_update_preview_confirm);
            dialog = builder.setTitle(R.string.gallery_update_preview_title).setView(root).create();
            cancelCheck.setOnClickListener(v -> dialog.dismiss());
            update.setOnClickListener(v -> {
                if (!update.isEnabled()) return;
                confirm.run();
                dialog.dismiss();
            });
            bindFooter(root, dialog, () -> {
                dialog.dismiss();
                history.run();
            }, versions, R.string.gallery_update_preview_later);
            dialog.setOnDismissListener(d -> onDismiss.run());
            checking();
            dialog.show();
        }

        void checking() {
            update.setEnabled(true);
            cancelCheck.setVisibility(View.VISIBLE);
            failureCard.setVisibility(View.GONE);
        }

        void ready(GalleryUpdateRecord record, String versionTime) {
            time.setText(versionTime);
            added.bindAdditions(record);
            deleted.bindDeletions(record);
            // Keep the loading button's space when the preview is ready.
            cancelCheck.setVisibility(View.INVISIBLE);
            failureCard.setVisibility(View.GONE);
            update.setEnabled(true);
        }

        void failed(String error, Runnable retry) {
            update.setEnabled(false);
            cancelCheck.setVisibility(View.INVISIBLE);
            failureCard.setVisibility(View.VISIBLE);
            failureMessage.setText(error);
            retryCheck.setOnClickListener(v -> retry.run());
        }
    }

    static CharSequence historyName(Context context, GalleryUpdateRecord record, int number) {
        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                .format(new Date(record.completedAt));
        String prefix = number + ". " + time;
        if (record.isFailure()) return prefix + " · " + context.getString(R.string.gallery_update_error_log);
        if (!record.complete) return prefix + " · " + context.getString(R.string.gallery_update_history_incomplete);
        SpannableStringBuilder name = new SpannableStringBuilder(prefix + "   ");
        int addedStart = name.length();
        if (record.showsLocalCoverage()) {
            name.append(context.getString(R.string.gallery_update_uncovered_count, record.addedPages.length));
        } else {
            name.append("+").append(record.hasKnownAdditions() ? Integer.toString(record.addedPages.length) : "—");
        }
        name.setSpan(new ForegroundColorSpan(context.getColor(R.color.deep_green_600)),
                addedStart, name.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        name.append(" ");
        int deletedStart = name.length();
        name.append("-").append(record.hasKnownDeletions() ? Integer.toString(record.deletedPages.length) : "—");
        name.setSpan(new ForegroundColorSpan(context.getColor(R.color.red_500)),
                deletedStart, name.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return name;
    }

    private static void section(Context context, LinearLayout content, String title,
                                String value, int color) {
        LinearLayout card = card(context, 0);
        card.addView(heading(context, title, color));
        card.addView(body(context, value, false));
        addCard(context, content, card);
    }

    private static PageFields pageSection(Context context, LinearLayout content, int title,
                                          String sign, int color) {
        LinearLayout card = card(context, color);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setBaselineAligned(false);
        LinearLayout details = new LinearLayout(context);
        details.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = heading(context, context.getString(title),
                AttrResources.getAttrColor(context, android.R.attr.textColorSecondary));
        details.addView(titleView);
        TextView numbers = body(context, "", true);
        details.addView(numbers);
        card.addView(details, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        TextView count = label(context, "", 44, color);
        count.setTypeface(count.getTypeface(), Typeface.BOLD);
        count.setIncludeFontPadding(false);
        count.setGravity(Gravity.TOP | Gravity.END);
        LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        countParams.setMarginStart(dp(context, 12));
        countParams.gravity = Gravity.TOP;
        card.addView(count, countParams);
        addCard(context, content, card);
        return new PageFields(titleView, numbers, count, sign);
    }

    private record PageFields(TextView title, TextView numbers, TextView count, String sign) {
        void bind(int[] indexes) {
            count.setVisibility(View.VISIBLE);
            if (indexes.length == 0) numbers.setText(R.string.gallery_update_log_none);
            else numbers.setText(GalleryUpdateRecord.formatPages(indexes));
            count.setText(sign + indexes.length);
        }

        void bindAdditions(GalleryUpdateRecord record) {
            if (record.hasKnownAdditions()) {
                bind(record.addedPages);
            } else {
                numbers.setText(R.string.gallery_update_log_additions_unknown);
                count.setText(sign + "—");
            }
        }

        void bindDeletions(GalleryUpdateRecord record) {
            Context context = numbers.getContext();
            String heading = context.getString(R.string.gallery_update_log_deleted);
            if (record.sourceDeletions.isEmpty()) {
                title.setText(record.sourceGid > 0
                        ? heading + "\u2003" + deletionSource(record.sourceGid, record.oldPages) : heading);
                bind(record.deletedPages);
                return;
            }
            boolean singleSource = record.sourceDeletions.size() == 1;
            StringBuilder lines = new StringBuilder();
            for (var source : record.sourceDeletions) {
                if (lines.length() > 0) lines.append('\n');
                String sourceLabel = deletionSource(source.gid(), source.comparisonPages());
                if (singleSource) heading += "\u2003" + sourceLabel;
                else lines.append(sourceLabel).append(':');
                int[] pages = source.pages();
                if (!source.complete()) lines.append(context.getString(R.string.gallery_update_history_incomplete));
                else if (pages.length == 0) lines.append(context.getString(R.string.gallery_update_log_none));
                else lines.append(GalleryUpdateRecord.formatPages(pages));
            }
            title.setText(heading);
            numbers.setText(lines);
            count.setVisibility(View.GONE);
        }

        private static String deletionSource(long gid, int comparisonPages) {
            return gid + "[p" + (comparisonPages > 0 ? Integer.toString(comparisonPages) : "—") + "]";
        }
    }

    private static void addCard(Context context, LinearLayout content, View card) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(context, 12);
        content.addView(card, params);
    }

    private static LinearLayout card(Context context, int borderColor) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(context, 12), dp(context, 12), dp(context, 12), dp(context, 12));
        card.setBackground(cardBackground(context,
                AttrResources.getAttrColor(context, android.R.attr.textColorPrimary), borderColor));
        return card;
    }

    private static TextView heading(Context context, String title, int color) {
        TextView heading = label(context, title, 14, color);
        heading.setTypeface(heading.getTypeface(), Typeface.BOLD);
        return heading;
    }

    private static TextView body(Context context, String value, boolean pageNumbers) {
        TextView body = label(context, value, pageNumbers ? 15 : 13,
                AttrResources.getAttrColor(context, android.R.attr.textColorPrimary));
        if (pageNumbers) body.setTypeface(Typeface.MONOSPACE);
        body.setTextIsSelectable(true);
        body.setLineSpacing(dp(context, 3), 1);
        body.setPadding(0, dp(context, 8), 0, 0);
        return body;
    }

    private static GradientDrawable cardBackground(Context context, int color, int borderColor) {
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(context, 12));
        background.setColor(ColorUtils.setAlphaComponent(color, 10));
        if (borderColor != 0) background.setStroke(dp(context, 1), ColorUtils.setAlphaComponent(borderColor, 48));
        return background;
    }

    private static TextView label(Context context, String text, int size, int color) {
        TextView label = new TextView(context);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        return label;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
