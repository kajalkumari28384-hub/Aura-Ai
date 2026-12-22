package com.aura.ai.core.security

import android.content.Context
import android.content.SharedPreferences
import com.aura.ai.ai.ProviderId
import com.aura.ai.core.util.AppLogger

/**
 * Secure credential storage: API keys are encrypted with [KeystoreCrypto]
 * (Android Keystore AES-GCM) before they touch SharedPreferences.
 * Keys are never logged and never leave the device except to their own provider.
 */
class CredentialStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("aura_credentials", Context.MODE_PRIVATE)

    fun saveKey(provider: ProviderId, apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            deleteKey(provider)
            return
        }
        val encrypted = KeystoreCrypto.encrypt(trimmed)
        prefs.edit().putString(keyName(provider), encrypted).apply()
        AppLogger.i(TAG, "Stored API key for ${provider.display} (masked=${mask(trimmed)})")
    }

    fun getKey(provider: ProviderId): String? {
        val payload = prefs.getString(keyName(provider), null) ?: return null
        val plain = KeystoreCrypto.decrypt(payload)
        if (plain == null) {
            AppLogger.w(TAG, "Could not decrypt stored key for ${provider.display}; removing it")
            deleteKey(provider)
        }
        return plain
    }

    fun hasKey(provider: ProviderId): Boolean = getKey(provider) != null

    fun deleteKey(provider: ProviderId) {
        prefs.edit().remove(keyName(provider)).apply()
        AppLogger.i(TAG, "Deleted API key for ${provider.display}")
    }

    /** Masked representation safe to show in the UI, e.g. `sk-1…abcd`. */
    fun maskedKey(provider: ProviderId): String? {
        val key = getKey(provider) ?: return null
        return mask(key)
    }

    private fun keyName(provider: ProviderId): String = "cred_${provider.name.lowercase()}"

    private fun mask(key: String): String = when {
        key.length <= 8 -> "****"
        else -> key.take(4) + "…" + key.takeLast(4)
    }

    companion object {
        private const val TAG = "CredentialStore"
    }
}
