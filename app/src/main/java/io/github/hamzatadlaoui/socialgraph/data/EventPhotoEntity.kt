package io.github.hamzatadlaoui.socialgraph.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * One photo filed under an event, copied in through [PhotoStore.save] the
 * same way a person's own photo is - it lives in the same `files/photos`
 * folder, there is simply more than one of them per event.
 */
@Entity(
    tableName = "event_photos",
    foreignKeys = [
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["eventId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("eventId")],
)
data class EventPhotoEntity(
    @PrimaryKey val id: String = newId(),
    val eventId: String,
    /**
     * A photo in the [PhotoStore], for the rows made before event photos
     * were filed as documents; empty for every row since. See
     * [EventPhotoFiling], which moves the old ones across.
     */
    val fileName: String = "",
    /**
     * The document this photo is, on the Files shelf - where it can be
     * tagged like any other picture. Empty only on rows still waiting to be
     * moved across.
     */
    val documentId: String = "",
    val addedAt: Long = 0L,
) {
    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}
