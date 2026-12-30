package com.carlos.videos.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carlos.videos.R
import com.carlos.videos.player.VolumeBoostController
import com.carlos.videos.ui.theme.CinemaBlack
import com.carlos.videos.ui.theme.GraphiteElevated
import com.carlos.videos.ui.theme.GraphiteOutline
import com.carlos.videos.ui.theme.GraphiteSurface
import com.carlos.videos.ui.theme.StudioOffWhite
import com.carlos.videos.ui.theme.TextSecondaryDark
import kotlin.math.roundToInt

private val SheetSpeedOptions = listOf("0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x")
private val EqBandLabels = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedBottomSheet(
    currentSpeedLabel: String,
    onSelectSpeed: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GraphiteSurface,
        contentColor = StudioOffWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.playback_speed),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = StudioOffWhite
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetSpeedOptions.forEachIndexed { idx, label ->
                    val selected = label == currentSpeedLabel
                    Surface(
                        shape = CircleShape,
                        color = if (selected) StudioOffWhite else GraphiteElevated,
                        border = if (selected) null else BorderStroke(0.5.dp, GraphiteOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectSpeed(idx)
                                onDismiss()
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace,
                                color = if (selected) CinemaBlack else StudioOffWhite,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerBottomSheet(
    eqEnabled: Boolean,
    eqPreset: Int,
    eqBands: List<Float>,
    volumeBoostPercent: Int,
    onToggleEq: (Boolean) -> Unit,
    onSelectPreset: (Int) -> Unit,
    onBandChanged: (Int, Float) -> Unit,
    onBoostChanged: (Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val presetNames = listOf(
        R.string.eq_preset_flat,
        R.string.eq_preset_cinema,
        R.string.eq_preset_voice,
        R.string.eq_preset_bass,
        R.string.eq_preset_music,
        R.string.eq_preset_night
    )
    val sliderColors = SliderDefaults.colors(
        thumbColor = StudioOffWhite,
        activeTrackColor = StudioOffWhite,
        inactiveTrackColor = GraphiteOutline
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GraphiteSurface,
        contentColor = StudioOffWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.equalizer_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StudioOffWhite,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onReset) {
                    Text(
                        text = stringResource(R.string.equalizer_reset),
                        color = TextSecondaryDark,
                        fontSize = 12.5.sp
                    )
                }
                Switch(
                    checked = eqEnabled,
                    onCheckedChange = onToggleEq,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = CinemaBlack,
                        checkedTrackColor = StudioOffWhite,
                        uncheckedThumbColor = TextSecondaryDark,
                        uncheckedTrackColor = GraphiteElevated
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Volume boost slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.volume_boost_format, volumeBoostPercent),
                    fontSize = 12.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = StudioOffWhite,
                    modifier = Modifier.weight(1f)
                )
            }
            Slider(
                value = volumeBoostPercent.toFloat(),
                onValueChange = { onBoostChanged(it.roundToInt()) },
                valueRange = VolumeBoostController.MIN_PERCENT.toFloat()..VolumeBoostController.MAX_PERCENT.toFloat(),
                colors = sliderColors
            )

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(thickness = 0.5.dp, color = GraphiteOutline)
            Spacer(modifier = Modifier.height(12.dp))

            // Presets row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                itemsIndexed(presetNames) { idx, nameRes ->
                    val selected = eqEnabled && idx == eqPreset
                    Surface(
                        shape = CircleShape,
                        color = if (selected) StudioOffWhite else GraphiteElevated,
                        border = if (selected) null else BorderStroke(0.5.dp, GraphiteOutline),
                        modifier = Modifier
                            .height(34.dp)
                            .clip(CircleShape)
                            .clickable { onSelectPreset(idx) }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(nameRes),
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) CinemaBlack else StudioOffWhite
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 5-band sliders
            EqBandLabels.forEachIndexed { idx, freqLabel ->
                val db = eqBands.getOrElse(idx) { 0f }.roundToInt()
                val dbText = if (db == 0) {
                    stringResource(R.string.eq_db_zero)
                } else {
                    stringResource(R.string.eq_db_format, db)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = freqLabel,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TextSecondaryDark,
                        modifier = Modifier.widthIn(min = 60.dp)
                    )
                    Slider(
                        value = db.toFloat(),
                        onValueChange = { onBandChanged(idx, it.roundToInt().toFloat()) },
                        valueRange = -12f..12f,
                        colors = sliderColors,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                    )
                    Text(
                        text = dbText,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = StudioOffWhite,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncDelayBottomSheet(
    usingVlc: Boolean,
    audioDelayMs: Int,
    subDelayMs: Int,
    onAdjustAudioDelay: (Int) -> Unit,
    onResetAudioDelay: () -> Unit,
    onAdjustSubDelay: (Int) -> Unit,
    onResetSubDelay: () -> Unit,
    onSwitchToVlc: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GraphiteSurface,
        contentColor = StudioOffWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.sync_delay_title),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = StudioOffWhite
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (!usingVlc) {
                Text(
                    text = stringResource(R.string.switch_to_vlc_sync),
                    fontSize = 13.5.sp,
                    color = TextSecondaryDark
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        onDismiss()
                        onSwitchToVlc()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioOffWhite,
                        contentColor = CinemaBlack
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.switch_to_vlc_action),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                SyncControlRow(
                    label = stringResource(R.string.audio_tracks),
                    delayMs = audioDelayMs,
                    onMinus = { onAdjustAudioDelay(-50) },
                    onReset = onResetAudioDelay,
                    onPlus = { onAdjustAudioDelay(50) }
                )
                Spacer(modifier = Modifier.height(12.dp))
                SyncControlRow(
                    label = stringResource(R.string.subtitle_tracks),
                    delayMs = subDelayMs,
                    onMinus = { onAdjustSubDelay(-50) },
                    onReset = onResetSubDelay,
                    onPlus = { onAdjustSubDelay(50) }
                )
            }
        }
    }
}

@Composable
private fun SyncControlRow(
    label: String,
    delayMs: Int,
    onMinus: () -> Unit,
    onReset: () -> Unit,
    onPlus: () -> Unit
) {
    val valueText = if (delayMs == 0) {
        stringResource(R.string.delay_zero)
    } else {
        stringResource(R.string.delay_ms_format, delayMs)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GraphiteElevated)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = StudioOffWhite
            )
            Text(
                text = valueText,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = TextSecondaryDark
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallStepButton(text = "-50", onClick = onMinus)
            SmallStepButton(text = "0", onClick = onReset)
            SmallStepButton(text = "+50", onClick = onPlus)
        }
    }
}

@Composable
private fun SmallStepButton(text: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = Color(0x22FFFFFF),
        border = BorderStroke(0.5.dp, GraphiteOutline),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = StudioOffWhite,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
