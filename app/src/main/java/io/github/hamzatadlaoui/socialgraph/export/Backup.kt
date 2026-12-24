package io.github.hamzatadlaoui.socialgraph.export

import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.DocumentEntity
import io.github.hamzatadlaoui.socialgraph.data.DocumentStore
import io.github.hamzatadlaoui.socialgraph.data.DocumentTagEntity
import io.github.hamzatadlaoui.socialgraph.data.EventAttendeeEntity
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.EventPhotoEntity
import io.github.hamzatadlaoui.socialgraph.data.FactEntity
import io.github.hamzatadlaoui.socialgraph.data.FileName
import io.github.hamzatadlaoui.socialgraph.data.PersonDateEntity
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.model.Certainty
import io.github.hamzatadlaoui.socialgraph.model.EventKind
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The whole database as one file the user owns: a `backup.json` describing
 * every person, every tie and every document, plus a copy of every photo and
 * every filed document.
 *
 * Written as plain JSON on purpose (section 16 asks for the format to be
 * documented): a backup should still be readable in ten years by something
 * that is not this app.
 *
 * Version 2 added `documents` and `documentTags`. Version 3 added `facts`.
 * Version 4 added `events`, `eventAttendees` and `eventPhotos`. Version 5
 * added a person's `gender` and an event's `kind`. Version 6 added a
 * person's `arabicName` and `arabicLastName`, and an event photo's
 * `documentId`, which replaces its `fileName`. Version 7 added
 * `personDates` and an event's `yearly`. A file from
 * an earlier version simply has none of these, and still restores - which
 * is why every reader here is written to find nothing rather than to fail.
 */
object Backup {

    const val VERSION = 7
    const val JSON_ENTRY = "backup.json"
    const val PHOTOS_ENTRY = "photos/"
    const val DOCUMENTS_ENTRY = "documents/"

    /**
     * What the file is called when the user is asked where to put it. A
     * sealed one (see [SealedBackup]) is not a zip until it is opened, so it
     * does not say it is one.
     */
    fun fileName(now: Long, sealed: Boolean = false): String =
        "social-graph-${DATE.format(java.util.Date(now))}.${if (sealed) SEALED_EXTENSION else "zip"}"

    const val SEALED_EXTENSION = "sgbackup"

    fun toJson(
        people: List<PersonEntity>,
        relationships: List<RelationshipEntity>,
        documents: List<DocumentEntity> = emptyList(),
        tags: List<DocumentTagEntity> = emptyList(),
        facts: List<FactEntity> = emptyList(),
        events: List<EventEntity> = emptyList(),
        attendees: List<EventAttendeeEntity> = emptyList(),
        eventPhotos: List<EventPhotoEntity> = emptyList(),
        personDates: List<PersonDateEntity> = emptyList(),
    ): JSONObject = JSONObject()
        .put(KEY_VERSION, VERSION)
        .put(KEY_PEOPLE, JSONArray().apply { people.forEach { put(it.toJson()) } })
        .put(KEY_TIES, JSONArray().apply { relationships.forEach { put(it.toJson()) } })
        .put(KEY_DOCUMENTS, JSONArray().apply { documents.forEach { put(it.toJson()) } })
        .put(KEY_TAGS, JSONArray().apply { tags.forEach { put(it.toJson()) } })
        .put(KEY_FACTS, JSONArray().apply { facts.forEach { put(it.toJson()) } })
        .put(KEY_EVENTS, JSONArray().apply { events.forEach { put(it.toJson()) } })
        .put(KEY_EVENT_ATTENDEES, JSONArray().apply { attendees.forEach { put(it.toJson()) } })
        .put(KEY_EVENT_PHOTOS, JSONArray().apply { eventPhotos.forEach { put(it.toJson()) } })
        .put(KEY_PERSON_DATES, JSONArray().apply { personDates.forEach { put(it.toJson()) } })

    fun personDatesFrom(json: JSONObject): List<PersonDateEntity> =
        json.optJSONArray(KEY_PERSON_DATES).objects().mapNotNull { personDateFrom(it) }

    fun peopleFrom(json: JSONObject): List<PersonEntity> =
        json.optJSONArray(KEY_PEOPLE).objects().mapNotNull { personFrom(it) }

    fun relationshipsFrom(json: JSONObject): List<RelationshipEntity> =
        json.optJSONArray(KEY_TIES).objects().mapNotNull { relationshipFrom(it) }

    fun documentsFrom(json: JSONObject): List<DocumentEntity> =
        json.optJSONArray(KEY_DOCUMENTS).objects().mapNotNull { documentFrom(it) }

    fun tagsFrom(json: JSONObject): List<DocumentTagEntity> =
        json.optJSONArray(KEY_TAGS).objects().mapNotNull { tagFrom(it) }

    fun factsFrom(json: JSONObject): List<FactEntity> =
        json.optJSONArray(KEY_FACTS).objects().mapNotNull { factFrom(it) }

    fun eventsFrom(json: JSONObject): List<EventEntity> =
        json.optJSONArray(KEY_EVENTS).objects().mapNotNull { eventFrom(it) }

    fun attendeesFrom(json: JSONObject): List<EventAttendeeEntity> =
        json.optJSONArray(KEY_EVENT_ATTENDEES).objects().mapNotNull { attendeeFrom(it) }

    fun eventPhotosFrom(json: JSONObject): List<EventPhotoEntity> =
        json.optJSONArray(KEY_EVENT_PHOTOS).objects().mapNotNull { eventPhotoFrom(it) }

    fun toJson(rows: Contents): JSONObject = toJson(
        rows.people, rows.relationships, rows.documents, rows.tags, rows.facts,
        rows.events, rows.attendees, rows.eventPhotos, rows.personDates,
    )

    fun contentsFrom(json: JSONObject): Contents = Contents(
        people = peopleFrom(json),
        relationships = relationshipsFrom(json),
        documents = documentsFrom(json),
        tags = tagsFrom(json),
        facts = factsFrom(json),
        events = eventsFrom(json),
        attendees = attendeesFrom(json),
        eventPhotos = eventPhotosFrom(json),
        personDates = personDatesFrom(json),
    )

    /**
     * Writes the zip: the JSON first, then every photo any person refers to and
     * every document on the shelf. Documents are included rather than merely
     * listed, because a backup that restores to a set of dangling entries with
     * no files behind them is not a backup.
     *
     * Hands back how many of those files were not on the phone to be written,
     * so that whoever asked can be told rather than left to find out later.
     */
    fun write(out: OutputStream, rows: Contents, photos: PhotoStore, files: DocumentStore): Int =
        write(out, rows, photo = photos::file, document = files::file)

    fun write(out: OutputStream, rows: Contents, photo: (String) -> File, document: (String) -> File): Int {
        var missing = 0
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(JSON_ENTRY))
            zip.write(toJson(rows).toString(2).toByteArray())
            zip.closeEntry()

            // Event photos live in the same PhotoStore root as a person's own
            // photo, so they share one zip prefix rather than needing a second.
            fun put(prefix: String, name: String, file: File) {
                if (!FileName.isPlain(name) || !file.isFile) {
                    missing++
                    return
                }
                zip.putNextEntry(ZipEntry(prefix + name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            for (name in rows.photoFiles) put(PHOTOS_ENTRY, name, photo(name))
            for (name in rows.documentFiles) put(DOCUMENTS_ENTRY, name, document(name))
        }
        return missing
    }

    /** What reading a file came to. */
    sealed interface Read {
        /** A whole backup. */
        data class Whole(val rows: Contents) : Read

        /** Somebody's part of a graph; see [PartFile]. */
        data class Part(val rows: Contents) : Read

        /** Written by a version of the app that knows things this one does not. */
        data object TooNew : Read

        /** Not one of this app's files, or not a whole one. */
        data object NotOurs : Read
    }

    /**
     * Reads a zip through, handing each photo and document to [putPhoto] and
     * [putDocument] as the zip's own stream for that entry - never read into
     * memory first: a backup holding a video has to restore on a phone with
     * less memory free than the video is big. Only the records are read whole,
     * and those are text, up to [limits].
     *
     * Where the files go is up to the caller, and it should be somewhere they
     * can still be thrown away from: until the last entry is read there is no
     * knowing whether the file is any good.
     */
    fun read(
        input: InputStream,
        limits: Limits = Limits.WHOLE,
        putPhoto: (name: String, bytes: InputStream) -> Unit,
        putDocument: (name: String, bytes: InputStream) -> Unit,
    ): Read {
        var whole: JSONObject? = null
        var part: JSONObject? = null
        val budget = Budget(limits.total)

        val zip = ZipInputStream(input.buffered())
        try {
            while (true) {
                val entry = zip.nextEntry ?: break
                val file = budget.metered(zip, limits.each)
                when {
                    entry.name == JSON_ENTRY -> whole = records(budget.metered(zip, limits.records))
                    entry.name == PartFile.ENTRY -> part = records(budget.metered(zip, limits.records))
                    entry.name.startsWith(PHOTOS_ENTRY) && !entry.isDirectory -> {
                        val name = entry.name.removePrefix(PHOTOS_ENTRY)
                        if (FileName.isPlain(name)) putPhoto(name, file)
                    }
                    entry.name.startsWith(DOCUMENTS_ENTRY) && !entry.isDirectory -> {
                        val name = entry.name.removePrefix(DOCUMENTS_ENTRY)
                        if (FileName.isPlain(name)) putDocument(name, file)
                    }
                }
                zip.closeEntry()
            }
        } catch (e: IOException) {
            // Whoever was putting the file away may have made something else of it.
            throw if (budget.spent) TooBig() else e
        } finally {
            zip.close()
        }

        whole?.let { return if (it.optInt(KEY_VERSION) > VERSION) Read.TooNew else Read.Whole(contentsFrom(it)) }
        part?.let { return PartFile.from(it) }
        return Read.NotOurs
    }

    private fun records(input: InputStream): JSONObject? =
        try {
            JSONObject(input.readBytes().decodeToString())
        } catch (e: JSONException) {
            null
        } catch (e: StackOverflowError) {
            // Brackets nested a hundred thousand deep: nobody's family.
            null
        }

    /** How much of a file is worth reading, in bytes, before deciding it is not what it says it is. */
    data class Limits(val records: Long, val each: Long, val total: Long) {
        companion object {
            /** One's own backup can hold hours of video; only the text of it has to fit in memory. */
            val WHOLE = Limits(records = 64L shl 20, each = Long.MAX_VALUE, total = Long.MAX_VALUE)

            /** A part holds names and faces. */
            val PART = Limits(records = 5L shl 20, each = 10L shl 20, total = 200L shl 20)
        }
    }

    class TooBig : IOException("More in this file than there should be")

    /** Counts what really comes out of the zip, since a zip can say anything it likes about its own sizes. */
    private class Budget(private var left: Long) {
        var spent = false
            private set

        fun metered(input: InputStream, most: Long): InputStream = object : InputStream() {
            private var here = most

            override fun read(): Int = input.read().also { if (it >= 0) spend(1) }

            override fun read(b: ByteArray, off: Int, len: Int): Int =
                input.read(b, off, len).also { if (it > 0) spend(it) }

            private fun spend(count: Int) {
                here -= count
                left -= count
                if (here < 0 || left < 0) {
                    spent = true
                    throw TooBig()
                }
            }
        }
    }

    private fun PersonEntity.toJson() = JSONObject()
        .put("id", id)
        .put("displayName", displayName)
        .put("lastName", lastName)
        .put("arabicName", arabicName)
        .put("arabicLastName", arabicLastName)
        .put("nickname", nickname)
        .put("photo", photo)
        .put("notes", notes)
        .put("birth", birth.store())
        .put("death", death.store())
        .put("pronouns", pronouns)
        .put("gender", gender.store())
        .put("address", address)
        .put("occupation", occupation)
        .put("isMe", isMe)
        .put("isFavourite", isFavourite)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)

    private fun personFrom(json: JSONObject): PersonEntity? {
        val id = json.optString("id").ifEmpty { return null }
        val name = json.optString("displayName").ifEmpty { return null }
        return PersonEntity(
            id = id,
            displayName = name,
            lastName = json.optString("lastName"),
            arabicName = json.optString("arabicName"),
            arabicLastName = json.optString("arabicLastName"),
            nickname = json.optString("nickname"),
            photo = json.fileName("photo"),
            notes = json.optString("notes"),
            birth = FuzzyDate.parse(json.optString("birth")),
            death = FuzzyDate.parse(json.optString("death")),
            pronouns = json.optString("pronouns"),
            gender = Gender.fromName(json.optString("gender")),
            address = json.optString("address"),
            occupation = json.optString("occupation"),
            isMe = json.optBoolean("isMe"),
            isFavourite = json.optBoolean("isFavourite"),
            createdAt = json.optLong("createdAt"),
            updatedAt = json.optLong("updatedAt"),
        )
    }

    private fun RelationshipEntity.toJson() = JSONObject()
        .put("id", id)
        .put("pairId", pairId)
        .put("fromId", fromId)
        .put("toId", toId)
        .put("type", type.name)
        .put("customLabel", customLabel)
        .put("start", start.store())
        .put("end", end.store())
        .put("notes", notes)
        .put("certainty", certainty.name)

    private fun relationshipFrom(json: JSONObject): RelationshipEntity? {
        val id = json.optString("id").ifEmpty { return null }
        val fromId = json.optString("fromId").ifEmpty { return null }
        val toId = json.optString("toId").ifEmpty { return null }
        return RelationshipEntity(
            id = id,
            pairId = json.optString("pairId").ifEmpty { id },
            fromId = fromId,
            toId = toId,
            type = RelationshipType.fromName(json.optString("type")) ?: RelationshipType.KNOWS,
            customLabel = json.optString("customLabel"),
            start = FuzzyDate.parse(json.optString("start")),
            end = FuzzyDate.parse(json.optString("end")),
            notes = json.optString("notes"),
            certainty = Certainty.fromName(json.optString("certainty")) ?: Certainty.SURE,
        )
    }

    private fun DocumentEntity.toJson() = JSONObject()
        .put("id", id)
        .put("fileName", fileName)
        .put("originalName", originalName)
        .put("mimeType", mimeType)
        .put("title", title)
        .put("notes", notes)
        .put("dated", dated.store())
        .put("sizeBytes", sizeBytes)
        .put("addedAt", addedAt)

    private fun documentFrom(json: JSONObject): DocumentEntity? {
        val id = json.optString("id").ifEmpty { return null }
        val fileName = json.fileName("fileName").ifEmpty { return null }
        return DocumentEntity(
            id = id,
            fileName = fileName,
            originalName = json.optString("originalName"),
            mimeType = json.optString("mimeType"),
            title = json.optString("title"),
            notes = json.optString("notes"),
            dated = FuzzyDate.parse(json.optString("dated")),
            sizeBytes = json.optLong("sizeBytes"),
            addedAt = json.optLong("addedAt"),
        )
    }

    private fun DocumentTagEntity.toJson() = JSONObject()
        .put("id", id)
        .put("documentId", documentId)
        .put("personId", personId)
        .put("left", left.toDouble())
        .put("top", top.toDouble())
        .put("right", right.toDouble())
        .put("bottom", bottom.toDouble())
        .put("note", note)

    private fun tagFrom(json: JSONObject): DocumentTagEntity? {
        val id = json.optString("id").ifEmpty { return null }
        val documentId = json.optString("documentId").ifEmpty { return null }
        val personId = json.optString("personId").ifEmpty { return null }
        return DocumentTagEntity(
            id = id,
            documentId = documentId,
            personId = personId,
            left = json.optDouble("left", 0.0).toFloat(),
            top = json.optDouble("top", 0.0).toFloat(),
            right = json.optDouble("right", 0.0).toFloat(),
            bottom = json.optDouble("bottom", 0.0).toFloat(),
            note = json.optString("note"),
        )
    }

    private fun FactEntity.toJson() = JSONObject()
        .put("id", id)
        .put("personId", personId)
        .put("category", category)
        .put("text", text)
        .put("createdAt", createdAt)

    private fun factFrom(json: JSONObject): FactEntity? {
        val id = json.optString("id").ifEmpty { return null }
        val personId = json.optString("personId").ifEmpty { return null }
        val category = json.optString("category").ifEmpty { return null }
        return FactEntity(
            id = id,
            personId = personId,
            category = category,
            text = json.optString("text"),
            createdAt = json.optLong("createdAt"),
        )
    }

    private fun EventEntity.toJson() = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("kind", kind.store())
        .put("date", date.store())
        .put("location", location)
        .put("description", description)
        .put("addedAt", addedAt)
        .put("yearly", yearly)

    private fun eventFrom(json: JSONObject): EventEntity? {
        val id = json.optString("id").ifEmpty { return null }
        return EventEntity(
            id = id,
            title = json.optString("title"),
            kind = EventKind.fromName(json.optString("kind")),
            date = FuzzyDate.parse(json.optString("date")),
            location = json.optString("location"),
            description = json.optString("description"),
            addedAt = json.optLong("addedAt"),
            yearly = json.optBoolean("yearly"),
        )
    }

    private fun PersonDateEntity.toJson() = JSONObject()
        .put("id", id)
        .put("personId", personId)
        .put("label", label)
        .put("date", date.store())
        .put("yearly", yearly)
        .put("createdAt", createdAt)

    private fun personDateFrom(json: JSONObject): PersonDateEntity? {
        val id = json.optString("id").ifEmpty { return null }
        val personId = json.optString("personId").ifEmpty { return null }
        return PersonDateEntity(
            id = id,
            personId = personId,
            label = json.optString("label"),
            date = FuzzyDate.parse(json.optString("date")),
            yearly = json.optBoolean("yearly", true),
            createdAt = json.optLong("createdAt"),
        )
    }

    private fun EventAttendeeEntity.toJson() = JSONObject()
        .put("id", id)
        .put("eventId", eventId)
        .put("personId", personId)

    private fun attendeeFrom(json: JSONObject): EventAttendeeEntity? {
        val id = json.optString("id").ifEmpty { return null }
        val eventId = json.optString("eventId").ifEmpty { return null }
        val personId = json.optString("personId").ifEmpty { return null }
        return EventAttendeeEntity(id = id, eventId = eventId, personId = personId)
    }

    private fun EventPhotoEntity.toJson() = JSONObject()
        .put("id", id)
        .put("eventId", eventId)
        .put("fileName", fileName)
        .put("documentId", documentId)
        .put("addedAt", addedAt)

    private fun eventPhotoFrom(json: JSONObject): EventPhotoEntity? {
        val id = json.optString("id").ifEmpty { return null }
        val eventId = json.optString("eventId").ifEmpty { return null }
        val fileName = json.fileName("fileName")
        val documentId = json.optString("documentId")
        // Older files only ever had a photo of its own; newer ones a document.
        if (fileName.isEmpty() && documentId.isEmpty()) return null
        return EventPhotoEntity(
            id = id,
            eventId = eventId,
            fileName = fileName,
            documentId = documentId,
            addedAt = json.optLong("addedAt"),
        )
    }

    /** A file's name as the records give it, or nothing when it is not just a name; see [FileName]. */
    private fun JSONObject.fileName(key: String): String = optString(key).takeIf(FileName::isPlain).orEmpty()

    private fun JSONArray?.objects(): List<JSONObject> =
        (0 until (this?.length() ?: 0)).mapNotNull { this?.optJSONObject(it) }

    private const val KEY_VERSION = "version"
    private const val KEY_PEOPLE = "people"
    private const val KEY_TIES = "relationships"
    private const val KEY_DOCUMENTS = "documents"
    private const val KEY_TAGS = "documentTags"
    private const val KEY_FACTS = "facts"
    private const val KEY_EVENTS = "events"
    private const val KEY_EVENT_ATTENDEES = "eventAttendees"
    private const val KEY_EVENT_PHOTOS = "eventPhotos"
    private const val KEY_PERSON_DATES = "personDates"

    private val DATE = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
}
