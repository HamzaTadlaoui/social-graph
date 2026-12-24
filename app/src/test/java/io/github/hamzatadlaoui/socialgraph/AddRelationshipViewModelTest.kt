package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.Kin
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.ui.person.AddRelationshipViewModel
import io.github.hamzatadlaoui.socialgraph.ui.person.FollowUpKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AddRelationshipViewModelTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `linking a child to someone with one partner asks about the partner`() = runTest {
        val alex = PersonEntity(displayName = "Alex")
        val sam = PersonEntity(displayName = "Sam")
        val repository = FakePeopleRepository(listOf(alex, sam))
        repository.link(alex.id, sam.id, RelationshipType.PARTNER_OF)

        val viewModel = AddRelationshipViewModel(repository, alex.id)
        viewModel.choose(Kin.SON)

        var done = false
        viewModel.createAndLink("Robin") { done = true }

        assertEquals(false, done)
        val prompt = viewModel.pendingPrompts.value.single()
        assertEquals(FollowUpKind.CHILD_OF_PARTNER, prompt.kind)
        assertEquals("Sam", prompt.candidateName)
        assertEquals("Robin", prompt.newPersonName)
    }

    @Test
    fun `a partner already recorded as the child's parent is not asked about again`() = runTest {
        val alex = PersonEntity(displayName = "Alex")
        val sam = PersonEntity(displayName = "Sam")
        val robin = PersonEntity(displayName = "Robin")
        val repository = FakePeopleRepository(listOf(alex, sam, robin))
        repository.link(alex.id, sam.id, RelationshipType.PARTNER_OF)
        repository.link(sam.id, robin.id, RelationshipType.PARENT_OF)

        val viewModel = AddRelationshipViewModel(repository, alex.id)
        viewModel.choose(Kin.SON)

        var done = false
        viewModel.linkTo(robin.id) { done = true }

        assertTrue(done)
        assertTrue(viewModel.pendingPrompts.value.isEmpty())
    }

    @Test
    fun `each candidate is resolved in turn before the caller is told it is done`() = runTest {
        val alex = PersonEntity(displayName = "Alex")
        val childA = PersonEntity(displayName = "Childa")
        val childB = PersonEntity(displayName = "Childb")
        val repository = FakePeopleRepository(listOf(alex, childA, childB))
        repository.link(alex.id, childA.id, RelationshipType.PARENT_OF)
        repository.link(alex.id, childB.id, RelationshipType.PARENT_OF)

        val viewModel = AddRelationshipViewModel(repository, alex.id)
        viewModel.choose(Kin.PARTNER)

        var done = false
        viewModel.createAndLink("Sam") { done = true }

        assertEquals(2, viewModel.pendingPrompts.value.size)

        viewModel.confirmPrompt(viewModel.pendingPrompts.value.first())
        assertEquals(1, viewModel.pendingPrompts.value.size)
        assertEquals(false, done)

        viewModel.declinePrompt(viewModel.pendingPrompts.value.first())
        assertTrue(viewModel.pendingPrompts.value.isEmpty())
        assertTrue(done)
    }

    @Test
    fun `declining a follow-up still lets the caller move on`() = runTest {
        val alex = PersonEntity(displayName = "Alex")
        val david = PersonEntity(displayName = "David")
        val repository = FakePeopleRepository(listOf(alex, david))
        repository.link(david.id, alex.id, RelationshipType.PARENT_OF)

        val viewModel = AddRelationshipViewModel(repository, alex.id)
        viewModel.choose(Kin.SISTER)

        var done = false
        viewModel.createAndLink("Sam") { done = true }

        val prompt = viewModel.pendingPrompts.value.single()
        assertEquals(FollowUpKind.PARENT_OF_SIBLING, prompt.kind)

        viewModel.declinePrompt(prompt)
        assertTrue(done)
    }

    @Test
    fun `a relationship type with no follow-up finishes immediately`() = runTest {
        val alex = PersonEntity(displayName = "Alex")
        val repository = FakePeopleRepository(listOf(alex))

        val viewModel = AddRelationshipViewModel(repository, alex.id)
        viewModel.choose(Kin.FRIEND)

        var done = false
        viewModel.createAndLink("Sam") { done = true }

        assertTrue(done)
        assertTrue(viewModel.pendingPrompts.value.isEmpty())
    }

    @Test
    fun `adding a father records him as the parent, and as a man`() = runTest {
        val karim = PersonEntity(displayName = "Karim", lastName = "Alami", gender = Gender.MAN)
        val repository = FakePeopleRepository(listOf(karim))

        val viewModel = AddRelationshipViewModel(repository, karim.id)
        viewModel.choose(Kin.FATHER)
        viewModel.createAndLink("Mourad") {}

        val mourad = repository.people().first().single { it.id != karim.id }
        assertEquals(Gender.MAN, mourad.gender)
        assertEquals("Alami", mourad.lastName)
        val tie = repository.relationshipsOf(mourad.id).first().single()
        assertEquals(RelationshipType.PARENT_OF, tie.type)
        assertEquals(karim.id, tie.toId)
    }

    @Test
    fun `linking someone already here as a mother says she is a woman, and never overwrites what was said`() = runTest {
        val alex = PersonEntity(displayName = "Alex")
        val robin = PersonEntity(displayName = "Robin")
        val sam = PersonEntity(displayName = "Sam", gender = Gender.MAN)
        val repository = FakePeopleRepository(listOf(alex, robin, sam))

        val viewModel = AddRelationshipViewModel(repository, alex.id)
        viewModel.choose(Kin.MOTHER)
        viewModel.linkTo(robin.id) {}
        assertEquals(Gender.WOMAN, repository.find(robin.id)?.gender)

        viewModel.choose(Kin.SISTER)
        viewModel.linkTo(sam.id) {}
        assertEquals(Gender.MAN, repository.find(sam.id)?.gender)
    }

    @Test
    fun `the screen stays open for the next one, back at the question of who`() = runTest {
        val alex = PersonEntity(displayName = "Alex")
        val repository = FakePeopleRepository(listOf(alex))
        val viewModel = AddRelationshipViewModel(repository, alex.id)

        for (name in listOf("Sami", "Omar")) {
            viewModel.choose(Kin.BROTHER)
            viewModel.onQueryChange(name)
            viewModel.createAndLink(name) {}
            assertNull(viewModel.kin)
            assertEquals("", viewModel.query.value)
        }
        assertEquals(listOf("Sami", "Omar"), viewModel.already.first { it.isNotEmpty() }[Kin.BROTHER]?.map { it.displayName })
    }

    @Test
    fun `a second quick tap answers the question on screen and not the next one`() = runTest {
        val alex = PersonEntity(displayName = "Alex")
        val childA = PersonEntity(displayName = "Childa")
        val childB = PersonEntity(displayName = "Childb")
        val repository = FakePeopleRepository(listOf(alex, childA, childB))
        repository.link(alex.id, childA.id, RelationshipType.PARENT_OF)
        repository.link(alex.id, childB.id, RelationshipType.PARENT_OF)
        val viewModel = AddRelationshipViewModel(repository, alex.id)
        viewModel.choose(Kin.WIFE)
        viewModel.createAndLink("Sam") {}

        val first = viewModel.pendingPrompts.value.first()
        viewModel.confirmPrompt(first)
        viewModel.confirmPrompt(first)

        assertEquals(1, viewModel.pendingPrompts.value.size)
        assertEquals(1, repository.relationshipsOf(childA.id).first().count { it.toId == first.fromId })
    }

    @Test
    fun `nobody is made their own grandfather, and nothing is written twice`() = runTest {
        val (a, b, c) = listOf("A", "B", "C").map { PersonEntity(id = it, displayName = it) }
        val repository = FakePeopleRepository(listOf(a, b, c))
        repository.link("A", "B", RelationshipType.PARENT_OF)
        repository.link("B", "C", RelationshipType.PARENT_OF)

        val viewModel = AddRelationshipViewModel(repository, "C")
        viewModel.choose(Kin.SON)
        viewModel.linkTo("A") {}

        assertEquals(4, repository.allRelationships().first().size)
        assertEquals(false, repository.link("A", "B", RelationshipType.PARENT_OF))
    }

    @Test
    fun `a child created from a father's page takes both his family names and the gender given`() = runTest {
        val father = PersonEntity(displayName = "Ahmed", lastName = "Tadlaoui", arabicLastName = "التادلي", gender = Gender.MAN)
        val repository = FakePeopleRepository(listOf(father))

        val viewModel = AddRelationshipViewModel(repository, father.id)
        viewModel.choose(Kin.DAUGHTER)
        viewModel.createAndLink("Sara") {}

        val sara = repository.people().first().single { it.id != father.id }
        assertEquals("Sara", sara.displayName)
        assertEquals("Tadlaoui", sara.lastName)
        assertEquals("التادلي", sara.arabicLastName)
        assertEquals(Gender.WOMAN, sara.gender)
    }

    @Test
    fun `a mother's family names do not come down`() = runTest {
        val mother = PersonEntity(displayName = "Leila", lastName = "Bennani", arabicLastName = "بناني", gender = Gender.WOMAN)
        val repository = FakePeopleRepository(listOf(mother))

        val viewModel = AddRelationshipViewModel(repository, mother.id)
        viewModel.choose(Kin.DAUGHTER)
        viewModel.createAndLink("Sara") {}

        val sara = repository.people().first().single { it.id != mother.id }
        assertEquals("", sara.lastName)
        assertEquals("", sara.arabicLastName)
        assertEquals(Gender.WOMAN, sara.gender)
    }
}
