package io.github.hamzatadlaoui.socialgraph.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.AppLanguage
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.export.SealedBackup
import io.github.hamzatadlaoui.socialgraph.lock.AppLock
import io.github.hamzatadlaoui.socialgraph.lock.UnlockOutcome
import io.github.hamzatadlaoui.socialgraph.lock.rememberDeviceUnlock
import io.github.hamzatadlaoui.socialgraph.reminders.BirthdayReminders
import io.github.hamzatadlaoui.socialgraph.ui.OpenSealedDialog
import io.github.hamzatadlaoui.socialgraph.ui.PasswordField
import io.github.hamzatadlaoui.socialgraph.ui.SectionHeading
import io.github.hamzatadlaoui.socialgraph.ui.TitleBar
import io.github.hamzatadlaoui.socialgraph.ui.people.backupAge

/** Four short lists rather than one long one: what the app looks like, keeping a copy, other people, and the lock. */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onOpenGenders: () -> Unit, onOpenFile: (Uri) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current

    // One launcher for each kind of file, so that which kind was asked for
    // comes back with the answer even if the process did not survive the wait.
    val exportOpen = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> viewModel.exportTo(uri, sealed = false) }

    val exportSealed = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> viewModel.exportTo(uri, sealed = true) }

    val restore = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> viewModel.restoreFrom(uri, onPart = onOpenFile) }

    val openSent = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(onOpenFile) }

    // octet-stream rather than a GEDCOM type of its own: file managers know
    // none, and some would add ".txt" to a name given as text.
    val exportFamily = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> viewModel.exportFamilyTo(uri) }

    val importFamily = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> viewModel.importFamilyFrom(uri) }

    val activity = LocalActivity.current
    var choosingLanguage by remember { mutableStateOf(false) }
    val language = remember(choosingLanguage) { AppLanguage.current(context) }

    val lockOn by AppLock.enabled.collectAsStateWithLifecycle()
    val lockDelay by AppLock.delayMinutes.collectAsStateWithLifecycle()
    var choosingDelay by remember { mutableStateOf(false) }
    // Turning the lock on or off both ask first: on, to be sure the phone
    // has a lock to ask for and that it is the owner holding it; off, so the
    // lock cannot be taken off by whoever finds the app open.
    val confirmLockChange = rememberDeviceUnlock(stringResource(R.string.lock_confirm_title)) { outcome ->
        when (outcome) {
            UnlockOutcome.UNLOCKED -> {
                AppLock.confirmed()
                if (AppLock.enabled.value) AppLock.turnOff(context) else AppLock.turnOn(context)
            }
            UnlockOutcome.NO_SCREEN_LOCK -> {
                AppLock.turnOff(context)
                viewModel.say(R.string.lock_needs_screen_lock)
            }
            UnlockOutcome.CANCELLED -> Unit
        }
    }

    var askingExportPassword by remember { mutableStateOf(false) }

    var remindersOn by remember { mutableStateOf(BirthdayReminders.isOn(context)) }
    val askNotifications = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.setReminders(context, true)
            remindersOn = true
        } else {
            viewModel.say(R.string.reminders_need_permission)
        }
    }
    // Android 13 and later ask about notifications; this is the moment the
    // app has a reason to, so it asks now and not at first launch.
    val toggleReminders: () -> Unit = {
        when {
            remindersOn -> {
                viewModel.setReminders(context, false)
                remindersOn = false
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED ->
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> {
                viewModel.setReminders(context, true)
                remindersOn = true
                // Before Android 13 nothing is asked, but notifications can
                // still have been switched off for the app in the phone's settings.
                if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                    viewModel.say(R.string.reminders_need_permission)
                }
            }
        }
    }

    val writing by viewModel.busy.collectAsStateWithLifecycle()
    val busy = writing || viewModel.opening
    var askingToGoBack by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { TitleBar(stringResource(R.string.settings), onBack = onBack) },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            SectionHeading(stringResource(R.string.settings_app), divider = false)
            Item(
                title = stringResource(R.string.language),
                subtitle = languageName(language),
                onClick = { choosingLanguage = true },
            )
            val unset by viewModel.unsetGenders.collectAsStateWithLifecycle()
            Item(
                title = stringResource(R.string.genders_title),
                subtitle = if (unset == 0) {
                    stringResource(R.string.genders_all_set)
                } else {
                    pluralStringResource(R.plurals.genders_unset, unset, unset)
                },
                onClick = onOpenGenders,
            )
            SwitchItem(
                title = stringResource(R.string.reminders),
                subtitle = stringResource(R.string.reminders_hint),
                checked = remindersOn,
                onToggle = toggleReminders,
            )

            SectionHeading(stringResource(R.string.settings_copy))
            val backup by viewModel.backup.collectAsStateWithLifecycle()
            Item(
                title = stringResource(R.string.export_backup),
                subtitle = listOfNotNull(backup?.let { backupAge(it) }, stringResource(R.string.export_backup_hint)).joinToString("\n"),
                enabled = !busy,
                onClick = { askingExportPassword = true },
            )
            Item(
                title = stringResource(R.string.restore_backup),
                subtitle = stringResource(R.string.restore_backup_hint),
                enabled = !busy,
                // Every type: a part of a family saved from a chat has none a phone would recognise.
                onClick = { restore.launch(arrayOf("*/*")) },
            )
            val before by viewModel.before.collectAsStateWithLifecycle()
            if (before != 0L) {
                Item(
                    title = stringResource(R.string.go_back),
                    subtitle = stringResource(R.string.go_back_hint, moment(before)),
                    enabled = !busy,
                    onClick = { askingToGoBack = true },
                )
            }

            SectionHeading(stringResource(R.string.settings_share))
            Item(
                title = stringResource(R.string.open_sent),
                subtitle = stringResource(R.string.open_sent_hint),
                enabled = !busy,
                onClick = { openSent.launch(arrayOf("*/*")) },
            )
            Item(
                title = stringResource(R.string.gedcom_export),
                subtitle = stringResource(R.string.gedcom_export_hint),
                enabled = !busy,
                onClick = { exportFamily.launch(viewModel.suggestedFamilyFileName()) },
            )
            Item(
                title = stringResource(R.string.gedcom_import),
                subtitle = stringResource(R.string.gedcom_import_hint),
                enabled = !busy,
                // Every type: phones label a .ged file as anything from text to nothing at all.
                onClick = { importFamily.launch(arrayOf("*/*")) },
            )

            SectionHeading(stringResource(R.string.settings_lock))
            SwitchItem(
                title = stringResource(R.string.lock_app),
                subtitle = stringResource(R.string.lock_app_hint),
                checked = lockOn,
                onToggle = confirmLockChange,
            )
            if (lockOn) {
                Item(
                    title = stringResource(R.string.lock_after),
                    subtitle = delayName(lockDelay),
                    onClick = { choosingDelay = true },
                )
            }
            Text(
                text = stringResource(R.string.privacy_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp).navigationBarsPadding(),
            )
        }
    }

    if (askingToGoBack) {
        AlertDialog(
            onDismissRequest = { askingToGoBack = false },
            title = { Text(stringResource(R.string.go_back)) },
            text = { Text(stringResource(R.string.go_back_body)) },
            confirmButton = {
                TextButton(onClick = {
                    askingToGoBack = false
                    viewModel.goBack()
                }) { Text(stringResource(R.string.go_back_yes)) }
            },
            dismissButton = { TextButton(onClick = { askingToGoBack = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (choosingLanguage) {
        Choices(
            title = stringResource(R.string.language),
            choices = AppLanguage.choices,
            selected = language,
            name = { languageName(it) },
            onChoose = { choice ->
                choosingLanguage = false
                if (choice != language && activity != null) AppLanguage.set(activity, choice)
            },
            onDismiss = { choosingLanguage = false },
        )
    }

    if (choosingDelay) {
        Choices(
            title = stringResource(R.string.lock_after),
            choices = AppLock.delayChoices,
            selected = lockDelay,
            name = { delayName(it) },
            onChoose = { minutes ->
                choosingDelay = false
                AppLock.setDelay(context, minutes)
            },
            onDismiss = { choosingDelay = false },
        )
    }

    if (askingExportPassword) {
        ExportPasswordDialog(
            onExport = { password ->
                askingExportPassword = false
                viewModel.sealNextExportWith(password)
                if (password == null) {
                    exportOpen.launch(viewModel.suggestedFileName(sealed = false))
                } else {
                    exportSealed.launch(viewModel.suggestedFileName(sealed = true))
                }
            },
            onDismiss = { askingExportPassword = false },
        )
    }

    viewModel.askingPassword?.let { ask ->
        OpenSealedDialog(
            wrong = ask.wrong,
            onOpen = { password -> viewModel.restoreFrom(ask.source, password, onPart = onOpenFile) },
            onDismiss = viewModel::passwordAskDismissed,
        )
    }
}

/**
 * The password is optional: left empty, the backup is written as a plain zip
 * as before. Typed, it has to be long enough and typed twice the same, since
 * nothing can recover it.
 */
@Composable
private fun ExportPasswordDialog(onExport: (String?) -> Unit, onDismiss: () -> Unit) {
    // Not rememberSaveable: saved state can outlive the screen on disk, and a password has no business there.
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var shown by rememberSaveable { mutableStateOf(false) }
    val tooShort = password.isNotEmpty() && password.length < SealedBackup.MIN_PASSWORD
    val differ = again.isNotEmpty() && again != password
    val ready = password.isEmpty() || (!tooShort && again == password)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_password_title)) },
        text = {
            Column {
                Text(stringResource(R.string.backup_password_hint), style = MaterialTheme.typography.bodyMedium)
                PasswordField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.field_password),
                    shown = shown,
                    onToggleShown = { shown = !shown },
                    error = if (tooShort) {
                        pluralStringResource(R.plurals.password_too_short, SealedBackup.MIN_PASSWORD, SealedBackup.MIN_PASSWORD)
                    } else {
                        null
                    },
                    modifier = Modifier.padding(top = 16.dp),
                )
                if (password.isNotEmpty()) {
                    PasswordField(
                        value = again,
                        onValueChange = { again = it },
                        label = stringResource(R.string.field_password_again),
                        shown = shown,
                        onToggleShown = { shown = !shown },
                        error = if (differ) stringResource(R.string.passwords_differ) else null,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = { onExport(password.ifEmpty { null }) }) {
                Text(stringResource(if (password.isEmpty()) R.string.export_plain else R.string.export_sealed))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun <T> Choices(
    title: String,
    choices: List<T>,
    selected: T,
    name: @Composable (T) -> String,
    onChoose: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                for (choice in choices) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = choice == selected, role = Role.RadioButton) { onChoose(choice) }
                            .heightIn(min = 52.dp),
                    ) {
                        RadioButton(selected = choice == selected, onClick = null)
                        Text(name(choice), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** Each language named in itself, so whoever cannot read the current one can still find theirs. */
@Composable
private fun languageName(tag: String): String = when (tag) {
    "en" -> stringResource(R.string.language_en)
    "fr" -> stringResource(R.string.language_fr)
    "ar" -> stringResource(R.string.language_ar)
    else -> stringResource(R.string.language_system)
}

@Composable
private fun delayName(minutes: Int): String =
    if (minutes == 0) {
        stringResource(R.string.lock_after_now)
    } else {
        pluralStringResource(R.plurals.lock_after_minutes, minutes, minutes)
    }

@Composable
private fun SwitchItem(title: String, subtitle: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch) { onToggle() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Words(title, subtitle, modifier = Modifier.weight(1f).padding(end = 16.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun Item(title: String, subtitle: String, enabled: Boolean = true, onClick: () -> Unit) {
    Words(
        title,
        subtitle,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun Words(title: String, subtitle: String, modifier: Modifier) {
    Column(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A day and an hour, the way the phone itself writes them. */
@Composable
private fun moment(at: Long): String = DateUtils.formatDateTime(
    LocalContext.current,
    at,
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME,
)
