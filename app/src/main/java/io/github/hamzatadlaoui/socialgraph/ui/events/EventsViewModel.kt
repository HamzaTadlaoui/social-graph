package io.github.hamzatadlaoui.socialgraph.ui.events

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.data.EventAttendeeEntity
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.model.Day
import io.github.hamzatadlaoui.socialgraph.model.Dismissed
import io.github.hamzatadlaoui.socialgraph.model.Occasion
import io.github.hamzatadlaoui.socialgraph.model.Occasions
import io.github.hamzatadlaoui.socialgraph.model.PeopleSearch
import io.github.hamzatadlaoui.socialgraph.ui.gaps.GapsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.coroutines.CoroutineContext

/** One date on the Calendar, with the people it is about already looked up. */
data class CalendarEntry(val occasion: Occasion, val people: List<PersonEntity>)

/**
 * The Calendar tab: every date coming up in the year ahead - birthdays,
 * memorials, anniversaries of ties, yearly events, a person's own dates and
 * events still to come - and under it every event recorded, newest first.
 * The search box narrows both.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EventsViewModel(
    private val repository: PeopleRepository,
    // Null only in tests, which have no Context to remember anything in.
    private val dismissed: Dismissed? = null,
    work: CoroutineContext = Dispatchers.Default,
    private val today: () -> Day = ::currentDay,
) : ViewModel() {

    var query by mutableStateOf("")
        private set

    private val term = MutableStateFlow("")

    val events: StateFlow<List<EventEntity>> = term
        .flatMapLatest { repository.searchEvents(it) }
        .map { it.sortedWith(EventEntity.NEWEST_FIRST) }
        .flowOn(work)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Null until the database has answered: a calendar that is still opening is not an empty one. */
    val upcoming: StateFlow<List<CalendarEntry>?> = combine(
        repository.people(),
        repository.allRelationships(),
        repository.events(),
        repository.personDates(),
        term,
    ) { people, ties, events, dates, term ->
        val byId = people.associateBy { it.id }
        Occasions.upcoming(people, ties, events, dates, today())
            .map { occasion -> CalendarEntry(occasion, occasion.people.mapNotNull { byId[it] }) }
            .filter { entry -> term.isBlank() || entry.matches(term) }
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** How many of the living have a whole birth date, out of how many, and how many questions there are in all. */
    data class Missing(val known: Int = 0, val of: Int = 0, val questions: Int = 0)

    val missing: StateFlow<Missing> = combine(
        repository.people(),
        GapsViewModel.gapsOf(repository, dismissed),
        dismissed?.keys ?: MutableStateFlow(emptySet()),
    ) { people, gaps, never ->
        val (known, of) = GapsViewModel.birthdaysKnown(people, never)
        Missing(known, of, gaps.size)
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Missing())

    fun onQueryChange(value: String) {
        query = value
        term.value = value
    }

    /**
     * Created blank and opened straight into its own screen - an event has
     * nothing that has to be picked first the way a document's file does, so
     * there is nothing to gate creating it on. [attendeeId], when given,
     * marks that person present from the start - the profile's own "Add
     * event" button arrives this way.
     */
    fun createDraft(attendeeId: String? = null, onDone: (EventEntity) -> Unit) {
        if (creating) return
        creating = true
        viewModelScope.launch {
            try {
                val created = repository.saveEvent(EventEntity())
                if (attendeeId != null) {
                    repository.attend(EventAttendeeEntity(eventId = created.id, personId = attendeeId))
                }
                onDone(created)
            } finally {
                creating = false
            }
        }
    }

    /** Two quick taps are one event. */
    private var creating = false

    private fun CalendarEntry.matches(term: String): Boolean =
        PeopleSearch.matches(occasion.label, term) ||
            people.any { person ->
                listOf(person.fullName, person.shownName(arabic = true), person.nickname).any { PeopleSearch.matches(it, term) }
            }
}

/** Today on the phone's own calendar. */
fun currentDay(): Day {
    val now = Calendar.getInstance()
    return Day(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))
}
