package com.aibuddy.assistant.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aibuddy.assistant.settings.Prefs

/** Small scrolling settings list sized for a round watch screen. */
class WearSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color.Black)) { Settings(prefs) }
        }
    }

    @Composable
    private fun Settings(prefs: Prefs) {
        var key by remember { mutableStateOf(prefs.apiKey.orEmpty()) }
        var model by remember { mutableStateOf(prefs.model) }
        var quality by remember { mutableStateOf(prefs.quality) }
        var handsFree by remember { mutableStateOf(prefs.handsFree) }
        val accent = Color(0xFF6FD3FF)

        Column(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Settings", color = Color.White, fontSize = 16.sp)
            Text(
                if (key.isBlank()) "No API key yet" else "API key saved ✓",
                color = if (key.isBlank()) Color(0xFFFFB0A0) else accent, fontSize = 12.sp,
            )
            Text(
                "Easiest: set it from a computer (see the README). Or type it here:",
                color = Color(0xFF8A93A6), fontSize = 11.sp, textAlign = TextAlign.Center,
            )
            OutlinedTextField(
                value = key,
                onValueChange = { key = it; prefs.apiKey = it },
                label = { Text("API key", fontSize = 11.sp) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Answer quality", color = accent, fontSize = 13.sp)
            Prefs.QUALITIES.forEach { (id, label) ->
                Button(
                    onClick = { quality = id; prefs.quality = id },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (quality == id) accent else Color(0xFF222838),
                        contentColor = if (quality == id) Color.Black else Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(label.substringBefore(":"), fontSize = 12.sp) }
            }
            Text("Brain", color = accent, fontSize = 13.sp)
            Prefs.MODELS.forEach { (id, label) ->
                Button(
                    onClick = { model = id; prefs.model = id },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (model == id) accent else Color(0xFF222838),
                        contentColor = if (model == id) Color.Black else Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(label.substringBefore(" ("), fontSize = 12.sp) }
            }
            Text("Keep listening after a question", color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center)
            Switch(checked = handsFree, onCheckedChange = { handsFree = it; prefs.handsFree = it })
            Button(onClick = { finish() }, modifier = Modifier.fillMaxWidth()) { Text("Done") }
        }
    }
}
