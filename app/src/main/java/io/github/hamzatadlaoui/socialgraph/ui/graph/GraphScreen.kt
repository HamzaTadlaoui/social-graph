package io.github.hamzatadlaoui.socialgraph.ui.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOutMap
import kotlin.math.abs
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.ui.drawBrackets
import io.github.hamzatadlaoui.socialgraph.ui.drawPortrait
import io.github.hamzatadlaoui.socialgraph.ui.initials
import io.github.hamzatadlaoui.socialgraph.ui.rememberPortraits
import io.github.hamzatadlaoui.socialgraph.ui.drawGrid
import io.github.hamzatadlaoui.socialgraph.ui.theme.Mono
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.ui.LocalArabicNames
import io.github.hamzatadlaoui.socialgraph.ui.name
import io.github.hamzatadlaoui.socialgraph.ui.firstName
import io.github.hamzatadlaoui.socialgraph.graph.Point
import kotlin.math.hypot

/**
 * The network as a picture (section 5.3): whoever is at the centre, everyone
 * within the chosen number of hops, and the ties between them. Pan with a
 * finger, pinch to zoom, tap a face to do something with it.
 *
 * Drawn by hand on a canvas rather than with a graph library - it is a few
 * dozen lines, and it keeps the dependency list short enough for F-Droid.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphScreen(
    viewModel: GraphViewModel,
    photos: PhotoStore,
    onOpenPerson: (String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isRecentred by viewModel.isRecentred.collectAsStateWithLifecycle()
    val measurer = rememberTextMeasurer()
    val arabicNames = LocalArabicNames.current

    var scale by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var selected by remember { mutableStateOf<String?>(null) }
    var filterOpen by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(Size.Zero) }
    // The board is drawn bigger than the screen on purpose, so names do not
    // pile up; "everyone" pulls back far enough to see the whole of it once.
    var overview by remember { mutableStateOf(false) }

    // Faces on the board, as the game does it. Decoded at the size a node is
    // actually drawn, not at the size the camera took them.
    val portraitPx = with(LocalDensity.current) { ROOT_NODE.roundToPx() }
    val portraits = rememberPortraits(
        photos = photos,
        fileNames = state.nodes.map { it.person.photo },
        sizePx = portraitPx,
    )

    val surface = MaterialTheme.colorScheme.surface
    val plateColour = MaterialTheme.colorScheme.surfaceVariant
    val nodeColour = MaterialTheme.colorScheme.primary
    val rootColour = MaterialTheme.colorScheme.tertiary
    val edgeColour = MaterialTheme.colorScheme.outline
    val gridColour = MaterialTheme.colorScheme.outlineVariant
    val labelColour = MaterialTheme.colorScheme.onSurface

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.root?.name() ?: stringResource(R.string.tab_graph)) },
                actions = {
                    // Only worth offering once there is somewhere to go back to -
                    // on the default view, centred on yourself, there is nothing
                    // this would undo.
                    if (isRecentred) {
                        IconButton(
                            onClick = {
                                viewModel.uncentre()
                                selected = null
                                scale = 1f
                                pan = Offset.Zero
                            },
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.uncentre))
                        }
                    }
                    IconButton(
                        onClick = {
                            if (overview) {
                                scale = 1f
                            } else {
                                scale = fitScale(state.nodes.map { it.at }, canvasSize)
                            }
                            pan = Offset.Zero
                            overview = !overview
                        },
                    ) {
                        Icon(
                            if (overview) Icons.Default.ZoomIn else Icons.Default.ZoomOutMap,
                            stringResource(if (overview) R.string.graph_close_up else R.string.graph_everyone),
                        )
                    }
                    Box {
                        IconButton(onClick = { filterOpen = true }) {
                            Icon(Icons.Default.FilterList, stringResource(R.string.filter_ties))
                        }
                        DropdownMenu(filterOpen, onDismissRequest = { filterOpen = false }) {
                            TieFilter.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(option.label)) },
                                    onClick = {
                                        viewModel.onFilterChange(option)
                                        filterOpen = false
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            // Scrollable: the labels are short, but a large font scale or a long
            // translation should push the row sideways rather than crush a chip.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                // A stepper rather than a row of fixed choices, so the depth is
                // one dial rather than a fixed set of tabs that would need a
                // new one adding every time a wider reach turned out to be
                // worth showing - the same reasoning the family tree's own
                // generations dial already follows.
                IconButton(
                    onClick = {
                        viewModel.onDepthChange((viewModel.depth - 1).coerceAtLeast(MIN_HOPS))
                    },
                    enabled = viewModel.depth > MIN_HOPS,
                ) {
                    Icon(Icons.Default.Remove, stringResource(R.string.fewer_hops))
                }
                Text(
                    text = stringResource(R.string.hops, viewModel.depth),
                    style = MaterialTheme.typography.labelLarge,
                )
                IconButton(
                    onClick = {
                        viewModel.onDepthChange((viewModel.depth + 1).coerceAtMost(MAX_HOPS))
                    },
                    enabled = viewModel.depth < MAX_HOPS,
                ) {
                    Icon(Icons.Default.Add, stringResource(R.string.more_hops))
                }
            }

            if (state.isEmpty) {
                Empty()
                return@Column
            }

            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { canvasSize = it.toSize() }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, panChange, zoom, _ ->
                                scale = (scale * zoom).coerceIn(MIN_SCALE, 4f)
                                pan += panChange
                            }
                        }
                        .pointerInput(state.nodes) {
                            detectTapGestures { tap ->
                                val radii = size.toSize().ringRadii()
                                val centre = Offset(size.width / 2f, size.height / 2f)
                                selected = state.nodes
                                    .minByOrNull { node ->
                                        val at = node.at.toScreen(centre, radii, scale, pan)
                                        hypot(tap.x - at.x, tap.y - at.y)
                                    }
                                    ?.takeIf { node ->
                                        val at = node.at.toScreen(centre, radii, scale, pan)
                                        hypot(tap.x - at.x, tap.y - at.y) < ROOT_NODE.toPx() * scale
                                    }
                                    ?.person?.id
                            }
                        },
                ) {
                    // An ellipse, not a circle: min(width, height) alone would
                    // size the whole network off the narrower dimension and
                    // waste most of a tall phone screen's own height. Width and
                    // height each get to use as much of themselves as they have.
                    val radii = size.ringRadii()
                    val centre = Offset(size.width / 2f, size.height / 2f)
                    val places = state.nodes.associate {
                        it.person.id to it.at.toScreen(centre, radii, scale, pan)
                    }

                    drawGrid(gridColour, 24.dp.toPx() * scale, pan)

                    for (edge in state.edges) {
                        val from = places[edge.fromId] ?: continue
                        val to = places[edge.toId] ?: continue
                        drawLine(edgeColour, from, to, strokeWidth = 1.5f * scale)
                    }

                    for (node in state.nodes) {
                        val at = places[node.person.id] ?: continue
                        val isRoot = node.person.id == state.root?.id
                        val isSelected = node.person.id == selected
                        val side = (if (isRoot) ROOT_NODE else NODE).toPx() * scale
                        val half = side / 2f
                        val frame = Rect(at - Offset(half, half), Size(side, side))
                        val edge = if (isRoot) rootColour else nodeColour

                        // A backing square first, so an edge running underneath
                        // does not show through a photograph with transparency.
                        drawRect(surface, frame.topLeft, frame.size)

                        val face = portraits[node.person.photo]
                        if (face != null) {
                            drawPortrait(face, frame.left, frame.top, side)
                        } else {
                            // No photograph: their initials, the way the list
                            // and the dossier show them.
                            drawRect(plateColour, frame.topLeft, frame.size)
                            val mark = measurer.measure(
                                text = initials(node.person.shownFirstName(arabicNames)),
                                style = TextStyle(
                                    fontFamily = Mono,
                                    fontSize = 13.sp * scale.coerceIn(0.8f, 1.6f),
                                    color = edge,
                                ),
                                maxLines = 1,
                            )
                            drawText(
                                textLayoutResult = mark,
                                topLeft = Offset(
                                    frame.center.x - mark.size.width / 2f,
                                    frame.center.y - mark.size.height / 2f,
                                ),
                            )
                        }

                        // The frame around the face is what says whose board this
                        // is: amber for the centre, cyan for everyone else.
                        drawRect(
                            color = edge,
                            topLeft = frame.topLeft,
                            size = frame.size,
                            style = Stroke(width = (if (isRoot) 2.5f else 1.5f) * scale),
                        )
                        if (isRoot) {
                            drawBrackets(frame, rootColour, 2f * scale, gap = 6f * scale)
                        }

                        val plate = drawPersonName(
                            measurer = measurer,
                            name = node.person.shownFirstName(arabicNames),
                            at = at,
                            below = half + 6f * scale,
                            background = plateColour,
                            border = edge,
                            colour = labelColour,
                            scale = scale,
                        )
                        if (isSelected) {
                            drawBrackets(
                                Rect(frame.left, frame.top, frame.right, plate.bottom),
                                nodeColour,
                                2f * scale,
                                gap = 5f * scale,
                            )
                        }
                    }
                }

                val person = state.nodes.firstOrNull { it.person.id == selected }?.person
                if (person != null) {
                    Card(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(person.name(), style = MaterialTheme.typography.titleMedium)
                            Row {
                                TextButton(onClick = { onOpenPerson(person.id) }) {
                                    Text(stringResource(R.string.open_profile))
                                }
                                TextButton(
                                    onClick = {
                                        viewModel.centreOn(person.id)
                                        selected = null
                                        scale = 1f
                                        pan = Offset.Zero
                                    },
                                ) {
                                    Text(stringResource(R.string.centre_here))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Big enough for a face to be a face, small enough that a network still reads as one. */
private val NODE = 44.dp
private val ROOT_NODE = 56.dp

private const val MIN_HOPS = 1
private const val MAX_HOPS = 6

/**
 * How much further apart two rings sit than a plain "fit the outermost ring
 * to the screen" layout would put them - the gap the game this is drawn
 * after uses between two adjacent portraits runs to four or five times a
 * portrait's own size, not the one-and-a-bit a plain fit gives here. This
 * widens the gap alone: it multiplies where a node sits, not how big it or
 * its label is drawn, so spacing the faces out further does not also blow
 * the faces themselves up past their normal size - that is what pinching to
 * zoom is for, and it stays a choice rather than something this makes for
 * the person before they have touched the screen. Getting near that gap on
 * a hop-3 network only fits by not trying to fit the whole ring on screen at
 * once: the close ties stay generously spaced and legible at their normal
 * size, and reaching a further one is a pan away rather than a squint.
 */
private const val SPACING_BOOST = 2.3f

/** How far the outermost ring sits from the centre, along each axis separately. */
private data class Radii(val x: Float, val y: Float)

/**
 * Width and height each get their own radius, sized off their own extent -
 * not off whichever of the two is smaller, which on a phone screen taller
 * than it is wide meant the network was always sized as if the screen were
 * square, and everything below the width-sized circle sat empty.
 */
private fun Size.ringRadii() = Radii(
    x = width / 2f * 0.88f * SPACING_BOOST,
    y = height / 2f * 0.88f * SPACING_BOOST,
)

/**
 * The zoom at which every node fits on a [canvas] this size, with a margin
 * for the name plates; never closer than the usual view, never further out
 * than the pinch allows.
 */
private fun fitScale(places: List<Point>, canvas: Size): Float {
    if (places.isEmpty() || canvas.width <= 0f || canvas.height <= 0f) return 1f
    val radii = canvas.ringRadii()
    val reachX = places.maxOf { abs(it.x) } * radii.x
    val reachY = places.maxOf { abs(it.y) } * radii.y
    val roomX = canvas.width / 2f * FIT_ROOM
    val roomY = canvas.height / 2f * FIT_ROOM
    val fit = minOf(if (reachX > 0f) roomX / reachX else 1f, if (reachY > 0f) roomY / reachY else 1f)
    return fit.coerceIn(MIN_SCALE, 1f)
}

/** The share of half the screen the outermost node may reach out to when fitting, leaving room for its name. */
private const val FIT_ROOM = 0.8f

/** As far out as pinching goes: far enough to see a whole large network at once. */
private const val MIN_SCALE = 0.15f

/** Unit-ellipse place to a pixel on screen, after the user's pan and zoom. */
private fun Point.toScreen(centre: Offset, radii: Radii, scale: Float, pan: Offset) = Offset(
    x = centre.x + x * radii.x * scale + pan.x,
    y = centre.y + y * radii.y * scale + pan.y,
)

/**
 * The name on a small plate under its marker, so it stays readable where an
 * edge passes behind it. Returns the plate so the caller can bracket it.
 */
private fun DrawScope.drawPersonName(
    measurer: TextMeasurer,
    name: String,
    at: Offset,
    below: Float,
    background: Color,
    border: Color,
    colour: Color,
    scale: Float,
): Rect {
    val style = TextStyle(
        fontFamily = Mono,
        fontSize = 11.sp * scale.coerceIn(0.8f, 1.6f),
        color = colour,
    )
    val laid = measurer.measure(
        text = name,
        style = style,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        constraints = Constraints(maxWidth = (110.dp.toPx() * scale).toInt().coerceAtLeast(1)),
    )

    val padX = 5f * scale
    val padY = 3f * scale
    val plate = Rect(
        offset = Offset(
            x = at.x - laid.size.width / 2f - padX,
            y = at.y + below - padY,
        ),
        size = Size(laid.size.width + padX * 2f, laid.size.height + padY * 2f),
    )

    drawRect(background, plate.topLeft, plate.size)
    drawRect(border, plate.topLeft, plate.size, style = Stroke(width = 1f * scale))
    drawText(laid, topLeft = Offset(plate.left + padX, plate.top + padY))
    return plate
}

@Composable
private fun Empty() {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.graph_needs_people),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
