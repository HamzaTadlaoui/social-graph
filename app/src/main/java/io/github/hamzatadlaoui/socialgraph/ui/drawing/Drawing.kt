package io.github.hamzatadlaoui.socialgraph.ui.drawing

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import io.github.hamzatadlaoui.socialgraph.ui.drawPortrait
import io.github.hamzatadlaoui.socialgraph.ui.theme.Condensed
import kotlin.math.roundToInt

/** What the two drawings are coloured with, read off the theme once: a canvas cannot ask it. */
@Immutable
data class DrawingColours(
    val ground: Color,
    val surface: Color,
    val plate: Color,
    val line: Color,
    val grid: Color,
    val accent: Color,
    val root: Color,
    val name: Color,
    val dim: Color,
)

@Composable
fun drawingColours(): DrawingColours = drawingColours(MaterialTheme.colorScheme)

fun drawingColours(scheme: ColorScheme): DrawingColours = scheme.run {
    DrawingColours(background, surface, surfaceVariant, outline, outlineVariant, primary, tertiary, onSurface, onSurfaceVariant)
}

/**
 * Names already laid out, so that dragging a drawing about does not lay every
 * one of them out again for each frame - which with a few hundred people on
 * screen took three times as long as a frame lasts.
 *
 * Sizes are kept to steps of a tenth, so a pinch uses the same few layouts
 * all the way through rather than new ones for every hair's breadth.
 */
class Labels(private val measurer: TextMeasurer) {
    private data class Key(val text: String, val tenths: Int, val width: Int)

    private val laid = HashMap<Key, TextLayoutResult>()

    fun get(text: String, sizeSp: Float, maxWidth: Float): TextLayoutResult {
        val key = Key(text, (sizeSp * 10).roundToInt(), (maxWidth / STEP).toInt().coerceAtLeast(1))
        if (laid.size > MOST) laid.clear()
        return laid.getOrPut(key) {
            measurer.measure(
                text = text,
                style = TextStyle(fontFamily = Condensed, fontSize = (key.tenths / 10f).sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = (key.width * STEP).toInt()),
            )
        }
    }

    private companion object {
        const val STEP = 8f
        const val MOST = 6_000
    }
}

@Composable
fun rememberLabels(): Labels {
    // None of the measurer's own: eight entries among hundreds only get in the way.
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    return remember(measurer, density.density, density.fontScale, LocalLayoutDirection.current) { Labels(measurer) }
}

/** How much a name grows and shrinks with the zoom: less than the drawing does, so it can be read from further away. */
internal fun nameZoom(scale: Float): Float = (scale.coerceIn(0.8f, 1.6f) * 10).roundToInt() / 10f

/** A face, or initials where there is none yet, in a square frame. */
internal fun DrawScope.drawFace(
    frame: Rect,
    portrait: ImageBitmap?,
    initials: String,
    colours: DrawingColours,
    border: Color,
    borderWidth: Float,
    labels: Labels,
) {
    // A backing square first, so a line running underneath does not show
    // through a photograph with transparency.
    drawRect(colours.surface, frame.topLeft, frame.size)
    if (portrait != null) {
        drawPortrait(portrait, frame.left, frame.top, frame.width)
    } else {
        drawRect(colours.plate, frame.topLeft, frame.size)
        // In the name's own colour: in the frame's, a dim line colour on a
        // dark plate, the letters could hardly be read.
        val mark = labels.get(initials, (frame.width * 0.42f).toSp().value, frame.width)
        drawText(mark, colours.name, Offset(frame.center.x - mark.size.width / 2f, frame.center.y - mark.size.height / 2f))
    }
    drawRect(border, frame.topLeft, frame.size, style = Stroke(width = borderWidth))
}

/**
 * A name on a small plate fit tightly round it, and a second line under it
 * when there is one. Hands back the plate.
 */
internal fun DrawScope.drawNamePlate(
    name: TextLayoutResult,
    under: TextLayoutResult?,
    centreX: Float,
    top: Float,
    scale: Float,
    colours: DrawingColours,
    border: Color,
): Rect {
    val padX = 5f * scale
    val padY = 3f * scale
    val gap = 1f * scale
    val textWidth = maxOf(name.size.width, under?.size?.width ?: 0)
    val textHeight = name.size.height + (under?.let { it.size.height + gap } ?: 0f)
    val plate = Rect(Offset(centreX - textWidth / 2f - padX, top), Size(textWidth + padX * 2f, textHeight + padY * 2f))
    drawRect(colours.plate, plate.topLeft, plate.size)
    drawRect(border, plate.topLeft, plate.size, style = Stroke(width = 1f * scale))
    drawText(name, colours.name, Offset(centreX - name.size.width / 2f, plate.top + padY))
    if (under != null) {
        drawText(under, colours.dim, Offset(centreX - under.size.width / 2f, plate.top + padY + name.size.height + gap))
    }
    return plate
}
