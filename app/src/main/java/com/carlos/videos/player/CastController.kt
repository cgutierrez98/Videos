package com.carlos.videos.player

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.RendererDiscoverer
import org.videolan.libvlc.RendererItem

class CastController(context: Context) {
    fun interface Listener {
        fun onRenderersChanged(renderers: List<RendererItem>)
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val discoverers = mutableListOf<RendererDiscoverer>()
    private val renderers = mutableListOf<RendererItem>()
    private var multicastLock: WifiManager.MulticastLock? = null
    private var activeListener: Listener? = null

    fun startDiscovery(libVlc: LibVLC?, listener: Listener?) {
        stopDiscovery()
        clearDiscoveredRenderers()
        activeListener = listener
        libVlc ?: return
        acquireMulticastLock()

        try {
            val descriptions = RendererDiscoverer.list(libVlc) ?: return
            for (desc in descriptions) {
                val discoverer = RendererDiscoverer(libVlc, desc.name)
                discoverer.setEventListener { event -> onDiscovererEvent(event) }
                if (discoverer.start()) discoverers.add(discoverer) else discoverer.release()
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Unable to start Chromecast/renderer discovery", e)
        }
    }

    private fun onDiscovererEvent(event: RendererDiscoverer.Event) {
        val item = event.item ?: return
        when (event.type) {
            RendererDiscoverer.Event.ItemAdded -> {
                synchronized(renderers) {
                    if (renderers.any { it.name != null && it.name == item.name }) return
                    if (item.retain()) renderers.add(item)
                }
                notifyListener()
            }
            RendererDiscoverer.Event.ItemDeleted -> {
                synchronized(renderers) {
                    val iter = renderers.iterator()
                    while (iter.hasNext()) {
                        val existing = iter.next()
                        if (existing.name != null && existing.name == item.name) {
                            iter.remove()
                            existing.release()
                            break
                        }
                    }
                }
                notifyListener()
            }
        }
    }

    private fun notifyListener() {
        val snapshot = discoveredRenderers
        mainHandler.post { activeListener?.onRenderersChanged(snapshot) }
    }

    val discoveredRenderers: List<RendererItem>
        get() = synchronized(renderers) { renderers.toList() }

    fun stopDiscovery() {
        activeListener = null
        discoverers.forEach {
            try { it.stop(); it.release() } catch (_: Exception) { }
        }
        discoverers.clear()
        releaseMulticastLock()
    }

    private fun clearDiscoveredRenderers() {
        synchronized(renderers) {
            renderers.forEach { try { it.release() } catch (_: Exception) { } }
            renderers.clear()
        }
    }

    fun release() {
        stopDiscovery()
        clearDiscoveredRenderers()
        mainHandler.removeCallbacksAndMessages(null)
    }

    private fun acquireMulticastLock() {
        try {
            val wifiManager = appContext.getSystemService(WifiManager::class.java) ?: return
            if (multicastLock == null) {
                multicastLock = wifiManager.createMulticastLock("VideosCastDiscovery").apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) multicastLock?.acquire()
        } catch (e: Exception) {
            Log.d(TAG, "Unable to acquire Wi-Fi multicast lock", e)
        }
    }

    private fun releaseMulticastLock() {
        try {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "CastController"
    }
}
