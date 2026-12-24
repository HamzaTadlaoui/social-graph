package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.TypedDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class TypedDateTest {

    private fun assertReads(expected: FuzzyDate, vararg typed: String) =
        typed.forEach { assertEquals(it, TypedDate.Read(expected), TypedDate.read(it)) }

    @Test
    fun `the ways people write one day`() = assertReads(
        FuzzyDate(1974, 3, 12),
        "1974-03-12", "12/03/1974", "12-03-1974", "12.3.1974", "12 mars 1974", "12 March 1974", "March 12, 1974",
        "1974/03/12", " 12  MARS 1974 ", "١٢/٣/١٩٧٤", "12 مارس 1974",
    )

    @Test
    fun `part of a date is still a date`() {
        assertReads(FuzzyDate(1974), "1974")
        assertReads(FuzzyDate(1974, 3), "1974-03", "03/1974", "mars 1974")
        assertReads(FuzzyDate(1974, 1, 1), "1er janvier 1974")
        assertReads(FuzzyDate(1974, 8), "août 1974", "aout 1974", "غشت 1974", "أغسطس 1974")
    }

    @Test
    fun `about a year`() = assertReads(FuzzyDate(1974, approximate = true), "c.1974", "vers 1974", "~1974", "circa 1974", "environ 1974", "حوالي 1974")

    @Test
    fun `whatever cannot be a date says so instead of vanishing`() {
        listOf("74", "12/03/74", "31/02/1974", "1974-13", "0012-03", "je ne sais pas", "12/03", "1974-03-12-05", "ma 1974", "32 mars 1974")
            .forEach { assertEquals(it, TypedDate.Unreadable, TypedDate.read(it)) }
        assertEquals(TypedDate.Blank, TypedDate.read("  "))
    }

    @Test
    fun `eight digits in a row are a day, a month and a year`() {
        assertReads(FuzzyDate(1974, 3, 12), "12031974")
        assertReads(FuzzyDate(1974, 3, 12, approximate = true), "vers 12031974")
        assertEquals(TypedDate.Unreadable, TypedDate.read("31021974"))
    }

    @Test
    fun `leap days only in leap years`() {
        assertReads(FuzzyDate(2000, 2, 29), "29/02/2000")
        assertEquals(TypedDate.Unreadable, TypedDate.read("29/02/1999"))
    }

    @Test
    fun `everything stored reads back the same, whatever the phone's language`() {
        val before = Locale.getDefault()
        try {
            for (locale in listOf("fr", "ar-EG", "fa", "en-US")) {
                Locale.setDefault(Locale.forLanguageTag(locale))
                for (date in listOf(FuzzyDate(1974), FuzzyDate(1974, 3), FuzzyDate(1974, 3, 12), FuzzyDate(1974, approximate = true))) {
                    assertEquals(TypedDate.Read(date), TypedDate.read(date.store()))
                    assertEquals(date.store(), date.store().filter { it.code < 128 })
                }
            }
        } finally {
            Locale.setDefault(before)
        }
    }
}
