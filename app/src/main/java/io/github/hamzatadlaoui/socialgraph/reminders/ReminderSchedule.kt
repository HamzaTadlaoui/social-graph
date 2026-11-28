package io.github.hamzatadlaoui.socialgraph.reminders

import io.github.hamzatadlaoui.socialgraph.model.Day
import java.util.Calendar
import java.util.TimeZone

/**
 * When the birthday reminder goes off: once a day, at [HOUR] in the
 * morning, phone's time. The rules alone, so they can be tested without a
 * phone; [BirthdayReminders] does the asking.
 */
object ReminderSchedule {

    /** Nine in the morning: late enough not to wake anyone, early enough to call before work. */
    const val HOUR = 9

    fun dayOf(now: Long, zone: TimeZone): Day {
        val at = Calendar.getInstance(zone).apply { timeInMillis = now }
        return Day(at.get(Calendar.YEAR), at.get(Calendar.MONTH) + 1, at.get(Calendar.DAY_OF_MONTH))
    }

    /**
     * The next [hour] o'clock after [now]. Worked out on the calendar rather
     * than by adding 24 hours, so the morning the clocks change it is still
     * nine on the clock.
     */
    fun nextAt(now: Long, zone: TimeZone, hour: Int = HOUR): Long {
        val at = Calendar.getInstance(zone).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (at.timeInMillis <= now) at.add(Calendar.DAY_OF_MONTH, 1)
        return at.timeInMillis
    }

    /**
     * Whether a check at [now] should post today's reminder. Never twice
     * the same day ([lastPosted] is the [Day.epochDay] of the last one).
     * A check [catchingUp] - the phone was off at nine, or the reminders
     * have just been turned on - waits for nine like the alarm would, so a
     * phone restarted at dawn does not buzz with it.
     */
    fun due(now: Long, zone: TimeZone, lastPosted: Long, catchingUp: Boolean, hour: Int = HOUR): Boolean {
        if (dayOf(now, zone).epochDay == lastPosted) return false
        if (!catchingUp) return true
        return Calendar.getInstance(zone).apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY) >= hour
    }
}
