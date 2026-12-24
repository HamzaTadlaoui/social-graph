package io.github.hamzatadlaoui.socialgraph.ui

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.Trash
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The one line at the bottom of the screen that says what just happened, and
 * offers to take it back.
 *
 * It belongs to the app rather than to a screen: deleting a person closes
 * their page, and a backup goes on being written after Settings has been
 * left, and both still have something to say.
 */
class Notices(private val scope: CoroutineScope) {

    /** [undo] is null for something said that cannot, or need not, be taken back. */
    data class Notice(val words: (Resources) -> String, val undo: (suspend () -> Unit)?, val settled: (suspend () -> Unit)?)

    private val _now = MutableStateFlow<Notice?>(null)
    val now: StateFlow<Notice?> = _now.asStateFlow()

    fun say(@StringRes text: Int, vararg with: Any) = say { it.getString(text, *with) }

    /** "Added: 12 people." - [text] with a plural of [count] in it. */
    fun sayCount(@StringRes text: Int, @PluralsRes plural: Int, count: Int) =
        say { it.getString(text, it.getQuantityString(plural, count, count)) }

    fun say(words: (Resources) -> String) = show(Notice(words, undo = null, settled = null))

    /** Said of something just removed: [undo] puts it back, and [settled] runs once nobody can ask for that any more. */
    fun offerUndo(words: (Resources) -> String, settled: (suspend () -> Unit)? = null, undo: suspend () -> Unit) =
        show(Notice(words, undo, settled))

    private fun show(notice: Notice) {
        val before = _now.value
        _now.value = notice
        settle(before)
    }

    fun undo(notice: Notice) {
        if (!_now.compareAndSet(notice, null)) return
        scope.launch {
            notice.undo?.invoke()
            notice.settled?.invoke()
        }
    }

    fun dismiss(notice: Notice) {
        if (_now.compareAndSet(notice, null)) settle(notice)
    }

    private fun settle(notice: Notice?) {
        val settled = notice?.settled ?: return
        scope.launch { settled() }
    }
}

/**
 * Deleting, done one way for everything: the rows go at once, their files
 * wait in the [trash], and the line at the bottom can put all of it back.
 */
class Remover(
    private val repository: PeopleRepository,
    private val notices: Notices?,
    private val trash: Trash?,
) {
    /**
     * [rows] picks out what is about to go - all of it, whatever hangs off it
     * included, since that is exactly what comes back.
     */
    suspend fun remove(rows: (Contents) -> Contents, words: (Resources) -> String, delete: suspend () -> Unit) {
        val gone = rows(repository.everything())
        delete()
        trash?.put(gone)
        notices?.offerUndo(words, settled = { trash?.empty() }) { repository.putBack(gone) }
    }
}
