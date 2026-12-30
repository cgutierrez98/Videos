package com.carlos.videos.media;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SeekPreviewLoader {
    public interface Callback {
        public void onPreviewReady(Bitmap bitmap);
    }

    private static final int PREVIEW_WIDTH = 200;
    private static final int PREVIEW_HEIGHT = 112;
    private static final long BUCKET_STEP_MS = 2_000L;
    private static final long THROTTLE_MS = 140L;

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final LruCache<String, Bitmap> frameCache = new LruCache<>(36);

    private volatile String latestRequestedKey;
    private volatile boolean shutDown;
    private long lastDispatchUptimeMs;
    private Runnable throttledRunnable;

    public SeekPreviewLoader(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static boolean supportsPreview(Uri uri) {
        if (uri == null) {
            return false;
        }
        String scheme = uri.getScheme();
        if (scheme == null) {
            return true;
        }
        String lower = scheme.toLowerCase(Locale.ROOT);
        return !lower.equals("http")
                && !lower.equals("https")
                && !lower.equals("rtsp")
                && !lower.equals("mms");
    }

    public void requestPreview(Uri uri, long positionMs, Callback callback) {
        if (shutDown || callback == null || !supportsPreview(uri)) {
            return;
        }
        long bucketMs = Math.max(0L, (positionMs / BUCKET_STEP_MS) * BUCKET_STEP_MS);
        String cacheKey = uri + "@" + bucketMs;
        latestRequestedKey = cacheKey;

        Bitmap cached = frameCache.get(cacheKey);
        if (cached != null && !cached.isRecycled()) {
            if (throttledRunnable != null) {
                mainHandler.removeCallbacks(throttledRunnable);
                throttledRunnable = null;
            }
            callback.onPreviewReady(cached);
            return;
        }

        if (throttledRunnable != null) {
            mainHandler.removeCallbacks(throttledRunnable);
            throttledRunnable = null;
        }

        long now = SystemClock.uptimeMillis();
        long elapsed = now - lastDispatchUptimeMs;
        if (elapsed >= THROTTLE_MS) {
            dispatchDecode(uri, bucketMs, cacheKey, callback);
        } else {
            throttledRunnable = () -> {
                throttledRunnable = null;
                dispatchDecode(uri, bucketMs, cacheKey, callback);
            };
            mainHandler.postDelayed(throttledRunnable, THROTTLE_MS - elapsed);
        }
    }

    private void dispatchDecode(Uri uri, long bucketMs, String cacheKey, Callback callback) {
        if (shutDown || !cacheKey.equals(latestRequestedKey)) {
            return;
        }
        lastDispatchUptimeMs = SystemClock.uptimeMillis();
        executor.execute(() -> {
            if (shutDown || !cacheKey.equals(latestRequestedKey)) {
                return;
            }
            Bitmap frame = null;
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(appContext, uri);
                frame = retriever.getScaledFrameAtTime(
                        bucketMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        PREVIEW_WIDTH,
                        PREVIEW_HEIGHT);
            } catch (RuntimeException ignored) {
            } finally {
                try {
                    retriever.release();
                } catch (Exception ignored) {
                }
            }
            if (frame != null) {
                frameCache.put(cacheKey, frame);
                Bitmap result = frame;
                mainHandler.post(() -> {
                    if (!shutDown && cacheKey.equals(latestRequestedKey)) {
                        callback.onPreviewReady(result);
                    }
                });
            }
        });
    }

    public void cancelPending() {
        latestRequestedKey = null;
        if (throttledRunnable != null) {
            mainHandler.removeCallbacks(throttledRunnable);
            throttledRunnable = null;
        }
    }

    public void shutdown() {
        shutDown = true;
        cancelPending();
        executor.shutdownNow();
        frameCache.evictAll();
    }
}
