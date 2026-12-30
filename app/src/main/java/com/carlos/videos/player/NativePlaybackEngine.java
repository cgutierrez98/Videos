package com.carlos.videos.player;

import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.net.Uri;
import android.os.Handler;
import android.view.View;
import android.widget.VideoView;

import androidx.annotation.Nullable;

/**
 * PlaybackEngine backed by Android's native VideoView / MediaPlayer.
 */
public final class NativePlaybackEngine implements PlaybackEngine {
    private static final long FALLBACK_TIMEOUT_MS = 4000L;

    private final VideoView videoView;
    private final Handler mainHandler;
    private final AudioEqualizerController equalizerController;
    private final VolumeBoostController volumeBoostController;
    private final Listener listener;
    private final Runnable onTimeoutFallback;

    private MediaPlayer nativeMediaPlayer;
    private boolean prepared;
    private boolean ended;
    private boolean ducked;
    private long durationMs;
    private long lastKnownPositionMs;
    private int videoWidth;
    private int videoHeight;
    private float currentSpeed = 1.0f;
    private int currentScaleMode = SCALE_FIT;
    private int containerWidth;
    private int containerHeight;
    private boolean progressLoopActive;
    private long progressIntervalMs = 500L;

    private final Runnable fallbackRunnable;
    private final Runnable progressRunnable = new Runnable() {
        @Override
        public void run() {
            if (!progressLoopActive || !prepared || !videoView.isPlaying()) {
                return;
            }
            int pos = videoView.getCurrentPosition();
            int dur = videoView.getDuration();
            if (pos > 0) {
                lastKnownPositionMs = pos;
            }
            if (dur > 0) {
                durationMs = dur;
            }
            listener.onProgress(lastKnownPositionMs, durationMs);
            mainHandler.postDelayed(this, progressIntervalMs);
        }
    };

    public NativePlaybackEngine(
            VideoView videoView,
            Handler mainHandler,
            AudioEqualizerController equalizerController,
            VolumeBoostController volumeBoostController,
            Listener listener,
            Runnable onTimeoutFallback) {
        this.videoView = videoView;
        this.mainHandler = mainHandler;
        this.equalizerController = equalizerController;
        this.volumeBoostController = volumeBoostController;
        this.listener = listener;
        this.onTimeoutFallback = onTimeoutFallback;
        this.fallbackRunnable = () -> {
            if (!prepared) {
                onTimeoutFallback.run();
            }
        };
        attachViewListeners();
    }

    private void attachViewListeners() {
        videoView.setOnPreparedListener(mp -> {
            mainHandler.removeCallbacks(fallbackRunnable);
            prepared = true;
            ended = false;
            nativeMediaPlayer = mp;
            videoWidth = mp.getVideoWidth();
            videoHeight = mp.getVideoHeight();
            durationMs = Math.max(0L, videoView.getDuration());

            if (lastKnownPositionMs > 0L) {
                videoView.seekTo((int) lastKnownPositionMs);
            }
            applyScaleTransform();
            applySpeed();
            equalizerController.attachToNativePlayer(mp);
            volumeBoostController.attachToNativePlayer(mp);
            volumeBoostController.reapply(mp, null, ducked);
            listener.onPrepared(durationMs, videoWidth, videoHeight);
        });

        videoView.setOnCompletionListener(mp -> {
            stopProgressLoop();
            ended = true;
            lastKnownPositionMs = 0L;
            listener.onCompleted();
        });

        videoView.setOnErrorListener((mp, what, extra) -> {
            mainHandler.removeCallbacks(fallbackRunnable);
            stopProgressLoop();
            listener.onError();
            return true;
        });
    }

    public void setProgressIntervalMs(long intervalMs) {
        this.progressIntervalMs = Math.max(150L, intervalMs);
    }

    public void cancelFallbackTimeout() {
        mainHandler.removeCallbacks(fallbackRunnable);
    }

    @Override
    public boolean isVlc() {
        return false;
    }

    @Override
    public boolean isPrepared() {
        return prepared;
    }

    @Override
    public boolean isPlaying() {
        return prepared && videoView.isPlaying();
    }

    @Override
    public boolean hasEnded() {
        return ended;
    }

    @Override
    public long getCurrentPositionMs() {
        if (prepared) {
            int pos = videoView.getCurrentPosition();
            if (pos >= 0) {
                lastKnownPositionMs = pos;
            }
        }
        return lastKnownPositionMs;
    }

    @Override
    public long getDurationMs() {
        if (prepared) {
            int dur = videoView.getDuration();
            if (dur > 0) {
                durationMs = dur;
            }
        }
        return durationMs;
    }

    @Override
    public int getVideoWidth() {
        return videoWidth;
    }

    @Override
    public int getVideoHeight() {
        return videoHeight;
    }

    @Override
    public boolean load(Uri uri, long startPositionMs, boolean isNetworkStream) {
        if (uri == null || isNetworkStream) {
            return false;
        }
        stopProgressLoop();
        mainHandler.removeCallbacks(fallbackRunnable);
        prepared = false;
        ended = false;
        nativeMediaPlayer = null;
        durationMs = 0L;
        videoWidth = 0;
        videoHeight = 0;
        lastKnownPositionMs = Math.max(0L, startPositionMs);
        videoView.setScaleX(1.0f);
        videoView.setScaleY(1.0f);
        videoView.setTranslationX(0f);
        videoView.setTranslationY(0f);
        videoView.setVisibility(View.VISIBLE);
        videoView.setVideoURI(uri);
        mainHandler.postDelayed(fallbackRunnable, FALLBACK_TIMEOUT_MS);
        return true;
    }

    @Override
    public void play() {
        if (!prepared) {
            return;
        }
        ended = false;
        videoView.start();
        applySpeed();
        startProgressLoop();
        listener.onPlaying();
    }

    @Override
    public void pause() {
        stopProgressLoop();
        if (prepared && videoView.isPlaying()) {
            videoView.pause();
        }
        listener.onPaused();
    }

    @Override
    public void seekTo(long positionMs) {
        long clamped = Math.max(0L, positionMs);
        lastKnownPositionMs = clamped;
        ended = false;
        if (prepared) {
            videoView.seekTo((int) clamped);
        }
    }

    @Override
    public void restartFromBeginning() {
        seekTo(0L);
        play();
    }

    @Override
    public void setSpeed(float speed) {
        this.currentSpeed = speed;
        applySpeed();
    }

    private void applySpeed() {
        if (!prepared || nativeMediaPlayer == null) {
            return;
        }
        try {
            boolean wasPlaying = nativeMediaPlayer.isPlaying();
            PlaybackParams params = nativeMediaPlayer.getPlaybackParams();
            params.setSpeed(currentSpeed);
            nativeMediaPlayer.setPlaybackParams(params);
            if (!wasPlaying && nativeMediaPlayer.isPlaying()) {
                nativeMediaPlayer.pause();
            }
        } catch (IllegalStateException | IllegalArgumentException ignored) {
        }
    }

    @Override
    public void setScaleMode(int scaleMode, int containerWidth, int containerHeight) {
        this.currentScaleMode = scaleMode;
        this.containerWidth = containerWidth;
        this.containerHeight = containerHeight;
        applyScaleTransform();
    }

    private void applyScaleTransform() {
        if (containerWidth <= 0 || containerHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) {
            videoView.setScaleX(1.0f);
            videoView.setScaleY(1.0f);
            return;
        }
        float viewRatio = (float) containerWidth / containerHeight;
        float videoRatio = (float) videoWidth / videoHeight;
        switch (currentScaleMode) {
            case SCALE_FILL:
                float fillScale = videoRatio > viewRatio
                        ? videoRatio / viewRatio
                        : viewRatio / videoRatio;
                videoView.setScaleX(fillScale);
                videoView.setScaleY(fillScale);
                break;
            case SCALE_STRETCH:
                if (videoRatio > viewRatio) {
                    videoView.setScaleX(1.0f);
                    videoView.setScaleY(videoRatio / viewRatio);
                } else {
                    videoView.setScaleX(viewRatio / videoRatio);
                    videoView.setScaleY(1.0f);
                }
                break;
            case SCALE_FIT:
            default:
                videoView.setScaleX(1.0f);
                videoView.setScaleY(1.0f);
                break;
        }
    }

    @Override
    public void setVideoTrackEnabled(boolean enabled) {
        // Not applicable to native VideoView.
    }

    @Override
    public void updateVideoSurfaces() {
        applyScaleTransform();
    }

    @Override
    public void setDucked(boolean ducked) {
        this.ducked = ducked;
        volumeBoostController.reapply(nativeMediaPlayer, null, ducked);
    }

    @Override
    public void reapplyAudioEffects() {
        equalizerController.reapply(nativeMediaPlayer, null);
        volumeBoostController.reapply(nativeMediaPlayer, null, ducked);
    }

    private void startProgressLoop() {
        progressLoopActive = true;
        mainHandler.removeCallbacks(progressRunnable);
        mainHandler.post(progressRunnable);
    }

    private void stopProgressLoop() {
        progressLoopActive = false;
        mainHandler.removeCallbacks(progressRunnable);
    }

    @Override
    public void release() {
        stopProgressLoop();
        mainHandler.removeCallbacks(fallbackRunnable);
        equalizerController.releaseNativeEqualizer();
        volumeBoostController.releaseNativeEnhancer();
        nativeMediaPlayer = null;
        prepared = false;
        ended = false;
        videoView.stopPlayback();
        videoView.setVisibility(View.GONE);
    }

    @Nullable
    @Override
    public org.videolan.libvlc.MediaPlayer getVlcPlayer() {
        return null;
    }

    @Nullable
    @Override
    public MediaPlayer getNativePlayer() {
        return nativeMediaPlayer;
    }
}
