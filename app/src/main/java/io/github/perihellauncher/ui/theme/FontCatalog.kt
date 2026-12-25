// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui.theme

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A font from the catalogue, downloaded to the cache so it can be previewed. */
data class CatalogFont(val family: String, val name: String, val file: File)

/**
 * The open fonts of the public Google Fonts collection on GitHub (github.com/google/fonts, the
 * "ofl" folder), without Google Play services. Full edition only: the standard edition has no
 * internet access. Only the list of families and the one font that is picked are downloaded.
 */
object FontCatalog {
    private const val API = "https://api.github.com/repos/google/fonts"
    private const val LIST_MAX_AGE_MS = 24L * 60 * 60 * 1000

    /** The font families, by folder name (for example "spacegrotesk"); kept for a day. */
    suspend fun families(context: Context): List<String> = withContext(Dispatchers.IO) {
        val cache = File(context.cacheDir, "font-catalogue.txt")
        if (cache.isFile && System.currentTimeMillis() - cache.lastModified() < LIST_MAX_AGE_MS) {
            return@withContext cache.readLines().filter(String::isNotBlank)
        }
        // The "ofl" folder holds over a thousand families: read it as a git tree, which is not cut off.
        val root = JSONArray(get("$API/contents"))
        val ofl = (0 until root.length()).map { root.getJSONObject(it) }.first { it.getString("name") == "ofl" }
        val tree = JSONObject(get("$API/git/trees/${ofl.getString("sha")}")).getJSONArray("tree")
        val names = (0 until tree.length()).map { tree.getJSONObject(it) }
            .filter { it.optString("type") == "tree" }
            .map { it.getString("path") }
            .filter { it.matches(Regex("[a-z0-9_-]+")) }
            .sorted()
        cache.writeText(names.joinToString("\n"))
        names
    }

    /** Downloads the regular font of [family] to the cache, with its real name. */
    suspend fun fetch(context: Context, family: String): CatalogFont? = withContext(Dispatchers.IO) {
        require(family.matches(Regex("[a-z0-9_-]+")))
        val files = JSONArray(get("$API/contents/ofl/${URLEncoder.encode(family, "UTF-8")}"))
        val entries = (0 until files.length()).map { files.getJSONObject(it) }
        fun url(name: String) = entries.firstOrNull { it.getString("name") == name }?.optString("download_url")
        val fonts = entries.map { it.getString("name") }.filter { it.endsWith(".ttf") && !it.contains("Italic") }
        // The variable font holds every weight; otherwise the Regular one.
        val pick = fonts.firstOrNull { it.contains("[wght]") } ?: fonts.firstOrNull { it.endsWith("-Regular.ttf") }
            ?: fonts.firstOrNull() ?: return@withContext null
        val name = url("METADATA.pb")?.let { meta -> Regex("name: \"([^\"]+)\"").find(get(meta))?.groupValues?.get(1) }
            ?: family.replaceFirstChar(Char::uppercase)
        val target = File(File(context.cacheDir, "font-catalogue").apply { mkdirs() }, "$family.ttf")
        val download = url(pick) ?: return@withContext null
        if (!download.startsWith("https://raw.githubusercontent.com/")) return@withContext null
        open(download).inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
        if (!Fonts.isFont(target)) {
            target.delete()
            return@withContext null
        }
        CatalogFont(family, name, target)
    }

    private fun get(url: String): String = open(url).inputStream.bufferedReader().use { it.readText() }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "Perihel-Launcher")
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            error("HTTP ${connection.responseCode}")
        }
        return connection
    }
}
