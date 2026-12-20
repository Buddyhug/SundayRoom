package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UserStateSyncCoordinatorTest {
    @Test
    fun synchronizeUploadsLocalWatchProgressAndReturnsServerState() {
        val storage = MemoryStorage()
        val queue = DurableOfflineSyncQueue("profile-1", "shield", storage)
        val transport = RecordingTransport()
        val coordinator = UserStateSyncCoordinator(
            profileId = "profile-1",
            deviceId = "shield",
            queue = queue,
            transport = transport,
            nowMs = { 100L }
        )

        val result = coordinator.synchronize(
            UserStateSyncSnapshot(
                watchStates = mapOf(StableContentId("movie-1") to MediaWatchState(50L, 100L, false))
            )
        )

        assertEquals(1, result.enqueuedChanges)
        assertEquals(1, result.cycle.uploadedChanges)
        assertEquals(1, result.cycle.acknowledgedChanges)
        assertEquals(1, transport.pushedChanges.size)
        assertEquals(MediaWatchState(50L, 100L, false), result.snapshot.watchStates[StableContentId("movie-1")])
        assertTrue(queue.queuedChanges().isEmpty())
    }

    @Test
    fun configurableMergeUploadsStableFavoritesWithoutChangingDefaultBehavior() {
        val storage = MemoryStorage()
        val queue = DurableOfflineSyncQueue("profile-1", "shield", storage)
        val transport = RecordingTransport()
        val coordinator = UserStateSyncCoordinator(
            profileId = "profile-1",
            deviceId = "shield",
            queue = queue,
            transport = transport,
            mergeLocalSnapshot = { previous, local ->
                previous.copy(
                    favorites = local.favorites,
                    watchStates = local.watchStates
                )
            },
            nowMs = { 100L }
        )

        coordinator.synchronize(
            UserStateSyncSnapshot(favorites = setOf(StableContentId("sr1:channel:m3u:news")))
        )

        assertEquals(1, transport.pushedChanges.size)
        assertEquals(SyncEntityType.FAVORITE, transport.pushedChanges.single().entityType)
        assertEquals("favorite:sr1:channel:m3u:news", transport.pushedChanges.single().entityId)
    }

    @Test
    fun offlineSyncKeepsLocalChangeQueued() {
        val storage = MemoryStorage()
        val queue = DurableOfflineSyncQueue("profile-1", "shield", storage)
        val coordinator = UserStateSyncCoordinator(
            profileId = "profile-1",
            deviceId = "shield",
            queue = queue,
            transport = object : SyncTransport<String> {
                override fun pull(profileId: String, cursor: String?): SyncPage<String> =
                    throw SyncTransportException("offline")

                override fun push(
                    profileId: String,
                    changes: List<SyncEntity<String>>,
                    resets: List<HistoryReset>
                ): SyncPushResult<String> = error("push should not run")
            },
            nowMs = { 100L }
        )

        try {
            coordinator.synchronize(
                UserStateSyncSnapshot(
                    watchStates = mapOf(StableContentId("movie-1") to MediaWatchState(50L, 100L, false))
                )
            )
            error("expected offline failure")
        } catch (_: SyncTransportException) {
            assertEquals(1, queue.queuedChanges().size)
            assertEquals(1, storage.snapshot?.pendingChanges?.size)
        }
    }

    @Test
    fun revokedProfileDoesNotContactTransport() {
        val storage = MemoryStorage()
        val queue = DurableOfflineSyncQueue("profile-1", "shield", storage)
        queue.markRevoked()
        val transport = RecordingTransport()

        val result = UserStateSyncCoordinator(
            profileId = "profile-1",
            deviceId = "shield",
            queue = queue,
            transport = transport
        ).synchronize(UserStateSyncSnapshot())

        assertTrue(result.cycle.skippedBecauseRevoked)
        assertEquals(0, transport.pullCount)
        assertEquals(0, transport.pushCount)
    }

    private class MemoryStorage : SyncQueueStorage<String> {
        var snapshot: SyncQueueSnapshot<String>? = null

        override fun load(profileId: String, deviceId: String): SyncQueueSnapshot<String>? = snapshot

        override fun save(profileId: String, deviceId: String, snapshot: SyncQueueSnapshot<String>) {
            this.snapshot = snapshot
        }
    }

    private class RecordingTransport : SyncTransport<String> {
        var pullCount = 0
        var pushCount = 0
        var pushedChanges = emptyList<SyncEntity<String>>()

        override fun pull(profileId: String, cursor: String?): SyncPage<String> {
            pullCount += 1
            return SyncPage(cursor = "cursor-1", changes = emptyList())
        }

        override fun push(
            profileId: String,
            changes: List<SyncEntity<String>>,
            resets: List<HistoryReset>
        ): SyncPushResult<String> {
            pushCount += 1
            pushedChanges = changes
            return SyncPushResult(acknowledgedChanges = changes)
        }
    }
}
