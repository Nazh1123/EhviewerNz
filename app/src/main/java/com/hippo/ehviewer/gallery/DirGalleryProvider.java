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

package com.hippo.ehviewer.gallery;

import android.content.Context;
import android.graphics.drawable.BitmapDrawable;
import android.os.Process;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.hippo.ehviewer.GetText;
import com.hippo.ehviewer.R;
import com.hippo.lib.glgallery.GalleryPageView;
import com.hippo.lib.image.Image;
//import com.hippo.lib.image.Image1;
import com.hippo.unifile.FilenameFilter;
import com.hippo.unifile.UniFile;
import com.hippo.util.NaturalComparator;
import com.hippo.lib.yorozuya.FileUtils;
import com.hippo.lib.yorozuya.IOUtils;
import com.hippo.lib.yorozuya.StringUtils;
import com.hippo.lib.yorozuya.thread.PriorityThread;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Stack;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class DirGalleryProvider extends GalleryProvider2 implements Runnable {

    private static final String TAG = DirGalleryProvider.class.getSimpleName();
    private static final AtomicInteger sIdGenerator = new AtomicInteger();

    @Nullable
    private final UniFile mDir;
    @Nullable
    private final String mInitialFilename;
    private final boolean mResumeFilename;
    private final Stack<Integer> mRequests = new Stack<>();
    private final AtomicInteger mDecodingIndex = new AtomicInteger(GalleryPageView.INVALID_INDEX);
    private final AtomicReference<UniFile[]> mFileList = new AtomicReference<>();
    @Nullable
    private Thread mBgThread;
    private volatile int mSize = STATE_WAIT;
    private volatile int mStartPage;
    private String mError;

    public DirGalleryProvider(@NonNull UniFile dir) {
        this(dir, null);
    }

    public DirGalleryProvider(@NonNull UniFile dir, @Nullable String initialFilename) {
        this(dir, initialFilename, false);
    }

    public DirGalleryProvider(@NonNull UniFile dir, @Nullable String initialFilename,
            boolean resumeFilename) {
        mDir = dir;
        mInitialFilename = initialFilename;
        mResumeFilename = resumeFilename;
    }

    /** Subclasses can resolve their local directory and selection on the decoder thread. */
    protected DirGalleryProvider() {
        mDir = null;
        mInitialFilename = null;
        mResumeFilename = false;
    }

    @Nullable
    protected UniFile[] loadImageFiles() {
        return mDir != null ? listAndSortImageFiles(mDir) : null;
    }

    /** Changing local subsets can opt into a cheap revision check on the decoder thread. */
    protected long imageFilesVersion() { return 0L; }

    /** Fixed subsets keep a slot for pages whose local file has not arrived yet. */
    protected boolean hasFixedPagePositions() { return false; }
    protected boolean hasSamePageSelection() { return true; }
    protected boolean hasImageContentChanges() { return false; }
    protected boolean hasChangedImageFile(int index, UniFile previous, UniFile current) {
        return !sameFile(previous, current);
    }
    @Nullable protected UniFile resolveMissingSource(int index) { return null; }
    protected void onMissingFile(int index) { notifyPageWait(index); }

    @Override
    public GalleryProvider2 createTranslationProvider(Context context) {
        return mDir != null ? new DirGalleryProvider(mDir) : null;
    }

    @Override
    public String getTranslationIdentity() { return mDir != null ? "dir:" + mDir.getUri() : null; }

    @Override
    public UniFile getTranslationDirectory() { return mDir; }

    @Override
    public int getStartPage() {
        return mStartPage;
    }

    @Override
    public void start() {
        super.start();

        mBgThread = new PriorityThread(this, TAG + '-' + sIdGenerator.incrementAndGet(),
                Process.THREAD_PRIORITY_BACKGROUND);
        mBgThread.start();
    }

    @Override
    public void stop() {
        super.stop();

        if (mBgThread != null) {
            mBgThread.interrupt();
            mBgThread = null;
        }
    }

    @Override
    public int size() {
        return mSize;
    }

    @Override public UniFile getPreviewFile(int index) {
        UniFile[] files = mFileList.get();
        return files != null && index >= 0 && index < files.length ? files[index] : null;
    }

    @Override public int getPreviewConcurrency() { return 4; }

    @Override
    protected void onRequest(int index) {
        synchronized (mRequests) {
            if (!mRequests.contains(index) && index != mDecodingIndex.get()) {
                mRequests.add(index);
                mRequests.notify();
            }
        }
        notifyPageWait(index);
    }

    @Override
    protected void onForceRequest(int index) {
        onRequest(index);
    }

    @Override
    public void onCancelRequest(int index) {
        synchronized (mRequests) {
            mRequests.remove(Integer.valueOf(index));
        }
    }

    @Override
    public String getError() {
        return mError;
    }

    @NonNull
    @Override
    public String getImageFilename(int index) {
        String name = getFilename(index);
        if (name == null) {
            return Integer.toString(index);
        }
        String extension = FileUtils.getExtensionFromFilename(name);
        return extension == null ? name : name.substring(0, name.length() - extension.length() - 1);
    }

    @Nullable
    public String getFilename(int index) {
        UniFile[] fileList = mFileList.get();
        if (fileList == null || index < 0 || index >= fileList.length) {
            return null;
        }
        return fileList[index] != null ? fileList[index].getName() : null;
    }

    public int findPageAtOrBeforeFilename(@Nullable String filename) {
        UniFile[] fileList = mFileList.get();
        if (fileList == null) {
            return -1;
        }
        return findPageAtOrBeforeFilename(fileList, filename);
    }

    static int findPageAtOrBeforeFilename(
            @NonNull UniFile[] fileList, @Nullable String filename) {
        if (filename == null) {
            return -1;
        }
        int previousPage = -1;
        for (int i = 0; i < fileList.length; i++) {
            int comparison = filenameComparator.compare(fileList[i].getName(), filename);
            if (comparison == 0) {
                return i;
            }
            if (comparison > 0) {
                break;
            }
            previousPage = i;
        }
        return previousPage;
    }

    @Override
    public boolean save(int index, @NonNull UniFile file) {
        UniFile[] fileList = mFileList.get();
        if (null == fileList || index < 0 || index >= fileList.length) {
            return false;
        }
        UniFile source = fileList[index];
        if (source == null) source = resolveMissingSource(index);
        if (source == null) return false;
        if (source.getUri().equals(file.getUri())) return true;
        try (InputStream input = source.openInputStream();
             OutputStream output = file.openOutputStream(false)) {
            IOUtils.copy(input, output);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    @Nullable
    @Override
    public UniFile save(int index, @NonNull UniFile dir, @NonNull String filename) {
        SaveResult result = saveWithResult(index, dir, filename);
        return result != null ? result.file : null;
    }

    @Nullable
    @Override
    public SaveResult saveWithResult(int index, @NonNull UniFile dir, @NonNull String filename) {
        UniFile[] fileList = mFileList.get();
        if (null == fileList || index < 0 || index >= fileList.length) {
            return null;
        }

        UniFile src = fileList[index];
        if (src == null) return null;
        String extension = FileUtils.getExtensionFromFilename(getFilename(index));
        SaveResult destination = null;
        try (InputStream input = src.openInputStream()) {
            destination = prepareSaveDestination(dir,
                    extension != null ? filename + "." + extension : filename);
            if (destination == null) return null;
            if (src.getUri().equals(destination.file.getUri())) return destination.skipped();
            try (OutputStream output = destination.file.openOutputStream(false)) {
                IOUtils.copy(input, output);
            }
            return destination;
        } catch (IOException e) {
            if (destination != null) destination.deleteIfCreated();
            return null;
        } catch (RuntimeException e) {
            if (destination != null) destination.deleteIfCreated();
            throw e;
        }
    }

    @Override
    public void run() {
        // It may take a long time, so run it in new thread
        long filesVersion = imageFilesVersion();
        UniFile[] files = loadImageFiles();

        if (files == null) {
            mSize = STATE_ERROR;
            mError = GetText.getString(R.string.error_not_folder_path);

            // Notify to to show error
            notifyDataChanged();

            Log.i(TAG, "ImageDecoder end with error");
            return;
        }

        mStartPage = mResumeFilename
                ? Math.max(0, findPageAtOrBeforeFilename(files, mInitialFilename))
                : findStartPage(files, mInitialFilename);

        // Put file list
        mFileList.lazySet(files);

        // Set state normal and notify
        mSize = files.length;
        notifyDataChanged();

        while (!Thread.currentThread().isInterrupted()) {
            long version = imageFilesVersion();
            if (version != filesVersion) {
                filesVersion = version;
                UniFile[] updated = loadImageFiles();
                if (updated != null && (!sameFiles(files, updated) || !hasSamePageSelection() || hasImageContentChanges())) {
                    if (hasFixedPagePositions() && hasSamePageSelection() && files.length == updated.length) {
                        UniFile[] previous = files;
                        files = updated;
                        mFileList.set(files);
                        // Only replace changed slots. Existing textures, pending requests and the
                        // reader's page count stay intact as individual downloads complete.
                        for (int page = 0; page < files.length; page++) {
                            if (hasChangedImageFile(page, previous[page], files[page])) {
                                removeCache(page);
                                notifyDataChanged(page);
                            }
                        }
                    } else {
                        synchronized (mRequests) { mRequests.clear(); }
                        int[] newPositions = hasFixedPagePositions() ? null : mapFiles(files, updated);
                        boolean retainPages = newPositions != null && files.length > 0;
                        for (int page = 0; page < files.length; page++) {
                            if (newPositions == null || newPositions[page] != page) removeCache(page);
                            if (newPositions != null && newPositions[page] < 0) retainPages = false;
                        }
                        files = updated;
                        mFileList.set(files);
                        mSize = files.length;
                        if (retainPages) notifyDataChanged(newPositions);
                        else notifyDataChanged();
                    }
                }
            }
            int index;
            synchronized (mRequests) {
                if (mRequests.isEmpty()) {
                    try {
                        mRequests.wait(imageFilesVersion() == 0L ? 0L : 500L);
                    } catch (InterruptedException e) {
                        // Interrupted
                        break;
                    }
                    continue;
                }
                index = mRequests.pop();
                mDecodingIndex.lazySet(index);
            }

            // Check index valid
            if (index < 0 || index >= files.length) {
                mDecodingIndex.lazySet(GalleryPageView.INVALID_INDEX);
                notifyPageFailed(index, GetText.getString(R.string.error_out_of_range));
                continue;
            }

            if (files[index] == null) {
                mDecodingIndex.lazySet(GalleryPageView.INVALID_INDEX);
                onMissingFile(index);
                continue;
            }

            try {
                Image image = decodeImage(files[index], index);
                mDecodingIndex.lazySet(GalleryPageView.INVALID_INDEX);
                if (image != null) {
                    notifyPageSucceed(index, image);
                } else {
                    notifyPageFailed(index, GetText.getString(R.string.error_decoding_failed));
                }
            } catch (IOException | RuntimeException e) {
                mDecodingIndex.lazySet(GalleryPageView.INVALID_INDEX);
                notifyPageFailed(index, GetText.getString(R.string.error_reading_failed));
            }
            mDecodingIndex.lazySet(GalleryPageView.INVALID_INDEX);
        }

        // Clear file list
        mFileList.lazySet(null);

        Log.i(TAG, "ImageDecoder end");
    }

    private static boolean sameFiles(UniFile[] left, UniFile[] right) {
        if (left.length != right.length) return false;
        for (int i = 0; i < left.length; i++) if (!sameFile(left[i], right[i])) return false;
        return true;
    }

    private static boolean sameFile(UniFile left, UniFile right) {
        return left == right || (left != null && right != null && left.getUri().equals(right.getUri()));
    }

    static int[] mapFiles(UniFile[] previous, UniFile[] current) {
        java.util.Map<android.net.Uri, Integer> positions = new java.util.HashMap<>();
        for (int i = 0; i < current.length; i++) positions.put(current[i].getUri(), i);
        int[] result = new int[previous.length];
        for (int i = 0; i < previous.length; i++) {
            result[i] = positions.getOrDefault(previous[i].getUri(), GalleryPageView.INVALID_INDEX);
        }
        return result;
    }

    /** Some URI providers return pipes or generic streams instead of seekable files. */
    protected Image decodeImage(UniFile file, int index) throws IOException {
        try (InputStream input = file.openInputStream()) {
            if (input instanceof FileInputStream) {
                try {
                    Image image = Image.decode((FileInputStream) input, false, getAnimatedWebpDecodeMode(index));
                    if (image != null) return image;
                } catch (RuntimeException failure) {
                    if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException();
                }
            }
        }
        try (InputStream input = file.openInputStream()) {
            return Image.decode(BitmapDrawable.createFromStream(input, null), false);
        }
    }

    private static FilenameFilter imageFilter =
        (dir, name) -> StringUtils.endsWith(name.toLowerCase(), SUPPORT_IMAGE_EXTENSIONS);

    private static final NaturalComparator filenameComparator = new NaturalComparator();

    private static Comparator<UniFile> naturalComparator = new Comparator<UniFile>() {
        @Override
        public int compare(UniFile o1, UniFile o2) {
            return filenameComparator.compare(o1.getName(), o2.getName());
        }
    };

    @Nullable
    static UniFile[] listAndSortImageFiles(@NonNull UniFile dir) {
        UniFile[] files = dir.listFiles(imageFilter);
        if (files != null) {
            Arrays.sort(files, naturalComparator);
        }
        return files;
    }

    static int findStartPage(@NonNull UniFile[] files, @Nullable String initialFilename) {
        if (initialFilename != null) {
            for (int i = 0; i < files.length; i++) {
                if (initialFilename.equals(files[i].getName())) {
                    return i;
                }
            }
        }
        return 0;
    }
}
