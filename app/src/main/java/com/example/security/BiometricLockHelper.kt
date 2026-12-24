package com.example.security

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

object BiometricLockHelper {

    fun isDeviceAuthenticationAvailable(context: Context): Boolean {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bm = context.getSystemService(BiometricManager::class.java)
            val status = bm?.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            return status == BiometricManager.BIOMETRIC_SUCCESS || keyguard?.isDeviceSecure == true
        }
        return keyguard?.isDeviceSecure == true
    }

    fun authenticate(
        context: Context,
        title: String = "Unlock Ramble",
        subtitle: String = "Verify your identity to access your private voice notes",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            onError("Biometric prompt requires Android 10 or higher.")
            return
        }

        if (!isDeviceAuthenticationAvailable(context)) {
            onError("Set up a fingerprint, face unlock, or screen lock PIN in Android Settings first.")
            return
        }

        runCatching {
            val builder = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }

            val prompt = builder.build()
            val cancellationSignal = CancellationSignal()
            val executor = ContextCompat.getMainExecutor(context)

            prompt.authenticate(
                cancellationSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        onError(errString?.toString()?.takeIf { it.isNotBlank() } ?: "Authentication cancelled")
                    }

                    override fun onAuthenticationFailed() {
                        // System prompt handles retry feedback inline
                    }
                }
            )
        }.onFailure { err ->
            onError(err.localizedMessage ?: "Biometric prompt unavailable on this device.")
        }
    }
}
