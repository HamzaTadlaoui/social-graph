package io.github.hamzatadlaoui.socialgraph

import android.content.Context
import io.github.hamzatadlaoui.socialgraph.data.DocumentStore
import io.github.hamzatadlaoui.socialgraph.data.EventPhotoFiling
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.data.RoomPeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.SocialGraphDatabase
import io.github.hamzatadlaoui.socialgraph.data.Trash
import io.github.hamzatadlaoui.socialgraph.export.BackupMemory
import io.github.hamzatadlaoui.socialgraph.export.FileDesk
import io.github.hamzatadlaoui.socialgraph.export.SafetyCopy
import io.github.hamzatadlaoui.socialgraph.export.Unpacked
import io.github.hamzatadlaoui.socialgraph.model.Dismissed
import io.github.hamzatadlaoui.socialgraph.ui.LookingAt
import io.github.hamzatadlaoui.socialgraph.ui.Notices
import io.github.hamzatadlaoui.socialgraph.ui.Remover
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The one place the app is wired together. Small enough not to want a
 * dependency-injection library, and explicit enough to read in one sitting.
 *
 * One for the whole process, not one for each time the activity is made:
 * turning the phone must not start a second of anything in here.
 */
class AppContainer private constructor(context: Context) {

    /** For work that has to be finished whatever happens to the screen that asked for it. */
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val repository: PeopleRepository = RoomPeopleRepository(SocialGraphDatabase.get(context))

    val photos: PhotoStore = PhotoStore(context)

    val documents: DocumentStore = DocumentStore(context)

    val backups: BackupMemory = BackupMemory(context)

    val safety: SafetyCopy = SafetyCopy(context)

    val notices: Notices = Notices(scope)

    val trash: Trash = Trash(context, repository, photos, documents)

    val remover: Remover = Remover(repository, notices, trash)

    val desk: FileDesk = FileDesk(context, repository, photos, documents, backups, safety, notices, scope)

    val lookingAt: LookingAt = LookingAt()

    /** Questions answered "don't ask again". */
    val dismissed: Dismissed = Dismissed(context)

    /** Moves event photos from before they were filed onto the Files shelf; see [EventPhotoFiling]. */
    private val filing: EventPhotoFiling = EventPhotoFiling(repository, photos, documents)

    init {
        // Off the main thread and not tied to any one screen: with nothing
        // left to move or to clear away, this is a few queries and done.
        scope.launch(Dispatchers.IO) {
            filing.run()
            trash.empty()
            Unpacked.sweep(context.cacheDir)
            FileDesk.outbox(context).deleteRecursively()
            safety.forgetIfOld(System.currentTimeMillis())
        }
    }

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        fun get(context: Context): AppContainer = instance ?: synchronized(this) {
            instance ?: AppContainer(context.applicationContext).also { instance = it }
        }
    }
}
