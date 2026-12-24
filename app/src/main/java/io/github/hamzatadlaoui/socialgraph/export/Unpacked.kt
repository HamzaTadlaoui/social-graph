package io.github.hamzatadlaoui.socialgraph.export

import android.graphics.BitmapFactory
import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.DocumentStore
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.data.streamToFile
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/**
 * A file taken apart in the cache, its pictures and documents kept to one
 * side until somebody says yes to it. Saying no leaves the app exactly as it
 * was: nothing has been written anywhere that matters.
 */
class Unpacked private constructor(val read: Backup.Read, private val folder: File) {

    val rows: Contents
        get() = when (val read = read) {
            is Backup.Read.Whole -> read.rows
            is Backup.Read.Part -> read.rows
            else -> Contents()
        }

    val isPart: Boolean get() = read is Backup.Read.Part

    fun face(name: String): File = File(File(folder, PHOTOS), name)

    /**
     * Moves the files that [wanted] points at into place. One that is already
     * there is left alone whatever this file holds under that name: a picture
     * on the phone is never replaced by one that came from outside it.
     */
    fun settle(wanted: Contents, photos: PhotoStore, files: DocumentStore) {
        for (name in wanted.photoFiles) move(File(File(folder, PHOTOS), name), photos.file(name))
        for (name in wanted.documentFiles) move(File(File(folder, DOCUMENTS), name), files.file(name))
        discard()
    }

    fun discard() {
        folder.deleteRecursively()
    }

    private fun move(from: File, to: File) {
        if (!from.isFile || to.exists()) return
        to.parentFile?.mkdirs()
        if (!from.renameTo(to) && !from.inputStream().use { streamToFile(it, to) }) throw IOException("Could not put ${to.name} in place")
    }

    companion object {
        private const val FOLDER = "incoming"
        private const val PHOTOS = "photos"
        private const val DOCUMENTS = "documents"

        /** Whatever was being looked at when the app was last closed is not coming back. */
        fun sweep(cache: File) {
            File(cache, FOLDER).deleteRecursively()
        }

        /** Throws when the file is cut short, damaged or too big; nothing is left behind if it does. */
        fun open(input: InputStream, cache: File, limits: Backup.Limits): Unpacked {
            val folder = File(File(cache, FOLDER), UUID.randomUUID().toString())
            try {
                val photos = File(folder, PHOTOS).apply { mkdirs() }
                val documents = File(folder, DOCUMENTS).apply { mkdirs() }
                fun put(bytes: InputStream, to: File) {
                    // streamToFile reports failure rather than throwing it, and
                    // for a file not yet trusted any failure is the end of it.
                    if (!streamToFile(bytes, to)) throw IOException("Could not unpack ${to.name}")
                }
                val read = Backup.read(
                    input,
                    limits,
                    putPhoto = { name, bytes -> put(bytes, File(photos, name)) },
                    putDocument = { name, bytes -> put(bytes, File(documents, name)) },
                )
                return Unpacked(if (read is Backup.Read.Part) read.copy(rows = named(read.rows, photos)) else read, folder)
            } catch (e: Exception) {
                folder.deleteRecursively()
                throw e
            }
        }

        /**
         * The faces in somebody else's file, under names made up here: a name
         * from outside could be one a photo on this phone already has. Only
         * what is really a picture is kept.
         */
        private fun named(rows: Contents, photos: File): Contents {
            val names = HashMap<String, String>()
            for (name in rows.photoFiles) {
                val file = File(photos, name)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (file.isFile) BitmapFactory.decodeFile(file.path, bounds)
                val fresh = "${UUID.randomUUID()}.jpg"
                if (bounds.outWidth > 0 && file.renameTo(File(photos, fresh))) names[name] = fresh
            }
            return rows.copy(people = rows.people.map { it.copy(photo = names[it.photo].orEmpty()) })
        }
    }
}
