package io.github.hamzatadlaoui.socialgraph.model

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity

/**
 * Telling when two records are the same person: a cousin's file against the
 * people here, or two people here against each other.
 *
 * In a large family a name proves little - there are three Mohammeds - so a
 * name alone is only ever a question to ask. What settles it is the same id,
 * the same birth date, or the same relative on the other end of the same tie.
 */
object SamePerson {

    /** Somebody here who [sure]ly is, or may be, the person in a file. */
    data class Match(val mineId: String, val sure: Boolean)

    /** For each person in [theirs] that is, or may be, someone in [mine]: who, by their id in the file. */
    fun match(
        theirs: List<PersonEntity>,
        theirTies: List<RelationshipEntity>,
        mine: List<PersonEntity>,
        myTies: List<RelationshipEntity>,
    ): Map<String, Match> {
        val myIds = mine.mapTo(HashSet()) { it.id }
        val sure = LinkedHashMap<String, String>()
        for (person in theirs) if (person.id in myIds) sure[person.id] = person.id

        val taken = sure.values.toHashSet()
        val byName = HashMap<Set<String>, MutableList<PersonEntity>>()
        for (person in mine) if (person.id !in taken) for (name in names(person)) byName.getOrPut(name) { mutableListOf() } += person
        val namesakes = theirs.filter { it.id !in sure }.associate { person ->
            person.id to names(person).flatMap { byName[it].orEmpty() }.distinctBy { it.id }
        }
        val candidates = LinkedHashMap<String, List<PersonEntity>>()
        for (person in theirs) {
            val alike = namesakes[person.id].orEmpty().filter { compatible(person, it) }
            if (alike.isNotEmpty()) candidates[person.id] = alike
        }

        for (person in theirs) {
            candidates[person.id]?.singleOrNull { sameBirthday(person, it) && it.id !in taken }?.let {
                sure[person.id] = it.id
                taken += it.id
            }
        }

        // Then outwards: the same name, and the same tie to somebody already
        // recognised. Each one recognised may be what settles the next.
        val theirsBy = theirTies.groupBy { it.fromId }
        val mineBy = myTies.groupBy { it.fromId }
        fun shareRelative(theirId: String, mineId: String): Boolean = theirsBy[theirId].orEmpty().any { tie ->
            val relative = sure[tie.toId] ?: return@any false
            mineBy[mineId].orEmpty().any { it.toId == relative && sameKind(it.type, tie.type) }
        }
        do {
            var found = false
            for ((theirId, alike) in candidates) {
                if (theirId in sure) continue
                val settled = alike.filter { it.id !in taken && shareRelative(theirId, it.id) }.singleOrNull() ?: continue
                sure[theirId] = settled.id
                taken += settled.id
                found = true
            }
        } while (found)

        val matches = LinkedHashMap<String, Match>()
        for (person in theirs) {
            val settled = sure[person.id]
            val maybe = candidates[person.id]?.filter { it.id !in taken }?.singleOrNull()
                // Leïla's mother Naïma, born in 1959 there and in 1960 here: one of
                // the two misremembers, or there are two. Worth asking.
                ?: namesakes[person.id].orEmpty().filter { it.id !in taken && shareRelative(person.id, it.id) }.singleOrNull()
            when {
                settled != null -> matches[person.id] = Match(settled, sure = true)
                maybe != null -> matches[person.id] = Match(maybe.id, sure = false)
            }
        }
        // Two of theirs cannot both be the one of mine.
        val twice = matches.filterValues { !it.sure }.entries.groupBy { it.value.mineId }.filterValues { it.size > 1 }
        return matches - twice.values.flatten().map { it.key }.toSet()
    }

    /**
     * People here who look to be in twice: the same name, no dates that say
     * otherwise, and no tie between the two - a father and the son named
     * after him are not one person.
     */
    fun twice(people: List<PersonEntity>, ties: List<RelationshipEntity>): List<Pair<PersonEntity, PersonEntity>> {
        val tied = ties.mapTo(HashSet()) { it.fromId to it.toId }
        val found = LinkedHashSet<Pair<String, String>>()
        val byName = HashMap<Set<String>, MutableList<PersonEntity>>()
        for (person in people) for (name in names(person)) byName.getOrPut(name) { mutableListOf() } += person
        for (alike in byName.values) {
            for (i in alike.indices) for (j in i + 1 until alike.size) {
                val (a, b) = alike[i] to alike[j]
                if (a.id == b.id || !compatible(a, b) || (a.id to b.id) in tied) continue
                // Whoever has been there longer is the one to keep.
                found += if (a.createdAt <= b.createdAt) a.id to b.id else b.id to a.id
            }
        }
        val byId = people.associateBy { it.id }
        return found.map { (a, b) -> byId.getValue(a) to byId.getValue(b) }
    }

    /** Each full name someone goes by, as a set of words. One word alone - "Ahmed" - names nobody in particular. */
    private fun names(person: PersonEntity): Set<Set<String>> =
        listOf(person.fullName, "${person.arabicName} ${person.arabicLastName}")
            .map { name -> PeopleSearch.words(name).filterNot { it in PARTICLES }.toSet() }
            .filterTo(LinkedHashSet()) { it.size >= 2 }

    private fun compatible(a: PersonEntity, b: PersonEntity): Boolean =
        agree(a.birth, b.birth) && agree(a.death, b.death) &&
            (a.effectiveGender == b.effectiveGender || a.effectiveGender == Gender.UNKNOWN || b.effectiveGender == Gender.UNKNOWN)

    private fun agree(a: FuzzyDate, b: FuzzyDate): Boolean {
        if (!a.isKnown || !b.isKnown) return true
        if (a.approximate || b.approximate) return kotlin.math.abs((a.year ?: 0) - (b.year ?: 0)) <= 5
        return a.year == b.year && (a.month == null || b.month == null || a.month == b.month) &&
            (a.day == null || b.day == null || a.day == b.day)
    }

    private fun sameBirthday(a: PersonEntity, b: PersonEntity): Boolean =
        a.birth.day != null && a.birth == b.birth

    private fun sameKind(a: RelationshipType, b: RelationshipType): Boolean = TieCategory.of(a) == TieCategory.of(b)

    /** "Ahmed El Idrissi" and "Ahmed Idrissi" are one name written by two people. */
    private val PARTICLES = setOf("el", "al", "de", "du", "la", "le", "van", "von", "ال")
}
