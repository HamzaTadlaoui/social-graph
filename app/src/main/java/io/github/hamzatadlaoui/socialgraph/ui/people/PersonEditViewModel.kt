package io.github.hamzatadlaoui.socialgraph.ui.people

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.data.aboutPerson
import io.github.hamzatadlaoui.socialgraph.model.CropBox
import io.github.hamzatadlaoui.socialgraph.model.FamilyNames
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.TypedDate
import io.github.hamzatadlaoui.socialgraph.ui.Remover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The state of the one form in the app. [born] is held as the text the user
 * typed and only turned into a date on the way to the database, so that
 * "1974" is as easy to enter as a full date - section 7.
 *
 * Kept as text in the screen's saved state too, which is what lets a form
 * half filled in be there still when Android has closed the app meanwhile.
 */
data class PersonForm(
    val displayName: String = "",
    val lastName: String = "",
    val arabicName: String = "",
    val arabicLastName: String = "",
    val nickname: String = "",
    val pronouns: String = "",
    val gender: Gender = Gender.UNKNOWN,
    val born: String = "",
    val died: String = "",
    val address: String = "",
    val occupation: String = "",
    val notes: String = "",
    val photo: String = "",
    val isMe: Boolean = false,
) {
    val canSave: Boolean
        get() = displayName.isNotBlank() &&
            TypedDate.read(born) != TypedDate.Unreadable && TypedDate.read(died) != TypedDate.Unreadable

    /** Something in here that the short form does not show. */
    val hasDetails: Boolean
        get() = listOf(arabicName, arabicLastName, nickname, pronouns, died, address, occupation, notes).any { it.isNotBlank() }

    fun packed(): ArrayList<String> = arrayListOf(
        displayName, lastName, arabicName, arabicLastName, nickname, pronouns, gender.name,
        born, died, address, occupation, notes, photo, isMe.toString(),
    )

    companion object {
        fun unpacked(from: List<String>): PersonForm? = from.takeIf { it.size == 14 }?.let {
            PersonForm(
                it[0], it[1], it[2], it[3], it[4], it[5], Gender.fromName(it[6]),
                it[7], it[8], it[9], it[10], it[11], it[12], it[13].toBoolean(),
            )
        }
    }
}

/**
 * A family name worth offering because it belongs to one of this person's
 * parents. [isFather] puts it first and words it as "father's"; otherwise it
 * is named after the parent, since the app has not been told which one the
 * father is.
 */
data class ParentFamilyName(val parentName: String, val familyName: String, val isFather: Boolean)

class PersonEditViewModel(
    private val repository: PeopleRepository,
    private val photos: PhotoStore,
    private val personId: String?,
    private val saved: SavedStateHandle = SavedStateHandle(),
    private val remover: Remover = Remover(repository, null, null),
    /** What was typed into a search that found nobody, for a new person. */
    private val startingName: String = "",
) : ViewModel() {

    var form by mutableStateOf(PersonForm())
        private set

    /** The form as it was opened, to tell whether there is anything to lose by leaving it. */
    private var opened = PersonForm()

    val isChanged: Boolean get() = form != opened

    private fun set(form: PersonForm) {
        this.form = form
        saved[KEY_FORM] = form.packed()
    }

    /** Null until an existing person has been read; new people never load one. */
    private var existing: PersonEntity? = null

    /**
     * Photos copied in while this form was open. None of them belongs to
     * anyone until Save, so whichever of them is not the one saved - or all
     * of them, if the form is left without saving - is deleted rather than
     * left behind. The person's *saved* photo is only ever deleted by Save
     * itself: picking a new one and then backing out keeps the old face.
     */
    private val picked = saved.get<ArrayList<String>>(KEY_PICKED).orEmpty().toMutableList()

    private fun rememberPicked() {
        saved[KEY_PICKED] = ArrayList(picked)
    }

    /** A photo just picked, waiting to be framed, or null when nothing is. */
    var framing by mutableStateOf<String?>(null)
        private set

    val isNew: Boolean get() = personId == null

    /** Every family name already in use, most used first, for the chips under the field. */
    val familyNames: StateFlow<List<String>> = repository.people()
        .map { people -> FamilyNames.ranked(people.filterNot { it.id == personId }.map { it.lastName }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** This person's parents' family names, the father's first when he is known. */
    val parentFamilyNames: StateFlow<List<ParentFamilyName>> = parentsFlow()
        .map { parents -> parentFamilyNames(parents) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The same two, for the family name in Arabic script. */
    val arabicFamilyNames: StateFlow<List<String>> = repository.people()
        .map { people -> FamilyNames.ranked(people.filterNot { it.id == personId }.map { it.arabicLastName }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val parentArabicFamilyNames: StateFlow<List<ParentFamilyName>> = parentsFlow()
        .map { parents -> parentFamilyNames(parents) { it.arabicLastName } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        val typed = saved.get<ArrayList<String>>(KEY_FORM)?.let(PersonForm::unpacked)
        if (typed != null) form = typed
        viewModelScope.launch {
            val person = personId?.let { repository.find(it) }
            if (person != null) {
                existing = person
                opened = PersonForm(
                    displayName = person.displayName,
                    lastName = person.lastName,
                    arabicName = person.arabicName,
                    arabicLastName = person.arabicLastName,
                    nickname = person.nickname,
                    pronouns = person.pronouns,
                    gender = person.gender,
                    born = person.birth.typed(),
                    died = person.death.typed(),
                    address = person.address,
                    occupation = person.occupation,
                    notes = person.notes,
                    photo = person.photo,
                    isMe = person.isMe,
                )
                if (typed == null) form = opened
            } else if (typed == null && startingName.isNotBlank()) {
                val known = repository.snapshot().first.map { it.lastName }
                val (first, last) = FamilyNames.splitKnown(startingName, "", known)
                set(form.copy(displayName = first, lastName = last))
            }
        }
    }

    private fun parentsFlow(): Flow<List<PersonEntity>> {
        val id = personId ?: return flowOf(emptyList())
        return combine(repository.relationshipsOf(id), repository.people()) { ties, people ->
            val byId = people.associateBy { it.id }
            ties.filter { it.type == RelationshipType.CHILD_OF }
                .mapNotNull { byId[it.toId] }
                .distinctBy { it.id }
        }
    }

    fun update(change: (PersonForm) -> PersonForm) = set(change(form))

    /**
     * Copies the picked photo in - turned the right way up and brought down
     * to a sensible size on the way, see [PhotoStore.save] - and opens it for
     * framing. The form only points at it once framing is done or skipped.
     */
    fun onPhotoPicked(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) { photos.save(uri) } ?: return@launch
            picked += name
            rememberPicked()
            framing = name
        }
    }

    /** Keeps the square the user framed - [box] in fractions of the picture - as their photo. */
    fun onFramed(box: CropBox) {
        val source = framing ?: return
        framing = null
        viewModelScope.launch {
            val cropped = withContext(Dispatchers.IO) { photos.cropTo(source, box) }
            if (cropped != null) {
                picked += cropped
                rememberPicked()
                set(form.copy(photo = cropped))
            } else {
                set(form.copy(photo = source))
            }
        }
    }

    /** Keeps the photo as it came, centre-cropped wherever it is shown the way it always was. */
    fun onFramingSkipped() {
        val source = framing ?: return
        framing = null
        set(form.copy(photo = source))
    }

    fun onFramingCancelled() {
        framing = null
    }

    fun removePhoto() = set(form.copy(photo = ""))

    /** One Save at a time: two quick taps on a new person were two new people. */
    private var saving = false

    fun save(onSaved: (String) -> Unit) {
        if (!form.canSave || saving) return
        saving = true
        viewModelScope.launch {
            // Only one person can be "you", so marking someone unmarks whoever
            // held it before.
            if (form.isMe) {
                repository.clearMe(existing?.id)
            }
            // Read again rather than taken from when the form was opened:
            // something else may have been saved on them since.
            val current = existing?.let { repository.find(it.id) ?: it }
            val previousPhoto = current?.photo.orEmpty()
            val person = (current ?: PersonEntity(displayName = "")).copy(
                displayName = form.displayName.trim(),
                lastName = form.lastName.trim(),
                arabicName = form.arabicName.trim(),
                arabicLastName = form.arabicLastName.trim(),
                nickname = form.nickname.trim(),
                pronouns = form.pronouns.trim(),
                gender = form.gender,
                birth = TypedDate.read(form.born).dateOrUnknown,
                death = TypedDate.read(form.died).dateOrUnknown,
                address = form.address.trim(),
                occupation = form.occupation.trim(),
                notes = form.notes,
                photo = form.photo,
                isMe = form.isMe,
            )
            val saved = repository.save(person)
            existing = saved
            // Only now is the old face safe to let go of: the new one is on
            // the person, in the database.
            val unused = picked.filter { it != saved.photo } +
                listOfNotNull(previousPhoto.takeIf { it.isNotEmpty() && it != saved.photo })
            picked.clear()
            rememberPicked()
            opened = form
            withContext(Dispatchers.IO) { unused.forEach(photos::delete) }
            onSaved(saved.id)
            saving = false
        }
    }

    /** Takes them away, ties and all, with the way back on offer at the bottom of the screen. */
    fun delete(onDeleted: () -> Unit) {
        val person = existing ?: return onDeleted()
        viewModelScope.launch {
            remover.remove(
                rows = { it.aboutPerson(person.id) },
                words = { it.getString(R.string.removed_person, person.fullName) },
            ) { repository.delete(person) }
            onDeleted()
        }
    }

    /** Left without saving: every photo copied in for this form is nobody's. */
    override fun onCleared() {
        picked.forEach(photos::delete)
        picked.clear()
    }

    companion object {
        private const val KEY_FORM = "form"
        private const val KEY_PICKED = "picked"

        /**
         * The father's name alone when he is known and has one - that is the
         * name a family passes down. Otherwise each parent's, named after
         * them, since the app cannot tell which of them the father is.
         */
        fun parentFamilyNames(
            parents: List<PersonEntity>,
            familyName: (PersonEntity) -> String = { it.lastName },
        ): List<ParentFamilyName> {
            val fathers = parents.filter { it.effectiveGender == Gender.MAN }
            val father = fathers.singleOrNull()
            if (father != null) {
                val name = familyName(father).trim()
                return if (name.isEmpty()) {
                    emptyList()
                } else {
                    listOf(ParentFamilyName(father.displayName, name, isFather = true))
                }
            }
            return parents.filter { familyName(it).isNotBlank() && it.effectiveGender != Gender.WOMAN }
                .ifEmpty { parents.filter { familyName(it).isNotBlank() } }
                .map { ParentFamilyName(it.displayName, familyName(it).trim(), isFather = false) }
                .distinctBy { FamilyNames.fold(it.familyName) }
        }
    }
}
