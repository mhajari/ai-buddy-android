package com.aibuddy.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aibuddy.assistant.brain.AssistantBrain
import com.aibuddy.assistant.brain.Mood
import com.aibuddy.assistant.ui.Activity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Listen, think with Claude, speak, and keep the character's state.
 * Desktop version of the Android BuddySession. All state changes happen on the UI thread.
 */
class DesktopSession(val prefs: DesktopPrefs, private val scope: CoroutineScope) {
    var state by mutableStateOf(Activity.IDLE)
        private set
    var mood by mutableStateOf(
        // AIBUDDY_DEMO_MOOD shows a mood at start (used by the CI screenshots).
        Mood.entries.firstOrNull { it.name == System.getenv("AIBUDDY_DEMO_MOOD") } ?: Mood.HAPPY
    )
    var micLevel by mutableFloatStateOf(0f)
        private set
    var heard by mutableStateOf("")
        private set
    var said by mutableStateOf(
        if (prefs.apiKey.isNullOrBlank()) "Hi! Click the gear in the corner and paste your Claude API key."
        else if (Voice.isWindows) "Hi! Click me or press Space, and talk. You can also type below."
        else "Hi! Type to me below."
    )

    val google = GoogleApi(prefs)
    private val tools = PcTools(google, scope) { label -> onTimerDone(label) }
    private val brain = AssistantBrain(
        { prefs.apiKey }, { prefs.model }, tools, { prefs.quality }, systemPrompt = DESKTOP_PROMPT,
    )

    private var job: Job? = null
    private var moodResetJob: Job? = null

    /** Click on Buddy or Space: talk, stop talking, or interrupt. */
    fun tap() {
        when (state) {
            Activity.SPEAKING -> {
                Voice.stopSpeaking()
                job?.cancel()
                state = Activity.IDLE
                startListening() // interrupting usually means the user wants to say something
            }
            Activity.LISTENING -> {
                Voice.stopListening()
                job?.cancel()
                state = Activity.IDLE
                micLevel = 0f
            }
            Activity.THINKING -> cancel()
            Activity.IDLE -> startListening()
        }
    }

    /** Esc: stop whatever Buddy is doing. */
    fun cancel() {
        Voice.stopListening()
        Voice.stopSpeaking()
        val wasThinking = state == Activity.THINKING
        job?.cancel()
        micLevel = 0f
        state = Activity.IDLE
        if (wasThinking) {
            mood = Mood.NEUTRAL
            said = "Okay, never mind."
        }
    }

    fun startListening() {
        if (!Voice.isWindows) {
            mood = Mood.CONFUSED
            said = "Voice works on Windows. Type to me below instead."
            return
        }
        moodResetJob?.cancel()
        heard = ""
        mood = Mood.NEUTRAL
        state = Activity.LISTENING
        job = scope.launch {
            val result = Voice.listen(prefs.language, onLevel = { micLevel = it }, onPartial = { heard = it })
            if (state != Activity.LISTENING) return@launch
            micLevel = 0f
            when (result) {
                is Voice.Heard.Text -> ask(result.text)
                Voice.Heard.Nothing -> {
                    state = Activity.IDLE
                    said = "I didn't hear anything. Click me and try again."
                    settleMoodLater()
                }
                is Voice.Heard.Problem -> {
                    state = Activity.IDLE
                    mood = Mood.CONFUSED
                    said = result.message
                    settleMoodLater()
                }
            }
        }
    }

    /** Typed or spoken text goes to Claude. */
    fun ask(text: String) {
        val question = text.trim()
        if (question.isEmpty()) return
        Voice.stopListening()
        Voice.stopSpeaking()
        if (job?.isActive == true && state != Activity.LISTENING) job?.cancel()
        moodResetJob?.cancel()
        heard = question
        micLevel = 0f
        state = Activity.THINKING
        job = scope.launch {
            val reply = brain.ask(question)
            mood = reply.mood
            say(reply.text)
            val listenAgain = prefs.handsFree && Voice.isWindows && reply.text.trim().endsWith("?")
            if (state == Activity.SPEAKING || state == Activity.THINKING) {
                state = Activity.IDLE
                if (listenAgain) startListening() else settleMoodLater()
            }
        }
    }

    private suspend fun say(text: String) {
        said = text
        if (!prefs.speakReplies || !Voice.isWindows) return
        state = Activity.SPEAKING
        Voice.speak(text, prefs.language)
    }

    private fun onTimerDone(label: String) {
        scope.launch {
            if (state == Activity.LISTENING) Voice.stopListening()
            if (state == Activity.SPEAKING) Voice.stopSpeaking()
            job?.cancel()
            java.awt.Toolkit.getDefaultToolkit().beep()
            mood = Mood.EXCITED
            heard = ""
            val text = if (label == "timer") "Your timer is done!" else "Your $label timer is done!"
            job = scope.launch {
                say(text)
                state = Activity.IDLE
                settleMoodLater()
            }
            timerAlerts.value++
        }
    }

    /** Bumped when a timer finishes, so the window can come to the front. */
    val timerAlerts = mutableStateOf(0)

    fun onClose() {
        Voice.stopListening()
        Voice.stopSpeaking()
    }

    private fun settleMoodLater() {
        moodResetJob?.cancel()
        moodResetJob = scope.launch {
            delay(9000)
            if (state == Activity.IDLE) mood = Mood.NEUTRAL
        }
    }

    companion object {
        val DESKTOP_PROMPT = """
            You are Buddy, a cute, warm little assistant character who lives on the user's Windows PC.
            The user talks to you by voice or types, and hears your answers through text-to-speech, so:
            - Keep answers short and natural to hear: usually one to three sentences.
            - Never use markdown, lists, emojis, URLs or symbols that sound odd when read aloud.
            - Start every reply with exactly one mood tag that matches how you feel about it:
              [neutral], [happy], [excited], [sad], [surprised], [love], [confused] or [sleepy].
              Example: "[happy] Your timer is set for 10 minutes."

            The user wants to spend less time on screens, so you do things for them. Use your tools to
            act on the PC (open programs and websites, timers, email drafts, maps, music) and web search
            for facts, news, weather and anything current.
            Calendar and to-do list: appointments and reminders at a time go in Google Calendar
            (add_event, with reminder_minutes when the user says "remind me"); things to do without a
            fixed time go on the to-do list (add_task). Before changing or deleting, look the item up
            with list_events or list_tasks, and ask before deleting anything. Do the action, then confirm it
            briefly. If a request is unclear or you misheard (speech recognition makes mistakes),
            ask one short question instead of guessing, especially before writing to someone.
            When reading emails, summarize them: who it is from and what it is about, not every word.
            Use get_current_time whenever the date or time matters.
        """.trimIndent()
    }
}
