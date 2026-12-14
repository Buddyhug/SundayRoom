package com.sundayroom.app.data

class AuthenticatedSyncTransport<T>(
    private val endpoint: AuthenticatedSyncEndpoint<T>,
    private val accessTokenProvider: SyncAccessTokenProvider
) : SyncTransport<T> {
    override fun pull(profileId: String, cursor: String?): SyncPage<T> =
        accessTokenProvider.withAccessToken { token ->
            val requestToken = token.copyOf()
            try {
                endpoint.pull(profileId, cursor, requestToken)
            } finally {
                requestToken.fill('\u0000')
            }
        } ?: throw SyncTransportException(
            message = "sync authorization is unavailable",
            retryable = false
        )

    override fun push(
        profileId: String,
        changes: List<SyncEntity<T>>,
        resets: List<HistoryReset>
    ): SyncPushResult<T> = accessTokenProvider.withAccessToken { token ->
        val requestToken = token.copyOf()
        try {
            endpoint.push(profileId, changes, resets, requestToken)
        } finally {
            requestToken.fill('\u0000')
        }
    } ?: throw SyncTransportException(
        message = "sync authorization is unavailable",
        retryable = false
    )
}
