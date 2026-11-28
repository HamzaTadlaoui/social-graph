package io.github.hamzatadlaoui.socialgraph.ui.person

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.model.FamilyNames
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.TieCategory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
 * down. Nobody else is given one - a new parent, partner or friend could be
 * from any family at all, and a mother's name is not usually passed on.
 * Shown on the "Create" row before anything is saved, and editable after.
 */
fun inheritedFamilyName(subject: PersonEntity?, type: RelationshipType): String =
    if (subject != null && type == RelationshipType.PARENT_OF && subject.effectiveGender == Gender.MAN) {
        subject.lastName.trim()
    } else {
        ""
    }

@OptIn(ExperimentalCoroutinesApi::class)
class AddRelationshipViewModel(
    private val repository: PeopleRepository,
    private val personId: String,
) : ViewModel() {

    var type by mutableStateOf(RelationshipType.FRIEND_OF)
        private set

    var customLabel by mutableStateOf("")
        private set

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _pendingPrompts = MutableStateFlow<List<FollowUpPrompt>>(emptyList())
    val pendingPrompts: StateFlow<List<FollowUpPrompt>> = _pendingPrompts.asStateFlow()

    private var onAllResolved: (() -> Unit)? = null

    /** Everyone but the person whose page we came from: nobody is their own cousin. */
    val matches: StateFlow<List<PersonEntity>> = _query
        .flatMapLatest { repository.search(it) }
        .map { people -> people.filterNot { it.id == personId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Whose page this was opened from - for the family name a new child of theirs takes. */
    val subject: StateFlow<PersonEntity?> = repository.person(personId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Which of the seven the current [type] falls under; see [TieCategory]. */
    val category: TieCategory get() = TieCategory.of(type)

    /**
     * The subject's gender, when it has not been recorded and is said here
     * instead - picking "father" rather than "mother" under Parent. Written
     * onto the subject along with the tie; a gender already recorded is
     * never overwritten from this screen.
     */
    var subjectGender by mutableStateOf<Gender?>(null)
        private set

    /** The gender a person created from the search box starts out with. */
    var newPersonGender by mutableStateOf(Gender.UNKNOWN)
        private set

    fun onTypeChange(type: RelationshipType) {
        this.type = type
    }

    /** Picking a category keeps the precise kind when it still fits, and otherwise starts from its default. */
    fun onCategoryChange(category: TieCategory) {
        if (type !in category.kinds) type = category.default
    }

    fun onSubjectGenderChange(gender: Gender) {
        subjectGender = if (subjectGender == gender) null else gender
    }

    fun onNewPersonGenderChange(gender: Gender) {
        newPersonGender = if (newPersonGender == gender) Gender.UNKNOWN else gender
    }

    /** The subject as this screen currently sees them: their record, plus a gender said here. */
    fun withPendingGender(subject: PersonEntity?): PersonEntity? {
        val said = subjectGender ?: return subject
        return if (subject != null && subject.gender == Gender.UNKNOWN) subject.copy(gender = said) else subject
    }

    private suspend fun recordSubjectGender() {
        val said = subjectGender ?: return
        val subject = repository.find(personId) ?: return
        if (subject.gender == Gender.UNKNOWN) repository.save(subject.copy(gender = said))
    }

    fun onCustomLabelChange(label: String) {
        customLabel = label
    }

    fun onQueryChange(text: String) {
        _query.value = text
    }

    fun linkTo(otherId: String, onLinked: () -> Unit) {
        viewModelScope.launch {
            recordSubjectGender()
            repository.link(personId, otherId, type, customLabel.trim())
            finishLinking(otherId, onLinked)
        }
    }

    /**
     * The other half of "adding a family should take one pass": if the person
     * is not in the database yet, they are created from the search box and tied
     * on in the same step.
     */
    fun createAndLink(name: String, onLinked: () -> Unit) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            recordSubjectGender()
            val subjectNow = repository.find(personId)
            val family = inheritedFamilyName(subjectNow, type)
            val (first, last) = FamilyNames.split(trimmed, family)
            // A father's Arabic family name comes down with his Latin one.
            val arabicFamily = if (family.isNotEmpty()) subjectNow?.arabicLastName?.trim().orEmpty() else ""
            val created = repository.save(
                PersonEntity(displayName = first, lastName = last, arabicLastName = arabicFamily, gender = newPersonGender),
            )
            repository.link(personId, created.id, type, customLabel.trim())
            finishLinking(created.id, onLinked)
        }
    }

    private suspend fun finishLinking(newPersonId: String, onLinked: () -> Unit) {
        val prompts = gatherFollowUps(newPersonId)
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
    private suspend fun gatherFollowUps(newPersonId: String): List<FollowUpPrompt> {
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
        viewModelScope.launch {
            repository.link(prompt.fromId, prompt.toId, RelationshipType.PARENT_OF)
            advancePrompt()
        }
    }

    fun declinePrompt(prompt: FollowUpPrompt) {
        advancePrompt()
    }

    private fun advancePrompt() {
        val remaining = _pendingPrompts.value.drop(1)
        _pendingPrompts.value = remaining
        if (remaining.isEmpty()) {
            onAllResolved?.invoke()
            onAllResolved = null
        }
    }
}
