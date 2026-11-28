package io.github.hamzatadlaoui.socialgraph.ui.calendar

import android.content.res.Resources
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.model.EventKind
import io.github.hamzatadlaoui.socialgraph.model.Occasion
import io.github.hamzatadlaoui.socialgraph.model.OccasionKind
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.ui.events.label

/**
 * How a date on the Calendar is put into words, from plain resources rather
 * than from a screen, so the Calendar and the morning's notification say it
 * the same way.
 */
object OccasionText {

    /** Who or what: a name, two names, or an event's title. [nameOf] looks a person up. */
    fun title(res: Resources, occasion: Occasion, nameOf: (String) -> String?): String = when (occasion.kind) {
        OccasionKind.ANNIVERSARY -> {
            val (first, second) = occasion.people.map { nameOf(it).orEmpty() }.let { it.getOrElse(0) { "" } to it.getOrElse(1) { "" } }
            res.getString(R.string.occasion_pair, first, second)
        }
        OccasionKind.EVENT, OccasionKind.YEARLY_EVENT -> occasion.label.ifBlank {
            val kind = occasion.eventKind
            if (kind != null && kind != EventKind.OTHER) res.getString(kind.label()) else res.getString(R.string.untitled_event)
        }
        else -> occasion.people.firstOrNull()?.let(nameOf).orEmpty()
    }

    /** What kind of day it is and, when it is known, how many years it marks: "Birthday · turns 83". */
    fun detail(res: Resources, occasion: Occasion): String {
        val years = occasion.years
        val what = when (occasion.kind) {
            OccasionKind.BIRTHDAY -> res.getString(R.string.occasion_birthday)
            OccasionKind.MEMORIAL -> res.getString(R.string.occasion_died)
            OccasionKind.ANNIVERSARY -> res.getString(anniversaryOf(occasion.tieType))
            OccasionKind.YEARLY_EVENT -> res.getString(R.string.occasion_every_year)
            OccasionKind.EVENT -> null
            OccasionKind.PERSONAL -> occasion.label.ifBlank { null }
        }
        val count = years?.let {
            when (occasion.kind) {
                OccasionKind.BIRTHDAY -> res.getString(R.string.birthday_turns, it.toString())
                OccasionKind.MEMORIAL -> res.getQuantityString(R.plurals.occasion_years_ago, it, it.toString())
                else -> res.getQuantityString(R.plurals.occasion_years, it, it.toString())
            }
        }
        return listOfNotNull(what, count).joinToString(" · ")
    }

    /** When, from today: "Today", "Tomorrow", "In 3 days". */
    fun whenAway(res: Resources, daysAway: Int): String = when (daysAway) {
        0 -> res.getString(R.string.birthday_today)
        1 -> res.getString(R.string.birthday_tomorrow)
        else -> res.getQuantityString(R.plurals.birthday_in_days, daysAway, daysAway)
    }

    private fun anniversaryOf(type: RelationshipType?): Int = when (type) {
        RelationshipType.SPOUSE_OF, RelationshipType.WIDOWED_OF -> R.string.occasion_wedding
        RelationshipType.FIANCE_OF -> R.string.occasion_engagement
        RelationshipType.PARTNER_OF -> R.string.occasion_together
        RelationshipType.FRIEND_OF -> R.string.occasion_friends
        RelationshipType.COWORKER_OF, RelationshipType.EMPLOYER_OF, RelationshipType.EMPLOYEE_OF -> R.string.occasion_work
        else -> R.string.occasion_since
    }
}
