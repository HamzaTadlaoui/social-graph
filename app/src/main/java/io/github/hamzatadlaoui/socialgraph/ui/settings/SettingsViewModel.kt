package io.github.hamzatadlaoui.socialgraph.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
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
import io.github.hamzatadlaoui.socialgraph.export.SealedBackup
import io.github.hamzatadlaoui.socialgraph.model.Gender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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

    /** A backup is being written or read: sealing one takes a second or so before anything shows. */
    var busy by mutableStateOf(false)
        private set

    /** A sealed backup waiting for its password; [wrong] once one has not opened it. */
    data class PasswordAsk(val source: Uri, val wrong: Boolean = false)

    var askingPassword by mutableStateOf<PasswordAsk?>(null)
        private set

    /** The password the next export is sealed with, held only while the file is being chosen. */
    private var sealWith: CharArray? = null

    fun say(@StringRes text: Int) {
        message = Message(text)
    }

    fun suggestedFileName(sealed: Boolean): String = Backup.fileName(System.currentTimeMillis(), sealed)

    /** Null for a backup anyone can open. */
    fun sealNextExportWith(password: String?) {
        sealWith = password?.toCharArray()
    }

    fun exportTo(context: Context, target: Uri?, sealed: Boolean) {
        val password = sealWith
        sealWith = null
        if (target == null) return
        if (sealed && password == null) {
            // The password went with the process while the file was being
            // chosen. Never write the backup open in its place: take the
            // empty file back and say it did not work.
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
            message = Message(R.string.backup_failed)
            return
        }
        viewModelScope.launch {
            busy = true
            val (people, relationships) = repository.snapshot()
            val (documents, tags) = repository.documentSnapshot()
            val facts = repository.factSnapshot()
            val (events, attendees, eventPhotos) = repository.eventSnapshot()
            val wrote = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(target)?.use { raw ->
                        // Closing the sealed stream, as Backup.write does when
                        // the zip is done, is what writes its last segment.
                        val out = if (password != null) SealedBackup.seal(raw, password) else raw
                        Backup.write(
                            out, people, relationships, photos, documents, tags, files, facts,
                            events, attendees, eventPhotos,
                        )
                    } ?: return@runCatching false
                    true
                }.getOrDefault(false)
            }
            password?.fill('\u0000')
            busy = false
            message = if (wrote) {
                Message(R.string.backup_written, people.size)
            } else {
                Message(R.string.backup_failed)
            }
        }
    }

    /** Reads a backup back in; a sealed one asks for its [password] first. */
    fun restoreFrom(context: Context, source: Uri?, password: String? = null) {
        if (source == null) return
        askingPassword = null
        viewModelScope.launch {
            busy = true
            val read = withContext(Dispatchers.IO) { read(context, source, password) }
            busy = false
            val restored = when (read) {
                is Read.Done -> read.restored
                is Read.NeedsPassword -> {
                    askingPassword = PasswordAsk(source, wrong = read.wrong)
                    return@launch
                }
                Read.Damaged -> {
                    message = Message(R.string.restore_damaged)
                    return@launch
                }
                Read.Failed -> {
                    message = Message(R.string.restore_failed)
                    return@launch
                }
            }
            if (restored.people.isEmpty()) {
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

    fun passwordAskDismissed() {
        askingPassword = null
    }

    private sealed interface Read {
        data class Done(val restored: Backup.Restored) : Read
        data class NeedsPassword(val wrong: Boolean) : Read
        data object Damaged : Read
        data object Failed : Read
    }

    private fun read(context: Context, source: Uri, password: String?): Read {
        val secret = password?.toCharArray()
        return try {
            context.contentResolver.openInputStream(source)?.use { raw ->
                val input = raw.buffered()
                when {
                    !SealedBackup.isSealed(input) -> Read.Done(Backup.read(input, photos, files))
                    secret == null -> Read.NeedsPassword(wrong = false)
                    else -> Read.Done(Backup.read(SealedBackup.open(input, secret), photos, files))
                }
            } ?: Read.Failed
        } catch (e: SealedBackup.WrongPassword) {
            Read.NeedsPassword(wrong = true)
        } catch (e: SealedBackup.Damaged) {
            Read.Damaged
        } catch (e: Exception) {
            Read.Failed
        } finally {
            secret?.fill('\u0000')
        }
    }

    fun messageShown() {
        message = null
    }
}
