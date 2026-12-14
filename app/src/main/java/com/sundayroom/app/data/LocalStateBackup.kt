package com.sundayroom.app.data

object LocalWatchStateBackupCodec {
    private const val ENTITY_TYPE = "watch_state"
    private const val ENTITY_ID = "media"

    fun encode(
        states: Map<String, MediaWatchState>,
        changedAtMs: Long = System.currentTimeMillis()
    ): String = LocalStateSnapshotCodec.encode(
        listOf(
            LocalStateRecord(
                entityType = ENTITY_TYPE,
                entityId = ENTITY_ID,
                payload = WatchStateCodec.encode(states),
                changedAtMs = changedAtMs
            )
        )
    )

    fun decode(text: String): Map<String, MediaWatchState> {
        val records = LocalStateSnapshotCodec.decode(text)
        require(records.size == 1) { "backup must contain exactly one watch-state record" }
        val record = records.single()
        require(record.entityType == ENTITY_TYPE && record.entityId == ENTITY_ID) {
            "backup contains an unsupported local-state record"
        }
        require(record.deletedAtMs == null) { "watch-state backup cannot be a deletion tombstone" }
        val payload = record.payload ?: throw IllegalArgumentException("watch-state backup has no payload")
        require(!payload.contains("://")) { "watch-state backup cannot contain URLs" }
        val lines = payload.lineSequence().filter { it.isNotBlank() }.count()
        val states = WatchStateCodec.decode(payload)
        require(lines == states.size) { "watch-state backup contains malformed rows" }
        return states
    }
}
