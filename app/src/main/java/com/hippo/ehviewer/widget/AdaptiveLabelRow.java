/*
 * Copyright 2026 Hippo Seven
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
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

import com.hippo.lib.yorozuya.LayoutUtils;

/**
 * Lays out exactly two children, a label and a value. The value sits to the right of the label
 * when both fit on one line; otherwise the value moves below the label.
 */
public class AdaptiveLabelRow extends ViewGroup {

    private final int mHorizontalGap;
    private final int mVerticalGap;
    private boolean mStacked;

    public AdaptiveLabelRow(Context context) {
        this(context, null);
    }

    public AdaptiveLabelRow(Context context, AttributeSet attrs) {
        super(context, attrs);
        mHorizontalGap = LayoutUtils.dp2pix(context, 8);
        mVerticalGap = LayoutUtils.dp2pix(context, 6);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        View label = getChildAt(0);
        View value = getChildAt(1);
        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int paddingH = getPaddingLeft() + getPaddingRight();
        int paddingV = getPaddingTop() + getPaddingBottom();
        int available = widthMode == MeasureSpec.UNSPECIFIED
                ? Integer.MAX_VALUE : Math.max(0, MeasureSpec.getSize(widthMeasureSpec) - paddingH);

        int childWidthSpec = widthMode == MeasureSpec.UNSPECIFIED
                ? MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                : MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST);
        int childHeightSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        label.measure(childWidthSpec, childHeightSpec);
        value.measure(childWidthSpec, childHeightSpec);

        int labelWidth = label.getMeasuredWidth();
        int valueWidth = value.getMeasuredWidth();
        int width;
        int height;
        // Compare in long so an UNSPECIFIED width (Integer.MAX_VALUE) cannot overflow.
        mStacked = (long) labelWidth + mHorizontalGap + valueWidth > available;
        if (mStacked) {
            width = Math.max(labelWidth, valueWidth);
            height = label.getMeasuredHeight() + mVerticalGap + value.getMeasuredHeight();
        } else {
            width = labelWidth + mHorizontalGap + valueWidth;
            height = Math.max(label.getMeasuredHeight(), value.getMeasuredHeight());
        }
        setMeasuredDimension(resolveSize(width + paddingH, widthMeasureSpec),
                resolveSize(height + paddingV, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        View label = getChildAt(0);
        View value = getChildAt(1);
        int left = getPaddingLeft();
        int top = getPaddingTop();
        int labelWidth = label.getMeasuredWidth();
        int labelHeight = label.getMeasuredHeight();
        int valueWidth = value.getMeasuredWidth();
        int valueHeight = value.getMeasuredHeight();
        if (mStacked) {
            label.layout(left, top, left + labelWidth, top + labelHeight);
            int valueTop = top + labelHeight + mVerticalGap;
            value.layout(left, valueTop, left + valueWidth, valueTop + valueHeight);
        } else {
            int rowHeight = Math.max(labelHeight, valueHeight);
            int labelTop = top + (rowHeight - labelHeight) / 2;
            label.layout(left, labelTop, left + labelWidth, labelTop + labelHeight);
            int valueLeft = left + labelWidth + mHorizontalGap;
            int valueTop = top + (rowHeight - valueHeight) / 2;
            value.layout(valueLeft, valueTop, valueLeft + valueWidth, valueTop + valueHeight);
        }
    }
}
