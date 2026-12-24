package io.github.hamzatadlaoui.socialgraph.export

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.Contents
import io.github.hamzatadlaoui.socialgraph.data.DocumentStore
import io.github.hamzatadlaoui.socialgraph.data.EventPhotoFiling
import io.github.hamzatadlaoui.socialgraph.data.Images
import io.github.hamzatadlaoui.socialgraph.data.Merge
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.ui.Notices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Everything that goes out of the app as a file, or comes in as one.
 *
 * Runs in the app's own scope rather than a screen's: leaving Settings used
 * to stop a backup half way and leave an empty file behind with nothing said.
 * Now it is finished whatever is on screen, and says so wherever that is.
 */
class FileDesk(
    context: Context,
    private val repository: PeopleRepository,
    private val photos: PhotoStore,
    private val files: DocumentStore,
    private val memory: BackupMemory,
    private val safety: SafetyCopy,
    private val notices: Notices,
    private val scope: CoroutineScope,
) {
    private val app = context.applicationContext

    private val _busy = MutableStateFlow(false)

    /** A file is being written or read. */
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private fun work(block: suspend () -> Unit) {
        if (!_busy.compareAndSet(expect = false, update = true)) return
        scope.launch(Dispatchers.IO) {
            try {
                block()
            } finally {
                _busy.value = false
            }
        }
    }

    // Out

    /** Writes a whole backup, sealed when there is a [password]. */
    fun exportTo(target: Uri, password: CharArray?) = work {
        // Before the rows are read: a change made while the file is written counts as after it.
        val began = System.currentTimeMillis()
        val rows = repository.everything()
        val missing = runCatching {
            app.contentResolver.openOutputStream(target)?.use { raw ->
                // Closing the sealed stream, as Backup.write does when the
                // zip is done, is what writes its last segment.
                Backup.write(if (password != null) SealedBackup.seal(raw, password) else raw, rows, photos, files)
            }
        }.getOrNull()
        password?.fill('\u0000')
        when {
            missing == null -> {
                takeBack(target)
                notices.say(R.string.backup_failed)
            }
            missing == 0 -> {
                memory.written(began)
                notices.sayCount(R.string.backup_written, R.plurals.people_count, rows.people.size)
            }
            else -> {
                memory.written(began)
                notices.say { words ->
                    words.getString(R.string.backup_written, words.getQuantityString(R.plurals.people_count, rows.people.size, rows.people.size)) +
                        " " + words.getQuantityString(R.plurals.backup_missing_files, missing, missing)
                }
            }
        }
    }

    /** Writes the family as a GEDCOM file; see [GedcomWriter] for who goes in. */
    fun exportFamilyTo(target: Uri) = work {
        val (people, relationships) = repository.snapshot()
        val written = runCatching {
            app.contentResolver.openOutputStream(target)?.use { out ->
                GedcomWriter.write(out, people, relationships, System.currentTimeMillis())
            }
        }.getOrNull()
        // Nothing written, or a family tree with nobody in it: take the empty file back.
        if (written == null || written == 0) takeBack(target)
        when (written) {
            null -> notices.say(R.string.gedcom_export_failed)
            0 -> notices.say(R.string.gedcom_export_empty)
            else -> notices.sayCount(R.string.gedcom_exported, R.plurals.people_count, written)
        }
    }

    /** An empty or half-written file left lying about looks like a backup until the day it is needed. */
    fun takeBack(target: Uri) {
        runCatching { DocumentsContract.deleteDocument(app.contentResolver, target) }
    }

    /**
     * Writes [rows], already cut down to what may leave, as a file ready to
     * hand to another app. The one before it is gone by then.
     */
    suspend fun writePart(rows: Contents): File? = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(freshOutbox(), PartFile.fileName(System.currentTimeMillis()))
            target.outputStream().use { out -> PartFile.write(out, rows, ::smallFace) }
            target
        }.getOrNull()
    }

    /** The folder files to be sent are written in: emptied first, so nothing sent before is left behind. */
    fun freshOutbox(): File = outbox(app).apply {
        deleteRecursively()
        mkdirs()
    }

    /** Drawn afresh from its pixels, so nothing the camera wrote beside them goes along. */
    private fun smallFace(name: String): ByteArray? {
        val bitmap = photos.decode(name, FACE_SIDE) ?: return null
        val file = File(outbox(app), "face.tmp")
        return try {
            if (Images.writeJpeg(bitmap, file)) file.readBytes() else null
        } finally {
            file.delete()
        }
    }

    // In

    /** What trying to open a file came to. */
    sealed interface Opened {
        data class Ready(val file: Unpacked) : Opened
        data class NeedsPassword(val wrong: Boolean) : Opened
        data object Damaged : Opened
        data object TooNew : Opened
        data object NotOurs : Opened

        /** More than a few names and faces: a whole backup perhaps, which Settings will take. */
        data object TooBig : Opened
    }

    /**
     * Takes a file apart without letting it touch anything; see [Unpacked].
     * [trusted] is for a file its owner went and fetched from Settings, which
     * may be a whole backup with hours of video in it. One that arrived from
     * another app gets only the room a few names and faces need.
     */
    suspend fun open(source: Uri, password: String?, trusted: Boolean): Opened = withContext(Dispatchers.IO) {
        val secret = password?.toCharArray()
        try {
            app.contentResolver.openInputStream(source)?.use { raw ->
                val input = raw.buffered()
                val sealed = SealedBackup.isSealed(input)
                if (sealed && secret == null) return@withContext Opened.NeedsPassword(wrong = false)
                val limits = if (trusted) Backup.Limits.WHOLE else Backup.Limits.PART
                val unpacked = Unpacked.open(if (sealed) SealedBackup.open(input, secret!!) else input, app.cacheDir, limits)
                when (unpacked.read) {
                    is Backup.Read.Part -> Opened.Ready(unpacked)
                    is Backup.Read.Whole -> if (unpacked.rows.people.isEmpty()) Opened.NotOurs else Opened.Ready(unpacked)
                    Backup.Read.TooNew -> Opened.TooNew
                    Backup.Read.NotOurs -> Opened.NotOurs
                }.also { if (it !is Opened.Ready) unpacked.discard() }
            } ?: Opened.NotOurs
        } catch (e: SealedBackup.WrongPassword) {
            Opened.NeedsPassword(wrong = true)
        } catch (e: SealedBackup.Damaged) {
            Opened.Damaged
        } catch (e: Backup.TooBig) {
            Opened.TooBig
        } catch (e: Exception) {
            Opened.NotOurs
        } finally {
            secret?.fill('\u0000')
        }
    }

    /** Puts one's own backup back: whichever of the two was edited last is kept. */
    fun restore(file: Unpacked) = work {
        val plan = takeIn(file, Merge.Rule.NEWEST_WINS, emptyMap())
        if (plan == null) {
            notices.say(R.string.restore_not_done)
        } else {
            // A backup from before event photos were filed brings old-style
            // rows with it; move them onto the shelf like any others.
            runCatching { EventPhotoFiling(repository, photos, files).run() }
            notices.say { words ->
                words.getString(
                    R.string.restore_done,
                    words.getQuantityString(R.plurals.people_count, plan.added, plan.added),
                    plan.updated.toString(),
                    plan.kept.toString(),
                )
            }
        }
    }

    /** Adds what somebody sent. Null when it could not be done, and then nothing has changed. */
    suspend fun receive(file: Unpacked, sameAs: Map<String, String>): Merge.Plan? = withContext(Dispatchers.IO) {
        // One's own copy opened on a new phone, where there is nothing yet for
        // it to give way to: that is putting it back, "This is me" and all.
        val puttingBack = !file.isPart && repository.snapshot().first.isEmpty()
        takeIn(file, if (puttingBack) Merge.Rule.NEWEST_WINS else Merge.Rule.MINE_STAYS, sameAs)
    }

    /** Undoes [receive], there and then. False when it could not be done. */
    suspend fun undoReceive(): Boolean = withContext(Dispatchers.IO) { runCatching { putBefore() }.getOrNull() != null }

    private suspend fun takeIn(file: Unpacked, rule: Merge.Rule, sameAs: Map<String, String>): Merge.Plan? = runCatching {
        safety.take(repository.everything())
        val plan = repository.merge(file.rows, rule, sameAs)
        file.settle(repository.everything(), photos, files)
        plan
    }.getOrNull()

    /** Adds the people and ties in a GEDCOM file; nobody already here is changed. See [GedcomImporter]. */
    fun importFamilyFrom(source: Uri) = work {
        val records = runCatching { app.contentResolver.openInputStream(source)?.use { GedcomReader.read(it) } }.getOrNull()
        val rows = repository.everything()
        val plan = records?.let { GedcomImporter.plan(it, rows.people, rows.relationships, System.currentTimeMillis()) }
        if (plan == null || plan.found == 0) {
            notices.say(R.string.gedcom_import_failed)
            return@work
        }
        safety.take(rows)
        repository.restore(plan.people, plan.relationships)
        if (plan.people.isEmpty()) {
            notices.say(R.string.gedcom_import_nobody_new)
        } else {
            notices.sayCount(R.string.gedcom_imported, R.plurals.people_count, plan.people.size)
        }
    }

    /** Back to how things were just before the last file came in. */
    fun goBack() = work {
        val before = runCatching { putBefore() }.getOrNull()
        if (before == null) {
            notices.say(R.string.restore_not_done)
        } else {
            notices.sayCount(R.string.safety_done, R.plurals.people_count, before.people.size)
        }
    }

    private suspend fun putBefore(): Contents? {
        val before = safety.read() ?: return null
        repository.replaceWith(before)
        safety.forget()
        return before
    }

    companion object {
        const val OUTBOX = "outbox"
        private const val FACE_SIDE = 512

        fun outbox(context: Context): File = File(context.applicationContext.cacheDir, OUTBOX)
    }
}
