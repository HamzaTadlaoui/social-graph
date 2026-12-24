package io.github.hamzatadlaoui.socialgraph.ui.share

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.data.Merge
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.export.FileDesk
import io.github.hamzatadlaoui.socialgraph.export.Unpacked
import io.github.hamzatadlaoui.socialgraph.model.SamePerson
import io.github.hamzatadlaoui.socialgraph.ui.LookingAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Somebody in the file, and who they are, or may be, here. */
data class Arrival(val person: PersonEntity, val here: PersonEntity?, val sure: Boolean)

/**
 * Looking at a file somebody sent, before any of it is let in.
 *
 * Nothing is written until the button is pressed, and what is here already
 * is only ever added to: see [Merge.Rule.MINE_STAYS].
 */
class ReceiveViewModel(
    private val repository: PeopleRepository,
    private val desk: FileDesk,
    private val source: LookingAt.Waiting?,
) : ViewModel() {

    sealed interface Step {
        data object Opening : Step
        data class Password(val wrong: Boolean) : Step
        data class Failed(val why: FileDesk.Opened?) : Step
        data class Looking(val file: Unpacked, val arrivals: List<Arrival>) : Step
        data object Adding : Step

        /** Done. [askWho] when nobody here is marked as "you" yet, and it is likely one of [people]. */
        data class Added(val plan: Merge.Plan, val people: List<PersonEntity>, val askWho: Boolean) : Step
        data object NotAdded : Step
        data object TakenBack : Step
    }

    var step by mutableStateOf<Step>(Step.Opening)
        private set

    /** The answers so far to "is this the same person?", by the id in the file. */
    val answers = mutableStateMapOf<String, Boolean>()

    init {
        open(null)
    }

    fun open(password: String?) {
        val source = source ?: run {
            step = Step.Failed(null)
            return
        }
        step = Step.Opening
        viewModelScope.launch {
            step = when (val opened = desk.open(source.uri, password, trusted = source.fetched)) {
                is FileDesk.Opened.Ready -> look(opened.file)
                is FileDesk.Opened.NeedsPassword -> Step.Password(opened.wrong)
                else -> Step.Failed(opened)
            }
        }
    }

    private suspend fun look(file: Unpacked): Step.Looking {
        val (mine, ties) = repository.snapshot()
        val byId = mine.associateBy { it.id }
        val matches = withContext(Dispatchers.Default) { SamePerson.match(file.rows.people, file.rows.relationships, mine, ties) }
        return Step.Looking(
            file,
            file.rows.people.map { person ->
                val match = matches[person.id]
                Arrival(person, match?.let { byId[it.mineId] }, match?.sure == true)
            },
        )
    }

    /** Everyone the answers so far make out to be somebody already here. */
    fun add() {
        val now = step as? Step.Looking ?: return
        val sameAs = now.arrivals
            .filter { it.here != null && (it.sure || answers[it.person.id] == true) && it.here.id != it.person.id }
            .associate { it.person.id to it.here!!.id }
        val ids = now.arrivals.map { sameAs[it.person.id] ?: it.person.id }
        step = Step.Adding
        viewModelScope.launch {
            val plan = desk.receive(now.file, sameAs)
            step = if (plan == null) {
                Step.NotAdded
            } else {
                val people = repository.snapshot().first
                val here = people.associateBy { it.id }
                Step.Added(plan, ids.mapNotNull(here::get), askWho = people.none { it.isMe })
            }
        }
    }

    fun takeBack() {
        if (step !is Step.Added) return
        step = Step.Adding
        viewModelScope.launch { step = if (desk.undoReceive()) Step.TakenBack else Step.NotAdded }
    }

    fun thisIsMe(personId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.find(personId)?.let {
                repository.save(it.copy(isMe = true))
                repository.clearMe(keep = personId)
            }
            onDone()
        }
    }

    override fun onCleared() {
        (step as? Step.Looking)?.file?.discard()
    }
}
