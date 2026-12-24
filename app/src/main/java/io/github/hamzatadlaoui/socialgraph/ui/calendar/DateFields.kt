package io.github.hamzatadlaoui.socialgraph.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.model.TypedDate
import io.github.hamzatadlaoui.socialgraph.ui.display

/** "Every year": whether a date comes back on the Calendar each year. The whole row toggles it. */
@Composable
fun YearlySwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.occasion_every_year), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(R.string.every_year_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * A date typed the way the app takes dates everywhere - "1974", "1974-03",
 * "1974-03-12", "c.1974" - with the line under it saying how it was read, so
 * a slip shows at once rather than on the Calendar later.
 */
@Composable
fun FuzzyDateField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    /** What the keyboard's own "done" does, where there is a next thing to go to. */
    onDone: (() -> Unit)? = null,
) {
    val read = TypedDate.read(value)
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = {
            Text(
                when (read) {
                    is TypedDate.Read -> stringResource(R.string.date_reads_as, read.date.display())
                    TypedDate.Unreadable -> stringResource(R.string.date_unreadable)
                    TypedDate.Blank -> stringResource(R.string.field_born_hint)
                },
            )
        },
        isError = read == TypedDate.Unreadable,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = onDone?.let { done -> { done() } }),
        modifier = modifier.fillMaxWidth(),
    )
}
