package io.github.hamzatadlaoui.socialgraph.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import kotlinx.coroutines.delay

/**
 * [Notices], drawn: as wide as the screen and tall enough for an unsteady
 * thumb. "Undo" stays on offer for half a minute, longer if the phone has
 * been told its owner needs longer - a message that is gone before it has
 * been read is no use to the person who needed it most.
 */
@Composable
fun NoticeBar(notices: Notices, modifier: Modifier = Modifier) {
    val notice by notices.now.collectAsStateWithLifecycle()
    val shown = notice ?: return
    val accessibility = LocalAccessibilityManager.current
    val canUndo = shown.undo != null

    LaunchedEffect(shown) {
        val usual = if (canUndo) 30_000L else 6_000L
        delay(
            accessibility?.calculateRecommendedTimeoutMillis(usual, containsIcons = true, containsText = true, containsControls = canUndo)
                ?: usual,
        )
        notices.dismiss(shown)
    }

    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 64.dp).padding(start = 16.dp, end = 4.dp)) {
            Text(
                text = shown.words(LocalResources.current),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (canUndo) {
                TextButton(onClick = { notices.undo(shown) }, modifier = Modifier.heightIn(min = 56.dp)) {
                    Text(
                        text = stringResource(R.string.undo),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.inversePrimary,
                    )
                }
            }
            IconButton(onClick = { notices.dismiss(shown) }) {
                Icon(Icons.Default.Close, stringResource(R.string.close))
            }
        }
    }
}
