package com.sundayroom.app.data

import java.util.Random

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

data class PersonalChannelGuideWindow(
    val item: PersonalChannelItem,
    val startsAtMs: Long,
    val endsAtMs: Long,
    val cycleIndex: Long
)

object PersonalChannelScheduler {
    const val MAX_PREVIEW_WINDOWS = 500

    // The same ordered item list and epoch must be shared by all clients.
    // A cycle-specific, specified Java Random seed gives deterministic shuffle
    // across reconnects; this is schedule metadata, not a stream or recording.
    private fun cycleItems(items: List<PersonalChannelItem>, shuffle: Boolean, cycle: Long): List<PersonalChannelItem> =
        if (!shuffle) items else items.toMutableList().also {
            java.util.Collections.shuffle(it, Random(cycle))
        }

    private fun playable(schedule: PersonalChannelSchedule): List<PersonalChannelItem> =
        schedule.items.filter { it.durationMs > 0L }

    private fun duration(items: List<PersonalChannelItem>): Long? =
        runCatching { items.fold(0L) { total, item -> Math.addExact(total, item.durationMs) } }
            .getOrNull()?.takeIf { it > 0L }

    fun current(
        schedule: PersonalChannelSchedule,
        wallClockMs: Long,
        epochMs: Long
    ): ScheduledPersonalItem? {
        val playableItems = playable(schedule)
        val cycleDuration = duration(playableItems) ?: return null
        val difference = runCatching { Math.subtractExact(wallClockMs, epochMs) }.getOrNull() ?: return null
        val cycle = Math.floorDiv(difference, cycleDuration)
        var offset = Math.floorMod(difference, cycleDuration)
        cycleItems(playableItems, schedule.shuffle, cycle).forEach { item ->
            if (offset < item.durationMs) {
                return ScheduledPersonalItem(
                    item = item,
                    occurrenceIndex = cycle,
                    elapsedMs = offset
                )
            }
            offset -= item.durationMs
        }
        return null
    }

    /**
     * Preview whole programme windows intersecting [fromMs, untilMs).
     * Include the current episode even when it began before the window.
     * The result is capped so short clips cannot generate an unbounded guide.
     */
    fun preview(
        schedule: PersonalChannelSchedule,
        epochMs: Long,
        fromMs: Long,
        untilMs: Long,
        limit: Int = MAX_PREVIEW_WINDOWS
    ): List<PersonalChannelGuideWindow> {
        if (untilMs <= fromMs || limit <= 0) return emptyList()
        val result = mutableListOf<PersonalChannelGuideWindow>()
        var cursor = fromMs
        while (cursor < untilMs && result.size < limit.coerceAtMost(MAX_PREVIEW_WINDOWS)) {
            val current = current(schedule, cursor, epochMs) ?: break
            val start = runCatching { Math.subtractExact(cursor, current.elapsedMs) }.getOrNull() ?: break
            val end = runCatching { Math.addExact(start, current.item.durationMs) }.getOrNull() ?: break
            if (end <= cursor) break
            result.add(PersonalChannelGuideWindow(current.item, start, end, current.occurrenceIndex))
            cursor = end
        }
        return result
    }

}
