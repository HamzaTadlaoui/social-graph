package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.PersonDateEntity
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.model.Day
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.Occasion
import io.github.hamzatadlaoui.socialgraph.model.OccasionKind
import io.github.hamzatadlaoui.socialgraph.model.Occasions
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.ageOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OccasionsTest {

    private val today = Day(2026, 11, 28)

    private fun person(id: String, birth: String = "", death: String = "") =
        PersonEntity(id = id, displayName = id, birth = FuzzyDate.parse(birth), death = FuzzyDate.parse(death))

    private fun upcoming(
        people: List<PersonEntity> = emptyList(),
        ties: List<RelationshipEntity> = emptyList(),
        events: List<EventEntity> = emptyList(),
        dates: List<PersonDateEntity> = emptyList(),
        within: Int = Occasions.YEAR,
    ): List<Occasion> = Occasions.upcoming(people, ties, events, dates, today, within)

    @Test
    fun `a birthday comes with the age turned, and a death turns it into a memorial`() {
        val found = upcoming(listOf(person("abi", "1943-12-01"), person("jinat", "1950-01-02", "2016-09-14")))
        assertEquals(listOf(OccasionKind.BIRTHDAY, OccasionKind.MEMORIAL), found.map { it.kind })

        val birthday = found[0]
        assertEquals(Day(2026, 12, 1), birthday.on)
        assertEquals(3, birthday.daysAway)
        assertEquals(83, birthday.years)

        val memorial = found[1]
        assertEquals(Day(2027, 9, 14), memorial.on)
        assertEquals(11, memorial.years)
    }

    @Test
    fun `a whole year ahead holds every yearly date once, soonest first`() {
        val found = upcoming(
            listOf(person("today", "1990-11-28"), person("yesterday", "1990-11-27"), person("soon", "1990-12-25")),
        )
        assertEquals(listOf("today", "soon", "yesterday"), found.map { it.sourceId })
        assertEquals(0, found[0].daysAway)
        assertEquals(364, found[2].daysAway)
    }

    @Test
    fun `dates with no day, or only an approximate year, are handled honestly`() {
        val found = upcoming(listOf(person("year", "1974"), person("month", "1974-03"), person("about", "c.1974-12-01")))
        assertEquals(listOf("about"), found.map { it.sourceId })
        assertNull(found.single().years)
    }

    @Test
    fun `a dated tie has an anniversary, once for the pair, unless it has ended`() {
        val married = RelationshipEntity(
            fromId = "latifa",
            toId = "abi",
            type = RelationshipType.SPOUSE_OF,
            start = FuzzyDate.parse("1970-06-12"),
        )
        val divorced = RelationshipEntity(
            fromId = "a",
            toId = "b",
            type = RelationshipType.SPOUSE_OF,
            start = FuzzyDate.parse("1990-06-12"),
            end = FuzzyDate.parse("2000"),
        )
        val found = upcoming(ties = listOf(married, married.inverse(), divorced, divorced.inverse()))

        val anniversary = found.single()
        assertEquals(OccasionKind.ANNIVERSARY, anniversary.kind)
        assertEquals(Day(2027, 6, 12), anniversary.on)
        assertEquals(57, anniversary.years)
        assertEquals(setOf("latifa", "abi"), anniversary.people.toSet())
        assertEquals(RelationshipType.SPOUSE_OF, anniversary.tieType)
    }

    @Test
    fun `a yearly event comes back, a one-off one shows only while still to come`() {
        val gathering = EventEntity(id = "eid", title = "Eid lunch", date = FuzzyDate.parse("2020-12-20"), yearly = true)
        val past = EventEntity(id = "past", title = "Invitation", date = FuzzyDate.parse("2026-10-29"))
        val coming = EventEntity(id = "coming", title = "Wedding", date = FuzzyDate.parse("2027-01-15"))
        val found = upcoming(events = listOf(gathering, past, coming))

        assertEquals(listOf("eid", "coming"), found.map { it.sourceId })
        assertEquals(OccasionKind.YEARLY_EVENT, found[0].kind)
        assertEquals(6, found[0].years)
        assertEquals("Eid lunch", found[0].label)
        assertEquals(OccasionKind.EVENT, found[1].kind)
        assertNull(found[1].years)
    }

    @Test
    fun `a person's own dates come back yearly, or once, and go with the person`() {
        val people = listOf(person("hamza"))
        val dates = listOf(
            PersonDateEntity(id = "met", personId = "hamza", label = "First met", date = FuzzyDate.parse("2015-12-03")),
            PersonDateEntity(
                id = "trip",
                personId = "hamza",
                label = "Trip",
                date = FuzzyDate.parse("2027-02-01"),
                yearly = false,
            ),
            PersonDateEntity(id = "gone", personId = "deleted", label = "x", date = FuzzyDate.parse("2015-12-03")),
        )
        val found = upcoming(people, dates = dates)
        assertEquals(listOf("met", "trip"), found.map { it.sourceId })
        assertEquals(11, found[0].years)
        assertEquals("First met", found[0].label)
        assertEquals(listOf("hamza"), found[0].people)
    }

    @Test
    fun `a yearly date whose first time is ahead shows that day, without a count`() {
        val dates = listOf(
            PersonDateEntity(id = "wed", personId = "p", label = "Wedding", date = FuzzyDate.parse("2027-04-10")),
        )
        val found = upcoming(listOf(person("p")), dates = dates).single()
        assertEquals(Day(2027, 4, 10), found.on)
        assertNull(found.years)
    }

    @Test
    fun `an age is only given when it is certain`() {
        assertEquals(82, ageOn(FuzzyDate.parse("1943-12-01"), today))
        assertEquals(83, ageOn(FuzzyDate.parse("1943-12-01"), Day(2026, 12, 1)))
        assertEquals(36, ageOn(FuzzyDate.parse("1990-03"), today))
        // Born some day in November: 36 or 35 on the 28th, nobody can say.
        assertNull(ageOn(FuzzyDate.parse("1990-11"), today))
        assertNull(ageOn(FuzzyDate.parse("1990"), today))
        assertNull(ageOn(FuzzyDate.parse("c.1990-01-01"), today))
        assertNull(ageOn(FuzzyDate.parse("2030-01-01"), today))
    }

    @Test
    fun `weekdays count from Monday`() {
        assertEquals(5, Day(2026, 11, 28).weekday) // a Saturday
        assertEquals(0, Day(2026, 11, 30).weekday) // a Monday
        assertEquals(3, Day(1970, 1, 1).weekday) // a Thursday
        assertEquals(6, Day(1969, 12, 28).weekday) // a Sunday, before 1970
    }

    @Test
    fun `29 February falls on the 28th in other years, and the window is respected`() {
        val found = upcoming(listOf(person("leap", "2000-02-29")))
        assertEquals(Day(2027, 2, 28), found.single().on)
        assertTrue(upcoming(listOf(person("leap", "2000-02-29")), within = 30).isEmpty())
    }
}
