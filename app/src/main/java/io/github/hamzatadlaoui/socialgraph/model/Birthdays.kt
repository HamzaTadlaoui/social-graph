package io.github.hamzatadlaoui.socialgraph.model

/** A calendar day, without the time zones and API levels `java.time` would bring with it. */
data class Day(val year: Int, val month: Int, val day: Int) {
    /** Days since 1970-01-01, by Howard Hinnant's days-from-civil: exact for any Gregorian date. */
    val epochDay: Long
        get() {
            val y = if (month <= 2) year - 1 else year
            val era = (if (y >= 0) y else y - 399) / 400
            val yearOfEra = y - era * 400
            val monthFromMarch = (month + 9) % 12
            val dayOfYear = (153 * monthFromMarch + 2) / 5 + day - 1
            val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
            return era * 146_097L + dayOfEra - 719_468L
        }

    /** Monday 0 to Sunday 6. 1 January 1970 was a Thursday. */
    val weekday: Int get() = Math.floorMod(epochDay + 3, 7L).toInt()

    companion object {
        fun isLeap(year: Int): Boolean = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
    }
}

/**
 * How old someone born on [birth] is on [on] - or was, when [on] is the day
 * they died. Only when it is certain: never from an "about" year, and not in
 * the month of their birthday if the day is not known, when it could be
 * either age.
 */
fun ageOn(birth: FuzzyDate, on: Day): Int? {
    val year = birth.year ?: return null
    if (birth.approximate) return null
    if (!birth.exists) return null
    val month = birth.month ?: return null
    val hadBirthday = when {
        on.month != month -> on.month > month
        else -> on.day >= (birth.day ?: return null)
    }
    return (on.year - year - if (hadBirthday) 0 else 1).takeIf { it >= 0 }
}

/** A birthday coming up: whose, how many days away (0 is today), and the age they turn when it is known. */
data class UpcomingBirthday(val personId: String, val on: Day, val daysAway: Int, val turning: Int?)

/**
 * Whose birthday falls in the next [within] days, soonest first.
 *
 * Only people whose day and month of birth are both known count - a year
 * alone has no birthday in it - and nobody who has died. The age is given
 * only when the year is known and was not marked "about": "turns 40" on a
 * guessed year is a guess presented as a fact. Someone born on 29 February
 * has their birthday on the 28th in other years.
 */
fun upcomingBirthdays(
    people: List<Pair<String, Pair<FuzzyDate, FuzzyDate>>>,
    today: Day,
    within: Int = 30,
): List<UpcomingBirthday> = people.mapNotNull { (id, dates) ->
    val (birth, death) = dates
    if (!birth.exists) return@mapNotNull null
    val month = birth.month ?: return@mapNotNull null
    val day = birth.day ?: return@mapNotNull null
    if (death.isKnown) return@mapNotNull null

    fun occurrence(year: Int) = Day(year, month, if (month == 2 && day == 29 && !Day.isLeap(year)) 28 else day)
    val thisYear = occurrence(today.year)
    val next = if (thisYear.epochDay < today.epochDay) occurrence(today.year + 1) else thisYear
    val away = (next.epochDay - today.epochDay).toInt()
    if (away > within) return@mapNotNull null

    val turning = birth.year?.takeIf { !birth.approximate }?.let { next.year - it }?.takeIf { it >= 0 }
    UpcomingBirthday(id, next, away, turning)
}.sortedWith(compareBy({ it.daysAway }, { it.personId }))
