package com.swadaya.player.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public final class Channel {
    private static final Pattern PATTERN_4K = Pattern.compile("(^|[^A-Z0-9])(4K|UHD|2160P)([^A-Z0-9]|$)");
    private static final Pattern PATTERN_FHD = Pattern.compile("(^|[^A-Z0-9])(FHD|FULL\\s*HD|1080P|1080I)([^A-Z0-9]|$)");
    private static final Pattern PATTERN_HD = Pattern.compile("(^|[^A-Z0-9])(HD|720P)([^A-Z0-9]|$)");
    private static final Pattern PATTERN_SD = Pattern.compile("(^|[^A-Z0-9])(SD|480P|576P)([^A-Z0-9]|$)");

    private final int number;
    private final String tvgId;
    private final String tvgName;
    private final String name;
    private final String logoUrl;
    private final String group;
    private final String streamUrl;
    private final String qualityBadge;
    private final Map<String, String> headers;
    private final String stableKey;

    public Channel(
            int number,
            String tvgId,
            String tvgName,
            String name,
            String logoUrl,
            String group,
            String streamUrl,
            Map<String, String> headers) {
        this.number = number;
        this.tvgId = safeTrim(tvgId);
        this.tvgName = safeTrim(tvgName);
        String resolvedName = safeTrim(name);
        if (resolvedName.isEmpty()) {
            resolvedName = !this.tvgName.isEmpty() ? this.tvgName : fallbackNameFromUrl(streamUrl, number);
        }
        this.name = resolvedName;
        this.logoUrl = safeTrim(logoUrl);
        String resolvedGroup = safeTrim(group);
        this.group = resolvedGroup.isEmpty() ? "Lainnya" : resolvedGroup;
        this.streamUrl = safeTrim(streamUrl);
        this.qualityBadge = detectQualityBadge(this.name);
        if (headers == null || headers.isEmpty()) {
            this.headers = Collections.emptyMap();
        } else {
            this.headers = Collections.unmodifiableMap(new LinkedHashMap<>(headers));
        }
        this.stableKey = buildStableKey(this.tvgId, this.name, this.streamUrl);
    }

    public int getNumber() {
        return number;
    }

    public String getTvgId() {
        return tvgId;
    }

    public String getTvgName() {
        return tvgName;
    }

    public String getName() {
        return name;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public String getGroup() {
        return group;
    }

    public String getStreamUrl() {
        return streamUrl;
    }

    public String getQualityBadge() {
        return qualityBadge;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    public String getStableKey() {
        return stableKey;
    }

    public String getMonogram() {
        String cleaned = name.trim();
        if (cleaned.isEmpty()) {
            return "TV";
        }
        StringBuilder sb = new StringBuilder(2);
        String[] parts = cleaned.split("\\s+");
        for (String part : parts) {
            for (int i = 0; i < part.length(); i++) {
                char c = part.charAt(i);
                if (Character.isLetterOrDigit(c)) {
                    sb.append(Character.toUpperCase(c));
                    break;
                }
            }
            if (sb.length() >= 2) {
                break;
            }
        }
        if (sb.length() == 0) {
            return "TV";
        }
        if (sb.length() == 1 && cleaned.length() > 1) {
            for (int i = 1; i < cleaned.length(); i++) {
                char c = cleaned.charAt(i);
                if (Character.isLetterOrDigit(c)) {
                    sb.append(Character.toUpperCase(c));
                    break;
                }
            }
        }
        return sb.toString();
    }

    public static String detectQualityBadge(String channelName) {
        if (channelName == null || channelName.isEmpty()) {
            return "";
        }
        String upper = channelName.toUpperCase(Locale.ROOT);
        if (PATTERN_4K.matcher(upper).find()) {
            return "4K";
        }
        if (PATTERN_FHD.matcher(upper).find()) {
            return "FHD";
        }
        if (PATTERN_HD.matcher(upper).find()) {
            return "HD";
        }
        if (PATTERN_SD.matcher(upper).find()) {
            return "SD";
        }
        return "";
    }

    private static String buildStableKey(String tvgId, String name, String url) {
        if (!tvgId.isEmpty()) {
            return "id:" + tvgId.toLowerCase(Locale.ROOT) + "|" + url;
        }
        return "url:" + url + "|" + name.toLowerCase(Locale.ROOT);
    }

    private static String fallbackNameFromUrl(String url, int number) {
        if (url != null) {
            int slash = url.lastIndexOf('/');
            if (slash >= 0 && slash + 1 < url.length()) {
                String tail = url.substring(slash + 1);
                int q = tail.indexOf('?');
                if (q >= 0) {
                    tail = tail.substring(0, q);
                }
                tail = tail.trim();
                if (!tail.isEmpty()) {
                    return tail;
                }
            }
        }
        return "Saluran " + number;
    }

    private static String safeTrim(String s) {
        return s == null ? "" : s.trim();
    }
}
