package io.github.hamzatadlaoui.socialgraph.ui.family

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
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
import io.github.hamzatadlaoui.socialgraph.ui.drawing.Outline
import io.github.hamzatadlaoui.socialgraph.ui.drawing.OutlineGroup
import io.github.hamzatadlaoui.socialgraph.ui.drawing.OutlineRow
import io.github.hamzatadlaoui.socialgraph.ui.drawing.PickedPerson
import io.github.hamzatadlaoui.socialgraph.ui.drawing.Stepper
import io.github.hamzatadlaoui.socialgraph.ui.drawing.TreeDrawing
import io.github.hamzatadlaoui.socialgraph.ui.drawing.TreeMetrics
import io.github.hamzatadlaoui.socialgraph.ui.drawing.ZoomButtons
import io.github.hamzatadlaoui.socialgraph.ui.drawing.drawingColours
import io.github.hamzatadlaoui.socialgraph.ui.drawing.rememberAsList
import io.github.hamzatadlaoui.socialgraph.ui.drawing.rememberLabels
import io.github.hamzatadlaoui.socialgraph.ui.firstName
import io.github.hamzatadlaoui.socialgraph.ui.name
import io.github.hamzatadlaoui.socialgraph.ui.person.childOf
import io.github.hamzatadlaoui.socialgraph.ui.person.marriedTo
import io.github.hamzatadlaoui.socialgraph.ui.phrase
import io.github.hamzatadlaoui.socialgraph.ui.rememberPortraits

/**
 * The traditional view (section 5.4): parents above, partners beside, children
 * below, and any person in it can become the one it is drawn around. The same
 * people can be read as a list, a generation at a time.
 */
@Composable
fun FamilyScreen(viewModel: FamilyViewModel, photos: PhotoStore, onOpenPerson: (String) -> Unit, onSend: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var asList by rememberAsList()
    val root = state.root

    Scaffold(
        topBar = {
            TitleBar(root?.takeUnless { state.isEmpty }?.let { phrase(R.string.family_of, it.firstName()) } ?: stringResource(R.string.tab_family)) {
                if (state.isRecentred) {
                    IconButton(onClick = viewModel::uncentre) { Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.uncentre)) }
                }
                if (!state.isEmpty) {
                    ListOrDrawing(asList) { asList = it }
                    IconButton(onClick = { root?.let { onSend(it.id) } }) { Icon(Icons.Default.Share, stringResource(R.string.send_part)) }
                }
            }
        },
    ) { padding ->
        if (!state.loaded) return@Scaffold
        if (state.isEmpty) {
            NothingYet(Icons.Default.AccountTree, stringResource(R.string.family_needs_people), Modifier.padding(padding))
            return@Scaffold
        }
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            Stepper(
                text = pluralStringResource(R.plurals.generations, viewModel.generations, viewModel.generations),
                value = viewModel.generations,
                range = FamilyViewModel.MIN_GENERATIONS..FamilyViewModel.MAX_GENERATIONS,
                fewer = R.string.fewer_generations,
                more = R.string.more_generations,
                onChange = viewModel::onGenerationsChange,
            )
            if (asList) Outline(familyOutline(state), photos, onOpenPerson) else Tree(viewModel, state, photos, onOpenPerson)
        }
    }
}

@Composable
private fun Tree(viewModel: FamilyViewModel, state: FamilyState, photos: PhotoStore, onOpenPerson: (String) -> Unit) {
    val density = LocalDensity.current
    val arabic = LocalArabicNames.current
    val colours = drawingColours()
    val labels = rememberLabels()
    val viewport = viewModel.viewport
    val metrics = remember(density) { TreeMetrics(density) }
    val drawing = remember(state, metrics, arabic) { TreeDrawing(state, metrics, arabic) }
    // Decoded once, at the size a face has before any zoom.
    val portraits = rememberPortraits(photos, state.nodes.map { it.person.photo }, metrics.portrait.toInt())
    var selected by remember(state.root?.id) { mutableStateOf<String?>(null) }
    var view by remember { mutableStateOf(Size.Zero) }
    val margin = with(density) { 24.dp.toPx() }

    // A family is drawn to be seen whole - as long as that still leaves the
    // names big enough to read. When it does not, it opens on whoever it is
    // about, close enough to recognise people, and the rest is a drag or a
    // button away.
    LaunchedEffect(drawing, view) {
        viewport.extent = drawing.bounds
        if (viewport.moved || view == Size.Zero) return@LaunchedEffect
        viewport.frame(drawing.bounds, view, margin)
        if (viewport.scale < READABLE) viewport.lookAt(drawing.centreOf(state.root?.id) ?: Offset.Zero, READABLE)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        DrawingCanvas(
            viewport = viewport,
            colours = colours,
            description = stringResource(R.string.tree_described, state.root?.name().orEmpty(), state.nodes.size.toString()),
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
                    centreLabel = R.string.tree_from_here,
                    onOpen = { onOpenPerson(person.id) },
                    onCentre = { viewModel.rootOn(person.id) },
                )
            }
        }
    }
}

/** A generation at a time, from the one before the person it is about: their parents, them and theirs, their children. */
@Composable
private fun familyOutline(state: FamilyState): List<OutlineGroup> {
    val root = state.root ?: return emptyList()
    val byId = state.nodes.associate { it.person.id to it.person }
    val parentsOf = state.descents.groupBy({ it.second }, { it.first })
    val partnersOf = (state.couples + state.couples.map { (a, b) -> b to a }).groupBy({ it.first }, { it.second })
    return state.nodes.groupBy { it.place.generation }.toSortedMap().map { (generation, nodes) ->
        OutlineGroup(
            title = when (generation) {
                0 -> phrase(R.string.outline_same, root.firstName())
                -1 -> stringResource(R.string.outline_parents)
                -2 -> stringResource(R.string.outline_grandparents)
                1 -> stringResource(R.string.outline_children)
                2 -> stringResource(R.string.outline_grandchildren)
                else -> if (generation < 0) {
                    pluralStringResource(R.plurals.outline_before, -generation, -generation)
                } else {
                    pluralStringResource(R.plurals.outline_after, generation, generation)
                }
            },
            rows = nodes.sortedBy { it.place.column }.map { node ->
                val parents = parentsOf[node.person.id].orEmpty().mapNotNull(byId::get)
                val partner = partnersOf[node.person.id].orEmpty().firstNotNullOfOrNull(byId::get)
                OutlineRow(
                    node.person,
                    listOfNotNull(
                        TreeDrawing.lifespan(node.person).ifEmpty { null },
                        when {
                            parents.isNotEmpty() -> childOf(node.person, parents)
                            partner != null -> marriedTo(node.person, partner)
                            else -> null
                        },
                    ).joinToString(" · "),
                )
            },
        )
    }
}

/** The scale under which a name on the tree is more of a guess than a word. */
private const val READABLE = 0.72f
