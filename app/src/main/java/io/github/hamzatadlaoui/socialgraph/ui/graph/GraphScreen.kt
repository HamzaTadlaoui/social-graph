package io.github.hamzatadlaoui.socialgraph.ui.graph

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.ui.LocalArabicNames
import io.github.hamzatadlaoui.socialgraph.ui.NothingYet
import io.github.hamzatadlaoui.socialgraph.ui.TitleBar
import io.github.hamzatadlaoui.socialgraph.ui.drawing.DrawingCanvas
import io.github.hamzatadlaoui.socialgraph.ui.drawing.ListOrDrawing
import io.github.hamzatadlaoui.socialgraph.ui.drawing.NetworkDrawing
import io.github.hamzatadlaoui.socialgraph.ui.drawing.Outline
import io.github.hamzatadlaoui.socialgraph.ui.drawing.OutlineGroup
import io.github.hamzatadlaoui.socialgraph.ui.drawing.OutlineRow
import io.github.hamzatadlaoui.socialgraph.ui.drawing.PickedPerson
import io.github.hamzatadlaoui.socialgraph.ui.drawing.Stepper
import io.github.hamzatadlaoui.socialgraph.ui.drawing.ZoomButtons
import io.github.hamzatadlaoui.socialgraph.ui.drawing.drawingColours
import io.github.hamzatadlaoui.socialgraph.ui.drawing.rememberAsList
import io.github.hamzatadlaoui.socialgraph.ui.drawing.rememberLabels
import io.github.hamzatadlaoui.socialgraph.ui.firstName
import io.github.hamzatadlaoui.socialgraph.ui.name
import io.github.hamzatadlaoui.socialgraph.ui.person.PathStep
import io.github.hamzatadlaoui.socialgraph.ui.phrase
import io.github.hamzatadlaoui.socialgraph.ui.rememberPortraits

/**
 * The network as a picture (section 5.3): whoever is at the centre, everyone
 * within the chosen number of steps, and the ties between them. Drag with a
 * finger, pinch or use the buttons to get closer, tap a face to do something
 * with it - or read the same people as a list.
 *
 * Drawn by hand on a canvas rather than with a graph library - it is a few
 * dozen lines, and it keeps the dependency list short enough for F-Droid.
 */
@Composable
fun GraphScreen(viewModel: GraphViewModel, photos: PhotoStore, onOpenPerson: (String) -> Unit, onSend: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var asList by rememberAsList()

    Scaffold(
        topBar = {
            TitleBar(state.root?.takeUnless { state.isEmpty }?.name() ?: stringResource(R.string.tab_graph)) {
                // Only worth offering once there is somewhere to go back to.
                if (state.isRecentred) {
                    IconButton(onClick = viewModel::uncentre) { Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.uncentre)) }
                }
                if (!state.isEmpty) {
                    ListOrDrawing(asList) { asList = it }
                    IconButton(onClick = onSend) { Icon(Icons.Default.Share, stringResource(R.string.send_part)) }
                }
            }
        },
    ) { padding ->
        if (!state.loaded) return@Scaffold
        if (state.isEmpty) {
            NothingYet(Icons.Default.Hub, stringResource(R.string.graph_needs_people), Modifier.padding(padding))
            return@Scaffold
        }
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            // Scrollable: a large font or a long translation should push the
            // row sideways rather than crush what is in it.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(end = 16.dp),
            ) {
                Stepper(
                    text = pluralStringResource(R.plurals.circles, viewModel.depth, viewModel.depth),
                    value = viewModel.depth,
                    range = GraphViewModel.MIN_DEPTH..GraphViewModel.MAX_DEPTH,
                    fewer = R.string.fewer_people,
                    more = R.string.more_people,
                    onChange = viewModel::onDepthChange,
                )
                FilterPicker(viewModel.filter, viewModel::onFilterChange)
            }
            if (asList) Outline(networkOutline(state), photos, onOpenPerson) else Network(viewModel, state, photos, onOpenPerson)
        }
    }
}

/** Which ties are drawn - said on the button itself, since a filter nobody can see is people gone missing. */
@Composable
private fun FilterPicker(filter: TieFilter, onChange: (TieFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = filter != TieFilter.ALL,
            onClick = { open = true },
            label = { Text(stringResource(filter.label)) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
            modifier = Modifier.heightIn(min = 44.dp),
        )
        DropdownMenu(open, onDismissRequest = { open = false }) {
            for (option in TieFilter.entries) {
                DropdownMenuItem(
                    text = { Text(stringResource(option.label)) },
                    leadingIcon = { if (option == filter) Icon(Icons.Default.Check, null) else Box(Modifier.size(24.dp)) },
                    onClick = {
                        onChange(option)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun Network(viewModel: GraphViewModel, state: GraphState, photos: PhotoStore, onOpenPerson: (String) -> Unit) {
    val density = LocalDensity.current
    val arabic = LocalArabicNames.current
    val colours = drawingColours()
    val labels = rememberLabels()
    val viewport = viewModel.viewport
    var view by remember { mutableStateOf(Size.Zero) }
    val drawing = remember(state, view, density, arabic) { NetworkDrawing(state, view, density, arabic) }
    val portraits = rememberPortraits(photos, state.nodes.map { it.person.photo }, with(density) { 68.dp.roundToPx() })
    var selected by remember(state.root?.id) { mutableStateOf<String?>(null) }
    val margin = with(density) { 24.dp.toPx() }

    LaunchedEffect(drawing) {
        viewport.extent = drawing.bounds
        if (!viewport.moved && view != Size.Zero) viewport.lookAt(Offset.Zero, 1f)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        DrawingCanvas(
            viewport = viewport,
            colours = colours,
            description = stringResource(R.string.network_described, state.root?.name().orEmpty(), state.nodes.size.toString()),
            onSize = { view = it },
            onTap = { at, size -> selected = drawing.hit(at, size, viewport.scale, viewport.pan) },
        ) {
            with(drawing) { draw(viewport.scale, viewport.pan, portraits, colours, labels, selected) }
        }
        val person = state.nodes.firstOrNull { it.person.id == selected }?.person
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.align(Alignment.BottomEnd)) {
            ZoomButtons(viewport, onEverything = { viewport.frame(drawing.bounds, view, margin) }, modifier = Modifier.padding(12.dp))
            if (person != null) {
                PickedPerson(
                    person = person,
                    photos = photos,
                    centreLabel = R.string.centre_here,
                    onOpen = { onOpenPerson(person.id) },
                    onCentre = { viewModel.centreOn(person.id) },
                )
            }
        }
    }
}

/** Those closest to the person in the middle, then the next circle out, each with who they are tied to. */
@Composable
private fun networkOutline(state: GraphState): List<OutlineGroup> {
    val root = state.root ?: return emptyList()
    return state.nodes.filter { it.depth > 0 }.groupBy { it.depth }.toSortedMap().map { (depth, nodes) ->
        OutlineGroup(
            title = if (depth == 1) {
                phrase(R.string.outline_direct, root.firstName())
            } else {
                // Not "steps": a friend is further out than a father, though both are one tie away.
                stringResource(R.string.outline_circle, depth.toString())
            },
            rows = nodes.map { node ->
                val type = node.viaType
                val via = node.via
                val under = if (type == null || via == null) {
                    ""
                } else {
                    phrase(R.string.about_through, stringResource(PathStep(node.person, type, "").label), via.firstName())
                }
                OutlineRow(node.person, under)
            },
        )
    }
}
