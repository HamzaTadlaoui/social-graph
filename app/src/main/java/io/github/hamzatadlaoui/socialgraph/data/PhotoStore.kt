package io.github.hamzatadlaoui.socialgraph.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import io.github.hamzatadlaoui.socialgraph.model.CropBox
import io.github.hamzatadlaoui.socialgraph.model.Framing
import java.io.File
import java.io.InputStream
import java.util.UUID

/**
 * The photos people have been given, one file each under `files/photos`.
 *
 * A picked photo is copied in rather than pointed at. The same reasoning as the
 * NFC reader's page store: a content URI's permission can be taken away by the
 * system or by the user tidying up their gallery, and a face that vanishes from
 * a dossier is worse than the copy costing a few hundred kilobytes.
 *
 * Copied in upright and no bigger than [MAX_SIDE] a side (see
 * [Images.normalise]); photos copied in before that are turned upright as
 * they are read, so both kinds look the same.
 */
class PhotoStore(context: Context) {

    private val app = context.applicationContext
    private val root = File(app.filesDir, PHOTOS)

    /** Only ever a file in this folder, whatever [name] says; see [FileName]. */
    fun file(name: String): File = File(root, FileName.plain(name))

    /** Copies a picked photo in, handing back the name to store on the person. */
    fun save(uri: Uri): String? {
        root.mkdirs()
        val name = "${UUID.randomUUID()}.jpg"
        val incoming = File(root, "$name.part")
        return runCatching {
            app.contentResolver.openInputStream(uri)?.use { input ->
                incoming.outputStream().use { input.copyTo(it) }
            } ?: return null
            // Anything the phone cannot decode is kept exactly as it came -
            // better a photo nothing can draw yet than one silently dropped.
            if (!Images.normalise(incoming, File(root, name), MAX_SIDE)) {
                incoming.copyTo(File(root, name), overwrite = true)
            }
            name
        }.onFailure {
            Log.w(TAG, "Could not copy in the picked photo", it)
        }.getOrNull().also {
            incoming.delete()
        }
    }

    /**
     * Puts a photo back where it was, when a backup is restored. Streamed,
     * so it does not have to fit in memory; see [streamToFile].
     */
    fun write(name: String, input: InputStream): Boolean = streamToFile(input, File(root, name))

    fun delete(name: String) {
        if (name.isEmpty()) return
        runCatching { file(name).delete() }
    }

    /**
     * Crops [tag]'s region out of the picture at [source] and saves the
     * result as a new photo, handing back its name the way [save] does. This
     * is the one moment a crop is written to disk: the tag itself stays a
     * rectangle, so re-tagging never leaves a stale copy behind.
     *
     * [tag] is in fractions of the picture as it is *seen* - upright - which
     * is how every screen hands tags around; see
     * [DocumentTagEntity.upright]. A tag with no region of its own
     * ([DocumentTagEntity.whole]) copies the whole picture in instead.
     */
    fun cropFrom(source: File, tag: DocumentTagEntity): String? {
        if (tag.whole) return saveCrop(source, CropBox(0f, 0f, 1f, 1f))
        // Squared off around the tag, which can be any shape: every avatar is
        // a square, and a tall tag cropped as drawn lost the top of the head
        // to the avatar's own centre crop.
        val (width, height) = Images.uprightSize(source) ?: return saveCrop(source, tag.box())
        val around = Framing.around(tag.box(), width, height, room = 1f)
        return saveCrop(source, CropBox.square(around.centreX, around.centreY, around.side, width, height))
    }

    /** The same as [cropFrom], for a square framed on one of this store's own photos. */
    fun cropTo(name: String, box: CropBox): String? = saveCrop(file(name), box)

    /** The same, for a square framed on any picture on the phone - a tagged one on the Files shelf. */
    fun cropTo(source: File, box: CropBox): String? = saveCrop(source, box)

    private fun saveCrop(source: File, box: CropBox): String? {
        val cropped = Images.cropUpright(source, box.tidied(), CROP_SIDE) ?: return null
        root.mkdirs()
        val name = "${UUID.randomUUID()}.jpg"
        return name.takeIf { Images.writeJpeg(cropped, File(root, name)) }
    }

    /**
     * Decodes a photo down to roughly [size] pixels on its shortest side, which
     * is all a thumbnail or an avatar ever needs and keeps whole albums out of
     * memory at once. Always upright.
     */
    fun decode(name: String, size: Int): Bitmap? {
        if (name.isEmpty()) return null
        return Images.decodeUpright(file(name), size)
    }

    companion object {
        private const val TAG = "PhotoStore"
        private const val PHOTOS = "photos"

        /** Big enough to fill a phone screen, small enough not to be a camera original. */
        const val MAX_SIDE = 2048

        /** A face cut out for an avatar: far more than any avatar is drawn at, far less than a photo. */
        const val CROP_SIDE = 1024

        /**
         * The part of [bitmap] that [tag] marks out, or the whole bitmap when
         * the tag has no region of its own. Both are upright: a picker's live
         * preview decodes the picture with [Images.decodeUpright] and hands in
         * a tag already turned to match, so a preview never promises a crop
         * that saving would not actually produce.
         */
        fun previewCrop(bitmap: Bitmap, tag: DocumentTagEntity): Bitmap {
            if (tag.whole) return bitmap
            val x = (tag.left * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
            val y = (tag.top * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
            val w = ((tag.right - tag.left) * bitmap.width).toInt().coerceIn(1, bitmap.width - x)
            val h = ((tag.bottom - tag.top) * bitmap.height).toInt().coerceIn(1, bitmap.height - y)
            return Bitmap.createBitmap(bitmap, x, y, w, h)
        }
    }
}
