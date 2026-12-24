package io.github.hamzatadlaoui.socialgraph.data

import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.TieCategory

/**
 * Putting a file's rows into a database that already has rows of its own.
 *
 * Worked out in full before anything is written, and with no idea that Room
 * exists, so what a restore or a received file will do can be shown first and
 * tested on a laptop. Nothing here ever removes anything.
 */
object Merge {

    enum class Rule {
        /** One's own backup: whichever of the two was edited last is kept. */
        NEWEST_WINS,

        /** Something somebody sent: blanks are filled in, and not one thing already here is changed. */
        MINE_STAYS,
    }

    /**
     * [write] is exactly what to put in the database. [added], [updated] and
     * [kept] count people: new here, changed here, and left as they were.
     */
    data class Plan(val write: Contents, val added: Int, val updated: Int, val kept: Int)

    /**
     * [sameAs] says which people in [file] are someone already here under
     * another id: a cousin who typed the same aunt in on their own phone. Their
     * ties, facts and dates then land on the aunt who is here.
     */
    fun plan(mine: Contents, file: Contents, rule: Rule, sameAs: Map<String, String> = emptyMap()): Plan {
        val theirs = file.renaming(sameAs)
        val myPeople = mine.people.associateBy { it.id }
        val someoneIsMe = mine.people.any { it.isMe }

        val people = mutableListOf<PersonEntity>()
        var added = 0
        var updated = 0
        var kept = 0
        // At most one "me", and never a second one: whoever is "me" here stays
        // so, and a file from somebody else does not get to say who I am.
        var meFree = !someoneIsMe && rule == Rule.NEWEST_WINS
        for (person in theirs.people.distinctBy { it.id }) {
            val own = myPeople[person.id]
            val takesMe = meFree && person.isMe
            if (takesMe) meFree = false
            when {
                own == null -> {
                    people += person.copy(isMe = takesMe)
                    added++
                }
                rule == Rule.NEWEST_WINS && person.updatedAt > own.updatedAt -> {
                    people += person.copy(isMe = own.isMe || takesMe)
                    updated++
                }
                else -> {
                    val filled = own.filledFrom(person).copy(isMe = own.isMe || takesMe)
                    if (filled != own) {
                        people += filled
                        updated++
                    } else {
                        kept++
                    }
                }
            }
        }

        val known = myPeople.keys + people.map { it.id }
        val documents = theirs.documents.newTo(mine.documents) { it.id }
        val shelf = (mine.documents + documents).mapTo(HashSet()) { it.id }
        val events = theirs.events.newTo(mine.events) { it.id }
        val calendar = (mine.events + events).mapTo(HashSet()) { it.id }

        return Plan(
            write = Contents(
                people = people,
                relationships = ties(mine.relationships, theirs.relationships, known),
                documents = documents,
                tags = theirs.tags.filter { it.documentId in shelf && it.personId in known }
                    .newTo(mine.tags) { it.id }
                    .newTo(mine.tags) { listOf(it.documentId, it.personId, it.box()) },
                facts = theirs.facts.filter { it.personId in known }
                    .newTo(mine.facts) { it.id }
                    .newTo(mine.facts) { Triple(it.personId, it.category, it.text.trim()) },
                events = events,
                attendees = theirs.attendees.filter { it.eventId in calendar && it.personId in known }
                    .newTo(mine.attendees) { it.id }
                    .newTo(mine.attendees) { it.eventId to it.personId },
                eventPhotos = theirs.eventPhotos.filter { it.eventId in calendar }
                    .filter { it.documentId.isEmpty() || it.documentId in shelf }
                    .newTo(mine.eventPhotos) { it.id }
                    .newTo(mine.eventPhotos) { Triple(it.eventId, it.documentId, it.fileName) },
                personDates = theirs.personDates.filter { it.personId in known }
                    .newTo(mine.personDates) { it.id }
                    .newTo(mine.personDates) { Triple(it.personId, it.label.trim(), it.date) },
            ),
            added = added,
            updated = updated,
            kept = kept,
        )
    }

    /** The rows not already in [mine] by [key], and only one of each. */
    private fun <T, K> List<T>.newTo(mine: List<T>, key: (T) -> K): List<T> {
        val seen = mine.mapTo(HashSet(), key)
        return filter { seen.add(key(it)) }
    }

    /**
     * The ties worth adding: both ends known, both directions present, nothing
     * already recorded said a second time, and nothing that contradicts what is
     * here - a child cannot also be the parent.
     */
    private fun ties(
        mine: List<RelationshipEntity>,
        theirs: List<RelationshipEntity>,
        known: Set<String>,
    ): List<RelationshipEntity> {
        val said = Ties(mine)
        val usedIds = mine.mapTo(HashSet()) { it.id }
        val usedPairs = mine.mapTo(HashSet()) { it.pairId }
        val written = mutableListOf<RelationshipEntity>()

        for ((pairId, rows) in theirs.groupBy { it.pairId }) {
            val forward = rows.first()
            if (forward.fromId == forward.toId) continue
            if (forward.fromId !in known || forward.toId !in known) continue

            val here = said.same(forward)
            if (here != null) {
                // The same tie: only what is missing from it is worth taking.
                val dated = here.filledFrom(forward)
                if (dated != here) {
                    written += dated
                    mine.firstOrNull { it.pairId == here.pairId && it.id != here.id }
                        ?.let { written += it.copy(start = dated.start, end = dated.end, notes = dated.notes) }
                }
                continue
            }
            if (said.contradicts(forward)) continue

            val back = rows.firstOrNull { it.fromId == forward.toId && it.toId == forward.fromId && it.id != forward.id }
                ?.copy(type = forward.type.inverse)
                ?: forward.inverse()
            // The ids a tie came with are kept, so the same file twice is one
            // tie and not two - unless they are already somebody else's here.
            val clash = pairId in usedPairs || forward.id in usedIds || back.id in usedIds
            val pair = if (clash) {
                val fresh = forward.copy(id = RelationshipEntity.newId(), pairId = RelationshipEntity.newId())
                listOf(fresh, fresh.inverse())
            } else {
                listOf(forward, back.copy(pairId = pairId))
            }
            pair.forEach { usedIds += it.id }
            usedPairs += pair[0].pairId
            written += pair
            said += pair
        }
        return written
    }

    /** Whoever sent it may know a birthday that is missing here. Never the other way round. */
    private fun PersonEntity.filledFrom(other: PersonEntity): PersonEntity = copy(
        lastName = lastName.ifBlank { other.lastName },
        arabicName = arabicName.ifBlank { other.arabicName },
        arabicLastName = arabicLastName.ifBlank { other.arabicLastName },
        nickname = nickname.ifBlank { other.nickname },
        photo = photo.ifBlank { other.photo },
        notes = notes.ifBlank { other.notes },
        birth = if (birth.isKnown) birth else other.birth,
        death = if (death.isKnown) death else other.death,
        pronouns = pronouns.ifBlank { other.pronouns },
        gender = if (gender != Gender.UNKNOWN) gender else other.gender,
        address = address.ifBlank { other.address },
        occupation = occupation.ifBlank { other.occupation },
    )

    private fun RelationshipEntity.filledFrom(other: RelationshipEntity): RelationshipEntity = copy(
        start = if (start.isKnown) start else other.start,
        end = if (end.isKnown) end else other.end,
        notes = notes.ifBlank { other.notes },
    )

    /** The same rows, with every mention of a person in [names] pointing at the id it maps to. */
    private fun Contents.renaming(names: Map<String, String>): Contents {
        if (names.isEmpty()) return this
        fun String.now() = names[this] ?: this
        return copy(
            people = people.map { it.copy(id = it.id.now()) },
            relationships = relationships.map { it.copy(fromId = it.fromId.now(), toId = it.toId.now()) },
            tags = tags.map { it.copy(personId = it.personId.now()) },
            facts = facts.map { it.copy(personId = it.personId.now()) },
            attendees = attendees.map { it.copy(personId = it.personId.now()) },
            personDates = personDates.map { it.copy(personId = it.personId.now()) },
        )
    }
}

/**
 * The ties already recorded, asked two questions: is this one of them, and
 * would this one make nonsense of them. The one place the app decides what
 * "already said" means - adding a tie by hand asks here too.
 */
class Ties(rows: List<RelationshipEntity>) {

    private val between = HashMap<Pair<String, String>, MutableList<RelationshipEntity>>()
    private val childrenOf = HashMap<String, MutableSet<String>>()

    init {
        this += rows
    }

    operator fun plusAssign(rows: List<RelationshipEntity>) {
        for (row in rows) {
            between.getOrPut(row.fromId to row.toId) { mutableListOf() } += row
            if (row.type == RelationshipType.PARENT_OF) childrenOf.getOrPut(row.fromId) { mutableSetOf() } += row.toId
        }
    }

    /**
     * The tie that already says what [tie] says, if there is one. Two
     * flavours of one thing - married and together - are the same tie told
     * more or less precisely, and the one already here stands.
     */
    fun same(tie: RelationshipEntity): RelationshipEntity? =
        between[tie.fromId to tie.toId].orEmpty().firstOrNull { here ->
            when {
                here.type == RelationshipType.CUSTOM || tie.type == RelationshipType.CUSTOM ->
                    here.type == tie.type && here.customLabel.trim().equals(tie.customLabel.trim(), ignoreCase = true)
                here.type == tie.type -> true
                else -> TieCategory.of(here.type).let { it == TieCategory.of(tie.type) && it.isFamily }
            }
        }

    /** The tie that says exactly this and no less, for one added by hand: "married" beside "together" is two things to say. */
    fun exactly(tie: RelationshipEntity): RelationshipEntity? =
        same(tie)?.takeIf { it.type == tie.type }
            ?: between[tie.fromId to tie.toId].orEmpty().firstOrNull { it.type == tie.type && tie.type != RelationshipType.CUSTOM }

    /** Nobody is their own ancestor: not as both parent and child, nor any longer way round. */
    fun contradicts(tie: RelationshipEntity): Boolean {
        val (parent, child) = when (tie.type) {
            RelationshipType.PARENT_OF -> tie.fromId to tie.toId
            RelationshipType.CHILD_OF -> tie.toId to tie.fromId
            else -> return false
        }
        val seen = hashSetOf(child)
        val queue = ArrayDeque(listOf(child))
        while (queue.isNotEmpty()) {
            for (next in childrenOf[queue.removeFirst()].orEmpty()) {
                if (next == parent) return true
                if (seen.add(next)) queue += next
            }
        }
        return false
    }
}
