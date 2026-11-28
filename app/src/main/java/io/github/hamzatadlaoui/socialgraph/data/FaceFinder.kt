package io.github.hamzatadlaoui.socialgraph.data

import android.graphics.Bitmap
import android.graphics.PointF
import android.media.FaceDetector
import androidx.core.graphics.scale
import io.github.hamzatadlaoui.socialgraph.model.Framing

/**
 * Where the face is in a picture, so the framing square can start on it
 * rather than wherever the middle of the photo happens to be.
 *
 * Android's own face detector, built into every phone since the first: no
 * library, nothing sent anywhere, and quick on a few hundred pixels. It finds
 * faces looking roughly at the camera; when it finds none, framing simply
 * starts where it always did.
 */
object FaceFinder {

    /** The biggest face in [picture] (already upright), as where framing should start; null when there is none. */
    fun find(picture: Bitmap): Framing.Start? = runCatching {
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(picture.width, picture.height))
        // The detector wants an even width and 16-bit pixels.
        val width = ((picture.width * scale).toInt() / 2 * 2).coerceAtLeast(2)
        val height = (picture.height * scale).toInt().coerceAtLeast(1)
        val scaled = picture.scale(width, height)
        val small = scaled.copy(Bitmap.Config.RGB_565, false)
        if (scaled !== picture) scaled.recycle()

        val faces = arrayOfNulls<FaceDetector.Face>(MAX_FACES)
        val found = FaceDetector(width, height, MAX_FACES).findFaces(small, faces)
        small.recycle()

        val face = faces.take(found).filterNotNull()
            .filter { it.confidence() >= FaceDetector.Face.CONFIDENCE_THRESHOLD }
            .maxByOrNull { it.eyesDistance() }
            ?: return@runCatching null
        val eyes = PointF().also { face.getMidPoint(it) }
        Framing.aroundFace(eyes.x, eyes.y, face.eyesDistance(), width, height)
    }.getOrNull()

    private const val MAX_SIDE = 640
    private const val MAX_FACES = 8
}
