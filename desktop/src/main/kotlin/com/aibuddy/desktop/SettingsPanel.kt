package com.aibuddy.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@Composable
fun SettingsPanel(
    prefs: DesktopPrefs,
    google: GoogleApi,
    onAlwaysOnTop: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var apiKey by remember { mutableStateOf(prefs.apiKey.orEmpty()) }
    var showKey by remember { mutableStateOf(false) }
    var model by remember { mutableStateOf(prefs.model) }
    var quality by remember { mutableStateOf(prefs.quality) }
    var language by remember { mutableStateOf(prefs.language) }
    var handsFree by remember { mutableStateOf(prefs.handsFree) }
    var speak by remember { mutableStateOf(prefs.speakReplies) }
    var onTop by remember { mutableStateOf(prefs.alwaysOnTop) }
    var clientId by remember { mutableStateOf(prefs.googleClientId.orEmpty()) }
    var clientSecret by remember { mutableStateOf(prefs.googleClientSecret.orEmpty()) }
    var account by remember { mutableStateOf(prefs.googleAccount.orEmpty()) }
    var connected by remember { mutableStateOf(google.isConnected) }
    var googleStatus by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun saveAndClose() {
        prefs.apiKey = apiKey
        prefs.model = model
        prefs.quality = quality
        prefs.language = language
        prefs.handsFree = handsFree
        prefs.speakReplies = speak
        prefs.alwaysOnTop = onTop
        onAlwaysOnTop(onTop)
        onClose()
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xF2000000)).clickable(enabled = false) {},
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Settings", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)

            Section("Claude API key")
            Note("Get one at console.anthropic.com, API keys. It is saved only on this PC.")
            OutlinedTextField(
                apiKey, { apiKey = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("sk-ant-…") },
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { TextButton({ showKey = !showKey }) { Text(if (showKey) "Hide" else "Show") } },
            )
            TextButton({ GoogleApi.openInBrowser("https://console.anthropic.com/settings/keys") }) { Text("Open the API keys page") }

            Section("Answer quality")
            DesktopPrefs.QUALITIES.forEach { (id, label) -> Choice(label, quality == id) { quality = id } }

            Section("Model")
            DesktopPrefs.MODELS.forEach { (id, label) -> Choice(label, model == id) { model = id } }

            Section("Voice")
            Toggle("Speak replies out loud", speak) { speak = it }
            Toggle("Hands-free: listen again when Buddy asks a question", handsFree) { handsFree = it }
            Note("Speech language, like en-US or de-DE. Leave empty to use the Windows language.")
            OutlinedTextField(language, { language = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Windows default") })

            Section("Window")
            Toggle("Keep Buddy on top of other windows", onTop) { onTop = it }

            Section("Google (Calendar, to-do list, Gmail)")
            if (connected) {
                Note("Connected as ${prefs.googleAccount ?: "your Google account"}.")
                OutlinedButton({
                    google.disconnect(); connected = false; googleStatus = "Disconnected."
                }) { Text("Disconnect Google") }
            } else {
                Note(
                    "Optional. Uses the same Desktop OAuth client as the phone and watch setup (see the README). " +
                        "Choose its client_secret.json, or paste the ID and secret.",
                )
                OutlinedButton({
                    val file = chooseFile()
                    if (file != null) {
                        try {
                            val (id, secret) = GoogleApi.readClientFile(file)
                            clientId = id; clientSecret = secret; googleStatus = "Loaded ${file.name}."
                        } catch (e: Exception) {
                            googleStatus = e.message ?: "Couldn't read that file."
                        }
                    }
                }) { Text("Choose client_secret.json…") }
                OutlinedTextField(clientId, { clientId = it }, singleLine = true, label = { Text("Client ID") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    clientSecret, { clientSecret = it }, singleLine = true, label = { Text("Client secret") },
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    account, { account = it }, singleLine = true, label = { Text("Google account (optional)") },
                    placeholder = { Text("name@gmail.com") }, modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = !busy && clientId.isNotBlank() && clientSecret.isNotBlank(),
                    onClick = {
                        busy = true
                        googleStatus = "Finish signing in in your browser…"
                        scope.launch {
                            googleStatus = try {
                                val email = google.signIn(clientId.trim(), clientSecret.trim(), account)
                                connected = true
                                "Connected as $email."
                            } catch (e: Exception) {
                                "Google sign-in didn't finish: ${e.message ?: "timed out"}"
                            }
                            busy = false
                        }
                    },
                ) { Text("Connect Google") }
            }
            if (googleStatus.isNotBlank()) Note(googleStatus)

            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Color.White.copy(alpha = 0.1f))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button({ saveAndClose() }) { Text("Save") }
                OutlinedButton(onClose) { Text("Cancel") }
            }
            Note("Settings file: ${DesktopPrefs.defaultFile().absolutePath}")
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun Note(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp)
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick)
        Text(label, color = Color.White.copy(alpha = 0.9f))
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White.copy(alpha = 0.9f), modifier = Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

private fun chooseFile(): File? {
    val dialog = FileDialog(null as Frame?, "Choose client_secret.json", FileDialog.LOAD)
    dialog.setFilenameFilter { _, name -> name.endsWith(".json", ignoreCase = true) }
    dialog.isVisible = true
    val name = dialog.file ?: return null
    return File(dialog.directory, name)
}
