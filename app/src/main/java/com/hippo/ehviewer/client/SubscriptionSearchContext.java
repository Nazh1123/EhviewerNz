package com.hippo.ehviewer.client;

import androidx.annotation.Nullable;

import com.hippo.ehviewer.EhApplication;
import com.hippo.ehviewer.Settings;
import com.hippo.ehviewer.dao.Filter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Pattern;
import okhttp3.Cookie;
import okhttp3.HttpUrl;

/**
 * The search context has two layers. The durable scope (site and account identity) owns
 * update-check progress, unread and browsing state. The conditions (filters, search
 * settings and rating policy) only decide how one check interprets results: a change
 * rebases the timeline instead of discarding the progress.
 *
 * {@link #key()} is the full context, {@code scope + "|" + conditions}; equal keys still
 * mean "same account, site and effective configuration" for caches and stale-result guards.
 */
public final class SubscriptionSearchContext {
    private static final String SCOPE_PREFIX = "s2-";
    private static final char SEPARATOR = '|';
    private static final Pattern SEARCH_CONFIG = Pattern.compile("(?:cats|xns|xl)_.*");
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private record Parts(List<String> legacy, List<String> scope, List<String> conditions) { }
    private record Keys(String legacy, String scope, String conditions) {
        String full() { return scope + SEPARATOR + conditions; }
    }

    // The key is recomputed on every check page and sidebar refresh, but its inputs rarely change.
    // Reusing the digests when the collected inputs are equal keeps the result exact without having
    // to observe every setting, cookie and filter mutation.
    private static List<String> sLastParts;
    private static Keys sLastKeys;

    private SubscriptionSearchContext() {}

    /** Full context: durable scope plus the conditions fingerprint. */
    public static String key() { return keys().full(); }

    /** Site and account identity: owns persistent progress. */
    public static String scope() { return scopeOf(key()); }

    /** The pre-split single-layer key, needed only to recognise data written by older versions. */
    static String legacyKey() { return keys().legacy; }

    /** The durable scope of a full key; a plain scope is returned unchanged. */
    public static String scopeOf(String key) {
        int separator = key.indexOf(SEPARATOR);
        return separator < 0 ? key : key.substring(0, separator);
    }

    /** The conditions of a full key, or null when the key carries none. */
    @Nullable
    public static String conditionsOf(String key) {
        int separator = key.indexOf(SEPARATOR);
        return separator < 0 ? null : key.substring(separator + 1);
    }

    private static Keys keys() {
        Parts parts = parts();
        synchronized (SubscriptionSearchContext.class) {
            if (parts.legacy.equals(sLastParts)) return sLastKeys;
        }
        // The legacy part list contains every input, so it alone decides whether the digests are reusable.
        Keys keys = new Keys(digest(parts.legacy), SCOPE_PREFIX + digest(parts.scope), digest(parts.conditions));
        synchronized (SubscriptionSearchContext.class) {
            sLastParts = parts.legacy;
            sLastKeys = keys;
        }
        return keys;
    }

    private static Parts parts() {
        List<String> legacy = new ArrayList<>(), scope = new ArrayList<>(), conditions = new ArrayList<>();
        String host = EhUrl.getHost();
        legacy.add(host);
        scope.add(host);
        // Homepage scanning was removed; the constant keeps the legacy key recognisable.
        legacy.add("homepage-scan:false");
        for (String part : Arrays.asList(searchConfig(Settings.getEhConfig().uconfig()),
                "default-rating:" + Settings.getPersistentMinRatingHundredths(),
                "precise-rating:" + Settings.getEnablePreciseRatingFilter())) {
            legacy.add(part);
            conditions.add(part);
        }
        for (Cookie cookie : EhApplication.getEhCookieStore(EhApplication.getInstance())
                .loadForRequest(HttpUrl.parse(host))) {
            // Session/challenge cookies can rotate in an ordinary search response. Only
            // account identity and search preferences define the reusable result scope.
            String name = cookie.name();
            String part = name + "=" + (EhConfig.KEY_UCONFIG.equals(name)
                    ? searchConfig(cookie.value()) : cookie.value());
            if (EhCookieStore.KEY_IPD_MEMBER_ID.equals(name)) {
                legacy.add(part);
                scope.add(part);
            } else if (EhCookieStore.KEY_IPD_PASS_HASH.equals(name) || EhCookieStore.KEY_IGNEOUS.equals(name)
                    || EhConfig.KEY_UCONFIG.equals(name) || EhConfig.KEY_CONTENT_WARNING.equals(name)
                    || "sp".equals(name)) {
                // Credentials are reissued on login, so they are a condition, not the account's identity.
                legacy.add(part);
                conditions.add(part);
            }
        }
        EhFilter filters = EhFilter.getInstance();
        synchronized (filters) {
            for (List<Filter> group : Arrays.asList(filters.getTitleFilterList(), filters.getUploaderFilterList(),
                    filters.getTagFilterList(), filters.getTagNamespaceFilterList())) {
                for (Filter filter : group) {
                    String part = filter.mode + ":" + filter.enable + ":" + filter.text;
                    legacy.add(part);
                    conditions.add(part);
                }
            }
        }
        Collections.sort(legacy);
        Collections.sort(scope);
        Collections.sort(conditions);
        return new Parts(legacy, scope, conditions);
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
