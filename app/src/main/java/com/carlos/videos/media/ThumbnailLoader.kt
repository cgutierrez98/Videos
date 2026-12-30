package com.carlos.videos.media

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.OperationCanceledException
import android.util.Log
import android.util.LruCache
import android.util.Size
import android.view.View
import android.widget.ImageView
import com.carlos.videos.R
import java.io.IOException
import java.util.WeakHashMap
import java.util.concurrent.Executors

class ThumbnailLoader(context: Context) {
    private data class Target(val imageView: ImageView, val placeholder: View)

    private val contentResolver = context.applicationContext.contentResolver
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newFixedThreadPool(3)
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int = maxOf(1, bitmap.byteCount / 1024)
    }
    private val inFlightTargets = mutableMapOf<String, MutableList<Target>>()
    private val inFlightSignals = mutableMapOf<String, CancellationSignal>()
    private val viewRequestedKeys = WeakHashMap<ImageView, String>()

    fun load(uri: Uri, imageView: ImageView, placeholder: View) {
        val key = uri.toString()
        imageView.setTag(R.id.tag_thumbnail_key, key)

        val loadedKey = imageView.getTag(R.id.tag_thumbnail_loaded_key)
        if (key == loadedKey && imageView.drawable != null) {
            imageView.animate().cancel()
            imageView.alpha = 1f
            imageView.visibility = View.VISIBLE
            placeholder.visibility = View.GONE
            return
        }

        detachViewFromPreviousKey(imageView)

        val cached = cache.get(key)
        if (cached != null) {
            applyBitmap(imageView, placeholder, key, cached, animate = false)
            return
        }

        imageView.animate().cancel()
        imageView.setTag(R.id.tag_thumbnail_loaded_key, null)
        imageView.setImageDrawable(null)
        imageView.visibility = View.INVISIBLE
        placeholder.visibility = View.VISIBLE

        var signalToRun: CancellationSignal? = null
        synchronized(inFlightTargets) {
            viewRequestedKeys[imageView] = key
            val existing = inFlightTargets[key]
            if (existing != null) {
                existing.add(Target(imageView, placeholder))
            } else {
                inFlightTargets[key] = mutableListOf(Target(imageView, placeholder))
                signalToRun = CancellationSignal().also { inFlightSignals[key] = it }
            }
        }

        val signal = signalToRun ?: return
        executor.execute {
            var bitmap: Bitmap? = null
            try {
                if (!signal.isCanceled) {
                    bitmap = contentResolver.loadThumbnail(uri, THUMBNAIL_SIZE, signal)
                    if (bitmap != null) {
                        cache.put(key, bitmap)
                    }
                }
            } catch (_: OperationCanceledException) {
            } catch (e: IOException) {
                Log.d(TAG, "Thumbnail unavailable for $key", e)
            } catch (e: SecurityException) {
                Log.d(TAG, "Thumbnail unavailable for $key", e)
            }

            val targets = synchronized(inFlightTargets) {
                inFlightSignals.remove(key)
                inFlightTargets.remove(key)
            } ?: return@execute

            val loaded = bitmap
            mainHandler.post {
                for (target in targets) {
                    if (loaded != null && key == target.imageView.getTag(R.id.tag_thumbnail_key)) {
                        applyBitmap(target.imageView, target.placeholder, key, loaded, animate = true)
                    }
                }
            }
        }
    }

    private fun detachViewFromPreviousKey(imageView: ImageView) {
        synchronized(inFlightTargets) {
            val previousKey = viewRequestedKeys.remove(imageView) ?: return
            val targets = inFlightTargets[previousKey] ?: return
            targets.removeAll { it.imageView === imageView }
            if (targets.isEmpty()) {
                inFlightTargets.remove(previousKey)
                inFlightSignals.remove(previousKey)?.cancel()
            }
        }
    }

    fun remove(uri: Uri?) {
        if (uri != null) {
            cache.remove(uri.toString())
        }
    }

    fun shutdown() {
        synchronized(inFlightTargets) {
            inFlightSignals.values.forEach { it.cancel() }
            inFlightSignals.clear()
            inFlightTargets.clear()
            viewRequestedKeys.clear()
        }
        executor.shutdownNow()
    }

    companion object {
        private const val TAG = "ThumbnailLoader"
        private val THUMBNAIL_SIZE = Size(320, 180)

        private fun applyBitmap(
            imageView: ImageView,
            placeholder: View,
            key: String,
            bitmap: Bitmap,
            animate: Boolean
        ) {
            imageView.animate().cancel()
            imageView.setImageBitmap(bitmap)
            imageView.setTag(R.id.tag_thumbnail_loaded_key, key)
            placeholder.visibility = View.GONE
            if (animate) {
                imageView.alpha = 0f
                imageView.visibility = View.VISIBLE
                imageView.animate().alpha(1f).setDuration(160L).start()
            } else {
                imageView.alpha = 1f
                imageView.visibility = View.VISIBLE
            }
        }
    }
}
