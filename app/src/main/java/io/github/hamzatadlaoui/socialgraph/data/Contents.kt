package io.github.hamzatadlaoui.socialgraph.data

/**
 * Rows of every kind the database keeps: all of them, or any part of them.
 *
 * A backup, a part of the graph sent to a cousin, and the person who can
 * still be brought back after "Delete" are the same thing at three sizes, so
 * they are read, written and merged by the same code.
 */
data class Contents(
    val people: List<PersonEntity> = emptyList(),
    val relationships: List<RelationshipEntity> = emptyList(),
    val documents: List<DocumentEntity> = emptyList(),
    val tags: List<DocumentTagEntity> = emptyList(),
    val facts: List<FactEntity> = emptyList(),
    val events: List<EventEntity> = emptyList(),
    val attendees: List<EventAttendeeEntity> = emptyList(),
    val eventPhotos: List<EventPhotoEntity> = emptyList(),
    val personDates: List<PersonDateEntity> = emptyList(),
) {
    /** Every photo file these rows point at, in the photo store. */
    val photoFiles: Set<String>
        get() = (people.map { it.photo } + eventPhotos.map { it.fileName }).filterTo(LinkedHashSet()) { it.isNotEmpty() }

    /** Every file these rows point at on the document shelf. */
    val documentFiles: Set<String>
        get() = documents.map { it.fileName }.filterTo(LinkedHashSet()) { it.isNotEmpty() }
}

/** One person and every row that hangs off them: what deleting them takes away, and what undoing it puts back. */
fun Contents.aboutPerson(id: String): Contents = Contents(
    people = people.filter { it.id == id },
    relationships = relationships.filter { it.fromId == id || it.toId == id },
    tags = tags.filter { it.personId == id },
    facts = facts.filter { it.personId == id },
    attendees = attendees.filter { it.personId == id },
    personDates = personDates.filter { it.personId == id },
)

/** One event, who was there and its photos. */
fun Contents.aboutEvent(id: String): Contents = Contents(
    events = events.filter { it.id == id },
    attendees = attendees.filter { it.eventId == id },
    eventPhotos = eventPhotos.filter { it.eventId == id },
)

/** One file on the shelf, who is tagged in it and the events it is a photo of. */
fun Contents.aboutDocument(id: String): Contents = Contents(
    documents = documents.filter { it.id == id },
    tags = tags.filter { it.documentId == id },
    eventPhotos = eventPhotos.filter { it.documentId == id },
)

/** These rows and [other]'s; one that is in both is taken once, as it is here. */
operator fun Contents.plus(other: Contents): Contents = Contents(
    people = (people + other.people).distinctBy { it.id },
    relationships = (relationships + other.relationships).distinctBy { it.id },
    documents = (documents + other.documents).distinctBy { it.id },
    tags = (tags + other.tags).distinctBy { it.id },
    facts = (facts + other.facts).distinctBy { it.id },
    events = (events + other.events).distinctBy { it.id },
    attendees = (attendees + other.attendees).distinctBy { it.id },
    eventPhotos = (eventPhotos + other.eventPhotos).distinctBy { it.id },
    personDates = (personDates + other.personDates).distinctBy { it.id },
)

/** Everything but one person and what hangs off them. */
fun Contents.withoutPerson(id: String): Contents = copy(
    people = people.filter { it.id != id },
    relationships = relationships.filter { it.fromId != id && it.toId != id },
    tags = tags.filter { it.personId != id },
    facts = facts.filter { it.personId != id },
    attendees = attendees.filter { it.personId != id },
    personDates = personDates.filter { it.personId != id },
)
