package io.github.hamzatadlaoui.socialgraph.export

import android.content.Context
import androidx.core.content.edit
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How far behind the last backup is. [days] is null when there has never been one. */
data class BackupState(val days: Int?, val changed: Int) {

    /**
     * Whether it is worth interrupting for: enough people that losing them
     * would hurt, and either no backup at all or one a month old with real
     * changes since. The phone's own cloud backup is off for this app, so
     * nothing else has a copy.
     */
    val worthSaying: Boolean
        get() = if (days == null) changed >= ENOUGH_PEOPLE else days >= OLD_DAYS && changed >= ENOUGH_CHANGES

    companion object {
        const val ENOUGH_PEOPLE = 10
        const val ENOUGH_CHANGES = 5
        const val OLD_DAYS = 30

        /**
         * Written on [last] (0 for never), looked at [now]. A clock set back
         * reads as "today", never as a negative. [added] is when each event and
         * each file was put in: an evening spent filing photos is worth keeping
         * as much as one spent on people.
         */
        fun of(people: List<PersonEntity>, last: Long, now: Long, added: List<Long> = emptyList()): BackupState =
            if (last == 0L) {
                BackupState(null, people.size)
            } else {
                BackupState(((now - last).coerceAtLeast(0) / DAY).toInt(), people.count { it.updatedAt > last } + added.count { it > last })
            }

        private const val DAY = 24 * 60 * 60 * 1000L
    }
}

/** When the last backup was written and when the reminder was last put off; nothing about what was in it. */
class BackupMemory(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("backup", Context.MODE_PRIVATE)

    private val _last = MutableStateFlow(prefs.getLong("last", 0L))

    /** 0 for never. Watched, so every screen that mentions it changes the moment a backup is written. */
    val last: StateFlow<Long> = _last.asStateFlow()

    fun written(now: Long) {
        prefs.edit { putLong("last", now) }
        _last.value = now
    }

    fun putOff(now: Long) = prefs.edit { putLong("later", now + WEEK) }

    fun isPutOff(now: Long): Boolean = now < prefs.getLong("later", 0L)

    private companion object {
        const val WEEK = 7 * 24 * 60 * 60 * 1000L
    }
}
