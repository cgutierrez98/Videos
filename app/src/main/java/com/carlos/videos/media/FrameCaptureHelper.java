package com.carlos.videos.media;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.provider.MediaStore;
import android.util.Log;
import android.view.PixelCopy;
import android.widget.VideoView;

import androidx.annotation.Nullable;

import java.io.OutputStream;
import java.util.concurrent.ExecutorService;

public final class FrameCaptureHelper {
    private static final String TAG = "FrameCaptureHelper";

    public interface Callback {
        public void onComplete(boolean success);
    }

    private FrameCaptureHelper() {
    }

    public static void captureAndSave(
            Context context,
            Uri videoUri,
            long positionMs,
            @Nullable VideoView videoView,
            ExecutorService executor,
            Handler mainHandler,
            Callback callback) {
        Context appContext = context.getApplicationContext();
        executor.execute(() -> {
            Bitmap frame = extractFrameWithRetriever(appContext, videoUri, positionMs);
            if (frame != null) {
                boolean saved = saveBitmapToGallery(appContext.getContentResolver(), frame);
                frame.recycle();
                mainHandler.post(() -> callback.onComplete(saved));
                return;
            }
            mainHandler.post(() -> tryPixelCopyFallback(
                    appContext, videoView, executor, mainHandler, callback));
        });
    }

    private static Bitmap extractFrameWithRetriever(Context context, Uri videoUri, long positionMs) {
        long timeUs = Math.max(0L, positionMs) * 1000L;
        try (MediaMetadataRetriever retriever = new MediaMetadataRetriever()) {
            retriever.setDataSource(context, videoUri);
            Bitmap bitmap = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST);
            if (bitmap == null) {
                bitmap = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            }
            return bitmap;
        } catch (Exception exception) {
            Log.d(TAG, "Retriever frame capture failed", exception);
            return null;
        }
    }

    private static void tryPixelCopyFallback(
            Context appContext,
            @Nullable VideoView videoView,
            ExecutorService executor,
            Handler mainHandler,
            Callback callback) {
        if (videoView == null
                || videoView.getWidth() <= 0
                || videoView.getHeight() <= 0
                || !videoView.getHolder().getSurface().isValid()) {
            callback.onComplete(false);
            return;
        }
        Bitmap bitmap = Bitmap.createBitmap(
                videoView.getWidth(),
                videoView.getHeight(),
                Bitmap.Config.ARGB_8888);
        try {
            PixelCopy.request(videoView, bitmap, copyResult -> {
                if (copyResult != PixelCopy.SUCCESS) {
                    bitmap.recycle();
                    callback.onComplete(false);
                    return;
                }
                executor.execute(() -> {
                    boolean saved = saveBitmapToGallery(appContext.getContentResolver(), bitmap);
                    bitmap.recycle();
                    mainHandler.post(() -> callback.onComplete(saved));
                });
            }, mainHandler);
        } catch (IllegalArgumentException exception) {
            bitmap.recycle();
            callback.onComplete(false);
        }
    }

    private static boolean saveBitmapToGallery(ContentResolver resolver, Bitmap bitmap) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, "Videos_" + System.currentTimeMillis() + ".jpg");
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Videos");
        values.put(MediaStore.Images.Media.IS_PENDING, 1);

        Uri imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (imageUri == null) {
            return false;
        }
        try (OutputStream out = resolver.openOutputStream(imageUri)) {
            if (out == null || !bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) {
                resolver.delete(imageUri, null, null);
                return false;
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.Images.Media.IS_PENDING, 0);
            resolver.update(imageUri, done, null, null);
            return true;
        } catch (Exception exception) {
            Log.w(TAG, "Unable to save captured frame", exception);
            resolver.delete(imageUri, null, null);
            return false;
        }
    }
}
