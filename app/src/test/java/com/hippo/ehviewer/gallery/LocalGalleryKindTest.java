package com.hippo.ehviewer.gallery;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.dao.DownloadInfo;

import org.junit.Test;

public class LocalGalleryKindTest {
    private static DownloadInfo download(long gid, String archiveUri) {
        DownloadInfo info = new DownloadInfo();
        info.gid = gid;
        info.archiveUri = archiveUri;
        return info;
    }

    @Test public void identifiesImportsBySourceNotGid() {
        String folder = LocalFolderGallerySource.create("content://tree/primary%3AComics", "Vol 1").encode();
        assertEquals(LocalGalleryKind.FOLDER, LocalGalleryKind.of(download(-42, folder)));
        // A single imported archive uses a timestamp, which looks like a website gid.
        assertEquals(LocalGalleryKind.ARCHIVE,
                LocalGalleryKind.of(download(1_700_000_000_000L, "content://provider/document/a.zip")));
        assertEquals(LocalGalleryKind.ALBUM,
                LocalGalleryKind.of(download(1_700_000_000_000L, "local-album:content://tree/x")));
    }

    @Test public void websiteGalleriesAreNotLocal() {
        assertNull(LocalGalleryKind.of(download(123, null)));
        assertNull(LocalGalleryKind.of(download(123, "https://example.invalid/archive.zip")));
        GalleryInfo plain = new GalleryInfo();
        plain.gid = -1;
        assertNull(LocalGalleryKind.of(plain));
        assertNull(LocalGalleryKind.of((GalleryInfo) null));
    }
}
