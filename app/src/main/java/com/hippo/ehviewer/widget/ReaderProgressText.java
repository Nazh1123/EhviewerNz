package com.hippo.ehviewer.widget;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ReplacementSpan;

import androidx.annotation.Nullable;

/** Keeps the separator centered while page counters change width independently. */
public final class ReaderProgressText {
    private static final float ICON_SCALE = 1.1f;
    private static final float ICON_GAP_SCALE = 0.25f;

    private ReaderProgressText() {}

    public static CharSequence centerSeparator(String text) {
        return centerSeparator(text, null);
    }

    /**
     * Same as {@link #centerSeparator(String)}, with {@code icon} drawn before the left counter
     * in the text color. The icon counts toward the left side, so the separator stays centered.
     */
    public static CharSequence centerSeparator(String text, @Nullable Drawable icon) {
        int separator = text.indexOf('·');
        if (separator <= 0 || separator == text.length() - 1) return text;
        String left = text.substring(0, separator);
        String right = text.substring(separator + 1);
        Drawable mutable = icon != null ? icon.mutate() : null;
        SpannableString result = new SpannableString(text);
        result.setSpan(new CounterSpan(left, right, mutable, true), 0, separator,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        result.setSpan(new CounterSpan(left, right, mutable, false), separator + 1, text.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return result;
    }

    private static final class CounterSpan extends ReplacementSpan {
        private final String left;
        private final String right;
        @Nullable private final Drawable icon;
        private final boolean alignRight;

        CounterSpan(String left, String right, @Nullable Drawable icon, boolean alignRight) {
            this.left = left;
            this.right = right;
            this.icon = icon;
            this.alignRight = alignRight;
        }

        private float iconSize(Paint paint) {
            return icon != null ? paint.getTextSize() * ICON_SCALE : 0f;
        }

        private float iconWidth(Paint paint) {
            return icon != null ? iconSize(paint) + paint.getTextSize() * ICON_GAP_SCALE : 0f;
        }

        @Override public int getSize(Paint paint, CharSequence text, int start, int end,
                                     Paint.FontMetricsInt metrics) {
            float leftWidth = iconWidth(paint) + paint.measureText(left);
            return (int) Math.ceil(Math.max(leftWidth, paint.measureText(right)));
        }

        @Override public void draw(Canvas canvas, CharSequence text, int start, int end,
                                   float x, int top, int y, int bottom, Paint paint) {
            if (alignRight) {
                float content = iconWidth(paint) + paint.measureText(text, start, end);
                x += getSize(paint, text, start, end, null) - content;
                if (icon != null) {
                    int size = Math.round(iconSize(paint));
                    Paint.FontMetrics fm = paint.getFontMetrics();
                    int iconTop = Math.round(y + (fm.ascent + fm.descent) / 2f - size / 2f);
                    int iconLeft = Math.round(x);
                    icon.setBounds(iconLeft, iconTop, iconLeft + size, iconTop + size);
                    icon.setTint(paint.getColor());
                    icon.draw(canvas);
                    x += iconWidth(paint);
                }
            }
            canvas.drawText(text, start, end, x, y, paint);
        }
    }
}
