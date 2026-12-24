package io.github.hamzatadlaoui.socialgraph.ui.person

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.FamilyNames
import io.github.hamzatadlaoui.socialgraph.model.Kin
import io.github.hamzatadlaoui.socialgraph.ui.Avatar
import io.github.hamzatadlaoui.socialgraph.ui.BigButton
import io.github.hamzatadlaoui.socialgraph.ui.BottomActions
import io.github.hamzatadlaoui.socialgraph.ui.TitleBar
import io.github.hamzatadlaoui.socialgraph.ui.firstName
import io.github.hamzatadlaoui.socialgraph.ui.name
import io.github.hamzatadlaoui.socialgraph.ui.phrase

/**
 * "Karim's… father", then his name. The other person does not have to exist
 * yet - a name nobody answers to is a new person - and after each one the
 * buttons are back for the next, which is what lets a whole family be
 * entered without leaving the screen.
 */
@Composable
fun AddRelationshipScreen(viewModel: AddRelationshipViewModel, photos: PhotoStore, onBack: () -> Unit) {
    val pendingPrompts by viewModel.pendingPrompts.collectAsStateWithLifecycle()
    val subject by viewModel.subject.collectAsStateWithLifecycle()
    val who = subject?.firstName().orEmpty()
    val kin = viewModel.kin

    // Back from a name is a change of mind about the button, not about being here.
    BackHandler(enabled = kin != null) { viewModel.choose(null) }

    Scaffold(
        topBar = {
            TitleBar(
                title = if (kin == null) phrase(R.string.add_family_of, who) else phrase(R.string.kin_of, stringResource(kin.label).lowercase(), who).replaceFirstChar { it.uppercase() },
                onBack = if (kin == null) onBack else ({ viewModel.choose(null) }),
            )
        },
        bottomBar = {
            if (kin == null) {
                BottomActions(Modifier.navigationBarsPadding()) { BigButton(stringResource(R.string.done), onClick = onBack) }
            }
        },
    ) { padding ->
        if (kin == null) {
            KinChooser(viewModel, Modifier.padding(padding))
        } else {
            WhoIsIt(viewModel, kin, who, photos, Modifier.padding(padding))
        }
    }

    pendingPrompts.firstOrNull()?.let { prompt ->
        AlertDialog(
            onDismissRequest = { viewModel.declinePrompt(prompt) },
            title = { Text(stringResource(R.string.follow_up_title)) },
            text = { Text(followUpQuestion(prompt), style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmPrompt(prompt) }) { Text(stringResource(R.string.yes)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.declinePrompt(prompt) }) { Text(stringResource(R.string.no)) }
            },
        )
    }
}

/** What the new person is to this one: big buttons, two by two, each saying who it already is. */
@Composable
private fun KinChooser(viewModel: AddRelationshipViewModel, modifier: Modifier) {
    val already by viewModel.already.collectAsStateWithLifecycle()
    var more by rememberSaveable { mutableStateOf(false) }
    val shown = if (more) Kin.CLOSE + Kin.MORE else Kin.CLOSE
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        items(shown.chunked(2)) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                for (kin in pair) {
                    KinButton(kin, already[kin].orEmpty(), onClick = { viewModel.choose(kin) }, modifier = Modifier.weight(1f))
                }
                if (pair.size == 1) {
                    if (more) {
                        Column(Modifier.weight(1f)) {}
                    } else {
                        MoreButton(onClick = { more = true }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun KinButton(kin: Kin, already: List<PersonEntity>, onClick: () -> Unit, modifier: Modifier) {
    Tile(onClick, modifier) {
        Text(stringResource(kin.label), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (already.isNotEmpty()) {
            Text(
                text = already.map { it.firstName() }.joinToString(stringResource(R.string.list_comma)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MoreButton(onClick: () -> Unit, modifier: Modifier) {
    Tile(onClick, modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.kin_more), style = MaterialTheme.typography.titleMedium)
            Icon(Icons.Default.ExpandMore, null)
        }
    }
}

@Composable
private fun Tile(onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.heightIn(min = 72.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
        ) { content() }
    }
}

/**
 * The name, with the field at the very top and what it finds right under it:
 * on a phone the lower half of the screen is the keyboard, and results behind
 * it looked like no results at all.
 */
@Composable
private fun WhoIsIt(viewModel: AddRelationshipViewModel, kin: Kin, who: String, photos: PhotoStore, modifier: Modifier) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val matches by viewModel.matches.collectAsStateWithLifecycle()
    val family by viewModel.familyName.collectAsStateWithLifecycle()
    val families by viewModel.familyNames.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(kin) { focus.requestFocus() }

    LazyColumn(modifier = modifier.fillMaxSize()) {
        if (kin == Kin.OTHER) {
            item {
                OutlinedTextField(
                    value = viewModel.customLabel,
                    onValueChange = viewModel::onCustomLabelChange,
                    label = { Text(stringResource(R.string.relationship_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                label = { Text(stringResource(R.string.their_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus),
            )
        }

        if (query.isNotBlank()) {
            item {
                // The name exactly as it will be saved, family name included
                // when one comes with the relation, in a whole sentence: this
                // is the last thing read before it is recorded.
                val (first, last) = FamilyNames.splitKnown(query, family, families)
                val full = listOf(first, last).filter { it.isNotBlank() }.joinToString(" ")
                BigButton(
                    text = phrase(R.string.add_as_kin, full, viewModel.customLabel.trim().ifEmpty { stringResource(kin.label).lowercase() }, who),
                    icon = Icons.Default.PersonAdd,
                    onClick = { viewModel.createAndLink(query) {} },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        if (matches.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.already_in_app),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                )
            }
        }
        items(matches, key = { it.id }) { person ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.linkTo(person.id) {} }
                    .heightIn(min = 60.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Avatar(person.name(), person.photo, photos, size = 44.dp)
                Text(person.name(), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@get:StringRes
val Kin.label: Int
    get() = when (this) {
        Kin.FATHER -> R.string.cat_parent_m
        Kin.MOTHER -> R.string.cat_parent_f
        Kin.BROTHER -> R.string.cat_sibling_m
        Kin.SISTER -> R.string.cat_sibling_f
        Kin.HUSBAND -> R.string.kin_husband
        Kin.WIFE -> R.string.kin_wife
        Kin.SON -> R.string.cat_child_m
        Kin.DAUGHTER -> R.string.cat_child_f
        Kin.FRIEND -> R.string.cat_friend
        Kin.PARTNER -> R.string.kin_partner
        Kin.FIANCE -> R.string.kin_fiance
        Kin.EX -> R.string.kin_ex
        Kin.LATE_SPOUSE -> R.string.kin_late_spouse
        Kin.TWIN -> R.string.kin_twin
        Kin.NEIGHBOUR -> R.string.kind_neighbour
        Kin.COLLEAGUE -> R.string.kind_colleague
        Kin.BOSS -> R.string.kin_boss
        Kin.EMPLOYEE -> R.string.kin_employee
        Kin.ACQUAINTANCE -> R.string.kind_acquaintance
        Kin.OTHER -> R.string.kin_other
    }

@Composable
private fun followUpQuestion(prompt: FollowUpPrompt): String = when (prompt.kind) {
    FollowUpKind.CHILD_OF_PARTNER ->
        phrase(R.string.follow_up_child_of_partner, prompt.newPersonName, prompt.candidateName)
    FollowUpKind.PARTNER_PARENT_OF ->
        phrase(R.string.follow_up_partner_parent_of, prompt.newPersonName, prompt.candidateName)
    FollowUpKind.PARENT_OF_SIBLING ->
        phrase(R.string.follow_up_parent_of_sibling, prompt.candidateName, prompt.newPersonName)
}
