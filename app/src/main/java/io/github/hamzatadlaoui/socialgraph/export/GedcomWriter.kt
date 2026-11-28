package io.github.hamzatadlaoui.socialgraph.export

import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import java.io.OutputStream
import java.io.Writer
import java.util.Calendar
import java.util.TimeZone

/**
 * The family as a GEDCOM 5.5.1 file - the format every family-tree program
 * (Gramps, Geneanet, MyHeritage, FamilySearch...) reads and writes.
 *
 * GEDCOM does not store ties the way this app does. It has *families*: a
 * couple, and the children they had. So parents who share children become one
 * family, a couple with none becomes a family of two, and a child of one
 * parent alone is a family with one. Siblings come from sharing a family;
 * two siblings whose parents nobody has recorded get a family of their own
 * with no parents in it, which is how GEDCOM says exactly that.
 *
 * Only people with at least one family tie go in: this is a family tree, and
 * friends and coworkers do not belong on a genealogy site. Ties of any other
 * kind between two people who *are* in it - cousins who also work together -
 * are kept as GEDCOM associations, as are twins, which GEDCOM has no other
 * word for.
 *
 * Every person carries the app's own id (`REFN ... TYPE SocialGraph`), so a
 * file this app wrote can be read back in without anyone appearing twice.
 */
object GedcomWriter {

    /** What `REFN`'s `TYPE` says when the number is this app's own id. */
    const val ID_TYPE = "SocialGraph"

    /** A family's tie kind exactly, for this app reading its own file back; others ignore it. */
    const val TIE_TAG = "_SGTIE"

    /** [TIE_TAG]'s value for two parents with no tie between them recorded. */
    const val NO_COUPLE = "NONE"

    fun fileName(now: Long): String {
        val day = Calendar.getInstance().apply { timeInMillis = now }
        return "social-graph-family-%04d-%02d-%02d.ged".format(
            day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH),
        )
    }

    /** Writes the file, handing back how many people went in. */
    fun write(
        out: OutputStream,
        people: List<PersonEntity>,
        relationships: List<RelationshipEntity>,
        now: Long,
    ): Int {
        val writer = out.bufferedWriter(Charsets.UTF_8)
        val count = write(writer, people, relationships, now)
        writer.flush()
        return count
    }

    fun write(writer: Writer, people: List<PersonEntity>, relationships: List<RelationshipEntity>, now: Long): Int {
        val tree = FamilyLayout.of(people, relationships)
        val lines = Lines(writer)

        // A byte order mark: optional for UTF-8, but it is how some Windows
        // programs tell UTF-8 from their own code page.
        writer.write(0xFEFF)
        header(lines, people.firstOrNull { it.isMe }, now)

        val xref = tree.people.withIndex().associate { (i, person) -> person.id to "@I${i + 1}@" }
        val familyXref = tree.families.indices.map { "@F${it + 1}@" }

        for (person in tree.people) {
            individual(lines, person, xref, tree, familyXref)
        }
        for ((i, family) in tree.families.withIndex()) {
            family(lines, familyXref[i], family, xref)
        }

        lines.line(0, "TRLR")
        return tree.people.size
    }

    private fun header(lines: Lines, me: PersonEntity?, now: Long) {
        lines.line(0, "HEAD")
        lines.line(1, "SOUR", "SOCIAL_GRAPH")
        lines.line(2, "NAME", "Social Graph")
        lines.line(1, "DATE", today(now))
        lines.line(1, "SUBM", xref = null, pointer = "@U1@")
        lines.line(1, "GEDC")
        lines.line(2, "VERS", "5.5.1")
        lines.line(2, "FORM", "LINEAGE-LINKED")
        lines.line(1, "CHAR", "UTF-8")
        lines.line(0, "SUBM", xref = "@U1@")
        lines.line(1, "NAME", me?.fullName?.takeIf { it.isNotBlank() } ?: "Social Graph")
    }

    private fun individual(
        lines: Lines,
        person: PersonEntity,
        xref: Map<String, String>,
        tree: FamilyLayout,
        familyXref: List<String>,
    ) {
        lines.line(0, "INDI", xref = xref.getValue(person.id))
        name(lines, person.displayName, person.lastName, nickname = person.nickname)
        if (person.arabicName.isNotBlank() || person.arabicLastName.isNotBlank()) {
            // The same person's name in Arabic script, as a second name. Each
            // part only if it was given: a Latin first name does not belong
            // in it, even when only the family name has an Arabic spelling.
            name(lines, person.arabicName, person.arabicLastName, type = "aka")
        }
        when (person.effectiveGender) {
            Gender.MAN -> lines.line(1, "SEX", "M")
            Gender.WOMAN -> lines.line(1, "SEX", "F")
            Gender.UNKNOWN -> Unit
        }
        event(lines, "BIRT", person.birth, always = false)
        event(lines, "DEAT", person.death, always = false)
        if (person.occupation.isNotBlank()) lines.text(1, "OCCU", person.occupation)
        if (person.address.isNotBlank()) {
            lines.line(1, "RESI")
            lines.text(2, "ADDR", person.address)
        }
        if (person.notes.isNotBlank()) lines.text(1, "NOTE", person.notes)

        lines.line(1, "REFN", person.id)
        lines.line(2, "TYPE", ID_TYPE)

        for (tie in tree.associations[person.id].orEmpty()) {
            lines.line(1, "ASSO", pointer = xref.getValue(tie.fromId))
            lines.text(2, "RELA", associationLabel(tie))
            if (tie.notes.isNotBlank()) lines.text(2, "NOTE", tie.notes)
        }
        for ((i, family) in tree.families.withIndex()) {
            if (person.id in family.children) lines.line(1, "FAMC", pointer = familyXref[i])
        }
        for ((i, family) in tree.families.withIndex()) {
            if (person.id in family.parents) lines.line(1, "FAMS", pointer = familyXref[i])
        }
    }

    private fun name(lines: Lines, given: String, surname: String, nickname: String = "", type: String? = null) {
        // A slash is what marks the surname inside a GEDCOM name; it cannot be part of one.
        val first = given.replace('/', ' ').trim()
        val last = surname.replace('/', ' ').trim()
        lines.text(1, "NAME", if (last.isEmpty()) first else "$first /$last/".trim())
        if (type != null) lines.line(2, "TYPE", type)
        if (first.isNotEmpty()) lines.text(2, "GIVN", first)
        if (last.isNotEmpty()) lines.text(2, "SURN", last)
        if (nickname.isNotBlank()) lines.text(2, "NICK", nickname.trim())
    }

    /** An event with its date when known; with [always], "it happened" (`Y`) when not. */
    private fun event(lines: Lines, tag: String, date: FuzzyDate, always: Boolean) {
        val written = GedcomDates.format(date)
        when {
            written != null -> {
                lines.line(1, tag)
                lines.line(2, "DATE", written)
            }
            always -> lines.line(1, tag, "Y")
        }
    }

    private fun family(lines: Lines, xref: String, family: FamilyLayout.Family, people: Map<String, String>) {
        lines.line(0, "FAM", xref = xref)
        family.husband?.let { lines.line(1, "HUSB", pointer = people.getValue(it)) }
        family.wife?.let { lines.line(1, "WIFE", pointer = people.getValue(it)) }
        for (child in family.children) lines.line(1, "CHIL", pointer = people.getValue(child))

        val couple = family.couple
        if (couple == null) {
            // Two parents nobody has said are a couple: say so, or reading
            // the file back would make them partners.
            if (family.parents.size == 2) lines.line(1, TIE_TAG, NO_COUPLE)
            return
        }
        when (couple.type) {
            RelationshipType.SPOUSE_OF, RelationshipType.WIDOWED_OF -> event(lines, "MARR", couple.start, always = true)
            RelationshipType.FIANCE_OF -> event(lines, "ENGA", couple.start, always = true)
            RelationshipType.EX_PARTNER_OF -> event(lines, "DIV", couple.end, always = true)
            else -> Unit
        }
        if (couple.notes.isNotBlank()) lines.text(1, "NOTE", couple.notes)
        lines.line(1, TIE_TAG, couple.type.name)
    }

    /**
     * What the person at the other end of the association is to this one,
     * in words another program can show as they are. Read back by
     * [GedcomImporter], which knows these words.
     */
    fun associationLabel(tie: RelationshipEntity): String = when (tie.type) {
        RelationshipType.FRIEND_OF -> "Friend"
        RelationshipType.COWORKER_OF -> "Coworker"
        RelationshipType.EMPLOYER_OF -> "Employer"
        RelationshipType.EMPLOYEE_OF -> "Employee"
        RelationshipType.NEIGHBOUR_OF -> "Neighbour"
        RelationshipType.KNOWS -> "Acquaintance"
        RelationshipType.SIBLING_OF -> "Sibling"
        RelationshipType.TWIN_OF -> "Twin"
        RelationshipType.CUSTOM -> tie.customLabel.trim().ifEmpty { "Other" }
        // Never written as an association; named anyway so nothing is ever blank.
        else -> tie.type.name.lowercase().replace('_', ' ')
    }

    private fun today(now: Long): String {
        val day = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = now }
        return GedcomDates.format(
            FuzzyDate(day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH)),
        )!!
    }

    /** GEDCOM lines, with long text split so that no line runs past the standard's 255 characters. */
    private class Lines(private val out: Writer) {

        fun line(level: Int, tag: String, value: String? = null, xref: String? = null, pointer: String? = null) {
            out.write(level.toString())
            if (xref != null) out.write(" $xref")
            out.write(" $tag")
            when {
                pointer != null -> out.write(" $pointer")
                !value.isNullOrEmpty() -> out.write(" ${escape(value)}")
            }
            out.write("\r\n")
        }

        /** [text] over as many lines as it takes: CONT for each line break, CONC for each long line. */
        fun text(level: Int, tag: String, text: String) {
            val paragraphs = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
            for ((p, paragraph) in paragraphs.withIndex()) {
                for ((c, chunk) in chunks(paragraph).withIndex()) {
                    when {
                        p == 0 && c == 0 -> line(level, tag, chunk)
                        c == 0 -> line(level + 1, "CONT", chunk)
                        else -> line(level + 1, "CONC", chunk)
                    }
                }
            }
        }

        private fun escape(value: String) = value.replace("@", "@@")

        companion object {
            private const val MAX = 200

            /**
             * Splits a long line where neither side of the cut is a space -
             * some readers trim the ends of a CONC line - and never inside a
             * character that takes two UTF-16 units.
             */
            fun chunks(line: String): List<String> {
                if (line.length <= MAX) return listOf(line)
                val parts = mutableListOf<String>()
                var start = 0
                while (line.length - start > MAX) {
                    var cut = start + MAX
                    while (cut > start + 1 &&
                        (line[cut - 1].isWhitespace() || line[cut].isWhitespace() || line[cut].isLowSurrogate())
                    ) {
                        cut--
                    }
                    if (cut <= start + 1) cut = start + MAX
                    parts += line.substring(start, cut)
                    start = cut
                }
                parts += line.substring(start)
                return parts
            }
        }
    }
}

/**
 * The ties of a database turned into GEDCOM's families and associations -
 * the part of [GedcomWriter] worth testing on its own.
 */
class FamilyLayout private constructor(
    val people: List<PersonEntity>,
    val families: List<Family>,
    /** By the person they are written under: ties whose [RelationshipEntity.fromId] is the other end. */
    val associations: Map<String, List<RelationshipEntity>>,
) {
    /** [parents] are one or two people; [couple] is the tie between two of them, if there is one. */
    data class Family(
        val parents: List<String>,
        val children: List<String>,
        val couple: RelationshipEntity?,
        val husband: String?,
        val wife: String?,
    )

    companion object {
        private val COUPLES = listOf(
            RelationshipType.SPOUSE_OF,
            RelationshipType.WIDOWED_OF,
            RelationshipType.PARTNER_OF,
            RelationshipType.FIANCE_OF,
            RelationshipType.EX_PARTNER_OF,
        )

        fun of(everyone: List<PersonEntity>, relationships: List<RelationshipEntity>): FamilyLayout {
            val byId = everyone.associateBy { it.id }
            val ties = relationships.filter { it.fromId in byId && it.toId in byId && it.fromId != it.toId }

            val inFamily = ties.filter { it.type.isFamily }.flatMap { listOf(it.fromId, it.toId) }.toSet()
            val people = everyone.filter { it.id in inFamily }

            // Who each person's parents are, from either row of the pair.
            val parentsOf = mutableMapOf<String, MutableSet<String>>()
            for (tie in ties) {
                when (tie.type) {
                    RelationshipType.PARENT_OF -> parentsOf.getOrPut(tie.toId) { linkedSetOf() } += tie.fromId
                    RelationshipType.CHILD_OF -> parentsOf.getOrPut(tie.fromId) { linkedSetOf() } += tie.toId
                    else -> Unit
                }
            }

            // One couple tie per two people, the most lasting kind first.
            val couples = linkedMapOf<Set<String>, RelationshipEntity>()
            for (type in COUPLES) {
                for (tie in ties.filter { it.type == type }) {
                    couples.putIfAbsent(setOf(tie.fromId, tie.toId), tie)
                }
            }

            val families = linkedMapOf<Set<String>, MutableList<String>>()
            for (person in people) {
                val parents = parentsOf[person.id] ?: continue
                for (group in parentGroups(parents.toList(), couples.keys)) {
                    families.getOrPut(group) { mutableListOf() } += person.id
                }
            }
            for (pair in couples.keys) families.getOrPut(pair) { mutableListOf() }

            // Siblings: shared parents already say it. Where neither has any
            // parent recorded, a family with no parents says it instead; where
            // only one has, an association does, rather than handing the other
            // a parent nobody gave them.
            val associations = mutableMapOf<String, MutableList<RelationshipEntity>>()
            fun associate(tie: RelationshipEntity) {
                associations.getOrPut(tie.toId) { mutableListOf() } += tie
            }
            val orphanSiblings = UnionFind()
            val seenPairs = mutableSetOf<String>()
            for (tie in ties) {
                if (!seenPairs.add(tie.pairId)) continue
                when (tie.type) {
                    RelationshipType.PARENT_OF, RelationshipType.CHILD_OF -> Unit
                    in COUPLES -> Unit
                    RelationshipType.SIBLING_OF, RelationshipType.TWIN_OF -> {
                        val a = parentsOf[tie.fromId].orEmpty()
                        val b = parentsOf[tie.toId].orEmpty()
                        val noParents = a.isEmpty() && b.isEmpty()
                        val shareParent = (a intersect b).isNotEmpty()
                        if (noParents) orphanSiblings.join(tie.fromId, tie.toId)
                        // Twins are only siblings to GEDCOM, so the word
                        // survives as an association - as does a sibling
                        // with parents on one side only.
                        if (tie.type == RelationshipType.TWIN_OF || (!noParents && !shareParent)) associate(tie)
                    }
                    // Friends and coworkers outside the family stay out of the file.
                    else -> if (tie.fromId in inFamily && tie.toId in inFamily) associate(tie)
                }
            }

            val built = families.map { (parents, children) ->
                val pair = parents.toList()
                val (husband, wife) = roles(pair.map { byId.getValue(it) })
                Family(
                    parents = pair,
                    children = children,
                    couple = if (pair.size == 2) couples[parents] else null,
                    husband = husband,
                    wife = wife,
                )
            } + orphanSiblings.groups().filter { it.size >= 2 }.map { group ->
                Family(parents = emptyList(), children = group, couple = null, husband = null, wife = null)
            }

            return FamilyLayout(people, built, associations)
        }

        /**
         * A child's parents in twos, as GEDCOM wants them. Almost always there
         * are one or two; with more - a parent and a step-parent each side -
         * the ones who are a couple go together and the rest stand alone.
         */
        private fun parentGroups(parents: List<String>, couples: Set<Set<String>>): List<Set<String>> {
            if (parents.size <= 2) return listOf(parents.toSet())
            val left = parents.toMutableList()
            val groups = mutableListOf<Set<String>>()
            while (left.isNotEmpty()) {
                val first = left.removeAt(0)
                val partner = left.firstOrNull { setOf(first, it) in couples }
                if (partner != null) {
                    left.remove(partner)
                    groups += setOf(first, partner)
                } else {
                    groups += setOf(first)
                }
            }
            return groups
        }

        /**
         * GEDCOM 5.5.1 calls a family's parents HUSB and WIFE. The woman is
         * WIFE and anyone else HUSB; two people of the same or unknown
         * gender are written in the order they came.
         */
        private fun roles(parents: List<PersonEntity>): Pair<String?, String?> = when (parents.size) {
            0 -> null to null
            1 -> parents[0].let { if (it.effectiveGender == Gender.WOMAN) null to it.id else it.id to null }
            else -> {
                val (a, b) = parents
                if (a.effectiveGender == Gender.WOMAN && b.effectiveGender != Gender.WOMAN) b.id to a.id else a.id to b.id
            }
        }
    }

    /** Groups people joined two at a time, in the order they were first seen. */
    private class UnionFind {
        private val parent = linkedMapOf<String, String>()

        private fun root(id: String): String {
            var at = parent.getOrPut(id) { id }
            while (at != parent.getValue(at)) at = parent.getValue(at)
            return at
        }

        fun join(a: String, b: String) {
            val ra = root(a)
            val rb = root(b)
            if (ra != rb) parent[rb] = ra
        }

        fun groups(): List<List<String>> = parent.keys.groupBy { root(it) }.values.toList()
    }
}
