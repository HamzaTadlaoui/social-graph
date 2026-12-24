package io.github.hamzatadlaoui.socialgraph.ui.gaps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.Trash
import io.github.hamzatadlaoui.socialgraph.data.aboutPerson
import io.github.hamzatadlaoui.socialgraph.data.plus
import io.github.hamzatadlaoui.socialgraph.data.withoutPerson
import io.github.hamzatadlaoui.socialgraph.graph.PeopleGraph
import io.github.hamzatadlaoui.socialgraph.model.Dismissed
import io.github.hamzatadlaoui.socialgraph.model.Gap
import io.github.hamzatadlaoui.socialgraph.model.GapKind
import io.github.hamzatadlaoui.socialgraph.model.TypedDate
import io.github.hamzatadlaoui.socialgraph.model.findGaps
import io.github.hamzatadlaoui.socialgraph.ui.Notices
import io.github.hamzatadlaoui.socialgraph.ui.person.About
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [about] and [aboutOther] are whose child and whose wife they are: what tells two of one name apart. */
data class GapQuestion(
    val gap: Gap,
    val person: PersonEntity,
    val other: PersonEntity?,
    val about: About? = null,
    val aboutOther: About? = null,
)

data class GapsState(val question: GapQuestion? = null, val left: Int = 0, val loaded: Boolean = false)

/**
 * One question at a time, over what is missing or cannot be true. "Later"
 * lasts until the screen is left; "never" is for good.
 */
class GapsViewModel(
    private val repository: PeopleRepository,
    // Null only in tests, which have no Context to remember anything in.
    private val dismissed: Dismissed? = null,
    private val notices: Notices? = null,
    private val trash: Trash? = null,
    work: CoroutineContext = Dispatchers.Default,
) : ViewModel() {

    private val skipped = MutableStateFlow<Set<String>>(emptySet())

    val state: StateFlow<GapsState> = combine(
        gapsOf(repository, dismissed),
        repository.people(),
        repository.allRelationships(),
        skipped,
    ) { gaps, people, ties, skipped ->
        val byId = people.associateBy { it.id }
        val open = gaps.filter { it.key !in skipped && it.personId in byId }
        GapsState(
            question = open.firstOrNull()?.let { gap ->
                val twice = gap.kind == GapKind.SAME_PERSON
                GapQuestion(
                    gap = gap,
                    person = byId.getValue(gap.personId),
                    other = gap.otherId?.let(byId::get),
                    about = if (twice) About.of(gap.personId, people, ties) else null,
                    aboutOther = if (twice && gap.otherId != null) About.of(gap.otherId, people, ties) else null,
                )
            },
            left = open.size,
            loaded = true,
        )
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GapsState())

    fun skip(gap: Gap) {
        skipped.value += gap.key
    }

    /** Not to be asked again: nobody knows, or they really are two people. */
    fun never(gap: Gap) {
        dismissed?.add(gap.key) ?: skip(gap)
    }

    /** Only a birth date that was read is ever saved; a year alone is kept too, and not asked again this time. */
    fun answer(question: GapQuestion, typed: String) {
        val read = TypedDate.read(typed) as? TypedDate.Read ?: return
        viewModelScope.launch {
            val person = repository.find(question.person.id) ?: return@launch
            repository.save(person.copy(birth = read.date))
            if (read.date.day == null) skip(question.gap)
        }
    }

    private var folding = false

    /** The two are one person: what is known about either is now known about the one that stays. */
    fun fold(question: GapQuestion) {
        val other = question.other ?: return
        if (folding) return
        folding = true
        viewModelScope.launch {
            val (kept, extra) = question.person.id to other.id
            val before = repository.everything()
            val both = before.aboutPerson(kept) + before.aboutPerson(extra)
            repository.fold(duplicateId = extra, keptId = kept)
            trash?.put(both)
            folding = false
            val name = question.person.fullName
            notices?.offerUndo({ it.getString(R.string.folded, name) }, settled = { trash?.empty() }) {
                // Only these two go back: whatever was done to anybody else meanwhile stays done.
                repository.replaceWith(both + repository.everything().withoutPerson(kept).withoutPerson(extra))
            }
        }
    }

    companion object {
        /** Hops enough to reach anyone who can be reached. */
        private const val EVERYONE = 1_000

        fun gapsOf(repository: PeopleRepository, dismissed: Dismissed? = null): Flow<List<Gap>> = combine(
            repository.people(),
            repository.allRelationships(),
            dismissed?.keys ?: MutableStateFlow(emptySet()),
        ) { people, ties, never ->
            val me = people.firstOrNull { it.isMe }
            val nearness = me?.let { PeopleGraph.of(ties).egoNetwork(it.id, EVERYONE).depth }.orEmpty()
            findGaps(people, ties, nearness).filter { it.key !in never }
        }

        fun birthdaysKnown(people: List<PersonEntity>, never: Set<String> = emptySet()): Pair<Int, Int> {
            val living = people.filter { !it.death.isKnown && (it.birth.day != null || Gap(GapKind.BIRTHDAY, it.id).key !in never) }
            return living.count { it.birth.day != null } to living.size
        }
    }
}
