package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderSourcesTest {
    @Test
    fun sourceIdsAreStableWithoutStoringCredentials() {
        assertEquals(
            ProviderSourceIds.xtream("https://Provider.test:8080/", " User "),
            ProviderSourceIds.xtream("https://provider.test:8080", "user")
        )

        val source = ProviderSourceRecord(
            sourceId = ProviderSourceIds.xtream("provider.test", "user"),
            kind = ProviderSourceKind.XTREAM,
            label = "Home provider",
            serverHost = "provider.test",
            accountId = "user"
        )
        val encoded = ProviderSourceCatalogStore.encode(ProviderSourceCatalog().upsert(source))

        assertFalse(encoded.contains("password", ignoreCase = true))
        assertFalse(encoded.contains("https://", ignoreCase = true))
    }

    @Test
    fun catalogRoundTripsActiveSourceAndEnabledState() {
        val source = ProviderSourceRecord(
            sourceId = ProviderSourceIds.m3u("living-room"),
            kind = ProviderSourceKind.M3U,
            label = "Living room playlist",
            enabled = false,
            createdAtMs = 10L,
            updatedAtMs = 20L
        )
        val catalog = ProviderSourceCatalog().upsert(source)
        val restored = ProviderSourceCatalogStore.decode(ProviderSourceCatalogStore.encode(catalog))

        assertEquals(catalog, restored)
        assertNull(restored.activeSource)
        assertTrue(restored.sources.single().sourceId.startsWith("m3u:"))
    }

    @Test
    fun resolverMergesSnapshotsWhilePreservingCustomizations() {
        val first = ProviderChannelRecord("one", "news", "News", "General", language = PlaylistLanguage.ENGLISH)
        val duplicate = ProviderChannelRecord("two", "news", "News", "General", language = PlaylistLanguage.ENGLISH)
        val sports = ProviderChannelRecord("two", "sports", "Sports", "Live", language = PlaylistLanguage.ENGLISH)
        val customization = ChannelCustomization(first.contentId, customName = "My News", favorite = true)

        val resolved = ProviderSourceResolver.resolve(
            snapshots = listOf(
                ProviderCatalogSnapshot("one", "r1", 1L, listOf(first)),
                ProviderCatalogSnapshot("two", "r1", 1L, listOf(duplicate, sports))
            ),
            customizations = mapOf(customization.contentId to customization)
        )

        assertEquals(listOf("My News", "Sports"), resolved.map { it.name })
        assertTrue(resolved.first().favorite)
        assertEquals("one", resolved.first().providerId)
    }

    @Test
    fun resolverPrefersHealthyProviderForDeduplicatedChannel() {
        val first = ProviderChannelRecord("one", "news", "News", "General", language = PlaylistLanguage.ENGLISH)
        val fallback = ProviderChannelRecord("two", "news", "News", "General", language = PlaylistLanguage.ENGLISH)

        val resolved = ProviderSourceResolver.resolve(
            snapshots = listOf(
                ProviderCatalogSnapshot("one", "r1", 1L, listOf(first)),
                ProviderCatalogSnapshot("two", "r1", 1L, listOf(fallback))
            ),
            customizations = emptyMap(),
            sourceHealth = mapOf(
                "one" to ProviderSourceHealth(ProviderSourceHealthStatus.OFFLINE, checkedAtMs = 10L),
                "two" to ProviderSourceHealth(ProviderSourceHealthStatus.HEALTHY, checkedAtMs = 20L)
            )
        )

        assertEquals(listOf("two"), resolved.map { it.providerId })
    }
}
