package com.hippo.ehviewer.widget;

import android.app.Activity;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.Layout;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.TextView;

import androidx.annotation.StringRes;

import com.github.amlcurran.showcaseview.MaterialShowcaseDrawer;
import com.github.amlcurran.showcaseview.ShowcaseView;
import com.github.amlcurran.showcaseview.SimpleShowcaseEventListener;
import com.github.amlcurran.showcaseview.targets.ViewTarget;
import com.hippo.ehviewer.R;
import com.hippo.lib.yorozuya.ViewUtils;

import java.util.function.Supplier;

/** Waits for a menu row or list heading to be laid out before showing the standard guide. */
public final class ShowcaseGuide {
    private final View host;
    private final ViewTreeObserver.OnPreDrawListener preDraw;
    private final Rect visibleBounds = new Rect();
    private ShowcaseView showcase;

    public ShowcaseGuide(Activity activity, View host, Supplier<View> findTarget,
            @StringRes int title, CharSequence text, Runnable complete) {
        this(activity, host, findTarget, 0, title, text, complete);
    }

    public ShowcaseGuide(Activity activity, View host, Supplier<View> findTarget,
            @StringRes int focusLabel, @StringRes int title, CharSequence text, Runnable complete) {
        this.host = host;
        int labelLength = focusLabel == 0 ? 0 : activity.getText(focusLabel).length();
        LabelCutout cutout = labelLength == 0 ? null : new LabelCutout(activity.getResources());
        preDraw = () -> {
            View target = findTarget.get();
            if (target == null || !target.isShown() || !target.getGlobalVisibleRect(visibleBounds)
                    || visibleBounds.height() != target.getHeight()) {
                return true;
            }
            if (showcase == null) {
                show(activity, target, cutout, title, text, complete);
            }
            // The ranking adapter can replace the heading after the overlay is added.
            if (cutout != null && showcase.isLaidOut() && target instanceof TextView textView
                    && textView.getLayout() != null) {
                positionLabelCutout(textView, labelLength, cutout);
            }
            return true;
        };
        host.getViewTreeObserver().addOnPreDrawListener(preDraw);
        host.invalidate();
    }

    public boolean isShowing() {
        return showcase != null;
    }

    public void dismiss() {
        host.getViewTreeObserver().removeOnPreDrawListener(preDraw);
        if (showcase != null) {
            ViewUtils.removeFromParent(showcase);
            showcase = null;
        }
    }

    private void show(Activity activity, View target, LabelCutout cutout, @StringRes int title,
            CharSequence text, Runnable complete) {
        ShowcaseView.Builder builder = new ShowcaseView.Builder(activity);
        if (cutout == null) {
            host.getViewTreeObserver().removeOnPreDrawListener(preDraw);
            builder.withMaterialShowcase().setTarget(() -> getTargetPoint(target));
        } else {
            builder.setShowcaseDrawer(cutout);
        }
        showcase = builder.setStyle(R.style.Guide)
                .blockAllTouches()
                .setContentTitle(title)
                .setContentText(text)
                .replaceEndButton(R.layout.button_guide)
                .setShowcaseEventListener(new SimpleShowcaseEventListener() {
                    @Override public void onShowcaseViewDidHide(ShowcaseView view) {
                        if (view == showcase) {
                            dismiss();
                            complete.run();
                        }
                    }
                })
                .build();
    }

    private void positionLabelCutout(TextView target, int labelLength, LabelCutout cutout) {
        RectF bounds = getLabelBounds(target, labelLength);
        int[] position = new int[2];
        target.getLocationInWindow(position);
        int x = position[0] + Math.round(bounds.centerX());
        int y = position[1] + Math.round(bounds.centerY());
        if (cutout.resize(bounds) || showcase.getShowcaseX() != x) {
            showcase.setShowcaseX(x);
        }
        if (showcase.getShowcaseY() != y) {
            showcase.setShowcaseY(y);
        }
    }

    private static RectF getLabelBounds(TextView target, int labelLength) {
        Layout layout = target.getLayout();
        float left = layout.getLineLeft(0);
        float right = layout.getLineRight(0);
        if (labelLength < layout.getLineVisibleEnd(0)) {
            float start = layout.getPrimaryHorizontal(0);
            float end = layout.getPrimaryHorizontal(labelLength);
            left = Math.min(start, end);
            right = Math.max(start, end);
        }
        RectF bounds = new RectF(left, layout.getLineTop(0), right, layout.getLineBottom(0));
        bounds.offset(target.getCompoundPaddingLeft(), target.getTotalPaddingTop());
        float density = target.getResources().getDisplayMetrics().density;
        bounds.inset(-4 * density, -2 * density);
        return bounds;
    }

    private static Point getTargetPoint(View view) {
        Point center = new ViewTarget(view).getPoint();
        if (view instanceof TextView textView) {
            Layout layout = textView.getLayout();
            if (layout != null && layout.getLineCount() > 0) {
                // The label can occupy only a small portion of a full-width row.
                center.x += textView.getCompoundPaddingLeft() - view.getWidth() / 2
                        + Math.round((layout.getLineLeft(0) + layout.getLineRight(0)) / 2f);
            }
        }
        return center;
    }

    private static final class LabelCutout extends MaterialShowcaseDrawer {
        private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float cornerRadius;
        private float halfWidth;
        private float halfHeight;

        LabelCutout(Resources resources) {
            super(resources);
            cornerRadius = 6 * resources.getDisplayMetrics().density;
            clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        }

        boolean resize(RectF bounds) {
            float width = bounds.width() / 2;
            float height = bounds.height() / 2;
            if (halfWidth == width && halfHeight == height) return false;
            halfWidth = width;
            halfHeight = height;
            return true;
        }

        @Override public int getShowcaseWidth() {
            return Math.round(halfWidth * 2);
        }

        @Override public int getShowcaseHeight() {
            return Math.round(halfHeight * 2);
        }

        @Override public void drawShowcase(Bitmap bitmap, float x, float y, float scaleMultiplier) {
            new Canvas(bitmap).drawRoundRect(x - halfWidth, y - halfHeight, x + halfWidth,
                    y + halfHeight, cornerRadius, cornerRadius, clearPaint);
        }
    }
}
