package io.github.hamzatadlaoui.socialgraph.model

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity

/**
 * One thing worth asking about: something that cannot be true, or a birthday
 * the Calendar is missing. [otherId] is the second person it concerns.
 */
data class Gap(val kind: GapKind, val personId: String, val otherId: String? = null) {
    val key: String get() = "$kind:$personId:${otherId.orEmpty()}"
}

enum class GapKind {
    /** Two people both marked "this is you". */
    TWO_ME,
    /** Recorded as dying before being born. */
    DIED_BEFORE_BORN,
    /** [Gap.personId] is recorded as the parent of [Gap.otherId], and as their child. */
    PARENT_AND_CHILD,
    /** The parent, [Gap.personId], would have been under twelve - or not yet born. */
    PARENT_TOO_YOUNG,
    /** A day that does not exist, or a year too early to be meant. */
    IMPOSSIBLE_DATE,
    /** [Gap.personId] and [Gap.otherId] have one name between them, and may be one person put in twice. */
    SAME_PERSON,
    /** No whole birth date, so nothing on the Calendar. */
    BIRTHDAY;

    val isProblem: Boolean get() = this != BIRTHDAY && this != SAME_PERSON
}

/**
 * What to ask next, most useful first: what cannot be true, then who may be
 * in twice, then the birthdays missing for the living, the people closest to "me" first -
 * [nearness] is how many steps away each person is, absent when unconnected.
 */
fun findGaps(
    people: List<PersonEntity>,
    ties: List<RelationshipEntity>,
    nearness: Map<String, Int> = emptyMap(),
): List<Gap> {
    val byId = people.associateBy { it.id }
    val found = LinkedHashSet<Gap>()

    val mes = people.filter { it.isMe }
    if (mes.size > 1) found += Gap(GapKind.TWO_ME, mes[0].id, mes[1].id)

    for (person in people) {
        if (!person.birth.plausible() || !person.death.plausible()) found += Gap(GapKind.IMPOSSIBLE_DATE, person.id)
        val born = person.birth.year ?: continue
        val died = person.death.year ?: continue
        val sure = !person.birth.approximate && !person.death.approximate
        if (sure && died < born) found += Gap(GapKind.DIED_BEFORE_BORN, person.id)
    }

    val parentTies = ties.filter { it.type == RelationshipType.PARENT_OF }
    val asParents = parentTies.mapTo(HashSet()) { it.fromId to it.toId }
    for ((parentId, childId) in asParents) {
        if (childId to parentId in asParents && parentId < childId) found += Gap(GapKind.PARENT_AND_CHILD, parentId, childId)
        val parent = byId[parentId]?.birth ?: continue
        val child = byId[childId]?.birth ?: continue
        if (parent.approximate || child.approximate) continue
        val years = (child.year ?: continue) - (parent.year ?: continue)
        if (years < YOUNGEST_PARENT) found += Gap(GapKind.PARENT_TOO_YOUNG, parentId, childId)
    }

    SamePerson.twice(people, ties)
        .sortedBy { (a, b) -> minOf(nearness[a.id] ?: Int.MAX_VALUE, nearness[b.id] ?: Int.MAX_VALUE) }
        .mapTo(found) { (first, second) -> Gap(GapKind.SAME_PERSON, first.id, second.id) }

    people.filter { !it.death.isKnown && it.birth.day == null }
        .sortedWith(compareBy({ nearness[it.id] ?: Int.MAX_VALUE }, { it.fullName.lowercase() }))
        .mapTo(found) { Gap(GapKind.BIRTHDAY, it.id) }

    return found.toList()
}

private fun FuzzyDate.plausible(): Boolean =
    year == null || TypedDate.read(store()) is TypedDate.Read

private const val YOUNGEST_PARENT = 12
