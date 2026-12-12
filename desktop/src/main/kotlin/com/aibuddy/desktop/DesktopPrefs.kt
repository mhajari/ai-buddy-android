package com.aibuddy.desktop

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.Properties

/**
 * Settings saved in the user's own profile folder:
 * Windows: %APPDATA%\AI Buddy\settings.properties. Nothing is ever sent anywhere else.
 */
class DesktopPrefs(private val file: File = defaultFile()) {
    private val props = Properties()

    init {
        if (file.exists()) file.inputStream().use { props.load(it) }
    }

    private fun get(key: String): String? = props.getProperty(key)?.takeIf { it.isNotBlank() }

    private fun put(key: String, value: String?) {
        if (value.isNullOrBlank()) props.remove(key) else props.setProperty(key, value.trim())
        save()
    }

    @Synchronized
    private fun save() {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.outputStream().use { props.store(it, "AI Buddy settings (keep private: contains your API key)") }
        try {
            Files.setPosixFilePermissions(tmp.toPath(), PosixFilePermissions.fromString("rw-------"))
        } catch (_: Exception) {
            // Windows: the file is already private to the user's profile.
        }
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    var apiKey: String?
        get() = get("api_key")
        set(v) = put("api_key", v)

    var model: String
        get() = get("model") ?: DEFAULT_MODEL
        set(v) = put("model", v)

    var quality: String
        get() = get("quality") ?: "best"
        set(v) = put("quality", v)

    /** Listen again automatically when Buddy asks a question. */
    var handsFree: Boolean
        get() = get("hands_free")?.toBoolean() ?: true
        set(v) = put("hands_free", v.toString())

    /** Speak replies out loud. */
    var speakReplies: Boolean
        get() = get("speak_replies")?.toBoolean() ?: true
        set(v) = put("speak_replies", v.toString())

    var alwaysOnTop: Boolean
        get() = get("always_on_top")?.toBoolean() ?: false
        set(v) = put("always_on_top", v.toString())

    /** Language tag for speech, e.g. "en-US". Empty means the Windows default. */
    var language: String
        get() = get("language") ?: ""
        set(v) = put("language", v)

    var googleClientId: String?
        get() = get("google_client_id")
        set(v) = put("google_client_id", v)

    var googleClientSecret: String?
        get() = get("google_client_secret")
        set(v) = put("google_client_secret", v)

    var googleRefreshToken: String?
        get() = get("google_refresh_token")
        set(v) = put("google_refresh_token", v)

    /** The Google account that was signed in (shown in settings). */
    var googleAccount: String?
        get() = get("google_account")
        set(v) = put("google_account", v)

    companion object {
        const val DEFAULT_MODEL = "claude-opus-5-5"
        val QUALITIES = listOf(
            "best" to "Best: thinks hard, checks the web (slower)",
            "balanced" to "Balanced",
            "quick" to "Quick: fastest, for simple things",
        )
        val MODELS = listOf(
            "claude-opus-5-5" to "Claude Opus 5.5 (smartest)",
            "claude-sonnet-5-5" to "Claude Sonnet 5.5 (faster, cheaper)",
            "claude-haiku-5-5" to "Claude Haiku 5.5 (fastest, cheapest)",
        )

        fun appDir(): File {
            val appData = System.getenv("APPDATA")
            return if (!appData.isNullOrBlank()) File(appData, "AI Buddy")
            else File(System.getProperty("user.home"), ".aibuddy")
        }

        /** AIBUDDY_SETTINGS can point to another settings file (used by the CI screenshots). */
        fun defaultFile() = System.getenv("AIBUDDY_SETTINGS")?.takeIf { it.isNotBlank() }?.let(::File)
            ?: File(appDir(), "settings.properties")
    }
}
