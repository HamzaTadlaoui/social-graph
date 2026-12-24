package io.github.hamzatadlaoui.socialgraph.ui.events

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.DocumentEntity
import io.github.hamzatadlaoui.socialgraph.data.DocumentStore
import io.github.hamzatadlaoui.socialgraph.data.EventAttendeeEntity
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.EventPhotoEntity
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.data.aboutEvent
import io.github.hamzatadlaoui.socialgraph.model.EventKind
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.TypedDate
import io.github.hamzatadlaoui.socialgraph.ui.Remover
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One attendee row, with the person it points at already looked up. */
data class Attendee(val attendeeId: String, val person: PersonEntity)

/**
 * One photo on an event: a document on the Files shelf, or - until
 * EventPhotoFiling has moved it across - an old-style photo file of its own.
 */
data class EventPicture(val row: EventPhotoEntity, val document: DocumentEntity?) {
    val isFiled: Boolean get() = document != null
}

/** Someone who could be marked present, and whether they already are. */
data class Candidate(val person: PersonEntity, val attendeeId: String?) {
    val attending: Boolean get() = attendeeId != null
}

class EventViewModel(
    private val repository: PeopleRepository,
    private val eventId: String,
    // Null only in tests, the same reason PersonProfileViewModel's are: a
    // real Context is needed to construct either and a plain JVM test has
    // no way to provide one.
    private val photos: PhotoStore? = null,
    /** Where event photos are filed; null only in tests, like [photos]. */
    private val files: DocumentStore? = null,
    /**
     * Where a blank draft is tidied away once its screen is gone for good.
     * The view model's own scope is already cancelled by then, so this one
     * outlives it; tests hand in their own to wait on it.
     */
    private val cleanup: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val remover: Remover = Remover(repository, null, null),
) : ViewModel() {

    // A local draft rather than reading straight from the [event] flow into
    // each text field, so a field being typed into is never reset mid-edit
    // by a recomposition of its own flow - the same reasoning
    // PersonEditViewModel's form already follows. Seeded once, written
    // through to the repository on every change rather than behind a Save
    // button, since there is nothing here to gate saving on.
    var title by mutableStateOf("")
        private set
    var kind by mutableStateOf(EventKind.OTHER)
        private set
    var dateText by mutableStateOf("")
        private set
    var location by mutableStateOf("")
        private set
    var description by mutableStateOf("")
        private set
    var yearly by mutableStateOf(false)
        private set

    /** The row as it was read, so writing the draft back keeps what the draft does not hold. */
    private var loaded: EventEntity? = null

    /** One write at a time, each one the whole draft: a quick edit can never land under an older one. */
    private val writing = Mutex()

    init {
        viewModelScope.launch {
            val found = repository.event(eventId).first() ?: return@launch
            loaded = found
            title = found.title
            kind = found.kind
            dateText = found.date.typed()
            location = found.location
            description = found.description
            yearly = found.yearly
        }
    }

    val event: StateFlow<EventEntity?> = repository.event(eventId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val attendees: StateFlow<List<Attendee>> =
        combine(repository.attendeesOn(eventId), repository.people()) { rows, people ->
            val byId = people.associateBy { it.id }
            rows.mapNotNull { row -> byId[row.personId]?.let { Attendee(row.id, it) } }
                .sortedBy { it.person.fullName.lowercase() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Everyone, ticked or not - the picker stays open while a whole table is marked present. */
    val candidates: StateFlow<List<Candidate>> =
        combine(repository.people(), attendees) { people, attending ->
            val rowOf = attending.associate { it.person.id to it.attendeeId }
            people.map { Candidate(it, rowOf[it.id]) }.sortedBy { it.person.fullName.lowercase() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The event's photos, each with the document it is filed as. */
    val pictures: StateFlow<List<EventPicture>> =
        combine(repository.photosOn(eventId), repository.documents()) { rows, documents ->
            val byId = documents.associateBy { it.id }
            rows.map { EventPicture(it, byId[it.documentId]) }
                .filter { it.isFiled || it.row.fileName.isNotEmpty() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Writes the whole draft, not just the field that changed. Patching one
     * field onto the last row the flow had seen lost edits: type a title,
     * then quickly a place, and the place was saved onto a row that did not
     * have the title yet.
     */
    private fun saveDraft() {
        val draft = { base: EventEntity ->
            base.copy(
                title = title,
                kind = kind,
                // Saved as it is typed, so half a date must not wipe the one already there.
                date = when (val read = TypedDate.read(dateText)) {
                    is TypedDate.Read -> read.date
                    TypedDate.Blank -> FuzzyDate.Unknown
                    TypedDate.Unreadable -> base.date
                },
                location = location,
                description = description,
                yearly = yearly,
            )
        }
        viewModelScope.launch {
            writing.withLock {
                val base = loaded ?: repository.findEvent(eventId) ?: return@withLock
                loaded = repository.saveEvent(draft(base))
            }
        }
    }

    fun onTitleChange(text: String) {
        title = text
        saveDraft()
    }

    fun onKindChange(kind: EventKind) {
        this.kind = if (this.kind == kind) EventKind.OTHER else kind
        saveDraft()
    }

    fun onDateChange(text: String) {
        dateText = text
        saveDraft()
    }

    fun onYearlyChange(value: Boolean) {
        yearly = value
        saveDraft()
    }

    fun onLocationChange(text: String) {
        location = text
        saveDraft()
    }

    fun onDescriptionChange(text: String) {
        description = text
        saveDraft()
    }

    /** Ticks someone present, or unticks them. */
    fun toggleAttendee(candidate: Candidate) {
        viewModelScope.launch {
            val row = candidate.attendeeId
            if (row != null) {
                repository.unattend(row)
            } else {
                repository.attend(EventAttendeeEntity(eventId = eventId, personId = candidate.person.id))
            }
        }
    }

    fun addAttendee(personId: String) {
        viewModelScope.launch {
            repository.attend(EventAttendeeEntity(eventId = eventId, personId = personId))
        }
    }

    /** The other half of adding someone new mid-event: create them and mark them present in one step. */
    fun createAndAddAttendee(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || creating) return
        creating = true
        viewModelScope.launch {
            try {
                val created = repository.save(PersonEntity(displayName = trimmed))
                repository.attend(EventAttendeeEntity(eventId = eventId, personId = created.id))
            } finally {
                creating = false
            }
        }
    }

    /** Two quick taps are one new person. */
    private var creating = false

    fun removeAttendee(attendee: Attendee) {
        viewModelScope.launch {
            remover.remove(
                rows = { all -> Contents(attendees = all.attendees.filter { it.id == attendee.attendeeId }) },
                words = { it.getString(R.string.removed_named, attendee.person.fullName) },
            ) { repository.unattend(attendee.attendeeId) }
        }
    }

    /**
     * Files each picked photo on the Files shelf - kept as it came, the way
     * every document is - and puts it on this event. Being a document is what
     * lets the people in it be tagged, face by face; it is titled and dated
     * after the event, so the shelf still says what it is a photo of.
     *
     * Not in this screen's scope: thirty photos take a while, and leaving
     * before the last of them used to leave the rest behind.
     */
    fun addPhotos(uris: List<Uri>) {
        val store = files ?: return
        if (uris.isEmpty()) return
        val named = title.trim()
        val dated = TypedDate.read(dateText).dateOrUnknown
        adding += uris.size
        cleanup.launch {
            importing.withLock {
                for (uri in uris) {
                    val picked = withContext(Dispatchers.IO) { store.save(uri) }
                    // The event may have been deleted while its photos were still coming in.
                    if (picked != null && repository.findEvent(eventId) != null) {
                        val document = repository.saveDocument(
                            DocumentEntity(
                                fileName = picked.fileName,
                                originalName = picked.originalName,
                                mimeType = picked.mimeType,
                                title = named,
                                dated = dated,
                                sizeBytes = picked.size,
                            ),
                        )
                        repository.addEventPhoto(EventPhotoEntity(eventId = eventId, documentId = document.id))
                    } else if (picked != null) {
                        store.delete(picked.fileName)
                    }
                    withContext(Dispatchers.Main) { adding-- }
                }
            }
        }
    }

    /** How many photos are still on their way in. */
    var adding by mutableIntStateOf(0)
        private set

    /** Held while photos come in, so an event with nothing else on it is not tidied away from under them. */
    private val importing = Mutex()

    /**
     * Takes a photo off this event. A filed one stays on the Files shelf, with
     * its tags - it is still a photo of those people; an old-style one has
     * nowhere else to be, so it goes.
     */
    fun removePhoto(picture: EventPicture) {
        val document = picture.document
        viewModelScope.launch {
            remover.remove(
                rows = { all ->
                    Contents(
                        eventPhotos = all.eventPhotos.filter {
                            it.id == picture.row.id || (document != null && it.eventId == eventId && it.documentId == document.id)
                        },
                    )
                },
                words = { it.getString(R.string.photo_removed) },
            ) {
                if (document != null) repository.unlinkEventDocument(eventId, document.id) else repository.removeEventPhoto(picture.row.id)
            }
        }
    }

    /**
     * The event goes, and its attendees with it; its photos stay on the Files
     * shelf, since a photo of people is still worth having after the event
     * that filed it is gone. Old-style photo files have nowhere else to be.
     */
    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            // Whatever was typed last is on its way to the database; what comes back has to have it.
            writing.withLock { }
            val current = repository.findEvent(eventId) ?: return@launch
            deleted = true
            remover.remove(
                rows = { it.aboutEvent(eventId) },
                words = { it.getString(R.string.event_removed) },
            ) { repository.deleteEvent(current) }
            onDone()
        }
    }

    private var deleted = false

    /**
     * The screen is gone for good. A draft nothing was ever typed into, and
     * no photo was added to, is taken away with it rather than left in the
     * list as one more "Untitled event" - tapping + and changing one's mind
     * should not leave litter. Checked against the database, not the draft:
     * the last write may still be on its way.
     */
    override fun onCleared() {
        if (deleted) return
        cleanup.launch { importing.withLock { discardIfBlank() } }
    }

    /** True when the event was blank and has been deleted. */
    internal suspend fun discardIfBlank(): Boolean = writing.withLock {
        val current = repository.findEvent(eventId) ?: return@withLock false
        if (!current.isBlank) return@withLock false
        if (repository.photosOn(eventId).first().isNotEmpty()) return@withLock false
        repository.deleteEvent(current)
        true
    }
}
