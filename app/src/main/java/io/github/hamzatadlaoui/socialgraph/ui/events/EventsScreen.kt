package io.github.hamzatadlaoui.socialgraph.ui.events

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.Day
import io.github.hamzatadlaoui.socialgraph.model.EventKind
import io.github.hamzatadlaoui.socialgraph.model.OccasionKind
import io.github.hamzatadlaoui.socialgraph.ui.Avatar
import io.github.hamzatadlaoui.socialgraph.ui.calendar.OccasionText
import io.github.hamzatadlaoui.socialgraph.ui.display
import io.github.hamzatadlaoui.socialgraph.ui.name

/**
 * The Calendar tab: the year ahead first - every birthday, memorial,
 * anniversary, yearly event and personal date, a month at a time - then
 * every event recorded, newest first. Events are still made only here, the
 * same way the document shelf is the one place a file is filed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsScreen(
    viewModel: EventsViewModel,
    photos: PhotoStore,
    onOpenEvent: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
    onOpenTimeline: () -> Unit,
) {
    val events by viewModel.events.collectAsStateWithLifecycle()
    val upcoming by viewModel.upcoming.collectAsStateWithLifecycle()
    val searching = viewModel.query.isNotBlank()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_calendar)) },
                actions = {
                    IconButton(onClick = onOpenTimeline) {
                        Icon(Icons.Default.History, stringResource(R.string.timeline))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { viewModel.createDraft { onOpenEvent(it.id) } }) {
                Icon(Icons.Default.Add, stringResource(R.string.add_event))
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = viewModel.query,
                onValueChange = viewModel::onQueryChange,
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                placeholder = { Text(stringResource(R.string.search_calendar)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                section(R.string.calendar_coming_up)
                if (upcoming.isEmpty()) {
                    note(if (searching) R.string.calendar_nothing_found else R.string.calendar_nothing)
                } else {
                    comingUp(upcoming, photos, onOpenEvent, onOpenPerson)
                }

                section(R.string.calendar_all_events)
                if (events.isEmpty()) {
                    note(if (searching) R.string.no_events_found else R.string.no_events_yet)
                } else {
                    items(events, key = { "event:${it.id}" }) { event ->
                        EventRow(event, onClick = { onOpenEvent(event.id) })
                    }
                }

                // Room for the floating button to sit without covering the last row.
                item(key = "end") { Spacer(Modifier.height(88.dp)) }
            }
        }
    }
}

/** The dates ahead, under a heading for each month. */
private fun LazyListScope.comingUp(
    upcoming: List<CalendarEntry>,
    photos: PhotoStore,
    onOpenEvent: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
) {
    for ((month, entries) in upcoming.groupBy { it.occasion.on.year to it.occasion.on.month }) {
        item(key = "month:${month.first}-${month.second}") {
            val months = stringArrayResource(R.array.months)
            Text(
                text = "${months.getOrElse(month.second - 1) { "" }} ${month.first}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
            )
        }
        items(entries, key = { it.occasion.key }) { entry ->
            OccasionRow(
                entry = entry,
                photos = photos,
                onClick = {
                    val eventId = entry.occasion.eventId
                    val personId = entry.people.firstOrNull()?.id
                    when {
                        eventId != null -> onOpenEvent(eventId)
                        personId != null -> onOpenPerson(personId)
                    }
                },
            )
        }
    }
}

@Composable
private fun OccasionRow(entry: CalendarEntry, photos: PhotoStore, onClick: () -> Unit) {
    val occasion = entry.occasion
    val resources = LocalResources.current
    val names = entry.people.associate { it.id to it.name() }
    val today = occasion.daysAway == 0
    val accent = if (today) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        DayBlock(occasion.on, today)
        Faces(entry, photos)
        Column(modifier = Modifier.weight(1f)) {
            // Who on the left, how soon on the right; what kind of day under both.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = OccasionText.title(resources, occasion) { names[it] },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = OccasionText.whenAway(resources, occasion.daysAway),
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    maxLines = 1,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(occasion.kind.icon(occasion.eventKind), null, tint = accent, modifier = Modifier.size(14.dp))
                Text(
                    text = OccasionText.detail(resources, occasion),
                    style = MaterialTheme.typography.bodySmall,
                    color = accent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The day of the month, big, over its weekday - a page off a calendar. */
@Composable
private fun DayBlock(day: Day, today: Boolean) {
    val weekdays = stringArrayResource(R.array.weekdays_short)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(44.dp)
            .background(
                if (today) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            )
            .padding(vertical = 4.dp),
    ) {
        Text(
            text = day.day.toString(),
            style = MaterialTheme.typography.titleLarge,
            color = if (today) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = weekdays.getOrElse(day.weekday) { "" },
            style = MaterialTheme.typography.labelSmall,
            color = if (today) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Who it is about: their face, both faces for a tie, or what kind of event it is. */
@Composable
private fun Faces(entry: CalendarEntry, photos: PhotoStore) {
    val people = entry.people
    when {
        people.size >= 2 -> Box(modifier = Modifier.size(44.dp)) {
            Avatar(people[0].name(), people[0].photo, photos, size = 30.dp, modifier = Modifier.align(Alignment.TopStart))
            Avatar(people[1].name(), people[1].photo, photos, size = 30.dp, modifier = Modifier.align(Alignment.BottomEnd))
        }
        people.size == 1 -> Avatar(people[0].name(), people[0].photo, photos, size = 44.dp)
        else -> Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Icon(
                (entry.occasion.eventKind ?: EventKind.OTHER).icon,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun OccasionKind.icon(eventKind: EventKind?): ImageVector = when (this) {
    OccasionKind.BIRTHDAY -> Icons.Default.Cake
    OccasionKind.MEMORIAL -> Icons.Default.LocalFlorist
    OccasionKind.ANNIVERSARY -> Icons.Default.Favorite
    OccasionKind.YEARLY_EVENT -> Icons.Default.Repeat
    OccasionKind.EVENT -> (eventKind ?: EventKind.OTHER).icon
    OccasionKind.PERSONAL -> Icons.Default.Star
}

@Composable
private fun EventRow(event: EventEntity, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Icon(event.kind.icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column {
            Text(
                text = event.displayTitle(),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(
                event.date.takeIf { it.isKnown }?.display(),
                event.location.takeIf { it.isNotBlank() },
                if (event.yearly) stringResource(R.string.occasion_every_year) else null,
            ).joinToString(" · ")
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun LazyListScope.section(title: Int) {
    item(key = "section:$title") {
        Column {
            HorizontalDivider()
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
            )
        }
    }
}

private fun LazyListScope.note(text: Int) {
    item(key = "note:$text") {
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}
