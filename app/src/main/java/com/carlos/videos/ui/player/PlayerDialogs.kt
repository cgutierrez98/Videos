package com.carlos.videos.ui.player

import android.content.Context
import com.carlos.videos.R
import com.carlos.videos.data.BookmarkAndStreamStore
import com.carlos.videos.ui.library.LibraryDialogs
import com.carlos.videos.util.VideoDurationFormatter
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.videolan.libvlc.MediaPlayer

object PlayerDialogs {
    interface BookmarkCallbacks {
        fun onSeekTo(positionMs: Long)
        fun onShowMessage(message: String)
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
}
