package com.swadaya.player.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.swadaya.player.model.EpgSchedule;
import com.swadaya.player.model.PlaylistMeta;
import com.swadaya.player.net.HttpHelper;
import com.swadaya.player.parser.XmltvParser;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class EpgRepository {
    private static final int MAX_EPG_BYTES = 64 * 1024 * 1024; // 64 MB uncompressed XMLTV bound
    private static final long CACHE_FRESH_MS = 6L * 3600_000L;

    public interface Callback {
        void onScheduleReady(EpgSchedule schedule, boolean fromNetwork);

        void onError(String messageId);
    }

    private static volatile EpgRepository instance;

    private final File epgCacheDir;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private volatile String currentPlaylistId = "";
    private volatile EpgSchedule currentSchedule = EpgSchedule.EMPTY;

    private EpgRepository(Context context) {
        this.epgCacheDir = new File(context.getApplicationContext().getFilesDir(), "epg");
        if (!this.epgCacheDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            this.epgCacheDir.mkdirs();
        }
    }

    public static EpgRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (EpgRepository.class) {
                if (instance == null) {
                    instance = new EpgRepository(context);
                }
            }
        }
        return instance;
    }

    public EpgSchedule getCurrentSchedule() {
        return currentSchedule != null ? currentSchedule : EpgSchedule.EMPTY;
    }

    public void loadForPlaylist(final PlaylistMeta playlist, final boolean forceNetworkRefresh, final Callback callback) {
        if (playlist == null) {
            currentPlaylistId = "";
            currentSchedule = EpgSchedule.EMPTY;
            postReady(callback, EpgSchedule.EMPTY, false);
            return;
        }
        executor.execute(new Runnable() {
            @Override
            public void run() {
                // Built-in legal sample playlist includes synthetic sample XMLTV unless user set a custom EPG URL
                if (playlist.isSample() && playlist.getCustomEpgUrl().isEmpty()) {
                    String xml = SampleContent.buildSampleXmltv(System.currentTimeMillis());
                    EpgSchedule sampleSchedule = XmltvParser.parse(xml);
                    currentPlaylistId = playlist.getId();
                    currentSchedule = sampleSchedule;
                    postReady(callback, sampleSchedule, false);
                    return;
                }

                String epgUrl = playlist.getEffectiveEpgUrl();
                if (epgUrl == null || epgUrl.trim().isEmpty()) {
                    currentPlaylistId = playlist.getId();
                    currentSchedule = EpgSchedule.EMPTY;
                    postReady(callback, EpgSchedule.EMPTY, false);
                    return;
                }

                File cacheFile = getCacheFile(playlist.getId());
                boolean loadedDisk = false;
                if (!forceNetworkRefresh && cacheFile.exists() && cacheFile.length() > 0) {
                    try (FileInputStream fis = new FileInputStream(cacheFile)) {
                        EpgSchedule cached = XmltvParser.parse(fis);
                        if (!cached.isEmpty()) {
                            currentPlaylistId = playlist.getId();
                            currentSchedule = cached;
                            loadedDisk = true;
                            postReady(callback, cached, false);
                        }
                    } catch (Exception ignored) {
                    }
                    long age = System.currentTimeMillis() - cacheFile.lastModified();
                    if (loadedDisk && age < CACHE_FRESH_MS) {
                        return;
                    }
                }

                // Download fresh XMLTV (handles both .xml and .xml.gz automatically)
                try {
                    byte[] xmlBytes = HttpHelper.downloadBytes(epgUrl.trim(), MAX_EPG_BYTES, true);
                    EpgSchedule parsed = XmltvParser.parse(new ByteArrayInputStream(xmlBytes));
                    if (parsed.isEmpty()) {
                        if (!loadedDisk) {
                            postError(callback, "EPG berhasil diunduh tetapi tidak ditemukan jadwal program XMLTV.");
                        }
                        return;
                    }
                    writeCacheBytes(cacheFile, xmlBytes);
                    currentPlaylistId = playlist.getId();
                    currentSchedule = parsed;
                    postReady(callback, parsed, true);
                } catch (Exception e) {
                    if (!loadedDisk) {
                        postError(callback, "Gagal memuat EPG XMLTV: " + (e.getMessage() != null ? e.getMessage() : "Koneksi gagal"));
                    }
                }
            }
        });
    }

    private File getCacheFile(String playlistId) {
        String safe = playlistId.replaceAll("[^a-zA-Z0-9._-]", "_");
        return new File(epgCacheDir, safe + ".xml");
    }

    private void writeCacheBytes(File target, byte[] data) {
        File tmp = new File(epgCacheDir, target.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(data);
        } catch (IOException e) {
            return;
        }
        if (target.exists()) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(target);
    }

    private void postReady(final Callback cb, final EpgSchedule schedule, final boolean fromNetwork) {
        if (cb == null) {
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                cb.onScheduleReady(schedule, fromNetwork);
            }
        });
    }

    private void postError(final Callback cb, final String msg) {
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
