package io.github.hamzatadlaoui.socialgraph.model

/**
 * What sort of occasion an event was - section 4.5's list, give or take.
 *
 * Optional, like everything else: [OTHER] is what an event is until someone
 * says otherwise, and it is also what an event read from an older backup
 * becomes. The kind is what an untitled event is called, and what its row
 * in a list is drawn with, so "Wedding · 2019" reads as something even
 * before anyone has thought of a title.
 */
enum class EventKind {
    OTHER,
    BIRTH,
    BIRTHDAY,
    ENGAGEMENT,
    WEDDING,
    DIVORCE,
    GRADUATION,
    MOVE,
    JOB,
    TRIP,
    GATHERING,
    RELIGIOUS,
    FIRST_MEETING,
    FUNERAL;

    fun store(): String = if (this == OTHER) "" else name

    companion object {
        fun fromName(name: String?): EventKind = entries.firstOrNull { it != OTHER && it.name == name } ?: OTHER
    }
}
