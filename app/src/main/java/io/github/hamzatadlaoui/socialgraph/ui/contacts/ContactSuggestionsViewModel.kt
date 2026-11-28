package io.github.hamzatadlaoui.socialgraph.ui.contacts

import androidx.compose.runtime.getValue
import androidx.core.net.toUri
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hamzatadlaoui.socialgraph.contacts.PhoneContacts
import io.github.hamzatadlaoui.socialgraph.data.PeopleRepository
import io.github.hamzatadlaoui.socialgraph.data.PhotoStore
import io.github.hamzatadlaoui.socialgraph.model.ContactSuggestions
import io.github.hamzatadlaoui.socialgraph.model.PhoneContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The contacts worth adding, and adding them. Nothing is read from the
 * contacts until [load] - which the screen calls only once it has been
 * allowed to - and nothing from them is kept but the people added.
 */
class ContactSuggestionsViewModel(
    private val repository: PeopleRepository,
    private val photos: PhotoStore,
    private val readContacts: () -> List<PhoneContact>,
    private val remembered: PhoneContacts.Remembered,
) : ViewModel() {

    /** Null until the contacts have been read. */
    private val contacts = MutableStateFlow<List<PhoneContact>?>(null)
    private val hidden = MutableStateFlow(remembered.hidden)
    private val added = MutableStateFlow(remembered.added)

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Null while the contacts are still being read. */
    val suggestions: StateFlow<List<PhoneContact>?> =
        combine(contacts, repository.people(), hidden, added, _query) { all, people, hide, done, query ->
            all?.let {
                ContactSuggestions.suggest(it, people, hide, done).filter { contact -> ContactSuggestions.matches(contact, query) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val hiddenCount: StateFlow<Int> = hidden.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Who was just added, for the "added - open" message; cleared once shown. */
    data class Added(val personId: String, val name: String)

    var justAdded by mutableStateOf<Added?>(null)
        private set

    fun onQueryChange(text: String) {
        _query.value = text
    }

    fun load() {
        if (contacts.value != null) return
        viewModelScope.launch {
            contacts.value = withContext(Dispatchers.IO) { runCatching { readContacts() }.getOrDefault(emptyList()) }
        }
    }

    fun add(contact: PhoneContact) {
        // Off the list at once, so a second tap cannot add them twice.
        added.value = added.value + contact.key
        remembered.markAdded(contact.key)
        viewModelScope.launch {
            val person = ContactSuggestions.toPerson(contact, System.currentTimeMillis())
            val source = contact.photo.ifEmpty { contact.thumbnail }
            val photo = if (source.isEmpty()) {
                ""
            } else {
                // Copied in and turned upright like any other photo; a contact
                // photo is already a square face, so there is nothing to frame.
                withContext(Dispatchers.IO) { photos.save(source.toUri()) }.orEmpty()
            }
            val saved = repository.save(person.copy(photo = photo))
            justAdded = Added(saved.id, saved.fullName)
        }
    }

    fun hide(contact: PhoneContact) {
        hidden.value = hidden.value + contact.key
        remembered.hide(contact.key)
    }

    fun showHiddenAgain() {
        hidden.value = emptySet()
        remembered.showHiddenAgain()
    }

    fun addedShown() {
        justAdded = null
    }
}
