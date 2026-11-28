package io.github.hamzatadlaoui.socialgraph.model

/** A corner of a box, for when one of them is being dragged. */
enum class Corner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

/**
 * A rectangle over a picture, held as fractions of it: 0 is the left or top
 * edge, 1 the right or bottom. Fractions rather than pixels because a tag has
 * to go on meaning the same patch of someone's face after the picture has been
 * decoded at some other size.
 *
 * Plain Kotlin with no Android in it, like the rest of `model/`, because
 * dragging a box around is exactly the sort of fiddly arithmetic that is worth
 * being able to test without a phone in the loop.
 */
data class CropBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    /** Big enough to have been meant: see [MINIMUM]. */
    val usable: Boolean get() = width >= MINIMUM && height >= MINIMUM

    fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom

    /**
     * Corners the right way round and inside the picture. Dragging past the top
     * left of a box flips it rather than collapsing it, which is what anyone who
     * has ever dragged a selection expects.
     */
    fun tidied(): CropBox = CropBox(
        left = minOf(left, right).coerceIn(0f, 1f),
        top = minOf(top, bottom).coerceIn(0f, 1f),
        right = maxOf(left, right).coerceIn(0f, 1f),
        bottom = maxOf(top, bottom).coerceIn(0f, 1f),
    )

    /**
     * Slides the whole box, stopping at the edges of the picture rather than
     * letting the far side run off and quietly shrink it.
     */
    fun movedBy(dx: Float, dy: Float): CropBox {
        val box = tidied()
        val x = dx.coerceIn(-box.left, 1f - box.right)
        val y = dy.coerceIn(-box.top, 1f - box.bottom)
        return CropBox(box.left + x, box.top + y, box.right + x, box.bottom + y)
    }

    /** Drags one corner to a new place, leaving the opposite one where it is. */
    fun withCorner(corner: Corner, x: Float, y: Float): CropBox = when (corner) {
        Corner.TOP_LEFT -> CropBox(x, y, right, bottom)
        Corner.TOP_RIGHT -> CropBox(left, y, x, bottom)
        Corner.BOTTOM_LEFT -> CropBox(x, top, right, y)
        Corner.BOTTOM_RIGHT -> CropBox(left, top, x, y)
    }.tidied()

    /**
     * Which corner a finger landed on, if any. [reach] is in the same fractional
     * units, so the caller converts from touch slop once and this stays pure.
     */
    fun cornerAt(x: Float, y: Float, reach: Float): Corner? = Corner.entries.firstOrNull {
        val at = cornerPoint(it)
        kotlin.math.abs(x - at.first) <= reach && kotlin.math.abs(y - at.second) <= reach
    }

    fun cornerPoint(corner: Corner): Pair<Float, Float> = when (corner) {
        Corner.TOP_LEFT -> left to top
        Corner.TOP_RIGHT -> right to top
        Corner.BOTTOM_LEFT -> left to bottom
        Corner.BOTTOM_RIGHT -> right to bottom
    }

    /**
     * This box, drawn over a file's pixels exactly as they are stored, moved to
     * where it lands once the picture is turned the way its EXIF [orientation]
     * says it should be seen. A phone camera usually stores a portrait photo
     * sideways and says so in a tag; tags on a picture are kept against the
     * stored pixels, so they still mean the same face whichever way the
     * picture happens to be drawn.
     */
    fun upright(orientation: Int): CropBox = mapped { x, y -> uprightPoint(orientation, x, y) }

    /** The way back from [upright]: a box drawn on the picture as seen, against the pixels as stored. */
    fun stored(orientation: Int): CropBox = mapped { x, y -> storedPoint(orientation, x, y) }

    // Every EXIF orientation is a quarter turn or a mirror, which keeps a box
    // a box: two opposite corners are enough, put the right way round after.
    private inline fun mapped(point: (Float, Float) -> Pair<Float, Float>): CropBox {
        val (x1, y1) = point(left, top)
        val (x2, y2) = point(right, bottom)
        return CropBox(minOf(x1, x2), minOf(y1, y2), maxOf(x1, x2), maxOf(y1, y2))
    }

    companion object {
        /** EXIF orientation values, 1 to 8, as the tag stores them. */
        const val ORIENTATION_NORMAL = 1
        const val ORIENTATION_FLIP_HORIZONTAL = 2
        const val ORIENTATION_ROTATE_180 = 3
        const val ORIENTATION_FLIP_VERTICAL = 4
        const val ORIENTATION_TRANSPOSE = 5
        const val ORIENTATION_ROTATE_90 = 6
        const val ORIENTATION_TRANSVERSE = 7
        const val ORIENTATION_ROTATE_270 = 8

        /** The smallest square a photo can be framed to, as a share of its shorter side. */
        const val MIN_SQUARE = 0.15f

        /**
         * A square over a picture of [imageWidth] by [imageHeight], centred as
         * near [centreX], [centreY] as it can be while staying inside it, and
         * [side] long as a share of the picture's shorter side. A square in
         * pixels is not a square in fractions unless the picture is, which is
         * why this needs the picture's size at all.
         */
        fun square(centreX: Float, centreY: Float, side: Float, imageWidth: Int, imageHeight: Int): CropBox {
            if (imageWidth <= 0 || imageHeight <= 0) return EMPTY
            val shorter = minOf(imageWidth, imageHeight).toFloat()
            val length = side.coerceIn(MIN_SQUARE, 1f) * shorter
            val halfWidth = length / imageWidth / 2f
            val halfHeight = length / imageHeight / 2f
            val x = centreX.coerceIn(halfWidth, 1f - halfWidth)
            val y = centreY.coerceIn(halfHeight, 1f - halfHeight)
            return CropBox(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight)
        }

        /** True when turning the picture upright swaps its width and height. */
        fun swapsSides(orientation: Int): Boolean = orientation in ORIENTATION_TRANSPOSE..ORIENTATION_ROTATE_270

        /** Where a point of the stored pixels, in fractions, lands on the upright picture. */
        fun uprightPoint(orientation: Int, x: Float, y: Float): Pair<Float, Float> = when (orientation) {
            ORIENTATION_FLIP_HORIZONTAL -> (1f - x) to y
            ORIENTATION_ROTATE_180 -> (1f - x) to (1f - y)
            ORIENTATION_FLIP_VERTICAL -> x to (1f - y)
            ORIENTATION_TRANSPOSE -> y to x
            ORIENTATION_ROTATE_90 -> (1f - y) to x
            ORIENTATION_TRANSVERSE -> (1f - y) to (1f - x)
            ORIENTATION_ROTATE_270 -> y to (1f - x)
            else -> x to y
        }

        /** The inverse of [uprightPoint]. */
        fun storedPoint(orientation: Int, u: Float, v: Float): Pair<Float, Float> = when (orientation) {
            ORIENTATION_FLIP_HORIZONTAL -> (1f - u) to v
            ORIENTATION_ROTATE_180 -> (1f - u) to (1f - v)
            ORIENTATION_FLIP_VERTICAL -> u to (1f - v)
            ORIENTATION_TRANSPOSE -> v to u
            ORIENTATION_ROTATE_90 -> v to (1f - u)
            ORIENTATION_TRANSVERSE -> (1f - v) to (1f - u)
            ORIENTATION_ROTATE_270 -> (1f - v) to u
            else -> u to v
        }

        /** Two per cent of the picture each way: smaller than that was a slip, not a tag. */
        const val MINIMUM = 0.02f

        val EMPTY = CropBox(0f, 0f, 0f, 0f)

        /**
         * Where a picture of [imageWidth] by [imageHeight] actually lands when it
         * is fitted inside a view, as left, top, right, bottom in view pixels.
         *
         * The drawn area is usually smaller than the box it sits in - letterboxed
         * one way or the other - and every conversion between a finger and a
         * fraction has to go through this same rectangle or the tags drift.
         */
        fun fitted(
            imageWidth: Int,
            imageHeight: Int,
            viewWidth: Int,
            viewHeight: Int,
        ): CropBox {
            if (imageWidth <= 0 || imageHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
                return EMPTY
            }
            val scale = minOf(
                viewWidth.toFloat() / imageWidth,
                viewHeight.toFloat() / imageHeight,
            )
            val width = imageWidth * scale
            val height = imageHeight * scale
            val left = (viewWidth - width) / 2f
            val top = (viewHeight - height) / 2f
            return CropBox(left, top, left + width, top + height)
        }
    }
}
