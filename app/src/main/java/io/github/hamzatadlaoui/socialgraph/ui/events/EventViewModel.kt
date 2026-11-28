package io.github.hamzatadlaoui.socialgraph.ui.events

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.data.EventAttendeeEntity
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.EventPhotoEntity
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.EventKind
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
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
    /**
     * Where a blank draft is tidied away once its screen is gone for good.
     * The view model's own scope is already cancelled by then, so this one
     * outlives it; tests hand in their own to wait on it.
     */
    private val cleanup: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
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
            dateText = found.date.store()
            location = found.location
            description = found.description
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

    val photosOnEvent: StateFlow<List<EventPhotoEntity>> = repository.photosOn(eventId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** What the date field currently reads as, for the line under it. */
    val parsedDate: FuzzyDate get() = FuzzyDate.parse(dateText)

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
                date = FuzzyDate.parse(dateText),
                location = location,
                description = description,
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
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val created = repository.save(PersonEntity(displayName = trimmed))
            repository.attend(EventAttendeeEntity(eventId = eventId, personId = created.id))
        }
    }

    fun removeAttendee(attendeeId: String) {
        viewModelScope.launch { repository.unattend(attendeeId) }
    }

    /**
     * Copies each picked photo in off the main thread - upright and brought
     * down to size by [PhotoStore.save], so a dozen camera originals do not
     * cost a hundred megabytes.
     */
    fun addPhotos(uris: List<Uri>) {
        val store = photos ?: return
        viewModelScope.launch {
            for (uri in uris) {
                val name = withContext(Dispatchers.IO) { store.save(uri) } ?: continue
                repository.addEventPhoto(EventPhotoEntity(eventId = eventId, fileName = name))
            }
        }
    }

    fun removePhoto(photo: EventPhotoEntity) {
        viewModelScope.launch {
            repository.removeEventPhoto(photo.id)
            withContext(Dispatchers.IO) { photos?.delete(photo.fileName) }
        }
    }

    /** Takes its photo files with it - the database rows go on their own, through the foreign key. */
    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            val current = event.value ?: repository.findEvent(eventId) ?: return@launch
            val files = repository.photosOn(eventId).first()
            deleted = true
            repository.deleteEvent(current)
            withContext(Dispatchers.IO) { files.forEach { photos?.delete(it.fileName) } }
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
        cleanup.launch { discardIfBlank() }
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
