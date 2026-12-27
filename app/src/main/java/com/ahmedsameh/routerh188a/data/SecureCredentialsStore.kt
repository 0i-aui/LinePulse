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
 * Non-secret settings (gateway IP, username, demo-mode toggle) are stored in
 * private SharedPreferences; the password is never persisted in plaintext.
 */
class SecureCredentialsStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): RouterConnectionSettings {
        val rawTheme = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val themeMode = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.SYSTEM
        return RouterConnectionSettings(
            gatewayIp = prefs.getString(KEY_GATEWAY_IP, RouterConnectionSettings.DEFAULT_GATEWAY_IP)
                ?: RouterConnectionSettings.DEFAULT_GATEWAY_IP,
            username = prefs.getString(KEY_USERNAME, RouterConnectionSettings.DEFAULT_USERNAME)
                ?: RouterConnectionSettings.DEFAULT_USERNAME,
            hasSavedPassword = !prefs.getString(KEY_PASSWORD_ENC, null).isNullOrEmpty(),
            useDemoMode = prefs.getBoolean(KEY_DEMO_MODE, true),
            themeMode = themeMode,
            amoledBlack = prefs.getBoolean(KEY_AMOLED_BLACK, false),
            autoRefreshSeconds = prefs.getInt(KEY_AUTO_REFRESH_SECONDS, 0),
            quota = QuotaConfig(
                totalGb = prefs.getInt(KEY_QUOTA_TOTAL_GB, 250).coerceAtLeast(10),
                remainingGb = prefs.getFloat(KEY_QUOTA_REMAINING_GB, 142.0f).toDouble().coerceAtLeast(0.0),
                daysLeftInCycle = prefs.getInt(KEY_QUOTA_DAYS_LEFT, 14).coerceIn(0, 31),
            ),
        )
    }

    fun loadPassword(): String {
        val ivB64 = prefs.getString(KEY_PASSWORD_IV, null) ?: return ""
        val encB64 = prefs.getString(KEY_PASSWORD_ENC, null) ?: return ""
        return runCatching {
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(encB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrDefault("")
    }

    fun saveSettings(
        gatewayIp: String,
        username: String,
        newPassword: String?,
        useDemoMode: Boolean,
        themeMode: ThemeMode? = null,
    ): Boolean {
        val editor = prefs.edit()
            .putString(KEY_GATEWAY_IP, gatewayIp.trim().ifEmpty { RouterConnectionSettings.DEFAULT_GATEWAY_IP })
            .putString(KEY_USERNAME, username.trim().ifEmpty { RouterConnectionSettings.DEFAULT_USERNAME })
            .putBoolean(KEY_DEMO_MODE, useDemoMode)

        if (themeMode != null) {
            editor.putString(KEY_THEME_MODE, themeMode.name)
        }

        var passwordSavedOk = true
        if (newPassword != null) {
            if (newPassword.isEmpty()) {
                editor.remove(KEY_PASSWORD_IV).remove(KEY_PASSWORD_ENC)
            } else {
                val encryptedPair = encryptPasswordSafely(newPassword)
                if (encryptedPair != null) {
                    editor.putString(KEY_PASSWORD_IV, encryptedPair.first)
                    editor.putString(KEY_PASSWORD_ENC, encryptedPair.second)
                } else {
                    passwordSavedOk = false
                }
            }
        }
        editor.apply()
        return passwordSavedOk
    }

    private fun encryptPasswordSafely(plaintext: String): Pair<String, String>? {
        val bytes = plaintext.toByteArray(Charsets.UTF_8)
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(bytes)
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP) to
                Base64.encodeToString(encrypted, Base64.NO_WRAP)
        }.recoverCatching {
            recreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(bytes)
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP) to
                Base64.encodeToString(encrypted, Base64.NO_WRAP)
        }.getOrNull()
    }

    fun saveThemeMode(themeMode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, themeMode.name).apply()
    }

    fun saveAmoledBlack(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AMOLED_BLACK, enabled).apply()
    }

    fun saveAutoRefreshSeconds(seconds: Int) {
        val allowed = if (seconds in RouterConnectionSettings.AUTO_REFRESH_OPTIONS_SECONDS) seconds else 0
        prefs.edit().putInt(KEY_AUTO_REFRESH_SECONDS, allowed).apply()
    }

    fun saveQuotaConfig(quota: QuotaConfig) {
        prefs.edit()
            .putInt(KEY_QUOTA_TOTAL_GB, quota.totalGb.coerceAtLeast(10))
            .putFloat(KEY_QUOTA_REMAINING_GB, quota.remainingGb.coerceIn(0.0, quota.totalGb.toDouble()).toFloat())
            .putInt(KEY_QUOTA_DAYS_LEFT, quota.daysLeftInCycle.coerceIn(0, 31))
            .apply()
    }

    fun clearPassword() {
        prefs.edit()
            .remove(KEY_PASSWORD_IV)
            .remove(KEY_PASSWORD_ENC)
            .apply()
    }

    fun clearAllDeviceAliases() {
        val editor = prefs.edit()
        for (k in prefs.all.keys) {
            if (k.startsWith(ALIAS_PREFIX)) {
                editor.remove(k)
            }
        }
        editor.apply()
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
        private const val KEY_DEMO_MODE = "demo_mode"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AMOLED_BLACK = "amoled_black"
        private const val KEY_AUTO_REFRESH_SECONDS = "auto_refresh_seconds"
        private const val KEY_QUOTA_TOTAL_GB = "quota_total_gb"
        private const val KEY_QUOTA_REMAINING_GB = "quota_remaining_gb"
        private const val KEY_QUOTA_DAYS_LEFT = "quota_days_left"
        private const val ALIAS_PREFIX = "alias_"
        private const val MAX_ALIAS_LENGTH = 40
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "router_h188a_cred_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}
