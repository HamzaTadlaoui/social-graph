package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.EventPhotoEntity
import io.github.hamzatadlaoui.socialgraph.data.EventPhotoFiling
import io.github.hamzatadlaoui.socialgraph.data.PickedFile
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EventPhotoFilingTest {

    /**
     * Files that exist only by name. [missing] have gone from the disk, and
     * [unreadable] cannot be copied; each delete checks that the photo's row
     * already points at its new document by then.
     */
    private class FakeFiles(
        private val repository: FakePeopleRepository,
        private val missing: Set<String> = emptySet(),
        private val unreadable: Set<String> = emptySet(),
    ) : EventPhotoFiling.Files {
        val log = mutableListOf<String>()

        override fun oldPhoto(name: String): File? = if (name in missing) null else File(name)

        override fun shelve(source: File): PickedFile? {
            log += "shelve ${source.name}"
            if (source.name in unreadable) return null
            return PickedFile("doc-${source.name}", source.name, "image/png", 1234L)
        }

        override fun deleteOldPhoto(name: String) {
            val row = runBlocking { repository.eventSnapshot() }.third.single { it.id == "photo-$name" }
            assertTrue("$name deleted before its row moved", row.documentId.isNotEmpty() && row.fileName.isEmpty())
            log += "delete $name"
        }
    }

    private val wedding = EventEntity(id = "wedding", title = "Wedding", date = FuzzyDate(2019, 6, 1))

    private fun oldStyle(name: String) = EventPhotoEntity(id = "photo-$name", eventId = wedding.id, fileName = name)

    @Test
    fun `an old event photo is copied, filed under the event, and only then deleted`() = runTest {
        val repository = FakePeopleRepository()
        repository.putBack(Contents(events = listOf(wedding), eventPhotos = listOf(oldStyle("a.jpg"))))
        val files = FakeFiles(repository)

        assertEquals(1, EventPhotoFiling(repository, files).run())

        assertEquals(listOf("shelve a.jpg", "delete a.jpg"), files.log)
        val row = repository.eventSnapshot().third.single()
        val document = repository.findDocument(row.documentId)!!
        assertEquals("doc-a.jpg", document.fileName)
        assertEquals("image/png", document.mimeType)
        assertEquals("Wedding", document.title)
        assertEquals(FuzzyDate(2019, 6, 1), document.dated)
        assertEquals(1234L, document.sizeBytes)
    }

    @Test
    fun `a photo that cannot be found or copied is left exactly as it was`() = runTest {
        val repository = FakePeopleRepository()
        val gone = oldStyle("gone.jpg")
        val broken = oldStyle("broken.jpg")
        repository.putBack(Contents(events = listOf(wedding), eventPhotos = listOf(gone, broken)))
        val files = FakeFiles(repository, missing = setOf("gone.jpg"), unreadable = setOf("broken.jpg"))

        assertEquals(0, EventPhotoFiling(repository, files).run())

        assertEquals(listOf("shelve broken.jpg"), files.log)
        assertEquals(setOf(gone, broken), repository.eventSnapshot().third.toSet())
        assertTrue(repository.documentSnapshot().first.isEmpty())
    }

    @Test
    fun `photos already filed are not touched, so a second run moves nothing`() = runTest {
        val repository = FakePeopleRepository()
        val filed = EventPhotoEntity(id = "photo-filed", eventId = wedding.id, documentId = "kept")
        repository.putBack(Contents(events = listOf(wedding), eventPhotos = listOf(filed, oldStyle("a.jpg"))))
        val files = FakeFiles(repository)
        val filing = EventPhotoFiling(repository, files)

        assertEquals(1, filing.run())
        assertEquals(0, filing.run())

        assertEquals(listOf("shelve a.jpg", "delete a.jpg"), files.log)
        assertEquals(filed, repository.eventSnapshot().third.single { it.id == "photo-filed" })
    }

    @Test
    fun `a photo whose event has gone is still filed, untitled`() = runTest {
        val repository = FakePeopleRepository()
        repository.putBack(Contents(events = emptyList(), eventPhotos = listOf(oldStyle("orphan.jpg"))))

        assertEquals(1, EventPhotoFiling(repository, FakeFiles(repository)).run())

        val document = repository.documentSnapshot().first.single()
        assertEquals("", document.title)
        assertEquals(FuzzyDate.Unknown, document.dated)
    }
}
