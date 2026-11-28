package io.github.hamzatadlaoui.socialgraph.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onOpenGenders: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val snackbars = remember { SnackbarHostState() }

    // One launcher for each kind of file, so that which kind was asked for
    // comes back with the answer even if the process did not survive the wait.
    val exportOpen = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> viewModel.exportTo(context, uri, sealed = false) }

    val exportSealed = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> viewModel.exportTo(context, uri, sealed = true) }

    val restore = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> viewModel.restoreFrom(context, uri) }

    // octet-stream rather than a GEDCOM type of its own: file managers know
    // none, and some would add ".txt" to a name given as text.
    val exportFamily = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> viewModel.exportFamilyTo(context, uri) }

    val importFamily = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> viewModel.importFamilyFrom(context, uri) }

    val message = viewModel.message
    val messageText = when {
        message == null -> null
        message.count > 0 -> pluralStringResource(R.plurals.people_count, message.count, message.count)
            .let { people -> stringResource(message.text, people) }
        else -> stringResource(message.text)
    }

    LaunchedEffect(messageText) {
        if (messageText != null) {
            snackbars.showSnackbar(messageText)
            viewModel.messageShown()
        }
    }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbars) },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            if (viewModel.busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Item(
                title = stringResource(R.string.language),
                subtitle = languageName(language),
                onClick = { choosingLanguage = true },
            )
            HorizontalDivider()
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
            HorizontalDivider()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = confirmLockChange)
                    .padding(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(stringResource(R.string.lock_app), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = stringResource(R.string.lock_app_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = lockOn, onCheckedChange = { confirmLockChange() })
            }
            if (lockOn) {
                Item(
                    title = stringResource(R.string.lock_after),
                    subtitle = delayName(lockDelay),
                    onClick = { choosingDelay = true },
                )
            }
            HorizontalDivider()
            SwitchItem(
                title = stringResource(R.string.reminders),
                subtitle = stringResource(R.string.reminders_hint),
                checked = remindersOn,
                onToggle = toggleReminders,
            )
            HorizontalDivider()
            Item(
                title = stringResource(R.string.export_backup),
                subtitle = stringResource(R.string.export_backup_hint),
                onClick = { if (!viewModel.busy) askingExportPassword = true },
            )
            HorizontalDivider()
            Item(
                title = stringResource(R.string.restore_backup),
                subtitle = stringResource(R.string.restore_backup_hint),
                onClick = { if (!viewModel.busy) restore.launch(arrayOf("application/zip", "application/octet-stream")) },
            )
            HorizontalDivider()
            Item(
                title = stringResource(R.string.gedcom_export),
                subtitle = stringResource(R.string.gedcom_export_hint),
                onClick = { if (!viewModel.busy) exportFamily.launch(viewModel.suggestedFamilyFileName()) },
            )
            HorizontalDivider()
            Item(
                title = stringResource(R.string.gedcom_import),
                subtitle = stringResource(R.string.gedcom_import_hint),
                // Every type: phones label a .ged file as anything from text to nothing at all.
                onClick = { if (!viewModel.busy) importFamily.launch(arrayOf("*/*")) },
            )
            HorizontalDivider()
            Text(
                text = stringResource(R.string.privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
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
        RestorePasswordDialog(
            wrong = ask.wrong,
            onOpen = { password -> viewModel.restoreFrom(context, ask.source, password) },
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
private fun RestorePasswordDialog(wrong: Boolean, onOpen: (String) -> Unit, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var shown by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.restore_password_title)) },
        text = {
            PasswordField(
                value = password,
                onValueChange = { password = it },
                label = stringResource(R.string.field_password),
                shown = shown,
                onToggleShown = { shown = !shown },
                error = if (wrong) stringResource(R.string.restore_wrong_password) else null,
            )
        },
        confirmButton = {
            TextButton(enabled = password.isNotEmpty(), onClick = { onOpen(password) }) {
                Text(stringResource(R.string.open_backup))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    shown: Boolean,
    onToggleShown: () -> Unit,
    error: String?,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        trailingIcon = {
            IconButton(onClick = onToggleShown) {
                Icon(
                    if (shown) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = stringResource(if (shown) R.string.hide_password else R.string.show_password),
                )
            }
        },
        modifier = modifier.fillMaxWidth(),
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
            Column {
                for (choice in choices) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onChoose(choice) }
                            .padding(vertical = 4.dp),
                    ) {
                        RadioButton(selected = choice == selected, onClick = null)
                        Text(name(choice), modifier = Modifier.padding(start = 12.dp))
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
            .clickable(onClick = onToggle)
            .padding(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun Item(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
