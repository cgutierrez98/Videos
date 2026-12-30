package com.carlos.videos.player;

import com.carlos.videos.data.LibraryPreferences;

import android.media.audiofx.LoudnessEnhancer;
import android.util.Log;

import org.videolan.libvlc.MediaPlayer;

public final class VolumeBoostController {
    private static final String TAG = "VolumeBoost";
    public static final int MIN_PERCENT = 100;
    public static final int MAX_PERCENT = 200;

    private final LibraryPreferences preferences;
    private int boostPercent;
    private LoudnessEnhancer loudnessEnhancer;

    public VolumeBoostController(LibraryPreferences preferences) {
        this.preferences = preferences;
        this.boostPercent = preferences.getVolumeBoostPercent();
    }

    public int getBoostPercent() {
        return boostPercent;
    }

    public void setBoostPercent(int percent) {
        this.boostPercent = Math.max(MIN_PERCENT, Math.min(MAX_PERCENT, percent));
        preferences.setVolumeBoostPercent(this.boostPercent);
    }

    public boolean isBoostActive() {
        return boostPercent > MIN_PERCENT;
    }

    public void attachToNativePlayer(android.media.MediaPlayer mediaPlayer) {
        releaseNativeEnhancer();
        if (mediaPlayer == null) {
            return;
        }
        try {
            int sessionId = mediaPlayer.getAudioSessionId();
            if (sessionId == 0) {
                return;
            }
            loudnessEnhancer = new LoudnessEnhancer(sessionId);
            applyNativeGain();
        } catch (RuntimeException exception) {
            Log.w(TAG, "Unable to attach LoudnessEnhancer", exception);
            releaseNativeEnhancer();
        }
    }

    public void applyToVlcPlayer(MediaPlayer vlcPlayer, boolean ducked) {
        if (vlcPlayer == null || vlcPlayer.isReleased()) {
            return;
        }
        try {
            int targetVolume = ducked ? 30 : boostPercent;
            vlcPlayer.setVolume(targetVolume);
        } catch (RuntimeException exception) {
            Log.w(TAG, "Unable to set VLC volume", exception);
        }
    }

    public void reapply(
            android.media.MediaPlayer nativePlayer,
            MediaPlayer vlcPlayer,
            boolean ducked) {
        if (vlcPlayer != null) {
            applyToVlcPlayer(vlcPlayer, ducked);
        } else if (nativePlayer != null) {
            try {
                float vol = ducked ? 0.25f : 1.0f;
                nativePlayer.setVolume(vol, vol);
            } catch (IllegalStateException ignored) {
            }
            if (loudnessEnhancer == null && boostPercent > MIN_PERCENT) {
                attachToNativePlayer(nativePlayer);
            } else {
                applyNativeGain();
            }
        }
    }

    private void applyNativeGain() {
        if (loudnessEnhancer == null) {
            return;
        }
        try {
            int gainMb = Math.round((boostPercent - MIN_PERCENT) * 12f);
            if (gainMb <= 0) {
                loudnessEnhancer.setTargetGain(0);
                loudnessEnhancer.setEnabled(false);
            } else {
                loudnessEnhancer.setTargetGain(gainMb);
                loudnessEnhancer.setEnabled(true);
            }
        } catch (RuntimeException exception) {
            Log.w(TAG, "Unable to update LoudnessEnhancer gain", exception);
        }
    }

    public void releaseNativeEnhancer() {
        if (loudnessEnhancer != null) {
            try {
                loudnessEnhancer.release();
            } catch (RuntimeException ignored) {
            }
            loudnessEnhancer = null;
        }
    }
}
