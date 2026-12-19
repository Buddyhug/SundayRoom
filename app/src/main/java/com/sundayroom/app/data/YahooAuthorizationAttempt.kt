package com.sundayroom.app.data

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/** One in-memory public-client authorization attempt. No credentials or tokens are persisted. */
class YahooAuthorizationAttempt private constructor(
    private val clientId: String,
    private val verifier: String,
    private val state: String,
    private val startedAtMs: Long
) {
    private var consumed = false

    fun authorizationUrl(): String {
        check(!consumed)
        val challenge = encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
        val values = listOf("client_id" to clientId, "redirect_uri" to REDIRECT_URI,
            "response_type" to "code", "state" to state, "code_challenge" to challenge,
            "code_challenge_method" to "S256")
        return "https://api.login.yahoo.com/oauth2/request_auth?" + values.joinToString("&") { (key, value) ->
            "${key}=${URLEncoder.encode(value, "UTF-8")}"
        }
    }

    /** Callback data is returned only once after exact redirect/state validation; never log it. */
    fun receive(callback: String, nowMs: Long): Result? {
        if (consumed || nowMs < startedAtMs || nowMs - startedAtMs > MAX_AGE_MS || callback.length > 8192) return null
        val uri = runCatching { URI(callback) }.getOrNull() ?: return null
        if (uri.scheme != "com.sundayroom.app.tv.preview" || uri.rawAuthority != "oauth" ||
            uri.rawPath != "/yahoo" || uri.rawFragment != null) return null
        val query = uri.rawQuery ?: return null
        val params = mutableMapOf<String, String>()
        for (part in query.split('&')) {
            val fields = part.split('=', limit = 2)
            if (fields.size != 2) return null
            val key = runCatching { URLDecoder.decode(fields[0], "UTF-8") }.getOrNull() ?: return null
            val value = runCatching { URLDecoder.decode(fields[1], "UTF-8") }.getOrNull() ?: return null
            if (key !in setOf("state", "code", "error", "error_description") || params.put(key, value) != null) return null
        }
        if (params["state"] != state) return null
        val code = params["code"]
        val error = params["error"]
        if ((code == null) == (error == null)) return null
        if (code != null && (code.isBlank() || code.length > 4096 || code.any { it.isISOControl() })) return null
        if (error != null && (error.isBlank() || error.length > 128)) return null
        consumed = true
        return if (code != null) Result.Code(code, verifier) else Result.Declined
    }

    sealed class Result {
        class Code(val authorizationCode: String, val codeVerifier: String) : Result()
        data object Declined : Result()
    }

    companion object {
        const val REDIRECT_URI = "com.sundayroom.app.tv.preview://oauth/yahoo"
        private const val MAX_AGE_MS = 5 * 60 * 1000L
        fun create(clientId: String, nowMs: Long, random: SecureRandom = SecureRandom()): YahooAuthorizationAttempt {
            require(clientId.matches(Regex("[A-Za-z0-9_-]{1,512}")))
            require(nowMs >= 0)
            val verifier = ByteArray(32).also(random::nextBytes)
            val state = ByteArray(32).also(random::nextBytes)
            return YahooAuthorizationAttempt(clientId, encode(verifier), encode(state), nowMs)
        }
        private fun encode(bytes: ByteArray): String {
            val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
            val out = StringBuilder((bytes.size * 4 + 2) / 3)
            var i = 0
            while (i < bytes.size) {
                val a = bytes[i++].toInt() and 255
                val b = if (i < bytes.size) bytes[i++].toInt() and 255 else -1
                val c = if (i < bytes.size) bytes[i++].toInt() and 255 else -1
                out.append(alphabet[a ushr 2])
                out.append(alphabet[((a and 3) shl 4) or if (b < 0) 0 else (b ushr 4)])
                if (b >= 0) out.append(alphabet[((b and 15) shl 2) or if (c < 0) 0 else (c ushr 6)])
                if (c >= 0) out.append(alphabet[c and 63])
            }
            return out.toString()
        }
    }
}
