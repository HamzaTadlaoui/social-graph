package io.github.hamzatadlaoui.socialgraph.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext

/**
 * The faces the hand-drawn canvases need, at the size a node is drawn and
 * not at the size the camera took them. Those already in [Faces] are there
 * at once; the rest arrive a few at a time, and none that was on screen goes
 * away while they do.
 */
@Composable
fun rememberPortraits(photos: PhotoStore, fileNames: List<String>, sizePx: Int): Map<String, ImageBitmap> {
    val wanted = remember(fileNames) { fileNames.filter { it.isNotEmpty() }.distinct() }
    val loaded = remember(sizePx) { mutableStateMapOf<String, ImageBitmap>() }

    LaunchedEffect(wanted, sizePx) {
        val here = wanted.filter { it !in loaded }.mapNotNull { name -> Faces.at(name, sizePx)?.let { name to it.asImageBitmap() } }
        loaded.putAll(here)
        for (some in wanted.filter { it !in loaded }.chunked(24)) {
            loaded.putAll(
                withContext(Dispatchers.IO) {
                    some.map { name -> async { Faces.load(photos, name, sizePx)?.let { name to it.asImageBitmap() } } }.awaitAll().filterNotNull()
                },
            )
        }
        (loaded.keys - wanted.toSet()).forEach(loaded::remove)
    }
    return loaded
}

/**
 * Draws [image] to fill [side] pixels square at [left], [top], taking the middle
 * of the picture when it is not square itself - the same centre crop an avatar
 * gets, so a face does not stretch just because it is on a graph.
 */
fun DrawScope.drawPortrait(
    image: ImageBitmap,
    left: Float,
    top: Float,
    side: Float,
) {
    val source = minOf(image.width, image.height).coerceAtLeast(1)
    drawImage(
        image = image,
        srcOffset = IntOffset((image.width - source) / 2, (image.height - source) / 2),
        srcSize = IntSize(source, source),
        dstOffset = IntOffset(left.toInt(), top.toInt()),
        dstSize = IntSize(side.toInt().coerceAtLeast(1), side.toInt().coerceAtLeast(1)),
    )
}
