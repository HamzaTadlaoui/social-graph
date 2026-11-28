package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.model.Day
import io.github.hamzatadlaoui.socialgraph.reminders.ReminderSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReminderScheduleTest {

    private val paris = TimeZone.getTimeZone("Europe/Paris")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        Calendar.getInstance(paris).apply {
            clear()
            set(year, month - 1, day, hour, minute)
        }.timeInMillis

    @Test
    fun `before nine it goes off at nine the same day`() {
        assertEquals(at(2026, 11, 28, 9), ReminderSchedule.nextAt(at(2026, 11, 28, 7, 30), paris))
    }

    @Test
    fun `at or after nine it goes off at nine tomorrow`() {
        assertEquals(at(2026, 11, 29, 9), ReminderSchedule.nextAt(at(2026, 11, 28, 9), paris))
        assertEquals(at(2026, 11, 29, 9), ReminderSchedule.nextAt(at(2026, 11, 28, 18), paris))
    }

    @Test
    fun `the morning the clocks change it is still nine on the clock`() {
        // Summer time starts at 2:00 on 29 March 2026: that day is 23 hours long.
        val next = ReminderSchedule.nextAt(at(2026, 3, 28, 12), paris)
        assertEquals(at(2026, 3, 29, 9), next)
        assertEquals(9, Calendar.getInstance(paris).apply { timeInMillis = next }.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun `the day is the phone's own, not the one in Greenwich`() {
        // 00:30 in Paris on the 1st is still the 31st in UTC.
        assertEquals(Day(2027, 1, 1), ReminderSchedule.dayOf(at(2027, 1, 1, 0, 30), paris))
    }

    @Test
    fun `the alarm posts today's reminder, but never twice the same day`() {
        val nine = at(2026, 11, 28, 9, 5)
        val today = ReminderSchedule.dayOf(nine, paris).epochDay
        assertTrue(ReminderSchedule.due(nine, paris, lastPosted = today - 1, catchingUp = false))
        assertFalse(ReminderSchedule.due(nine, paris, lastPosted = today, catchingUp = false))
    }

    @Test
    fun `catching up after a restart waits for nine, then posts`() {
        val dawn = at(2026, 11, 28, 6)
        val noon = at(2026, 11, 28, 12)
        val yesterday = ReminderSchedule.dayOf(dawn, paris).epochDay - 1
        assertFalse(ReminderSchedule.due(dawn, paris, yesterday, catchingUp = true))
        assertTrue(ReminderSchedule.due(noon, paris, yesterday, catchingUp = true))
        assertTrue(ReminderSchedule.due(noon, paris, Long.MIN_VALUE, catchingUp = true))
    }
}
