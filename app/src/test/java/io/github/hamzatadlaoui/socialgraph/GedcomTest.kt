package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.export.GedcomDates
import io.github.hamzatadlaoui.socialgraph.export.GedcomImporter
import io.github.hamzatadlaoui.socialgraph.export.GedcomReader
import io.github.hamzatadlaoui.socialgraph.export.GedcomWriter
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.COWORKER_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.CUSTOM
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.EMPLOYER_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.EX_PARTNER_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.FRIEND_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.PARENT_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.SIBLING_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.SPOUSE_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.TWIN_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.WIDOWED_OF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class GedcomTest {

    private val BOM = Char(0xFEFF).toString()

    // --- dates ---------------------------------------------------------------

    @Test
    fun `half-known dates are written the way GEDCOM writes them`() {
        assertEquals("12 MAR 1974", GedcomDates.format(FuzzyDate(1974, 3, 12)))
        assertEquals("MAR 1974", GedcomDates.format(FuzzyDate(1974, 3)))
        assertEquals("1974", GedcomDates.format(FuzzyDate(1974)))
        assertEquals("ABT 1982", GedcomDates.format(FuzzyDate(1982, approximate = true)))
        assertEquals(null, GedcomDates.format(FuzzyDate.Unknown))
    }

    @Test
    fun `dates read back as they were written`() {
        for (date in listOf(FuzzyDate(1974, 3, 12), FuzzyDate(1974, 3), FuzzyDate(1974), FuzzyDate(1982, 7, approximate = true))) {
            assertEquals(date, GedcomDates.parse(GedcomDates.format(date)))
        }
    }

    @Test
    fun `other programs' dates keep their year and say when they were not sure`() {
        assertEquals(FuzzyDate(1900, approximate = true), GedcomDates.parse("BEF 1900"))
        assertEquals(FuzzyDate(1890, approximate = true), GedcomDates.parse("BET 1890 AND 1895"))
        assertEquals(FuzzyDate(1950, 1), GedcomDates.parse("FROM JAN 1950"))
        assertEquals(FuzzyDate(1699, 2, 3, approximate = true), GedcomDates.parse("@#DJULIAN@ 3 FEB 1699/00"))
        assertEquals(FuzzyDate(1974, 3, 12), GedcomDates.parse("INT 12 MAR 1974 (from a letter)"))
        assertEquals(FuzzyDate(1974, 3, 12), GedcomDates.parse("12 mar 1974"))
        assertEquals(FuzzyDate(1974, 3, 12), GedcomDates.parse("1974-03-12"))
    }

    @Test
    fun `what cannot be read as a date is unknown, not guessed`() {
        assertEquals(FuzzyDate.Unknown, GedcomDates.parse("(during the war)"))
        assertEquals(FuzzyDate.Unknown, GedcomDates.parse("@#DHEBREW@ 1 TSH 5750"))
        assertEquals(FuzzyDate.Unknown, GedcomDates.parse("44 B.C."))
        assertEquals(FuzzyDate.Unknown, GedcomDates.parse("ABT"))
        assertEquals(FuzzyDate.Unknown, GedcomDates.parse(""))
    }

    // --- a family, out and back in -----------------------------------------

    private val ahmed = PersonEntity(
        id = "ahmed", displayName = "Ahmed", lastName = "Tadlaoui", gender = Gender.MAN,
        birth = FuzzyDate(1950, approximate = true), death = FuzzyDate(2010, 5, 2),
        occupation = "Teacher", arabicName = "أحمد", arabicLastName = "التادلي",
    )
    private val fatima = PersonEntity(
        id = "fatima", displayName = "Fatima", lastName = "Benali", gender = Gender.WOMAN,
        notes = "Grew up in Fès.\nMoved to Rabat in 1975.", address = "12 Rue des Orangers, Rabat",
    )
    private val hamza = PersonEntity(
        id = "hamza", displayName = "Hamza", lastName = "Tadlaoui", nickname = "Ham",
        pronouns = "he/him", birth = FuzzyDate(1990, 4, 1), isMe = true,
    )
    private val sara = PersonEntity(id = "sara", displayName = "Sara", lastName = "Tadlaoui", gender = Gender.WOMAN, birth = FuzzyDate(1990, 4, 1))
    private val lina = PersonEntity(id = "lina", displayName = "Lina", gender = Gender.WOMAN)
    private val omar = PersonEntity(id = "omar", displayName = "Omar")
    private val karim = PersonEntity(id = "karim", displayName = "Karim")
    private val nadia = PersonEntity(id = "nadia", displayName = "Nadia")

    private fun tie(from: PersonEntity, to: PersonEntity, type: RelationshipType, start: FuzzyDate = FuzzyDate.Unknown, label: String = ""): List<RelationshipEntity> {
        val forward = RelationshipEntity(
            id = "${from.id}-${to.id}-$type", pairId = "pair-${from.id}-${to.id}-$type",
            fromId = from.id, toId = to.id, type = type, start = start, customLabel = label,
        )
        return listOf(forward, forward.inverse(id = "${to.id}-${from.id}-$type"))
    }

    private val people = listOf(ahmed, fatima, hamza, sara, lina, omar, karim, nadia)
    private val ties = tie(ahmed, fatima, WIDOWED_OF, start = FuzzyDate(1975, 6)) +
        tie(ahmed, hamza, PARENT_OF) + tie(fatima, hamza, PARENT_OF) +
        tie(ahmed, sara, PARENT_OF) + tie(fatima, sara, PARENT_OF) +
        tie(hamza, sara, TWIN_OF) +
        tie(hamza, lina, SPOUSE_OF, start = FuzzyDate(2018)) +
        tie(sara, lina, COWORKER_OF) +
        tie(lina, hamza, EMPLOYER_OF) +
        tie(sara, hamza, CUSTOM, label = "Business partner") +
        // Omar is only a friend: no family tie, so no place in a family tree.
        tie(hamza, omar, FRIEND_OF) +
        // Karim and Nadia are siblings whose parents nobody has recorded.
        tie(karim, nadia, SIBLING_OF)

    private fun export(people: List<PersonEntity>, ties: List<RelationshipEntity>): String {
        val out = ByteArrayOutputStream()
        GedcomWriter.write(out, people, ties, now = 1_764_000_000_000)
        return out.toString(Charsets.UTF_8.name())
    }

    private fun import(text: String, existing: List<PersonEntity> = emptyList(), existingTies: List<RelationshipEntity> = emptyList()): GedcomImporter.Plan {
        var n = 0
        return GedcomImporter.plan(GedcomReader.parse(text.removePrefix("${BOM}")), existing, existingTies, now = 5L, newId = { "new-${n++}" })
    }

    /** Ties as (from, to, kind) facts, which is what has to survive - row ids are new each time. */
    private fun facts(ties: List<RelationshipEntity>) =
        ties.map { Triple(it.fromId, it.toId, it.type) to it.customLabel }.toSet()

    @Test
    fun `the file is GEDCOM 5_5_1 in UTF-8, and says so`() {
        val text = export(people, ties)
        assertTrue(text.startsWith("${BOM}0 HEAD\r\n"))
        assertTrue("1 CHAR UTF-8" in text)
        assertTrue("2 VERS 5.5.1" in text)
        assertTrue(text.trimEnd().endsWith("0 TRLR"))
        assertTrue("every line within the standard's length", text.lines().all { it.length <= 255 })
    }

    @Test
    fun `only people with family go in`() {
        val plan = import(export(people, ties))
        assertEquals(listOf("ahmed", "fatima", "hamza", "sara", "lina", "karim", "nadia"), plan.people.map { it.id })
        assertTrue(plan.relationships.none { it.fromId == "omar" || it.toId == "omar" })
    }

    @Test
    fun `people come back as they were`() {
        val back = import(export(people, ties)).people.associateBy { it.id }

        assertEquals(ahmed.copy(createdAt = 5, updatedAt = 5), back["ahmed"])
        assertEquals(fatima.copy(createdAt = 5, updatedAt = 5), back["fatima"])
        // Pronouns have no place in GEDCOM, but the gender they imply does;
        // nor does "this is me", which is this phone's business only.
        assertEquals(
            hamza.copy(pronouns = "", gender = Gender.MAN, isMe = false, createdAt = 5, updatedAt = 5),
            back["hamza"],
        )
    }

    @Test
    fun `every family tie comes back, and so does every other tie between family`() {
        val plan = import(export(people, ties))
        val familyIds = plan.people.map { it.id }.toSet()
        val expected = ties.filter { it.fromId in familyIds && it.toId in familyIds }
        assertEquals(facts(expected), facts(plan.relationships))
    }

    @Test
    fun `a marriage keeps its date`() {
        val plan = import(export(people, ties))
        val married = plan.relationships.first { it.fromId == "hamza" && it.toId == "lina" && it.type == SPOUSE_OF }
        assertEquals(FuzzyDate(2018), married.start)
        val widowed = plan.relationships.first { it.type == WIDOWED_OF }
        assertEquals(FuzzyDate(1975, 6), widowed.start)
    }

    @Test
    fun `every new tie is stored both ways round, as the app keeps them`() {
        val plan = import(export(people, ties))
        for ((_, pair) in plan.relationships.groupBy { it.pairId }) {
            assertEquals(2, pair.size)
            val (a, b) = pair
            assertEquals(a.fromId, b.toId)
            assertEquals(a.type.inverse, b.type)
        }
    }

    @Test
    fun `reading the app's own file back adds nobody and no tie twice`() {
        val text = export(people, ties)
        val plan = import(text, existing = people, existingTies = ties)
        assertEquals(emptyList<PersonEntity>(), plan.people)
        assertEquals(emptyList<RelationshipEntity>(), plan.relationships)
        assertEquals(7, plan.found)
        assertEquals(7, plan.alreadyHere)
    }

    @Test
    fun `long notes are split under the line limit and put back exactly`() {
        val long = "word ".repeat(150).trim() + "\nsecond line with an @ sign\n\nafter a blank line"
        val person = ahmed.copy(notes = long)
        val text = export(listOf(person, fatima), tie(person, fatima, SPOUSE_OF))
        assertTrue(text.lines().all { it.length <= 255 })
        assertTrue("@@" in text)
        assertEquals(long, import(text).people.first { it.id == "ahmed" }.notes)
    }

    @Test
    fun `two parents nobody said were a couple do not come back as one`() {
        val child = PersonEntity(id = "child", displayName = "Yasmine")
        val ties = tie(ahmed, child, PARENT_OF) + tie(fatima, child, PARENT_OF)
        val plan = import(export(listOf(ahmed, fatima, child), ties))
        assertEquals(facts(ties), facts(plan.relationships))
    }

    @Test
    fun `another program's two parents with no events are partners`() {
        val text = "0 @I1@ INDI\n1 NAME A\n0 @I2@ INDI\n1 NAME B\n0 @F1@ FAM\n1 HUSB @I1@\n1 WIFE @I2@\n0 TRLR\n"
        assertEquals(listOf(RelationshipType.PARTNER_OF, RelationshipType.PARTNER_OF), import(text).relationships.map { it.type })
    }

    @Test
    fun `nobody with a family tie means nothing to write`() {
        val out = ByteArrayOutputStream()
        assertEquals(0, GedcomWriter.write(out, listOf(hamza, omar), tie(hamza, omar, FRIEND_OF), 0L))
    }

    // --- a file from another program ---------------------------------------

    private val foreign = """
        0 HEAD
        1 SOUR GRAMPS
        1 GEDC
        2 VERS 5.5.1
        1 CHAR UTF-8
        0 @I1@ INDI
        1 NAME Jean /Dupont/
        2 GIVN Jean
        2 SURN Dupont
        1 SEX M
        1 BIRT
        2 DATE ABT 1920
        1 DEAT
        2 DATE 3 FEB 1999
        1 OCCU Boulanger
        1 NOTE @N1@
        1 _UID 4F2A
        1 FAMS @F1@
        0 @I2@ INDI
        1 NAME Marie /Curie/
        1 SEX F
        1 CHR
        2 DATE 1922
        1 FAMS @F1@
        0 @I3@ INDI
        1 NAME Paul /Dupont/
        1 SEX M
        1 FAMC @F1@
        1 ASSO @I1@
        2 RELA Godfather
        0 @I4@ INDI
        1 NAME _____ /Dupont/
        1 FAMC @F1@
        0 @I5@ INDI
        1 NAME Léa
        1 FAMC @F2@
        0 @I6@ INDI
        1 NAME Hugo
        1 FAMC @F2@
        0 @F1@ FAM
        1 HUSB @I1@
        1 WIFE @I2@
        1 CHIL @I3@
        1 MARR
        2 DATE 1945
        1 DIV
        2 DATE 1960
        0 @F2@ FAM
        1 CHIL @I5@
        1 CHIL @I6@
        0 @N1@ NOTE Baked bread
        1 CONC  for the whole village.
        1 CONT Retired in 1980.
        0 TRLR
    """.trimIndent()

    @Test
    fun `a file from another program reads in`() {
        val plan = import(foreign)
        val byName = plan.people.associateBy { it.fullName }

        val jean = byName.getValue("Jean Dupont")
        assertEquals("ged-4F2A", jean.id)
        assertEquals(FuzzyDate(1920, approximate = true), jean.birth)
        assertEquals(FuzzyDate(1999, 2, 3), jean.death)
        assertEquals("Boulanger", jean.occupation)
        assertEquals("Baked bread for the whole village.\nRetired in 1980.", jean.notes)
        assertEquals(Gender.MAN, jean.gender)

        // Only a christening date: the birth, approximately.
        assertEquals(FuzzyDate(1922, approximate = true), byName.getValue("Marie Curie").birth)
        // A name nobody knew keeps the person, marked as unknown.
        assertTrue("? Dupont" in byName)
    }

    @Test
    fun `another program's families become this app's ties`() {
        val plan = import(foreign)
        val name = plan.people.associate { it.id to it.fullName }
        val said = plan.relationships.map { Triple(name.getValue(it.fromId), name.getValue(it.toId), it.type) }.toSet()

        // Paul is listed under the family, his sibling only on their own record.
        assertTrue(Triple("Jean Dupont", "Paul Dupont", PARENT_OF) in said)
        assertTrue(Triple("Marie Curie", "? Dupont", PARENT_OF) in said)
        // Married in 1945, divorced in 1960.
        val couple = plan.relationships.first { name[it.fromId] == "Jean Dupont" && name[it.toId] == "Marie Curie" }
        assertEquals(EX_PARTNER_OF, couple.type)
        assertEquals(FuzzyDate(1945), couple.start)
        assertEquals(FuzzyDate(1960), couple.end)
        // Children with no parents in the file are still each other's siblings.
        assertTrue(Triple("Léa", "Hugo", SIBLING_OF) in said)
        // A word the app does not know is kept as the tie's own label.
        val godfather = plan.relationships.first { it.type == CUSTOM && name[it.fromId] == "Jean Dupont" }
        assertEquals("Godfather", godfather.customLabel)
    }

    @Test
    fun `someone already here by name and birth date is matched and left alone`() {
        val mine = PersonEntity(id = "mine", displayName = "jean", lastName = "dupont", birth = FuzzyDate(1920, approximate = true), notes = "My notes")
        val plan = import(foreign, existing = listOf(mine))
        assertTrue(plan.people.none { it.fullName == "Jean Dupont" })
        assertEquals(1, plan.alreadyHere)
        // The new ties reach the person already here.
        assertTrue(plan.relationships.any { it.fromId == "mine" && it.type == PARENT_OF })
    }

    @Test
    fun `a name alone does not match - families repeat names`() {
        val namesake = PersonEntity(id = "other", displayName = "Jean", lastName = "Dupont")
        assertTrue(import(foreign, existing = listOf(namesake)).people.any { it.fullName == "Jean Dupont" })
    }

    @Test
    fun `an Arabic name is the Arabic spelling, a Latin one the main name, whichever comes first`() {
        val text = """
            0 @I1@ INDI
            1 NAME حمزة /التادلي/
            2 ROMN Hamza /Tadlaoui/
            0 @I2@ INDI
            1 NAME مريم
            0 TRLR
        """.trimIndent()
        val (romanised, arabicOnly) = import(text).people
        assertEquals("Hamza", romanised.displayName)
        assertEquals("Tadlaoui", romanised.lastName)
        assertEquals("حمزة", romanised.arabicName)
        assertEquals("التادلي", romanised.arabicLastName)
        // Only ever written in Arabic: that is the name.
        assertEquals("مريم", arabicOnly.displayName)
        assertEquals("", arabicOnly.arabicName)
    }

    // --- character sets ----------------------------------------------------

    @Test
    fun `ANSEL accents come before their letter and are put after it`() {
        // "Hélène Müller": E2 is the acute, E1 the grave and E8 the umlaut.
        val bytes = byteArrayOf(0x31, 0x20, 0x43, 0x48, 0x41, 0x52, 0x20, 0x41, 0x4E, 0x53, 0x45, 0x4C, 0x0A) +
            "0 @I1@ INDI\n1 NAME H".toByteArray() + byteArrayOf(0xE2.toByte(), 'e'.code.toByte()) +
            "l".toByteArray() + byteArrayOf(0xE1.toByte(), 'e'.code.toByte()) + "ne /M".toByteArray() +
            byteArrayOf(0xE8.toByte(), 'u'.code.toByte()) + "ller/\n".toByteArray()
        val text = GedcomReader.decode(bytes)
        assertTrue(text, "Hélène /Müller/" in text)
    }

    @Test
    fun `UTF-16 and the Windows code page are read too`() {
        val utf16 = "${BOM}0 HEAD\n1 CHAR UNICODE\n0 @I1@ INDI\n1 NAME Zoé\n".toByteArray(Charsets.UTF_16LE)
        assertTrue("Zoé" in GedcomReader.decode(utf16))

        val ansi = "0 HEAD\n1 CHAR ANSI\n0 @I1@ INDI\n1 NAME Zoé\n".toByteArray(charset("windows-1252"))
        assertTrue("Zoé" in GedcomReader.decode(ansi))

        // Nothing said, and not valid UTF-8: the Windows code page.
        val unsaid = "0 HEAD\n0 @I1@ INDI\n1 NAME Zoé\n".toByteArray(charset("windows-1252"))
        assertTrue("Zoé" in GedcomReader.decode(unsaid))
    }

    @Test
    fun `an escaped at sign is one at sign, and a pointer stays a pointer`() {
        val records = GedcomReader.parse("0 @I1@ INDI\n1 NOTE mail me @@ home\n1 FAMS @F1@\n")
        val person = records.single()
        assertEquals("mail me @ home", person.valueOf("NOTE"))
        assertEquals("@F1@", person.first("FAMS")!!.pointer)
    }
}
