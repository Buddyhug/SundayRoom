package com.sundayroom.app.data

class CompanionDeviceSyncAccessTokenProvider(
    private val grant: CompanionDeviceGrant
) : SyncAccessTokenProvider {
    private var cleared = false

    @Synchronized
    override fun <T> withAccessToken(block: (CharArray) -> T): T? {
        if (cleared) return null
        return grant.withToken(block)
    }

    @Synchronized
    fun clear() {
        if (!cleared) {
            cleared = true
            grant.clear()
        }
    }
}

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
