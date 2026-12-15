package io.github.hamzatadlaoui.socialgraph.graph

import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import java.text.Normalizer

/** The parts of a person that say whether they might be someone already in the list. */
data class Candidate(
    val id: String,
    val displayName: String,
    val lastName: String = "",
    val nickname: String = "",
    val birth: FuzzyDate = FuzzyDate.Unknown,
)

enum class DuplicateReason { SAME_NAME, SWAPPED_NAME, NICKNAME, SIMILAR_SPELLING, SAME_BIRTH }

data class DuplicatePair(
    val firstId: String,
    val secondId: String,
    val score: Int,
    val reasons: List<DuplicateReason>,
)

/**
 * Pairs of people who may be one person entered twice, most likely first.
 *
 * Deliberately a suggestion engine, never an automatic one: it only ever says
 * "these look alike", and a person decides. A shared birth date alone is not
 * enough - it needs a name signal too - and two people whose recorded birth
 * years differ are never offered, because that is the one thing a typo does
 * not explain. Pairs for which [isLinked] is true are left out: a parent and a
 * child who share a name are a family, not a mistake.
 */
fun findDuplicates(
    people: List<Candidate>,
    isLinked: (String, String) -> Boolean = { _, _ -> false },
): List<DuplicatePair> {
    val prepared = people.map { Prepared(it, normalise(it.displayName), normalise(it.lastName), normalise(it.nickname)) }
    val found = mutableListOf<DuplicatePair>()

    for (i in prepared.indices) for (j in i + 1 until prepared.size) {
        val a = prepared[i]
        val b = prepared[j]
        if (isLinked(a.person.id, b.person.id)) continue
        if (birthsDisagree(a.person.birth, b.person.birth)) continue

        val reasons = mutableListOf<DuplicateReason>()
        var score = 0

        val fullA = a.first + a.last
        val fullB = b.first + b.last
        when {
            fullA.isNotEmpty() && fullA == fullB -> { reasons += DuplicateReason.SAME_NAME; score += 80 }
            fullA.isNotEmpty() && (a.first + a.last) == (b.last + b.first) && a.last.isNotEmpty() ->
                { reasons += DuplicateReason.SWAPPED_NAME; score += 70 }
            fullA.length >= 6 && fullB.length >= 6 && withinOneEdit(fullA, fullB) ->
                { reasons += DuplicateReason.SIMILAR_SPELLING; score += 55 }
        }
        if (nicknameMatches(a, b) || nicknameMatches(b, a)) {
            reasons += DuplicateReason.NICKNAME
            score += 50
        }
        if (reasons.isEmpty()) continue

        if (sameBirth(a.person.birth, b.person.birth)) {
            reasons += DuplicateReason.SAME_BIRTH
            score += 20
        }
        found += DuplicatePair(a.person.id, b.person.id, score.coerceAtMost(100), reasons)
    }
    return found.sortedByDescending { it.score }
}

private class Prepared(val person: Candidate, val first: String, val last: String, val nick: String)

private fun nicknameMatches(owner: Prepared, other: Prepared): Boolean {
    if (owner.nick.isEmpty()) return false
    // "Bob" the nickname is "Bob" the other entry, or a surname-less first name
    // that matches it; never just any shared initial.
    return owner.nick == other.first + other.last || owner.nick == other.first
}

private fun sameBirth(a: FuzzyDate, b: FuzzyDate): Boolean =
    a.isKnown && b.isKnown && a.year == b.year && a.month == b.month && a.day == b.day

/** Two *exact* recorded years that differ cannot be the same person; approximate ones get a decade of slack. */
private fun birthsDisagree(a: FuzzyDate, b: FuzzyDate): Boolean {
    val ya = a.year ?: return false
    val yb = b.year ?: return false
    val slack = if (a.approximate || b.approximate) 5 else 0
    return kotlin.math.abs(ya - yb) > slack
}

internal fun normalise(text: String): String =
    Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD)
        .filter { it.isLetterOrDigit() }

/** True when [a] and [b] differ by at most one inserted, deleted or changed letter. */
internal fun withinOneEdit(a: String, b: String): Boolean {
    if (a == b) return true
    if (kotlin.math.abs(a.length - b.length) > 1) return false
    val (short, long) = if (a.length <= b.length) a to b else b to a
    var i = 0
    while (i < short.length && short[i] == long[i]) i++
    return if (short.length == long.length) short.substring(i + 1) == long.substring(i + 1)
    else short.substring(i) == long.substring(i + 1)
}
