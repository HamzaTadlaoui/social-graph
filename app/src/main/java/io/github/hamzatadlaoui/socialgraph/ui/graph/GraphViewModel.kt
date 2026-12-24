package io.github.hamzatadlaoui.socialgraph.ui.graph

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.graph.Edge
import io.github.hamzatadlaoui.socialgraph.graph.PeopleGraph
import io.github.hamzatadlaoui.socialgraph.graph.Point
import io.github.hamzatadlaoui.socialgraph.graph.radialLayout
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.ui.LookingAt
import io.github.hamzatadlaoui.socialgraph.ui.drawing.Viewport
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

/** Which ties to draw. Section 5.3 asks for a filter; these are the useful cuts. */
enum class TieFilter(@param:StringRes val label: Int) {
    ALL(R.string.filter_all),
    FAMILY(R.string.filter_family),
    SOCIAL(R.string.filter_social),
    WORK(R.string.filter_work);

    fun accepts(type: RelationshipType): Boolean = when (this) {
        ALL -> true
        FAMILY -> type.isFamily
        SOCIAL -> type == RelationshipType.FRIEND_OF ||
            type == RelationshipType.NEIGHBOUR_OF ||
            type == RelationshipType.KNOWS
        WORK -> type == RelationshipType.COWORKER_OF ||
            type == RelationshipType.EMPLOYER_OF ||
            type == RelationshipType.EMPLOYEE_OF
    }
}

/**
 * A person as drawn: where they sit, and how far out from the centre. [via]
 * and [viaType] are who they were reached through and the tie that did it,
 * for the same network told as a list: "Sister of Mourad".
 */
data class GraphNode(
    val person: PersonEntity,
    val at: Point,
    val depth: Int,
    val via: PersonEntity? = null,
    val viaType: RelationshipType? = null,
)

data class GraphState(
    val root: PersonEntity? = null,
    val nodes: List<GraphNode> = emptyList(),
    val edges: List<Edge> = emptyList(),
    /** Centred on somebody picked, rather than on "me". */
    val isRecentred: Boolean = false,
    val isEmpty: Boolean = true,
    val loaded: Boolean = false,
) {
    companion object {
        /** Everyone within [depth] of [root], each in their place around them. */
        fun of(
            root: PersonEntity,
            people: List<PersonEntity>,
            relationships: List<RelationshipEntity>,
            depth: Int,
            accepts: (RelationshipType) -> Boolean = { true },
        ): GraphState {
            val byId = people.associateBy { it.id }
            val graph = PeopleGraph.of(relationships)
            val network = graph.egoNetwork(root.id, depth, accepts)
            val places = radialLayout(network)
            return GraphState(
                root = root,
                nodes = network.ids.mapNotNull { id ->
                    val person = byId[id] ?: return@mapNotNull null
                    val via = network.reachedThrough[id]
                    GraphNode(
                        person = person,
                        at = places[id] ?: Point(0f, 0f),
                        depth = network.depth[id] ?: 0,
                        via = via?.let(byId::get),
                        viaType = via?.let { from -> graph.neighbours(from).firstOrNull { it.toId == id && accepts(it.type) }?.type },
                    )
                },
                edges = network.edges,
                isEmpty = relationships.isEmpty(),
                loaded = true,
            )
        }
    }
}

class GraphViewModel(
    repository: PeopleRepository,
    private val lookingAt: LookingAt = LookingAt(),
    work: CoroutineContext = Dispatchers.Default,
) : ViewModel() {

    val viewport = Viewport(nearest = 4f, furthest = 0.06f)

    var depth by mutableStateOf(2)
        private set

    var filter by mutableStateOf(TieFilter.ALL)
        private set

    private val settings = MutableStateFlow(depth to filter)

    val state: StateFlow<GraphState> = combine(
        repository.people(),
        repository.allRelationships(),
        lookingAt.centre,
        settings,
    ) { people, relationships, chosen, (depth, filter) ->
        val byId = people.associateBy { it.id }
        // Somebody picked who has been deleted since is nobody picked.
        val picked = byId[chosen]
        val me = people.firstOrNull { it.isMe }
        // Nobody in the database yet: nothing to draw and nothing to centre on.
        val root = picked ?: me ?: people.firstOrNull() ?: return@combine GraphState(loaded = true)

        GraphState.of(root, people, relationships, depth, filter::accepts)
            .copy(isRecentred = picked != null && picked.id != (me ?: people.first()).id)
    }.onEach { lookingAt.shown = LookingAt.Shown(it.root?.id, it.nodes.mapTo(LinkedHashSet()) { node -> node.person.id }) }
        .flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GraphState())

    fun centreOn(personId: String) {
        lookingAt.centre.value = personId
        viewport.reset()
    }

    /** Back to the default view - "me", or the first person, same as on first open. */
    fun uncentre() {
        lookingAt.centre.value = null
        viewport.reset()
    }

    fun onDepthChange(value: Int) {
        depth = value.coerceIn(MIN_DEPTH, MAX_DEPTH)
        settings.value = depth to filter
        viewport.reset()
    }

    fun onFilterChange(value: TieFilter) {
        filter = value
        settings.value = depth to value
        viewport.reset()
    }

    companion object {
        const val MIN_DEPTH = 1
        const val MAX_DEPTH = 6
    }
}
