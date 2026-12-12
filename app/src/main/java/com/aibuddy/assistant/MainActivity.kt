package com.aibuddy.assistant

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.aibuddy.assistant.brain.Mood
import com.aibuddy.assistant.settings.Prefs
import com.aibuddy.assistant.settings.SettingsActivity
import com.aibuddy.assistant.ui.Activity
import com.aibuddy.assistant.ui.BuddyCharacter

class MainActivity : ComponentActivity() {

    private lateinit var session: BuddySession

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                session.mood = Mood.SAD
                session.said = "Without that permission I can't do it. You can allow it in the phone's app settings."
            }
        }

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) session.startListening() else {
                session.mood = Mood.SAD
                session.said = "I need the microphone to hear you."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        session = BuddySession(
            this,
            Prefs(this),
            requestPermission = { permission -> permissionLauncher.launch(permission) },
            requestMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
        )

        setContent { Screen() }

        if (session.prefs.apiKey.isNullOrBlank()) {
            session.mood = Mood.EXCITED
            session.said = "Hi, I'm Buddy! First tap the gear in the corner and add your Claude API key."
        }
        handleAssistIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAssistIntent(intent)
    }

    /** Started from the phone's assistant gesture: start listening right away. */
    private fun handleAssistIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_ASSIST) session.startListening()
    }

    override fun onPause() {
        super.onPause()
        session.onPause()
    }

    override fun onDestroy() {
        session.onDestroy()
        super.onDestroy()
    }

    @androidx.compose.runtime.Composable
    private fun Screen() {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(1f))
                BuddyCharacter(
                    activity = session.state,
                    mood = session.mood,
                    micLevel = session.micLevel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { session.tap() },
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = session.heard,
                    color = Color(0xFF8A93A6),
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
                Spacer(Modifier.height(10.dp))
                AnimatedContent(
                    targetState = if (session.state == Activity.THINKING) "…" else session.said,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "said",
                ) { text ->
                    Text(
                        text = text,
                        color = Color(0xFFEDEFF5),
                        fontSize = 19.sp,
                        lineHeight = 26.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 6,
                    )
                }
                Spacer(Modifier.weight(1f))
            }
            IconButton(
                onClick = { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 28.dp, end = 12.dp),
            ) {
                Icon(
                    Icons.Filled.Settings, contentDescription = "Settings",
                    tint = Color(0xFF2E3442), modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
