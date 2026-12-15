package io.github.hamzatadlaoui.socialgraph.model

/** Today's date, handed in rather than read, so the rules can be tested on any day. */
data class Today(val year: Int, val month: Int, val day: Int)

enum class OccasionKind { BIRTHDAY, ANNIVERSARY, REMEMBRANCE }

/**
 * A date someone recorded that comes round every year: a birth, the start of a
 * partnership, a death. [otherId] is the second person for an anniversary.
 */
data class Dated(
    val personId: String,
    val kind: OccasionKind,
    val date: FuzzyDate,
    val otherId: String? = null,
)

/**
 * The next time a [Dated] comes round. [years] is how many years it has been -
 * "turns 40" - and is null whenever that cannot be said honestly: no year
 * recorded, or a year the user marked as approximate.
 */
data class Occasion(
    val personId: String,
    val otherId: String?,
    val kind: OccasionKind,
    val month: Int,
    val day: Int,
    val daysAway: Int,
    val years: Int?,
)

/**
 * What comes round in the next [withinDays] days, soonest first.
 *
 * Only dates with a month and a day can recur, so "1974" or "c.1974" are
 * silently left out - there is nothing to remind anyone of. Someone born on
 * 29 February is celebrated on the 28th in a year that has none.
 */
fun upcomingOccasions(dates: List<Dated>, today: Today, withinDays: Int = 60): List<Occasion> {
    val todayEpoch = epochDay(today.year, today.month, today.day)
    return dates.mapNotNull { dated ->
        val month = dated.date.month ?: return@mapNotNull null
        val day = dated.date.day ?: return@mapNotNull null

        var year = today.year
        var epoch = epochDay(year, month, clampDay(year, month, day))
        if (epoch < todayEpoch) {
            year += 1
            epoch = epochDay(year, month, clampDay(year, month, day))
        }
        val away = (epoch - todayEpoch).toInt()
        if (away > withinDays) return@mapNotNull null

        val since = dated.date.year?.takeIf { !dated.date.approximate }
        Occasion(
            personId = dated.personId,
            otherId = dated.otherId,
            kind = dated.kind,
            month = month,
            day = day,
            daysAway = away,
            years = since?.let { year - it }?.takeIf { it > 0 },
        )
    }.sortedWith(compareBy({ it.daysAway }, { it.kind.ordinal }, { it.personId }))
}

private fun isLeap(year: Int) = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

private fun daysIn(year: Int, month: Int) = when (month) {
    2 -> if (isLeap(year)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
}

private fun clampDay(year: Int, month: Int, day: Int) = day.coerceAtMost(daysIn(year, month))

/** Days since 1970-01-01 in the proleptic Gregorian calendar; no java.time, minSdk is 24. */
internal fun epochDay(year: Int, month: Int, day: Int): Long {
    val y = if (month <= 2) year - 1 else year
    val era = Math.floorDiv(y, 400)
    val yoe = y - era * 400
    val mp = (month + 9) % 12
    val doy = (153 * mp + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era.toLong() * 146097 + doe - 719468
}
