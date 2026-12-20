package com.swadaya.player.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

public final class HttpHelper {
    public static final String DEFAULT_USER_AGENT = "SwadayaPlayer/1.0 (Android TV)";
    private static final int CONNECT_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 25_000;
    private static final int MAX_REDIRECTS = 5;

    private HttpHelper() {
    }

    public static String downloadText(String urlString, int maxBytes) throws IOException {
        byte[] bytes = downloadBytes(urlString, maxBytes, true);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    public static byte[] downloadBytes(String urlString, int maxBytes, boolean decompressGzipPayload) throws IOException {
        if (urlString == null || (!urlString.startsWith("http://") && !urlString.startsWith("https://"))) {
            throw new IOException("URL harus diawali http:// atau https://");
        }
        String currentUrl = urlString.trim();
        HttpURLConnection conn = null;
        try {
            for (int redirect = 0; redirect <= MAX_REDIRECTS; redirect++) {
                URL url = new URL(currentUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                conn.setReadTimeout(READ_TIMEOUT_MS);
                conn.setRequestMethod("GET");
                conn.setRequestProperty("User-Agent", DEFAULT_USER_AGENT);
                conn.setRequestProperty("Accept", "*/*");
                conn.setRequestProperty("Accept-Encoding", "gzip, deflate");

                int status = conn.getResponseCode();
                if (status == HttpURLConnection.HTTP_MOVED_PERM
                        || status == HttpURLConnection.HTTP_MOVED_TEMP
                        || status == HttpURLConnection.HTTP_SEE_OTHER
                        || status == 307
                        || status == 308) {
                    String location = conn.getHeaderField("Location");
                    conn.disconnect();
                    conn = null;
                    if (location == null || location.trim().isEmpty()) {
                        throw new IOException("Pengalihan URL tidak valid (kode " + status + ")");
                    }
                    URL resolved = new URL(url, location.trim());
                    currentUrl = resolved.toString();
                    continue;
                }

                if (status < 200 || status >= 300) {
                    throw new IOException("Server merespons dengan kode HTTP " + status);
                }

                InputStream raw = conn.getInputStream();
                String encoding = conn.getContentEncoding();
                InputStream stream = raw;
                if (encoding != null && encoding.toLowerCase().contains("gzip")) {
                    stream = new GZIPInputStream(raw, 16384);
                } else if (encoding != null && encoding.toLowerCase().contains("deflate")) {
                    stream = new InflaterInputStream(raw);
                } else if (decompressGzipPayload) {
                    PushbackInputStream pb = new PushbackInputStream(raw, 2);
                    byte[] magic = new byte[2];
                    int n = pb.read(magic);
                    if (n > 0) {
                        pb.unread(magic, 0, n);
                    }
                    if (n == 2 && (magic[0] & 0xFF) == 0x1F && (magic[1] & 0xFF) == 0x8B) {
                        stream = new GZIPInputStream(pb, 16384);
                    } else {
                        stream = pb;
                    }
                }

                try (InputStream in = stream) {
                    return readBounded(in, maxBytes);
                }
            }
            throw new IOException("Terlalu banyak pengalihan URL");
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    public static byte[] readBounded(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(32768);
        byte[] buf = new byte[16384];
        int total = 0;
        int r;
        while ((r = in.read(buf)) != -1) {
            total += r;
            if (total > maxBytes) {
                throw new IOException("Ukuran berkas melebihi batas aman (" + (maxBytes / (1024 * 1024)) + " MB)");
            }
            out.write(buf, 0, r);
        }
        return out.toByteArray();
    }
}
