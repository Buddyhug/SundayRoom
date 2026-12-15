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

data class LocalMetadataBackupRecord(
    val entityType: String,
    val entityId: String,
    val payload: String,
    val changedAtMs: Long
)

object LocalMetadataBackupCodec {
    private const val VERSION = "sundayroom-local-metadata-v1"
    private const val WATCH_STATE_TYPE = "watch_state"
    private const val WATCH_STATE_ID = "media"
    private const val PREFERENCES_TYPE = "user_preferences"
    private val allowedPreferenceIds = setOf(
        "theme",
        "resize_mode",
        "exclude_adult_channels",
        "preferred_audio_language",
        "preferred_caption_language",
        "buffer_profile",
        "sleeper_league_id",
        "sleeper_roster_id"
    )

    fun encode(records: List<LocalStateRecord>): String {
        val safeRecords = records
            .filter(::isAllowed)
            .filter { record -> record.payload?.contains("://") != true }
            .associateBy { it.entityType to it.entityId }
            .values
            .sortedWith(compareBy<LocalStateRecord> { it.entityType }.thenBy { it.entityId })
        return buildString {
            appendLine(VERSION)
            append(LocalStateSnapshotCodec.encode(safeRecords))
        }
    }

    fun decode(text: String): List<LocalMetadataBackupRecord> {
        require(text.lineSequence().firstOrNull() == VERSION) {
            "unsupported local metadata backup"
        }
        val snapshotText = text.lineSequence().drop(1).joinToString("\n")
        val snapshotLines = snapshotText.lineSequence().drop(1).filter { it.isNotBlank() }.toList()
        val records = LocalStateSnapshotCodec.decode(snapshotText)
        require(records.size == snapshotLines.size) { "local metadata backup contains malformed rows" }
        require(records.all(::isAllowed)) { "local metadata backup contains unsupported state" }
        require(records.all { it.payload?.contains("://") != true }) {
            "local metadata backup cannot contain URLs"
        }
        return records.map { record ->
            LocalMetadataBackupRecord(
                entityType = record.entityType,
                entityId = record.entityId,
                payload = record.payload ?: throw IllegalArgumentException("metadata record has no payload"),
                changedAtMs = record.changedAtMs
            )
        }
    }

    private fun isAllowed(record: LocalStateRecord): Boolean = when (record.entityType) {
        WATCH_STATE_TYPE -> record.entityId == WATCH_STATE_ID && record.deletedAtMs == null
        PREFERENCES_TYPE -> record.entityId in allowedPreferenceIds && record.deletedAtMs == null
        else -> false
    }
}
