package com.example.data.remote

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** What came back for one batch of sentences. */
sealed interface ProxyTranslation {
    data class Ok(val lines: List<String>) : ProxyTranslation

    /**
     * No translation. [quiet] means "say nothing and stop asking for a while" (rate limits, busy
     * upstream, no connection); the rest are worth one silent retry later.
     */
    data class Failed(val code: String, val quiet: Boolean) : ProxyTranslation
}

/**
 * Egyptian-Arabic sentence translation through the proxy the music app already runs.
 *
 * The proxy is a Google Apps Script web app that keeps the model key in its Script Properties, so
 * no key ships in this APK: the app knows only this URL, which is not a secret. The contract is
 * one translated line per line sent, in order:
 *
 *   request  {"target": "ar-EG", "lines": ["...", "..."]}
 *   answer   {"ok": true,  "lines": ["...", "..."]}
 *            {"ok": false, "error": "<short code>"}
 *
 * Apps Script answers a POST with a redirect to the payload host, and that redirect has to be
 * followed as a plain GET; OkHttp does that on its own.
 */
class EgyptianTranslationProxy(
    private val http: OkHttpClient = defaultHttpClient(),
    private val endpoint: String = PROXY_URL,
) {

    companion object {
        /** The deployed Apps Script web app, shared with the music app. Public by link. */
        const val PROXY_URL =
            "https://script.google.com/macros/s/AKfycbzI1zpaOg66iXKDFB6gLmL6Eb8UljLHoKCdK-lyYCXH2ATPubbaGabgtxSp-JldcQM6/exec"

        /** The proxy takes up to 80 lines; six sentences is one minute of reading, not a chapter. */
        const val MAX_LINES_PER_REQUEST = 6

        /** Codes that mean "not now": be silent and try again much later, never in a loop. */
        private val QUIET_ERRORS = setOf("rate_limited", "upstream_busy", "quota")

        private const val TARGET = "ar-EG"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    /** Blocking on purpose: the caller runs it on Dispatchers.IO, off the reader's thread. */
    fun translateLines(lines: List<String>): ProxyTranslation {
        val cleaned = lines.map { it.trim() }
        if (cleaned.isEmpty()) return ProxyTranslation.Ok(emptyList())
        if (cleaned.any { it.isEmpty() }) return ProxyTranslation.Failed("blank_line", quiet = true)
        if (cleaned.size > MAX_LINES_PER_REQUEST) {
            return ProxyTranslation.Failed("too_many_lines", quiet = false)
        }

        val payload = JSONArray()
        cleaned.forEach { payload.put(it) }
        val body = JSONObject().put("target", TARGET).put("lines", payload).toString()

        val request = Request.Builder()
            .url(endpoint)
            .post(body.toRequestBody(JSON_MEDIA))
            .build()

        val (code, raw) = try {
            http.newCall(request).execute().use { call -> call.code to call.body?.string().orEmpty() }
        } catch (e: IOException) {
            // No route to the proxy: on a metered phone this is the normal bad day.
            return ProxyTranslation.Failed("offline", quiet = true)
        }

        if (code !in 200..299) {
            return ProxyTranslation.Failed("http_$code", quiet = code == 429 || code >= 500)
        }

        val json = try {
            JSONObject(raw)
        } catch (e: Exception) {
            return ProxyTranslation.Failed("unreadable", quiet = false)
        }

        if (!json.optBoolean("ok", false)) {
            val error = json.optString("error")
            return ProxyTranslation.Failed(
                code = error.ifBlank { "proxy_error" },
                quiet = error in QUIET_ERRORS,
            )
        }

        val translated = json.optJSONArray("lines")?.let { array ->
            (0 until array.length()).map { array.optString(it) }
        }
        if (translated == null || translated.size != cleaned.size || translated.any { it.isBlank() }) {
            return ProxyTranslation.Failed("shape", quiet = false)
        }
        return ProxyTranslation.Ok(translated)
    }
}
