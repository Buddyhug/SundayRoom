package com.sundayroom.app.data

data class RoomParticipant(
    val id: String,
    val displayName: String,
    val isHost: Boolean = false
)

data class RoomMessage(
    val id: String,
    val authorId: String,
    val authorName: String,
    val text: String,
    val sentAtMs: Long,
    val visibleAtMs: Long = sentAtMs,
    val linkedPositionMs: Long? = null
)

data class WatchRoom(
    val id: String,
    val name: String,
    val participants: List<RoomParticipant> = emptyList(),
    val messages: List<RoomMessage> = emptyList()
)

object WatchRoomTimeline {
    fun visibleMessages(messages: List<RoomMessage>, nowMs: Long): List<RoomMessage> = messages
        .filter { it.visibleAtMs <= nowMs }
        .sortedWith(compareBy<RoomMessage> { it.visibleAtMs }.thenBy { it.id })

    fun linkedMessage(
        id: String,
        author: RoomParticipant,
        text: String,
        sentAtMs: Long,
        delayMs: Long = 0L,
        linkedPositionMs: Long? = null
    ): RoomMessage = RoomMessage(
        id = id,
        authorId = author.id,
        authorName = author.displayName,
        text = text,
        sentAtMs = sentAtMs,
        visibleAtMs = sentAtMs + delayMs.coerceAtLeast(0L),
        linkedPositionMs = linkedPositionMs?.coerceAtLeast(0L)
    )
}
