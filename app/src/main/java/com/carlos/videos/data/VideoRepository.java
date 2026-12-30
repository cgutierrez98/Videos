package com.carlos.videos.data;

import com.carlos.videos.R;
import com.carlos.videos.ui.player.VideoActivity;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Log;

import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.interfaces.IMedia;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class VideoRepository {
    private static final String TAG = "VideoRepository";
    private static final String[] VIDEO_COLUMNS = {
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.RELATIVE_PATH
    };

    public interface DurationResolvedListener {
        public void onDurationResolved(Uri uri, long durationMs);
    }

    public static final class SingleVideoMetadata {
        public final String title;
        public final long sizeBytes;

        public SingleVideoMetadata(String title, long sizeBytes) {
            this.title = title;
            this.sizeBytes = sizeBytes;
        }
    }

    private final Context appContext;
    private final ContentResolver contentResolver;
    private final LibraryPreferences preferences;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService durationExecutor = Executors.newSingleThreadExecutor();
    private final Map<String, Long> resolvedDurations = new ConcurrentHashMap<>();
    private final Set<String> loadingDurations = Collections.synchronizedSet(new HashSet<>());
    private LibVLC sharedLibVlc;

    public VideoRepository(Context context, LibraryPreferences preferences) {
        this.appContext = context.getApplicationContext();
        this.contentResolver = appContext.getContentResolver();
        this.preferences = preferences;
    }

    public List<VideoItem> queryAllVideos() {
        List<VideoItem> result = new ArrayList<>();
        try (Cursor cursor = contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                VIDEO_COLUMNS,
                null,
                null,
                null)) {
            if (cursor == null) {
                throw new IllegalStateException("MediaStore returned no cursor");
            }

            int idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID);
            int nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME);
            int durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION);
            int sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE);
            int dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED);
            int bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME);
            int widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH);
            int heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT);
            int mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE);
            int pathCol = cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH);

            String fallbackName = appContext.getString(R.string.app_name);
            while (cursor.moveToNext()) {
                long id = cursor.getLong(idCol);
                Uri uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id);
                String title = getStringOrDefault(cursor, nameCol, fallbackName);
                long durationMs = getLongOrZero(cursor, durationCol);
                long sizeBytes = getLongOrZero(cursor, sizeCol);
                long dateAdded = getLongOrZero(cursor, dateCol);
                String bucket = getStringOrDefault(cursor, bucketCol, "");
                int width = getIntOrZero(cursor, widthCol);
                int height = getIntOrZero(cursor, heightCol);
                String mimeType = getStringOrDefault(cursor, mimeCol, "");
                String relativePath = getStringOrDefault(cursor, pathCol, "");
                result.add(new VideoItem(
                        uri, title, durationMs, sizeBytes, dateAdded,
                        bucket, width, height, mimeType, relativePath));
            }
        }
        return result;
    }

    public SingleVideoMetadata querySingleMetadata(Uri uri) {
        String title = uri.getLastPathSegment();
        long sizeBytes = 0L;
        try (Cursor cursor = contentResolver.query(
                uri,
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE},
                null,
                null,
                null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int titleIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (titleIndex >= 0 && !cursor.isNull(titleIndex)) {
                    title = cursor.getString(titleIndex);
                }
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    sizeBytes = cursor.getLong(sizeIndex);
                }
            }
        } catch (RuntimeException exception) {
            Log.w(TAG, "Unable to read metadata for video: " + uri, exception);
        }
        return new SingleVideoMetadata(title, sizeBytes);
    }

    public long getEffectiveDuration(VideoItem item) {
        if (item.durationMs > 0L) {
            return item.durationMs;
        }
        String key = item.uri.toString();
        Long cached = resolvedDurations.get(key);
        if (cached != null) {
            return cached;
        }
        long learned = preferences.getLearnedDuration(key);
        if (learned > 0L) {
            resolvedDurations.put(key, learned);
            return learned;
        }
        return 0L;
    }

    public void resolveDurationIfNeeded(VideoItem item, DurationResolvedListener listener) {
        if (getEffectiveDuration(item) > 0L) {
            return;
        }
        String key = item.uri.toString();
        if (resolvedDurations.containsKey(key) || !loadingDurations.add(key)) {
            return;
        }
        durationExecutor.execute(() -> {
            long length = 0L;
            try {
                length = extractWithRetriever(item.uri);
                if (length <= 0L && VideoActivity.isVlcFormat(item.title)) {
                    length = extractWithVlc(item.uri);
                }
                if (length > 0L) {
                    resolvedDurations.put(key, length);
                    preferences.saveLearnedDuration(key, length);
                    long resolved = length;
                    mainHandler.post(() -> listener.onDurationResolved(item.uri, resolved));
                } else {
                    resolvedDurations.put(key, 0L);
                }
            } finally {
                loadingDurations.remove(key);
            }
        });
    }

    private long extractWithRetriever(Uri uri) {
        try (MediaMetadataRetriever retriever = new MediaMetadataRetriever()) {
            retriever.setDataSource(appContext, uri);
            String durationStr = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (durationStr != null) {
                return Long.parseLong(durationStr);
            }
        } catch (Exception ignored) {
        }
        return 0L;
    }

    private long extractWithVlc(Uri uri) {
        Media media = null;
        try (ParcelFileDescriptor fd = contentResolver.openFileDescriptor(uri, "r")) {
            if (fd == null) {
                return 0L;
            }
            LibVLC vlc = getOrCreateLibVlc();
            if (vlc == null) {
                return 0L;
            }
            media = new Media(vlc, fd.getFileDescriptor());
            media.parseAsync(IMedia.Parse.ParseLocal, 2000);
            for (int i = 0; i < 20 && !media.isParsed(); i++) {
                if (Thread.currentThread().isInterrupted()) {
                    return 0L;
                }
                Thread.sleep(100);
            }
            return Math.max(0L, media.getDuration());
        } catch (Exception | LinkageError exception) {
            Log.d(TAG, "Unable to read duration via VLC for " + uri, exception);
            return 0L;
        } finally {
            if (media != null) {
                media.release();
            }
        }
    }

    private synchronized LibVLC getOrCreateLibVlc() {
        if (sharedLibVlc == null) {
            try {
                sharedLibVlc = new LibVLC(appContext, new ArrayList<>());
            } catch (Exception | LinkageError exception) {
                Log.w(TAG, "Unable to initialize LibVLC for metadata", exception);
                return null;
            }
        }
        return sharedLibVlc;
    }

    public void release() {
        durationExecutor.shutdownNow();
        synchronized (this) {
            if (sharedLibVlc != null) {
                sharedLibVlc.release();
                sharedLibVlc = null;
            }
        }
    }

    private static String getStringOrDefault(Cursor cursor, int col, String fallback) {
        if (col < 0 || cursor.isNull(col)) {
            return fallback;
        }
        String value = cursor.getString(col);
        return value == null ? fallback : value;
    }

    private static long getLongOrZero(Cursor cursor, int col) {
        if (col < 0 || cursor.isNull(col)) {
            return 0L;
        }
        return Math.max(0L, cursor.getLong(col));
    }

    private static int getIntOrZero(Cursor cursor, int col) {
        if (col < 0 || cursor.isNull(col)) {
            return 0;
        }
        return Math.max(0, cursor.getInt(col));
    }
}
