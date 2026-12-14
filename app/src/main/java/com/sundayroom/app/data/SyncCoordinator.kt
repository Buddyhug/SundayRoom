package com.sundayroom.app.data

data class SyncCycleResult(
    val pulledChanges: Int,
    val pulledResets: Int,
    val uploadedChanges: Int,
    val uploadedResets: Int,
    val acknowledgedChanges: Int,
    val acknowledgedResets: Int,
    val cursor: String?,
    val skippedBecauseRevoked: Boolean = false
)

class RetryingSyncTransport<T>(
    private val delegate: SyncTransport<T>,
    private val maxAttempts: Int = 3,
    private val retryDelayMs: Long = 0L,
    private val sleeper: (Long) -> Unit = {}
) : SyncTransport<T> {
    init {
        require(maxAttempts > 0) { "maxAttempts must be positive" }
        require(retryDelayMs >= 0L) { "retryDelayMs must not be negative" }
    }

    override fun pull(profileId: String, cursor: String?): SyncPage<T> =
        retry { delegate.pull(profileId, cursor) }

    override fun push(
        profileId: String,
        changes: List<SyncEntity<T>>,
        resets: List<HistoryReset>
    ): SyncPushResult<T> = retry { delegate.push(profileId, changes, resets) }

    private fun <R> retry(operation: () -> R): R {
        var attempt = 1
        while (true) {
            try {
                return operation()
            } catch (error: SyncTransportException) {
                if (!error.retryable || attempt >= maxAttempts) throw error
                sleeper(retryDelayMs * attempt.toLong())
                attempt += 1
            }
        }
    }
}

class SyncQueueCoordinator<T>(
    private val profileId: String,
    private val queue: DurableOfflineSyncQueue<T>,
    private val transport: SyncTransport<T>
) {
    init {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
    }

    fun synchronize(): SyncCycleResult {
        if (queue.isRevoked()) {
            return SyncCycleResult(
                pulledChanges = 0,
                pulledResets = 0,
                uploadedChanges = 0,
                uploadedResets = 0,
                acknowledgedChanges = 0,
                acknowledgedResets = 0,
                cursor = queue.cursor(),
                skippedBecauseRevoked = true
            )
        }

        val pulledPage = transport.pull(profileId, queue.cursor())
        require(pulledPage.apiVersion == SUNDAY_ROOM_API_V1) { "unsupported sync API version" }
        queue.applyRemote(pulledPage)

        val changes = queue.queuedChanges()
        val resets = queue.queuedResets()
        if (changes.isEmpty() && resets.isEmpty()) {
            return SyncCycleResult(
                pulledChanges = pulledPage.changes.size,
                pulledResets = pulledPage.resets.size,
                uploadedChanges = 0,
                uploadedResets = 0,
                acknowledgedChanges = 0,
                acknowledgedResets = 0,
                cursor = queue.cursor()
            )
        }

        val pushResult = transport.push(profileId, changes, resets)
        if (pushResult.serverPage != null) {
            queue.applyRemote(pushResult.serverPage)
        }
        queue.acknowledge(pushResult.acknowledgedChanges)
        queue.acknowledgeResets(pushResult.acknowledgedResets)

        return SyncCycleResult(
            pulledChanges = pulledPage.changes.size,
            pulledResets = pulledPage.resets.size,
            uploadedChanges = changes.size,
            uploadedResets = resets.size,
            acknowledgedChanges = pushResult.acknowledgedChanges.size,
            acknowledgedResets = pushResult.acknowledgedResets.size,
            cursor = queue.cursor()
        )
    }
}
