package io.github.hamzatadlaoui.socialgraph.data

import androidx.room.withTransaction
import io.github.hamzatadlaoui.socialgraph.model.Certainty
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.PeopleSearch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Everything the screens are allowed to ask of the database.
 *
 * The interface exists so the storage underneath can be swapped without the UI
 * noticing - and, more usefully, so that [link] and [unlink] are the only place
 * in the app that knows a tie is kept as two rows.
 */
interface PeopleRepository {

    fun people(): Flow<List<PersonEntity>>

    fun search(term: String): Flow<List<PersonEntity>>

    fun person(id: String): Flow<PersonEntity?>

    fun me(): Flow<PersonEntity?>

    fun relationshipsOf(personId: String): Flow<List<RelationshipEntity>>

    fun allRelationships(): Flow<List<RelationshipEntity>>

    suspend fun find(id: String): PersonEntity?

    suspend fun save(person: PersonEntity): PersonEntity

    suspend fun delete(person: PersonEntity)

    /**
     * Records a tie, and the same tie seen from the other end. False when
     * nothing was written: it was already recorded, or it would make someone
     * their own ancestor.
     */
    suspend fun link(
        fromId: String,
        toId: String,
        type: RelationshipType,
        customLabel: String = "",
        start: FuzzyDate = FuzzyDate.Unknown,
        end: FuzzyDate = FuzzyDate.Unknown,
        notes: String = "",
        certainty: Certainty = Certainty.SURE,
    ): Boolean

    /** Removes a tie from both people. */
    suspend fun unlink(relationship: RelationshipEntity)

    /** Dates a tie - "married on", "friends since", and when it ended - for both people at once. */
    suspend fun setTieDates(relationship: RelationshipEntity, start: FuzzyDate, end: FuzzyDate)

    /** Takes the "this is you" mark off everyone except [keep]. */
    suspend fun clearMe(keep: String?)

    /** Everyone and every tie. */
    suspend fun snapshot(): Pair<List<PersonEntity>, List<RelationshipEntity>>

    /** Every row there is, read at one moment. */
    suspend fun everything(): Contents

    /**
     * Puts the rows of a file in beside what is here, by [rule]; see [Merge].
     * All of it or none of it.
     */
    suspend fun merge(file: Contents, rule: Merge.Rule, sameAs: Map<String, String> = emptyMap()): Merge.Plan

    /** Writes rows back just as they were - what "Undo" does. All of them or none. */
    suspend fun putBack(rows: Contents)

    /** Empties the database and fills it with [rows]: going back to how things were before an import. */
    suspend fun replaceWith(rows: Contents)

    /**
     * Folds [duplicateId] into [keptId]: everything known about the one is
     * now known about the other, where it had nothing of its own to say.
     */
    suspend fun fold(duplicateId: String, keptId: String)

    /**
     * Puts a backup back. People and ties are matched on the ids they were
     * saved under, so restoring the same file twice leaves one copy, not two.
     */
    suspend fun restore(people: List<PersonEntity>, relationships: List<RelationshipEntity>)

    // The document shelf. Kept on this interface rather than a second one
    // because a tag is a tie between a person and a file, and the screens that
    // ask about one invariably ask about the other.

    fun documents(): Flow<List<DocumentEntity>>

    fun searchDocuments(term: String): Flow<List<DocumentEntity>>

    fun document(id: String): Flow<DocumentEntity?>

    /** Who has been marked in this document, and whereabouts. */
    fun tagsOn(documentId: String): Flow<List<DocumentTagEntity>>

    /** The other direction: every document this person appears in. */
    fun documentsOf(personId: String): Flow<List<DocumentEntity>>

    fun tagsOf(personId: String): Flow<List<DocumentTagEntity>>

    suspend fun findDocument(id: String): DocumentEntity?

    suspend fun saveDocument(document: DocumentEntity): DocumentEntity

    suspend fun deleteDocument(document: DocumentEntity)

    suspend fun tag(tag: DocumentTagEntity)

    suspend fun untag(tagId: String)

    suspend fun documentSnapshot(): Pair<List<DocumentEntity>, List<DocumentTagEntity>>


    // Short categorised facts about a person - section 4.3, and the closest
    // thing this app has to Orwell's own per-category profile lists.

    fun factsOf(personId: String): Flow<List<FactEntity>>

    suspend fun saveFact(fact: FactEntity): FactEntity

    suspend fun deleteFact(id: String)

    suspend fun factSnapshot(): List<FactEntity>


    // A person's own dates beyond birth and death - see PersonDateEntity.

    fun personDates(): Flow<List<PersonDateEntity>>

    fun datesOf(personId: String): Flow<List<PersonDateEntity>>

    suspend fun savePersonDate(date: PersonDateEntity): PersonDateEntity

    suspend fun deletePersonDate(id: String)

    suspend fun personDateSnapshot(): List<PersonDateEntity>


    // Events: a real occasion, fed onto a person's profile the same way a
    // tie is - see EventEntity.

    fun events(): Flow<List<EventEntity>>

    fun searchEvents(term: String): Flow<List<EventEntity>>

    fun event(id: String): Flow<EventEntity?>

    fun attendeesOn(eventId: String): Flow<List<EventAttendeeEntity>>

    /** The other direction: every event this person was marked present at. */
    fun eventsOf(personId: String): Flow<List<EventEntity>>

    fun photosOn(eventId: String): Flow<List<EventPhotoEntity>>

    suspend fun findEvent(id: String): EventEntity?

    suspend fun saveEvent(event: EventEntity): EventEntity

    suspend fun deleteEvent(event: EventEntity)

    suspend fun attend(attendee: EventAttendeeEntity)

    suspend fun unattend(attendeeId: String)

    suspend fun addEventPhoto(photo: EventPhotoEntity)

    suspend fun removeEventPhoto(photoId: String)

    /** The events [documentId] is a photo of. */
    fun eventsWithDocument(documentId: String): Flow<List<EventEntity>>

    /** Takes a photo off an event and leaves it on the Files shelf. */
    suspend fun unlinkEventDocument(eventId: String, documentId: String)

    suspend fun eventSnapshot(): Triple<List<EventEntity>, List<EventAttendeeEntity>, List<EventPhotoEntity>>

}

class RoomPeopleRepository(
    private val db: SocialGraphDatabase,
    private val now: () -> Long = System::currentTimeMillis,
) : PeopleRepository {

    private val people = db.people()
    private val relationships = db.relationships()
    private val documents = db.documents()
    private val facts = db.facts()
    private val events = db.events()
    private val personDates = db.personDates()

    override fun people(): Flow<List<PersonEntity>> = people.all()

    override fun search(term: String): Flow<List<PersonEntity>> =
        people.all().map { PeopleSearch.byName(it, term) }

    override fun person(id: String): Flow<PersonEntity?> = people.byId(id)

    override fun me(): Flow<PersonEntity?> = people.me()

    override fun relationshipsOf(personId: String): Flow<List<RelationshipEntity>> =
        relationships.of(personId)

    override fun allRelationships(): Flow<List<RelationshipEntity>> = relationships.all()

    override suspend fun find(id: String): PersonEntity? = people.find(id)

    override suspend fun save(person: PersonEntity): PersonEntity {
        val stamped = person.copy(
            createdAt = if (person.createdAt == 0L) now() else person.createdAt,
            updatedAt = now(),
        )
        people.upsert(stamped)
        return stamped
    }

    override suspend fun delete(person: PersonEntity) = people.delete(person)

    override suspend fun link(
        fromId: String,
        toId: String,
        type: RelationshipType,
        customLabel: String,
        start: FuzzyDate,
        end: FuzzyDate,
        notes: String,
        certainty: Certainty,
    ): Boolean {
        // Nobody is their own sibling.
        if (fromId == toId) return false

        val forward = RelationshipEntity(
            fromId = fromId,
            toId = toId,
            type = type,
            customLabel = customLabel,
            start = start,
            end = end,
            notes = notes,
            certainty = certainty,
        )
        // One transaction, so a half-written tie can never be read back, and
        // two quick taps cannot both find it missing.
        return db.withTransaction {
            val said = Ties(relationships.snapshot())
            if (said.exactly(forward) != null || said.contradicts(forward)) return@withTransaction false
            relationships.insert(listOf(forward, forward.inverse()))
            true
        }
    }

    override suspend fun unlink(relationship: RelationshipEntity) {
        relationships.deletePair(relationship.pairId)
    }

    override suspend fun setTieDates(relationship: RelationshipEntity, start: FuzzyDate, end: FuzzyDate) =
        relationships.setDates(relationship.pairId, start, end)

    override suspend fun clearMe(keep: String?) = people.clearMe(keep.orEmpty())

    override suspend fun snapshot(): Pair<List<PersonEntity>, List<RelationshipEntity>> =
        db.withTransaction { people.snapshot() to relationships.snapshot() }

    override suspend fun everything(): Contents = db.withTransaction {
        Contents(
            people = people.snapshot(),
            relationships = relationships.snapshot(),
            documents = documents.snapshot(),
            tags = documents.tagSnapshot(),
            facts = facts.snapshot(),
            events = events.snapshot(),
            attendees = events.attendeeSnapshot(),
            eventPhotos = events.photoSnapshot(),
            personDates = personDates.snapshot(),
        )
    }

    override suspend fun merge(file: Contents, rule: Merge.Rule, sameAs: Map<String, String>): Merge.Plan =
        db.withTransaction {
            val plan = Merge.plan(everything(), file, rule, sameAs)
            write(
                when (rule) {
                    Merge.Rule.NEWEST_WINS -> plan.write
                    // Changed here and now, whatever the file says: so the
                    // backup reminder counts them.
                    Merge.Rule.MINE_STAYS -> plan.write.copy(
                        people = plan.write.people.map {
                            it.copy(createdAt = if (it.createdAt == 0L) now() else it.createdAt, updatedAt = now())
                        },
                    )
                },
            )
            plan
        }

    override suspend fun putBack(rows: Contents) = db.withTransaction { write(rows) }

    override suspend fun replaceWith(rows: Contents) = db.withTransaction {
        // Everything else hangs off these three and goes with them.
        people.deleteAll()
        documents.deleteAll()
        events.deleteAll()
        write(rows)
    }

    override suspend fun fold(duplicateId: String, keptId: String) = db.withTransaction {
        val all = everything()
        val plan = Merge.plan(
            mine = all.withoutPerson(duplicateId),
            file = all.aboutPerson(duplicateId),
            rule = Merge.Rule.MINE_STAYS,
            sameAs = mapOf(duplicateId to keptId),
        )
        people.find(duplicateId)?.let { people.delete(it) }
        write(plan.write.copy(people = plan.write.people.map { it.copy(updatedAt = now()) }))
        // Whichever of the two was "me", the one left is.
        if (all.people.any { it.id == duplicateId && it.isMe }) people.setMe(keptId)
    }

    /** People, documents and events first: every other row needs both of its ends to exist. */
    private suspend fun write(rows: Contents) {
        people.upsertAll(rows.people)
        documents.upsertAll(rows.documents)
        events.upsertAll(rows.events)
        relationships.upsertAll(rows.relationships)
        documents.upsertTags(rows.tags)
        facts.upsertAll(rows.facts)
        events.upsertAttendees(rows.attendees)
        events.upsertPhotos(rows.eventPhotos)
        personDates.upsertAll(rows.personDates)
    }

    override suspend fun restore(
        people: List<PersonEntity>,
        relationships: List<RelationshipEntity>,
    ) {
        db.withTransaction {
            // People first: a tie whose ends are missing would be refused by
            // the foreign keys.
            this@RoomPeopleRepository.people.upsertAll(people)
            val known = people.map { it.id }.toSet() +
                this@RoomPeopleRepository.people.snapshot().map { it.id }
            this@RoomPeopleRepository.relationships.upsertAll(
                relationships.filter { it.fromId in known && it.toId in known },
            )
        }
    }

    override fun documents(): Flow<List<DocumentEntity>> = documents.all()

    // Matched here rather than by SQL, whose LIKE takes % and _ for wildcards
    // and knows no accents: "ecole" has to find "École".
    override fun searchDocuments(term: String): Flow<List<DocumentEntity>> =
        documents.all().map { list -> list.filter { PeopleSearch.matches("${it.title} ${it.originalName} ${it.notes}", term) } }

    override fun document(id: String): Flow<DocumentEntity?> = documents.byId(id)

    override fun tagsOn(documentId: String): Flow<List<DocumentTagEntity>> =
        documents.tagsOn(documentId)

    override fun documentsOf(personId: String): Flow<List<DocumentEntity>> =
        documents.documentsOf(personId)

    override fun tagsOf(personId: String): Flow<List<DocumentTagEntity>> =
        documents.tagsOf(personId)

    override suspend fun findDocument(id: String): DocumentEntity? = documents.find(id)

    override suspend fun saveDocument(document: DocumentEntity): DocumentEntity {
        val stamped = document.copy(addedAt = if (document.addedAt == 0L) now() else document.addedAt)
        documents.upsert(stamped)
        return stamped
    }

    override suspend fun deleteDocument(document: DocumentEntity) {
        events.deletePhotosOfDocument(document.id)
        documents.delete(document)
    }

    override suspend fun tag(tag: DocumentTagEntity) = documents.upsertTag(tag)

    override suspend fun untag(tagId: String) = documents.deleteTag(tagId)

    override suspend fun documentSnapshot(): Pair<List<DocumentEntity>, List<DocumentTagEntity>> =
        db.withTransaction { documents.snapshot() to documents.tagSnapshot() }


    override fun factsOf(personId: String): Flow<List<FactEntity>> = facts.factsOf(personId)

    override suspend fun saveFact(fact: FactEntity): FactEntity {
        val stamped = fact.copy(createdAt = if (fact.createdAt == 0L) now() else fact.createdAt)
        facts.upsert(stamped)
        return stamped
    }

    override suspend fun deleteFact(id: String) = facts.delete(id)

    override suspend fun factSnapshot(): List<FactEntity> = facts.snapshot()


    override fun personDates(): Flow<List<PersonDateEntity>> = personDates.all()

    override fun datesOf(personId: String): Flow<List<PersonDateEntity>> = personDates.datesOf(personId)

    override suspend fun savePersonDate(date: PersonDateEntity): PersonDateEntity {
        val stamped = date.copy(createdAt = if (date.createdAt == 0L) now() else date.createdAt)
        personDates.upsert(stamped)
        return stamped
    }

    override suspend fun deletePersonDate(id: String) = personDates.delete(id)

    override suspend fun personDateSnapshot(): List<PersonDateEntity> = personDates.snapshot()


    override fun events(): Flow<List<EventEntity>> = events.all()

    override fun searchEvents(term: String): Flow<List<EventEntity>> =
        events.all().map { list -> list.filter { PeopleSearch.matches("${it.title} ${it.location} ${it.description}", term) } }

    override fun event(id: String): Flow<EventEntity?> = events.byId(id)

    override fun attendeesOn(eventId: String): Flow<List<EventAttendeeEntity>> =
        events.attendeesOn(eventId)

    override fun eventsOf(personId: String): Flow<List<EventEntity>> = events.eventsOf(personId)

    override fun photosOn(eventId: String): Flow<List<EventPhotoEntity>> = events.photosOn(eventId)

    override suspend fun findEvent(id: String): EventEntity? = events.find(id)

    override suspend fun saveEvent(event: EventEntity): EventEntity {
        val stamped = event.copy(addedAt = if (event.addedAt == 0L) now() else event.addedAt)
        events.upsert(stamped)
        return stamped
    }

    override suspend fun deleteEvent(event: EventEntity) = events.delete(event)

    override suspend fun attend(attendee: EventAttendeeEntity) = events.upsertAttendee(attendee)

    override suspend fun unattend(attendeeId: String) = events.deleteAttendee(attendeeId)

    override suspend fun addEventPhoto(photo: EventPhotoEntity) {
        val stamped = photo.copy(addedAt = if (photo.addedAt == 0L) now() else photo.addedAt)
        events.upsertPhoto(stamped)
    }

    override suspend fun removeEventPhoto(photoId: String) = events.deletePhoto(photoId)

    override fun eventsWithDocument(documentId: String): Flow<List<EventEntity>> =
        events.eventsWithDocument(documentId)

    override suspend fun unlinkEventDocument(eventId: String, documentId: String) =
        events.unlinkDocument(eventId, documentId)

    override suspend fun eventSnapshot():
        Triple<List<EventEntity>, List<EventAttendeeEntity>, List<EventPhotoEntity>> =
        db.withTransaction {
            Triple(events.snapshot(), events.attendeeSnapshot(), events.photoSnapshot())
        }

}
