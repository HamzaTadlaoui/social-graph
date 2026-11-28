package io.github.hamzatadlaoui.socialgraph.ui.timeline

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
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.HeartBroken
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.model.DatedTie
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.Timeline
import io.github.hamzatadlaoui.socialgraph.model.TimelineEntry
import io.github.hamzatadlaoui.socialgraph.model.TimelineKind
import io.github.hamzatadlaoui.socialgraph.ui.display
import io.github.hamzatadlaoui.socialgraph.ui.events.displayTitle
import io.github.hamzatadlaoui.socialgraph.ui.events.icon
import io.github.hamzatadlaoui.socialgraph.ui.name
import io.github.hamzatadlaoui.socialgraph.ui.person.shortLabel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What the screen draws: the entries, and the people and events they point at. */
data class TimelineState(
    val entries: List<TimelineEntry> = emptyList(),
    val people: Map<String, PersonEntity> = emptyMap(),
    val events: Map<String, EventEntity> = emptyMap(),
    val subject: PersonEntity? = null,
)

/**
 * The whole database told in order (section 5.6), or - given [personId] -
 * one person's part of it. Worked out from what is recorded each time, never
 * stored, so a date corrected anywhere is corrected here too.
 */
class TimelineViewModel(repository: PeopleRepository, private val personId: String?) : ViewModel() {

    private val attended: Flow<Set<String>> =
        if (personId == null) flowOf(emptySet()) else repository.eventsOf(personId).map { list -> list.map { it.id }.toSet() }

    val state: StateFlow<TimelineState> = combine(
        repository.people(),
        repository.allRelationships(),
        repository.events(),
        attended,
    ) { people, relationships, events, attendedIds ->
        val all = Timeline.everything(
            births = people.map { it.id to it.birth },
            deaths = people.map { it.id to it.death },
            events = events.map { it.id to it.date },
            ties = relationships
                // Parent and child ties are a birth, already on the line; the
                // rest are only worth a line when they carry a date.
                .filter { it.type != RelationshipType.PARENT_OF && it.type != RelationshipType.CHILD_OF }
                .map { DatedTie(it.pairId, it.fromId, it.toId, it.type, it.start, it.end) },
        )
        val shown = if (personId == null) {
            all
        } else {
            val children = relationships
                .filter { it.fromId == personId && it.type == RelationshipType.PARENT_OF }
                .map { it.toId }
                .toSet()
            Timeline.of(all, personId, children, attendedIds)
        }
        TimelineState(
            entries = shown,
            people = people.associateBy { it.id },
            events = events.associateBy { it.id },
            subject = personId?.let { id -> people.firstOrNull { it.id == id } },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimelineState())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    viewModel: TimelineViewModel,
    onOpenPerson: (String) -> Unit,
    onOpenEvent: (String) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        state.subject?.let { stringResource(R.string.timeline_of, it.name()) }
                            ?: stringResource(R.string.timeline),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        if (state.entries.isEmpty()) {
            Text(
                text = stringResource(R.string.timeline_empty),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(padding).fillMaxWidth().padding(32.dp),
            )
            return@Scaffold
        }

        // Grouped under a heading per year: a timeline is read by the year
        // before anything else.
        val byYear = state.entries.groupBy { it.date.year }
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
            for ((year, entries) in byYear) {
                item(key = "year-$year") {
                    Text(
                        text = year?.toString().orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(entries) { entry ->
                    EntryRow(entry, state, onOpenPerson, onOpenEvent)
                }
            }
        }
    }
}

@Composable
private fun EntryRow(
    entry: TimelineEntry,
    state: TimelineState,
    onOpenPerson: (String) -> Unit,
    onOpenEvent: (String) -> Unit,
) {
    val person = entry.personId?.let { state.people[it] }
    val other = entry.otherId?.let { state.people[it] }
    val event = entry.eventId?.let { state.events[it] }

    val (icon, text) = when (entry.kind) {
        TimelineKind.BIRTH -> Icons.Default.ChildCare to stringResource(R.string.timeline_born, person?.name().orEmpty())
        TimelineKind.DEATH -> Icons.Default.LocalFlorist to stringResource(R.string.timeline_died, person?.name().orEmpty())
        TimelineKind.TIE_BEGAN -> Icons.Default.Favorite to stringResource(
            R.string.timeline_tie_began,
            person?.name().orEmpty(),
            other?.name().orEmpty(),
            stringResource((entry.type ?: RelationshipType.KNOWS).shortLabel(Gender.UNKNOWN)),
        )
        TimelineKind.TIE_ENDED -> Icons.Default.HeartBroken to stringResource(
            R.string.timeline_tie_ended,
            person?.name().orEmpty(),
            other?.name().orEmpty(),
        )
        TimelineKind.EVENT -> (event?.kind?.icon ?: Icons.Default.Favorite) to (event?.displayTitle().orEmpty())
    }
    val open: (() -> Unit)? = when {
        event != null -> { { onOpenEvent(event.id) } }
        person != null -> { { onOpenPerson(person.id) } }
        else -> null
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .let { if (open != null) it.clickable(onClick = open) else it }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            val detail = listOfNotNull(entry.date.display(), event?.location?.takeIf { it.isNotBlank() })
                .joinToString(" · ")
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
