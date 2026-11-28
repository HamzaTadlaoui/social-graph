package io.github.hamzatadlaoui.socialgraph

import android.content.Context
import io.github.hamzatadlaoui.socialgraph.data.DocumentStore
import io.github.hamzatadlaoui.socialgraph.data.EventPhotoFiling
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.data.RoomPeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.SocialGraphDatabase

/**
 * The one place the app is wired together. Small enough not to want a
 * dependency-injection library, and explicit enough to read in one sitting.
 */
class AppContainer(context: Context) {

    val repository: PeopleRepository = RoomPeopleRepository(SocialGraphDatabase.get(context))

    val photos: PhotoStore = PhotoStore(context)

    val documents: DocumentStore = DocumentStore(context)

    /** Moves event photos from before they were filed onto the Files shelf; see [EventPhotoFiling]. */
    val filing: EventPhotoFiling = EventPhotoFiling(repository, photos, documents)

    init {
        // Off the main thread and not tied to any one screen: with nothing
        // left to move, this is one query and done.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { filing.run() }
    }
}
