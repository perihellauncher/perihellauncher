// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Telephony
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** A contact with what the launcher shows: name, photo and the number to call or text. */
data class Contact(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val photo: ImageBitmap?,
    val number: String?,
) {
    val uri: Uri get() = ContactsContract.Contacts.getLookupUri(id, lookupKey)
}

/** A text message that matched a search. [name] is the sender's contact name, when known. */
data class MessageHit(val id: Long, val address: String, val name: String?, val body: String, val date: Long)

/**
 * Reads contacts and text messages on this phone, only with the user's permission.
 * Nothing leaves the phone.
 */
class ContactsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val resolver: ContentResolver = appContext.contentResolver

    fun canReadContacts(): Boolean = granted(Manifest.permission.READ_CONTACTS)

    fun canReadMessages(): Boolean = granted(Manifest.permission.READ_SMS)

    private fun granted(permission: String) =
        appContext.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** The starred contacts, A-Z, updated when the contacts change. Empty without permission. */
    fun starred(): Flow<List<Contact>> = contactChanges()
        .map { if (canReadContacts()) loadStarred() else emptyList() }
        .flowOn(Dispatchers.IO)

    /** Emits once at start and again whenever the contacts change. */
    private fun contactChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        trySend(Unit)
        val registered = try {
            resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot watch contacts", e)
            false
        }
        awaitClose { if (registered) resolver.unregisterContentObserver(observer) }
    }.conflate()

    private fun loadStarred(): List<Contact> = queryContacts(
        uri = ContactsContract.Contacts.CONTENT_URI,
        selection = "${ContactsContract.Contacts.STARRED} = 1",
        limit = Int.MAX_VALUE,
    )

    /** Contacts whose name matches [query]. */
    suspend fun searchContacts(query: String, limit: Int): List<Contact> = withContext(Dispatchers.IO) {
        if (query.isBlank() || !canReadContacts()) return@withContext emptyList()
        queryContacts(
            uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(query.trim())),
            selection = null,
            limit = limit,
        )
    }

    private fun queryContacts(uri: Uri, selection: String?, limit: Int): List<Contact> {
        val rows = mutableListOf<Triple<Long, String, Pair<String, String?>>>()
        try {
            resolver.query(
                uri,
                arrayOf(
                    ContactsContract.Contacts._ID,
                    ContactsContract.Contacts.LOOKUP_KEY,
                    ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                    ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
                ),
                selection,
                null,
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
            )?.use { c ->
                while (c.moveToNext() && rows.size < limit) {
                    val name = c.getString(2) ?: continue
                    rows += Triple(c.getLong(0), c.getString(1).orEmpty(), name to c.getString(3))
                }
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot read contacts", e)
            return emptyList()
        }
        val numbers = numbersFor(rows.map { it.first })
        return rows.map { (id, lookup, nameAndPhoto) ->
            Contact(id, lookup, nameAndPhoto.first, nameAndPhoto.second?.let(::photo), numbers[id])
        }
    }

    /** The main number of each contact: the default one when set, otherwise the first. */
    private fun numbersFor(ids: List<Long>): Map<Long, String> {
        if (ids.isEmpty()) return emptyMap()
        val result = mutableMapOf<Long, String>()
        try {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} IN (${ids.joinToString(",")})",
                null,
                "${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC, ${ContactsContract.CommonDataKinds.Phone.IS_PRIMARY} DESC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val number = c.getString(1) ?: continue
                    result.putIfAbsent(c.getLong(0), number)
                }
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot read phone numbers", e)
        }
        return result
    }

    private fun photo(uri: String): ImageBitmap? = try {
        resolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
    } catch (e: Exception) {
        Log.w(TAG, "Cannot read contact photo", e)
        null
    }

    /** Text messages containing [query], newest first. */
    suspend fun searchMessages(query: String, limit: Int): List<MessageHit> = withContext(Dispatchers.IO) {
        if (query.isBlank() || !canReadMessages()) return@withContext emptyList()
        val escaped = query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val hits = mutableListOf<MessageHit>()
        try {
            resolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                "${Telephony.Sms.BODY} LIKE ? ESCAPE '\\'",
                arrayOf("%$escaped%"),
                "${Telephony.Sms.DATE} DESC",
            )?.use { c ->
                while (c.moveToNext() && hits.size < limit) {
                    val address = c.getString(1) ?: continue
                    hits += MessageHit(c.getLong(0), address, null, c.getString(2).orEmpty(), c.getLong(3))
                }
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot read messages", e)
            return@withContext emptyList()
        }
        val names = mutableMapOf<String, String?>()
        hits.map { it.copy(name = names.getOrPut(it.address) { nameFor(it.address) }) }
    }

    private fun nameFor(address: String): String? {
        if (!canReadContacts()) return null
        return try {
            resolver.query(
                Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address)),
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: RuntimeException) {
            null
        }
    }

    private companion object {
        const val TAG = "PerihelContacts"
    }
}
