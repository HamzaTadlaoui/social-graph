package io.github.hamzatadlaoui.socialgraph.ui.drawing

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.ui.drawBrackets
import io.github.hamzatadlaoui.socialgraph.ui.graph.GraphState
import io.github.hamzatadlaoui.socialgraph.ui.initials
import io.github.hamzatadlaoui.socialgraph.ui.theme.DRAWN_NAME_SP
import kotlin.math.hypot

/**
 * The network, worked out as far as it can be without knowing where one is
 * looking; see [TreeDrawing], which this is the twin of.
 *
 * [view] is the space the rings are spread over: an ellipse, not a circle,
 * so that a phone taller than it is wide does not leave its own height empty.
 */
class NetworkDrawing(state: GraphState, view: Size, density: Density, arabic: Boolean) {

    class Place(val person: PersonEntity, val name: String, val initials: String, val centre: Offset, val isRoot: Boolean)

    private val node = with(density) { 52.dp.toPx() }
    private val rootNode = with(density) { 68.dp.toPx() }
    private val nameWidth = with(density) { 116.dp.toPx() }

    // Further apart than a plain fit would put them: the close ties stay
    // legible at their usual size, and a further one is a drag away.
    private val radiusX = view.width / 2f * 0.88f * SPREAD
    private val radiusY = view.height / 2f * 0.88f * SPREAD

    val places: List<Place> = state.nodes.map {
        val name = it.person.shownFirstName(arabic)
        Place(it.person, name, initials(name), Offset(it.at.x * radiusX, it.at.y * radiusY), it.person.id == state.root?.id)
    }

    private val lines: List<Pair<Offset, Offset>> = run {
        val byId = places.associate { it.person.id to it.centre }
        state.edges.mapNotNull { edge ->
            val from = byId[edge.fromId] ?: return@mapNotNull null
            val to = byId[edge.toId] ?: return@mapNotNull null
            from to to
        }
    }

    val bounds: Rect =
        if (places.isEmpty()) Rect.Zero else Rect(
            left = places.minOf { it.centre.x } - nameWidth / 2,
            top = places.minOf { it.centre.y } - rootNode,
            right = places.maxOf { it.centre.x } + nameWidth / 2,
            bottom = places.maxOf { it.centre.y } + rootNode * 1.3f,
        )

    fun hit(at: Offset, view: Size, scale: Float, pan: Offset): String? {
        val place = at.onDrawing(view, scale, pan)
        return places.minByOrNull { hypot(place.x - it.centre.x, place.y - it.centre.y) }
            ?.takeIf { hypot(place.x - it.centre.x, place.y - it.centre.y) < rootNode / scale.coerceAtMost(1f) }
            ?.person?.id
    }

    fun DrawScope.draw(
        scale: Float,
        pan: Offset,
        portraits: Map<String, ImageBitmap>,
        colours: DrawingColours,
        labels: Labels,
        selectedId: String? = null,
    ) {
        val middle = Offset(size.width / 2f, size.height / 2f)
        fun Offset.here() = Offset(middle.x + x * scale + pan.x, middle.y + y * scale + pan.y)

        val stroke = (1.5f * scale).coerceAtLeast(1f)
        for ((from, to) in lines) {
            val a = from.here()
            val b = to.here()
            if (maxOf(a.x, b.x) < 0 || minOf(a.x, b.x) > size.width || maxOf(a.y, b.y) < 0 || minOf(a.y, b.y) > size.height) continue
            drawLine(colours.line, a, b, strokeWidth = stroke)
        }

        val zoom = nameZoom(scale)
        // Faces shrink more slowly than the space between them, down to a
        // point: from far away a big network is still faces and not dust.
        val faces = if (scale < 1f) (scale * 1.25f).coerceIn(0.28f, 1f) else scale
        for (place in places) {
            val at = place.centre.here()
            val side = (if (place.isRoot) rootNode else node) * faces
            val half = side / 2f
            if (at.x + nameWidth < 0 || at.x - nameWidth > size.width || at.y + side * 2 < 0 || at.y - side > size.height) continue

            val isSelected = place.person.id == selectedId
            val border = if (place.isRoot) colours.root else colours.accent
            val frame = Rect(at.x - half, at.y - half, at.x + half, at.y + half)
            drawFace(frame, portraits[place.person.photo], place.initials, colours, border, (if (place.isRoot) 3f else 1.5f) * faces, labels)
            if (place.isRoot) drawBrackets(frame, colours.root, 2.5f * faces, gap = 6f * faces)

            var bottom = frame.bottom
            if (scale >= NAMES_FROM || place.isRoot || isSelected) {
                bottom = drawNamePlate(
                    name = labels.get(place.name, DRAWN_NAME_SP * 1.15f * zoom, nameWidth * scale.coerceAtLeast(0.6f)),
                    under = null,
                    centreX = at.x,
                    top = frame.bottom + 4f * faces,
                    scale = faces,
                    colours = colours,
                    border = border,
                ).bottom
            }
            if (isSelected) drawBrackets(Rect(frame.left, frame.top, frame.right, bottom), colours.accent, 3f, gap = 6f)
        }
    }

    companion object {
        const val SPREAD = 2.3f
        const val NAMES_FROM = 0.4f
    }
}
