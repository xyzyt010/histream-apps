package dpdns.histream.nuvio

import kotlinx.serialization.json.*

data class AgencyMeta(val label: String, val icon: String, val format: (Double) -> String)
data class RatingScore(
    val source: String, val label: String, val icon: String?,
    val display: String, val score: Double?, val votes: String, val url: String?,
)

/** Ordered agency catalogue. Icons live in rating-icons/ (official brand images). */
val AGENCIES: Map<String, AgencyMeta> = linkedMapOf(
    "imdb" to AgencyMeta("IMDb", "imdb") { "%.1f".format(it) },
    "tmdb" to AgencyMeta("TMDB", "tmdb") { if (it <= 10) "${(it * 10).toInt()}%" else "${it.toInt()}%" },
    "themoviedb" to AgencyMeta("TMDB", "tmdb") { if (it <= 10) "${(it * 10).toInt()}%" else "${it.toInt()}%" },
    "rottentomatoes" to AgencyMeta("RT Critics", "rottentomatoes") { "${it.toInt()}%" },
    "rottentomatoes_audience" to AgencyMeta("RT Audience", "rt-audience") { "${it.toInt()}%" },
    "audience_score" to AgencyMeta("RT Audience", "rt-audience") { "${it.toInt()}%" },
    "metacritic" to AgencyMeta("Metacritic", "metacritic") { "${it.toInt()}" },
    "metacritic_audience" to AgencyMeta("MC Audience", "metacritic") { "${it.toInt()}" },
    "letterboxd" to AgencyMeta("Letterboxd", "letterboxd") { "%.1f★".format(it) },
    "trakt" to AgencyMeta("Trakt", "trakt") { "${it.toInt()}%" },
    "rogerebert" to AgencyMeta("RogerEbert.com", "rogerebert") { if (it in 0.5..4.0) "★".repeat(it.toInt()) else "${it.toInt()}%" },
    "ebert" to AgencyMeta("RogerEbert.com", "rogerebert") { if (it in 0.5..4.0) "★".repeat(it.toInt()) else "${it.toInt()}%" },
    "mdblist" to AgencyMeta("MDBList", "mdblist") { "${it.toInt()}%" },
    "mdb" to AgencyMeta("MDBList", "mdblist") { "${it.toInt()}%" },
    "myanimelist" to AgencyMeta("MyAnimeList", "myanimelist") { if (it <= 10) "%.1f".format(it) else "${it.toInt()}" },
    "mal" to AgencyMeta("MyAnimeList", "myanimelist") { if (it <= 10) "%.1f".format(it) else "${it.toInt()}" },
    "simkl" to AgencyMeta("SIMKL", "simkl") { "${it.toInt()}%" },
)

fun compactVotes(v: Double?): String {
    if (v == null || v <= 0) return ""
    fun fmt(x: Double, suf: String) = (if (x % 1.0 == 0.0) x.toInt().toString() else "%.1f".format(x)) + suf
    return when {
        v >= 1e6 -> fmt(v / 1e6, "M")
        v >= 1e3 -> fmt(v / 1e3, "K")
        else -> v.toInt().toString()
    }
}

/**
 * MDBList: ONE call returns every agency's score for a title.
 *   GET api.mdblist.com/imdb/{movie|show}/{tt}?apikey=KEY
 *   GET api.mdblist.com/tmdb/{movie|show}/{id}?apikey=KEY   (fallback, no IMDb id)
 * Key is the user's own free key (mdblist.com → Preferences → API), stored locally.
 */
suspend fun fetchRatings(
    http: CookieHttp, store: KeyValueStore,
    mediaType: String, tmdbId: Int, imdbId: String?,
): List<RatingScore> {
    val key = store.get("mdblist_key")?.trim().orEmpty()
    require(key.isNotEmpty()) { "no-key" }
    val kind = if (mediaType == "tv") "show" else "movie"
    val url = if (!imdbId.isNullOrEmpty())
        "https://api.mdblist.com/imdb/$kind/$imdbId?apikey=${urlEnc(key)}"
    else
        "https://api.mdblist.com/tmdb/$kind/$tmdbId?apikey=${urlEnc(key)}"
    val resp = http.get(url)
    if (resp.status == 401) throw IllegalStateException("MDBList key rejected — check Settings.")
    if (resp.status !in 200..299) throw IllegalStateException("MDBList HTTP ${resp.status}")
    val doc = Json.parseToJsonElement(resp.text).o() ?: throw IllegalStateException("MDBList: bad response")
    val out = mutableListOf<RatingScore>()
    fun push(source: String, value: JsonPrimitive?, score: JsonPrimitive?, votes: JsonPrimitive?, url: JsonPrimitive?) {
        val v = value?.doubleOrNull ?: return
        if (v == 0.0) return
        val meta = AGENCIES[source.lowercase()]
        out += RatingScore(
            source = source.lowercase(),
            label = meta?.label ?: source,
            icon = meta?.icon,
            display = meta?.format?.invoke(v) ?: v.toString(),
            score = score?.doubleOrNull,
            votes = compactVotes(votes?.doubleOrNull),
            url = url?.content?.takeIf { it.startsWith("http") },
        )
    }
    val ratings = doc["ratings"]
    if (ratings is JsonArray) {
        for (e in ratings) {
            val r = e.o() ?: continue
            push(r.s("source") ?: continue, r["value"] as? JsonPrimitive, r["score"] as? JsonPrimitive, r["votes"] as? JsonPrimitive, r["url"] as? JsonPrimitive)
        }
    } else if (ratings is JsonObject) {
        for ((k, v) in ratings) {
            val p = v as? JsonPrimitive
            val ov = v.o()
            push(k, p ?: ov?.get("value") as? JsonPrimitive, ov?.get("score") as? JsonPrimitive, ov?.get("votes") as? JsonPrimitive, ov?.get("url") as? JsonPrimitive)
        }
    }
    val topScore = doc["score"] as? JsonPrimitive
    if (topScore?.doubleOrNull != null && out.none { it.source == "mdblist" || it.source == "mdb" }) {
        push("mdblist", topScore, topScore, doc["votes"] as? JsonPrimitive, JsonPrimitive("https://mdblist.com"))
    }
    val order = AGENCIES.keys.toList()
    return out.sortedBy { val i = order.indexOf(it.source); if (i < 0) 99 else i }
}
