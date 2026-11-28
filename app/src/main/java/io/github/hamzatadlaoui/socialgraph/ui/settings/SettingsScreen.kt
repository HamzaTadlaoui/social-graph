package io.github.hamzatadlaoui.socialgraph.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import io.github.hamzatadlaoui.socialgraph.AppLanguage
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onOpenGenders: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val snackbars = remember { SnackbarHostState() }

    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> viewModel.exportTo(context, uri) }

    val restore = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> viewModel.restoreFrom(context, uri) }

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
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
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
            Item(
                title = stringResource(R.string.export_backup),
                subtitle = stringResource(R.string.export_backup_hint),
                onClick = { export.launch(viewModel.suggestedFileName()) },
            )
            HorizontalDivider()
            Item(
                title = stringResource(R.string.restore_backup),
                subtitle = stringResource(R.string.restore_backup_hint),
                onClick = { restore.launch(arrayOf("application/zip", "application/octet-stream")) },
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
        AlertDialog(
            onDismissRequest = { choosingLanguage = false },
            title = { Text(stringResource(R.string.language)) },
            text = {
                Column {
                    for (choice in AppLanguage.choices) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    choosingLanguage = false
                                    if (choice != language && activity != null) AppLanguage.set(activity, choice)
                                }
                                .padding(vertical = 4.dp),
                        ) {
                            RadioButton(selected = choice == language, onClick = null)
                            Text(languageName(choice), modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { choosingLanguage = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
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
