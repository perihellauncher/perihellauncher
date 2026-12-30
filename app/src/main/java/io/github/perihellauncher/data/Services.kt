// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.core.AppSearch
import io.github.perihellauncher.core.Pkce
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Kept apart, so a backup never holds them: the sign-ins to the connected services. */
private val Context.serviceDataStore by preferencesDataStore(name = "services")

/**
 * The client ids of the apps registered for Perihel at each service. They are not secret:
 * an app on a phone can't keep a secret, so every sign-in uses PKCE or a device code instead.
 * Empty means not registered yet; that service is then not offered.
 */
object ServiceClientIds {
    const val GITHUB = "Ov23li9UpALbiytwFnVO"
    const val TWITCH = "l9a0ugrbjxocxe703t86d5quevhp33"
    const val DROPBOX = "a0v4o93bsbkokze"
    const val MICROSOFT = "fb4c366a-d52d-4817-a2bc-ce78cb3c0554"
    const val SLACK = "13016099167735.13035201537092"
}

/** How a service signs in: a code typed on the service's site, or the browser coming back to Perihel. */
enum class SignIn { DEVICE_CODE, BROWSER }

/** The services the search can look in, in the order of their groups. Full edition only. */
enum class Service(val label: String, val signIn: SignIn, val builtInId: String) {
    GITHUB("GitHub", SignIn.DEVICE_CODE, ServiceClientIds.GITHUB),
    TWITCH("Twitch", SignIn.DEVICE_CODE, ServiceClientIds.TWITCH),
    DROPBOX("Dropbox", SignIn.BROWSER, ServiceClientIds.DROPBOX),
    ONEDRIVE("OneDrive", SignIn.BROWSER, ServiceClientIds.MICROSOFT),
    SLACK("Slack", SignIn.BROWSER, ServiceClientIds.SLACK),

    /** Spotify allows five users per app, so everyone brings a client id of their own. */
    SPOTIFY("Spotify", SignIn.BROWSER, ""),
    ;

    /** The user fills in a client id of their own. */
    val ownId: Boolean get() = this == SPOTIFY

    companion object {
        /** The services this build can offer. */
        fun offered(): List<Service> = if (!BuildConfig.FULL_EDITION) emptyList() else entries.filter { it.ownId || it.builtInId.isNotEmpty() }
    }
}

/** Who is signed in at a service. */
data class ServiceAccount(val service: Service, val name: String)

/** Something found at a service: [url] opens it, in its app when that is installed. */
data class ServiceHit(val service: Service, val title: String, val subtitle: String?, val url: String)

/** What the user sees while signing in with a device code. */
data class DeviceCode(val userCode: String, val verificationUrl: String, val deviceCode: String, val interval: Long, val expiresAt: Long)

/**
 * Signs in to the services, keeps the tokens encrypted on the phone, and searches there.
 * Every failure is quiet: a service that does not answer just shows nothing.
 */
class Services(context: Context) {
    private val store = context.applicationContext.serviceDataStore
    private val cipher = KeystoreCipher(ALIAS)

    private fun key(service: Service, field: String) = stringPreferencesKey("${service.name.lowercase()}_$field")

    private fun Preferences.secret(service: Service, field: String): String? =
        this[key(service, field)]?.let(cipher::decrypt)?.takeIf { it.isNotEmpty() }

    val accounts: Flow<List<ServiceAccount>> = store.data.map { prefs ->
        Service.offered().mapNotNull { s ->
            if (prefs.secret(s, "access") == null) null else ServiceAccount(s, prefs[key(s, "name")].orEmpty())
        }
    }.distinctUntilChanged()

    /** The user's own client id for [Service.ownId] services. */
    val ownIds: Flow<Map<Service, String>> = store.data.map { prefs ->
        Service.entries.filter { it.ownId }.associateWith { prefs[key(it, "client")].orEmpty() }
    }.distinctUntilChanged()

    suspend fun setOwnId(service: Service, id: String) = store.edit { it[key(service, "client")] = id.trim() }

    private suspend fun clientId(service: Service): String =
        if (service.ownId) store.data.first()[key(service, "client")].orEmpty() else service.builtInId

    suspend fun signOut(service: Service) {
        store.edit { prefs -> listOf("access", "refresh", "expires", "name", "user", "verifier", "state").forEach { prefs.remove(key(service, it)) } }
        caches.remove(service)
    }

    // Sign in with the browser (PKCE)

    /** The link that opens the service's sign-in page; it comes back to [REDIRECT]. */
    suspend fun browserSignIn(service: Service): Uri? {
        val client = clientId(service).takeIf { it.isNotEmpty() } ?: return null
        val verifier = Pkce.verifier()
        val state = Pkce.state()
        store.edit {
            it[key(service, "verifier")] = cipher.encrypt(verifier)
            it[key(service, "state")] = state
        }
        val base = when (service) {
            Service.DROPBOX -> Uri.parse("https://www.dropbox.com/oauth2/authorize").buildUpon()
                .appendQueryParameter("token_access_type", "offline")
            Service.ONEDRIVE -> Uri.parse("https://login.microsoftonline.com/common/oauth2/v2.0/authorize").buildUpon()
                .appendQueryParameter("scope", "Files.Read User.Read offline_access")
            Service.SLACK -> Uri.parse("https://slack.com/oauth/v2/authorize").buildUpon()
                .appendQueryParameter("user_scope", "search:read,channels:read,groups:read,im:read,users:read")
            Service.SPOTIFY -> Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
                .appendQueryParameter("scope", "playlist-read-private playlist-read-collaborative")
            else -> return null
        }
        return base
            .appendQueryParameter("client_id", client)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT)
            .appendQueryParameter("code_challenge", Pkce.challenge(verifier))
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .build()
    }

    /** The browser came back with [uri]: trade its code for tokens. Returns the service, or null on failure. */
    suspend fun finishBrowserSignIn(uri: Uri): Service? = withContext(Dispatchers.IO) { finishBrowser(uri) }

    private suspend fun finishBrowser(uri: Uri): Service? {
        // Any app can send something here; an address without parts has no parameters to read.
        if (!uri.isHierarchical || !uri.toString().startsWith("$REDIRECT?")) return null
        val state = uri.getQueryParameter("state") ?: return null
        val code = uri.getQueryParameter("code") ?: return null
        val prefs = store.data.first()
        val service = Service.entries.firstOrNull { prefs[key(it, "state")] == state } ?: return null
        val verifier = prefs.secret(service, "verifier") ?: return null
        store.edit {
            it.remove(key(service, "state"))
            it.remove(key(service, "verifier"))
        }
        val client = clientId(service)
        val form = mapOf(
            "grant_type" to "authorization_code",
            "code" to code,
            "redirect_uri" to REDIRECT,
            "client_id" to client,
            "code_verifier" to verifier,
        )
        val answer = runCatching { post(tokenUrl(service), form) }.getOrNull() ?: return null
        val tokens = if (service == Service.SLACK) answer.optJSONObject("authed_user") ?: return null else answer
        if (!saveTokens(service, tokens)) return null
        runCatching { fetchAccount(service) }
        return service
    }

    // Sign in with a device code

    suspend fun startDeviceCode(service: Service): DeviceCode? = withContext(Dispatchers.IO) { startDevice(service) }

    private suspend fun startDevice(service: Service): DeviceCode? = runCatching {
        val client = clientId(service).takeIf { it.isNotEmpty() } ?: return null
        val json = when (service) {
            Service.GITHUB -> post("https://github.com/login/device/code", mapOf("client_id" to client, "scope" to "read:user"))
            Service.TWITCH -> post("https://id.twitch.tv/oauth2/device", mapOf("client_id" to client, "scopes" to "user:read:follows"))
            else -> return null
        }
        DeviceCode(
            userCode = json.getString("user_code"),
            verificationUrl = json.optString("verification_uri").ifEmpty { json.optString("verification_uri_complete") },
            deviceCode = json.getString("device_code"),
            interval = json.optLong("interval", 5).coerceAtLeast(1),
            expiresAt = System.currentTimeMillis() + json.optLong("expires_in", 900) * 1000,
        )
    }.getOrNull()

    /**
     * Asks once whether the user has entered [code] yet. True when signed in, false while
     * still waiting, null when it failed or ran out of time.
     */
    suspend fun pollDeviceCode(service: Service, code: DeviceCode): Boolean? = withContext(Dispatchers.IO) { pollDevice(service, code) }

    private suspend fun pollDevice(service: Service, code: DeviceCode): Boolean? {
        if (System.currentTimeMillis() > code.expiresAt) return null
        val client = clientId(service)
        val (url, form) = when (service) {
            Service.GITHUB -> "https://github.com/login/oauth/access_token" to mapOf(
                "client_id" to client,
                "device_code" to code.deviceCode,
                "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
            )
            Service.TWITCH -> "https://id.twitch.tv/oauth2/token" to mapOf(
                "client_id" to client,
                "scopes" to "user:read:follows",
                "device_code" to code.deviceCode,
                "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
            )
            else -> return null
        }
        val json = runCatching { post(url, form, acceptErrors = true) }.getOrNull() ?: return false
        if (json.has("access_token")) {
            if (!saveTokens(service, json)) return null
            runCatching { fetchAccount(service) }
            return true
        }
        val error = json.optString("error").ifEmpty { json.optString("message") }
        return if (error.contains("pending") || error.contains("slow_down")) false else null
    }

    private suspend fun saveTokens(service: Service, json: JSONObject): Boolean {
        val access = json.optString("access_token").takeIf { it.isNotEmpty() } ?: return false
        val refresh = json.optString("refresh_token")
        val expiresIn = json.optLong("expires_in", 0)
        store.edit {
            it[key(service, "access")] = cipher.encrypt(access)
            if (refresh.isNotEmpty()) it[key(service, "refresh")] = cipher.encrypt(refresh)
            if (expiresIn > 0) it[key(service, "expires")] = (System.currentTimeMillis() + expiresIn * 1000).toString() else it.remove(key(service, "expires"))
        }
        return true
    }

    private fun tokenUrl(service: Service) = when (service) {
        Service.DROPBOX -> "https://api.dropboxapi.com/oauth2/token"
        Service.ONEDRIVE -> "https://login.microsoftonline.com/common/oauth2/v2.0/token"
        Service.SLACK -> "https://slack.com/api/oauth.v2.access"
        Service.SPOTIFY -> "https://accounts.spotify.com/api/token"
        Service.TWITCH -> "https://id.twitch.tv/oauth2/token"
        Service.GITHUB -> "https://github.com/login/oauth/access_token"
    }

    /** A token that still works, refreshed when it is (almost) out of date. */
    private suspend fun token(service: Service): String? {
        val prefs = store.data.first()
        val access = prefs.secret(service, "access") ?: return null
        val expires = prefs[key(service, "expires")]?.toLongOrNull() ?: return access
        if (System.currentTimeMillis() < expires - 60_000) return access
        val refresh = prefs.secret(service, "refresh") ?: return access
        val json = runCatching {
            post(tokenUrl(service), mapOf("grant_type" to "refresh_token", "refresh_token" to refresh, "client_id" to clientId(service)))
        }.getOrNull() ?: return null
        val tokens = if (service == Service.SLACK) json.optJSONObject("authed_user") ?: json else json
        if (!saveTokens(service, tokens)) return null
        return tokens.optString("access_token")
    }

    /** Remembers the account name (shown in the settings) and the ids the search needs. */
    private suspend fun fetchAccount(service: Service) {
        val token = token(service) ?: return
        val (name, user) = when (service) {
            Service.GITHUB -> get("https://api.github.com/user", token, service).let { it.getString("login") to it.getString("login") }
            Service.TWITCH -> get("https://api.twitch.tv/helix/users", token, service).getJSONArray("data").getJSONObject(0)
                .let { it.getString("display_name") to it.getString("id") }
            Service.DROPBOX -> post("https://api.dropboxapi.com/2/users/get_current_account", null, bearer = token)
                .let { it.getJSONObject("name").getString("display_name") to "" }
            Service.ONEDRIVE -> get("https://graph.microsoft.com/v1.0/me", token, service)
                .let { it.optString("userPrincipalName").ifEmpty { it.optString("displayName") } to "" }
            Service.SLACK -> get("https://slack.com/api/auth.test", token, service).let { it.optString("user") + " · " + it.optString("team") to it.optString("team_id") }
            Service.SPOTIFY -> get("https://api.spotify.com/v1/me", token, service).let { it.optString("display_name").ifEmpty { it.optString("id") } to "" }
        }
        store.edit {
            it[key(service, "name")] = name
            it[key(service, "user")] = user
        }
    }

    // Search

    /** Lists that are read once and then filtered on the phone: followed channels, repositories, playlists. */
    private val caches = mutableMapOf<Service, Pair<Long, List<ServiceHit>>>()

    private suspend fun cached(service: Service, load: suspend () -> List<ServiceHit>): List<ServiceHit> {
        caches[service]?.let { (at, list) -> if (System.currentTimeMillis() - at < CACHE_MS) return list }
        return load().also { caches[service] = System.currentTimeMillis() to it }
    }

    suspend fun search(service: Service, query: String, limit: Int): List<ServiceHit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = token(service) ?: return@runCatching emptyList()
            val user = store.data.first()[key(service, "user")].orEmpty()
            val q = query.trim()
            when (service) {
                Service.GITHUB -> {
                    val repos = cached(service) {
                        val list = getArray("https://api.github.com/user/repos?per_page=100&sort=updated", token, service)
                        (0 until list.length()).map { list.getJSONObject(it) }.map {
                            ServiceHit(service, it.getString("full_name"), it.optString("description").takeIf { d -> d.isNotEmpty() && d != "null" }, it.getString("html_url"))
                        }
                    }
                    val found = AppSearch.searchBy(repos, q, { it.title.substringAfter('/') }, { listOf(it.title) })
                    val pulls = get("https://api.github.com/search/issues?per_page=$limit&q=" + enc("$q is:pr involves:$user"), token, service)
                        .getJSONArray("items").let { items ->
                            (0 until items.length()).map { items.getJSONObject(it) }.map {
                                ServiceHit(service, it.getString("title"), it.getString("repository_url").substringAfter("/repos/") + " #" + it.getInt("number"), it.getString("html_url"))
                            }
                        }
                    (found + pulls).take(limit)
                }
                Service.TWITCH -> {
                    val channels = cached(service) {
                        val data = get("https://api.twitch.tv/helix/channels/followed?first=100&user_id=" + enc(user), token, service).getJSONArray("data")
                        (0 until data.length()).map { data.getJSONObject(it) }.map {
                            ServiceHit(service, it.getString("broadcaster_name"), null, "https://www.twitch.tv/" + it.getString("broadcaster_login"))
                        }
                    }
                    AppSearch.searchBy(channels, q, { it.title }).take(limit)
                }
                Service.DROPBOX -> {
                    val body = JSONObject().put("query", q).put("options", JSONObject().put("max_results", limit))
                    val matches = post("https://api.dropboxapi.com/2/files/search_v2", null, bearer = token, json = body).getJSONArray("matches")
                    (0 until matches.length()).map { matches.getJSONObject(it).getJSONObject("metadata").getJSONObject("metadata") }.map {
                        val path = it.getString("path_display")
                        ServiceHit(service, it.getString("name"), path.substringBeforeLast('/').ifEmpty { "/" }, "https://www.dropbox.com/home" + Uri.encode(path, "/"))
                    }
                }
                Service.ONEDRIVE -> {
                    val url = "https://graph.microsoft.com/v1.0/me/drive/root/search(q='" + Uri.encode(q.replace("'", "''")) + "')?\$top=$limit&\$select=name,webUrl,parentReference"
                    val items = get(url, token, service).getJSONArray("value")
                    (0 until items.length()).map { items.getJSONObject(it) }.map {
                        val parent = it.optJSONObject("parentReference")?.optString("path")?.substringAfter("root:")?.ifEmpty { "/" }
                        ServiceHit(service, it.getString("name"), parent, it.getString("webUrl"))
                    }
                }
                Service.SLACK -> {
                    val channels = cached(service) {
                        val list = get("https://slack.com/api/conversations.list?limit=500&exclude_archived=true&types=public_channel,private_channel", token, service)
                            .optJSONArray("channels") ?: JSONArray()
                        (0 until list.length()).map { list.getJSONObject(it) }.map {
                            ServiceHit(service, "#" + it.getString("name"), null, "slack://channel?team=" + user + "&id=" + it.getString("id"))
                        }
                    }
                    val found = AppSearch.searchBy(channels, q, { it.title.removePrefix("#") })
                    val messages = get("https://slack.com/api/search.messages?count=$limit&query=" + enc(q), token, service)
                        .optJSONObject("messages")?.optJSONArray("matches") ?: JSONArray()
                    val hits = (0 until messages.length()).map { messages.getJSONObject(it) }.map {
                        val where = it.optJSONObject("channel")?.optString("name")?.takeIf { n -> n.isNotEmpty() }?.let { n -> "#$n" }
                        ServiceHit(service, it.optString("text").replace(Regex("\\s+"), " "), listOfNotNull(it.optString("username").takeIf { u -> u.isNotEmpty() }, where).joinToString(" · "), it.getString("permalink"))
                    }
                    (found + hits).take(limit)
                }
                Service.SPOTIFY -> {
                    val playlists = cached(service) {
                        val items = get("https://api.spotify.com/v1/me/playlists?limit=50", token, service).getJSONArray("items")
                        (0 until items.length()).mapNotNull { items.optJSONObject(it) }.map {
                            ServiceHit(service, it.getString("name"), it.optJSONObject("owner")?.optString("display_name"), it.getJSONObject("external_urls").getString("spotify"))
                        }
                    }
                    AppSearch.searchBy(playlists, q, { it.title }).take(limit)
                }
            }
        }.getOrDefault(emptyList())
    }

    // HTTP

    private fun enc(text: String) = URLEncoder.encode(text, "UTF-8")

    private fun open(url: String, token: String?, service: Service?): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "Perihel-Launcher")
        if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
        if (service == Service.TWITCH) c.setRequestProperty("Client-Id", ServiceClientIds.TWITCH)
        return c
    }

    private fun read(c: HttpURLConnection, acceptErrors: Boolean): String {
        try {
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else if (acceptErrors) c.errorStream ?: error("HTTP $code") else error("HTTP $code")
            return stream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun getText(url: String, token: String, service: Service): String = read(open(url, token, service), acceptErrors = false)

    private fun get(url: String, token: String, service: Service): JSONObject = JSONObject(getText(url, token, service))

    private fun getArray(url: String, token: String, service: Service): JSONArray = JSONArray(getText(url, token, service))

    /** Posts [form] as a form, or [json] as JSON, or nothing (Dropbox wants an empty body as "null"). */
    private fun post(url: String, form: Map<String, String>?, acceptErrors: Boolean = false, bearer: String? = null, json: JSONObject? = null): JSONObject {
        val c = open(url, bearer, null)
        c.requestMethod = "POST"
        c.doOutput = true
        val body = when {
            form != null -> {
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                form.entries.joinToString("&") { (k, v) -> enc(k) + "=" + enc(v) }
            }
            json != null -> {
                c.setRequestProperty("Content-Type", "application/json")
                json.toString()
            }
            else -> {
                c.setRequestProperty("Content-Type", "application/json")
                "null"
            }
        }
        c.outputStream.use { it.write(body.toByteArray()) }
        return JSONObject(read(c, acceptErrors))
    }

    companion object {
        /** Where the browser sends the user back after signing in; only the full edition listens for it. */
        const val REDIRECT = "io.github.perihellauncher://oauth"
        private const val ALIAS = "perihel_service_tokens"
        private const val CACHE_MS = 10 * 60 * 1000L
    }
}
