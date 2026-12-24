package io.github.hamzatadlaoui.socialgraph.ui.drawing

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.ui.drawBrackets
import io.github.hamzatadlaoui.socialgraph.ui.family.FamilyState
import io.github.hamzatadlaoui.socialgraph.ui.family.TreeNode
import io.github.hamzatadlaoui.socialgraph.ui.initials
import io.github.hamzatadlaoui.socialgraph.ui.theme.DRAWN_NAME_SP
import io.github.hamzatadlaoui.socialgraph.ui.theme.DRAWN_YEAR_SP

/**
 * How big a tree is, in pixels on this particular screen. Kept in one place and
 * derived from the display density, because the plates have to be large enough
 * to hold a name at the body text size - guessing in raw pixels is how names
 * end up spilling out of their boxes.
 */
class TreeMetrics(density: Density) {
    val portrait = with(density) { 72.dp.toPx() }
    val columnWidth = with(density) { 116.dp.toPx() }
    val boxWidth = with(density) { 104.dp.toPx() }
    /** The square, and the name plate hanging under it. */
    val boxHeight = with(density) { 134.dp.toPx() }
    val rowHeight = with(density) { 180.dp.toPx() }
}

/**
 * A family tree worked out as far as it can be without knowing where one is
 * looking: who stands where, which couples to join, and which children hang
 * off which parents. Only [draw] is left for each frame, and it leaves out
 * whatever is not on the screen.
 *
 * Also what a picture to send is made with, so the two cannot differ.
 */
class TreeDrawing(state: FamilyState, private val metrics: TreeMetrics, arabic: Boolean) {

    class Place(val person: PersonEntity, val name: String, val years: String, val initials: String, val centre: Offset)

    val rootId: String? = state.root?.id

    val places: List<Place> = state.nodes.map { node ->
        val name = node.person.shownFirstName(arabic)
        Place(node.person, name, lifespan(node.person), initials(name), middleOf(node))
    }

    private val byId = places.associateBy { it.person.id }
    private val couples = state.couples.mapNotNull { (one, other) -> pairOf(byId[one], byId[other]) }

    /** Children with the same parents hang off a single line. */
    private val families: List<Pair<List<Place>, List<Place>>> = state.descents
        .groupBy({ it.second }, { it.first })
        .mapValues { (_, parents) -> parents.distinct().sorted() }
        .entries.groupBy({ it.value }, { it.key })
        .map { (parents, children) -> parents.mapNotNull(byId::get) to children.mapNotNull(byId::get) }
        .filter { (parents, children) -> parents.isNotEmpty() && children.isNotEmpty() }

    /** All of it, at scale 1. */
    val bounds: Rect =
        if (places.isEmpty()) Rect.Zero else Rect(
            left = places.minOf { it.centre.x } - metrics.boxWidth / 2,
            top = places.minOf { it.centre.y } - metrics.boxHeight / 2,
            right = places.maxOf { it.centre.x } + metrics.boxWidth / 2,
            bottom = places.maxOf { it.centre.y } + metrics.boxHeight / 2,
        )

    fun centreOf(personId: String?): Offset? = byId[personId]?.centre

    /** Who was touched at [at]. */
    fun hit(at: Offset, view: Size, scale: Float, pan: Offset): String? {
        val place = at.onDrawing(view, scale, pan)
        return places.firstOrNull {
            kotlin.math.abs(place.x - it.centre.x) <= metrics.boxWidth / 2 && kotlin.math.abs(place.y - it.centre.y) <= metrics.boxHeight / 2
        }?.person?.id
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

        val half = metrics.portrait * scale / 2f
        val boxTop = metrics.boxHeight * scale / 2f
        val stroke = (2f * scale).coerceAtLeast(1f)

        for ((one, other) in couples) {
            val a = one.centre.here()
            val b = other.centre.here()
            val (left, right) = if (a.x <= b.x) a to b else b to a
            if (right.x < 0 || left.x > size.width) continue
            val y = left.y - boxTop + half
            drawLine(colours.line, Offset(left.x + half, y), Offset(right.x - half, right.y - boxTop + half), strokeWidth = stroke)
        }

        for ((parents, children) in families) {
            val from = parents.map { it.centre.here() }
            val to = children.map { it.centre.here() }
            val fromX = from.map { it.x }.average().toFloat()
            // From between a couple, on the line that joins them; from under a parent alone.
            val fromY = if (parents.size > 1) from.maxOf { it.y } - boxTop + half else from[0].y + boxTop
            val topOfChildren = to.minOf { it.y } - boxTop
            // Midway down the gap between the rows, which is what keeps every
            // generation reading as a row rather than a scatter.
            val busY = topOfChildren - (metrics.rowHeight - metrics.boxHeight) * scale / 2f
            val left = minOf(fromX, to.minOf { it.x })
            val right = maxOf(fromX, to.maxOf { it.x })
            if (right < 0 || left > size.width || to.maxOf { it.y } < 0 || fromY > size.height) continue
            drawLine(colours.line, Offset(fromX, fromY), Offset(fromX, busY), strokeWidth = stroke)
            if (right - left > 0.5f) drawLine(colours.line, Offset(left, busY), Offset(right, busY), strokeWidth = stroke)
            for (child in to) drawLine(colours.line, Offset(child.x, busY), Offset(child.x, child.y - boxTop), strokeWidth = stroke)
        }

        val zoom = nameZoom(scale)
        val named = scale >= NAMES_FROM
        for (place in places) {
            val at = place.centre.here()
            val reach = metrics.boxWidth * scale
            if (at.x + reach < 0 || at.x - reach > size.width || at.y + boxTop * 1.4f < 0 || at.y - boxTop > size.height) continue

            val isRoot = place.person.id == rootId
            val isSelected = place.person.id == selectedId
            val border = if (isRoot) colours.root else colours.line
            val frame = Rect(at.x - half, at.y - boxTop, at.x + half, at.y - boxTop + half * 2)
            drawFace(frame, portraits[place.person.photo], place.initials, colours, border, (if (isRoot) 3f else 1.5f) * scale.coerceAtLeast(0.6f), labels)

            var bottom = frame.bottom
            if (named || isRoot || isSelected) {
                val plate = drawNamePlate(
                    name = labels.get(place.name, DRAWN_NAME_SP * 1.15f * zoom, metrics.columnWidth * scale.coerceAtLeast(NAMES_FROM)),
                    under = place.years.takeIf { it.isNotEmpty() && scale >= YEARS_FROM }?.let { labels.get(it, DRAWN_YEAR_SP * zoom, metrics.columnWidth * scale) },
                    centreX = at.x,
                    top = frame.bottom + 4f * scale,
                    scale = scale,
                    colours = colours,
                    border = border,
                )
                bottom = plate.bottom
            }
            if (isSelected) drawBrackets(Rect(frame.left, frame.top, frame.right, bottom), colours.accent, 3f, gap = 6f)
        }
    }

    private fun middleOf(node: TreeNode) = Offset(node.place.column * metrics.columnWidth, node.place.generation * metrics.rowHeight)

    companion object {
        /** From further away than this, names would only cover one another. */
        const val NAMES_FROM = 0.42f
        const val YEARS_FROM = 0.6f

        private fun <A, B> pairOf(a: A?, b: B?): Pair<A, B>? = if (a != null && b != null) a to b else null

        /** "~1974", "1974–2010", or nothing at all when neither year is recorded. */
        fun lifespan(person: PersonEntity): String {
            fun year(date: FuzzyDate): String? = date.year?.let { (if (date.approximate) "~" else "") + it }
            val born = year(person.birth)
            val died = year(person.death)
            return when {
                born != null && died != null -> "$born–$died"
                born != null -> born
                died != null -> "†$died"
                else -> ""
            }
        }
    }
}

/** A point on the screen, as a place on the drawing at scale 1. */
internal fun Offset.onDrawing(view: Size, scale: Float, pan: Offset): Offset =
    Offset((x - view.width / 2f - pan.x) / scale, (y - view.height / 2f - pan.y) / scale)
