package com.aibuddy.assistant.wear

import android.Manifest
import android.app.Activity.RESULT_OK
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aibuddy.assistant.BuddySession
import com.aibuddy.assistant.brain.Mood
import com.aibuddy.assistant.settings.Prefs
import com.aibuddy.assistant.ui.Activity
import com.aibuddy.assistant.ui.BuddyCharacter

/** Watch screen: Buddy fills the round display. Tap to talk, long-press for settings. */
class WearMainActivity : ComponentActivity() {

    private lateinit var session: BuddySession

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                session.mood = Mood.SAD
                session.said = "I need that permission."
            }
        }

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) session.startListening() else {
                session.mood = Mood.SAD
                session.said = "I need the microphone."
            }
        }

    /** System voice-input screen, used when the watch has no background recognizer. */
    private val voiceInput =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (result.resultCode == RESULT_OK && !text.isNullOrBlank()) session.onHeard(text)
            else session.onVoiceInputCancelled()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        session = BuddySession(
            this,
            Prefs(this),
            requestPermission = { permissionLauncher.launch(it) },
            requestMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            openVoiceInputScreen = ::openVoiceInput,
        )
        session.said = if (session.prefs.apiKey.isNullOrBlank()) "Add your API key: long-press me." else "Tap me and talk."
        setContent { WatchScreen() }
        if (intent?.action == Intent.ACTION_ASSIST) session.startListening()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_ASSIST) session.startListening()
    }

    override fun onResume() {
        super.onResume()
        if (!session.prefs.apiKey.isNullOrBlank() && session.said.startsWith("Add your API key")) {
            session.said = "Tap me and talk."
        }
    }

    override fun onPause() {
        super.onPause()
        session.onPause()
    }

    override fun onDestroy() {
        session.onDestroy()
        super.onDestroy()
    }

    private fun openVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Talk to Buddy")
            if (session.prefs.language.isNotBlank()) putExtra(RecognizerIntent.EXTRA_LANGUAGE, session.prefs.language)
        }
        try {
            voiceInput.launch(intent)
        } catch (e: Exception) {
            session.onVoiceInputCancelled()
            session.mood = Mood.SAD
            session.said = "No voice input on this watch."
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun WatchScreen() {
        // Keep the screen awake while Buddy is busy, so listening and talking aren't cut off.
        LaunchedEffect(session.state) {
            if (session.state == Activity.IDLE) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { session.tap() },
                    onLongClick = { startActivity(Intent(this@WearMainActivity, WearSettingsActivity::class.java)) },
                ),
        ) {
            BuddyCharacter(
                activity = session.state,
                mood = session.mood,
                micLevel = session.micLevel,
                modifier = Modifier.fillMaxSize().offset(y = (-14).dp),
            )
            val text = when (session.state) {
                Activity.THINKING -> "…"
                Activity.LISTENING -> session.heard.ifEmpty { "Listening…" }
                else -> session.said
            }
            BasicText(
                text = text,
                style = TextStyle(color = Color(0xFFEDEFF5), fontSize = 13.sp, textAlign = TextAlign.Center),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 40.dp, end = 40.dp, bottom = 26.dp),
            )
        }
    }
}
