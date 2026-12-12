package com.aibuddy.assistant.tools

import android.content.Context
import com.aibuddy.assistant.brain.ToolOutcome
import com.aibuddy.assistant.brain.ToolSpec
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Google Calendar events and the Google Tasks to-do list, as tools for Claude. */
class GoogleTools(private val context: Context) {

    private val str = mapOf("type" to "string")
    private val int = mapOf("type" to "integer")
    private val zone: ZoneId get() = ZoneId.systemDefault()

    val tools = listOf(
        ToolSpec(
            "list_events",
            "List Google Calendar events from now until days_ahead days from today (0 = rest of today). " +
                "Optional query filters by text. Each result includes its event_id.",
            mapOf("days_ahead" to int, "query" to str),
        ),
        ToolSpec(
            "add_event",
            "Create a Google Calendar event. start is local time 'YYYY-MM-DDTHH:MM' (or 'YYYY-MM-DD' for an " +
                "all-day event). Use get_current_time first to resolve words like 'tomorrow'. " +
                "duration_minutes defaults to 60. reminder_minutes adds a popup reminder before the event.",
            mapOf(
                "title" to str, "start" to str, "duration_minutes" to int,
                "location" to str, "description" to str, "reminder_minutes" to int,
            ),
            listOf("title", "start"),
        ),
        ToolSpec(
            "update_event",
            "Change an existing event (find its event_id with list_events). Only the given fields change.",
            mapOf(
                "event_id" to str, "title" to str, "start" to str, "duration_minutes" to int,
                "location" to str, "description" to str,
            ),
            listOf("event_id"),
        ),
        ToolSpec(
            "delete_event",
            "Delete a calendar event. Only call this after the user clearly confirmed deleting that exact event.",
            mapOf("event_id" to str),
            listOf("event_id"),
        ),
        ToolSpec(
            "add_task",
            "Add an item to the user's to-do list (Google Tasks, shown in Google Calendar). " +
                "due_date is optional, 'YYYY-MM-DD'.",
            mapOf("title" to str, "due_date" to str, "notes" to str),
            listOf("title"),
        ),
        ToolSpec(
            "list_tasks",
            "Read the user's to-do list (open items, with task_id and due date). Set include_done to true to also see finished items.",
            mapOf("include_done" to mapOf("type" to "boolean")),
        ),
        ToolSpec(
            "complete_task", "Mark a to-do item as done (find its task_id with list_tasks).",
            mapOf("task_id" to str), listOf("task_id"),
        ),
        ToolSpec(
            "delete_task", "Remove a to-do item completely. Only after the user confirmed.",
            mapOf("task_id" to str), listOf("task_id"),
        ),
    )

    val names = tools.map { it.name }.toSet()

    suspend fun execute(name: String, input: Map<String, Any?>): ToolOutcome {
        val result = when (name) {
            "list_events" -> listEvents(input.i("days_ahead", 1), input.s("query"))
            "add_event" -> addEvent(input)
            "update_event" -> updateEvent(input)
            "delete_event" -> calendar("DELETE", "/events/${GoogleApi.enc(input.s("event_id"))}")?.let { "Event deleted." }
            "add_task" -> addTask(input)
            "list_tasks" -> listTasks(input["include_done"] == true)
            "complete_task" -> tasks(
                "PATCH", "/tasks/${GoogleApi.enc(input.s("task_id"))}", JSONObject().put("status", "completed"),
            )?.let { "Marked done: ${it.optString("title")}." }
            "delete_task" -> tasks("DELETE", "/tasks/${GoogleApi.enc(input.s("task_id"))}")?.let { "Task removed." }
            else -> return ToolOutcome("Unknown action $name", isError = true)
        }
        return result?.let { ToolOutcome(it) } ?: ToolOutcome(
            "Google isn't connected yet. Tell the user to run the one-time Google sign-in from the README " +
                "(on the phone they can also tap Connect Google in settings).",
            isError = true,
        )
    }

    // --- Calendar ---

    private suspend fun calendar(method: String, path: String, body: JSONObject? = null) =
        GoogleApi.call(
            context, GoogleApi.CALENDAR, method,
            "https://www.googleapis.com/calendar/v3/calendars/primary$path", body,
        )

    /** Null when Google isn't connected (PhoneTools then reads the phone's own calendar). */
    suspend fun listEvents(daysAhead: Int, query: String): String? {
        val now = OffsetDateTime.now(zone)
        val end = LocalDate.now(zone).plusDays(daysAhead.coerceIn(0, 60).toLong() + 1).atStartOfDay(zone).toOffsetDateTime()
        val q = if (query.isBlank()) "" else "&q=${GoogleApi.enc(query)}"
        val json = calendar(
            "GET",
            "/events?singleEvents=true&orderBy=startTime&maxResults=25" +
                "&timeMin=${GoogleApi.enc(now.toString())}&timeMax=${GoogleApi.enc(end.toString())}$q",
        ) ?: return null
        val items = json.optJSONArray("items") ?: JSONArray()
        if (items.length() == 0) return "No events in that period."
        return (0 until items.length()).joinToString("\n") { i ->
            val e = items.getJSONObject(i)
            val place = e.optString("location").takeIf { it.isNotBlank() }?.let { " at $it" } ?: ""
            "${e.optString("summary", "(no title)")} — ${describeTime(e.optJSONObject("start"))}$place [event_id: ${e.optString("id")}]"
        }
    }

    private fun describeTime(t: JSONObject?): String {
        if (t == null) return ""
        t.optString("dateTime").takeIf { it.isNotBlank() }?.let {
            return OffsetDateTime.parse(it).atZoneSameInstant(zone)
                .format(DateTimeFormatter.ofPattern("EEE d MMM HH:mm", Locale.getDefault()))
        }
        return t.optString("date") + " (all day)"
    }

    /** Builds start/end objects from local 'YYYY-MM-DDTHH:MM' or 'YYYY-MM-DD'. */
    private fun times(start: String, durationMinutes: Int): Pair<JSONObject, JSONObject> {
        val s = start.trim()
        return if (s.length <= 10) {
            val day = LocalDate.parse(s)
            JSONObject().put("date", day.toString()) to JSONObject().put("date", day.plusDays(1).toString())
        } else {
            val begin = LocalDateTime.parse(if (s.length == 16) "$s:00" else s.take(19))
            val fmt = DateTimeFormatter.ISO_LOCAL_DATE_TIME
            JSONObject().put("dateTime", begin.format(fmt)).put("timeZone", zone.id) to
                JSONObject().put("dateTime", begin.plusMinutes(durationMinutes.toLong()).format(fmt)).put("timeZone", zone.id)
        }
    }

    private suspend fun addEvent(input: Map<String, Any?>): String? {
        val (start, end) = try {
            times(input.s("start"), input.i("duration_minutes", 60).coerceAtLeast(5))
        } catch (e: Exception) {
            return "Couldn't understand the start time '${input.s("start")}'. Use YYYY-MM-DDTHH:MM."
        }
        val body = JSONObject()
            .put("summary", input.s("title"))
            .put("start", start)
            .put("end", end)
        input.s("location").takeIf { it.isNotBlank() }?.let { body.put("location", it) }
        input.s("description").takeIf { it.isNotBlank() }?.let { body.put("description", it) }
        if (input.containsKey("reminder_minutes")) {
            body.put(
                "reminders", JSONObject().put("useDefault", false).put(
                    "overrides",
                    JSONArray().put(JSONObject().put("method", "popup").put("minutes", input.i("reminder_minutes", 10))),
                ),
            )
        }
        val created = calendar("POST", "/events", body) ?: return null
        return "Added \"${created.optString("summary")}\" on ${describeTime(created.optJSONObject("start"))}. [event_id: ${created.optString("id")}]"
    }

    private suspend fun updateEvent(input: Map<String, Any?>): String? {
        val id = input.s("event_id")
        val body = JSONObject()
        input.s("title").takeIf { it.isNotBlank() }?.let { body.put("summary", it) }
        input.s("location").takeIf { it.isNotBlank() }?.let { body.put("location", it) }
        input.s("description").takeIf { it.isNotBlank() }?.let { body.put("description", it) }
        if (input.s("start").isNotBlank()) {
            val (start, end) = try {
                times(input.s("start"), input.i("duration_minutes", 60).coerceAtLeast(5))
            } catch (e: Exception) {
                return "Couldn't understand the start time '${input.s("start")}'. Use YYYY-MM-DDTHH:MM."
            }
            body.put("start", start).put("end", end)
        }
        val updated = calendar("PATCH", "/events/${GoogleApi.enc(id)}", body) ?: return null
        return "Updated \"${updated.optString("summary")}\", now ${describeTime(updated.optJSONObject("start"))}."
    }

    // --- Tasks ---

    private suspend fun tasks(method: String, path: String, body: JSONObject? = null) =
        GoogleApi.call(
            context, GoogleApi.TASKS, method,
            "https://tasks.googleapis.com/tasks/v1/lists/@default$path", body,
        )

    private suspend fun addTask(input: Map<String, Any?>): String? {
        val body = JSONObject().put("title", input.s("title"))
        input.s("notes").takeIf { it.isNotBlank() }?.let { body.put("notes", it) }
        input.s("due_date").takeIf { it.isNotBlank() }?.let {
            val day = try { LocalDate.parse(it.take(10)) } catch (e: Exception) { return "Couldn't understand the date '$it'." }
            body.put("due", "${day}T00:00:00.000Z") // Google Tasks only keeps the date part
        }
        val created = tasks("POST", "/tasks", body) ?: return null
        val due = created.optString("due").takeIf { it.isNotBlank() }?.let { ", due ${it.take(10)}" } ?: ""
        return "Added to your to-do list: ${created.optString("title")}$due. [task_id: ${created.optString("id")}]"
    }

    private suspend fun listTasks(includeDone: Boolean): String? {
        val json = tasks(
            "GET", "/tasks?maxResults=50&showCompleted=$includeDone&showHidden=$includeDone",
        ) ?: return null
        val items = json.optJSONArray("items") ?: JSONArray()
        if (items.length() == 0) return "The to-do list is empty."
        return (0 until items.length()).joinToString("\n") { i ->
            val t = items.getJSONObject(i)
            val due = t.optString("due").takeIf { it.isNotBlank() }?.let { " (due ${it.take(10)})" } ?: ""
            val done = if (t.optString("status") == "completed") " [done]" else ""
            "${t.optString("title")}$due$done [task_id: ${t.optString("id")}]"
        }
    }

    private fun Map<String, Any?>.s(key: String): String = this[key]?.toString().orEmpty()
    private fun Map<String, Any?>.i(key: String, default: Int = 0): Int = when (val v = this[key]) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull() ?: default
        else -> default
    }
}
