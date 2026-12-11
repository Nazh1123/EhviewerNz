/*
 * Copyright 2019 Hippo Seven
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
import android.net.Uri;
import android.os.Process;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.hippo.ehviewer.Analytics;
import com.hippo.ehviewer.GetText;
import com.hippo.ehviewer.R;
import com.hippo.lib.glgallery.GalleryPageView;
import com.hippo.lib.image.Image;
//import com.hippo.lib.image.Image1;
import com.hippo.unifile.UniFile;
import com.hippo.lib.yorozuya.thread.PriorityThread;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Stack;
import java.util.concurrent.atomic.AtomicInteger;

public class ArchiveGalleryProvider extends GalleryProvider2 {

  private static final AtomicInteger sIdGenerator = new AtomicInteger();

  private final UniFile file;
  private final Context context;
  private final Uri uri;
  private final ArchivePageSource.Factory sourceFactory;
  private final Object saveLock = new Object();
  private ArchivePageSource saveSource;
  private volatile String[] pageNames = new String[0];
  private volatile boolean stopped;

  private Thread archiveThread;

  private volatile int size = STATE_WAIT;
  private String error;

  private final Stack<Integer> requests = new Stack<>();
  private final AtomicInteger workingIndex = new AtomicInteger(GalleryPageView.INVALID_INDEX);

  public ArchiveGalleryProvider(Context context, Uri uri) {
    this(context, uri, factory(context.getApplicationContext(), uri));
  }

  private static ArchivePageSource.Factory factory(Context context, Uri uri) {
    return () -> {
      UniFile archive = UniFile.fromUri(context, uri);
      if (archive == null) throw new IOException("Archive unavailable");
      return ArchivePageSource.open(archive);
    };
  }

  ArchiveGalleryProvider(Context context, Uri uri, ArchivePageSource.Factory factory) {
    this.context = context.getApplicationContext();
    this.uri = uri;
    sourceFactory = factory;
    file = UniFile.fromUri(context, uri);
  }

  public Uri getArchiveUri() { return uri; }

  @Override public UniFile getTranslationDirectory() {
    return ArchiveResultStorage.directory(context, uri, false);
  }

  @Override
  public GalleryProvider2 createTranslationProvider(Context context) {
    return new ArchiveGalleryProvider(context.getApplicationContext(), uri, sourceFactory);
  }

  @Override
  public String getTranslationIdentity() { return file != null ? "archive:" + file.getUri() : null; }

  @Override public String getResultSourceStamp(int index) {
    return "";
  }

  @Override public String getResultPageName(int index) {
    String[] names = pageNames;
    return index >= 0 && index < names.length ? names[index] : Integer.toString(index);
  }

  @Override public String getTranslationFilename(int index) {
    return withoutExtension(getResultPageName(index));
  }

  private static String withoutExtension(String name) {
    String extension = com.hippo.lib.yorozuya.FileUtils.getExtensionFromFilename(name);
    return extension == null ? name : name.substring(0, name.length() - extension.length() - 1);
  }

  @Override public ReaderPreviewSource createPreviewSource(Context context) {
    return new ReaderPreviewSource() {
      private ArchivePageSource source;
      @Override public ReaderPreviewBitmapCache.Result load(int index, int edge) throws IOException {
        if (file == null || index < 0) return null;
        String identity = file.getUri() + ":" + file.lastModified() + ":" + file.length() + ":" + index;
        ReaderPreviewBitmapCache.Result cached = ReaderPreviewBitmapCache.cached(context, identity, edge);
        if (cached != null) return cached;
        if (source == null) source = sourceFactory.open();
        if (index >= source.names().length) return null;
        java.io.File temporary = java.io.File.createTempFile("reader-preview-", ".image", context.getCacheDir());
        try {
          try (java.io.OutputStream output = cancellable(new java.io.FileOutputStream(temporary))) {
            source.extract(index, output);
          }
          return ReaderPreviewBitmapCache.load(context, identity, edge,
              Uri.fromFile(temporary), () -> new java.io.FileInputStream(temporary));
        } finally { temporary.delete(); }
      }
      @Override public void close() throws IOException { if (source != null) source.close(); }
    };
  }

  @Override
  public void start() {
    super.start();
    stopped = false;

    int id = sIdGenerator.incrementAndGet();

    archiveThread = new PriorityThread(
        new ArchiveTask(), "ArchiveTask" + '-' + id, Process.THREAD_PRIORITY_BACKGROUND);
    archiveThread.start();
  }

  @Override
  public void stop() {
    stopped = true;
    super.stop();

    if (archiveThread != null) {
      archiveThread.interrupt();
      archiveThread = null;
    }
    synchronized (saveLock) {
      if (saveSource != null) {
        try { saveSource.close(); } catch (IOException ignored) { }
        saveSource = null;
      }
    }
  }

  @Override
  public int size() {
    return size;
  }

  @Override
  protected void onRequest(int index) {
    synchronized (requests) {
      if (!requests.contains(index) && index != workingIndex.get()) {
        requests.add(index);
        requests.notify();
      }
    }
    notifyPageWait(index);
  }

  @Override
  protected void onForceRequest(int index) {
    onRequest(index);
  }

  @Override
  protected void onCancelRequest(int index) {
    synchronized (requests) {
      requests.remove(Integer.valueOf(index));
    }
  }

  @Override
  public String getError() {
    return error;
  }

  @NonNull
  @Override
  public String getImageFilename(int index) {
    String path = getResultPageName(index);
    return withoutExtension(path.substring(path.lastIndexOf('/') + 1));
  }

  private ArchivePageSource sourceForSave() throws IOException {
    if (stopped) throw new java.io.InterruptedIOException();
    if (saveSource == null) {
      saveSource = sourceFactory.open();
      pageNames = saveSource.names();
    }
    return saveSource;
  }

  private java.io.OutputStream cancellable(java.io.OutputStream output) {
    return new java.io.FilterOutputStream(output) {
      @Override public void write(int value) throws IOException {
        checkActive(); out.write(value);
      }
      @Override public void write(byte[] bytes, int offset, int count) throws IOException {
        checkActive(); out.write(bytes, offset, count);
      }
      private void checkActive() throws IOException {
        ArchiveGalleryProvider.this.checkActive();
      }
    };
  }

  @Override
  public boolean save(int index, @NonNull UniFile file) {
    synchronized (saveLock) {
      try {
        ArchivePageSource source = sourceForSave();
        if (index < 0 || index >= pageNames.length || file.getUri().equals(uri)) return false;
        try (java.io.OutputStream output = cancellable(file.openOutputStream(false))) {
          source.extract(index, output);
        }
        return true;
      } catch (IOException | RuntimeException failure) { return false; }
    }
  }

  @Nullable
  @Override
  public UniFile save(int index, @NonNull UniFile dir, @NonNull String filename) {
    SaveResult result = saveWithResult(index, dir, filename);
    return result == null ? null : result.file;
  }

  @Nullable
  @Override
  public SaveResult saveWithResult(int index, @NonNull UniFile dir, @NonNull String filename) {
    synchronized (saveLock) {
      SaveResult destination = null;
      try {
        ArchivePageSource source = sourceForSave();
        if (index < 0 || index >= pageNames.length) return null;
        String extension = com.hippo.lib.yorozuya.FileUtils.getExtensionFromFilename(pageNames[index]);
        destination = prepareSaveDestination(dir, extension == null ? filename : filename + "." + extension);
        if (destination == null || destination.file.getUri().equals(uri)) return null;
        try (java.io.OutputStream output = cancellable(destination.file.openOutputStream(false))) {
          source.extract(index, output);
        }
        return destination;
      } catch (IOException | RuntimeException failure) {
        if (destination != null) destination.deleteIfCreated();
        return null;
      }
    }
  }

  private class ArchiveTask implements Runnable {
    @Override public void run() {
      try (ArchivePageSource source = sourceFactory.open()) {
        pageNames = source.names();
        size = pageNames.length;
        notifyDataChanged();
        while (!stopped && !Thread.currentThread().isInterrupted()) {
          int index;
          synchronized (requests) {
            while (requests.isEmpty()) requests.wait();
            index = requests.pop();
            workingIndex.set(index);
          }
          try {
            if (index < 0 || index >= pageNames.length) {
              notifyPageFailed(index, GetText.getString(R.string.error_out_of_range));
              continue;
            }
            File page;
            try {
              page = extractPage(source, index);
            } catch (IOException failure) {
              if (!stopped) notifyPageFailed(index, GetText.getString(R.string.error_reading_failed));
              continue;
            }
            Image image = null;
            try {
              image = decodeFile(page, index);
            } catch (IOException | RuntimeException | OutOfMemoryError failure) {
              if (failure instanceof OutOfMemoryError) Analytics.recordException(failure);
            }
            // Done with this page: a request made from the result callback must be queued again.
            workingIndex.set(GalleryPageView.INVALID_INDEX);
            if (stopped) {
              if (image != null) image.recycle();
            } else if (image != null) {
              notifyPageSucceed(index, image);
            } else {
              notifyPageFailed(index, GetText.getString(R.string.error_decoding_failed));
            }
          } finally {
            workingIndex.set(GalleryPageView.INVALID_INDEX);
          }
        }
      } catch (InterruptedException ignored) {
        Thread.currentThread().interrupt();
      } catch (IOException | RuntimeException failure) {
        if (!stopped) {
          android.util.Log.w("ArchiveGalleryProvider", "Unable to read archive " + uri, failure);
          size = STATE_ERROR;
          error = GetText.getString(R.string.error_invalid_archive);
          notifyDataChanged();
        }
      }
    }
  }

  private void checkActive() throws IOException {
    if (stopped || Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException();
  }

  private File createPageFile() throws IOException {
    return File.createTempFile("archive-reader-", ".image", context.getCacheDir());
  }

  /** The caller decodes the returned file, which {@link #decodeFile} always removes. */
  private File extractPage(ArchivePageSource source, int index) throws IOException {
    File page = createPageFile();
    try {
      try (java.io.OutputStream output = cancellable(new FileOutputStream(page))) {
        source.extract(index, output);
      }
      checkActive();
      return page;
    } catch (IOException | RuntimeException failure) {
      page.delete();
      throw failure;
    }
  }

  /** Test entry: copies one archive entry into a page file and decodes it like the reader. */
  Image decodeImage(InputStream input, int index) throws IOException {
    checkActive();
    File page = createPageFile();
    try {
      try (java.io.OutputStream output = cancellable(new FileOutputStream(page))) {
        com.hippo.lib.yorozuya.IOUtils.copy(input, output);
      }
      checkActive();
    } catch (IOException | RuntimeException failure) {
      page.delete();
      throw failure;
    }
    return decodeFile(page, index);
  }

  /**
   * Pages are decoded from a seekable file, so the shared decoder can sample large pages to the
   * screen and play animations. The file is unlinked as soon as it is open: nothing is left in
   * the cache, even if the process dies, while an open descriptor still reads it.
   */
  private Image decodeFile(File page, int index) throws IOException {
    try (FileInputStream source = new FileInputStream(page)) {
      page.delete();
      checkActive();
      return Image.decode(source, false, getAnimatedWebpDecodeMode(index));
    } finally {
      // Platforms that cannot unlink an open file remove it here.
      page.delete();
    }
  }

}
