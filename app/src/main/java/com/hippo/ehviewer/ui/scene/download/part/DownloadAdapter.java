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

package com.hippo.ehviewer.ui.scene.download.part;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.cardview.widget.CardView;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import com.hippo.android.resource.AttrResources;
import com.hippo.easyrecyclerview.EasyRecyclerView;
import com.hippo.ehviewer.EhDB;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.download.GalleryUpdateRecordStore;
import com.hippo.ehviewer.client.EhCacheKeyFactory;
import com.hippo.ehviewer.client.EhUtils;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.download.DownloadManager;
import com.hippo.ehviewer.download.DownloadService;
import com.hippo.ehviewer.gallery.A7ZipArchive;
import com.hippo.ehviewer.gallery.LocalFolderCoverStore;
import com.hippo.ehviewer.gallery.LocalFolderGallerySource;
import com.hippo.ehviewer.gallery.LocalGalleryKind;
import com.hippo.ehviewer.gallery.GalleryProcessingProgress;
import com.hippo.ehviewer.gallery.Pipe;
import com.hippo.ehviewer.spider.SpiderInfo;
import com.hippo.ehviewer.ui.scene.TransitionNameFactory;
import com.hippo.ehviewer.ui.scene.download.DownloadLabelPresentation;
import com.hippo.ehviewer.ui.scene.download.DownloadsScene;
import com.hippo.ehviewer.ui.scene.gallery.detail.GalleryDetailScene;
import com.hippo.ehviewer.ui.scene.gallery.list.EnterGalleryDetailTransaction;
import com.hippo.ehviewer.widget.SimpleRatingView;
import com.hippo.lib.yorozuya.AssertUtils;
import com.hippo.lib.yorozuya.ObjectUtils;
import com.hippo.lib.yorozuya.ViewUtils;
import com.hippo.ripple.Ripple;
import com.hippo.scene.Announcer;
import com.hippo.unifile.UniFile;
import com.hippo.unifile.UniRandomAccessFile;
import com.hippo.util.NaturalComparator;
import com.hippo.ehviewer.Analytics;
import com.hippo.widget.LoadImageView;

// 拖拽排序相关导入
import com.h6ah4i.android.widget.advrecyclerview.draggable.DraggableItemAdapter;
import com.h6ah4i.android.widget.advrecyclerview.draggable.ItemDraggableRange;
import com.h6ah4i.android.widget.advrecyclerview.utils.AbstractDraggableItemViewHolder;

import java.io.File;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 下载列表适配器
 */
public class DownloadAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder>
        implements DraggableItemAdapter<RecyclerView.ViewHolder> {

    private static final String TAG = DownloadAdapter.class.getSimpleName();
    private static final int VIEW_TYPE_GALLERY = 0;
    private static final int VIEW_TYPE_LABEL_HEADER = 1;
    /** How long a located gallery's card stays lit. */
    private static final long FLASH_DURATION_MS = 1250L;
    public static boolean DRAG_ENABLE = false;

    private final LayoutInflater mInflater;
    private final int mListThumbWidth;
    private final int mListThumbHeight;
    private final DownloadsScene mScene;
    private final OriginalAlbumThumbnailLoader mAlbumThumbnails;
    private final DownloadAdapterCallback mCallback;
    private long mActionHeaderId = RecyclerView.NO_ID;
    private LabelHeaderHolder mActiveActionHolder;
    private final com.hippo.ehviewer.gallery.DownloadResultProgress mResultProgress;
    private boolean mObservingProcessingProgress;

    private View movedItem = null;

    private static final LruCache<String, Bitmap> ARCHIVE_THUMBNAIL_CACHE =
            new LruCache<String, Bitmap>(16 * 1024 * 1024) {
                @Override
                protected int sizeOf(@NonNull String key, @NonNull Bitmap value) {
                    return value.getAllocationByteCount();
                }
            };
    private static final ExecutorService ARCHIVE_THUMBNAIL_EXECUTOR =
            Executors.newFixedThreadPool(2);
    private static final Set<String> LOADING_ARCHIVE_THUMBNAILS =
            Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<String> FAILED_LOCAL_FOLDER_THUMBNAILS =
            Collections.newSetFromMap(new ConcurrentHashMap<>());

    public interface DownloadAdapterCallback {
        int getIndexPage();
        int getPageSize();
        int getPaginationSize();
        boolean isCanPagination();
        int positionInList(int position);
        int listIndexInPage(int position);
        List<DownloadInfo> getList();
        Map<Long, SpiderInfo> getSpiderInfoMap();
        DownloadManager getDownloadManager();
        EasyRecyclerView getRecyclerView();
        boolean isContinuousLabelBrowse();
        int getDisplayItemCount();
        boolean isLabelHeaderPosition(int position);
        String getLabelHeaderTitle(int position);
        int getLabelHeaderGalleryCount(int position);
        boolean isLabelHeaderCollapsed(int position);
        boolean isLabelHeaderSyncable(int position);
        void onLabelHeaderClick(int position);
        void onLabelHeaderRename(int position);
        void onLabelHeaderSearchOrSync(int position);
        void onLabelHeaderEnter(int position);
        long getDisplayItemId(int position);
        void onGroupedDownloadOrderChanged();
        boolean canReorderCurrentList();
        int getAdapterPositionForGallery(long gid);
    }

    public DownloadAdapter(DownloadsScene scene, DownloadAdapterCallback callback) {
        DRAG_ENABLE = Settings.getDragDownloadGallery();
        this.mScene = scene;
        mAlbumThumbnails = new OriginalAlbumThumbnailLoader(scene);
        this.mCallback = callback;
        
        LayoutInflater mInflater1;
        try {
            mInflater1 = scene.getLayoutInflater2();
        } catch (NullPointerException | IllegalStateException e) {
            // Fragment 可能还未附加到 FragmentManager，使用 Context 获取 LayoutInflater
            Context context = scene.getContext();
            if (context != null) {
                mInflater1 = LayoutInflater.from(context);
            } else {
                // 如果 Context 也为 null，尝试使用 Activity
                Activity activity = scene.getActivity();
                if (activity != null) {
                    mInflater1 = LayoutInflater.from(activity);
                } else {
                    throw new IllegalStateException("Cannot get LayoutInflater: Fragment is not attached and Context/Activity is null");
                }
            }
        }
        mInflater = mInflater1;
        mResultProgress = new com.hippo.ehviewer.gallery.DownloadResultProgress(
                mInflater.getContext(), this::onProcessingProgressChanged);
        AssertUtils.assertNotNull(mInflater);

        View calculator = mInflater.inflate(R.layout.item_gallery_list_thumb_height, null);
        ViewUtils.measureView(calculator, 1024, ViewGroup.LayoutParams.WRAP_CONTENT);
        mListThumbHeight = calculator.getMeasuredHeight();
        mListThumbWidth = mListThumbHeight * 2 / 3;
    }

    @Override
    public long getItemId(int position) {
        if (mCallback.isContinuousLabelBrowse()) {
            return mCallback.getDisplayItemId(position);
        }
        int posInList = mCallback.positionInList(position);
        List<DownloadInfo> list = mCallback.getList();
        if (list == null || posInList < 0 || posInList >= list.size()) {
            return 0;
        }
        return list.get(posInList).gid;
    }

    public void startObservingProcessingProgress() {
        if (mObservingProcessingProgress) return;
        mObservingProcessingProgress = true;
        mResultProgress.start();
        RecyclerView recycler = mCallback.getRecyclerView();
        if (recycler == null) return;
        for (int i = 0; i < recycler.getChildCount(); i++) {
            RecyclerView.ViewHolder raw = recycler.getChildViewHolder(recycler.getChildAt(i));
            if (raw instanceof DownloadHolder) {
                DownloadHolder holder = (DownloadHolder) raw;
                bindReadProgress(holder, holder.boundGid);
            }
        }
    }

    /** Lights the laid-out card of {@code gid} once with the selection highlight. */
    public void flashGallery(long gid) {
        RecyclerView recycler = mCallback.getRecyclerView();
        if (recycler == null) return;
        for (int i = 0; i < recycler.getChildCount(); i++) {
            RecyclerView.ViewHolder raw = recycler.getChildViewHolder(recycler.getChildAt(i));
            if (!(raw instanceof DownloadHolder holder) || holder.boundGid != gid) continue;
            if (holder.highlightOff != null) holder.itemView.removeCallbacks(holder.highlightOff);
            fadeActivated(holder, true);
            Runnable off = () -> {
                holder.highlightOff = null;
                // A selection started meanwhile owns the activated state.
                if (recycler instanceof EasyRecyclerView easy && easy.isInCustomChoice()) return;
                if (holder.boundGid == gid) {
                    fadeActivated(holder, false);
                } else {
                    // The row now shows another gallery: switch it off at once.
                    if (holder.highlightFade != null) holder.highlightFade.cancel();
                    holder.itemView.setActivated(false);
                }
            };
            holder.highlightOff = off;
            holder.itemView.postDelayed(off, FLASH_DURATION_MS);
            return;
        }
    }

    /** Switches the highlight with a short cross-fade of the card's background color. */
    private static void fadeActivated(@NonNull DownloadHolder holder, boolean activated) {
        if (holder.highlightFade != null) holder.highlightFade.cancel();
        if (!(holder.itemView instanceof CardView card) || holder.cardColors == null) {
            holder.itemView.setActivated(activated);
            return;
        }
        ColorStateList colors = holder.cardColors;
        int fallback = colors.getDefaultColor();
        int from = colors.getColorForState(card.getDrawableState(), fallback);
        card.setActivated(activated);
        int to = colors.getColorForState(card.getDrawableState(), fallback);
        if (from == to) return;
        ValueAnimator fade = ValueAnimator.ofArgb(from, to);
        fade.setDuration(card.getResources().getInteger(android.R.integer.config_shortAnimTime));
        fade.addUpdateListener(a -> card.setCardBackgroundColor((int) a.getAnimatedValue()));
        fade.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                // Back to the state list, which already shows the new state.
                card.setCardBackgroundColor(colors);
                if (holder.highlightFade == animation) holder.highlightFade = null;
            }
        });
        holder.highlightFade = fade;
        fade.start();
    }

    public void stopObservingProcessingProgress() {
        mObservingProcessingProgress = false;
        mResultProgress.stop();
    }

    private void bindReadProgress(DownloadHolder holder, long gid) {
        SpiderInfo spiderInfo = mCallback.getSpiderInfoMap().get(gid);
        com.hippo.ehviewer.download.DownloadReadingProgress progress =
                com.hippo.ehviewer.download.DownloadReadingProgress.resolve(gid, spiderInfo);
        GalleryProcessingProgress.Counts counts = holder.boundInfo == null
                ? new GalleryProcessingProgress.Counts(0, 0, 0) : mResultProgress.get(holder.boundInfo);
        int pages = progress == null ? holder.boundPageCount : progress.total();
        holder.readProgress.setText(progress == null ? null : progress.current() + "/" + progress.total());
        holder.processingSeparator.setText(holder.readProgress.length() == 0 ? "" : counts.separator(pages));
        holder.processingProgress.setText(counts.primary(pages));
        holder.srProgress.setText(counts.secondary(pages));
        bindProcessingVisibility(holder, holder.readProgress.getVisibility() == View.VISIBLE);
    }

    private void bindProcessingVisibility(DownloadHolder holder, boolean visible) {
        boolean primary = visible && holder.processingProgress.length() > 0;
        holder.processingSeparator.setVisibility(primary ? View.VISIBLE : View.GONE);
        holder.processingProgress.setVisibility(primary ? View.VISIBLE : View.GONE);
        holder.srProgress.setVisibility(visible && holder.srProgress.length() > 0 ? View.VISIBLE : View.GONE);
    }

    private void onProcessingProgressChanged(long gid) {
        if (!mObservingProcessingProgress) return;
        RecyclerView recycler = mCallback.getRecyclerView();
        if (recycler == null) return;
        for (int i = 0; i < recycler.getChildCount(); i++) {
            RecyclerView.ViewHolder raw = recycler.getChildViewHolder(recycler.getChildAt(i));
            if (raw instanceof DownloadHolder && ((DownloadHolder) raw).boundGid == gid) {
                bindReadProgress((DownloadHolder) raw, gid);
            }
        }
    }

    @Override
    public int getItemViewType(int position) {
        return mCallback.isContinuousLabelBrowse()
                && mCallback.isLabelHeaderPosition(position)
                ? VIEW_TYPE_LABEL_HEADER : VIEW_TYPE_GALLERY;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == VIEW_TYPE_LABEL_HEADER) {
            return new LabelHeaderHolder(mInflater.inflate(
                    R.layout.item_download_label_header, parent, false));
        }
        DownloadHolder holder = new DownloadHolder(mInflater.inflate(R.layout.item_download, parent, false));

        ViewGroup.LayoutParams lp = holder.thumb.getLayoutParams();
        lp.width = mListThumbWidth;
        lp.height = mListThumbHeight;
        holder.thumb.setLayoutParams(lp);

        return holder;
    }

    @Override
    public void onBindViewHolder(RecyclerView.ViewHolder rawHolder, int position) {
        if (rawHolder instanceof LabelHeaderHolder) {
            LabelHeaderHolder holder = (LabelHeaderHolder) rawHolder;
            boolean collapsed = mCallback.isLabelHeaderCollapsed(position);
            DownloadLabelPresentation.bind(holder.label, mCallback.getLabelHeaderTitle(position),
                    mScene.getHeaderLabel(position), collapsed);
            holder.count.setText(mScene.getLabelHeaderCountText(position));
            holder.searchOrSync.setVisibility(mScene.isFolderHeader(position) ? View.GONE : View.VISIBLE);
            holder.itemView.findViewById(R.id.action_enter).setVisibility(
                    mScene.isFolderHeader(position) ? View.GONE : View.VISIBLE);
            holder.headerContent.setContentDescription(holder.label.getText() + ", "
                    + holder.count.getText() + ", " + mScene.getString(collapsed
                    ? R.string.download_label_action_expand
                    : R.string.download_label_action_collapse));
            boolean syncable = mCallback.isLabelHeaderSyncable(position);
            holder.searchOrSync.setImageResource(syncable
                    ? R.drawable.v_refresh_dark_x24 : R.drawable.v_magnify_dark_x24);
            holder.searchOrSync.setContentDescription(mScene.getString(syncable
                    ? R.string.sync_local_folder : R.string.search));
            long headerId = getItemId(position);
            if (mActiveActionHolder == holder && holder.boundHeaderId != headerId) {
                mActiveActionHolder = null;
                mActionHeaderId = RecyclerView.NO_ID;
            }
            holder.boundHeaderId = headerId;
            holder.actionAnimationGeneration++;
            holder.actions.animate().cancel();
            holder.actions.setAlpha(1f);
            holder.actions.setTranslationX(0f);
            holder.actions.setVisibility(mActionHeaderId == headerId
                    ? View.VISIBLE : View.GONE);
            if (mActionHeaderId == headerId) {
                mActiveActionHolder = holder;
            }
            return;
        }
        DownloadHolder holder = (DownloadHolder) rawHolder;
        long previousGid = holder.boundGid;
        holder.boundGid = Long.MIN_VALUE;
        holder.boundInfo = null;
        holder.boundArchiveUri = null;
        holder.thumb.unload();
        holder.thumb.setTag(R.id.thumb, null);
        List<DownloadInfo> list = mCallback.getList();
        if (list == null) {
            return;
        }

        try {
            int pos = mCallback.positionInList(position);
            if (pos < 0 || pos >= list.size()) {
                return;
            }
            DownloadInfo info = list.get(pos);
            if (holder.highlightOff != null && info.gid != previousGid) {
                // A lit row reused for another gallery must not carry the flash along.
                holder.itemView.removeCallbacks(holder.highlightOff);
                holder.highlightOff.run();
            }
            holder.boundGid = info.gid;
            holder.boundInfo = info;
            holder.boundPageCount = Math.max(info.pages, info.total);
            boolean isImportedFolder =
                    LocalFolderGallerySource.isLocalFolderGallery(info.archiveUri);
            boolean isImportedArchive = info.archiveUri != null
                    && info.archiveUri.startsWith("content://");
            boolean isLocalAlbum = DownloadAlbumImporter.Companion.isLocalAlbum(info);
            boolean isImportedLocal = isImportedFolder || isImportedArchive || isLocalAlbum;
            if (!isImportedLocal && info.state == DownloadInfo.STATE_FINISH) {
                Context context = mInflater.getContext();
                GalleryUpdateRecordStore.get(context).prefetchActionSnapshot(
                        info.gid, EhApplication.getExecutorService(context));
            }

            String title = EhUtils.getSuitableTitle(info);
            com.hippo.ehviewer.download.GalleryDownloadRangeStore.Entry range =
                    com.hippo.ehviewer.download.GalleryDownloadRangeStore.peek(info.gid);
            if (range != null) title = "[" + mScene.getString(R.string.range_download_badge) + "] " + title;
            if (isImportedLocal) {
                title = ((isImportedFolder || isLocalAlbum) ? "📁 " : "📦 ") + title;
            }
            if (isImportedFolder) {
                holder.boundArchiveUri = info.archiveUri;
                loadLocalFolderThumbnail(holder, info);
            } else if (isImportedArchive) {
                // For imported archives, extract first image as thumbnail
                holder.boundArchiveUri = info.archiveUri;
                loadArchiveThumbnail(holder, Uri.parse(info.archiveUri));
            } else if (isLocalAlbum) {
                mAlbumThumbnails.loadLocalAlbumThumbnail(holder.thumb, info);
            } else {
                holder.boundArchiveUri = null;
                // Normal thumbnail loading for regular downloads
                holder.thumb.load(EhCacheKeyFactory.getThumbKey(info.gid), info.thumb,
                        new ThumbDataContainer(info), true, false);
            }



            holder.title.setText(title);
            holder.uploader.setText(info.uploader);

            if (isImportedLocal) {
                // For imported archives, show 5 stars or hide rating
                holder.rating.setRating(5.0f);
            } else {
                // For normal downloads, show actual rating
                holder.rating.setRating(info.rating);
            }

            bindReadProgress(holder, info.gid);

            TextView category = holder.category;
            String newCategoryText = EhUtils.getCategory(info.category);
            int categoryColor;
            if (isImportedLocal) {
                newCategoryText = mScene.getString(isImportedFolder
                        ? R.string.imported_folder_category
                        : R.string.imported_archive_category);
                categoryColor = 0xFF4CAF50; // Green color for imported archives
            } else {
                newCategoryText = EhUtils.getCategory(info.category);
                categoryColor = EhUtils.getCategoryColor(info.category);
            }

            if (!newCategoryText.equals(category.getText())) {
                category.setText(newCategoryText);
                category.setBackgroundColor(categoryColor);
            }
            bindForState(holder, info);

            // Update transition name
            ViewCompat.setTransitionName(holder.thumb, TransitionNameFactory.getThumbTransitionName(info.gid));
        } catch (Exception e) {
            Analytics.recordException(e);
        }
    }

    @Override
    public int getItemCount() {
        if (mCallback.isContinuousLabelBrowse()) {
            return mCallback.getDisplayItemCount();
        }
        List<DownloadInfo> list = mCallback.getList();
        if (list == null) {
            return 0;
        }
        int listSize = list.size();
        if (listSize < mCallback.getPaginationSize() || !mCallback.isCanPagination()) {
            return listSize;
        }
        int count = listSize - mCallback.getPageSize() * (mCallback.getIndexPage() - 1);
        return Math.min(count, mCallback.getPageSize());
    }

    private void bindForState(DownloadHolder holder, DownloadInfo info) {
        Resources resources = mScene.getResources2();
        if (null == resources) {
            return;
        }

        // Check if this is an imported archive - skip state judging
        boolean isImportedLocal = LocalFolderGallerySource.isLocalFolderGallery(info.archiveUri)
                || (info.archiveUri != null && info.archiveUri.startsWith("content://"));
        if (isImportedLocal) {
            bindState(holder, info, resources.getString(R.string.download_state_finish));
            return;
        }

        switch (info.state) {
            case DownloadInfo.STATE_NONE:
                bindState(holder, info, resources.getString(R.string.download_state_none));
                break;
            case DownloadInfo.STATE_WAIT:
                bindState(holder, info, resources.getString(R.string.download_state_wait));
                break;
            case DownloadInfo.STATE_DOWNLOAD:
                bindProgress(holder, info);
                break;
            case DownloadInfo.STATE_FAILED:
                String text;
                if (info.legacy <= 0) {
                    text = resources.getString(R.string.download_state_failed);
                } else {
                    text = resources.getString(R.string.download_state_failed_2, info.legacy);
                }
                bindState(holder, info, text);
                break;
            case DownloadInfo.STATE_FINISH:
                bindState(holder, info, resources.getString(R.string.download_state_finish));
                break;
        }
    }

    private void bindState(DownloadHolder holder, DownloadInfo info, String state) {
        holder.uploader.setVisibility(View.VISIBLE);
        holder.rating.setVisibility(View.VISIBLE);
        holder.category.setVisibility(View.VISIBLE);
        holder.readProgress.setVisibility(View.VISIBLE);
        bindProcessingVisibility(holder, true);
        holder.state.setVisibility(View.VISIBLE);
        holder.progressBar.setVisibility(View.GONE);
        holder.percent.setVisibility(View.GONE);
        holder.speed.setVisibility(View.GONE);
        if (info.state == DownloadInfo.STATE_WAIT || info.state == DownloadInfo.STATE_DOWNLOAD) {
            holder.start.setVisibility(View.GONE);
            holder.stop.setVisibility(View.VISIBLE);
        } else {
            holder.start.setVisibility(View.VISIBLE);
            holder.stop.setVisibility(View.GONE);
        }

        holder.state.setText(state);
    }

    @SuppressLint("SetTextI18n")
    private void bindProgress(DownloadHolder holder, DownloadInfo info) {
        holder.uploader.setVisibility(View.GONE);
        holder.rating.setVisibility(View.GONE);
        holder.category.setVisibility(View.GONE);
        holder.readProgress.setVisibility(View.GONE);
        bindProcessingVisibility(holder, false);
        holder.state.setVisibility(View.GONE);
        holder.progressBar.setVisibility(View.VISIBLE);
        holder.percent.setVisibility(View.VISIBLE);
        holder.speed.setVisibility(View.VISIBLE);
        if (info.state == DownloadInfo.STATE_WAIT || info.state == DownloadInfo.STATE_DOWNLOAD) {
            holder.start.setVisibility(View.GONE);
            holder.stop.setVisibility(View.VISIBLE);
        } else {
            holder.start.setVisibility(View.VISIBLE);
            holder.stop.setVisibility(View.GONE);
        }

        if (info.total <= 0 || info.finished < 0) {
            holder.percent.setText(null);
            holder.progressBar.setIndeterminate(true);
        } else {
            holder.percent.setText(info.finished + "/" + info.total);
            holder.progressBar.setIndeterminate(false);
            holder.progressBar.setMax(info.total);
            holder.progressBar.setProgress(info.finished);
        }
        long speed = info.speed;
        if (speed < 0) {
            speed = 0;
        }
        holder.speed.setText(com.hippo.lib.yorozuya.FileUtils.humanReadableByteCount(speed, false) + "/S");
    }


    // 拖拽排序相关方法实现
    @Override
    public boolean onCheckCanStartDrag(@NonNull RecyclerView.ViewHolder rawHolder,
            int position, int x, int y) {
        if (!DRAG_ENABLE || !mCallback.canReorderCurrentList()
                || !(rawHolder instanceof DownloadHolder)){
            return false;
        }
        DownloadHolder holder = (DownloadHolder) rawHolder;
        // 检查是否点击在thumb上
        return ViewUtils.isViewUnder(holder.thumb, x, y, 0);
    }

    @Override
    public ItemDraggableRange onGetItemDraggableRange(
            RecyclerView.ViewHolder holder, int position) {
        if (mCallback.isContinuousLabelBrowse()) {
            int start = position;
            int end = position;
            while (start > 0 && !mCallback.isLabelHeaderPosition(start - 1)) {
                start--;
            }
            int itemCount = mCallback.getDisplayItemCount();
            while (end + 1 < itemCount
                    && !mCallback.isLabelHeaderPosition(end + 1)) {
                end++;
            }
            return new ItemDraggableRange(start, end);
        }
        return null;
    }

    @Override
    public void onMoveItem(int fromPosition, int toPosition) {
        if (fromPosition == toPosition) {
            return;
        }
        if (mCallback.isContinuousLabelBrowse()) {
            moveGroupedDownload(fromPosition, toPosition);
            return;
        }
        final List<DownloadInfo> list = mCallback.getList();
        if (list == null) {
            return;
        }

        // 计算在完整列表中的位置
        int fromPosInList = mCallback.positionInList(fromPosition);
        int toPosInList = mCallback.positionInList(toPosition);
        
        if (fromPosInList >= 0 && fromPosInList < list.size() &&
                toPosInList >= 0 && toPosInList < list.size()) {
            // 先更新数据库中的顺序（通过 time 字段）
            EhDB.moveDownloadInfo(list, fromPosInList, toPosInList);

            // 再尝试更新当前列表的内存顺序
            // 某些场景下（如搜索结果列表）mList 可能是 Arrays.asList(...)
            // 这类列表不支持结构修改，直接 remove/add 会抛出 UnsupportedOperationException
            try {
                final DownloadInfo item = list.remove(fromPosInList);
                list.add(toPosInList, item);
            } catch (UnsupportedOperationException e) {
                Log.w(TAG, "onMoveItem: list is unmodifiable, only DB order updated", e);
            }

            // 通知适配器刷新界面
            notifyDataSetChanged();
        }
    }

    private void moveGroupedDownload(int fromPosition, int toPosition) {
        List<DownloadInfo> list = mCallback.getList();
        if (list == null) {
            return;
        }
        int fromPosInList = mCallback.positionInList(fromPosition);
        int toPosInList = mCallback.positionInList(toPosition);
        if (fromPosInList < 0 || fromPosInList >= list.size()
                || toPosInList < 0 || toPosInList >= list.size()) {
            return;
        }
        DownloadInfo fromInfo = list.get(fromPosInList);
        DownloadInfo toInfo = list.get(toPosInList);
        if (!ObjectUtils.equal(fromInfo.label, toInfo.label)) {
            return;
        }
        DownloadManager manager = mCallback.getDownloadManager();
        if (manager == null) {
            return;
        }
        List<DownloadInfo> labelList = fromInfo.label == null
                ? manager.getDefaultDownloadInfoList()
                : manager.getLabelDownloadInfoList(fromInfo.label);
        if (labelList == null) {
            return;
        }
        int fromLabelPosition = labelList.indexOf(fromInfo);
        int toLabelPosition = labelList.indexOf(toInfo);
        if (fromLabelPosition < 0 || toLabelPosition < 0) {
            return;
        }
        EhDB.moveDownloadInfo(labelList, fromLabelPosition, toLabelPosition);
        labelList.remove(fromLabelPosition);
        labelList.add(toLabelPosition, fromInfo);
        mCallback.onGroupedDownloadOrderChanged();
    }

    @Override
    public boolean onCheckCanDrop(int draggingPosition, int dropPosition) {
        if (!DRAG_ENABLE || !mCallback.canReorderCurrentList()) {
            return false;
        }
        if (!mCallback.isContinuousLabelBrowse()) {
            return true;
        }
        int from = mCallback.positionInList(draggingPosition);
        int to = mCallback.positionInList(dropPosition);
        List<DownloadInfo> list = mCallback.getList();
        return list != null && from >= 0 && from < list.size()
                && to >= 0 && to < list.size()
                && ObjectUtils.equal(list.get(from).label, list.get(to).label);
    }

    @Override
    public void onItemDragStarted(int position) {
        // 拖拽开始时的处理
        try {
            // 设置RecyclerView为软件渲染模式以避免硬件位图问题
            if (mCallback.getRecyclerView() != null) {
                movedItem = mCallback.getRecyclerView().getChildAt(position);
                movedItem.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
                Log.d("DownloadAdapter", "onItemDragStarted: " + position);
            }
        } catch (Exception e) {
            // 忽略硬件位图相关错误
            Log.e("DownloadAdapter", "Error in onItemDragStarted: " + e.getMessage());
        }
    }

    @Override
    public void onItemDragFinished(int fromPosition, int toPosition, boolean result) {
        // 拖拽结束时的处理
        try {
            // 恢复RecyclerView为硬件加速模式
            RecyclerView recyclerView = mCallback.getRecyclerView();
            if (recyclerView != null) {
//                if (recyclerView.getChildCount() >= toPosition + 1) {
//                    recyclerView.getChildAt(toPosition + 1).setLayerType(View.LAYER_TYPE_HARDWARE, null);
//                    Log.d("DownloadAdapter", "toPosition+1: " + (toPosition + 1));
//                }

//                if (toPosition >= 1) {
//                    recyclerView.getChildAt(toPosition - 1).setLayerType(View.LAYER_TYPE_HARDWARE, null);
//                    Log.d("DownloadAdapter", "toPosition-1: " + (toPosition - 1));
//                }
//                recyclerView.getChildAt(fromPosition).setLayerType(View.LAYER_TYPE_HARDWARE, null);
                if (movedItem != null) {
                    movedItem.setLayerType(View.LAYER_TYPE_HARDWARE, null);
                    Log.d("DownloadAdapter", "movedItem: " + movedItem);
                } else {
                    recyclerView.getChildAt(toPosition).setLayerType(View.LAYER_TYPE_HARDWARE, null);
                    Log.d("DownloadAdapter", "onItemDragFinished: " + toPosition);
                }


            }
        } catch (Exception e) {
            // 忽略硬件位图相关错误
            Log.e("DownloadAdapter", "Error in onItemDragFinished: " + e.getMessage());
        }
    }

    @Override
    public void onViewAttachedToWindow(@NonNull RecyclerView.ViewHolder holder) {
        super.onViewAttachedToWindow(holder);
        ViewGroup.LayoutParams layoutParams = holder.itemView.getLayoutParams();
        if (layoutParams instanceof StaggeredGridLayoutManager.LayoutParams) {
            ((StaggeredGridLayoutManager.LayoutParams) layoutParams).setFullSpan(
                    holder instanceof LabelHeaderHolder);
        }
    }

    @Override
    public void onViewRecycled(@NonNull RecyclerView.ViewHolder rawHolder) {
        if (rawHolder instanceof LabelHeaderHolder) {
            LabelHeaderHolder holder = (LabelHeaderHolder) rawHolder;
            if (mActiveActionHolder == holder) {
                mActiveActionHolder = null;
                mActionHeaderId = RecyclerView.NO_ID;
            }
            holder.actionAnimationGeneration++;
            holder.actions.animate().cancel();
        } else if (rawHolder instanceof DownloadHolder) {
            DownloadHolder holder = (DownloadHolder) rawHolder;
            holder.boundGid = Long.MIN_VALUE;
            holder.boundInfo = null;
            holder.boundArchiveUri = null;
            holder.thumb.unload();
            holder.thumb.setTag(R.id.thumb, null);
        }
        super.onViewRecycled(rawHolder);
    }

    private void loadLocalFolderThumbnail(DownloadHolder holder, DownloadInfo info) {
        LoadImageView thumb = holder.thumb;
        Context sceneContext = mScene.getEHContext();
        if (sceneContext == null) {
            thumb.load(R.drawable.v_folders_import_dark_x24);
            return;
        }
        Context context = sceneContext.getApplicationContext();
        String requestKey = "local-folder:" + info.gid + ':' + info.archiveUri;
        File cover = LocalFolderCoverStore.find(context, info.gid);
        String cacheKey = cover == null ? null : localFolderCoverCacheKey(info.gid, cover);
        Bitmap cachedThumbnail = cacheKey == null
                ? null : ARCHIVE_THUMBNAIL_CACHE.get(cacheKey);
        if (cachedThumbnail != null && !cachedThumbnail.isRecycled()) {
            thumb.load(new BitmapDrawable(context.getResources(), cachedThumbnail));
            return;
        }
        thumb.load(R.drawable.v_folders_import_dark_x24);
        if (info.thumb == null
                || FAILED_LOCAL_FOLDER_THUMBNAILS.contains(requestKey)
                || !LOADING_ARCHIVE_THUMBNAILS.add(requestKey)) {
            return;
        }
        long requestedGid = holder.boundGid;
        String requestedArchiveUri = holder.boundArchiveUri;
        ARCHIVE_THUMBNAIL_EXECUTOR.execute(() -> {
            File ensuredCover = null;
            Bitmap loadedThumbnail = null;
            try {
                ensuredCover = LocalFolderCoverStore.ensure(
                        context, requestedGid, info.thumb);
                loadedThumbnail = ensuredCover == null
                        ? null : BitmapFactory.decodeFile(ensuredCover.getAbsolutePath());
            } catch (RuntimeException | OutOfMemoryError e) {
                Log.w(TAG, "Failed to load local folder cover for " + requestedGid, e);
            } finally {
                LOADING_ARCHIVE_THUMBNAILS.remove(requestKey);
            }
            Bitmap thumbnail = loadedThumbnail;
            if (thumbnail != null && !thumbnail.isRecycled()) {
                String resultCacheKey = localFolderCoverCacheKey(requestedGid, ensuredCover);
                ARCHIVE_THUMBNAIL_CACHE.put(resultCacheKey, thumbnail);
            } else {
                FAILED_LOCAL_FOLDER_THUMBNAILS.add(requestKey);
            }
            mScene.runOnUiThread(() -> {
                if (thumbnail != null && !thumbnail.isRecycled()
                        && holder.boundGid == requestedGid
                        && ObjectUtils.equal(requestedArchiveUri, holder.boundArchiveUri)) {
                    thumb.load(new BitmapDrawable(context.getResources(), thumbnail));
                }
                if (thumbnail != null && !thumbnail.isRecycled()) {
                    int position = mCallback.getAdapterPositionForGallery(requestedGid);
                    if (position >= 0) {
                        notifyItemChanged(position);
                    }
                }
            });
        });
    }

    @NonNull
    private static String localFolderCoverCacheKey(long galleryId, @NonNull File cover) {
        return "local-cover:" + galleryId + ':' + cover.length() + ':' + cover.lastModified();
    }

    /** The archive cover the list already extracted, for pages opened from that row. */
    @Nullable
    public static Bitmap peekArchiveThumbnail(@NonNull String archiveUri) {
        Bitmap bitmap = ARCHIVE_THUMBNAIL_CACHE.get(archiveUri);
        return bitmap != null && !bitmap.isRecycled() ? bitmap : null;
    }

    private void loadArchiveThumbnail(DownloadHolder holder, Uri archiveUri) {
        String uriString = archiveUri.toString();
        LoadImageView thumb = holder.thumb;

        // Check cache first
        Bitmap cachedThumbnail = ARCHIVE_THUMBNAIL_CACHE.get(uriString);
        if (cachedThumbnail != null && !cachedThumbnail.isRecycled()) {
            thumb.load(new BitmapDrawable(thumb.getResources(), cachedThumbnail));
            return;
        }

        // Set default icon immediately as fallback
        thumb.load(R.drawable.v_archive_hh_primary_x48);
        if (!LOADING_ARCHIVE_THUMBNAILS.add(uriString)) {
            return;
        }
        long requestedGid = holder.boundGid;

        // Keep extraction work bounded when a long combined list is scrolled quickly.
        ARCHIVE_THUMBNAIL_EXECUTOR.execute(() -> {
            Bitmap thumbnail = null;
            try {
                thumbnail = extractFirstImageFromArchive(archiveUri);
                if (thumbnail != null && !thumbnail.isRecycled()) {
                    ARCHIVE_THUMBNAIL_CACHE.put(uriString, thumbnail);
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to load archive thumbnail for " + uriString, e);
            } finally {
                LOADING_ARCHIVE_THUMBNAILS.remove(uriString);
            }
            Bitmap result = thumbnail;
            mScene.runOnUiThread(() -> {
                if (result != null && !result.isRecycled()
                        && holder.boundGid == requestedGid
                        && uriString.equals(holder.boundArchiveUri)) {
                    thumb.load(new BitmapDrawable(thumb.getResources(), result));
                }
                if (result != null && !result.isRecycled()) {
                    int position = mCallback.getAdapterPositionForGallery(requestedGid);
                    if (position >= 0) {
                        notifyItemChanged(position);
                    }
                }
            });
        });
    }

    private Bitmap extractFirstImageFromArchive(Uri archiveUri) {
        Context context = mScene.getEHContext();
        if (context == null) return null;

        UniRandomAccessFile uraf = null;
        A7ZipArchive archive = null;

        try {
            // Verify URI accessibility first and try to restore permission if needed
            try (InputStream testStream = context.getContentResolver().openInputStream(archiveUri)) {
                if (testStream == null) {
                    Log.w(TAG, "Cannot access archive URI: " + archiveUri);
                    return null;
                }
            } catch (SecurityException e) {
                Log.w(TAG, "URI permission lost, attempting to restore: " + archiveUri, e);
                // Try to restore the permission
                try {
                    context.getContentResolver().takePersistableUriPermission(archiveUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    Log.d(TAG, "Successfully restored URI permission for: " + archiveUri);
                    // Try again after restoring permission
                    try (InputStream retryStream = context.getContentResolver().openInputStream(archiveUri)) {
                        if (retryStream == null) {
                            Log.w(TAG, "Still cannot access URI after permission restore: " + archiveUri);
                            return null;
                        }
                    }
                } catch (Exception restoreEx) {
                    Log.e(TAG, "Failed to restore URI permission for: " + archiveUri, restoreEx);
                    return null;
                }
            } catch (Exception e) {
                Log.w(TAG, "URI not accessible: " + archiveUri, e);
                return null;
            }

            // Open the archive file
            UniFile file = UniFile.fromUri(context, archiveUri);
            if (file == null || !file.exists()) {
                Log.w(TAG, "Archive file not found: " + archiveUri);
                return null;
            }

            uraf = file.createRandomAccessFile("r");
            if (uraf == null) {
                Log.w(TAG, "Cannot create random access file for: " + archiveUri);
                return null;
            }

            archive = A7ZipArchive.create(uraf);
            if (archive == null) {
                Log.w(TAG, "Cannot create archive reader for: " + archiveUri);
                return null;
            }

            List<A7ZipArchive.A7ZipArchiveEntry> entries = archive.getArchiveEntries();
            if (entries.isEmpty()) {
                Log.w(TAG, "Archive is empty: " + archiveUri);
                return null;
            }

            // Sort entries by name (natural order)
            Collections.sort(entries, (o1, o2) -> {
                NaturalComparator comparator = new NaturalComparator();
                return comparator.compare(o1.getPath(), o2.getPath());
            });

            // Find the first image file
            for (A7ZipArchive.A7ZipArchiveEntry entry : entries) {
                String fileName = entry.getPath().toLowerCase();
                if (fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") ||
                        fileName.endsWith(".png") || fileName.endsWith(".bmp") ||
                        fileName.endsWith(".gif") || fileName.endsWith(".webp")) {

                    try {
                        // Create a pipe to extract the image
                        Pipe pipe = new Pipe(8 * 1024); // Increased buffer size

                        // Extract in another thread with timeout
                        Pipe finalPipe = pipe;
                        Thread extractThread = new Thread(() -> {
                            try {
                                entry.extract(finalPipe.outputStream);
                            } catch (Exception e) {
                                Log.w(TAG, "Failed to extract image: " + fileName, e);
                            }
                        });
                        extractThread.start();

                        // Decode the image with size limits
                        BitmapFactory.Options options = new BitmapFactory.Options();
                        options.inJustDecodeBounds = true;
                        BitmapFactory.decodeStream(pipe.inputStream, null, options);

                        // Calculate sample size for thumbnail (smaller target size for better performance)
                        int thumbnailSize = 150;
                        int sampleSize = 1;
                        if (options.outHeight > thumbnailSize || options.outWidth > thumbnailSize) {
                            final int halfHeight = options.outHeight / 2;
                            final int halfWidth = options.outWidth / 2;
                            while ((halfHeight / sampleSize) >= thumbnailSize && (halfWidth / sampleSize) >= thumbnailSize) {
                                sampleSize *= 2;
                            }
                        }

                        // Recreate pipe for actual decoding
                        pipe = new Pipe(8 * 1024);
                        Pipe finalPipe1 = pipe;
                        extractThread = new Thread(() -> {
                            try {
                                entry.extract(finalPipe1.outputStream);
                            } catch (Exception e) {
                                Log.w(TAG, "Failed to extract image on second attempt: " + fileName, e);
                            }
                        });
                        extractThread.start();

                        // Decode with sample size
                        options.inJustDecodeBounds = false;
                        options.inSampleSize = sampleSize;
                        options.inPreferredConfig = Bitmap.Config.RGB_565; // Use less memory
                        Bitmap bitmap = BitmapFactory.decodeStream(pipe.inputStream, null, options);

                        extractThread.join(3000); // Wait max 3 seconds (reduced from 5)

                        if (bitmap != null && !bitmap.isRecycled()) {
                            Log.d(TAG, "Successfully extracted thumbnail from " + fileName);
                            return bitmap;
                        }

                    } catch (Exception e) {
                        Log.w(TAG, "Failed to extract thumbnail from " + fileName, e);
                        // Continue to next image file
                    }
                }
            }

            Log.w(TAG, "No extractable images found in archive: " + archiveUri);

        } catch (Exception e) {
            Log.e(TAG, "Failed to process archive for thumbnail: " + archiveUri, e);
        } finally {
            // Ensure resources are properly closed
            if (archive != null) {
                try {
                    archive.close();
                } catch (Exception e) {
                    Log.w(TAG, "Failed to close archive", e);
                }
            }
            if (uraf != null) {
                try {
                    uraf.close();
                } catch (Exception e) {
                    Log.w(TAG, "Failed to close file", e);
                }
            }
        }

        return null;
    }

    public void dismissLabelActions() {
        if (mActionHeaderId == RecyclerView.NO_ID) {
            return;
        }
        long previousId = mActionHeaderId;
        mActionHeaderId = RecyclerView.NO_ID;
        LabelHeaderHolder holder = mActiveActionHolder;
        mActiveActionHolder = null;
        if (holder != null && holder.boundHeaderId == previousId) {
            holder.hideActions();
        }
    }

    public boolean hasOpenLabelActions() {
        return mActionHeaderId != RecyclerView.NO_ID;
    }

    private class LabelHeaderHolder extends AbstractDraggableItemViewHolder {

        long boundHeaderId = RecyclerView.NO_ID;
        int actionAnimationGeneration;
        final TextView label;
        final TextView count;
        final View headerContent;
        final View actions;
        final ImageButton searchOrSync;

        LabelHeaderHolder(@NonNull View itemView) {
            super(itemView);
            label = itemView.findViewById(R.id.label);
            count = itemView.findViewById(R.id.count);
            headerContent = itemView.findViewById(R.id.header_content);
            actions = itemView.findViewById(R.id.label_actions);
            searchOrSync = itemView.findViewById(R.id.action_search_or_sync);
            headerContent.setOnClickListener(view -> {
                int position = getBindingAdapterPosition();
                if (position != RecyclerView.NO_POSITION) {
                    dismissLabelActions();
                    mCallback.onLabelHeaderClick(position);
                }
            });
            headerContent.setOnLongClickListener(view -> {
                int position = getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION) {
                    return false;
                }
                if (mActionHeaderId != RecyclerView.NO_ID
                        && mActiveActionHolder != this) {
                    dismissLabelActions();
                }
                mActionHeaderId = DownloadAdapter.this.getItemId(position);
                mActiveActionHolder = this;
                showActions();
                return true;
            });
            itemView.findViewById(R.id.action_rename).setOnClickListener(view -> {
                int position = getBindingAdapterPosition();
                if (isCurrentActionTarget(position)) {
                    dismissLabelActions();
                    mCallback.onLabelHeaderRename(position);
                }
            });
            searchOrSync.setOnClickListener(view -> {
                int position = getBindingAdapterPosition();
                if (isCurrentActionTarget(position)) {
                    dismissLabelActions();
                    mCallback.onLabelHeaderSearchOrSync(position);
                }
            });
            itemView.findViewById(R.id.action_enter).setOnClickListener(view -> {
                int position = getBindingAdapterPosition();
                if (isCurrentActionTarget(position)) {
                    dismissLabelActions();
                    mCallback.onLabelHeaderEnter(position);
                }
            });
        }

        private boolean isCurrentActionTarget(int position) {
            return position != RecyclerView.NO_POSITION
                    && mActionHeaderId == DownloadAdapter.this.getItemId(position);
        }

        private float actionSlideDistance() {
            return 24f * itemView.getResources().getDisplayMetrics().density;
        }

        private void showActions() {
            actionAnimationGeneration++;
            actions.animate().cancel();
            actions.setVisibility(View.VISIBLE);
            actions.setAlpha(0f);
            actions.setTranslationX(actionSlideDistance());
            actions.animate().alpha(1f).translationX(0f)
                    .setDuration(180).withEndAction(null).start();
        }

        private void hideActions() {
            final int generation = ++actionAnimationGeneration;
            actions.animate().cancel();
            if (actions.getVisibility() != View.VISIBLE) {
                return;
            }
            actions.animate().alpha(0f).translationX(actionSlideDistance())
                    .setDuration(180).withEndAction(() -> {
                        if (generation == actionAnimationGeneration) {
                            actions.setVisibility(View.GONE);
                            actions.setAlpha(1f);
                            actions.setTranslationX(0f);
                        }
                    }).start();
        }
    }

    public class DownloadHolder extends AbstractDraggableItemViewHolder
            implements View.OnClickListener, View.OnLongClickListener {

        long boundGid = -1L;
        DownloadInfo boundInfo;
        int boundPageCount;
        String boundArchiveUri;
        /** The reactive card background, restored after each highlight fade. */
        @Nullable
        final ColorStateList cardColors;
        @Nullable
        ValueAnimator highlightFade;
        @Nullable
        Runnable highlightOff;
        public final LoadImageView thumb;
        public final TextView title;
        public final TextView uploader;
        public final SimpleRatingView rating;
        public final TextView category;
        public final TextView readProgress;
        public final TextView processingSeparator;
        public final TextView processingProgress;
        public final TextView srProgress;
        public final View start;
        public final View stop;
        public final TextView state;
        public final android.widget.ProgressBar progressBar;
        public final TextView percent;
        public final TextView speed;

        public DownloadHolder(View itemView) {
            super(itemView);
            cardColors = itemView instanceof CardView card ? card.getCardBackgroundColor() : null;

            thumb = itemView.findViewById(R.id.thumb);
            title = itemView.findViewById(R.id.title);
            uploader = itemView.findViewById(R.id.uploader);
            rating = itemView.findViewById(R.id.rating);
            category = itemView.findViewById(R.id.category);
            readProgress = itemView.findViewById(R.id.read_progress);
            processingSeparator = itemView.findViewById(R.id.processing_separator);
            processingProgress = itemView.findViewById(R.id.processing_progress);
            srProgress = itemView.findViewById(R.id.sr_progress);
            start = itemView.findViewById(R.id.start);
            stop = itemView.findViewById(R.id.stop);
            state = itemView.findViewById(R.id.state);
            progressBar = itemView.findViewById(R.id.progress_bar);
            percent = itemView.findViewById(R.id.percent);
            speed = itemView.findViewById(R.id.speed);

            // TODO cancel on click listener when select items
            thumb.setOnClickListener(this);
            start.setOnClickListener(this);
            stop.setOnClickListener(this);
            start.setOnLongClickListener(this);
            stop.setOnLongClickListener(this);

            boolean isDarkTheme = !AttrResources.getAttrBoolean(mScene.getEHContext(), androidx.appcompat.R.attr.isLightTheme);
            Ripple.addRipple(start, isDarkTheme);
            Ripple.addRipple(stop, isDarkTheme);
        }

        @Override
        public boolean onLongClick(View v) {
            Context context = mScene.getEHContext();
            EasyRecyclerView recyclerView = mCallback.getRecyclerView();
            // Consume button long presses so releasing never pauses the selected download.
            if (context == null || recyclerView == null || recyclerView.isInCustomChoice()) {
                return true;
            }
            int index = recyclerView.getChildAdapterPosition(itemView);
            if (index < 0) return true;
            int listPosition = mCallback.positionInList(index);
            List<DownloadInfo> list = mCallback.getList();
            if (list == null || listPosition < 0 || listPosition >= list.size()) return true;
            DownloadInfo info = list.get(listPosition);
            if (info.gid != boundGid || info.state != DownloadInfo.STATE_WAIT
                    || info.archiveUri != null) return true;
            Intent intent = new Intent(context, DownloadService.class);
            intent.setAction(DownloadService.ACTION_PRIORITIZE);
            intent.putExtra(DownloadService.KEY_GID, info.gid);
            context.startService(intent);
            return true;
        }

        @Override
        public void onClick(View v) {
            Context context = mScene.getEHContext();
            EasyRecyclerView recyclerView = mCallback.getRecyclerView();
            if (null == context || null == recyclerView || recyclerView.isInCustomChoice()) {
                return;
            }
            List<DownloadInfo> list = mCallback.getList();
            if (list == null) {
                return;
            }
            int size = list.size();
            int index = recyclerView.getChildAdapterPosition(itemView);
            int listPosition = mCallback.positionInList(index);
            if (index < 0 || listPosition < 0 || listPosition >= size) {
                return;
            }

            if (thumb == v) {
                DownloadInfo currentInfo = list.get(listPosition);
                if (LocalGalleryKind.of(currentInfo) != null) {
                    // Imported galleries open the local detail page: no request, no previews.
                    Bundle args = new Bundle();
                    args.putString(GalleryDetailScene.KEY_ACTION,
                            GalleryDetailScene.ACTION_LOCAL_GALLERY_INFO);
                    args.putParcelable(GalleryDetailScene.KEY_GALLERY_INFO, currentInfo);
                    Announcer announcer = new Announcer(GalleryDetailScene.class).setArgs(args);
                    announcer.setTranHelper(new EnterGalleryDetailTransaction(thumb));
                    mScene.startScene(announcer);
                } else {
                    // Normal behavior for regular downloads
                    Bundle args = new Bundle();
                    args.putString(GalleryDetailScene.KEY_ACTION, GalleryDetailScene.ACTION_DOWNLOAD_GALLERY_INFO);
                    args.putParcelable(GalleryDetailScene.KEY_GALLERY_INFO,
                            list.get(listPosition));
                    // This was already read for the visible download row; pass the snapshot, never re-read it.
                    SpiderInfo knownProgress = mCallback.getSpiderInfoMap().get(currentInfo.gid);
                    if (knownProgress != null && knownProgress.gid == currentInfo.gid
                            && android.text.TextUtils.equals(knownProgress.token, currentInfo.token)) {
                        args.putInt(GalleryDetailScene.KEY_KNOWN_START_PAGE, knownProgress.startPage);
                        args.putInt(GalleryDetailScene.KEY_KNOWN_PAGE_COUNT, knownProgress.pages);
                    }
                    Announcer announcer = new Announcer(GalleryDetailScene.class).setArgs(args);
                    announcer.setTranHelper(new EnterGalleryDetailTransaction(thumb));
                    mScene.startScene(announcer);
                }

            } else if (start == v) {
                final DownloadInfo info = list.get(listPosition);
                Intent intent = new Intent(context, DownloadService.class);
                intent.setAction(DownloadService.ACTION_START);
                intent.putExtra(DownloadService.KEY_GALLERY_INFO, info);
                context.startService(intent);
            } else if (stop == v) {
                DownloadManager downloadManager = mCallback.getDownloadManager();
                if (null != downloadManager) {
                    downloadManager.stopDownload(list.get(listPosition).gid);
                }
            }
        }
    }

}
