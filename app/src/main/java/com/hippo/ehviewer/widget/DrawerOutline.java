package com.hippo.ehviewer.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.hippo.ehviewer.R;

/**
 * Draws a line along the edge of a side drawer that faces the content, in themes that define
 * {@code drawerOutlineColor}. The other three edges sit on the screen edges and stay bare.
 * Also outlines a page pulled in over an open drawer, whose left edge leads it across the screen.
 */
final class DrawerOutline {

    private final Paint mPaint = new Paint();
    private final float mWidth;

    private DrawerOutline(int color, float width) {
        mPaint.setColor(color);
        mWidth = width;
    }

    /** Returns null when the theme draws no drawer outline. */
    @Nullable
    static DrawerOutline from(@NonNull Context context) {
        TypedValue value = new TypedValue();
        if (!context.getTheme().resolveAttribute(R.attr.drawerOutlineColor, value, true)
                || value.type < TypedValue.TYPE_FIRST_COLOR_INT
                || value.type > TypedValue.TYPE_LAST_COLOR_INT
                || Color.alpha(value.data) == 0) {
            return null;
        }
        float width = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1,
                context.getResources().getDisplayMetrics());
        return new DrawerOutline(value.data, Math.max(1, Math.round(width)));
    }

    /** @param rightEdge true for a drawer on the left, whose right edge faces the content. */
    void draw(@NonNull Canvas canvas, @NonNull View view, boolean rightEdge) {
        int width = view.getWidth();
        int height = view.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        float left = rightEdge ? width - mWidth : 0;
        canvas.drawRect(left, 0, left + mWidth, height, mPaint);
    }

    /** A drawable for a view's foreground that draws the left edge line over the view. */
    @NonNull
    Drawable newLeftEdgeDrawable() {
        return new LeftEdgeDrawable(mPaint.getColor(), mWidth);
    }

    private static final class LeftEdgeDrawable extends Drawable {
        private final Paint mPaint = new Paint();
        private final float mWidth;

        LeftEdgeDrawable(int color, float width) {
            mPaint.setColor(color);
            mWidth = width;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) return;
            canvas.drawRect(bounds.left, bounds.top, bounds.left + mWidth, bounds.bottom, mPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            mPaint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            mPaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
