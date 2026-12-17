package com.sundayroom.app.data

/**
 * Encodes an already-encrypted household artifact for user-selected local storage.
 * The file contains metadata and ciphertext only; profile names and device labels
 * remain inside the AES-GCM envelope.
 */
object HouseholdBackupFileCodec {
    private const val VERSION = "sundayroom-household-backup-file-v1"

    fun encode(artifact: EncryptedBackupArtifact): String = buildString {
        appendLine(VERSION)
        appendLine(artifact.artifactId.encodeField())
        appendLine(artifact.householdId.encodeField())
        appendLine(artifact.scope.encodeField())
        appendLine(artifact.createdAtMs)
        appendLine(artifact.expiresAtMs?.toString().orEmpty())
        appendLine(artifact.envelope.encodeField())
    }

    fun decode(text: String): EncryptedBackupArtifact? {
        val lines = text.trimEnd('\n').split('\n')
        if (lines.size != 7 || lines.firstOrNull() != VERSION) return null
        return runCatching {
            EncryptedBackupArtifact(
                artifactId = lines[1].decodeField() ?: return@runCatching null,
                householdId = lines[2].decodeField() ?: return@runCatching null,
                scope = lines[3].decodeField() ?: return@runCatching null,
                createdAtMs = lines[4].toLongOrNull() ?: return@runCatching null,
                expiresAtMs = lines[5].ifBlank { null }?.toLongOrNull()
                    ?: if (lines[5].isBlank()) null else return@runCatching null,
                envelope = lines[6].decodeField() ?: return@runCatching null
            )
        }.getOrNull()
    }

    private fun String.encodeField(): String = toByteArray(Charsets.UTF_8)
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    private fun String.decodeField(): String? {
        if (isEmpty() || length % 2 != 0 || any { it !in "0123456789abcdefABCDEF" }) return null
        return runCatching {
            ByteArray(length / 2) { index ->
                substring(index * 2, index * 2 + 2).toInt(16).toByte()
            }.toString(Charsets.UTF_8)
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }
}
