package com.sundayroom.app.data

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** This transport returns bounded responses and never follows redirects with authorization material. */
interface YahooTokenTransport {
    fun post(form: String): YahooTokenHttpResponse
}

class YahooTokenHttpResponse(val status: Int, val body: String) {
    override fun toString() = "YahooTokenHttpResponse(status=$status, body=[redacted])"
}

class YahooHttpsTokenTransport : YahooTokenTransport {
    override fun post(form: String): YahooTokenHttpResponse {
        val connection = (URL("https://api.login.yahoo.com/oauth2/get_token").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            connectTimeout = 10_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("Cache-Control", "no-store")
        }
        return try {
            connection.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val input = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = input?.use { stream ->
                val output = ByteArrayOutputStream()
                val block = ByteArray(4096)
                while (true) {
                    val n = stream.read(block)
                    if (n < 0) break
                    require(output.size() + n <= 64 * 1024)
                    output.write(block, 0, n)
                }
                output.toString("UTF-8")
            }.orEmpty()
            YahooTokenHttpResponse(status, body)
        } finally {
            connection.disconnect()
        }
    }
}

/** Tokens are session secrets; callers must protect them and never log or expose them. */
class YahooTokens(val accessToken: String, val refreshToken: String?, val expiresInSeconds: Long) {
    override fun toString() = "YahooTokens([redacted])"
}

sealed class YahooTokenResult {
    class Success(val tokens: YahooTokens) : YahooTokenResult() {
        override fun toString() = "YahooTokenResult.Success([redacted])"
    }
    data object AuthorizationRequired : YahooTokenResult()
    data object TemporaryFailure : YahooTokenResult()
    data object InvalidResponse : YahooTokenResult()
}

/** Public-client exchange; no client secret, token persistence or automatic retries. */
class YahooTokenExchange(private val transport: YahooTokenTransport = YahooHttpsTokenTransport()) {
    fun exchangeCode(clientId: String, code: String, verifier: String): YahooTokenResult {
        if (!validClient(clientId) || !validOpaque(code, 4096) || !verifier.matches(Regex("[A-Za-z0-9._~-]{43,128}")))
            return YahooTokenResult.InvalidResponse
        return request(listOf("grant_type" to "authorization_code", "client_id" to clientId,
            "redirect_uri" to YahooAuthorizationAttempt.REDIRECT_URI, "code" to code, "code_verifier" to verifier), false)
    }

    fun refresh(clientId: String, refreshToken: String): YahooTokenResult {
        if (!validClient(clientId) || !validOpaque(refreshToken, 8192)) return YahooTokenResult.InvalidResponse
        return request(listOf("grant_type" to "refresh_token", "client_id" to clientId,
            "redirect_uri" to YahooAuthorizationAttempt.REDIRECT_URI, "refresh_token" to refreshToken), true)
    }

    private fun request(fields: List<Pair<String, String>>, refreshing: Boolean): YahooTokenResult {
        val body = fields.joinToString("&") { (key, value) ->
            "$key=${URLEncoder.encode(value, "UTF-8")}"
        }
        val response = try { transport.post(body) } catch (_: Exception) { return YahooTokenResult.TemporaryFailure }
        if (response.body.toByteArray(Charsets.UTF_8).size > 64 * 1024) return YahooTokenResult.InvalidResponse
        if (response.status !in 200..299) {
            val error = runCatching { JSONObject(response.body).optString("error") }.getOrDefault("")
            return if (response.status in 400..499 && error in setOf("invalid_grant", "invalid_client", "unauthorized_client"))
                YahooTokenResult.AuthorizationRequired else YahooTokenResult.TemporaryFailure
        }
        return try {
            val json = JSONObject(response.body)
            val access = json.get("access_token").also { require(it is String) } as String
            val refresh = if (json.has("refresh_token") && !json.isNull("refresh_token")) {
                json.get("refresh_token").also { require(it is String) } as String
            } else null
            val expiresRaw = json.get("expires_in")
            require(expiresRaw is Number)
            val expires = expiresRaw.toLong()
            require(expiresRaw.toDouble() == expires.toDouble() && expires in 1..31_536_000)
            require(validOpaque(access, 8192) && (refresh == null || validOpaque(refresh, 8192)))
            require(json.optString("token_type").equals("bearer", ignoreCase = true))
            require(refreshing || refresh != null)
            YahooTokenResult.Success(YahooTokens(access, refresh, expires))
        } catch (_: Exception) { YahooTokenResult.InvalidResponse }
    }

    private fun validClient(value: String) = value.matches(Regex("[A-Za-z0-9_-]{1,512}"))
    private fun validOpaque(value: String, limit: Int) = value.isNotBlank() && value.length <= limit && value.none { it.isISOControl() }
}
