package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.graph.Candidate
import io.github.hamzatadlaoui.socialgraph.graph.DuplicateReason
import io.github.hamzatadlaoui.socialgraph.graph.findDuplicates
import io.github.hamzatadlaoui.socialgraph.graph.withinOneEdit
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicatesTest {

    @Test
    fun `the same name in different case and accents is a duplicate`() {
        val result = findDuplicates(
            listOf(Candidate("a", "Hélène", "Martin"), Candidate("b", "helene", "MARTIN")),
        )
        assertEquals(DuplicateReason.SAME_NAME, result.single().reasons.first())
    }

    @Test
    fun `a swapped first and last name is caught`() {
        val result = findDuplicates(listOf(Candidate("a", "Claire", "Martin"), Candidate("b", "Martin", "Claire")))
        assertEquals(DuplicateReason.SWAPPED_NAME, result.single().reasons.first())
    }

    @Test
    fun `one typo in a long name is caught but short names are left alone`() {
        assertEquals(1, findDuplicates(listOf(Candidate("a", "Jonathan", "Smith"), Candidate("b", "Jonathon", "Smith"))).size)
        assertTrue(findDuplicates(listOf(Candidate("a", "Ann"), Candidate("b", "Ana"))).isEmpty())
    }

    @Test
    fun `a nickname matching another entry is a lead`() {
        val result = findDuplicates(listOf(Candidate("a", "Robert", nickname = "Bob"), Candidate("b", "Bob")))
        assertEquals(listOf(DuplicateReason.NICKNAME), result.single().reasons)
    }

    @Test
    fun `a shared birth date raises the score but is never enough alone`() {
        val born = FuzzyDate.parse("1980-02-03")
        val withBirth = findDuplicates(listOf(Candidate("a", "Sam", "Lee", birth = born), Candidate("b", "Sam", "Lee", birth = born)))
        val without = findDuplicates(listOf(Candidate("a", "Sam", "Lee"), Candidate("b", "Sam", "Lee")))
        assertTrue(withBirth.single().score > without.single().score)

        val unrelated = findDuplicates(listOf(Candidate("a", "Sam", birth = born), Candidate("b", "Kim", birth = born)))
        assertTrue(unrelated.isEmpty())
    }

    @Test
    fun `different birth years rule a pair out`() {
        val result = findDuplicates(
            listOf(
                Candidate("a", "Jean", "Martin", birth = FuzzyDate.parse("1950")),
                Candidate("b", "Jean", "Martin", birth = FuzzyDate.parse("1980")),
            ),
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `people already tied to each other are not offered`() {
        val people = listOf(Candidate("a", "Jean", "Martin"), Candidate("b", "Jean", "Martin"))
        assertTrue(findDuplicates(people) { x, y -> setOf(x, y) == setOf("a", "b") }.isEmpty())
    }

    @Test
    fun `strongest suspicion comes first`() {
        val result = findDuplicates(
            listOf(
                Candidate("a", "Jonathan", "Smith"), Candidate("b", "Jonathon", "Smith"),
                Candidate("c", "Maya", "Roy"), Candidate("d", "Maya", "Roy"),
            ),
        )
        assertEquals(setOf("c", "d"), setOf(result.first().firstId, result.first().secondId))
    }

    @Test
    fun `edit distance of one`() {
        assertTrue(withinOneEdit("kitten", "kittens"))
        assertTrue(withinOneEdit("kitten", "kitter"))
        assertFalse(withinOneEdit("kitten", "sitting"))
    }
}
