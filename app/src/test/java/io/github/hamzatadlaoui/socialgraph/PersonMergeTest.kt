package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.DocumentEntity
import io.github.hamzatadlaoui.socialgraph.data.DocumentTagEntity
import io.github.hamzatadlaoui.socialgraph.data.EventAttendeeEntity
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.FactEntity
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.merge
import io.github.hamzatadlaoui.socialgraph.data.mergedPerson
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonMergeTest {

    @Test
    fun `blanks are filled from the other and notes are joined`() {
        val keep = PersonEntity(displayName = "Cla", notes = "Met at uni.", occupation = "")
        val drop = PersonEntity(displayName = "Claire", lastName = "Martin", notes = "Likes tea.", occupation = "Nurse", isFavourite = true)
        val merged = mergedPerson(keep, drop)
        assertEquals("Cla", merged.displayName)
        assertEquals("Martin", merged.lastName)
        assertEquals("Nurse", merged.occupation)
        assertEquals("Met at uni.\n\nLikes tea.", merged.notes)
        assertTrue(merged.isFavourite)
    }

    @Test
    fun `ties facts tags and events move to the kept person`() = runTest {
        val keep = PersonEntity(displayName = "Keep")
        val drop = PersonEntity(displayName = "Drop")
        val friend = PersonEntity(displayName = "Friend")
        val repo = FakePeopleRepository(listOf(keep, drop, friend))
        repo.link(drop.id, friend.id, RelationshipType.FRIEND_OF)
        repo.link(drop.id, keep.id, RelationshipType.KNOWS)
        repo.saveFact(FactEntity(personId = drop.id, category = "work", text = "Nurse"))
        val doc = repo.saveDocument(DocumentEntity(fileName = "f", originalName = "f", mimeType = "image/png", title = "t"))
        repo.tag(DocumentTagEntity(documentId = doc.id, personId = drop.id))
        val event = repo.saveEvent(EventEntity())
        repo.attend(EventAttendeeEntity(eventId = event.id, personId = drop.id))

        repo.merge(keep.id, drop.id)

        assertNull(repo.find(drop.id))
        val ties = repo.allRelationships().first()
        assertEquals(setOf(keep.id, friend.id), ties.map { it.fromId }.toSet())
        assertTrue(ties.none { it.fromId == it.toId })
        assertEquals(1, repo.factsOf(keep.id).first().size)
        assertEquals(1, repo.tagsOf(keep.id).first().size)
        assertEquals(listOf(keep.id), repo.eventSnapshot().second.map { it.personId })
    }

    @Test
    fun `a tie the kept person already has is not doubled`() = runTest {
        val keep = PersonEntity(displayName = "Keep")
        val drop = PersonEntity(displayName = "Drop")
        val friend = PersonEntity(displayName = "Friend")
        val repo = FakePeopleRepository(listOf(keep, drop, friend))
        repo.link(keep.id, friend.id, RelationshipType.FRIEND_OF)
        repo.link(drop.id, friend.id, RelationshipType.FRIEND_OF)

        repo.merge(keep.id, drop.id)

        assertEquals(2, repo.allRelationships().first().size) // one tie, two rows
    }

    @Test
    fun `merging into someone who is me keeps the me flag`() = runTest {
        val keep = PersonEntity(displayName = "Keep")
        val drop = PersonEntity(displayName = "Drop", isMe = true)
        val repo = FakePeopleRepository(listOf(keep, drop))
        repo.merge(keep.id, drop.id)
        assertTrue(repo.find(keep.id)!!.isMe)
    }
}
