package dpdns.histream.nuvio

import kotlinx.serialization.json.*

const val CINEMETA_BASE = "https://v3-cinemeta.strem.io"

data class AddonState(val url: String, val enabled: Boolean = true)
data class AddonCatalog(val type: String, val id: String, val name: String)
data class AddonManifest(
    val id: String = "", val name: String = "", val version: String = "",
    val logo: String? = null, val description: String = "",
    val resources: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val idPrefixes: List<String> = emptyList(),
    val catalogs: List<AddonCatalog> = emptyList(),
)

data class AddonStream(
    val name: String = "", val title: String = "",
    val url: String? = null, val infoHash: String? = null, val externalUrl: String? = null,
    val description: String = "", val addonName: String = "", val addonUrl: String = "",
    val bingeGroup: String? = null,
)

fun normalizeAddonUrl(raw: String): String {
    var u = raw.trim().trimEnd('/')
    if (u.isEmpty()) return u
    if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://$u"
    if (!u.endsWith("/manifest.json")) u = "$u/manifest.json"
    return u
}
fun addonBase(manifestUrl: String): String = normalizeAddonUrl(manifestUrl).removeSuffix("/manifest.json")

fun manifestHasStream(m: AddonManifest): Boolean = m.resources.any { it == "stream" }

private suspend fun fetchJson(http: CookieHttp, url: String): JsonObject? {
    val resp = http.get(url)
    if (resp.status !in 200..299) return null
    return try { Json.parseToJsonElement(resp.text).o() } catch (e: Exception) { null }
}

suspend fun fetchManifest(http: CookieHttp, url: String): AddonManifest {
    val o = fetchJson(http, normalizeAddonUrl(url)) ?: throw IllegalStateException("manifest fetch failed")
    val resources = o.a("resources")?.mapNotNull { e ->
        val p = e.o()
        if (p != null) p.s("name") else (e as? JsonPrimitive)?.content
    } ?: emptyList()
    return AddonManifest(
        id = o.s("id") ?: "", name = o.s("name") ?: url, version = o.s("version") ?: "",
        logo = o.s("logo"), description = o.s("description") ?: "",
        resources = resources,
        types = o.a("types")?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList(),
        idPrefixes = o.a("idPrefixes")?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList(),
        catalogs = o.a("catalogs")?.mapNotNull { e ->
            val c = e.o() ?: return@mapNotNull null
            AddonCatalog(c.s("type") ?: return@mapNotNull null, c.s("id") ?: return@mapNotNull null, c.s("name") ?: "")
        } ?: emptyList(),
    )
}

// Catalog extra encoding: one path segment k=v&k=v.json, values %20-encoded.
// Stream/meta ids keep ':' RAW (tt0903740:1:1) — encodeURIComponent breaks addons.
private fun encodeExtra(extra: Map<String, String>): String =
    extra.entries.filter { it.value.isNotEmpty() }.joinToString("&") { "${it.key}=${urlEnc(it.value)}" }

suspend fun addonCatalog(http: CookieHttp, addonUrl: String, catalog: AddonCatalog, extra: Map<String, String> = emptyMap()): List<MediaItem> {
    val ex = encodeExtra(extra)
    val o = fetchJson(http, "${addonBase(addonUrl)}/catalog/${catalog.type}/${catalog.id}${if (ex.isNotEmpty()) "/$ex" else ""}.json") ?: return emptyList()
    return o.a("metas")?.mapNotNull { e ->
        val m = e.o() ?: return@mapNotNull null
        MediaItem(
            id = 0,
            mediaType = if ((m.s("type") ?: "") == "series") "tv" else "movie",
            title = m.s("name") ?: return@mapNotNull null,
            posterPath = m.s("poster"), backdropPath = m.s("background"),
            year = (m.s("releaseInfo") ?: m.s("year") ?: "").take(4),
            rating = m.s("imdbRating")?.toDoubleOrNull(),
            overview = m.s("description") ?: "",
            externalId = m.s("id") ?: "",
        )
    } ?: emptyList()
}

suspend fun addonStreams(http: CookieHttp, addonUrl: String, type: String, id: String, addonName: String): List<AddonStream> {
    val o = fetchJson(http, "${addonBase(addonUrl)}/stream/$type/$id.json") ?: return emptyList()
    return o.a("streams")?.mapNotNull { e ->
        val s = e.o() ?: return@mapNotNull null
        AddonStream(
            name = s.s("name") ?: "", title = s.s("title") ?: "",
            url = s.s("url"), infoHash = s.s("infoHash"), externalUrl = s.s("externalUrl"),
            description = s.s("description") ?: "", addonName = addonName, addonUrl = addonUrl,
            bingeGroup = s.o("behaviorHints")?.s("bingeGroup"),
        )
    } ?: emptyList()
}

suspend fun addonMeta(http: CookieHttp, addonUrl: String, type: String, id: String): JsonObject? {
    val o = fetchJson(http, "${addonBase(addonUrl)}/meta/$type/$id.json") ?: return null
    val m = o.o("meta") ?: return null
    return if (m.isEmpty()) null else m // Cinemeta returns {} for unknown ids
}

/**
 * Resolve a TMDB item to the id an addon expects:
 * 1) addon advertises tmdb: prefix → tmdb:{id}
 * 2) known imdbId → tt…
 * 3) Cinemeta search by title, year match, confirmed via meta.moviedb_id
 */
suspend fun resolveAddonId(http: CookieHttp, manifest: AddonManifest, item: MediaItem, imdbId: String?): String? {
    if (manifest.idPrefixes.contains("tmdb:")) return "tmdb:${item.id}"
    if (!imdbId.isNullOrEmpty()) return imdbId
    return try {
        val cat = AddonCatalog(if (item.mediaType == "tv") "series" else "movie", "top", "top")
        // Read the raw catalog: preview items carry the tt id we need (MediaItem.id is TMDB-only).
        val raw = fetchJson(http, "${addonBase(CINEMETA_BASE)}/catalog/${cat.type}/top/search=${urlEnc(item.title)}.json")
        val metas = raw?.a("metas") ?: return null
        val rawHit = metas.firstOrNull { e ->
            val m = e.o() ?: return@firstOrNull false
            (m.s("releaseInfo") ?: m.s("year") ?: "").take(4) == item.year
        } ?: metas.firstOrNull()
        (rawHit?.o()?.s("id"))?.takeIf { it.startsWith("tt") }
    } catch (e: Exception) { null }
}

fun qualityOf(s: AddonStream): String {
    val t = "${s.name} ${s.title}"
    val m = Regex("""\b(2160p|4K|1440p|1080p|720p|480p|360p)\b""", RegexOption.IGNORE_CASE).find(t)
    if (m != null) return m.value.uppercase().replace("2160P", "4K")
    if (Regex("""WEB[- ]?DL|BluRay|HDR""", RegexOption.IGNORE_CASE).containsMatchIn(t)) return "HD"
    return when {
        s.url != null -> "Stream"
        s.infoHash != null -> "Torrent"
        s.externalUrl != null -> "External"
        else -> "HD"
    }
}

fun loadAddons(store: KeyValueStore): List<AddonState> {
    val raw = store.get("addons") ?: return listOf(AddonState("$CINEMETA_BASE/manifest.json", true))
    val list = raw.split("\n").mapNotNull { line ->
        if (line.isBlank()) null else {
            val parts = line.split("|")
            AddonState(parts[0], parts.getOrNull(1) != "0")
        }
    }
    return list.ifEmpty { listOf(AddonState("$CINEMETA_BASE/manifest.json", true)) }
}

fun saveAddons(store: KeyValueStore, addons: List<AddonState>) {
    store.put("addons", addons.joinToString("\n") { "${it.url}|${if (it.enabled) 1 else 0}" })
}
