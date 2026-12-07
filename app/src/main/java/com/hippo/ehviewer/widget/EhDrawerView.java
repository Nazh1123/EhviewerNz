/*
 * Copyright 2016 Hippo Seven
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.hippo.ehviewer.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import androidx.annotation.NonNull;

import com.hippo.drawerlayout.DrawerLayoutChild;
import com.hippo.widget.DrawerView;

public class EhDrawerView extends DrawerView implements DrawerLayoutChild {

    private int mWindowPaddingTop;
    private int mWindowPaddingBottom;
    private boolean mFullWidth;
    private int mFixedWidth;
    private DrawerOutline mOutline;

    public void setFullWidth(boolean fullWidth) {
        mFullWidth = fullWidth;
        requestLayout();
    }

    public boolean isFullWidth() {
        return mFullWidth;
    }

    /** @param width a width in pixels the drawer keeps, or 0 to use the default drawer width. */
    public void setFixedWidth(int width) {
        if (mFixedWidth == width) return;
        mFixedWidth = Math.max(0, width);
        requestLayout();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        if (mFullWidth && getParent() instanceof android.view.View parent) {
            widthSpec = MeasureSpec.makeMeasureSpec(parent.getMeasuredWidth(), MeasureSpec.EXACTLY);
        } else if (mFixedWidth > 0) {
            int width = mFixedWidth;
            if (MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED) {
                width = Math.min(width, MeasureSpec.getSize(widthSpec));
            }
            widthSpec = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    public EhDrawerView(Context context) {
        super(context);
        initOutline();
    }

    public EhDrawerView(Context context, AttributeSet attrs) {
        super(context, attrs);
        initOutline();
    }

    public EhDrawerView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        initOutline();
    }

    private void initOutline() {
        mOutline = DrawerOutline.from(getContext());
        if (mOutline != null) {
            setWillNotDraw(false);
        }
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        super.draw(canvas);
        // This drawer opens from the right, so its left edge meets the content. A full width
        // drawer has no such edge once open.
        if (mOutline != null && !mFullWidth) {
            mOutline.draw(canvas, this, false);
        }
    }

    @Override
    public void onGetWindowPadding(int top, int bottom) {
        mWindowPaddingTop = top;
        mWindowPaddingBottom = bottom;
    }

    @Override
    public int getAdditionalTopMargin() {
        return mWindowPaddingTop;
    }

    public int getAdditionalBottomMargin() {
        return mWindowPaddingBottom;
    }
}
