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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.Day
import io.github.hamzatadlaoui.socialgraph.model.EventKind
import io.github.hamzatadlaoui.socialgraph.model.OccasionKind
import io.github.hamzatadlaoui.socialgraph.ui.AddButton
import io.github.hamzatadlaoui.socialgraph.ui.Avatar
import io.github.hamzatadlaoui.socialgraph.ui.SectionHeading
import io.github.hamzatadlaoui.socialgraph.ui.TitleBar
import io.github.hamzatadlaoui.socialgraph.ui.calendar.OccasionText
import io.github.hamzatadlaoui.socialgraph.ui.display
import io.github.hamzatadlaoui.socialgraph.ui.name

/**
 * The Calendar tab: the year ahead first - every birthday, memorial,
 * anniversary, yearly event and personal date, a month at a time - then
 * every event recorded, newest first. Events are still made only here, the
 * same way the document shelf is the one place a file is filed.
 */
@Composable
fun EventsScreen(
    viewModel: EventsViewModel,
    photos: PhotoStore,
    onOpenEvent: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
    onOpenTimeline: () -> Unit,
    onOpenGaps: () -> Unit,
) {
    val events by viewModel.events.collectAsStateWithLifecycle()
    val upcoming by viewModel.upcoming.collectAsStateWithLifecycle()
    val missing by viewModel.missing.collectAsStateWithLifecycle()
    val searching = viewModel.query.isNotBlank()

    Scaffold(
        topBar = {
            TitleBar(stringResource(R.string.tab_calendar)) {
                TextButton(onClick = onOpenTimeline) {
                    Icon(Icons.Default.History, null, modifier = Modifier.padding(end = 8.dp))
                    Text(stringResource(R.string.the_past))
                }
            }
        },
        floatingActionButton = {
            AddButton(stringResource(R.string.add_event), Icons.Default.Add, onClick = { viewModel.createDraft { onOpenEvent(it.id) } })
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = viewModel.query,
                onValueChange = viewModel::onQueryChange,
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (searching) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Default.Clear, stringResource(R.string.clear_search))
                        }
                    }
                },
                placeholder = { Text(stringResource(R.string.search_calendar)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )

            val ahead = upcoming ?: return@Column
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                section(R.string.calendar_coming_up) {
                    // Part of the heading rather than a row of its own: one that turned
                    // up above the list after it was drawn would start out of sight.
                    if (!searching && missing.questions > 0) GapsRow(missing, onOpenGaps)
                }
                if (ahead.isEmpty()) {
                    note(if (searching) R.string.calendar_nothing_found else R.string.calendar_nothing)
                } else {
                    comingUp(ahead, photos, onOpenEvent, onOpenPerson)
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
                item(key = "end") { Spacer(Modifier.height(96.dp)) }
            }
        }
    }
}

/** How much of the Calendar is missing, and the way to fill it. */
@Composable
private fun GapsRow(missing: EventsViewModel.Missing, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = if (missing.known < missing.of) {
                stringResource(R.string.gaps_birthdays, missing.known.toString(), missing.of.toString())
            } else {
                pluralStringResource(R.plurals.gaps_left, missing.questions, missing.questions.toString())
            },
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = stringResource(R.string.gaps_fill),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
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
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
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
            // Who, then what and how soon. The name has the whole width: beside
            // "in 11 months" there was room for half of it.
            Text(
                text = OccasionText.title(resources, occasion) { names[it] },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(occasion.kind.icon(occasion.eventKind), null, tint = accent, modifier = Modifier.padding(top = 2.dp).size(18.dp))
                Text(
                    // "In 265 days" is a sum, not a date - and the date is right beside it.
                    text = listOfNotNull(
                        OccasionText.detail(resources, occasion).ifEmpty { null },
                        if (occasion.daysAway <= SOON) OccasionText.whenAway(resources, occasion.daysAway) else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                )
            }
        }
    }
}

/** Days ahead worth counting. */
private const val SOON = 31

/** The day of the month, big, over its weekday - a page off a calendar. */
@Composable
private fun DayBlock(day: Day, today: Boolean) {
    val weekdays = stringArrayResource(R.array.weekdays_short)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = 52.dp)
            .background(
                if (today) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            )
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Text(
            text = day.day.toString(),
            style = MaterialTheme.typography.titleLarge,
            color = if (today) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = weekdays.getOrElse(day.weekday) { "" },
            style = MaterialTheme.typography.labelMedium,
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
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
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
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun LazyListScope.section(title: Int, under: @Composable () -> Unit = {}) {
    item(key = "section:$title") {
        Column {
            SectionHeading(stringResource(title))
            under()
        }
    }
}

private fun LazyListScope.note(text: Int) {
    item(key = "note:$text") {
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}
