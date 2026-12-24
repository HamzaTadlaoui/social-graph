package io.github.hamzatadlaoui.socialgraph.model

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity

/**
 * Finding someone by whatever was typed.
 *
 * Every word typed has to turn up somewhere in the person's names, in any
 * order: "yanis belkacemi" and "belkacemi yanis" are the same question, and
 * the name shown on the list is always a name that finds them. Case, accents
 * and the different ways of writing one Arabic letter do not count.
 */
object PeopleSearch {

    /** Everyone [term] finds, whoever's name *starts* with it first; [people]'s own order otherwise. */
    fun byName(people: List<PersonEntity>, term: String): List<PersonEntity> {
        val wanted = words(term)
        if (wanted.isEmpty()) return people
        return people.mapNotNull { person -> rank(nameWords(person), wanted)?.let { it to person } }
            .sortedBy { it.first }
            .map { it.second }
    }

    fun matchesName(person: PersonEntity, term: String): Boolean {
        val wanted = words(term)
        return wanted.isEmpty() || rank(nameWords(person), wanted) != null
    }

    /**
     * The same, and after them the people only their job or address answers for -
     * "the pharmacist", "the one in Lyon" - for the list, where someone is looked
     * up. Not for picking who a tie is with: there a name is being typed.
     */
    fun anywhere(people: List<PersonEntity>, term: String): List<PersonEntity> {
        val wanted = words(term)
        if (wanted.isEmpty()) return people
        val named = byName(people, term)
        val ids = named.mapTo(HashSet()) { it.id }
        return named + people.filter { it.id !in ids && rank(words("${it.occupation} ${it.address}"), wanted) != null }
    }

    /** Which of a person's job and address made [term] find them, or null when their name did. */
    fun because(person: PersonEntity, term: String): String? {
        if (matchesName(person, term)) return null
        val wanted = words(term)
        return listOf(person.occupation, person.address)
            .filter { field -> wanted.any { w -> words(field).any { it.contains(w) } } }
            .joinToString(" · ").ifEmpty { null }
    }

    /** The same question of any other text: a file's title, an event's place. A blank [term] matches everything. */
    fun matches(text: String, term: String): Boolean {
        val wanted = words(term)
        return wanted.isEmpty() || rank(words(text), wanted) != null
    }

    /** [text] cut into words the way a search sees them: no case, no accents, one way of writing each Arabic letter. */
    fun words(text: String): List<String> =
        FamilyNames.fold(text).map { ARABIC_LETTERS[it] ?: it }.joinToString("")
            .split(NOT_A_WORD).filter { it.isNotEmpty() }

    /** 0 when every word starts a word of [have], 1 when some are only inside one, null when any is missing. */
    private fun rank(have: List<String>, wanted: List<String>): Int? = when {
        wanted.all { w -> have.any { it.startsWith(w) } } -> 0
        wanted.all { w -> have.any { it.contains(w) } } -> 1
        else -> null
    }

    private fun nameWords(person: PersonEntity): List<String> = words(
        listOf(person.displayName, person.lastName, person.nickname, person.arabicName, person.arabicLastName)
            .joinToString(" "),
    )

    private val NOT_A_WORD = Regex("[^\\p{L}\\p{N}]+")

    /** Hamza carriers to a bare alif, alif maqsura to ya, ta marbuta to ha: what people type without thinking. */
    private val ARABIC_LETTERS = mapOf(
        Char(0x0623) to Char(0x0627), Char(0x0625) to Char(0x0627), Char(0x0622) to Char(0x0627),
        Char(0x0649) to Char(0x064A), Char(0x0629) to Char(0x0647),
    )
}
