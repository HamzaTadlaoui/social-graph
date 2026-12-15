package io.github.hamzatadlaoui.socialgraph.ui.discover

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.graph.DuplicateReason
import io.github.hamzatadlaoui.socialgraph.model.OccasionKind
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.ui.Avatar
import io.github.hamzatadlaoui.socialgraph.ui.person.label
import io.github.hamzatadlaoui.socialgraph.ui.person.pickerLabel

private val titles = listOf(
    R.string.discover_connect,
    R.string.discover_upcoming,
    R.string.discover_insights,
    R.string.discover_duplicates,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    photos: PhotoStore,
    onOpenPerson: (String) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.discover)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            TabRow(selectedTabIndex = tab) {
                titles.forEachIndexed { index, title ->
                    Tab(
                        selected = tab == index,
                        onClick = { tab = index },
                        text = { Text(stringResource(title), maxLines = 1) },
                    )
                }
            }
            when (tab) {
                0 -> ConnectTab(state, viewModel, photos, onOpenPerson)
                1 -> UpcomingTab(state, photos, onOpenPerson)
                2 -> InsightsTab(state, photos, onOpenPerson)
                else -> DuplicatesTab(state, viewModel, photos, onOpenPerson)
            }
        }
    }
}

@Composable
private fun Empty(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(24.dp),
    )
}

@Composable
private fun PersonLine(person: PersonEntity, photos: PhotoStore, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Avatar(name = person.fullName, photo = person.photo, photos = photos)
        Column {
            Text(person.fullName, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---- Connect ---------------------------------------------------------------

@Composable
private fun ConnectTab(
    state: DiscoverState,
    viewModel: DiscoverViewModel,
    photos: PhotoStore,
    onOpenPerson: (String) -> Unit,
) {
    var picking by remember { mutableStateOf<Boolean?>(null) } // true = the "from" end

    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(state.from?.fullName ?: stringResource(R.string.connect_pick_first))
                    }
                    OutlinedButton(onClick = { picking = false }, modifier = Modifier.fillMaxWidth()) {
                        Text(state.to?.fullName ?: stringResource(R.string.connect_pick_second))
                    }
                }
                IconButton(onClick = viewModel::swap) {
                    Icon(Icons.Default.SwapVert, stringResource(R.string.connect_swap))
                }
            }
        }
        val connection = state.connection
        when {
            connection == null -> item { Empty(R.string.connect_hint) }
            connection.steps.isEmpty() -> item { Empty(R.string.connect_none) }
            else -> {
                item {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        connection.kinship?.let {
                            Text(
                                stringResource(R.string.connect_is_their, state.to?.displayName.orEmpty(), stringResource(it.label())),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            pluralStringResource(R.plurals.connect_hops, connection.hops, connection.hops),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(connection.steps) { step ->
                    if (step.type != null) {
                        val phrase = if (step.type == RelationshipType.CUSTOM && step.customLabel.isNotBlank()) {
                            step.customLabel
                        } else stringResource(step.type.pickerLabel())
                        Text(
                            "↓ $phrase",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 32.dp, top = 2.dp, bottom = 2.dp),
                        )
                    }
                    PersonLine(step.person, photos) { onOpenPerson(step.person.id) }
                }
            }
        }
    }

    picking?.let { isFrom ->
        PersonPicker(
            people = state.people,
            onDismiss = { picking = null },
            onPick = {
                if (isFrom) viewModel.chooseFrom(it.id) else viewModel.chooseTo(it.id)
                picking = null
            },
        )
    }
}

@Composable
private fun PersonPicker(people: List<PersonEntity>, onDismiss: () -> Unit, onPick: (PersonEntity) -> Unit) {
    var query by remember { mutableStateOf("") }
    val shown = people.filter { it.fullName.contains(query.trim(), ignoreCase = true) || it.nickname.contains(query.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.connect_choose)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_people)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.padding(top = 8.dp)) {
                    items(shown, key = { it.id }) { person ->
                        Text(
                            person.fullName,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable { onPick(person) }.padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ---- Upcoming --------------------------------------------------------------

@Composable
private fun UpcomingTab(state: DiscoverState, photos: PhotoStore, onOpenPerson: (String) -> Unit) {
    if (state.upcoming.isEmpty()) return Empty(R.string.upcoming_none)
    val months = stringArrayResource(R.array.months)
    LazyColumn {
        items(state.upcoming, key = { "${it.occasion.kind}-${it.person.id}-${it.other?.id}" }) { item ->
            val occasion = item.occasion
            val `when` = when (occasion.daysAway) {
                0 -> stringResource(R.string.upcoming_today)
                1 -> stringResource(R.string.upcoming_tomorrow)
                else -> stringResource(R.string.upcoming_in_days, occasion.daysAway)
            }
            val years = occasion.years
            val what = when (occasion.kind) {
                OccasionKind.BIRTHDAY ->
                    if (years != null) stringResource(R.string.upcoming_turns, years) else stringResource(R.string.upcoming_birthday)
                OccasionKind.ANNIVERSARY ->
                    if (years != null) stringResource(R.string.upcoming_anniversary_years, years) else stringResource(R.string.upcoming_anniversary)
                OccasionKind.REMEMBRANCE ->
                    if (years != null) stringResource(R.string.upcoming_remembrance_years, years) else stringResource(R.string.upcoming_remembrance)
            }
            val names = item.other?.let { "${item.person.displayName} & ${it.displayName}" }
            val line = "${occasion.day} ${months.getOrElse(occasion.month - 1) { "" }} · $what · $`when`"
            PersonLine(item.person, photos, subtitle = if (names != null) "$names — $line" else line) {
                onOpenPerson(item.person.id)
            }
        }
    }
}

// ---- Insights --------------------------------------------------------------

@Composable
private fun InsightsTab(state: DiscoverState, photos: PhotoStore, onOpenPerson: (String) -> Unit) {
    val insights = state.insights
    if (insights == null || insights.people == 0) return Empty(R.string.insights_none)
    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Stat(R.string.insights_people, insights.people)
                Stat(R.string.insights_ties, insights.ties)
                Stat(R.string.insights_family, insights.familyTies)
                Stat(R.string.insights_other, insights.otherTies)
                Stat(R.string.insights_clusters, insights.clusters)
                Stat(R.string.insights_largest, insights.largestCluster)
            }
        }
        if (insights.mostConnected.isNotEmpty()) {
            item { Header(R.string.insights_hubs) }
            items(insights.mostConnected, key = { "hub-${it.personId}" }) { degree ->
                state.peopleById[degree.personId]?.let { person ->
                    PersonLine(person, photos, pluralStringResource(R.plurals.insights_ties_count, degree.ties, degree.ties)) {
                        onOpenPerson(person.id)
                    }
                }
            }
        }
        if (insights.unconnected.isNotEmpty()) {
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
            item { Header(R.string.insights_alone) }
            items(insights.unconnected, key = { "alone-$it" }) { id ->
                state.peopleById[id]?.let { person -> PersonLine(person, photos) { onOpenPerson(person.id) } }
            }
        }
    }
}

@Composable
private fun Header(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun Stat(label: Int, value: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
        Text(value.toString(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
}

// ---- Duplicates ------------------------------------------------------------

@Composable
private fun DuplicatesTab(
    state: DiscoverState,
    viewModel: DiscoverViewModel,
    photos: PhotoStore,
    onOpenPerson: (String) -> Unit,
) {
    var confirming by remember { mutableStateOf<DuplicateSuggestion?>(null) }
    var keepFirst by remember { mutableStateOf(true) }

    if (state.duplicates.isEmpty()) return Empty(R.string.duplicates_none)
    LazyColumn {
        items(state.duplicates, key = { "${it.pair.firstId}-${it.pair.secondId}" }) { suggestion ->
            Column(Modifier.padding(vertical = 8.dp)) {
                PersonLine(suggestion.first, photos) { onOpenPerson(suggestion.first.id) }
                PersonLine(suggestion.second, photos) { onOpenPerson(suggestion.second.id) }
                Text(
                    suggestion.pair.reasons.map { stringResource(it.label()) }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Row(Modifier.padding(horizontal = 8.dp)) {
                    TextButton(onClick = { keepFirst = true; confirming = suggestion }) {
                        Text(stringResource(R.string.duplicates_merge))
                    }
                    TextButton(onClick = { viewModel.dismiss(suggestion.pair) }) {
                        Text(stringResource(R.string.duplicates_not_same))
                    }
                }
            }
            HorizontalDivider()
        }
    }

    confirming?.let { suggestion ->
        val keep = if (keepFirst) suggestion.first else suggestion.second
        val drop = if (keepFirst) suggestion.second else suggestion.first
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(stringResource(R.string.duplicates_merge_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.duplicates_merge_body, keep.fullName, drop.fullName))
                    TextButton(onClick = { keepFirst = !keepFirst }) { Text(stringResource(R.string.duplicates_other_way)) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.merge(keep.id, drop.id)
                    confirming = null
                }) { Text(stringResource(R.string.duplicates_merge)) }
            },
            dismissButton = { TextButton(onClick = { confirming = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun DuplicateReason.label(): Int = when (this) {
    DuplicateReason.SAME_NAME -> R.string.dup_same_name
    DuplicateReason.SWAPPED_NAME -> R.string.dup_swapped
    DuplicateReason.NICKNAME -> R.string.dup_nickname
    DuplicateReason.SIMILAR_SPELLING -> R.string.dup_spelling
    DuplicateReason.SAME_BIRTH -> R.string.dup_birth
}
