package com.aibuddy.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Windows speech, through the System.Speech engine that ships with every Windows 10/11.
 * Each listen or speak runs a small PowerShell script (bundled in the app), so no extra
 * downloads are needed. On other systems voice is off and the type box still works.
 */
object Voice {
    val isWindows = System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)

    private val scriptDir: File by lazy {
        File(DesktopPrefs.appDir(), "scripts").apply { mkdirs() }
    }

    private fun script(name: String): File {
        val target = File(scriptDir, name)
        val bytes = Voice::class.java.getResourceAsStream("/$name")!!.use { it.readBytes() }
        if (!target.exists() || !target.readBytes().contentEquals(bytes)) target.writeBytes(bytes)
        return target
    }

    private fun powershell(script: File, env: Map<String, String>): Process =
        ProcessBuilder(
            "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
            "-File", script.absolutePath,
        ).apply {
            environment().putAll(env)
            redirectErrorStream(false)
        }.start()

    // --- Listening ---

    @Volatile private var listenProcess: Process? = null

    sealed interface Heard {
        data class Text(val text: String) : Heard
        data object Nothing : Heard
        data class Problem(val message: String) : Heard
    }

    /** Listens once. Blocks (on an IO thread) until the user stops talking. */
    suspend fun listen(language: String, onLevel: (Float) -> Unit, onPartial: (String) -> Unit): Heard =
        withContext(Dispatchers.IO) {
            if (!isWindows) return@withContext Heard.Problem("Voice works on Windows. Type to me below instead.")
            val process = try {
                powershell(script("listen.ps1"), mapOf("BUDDY_LANG" to language))
            } catch (e: Exception) {
                return@withContext Heard.Problem("I couldn't start Windows speech recognition. Type to me below instead.")
            }
            listenProcess = process
            var result: Heard = Heard.Nothing
            try {
                process.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    for (line in lines) {
                        val (kind, rest) = line.trim().let { it.substringBefore(' ') to it.substringAfter(' ', "") }
                        when (kind) {
                            "LEVEL" -> onLevel((rest.toFloatOrNull() ?: 0f) / 100f)
                            "PARTIAL" -> onPartial(rest)
                            "FINAL" -> result = Heard.Text(rest)
                            "NONE" -> result = Heard.Nothing
                            "ERROR" -> result = Heard.Problem(friendly(rest))
                        }
                    }
                }
            } finally {
                process.destroy()
                listenProcess = null
                onLevel(0f)
            }
            result
        }

    fun stopListening() {
        listenProcess?.destroyForcibly()
    }

    private fun friendly(error: String): String = when {
        error.contains("audio", ignoreCase = true) || error.contains("device", ignoreCase = true) ->
            "I can't hear you: no microphone found. Check your mic, or type to me below."
        error.isBlank() -> "Speech recognition had a problem. Type to me below instead."
        else -> error.take(200)
    }

    // --- Speaking ---

    @Volatile private var speakProcess: Process? = null

    /** Speaks [text] and returns when done (or when [stopSpeaking] is called). */
    suspend fun speak(text: String, language: String) = withContext(Dispatchers.IO) {
        if (!isWindows || text.isBlank()) return@withContext
        val process = try {
            powershell(script("speak.ps1"), mapOf("BUDDY_TEXT" to text, "BUDDY_LANG" to language))
        } catch (e: Exception) {
            return@withContext
        }
        speakProcess = process
        try {
            process.waitFor()
        } finally {
            speakProcess = null
        }
    }

    fun stopSpeaking() {
        speakProcess?.destroyForcibly()
    }

}
