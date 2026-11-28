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
    val lineages: StateFlow<Map<String, List<String>>> =
        combine(repository.allRelationships(), repository.people()) { relationships, everyone ->
            val graph = PeopleGraph(relationships.map { Edge(it.pairId, it.fromId, it.toId, it.type) })
            val byId = everyone.associateBy { it.id }
            val genderOf = { id: String -> byId[id]?.effectiveGender ?: Gender.UNKNOWN }
            everyone.associate { person ->
                person.id to paternalLine(graph, person.id, genderOf, NASAB_DEPTH).mapNotNull { byId[it]?.displayName }
            }.filterValues { it.isNotEmpty() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun onQueryChange(text: String) {
        _query.value = text
    }
}
