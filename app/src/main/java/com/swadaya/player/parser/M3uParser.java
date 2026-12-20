package com.swadaya.player.parser;

import com.swadaya.player.model.Channel;
import com.swadaya.player.model.M3uParseResult;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class M3uParser {

    private M3uParser() {
    }

    public static M3uParseResult parse(String content) {
        if (content == null || content.isEmpty()) {
            return new M3uParseResult(new ArrayList<>(), "");
        }
        try {
            return parse(new StringReader(content));
        } catch (IOException e) {
            return new M3uParseResult(new ArrayList<>(), "");
        }
    }

    public static M3uParseResult parse(InputStream inputStream) throws IOException {
        if (inputStream == null) {
            return new M3uParseResult(new ArrayList<>(), "");
        }
        return parse(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
    }

    public static M3uParseResult parse(Reader reader) throws IOException {
        List<Channel> channels = new ArrayList<>();
        String detectedEpgUrl = "";

        boolean hasPendingExtInf = false;
        String tvgId = "";
        String tvgName = "";
        String tvgLogo = "";
        String groupTitle = "";
        String extGrp = "";
        String displayName = "";
        Map<String, String> pendingHeaders = new LinkedHashMap<>();

        BufferedReader br = reader instanceof BufferedReader
                ? (BufferedReader) reader
                : new BufferedReader(reader, 16384);

        String rawLine;
        boolean firstLine = true;
        while ((rawLine = br.readLine()) != null) {
            if (firstLine) {
                firstLine = false;
                if (!rawLine.isEmpty() && rawLine.charAt(0) == '\uFEFF') {
                    rawLine = rawLine.substring(1);
                }
            }
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }

            if (line.startsWith("#")) {
                String upperPrefix = line.length() > 16
                        ? line.substring(0, 16).toUpperCase(Locale.ROOT)
                        : line.toUpperCase(Locale.ROOT);

                if (upperPrefix.startsWith("#EXTM3U")) {
                    Map<String, String> headerAttrs = parseAttributes(line.substring("#EXTM3U".length()));
                    String epgCandidate = firstNonEmpty(
                            headerAttrs.get("url-tvg"),
                            headerAttrs.get("x-tvg-url"),
                            headerAttrs.get("tvg-url"));
                    if (!epgCandidate.isEmpty() && detectedEpgUrl.isEmpty()) {
                        detectedEpgUrl = pickFirstUrl(epgCandidate);
                    }
                } else if (upperPrefix.startsWith("#EXTINF:")) {
                    if (hasPendingExtInf) {
                        // Previous #EXTINF never got a stream URL; clear stale headers so they do not leak
                        pendingHeaders.clear();
                        extGrp = "";
                    }
                    hasPendingExtInf = true;
                    ExtInfParsed parsed = parseExtInfLine(line.substring("#EXTINF:".length()));
                    tvgId = valueOrEmpty(parsed.attributes.get("tvg-id"));
                    tvgName = valueOrEmpty(parsed.attributes.get("tvg-name"));
                    tvgLogo = firstNonEmpty(
                            parsed.attributes.get("tvg-logo"),
                            parsed.attributes.get("logo"));
                    groupTitle = firstNonEmpty(
                            parsed.attributes.get("group-title"),
                            parsed.attributes.get("tvg-group"));
                    displayName = parsed.title;

                    // Some playlists embed user-agent or referer attributes directly inside #EXTINF
                    String inlineUa = firstNonEmpty(
                            parsed.attributes.get("user-agent"),
                            parsed.attributes.get("http-user-agent"));
                    if (!inlineUa.isEmpty()) {
                        pendingHeaders.put("User-Agent", inlineUa);
                    }
                    String inlineRef = firstNonEmpty(
                            parsed.attributes.get("referer"),
                            parsed.attributes.get("referrer"),
                            parsed.attributes.get("http-referrer"));
                    if (!inlineRef.isEmpty()) {
                        pendingHeaders.put("Referer", inlineRef);
                    }
                } else if (upperPrefix.startsWith("#EXTGRP:")) {
                    String grp = line.substring("#EXTGRP:".length()).trim();
                    if (!grp.isEmpty()) {
                        extGrp = grp;
                    }
                } else if (upperPrefix.startsWith("#EXTVLCOPT:")) {
                    parseVlcOpt(line.substring("#EXTVLCOPT:".length()), pendingHeaders);
                } else if (upperPrefix.startsWith("#KODIPROP:") || upperPrefix.startsWith("#EXTKODIPROP:")) {
                    int colon = line.indexOf(':');
                    if (colon >= 0 && colon + 1 < line.length()) {
                        parseKodiProp(line.substring(colon + 1), pendingHeaders);
                    }
                }
                continue;
            }

            // Stream URL line
            String streamUrl = line;
            int pipeIdx = streamUrl.indexOf('|');
            if (pipeIdx > 0) {
                String pipeHeaders = streamUrl.substring(pipeIdx + 1).trim();
                streamUrl = streamUrl.substring(0, pipeIdx).trim();
                parseHeaderQueryString(pipeHeaders, pendingHeaders);
            }

            if (!isValidStreamUri(streamUrl)) {
                continue;
            }

            String effectiveGroup = !groupTitle.isEmpty() ? groupTitle : (!extGrp.isEmpty() ? extGrp : "Lainnya");
            String effectiveName = !displayName.isEmpty() ? displayName : tvgName;

            Channel channel = new Channel(
                    channels.size() + 1,
                    tvgId,
                    tvgName,
                    effectiveName,
                    tvgLogo,
                    effectiveGroup,
                    streamUrl,
                    pendingHeaders);
            channels.add(channel);

            // Reset entry state for next channel
            hasPendingExtInf = false;
            tvgId = "";
            tvgName = "";
            tvgLogo = "";
            groupTitle = "";
            extGrp = "";
            displayName = "";
            pendingHeaders.clear();
        }

        return new M3uParseResult(channels, detectedEpgUrl);
    }

    private static boolean isValidStreamUri(String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        int schemeIdx = url.indexOf("://");
        if (schemeIdx <= 0) {
            return false;
        }
        for (int i = 0; i < schemeIdx; i++) {
            char c = url.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '+' && c != '-' && c != '.') {
                return false;
            }
        }
        return schemeIdx + 3 < url.length();
    }

    private static final class ExtInfParsed {
        final Map<String, String> attributes;
        final String title;

        ExtInfParsed(Map<String, String> attributes, String title) {
            this.attributes = attributes;
            this.title = title;
        }
    }

    private static ExtInfParsed parseExtInfLine(String rawBody) {
        String body = rawBody == null ? "" : rawBody.trim();
        if (body.isEmpty()) {
            return new ExtInfParsed(new HashMap<>(), "");
        }

        int len = body.length();
        int i = 0;
        // Advance past duration token (e.g. -1, 0, 120)
        while (i < len && body.charAt(i) != ',' && !Character.isWhitespace(body.charAt(i))) {
            i++;
        }
        while (i < len && Character.isWhitespace(body.charAt(i))) {
            i++;
        }
        if (i < len && body.charAt(i) == ',') {
            return new ExtInfParsed(new HashMap<>(), body.substring(i + 1).trim());
        }

        int attrStart = i;
        boolean inDouble = false;
        boolean inSingle = false;
        int commaIdx = -1;
        for (int pos = attrStart; pos < len; pos++) {
            char c = body.charAt(pos);
            if (c == '"' && !inSingle) {
                inDouble = !inDouble;
            } else if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
            } else if (c == ',' && !inDouble && !inSingle) {
                commaIdx = pos;
                break;
            }
        }

        if (commaIdx >= 0) {
            String attrPart = body.substring(attrStart, commaIdx);
            String titlePart = body.substring(commaIdx + 1).trim();
            return new ExtInfParsed(parseAttributes(attrPart), titlePart);
        } else {
            return new ExtInfParsed(parseAttributes(body.substring(attrStart)), "");
        }
    }

    static Map<String, String> parseAttributes(String text) {
        Map<String, String> map = new HashMap<>();
        if (text == null || text.isEmpty()) {
            return map;
        }
        int len = text.length();
        int i = 0;
        while (i < len) {
            while (i < len && (Character.isWhitespace(text.charAt(i)) || text.charAt(i) == ',')) {
                i++;
            }
            if (i >= len) {
                break;
            }
            int keyStart = i;
            while (i < len && text.charAt(i) != '=' && !Character.isWhitespace(text.charAt(i))) {
                i++;
            }
            String key = text.substring(keyStart, i).trim().toLowerCase(Locale.ROOT);
            while (i < len && Character.isWhitespace(text.charAt(i))) {
                i++;
            }
            if (i >= len || text.charAt(i) != '=') {
                continue;
            }
            i++; // skip '='
            while (i < len && Character.isWhitespace(text.charAt(i))) {
                i++;
            }
            if (i >= len) {
                if (!key.isEmpty()) {
                    map.put(key, "");
                }
                break;
            }
            char quote = text.charAt(i);
            String value;
            if (quote == '"' || quote == '\'') {
                i++;
                int valStart = i;
                while (i < len && text.charAt(i) != quote) {
                    i++;
                }
                value = text.substring(valStart, i);
                if (i < len && text.charAt(i) == quote) {
                    i++;
                }
            } else {
                int valStart = i;
                while (i < len && !Character.isWhitespace(text.charAt(i)) && text.charAt(i) != ',') {
                    i++;
                }
                value = text.substring(valStart, i);
            }
            if (!key.isEmpty()) {
                map.put(key, value.trim());
            }
        }
        return map;
    }

    private static void parseVlcOpt(String optBody, Map<String, String> headers) {
        if (optBody == null) {
            return;
        }
        int eq = optBody.indexOf('=');
        if (eq <= 0) {
            return;
        }
        String key = optBody.substring(0, eq).trim().toLowerCase(Locale.ROOT);
        String val = stripWrappingQuotes(optBody.substring(eq + 1).trim());
        if (val.isEmpty()) {
            return;
        }
        switch (key) {
            case "http-user-agent":
                headers.put("User-Agent", val);
                break;
            case "http-referrer":
            case "http-referer":
                headers.put("Referer", val);
                break;
            case "http-cookie":
                headers.put("Cookie", val);
                break;
            case "http-origin":
                headers.put("Origin", val);
                break;
            default:
                break;
        }
    }

    private static void parseKodiProp(String propBody, Map<String, String> headers) {
        if (propBody == null) {
            return;
        }
        int eq = propBody.indexOf('=');
        if (eq <= 0) {
            return;
        }
        String key = propBody.substring(0, eq).trim().toLowerCase(Locale.ROOT);
        String val = propBody.substring(eq + 1).trim();
        if (val.isEmpty()) {
            return;
        }
        if (key.endsWith("stream_headers") || key.endsWith("http_headers") || key.equals("headers")) {
            parseHeaderQueryString(stripWrappingQuotes(val), headers);
            return;
        }
        String cleanVal = stripWrappingQuotes(val);
        if (cleanVal.isEmpty()) {
            return;
        }
        String canonical = canonicalizeHeaderName(key);
        if (canonical != null) {
            headers.put(canonical, cleanVal);
        }
    }

    private static void parseHeaderQueryString(String query, Map<String, String> headers) {
        if (query == null || query.isEmpty()) {
            return;
        }
        String[] pairs = query.split("&");
        for (String pair : pairs) {
            int eq = pair.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String rawKey = safeUrlDecode(pair.substring(0, eq).trim());
            String rawVal = safeUrlDecode(stripWrappingQuotes(pair.substring(eq + 1).trim()));
            if (rawKey.isEmpty() || rawVal.isEmpty()) {
                continue;
            }
            String canonical = canonicalizeHeaderName(rawKey);
            headers.put(canonical != null ? canonical : rawKey, rawVal);
        }
    }

    private static String canonicalizeHeaderName(String rawKey) {
        String lower = rawKey.toLowerCase(Locale.ROOT);
        switch (lower) {
            case "user-agent":
            case "http-user-agent":
                return "User-Agent";
            case "referer":
            case "referrer":
            case "http-referer":
            case "http-referrer":
                return "Referer";
            case "cookie":
            case "http-cookie":
                return "Cookie";
            case "origin":
            case "http-origin":
                return "Origin";
            case "authorization":
                return "Authorization";
            default:
                if (rawKey.contains(".") || rawKey.startsWith("inputstream")) {
                    return null;
                }
                return rawKey;
        }
    }

    private static String safeUrlDecode(String s) {
        if (s == null || s.indexOf('%') < 0 && s.indexOf('+') < 0) {
            return s == null ? "" : s;
        }
        try {
            // Preserve literal '+' unless part of query encoding; replace '+' with '%2B' only if not encoded
            return URLDecoder.decode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static String stripWrappingQuotes(String s) {
        if (s == null || s.length() < 2) {
            return s == null ? "" : s;
        }
        char first = s.charAt(0);
        char last = s.charAt(s.length() - 1);
        if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
            return s.substring(1, s.length() - 1).trim();
        }
        return s;
    }

    private static String pickFirstUrl(String candidate) {
        String[] parts = candidate.split(",");
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                return trimmed;
            }
        }
        return parts.length > 0 ? parts[0].trim() : "";
    }

    private static String firstNonEmpty(String... values) {
        if (values == null) {
            return "";
        }
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return "";
    }

    private static String valueOrEmpty(String v) {
        return v == null ? "" : v.trim();
    }
}
