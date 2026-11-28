package io.github.hamzatadlaoui.socialgraph.model

/**
 * Whether someone is a man or a woman, when the user has said so.
 *
 * English gets by with "parent", "sibling" and "cousin", but French and
 * Arabic do not: a name is "ibn" or "bint" someone, an uncle on the father's
 * side is a different word from one on the mother's, and nobody says
 * "frère ou sœur" about their own brother. So the app asks - optionally, the
 * way it asks for everything - and falls back to the neutral word whenever
 * it has not been told.
 */
enum class Gender {
    UNKNOWN,
    MAN,
    WOMAN;

    /** What the database and the backup hold: the name, or nothing for [UNKNOWN]. */
    fun store(): String = if (this == UNKNOWN) "" else name

    companion object {
        fun fromName(name: String?): Gender = entries.firstOrNull { it != UNKNOWN && it.name == name } ?: UNKNOWN

        private val MASCULINE = setOf("he", "him", "his", "il", "lui", "هو")
        private val FEMININE = setOf("she", "her", "hers", "elle", "هي")

        /**
         * A best reading of whatever was typed into the pronouns field, for
         * the people recorded before there was a gender to set: "he/him",
         * "il", "هو" read as a man, "she/her", "elle", "هي" as a woman.
         * Anything mixed or neutral - "they/them", "he/she" - is left as
         * [UNKNOWN] rather than guessed at.
         */
        fun fromPronouns(pronouns: String): Gender {
            val words = pronouns.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }.toSet()
            val masculine = words.any { it in MASCULINE }
            val feminine = words.any { it in FEMININE }
            return when {
                masculine && !feminine -> MAN
                feminine && !masculine -> WOMAN
                else -> UNKNOWN
            }
        }
    }
}
