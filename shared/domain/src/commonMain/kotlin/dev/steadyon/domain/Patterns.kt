package dev.steadyon.domain

import kotlinx.datetime.toLocalDateTime

/** Below this, a chart would suggest a pattern that may only be chance. */
const val MIN_CRAVINGS_FOR_PATTERNS = 10

private const val MIN_TO_NAME = 5

/** The parts of the day, in order, each six hours long from midnight. */
enum class DayPart { Night, Morning, Afternoon, Evening }

data class CravingPatterns(
    /** 24 counts, by the local hour where the craving happened. */
    val byHour: List<Int>,
    /** Most common first. Cravings without a trigger are left out. */
    val byTrigger: List<Pair<String, Int>>,
) {
    val byPart: List<Pair<DayPart, Int>> get() = DayPart.entries.zip(byHour.chunked(6) { it.sum() })

    /** The part of the day worth naming, if one clearly leads. */
    val clearPart: DayPart? get() = clearLeader(byPart)

    /** The trigger worth naming, if one clearly leads. */
    val clearTrigger: String? get() = clearLeader(byTrigger)
}

/** At least five, and at least half as many again as the next one. A smaller lead may only be chance. */
private fun <T> clearLeader(counts: List<Pair<T, Int>>): T? {
    val sorted = counts.sortedByDescending { it.second }
    val (name, most) = sorted.firstOrNull() ?: return null
    val next = sorted.getOrNull(1)?.second ?: 0
    return name.takeIf { most >= MIN_TO_NAME && most * 2 >= next * 3 }
}

/** Cravings marked "It passed", by trigger, most first. Takes the result of [effectiveEvents]. */
fun passedByTrigger(effective: List<Event>): List<Pair<String, Int>> =
    byTrigger(effective.filter { it.kind == EventKind.Craving && it.outcome == CravingOutcome.Passed })

private fun byTrigger(cravings: List<Event>): List<Pair<String, Int>> =
    cravings.mapNotNull { it.trigger }.groupingBy { it }.eachCount().toList()
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })

/** Null until there are enough cravings. Takes the result of [effectiveEvents]. */
fun cravingPatterns(effective: List<Event>): CravingPatterns? {
    val cravings = effective.filter { it.kind == EventKind.Craving }
    if (cravings.size < MIN_CRAVINGS_FOR_PATTERNS) return null
    val hours = cravings.groupingBy { it.occurredAt.toLocalDateTime(timeZoneOrUtc(it.zoneId)).hour }.eachCount()
    return CravingPatterns(
        byHour = List(24) { hours[it] ?: 0 },
        byTrigger = byTrigger(cravings),
    )
}
