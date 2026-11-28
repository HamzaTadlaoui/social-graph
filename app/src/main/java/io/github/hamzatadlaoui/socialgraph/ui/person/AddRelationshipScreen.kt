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
import androidx.compose.material3.Checkbox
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
import io.github.hamzatadlaoui.socialgraph.ui.name
import io.github.hamzatadlaoui.socialgraph.ui.firstName
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.FamilyNames
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.TieCategory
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
                // Seven chips, not sixteen: what the tie *is*, with how it
                // stands asked second and only where there is a second
                // question - see TieCategory. Genders do the rest of the
                // work: "father" rather than "parent" needs no chip of its own.
                val seen = viewModel.withPendingGender(subject)
                TiePicker(
                    selected = viewModel.type,
                    subjectName = subject?.firstName().orEmpty(),
                    subjectGender = seen?.effectiveGender ?: Gender.UNKNOWN,
                    askGender = subject != null && subject?.effectiveGender == Gender.UNKNOWN,
                    pendingGender = viewModel.subjectGender,
                    onCategory = viewModel::onCategoryChange,
                    onKind = viewModel::onTypeChange,
                    onGender = viewModel::onSubjectGenderChange,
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

            val exactMatch = matches.any {
                it.fullName.equals(query.trim(), ignoreCase = true) ||
                    it.shownName(arabic = true).equals(query.trim(), ignoreCase = true)
            }
            if (query.isNotBlank() && !exactMatch) {
                item {
                    // The name exactly as it will be created, family name
                    // included when a father's child inherits his.
                    val (first, last) = FamilyNames.split(
                        query,
                        inheritedFamilyName(viewModel.withPendingGender(subject), viewModel.type),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.createAndLink(query, onDone) }
                            .padding(16.dp),
                    ) {
                        Icon(Icons.Default.PersonAdd, null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(
                                R.string.create_and_link,
                                listOf(first, last).filter { it.isNotBlank() }.joinToString(" "),
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    // Saying who the new person is now saves a trip to their
                    // page later, and it is what lets "ibn" find a father.
                    GenderChips(
                        label = stringResource(R.string.gender_of, first),
                        manLabel = stringResource(R.string.gender_man),
                        womanLabel = stringResource(R.string.gender_woman),
                        selected = viewModel.newPersonGender.takeIf { it != Gender.UNKNOWN },
                        onSelect = viewModel::onNewPersonGenderChange,
                        modifier = Modifier.padding(start = 56.dp, end = 16.dp, bottom = 8.dp),
                    )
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
                    Avatar(person.name(), person.photo, photos, size = 40.dp)
                    Text(person.name(), style = MaterialTheme.typography.bodyLarge)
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
 * The seven categories, then - only where there is one - the second choice
 * under the picked one, then, for family, whether the subject is the father
 * or the mother when the app has not been told. The sentence it all adds up
 * to is spelled out underneath, so "is the widow of" never surprises anyone.
 */
@Composable
private fun TiePicker(
    selected: RelationshipType,
    subjectName: String,
    subjectGender: Gender,
    askGender: Boolean,
    pendingGender: Gender?,
    onCategory: (TieCategory) -> Unit,
    onKind: (RelationshipType) -> Unit,
    onGender: (Gender) -> Unit,
) {
    val category = TieCategory.of(selected)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
    ) {
        Text(
            text = stringResource(R.string.relationship_kind),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (option in TieCategory.entries) {
                Choice(
                    selected = option == category,
                    label = stringResource(option.label(subjectGender)),
                    onClick = { onCategory(option) },
                )
            }
        }

        when (category) {
            TieCategory.SIBLING -> Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable {
                    onKind(if (selected == RelationshipType.TWIN_OF) RelationshipType.SIBLING_OF else RelationshipType.TWIN_OF)
                },
            ) {
                Checkbox(checked = selected == RelationshipType.TWIN_OF, onCheckedChange = null)
                Text(stringResource(R.string.kind_twin), modifier = Modifier.padding(start = 8.dp))
            }
            TieCategory.PARTNER, TieCategory.FRIEND, TieCategory.WORK -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (kind in category.kinds) {
                    Choice(
                        selected = kind == selected,
                        label = stringResource(kind.shortLabel(subjectGender)),
                        onClick = { onKind(kind) },
                    )
                }
            }
            else -> Unit
        }

        if (askGender && category.isFamily) {
            val (man, woman) = when (category) {
                TieCategory.PARENT -> R.string.cat_parent_m to R.string.cat_parent_f
                TieCategory.CHILD -> R.string.cat_child_m to R.string.cat_child_f
                TieCategory.SIBLING -> R.string.cat_sibling_m to R.string.cat_sibling_f
                else -> R.string.gender_man to R.string.gender_woman
            }
            GenderChips(
                label = stringResource(R.string.gender_of, subjectName),
                manLabel = stringResource(man),
                womanLabel = stringResource(woman),
                selected = pendingGender,
                onSelect = onGender,
            )
        }

        Text(
            text = stringResource(R.string.relationship_reads, subjectName, stringResource(selected.pickerLabel(subjectGender))),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Choice(selected: Boolean, label: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Default.Check, null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
        } else {
            null
        },
    )
}

/** "Hamza is: father · mother" - tap again to take it back. */
@Composable
private fun GenderChips(
    label: String,
    manLabel: String,
    womanLabel: String,
    selected: Gender?,
    onSelect: (Gender) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Choice(selected = selected == Gender.MAN, label = manLabel, onClick = { onSelect(Gender.MAN) })
        Choice(selected = selected == Gender.WOMAN, label = womanLabel, onClick = { onSelect(Gender.WOMAN) })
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
