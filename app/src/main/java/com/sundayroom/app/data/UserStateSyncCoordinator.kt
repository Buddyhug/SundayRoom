package com.sundayroom.app.data

object UserStateSyncStringPayloadCodec : SyncPayloadCodec<String>, SyncPayloadJsonCodec<String> {
    override fun encode(payload: String): String = payload

    override fun decode(encoded: String): String = encoded
}

data class UserStateSyncRunResult(
    val cycle: SyncCycleResult,
    val snapshot: UserStateSyncSnapshot,
    val enqueuedChanges: Int
)

class UserStateSyncCoordinator(
    private val profileId: String,
    private val deviceId: String,
    private val queue: DurableOfflineSyncQueue<String>,
    private val transport: SyncTransport<String>,
    private val mergeLocalSnapshot: (UserStateSyncSnapshot, UserStateSyncSnapshot) -> UserStateSyncSnapshot =
        { previous, local -> previous.copy(watchStates = local.watchStates) },
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    init {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(deviceId.isNotBlank()) { "deviceId must not be blank" }
    }

    fun synchronize(localSnapshot: UserStateSyncSnapshot): UserStateSyncRunResult {
        if (queue.isRevoked()) {
            val current = snapshotOf(queue.snapshot())
            return UserStateSyncRunResult(
                cycle = SyncCycleResult(
                    pulledChanges = 0,
                    pulledResets = 0,
                    uploadedChanges = 0,
                    uploadedResets = 0,
                    acknowledgedChanges = 0,
                    acknowledgedResets = 0,
                    cursor = queue.cursor(),
                    skippedBecauseRevoked = true
                ),
                snapshot = current,
                enqueuedChanges = 0
            )
        }

        val previous = snapshotOf(queue.snapshot())
        val desired = mergeLocalSnapshot(previous, localSnapshot)
        val currentTime = nowMs().coerceAtLeast(0L)
        val nextRevision = maxOf(
            currentTime,
            queue.snapshot().entities.maxOfOrNull { it.version.revision }?.plus(1L) ?: 0L
        )
        val changes = UserStateSyncMapper.toChanges(
            profileId = profileId,
            deviceId = deviceId,
            revision = nextRevision,
            changedAtMs = currentTime,
            previous = previous,
            current = desired
        )
        changes.forEach(queue::enqueue)

        val cycle = SyncQueueCoordinator(profileId, queue, transport).synchronize()
        return UserStateSyncRunResult(
            cycle = cycle,
            snapshot = snapshotOf(queue.snapshot()),
            enqueuedChanges = changes.size
        )
    }

    private fun snapshotOf(queueSnapshot: SyncQueueSnapshot<String>): UserStateSyncSnapshot {
        val ledger = UserStateSyncLedger(
            profileId = profileId,
            entities = queueSnapshot.entities.associateBy { entity ->
                SyncEntityKey(profileId, entity.entityType, entity.entityId)
            },
            resets = queueSnapshot.resets.associateBy { it.scope }
        )
        return UserStateSyncApplier.snapshot(ledger)
    }
}
