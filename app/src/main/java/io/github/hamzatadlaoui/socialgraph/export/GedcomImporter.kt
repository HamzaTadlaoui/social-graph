package io.github.hamzatadlaoui.socialgraph.export

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import java.util.Locale
import java.util.UUID

/**
 * Works out what a GEDCOM file adds to the people already here, without
 * touching any of them.
 *
 * Someone in the file is the same as someone here when:
 * - the file is one this app wrote, and carries their id ([GedcomWriter.ID_TYPE]);
 * - the program that wrote it gave them a lasting id (`_UID`) and an earlier
 *   import of the same file already brought them in; or
 * - name and birth date are the same, the birth date known. Name alone is
 *   not enough: a family can have three Mohameds.
 *
 * Those people are left exactly as they are here, since the file knows less
 * about them than the app does (no photos, facts or documents). What the file
 * adds is everyone else, and every tie that is not already recorded - which
 * may be a tie between two people who were both here already.
 */
object GedcomImporter {

    data class Plan(
        /** New people, to add. */
        val people: List<PersonEntity>,
        /** New ties, both rows of each. */
        val relationships: List<RelationshipEntity>,
        /** How many people the file holds. */
        val found: Int,
        /** How many of them were here already. */
        val alreadyHere: Int,
    )

    fun plan(
        records: List<GedcomNode>,
        existingPeople: List<PersonEntity>,
        existingTies: List<RelationshipEntity>,
        now: Long,
        newId: () -> String = { UUID.randomUUID().toString() },
    ): Plan {
        val notes = records.filter { it.tag == "NOTE" && it.xref != null }.associate { it.xref!! to it.text() }
        val existingById = existingPeople.associateBy { it.id }
        val existingByNameAndBirth = existingPeople
            .filter { it.birth.isKnown }
            .associateBy { nameKey(it) to it.birth.store() }

        // Who each INDI is here: an existing id, or a new person.
        val idOf = mutableMapOf<String, String>()
        val added = mutableListOf<PersonEntity>()
        val taken = existingById.keys.toMutableSet()
        var alreadyHere = 0
        val individuals = records.filter { it.tag == "INDI" && it.xref != null }

        for (record in individuals) {
            val person = personFrom(record, notes, now)
            val lasting = lastingId(record)
            val match = lasting?.let { existingById[it] }
                ?: existingByNameAndBirth[nameKey(person) to person.birth.store()]?.takeIf { person.birth.isKnown }
            if (match != null) {
                idOf[record.xref!!] = match.id
                alreadyHere++
                continue
            }
            val id = lasting?.takeIf { it !in taken } ?: newId()
            taken += id
            idOf[record.xref!!] = id
            added += person.copy(id = id)
        }

        val ties = Ties(existingTies, newId)

        // Families: parents to children, and the couple between the parents.
        val families = records.filter { it.tag == "FAM" && it.xref != null }
        val spouseIn = linksBy(individuals, "FAMS")
        val childIn = linksBy(individuals, "FAMC")
        val orphanSiblings = mutableListOf<List<String>>()
        for (family in families) {
            val members = membersOf(family, spouseIn[family.xref].orEmpty(), childIn[family.xref].orEmpty())
            val parents = members.parents.mapNotNull { idOf[it] }.distinct()
            val children = members.children.mapNotNull { idOf[it] }.distinct()

            for (parent in parents) {
                for (child in children) ties.add(parent, child, RelationshipType.PARENT_OF)
            }
            if (parents.size == 2) {
                coupleOf(family)?.let { (type, start, end) ->
                    ties.addCouple(parents[0], parents[1], type, start, end, notesOf(family, notes))
                }
            }
            if (parents.isEmpty() && children.size >= 2) orphanSiblings += children
        }

        // Associations: friends, coworkers, twins, siblings on one side.
        for (record in individuals) {
            val here = idOf[record.xref!!] ?: continue
            for (asso in record.all("ASSO")) {
                val there = asso.pointer?.let { idOf[it] } ?: continue
                val label = asso.valueOf("RELA").trim()
                val (type, custom) = associationType(label)
                // "There is [label] to here": the row reads from there.
                ties.add(there, here, type, customLabel = custom, notes = notesOf(asso, notes))
            }
        }

        // Last, so twins already said to be twins are not also made plain siblings.
        for (children in orphanSiblings) {
            for (i in children.indices) {
                for (j in i + 1 until children.size) {
                    if (!ties.between(children[i], children[j], SIBLINGS)) {
                        ties.add(children[i], children[j], RelationshipType.SIBLING_OF)
                    }
                }
            }
        }

        return Plan(added, ties.added, individuals.size, alreadyHere)
    }

    private val COUPLES = setOf(
        RelationshipType.SPOUSE_OF, RelationshipType.PARTNER_OF, RelationshipType.FIANCE_OF,
        RelationshipType.EX_PARTNER_OF, RelationshipType.WIDOWED_OF,
    )
    private val SIBLINGS = setOf(RelationshipType.SIBLING_OF, RelationshipType.TWIN_OF)

    /** The ties recorded so far, and the ones this import adds. */
    private class Ties(existing: List<RelationshipEntity>, private val newId: () -> String) {
        private val known = existing.mapTo(mutableSetOf()) { Triple(it.fromId, it.toId, it.type) }
        val added = mutableListOf<RelationshipEntity>()

        fun between(a: String, b: String, types: Set<RelationshipType>): Boolean =
            types.any { Triple(a, b, it) in known || Triple(b, a, it) in known }

        fun add(
            from: String,
            to: String,
            type: RelationshipType,
            start: FuzzyDate = FuzzyDate.Unknown,
            end: FuzzyDate = FuzzyDate.Unknown,
            notes: String = "",
            customLabel: String = "",
        ) {
            if (from == to || Triple(from, to, type) in known) return
            val forward = RelationshipEntity(
                id = newId(),
                pairId = newId(),
                fromId = from,
                toId = to,
                type = type,
                customLabel = customLabel,
                start = start,
                end = end,
                notes = notes,
            )
            val back = forward.inverse(newId())
            added += forward
            added += back
            known += Triple(forward.fromId, forward.toId, forward.type)
            known += Triple(back.fromId, back.toId, back.type)
        }

        /** A couple already recorded as any kind of couple is left as it is. */
        fun addCouple(a: String, b: String, type: RelationshipType, start: FuzzyDate, end: FuzzyDate, notes: String) {
            if (!between(a, b, COUPLES)) add(a, b, type, start, end, notes)
        }
    }

    private data class Members(val parents: List<String>, val children: List<String>)

    /**
     * A family's people, from the family record and - for files that only
     * fill in one side - from each person's own FAMS and FAMC lines.
     */
    private fun membersOf(family: GedcomNode, spouses: List<String>, kids: List<String>): Members {
        val parents = (family.all("HUSB") + family.all("WIFE")).mapNotNull { it.pointer }.toMutableList()
        val children = family.all("CHIL").mapNotNull { it.pointer }.toMutableList()
        for (person in spouses) if (parents.size < 2 && person !in parents) parents += person
        for (person in kids) if (person !in children) children += person
        return Members(parents, children)
    }

    /** Family id to the people whose own record names it under [tag] (FAMS or FAMC). */
    private fun linksBy(individuals: List<GedcomNode>, tag: String): Map<String, List<String>> {
        val links = mutableMapOf<String, MutableList<String>>()
        for (person in individuals) {
            for (link in person.all(tag)) {
                val family = link.pointer ?: continue
                links.getOrPut(family) { mutableListOf() } += person.xref!!
            }
        }
        return links
    }

    /**
     * What kind of couple a family's two parents are. This app's own files
     * say exactly ([GedcomWriter.TIE_TAG]); for anyone else's, a divorce
     * makes them former partners, a marriage spouses, an engagement fiancés,
     * and nothing at all simply partners. Null when this app's own file says
     * the two were never recorded as a couple.
     */
    private fun coupleOf(family: GedcomNode): Triple<RelationshipType, FuzzyDate, FuzzyDate>? {
        val married = family.first("MARR")
        val engaged = family.first("ENGA")
        val divorced = family.first("DIV") ?: family.first("ANUL")
        val tag = family.valueOf(GedcomWriter.TIE_TAG).trim()
        if (tag == GedcomWriter.NO_COUPLE) return null
        val said = RelationshipType.fromName(tag)?.takeIf { it in COUPLES }
        val type = said ?: when {
            divorced != null -> RelationshipType.EX_PARTNER_OF
            married != null -> RelationshipType.SPOUSE_OF
            engaged != null -> RelationshipType.FIANCE_OF
            else -> RelationshipType.PARTNER_OF
        }
        val start = GedcomDates.parse((if (type == RelationshipType.FIANCE_OF) engaged else married ?: engaged)?.valueOf("DATE"))
        val end = GedcomDates.parse(divorced?.valueOf("DATE"))
        return Triple(type, start, end)
    }

    /** An association's words back to a kind of tie; anything else is kept as its own label. */
    private fun associationType(label: String): Pair<RelationshipType, String> {
        val type = when (label.lowercase(Locale.ROOT)) {
            "friend" -> RelationshipType.FRIEND_OF
            "coworker", "co-worker", "colleague" -> RelationshipType.COWORKER_OF
            "employer", "boss" -> RelationshipType.EMPLOYER_OF
            "employee" -> RelationshipType.EMPLOYEE_OF
            "neighbour", "neighbor" -> RelationshipType.NEIGHBOUR_OF
            "acquaintance", "" -> RelationshipType.KNOWS
            "sibling", "brother", "sister" -> RelationshipType.SIBLING_OF
            "twin" -> RelationshipType.TWIN_OF
            else -> return RelationshipType.CUSTOM to label
        }
        return type to ""
    }

    /** The id the file's own program keeps for someone, if it keeps one. */
    private fun lastingId(record: GedcomNode): String? {
        record.all("REFN").firstOrNull { it.valueOf("TYPE").equals(GedcomWriter.ID_TYPE, ignoreCase = true) }
            ?.value?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { return it }
        return record.valueOf("_UID").trim().takeIf { it.isNotEmpty() }?.let { "ged-$it" }
    }

    private fun personFrom(record: GedcomNode, notes: Map<String, String>, now: Long): PersonEntity {
        // Every spelling of the name: each NAME, and the romanised or
        // phonetic forms some programs put under one.
        val names = record.all("NAME").flatMap { listOf(it) + it.all("ROMN") + it.all("FONE") }.map { parseName(it) }
        val latin = names.firstOrNull { !it.isArabic && !it.isEmpty }
        val arabic = names.firstOrNull { it.isArabic }
        val main = latin ?: arabic ?: Name("", "", "")

        val birth = record.first("BIRT")?.valueOf("DATE")?.let { GedcomDates.parse(it) }?.takeIf { it.isKnown }
            ?: approximately(record.first("CHR") ?: record.first("BAPM"))
        val death = record.first("DEAT")?.valueOf("DATE")?.let { GedcomDates.parse(it) }?.takeIf { it.isKnown }
            ?: approximately(record.first("BURI") ?: record.first("CREM"))
        val residence = record.first("RESI")
        val address = residence?.first("ADDR")?.let { addressOf(it) }.orEmpty()
            .ifEmpty { residence?.valueOf("PLAC").orEmpty() }

        return PersonEntity(
            displayName = main.given.ifEmpty { "?" },
            lastName = main.surname,
            arabicName = if (latin != null && arabic != null) arabic.given else "",
            arabicLastName = if (latin != null && arabic != null) arabic.surname else "",
            nickname = main.nickname,
            notes = notesOf(record, notes),
            birth = birth,
            death = death,
            gender = when (record.valueOf("SEX").trim().uppercase(Locale.ROOT)) {
                "M" -> Gender.MAN
                "F" -> Gender.WOMAN
                else -> Gender.UNKNOWN
            },
            address = address,
            occupation = record.first("OCCU")?.text()?.trim().orEmpty(),
            createdAt = now,
            updatedAt = now,
        )
    }

    /** A christening or burial date, standing in - approximately - for a birth or death nobody wrote down. */
    private fun approximately(event: GedcomNode?): FuzzyDate {
        val date = GedcomDates.parse(event?.valueOf("DATE"))
        return if (date.isKnown) date.copy(approximate = true) else FuzzyDate.Unknown
    }

    private fun addressOf(addr: GedcomNode): String {
        val text = addr.text().trim()
        if (text.isNotEmpty()) return text
        return listOf("ADR1", "ADR2", "CITY", "STAE", "POST", "CTRY")
            .map { addr.valueOf(it).trim() }
            .filter { it.isNotEmpty() }
            .joinToString(", ")
    }

    /** Every NOTE under [node], whether written out there or pointing at a note record. */
    private fun notesOf(node: GedcomNode, notes: Map<String, String>): String =
        node.all("NOTE")
            .map { note -> note.pointer?.let { notes[it] } ?: note.text() }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")

    private data class Name(val given: String, val surname: String, val nickname: String) {
        val isEmpty: Boolean get() = given.isEmpty() && surname.isEmpty()
        val isArabic: Boolean get() = (given + surname).any { it.isArabicLetter() }
    }

    /**
     * "Given /Surname/ Suffix", with GIVN, SURN and NICK lines winning over
     * what the name line says when a program wrote them.
     */
    private fun parseName(node: GedcomNode): Name {
        val text = node.value.trim()
        val slash = text.indexOf('/')
        val (given, surname) = if (slash < 0) {
            text to ""
        } else {
            val close = text.indexOf('/', slash + 1).let { if (it < 0) text.length else it }
            val before = text.substring(0, slash).trim()
            val inside = text.substring(slash + 1, close).trim()
            val after = if (close < text.length) text.substring(close + 1).trim() else ""
            before to listOf(inside, after).filter { it.isNotEmpty() }.joinToString(" ")
        }
        return Name(
            given = node.valueOf("GIVN").trim().ifEmpty { given }.cleaned(),
            surname = node.valueOf("SURN").trim().ifEmpty { surname }.cleaned(),
            nickname = node.valueOf("NICK").trim(),
        )
    }

    /** Placeholders other programs write for a name nobody knows. */
    private fun String.cleaned(): String =
        if (this == "?" || all { it == '_' } || equals("unknown", ignoreCase = true) || this == "NN") "" else this

    private fun Char.isArabicLetter(): Boolean =
        code in 0x0600..0x06FF || code in 0x0750..0x077F || code in 0x08A0..0x08FF ||
            code in 0xFB50..0xFDFF || code in 0xFE70..0xFEFC

    private fun nameKey(person: PersonEntity): String =
        "${person.displayName.trim()} ${person.lastName.trim()}".lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
}
