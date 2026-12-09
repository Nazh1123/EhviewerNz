package com.hippo.ehviewer.ui;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hippo.ehviewer.Analytics;
import com.hippo.ehviewer.R;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.gallery.LocalFolderGallerySource;
import com.hippo.ehviewer.gallery.ReadingHistory;

import java.io.InputStream;

/** Builds the reader intent for a download, shared by the download list and the detail page. */
public final class LocalGalleryLauncher {
    private LocalGalleryLauncher() {}

    /** Returns null after telling the user why an imported archive cannot be opened. */
    @Nullable
    public static Intent createReadIntent(@NonNull Context context, @NonNull DownloadInfo info,
                                          @NonNull String historySource) {
        Intent intent = new Intent(context, GalleryActivity.class);
        intent.putExtra(ReadingHistory.KEY_SOURCE, historySource);
        LocalFolderGallerySource folderSource = LocalFolderGallerySource.parse(info.archiveUri);
        if (folderSource != null) {
            intent.setAction(GalleryActivity.ACTION_LOCAL_FOLDER);
            intent.putExtra(GalleryActivity.KEY_FILENAME, folderSource.encode());
            intent.putExtra(GalleryActivity.KEY_GALLERY_INFO, info);
        } else if (info.archiveUri != null && info.archiveUri.startsWith("content://")) {
            Uri archiveUri = Uri.parse(info.archiveUri);
            if (!ensureArchiveAccess(context, archiveUri)) return null;
            intent.setAction(Intent.ACTION_VIEW);
            intent.setData(archiveUri);
            intent.putExtra(GalleryActivity.KEY_GALLERY_INFO, info);
        } else {
            intent.setAction(GalleryActivity.ACTION_EH);
            intent.putExtra(GalleryActivity.KEY_GALLERY_INFO, info);
        }
        return intent;
    }

    private static boolean ensureArchiveAccess(Context context, Uri archiveUri) {
        try (InputStream stream = context.getContentResolver().openInputStream(archiveUri)) {
            if (stream == null) {
                Toast.makeText(context, R.string.archive_not_accessible, Toast.LENGTH_SHORT).show();
                return false;
            }
            return true;
        } catch (SecurityException e) {
            try {
                context.getContentResolver().takePersistableUriPermission(archiveUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
                return true;
            } catch (Exception ex) {
                Toast.makeText(context, R.string.archive_permission_lost, Toast.LENGTH_LONG).show();
                Analytics.recordException(ex);
                return false;
            }
        } catch (Exception e) {
            Toast.makeText(context, R.string.archive_not_accessible, Toast.LENGTH_SHORT).show();
            return false;
        }
    }
}
