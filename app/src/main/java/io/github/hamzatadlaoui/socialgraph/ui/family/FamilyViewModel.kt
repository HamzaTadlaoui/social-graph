package io.github.hamzatadlaoui.socialgraph.ui.family

import kotlinx.coroutines.flow.flowOn
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import io.github.hamzatadlaoui.socialgraph.ui.drawing.Viewport
import io.github.hamzatadlaoui.socialgraph.ui.LookingAt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.graph.PeopleGraph
import io.github.hamzatadlaoui.socialgraph.graph.TreePlace
import io.github.hamzatadlaoui.socialgraph.graph.familyTree
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** A box in the tree: where it goes, and who is in it. */
data class TreeNode(val person: PersonEntity, val place: TreePlace)

data class FamilyState(
    val root: PersonEntity? = null,
    val nodes: List<TreeNode> = emptyList(),
    val couples: List<Pair<String, String>> = emptyList(),
    val descents: List<Pair<String, String>> = emptyList(),
    val isRecentred: Boolean = false,
    /** Nobody's parents, partner or children have been recorded yet. */
    val isEmpty: Boolean = true,
    val loaded: Boolean = false,
) {
    companion object {
        /** The tree around [root] among [people]; also what a picture to send is drawn from. */
        fun of(root: PersonEntity, people: List<PersonEntity>, ties: List<RelationshipEntity>, generations: Int): FamilyState {
            val tree = familyTree(PeopleGraph.of(ties), root.id, up = generations, down = generations)
            val byId = people.associateBy { it.id }
            return FamilyState(
                root = root,
                nodes = tree.places.mapNotNull { place -> byId[place.id]?.let { TreeNode(it, place) } },
                couples = tree.couples,
                descents = tree.descents,
                isEmpty = ties.none { it.type.isFamily },
                loaded = true,
            )
        }
    }
}

class FamilyViewModel(
    repository: PeopleRepository,
    private val lookingAt: LookingAt = LookingAt(),
    work: CoroutineContext = Dispatchers.Default,
) : ViewModel() {

    val viewport = Viewport(nearest = 3f, furthest = 0.06f)

    /** How many generations either way; section 5.4's depth control. */
    var generations by mutableStateOf(2)
        private set

    private val depth = MutableStateFlow(generations)

    val state: StateFlow<FamilyState> = combine(
        repository.people(),
        repository.allRelationships(),
        lookingAt.centre,
        depth,
    ) { people, relationships, chosen, depth ->
        val picked = people.firstOrNull { it.id == chosen }
        val me = people.firstOrNull { it.isMe }
        val root = picked ?: me ?: people.firstOrNull() ?: return@combine FamilyState(loaded = true)
        FamilyState.of(root, people, relationships, depth)
            .copy(isRecentred = picked != null && picked.id != (me ?: people.first()).id)
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FamilyState())

    fun rootOn(personId: String) {
        lookingAt.centre.value = personId
        viewport.reset()
    }

    fun uncentre() {
        lookingAt.centre.value = null
        viewport.reset()
    }

    fun onGenerationsChange(value: Int) {
        generations = value.coerceIn(MIN_GENERATIONS, MAX_GENERATIONS)
        depth.value = generations
        viewport.reset()
    }

    companion object {
        const val MIN_GENERATIONS = 1
        const val MAX_GENERATIONS = 6
    }
}
