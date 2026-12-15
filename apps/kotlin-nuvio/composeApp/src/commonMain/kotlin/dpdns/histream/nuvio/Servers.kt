package dpdns.histream.nuvio

// Generated from shared-spec/servers.json (Simplex, 43 servers). Regenerate with scripts/gen_servers_kt.py
data class EmbedServer(
    val key: String, val name: String, val description: String, val quality: String, val languages: String,
    val supportsMovie: Boolean, val supportsTv: Boolean, val kind: String,
    val probeable: Boolean, val unreliable: Boolean, val anime: Boolean, val animeOnly: Boolean,
    val encdecKey: String?, val priority: Int, val movieUrl: String, val tvUrl: String,
)

const val SIMPLEX_BACKEND = "https://simplex.yellod.dpdns.org"
const val IFRAME_ALLOW = "autoplay; fullscreen *; picture-in-picture *; encrypted-media *; clipboard-write *"

val SERVERS: List<EmbedServer> = listOf(
    EmbedServer("vidy", "Vidy", "Clean player with autoplay", "HD", "", true, true, "embed", true, false, false, false, null, 1, "https://www.vidy.st/movie/{tmdbId}?autoplay=true", "https://www.vidy.st/tv/{tmdbId}/{season}/{episode}?autoplay=true"),
    EmbedServer("vidlove", "VidLove", "Auto-failover player with styled subs", "HD", "", true, true, "embed", true, false, false, false, null, 2, "https://player.vidlove.cc/embed/movie/{tmdbId}", "https://player.vidlove.cc/embed/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("vidrift", "VidRift", "Adaptive HLS with subs & auto-next", "HD", "", true, true, "embed", true, false, false, false, null, 3, "https://embed.vidrift.net/embed/movie/{tmdbId}", "https://embed.vidrift.net/embed/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("vidstuck", "VidStuck", "Fast embed player", "HD", "", true, true, "embed", true, false, false, false, null, 4, "https://vidstuck.xyz/embed/movie/{tmdbId}", "https://vidstuck.xyz/embed/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("vidbolt", "VidBolt", "Fast embed player", "HD", "", true, true, "embed", true, false, false, false, null, 5, "https://vidbolt.xyz/embed/movie/{tmdbId}", "https://vidbolt.xyz/embed/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("cinezo", "Cinezo", "Multi-source player", "HD", "", true, true, "embed", true, false, false, false, null, 6, "https://player.cinezo.live/embed/movie/{tmdbId}", "https://player.cinezo.live/embed/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("vixsrc", "VixSrc", "Responsive with auto quality", "HD", "", true, true, "embed", true, false, false, false, null, 7, "https://vixsrc.to/movie/{tmdbId}?autoPlay=true&lang=en", "https://vixsrc.to/tv/{tmdbId}/{season}/{episode}?autoPlay=true&lang=en"),
    EmbedServer("vidfast", "VidFast", "Fast adaptive streaming", "HD", "", true, true, "embed", true, false, false, false, null, 8, "https://vidfast.pro/movie/{tmdbId}?autoPlay=true", "https://vidfast.pro/tv/{tmdbId}/{season}/{episode}?autoPlay=true"),
    EmbedServer("screenscape", "Screenscape", "Multi-server embed with subtitles", "HD", "", true, true, "embed", true, false, false, false, null, 9, "https://screenscape.me/embed?tmdb={tmdbId}&type=movie", "https://screenscape.me/embed?tmdb={tmdbId}&type=tv&s={season}&e={episode}"),
    EmbedServer("cinesrc", "CineSrc", "Multi-provider streaming", "HD", "", true, true, "embed", true, false, false, false, null, 10, "https://cinesrc.st/embed/movie/{tmdbId}", "https://cinesrc.st/embed/tv/{tmdbId}?s={season}&e={episode}"),
    EmbedServer("2embed", "2Embed", "Popular multi-server embed", "HD", "", true, true, "embed", true, false, false, false, null, 11, "https://www.2embed.cc/embed/{tmdbId}", "https://www.2embed.cc/embedtv/{tmdbId}&s={season}&e={episode}"),
    EmbedServer("vidsrc", "VidSrc", "Reliable multi-source embed", "HD", "", true, true, "embed", true, false, false, false, null, 12, "https://vidsrc-embed.ru/embed/movie?tmdb={tmdbId}&autoplay=1", "https://vidsrc-embed.ru/embed/tv?tmdb={tmdbId}&season={season}&episode={episode}&autoplay=1"),
    EmbedServer("videasy", "Videasy", "Episode selector built in", "HD", "", true, true, "embed", true, false, false, false, null, 13, "https://player.videasy.net/movie/{tmdbId}", "https://player.videasy.net/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("bingr", "Bingr", "Fast stream with multi-audio & subs", "HD", "", true, true, "embed", true, false, false, false, null, 14, "https://bingr.one/watch/movie/{tmdbId}", "https://bingr.one/watch/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("filmu", "FilmU", "Fast multi-server stream up to 4K", "HD", "", true, true, "embed", true, false, false, false, null, 15, "https://embed.filmu.in/embed/movie/{tmdbId}", "https://embed.filmu.in/embed/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("vidnest", "VidNest", "Seamless player with smart progress", "HD", "", true, true, "embed", true, false, false, false, null, 16, "https://vidnest.fun/movie/{tmdbId}", "https://vidnest.fun/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("vidking", "VidKing", "Customizable player with subtitle controls", "HD", "", true, true, "embed", true, false, false, false, null, 17, "https://www.vidking.net/embed/movie/{tmdbId}", "https://www.vidking.net/embed/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("vidup", "VidUP", "High-performance embedding engine", "HD", "", true, true, "embed", true, false, false, false, null, 18, "https://vidup.to/movie/{tmdbId}?autoPlay=true", "https://vidup.to/tv/{tmdbId}/{season}/{episode}?autoPlay=true"),
    EmbedServer("peachify", "Peachify", "Fast multi-source playback", "HD", "", true, true, "embed", true, false, false, false, null, 19, "https://peachify.pro/embed/movie/{tmdbId}", "https://peachify.pro/embed/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("111movies", "111Movies", "Video streaming API with minimal ads", "HD", "", true, true, "embed", true, false, false, false, null, 20, "https://111movies.net/movie/{tmdbId}", "https://111movies.net/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("home-server", "My Server 2", "Stream from the home library", "Original", "EN", true, true, "embed", false, false, false, false, null, 35, "https://myserver2.yellod.dpdns.org/embed?title={title}&year={year}&type=movie", "https://myserver2.yellod.dpdns.org/embed?title={title}&year={year}&type=tv&season={season}&episode={episode}"),
    EmbedServer("vidsrcme", "VidSrc.me", "Widely used embed source", "HD", "", true, true, "embed", true, false, false, false, null, 50, "https://vidsrcme.ru/embed/movie?tmdb={tmdbId}&autoplay=1", "https://vidsrcme.ru/embed/tv?tmdb={tmdbId}&season={season}&episode={episode}&autoplay=1"),
    EmbedServer("vidsync", "VidSync", "Multi-source with subtitle support", "HD", "", true, true, "embed", true, false, false, false, null, 50, "https://vidsync.live/embed/movie/{tmdbId}", "https://vidsync.live/embed/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("animeembed", "AnimeEmbed", "Anime player with sub/dub, captions and intro skip", "HD", "Sub · Dub", true, true, "embed", false, false, true, false, null, 50, "/api/anime/embed/animeembed?type=movie&id={tmdbId}&title={title}&year={year}", "/api/anime/embed/animeembed?type=tv&id={tmdbId}&season={season}&episode={episode}&title={title}&year={year}"),
    EmbedServer("anixo", "Anixo", "Multi-server anime with failover and skip markers", "HD", "Sub · Dub", true, true, "embed", false, false, true, false, null, 50, "/api/anime/embed/anixo?type=movie&id={tmdbId}&title={title}&year={year}", "/api/anime/embed/anixo?type=tv&id={tmdbId}&season={season}&episode={episode}&title={title}&year={year}"),
    EmbedServer("xxiku", "XXIKU", "62-server player; anime, movies and TV", "HD", "Sub · Dub", true, true, "embed", false, false, true, false, null, 50, "/api/anime/embed/xxiku?type=movie&id={tmdbId}&title={title}&year={year}", "/api/anime/embed/xxiku?type=tv&id={tmdbId}&season={season}&episode={episode}&title={title}&year={year}"),
    EmbedServer("aniembed", "AniEmbed", "Fast anime embeds with sub/dub and resume", "HD", "Sub · Dub", true, true, "embed", false, false, true, false, null, 50, "/api/anime/embed/aniembed?type=movie&id={tmdbId}&title={title}&year={year}", "/api/anime/embed/aniembed?type=tv&id={tmdbId}&season={season}&episode={episode}&title={title}&year={year}"),
    EmbedServer("vidhawk", "VidHawk", "Edge HLS anime, Flow and Zuri servers", "HD", "Sub · Dub", true, true, "embed", false, false, true, false, null, 50, "/api/anime/embed/vidhawk?type=movie&id={tmdbId}&title={title}&year={year}", "/api/anime/embed/vidhawk?type=tv&id={tmdbId}&season={season}&episode={episode}&title={title}&year={year}"),
    EmbedServer("aniflow", "AniFlow", "Anime plus movies/TV with multi-audio HLS", "HD", "Sub · Dub", true, true, "embed", false, false, true, false, null, 50, "/api/anime/embed/aniflow?type=movie&id={tmdbId}&title={title}&year={year}", "/api/anime/embed/aniflow?type=tv&id={tmdbId}&season={season}&episode={episode}&title={title}&year={year}"),
    EmbedServer("megaplay", "MegaPlay", "AniList/MAL anime player with multi-language subs", "HD", "Sub · Dub", true, true, "embed", false, false, true, false, null, 50, "/api/anime/embed/megaplay?type=movie&id={tmdbId}&title={title}&year={year}", "/api/anime/embed/megaplay?type=tv&id={tmdbId}&season={season}&episode={episode}&title={title}&year={year}"),
    EmbedServer("babastream", "BabaStream", "MAL-keyed anime embeds with sub/dub", "HD", "Sub · Dub", true, true, "embed", false, false, true, false, null, 50, "/api/anime/embed/babastream?type=movie&id={tmdbId}&title={title}&year={year}", "/api/anime/embed/babastream?type=tv&id={tmdbId}&season={season}&episode={episode}&title={title}&year={year}"),
    EmbedServer("animetvplus", "animeTVplus", "Vidstack anime player with live subtitles", "HD", "Sub · Dub", true, true, "embed", false, false, true, false, null, 50, "/api/anime/embed/animetvplus?type=movie&id={tmdbId}&title={title}&year={year}", "/api/anime/embed/animetvplus?type=tv&id={tmdbId}&season={season}&episode={episode}&title={title}&year={year}"),
    EmbedServer("movy", "Movy", "Opens Movy watch page (external site)", "HD", "", true, true, "redirect", false, false, false, false, null, 51, "https://www.movy.sx/movie/{tmdbId}", "https://www.movy.sx/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("popcornmovies", "PopcornMovies", "Opens PopcornMovies watch page (external site)", "HD", "", true, true, "redirect", false, false, false, false, null, 52, "https://popcornmovies.ac/watch/movie/{tmdbId}", "https://popcornmovies.ac/watch/tv/{tmdbId}"),
    EmbedServer("smashystream", "SmashyStream", "Multi-server aggregator", "HD", "", true, true, "embed", true, false, false, false, null, 90, "https://player.smashystream.com/playere.php?tmdb={tmdbId}", "https://player.smashystream.com/playere.php?tmdb={tmdbId}&season={season}&episode={episode}"),
    EmbedServer("lordflix", "LordFlix", "Fast streaming, multiple sources", "HD", "", true, true, "embed", true, false, false, false, null, 91, "https://lordflix.org/movie/{tmdbId}", "https://lordflix.org/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("hexa", "Hexa", "Anti-bot bypass streaming", "HD", "", true, true, "embed", true, true, false, false, null, 95, "https://hexa.su/watch/movie/{tmdbId}", "https://hexa.su/watch/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("vidlink", "VidLink", "Premium 1080p with subtitles", "1080p", "", true, true, "embed", true, true, false, false, null, 96, "https://vidlink.pro/movie/{tmdbId}?title=true&poster=true&autoplay=true", "https://vidlink.pro/tv/{tmdbId}/{season}/{episode}?title=true&poster=true&autoplay=true&nextbutton=true"),
    EmbedServer("vidcore", "VidCore", "Modern VidSrc alternative", "HD", "", true, true, "embed", true, true, false, false, null, 97, "https://www.vidcore.org/embed/movie/{tmdbId}", "https://www.vidcore.org/embed/tv/{tmdbId}/{season}/{episode}"),
    EmbedServer("onetouchtv", "OneTouchTV", "Asian drama, anime & selective VOD (multi-server, subtitles)", "HD", "", true, true, "encdec", false, true, true, false, "onetouchtv", 98, "/api/media/encdec/onetouchtv?type=movie&id={tmdbId}&title={title}&year={year}", "/api/media/encdec/onetouchtv?type=tv&id={tmdbId}&season={season}&episode={episode}&title={title}&year={year}"),
    EmbedServer("nepu", "Nepu", "Multi-server streaming alternative", "HD", "", true, true, "embed", false, true, false, false, null, 99, "https://nepu.to/movie/{slug}-{year}-{year}-{tmdbId}", "https://nepu.to/show/{slug}-{year}-{year}-{tmdbId}/season/{season}/episode/{episode}"),
    EmbedServer("nineanime", "9Anime", "Anime only", "HD", "", true, true, "embed", false, true, true, true, null, 100, "https://9anime.org.lv/{slug}-episode-1/", "https://9anime.org.lv/{slug}-episode-{episode}/"),
    EmbedServer("self-hosted", "My Server", "Stream from your own library", "Original", "", true, true, "self-hosted", false, false, false, false, null, 200, "", ""),
)

fun slugify(title: String): String =
    title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

fun serverUrl(server: EmbedServer, type: String, id: Int, season: Int = 1, episode: Int = 1, title: String = "", year: String = "", backendBase: String = SIMPLEX_BACKEND): String {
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

fun serversFor(type: String, anime: Boolean = false): List<EmbedServer> {
    val base = SERVERS.filter { if (type == "movie") it.supportsMovie else it.supportsTv }
    // Anime-only servers sort first for anime titles, last otherwise; self-hosted stays available.
    return base.sortedBy { s ->
        when {
            s.key == "self-hosted" -> 1000
            anime && s.animeOnly -> 0
            !anime && s.animeOnly -> 900
            anime && s.anime -> 1
            else -> 10 + s.priority
        }
    }
}
