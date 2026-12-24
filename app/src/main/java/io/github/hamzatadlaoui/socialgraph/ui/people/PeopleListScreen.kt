package io.github.hamzatadlaoui.socialgraph.ui.people

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.graph.formatNasab
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.SameNames
import io.github.hamzatadlaoui.socialgraph.ui.AddButton
import io.github.hamzatadlaoui.socialgraph.ui.Avatar
import io.github.hamzatadlaoui.socialgraph.ui.BigButton
import io.github.hamzatadlaoui.socialgraph.ui.LocalArabicNames
import io.github.hamzatadlaoui.socialgraph.ui.NothingYet
import io.github.hamzatadlaoui.socialgraph.ui.TitleBar
import io.github.hamzatadlaoui.socialgraph.ui.firstName
import io.github.hamzatadlaoui.socialgraph.ui.name
import kotlinx.coroutines.launch

/** Everyone, under the letter their name begins with; the screen the app opens on. */
@Composable
fun PeopleListScreen(
    viewModel: PeopleViewModel,
    photos: PhotoStore,
    onOpenPerson: (String) -> Unit,
    /** With a name when one was just looked for and not found. */
    onAddPerson: (name: String) -> Unit,
    onAddFamilyOf: (String) -> Unit,
    onOpenContacts: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFile: (Uri) -> Unit,
) {
    val arabic = LocalArabicNames.current
    LaunchedEffect(arabic) { viewModel.showArabic(arabic) }
    val query by viewModel.query.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TitleBar(stringResource(R.string.tab_people)) {
                if (state.total > 0) {
                    IconButton(onClick = onOpenContacts) {
                        Icon(Icons.Default.Contacts, stringResource(R.string.contacts_suggest))
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, stringResource(R.string.settings))
                }
            }
        },
        floatingActionButton = {
            if (state.total > 0) {
                AddButton(stringResource(R.string.add), Icons.Default.PersonAdd, onClick = { onAddPerson("") })
            }
        },
    ) { padding ->
        if (!state.loaded) return@Scaffold
        if (state.total == 0) {
            StartHere(
                onMe = { first, family -> viewModel.startWithMe(first, family, onAddFamilyOf) },
                onOpenContacts = onOpenContacts,
                onOpenFile = onOpenFile,
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }

        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Default.Clear, stringResource(R.string.clear_search))
                        }
                    }
                },
                placeholder = { Text(stringResource(R.string.search_people)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )

            val backupDue by viewModel.backupDue.collectAsStateWithLifecycle()
            val backUp = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip"), viewModel::backUpTo)
            backupDue?.takeIf { query.isBlank() }?.let {
                BackupReminder(it, onBackUp = { backUp.launch(viewModel.backupName()) }, onLater = viewModel::putBackupOff)
            }

            if (state.lines.isEmpty()) {
                NothingYet(Icons.Default.Search, stringResource(R.string.no_one_found)) {
                    BigButton(
                        text = stringResource(R.string.add_named, query.trim()),
                        icon = Icons.Default.PersonAdd,
                        onClick = { onAddPerson(query.trim()) },
                    )
                }
            } else {
                PeopleList(state, photos, onOpenPerson)
            }
        }
    }
}

@Composable
private fun PeopleList(state: PeopleState, photos: PhotoStore, onOpenPerson: (String) -> Unit) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var choosingLetter by remember { mutableStateOf(false) }

    // A row to each person, and one more above the first name under each letter.
    val letters = remember(state.lines) {
        var row = 0
        state.lines.mapNotNull { line -> line.letter?.let { it to row++ }.also { row++ } }
    }

    LazyColumn(
        state = list,
        // Room for the button to sit without covering the last name.
        contentPadding = PaddingValues(bottom = 96.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        for (line in state.lines) {
            line.letter?.let { letter ->
                stickyHeader(key = "letter:$letter", contentType = "letter") {
                    LetterHeading(letter, state.total.takeIf { letter == letters.first().first }) { choosingLetter = true }
                }
            }
            item(key = line.person.id, contentType = "person") {
                PersonRow(line, photos) { onOpenPerson(line.person.id) }
            }
        }
    }

    if (choosingLetter) {
        LetterChooser(
            letters = letters.map { it.first },
            onPick = { letter ->
                choosingLetter = false
                scope.launch { list.scrollToItem(letters.first { it.first == letter }.second) }
            },
            onDismiss = { choosingLetter = false },
        )
    }
}

/** "B", and at the very top how many there are. Tapped, it offers the other letters: a long list is a long way down. */
@Composable
private fun LetterHeading(letter: String, total: Int?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClickLabel = stringResource(R.string.go_to_letter), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (total != null) {
            Text(
                text = pluralStringResource(R.plurals.people_count, total, total),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LetterChooser(letters: List<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.go_to_letter)) },
        text = {
            FlowRow {
                for (letter in letters) {
                    TextButton(onClick = { onPick(letter) }, modifier = Modifier.size(56.dp)) {
                        Text(letter, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PersonRow(line: PersonLine, photos: PhotoStore, onClick: () -> Unit) {
    val person = line.person
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 68.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Avatar(name = person.name(), photo = person.photo, photos = photos, size = 52.dp)
        Column {
            Text(person.name(), style = MaterialTheme.typography.titleMedium)
            val nasab = nasabOf(line)
            Under(nasab.ifEmpty { hintText(line.hint, line.hintPerson?.firstName(), person.effectiveGender) })
            line.because?.let { Under(it, MaterialTheme.colorScheme.primary) }
            Under(person.nickname)
        }
    }
}

@Composable
private fun Under(text: String?, colour: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    if (!text.isNullOrBlank()) Text(text, style = MaterialTheme.typography.bodySmall, color = colour)
}

@Composable
private fun nasabOf(line: PersonLine): String =
    if (booleanResource(R.bool.show_nasab)) {
        formatNasab(
            name = line.person.firstName(),
            isDaughter = line.person.effectiveGender == Gender.WOMAN,
            ancestors = line.ancestors.map { it.firstName() },
            familyName = "",
            ibn = stringResource(R.string.nasab_ibn),
            bint = stringResource(R.string.nasab_bint),
        )
    } else {
        ""
    }

/** "Daughter of Mourad", "Married to Claire", "Born in 1974": which of the three Adams this is. */
@Composable
fun hintText(hint: SameNames.Hint?, other: String?, gender: Gender): String = when (hint) {
    is SameNames.Hint.ChildOf -> stringResource(
        when (gender) {
            Gender.MAN -> R.string.about_son_of
            Gender.WOMAN -> R.string.about_daughter_of
            Gender.UNKNOWN -> R.string.about_child_of
        },
        other.orEmpty(),
    )
    is SameNames.Hint.PartnerOf -> stringResource(
        when (gender) {
            Gender.MAN -> R.string.about_married_m
            Gender.WOMAN -> R.string.about_married_f
            Gender.UNKNOWN -> R.string.about_married
        },
        other.orEmpty(),
    )
    is SameNames.Hint.BornIn -> stringResource(R.string.born_in, hint.year.toString())
    null -> ""
}

/**
 * The very first screen: one question, whose answer is known to whoever is
 * holding the phone. Everybody else is then "my father", "my sister".
 */
@Composable
private fun StartHere(onMe: (first: String, family: String) -> Unit, onOpenContacts: () -> Unit, onOpenFile: (Uri) -> Unit, modifier: Modifier) {
    var first by rememberSaveable { mutableStateOf("") }
    var family by rememberSaveable { mutableStateOf("") }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) onOpenFile(uri) }
    NothingYet(Icons.Default.Groups, stringResource(R.string.start_hint), modifier) {
        OutlinedTextField(
            value = first,
            onValueChange = { first = it },
            singleLine = true,
            label = { Text(stringResource(R.string.start_your_name)) },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = family,
            onValueChange = { family = it },
            singleLine = true,
            label = { Text(stringResource(R.string.start_your_family_name)) },
            modifier = Modifier.fillMaxWidth(),
        )
        BigButton(stringResource(R.string.start_me), onClick = { onMe(first, family) }, enabled = first.isNotBlank())
        BigButton(stringResource(R.string.start_received), icon = Icons.Default.FileOpen, quiet = true, onClick = { open.launch(arrayOf("*/*")) })
        BigButton(stringResource(R.string.start_contacts), icon = Icons.Default.Contacts, quiet = true, onClick = onOpenContacts)
    }
}
