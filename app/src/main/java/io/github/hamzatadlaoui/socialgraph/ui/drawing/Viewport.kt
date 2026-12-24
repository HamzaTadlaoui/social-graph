package io.github.hamzatadlaoui.socialgraph.ui.drawing

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

/**
 * Where one is looking on a drawing, and from how close. Kept by the view
 * model, so going to somebody's page and back is not starting over.
 *
 * A place on the drawing at scale 1, measured from its own origin, lands at
 * `middle + place * scale + pan`.
 */
class Viewport(private val nearest: Float, private val furthest: Float) {

    var scale by mutableFloatStateOf(1f)
        private set
    var pan by mutableStateOf(Offset.Zero)
        private set

    /** True once somebody has moved it themselves; until then the drawing may frame itself. */
    var moved by mutableStateOf(false)
        private set

    /**
     * Where there is something to see, at scale 1. The middle of the screen
     * never leaves it: a drawing swiped clean off the screen left a sheet of
     * empty graph paper and no sign of which way the family had gone.
     */
    var extent: Rect? = null

    /** A pinch or a drag: whatever is between the fingers stays between them. */
    fun transform(centroid: Offset, panBy: Offset, zoomBy: Float, view: Size) {
        moved = true
        zoomAround(centroid - Offset(view.width / 2f, view.height / 2f), zoomBy)
        pan += panBy
        keepInSight()
    }

    /** A button: closer to, or further from, whatever is in the middle of the screen. */
    fun zoom(by: Float) {
        moved = true
        zoomAround(Offset.Zero, by)
        keepInSight()
    }

    private fun keepInSight() {
        val extent = extent ?: return
        val middle = -pan / scale
        pan = -Offset(middle.x.coerceIn(extent.left, extent.right), middle.y.coerceIn(extent.top, extent.bottom)) * scale
    }

    private fun zoomAround(point: Offset, by: Float) {
        val next = (scale * by).coerceIn(furthest, nearest)
        pan = point + (pan - point) * (next / scale)
        scale = next
    }

    /** Looks at [target], a stretch of the drawing at scale 1, so that all of it is in view. */
    fun frame(target: Rect, view: Size, margin: Float, closest: Float = 1f) {
        if (view.width <= 0f || view.height <= 0f) return
        val fit = minOf((view.width - margin) / target.width.coerceAtLeast(1f), (view.height - margin) / target.height.coerceAtLeast(1f))
        lookAt(target.center, minOf(fit, closest))
    }

    fun lookAt(place: Offset, from: Float) {
        scale = from.coerceIn(furthest, nearest)
        pan = -place * scale
    }

    /** Somebody else is in the middle now: free to frame itself again. */
    fun reset() {
        moved = false
    }
}
