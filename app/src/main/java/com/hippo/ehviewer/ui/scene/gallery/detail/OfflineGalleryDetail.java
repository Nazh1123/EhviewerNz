package com.hippo.ehviewer.ui.scene.gallery.detail;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hippo.ehviewer.client.data.GalleryDetail;
import com.hippo.ehviewer.client.data.GalleryInfo;
import com.hippo.ehviewer.client.data.GalleryPreview;
import com.hippo.ehviewer.client.data.GalleryTagGroup;
import com.hippo.ehviewer.dao.DownloadInfo;
import com.hippo.ehviewer.dao.GalleryTags;
import com.hippo.ehviewer.gallery.GalleryProvider2;
import com.hippo.ehviewer.gallery.ImportedGalleryProgress;
import com.hippo.ehviewer.gallery.LocalFolderCoverStore;
import com.hippo.ehviewer.gallery.LocalFolderGalleryScanner;
import com.hippo.ehviewer.gallery.LocalFolderGallerySource;
import com.hippo.ehviewer.gallery.LocalGalleryKind;
import com.hippo.ehviewer.spider.SpiderDen;
import com.hippo.ehviewer.spider.SpiderInfo;
import com.hippo.ehviewer.spider.SpiderQueen;
import com.hippo.unifile.UniFile;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** A local snapshot. It is never added to the online GalleryDetail cache or saved over a download. */
public final class OfflineGalleryDetail {
    final GalleryDetail info;
    final UniFile directory;
    final UniFile cover;
    final ArrayList<GalleryPreview> previews;
    final int startPage;
    final long imageBytes;
    /** Non-null for galleries imported from local storage; such pages never offer previews. */
    @Nullable final LocalGalleryKind localKind;
    /** The imported folder's tree, the archive, or the album's download directory. */
    @Nullable final Uri sourceUri;
    @Nullable final String sourceRelativePath;
    /** Whether the reader can open the source now (permission kept, files still present). */
    final boolean sourceAvailable;
    @Nullable final UniFile firstImage;
    final long importTime;

    private OfflineGalleryDetail(GalleryDetail info, UniFile directory, UniFile cover,
                                 ArrayList<GalleryPreview> previews, int startPage, long imageBytes) {
        this(info, directory, cover, previews, startPage, imageBytes, null, null, null,
                !previews.isEmpty(), previews.isEmpty() ? null : previews.get(0).getLocalFile(), 0);
    }

    private OfflineGalleryDetail(GalleryDetail info, UniFile directory, UniFile cover,
                                 ArrayList<GalleryPreview> previews, int startPage, long imageBytes,
                                 @Nullable LocalGalleryKind localKind, @Nullable Uri sourceUri,
                                 @Nullable String sourceRelativePath, boolean sourceAvailable,
                                 @Nullable UniFile firstImage, long importTime) {
        this.info = info;
        this.directory = directory;
        this.cover = cover;
        this.previews = previews;
        this.startPage = startPage;
        this.imageBytes = imageBytes;
        this.localKind = localKind;
        this.sourceUri = sourceUri;
        this.sourceRelativePath = sourceRelativePath;
        this.sourceAvailable = sourceAvailable;
        this.firstImage = firstImage;
        this.importTime = importTime;
    }

    boolean isLocalGallery() { return localKind != null; }

    /**
     * Reads an imported gallery without enumerating it for previews. Folders are scanned once,
     * with the reader's own limits, for their size and first image; archives are only checked.
     */
    @NonNull
    static OfflineGalleryDetail readLocal(@NonNull Context context, @NonNull DownloadInfo download,
                                          @NonNull LocalGalleryKind kind, @Nullable GalleryTags savedTags) {
        OfflineGalleryDetail local = readLocalSource(context, download, kind, savedTags);
        // Imports store a fixed marker ("Local Folder", ...), not a website user: searches that
        // fall back to the uploader must not use it.
        local.info.uploader = null;
        return local;
    }

    @NonNull
    private static OfflineGalleryDetail readLocalSource(@NonNull Context context, @NonNull DownloadInfo download,
                                                        @NonNull LocalGalleryKind kind, @Nullable GalleryTags savedTags) {
        int knownPages = Math.max(0, Math.max(download.pages, download.total));
        switch (kind) {
            case ALBUM: {
                UniFile directory = null;
                try {
                    directory = SpiderDen.getExistingGalleryDownloadDir(download);
                } catch (RuntimeException ignored) {
                    // Reported as an unavailable source below.
                }
                GalleryInfo source = LocalGallerySummary.copy(download);
                source.pages = knownPages;
                OfflineGalleryDetail album = read(source, savedTags, directory);
                GalleryDetail info = album != null ? album.info : baseInfo(source, savedTags);
                if (info.pages <= 0) info.pages = knownPages;
                ArrayList<GalleryPreview> previews = album != null ? album.previews : new ArrayList<>();
                return new OfflineGalleryDetail(info, directory, album != null ? album.cover : null,
                        previews, album != null ? album.startPage : 0,
                        album != null ? album.imageBytes : 0, kind,
                        directory != null ? directory.getUri() : null, null, !previews.isEmpty(),
                        previews.isEmpty() ? null : previews.get(0).getLocalFile(), download.time);
            }
            case FOLDER: {
                GalleryDetail info = baseInfo(download, savedTags);
                LocalFolderGallerySource source = LocalFolderGallerySource.parse(download.archiveUri);
                List<LocalFolderGalleryScanner.ImageEntry> images = new ArrayList<>();
                if (source != null) {
                    try {
                        images = LocalFolderGalleryScanner.scan(context, source).images;
                    } catch (LocalFolderGalleryScanner.ScanException | RuntimeException ignored) {
                        // Moved, deleted or no longer authorized: show the saved information.
                    }
                }
                long bytes = 0;
                for (LocalFolderGalleryScanner.ImageEntry image : images) bytes += Math.max(0, image.size);
                UniFile firstImage = images.isEmpty() ? null : toUniFile(context, images.get(0).uri);
                File storedCover = LocalFolderCoverStore.find(context, download.gid);
                UniFile cover = storedCover != null ? UniFile.fromFile(storedCover) : firstImage;
                info.pages = images.isEmpty() ? knownPages : images.size();
                return new OfflineGalleryDetail(info, null, cover, new ArrayList<>(),
                        importedStartPage(context, download.gid, info.pages), bytes, kind,
                        source != null ? source.getTreeUri() : null,
                        source != null ? source.relativePath : null, !images.isEmpty(),
                        firstImage, download.time);
            }
            case ARCHIVE:
            default: {
                GalleryDetail info = baseInfo(download, savedTags);
                Uri uri = Uri.parse(download.archiveUri);
                long bytes = 0;
                boolean available = false;
                try {
                    UniFile file = UniFile.fromUri(context, uri);
                    available = file != null && file.isFile();
                    if (available) bytes = Math.max(0, file.length());
                } catch (RuntimeException ignored) {
                    // A lost grant throws SecurityException; the page still shows saved data.
                }
                ImportedGalleryProgress.Entry progress = ImportedGalleryProgress.get(context, download.gid);
                info.pages = progress != null && progress.pages > 0 ? progress.pages : knownPages;
                return new OfflineGalleryDetail(info, null, null, new ArrayList<>(),
                        importedStartPage(context, download.gid, info.pages), bytes, kind, uri,
                        null, available, null, download.time);
            }
        }
    }

    private static int importedStartPage(Context context, long gid, int pages) {
        int page = ImportedGalleryProgress.getStartPage(context, gid);
        return pages > 0 ? Math.max(0, Math.min(page, pages - 1)) : 0;
    }

    @Nullable
    private static UniFile toUniFile(Context context, Uri uri) {
        if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
            return UniFile.fromFile(new File(uri.getPath()));
        }
        return UniFile.fromUri(context, uri);
    }

    private static GalleryDetail baseInfo(GalleryInfo source, @Nullable GalleryTags savedTags) {
        GalleryDetail info = new GalleryDetail();
        info.gid = source.gid;
        info.token = source.token;
        info.title = source.title;
        info.titleJpn = source.titleJpn;
        info.thumb = source.thumb;
        info.category = source.category;
        info.uploader = source.uploader;
        info.posted = source.posted;
        info.rating = source.rating;
        info.firstGid = source.firstGid;
        info.simpleLanguage = source.simpleLanguage;
        info.simpleTags = source.simpleTags;
        info.tags = tags(savedTags, source.simpleTags);
        info.generateSLang();
        info.language = language(info.tags, info.simpleLanguage);
        return info;
    }

    @Nullable
    static OfflineGalleryDetail read(GalleryInfo source, GalleryTags savedTags, UniFile directory) {
        GalleryDetail info = baseInfo(source, savedTags);

        SpiderInfo spider = directory == null ? null
                : SpiderInfo.readHeader(directory.findFile(SpiderQueen.SPIDER_INFO_FILENAME));
        boolean validSpider = spider != null && spider.gid == source.gid
                && java.util.Objects.equals(spider.token, source.token);
        int startPage = validSpider ? Math.max(0, Math.min(spider.startPage, spider.pages - 1)) : 0;
        ArrayList<GalleryPreview> previews = readPreviews(directory);
        info.pages = validSpider ? spider.pages : Math.max(0, source.pages);
        UniFile cover = directory == null ? null : directory.findFile(".thumb");
        if (cover != null && (!cover.isFile() || cover.length() <= 0)) cover = null;
        if (cover == null && !previews.isEmpty()) {
            cover = previews.get(0).getLocalFile();
        }
        long bytes = 0;
        for (GalleryPreview preview : previews) bytes += Math.max(0, preview.getLocalFile().length());
        if (isEmpty(info.title) && isEmpty(info.titleJpn) && isEmpty(info.uploader)
                && isEmpty(info.posted) && isEmpty(info.thumb) && info.tags.length == 0
                && previews.isEmpty() && !validSpider) return null;
        return new OfflineGalleryDetail(info, directory, cover, previews, startPage, bytes);
    }

    /** Download filenames are one-based page numbers. Preserve gaps in incomplete downloads. */
    public static ArrayList<GalleryPreview> readPreviews(@Nullable UniFile directory) {
        TreeMap<Integer, UniFile> files = new TreeMap<>();
        UniFile[] children = directory == null ? null : directory.listFiles();
        if (children != null) for (UniFile file : children) {
            String name = file.getName();
            int page = pageIndex(name);
            if (page >= 0 && file.isFile() && file.length() > 0) files.putIfAbsent(page, file);
        }
        ArrayList<GalleryPreview> previews = new ArrayList<>(files.size());
        for (Map.Entry<Integer, UniFile> entry : files.entrySet()) {
            previews.add(GalleryPreview.fromLocalFile(entry.getKey(), entry.getValue()));
        }
        return previews;
    }

    static int pageIndex(@Nullable String name) {
        if (name == null) return -1;
        int dot = name.lastIndexOf('.');
        if (dot <= 0) return -1;
        String extension = name.substring(dot).toLowerCase(Locale.ROOT);
        boolean supported = false;
        for (String candidate : GalleryProvider2.SUPPORT_IMAGE_EXTENSIONS) {
            if (candidate.equals(extension)) supported = true;
        }
        if (!supported) return -1;
        String number = name.substring(0, dot);
        if (!number.matches("[0-9]+")) return -1;
        try {
            int page = Integer.parseInt(number);
            return page > 0 && page <= 100_000 ? page - 1 : -1;
        } catch (NumberFormatException ignored) { return -1; }
    }

    static GalleryTagGroup[] tags(@Nullable GalleryTags saved, @Nullable String[] simpleTags) {
        // Match current gallery HTML row order (the online parser preserves that order).
        // Legacy misc/rows namespaces follow the current site namespaces.
        String[] names = {"reclass", "language", "parody", "character", "group", "artist",
                "cosplayer", "female", "male", "mixed", "location", "other", "misc", "rows"};
        LinkedHashMap<String, List<String>> groups = new LinkedHashMap<>();
        if (saved != null) {
            String[] values = {saved.reclass, saved.language, saved.parody, saved.character,
                    saved.group, saved.artist, saved.cosplayer, saved.female, saved.male,
                    saved.mixed, saved.location, saved.other, saved.misc, saved.rows};
            for (int i = 0; i < names.length; i++) {
                if (!isEmpty(values[i])) for (String tag : values[i].split(",")) addTag(groups, names[i], tag);
            }
        }
        if (simpleTags != null) for (String tag : simpleTags) {
            if (tag == null) continue;
            int colon = tag.indexOf(':');
            addTag(groups, colon > 0 ? tag.substring(0, colon) : "misc",
                    colon >= 0 ? tag.substring(colon + 1) : tag);
        }
        // Order namespaces after merging both sources, preserving tag order within each row.
        LinkedHashMap<String, List<String>> orderedGroups = new LinkedHashMap<>();
        for (String name : names) {
            if (groups.containsKey(name)) orderedGroups.put(name, groups.get(name));
        }
        // Unknown namespaces follow known rows in their original order.
        orderedGroups.putAll(groups);
        ArrayList<GalleryTagGroup> result = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : orderedGroups.entrySet()) {
            GalleryTagGroup group = new GalleryTagGroup();
            group.groupName = entry.getKey();
            for (String tag : entry.getValue()) group.addTag(tag);
            result.add(group);
        }
        return result.toArray(new GalleryTagGroup[0]);
    }

    private static void addTag(Map<String, List<String>> groups, String namespace, String tag) {
        tag = tag.trim();
        if (tag.isEmpty()) return;
        List<String> values = groups.computeIfAbsent(namespace, key -> new ArrayList<>());
        if (!values.contains(tag)) values.add(tag);
    }

    /**
     * The language as the website's information row shows it ("Chinese"), not the raw tags
     * ("chinese, translated"): translated and rewrite are only markers next to the name there.
     */
    static String language(GalleryTagGroup[] groups, String fallback) {
        for (GalleryTagGroup group : groups) if ("language".equals(group.groupName)) {
            for (int i = 0; i < group.size(); i++) {
                String tag = group.getTagAt(i).trim();
                if (!tag.isEmpty() && !"translated".equalsIgnoreCase(tag)
                        && !"rewrite".equalsIgnoreCase(tag)) {
                    return capitalizeWords(tag);
                }
            }
        }
        // Same as the pending header: galleries without a language tag are Japanese.
        if (isEmpty(fallback)) return "Japanese";
        Locale locale = Locale.forLanguageTag(fallback.trim().toLowerCase(Locale.ROOT));
        String name = locale.getDisplayLanguage(Locale.ENGLISH);
        return isEmpty(name) ? "Japanese" : name;
    }

    private static String capitalizeWords(String value) {
        StringBuilder result = new StringBuilder(value.length());
        boolean start = true;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            result.append(start ? Character.toUpperCase(c) : c);
            start = c == ' ' || c == '-';
        }
        return result.toString();
    }

    private static boolean isEmpty(String value) { return value == null || value.trim().isEmpty(); }
}
