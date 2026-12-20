package com.swadaya.player.data;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;

import com.swadaya.player.model.Channel;
import com.swadaya.player.model.M3uParseResult;
import com.swadaya.player.model.PlaylistMeta;
import com.swadaya.player.net.HttpHelper;
import com.swadaya.player.parser.M3uParser;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PlaylistRepository {
    private static final int MAX_PLAYLIST_BYTES = 48 * 1024 * 1024; // 48 MB supports 100k+ channels safely

    public interface Callback<T> {
        void onSuccess(T result);

        void onError(String messageId);
    }

    public static final class ActivePlaylistData {
        public final PlaylistMeta meta;
        public final M3uParseResult parsed;

        public ActivePlaylistData(PlaylistMeta meta, M3uParseResult parsed) {
            this.meta = meta;
            this.parsed = parsed;
        }
    }

    private static volatile PlaylistRepository instance;

    private final Context appContext;
    private final AppPrefs prefs;
    private final File cacheDir;
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private volatile String cachedMemoryPlaylistId = "";
    private volatile M3uParseResult cachedMemoryParseResult = null;

    private PlaylistRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.prefs = new AppPrefs(this.appContext);
        this.cacheDir = new File(this.appContext.getFilesDir(), "playlists");
        if (!this.cacheDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            this.cacheDir.mkdirs();
        }
    }

    public static PlaylistRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (PlaylistRepository.class) {
                if (instance == null) {
                    instance = new PlaylistRepository(context);
                }
            }
        }
        return instance;
    }

    public AppPrefs getPrefs() {
        return prefs;
    }

    /**
     * Returns in-memory channels immediately if already loaded, or synchronously reloads from disk cache
     * (e.g. after Android process death restoration inside PlayerActivity).
     */
    public List<Channel> getActiveChannelsBlocking() {
        PlaylistMeta active = prefs.getActivePlaylist();
        if (active == null) {
            return Collections.emptyList();
        }
        if (active.getId().equals(cachedMemoryPlaylistId) && cachedMemoryParseResult != null) {
            return cachedMemoryParseResult.getChannels();
        }
        try {
            M3uParseResult loaded = loadFromDiskOrSample(active);
            cachedMemoryPlaylistId = active.getId();
            cachedMemoryParseResult = loaded;
            return loaded.getChannels();
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    public void loadActivePlaylist(final boolean checkAutoRefresh, final Callback<ActivePlaylistData> callback) {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                final PlaylistMeta active = prefs.getActivePlaylist();
                if (active == null) {
                    postSuccess(callback, null);
                    return;
                }
                try {
                    M3uParseResult parsed;
                    if (active.getId().equals(cachedMemoryPlaylistId) && cachedMemoryParseResult != null) {
                        parsed = cachedMemoryParseResult;
                    } else {
                        parsed = loadFromDiskOrSample(active);
                        cachedMemoryPlaylistId = active.getId();
                        cachedMemoryParseResult = parsed;
                    }

                    PlaylistMeta updatedMeta = active.withUpdatedStats(
                            parsed.getDetectedEpgUrl(),
                            parsed.getChannels().size(),
                            active.getLastUpdatedMs() > 0 ? active.getLastUpdatedMs() : System.currentTimeMillis());
                    upsertPlaylistMeta(updatedMeta, true);
                    postSuccess(callback, new ActivePlaylistData(updatedMeta, parsed));

                    // Background auto-refresh if configured and stale
                    if (checkAutoRefresh && updatedMeta.isRemoteUrl()) {
                        int refreshHours = prefs.getAutoRefreshHours();
                        if (refreshHours > 0) {
                            long ageMs = System.currentTimeMillis() - updatedMeta.getLastUpdatedMs();
                            if (ageMs >= refreshHours * 3600_000L) {
                                try {
                                    ActivePlaylistData refreshed = fetchAndSaveRemoteSync(updatedMeta);
                                    postSuccess(callback, refreshed);
                                } catch (Exception ignored) {
                                    // Keep working offline cached version silently on background auto-refresh failure
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    // If disk cache missing for remote URL, try fetching live
                    if (active.isRemoteUrl()) {
                        try {
                            ActivePlaylistData fetched = fetchAndSaveRemoteSync(active);
                            postSuccess(callback, fetched);
                            return;
                        } catch (Exception netErr) {
                            postError(callback, "Gagal memuat playlist: " + humanizeError(netErr));
                            return;
                        }
                    }
                    postError(callback, "Gagal membaca cadangan playlist: " + humanizeError(e));
                }
            }
        });
    }

    public void addOrActivateSamplePlaylist(final Callback<ActivePlaylistData> callback) {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String m3uText = SampleContent.buildSampleM3u();
                    M3uParseResult parsed = M3uParser.parse(m3uText);
                    writeCacheFile(SampleContent.SAMPLE_PLAYLIST_ID, m3uText);

                    PlaylistMeta meta = new PlaylistMeta(
                            SampleContent.SAMPLE_PLAYLIST_ID,
                            SampleContent.SAMPLE_PLAYLIST_NAME,
                            PlaylistMeta.SOURCE_SAMPLE,
                            "builtin://public-test-streams",
                            "",
                            "",
                            parsed.getChannels().size(),
                            System.currentTimeMillis());

                    upsertPlaylistMeta(meta, true);
                    cachedMemoryPlaylistId = meta.getId();
                    cachedMemoryParseResult = parsed;
                    postSuccess(callback, new ActivePlaylistData(meta, parsed));
                } catch (Exception e) {
                    postError(callback, "Gagal memuat contoh playlist: " + humanizeError(e));
                }
            }
        });
    }

    public void addPlaylistFromUrl(
            final String nameInput,
            final String urlInput,
            final String customEpgUrl,
            final String sourceType,
            final Callback<ActivePlaylistData> callback) {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                String cleanUrl = urlInput == null ? "" : urlInput.trim();
                if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
                    postError(callback, "URL playlist harus diawali http:// atau https://");
                    return;
                }
                try {
                    String text = HttpHelper.downloadText(cleanUrl, MAX_PLAYLIST_BYTES);
                    M3uParseResult parsed = M3uParser.parse(text);
                    if (parsed.getChannels().isEmpty()) {
                        postError(callback, "URL berhasil diunduh, tetapi tidak ditemukan saluran M3U yang valid.");
                        return;
                    }
                    String id = "pl-" + UUID.randomUUID().toString().substring(0, 8);
                    writeCacheFile(id, text);

                    String resolvedName = (nameInput == null || nameInput.trim().isEmpty())
                            ? derivePlaylistNameFromUrl(cleanUrl)
                            : nameInput.trim();

                    PlaylistMeta meta = new PlaylistMeta(
                            id,
                            resolvedName,
                            sourceType != null ? sourceType : PlaylistMeta.SOURCE_URL,
                            cleanUrl,
                            customEpgUrl,
                            parsed.getDetectedEpgUrl(),
                            parsed.getChannels().size(),
                            System.currentTimeMillis());

                    upsertPlaylistMeta(meta, true);
                    cachedMemoryPlaylistId = id;
                    cachedMemoryParseResult = parsed;
                    postSuccess(callback, new ActivePlaylistData(meta, parsed));
                } catch (Exception e) {
                    postError(callback, "Gagal mengunduh playlist dari URL: " + humanizeError(e));
                }
            }
        });
    }

    public void addPlaylistFromRawContent(
            final String nameInput,
            final String rawM3uContent,
            final String customEpgUrl,
            final String sourceType,
            final String sourceUriLabel,
            final Callback<ActivePlaylistData> callback) {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                if (rawM3uContent == null || rawM3uContent.trim().isEmpty()) {
                    postError(callback, "Isi playlist M3U kosong.");
                    return;
                }
                try {
                    M3uParseResult parsed = M3uParser.parse(rawM3uContent);
                    if (parsed.getChannels().isEmpty()) {
                        postError(callback, "Teks M3U tidak mengandung tautan saluran yang valid.");
                        return;
                    }
                    String id = "pl-" + UUID.randomUUID().toString().substring(0, 8);
                    writeCacheFile(id, rawM3uContent);
                    String resolvedName = (nameInput == null || nameInput.trim().isEmpty())
                            ? "Playlist Kiriman HP"
                            : nameInput.trim();

                    PlaylistMeta meta = new PlaylistMeta(
                            id,
                            resolvedName,
                            sourceType != null ? sourceType : PlaylistMeta.SOURCE_QR,
                            sourceUriLabel != null ? sourceUriLabel : "qr://direct-upload",
                            customEpgUrl,
                            parsed.getDetectedEpgUrl(),
                            parsed.getChannels().size(),
                            System.currentTimeMillis());

                    upsertPlaylistMeta(meta, true);
                    cachedMemoryPlaylistId = id;
                    cachedMemoryParseResult = parsed;
                    postSuccess(callback, new ActivePlaylistData(meta, parsed));
                } catch (Exception e) {
                    postError(callback, "Gagal menyimpan playlist: " + humanizeError(e));
                }
            }
        });
    }

    public void addPlaylistFromContentUri(final Uri uri, final Callback<ActivePlaylistData> callback) {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                if (uri == null) {
                    postError(callback, "Berkas tidak ditemukan.");
                    return;
                }
                ContentResolver resolver = appContext.getContentResolver();
                try {
                    byte[] bytes;
                    try (InputStream in = resolver.openInputStream(uri)) {
                        if (in == null) {
                            postError(callback, "Tidak dapat membuka berkas yang dipilih.");
                            return;
                        }
                        bytes = HttpHelper.readBounded(in, MAX_PLAYLIST_BYTES);
                    }
                    String content = new String(bytes, StandardCharsets.UTF_8);
                    M3uParseResult parsed = M3uParser.parse(content);
                    if (parsed.getChannels().isEmpty()) {
                        postError(callback, "Berkas terbuka, namun tidak berisi daftar saluran M3U yang valid.");
                        return;
                    }
                    String id = "pl-" + UUID.randomUUID().toString().substring(0, 8);
                    writeCacheFile(id, content);

                    String displayName = queryDisplayName(resolver, uri);
                    PlaylistMeta meta = new PlaylistMeta(
                            id,
                            displayName,
                            PlaylistMeta.SOURCE_FILE,
                            uri.toString(),
                            "",
                            parsed.getDetectedEpgUrl(),
                            parsed.getChannels().size(),
                            System.currentTimeMillis());

                    upsertPlaylistMeta(meta, true);
                    cachedMemoryPlaylistId = id;
                    cachedMemoryParseResult = parsed;
                    postSuccess(callback, new ActivePlaylistData(meta, parsed));
                } catch (Exception e) {
                    postError(callback, "Gagal membaca berkas M3U: " + humanizeError(e));
                }
            }
        });
    }

    public void addPlaylistFromLocalPath(final String filePath, final String customName, final Callback<ActivePlaylistData> callback) {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                if (filePath == null || filePath.trim().isEmpty()) {
                    postError(callback, "Lokasi berkas tidak boleh kosong.");
                    return;
                }
                File f = new File(filePath.trim());
                if (!f.exists() || !f.isFile() || !f.canRead()) {
                    postError(callback, "Berkas tidak ditemukan atau tidak memiliki izin baca: " + filePath);
                    return;
                }
                try {
                    byte[] bytes;
                    try (FileInputStream fis = new FileInputStream(f)) {
                        bytes = HttpHelper.readBounded(fis, MAX_PLAYLIST_BYTES);
                    }
                    String content = new String(bytes, StandardCharsets.UTF_8);
                    M3uParseResult parsed = M3uParser.parse(content);
                    if (parsed.getChannels().isEmpty()) {
                        postError(callback, "Berkas tidak berisi saluran M3U yang valid.");
                        return;
                    }
                    String id = "pl-" + UUID.randomUUID().toString().substring(0, 8);
                    writeCacheFile(id, content);
                    String name = (customName == null || customName.trim().isEmpty()) ? f.getName() : customName.trim();
                    PlaylistMeta meta = new PlaylistMeta(
                            id,
                            name,
                            PlaylistMeta.SOURCE_FILE,
                            f.getAbsolutePath(),
                            "",
                            parsed.getDetectedEpgUrl(),
                            parsed.getChannels().size(),
                            System.currentTimeMillis());
                    upsertPlaylistMeta(meta, true);
                    cachedMemoryPlaylistId = id;
                    cachedMemoryParseResult = parsed;
                    postSuccess(callback, new ActivePlaylistData(meta, parsed));
                } catch (Exception e) {
                    postError(callback, "Gagal membaca berkas lokal: " + humanizeError(e));
                }
            }
        });
    }

    public void refreshPlaylist(final PlaylistMeta target, final Callback<ActivePlaylistData> callback) {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                if (target == null) {
                    postError(callback, "Tidak ada playlist yang dipilih.");
                    return;
                }
                try {
                    if (target.isSample()) {
                        addOrActivateSamplePlaylist(callback);
                        return;
                    }
                    if (target.isRemoteUrl()) {
                        ActivePlaylistData refreshed = fetchAndSaveRemoteSync(target);
                        postSuccess(callback, refreshed);
                        return;
                    }
                    if (PlaylistMeta.SOURCE_FILE.equals(target.getSourceType()) && target.getSourceUri().startsWith("content://")) {
                        ContentResolver resolver = appContext.getContentResolver();
                        try (InputStream in = resolver.openInputStream(Uri.parse(target.getSourceUri()))) {
                            if (in != null) {
                                String text = new String(HttpHelper.readBounded(in, MAX_PLAYLIST_BYTES), StandardCharsets.UTF_8);
                                writeCacheFile(target.getId(), text);
                            }
                        } catch (Exception ignored) {
                            // Fall back to existing cached copy if SAF permission expired
                        }
                    }
                    M3uParseResult parsed = loadFromDiskOrSample(target);
                    PlaylistMeta updated = target.withUpdatedStats(
                            parsed.getDetectedEpgUrl(),
                            parsed.getChannels().size(),
                            System.currentTimeMillis());
                    boolean isActive = target.getId().equals(prefs.getActivePlaylistId());
                    upsertPlaylistMeta(updated, isActive);
                    if (isActive) {
                        cachedMemoryPlaylistId = updated.getId();
                        cachedMemoryParseResult = parsed;
                    }
                    postSuccess(callback, new ActivePlaylistData(updated, parsed));
                } catch (Exception e) {
                    postError(callback, "Gagal menyegarkan playlist: " + humanizeError(e));
                }
            }
        });
    }

    public void setActivePlaylist(String playlistId, Callback<ActivePlaylistData> callback) {
        prefs.setActivePlaylistId(playlistId);
        loadActivePlaylist(false, callback);
    }

    public void updatePlaylistNameAndEpg(PlaylistMeta target, String newName, String newEpgUrl) {
        if (target == null) {
            return;
        }
        PlaylistMeta updated = target.withNameAndEpg(newName, newEpgUrl);
        boolean isActive = target.getId().equals(prefs.getActivePlaylistId());
        upsertPlaylistMeta(updated, isActive);
    }

    public void deletePlaylist(String playlistId) {
        if (playlistId == null || playlistId.isEmpty()) {
            return;
        }
        List<PlaylistMeta> list = prefs.getPlaylists();
        List<PlaylistMeta> remaining = new ArrayList<>();
        for (PlaylistMeta m : list) {
            if (!playlistId.equals(m.getId())) {
                remaining.add(m);
            }
        }
        prefs.savePlaylists(remaining);

        File cacheFile = getCacheFile(playlistId);
        if (cacheFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            cacheFile.delete();
        }
        if (playlistId.equals(cachedMemoryPlaylistId)) {
            cachedMemoryPlaylistId = "";
            cachedMemoryParseResult = null;
        }
        if (playlistId.equals(prefs.getActivePlaylistId())) {
            String nextActive = remaining.isEmpty() ? "" : remaining.get(0).getId();
            prefs.setActivePlaylistId(nextActive);
        }
    }

    private ActivePlaylistData fetchAndSaveRemoteSync(PlaylistMeta meta) throws IOException {
        String text = HttpHelper.downloadText(meta.getSourceUri(), MAX_PLAYLIST_BYTES);
        M3uParseResult parsed = M3uParser.parse(text);
        if (parsed.getChannels().isEmpty()) {
            throw new IOException("Playlist kosong atau format M3U tidak dikenali");
        }
        writeCacheFile(meta.getId(), text);
        PlaylistMeta updated = meta.withUpdatedStats(
                parsed.getDetectedEpgUrl(),
                parsed.getChannels().size(),
                System.currentTimeMillis());
        boolean isActive = meta.getId().equals(prefs.getActivePlaylistId()) || prefs.getActivePlaylistId().isEmpty();
        upsertPlaylistMeta(updated, isActive);
        if (isActive) {
            cachedMemoryPlaylistId = updated.getId();
            cachedMemoryParseResult = parsed;
        }
        return new ActivePlaylistData(updated, parsed);
    }

    private M3uParseResult loadFromDiskOrSample(PlaylistMeta meta) throws IOException {
        if (meta.isSample()) {
            File f = getCacheFile(meta.getId());
            if (!f.exists()) {
                writeCacheFile(meta.getId(), SampleContent.buildSampleM3u());
            }
        }
        File file = getCacheFile(meta.getId());
        if (!file.exists()) {
            throw new IOException("Cadangan lokal belum tersedia");
        }
        try (FileInputStream fis = new FileInputStream(file)) {
            return M3uParser.parse(fis);
        }
    }

    private synchronized void upsertPlaylistMeta(PlaylistMeta meta, boolean makeActive) {
        List<PlaylistMeta> list = prefs.getPlaylists();
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getId().equals(meta.getId())) {
                list.set(i, meta);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            list.add(0, meta);
        }
        prefs.savePlaylists(list);
        if (makeActive) {
            prefs.setActivePlaylistId(meta.getId());
        }
    }

    private File getCacheFile(String id) {
        String safe = id.replaceAll("[^a-zA-Z0-9._-]", "_");
        return new File(cacheDir, safe + ".m3u");
    }

    private void writeCacheFile(String id, String content) throws IOException {
        File tmp = new File(cacheDir, id.replaceAll("[^a-zA-Z0-9._-]", "_") + ".tmp");
        File target = getCacheFile(id);
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
            writer.write(content);
        }
        if (target.exists() && !tmp.renameTo(target)) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            //noinspection ResultOfMethodCallIgnored
            tmp.renameTo(target);
        } else {
            //noinspection ResultOfMethodCallIgnored
            tmp.renameTo(target);
        }
    }

    private static String derivePlaylistNameFromUrl(String url) {
        try {
            Uri u = Uri.parse(url);
            String last = u.getLastPathSegment();
            if (last != null && !last.trim().isEmpty()) {
                return last.trim();
            }
            String host = u.getHost();
            if (host != null && !host.trim().isEmpty()) {
                return "Playlist " + host;
            }
        } catch (Exception ignored) {
        }
        return "Playlist URL";
    }

    private static String queryDisplayName(ContentResolver resolver, Uri uri) {
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String name = cursor.getString(idx);
                    if (name != null && !name.trim().isEmpty()) {
                        return name.trim();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        String last = uri.getLastPathSegment();
        return (last != null && !last.trim().isEmpty()) ? last : "Berkas M3U Lokal";
    }

    private static String humanizeError(Exception e) {
        String msg = e.getMessage();
        if (msg == null || msg.trim().isEmpty()) {
            return e.getClass().getSimpleName();
        }
        return msg;
    }

    private <T> void postSuccess(final Callback<T> cb, final T data) {
        if (cb == null) {
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                cb.onSuccess(data);
            }
        });
    }

    private <T> void postError(final Callback<T> cb, final String msg) {
        if (cb == null) {
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                cb.onError(msg);
            }
        });
    }
}
