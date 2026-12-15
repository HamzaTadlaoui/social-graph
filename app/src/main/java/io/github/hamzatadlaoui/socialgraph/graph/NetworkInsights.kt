package io.github.hamzatadlaoui.socialgraph.graph

import io.github.hamzatadlaoui.socialgraph.model.RelationshipType

/** A person and how many others they are directly tied to. */
data class Degree(val personId: String, val ties: Int)

/**
 * A few honest numbers about the shape of the whole database: who is the hub,
 * who has been left out, whether it is one network or several islands.
 */
data class NetworkInsights(
    val people: Int,
    val ties: Int,
    val familyTies: Int,
    val otherTies: Int,
    /** People with no tie at all, in the order given. */
    val unconnected: List<String>,
    val mostConnected: List<Degree>,
    /** Separate islands, not counting people with no ties. */
    val clusters: Int,
    val largestCluster: Int,
    val tiesByType: Map<RelationshipType, Int>,
)

/**
 * [edges] holds both directions of every tie, as the graph does; each tie is
 * counted once, by its pair id.
 */
fun networkInsights(personIds: List<String>, edges: List<Edge>, top: Int = 5): NetworkInsights {
    val known = personIds.toSet()
    val valid = edges.filter { it.fromId in known && it.toId in known && it.fromId != it.toId }
    val oncePerTie = valid.distinctBy { it.pairId }

    val neighbours = HashMap<String, MutableSet<String>>()
    for (edge in valid) neighbours.getOrPut(edge.fromId) { linkedSetOf() } += edge.toId

    val unconnected = personIds.filter { neighbours[it].isNullOrEmpty() }

    val mostConnected = personIds
        .map { Degree(it, neighbours[it]?.size ?: 0) }
        .filter { it.ties > 0 }
        .sortedWith(compareByDescending<Degree> { it.ties }.thenBy { personIds.indexOf(it.personId) })
        .take(top)

    val seen = HashSet<String>()
    val sizes = mutableListOf<Int>()
    for (start in personIds) {
        if (neighbours[start].isNullOrEmpty() || !seen.add(start)) continue
        var size = 0
        val stack = ArrayDeque(listOf(start))
        while (stack.isNotEmpty()) {
            val at = stack.removeLast()
            size++
            for (next in neighbours[at].orEmpty()) if (seen.add(next)) stack += next
        }
        sizes += size
    }

    // A tie is stored both ways round, and the two rows carry inverse types;
    // count it under whichever reads first so "parent" is not also "child".
    val byType = oncePerTie.groupingBy { canonical(it.type) }.eachCount()

    return NetworkInsights(
        people = personIds.size,
        ties = oncePerTie.size,
        familyTies = oncePerTie.count { it.type.isFamily },
        otherTies = oncePerTie.count { !it.type.isFamily },
        unconnected = unconnected,
        mostConnected = mostConnected,
        clusters = sizes.size,
        largestCluster = sizes.maxOrNull() ?: 0,
        tiesByType = byType.toSortedMap(compareBy { it.ordinal }),
    )
}

private fun canonical(type: RelationshipType): RelationshipType =
    if (type.inverse.ordinal < type.ordinal) type.inverse else type
