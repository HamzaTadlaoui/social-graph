package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.FactEntity
import io.github.hamzatadlaoui.socialgraph.data.Merge
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.data.Ties
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.PARENT_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.PARTNER_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.SPOUSE_OF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A file's rows going into a database that has rows of its own. */
class MergeTest {

    private fun person(id: String, name: String = id, at: Long = 0, me: Boolean = false, notes: String = "") =
        PersonEntity(id = id, displayName = name, updatedAt = at, isMe = me, notes = notes)

    private fun tie(from: String, to: String, type: RelationshipType, start: FuzzyDate = FuzzyDate.Unknown): List<RelationshipEntity> =
        RelationshipEntity(fromId = from, toId = to, type = type, start = start).let { listOf(it, it.inverse()) }

    @Test
    fun `restoring an old backup does not undo what was written since`() {
        val mine = Contents(people = listOf(person("a", "Ahmed Alami", at = 200, notes = "written yesterday"), person("b", "B", at = 100)))
        val backup = Contents(people = listOf(person("a", "Ahmed", at = 100), person("b", "B, corrected", at = 150), person("c", at = 50)))

        val plan = Merge.plan(mine, backup, Merge.Rule.NEWEST_WINS)

        assertEquals(listOf("b", "c"), plan.write.people.map { it.id })
        assertEquals("B, corrected", plan.write.people.first().displayName)
        assertEquals(Triple(1, 1, 1), Triple(plan.added, plan.updated, plan.kept))
    }

    @Test
    fun `the same file twice changes nothing the second time`() {
        val file = Contents(
            people = listOf(person("a"), person("b")),
            relationships = tie("a", "b", PARENT_OF),
            facts = listOf(FactEntity(personId = "a", category = "Job", text = "Tailor")),
        )
        for (rule in Merge.Rule.entries) {
            val again = Merge.plan(file, file, rule).write
            assertEquals(rule.name, Contents(), again)
        }
    }

    @Test
    fun `something sent fills in blanks and never overwrites`() {
        val mine = Contents(people = listOf(person("a", "Ahmed", at = 1, me = true, notes = "mine").copy(address = "Fès")))
        val sent = Contents(
            people = listOf(person("a", "SOMEONE ELSE", at = 999, notes = "theirs").copy(address = "nowhere", occupation = "Tailor", birth = FuzzyDate(1950))),
        )
        val ahmed = Merge.plan(mine, sent, Merge.Rule.MINE_STAYS).write.people.single()
        assertEquals("Ahmed" to "mine", ahmed.displayName to ahmed.notes)
        assertEquals("Fès" to "Tailor", ahmed.address to ahmed.occupation)
        assertEquals(FuzzyDate(1950), ahmed.birth)
        assertTrue(ahmed.isMe)
    }

    @Test
    fun `there is never a second you`() {
        val mine = Contents(people = listOf(person("a", me = true)))
        val file = Contents(people = listOf(person("b", me = true), person("c", me = true)))
        assertTrue(Merge.plan(mine, file, Merge.Rule.NEWEST_WINS).write.people.none { it.isMe })
        assertTrue(Merge.plan(Contents(), file, Merge.Rule.MINE_STAYS).write.people.none { it.isMe })
        // One's own backup on a new phone does bring "me" back - once.
        assertEquals(listOf("b"), Merge.plan(Contents(), file, Merge.Rule.NEWEST_WINS).write.people.filter { it.isMe }.map { it.id })
    }

    @Test
    fun `someone recognised under another id brings their ties and facts along`() {
        val mine = Contents(people = listOf(person("my-aunt"), person("me", me = true)))
        val sent = Contents(
            people = listOf(person("their-aunt"), person("cousin")),
            relationships = tie("their-aunt", "cousin", PARENT_OF),
            facts = listOf(FactEntity(personId = "their-aunt", category = "Job", text = "Baker")),
        )
        val write = Merge.plan(mine, sent, Merge.Rule.MINE_STAYS, sameAs = mapOf("their-aunt" to "my-aunt")).write
        assertEquals(listOf("cousin"), write.people.map { it.id })
        assertEquals(setOf("my-aunt" to "cousin", "cousin" to "my-aunt"), write.relationships.map { it.fromId to it.toId }.toSet())
        assertEquals("my-aunt", write.facts.single().personId)
    }

    @Test
    fun `a tie already known by another name is not said twice, but its date is taken`() {
        val mine = Contents(people = listOf(person("a"), person("b")), relationships = tie("a", "b", SPOUSE_OF))
        val sent = Contents(people = mine.people, relationships = tie("b", "a", PARTNER_OF, start = FuzzyDate(1980, 5, 2)))
        val write = Merge.plan(mine, sent, Merge.Rule.MINE_STAYS).write.relationships
        assertEquals(mine.relationships.map { it.id }.toSet(), write.map { it.id }.toSet())
        assertTrue(write.all { it.type == SPOUSE_OF && it.start == FuzzyDate(1980, 5, 2) })
    }

    @Test
    fun `half a tie, a tie to nobody and a tie to oneself are put right or left out`() {
        val forward = tie("a", "b", PARENT_OF).first()
        val sent = Contents(
            people = listOf(person("a"), person("b")),
            relationships = listOf(forward) + tie("a", "ghost", PARENT_OF) + tie("a", "a", PARENT_OF),
        )
        val write = Merge.plan(Contents(), sent, Merge.Rule.MINE_STAYS).write.relationships
        assertEquals(setOf("a" to "b", "b" to "a"), write.map { it.fromId to it.toId }.toSet())
        assertEquals(1, write.map { it.pairId }.toSet().size)
    }

    @Test
    fun `ids that are somebody else's here are not taken over`() {
        val mine = Contents(people = listOf(person("a"), person("b"), person("c")), relationships = tie("a", "b", PARENT_OF))
        val (one, two) = tie("a", "c", PARENT_OF)
        val stolen = listOf(one.copy(id = mine.relationships[0].id, pairId = mine.relationships[0].pairId), two.copy(pairId = mine.relationships[0].pairId))
        val write = Merge.plan(mine, Contents(relationships = stolen, people = mine.people), Merge.Rule.MINE_STAYS).write.relationships
        assertEquals(2, write.size)
        assertTrue(write.none { row -> mine.relationships.any { it.id == row.id || it.pairId == row.pairId } })
    }

    @Test
    fun `nobody becomes their own ancestor, however long the way round`() {
        val ties = Ties(tie("a", "b", PARENT_OF) + tie("b", "c", PARENT_OF) + tie("c", "d", PARENT_OF))
        assertTrue(ties.contradicts(tie("d", "a", PARENT_OF).first()))
        assertTrue(ties.contradicts(tie("d", "a", PARENT_OF).last()))
        assertTrue(ties.contradicts(tie("b", "a", PARENT_OF).first()))
        assertFalse(ties.contradicts(tie("a", "d", PARENT_OF).first()))
        assertFalse(ties.contradicts(tie("d", "a", PARTNER_OF).first()))
        assertNotNull(ties.exactly(tie("a", "b", PARENT_OF).first()))
        assertNull(Ties(tie("a", "b", PARTNER_OF)).exactly(tie("a", "b", SPOUSE_OF).first()))
    }
}
