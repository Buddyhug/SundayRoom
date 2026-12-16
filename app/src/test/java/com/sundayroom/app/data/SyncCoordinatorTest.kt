package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncCoordinatorTest {
    @Test
    fun retryingTransportRetriesOnlyRetryableFailures() {
        var pullAttempts = 0
        val delays = mutableListOf<Long>()
        val delegate = object : SyncTransport<String> {
            override fun pull(profileId: String, cursor: String?): SyncPage<String> {
                pullAttempts += 1
                if (pullAttempts < 3) throw SyncTransportException("temporary", retryable = true)
                return SyncPage(cursor = "cursor-1", changes = emptyList())
            }

            override fun push(
                profileId: String,
                changes: List<SyncEntity<String>>,
                resets: List<HistoryReset>
            ): SyncPushResult<String> = SyncPushResult()
        }

        val result = RetryingSyncTransport(
            delegate = delegate,
            maxAttempts = 3,
            retryDelayMs = 10L,
            sleeper = delays::add
        ).pull("profile-1", null)

        assertEquals("cursor-1", result.cursor)
        assertEquals(3, pullAttempts)
        assertEquals(listOf(10L, 20L), delays)
    }

    @Test
    fun nonRetryableFailureDoesNotRepeat() {
        var pullAttempts = 0
        val delegate = object : SyncTransport<String> {
            override fun pull(profileId: String, cursor: String?): SyncPage<String> {
                pullAttempts += 1
                throw SyncTransportException("revoked", retryable = false)
            }

            override fun push(
                profileId: String,
                changes: List<SyncEntity<String>>,
                resets: List<HistoryReset>
            ): SyncPushResult<String> = SyncPushResult()
        }

        var failed = false
        try {
            RetryingSyncTransport(delegate, maxAttempts = 3).pull("profile-1", null)
        } catch (_: SyncTransportException) {
            failed = true
            assertEquals(1, pullAttempts)
        }
        assertTrue(failed)
    }

    @Test
    fun coordinatorPullsBeforePushingAndPersistsAcknowledgements() {
        val storage = MemorySyncQueueStorage<String>()
        val queue = DurableOfflineSyncQueue("profile-1", "shield", storage)
        val change = SyncEntity(
            entityType = SyncEntityType.FAVORITE,
            entityId = "movie-1",
            profileId = "profile-1",
            version = SyncVersion(1L, 100L, "shield"),
            payload = "favorite"
        )
        val reset = HistoryReset(
            profileId = "profile-1",
            scope = HistoryResetScope.WATCH_HISTORY,
            resetAtMs = 200L,
            issuedAtMs = 210L,
            deviceId = "shield"
        )
        assertTrue(queue.enqueue(change))
        assertTrue(queue.enqueueReset(reset))

        val callOrder = mutableListOf<String>()
        val transport = object : SyncTransport<String> {
            override fun pull(profileId: String, cursor: String?): SyncPage<String> {
                callOrder += "pull"
                assertEquals(null, cursor)
                return SyncPage(cursor = "cursor-1", changes = emptyList())
            }

            override fun push(
                profileId: String,
                changes: List<SyncEntity<String>>,
                resets: List<HistoryReset>
            ): SyncPushResult<String> {
                callOrder += "push"
                assertEquals(listOf(change), changes)
                assertEquals(listOf(reset), resets)
                return SyncPushResult(
                    acknowledgedChanges = changes,
                    acknowledgedResets = resets,
                    serverPage = SyncPage(cursor = "cursor-2", changes = emptyList())
                )
            }
        }

        val result = SyncQueueCoordinator("profile-1", queue, transport).synchronize()

        assertEquals(listOf("pull", "push"), callOrder)
        assertEquals(1, result.uploadedChanges)
        assertEquals(1, result.uploadedResets)
        assertEquals(1, result.acknowledgedChanges)
        assertEquals(1, result.acknowledgedResets)
        assertEquals("cursor-2", result.cursor)
        assertTrue(queue.queuedChanges().isEmpty())
        assertTrue(queue.queuedResets().isEmpty())
    }

    @Test
    fun coordinatorSkipsRevokedQueueWithoutCallingTransport() {
        val storage = MemorySyncQueueStorage<String>()
        val queue = DurableOfflineSyncQueue("profile-1", "shield", storage)
        queue.markRevoked()
        var calls = 0
        val transport = object : SyncTransport<String> {
            override fun pull(profileId: String, cursor: String?): SyncPage<String> {
                calls += 1
                return SyncPage(cursor = null, changes = emptyList())
            }

            override fun push(
                profileId: String,
                changes: List<SyncEntity<String>>,
                resets: List<HistoryReset>
            ): SyncPushResult<String> {
                calls += 1
                return SyncPushResult()
            }
        }

        val result = SyncQueueCoordinator("profile-1", queue, transport).synchronize()

        assertTrue(result.skippedBecauseRevoked)
        assertEquals(0, calls)
        assertFalse(queue.queuedChanges().isNotEmpty())
    }

    @Test
    fun failedPushLeavesLocalChangeQueuedAfterPull() {
        val storage = MemorySyncQueueStorage<String>()
        val queue = DurableOfflineSyncQueue("profile-1", "shield", storage)
        val change = SyncEntity(
            entityType = SyncEntityType.FAVORITE,
            entityId = "movie-1",
            profileId = "profile-1",
            version = SyncVersion(1L, 100L, "shield"),
            payload = "favorite"
        )
        assertTrue(queue.enqueue(change))
        val transport = object : SyncTransport<String> {
            override fun pull(profileId: String, cursor: String?): SyncPage<String> =
                SyncPage(cursor = "cursor-1", changes = emptyList())

            override fun push(
                profileId: String,
                changes: List<SyncEntity<String>>,
                resets: List<HistoryReset>
            ): SyncPushResult<String> = throw SyncTransportException("offline", retryable = true)
        }

        var failed = false
        try {
            SyncQueueCoordinator("profile-1", queue, transport).synchronize()
        } catch (_: SyncTransportException) {
            failed = true
        }

        assertTrue(failed)
        assertEquals("cursor-1", queue.cursor())
        assertEquals(listOf(change), queue.queuedChanges())
    }

    @Test
    fun authenticatedTransportUsesEphemeralTokenCopy() {
        var requestToken: CharArray? = null
        val endpoint = object : AuthenticatedSyncEndpoint<String> {
            override fun pull(profileId: String, cursor: String?, accessToken: CharArray): SyncPage<String> {
                requestToken = accessToken
                assertEquals("abc", accessToken.concatToString())
                return SyncPage(cursor = "cursor-1", changes = emptyList())
            }

            override fun push(
                profileId: String,
                changes: List<SyncEntity<String>>,
                resets: List<HistoryReset>,
                accessToken: CharArray
            ): SyncPushResult<String> = SyncPushResult()
        }
        val provider = object : SyncAccessTokenProvider {
            override fun <T> withAccessToken(block: (CharArray) -> T): T? =
                block("abc".toCharArray())
        }

        val result = AuthenticatedSyncTransport(endpoint, provider).pull("profile-1", null)

        assertEquals("cursor-1", result.cursor)
        assertTrue(requestToken!!.all { it == '\u0000' })
    }

    @Test
    fun missingAccessTokenFailsWithoutCallingEndpoint() {
        var calls = 0
        val endpoint = object : AuthenticatedSyncEndpoint<String> {
            override fun pull(profileId: String, cursor: String?, accessToken: CharArray): SyncPage<String> {
                calls += 1
                return SyncPage(cursor = null, changes = emptyList())
            }

            override fun push(
                profileId: String,
                changes: List<SyncEntity<String>>,
                resets: List<HistoryReset>,
                accessToken: CharArray
            ): SyncPushResult<String> {
                calls += 1
                return SyncPushResult()
            }
        }
        val provider = object : SyncAccessTokenProvider {
            override fun <T> withAccessToken(block: (CharArray) -> T): T? = null
        }

        var failed = false
        try {
            AuthenticatedSyncTransport(endpoint, provider).pull("profile-1", null)
        } catch (error: SyncTransportException) {
            failed = true
            assertFalse(error.retryable)
        }

        assertTrue(failed)
        assertEquals(0, calls)
    }

    @Test
    fun pairedTransportUsesGrantAndStopsAfterClear() {
        val grant = CompanionDeviceGrant.fromResponse(
            org.json.JSONObject()
                .put("apiVersion", SUNDAY_ROOM_API_V1)
                .put("deviceId", "shield-1")
                .put("householdId", "household-1")
                .put("deviceToken", "runtime-token")
                .put("createdAtMs", 100L)
        )
        var pullToken: CharArray? = null
        var pushToken: CharArray? = null
        val endpoint = object : AuthenticatedSyncEndpoint<String> {
            override fun pull(
                profileId: String,
                cursor: String?,
                accessToken: CharArray
            ): SyncPage<String> {
                pullToken = accessToken
                return SyncPage(cursor = "cursor-1", changes = emptyList())
            }

            override fun push(
                profileId: String,
                changes: List<SyncEntity<String>>,
                resets: List<HistoryReset>,
                accessToken: CharArray
            ): SyncPushResult<String> {
                pushToken = accessToken
                return SyncPushResult()
            }
        }
        val transport = CompanionDeviceSyncTransport(endpoint, grant)

        assertEquals("cursor-1", transport.pull("profile-1", null).cursor)
        transport.push("profile-1", emptyList(), emptyList())
        assertTrue(pullToken!!.all { it == '\u0000' })
        assertTrue(pushToken!!.all { it == '\u0000' })

        transport.clear()
        var failed = false
        try {
            transport.pull("profile-1", null)
        } catch (error: SyncTransportException) {
            failed = true
            assertFalse(error.retryable)
        }
        assertTrue(failed)
    }

    private class MemorySyncQueueStorage<T> : SyncQueueStorage<T> {
        var snapshot: SyncQueueSnapshot<T>? = null

        override fun load(profileId: String, deviceId: String): SyncQueueSnapshot<T>? = snapshot

        override fun save(profileId: String, deviceId: String, snapshot: SyncQueueSnapshot<T>) {
            this.snapshot = snapshot
        }
    }
}
