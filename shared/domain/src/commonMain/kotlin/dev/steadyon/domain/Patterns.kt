package dev.steadyon.domain

import kotlinx.datetime.toLocalDateTime

/** Below this, a chart would suggest a pattern that may only be chance. */
const val MIN_CRAVINGS_FOR_PATTERNS = 10

data class CravingPatterns(
    /** 24 counts, by the local hour where the craving happened. */
    val byHour: List<Int>,
    /** Most common first. Cravings without a trigger are left out. */
    val byTrigger: List<Pair<String, Int>>,
)

/** Null until there are enough cravings. Takes the result of [effectiveEvents]. */
fun cravingPatterns(effective: List<Event>): CravingPatterns? {
    val cravings = effective.filter { it.kind == EventKind.Craving }
    if (cravings.size < MIN_CRAVINGS_FOR_PATTERNS) return null
    val hours = cravings.groupingBy { it.occurredAt.toLocalDateTime(timeZoneOrUtc(it.zoneId)).hour }.eachCount()
    val triggers = cravings.mapNotNull { it.trigger }.groupingBy { it }.eachCount()
    return CravingPatterns(
        byHour = List(24) { hours[it] ?: 0 },
        byTrigger = triggers.toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first }),
    )
}
