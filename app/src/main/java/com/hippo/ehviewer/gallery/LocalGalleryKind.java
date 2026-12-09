package com.hippo.ehviewer.gallery;

import androidx.annotation.Nullable;

import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.ui.scene.download.part.DownloadAlbumImporter;

/**
 * Galleries imported from local storage. They are identified by their source, never by gid:
 * a single imported archive uses a timestamp, which looks like a positive E-Hentai gid.
 */
public enum LocalGalleryKind {
    FOLDER,
    ARCHIVE,
    ALBUM;

    @Nullable
    public static LocalGalleryKind of(@Nullable GalleryInfo info) {
        return info instanceof DownloadInfo download ? of(download.archiveUri) : null;
    }

    @Nullable
    public static LocalGalleryKind of(@Nullable String archiveUri) {
        if (archiveUri == null) return null;
        if (LocalFolderGallerySource.isLocalFolderGallery(archiveUri)) return FOLDER;
        if (archiveUri.startsWith(DownloadAlbumImporter.URI_PREFIX)) return ALBUM;
        if (archiveUri.startsWith("content://")) return ARCHIVE;
        return null;
    }
}
