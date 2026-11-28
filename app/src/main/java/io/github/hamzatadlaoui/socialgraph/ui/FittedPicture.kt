package io.github.hamzatadlaoui.socialgraph.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hamzatadlaoui.socialgraph.model.Framing

/** How tall the window is, which is what a picture's height is capped against. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun windowHeight(): Dp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }

/**
 * A box shaped like a picture [ratio] wide for every unit high: as wide as
 * the space allows, but never taller than [heightShare] of the window, and
 * centred when that makes it narrower than the space.
 *
 * Everything that shows a picture big goes through this, so a tall photo - a
 * phone screenshot, a portrait - can no longer push a dialog's buttons off
 * the screen, or fill the page so that dragging on it (which draws a tag)
 * is the only thing left to do.
 */
@Composable
fun FittedPicture(
    ratio: Float,
    heightShare: Float,
    modifier: Modifier = Modifier,
    pictureModifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val cap = windowHeight() * heightShare
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val (width, height) = Framing.fit(
            ratio = ratio,
            maxWidth = maxWidth.value,
            // No window size known yet (a preview, the very first frame): width alone decides.
            maxHeight = if (cap > 0.dp) cap.value else Float.MAX_VALUE,
        )
        Box(pictureModifier.size(width.dp, height.dp), content = content)
    }
}
