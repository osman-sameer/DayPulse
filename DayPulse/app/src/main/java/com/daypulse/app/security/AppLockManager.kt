/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Zero-overhead, offline App Lock & Individual Chat Lock security helper.
 * - Uses Android BiometricPrompt (Fingerprint / Face) with PBKDF2-SHA256 backup PIN.
 * - Never stores plaintext PINs; only a random 16-byte salt + 256-bit derived hash.
 */
object AppLockManager {

    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 65_536
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 6

    fun isValidPin(pin: String): Boolean =
        pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it.isDigit() }

    /**
     * Generates a fresh salted PBKDF2-SHA256 hash pair (saltBase64 to hashBase64).
     */
    fun hashPin(pin: String): Pair<String, String> {
        require(isValidPin(pin)) { "PIN must be $MIN_PIN_LENGTH–$MAX_PIN_LENGTH digits" }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = deriveKey(pin, salt)
        val enc = Base64.getEncoder()
        return enc.encodeToString(salt) to enc.encodeToString(hash)
    }

    /**
     * Constant-time verification of a candidate PIN against stored salt & hash.
     */
    fun verifyPin(candidatePin: String, saltBase64: String, expectedHashBase64: String): Boolean {
        if (!isValidPin(candidatePin) || saltBase64.isBlank() || expectedHashBase64.isBlank()) {
            return false
        }
        return runCatching {
            val dec = Base64.getDecoder()
            val salt = dec.decode(saltBase64)
            val expected = dec.decode(expectedHashBase64)
            val actual = deriveKey(candidatePin, salt)
            MessageDigest.isEqual(actual, expected)
        }.getOrDefault(false)
    }

    private fun deriveKey(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGO).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun canUseBiometrics(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        val result = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        return result == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticateWithBiometrics(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onUsePin: () -> Unit,
        onError: (String) -> Unit = {}
    ) {
        if (!canUseBiometrics(activity)) {
            onUsePin()
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    when (errorCode) {
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_CANCELED -> onUsePin()
                        else -> {
                            onError(errString.toString())
                            onUsePin()
                        }
                    }
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .setNegativeButtonText("Use PIN")
            .build()
        runCatching { prompt.authenticate(promptInfo) }.onFailure { onUsePin() }
    }
}
