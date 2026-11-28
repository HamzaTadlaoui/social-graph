package io.github.hamzatadlaoui.socialgraph.model

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import java.text.Normalizer
import java.util.Locale

/**
 * Someone in the phone's contacts, as much of them as the app has a place for.
 * The phone number and email are deliberately not read: there is nowhere to
 * keep them, and nothing the app does needs them.
 *
 * [key] is the contacts app's lookup key, which survives the contact being
 * renamed or merged; [photo] and [thumbnail] content URIs, as text so this
 * stays plain Kotlin - the full photo to copy in, the small one for the list.
 */
data class PhoneContact(
    val key: String,
    val name: String,
    val given: String = "",
    val middle: String = "",
    val family: String = "",
    val nickname: String = "",
    /** As the contacts app stores it: "1974-03-12", "--03-12" with no year, ... */
    val birthday: String = "",
    val address: String = "",
    val jobTitle: String = "",
    val company: String = "",
    val note: String = "",
    val photo: String = "",
    val thumbnail: String = "",
)

/**
 * Which contacts to suggest adding, and what adding one records - kept off the
 * device so it can be tested.
 */
object ContactSuggestions {

    /**
     * The contacts worth suggesting: not someone already here, not hidden, not
     * added before, and with a name to go by - a contact saved as a bare
     * phone number has nothing to suggest. Sorted by name.
     */
    fun suggest(
        contacts: List<PhoneContact>,
        people: List<PersonEntity>,
        hidden: Set<String>,
        added: Set<String>,
    ): List<PhoneContact> {
        val here = people.flatMap { person ->
            // Saved in the contacts under their nickname ("Abi Kettani") counts too.
            listOf(person.fullName, person.shownName(arabic = true), person.nickname).map { words(it) }
        }.filter { it.isNotEmpty() }.toSet()

        return contacts
            .filter { it.key !in hidden && it.key !in added }
            .filter { contact -> contact.name.any { it.isLetter() } }
            .filterNot { contact ->
                words(contact.name) in here ||
                    words(listOf(contact.given, contact.middle, contact.family).joinToString(" ")) in here
            }
            .distinctBy { it.key }
            .sortedBy { fold(it.name) }
    }

    /** The person adding [contact] creates. Their photo is copied in separately; see the view model. */
    fun toPerson(contact: PhoneContact, now: Long): PersonEntity {
        val given = listOf(contact.given, contact.middle).filter { it.isNotBlank() }.joinToString(" ").trim()
        val family = contact.family.trim()
        val (first, last) = when {
            given.isNotEmpty() -> given to family
            family.isNotEmpty() -> family to ""
            // Never split into first and family name by the contacts app: kept
            // whole, rather than guessing which word is which.
            else -> contact.name.trim() to ""
        }
        return PersonEntity(
            displayName = first,
            lastName = last,
            nickname = contact.nickname.trim(),
            notes = contact.note.trim(),
            birth = birthday(contact.birthday),
            address = contact.address.trim(),
            occupation = listOf(contact.jobTitle, contact.company).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", "),
            createdAt = now,
            updatedAt = now,
        )
    }

    /**
     * A birthday as the contacts app writes it. "1974-03-12" is a whole date;
     * "--03-12", a birthday with no year, cannot be kept, because a day and a
     * month with no year is not a date this app records.
     */
    fun birthday(text: String): FuzzyDate {
        val trimmed = text.trim()
        val match = DASHED.find(trimmed) ?: COMPACT.matchEntire(trimmed) ?: return FuzzyDate.Unknown
        val (year, month, day) = match.destructured
        val y = year.toInt()
        val m = month.toInt()
        val d = day.toInt()
        if (y !in 1..9999 || m !in 1..12 || d !in 1..daysIn(y, m)) return FuzzyDate.Unknown
        return FuzzyDate(y, m, d)
    }

    private fun daysIn(year: Int, month: Int): Int = when (month) {
        2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }

    /** Whether [contact] is one being searched for: in the name or nickname, case and accents aside. */
    fun matches(contact: PhoneContact, query: String): Boolean {
        val wanted = fold(query.trim())
        return wanted.isEmpty() || fold(contact.name).contains(wanted) || fold(contact.nickname).contains(wanted)
    }

    /** A name as a set of plain words: case, accents, punctuation and word order do not count. */
    fun words(name: String): Set<String> =
        fold(name).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()

    private fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT)

    private val DASHED = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})")
    private val COMPACT = Regex("(\\d{4})(\\d{2})(\\d{2})")
}
