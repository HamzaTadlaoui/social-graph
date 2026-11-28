package io.github.hamzatadlaoui.socialgraph.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.hamzatadlaoui.socialgraph.model.EventKind
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import java.util.UUID

/**
 * A real occasion - a wedding, a trip, a birthday - rather than a line of
 * free text about someone. Where a fact is typed straight onto a person's
 * profile, an event is its own thing with its own place in the app (the
 * bottom-nav Events tab) and is only ever *fed onto* a profile, the same
 * way a tie is: see [EventAttendeeEntity] and
 * [io.github.hamzatadlaoui.socialgraph.ui.person.ProfileTab.Events].
 */
@Entity(tableName = "events")
data class EventEntity(
    @PrimaryKey val id: String = newId(),
    val title: String = "",
    val kind: EventKind = EventKind.OTHER,
    val date: FuzzyDate = FuzzyDate.Unknown,
    val location: String = "",
    val description: String = "",
    val addedAt: Long = 0L,
    /** Comes back every year on the Calendar - an anniversary, a family gathering on the same day. */
    val yearly: Boolean = false,
) {
    /**
     * Nothing has been said about it yet - what an event is straight after
     * the + button made it. People marked present do not count: the profile's
     * own "Add event" marks its person present before anything is typed.
     */
    val isBlank: Boolean
        get() = title.isBlank() && kind == EventKind.OTHER && !date.isKnown &&
            location.isBlank() && description.isBlank()

    companion object {
        fun newId(): String = UUID.randomUUID().toString()

        /**
         * Newest first by when it *happened*, which is what a list of
         * occasions is read by - a wedding from 2009 entered yesterday
         * belongs below last summer's trip. A month or a day nobody knows
         * sorts as the start of the year or month. Events with no date at
         * all go last, newest-entered first, and so do ties.
         */
        val NEWEST_FIRST: Comparator<EventEntity> =
            compareByDescending<EventEntity> { it.date.isKnown }
                .thenByDescending { it.date.year ?: 0 }
                .thenByDescending { it.date.month ?: 0 }
                .thenByDescending { it.date.day ?: 0 }
                .thenByDescending { it.addedAt }
    }
}
