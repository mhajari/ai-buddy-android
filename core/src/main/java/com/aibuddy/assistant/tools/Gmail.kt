package com.aibuddy.assistant.tools

import android.content.Context

/** Read-only Gmail access through the Gmail REST API. */
object Gmail {
    data class EmailSummary(val from: String, val subject: String, val date: String, val snippet: String)

    /**
     * Lists recent emails matching a Gmail search query (same syntax as the Gmail search box).
     * Returns null when Google isn't connected.
     */
    suspend fun search(context: Context, query: String, max: Int): List<EmailSummary>? {
        val base = "https://gmail.googleapis.com/gmail/v1/users/me/messages"
        val list = GoogleApi.call(
            context, GoogleApi.GMAIL, "GET", "$base?maxResults=$max&q=${GoogleApi.enc(query)}",
        ) ?: return null
        val ids = list.optJSONArray("messages") ?: return emptyList()
        return (0 until ids.length()).mapNotNull { i ->
            val id = ids.getJSONObject(i).getString("id")
            val msg = GoogleApi.call(
                context, GoogleApi.GMAIL, "GET",
                "$base/$id?format=metadata&metadataHeaders=From&metadataHeaders=Subject&metadataHeaders=Date",
            ) ?: return@mapNotNull null
            val headers = msg.optJSONObject("payload")?.optJSONArray("headers")
            fun header(name: String): String {
                if (headers == null) return ""
                for (h in 0 until headers.length()) {
                    val obj = headers.getJSONObject(h)
                    if (obj.optString("name").equals(name, ignoreCase = true)) return obj.optString("value")
                }
                return ""
            }
            EmailSummary(
                from = header("From"),
                subject = header("Subject"),
                date = header("Date"),
                snippet = android.text.Html.fromHtml(msg.optString("snippet"), 0).toString(),
            )
        }
    }
}
