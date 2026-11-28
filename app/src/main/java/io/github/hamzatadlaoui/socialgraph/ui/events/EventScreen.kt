package io.github.hamzatadlaoui.socialgraph.ui.events

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.ui.name
import io.github.hamzatadlaoui.socialgraph.data.DocumentStore
import io.github.hamzatadlaoui.socialgraph.data.EventPhotoEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.EventKind
import io.github.hamzatadlaoui.socialgraph.ui.Avatar
import io.github.hamzatadlaoui.socialgraph.ui.FittedPicture
import io.github.hamzatadlaoui.socialgraph.ui.calendar.YearlySwitch
import io.github.hamzatadlaoui.socialgraph.ui.rememberCamera
import io.github.hamzatadlaoui.socialgraph.ui.display
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One event, view and edit combined - no separate mode, the same as every
 * field on a person is edited by simply typing into it. Section 4.4-adjacent:
 * the structured counterpart to a free-text fact, section 4.3.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventScreen(
    viewModel: EventViewModel,
    photos: PhotoStore,
    files: DocumentStore,
    onOpenPerson: (String) -> Unit,
    onOpenDocument: (String) -> Unit,
    onDeleted: () -> Unit,
    onBack: () -> Unit,
) {
    val event by viewModel.event.collectAsStateWithLifecycle()
    val attendees by viewModel.attendees.collectAsStateWithLifecycle()
    val candidates by viewModel.candidates.collectAsStateWithLifecycle()
    val pictures by viewModel.pictures.collectAsStateWithLifecycle()

    var confirmDelete by remember { mutableStateOf(false) }
    var pickingAttendee by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<EventPicture?>(null) }
    var unlinking by remember { mutableStateOf<EventPicture?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(),
        viewModel::addPhotos,
    )
    // A photo taken there and then is filed exactly like one picked.
    val takePhoto = rememberCamera { shot -> if (shot != null) viewModel.addPhotos(listOf(shot)) }

    val heading = when {
        viewModel.title.isNotBlank() -> viewModel.title
        viewModel.kind != EventKind.OTHER -> stringResource(viewModel.kind.label())
        else -> stringResource(R.string.untitled_event)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = heading, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Default.Delete, stringResource(R.string.delete_event))
                    }
                },
            )
        },
    ) { padding ->
        if (event == null) {
            Box(modifier = Modifier.padding(padding).fillMaxSize())
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = viewModel.title,
                onValueChange = viewModel::onTitleChange,
                label = { Text(stringResource(R.string.field_title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            KindPicker(selected = viewModel.kind, onSelect = viewModel::onKindChange)

            // The line under the date says how it was read, so "1974-3" and
            // "c 1974" show straight away whether they meant what was hoped.
            val parsed = viewModel.parsedDate
            OutlinedTextField(
                value = viewModel.dateText,
                onValueChange = viewModel::onDateChange,
                label = { Text(stringResource(R.string.field_date)) },
                supportingText = {
                    Text(
                        if (parsed.isKnown) {
                            stringResource(R.string.date_reads_as, parsed.display())
                        } else {
                            stringResource(R.string.field_born_hint)
                        },
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            YearlySwitch(checked = viewModel.yearly, onChange = viewModel::onYearlyChange)
            OutlinedTextField(
                value = viewModel.location,
                onValueChange = viewModel::onLocationChange,
                label = { Text(stringResource(R.string.field_location)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = viewModel.description,
                onValueChange = viewModel::onDescriptionChange,
                label = { Text(stringResource(R.string.field_description)) },
                singleLine = false,
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            SectionHeader(stringResource(R.string.section_attendees))
            for (attendee in attendees) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPerson(attendee.person.id) }
                        .padding(vertical = 4.dp),
                ) {
                    Avatar(attendee.person.name(), attendee.person.photo, photos, size = 40.dp)
                    Text(attendee.person.name(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { viewModel.removeAttendee(attendee.attendeeId) }) {
                        Icon(Icons.Default.Close, stringResource(R.string.remove_attendee))
                    }
                }
            }
            TextButton(onClick = { pickingAttendee = true }) {
                Icon(Icons.Default.PersonAdd, null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.add_attendee), modifier = Modifier.padding(start = 8.dp))
            }

            SectionHeader(stringResource(R.string.section_photos))
            if (pictures.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.event_photos_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PhotoGrid(
                pictures = pictures,
                photos = photos,
                files = files,
                onAdd = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                onTake = takePhoto,
                // A filed photo opens where its faces can be tagged; an old
                // one not yet moved across simply opens.
                onOpen = { picture ->
                    val document = picture.document
                    if (document != null) onOpenDocument(document.id) else viewing = picture
                },
                onLongPress = { unlinking = it },
            )
        }
    }

    if (pickingAttendee) {
        AttendeePicker(
            candidates = candidates,
            photos = photos,
            onToggle = viewModel::toggleAttendee,
            onCreateAndAdd = viewModel::createAndAddAttendee,
            onDismiss = { pickingAttendee = false },
        )
    }

    viewing?.let { picture ->
        PhotoViewer(
            photo = picture.row,
            photos = photos,
            onRemove = {
                viewModel.removePhoto(picture)
                viewing = null
            },
            onDismiss = { viewing = null },
        )
    }

    unlinking?.let { picture ->
        AlertDialog(
            onDismissRequest = { unlinking = null },
            title = { Text(stringResource(R.string.remove_from_event_title)) },
            text = {
                Text(
                    stringResource(
                        if (picture.isFiled) R.string.remove_from_event_body else R.string.remove_photo_body,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removePhoto(picture)
                    unlinking = null
                }) { Text(stringResource(R.string.remove_from_event)) }
            },
            dismissButton = { TextButton(onClick = { unlinking = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_person_title, heading)) },
            text = { Text(stringResource(R.string.delete_event_body)) },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(onDeleted) }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** What sort of occasion it was - tap again to say it was none of these. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KindPicker(selected: EventKind, onSelect: (EventKind) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.field_event_kind),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (kind in EventKind.entries) {
                if (kind == EventKind.OTHER) continue
                FilterChip(
                    selected = kind == selected,
                    onClick = { onSelect(kind) },
                    label = { Text(stringResource(kind.label())) },
                    leadingIcon = {
                        Icon(kind.icon, null, modifier = Modifier.size(FilterChipDefaults.IconSize))
                    },
                )
            }
        }
    }
}

/**
 * Every photo at once, wrapped rather than in a scrolling grid of its own -
 * a grid nested inside a scrolling page hid everything after the ninth
 * photo behind a second scroll. Tapping one opens it; it used to delete it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoGrid(
    pictures: List<EventPicture>,
    photos: PhotoStore,
    files: DocumentStore,
    onAdd: () -> Unit,
    onTake: () -> Unit,
    onOpen: (EventPicture) -> Unit,
    onLongPress: (EventPicture) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (picture in pictures) {
            EventPhotoThumb(
                picture = picture,
                photos = photos,
                files = files,
                onClick = { onOpen(picture) },
                onLongClick = { onLongPress(picture) },
            )
        }
        Box(
            modifier = Modifier
                .size(THUMB)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Add, stringResource(R.string.add_photo))
        }
        Box(
            modifier = Modifier
                .size(THUMB)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onTake),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.PhotoCamera, stringResource(R.string.take_photo))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EventPhotoThumb(
    picture: EventPicture,
    photos: PhotoStore,
    files: DocumentStore,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val pixels = with(LocalDensity.current) { THUMB.roundToPx() }
    val key = picture.document?.fileName ?: picture.row.fileName
    var bitmap by remember(key) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(key, pixels) {
        bitmap = withContext(Dispatchers.IO) {
            val document = picture.document
            if (document != null) files.decode(document.fileName, pixels) else photos.decode(picture.row.fileName, pixels)
        }
    }

    Box(
        modifier = Modifier
            .size(THUMB)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        bitmap?.let { image ->
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = stringResource(R.string.open_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** A photo at the size of the screen, with removing it one deliberate step away rather than a stray tap. */
@Composable
private fun PhotoViewer(
    photo: EventPhotoEntity,
    photos: PhotoStore,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val screen = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    var bitmap by remember(photo.id) { mutableStateOf<Bitmap?>(null) }
    var confirming by remember(photo.id) { mutableStateOf(false) }

    LaunchedEffect(photo.id, screen) {
        bitmap = withContext(Dispatchers.IO) { photos.decode(photo.fileName, screen) }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().padding(8.dp)) {
            Column(modifier = Modifier.padding(8.dp)) {
                val image = bitmap
                // As big as the screen allows with the buttons still under it.
                FittedPicture(
                    ratio = if (image != null && image.height > 0) image.width.toFloat() / image.height else 1f,
                    heightShare = VIEWER_SHARE,
                ) {
                    if (image == null) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else {
                        Image(
                            bitmap = image.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    TextButton(onClick = { confirming = true }) { Text(stringResource(R.string.remove_photo)) }
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
                }
            }
        }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.remove_photo_title)) },
            text = { Text(stringResource(R.string.remove_photo_body)) },
            confirmButton = { TextButton(onClick = onRemove) { Text(stringResource(R.string.remove_photo)) } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/**
 * Who was there - everyone, ticked or not, and the dialog stays open, so a
 * table of twelve is twelve taps rather than twelve trips in and out. A name
 * nobody answers to creates them on the spot, the same "type it and they
 * exist" flow adding a relationship already offers.
 */
@Composable
private fun AttendeePicker(
    candidates: List<Candidate>,
    photos: PhotoStore,
    onToggle: (Candidate) -> Unit,
    onCreateAndAdd: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var term by remember { mutableStateOf("") }
    val shown = remember(term, candidates) {
        if (term.isBlank()) candidates else candidates.filter { it.person.answersTo(term) }
    }
    val exactMatch = shown.any { it.person.name().equals(term.trim(), ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_attendee)) },
        text = {
            Column {
                OutlinedTextField(
                    value = term,
                    onValueChange = { term = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.which_person)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    if (term.isNotBlank() && !exactMatch) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onCreateAndAdd(term)
                                        term = ""
                                    }
                                    .padding(vertical = 8.dp),
                            ) {
                                Icon(Icons.Default.PersonAdd, null)
                                Text(
                                    text = stringResource(R.string.create_and_add_attendee, term.trim()),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                    items(shown, key = { it.person.id }) { candidate ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggle(candidate) }
                                .padding(vertical = 4.dp),
                        ) {
                            Checkbox(checked = candidate.attending, onCheckedChange = { onToggle(candidate) })
                            Avatar(candidate.person.name(), candidate.person.photo, photos, size = 36.dp)
                            Text(candidate.person.name(), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.done_adjusting)) }
        },
    )
}

private val THUMB = 96.dp

/** The most of the window a photo opened here may take, so Remove and Close stay on screen. */
private const val VIEWER_SHARE = 0.7f
