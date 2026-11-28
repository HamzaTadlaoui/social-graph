package io.github.hamzatadlaoui.socialgraph.ui.person

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.FamilyNames
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.ui.Avatar

/**
 * Pick what the tie is, then who it is with. The other person does not have to
 * exist yet - typing a name nobody answers to offers to create them, which is
 * what lets a whole family be entered without leaving the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRelationshipScreen(
    viewModel: AddRelationshipViewModel,
    subjectName: String,
    photos: PhotoStore,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val matches by viewModel.matches.collectAsStateWithLifecycle()
    val pendingPrompts by viewModel.pendingPrompts.collectAsStateWithLifecycle()
    val subject by viewModel.subject.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.add_relationship)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        // One scrollable list rather than a fixed header over a second one -
        // the chip grid alone can run past a screen's height once every
        // group is shown, and the search field and results below it must
        // still be reachable rather than pushed off the bottom for good.
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
            item {
                Text(
                    text = stringResource(R.string.relationship_subject, subjectName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                )
            }

            item {
                // A dropdown stopped being enough once the list of kinds grew
                // past a dozen - a menu that has to be opened, then
                // scrolled, then closed is more steps than picking a kind of
                // tie should take. Every kind sits here instead, grouped
                // into the handful of categories a person already thinks
                // in, one tap away.
                RelationshipTypeChips(
                    selected = viewModel.type,
                    subjectGender = subject?.effectiveGender ?: Gender.UNKNOWN,
                    onSelect = viewModel::onTypeChange,
                )
            }

            if (viewModel.type == RelationshipType.CUSTOM) {
                item {
                    OutlinedTextField(
                        value = viewModel.customLabel,
                        onValueChange = viewModel::onCustomLabelChange,
                        label = { Text(stringResource(R.string.relationship_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = viewModel::onQueryChange,
                    label = { Text(stringResource(R.string.which_person)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }

            val exactMatch = matches.any { it.fullName.equals(query.trim(), ignoreCase = true) }
            if (query.isNotBlank() && !exactMatch) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.createAndLink(query, onDone) }
                            .padding(16.dp),
                    ) {
                        Icon(Icons.Default.PersonAdd, null, tint = MaterialTheme.colorScheme.primary)
                        // The name exactly as it will be created, family name
                        // included when a father's child inherits his.
                        val (first, last) = FamilyNames.split(query, inheritedFamilyName(subject, viewModel.type))
                        Text(
                            text = stringResource(
                                R.string.create_and_link,
                                listOf(first, last).filter { it.isNotBlank() }.joinToString(" "),
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            items(matches, key = { it.id }) { person ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.linkTo(person.id, onDone) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Avatar(person.fullName, person.photo, photos, size = 40.dp)
                    Text(person.fullName, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }

    val prompt = pendingPrompts.firstOrNull()
    if (prompt != null) {
        AlertDialog(
            onDismissRequest = { viewModel.declinePrompt(prompt) },
            title = { Text(stringResource(R.string.follow_up_title)) },
            text = { Text(followUpQuestion(prompt)) },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmPrompt(prompt) }) {
                    Text(stringResource(R.string.yes))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.declinePrompt(prompt) }) {
                    Text(stringResource(R.string.no))
                }
            },
        )
    }
}

/**
 * Every kind of tie, grouped into the handful of categories a person already
 * thinks in and laid out as chips - tap the right one, nothing to open or
 * close first.
 */
@Composable
private fun RelationshipTypeChips(
    selected: RelationshipType,
    subjectGender: Gender,
    onSelect: (RelationshipType) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.relationship_kind),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RelationshipType.entries.groupBy { it.pickerGroup() }.forEach { (group, types) ->
            Text(
                text = stringResource(group.label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (type in types) {
                    val isSelected = type == selected
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelect(type) },
                        label = { Text(stringResource(type.pickerLabel(subjectGender))) },
                        leadingIcon = if (isSelected) {
                            {
                                Icon(
                                    Icons.Default.Check,
                                    null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun followUpQuestion(prompt: FollowUpPrompt): String = when (prompt.kind) {
    FollowUpKind.CHILD_OF_PARTNER ->
        stringResource(R.string.follow_up_child_of_partner, prompt.newPersonName, prompt.candidateName)
    FollowUpKind.PARTNER_PARENT_OF ->
        stringResource(R.string.follow_up_partner_parent_of, prompt.newPersonName, prompt.candidateName)
    FollowUpKind.PARENT_OF_SIBLING ->
        stringResource(R.string.follow_up_parent_of_sibling, prompt.candidateName, prompt.newPersonName)
}
