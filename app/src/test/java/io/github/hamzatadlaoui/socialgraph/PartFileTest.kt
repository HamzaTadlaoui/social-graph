package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.DocumentEntity
import io.github.hamzatadlaoui.socialgraph.data.DocumentTagEntity
import io.github.hamzatadlaoui.socialgraph.data.EventAttendeeEntity
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.FactEntity
import io.github.hamzatadlaoui.socialgraph.data.PersonDateEntity
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.export.Along
import io.github.hamzatadlaoui.socialgraph.export.Backup
import io.github.hamzatadlaoui.socialgraph.export.PartFile
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/** What leaves the phone when a part of the graph is sent - and, mostly, what must not. */
class PartFileTest {

    private fun tie(from: String, to: String, type: RelationshipType, label: String = "", start: FuzzyDate = FuzzyDate.Unknown) =
        RelationshipEntity(fromId = from, toId = to, type = type, customLabel = label, start = start, notes = "SECRET-TIENOTE").let { listOf(it, it.inverse()) }

    /** Every field that could hold something private holds a word to look for. */
    private val karim = PersonEntity(
        id = "karim", displayName = "Karim", lastName = "Alami", arabicName = "كريم", arabicLastName = "العلمي",
        nickname = "SECRET-NICK", photo = "SECRET-PHOTO.jpg", notes = "SECRET-NOTES", birth = FuzzyDate(1983, 7, 21),
        pronouns = "SECRET-PRONOUNS", gender = Gender.MAN, address = "SECRET-ADDRESS", occupation = "SECRET-JOB",
        isMe = true, isFavourite = true, createdAt = 1234567, updatedAt = 7654321,
    )
    private val lina = PersonEntity(id = "lina", displayName = "Lina", lastName = "Alami", photo = "SECRET-LINA.jpg", birth = FuzzyDate(2012, 7, 21))
    private val grandad = PersonEntity(id = "grandad", displayName = "Brahim", birth = FuzzyDate(1921, 7, 21), death = FuzzyDate(1999))
    private val doctor = PersonEntity(id = "SECRET-DOCTOR", displayName = "SECRET-DOCTOR", notes = "SECRET")

    private val all = Contents(
        people = listOf(karim, lina, grandad, doctor),
        relationships = tie("karim", "lina", RelationshipType.PARENT_OF) +
            tie("grandad", "karim", RelationshipType.PARENT_OF) +
            tie("karim", "SECRET-DOCTOR", RelationshipType.KNOWS) +
            tie("karim", "grandad", RelationshipType.CUSTOM, label = "SECRET-LABEL"),
        documents = listOf(DocumentEntity(id = "d", fileName = "SECRET-DOC.pdf", title = "SECRET-TITLE")),
        tags = listOf(DocumentTagEntity(documentId = "d", personId = "karim")),
        facts = listOf(FactEntity(personId = "karim", category = "SECRET-CATEGORY", text = "SECRET-FACT")),
        events = listOf(EventEntity(id = "e", title = "SECRET-EVENT")),
        attendees = listOf(EventAttendeeEntity(eventId = "e", personId = "karim")),
        personDates = listOf(PersonDateEntity(personId = "karim", label = "SECRET-DATE", date = FuzzyDate(2001, 7, 21))),
    )
    private val family = setOf("karim", "lina", "grandad")

    private fun file(rows: Contents, picture: (String) -> ByteArray? = { null }): ByteArray =
        ByteArrayOutputStream().also { PartFile.write(it, rows, picture) }.toByteArray()

    /** Everything in the file, names of entries included, as one text. */
    private fun textOf(file: ByteArray): String = buildString {
        ZipInputStream(ByteArrayInputStream(file)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                appendLine(entry.name)
                appendLine(zip.readBytes().toString(Charsets.UTF_8))
            }
        }
    }

    @Test
    fun `as it opens, only names, ties and faces leave`() {
        val said = textOf(file(PartFile.part(all, family, Along(), thisYear = 2026)) { byteArrayOf(1, 2, 3) })

        assertFalse(said, "SECRET" in said)
        // Neither the birthday of the living nor of the child, though the dead may keep theirs.
        assertFalse("1983-07" in said)
        assertFalse("2012-07" in said)
        assertTrue("1921-07" in said)
        assertFalse("1234567" in said || "7654321" in said)
        for (name in listOf("Karim", "Alami", "كريم", "العلمي", "Lina", "Brahim")) assertTrue(name, name in said)
    }

    @Test
    fun `somebody taken off the list is not in the file at all, nor is any tie to them`() {
        val part = PartFile.part(all, family, Along(photos = true, birthdays = true, places = true, notes = true), 2026)
        assertEquals(family, part.people.map { it.id }.toSet())
        assertFalse("SECRET-DOCTOR" in textOf(file(part)))
        assertTrue(part.relationships.all { it.fromId in family && it.toId in family })
        // About more people than were ticked, so never along whatever is switched on.
        assertTrue(part.documents.isEmpty() && part.tags.isEmpty() && part.events.isEmpty() && part.attendees.isEmpty())
    }

    @Test
    fun `each switch lets out what it says and nothing more`() {
        fun said(along: Along) = textOf(file(PartFile.part(all, family, along, 2026)))
        val birthdays = said(Along(photos = false, birthdays = true))
        assertTrue("1983-07" in birthdays && "2012-07" in birthdays)
        assertFalse("SECRET" in birthdays)

        val places = said(Along(photos = false, places = true))
        assertTrue("SECRET-ADDRESS" in places && "SECRET-JOB" in places)
        assertFalse("SECRET-NOTES" in places || "SECRET-NICK" in places || "1983-07" in places)

        val notes = said(Along(photos = false, notes = true))
        for (word in listOf("SECRET-NOTES", "SECRET-NICK", "SECRET-FACT", "SECRET-DATE", "SECRET-LABEL")) assertTrue(word, word in notes)
        assertFalse("SECRET-ADDRESS" in notes || "SECRET-PRONOUNS" in notes || "SECRET-TITLE" in notes)
    }

    @Test
    fun `nobody is taken for dead for want of a date`() {
        assertTrue(PartFile.mayBeLiving(PersonEntity(displayName = "?"), 2026))
        assertTrue(PartFile.mayBeLiving(PersonEntity(displayName = "?", birth = FuzzyDate(1917)), 2026))
        assertFalse(PartFile.mayBeLiving(PersonEntity(displayName = "?", birth = FuzzyDate(1916)), 2026))
        assertFalse(PartFile.mayBeLiving(PersonEntity(displayName = "?", birth = FuzzyDate(1990), death = FuzzyDate(2020)), 2026))
    }

    @Test
    fun `it can never be taken for a backup, by this version or an older one`() {
        val names = buildList {
            ZipInputStream(ByteArrayInputStream(file(PartFile.part(all, family, Along(), 2026)))).use { zip ->
                while (true) add((zip.nextEntry ?: break).name)
            }
        }
        assertFalse("backup.json" in names)
    }

    @Test
    fun `what comes out at the other end is what went in, with nobody marked as you`() {
        val sent = PartFile.part(all, family, Along(), 2026)
        val read = Backup.read(ByteArrayInputStream(file(sent)), putPhoto = { _, _ -> }, putDocument = { _, _ -> }) as Backup.Read.Part

        assertEquals(sent.people.map { it.copy(photo = "") }, read.rows.people)
        assertEquals(sent.relationships, read.rows.relationships)
        assertTrue(read.rows.people.none { it.isMe || it.isFavourite })
    }

    @Test
    fun `a file that claims to know who you are is not believed`() {
        val rows = Backup.toJson(Contents(people = listOf(karim), documents = all.documents, events = all.events)).put("partVersion", 1)
        val read = PartFile.from(JSONObject(rows.toString())) as Backup.Read.Part
        assertFalse(read.rows.people.single().isMe)
        assertTrue(read.rows.documents.isEmpty() && read.rows.events.isEmpty())
        assertEquals(Backup.Read.TooNew, PartFile.from(JSONObject(rows.toString()).put("partVersion", 2)))
    }

    @Test
    fun `a name as long as a book is cut down to a name`() {
        val rows = Backup.toJson(Contents(people = listOf(PersonEntity(id = "x", displayName = "A".repeat(200_000), notes = "B".repeat(200_000)))))
        val person = (PartFile.from(rows.put("partVersion", 1)) as Backup.Read.Part).rows.people.single()
        assertEquals(200, person.displayName.length)
        assertEquals(20_000, person.notes.length)
    }

    @Test
    fun `the file's own name says nothing about who is in it`() {
        val name = PartFile.fileName(0)
        assertTrue(name, name.endsWith(".sgpart"))
        assertTrue(name, Regex("[a-z0-9.-]+").matches(name))
    }
}
