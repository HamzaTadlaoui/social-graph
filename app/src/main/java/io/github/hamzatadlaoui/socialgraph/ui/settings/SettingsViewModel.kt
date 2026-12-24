package io.github.hamzatadlaoui.socialgraph.ui.settings

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.AppContainer
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.export.Backup
import io.github.hamzatadlaoui.socialgraph.export.BackupState
import io.github.hamzatadlaoui.socialgraph.export.FileDesk
import io.github.hamzatadlaoui.socialgraph.export.GedcomWriter
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.reminders.BirthdayReminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything about files is done by the [FileDesk], which goes on with it when this screen is gone. */
class SettingsViewModel(container: AppContainer) : ViewModel() {

    private val repository = container.repository
    private val desk = container.desk
    private val notices = container.notices

    /** How many people nobody has said are a man or a woman - what the "Men and women" row counts. */
    val unsetGenders: StateFlow<Int> = repository.people()
        .map { people -> people.count { it.effectiveGender == Gender.UNKNOWN } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** How old the last backup is and how much has changed since; null until read. */
    val backup: StateFlow<BackupState?> = combine(
        repository.people(),
        repository.events(),
        repository.documents(),
        container.backups.last,
    ) { people, events, files, last ->
        BackupState.of(people, last, System.currentTimeMillis(), events.map { it.addedAt } + files.map { it.addedAt })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** When the copy to go back to was taken; 0 when there is none. */
    val before: StateFlow<Long> = container.safety.taken

    /** A backup is being written or read: sealing one takes a second or so before anything shows. */
    val busy: StateFlow<Boolean> = desk.busy

    /** A file is being looked into, which comes before [busy]. */
    var opening by mutableStateOf(false)
        private set

    /** A sealed backup waiting for its password; [wrong] once one has not opened it. */
    data class PasswordAsk(val source: Uri, val wrong: Boolean = false)

    var askingPassword by mutableStateOf<PasswordAsk?>(null)
        private set

    /** The password the next export is sealed with, held only while the file is being chosen. */
    private var sealWith: CharArray? = null

    fun say(@StringRes text: Int) = notices.say(text)

    fun suggestedFileName(sealed: Boolean): String = Backup.fileName(System.currentTimeMillis(), sealed)

    /** Null for a backup anyone can open. */
    fun sealNextExportWith(password: String?) {
        sealWith = password?.toCharArray()
    }

    fun exportTo(target: Uri?, sealed: Boolean) {
        val password = sealWith
        sealWith = null
        if (target == null) return
        if (sealed && password == null) {
            // The password went with the process while the file was being
            // chosen. Never write the backup open in its place: take the
            // empty file back and say it did not work.
            desk.takeBack(target)
            notices.say(R.string.backup_failed)
            return
        }
        desk.exportTo(target, password.takeIf { sealed })
    }

    /**
     * Reads a backup back in; a sealed one asks for its [password] first. One
     * that turns out to be a few people somebody sent goes to [onPart]: that
     * is looked at before it is let in.
     */
    fun restoreFrom(source: Uri?, password: String? = null, onPart: (Uri) -> Unit) {
        if (source == null || opening) return
        askingPassword = null
        opening = true
        viewModelScope.launch {
            val opened = desk.open(source, password, trusted = true)
            opening = false
            when (opened) {
                is FileDesk.Opened.Ready -> if (opened.file.isPart) {
                    opened.file.discard()
                    onPart(source)
                } else {
                    desk.restore(opened.file)
                }
                is FileDesk.Opened.NeedsPassword -> askingPassword = PasswordAsk(source, wrong = opened.wrong)
                FileDesk.Opened.Damaged -> notices.say(R.string.restore_damaged)
                FileDesk.Opened.TooNew -> notices.say(R.string.receive_too_new)
                FileDesk.Opened.NotOurs, FileDesk.Opened.TooBig -> notices.say(R.string.restore_failed)
            }
        }
    }

    fun passwordAskDismissed() {
        askingPassword = null
    }

    fun goBack() = desk.goBack()

    fun suggestedFamilyFileName(): String = GedcomWriter.fileName(System.currentTimeMillis())

    fun exportFamilyTo(target: Uri?) {
        if (target != null) desk.exportFamilyTo(target)
    }

    fun importFamilyFrom(source: Uri?) {
        if (source != null) desk.importFamilyFrom(source)
    }

    /** Turning reminders on checks today's birthdays there and then, so the first day is not missed. */
    fun setReminders(context: Context, on: Boolean) {
        val app = context.applicationContext
        if (!on) {
            BirthdayReminders.turnOff(app)
            return
        }
        BirthdayReminders.turnOn(app)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { BirthdayReminders.check(app, catchingUp = true) }
        }
    }
}
