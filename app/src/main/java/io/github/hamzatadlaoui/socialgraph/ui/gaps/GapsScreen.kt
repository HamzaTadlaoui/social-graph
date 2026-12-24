package io.github.hamzatadlaoui.socialgraph.ui.gaps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.GapKind
import io.github.hamzatadlaoui.socialgraph.model.TypedDate
import io.github.hamzatadlaoui.socialgraph.ui.Avatar
import io.github.hamzatadlaoui.socialgraph.ui.BigButton
import io.github.hamzatadlaoui.socialgraph.ui.NothingYet
import io.github.hamzatadlaoui.socialgraph.ui.TitleBar
import io.github.hamzatadlaoui.socialgraph.ui.calendar.FuzzyDateField
import io.github.hamzatadlaoui.socialgraph.ui.lifespan
import io.github.hamzatadlaoui.socialgraph.ui.name
import io.github.hamzatadlaoui.socialgraph.ui.person.About
import io.github.hamzatadlaoui.socialgraph.ui.person.family

/** One person, one question, and a big button to answer it; then the next. */
@Composable
fun GapsScreen(viewModel: GapsViewModel, photos: PhotoStore, onOpenPerson: (String) -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val question = state.question

    Scaffold(topBar = { TitleBar(stringResource(R.string.gaps_title), onBack = onBack) }) { padding ->
        if (question == null) {
            if (state.loaded) {
                NothingYet(Icons.Default.CheckCircle, stringResource(R.string.gaps_done), Modifier.padding(padding)) {
                    BigButton(stringResource(R.string.back), onBack)
                }
            }
            return@Scaffold
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        ) {
            Text(
                text = pluralStringResource(R.plurals.gaps_left, state.left, state.left.toString()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Keyed, so what was typed for one person never carries over to the next.
            key(question.gap.key) {
                when {
                    question.gap.kind == GapKind.BIRTHDAY -> Birthday(viewModel, question, photos)
                    question.gap.kind == GapKind.SAME_PERSON && question.other != null ->
                        Twice(viewModel, question, question.other, photos)
                    else -> Problem(viewModel, question, photos, onOpenPerson)
                }
            }
        }
    }
}

@Composable
private fun Birthday(viewModel: GapsViewModel, question: GapQuestion, photos: PhotoStore) {
    val was = question.person.birth.typed()
    var typed by rememberSaveable { mutableStateOf(was) }
    val ready = TypedDate.read(typed) is TypedDate.Read && typed != was
    Who(question.person, questionText(question), photos)
    FuzzyDateField(
        value = typed,
        onChange = { typed = it },
        label = stringResource(R.string.field_born),
        onDone = { if (ready) viewModel.answer(question, typed) },
    )
    BigButton(stringResource(R.string.gaps_next), { viewModel.answer(question, typed) }, enabled = ready)
    Otherwise(
        later = { viewModel.skip(question.gap) },
        never = { viewModel.never(question.gap) },
        neverText = stringResource(R.string.gaps_nobody_knows),
    )
}

@Composable
private fun Twice(viewModel: GapsViewModel, question: GapQuestion, other: PersonEntity, photos: PhotoStore) {
    Text(stringResource(R.string.gap_same_person), style = MaterialTheme.typography.titleLarge)
    Who(question.person, tellApart(question.person, question.about), photos)
    Who(other, tellApart(other, question.aboutOther), photos)
    BigButton(stringResource(R.string.same_person_fold), { viewModel.fold(question) })
    BigButton(stringResource(R.string.two_people), { viewModel.never(question.gap) }, quiet = true)
    TextButton(onClick = { viewModel.skip(question.gap) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(R.string.gaps_skip))
    }
}

/** "1950–2010 · Son of Omar. Married to Leïla", as much of it as is known. */
@Composable
private fun tellApart(person: PersonEntity, about: About?): String? =
    listOfNotNull(lifespan(person), about?.family()?.ifEmpty { null }).joinToString(" · ").ifEmpty { null }

@Composable
private fun Problem(viewModel: GapsViewModel, question: GapQuestion, photos: PhotoStore, onOpenPerson: (String) -> Unit) {
    Who(question.person, questionText(question), photos)
    BigButton(stringResource(R.string.open_profile), { onOpenPerson(question.person.id) })
    Otherwise(
        later = { viewModel.skip(question.gap) },
        never = { viewModel.never(question.gap) },
        neverText = stringResource(R.string.gaps_never),
    )
}

@Composable
private fun Otherwise(later: () -> Unit, never: () -> Unit, neverText: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = later, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.gaps_skip)) }
        TextButton(onClick = never, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(neverText) }
    }
}

@Composable
private fun Who(person: PersonEntity, about: String?, photos: PhotoStore) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Avatar(person.name(), person.photo, photos, size = 56.dp)
        Column {
            Text(person.name(), style = MaterialTheme.typography.titleLarge)
            if (about != null) Text(about, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun questionText(question: GapQuestion): String {
    val other = question.other?.name().orEmpty()
    return when (question.gap.kind) {
        GapKind.BIRTHDAY -> stringResource(R.string.gap_birthday)
        GapKind.TWO_ME -> stringResource(R.string.gap_two_me, other)
        GapKind.DIED_BEFORE_BORN -> stringResource(R.string.gap_died_before_born)
        GapKind.PARENT_AND_CHILD -> stringResource(R.string.gap_parent_and_child, other)
        GapKind.PARENT_TOO_YOUNG -> stringResource(R.string.gap_parent_too_young, other)
        GapKind.IMPOSSIBLE_DATE -> stringResource(R.string.gap_impossible_date)
        GapKind.SAME_PERSON -> stringResource(R.string.gap_same_person)
    }
}
