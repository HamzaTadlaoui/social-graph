package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.model.PeopleSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleSearchTest {

    private val yanis = PersonEntity(displayName = "Yanis", lastName = "Belkacemi", nickname = "Yaya")
    private val aida = PersonEntity(displayName = "Aïda", lastName = "Belkacemi", occupation = "Pharmacienne", address = "Lyon")
    private val elodie = PersonEntity(displayName = "Élodie", lastName = "Marchand", address = "12 rue de Lyon, Poitiers")
    private val ahmed = PersonEntity(displayName = "Ahmed", lastName = "Fassi", arabicName = "أحمد", arabicLastName = "الفاسي")
    private val everyone = listOf(yanis, aida, elodie, ahmed)

    private fun found(term: String) = PeopleSearch.anywhere(everyone, term).map { it.displayName }

    @Test
    fun `everyone is found by the very name the list shows`() {
        everyone.forEach { assertTrue(it.fullName, it in PeopleSearch.byName(everyone, it.fullName)) }
    }

    @Test
    fun `words in any order, cut short, without accents`() {
        assertEquals(listOf("Yanis"), found("belkacemi yanis"))
        assertEquals(listOf("Aïda"), found("aida"))
        assertEquals(listOf("Élodie"), found("ELOD mar"))
        assertEquals(listOf("Yanis"), found("yaya"))
    }

    @Test
    fun `an Arabic name with or without its hamza`() {
        assertEquals(listOf("Ahmed"), found("احمد"))
        assertEquals(listOf("Ahmed"), found("أحمد الفاسي"))
    }

    @Test
    fun `job and address answer after names, and say so`() {
        assertEquals(listOf("Aïda", "Élodie"), found("lyon"))
        assertEquals("Lyon", PeopleSearch.because(aida, "lyon"))
        assertNull(PeopleSearch.because(aida, "aida"))
        assertEquals(emptyList<String>(), PeopleSearch.byName(everyone, "lyon").map { it.displayName })
    }

    @Test
    fun `nothing typed is everyone, nonsense is nobody`() {
        assertEquals(everyone, PeopleSearch.anywhere(everyone, "  "))
        assertEquals(emptyList<String>(), found("yanis marchand"))
    }
}
