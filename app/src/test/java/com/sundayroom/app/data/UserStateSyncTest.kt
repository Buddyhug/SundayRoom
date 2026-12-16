package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserStateSyncTest {
    private val channelId = StableContentId("sr1:channel:fixture:news")

    @Test
    fun mapsStableUserStateToSafePortableEntities() {
        val snapshot = UserStateSyncSnapshot(
            favorites = setOf(channelId),
            watchlist = setOf(StableContentId("sr1:movie:fixture:movie-1")),
            watchStates = mapOf(channelId to MediaWatchState(-1, 90_000, false)),
            channelCustomizations = mapOf(
                channelId to ChannelCustomization(
                    contentId = channelId,
                    customName = "Sunday Room News",
                    customGroup = "Favorites",
                    guideChannelId = "news.fixture",
                    favorite = true
                )
            ),
            playlistRules = PlaylistRules(
                languageMode = PlaylistLanguageMode.ENGLISH_OR_SPANISH,
                excludeAdult = true,
                deduplicate = true,
                sort = PlaylistSort.GROUP_THEN_NAME
            )
        )

        val changes = UserStateSyncMapper.toChanges(
            profileId = "profile-1",
            deviceId = "shield-1",
            revision = 4,
            changedAtMs = 100,
            previous = UserStateSyncSnapshot(),
            current = snapshot
        )

        assertEquals(5, changes.size)
        assertTrue(changes.all { it.profileId == "profile-1" && !it.isDeleted })
        assertTrue(changes.all { SyncPayloadSafety.requireSafe(it.payload!!) == it.payload })
        assertTrue(changes.none { it.payload!!.contains("://") })
        assertTrue(changes.any { it.entityType == SyncEntityType.FAVORITE })
        assertTrue(changes.any { it.entityType == SyncEntityType.WATCHLIST })
        assertTrue(changes.any { it.entityType == SyncEntityType.WATCH_STATE })
        assertTrue(changes.any { it.entityType == SyncEntityType.CHANNEL_CUSTOMIZATION })
        assertTrue(changes.any { it.entityType == SyncEntityType.PLAYLIST_RULES })
    }

    @Test
    fun removedStateProducesTombstonesWithoutResurrectingContent() {
        val previous = UserStateSyncSnapshot(
            favorites = setOf(channelId),
            watchlist = setOf(channelId),
            watchStates = mapOf(channelId to MediaWatchState(10_000, 20_000, false)),
            channelCustomizations = mapOf(channelId to ChannelCustomization(channelId))
        )

        val changes = UserStateSyncMapper.toChanges(
            profileId = "profile-1",
            deviceId = "phone-1",
            revision = 5,
            changedAtMs = 200,
            previous = previous,
            current = UserStateSyncSnapshot()
        )

        assertEquals(4, changes.size)
        assertTrue(changes.all { it.isDeleted && it.payload == null && it.deletedAtMs == 200L })
        assertTrue(changes.all { it.entityId.contains("sr1:channel:fixture:news") })
    }

    @Test
    fun unsafeLogoReferenceIsNotIncludedInSyncPayload() {
        val customization = ChannelCustomization(
            contentId = channelId,
            customName = "Provider News",
            customLogoUrl = "https://provider.example/logo.png"
        )

        val change = UserStateSyncMapper.toChanges(
            profileId = "profile-1",
            deviceId = "shield-1",
            revision = 1,
            changedAtMs = 1,
            previous = UserStateSyncSnapshot(),
            current = UserStateSyncSnapshot(channelCustomizations = mapOf(channelId to customization))
        ).single()

        assertFalse(change.payload!!.contains("provider.example"))
        assertFalse(change.payload.contains("password:"))
        assertTrue(change.payload.contains("50726f7669646572"))
    }

    @Test
    fun credentialLikeCustomTextIsOmittedBeforeEncoding() {
        val customization = ChannelCustomization(
            contentId = channelId,
            customName = "password: should never sync"
        )

        val change = UserStateSyncMapper.toChanges(
            profileId = "profile-1",
            deviceId = "shield-1",
            revision = 1,
            changedAtMs = 1,
            previous = UserStateSyncSnapshot(),
            current = UserStateSyncSnapshot(channelCustomizations = mapOf(channelId to customization))
        ).single()

        assertFalse(change.payload!!.contains("password"))
        assertFalse(change.payload.contains("70617373776f7264"))
    }

    @Test
    fun identicalSnapshotsProduceNoChanges() {
        val snapshot = UserStateSyncSnapshot(favorites = setOf(channelId))

        assertTrue(
            UserStateSyncMapper.toChanges(
                profileId = "profile-1",
                deviceId = "shield-1",
                revision = 1,
                changedAtMs = 1,
                previous = snapshot,
                current = snapshot
            ).isEmpty()
        )
    }
}
