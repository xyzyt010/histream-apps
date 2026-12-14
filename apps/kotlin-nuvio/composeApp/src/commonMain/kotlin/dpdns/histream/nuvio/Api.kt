package dpdns.histream.nuvio

import kotlinx.serialization.json.*

const val TMDB_IMG = "https://image.tmdb.org/t/p"
fun imgUrl(path: String?, size: String = "w500"): String? = path?.let {
    if (it.startsWith("http")) it else "$TMDB_IMG/$size$it" // addon posters are absolute URLs
}

data class MediaItem(
    val id: Int,
    val mediaType: String, // "movie" | "tv"
    val title: String,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val year: String = "",
    val rating: Double? = null,
    val overview: String = "",
    val season: Int? = null,
    val episode: Int? = null,
    val progress: Double? = null,
    val duration: Double? = null,
    /** Addon-native id (e.g. tt… from a catalog); empty for TMDB items. */
    val externalId: String = "",
)

data class Episode(val number: Int, val name: String, val overview: String = "", val runtime: Int? = null)
data class CastEntry(val name: String, val character: String = "", val profilePath: String? = null)

data class DetailInfo(
    val id: Int,
    val mediaType: String,
    val title: String,
    val year: String = "",
    val overview: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val voteAverage: Double? = null,
    val voteCount: Int? = null,
    val runtime: Int? = null,
    val genres: List<String> = emptyList(),
    val imdbId: String? = null,
    val tagline: String = "",
    val seasons: List<Int> = emptyList(),
    val cast: List<CastEntry> = emptyList(),
    val trailerKey: String? = null,
    val logoPath: String? = null,
)

data class SelfHosted(val streamUrl: String, val fileName: String)

// ---- tiny JsonObject helpers -------------------------------------------------
fun JsonObject.s(key: String): String? = (this[key] as? JsonPrimitive)?.content?.takeIf { it != "null" }
fun JsonObject.i(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
fun JsonObject.d(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull
fun JsonObject.o(key: String): JsonObject? = this[key] as? JsonObject
fun JsonObject.a(key: String): JsonArray? = this[key] as? JsonArray
fun JsonElement?.o(): JsonObject? = this as? JsonObject

fun JsonObject.toMediaItem(defaultType: String = ""): MediaItem {
    val mt = s("media_type") ?: defaultType.ifEmpty { if (s("name") != null) "tv" else "movie" }
    return MediaItem(
        id = i("id") ?: 0,
        mediaType = if (mt == "series") "tv" else mt,
        title = s("title") ?: s("name") ?: "",
        posterPath = s("poster_path"),
        backdropPath = s("backdrop_path"),
        year = (s("release_date") ?: s("first_air_date") ?: "").take(4),
        rating = d("vote_average"),
        overview = s("overview") ?: "",
    )
}

class HistreamApi(private val http: CookieHttp, private val store: KeyValueStore) {
    var backend: String
        get() = store.get("backend")?.trimEnd('/') ?: "https://histream.dpdns.org"
        set(v) { store.put("backend", v.trimEnd('/')) }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private suspend fun getJson(url: String): JsonObject {
        val resp = http.get(url, mapOf("Accept" to "application/json"))
        require(resp.status in 200..299) { "HTTP ${resp.status} for $url" }
        return json.parseToJsonElement(resp.text).o() ?: JsonObject(emptyMap())
    }

    suspend fun tmdb(action: String, params: Map<String, String> = emptyMap()): JsonObject {
        val qs = buildString {
            append("action=").append(action)
            for ((k, v) in params) if (v.isNotEmpty()) append('&').append(k).append('=').append(urlEnc(v))
        }
        return getJson("$backend/api/tmdb?$qs")
    }

    suspend fun list(action: String, params: Map<String, String> = emptyMap(), defaultType: String = ""): List<MediaItem> =
        tmdb(action, params).a("results")?.mapNotNull { it.o()?.toMediaItem(defaultType) } ?: emptyList()

    suspend fun trending(type: String = "all") = list("trending", mapOf("type" to type))
    suspend fun popular(type: String, page: Int = 1) = list("popular", mapOf("type" to type, "page" to page.toString()), type)
    suspend fun topRated(type: String, page: Int = 1) = list("top_rated", mapOf("type" to type, "page" to page.toString()), type)
    suspend fun nowPlaying(page: Int = 1) = list("now_playing", mapOf("page" to page.toString()), "movie")
    suspend fun onTheAir(page: Int = 1) = list("on_the_air", mapOf("page" to page.toString()), "tv")
    suspend fun search(query: String, page: Int = 1) = list("search", mapOf("q" to query, "page" to page.toString()))
    suspend fun discover(type: String, genre: String = "", page: Int = 1): List<MediaItem> =
        list(if (type == "movie") "discover_movies" else "discover_tv", mapOf("genre" to genre, "page" to page.toString()), type)
    suspend fun genres(type: String): List<Pair<Int, String>> =
        tmdb("genres", mapOf("type" to type)).a("genres")?.mapNotNull { e ->
            val o = e.o() ?: return@mapNotNull null
            val id = o.i("id") ?: return@mapNotNull null
            id to (o.s("name") ?: "")
        } ?: emptyList()

    suspend fun detail(type: String, id: Int): DetailInfo {
        val o = tmdb(if (type == "movie") "movie_detail" else "tv_detail", mapOf("id" to id.toString()))
        val runtime = o.i("runtime") ?: o.a("episode_run_time")?.firstOrNull()?.jsonPrimitive?.intOrNull
        val cast = o.o("credits")?.a("cast")?.take(20)?.mapNotNull { e ->
            val c = e.o() ?: return@mapNotNull null
            CastEntry(c.s("name") ?: return@mapNotNull null, c.s("character") ?: "", c.s("profile_path"))
        } ?: emptyList()
        val trailer = o.o("videos")?.a("results")?.firstNotNullOfOrNull { e ->
            val v = e.o() ?: return@firstNotNullOfOrNull null
            if (v.s("site") == "YouTube" && v.s("type") == "Trailer") v.s("key") else null
        }
        return DetailInfo(
            id = id, mediaType = type,
            title = o.s("title") ?: o.s("name") ?: "",
            year = (o.s("release_date") ?: o.s("first_air_date") ?: "").take(4),
            overview = o.s("overview") ?: "",
            posterPath = o.s("poster_path"), backdropPath = o.s("backdrop_path"),
            voteAverage = o.d("vote_average"), voteCount = o.i("vote_count"),
            runtime = runtime,
            genres = o.a("genres")?.mapNotNull { it.o()?.s("name") } ?: emptyList(),
            imdbId = o.s("imdb_id") ?: o.o("external_ids")?.s("imdb_id"),
            tagline = o.s("tagline") ?: "",
            seasons = o.a("seasons")?.mapNotNull { it.o()?.i("season_number") }?.filter { it > 0 } ?: emptyList(),
            cast = cast, trailerKey = trailer,
            logoPath = o.o("images")?.a("logos")?.let { logos ->
                (logos.firstOrNull { it.o()?.s("iso_639_1") == "en" } ?: logos.firstOrNull())?.o()?.s("file_path")
            },
        )
    }

    suspend fun season(tvId: Int, season: Int): List<Episode> =
        tmdb("tv_season", mapOf("tvId" to tvId.toString(), "season" to season.toString()))
            .a("episodes")?.mapNotNull { e ->
                val o = e.o() ?: return@mapNotNull null
                Episode(o.i("episode_number") ?: return@mapNotNull null, o.s("name") ?: "", o.s("overview") ?: "", o.i("runtime"))
            } ?: emptyList()

    /** Self-hosted library check (My Server): /api/media/check → direct stream URL. */
    suspend fun checkSelfHosted(title: String, tmdbId: Int, type: String): SelfHosted? {
        val url = "$backend/api/media/check?title=${urlEnc(title)}&tmdbId=$tmdbId&type=$type"
        val resp = http.get(url)
        if (resp.status !in 200..299) return null
        val o = try { json.parseToJsonElement(resp.text).o() } catch (e: Exception) { null } ?: return null
        if (o.s("status") != "ready") return null
        val rel = o.s("streamUrl") ?: return null
        return SelfHosted(if (rel.startsWith("http")) rel else backend + rel, o.s("fileName") ?: title)
    }

    // ---- personal data (guest cookie / account) -------------------------------
    suspend fun history(): List<MediaItem> {
        val resp = http.get("$backend/api/media/history")
        if (resp.status !in 200..299) return emptyList()
        val arr = try { json.parseToJsonElement(resp.text) as? JsonArray } catch (e: Exception) { null } ?: return emptyList()
        return arr.mapNotNull { e ->
            val o = e.o() ?: return@mapNotNull null
            MediaItem(
                id = o.i("tmdbId") ?: return@mapNotNull null,
                mediaType = o.s("mediaType") ?: "movie",
                title = o.s("title") ?: "",
                posterPath = o.s("posterPath"),
                season = o.i("season"), episode = o.i("episode"),
                progress = o.d("progress"), duration = o.d("duration"),
            )
        }
    }

    suspend fun postHistory(item: MediaItem, season: Int? = null, episode: Int? = null) {
        val body = buildJsonObject {
            put("tmdbId", item.id); put("mediaType", item.mediaType); put("title", item.title)
            item.posterPath?.let { put("posterPath", it) }
            (season ?: item.season)?.let { put("season", it) }
            (episode ?: item.episode)?.let { put("episode", it) }
            put("progress", (item.progress ?: 5.0)); put("duration", item.duration ?: 0.0)
        }.toString()
        runCatching { http.post("$backend/api/media/history", body) }
    }

    suspend fun deleteHistory(item: MediaItem) {
        val qs = "tmdbId=${item.id}&mediaType=${item.mediaType}" +
            (item.season?.let { "&season=$it" } ?: "") + (item.episode?.let { "&episode=$it" } ?: "")
        runCatching { http.delete("$backend/api/media/history?$qs") }
    }

    suspend fun watchlist(): List<MediaItem> {
        val resp = http.get("$backend/api/media/watchlist")
        if (resp.status !in 200..299) return emptyList()
        val root = try { json.parseToJsonElement(resp.text) } catch (e: Exception) { null } ?: return emptyList()
        val arr = (root as? JsonArray) ?: (root.o()?.a("entries")) ?: return emptyList()
        return arr.mapNotNull { e ->
            val o = e.o() ?: return@mapNotNull null
            MediaItem(
                id = o.i("tmdbId") ?: return@mapNotNull null,
                mediaType = o.s("mediaType") ?: "movie",
                title = o.s("title") ?: "",
                posterPath = o.s("posterPath"),
                year = o.s("year") ?: "",
            )
        }
    }

    suspend fun setWatchlist(item: MediaItem, remove: Boolean) {
        val body = buildJsonObject {
            put("tmdbId", item.id); put("mediaType", item.mediaType)
            put("title", item.title); item.posterPath?.let { put("posterPath", it) }
            put("year", item.year)
        }.toString()
        runCatching {
            if (remove) http.request("DELETE", "$backend/api/media/watchlist", body = body.encodeToByteArray())
            else http.post("$backend/api/media/watchlist", body)
        }
    }

    suspend fun me(): String? {
        val resp = http.get("$backend/api/auth/me")
        if (resp.status !in 200..299) return null
        val o = try { json.parseToJsonElement(resp.text).o() } catch (e: Exception) { null } ?: return null
        return if (o.s("authenticated") == "true") o.o("user")?.s("username") else null
    }

    /** Returns username on success, throws with server message otherwise. */
    suspend fun login(username: String, password: String, register: Boolean): String {
        val path = if (register) "register" else "login"
        val body = buildJsonObject { put("username", username); put("password", password) }.toString()
        val resp = http.post("$backend/api/auth/$path", body)
        val o = try { json.parseToJsonElement(resp.text).o() } catch (e: Exception) { null }
        if (resp.status !in 200..299) throw IllegalStateException(o?.s("error") ?: "HTTP ${resp.status}")
        return o?.o("user")?.s("username") ?: username
    }
}

fun urlEnc(s: String): String =
    s.encodeToByteArray().joinToString("") { b ->
        val c = b.toInt().toChar()
        if (c.isLetterOrDigit() || c in "-_.~") c.toString() else "%%%02X".format(b.toInt() and 0xFF)
    }
