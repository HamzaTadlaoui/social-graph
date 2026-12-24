package io.github.hamzatadlaoui.socialgraph.model

import java.text.Normalizer

/**
 * The family names already in the database, offered back while typing one.
 *
 * A family is mostly people sharing a name, so the name most worth offering
 * is the one already used most. Spellings that differ only by case or by
 * accents - "Tadlaoui" and "tadlaoui", "Bénani" and "Benani" - are one name
 * counted together and offered in whichever spelling is most common, so a
 * typo made once does not end up suggested alongside the real thing.
 */
object FamilyNames {

    /** Every distinct family name, most used first; ties go alphabetically. */
    fun ranked(lastNames: List<String>): List<String> =
        lastNames.map { it.trim() }
            .filter { it.isNotEmpty() }
            .groupBy { fold(it) }
            .values
            .map { spellings ->
                val spelling = spellings.groupingBy { it }.eachCount()
                    .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                    .first().key
                spelling to spellings.size
            }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { fold(it.first) })
            .map { it.first }

    /**
     * What to offer under the field for [typed], out of [ranked]: everything
     * when nothing is typed yet, otherwise the names that start with it -
     * or have a word that does, so "ala" still finds "El Alaoui" - with
     * whole-name matches first. The name already typed in full is left out;
     * offering it back would be offering nothing.
     */
    fun suggest(ranked: List<String>, typed: String, limit: Int = 6): List<String> {
        val wanted = fold(typed.trim())
        if (wanted.isEmpty()) return ranked.take(limit)
        val starts = ranked.filter { fold(it).startsWith(wanted) }
        val words = ranked.filter { name ->
            name !in starts && name.split(' ', '-', '\'').drop(1).any { fold(it).startsWith(wanted) }
        }
        return (starts + words).filterNot { fold(it) == wanted }.take(limit)
    }

    /**
     * When a new person is typed as "Yassine Tadlaoui" and is about to be
     * given the family name Tadlaoui anyway, the name typed is split rather
     * than ending up as "Yassine Tadlaoui Tadlaoui". Gives back the first
     * name and the family name to store.
     */
    fun split(typed: String, familyName: String): Pair<String, String> {
        val name = typed.trim()
        val family = familyName.trim()
        if (family.isEmpty()) return name to ""
        val foldedName = fold(name)
        val foldedFamily = fold(family)
        if (foldedName.length > foldedFamily.length && foldedName.endsWith(" $foldedFamily")) {
            return name.dropLast(family.length).trim() to family
        }
        return name to family
    }

    /**
     * The same, going by the family names already in use when nobody's in
     * particular is expected: "Inès Belkacemi" is Inès of the Belkacemis once
     * there is one of them here, and one whole name until then - which of two
     * unknown words is the family is not something to guess.
     */
    fun splitKnown(typed: String, expected: String, known: Collection<String>): Pair<String, String> {
        if (expected.isNotBlank()) return split(typed, expected)
        val folded = fold(typed.trim())
        val family = known.map { it.trim() }.filter { it.isNotEmpty() && folded.endsWith(" " + fold(it)) }.maxByOrNull { it.length }
        return split(typed, family.orEmpty())
    }

    /** Lower case, accents off, Arabic short vowels off: what two spellings are compared by. */
    fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(COMBINING, "")
            .replace(TATWEEL, "")
            .replace(Regex("\\s+"), " ")

    // Covers Latin accents (U+0300-036F) and the Arabic harakat (U+064B-065F, U+0670).
    private val COMBINING = Regex("[\\u0300-\\u036f\\u064b-\\u065f\\u0670]")
    private val TATWEEL = Regex("\\u0640")
}
