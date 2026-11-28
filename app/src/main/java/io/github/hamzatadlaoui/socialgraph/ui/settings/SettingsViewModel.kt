package io.github.hamzatadlaoui.socialgraph.ui.settings

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.DocumentStore
import io.github.hamzatadlaoui.socialgraph.data.EventPhotoFiling
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.export.Backup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import io.github.hamzatadlaoui.socialgraph.model.Gender
import kotlinx.coroutines.withContext

class SettingsViewModel(
    private val repository: PeopleRepository,
    private val photos: PhotoStore,
    private val files: DocumentStore,
) : ViewModel() {

    /** How many people nobody has said are a man or a woman - what the "Men and women" row counts. */
    val unsetGenders: StateFlow<Int> = repository.people()
        .map { people -> people.count { it.effectiveGender == Gender.UNKNOWN } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** What just happened, shown once and then cleared. */
    var message by mutableStateOf<Message?>(null)
        private set

    data class Message(@param:StringRes val text: Int, val count: Int = 0)

    fun suggestedFileName(): String = Backup.fileName(System.currentTimeMillis())

    fun exportTo(context: Context, target: Uri?) {
        if (target == null) return
        viewModelScope.launch {
            val (people, relationships) = repository.snapshot()
            val (documents, tags) = repository.documentSnapshot()
            val facts = repository.factSnapshot()
            val (events, attendees, eventPhotos) = repository.eventSnapshot()
            val wrote = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(target)?.use { out ->
                        Backup.write(
                            out, people, relationships, photos, documents, tags, files, facts,
                            events, attendees, eventPhotos,
                        )
                    } ?: return@runCatching false
                    true
                }.getOrDefault(false)
            }
            message = if (wrote) {
                Message(R.string.backup_written, people.size)
            } else {
                Message(R.string.backup_failed)
            }
        }
    }

    fun restoreFrom(context: Context, source: Uri?) {
        if (source == null) return
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(source)?.use { input ->
                        Backup.read(input, photos, files)
                    }
                }.getOrNull()
            }
            if (restored == null || restored.people.isEmpty()) {
                message = Message(R.string.restore_failed)
                return@launch
            }
            repository.restore(restored.people, restored.relationships)
            // Documents after people: a tag needs both ends to exist already.
            repository.restoreDocuments(restored.documents, restored.tags)
            repository.restoreFacts(restored.facts)
            // Events after people, for the same reason an attendee needs both
            // ends to exist already.
            repository.restoreEvents(restored.events, restored.attendees, restored.eventPhotos)
            // A backup from before event photos were filed brings old-style
            // rows with it; move them onto the shelf like any others.
            withContext(Dispatchers.IO) { EventPhotoFiling(repository, photos, files).run() }
            message = Message(R.string.restore_done, restored.people.size)
        }
    }

    fun messageShown() {
        message = null
    }
}
