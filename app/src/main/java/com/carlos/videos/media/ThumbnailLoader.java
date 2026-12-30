package com.carlos.videos.media;

import com.carlos.videos.R;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.OperationCanceledException;
import android.util.Log;
import android.util.LruCache;
import android.util.Size;
import android.view.View;
import android.widget.ImageView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ThumbnailLoader {
    private static final String TAG = "ThumbnailLoader";
    private static final Size THUMBNAIL_SIZE = new Size(320, 180);

    private static final class Target {
        public final ImageView imageView;
        public final View placeholder;

        public Target(ImageView imageView, View placeholder) {
            this.imageView = imageView;
            this.placeholder = placeholder;
        }
    }

    private final ContentResolver contentResolver;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final LruCache<String, Bitmap> cache =
            new LruCache<>((int) (Runtime.getRuntime().maxMemory() / 1024 / 8)) {
                @Override
                protected int sizeOf(String key, Bitmap bitmap) {
                    return Math.max(1, bitmap.getByteCount() / 1024);
                }
            };
    private final Map<String, List<Target>> inFlightTargets = new HashMap<>();
    private final Map<String, CancellationSignal> inFlightSignals = new HashMap<>();
    private final Map<ImageView, String> viewRequestedKeys = new WeakHashMap<>();

    public ThumbnailLoader(Context context) {
        this.contentResolver = context.getApplicationContext().getContentResolver();
    }

    public void load(Uri uri, ImageView imageView, View placeholder) {
        String key = uri.toString();
        imageView.setTag(R.id.tag_thumbnail_key, key);

        Object loadedKey = imageView.getTag(R.id.tag_thumbnail_loaded_key);
        if (key.equals(loadedKey) && imageView.getDrawable() != null) {
            imageView.animate().cancel();
            imageView.setAlpha(1f);
            imageView.setVisibility(View.VISIBLE);
            placeholder.setVisibility(View.GONE);
            return;
        }

        detachViewFromPreviousKey(imageView);

        Bitmap cached = cache.get(key);
        if (cached != null) {
            applyBitmap(imageView, placeholder, key, cached, false);
            return;
        }

        imageView.animate().cancel();
        imageView.setTag(R.id.tag_thumbnail_loaded_key, null);
        imageView.setImageDrawable(null);
        imageView.setVisibility(View.INVISIBLE);
        placeholder.setVisibility(View.VISIBLE);

        CancellationSignal signalToRun = null;
        synchronized (inFlightTargets) {
            viewRequestedKeys.put(imageView, key);
            List<Target> targets = inFlightTargets.get(key);
            if (targets != null) {
                targets.add(new Target(imageView, placeholder));
            } else {
                List<Target> newList = new ArrayList<>();
                newList.add(new Target(imageView, placeholder));
                inFlightTargets.put(key, newList);
                signalToRun = new CancellationSignal();
                inFlightSignals.put(key, signalToRun);
            }
        }

        if (signalToRun == null) {
            return;
        }

        final CancellationSignal signal = signalToRun;
        executor.execute(() -> {
            Bitmap bitmap = null;
            try {
                if (!signal.isCanceled()) {
                    bitmap = contentResolver.loadThumbnail(uri, THUMBNAIL_SIZE, signal);
                    if (bitmap != null) {
                        cache.put(key, bitmap);
                    }
                }
            } catch (OperationCanceledException ignored) {
            } catch (IOException | SecurityException exception) {
                Log.d(TAG, "Thumbnail unavailable for " + key, exception);
            }

            List<Target> targets;
            synchronized (inFlightTargets) {
                targets = inFlightTargets.remove(key);
                inFlightSignals.remove(key);
            }
            if (targets == null) {
                return;
            }
            Bitmap loaded = bitmap;
            mainHandler.post(() -> {
                for (Target target : targets) {
                    if (loaded != null && key.equals(target.imageView.getTag(R.id.tag_thumbnail_key))) {
                        applyBitmap(target.imageView, target.placeholder, key, loaded, true);
                    }
                }
            });
        });
    }

    private void detachViewFromPreviousKey(ImageView imageView) {
        synchronized (inFlightTargets) {
            String previousKey = viewRequestedKeys.remove(imageView);
            if (previousKey == null) {
                return;
            }
            List<Target> targets = inFlightTargets.get(previousKey);
            if (targets != null) {
                Iterator<Target> iterator = targets.iterator();
                while (iterator.hasNext()) {
                    if (iterator.next().imageView == imageView) {
                        iterator.remove();
                    }
                }
                if (targets.isEmpty()) {
                    inFlightTargets.remove(previousKey);
                    CancellationSignal signal = inFlightSignals.remove(previousKey);
                    if (signal != null) {
                        signal.cancel();
                    }
                }
            }
        }
    }

    private static void applyBitmap(
            ImageView imageView,
            View placeholder,
            String key,
            Bitmap bitmap,
            boolean animate) {
        imageView.animate().cancel();
        imageView.setImageBitmap(bitmap);
        imageView.setTag(R.id.tag_thumbnail_loaded_key, key);
        placeholder.setVisibility(View.GONE);
        if (animate) {
            imageView.setAlpha(0f);
            imageView.setVisibility(View.VISIBLE);
            imageView.animate().alpha(1f).setDuration(160L).start();
        } else {
            imageView.setAlpha(1f);
            imageView.setVisibility(View.VISIBLE);
        }
    }

    public void remove(Uri uri) {
        if (uri != null) {
            cache.remove(uri.toString());
        }
    }

    public void shutdown() {
        synchronized (inFlightTargets) {
            for (CancellationSignal signal : inFlightSignals.values()) {
                if (signal != null) {
                    signal.cancel();
                }
            }
            inFlightSignals.clear();
            inFlightTargets.clear();
            viewRequestedKeys.clear();
        }
        executor.shutdownNow();
    }
}
