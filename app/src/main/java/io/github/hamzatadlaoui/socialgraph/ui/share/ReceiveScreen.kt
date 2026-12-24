package io.github.hamzatadlaoui.socialgraph.ui.share

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.Images
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.export.FileDesk
import io.github.hamzatadlaoui.socialgraph.export.Unpacked
import io.github.hamzatadlaoui.socialgraph.ui.Avatar
import io.github.hamzatadlaoui.socialgraph.ui.BigButton
import io.github.hamzatadlaoui.socialgraph.ui.BottomActions
import io.github.hamzatadlaoui.socialgraph.ui.NothingYet
import io.github.hamzatadlaoui.socialgraph.ui.OpenSealedDialog
import io.github.hamzatadlaoui.socialgraph.ui.SectionHeading
import io.github.hamzatadlaoui.socialgraph.ui.TitleBar
import io.github.hamzatadlaoui.socialgraph.ui.lifespan
import io.github.hamzatadlaoui.socialgraph.ui.name
import io.github.hamzatadlaoui.socialgraph.ui.share.ReceiveViewModel.Step
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What is in a file somebody sent: who is new, who is here already, and the
 * few it is not sure about. One button adds them, and one takes it back.
 */
@Composable
fun ReceiveScreen(
    viewModel: ReceiveViewModel,
    photos: PhotoStore,
    onOpenPerson: (String) -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val step = viewModel.step
    Scaffold(
        topBar = { TitleBar(stringResource(if (step is Step.Added) R.string.receive_done_title else R.string.receive_title), onBack = onBack) },
        bottomBar = {
            when (step) {
                is Step.Looking -> AddButton(viewModel, step)
                is Step.Added -> BottomActions(Modifier.navigationBarsPadding()) {
                    BigButton(stringResource(R.string.done), onDone)
                    BigButton(stringResource(R.string.undo), viewModel::takeBack, quiet = true)
                }
                else -> Unit
            }
        },
    ) { padding ->
        val page = Modifier.padding(padding).fillMaxSize()
        when (step) {
            Step.Opening, Step.Adding, is Step.Password -> Box(page, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is Step.Failed -> Said(page, whyNot(step.why), wrong = true, onDone = onBack)
            Step.NotAdded -> Said(page, stringResource(R.string.restore_not_done), wrong = true, onDone = onBack)
            Step.TakenBack -> Said(page, stringResource(R.string.receive_taken_back), wrong = false, onDone = onDone)
            is Step.Looking -> Arrivals(viewModel, step, photos, page)
            is Step.Added -> Added(viewModel, step, photos, onOpenPerson, page)
        }
    }

    if (step is Step.Password) OpenSealedDialog(step.wrong, onOpen = viewModel::open, onDismiss = onBack)
}

@Composable
private fun whyNot(why: FileDesk.Opened?): String = stringResource(
    when (why) {
        FileDesk.Opened.Damaged -> R.string.restore_damaged
        FileDesk.Opened.TooNew -> R.string.receive_too_new
        FileDesk.Opened.TooBig -> R.string.receive_too_big
        else -> R.string.receive_failed
    },
)

@Composable
private fun Said(modifier: Modifier, text: String, wrong: Boolean, onDone: () -> Unit) {
    NothingYet(if (wrong) Icons.Default.ErrorOutline else Icons.Default.CheckCircle, text, modifier) {
        BigButton(stringResource(R.string.close), onDone)
    }
}

@Composable
private fun AddButton(viewModel: ReceiveViewModel, step: Step.Looking) {
    val open = step.arrivals.count { it.asks && it.person.id !in viewModel.answers }
    val fresh = step.arrivals.count { it.here == null || (it.asks && viewModel.answers[it.person.id] == false) }
    BottomActions(Modifier.navigationBarsPadding()) {
        BigButton(
            text = when {
                open > 0 -> pluralStringResource(R.plurals.receive_answer_first, open, open)
                fresh > 0 -> pluralStringResource(R.plurals.receive_add, fresh, fresh)
                else -> stringResource(R.string.receive_fill_in)
            },
            icon = if (open > 0) null else Icons.Default.PersonAdd,
            enabled = open == 0,
            onClick = viewModel::add,
        )
    }
}

private val Arrival.asks: Boolean get() = here != null && !sure

@Composable
private fun Arrivals(viewModel: ReceiveViewModel, step: Step.Looking, photos: PhotoStore, modifier: Modifier) {
    val asked = step.arrivals.filter { it.asks }
    val fresh = step.arrivals.filter { it.here == null }
    val here = step.arrivals.filter { it.sure }
    LazyColumn(modifier = modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Text(
                text = stringResource(R.string.receive_hint),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        if (asked.isNotEmpty()) {
            item { SectionHeading(pluralStringResource(R.plurals.receive_same, asked.size, asked.size)) }
            items(asked, key = { "ask:" + it.person.id }) { arrival ->
                Question(arrival, step.file, photos, viewModel.answers[arrival.person.id]) { viewModel.answers[arrival.person.id] = it }
            }
        }
        if (fresh.isNotEmpty()) {
            item { SectionHeading(pluralStringResource(R.plurals.receive_new, fresh.size, fresh.size)) }
            items(fresh, key = { "new:" + it.person.id }) { SentPerson(it.person, step.file) }
        }
        if (here.isNotEmpty()) {
            item { SectionHeading(pluralStringResource(R.plurals.receive_here, here.size, here.size)) }
            items(here, key = { "here:" + it.person.id }) { HerePerson(it.here!!, photos) }
        }
    }
}

@Composable
private fun Question(arrival: Arrival, file: Unpacked, photos: PhotoStore, answer: Boolean?, onAnswer: (Boolean) -> Unit) {
    val mine = arrival.here ?: return
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
            Side(stringResource(R.string.receive_side_theirs), arrival.person, Modifier.weight(1f)) { SentFace(arrival.person, file) }
            Side(stringResource(R.string.receive_side_mine), mine, Modifier.weight(1f)) { Avatar(mine.name(), mine.photo, photos, size = 52.dp) }
        }
        Column(modifier = Modifier.selectableGroup()) {
            Answer(stringResource(R.string.same_person), answer == true) { onAnswer(true) }
            Answer(stringResource(R.string.someone_else), answer == false) { onAnswer(false) }
        }
    }
}

@Composable
private fun Side(title: String, person: PersonEntity, modifier: Modifier, face: @Composable () -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        face()
        Text(person.name(), style = MaterialTheme.typography.titleMedium)
        lifespan(person)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun Answer(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 14.dp))
    }
}

@Composable
private fun SentPerson(person: PersonEntity, file: Unpacked) = PersonLine(person) { SentFace(person, file) }

@Composable
private fun HerePerson(person: PersonEntity, photos: PhotoStore) =
    PersonLine(person) { Avatar(person.name(), person.photo, photos, size = 52.dp) }

@Composable
private fun PersonLine(person: PersonEntity, modifier: Modifier = Modifier, face: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        face()
        Column {
            Text(person.name(), style = MaterialTheme.typography.titleMedium)
            lifespan(person)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** A face still inside the file: it is not on the shelf with the others, so it cannot be asked for by name. */
@Composable
private fun SentFace(person: PersonEntity, file: Unpacked) {
    val size = 52.dp
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    val face by produceState<Bitmap?>(null, person.photo) {
        if (person.photo.isNotEmpty()) value = withContext(Dispatchers.IO) { Images.decodeUpright(file.face(person.photo), pixels) }
    }
    face?.let {
        Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
    } ?: Avatar(person.name(), "", null, size = size)
}

@Composable
private fun Added(viewModel: ReceiveViewModel, step: Step.Added, photos: PhotoStore, onOpenPerson: (String) -> Unit, modifier: Modifier) {
    val plan = step.plan
    LazyColumn(modifier = modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(24.dp),
            ) {
                Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(52.dp))
                Text(
                    text = listOfNotNull(
                        if (plan.added > 0) pluralStringResource(R.plurals.receive_added, plan.added, plan.added) else null,
                        if (plan.updated > 0) pluralStringResource(R.plurals.receive_filled, plan.updated, plan.updated) else null,
                    ).joinToString(" ").ifEmpty { stringResource(R.string.receive_nothing_new) },
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (step.people.isNotEmpty()) {
            item {
                SectionHeading(stringResource(if (step.askWho) R.string.which_is_you else R.string.receive_who))
            }
            items(step.people, key = { it.id }) { person ->
                PersonLine(
                    person,
                    Modifier.clickable(role = Role.Button) {
                        if (step.askWho) viewModel.thisIsMe(person.id) { onOpenPerson(person.id) } else onOpenPerson(person.id)
                    },
                ) { Avatar(person.name(), person.photo, photos, size = 52.dp) }
            }
        }
    }
}
