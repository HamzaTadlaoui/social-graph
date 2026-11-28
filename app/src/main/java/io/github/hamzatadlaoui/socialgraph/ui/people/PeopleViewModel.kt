package io.github.hamzatadlaoui.socialgraph.ui.people

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.graph.Edge
import io.github.hamzatadlaoui.socialgraph.graph.NASAB_DEPTH
import io.github.hamzatadlaoui.socialgraph.graph.PeopleGraph
import io.github.hamzatadlaoui.socialgraph.graph.paternalLine
import io.github.hamzatadlaoui.socialgraph.model.Gender
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import io.github.hamzatadlaoui.socialgraph.model.Day
import io.github.hamzatadlaoui.socialgraph.model.UpcomingBirthday
import io.github.hamzatadlaoui.socialgraph.model.upcomingBirthdays
import java.util.Calendar
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
class PeopleViewModel(repository: PeopleRepository) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val people: StateFlow<List<PersonEntity>> = _query
        .flatMapLatest { repository.search(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Each person's father and grandfather by first name, for the "ibn"
     * line an Arabic list shows under a name - which is what tells three
     * Mohammeds apart. Only people with a known father appear.
     */
    val lineages: StateFlow<Map<String, List<PersonEntity>>> =
        combine(repository.allRelationships(), repository.people()) { relationships, everyone ->
            val graph = PeopleGraph(relationships.map { Edge(it.pairId, it.fromId, it.toId, it.type) })
            val byId = everyone.associateBy { it.id }
            val genderOf = { id: String -> byId[id]?.effectiveGender ?: Gender.UNKNOWN }
            everyone.associate { person ->
                person.id to paternalLine(graph, person.id, genderOf, NASAB_DEPTH).mapNotNull { byId[it] }
            }.filterValues { it.isNotEmpty() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /**
     * Birthdays in the next month, soonest first, with who they belong to.
     * Worked out against the day the list is opened; a list left open past
     * midnight catches up the next time the people change or it is reopened.
     */
    val birthdays: StateFlow<List<Pair<PersonEntity, UpcomingBirthday>>> = repository.people()
        .map { everyone ->
            val byId = everyone.associateBy { it.id }
            upcomingBirthdays(everyone.map { it.id to (it.birth to it.death) }, today())
                .mapNotNull { birthday -> byId[birthday.personId]?.let { it to birthday } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun today(): Day {
        val now = Calendar.getInstance()
        return Day(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))
    }

    fun onQueryChange(text: String) {
        _query.value = text
    }
}
