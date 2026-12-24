package io.github.hamzatadlaoui.socialgraph.ui.share

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.export.Along
import io.github.hamzatadlaoui.socialgraph.export.FileDesk
import io.github.hamzatadlaoui.socialgraph.export.PartFile
import io.github.hamzatadlaoui.socialgraph.graph.PeopleGraph
import io.github.hamzatadlaoui.socialgraph.graph.Reach
import io.github.hamzatadlaoui.socialgraph.graph.childrenOf
import io.github.hamzatadlaoui.socialgraph.graph.within
import io.github.hamzatadlaoui.socialgraph.ui.LookingAt
import java.io.File
import java.util.Calendar
import kotlinx.coroutines.launch

/** Which people to begin from: a share of one person's family, or whoever the network was showing. */
sealed interface Choice {
    data class Family(val reach: Reach) : Choice
    data object OnScreen : Choice
}

/**
 * Sending a part of the graph.
 *
 * The rows are read once, when the screen opens, and it is those that are
 * sent: what is listed is what goes, whatever is changed meanwhile.
 */
class SendViewModel(
    private val repository: PeopleRepository,
    private val desk: FileDesk?,
    private val personId: String?,
    private val shown: LookingAt.Shown,
    private val thisYear: Int = Calendar.getInstance().get(Calendar.YEAR),
) : ViewModel() {

    private var all = Contents()

    var centre by mutableStateOf<PersonEntity?>(null)
        private set

    /** Each way of choosing, and everyone it would take. */
    var choices by mutableStateOf<Map<Choice, List<PersonEntity>>>(emptyMap())
        private set

    var choice by mutableStateOf<Choice?>(null)
        private set

    /** Those of the chosen people who have been taken off the list. */
    var unticked by mutableStateOf<Set<String>>(emptySet())
        private set

    var along by mutableStateOf(Along())

    var writing by mutableStateOf(false)
        private set

    val listed: List<PersonEntity> get() = choices[choice].orEmpty()
    val chosen: List<PersonEntity> get() = listed.filter { it.id !in unticked }

    init {
        viewModelScope.launch {
            all = repository.everything()
            val byId = all.people.associateBy { it.id }
            val root = byId[personId] ?: byId[shown.centreId] ?: all.people.firstOrNull { it.isMe }
            centre = root
            val found = LinkedHashMap<Choice, List<PersonEntity>>()
            if (personId == null) found[Choice.OnScreen] = shown.ids.mapNotNull(byId::get)
            if (root != null) {
                val graph = PeopleGraph.of(all.relationships)
                val reaches = Reach.entries.associateWith { graph.within(root.id, it) }
                for (reach in listOf(Reach.CLOSE_FAMILY, Reach.DESCENDANTS, Reach.RELATIVES, Reach.ALONE)) {
                    val ids = reaches.getValue(reach)
                    // Not one more line to read when it is the same people again.
                    val worthOffering = when (reach) {
                        Reach.ALONE -> true
                        Reach.CLOSE_FAMILY -> ids.size > 1
                        Reach.DESCENDANTS -> graph.childrenOf(root.id).isNotEmpty()
                        Reach.RELATIVES -> ids != reaches.getValue(Reach.CLOSE_FAMILY)
                    }
                    if (worthOffering) found[Choice.Family(reach)] = ids.mapNotNull(byId::get)
                }
            }
            choices = found.filterValues { it.isNotEmpty() }
            choice = choices.keys.firstOrNull()
        }
    }

    fun choose(choice: Choice) {
        this.choice = choice
        unticked = emptySet()
    }

    fun tick(personId: String, on: Boolean) {
        unticked = if (on) unticked - personId else unticked + personId
    }

    fun tickAll(on: Boolean) {
        unticked = if (on) emptySet() else listed.mapTo(HashSet()) { it.id }
    }

    /** Exactly what would leave the phone. */
    fun part(): Contents = PartFile.part(all, chosen.mapTo(HashSet()) { it.id }, along, thisYear)

    /** [onReady] gets null when it could not be written. */
    fun write(onReady: (File?) -> Unit) = work { onReady(desk?.writePart(part())) }

    /** One thing at a time, however quickly the button is pressed. */
    fun work(block: suspend () -> Unit) {
        if (writing || chosen.isEmpty()) return
        writing = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                writing = false
            }
        }
    }
}
