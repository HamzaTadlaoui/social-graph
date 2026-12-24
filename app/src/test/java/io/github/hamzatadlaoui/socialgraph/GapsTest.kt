package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.export.BackupState
import io.github.hamzatadlaoui.socialgraph.graph.Kinship
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.Gap
import io.github.hamzatadlaoui.socialgraph.model.GapKind
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.findGaps
import io.github.hamzatadlaoui.socialgraph.ui.gaps.GapsViewModel
import io.github.hamzatadlaoui.socialgraph.ui.person.About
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
class GapsTest {

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun person(id: String, born: FuzzyDate = FuzzyDate(1980, 1, 1), died: FuzzyDate = FuzzyDate.Unknown, me: Boolean = false) =
        PersonEntity(id = id, displayName = id, birth = born, death = died, isMe = me)

    private fun parent(from: String, to: String) = listOf(
        RelationshipEntity(pairId = "$from$to", fromId = from, toId = to, type = RelationshipType.PARENT_OF),
        RelationshipEntity(pairId = "$from$to", fromId = to, toId = from, type = RelationshipType.CHILD_OF),
    )

    @Test
    fun `an ordinary family has nothing wrong with it`() {
        val people = listOf(person("dad", FuzzyDate(1950, 5, 1)), person("son", FuzzyDate(1980, 1, 1), me = true))
        assertEquals(emptyList<Gap>(), findGaps(people, parent("dad", "son")))
    }

    @Test
    fun `what cannot be true is found, once each`() {
        assertEquals(
            listOf(Gap(GapKind.PARENT_TOO_YOUNG, "dad", "son")),
            findGaps(listOf(person("dad", FuzzyDate(1975, 1, 1)), person("son")), parent("dad", "son")),
        )
        assertEquals(
            listOf(Gap(GapKind.PARENT_AND_CHILD, "a", "b")),
            findGaps(listOf(person("a", FuzzyDate(1950, 1, 1)), person("b", FuzzyDate(1950, 1, 1))), parent("a", "b") + parent("b", "a"))
                .filter { it.kind == GapKind.PARENT_AND_CHILD },
        )
        assertEquals(
            listOf(Gap(GapKind.DIED_BEFORE_BORN, "a")),
            findGaps(listOf(person("a", died = FuzzyDate(1970))), emptyList()),
        )
        assertEquals(
            listOf(Gap(GapKind.TWO_ME, "a", "b")),
            findGaps(listOf(person("a", me = true), person("b", me = true)), emptyList()),
        )
        assertEquals(listOf(Gap(GapKind.IMPOSSIBLE_DATE, "a")), findGaps(listOf(person("a", FuzzyDate(1974, 2, 31))), emptyList()))
    }

    @Test
    fun `a guess is not held against anyone`() {
        val people = listOf(person("dad", FuzzyDate(1975, approximate = true), died = FuzzyDate(2000)), person("son"))
        assertEquals(emptyList<Gap>(), findGaps(people, parent("dad", "son")))
    }

    @Test
    fun `birthdays are asked for the living, nearest to me first`() {
        val people = listOf(person("far", FuzzyDate(1990)), person("near", FuzzyDate.Unknown), person("gone", FuzzyDate.Unknown, FuzzyDate(2001)))
        assertEquals(listOf("near", "far"), findGaps(people, emptyList(), mapOf("near" to 1, "far" to 4)).map { it.personId })
        assertEquals(0 to 2, GapsViewModel.birthdaysKnown(people))
    }

    @Test
    fun `answering saves the date and moves on, skipping moves on without saving`() = runTest {
        val repository = FakePeopleRepository(listOf(person("a", FuzzyDate.Unknown), person("b", FuzzyDate.Unknown), person("c", FuzzyDate.Unknown)))
        val viewModel = GapsViewModel(repository)
        val first = viewModel.state.first { it.question != null }.question!!
        viewModel.answer(first, "12/03/1974")
        assertEquals(FuzzyDate(1974, 3, 12), repository.find("a")?.birth)

        val second = viewModel.state.first { it.question?.person?.id == "b" }.question!!
        viewModel.answer(second, "n'importe quoi")
        assertEquals(FuzzyDate.Unknown, repository.find("b")?.birth)
        viewModel.skip(second.gap)

        val third = viewModel.state.first { it.question?.person?.id == "c" }.question!!
        viewModel.answer(third, "1974")
        assertEquals(FuzzyDate(1974), repository.find("c")?.birth)
        assertNull(viewModel.state.first { it.question == null }.question)
    }

    @Test
    fun `the way from me to a cousin, and the word for them`() = runTest {
        val repository = FakePeopleRepository(listOf("me", "dad", "aunt", "cousin", "stranger").map { person(it, me = it == "me") })
        repository.link("dad", "me", RelationshipType.PARENT_OF)
        repository.link("dad", "aunt", RelationshipType.SIBLING_OF)
        repository.link("aunt", "cousin", RelationshipType.PARENT_OF)

        val cousin = about(repository, "cousin")!!
        assertEquals(listOf("dad", "aunt", "cousin"), cousin.steps.map { it.person.id })
        assertEquals(listOf(R.string.cat_parent, R.string.cat_sibling, R.string.cat_child), cousin.steps.map { it.label })
        assertEquals(Kinship.COUSIN.let { R.string.kin_cousin }, cousin.kinship)

        // The same family without the sibling tie: by way of a grandfather, told the same.
        val other = FakePeopleRepository(listOf("me", "dad", "grandad", "aunt", "cousin").map { person(it, me = it == "me") })
        other.link("dad", "me", RelationshipType.PARENT_OF)
        other.link("grandad", "dad", RelationshipType.PARENT_OF)
        other.link("grandad", "aunt", RelationshipType.PARENT_OF)
        other.link("aunt", "cousin", RelationshipType.PARENT_OF)
        assertEquals(cousin, about(other, "cousin")?.copy(parents = cousin.parents))

        assertTrue(about(repository, "stranger")!!.steps.isEmpty())
        assertTrue(about(repository, "me")!!.isMe)
    }

    private suspend fun about(repository: FakePeopleRepository, id: String): About? =
        repository.snapshot().let { (people, ties) -> About.of(id, people, ties) }

    @Test
    fun `a question answered "never" is not asked again, and two of one name are asked about once`() = runTest {
        val people = listOf(
            PersonEntity(id = "a", displayName = "Ahmed", lastName = "Alami", birth = FuzzyDate(1950, 1, 2), createdAt = 1),
            PersonEntity(id = "b", displayName = "Ahmed", lastName = "El Alami", createdAt = 2, notes = "Tailor in Fès"),
            PersonEntity(id = "son", displayName = "Omar", lastName = "Alami", birth = FuzzyDate(1980, 1, 2)),
        )
        val gaps = findGaps(people, emptyList())
        assertEquals(Gap(GapKind.SAME_PERSON, "a", "b"), gaps.first())

        val repository = FakePeopleRepository(people)
        repository.link("b", "son", RelationshipType.PARENT_OF)
        val viewModel = GapsViewModel(repository)
        viewModel.fold(viewModel.state.first { it.question != null }.question!!)

        val (left, ties) = repository.snapshot()
        assertEquals(setOf("a", "son"), left.map { it.id }.toSet())
        assertEquals("Tailor in Fès", left.first { it.id == "a" }.notes)
        assertEquals(setOf("a", "son"), ties.map { it.fromId }.toSet())
    }

    @Test
    fun `the backup line speaks up only when it should`() {
        val day = 24 * 60 * 60 * 1000L
        fun people(n: Int, changedAt: Long) = List(n) { person("$it").copy(updatedAt = changedAt) }
        assertTrue(BackupState.of(people(10, 1), 0, 100 * day).worthSaying)
        assertFalse(BackupState.of(people(9, 1), 0, 100 * day).worthSaying)
        assertTrue(BackupState.of(people(5, 80 * day), 60 * day, 100 * day).worthSaying)
        assertFalse(BackupState.of(people(4, 80 * day), 60 * day, 100 * day).worthSaying)
        assertFalse(BackupState.of(people(50, 95 * day), 90 * day, 100 * day).worthSaying)
        // Events and files count too, and only the new ones.
        assertEquals(BackupState(40, 3), BackupState.of(people(1, 80 * day), 60 * day, 100 * day, added = listOf(70 * day, 90 * day, 10 * day)))
        assertEquals(BackupState(0, 0), BackupState.of(people(5, 1), 60 * day, 10 * day))
    }
}
