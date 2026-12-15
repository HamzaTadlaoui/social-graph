package io.github.hamzatadlaoui.socialgraph.ui.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.data.merge
import io.github.hamzatadlaoui.socialgraph.graph.Candidate
import io.github.hamzatadlaoui.socialgraph.graph.DuplicatePair
import io.github.hamzatadlaoui.socialgraph.graph.Edge
import io.github.hamzatadlaoui.socialgraph.graph.Kinship
import io.github.hamzatadlaoui.socialgraph.graph.NetworkInsights
import io.github.hamzatadlaoui.socialgraph.graph.PeopleGraph
import io.github.hamzatadlaoui.socialgraph.graph.findDuplicates
import io.github.hamzatadlaoui.socialgraph.graph.impliedKin
import io.github.hamzatadlaoui.socialgraph.graph.networkInsights
import io.github.hamzatadlaoui.socialgraph.model.Dated
import io.github.hamzatadlaoui.socialgraph.model.Occasion
import io.github.hamzatadlaoui.socialgraph.model.OccasionKind
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.Today
import io.github.hamzatadlaoui.socialgraph.model.upcomingOccasions
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One stop on a path: who, and the tie that led here from the stop before. */
data class ConnectionStep(
    val person: PersonEntity,
    val type: RelationshipType?,
    val customLabel: String,
)

data class Connection(
    val steps: List<ConnectionStep>,
    /** "Cousin", "Grandparent"... when the app can name the relation outright. */
    val kinship: Kinship?,
) {
    val hops: Int get() = steps.size - 1
}

data class DuplicateSuggestion(
    val first: PersonEntity,
    val second: PersonEntity,
    val pair: DuplicatePair,
)

data class UpcomingItem(val occasion: Occasion, val person: PersonEntity, val other: PersonEntity?)

data class DiscoverState(
    val people: List<PersonEntity> = emptyList(),
    val from: PersonEntity? = null,
    val to: PersonEntity? = null,
    /** Null until both ends are chosen; an empty-step result means "not connected". */
    val connection: Connection? = null,
    val upcoming: List<UpcomingItem> = emptyList(),
    val insights: NetworkInsights? = null,
    val duplicates: List<DuplicateSuggestion> = emptyList(),
) {
    val peopleById: Map<String, PersonEntity> by lazy { people.associateBy { it.id } }
}

/**
 * The tools that look across the whole database rather than at one person:
 * how are these two connected, what is coming up, what shape is the network,
 * and who has been entered twice.
 */
class DiscoverViewModel(
    private val repository: PeopleRepository,
    private val today: () -> Today = ::systemToday,
) : ViewModel() {

    private val fromId = MutableStateFlow<String?>(null)
    private val toId = MutableStateFlow<String?>(null)
    private val dismissed = MutableStateFlow<Set<Set<String>>>(emptySet())

    val state: StateFlow<DiscoverState> = combine(
        repository.people(),
        repository.allRelationships(),
        fromId,
        toId,
        dismissed,
    ) { people, ties, from, to, hidden -> build(people, ties, from, to, hidden) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverState())

    fun chooseFrom(id: String?) { fromId.value = id }

    fun chooseTo(id: String?) { toId.value = id }

    fun swap() {
        val current = state.value
        fromId.value = current.to?.id
        toId.value = current.from?.id
    }

    fun dismiss(pair: DuplicatePair) {
        dismissed.value = dismissed.value + setOf(setOf(pair.firstId, pair.secondId))
    }

    /** Folds [dropId] into [keepId]; the duplicate list refreshes by itself. */
    fun merge(keepId: String, dropId: String) {
        viewModelScope.launch { repository.merge(keepId, dropId) }
    }

    private fun build(
        people: List<PersonEntity>,
        ties: List<RelationshipEntity>,
        chosenFrom: String?,
        chosenTo: String?,
        hidden: Set<Set<String>>,
    ): DiscoverState {
        val byId = people.associateBy { it.id }
        val edges = ties.map { Edge(it.pairId, it.fromId, it.toId, it.type) }
        val graph = PeopleGraph(edges)

        // "How am I connected to...?" is the usual question, so start from me.
        val from = byId[chosenFrom] ?: people.firstOrNull { it.isMe }
        val to = byId[chosenTo]

        val connection = if (from != null && to != null && from.id != to.id) {
            val byRow = ties.associateBy { it.pairId to it.fromId }
            val path = graph.shortestPath(from.id, to.id)
            Connection(
                steps = if (path.isEmpty()) emptyList() else
                    listOf(ConnectionStep(from, null, "")) + path.mapNotNull { edge ->
                        val person = byId[edge.toId] ?: return@mapNotNull null
                        ConnectionStep(person, edge.type, byRow[edge.pairId to edge.fromId]?.customLabel.orEmpty())
                    },
                kinship = impliedKin(graph, from.id).firstOrNull { it.personId == to.id }?.kinship,
            )
        } else null

        val linked = edges.map { setOf(it.fromId, it.toId) }.toSet()
        val duplicates = findDuplicates(
            people.map { Candidate(it.id, it.displayName, it.lastName, it.nickname, it.birth) },
            isLinked = { a, b -> setOf(a, b) in linked },
        ).filter { setOf(it.firstId, it.secondId) !in hidden }
            .mapNotNull { pair ->
                val a = byId[pair.firstId] ?: return@mapNotNull null
                val b = byId[pair.secondId] ?: return@mapNotNull null
                DuplicateSuggestion(a, b, pair)
            }

        return DiscoverState(
            people = people,
            from = from,
            to = to,
            connection = connection,
            upcoming = upcoming(people, ties, byId),
            insights = networkInsights(people.map { it.id }, edges),
            duplicates = duplicates,
        )
    }

    private fun upcoming(
        people: List<PersonEntity>,
        ties: List<RelationshipEntity>,
        byId: Map<String, PersonEntity>,
    ): List<UpcomingItem> {
        val dates = mutableListOf<Dated>()
        for (person in people) {
            if (person.death.isKnown) {
                dates += Dated(person.id, OccasionKind.REMEMBRANCE, person.death)
            } else {
                dates += Dated(person.id, OccasionKind.BIRTHDAY, person.birth)
            }
        }
        // A couple is one anniversary, not two: keep the row from the lower id.
        for (tie in ties) {
            val together = tie.type == RelationshipType.PARTNER_OF || tie.type == RelationshipType.SPOUSE_OF
            if (together && !tie.end.isKnown && tie.fromId < tie.toId) {
                dates += Dated(tie.fromId, OccasionKind.ANNIVERSARY, tie.start, otherId = tie.toId)
            }
        }
        return upcomingOccasions(dates, today(), withinDays = 90).mapNotNull { occasion ->
            val person = byId[occasion.personId] ?: return@mapNotNull null
            UpcomingItem(occasion, person, occasion.otherId?.let(byId::get))
        }
    }
}

fun systemToday(): Today {
    val now = Calendar.getInstance()
    return Today(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))
}
