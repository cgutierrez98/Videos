package com.carlos.videos.ui.player

import android.view.View
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.carlos.videos.R
import com.carlos.videos.ui.theme.CinemaBlack
import com.carlos.videos.ui.theme.StudioOffWhite
import com.carlos.videos.util.VideoDurationFormatter
import kotlin.math.roundToInt

private val GlassFill = Color(0x990A0A0C)
private val GlassFillStrong = Color(0xCC0A0A0C)
private val GlassBorder = Color(0x28FFFFFF)

@Composable
fun PlayerScreen(
    state: PlayerUiState,
    videoContainer: FrameLayout,
    onAttachSurfaceTouch: (View) -> Unit,
    callbacks: PlayerCallbacks
) {
    val showChrome = state.chromeVisible && !state.controlsLocked && !state.inPipMode
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Video surface host (contains VideoView + VLCVideoLayout managed by PlaybackEngine)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                onAttachSurfaceTouch(videoContainer)
                videoContainer
            }
        )

        // Buffering spinner
        if (state.isBuffering && !state.inPipMode) {
            CircularProgressIndicator(
                color = StudioOffWhite,
                strokeWidth = 2.5.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(42.dp)
            )
        }

        // Unified non-overlapping overlay stack (hidden entirely in PiP)
        if (!state.inPipMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 74.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.sleepBadgeText.isNotEmpty() || state.loopBadgeText.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.sleepBadgeText.isNotEmpty()) {
                            OverlayPill(
                                text = state.sleepBadgeText,
                                modifier = Modifier.clickable(onClick = callbacks::onSleepBadgeClick)
                            )
                        }
                        if (state.loopBadgeText.isNotEmpty()) {
                            OverlayPill(
                                text = state.loopBadgeText,
                                modifier = Modifier.clickable(onClick = callbacks::onLoopBadgeClick)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = state.castingDeviceName.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = GlassFillStrong,
                        border = BorderStroke(0.5.dp, GlassBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CastConnected, null, tint = StudioOffWhite, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.cast_connected_to, state.castingDeviceName),
                                color = StudioOffWhite,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 190.dp)
                            )
                            TextButton(onClick = callbacks::onDisconnectCast) {
                                Text(
                                    text = stringResource(R.string.cast_disconnect),
                                    color = StudioOffWhite,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = state.backgroundAudioActive) {
                    Surface(
                        shape = CircleShape,
                        color = GlassFillStrong,
                        border = BorderStroke(0.5.dp, GlassBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Headphones, null, tint = StudioOffWhite, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.background_audio_active),
                                color = StudioOffWhite,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            TextButton(onClick = callbacks::onReturnFromBackgroundAudio) {
                                Text(
                                    text = stringResource(R.string.return_to_video),
                                    color = StudioOffWhite,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = state.gesturePillText.isNotEmpty(),
                    enter = fadeIn(tween(110)),
                    exit = fadeOut(tween(180))
                ) {
                    GestureHudOverlay(text = state.gesturePillText)
                }
            }
        }

        // Top Header Chrome
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            PlayerHeaderBar(state = state, callbacks = callbacks)
        }

        // Center Controls
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            CenterPlaybackControls(state = state, callbacks = callbacks)
        }

        // Floating Scrubbing Thumbnail Preview
        AnimatedVisibility(
            visible = state.isScrubbing && !state.inPipMode,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(100)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 126.dp)
        ) {
            ScrubPreviewCard(
                timeMs = state.scrubPreviewTimeMs,
                bitmap = state.scrubPreviewBitmap
            )
        }

        // Floating "Next video" CTA in the last 10 seconds of a playlist item
        val showNextPrompt = !state.inPipMode &&
                state.hasPlaylist &&
                state.canNext &&
                state.durationMs > 15_000L &&
                (state.durationMs - state.currentPositionMs) in 1..10_000L &&
                !state.isScrubbing
        AnimatedVisibility(
            visible = showNextPrompt,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 18.dp, bottom = if (showChrome) 118.dp else 28.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = StudioOffWhite,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = callbacks::onNext)
            ) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.next_video),
                        color = CinemaBlack,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = null,
                        tint = CinemaBlack,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Bottom Controls Chrome
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            PlayerBottomControls(state = state, callbacks = callbacks)
        }

        // Unlock button when controls are locked
        AnimatedVisibility(
            visible = state.controlsLocked && state.showUnlockButton && !state.inPipMode,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 18.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = GlassFillStrong,
                border = BorderStroke(0.5.dp, Color(0x55FFFFFF))
            ) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        callbacks.onUnlockControls()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = stringResource(R.string.unlock_controls),
                        tint = StudioOffWhite
                    )
                }
            }
        }

        // Playback Error Overlay
        if (state.hasError && !state.inPipMode) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp),
                shape = RoundedCornerShape(18.dp),
                color = GlassFillStrong,
                border = BorderStroke(0.5.dp, Color(0x66FF453A))
            ) {
                Text(
                    text = stringResource(R.string.video_playback_error),
                    color = StudioOffWhite,
                    fontSize = 14.5.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp)
                )
            }
        }

        // Native Compose Bottom Sheets
        if (!state.inPipMode) {
            when (state.activeSheet) {
                PlayerSheet.SPEED -> SpeedBottomSheet(
                    currentSpeedLabel = state.speedLabel,
                    onSelectSpeed = callbacks::onSelectSpeedIndex,
                    onDismiss = callbacks::onDismissSheet
                )
                PlayerSheet.EQUALIZER -> EqualizerBottomSheet(
                    eqEnabled = state.eqEnabled,
                    eqPreset = state.eqPreset,
                    eqBands = state.eqBands,
                    volumeBoostPercent = state.volumeBoostPercent,
                    onToggleEq = callbacks::onToggleEq,
                    onSelectPreset = callbacks::onSelectEqPreset,
                    onBandChanged = callbacks::onEqBandChanged,
                    onBoostChanged = callbacks::onVolumeBoostChanged,
                    onReset = callbacks::onResetAudio,
                    onDismiss = callbacks::onDismissSheet
                )
                PlayerSheet.SYNC_DELAY -> SyncDelayBottomSheet(
                    usingVlc = state.engineLabel == "VLC",
                    audioDelayMs = state.audioDelayMs,
                    subDelayMs = state.subDelayMs,
                    onAdjustAudioDelay = callbacks::onAdjustAudioDelay,
                    onResetAudioDelay = callbacks::onResetAudioDelay,
                    onAdjustSubDelay = callbacks::onAdjustSubDelay,
                    onResetSubDelay = callbacks::onResetSubDelay,
                    onSwitchToVlc = callbacks::onSwitchToVlcForSync,
                    onDismiss = callbacks::onDismissSheet
                )
                PlayerSheet.NONE -> Unit
            }
        }
    }
}

@Composable
private fun PlayerHeaderBar(state: PlayerUiState, callbacks: PlayerCallbacks) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xCC000000), Color.Transparent)
                )
            )
            .statusBarsPadding()
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 22.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = callbacks::onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = StudioOffWhite
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp)
        ) {
            Text(
                text = state.title.ifEmpty { stringResource(R.string.app_name) },
                color = StudioOffWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (state.details.isNotEmpty() || state.engineLabel.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (state.details.isNotEmpty()) {
                        Text(
                            text = state.details,
                            color = Color(0xB8F5F5F7),
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 11.5.sp,
                            maxLines = 1
                        )
                    }
                    if (state.engineLabel.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0x28FFFFFF)
                        ) {
                            Text(
                                text = state.engineLabel,
                                color = StudioOffWhite,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
        IconButton(onClick = callbacks::onOpenCast) {
            val connected = state.castingDeviceName.isNotEmpty()
            Icon(
                imageVector = if (connected) Icons.Default.CastConnected else Icons.Default.Cast,
                contentDescription = stringResource(R.string.cast_button_desc),
                tint = if (connected) StudioOffWhite else Color(0xCCF5F5F7),
                modifier = Modifier.size(22.dp)
            )
        }
        if (state.isPipSupported) {
            IconButton(onClick = callbacks::onEnterPip) {
                Icon(
                    imageVector = Icons.Default.PictureInPictureAlt,
                    contentDescription = stringResource(R.string.enter_pip),
                    tint = Color(0xCCF5F5F7),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Default.MoreHoriz,
                    contentDescription = stringResource(R.string.more_player_options),
                    tint = StudioOffWhite
                )
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                if (state.isZoomed) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.reset_zoom)) },
                        onClick = { menuExpanded = false; callbacks.onMoreMenuAction(10) }
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.bookmarks_menu)) },
                    onClick = { menuExpanded = false; callbacks.onMoreMenuAction(8) }
                )
                if (!state.isNetworkStream) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.capture_frame)) },
                        onClick = { menuExpanded = false; callbacks.onMoreMenuAction(9) }
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.background_audio)) },
                    onClick = { menuExpanded = false; callbacks.onMoreMenuAction(1) }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sleep_timer)) },
                    onClick = { menuExpanded = false; callbacks.onMoreMenuAction(2) }
                )
                DropdownMenuItem(
                    text = {
                        val mark = if (state.loopVideo) " ✓" else ""
                        Text(stringResource(R.string.loop_video) + mark)
                    },
                    onClick = { menuExpanded = false; callbacks.onMoreMenuAction(3) }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.ab_loop_title)) },
                    onClick = { menuExpanded = false; callbacks.onMoreMenuAction(4) }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.load_external_subtitles)) },
                    onClick = { menuExpanded = false; callbacks.onMoreMenuAction(5) }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sync_delay_title)) },
                    onClick = { menuExpanded = false; callbacks.onMoreMenuAction(6) }
                )
                if (!state.isNetworkStream) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share_video)) },
                        onClick = { menuExpanded = false; callbacks.onMoreMenuAction(7) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CenterPlaybackControls(state: PlayerUiState, callbacks: PlayerCallbacks) {
    val stepMs = state.seekStepSeconds * 1000L
    val haptics = LocalHapticFeedback.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        if (state.hasPlaylist) {
            Surface(
                shape = CircleShape,
                color = GlassFill,
                border = BorderStroke(0.5.dp, GlassBorder),
                modifier = Modifier.alpha(if (state.canPrev) 1f else 0.35f)
            ) {
                IconButton(
                    onClick = callbacks::onPrev,
                    enabled = state.canPrev,
                    modifier = Modifier.size(46.dp)
                ) {
                    Icon(
                        Icons.Default.SkipPrevious,
                        stringResource(R.string.previous_video),
                        tint = StudioOffWhite
                    )
                }
            }
        }
        Surface(
            shape = CircleShape,
            color = GlassFill,
            border = BorderStroke(0.5.dp, GlassBorder),
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    callbacks.onSeekBy(-stepMs)
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "-${state.seekStepSeconds}s",
                    color = StudioOffWhite,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = StudioOffWhite,
            modifier = Modifier.size(68.dp)
        ) {
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    callbacks.onTogglePlayPause()
                },
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.play_pause),
                    tint = CinemaBlack,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = GlassFill,
            border = BorderStroke(0.5.dp, GlassBorder),
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    callbacks.onSeekBy(stepMs)
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "+${state.seekStepSeconds}s",
                    color = StudioOffWhite,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
        }
        if (state.hasPlaylist) {
            Surface(
                shape = CircleShape,
                color = GlassFill,
                border = BorderStroke(0.5.dp, GlassBorder),
                modifier = Modifier.alpha(if (state.canNext) 1f else 0.35f)
            ) {
                IconButton(
                    onClick = callbacks::onNext,
                    enabled = state.canNext,
                    modifier = Modifier.size(46.dp)
                ) {
                    Icon(
                        Icons.Default.SkipNext,
                        stringResource(R.string.next_video),
                        tint = StudioOffWhite
                    )
                }
            }
        }
    }
}

@Composable
private fun ScrubPreviewCard(timeMs: Long, bitmap: android.graphics.Bitmap?) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = GlassFillStrong,
        border = BorderStroke(0.5.dp, Color(0x44FFFFFF))
    ) {
        Column(
            modifier = Modifier.padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (bitmap != null && !bitmap.isRecycled) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 152.dp, height = 86.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            }
            Text(
                text = VideoDurationFormatter.format(timeMs),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = StudioOffWhite,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun PlayerBottomControls(state: PlayerUiState, callbacks: PlayerCallbacks) {
    val displayedPos = if (state.isScrubbing) state.scrubPreviewTimeMs else state.currentPositionMs
    val sliderFraction = if (state.durationMs > 0L) {
        (displayedPos.toFloat() / state.durationMs).coerceIn(0f, 1f)
    } else 0f
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0xD9000000))
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = VideoDurationFormatter.format(displayedPos),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                color = StudioOffWhite,
                modifier = Modifier.widthIn(min = 48.dp)
            )
            SlimCinemaScrubber(
                fraction = sliderFraction,
                durationMs = state.durationMs,
                abStartMs = state.abStartMs,
                abEndMs = state.abEndMs,
                bookmarkPositionsMs = state.bookmarkPositionsMs,
                enabled = state.durationMs > 0L,
                isScrubbing = state.isScrubbing,
                onScrubStart = { f -> callbacks.onScrubStart((f * state.durationMs).toLong()) },
                onScrubChange = { f -> callbacks.onScrubChange((f * state.durationMs).toLong()) },
                onScrubEnd = { f -> callbacks.onScrubEnd((f * state.durationMs).toLong()) },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
            )
            Text(
                text = if (state.durationMs > 0L) VideoDurationFormatter.format(state.durationMs) else "0:00",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                color = Color(0xB8F5F5F7),
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = 48.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        // Floating frosted pill toolbar
        Surface(
            shape = CircleShape,
            color = GlassFill,
            border = BorderStroke(0.5.dp, GlassBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    callbacks.onLockControls()
                }) {
                    Icon(
                        Icons.Default.LockOpen,
                        stringResource(R.string.lock_controls),
                        tint = StudioOffWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = state.speedLabel,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    color = StudioOffWhite,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (state.speedLabel != "1.0x" && state.speedLabel != "1x") Color(0x33FFFFFF) else Color.Transparent)
                        .clickable(onClick = callbacks::onOpenSpeedDialog)
                        .padding(horizontal = 11.dp, vertical = 7.dp)
                )
                IconButton(onClick = callbacks::onCycleScaleMode) {
                    Icon(
                        Icons.Default.AspectRatio,
                        stringResource(R.string.aspect_ratio),
                        tint = StudioOffWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = callbacks::onOpenTracksDialog) {
                    Icon(
                        Icons.Default.Subtitles,
                        stringResource(R.string.tracks_title),
                        tint = StudioOffWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = callbacks::onOpenEqualizerDialog) {
                    Icon(
                        Icons.Default.Equalizer,
                        stringResource(R.string.equalizer_title),
                        tint = if (state.isEqOrBoostActive) StudioOffWhite else Color(0xB8F5F5F7),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = callbacks::onToggleOrientation) {
                    Icon(
                        Icons.Default.ScreenRotation,
                        stringResource(R.string.rotate_screen),
                        tint = StudioOffWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SlimCinemaScrubber(
    fraction: Float,
    durationMs: Long,
    abStartMs: Long,
    abEndMs: Long,
    bookmarkPositionsMs: List<Long>,
    enabled: Boolean,
    isScrubbing: Boolean,
    onScrubStart: (Float) -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackHeight by animateDpAsState(
        targetValue = if (isScrubbing) 6.dp else 3.5.dp,
        animationSpec = tween(120),
        label = "scrubber_height"
    )
    val thumbSize by animateDpAsState(
        targetValue = if (isScrubbing) 14.dp else 9.dp,
        animationSpec = tween(120),
        label = "thumb_size"
    )
    var lastFraction by remember { mutableFloatStateOf(fraction) }

    BoxWithConstraints(
        modifier = modifier
            .height(28.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    lastFraction = f
                    onScrubStart(f)
                    onScrubEnd(f)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        lastFraction = f
                        onScrubStart(f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        lastFraction = f
                        onScrubChange(f)
                    },
                    onDragEnd = { onScrubEnd(lastFraction) },
                    onDragCancel = { onScrubEnd(lastFraction) }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val thumbPx = with(density) { thumbSize.toPx() }
        val offsetX = ((widthPx - thumbPx) * fraction.coerceIn(0f, 1f)).roundToInt()

        // Track background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(CircleShape)
                .background(Color(0x40FFFFFF))
        )
        // A-B loop segment highlight
        if (durationMs > 0L && abStartMs >= 0L && abEndMs > abStartMs) {
            val startF = (abStartMs.toFloat() / durationMs).coerceIn(0f, 1f)
            val endF = (abEndMs.toFloat() / durationMs).coerceIn(startF, 1f)
            val startPx = (widthPx * startF).roundToInt()
            val segWidthDp = with(density) { ((endF - startF) * widthPx).coerceAtLeast(2f).toDp() }
            Box(
                modifier = Modifier
                    .offset { IntOffset(startPx, 0) }
                    .width(segWidthDp)
                    .height(trackHeight)
                    .clip(CircleShape)
                    .background(Color(0xAAFFFFFF))
            )
        }
        // Active progress
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(trackHeight)
                .clip(CircleShape)
                .background(StudioOffWhite)
        )
        // Bookmark marker dots
        if (durationMs > 0L && bookmarkPositionsMs.isNotEmpty()) {
            val dotPx = with(density) { 4.dp.toPx() }
            bookmarkPositionsMs.forEach { posMs ->
                val f = (posMs.toFloat() / durationMs).coerceIn(0f, 1f)
                val dotX = ((widthPx - dotPx) * f).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(dotX, 0) }
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(Color(0xE6FFFFFF))
                )
            }
        }
        // Minimal thumb
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX, 0) }
                .size(thumbSize)
                .clip(CircleShape)
                .background(StudioOffWhite)
        )
    }
}

@Composable
private fun GestureHudOverlay(text: String) {
    val percentMatch = remember(text) { Regex("""(\d{1,3})\s*%""").find(text) }
    val percentValue = percentMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 100)
    val lower = text.lowercase()
    val isVolume = lower.contains("vol")
    val isBrightness = lower.contains("brill") || lower.contains("bright")

    if (percentValue != null && (isVolume || isBrightness)) {
        Surface(
            shape = CircleShape,
            color = GlassFillStrong,
            border = BorderStroke(0.5.dp, Color(0x40FFFFFF))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isVolume) Icons.AutoMirrored.Filled.VolumeUp else Icons.Default.BrightnessMedium,
                    contentDescription = null,
                    tint = StudioOffWhite,
                    modifier = Modifier.size(18.dp)
                )
                Box(
                    modifier = Modifier
                        .width(88.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color(0x40FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(percentValue / 100f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(StudioOffWhite)
                    )
                }
                Text(
                    text = "$percentValue%",
                    color = StudioOffWhite,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    modifier = Modifier.widthIn(min = 34.dp),
                    textAlign = TextAlign.End
                )
            }
        }
    } else {
        OverlayPill(text = text, strong = true)
    }
}

@Composable
private fun OverlayPill(
    text: String,
    modifier: Modifier = Modifier,
    strong: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = if (strong) GlassFillStrong else GlassFill,
        border = BorderStroke(0.5.dp, if (strong) Color(0x40FFFFFF) else GlassBorder)
    ) {
        Text(
            text = text,
            color = StudioOffWhite,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}
