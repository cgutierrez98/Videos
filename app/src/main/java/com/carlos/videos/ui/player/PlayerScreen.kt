package com.carlos.videos.ui.player

import android.view.View
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.carlos.videos.R
import com.carlos.videos.ui.theme.ElectricLime
import com.carlos.videos.ui.theme.Obsidian
import com.carlos.videos.ui.theme.OffWhite
import com.carlos.videos.util.VideoDurationFormatter
import org.videolan.libvlc.util.VLCVideoLayout

@Composable
fun PlayerScreen(
    state: PlayerUiState,
    videoContainer: FrameLayout,
    onAttachSurfaceTouch: (View) -> Unit,
    callbacks: PlayerCallbacks
) {
    val showChrome = state.chromeVisible && !state.controlsLocked && !state.inPipMode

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
                color = OffWhite,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp)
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
                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xCC111112)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CastConnected, null, tint = ElectricLime, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.cast_connected_to, state.castingDeviceName),
                                color = OffWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 190.dp)
                            )
                            TextButton(onClick = callbacks::onDisconnectCast) {
                                Text(
                                    text = stringResource(R.string.cast_disconnect),
                                    color = ElectricLime,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = state.backgroundAudioActive) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xCC111112)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Headphones, null, tint = ElectricLime, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.background_audio_active),
                                color = OffWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = callbacks::onReturnFromBackgroundAudio) {
                                Text(
                                    text = stringResource(R.string.return_to_video),
                                    color = ElectricLime,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = state.gesturePillText.isNotEmpty(),
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(180))
                ) {
                    OverlayPill(text = state.gesturePillText, accentBorder = true)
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
                .padding(bottom = 118.dp)
        ) {
            ScrubPreviewCard(
                timeMs = state.scrubPreviewTimeMs,
                bitmap = state.scrubPreviewBitmap
            )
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
                .padding(start = 16.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xAA111112),
                border = BorderStroke(1.dp, ElectricLime.copy(alpha = 0.5f))
            ) {
                IconButton(
                    onClick = callbacks::onUnlockControls,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = stringResource(R.string.unlock_controls),
                        tint = ElectricLime
                    )
                }
            }
        }

        // Playback Error Overlay
        if (state.hasError && !state.inPipMode) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color(0xEE111112),
                border = BorderStroke(1.dp, Color(0x55FF5252))
            ) {
                Text(
                    text = stringResource(R.string.video_playback_error),
                    color = OffWhite,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(20.dp)
                )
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
                    colors = listOf(Color(0xD9000000), Color.Transparent)
                )
            )
            .statusBarsPadding()
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = callbacks::onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = OffWhite
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp)
        ) {
            Text(
                text = state.title.ifEmpty { stringResource(R.string.app_name) },
                color = OffWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (state.details.isNotEmpty()) {
                Text(
                    text = state.details,
                    color = Color(0xFFD0D5E2),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }
        IconButton(onClick = callbacks::onOpenCast) {
            val connected = state.castingDeviceName.isNotEmpty()
            Icon(
                imageVector = if (connected) Icons.Default.CastConnected else Icons.Default.Cast,
                contentDescription = stringResource(R.string.cast_button_desc),
                tint = if (connected) ElectricLime else OffWhite
            )
        }
        if (state.isPipSupported) {
            IconButton(onClick = callbacks::onEnterPip) {
                Icon(
                    imageVector = Icons.Default.PictureInPictureAlt,
                    contentDescription = stringResource(R.string.enter_pip),
                    tint = OffWhite
                )
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.more_player_options),
                    tint = OffWhite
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
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (state.hasPlaylist) {
            Surface(
                shape = CircleShape,
                color = Color(0x99111112),
                modifier = Modifier.alpha(if (state.canPrev) 1f else 0.35f)
            ) {
                IconButton(
                    onClick = callbacks::onPrev,
                    enabled = state.canPrev,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.SkipPrevious, stringResource(R.string.previous_video), tint = OffWhite)
                }
            }
        }
        Surface(
            shape = CircleShape,
            color = Color(0x99111112),
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .clickable { callbacks.onSeekBy(-stepMs) }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "-${state.seekStepSeconds}",
                    color = OffWhite,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = Color(0xC0111112),
            border = BorderStroke(1.5.dp, ElectricLime.copy(alpha = 0.7f))
        ) {
            IconButton(
                onClick = callbacks::onTogglePlayPause,
                modifier = Modifier.size(66.dp)
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.play_pause),
                    tint = ElectricLime,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = Color(0x99111112),
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .clickable { callbacks.onSeekBy(stepMs) }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "+${state.seekStepSeconds}",
                    color = OffWhite,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
        if (state.hasPlaylist) {
            Surface(
                shape = CircleShape,
                color = Color(0x99111112),
                modifier = Modifier.alpha(if (state.canNext) 1f else 0.35f)
            ) {
                IconButton(
                    onClick = callbacks::onNext,
                    enabled = state.canNext,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.SkipNext, stringResource(R.string.next_video), tint = OffWhite)
                }
            }
        }
    }
}

@Composable
private fun ScrubPreviewCard(timeMs: Long, bitmap: android.graphics.Bitmap?) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xEE111112),
        border = BorderStroke(1.dp, ElectricLime)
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
                        .size(width = 144.dp, height = 81.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
            }
            Text(
                text = VideoDurationFormatter.format(timeMs),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = ElectricLime,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0xE6000000))
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = VideoDurationFormatter.format(displayedPos),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = OffWhite,
                modifier = Modifier.widthIn(min = 46.dp)
            )
            Slider(
                value = sliderFraction,
                onValueChange = { fraction ->
                    val target = (fraction * state.durationMs).toLong()
                    if (!state.isScrubbing) callbacks.onScrubStart(target)
                    else callbacks.onScrubChange(target)
                },
                onValueChangeFinished = {
                    callbacks.onScrubEnd(state.scrubPreviewTimeMs)
                },
                enabled = state.durationMs > 0L,
                colors = SliderDefaults.colors(
                    thumbColor = ElectricLime,
                    activeTrackColor = ElectricLime,
                    inactiveTrackColor = Color(0x4DFFFFFF)
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            )
            Text(
                text = if (state.durationMs > 0L) VideoDurationFormatter.format(state.durationMs) else "0:00",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = Color(0xFFD0D5E2),
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = 46.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = callbacks::onLockControls) {
                Icon(Icons.Default.LockOpen, stringResource(R.string.lock_controls), tint = OffWhite)
            }
            Text(
                text = state.speedLabel,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = OffWhite,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = callbacks::onOpenSpeedDialog)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )
            IconButton(onClick = callbacks::onCycleScaleMode) {
                Icon(Icons.Default.AspectRatio, stringResource(R.string.aspect_ratio), tint = OffWhite)
            }
            IconButton(onClick = callbacks::onOpenTracksDialog) {
                Icon(Icons.Default.Subtitles, stringResource(R.string.tracks_title), tint = OffWhite)
            }
            IconButton(onClick = callbacks::onOpenEqualizerDialog) {
                Icon(
                    Icons.Default.Equalizer,
                    stringResource(R.string.equalizer_title),
                    tint = if (state.isEqOrBoostActive) ElectricLime else OffWhite
                )
            }
            IconButton(onClick = callbacks::onToggleOrientation) {
                Icon(Icons.Default.ScreenRotation, stringResource(R.string.rotate_screen), tint = OffWhite)
            }
        }
    }
}

@Composable
private fun OverlayPill(
    text: String,
    modifier: Modifier = Modifier,
    accentBorder: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = Color(0xCC111112),
        border = if (accentBorder) BorderStroke(1.dp, ElectricLime.copy(alpha = 0.5f)) else null
    ) {
        Text(
            text = text,
            color = OffWhite,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}
