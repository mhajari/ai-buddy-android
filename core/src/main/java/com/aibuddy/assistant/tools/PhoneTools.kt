package com.aibuddy.assistant.tools

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.aibuddy.assistant.brain.ToolExecutor
import com.aibuddy.assistant.brain.ToolOutcome
import com.aibuddy.assistant.brain.ToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Phone actions Claude can use. Each returns a short text result that Claude
 * turns into a spoken answer.
 */
class PhoneTools(
    private val activity: Activity,
    /** Asks Android for a permission (shows the system dialog). */
    private val requestPermission: (String) -> Unit,
) : ToolExecutor {

    private val str = mapOf("type" to "string")
    private val int = mapOf("type" to "integer")

    private val google = GoogleTools(activity)

    override val tools = listOf(
        ToolSpec("get_current_time", "Get the current local date, time and weekday.", emptyMap()),
        ToolSpec(
            "open_app", "Open an installed app by its name, e.g. WhatsApp, Camera, Spotify, Settings.",
            mapOf("app_name" to str), listOf("app_name"),
        ),
        ToolSpec(
            "set_alarm", "Set an alarm in the phone's clock app (24-hour time).",
            mapOf("hour" to int, "minute" to int, "label" to str), listOf("hour", "minute"),
        ),
        ToolSpec(
            "set_timer", "Start a countdown timer.",
            mapOf("seconds" to int, "label" to str), listOf("seconds"),
        ),
        ToolSpec(
            "call", "Phone call a contact by name or a phone number. Confirm with the user first if the name is ambiguous.",
            mapOf("contact_or_number" to str), listOf("contact_or_number"),
        ),
        ToolSpec(
            "send_text",
            "Prepare an SMS to a contact or number with the message filled in. The user taps send themselves.",
            mapOf("contact_or_number" to str, "message" to str), listOf("contact_or_number", "message"),
        ),
        ToolSpec(
            "check_email",
            "Read recent Gmail emails. query uses Gmail search syntax; default 'in:inbox is:unread'. " +
                "Examples: 'in:inbox', 'from:amazon newer_than:7d', 'subject:invoice'.",
            mapOf("query" to str, "max_results" to int),
        ),
        ToolSpec(
            "navigate", "Start Google Maps navigation or show a place on the map.",
            mapOf("destination" to str), listOf("destination"),
        ),
        ToolSpec(
            "play_music", "Play a song, artist, album or playlist in the user's music app.",
            mapOf("query" to str), listOf("query"),
        ),
        ToolSpec(
            "flashlight", "Turn the flashlight on or off.",
            mapOf("on" to mapOf("type" to "boolean")), listOf("on"),
        ),
        ToolSpec("open_website", "Open a web page in the browser.", mapOf("url" to str), listOf("url")),
    ) + google.tools

    override suspend fun execute(name: String, input: Map<String, Any?>): ToolOutcome = when (name) {
        "get_current_time" -> ToolOutcome(
            SimpleDateFormat("EEEE d MMMM yyyy, HH:mm (zzzz)", Locale.getDefault()).format(Date())
        )
        "open_app" -> openApp(input.s("app_name"))
        "set_alarm" -> start(
            Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, input.i("hour"))
                .putExtra(AlarmClock.EXTRA_MINUTES, input.i("minute"))
                .putExtra(AlarmClock.EXTRA_MESSAGE, input.s("label").ifEmpty { "Buddy alarm" })
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true),
            "Alarm set for %02d:%02d.".format(input.i("hour"), input.i("minute")),
        )
        "set_timer" -> start(
            Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, input.i("seconds"))
                .putExtra(AlarmClock.EXTRA_MESSAGE, input.s("label").ifEmpty { "Buddy timer" })
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true),
            "Timer started for ${input.i("seconds")} seconds.",
        )
        "call" -> call(input.s("contact_or_number"))
        "send_text" -> sendText(input.s("contact_or_number"), input.s("message"))
        "check_email" -> checkEmail(input.s("query").ifEmpty { "in:inbox is:unread" }, input.i("max_results", 5))
        "list_events" -> google.listEvents(input.i("days_ahead", 1), input.s("query"))?.let { ToolOutcome(it) }
            ?: calendar(input.i("days_ahead", 1))
        in google.names -> google.execute(name, input)
        "navigate" -> start(
            Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(input.s("destination")))),
            "Navigation started.",
            fallback = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(input.s("destination")))),
        )
        "play_music" -> start(
            Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                .putExtra(android.app.SearchManager.QUERY, input.s("query")),
            "Asked the music app to play it.",
        )
        "flashlight" -> flashlight(input["on"] == true)
        "open_website" -> {
            val url = input.s("url").let { if (it.startsWith("http")) it else "https://$it" }
            start(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Opened the page.")
        }
        else -> ToolOutcome("Unknown action $name", isError = true)
    }

    // --- actions ---

    private suspend fun start(intent: Intent, ok: String, fallback: Intent? = null): ToolOutcome =
        withContext(Dispatchers.Main) {
            try {
                activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                ToolOutcome(ok)
            } catch (e: ActivityNotFoundException) {
                if (fallback != null) start(fallback, ok)
                else ToolOutcome("No app on this phone can do that.", isError = true)
            } catch (e: SecurityException) {
                ToolOutcome("Android blocked that action: ${e.message}", isError = true)
            }
        }

    private suspend fun openApp(name: String): ToolOutcome {
        val pm = activity.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcher, 0).map {
            it.loadLabel(pm).toString() to it.activityInfo.packageName
        }
        val wanted = name.lowercase().trim()
        val match = apps.firstOrNull { it.first.lowercase() == wanted }
            ?: apps.firstOrNull { it.first.lowercase().startsWith(wanted) }
            ?: apps.firstOrNull { it.first.lowercase().contains(wanted) }
            ?: return ToolOutcome(
                "No app called \"$name\". Installed apps: " + apps.map { it.first }.sorted().joinToString(", "),
                isError = true,
            )
        val intent = pm.getLaunchIntentForPackage(match.second)
            ?: return ToolOutcome("${match.first} can't be opened.", isError = true)
        return start(intent, "Opened ${match.first}.")
    }

    private fun hasPermission(p: String) =
        ContextCompat.checkSelfPermission(activity, p) == PackageManager.PERMISSION_GRANTED

    private suspend fun needPermission(p: String, what: String): ToolOutcome {
        withContext(Dispatchers.Main) { requestPermission(p) }
        return ToolOutcome(
            "I need permission to $what. A permission popup is now showing; tell the user to allow it and ask again.",
            isError = true,
        )
    }

    /** Finds phone numbers for a contact name. Returns name to number pairs. */
    private fun findContacts(query: String): List<Pair<String, String>> {
        val resolver = activity.contentResolver
        val result = mutableListOf<Pair<String, String>>()
        resolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$query%"),
            null,
        )?.use { c ->
            while (c.moveToNext()) result += c.getString(0) to c.getString(1)
        }
        return result.distinctBy { it.second.filter(Char::isDigit) }
    }

    private suspend fun resolveNumber(target: String): Pair<String?, ToolOutcome?> {
        val digits = target.filter { it.isDigit() || it == '+' }
        if (digits.count(Char::isDigit) >= 3 && digits.length >= target.count { !it.isWhitespace() } - 2) {
            return digits to null
        }
        if (!hasPermission(Manifest.permission.READ_CONTACTS)) {
            return null to needPermission(Manifest.permission.READ_CONTACTS, "read your contacts")
        }
        val matches = findContacts(target)
        return when {
            matches.isEmpty() -> null to ToolOutcome("No contact matches \"$target\".", isError = true)
            matches.size == 1 -> matches[0].second to null
            matches.map { it.first }.distinct().size == 1 -> matches[0].second to null
            else -> null to ToolOutcome(
                "Several contacts match: " + matches.take(6).joinToString("; ") { "${it.first} (${it.second})" } +
                    ". Ask the user which one.",
                isError = true,
            )
        }
    }

    private suspend fun call(target: String): ToolOutcome {
        val (number, problem) = resolveNumber(target)
        if (problem != null) return problem
        val uri = Uri.parse("tel:" + Uri.encode(number))
        return if (hasPermission(Manifest.permission.CALL_PHONE)) {
            start(Intent(Intent.ACTION_CALL, uri), "Calling $target now.")
        } else {
            withContext(Dispatchers.Main) { requestPermission(Manifest.permission.CALL_PHONE) }
            start(Intent(Intent.ACTION_DIAL, uri), "Opened the dialer for $target; the user taps call.")
        }
    }

    private suspend fun sendText(target: String, message: String): ToolOutcome {
        val (number, problem) = resolveNumber(target)
        if (problem != null) return problem
        return start(
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))).putExtra("sms_body", message),
            "The message to $target is ready in the messages app; the user just taps send.",
        )
    }

    private suspend fun checkEmail(query: String, max: Int): ToolOutcome {
        val emails = try {
            Gmail.search(activity, query, max.coerceIn(1, 15))
        } catch (e: Exception) {
            return ToolOutcome("Couldn't read Gmail: ${e.message}", isError = true)
        } ?: return ToolOutcome(
            "Gmail isn't connected yet. Tell the user to run the one-time Google sign-in from the README " +
                "(on the phone they can also tap Connect Google in settings).",
            isError = true,
        )
        if (emails.isEmpty()) return ToolOutcome("No emails match \"$query\".")
        return ToolOutcome(
            emails.joinToString("\n") { "From: ${it.from} | Subject: ${it.subject} | ${it.date} | ${it.snippet}" }
        )
    }

    private suspend fun calendar(daysAhead: Int): ToolOutcome {
        if (!hasPermission(Manifest.permission.READ_CALENDAR)) {
            return needPermission(Manifest.permission.READ_CALENDAR, "read your calendar")
        }
        val now = System.currentTimeMillis()
        val end = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, daysAhead.coerceIn(0, 30))
            set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59)
        }.timeInMillis
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now)
            ContentUris.appendId(it, end)
        }.build()
        val fmt = SimpleDateFormat("EEE d MMM HH:mm", Locale.getDefault())
        val events = mutableListOf<String>()
        activity.contentResolver.query(
            uri,
            arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.EVENT_LOCATION,
            ),
            null, null, "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { c ->
            while (c.moveToNext() && events.size < 20) {
                val time = if (c.getInt(2) == 1) "all day" else fmt.format(Date(c.getLong(1)))
                val place = c.getString(3)?.takeIf { it.isNotBlank() }?.let { " at $it" } ?: ""
                events += "${c.getString(0)} — $time$place"
            }
        }
        return ToolOutcome(if (events.isEmpty()) "No events in that period." else events.joinToString("\n"))
    }

    private fun flashlight(on: Boolean): ToolOutcome {
        val cm = activity.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return ToolOutcome("This phone has no flashlight.", isError = true)
        cm.setTorchMode(id, on)
        return ToolOutcome(if (on) "Flashlight on." else "Flashlight off.")
    }

    // --- input helpers (Claude sends numbers as Long/Double/Int depending on parser) ---

    private fun Map<String, Any?>.s(key: String): String = this[key]?.toString().orEmpty()
    private fun Map<String, Any?>.i(key: String, default: Int = 0): Int = when (val v = this[key]) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull() ?: default
        else -> default
    }
}
