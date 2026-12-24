package io.github.hamzatadlaoui.socialgraph.model

import java.util.Calendar

/**
 * A date the way a person types one, rather than the way the database keeps
 * it: "12/03/1974", "12 mars 1974", "March 1974", "vers 1974", or the app's
 * own "1974-03-12". Day before month, as French and Arabic write it.
 *
 * What cannot be read is said to be [Unreadable], never quietly taken for
 * "unknown": a date somebody typed must not vanish because of a slash. That
 * includes a two-digit year, which could be either century, and a day that
 * does not exist.
 */
sealed interface TypedDate {
    data object Blank : TypedDate
    data class Read(val date: FuzzyDate) : TypedDate
    data object Unreadable : TypedDate

    val dateOrUnknown: FuzzyDate get() = (this as? Read)?.date ?: FuzzyDate.Unknown

    companion object {
        fun read(typed: String, latestYear: Int = Calendar.getInstance().get(Calendar.YEAR) + 100): TypedDate {
            var text = latinDigits(typed).trim().lowercase()
            if (text.isEmpty()) return Blank

            val about = ABOUT.firstOrNull { text.startsWith(it) }
            if (about != null) text = text.removePrefix(about).trim()

            // "12031974": quicker on a phone's keyboard, where the stroke is hidden away.
            if (text.length == 8 && text.all { it.isDigit() }) text = "${text.take(2)}/${text.substring(2, 4)}/${text.drop(4)}"

            val parts = text.split(SEPARATORS).filter { it.isNotEmpty() }.map { FamilyNames.fold(it) }
            val named = parts.indexOfFirst { monthNamed(it) != null }
            val numbers = parts.filterIndexed { i, _ -> i != named }.map { it.removeSuffix("er").toIntOrNull() ?: return Unreadable }

            val (y, m, d) = when {
                named >= 0 -> {
                    val month = monthNamed(parts[named])
                    when (numbers.size) {
                        1 -> Triple(numbers[0], month, null)
                        2 -> if (numbers[0] > 31) Triple(numbers[0], month, numbers[1]) else Triple(numbers[1], month, numbers[0])
                        else -> return Unreadable
                    }
                }
                numbers.size == 1 -> Triple(numbers[0], null, null)
                numbers.size == 2 -> if (numbers[0] > 31) Triple(numbers[0], numbers[1], null) else Triple(numbers[1], numbers[0], null)
                numbers.size == 3 -> if (numbers[0] > 31) Triple(numbers[0], numbers[1], numbers[2]) else Triple(numbers[2], numbers[1], numbers[0])
                else -> return Unreadable
            }
            if (y !in 1000..latestYear) return Unreadable
            if (m != null && m !in 1..12) return Unreadable
            if (d != null && (m == null || d !in 1..FuzzyDate.daysIn(y, m))) return Unreadable
            return Read(FuzzyDate(y, m, d, approximate = about != null))
        }

        /** Arabic-Indic and Persian digits to the ones the database keeps. */
        private fun latinDigits(text: String): String =
            text.map { c -> if (c.isDigit()) '0' + Character.digit(c, 10) else c }.joinToString("")

        /** 1 to 12 for a month's name, or the first three letters or more of one that only one month begins with. */
        private fun monthNamed(word: String): Int? {
            if (word.isEmpty() || word.any { it.isDigit() }) return null
            for (names in MONTHS) names.indexOf(word).let { if (it >= 0) return it + 1 }
            if (word.length < 3) return null
            return MONTHS.flatMap { names -> names.mapIndexedNotNull { i, name -> (i + 1).takeIf { name.startsWith(word) } } }
                .distinct().singleOrNull()
        }

        // Longest first, so "vers" is not read as "v" and "ca." not as "c".
        private val ABOUT = listOf("environ ", "around ", "about ", "circa ", "vers ", "env. ", "env ", "حوالي ", "نحو ", "ca. ", "ca ", "c.", "~", "≈")
        private val SEPARATORS = Regex("[\\s/.,،\\-–]+")
        private val MONTHS = listOf(
            "january february march april may june july august september october november december",
            "janvier fevrier mars avril mai juin juillet aout septembre octobre novembre decembre",
            "يناير فبراير مارس ابريل مايو يونيو يوليو اغسطس سبتمبر اكتوبر نوفمبر ديسمبر",
            "يناير فبراير مارس ابريل ماي يونيو يوليوز غشت شتنبر اكتوبر نونبر دجنبر",
        ).map { line -> line.split(' ').map { FamilyNames.fold(it) } }
    }
}
