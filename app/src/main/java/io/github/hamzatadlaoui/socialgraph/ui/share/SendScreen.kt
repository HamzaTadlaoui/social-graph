package io.github.hamzatadlaoui.socialgraph.ui.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.hamzatadlaoui.socialgraph.MainActivity
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.export.FileDesk
import io.github.hamzatadlaoui.socialgraph.graph.Reach
import io.github.hamzatadlaoui.socialgraph.ui.Avatar
import io.github.hamzatadlaoui.socialgraph.ui.BigButton
import io.github.hamzatadlaoui.socialgraph.ui.BottomActions
import io.github.hamzatadlaoui.socialgraph.ui.LocalArabicNames
import io.github.hamzatadlaoui.socialgraph.ui.Notices
import io.github.hamzatadlaoui.socialgraph.ui.SectionHeading
import io.github.hamzatadlaoui.socialgraph.ui.TitleBar
import io.github.hamzatadlaoui.socialgraph.ui.drawing.drawingColours
import io.github.hamzatadlaoui.socialgraph.ui.firstName
import io.github.hamzatadlaoui.socialgraph.ui.name
import io.github.hamzatadlaoui.socialgraph.ui.phrase
import io.github.hamzatadlaoui.socialgraph.ui.theme.LightColors
import java.io.File

/**
 * Sending a part of the graph, on one page: who, what goes along with their
 * names, and the button. It opens ready to send - the close family, with
 * faces and nothing else about them.
 */
@Composable
fun SendScreen(viewModel: SendViewModel, desk: FileDesk, notices: Notices, photos: PhotoStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val centre = viewModel.centre
    val count = viewModel.chosen.size
    var showNames by rememberSaveable { mutableStateOf(false) }

    // On light paper whatever the phone is set to: it may well be printed.
    val colours = remember { drawingColours(LightColors) }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val arabic = LocalArabicNames.current
    val family = centre?.let { phrase(R.string.family_of, it.firstName()) }.orEmpty()
    val close = centre?.let { phrase(R.string.outline_direct, it.firstName()) }.orEmpty()
    val pictureName = stringResource(R.string.picture_file_name)

    fun ready(file: File?, type: String) {
        if (file == null || !handOver(context, file, type)) notices.say(R.string.send_failed)
    }

    Scaffold(
        topBar = { TitleBar(stringResource(R.string.send_part), onBack = onBack) },
        bottomBar = {
            BottomActions(Modifier.navigationBarsPadding()) {
                BigButton(
                    text = pluralStringResource(R.plurals.send_people, count, count),
                    icon = Icons.Default.Share,
                    enabled = count > 0 && !viewModel.writing,
                    onClick = { viewModel.write { ready(it, PART_TYPE) } },
                )
                BigButton(
                    text = stringResource(R.string.send_as_picture),
                    icon = Icons.Default.Image,
                    quiet = true,
                    enabled = count > 0 && !viewModel.writing,
                    onClick = {
                        viewModel.work {
                            val picture = FamilyPicture.write(
                                desk, viewModel.part(), centre?.id, { tree -> if (tree) family else close },
                                "$pictureName.png", photos, colours, measurer, arabic,
                            )
                            ready(picture, "image/png")
                        }
                    },
                )
            }
        },
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (viewModel.writing) item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }

            item { SectionHeading(stringResource(R.string.send_who), divider = false) }
            items(viewModel.choices.entries.toList()) { (choice, people) ->
                Pick(
                    text = choiceName(choice, centre?.firstName().orEmpty()),
                    count = people.size,
                    selected = choice == viewModel.choice,
                    onClick = { viewModel.choose(choice) },
                )
            }

            item {
                TextButton(onClick = { showNames = !showNames }, modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = 52.dp)) {
                    Icon(if (showNames) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, modifier = Modifier.padding(end = 8.dp))
                    Text(stringResource(R.string.send_see_names))
                }
            }
            if (showNames) {
                item {
                    val everyone = viewModel.unticked.isEmpty()
                    Tick(stringResource(R.string.send_everyone), checked = everyone) { viewModel.tickAll(!everyone) }
                }
                items(viewModel.listed, key = { it.id }) { person ->
                    PersonTick(person, photos, person.id !in viewModel.unticked) { viewModel.tick(person.id, it) }
                }
            }

            item { SectionHeading(stringResource(R.string.send_along), modifier = Modifier.padding(top = 8.dp)) }
            item {
                val along = viewModel.along
                Along(R.string.along_photos, null, along.photos) { viewModel.along = along.copy(photos = it) }
                Along(R.string.along_birthdays, R.string.along_birthdays_hint, along.birthdays) { viewModel.along = along.copy(birthdays = it) }
                Along(R.string.along_places, null, along.places) { viewModel.along = along.copy(places = it) }
                Along(R.string.along_notes, R.string.along_notes_hint, along.notes) { viewModel.along = along.copy(notes = it) }
            }
            item {
                Text(
                    text = stringResource(R.string.send_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun choiceName(choice: Choice, who: String): String = when (choice) {
    Choice.OnScreen -> stringResource(R.string.reach_on_screen)
    is Choice.Family -> when (choice.reach) {
        Reach.ALONE -> stringResource(R.string.reach_alone, who)
        Reach.CLOSE_FAMILY -> stringResource(R.string.reach_close, who)
        Reach.DESCENDANTS -> stringResource(R.string.reach_descendants, who)
        Reach.RELATIVES -> phrase(R.string.reach_relatives, who)
    }
}

@Composable
private fun Pick(text: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 6.dp))
        Text(count.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Tick(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 14.dp))
    }
}

@Composable
private fun PersonTick(person: PersonEntity, photos: PhotoStore, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Avatar(person.name(), person.photo, photos, size = 44.dp, modifier = Modifier.padding(start = 14.dp))
        Text(person.name(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun Along(title: Int, hint: Int?, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            if (hint != null) {
                Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = on, onCheckedChange = null)
    }
}

/**
 * Opens the phone's own share sheet on [file], lending it to whichever app is
 * picked: that one file, to read, and nothing around it.
 */
private fun handOver(context: Context, file: File, type: String): Boolean {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType(type)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The chooser reads the grant from here, so its preview works too.
    send.clipData = ClipData.newRawUri(null, uri)
    // This app opens these files too, and sending one to oneself is not what anyone means.
    val chooser = Intent.createChooser(send, null)
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))
    return try {
        context.startActivity(chooser)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

/** What every chat and mail app will carry without an opinion about it. */
private const val PART_TYPE = "application/octet-stream"
