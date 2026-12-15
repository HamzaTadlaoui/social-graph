package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.model.Dated
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.OccasionKind
import io.github.hamzatadlaoui.socialgraph.model.Today
import io.github.hamzatadlaoui.socialgraph.model.upcomingOccasions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OccasionsTest {

    private fun birthday(id: String, date: String) =
        Dated(id, OccasionKind.BIRTHDAY, FuzzyDate.parse(date))

    @Test
    fun `a birthday today is zero days away and counts the years`() {
        val result = upcomingOccasions(listOf(birthday("a", "1980-06-15")), Today(2026, 6, 15))
        assertEquals(0, result.single().daysAway)
        assertEquals(46, result.single().years)
    }

    @Test
    fun `one that has passed this year comes round next year`() {
        val result = upcomingOccasions(listOf(birthday("a", "1980-01-10")), Today(2026, 12, 20), withinDays = 40)
        assertEquals(21, result.single().daysAway)
        assertEquals(47, result.single().years)
    }

    @Test
    fun `things further off than the window are left out`() {
        assertTrue(upcomingOccasions(listOf(birthday("a", "1980-09-01")), Today(2026, 1, 1), 30).isEmpty())
    }

    @Test
    fun `a year alone or a month alone cannot recur`() {
        val dates = listOf(birthday("a", "1980"), birthday("b", "1980-06"))
        assertTrue(upcomingOccasions(dates, Today(2026, 6, 1)).isEmpty())
    }

    @Test
    fun `an approximate year gives no age`() {
        val result = upcomingOccasions(listOf(birthday("a", "c.1980-06-15")), Today(2026, 6, 15))
        assertNull(result.single().years)
    }

    @Test
    fun `a leap day is kept on the 28th in other years`() {
        val result = upcomingOccasions(listOf(birthday("a", "2000-02-29")), Today(2027, 2, 27))
        assertEquals(1, result.single().daysAway)
        val leap = upcomingOccasions(listOf(birthday("a", "2000-02-29")), Today(2028, 2, 27))
        assertEquals(2, leap.single().daysAway)
    }

    @Test
    fun `soonest comes first`() {
        val result = upcomingOccasions(
            listOf(birthday("late", "1990-07-20"), birthday("soon", "1990-07-02")),
            Today(2026, 7, 1),
        )
        assertEquals(listOf("soon", "late"), result.map { it.personId })
    }

    @Test
    fun `counting across a year end and a leap year is exact`() {
        val result = upcomingOccasions(listOf(birthday("a", "1990-03-01")), Today(2027, 12, 31), withinDays = 100)
        assertEquals(61, result.single().daysAway) // Jan 31 + Feb 29 (2028) + 1
    }
}
