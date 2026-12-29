package com.example.security

import android.content.Context
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class LockMode(val labelRu: String) {
    PIN("PIN-код (4 цифры)"),
    PASSWORD("Пароль")
}

data class LockSettings(
    val enabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val mode: LockMode = LockMode.PIN,
    val hasSecret: Boolean = false,
    val lockTimeoutSeconds: Int = 60,
    val lockoutUntilMs: Long = 0L,
    val failedAttempts: Int = 0,
)

class AppLockManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): LockSettings = LockSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        biometricEnabled = prefs.getBoolean(KEY_BIOMETRIC, false),
        mode = if (prefs.getString(KEY_MODE, "PIN") == "PASSWORD") LockMode.PASSWORD else LockMode.PIN,
        hasSecret = !prefs.getString(KEY_HASH, null).isNullOrBlank(),
        lockTimeoutSeconds = prefs.getInt(KEY_TIMEOUT, 60),
        lockoutUntilMs = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L),
        failedAttempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0),
    )

    fun saveSecret(secret: String, mode: LockMode) {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val hash = deriveKey(secret, salt, ITERATIONS)
        prefs.edit()
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .putInt(KEY_ITERATIONS, ITERATIONS)
            .putString(KEY_MODE, mode.name)
            .putBoolean(KEY_ENABLED, true)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
    }

    fun verifySecret(secret: String): Boolean {
        val now = System.currentTimeMillis()
        val lockoutUntil = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        if (now < lockoutUntil) return false

        val saltB64 = prefs.getString(KEY_SALT, null) ?: return false
        val hashB64 = prefs.getString(KEY_HASH, null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(hashB64, Base64.NO_WRAP)
        val iterations = prefs.getInt(KEY_ITERATIONS, LEGACY_ITERATIONS).coerceAtLeast(LEGACY_ITERATIONS)
        val actual = deriveKey(secret, salt, iterations)
        val ok = MessageDigest.isEqual(expected, actual)

        if (ok) {
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCKOUT_UNTIL, 0L)
                .apply()
            if (iterations < ITERATIONS) {
                saveSecret(secret, loadSettings().mode)
            }
        } else {
            val attempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
            val newLockout = if (attempts >= MAX_ATTEMPTS) now + LOCKOUT_MS else 0L
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, attempts)
                .putLong(KEY_LOCKOUT_UNTIL, newLockout)
                .apply()
        }
        return ok
    }

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    fun setLockTimeout(seconds: Int) {
        prefs.edit().putInt(KEY_TIMEOUT, seconds).apply()
    }

    fun clearLock() {
        prefs.edit()
            .remove(KEY_HASH)
            .remove(KEY_SALT)
            .remove(KEY_ITERATIONS)
            .putBoolean(KEY_ENABLED, false)
            .putBoolean(KEY_BIOMETRIC, false)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
    }

    fun canUseBiometrics(): Boolean {
        val manager = BiometricManager.from(appContext)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        return manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun showBiometricPrompt(
        activity: FragmentActivity,
        title: String = "Вход в FinTrack",
        subtitle: String = "Приложите отпечаток пальца для доступа",
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    prefs.edit()
                        .putInt(KEY_FAILED_ATTEMPTS, 0)
                        .putLong(KEY_LOCKOUT_UNTIL, 0L)
                        .apply()
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        onError(errString.toString())
                    }
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    onError("Отпечаток не распознан")
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("Использовать пароль")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .build()

        prompt.authenticate(promptInfo)
    }

    private fun deriveKey(secret: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    companion object {
        private const val PREFS_NAME = "fintrek_security_prefs"
        private const val KEY_ENABLED = "lock_enabled"
        private const val KEY_BIOMETRIC = "biometric_enabled"
        private const val KEY_MODE = "lock_mode"
        private const val KEY_SALT = "secret_salt"
        private const val KEY_HASH = "secret_hash"
        private const val KEY_ITERATIONS = "secret_iterations"
        private const val KEY_TIMEOUT = "lock_timeout_sec"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until"
        private const val LEGACY_ITERATIONS = 12_000
        private const val ITERATIONS = 120_000
        private const val KEY_LENGTH_BITS = 256
        private const val MAX_ATTEMPTS = 5
        private const val LOCKOUT_MS = 30_000L
    }
}
