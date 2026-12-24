package io.github.hamzatadlaoui.socialgraph.export

import android.content.Context
import io.github.hamzatadlaoui.socialgraph.data.Contents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

/**
 * How things were just before the last file came in, kept in the app's own
 * storage so that taking one in can always be taken back.
 *
 * Only the records: nothing a restore or a received part does ever deletes a
 * picture, so the pictures are still there to point at.
 */
class SafetyCopy(context: Context) {

    private val file = File(File(context.applicationContext.filesDir, "safety"), "before.json")

    private val _taken = MutableStateFlow(file.lastModified())

    /** When it was taken, 0 when there is none. */
    val taken: StateFlow<Long> = _taken.asStateFlow()

    fun take(rows: Contents) {
        file.parentFile?.mkdirs()
        val part = File(file.path + ".part")
        part.writeText(Backup.toJson(rows).toString())
        check(part.renameTo(file) || (file.delete() && part.renameTo(file))) { "Could not keep a copy" }
        _taken.value = file.lastModified()
    }

    fun read(): Contents? = runCatching { Backup.contentsFrom(JSONObject(file.readText())) }.getOrNull()

    /** People deleted since are still in it, so it is not kept for ever. */
    fun forgetIfOld(now: Long) {
        if (_taken.value != 0L && now - _taken.value > MONTH) forget()
    }

    fun forget() {
        file.delete()
        _taken.value = 0L
    }

    private companion object {
        const val MONTH = 30L * 24 * 60 * 60 * 1000
    }
}
