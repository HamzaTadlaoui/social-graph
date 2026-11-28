package io.github.hamzatadlaoui.socialgraph.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.CropBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Choosing which square of a picked photo becomes someone's face.
 *
 * Every avatar in the app is a square cut from the middle of the picture, so a
 * portrait with the face near the top used to lose the face. Here the square
 * can be dragged where the face actually is, and pinched or slid bigger or
 * smaller; [onFramed] hands back where it ended up, as fractions of the
 * upright picture. "Whole photo" keeps the old centre crop for anyone who
 * liked it.
 */
@Composable
fun PhotoFramer(
    fileName: String,
    photos: PhotoStore,
    onFramed: (CropBox) -> Unit,
    onWholePhoto: () -> Unit,
    onCancel: () -> Unit,
) {
    var bitmap by remember(fileName) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(fileName) {
        bitmap = withContext(Dispatchers.IO) { photos.decode(fileName, FRAMING_SIZE) }
    }

    // Faces sit in the upper half of most portraits, so that is where the
    // square starts; on a landscape the clamp pulls it back to the middle.
    var centreX by remember(fileName) { mutableFloatStateOf(0.5f) }
    var centreY by remember(fileName) { mutableFloatStateOf(0.4f) }
    var side by remember(fileName) { mutableFloatStateOf(0.8f) }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.frame_photo), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(R.string.frame_photo_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val image = bitmap
                if (image == null) {
                    Box(
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }
                } else {
                    val box = CropBox.square(centreX, centreY, side, image.width, image.height)
                    FramingCanvas(
                        image = image,
                        box = box,
                        onPanZoom = { dx, dy, zoom ->
                            side = (side * zoom).coerceIn(CropBox.MIN_SQUARE, 1f)
                            // Re-centred from the square as it can actually sit,
                            // so dragging against an edge does not bank
                            // movement that suddenly arrives later.
                            val now = CropBox.square(centreX, centreY, side, image.width, image.height)
                            centreX = (now.left + now.right) / 2f + dx
                            centreY = (now.top + now.bottom) / 2f + dy
                        },
                    )
                    Slider(
                        value = side,
                        onValueChange = { side = it },
                        valueRange = CropBox.MIN_SQUARE..1f,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                    TextButton(onClick = onWholePhoto, enabled = bitmap != null) {
                        Text(stringResource(R.string.use_whole_photo))
                    }
                    Button(
                        onClick = {
                            val image = bitmap ?: return@Button
                            onFramed(CropBox.square(centreX, centreY, side, image.width, image.height))
                        },
                        enabled = bitmap != null,
                    ) {
                        Text(stringResource(R.string.use_this_square))
                    }
                }
            }
        }
    }
}

@Composable
private fun FramingCanvas(
    image: Bitmap,
    box: CropBox,
    onPanZoom: (dx: Float, dy: Float, zoom: Float) -> Unit,
) {
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val frame = CropBox.fitted(image.width, image.height, viewSize.width, viewSize.height)
    val liveFrame by rememberUpdatedState(frame)
    val livePanZoom by rememberUpdatedState(onPanZoom)

    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f)
    val edge = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio((image.width.toFloat() / image.height).coerceIn(0.6f, 1.6f))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .onSizeChanged { viewSize = it },
    ) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val f = liveFrame
                        if (f.width <= 0f || f.height <= 0f) return@detectTransformGestures
                        livePanZoom(pan.x / f.width, pan.y / f.height, zoom)
                    }
                },
        ) {
            if (frame.width <= 0f) return@Canvas
            val left = frame.left + box.left * frame.width
            val top = frame.top + box.top * frame.height
            val right = frame.left + box.right * frame.width
            val bottom = frame.top + box.bottom * frame.height

            // Everything outside the square is dimmed, so what is kept reads at a glance.
            drawRect(scrim, Offset(frame.left, frame.top), Size(frame.width, top - frame.top))
            drawRect(scrim, Offset(frame.left, bottom), Size(frame.width, frame.bottom - bottom))
            drawRect(scrim, Offset(frame.left, top), Size(left - frame.left, bottom - top))
            drawRect(scrim, Offset(right, top), Size(frame.right - right, bottom - top))
            drawRect(
                color = edge,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}

/** Plenty to frame a face on a phone screen without decoding the original. */
private const val FRAMING_SIZE = 1200
