package com.aibuddy.assistant.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.aibuddy.assistant.tools.GoogleApi
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    private lateinit var prefs: Prefs
    private var gmailStatus by mutableStateOf("")

    private val gmailConsent =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            try {
                val auth = Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(result.data)
                prefs.gmailConnected = auth.accessToken != null
                gmailStatus = if (prefs.gmailConnected) "Google connected ✓" else "Google was not connected."
            } catch (e: Exception) {
                gmailStatus = "Google sign-in failed: ${e.message}"
            }
        }

    private val permissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        gmailStatus = if (prefs.gmailConnected || !prefs.googleRefreshToken.isNullOrBlank()) "Google connected ✓" else ""
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color.Black, surface = Color.Black)) {
                SettingsScreen()
            }
        }
    }

    private fun connectGmail() {
        gmailStatus = "Connecting…"
        lifecycleScope.launch {
            try {
                val result = GoogleApi.authorizeWithPlayServices(this@SettingsActivity)
                val pending = result.pendingIntent
                if (result.hasResolution() && pending != null) {
                    gmailConsent.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else {
                    prefs.gmailConnected = true
                    gmailStatus = "Google connected ✓"
                }
            } catch (e: Exception) {
                gmailStatus = "Google sign-in failed: ${e.message}. See the setup guide (Google section)."
            }
        }
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    @Composable
    private fun SettingsScreen() {
        var key by remember { mutableStateOf(prefs.apiKey.orEmpty()) }
        var model by remember { mutableStateOf(prefs.model) }
        var quality by remember { mutableStateOf(prefs.quality) }
        var language by remember { mutableStateOf(prefs.language) }
        var handsFree by remember { mutableStateOf(prefs.handsFree) }

        Column(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Text("Buddy settings", fontSize = 26.sp, color = Color.White)

            Section("Claude API key")
            OutlinedTextField(
                value = key,
                onValueChange = { key = it; prefs.apiKey = it },
                label = { Text("sk-ant-…") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Hint("Create a key at console.anthropic.com → API keys. It is stored encrypted on this phone only.")
            OutlinedButton(onClick = {
                open(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.anthropic.com/settings/keys")))
            }) { Text("Get a key") }

            Section("Brain")
            Prefs.MODELS.forEach { (id, label) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = model == id, onClick = { model = id; prefs.model = id })
                    Text(label, color = Color.White)
                }
            }

            Section("Answer quality")
            Prefs.QUALITIES.forEach { (id, label) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = quality == id, onClick = { quality = id; prefs.quality = id })
                    Text(label, color = Color.White)
                }
            }

            Section("Voice")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Hands-free: keep listening when Buddy asks you something", color = Color.White, modifier = Modifier.weight(1f))
                Switch(checked = handsFree, onCheckedChange = { handsFree = it; prefs.handsFree = it })
            }
            OutlinedTextField(
                value = language,
                onValueChange = { language = it; prefs.language = it },
                label = { Text("Language (blank = phone default, e.g. en-US, fa-IR, de-DE)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Section("Google: Gmail, Calendar, to-do list")
            Button(onClick = { connectGmail() }) { Text("Connect Google") }
            if (gmailStatus.isNotEmpty()) Hint(gmailStatus)
            Hint("Buddy can read (never send or delete) email, and manage your calendar events and Google Tasks to-do list. Needs a one-time Google setup, see the guide.")

            Section("Permissions")
            Button(onClick = {
                permissions.launch(
                    arrayOf(
                        Manifest.permission.RECORD_AUDIO,
                        Manifest.permission.READ_CONTACTS,
                        Manifest.permission.CALL_PHONE,
                        Manifest.permission.READ_CALENDAR,
                    )
                )
            }) { Text("Allow microphone, contacts, calls, calendar") }

            Section("Use your phone less")
            Hint("Make Buddy your home screen so the phone opens to Buddy instead of your apps. You can switch back here any time.")
            OutlinedButton(onClick = { open(Intent(Settings.ACTION_HOME_SETTINGS)) }) { Text("Choose home screen app") }
            Hint("Make Buddy your assistant so holding the power or home button opens it listening.")
            OutlinedButton(onClick = { open(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }) {
                Text("Choose default assistant")
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { finish() },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6FD3FF), contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Done") }
            Spacer(Modifier.height(24.dp))
        }
    }

    @Composable
    private fun Section(title: String) {
        Spacer(Modifier.height(6.dp))
        Text(title, color = Color(0xFF6FD3FF), fontSize = 16.sp)
    }

    @Composable
    private fun Hint(text: String) {
        Text(text, color = Color(0xFF8A93A6), fontSize = 13.sp)
    }
}
