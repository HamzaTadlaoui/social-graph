package io.github.hamzatadlaoui.socialgraph.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate
import java.util.UUID

/**
 * A date that matters about one person and is not their birth or death:
 * "first met", "graduated", "Hajj", "moved to Rabat". [label] is free text.
 *
 * [yearly] dates come back every year on the Calendar, with how many years it
 * has been; the others show once, while they are still to come. A date with
 * no day, or no month, is kept and shown on the profile, but cannot be put on
 * the Calendar, which needs a day to put it on.
 *
 * Deleting the person takes their dates with them, the same way their facts go.
 */
@Entity(
    tableName = "person_dates",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("personId")],
)
data class PersonDateEntity(
    @PrimaryKey val id: String = newId(),
    val personId: String,
    val label: String,
    val date: FuzzyDate,
    val yearly: Boolean = true,
    val createdAt: Long = 0L,
) {
    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}
