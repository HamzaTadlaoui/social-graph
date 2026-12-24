package io.github.hamzatadlaoui.socialgraph.model

import java.text.Collator
import java.util.Locale

/**
 * Names in the order a reader expects them, which is not the order of their
 * character codes: that puts "Élodie" after "Zoé".
 */
object NameOrder {

    fun <T> sorted(items: List<T>, locale: Locale = Locale.getDefault(), name: (T) -> String): List<T> {
        val collator = Collator.getInstance(locale)
        return items.map { collator.getCollationKey(name(it).trim()) to it }.sortedBy { it.first }.map { it.second }
    }

    /** The letter a name is found under: "Élodie" under E, "أحمد" under ا, and anything that has no letter under #. */
    fun letter(name: String): String {
        val first = PeopleSearch.words(name).firstOrNull()?.firstOrNull() ?: return "#"
        return if (first.isLetter()) first.uppercase() else "#"
    }
}
