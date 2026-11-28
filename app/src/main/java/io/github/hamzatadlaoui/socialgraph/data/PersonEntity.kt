package io.github.hamzatadlaoui.socialgraph.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.Gender
import java.util.UUID

/**
 * A person, as the database keeps them.
 *
 * Only [displayName] is ever required. Everything else is filled in if and when
 * it is known, which is the whole of section 3.3: adding someone should take
 * seconds, and the app should never hold a name hostage to a birth date.
 */
@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey val id: String = newId(),
    val displayName: String,
    val lastName: String = "",
    /**
     * The same names in Arabic script - "حمزة", "التادلي" - for a page read in
     * Arabic. Optional: without them an Arabic page shows the names as they
     * were typed. See [shownName].
     */
    val arabicName: String = "",
    val arabicLastName: String = "",
    val nickname: String = "",
    /** File name inside the app's own photo folder, not a content URI. */
    val photo: String = "",
    val notes: String = "",
    val birth: FuzzyDate = FuzzyDate.Unknown,
    val death: FuzzyDate = FuzzyDate.Unknown,
    val pronouns: String = "",
    /** Only ever set by the user; see [effectiveGender] for what the app goes on. */
    val gender: Gender = Gender.UNKNOWN,
    val address: String = "",
    val occupation: String = "",
    /** Marks the one person the app calls "you", for "how do I know them?". */
    val isMe: Boolean = false,
    val isFavourite: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    /** Name and nickname the way the list and the graph label a node. */
    val fullName: String get() = listOf(displayName, lastName).filter { it.isNotBlank() }.joinToString(" ")

    /** The first name to show: in Arabic script when [arabic] and there is one. */
    fun shownFirstName(arabic: Boolean): String =
        if (arabic && arabicName.isNotBlank()) arabicName.trim() else displayName

    /** The family name to show, by the same rule as [shownFirstName], each part on its own. */
    fun shownLastName(arabic: Boolean): String =
        if (arabic && arabicLastName.isNotBlank()) arabicLastName.trim() else lastName

    /**
     * The whole name to show. Each part falls back separately, so someone
     * given an Arabic first name but no Arabic family name still has their
     * family name, in the script it was typed in.
     */
    fun shownName(arabic: Boolean): String =
        listOf(shownFirstName(arabic), shownLastName(arabic)).filter { it.isNotBlank() }.joinToString(" ")

    /**
     * A copy carrying the shown names in [displayName] and [lastName], for
     * drawing code that reads those fields and cannot call a composable to
     * ask. For drawing only: never to be saved, or an Arabic page would
     * write its names over the Latin ones.
     */
    fun forDisplay(arabic: Boolean): PersonEntity =
        if (!arabic) this else copy(displayName = shownFirstName(true), lastName = shownLastName(true))

    /** Whether a search for [term] should find them, in either script. */
    fun answersTo(term: String): Boolean {
        val wanted = term.trim()
        if (wanted.isEmpty()) return true
        return listOf(fullName, shownName(arabic = true), nickname).any { it.contains(wanted, ignoreCase = true) }
    }

    /**
     * The gender the user set, or failing that whatever the pronouns field
     * says - so the people recorded before there was a gender to set are not
     * all strangers to "ibn" and "bint" until someone goes back through them.
     */
    val effectiveGender: Gender
        get() = if (gender != Gender.UNKNOWN) gender else Gender.fromPronouns(pronouns)

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}
