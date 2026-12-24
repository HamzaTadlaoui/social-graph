package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.model.FamilyNames
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.Kin
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.ui.people.ParentFamilyName
import io.github.hamzatadlaoui.socialgraph.ui.people.PersonEditViewModel
import io.github.hamzatadlaoui.socialgraph.ui.person.AddRelationshipViewModel
import io.github.hamzatadlaoui.socialgraph.ui.person.inheritedFamilyName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyNamesTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the most used family name comes first, spellings counted together`() {
        val ranked = FamilyNames.ranked(
            listOf("Tadlaoui", "tadlaoui", "Tadlaoui", "Bennani", "Bénani", "Alaoui", "", "  "),
        )
        // Three Tadlaouis first; the rest once each, alphabetically. Bénani
        // and Bennani differ by a letter, not just an accent, so both stay.
        assertEquals(listOf("Tadlaoui", "Alaoui", "Bénani", "Bennani"), ranked)
    }

    @Test
    fun `an accent or a case is not a different name`() {
        val ranked = FamilyNames.ranked(listOf("Bénani", "Benani", "Benani"))
        assertEquals(listOf("Benani"), ranked)
    }

    @Test
    fun `suggestions match the start of the name, then the start of a later word`() {
        val ranked = listOf("Alaoui", "El Alaoui", "Bennani", "Alami")
        assertEquals(listOf("Alaoui", "Alami", "El Alaoui"), FamilyNames.suggest(ranked, "al"))
        assertEquals(listOf("Bennani"), FamilyNames.suggest(ranked, "BEN"))
    }

    @Test
    fun `nothing typed offers the most used names, and the name typed in full is not offered back`() {
        val ranked = listOf("Tadlaoui", "Alaoui", "Bennani")
        assertEquals(listOf("Tadlaoui", "Alaoui"), FamilyNames.suggest(ranked, "", limit = 2))
        assertEquals(emptyList<String>(), FamilyNames.suggest(ranked, "tadlaoui"))
    }

    @Test
    fun `a name typed with the family name already on it is split, not doubled`() {
        assertEquals("Yassine" to "Tadlaoui", FamilyNames.split("Yassine Tadlaoui", "Tadlaoui"))
        assertEquals("Yassine" to "Tadlaoui", FamilyNames.split("Yassine", "Tadlaoui"))
        assertEquals("Yassine" to "", FamilyNames.split(" Yassine ", ""))
        // The family name alone is a first name that happens to match, not a split.
        assertEquals("Tadlaoui" to "Tadlaoui", FamilyNames.split("Tadlaoui", "Tadlaoui"))
    }

    @Test
    fun `the father's family name is offered alone when he is known`() {
        val father = PersonEntity(displayName = "Ahmed", lastName = "Tadlaoui", gender = Gender.MAN)
        val mother = PersonEntity(displayName = "Fatima", lastName = "Bennani", gender = Gender.WOMAN)

        assertEquals(
            listOf(ParentFamilyName("Ahmed", "Tadlaoui", isFather = true)),
            PersonEditViewModel.parentFamilyNames(listOf(mother, father)),
        )
    }

    @Test
    fun `with no father marked, each parent's family name is offered by name`() {
        val one = PersonEntity(displayName = "Ahmed", lastName = "Tadlaoui")
        val other = PersonEntity(displayName = "Fatima", lastName = "Bennani", gender = Gender.WOMAN)

        // Fatima is marked a woman, so hers is not the one usually passed down.
        assertEquals(
            listOf(ParentFamilyName("Ahmed", "Tadlaoui", isFather = false)),
            PersonEditViewModel.parentFamilyNames(listOf(one, other)),
        )
        assertEquals(
            listOf(ParentFamilyName("Fatima", "Bennani", isFather = false)),
            PersonEditViewModel.parentFamilyNames(listOf(other)),
        )
    }

    @Test
    fun `a father's new child takes his family name, nobody else's does`() {
        val ahmed = PersonEntity(displayName = "Ahmed", lastName = "Tadlaoui", gender = Gender.MAN)
        val fatima = PersonEntity(displayName = "Fatima", lastName = "Bennani", gender = Gender.WOMAN)

        assertEquals("Tadlaoui", inheritedFamilyName(ahmed, RelationshipType.PARENT_OF))
        assertEquals("", inheritedFamilyName(ahmed, RelationshipType.FRIEND_OF))
        assertEquals("", inheritedFamilyName(ahmed, RelationshipType.CHILD_OF))
        assertEquals("", inheritedFamilyName(fatima, RelationshipType.PARENT_OF))
        assertEquals("", inheritedFamilyName(ahmed.copy(gender = Gender.UNKNOWN), RelationshipType.PARENT_OF))
    }

    @Test
    fun `creating a child from a father's page gives them his family name`() = runTest {
        val ahmed = PersonEntity(displayName = "Ahmed", lastName = "Tadlaoui", gender = Gender.MAN)
        val repository = FakePeopleRepository(listOf(ahmed))
        val viewModel = AddRelationshipViewModel(repository, ahmed.id)
        viewModel.choose(Kin.SON)

        viewModel.createAndLink("Yassine Tadlaoui") {}

        val yassine = repository.people().first().single { it.id != ahmed.id }
        assertEquals("Yassine", yassine.displayName)
        assertEquals("Tadlaoui", yassine.lastName)
    }
}
