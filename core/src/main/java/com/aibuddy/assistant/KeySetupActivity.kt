package com.aibuddy.assistant

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import com.aibuddy.assistant.settings.Prefs
import com.aibuddy.assistant.tools.GoogleApi

/**
 * Receives settings from a computer over ADB, on the phone or the watch:
 *   adb shell am start -n com.aibuddy.assistant/com.aibuddy.assistant.KeySetupActivity --es api_key "sk-ant-..."
 * Optional extras: model, language, quality, google_client_id, google_client_secret,
 * google_refresh_token (sent by tools/google_signin.ps1).
 * Protected by the DUMP permission in the manifest, which only the ADB shell has, so
 * other apps on the device can't change these settings.
 */
open class KeySetupActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        fun extra(name: String) = intent.getStringExtra(name)?.trim()?.takeIf { it.isNotEmpty() }
        extra("api_key")?.let { prefs.apiKey = it }
        extra("model")?.let { prefs.model = it }
        intent.getStringExtra("language")?.let { prefs.language = it }
        extra("quality")?.let { prefs.quality = it.lowercase() }
        val google = extra("google_refresh_token")
        if (google != null) {
            prefs.googleClientId = extra("google_client_id")
            prefs.googleClientSecret = extra("google_client_secret")
            prefs.googleRefreshToken = google
            GoogleApi.forgetToken()
        }
        val message = when {
            google != null -> "Google connected! Calendar, to-do list and Gmail are ready."
            prefs.apiKey.isNullOrBlank() -> "No API key given"
            else -> "Buddy is ready!"
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }
}
