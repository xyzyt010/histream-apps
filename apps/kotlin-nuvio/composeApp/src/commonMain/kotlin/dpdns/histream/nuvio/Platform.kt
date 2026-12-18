package dpdns.histream.nuvio

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp

const val APP_VERSION = "1.2.0"
const val UPDATE_REPO = "xyzyt010/histream-apps"

data class HttpResp(val status: Int, val body: ByteArray, val setCookies: List<String> = emptyList()) {
    val text: String get() = body.decodeToString()
    override fun equals(other: Any?): Boolean =
        other is HttpResp && status == other.status && body.contentEquals(other.body)
    override fun hashCode(): Int = 31 * status + body.contentHashCode()
}

/** Key-value persistence (SharedPreferences on Android, properties file on desktop). */
interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}

expect fun createStore(): KeyValueStore

/** Platform back handling (Android system Back; no-op on desktop). */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/** Optional deep-open for screenshots/debugging: "tv:1396", "movie:550", "person:31", "search", "library", "profile". */
expect val initialOpen: String

/** One low-level HTTP call. Implementations: HttpURLConnection on both platforms. */
expect suspend fun httpRequest(
    method: String,
    url: String,
    headers: Map<String, String> = emptyMap(),
    body: ByteArray? = null,
): HttpResp

expect fun decodeImage(bytes: ByteArray): ImageBitmap?

/** Loads a bundled agency rating icon (bundled rating PNG files) on this platform. */
@Composable
expect fun PlatformRatingIcon(icon: String, size: Dp)

/** WebView player for embed pages and direct (addon/self-hosted) URLs. */
@Composable
expect fun PlatformWebPlayer(url: String, modifier: Modifier = Modifier)

/** Open a URL in the system browser / handler (external player, magnet:, source links). */
expect fun openExternal(url: String)

/** Fullscreen player: lock to landscape on Android while active, restore after. */
expect fun setPlayerFullscreen(active: Boolean)

/** Host part of an absolute URL (for per-host cookie jars). */
expect fun urlHost(url: String): String

/**
 * Cookie-aware HTTP client. The histream backend scopes history/watchlist to a
 * guest cookie (sv_guest) or account cookie (sv_token); native clients keep
 * their own jar — one jar per backend host.
 */
class CookieHttp(private val store: KeyValueStore) {
    private fun jarKey(host: String) = "cookies::$host"
    private fun rawJar(host: String): MutableMap<String, String> {
        val raw = store.get(jarKey(host)) ?: return mutableMapOf()
        return raw.split(";").mapNotNull { p ->
            val i = p.indexOf('=')
            if (i <= 0) null else p.substring(0, i).trim() to p.substring(i + 1).trim()
        }.toMap(mutableMapOf())
    }

    private fun saveJar(host: String, jar: Map<String, String>) {
        if (jar.isEmpty()) store.remove(jarKey(host))
        else store.put(jarKey(host), jar.entries.joinToString("; ") { "${it.key}=${it.value}" })
    }

    suspend fun request(method: String, url: String, headers: Map<String, String> = emptyMap(), body: ByteArray? = null): HttpResp {
        val host = urlHost(url)
        val jar = rawJar(host)
        val h = headers.toMutableMap()
        if (jar.isNotEmpty() && !h.containsKey("Cookie")) {
            h["Cookie"] = jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
        }
        val resp = httpRequest(method, url, h, body)
        if (resp.setCookies.isNotEmpty()) {
            for (sc in resp.setCookies) {
                val pair = sc.substringBefore(';').trim()
                val i = pair.indexOf('=')
                if (i > 0) jar[pair.substring(0, i).trim()] = pair.substring(i + 1).trim()
            }
            saveJar(host, jar)
        }
        return resp
    }

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): HttpResp = request("GET", url, headers)
    suspend fun post(url: String, body: String, headers: Map<String, String> = emptyMap()): HttpResp =
        request("POST", url, headers + ("Content-Type" to "application/json"), body.encodeToByteArray())
    suspend fun delete(url: String): HttpResp = request("DELETE", url)
}
