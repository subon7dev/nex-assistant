package com.nex.assistant.security

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores user-provided secrets (e.g. a Gemini API key) encrypted on-device
 * using Android Keystore-backed keys. Nothing is hardcoded or committed.
 *
 * Production note: for client-to-server apps, prefer a secure backend issuing
 * short-lived ephemeral tokens (see Gemini Live "ephemeral tokens"). This
 * store is the on-device fallback for a user-supplied key.
 */
class SecureKeyStore(context: Context) {

    private val appContext = context.applicationContext

    private val prefs by lazy {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        EncryptedSharedPreferences.create(
            appContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun setGeminiApiKey(key: String) {
        prefs.edit().putString(KEY_GEMINI_API_KEY, key.trim()).apply()
    }

    fun getGeminiApiKey(): String? =
        prefs.getString(KEY_GEMINI_API_KEY, null)?.takeIf { it.isNotBlank() }

    fun clearGeminiApiKey() {
        prefs.edit().remove(KEY_GEMINI_API_KEY).apply()
    }

    fun hasGeminiApiKey(): Boolean = getGeminiApiKey() != null

    companion object {
        private const val PREFS_NAME = "nex_secure_prefs"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    }
}
