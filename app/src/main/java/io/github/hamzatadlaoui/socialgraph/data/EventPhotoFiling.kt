package io.github.hamzatadlaoui.socialgraph.data

import android.graphics.BitmapFactory
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
    private val photos: PhotoStore,
    private val documents: DocumentStore,
) {

    /** How many photos were moved across. */
    suspend fun run(): Int = lock.withLock {
        val (events, _, eventPhotos) = repository.eventSnapshot()
        val byId = events.associateBy { it.id }
        var moved = 0
        for (photo in eventPhotos) {
            if (photo.documentId.isNotEmpty() || photo.fileName.isEmpty()) continue
            val source = photos.file(photo.fileName).takeIf { it.isFile } ?: continue
            val picked = documents.copyIn(source, mimeTypeOf(source.path)) ?: continue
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
            photos.delete(photo.fileName)
            moved++
        }
        moved
    }

    /** What the file actually is, since old event photos were all named .jpg whatever they held. */
    private fun mimeTypeOf(path: String): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(path, bounds) }
        return bounds.outMimeType ?: "image/jpeg"
    }

    companion object {
        /** One run at a time across the whole process: a screen turning mid-move starts a second. */
        private val lock = Mutex()
    }
}
