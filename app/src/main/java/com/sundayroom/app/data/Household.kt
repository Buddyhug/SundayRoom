package com.sundayroom.app.data

enum class HouseholdProfileKind {
    ADULT,
    CHILD,
    GUEST
}

data class HouseholdProfile(
    val profileId: String,
    val displayName: String,
    val kind: HouseholdProfileKind = HouseholdProfileKind.ADULT,
    val avatarKey: String? = null
) {
    init {
        requireSafeHouseholdIdentifier(profileId, "profileId")
        require(displayName.isNotBlank()) { "displayName must not be blank" }
        require(displayName.length <= 40) { "displayName must be 40 characters or fewer" }
        avatarKey?.let { requireSafeHouseholdIdentifier(it, "avatarKey") }
    }
}

enum class HouseholdDeviceStatus {
    ACTIVE,
    REVOKED
}

data class HouseholdDevice(
    val deviceId: String,
    val displayName: String,
    val platform: SundayRoomPlatform,
    val status: HouseholdDeviceStatus = HouseholdDeviceStatus.ACTIVE,
    val lastSeenAtMs: Long = 0L,
    val selectedProfileId: String? = null
) {
    init {
        requireSafeHouseholdIdentifier(deviceId, "deviceId")
        require(displayName.isNotBlank()) { "displayName must not be blank" }
        require(displayName.length <= 80) { "displayName must be 80 characters or fewer" }
        require(lastSeenAtMs >= 0L) { "lastSeenAtMs must not be negative" }
        selectedProfileId?.let { requireSafeHouseholdIdentifier(it, "selectedProfileId") }
    }
}

data class HouseholdDirectorySnapshot(
    val householdId: String,
    val profiles: List<HouseholdProfile>,
    val devices: List<HouseholdDevice>
) {
    init {
        requireSafeHouseholdIdentifier(householdId, "householdId")
        require(profiles.map { it.profileId }.distinct().size == profiles.size) {
            "profile IDs must be unique"
        }
        require(devices.map { it.deviceId }.distinct().size == devices.size) {
            "device IDs must be unique"
        }
        require(profiles.isNotEmpty()) { "a household must have at least one profile" }
        val profileIds = profiles.mapTo(hashSetOf()) { it.profileId }
        require(devices.all { it.selectedProfileId == null || it.selectedProfileId in profileIds }) {
            "devices may only select profiles in the household"
        }
    }

    fun activeProfiles(): List<HouseholdProfile> = profiles

    fun activeDevices(): List<HouseholdDevice> = devices.filter {
        it.status == HouseholdDeviceStatus.ACTIVE
    }
}

class LocalHouseholdDirectory(initial: HouseholdDirectorySnapshot) {
    private var current = normalize(initial)

    fun snapshot(): HouseholdDirectorySnapshot = current

    fun upsertProfile(profile: HouseholdProfile): HouseholdDirectorySnapshot {
        val profiles = current.profiles
            .filterNot { it.profileId == profile.profileId }
            .plus(profile)
        current = normalize(current.copy(profiles = profiles))
        return current
    }

    fun removeProfile(profileId: String): HouseholdDirectorySnapshot {
        requireSafeHouseholdIdentifier(profileId, "profileId")
        require(current.profiles.size > 1) { "a household must retain one profile" }
        require(current.profiles.any { it.profileId == profileId }) { "profile not found" }
        current = normalize(
            current.copy(
                profiles = current.profiles.filterNot { it.profileId == profileId },
                devices = current.devices.map { device ->
                    if (device.selectedProfileId == profileId) {
                        device.copy(selectedProfileId = null)
                    } else {
                        device
                    }
                }
            )
        )
        return current
    }

    fun upsertDevice(device: HouseholdDevice): HouseholdDirectorySnapshot {
        val existing = current.devices.firstOrNull { it.deviceId == device.deviceId }
        require(existing?.status != HouseholdDeviceStatus.REVOKED ||
            device.status == HouseholdDeviceStatus.REVOKED) {
            "a revoked device requires explicit re-pairing"
        }
        current = normalize(
            current.copy(
                devices = current.devices
                    .filterNot { it.deviceId == device.deviceId }
                    .plus(device)
            )
        )
        return current
    }

    fun selectProfile(deviceId: String, profileId: String): HouseholdDirectorySnapshot {
        requireSafeHouseholdIdentifier(deviceId, "deviceId")
        requireSafeHouseholdIdentifier(profileId, "profileId")
        val device = current.devices.firstOrNull { it.deviceId == deviceId }
        require(device != null) { "device not found" }
        require(device.status == HouseholdDeviceStatus.ACTIVE) { "device is revoked" }
        require(current.profiles.any { it.profileId == profileId }) { "profile not found" }
        current = normalize(
            current.copy(
                devices = current.devices.map {
                    if (it.deviceId == deviceId) it.copy(selectedProfileId = profileId) else it
                }
            )
        )
        return current
    }

    fun revokeDevice(deviceId: String): HouseholdDirectorySnapshot {
        requireSafeHouseholdIdentifier(deviceId, "deviceId")
        require(current.devices.any { it.deviceId == deviceId }) { "device not found" }
        current = normalize(
            current.copy(
                devices = current.devices.map {
                    if (it.deviceId == deviceId) {
                        it.copy(status = HouseholdDeviceStatus.REVOKED)
                    } else {
                        it
                    }
                }
            )
        )
        return current
    }

    fun canSync(deviceId: String): Boolean = current.devices.any {
        it.deviceId == deviceId && it.status == HouseholdDeviceStatus.ACTIVE
    }

    private fun normalize(snapshot: HouseholdDirectorySnapshot): HouseholdDirectorySnapshot =
        snapshot.copy(
            profiles = snapshot.profiles.sortedBy { it.profileId },
            devices = snapshot.devices.sortedBy { it.deviceId }
        )
}

private fun requireSafeHouseholdIdentifier(value: String, fieldName: String) {
    require(value.isNotBlank()) { "$fieldName must not be blank" }
    require(value.length <= 160) { "$fieldName must be 160 characters or fewer" }
    require(!value.contains("://")) { "$fieldName must not contain a URL" }
    require(value.none(Char::isISOControl)) { "$fieldName must not contain control characters" }
}
