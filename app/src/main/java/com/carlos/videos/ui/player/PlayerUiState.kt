package com.carlos.videos.ui.player

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable

enum class PlayerSheet {
    NONE,
    SPEED,
    EQUALIZER,
    SYNC_DELAY
}

@Immutable
data class PlayerUiState(
    val title: String = "",
    val details: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = true,
    val hasError: Boolean = false,
    val chromeVisible: Boolean = true,
    val controlsLocked: Boolean = false,
    val showUnlockButton: Boolean = false,
    val inPipMode: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val seekStepSeconds: Int = 10,
    val speedLabel: String = "1x",
    val isEqOrBoostActive: Boolean = false,
    val isPipSupported: Boolean = false,
    val isNetworkStream: Boolean = false,
    val isZoomed: Boolean = false,
    val hasPlaylist: Boolean = false,
    val canPrev: Boolean = false,
    val canNext: Boolean = false,
    val sleepBadgeText: String = "",
    val loopBadgeText: String = "",
    val loopVideo: Boolean = false,
    val castingDeviceName: String = "",
    val backgroundAudioActive: Boolean = false,
    val gesturePillText: String = "",
    val isScrubbing: Boolean = false,
    val scrubPreviewTimeMs: Long = 0L,
    val scrubPreviewBitmap: Bitmap? = null,
    val engineLabel: String = "",
    val abStartMs: Long = -1L,
    val abEndMs: Long = -1L,
    val bookmarkPositionsMs: List<Long> = emptyList(),
    val activeSheet: PlayerSheet = PlayerSheet.NONE,
    val eqEnabled: Boolean = false,
    val eqPreset: Int = 0,
    val eqBands: List<Float> = List(5) { 0f },
    val volumeBoostPercent: Int = 100,
    val audioDelayMs: Int = 0,
    val subDelayMs: Int = 0
)

interface PlayerCallbacks {
    fun onBack()
    fun onOpenCast()
    fun onDisconnectCast()
    fun onEnterPip()
    fun onMoreMenuAction(actionId: Int)
    fun onReturnFromBackgroundAudio()
    fun onSleepBadgeClick()
    fun onLoopBadgeClick()
    fun onPrev()
    fun onNext()
    fun onSeekBy(deltaMs: Long)
    fun onTogglePlayPause()
    fun onScrubStart(positionMs: Long)
    fun onScrubChange(positionMs: Long)
    fun onScrubEnd(positionMs: Long)
    fun onLockControls()
    fun onUnlockControls()
    fun onOpenSpeedDialog()
    fun onCycleScaleMode()
    fun onOpenTracksDialog()
    fun onOpenEqualizerDialog()
    fun onToggleOrientation()
    fun onDismissSheet() {}
    fun onSelectSpeedIndex(index: Int) {}
    fun onToggleEq(enabled: Boolean) {}
    fun onSelectEqPreset(preset: Int) {}
    fun onEqBandChanged(bandIndex: Int, gainDb: Float) {}
    fun onVolumeBoostChanged(percent: Int) {}
    fun onResetAudio() {}
    fun onAdjustAudioDelay(deltaMs: Int) {}
    fun onResetAudioDelay() {}
    fun onAdjustSubDelay(deltaMs: Int) {}
    fun onResetSubDelay() {}
    fun onSwitchToVlcForSync() {}
}
