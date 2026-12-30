package com.carlos.videos.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carlos.videos.R
import com.carlos.videos.data.LibraryPreferences
import com.carlos.videos.ui.theme.VideosThemeDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    settings: SettingsSheetState,
    onSelectTheme: (Int) -> Unit,
    onSelectSeekStep: (Int) -> Unit,
    onToggleSwapGestures: (Boolean) -> Unit,
    onToggleAutoPip: (Boolean) -> Unit,
    onManagePin: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = VideosThemeDefaults.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Theme selector
            SettingsSectionLabel(stringResource(R.string.setting_theme_title))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val options = listOf(
                    LibraryPreferences.THEME_SYSTEM to R.string.theme_system,
                    LibraryPreferences.THEME_DARK to R.string.theme_dark,
                    LibraryPreferences.THEME_LIGHT to R.string.theme_light
                )
                options.forEach { (mode, labelRes) ->
                    SettingsPillOption(
                        label = stringResource(labelRes),
                        selected = settings.themeMode == mode,
                        onClick = { onSelectTheme(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Seek step selector
            SettingsSectionLabel(stringResource(R.string.setting_seek_step_title))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(5, 10, 15, 30).forEach { sec ->
                    SettingsPillOption(
                        label = "${sec}s",
                        selected = settings.seekStepSeconds == sec,
                        onClick = { onSelectSeekStep(sec) },
                        modifier = Modifier.weight(1f),
                        monospace = true
                    )
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.outline)

            // Toggles
            SettingsSwitchRow(
                label = stringResource(R.string.setting_swap_gestures),
                checked = settings.swapGestures,
                onCheckedChange = onToggleSwapGestures
            )
            SettingsSwitchRow(
                label = stringResource(R.string.setting_auto_pip),
                checked = settings.autoPip,
                onCheckedChange = onToggleAutoPip
            )

            HorizontalDivider(thickness = 0.5.dp, color = colors.outline)

            // Private vault PIN
            SettingsActionRow(
                title = stringResource(
                    if (settings.hasPrivatePin) R.string.pin_configured_status else R.string.pin_not_configured_status
                ),
                actionLabel = stringResource(
                    if (settings.hasPrivatePin) R.string.change_pin else R.string.pin_set_title
                ),
                onClick = onManagePin
            )

            // Backup export/import
            SettingsSectionLabel(stringResource(R.string.backup_section_title))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsPillOption(
                    label = stringResource(R.string.export_backup),
                    selected = false,
                    onClick = { onDismiss(); onExportBackup() },
                    modifier = Modifier.weight(1f)
                )
                SettingsPillOption(
                    label = stringResource(R.string.import_backup),
                    selected = false,
                    onClick = { onDismiss(); onImportBackup() },
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.outline)

            // Version & Updates
            SettingsActionRow(
                title = stringResource(R.string.current_version_format, settings.versionName),
                actionLabel = stringResource(R.string.check_updates_button),
                onClick = { onDismiss(); onCheckUpdates() },
                monospace = true
            )
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SettingsPillOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    monospace: Boolean = false
) {
    val colors = VideosThemeDefaults.colors
    Surface(
        shape = CircleShape,
        color = if (selected) colors.accent else colors.bannerBackground,
        border = if (selected) null else BorderStroke(0.5.dp, colors.outline),
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.onAccent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = VideosThemeDefaults.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = colors.bannerBackground
            )
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    actionLabel: String,
    onClick: () -> Unit,
    monospace: Boolean = false
) {
    val colors = VideosThemeDefaults.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.padding(4.dp))
        TextButton(onClick = onClick) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = colors.accentText
            )
        }
    }
}
