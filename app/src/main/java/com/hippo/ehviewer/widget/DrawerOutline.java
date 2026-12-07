package com.hippo.ehviewer.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.hippo.ehviewer.R;

/**
 * Draws a line along the edge of a side drawer that faces the content, in themes that define
 * {@code drawerOutlineColor}. The other three edges sit on the screen edges and stay bare.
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
}
