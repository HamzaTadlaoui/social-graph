package io.github.hamzatadlaoui.socialgraph.ui.person

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt

/**
 * The top of a person's page, which leaves with the first scroll and comes
 * back at the top of the list. Pinned, it was fine at an ordinary size of
 * text; at twice that, or with the phone on its side, it was all there was
 * room for.
 */
class CollapsingHeader {
    private var height by mutableIntStateOf(0)
    private var gone by mutableFloatStateOf(0f)

    /** Far enough gone that the name in it can no longer be read. */
    val isAway: Boolean get() = height > 0 && gone > height * 0.6f

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
            if (available.y < 0) move(-available.y) else Offset.Zero

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
            if (available.y > 0) move(-available.y) else Offset.Zero
    }

    private fun move(by: Float): Offset {
        val before = gone
        gone = (gone + by).coerceIn(0f, height.toFloat())
        return Offset(0f, before - gone)
    }

    internal fun measured(height: Int) {
        this.height = height
        gone = gone.coerceIn(0f, height.toFloat())
    }

    internal val hidden: Int get() = gone.roundToInt()
}

fun Modifier.collapsing(header: CollapsingHeader): Modifier = clipToBounds().layout { measurable, constraints ->
    val placed = measurable.measure(constraints.copy(maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
    header.measured(placed.height)
    layout(placed.width, placed.height - header.hidden) { placed.place(0, -header.hidden) }
}
