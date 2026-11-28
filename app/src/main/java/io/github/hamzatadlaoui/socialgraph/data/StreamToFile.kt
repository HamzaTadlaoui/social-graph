package io.github.hamzatadlaoui.socialgraph.data

import java.io.File
import java.io.InputStream

/**
 * Copies [input] into [target] a buffer at a time, so a file of any size -
 * a video kept in Files, an hour of recording - never has to fit in memory.
 *
 * The bytes go to a `.part` file beside [target] first and only take its
 * name once all of them have arrived, so a copy cut short (a damaged backup,
 * a full disk) leaves whatever [target] held before untouched rather than
 * half a file. [input] is read to its end but not closed: the caller may be
 * handing over one entry of a zip that still has more to give.
 *
 * Hands back whether [target] now holds the copy.
 */
fun streamToFile(input: InputStream, target: File): Boolean {
    val part = File(target.parentFile, target.name + ".part")
    return runCatching {
        target.parentFile?.mkdirs()
        part.outputStream().use { input.copyTo(it) }
        // rename() replaces an existing file on the phone's own storage; the
        // delete is for filesystems that will not.
        if (!part.renameTo(target)) {
            target.delete()
            check(part.renameTo(target)) { "Could not move ${part.name} into place" }
        }
    }.onFailure { part.delete() }.isSuccess
}
