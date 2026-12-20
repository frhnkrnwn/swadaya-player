package com.swadaya.player.net;

import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lightweight embedded LAN HTTP server so a user can scan a QR code on their phone
 * and submit an M3U playlist URL (or raw M3U content) directly to the Android TV.
 */
public final class QrLanServer {
    private static final int MAX_POST_BODY_BYTES = 4 * 1024 * 1024; // 4 MB

    public interface SubmissionListener {
        void onPlaylistSubmitted(String name, String playlistUrl, String epgUrl, String directM3uText);
    }

    private final SubmissionListener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService executor;
    private ServerSocket serverSocket;
    private volatile boolean running = false;
    private String serverUrl = "";

    public QrLanServer(SubmissionListener listener) {
        this.listener = listener;
    }

    public synchronized String start() throws IOException {
        stop();
        serverSocket = new ServerSocket(0);
        int port = serverSocket.getLocalPort();
        String ip = detectLanIpv4();
        serverUrl = "http://" + ip + ":" + port;
        running = true;
        executor = Executors.newCachedThreadPool();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                acceptLoop();
            }
        });
        return serverUrl;
    }

    public String getServerUrl() {
        return serverUrl;
    }

    public synchronized void stop() {
        running = false;
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            serverSocket = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    private void acceptLoop() {
        while (running) {
            ServerSocket ss = serverSocket;
            if (ss == null || ss.isClosed()) {
                break;
            }
            try {
                final Socket client = ss.accept();
                ExecutorService exec = executor;
                if (exec != null && !exec.isShutdown()) {
                    exec.execute(new Runnable() {
                        @Override
                        public void run() {
                            handleClient(client);
                        }
                    });
                } else {
                    client.close();
                }
            } catch (IOException e) {
                if (!running) {
                    break;
                }
            }
        }
    }

    private void handleClient(Socket client) {
        try (Socket socket = client) {
            socket.setSoTimeout(15_000);
            InputStream in = socket.getInputStream();
            OutputStream out = socket.getOutputStream();

            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String requestLine = reader.readLine();
            if (requestLine == null || requestLine.isEmpty()) {
                return;
            }
            String[] parts = requestLine.split("\\s+");
            String method = parts.length > 0 ? parts[0].toUpperCase(Locale.ROOT) : "GET";
            String path = parts.length > 1 ? parts[1] : "/";

            int contentLength = 0;
            String headerLine;
            while ((headerLine = reader.readLine()) != null && !headerLine.isEmpty()) {
                int colon = headerLine.indexOf(':');
                if (colon > 0) {
                    String hName = headerLine.substring(0, colon).trim().toLowerCase(Locale.ROOT);
                    String hVal = headerLine.substring(colon + 1).trim();
                    if ("content-length".equals(hName)) {
                        try {
                            contentLength = Integer.parseInt(hVal);
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }

            if ("POST".equals(method) && path.startsWith("/add")) {
                if (contentLength <= 0 || contentLength > MAX_POST_BODY_BYTES) {
                    writeHtmlResponse(out, "400 Bad Request", buildStatusPage(
                            false,
                            "Ukuran Kiriman Tidak Valid",
                            "Data formulir kosong atau melebihi batas 4 MB. Silakan kembali dan coba lagi."));
                    return;
                }
                char[] bodyChars = new char[contentLength];
                int offset = 0;
                while (offset < contentLength) {
                    int r = reader.read(bodyChars, offset, contentLength - offset);
                    if (r < 0) {
                        break;
                    }
                    offset += r;
                }
                String formBody = new String(bodyChars, 0, offset);
                Map<String, String> fields = parseUrlEncodedForm(formBody);

                final String name = trimOrEmpty(fields.get("name"));
                final String url = trimOrEmpty(fields.get("url"));
                final String epg = trimOrEmpty(fields.get("epg"));
                final String m3uText = trimOrEmpty(fields.get("m3u_text"));

                boolean validUrl = url.startsWith("http://") || url.startsWith("https://");
                boolean validText = !m3uText.isEmpty() && m3uText.contains("://");

                if (!validUrl && !validText) {
                    writeHtmlResponse(out, "400 Bad Request", buildStatusPage(
                            false,
                            "Tautan Belum Valid",
                            "Masukkan URL playlist yang diawali http:// atau https://, atau tempel isi teks M3U yang berisi tautan saluran."));
                    return;
                }

                writeHtmlResponse(out, "200 OK", buildStatusPage(
                        true,
                        "Terkirim ke Swadaya Player!",
                        "TV sedang memproses playlist Anda. Anda dapat menutup halaman ini di ponsel."));

                if (listener != null) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            listener.onPlaylistSubmitted(name, url, epg, m3uText);
                        }
                    });
                }
                return;
            }

            writeHtmlResponse(out, "200 OK", buildFormHtml());
        } catch (Exception ignored) {
        }
    }

    private static Map<String, String> parseUrlEncodedForm(String body) {
        Map<String, String> map = new HashMap<>();
        if (body == null || body.isEmpty()) {
            return map;
        }
        String[] pairs = body.split("&");
        for (String pair : pairs) {
            int eq = pair.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String k = decodeFormComponent(pair.substring(0, eq));
            String v = decodeFormComponent(pair.substring(eq + 1));
            map.put(k, v);
        }
        return map;
    }

    private static String decodeFormComponent(String s) {
        try {
            return URLDecoder.decode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static void writeHtmlResponse(OutputStream out, String status, String html) throws IOException {
        byte[] payload = html.getBytes(StandardCharsets.UTF_8);
        String headers = "HTTP/1.1 " + status + "\r\n"
                + "Content-Type: text/html; charset=UTF-8\r\n"
                + "Content-Length: " + payload.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(headers.getBytes(StandardCharsets.UTF_8));
        out.write(payload);
        out.flush();
    }

    public static String detectLanIpv4() {
        String fallbackIp = null;
        try {
            List<NetworkInterface> interfaces = Collections.list(NetworkInterface.getNetworkInterfaces());
            for (NetworkInterface nif : interfaces) {
                if (!nif.isUp() || nif.isLoopback()) {
                    continue;
                }
                String name = nif.getName().toLowerCase(Locale.ROOT);
                if (name.startsWith("tun") || name.startsWith("ppp") || name.startsWith("dummy") || name.startsWith("rmnet")) {
                    continue;
                }
                List<InetAddress> addrs = Collections.list(nif.getInetAddresses());
                for (InetAddress addr : addrs) {
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        String host = addr.getHostAddress();
                        if (host == null) {
                            continue;
                        }
                        if (name.startsWith("wlan") || name.startsWith("eth") || name.startsWith("en")) {
                            return host;
                        }
                        if (addr.isSiteLocalAddress()) {
                            fallbackIp = host;
                        } else if (fallbackIp == null) {
                            fallbackIp = host;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return fallbackIp != null ? fallbackIp : "127.0.0.1";
    }

    private static String trimOrEmpty(String s) {
        return s == null ? "" : s.trim();
    }

    private static String buildFormHtml() {
        return "<!DOCTYPE html><html lang=\"id\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>Kirim Playlist — Swadaya Player</title>"
                + "<style>"
                + "*{box-sizing:border-box}body{margin:0;padding:24px 16px;background:#17121F;color:#FFFBF7;"
                + "font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;line-height:1.5}"
                + ".card{max-width:500px;margin:0 auto;background:#221A2E;border:1px solid #3D3052;border-radius:18px;padding:24px}"
                + ".badge{display:inline-block;background:rgba(255,159,28,.16);color:#FFB340;padding:4px 12px;border-radius:99px;font-size:13px;font-weight:600;margin-bottom:10px}"
                + "h1{margin:0 0 6px;font-size:22px;color:#FFFBF7}p.sub{margin:0 0 20px;color:#D4C8E2;font-size:14px}"
                + "label{display:block;font-size:14px;font-weight:600;margin:14px 0 6px;color:#FFFBF7}"
                + "input,textarea{width:100%;background:#17121F;color:#FFFBF7;border:1.5px solid #3D3052;border-radius:12px;padding:12px 14px;font-size:15px}"
                + "input:focus,textarea:focus{outline:none;border-color:#FF9F1C}"
                + "textarea{min-height:96px;resize:vertical;font-family:monospace;font-size:13px}"
                + ".hint{font-size:12px;color:#9D8FB0;margin-top:4px}"
                + "button{width:100%;margin-top:22px;background:#FF9F1C;color:#17121F;border:none;border-radius:12px;padding:14px;font-size:16px;font-weight:700;cursor:pointer}"
                + "button:active{background:#FFB340}"
                + ".note{margin-top:18px;padding-top:14px;border-top:1px solid #322644;font-size:12px;color:#9D8FB0}"
                + "</style></head><body><div class=\"card\">"
                + "<span class=\"badge\">Swadaya Player TV</span>"
                + "<h1>Kirim Playlist M3U ke TV</h1>"
                + "<p class=\"sub\">Tempel tautan playlist M3U milik Anda sendiri. Kiriman hanya berjalan di jaringan Wi-Fi lokal Anda.</p>"
                + "<form method=\"POST\" action=\"/add\">"
                + "<label for=\"name\">Nama Playlist</label>"
                + "<input id=\"name\" name=\"name\" type=\"text\" placeholder=\"Contoh: Saluran Rumah\" maxlength=\"80\">"
                + "<label for=\"url\">URL Playlist M3U (http / https)</label>"
                + "<input id=\"url\" name=\"url\" type=\"url\" placeholder=\"https://contoh.id/playlist.m3u8\">"
                + "<label for=\"epg\">URL Panduan Acara XMLTV (Opsional)</label>"
                + "<input id=\"epg\" name=\"epg\" type=\"url\" placeholder=\"https://contoh.id/epg.xml.gz\">"
                + "<label for=\"m3u_text\">Atau Tempel Teks M3U Langsung (Opsional)</label>"
                + "<textarea id=\"m3u_text\" name=\"m3u_text\" placeholder=\"#EXTM3U&#10;#EXTINF:-1,Nama Saluran&#10;https://...\"></textarea>"
                + "<div class=\"hint\">Isi salah satu: URL Playlist M3U atau teks M3U langsung.</div>"
                + "<button type=\"submit\">Kirim &amp; Buka di TV</button>"
                + "</form>"
                + "<div class=\"note\">Playlist adalah milik pengguna sepenuhnya. Swadaya Player tidak menyimpan data Anda ke server luar.</div>"
                + "</div></body></html>";
    }

    private static String buildStatusPage(boolean success, String heading, String detail) {
        String accent = success ? "#4ECDC4" : "#FF6B6B";
        String actionLink = success ? "" : "<a href=\"/\" style=\"display:inline-block;margin-top:18px;background:#FF9F1C;color:#17121F;text-decoration:none;padding:12px 20px;border-radius:12px;font-weight:700\">Kembali ke Formulir</a>";
        return "<!DOCTYPE html><html lang=\"id\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>" + heading + "</title>"
                + "<style>body{margin:0;padding:32px 16px;background:#17121F;color:#FFFBF7;font-family:-apple-system,BlinkMacSystemFont,sans-serif;text-align:center}"
                + ".card{max-width:440px;margin:0 auto;background:#221A2E;border:1.5px solid " + accent + ";border-radius:18px;padding:28px 22px}"
                + "h1{font-size:22px;margin:0 0 10px;color:" + accent + "}p{color:#D4C8E2;margin:0;line-height:1.5}</style></head>"
                + "<body><div class=\"card\"><h1>" + heading + "</h1><p>" + detail + "</p>" + actionLink + "</div></body></html>";
    }
}
