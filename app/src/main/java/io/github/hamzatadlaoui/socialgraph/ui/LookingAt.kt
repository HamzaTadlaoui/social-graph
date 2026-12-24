package io.github.hamzatadlaoui.socialgraph.ui

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * What one screen leaves for the next one to look at.
 *
 * The network and the family tree are two drawings of the same people, so
 * they share the person in the middle: centre the network on an aunt, and
 * the tree is hers too.
 */
class LookingAt {

    /** Who is in the middle; null until somebody is picked, and then it is "me". */
    val centre = MutableStateFlow<String?>(null)

    /** Everyone the network is showing right now, for "send what I see". */
    var shown: Shown = Shown()

    data class Shown(val centreId: String? = null, val ids: Set<String> = emptySet())

    /** A file waiting to be looked into. */
    var file: Waiting? = null

    /** [fetched]: picked out in this app by its owner, rather than handed over by another one. */
    data class Waiting(val uri: Uri, val fetched: Boolean)
}
