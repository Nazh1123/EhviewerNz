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

import android.util.LruCache;

import androidx.annotation.IntDef;
import androidx.annotation.UiThread;

import com.hippo.lib.glview.glrenderer.GLCanvas;
import com.hippo.lib.glview.image.ImageWrapper;
import com.hippo.lib.glview.view.GLRoot;
import com.hippo.lib.image.Image;
//import com.hippo.lib.image.Image1;
import com.hippo.lib.yorozuya.ConcurrentPool;
import com.hippo.lib.yorozuya.MathUtils;
import com.hippo.lib.yorozuya.OSUtils;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.concurrent.ConcurrentHashMap;

public abstract class GalleryProvider {

    public static final int STATE_WAIT = -1;
    public static final int STATE_ERROR = -2;

    private final ConcurrentPool<NotifyTask> mNotifyTaskPool = new ConcurrentPool<>(5);
    private volatile Listener mListener;
    private volatile GLRoot mGLRoot;

    private final ImageCache mImageCache = new ImageCache();
    private record OriginalResult(int page, ImageWrapper image, com.hippo.unifile.UniFile file) {}
    private volatile OriginalResult mOriginalResult;
    private final java.util.Set<Integer> mHiddenOriginalResults = ConcurrentHashMap.newKeySet();
    private final ImageCache mTranslatedCache = new ImageCache();
    private final ImageCache mEnhancedCache = new ImageCache(
            (int) com.hippo.ehviewer.translation.engine.SuperResolution.DEFAULT_OUTPUT_BYTES);
    private final ConcurrentHashMap<Integer, com.hippo.ehviewer.superresolution.EnhancedTilePage> mEnhancedTiles = new ConcurrentHashMap<>();
    private final java.util.Set<Integer> mUnenhancedPages = ConcurrentHashMap.newKeySet();
    private final java.util.Set<Integer> mSuperResolutionAnimations = ConcurrentHashMap.newKeySet();
    private volatile boolean mShowTranslations;
    private final java.util.Set<Integer> mOriginalPages = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<Integer, Integer> mAnimatedWebpDecodeModes =
            new ConcurrentHashMap<>();

    private boolean mStarted = false;

    @UiThread
    public void start() {
        OSUtils.checkMainLoop();

        if (mStarted) {
            throw new IllegalStateException("Can't start it twice");
        }
        mStarted = true;
    }

    @UiThread
    public void stop() {
        OSUtils.checkMainLoop();
        setOriginalResult(-1, null, null);
        mImageCache.evictAll();
        mTranslatedCache.evictAll();
        mEnhancedCache.evictAll();
        mEnhancedTiles.values().forEach(com.hippo.ehviewer.superresolution.EnhancedTilePage::trim);
        mEnhancedTiles.clear();
        mUnenhancedPages.clear();
        mHiddenOriginalResults.clear();
        mSuperResolutionAnimations.clear();
        mOriginalPages.clear();
    }

    public void setGLRoot(GLRoot glRoot) {
        mGLRoot = glRoot;
    }

    /**
     * @return {@link #STATE_WAIT} for wait,
     * {@link #STATE_ERROR} for error, {@link #getError()} to get error message,
     * 0 for empty
     */
    public abstract int size();

    /** Display/source page identity may differ from the position in a filtered reader. */
    public int getSourcePage(int index) { return index; }

    /** Called on the render thread after an incremental file-list update was applied. */
    public void onPageListUpdated(int currentIndex) { }

    /** The reader owns only the visible original result's decoded image. */
    @UiThread
    public void setOriginalResult(int page, Image image, com.hippo.unifile.UniFile file) {
        OriginalResult previous = mOriginalResult;
        if (image == null) {
            mOriginalResult = null;
        } else {
            ImageWrapper wrapper = new ImageWrapper(image);
            if (!wrapper.obtain()) return;
            mOriginalResult = new OriginalResult(page, wrapper, file);
        }
        if (previous != null) {
            previous.image().release();
            if (image == null || previous.page() != page) notifyOverlayChanged(previous.page());
        }
        if (image != null) notifyOverlayChanged(page);
    }

    ImageWrapper getOriginalResultImage(int page) {
        OriginalResult result = mOriginalResult;
        if (result == null || result.page() != page) return null;
        if (isShowingEnhanced(page)) return isShowingEnhancedFromOriginal(page) ? result.image() : null;
        return mHiddenOriginalResults.contains(page) ? null : result.image();
    }

    public com.hippo.unifile.UniFile getOriginalResultFile(int page) {
        OriginalResult result = mOriginalResult;
        return result != null && result.page() == page ? result.file() : null;
    }

    public com.hippo.unifile.UniFile getDisplayedOriginalFile(int page) {
        return isOriginalResultChosen(page) ? getOriginalResultFile(page) : null;
    }

    public boolean isOriginalResultChosen(int page) {
        return !isShowingEnhanced(page) && !mHiddenOriginalResults.contains(page);
    }

    public void toggleOriginalResult(int page) {
        // The caller may also select a page with an indexed original that is not decoded yet.
        if (isOriginalResultChosen(page)) {
            mHiddenOriginalResults.add(page);
        } else {
            mHiddenOriginalResults.remove(page);
        }
        if (hasEnhancedPage(page)) mUnenhancedPages.add(page);
        notifyOverlayChanged(page);
    }

    public final void request(int index) {
        ImageWrapper imageWrapper = mImageCache.getLive(index);
        if (imageWrapper != null) {
            notifyPageSucceed(index, imageWrapper);
        } else {
            onRequest(index);
        }
    }

    public final void forceRequest(int index) {
        onForceRequest(index);
    }

    public void removeCache(int index) {
        removeEnhancedPage(index);
        mSuperResolutionAnimations.remove(index);
        mImageCache.remove(index);
    }

    /** Full-size independent source copy. Never reads translations or enhanced display pixels. */
    public android.graphics.Bitmap getSuperResolutionInput(int index) {
        return getSuperResolutionInput(index,
                com.hippo.ehviewer.translation.engine.SuperResolution.DEFAULT_OUTPUT_BYTES);
    }

    public android.graphics.Bitmap getSuperResolutionInput(int index, long maxOutputBytes) {
        ImageWrapper image;
        synchronized (mImageCache) {
            image = mImageCache.getLive(index);
            if (image == null || image.getAnimated() || image.isControllableAnimationSource() ||
                    !com.hippo.ehviewer.translation.engine.SuperResolution.Companion.accepts(
                            image.getWidth(), image.getHeight(), maxOutputBytes) || !image.obtain()) return null;
        }
        try { return image.createPreview(Math.max(image.getWidth(), image.getHeight())); }
        finally { image.release(); }
    }

    public boolean hasEnhancedPage(int index) { return mEnhancedTiles.containsKey(index) || mEnhancedCache.getLive(index) != null; }

    private volatile boolean mPreferExistingResults;
    private volatile boolean mShowEnhancements;
    private Runnable mExistingResultLoader;
    private final java.util.Set<Runnable> mResultStateListeners = new java.util.concurrent.CopyOnWriteArraySet<>();
    public void addResultStateListener(Runnable listener) { mResultStateListeners.add(listener); }
    public void removeResultStateListener(Runnable listener) { mResultStateListeners.remove(listener); }
    public boolean isPreferExistingResults() { return mPreferExistingResults; }
    private void notifyResultStateChanged() {
        if (mResultStateListeners.isEmpty()) return;
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) mResultStateListeners.forEach(Runnable::run);
        else new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> mResultStateListeners.forEach(Runnable::run));
    }
    private final java.util.Set<Integer> mExistingEnhancedPages = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final java.util.Set<Integer> mExistingTranslatedPages = java.util.concurrent.ConcurrentHashMap.newKeySet();
    public void setExistingResultLoader(Runnable loader) { mExistingResultLoader = loader; }
    private void reloadExistingResults() { if (mExistingResultLoader != null) mExistingResultLoader.run(); }
    public void setShowEnhancements(boolean show) {
        if (mShowEnhancements == show) return;
        mShowEnhancements = show;
        for (Integer page : mExistingEnhancedPages) notifyOverlayChanged(page);
    }
    public void setPreferExistingResults(boolean prefer) {
        if (mPreferExistingResults == prefer) return;
        mPreferExistingResults = prefer;
        notifyResultStateChanged();
        for (Integer page : mTranslatedCache.snapshot().keySet()) notifyOverlayChanged(page);
        for (Integer page : mExistingEnhancedPages) notifyOverlayChanged(page);
    }
    public void setExistingTranslation(int index, Image image) { setTranslationOverlay(index, image); mExistingTranslatedPages.add(index); }
    public void clearExistingResults() {
        for (Integer page : new java.util.ArrayList<>(mExistingTranslatedPages)) {
            boolean hidden = mOriginalPages.contains(page);
            removeTranslatedPage(page);
            if (hidden) mOriginalPages.add(page);
        }
        for (Integer page : new java.util.ArrayList<>(mExistingEnhancedPages)) {
            boolean hidden = mUnenhancedPages.contains(page);
            removeEnhancedPage(page);
            if (hidden) mUnenhancedPages.add(page);
        }
        mExistingTranslatedPages.clear(); mExistingEnhancedPages.clear();
    }
    public void clearExistingResult(int page, boolean translation, boolean enhancement) {
        if (translation && mExistingTranslatedPages.contains(page)) {
            boolean hidden = mOriginalPages.contains(page);
            removeTranslatedPage(page);
            if (hidden) mOriginalPages.add(page);
        }
        if (enhancement && mExistingEnhancedPages.contains(page)) {
            boolean hidden = mUnenhancedPages.contains(page);
            removeEnhancedPage(page);
            if (hidden) mUnenhancedPages.add(page);
        }
    }
    public void retainExistingResults(int current) {
        for (Integer page : new java.util.ArrayList<>(mExistingTranslatedPages))
            if (Math.abs(page - current) > 1) clearExistingResult(page, true, false);
        for (Integer page : new java.util.ArrayList<>(mExistingEnhancedPages))
            if (Math.abs(page - current) > 1) clearExistingResult(page, false, true);
    }
    public void setExistingEnhancedTiles(int index, com.hippo.ehviewer.superresolution.EnhancedTilePage page) {
        mExistingEnhancedPages.add(index);
        setEnhancedTilesInternal(index, page);
    }

    public void setEnhancedTiles(int index, com.hippo.ehviewer.superresolution.EnhancedTilePage page) {
        mExistingEnhancedPages.remove(index);
        setEnhancedTilesInternal(index, page);
    }

    private void setEnhancedTilesInternal(int index, com.hippo.ehviewer.superresolution.EnhancedTilePage page) {
        page.activate();
        if (mEnhancedTiles.get(index) == page) return;
        mEnhancedCache.remove(index);
        com.hippo.ehviewer.superresolution.EnhancedTilePage previous = mEnhancedTiles.put(index, page);
        if (previous != null) previous.trim();
        notifyOverlayChanged(index);
    }

    public com.hippo.ehviewer.superresolution.EnhancedTilePage getEnhancedTiles(int index) {
        return mUnenhancedPages.contains(index) || !canShowEnhanced(index)
                ? null : mEnhancedTiles.get(index);
    }

    private boolean canShowEnhanced(int index) {
        return !mExistingEnhancedPages.contains(index) || mPreferExistingResults || mShowEnhancements;
    }

    public boolean hasDisplayableEnhancedPage(int index) {
        return canShowEnhanced(index) && hasEnhancedPage(index);
    }

    public boolean isShowingEnhanced(int index) {
        return getEnhancedTiles(index) != null || getEnhancedPage(index) != null;
    }

    public boolean isShowingEnhancedFromOriginal(int index) {
        var tiles = getEnhancedTiles(index);
        return tiles != null && tiles.getFromOriginal();
    }

    /** 0 = source pending, 1 = ready, -1 = animation, -2 = over memory budget. */
    public int getSuperResolutionStatus(int index) {
        return getSuperResolutionStatus(index,
                com.hippo.ehviewer.translation.engine.SuperResolution.DEFAULT_OUTPUT_BYTES);
    }

    public int getSuperResolutionStatus(int index, long maxOutputBytes) {
        if (mSuperResolutionAnimations.contains(index)) return -1;
        synchronized (mImageCache) {
            ImageWrapper image = mImageCache.getLive(index);
            if (image == null) return 0;
            return com.hippo.ehviewer.translation.engine.SuperResolution.Companion.accepts(
                    image.getWidth(), image.getHeight(), maxOutputBytes) ? 1 : -2;
        }
    }

    public int[] getSuperResolutionDimensions(int index) {
        synchronized (mImageCache) {
            ImageWrapper image = mImageCache.getLive(index);
            return image == null ? new int[]{0, 0} : new int[]{image.getWidth(), image.getHeight()};
        }
    }

    public void setSuperResolutionCacheLimit(long bytes) {
        mEnhancedCache.resize((int) Math.max(1, Math.min(bytes,
                com.hippo.ehviewer.translation.engine.SuperResolution.MAX_OUTPUT_BYTES)));
    }

    /** Reclaim previous enhanced pages before allocating another full-size result. */
    public void retainEnhancedPage(int index) {
        for (Integer page : mEnhancedTiles.keySet()) if (page != index &&
                (!mExistingEnhancedPages.contains(page) || Math.abs(page - index) > 1)) removeEnhancedPage(page);
        for (Integer page : mEnhancedCache.snapshot().keySet()) {
            if (page != index) removeEnhancedPage(page);
        }
    }

    public void setEnhancedPage(int index, Image image) {
        mExistingEnhancedPages.remove(index);
        com.hippo.ehviewer.superresolution.EnhancedTilePage previous = mEnhancedTiles.remove(index);
        if (previous != null) previous.trim();
        mEnhancedCache.add(index, new ImageWrapper(image));
        notifyOverlayChanged(index);
    }

    public ImageWrapper getEnhancedPage(int index) {
        return mUnenhancedPages.contains(index) ? null : mEnhancedCache.getLive(index);
    }

    public void toggleEnhancedPage(int index) {
        if (!hasDisplayableEnhancedPage(index)) return;
        if (isShowingEnhanced(index)) {
            mUnenhancedPages.add(index);
        } else {
            mUnenhancedPages.remove(index);
        }
        mHiddenOriginalResults.add(index);
        notifyOverlayChanged(index);
    }

    public void removeEnhancedPage(int index) {
        mExistingEnhancedPages.remove(index);
        com.hippo.ehviewer.superresolution.EnhancedTilePage tiles = mEnhancedTiles.remove(index);
        if (tiles != null) tiles.trim();
        boolean changed = tiles != null || mEnhancedCache.get(index) != null;
        mEnhancedCache.remove(index);
        mUnenhancedPages.remove(index);
        if (changed) notifyOverlayChanged(index);
    }

    public void clearEnhancedPages() {
        java.util.Set<Integer> pages = new java.util.HashSet<>(mEnhancedCache.snapshot().keySet());
        pages.addAll(mEnhancedTiles.keySet());
        mEnhancedTiles.values().forEach(com.hippo.ehviewer.superresolution.EnhancedTilePage::trim);
        mEnhancedTiles.clear();
        mEnhancedCache.evictAll();
        mUnenhancedPages.clear();
        for (Integer index : pages) notifyOverlayChanged(index);
        mExistingEnhancedPages.clear();
        reloadExistingResults();
    }

    /** Preview worker only: borrow a cached original without requesting another reader decode. */
    public android.graphics.Bitmap getCachedPreview(int index, int edge) {
        ImageWrapper image;
        synchronized (mImageCache) {
            image = mImageCache.getLive(index);
            if (image == null || !image.obtain()) return null;
        }
        try { return image.createPreview(edge); }
        finally { image.release(); }
    }

    public void setAnimatedWebpDecodeMode(int index, int mode) {
        if (mode == Image.ANIMATED_WEBP_MODE_DEFAULT) {
            mAnimatedWebpDecodeModes.remove(index);
        } else {
            mAnimatedWebpDecodeModes.put(index, mode);
        }
    }

    public int getAnimatedWebpDecodeMode(int index) {
        Integer mode = mAnimatedWebpDecodeModes.get(index);
        return mode != null ? mode : Image.ANIMATED_WEBP_MODE_DEFAULT;
    }

    protected abstract void onRequest(int index);

    protected abstract void onForceRequest(int index);

    public final void cancelRequest(int index) {
        onCancelRequest(index);
    }

    protected abstract void onCancelRequest(int index);

    public abstract String getError();

    public void setListener(Listener listener) {
        mListener = listener;
    }

    public void notifyDataChanged() {
        notify(NotifyTask.TYPE_DATA_CHANGED, -1, 0.0f, null, null);
    }

    public void notifyDataChanged(int index) {
        notify(NotifyTask.TYPE_DATA_CHANGED, index, 0.0f, null, null);
    }

    /** Old reader positions mapped to the same files in an updated local subset. */
    public void notifyDataChanged(int[] newPositions) {
        Listener listener = mListener;
        GLRoot root = mGLRoot;
        if (listener != null && root != null) root.addOnGLIdleListener((canvas, requested) -> {
            listener.onDataChanged(newPositions);
            return false;
        });
    }

    public void notifyPageWait(int index) {
        notify(NotifyTask.TYPE_WAIT, index, 0.0f, null, null);
    }

    public void notifyPagePercent(int index, float percent) {
        notify(NotifyTask.TYPE_PERCENT, index, percent, null, null);
    }

    public void notifyPageSucceed(int index, Image image) {
        if (image.getAnimated() || image.getControllableAnimationSource()) mSuperResolutionAnimations.add(index);
        else mSuperResolutionAnimations.remove(index);
        ImageWrapper imageWrapper = new ImageWrapper(image);
        // Hold a lease until the GL callback has its own: a page the cache cannot hold must
        // still be shown, not recycled by the cache and requested again.
        if (!imageWrapper.obtain()) {
            request(index);
            return;
        }
        try {
            mImageCache.add(index, imageWrapper);
            notifyPageSucceed(index, imageWrapper);
        } finally {
            imageWrapper.release();
        }
    }

    public void notifyPageSucceed(int index, ImageWrapper image) {
        // A queued GL callback owns a lease even if its cache entry is evicted first.
        if (!image.obtain()) {
            request(index);
            return;
        }
        notify(NotifyTask.TYPE_SUCCEED, index, 0.0f, image, null);
    }

    /** Sparse PNG overlays have their own bounded cache; the source image stays visible. */
    public void setTranslationOverlay(int index, Image image) {
        mExistingTranslatedPages.remove(index);
        mTranslatedCache.add(index, new ImageWrapper(image));
        if ((mShowTranslations || mPreferExistingResults) && !mOriginalPages.contains(index)) notifyOverlayChanged(index);
        else notifyResultStateChanged();
    }

    public ImageWrapper getTranslationOverlay(int index) {
        return (mShowTranslations || mPreferExistingResults) && !mOriginalPages.contains(index)
                ? mTranslatedCache.getLive(index) : null;
    }

    /** Hide/show only this page's overlay without replacing the source texture. */
    public void toggleTranslationOverlay(int index) {
        if ((!mShowTranslations && !mPreferExistingResults) || !hasTranslatedPage(index)) return;
        if (!mOriginalPages.add(index)) mOriginalPages.remove(index);
        notifyOverlayChanged(index);
    }

    public boolean hasTranslatedPage(int index) {
        return mTranslatedCache.getLive(index) != null;
    }
    public int getTranslationCacheBytes() { return mTranslatedCache.maxSize(); }

    public boolean canPrefetchTranslationResult(int current, long bytes) {
        synchronized (mTranslatedCache) {
            ImageWrapper visible = mTranslatedCache.getLive(current);
            long visibleBytes = visible == null ? 0 : (long) visible.getWidth() * visible.getHeight() * 4;
            return bytes <= Math.min(16L * 1024 * 1024, mTranslatedCache.maxSize() / 2L)
                    && bytes + visibleBytes <= mTranslatedCache.maxSize();
        }
    }

    public void removeTranslatedPage(int index) {
        mExistingTranslatedPages.remove(index);
        mTranslatedCache.remove(index);
        mOriginalPages.remove(index);
        notifyOverlayChanged(index);
    }

    public void setShowTranslations(boolean show) {
        mShowTranslations = show;
        mOriginalPages.clear();
        for (Integer index : mTranslatedCache.snapshot().keySet()) notifyOverlayChanged(index);
        if (!show) reloadExistingResults();
    }

    public void clearTranslatedPages() {
        java.util.Set<Integer> pages = mTranslatedCache.snapshot().keySet();
        mTranslatedCache.evictAll();
        mOriginalPages.clear();
        mExistingTranslatedPages.clear();
        for (Integer index : pages) notifyOverlayChanged(index);
        reloadExistingResults();
    }

    private void notifyOverlayChanged(int index) {
        notifyResultStateChanged();
        notify(NotifyTask.TYPE_OVERLAY_CHANGED, index, 0.0f, null, null);
    }

    public void notifyPageFailed(int index, String error) {
        notify(NotifyTask.TYPE_FAILED, index, 0.0f, null, error);
    }

    private void notify(@NotifyTask.Type int type, int index, float percent, ImageWrapper image, String error) {
        Listener listener = mListener;
        if (listener == null) {
            if (image != null) image.release();
            return;
        }

        GLRoot glRoot = mGLRoot;
        if (glRoot == null) {
            if (image != null) image.release();
            return;
        }

        NotifyTask task = mNotifyTaskPool.pop();
        if (task == null) {
            task = new NotifyTask(listener, mNotifyTaskPool);
        }
        task.setData(type, index, percent, image, error);
        glRoot.addOnGLIdleListener(task);
    }

    private static class NotifyTask implements GLRoot.OnGLIdleListener {

        @IntDef({TYPE_DATA_CHANGED, NotifyTask.TYPE_WAIT, TYPE_PERCENT, TYPE_SUCCEED, TYPE_FAILED, TYPE_OVERLAY_CHANGED})
        @Retention(RetentionPolicy.SOURCE)
        public @interface Type {
        }

        public static final int TYPE_DATA_CHANGED = 0;
        public static final int TYPE_WAIT = 1;
        public static final int TYPE_PERCENT = 2;
        public static final int TYPE_SUCCEED = 3;
        public static final int TYPE_FAILED = 4;
        public static final int TYPE_OVERLAY_CHANGED = 5;

        private final Listener mListener;
        private final ConcurrentPool<NotifyTask> mPool;

        @Type
        private int mType;
        private int mIndex;
        private float mPercent;
        private ImageWrapper mImage;
        private String mError;

        public NotifyTask(Listener listener, ConcurrentPool<NotifyTask> pool) {
            mListener = listener;
            mPool = pool;
        }

        public void setData(@Type int type, int index, float percent, ImageWrapper image, String error) {
            mType = type;
            mIndex = index;
            mPercent = percent;
            mImage = image;
            mError = error;
        }

        @Override
        public boolean onGLIdle(GLCanvas canvas, boolean renderRequested) {
            try {
                switch (mType) {
                    case TYPE_DATA_CHANGED:
                        if (mIndex < 0) {
                            mListener.onDataChanged();
                        } else {
                            mListener.onDataChanged(mIndex);
                        }
                        break;
                    case TYPE_WAIT:
                        mListener.onPageWait(mIndex);
                        break;
                    case TYPE_PERCENT:
                        mListener.onPagePercent(mIndex, mPercent);
                        break;
                    case TYPE_SUCCEED:
                        mListener.onPageSucceed(mIndex, mImage);
                        break;
                    case TYPE_FAILED:
                        mListener.onPageFailed(mIndex, mError);
                        break;
                    case TYPE_OVERLAY_CHANGED:
                        mListener.onPageOverlayChanged(mIndex);
                        break;
                }
                return false;
            } finally {
                if (mImage != null) mImage.release();
                mImage = null;
                mError = null;
                mPool.push(this);
            }
        }
    }

    private static class ImageCache extends LruCache<Integer, ImageWrapper> {

        private static final long MAX_CACHE_SIZE = 128 * 1024 * 1024;
        private static final long MIN_CACHE_SIZE = 32 * 1024 * 1024;

        public ImageCache() {
            super((int) MathUtils.clamp(OSUtils.getTotalMemory() / 16, MIN_CACHE_SIZE, MAX_CACHE_SIZE));
        }

        public ImageCache(int bytes) { super(bytes); }

        public synchronized ImageWrapper getLive(Integer key) {
            ImageWrapper image = get(key);
            if (image != null && image.isImageRecycled()) {
                // Never feed a recycled cache entry back into the GL success callback.
                remove(key);
                return null;
            }
            return image;
        }

        public void add(Integer key, ImageWrapper value) {
            // LruCache evicts every entry, the new one included, for an entry above maxSize.
            if (!value.getAnimated() && (long) value.getWidth() * value.getHeight() <= maxSize() / 4 && value.obtain()) {
                put(key, value);
            }
//            if (value.getFormat() != Image1.FORMAT_GIF && value.getFormat() == Image1.FORMAT_WEBP && value.obtain()) {
//                put(key, value);
//            }
        }

        @Override
        protected int sizeOf(Integer key, ImageWrapper value) {
            int size = value.getWidth() * value.getHeight() * 4;
//            if (value.getFormat() == Image1.FORMAT_GIF || value.getFormat() == Image1.FORMAT_WEBP) {
//                size *= 5;
//            }
//            return size;
            return value.getWidth() * value.getHeight() * 4;
        }

        @Override
        protected void entryRemoved(boolean evicted, Integer key, ImageWrapper oldValue, ImageWrapper newValue) {
            if (oldValue != null) {
                oldValue.release();
            }
        }
    }

    public interface Listener {

        void onDataChanged();

        default void onDataChanged(int[] newPositions) { onDataChanged(); }

        void onPageWait(int index);

        void onPagePercent(int index, float percent);

        void onPageSucceed(int index, ImageWrapper image);

        void onPageFailed(int index, String error);

        void onDataChanged(int index);

        default void onPageOverlayChanged(int index) { onDataChanged(index); }
    }
}
