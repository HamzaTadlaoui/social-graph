package io.github.hamzatadlaoui.socialgraph.ui

import android.graphics.Bitmap
import android.util.LruCache
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore

/**
 * Faces already decoded, for the whole app: the same few dozen people turn up
 * in the list, on each other's pages, in the network and on the tree, and a
 * row scrolled back onto the screen used to read its photo off the disk again.
 *
 * Kept by file name, and a changed photo is always a new file, so nothing here
 * can be out of date. An eighth of the memory the app may use, and given up
 * from the least looked at.
 */
object Faces {

    private val kept = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    /** The face, if it is here already. */
    fun at(photo: String, pixels: Int): Bitmap? = if (photo.isEmpty()) null else kept.get(key(photo, pixels))

    /** The face, read off the disk if it has to be; never on the main thread. */
    fun load(photos: PhotoStore, photo: String, pixels: Int): Bitmap? =
        at(photo, pixels) ?: photos.decode(photo, size(pixels))?.also { kept.put(key(photo, pixels), it) }

    /** A few sizes rather than one for each place a face is drawn: 40, 44 and 52 dp are the same picture. */
    private fun size(pixels: Int): Int = SIZES.firstOrNull { it >= pixels } ?: pixels

    private fun key(photo: String, pixels: Int) = "$photo@${size(pixels)}"

    private val SIZES = listOf(96, 192, 288)
}
