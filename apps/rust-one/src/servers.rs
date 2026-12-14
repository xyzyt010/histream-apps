// Generated from shared-spec/servers.json (source: media-streamer/src/lib/embedServers.js)

pub struct EmbedServer { pub key: &'static str, pub name: &'static str, pub description: &'static str, pub quality: &'static str, pub supports_movie: bool, pub supports_tv: bool, pub kind: &'static str, pub unreliable: bool, pub anime_only: bool, pub priority: i32, pub movie_url: &'static str, pub tv_url: &'static str }

pub static SERVERS: &[EmbedServer] = &[
    EmbedServer { key: "videasy", name: "Videasy", description: "Episode selector built in", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: false, anime_only: false, priority: 1, movie_url: "https://player.videasy.net/movie/{tmdbId}", tv_url: "https://player.videasy.net/tv/{tmdbId}/{season}/{episode}" },
    EmbedServer { key: "vixsrc", name: "VixSrc", description: "Responsive with auto quality", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: false, anime_only: false, priority: 2, movie_url: "https://vixsrc.to/movie/{tmdbId}?autoPlay=true&lang=en", tv_url: "https://vixsrc.to/tv/{tmdbId}/{season}/{episode}?autoPlay=true&lang=en" },
    EmbedServer { key: "vidfast", name: "VidFast", description: "Fast adaptive streaming", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: false, anime_only: false, priority: 3, movie_url: "https://vidfast.pro/movie/{tmdbId}?autoPlay=true", tv_url: "https://vidfast.pro/tv/{tmdbId}/{season}/{episode}?autoPlay=true" },
    EmbedServer { key: "cinesrc", name: "CineSrc", description: "Multi-provider streaming", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: false, anime_only: false, priority: 4, movie_url: "https://cinesrc.st/embed/movie/{tmdbId}", tv_url: "https://cinesrc.st/embed/tv/{tmdbId}?s={season}&e={episode}" },
    EmbedServer { key: "2embed", name: "2Embed", description: "Popular multi-server embed", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: false, anime_only: false, priority: 5, movie_url: "https://www.2embed.cc/embed/{tmdbId}", tv_url: "https://www.2embed.cc/embedtv/{tmdbId}&s={season}&e={episode}" },
    EmbedServer { key: "vidsrc", name: "VidSrc", description: "Reliable multi-source embed", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: false, anime_only: false, priority: 6, movie_url: "https://vidsrc-embed.ru/embed/movie?tmdb={tmdbId}&autoplay=1", tv_url: "https://vidsrc-embed.ru/embed/tv?tmdb={tmdbId}&season={season}&episode={episode}&autoplay=1" },
    EmbedServer { key: "bingr", name: "Bingr", description: "Fast stream with multi-audio & subs", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: false, anime_only: false, priority: 7, movie_url: "https://bingr.one/watch/movie/{tmdbId}", tv_url: "https://bingr.one/watch/tv/{tmdbId}/{season}/{episode}" },
    EmbedServer { key: "vidsrcme", name: "VidSrc.me", description: "Widely used embed source", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: false, anime_only: false, priority: 50, movie_url: "https://vidsrcme.ru/embed/movie?tmdb={tmdbId}&autoplay=1", tv_url: "https://vidsrcme.ru/embed/tv?tmdb={tmdbId}&season={season}&episode={episode}&autoplay=1" },
    EmbedServer { key: "vidsync", name: "VidSync", description: "Multi-source with subtitle support", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: false, anime_only: false, priority: 50, movie_url: "https://vidsync.live/embed/movie/{tmdbId}", tv_url: "https://vidsync.live/embed/tv/{tmdbId}/{season}/{episode}" },
    EmbedServer { key: "smashystream", name: "SmashyStream", description: "Multi-server aggregator", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: false, anime_only: false, priority: 90, movie_url: "https://player.smashystream.com/playere.php?tmdb={tmdbId}", tv_url: "https://player.smashystream.com/playere.php?tmdb={tmdbId}&season={season}&episode={episode}" },
    EmbedServer { key: "lordflix", name: "LordFlix", description: "Fast streaming, multiple sources", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: false, anime_only: false, priority: 91, movie_url: "https://lordflix.org/movie/{tmdbId}", tv_url: "https://lordflix.org/tv/{tmdbId}/{season}/{episode}" },
    EmbedServer { key: "hexa", name: "Hexa", description: "Anti-bot bypass streaming", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: true, anime_only: false, priority: 95, movie_url: "https://hexa.su/watch/movie/{tmdbId}", tv_url: "https://hexa.su/watch/tv/{tmdbId}/{season}/{episode}" },
    EmbedServer { key: "vidlink", name: "VidLink", description: "Premium 1080p with subtitles", quality: "1080p", supports_movie: true, supports_tv: true, kind: "embed", unreliable: true, anime_only: false, priority: 96, movie_url: "https://vidlink.pro/movie/{tmdbId}?title=true&poster=true&autoplay=true", tv_url: "https://vidlink.pro/tv/{tmdbId}/{season}/{episode}?title=true&poster=true&autoplay=true&nextbutton=true" },
    EmbedServer { key: "vidcore", name: "VidCore", description: "Modern VidSrc alternative", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: true, anime_only: false, priority: 97, movie_url: "https://www.vidcore.org/embed/movie/{tmdbId}", tv_url: "https://www.vidcore.org/embed/tv/{tmdbId}/{season}/{episode}" },
    EmbedServer { key: "onetouchtv", name: "OneTouchTV", description: "Asian drama, anime & selective VOD (multi-server, subtitles)", quality: "HD", supports_movie: true, supports_tv: true, kind: "encdec", unreliable: true, anime_only: false, priority: 98, movie_url: "/api/media/encdec/onetouchtv?type=movie&id={tmdbId}&title={title}&year={year}", tv_url: "/api/media/encdec/onetouchtv?type=tv&id={tmdbId}&season={season}&episode={episode}&title={title}&year={year}" },
    EmbedServer { key: "nepu", name: "Nepu", description: "Multi-server streaming alternative", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: true, anime_only: false, priority: 99, movie_url: "https://nepu.to/movie/{slug}-{year}-{year}-{tmdbId}", tv_url: "https://nepu.to/show/{slug}-{year}-{year}-{tmdbId}/season/{season}/episode/{episode}" },
    EmbedServer { key: "nineanime", name: "9Anime", description: "Anime only", quality: "HD", supports_movie: true, supports_tv: true, kind: "embed", unreliable: true, anime_only: true, priority: 100, movie_url: "https://9anime.org.lv/{slug}-episode-{episode}/", tv_url: "https://9anime.org.lv/{slug}-episode-{episode}/" },
    EmbedServer { key: "self-hosted", name: "My Server", description: "Stream from your own library", quality: "Original", supports_movie: true, supports_tv: true, kind: "self-hosted", unreliable: false, anime_only: false, priority: 200, movie_url: "", tv_url: "" },
];


pub fn slugify(title: &str) -> String {
    let mut out = String::new();
    let mut last_dash = true;
    for c in title.to_lowercase().chars() {
        if c.is_ascii_alphanumeric() { out.push(c); last_dash = false; }
        else if !last_dash { out.push('-'); last_dash = true; }
    }
    out.trim_matches('-').to_string()
}

pub fn server_url(s: &EmbedServer, ty: &str, id: i64, season: i32, episode: i32, title: &str, year: &str, backend: &str) -> String {
    let tpl = if ty == "movie" { s.movie_url } else { s.tv_url };
    if tpl.is_empty() { return String::new(); }
    let mut u = tpl.to_string();
    u = u.replace("{tmdbId}", &id.to_string());
    u = u.replace("{season}", &season.to_string());
    u = u.replace("{episode}", &episode.to_string());
    u = u.replace("{year}", year);
    u = u.replace("{slug}", &slugify(title));
    u = u.replace("{title}", &crate::url_enc(title));
    if u.starts_with('/') { u = format!("{}{}", backend.trim_end_matches('/'), u); }
    u
}

pub fn servers_for(ty: &str) -> Vec<&'static EmbedServer> {
    SERVERS.iter().filter(|s| if ty == "movie" { s.supports_movie } else { s.supports_tv }).collect()
}
pub fn server_by_key(key: &str) -> &'static EmbedServer {
    SERVERS.iter().find(|s| s.key == key).unwrap_or(&SERVERS[0])
}
