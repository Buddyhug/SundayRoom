package com.sundayroom.app.data

import java.security.MessageDigest

/** Resolve only within the current, filtered catalog. Never save the playback address. */
object RedZoneFeed {
    private val redZone = Regex("""\bred[\s-]*zone\b""", RegexOption.IGNORE_CASE)

    private fun digest(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

    private fun identity(channel: PlaylistChannel) =
        digest(listOf(channel.id, channel.group, channel.name, channel.providerStreamId)
            .joinToString("\u0000"))

    fun key(channel: PlaylistChannel) = identity(channel) + "." + digest(channel.url)

    fun resolve(allowed: List<PlaylistChannel>, saved: String?): PlaylistChannel? {
        if (saved == null) return allowed.firstOrNull { redZone.containsMatchIn(it.name) }
        val id = saved.substringBefore('.')
        val matches = allowed.filter { identity(it) == id }
        // A rotated token is safe to follow only if the channel is unambiguous.
        return matches.singleOrNull() ?: matches.firstOrNull { key(it) == saved }
    }
}
