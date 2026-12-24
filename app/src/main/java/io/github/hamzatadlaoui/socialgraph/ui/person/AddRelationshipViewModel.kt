package io.github.hamzatadlaoui.socialgraph.ui.person

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.model.FamilyNames
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.Kin
import io.github.hamzatadlaoui.socialgraph.ui.Notices
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Which of the situations worth double-checking a [FollowUpPrompt] is about. */
enum class FollowUpKind { CHILD_OF_PARTNER, PARTNER_PARENT_OF, PARENT_OF_SIBLING }

/**
 * A partnership still going, in whatever flavour it was recorded - the follow-up
 * prompts care that someone is a current partner, not which word was used for it.
 */
private val CURRENT_PARTNER_TYPES =
    setOf(RelationshipType.PARTNER_OF, RelationshipType.SPOUSE_OF, RelationshipType.FIANCE_OF)

/**
 * A question worth asking right after a tie is recorded, because the tie
 * just added makes another one likely. Answering yes records that one too;
 * answering no simply moves on - nothing is inferred without being asked.
 */
data class FollowUpPrompt(
    val kind: FollowUpKind,
    val candidateName: String,
    val newPersonName: String,
    /** Recorded as `repository.link(fromId, toId, PARENT_OF)` if confirmed. */
    val fromId: String,
    val toId: String,
)

/**
 * The family name a person created from [subject]'s page starts out with:
 * a father's, for a child of his, since that is the name a family passes
 * down - or her husband's, for a child of hers - and the same name shared
 * the other way, for a man's own father and anyone's brothers and sisters.
 * Nobody else is given one: a new mother, wife or friend could be from any
 * family at all. Shown on the button before anything is saved.
 */
fun inheritedFamilyName(
    subject: PersonEntity?,
    type: RelationshipType,
    newGender: Gender = Gender.UNKNOWN,
    husband: PersonEntity? = null,
): String = when {
    subject == null -> ""
    type == RelationshipType.PARENT_OF && subject.effectiveGender == Gender.MAN -> subject.lastName.trim()
    type == RelationshipType.PARENT_OF -> husband?.lastName?.trim().orEmpty()
    type == RelationshipType.CHILD_OF && newGender == Gender.MAN -> subject.lastName.trim()
    type == RelationshipType.SIBLING_OF || type == RelationshipType.TWIN_OF -> subject.lastName.trim()
    else -> ""
}

/**
 * Adding the people around one person: first what they are to them, then who
 * they are. The screen stays open for the next one - a family is rarely one
 * brother - until whoever is adding says they are done.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AddRelationshipViewModel(
    private val repository: PeopleRepository,
    private val personId: String,
    private val notices: Notices? = null,
) : ViewModel() {

    /** What the next person is to this one; null while that is being asked. */
    var kin by mutableStateOf<Kin?>(null)
        private set

    val type: RelationshipType get() = kin?.type ?: RelationshipType.FRIEND_OF

    var customLabel by mutableStateOf("")
        private set

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _pendingPrompts = MutableStateFlow<List<FollowUpPrompt>>(emptyList())
    val pendingPrompts: StateFlow<List<FollowUpPrompt>> = _pendingPrompts.asStateFlow()

    private var onAllResolved: (() -> Unit)? = null

    /** Whose page this was opened from. */
    val subject: StateFlow<PersonEntity?> = repository.person(personId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Who is already recorded as what, so the buttons can say so: "Father: Mourad". */
    val already: StateFlow<Map<Kin, List<PersonEntity>>> =
        combine(repository.relationshipsOf(personId), repository.people()) { ties, people ->
            val byId = people.associateBy { it.id }
            Kin.entries.associateWith { kin ->
                ties.filter { it.type == kin.type }.mapNotNull { byId[it.toId] }.distinctBy { it.id }
                    .filter { kin.gender == Gender.UNKNOWN || it.effectiveGender == kin.gender }
            }.filterValues { it.isNotEmpty() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /**
     * Who the name being typed may already belong to: everyone but the
     * person whose page this is, and those who already are what is being
     * added. For a father, women last - rather than left out, since what is
     * recorded may be what is wrong.
     */
    val matches: StateFlow<List<PersonEntity>> = combine(
        _query.flatMapLatest { repository.search(it) },
        already,
        snapshotFlow { kin },
    ) { people, already, kin ->
        val done = kin?.let { already[it] }.orEmpty().mapTo(HashSet()) { it.id }
        people.filterNot { it.id == personId || it.id in done }
            .sortedBy { kin != null && kin.gender != Gender.UNKNOWN && it.effectiveGender != Gender.UNKNOWN && it.effectiveGender != kin.gender }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The family name a new person would get if none is typed; see [inheritedFamilyName]. */
    val familyName: StateFlow<String> = combine(subject, already, snapshotFlow { kin }) { subject, already, kin ->
        familyNameFor(subject, kin, already[Kin.HUSBAND].orEmpty())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    private fun familyNameFor(subject: PersonEntity?, kin: Kin?, husbands: List<PersonEntity>): String =
        if (kin == null) "" else inheritedFamilyName(subject, kin.type, kin.gender, husbands.singleOrNull())

    val familyNames: StateFlow<List<String>> = repository.people()
        .map { people -> FamilyNames.ranked(people.map { it.lastName }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun choose(kin: Kin?) {
        this.kin = kin
        _query.value = ""
        customLabel = ""
    }

    fun onCustomLabelChange(label: String) {
        customLabel = label
    }

    fun onQueryChange(text: String) {
        _query.value = text
    }

    /** One at a time: a second tap while the first is being written would add a second person of the same name. */
    private var writing = false

    private fun write(block: suspend () -> Unit) {
        if (writing) return
        writing = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                writing = false
            }
        }
    }

    fun linkTo(otherId: String, onLinked: () -> Unit) = write {
        val kin = kin ?: return@write
        val other = repository.find(otherId) ?: return@write
        // Saying someone is the mother says she is a woman, unless that has been said already.
        if (kin.gender != Gender.UNKNOWN && other.effectiveGender == Gender.UNKNOWN) repository.save(other.copy(gender = kin.gender))
        record(kin, other, onLinked)
    }

    /**
     * The other half of "adding a family should take one pass": if the person
     * is not in the database yet, they are created from the search box and tied
     * on in the same step.
     */
    fun createAndLink(name: String, onLinked: () -> Unit) = write {
        val kin = kin ?: return@write
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return@write
        val subjectNow = repository.find(personId)
        val (people, _) = repository.snapshot()
        val husbands = repository.relationshipsOf(personId).first().filter { it.type == RelationshipType.SPOUSE_OF }
            .mapNotNull { repository.find(it.toId) }.filter { it.effectiveGender == Gender.MAN }
        val family = familyNameFor(subjectNow, kin, husbands)
        val (first, last) = FamilyNames.splitKnown(trimmed, family, people.map { it.lastName })
        // The Arabic family name comes along with the Latin one.
        val arabicFamily = listOfNotNull(subjectNow).plus(husbands)
            .firstOrNull { last.isNotEmpty() && FamilyNames.fold(it.lastName) == FamilyNames.fold(last) }?.arabicLastName?.trim().orEmpty()
        val created = repository.save(
            PersonEntity(displayName = first, lastName = last, arabicLastName = arabicFamily, gender = kin.gender),
        )
        record(kin, created, onLinked)
    }

    private suspend fun record(kin: Kin, other: PersonEntity, onLinked: () -> Unit) {
        if (!repository.link(personId, other.id, kin.type, customLabel.trim())) {
            // Already so, or it would make somebody their own grandfather.
            notices?.say(R.string.tie_not_possible, other.fullName)
            return
        }
        val prompts = gatherFollowUps(other.id, kin.type)
        choose(null)
        if (prompts.isEmpty()) {
            onLinked()
        } else {
            onAllResolved = onLinked
            _pendingPrompts.value = prompts
        }
    }

    /**
     * The tie just recorded makes one more worth asking about, in the three
     * cases where adding it usually leaves a gap: a new child whose other
     * parent might be the subject's partner, a new partner who might also
     * parent the subject's children, or a new sibling who shares the
     * subject's recorded parent too.
     */
    private suspend fun gatherFollowUps(newPersonId: String, type: RelationshipType): List<FollowUpPrompt> {
        val newPerson = repository.find(newPersonId) ?: return emptyList()
        val subjectTies = repository.relationshipsOf(personId).first()
        val newPersonTies = repository.relationshipsOf(newPersonId).first()

        fun candidates(subjectTypes: Set<RelationshipType>, alreadyType: RelationshipType) =
            subjectTies.filter { it.type in subjectTypes }
                .map { it.toId }
                .distinct()
                .filterNot { id -> newPersonTies.any { it.type == alreadyType && it.toId == id } }

        return when (type) {
            RelationshipType.PARENT_OF -> candidates(CURRENT_PARTNER_TYPES, RelationshipType.CHILD_OF)
                .mapNotNull { partnerId ->
                    val partner = repository.find(partnerId) ?: return@mapNotNull null
                    FollowUpPrompt(
                        kind = FollowUpKind.CHILD_OF_PARTNER,
                        candidateName = partner.displayName,
                        newPersonName = newPerson.displayName,
                        fromId = partnerId,
                        toId = newPersonId,
                    )
                }
            RelationshipType.PARTNER_OF, RelationshipType.SPOUSE_OF, RelationshipType.FIANCE_OF ->
                candidates(setOf(RelationshipType.PARENT_OF), RelationshipType.PARENT_OF)
                .mapNotNull { childId ->
                    val child = repository.find(childId) ?: return@mapNotNull null
                    FollowUpPrompt(
                        kind = FollowUpKind.PARTNER_PARENT_OF,
                        candidateName = child.displayName,
                        newPersonName = newPerson.displayName,
                        fromId = newPersonId,
                        toId = childId,
                    )
                }
            RelationshipType.SIBLING_OF, RelationshipType.TWIN_OF ->
                candidates(setOf(RelationshipType.CHILD_OF), RelationshipType.CHILD_OF)
                .mapNotNull { parentId ->
                    val parent = repository.find(parentId) ?: return@mapNotNull null
                    FollowUpPrompt(
                        kind = FollowUpKind.PARENT_OF_SIBLING,
                        candidateName = parent.displayName,
                        newPersonName = newPerson.displayName,
                        fromId = parentId,
                        toId = newPersonId,
                    )
                }
            else -> emptyList()
        }
    }

    fun confirmPrompt(prompt: FollowUpPrompt) {
        if (!answered(prompt)) return
        viewModelScope.launch {
            repository.link(prompt.fromId, prompt.toId, RelationshipType.PARENT_OF)
            finishIfAnswered()
        }
    }

    fun declinePrompt(prompt: FollowUpPrompt) {
        if (answered(prompt)) finishIfAnswered()
    }

    /** Only the question on screen can be answered: the second of two quick taps is not an answer to the next one. */
    private fun answered(prompt: FollowUpPrompt): Boolean {
        val asked = _pendingPrompts.value
        if (asked.firstOrNull() != prompt) return false
        _pendingPrompts.value = asked.drop(1)
        return true
    }

    private fun finishIfAnswered() {
        if (_pendingPrompts.value.isEmpty()) {
            onAllResolved?.invoke()
            onAllResolved = null
        }
    }
}
