package com.aibuddy.desktop

import com.aibuddy.assistant.brain.ToolExecutor
import com.aibuddy.assistant.brain.ToolOutcome
import com.aibuddy.assistant.brain.ToolSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What Buddy can do on the PC. Web search runs on Claude's side. */
class PcTools(
    private val google: GoogleApi,
    private val scope: CoroutineScope,
    /** Called when a timer finishes, with its label. */
    private val onTimerDone: (String) -> Unit,
) : ToolExecutor {

    private val str = mapOf("type" to "string")
    private val int = mapOf("type" to "integer")
    private val googleTools = GoogleTools(google)
    private val timers = mutableMapOf<String, Job>()

    override val tools = listOf(
        ToolSpec("get_current_time", "Get the current local date, time and weekday.", emptyMap()),
        ToolSpec(
            "open_app",
            "Open a program on this Windows PC by its name, e.g. Notepad, Calculator, Word, Excel, Outlook, " +
                "Spotify, WhatsApp, File Explorer, Settings, Chrome.",
            mapOf("app_name" to str), listOf("app_name"),
        ),
        ToolSpec("open_website", "Open a web page in the default browser.", mapOf("url" to str), listOf("url")),
        ToolSpec(
            "set_timer", "Start a countdown timer. Buddy says when it is done.",
            mapOf("seconds" to int, "label" to str), listOf("seconds"),
        ),
        ToolSpec("cancel_timer", "Cancel a running timer by its label (or all timers if no label).", mapOf("label" to str)),
        ToolSpec(
            "check_email",
            "Read recent Gmail emails. query uses Gmail search syntax; default 'in:inbox is:unread'. " +
                "Examples: 'in:inbox', 'from:amazon newer_than:7d', 'subject:invoice'.",
            mapOf("query" to str, "max_results" to int),
        ),
        ToolSpec(
            "write_email",
            "Open a new email draft in the user's email app with recipient, subject and text filled in. " +
                "The user reviews and sends it themselves.",
            mapOf("to" to str, "subject" to str, "body" to str),
        ),
        ToolSpec(
            "show_map", "Show a place or directions in Google Maps in the browser.",
            mapOf("destination" to str), listOf("destination"),
        ),
        ToolSpec(
            "play_music", "Play a song, artist, album or playlist (opens Spotify if installed, otherwise YouTube Music).",
            mapOf("query" to str), listOf("query"),
        ),
    ) + googleTools.tools

    override suspend fun execute(name: String, input: Map<String, Any?>): ToolOutcome = when (name) {
        "get_current_time" -> ToolOutcome(
            SimpleDateFormat("EEEE d MMMM yyyy, HH:mm (zzzz)", Locale.getDefault()).format(Date())
        )
        "open_app" -> openApp(input.s("app_name"))
        "open_website" -> {
            val url = input.s("url").let { if (it.startsWith("http")) it else "https://$it" }
            browse(url, "Opened the page.")
        }
        "set_timer" -> setTimer(input.i("seconds", 60), input.s("label"))
        "cancel_timer" -> cancelTimer(input.s("label"))
        "check_email" -> checkEmail(input.s("query").ifEmpty { "in:inbox is:unread" }, input.i("max_results", 5))
        "write_email" -> {
            val q = listOf("subject" to input.s("subject"), "body" to input.s("body"))
                .filter { it.second.isNotBlank() }
                .joinToString("&") { (k, v) -> "$k=" + enc(v) }
            browse("mailto:${input.s("to").replace(" ", "")}" + (if (q.isEmpty()) "" else "?$q"), "The email draft is open for the user to check and send.")
        }
        "show_map" -> browse("https://www.google.com/maps/search/?api=1&query=" + enc(input.s("destination")), "Opened the map.")
        "play_music" -> playMusic(input.s("query"))
        in googleTools.names -> try {
            googleTools.execute(name, input)
        } catch (e: Exception) {
            ToolOutcome("Google problem: ${e.message}", isError = true)
        }
        else -> ToolOutcome("Unknown action $name", isError = true)
    }

    // --- actions ---

    private suspend fun browse(url: String, ok: String): ToolOutcome = withContext(Dispatchers.IO) {
        try {
            GoogleApi.openInBrowser(url)
            ToolOutcome(ok)
        } catch (e: Exception) {
            ToolOutcome("Couldn't open it: ${e.message}", isError = true)
        }
    }

    private suspend fun openApp(name: String): ToolOutcome = withContext(Dispatchers.IO) {
        if (!Voice.isWindows) return@withContext ToolOutcome("Opening programs works on Windows only.", isError = true)
        val key = name.trim().lowercase()
        val target = KNOWN_APPS[key] ?: findStartMenuShortcut(key)?.absolutePath
            ?: return@withContext ToolOutcome("I couldn't find a program called $name on this PC.", isError = true)
        try {
            ProcessBuilder("cmd.exe", "/c", "start", "\"\"", target).start().waitFor()
            ToolOutcome("Opened $name.")
        } catch (e: Exception) {
            ToolOutcome("Couldn't open $name: ${e.message}", isError = true)
        }
    }

    private fun setTimer(seconds: Int, label: String): ToolOutcome {
        if (seconds <= 0) return ToolOutcome("The timer needs a positive number of seconds.", isError = true)
        val name = label.ifBlank { "timer" }
        timers.remove(name)?.cancel()
        timers[name] = scope.launch {
            delay(seconds * 1000L)
            timers.remove(name)
            onTimerDone(name)
        }
        return ToolOutcome("Timer \"$name\" started for ${describe(seconds)}. Buddy will say when it's done (keep the app open).")
    }

    private fun cancelTimer(label: String): ToolOutcome {
        if (label.isBlank()) {
            val n = timers.size
            timers.values.forEach { it.cancel() }
            timers.clear()
            return ToolOutcome(if (n == 0) "No timers were running." else "Cancelled $n timer(s).")
        }
        val job = timers.remove(label) ?: return ToolOutcome("No timer called $label is running. Running: ${timers.keys.ifEmpty { setOf("none") }}")
        job.cancel()
        return ToolOutcome("Cancelled the $label timer.")
    }

    private suspend fun checkEmail(query: String, max: Int): ToolOutcome {
        val emails = try {
            google.searchGmail(query, max.coerceIn(1, 15))
        } catch (e: Exception) {
            return ToolOutcome("Couldn't read Gmail: ${e.message}", isError = true)
        } ?: return ToolOutcome(
            "Gmail isn't connected yet. Tell the user to open settings (the gear) and click Connect Google.",
            isError = true,
        )
        if (emails.isEmpty()) return ToolOutcome("No emails match \"$query\".")
        return ToolOutcome(emails.joinToString("\n"))
    }

    private suspend fun playMusic(query: String): ToolOutcome {
        val spotify = Voice.isWindows && findStartMenuShortcut("spotify") != null
        return if (spotify) browse("spotify:search:" + enc(query).replace("+", "%20"), "Opened Spotify search for it. Tell the user to press play if it doesn't start.")
        else browse("https://music.youtube.com/search?q=" + enc(query), "Opened YouTube Music search for it.")
    }

    private fun Map<String, Any?>.s(key: String): String = this[key]?.toString().orEmpty()
    private fun Map<String, Any?>.i(key: String, default: Int = 0): Int = when (val v = this[key]) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull() ?: default
        else -> default
    }

    companion object {
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        fun describe(seconds: Int): String {
            val h = seconds / 3600
            val m = (seconds % 3600) / 60
            val s = seconds % 60
            return listOfNotNull(
                h.takeIf { it > 0 }?.let { "$it hour" + if (it > 1) "s" else "" },
                m.takeIf { it > 0 }?.let { "$it minute" + if (it > 1) "s" else "" },
                s.takeIf { it > 0 }?.let { "$it second" + if (it > 1) "s" else "" },
            ).joinToString(" ").ifEmpty { "0 seconds" }
        }

        /** Common names that don't match a Start menu shortcut, mapped to what Windows can start. */
        val KNOWN_APPS = mapOf(
            "notepad" to "notepad.exe",
            "calculator" to "calc.exe",
            "calc" to "calc.exe",
            "paint" to "mspaint.exe",
            "file explorer" to "explorer.exe",
            "explorer" to "explorer.exe",
            "files" to "explorer.exe",
            "settings" to "ms-settings:",
            "windows settings" to "ms-settings:",
            "camera" to "microsoft.windows.camera:",
            "task manager" to "taskmgr.exe",
            "command prompt" to "cmd.exe",
            "terminal" to "wt.exe",
            "edge" to "msedge",
            "microsoft edge" to "msedge",
            "chrome" to "chrome",
            "google chrome" to "chrome",
            "word" to "winword",
            "excel" to "excel",
            "powerpoint" to "powerpnt",
            "outlook" to "outlook",
            "store" to "ms-windows-store:",
            "microsoft store" to "ms-windows-store:",
            "clock" to "ms-clock:",
            "alarms" to "ms-clock:",
            "snipping tool" to "ms-screenclip:",
        )

        private fun startMenuDirs(): List<File> = listOfNotNull(
            System.getenv("APPDATA")?.let { File(it, "Microsoft\\Windows\\Start Menu\\Programs") },
            System.getenv("ProgramData")?.let { File(it, "Microsoft\\Windows\\Start Menu\\Programs") },
        )

        /** Finds the Start menu shortcut whose name best matches [name]. */
        fun findStartMenuShortcut(name: String, dirs: List<File> = startMenuDirs()): File? {
            val shortcuts = dirs.flatMap { dir ->
                dir.walkTopDown().maxDepth(4).filter { it.isFile && it.extension.equals("lnk", true) }.toList()
            }
            return bestMatch(name, shortcuts) { it.nameWithoutExtension }
        }

        /** Exact name first, then starts-with, then contains; skips uninstallers and help files. */
        fun <T> bestMatch(name: String, items: List<T>, label: (T) -> String): T? {
            val want = name.trim().lowercase()
            if (want.isEmpty()) return null
            val usable = items.filter {
                val l = label(it).lowercase()
                !l.contains("uninstall") && !l.contains("readme") && !l.contains("help")
            }
            return usable.firstOrNull { label(it).lowercase() == want }
                ?: usable.filter { label(it).lowercase().startsWith(want) }.minByOrNull { label(it).length }
                ?: usable.filter { label(it).lowercase().contains(want) }.minByOrNull { label(it).length }
        }
    }
}
