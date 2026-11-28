package io.github.hamzatadlaoui.socialgraph.ui.people

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.FamilyNames
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.ui.Avatar
import io.github.hamzatadlaoui.socialgraph.ui.PhotoFramer
import io.github.hamzatadlaoui.socialgraph.ui.rememberCamera

/**
 * Adding someone should take seconds (section 17), so the name field is the
 * only one that matters, it takes focus straight away, and Save is live the
 * moment it has anything in it. Everything below it can stay empty forever.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonEditScreen(
    viewModel: PersonEditViewModel,
    photos: PhotoStore,
    onSaved: (String) -> Unit,
    onDeleted: () -> Unit,
    onBack: () -> Unit,
) {
    val form = viewModel.form
    var confirmingDelete by remember { mutableStateOf(false) }
    val nameFocus = remember { FocusRequester() }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
        viewModel::onPhotoPicked,
    )
    // Taken on the spot, then framed exactly like a photo from the gallery.
    val takePhoto = rememberCamera { shot -> if (shot != null) viewModel.onPhotoPicked(shot) }

    LaunchedEffect(Unit) {
        if (viewModel.isNew) nameFocus.requestFocus()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (viewModel.isNew) R.string.add_person else R.string.edit_person,
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    if (!viewModel.isNew) {
                        IconButton(onClick = { confirmingDelete = true }) {
                            Icon(Icons.Default.Delete, stringResource(R.string.delete))
                        }
                    }
                    TextButton(
                        onClick = { viewModel.save(onSaved) },
                        enabled = form.canSave,
                    ) {
                        Text(stringResource(R.string.save))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.clickable {
                        picker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                ) {
                    Avatar(
                        name = form.displayName,
                        photo = form.photo,
                        photos = photos,
                        size = 72.dp,
                    )
                    Text(
                        text = stringResource(R.string.choose_photo),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = takePhoto) {
                    Icon(
                        Icons.Default.PhotoCamera,
                        contentDescription = stringResource(R.string.take_photo),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                if (form.photo.isNotEmpty()) {
                    TextButton(onClick = viewModel::removePhoto) {
                        Text(stringResource(R.string.remove_photo))
                    }
                }
            }

            Field(
                value = form.displayName,
                onValueChange = { text -> viewModel.update { it.copy(displayName = text) } },
                label = R.string.field_name,
                modifier = Modifier.focusRequester(nameFocus),
            )
            FamilyNameField(
                value = form.lastName,
                onValueChange = { text -> viewModel.update { it.copy(lastName = text) } },
                label = R.string.field_last_name,
                ranked = viewModel.familyNames,
                fromParents = viewModel.parentFamilyNames,
            )
            // Optional: what an Arabic page shows in place of the two names
            // above - see PersonEntity.shownName. Laid out right to left
            // whatever language the app is in, since that is the script typed.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Field(
                    value = form.arabicName,
                    onValueChange = { text -> viewModel.update { it.copy(arabicName = text) } },
                    label = R.string.field_arabic_name,
                )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                FamilyNameField(
                    value = form.arabicLastName,
                    onValueChange = { text -> viewModel.update { it.copy(arabicLastName = text) } },
                    label = R.string.field_arabic_last_name,
                    ranked = viewModel.arabicFamilyNames,
                    fromParents = viewModel.parentArabicFamilyNames,
                )
            }
            Field(
                value = form.nickname,
                onValueChange = { text -> viewModel.update { it.copy(nickname = text) } },
                label = R.string.field_nickname,
            )
            GenderPicker(
                selected = form.gender,
                onSelect = { gender -> viewModel.update { it.copy(gender = gender) } },
            )
            Field(
                value = form.pronouns,
                onValueChange = { text -> viewModel.update { it.copy(pronouns = text) } },
                label = R.string.field_pronouns,
            )
            Field(
                value = form.born,
                onValueChange = { text -> viewModel.update { it.copy(born = text) } },
                label = R.string.field_born,
                supporting = R.string.field_born_hint,
            )
            Field(
                value = form.died,
                onValueChange = { text -> viewModel.update { it.copy(died = text) } },
                label = R.string.field_died,
                supporting = R.string.field_born_hint,
            )
            Field(
                value = form.address,
                onValueChange = { text -> viewModel.update { it.copy(address = text) } },
                label = R.string.field_address,
            )
            Field(
                value = form.occupation,
                onValueChange = { text -> viewModel.update { it.copy(occupation = text) } },
                label = R.string.field_occupation,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Switch(
                    checked = form.isMe,
                    onCheckedChange = { on -> viewModel.update { it.copy(isMe = on) } },
                )
                Column {
                    Text(stringResource(R.string.this_is_me))
                    Text(
                        text = stringResource(R.string.this_is_me_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Field(
                value = form.notes,
                onValueChange = { text -> viewModel.update { it.copy(notes = text) } },
                label = R.string.field_notes,
                singleLine = false,
            )
        }
    }

    viewModel.framing?.let { picked ->
        PhotoFramer(
            source = photos.file(picked),
            onFramed = viewModel::onFramed,
            onWholePhoto = viewModel::onFramingSkipped,
            onCancel = viewModel::onFramingCancelled,
        )
    }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.delete_person_title, form.displayName)) },
            text = { Text(stringResource(R.string.delete_person_body)) },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(onDeleted) }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

/**
 * The family name, and the names worth offering for it: the father's - or
 * failing that each parent's - always, since taking it is the usual thing;
 * and while the field has focus, the family names already used most, the
 * way a family is mostly people sharing one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FamilyNameField(
    value: String,
    onValueChange: (String) -> Unit,
    label: Int,
    ranked: StateFlow<List<String>>,
    fromParents: StateFlow<List<ParentFamilyName>>,
) {
    val familyNames by ranked.collectAsStateWithLifecycle()
    val parentNames by fromParents.collectAsStateWithLifecycle()
    var focused by remember { mutableStateOf(false) }

    val typed = FamilyNames.fold(value.trim())
    val offered = parentNames.filterNot { FamilyNames.fold(it.familyName) == typed }
    val frequent = if (focused) {
        FamilyNames.suggest(familyNames, value)
            .filterNot { name -> offered.any { FamilyNames.fold(it.familyName) == FamilyNames.fold(name) } }
    } else {
        emptyList()
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Field(
            value = value,
            onValueChange = onValueChange,
            label = label,
            modifier = Modifier.onFocusChanged { focused = it.isFocused },
        )
        if (offered.isNotEmpty() || frequent.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (offer in offered) {
                    AssistChip(
                        onClick = { onValueChange(offer.familyName) },
                        label = {
                            Text(
                                if (offer.isFather) {
                                    stringResource(R.string.take_fathers_name, offer.familyName)
                                } else {
                                    stringResource(R.string.take_parents_name, offer.parentName, offer.familyName)
                                },
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.FamilyRestroom,
                                contentDescription = null,
                                modifier = Modifier.size(AssistChipDefaults.IconSize),
                            )
                        },
                    )
                }
                for (name in frequent) {
                    SuggestionChip(
                        onClick = { onValueChange(name) },
                        label = { Text(name) },
                    )
                }
            }
        }
    }
}

/** Man, woman, or not said - the last is the default and is never assumed away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GenderPicker(selected: Gender, onSelect: (Gender) -> Unit) {
    val options = listOf(
        Gender.UNKNOWN to R.string.gender_unknown,
        Gender.MAN to R.string.gender_man,
        Gender.WOMAN to R.string.gender_woman,
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.field_gender),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (gender, label) ->
                SegmentedButton(
                    selected = selected == gender,
                    onClick = { onSelect(gender) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                ) {
                    Text(stringResource(label))
                }
            }
        }
        Text(
            text = stringResource(R.string.field_gender_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: Int,
    supporting: Int? = null,
    singleLine: Boolean = true,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        supportingText = supporting?.let { { Text(stringResource(it)) } },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        modifier = modifier.fillMaxWidth(),
    )
}
