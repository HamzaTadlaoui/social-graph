package io.github.hamzatadlaoui.socialgraph.model

import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.PersonDateEntity
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity

/** What a date on the Calendar is - which also says what its count of years means. */
enum class OccasionKind {
    /** A living person's birthday; the years are the age they turn. */
    BIRTHDAY,

    /** The day someone died, each year; the years are how long ago. */
    MEMORIAL,

    /** The day a tie began - a wedding, an engagement, a friendship - each year. */
    ANNIVERSARY,

    /** An event marked "every year". */
    YEARLY_EVENT,

    /** An event still to come, once. */
    EVENT,

    /** One of a person's own dates ("first met", "graduated"). */
    PERSONAL,
}

/**
 * One date on the Calendar: what it is, the day it next falls on and how
 * many days away that is (0 is today), and how many years it marks then -
 * the age turned, the years married, the years since - when the year it
 * started is known for certain.
 *
 * [people] are who it is about: one person, or the two ends of a tie.
 * [sourceId] is the row it came from - person, tie pair, event or person
 * date - which with [kind] is unique, so it can key a list.
 */
data class Occasion(
    val kind: OccasionKind,
    val sourceId: String,
    val on: Day,
    val daysAway: Int,
    val years: Int? = null,
    val people: List<String> = emptyList(),
    val eventId: String? = null,
    /** A person date's own words, or an event's title. */
    val label: String = "",
    /** What the tie is, for an anniversary. */
    val tieType: RelationshipType? = null,
    /** What the event is, for an event - its name when it has no title. */
    val eventKind: EventKind? = null,
) {
    val key: String get() = "${kind.name}:$sourceId"
}

/**
 * Everything worth a place on the Calendar in the next [within] days, soonest
 * first. A year's worth (the default) holds every yearly date exactly once,
 * so the Calendar is the whole year ahead, not just this month.
 *
 * A date counts only when its day and month are known - "some time in 1974"
 * has no day to be put on. Someone born or married on 29 February has it on
 * the 28th in other years. The count of years is left out when the year was
 * only "about", the same as a birthday's age: a guess is not shown as a fact.
 * A yearly date whose first time is still ahead shows on that first day,
 * without a count. A tie that has ended, or outlived one of the two, has no
 * anniversary.
 */
object Occasions {

    fun upcoming(
        people: List<PersonEntity>,
        ties: List<RelationshipEntity>,
        events: List<EventEntity>,
        dates: List<PersonDateEntity>,
        today: Day,
        within: Int = YEAR,
    ): List<Occasion> {
        val found = mutableListOf<Occasion>()

        for (person in people) {
            if (!person.death.isKnown) {
                yearly(person.birth, today, within)?.let { (on, years) ->
                    found += Occasion(OccasionKind.BIRTHDAY, person.id, on, away(on, today), years, listOf(person.id))
                }
            } else {
                yearly(person.death, today, within)?.let { (on, years) ->
                    found += Occasion(OccasionKind.MEMORIAL, person.id, on, away(on, today), years, listOf(person.id))
                }
            }
        }

        // Each tie is two rows; one of them, always the same one, stands for it.
        // Once one of the two has died there is nothing left to wish them; the
        // day they died has an entry of its own.
        val gone = people.filter { it.death.isKnown }.mapTo(HashSet()) { it.id }
        for (tie in ties.groupBy { it.pairId }.values.map { pair -> pair.minBy { it.fromId } }) {
            if (tie.end.isKnown || tie.fromId in gone || tie.toId in gone) continue
            yearly(tie.start, today, within)?.let { (on, years) ->
                found += Occasion(
                    kind = OccasionKind.ANNIVERSARY,
                    sourceId = tie.pairId,
                    on = on,
                    daysAway = away(on, today),
                    years = years,
                    people = listOf(tie.fromId, tie.toId),
                    tieType = tie.type,
                )
            }
        }

        for (event in events) {
            val next = if (event.yearly) yearly(event.date, today, within) else once(event.date, today, within)
            next?.let { (on, years) ->
                found += Occasion(
                    kind = if (event.yearly) OccasionKind.YEARLY_EVENT else OccasionKind.EVENT,
                    sourceId = event.id,
                    on = on,
                    daysAway = away(on, today),
                    years = years,
                    eventId = event.id,
                    label = event.title,
                    eventKind = event.kind,
                )
            }
        }

        val known = people.mapTo(HashSet()) { it.id }
        for (date in dates) {
            if (date.personId !in known) continue
            val next = if (date.yearly) yearly(date.date, today, within) else once(date.date, today, within)
            next?.let { (on, years) ->
                found += Occasion(
                    kind = OccasionKind.PERSONAL,
                    sourceId = date.id,
                    on = on,
                    daysAway = away(on, today),
                    years = years,
                    people = listOf(date.personId),
                    label = date.label,
                )
            }
        }

        return found.sortedWith(compareBy({ it.daysAway }, { it.kind.ordinal }, { it.sourceId }))
    }

    /**
     * When [date] next comes round, from [today] on, and how many years it
     * marks then. Its own first time still ahead counts as that day, with no
     * count - nothing has been marked yet.
     */
    private fun yearly(date: FuzzyDate, today: Day, within: Int): Pair<Day, Int?>? {
        if (!date.exists) return null
        val month = date.month ?: return null
        val day = date.day ?: return null
        val year = date.year ?: return null

        val first = Day(year, month, day)
        if (first.epochDay >= today.epochDay) return once(date, today, within)

        fun occurrence(y: Int) = Day(y, month, if (month == 2 && day == 29 && !Day.isLeap(y)) 28 else day)
        val thisYear = occurrence(today.year)
        val next = if (thisYear.epochDay < today.epochDay) occurrence(today.year + 1) else thisYear
        if (away(next, today) > within) return null
        val years = (next.year - year).takeIf { !date.approximate && it > 0 }
        return next to years
    }

    /** [date] itself, if it is a whole day still to come within the window. */
    private fun once(date: FuzzyDate, today: Day, within: Int): Pair<Day, Int?>? {
        if (!date.exists) return null
        val on = Day(date.year ?: return null, date.month ?: return null, date.day ?: return null)
        val days = away(on, today)
        return if (days in 0..within) on to null else null
    }

    private fun away(on: Day, today: Day): Int = (on.epochDay - today.epochDay).toInt()

    const val YEAR = 365
}
