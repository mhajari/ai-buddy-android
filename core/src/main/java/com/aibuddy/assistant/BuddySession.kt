package com.aibuddy.assistant

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.aibuddy.assistant.brain.AssistantBrain
import com.aibuddy.assistant.brain.Mood
import com.aibuddy.assistant.settings.Prefs
import com.aibuddy.assistant.tools.PhoneTools
import com.aibuddy.assistant.ui.Activity
import com.aibuddy.assistant.voice.Speaker
import com.aibuddy.assistant.voice.SpeechInput
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Everything Buddy does in one place: listen, think with Claude, speak, and keep the
 * character's state. Shared by the phone and the watch screens, which only draw it.
 */
class BuddySession(
    private val activity: ComponentActivity,
    val prefs: Prefs,
    /** Shows the system dialog for a runtime permission. */
    requestPermission: (String) -> Unit,
    /** Asks for the microphone; the screen calls [startListening] again once granted. */
    private val requestMicPermission: () -> Unit,
    /**
     * Called when there is no background speech recognizer (common on watches).
     * The screen should open the system voice-input screen and pass the text to [onHeard].
     */
    private val openVoiceInputScreen: (() -> Unit)? = null,
) {
    var state by mutableStateOf(Activity.IDLE)
        private set
    var mood by mutableStateOf(Mood.HAPPY)
    var micLevel by mutableFloatStateOf(0f)
        private set
    var heard by mutableStateOf("")
        private set
    var said by mutableStateOf("Hi! Tap me and talk.")

    private val brain = AssistantBrain(
        { prefs.apiKey }, { prefs.model }, PhoneTools(activity, requestPermission), { prefs.quality },
    )
    private var thinkingJob: Job? = null
    private var moodResetJob: Job? = null
    private var relistenAfterSpeaking = false

    private val speech = SpeechInput(
        activity,
        onLevel = { micLevel = it },
        onPartial = { heard = it },
        onResult = { text -> onHeard(text) },
        onError = { message ->
            state = Activity.IDLE
            if (message != null) {
                mood = Mood.CONFUSED
                said = message
            }
            settleMoodLater()
        },
    )

    private val speaker = Speaker(activity) { speaking ->
        activity.runOnUiThread {
            if (speaking) {
                state = Activity.SPEAKING
            } else if (state == Activity.SPEAKING) {
                state = Activity.IDLE
                if (relistenAfterSpeaking) startListening() else settleMoodLater()
            }
        }
    }

    fun tap() {
        when (state) {
            Activity.SPEAKING -> {
                relistenAfterSpeaking = false
                speaker.stop()
                state = Activity.IDLE
                startListening() // interrupting usually means the user wants to say something
            }
            Activity.LISTENING -> {
                speech.stop()
                state = Activity.IDLE
                micLevel = 0f
            }
            Activity.THINKING -> {
                thinkingJob?.cancel()
                state = Activity.IDLE
                mood = Mood.NEUTRAL
                said = "Okay, never mind."
            }
            Activity.IDLE -> startListening()
        }
    }

    fun startListening() {
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestMicPermission()
            return
        }
        moodResetJob?.cancel()
        relistenAfterSpeaking = false
        heard = ""
        if (!speech.isAvailable) {
            val fallback = openVoiceInputScreen
            if (fallback != null) {
                state = Activity.LISTENING
                fallback()
            } else {
                mood = Mood.SAD
                said = "This device has no speech recognition. Install the Google app and try again."
            }
            return
        }
        mood = Mood.NEUTRAL
        state = Activity.LISTENING
        speech.start(prefs.language)
    }

    /** The voice-input screen was closed without any words. */
    fun onVoiceInputCancelled() {
        if (state == Activity.LISTENING) state = Activity.IDLE
    }

    fun onHeard(text: String) {
        heard = text
        micLevel = 0f
        state = Activity.THINKING
        thinkingJob = activity.lifecycleScope.launch {
            val reply = brain.ask(text)
            mood = reply.mood
            said = reply.text
            relistenAfterSpeaking = prefs.handsFree && reply.text.trim().endsWith("?")
            state = Activity.SPEAKING
            speaker.speak(reply.text, prefs.language)
        }
    }

    fun onPause() {
        speech.stop()
        if (state == Activity.LISTENING && openVoiceInputScreen == null) state = Activity.IDLE
    }

    fun onDestroy() {
        speech.stop()
        speaker.shutdown()
    }

    private fun settleMoodLater() {
        moodResetJob?.cancel()
        moodResetJob = activity.lifecycleScope.launch {
            delay(9000)
            if (state == Activity.IDLE) mood = Mood.NEUTRAL
        }
    }
}
