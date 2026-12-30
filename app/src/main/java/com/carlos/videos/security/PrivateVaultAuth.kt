package com.carlos.videos.security

import android.content.DialogInterface
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.text.InputFilter
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.carlos.videos.R
import com.carlos.videos.data.LibraryPreferences
import com.google.android.material.dialog.MaterialAlertDialogBuilder

object PrivateVaultAuth {
    private const val AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    @JvmStatic
    fun authenticate(
        activity: AppCompatActivity,
        preferences: LibraryPreferences,
        onSuccess: Runnable
    ) {
        val canBiometric = canUseBiometrics(activity)
        when {
            preferences.hasPrivatePin() -> showVerifyPinDialog(activity, preferences, canBiometric, onSuccess)
            canBiometric -> launchBiometricPrompt(activity, onSuccess)
            else -> showSetPinDialog(activity, preferences, allowEmpty = false, onDone = onSuccess)
        }
    }

    @JvmStatic
    fun showManagePinDialog(
        activity: AppCompatActivity,
        preferences: LibraryPreferences,
        onChanged: Runnable?
    ) {
        if (!preferences.hasPrivatePin()) {
            showSetPinDialog(activity, preferences, allowEmpty = false, onDone = onChanged)
            return
        }
        val options = arrayOf(
            activity.getString(R.string.change_pin),
            activity.getString(R.string.remove_pin)
        )
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.setting_private_pin)
            .setItems(options) { _, which ->
                if (which == 0) {
                    showVerifyPinDialog(activity, preferences, false) {
                        showSetPinDialog(activity, preferences, allowEmpty = false, onDone = onChanged)
                    }
                } else {
                    showVerifyPinDialog(activity, preferences, false) {
                        preferences.clearPrivatePin()
                        Toast.makeText(activity, R.string.pin_removed, Toast.LENGTH_SHORT).show()
                        onChanged?.run()
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun canUseBiometrics(activity: AppCompatActivity): Boolean {
        val manager = activity.getSystemService(BiometricManager::class.java) ?: return false
        return manager.canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun launchBiometricPrompt(activity: AppCompatActivity, onSuccess: Runnable?) {
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(activity.getString(R.string.auth_private_title))
            .setSubtitle(activity.getString(R.string.auth_private_subtitle))
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()

        val signal = CancellationSignal()
        prompt.authenticate(
            signal,
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        onSuccess?.run()
                    }
                }
            }
        )
    }

    private fun showVerifyPinDialog(
        activity: AppCompatActivity,
        preferences: LibraryPreferences,
        offerBiometrics: Boolean,
        onSuccess: Runnable?
    ) {
        val input = createPinInput(activity)
        val container = wrapInput(activity, input)

        val builder = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.pin_dialog_title)
            .setView(container)
            .setPositiveButton(R.string.close, null)
            .setNegativeButton(R.string.cancel, null)
        if (offerBiometrics) {
            builder.setNeutralButton(R.string.use_biometrics) { _, _ ->
                launchBiometricPrompt(activity, onSuccess)
            }
        }
        val dialog = builder.create()
        dialog.setOnShowListener {
            val positive = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
            positive.setText(android.R.string.ok)
            positive.setOnClickListener {
                val entered = input.text.toString()
                if (preferences.verifyPrivatePin(entered)) {
                    dialog.dismiss()
                    onSuccess?.run()
                } else {
                    input.error = activity.getString(R.string.pin_invalid)
                    input.setText("")
                }
            }
        }
        dialog.show()
    }

    private fun showSetPinDialog(
        activity: AppCompatActivity,
        preferences: LibraryPreferences,
        allowEmpty: Boolean,
        onDone: Runnable?
    ) {
        val input = createPinInput(activity)
        val container = wrapInput(activity, input)

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.pin_set_title)
            .setView(container)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val pin = input.text.toString().trim()
                if (!allowEmpty && (pin.length != 4 || !pin.all { it.isDigit() })) {
                    input.error = activity.getString(R.string.pin_must_be_4_digits)
                    return@setOnClickListener
                }
                preferences.setPrivatePin(pin)
                Toast.makeText(activity, R.string.pin_saved, Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                onDone?.run()
            }
        }
        dialog.show()
    }

    private fun createPinInput(activity: AppCompatActivity): EditText =
        EditText(activity).apply {
            setHint(R.string.pin_hint)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(InputFilter.LengthFilter(4))
        }

    private fun wrapInput(activity: AppCompatActivity, input: EditText): FrameLayout =
        FrameLayout(activity).apply {
            val pad = Math.round(20 * activity.resources.displayMetrics.density)
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
}
