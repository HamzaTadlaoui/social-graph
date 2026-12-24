package io.github.hamzatadlaoui.socialgraph.ui.documents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.DocumentEntity
import io.github.hamzatadlaoui.socialgraph.data.DocumentStore
import io.github.hamzatadlaoui.socialgraph.data.DocumentTagEntity
import io.github.hamzatadlaoui.socialgraph.data.EventAttendeeEntity
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.EventPhotoFiling
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.data.aboutDocument
import io.github.hamzatadlaoui.socialgraph.model.Corner
import io.github.hamzatadlaoui.socialgraph.model.CropBox
import io.github.hamzatadlaoui.socialgraph.ui.Remover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One tag, with the person it points at already looked up. */
data class TaggedPerson(val tag: DocumentTagEntity, val person: PersonEntity)

/**
 * [tagged] holds every tag turned to match the picture as it is drawn,
 * upright - see [DocumentTagEntity.upright] - so nothing on screen has to
 * know which way up the file itself is stored. Writing a box back goes
 * through [orientation] the other way.
 */
data class DocumentState(
    val document: DocumentEntity? = null,
    val tagged: List<TaggedPerson> = emptyList(),
    val people: List<PersonEntity> = emptyList(),
    val orientation: Int = CropBox.ORIENTATION_NORMAL,
    val loading: Boolean = true,
)

class DocumentViewModel(
    private val repository: PeopleRepository,
    private val files: DocumentStore,
    private val photos: PhotoStore,
    private val documentId: String,
    private val remover: Remover,
) : ViewModel() {

    /** Read once per file: the header is all it takes, but it is still a file read. */
    private val orientation = repository.document(documentId)
        .map { it?.takeIf { document -> document.isImage }?.fileName }
        .distinctUntilChanged()
        .map { name ->
            if (name == null) CropBox.ORIENTATION_NORMAL else withContext(Dispatchers.IO) { files.orientation(name) }
        }

    val state: StateFlow<DocumentState> = combine(
        repository.document(documentId),
        repository.tagsOn(documentId),
        repository.people(),
        orientation,
    ) { document, tags, people, turn ->
        val byId = people.associateBy { it.id }
        DocumentState(
            document = document,
            // A tag whose person has since been deleted simply does not appear;
            // the foreign key will have taken it already, but a restore could
            // still hand us one.
            tagged = tags.mapNotNull { tag -> byId[tag.personId]?.let { TaggedPerson(tag.upright(turn), it) } },
            people = people,
            orientation = turn,
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DocumentState())

    /** The events this is a photo of; see [EventPhotoFiling]. */
    val events: StateFlow<List<EventEntity>> = repository.eventsWithDocument(documentId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Takes it off an event, leaving it here on the shelf. */
    fun unlinkEvent(eventId: String) {
        viewModelScope.launch { repository.unlinkEventDocument(eventId, documentId) }
    }

    /**
     * Someone tagged in a photo of an event was there: they are marked
     * present on it too, so tagging the faces in a wedding photo fills in
     * who came. Nobody is ever unmarked by removing a tag - being in the
     * room does not depend on being in the picture.
     */
    private suspend fun markPresent(personId: String) {
        for (event in repository.eventsWithDocument(documentId).first()) {
            val attending = repository.attendeesOn(event.id).first().any { it.personId == personId }
            if (!attending) repository.attend(EventAttendeeEntity(eventId = event.id, personId = personId))
        }
    }

    /**
     * The box currently being worked on: freshly drawn, or an existing tag
     * opened for adjustment. Holding it here rather than in the canvas means a
     * half-adjusted box survives a recomposition, and that "save" is one place.
     */
    private val _draft = MutableStateFlow<Draft?>(null)
    val draft: StateFlow<Draft?> = _draft

    /**
     * A rectangle on its way to being a tag. [tagId] is null until it has been
     * given a name; after that, edits go back to the same row rather than
     * piling up new ones.
     */
    data class Draft(
        val tagId: String? = null,
        val personId: String? = null,
        val box: CropBox = CropBox.EMPTY,
    ) {
        val valid: Boolean get() = box.usable
    }

    /** Starts a new box, drawn from nothing. */
    fun beginRegion(left: Float, top: Float, right: Float, bottom: Float) {
        _draft.value = Draft(box = CropBox(left, top, right, bottom).tidied())
    }

    /** Opens an existing tag for adjustment. */
    fun select(tagged: TaggedPerson) {
        val tag = tagged.tag
        _draft.value = Draft(
            tagId = tag.id,
            personId = tag.personId,
            box = CropBox(tag.left, tag.top, tag.right, tag.bottom),
        )
    }

    /**
     * Where the box is now, as the finger moves it. The minimum size is not
     * enforced here - snapping a box back mid-drag fights whoever is dragging
     * it - only when it is saved.
     */
    fun drawTo(left: Float, top: Float, right: Float, bottom: Float) {
        val current = _draft.value ?: return
        _draft.value = current.copy(box = CropBox(left, top, right, bottom).tidied())
    }

    /** Slides the whole box, stopping at the edges of the picture. */
    fun moveBy(dx: Float, dy: Float) {
        val current = _draft.value ?: return
        _draft.value = current.copy(box = current.box.movedBy(dx, dy))
    }

    /** Drags one corner, leaving the opposite one where it is. */
    fun dragCorner(corner: Corner, x: Float, y: Float) {
        val current = _draft.value ?: return
        _draft.value = current.copy(box = current.box.withCorner(corner, x, y))
    }

    fun clearDraft() {
        _draft.value = null
    }

    /**
     * Writes the adjusted rectangle back. Called when a drag finishes, so an
     * existing tag follows the finger without anyone having to press save.
     */
    fun saveDraft() {
        val current = _draft.value ?: return
        val personId = current.personId ?: return
        if (!current.valid) return

        val tag = DocumentTagEntity.region(
            documentId = documentId,
            personId = personId,
            x1 = current.box.left,
            y1 = current.box.top,
            x2 = current.box.right,
            y2 = current.box.bottom,
            id = current.tagId ?: DocumentTagEntity.newId(),
        ) ?: return

        _draft.value = current.copy(tagId = tag.id)
        // Drawn on the upright picture, kept against the file's own pixels.
        val stored = tag.stored(state.value.orientation)
        viewModelScope.launch {
            repository.tag(stored)
            markPresent(personId)
        }
    }

    /**
     * Puts a name to the box. A box with no size behind it - the "tag someone
     * in this file" button - becomes a tag about the document as a whole.
     */
    fun assign(personId: String) {
        val current = _draft.value ?: Draft()
        if (!current.valid) {
            viewModelScope.launch {
                repository.tag(
                    DocumentTagEntity(
                        id = current.tagId ?: DocumentTagEntity.newId(),
                        documentId = documentId,
                        personId = personId,
                    ),
                )
                markPresent(personId)
            }
            _draft.value = null
            return
        }
        _draft.value = current.copy(personId = personId)
        saveDraft()
    }

    /** Asks for a name with no rectangle: the tag will be about the whole document. */
    fun tagWhole() {
        _draft.value = Draft()
    }

    /** Removes whatever the draft points at, drawn or already saved. */
    fun removeDraft() {
        val tagId = _draft.value?.tagId
        _draft.value = null
        if (tagId != null) untag(tagId)
    }

    fun untag(tagId: String) {
        val name = state.value.tagged.firstOrNull { it.tag.id == tagId }?.person?.fullName.orEmpty()
        viewModelScope.launch {
            remover.remove(
                rows = { all -> Contents(tags = all.tags.filter { it.id == tagId }) },
                words = { it.getString(R.string.removed_named, name) },
            ) { repository.untag(tagId) }
        }
    }

    fun updateDetails(title: String, notes: String) {
        viewModelScope.launch {
            val current = repository.findDocument(documentId) ?: return@launch
            repository.saveDocument(current.copy(title = title.trim(), notes = notes.trim()))
        }
    }

    /**
     * Cuts the tagged region out of the picture and makes it that person's
     * photograph, via [PhotoStore.cropFrom] - the same crop a profile's own
     * "choose from a tagged photo" picker uses.
     */
    fun useAsPhoto(tagged: TaggedPerson, onDone: (Boolean) -> Unit = {}) {
        val document = state.value.document ?: return
        if (!document.isImage || tagged.tag.whole) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) {
                val source = files.file(document.fileName).takeIf { it.isFile } ?: return@withContext null
                photos.cropFrom(source, tagged.tag)
            }
            if (name == null) {
                onDone(false)
                return@launch
            }
            // As they are now, not as they were when this page was drawn.
            val person = repository.find(tagged.person.id)
            if (person == null) {
                photos.delete(name)
                onDone(false)
                return@launch
            }
            // The old photo goes only once the new one is safely written.
            repository.save(person.copy(photo = name))
            if (person.photo.isNotEmpty()) photos.delete(person.photo)
            onDone(true)
        }
    }

    /** Takes the document off the shelf; the file behind it goes once nobody can ask for it back. */
    fun delete(onDone: () -> Unit) {
        val current = state.value.document ?: return
        viewModelScope.launch {
            remover.remove(
                rows = { it.aboutDocument(documentId) },
                words = { it.getString(R.string.document_removed) },
            ) { repository.deleteDocument(current) }
            onDone()
        }
    }
}
