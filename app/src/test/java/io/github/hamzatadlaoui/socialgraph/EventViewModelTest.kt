package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.EventPhotoEntity
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.model.EventKind
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.ui.events.Candidate
import io.github.hamzatadlaoui.socialgraph.ui.events.EventViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EventViewModelTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private suspend fun repositoryWith(event: EventEntity, vararg people: PersonEntity): FakePeopleRepository =
        FakePeopleRepository(people.toList()).also { it.saveEvent(event) }

    @Test
    fun `every field typed is kept, not just the last one`() = runTest {
        val repository = repositoryWith(EventEntity(id = "e"))
        val viewModel = EventViewModel(repository, "e")

        viewModel.onTitleChange("Eid al-Fitr")
        viewModel.onLocationChange("Fès")
        viewModel.onKindChange(EventKind.RELIGIOUS)
        viewModel.onDateChange("2024-04")

        val saved = repository.findEvent("e")!!
        assertEquals("Eid al-Fitr", saved.title)
        assertEquals("Fès", saved.location)
        assertEquals(EventKind.RELIGIOUS, saved.kind)
        assertEquals(FuzzyDate(2024, 4), saved.date)
    }

    @Test
    fun `picking the kind already picked clears it`() = runTest {
        val repository = repositoryWith(EventEntity(id = "e", kind = EventKind.WEDDING))
        val viewModel = EventViewModel(repository, "e")

        viewModel.onKindChange(EventKind.WEDDING)

        assertEquals(EventKind.OTHER, repository.findEvent("e")!!.kind)
    }

    @Test
    fun `a draft nothing was typed into is tidied away`() = runTest {
        val repository = repositoryWith(EventEntity(id = "e"))
        val viewModel = EventViewModel(repository, "e")

        assertTrue(viewModel.discardIfBlank())
        assertNull(repository.findEvent("e"))
    }

    @Test
    fun `a draft with anything in it stays, even just a kind or a photo`() = runTest {
        val titled = repositoryWith(EventEntity(id = "e", title = "Trip"))
        assertFalse(EventViewModel(titled, "e").discardIfBlank())

        val kinded = repositoryWith(EventEntity(id = "e", kind = EventKind.FUNERAL))
        assertFalse(EventViewModel(kinded, "e").discardIfBlank())

        val photographed = repositoryWith(EventEntity(id = "e"))
        photographed.addEventPhoto(EventPhotoEntity(eventId = "e", fileName = "a.jpg"))
        assertFalse(EventViewModel(photographed, "e").discardIfBlank())
    }

    @Test
    fun `ticking someone marks them present and ticking again takes them off`() = runTest {
        val sara = PersonEntity(id = "sara", displayName = "Sara")
        val repository = repositoryWith(EventEntity(id = "e"), sara)
        val viewModel = EventViewModel(repository, "e")

        viewModel.toggleAttendee(Candidate(sara, attendeeId = null))
        val row = repository.attendeesOn("e").first().single()
        assertEquals("sara", row.personId)

        viewModel.toggleAttendee(Candidate(sara, attendeeId = row.id))
        assertTrue(repository.attendeesOn("e").first().isEmpty())
    }

    @Test
    fun `events are listed by when they happened, newest first, undated last`() {
        val wedding2009 = EventEntity(id = "w", date = FuzzyDate(2009, 6), addedAt = 300)
        val trip2023 = EventEntity(id = "t", date = FuzzyDate(2023), addedAt = 100)
        val eid2023 = EventEntity(id = "e", date = FuzzyDate(2023, 4, 10), addedAt = 50)
        val undatedNew = EventEntity(id = "u1", addedAt = 999)
        val undatedOld = EventEntity(id = "u2", addedAt = 1)

        val sorted = listOf(undatedOld, wedding2009, undatedNew, trip2023, eid2023).sortedWith(EventEntity.NEWEST_FIRST)

        assertEquals(listOf("e", "t", "w", "u1", "u2"), sorted.map { it.id })
    }
}
