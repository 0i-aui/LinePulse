package com.ahmedsameh.routerh188a.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class DailyUsageDelta(
    val date: String,
    val rxMb: Int,
    val txMb: Int,
    val hasMeasuredDelta: Boolean,
) {
    val totalMb: Int
        get() = (rxMb.toLong() + txMb.toLong()).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
}

/**
 * Stores router connection settings locally and encrypts the router password
 * using an AES-256-GCM key held inside the Android Keystore.
 *
 * Also tracks local daily WAN counter deltas without fake quota defaults.
 */
class SecureCredentialsStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): RouterConnectionSettings {
        val rawTheme = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val themeMode = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.SYSTEM
        val onboardingDone = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        // Fresh installs default to false (no silent demo data before user chooses in onboarding).
        val defaultDemo = false
        return RouterConnectionSettings(
            gatewayIp = prefs.getString(KEY_GATEWAY_IP, RouterConnectionSettings.DEFAULT_GATEWAY_IP)
                ?: RouterConnectionSettings.DEFAULT_GATEWAY_IP,
            username = prefs.getString(KEY_USERNAME, RouterConnectionSettings.DEFAULT_USERNAME)
                ?: RouterConnectionSettings.DEFAULT_USERNAME,
            hasSavedPassword = !prefs.getString(KEY_PASSWORD_ENC, null).isNullOrEmpty(),
            useDemoMode = prefs.getBoolean(KEY_DEMO_MODE, defaultDemo),
            themeMode = themeMode,
            onboardingCompleted = onboardingDone,
            requireLockForSensitiveActions = prefs.getBoolean(KEY_REQUIRE_LOCK, false),
            enableScreenProtection = prefs.getBoolean(KEY_FLAG_SECURE, false),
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
            .putBoolean(KEY_ONBOARDING_DONE, true)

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

    fun completeOnboarding(useDemoMode: Boolean) {
        prefs.edit()
            .putBoolean(KEY_ONBOARDING_DONE, true)
            .putBoolean(KEY_DEMO_MODE, useDemoMode)
            .apply()
    }

    fun saveSecurityOptions(requireLock: Boolean, enableFlagSecure: Boolean) {
        prefs.edit()
            .putBoolean(KEY_REQUIRE_LOCK, requireLock)
            .putBoolean(KEY_FLAG_SECURE, enableFlagSecure)
            .apply()
    }

    /**
     * Records a real cumulative WAN counter sample and accumulates today's local delta.
     * Never call this with mock/demo data.
     */
    fun recordUsageSample(rxMb: Int, txMb: Int): DailyUsageDelta {
        val today = todayIso()
        val savedDate = prefs.getString(KEY_USAGE_DATE, null)
        val hasLast = prefs.contains(KEY_LAST_RX_MB) && prefs.contains(KEY_LAST_TX_MB)
        val lastRx = prefs.getInt(KEY_LAST_RX_MB, 0)
        val lastTx = prefs.getInt(KEY_LAST_TX_MB, 0)
        var dailyRx = if (savedDate == today) prefs.getInt(KEY_DAILY_RX_MB, 0) else 0
        var dailyTx = if (savedDate == today) prefs.getInt(KEY_DAILY_TX_MB, 0) else 0

        val measured: Boolean
        if (!hasLast) {
            measured = false
        } else {
            val deltaRx = if (rxMb >= lastRx) rxMb - lastRx else rxMb
            val deltaTx = if (txMb >= lastTx) txMb - lastTx else txMb
            dailyRx = (dailyRx.toLong() + deltaRx.coerceAtLeast(0).toLong())
                .coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
            dailyTx = (dailyTx.toLong() + deltaTx.coerceAtLeast(0).toLong())
                .coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
            measured = true
        }

        prefs.edit()
            .putString(KEY_USAGE_DATE, today)
            .putInt(KEY_LAST_RX_MB, rxMb.coerceAtLeast(0))
            .putInt(KEY_LAST_TX_MB, txMb.coerceAtLeast(0))
            .putInt(KEY_DAILY_RX_MB, dailyRx)
            .putInt(KEY_DAILY_TX_MB, dailyTx)
            .putBoolean(KEY_USAGE_HAS_DELTA, measured || (savedDate == today && prefs.getBoolean(KEY_USAGE_HAS_DELTA, false)))
            .apply()

        return DailyUsageDelta(
            date = today,
            rxMb = dailyRx,
            txMb = dailyTx,
            hasMeasuredDelta = measured || (savedDate == today && prefs.getBoolean(KEY_USAGE_HAS_DELTA, false)),
        )
    }

    fun saveThemeMode(themeMode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, themeMode.name).apply()
    }

    fun clearPassword() {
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

    private fun todayIso(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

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
        private const val KEY_ONBOARDING_DONE = "onboarding_completed"
        private const val KEY_REQUIRE_LOCK = "require_lock_sensitive"
        private const val KEY_FLAG_SECURE = "enable_flag_secure"
        private const val KEY_USAGE_DATE = "usage_date"
        private const val KEY_LAST_RX_MB = "usage_last_rx_mb"
        private const val KEY_LAST_TX_MB = "usage_last_tx_mb"
        private const val KEY_DAILY_RX_MB = "usage_daily_rx_mb"
        private const val KEY_DAILY_TX_MB = "usage_daily_tx_mb"
        private const val KEY_USAGE_HAS_DELTA = "usage_has_delta"
        private const val ALIAS_PREFIX = "alias_"
        private const val MAX_ALIAS_LENGTH = 40
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "router_h188a_cred_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}
