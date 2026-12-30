package com.carlos.videos.player;

import android.content.ContentResolver;
import android.net.Uri;
import android.os.Handler;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import android.view.View;

import androidx.annotation.Nullable;

import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.RendererItem;
import org.videolan.libvlc.util.VLCVideoLayout;

import java.io.IOException;

/**
 * PlaybackEngine backed by LibVLC for advanced containers, network streams, Chromecast, and audio mode.
 */
public final class VlcPlaybackEngine implements PlaybackEngine {
    private static final String TAG = "VlcPlaybackEngine";

    public interface LibVlcProvider {
        @Nullable
        public LibVLC getOrCreate();
    }

    private final ContentResolver contentResolver;
    private final VLCVideoLayout vlcLayout;
    private final Handler mainHandler;
    private final LibVlcProvider libVlcProvider;
    private final AudioEqualizerController equalizerController;
    private final VolumeBoostController volumeBoostController;
    private final Listener listener;

    private MediaPlayer vlcPlayer;
    private ParcelFileDescriptor fileDescriptor;
    private Uri currentUri;
    private boolean networkStream;
    private boolean prepared;
    private boolean ended;
    private boolean ducked;
    private boolean videoTrackEnabled = true;
    private long pendingSeekPosition = -1L;
    private long lastKnownPositionMs;
    private long durationMs;
    private float currentSpeed = 1.0f;
    private int currentScaleMode = SCALE_FIT;
    private RendererItem activeRenderer;

    public VlcPlaybackEngine(
            ContentResolver contentResolver,
            VLCVideoLayout vlcLayout,
            Handler mainHandler,
            LibVlcProvider libVlcProvider,
            AudioEqualizerController equalizerController,
            VolumeBoostController volumeBoostController,
            Listener listener) {
        this.contentResolver = contentResolver;
        this.vlcLayout = vlcLayout;
        this.mainHandler = mainHandler;
        this.libVlcProvider = libVlcProvider;
        this.equalizerController = equalizerController;
        this.volumeBoostController = volumeBoostController;
        this.listener = listener;
    }

    public void setActiveRenderer(@Nullable RendererItem renderer) {
        this.activeRenderer = renderer;
        if (vlcPlayer != null && !vlcPlayer.isReleased()) {
            vlcPlayer.setRenderer(renderer);
        }
    }

    @Override
    public boolean isVlc() {
        return true;
    }

    @Override
    public boolean isPrepared() {
        return prepared;
    }

    @Override
    public boolean isPlaying() {
        return vlcPlayer != null && !vlcPlayer.isReleased() && vlcPlayer.isPlaying();
    }

    @Override
    public boolean hasEnded() {
        return ended;
    }

    @Override
    public long getCurrentPositionMs() {
        if (vlcPlayer != null && !vlcPlayer.isReleased()) {
            long time = vlcPlayer.getTime();
            if (time >= 0L) {
                lastKnownPositionMs = time;
            }
        }
        return lastKnownPositionMs;
    }

    @Override
    public long getDurationMs() {
        return durationMs;
    }

    @Override
    public int getVideoWidth() {
        return 0;
    }

    @Override
    public int getVideoHeight() {
        return 0;
    }

    @Override
    public boolean load(Uri uri, long startPositionMs, boolean isNetworkStream) {
        release();
        if (uri == null) {
            return false;
        }
        try {
            LibVLC vlc = libVlcProvider.getOrCreate();
            if (vlc == null) {
                return false;
            }
            if (!isNetworkStream) {
                fileDescriptor = contentResolver.openFileDescriptor(uri, "r");
                if (fileDescriptor == null) {
                    return false;
                }
            }
            currentUri = uri;
            networkStream = isNetworkStream;
            lastKnownPositionMs = Math.max(0L, startPositionMs);
            pendingSeekPosition = lastKnownPositionMs;
            durationMs = 0L;
            ended = false;
            prepared = true;

            vlcLayout.setScaleX(1.0f);
            vlcLayout.setScaleY(1.0f);
            vlcLayout.setTranslationX(0f);
            vlcLayout.setTranslationY(0f);
            vlcLayout.setVisibility(View.VISIBLE);

            vlcPlayer = new MediaPlayer(vlc);
            vlcPlayer.attachViews(vlcLayout, null, false, false);
            if (activeRenderer != null) {
                vlcPlayer.setRenderer(activeRenderer);
            }
            applyScaleMode();
            vlcPlayer.setRate(currentSpeed);
            equalizerController.applyToVlcPlayer(vlcPlayer);
            volumeBoostController.applyToVlcPlayer(vlcPlayer, ducked);

            attachMedia(vlc);
            return true;
        } catch (Exception | LinkageError exception) {
            Log.w(TAG, "Unable to start LibVLC engine", exception);
            release();
            return false;
        }
    }

    private void attachMedia(LibVLC vlc) {
        if (vlcPlayer == null || vlc == null || currentUri == null) {
            return;
        }
        if (!networkStream && fileDescriptor == null) {
            return;
        }
        Media media = networkStream
                ? new Media(vlc, currentUri)
                : new Media(vlc, fileDescriptor.getFileDescriptor());
        vlcPlayer.setMedia(media);
        media.release();
        vlcPlayer.setEventListener(this::handleVlcEvent);
    }

    private void handleVlcEvent(MediaPlayer.Event event) {
        int eventType = event.type;
        long length = eventType == MediaPlayer.Event.LengthChanged ? event.getLengthChanged() : 0L;
        long time = eventType == MediaPlayer.Event.TimeChanged ? event.getTimeChanged() : 0L;

        mainHandler.post(() -> {
            if (vlcPlayer == null || vlcPlayer.isReleased()) {
                return;
            }
            switch (eventType) {
                case MediaPlayer.Event.EncounteredError:
                    listener.onError();
                    break;
                case MediaPlayer.Event.LengthChanged:
                    durationMs = Math.max(0L, length);
                    if (durationMs > 0L) {
                        listener.onDurationChanged(durationMs);
                    }
                    break;
                case MediaPlayer.Event.TimeChanged:
                    lastKnownPositionMs = Math.max(0L, time);
                    listener.onProgress(lastKnownPositionMs, durationMs);
                    break;
                case MediaPlayer.Event.Playing:
                    ended = false;
                    if (pendingSeekPosition > 0L) {
                        vlcPlayer.setTime(pendingSeekPosition);
                        pendingSeekPosition = -1L;
                    }
                    if (!videoTrackEnabled) {
                        vlcPlayer.setVideoTrackEnabled(false);
                    }
                    equalizerController.applyToVlcPlayer(vlcPlayer);
                    volumeBoostController.applyToVlcPlayer(vlcPlayer, ducked);
                    listener.onPlaying();
                    break;
                case MediaPlayer.Event.Paused:
                case MediaPlayer.Event.Stopped:
                    listener.onPaused();
                    break;
                case MediaPlayer.Event.EndReached:
                    ended = true;
                    lastKnownPositionMs = 0L;
                    listener.onCompleted();
                    break;
                default:
                    break;
            }
        });
    }

    @Override
    public void play() {
        if (vlcPlayer != null && !vlcPlayer.isReleased()) {
            ended = false;
            vlcPlayer.play();
        }
    }

    @Override
    public void pause() {
        if (vlcPlayer != null && !vlcPlayer.isReleased() && vlcPlayer.isPlaying()) {
            vlcPlayer.pause();
        }
    }

    @Override
    public void seekTo(long positionMs) {
        long clamped = Math.max(0L, positionMs);
        lastKnownPositionMs = clamped;
        if (vlcPlayer == null || vlcPlayer.isReleased()) {
            return;
        }
        if (ended) {
            pendingSeekPosition = clamped;
            restartFromBeginning();
            return;
        }
        vlcPlayer.setTime(clamped);
    }

    @Override
    public void restartFromBeginning() {
        if (vlcPlayer == null || vlcPlayer.isReleased() || currentUri == null) {
            return;
        }
        LibVLC vlc = libVlcProvider.getOrCreate();
        if (vlc == null) {
            listener.onError();
            return;
        }
        ended = false;
        lastKnownPositionMs = 0L;
        if (pendingSeekPosition < 0L) {
            pendingSeekPosition = 0L;
        }
        releaseFd();
        try {
            if (!networkStream) {
                fileDescriptor = contentResolver.openFileDescriptor(currentUri, "r");
                if (fileDescriptor == null) {
                    listener.onError();
                    return;
                }
            }
            if (activeRenderer != null) {
                vlcPlayer.setRenderer(activeRenderer);
            }
            attachMedia(vlc);
            vlcPlayer.setRate(currentSpeed);
            applyScaleMode();
            equalizerController.applyToVlcPlayer(vlcPlayer);
            volumeBoostController.applyToVlcPlayer(vlcPlayer, ducked);
            vlcPlayer.play();
        } catch (Exception exception) {
            Log.w(TAG, "Unable to restart VLC media", exception);
            listener.onError();
        }
    }

    @Override
    public void setSpeed(float speed) {
        this.currentSpeed = speed;
        if (vlcPlayer != null && !vlcPlayer.isReleased()) {
            vlcPlayer.setRate(speed);
        }
    }

    @Override
    public void setScaleMode(int scaleMode, int containerWidth, int containerHeight) {
        this.currentScaleMode = scaleMode;
        applyScaleMode();
    }

    private void applyScaleMode() {
        if (vlcPlayer == null || vlcPlayer.isReleased()) {
            return;
        }
        switch (currentScaleMode) {
            case SCALE_FILL:
                vlcPlayer.setVideoScale(MediaPlayer.ScaleType.SURFACE_FILL);
                break;
            case SCALE_STRETCH:
                vlcPlayer.setVideoScale(MediaPlayer.ScaleType.SURFACE_FIT_SCREEN);
                break;
            case SCALE_FIT:
            default:
                vlcPlayer.setVideoScale(MediaPlayer.ScaleType.SURFACE_BEST_FIT);
                break;
        }
    }

    @Override
    public void setVideoTrackEnabled(boolean enabled) {
        this.videoTrackEnabled = enabled;
        if (vlcPlayer != null && !vlcPlayer.isReleased()) {
            vlcPlayer.setVideoTrackEnabled(enabled);
        }
    }

    @Override
    public void updateVideoSurfaces() {
        if (vlcPlayer != null && !vlcPlayer.isReleased()) {
            vlcPlayer.updateVideoSurfaces();
        }
    }

    @Override
    public void setDucked(boolean ducked) {
        this.ducked = ducked;
        volumeBoostController.applyToVlcPlayer(vlcPlayer, ducked);
    }

    @Override
    public void reapplyAudioEffects() {
        equalizerController.applyToVlcPlayer(vlcPlayer);
        volumeBoostController.applyToVlcPlayer(vlcPlayer, ducked);
    }

    private void releaseFd() {
        if (fileDescriptor != null) {
            try {
                fileDescriptor.close();
            } catch (IOException ignored) {
            }
            fileDescriptor = null;
        }
    }

    @Override
    public void release() {
        if (vlcPlayer != null) {
            vlcPlayer.stop();
            vlcPlayer.detachViews();
            vlcPlayer.release();
            vlcPlayer = null;
        }
        releaseFd();
        prepared = false;
        ended = false;
        vlcLayout.setVisibility(View.GONE);
    }

    @Nullable
    @Override
    public MediaPlayer getVlcPlayer() {
        return vlcPlayer;
    }

    @Nullable
    @Override
    public android.media.MediaPlayer getNativePlayer() {
        return null;
    }
}
