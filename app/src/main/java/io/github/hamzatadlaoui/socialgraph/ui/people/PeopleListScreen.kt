package io.github.hamzatadlaoui.socialgraph.ui.people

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.booleanResource
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import io.github.hamzatadlaoui.socialgraph.model.UpcomingBirthday
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.ui.firstName
import io.github.hamzatadlaoui.socialgraph.ui.name
import io.github.hamzatadlaoui.socialgraph.graph.formatNasab
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.ui.Avatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleListScreen(
    viewModel: PeopleViewModel,
    photos: PhotoStore,
    onOpenPerson: (String) -> Unit,
    onAddPerson: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val people by viewModel.people.collectAsStateWithLifecycle()
    val lineages by viewModel.lineages.collectAsStateWithLifecycle()
    val birthdays by viewModel.birthdays.collectAsStateWithLifecycle()
    val showNasab = booleanResource(R.bool.show_nasab)
    val ibn = stringResource(R.string.nasab_ibn)
    val bint = stringResource(R.string.nasab_bint)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_people)) },
                actions = {
                    IconButton(onClick = onOpenContacts) {
                        Icon(Icons.Default.Contacts, stringResource(R.string.contacts_suggest))
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, stringResource(R.string.settings))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddPerson) {
                Icon(Icons.Default.Add, stringResource(R.string.add_person))
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                placeholder = { Text(stringResource(R.string.search_people)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )

            if (people.isEmpty()) {
                EmptyPeople(searching = query.isNotBlank())
            } else {
                LazyColumn {
                    if (query.isBlank() && birthdays.isNotEmpty()) {
                        item(key = "birthdays") {
                            Birthdays(birthdays, photos, onOpenPerson)
                        }
                    }
                    items(people, key = { it.id }) { person ->
                        val nasab = if (showNasab) {
                            formatNasab(
                                name = person.firstName(),
                                isDaughter = person.effectiveGender == Gender.WOMAN,
                                ancestors = lineages[person.id].orEmpty().map { it.firstName() },
                                familyName = "",
                                ibn = ibn,
                                bint = bint,
                            )
                        } else {
                            ""
                        }
                        PersonRow(person, nasab, photos) { onOpenPerson(person.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonRow(person: PersonEntity, nasab: String, photos: PhotoStore, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Avatar(name = person.name(), photo = person.photo, photos = photos)
        Column {
            Text(person.name(), style = MaterialTheme.typography.bodyLarge)
            if (nasab.isNotEmpty()) {
                Text(
                    text = nasab,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (person.nickname.isNotBlank()) {
                Text(
                    text = person.nickname,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Whose birthday is coming up, soonest first - today's in amber, the way the app marks what wants attention. */
@Composable
private fun Birthdays(
    birthdays: List<Pair<PersonEntity, UpcomingBirthday>>,
    photos: PhotoStore,
    onOpenPerson: (String) -> Unit,
) {
    val months = stringArrayResource(R.array.months)
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text = stringResource(R.string.birthdays_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        for ((person, birthday) in birthdays.take(BIRTHDAYS_SHOWN)) {
            val today = birthday.daysAway == 0
            val whenText = when (birthday.daysAway) {
                0 -> stringResource(R.string.birthday_today)
                1 -> stringResource(R.string.birthday_tomorrow)
                else -> pluralStringResource(R.plurals.birthday_in_days, birthday.daysAway, birthday.daysAway)
            }
            val line = listOfNotNull(
                whenText,
                "${birthday.on.day} ${months.getOrElse(birthday.on.month - 1) { "" }}",
                birthday.turning?.let { stringResource(R.string.birthday_turns, it) },
            ).joinToString(" · ")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenPerson(person.id) }
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Icon(
                    Icons.Default.Cake,
                    contentDescription = null,
                    tint = if (today) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Avatar(name = person.name(), photo = person.photo, photos = photos, size = 32.dp)
                Column {
                    Text(person.name(), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (today) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
    }
}

private const val BIRTHDAYS_SHOWN = 5

@Composable
private fun EmptyPeople(searching: Boolean) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(if (searching) R.string.no_one_found else R.string.no_one_yet),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
