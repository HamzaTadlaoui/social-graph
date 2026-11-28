package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.graph.Edge
import io.github.hamzatadlaoui.socialgraph.graph.Kinship
import io.github.hamzatadlaoui.socialgraph.graph.PeopleGraph
import io.github.hamzatadlaoui.socialgraph.graph.fatherOf
import io.github.hamzatadlaoui.socialgraph.graph.formatNasab
import io.github.hamzatadlaoui.socialgraph.graph.impliedKin
import io.github.hamzatadlaoui.socialgraph.graph.parentLineOf
import io.github.hamzatadlaoui.socialgraph.graph.paternalLine
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.Gender.MAN
import io.github.hamzatadlaoui.socialgraph.model.Gender.WOMAN
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.PARENT_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.SIBLING_OF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LineageTest {

    private var pairs = 0

    private fun tie(a: String, b: String, type: RelationshipType): List<Edge> {
        val pairId = "pair-${pairs++}"
        return listOf(Edge(pairId, a, b, type), Edge(pairId, b, a, type.inverse))
    }

    private fun genders(vararg pairs: Pair<String, Gender>): (String) -> Gender {
        val map = pairs.toMap()
        return { map[it] ?: Gender.UNKNOWN }
    }

    @Test
    fun `the father is the one parent marked as a man`() {
        val graph = PeopleGraph(tie("ahmed", "hamza", PARENT_OF) + tie("fatima", "hamza", PARENT_OF))

        assertEquals("ahmed", fatherOf(graph, "hamza", genders("ahmed" to MAN, "fatima" to WOMAN)))
    }

    @Test
    fun `nobody is taken for the father without being marked a man`() {
        val graph = PeopleGraph(tie("ahmed", "hamza", PARENT_OF) + tie("fatima", "hamza", PARENT_OF))

        // Fatima being a woman does not make Ahmed a man: that is not the app's to decide.
        assertNull(fatherOf(graph, "hamza", genders("fatima" to WOMAN)))
        assertNull(fatherOf(graph, "hamza", genders("ahmed" to MAN, "fatima" to MAN)))
    }

    @Test
    fun `the paternal line goes up through fathers only, nearest first`() {
        val graph = PeopleGraph(
            tie("mohammed", "ahmed", PARENT_OF) +
                tie("ahmed", "hamza", PARENT_OF) +
                tie("fatima", "hamza", PARENT_OF) +
                tie("khadija", "ahmed", PARENT_OF),
        )
        val genderOf = genders("mohammed" to MAN, "ahmed" to MAN, "fatima" to WOMAN, "khadija" to WOMAN)

        assertEquals(listOf("ahmed", "mohammed"), paternalLine(graph, "hamza", genderOf))
    }

    @Test
    fun `the paternal line stops at the limit, and at a loop`() {
        val graph = PeopleGraph(
            tie("c", "b", PARENT_OF) + tie("b", "a", PARENT_OF) + tie("a", "c", PARENT_OF),
        )
        val genderOf = genders("a" to MAN, "b" to MAN, "c" to MAN)

        assertEquals(listOf("b", "c"), paternalLine(graph, "a", genderOf, limit = 5))
        assertEquals(listOf("b"), paternalLine(graph, "a", genderOf, limit = 1))
    }

    @Test
    fun `a nasab says ibn for a son and bint for a daughter, then ibn all the way up`() {
        assertEquals(
            "Hamza ibn Ahmed ibn Mohammed Tadlaoui",
            formatNasab("Hamza", false, listOf("Ahmed", "Mohammed"), "Tadlaoui", "ibn", "bint"),
        )
        assertEquals(
            "Salma bint Ahmed ibn Mohammed",
            formatNasab("Salma", true, listOf("Ahmed", "Mohammed"), "", "ibn", "bint"),
        )
        assertEquals("حمزة بن أحمد", formatNasab("حمزة", false, listOf("أحمد"), "", "بن", "بنت"))
    }

    @Test
    fun `a name with no known father has no nasab`() {
        assertEquals("", formatNasab("Hamza", false, emptyList(), "Tadlaoui", "ibn", "bint"))
    }

    @Test
    fun `an aunt or uncle and a cousin know which parent they come through`() {
        val graph = PeopleGraph(
            tie("grandpa", "ahmed", PARENT_OF) +
                tie("grandpa", "youssef", PARENT_OF) +
                tie("ahmed", "hamza", PARENT_OF) +
                tie("fatima", "hamza", PARENT_OF) +
                tie("youssef", "karim", PARENT_OF),
        )
        val implied = impliedKin(graph, "hamza")

        val uncle = implied.first { it.personId == "youssef" }
        assertEquals(Kinship.AUNT_OR_UNCLE, uncle.kinship)
        assertEquals("ahmed", parentLineOf(graph, "hamza", uncle))

        val cousin = implied.first { it.personId == "karim" }
        assertEquals(Kinship.COUSIN, cousin.kinship)
        assertEquals("youssef", cousin.throughId)
        assertEquals("ahmed", parentLineOf(graph, "hamza", cousin))
    }

    @Test
    fun `a relation that does not come down through a parent has no side`() {
        val graph = PeopleGraph(tie("hamza", "sara", SIBLING_OF) + tie("sara", "lina", PARENT_OF))
        val niece = impliedKin(graph, "hamza").first { it.personId == "lina" }

        assertEquals(Kinship.NIECE_OR_NEPHEW, niece.kinship)
        assertNull(parentLineOf(graph, "hamza", niece))
    }

    @Test
    fun `pronouns stand in for a gender nobody has set`() {
        assertEquals(MAN, Gender.fromPronouns("he/him"))
        assertEquals(WOMAN, Gender.fromPronouns("She / Her"))
        assertEquals(MAN, Gender.fromPronouns("il"))
        assertEquals(WOMAN, Gender.fromPronouns("elle"))
        assertEquals(WOMAN, Gender.fromPronouns("هي"))
        assertEquals(Gender.UNKNOWN, Gender.fromPronouns("they/them"))
        assertEquals(Gender.UNKNOWN, Gender.fromPronouns("he/she"))
        assertEquals(Gender.UNKNOWN, Gender.fromPronouns(""))

        val unset = PersonEntity(displayName = "Sam", pronouns = "she/her")
        assertEquals(WOMAN, unset.effectiveGender)
        assertEquals(MAN, unset.copy(gender = MAN).effectiveGender)
    }

    @Test
    fun `gender is stored as its name, and unknown as nothing`() {
        assertEquals("", Gender.UNKNOWN.store())
        assertEquals("WOMAN", WOMAN.store())
        assertEquals(WOMAN, Gender.fromName("WOMAN"))
        assertEquals(Gender.UNKNOWN, Gender.fromName(""))
        assertEquals(Gender.UNKNOWN, Gender.fromName("nonsense"))
    }
}
