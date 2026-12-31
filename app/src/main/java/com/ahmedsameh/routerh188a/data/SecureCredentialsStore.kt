package com.ahmedsameh.routerh188a.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores router connection settings locally and encrypts the router password
 * using an AES-256-GCM key held inside the Android Keystore.
 *
 */
class SecureCredentialsStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): RouterConnectionSettings {
        val rawTheme = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val themeMode = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.SYSTEM
        val onboardingDone = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        return RouterConnectionSettings(
            gatewayIp = prefs.getString(KEY_GATEWAY_IP, RouterConnectionSettings.DEFAULT_GATEWAY_IP)
                ?: RouterConnectionSettings.DEFAULT_GATEWAY_IP,
            username = prefs.getString(KEY_USERNAME, RouterConnectionSettings.DEFAULT_USERNAME)
                ?: RouterConnectionSettings.DEFAULT_USERNAME,
            hasSavedPassword = !prefs.getString(KEY_PASSWORD_ENC, null).isNullOrEmpty(),
            themeMode = themeMode,
            onboardingCompleted = onboardingDone,
            requireLockForSensitiveActions = prefs.getBoolean(KEY_REQUIRE_LOCK, false),
            enableScreenProtection = prefs.getBoolean(KEY_FLAG_SECURE, false),
        )
    }

    @Volatile
    var lastPasswordDecryptFailed: Boolean = false
        private set

    fun loadPassword(): String {
        val ivB64 = prefs.getString(KEY_PASSWORD_IV, null) ?: run {
            lastPasswordDecryptFailed = false
            return ""
        }
        val encB64 = prefs.getString(KEY_PASSWORD_ENC, null) ?: run {
            lastPasswordDecryptFailed = false
            return ""
        }
        return runCatching {
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(encB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.onSuccess {
            lastPasswordDecryptFailed = false
        }.onFailure {
            lastPasswordDecryptFailed = true
        }.getOrDefault("")
    }

    /** Loads the saved password or throws a clear Arabic error if Keystore decryption failed. */
    fun loadPasswordOrThrow(): String {
        val password = loadPassword()
        if (lastPasswordDecryptFailed) {
            throw IllegalStateException(
                "تعذر فك تشفير كلمة سر الراوتر المحفوظة (مفتاح Keystore تغيّر). أعد إدخال كلمة السر في الإعدادات.",
            )
        }
        return password
    }

    fun saveSettings(
        gatewayIp: String,
        username: String,
        newPassword: String?,
        themeMode: ThemeMode? = null,
    ): Boolean {
        val editor = prefs.edit()
            .putString(KEY_GATEWAY_IP, gatewayIp.trim().ifEmpty { RouterConnectionSettings.DEFAULT_GATEWAY_IP })
            .putString(KEY_USERNAME, username.trim().ifEmpty { RouterConnectionSettings.DEFAULT_USERNAME })
            .putBoolean(KEY_ONBOARDING_DONE, true)

        if (themeMode != null) {
            editor.putString(KEY_THEME_MODE, themeMode.name)
        }

        var passwordSavedOk = true
        if (newPassword != null) {
            lastPasswordDecryptFailed = false
            if (newPassword.isEmpty()) {
                editor.remove(KEY_PASSWORD_IV).remove(KEY_PASSWORD_ENC)
            } else {
                val attempt = encryptPasswordSafely(newPassword)
                val encryptedPair = attempt.pair
                if (encryptedPair != null) {
                    editor.putString(KEY_PASSWORD_IV, encryptedPair.first)
                    editor.putString(KEY_PASSWORD_ENC, encryptedPair.second)
                } else {
                    if (attempt.keyRecreated) {
                        // Old Keystore key was deleted; drop dead ciphertext so prefs stay consistent.
                        editor.remove(KEY_PASSWORD_IV).remove(KEY_PASSWORD_ENC)
                    }
                    passwordSavedOk = false
                }
            }
        }
        editor.apply()
        return passwordSavedOk
    }

    fun completeOnboarding() {
        prefs.edit()
            .putBoolean(KEY_ONBOARDING_DONE, true)
            .remove("demo_mode")
            .apply()
    }

    /** Saved SHA-256 fingerprint of the router certificate (first-use pin), scoped by gateway host. */
    fun loadCertificatePin(gatewayIp: String? = null): String? {
        val pin = prefs.getString(KEY_CERT_PIN, null)?.takeIf { it.isNotBlank() } ?: return null
        if (gatewayIp == null) return pin
        val savedHost = prefs.getString(KEY_CERT_PIN_HOST, null)
        return if (isPinHostMatch(savedHost, gatewayIp)) pin else null
    }

    fun saveCertificatePin(pin: String, gatewayIp: String? = null) {
        val editor = prefs.edit().putString(KEY_CERT_PIN, pin.trim())
        if (!gatewayIp.isNullOrBlank()) {
            editor.putString(KEY_CERT_PIN_HOST, gatewayIp.trim())
        }
        editor.apply()
    }

    fun clearCertificatePin() {
        prefs.edit()
            .remove(KEY_CERT_PIN)
            .remove(KEY_CERT_PIN_HOST)
            .apply()
    }

    fun saveSecurityOptions(requireLock: Boolean, enableFlagSecure: Boolean) {
        prefs.edit()
            .putBoolean(KEY_REQUIRE_LOCK, requireLock)
            .putBoolean(KEY_FLAG_SECURE, enableFlagSecure)
            .apply()
    }

    fun saveThemeMode(themeMode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, themeMode.name).apply()
    }

    fun clearPassword() {
        lastPasswordDecryptFailed = false
        prefs.edit()
            .remove(KEY_PASSWORD_IV)
            .remove(KEY_PASSWORD_ENC)
            .apply()
    }

    fun loadDeviceAliases(): Map<String, String> {
        val raw = prefs.all
        return buildMap {
            for ((k, v) in raw) {
                if (k.startsWith(ALIAS_PREFIX) && v is String && v.isNotBlank()) {
                    put(k.removePrefix(ALIAS_PREFIX), v)
                }
            }
        }
    }

    fun saveDeviceAlias(macAddress: String, alias: String) {
        val key = ALIAS_PREFIX + NetworkValidators.normalizeMac(macAddress)
        val trimmed = alias.trim().take(MAX_ALIAS_LENGTH)
        prefs.edit().apply {
            if (trimmed.isEmpty()) remove(key) else putString(key, trimmed)
        }.apply()
    }

    private data class EncryptAttempt(
        val pair: Pair<String, String>?,
        val keyRecreated: Boolean,
    )

    private fun encryptPasswordSafely(plaintext: String): EncryptAttempt {
        val bytes = plaintext.toByteArray(Charsets.UTF_8)
        var keyRecreated = false
        try {
            val pair = runCatching {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
                val encrypted = cipher.doFinal(bytes)
                Base64.encodeToString(cipher.iv, Base64.NO_WRAP) to
                    Base64.encodeToString(encrypted, Base64.NO_WRAP)
            }.recoverCatching {
                keyRecreated = true
                recreateKey()
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
                val encrypted = cipher.doFinal(bytes)
                Base64.encodeToString(cipher.iv, Base64.NO_WRAP) to
                    Base64.encodeToString(encrypted, Base64.NO_WRAP)
            }.getOrNull()
            return EncryptAttempt(pair = pair, keyRecreated = keyRecreated)
        } finally {
            bytes.fill(0)
        }
    }

    private fun recreateKey() {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val PREFS_NAME = "router_h188a_prefs"
        private const val KEY_GATEWAY_IP = "gateway_ip"
        private const val KEY_USERNAME = "username"
        private const val KEY_PASSWORD_ENC = "password_enc"
        private const val KEY_PASSWORD_IV = "password_iv"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ONBOARDING_DONE = "onboarding_completed"
        private const val KEY_REQUIRE_LOCK = "require_lock_sensitive"
        private const val KEY_FLAG_SECURE = "enable_flag_secure"
        private const val KEY_CERT_PIN = "router_cert_pin_sha256"
        private const val KEY_CERT_PIN_HOST = "router_cert_pin_host"
        private const val ALIAS_PREFIX = "alias_"
        private const val MAX_ALIAS_LENGTH = 40
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "router_h188a_cred_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        /**
         * Returns true only if [savedHost] matches [requestedHost] (case-insensitive),
         * or if [savedHost] is absent (legacy pre-host-scoping pin) and [requestedHost]
         * is the default gateway IP.
         */
        internal fun isPinHostMatch(savedHost: String?, requestedHost: String): Boolean {
            val cleanSaved = savedHost?.trim()
            val cleanRequested = requestedHost.trim()
            if (cleanSaved.isNullOrEmpty()) {
                return cleanRequested == RouterConnectionSettings.DEFAULT_GATEWAY_IP
            }
            return cleanSaved.equals(cleanRequested, ignoreCase = true)
        }
    }
}
