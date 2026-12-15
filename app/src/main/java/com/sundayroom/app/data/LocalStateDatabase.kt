package com.sundayroom.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class LocalStateRecord(
    val entityType: String,
    val entityId: String,
    val payload: String?,
    val changedAtMs: Long,
    val deletedAtMs: Long? = null
) {
    init {
        require(entityType.isNotBlank()) { "entityType must not be blank" }
        require(entityId.isNotBlank()) { "entityId must not be blank" }
        require(payload != null || deletedAtMs != null) {
            "a local state record must have a payload or a deletion timestamp"
        }
        require(changedAtMs >= 0L) { "changedAtMs must not be negative" }
    }
}

interface LocalStateSnapshot {
    fun snapshot(): List<LocalStateRecord>
    fun exportSnapshot(): String
}

private object SyncQueueSql {
    const val META_TABLE = "sync_queue_meta"
    const val ENTITY_TABLE = "sync_queue_entity"
    const val RESET_TABLE = "sync_queue_reset"

    fun createTables(database: SQLiteDatabase) {
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $META_TABLE (
                profile_id TEXT PRIMARY KEY,
                device_id TEXT NOT NULL,
                cursor TEXT,
                revoked INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $ENTITY_TABLE (
                profile_id TEXT NOT NULL,
                entity_type TEXT NOT NULL,
                entity_id TEXT NOT NULL,
                revision INTEGER NOT NULL,
                changed_at_ms INTEGER NOT NULL,
                device_id TEXT NOT NULL,
                payload TEXT,
                deleted_at_ms INTEGER,
                pending INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(profile_id, entity_type, entity_id)
            )
            """.trimIndent()
        )
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $RESET_TABLE (
                profile_id TEXT NOT NULL,
                scope TEXT NOT NULL,
                reset_at_ms INTEGER NOT NULL,
                issued_at_ms INTEGER NOT NULL,
                device_id TEXT NOT NULL,
                pending INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(profile_id, scope)
            )
            """.trimIndent()
        )
    }
}

class LocalStateDatabase(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    override fun onCreate(database: SQLiteDatabase) {
        database.execSQL(
            """
            CREATE TABLE local_state (
                entity_type TEXT NOT NULL,
                entity_id TEXT NOT NULL,
                payload TEXT,
                changed_at_ms INTEGER NOT NULL,
                deleted_at_ms INTEGER,
                PRIMARY KEY(entity_type, entity_id)
            )
            """.trimIndent()
        )
        database.execSQL(
            "CREATE INDEX local_state_changed_at ON local_state(changed_at_ms)"
        )
        SyncQueueSql.createTables(database)
    }

    override fun onUpgrade(database: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS local_state_changed_at ON local_state(changed_at_ms)"
            )
        }
        if (oldVersion < 3) {
            SyncQueueSql.createTables(database)
        }
    }

    companion object {
        private const val DATABASE_NAME = "sunday_room_local.db"
        private const val DATABASE_VERSION = 3
    }
}

class SqliteStringRepository(
    private val database: LocalStateDatabase,
    private val entityType: String
) : LocalFirstRepository<String>, LocalStateSnapshot {
    init {
        require(entityType.isNotBlank()) { "entityType must not be blank" }
    }

    override fun get(entityId: String): String? {
        if (entityId.isBlank()) return null
        val cursor = database.readableDatabase.query(
            TABLE_NAME,
            arrayOf(COLUMN_PAYLOAD, COLUMN_DELETED_AT),
            "$COLUMN_ENTITY_TYPE = ? AND $COLUMN_ENTITY_ID = ?",
            arrayOf(entityType, entityId),
            null,
            null,
            null
        )
        return try {
            if (!cursor.moveToFirst() || !cursor.isNull(1)) null else cursor.getString(0)
        } finally {
            cursor.close()
        }
    }

    override fun put(entityId: String, value: String, changedAtMs: Long) {
        require(entityId.isNotBlank()) { "entityId must not be blank" }
        require(changedAtMs >= 0L) { "changedAtMs must not be negative" }
        database.writableDatabase.insertWithOnConflict(
            TABLE_NAME,
            null,
            ContentValues().apply {
                put(COLUMN_ENTITY_TYPE, entityType)
                put(COLUMN_ENTITY_ID, entityId)
                put(COLUMN_PAYLOAD, value)
                put(COLUMN_CHANGED_AT, changedAtMs)
                putNull(COLUMN_DELETED_AT)
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    override fun delete(entityId: String, deletedAtMs: Long) {
        require(entityId.isNotBlank()) { "entityId must not be blank" }
        require(deletedAtMs >= 0L) { "deletedAtMs must not be negative" }
        database.writableDatabase.insertWithOnConflict(
            TABLE_NAME,
            null,
            ContentValues().apply {
                put(COLUMN_ENTITY_TYPE, entityType)
                put(COLUMN_ENTITY_ID, entityId)
                putNull(COLUMN_PAYLOAD)
                put(COLUMN_CHANGED_AT, deletedAtMs)
                put(COLUMN_DELETED_AT, deletedAtMs)
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    override fun snapshot(): List<LocalStateRecord> {
        val cursor = database.readableDatabase.query(
            TABLE_NAME,
            arrayOf(COLUMN_ENTITY_ID, COLUMN_PAYLOAD, COLUMN_CHANGED_AT, COLUMN_DELETED_AT),
            "$COLUMN_ENTITY_TYPE = ?",
            arrayOf(entityType),
            null,
            null,
            "$COLUMN_ENTITY_ID ASC"
        )
        return try {
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        LocalStateRecord(
                            entityType = entityType,
                            entityId = cursor.getString(0),
                            payload = cursor.getStringOrNull(1),
                            changedAtMs = cursor.getLong(2),
                            deletedAtMs = cursor.getLongOrNull(3)
                        )
                    )
                }
            }
        } finally {
            cursor.close()
        }
    }

    override fun exportSnapshot(): String = LocalStateSnapshotCodec.encode(snapshot())

    private fun android.database.Cursor.getStringOrNull(index: Int): String? =
        if (isNull(index)) null else getString(index)

    private fun android.database.Cursor.getLongOrNull(index: Int): Long? =
        if (isNull(index)) null else getLong(index)

    private companion object {
        const val TABLE_NAME = "local_state"
        const val COLUMN_ENTITY_TYPE = "entity_type"
        const val COLUMN_ENTITY_ID = "entity_id"
        const val COLUMN_PAYLOAD = "payload"
        const val COLUMN_CHANGED_AT = "changed_at_ms"
        const val COLUMN_DELETED_AT = "deleted_at_ms"
    }
}

class SqliteSyncQueueStorage<T>(
    private val database: LocalStateDatabase,
    private val payloadCodec: SyncPayloadCodec<T>
) : SyncQueueStorage<T> {
    override fun load(profileId: String, deviceId: String): SyncQueueSnapshot<T>? {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(deviceId.isNotBlank()) { "deviceId must not be blank" }

        val metadata = database.readableDatabase.query(
            SyncQueueSql.META_TABLE,
            arrayOf(COLUMN_DEVICE_ID, COLUMN_CURSOR, COLUMN_REVOKED),
            "$COLUMN_PROFILE_ID = ?",
            arrayOf(profileId),
            null,
            null,
            null
        )
        val storedMetadata = try {
            if (!metadata.moveToFirst()) return null
            Triple(metadata.getString(0), metadata.getStringOrNull(1), metadata.getInt(2) != 0)
        } finally {
            metadata.close()
        }
        require(storedMetadata.first == deviceId) { "sync queue belongs to another device" }

        val entities = mutableListOf<SyncEntity<T>>()
        val pendingChanges = mutableListOf<SyncEntity<T>>()
        val entityCursor = database.readableDatabase.query(
            SyncQueueSql.ENTITY_TABLE,
            arrayOf(
                COLUMN_ENTITY_TYPE,
                COLUMN_ENTITY_ID,
                COLUMN_REVISION,
                COLUMN_CHANGED_AT,
                COLUMN_DEVICE_ID,
                COLUMN_PAYLOAD,
                COLUMN_DELETED_AT,
                COLUMN_PENDING
            ),
            "$COLUMN_PROFILE_ID = ?",
            arrayOf(profileId),
            null,
            null,
            "$COLUMN_ENTITY_TYPE ASC, $COLUMN_ENTITY_ID ASC"
        )
        try {
            while (entityCursor.moveToNext()) {
                val entityType = runCatching {
                    SyncEntityType.valueOf(entityCursor.getString(0))
                }.getOrNull() ?: continue
                val payload = entityCursor.getStringOrNull(5)
                val entity = runCatching {
                    SyncEntity(
                        entityType = entityType,
                        entityId = entityCursor.getString(1),
                        profileId = profileId,
                        version = SyncVersion(
                            revision = entityCursor.getLong(2),
                            changedAtMs = entityCursor.getLong(3),
                            deviceId = entityCursor.getString(4)
                        ),
                        payload = payload?.let {
                            payloadCodec.decode(SyncPayloadSafety.requireSafe(it))
                        },
                        deletedAtMs = entityCursor.getLongOrNull(6)
                    )
                }.getOrNull() ?: continue
                entities += entity
                if (!storedMetadata.third && entityCursor.getInt(7) != 0) {
                    pendingChanges += entity
                }
            }
        } finally {
            entityCursor.close()
        }

        val resets = mutableListOf<HistoryReset>()
        val pendingResets = mutableListOf<HistoryReset>()
        val resetCursor = database.readableDatabase.query(
            SyncQueueSql.RESET_TABLE,
            arrayOf(COLUMN_SCOPE, COLUMN_RESET_AT, COLUMN_ISSUED_AT, COLUMN_DEVICE_ID, COLUMN_PENDING),
            "$COLUMN_PROFILE_ID = ?",
            arrayOf(profileId),
            null,
            null,
            "$COLUMN_SCOPE ASC"
        )
        try {
            while (resetCursor.moveToNext()) {
                val scope = runCatching {
                    HistoryResetScope.valueOf(resetCursor.getString(0))
                }.getOrNull() ?: continue
                val reset = runCatching {
                    HistoryReset(
                        profileId = profileId,
                        scope = scope,
                        resetAtMs = resetCursor.getLong(1),
                        issuedAtMs = resetCursor.getLong(2),
                        deviceId = resetCursor.getString(3)
                    )
                }.getOrNull() ?: continue
                resets += reset
                if (!storedMetadata.third && resetCursor.getInt(4) != 0) {
                    pendingResets += reset
                }
            }
        } finally {
            resetCursor.close()
        }

        return SyncQueueSnapshot(
            entities = entities,
            pendingChanges = pendingChanges,
            resets = resets,
            pendingResets = pendingResets,
            cursor = storedMetadata.second,
            revoked = storedMetadata.third
        )
    }

    override fun save(profileId: String, deviceId: String, snapshot: SyncQueueSnapshot<T>) {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(deviceId.isNotBlank()) { "deviceId must not be blank" }
        val pendingEntityKeys = if (snapshot.revoked) {
            emptySet()
        } else {
            snapshot.pendingChanges.mapTo(mutableSetOf()) { it.key() }
        }
        val pendingResetScopes = if (snapshot.revoked) {
            emptySet()
        } else {
            snapshot.pendingResets.mapTo(mutableSetOf()) { it.scope }
        }

        val writableDatabase = database.writableDatabase
        writableDatabase.beginTransaction()
        try {
            writableDatabase.insertWithOnConflict(
                SyncQueueSql.META_TABLE,
                null,
                ContentValues().apply {
                    put(COLUMN_PROFILE_ID, profileId)
                    put(COLUMN_DEVICE_ID, deviceId)
                    if (snapshot.cursor == null) putNull(COLUMN_CURSOR) else put(COLUMN_CURSOR, snapshot.cursor)
                    put(COLUMN_REVOKED, if (snapshot.revoked) 1 else 0)
                },
                SQLiteDatabase.CONFLICT_REPLACE
            )
            writableDatabase.delete(
                SyncQueueSql.ENTITY_TABLE,
                "$COLUMN_PROFILE_ID = ?",
                arrayOf(profileId)
            )
            snapshot.entities.forEach { entity ->
                require(entity.profileId == profileId) { "sync entity belongs to another profile" }
                require(entity.apiVersion == SUNDAY_ROOM_API_V1) { "unsupported sync API version" }
                writableDatabase.insertWithOnConflict(
                    SyncQueueSql.ENTITY_TABLE,
                    null,
                    ContentValues().apply {
                        put(COLUMN_PROFILE_ID, profileId)
                        put(COLUMN_ENTITY_TYPE, entity.entityType.name)
                        put(COLUMN_ENTITY_ID, entity.entityId)
                        put(COLUMN_REVISION, entity.version.revision)
                        put(COLUMN_CHANGED_AT, entity.version.changedAtMs)
                        put(COLUMN_DEVICE_ID, entity.version.deviceId)
                        if (entity.payload == null) {
                            putNull(COLUMN_PAYLOAD)
                        } else {
                             put(COLUMN_PAYLOAD, SyncPayloadSafety.requireSafe(payloadCodec.encode(entity.payload)))
                        }
                        if (entity.deletedAtMs == null) {
                            putNull(COLUMN_DELETED_AT)
                        } else {
                            put(COLUMN_DELETED_AT, entity.deletedAtMs)
                        }
                        put(COLUMN_PENDING, if (entity.key() in pendingEntityKeys) 1 else 0)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            writableDatabase.delete(
                SyncQueueSql.RESET_TABLE,
                "$COLUMN_PROFILE_ID = ?",
                arrayOf(profileId)
            )
            snapshot.resets.forEach { reset ->
                require(reset.profileId == profileId) { "history reset belongs to another profile" }
                writableDatabase.insertWithOnConflict(
                    SyncQueueSql.RESET_TABLE,
                    null,
                    ContentValues().apply {
                        put(COLUMN_PROFILE_ID, profileId)
                        put(COLUMN_SCOPE, reset.scope.name)
                        put(COLUMN_RESET_AT, reset.resetAtMs)
                        put(COLUMN_ISSUED_AT, reset.issuedAtMs)
                        put(COLUMN_DEVICE_ID, reset.deviceId)
                        put(COLUMN_PENDING, if (reset.scope in pendingResetScopes) 1 else 0)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    private fun SyncEntity<T>.key(): SyncEntityKey =
        SyncEntityKey(profileId, entityType, entityId)

    private fun android.database.Cursor.getStringOrNull(index: Int): String? =
        if (isNull(index)) null else getString(index)

    private fun android.database.Cursor.getLongOrNull(index: Int): Long? =
        if (isNull(index)) null else getLong(index)

    private companion object {
        const val COLUMN_PROFILE_ID = "profile_id"
        const val COLUMN_DEVICE_ID = "device_id"
        const val COLUMN_CURSOR = "cursor"
        const val COLUMN_REVOKED = "revoked"
        const val COLUMN_ENTITY_TYPE = "entity_type"
        const val COLUMN_ENTITY_ID = "entity_id"
        const val COLUMN_REVISION = "revision"
        const val COLUMN_CHANGED_AT = "changed_at_ms"
        const val COLUMN_PAYLOAD = "payload"
        const val COLUMN_DELETED_AT = "deleted_at_ms"
        const val COLUMN_PENDING = "pending"
        const val COLUMN_SCOPE = "scope"
        const val COLUMN_RESET_AT = "reset_at_ms"
        const val COLUMN_ISSUED_AT = "issued_at_ms"
    }
}

object LocalStateSnapshotCodec {
    private const val VERSION = "sundayroom-local-state-v1"

    fun encode(records: List<LocalStateRecord>): String = buildString {
        appendLine(VERSION)
        records.sortedWith(compareBy<LocalStateRecord> { it.entityType }.thenBy { it.entityId }).forEach { record ->
            append(record.entityType.safeField())
            append('\t')
            append(record.entityId.safeField())
            append('\t')
            append(record.changedAtMs)
            append('\t')
            append(record.deletedAtMs ?: "")
            append('\t')
            append(record.payload?.toByteArray(Charsets.UTF_8)?.toHex().orEmpty())
            appendLine()
        }
    }

    fun decode(text: String): List<LocalStateRecord> {
        if (text.lineSequence().firstOrNull() != VERSION) return emptyList()
        return text.lineSequence()
            .drop(1)
            .mapNotNull { line ->
                val fields = line.split('\t', limit = 5)
                if (fields.size != 5 || fields[0].isBlank() || fields[1].isBlank()) return@mapNotNull null
                val changedAt = fields[2].toLongOrNull() ?: return@mapNotNull null
                val deletedAt = if (fields[3].isBlank()) {
                    null
                } else {
                    fields[3].toLongOrNull() ?: return@mapNotNull null
                }
                val payload = if (fields[4].isBlank()) {
                    if (deletedAt == null) "" else null
                } else {
                    fields[4].fromHex()?.toString(Charsets.UTF_8) ?: return@mapNotNull null
                }
                runCatching {
                    LocalStateRecord(fields[0], fields[1], payload, changedAt, deletedAt)
                }.getOrNull()
            }
            .toList()
    }

    private fun String.safeField(): String = replace('\t', ' ').replace('\n', ' ')

    private fun ByteArray.toHex(): String = joinToString("") { byte ->
        "%02x".format(byte.toInt() and 0xff)
    }

    private fun String.fromHex(): ByteArray? {
        if (length % 2 != 0 || any { it !in "0123456789abcdefABCDEF" }) return null
        return runCatching {
            ByteArray(length / 2) { index ->
                substring(index * 2, index * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }
}
