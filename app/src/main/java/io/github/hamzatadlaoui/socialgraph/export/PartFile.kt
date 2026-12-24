package io.github.hamzatadlaoui.socialgraph.export

import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.FactEntity
import io.github.hamzatadlaoui.socialgraph.data.PersonDateEntity
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import org.json.JSONObject
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * What goes along with the names in a part of the graph. Everything but the
 * faces starts off: these are other people's lives, and the file is about to
 * leave the phone.
 */
data class Along(
    val photos: Boolean = true,
    /** Birth dates of the living, and since when couples are couples. */
    val birthdays: Boolean = false,
    /** Addresses and jobs. */
    val places: Boolean = false,
    /** Notes, nicknames, facts, a person's own dates, and ties given a name of their own. */
    val notes: Boolean = false,
)

/**
 * A few people and the ties between them, to send to somebody who has the app.
 *
 * Not a small backup, and made so that it can never be taken for one: its
 * records are under another name, so "Restore" - in this version and in every
 * older one - finds nothing in it to restore, rather than blanking out the
 * notes and birthdays that were left behind on purpose.
 *
 * What goes in is written out field by field in [part]. A field added to a
 * person one day stays home until somebody decides here that it may travel.
 */
object PartFile {

    const val ENTRY = "part.json"
    const val VERSION = 1

    /** Says nothing about who is in it: a file's name is on show in every chat and folder it passes through. */
    fun fileName(now: Long): String = Backup.fileName(now).removeSuffix(".zip") + "-part." + EXTENSION

    const val EXTENSION = "sgpart"

    /**
     * The people in [ids] and nothing that is only known through somebody
     * who is not. A tie needs both of its ends; events, files and tags stay
     * home altogether, being about more people than were ticked.
     */
    fun part(all: Contents, ids: Set<String>, along: Along, thisYear: Int): Contents {
        val chosen = all.people.filter { it.id in ids }
        val here = chosen.mapTo(HashSet()) { it.id }
        val living = chosen.filter { mayBeLiving(it, thisYear) }.mapTo(HashSet()) { it.id }

        return Contents(
            people = chosen.map { person ->
                PersonEntity(
                    id = person.id,
                    displayName = person.displayName,
                    lastName = person.lastName,
                    arabicName = person.arabicName,
                    arabicLastName = person.arabicLastName,
                    gender = person.effectiveGender,
                    photo = if (along.photos) person.photo else "",
                    birth = if (along.birthdays || person.id !in living) person.birth else FuzzyDate.Unknown,
                    death = person.death,
                    address = if (along.places) person.address else "",
                    occupation = if (along.places) person.occupation else "",
                    nickname = if (along.notes) person.nickname else "",
                    notes = if (along.notes) person.notes else "",
                )
            },
            relationships = all.relationships
                .filter { it.fromId in here && it.toId in here }
                .filter { along.notes || it.type != RelationshipType.CUSTOM }
                .map { tie ->
                    val dated = along.birthdays || (tie.fromId !in living && tie.toId !in living)
                    RelationshipEntity(
                        id = tie.id,
                        pairId = tie.pairId,
                        fromId = tie.fromId,
                        toId = tie.toId,
                        type = tie.type,
                        customLabel = if (along.notes) tie.customLabel else "",
                        start = if (dated) tie.start else FuzzyDate.Unknown,
                        end = if (dated) tie.end else FuzzyDate.Unknown,
                        notes = if (along.notes) tie.notes else "",
                    )
                },
            facts = if (!along.notes) emptyList() else all.facts.filter { it.personId in here }.map {
                FactEntity(id = it.id, personId = it.personId, category = it.category, text = it.text)
            },
            personDates = if (!along.notes) emptyList() else all.personDates.filter { it.personId in here }.map {
                PersonDateEntity(id = it.id, personId = it.personId, label = it.label, date = it.date, yearly = it.yearly)
            },
        )
    }

    /** Nobody is taken for dead for want of a date: unknown counts as living, and so does anyone under 110. */
    fun mayBeLiving(person: PersonEntity, thisYear: Int): Boolean =
        !person.death.isKnown && (person.birth.year?.let { thisYear - it < OLDEST } ?: true)

    /**
     * Writes [rows], as [part] made them. [picture] hands over a face as a
     * small picture drawn afresh - which leaves behind where and with what it
     * was taken - or null when there is none to be had. Each goes in under a
     * new name: the old one would be the same in every file ever sent.
     */
    fun write(out: OutputStream, rows: Contents, picture: (String) -> ByteArray?) {
        ZipOutputStream(out.buffered()).use { zip ->
            fun entry(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            val people = rows.people.map { person ->
                val face = person.photo.takeIf { it.isNotEmpty() }?.let(picture) ?: return@map person.copy(photo = "")
                val name = "${UUID.randomUUID()}.jpg"
                entry(Backup.PHOTOS_ENTRY + name, face)
                person.copy(photo = name)
            }
            val json = Backup.toJson(Contents(people, rows.relationships, facts = rows.facts, personDates = rows.personDates))
            json.remove("version")
            entry(ENTRY, json.put(KEY_VERSION, VERSION).toString().toByteArray())
        }
    }

    /**
     * Reads one back. Whatever the file claims, nobody in it is "you" or a
     * favourite, and it holds people and the ties between them and nothing else.
     */
    fun from(json: JSONObject): Backup.Read {
        if (json.optInt(KEY_VERSION) > VERSION) return Backup.Read.TooNew
        val rows = Backup.contentsFrom(json)
        if (rows.people.isEmpty() || rows.people.size > MOST_PEOPLE) return Backup.Read.NotOurs
        return Backup.Read.Part(
            Contents(
                people = rows.people.map {
                    it.copy(
                        displayName = it.displayName.take(NAME),
                        lastName = it.lastName.take(NAME),
                        arabicName = it.arabicName.take(NAME),
                        arabicLastName = it.arabicLastName.take(NAME),
                        nickname = it.nickname.take(NAME),
                        pronouns = it.pronouns.take(NAME),
                        occupation = it.occupation.take(NAME),
                        address = it.address.take(TEXT),
                        notes = it.notes.take(TEXT),
                        isMe = false,
                        isFavourite = false,
                        createdAt = 0,
                        updatedAt = 0,
                    )
                },
                relationships = rows.relationships.map { it.copy(customLabel = it.customLabel.take(NAME), notes = it.notes.take(TEXT)) },
                facts = rows.facts.map { it.copy(category = it.category.take(NAME), text = it.text.take(TEXT)) },
                personDates = rows.personDates.map { it.copy(label = it.label.take(NAME)) },
            ),
        )
    }

    private const val KEY_VERSION = "partVersion"
    private const val OLDEST = 110
    private const val MOST_PEOPLE = 5_000

    /** Longer than any name, and any note: what a phone can still draw. */
    private const val NAME = 200
    private const val TEXT = 20_000
}
