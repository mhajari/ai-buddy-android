package com.aibuddy.assistant.tools

import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Read-only Gmail access through Google sign-in and the Gmail REST API. */
object Gmail {
    private val SCOPE = Scope("https://www.googleapis.com/auth/gmail.readonly")

    val request: AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(SCOPE)).build()

    /** Starts authorization. The caller must launch the pending intent if [AuthorizationResult.hasResolution]. */
    suspend fun authorize(context: Context): AuthorizationResult =
        Identity.getAuthorizationClient(context).authorize(request).await()

    /** Returns a token without any UI, or null if the user still has to connect in settings. */
    private suspend fun silentToken(context: Context): String? = try {
        val result = authorize(context)
        if (result.hasResolution()) null else result.accessToken
    } catch (e: Exception) {
        null
    }

    data class EmailSummary(val from: String, val subject: String, val date: String, val snippet: String)

    /**
     * Lists recent emails matching a Gmail search query (same syntax as the Gmail search box).
     * Returns null when Gmail is not connected.
     */
    suspend fun search(context: Context, query: String, max: Int): List<EmailSummary>? {
        val token = silentToken(context) ?: return null
        return withContext(Dispatchers.IO) {
            val q = URLEncoder.encode(query, "UTF-8")
            val list = getJson(
                "https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=$max&q=$q",
                token,
            )
            val ids = list.optJSONArray("messages") ?: return@withContext emptyList()
            (0 until ids.length()).map { i ->
                val id = ids.getJSONObject(i).getString("id")
                val msg = getJson(
                    "https://gmail.googleapis.com/gmail/v1/users/me/messages/$id" +
                        "?format=metadata&metadataHeaders=From&metadataHeaders=Subject&metadataHeaders=Date",
                    token,
                )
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

    private fun getJson(url: String, token: String): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("Gmail error $code: ${body.take(200)}")
            return JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }
}
