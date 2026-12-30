package com.carlos.videos.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.LruCache
import java.util.Locale
import java.util.concurrent.Executors

class SeekPreviewLoader(context: Context) {
    fun interface Callback {
        fun onPreviewReady(bitmap: Bitmap)
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val frameCache = LruCache<String, Bitmap>(36)

    @Volatile
    private var latestRequestedKey: String? = null

    @Volatile
    private var shutDown = false
    private var lastDispatchUptimeMs = 0L
    private var throttledRunnable: Runnable? = null

    fun requestPreview(uri: Uri, positionMs: Long, callback: Callback) {
        if (shutDown || !supportsPreview(uri)) return
        val bucketMs = ((positionMs / BUCKET_STEP_MS) * BUCKET_STEP_MS).coerceAtLeast(0L)
        val cacheKey = "$uri@$bucketMs"
        latestRequestedKey = cacheKey

        val cached = frameCache.get(cacheKey)
        if (cached != null && !cached.isRecycled) {
            throttledRunnable?.let { mainHandler.removeCallbacks(it); throttledRunnable = null }
            callback.onPreviewReady(cached)
            return
        }

        throttledRunnable?.let { mainHandler.removeCallbacks(it); throttledRunnable = null }

        val elapsed = SystemClock.uptimeMillis() - lastDispatchUptimeMs
        if (elapsed >= THROTTLE_MS) {
            dispatchDecode(uri, bucketMs, cacheKey, callback)
        } else {
            throttledRunnable = Runnable {
                throttledRunnable = null
                dispatchDecode(uri, bucketMs, cacheKey, callback)
            }.also { mainHandler.postDelayed(it, THROTTLE_MS - elapsed) }
        }
    }

    private fun dispatchDecode(uri: Uri, bucketMs: Long, cacheKey: String, callback: Callback) {
        if (shutDown || cacheKey != latestRequestedKey) return
        lastDispatchUptimeMs = SystemClock.uptimeMillis()
        executor.execute {
            if (shutDown || cacheKey != latestRequestedKey) return@execute
            var frame: Bitmap? = null
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(appContext, uri)
                frame = retriever.getScaledFrameAtTime(
                    bucketMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    PREVIEW_WIDTH,
                    PREVIEW_HEIGHT
                )
            } catch (_: RuntimeException) {
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
            if (frame != null) {
                frameCache.put(cacheKey, frame)
                val result = frame
                mainHandler.post {
                    if (!shutDown && cacheKey == latestRequestedKey) {
                        callback.onPreviewReady(result)
                    }
                }
            }
        }
    }

    fun cancelPending() {
        latestRequestedKey = null
        throttledRunnable?.let { mainHandler.removeCallbacks(it); throttledRunnable = null }
    }

    fun shutdown() {
        shutDown = true
        cancelPending()
        executor.shutdownNow()
        frameCache.evictAll()
    }

    companion object {
        private const val PREVIEW_WIDTH = 200
        private const val PREVIEW_HEIGHT = 112
        private const val BUCKET_STEP_MS = 2_000L
        private const val THROTTLE_MS = 140L

        @JvmStatic
        fun supportsPreview(uri: Uri?): Boolean {
            uri ?: return false
            val lower = (uri.scheme ?: return true).lowercase(Locale.ROOT)
            return lower != "http" && lower != "https" && lower != "rtsp" && lower != "mms"
        }
    }
}
