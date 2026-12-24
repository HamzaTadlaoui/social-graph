package io.github.hamzatadlaoui.socialgraph.model

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The questions somebody has said not to ask again - a birthday nobody will
 * ever know, two people who only share a name. Kept as the questions' own
 * keys, which hold ids and no names.
 */
class Dismissed(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("questions", Context.MODE_PRIVATE)

    private val _keys = MutableStateFlow(prefs.getStringSet(KEYS, null).orEmpty().toSet())
    val keys: StateFlow<Set<String>> = _keys.asStateFlow()

    fun add(key: String) = set(_keys.value + key)

    fun clear() = set(emptySet())

    private fun set(keys: Set<String>) {
        prefs.edit { putStringSet(KEYS, keys) }
        _keys.value = keys
    }

    private companion object {
        const val KEYS = "dismissed"
    }
}
