package com.sundayroom.app.data

class EphemeralSyncAccessTokenStore(
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) : SyncAccessTokenProvider {
    private var storedToken: CharArray? = null
    private var expiresAtMs: Long = 0L

    @Synchronized
    fun install(token: CharArray, expiresAtMs: Long) {
        require(token.isNotEmpty()) { "sync access token must not be empty" }
        require(token.size <= MAX_TOKEN_CHARS) { "sync access token is too large" }
        require(token.none(Char::isWhitespace)) { "sync access token must not contain whitespace" }
        require(expiresAtMs > nowMs()) { "sync access token must expire in the future" }
        clearLocked()
        storedToken = token.copyOf()
        this.expiresAtMs = expiresAtMs
    }

    @Synchronized
    fun clear() {
        clearLocked()
    }

    override fun <T> withAccessToken(block: (CharArray) -> T): T? {
        val requestToken = copyActiveToken() ?: return null
        return try {
            block(requestToken)
        } finally {
            requestToken.fill('\u0000')
        }
    }

    @Synchronized
    fun hasActiveToken(): Boolean = isActiveLocked()

    @Synchronized
    private fun copyActiveToken(): CharArray? {
        if (!isActiveLocked()) {
            clearLocked()
            return null
        }
        return storedToken?.copyOf()
    }

    private fun isActiveLocked(): Boolean =
        storedToken != null && expiresAtMs > nowMs()

    private fun clearLocked() {
        storedToken?.fill('\u0000')
        storedToken = null
        expiresAtMs = 0L
    }

    private companion object {
        const val MAX_TOKEN_CHARS = 4096
    }
}
