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

package com.hippo.ehviewer.ui.scene;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Resources;
import android.os.Bundle;
import android.util.Pair;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.hippo.easyrecyclerview.EasyRecyclerView;
import com.hippo.easyrecyclerview.MarginItemDecoration;
import com.hippo.ehviewer.Analytics;
import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.gallery.ReadingHistory;
import com.hippo.ehviewer.client.EhClient;
import com.hippo.ehviewer.client.EhRequest;
import com.hippo.ehviewer.client.EhUrl;
import com.hippo.ehviewer.client.data.GalleryDetail;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.client.data.GalleryPreview;
import com.hippo.ehviewer.client.data.PreviewSet;
import com.hippo.ehviewer.client.exception.EhException;
import com.hippo.ehviewer.event.GalleryActivityEvent;
import com.hippo.ehviewer.ui.GalleryActivity;
import com.hippo.ehviewer.ui.MainActivity;
import com.hippo.ehviewer.ui.scene.gallery.detail.GalleryPreviewsQuickActions;
import com.hippo.ehviewer.widget.HoldThumbnailPreview;
import com.hippo.scene.SceneFragment;
import com.hippo.widget.ContentLayout;
import com.hippo.widget.LoadImageView;
import com.hippo.widget.Slider;
import com.hippo.widget.recyclerview.AutoGridLayoutManager;
import com.hippo.lib.yorozuya.AssertUtils;
import com.hippo.lib.yorozuya.LayoutUtils;
import com.hippo.lib.yorozuya.ViewUtils;

import org.greenrobot.eventbus.EventBus;

import java.util.ArrayList;
import java.util.Locale;

public class GalleryPreviewsScene extends ToolbarScene implements EasyRecyclerView.OnItemClickListener {

    public static final String KEY_GALLERY_INFO = "gallery_info";
    public static final String KEY_INITIAL_PAGE = "initial_page";
    public static final String KEY_LOCAL_DIRECTORY = "local_directory";
    private String mLocalDirectory;
    private final static String KEY_HAS_FIRST_REFRESH = "has_first_refresh";
    private static final int COLUMN_WIDTH_UNSET = -1;
    private static final int MAX_PREVIEW_COLUMNS = 8;
    private static final int COMPACT_PREVIEW_COLUMNS = 6;
    private static final float SCALE_DISTANCE_MULTIPLIER = 1.5f;

    /*---------------
     Whole life cycle
     ---------------*/
    @Nullable
    private EhClient mClient;
    @Nullable
    private GalleryInfo mGalleryInfo;
    private int mInitialPage;

    /*---------------
     View life cycle
     ---------------*/
    @Nullable
    private EasyRecyclerView mRecyclerView;
    @Nullable
    private GalleryPreviewAdapter mAdapter;
    @Nullable
    private GalleryPreviewHelper mHelper;
    // The helper of the destroyed view, kept so its parked data can be released with the scene.
    @Nullable
    private GalleryPreviewHelper mSavedStateHelper;
    @Nullable
    private AutoGridLayoutManager mLayoutManager;
    @Nullable
    private ScaleGestureDetector mScaleGestureDetector;
    @Nullable
    private RecyclerView.OnItemTouchListener mScaleTouchListener;
    private final HoldThumbnailPreview mThumbnailPreview = new HoldThumbnailPreview();
    @Nullable
    private GalleryPreviewsQuickActions mQuickActions;

    private int mPreviewColumnWidth = COLUMN_WIDTH_UNSET;
    private float mPreviewColumnWidthExact = COLUMN_WIDTH_UNSET;
    private int mMaxPreviewColumnWidth;
    private int mAppliedThumbSize = Integer.MIN_VALUE;
    private int mPortraitPreviewColumns;
    private boolean mCompactPreviewGrid;

    private boolean mHasFirstRefresh = false;
    // The detail scene already parsed page 0; the first load shows it instead of fetching it again.
    private boolean mDetailFirstPageAvailable = true;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Context context = getEHContext();
        AssertUtils.assertNotNull(context);
        mClient = EhApplication.getEhClient(context);
        onInit();
//        if (savedInstanceState == null) {
//            onInit();
//        } else {
//            onRestore(savedInstanceState);
//        }
    }

    private void onInit() {
        Bundle args = getArguments();
        if (args == null) {
            return;
        }

        mGalleryInfo = args.getParcelable(KEY_GALLERY_INFO);
        mLocalDirectory = args.getString(KEY_LOCAL_DIRECTORY);
        mInitialPage = Math.max(0, args.getInt(KEY_INITIAL_PAGE, 0));
    }

    private void onRestore(@NonNull Bundle savedInstanceState) {
        mGalleryInfo = savedInstanceState.getParcelable(KEY_GALLERY_INFO);
        mHasFirstRefresh = savedInstanceState.getBoolean(KEY_HAS_FIRST_REFRESH);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
//        super.onSaveInstanceState(outState);

//        boolean hasFirstRefresh;
//        if (mHelper != null && 1 == mHelper.getShownViewIndex()) {
//            hasFirstRefresh = false;
//        } else {
//            hasFirstRefresh = mHasFirstRefresh;
//        }
//        outState.putBoolean(KEY_HAS_FIRST_REFRESH, hasFirstRefresh);
//        outState.putParcelable(KEY_GALLERY_INFO, mGalleryInfo);
    }

    @Nullable
    @Override
    public View onCreateView3(LayoutInflater inflater,
                              @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        ContentLayout contentLayout = (ContentLayout) inflater.inflate(
                R.layout.scene_gallery_previews, container, false);
        contentLayout.hideFastScroll();
        mRecyclerView = contentLayout.getRecyclerView();

        Context context = getEHContext();
        AssertUtils.assertNotNull(context);
        Resources resources = context.getResources();

        mCompactPreviewGrid = false;
        mAdapter = new GalleryPreviewAdapter();
        mRecyclerView.setAdapter(mAdapter);
        int thumbSize = Settings.getPreviewThumbSize();
        mPortraitPreviewColumns = Settings.getThumbPortraitColumns(thumbSize);
        if (mAppliedThumbSize != thumbSize) {
            mAppliedThumbSize = thumbSize;
            mPreviewColumnWidth = COLUMN_WIDTH_UNSET;
        }
        if (mPortraitPreviewColumns == 0) {
            mMaxPreviewColumnWidth = resources.getDimensionPixelOffset(
                    R.dimen.gallery_grid_column_width_large);
        }
        if (mPreviewColumnWidth == COLUMN_WIDTH_UNSET && mPortraitPreviewColumns == 0) {
            mPreviewColumnWidth = resources.getDimensionPixelOffset(Settings.getThumbSizeResId(thumbSize));
            mPreviewColumnWidthExact = mPreviewColumnWidth;
        }
        mLayoutManager = new AutoGridLayoutManager(context, mPreviewColumnWidth);
        if (mPreviewColumnWidth == COLUMN_WIDTH_UNSET) {
            mLayoutManager.setPortraitSpanCount(resources, mPortraitPreviewColumns);
        }
        mLayoutManager.setStrategy(AutoGridLayoutManager.STRATEGY_SUITABLE_SIZE);
        mLayoutManager.setMaxSpanCount(mPortraitPreviewColumns > 0
                ? Integer.MAX_VALUE : MAX_PREVIEW_COLUMNS);
        mLayoutManager.addOnUpdateSpanCountListener(spanCount -> {
            if (mPreviewColumnWidth == COLUMN_WIDTH_UNSET) {
                mPreviewColumnWidth = mLayoutManager.getColumnSize();
                mPreviewColumnWidthExact = mPreviewColumnWidth;
                mMaxPreviewColumnWidth = mPreviewColumnWidth * mPortraitPreviewColumns;
            }
            EasyRecyclerView recyclerView = mRecyclerView;
            if (recyclerView != null) {
                recyclerView.post(() -> {
                    if (mRecyclerView == recyclerView) {
                        updateCompactPreviewGrid(spanCount >= COMPACT_PREVIEW_COLUMNS);
                    }
                });
            }
        });
        mRecyclerView.setLayoutManager(mLayoutManager);
        mRecyclerView.setClipToPadding(false);
        mRecyclerView.setOnItemClickListener(this);
        mThumbnailPreview.attachToRecyclerView(mRecyclerView);
        mRecyclerView.setOnItemLongClickListener((parent, view, position, id) -> {
            LoadImageView image = view.findViewById(R.id.image);
            return image != null && !image.mFailed && mThumbnailPreview.show(image);
        });
        int padding = LayoutUtils.dp2pix(context, 4);
        MarginItemDecoration decoration = new MarginItemDecoration(
                padding, padding, padding, padding, padding);
        mRecyclerView.addItemDecoration(decoration);
        decoration.applyPaddings(mRecyclerView);

        mScaleGestureDetector = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScaleBegin(ScaleGestureDetector detector) {
                        return true;
                    }

                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        return updatePreviewColumnWidth(detector.getScaleFactor());
                    }
                });
        mScaleTouchListener = new RecyclerView.SimpleOnItemTouchListener() {
            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView recyclerView,
                                                 @NonNull MotionEvent event) {
                if (mScaleGestureDetector == null) {
                    return false;
                }
                mScaleGestureDetector.onTouchEvent(event);
                return mScaleGestureDetector.isInProgress();
            }

            @Override
            public void onTouchEvent(@NonNull RecyclerView recyclerView,
                                     @NonNull MotionEvent event) {
                if (mScaleGestureDetector != null) {
                    mScaleGestureDetector.onTouchEvent(event);
                }
            }
        };
        mRecyclerView.addOnItemTouchListener(mScaleTouchListener);

        mHelper = new GalleryPreviewHelper();
        contentLayout.setHelper(mHelper);
        // The new view restores the parked data, so the old helper no longer owns any.
        mSavedStateHelper = null;

        // Only refresh for the first time
        if (!mHasFirstRefresh) {
            mHasFirstRefresh = true;
            if (mInitialPage > 0) {
                mHelper.doGetData(ContentLayout.ContentHelper.TYPE_SOMEWHERE, mInitialPage,
                        ContentLayout.ContentHelper.REFRESH_TYPE_PROGRESS_VIEW);
            } else {
                mHelper.firstRefresh();
                if (mHelper.size() > 0) {
                    // Page 0 came from the detail scene in the same call: skip the progress fade.
                    mHelper.showContent(false);
                }
            }
        }

        return contentLayout;
    }

    @Override
    public void onDestroy() {
        if (mSavedStateHelper != null && isLeavingForGood()) {
            // Saving the view state parks the previews in the application until a restore claims them.
            mSavedStateHelper.releaseSavedData();
        }
        mSavedStateHelper = null;
        super.onDestroy();
    }

    @Override
    public void onDestroyView() {
        mThumbnailPreview.dispose();
        super.onDestroyView();

        if (null != mHelper) {
            if (1 == mHelper.getShownViewIndex()) {
                mHasFirstRefresh = false;
            }
        }
        mSavedStateHelper = mHelper;
        mHelper = null;
        if (mLocalDirectory != null) mHasFirstRefresh = false;
        if (null != mRecyclerView) {
            mRecyclerView.stopScroll();
            if (mScaleTouchListener != null) {
                mRecyclerView.removeOnItemTouchListener(mScaleTouchListener);
            }
            mRecyclerView = null;
        }

        mScaleTouchListener = null;
        mScaleGestureDetector = null;
        mLayoutManager = null;
        mAdapter = null;
    }

    @Override public void onPause() {
        mThumbnailPreview.dismiss();
        super.onPause();
    }

    private boolean updatePreviewColumnWidth(float scaleFactor) {
        if (Float.isNaN(scaleFactor) || Float.isInfinite(scaleFactor) || scaleFactor <= 0f
                || mLayoutManager == null
                || mPreviewColumnWidth == COLUMN_WIDTH_UNSET
                || mRecyclerView == null) {
            return false;
        }

        float adjustedScaleFactor = 1f
                + (scaleFactor - 1f) / SCALE_DISTANCE_MULTIPLIER;
        int minPreviewColumnWidth = getMinPreviewColumnWidth();
        mPreviewColumnWidthExact = Math.max(minPreviewColumnWidth,
                Math.min(mMaxPreviewColumnWidth,
                        mPreviewColumnWidthExact * adjustedScaleFactor));
        int newColumnWidth = Math.round(mPreviewColumnWidthExact);
        if (newColumnWidth != mPreviewColumnWidth) {
            mPreviewColumnWidth = newColumnWidth;
            mLayoutManager.setColumnSize(newColumnWidth);
            mRecyclerView.requestLayout();
        }
        return true;
    }

    private int getMinPreviewColumnWidth() {
        if (mPortraitPreviewColumns > 0) {
            return Math.max(1, Math.round(mMaxPreviewColumnWidth / (float) MAX_PREVIEW_COLUMNS));
        }
        if (mRecyclerView == null) {
            return 1;
        }
        int totalWidth = mRecyclerView.getWidth()
                - mRecyclerView.getPaddingLeft() - mRecyclerView.getPaddingRight();
        if (totalWidth <= 0) {
            return 1;
        }
        int widthForEightColumns = (int) Math.ceil(
                totalWidth / (double) MAX_PREVIEW_COLUMNS);
        return Math.min(mMaxPreviewColumnWidth, Math.max(1, widthForEightColumns));
    }

    private void updateCompactPreviewGrid(boolean compact) {
        if (mCompactPreviewGrid == compact || mRecyclerView == null) {
            return;
        }

        mCompactPreviewGrid = compact;
        for (int i = 0; i < mRecyclerView.getChildCount(); i++) {
            View child = mRecyclerView.getChildAt(i);
            TextView text = (TextView) child.findViewById(R.id.text);
            if (text != null) {
                text.setVisibility(compact ? View.GONE : View.VISIBLE);
            }
        }
        mRecyclerView.requestLayout();
    }

    @Override
    public void onViewCreated(View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        setTitle(R.string.gallery_previews);
        setNavigationIcon(R.drawable.v_arrow_left_dark_x24);
    }

    @Override
    public int getMenuResId() {
        return R.menu.scene_gallery_previews;
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        Context context = getEHContext();
        if (null == context) {
            return false;
        }

        int id = item.getItemId();
        switch (id) {
            case R.id.action_go_to:
                if (mHelper == null) {
                    return true;
                }
                int pages = mHelper.getPages();
                if (pages > 0 && mHelper.canGoTo()) {
                    GoToDialogHelper helper = new GoToDialogHelper(pages, mHelper.getPageForTop());
                    AlertDialog dialog = new AlertDialog.Builder(context).setTitle(R.string.go_to)
                            .setView(R.layout.dialog_go_to)
                            .setPositiveButton(android.R.string.ok, null)
                            .create();
                    dialog.show();
                    helper.setDialog(dialog);
                }
                return true;
        }
        return false;
    }

    @Override
    public void onNavigationClick(View view) {
        onBackPressed();
    }

    /** The quick actions of the detail page that opened the previews. */
    @Override
    public View onCreateDrawerView(LayoutInflater inflater, @Nullable ViewGroup container,
                                   @Nullable Bundle savedInstanceState) {
        mQuickActions = GalleryPreviewsQuickActions.from(getArguments(),
                new GalleryPreviewsQuickActions.Callback() {
                    @Override
                    public void onBackToTop() {
                        closeDrawer(Gravity.RIGHT);
                        if (mRecyclerView != null) {
                            mRecyclerView.stopScroll();
                            mRecyclerView.scrollToPosition(0);
                        }
                    }

                    @Override
                    public void onDetailAction(int action, boolean longClick) {
                        closeDrawer(Gravity.RIGHT);
                        setResult(RESULT_OK, GalleryPreviewsQuickActions.result(action, longClick));
                        finish();
                    }
                });
        return mQuickActions != null ? mQuickActions.create(inflater.getContext()) : null;
    }

    /** Asked before the drawer view is created. */
    @Override
    public int getDrawerFixedWidth() {
        Context context = getEHContext();
        return context != null && GalleryPreviewsQuickActions.isAvailable(getArguments())
                ? GalleryPreviewsQuickActions.getWidth(context) : 0;
    }

    @Override
    public void onRightDrawerSlide(float percent) {
        if (mQuickActions != null) mQuickActions.onDrawerSlide(percent);
    }

    @Override
    public void onDestroyDrawerView() {
        mQuickActions = null;
        super.onDestroyDrawerView();
    }

    @Override
    public boolean onItemClick(EasyRecyclerView parent, View view, int position, long id) {
        Context context = getEHContext();
        if (null != context && null != mHelper && null != mGalleryInfo) {
            GalleryPreview p = mHelper.getDataAtEx(position);
            if (p != null) {
                try {
                    Intent intent = new Intent(context, GalleryActivity.class);
                    intent.putExtra(ReadingHistory.KEY_SOURCE, ReadingHistory.PREVIEW);
                    intent.setAction(GalleryActivity.ACTION_EH);
                    intent.putExtra(GalleryActivity.DATA_IN_EVENT, true);
//                    intent.putExtra(GalleryActivity.KEY_PAGE, p.getPosition());
                    startActivity(intent);
                    EventBus.getDefault().postSticky(new GalleryActivityEvent(p.getPosition(), mGalleryInfo));
                } catch (RuntimeException e) {
                    Analytics.recordException(e);
                }
            }
        }
        return true;
    }

    private class GalleryPreviewHolder extends RecyclerView.ViewHolder {

        public LoadImageView image;
        public TextView text;

        public GalleryPreviewHolder(View itemView) {
            super(itemView);

            image = (LoadImageView) itemView.findViewById(R.id.image);
            text = (TextView) itemView.findViewById(R.id.text);
        }
    }

    private class GalleryPreviewAdapter extends RecyclerView.Adapter<GalleryPreviewHolder> {

        private final LayoutInflater mInflater;

        public GalleryPreviewAdapter() {
            mInflater = getLayoutInflater2();
            AssertUtils.assertNotNull(mInflater);
        }

        @Override
        public GalleryPreviewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            return new GalleryPreviewHolder(mInflater.inflate(R.layout.item_gallery_preview, parent, false));
        }

        @Override
        @SuppressLint("SetTextI18n")
        public void onBindViewHolder(GalleryPreviewHolder holder, int position) {
            if (null != mHelper) {
                GalleryPreview preview = mHelper.getDataAtEx(position);
                if (preview != null) {
                    preview.load(holder.image);
                    holder.text.setText(Integer.toString(preview.getPosition() + 1));
                    holder.text.setVisibility(mCompactPreviewGrid ? View.GONE : View.VISIBLE);
                }
            }
        }

        @Override
        public int getItemCount() {
            return mHelper != null ? mHelper.size() : 0;
        }
    }

    private class GalleryPreviewHelper extends ContentLayout.ContentHelper<GalleryPreview> {

        @Override
        protected void getPageData(final int taskId, int type, int page) {
            if (mLocalDirectory != null) {
                Context context = getContext();
                String directory = mLocalDirectory;
                EhApplication.getExecutorService(context).execute(() -> {
                    try {
                        com.hippo.unifile.UniFile dir = com.hippo.unifile.UniFile.fromUri(context, android.net.Uri.parse(directory));
                        ArrayList<GalleryPreview> all = com.hippo.ehviewer.ui.scene.gallery.detail.OfflineGalleryDetail.readPreviews(dir);
                        int pages = Math.max(1, (all.size() + 59) / 60);
                        int current = Math.max(0, Math.min(page, pages - 1));
                        int from = Math.min(current * 60, all.size());
                        ArrayList<GalleryPreview> result = new ArrayList<>(all.subList(from, Math.min(from + 60, all.size())));
                        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                            if (mHelper == this && isCurrentTask(taskId)) onGetPageData(taskId, pages, current, result);
                        });
                    } catch (Exception error) {
                        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                            if (mHelper == this && isCurrentTask(taskId)) onGetException(taskId, error);
                        });
                    }
                });
                return;
            }
            if (consumeDetailFirstPage(taskId, page)) {
                return;
            }
            MainActivity activity = getActivity2();
            if (null == activity || null == mClient || null == mGalleryInfo) {
                try {
                    onGetException(taskId, new EhException(getString(R.string.error_cannot_find_gallery)));
                } catch (IllegalStateException ignore) {

                }
                return;
            }

            String url = EhUrl.getGalleryDetailUrl(mGalleryInfo.gid, mGalleryInfo.token, page, false);
            EhRequest request = new EhRequest();
            request.setMethod(EhClient.METHOD_GET_PREVIEW_SET);
            request.setCallback(new GetPreviewSetListener(getContext(),
                    activity.getStageId(), getTag(), taskId));
            request.setArgs(url);
            mClient.execute(request);
        }

        @Override
        protected void getPageData(int taskId, int type, int page, String append) {
            // empty
        }

        @Override
        protected void getExPageData(int pageAction, int taskId, int page) {
            if (mLocalDirectory != null) {
                getPageData(taskId, pageAction, page);
                return;
            }
            MainActivity activity = getActivity2();
            if (null == activity || null == mClient || null == mGalleryInfo) {
                onGetException(taskId, new EhException(getString(R.string.error_cannot_find_gallery)));
                return;
            }

            String url = EhUrl.getGalleryDetailUrl(mGalleryInfo.gid, mGalleryInfo.token, page, false);
            EhRequest request = new EhRequest();
            request.setMethod(EhClient.METHOD_GET_PREVIEW_SET);
            request.setCallback(new GetPreviewSetListener(getContext(),
                    activity.getStageId(), getTag(), taskId));
            request.setArgs(url);
            mClient.execute(request);
        }

        @Override
        protected Context getContext() {
            return GalleryPreviewsScene.this.getEHContext();
        }

        @Override
        protected void notifyDataSetChanged() {
            if (mAdapter != null) {
                mAdapter.notifyDataSetChanged();
            }
        }

        @Override
        protected void notifyItemRangeRemoved(int positionStart, int itemCount) {
            if (mAdapter != null) {
                mAdapter.notifyItemRangeRemoved(positionStart, itemCount);
            }
        }

        @Override
        protected void notifyItemRangeInserted(int positionStart, int itemCount) {
            if (mAdapter != null) {
                mAdapter.notifyItemRangeInserted(positionStart, itemCount);
            }
        }

        @Override
        protected boolean isDuplicate(GalleryPreview d1, GalleryPreview d2) {
            return false;
        }
    }

    /**
     * Only the first load of page 0 may use the detail scene's copy; later refreshes still fetch
     * the page so the user can pull for fresh data.
     */
    private boolean consumeDetailFirstPage(int taskId, int page) {
        if (!mDetailFirstPageAvailable) {
            return false;
        }
        mDetailFirstPageAvailable = false;
        if (page != 0 || mHelper == null || !(mGalleryInfo instanceof GalleryDetail detail)) {
            return false;
        }
        PreviewSet previewSet = detail.previewSet;
        if (previewSet == null || previewSet.size() == 0 || detail.previewPages <= 0) {
            return false;
        }
        mHelper.onGetPageData(taskId, detail.previewPages, 0, toPreviewList(previewSet));
        return true;
    }

    @NonNull
    private ArrayList<GalleryPreview> toPreviewList(@NonNull PreviewSet previewSet) {
        int size = previewSet.size();
        ArrayList<GalleryPreview> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            list.add(previewSet.getGalleryPreview(mGalleryInfo.gid, i));
        }
        return list;
    }

    private void onGetPreviewSetSuccess(Pair<PreviewSet, Integer> result, int taskId) {
        if (null != mHelper && mHelper.isCurrentTask(taskId) && null != mGalleryInfo) {
            mHelper.onGetPageData(taskId, result.second, 0, toPreviewList(result.first));
        }
    }

    private void onGetPreviewSetFailure(Exception e, int taskId) {
        if (mHelper != null && mHelper.isCurrentTask(taskId)) {
            mHelper.onGetException(taskId, e);
        }
    }

    private static class GetPreviewSetListener extends EhCallback<GalleryPreviewsScene, Pair<PreviewSet, Integer>> {

        private final int mTaskId;

        public GetPreviewSetListener(Context context, int stageId, String sceneTag, int taskId) {
            super(context, stageId, sceneTag);
            mTaskId = taskId;
        }

        @Override
        public void onSuccess(Pair<PreviewSet, Integer> result) {
            GalleryPreviewsScene scene = getScene();
            if (scene != null) {
                scene.onGetPreviewSetSuccess(result, mTaskId);
            }
        }

        @Override
        public void onFailure(Exception e) {
            GalleryPreviewsScene scene = getScene();
            if (scene != null) {
                scene.onGetPreviewSetFailure(e, mTaskId);
            }
        }

        @Override
        public void onCancel() {

        }

        @Override
        public boolean isInstance(SceneFragment scene) {
            return scene instanceof GalleryPreviewsScene;
        }
    }

    private class GoToDialogHelper implements View.OnClickListener,
            DialogInterface.OnDismissListener {

        private final int mPages;
        private final int mCurrentPage;

        @Nullable
        private Slider mSlider;
        @Nullable
        private Dialog mDialog;

        private GoToDialogHelper(int pages, int currentPage) {
            mPages = pages;
            mCurrentPage = currentPage;
        }

        public void setDialog(@NonNull AlertDialog dialog) {
            mDialog = dialog;

            ((TextView) ViewUtils.$$(dialog, R.id.start)).setText(String.format(Locale.US, "%d", 1));
            ((TextView) ViewUtils.$$(dialog, R.id.end)).setText(String.format(Locale.US, "%d", mPages));
            mSlider = (Slider) ViewUtils.$$(dialog, R.id.slider);
            mSlider.setRange(1, mPages);
            mSlider.setProgress(mCurrentPage + 1);

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(this);
            dialog.setOnDismissListener(this);
        }

        @Override
        public void onClick(View v) {
            if (null == mSlider) {
                return;
            }

            int page = mSlider.getProgress() - 1;
            if (page >= 0 && page < mPages && mHelper != null) {
                mHelper.goTo(page);
                if (mDialog != null) {
                    mDialog.dismiss();
                    mDialog = null;
                }
            } else {
                showTip(R.string.error_out_of_range, LENGTH_LONG);
            }
        }

        @Override
        public void onDismiss(DialogInterface dialog) {
            mDialog = null;
            mSlider = null;
        }
    }
}
