package io.github.hamzatadlaoui.socialgraph.ui.people

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.FamilyNames
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.ui.Avatar
import io.github.hamzatadlaoui.socialgraph.ui.BigButton
import io.github.hamzatadlaoui.socialgraph.ui.BottomActions
import io.github.hamzatadlaoui.socialgraph.ui.PhotoFramer
import io.github.hamzatadlaoui.socialgraph.ui.TitleBar
import io.github.hamzatadlaoui.socialgraph.ui.calendar.FuzzyDateField
import io.github.hamzatadlaoui.socialgraph.ui.rememberCamera
import kotlinx.coroutines.flow.StateFlow

/**
 * Adding someone should take seconds (section 17), so what is asked is a name,
 * a face, man or woman, and a birthday; only the name matters, and it takes
 * focus straight away. Everything else waits under "More details", open from
 * the start when there is something in it.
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
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf(false) }
    val showDetails = details || form.hasDetails
    val nameFocus = remember { FocusRequester() }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
        viewModel::onPhotoPicked,
    )
    // Taken on the spot, then framed exactly like a photo from the gallery.
    val takePhoto = rememberCamera { shot -> if (shot != null) viewModel.onPhotoPicked(shot) }

    LaunchedEffect(Unit) {
        if (viewModel.isNew && form.displayName.isEmpty()) nameFocus.requestFocus()
    }

    // Going back used to throw away whatever had been typed without a word.
    val leave = { if (viewModel.isChanged) leaving = true else onBack() }
    BackHandler(enabled = viewModel.isChanged) { leaving = true }

    Scaffold(
        topBar = {
            TitleBar(stringResource(if (viewModel.isNew) R.string.add_person else R.string.edit_person), onBack = leave)
        },
        bottomBar = {
            BottomActions(Modifier.navigationBarsPadding()) {
                BigButton(stringResource(R.string.save), onClick = { viewModel.save(onSaved) }, enabled = form.canSave)
            }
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Avatar(name = "${form.displayName} ${form.lastName}", photo = form.photo, photos = photos, size = 96.dp)
                Column {
                    PhotoAction(Icons.Default.PhotoCamera, R.string.take_photo, takePhoto)
                    PhotoAction(Icons.Default.PhotoLibrary, R.string.choose_photo) {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    if (form.photo.isNotEmpty()) PhotoAction(Icons.Default.HideImage, R.string.remove_photo, viewModel::removePhoto)
                }
            }

            Field(
                value = form.displayName,
                onValueChange = { text -> viewModel.update { it.copy(displayName = text) } },
                label = R.string.field_first_name,
                modifier = Modifier.focusRequester(nameFocus),
            )
            FamilyNameField(
                value = form.lastName,
                onValueChange = { text -> viewModel.update { it.copy(lastName = text) } },
                label = R.string.field_last_name,
                ranked = viewModel.familyNames,
                fromParents = viewModel.parentFamilyNames,
            )
            GenderPicker(
                selected = form.gender,
                onSelect = { gender -> viewModel.update { it.copy(gender = if (it.gender == gender) Gender.UNKNOWN else gender) } },
            )
            FuzzyDateField(
                value = form.born,
                onChange = { text -> viewModel.update { it.copy(born = text) } },
                label = stringResource(R.string.field_birth_date),
            )

            if (!showDetails) {
                BigButton(stringResource(R.string.more_details), icon = Icons.Default.ExpandMore, quiet = true, onClick = { details = true })
            } else {
                Details(viewModel, form)
            }

            if (!viewModel.isNew) {
                TextButton(onClick = { confirmingDelete = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.padding(end = 8.dp))
                    Text(stringResource(R.string.delete_person), color = MaterialTheme.colorScheme.error)
                }
            }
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

    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(stringResource(R.string.leave_form_title)) },
            text = { if (!form.canSave) Text(stringResource(R.string.leave_form_cannot_save)) },
            confirmButton = {
                if (form.canSave) TextButton(onClick = { leaving = false; viewModel.save(onSaved) }) { Text(stringResource(R.string.save)) }
                else TextButton(onClick = { leaving = false }) { Text(stringResource(R.string.keep_editing)) }
            },
            dismissButton = {
                TextButton(onClick = { leaving = false; onBack() }) { Text(stringResource(R.string.discard)) }
            },
        )
    }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.delete_person_title, form.displayName)) },
            text = { Text(stringResource(R.string.delete_person_body)) },
            confirmButton = {
                TextButton(onClick = { confirmingDelete = false; viewModel.delete(onDeleted) }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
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

@Composable
private fun PhotoAction(icon: ImageVector, label: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(icon, null, modifier = Modifier.padding(end = 8.dp).size(20.dp))
        Text(stringResource(label))
    }
}

/** What most people will never be asked about anybody, and some will want for everybody. */
@Composable
private fun Details(viewModel: PersonEditViewModel, form: PersonForm) {
    Field(
        value = form.nickname,
        onValueChange = { text -> viewModel.update { it.copy(nickname = text) } },
        label = R.string.field_nickname,
    )
    // Optional: what an Arabic page shows in place of the first two names
    // - see PersonEntity.shownName. Laid out right to left whatever
    // language the app is in, since that is the script typed.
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
    FuzzyDateField(
        value = form.died,
        onChange = { text -> viewModel.update { it.copy(died = text) } },
        label = stringResource(R.string.field_death_date),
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
    Field(
        value = form.pronouns,
        onValueChange = { text -> viewModel.update { it.copy(pronouns = text) } },
        label = R.string.field_pronouns,
    )
    Field(
        value = form.notes,
        onValueChange = { text -> viewModel.update { it.copy(notes = text) } },
        label = R.string.field_notes,
        singleLine = false,
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = form.isMe, role = Role.Switch) { on -> viewModel.update { it.copy(isMe = on) } },
    ) {
        Switch(checked = form.isMe, onCheckedChange = null)
        Column {
            Text(stringResource(R.string.this_is_me), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(R.string.this_is_me_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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

/** Man or woman; tapped again it is taken back, since not saying is an answer too. */
@Composable
private fun GenderPicker(selected: Gender, onSelect: (Gender) -> Unit) {
    val options = listOf(Gender.WOMAN to R.string.gender_woman, Gender.MAN to R.string.gender_man)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        for ((gender, label) in options) {
            FilterChip(
                selected = selected == gender,
                onClick = { onSelect(gender) },
                label = { Text(stringResource(label), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = if (selected == gender) ({ Icon(Icons.Default.Check, null) }) else null,
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
            )
        }
    }
}

@Composable
private fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: Int,
    singleLine: Boolean = true,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        modifier = modifier.fillMaxWidth(),
    )
}
