package com.carlos.videos.ui.player

import android.content.Context
import android.content.DialogInterface
import android.graphics.Typeface
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.carlos.videos.R
import com.carlos.videos.data.BookmarkAndStreamStore
import com.carlos.videos.player.AudioEqualizerController
import com.carlos.videos.player.VolumeBoostController
import com.carlos.videos.ui.library.LibraryDialogs
import com.carlos.videos.util.VideoDurationFormatter
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import org.videolan.libvlc.MediaPlayer
import kotlin.math.roundToInt

object PlayerDialogs {
    interface BookmarkCallbacks {
        fun onSeekTo(positionMs: Long)
        fun onShowMessage(message: String)
    }

    @JvmStatic
    fun showEqualizerDialog(
        context: Context,
        equalizerController: AudioEqualizerController,
        volumeBoostController: VolumeBoostController,
        onAudioChanged: Runnable,
        onDismiss: Runnable
    ) {
        val content = LayoutInflater.from(context).inflate(R.layout.dialog_equalizer, null)
        val boostValueText = content.findViewById<TextView>(R.id.volume_boost_value)
        val boostSeek = content.findViewById<SeekBar>(R.id.volume_boost_seek)
        val enableSwitch = content.findViewById<SwitchMaterial>(R.id.eq_enable_switch)
        val presetsContainer = content.findViewById<LinearLayout>(R.id.eq_presets_container)

        val seekBars = arrayOf<SeekBar>(
            content.findViewById(R.id.eq_seek_0),
            content.findViewById(R.id.eq_seek_1),
            content.findViewById(R.id.eq_seek_2),
            content.findViewById(R.id.eq_seek_3),
            content.findViewById(R.id.eq_seek_4)
        )
        val valueLabels = arrayOf<TextView>(
            content.findViewById(R.id.eq_value_0),
            content.findViewById(R.id.eq_value_1),
            content.findViewById(R.id.eq_value_2),
            content.findViewById(R.id.eq_value_3),
            content.findViewById(R.id.eq_value_4)
        )
        val presetNames = intArrayOf(
            R.string.eq_preset_flat,
            R.string.eq_preset_cinema,
            R.string.eq_preset_voice,
            R.string.eq_preset_bass,
            R.string.eq_preset_music,
            R.string.eq_preset_night
        )

        var programmatic = false
        val presetChips = arrayOfNulls<TextView>(presetNames.size)

        val syncUi = {
            programmatic = true
            val boost = volumeBoostController.boostPercent
            boostSeek.progress = boost - VolumeBoostController.MIN_PERCENT
            boostValueText.text = context.getString(R.string.volume_boost_format, boost)

            enableSwitch.isChecked = equalizerController.isEnabled
            val gains = equalizerController.bandGains
            for (i in 0 until AudioEqualizerController.BAND_COUNT) {
                val db = gains[i].roundToInt()
                seekBars[i].progress = db + 12
                valueLabels[i].text = if (db == 0) context.getString(R.string.eq_db_zero) else context.getString(R.string.eq_db_format, db)
            }
            val activePreset = equalizerController.preset
            for (i in presetChips.indices) {
                val selected = i == activePreset
                presetChips[i]?.isSelected = selected
                presetChips[i]?.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
            }
            programmatic = false
        }

        boostSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (programmatic || !fromUser) return
                val percent = VolumeBoostController.MIN_PERCENT + progress
                volumeBoostController.boostPercent = percent
                boostValueText.text = context.getString(R.string.volume_boost_format, percent)
                onAudioChanged.run()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) {}
            override fun onStopTrackingTouch(seekBar: SeekBar) {}
        })

        val hPad = dp(context, 14)
        val chipHeight = dp(context, 36)
        val chipMargin = dp(context, 8)
        for (i in presetNames.indices) {
            val chip = TextView(context).apply {
                setBackgroundResource(R.drawable.bg_filter)
                setText(presetNames[i])
                textSize = 13f
                setTextColor(ContextCompat.getColorStateList(context, R.color.filter_text))
                gravity = Gravity.CENTER
                setPadding(hPad, 0, hPad, 0)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, chipHeight).apply {
                    if (i > 0) marginStart = chipMargin
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    equalizerController.setEnabled(true)
                    equalizerController.applyPreset(i)
                    syncUi()
                    onAudioChanged.run()
                }
            }
            presetChips[i] = chip
            presetsContainer.addView(chip)
        }

        enableSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (programmatic) return@setOnCheckedChangeListener
            equalizerController.setEnabled(isChecked)
            onAudioChanged.run()
        }

        for (i in 0 until AudioEqualizerController.BAND_COUNT) {
            seekBars[i].setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (programmatic || !fromUser) return
                    val db = progress - 12
                    valueLabels[i].text = if (db == 0) context.getString(R.string.eq_db_zero) else context.getString(R.string.eq_db_format, db)
                    if (!equalizerController.isEnabled) {
                        equalizerController.setEnabled(true)
                        programmatic = true
                        enableSwitch.isChecked = true
                        programmatic = false
                    }
                    equalizerController.setBandGain(i, db.toFloat())
                    presetChips.forEach {
                        it?.isSelected = false
                        it?.setTypeface(null, Typeface.NORMAL)
                    }
                    onAudioChanged.run()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            })
        }

        syncUi()

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.equalizer_title)
            .setView(content)
            .setNeutralButton(R.string.equalizer_reset, null)
            .setPositiveButton(R.string.close, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener {
                volumeBoostController.boostPercent = VolumeBoostController.MIN_PERCENT
                equalizerController.resetToFlat()
                syncUi()
                onAudioChanged.run()
            }
        }
        dialog.setOnDismissListener { onDismiss.run() }
        dialog.show()
    }

    @JvmStatic
    fun showSyncDelayDialog(
        context: Context,
        usingVlc: Boolean,
        vlcPlayer: MediaPlayer?,
        onSwitchToVlc: Runnable,
        onDismiss: Runnable
    ) {
        if (!usingVlc || vlcPlayer == null) {
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.sync_delay_title)
                .setMessage(R.string.switch_to_vlc_sync)
                .setPositiveButton(R.string.switch_to_vlc_action) { _, _ -> onSwitchToVlc.run() }
                .setNegativeButton(R.string.close, null)
                .setOnDismissListener { onDismiss.run() }
                .show()
            return
        }
        val content = LayoutInflater.from(context).inflate(R.layout.dialog_sync_delay, null)
        val audioValue = content.findViewById<TextView>(R.id.audio_delay_value)
        val subValue = content.findViewById<TextView>(R.id.sub_delay_value)

        val refresh = {
            val audioMs = (vlcPlayer.audioDelay / 1000f).roundToInt()
            val subMs = (vlcPlayer.spuDelay / 1000f).roundToInt()
            audioValue.text = if (audioMs == 0) context.getString(R.string.delay_zero) else context.getString(R.string.delay_ms_format, audioMs)
            subValue.text = if (subMs == 0) context.getString(R.string.delay_zero) else context.getString(R.string.delay_ms_format, subMs)
        }
        refresh()

        content.findViewById<View>(R.id.audio_delay_minus).setOnClickListener { vlcPlayer.audioDelay -= 50_000L; refresh() }
        content.findViewById<View>(R.id.audio_delay_plus).setOnClickListener { vlcPlayer.audioDelay += 50_000L; refresh() }
        content.findViewById<View>(R.id.audio_delay_reset).setOnClickListener { vlcPlayer.audioDelay = 0L; refresh() }
        content.findViewById<View>(R.id.sub_delay_minus).setOnClickListener { vlcPlayer.spuDelay -= 50_000L; refresh() }
        content.findViewById<View>(R.id.sub_delay_plus).setOnClickListener { vlcPlayer.spuDelay += 50_000L; refresh() }
        content.findViewById<View>(R.id.sub_delay_reset).setOnClickListener { vlcPlayer.spuDelay = 0L; refresh() }

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.sync_delay_title)
            .setView(content)
            .setPositiveButton(R.string.close, null)
            .setOnDismissListener { onDismiss.run() }
            .show()
    }

    @JvmStatic
    fun showTracksDialog(
        context: Context,
        usingVlc: Boolean,
        vlcPlayer: MediaPlayer?,
        onSwitchToVlc: Runnable,
        onLoadExternalSubtitles: Runnable,
        onOpenSyncDelay: Runnable,
        onDismiss: Runnable
    ) {
        if (!usingVlc || vlcPlayer == null) {
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.tracks_title)
                .setMessage(R.string.switch_to_vlc_tracks)
                .setPositiveButton(R.string.switch_to_vlc_action) { _, _ -> onSwitchToVlc.run() }
                .setNeutralButton(R.string.load_external_subtitles) { _, _ -> onLoadExternalSubtitles.run() }
                .setNegativeButton(R.string.close, null)
                .setOnDismissListener { onDismiss.run() }
                .show()
            return
        }

        val labels = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()

        vlcPlayer.audioTracks?.let { tracks ->
            val current = vlcPlayer.audioTrack
            tracks.filter { it.id != -1 }.forEach { track ->
                val mark = if (track.id == current) " ✓" else ""
                labels.add("${context.getString(R.string.audio_tracks)}: ${track.name}$mark")
                actions.add { vlcPlayer.setAudioTrack(track.id) }
            }
        }
        vlcPlayer.spuTracks?.let { tracks ->
            val current = vlcPlayer.spuTrack
            tracks.forEach { track ->
                val name = if (track.id == -1) context.getString(R.string.subtitles_off) else track.name
                val mark = if (track.id == current) " ✓" else ""
                labels.add("${context.getString(R.string.subtitle_tracks)}: $name$mark")
                actions.add { vlcPlayer.setSpuTrack(track.id) }
            }
        }
        labels.add(context.getString(R.string.load_external_subtitles))
        actions.add { onLoadExternalSubtitles.run() }
        labels.add(context.getString(R.string.sync_delay_title))
        actions.add { onOpenSyncDelay.run() }

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.tracks_title)
            .setItems(labels.toTypedArray()) { _, which -> actions[which](); onDismiss.run() }
            .setNegativeButton(R.string.close, null)
            .setOnDismissListener { onDismiss.run() }
            .show()
    }

    @JvmStatic
    fun showBookmarksDialog(
        context: Context,
        store: BookmarkAndStreamStore,
        uriKey: String?,
        currentPosMs: Long,
        callbacks: BookmarkCallbacks,
        onDismiss: Runnable
    ) {
        if (uriKey.isNullOrEmpty()) return
        val bookmarks = store.getBookmarks(uriKey)
        val currentLabel = VideoDurationFormatter.format(currentPosMs)

        val items = mutableListOf(context.getString(R.string.add_bookmark_at, currentLabel))
        bookmarks.forEach { bm ->
            val note = bm.label.ifEmpty { context.getString(R.string.bookmark_default_name) }
            items.add(context.getString(R.string.bookmark_entry_format, VideoDurationFormatter.format(bm.positionMs), note))
        }

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.bookmarks_title)
            .setItems(items.toTypedArray()) { _, which ->
                if (which == 0) {
                    LibraryDialogs.showSingleInputDialog(
                        context, R.string.bookmarks_title, R.string.bookmark_label_hint, ""
                    ) { note ->
                        val cleanNote = note.trim().ifEmpty { context.getString(R.string.bookmark_default_name) }
                        store.addBookmark(uriKey, currentPosMs, cleanNote)
                        callbacks.onShowMessage(context.getString(R.string.bookmark_saved, currentLabel))
                        onDismiss.run()
                    }
                } else {
                    callbacks.onSeekTo(bookmarks[which - 1].positionMs)
                    onDismiss.run()
                }
            }
            .setNegativeButton(R.string.close) { _, _ -> onDismiss.run() }
            .apply {
                if (bookmarks.isNotEmpty()) {
                    setNeutralButton(R.string.clear_bookmarks) { _, _ ->
                        store.clearBookmarks(uriKey)
                        onDismiss.run()
                    }
                }
            }
            .show()
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).roundToInt()
}
