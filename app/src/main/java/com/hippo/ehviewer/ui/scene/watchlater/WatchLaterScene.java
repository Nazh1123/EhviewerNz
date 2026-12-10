package com.hippo.ehviewer.ui.scene.watchlater;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.os.SystemClock;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.cardview.widget.CardView;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import com.h6ah4i.android.widget.advrecyclerview.animator.GeneralItemAnimator;
import com.h6ah4i.android.widget.advrecyclerview.animator.SwipeDismissItemAnimator;
import com.h6ah4i.android.widget.advrecyclerview.swipeable.RecyclerViewSwipeManager;
import com.h6ah4i.android.widget.advrecyclerview.swipeable.SwipeableItemAdapter;
import com.h6ah4i.android.widget.advrecyclerview.swipeable.SwipeableItemConstants;
import com.h6ah4i.android.widget.advrecyclerview.swipeable.action.SwipeResultAction;
import com.h6ah4i.android.widget.advrecyclerview.swipeable.action.SwipeResultActionDefault;
import com.h6ah4i.android.widget.advrecyclerview.swipeable.action.SwipeResultActionRemoveItem;
import com.h6ah4i.android.widget.advrecyclerview.touchguard.RecyclerViewTouchActionGuardManager;
import com.h6ah4i.android.widget.advrecyclerview.utils.AbstractSwipeableItemViewHolder;
import com.hippo.android.resource.AttrResources;
import com.hippo.easyrecyclerview.EasyRecyclerView;
import com.hippo.easyrecyclerview.FastScroller;
import com.hippo.easyrecyclerview.HandlerDrawable;
import com.hippo.easyrecyclerview.MarginItemDecoration;
import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.EhDB;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.client.EhCacheKeyFactory;
import com.hippo.ehviewer.client.EhUtils;
import com.hippo.ehviewer.dao.WatchLaterInfo;
import com.hippo.ehviewer.gallery.LocalGalleryKind;
import com.hippo.ehviewer.gallery.ReaderVisits;
import com.hippo.ehviewer.gallery.ReadingHistory;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.ui.LocalGalleryLauncher;
import com.hippo.ehviewer.widget.LocalImageLoader;
import com.hippo.unifile.UniFile;
import android.net.Uri;
import java.io.File;
import com.hippo.ehviewer.ui.GalleryActivity;
import com.hippo.ehviewer.ui.GalleryRangeSelection;
import com.hippo.ehviewer.ui.scene.ToolbarScene;
import com.hippo.ehviewer.ui.scene.TransitionNameFactory;
import com.hippo.ehviewer.ui.scene.gallery.detail.GalleryDetailScene;
import com.hippo.ehviewer.ui.scene.gallery.list.EnterGalleryDetailTransaction;
import com.hippo.ehviewer.widget.SimpleRatingView;
import com.hippo.lib.yorozuya.ViewUtils;
import com.hippo.ripple.Ripple;
import com.hippo.scene.Announcer;
import com.hippo.util.DrawableManager;
import com.hippo.view.ViewTransition;
import com.hippo.widget.LoadImageView;
import com.hippo.widget.recyclerview.AutoStaggeredGridLayoutManager;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/**
 * Galleries saved to read later, newest addition first. Cards show the reading progress where the
 * download list shows it and the time each gallery was added in the bottom right corner.
 */
public class WatchLaterScene extends ToolbarScene
        implements EasyRecyclerView.OnItemClickListener, EasyRecyclerView.OnItemLongClickListener {

    private static final String KEY_SELECT_MODE = "watch_later_select_mode";
    private static final String KEY_SELECTED = "watch_later_selected";
    private static final String KEY_LAST_SELECTED = "watch_later_last_selected";
    private static final String KEY_OPENED_GID = "watch_later_opened_gid";
    private static final String KEY_OPENED_AT = "watch_later_opened_at";

    /** Lets the page come back into view before the card lights up. */
    private static final long FLASH_DELAY_MS = 250L;
    /** How long the card stays lit. */
    private static final long FLASH_DURATION_MS = 1250L;

    private static final DateTimeFormatter ADDED_TIME = DateTimeFormatter
            .ofPattern("uuuu-MM-dd HH:mm", Locale.ROOT);

    /** Marks a gallery whose progress was looked up and is unknown. */
    private static final WatchLaterProgress NO_PROGRESS = new WatchLaterProgress(0, 0);

    @NonNull
    private final List<WatchLaterInfo> mList = new ArrayList<>();
    /** Selected gids; kept in the order they were selected. */
    @NonNull
    private final LinkedHashSet<Long> mSelected = new LinkedHashSet<>();
    @NonNull
    private final GalleryRangeSelection mRangeSelection = new GalleryRangeSelection();
    @NonNull
    private final Map<Long, WatchLaterProgress> mProgress = new HashMap<>();
    @NonNull
    private final Set<Long> mProgressLoading = new HashSet<>();
    @NonNull
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    /** Bumped whenever cached progress turns stale, so late results are dropped. */
    private int mProgressGeneration;
    private boolean mSelectMode;
    /** The gallery selected last, the start of "select all older". */
    @Nullable
    private Long mLastSelectedGid;
    private boolean mClearReadPending;
    /** The gallery last opened from this list, and when: read meanwhile, its card flashes. */
    private long mOpenedGid;
    private long mOpenedAt;
    /** The card lit with the selection highlight after a read; 0 when none. */
    private long mFlashGid;
    private boolean mFlashOn;
    @Nullable
    private Runnable mPendingFlash;

    @Nullable
    private EasyRecyclerView mRecyclerView;
    @Nullable
    private ViewTransition mViewTransition;
    @Nullable
    private WatchLaterAdapter mAdapter;
    @Nullable
    private RecyclerViewSwipeManager mSwipeManager;
    @Nullable
    private RecyclerViewTouchActionGuardManager mGuardManager;
    @Nullable
    private Menu mMenu;

    @Override
    public int getNavCheckedItem() {
        return R.id.nav_watch_later;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            mSelectMode = savedInstanceState.getBoolean(KEY_SELECT_MODE);
            long[] selected = savedInstanceState.getLongArray(KEY_SELECTED);
            if (selected != null) {
                for (long gid : selected) mSelected.add(gid);
            }
            long last = savedInstanceState.getLong(KEY_LAST_SELECTED, 0L);
            mLastSelectedGid = last != 0L ? last : null;
            mOpenedGid = savedInstanceState.getLong(KEY_OPENED_GID, 0L);
            mOpenedAt = savedInstanceState.getLong(KEY_OPENED_AT, 0L);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(KEY_SELECT_MODE, mSelectMode);
        long[] selected = new long[mSelected.size()];
        int i = 0;
        for (long gid : mSelected) selected[i++] = gid;
        outState.putLongArray(KEY_SELECTED, selected);
        if (mLastSelectedGid != null) outState.putLong(KEY_LAST_SELECTED, mLastSelectedGid);
        outState.putLong(KEY_OPENED_GID, mOpenedGid);
        outState.putLong(KEY_OPENED_AT, mOpenedAt);
    }

    @Nullable
    @Override
    public View onCreateView3(LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.scene_history, container, false);
        View content = ViewUtils.$$(view, R.id.content);
        EasyRecyclerView recyclerView = (EasyRecyclerView) ViewUtils.$$(content, R.id.recycler_view);
        FastScroller fastScroller = (FastScroller) ViewUtils.$$(content, R.id.fast_scroller);
        TextView tip = (TextView) ViewUtils.$$(view, R.id.tip);
        mRecyclerView = recyclerView;
        mViewTransition = new ViewTransition(content, tip);

        Context context = inflater.getContext();
        Resources resources = context.getResources();

        tip.setText(R.string.watch_later_empty);
        Drawable drawable = DrawableManager.getVectorDrawable(context, R.drawable.big_watch_later);
        drawable.setBounds(0, 0, drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight());
        tip.setCompoundDrawables(null, drawable, null, null);

        // Swipe a card left to remove it, the same as the history list.
        RecyclerViewTouchActionGuardManager guardManager = new RecyclerViewTouchActionGuardManager();
        guardManager.setInterceptVerticalScrollingWhileAnimationRunning(true);
        guardManager.setEnabled(true);
        RecyclerViewSwipeManager swipeManager = new RecyclerViewSwipeManager();
        mGuardManager = guardManager;
        mSwipeManager = swipeManager;
        mAdapter = new WatchLaterAdapter(inflater);
        mAdapter.setHasStableIds(true);
        recyclerView.setAdapter(swipeManager.createWrappedAdapter(mAdapter));
        GeneralItemAnimator animator = new SwipeDismissItemAnimator();
        animator.setSupportsChangeAnimations(false);
        recyclerView.setItemAnimator(animator);
        AutoStaggeredGridLayoutManager layoutManager = new AutoStaggeredGridLayoutManager(
                0, StaggeredGridLayoutManager.VERTICAL);
        layoutManager.setColumnSize(resources.getDimensionPixelOffset(Settings.getDetailSizeResId()));
        layoutManager.setStrategy(AutoStaggeredGridLayoutManager.STRATEGY_MIN_SIZE);
        recyclerView.setLayoutManager(layoutManager);
        recyclerView.setSelector(Ripple.generateRippleDrawable(context,
                !AttrResources.getAttrBoolean(context, androidx.appcompat.R.attr.isLightTheme),
                new ColorDrawable(Color.TRANSPARENT)));
        recyclerView.setDrawSelectorOnTop(true);
        recyclerView.setClipToPadding(false);
        recyclerView.setOnItemClickListener(this);
        recyclerView.setOnItemLongClickListener(this);
        int interval = resources.getDimensionPixelOffset(R.dimen.gallery_list_interval);
        int paddingH = resources.getDimensionPixelOffset(R.dimen.gallery_list_margin_h);
        int paddingV = resources.getDimensionPixelOffset(R.dimen.gallery_list_margin_v);
        MarginItemDecoration decoration = new MarginItemDecoration(interval, paddingH, paddingV, paddingH, paddingV);
        recyclerView.addItemDecoration(decoration);
        decoration.applyPaddings(recyclerView);
        guardManager.attachRecyclerView(recyclerView);
        swipeManager.attachRecyclerView(recyclerView);

        fastScroller.attachToRecyclerView(recyclerView);
        HandlerDrawable handlerDrawable = new HandlerDrawable();
        handlerDrawable.setColor(AttrResources.getAttrColor(context, R.attr.widgetColorThemeAccent));
        fastScroller.setHandlerDrawable(handlerDrawable);

        reloadList();
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        setNavigationIcon(R.drawable.v_arrow_left_dark_x24);
        updateTitle();
    }

    @Override
    public void onResume() {
        super.onResume();
        // Galleries may have been read, added or removed while another page was shown.
        invalidateProgress();
        reloadList();
        // Shown again after reading the gallery this list opened: point at its card.
        long opened = mOpenedGid;
        boolean read = ReaderVisits.openedSince(opened, mOpenedAt);
        mOpenedGid = 0;
        if (read) scheduleFlash(opened);
    }

    @Override
    public void onPause() {
        super.onPause();
        cancelFlash(false);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        cancelFlash(false);
        if (mRecyclerView != null) {
            mRecyclerView.stopScroll();
            mRecyclerView = null;
        }
        if (mSwipeManager != null) {
            mSwipeManager.release();
            mSwipeManager = null;
        }
        if (mGuardManager != null) {
            mGuardManager.release();
            mGuardManager = null;
        }
        invalidateProgress();
        mViewTransition = null;
        mAdapter = null;
        mMenu = null;
    }

    @Override
    public int getMenuResId() {
        return R.menu.scene_watch_later;
    }

    @Override
    public void onMenuCreated(Menu menu) {
        mMenu = menu;
        updateMenu();
    }

    @Override
    public void onNavigationClick(View view) {
        onBackPressed();
    }

    @Override
    public void onBackPressed() {
        if (mSelectMode) {
            exitSelectMode();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        Context context = getEHContext();
        if (context == null) {
            return false;
        }
        int id = item.getItemId();
        if (id == R.id.action_multi_select) {
            enterSelectMode();
        } else if (id == R.id.action_clear_read) {
            clearMostlyRead(context);
        } else if (id == R.id.action_clear_all) {
            if (!mList.isEmpty()) showClearAllDialog(context);
        } else if (id == R.id.action_select_range) {
            mRangeSelection.start(getDisplayedGids(), mSelected);
            if (mRangeSelection.isPending()) {
                Toast.makeText(context, mRangeSelection.getHint(), Toast.LENGTH_SHORT).show();
            }
            onSelectionChanged();
        } else if (id == R.id.action_select_older) {
            selectOlder(context);
        } else if (id == R.id.action_select_all) {
            mRangeSelection.clear();
            if (mSelected.size() == mList.size()) {
                // Nothing left selected: leave multi-select, like the download list.
                exitSelectMode();
                return true;
            } else {
                for (WatchLaterInfo info : mList) mSelected.add(info.gid);
            }
            onSelectionChanged();
        } else if (id == R.id.action_delete_selected) {
            if (!mSelected.isEmpty()) showDeleteSelectedDialog(context);
        } else {
            return false;
        }
        return true;
    }

    @Override
    public boolean onItemClick(EasyRecyclerView parent, View view, int position, long id) {
        if (position < 0 || position >= mList.size()) {
            return false;
        }
        WatchLaterInfo info = mList.get(position);
        if (mSelectMode) {
            toggleSelection(info.gid);
            return true;
        }
        // Like the reading history: the card reads, its cover opens the details.
        startReading(info);
        return true;
    }

    private void onThumbClick(@NonNull WatchLaterHolder holder) {
        int position = holder.getBindingAdapterPosition();
        if (position == RecyclerView.NO_POSITION || position >= mList.size()) return;
        WatchLaterInfo info = mList.get(position);
        if (mSelectMode) {
            toggleSelection(info.gid);
        } else if (holder.thumb.mFailed) {
            // The cover has no built-in retry, which would take over its click listener.
            loadThumb(holder.thumb, info);
        } else {
            openDetail(info, holder.thumb);
        }
    }

    private boolean onThumbLongClick(@NonNull WatchLaterHolder holder) {
        int position = holder.getBindingAdapterPosition();
        return position != RecyclerView.NO_POSITION
                && onItemLongClick(mRecyclerView, holder.itemView, position, holder.getItemId());
    }

    /** The imported download this entry was added from, or null for a website gallery. */
    @Nullable
    private DownloadInfo findLocalDownload(@NonNull Context context, long gid) {
        DownloadInfo download = EhApplication.getDownloadManager(context).getDownloadInfo(gid);
        return LocalGalleryKind.of(download) != null ? download : null;
    }

    /** Imported entries keep a local file as cover; an archive without one shows its icon. */
    private void loadThumb(@NonNull LoadImageView thumb, @NonNull WatchLaterInfo info) {
        UniFile local = localCover(thumb.getContext(), info.thumb);
        if (local != null) {
            LocalImageLoader.load(thumb, local);
        } else if (info.thumb == null && findLocalDownload(thumb.getContext(), info.gid) != null) {
            thumb.load(R.drawable.v_archive_hh_primary_x48);
        } else {
            thumb.load(EhCacheKeyFactory.getThumbKey(info.gid), info.thumb);
        }
    }

    /** Imported entries show their kind, as the local detail page does, instead of UNKNOWN. */
    private void bindCategory(@NonNull TextView view, @NonNull WatchLaterInfo info) {
        DownloadInfo local = findLocalDownload(view.getContext(), info.gid);
        LocalGalleryKind kind = LocalGalleryKind.of(local);
        String category = kind != null ? getString(LocalGalleryLauncher.getCategoryText(kind))
                : EhUtils.getCategory(info.category);
        int color = kind != null ? LocalGalleryLauncher.CATEGORY_COLOR
                : EhUtils.getCategoryColor(info.category);
        if (!category.equals(view.getText())) {
            view.setText(category);
            view.setBackgroundColor(color);
        }
    }

    @Nullable
    private static UniFile localCover(@NonNull Context context, @Nullable String thumb) {
        if (thumb == null) return null;
        Uri uri = Uri.parse(thumb);
        if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
            return UniFile.fromFile(new File(uri.getPath()));
        }
        return "content".equals(uri.getScheme()) ? UniFile.fromUri(context, uri) : null;
    }

    private void startReading(@NonNull WatchLaterInfo info) {
        Context context = getEHContext();
        if (context == null) return;
        DownloadInfo local = findLocalDownload(context, info.gid);
        if (local != null) {
            // Folders and archives open in their own readers, as from the download list.
            Intent intent = LocalGalleryLauncher.createReadIntent(context, local, ReadingHistory.LIST);
            if (intent != null) {
                rememberOpened(info.gid);
                startActivity(intent);
            }
            return;
        }
        Intent intent = new Intent(context, GalleryActivity.class);
        intent.putExtra(ReadingHistory.KEY_SOURCE, ReadingHistory.LIST);
        intent.setAction(GalleryActivity.ACTION_EH);
        intent.putExtra(GalleryActivity.KEY_GALLERY_INFO, info);
        rememberOpened(info.gid);
        startActivity(intent);
    }

    private void openDetail(@NonNull WatchLaterInfo info, @NonNull View thumb) {
        // Reading from the details counts too: the list is shown again after both.
        rememberOpened(info.gid);
        Bundle args = new Bundle();
        args.putString(GalleryDetailScene.KEY_ACTION, GalleryDetailScene.ACTION_GALLERY_INFO);
        args.putParcelable(GalleryDetailScene.KEY_GALLERY_INFO, info);
        Announcer announcer = new Announcer(GalleryDetailScene.class).setArgs(args);
        announcer.setTranHelper(new EnterGalleryDetailTransaction(thumb));
        startScene(announcer);
    }

    @Override
    public boolean onItemLongClick(EasyRecyclerView parent, View view, int position, long id) {
        if (position < 0 || position >= mList.size()) {
            return false;
        }
        if (!mSelectMode) {
            enterSelectMode();
        }
        toggleSelection(mList.get(position).gid);
        return true;
    }

    /*---------------
     Data
     ---------------*/

    @SuppressLint("NotifyDataSetChanged")
    private void reloadList() {
        mList.clear();
        mList.addAll(EhDB.getAllWatchLater());
        Set<Long> present = new HashSet<>();
        for (WatchLaterInfo info : mList) present.add(info.gid);
        mSelected.retainAll(present);
        if (mLastSelectedGid != null && !mSelected.contains(mLastSelectedGid)) {
            mLastSelectedGid = null;
        }
        if (mList.isEmpty() && mSelectMode) {
            mSelectMode = false;
            mRangeSelection.clear();
            updateMenu();
        }
        if (mAdapter != null) mAdapter.notifyDataSetChanged();
        updateTitle();
        updateView();
    }

    private void updateView() {
        if (mViewTransition != null) {
            mViewTransition.showView(mList.isEmpty() ? 1 : 0, false);
        }
    }

    private void updateTitle() {
        // Only the count while selecting: leaving goes through the navigation button.
        setTitle(!mSelectMode ? getString(R.string.watch_later_title_count, mList.size())
                : mSelected.isEmpty() ? "" : String.valueOf(mSelected.size()));
    }

    private void updateMenu() {
        Menu menu = mMenu;
        if (menu == null) return;
        menu.setGroupVisible(R.id.group_watch_later_normal, !mSelectMode);
        menu.setGroupVisible(R.id.group_watch_later_select, mSelectMode);
    }

    private void removeGalleries(@NonNull Set<Long> gids) {
        if (gids.isEmpty()) return;
        EhDB.removeWatchLater(new ArrayList<>(gids));
        if (mSelectMode) {
            exitSelectMode();
        }
        reloadList();
    }

    /** Removes the card swiped away; the adapter is told by the swipe action's removal. */
    private void removeSwiped(int position) {
        if (position < 0 || position >= mList.size()) return;
        WatchLaterInfo info = mList.remove(position);
        EhDB.removeWatchLater(info.gid);
        mSelected.remove(info.gid);
        mProgress.remove(info.gid);
        mProgressLoading.remove(info.gid);
        if (mAdapter != null) mAdapter.notifyItemRemoved(position);
        updateTitle();
        updateView();
    }

    /*---------------
     Selection
     ---------------*/

    private void enterSelectMode() {
        if (mSelectMode || mList.isEmpty()) return;
        cancelFlash(false);
        mSelectMode = true;
        updateMenu();
        updateTitle();
    }

    @SuppressLint("NotifyDataSetChanged")
    private void exitSelectMode() {
        if (!mSelectMode) return;
        mSelectMode = false;
        mSelected.clear();
        mLastSelectedGid = null;
        mRangeSelection.clear();
        updateMenu();
        updateTitle();
        if (mAdapter != null) mAdapter.notifyDataSetChanged();
    }

    private void toggleSelection(long gid) {
        if (mRangeSelection.isPending()) {
            mRangeSelection.onGalleryClick(gid, getDisplayedGids(), mSelected);
            if (mSelected.contains(gid)) mLastSelectedGid = gid;
            Context context = getEHContext();
            if (mRangeSelection.isPending() && context != null) {
                Toast.makeText(context, mRangeSelection.getHint(), Toast.LENGTH_SHORT).show();
            }
        } else if (mSelected.remove(gid)) {
            if (Long.valueOf(gid).equals(mLastSelectedGid)) mLastSelectedGid = null;
            if (mSelected.isEmpty()) {
                // Unchecking the last card leaves multi-select, like the download list.
                exitSelectMode();
                return;
            }
        } else {
            mSelected.add(gid);
            mLastSelectedGid = gid;
        }
        onSelectionChanged();
    }

    /** Selects the gallery selected last and every gallery added before it, which sit below it. */
    private void selectOlder(@NonNull Context context) {
        mRangeSelection.clear();
        int start = -1;
        if (mLastSelectedGid != null && mSelected.contains(mLastSelectedGid)) {
            start = indexOf(mLastSelectedGid);
        }
        if (start < 0) {
            // Fall back to the oldest selected gallery.
            for (int i = mList.size() - 1; i >= 0; i--) {
                if (mSelected.contains(mList.get(i).gid)) {
                    start = i;
                    break;
                }
            }
        }
        if (start < 0) {
            Toast.makeText(context, R.string.watch_later_select_older_hint, Toast.LENGTH_SHORT).show();
            return;
        }
        for (int i = start; i < mList.size(); i++) {
            mSelected.add(mList.get(i).gid);
        }
        onSelectionChanged();
    }

    @SuppressLint("NotifyDataSetChanged")
    private void onSelectionChanged() {
        if (mAdapter != null) mAdapter.notifyDataSetChanged();
        updateTitle();
    }

    @NonNull
    private List<Long> getDisplayedGids() {
        List<Long> gids = new ArrayList<>(mList.size());
        for (WatchLaterInfo info : mList) gids.add(info.gid);
        return gids;
    }

    private int indexOf(long gid) {
        for (int i = 0; i < mList.size(); i++) {
            if (mList.get(i).gid == gid) return i;
        }
        return -1;
    }

    /*---------------
     Dialogs
     ---------------*/

    private void showClearAllDialog(@NonNull Context context) {
        new AlertDialog.Builder(context)
                .setMessage(R.string.watch_later_clear_all_confirm)
                .setPositiveButton(R.string.clear_all, (dialog, which) -> {
                    EhDB.clearWatchLater();
                    exitSelectMode();
                    reloadList();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showDeleteSelectedDialog(@NonNull Context context) {
        Set<Long> gids = new LinkedHashSet<>(mSelected);
        new AlertDialog.Builder(context)
                .setMessage(getString(R.string.watch_later_delete_confirm, gids.size()))
                .setPositiveButton(R.string.delete, (dialog, which) -> removeGalleries(gids))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Looks up every card's progress off the main thread, then asks before removing. */
    private void clearMostlyRead(@NonNull Context context) {
        if (mClearReadPending || mList.isEmpty()) return;
        mClearReadPending = true;
        Context appContext = context.getApplicationContext();
        List<WatchLaterInfo> snapshot = new ArrayList<>(mList);
        Runnable task = () -> {
            Set<Long> gids = new LinkedHashSet<>();
            Map<Long, WatchLaterProgress> found = new HashMap<>();
            for (WatchLaterInfo info : snapshot) {
                WatchLaterProgress progress = WatchLaterProgress.resolve(appContext, info);
                found.put(info.gid, progress != null ? progress : NO_PROGRESS);
                if (progress != null && progress.isMostlyRead()) gids.add(info.gid);
            }
            mHandler.post(() -> {
                mClearReadPending = false;
                Context current = getEHContext();
                if (current == null || mAdapter == null) return;
                mProgress.putAll(found);
                if (gids.isEmpty()) {
                    Toast.makeText(current, R.string.watch_later_clear_read_none, Toast.LENGTH_SHORT).show();
                    return;
                }
                new AlertDialog.Builder(current)
                        .setMessage(getString(R.string.watch_later_clear_read_confirm, gids.size()))
                        .setPositiveButton(android.R.string.ok, (dialog, which) -> removeGalleries(gids))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            });
        };
        try {
            getExecutor(context).execute(task);
        } catch (RejectedExecutionException e) {
            mClearReadPending = false;
        }
    }

    /*---------------
     Progress
     ---------------*/

    @NonNull
    private static Executor getExecutor(@NonNull Context context) {
        return EhApplication.getExecutorService(context);
    }

    private void invalidateProgress() {
        mProgressGeneration++;
        mProgress.clear();
        mProgressLoading.clear();
    }

    private void bindProgress(@NonNull WatchLaterHolder holder, @NonNull WatchLaterInfo info) {
        WatchLaterProgress progress = mProgress.get(info.gid);
        if (progress != null) {
            holder.readProgress.setText(progress == NO_PROGRESS ? null : progress.text());
            bindProgressColor(holder, progress);
            return;
        }
        holder.readProgress.setText(null);
        bindProgressColor(holder, NO_PROGRESS);
        Context context = getEHContext();
        if (context == null || !mProgressLoading.add(info.gid)) return;
        Context appContext = context.getApplicationContext();
        int generation = mProgressGeneration;
        long gid = info.gid;
        try {
            getExecutor(context).execute(() -> {
                WatchLaterProgress found = WatchLaterProgress.resolve(appContext, info);
                mHandler.post(() -> {
                    if (generation != mProgressGeneration) return;
                    mProgressLoading.remove(gid);
                    mProgress.put(gid, found != null ? found : NO_PROGRESS);
                    notifyGalleryChanged(gid);
                });
            });
        } catch (RejectedExecutionException e) {
            mProgressLoading.remove(gid);
        }
    }

    /** Blue past half, amber past three quarters, green once mostly read. */
    private static void bindProgressColor(@NonNull WatchLaterHolder holder,
                                          @NonNull WatchLaterProgress progress) {
        int level = progress.level();
        if (level == WatchLaterProgress.LEVEL_NONE) {
            holder.readProgress.setTextColor(holder.defaultProgressColors);
            return;
        }
        int color = level == WatchLaterProgress.LEVEL_MOSTLY_READ ? R.color.watch_later_progress_95
                : level == WatchLaterProgress.LEVEL_THREE_QUARTERS ? R.color.watch_later_progress_75
                : R.color.watch_later_progress_50;
        holder.readProgress.setTextColor(ContextCompat.getColor(holder.readProgress.getContext(), color));
    }

    /*---------------
     Flash after reading
     ---------------*/

    private void rememberOpened(long gid) {
        mOpenedGid = gid;
        mOpenedAt = SystemClock.elapsedRealtime();
    }

    /** Scrolls to the gallery just read and lights its card once with the selection highlight. */
    private void scheduleFlash(long gid) {
        cancelFlash(false);
        EasyRecyclerView recyclerView = mRecyclerView;
        if (recyclerView == null || mSelectMode) return;
        int position = indexOf(gid);
        if (position < 0) return; // Removed from the list meanwhile.
        recyclerView.scrollToPosition(position);
        mFlashGid = gid;
        Runnable off = () -> {
            mPendingFlash = null;
            cancelFlash(true);
        };
        Runnable on = () -> {
            if (mSelectMode || indexOf(gid) < 0) {
                cancelFlash(false);
                return;
            }
            mFlashOn = true;
            applyHighlight(gid, true);
            mPendingFlash = off;
            recyclerView.postDelayed(off, FLASH_DURATION_MS);
        };
        mPendingFlash = on;
        recyclerView.postDelayed(on, FLASH_DELAY_MS);
    }

    /** Switches a lit card off: fading at the end of the flash, at once when interrupted. */
    private void cancelFlash(boolean fade) {
        if (mPendingFlash != null && mRecyclerView != null) {
            mRecyclerView.removeCallbacks(mPendingFlash);
        }
        mPendingFlash = null;
        long gid = mFlashGid;
        boolean wasOn = mFlashOn;
        mFlashGid = 0;
        mFlashOn = false;
        if (gid != 0 && wasOn) applyHighlight(gid, fade);
    }

    /** Same highlight as the download list: the reactive card background follows activated. */
    private boolean isHighlighted(long gid) {
        return mSelectMode ? mSelected.contains(gid) : mFlashOn && gid == mFlashGid;
    }

    /** Updates a laid-out card in place; one not laid out yet picks the state up when bound. */
    private void applyHighlight(long gid, boolean fade) {
        if (mRecyclerView == null) return;
        RecyclerView.ViewHolder holder = mRecyclerView.findViewHolderForItemId(gid);
        if (!(holder instanceof WatchLaterHolder watchLater)) return;
        if (fade) {
            fadeActivated(watchLater, isHighlighted(gid));
        } else {
            setActivated(watchLater, isHighlighted(gid));
        }
    }

    private static void setActivated(@NonNull WatchLaterHolder holder, boolean activated) {
        if (holder.highlightFade != null) holder.highlightFade.cancel();
        holder.card.setActivated(activated);
    }

    /** Switches the highlight with a short cross-fade of the card's background color. */
    private static void fadeActivated(@NonNull WatchLaterHolder holder, boolean activated) {
        CardView card = holder.card;
        if (holder.highlightFade != null) holder.highlightFade.cancel();
        int fallback = holder.cardColors.getDefaultColor();
        int from = holder.cardColors.getColorForState(card.getDrawableState(), fallback);
        card.setActivated(activated);
        int to = holder.cardColors.getColorForState(card.getDrawableState(), fallback);
        if (from == to) return;
        ValueAnimator fade = ValueAnimator.ofArgb(from, to);
        fade.setDuration(card.getResources().getInteger(android.R.integer.config_shortAnimTime));
        fade.addUpdateListener(a -> card.setCardBackgroundColor((int) a.getAnimatedValue()));
        fade.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                // Back to the state list, which already shows the new state.
                card.setCardBackgroundColor(holder.cardColors);
                if (holder.highlightFade == animation) holder.highlightFade = null;
            }
        });
        holder.highlightFade = fade;
        fade.start();
    }

    private void notifyGalleryChanged(long gid) {
        if (mAdapter == null) return;
        int position = indexOf(gid);
        if (position >= 0) mAdapter.notifyItemChanged(position);
    }

    /*---------------
     Adapter
     ---------------*/

    private static final class WatchLaterHolder extends AbstractSwipeableItemViewHolder {
        final CardView card;
        /** The reactive background, restored after each highlight fade. */
        final ColorStateList cardColors;
        @Nullable
        ValueAnimator highlightFade;
        final LoadImageView thumb;
        final TextView title;
        final TextView uploader;
        final SimpleRatingView rating;
        final TextView category;
        final TextView readProgress;
        /** The style's color, kept for progress below every highlight. */
        final ColorStateList defaultProgressColors;
        final TextView simpleLanguage;
        final TextView pages;
        final TextView addedTime;

        WatchLaterHolder(View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.card);
            cardColors = card.getCardBackgroundColor();
            thumb = itemView.findViewById(R.id.thumb);
            title = itemView.findViewById(R.id.title);
            uploader = itemView.findViewById(R.id.uploader);
            rating = itemView.findViewById(R.id.rating);
            category = itemView.findViewById(R.id.category);
            readProgress = itemView.findViewById(R.id.read_progress);
            defaultProgressColors = readProgress.getTextColors();
            simpleLanguage = itemView.findViewById(R.id.simple_language);
            pages = itemView.findViewById(R.id.pages);
            addedTime = itemView.findViewById(R.id.added_time);
        }

        @NonNull
        @Override
        public View getSwipeableContainerView() {
            return card;
        }
    }

    private final class WatchLaterAdapter extends RecyclerView.Adapter<WatchLaterHolder>
            implements SwipeableItemAdapter<WatchLaterHolder> {
        private final LayoutInflater mInflater;
        private final int mThumbWidth;
        private final int mThumbHeight;

        WatchLaterAdapter(@NonNull LayoutInflater inflater) {
            mInflater = inflater;
            View calculator = inflater.inflate(R.layout.item_gallery_list_thumb_height, null);
            ViewUtils.measureView(calculator, 1024, ViewGroup.LayoutParams.WRAP_CONTENT);
            mThumbHeight = calculator.getMeasuredHeight();
            mThumbWidth = mThumbHeight * 2 / 3;
        }

        @Override
        public long getItemId(int position) {
            return mList.get(position).gid;
        }

        @NonNull
        @Override
        public WatchLaterHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            WatchLaterHolder holder = new WatchLaterHolder(
                    mInflater.inflate(R.layout.item_watch_later, parent, false));
            ViewGroup.LayoutParams lp = holder.thumb.getLayoutParams();
            lp.width = mThumbWidth;
            lp.height = mThumbHeight;
            holder.thumb.setLayoutParams(lp);
            holder.thumb.setOnClickListener(v -> onThumbClick(holder));
            holder.thumb.setOnLongClickListener(v -> onThumbLongClick(holder));
            return holder;
        }

        @Override
        public void onBindViewHolder(@NonNull WatchLaterHolder holder, int position) {
            WatchLaterInfo info = mList.get(position);
            loadThumb(holder.thumb, info);
            holder.title.setText(EhUtils.getSuitableTitle(info));
            holder.uploader.setText(info.uploader);
            holder.rating.setRating(info.rating);
            bindCategory(holder.category, info);
            holder.simpleLanguage.setText(info.simpleLanguage);
            holder.pages.setText(info.pages > 0 ? info.pages + "P" : null);
            holder.addedTime.setText(info.time > 0 ? ADDED_TIME.format(
                    Instant.ofEpochMilli(info.time).atZone(ZoneId.systemDefault())) : null);
            setActivated(holder, isHighlighted(info.gid));
            ViewCompat.setTransitionName(holder.thumb,
                    TransitionNameFactory.getThumbTransitionName(info.gid));
            bindProgress(holder, info);
        }

        @Override
        public int getItemCount() {
            return mList.size();
        }

        @Override
        public int onGetSwipeReactionType(@NonNull WatchLaterHolder holder, int position, int x, int y) {
            // Selecting uses taps and long presses; keep swipes from removing cards meanwhile.
            return mSelectMode ? SwipeableItemConstants.REACTION_CAN_NOT_SWIPE_ANY
                    : SwipeableItemConstants.REACTION_CAN_SWIPE_LEFT;
        }

        @Override
        public void onSwipeItemStarted(@NonNull WatchLaterHolder holder, int position) {
        }

        @Override
        public void onSetSwipeBackground(@NonNull WatchLaterHolder holder, int position, int type) {
        }

        @Override
        public SwipeResultAction onSwipeItem(@NonNull WatchLaterHolder holder, int position, int result) {
            if (result == SwipeableItemConstants.RESULT_SWIPED_LEFT) {
                return new SwipeResultActionRemove(position);
            }
            return new SwipeResultActionDefault();
        }
    }

    private final class SwipeResultActionRemove extends SwipeResultActionRemoveItem {
        private final int mPosition;

        SwipeResultActionRemove(int position) {
            mPosition = position;
        }

        @Override
        protected void onPerformAction() {
            super.onPerformAction();
            removeSwiped(mPosition);
        }
    }
}
