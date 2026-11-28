package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.ui.initials
import org.junit.Assert.assertEquals
import org.junit.Test

class InitialsTest {

    @Test
    fun `first and last word give two letters`() {
        assertEquals("RB", initials("Reda Berrada"))
        assertEquals("AF", initials("Ali Fassi Fihri"))
    }

    @Test
    fun `one word gives one letter, nothing gives a question mark`() {
        assertEquals("A", initials("adrien"))
        assertEquals("?", initials("   "))
        assertEquals("?", initials("+212 612 34 56"))
    }

    @Test
    fun `only letters count, as in names saved in a phone's contacts`() {
        assertEquals("AS", initials("Ahlam Q (Sami)"))
        assertEquals("AD", initials("A Recontacter Demain 80339"))
        assertEquals("AT", initials("  Aïda   Tadlaoui "))
    }

    @Test
    fun `Arabic names give Arabic letters`() {
        assertEquals("كا", initials("كوثر الكتاني"))
    }
}
