package com.sundayroom.app.data

data class PersonalChannelItem(
    val id: String,
    val title: String,
    val durationMs: Long,
    val sourceMediaId: String
)

data class PersonalChannelSchedule(
    val name: String,
    val items: List<PersonalChannelItem>,
    val shuffle: Boolean = false
)

data class ScheduledPersonalItem(
    val item: PersonalChannelItem,
    val occurrenceIndex: Long,
    val elapsedMs: Long
)

object PersonalChannelScheduler {
    fun current(
        schedule: PersonalChannelSchedule,
        wallClockMs: Long,
        epochMs: Long
    ): ScheduledPersonalItem? {
        val playableItems = schedule.items.filter { it.durationMs > 0L }
        if (playableItems.isEmpty()) return null
        val cycleDuration = playableItems.sumOf { it.durationMs }
        val cyclePosition = Math.floorMod(wallClockMs - epochMs, cycleDuration)
        var offset = cyclePosition
        playableItems.forEach { item ->
            if (offset < item.durationMs) {
                return ScheduledPersonalItem(
                    item = item,
                    occurrenceIndex = Math.floorDiv(wallClockMs - epochMs, cycleDuration),
                    elapsedMs = offset
                )
            }
            offset -= item.durationMs
        }
        return null
    }
}
