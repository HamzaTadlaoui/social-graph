package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.streamToFile
import io.github.hamzatadlaoui.socialgraph.export.Backup
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Restoring the files in a backup: streamed to disk, and only where they belong. */
class BackupRestoreTest {

    @get:Rule val folder = TemporaryFolder()

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for ((name, body) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(body)
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    private val json = Backup.toJson(listOf(PersonEntity(id = "a", displayName = "Ali")), emptyList())
        .toString().toByteArray()

    @Test
    fun `photos and documents land in their own folders and the people come back`() {
        val photos = folder.newFolder("photos")
        val documents = folder.newFolder("documents")
        // Bigger than any buffer along the way, so it has to arrive in pieces.
        val video = ByteArray(3 * 1024 * 1024) { (it % 251).toByte() }

        val restored = Backup.read(
            ByteArrayInputStream(
                zip(
                    "backup.json" to json,
                    "photos/face.jpg" to byteArrayOf(1, 2, 3),
                    "documents/wedding.mp4" to video,
                ),
            ),
            putPhoto = { name, input -> streamToFile(input, File(photos, name)) },
            putDocument = { name, input -> streamToFile(input, File(documents, name)) },
        )

        assertEquals(listOf("Ali"), (restored as Backup.Read.Whole).rows.people.map { it.displayName })
        assertArrayEquals(byteArrayOf(1, 2, 3), File(photos, "face.jpg").readBytes())
        assertArrayEquals(video, File(documents, "wedding.mp4").readBytes())
    }

    @Test
    fun `a name that tries to climb out of its folder is never written`() {
        val handed = mutableListOf<String>()
        Backup.read(
            ByteArrayInputStream(
                zip(
                    "backup.json" to json,
                    "photos/../escape.jpg" to byteArrayOf(9),
                    "documents/..\\escape.pdf" to byteArrayOf(9),
                    "documents/sub/dir.pdf" to byteArrayOf(9),
                    "photos/ok.jpg" to byteArrayOf(1),
                ),
            ),
            putPhoto = { name, _ -> handed += name },
            putDocument = { name, _ -> handed += name },
        )
        assertEquals(listOf("ok.jpg"), handed)
    }

    @Test
    fun `a record that points outside its folder comes back pointing at nothing`() {
        // What this used to do: the photo of a deleted person is deleted, and
        // "../databases/social-graph.db" is not a photo.
        val crafted = Backup.toJson(
            listOf(PersonEntity(id = "a", displayName = "Ali", photo = "../databases/social-graph.db")),
            emptyList(),
        ).toString().toByteArray()
        val read = Backup.read(ByteArrayInputStream(zip("backup.json" to crafted)), putPhoto = { _, _ -> }, putDocument = { _, _ -> })
        assertEquals("", (read as Backup.Read.Whole).rows.people.single().photo)
    }

    @Test
    fun `a file that unpacks to far more than it should is given up on`() {
        val bomb = zip("part.json" to json, "photos/a.jpg" to ByteArray(11 * 1024 * 1024))
        assertThrows(Backup.TooBig::class.java) {
            Backup.read(ByteArrayInputStream(bomb), Backup.Limits.PART, putPhoto = { _, bytes -> bytes.readBytes() }, putDocument = { _, _ -> })
        }
    }

    @Test
    fun `something else altogether is not ours, and a newer backup says so`() {
        fun read(bytes: ByteArray) = Backup.read(ByteArrayInputStream(bytes), putPhoto = { _, _ -> }, putDocument = { _, _ -> })
        assertEquals(Backup.Read.NotOurs, read("just some text".toByteArray()))
        assertEquals(Backup.Read.NotOurs, read(zip("holiday.txt" to byteArrayOf(1))))
        assertEquals(Backup.Read.TooNew, read(zip("backup.json" to """{"version": 999, "people": []}""".toByteArray())))
    }

    @Test
    fun `a copy cut short leaves the file that was there before`() {
        val target = folder.newFile("face.jpg").apply { writeBytes(byteArrayOf(7, 7, 7)) }
        val breaksHalfway = object : InputStream() {
            var left = 10
            override fun read(): Int = if (left-- > 0) 1 else throw IOException("disk unplugged")
        }

        assertFalse(streamToFile(breaksHalfway, target))
        assertArrayEquals(byteArrayOf(7, 7, 7), target.readBytes())
        assertFalse("no half-written leftover", File(target.parentFile, "face.jpg.part").exists())
    }

    @Test
    fun `a finished copy replaces what was there`() {
        val target = folder.newFile("face.jpg").apply { writeBytes(byteArrayOf(7, 7, 7)) }
        assertTrue(streamToFile(ByteArrayInputStream(byteArrayOf(1, 2)), target))
        assertArrayEquals(byteArrayOf(1, 2), target.readBytes())
    }
}
