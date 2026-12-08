package com.hippo.ehviewer.client;

import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.dao.Filter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Pattern;
import okhttp3.Cookie;
import okhttp3.HttpUrl;

/** Invalidate reuse when account, site or effective local configuration changes. */
public final class SubscriptionSearchContext {
    private static final Pattern SEARCH_CONFIG = Pattern.compile("(?:cats|xns|xl)_.*");
    private static final char[] HEX = "0123456789abcdef".toCharArray();
    // The key is recomputed on every check page and sidebar refresh, but its inputs rarely change.
    // Reusing the digest when the collected inputs are equal keeps the result exact without having
    // to observe every setting, cookie and filter mutation.
    private static List<String> sLastParts;
    private static String sLastKey;

    private SubscriptionSearchContext() {}

    public static String key() {
        List<String> parts = parts();
        synchronized (SubscriptionSearchContext.class) {
            if (parts.equals(sLastParts)) return sLastKey;
        }
        String key = digest(parts);
        synchronized (SubscriptionSearchContext.class) {
            sLastParts = parts;
            sLastKey = key;
        }
        return key;
    }

    private static List<String> parts() {
        List<String> parts = new ArrayList<>();
        parts.add(EhUrl.getHost());
        // Homepage scanning was removed; the constant keeps existing checkpoint scopes valid.
        parts.add("homepage-scan:false");
        parts.add(searchConfig(Settings.getEhConfig().uconfig()));
        parts.add("default-rating:" + Settings.getPersistentMinRatingHundredths());
        parts.add("precise-rating:" + Settings.getEnablePreciseRatingFilter());
        for (Cookie cookie : EhApplication.getEhCookieStore(EhApplication.getInstance())
                .loadForRequest(HttpUrl.parse(EhUrl.getHost()))) {
            // Session/challenge cookies can rotate in an ordinary search response. Only
            // account identity and search preferences define the reusable result scope.
            String name = cookie.name();
            if (EhCookieStore.KEY_IPD_MEMBER_ID.equals(name)
                    || EhCookieStore.KEY_IPD_PASS_HASH.equals(name)
                    || EhCookieStore.KEY_IGNEOUS.equals(name)
                    || EhConfig.KEY_UCONFIG.equals(name)
                    || EhConfig.KEY_CONTENT_WARNING.equals(name)
                    || "sp".equals(name)) {
                parts.add(name + "=" + (EhConfig.KEY_UCONFIG.equals(name)
                        ? searchConfig(cookie.value()) : cookie.value()));
            }
        }
        EhFilter filters = EhFilter.getInstance();
        synchronized (filters) {
            for (List<Filter> group : Arrays.asList(filters.getTitleFilterList(), filters.getUploaderFilterList(),
                    filters.getTagFilterList(), filters.getTagNamespaceFilterList())) {
                for (Filter filter : group) parts.add(filter.mode + ":" + filter.enable + ":" + filter.text);
            }
        }
        Collections.sort(parts);
        return parts;
    }

    private static String digest(List<String> parts) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            for (String part : parts) {
                byte[] bytes = part.getBytes(StandardCharsets.UTF_8);
                hash.update(Integer.toString(bytes.length).getBytes(StandardCharsets.UTF_8));
                hash.update((byte) ':'); hash.update(bytes);
            }
            byte[] digest = hash.digest();
            char[] result = new char[digest.length * 2];
            for (int i = 0; i < digest.length; i++) {
                result[i * 2] = HEX[(digest[i] >> 4) & 15];
                result[i * 2 + 1] = HEX[digest[i] & 15];
            }
            return new String(result);
        } catch (Exception error) { throw new IllegalStateException(error); }
    }

    private static String searchConfig(String config) {
        List<String> parts = new ArrayList<>();
        for (String part : config.split("-")) {
            if (SEARCH_CONFIG.matcher(part).matches()) parts.add(part);
        }
        Collections.sort(parts);
        return String.join("-", parts);
    }

    public static String cacheKey() {
        return key() + ":display:" + Settings.getEhConfig().uconfig()
                + ":" + Settings.getShowGalleryPages() + ":"
                + (Settings.isThumbnailInfoBarEffective() && Settings.getShowThumbnailInfoDetails());
    }
}
