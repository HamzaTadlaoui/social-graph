package io.github.hamzatadlaoui.socialgraph.ui.drawing

import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.ui.Avatar
import io.github.hamzatadlaoui.socialgraph.ui.BigButton
import io.github.hamzatadlaoui.socialgraph.ui.drawGrid
import io.github.hamzatadlaoui.socialgraph.ui.name

/** What the network and the family tree have in common on screen: the paper, the fingers, the buttons, and the list. */

/**
 * A drawing one can drag, pinch and tap. [description] is what a screen
 * reader says of it: a few hundred faces on a canvas are no use to somebody
 * who cannot see it, so it says where the same people can be read instead.
 */
@Composable
fun DrawingCanvas(
    viewport: Viewport,
    colours: DrawingColours,
    description: String,
    onSize: (Size) -> Unit,
    onTap: (at: Offset, view: Size) -> Unit,
    draw: DrawScope.() -> Unit,
) {
    val tapped by rememberUpdatedState(onTap)
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { onSize(it.toSize()) }
            .semantics { contentDescription = description }
            .pointerInput(viewport) {
                detectTransformGestures { centroid, pan, zoom, _ -> viewport.transform(centroid, pan, zoom, size.toSize()) }
            }
            .pointerInput(viewport) { detectTapGestures { tapped(it, size.toSize()) } },
    ) {
        // Graph paper stops being paper once its lines are nearly touching.
        var step = 24.dp.toPx() * viewport.scale
        while (step < 14.dp.toPx()) step *= 4
        drawGrid(colours.grid, step, viewport.pan)
        draw()
    }
}

/** Closer, further, everything: for whoever has one steady finger rather than two. */
@Composable
fun ZoomButtons(viewport: Viewport, onEverything: () -> Unit, modifier: Modifier = Modifier) {
    Surface(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = modifier) {
        Column {
            ZoomButton(Icons.Default.Add, R.string.zoom_in) { viewport.zoom(1.4f) }
            ZoomButton(Icons.Default.Remove, R.string.zoom_out) { viewport.zoom(1 / 1.4f) }
            ZoomButton(Icons.Default.ZoomOutMap, R.string.graph_everyone, onEverything)
        }
    }
}

@Composable
private fun ZoomButton(icon: ImageVector, label: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(52.dp)) { Icon(icon, stringResource(label)) }
}

/** Who was tapped, and the two things to do about it. */
@Composable
fun PickedPerson(person: PersonEntity, photos: PhotoStore, centreLabel: Int, onOpen: () -> Unit, onCentre: () -> Unit, modifier: Modifier = Modifier) {
    Surface(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = modifier.fillMaxWidth().padding(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(person.name(), person.photo, photos, size = 48.dp)
                Text(person.name(), style = MaterialTheme.typography.titleLarge)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(stringResource(R.string.open_profile), onOpen, Modifier.weight(1f))
                BigButton(stringResource(centreLabel), onCentre, Modifier.weight(1f), quiet = true)
            }
        }
    }
}

/** "−  2 generations  +": what the two buttons do is in what the middle says. */
@Composable
fun Stepper(text: String, value: Int, range: IntRange, fewer: Int, more: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(value - 1) }, enabled = value > range.first) {
            Icon(Icons.Default.Remove, stringResource(fewer))
        }
        Text(text, style = MaterialTheme.typography.titleSmall)
        IconButton(onClick = { onChange(value + 1) }, enabled = value < range.last) {
            Icon(Icons.Default.Add, stringResource(more))
        }
    }
}

/** The other way of looking at the same people, named by what it would show. */
@Composable
fun ListOrDrawing(asList: Boolean, onChange: (Boolean) -> Unit) {
    TextButton(onClick = { onChange(!asList) }) {
        Icon(if (asList) Icons.Default.AccountTree else Icons.AutoMirrored.Filled.List, null, modifier = Modifier.padding(end = 6.dp).size(20.dp))
        Text(stringResource(if (asList) R.string.as_drawing else R.string.as_list))
    }
}

/** Whether to open on the list: yes for anyone who has the phone read out to them. */
@Composable
fun rememberAsList(): androidx.compose.runtime.MutableState<Boolean> {
    val context = LocalContext.current
    val spoken = remember { context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true }
    return rememberSaveable { mutableStateOf(spoken) }
}

/** A stretch of the list: everyone one generation up, everyone two steps away. */
data class OutlineGroup(val title: String, val rows: List<OutlineRow>)

data class OutlineRow(val person: PersonEntity, val under: String)

/** The same people as the drawing, in words, nearest first. */
@Composable
fun Outline(groups: List<OutlineGroup>, photos: PhotoStore, onOpenPerson: (String) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), modifier = modifier.fillMaxSize()) {
        for (group in groups) {
            item(key = "group:${group.title}") {
                Text(
                    text = "${group.title} (${group.rows.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp).semantics { heading() },
                )
            }
            items(group.rows, key = { it.person.id }) { row ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPerson(row.person.id) }
                        .heightIn(min = 68.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Avatar(row.person.name(), row.person.photo, photos, size = 52.dp)
                    Column {
                        Text(row.person.name(), style = MaterialTheme.typography.titleMedium)
                        if (row.under.isNotEmpty()) {
                            Text(row.under, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
