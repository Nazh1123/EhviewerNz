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

package com.hippo.lib.glgallery;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.util.Log;
import android.view.MotionEvent;

import androidx.annotation.IntDef;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hippo.lib.glview.annotation.RenderThread;
import com.hippo.lib.glview.glrenderer.BasicTexture;
import com.hippo.lib.glview.glrenderer.GLCanvas;
import com.hippo.lib.glview.glrenderer.StringTexture;
import com.hippo.lib.glview.glrenderer.Texture;
import com.hippo.lib.glview.image.ImageTexture;
import com.hippo.lib.glview.image.ImageMovableTextTexture;
import com.hippo.lib.glview.util.GalleryUtils;
import com.hippo.lib.glview.view.AnimationTime;
import com.hippo.lib.glview.view.GLRoot;
import com.hippo.lib.glview.view.GLView;
import com.hippo.lib.glview.widget.GLEdgeView;
import com.hippo.lib.glview.widget.GLProgressView;
import com.hippo.lib.glview.widget.GLTextureView;
import com.hippo.lib.yorozuya.AssertError;
import com.hippo.lib.yorozuya.MathUtils;
import com.hippo.lib.yorozuya.Pool;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class GalleryView extends GLView implements GestureRecognizer.Listener {

    @IntDef({LAYOUT_LEFT_TO_RIGHT, LAYOUT_RIGHT_TO_LEFT, LAYOUT_TOP_TO_BOTTOM})
    @Retention(RetentionPolicy.SOURCE)
    public @interface LayoutMode {}

    @IntDef({SCALE_ORIGIN, SCALE_FIT_WIDTH, SCALE_FIT_HEIGHT, SCALE_FIT, SCALE_FIXED})
    @Retention(RetentionPolicy.SOURCE)
    public @interface ScaleMode {}

    @IntDef({START_POSITION_TOP_LEFT, START_POSITION_TOP_RIGHT, START_POSITION_BOTTOM_LEFT,
            START_POSITION_BOTTOM_RIGHT, START_POSITION_CENTER})
    @Retention(RetentionPolicy.SOURCE)
    public @interface StartPosition {}

    public static final int LAYOUT_LEFT_TO_RIGHT = 0;
    public static final int LAYOUT_RIGHT_TO_LEFT = 1;
    public static final int LAYOUT_TOP_TO_BOTTOM = 2;

    public static final int SCALE_ORIGIN = ImageView.SCALE_ORIGIN;
    public static final int SCALE_FIT_WIDTH = ImageView.SCALE_FIT_WIDTH;
    public static final int SCALE_FIT_HEIGHT = ImageView.SCALE_FIT_HEIGHT;
    public static final int SCALE_FIT = ImageView.SCALE_FIT;
    public static final int SCALE_FIXED = ImageView.SCALE_FIXED;

    public static final int START_POSITION_TOP_LEFT = ImageView.START_POSITION_TOP_LEFT;
    public static final int START_POSITION_TOP_RIGHT = ImageView.START_POSITION_TOP_RIGHT;
    public static final int START_POSITION_BOTTOM_LEFT = ImageView.START_POSITION_BOTTOM_LEFT;
    public static final int START_POSITION_BOTTOM_RIGHT = ImageView.START_POSITION_BOTTOM_RIGHT;
    public static final int START_POSITION_CENTER = ImageView.START_POSITION_CENTER;

    private static final int METHOD_ON_SINGLE_TAP_UP = 0;
    private static final int METHOD_ON_SINGLE_TAP_CONFIRMED = 1;
    private static final int METHOD_ON_DOUBLE_TAP = 2;
    private static final int METHOD_ON_DOUBLE_TAP_CONFIRMED = 3;
    private static final int METHOD_ON_LONG_PRESS = 4;
    private static final int METHOD_ON_SCROLL = 5;
    private static final int METHOD_ON_FLING = 6;
    private static final int METHOD_ON_SCALE_BEGIN = 7;
    private static final int METHOD_ON_SCALE = 8;
    private static final int METHOD_ON_SCALE_END = 9;
    private static final int METHOD_ON_DOWN = 10;
    private static final int METHOD_ON_UP = 11;
    private static final int METHOD_ON_POINTER_DOWN = 12;
    private static final int METHOD_ON_POINTER_UP = 13;
    private static final int METHOD_SET_LAYOUT_MODE = 14;
    private static final int METHOD_SET_CURRENT_PAGE = 15;
    private static final int METHOD_PAGE_LEFT = 16;
    private static final int METHOD_PAGE_RIGHT = 17;
    private static final int METHOD_SET_SCALE_MODE = 18;
    private static final int METHOD_SET_START_POSITION = 19;
    private static final int METHOD_ON_ATTACH_TO_ROOT = 20;
    private static final int METHOD_SET_PAGER_INTERVAL = 21;
    private static final int METHOD_SET_SCROLL_INTERVAL = 22;

    private final Context mContext;
    private Adapter mAdapter;
    private final GestureRecognizer mGestureRecognizer;
    @Nullable
    private final Listener mListener;

    private ImageMovableTextTexture mPageTextTexture;

    private PagerLayoutManager mPagerLayoutManager;
    private ScrollLayoutManager mScrollLayoutManager;
    @Nullable
    private LayoutManager mLayoutManager;

    private final GLEdgeView mEdgeView;
    private final Pool<GalleryPageView> mGalleryPageViewPool = new Pool<>(5);
    private GLProgressView mProgressCache;
    private GLTextureView mErrorViewCache;

    private final int mBackgroundColor;
    private int mPagerInterval;
    private int mScrollInterval;
    private final int mPageMinHeight;
    private final int mPageInfoInterval;
    private final int mProgressColor;
    private final int mProgressSize;
    private final int mPageTextColor;
    private final int mPageTextSize;
    private final Typeface mPageTextTypeface;
    private final int mErrorTextSize;
    private final int mErrorTextColor;

    private final String mDefaultErrorString;
    private final String mEmptyString;

    private boolean mEnableRequestFill = true;
    private boolean mRequestFill = false;
    private boolean mWillFill = false;

    private boolean mScale = false;
    private boolean mScroll = false;
    private boolean mFirstScroll = false;
    private boolean mSliderLongPressHandled = false;
    private volatile boolean mAnimatedPageControlAreasEnabled;
    private volatile ReaderKeyMap mReaderKeyMap = new ReaderKeyMap((int[][]) null);
    private volatile boolean mPageSwipeInProgress;

    private volatile int mLayoutMode = LAYOUT_RIGHT_TO_LEFT;
    private int mScaleMode = ImageView.SCALE_FIT;
    private int mStartPosition = ImageView.START_POSITION_TOP_LEFT;
    private int mIndex;

    private final List<Integer> mMethodList = new ArrayList<>(5);
    private final List<Object[]> mArgsList = new ArrayList<>(5);
    private final List<Integer> mMethodListTemp = new ArrayList<>(5);
    private final List<Object[]> mArgsListTemp = new ArrayList<>(5);
    private final List<PageKeyAction> mPendingPageKeyActions = new ArrayList<>();

    private record PageKeyAction(int action, int index) { }

    private final AtomicInteger mCurrentIndex = new AtomicInteger(GalleryPageView.INVALID_INDEX);
    private final AtomicLong mCurrentImageSize = new AtomicLong();

    public static class Builder {

        private final Context mContext;
        private final Adapter mAdapter;
        private Listener mListener;

        private int mLayoutMode = LAYOUT_LEFT_TO_RIGHT;
        private int mScaleMode = SCALE_FIT;
        private int mStartPosition = START_POSITION_TOP_LEFT;
        private int mStartPage = 0;

        private int mBackgroundColor = Color.BLACK;
        private int mEdgeColor = Color.WHITE;
        private int mPagerInterval = 48;
        private int mScrollInterval = 24;
        private int mPageMinHeight = 256;
        private int mPageInfoInterval = 24;
        private int mProgressColor = Color.WHITE;
        private int mProgressSize = 56;
        private int mPageTextColor = Color.WHITE;
        private int mPageTextSize = 56;
        private Typeface mPageTextTypeface = Typeface.DEFAULT;
        private int mErrorTextColor = Color.RED;
        private int mErrorTextSize = 24;
        private String mDefaultErrorString = "Error";
        private String mEmptyString = "Empty";

        public Builder(@NonNull Context context, @NonNull Adapter adapter) {
            mContext = context;
            mAdapter = adapter;
        }

        public Builder setListener(Listener listener) {
            mListener = listener;
            return this;
        }

        public Builder setLayoutMode(@LayoutMode int layoutMode) {
            mLayoutMode = layoutMode;
            return this;
        }

        public Builder setScaleMode(@ScaleMode int scaleMode) {
            mScaleMode = scaleMode;
            return this;
        }

        public Builder setStartPosition(@StartPosition int startPosition) {
            mStartPosition = startPosition;
            return this;
        }

        public Builder setStartPage(int startPage) {
            mStartPage = startPage;
            return this;
        }

        public Builder setBackgroundColor(int backgroundColor) {
            mBackgroundColor = backgroundColor;
            return this;
        }

        public Builder setEdgeColor(int edgeColor) {
            mEdgeColor = edgeColor;
            return this;
        }

        public Builder setPagerInterval(int pagerInterval) {
            mPagerInterval = pagerInterval;
            return this;
        }

        public Builder setScrollInterval(int scrollInterval) {
            mScrollInterval = scrollInterval;
            return this;
        }

        public Builder setPageMinHeight(int pageMinHeight) {
            mPageMinHeight = pageMinHeight;
            return this;
        }

        public Builder setPageInfoInterval(int pageInfoInterval) {
            mPageInfoInterval = pageInfoInterval;
            return this;
        }

        public Builder setProgressColor(int progressColor) {
            mProgressColor = progressColor;
            return this;
        }

        public Builder setProgressSize(int progressSize) {
            mProgressSize = progressSize;
            return this;
        }

        public Builder setPageTextColor(int pageTextColor) {
            mPageTextColor = pageTextColor;
            return this;
        }

        public Builder setPageTextSize(int pageTextSize) {
            mPageTextSize = pageTextSize;
            return this;
        }

        public Builder setPageTextTypeface(Typeface pageTextTypeface) {
            mPageTextTypeface = pageTextTypeface;
            return this;
        }

        public Builder setErrorTextColor(int errorTextColor) {
            mErrorTextColor = errorTextColor;
            return this;
        }

        public Builder setErrorTextSize(int errorTextSize) {
            mErrorTextSize = errorTextSize;
            return this;
        }

        public Builder setDefaultErrorString(String defaultErrorString) {
            mDefaultErrorString = defaultErrorString;
            return this;
        }

        public Builder setEmptyString(String emptyString) {
            mEmptyString = emptyString;
            return this;
        }

        public GalleryView build() {
            return new GalleryView(this);
        }
    }

    private GalleryView(Builder build) {
        mContext = build.mContext;
        mAdapter = build.mAdapter;
        mAdapter.setGalleryView(this);
        mListener = build.mListener;
        mGestureRecognizer = new GestureRecognizer(mContext, this);
        mEdgeView = new GLEdgeView(build.mEdgeColor);

        mLayoutMode = build.mLayoutMode;
        mScaleMode = build.mScaleMode;
        mStartPosition = build.mStartPosition;
        mIndex = MathUtils.clamp(build.mStartPage, 0, Integer.MAX_VALUE);

        mBackgroundColor = build.mBackgroundColor;
        mPageMinHeight = build.mPageMinHeight;
        mPagerInterval = build.mPagerInterval;
        mScrollInterval = build.mScrollInterval;
        mPageInfoInterval = build.mPageInfoInterval;
        mProgressColor = build.mProgressColor;
        mProgressSize = build.mProgressSize;
        mPageTextColor = build.mPageTextColor;
        mPageTextSize = build.mPageTextSize;
        mPageTextTypeface = build.mPageTextTypeface;
        mErrorTextColor = build.mErrorTextColor;
        mErrorTextSize = build.mErrorTextSize;

        mDefaultErrorString = build.mDefaultErrorString;
        mEmptyString = build.mEmptyString;

        setBackgroundColor(mBackgroundColor);
    }

    private void ensurePagerLayoutManager() {
        if (mPagerLayoutManager == null) {
            mPagerLayoutManager = new PagerLayoutManager(mContext, this,
                    mScaleMode, mStartPosition, 1.0f, mPagerInterval);
        }
    }

    private void ensureScrollLayoutManager() {
        if (mScrollLayoutManager == null) {
            mScrollLayoutManager = new ScrollLayoutManager(mContext, this, mScrollInterval);
        }
    }

    private void attachLayoutManager() {
        if (null != mLayoutManager) {
            return;
        }

        switch (mLayoutMode) {
            case LAYOUT_LEFT_TO_RIGHT:
                ensurePagerLayoutManager();
                mPagerLayoutManager.setMode(PagerLayoutManager.MODE_LEFT_TO_RIGHT);
                mPagerLayoutManager.onAttach(mAdapter);
                mPagerLayoutManager.setCurrentIndex(mIndex);
                mAdapter = null;
                mLayoutManager = mPagerLayoutManager;
                break;
            case LAYOUT_RIGHT_TO_LEFT:
                ensurePagerLayoutManager();
                mPagerLayoutManager.setMode(PagerLayoutManager.MODE_RIGHT_TO_LEFT);
                mPagerLayoutManager.onAttach(mAdapter);
                mPagerLayoutManager.setCurrentIndex(mIndex);
                mAdapter = null;
                mLayoutManager = mPagerLayoutManager;
                break;
            case LAYOUT_TOP_TO_BOTTOM:
                ensureScrollLayoutManager();
                mScrollLayoutManager.onAttach(mAdapter);
                mScrollLayoutManager.setCurrentIndex(mIndex);
                mAdapter = null;
                mLayoutManager = mScrollLayoutManager;
                break;
        }

        requestFill();
    }

    private void detachLayoutManager() {
        if (null == mLayoutManager) {
            return;
        }

        mIndex = mLayoutManager.getInternalCurrentIndex();
        mAdapter = mLayoutManager.onDetach();
        mLayoutManager = null;
    }

    @SuppressWarnings("deprecation")
    private void onAttachToRootInternal() {
        if (null == mPageTextTexture) {
            mPageTextTexture = ImageMovableTextTexture.create(mPageTextTypeface,
                    mPageTextSize, mPageTextColor,
                    new char[]{'0', '1', '2', '3', '4', '5', '6', '7', '8', '9'});
        }
        attachLayoutManager();
    }

    private void setPagerIntervalInternal(int interval) {
        mPagerInterval = interval;
        if (mPagerLayoutManager != null) {
            mPagerLayoutManager.setInterval(interval);
        }
    }

    private void setScrollIntervalInternal(int interval) {
        mScrollInterval = interval;
        if (mScrollLayoutManager != null) {
            mScrollLayoutManager.setInterval(interval);
        }
    }

    @Override
    public void onAttachToRoot(GLRoot root) {
        super.onAttachToRoot(root);
        mEdgeView.onAttachToRoot(root);
        postMethod(METHOD_ON_ATTACH_TO_ROOT);
    }

    @Override
    public void onDetachFromRoot() {
        // When detached, render() will not be called. So do it here
        detachLayoutManager();
        if (null != mPageTextTexture) {
            mPageTextTexture.recycle();
            mPageTextTexture = null;
        }

        super.onDetachFromRoot();
        mEdgeView.onDetachFromRoot();
    }

    @LayoutMode
    public static int sanitizeLayoutMode(int layoutMode) {
        if (layoutMode != GalleryView.LAYOUT_LEFT_TO_RIGHT &&
                layoutMode != GalleryView.LAYOUT_RIGHT_TO_LEFT &&
                layoutMode != GalleryView.LAYOUT_TOP_TO_BOTTOM) {
            return GalleryView.LAYOUT_LEFT_TO_RIGHT;
        } else {
            return layoutMode;
        }
    }

    @ScaleMode
    public static int sanitizeScaleMode(int scaleMode) {
        if (scaleMode != GalleryView.SCALE_ORIGIN &&
                scaleMode != GalleryView.SCALE_FIT_WIDTH &&
                scaleMode != GalleryView.SCALE_FIT_HEIGHT &&
                scaleMode != GalleryView.SCALE_FIT &&
                scaleMode != GalleryView.SCALE_FIXED) {
            return GalleryView.SCALE_FIT;
        } else {
            return scaleMode;
        }
    }

    @StartPosition
    public static int sanitizeStartPosition(int startPosition) {
        if (startPosition != GalleryView.START_POSITION_TOP_LEFT &&
                startPosition != GalleryView.START_POSITION_TOP_RIGHT &&
                startPosition != GalleryView.START_POSITION_BOTTOM_LEFT &&
                startPosition != GalleryView.START_POSITION_BOTTOM_RIGHT &&
                startPosition != GalleryView.START_POSITION_CENTER) {
            return GalleryView.START_POSITION_TOP_LEFT;
        } else {
            return startPosition;
        }
    }

    public int getLayoutMode() {
        return mLayoutMode;
    }

    public int getCurrentIndex() {
        return mCurrentIndex.get();
    }

    /**
     * Returns whether the current image and viewport use different non-square orientations.
     * The packed size is updated on the render thread and can safely be queried by the UI thread.
     */
    public boolean isCurrentImageOrientationDifferent(boolean viewportLandscape) {
        long size = mCurrentImageSize.get();
        int width = (int) (size >>> 32);
        int height = (int) size;
        return width > 0 && height > 0 && width != height
                && (width > height) != viewportLandscape;
    }

    @Override
    public void requestLayout() {
        // Do not need requestLayout, because the size will not change
        requestFill();
    }

    public void requestFill() {
        if (mEnableRequestFill) {
            mRequestFill = true;
            if (!mWillFill) {
                invalidate();
            }
        }
    }

    @Override
    protected boolean dispatchTouchEvent(MotionEvent event) {
        // Do not pass event to component, so handle event here
        mGestureRecognizer.onTouchEvent(event);
        return true;
    }

    GLEdgeView getEdgeView() {
        return mEdgeView;
    }

    String getDefaultErrorStr() {
        return mDefaultErrorString;
    }

    String getEmptyStr() {
        return mEmptyString;
    }

    boolean isFirstScroll() {
        boolean firstScroll = mFirstScroll;
        mFirstScroll = false;
        return firstScroll;
    }

    // Make sure method run in render thread to ensure thread safe
    private void postMethod(int method, Object... args) {
        synchronized (this) {
            mMethodList.add(method);
            mArgsList.add(args);
        }

        invalidate();
    }

    public void setLayoutMode(@LayoutMode int layoutMode) {
        postMethod(METHOD_SET_LAYOUT_MODE, layoutMode);
    }

    public void setCurrentPage(int page) {
        postMethod(METHOD_SET_CURRENT_PAGE, page);
    }

    public void pageLeft() {
        postMethod(METHOD_PAGE_LEFT);
    }

    public void pageRight() {
        postMethod(METHOD_PAGE_RIGHT);
    }

    public void setScaleMode(int scaleMode) {
        postMethod(METHOD_SET_SCALE_MODE, scaleMode);
    }

    public void setStartPosition(int startPosition) {
        postMethod(METHOD_SET_START_POSITION, startPosition);
    }

    public void setPagerInterval(int interval) {
        postMethod(METHOD_SET_PAGER_INTERVAL, interval);
    }

    public void setScrollInterval(int interval) {
        postMethod(METHOD_SET_SCROLL_INTERVAL, interval);
    }

    public void setReaderKeyMap(ReaderKeyMap mapping) {
        mReaderKeyMap = mapping == null ? new ReaderKeyMap((int[][]) null) : mapping;
    }

    /** Selects animated bindings and playback gestures only for a controllable current page. */
    public void setAnimatedPageControlAreasEnabled(boolean enabled) {
        mAnimatedPageControlAreasEnabled = enabled;
    }

    public boolean isPageSwipeInProgress() {
        return mPageSwipeInProgress;
    }

    @Override
    public boolean onSingleTapUp(float x, float y) {
        postMethod(METHOD_ON_SINGLE_TAP_UP, x, y);
        return true;
    }

    @Override
    public boolean onSingleTapConfirmed(float x, float y) {
        postMethod(METHOD_ON_SINGLE_TAP_CONFIRMED, x, y);
        return true;
    }

    @Override
    public boolean onDoubleTap(float x, float y) {
        postMethod(METHOD_ON_DOUBLE_TAP, x, y);
        return true;
    }

    @Override
    public boolean onDoubleTapConfirmed(float x, float y) {
        postMethod(METHOD_ON_DOUBLE_TAP_CONFIRMED, x, y);
        return true;
    }

    @Override
    public boolean isDoubleTapRegion(float x, float y) {
        if (isAnimatedPageControlArea(x, y)) return true;
        return readerKeyAction(x, y, ReaderKeyMap.DOUBLE_TAP) != ReaderKeyMap.NONE;
    }

    @Override
    public boolean isSameTapRegion(float x1, float y1, float x2, float y2) {
        ReaderKeyMap mapping = mReaderKeyMap;
        ReaderTouchAreas areas = mapping.areas(mLayoutMode);
        return areas.region(x1, y1, getWidth(), getHeight()) == areas.region(x2, y2, getWidth(), getHeight())
                && (!mAnimatedPageControlAreasEnabled
                || areas.isAnimatedControlArea(x1, y1, getWidth(), getHeight())
                == areas.isAnimatedControlArea(x2, y2, getWidth(), getHeight()));
    }

    private int readerKeyAction(float x, float y, int gesture) {
        ReaderKeyMap mapping = mReaderKeyMap;
        int region = mapping.areas(mLayoutMode).region(x, y, getWidth(), getHeight());
        return resolveSequentialSaveAction(mapping.resolvedAction(region, gesture, mLayoutMode,
                mAnimatedPageControlAreasEnabled), getCurrentIndex());
    }

    private int resolveSequentialSaveAction(int action, int index) {
        if (action == ReaderKeyMap.SAVE_PREVIOUS_SEQUENTIAL
                && (mListener == null || !mListener.isSequentialPlaybackEnabled()
                || mLayoutMode == LAYOUT_TOP_TO_BOTTOM || index <= 0)) {
            return ReaderKeyMap.NONE;
        }
        return action;
    }

    @RenderThread
    private void dispatchReaderKey(int gesture, float x, float y) {
        if (mLayoutManager == null || !mLayoutManager.isTapOrPressEnable()) return;
        ReaderKeyMap mapping = mReaderKeyMap;
        int direction = mLayoutMode;
        int region = mapping.areas(direction).region(x, y, getWidth(), getHeight());
        int index = mLayoutManager.getInternalCurrentIndex();
        int action = resolveSequentialSaveAction(mapping.resolvedAction(region, gesture, direction,
                mAnimatedPageControlAreasEnabled), index);
        switch (action) {
            case ReaderKeyMap.NONE -> { }
            case ReaderKeyMap.LEFT -> mLayoutManager.onPageLeft();
            case ReaderKeyMap.RIGHT -> mLayoutManager.onPageRight();
            case ReaderKeyMap.NEXT, ReaderKeyMap.PREVIOUS -> {
                int target = index + (action == ReaderKeyMap.NEXT ? 1 : -1);
                // The attached layout manager owns the adapter and validates page bounds.
                setCurrentPageInternal(target);
            }
            case ReaderKeyMap.MENU -> { if (mListener != null) mListener.onTapMenuArea(); }
            case ReaderKeyMap.CONTROLS -> { if (mListener != null) mListener.onTapSliderArea(); }
            case ReaderKeyMap.ZOOM -> mLayoutManager.onDoubleTapConfirmed(x, y);
            case ReaderKeyMap.PAGE_MENU -> {
                if (gesture == ReaderKeyMap.LONG_PRESS
                        && mapping.action(region, gesture, direction, mAnimatedPageControlAreasEnabled) == ReaderKeyMap.LEGACY) {
                    if (region > ReaderKeyMap.RIGHT_BOTTOM) index = mLayoutManager.getIndexUnder(x, y);
                    if (index != GalleryPageView.INVALID_INDEX && mListener != null) mListener.onLongPressPage(index);
                } else dispatchPageKeyAction(action, index);
            }
            default -> dispatchPageKeyAction(action, index);
        }
    }

    private void dispatchPageKeyAction(int action, int index) {
        if (mListener == null) return;
        if (mWillFill && index != mCurrentIndex.get()) {
            // A preceding tap in this frame changed pages. Report that page before its key action.
            mPendingPageKeyActions.add(new PageKeyAction(action, index));
        } else {
            mListener.onReaderKeyAction(action, index);
        }
    }

    @Override
    public void onLongPress(float x, float y) {
        if (mLayoutManager != null && !mLayoutManager.isTapOrPressEnable()) {
            return;
        }

        postMethod(METHOD_ON_LONG_PRESS, x, y);
    }

    @Override
    public boolean onScroll(float dx, float dy, float totalX, float totalY, float x, float y) {
        postMethod(METHOD_ON_SCROLL, dx, dy, totalX, totalY, x, y);
        return true;
    }

    @Override
    public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
        postMethod(METHOD_ON_FLING, velocityX, velocityY);
        return true;
    }

    @Override
    public boolean onScaleBegin(float focusX, float focusY) {
        postMethod(METHOD_ON_SCALE_BEGIN, focusX, focusY);
        return true;
    }

    @Override
    public boolean onScale(float focusX, float focusY, float scale) {
        postMethod(METHOD_ON_SCALE, focusX, focusY, scale);
        return true;
    }

    @Override
    public void onScaleEnd() {
        postMethod(METHOD_ON_SCALE_END);
    }

    @Override
    public void onDown(float x, float y) {
        postMethod(METHOD_ON_DOWN, x, y);
    }

    @Override
    public void onUp() {
        postMethod(METHOD_ON_UP);
    }

    @Override
    public void onPointerDown(float x, float y) {
        postMethod(METHOD_ON_POINTER_DOWN, x, y);
    }

    @Override
    public void onPointerUp() {
        postMethod(METHOD_ON_POINTER_UP);
    }

    @Override
    protected void onLayout(boolean changeSize, int left, int top, int right, int bottom) {
        mEdgeView.layout(left, top, right, bottom);

        // A handled configuration change keeps this GalleryView and its textures alive. Mark the
        // layout manager dirty so existing pages are measured and positioned against the new
        // viewport instead of retaining coordinates from the previous orientation.
        if (changeSize) {
            mRequestFill = true;
        }
        fill();

    }

    public boolean isAnimatedPageControlArea(float x, float y) {
        ReaderKeyMap mapping = mReaderKeyMap;
        return mAnimatedPageControlAreasEnabled && mapping.areas(mLayoutMode).isAnimatedControlArea(
                x, y, getWidth(), getHeight());
    }

    @RenderThread
    public void onDataChanged() {
        try{
            GalleryUtils.assertInRenderThread();
            if (mLayoutManager != null){
                mLayoutManager.onDataChanged();
            }
        } catch (AssertError e) {
            Log.e(this.getClass().getName(),e.getMessage(),e);
        }
    }

    @RenderThread
    public int onDataChanged(int[] newPositions) {
        GalleryUtils.assertInRenderThread();
        if (mLayoutManager != null) mLayoutManager.onDataChanged(newPositions);
        int current = mLayoutManager != null ? mLayoutManager.getCurrentIndex() : GalleryPageView.INVALID_INDEX;
        int previous = mCurrentIndex.getAndSet(current);
        if (previous != current && mListener != null) mListener.onUpdateCurrentIndex(current);
        return current;
    }

    private void onSingleTapUpInternal(float x, float y) {
        onSingleTapConfirmedInternal(x, y);
    }

    private GalleryPageView findPageUnder(float x, float y) {
        for (int i = 0, n = getComponentCount(); i < n; i++) {
            GLView view = getComponent(i);
            if (view instanceof GalleryPageView && view.bounds().contains((int) x, (int) y)) {
                return (GalleryPageView) view;
            }
        }
        return null;
    }

    private void onSingleTapConfirmedInternal(float x, float y) {
        if (mLayoutManager == null || !mLayoutManager.isTapOrPressEnable()) {
            return;
        }

        GalleryPageView page = findPageUnder(x, y);
        if (page != null &&
            page.getIndex() != GalleryPageView.INVALID_INDEX &&
            page.isError() &&
            page.isUnderInfo(x - page.bounds().left, y - page.bounds().top)) {
            if (mListener != null) {
                mListener.onTapErrorText(page.getIndex());
            }
        } else {
            dispatchReaderKey(ReaderKeyMap.TAP, x, y);
        }
    }

    private void onDoubleTapInternal(float x, float y) {
    }

    private void onDoubleTapConfirmedInternal(float x, float y) {
        if (mScale) {
            return;
        }

        if (isAnimatedPageControlArea(x, y)) {
            if (mListener != null) mListener.onDoubleTapSliderArea();
            return;
        }

        dispatchReaderKey(ReaderKeyMap.DOUBLE_TAP, x, y);
    }

    private void onLongPressInternal(float x, float y) {
        if (mScale) {
            return;
        }

        if (mLayoutManager == null) {
            return;
        }

        if (isAnimatedPageControlArea(x, y)) {
            GalleryPageView page = mLayoutManager.findPageByIndex(
                    mLayoutManager.getInternalCurrentIndex());
            ImageTexture texture = page != null ? page.getImageTexture() : null;
            if (texture != null && texture.isControllableAnimation()) {
                if (mListener != null && mListener.onLongPressSliderArea(texture)) {
                    mSliderLongPressHandled = true;
                    return;
                }
            }
        }

        dispatchReaderKey(ReaderKeyMap.LONG_PRESS, x, y);
    }

    private void onScrollInternal(float dx, float dy, float totalX, float totalY, float x, float y) {
        if (mScale) {
            return;
        }
        mScroll = true;

        if (mLayoutManager != null) {
            mLayoutManager.onScroll(dx, dy, totalX, totalY, x, y);
        }
    }

    private void onFlingInternal(float velocityX, float velocityY) {
        if (mLayoutManager != null) {
            mLayoutManager.onFling(velocityX, velocityY);
        }
    }

    private void onScaleBeginInternal(float focusX, float focusY) {
        onScaleInternal(focusX, focusY, 1.0f);
    }

    private void onScaleInternal(float focusX, float focusY, float scale) {
        if (mScroll || (mLayoutManager != null && !mLayoutManager.canScale())) {
            return;
        }
        mScale = true;

        if (mLayoutManager != null) {
            mLayoutManager.onScale(focusX, focusY, scale);
        }
    }

    private void onScaleEndInternal() {
    }

    private void onDownInternal(float x, float y) {
        mScale = false;
        mScroll = false;
        mFirstScroll = true;
        if (mLayoutManager != null) {
            mLayoutManager.onDown();
        }
    }

    private void onUpInternal() {
        if (mSliderLongPressHandled) {
            mSliderLongPressHandled = false;
            if (mListener != null) {
                mListener.onLongPressSliderAreaReleased();
            }
        }
        if (mLayoutManager != null) {
            mLayoutManager.onUp();
        }
    }

    private void onPointerDownInternal(float x, float y) {
        if (!mScroll && (mLayoutManager != null && mLayoutManager.canScale())) {
            mScale = true;
        }
    }

    private void onPointerUpInternal() {
    }

    private void setLayoutModeInternal(int layoutMode) {
        if (mLayoutMode == layoutMode) {
            return;
        }
        mLayoutMode = layoutMode;

        if (mLayoutManager == null) {
            return;
        }

        switch (mLayoutMode) {
            case LAYOUT_LEFT_TO_RIGHT:
                if (mLayoutManager == mPagerLayoutManager) {
                    // mPagerLayoutManager already attached, just change mode
                    mPagerLayoutManager.setMode(PagerLayoutManager.MODE_LEFT_TO_RIGHT);
                } else {
                    ensurePagerLayoutManager();
                    mPagerLayoutManager.setMode(PagerLayoutManager.MODE_LEFT_TO_RIGHT);
                    int index = mLayoutManager.getInternalCurrentIndex();
                    mPagerLayoutManager.onAttach(mLayoutManager.onDetach());
                    mPagerLayoutManager.setCurrentIndex(index);
                    mLayoutManager = mPagerLayoutManager;
                }
                break;
            case LAYOUT_RIGHT_TO_LEFT:
                if (mLayoutManager == mPagerLayoutManager) {
                    // mPagerLayoutManager already attached, just change mode
                    mPagerLayoutManager.setMode(PagerLayoutManager.MODE_RIGHT_TO_LEFT);
                } else {
                    ensurePagerLayoutManager();
                    mPagerLayoutManager.setMode(PagerLayoutManager.MODE_RIGHT_TO_LEFT);
                    int index = mLayoutManager.getInternalCurrentIndex();
                    mPagerLayoutManager.onAttach(mLayoutManager.onDetach());
                    mPagerLayoutManager.setCurrentIndex(index);
                    mLayoutManager = mPagerLayoutManager;
                }
                break;
            case LAYOUT_TOP_TO_BOTTOM:
                ensureScrollLayoutManager();
                int index = mLayoutManager.getInternalCurrentIndex();
                mScrollLayoutManager.onAttach(mLayoutManager.onDetach());
                mScrollLayoutManager.setCurrentIndex(index);
                mLayoutManager = mScrollLayoutManager;
                break;
        }

        requestFill();
    }

    private void setCurrentPageInternal(int page) {
        if (mLayoutManager != null) {
            mLayoutManager.setCurrentIndex(page);
        } else {
            mIndex = page;
        }
    }

    private void pageLeftInternal() {
        if (mLayoutManager != null) {
            mLayoutManager.onPageLeft();
        }
    }

    private void pageRightInternal() {
        if (mLayoutManager != null) {
            mLayoutManager.onPageRight();
        }
    }

    private void setScaleModeInternal(int scaleMode) {
        mScaleMode = scaleMode;
        if (mPagerLayoutManager != null) {
            mPagerLayoutManager.setScaleMode(scaleMode);
        }
    }

    private void setStartPositionInternal(int startPosition) {
        mStartPosition = startPosition;
        if (mPagerLayoutManager != null) {
            mPagerLayoutManager.setStartPosition(startPosition);
        }
    }

    @RenderThread
    void forceFill() {
        mRequestFill = true;
        fill();
    }

    @RenderThread
    private void fill() {
        GalleryUtils.assertInRenderThread();

        if (!mRequestFill) {
            return;
        }

        // Disable request layout
        mEnableRequestFill = false;
        if (mLayoutManager != null) {
            mLayoutManager.onFill();
        }
        mEnableRequestFill = true;
        mRequestFill = false;
    }

    private void dispatchMethod() {
        List<Integer> methodListTemp = mMethodListTemp;
        List<Object[]> argsListTemp = mArgsListTemp;

        synchronized (this) {
            if (mMethodList.isEmpty()) {
                return;
            }

            methodListTemp.addAll(mMethodList);
            argsListTemp.addAll(mArgsList);
            mMethodList.clear();
            mArgsList.clear();
        }

        for (int i = 0, n = methodListTemp.size(); i < n; i++) {
            int method = methodListTemp.get(i);
            Object[] args = argsListTemp.get(i);

            switch (method) {
                case METHOD_ON_SINGLE_TAP_UP:
                    onSingleTapUpInternal((Float) args[0], (Float) args[1]);
                    break;
                case METHOD_ON_SINGLE_TAP_CONFIRMED:
                    onSingleTapConfirmedInternal((Float) args[0], (Float) args[1]);
                    break;
                case METHOD_ON_DOUBLE_TAP:
                    onDoubleTapInternal((Float) args[0], (Float) args[1]);
                    break;
                case METHOD_ON_DOUBLE_TAP_CONFIRMED:
                    onDoubleTapConfirmedInternal((Float) args[0], (Float) args[1]);
                    break;
                case METHOD_ON_LONG_PRESS:
                    onLongPressInternal((Float) args[0], (Float) args[1]);
                    break;
                case METHOD_ON_SCROLL:
                    onScrollInternal((Float) args[0], (Float) args[1], (Float) args[2],
                            (Float) args[3], (Float) args[4], (Float) args[5]);
                    break;
                case METHOD_ON_FLING:
                    onFlingInternal((Float) args[0], (Float) args[1]);
                    break;
                case METHOD_ON_SCALE_BEGIN:
                    onScaleBeginInternal((Float) args[0], (Float) args[1]);
                    break;
                case METHOD_ON_SCALE:
                    onScaleInternal((Float) args[0], (Float) args[1], (Float) args[2]);
                    break;
                case METHOD_ON_SCALE_END:
                    onScaleEndInternal();
                    break;
                case METHOD_ON_DOWN:
                    onDownInternal((Float) args[0], (Float) args[1]);
                    break;
                case METHOD_ON_UP:
                    onUpInternal();
                    break;
                case METHOD_ON_POINTER_DOWN:
                    onPointerDownInternal((Float) args[0], (Float) args[1]);
                    break;
                case METHOD_ON_POINTER_UP:
                    onPointerUpInternal();
                    break;
                case METHOD_SET_LAYOUT_MODE:
                    setLayoutModeInternal((Integer) args[0]);
                    break;
                case METHOD_SET_CURRENT_PAGE:
                    setCurrentPageInternal((Integer) args[0]);
                    break;
                case METHOD_PAGE_LEFT:
                    pageLeftInternal();
                    break;
                case METHOD_PAGE_RIGHT:
                    pageRightInternal();
                    break;
                case METHOD_SET_SCALE_MODE:
                    setScaleModeInternal((Integer) args[0]);
                    break;
                case METHOD_SET_START_POSITION:
                    setStartPositionInternal((Integer) args[0]);
                    break;
                case METHOD_ON_ATTACH_TO_ROOT:
                    onAttachToRootInternal();
                    break;
                case METHOD_SET_PAGER_INTERVAL:
                    setPagerIntervalInternal((Integer) args[0]);
                    break;
                case METHOD_SET_SCROLL_INTERVAL:
                    setScrollIntervalInternal((Integer) args[0]);
                    break;
            }
        }

        methodListTemp.clear();
        argsListTemp.clear();
    }

    @Override
    public void render(GLCanvas canvas) {
        mWillFill = true;
        int oldCurrentIndex = mCurrentIndex.get();

        // Dispatch method
        dispatchMethod();

        long time = AnimationTime.get();
        if (mLayoutManager != null && mLayoutManager.onUpdateAnimation(time)) {
            invalidate();
        }

        mPageSwipeInProgress = mLayoutManager != null && mLayoutManager == mPagerLayoutManager
                && mPagerLayoutManager.isSwipeInProgress();

        fill();
        mWillFill = false;

        super.render(canvas);
        mEdgeView.render(canvas);

        int newCurrentIndex;
        if (mLayoutManager != null) {
            newCurrentIndex = mLayoutManager.getCurrentIndex();
        } else {
            newCurrentIndex = GalleryPageView.INVALID_INDEX;
        }
        mCurrentIndex.lazySet(newCurrentIndex);

        boolean pageChanged = oldCurrentIndex != newCurrentIndex;
        if (pageChanged) updateCurrentImageSize(newCurrentIndex);
        if (mListener != null) {
            if (pageChanged) mListener.onUpdateCurrentIndex(newCurrentIndex);
            for (PageKeyAction action : mPendingPageKeyActions) {
                if (action.index() == newCurrentIndex) {
                    mListener.onReaderKeyAction(action.action(), newCurrentIndex);
                }
            }
        }
        mPendingPageKeyActions.clear();
    }

    @RenderThread
    public GalleryPageView findPageByIndex(int id) {
        if (mLayoutManager != null) {
            return mLayoutManager.findPageByIndex(id);
        } else {
            return null;
        }
    }

    void notifyPageImageReady(int index) {
        if (index == mCurrentIndex.get()) {
            updateCurrentImageSize(index);
        }
        if (mListener != null) {
            mListener.onPageImageReady(index);
        }
    }

    private final Rect mAnimatedPageVisibilityRect = new Rect();

    // Called on the render thread for the current and neighbouring pager pages.
    void notifyAnimatedPageVisibility(GalleryPageView page, ImageTexture texture) {
        if (texture == null || !texture.isControllableAnimation() || mListener == null) {
            return;
        }
        ImageView imageView = page.getImageView();
        Rect visible = mAnimatedPageVisibilityRect;
        imageView.getValidRect(visible);
        long area = (long) imageView.getWidth() * imageView.getHeight();
        float fraction = area > 0
                ? (float) ((long) visible.width() * visible.height() / (double) area)
                : 0f;
        mListener.onAnimatedPageVisibility(texture, fraction);
    }

    void notifyAnimatedPageVisibility(GalleryPageView page) {
        notifyAnimatedPageVisibility(page, page.getImageTexture());
    }

    @RenderThread
    private void updateCurrentImageSize(int index) {
        GalleryPageView page = mLayoutManager == null
                ? null : mLayoutManager.findPageByIndex(index);
        ImageTexture texture = page == null ? null : page.getImageTexture();
        long size = texture == null ? 0L
                : ((long) texture.getWidth() << 32) | (texture.getHeight() & 0xffffffffL);
        mCurrentImageSize.lazySet(size);
    }

    GalleryPageView obtainPage() {
        GalleryPageView page = mGalleryPageViewPool.pop();
        if (page == null) {
            page = new GalleryPageView(mPageTextTexture,
                    mProgressColor, mBackgroundColor, mProgressSize,
                    mPageMinHeight, mPageInfoInterval);
        }
        return page;
    }

    void releasePage(GalleryPageView page) {
        mGalleryPageViewPool.push(page);
    }

    /**
     * Indeterminate GLProgressView
     */
    GLProgressView obtainProgress() {
        GLProgressView progress;
        if (mProgressCache != null) {
            progress = mProgressCache;
            mProgressCache = null;
        } else {
            progress = new GLProgressView();
            progress.setColor(mProgressColor);
            progress.setBgColor(mBackgroundColor);
            progress.setIndeterminate(true);
            progress.setMinimumWidth(mProgressSize);
            progress.setMinimumHeight(mProgressSize);
        }
        return progress;
    }

    /**
     * @param progress Indeterminate GLProgressView
     */
    void releaseProgress(GLProgressView progress) {
        mProgressCache = progress;
    }

    GLTextureView obtainErrorView() {
        GLTextureView errorView;
        if (mErrorViewCache != null) {
            errorView = mErrorViewCache;
            mErrorViewCache = null;
        } else {
            errorView = new GLTextureView();
        }
        return errorView;
    }

    void unbindErrorView(GLTextureView errorView) {
        Texture texture = errorView.getTexture();
        if (texture != null) {
            errorView.setTexture(null);
            if (texture instanceof BasicTexture) {
                ((BasicTexture) texture).recycle();
            }
        }
    }

    void bindErrorView(GLTextureView errorView, String error) {
        unbindErrorView(errorView);

        Texture texture = StringTexture.newInstance(error, mErrorTextSize, mErrorTextColor);
        errorView.setTexture(texture);
    }

    void releaseErrorView(GLTextureView errorView) {
        unbindErrorView(errorView);
        mErrorViewCache = errorView;
    }

    public void onTransferEnd(){
        if (mListener==null){
            return;
        }
        mListener.onAutoTransferDone();
    }

    public static abstract class Adapter {

        protected GalleryView mGalleryView;

        private void setGalleryView(@NonNull GalleryView galleryView) {
            mGalleryView = galleryView;
        }

        public void bind(GalleryPageView view, int index) {
            onBind(view, index);
            view.setIndex(index);
        }

        public void unbind(GalleryPageView view) {
            onUnbind(view, view.getIndex());
            view.setIndex(GalleryPageView.INVALID_INDEX);
        }

        public abstract void onBind(GalleryPageView view, int index);

        public abstract void onUnbind(GalleryPageView view, int index);

        public void onReindex(GalleryPageView view, int index) { view.setIndex(index); }

        /**
         * @return Null for no error
         */
        public abstract String getError();

        public abstract int size();
    }

    public static abstract class LayoutManager {

        protected GalleryView mGalleryView;

        public LayoutManager(@NonNull GalleryView galleryView) {
            mGalleryView = galleryView;
        }

        public abstract void onAttach(Adapter iterator);

        public abstract Adapter onDetach();

        public abstract void onFill();

        public abstract void onDown();

        public abstract void onUp();

        public abstract void onDoubleTapConfirmed(float x, float y);

        public abstract void onLongPress(float x, float y);

        public abstract void onScroll(float dx, float dy, float totalX, float totalY, float x, float y);

        public abstract void onFling(float velocityX, float velocityY);

        public abstract boolean canScale();

        public abstract void onScale(float focusX, float focusY, float scale);

        public abstract boolean onUpdateAnimation(long time);

        public abstract void onDataChanged();

        public void onDataChanged(int[] newPositions) { onDataChanged(); }

        protected static int mappedIndex(int index, int[] newPositions) {
            return index >= 0 && index < newPositions.length
                    ? newPositions[index] : GalleryPageView.INVALID_INDEX;
        }

        public abstract void onPageLeft();

        public abstract void onPageRight();

        public abstract boolean isTapOrPressEnable();

        public abstract GalleryPageView findPageByIndex(int index);

        /**
         * @return {@link GalleryPageView#INVALID_INDEX} for error
         */
        public abstract int getCurrentIndex();

        public abstract void setCurrentIndex(int index);

        public abstract int getIndexUnder(float x, float y);

        abstract int getInternalCurrentIndex();

        protected void placeCenter(GLView view) {
            int spec = GLView.MeasureSpec.makeMeasureSpec(GLView.LayoutParams.WRAP_CONTENT,
                    GLView.LayoutParams.WRAP_CONTENT);
            view.measure(spec, spec);
            int viewWidth = view.getMeasuredWidth();
            int viewHeight = view.getMeasuredHeight();
            int viewLeft = mGalleryView.getWidth() / 2 - viewWidth / 2;
            int viewTop = mGalleryView.getHeight() / 2 - viewHeight / 2;
            view.layout(viewLeft, viewTop, viewLeft + viewWidth, viewTop + viewHeight);
        }
    }

    public interface Listener {
        default void onReaderKeyAction(int action, int index) { }

        /** Current playback setting, queried when choosing tap recognition and dispatching keys. */
        default boolean isSequentialPlaybackEnabled() { return false; }

        @RenderThread
        void onUpdateCurrentIndex(int index);

        void onPageImageReady(int index);

        @RenderThread
        void onAnimatedPageVisibility(ImageTexture texture, float visibleFraction);

        @RenderThread
        void onTapSliderArea();

        @RenderThread
        void onDoubleTapSliderArea();

        @RenderThread
        void onTapMenuArea();

        @RenderThread
        void onTapErrorText(int index);

        @RenderThread
        void onLongPressPage(int index);

        @RenderThread
        boolean onLongPressSliderArea(ImageTexture texture);

        @RenderThread
        void onLongPressSliderAreaReleased();

        void onAutoTransferDone();
    }
}
