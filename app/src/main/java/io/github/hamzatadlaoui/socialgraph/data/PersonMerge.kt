package io.github.hamzatadlaoui.socialgraph.data

import kotlinx.coroutines.flow.first

/**
 * What the kept person looks like after absorbing [drop]: their own values
 * win, blanks are filled from the other, and notes are joined rather than lost.
 */
fun mergedPerson(keep: PersonEntity, drop: PersonEntity): PersonEntity = keep.copy(
    lastName = keep.lastName.ifBlank { drop.lastName },
    nickname = keep.nickname.ifBlank { drop.nickname },
    photo = keep.photo.ifBlank { drop.photo },
    notes = listOf(keep.notes, drop.notes).filter { it.isNotBlank() }.distinct().joinToString("\n\n"),
    birth = if (keep.birth.isKnown) keep.birth else drop.birth,
    death = if (keep.death.isKnown) keep.death else drop.death,
    pronouns = keep.pronouns.ifBlank { drop.pronouns },
    address = keep.address.ifBlank { drop.address },
    occupation = keep.occupation.ifBlank { drop.occupation },
    isMe = keep.isMe || drop.isMe,
    isFavourite = keep.isFavourite || drop.isFavourite,
)

/**
 * Folds [dropId] into [keepId]: their ties, facts, file tags and events move
 * across, then the duplicate is deleted. Built only from the repository's own
 * operations, so it works against any implementation of it.
 *
 * A tie that would end up joining the kept person to themselves, or repeating
 * one they already have, is dropped rather than doubled. The delete comes last,
 * so a failure part-way leaves a duplicate behind rather than losing anything.
 */
suspend fun PeopleRepository.merge(keepId: String, dropId: String) {
    if (keepId == dropId) return
    val keep = find(keepId) ?: return
    val drop = find(dropId) ?: return

    val ties = allRelationships().first()
    val keeperHas = ties.filter { it.fromId == keepId }.map { Triple(it.toId, it.type, it.customLabel) }.toMutableSet()
    for (tie in ties.filter { it.fromId == dropId }) {
        if (tie.toId == keepId) continue
        if (keeperHas.add(Triple(tie.toId, tie.type, tie.customLabel))) {
            link(keepId, tie.toId, tie.type, tie.customLabel, tie.start, tie.end, tie.notes, tie.certainty)
        }
    }

    for (fact in factsOf(dropId).first()) saveFact(fact.copy(personId = keepId))

    val alreadyTagged = tagsOf(keepId).first().map { it.documentId }.toSet()
    for (tag in tagsOf(dropId).first()) {
        if (tag.documentId in alreadyTagged && tag.whole) untag(tag.id) else tag(tag.copy(personId = keepId))
    }

    val attendees = eventSnapshot().second
    val attending = attendees.filter { it.personId == keepId }.map { it.eventId }.toSet()
    for (row in attendees.filter { it.personId == dropId }) {
        if (row.eventId in attending) unattend(row.id) else attend(row.copy(personId = keepId))
    }

    save(mergedPerson(keep, drop))
    if (drop.isMe) clearMe(keepId)
    delete(drop)
}
