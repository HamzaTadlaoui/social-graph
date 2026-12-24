package io.github.hamzatadlaoui.socialgraph.ui.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.ui.Avatar
import io.github.hamzatadlaoui.socialgraph.ui.TitleBar
import io.github.hamzatadlaoui.socialgraph.ui.name
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Everyone the app does not know to be a man or a woman, with one tap each -
 * the quickest way to give "ibn" its fathers and French and Arabic their
 * words, short of opening every page.
 *
 * Whoever was unset when the screen opened stays on it after being set, so
 * a slip of the finger can be put right; switching "everyone" on lists the
 * rest too.
 */
class GendersViewModel(private val repository: PeopleRepository) : ViewModel() {

    var showEveryone by mutableStateOf(false)
        private set

    private val everyone = MutableStateFlow(false)

    /** Fixed the first time the people are read, so rows do not vanish as they are answered. */
    private var unsetAtOpen: Set<String>? = null

    val people: StateFlow<List<PersonEntity>> =
        combine(repository.people(), everyone) { all, showAll ->
            val unset = unsetAtOpen ?: all.filter { it.effectiveGender == Gender.UNKNOWN }.map { it.id }.toSet()
                .also { unsetAtOpen = it }
            all.filter { showAll || it.id in unset }.sortedBy { it.fullName.lowercase() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onShowEveryoneChange(on: Boolean) {
        showEveryone = on
        everyone.value = on
    }

    /** Tapping the gender already set takes it back to "not said". */
    fun set(person: PersonEntity, gender: Gender) {
        viewModelScope.launch {
            repository.save(person.copy(gender = if (person.gender == gender) Gender.UNKNOWN else gender))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GendersScreen(viewModel: GendersViewModel, photos: PhotoStore, onBack: () -> Unit) {
    val people by viewModel.people.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TitleBar(stringResource(R.string.genders_title), onBack = onBack) },
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize().navigationBarsPadding()) {
            item {
                Text(
                    text = stringResource(R.string.genders_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(viewModel.showEveryone, role = Role.Switch, onValueChange = viewModel::onShowEveryoneChange)
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp),
                ) {
                    Text(stringResource(R.string.genders_everyone), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(checked = viewModel.showEveryone, onCheckedChange = null)
                }
            }
            if (people.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.genders_all_set),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                    )
                }
            }
            items(people, key = { it.id }) { person ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Avatar(person.name(), person.photo, photos, size = 48.dp)
                    // The two words under the name when they do not fit beside it.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = person.name(),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f).widthIn(min = 140.dp).padding(vertical = 6.dp),
                        )
                        FilterChip(
                            selected = person.effectiveGender == Gender.MAN,
                            onClick = { viewModel.set(person, Gender.MAN) },
                            label = { Text(stringResource(R.string.gender_man)) },
                        )
                        FilterChip(
                            selected = person.effectiveGender == Gender.WOMAN,
                            onClick = { viewModel.set(person, Gender.WOMAN) },
                            label = { Text(stringResource(R.string.gender_woman)) },
                        )
                    }
                }
            }
        }
    }
}
