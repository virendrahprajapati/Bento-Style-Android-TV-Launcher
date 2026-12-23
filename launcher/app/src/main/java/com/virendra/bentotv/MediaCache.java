package com.virendra.bentotv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lightweight LRU + disk poster cache with dominant color sampling (safe for 1 GB RAM TVs). */
public final class MediaCache {
    public interface ColorCallback {
        void onColor(int argb);
    }

    private static MediaCache instance;
    private final File cacheDir;
    private final LruCache<String, Bitmap> memory;
    private final LruCache<String, Integer> colorCache = new LruCache<>(64);
    private final ExecutorService pool = Executors.newFixedThreadPool(3);
    private final Handler main = new Handler(Looper.getMainLooper());

    public static synchronized MediaCache get(Context ctx) {
        if (instance == null) instance = new MediaCache(ctx.getApplicationContext());
        return instance;
    }

    private MediaCache(Context ctx) {
        this.cacheDir = new File(ctx.getCacheDir(), "posters");
        if (!cacheDir.exists()) //noinspection ResultOfMethodCallIgnored
            cacheDir.mkdirs();
        // ~10 MB cap keeps memory headroom healthy on low-RAM TVs.
        int maxKb = Math.min(10 * 1024, (int) (Runtime.getRuntime().maxMemory() / 1024 / 8));
        this.memory = new LruCache<String, Bitmap>(Math.max(2048, maxKb)) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount() / 1024;
            }
        };
    }

    public void load(ImageView view, String url) {
        load(view, url, null);
    }

    public void load(ImageView view, String url, ColorCallback colorCb) {
        if (view == null) return;
        view.setTag(R.id.root, url);
        if (url == null || url.isEmpty()) {
            view.setImageDrawable(null);
            return;
        }
        Bitmap cached = memory.get(url);
        if (cached != null) {
            view.setImageBitmap(cached);
            if (colorCb != null) colorCb.onColor(sampleColor(url, cached));
            return;
        }
        pool.execute(() -> {
            Bitmap bmp = loadFromDiskOrNet(url);
            if (bmp == null) return;
            memory.put(url, bmp);
            int tint = colorCb != null ? sampleColor(url, bmp) : 0;
            main.post(() -> {
                Object tag = view.getTag(R.id.root);
                if (url.equals(tag)) {
                    view.setImageBitmap(bmp);
                    if (colorCb != null) colorCb.onColor(tint);
                }
            });
        });
    }

    public void fetchColor(String url, ColorCallback cb) {
        if (url == null || url.isEmpty() || cb == null) return;
        Integer c = colorCache.get(url);
        if (c != null) {
            cb.onColor(c);
            return;
        }
        Bitmap bmp = memory.get(url);
        if (bmp != null) {
            cb.onColor(sampleColor(url, bmp));
            return;
        }
        pool.execute(() -> {
            Bitmap loaded = loadFromDiskOrNet(url);
            if (loaded == null) return;
            memory.put(url, loaded);
            int color = sampleColor(url, loaded);
            main.post(() -> cb.onColor(color));
        });
    }

    private int sampleColor(String url, Bitmap bmp) {
        Integer cached = colorCache.get(url);
        if (cached != null) return cached;
        Bitmap small = Bitmap.createScaledBitmap(bmp, 8, 8, true);
        long r = 0, g = 0, b = 0;
        int count = 0;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int p = small.getPixel(x, y);
                r += Color.red(p);
                g += Color.green(p);
                b += Color.blue(p);
                count++;
            }
        }
        small.recycle();
        // Keep backdrop rich & dark so white text and posters always pop.
        int avg = Color.rgb(
                (int) Math.min(130, (r / Math.max(1, count)) * 0.52f + 16),
                (int) Math.min(110, (g / Math.max(1, count)) * 0.48f + 14),
                (int) Math.min(135, (b / Math.max(1, count)) * 0.52f + 22));
        colorCache.put(url, avg);
        return avg;
    }

    private Bitmap loadFromDiskOrNet(String url) {
        File file = new File(cacheDir, md5(url) + ".img");
        if (file.exists() && file.length() > 512) {
            Bitmap b = BitmapFactory.decodeFile(file.getAbsolutePath());
            if (b != null) return b;
        }
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            if (conn.getResponseCode() != 200) return null;
            try (InputStream in = conn.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
                byte[] bytes = out.toByteArray();
                if (bytes.length < 512) return null;
                try (FileOutputStream fos = new FileOutputStream(file)) {
                    fos.write(bytes);
                }
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String md5(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] d = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder(32);
            for (byte b : d) sb.append(String.format(java.util.Locale.US, "%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }
}
