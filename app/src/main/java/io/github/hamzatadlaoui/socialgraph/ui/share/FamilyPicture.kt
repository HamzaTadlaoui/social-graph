package io.github.hamzatadlaoui.socialgraph.ui.share

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.export.FileDesk
import io.github.hamzatadlaoui.socialgraph.graph.Point
import io.github.hamzatadlaoui.socialgraph.ui.Faces
import io.github.hamzatadlaoui.socialgraph.ui.drawGrid
import io.github.hamzatadlaoui.socialgraph.ui.drawing.DrawingColours
import io.github.hamzatadlaoui.socialgraph.ui.drawing.Labels
import io.github.hamzatadlaoui.socialgraph.ui.drawing.NetworkDrawing
import io.github.hamzatadlaoui.socialgraph.ui.drawing.TreeDrawing
import io.github.hamzatadlaoui.socialgraph.ui.drawing.TreeMetrics
import io.github.hamzatadlaoui.socialgraph.ui.family.FamilyState
import io.github.hamzatadlaoui.socialgraph.ui.graph.GraphNode
import io.github.hamzatadlaoui.socialgraph.ui.graph.GraphState
import java.io.File
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The people being sent, as a picture anybody can open: their family tree, or
 * the network around them when there are friends among them.
 *
 * Drawn from the rows that would have gone in the file and nothing else, so
 * somebody taken off the list is not on it, and a birthday left out is not
 * written under a name. Everybody who is on the list is in the picture.
 */
object FamilyPicture {

    /**
     * Written as a PNG in the outbox. [titleOf] is told whether it is a family
     * tree. Sized so that a name can still be read after a chat app has
     * squeezed the picture, and no larger than a phone can hold.
     */
    suspend fun write(
        desk: FileDesk,
        part: Contents,
        rootId: String?,
        titleOf: (tree: Boolean) -> String,
        fileName: String,
        photos: PhotoStore,
        colours: DrawingColours,
        measurer: TextMeasurer,
        arabic: Boolean,
    ): File? = withContext(Dispatchers.Default) {
        runCatching {
            val root = part.people.firstOrNull { it.id == rootId } ?: part.people.first()
            val density = Density(DENSITY)
            val metrics = TreeMetrics(density)
            val faces = part.people.map { it.photo }.filter { it.isNotEmpty() }.distinct()
                .mapNotNull { name -> Faces.load(photos, name, metrics.portrait.toInt())?.let { name to it.asImageBitmap() } }.toMap()

            val family = FamilyState.of(root, part.people, part.relationships, generations = 30)
            val image = if (family.nodes.mapTo(HashSet()) { it.person.id }.size == part.people.size) {
                val tree = TreeDrawing(family, metrics, arabic)
                onPaper(tree.bounds, titleOf(true), density, colours, measurer, arabic) { scale, pan, labels ->
                    with(tree) { draw(scale, pan, faces, colours, labels) }
                }
            } else {
                val around = Size(ROOM * DENSITY, ROOM * DENSITY)
                val network = NetworkDrawing(everybody(root, part), around, density, arabic)
                onPaper(network.bounds, titleOf(false), density, colours, measurer, arabic) { scale, pan, labels ->
                    with(network) { draw(scale, pan, faces, colours, labels) }
                }
            }
            val target = File(desk.freshOutbox(), fileName)
            target.outputStream().use { check(image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)) }
            target
        }.getOrNull()
    }

    /**
     * The whole of [part] around [root]. Whoever is tied to nobody else in it
     * - the person in between was taken off the list - stands in a row
     * underneath rather than being left out without a word.
     */
    internal fun everybody(root: PersonEntity, part: Contents): GraphState {
        val state = GraphState.of(root, part.people, part.relationships, depth = 1_000)
        val drawn = state.nodes.mapTo(HashSet()) { it.person.id }
        val alone = part.people.filter { it.id !in drawn }
        val below = (state.nodes.maxOfOrNull { it.at.y } ?: 0f) + 0.5f
        return state.copy(
            nodes = state.nodes + alone.mapIndexed { i, person ->
                val row = i / PER_ROW
                val across = i % PER_ROW - (minOf(alone.size - row * PER_ROW, PER_ROW) - 1) / 2f
                GraphNode(person, Point(across * 0.35f, below + row * 0.35f), depth = 0)
            },
        )
    }

    /** [bounds], a drawing at scale 1, on a sheet of its own with [title] above it. */
    private fun onPaper(
        bounds: Rect,
        title: String,
        density: Density,
        colours: DrawingColours,
        measurer: TextMeasurer,
        arabic: Boolean,
        draw: DrawScope.(scale: Float, pan: Offset, labels: Labels) -> Unit,
    ): ImageBitmap {
        val margin = with(density) { 36.dp.toPx() }
        val head = with(density) { 64.dp.toPx() }
        val wide = maxOf(bounds.width, with(density) { 280.dp.toPx() }) + margin * 2
        val high = bounds.height + margin * 2 + head
        val scale = minOf(1f, sqrt(MOST_PIXELS / (wide * high)), MOST_SIDE / wide, MOST_SIDE / high)
        val size = Size(wide * scale, high * scale)
        val image = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
        CanvasDrawScope().draw(density, if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr, Canvas(image), size) {
            drawRect(colours.ground)
            drawGrid(colours.grid, 24.dp.toPx() * scale, Offset.Zero)
            val labels = Labels(measurer)
            val heading = labels.get(title, 26f * scale.coerceAtLeast(0.5f), size.width - margin)
            drawText(heading, colours.name, Offset((size.width - heading.size.width) / 2f, margin * scale * 0.8f))
            // The middle of the drawing at the middle of what is left under the title.
            draw(scale, Offset(0f, head * scale / 2f) - bounds.center * scale, labels)
        }
        return image
    }

    private const val DENSITY = 2.5f
    private const val MOST_PIXELS = 24_000_000f
    private const val MOST_SIDE = 8_000f

    /** In dp: the space the rings of a network are spread over. */
    private const val ROOM = 230f
    private const val PER_ROW = 6
}
