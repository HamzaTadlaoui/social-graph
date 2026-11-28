package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.model.DatedTie
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.Timeline
import io.github.hamzatadlaoui.socialgraph.model.TimelineKind
import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineTest {

    private fun on(date: String) = FuzzyDate.parse(date)

    private fun marriage(pairId: String, from: String, to: String, start: String = "", end: String = "") =
        DatedTie(pairId, from, to, RelationshipType.SPOUSE_OF, on(start), on(end))

    @Test
    fun `oldest first, a bare year heading the year, and a birth first on its day`() {
        val all = Timeline.everything(
            births = listOf("born in march" to on("1982-03-02"), "born on the day" to on("1982-06-01")),
            deaths = listOf("died" to on("1990")),
            events = listOf("year only" to on("1982"), "same day" to on("1982-06-01")),
            ties = emptyList(),
        )

        assertEquals(
            listOf("year only", "born in march", "born on the day", "same day", "died"),
            all.map { it.personId ?: it.eventId },
        )
    }

    @Test
    fun `what has no date is left off`() {
        val all = Timeline.everything(
            births = listOf("a" to FuzzyDate.Unknown),
            deaths = listOf("a" to FuzzyDate.Unknown),
            events = listOf("e" to FuzzyDate.Unknown),
            ties = listOf(marriage("p", "a", "b")),
        )
        assertEquals(emptyList<Any>(), all)
    }

    @Test
    fun `a tie stored both ways round is told once, start and end`() {
        val all = Timeline.everything(
            births = emptyList(),
            deaths = emptyList(),
            events = emptyList(),
            ties = listOf(
                marriage("p", "ali", "sara", start = "2001-07-14", end = "2010"),
                marriage("p", "sara", "ali", start = "2001-07-14", end = "2010"),
            ),
        )

        assertEquals(listOf(TimelineKind.TIE_BEGAN, TimelineKind.TIE_ENDED), all.map { it.kind })
        assertEquals(listOf("ali", "ali"), all.map { it.personId })
        assertEquals(listOf("sara", "sara"), all.map { it.otherId })
        assertEquals(RelationshipType.SPOUSE_OF, all.first().type)
    }

    @Test
    fun `one life holds their own dates, their children's births, their ties and their events`() {
        val all = Timeline.everything(
            births = listOf("me" to on("1960"), "child" to on("1990"), "stranger" to on("1991")),
            deaths = listOf("me" to on("2040"), "child" to on("2080")),
            events = listOf("went" to on("1985"), "stayed home" to on("1986")),
            ties = listOf(
                marriage("ours", "partner", "me", start = "1988"),
                marriage("theirs", "stranger", "other", start = "1989"),
            ),
        )

        val mine = Timeline.of(all, personId = "me", childIds = setOf("child"), eventIds = setOf("went"))

        assertEquals(
            listOf(
                TimelineKind.BIRTH to "me",
                TimelineKind.EVENT to "went",
                TimelineKind.TIE_BEGAN to "partner",
                TimelineKind.BIRTH to "child",
                TimelineKind.DEATH to "me",
            ),
            mine.map { it.kind to (it.personId ?: it.eventId) },
        )
    }
}
