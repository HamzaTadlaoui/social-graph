package io.github.hamzatadlaoui.socialgraph.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.hamzatadlaoui.socialgraph.R

/** The bar at the top of every screen: where one is, and the way back when there is one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TitleBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                }
            }
        },
        actions = actions,
    )
}

/**
 * The size for a word under an icon, in a bar where every word has its own
 * narrow place: it grows with the phone's text for as long as it still fits
 * whole. Past that it would only be cut in two.
 */
@Composable
fun narrowLabelSize(sp: Float): TextUnit {
    val density = LocalDensity.current
    return with(density) { (sp * density.fontScale.coerceAtMost(1.15f)).dp.toSp() }
}

/** What a stretch of a screen is about. A heading to a screen reader too, which is how one is skipped to. */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier, divider: Boolean = true) {
    Column(modifier = modifier) {
        if (divider) HorizontalDivider()
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)
                .semantics { heading() },
        )
    }
}

/** The one thing a screen is for, as wide as the screen and always in the same place. */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    quiet: Boolean = false,
) {
    val size = modifier.fillMaxWidth().heightIn(min = 56.dp)
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) Icon(icon, null, modifier = Modifier.padding(end = 10.dp).size(22.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
    if (quiet) {
        OutlinedButton(onClick = onClick, modifier = size, enabled = enabled, shape = MaterialTheme.shapes.medium, content = content)
    } else {
        Button(onClick = onClick, modifier = size, enabled = enabled, shape = MaterialTheme.shapes.medium, content = content)
    }
}

/**
 * The floating button that adds something, with the word for it. Material's
 * own version with an icon and a text hides the text from a screen reader,
 * counting on the icon to say it, which left "button" and nothing else.
 */
@Composable
fun AddButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    ExtendedFloatingActionButton(onClick = onClick) {
        Icon(icon, null, modifier = Modifier.padding(end = 12.dp))
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * [BigButton]s pinned to the bottom of a screen, in a scaffold's bottom bar:
 * beside what is on the page rather than floating over the last line of it.
 */
@Composable
fun BottomActions(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Column {
            HorizontalDivider()
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            ) { content() }
        }
    }
}

/** A screen with nothing on it yet: what it is for, and the button that puts the first thing there. */
@Composable
fun NothingYet(icon: ImageVector, text: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(56.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.widthIn(max = 420.dp)) { actions() }
    }
}
