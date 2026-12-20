package com.swadaya.player.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.swadaya.player.model.Channel;
import com.swadaya.player.net.HttpHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Asynchronous memory + disk cached channel logo loader with graceful rounded-tile letter monogram fallback.
 */
public final class LogoLoader {
    private static final int MAX_LOGO_BYTES = 2 * 1024 * 1024; // 2 MB
    private static final int TARGET_SIZE_PX = 160;

    private static volatile LogoLoader instance;

    private final LruCache<String, Bitmap> memoryCache;
    private final File diskCacheDir;
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private LogoLoader(Context context) {
        int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024L);
        int cacheSizeKb = Math.max(4096, Math.min(24576, maxKb / 10));
        this.memoryCache = new LruCache<String, Bitmap>(cacheSizeKb) {
            @Override
            protected int sizeOf(String key, Bitmap bitmap) {
                return bitmap.getByteCount() / 1024;
            }
        };
        this.diskCacheDir = new File(context.getApplicationContext().getCacheDir(), "channel_logos");
        if (!this.diskCacheDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            this.diskCacheDir.mkdirs();
        }
    }

    public static LogoLoader getInstance(Context context) {
        if (instance == null) {
            synchronized (LogoLoader.class) {
                if (instance == null) {
                    instance = new LogoLoader(context);
                }
            }
        }
        return instance;
    }

    public void bindChannelLogo(
            final Channel channel,
            final View tileContainer,
            final ImageView imageView,
            final TextView monogramView,
            final float cornerRadiusDp) {
        Context ctx = imageView.getContext();
        String monogram = channel != null ? channel.getMonogram() : "TV";
        int bgColor = ThemeManager.getMonogramColor(channel != null ? channel.getName() : "TV");
        tileContainer.setBackground(ThemeManager.createRoundedRect(
                bgColor,
                ThemeManager.COLOR_BORDER,
                ThemeManager.dp(ctx, 1f),
                ThemeManager.dp(ctx, cornerRadiusDp)));

        monogramView.setText(monogram);
        monogramView.setVisibility(View.VISIBLE);
        imageView.setImageBitmap(null);
        imageView.setVisibility(View.GONE);

        final String url = channel != null ? channel.getLogoUrl() : "";
        imageView.setTag(url);
        if (url == null || (!url.startsWith("http://") && !url.startsWith("https://"))) {
            return;
        }

        Bitmap cached = memoryCache.get(url);
        if (cached != null) {
            applyBitmap(tileContainer, imageView, monogramView, cached, cornerRadiusDp);
            return;
        }

        executor.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap loaded = loadFromDiskOrNetwork(url);
                if (loaded != null) {
                    memoryCache.put(url, loaded);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            Object currentTag = imageView.getTag();
                            if (url.equals(currentTag)) {
                                applyBitmap(tileContainer, imageView, monogramView, loaded, cornerRadiusDp);
                            }
                        }
                    });
                }
            }
        });
    }

    private void applyBitmap(
            View tileContainer,
            ImageView imageView,
            TextView monogramView,
            Bitmap bitmap,
            float cornerRadiusDp) {
        Context ctx = imageView.getContext();
        tileContainer.setBackground(ThemeManager.createRoundedRect(
                ThemeManager.COLOR_BG_DEEP,
                ThemeManager.COLOR_BORDER,
                ThemeManager.dp(ctx, 1f),
                ThemeManager.dp(ctx, cornerRadiusDp)));
        monogramView.setVisibility(View.GONE);
        imageView.setImageBitmap(bitmap);
        imageView.setVisibility(View.VISIBLE);
    }

    private Bitmap loadFromDiskOrNetwork(String url) {
        File diskFile = new File(diskCacheDir, sha256Hex(url) + ".img");
        if (diskFile.exists() && diskFile.length() > 0) {
            Bitmap fromDisk = decodeSampled(diskFile.getAbsolutePath());
            if (fromDisk != null) {
                return fromDisk;
            }
        }
        try {
            byte[] bytes = HttpHelper.downloadBytes(url, MAX_LOGO_BYTES, false);
            Bitmap decoded = decodeSampledBytes(bytes);
            if (decoded != null) {
                try (FileOutputStream fos = new FileOutputStream(diskFile)) {
                    fos.write(bytes);
                } catch (Exception ignored) {
                }
                return decoded;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static Bitmap decodeSampled(String path) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, TARGET_SIZE_PX);
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return BitmapFactory.decodeFile(path, opts);
    }

    private static Bitmap decodeSampledBytes(byte[] data) {
        if (data == null || data.length == 0) {
            return null;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, TARGET_SIZE_PX);
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
    }

    private static int calculateInSampleSize(int width, int height, int reqSize) {
        int inSampleSize = 1;
        if (height > reqSize || width > reqSize) {
            int halfH = height / 2;
            int halfW = width / 2;
            while ((halfH / inSampleSize) >= reqSize && (halfW / inSampleSize) >= reqSize) {
                inSampleSize *= 2;
            }
        }
        return inSampleSize;
    }

    private static String sha256Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(32);
            for (int i = 0; i < 16 && i < d.length; i++) {
                int v = d[i] & 0xFF;
                if (v < 16) {
                    sb.append('0');
                }
                sb.append(Integer.toHexString(v));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(Math.abs(s.hashCode()));
        }
    }
}
