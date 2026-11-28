package io.github.hamzatadlaoui.socialgraph.ui.contacts

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.model.ContactSuggestions
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import io.github.hamzatadlaoui.socialgraph.model.PhoneContact
import io.github.hamzatadlaoui.socialgraph.ui.display
import io.github.hamzatadlaoui.socialgraph.ui.initials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The people in the phone's contacts who are not in the app yet, to add in a
 * tap or set aside for good. Access to the contacts is asked for here, with
 * what will and will not be read said first, and never anywhere else.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactSuggestionsScreen(
    viewModel: ContactSuggestionsViewModel,
    onOpenPerson: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(hasContactsAccess(context)) }
    // Android only says "do not ask again" by no longer showing its prompt, so
    // a refusal is remembered here to offer the phone's settings instead.
    var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        refused = !granted
    }

    LaunchedEffect(allowed) {
        if (allowed) viewModel.load()
    }

    val snackbars = remember { SnackbarHostState() }
    val justAdded = viewModel.justAdded
    val addedText = justAdded?.let { stringResource(R.string.contacts_added, it.name) }
    val openText = stringResource(R.string.contact_open_person)
    LaunchedEffect(justAdded) {
        if (justAdded == null || addedText == null) return@LaunchedEffect
        val result = snackbars.showSnackbar(addedText, actionLabel = openText, duration = SnackbarDuration.Short)
        viewModel.addedShown()
        if (result == SnackbarResult.ActionPerformed) onOpenPerson(justAdded.personId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.contacts_suggest)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbars) },
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (allowed) {
                Suggestions(viewModel)
            } else {
                // Refused, and Android will not ask again: only the phone's
                // settings page for the app can turn it on now.
                val activity = context.findActivity()
                val onlyInSettings = refused && activity != null &&
                    !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_CONTACTS)
                AskForAccess(
                    refused = refused,
                    onlyInSettings = onlyInSettings,
                    onAllow = {
                        if (onlyInSettings) openAppSettings(context) else ask.launch(Manifest.permission.READ_CONTACTS)
                    },
                )
            }
        }
    }

    // Coming back from the phone's settings with access turned on.
    LifecycleResumeEffect(Unit) {
        if (!allowed && hasContactsAccess(context)) allowed = true
        onPauseOrDispose { }
    }
}

@Composable
private fun AskForAccess(refused: Boolean, onlyInSettings: Boolean, onAllow: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.contacts_why),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        if (refused) {
            Text(
                text = stringResource(R.string.contacts_refused),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.tertiary,
                textAlign = TextAlign.Center,
            )
        }
        Button(onClick = onAllow) {
            Text(stringResource(if (onlyInSettings) R.string.contacts_open_settings else R.string.contacts_allow))
        }
    }
}

@Composable
private fun Suggestions(viewModel: ContactSuggestionsViewModel) {
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val hiddenCount by viewModel.hiddenCount.collectAsStateWithLifecycle()
    val list = suggestions

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = viewModel::onQueryChange,
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text(stringResource(R.string.contacts_search)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )

        when {
            list == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                if (list.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = stringResource(
                                if (query.isBlank()) R.string.contacts_none_left else R.string.contacts_none_found,
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                        )
                    }
                }
                items(list, key = { it.key }) { contact ->
                    ContactRow(
                        contact = contact,
                        onAdd = { viewModel.add(contact) },
                        onHide = { viewModel.hide(contact) },
                    )
                }
                if (hiddenCount > 0) {
                    item(key = "hidden") {
                        TextButton(
                            onClick = viewModel::showHiddenAgain,
                            modifier = Modifier.fillMaxWidth().padding(8.dp),
                        ) {
                            Text(pluralStringResource(R.plurals.contacts_hidden, hiddenCount, hiddenCount.toString()))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactRow(contact: PhoneContact, onAdd: () -> Unit, onHide: () -> Unit) {
    val birthday = ContactSuggestions.birthday(contact.birthday)
    val details = listOfNotNull(
        contact.nickname.takeIf { it.isNotBlank() },
        if (birthday == FuzzyDate.Unknown) null else birthday.display(),
        contact.jobTitle.ifBlank { contact.company }.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
    ) {
        ContactFace(contact)
        Column(modifier = Modifier.weight(1f)) {
            Text(contact.name, style = MaterialTheme.typography.bodyLarge)
            if (details.isNotEmpty()) {
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onHide) {
            Icon(
                Icons.Default.VisibilityOff,
                stringResource(R.string.contact_hide),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onAdd) {
            Icon(Icons.Default.PersonAdd, stringResource(R.string.contact_add), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** The contact's own small photo, read straight from the contacts; their initials until then, or without one. */
@Composable
private fun ContactFace(contact: PhoneContact) {
    val context = LocalContext.current
    val source = contact.thumbnail.ifEmpty { contact.photo }
    var bitmap by remember(source) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(source) {
        if (source.isEmpty()) return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(source.toUri())?.use(BitmapFactory::decodeStream)
            }.getOrNull()
        }
    }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RectangleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(image.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp))
        } else {
            Text(
                text = initials(contact.name),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

private fun hasContactsAccess(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

private fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
