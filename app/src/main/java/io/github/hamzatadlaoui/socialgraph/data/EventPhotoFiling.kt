package io.github.hamzatadlaoui.socialgraph.data

import android.graphics.BitmapFactory
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * Moves the event photos taken before event photos were filed onto the Files
 * shelf, where a face in them can be tagged like any other picture.
 *
 * Each one is copied in as a document first, the event's photo row is then
 * pointed at that document, and only after both is the old file deleted - a
 * crash anywhere along the way leaves at worst a spare copy, never a photo
 * that has gone. Run when the app starts and after a backup is restored (an
 * older backup brings old-style rows with it); with nothing left to move it
 * costs one query.
 */
class EventPhotoFiling(
    private val repository: PeopleRepository,
    private val files: Files,
) {

    constructor(repository: PeopleRepository, photos: PhotoStore, documents: DocumentStore) :
        this(repository, StoreFiles(photos, documents))

    /**
     * The three things a move does to files, kept apart from the database
     * work so that the order they happen in can be tested off a phone.
     */
    interface Files {
        /** The old-style photo file by that name, if it is still there. */
        fun oldPhoto(name: String): File?

        /** A copy of [source] on the shelf, or null when it could not be made. */
        fun shelve(source: File): PickedFile?

        fun deleteOldPhoto(name: String)
    }

    /** How many photos were moved across. */
    suspend fun run(): Int = lock.withLock {
        val (events, _, eventPhotos) = repository.eventSnapshot()
        val byId = events.associateBy { it.id }
        var moved = 0
        for (photo in eventPhotos) {
            if (photo.documentId.isNotEmpty() || photo.fileName.isEmpty()) continue
            val source = files.oldPhoto(photo.fileName) ?: continue
            val picked = files.shelve(source) ?: continue
            val event = byId[photo.eventId]
            val document = repository.saveDocument(
                DocumentEntity(
                    fileName = picked.fileName,
                    originalName = picked.originalName,
                    mimeType = picked.mimeType,
                    title = event?.title.orEmpty(),
                    dated = event?.date ?: FuzzyDate.Unknown,
                    sizeBytes = picked.size,
                ),
            )
            repository.addEventPhoto(photo.copy(fileName = "", documentId = document.id))
            files.deleteOldPhoto(photo.fileName)
            moved++
        }
        moved
    }

    private class StoreFiles(private val photos: PhotoStore, private val documents: DocumentStore) : Files {
        override fun oldPhoto(name: String): File? = photos.file(name).takeIf { it.isFile }
        override fun shelve(source: File): PickedFile? = documents.copyIn(source, mimeTypeOf(source.path))
        override fun deleteOldPhoto(name: String) = photos.delete(name)

        /** What the file actually is, since old event photos were all named .jpg whatever they held. */
        private fun mimeTypeOf(path: String): String = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            bounds.outMimeType
        }.getOrNull() ?: "image/jpeg"
    }

    companion object {
        /** One run at a time across the whole process: a screen turning mid-move starts a second. */
        private val lock = Mutex()
    }
}
