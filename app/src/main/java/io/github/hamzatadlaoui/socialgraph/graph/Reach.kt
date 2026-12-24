package io.github.hamzatadlaoui.socialgraph.graph

/**
 * How much of the family goes along with one person, in the words a family
 * uses rather than in steps or generations.
 *
 * Deliberately not the family tree's own walk: that one follows partners
 * sideways into their families without limit, which is right for looking and
 * wrong for sending - half of somebody else's family would go along.
 */
enum class Reach {
    /** Just them. */
    ALONE,

    /** Parents, brothers and sisters, partner, children. */
    CLOSE_FAMILY,

    /** Children, their children and so on, with the partners who go with them. */
    DESCENDANTS,

    /** Everyone related by blood, however far, with the partners who go with them - but not those partners' families. */
    RELATIVES,
}

fun PeopleGraph.within(personId: String, reach: Reach): Set<String> = when (reach) {
    Reach.ALONE -> setOf(personId)
    Reach.CLOSE_FAMILY ->
        linkedSetOf(personId) + partnersOf(personId) + parentsOf(personId) + siblingLike(personId) + childrenOf(personId)
    Reach.DESCENDANTS -> withPartners(closure(listOf(personId)) { childrenOf(it) })
    Reach.RELATIVES -> {
        val ancestors = closure(listOf(personId)) { parentsOf(it) }
        // A brother may be recorded as one without anyone having said who the parents were.
        val roots = ancestors + ancestors.flatMap { siblingsOf(it) }
        withPartners(closure(roots) { childrenOf(it) })
    }
}

private fun PeopleGraph.withPartners(ids: Set<String>): Set<String> = ids + ids.flatMap { partnersOf(it) }

private fun closure(from: Collection<String>, next: (String) -> List<String>): Set<String> {
    val seen = LinkedHashSet(from)
    val queue = ArrayDeque(from)
    while (queue.isNotEmpty()) for (id in next(queue.removeFirst())) if (seen.add(id)) queue += id
    return seen
}
