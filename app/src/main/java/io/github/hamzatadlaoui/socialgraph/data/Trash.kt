package io.github.hamzatadlaoui.socialgraph.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Photos and documents whose person or entry has just been deleted, kept
 * until it is too late to change one's mind.
 *
 * Remembered by name on disk rather than in memory: if the app is closed
 * while "Undo" is still on offer, the next launch finishes the job. Emptying
 * asks the database first, so a file that something points at again - because
 * the deletion was undone - simply stays.
 */
class Trash(
    context: Context,
    private val repository: PeopleRepository,
    private val photos: PhotoStore,
    private val documents: DocumentStore,
) {
    private val prefs = context.applicationContext.getSharedPreferences("trash", Context.MODE_PRIVATE)
    private val lock = Mutex()

    fun put(rows: Contents) = prefs.edit {
        putStringSet(PHOTOS, names(PHOTOS) + rows.photoFiles)
        putStringSet(DOCUMENTS, names(DOCUMENTS) + rows.documentFiles)
    }

    suspend fun empty() = lock.withLock {
        val oldPhotos = names(PHOTOS)
        val oldDocuments = names(DOCUMENTS)
        if (oldPhotos.isEmpty() && oldDocuments.isEmpty()) return@withLock
        val rows = repository.everything()
        (oldPhotos - rows.photoFiles).forEach(photos::delete)
        (oldDocuments - rows.documentFiles).forEach(documents::delete)
        prefs.edit {
            putStringSet(PHOTOS, names(PHOTOS) - oldPhotos)
            putStringSet(DOCUMENTS, names(DOCUMENTS) - oldDocuments)
        }
    }

    private fun names(key: String): Set<String> = prefs.getStringSet(key, null).orEmpty().toSet()

    private companion object {
        const val PHOTOS = "photos"
        const val DOCUMENTS = "documents"
    }
}
