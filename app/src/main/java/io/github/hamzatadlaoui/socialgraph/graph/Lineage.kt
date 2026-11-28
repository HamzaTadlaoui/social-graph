package io.github.hamzatadlaoui.socialgraph.graph

import io.github.hamzatadlaoui.socialgraph.model.Gender

/**
 * Someone's father, when the app can say who that is: the one recorded
 * parent marked as a man. Two such parents, or none, and there is no telling
 * which is meant - so the answer is null rather than a guess, and nothing
 * built on top of it ("ibn", the father's family name) is offered.
 */
fun fatherOf(graph: PeopleGraph, personId: String, genderOf: (String) -> Gender): String? =
    graph.parentsOf(personId).filter { genderOf(it) == Gender.MAN }.singleOrNull()

/**
 * The father, his father, and so on up as far as is recorded, nearest
 * first and never more than [limit] deep - the chain an Arabic nasab is
 * read from: Hamza ibn Ahmed ibn Mohammed. Stops at the first generation
 * without a known father, and at anyone met twice, so a tie entered the
 * wrong way round cannot send it round in a circle.
 */
fun paternalLine(
    graph: PeopleGraph,
    personId: String,
    genderOf: (String) -> Gender,
    limit: Int = NASAB_DEPTH,
): List<String> {
    val line = mutableListOf<String>()
    val seen = mutableSetOf(personId)
    var current = personId
    while (line.size < limit) {
        val father = fatherOf(graph, current, genderOf) ?: break
        if (!seen.add(father)) break
        line += father
        current = father
    }
    return line
}

/**
 * Which of [personId]'s own parents an implied relation comes down through,
 * when it comes through exactly one - the father's side or the mother's.
 * English does not care; Arabic does, with a different word for an uncle on
 * each side (عم, خال) and for each kind of cousin. Null when the relation
 * does not run through a parent, or when it could run through either.
 */
fun parentLineOf(graph: PeopleGraph, personId: String, implied: Implied): String? {
    val through = implied.throughId ?: return null
    return when (implied.kinship) {
        Kinship.AUNT_OR_UNCLE, Kinship.GRANDPARENT, Kinship.HALF_SIBLING -> through
        Kinship.COUSIN ->
            graph.parentsOf(personId).filter { through in graph.siblingLike(it) }.singleOrNull()
        Kinship.GREAT_AUNT_OR_UNCLE, Kinship.GREAT_GRANDPARENT ->
            graph.parentsOf(personId).filter { through in graph.parentsOf(it) }.singleOrNull()
        else -> null
    }
}

/**
 * Puts a nasab into words: "Hamza ibn Ahmed ibn Mohammed Tadlaoui". The first
 * link is [bint] for a daughter and [ibn] otherwise; every link after it is
 * a father and his father, so always [ibn]. The family name, when there is
 * one, closes it. Nothing at all when no father is known - a bare name is
 * not a nasab.
 */
fun formatNasab(
    name: String,
    isDaughter: Boolean,
    ancestors: List<String>,
    familyName: String,
    ibn: String,
    bint: String,
): String {
    val names = ancestors.map { it.trim() }.filter { it.isNotEmpty() }
    if (names.isEmpty()) return ""
    return buildString {
        append(name.trim())
        names.forEachIndexed { index, ancestor ->
            append(' ')
            append(if (index == 0 && isDaughter) bint else ibn)
            append(' ')
            append(ancestor)
        }
        if (familyName.isNotBlank()) {
            append(' ')
            append(familyName.trim())
        }
    }
}

/**
 * Father and grandfather - the four-part name (name, father, grandfather,
 * family) is the form a nasab is usually written in, and what a list row
 * has room for. A person's own page reads the line further, to [LINEAGE_DEPTH].
 */
const val NASAB_DEPTH = 2

/** How far up a person's own page follows the line; past this it is genealogy, which is the family tree's job. */
const val LINEAGE_DEPTH = 6
