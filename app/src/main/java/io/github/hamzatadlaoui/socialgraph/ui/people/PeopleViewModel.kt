package io.github.hamzatadlaoui.socialgraph.ui.people

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.export.Backup
import io.github.hamzatadlaoui.socialgraph.export.BackupMemory
import io.github.hamzatadlaoui.socialgraph.export.BackupState
import io.github.hamzatadlaoui.socialgraph.export.FileDesk
import io.github.hamzatadlaoui.socialgraph.graph.NASAB_DEPTH
import io.github.hamzatadlaoui.socialgraph.graph.PeopleGraph
import io.github.hamzatadlaoui.socialgraph.graph.paternalLine
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.NameOrder
import io.github.hamzatadlaoui.socialgraph.model.PeopleSearch
import io.github.hamzatadlaoui.socialgraph.model.SameNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext

/**
 * One line of the list. [letter] is set on the first name under each letter;
 * [ancestors] is the father and grandfather, for the "ibn" line an Arabic
 * list shows; [hint] is what tells two people of one name apart.
 */
data class PersonLine(
    val person: PersonEntity,
    val letter: String? = null,
    val because: String? = null,
    val ancestors: List<PersonEntity> = emptyList(),
    val hint: SameNames.Hint? = null,
    val hintPerson: PersonEntity? = null,
)

data class PeopleState(
    val lines: List<PersonLine> = emptyList(),
    val total: Int = 0,
    /** False until the database has answered: an app that is still opening is not an empty one. */
    val loaded: Boolean = false,
)

class PeopleViewModel(
    private val repository: PeopleRepository,
    // Null only in tests, which have no Context to remember a backup in.
    private val backups: BackupMemory? = null,
    private val desk: FileDesk? = null,
    work: CoroutineContext = Dispatchers.Default,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Whether names are shown, and so put in order, in Arabic script. */
    private val arabic = MutableStateFlow(false)

    fun showArabic(on: Boolean) {
        arabic.value = on
    }

    /** Everyone in order, worked out once for each change to the database rather than at every key pressed. */
    private val everyone = combine(repository.people(), repository.allRelationships(), arabic) { people, ties, arabic ->
        val graph = PeopleGraph.of(ties)
        val byId = people.associateBy { it.id }
        val genderOf = { id: String -> byId[id]?.effectiveGender ?: Gender.UNKNOWN }
        val hints = SameNames.hints(people, graph)
        NameOrder.sorted(people) { it.shownName(arabic) }.map { person ->
            val hint = hints[person.id]
            PersonLine(
                person = person,
                letter = NameOrder.letter(person.shownName(arabic)),
                ancestors = paternalLine(graph, person.id, genderOf, NASAB_DEPTH).mapNotNull { byId[it] },
                hint = hint,
                hintPerson = when (hint) {
                    is SameNames.Hint.ChildOf -> byId[hint.parentId]
                    is SameNames.Hint.PartnerOf -> byId[hint.partnerId]
                    else -> null
                },
            )
        }
    }

    val state: StateFlow<PeopleState> = combine(everyone, _query) { lines, term ->
        if (term.isBlank()) {
            // The letter only where a new one begins.
            var last: String? = null
            PeopleState(lines.map { line -> if (line.letter == last) line.copy(letter = null) else line.also { last = it.letter } }, lines.size, loaded = true)
        } else {
            // The best match first, so no letters to stand under.
            val byId = lines.associateBy { it.person.id }
            val found = PeopleSearch.anywhere(lines.map { it.person }, term)
            PeopleState(
                found.map { byId.getValue(it.id).copy(letter = null, because = PeopleSearch.because(it, term)) },
                lines.size,
                loaded = true,
            )
        }
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PeopleState())

    private val putOff = MutableStateFlow(0)

    /** The last backup, when it is old enough and enough has changed to be worth a line above the list. */
    val backupDue: StateFlow<BackupState?> =
        if (backups == null) {
            MutableStateFlow(null)
        } else {
            combine(repository.people(), repository.events(), repository.documents(), backups.last, putOff) { everyone, events, files, last, _ ->
                val now = System.currentTimeMillis()
                BackupState.of(everyone, last, now, events.map { it.addedAt } + files.map { it.addedAt }).takeIf { it.worthSaying && !backups.isPutOff(now) }
            }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
        }

    /** "Later": quiet for a week. */
    fun putBackupOff() {
        backups?.putOff(System.currentTimeMillis())
        putOff.value++
    }

    fun backupName(): String = Backup.fileName(System.currentTimeMillis())

    fun backUpTo(target: Uri?) {
        if (target != null) desk?.exportTo(target, password = null)
    }

    fun onQueryChange(text: String) {
        _query.value = text
    }

    private var starting = false

    /** The first person in an empty app, who is whoever is holding it. */
    fun startWithMe(firstName: String, familyName: String, onReady: (String) -> Unit) {
        if (firstName.isBlank() || starting) return
        starting = true
        viewModelScope.launch {
            onReady(repository.save(PersonEntity(displayName = firstName.trim(), lastName = familyName.trim(), isMe = true)).id)
            starting = false
        }
    }
}
