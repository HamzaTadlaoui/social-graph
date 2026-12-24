package io.github.hamzatadlaoui.socialgraph.ui.person

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.DocumentEntity
import io.github.hamzatadlaoui.socialgraph.data.DocumentStore
import io.github.hamzatadlaoui.socialgraph.data.DocumentTagEntity
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.FactEntity
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonDateEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.TypedDate
import io.github.hamzatadlaoui.socialgraph.ui.Remover
import io.github.hamzatadlaoui.socialgraph.graph.Kinship
import io.github.hamzatadlaoui.socialgraph.graph.PeopleGraph
import io.github.hamzatadlaoui.socialgraph.graph.impliedKin
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import android.content.res.Resources
import android.net.Uri
import java.io.File
import androidx.annotation.StringRes
import io.github.hamzatadlaoui.socialgraph.graph.parentLineOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.hamzatadlaoui.socialgraph.graph.LINEAGE_DEPTH
import io.github.hamzatadlaoui.socialgraph.graph.fatherOf
import io.github.hamzatadlaoui.socialgraph.graph.paternalLine
import io.github.hamzatadlaoui.socialgraph.model.CropBox
import io.github.hamzatadlaoui.socialgraph.model.Gender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/** One tie, with the person at the other end of it already looked up. */
data class Tie(val relationship: RelationshipEntity, val other: PersonEntity)

/**
 * A relation the app worked out, and the person it runs through. [side] is
 * the gender of the parent it comes down through and [via] that of the person
 * it runs through, for the languages that name an uncle differently on each
 * side - see [Kinship.label].
 */
data class ImpliedTie(
    val other: PersonEntity,
    val kinship: Kinship,
    val through: PersonEntity?,
    val side: Gender = Gender.UNKNOWN,
    val via: Gender = Gender.UNKNOWN,
) {
    @get:StringRes
    val label: Int get() = kinship.label(other.effectiveGender, side, via)
}

/** A photo this person is tagged in, with the tag that marks their part of it. */
data class TaggedPhoto(val document: DocumentEntity, val tag: DocumentTagEntity)

class PersonProfileViewModel(
    private val repository: PeopleRepository,
    val personId: String,
    // Null only in tests: both need a real Context to even construct, which
    // a plain JVM test has no way to provide. Everything else on this view
    // model is exercised without them; only useTaggedPhotoAsProfile needs
    // them, and it is the one thing here that touches the filesystem rather
    // than the database, so it is the one thing this cannot cover.
    private val photos: PhotoStore? = null,
    private val files: DocumentStore? = null,
    private val remover: Remover = Remover(repository, null, null),
    private val saved: SavedStateHandle = SavedStateHandle(),
    work: CoroutineContext = Dispatchers.Default,
) : ViewModel() {

    /** Which section is open: remembered, so coming back from a relative's page is coming back to where one was. */
    var tab by mutableStateOf(ProfileTab.fromKey(saved.get<String>(KEY_TAB)))
        private set

    fun open(tab: ProfileTab) {
        this.tab = tab
        saved[KEY_TAB] = tab.key
    }

    /**
     * Everyone and every tie, once: four of the things on this page are
     * worked out from the whole family, and each used to read all of it and
     * put its own graph together on the main thread.
     */
    private data class Family(val people: Map<String, PersonEntity>, val ties: List<RelationshipEntity>, val graph: PeopleGraph)

    private val family = combine(repository.allRelationships(), repository.people()) { ties, people ->
        Family(people.associateBy { it.id }, ties, PeopleGraph.of(ties))
    }.flowOn(work).shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    val person: StateFlow<PersonEntity?> = repository.person(personId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * The ties nobody typed in but which follow from the ones that were - two
     * children of the same parent being siblings, and so on. Worked out from the
     * whole database rather than stored, so they can never go stale.
     */
    val implied: StateFlow<List<ImpliedTie>> = family.map { (byId, _, graph) ->
        impliedKin(graph, personId).mapNotNull { implied ->
            byId[implied.personId]?.let {
                val side = parentLineOf(graph, personId, implied)?.let { id -> byId[id]?.effectiveGender }
                val via = implied.throughId?.let { id -> byId[id]?.effectiveGender }
                ImpliedTie(
                    other = it,
                    kinship = implied.kinship,
                    through = byId[implied.throughId],
                    side = side ?: Gender.UNKNOWN,
                    via = via ?: Gender.UNKNOWN,
                )
            }
        }.sortedWith(compareBy({ it.kinship.ordinal }, { it.other.fullName.lowercase() }))
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Who they are, in words; see [About]. */
    val about: StateFlow<About?> = family.map { About.of(personId, it.people.values.toList(), it.ties) }
        .flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Every document this person has been tagged in - the other end of a tag. */
    val documents: StateFlow<List<DocumentEntity>> = repository.documentsOf(personId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Short categorised facts about this person - section 4.3. */
    val facts: StateFlow<List<FactEntity>> = repository.factsOf(personId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Every event this person was marked present at - fed onto the profile, not typed onto it. */
    val events: StateFlow<List<EventEntity>> = repository.eventsOf(personId)
        .map { it.sortedWith(EventEntity.NEWEST_FIRST) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Every image this person is tagged in, paired with the tag that marks
     * their part of it - what a "choose a photo from what they're tagged in"
     * picker offers. A document with no image behind it (a PDF, a recording)
     * has nothing to crop a face out of, so it never turns up here.
     */
    val taggedPhotos: StateFlow<List<TaggedPhoto>> =
        combine(repository.tagsOf(personId), repository.documentsOf(personId)) { tags, documents ->
            val byId = documents.associateBy { it.id }
            val found = tags.mapNotNull { tag ->
                byId[tag.documentId]?.takeIf { it.isImage }?.let { TaggedPhoto(it, tag) }
            }
            // Turned to match the picture as drawn, the way the picker shows
            // it and the way cropping it expects; see DocumentTagEntity.upright.
            withContext(Dispatchers.IO) {
                found.map { photo ->
                    val turn = files?.orientation(photo.document.fileName) ?: CropBox.ORIENTATION_NORMAL
                    photo.copy(tag = photo.tag.upright(turn))
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Father, grandfather and on up, nearest first, as far as fathers are
     * recorded - what an Arabic page reads as "ibn ... ibn ...". Empty when
     * no father is known; see [fatherOf] for what counts as knowing.
     */
    val lineage: StateFlow<List<PersonEntity>> = family.map { (byId, _, graph) ->
        paternalLine(graph, personId, { byId[it]?.effectiveGender ?: Gender.UNKNOWN }, LINEAGE_DEPTH).mapNotNull { byId[it] }
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * A picture waiting to be framed for this person: one just copied in from
     * the gallery or the camera ([copied], gone once it is framed), or a
     * tagged picture on the Files shelf, which stays where it is and starts
     * framed on the tag drawn round them ([region]).
     */
    data class PhotoToFrame(val source: File, val copied: String?, val region: CropBox?)

    var framing by mutableStateOf<PhotoToFrame?>(null)
        private set

    /** Copies a gallery photo (or a camera shot) in and opens it for framing; nothing changes on the person yet. */
    fun onPhotoPicked(uri: Uri?) {
        val photoStore = photos ?: return
        if (uri == null) return
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) { photoStore.save(uri) } ?: return@launch
            framing = PhotoToFrame(photoStore.file(name), copied = name, region = null)
        }
    }

    /** Crops the framed square out and makes it the person's photo. */
    fun onFramed(box: CropBox) {
        val photoStore = photos ?: return
        val picked = framing ?: return
        framing = null
        viewModelScope.launch {
            val cropped = withContext(Dispatchers.IO) { photoStore.cropTo(picked.source, box) }
            when {
                cropped != null -> {
                    setPhoto(cropped)
                    picked.copied?.let { withContext(Dispatchers.IO) { photoStore.delete(it) } }
                }
                // Could not crop: better the whole photo than none.
                picked.copied != null -> setPhoto(picked.copied)
            }
        }
    }

    /** Keeps the whole picture, centre-cropped wherever it is drawn. */
    fun onFramingSkipped() {
        val photoStore = photos ?: return
        val picked = framing ?: return
        framing = null
        viewModelScope.launch {
            // A tagged picture stays on the shelf; the photo is a copy of all of it.
            val name = picked.copied
                ?: withContext(Dispatchers.IO) { photoStore.cropTo(picked.source, CropBox(0f, 0f, 1f, 1f)) }
                ?: return@launch
            setPhoto(name)
        }
    }

    fun onFramingCancelled() {
        val picked = framing ?: return
        framing = null
        val copied = picked.copied ?: return
        viewModelScope.launch { withContext(Dispatchers.IO) { photos?.delete(copied) } }
    }

    fun removePhoto() {
        viewModelScope.launch { setPhoto("") }
    }

    /** The old file goes only once the person points at the new one. */
    private suspend fun setPhoto(name: String) {
        val current = person.value ?: repository.find(personId) ?: return
        val previous = current.photo
        if (previous == name) return
        repository.save(current.copy(photo = name))
        if (previous.isNotEmpty()) withContext(Dispatchers.IO) { photos?.delete(previous) }
    }

    val ties: StateFlow<List<Tie>> = family.map { (byId, ties, _) ->
        ties.filter { it.fromId == personId }
            .mapNotNull { tie -> byId[tie.toId]?.let { Tie(tie, it) } }
            .sortedBy { it.other.fullName.lowercase() }
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun unlink(tie: Tie) = remove(
        { all -> Contents(relationships = all.relationships.filter { it.pairId == tie.relationship.pairId }) },
        { it.getString(R.string.removed_tie, tie.other.fullName) },
    ) { repository.unlink(tie.relationship) }

    /** Every removal on this page goes through here, so every one of them can be taken back. */
    private fun remove(rows: (Contents) -> Contents, words: (Resources) -> String, delete: suspend () -> Unit) {
        viewModelScope.launch { remover.remove(rows, words, delete) }
    }

    /** When a tie began and, if it has, ended - typed the way every date in the app is. */
    fun setTieDates(tie: Tie, start: String, end: String) {
        viewModelScope.launch {
            repository.setTieDates(tie.relationship, TypedDate.read(start).dateOrUnknown, TypedDate.read(end).dateOrUnknown)
        }
    }

    /** This person's own dates beyond birth and death, in the order they happened. */
    val dates: StateFlow<List<PersonDateEntity>> = repository.datesOf(personId)
        .map { list -> list.sortedWith(compareBy({ it.date.year ?: Int.MAX_VALUE }, { it.date.month ?: 0 }, { it.date.day ?: 0 })) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Adds one, or changes [id]. Nothing is saved without both what it is and a date. */
    fun saveDate(id: String?, label: String, date: String, yearly: Boolean) {
        val parsed = TypedDate.read(date).dateOrUnknown
        if (label.isBlank() || !parsed.isKnown) return
        viewModelScope.launch {
            val existing = id?.let { wanted -> dates.value.firstOrNull { it.id == wanted } }
            val row = existing?.copy(label = label.trim(), date = parsed, yearly = yearly)
                ?: PersonDateEntity(personId = personId, label = label.trim(), date = parsed, yearly = yearly)
            repository.savePersonDate(row)
        }
    }

    fun deleteDate(id: String) {
        val label = dates.value.firstOrNull { it.id == id }?.label.orEmpty()
        remove(
            { all -> Contents(personDates = all.personDates.filter { it.id == id }) },
            { it.getString(R.string.removed_named, label) },
        ) { repository.deletePersonDate(id) }
    }

    /**
     * Turns a worked-out tie into a recorded one. A parent's partner, a
     * partner's child, and a sibling's parent are each one confirmation away
     * from being a real parent, not a label standing in for one; a sibling
     * worked out through a shared parent is one confirmation away from being
     * a real sibling tie in its own right. Everything else is recorded under
     * the name it was shown as, since the app has no built-in type for it.
     */
    fun confirmImplied(tie: ImpliedTie, label: String) {
        viewModelScope.launch {
            when (tie.kinship) {
                Kinship.PARENTS_PARTNER, Kinship.SIBLINGS_PARENT ->
                    repository.link(tie.other.id, personId, RelationshipType.PARENT_OF)
                Kinship.PARTNERS_CHILD ->
                    repository.link(personId, tie.other.id, RelationshipType.PARENT_OF)
                Kinship.SIBLING, Kinship.HALF_SIBLING ->
                    repository.link(personId, tie.other.id, RelationshipType.SIBLING_OF)
                else ->
                    repository.link(personId, tie.other.id, RelationshipType.CUSTOM, label)
            }
        }
    }

    /** Blank text is a no-op: a fact is a thing that was said, not a placeholder. */
    fun addFact(category: String, text: String) {
        val trimmedCategory = category.trim()
        val trimmedText = text.trim()
        if (trimmedCategory.isEmpty() || trimmedText.isEmpty()) return
        viewModelScope.launch {
            repository.saveFact(
                FactEntity(personId = personId, category = trimmedCategory, text = trimmedText),
            )
        }
    }

    fun deleteFact(id: String) {
        val text = facts.value.firstOrNull { it.id == id }?.text.orEmpty()
        remove(
            { all -> Contents(facts = all.facts.filter { it.id == id }) },
            { it.getString(R.string.removed_named, text) },
        ) { repository.deleteFact(id) }
    }

    /**
     * Opens [taggedPhoto] for framing, the square starting on the tag drawn
     * round this person. It used to crop the tag straight out - but a tag is
     * drawn round a face loosely, any shape, and every avatar is a square, so
     * the face came out cut wherever the tag was not square already.
     */
    fun useTaggedPhotoAsProfile(taggedPhoto: TaggedPhoto) {
        val fileStore = files ?: return
        val source = fileStore.file(taggedPhoto.document.fileName).takeIf { it.isFile } ?: return
        framing = PhotoToFrame(source, copied = null, region = taggedPhoto.tag.takeUnless { it.whole }?.box())
    }

    private companion object {
        const val KEY_TAB = "tab"
    }
}
