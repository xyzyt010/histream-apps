package dpdns.histream.nuvio

// Generated from shared-spec/servers.json (source: media-streamer/src/lib/embedServers.js)
data class EmbedServer(
    val key: String, val name: String, val description: String, val quality: String,
    val supportsMovie: Boolean, val supportsTv: Boolean, val kind: String,
    val unreliable: Boolean, val animeOnly: Boolean, val priority: Int,
    val movieUrl: String, val tvUrl: String,
)

val SERVERS: List<EmbedServer> = listOf(
    EmbedServer("videasy", "Videasy", "Episode selector built in", "HD", true, true, "embed", false, false, 1, "https://player.videasy.net/movie/{tmdbId}", "https://player.videasy.net/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("vixsrc", "VixSrc", "Responsive with auto quality", "HD", true, true, "embed", false, false, 2, "https://vixsrc.to/movie/{tmdbId}?autoPlay=true&lang=en", "https://vixsrc.to/tv/{tmdbId}/{season}/{episode}?autoPlay=true&lang=en"),
    EmbedServer("vidfast", "VidFast", "Fast adaptive streaming", "HD", true, true, "embed", false, false, 3, "https://vidfast.pro/movie/{tmdbId}?autoPlay=true", "https://vidfast.pro/tv/{tmdbId}/{season}/{episode}?autoPlay=true"),
    EmbedServer("cinesrc", "CineSrc", "Multi-provider streaming", "HD", true, true, "embed", false, false, 4, "https://cinesrc.st/embed/movie/{tmdbId}", "https://cinesrc.st/embed/tv/{tmdbId}?s={season}&e={episode}"),
    EmbedServer("2embed", "2Embed", "Popular multi-server embed", "HD", true, true, "embed", false, false, 5, "https://www.2embed.cc/embed/{tmdbId}", "https://www.2embed.cc/embedtv/{tmdbId}&s={season}&e={episode}"),
    EmbedServer("vidsrc", "VidSrc", "Reliable multi-source embed", "HD", true, true, "embed", false, false, 6, "https://vidsrc-embed.ru/embed/movie?tmdb={tmdbId}&autoplay=1", "https://vidsrc-embed.ru/embed/tv?tmdb={tmdbId}&season={season}&episode={episode}&autoplay=1"),
    EmbedServer("bingr", "Bingr", "Fast stream with multi-audio & subs", "HD", true, true, "embed", false, false, 7, "https://bingr.one/watch/movie/{tmdbId}", "https://bingr.one/watch/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("vidsrcme", "VidSrc.me", "Widely used embed source", "HD", true, true, "embed", false, false, 50, "https://vidsrcme.ru/embed/movie?tmdb={tmdbId}&autoplay=1", "https://vidsrcme.ru/embed/tv?tmdb={tmdbId}&season={season}&episode={episode}&autoplay=1"),
    EmbedServer("vidsync", "VidSync", "Multi-source with subtitle support", "HD", true, true, "embed", false, false, 50, "https://vidsync.live/embed/movie/{tmdbId}", "https://vidsync.live/embed/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("smashystream", "SmashyStream", "Multi-server aggregator", "HD", true, true, "embed", false, false, 90, "https://player.smashystream.com/playere.php?tmdb={tmdbId}", "https://player.smashystream.com/playere.php?tmdb={tmdbId}&season={season}&episode={episode}"),
    EmbedServer("lordflix", "LordFlix", "Fast streaming, multiple sources", "HD", true, true, "embed", false, false, 91, "https://lordflix.org/movie/{tmdbId}", "https://lordflix.org/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("hexa", "Hexa", "Anti-bot bypass streaming", "HD", true, true, "embed", true, false, 95, "https://hexa.su/watch/movie/{tmdbId}", "https://hexa.su/watch/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("vidlink", "VidLink", "Premium 1080p with subtitles", "1080p", true, true, "embed", true, false, 96, "https://vidlink.pro/movie/{tmdbId}?title=true&poster=true&autoplay=true", "https://vidlink.pro/tv/{tmdbId}/{season}/{episode}?title=true&poster=true&autoplay=true&nextbutton=true"),
    EmbedServer("vidcore", "VidCore", "Modern VidSrc alternative", "HD", true, true, "embed", true, false, 97, "https://www.vidcore.org/embed/movie/{tmdbId}", "https://www.vidcore.org/embed/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("onetouchtv", "OneTouchTV", "Asian drama, anime & selective VOD (multi-server, subtitles)", "HD", true, true, "encdec", true, false, 98, "/api/media/encdec/onetouchtv?type=movie&id={tmdbId}&title={title}&year={year}", "/api/media/encdec/onetouchtv?type=tv&id={tmdbId}&season={season}&episode={episode}&title={title}&year={year}"),
    EmbedServer("nepu", "Nepu", "Multi-server streaming alternative", "HD", true, true, "embed", true, false, 99, "https://nepu.to/movie/{slug}-{year}-{year}-{tmdbId}", "https://nepu.to/show/{slug}-{year}-{year}-{tmdbId}/season/{season}/episode/{episode}"),
    EmbedServer("nineanime", "9Anime", "Anime only", "HD", true, true, "embed", true, true, 100, "https://9anime.org.lv/{slug}-episode-{episode}/", "https://9anime.org.lv/{slug}-episode-{episode}/"),
    EmbedServer("self-hosted", "My Server", "Stream from your own library", "Original", true, true, "self-hosted", false, false, 200, "", ""),
)

fun slugify(title: String): String =
    title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

fun serverUrl(server: EmbedServer, type: String, id: Int, season: Int = 1, episode: Int = 1, title: String = "", year: String = "", backendBase: String = "https://histream.dpdns.org"): String {
    val tpl = if (type == "movie") server.movieUrl else server.tvUrl
    if (tpl.isEmpty()) return ""
    var u = tpl
        .replace("{tmdbId}", id.toString())
        .replace("{season}", season.toString())
        .replace("{episode}", episode.toString())
        .replace("{year}", year)
        .replace("{slug}", slugify(title))
        .replace("{title}", urlEnc(title))
    if (u.startsWith("/")) u = backendBase.trimEnd('/') + u
    return u
}

fun serversFor(type: String): List<EmbedServer> =
    SERVERS.filter { if (type == "movie") it.supportsMovie else it.supportsTv }
