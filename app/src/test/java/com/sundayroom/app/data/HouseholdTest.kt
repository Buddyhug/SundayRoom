package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HouseholdTest {
    @Test
    fun directorySortsLocallyAndSwitchesOnlyTheSelectedDevice() {
        val directory = LocalHouseholdDirectory(
            HouseholdDirectorySnapshot(
                householdId = "household-1",
                profiles = listOf(
                    HouseholdProfile("profile-z", "Zoe"),
                    HouseholdProfile("profile-a", "Alex")
                ),
                devices = listOf(
                    HouseholdDevice("shield", "Living Room", SundayRoomPlatform.NVIDIA_SHIELD),
                    HouseholdDevice("phone", "Phone", SundayRoomPlatform.ANDROID_MOBILE)
                )
            )
        )

        val selected = directory.selectProfile("shield", "profile-a")

        assertEquals(listOf("profile-a", "profile-z"), selected.profiles.map { it.profileId })
        assertEquals("profile-a", selected.devices.single { it.deviceId == "shield" }.selectedProfileId)
        assertNull(selected.devices.single { it.deviceId == "phone" }.selectedProfileId)
    }

    @Test
    fun revokedDeviceCannotSyncOrBeSilentlyReactivated() {
        val directory = LocalHouseholdDirectory(
            HouseholdDirectorySnapshot(
                householdId = "household-1",
                profiles = listOf(HouseholdProfile("profile-1", "Home")),
                devices = listOf(HouseholdDevice("shield", "Living Room", SundayRoomPlatform.NVIDIA_SHIELD))
            )
        )

        directory.revokeDevice("shield")

        assertFalse(directory.canSync("shield"))
        assertFails {
            directory.upsertDevice(
                HouseholdDevice("shield", "Living Room", SundayRoomPlatform.NVIDIA_SHIELD)
            )
        }
        assertTrue(directory.snapshot().activeDevices().isEmpty())
    }

    @Test
    fun removingProfileClearsDeviceSelectionButRetainsHouseholdUsability() {
        val directory = LocalHouseholdDirectory(
            HouseholdDirectorySnapshot(
                householdId = "household-1",
                profiles = listOf(
                    HouseholdProfile("profile-1", "Home"),
                    HouseholdProfile("profile-2", "Guest", HouseholdProfileKind.GUEST)
                ),
                devices = listOf(
                    HouseholdDevice(
                        "shield",
                        "Living Room",
                        SundayRoomPlatform.NVIDIA_SHIELD,
                        selectedProfileId = "profile-2"
                    )
                )
            )
        )

        val remaining = directory.removeProfile("profile-2")

        assertEquals(listOf("profile-1"), remaining.profiles.map { it.profileId })
        assertNull(remaining.devices.single().selectedProfileId)
        assertFails { directory.removeProfile("profile-1") }
    }

    @Test
    fun identifiersRejectCredentialBearingUrls() {
        assertFails {
            HouseholdProfile("https://provider.example/profile", "Home")
        }
        assertFails {
            HouseholdDirectorySnapshot(
                householdId = "household-1",
                profiles = listOf(HouseholdProfile("profile-1", "Home")),
                devices = listOf(
                    HouseholdDevice(
                        "device-1",
                        "Shield",
                        SundayRoomPlatform.NVIDIA_SHIELD,
                        selectedProfileId = "https://provider.example/profile"
                    )
                )
            )
        }
    }

    private fun assertFails(block: () -> Unit) {
        try {
            block()
            throw AssertionError("expected validation failure")
        } catch (_: IllegalArgumentException) {
        }
    }
}
