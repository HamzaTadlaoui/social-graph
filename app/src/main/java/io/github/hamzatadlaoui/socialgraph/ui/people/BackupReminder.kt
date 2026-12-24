package io.github.hamzatadlaoui.socialgraph.ui.people

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.export.BackupState

/** "Last backup 12 days ago · 8 people changed since", or that there has never been one. */
@Composable
fun backupAge(backup: BackupState): String {
    val days = backup.days ?: return stringResource(R.string.backup_never)
    val age = if (days == 0) {
        stringResource(R.string.backup_today)
    } else {
        pluralStringResource(R.plurals.backup_days, days, days.toString())
    }
    if (backup.changed == 0) return age
    return "$age · " + pluralStringResource(R.plurals.backup_changed, backup.changed, backup.changed.toString())
}

/**
 * Above the list, with a way to do it there and then and a way to be left
 * alone for a week. The words have a line to themselves: beside the button
 * there was no room left for them once the phone's text was set large.
 */
@Composable
fun BackupReminder(backup: BackupState, onBackUp: () -> Unit, onLater: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(modifier = Modifier.padding(start = 12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(backupAge(backup), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp))
                TextButton(onClick = onBackUp, contentPadding = PaddingValues(end = 12.dp)) {
                    Text(
                        text = stringResource(R.string.backup_now),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
            IconButton(onClick = onLater) { Icon(Icons.Default.Close, stringResource(R.string.backup_later)) }
        }
    }
}
