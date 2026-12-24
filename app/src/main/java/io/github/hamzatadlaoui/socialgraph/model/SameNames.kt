package io.github.hamzatadlaoui.socialgraph.model

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.graph.PeopleGraph
import io.github.hamzatadlaoui.socialgraph.graph.fatherOf
import io.github.hamzatadlaoui.socialgraph.graph.parentsOf
import io.github.hamzatadlaoui.socialgraph.graph.partnersOf

/**
 * What tells two people of the same name apart, in the order a family would
 * reach for it: whose child, then whose husband or wife, then how old. Only
 * worked out for names that really are shared; everyone else needs no help.
 */
object SameNames {

    sealed interface Hint {
        data class ChildOf(val parentId: String) : Hint
        data class PartnerOf(val partnerId: String) : Hint
        data class BornIn(val year: Int) : Hint
    }

    fun hints(people: List<PersonEntity>, graph: PeopleGraph): Map<String, Hint> {
        val byId = people.associateBy { it.id }
        val genderOf = { id: String -> byId[id]?.effectiveGender ?: Gender.UNKNOWN }
        return people.groupBy { PeopleSearch.words(it.fullName).toSet() }.values
            .filter { it.size > 1 }
            .flatten()
            .mapNotNull { person ->
                val parent = fatherOf(graph, person.id, genderOf) ?: graph.parentsOf(person.id).firstOrNull()
                val partner = graph.partnersOf(person.id).firstOrNull()
                val hint = when {
                    parent != null && parent in byId -> Hint.ChildOf(parent)
                    partner != null && partner in byId -> Hint.PartnerOf(partner)
                    else -> person.birth.year?.let { Hint.BornIn(it) }
                }
                hint?.let { person.id to it }
            }
            .toMap()
    }
}
