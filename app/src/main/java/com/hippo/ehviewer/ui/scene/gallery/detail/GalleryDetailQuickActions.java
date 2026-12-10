package com.hippo.ehviewer.ui.scene.gallery.detail;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.widget.NestedScrollView;

import com.hippo.ehviewer.R;
import com.hippo.lib.yorozuya.ResourcesUtils;

import java.util.Arrays;
import java.util.function.IntSupplier;
import java.util.stream.IntStream;

/**
 * Two-column grid of the detail actions, shown in the right drawer of a gallery detail page.
 * Each button matches the detail action row: a 42dp icon with its label below.
 */
final class GalleryDetailQuickActions {

    static final int DOWNLOAD = 0;
    static final int READ = 1;
    static final int UPDATE = 2;
    static final int UPDATE_HISTORY = 3;
    static final int BACK_TO_TOP = 4;
    static final int REFRESH = 5;
    static final int FAVORITE = 6;
    static final int RATE = 7;
    static final int SHARE = 8;
    static final int SIMILAR = 9;
    static final int ARTIST = 10;
    static final int TORRENT = 11;
    static final int ARCHIVER = 12;
    static final int RANGE_DOWNLOAD = 13;
    static final int VIEW_UPDATES = 14;
    static final int HAH = 15;
    static final int SEARCH_COVER = 16;
    static final int SUPER_RESOLUTION = 17;
    static final int TRANSLATE = 18;
    static final int PREVIEWS = 19;
    static final int WATCH_LATER = 20;
    static final int LOCATE_IN_DOWNLOADS = 21;
    private static final int ACTION_COUNT = LOCATE_IN_DOWNLOADS + 1;

    /** The keys of {@link #snapshot}. */
    static final String KEY_VISIBLE = "visible";
    static final String KEY_ENABLED = "enabled";
    static final String KEY_LONG_CLICKABLE = "long_clickable";
    static final String KEY_TEXT = "text";
    static final String KEY_FAVORITED = "favorited";
    static final String KEY_WATCH_LATER = "watch_later";
    static final String KEY_READ_PROGRESS = "read_progress";

    private static final int COLUMNS = 2;
    /** Leaves 30dp between the icons of the two columns. */
    private static final int CELL_WIDTH_DP = 72;
    /** Same as the detail action row. */
    private static final int ICON_SIZE_DP = 42;
    private static final int ICON_TEXT_GAP_DP = 6;
    private static final int CELL_PADDING_DP = 8;
    private static final int EDGE_PADDING_DP = 8;
    private static final float DISABLED_ALPHA = 0.38f;
    /** The back to top bar pinned over the grid and the page count bar pinned under it. */
    private static final int BAR_FADE_DP = 20;
    private static final int BAR_EDGE_DP = 10;
    private static final int BAR_ICON_DP = 20;
    private static final int BAR_GAP_DP = 6;
    private static final int BAR_ROW_PADDING_DP = 6;
    private static final float BAR_TEXT_SP = 15f;
    /** The lines on both sides of the More chevron. */
    private static final int MORE_LINE_DP = 1;
    /**
     * Above and below the More chevron: 16 + 20 + 16 = 52dp, about 20% more on each side than
     * the 36dp a {@link #CELL_PADDING_DP} row would be, so it is easier to hit.
     */
    private static final int MORE_PADDING_DP = 16;
    private static final float MORE_LINE_ALPHA = 0.4f;

    /**
     * The grid. Back to top runs from the bar over the grid and the previews open from the bar
     * under it, so neither has a button of its own.
     */
    private static final int[] MAIN_ACTIONS = {
            DOWNLOAD, READ, UPDATE, UPDATE_HISTORY, REFRESH, FAVORITE, WATCH_LATER, ARTIST,
            LOCATE_IN_DOWNLOADS, VIEW_UPDATES, SUPER_RESOLUTION, TRANSLATE
    };
    /** The actions under the More toggle at the end of the grid, collapsed until it is tapped. */
    private static final int[] MORE_ACTIONS = {
            RATE, SHARE, SIMILAR, TORRENT, ARCHIVER, RANGE_DOWNLOAD, HAH, SEARCH_COVER
    };
    /** Every action, the main ones first; indexes from {@link #MORE_START} are under More. */
    private static final int[] ACTIONS = IntStream.concat(
            Arrays.stream(MAIN_ACTIONS), Arrays.stream(MORE_ACTIONS)).toArray();
    private static final int MORE_START = MAIN_ACTIONS.length;

    interface Host {
        void onQuickAction(int action);

        /** Runs the long press of the matching detail button; false when it has none. */
        boolean onQuickActionLongClick(int action);

        /** Whether the matching detail button has a long press. */
        default boolean isQuickActionLongClickable(int action) {
            return false;
        }

        /** Hidden actions are left out of the grid. */
        boolean isQuickActionVisible(int action);

        boolean isQuickActionEnabled(int action);

        /** The text the matching detail button shows now, or null for the fixed label. */
        @Nullable
        CharSequence getQuickActionText(int action);

        boolean isFavorited();

        /** Whether the gallery is in the watch later list. */
        default boolean isInWatchLater() {
            return false;
        }

        /** The read progress and page count the detail page shows, such as "0/108P". */
        @Nullable
        CharSequence getReadProgressText();
    }

    private final Host mHost;
    private final TextView[] mButtons = new TextView[ACTIONS.length];
    private final boolean[] mPlaced = new boolean[ACTIONS.length];
    @Nullable
    private LinearLayout mGrid;
    @Nullable
    private ColumnScrollView mScrollView;
    @Nullable
    private Context mIconContext;
    private boolean mOpening;
    @Nullable
    private ColorStateList mTint;
    @Nullable
    private Boolean mShownFavorited;
    @Nullable
    private Boolean mShownWatchLater;
    @Nullable
    private View mTopBar;
    @Nullable
    private View mProgressBar;
    @Nullable
    private TextView mProgressText;
    @Nullable
    private ImageView[] mProgressIcons;
    /** The full-width More row after the main buttons; its chevron turns up when expanded. */
    @Nullable
    private View mMoreToggle;
    @Nullable
    private ImageView mMoreIcon;
    private boolean mMoreExpanded;
    private boolean mPlacedMoreExpanded;

    GalleryDetailQuickActions(@NonNull Host host) {
        mHost = host;
    }

    /**
     * Records what the drawer of the host shows now, indexed by action, so a scene opened over
     * the detail page can show the same drawer after the detail views are gone.
     */
    @NonNull
    static Bundle snapshot(@NonNull Host host) {
        boolean[] visible = new boolean[ACTION_COUNT];
        boolean[] enabled = new boolean[ACTION_COUNT];
        boolean[] longClickable = new boolean[ACTION_COUNT];
        String[] text = new String[ACTION_COUNT];
        for (int action : ACTIONS) {
            visible[action] = host.isQuickActionVisible(action);
            enabled[action] = host.isQuickActionEnabled(action);
            longClickable[action] = host.isQuickActionLongClickable(action);
            CharSequence label = host.getQuickActionText(action);
            text[action] = label != null ? label.toString() : null;
        }
        Bundle snapshot = new Bundle();
        snapshot.putBooleanArray(KEY_VISIBLE, visible);
        snapshot.putBooleanArray(KEY_ENABLED, enabled);
        snapshot.putBooleanArray(KEY_LONG_CLICKABLE, longClickable);
        snapshot.putStringArray(KEY_TEXT, text);
        snapshot.putBoolean(KEY_FAVORITED, host.isFavorited());
        snapshot.putBoolean(KEY_WATCH_LATER, host.isInWatchLater());
        CharSequence progress = host.getReadProgressText();
        snapshot.putString(KEY_READ_PROGRESS, progress != null ? progress.toString() : null);
        return snapshot;
    }

    static boolean isAction(int action) {
        return action >= 0 && action < ACTION_COUNT;
    }

    static int getWidth(@NonNull Context context) {
        return dp(context, CELL_WIDTH_DP * COLUMNS + EDGE_PADDING_DP * 2);
    }

    @NonNull
    View create(@NonNull Context context) {
        int edge = dp(context, EDGE_PADDING_DP);
        LinearLayout grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(edge, edge, edge, edge);
        mGrid = grid;
        ColumnScrollView scrollView = new ColumnScrollView(context, grid, edge,
                () -> mTopBar != null ? mTopBar.getMeasuredHeight() : 0);
        mScrollView = scrollView;
        mIconContext = new ContextThemeWrapper(context, R.style.ThemeOverlay_GalleryDetailQuickActionIcon);
        scrollView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setClipToPadding(false);
        scrollView.addView(grid, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // The theme's action color, alpha included: opaque, or 80% white in the black theme.
        mTint = ColorStateList.valueOf(
                ResourcesUtils.getAttrColor(context, R.attr.drawableColorThemePrimary));
        int padding = dp(context, CELL_PADDING_DP);
        ColorStateList textColor = resolveTextColor(context);
        for (int i = 0; i < ACTIONS.length; i++) {
            int action = ACTIONS[i];
            TextView button = new TextView(context);
            button.setGravity(Gravity.CENTER_HORIZONTAL);
            if (textColor != null) button.setTextColor(textColor);
            button.setMaxLines(2);
            button.setEllipsize(TextUtils.TruncateAt.END);
            button.setCompoundDrawablePadding(dp(context, ICON_TEXT_GAP_DP));
            button.setPadding(0, padding, 0, padding);
            button.setBackground(resolveItemBackground(context));
            setIcon(button, action, false);
            button.setText(getLabel(action));
            button.setOnClickListener(v -> {
                if (v.isEnabled()) mHost.onQuickAction(action);
            });
            button.setOnLongClickListener(v -> v.isEnabled() && mHost.onQuickActionLongClick(action));
            mButtons[i] = button;
        }
        mMoreToggle = createMoreToggle(context, textColor);
        FrameLayout root = new FrameLayout(context);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(scrollView);
        root.addView(createTopBar(context, textColor), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP));
        root.addView(createProgressBar(context, textColor), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM));
        sync();
        return root;
    }

    /** A full-width row that reads "More v" and folds the {@link #MORE_ACTIONS} in and out. */
    private View createMoreToggle(Context context, @Nullable ColorStateList textColor) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        int padding = dp(context, MORE_PADDING_DP);
        row.setPadding(0, padding, 0, padding);
        row.setBackground(resolveItemBackground(context));
        row.setOnClickListener(v -> toggleMore());

        // "------ v ------": a line on each side of the chevron, in the faded action color.
        int lineColor = mTint != null ? mTint.getDefaultColor() : Color.GRAY;
        lineColor = withAlpha(lineColor, Math.round(Color.alpha(lineColor) * MORE_LINE_ALPHA));
        int lineHeight = Math.max(1, dp(context, MORE_LINE_DP));
        int gap = dp(context, BAR_GAP_DP);

        row.addView(createMoreLine(context, lineColor), createMoreLineParams(lineHeight, gap, true));

        ImageView icon = new ImageView(context);
        Context iconContext = mIconContext != null ? mIconContext : context;
        Drawable drawable = AppCompatResources.getDrawable(iconContext, R.drawable.v_chevron_single_down_x24);
        if (drawable != null) {
            drawable = drawable.mutate();
            drawable.setTintList(mTint);
            icon.setImageDrawable(drawable);
        }
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int iconSize = dp(context, BAR_ICON_DP);
        row.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));
        mMoreIcon = icon;

        row.addView(createMoreLine(context, lineColor), createMoreLineParams(lineHeight, gap, false));
        row.setContentDescription(context.getText(R.string.gallery_detail_quick_actions_more));
        mMoreToggle = row;
        syncMoreToggle();
        return row;
    }

    private static View createMoreLine(Context context, int color) {
        View line = new View(context);
        line.setBackgroundColor(color);
        line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return line;
    }

    /** A line that fills its half of the row, kept {@code gap} away from the chevron. */
    private static LinearLayout.LayoutParams createMoreLineParams(int height, int gap, boolean start) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, height, 1f);
        if (start) {
            params.setMarginEnd(gap);
        } else {
            params.setMarginStart(gap);
        }
        return params;
    }

    private void toggleMore() {
        mMoreExpanded = !mMoreExpanded;
        syncMoreToggle();
        placeButtons(mPlaced.clone());
        if (mMoreExpanded) revealMore();
    }

    /**
     * Turns the chevron, and while collapsed stretches the row down by half its height, so the
     * blank space under the grid also expands More. The chevron keeps its place.
     */
    private void syncMoreToggle() {
        if (mMoreIcon != null) mMoreIcon.setRotation(mMoreExpanded ? 180f : 0f);
        View toggle = mMoreToggle;
        if (toggle == null) return;
        Context context = toggle.getContext();
        int padding = dp(context, MORE_PADDING_DP);
        int rowHeight = padding * 2 + dp(context, BAR_ICON_DP);
        int bottom = mMoreExpanded ? padding : padding + rowHeight / 2;
        if (toggle.getPaddingBottom() != bottom) {
            toggle.setPadding(toggle.getPaddingLeft(), padding, toggle.getPaddingRight(), bottom);
        }
    }

    /**
     * After expanding, scrolls just far enough to show the last row of More, but never so far
     * that the More row slips under the back to top bar.
     */
    private void revealMore() {
        ColumnScrollView scrollView = mScrollView;
        LinearLayout grid = mGrid;
        View toggle = mMoreToggle;
        if (scrollView == null || grid == null || toggle == null) return;
        scrollView.post(() -> {
            int count = grid.getChildCount();
            if (count == 0 || toggle.getParent() != grid) return;
            View last = grid.getChildAt(count - 1);
            int topInset = mTopBar != null && mTopBar.getVisibility() == View.VISIBLE
                    ? mTopBar.getHeight() : 0;
            int bottomInset = mProgressBar != null && mProgressBar.getVisibility() == View.VISIBLE
                    ? mProgressBar.getHeight() : 0;
            int edge = grid.getPaddingLeft();
            int lastBottom = grid.getTop() + last.getBottom();
            int toShowLast = lastBottom + edge - (scrollView.getHeight() - bottomInset);
            int toggleAtTop = grid.getTop() + toggle.getTop() - edge - topInset;
            int target = Math.min(toShowLast, toggleAtTop);
            if (target > scrollView.getScrollY()) scrollView.smoothScrollTo(0, target);
        });
    }

    /** A bar pinned to the top that reads "^^ Back to top ^^" and runs back to top. */
    private View createTopBar(Context context, @Nullable ColorStateList textColor) {
        Runnable backToTop = () -> mHost.onQuickAction(BACK_TO_TOP);
        TextView text = new TextView(context);
        text.setText(R.string.gallery_detail_back_to_top);
        ImageView[] icons = new ImageView[2];
        View bar = createPinnedBar(context, textColor, true, R.drawable.v_chevron_double_up_x24,
                text, icons, backToTop);
        ((View) text.getParent()).setContentDescription(text.getText());
        mTopBar = bar;
        return bar;
    }

    /**
     * A bar pinned to the bottom that reads "<< read/total P <<". Tapping it opens the previews,
     * like a further left swipe does.
     */
    private View createProgressBar(Context context, @Nullable ColorStateList textColor) {
        TextView text = new TextView(context);
        ImageView[] icons = new ImageView[2];
        View bar = createPinnedBar(context, textColor, false, R.drawable.v_chevron_double_left_x24,
                text, icons, this::openPreviewsFromProgress);
        mProgressBar = bar;
        mProgressText = text;
        mProgressIcons = icons;
        return bar;
    }

    /**
     * A bar that floats over the grid behind a scrim fading toward the grid, with the text
     * between two icons. Taps on the scrim run the same action as the row.
     */
    private View createPinnedBar(Context context, @Nullable ColorStateList textColor, boolean top,
                                 @DrawableRes int iconRes, TextView text, ImageView[] icons,
                                 Runnable onClick) {
        FrameLayout bar = new FrameLayout(context);
        int fade = dp(context, BAR_FADE_DP);
        int edge = dp(context, BAR_EDGE_DP);
        bar.setPadding(dp(context, EDGE_PADDING_DP), top ? edge : fade,
                dp(context, EDGE_PADDING_DP), top ? fade : edge);
        int background = resolveBackgroundColor(context);
        GradientDrawable scrim = new GradientDrawable(top ? GradientDrawable.Orientation.BOTTOM_TOP
                : GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{withAlpha(background, 0), withAlpha(background, 0xD9),
                        withAlpha(background, 0xF2)});
        bar.setBackground(scrim);
        // Taps on the scrim never reach the buttons under it.
        bar.setClickable(true);
        bar.setOnClickListener(v -> onClick.run());

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        int rowPadding = dp(context, BAR_ROW_PADDING_DP);
        row.setPadding(rowPadding, rowPadding, rowPadding, rowPadding);
        row.setBackground(resolveItemBackground(context));
        row.setOnClickListener(v -> onClick.run());

        int iconSize = dp(context, BAR_ICON_DP);
        int gap = dp(context, BAR_GAP_DP);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, BAR_TEXT_SP);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        if (textColor != null) text.setTextColor(textColor);
        text.setSingleLine(true);
        text.setGravity(Gravity.CENTER);
        for (int i = 0; i < icons.length; i++) {
            ImageView icon = new ImageView(context);
            Context iconContext = mIconContext != null ? mIconContext : context;
            Drawable drawable = AppCompatResources.getDrawable(iconContext, iconRes);
            if (drawable != null) {
                drawable = drawable.mutate();
                drawable.setTintList(mTint);
                icon.setImageDrawable(drawable);
            }
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            icons[i] = icon;
        }
        row.addView(icons[0], new LinearLayout.LayoutParams(iconSize, iconSize));
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textParams.setMargins(gap, 0, gap, 0);
        row.addView(text, textParams);
        row.addView(icons[1], new LinearLayout.LayoutParams(iconSize, iconSize));
        bar.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        return bar;
    }

    private void openPreviewsFromProgress() {
        if (mHost.isQuickActionVisible(PREVIEWS)) mHost.onQuickAction(PREVIEWS);
    }

    /** Mirrors the read progress and page count of the detail page into the bottom bar. */
    void syncReadProgress() {
        View bar = mProgressBar;
        TextView text = mProgressText;
        ImageView[] icons = mProgressIcons;
        if (bar == null || text == null || icons == null) return;
        CharSequence progress = mHost.getReadProgressText();
        if (TextUtils.isEmpty(progress)) {
            bar.setVisibility(View.GONE);
            return;
        }
        bar.setVisibility(View.VISIBLE);
        if (!TextUtils.equals(text.getText(), progress)) text.setText(progress);
        // The arrows point to the previews; without previews the bar only shows the count.
        boolean canOpen = mHost.isQuickActionVisible(PREVIEWS);
        for (ImageView icon : icons) icon.setVisibility(canOpen ? View.VISIBLE : View.GONE);
        View row = (View) text.getParent();
        row.setEnabled(canOpen);
        row.setClickable(canOpen);
        row.setContentDescription(canOpen
                ? progress + ", " + bar.getContext().getText(R.string.gallery_previews) : progress);
    }

    /** Each time the drawer starts to open, refresh the buttons and center the grid again. */
    void onDrawerSlide(float percent) {
        if (percent <= 0f) {
            mOpening = false;
        } else if (!mOpening) {
            mOpening = true;
            sync();
            if (mScrollView != null) mScrollView.requestCenter();
        }
    }

    /** Mirrors the detail page actions: visibility, enabled state, text and favorite icon. */
    void sync() {
        boolean[] visible = new boolean[ACTIONS.length];
        for (int i = 0; i < ACTIONS.length; i++) {
            TextView button = mButtons[i];
            if (button == null) continue;
            int action = ACTIONS[i];
            visible[i] = mHost.isQuickActionVisible(action);
            boolean enabled = mHost.isQuickActionEnabled(action);
            if (button.isEnabled() != enabled) {
                button.setEnabled(enabled);
                button.setAlpha(enabled ? 1f : DISABLED_ALPHA);
            }
            // The torrent button keeps its plain label rather than the page's torrent count.
            CharSequence text = action == TORRENT ? null : mHost.getQuickActionText(action);
            if (TextUtils.isEmpty(text)) text = button.getContext().getText(getLabel(action));
            if (!TextUtils.equals(button.getText(), text)) button.setText(text);
            button.setContentDescription(text);
            if (action == FAVORITE) {
                boolean favorited = mHost.isFavorited();
                if (mShownFavorited == null || mShownFavorited != favorited) {
                    mShownFavorited = favorited;
                    setIcon(button, action, favorited);
                }
            } else if (action == WATCH_LATER) {
                boolean added = mHost.isInWatchLater();
                if (mShownWatchLater == null || mShownWatchLater != added) {
                    mShownWatchLater = added;
                    setIcon(button, action, added);
                }
            }
        }
        if (!Arrays.equals(visible, mPlaced) || mPlacedMoreExpanded != mMoreExpanded) {
            placeButtons(visible);
        }
        syncReadProgress();
    }

    /**
     * Lays the visible main buttons out left to right, then top to bottom, followed by the More
     * row and, when it is expanded, the visible buttons under it.
     */
    private void placeButtons(boolean[] visible) {
        LinearLayout grid = mGrid;
        if (grid == null) return;
        for (TextView button : mButtons) {
            if (button != null && button.getParent() instanceof ViewGroup parent) {
                parent.removeView(button);
            }
        }
        grid.removeAllViews();
        System.arraycopy(visible, 0, mPlaced, 0, ACTIONS.length);
        mPlacedMoreExpanded = mMoreExpanded;
        placeRows(grid, visible, 0, MORE_START);
        boolean anyMore = false;
        for (int i = MORE_START; i < ACTIONS.length; i++) {
            if (visible[i] && mButtons[i] != null) {
                anyMore = true;
                break;
            }
        }
        View toggle = mMoreToggle;
        if (!anyMore || toggle == null) return;
        grid.addView(toggle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (mMoreExpanded) placeRows(grid, visible, MORE_START, ACTIONS.length);
    }

    /** Adds the visible buttons in [from, to) to the grid, {@link #COLUMNS} to a row. */
    private void placeRows(LinearLayout grid, boolean[] visible, int from, int to) {
        LinearLayout row = null;
        int inRow = 0;
        for (int i = from; i < to; i++) {
            if (!visible[i] || mButtons[i] == null) continue;
            if (row == null || inRow == COLUMNS) {
                row = new LinearLayout(grid.getContext());
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setBaselineAligned(false);
                grid.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                inRow = 0;
            }
            row.addView(mButtons[i], new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            inRow++;
        }
        if (row != null && inRow < COLUMNS) {
            // Keep a lone last button in the left column. The spacer must also match the row's
            // height: with one fixed-height child, a wrap_content row takes the height of its
            // non-matching children (0 here) and squeezes the lone button out of sight.
            row.addView(new View(grid.getContext()), new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, COLUMNS - inRow));
        }
    }

    /** {@code toggled}: favorited for the favorite button, added for the watch later button. */
    private void setIcon(TextView button, int action, boolean toggled) {
        // Inflate every vector with an opaque mask, so the tint alone decides color and alpha.
        Context iconContext = mIconContext != null ? mIconContext : button.getContext();
        Drawable drawable = AppCompatResources.getDrawable(iconContext, getIconRes(action, toggled));
        if (drawable == null) return;
        drawable = drawable.mutate();
        drawable.setTintList(mTint);
        int size = dp(button.getContext(), ICON_SIZE_DP);
        drawable.setBounds(0, 0, size, size);
        button.setCompoundDrawables(null, drawable, null, null);
    }

    /**
     * Pads the grid so the first and the last row can scroll to the middle of the screen.
     * It opens with the grid centered, but never with the first row above the top edge.
     */
    private static final class ColumnScrollView extends NestedScrollView {
        /** A down this soon after a scroll step is taken as stopping a fling, not as a tap. */
        private static final long FLING_STOP_WINDOW_MS = 48L;

        private final ViewGroup mColumn;
        /** The height of the bar pinned over the grid, which the first row opens below. */
        private final IntSupplier mTopInset;
        private final int mEdge;
        private final GestureDetector mTapDetector;
        private boolean mCenterPending = true;
        private int mPendingScroll = -1;
        private long mLastScrollTime;
        private boolean mDownStoppedFling;

        ColumnScrollView(Context context, ViewGroup column, int edge, IntSupplier topInset) {
            super(context);
            mColumn = column;
            mEdge = edge;
            mTopInset = topInset;
            mTapDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onSingleTapUp(@NonNull MotionEvent e) {
                    if (!mDownStoppedFling) alignNearestRow(e.getY());
                    return false;
                }
            });
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                mDownStoppedFling =
                        SystemClock.uptimeMillis() - mLastScrollTime < FLING_STOP_WINDOW_MS;
            }
            boolean handled = super.dispatchTouchEvent(ev);
            // Only observes, and after the scroll view: its up springs the scroller back, which
            // would stop a scroll started before it.
            mTapDetector.onTouchEvent(ev);
            return handled;
        }

        @Override
        protected void onScrollChanged(int l, int t, int oldl, int oldt) {
            super.onScrollChanged(l, t, oldl, oldt);
            mLastScrollTime = SystemClock.uptimeMillis();
        }

        /**
         * A tap on the blank space above the first row or below the last one scrolls that row
         * until its center sits under the finger.
         */
        private void alignNearestRow(float y) {
            int count = mColumn.getChildCount();
            if (count == 0) return;
            float contentY = y + getScrollY() - mColumn.getTop();
            View first = mColumn.getChildAt(0);
            View last = mColumn.getChildAt(count - 1);
            View target;
            if (contentY < first.getTop()) {
                target = first;
            } else if (contentY >= last.getBottom()) {
                target = last;
            } else {
                return;
            }
            float center = mColumn.getTop() + target.getTop() + target.getHeight() / 2f;
            // smoothScrollTo clamps to the scroll range, which the centering padding extends.
            smoothScrollTo(0, Math.round(center - y));
        }

        void requestCenter() {
            mCenterPending = true;
            mPendingScroll = -1;
            requestLayout();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            int height = MeasureSpec.getSize(heightMeasureSpec);
            if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED || height <= 0) {
                return;
            }
            int oldTop = mColumn.getPaddingTop();
            int count = mColumn.getChildCount();
            int firstRow = count > 0 ? mColumn.getChildAt(0).getMeasuredHeight() : 0;
            int lastRow = count > 0 ? mColumn.getChildAt(count - 1).getMeasuredHeight() : 0;
            int top = Math.max(mEdge, (height - firstRow) / 2);
            int bottom = Math.max(mEdge, (height - lastRow) / 2);
            if (top == oldTop && bottom == mColumn.getPaddingBottom()) return;
            if (!mCenterPending) {
                // Keep the visible rows in place when the padding changes.
                int base = mPendingScroll >= 0 ? mPendingScroll : getScrollY();
                mPendingScroll = Math.max(0, base + top - oldTop);
            }
            mColumn.setPadding(mColumn.getPaddingLeft(), top, mColumn.getPaddingRight(), bottom);
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (mCenterPending) {
                if (getHeight() <= 0 || mColumn.getChildCount() == 0) return;
                mCenterPending = false;
                mPendingScroll = -1;
                int top = mColumn.getPaddingTop();
                int content = mColumn.getHeight() - top - mColumn.getPaddingBottom();
                int centered = top + content / 2 - getHeight() / 2;
                // A tall grid would push its first row above the screen; start with it at the top,
                // just under the back to top bar.
                int firstRowAtTop = top - mEdge - mTopInset.getAsInt();
                scrollTo(0, Math.max(0, Math.min(centered, firstRowAtTop)));
            } else if (mPendingScroll >= 0) {
                int target = mPendingScroll;
                mPendingScroll = -1;
                scrollTo(0, target);
            }
        }
    }

    @DrawableRes
    private static int getIconRes(int action, boolean toggled) {
        return switch (action) {
            case DOWNLOAD -> R.drawable.v_download_x24;
            case READ -> R.drawable.v_book_open_x24;
            case UPDATE -> R.drawable.v_updatable_x24;
            case UPDATE_HISTORY -> R.drawable.v_update_records_x24;
            case REFRESH -> R.drawable.v_refresh_dark_x24;
            case FAVORITE -> toggled ? R.drawable.v_heart_primary_x48
                    : R.drawable.v_heart_outline_primary_x48;
            case WATCH_LATER -> toggled ? R.drawable.v_watch_later_primary_x48
                    : R.drawable.v_watch_later_outline_primary_x48;
            case RATE -> R.drawable.v_star_x16;
            case SHARE -> R.drawable.v_share_primary_x48;
            case SIMILAR -> R.drawable.v_similar_primary_x48;
            case ARTIST -> R.drawable.v_artist_primary_x48;
            case TORRENT -> R.drawable.v_utorrent_primary_x48;
            case ARCHIVER -> R.drawable.v_archiver_primary_x48;
            case RANGE_DOWNLOAD -> R.drawable.v_range_download_primary_x48;
            case LOCATE_IN_DOWNLOADS -> R.drawable.v_locate_in_downloads_primary_x48;
            case VIEW_UPDATES -> R.drawable.v_view_updates_primary_x48;
            case HAH -> R.drawable.v_archive_hh_primary_x48;
            case SEARCH_COVER -> R.drawable.v_file_find_primary_x48;
            case SUPER_RESOLUTION -> R.drawable.v_super_resolution_x24;
            case TRANSLATE -> R.drawable.v_translate_x24;
            default -> throw new IllegalArgumentException("Unknown quick action " + action);
        };
    }

    @StringRes
    static int getLabel(int action) {
        return switch (action) {
            case DOWNLOAD -> R.string.download;
            case READ -> R.string.read;
            case UPDATE -> R.string.update;
            case UPDATE_HISTORY -> R.string.gallery_update_log;
            case REFRESH -> R.string.refresh;
            case FAVORITE -> R.string.favorites;
            case RATE -> R.string.rate;
            case SHARE -> R.string.share;
            case WATCH_LATER -> R.string.watch_later;
            case SIMILAR -> R.string.similar_gallery;
            case ARTIST -> R.string.gallery_artist;
            case TORRENT -> R.string.torrents;
            case ARCHIVER -> R.string.archiver;
            case RANGE_DOWNLOAD -> R.string.range_download;
            case LOCATE_IN_DOWNLOADS -> R.string.locate_in_downloads;
            case VIEW_UPDATES -> R.string.gallery_view_updates;
            case HAH -> R.string.h_h;
            case SEARCH_COVER -> R.string.search_cover;
            case SUPER_RESOLUTION -> R.string.sr_gallery;
            case TRANSLATE -> R.string.translation_gallery;
            default -> throw new IllegalArgumentException("Unknown quick action " + action);
        };
    }

    @Nullable
    private static ColorStateList resolveTextColor(Context context) {
        TypedArray a = context.obtainStyledAttributes(new int[]{android.R.attr.textColorPrimary});
        try {
            return a.getColorStateList(0);
        } finally {
            a.recycle();
        }
    }

    /** The drawer's own background color, so the scrim blends into it. */
    private static int resolveBackgroundColor(Context context) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(android.R.attr.windowBackground, value, true)
                && value.type >= TypedValue.TYPE_FIRST_COLOR_INT
                && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return value.data;
        }
        TypedArray a = context.obtainStyledAttributes(new int[]{android.R.attr.colorBackground});
        try {
            return a.getColor(0, Color.WHITE);
        } finally {
            a.recycle();
        }
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    @Nullable
    private static Drawable resolveItemBackground(Context context) {
        TypedArray a = context.obtainStyledAttributes(
                new int[]{android.R.attr.selectableItemBackground});
        try {
            return a.getDrawable(0);
        } finally {
            a.recycle();
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
