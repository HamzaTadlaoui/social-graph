package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.DocumentEntity
import io.github.hamzatadlaoui.socialgraph.data.DocumentTagEntity
import io.github.hamzatadlaoui.socialgraph.data.EventAttendeeEntity
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.EventPhotoEntity
import io.github.hamzatadlaoui.socialgraph.data.FactEntity
import io.github.hamzatadlaoui.socialgraph.data.Merge
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonDateEntity
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.data.Ties
import io.github.hamzatadlaoui.socialgraph.data.aboutPerson
import io.github.hamzatadlaoui.socialgraph.data.plus
import io.github.hamzatadlaoui.socialgraph.data.withoutPerson
import io.github.hamzatadlaoui.socialgraph.model.Certainty
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.PeopleSearch
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * A [PeopleRepository] kept in memory, so a view model can be tested without
 * Room or a device. People, relationships, the document shelf and facts are
 * all backed by real state, so a view model under test sees the same joins
 * and cascades the real repository would give it.
 */
class FakePeopleRepository(initialPeople: List<PersonEntity> = emptyList()) : PeopleRepository {

    private val people = MutableStateFlow(initialPeople)
    private val relationships = MutableStateFlow<List<RelationshipEntity>>(emptyList())
    private val documents = MutableStateFlow<List<DocumentEntity>>(emptyList())
    private val documentTags = MutableStateFlow<List<DocumentTagEntity>>(emptyList())
    private val facts = MutableStateFlow<List<FactEntity>>(emptyList())
    private val events = MutableStateFlow<List<EventEntity>>(emptyList())
    private val eventAttendees = MutableStateFlow<List<EventAttendeeEntity>>(emptyList())
    private val eventPhotos = MutableStateFlow<List<EventPhotoEntity>>(emptyList())
    private val personDates = MutableStateFlow<List<PersonDateEntity>>(emptyList())

    override fun people(): Flow<List<PersonEntity>> = people

    override fun search(term: String): Flow<List<PersonEntity>> =
        people.map { list -> PeopleSearch.byName(list, term) }

    override fun person(id: String): Flow<PersonEntity?> =
        people.map { list -> list.firstOrNull { it.id == id } }

    override fun me(): Flow<PersonEntity?> = people.map { list -> list.firstOrNull { it.isMe } }

    override fun relationshipsOf(personId: String): Flow<List<RelationshipEntity>> =
        relationships.map { list -> list.filter { it.fromId == personId } }

    override fun allRelationships(): Flow<List<RelationshipEntity>> = relationships

    override suspend fun find(id: String): PersonEntity? = people.value.firstOrNull { it.id == id }

    override suspend fun save(person: PersonEntity): PersonEntity {
        people.value = people.value.filterNot { it.id == person.id } + person
        return person
    }

    override suspend fun delete(person: PersonEntity) {
        people.value = people.value.filterNot { it.id == person.id }
        relationships.value = relationships.value.filterNot {
            it.fromId == person.id || it.toId == person.id
        }
    }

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
        val said = Ties(relationships.value)
        if (said.exactly(forward) != null || said.contradicts(forward)) return false
        relationships.value = relationships.value + forward + forward.inverse()
        return true
    }

    override suspend fun unlink(relationship: RelationshipEntity) {
        relationships.value = relationships.value.filterNot { it.pairId == relationship.pairId }
    }

    override suspend fun setTieDates(relationship: RelationshipEntity, start: FuzzyDate, end: FuzzyDate) {
        relationships.value = relationships.value.map {
            if (it.pairId == relationship.pairId) it.copy(start = start, end = end) else it
        }
    }

    override suspend fun clearMe(keep: String?) {
        people.value = people.value.map { it.copy(isMe = it.id == keep) }
    }

    override suspend fun snapshot(): Pair<List<PersonEntity>, List<RelationshipEntity>> =
        people.value to relationships.value

    override suspend fun everything() = Contents(
        people.value, relationships.value, documents.value, documentTags.value, facts.value,
        events.value, eventAttendees.value, eventPhotos.value, personDates.value,
    )

    override suspend fun merge(file: Contents, rule: Merge.Rule, sameAs: Map<String, String>): Merge.Plan =
        Merge.plan(everything(), file, rule, sameAs).also { putBack(it.write) }

    override suspend fun putBack(rows: Contents) = replaceWith(rows + everything())

    override suspend fun replaceWith(rows: Contents) {
        people.value = rows.people
        relationships.value = rows.relationships
        documents.value = rows.documents
        documentTags.value = rows.tags
        facts.value = rows.facts
        events.value = rows.events
        eventAttendees.value = rows.attendees
        eventPhotos.value = rows.eventPhotos
        personDates.value = rows.personDates
    }

    override suspend fun fold(duplicateId: String, keptId: String) {
        val all = everything()
        val rest = all.withoutPerson(duplicateId)
        val plan = Merge.plan(rest, all.aboutPerson(duplicateId), Merge.Rule.MINE_STAYS, mapOf(duplicateId to keptId))
        replaceWith(plan.write + rest)
        if (all.people.any { it.id == duplicateId && it.isMe }) clearMe(keptId)
    }

    override suspend fun restore(people: List<PersonEntity>, relationships: List<RelationshipEntity>) {
        this.people.value = people
        this.relationships.value = relationships
    }

    override fun documents(): Flow<List<DocumentEntity>> = documents

    override fun searchDocuments(term: String): Flow<List<DocumentEntity>> =
        documents.map { list -> list.filter { it.title.contains(term, ignoreCase = true) } }

    override fun document(id: String): Flow<DocumentEntity?> =
        documents.map { list -> list.firstOrNull { it.id == id } }

    override fun tagsOn(documentId: String): Flow<List<DocumentTagEntity>> =
        documentTags.map { list -> list.filter { it.documentId == documentId } }

    override fun documentsOf(personId: String): Flow<List<DocumentEntity>> = documentTags.map { tags ->
        val taggedIn = tags.filter { it.personId == personId }.map { it.documentId }.toSet()
        documents.value.filter { it.id in taggedIn }
    }

    override fun tagsOf(personId: String): Flow<List<DocumentTagEntity>> =
        documentTags.map { list -> list.filter { it.personId == personId } }

    override suspend fun findDocument(id: String): DocumentEntity? =
        documents.value.firstOrNull { it.id == id }

    override suspend fun saveDocument(document: DocumentEntity): DocumentEntity {
        documents.value = documents.value.filterNot { it.id == document.id } + document
        return document
    }

    override suspend fun deleteDocument(document: DocumentEntity) {
        documents.value = documents.value.filterNot { it.id == document.id }
        documentTags.value = documentTags.value.filterNot { it.documentId == document.id }
        eventPhotos.value = eventPhotos.value.filterNot { it.documentId == document.id }
    }

    override fun eventsWithDocument(documentId: String): Flow<List<EventEntity>> =
        combine(events, eventPhotos) { all, photos ->
            val ids = photos.filter { it.documentId == documentId }.map { it.eventId }.toSet()
            all.filter { it.id in ids }
        }

    override suspend fun unlinkEventDocument(eventId: String, documentId: String) {
        eventPhotos.value = eventPhotos.value.filterNot { it.eventId == eventId && it.documentId == documentId }
    }

    override suspend fun tag(tag: DocumentTagEntity) {
        documentTags.value = documentTags.value.filterNot { it.id == tag.id } + tag
    }

    override suspend fun untag(tagId: String) {
        documentTags.value = documentTags.value.filterNot { it.id == tagId }
    }

    override suspend fun documentSnapshot(): Pair<List<DocumentEntity>, List<DocumentTagEntity>> =
        documents.value to documentTags.value

    override fun factsOf(personId: String): Flow<List<FactEntity>> =
        facts.map { list -> list.filter { it.personId == personId } }

    override suspend fun saveFact(fact: FactEntity): FactEntity {
        facts.value = facts.value.filterNot { it.id == fact.id } + fact
        return fact
    }

    override suspend fun deleteFact(id: String) {
        facts.value = facts.value.filterNot { it.id == id }
    }

    override suspend fun factSnapshot(): List<FactEntity> = facts.value

    override fun personDates(): Flow<List<PersonDateEntity>> = personDates

    override fun datesOf(personId: String): Flow<List<PersonDateEntity>> =
        personDates.map { list -> list.filter { it.personId == personId } }

    override suspend fun savePersonDate(date: PersonDateEntity): PersonDateEntity {
        personDates.value = personDates.value.filterNot { it.id == date.id } + date
        return date
    }

    override suspend fun deletePersonDate(id: String) {
        personDates.value = personDates.value.filterNot { it.id == id }
    }

    override suspend fun personDateSnapshot(): List<PersonDateEntity> = personDates.value

    override fun events(): Flow<List<EventEntity>> = events

    override fun searchEvents(term: String): Flow<List<EventEntity>> =
        events.map { list -> list.filter { it.title.contains(term, ignoreCase = true) } }

    override fun event(id: String): Flow<EventEntity?> =
        events.map { list -> list.firstOrNull { it.id == id } }

    override fun attendeesOn(eventId: String): Flow<List<EventAttendeeEntity>> =
        eventAttendees.map { list -> list.filter { it.eventId == eventId } }

    override fun eventsOf(personId: String): Flow<List<EventEntity>> = eventAttendees.map { rows ->
        val attending = rows.filter { it.personId == personId }.map { it.eventId }.toSet()
        events.value.filter { it.id in attending }
    }

    override fun photosOn(eventId: String): Flow<List<EventPhotoEntity>> =
        eventPhotos.map { list -> list.filter { it.eventId == eventId } }

    override suspend fun findEvent(id: String): EventEntity? = events.value.firstOrNull { it.id == id }

    override suspend fun saveEvent(event: EventEntity): EventEntity {
        events.value = events.value.filterNot { it.id == event.id } + event
        return event
    }

    override suspend fun deleteEvent(event: EventEntity) {
        events.value = events.value.filterNot { it.id == event.id }
        eventAttendees.value = eventAttendees.value.filterNot { it.eventId == event.id }
        eventPhotos.value = eventPhotos.value.filterNot { it.eventId == event.id }
    }

    override suspend fun attend(attendee: EventAttendeeEntity) {
        eventAttendees.value = eventAttendees.value.filterNot { it.id == attendee.id } + attendee
    }

    override suspend fun unattend(attendeeId: String) {
        eventAttendees.value = eventAttendees.value.filterNot { it.id == attendeeId }
    }

    override suspend fun addEventPhoto(photo: EventPhotoEntity) {
        eventPhotos.value = eventPhotos.value.filterNot { it.id == photo.id } + photo
    }

    override suspend fun removeEventPhoto(photoId: String) {
        eventPhotos.value = eventPhotos.value.filterNot { it.id == photoId }
    }

    override suspend fun eventSnapshot():
        Triple<List<EventEntity>, List<EventAttendeeEntity>, List<EventPhotoEntity>> =
        Triple(events.value, eventAttendees.value, eventPhotos.value)

}
