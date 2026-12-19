package com.sundayroom.app.data

data class SyncEntityKey(
    val profileId: String,
    val entityType: SyncEntityType,
    val entityId: String
) {
    init {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(entityId.isNotBlank()) { "entityId must not be blank" }
    }
}

data class SyncQueueSnapshot<T>(
    val entities: List<SyncEntity<T>> = emptyList(),
    val pendingChanges: List<SyncEntity<T>> = emptyList(),
    val resets: List<HistoryReset> = emptyList(),
    val pendingResets: List<HistoryReset> = emptyList(),
    val cursor: String? = null,
    val revoked: Boolean = false
)

interface SyncQueueStorage<T> {
    fun load(profileId: String, deviceId: String): SyncQueueSnapshot<T>?
    fun save(profileId: String, deviceId: String, snapshot: SyncQueueSnapshot<T>)
}

interface SyncPayloadCodec<T> {
    fun encode(payload: T): String

    fun decode(encoded: String): T
}

class OfflineSyncQueue<T>(
    private val profileId: String,
    private val deviceId: String
) {
    private val entities = linkedMapOf<SyncEntityKey, SyncEntity<T>>()
    private val pendingChanges = linkedMapOf<SyncEntityKey, SyncEntity<T>>()
    private val resets = linkedMapOf<HistoryResetScope, HistoryReset>()
    private val pendingResets = linkedMapOf<HistoryResetScope, HistoryReset>()
    private var cursor: String? = null
    private var revoked = false

    init {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(deviceId.isNotBlank()) { "deviceId must not be blank" }
    }

    fun enqueue(change: SyncEntity<T>): Boolean {
        requireLocalChange(change)
        if (revoked || (!change.isDeleted && isSuppressed(change))) return false
        val key = change.key()
        val winner = SyncConflictResolver.merge(entities[key], change) ?: return false
        if (winner != change) return false
        entities[key] = winner
        pendingChanges[key] = winner
        return true
    }

    fun enqueueReset(reset: HistoryReset): Boolean {
        requireLocalReset(reset)
        if (revoked) return false
        val winner = newerReset(pendingResets[reset.scope], reset) ?: return false
        pendingResets[reset.scope] = winner
        applyReset(winner)
        return winner == reset
    }

    fun applyRemote(page: SyncPage<T>) {
        require(page.apiVersion == SUNDAY_ROOM_API_V1) { "unsupported sync API version" }
        page.changes.forEach { change ->
            require(change.apiVersion == SUNDAY_ROOM_API_V1) { "unsupported sync API version" }
            requireProfile(change.profileId)
            val key = change.key()
            val winner = SyncConflictResolver.merge(entities[key], change) ?: return@forEach
            entities[key] = winner
            if (winner == change && pendingChanges[key]?.version?.let { it <= change.version } != false) {
                pendingChanges.remove(key)
            }
        }
        page.resets.forEach { reset ->
            requireReset(reset)
            val winner = newerReset(resets[reset.scope], reset) ?: return@forEach
            applyReset(winner)
            if (pendingResets[reset.scope]?.let { isAtLeast(reset, it) } != false) {
                pendingResets.remove(reset.scope)
            }
        }
        cursor = page.cursor
    }

    fun acknowledge(changes: List<SyncEntity<T>>) {
        if (revoked) return
        changes.forEach { acknowledged ->
            requireProfile(acknowledged.profileId)
            val key = acknowledged.key()
            val pending = pendingChanges[key] ?: return@forEach
            if (acknowledged.version >= pending.version) pendingChanges.remove(key)
        }
    }

    fun acknowledgeResets(acknowledged: List<HistoryReset>) {
        if (revoked) return
        acknowledged.forEach { reset ->
            requireReset(reset)
            val pending = pendingResets[reset.scope] ?: return@forEach
            if (isAtLeast(reset, pending)) pendingResets.remove(reset.scope)
        }
    }

    fun markRevoked() {
        revoked = true
        pendingChanges.clear()
        pendingResets.clear()
    }

    fun isRevoked(): Boolean = revoked

    fun current(entityType: SyncEntityType, entityId: String): SyncEntity<T>? =
        entities[SyncEntityKey(profileId, entityType, entityId)]

    fun visibleEntities(): List<SyncEntity<T>> = entities.values
        .filterNot { entity -> entity.isDeleted || isSuppressed(entity) }
        .sortedWith(compareBy<SyncEntity<T>> { it.entityType.name }.thenBy { it.entityId })

    fun queuedChanges(): List<SyncEntity<T>> = if (revoked) {
        emptyList()
    } else {
        pendingChanges.values.filter { it.isDeleted || !isSuppressed(it) }.sortedWith(compareBy<SyncEntity<T>> { it.entityType.name }.thenBy { it.entityId })
    }

    fun queuedResets(): List<HistoryReset> = if (revoked) {
        emptyList()
    } else {
        pendingResets.values.sortedBy { it.scope.name }
    }

    fun cursor(): String? = cursor

    fun snapshot(): SyncQueueSnapshot<T> = SyncQueueSnapshot(
        entities = entities.values.sortedWith(compareBy<SyncEntity<T>> { it.entityType.name }.thenBy { it.entityId }),
        pendingChanges = pendingChanges.values.filter { it.isDeleted || !isSuppressed(it) }.sortedWith(compareBy<SyncEntity<T>> { it.entityType.name }.thenBy { it.entityId }),
        resets = resets.values.sortedBy { it.scope.name },
        pendingResets = pendingResets.values.sortedBy { it.scope.name },
        cursor = cursor,
        revoked = revoked
    )

    fun restore(snapshot: SyncQueueSnapshot<T>) {
        entities.clear()
        pendingChanges.clear()
        resets.clear()
        pendingResets.clear()
        cursor = snapshot.cursor
        revoked = snapshot.revoked

        snapshot.entities.forEach { entity ->
            requireProfile(entity.profileId)
            entities[entity.key()] = entity
        }
        snapshot.resets.forEach { reset ->
            requireReset(reset)
            resets[reset.scope] = reset
        }
        if (!revoked) {
            snapshot.pendingChanges.forEach { change ->
                requireLocalChange(change)
                val key = change.key()
                require(entities[key] == change) { "pending change must match the current entity" }
                pendingChanges[key] = change
            }
            snapshot.pendingResets.forEach { reset ->
                requireLocalReset(reset)
                require(resets[reset.scope] == reset) { "pending reset must match the current reset" }
                pendingResets[reset.scope] = reset
            }
        }
    }

    private fun isSuppressed(entity: SyncEntity<T>): Boolean {
        val reset = when (entity.entityType) {
            SyncEntityType.WATCH_STATE -> resets[HistoryResetScope.WATCH_PROGRESS]
            SyncEntityType.WATCH_HISTORY -> resets[HistoryResetScope.WATCH_HISTORY]
            else -> return false
        }
        val changed = entity.version.changedAtMs
        return SyncConflictResolver.isSuppressedByReset(changed, reset) ||
            SyncConflictResolver.isSuppressedByReset(changed, resets[HistoryResetScope.ALL_PROFILE_HISTORY])
    }

    private fun applyReset(reset: HistoryReset) {
        val current = resets[reset.scope]
        if (newerReset(current, reset) == reset) resets[reset.scope] = reset
    }

    private fun requireLocalChange(change: SyncEntity<T>) {
        require(change.apiVersion == SUNDAY_ROOM_API_V1) { "unsupported sync API version" }
        requireProfile(change.profileId)
        require(change.version.deviceId == deviceId) { "local change belongs to another device" }
    }

    private fun requireLocalReset(reset: HistoryReset) {
        requireReset(reset)
        require(reset.deviceId == deviceId) { "local reset belongs to another device" }
    }

    private fun requireProfile(changeProfileId: String) {
        require(changeProfileId == profileId) { "sync change belongs to another profile" }
    }

    private fun requireReset(reset: HistoryReset) {
        require(reset.profileId == profileId) { "history reset belongs to another profile" }
    }

    private fun SyncEntity<T>.key(): SyncEntityKey = SyncEntityKey(profileId, entityType, entityId)

    private fun newerReset(first: HistoryReset?, second: HistoryReset): HistoryReset? = when {
        first == null -> second
        isAtLeast(first, second) -> first
        else -> second
    }

    private fun isAtLeast(first: HistoryReset, second: HistoryReset): Boolean =
        compareValuesBy(first, second, { it.resetAtMs }, { it.issuedAtMs }, { it.deviceId }) >= 0
}

class DurableOfflineSyncQueue<T>(
    private val profileId: String,
    private val deviceId: String,
    private val storage: SyncQueueStorage<T>
) {
    private val queue = OfflineSyncQueue<T>(profileId, deviceId)

    init {
        storage.load(profileId, deviceId)?.let(queue::restore)
            ?: storage.save(profileId, deviceId, queue.snapshot())
    }

    fun enqueue(change: SyncEntity<T>): Boolean = persist { queue.enqueue(change) }

    fun enqueueReset(reset: HistoryReset): Boolean = persist { queue.enqueueReset(reset) }

    fun applyRemote(page: SyncPage<T>) {
        persist { queue.applyRemote(page) }
    }

    fun acknowledge(changes: List<SyncEntity<T>>) {
        persist { queue.acknowledge(changes) }
    }

    fun acknowledgeResets(resets: List<HistoryReset>) {
        persist { queue.acknowledgeResets(resets) }
    }

    fun markRevoked() {
        persist { queue.markRevoked() }
    }

    fun isRevoked(): Boolean = queue.isRevoked()

    fun current(entityType: SyncEntityType, entityId: String): SyncEntity<T>? =
        queue.current(entityType, entityId)

    fun visibleEntities(): List<SyncEntity<T>> = queue.visibleEntities()

    fun queuedChanges(): List<SyncEntity<T>> = queue.queuedChanges()

    fun queuedResets(): List<HistoryReset> = queue.queuedResets()

    fun cursor(): String? = queue.cursor()

    fun snapshot(): SyncQueueSnapshot<T> = queue.snapshot()

    private inline fun <R> persist(operation: () -> R): R {
        val before = queue.snapshot()
        try {
            val result = operation()
            storage.save(profileId, deviceId, queue.snapshot())
            return result
        } catch (failure: Exception) {
            // A failed revocation write must still block this session.
            if (!queue.isRevoked()) queue.restore(before)
            throw failure
        }
    }
}
