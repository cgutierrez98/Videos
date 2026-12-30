package com.carlos.videos.ui.player;

import com.carlos.videos.R;
import com.carlos.videos.player.AudioEqualizerController;
import com.carlos.videos.data.BookmarkAndStreamStore;
import com.carlos.videos.ui.library.LibraryDialogs;
import com.carlos.videos.util.VideoDurationFormatter;
import com.carlos.videos.player.VolumeBoostController;

import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;

import org.videolan.libvlc.MediaPlayer;

import java.util.ArrayList;
import java.util.List;

public final class PlayerDialogs {
    public interface BookmarkCallbacks {
        public void onSeekTo(long positionMs);

        public void onShowMessage(String message);
    }

    private PlayerDialogs() {
    }

    public static void showEqualizerDialog(
            Context context,
            AudioEqualizerController equalizerController,
            VolumeBoostController volumeBoostController,
            Runnable onAudioChanged,
            Runnable onDismiss) {
        View content = LayoutInflater.from(context).inflate(R.layout.dialog_equalizer, null);
        TextView boostValueText = content.findViewById(R.id.volume_boost_value);
        SeekBar boostSeek = content.findViewById(R.id.volume_boost_seek);
        SwitchMaterial enableSwitch = content.findViewById(R.id.eq_enable_switch);
        LinearLayout presetsContainer = content.findViewById(R.id.eq_presets_container);

        SeekBar[] seekBars = {
                content.findViewById(R.id.eq_seek_0),
                content.findViewById(R.id.eq_seek_1),
                content.findViewById(R.id.eq_seek_2),
                content.findViewById(R.id.eq_seek_3),
                content.findViewById(R.id.eq_seek_4)
        };
        TextView[] valueLabels = {
                content.findViewById(R.id.eq_value_0),
                content.findViewById(R.id.eq_value_1),
                content.findViewById(R.id.eq_value_2),
                content.findViewById(R.id.eq_value_3),
                content.findViewById(R.id.eq_value_4)
        };

        int[] presetNames = {
                R.string.eq_preset_flat,
                R.string.eq_preset_cinema,
                R.string.eq_preset_voice,
                R.string.eq_preset_bass,
                R.string.eq_preset_music,
                R.string.eq_preset_night
        };

        final boolean[] programmaticUpdate = {false};
        final TextView[] presetChips = new TextView[presetNames.length];

        Runnable syncUiFromControllers = () -> {
            programmaticUpdate[0] = true;
            int boost = volumeBoostController.getBoostPercent();
            boostSeek.setProgress(boost - VolumeBoostController.MIN_PERCENT);
            boostValueText.setText(context.getString(R.string.volume_boost_format, boost));

            enableSwitch.setChecked(equalizerController.isEnabled());
            float[] gains = equalizerController.getBandGains();
            for (int i = 0; i < AudioEqualizerController.BAND_COUNT; i++) {
                int db = Math.round(gains[i]);
                seekBars[i].setProgress(db + 12);
                valueLabels[i].setText(db == 0
                        ? context.getString(R.string.eq_db_zero)
                        : context.getString(R.string.eq_db_format, db));
            }
            int activePreset = equalizerController.getPreset();
            for (int i = 0; i < presetChips.length; i++) {
                boolean selected = i == activePreset;
                presetChips[i].setSelected(selected);
                presetChips[i].setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            }
            programmaticUpdate[0] = false;
        };

        boostSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (programmaticUpdate[0] || !fromUser) {
                    return;
                }
                int percent = VolumeBoostController.MIN_PERCENT + progress;
                volumeBoostController.setBoostPercent(percent);
                boostValueText.setText(context.getString(R.string.volume_boost_format, percent));
                onAudioChanged.run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        int hPad = dp(context, 14);
        int chipHeight = dp(context, 36);
        int chipMargin = dp(context, 8);
        for (int i = 0; i < presetNames.length; i++) {
            final int presetIndex = i;
            TextView chip = new TextView(context);
            chip.setBackgroundResource(R.drawable.bg_filter);
            chip.setText(presetNames[i]);
            chip.setTextSize(13f);
            chip.setTextColor(ContextCompat.getColorStateList(context, R.color.filter_text));
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(hPad, 0, hPad, 0);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, chipHeight);
            if (i > 0) {
                params.setMarginStart(chipMargin);
            }
            chip.setLayoutParams(params);
            chip.setClickable(true);
            chip.setFocusable(true);
            chip.setOnClickListener(view -> {
                equalizerController.setEnabled(true);
                equalizerController.applyPreset(presetIndex);
                syncUiFromControllers.run();
                onAudioChanged.run();
            });
            presetChips[i] = chip;
            presetsContainer.addView(chip);
        }

        enableSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (programmaticUpdate[0]) {
                return;
            }
            equalizerController.setEnabled(isChecked);
            onAudioChanged.run();
        });

        for (int i = 0; i < AudioEqualizerController.BAND_COUNT; i++) {
            final int bandIndex = i;
            seekBars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (programmaticUpdate[0] || !fromUser) {
                        return;
                    }
                    int db = progress - 12;
                    valueLabels[bandIndex].setText(db == 0
                            ? context.getString(R.string.eq_db_zero)
                            : context.getString(R.string.eq_db_format, db));
                    if (!equalizerController.isEnabled()) {
                        equalizerController.setEnabled(true);
                        programmaticUpdate[0] = true;
                        enableSwitch.setChecked(true);
                        programmaticUpdate[0] = false;
                    }
                    equalizerController.setBandGain(bandIndex, db);
                    for (TextView chip : presetChips) {
                        chip.setSelected(false);
                        chip.setTypeface(null, Typeface.NORMAL);
                    }
                    onAudioChanged.run();
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                }
            });
        }

        syncUiFromControllers.run();

        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.equalizer_title)
                .setView(content)
                .setNeutralButton(R.string.equalizer_reset, null)
                .setPositiveButton(R.string.close, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(DialogInterface.BUTTON_NEUTRAL)
                .setOnClickListener(v -> {
                    volumeBoostController.setBoostPercent(VolumeBoostController.MIN_PERCENT);
                    equalizerController.resetToFlat();
                    syncUiFromControllers.run();
                    onAudioChanged.run();
                }));
        dialog.setOnDismissListener(d -> onDismiss.run());
        dialog.show();
    }

    public static void showSyncDelayDialog(
            Context context,
            boolean usingVlc,
            MediaPlayer vlcPlayer,
            Runnable onSwitchToVlc,
            Runnable onDismiss) {
        if (!usingVlc || vlcPlayer == null) {
            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.sync_delay_title)
                    .setMessage(R.string.switch_to_vlc_sync)
                    .setPositiveButton(R.string.switch_to_vlc_action, (d, w) -> onSwitchToVlc.run())
                    .setNegativeButton(R.string.close, null)
                    .setOnDismissListener(d -> onDismiss.run())
                    .show();
            return;
        }
        View content = LayoutInflater.from(context).inflate(R.layout.dialog_sync_delay, null);
        TextView audioValue = content.findViewById(R.id.audio_delay_value);
        TextView subValue = content.findViewById(R.id.sub_delay_value);

        Runnable refreshLabels = () -> {
            int audioMs = Math.round(vlcPlayer.getAudioDelay() / 1000f);
            int subMs = Math.round(vlcPlayer.getSpuDelay() / 1000f);
            audioValue.setText(audioMs == 0
                    ? context.getString(R.string.delay_zero)
                    : context.getString(R.string.delay_ms_format, audioMs));
            subValue.setText(subMs == 0
                    ? context.getString(R.string.delay_zero)
                    : context.getString(R.string.delay_ms_format, subMs));
        };
        refreshLabels.run();

        content.findViewById(R.id.audio_delay_minus).setOnClickListener(v -> {
            vlcPlayer.setAudioDelay(vlcPlayer.getAudioDelay() - 50_000L);
            refreshLabels.run();
        });
        content.findViewById(R.id.audio_delay_plus).setOnClickListener(v -> {
            vlcPlayer.setAudioDelay(vlcPlayer.getAudioDelay() + 50_000L);
            refreshLabels.run();
        });
        content.findViewById(R.id.audio_delay_reset).setOnClickListener(v -> {
            vlcPlayer.setAudioDelay(0L);
            refreshLabels.run();
        });

        content.findViewById(R.id.sub_delay_minus).setOnClickListener(v -> {
            vlcPlayer.setSpuDelay(vlcPlayer.getSpuDelay() - 50_000L);
            refreshLabels.run();
        });
        content.findViewById(R.id.sub_delay_plus).setOnClickListener(v -> {
            vlcPlayer.setSpuDelay(vlcPlayer.getSpuDelay() + 50_000L);
            refreshLabels.run();
        });
        content.findViewById(R.id.sub_delay_reset).setOnClickListener(v -> {
            vlcPlayer.setSpuDelay(0L);
            refreshLabels.run();
        });

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.sync_delay_title)
                .setView(content)
                .setPositiveButton(R.string.close, null)
                .setOnDismissListener(d -> onDismiss.run())
                .show();
    }

    public static void showTracksDialog(
            Context context,
            boolean usingVlc,
            MediaPlayer vlcPlayer,
            Runnable onSwitchToVlc,
            Runnable onLoadExternalSubtitles,
            Runnable onOpenSyncDelay,
            Runnable onDismiss) {
        if (!usingVlc || vlcPlayer == null) {
            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.tracks_title)
                    .setMessage(R.string.switch_to_vlc_tracks)
                    .setPositiveButton(R.string.switch_to_vlc_action, (d, w) -> onSwitchToVlc.run())
                    .setNeutralButton(
                            R.string.load_external_subtitles,
                            (d, w) -> onLoadExternalSubtitles.run())
                    .setNegativeButton(R.string.close, null)
                    .setOnDismissListener(d -> onDismiss.run())
                    .show();
            return;
        }

        MediaPlayer.TrackDescription[] audioTracks = vlcPlayer.getAudioTracks();
        MediaPlayer.TrackDescription[] spuTracks = vlcPlayer.getSpuTracks();
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        if (audioTracks != null) {
            int currentAudio = vlcPlayer.getAudioTrack();
            for (MediaPlayer.TrackDescription track : audioTracks) {
                if (track.id == -1) {
                    continue;
                }
                String prefix = context.getString(R.string.audio_tracks) + ": ";
                String mark = track.id == currentAudio ? " ✓" : "";
                labels.add(prefix + track.name + mark);
                actions.add(() -> vlcPlayer.setAudioTrack(track.id));
            }
        }
        if (spuTracks != null) {
            int currentSpu = vlcPlayer.getSpuTrack();
            for (MediaPlayer.TrackDescription track : spuTracks) {
                String name = track.id == -1
                        ? context.getString(R.string.subtitles_off)
                        : track.name;
                String prefix = context.getString(R.string.subtitle_tracks) + ": ";
                String mark = track.id == currentSpu ? " ✓" : "";
                labels.add(prefix + name + mark);
                actions.add(() -> vlcPlayer.setSpuTrack(track.id));
            }
        }

        labels.add(context.getString(R.string.load_external_subtitles));
        actions.add(onLoadExternalSubtitles);
        labels.add(context.getString(R.string.sync_delay_title));
        actions.add(onOpenSyncDelay);

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.tracks_title)
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    actions.get(which).run();
                    onDismiss.run();
                })
                .setNegativeButton(R.string.close, null)
                .setOnDismissListener(d -> onDismiss.run())
                .show();
    }

    public static void showBookmarksDialog(
            Context context,
            BookmarkAndStreamStore store,
            String uriKey,
            long currentPosMs,
            BookmarkCallbacks callbacks,
            Runnable onDismiss) {
        if (uriKey == null || uriKey.isEmpty()) {
            return;
        }
        List<BookmarkAndStreamStore.Bookmark> bookmarks = store.getBookmarks(uriKey);
        String currentLabel = VideoDurationFormatter.format(currentPosMs);

        List<String> items = new ArrayList<>(bookmarks.size() + 1);
        items.add(context.getString(R.string.add_bookmark_at, currentLabel));
        for (BookmarkAndStreamStore.Bookmark bm : bookmarks) {
            String note = bm.label.isEmpty()
                    ? context.getString(R.string.bookmark_default_name)
                    : bm.label;
            items.add(context.getString(
                    R.string.bookmark_entry_format,
                    VideoDurationFormatter.format(bm.positionMs),
                    note));
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.bookmarks_title)
                .setItems(items.toArray(new String[0]), (dialog, which) -> {
                    if (which == 0) {
                        LibraryDialogs.showSingleInputDialog(
                                context,
                                R.string.bookmarks_title,
                                R.string.bookmark_label_hint,
                                "",
                                note -> {
                                    String cleanNote = note.trim().isEmpty()
                                            ? context.getString(R.string.bookmark_default_name)
                                            : note.trim();
                                    store.addBookmark(uriKey, currentPosMs, cleanNote);
                                    callbacks.onShowMessage(
                                            context.getString(R.string.bookmark_saved, currentLabel));
                                    onDismiss.run();
                                });
                    } else {
                        BookmarkAndStreamStore.Bookmark chosen = bookmarks.get(which - 1);
                        callbacks.onSeekTo(chosen.positionMs);
                        onDismiss.run();
                    }
                })
                .setNegativeButton(R.string.close, (d, w) -> onDismiss.run());

        if (!bookmarks.isEmpty()) {
            builder.setNeutralButton(R.string.clear_bookmarks, (d, w) -> {
                store.clearBookmarks(uriKey);
                onDismiss.run();
            });
        }
        builder.show();
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
