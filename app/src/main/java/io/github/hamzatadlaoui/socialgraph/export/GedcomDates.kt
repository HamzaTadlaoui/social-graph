package io.github.hamzatadlaoui.socialgraph.export

import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import java.util.Locale

/**
 * Half-known dates in GEDCOM's own words: "12 MAR 1974", "MAR 1974",
 * "1974", and "ABT 1974" for one the user marked as approximate.
 *
 * Reading is more forgiving than writing, because other family-tree apps
 * write everything the standard allows: before/after/between ranges,
 * Julian dates, a phrase in brackets. Anything that names a year is kept,
 * marked approximate when the file was not sure either; anything else is
 * read as unknown rather than guessed at - the same rule as
 * [FuzzyDate.parse].
 */
object GedcomDates {

    private val MONTHS = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")

    /** Null when there is nothing to write. */
    fun format(date: FuzzyDate): String? {
        val year = date.year?.takeIf { it > 0 } ?: return null
        val plain = buildString {
            if (date.day != null) append(date.day).append(' ')
            if (date.month != null) append(MONTHS[date.month - 1]).append(' ')
            append(year)
        }
        return if (date.approximate) "ABT $plain" else plain
    }

    fun parse(text: String?): FuzzyDate {
        var words = text.orEmpty().uppercase(Locale.ROOT).trim()
        if (words.isEmpty() || words.startsWith("(")) return FuzzyDate.Unknown

        // A calendar other than ours: Hebrew and French Republican months are
        // not January to December, so their dates cannot be carried over.
        // Julian ones are a few days out, so they are kept as approximate.
        var approximate = false
        if ("@#DHEBREW@" in words || "@#DFRENCH R@" in words || "@#DROMAN@" in words) return FuzzyDate.Unknown
        if ("@#DJULIAN@" in words) approximate = true
        words = words.replace(Regex("@#D[^@]*@"), " ")
        // An interpreted date's phrase is only a comment on it.
        words = words.substringBefore('(').trim()
        if (words.contains("B.C") || words.contains("BCE")) return FuzzyDate.Unknown

        val parts = words.split(Regex("\\s+")).filter { it.isNotEmpty() }.toMutableList()
        when (parts.firstOrNull()) {
            "ABT", "EST", "CAL", "BEF", "AFT", "TO" -> {
                approximate = true
                parts.removeAt(0)
            }
            // A range: its first end is the best one date for it.
            "BET", "FROM" -> {
                approximate = approximate || parts.first() == "BET" || "TO" in parts
                parts.removeAt(0)
                val end = parts.indexOfFirst { it == "AND" || it == "TO" }
                if (end >= 0) parts.subList(end, parts.size).clear()
            }
            "INT" -> parts.removeAt(0)
        }

        val date = when (parts.size) {
            1 -> year(parts[0])?.let { FuzzyDate(it) } ?: isoDate(parts[0])
            2 -> month(parts[0])?.let { month -> year(parts[1])?.let { FuzzyDate(it, month) } }
            3 -> {
                val day = parts[0].toIntOrNull()?.takeIf { it in 1..31 }
                val month = month(parts[1])
                val year = year(parts[2])
                when {
                    day == null || month == null || year == null -> null
                    day > FuzzyDate.daysIn(year, month) -> FuzzyDate(year, month)
                    else -> FuzzyDate(year, month, day)
                }
            }
            else -> null
        } ?: return FuzzyDate.Unknown

        return if (approximate) date.copy(approximate = true) else date
    }

    private fun month(word: String): Int? = MONTHS.indexOf(word).takeIf { it >= 0 }?.plus(1)

    /** "1974", or a dual year such as "1699/00", read as its first year. */
    private fun year(word: String): Int? =
        word.substringBefore('/').toIntOrNull()?.takeIf { it in 1..9999 }

    /** Not GEDCOM, but some apps write "1974-03-12" anyway. */
    private fun isoDate(word: String): FuzzyDate? =
        if (Regex("\\d{4}(-\\d{2}){0,2}").matches(word)) FuzzyDate.parse(word).takeIf { it.isKnown } else null
}
