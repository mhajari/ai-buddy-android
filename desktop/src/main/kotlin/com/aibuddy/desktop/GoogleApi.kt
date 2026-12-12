package com.aibuddy.desktop

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.awt.Desktop
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Google sign-in and REST calls for Gmail, Calendar and Tasks on the PC.
 *
 * Sign-in uses the same "Desktop app" OAuth client as tools/google_signin.ps1: the browser
 * opens Google's page, Google sends a code back to a tiny local web server, and the app
 * keeps the refresh token in the user's settings file. Nothing goes through any other server.
 */
class GoogleApi(private val prefs: DesktopPrefs) {
    private var cachedToken: String? = null
    private var cachedUntil = 0L

    val isConnected: Boolean get() = !prefs.googleRefreshToken.isNullOrBlank()

    /** Returns an access token, or null when Google isn't connected yet. */
    @Synchronized
    fun token(): String? {
        if (!isConnected) return null
        cachedToken?.let { if (System.currentTimeMillis() < cachedUntil) return it }
        val json = request(
            "POST", TOKEN_URL, null,
            form(
                "client_id" to prefs.googleClientId.orEmpty(),
                "client_secret" to prefs.googleClientSecret.orEmpty(),
                "refresh_token" to prefs.googleRefreshToken.orEmpty(),
                "grant_type" to "refresh_token",
            ),
            "application/x-www-form-urlencoded",
        )
        val token = json.getString("access_token")
        cachedToken = token
        cachedUntil = System.currentTimeMillis() + (json.optLong("expires_in", 3600) - 120) * 1000
        return token
    }

    fun forgetToken() {
        cachedToken = null
        cachedUntil = 0
    }

    fun disconnect() {
        forgetToken()
        prefs.googleRefreshToken = null
        prefs.googleAccount = null
    }

    /** Calls a Google REST API and returns the JSON body, or null when Google isn't connected. */
    suspend fun call(scope: String, method: String, url: String, body: JSONObject? = null): JSONObject? =
        withContext(Dispatchers.IO) {
            val token = token() ?: return@withContext null
            try {
                request(method, url, token, body?.toString(), "application/json")
            } catch (e: GoogleHttpException) {
                if (e.code != 401) throw e
                forgetToken() // expired: try once more with a fresh token
                val fresh = token() ?: throw e
                request(method, url, fresh, body?.toString(), "application/json")
            }
        }

    /**
     * Signs in through the browser and saves the refresh token.
     * Returns the signed-in account's email (or a short note if Google didn't share it).
     */
    suspend fun signIn(clientId: String, clientSecret: String, accountHint: String?): String =
        withContext(Dispatchers.IO) {
            val verifier = b64url(ByteArray(32).also { SecureRandom().nextBytes(it) })
            val challenge = b64url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
            val state = b64url(ByteArray(16).also { SecureRandom().nextBytes(it) })

            val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
            val redirect = "http://127.0.0.1:${server.address.port}"
            val code = CompletableDeferred<String>()
            server.createContext("/") { exchange ->
                val params = exchange.requestURI.rawQuery.orEmpty().split('&').mapNotNull {
                    val i = it.indexOf('=')
                    if (i <= 0) null else it.substring(0, i) to java.net.URLDecoder.decode(it.substring(i + 1), "UTF-8")
                }.toMap()
                val message = when {
                    params["state"] != state && params.containsKey("code") -> "Sign-in check failed. Please try again."
                    params.containsKey("code") -> { code.complete(params.getValue("code")); "AI Buddy is connected to Google. You can close this tab." }
                    params.containsKey("error") -> { code.completeExceptionally(Exception("Google sign-in was cancelled (${params["error"]}).")); "Google sign-in failed: ${params["error"]}" }
                    else -> ""
                }
                val html = "<html><body style='font-family:sans-serif;font-size:20px;padding:40px;background:#000;color:#fff'>$message</body></html>"
                val bytes = html.toByteArray()
                exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()
            try {
                val url = "https://accounts.google.com/o/oauth2/v2/auth" +
                    "?client_id=${enc(clientId)}&redirect_uri=${enc(redirect)}&response_type=code" +
                    "&scope=${enc((ALL_SCOPES + listOf("openid", "email")).joinToString(" "))}" +
                    "&access_type=offline&prompt=consent&state=$state" +
                    "&code_challenge=$challenge&code_challenge_method=S256" +
                    (accountHint?.takeIf { it.isNotBlank() }?.let { "&login_hint=${enc(it.trim())}" } ?: "")
                openInBrowser(url)
                val authCode = withTimeout(5 * 60_000L) { code.await() }
                val json = request(
                    "POST", TOKEN_URL, null,
                    form(
                        "client_id" to clientId, "client_secret" to clientSecret, "code" to authCode,
                        "code_verifier" to verifier, "redirect_uri" to redirect, "grant_type" to "authorization_code",
                    ),
                    "application/x-www-form-urlencoded",
                )
                val refresh = json.optString("refresh_token")
                if (refresh.isBlank()) throw Exception("Google didn't return a long-lived token. Try Connect Google again.")
                prefs.googleClientId = clientId
                prefs.googleClientSecret = clientSecret
                prefs.googleRefreshToken = refresh
                forgetToken()
                val email = emailFromIdToken(json.optString("id_token")) ?: "your Google account"
                prefs.googleAccount = email
                email
            } finally {
                server.stop(0)
            }
        }

    class GoogleHttpException(val code: Int, message: String) : Exception(message)

    companion object {
        const val GMAIL = "https://www.googleapis.com/auth/gmail.readonly"
        const val CALENDAR = "https://www.googleapis.com/auth/calendar.events"
        const val TASKS = "https://www.googleapis.com/auth/tasks"
        val ALL_SCOPES = listOf(GMAIL, CALENDAR, TASKS)
        private const val TOKEN_URL = "https://oauth2.googleapis.com/token"

        fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

        private fun b64url(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        private fun form(vararg pairs: Pair<String, String>) = pairs.joinToString("&") { (k, v) -> "$k=${enc(v)}" }

        internal fun emailFromIdToken(idToken: String): String? = try {
            val payload = idToken.split('.')[1]
            JSONObject(String(Base64.getUrlDecoder().decode(payload))).optString("email").takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }

        /** Reads client_id and client_secret from a client_secret.json downloaded from Google Cloud. */
        fun readClientFile(file: File): Pair<String, String> {
            val json = JSONObject(file.readText())
            val client = json.optJSONObject("installed") ?: json.optJSONObject("web") ?: json
            val id = client.optString("client_id")
            if (id.isBlank()) throw Exception("This file has no client_id. Download the JSON of a 'Desktop app' OAuth client.")
            return id to client.optString("client_secret")
        }

        fun openInBrowser(url: String) {
            try {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(URI(url))
                    return
                }
            } catch (_: Exception) {
            }
            if (Voice.isWindows) ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start()
            else ProcessBuilder("xdg-open", url).start()
        }

        private fun request(method: String, url: String, token: String?, body: String?, type: String): JSONObject {
            val conn = URI(url).toURL().openConnection() as HttpURLConnection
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
                        val err = JSONObject(text)
                        err.optJSONObject("error")?.optString("message")
                            ?: err.optString("error_description").ifBlank { err.optString("error", text.take(200)) }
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
    }
}

/** Read-only Gmail. Returns null when Google isn't connected. */
suspend fun GoogleApi.searchGmail(query: String, max: Int): List<String>? {
    val base = "https://gmail.googleapis.com/gmail/v1/users/me/messages"
    val list = call(GoogleApi.GMAIL, "GET", "$base?maxResults=$max&q=${GoogleApi.enc(query)}") ?: return null
    val ids = list.optJSONArray("messages") ?: return emptyList()
    return (0 until ids.length()).mapNotNull { i ->
        val id = ids.getJSONObject(i).getString("id")
        val msg = call(
            GoogleApi.GMAIL, "GET",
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
        "From: ${header("From")} | Subject: ${header("Subject")} | ${header("Date")} | ${unescapeHtml(msg.optString("snippet"))}"
    }
}

internal fun unescapeHtml(s: String) = s
    .replace("&#39;", "'").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">")
    .replace("&nbsp;", " ").replace("&amp;", "&")
