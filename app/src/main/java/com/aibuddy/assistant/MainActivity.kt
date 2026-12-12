package com.aibuddy.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.aibuddy.assistant.brain.AssistantBrain
import com.aibuddy.assistant.brain.Mood
import com.aibuddy.assistant.settings.Prefs
import com.aibuddy.assistant.settings.SettingsActivity
import com.aibuddy.assistant.tools.PhoneTools
import com.aibuddy.assistant.ui.Activity
import com.aibuddy.assistant.ui.BuddyCharacter
import com.aibuddy.assistant.voice.Speaker
import com.aibuddy.assistant.voice.SpeechInput
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var prefs: Prefs
    private lateinit var brain: AssistantBrain
    private lateinit var speech: SpeechInput
    private lateinit var speaker: Speaker

    private var activityState by mutableStateOf(Activity.IDLE)
    private var mood by mutableStateOf(Mood.HAPPY)
    private var micLevel by mutableFloatStateOf(0f)
    private var heard by mutableStateOf("")
    private var said by mutableStateOf("Hi! Tap me and talk.")

    private var thinkingJob: Job? = null
    private var moodResetJob: Job? = null
    private var relistenAfterSpeaking = false

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                mood = Mood.SAD
                said = "Without that permission I can't do it. You can allow it in the phone's app settings."
            }
        }

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startListening() else {
                mood = Mood.SAD
                said = "I need the microphone to hear you."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        prefs = Prefs(this)
        val tools = PhoneTools(this) { permission -> permissionLauncher.launch(permission) }
        brain = AssistantBrain({ prefs.apiKey }, { prefs.model }, tools)
        speech = SpeechInput(
            this,
            onLevel = { micLevel = it },
            onPartial = { heard = it },
            onResult = { text -> onHeard(text) },
            onError = { message ->
                activityState = Activity.IDLE
                if (message != null) {
                    mood = Mood.CONFUSED
                    said = message
                }
                settleMoodLater()
            },
        )
        speaker = Speaker(this) { speaking ->
            runOnUiThread {
                if (speaking) {
                    activityState = Activity.SPEAKING
                } else if (activityState == Activity.SPEAKING) {
                    activityState = Activity.IDLE
                    if (relistenAfterSpeaking) startListening() else settleMoodLater()
                }
            }
        }

        setContent { Screen() }

        if (prefs.apiKey.isNullOrBlank()) {
            mood = Mood.EXCITED
            said = "Hi, I'm Buddy! First tap the gear in the corner and add your Claude API key."
        }
        handleAssistIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAssistIntent(intent)
    }

    /** Started from the phone's assistant gesture: start listening right away. */
    private fun handleAssistIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_ASSIST) startListening()
    }

    override fun onPause() {
        super.onPause()
        speech.stop()
        if (activityState == Activity.LISTENING) activityState = Activity.IDLE
    }

    override fun onDestroy() {
        speech.stop()
        speaker.shutdown()
        super.onDestroy()
    }

    private fun onTapBuddy() {
        when (activityState) {
            Activity.SPEAKING -> {
                relistenAfterSpeaking = false
                speaker.stop()
                activityState = Activity.IDLE
                startListening() // interrupting usually means the user wants to say something
            }
            Activity.LISTENING -> {
                speech.stop()
                activityState = Activity.IDLE
                micLevel = 0f
            }
            Activity.THINKING -> {
                thinkingJob?.cancel()
                activityState = Activity.IDLE
                mood = Mood.NEUTRAL
                said = "Okay, never mind."
            }
            Activity.IDLE -> startListening()
        }
    }

    private fun startListening() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (!speech.isAvailable) {
            mood = Mood.SAD
            said = "This phone has no speech recognition. Install the Google app and try again."
            return
        }
        moodResetJob?.cancel()
        relistenAfterSpeaking = false
        heard = ""
        mood = Mood.NEUTRAL
        activityState = Activity.LISTENING
        speech.start(prefs.language)
    }

    private fun onHeard(text: String) {
        heard = text
        micLevel = 0f
        activityState = Activity.THINKING
        thinkingJob = lifecycleScope.launch {
            val reply = brain.ask(text) { /* a phone action is running */ }
            mood = reply.mood
            said = reply.text
            relistenAfterSpeaking = prefs.handsFree && looksLikeConversation(reply.text)
            activityState = Activity.SPEAKING
            speaker.speak(reply.text, prefs.language)
        }
    }

    /** In hands-free mode, keep listening when Buddy asked something back. */
    private fun looksLikeConversation(reply: String) = reply.trim().endsWith("?")

    private fun settleMoodLater() {
        moodResetJob?.cancel()
        moodResetJob = lifecycleScope.launch {
            delay(9000)
            if (activityState == Activity.IDLE) mood = Mood.NEUTRAL
        }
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
                    activity = activityState,
                    mood = mood,
                    micLevel = micLevel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onTapBuddy() },
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = heard,
                    color = Color(0xFF8A93A6),
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
                Spacer(Modifier.height(10.dp))
                AnimatedContent(
                    targetState = if (activityState == Activity.THINKING) "…" else said,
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
