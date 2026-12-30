package com.carlos.videos.ui.library

import android.content.Context
import android.content.DialogInterface
import android.graphics.Typeface
import android.text.InputType
import android.text.TextUtils
import android.text.format.DateUtils
import android.text.format.Formatter
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.carlos.videos.R
import com.carlos.videos.data.BookmarkAndStreamStore
import com.carlos.videos.data.LibraryPreferences
import com.carlos.videos.data.StorageTelemetryAnalyzer
import com.carlos.videos.data.VideoItem
import com.carlos.videos.security.PrivateVaultAuth
import com.carlos.videos.util.VideoDurationFormatter
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlin.math.roundToInt

object LibraryDialogs {
    fun interface TextCallback {
        fun onTextSubmitted(value: String)
    }

    fun interface StreamCallback {
        fun onPlayStream(url: String, title: String)
    }

    private fun buildOutlinedInput(
        context: Context,
        hintRes: Int,
        initialText: String?,
        inputType: Int
    ): Pair<TextInputLayout, TextInputEditText> {
        val til = TextInputLayout(context, null, com.google.android.material.R.attr.textInputStyle).apply {
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            val corner = dp(context, 8).toFloat()
            setBoxCornerRadii(corner, corner, corner, corner)
            hint = context.getString(hintRes)
        }
        val editText = TextInputEditText(til.context).apply {
            this.inputType = inputType
            isSingleLine = true
            setTextColor(ContextCompat.getColor(context, R.color.library_text_primary))
            if (initialText != null) {
                setText(initialText)
                setSelection(initialText.length)
            }
        }
        til.addView(editText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return til to editText
    }

    @JvmStatic
    fun showSingleInputDialog(
        context: Context,
        titleRes: Int,
        hintRes: Int,
        initialText: String?,
        callback: TextCallback
    ) {
        val (til, input) = buildOutlinedInput(
            context, hintRes, initialText,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        )
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val hPad = dp(context, 20)
            setPadding(hPad, dp(context, 12), hPad, dp(context, 4))
            addView(til)
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(titleRes)
            .setView(container)
            .setPositiveButton(R.string.save) { _, _ ->
                callback.onTextSubmitted(input.text?.toString().orEmpty())
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    @JvmStatic
    fun showNetworkStreamDialog(
        context: Context,
        store: BookmarkAndStreamStore,
        callback: StreamCallback
    ) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val hPad = dp(context, 20)
            setPadding(hPad, dp(context, 12), hPad, dp(context, 8))
        }
        val scrollView = ScrollView(context).apply { addView(root) }
        val (til, input) = buildOutlinedInput(
            context, R.string.network_stream_hint, "",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        )
        root.addView(til)

        var dialogRef: AlertDialog? = null
        val recents = store.recentStreams
        if (recents.isNotEmpty()) {
            val headerRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(context, 14)
                }
            }
            val listContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            headerRow.addView(TextView(context).apply {
                setText(R.string.recent_streams_label)
                setTextColor(ContextCompat.getColor(context, R.color.library_text_secondary))
                textSize = 12f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                isAllCaps = true
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            headerRow.addView(TextView(context).apply {
                setText(R.string.clear_recent_streams)
                setTextColor(ContextCompat.getColor(context, R.color.library_accent_text))
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(context, 8), dp(context, 6), dp(context, 4), dp(context, 6))
                setOnClickListener {
                    store.clearRecentStreams()
                    headerRow.visibility = View.GONE
                    listContainer.visibility = View.GONE
                }
            })
            root.addView(headerRow)

            val ripple = TypedValue()
            context.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
            recents.take(8).forEach { entry ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(ripple.resourceId)
                    setPadding(dp(context, 6), dp(context, 8), dp(context, 6), dp(context, 8))
                    addView(TextView(context).apply {
                        text = entry.title
                        setTextColor(ContextCompat.getColor(context, R.color.library_text_primary))
                        textSize = 14f
                        setTypeface(null, Typeface.BOLD)
                        isSingleLine = true
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    addView(TextView(context).apply {
                        text = entry.url
                        setTextColor(ContextCompat.getColor(context, R.color.library_text_secondary))
                        textSize = 11f
                        typeface = Typeface.MONOSPACE
                        isSingleLine = true
                        ellipsize = TextUtils.TruncateAt.MIDDLE
                    })
                    setOnClickListener {
                        store.recordStream(entry.url, entry.title, System.currentTimeMillis())
                        dialogRef?.dismiss()
                        callback.onPlayStream(entry.url, entry.title)
                    }
                }
                listContainer.addView(row)
            }
            root.addView(listContainer)
        }

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.open_network_stream)
            .setView(scrollView)
            .setPositiveButton(R.string.play_stream_action, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialogRef = dialog
        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val url = input.text?.toString()?.trim().orEmpty()
                if (!BookmarkAndStreamStore.isValidStreamUrl(url)) {
                    til.error = context.getString(R.string.network_stream_invalid)
                    return@setOnClickListener
                }
                til.error = null
                val title = BookmarkAndStreamStore.deriveStreamTitle(url)
                store.recordStream(url, title, System.currentTimeMillis())
                dialog.dismiss()
                callback.onPlayStream(url, title)
            }
        }
        dialog.show()
    }

    @JvmStatic
    fun showStorageTelemetryDialog(
        context: Context,
        report: StorageTelemetryAnalyzer.TelemetryReport,
        onFilterLarge: Runnable,
        onFilterDuplicates: Runnable
    ) {
        val message = StringBuilder().apply {
            append(
                context.getString(
                    R.string.telemetry_summary_format,
                    report.totalCount,
                    Formatter.formatFileSize(context, report.totalBytes),
                    VideoDurationFormatter.format(report.totalDurationMs),
                    report.largeVideos.size,
                    report.duplicateCandidates.size
                )
            )
            if (report.folderStats.isNotEmpty()) {
                append("\n\n").append(context.getString(R.string.telemetry_folders_header))
                report.folderStats.take(8).forEach { stat ->
                    append('\n').append(
                        context.getString(
                            R.string.telemetry_folder_line,
                            stat.folderName,
                            Formatter.formatFileSize(context, stat.totalBytes),
                            stat.videoCount,
                            stat.sharePercent
                        )
                    )
                }
            }
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.storage_telemetry_title)
            .setMessage(message.toString())
            .setPositiveButton(R.string.close, null)
            .apply {
                if (report.largeVideos.isNotEmpty()) {
                    setNeutralButton(R.string.telemetry_filter_large) { _, _ -> onFilterLarge.run() }
                }
                if (report.duplicateCandidates.isNotEmpty()) {
                    setNegativeButton(R.string.telemetry_filter_duplicates) { _, _ -> onFilterDuplicates.run() }
                }
            }
            .show()
    }

    @JvmStatic
    fun showVideoDetailsDialog(context: Context, item: VideoItem, effectiveDurationMs: Long) {
        val unknown = context.getString(R.string.unknown_value)
        val duration = if (effectiveDurationMs > 0L) VideoDurationFormatter.format(effectiveDurationMs) else unknown
        val resolution = item.resolutionLabel.ifEmpty { unknown }
        val folder = item.bucketName.ifEmpty { unknown }
        val format = item.extensionLabel.ifEmpty { unknown }
        val path = item.relativePath.ifEmpty { unknown }
        val date = if (item.dateAddedSeconds > 0L) {
            DateUtils.formatDateTime(
                context, item.dateAddedSeconds * 1000L,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME
            )
        } else unknown

        val body = buildString {
            appendLine(context.getString(R.string.detail_name, item.title))
            appendLine(context.getString(R.string.detail_folder, folder))
            appendLine(context.getString(R.string.detail_duration, duration))
            appendLine(context.getString(R.string.detail_size, Formatter.formatFileSize(context, item.sizeBytes)))
            appendLine(context.getString(R.string.detail_resolution, resolution))
            appendLine(context.getString(R.string.detail_format, format))
            appendLine(context.getString(R.string.detail_date, date))
            append(context.getString(R.string.detail_path, path))
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.video_details_title)
            .setMessage(body)
            .setPositiveButton(R.string.close, null)
            .show()
    }

    @JvmStatic
    fun showSettingsDialog(
        activity: AppCompatActivity,
        preferences: LibraryPreferences,
        currentVersionName: String,
        onExportBackup: Runnable,
        onImportBackup: Runnable,
        onCheckUpdates: Runnable
    ) {
        val content = LayoutInflater.from(activity).inflate(R.layout.dialog_settings, null)
        val themeGroup = content.findViewById<RadioGroup>(R.id.settings_theme_group)
        val seekGroup = content.findViewById<RadioGroup>(R.id.settings_seek_group)
        val swapSwitch = content.findViewById<SwitchMaterial>(R.id.settings_swap_gestures)
        val autoPipSwitch = content.findViewById<SwitchMaterial>(R.id.settings_auto_pip)
        val pinStatus = content.findViewById<TextView>(R.id.settings_pin_status)
        val pinButton = content.findViewById<Button>(R.id.settings_pin_button)
        val exportButton = content.findViewById<Button>(R.id.settings_export_backup)
        val importButton = content.findViewById<Button>(R.id.settings_import_backup)
        val versionText = content.findViewById<TextView>(R.id.settings_version_text)
        val checkUpdatesButton = content.findViewById<Button>(R.id.settings_check_updates)

        themeGroup.check(
            when (preferences.themeMode) {
                LibraryPreferences.THEME_LIGHT -> R.id.theme_radio_light
                LibraryPreferences.THEME_DARK -> R.id.theme_radio_dark
                else -> R.id.theme_radio_system
            }
        )
        themeGroup.setOnCheckedChangeListener { _, checkedId ->
            val mode = when (checkedId) {
                R.id.theme_radio_light -> LibraryPreferences.THEME_LIGHT
                R.id.theme_radio_dark -> LibraryPreferences.THEME_DARK
                else -> LibraryPreferences.THEME_SYSTEM
            }
            preferences.setThemeMode(mode)
            LibraryPreferences.applyThemeMode(mode)
        }

        seekGroup.check(
            when (preferences.seekStepSeconds) {
                5 -> R.id.seek_5
                15 -> R.id.seek_15
                30 -> R.id.seek_30
                else -> R.id.seek_10
            }
        )
        seekGroup.setOnCheckedChangeListener { _, checkedId ->
            val sec = when (checkedId) {
                R.id.seek_5 -> 5
                R.id.seek_15 -> 15
                R.id.seek_30 -> 30
                else -> 10
            }
            preferences.setSeekStepSeconds(sec)
        }

        swapSwitch.isChecked = preferences.isSwapBrightnessVolume
        swapSwitch.setOnCheckedChangeListener { _, isChecked -> preferences.setSwapBrightnessVolume(isChecked) }

        autoPipSwitch.isChecked = preferences.isAutoPipEnabled
        autoPipSwitch.setOnCheckedChangeListener { _, isChecked -> preferences.setAutoPipEnabled(isChecked) }

        val refreshPinUi = Runnable {
            val hasPin = preferences.hasPrivatePin()
            pinStatus.setText(if (hasPin) R.string.pin_configured_status else R.string.pin_not_configured_status)
            pinButton.setText(if (hasPin) R.string.change_pin else R.string.pin_set_title)
        }
        refreshPinUi.run()
        pinButton.setOnClickListener { PrivateVaultAuth.showManagePinDialog(activity, preferences, refreshPinUi) }

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.settings_title)
            .setView(content)
            .setPositiveButton(R.string.close, null)
            .create()

        versionText.text = activity.getString(R.string.current_version_format, currentVersionName)
        checkUpdatesButton.setOnClickListener { dialog.dismiss(); onCheckUpdates.run() }
        exportButton.setOnClickListener { dialog.dismiss(); onExportBackup.run() }
        importButton.setOnClickListener { dialog.dismiss(); onImportBackup.run() }
        dialog.show()
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).roundToInt()
}
