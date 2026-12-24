package io.github.hamzatadlaoui.socialgraph.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Someone's face, or their initials when there is no photo yet.
 *
 * Decoding happens off the main thread and is kept in [Faces], so scrolling
 * a long list does not read the same photo over and over. Silent to a screen
 * reader: the name is always written beside it, and "L S, Leïla Slimani" at
 * every row is one thing too many to listen to.
 */
@Composable
fun Avatar(
    name: String,
    photo: String,
    photos: PhotoStore?,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    var bitmap by remember(photo, pixels) { mutableStateOf(Faces.at(photo, pixels)) }

    LaunchedEffect(photo, pixels) {
        if (photos != null && photo.isNotEmpty() && bitmap == null) bitmap = withContext(Dispatchers.IO) { Faces.load(photos, photo, pixels) }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RectangleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )
        } else {
            Text(
                text = initials(name),
                // Of the square, not of the text around it: two letters have to
                // stay inside their box whatever size the phone's text is.
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = with(LocalDensity.current) { (size * 0.38f).toSp() },
                    lineHeight = with(LocalDensity.current) { (size * 0.5f).toSp() },
                ),
                maxLines = 1,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/**
 * "Reda Berrada" becomes "RB"; one word gives one letter; nothing gives "?".
 * Only letters count: a phone contact saved as "Ahlam Q (Sami)" is "AS", not
 * "A(", and the number in "Call back 80339" is not an initial at all.
 */
internal fun initials(name: String): String {
    val letters = name.split(Regex("\\s+")).mapNotNull { word -> word.firstOrNull { it.isLetter() } }
    return when (letters.size) {
        0 -> "?"
        1 -> letters[0].uppercase()
        else -> (letters.first().toString() + letters.last()).uppercase()
    }
}
