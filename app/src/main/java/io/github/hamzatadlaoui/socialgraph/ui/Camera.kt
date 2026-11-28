package io.github.hamzatadlaoui.socialgraph.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

/**
 * Taking a photo with the phone's own camera app, to use the same way as one
 * picked from the gallery.
 *
 * The camera writes into a file in the app's cache, handed to it for that one
 * picture through the app's FileProvider. The app never asks for the camera
 * permission itself - the camera app holds that - and the shot goes through
 * exactly what a gallery pick does: copied in, turned upright, framed. Where
 * the file is survives the app being killed while the camera is open, which
 * on a phone short of memory is the usual case rather than the odd one.
 *
 * Hands back a function that opens the camera; [onTaken] gets the picture,
 * or null when nothing was taken or there is no camera app.
 */
@Composable
fun rememberCamera(onTaken: (Uri?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val deliver by rememberUpdatedState(onTaken)
    var pending by rememberSaveable { mutableStateOf<String?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val shot = pending?.let(::File)
        pending = null
        if (saved && shot != null && shot.length() > 0) {
            deliver(Camera.uriFor(context, shot))
        } else {
            shot?.delete()
            deliver(null)
        }
    }

    return {
        val shot = Camera.newShot(context)
        pending = shot.path
        try {
            launcher.launch(Camera.uriFor(context, shot))
        } catch (e: ActivityNotFoundException) {
            pending = null
            shot.delete()
            deliver(null)
        }
    }
}

internal object Camera {

    /**
     * A fresh file for the next picture. Earlier shots have been copied in by
     * now, so they go - the cache is not where anything is kept.
     */
    fun newShot(context: Context): File {
        val folder = File(context.cacheDir, FOLDER).apply { mkdirs() }
        folder.listFiles()?.forEach { it.delete() }
        return File(folder, "${UUID.randomUUID()}.jpg")
    }

    fun uriFor(context: Context, shot: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", shot)

    /** Must match the cache-path in res/xml/file_paths.xml. */
    private const val FOLDER = "camera"
}
