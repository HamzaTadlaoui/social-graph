package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.model.Day
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.UpcomingBirthday
import io.github.hamzatadlaoui.socialgraph.model.upcomingBirthdays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BirthdaysTest {

    private fun born(id: String, birth: String, death: String = "") =
        id to (FuzzyDate.parse(birth) to FuzzyDate.parse(death))

    @Test
    fun `days since 1970 agree with java time for every day of eight centuries`() {
        var date = LocalDate.of(1600, 1, 1)
        val end = LocalDate.of(2400, 12, 31)
        while (!date.isAfter(end)) {
            assertEquals(date.toString(), date.toEpochDay(), Day(date.year, date.monthValue, date.dayOfMonth).epochDay)
            date = date.plusDays(1)
        }
    }

    @Test
    fun `leap years follow the Gregorian rule`() {
        assertTrue(Day.isLeap(2000))
        assertTrue(Day.isLeap(2024))
        assertFalse(Day.isLeap(1900))
        assertFalse(Day.isLeap(2026))
    }

    @Test
    fun `a birthday today is no days away and says the age it turns`() {
        val today = Day(2026, 11, 28)
        assertEquals(
            listOf(UpcomingBirthday("a", Day(2026, 11, 28), 0, 36)),
            upcomingBirthdays(listOf(born("a", "1990-11-28")), today),
        )
    }

    @Test
    fun `a birthday already past this year comes round next year`() {
        val today = Day(2026, 11, 28)
        val people = listOf(born("a", "1980-11-01"))

        assertTrue(upcomingBirthdays(people, today).isEmpty())
        val next = upcomingBirthdays(people, today, within = 400).single()
        assertEquals(Day(2027, 11, 1), next.on)
        assertEquals(338, next.daysAway)
        assertEquals(47, next.turning)
    }

    @Test
    fun `the window carries over the new year`() {
        val next = upcomingBirthdays(listOf(born("a", "1980-01-05")), Day(2026, 12, 20)).single()
        assertEquals(Day(2027, 1, 5), next.on)
        assertEquals(16, next.daysAway)
        assertEquals(47, next.turning)
    }

    @Test
    fun `the last day of the window is in it and the day after is not`() {
        val today = Day(2026, 11, 28)
        val people = listOf(born("in", "1990-12-28"), born("out", "1990-12-29"))
        assertEquals(listOf("in"), upcomingBirthdays(people, today, within = 30).map { it.personId })
    }

    @Test
    fun `someone born on 29 February has the 28th in other years`() {
        val people = listOf(born("leap", "2000-02-29"))

        val plain = upcomingBirthdays(people, Day(2027, 2, 20)).single()
        assertEquals(Day(2027, 2, 28), plain.on)
        assertEquals(27, plain.turning)

        val leap = upcomingBirthdays(people, Day(2028, 2, 20)).single()
        assertEquals(Day(2028, 2, 29), leap.on)
        assertEquals(28, leap.turning)
    }

    @Test
    fun `a year marked about gives the day but not the age`() {
        val next = upcomingBirthdays(listOf(born("a", "c.1974-12-01")), Day(2026, 11, 28)).single()
        assertEquals(3, next.daysAway)
        assertNull(next.turning)
    }

    @Test
    fun `no day of birth, or a death, means no birthday`() {
        val today = Day(2026, 11, 28)
        val people = listOf(
            born("year only", "1974"),
            born("month only", "1974-12"),
            born("unknown", ""),
            born("died", "1930-12-01", death = "2001"),
        )
        assertTrue(upcomingBirthdays(people, today).isEmpty())
    }

    @Test
    fun `soonest first, and the same day by id`() {
        val today = Day(2026, 11, 28)
        val people = listOf(born("c", "1990-12-10"), born("b", "1991-12-01"), born("a", "1992-12-01"))
        assertEquals(listOf("a", "b", "c"), upcomingBirthdays(people, today).map { it.personId })
    }
}
