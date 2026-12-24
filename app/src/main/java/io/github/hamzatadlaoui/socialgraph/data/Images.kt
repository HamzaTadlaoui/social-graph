package io.github.hamzatadlaoui.socialgraph.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.os.Build
import android.util.Log
import io.github.hamzatadlaoui.socialgraph.model.CropBox
import java.io.File

/**
 * Reading pictures the way people took them.
 *
 * A phone camera usually writes a portrait photo's pixels sideways and adds
 * an EXIF tag saying which way up it goes. `BitmapFactory` ignores that tag,
 * which is how faces ended up lying on their side on a dossier. Everything
 * that turns a file into a bitmap goes through here instead, so every
 * picture in the app comes out upright, and none of them at camera size.
 */
object Images {

    private const val TAG = "Images"

    /** The file's EXIF orientation, 1 to 8; [CropBox.ORIENTATION_NORMAL] when it has none or is not a JPEG. */
    fun orientation(file: File): Int = runCatching {
        ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(CropBox.ORIENTATION_NORMAL).takeIf { it in 1..8 } ?: CropBox.ORIENTATION_NORMAL

    /** The picture's width and height as seen, upright; null for anything that is not a picture. Reads only the header. */
    fun uprightSize(file: File): Pair<Int, Int>? {
        if (!file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        return if (CropBox.swapsSides(orientation(file))) {
            bounds.outHeight to bounds.outWidth
        } else {
            bounds.outWidth to bounds.outHeight
        }
    }

    /**
     * Decodes [file] to roughly [size] pixels on its shortest side - halving,
     * so somewhere between [size] and twice that - and turns it upright.
     * Null for anything that is not a picture.
     */
    fun decodeUpright(file: File, size: Int): Bitmap? {
        if (!file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val smallest = minOf(bounds.outWidth, bounds.outHeight).takeIf { it > 0 } ?: return null

        val options = BitmapFactory.Options().apply { inSampleSize = sampleFor(smallest, size) }
        val decoded = runCatching { BitmapFactory.decodeFile(file.path, options) }.getOrNull() ?: return null
        return upright(decoded, orientation(file))
    }

    /**
     * The part of [file] that [box] marks out - in fractions of the picture
     * *as seen*, upright - decoded at no more than [maxSide] pixels a side
     * and turned upright. Only that region is ever read off disk, so cutting
     * a face out of a fifty-megapixel group photo does not need fifty
     * megapixels of memory - the reason "use as their photo" used to do
     * nothing at all on big pictures.
     */
    fun cropUpright(file: File, box: CropBox, maxSide: Int): Bitmap? {
        if (!file.isFile) return null
        val orientation = orientation(file)
        val stored = box.stored(orientation).tidied()

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return null

        val rect = Rect(
            (stored.left * width).toInt().coerceIn(0, width - 1),
            (stored.top * height).toInt().coerceIn(0, height - 1),
            (stored.right * width).toInt().coerceIn(1, width),
            (stored.bottom * height).toInt().coerceIn(1, height),
        )
        if (rect.width() <= 0 || rect.height() <= 0) return null
        val sample = sampleFor(maxOf(rect.width(), rect.height()), maxSide)

        val region = runCatching {
            regionDecoder(file)?.let { decoder ->
                try {
                    decoder.decodeRegion(rect, BitmapFactory.Options().apply { inSampleSize = sample })
                } finally {
                    decoder.recycle()
                }
            }
        }.onFailure { Log.w(TAG, "Region decode failed, falling back to a sampled decode", it) }.getOrNull()
            ?: fallbackCrop(file, rect, width, height, maxSide)
            ?: return null

        return upright(fitWithin(region, maxSide), orientation)
    }

    /**
     * Copies a picture in as a plain upright JPEG no bigger than [maxSide] a
     * side, which is what a person's or an event's photo needs: the right way
     * up for everything that draws it, a few hundred kilobytes rather than a
     * few megabytes, and with the camera's EXIF - location included - left
     * behind. False when [input] is not a picture this phone can decode, so
     * the caller can keep the bytes as they came instead.
     */
    fun normalise(input: File, output: File, maxSide: Int): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(input.path, bounds)
        val largest = maxOf(bounds.outWidth, bounds.outHeight).takeIf { it > 0 } ?: return false

        val options = BitmapFactory.Options().apply { inSampleSize = sampleFor(largest, maxSide) }
        val decoded = runCatching { BitmapFactory.decodeFile(input.path, options) }.getOrNull() ?: return false
        val finished = upright(fitWithin(decoded, maxSide), orientation(input))
        return runCatching {
            output.outputStream().use { finished.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        }.getOrDefault(false)
    }

    /** False, with nothing left on disk, when it could not all be written. */
    fun writeJpeg(bitmap: Bitmap, output: File): Boolean = runCatching {
        output.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
    }.getOrDefault(false).also { if (!it) output.delete() }

    /** Turns [bitmap], decoded straight off a file, the way the file's EXIF says it is meant to be seen. */
    fun upright(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            CropBox.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            CropBox.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            CropBox.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            CropBox.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            CropBox.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            CropBox.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            CropBox.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    /** The largest power of two that still leaves [side] at [wanted] or more. */
    private fun sampleFor(side: Int, wanted: Int): Int {
        var sample = 1
        while (side / (sample * 2) >= wanted) sample *= 2
        return sample
    }

    /** The smallest power of two that brings [side] down to [limit] or less. */
    private fun sampleAtMost(side: Int, limit: Int): Int {
        var sample = 1
        while (side / sample > limit) sample *= 2
        return sample
    }

    private fun fitWithin(bitmap: Bitmap, maxSide: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxSide) return bitmap
        val scale = maxSide.toFloat() / largest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    }

    private fun regionDecoder(file: File): BitmapRegionDecoder? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BitmapRegionDecoder.newInstance(file.path)
        } else {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(file.path, false)
        }

    /**
     * For the formats a region decoder will not open: decode the whole thing
     * small enough to be safe, then cut the same rectangle out of that.
     */
    private fun fallbackCrop(file: File, rect: Rect, width: Int, height: Int, maxSide: Int): Bitmap? {
        // Sampled for the region, but never so little that the whole picture
        // would be decoded at more than FALLBACK_SIDE a side.
        val sample = maxOf(
            sampleFor(maxOf(rect.width(), rect.height()), maxSide),
            sampleAtMost(maxOf(width, height), FALLBACK_SIDE),
        )
        val full = runCatching {
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull() ?: return null
        val scale = full.width.toFloat() / width
        val x = (rect.left * scale).toInt().coerceIn(0, full.width - 1)
        val y = (rect.top * scale).toInt().coerceIn(0, full.height - 1)
        val w = (rect.width() * scale).toInt().coerceIn(1, full.width - x)
        val h = (rect.height() * scale).toInt().coerceIn(1, full.height - y)
        return runCatching { Bitmap.createBitmap(full, x, y, w, h) }.getOrNull()
    }

    private const val JPEG_QUALITY = 90
    private const val FALLBACK_SIDE = 4096
}
