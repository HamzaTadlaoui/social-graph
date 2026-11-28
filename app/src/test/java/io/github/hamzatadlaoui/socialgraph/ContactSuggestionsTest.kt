package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.model.ContactSuggestions
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.PhoneContact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactSuggestionsTest {

    private fun suggested(
        contacts: List<PhoneContact>,
        people: List<PersonEntity> = emptyList(),
        hidden: Set<String> = emptySet(),
        added: Set<String> = emptySet(),
    ) = ContactSuggestions.suggest(contacts, people, hidden, added).map { it.name }

    @Test
    fun `someone already here is not suggested, whatever the case, accents or word order`() {
        val people = listOf(PersonEntity(displayName = "Aïcha", lastName = "Kettani"))
        val contacts = listOf(
            PhoneContact("1", "kettani aicha"),
            PhoneContact("2", "Reda Berrada"),
        )
        assertEquals(listOf("Reda Berrada"), suggested(contacts, people))
    }

    @Test
    fun `a contact saved under the nickname counts as already here`() {
        val people = listOf(PersonEntity(displayName = "Abdelouhed", lastName = "Kettani", nickname = "Abi Kettani"))
        assertEquals(emptyList<String>(), suggested(listOf(PhoneContact("1", "Abi kettani")), people))
    }

    @Test
    fun `a contact saved in Arabic script matches the Arabic name`() {
        val people = listOf(
            PersonEntity(displayName = "Kawtar", lastName = "Kettani", arabicName = "كوثر", arabicLastName = "الكتاني"),
        )
        assertEquals(emptyList<String>(), suggested(listOf(PhoneContact("1", "كوثر الكتاني")), people))
    }

    @Test
    fun `the split name matches even when the shown name carries more`() {
        val people = listOf(PersonEntity(displayName = "Reda", lastName = "Berrada"))
        val contact = PhoneContact("1", "Dr Reda Berrada", given = "Reda", family = "Berrada")
        assertEquals(emptyList<String>(), suggested(listOf(contact), people))
    }

    @Test
    fun `hidden, already added, and bare numbers are left out, and the rest come sorted`() {
        val contacts = listOf(
            PhoneContact("1", "Zineb"),
            PhoneContact("2", "Hidden One"),
            PhoneContact("3", "Added One"),
            PhoneContact("4", "+212 6 12 34 56 78"),
            PhoneContact("5", "Éric"),
            PhoneContact("6", "adnane"),
        )
        assertEquals(
            listOf("adnane", "Éric", "Zineb"),
            suggested(contacts, hidden = setOf("2"), added = setOf("3")),
        )
    }

    @Test
    fun `adding takes the split name, the job and the birthday`() {
        val contact = PhoneContact(
            key = "1",
            name = "Simohamed Ali Tazi",
            given = "Simohamed",
            middle = "Ali",
            family = "Tazi",
            nickname = " Simo ",
            birthday = "1974-03-12",
            address = "Rabat",
            jobTitle = "Engineer",
            company = "ONEE",
            note = "Met at the wedding",
        )
        val person = ContactSuggestions.toPerson(contact, now = 42L)
        assertEquals("Simohamed Ali", person.displayName)
        assertEquals("Tazi", person.lastName)
        assertEquals("Simo", person.nickname)
        assertEquals(FuzzyDate(1974, 3, 12), person.birth)
        assertEquals("Rabat", person.address)
        assertEquals("Engineer, ONEE", person.occupation)
        assertEquals("Met at the wedding", person.notes)
        assertEquals(42L, person.createdAt)
        assertEquals("", person.photo)
    }

    @Test
    fun `a name never split by the contacts app is kept whole as the first name`() {
        val person = ContactSuggestions.toPerson(PhoneContact("1", " Lina Berrada "), now = 0L)
        assertEquals("Lina Berrada", person.displayName)
        assertEquals("", person.lastName)
    }

    @Test
    fun `a family name alone becomes the first name`() {
        val person = ContactSuggestions.toPerson(PhoneContact("1", "Benzekri", family = "Benzekri"), now = 0L)
        assertEquals("Benzekri", person.displayName)
        assertEquals("", person.lastName)
    }

    @Test
    fun `birthdays are read as the contacts app writes them, and only real dates are kept`() {
        assertEquals(FuzzyDate(1974, 3, 12), ContactSuggestions.birthday("1974-03-12"))
        assertEquals(FuzzyDate(1974, 3, 12), ContactSuggestions.birthday("19740312"))
        assertEquals(FuzzyDate(1974, 3, 12), ContactSuggestions.birthday("1974-03-12T00:00:00.000Z"))
        assertEquals(FuzzyDate(2000, 2, 29), ContactSuggestions.birthday("2000-02-29"))
        // A day and month with no year is not a date the app can hold.
        assertEquals(FuzzyDate.Unknown, ContactSuggestions.birthday("--03-12"))
        assertEquals(FuzzyDate.Unknown, ContactSuggestions.birthday("1974-13-01"))
        assertEquals(FuzzyDate.Unknown, ContactSuggestions.birthday("1974-02-31"))
        assertEquals(FuzzyDate.Unknown, ContactSuggestions.birthday("1900-02-29"))
        assertEquals(FuzzyDate.Unknown, ContactSuggestions.birthday(""))
    }

    @Test
    fun `searching ignores case and accents, and looks at the nickname too`() {
        val contact = PhoneContact("1", "Aïcha Kettani", nickname = "3mti Aicha")
        assertTrue(ContactSuggestions.matches(contact, ""))
        assertTrue(ContactSuggestions.matches(contact, "AICHA"))
        assertTrue(ContactSuggestions.matches(contact, " kett "))
        assertTrue(ContactSuggestions.matches(contact, "3mti"))
        assertFalse(ContactSuggestions.matches(contact, "Berrada"))
    }
}
