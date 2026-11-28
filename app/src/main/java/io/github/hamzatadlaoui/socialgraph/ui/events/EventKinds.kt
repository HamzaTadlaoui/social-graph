package io.github.hamzatadlaoui.socialgraph.ui.events

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.HeartBroken
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Work
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.EventEntity
import io.github.hamzatadlaoui.socialgraph.model.EventKind

@StringRes
fun EventKind.label(): Int = when (this) {
    EventKind.OTHER -> R.string.event_kind_other
    EventKind.BIRTH -> R.string.event_kind_birth
    EventKind.BIRTHDAY -> R.string.event_kind_birthday
    EventKind.ENGAGEMENT -> R.string.event_kind_engagement
    EventKind.WEDDING -> R.string.event_kind_wedding
    EventKind.DIVORCE -> R.string.event_kind_divorce
    EventKind.GRADUATION -> R.string.event_kind_graduation
    EventKind.MOVE -> R.string.event_kind_move
    EventKind.JOB -> R.string.event_kind_job
    EventKind.TRIP -> R.string.event_kind_trip
    EventKind.GATHERING -> R.string.event_kind_gathering
    EventKind.RELIGIOUS -> R.string.event_kind_religious
    EventKind.FIRST_MEETING -> R.string.event_kind_first_meeting
    EventKind.FUNERAL -> R.string.event_kind_funeral
}

val EventKind.icon: ImageVector
    get() = when (this) {
        EventKind.OTHER -> Icons.Default.Event
        EventKind.BIRTH -> Icons.Default.ChildCare
        EventKind.BIRTHDAY -> Icons.Default.Cake
        EventKind.ENGAGEMENT -> Icons.Default.Diamond
        EventKind.WEDDING -> Icons.Default.Favorite
        EventKind.DIVORCE -> Icons.Default.HeartBroken
        EventKind.GRADUATION -> Icons.Default.School
        EventKind.MOVE -> Icons.Default.Home
        EventKind.JOB -> Icons.Default.Work
        EventKind.TRIP -> Icons.Default.Flight
        EventKind.GATHERING -> Icons.Default.Groups
        EventKind.RELIGIOUS -> Icons.Default.AutoAwesome
        EventKind.FIRST_MEETING -> Icons.Default.Handshake
        EventKind.FUNERAL -> Icons.Default.LocalFlorist
    }

/**
 * What an event is called in a list: its title, or failing that what kind
 * of occasion it was, or failing that "Untitled event" - a wedding nobody
 * has named yet still reads as a wedding.
 */
@Composable
fun EventEntity.displayTitle(): String = when {
    title.isNotBlank() -> title
    kind != EventKind.OTHER -> stringResource(kind.label())
    else -> stringResource(R.string.untitled_event)
}
