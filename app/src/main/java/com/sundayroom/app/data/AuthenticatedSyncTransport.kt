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

class CloudSessionSyncAccessTokenProvider(
    private val session: CloudSession
) : SyncAccessTokenProvider {
    private var cleared = false

    @Synchronized
    override fun <T> withAccessToken(block: (CharArray) -> T): T? {
        if (cleared) return null
        return session.withToken(block)
    }

    @Synchronized
    fun clear() {
        if (!cleared) {
            cleared = true
            session.clear()
        }
    }
}

class CloudSessionSyncTransport<T>(
    endpoint: AuthenticatedSyncEndpoint<T>,
    session: CloudSession
) : SyncTransport<T> {
    private val accessTokenProvider = CloudSessionSyncAccessTokenProvider(session)
    private val delegate = AuthenticatedSyncTransport(endpoint, accessTokenProvider)

    override fun pull(profileId: String, cursor: String?): SyncPage<T> =
        delegate.pull(profileId, cursor)

    override fun push(
        profileId: String,
        changes: List<SyncEntity<T>>,
        resets: List<HistoryReset>
    ): SyncPushResult<T> = delegate.push(profileId, changes, resets)

    @Synchronized
    fun clear() {
        accessTokenProvider.clear()
    }
}

class CompanionDeviceSyncTransport<T>(
    endpoint: AuthenticatedSyncEndpoint<T>,
    grant: CompanionDeviceGrant
) : SyncTransport<T> {
    private val accessTokenProvider = CompanionDeviceSyncAccessTokenProvider(grant)
    private val delegate = AuthenticatedSyncTransport(endpoint, accessTokenProvider)

    override fun pull(profileId: String, cursor: String?): SyncPage<T> =
        delegate.pull(profileId, cursor)

    override fun push(
        profileId: String,
        changes: List<SyncEntity<T>>,
        resets: List<HistoryReset>
    ): SyncPushResult<T> = delegate.push(profileId, changes, resets)

    @Synchronized
    fun clear() {
        accessTokenProvider.clear()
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
