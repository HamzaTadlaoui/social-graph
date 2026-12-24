package io.github.hamzatadlaoui.socialgraph

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.FileName
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.graph.PeopleGraph
import io.github.hamzatadlaoui.socialgraph.graph.Reach
import io.github.hamzatadlaoui.socialgraph.graph.within
import io.github.hamzatadlaoui.socialgraph.model.Day
import io.github.hamzatadlaoui.socialgraph.model.FamilyNames
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.NameOrder
import io.github.hamzatadlaoui.socialgraph.model.OccasionKind
import io.github.hamzatadlaoui.socialgraph.model.Occasions
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.PARENT_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.SIBLING_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.SPOUSE_OF
import io.github.hamzatadlaoui.socialgraph.model.SameNames
import io.github.hamzatadlaoui.socialgraph.model.SamePerson
import io.github.hamzatadlaoui.socialgraph.model.TypedDate
import io.github.hamzatadlaoui.socialgraph.ui.drawing.Viewport
import io.github.hamzatadlaoui.socialgraph.ui.elided
import io.github.hamzatadlaoui.socialgraph.ui.people.PersonForm
import io.github.hamzatadlaoui.socialgraph.ui.share.FamilyPicture
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The small deciders the December swarm added: who goes along, who is who, and how it is said. */
class SwarmHelpersTest {

    private fun ties(vararg rows: Triple<String, RelationshipType, String>): List<RelationshipEntity> =
        rows.flatMap { (from, type, to) -> RelationshipEntity(fromId = from, toId = to, type = type).let { listOf(it, it.inverse()) } }

    private fun person(id: String, name: String, last: String = "", birth: FuzzyDate = FuzzyDate.Unknown, createdAt: Long = 0) =
        PersonEntity(id = id, displayName = name, lastName = last, birth = birth, createdAt = createdAt)

    // Who goes along

    @Test
    fun `half of somebody else's family does not come along`() {
        val graph = PeopleGraph.of(
            ties(
                Triple("grandad", PARENT_OF, "dad"), Triple("grandad", PARENT_OF, "aunt"), Triple("aunt", PARENT_OF, "cousin"),
                Triple("dad", PARENT_OF, "me"), Triple("me", SPOUSE_OF, "wife"), Triple("wifesdad", PARENT_OF, "wife"),
                Triple("wifesdad", PARENT_OF, "inlaw"), Triple("me", PARENT_OF, "kid"), Triple("kid", SPOUSE_OF, "kidswife"),
                Triple("me", RelationshipType.FRIEND_OF, "friend"), Triple("grandad", SIBLING_OF, "greatuncle"),
            ),
        )
        assertEquals(setOf("me"), graph.within("me", Reach.ALONE))
        assertEquals(setOf("me", "wife", "dad", "kid"), graph.within("me", Reach.CLOSE_FAMILY))
        assertEquals(setOf("me", "wife", "kid", "kidswife"), graph.within("me", Reach.DESCENDANTS))
        assertEquals(
            setOf("me", "wife", "kid", "kidswife", "dad", "grandad", "aunt", "cousin", "greatuncle"),
            graph.within("me", Reach.RELATIVES),
        )
    }

    // Who is who

    @Test
    fun `a name alone is a question, a birthday or a shared relative settles it`() {
        val mine = listOf(person("m1", "Mohammed", "Alami"), person("m2", "Leïla", "Alami", FuzzyDate(1985, 2, 2)), person("m3", "Omar", "Alami"))
        val myTies = ties(Triple("m1", PARENT_OF, "m2"))
        val theirs = listOf(person("t1", "Mohammed", "El Alami"), person("t2", "Leila", "Alami", FuzzyDate(1985, 2, 2)), person("t3", "Omar", "Alami"), person("t4", "Nadia", "Alami"))
        val theirTies = ties(Triple("t1", PARENT_OF, "t2"))

        val found = SamePerson.match(theirs, theirTies, mine, myTies)
        assertEquals(SamePerson.Match("m2", sure = true), found["t2"])
        assertEquals(SamePerson.Match("m1", sure = true), found["t1"])
        assertEquals(SamePerson.Match("m3", sure = false), found["t3"])
        assertFalse("t4" in found)
    }

    @Test
    fun `the same mother with another birth year is asked about, not added a second time`() {
        val mine = listOf(person("m1", "Naïma", "Belkacemi", FuzzyDate(1960)), person("m2", "Leïla", "Slimani", FuzzyDate(1986, 1, 4)), person("m3", "Naïma", "Belkacemi", FuzzyDate(1900)))
        val theirs = listOf(person("t1", "Naima", "Belkacemi", FuzzyDate(1959)), person("t2", "Leila", "Slimani", FuzzyDate(1986, 1, 4)))
        val found = SamePerson.match(theirs, ties(Triple("t1", PARENT_OF, "t2")), mine, ties(Triple("m1", PARENT_OF, "m2")))
        assertEquals(SamePerson.Match("m1", sure = false), found["t1"])
    }

    @Test
    fun `different birthdays, a tie between them, or three of one name are not one person`() {
        val father = person("a", "Ahmed", "Alami", FuzzyDate(1950))
        val son = person("b", "Ahmed", "Alami")
        assertTrue(SamePerson.twice(listOf(father, son), ties(Triple("a", PARENT_OF, "b"))).isEmpty())
        assertTrue(SamePerson.twice(listOf(father, son.copy(birth = FuzzyDate(1980))), emptyList()).isEmpty())
        // First names alone say nothing.
        assertTrue(SamePerson.twice(listOf(person("a", "Ahmed"), person("b", "Ahmed")), emptyList()).isEmpty())
        // The one that was there first is the one to keep.
        val pair = SamePerson.twice(listOf(son.copy(createdAt = 9), father.copy(createdAt = 1)), emptyList()).single()
        assertEquals("a" to "b", pair.first.id to pair.second.id)
    }

    @Test
    fun `two of one name are told apart by their father first, and nobody else is`() {
        val people = listOf(person("a", "Ahmed", "Alami"), person("b", "Ahmed", "Alami", FuzzyDate(1950)), person("c", "Zineb", "Alami"), person("dad", "Omar", "Alami"))
        val hints = SameNames.hints(people, PeopleGraph.of(ties(Triple("dad", PARENT_OF, "a"), Triple("dad", PARENT_OF, "c"))))
        assertEquals(mapOf("a" to SameNames.Hint.ChildOf("dad"), "b" to SameNames.Hint.BornIn(1950)), hints)
    }

    @Test
    fun `everybody on the list is in the picture, friends and strangers included`() {
        val people = listOf("me", "friend", "cousin", "nobody", "else").map { person(it, it) }
        val rows = ties(Triple("me", RelationshipType.FRIEND_OF, "friend"), Triple("friend", SIBLING_OF, "cousin"))
        val state = FamilyPicture.everybody(people[0], Contents(people = people, relationships = rows))
        assertEquals(people.map { it.id }.toSet(), state.nodes.map { it.person.id }.toSet())
        assertEquals("nobody stands on top of anybody", people.size, state.nodes.map { it.at }.toSet().size)
    }

    // Where one is looking

    @Test
    fun `however hard it is swiped, the family stays in sight`() {
        val view = Size(1000f, 1500f)
        val viewport = Viewport(nearest = 4f, furthest = 0.1f).apply { extent = Rect(-400f, -300f, 400f, 300f) }
        repeat(20) { viewport.transform(Offset(500f, 750f), Offset(900f, 900f), 1f, view) }
        assertEquals(Offset(400f, 300f), viewport.pan)
        repeat(20) { viewport.transform(Offset(500f, 750f), Offset(-900f, 0f), 1f, view) }
        assertEquals(Offset(-400f, 300f), viewport.pan)
        // Zooming with the buttons keeps to what is in the middle.
        viewport.zoom(2f)
        assertEquals(Offset(-800f, 600f), viewport.pan)
    }

    // How it is written

    @Test
    fun `Élodie is with the E's, and Arabic names are in their own order`() {
        assertEquals(listOf("Amine", "Élodie", "Fatima", "Zoé"), NameOrder.sorted(listOf("Zoé", "Élodie", "Fatima", "Amine"), Locale.FRENCH) { it })
        assertEquals("E", NameOrder.letter("Élodie"))
        assertEquals("#", NameOrder.letter("  "))
        assertEquals(NameOrder.letter("احمد"), NameOrder.letter("أحمد"))
    }

    @Test
    fun `French says d'Adam and de Karim`() {
        assertEquals("Fille d’%1\$s", elided("Fille de %1\$s", listOf("Adam")))
        assertEquals("Fille d’%1\$s", elided("Fille de %1\$s", listOf("Élodie")))
        assertEquals("Fille de %1\$s", elided("Fille de %1\$s", listOf("Karim")))
        assertEquals("Fille de %1\$s", elided("Fille de %1\$s", listOf("Yanis")))
        assertEquals("%1\$s de %2\$s", elided("%1\$s de %2\$s", listOf("Adam", "Karim")))
        assertEquals("%1\$s d’%2\$s", elided("%1\$s de %2\$s", listOf("Karim", "Imane")))
    }

    @Test
    fun `a date put back in its field is one a person would type, and reads as the same date`() {
        val dates = listOf(
            FuzzyDate(1974, 3, 12), FuzzyDate(1974, 3), FuzzyDate(1974), FuzzyDate(1974, approximate = true),
            FuzzyDate(2004, 2, 29), FuzzyDate(1974, 3, 12, approximate = true),
        )
        for (date in dates) assertEquals(date.typed(), TypedDate.Read(date), TypedDate.read(date.typed()))
        assertEquals("12/03/1974", FuzzyDate(1974, 3, 12).typed())
        assertEquals("", FuzzyDate.Unknown.typed())
    }

    @Test
    fun `a day that does not exist is kept to be asked about, and never put on the Calendar`() {
        assertEquals(29, FuzzyDate.daysIn(2004, 2))
        assertEquals(28, FuzzyDate.daysIn(1900, 2))
        val february = FuzzyDate.parse("1974-02-31")
        assertEquals(31, february.day)
        assertFalse(february.exists)
        assertTrue(Occasions.upcoming(listOf(person("a", "A", birth = february)), emptyList(), emptyList(), emptyList(), Day(2026, 1, 1)).isEmpty())
    }

    @Test
    fun `a file name with a way out of its folder is no name at all`() {
        for (bad in listOf("", ".", "..", "../a.jpg", "a/b.jpg", "a\\b.jpg", "/etc/hosts")) assertFalse(bad, FileName.isPlain(bad))
        assertTrue(FileName.isPlain("3f0c.jpg"))
    }

    @Test
    fun `what was typed in the form survives the phone closing the app`() {
        val form = PersonForm(displayName = "Leïla", lastName = "Alami", born = "12/03", notes = "two\nlines", isMe = true)
        assertEquals(form, PersonForm.unpacked(form.packed()))
        assertEquals(null, PersonForm.unpacked(listOf("too", "short")))
    }

    @Test
    fun `a whole name typed in one field is a first and a family name when that family is known`() {
        assertEquals("Mourad" to "El Idrissi", FamilyNames.splitKnown("Mourad El Idrissi", "", listOf("El Idrissi", "Alami")))
        assertEquals("Mourad Nobody" to "", FamilyNames.splitKnown("Mourad Nobody", "", listOf("Alami")))
    }

    @Test
    fun `no wedding day for a couple one of whom has died`() {
        val people = listOf(person("a", "A"), person("b", "B").copy(death = FuzzyDate(2020, 1, 1)), person("c", "C"), person("d", "D"))
        val wed = FuzzyDate(1980, 6, 1)
        val rows = listOf("a" to "b", "c" to "d").flatMap { (x, y) ->
            RelationshipEntity(fromId = x, toId = y, type = SPOUSE_OF, start = wed).let { listOf(it, it.inverse()) }
        }
        val ahead = Occasions.upcoming(people, rows, emptyList(), emptyList(), Day(2026, 1, 1)).filter { it.kind == OccasionKind.ANNIVERSARY }
        assertEquals(listOf(setOf("c", "d")), ahead.map { it.people.toSet() })
    }
}
