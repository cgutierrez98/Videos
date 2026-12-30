package com.carlos.videos.player;

import com.carlos.videos.ui.player.VideoActivity;

import android.net.Uri;

import androidx.annotation.Nullable;

/**
 * Strategy interface abstracting video playback engines (native VideoView vs. LibVLC).
 * Keeps VideoActivity decoupled from engine-specific APIs and state checks.
 */
public interface PlaybackEngine {
    public int SCALE_FIT = 0;
    public int SCALE_FILL = 1;
    public int SCALE_STRETCH = 2;

    public interface Listener {
        public void onPrepared(long durationMs, int videoWidth, int videoHeight);

        public void onPlaying();

        public void onPaused();

        public void onDurationChanged(long durationMs);

        public void onProgress(long positionMs, long durationMs);

        public void onCompleted();

        public void onError();
    }

    public boolean isVlc();

    public boolean isPrepared();

    public boolean isPlaying();

    public boolean hasEnded();

    public long getCurrentPositionMs();

    public long getDurationMs();

    public int getVideoWidth();

    public int getVideoHeight();

    /**
     * Loads and prepares the given media URI. Returns false if the engine cannot start it.
     */
    public boolean load(Uri uri, long startPositionMs, boolean isNetworkStream);

    public void play();

    public void pause();

    public void seekTo(long positionMs);

    public void restartFromBeginning();

    public void setSpeed(float speed);

    public void setScaleMode(int scaleMode, int containerWidth, int containerHeight);

    public void setVideoTrackEnabled(boolean enabled);

    public void updateVideoSurfaces();

    public void setDucked(boolean ducked);

    public void reapplyAudioEffects();

    public void release();

    @Nullable
    public org.videolan.libvlc.MediaPlayer getVlcPlayer();

    @Nullable
    public android.media.MediaPlayer getNativePlayer();
}
