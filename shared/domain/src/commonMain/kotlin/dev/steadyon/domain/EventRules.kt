package dev.steadyon.domain

/** Correction order. The ID breaks ties, so every device picks the same winner. */
private val correctionOrder = compareBy<Event>({ it.occurredAt }, { it.id })

/**
 * Applies corrections and deletions and returns what the person should see, oldest first.
 *
 * The result depends only on the set of events, never on the order they arrived in or on repeats.
 */
fun effectiveEvents(events: Collection<Event>): List<Event> {
    val byId = LinkedHashMap<String, Event>()
    for (event in events) if (event.id !in byId) byId[event.id] = event

    val deleted = HashSet<String>()
    for (event in byId.values) {
        if (event.kind != EventKind.Deletion) continue
        val target = byId[event.targetId] ?: continue
        if (target.kind != EventKind.Deletion && target.habitId == event.habitId) deleted += target.id
    }

    val corrections = HashMap<String, MutableList<Event>>()
    for (event in byId.values) {
        if (event.kind != EventKind.Correction || event.id in deleted) continue
        val target = byId[event.targetId] ?: continue
        if (target.kind.refersToAnother || target.habitId != event.habitId) continue
        corrections.getOrPut(target.id) { mutableListOf() } += event
    }

    return byId.values
        .filter { !it.kind.refersToAnother && it.id !in deleted }
        .map { original ->
            corrections[original.id].orEmpty().sortedWith(correctionOrder).fold(original) { acc, c -> acc.correctedBy(c) }
        }
        .sortedWith(correctionOrder)
}

private fun Event.correctedBy(c: Event) = copy(
    quantity = c.quantity ?: quantity,
    strength = c.strength ?: strength,
    trigger = if (c.trigger == null) trigger else c.trigger.ifEmpty { null },
    note = if (c.note == null) note else c.note.ifEmpty { null },
    outcome = c.outcome ?: outcome,
    occurredAt = c.newOccurredAt ?: occurredAt,
    zoneId = c.newZoneId ?: zoneId,
)
