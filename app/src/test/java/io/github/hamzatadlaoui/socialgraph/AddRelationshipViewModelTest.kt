package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.TieCategory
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
        viewModel.onTypeChange(RelationshipType.PARENT_OF)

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
        viewModel.onTypeChange(RelationshipType.PARENT_OF)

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
        viewModel.onTypeChange(RelationshipType.PARTNER_OF)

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
        viewModel.onTypeChange(RelationshipType.SIBLING_OF)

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
        viewModel.onTypeChange(RelationshipType.FRIEND_OF)

        var done = false
        viewModel.createAndLink("Sam") { done = true }

        assertTrue(done)
        assertTrue(viewModel.pendingPrompts.value.isEmpty())
    }

    @Test
    fun `a category keeps the precise kind while it still fits, and starts from its default when not`() {
        val viewModel = AddRelationshipViewModel(FakePeopleRepository(), "anyone")
        viewModel.onTypeChange(RelationshipType.TWIN_OF)

        viewModel.onCategoryChange(TieCategory.SIBLING)
        assertEquals(RelationshipType.TWIN_OF, viewModel.type)

        viewModel.onCategoryChange(TieCategory.PARTNER)
        assertEquals(RelationshipType.SPOUSE_OF, viewModel.type)
        assertEquals(TieCategory.PARTNER, viewModel.category)
    }

    @Test
    fun `saying father here records the subject as a man along with the tie`() = runTest {
        val alex = PersonEntity(displayName = "Alex")
        val robin = PersonEntity(displayName = "Robin")
        val repository = FakePeopleRepository(listOf(alex, robin))

        val viewModel = AddRelationshipViewModel(repository, alex.id)
        viewModel.onTypeChange(RelationshipType.PARENT_OF)
        viewModel.onSubjectGenderChange(Gender.MAN)
        assertEquals(Gender.MAN, viewModel.withPendingGender(alex)?.gender)
        viewModel.linkTo(robin.id) {}

        assertEquals(Gender.MAN, repository.find(alex.id)?.gender)
    }

    @Test
    fun `a gender already recorded is never overwritten from this screen`() = runTest {
        val alex = PersonEntity(displayName = "Alex", gender = Gender.WOMAN)
        val robin = PersonEntity(displayName = "Robin")
        val repository = FakePeopleRepository(listOf(alex, robin))

        val viewModel = AddRelationshipViewModel(repository, alex.id)
        viewModel.onSubjectGenderChange(Gender.MAN)
        assertEquals(Gender.WOMAN, viewModel.withPendingGender(alex)?.gender)
        viewModel.linkTo(robin.id) {}

        assertEquals(Gender.WOMAN, repository.find(alex.id)?.gender)
    }

    @Test
    fun `tapping the same gender again takes it back`() {
        val viewModel = AddRelationshipViewModel(FakePeopleRepository(), "anyone")

        viewModel.onSubjectGenderChange(Gender.WOMAN)
        viewModel.onSubjectGenderChange(Gender.WOMAN)
        assertNull(viewModel.subjectGender)

        viewModel.onNewPersonGenderChange(Gender.MAN)
        viewModel.onNewPersonGenderChange(Gender.MAN)
        assertEquals(Gender.UNKNOWN, viewModel.newPersonGender)
    }

    @Test
    fun `a child created from a father's page takes both his family names and the gender given`() = runTest {
        val father = PersonEntity(displayName = "Ahmed", lastName = "Tadlaoui", arabicLastName = "التادلي", gender = Gender.MAN)
        val repository = FakePeopleRepository(listOf(father))

        val viewModel = AddRelationshipViewModel(repository, father.id)
        viewModel.onTypeChange(RelationshipType.PARENT_OF)
        viewModel.onNewPersonGenderChange(Gender.WOMAN)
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
        viewModel.onTypeChange(RelationshipType.PARENT_OF)
        viewModel.createAndLink("Sara") {}

        val sara = repository.people().first().single { it.id != mother.id }
        assertEquals("", sara.lastName)
        assertEquals("", sara.arabicLastName)
        assertEquals(Gender.UNKNOWN, sara.gender)
    }
}
