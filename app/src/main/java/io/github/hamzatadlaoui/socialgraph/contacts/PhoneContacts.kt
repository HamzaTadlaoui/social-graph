package io.github.hamzatadlaoui.socialgraph.contacts

import android.content.ContentResolver
import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import androidx.core.content.edit
import io.github.hamzatadlaoui.socialgraph.model.PhoneContact

/**
 * Reads the phone's contacts - only when the suggestions are opened, only on
 * the phone, and only the kinds of detail the app has a place for: names,
 * nickname, birthday, address, job and note, and the photo. Phone numbers
 * and emails are never read.
 *
 * Two queries whatever the number of contacts: one for who they are, one for
 * every detail row of the kinds above, put together by contact.
 */
object PhoneContacts {

    fun read(resolver: ContentResolver): List<PhoneContact> {
        val people = linkedMapOf<Long, PhoneContact>()
        resolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(
                ContactsContract.Contacts._ID,
                ContactsContract.Contacts.LOOKUP_KEY,
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.PHOTO_URI,
                ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
            ),
            "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} IS NOT NULL",
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                people[id] = PhoneContact(
                    key = cursor.getString(1) ?: id.toString(),
                    name = cursor.getString(2).orEmpty(),
                    photo = cursor.getString(3).orEmpty(),
                    thumbnail = cursor.getString(4).orEmpty(),
                )
            }
        }
        if (people.isEmpty()) return emptyList()

        val kinds = listOf(
            StructuredName.CONTENT_ITEM_TYPE,
            Nickname.CONTENT_ITEM_TYPE,
            Event.CONTENT_ITEM_TYPE,
            StructuredPostal.CONTENT_ITEM_TYPE,
            Organization.CONTENT_ITEM_TYPE,
            Note.CONTENT_ITEM_TYPE,
        )
        resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data.CONTACT_ID,
                ContactsContract.Data.MIMETYPE,
                ContactsContract.Data.DATA1,
                ContactsContract.Data.DATA2,
                ContactsContract.Data.DATA3,
                ContactsContract.Data.DATA4,
                ContactsContract.Data.DATA5,
            ),
            "${ContactsContract.Data.MIMETYPE} IN (${kinds.joinToString { "?" }})",
            kinds.toTypedArray(),
            null,
        )?.use { cursor ->
            fun text(column: Int) = cursor.getString(column)?.trim().orEmpty()
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val contact = people[id] ?: continue
                // A contact made of several linked ones has several rows of a
                // kind; the first with something in it wins.
                people[id] = when (cursor.getString(1)) {
                    StructuredName.CONTENT_ITEM_TYPE -> if (contact.given.isEmpty() && contact.family.isEmpty()) {
                        // DATA2 given name, DATA3 family name, DATA5 middle name.
                        contact.copy(given = text(3), family = text(4), middle = text(6))
                    } else {
                        contact
                    }
                    Nickname.CONTENT_ITEM_TYPE -> contact.copy(nickname = contact.nickname.ifEmpty { text(2) })
                    // DATA1 the date, DATA2 its type: only the birthday, not anniversaries.
                    Event.CONTENT_ITEM_TYPE -> if (cursor.getInt(3) == Event.TYPE_BIRTHDAY) {
                        contact.copy(birthday = contact.birthday.ifEmpty { text(2) })
                    } else {
                        contact
                    }
                    StructuredPostal.CONTENT_ITEM_TYPE -> contact.copy(address = contact.address.ifEmpty { text(2) })
                    // DATA1 the company, DATA4 the job title.
                    Organization.CONTENT_ITEM_TYPE -> if (contact.company.isEmpty() && contact.jobTitle.isEmpty()) {
                        contact.copy(company = text(2), jobTitle = text(5))
                    } else {
                        contact
                    }
                    Note.CONTENT_ITEM_TYPE -> contact.copy(note = contact.note.ifEmpty { text(2) })
                    else -> contact
                }
            }
        }
        return people.values.toList()
    }

    /** Contacts the user chose not to see again, and ones already added - by lookup key. */
    class Remembered(context: Context) {
        private val prefs = context.applicationContext.getSharedPreferences("contacts", Context.MODE_PRIVATE)

        val hidden: Set<String> get() = prefs.getStringSet(KEY_HIDDEN, emptySet()).orEmpty().toSet()
        val added: Set<String> get() = prefs.getStringSet(KEY_ADDED, emptySet()).orEmpty().toSet()

        fun hide(key: String) = put(KEY_HIDDEN, hidden + key)
        fun showHiddenAgain() = put(KEY_HIDDEN, emptySet())
        fun markAdded(key: String) = put(KEY_ADDED, added + key)

        private fun put(name: String, keys: Set<String>) {
            prefs.edit { putStringSet(name, keys) }
        }

        private companion object {
            const val KEY_HIDDEN = "hidden"
            const val KEY_ADDED = "added"
        }
    }
}
