package io.github.hamzatadlaoui.socialgraph.model

/**
 * One line of a timeline (section 5.6): something that happened, when, and
 * to whom. Built from what is already recorded - a birth or death date, an
 * event's date, the start or end of a tie - so there is nothing to keep in
 * step; see [Timeline].
 */
data class TimelineEntry(
    val date: FuzzyDate,
    val kind: TimelineKind,
    /** Whoever it is about: the person born, one end of the tie. Null for an event. */
    val personId: String? = null,
    /** The other end of a tie. */
    val otherId: String? = null,
    val eventId: String? = null,
    val type: RelationshipType? = null,
)

enum class TimelineKind { BIRTH, DEATH, TIE_BEGAN, TIE_ENDED, EVENT }

/** A tie's dates, one row per tie rather than per direction. */
data class DatedTie(
    val pairId: String,
    val fromId: String,
    val toId: String,
    val type: RelationshipType,
    val start: FuzzyDate,
    val end: FuzzyDate,
)

object Timeline {

    /**
     * Oldest first, the way a life is told. Within a year, whatever has a
     * month comes after what has only the year, so "1982" heads the year it
     * belongs to rather than landing wherever January would; and on the same
     * day, a birth comes before anything else that happened on it.
     */
    val CHRONOLOGICAL: Comparator<TimelineEntry> =
        compareBy<TimelineEntry>({ it.date.year ?: Int.MAX_VALUE }, { it.date.month ?: 0 }, { it.date.day ?: 0 })
            .thenBy { it.kind.ordinal }

    /**
     * Everything dated in the database. Undated things have no place on a
     * timeline and are left off; a tie stored both ways round appears once.
     */
    fun everything(
        births: List<Pair<String, FuzzyDate>>,
        deaths: List<Pair<String, FuzzyDate>>,
        events: List<Pair<String, FuzzyDate>>,
        ties: List<DatedTie>,
    ): List<TimelineEntry> {
        val entries = mutableListOf<TimelineEntry>()
        births.filter { it.second.isKnown }.mapTo(entries) { TimelineEntry(it.second, TimelineKind.BIRTH, personId = it.first) }
        deaths.filter { it.second.isKnown }.mapTo(entries) { TimelineEntry(it.second, TimelineKind.DEATH, personId = it.first) }
        events.filter { it.second.isKnown }.mapTo(entries) { TimelineEntry(it.second, TimelineKind.EVENT, eventId = it.first) }
        for (tie in ties.distinctBy { it.pairId }) {
            if (tie.start.isKnown) {
                entries += TimelineEntry(tie.start, TimelineKind.TIE_BEGAN, tie.fromId, tie.toId, type = tie.type)
            }
            if (tie.end.isKnown) {
                entries += TimelineEntry(tie.end, TimelineKind.TIE_ENDED, tie.fromId, tie.toId, type = tie.type)
            }
        }
        return entries.sortedWith(CHRONOLOGICAL)
    }

    /**
     * One person's life, out of [all]: their own birth and death, their
     * children's births, every tie of theirs that has a date, and the
     * events they were at.
     */
    fun of(
        all: List<TimelineEntry>,
        personId: String,
        childIds: Set<String>,
        eventIds: Set<String>,
    ): List<TimelineEntry> = all.filter { entry ->
        when (entry.kind) {
            TimelineKind.BIRTH -> entry.personId == personId || entry.personId in childIds
            TimelineKind.DEATH -> entry.personId == personId
            TimelineKind.TIE_BEGAN, TimelineKind.TIE_ENDED -> entry.personId == personId || entry.otherId == personId
            TimelineKind.EVENT -> entry.eventId in eventIds
        }
    }
}
