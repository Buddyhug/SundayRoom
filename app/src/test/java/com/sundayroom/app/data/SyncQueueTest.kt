package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncQueueTest {
    @Test
    fun localChangesQueueUntilAcknowledgedAndCursorAdvancesOnPull() {
        val queue = OfflineSyncQueue<MediaWatchState>("profile-1", "shield")
        val change = watchChange("movie-1", 1L, 100L, "shield", 2_000L)

        assertTrue(queue.enqueue(change))
        assertEquals(listOf(change), queue.queuedChanges())

        queue.applyRemote(SyncPage(cursor = "cursor-1", changes = emptyList()))

        assertEquals("cursor-1", queue.cursor())
        assertEquals(listOf(change), queue.queuedChanges())
        queue.acknowledge(listOf(change))
        assertTrue(queue.queuedChanges().isEmpty())
    }

    @Test
    fun newerRemoteChangeWinsAndRemovesStalePendingWrite() {
        val queue = OfflineSyncQueue<MediaWatchState>("profile-1", "shield")
        val local = watchChange("movie-1", 1L, 100L, "shield", 2_000L)
        val remote = watchChange("movie-1", 2L, 200L, "phone", 4_000L)

        assertTrue(queue.enqueue(local))
        queue.applyRemote(SyncPage(cursor = "cursor-2", changes = listOf(remote)))

        assertEquals(remote, queue.current(SyncEntityType.WATCH_STATE, "movie-1"))
        assertTrue(queue.queuedChanges().isEmpty())
    }

    @Test
    fun tombstoneAndResetSuppressOldDataWithoutResurrectingIt() {
        val queue = OfflineSyncQueue<MediaWatchState>("profile-1", "shield")
        val live = watchChange("movie-1", 1L, 100L, "shield", 2_000L)
        val deleted = live.copy(
            version = SyncVersion(2L, 200L, "phone"),
            payload = null,
            deletedAtMs = 200L
        )
        val reset = HistoryReset(
            profileId = "profile-1",
            scope = HistoryResetScope.WATCH_PROGRESS,
            resetAtMs = 250L,
            issuedAtMs = 260L,
            deviceId = "phone"
        )

        queue.applyRemote(SyncPage(cursor = "cursor-3", changes = listOf(live, deleted), resets = listOf(reset)))

        assertEquals(deleted, queue.current(SyncEntityType.WATCH_STATE, "movie-1"))
        assertTrue(queue.visibleEntities().isEmpty())
        assertNull(queue.current(SyncEntityType.WATCH_STATE, "missing"))
    }

    @Test
    fun revokedQueueBlocksNewWritesAndDoesNotExposePendingChanges() {
        val queue = OfflineSyncQueue<MediaWatchState>("profile-1", "shield")
        val change = watchChange("movie-1", 1L, 100L, "shield", 2_000L)

        assertTrue(queue.enqueue(change))
        queue.markRevoked()

        assertTrue(queue.isRevoked())
        assertFalse(queue.enqueue(watchChange("movie-2", 2L, 200L, "shield", 3_000L)))
        assertTrue(queue.queuedChanges().isEmpty())
    }

    @Test
    fun durableQueueRestoresPendingChangesAndCursorAfterRestart() {
        val storage = MemorySyncQueueStorage<MediaWatchState>()
        val first = DurableOfflineSyncQueue("profile-1", "shield", storage)
        val change = watchChange("movie-1", 1L, 100L, "shield", 2_000L)

        assertTrue(first.enqueue(change))
        first.applyRemote(SyncPage(cursor = "cursor-1", changes = emptyList()))

        val restarted = DurableOfflineSyncQueue("profile-1", "shield", storage)

        assertEquals("cursor-1", restarted.cursor())
        assertEquals(listOf(change), restarted.queuedChanges())
        assertEquals(change, restarted.current(SyncEntityType.WATCH_STATE, "movie-1"))
    }

    @Test
    fun durableQueuePersistsRevocationAndRemovesQueuedWrites() {
        val storage = MemorySyncQueueStorage<MediaWatchState>()
        val first = DurableOfflineSyncQueue("profile-1", "shield", storage)
        assertTrue(first.enqueue(watchChange("movie-1", 1L, 100L, "shield", 2_000L)))

        first.markRevoked()
        val restarted = DurableOfflineSyncQueue("profile-1", "shield", storage)

        assertTrue(restarted.isRevoked())
        assertTrue(restarted.queuedChanges().isEmpty())
        assertTrue(storage.snapshot?.pendingChanges.orEmpty().isEmpty())
        assertFalse(restarted.enqueue(watchChange("movie-2", 2L, 200L, "shield", 3_000L)))
    }

    @Test fun globalResetBeatsOlderSpecificResetAndKeepsFavorites() {
        val queue = OfflineSyncQueue<MediaWatchState>("profile-1", "shield")
        val watch = watchChange("movie", 1L, 120L, "shield", 20L)
        val favorite = watch.copy(entityType = SyncEntityType.FAVORITE)
        queue.enqueue(watch)
        queue.enqueue(favorite)
        val reset = HistoryReset("profile-1", HistoryResetScope.WATCH_PROGRESS, 100L, 100L, "shield")
        queue.enqueueReset(reset)
        queue.enqueueReset(reset.copy(scope = HistoryResetScope.ALL_PROFILE_HISTORY, resetAtMs = 150L, issuedAtMs = 150L))
        assertEquals(listOf(favorite), queue.visibleEntities())
        assertEquals(listOf(favorite), queue.queuedChanges())
        assertFalse(queue.enqueue(watch))
        assertTrue(queue.enqueue(watchChange("movie", 2L, 151L, "shield", 30L)))
    }

    @Test fun deletionAloneHidesAnItemButStillSyncs() {
        val queue = OfflineSyncQueue<MediaWatchState>("profile-1", "shield")
        val deleted = watchChange("movie", 2L, 140L, "shield", 0L).copy(payload = null, deletedAtMs = 140L)
        queue.enqueue(deleted)
        assertTrue(queue.visibleEntities().isEmpty())
        assertEquals(listOf(deleted), queue.queuedChanges())
    }

    @Test fun failedSaveRestoresCursorAndPendingWritesButRevocationFailsClosed() {
        val storage = MemorySyncQueueStorage<MediaWatchState>()
        val q = DurableOfflineSyncQueue("profile-1", "shield", storage)
        val item = watchChange("movie", 1L, 120L, "shield", 20L)
        q.enqueue(item)
        storage.fail = true
        assertTrue(runCatching { q.applyRemote(SyncPage(cursor = "2", changes = listOf(item))) }.isFailure)
        assertNull(q.cursor())
        assertEquals(listOf(item), q.queuedChanges())
        assertTrue(runCatching { q.markRevoked() }.isFailure)
        assertTrue(q.isRevoked())
    }

    private fun watchChange(
        entityId: String,
        revision: Long,
        changedAtMs: Long,
        deviceId: String,
        positionMs: Long
    ): SyncEntity<MediaWatchState> = SyncEntity(
        entityType = SyncEntityType.WATCH_STATE,
        entityId = entityId,
        profileId = "profile-1",
        version = SyncVersion(revision, changedAtMs, deviceId),
        payload = MediaWatchState(positionMs = positionMs)
    )

    private class MemorySyncQueueStorage<T> : SyncQueueStorage<T> {
        var fail = false
        var snapshot: SyncQueueSnapshot<T>? = null

        override fun load(profileId: String, deviceId: String): SyncQueueSnapshot<T>? = snapshot

        override fun save(profileId: String, deviceId: String, snapshot: SyncQueueSnapshot<T>) {
            check(!fail)
            this.snapshot = snapshot
        }
    }
}
