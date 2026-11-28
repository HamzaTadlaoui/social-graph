package io.github.hamzatadlaoui.socialgraph.model

/**
 * The geometry behind showing and framing a picture, kept apart from the
 * screens so it can be tested: how big a picture may be drawn, and where the
 * square for someone's face starts out.
 */
object Framing {

    /**
     * Where the framing square starts: its centre as fractions of the upright
     * picture, and its side as a share of the picture's shorter side - the
     * terms [CropBox.square] takes.
     */
    data class Start(val centreX: Float, val centreY: Float, val side: Float)

    /** No face found and nothing tagged: faces sit in the upper half of most portraits. */
    val DEFAULT = Start(0.5f, 0.4f, 0.8f)

    /**
     * The size to draw something [ratio] wide for every unit high, as large as
     * [maxWidth] allows but never taller than [maxHeight]: a tall photo is
     * drawn narrower rather than running off the bottom of the screen and
     * taking everything under it with it.
     */
    fun fit(ratio: Float, maxWidth: Float, maxHeight: Float): Pair<Float, Float> {
        if (ratio <= 0f || maxWidth <= 0f || maxHeight <= 0f) return 0f to 0f
        val width = minOf(maxWidth, maxHeight * ratio)
        return width to width / ratio
    }

    /**
     * The square around a tagged [region] (fractions of the upright picture):
     * centred on it and big enough to hold all of it with a little room, so
     * a tag drawn tight around a face does not lose the chin.
     */
    fun around(region: CropBox, imageWidth: Int, imageHeight: Int, room: Float = 1.15f): Start {
        if (imageWidth <= 0 || imageHeight <= 0 || region.right <= region.left || region.bottom <= region.top) return DEFAULT
        val longest = maxOf((region.right - region.left) * imageWidth, (region.bottom - region.top) * imageHeight)
        return Start(
            centreX = (region.left + region.right) / 2f,
            centreY = (region.top + region.bottom) / 2f,
            side = (longest * room / minOf(imageWidth, imageHeight)).coerceIn(CropBox.MIN_SQUARE, 1f),
        )
    }

    /**
     * The square around a face the phone found, from the point between its
     * eyes and how far apart they are, in pixels. A face is about three
     * eye-distances from hairline to chin, and its middle a little below the
     * eyes; the square takes in the whole head with some room around it.
     */
    fun aroundFace(eyesX: Float, eyesY: Float, eyesDistance: Float, imageWidth: Int, imageHeight: Int): Start {
        if (imageWidth <= 0 || imageHeight <= 0 || eyesDistance <= 0f) return DEFAULT
        return Start(
            centreX = eyesX / imageWidth,
            centreY = (eyesY + eyesDistance * FACE_CENTRE_BELOW_EYES) / imageHeight,
            side = (eyesDistance * FACE_SQUARE / minOf(imageWidth, imageHeight)).coerceIn(CropBox.MIN_SQUARE, 1f),
        )
    }

    private const val FACE_CENTRE_BELOW_EYES = 0.4f
    private const val FACE_SQUARE = 4f
}
