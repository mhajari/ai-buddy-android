package com.aibuddy.assistant.wear

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import com.aibuddy.assistant.settings.Prefs

/**
 * Sets the API key (and optionally model and language) from a computer:
 *   adb shell am start -n com.aibuddy.assistant/com.aibuddy.assistant.wear.KeySetupActivity --es api_key "sk-ant-..."
 * Protected by the DUMP permission in the manifest, which only the ADB shell has.
 */
class KeySetupActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        intent.getStringExtra("api_key")?.takeIf { it.isNotBlank() }?.let { prefs.apiKey = it }
        intent.getStringExtra("model")?.takeIf { it.isNotBlank() }?.let { prefs.model = it }
        intent.getStringExtra("language")?.let { prefs.language = it }
        intent.getStringExtra("quality")?.takeIf { it.isNotBlank() }?.let { prefs.quality = it.lowercase() }
        Toast.makeText(
            this,
            if (prefs.apiKey.isNullOrBlank()) "No API key given" else "Buddy is ready!",
            Toast.LENGTH_LONG,
        ).show()
        finish()
    }
}
