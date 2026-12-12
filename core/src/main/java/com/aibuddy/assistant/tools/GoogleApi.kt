package com.aibuddy.assistant.tools

import android.content.Context
import com.aibuddy.assistant.settings.Prefs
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

/**
 * Google sign-in and REST calls for Gmail, Calendar and Tasks.
 *
 * Two ways to be signed in:
 * 1. A refresh token from the one-time PC sign-in (tools/google_signin.ps1), sent to the
 *    device over ADB. Works on the watch, which has no suitable Google sign-in screen.
 * 2. On the phone, Google Play services authorization ("Connect Google" in settings).
 */
object GoogleApi {
    const val GMAIL = "https://www.googleapis.com/auth/gmail.readonly"
    const val CALENDAR = "https://www.googleapis.com/auth/calendar.events"
    const val TASKS = "https://www.googleapis.com/auth/tasks"
    val ALL_SCOPES = listOf(GMAIL, CALENDAR, TASKS)

    private var cachedToken: String? = null
    private var cachedUntil = 0L

    fun playServicesRequest(scopes: List<String> = ALL_SCOPES): AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(scopes.map { Scope(it) }).build()

    /** Starts Play services authorization. The caller launches the pending intent if needed. */
    suspend fun authorizeWithPlayServices(context: Context): AuthorizationResult =
        Identity.getAuthorizationClient(context).authorize(playServicesRequest()).await()

    fun hasRefreshToken(prefs: Prefs) = !prefs.googleRefreshToken.isNullOrBlank()

    /** Returns an access token, or null when Google isn't connected yet. */
    suspend fun token(context: Context, scope: String): String? {
        val prefs = Prefs(context)
        if (hasRefreshToken(prefs)) {
            if (cachedToken != null && System.currentTimeMillis() < cachedUntil) return cachedToken
            return withContext(Dispatchers.IO) { refresh(prefs) }
        }
        return try {
            val result = Identity.getAuthorizationClient(context)
                .authorize(playServicesRequest(listOf(scope))).await()
            if (result.hasResolution()) null else result.accessToken
        } catch (e: Exception) {
            null
        }
    }

    private fun refresh(prefs: Prefs): String {
        val form = mapOf(
            "client_id" to prefs.googleClientId.orEmpty(),
            "client_secret" to prefs.googleClientSecret.orEmpty(),
            "refresh_token" to prefs.googleRefreshToken.orEmpty(),
            "grant_type" to "refresh_token",
        ).entries.joinToString("&") { (k, v) -> "$k=" + URLEncoder.encode(v, "UTF-8") }
        val json = request("POST", "https://oauth2.googleapis.com/token", null, form, "application/x-www-form-urlencoded")
        val token = json.getString("access_token")
        cachedToken = token
        cachedUntil = System.currentTimeMillis() + (json.optLong("expires_in", 3600) - 120) * 1000
        return token
    }

    fun forgetToken() {
        cachedToken = null
        cachedUntil = 0
    }

    /** Calls a Google REST API and returns the JSON body (empty object for 204). */
    suspend fun call(
        context: Context, scope: String, method: String, url: String, body: JSONObject? = null,
    ): JSONObject? {
        val token = token(context, scope) ?: return null
        return withContext(Dispatchers.IO) {
            try {
                request(method, url, token, body?.toString(), "application/json")
            } catch (e: GoogleHttpException) {
                if (e.code != 401) throw e
                forgetToken() // expired: try once more with a fresh token
                val fresh = token(context, scope) ?: throw e
                request(method, url, fresh, body?.toString(), "application/json")
            }
        }
    }

    class GoogleHttpException(val code: Int, message: String) : Exception(message)

    private fun request(method: String, url: String, token: String?, body: String?, type: String): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        // HttpURLConnection has no PATCH; Google accepts the override header.
        if (method == "PATCH") {
            conn.requestMethod = "POST"
            conn.setRequestProperty("X-HTTP-Method-Override", "PATCH")
        } else {
            conn.requestMethod = method
        }
        token?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        try {
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", type)
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val reason = try {
                    JSONObject(text).optJSONObject("error")?.optString("message") ?: text.take(200)
                } catch (e: Exception) {
                    text.take(200)
                }
                throw GoogleHttpException(code, "Google error $code: $reason")
            }
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}
