package io.github.hamzatadlaoui.socialgraph.data

/**
 * The name of a file in one of the app's own folders.
 *
 * Most are names the app made up itself, but a backup, or a file somebody
 * sent, brings its own - both as names inside the zip and as text inside its
 * records. "../../databases/social-graph.db" as somebody's photo would have
 * the app delete its own database along with them. So a name is only ever a
 * name: anything that could lead to another folder is not one.
 */
object FileName {

    fun isPlain(name: String): Boolean =
        name.isNotEmpty() && name.length <= 200 && '/' !in name && '\\' !in name && '\u0000' !in name &&
            !name.startsWith("..") && name != "."

    /** [name] when it is one, and a name no file has when it is not. */
    fun plain(name: String): String = if (isPlain(name)) name else NONE

    private const val NONE = "no-such-file"
}
