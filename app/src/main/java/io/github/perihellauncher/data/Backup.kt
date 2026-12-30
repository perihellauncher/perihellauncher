// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import io.github.perihellauncher.core.BackupTypes
import io.github.perihellauncher.core.PrivateApps
import io.github.perihellauncher.wallpaper.wallpaperDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * Saves everything the user set up (dock, desktops, tabs, folders, gestures and settings) to
 * one JSON file, and puts it back. Secrets such as an API key live elsewhere and are never in it,
 * and neither are the apps in the private space.
 */
object Backup {
    private const val FORMAT = "perihel-backup"
    private const val VERSION = 1

    /** Far more than any setup takes; a bigger file is something else. */
    private const val MAX_BYTES = 8 * 1024 * 1024

    private fun stores(context: Context): Map<String, DataStore<Preferences>> = mapOf(
        "dock" to context.dockDataStore,
        "desktop" to context.desktopDataStore,
        "drawer" to context.drawerDataStore,
        "gestures" to context.gestureDataStore,
        "options" to context.optionsDataStore,
        "wallpaper" to context.wallpaperDataStore,
    )

    /** Writes the backup to [uri], a file the user picked. */
    suspend fun export(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        write(context, uri, snapshot(context))
    }

    /** The backup as text, the same every time as long as nothing was changed. */
    suspend fun snapshot(context: Context): String = withContext(Dispatchers.IO) {
        val root = JSONObject().put("format", FORMAT).put("version", VERSION)
        val all = JSONObject()
        val hidden = PrivateApps(privateSerials(context))
        val desktop = context.desktopDataStore.data.first().asMap().values.filterIsInstance<String>()
        val privateIcons = desktop.flatMap { hidden.iconIds(it) }.toSet()
        stores(context).forEach { (name, store) ->
            val values = JSONObject()
            store.data.first().asMap().entries.sortedBy { it.key.name }.forEach { (key, value) ->
                val (type, json) = when (value) {
                    is Boolean -> "b" to value
                    is Int -> "i" to value
                    is Long -> "l" to value
                    is Float -> "f" to value.toDouble()
                    is String -> "s" to hidden.strip(value, privateIcons)
                    is Set<*> -> "ss" to JSONArray(value.map { it.toString() }.filterNot { hidden.isPrivate(it) }.sorted())
                    else -> return@forEach
                }
                values.put(key.name, JSONObject().put("t", type).put("v", json))
            }
            all.put(name, values)
        }
        root.put("stores", all)
        root.toString(2)
    }

    /** Writes [text] to [uri], replacing what the file held. */
    fun write(context: Context, uri: Uri, text: String) {
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot write the backup")
        stream.use { it.write(text.toByteArray()) }
    }

    /**
     * Reads a backup from [uri] and replaces the current setup with it. Throws when the file is
     * not a Perihel backup; then nothing is changed.
     */
    suspend fun restore(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                bytes.write(buffer, 0, read)
                require(bytes.size() <= MAX_BYTES) { "Too big for a Perihel backup" }
            }
            bytes.toByteArray().decodeToString()
        }
            ?: error("Cannot read the backup")
        val root = JSONObject(text)
        require(root.optString("format") == FORMAT) { "Not a Perihel backup" }
        val all = root.getJSONObject("stores")
        val stores = stores(context)
        // Read in full before anything is replaced, so a broken file changes nothing.
        val parsed = stores.keys.associateWith { name ->
            val values = all.optJSONObject(name) ?: JSONObject()
            values.keys().asSequence().mapNotNull { key ->
                val entry = values.getJSONObject(key)
                val type = entry.getString("t")
                require(type == BackupTypes.expected(name, key)) { "$name/$key has the wrong kind of value" }
                when (type) {
                    "b" -> entryOf(booleanPreferencesKey(key), entry.getBoolean("v"))
                    "i" -> entryOf(intPreferencesKey(key), entry.getInt("v"))
                    "l" -> entryOf(longPreferencesKey(key), entry.getLong("v"))
                    "f" -> entryOf(floatPreferencesKey(key), entry.getDouble("v").toFloat().also { require(it.isFinite()) { "$name/$key is not a number" } })
                    "s" -> entryOf(stringPreferencesKey(key), entry.getString("v"))
                    "ss" -> entry.getJSONArray("v").let { array ->
                        entryOf(stringSetPreferencesKey(key), (0 until array.length()).map { array.getString(it) }.toSet())
                    }
                    else -> null
                }
            }.toList()
        }
        parsed.forEach { (name, writes) ->
            stores.getValue(name).edit { prefs ->
                prefs.clear()
                @Suppress("UNCHECKED_CAST")
                writes.forEach { (key, value) -> prefs[key as Preferences.Key<Any>] = value }
            }
        }
    }

    // A plain pair: inside DataStore code "to" makes a Preferences.Pair, which cannot be destructured.
    private fun entryOf(key: Preferences.Key<*>, value: Any): Pair<Preferences.Key<*>, Any> = Pair(key, value)
}
