package com.carlos.videos.player;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.RendererDiscoverer;
import org.videolan.libvlc.RendererItem;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class CastController {
    private static final String TAG = "CastController";

    public interface Listener {
        public void onRenderersChanged(List<RendererItem> renderers);
    }

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<RendererDiscoverer> discoverers = new ArrayList<>();
    private final List<RendererItem> discoveredRenderers = new ArrayList<>();
    private WifiManager.MulticastLock multicastLock;
    private Listener activeListener;

    public CastController(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public void startDiscovery(LibVLC libVlc, Listener listener) {
        stopDiscovery();
        clearDiscoveredRenderers();
        activeListener = listener;
        if (libVlc == null) {
            return;
        }
        acquireMulticastLock();

        try {
            RendererDiscoverer.Description[] descriptions = RendererDiscoverer.list(libVlc);
            if (descriptions == null) {
                return;
            }
            for (RendererDiscoverer.Description description : descriptions) {
                RendererDiscoverer discoverer = new RendererDiscoverer(libVlc, description.name);
                discoverer.setEventListener(event -> onDiscovererEvent(event));
                if (discoverer.start()) {
                    discoverers.add(discoverer);
                } else {
                    discoverer.release();
                }
            }
        } catch (Exception | LinkageError exception) {
            Log.w(TAG, "Unable to start Chromecast/renderer discovery", exception);
        }
    }

    private void onDiscovererEvent(RendererDiscoverer.Event event) {
        RendererItem item = event.getItem();
        if (item == null) {
            return;
        }
        if (event.type == RendererDiscoverer.Event.ItemAdded) {
            synchronized (discoveredRenderers) {
                for (RendererItem existing : discoveredRenderers) {
                    if (existing.name != null && existing.name.equals(item.name)) {
                        return;
                    }
                }
                if (item.retain()) {
                    discoveredRenderers.add(item);
                }
            }
            notifyListener();
        } else if (event.type == RendererDiscoverer.Event.ItemDeleted) {
            synchronized (discoveredRenderers) {
                Iterator<RendererItem> iterator = discoveredRenderers.iterator();
                while (iterator.hasNext()) {
                    RendererItem existing = iterator.next();
                    if (existing.name != null && existing.name.equals(item.name)) {
                        iterator.remove();
                        existing.release();
                        break;
                    }
                }
            }
            notifyListener();
        }
    }

    private void notifyListener() {
        List<RendererItem> snapshot = getDiscoveredRenderers();
        mainHandler.post(() -> {
            if (activeListener != null) {
                activeListener.onRenderersChanged(snapshot);
            }
        });
    }

    public List<RendererItem> getDiscoveredRenderers() {
        synchronized (discoveredRenderers) {
            return new ArrayList<>(discoveredRenderers);
        }
    }

    public void stopDiscovery() {
        activeListener = null;
        for (RendererDiscoverer discoverer : discoverers) {
            try {
                discoverer.stop();
                discoverer.release();
            } catch (Exception ignored) {
            }
        }
        discoverers.clear();
        releaseMulticastLock();
    }

    private void clearDiscoveredRenderers() {
        synchronized (discoveredRenderers) {
            for (RendererItem item : discoveredRenderers) {
                try {
                    item.release();
                } catch (Exception ignored) {
                }
            }
            discoveredRenderers.clear();
        }
    }

    public void release() {
        stopDiscovery();
        clearDiscoveredRenderers();
        mainHandler.removeCallbacksAndMessages(null);
    }

    private void acquireMulticastLock() {
        try {
            WifiManager wifiManager = appContext.getSystemService(WifiManager.class);
            if (wifiManager != null) {
                if (multicastLock == null) {
                    multicastLock = wifiManager.createMulticastLock("VideosCastDiscovery");
                    multicastLock.setReferenceCounted(false);
                }
                if (!multicastLock.isHeld()) {
                    multicastLock.acquire();
                }
            }
        } catch (Exception exception) {
            Log.d(TAG, "Unable to acquire Wi-Fi multicast lock", exception);
        }
    }

    private void releaseMulticastLock() {
        try {
            if (multicastLock != null && multicastLock.isHeld()) {
                multicastLock.release();
            }
        } catch (Exception ignored) {
        }
    }
}
