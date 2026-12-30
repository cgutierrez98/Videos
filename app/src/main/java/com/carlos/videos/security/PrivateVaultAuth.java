package com.carlos.videos.security;

import com.carlos.videos.R;
import com.carlos.videos.data.LibraryPreferences;

import android.content.DialogInterface;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.CancellationSignal;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public final class PrivateVaultAuth {
    private static final int AUTHENTICATORS =
            BiometricManager.Authenticators.BIOMETRIC_WEAK
                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL;

    private PrivateVaultAuth() {
    }

    public static void authenticate(
            AppCompatActivity activity,
            LibraryPreferences preferences,
            Runnable onSuccess) {
        boolean canBiometric = canUseBiometrics(activity);
        if (preferences.hasPrivatePin()) {
            showVerifyPinDialog(activity, preferences, canBiometric, onSuccess);
        } else if (canBiometric) {
            launchBiometricPrompt(activity, onSuccess);
        } else {
            showSetPinDialog(activity, preferences, false, onSuccess);
        }
    }

    public static void showManagePinDialog(
            AppCompatActivity activity,
            LibraryPreferences preferences,
            Runnable onChanged) {
        if (!preferences.hasPrivatePin()) {
            showSetPinDialog(activity, preferences, false, onChanged);
            return;
        }
        String[] options = {
                activity.getString(R.string.change_pin),
                activity.getString(R.string.remove_pin)
        };
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.setting_private_pin)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        showVerifyPinDialog(activity, preferences, false,
                                () -> showSetPinDialog(activity, preferences, false, onChanged));
                    } else {
                        showVerifyPinDialog(activity, preferences, false, () -> {
                            preferences.clearPrivatePin();
                            Toast.makeText(activity, R.string.pin_removed, Toast.LENGTH_SHORT).show();
                            if (onChanged != null) {
                                onChanged.run();
                            }
                        });
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private static boolean canUseBiometrics(AppCompatActivity activity) {
        BiometricManager manager = activity.getSystemService(BiometricManager.class);
        if (manager == null) {
            return false;
        }
        return manager.canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS;
    }

    private static void launchBiometricPrompt(AppCompatActivity activity, Runnable onSuccess) {
        BiometricPrompt prompt = new BiometricPrompt.Builder(activity)
                .setTitle(activity.getString(R.string.auth_private_title))
                .setSubtitle(activity.getString(R.string.auth_private_subtitle))
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build();

        CancellationSignal signal = new CancellationSignal();
        prompt.authenticate(
                signal,
                activity.getMainExecutor(),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        if (!activity.isFinishing() && !activity.isDestroyed() && onSuccess != null) {
                            onSuccess.run();
                        }
                    }
                });
    }

    private static void showVerifyPinDialog(
            AppCompatActivity activity,
            LibraryPreferences preferences,
            boolean offerBiometrics,
            Runnable onSuccess) {
        EditText input = createPinInput(activity);
        FrameLayout container = wrapInput(activity, input);

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.pin_dialog_title)
                .setView(container)
                .setPositiveButton(R.string.close, null)
                .setNegativeButton(R.string.cancel, null);
        if (offerBiometrics) {
            builder.setNeutralButton(R.string.use_biometrics,
                    (dialog, which) -> launchBiometricPrompt(activity, onSuccess));
        }
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setText(android.R.string.ok);
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
                String entered = input.getText().toString();
                if (preferences.verifyPrivatePin(entered)) {
                    dialog.dismiss();
                    if (onSuccess != null) {
                        onSuccess.run();
                    }
                } else {
                    input.setError(activity.getString(R.string.pin_invalid));
                    input.setText("");
                }
            });
        });
        dialog.show();
    }

    private static void showSetPinDialog(
            AppCompatActivity activity,
            LibraryPreferences preferences,
            boolean allowEmpty,
            Runnable onDone) {
        EditText input = createPinInput(activity);
        FrameLayout container = wrapInput(activity, input);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.pin_set_title)
                .setView(container)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            String pin = input.getText().toString().trim();
            if (!allowEmpty && (pin.length() != 4 || !pin.chars().allMatch(Character::isDigit))) {
                input.setError(activity.getString(R.string.pin_must_be_4_digits));
                return;
            }
            preferences.setPrivatePin(pin);
            Toast.makeText(activity, R.string.pin_saved, Toast.LENGTH_SHORT).show();
            dialog.dismiss();
            if (onDone != null) {
                onDone.run();
            }
        }));
        dialog.show();
    }

    private static EditText createPinInput(AppCompatActivity activity) {
        EditText input = new EditText(activity);
        input.setHint(R.string.pin_hint);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        return input;
    }

    private static FrameLayout wrapInput(AppCompatActivity activity, EditText input) {
        FrameLayout container = new FrameLayout(activity);
        int pad = Math.round(20 * activity.getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(input);
        return container;
    }
}
