package com.carlos.videos.ui.library;

import com.carlos.videos.R;
import com.carlos.videos.data.BookmarkAndStreamStore;
import com.carlos.videos.data.LibraryPreferences;
import com.carlos.videos.security.PrivateVaultAuth;
import com.carlos.videos.data.StorageTelemetryAnalyzer;
import com.carlos.videos.util.VideoDurationFormatter;
import com.carlos.videos.data.VideoItem;

import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.text.InputType;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;

public final class LibraryDialogs {
    public interface TextCallback {
        public void onTextSubmitted(String value);
    }

    public interface StreamCallback {
        public void onPlayStream(String url, String title);
    }

    private LibraryDialogs() {
    }

    public static TextInputLayout buildOutlinedInput(
            Context context,
            int hintRes,
            String initialText,
            int inputType,
            TextInputEditText[] outEditText) {
        TextInputLayout til = new TextInputLayout(
                context,
                null,
                com.google.android.material.R.attr.textInputStyle);
        til.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        float corner = dp(context, 8);
        til.setBoxCornerRadii(corner, corner, corner, corner);
        til.setHint(context.getString(hintRes));

        TextInputEditText editText = new TextInputEditText(til.getContext());
        editText.setInputType(inputType);
        editText.setSingleLine(true);
        editText.setTextColor(ContextCompat.getColor(context, R.color.library_text_primary));
        if (initialText != null) {
            editText.setText(initialText);
            editText.setSelection(initialText.length());
        }
        til.addView(editText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        outEditText[0] = editText;
        return til;
    }

    public static void showSingleInputDialog(
            Context context,
            int titleRes,
            int hintRes,
            String initialText,
            TextCallback callback) {
        TextInputEditText[] inputRef = new TextInputEditText[1];
        TextInputLayout til = buildOutlinedInput(
                context,
                hintRes,
                initialText,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
                inputRef);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        int hPad = dp(context, 20);
        container.setPadding(hPad, dp(context, 12), hPad, dp(context, 4));
        container.addView(til);

        new MaterialAlertDialogBuilder(context)
                .setTitle(titleRes)
                .setView(container)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    CharSequence text = inputRef[0].getText();
                    callback.onTextSubmitted(text == null ? "" : text.toString());
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    public static void showNetworkStreamDialog(
            Context context,
            BookmarkAndStreamStore store,
            StreamCallback callback) {
        ScrollView scrollView = new ScrollView(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        int hPad = dp(context, 20);
        root.setPadding(hPad, dp(context, 12), hPad, dp(context, 8));
        scrollView.addView(root);

        TextInputEditText[] inputRef = new TextInputEditText[1];
        TextInputLayout til = buildOutlinedInput(
                context,
                R.string.network_stream_hint,
                "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI,
                inputRef);
        root.addView(til);

        AlertDialog[] dialogRef = new AlertDialog[1];
        List<BookmarkAndStreamStore.StreamEntry> recents = store.getRecentStreams();
        if (!recents.isEmpty()) {
            LinearLayout headerRow = new LinearLayout(context);
            headerRow.setOrientation(LinearLayout.HORIZONTAL);
            headerRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            headerParams.topMargin = dp(context, 14);
            headerRow.setLayoutParams(headerParams);

            TextView recentLabel = new TextView(context);
            recentLabel.setText(R.string.recent_streams_label);
            recentLabel.setTextColor(ContextCompat.getColor(context, R.color.library_text_secondary));
            recentLabel.setTextSize(12f);
            recentLabel.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            recentLabel.setAllCaps(true);
            headerRow.addView(recentLabel, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout listContainer = new LinearLayout(context);
            listContainer.setOrientation(LinearLayout.VERTICAL);

            TextView clearBtn = new TextView(context);
            clearBtn.setText(R.string.clear_recent_streams);
            clearBtn.setTextColor(ContextCompat.getColor(context, R.color.library_accent_text));
            clearBtn.setTextSize(12f);
            clearBtn.setTypeface(null, Typeface.BOLD);
            clearBtn.setPadding(dp(context, 8), dp(context, 6), dp(context, 4), dp(context, 6));
            clearBtn.setOnClickListener(v -> {
                store.clearRecentStreams();
                headerRow.setVisibility(View.GONE);
                listContainer.setVisibility(View.GONE);
            });
            headerRow.addView(clearBtn);
            root.addView(headerRow);

            TypedValue ripple = new TypedValue();
            context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);

            int maxShown = Math.min(8, recents.size());
            for (int i = 0; i < maxShown; i++) {
                BookmarkAndStreamStore.StreamEntry entry = recents.get(i);
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setBackgroundResource(ripple.resourceId);
                row.setPadding(dp(context, 6), dp(context, 8), dp(context, 6), dp(context, 8));

                TextView title = new TextView(context);
                title.setText(entry.title);
                title.setTextColor(ContextCompat.getColor(context, R.color.library_text_primary));
                title.setTextSize(14f);
                title.setTypeface(null, Typeface.BOLD);
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(title);

                TextView urlView = new TextView(context);
                urlView.setText(entry.url);
                urlView.setTextColor(ContextCompat.getColor(context, R.color.library_text_secondary));
                urlView.setTextSize(11f);
                urlView.setTypeface(Typeface.MONOSPACE);
                urlView.setSingleLine(true);
                urlView.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                row.addView(urlView);

                row.setOnClickListener(v -> {
                    store.recordStream(entry.url, entry.title, System.currentTimeMillis());
                    if (dialogRef[0] != null) {
                        dialogRef[0].dismiss();
                    }
                    callback.onPlayStream(entry.url, entry.title);
                });
                listContainer.addView(row);
            }
            root.addView(listContainer);
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.open_network_stream)
                .setView(scrollView)
                .setPositiveButton(R.string.play_stream_action, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialogRef[0] = dialog;
        dialog.setOnShowListener(d -> dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    CharSequence raw = inputRef[0].getText();
                    String url = raw == null ? "" : raw.toString().trim();
                    if (!BookmarkAndStreamStore.isValidStreamUrl(url)) {
                        til.setError(context.getString(R.string.network_stream_invalid));
                        return;
                    }
                    til.setError(null);
                    String title = BookmarkAndStreamStore.deriveStreamTitle(url);
                    store.recordStream(url, title, System.currentTimeMillis());
                    dialog.dismiss();
                    callback.onPlayStream(url, title);
                }));
        dialog.show();
    }

    public static void showStorageTelemetryDialog(
            Context context,
            StorageTelemetryAnalyzer.TelemetryReport report,
            Runnable onFilterLarge,
            Runnable onFilterDuplicates) {
        StringBuilder message = new StringBuilder();
        message.append(context.getString(
                R.string.telemetry_summary_format,
                report.totalCount,
                Formatter.formatFileSize(context, report.totalBytes),
                VideoDurationFormatter.format(report.totalDurationMs),
                report.largeVideos.size(),
                report.duplicateCandidates.size()));

        if (!report.folderStats.isEmpty()) {
            message.append("\n\n").append(context.getString(R.string.telemetry_folders_header));
            int limit = Math.min(8, report.folderStats.size());
            for (int i = 0; i < limit; i++) {
                StorageTelemetryAnalyzer.FolderStat stat = report.folderStats.get(i);
                message.append('\n').append(context.getString(
                        R.string.telemetry_folder_line,
                        stat.folderName,
                        Formatter.formatFileSize(context, stat.totalBytes),
                        stat.videoCount,
                        stat.sharePercent));
            }
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.storage_telemetry_title)
                .setMessage(message.toString())
                .setPositiveButton(R.string.close, null);

        if (!report.largeVideos.isEmpty()) {
            builder.setNeutralButton(R.string.telemetry_filter_large, (d, w) -> onFilterLarge.run());
        }
        if (!report.duplicateCandidates.isEmpty()) {
            builder.setNegativeButton(
                    R.string.telemetry_filter_duplicates,
                    (d, w) -> onFilterDuplicates.run());
        }
        builder.show();
    }

    public static void showVideoDetailsDialog(
            Context context,
            VideoItem item,
            long effectiveDurationMs) {
        String unknown = context.getString(R.string.unknown_value);
        String duration = effectiveDurationMs > 0L
                ? VideoDurationFormatter.format(effectiveDurationMs)
                : unknown;
        String resolution = item.getResolutionLabel().isEmpty() ? unknown : item.getResolutionLabel();
        String folder = item.bucketName.isEmpty() ? unknown : item.bucketName;
        String format = item.getExtensionLabel().isEmpty() ? unknown : item.getExtensionLabel();
        String path = item.relativePath.isEmpty() ? unknown : item.relativePath;
        String date = item.dateAddedSeconds > 0L
                ? DateUtils.formatDateTime(
                context,
                item.dateAddedSeconds * 1000L,
                DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_YEAR | DateUtils.FORMAT_SHOW_TIME)
                : unknown;

        String body = context.getString(R.string.detail_name, item.title) + "\n"
                + context.getString(R.string.detail_folder, folder) + "\n"
                + context.getString(R.string.detail_duration, duration) + "\n"
                + context.getString(R.string.detail_size, Formatter.formatFileSize(context, item.sizeBytes)) + "\n"
                + context.getString(R.string.detail_resolution, resolution) + "\n"
                + context.getString(R.string.detail_format, format) + "\n"
                + context.getString(R.string.detail_date, date) + "\n"
                + context.getString(R.string.detail_path, path);

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.video_details_title)
                .setMessage(body)
                .setPositiveButton(R.string.close, null)
                .show();
    }

    public static void showSettingsDialog(
            AppCompatActivity activity,
            LibraryPreferences preferences,
            String currentVersionName,
            Runnable onExportBackup,
            Runnable onImportBackup,
            Runnable onCheckUpdates) {
        View content = LayoutInflater.from(activity).inflate(R.layout.dialog_settings, null);
        RadioGroup themeGroup = content.findViewById(R.id.settings_theme_group);
        RadioGroup seekGroup = content.findViewById(R.id.settings_seek_group);
        SwitchMaterial swapSwitch = content.findViewById(R.id.settings_swap_gestures);
        SwitchMaterial autoPipSwitch = content.findViewById(R.id.settings_auto_pip);
        TextView pinStatus = content.findViewById(R.id.settings_pin_status);
        Button pinButton = content.findViewById(R.id.settings_pin_button);
        Button exportButton = content.findViewById(R.id.settings_export_backup);
        Button importButton = content.findViewById(R.id.settings_import_backup);
        TextView versionText = content.findViewById(R.id.settings_version_text);
        Button checkUpdatesButton = content.findViewById(R.id.settings_check_updates);

        int currentTheme = preferences.getThemeMode();
        if (currentTheme == LibraryPreferences.THEME_LIGHT) {
            themeGroup.check(R.id.theme_radio_light);
        } else if (currentTheme == LibraryPreferences.THEME_DARK) {
            themeGroup.check(R.id.theme_radio_dark);
        } else {
            themeGroup.check(R.id.theme_radio_system);
        }
        themeGroup.setOnCheckedChangeListener((group, checkedId) -> {
            int mode = LibraryPreferences.THEME_SYSTEM;
            if (checkedId == R.id.theme_radio_light) {
                mode = LibraryPreferences.THEME_LIGHT;
            } else if (checkedId == R.id.theme_radio_dark) {
                mode = LibraryPreferences.THEME_DARK;
            }
            preferences.setThemeMode(mode);
            LibraryPreferences.applyThemeMode(mode);
        });

        int currentStep = preferences.getSeekStepSeconds();
        if (currentStep == 5) {
            seekGroup.check(R.id.seek_5);
        } else if (currentStep == 15) {
            seekGroup.check(R.id.seek_15);
        } else if (currentStep == 30) {
            seekGroup.check(R.id.seek_30);
        } else {
            seekGroup.check(R.id.seek_10);
        }
        seekGroup.setOnCheckedChangeListener((group, checkedId) -> {
            int sec = 10;
            if (checkedId == R.id.seek_5) {
                sec = 5;
            } else if (checkedId == R.id.seek_15) {
                sec = 15;
            } else if (checkedId == R.id.seek_30) {
                sec = 30;
            }
            preferences.setSeekStepSeconds(sec);
        });

        swapSwitch.setChecked(preferences.isSwapBrightnessVolume());
        swapSwitch.setOnCheckedChangeListener(
                (buttonView, isChecked) -> preferences.setSwapBrightnessVolume(isChecked));

        autoPipSwitch.setChecked(preferences.isAutoPipEnabled());
        autoPipSwitch.setOnCheckedChangeListener(
                (buttonView, isChecked) -> preferences.setAutoPipEnabled(isChecked));

        Runnable refreshPinUi = () -> {
            boolean hasPin = preferences.hasPrivatePin();
            pinStatus.setText(hasPin
                    ? R.string.pin_configured_status
                    : R.string.pin_not_configured_status);
            pinButton.setText(hasPin ? R.string.change_pin : R.string.pin_set_title);
        };
        refreshPinUi.run();
        pinButton.setOnClickListener(v ->
                PrivateVaultAuth.showManagePinDialog(activity, preferences, refreshPinUi));

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.settings_title)
                .setView(content)
                .setPositiveButton(R.string.close, null)
                .create();

        versionText.setText(activity.getString(R.string.current_version_format, currentVersionName));
        checkUpdatesButton.setOnClickListener(v -> {
            dialog.dismiss();
            onCheckUpdates.run();
        });
        exportButton.setOnClickListener(v -> {
            dialog.dismiss();
            onExportBackup.run();
        });
        importButton.setOnClickListener(v -> {
            dialog.dismiss();
            onImportBackup.run();
        });
        dialog.show();
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
