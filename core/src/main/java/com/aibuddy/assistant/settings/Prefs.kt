package com.aibuddy.assistant.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** App settings. The API key is stored encrypted on the phone only. */
class Prefs(context: Context) {
    private val prefs: SharedPreferences = try {
        EncryptedSharedPreferences.create(
            context,
            "buddy_secure_prefs",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (e: Exception) {
        // Very rare keystore problems: fall back to normal private storage.
        context.getSharedPreferences("buddy_prefs", Context.MODE_PRIVATE)
    }

    var apiKey: String?
        get() = prefs.getString("api_key", null)
        set(value) = prefs.edit().putString("api_key", value?.trim()).apply()

    var model: String
        get() = prefs.getString("model", DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(value) = prefs.edit().putString("model", value).apply()

    /** Answer quality: "quick", "balanced" or "best" (default). */
    var quality: String
        get() = prefs.getString("quality", "best") ?: "best"
        set(value) = prefs.edit().putString("quality", value).apply()

    /** Listen again automatically after Buddy finishes speaking. */
    var handsFree: Boolean
        get() = prefs.getBoolean("hands_free", true)
        set(value) = prefs.edit().putBoolean("hands_free", value).apply()

    /** BCP-47 language tag for speech, e.g. "en-US". Empty means phone default. */
    var language: String
        get() = prefs.getString("language", "") ?: ""
        set(value) = prefs.edit().putString("language", value.trim()).apply()

    /** From the one-time PC Google sign-in (tools/google_signin.ps1), sent over ADB. */
    var googleClientId: String?
        get() = prefs.getString("google_client_id", null)
        set(value) = prefs.edit().putString("google_client_id", value).apply()

    var googleClientSecret: String?
        get() = prefs.getString("google_client_secret", null)
        set(value) = prefs.edit().putString("google_client_secret", value).apply()

    var googleRefreshToken: String?
        get() = prefs.getString("google_refresh_token", null)
        set(value) = prefs.edit().putString("google_refresh_token", value).apply()

    var gmailAccount: String?
        get() = prefs.getString("gmail_account", null)
        set(value) = prefs.edit().putString("gmail_account", value).apply()

    var gmailConnected: Boolean
        get() = prefs.getBoolean("gmail_connected", false)
        set(value) = prefs.edit().putBoolean("gmail_connected", value).apply()

    companion object {
        const val DEFAULT_MODEL = "claude-opus-5-5"
        val QUALITIES = listOf(
            "best" to "Best: thinks hard, checks the web (slower)",
            "balanced" to "Balanced",
            "quick" to "Quick: fastest, for simple things",
        )
        val MODELS = listOf(
            "claude-opus-5-5" to "Claude Opus 5.5 (smartest)",
            "claude-sonnet-5-5" to "Claude Sonnet 5.5 (faster, cheaper)",
            "claude-haiku-5-5" to "Claude Haiku 5.5 (fastest, cheapest)",
        )
    }
}
