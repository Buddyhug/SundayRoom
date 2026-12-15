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

class LocalHouseholdDirectoryStore(
    private val repository: LocalFirstRepository<String>,
    private val entityId: String = DIRECTORY_ENTITY_ID
) {
    init {
        require(entityId.isNotBlank()) { "entityId must not be blank" }
    }

    fun load(): HouseholdDirectorySnapshot? = repository.get(entityId)?.let {
        HouseholdDirectoryCodec.decode(it)
    }

    fun save(snapshot: HouseholdDirectorySnapshot, changedAtMs: Long) {
        require(changedAtMs >= 0L) { "changedAtMs must not be negative" }
        repository.put(entityId, HouseholdDirectoryCodec.encode(snapshot), changedAtMs)
    }

    fun delete(deletedAtMs: Long) {
        require(deletedAtMs >= 0L) { "deletedAtMs must not be negative" }
        repository.delete(entityId, deletedAtMs)
    }

    private companion object {
        const val DIRECTORY_ENTITY_ID = "directory"
    }
}

object HouseholdDirectoryCodec {
    private const val VERSION = "sundayroom-household-v1"

    fun encode(snapshot: HouseholdDirectorySnapshot): String = buildString {
        appendLine(VERSION)
        append("household\t").append(snapshot.householdId.encodeField()).appendLine()
        snapshot.profiles.sortedBy { it.profileId }.forEach { profile ->
            append("profile\t")
                .append(profile.profileId.encodeField()).append('\t')
                .append(profile.kind.name).append('\t')
                .append(profile.displayName.encodeField()).append('\t')
                .append(profile.avatarKey?.encodeField().orEmpty())
                .appendLine()
        }
        snapshot.devices.sortedBy { it.deviceId }.forEach { device ->
            append("device\t")
                .append(device.deviceId.encodeField()).append('\t')
                .append(device.displayName.encodeField()).append('\t')
                .append(device.platform.name).append('\t')
                .append(device.status.name).append('\t')
                .append(device.lastSeenAtMs).append('\t')
                .append(device.selectedProfileId?.encodeField().orEmpty())
                .appendLine()
        }
    }

    fun decode(text: String): HouseholdDirectorySnapshot? {
        val lines = text.lineSequence().toList()
        if (lines.firstOrNull() != VERSION) return null

        var householdId: String? = null
        val profiles = mutableListOf<HouseholdProfile>()
        val devices = mutableListOf<HouseholdDevice>()
        for (line in lines.drop(1).filter { it.isNotBlank() }) {
            val fields = line.split('\t')
            when (fields.firstOrNull()) {
                "household" -> {
                    if (householdId != null || fields.size != 2) return null
                    householdId = fields[1].decodeField() ?: return null
                }
                "profile" -> {
                    if (fields.size != 5) return null
                    val profile = runCatching {
                        HouseholdProfile(
                            profileId = fields[1].decodeField() ?: return@runCatching null,
                            displayName = fields[3].decodeField() ?: return@runCatching null,
                            kind = HouseholdProfileKind.valueOf(fields[2]),
                            avatarKey = fields[4].decodeField()
                        )
                    }.getOrNull() ?: return null
                    profiles += profile
                }
                "device" -> {
                    if (fields.size != 7) return null
                    val device = runCatching {
                        HouseholdDevice(
                            deviceId = fields[1].decodeField() ?: return@runCatching null,
                            displayName = fields[2].decodeField() ?: return@runCatching null,
                            platform = SundayRoomPlatform.valueOf(fields[3]),
                            status = HouseholdDeviceStatus.valueOf(fields[4]),
                            lastSeenAtMs = fields[5].toLongOrNull() ?: return@runCatching null,
                            selectedProfileId = fields[6].decodeField()
                        )
                    }.getOrNull() ?: return null
                    devices += device
                }
                else -> return null
            }
        }

        return runCatching {
            HouseholdDirectorySnapshot(
                householdId = householdId ?: return@runCatching null,
                profiles = profiles,
                devices = devices
            )
        }.getOrNull()
    }

    private fun String.encodeField(): String = toByteArray(Charsets.UTF_8)
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    private fun String.decodeField(): String? {
        if (isEmpty()) return null
        if (length % 2 != 0 || any { it !in "0123456789abcdefABCDEF" }) return null
        return runCatching {
            ByteArray(length / 2) { index ->
                substring(index * 2, index * 2 + 2).toInt(16).toByte()
            }.toString(Charsets.UTF_8)
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }
}

private fun requireSafeHouseholdIdentifier(value: String, fieldName: String) {
    require(value.isNotBlank()) { "$fieldName must not be blank" }
    require(value.length <= 160) { "$fieldName must be 160 characters or fewer" }
    require(!value.contains("://")) { "$fieldName must not contain a URL" }
    require(value.none(Char::isISOControl)) { "$fieldName must not contain control characters" }
}
