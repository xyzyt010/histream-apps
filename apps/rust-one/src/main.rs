// Histream One — native Slint/Skia desktop+Android app.
// Backend: histream/simplex TMDB proxy (same contract as the web apps).
// Ratings: MDBList aggregator (one call → IMDb/RT/Metacritic/Letterboxd/Trakt/Ebert…).
// Streams: 16 embed servers (dropdown) + Stremio addons (any manifest URL).

mod servers;

use serde_json::{json, Value};
use servers::{server_by_key, server_url, servers_for, EmbedServer, SERVERS};
use slint::{Model as _, ModelRc, VecModel};
use std::collections::HashMap;
use std::io::Read;
use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use std::time::Duration;

slint::include_modules!();

pub fn url_enc(s: &str) -> String {
    let mut out = String::new();
    for b in s.bytes() {
        match b {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => out.push(b as char),
            _ => out.push_str(&format!("%{:02X}", b)),
        }
    }
    out
}

const TMDB_IMG: &str = "https://image.tmdb.org/t/p";
const CINEMETA: &str = "https://v3-cinemeta.strem.io";
fn img_url(path: &str, size: &str) -> String {
    if path.starts_with("http") { path.to_string() } else { format!("{}/{}{}", TMDB_IMG, size, path) }
}

fn config_dir() -> PathBuf {
    #[cfg(target_os = "windows")]
    {
        if let Ok(v) = std::env::var("APPDATA") { return PathBuf::from(v).join("histream-one"); }
    }
    #[cfg(target_os = "macos")]
    {
        if let Ok(h) = std::env::var("HOME") { return PathBuf::from(h).join("Library/Application Support/histream-one"); }
    }
    if let Ok(v) = std::env::var("XDG_CONFIG_HOME") { return PathBuf::from(v).join("histream-one"); }
    if let Ok(h) = std::env::var("HOME") { return PathBuf::from(h).join(".config/histream-one"); }
    std::env::temp_dir().join("histream-one")
}

// ---------------- store ----------------
#[derive(Clone)]
struct Store {
    backend: String,
    mdblist_key: String,
    preferred_server: String,
    addons: Vec<(String, bool)>,
    cookies: HashMap<String, HashMap<String, String>>,
}

impl Store {
    fn load() -> Store {
        let p = config_dir().join("settings.json");
        if let Ok(mut f) = std::fs::File::open(&p) {
            let mut txt = String::new();
            if f.read_to_string(&mut txt).is_ok() {
                if let Ok(v) = serde_json::from_str::<Value>(&txt) {
                    let addons: Vec<(String, bool)> = v["addons"].as_array().map(|a| a.iter().filter_map(|x| {
                        x["url"].as_str().map(|u| (u.to_string(), x["enabled"].as_bool().unwrap_or(true)))
                    }).collect()).unwrap_or_default();
                    let cookies: HashMap<String, HashMap<String, String>> = serde_json::from_value(v["cookies"].clone()).unwrap_or_default();
                    return Store {
                        backend: v["backend"].as_str().unwrap_or("https://histream.dpdns.org").trim_end_matches('/').to_string(),
                        mdblist_key: v["mdblist_key"].as_str().unwrap_or("").to_string(),
                        preferred_server: v["preferred_server"].as_str().unwrap_or("videasy").to_string(),
                        addons: if addons.is_empty() { vec![(format!("{}/manifest.json", CINEMETA), true)] } else { addons },
                        cookies,
                    };
                }
            }
        }
        Store {
            backend: "https://histream.dpdns.org".into(),
            mdblist_key: String::new(),
            preferred_server: "videasy".into(),
            addons: vec![(format!("{}/manifest.json", CINEMETA), true)],
            cookies: HashMap::new(),
        }
    }
    fn save(&self) {
        let dir = config_dir();
        let _ = std::fs::create_dir_all(&dir);
        let v = json!({
            "backend": self.backend,
            "mdblist_key": self.mdblist_key,
            "preferred_server": self.preferred_server,
            "addons": self.addons.iter().map(|(u, e)| json!({"url": u, "enabled": e})).collect::<Vec<_>>(),
            "cookies": self.cookies,
        });
        let _ = std::fs::write(dir.join("settings.json"), serde_json::to_string_pretty(&v).unwrap_or_default());
    }
}

// ---------------- http + api ----------------
struct Api {
    client: reqwest::blocking::Client,
    store: Arc<Mutex<Store>>,
}

impl Api {
    fn backend(&self) -> String { self.store.lock().unwrap().backend.clone() }

    fn request(&self, method: &str, url: &str, body: Option<&str>) -> Result<(u16, String), String> {
        let host = url_host(url);
        let cookie_hdr = {
            let st = self.store.lock().unwrap();
            st.cookies.get(&host).map(|jar| jar.iter().map(|(k, v)| format!("{}={}", k, v)).collect::<Vec<_>>().join("; "))
        };
        let mut req = match method {
            "POST" => self.client.post(url),
            "DELETE" => self.client.delete(url),
            _ => self.client.get(url),
        };
        req = req.header("User-Agent", "HistreamOne/1.0");
        if let Some(c) = cookie_hdr { if !c.is_empty() { req = req.header("Cookie", c); } }
        if let Some(b) = body { req = req.header("Content-Type", "application/json").body(b.to_string()); }
        let resp = req.send().map_err(|e| e.to_string())?;
        let status = resp.status().as_u16();
        // persist cookies
        let mut jar_updates: Vec<(String, String)> = vec![];
        for h in resp.headers().get_all("set-cookie").iter().filter_map(|v| v.to_str().ok()) {
            let pair = h.split(';').next().unwrap_or("");
            if let Some((k, v)) = pair.split_once('=') { jar_updates.push((k.trim().into(), v.trim().into())); }
        }
        let text = resp.text().map_err(|e| e.to_string())?;
        if !jar_updates.is_empty() {
            let mut st = self.store.lock().unwrap();
            let jar = st.cookies.entry(host).or_default();
            for (k, v) in jar_updates { jar.insert(k, v); }
            st.save();
        }
        Ok((status, text))
    }

    fn get_json(&self, url: &str) -> Result<Value, String> {
        let (status, text) = self.request("GET", url, None)?;
        if !(200..300).contains(&status) { return Err(format!("HTTP {} {}", status, url)); }
        serde_json::from_str(&text).map_err(|e| e.to_string())
    }

    fn tmdb(&self, action: &str, params: &[(&str, String)]) -> Result<Value, String> {
        let mut qs = format!("action={}", action);
        for (k, v) in params { if !v.is_empty() { qs.push_str(&format!("&{}={}", k, url_enc(v))); } }
        self.get_json(&format!("{}/api/tmdb?{}", self.backend(), qs))
    }

    fn list(&self, action: &str, params: &[(&str, String)], default_type: &str) -> Vec<RMedia> {
        self.tmdb(action, params).ok()
            .and_then(|v| v["results"].as_array().cloned())
            .map(|arr| arr.iter().filter_map(|x| media_from_tmdb(x, default_type)).collect())
            .unwrap_or_default()
    }

    fn detail(&self, ty: &str, id: i64) -> Result<Detail, String> {
        let action = if ty == "movie" { "movie_detail" } else { "tv_detail" };
        detail_from(&self.tmdb(action, &[("id", id.to_string())])?, ty, id)
    }

    fn season(&self, tv_id: i64, n: i64) -> Vec<Episode> {
        self.tmdb("tv_season", &[("tvId", tv_id.to_string()), ("season", n.to_string())]).ok()
            .and_then(|v| v["episodes"].as_array().cloned())
            .map(|arr| arr.iter().filter_map(|e| {
                Some(Episode {
                    number: e["episode_number"].as_i64()?,
                    name: e["name"].as_str().unwrap_or("").to_string(),
                    overview: e["overview"].as_str().unwrap_or("").to_string(),
                })
            }).collect())
            .unwrap_or_default()
    }

    fn genres(&self, ty: &str) -> Vec<(i64, String)> {
        self.tmdb("genres", &[("type", ty.to_string())]).ok()
            .and_then(|v| v["genres"].as_array().cloned())
            .map(|arr| arr.iter().filter_map(|g| Some((g["id"].as_i64()?, g["name"].as_str()?.to_string()))).collect())
            .unwrap_or_default()
    }

    fn check_self_hosted(&self, title: &str, tmdb_id: i64, ty: &str) -> Option<(String, String)> {
        let url = format!("{}/api/media/check?title={}&tmdbId={}&type={}", self.backend(), url_enc(title), tmdb_id, ty);
        let v = self.get_json(&url).ok()?;
        if v["status"].as_str() != Some("ready") { return None; }
        let rel = v["streamUrl"].as_str()?;
        let full = if rel.starts_with("http") { rel.to_string() } else { format!("{}{}", self.backend(), rel) };
        Some((full, v["fileName"].as_str().unwrap_or(title).to_string()))
    }

    fn history(&self) -> Vec<RMedia> {
        let (s, t) = self.request("GET", &format!("{}/api/media/history", self.backend()), None).unwrap_or((0, String::new()));
        if !(200..300).contains(&s) { return vec![]; }
        serde_json::from_str::<Value>(&t).ok()
            .and_then(|v| v.as_array().cloned())
            .map(|arr| arr.iter().filter_map(|o| Some(RMedia {
                id: o["tmdbId"].as_i64()?,
                media_type: o["mediaType"].as_str().unwrap_or("movie").into(),
                title: o["title"].as_str().unwrap_or("").into(),
                poster: o["posterPath"].as_str().unwrap_or("").into(),
                backdrop: String::new(),
                year: o["year"].as_str().unwrap_or("").into(),
                rating: None,
                overview: String::new(),
                season: o["season"].as_i64(),
                episode: o["episode"].as_i64(),
                progress: o["progress"].as_f64(),
                duration: o["duration"].as_f64(),
                external_id: String::new(),
            })).collect())
            .unwrap_or_default()
    }

    fn post_history(&self, m: &RMedia, season: Option<i64>, episode: Option<i64>) {
        let mut body = json!({
            "tmdbId": m.id, "mediaType": m.media_type, "title": m.title,
            "progress": m.progress.unwrap_or(5.0), "duration": m.duration.unwrap_or(0.0),
        });
        if !m.poster.is_empty() { body["posterPath"] = json!(m.poster); }
        if let Some(s) = season.or(m.season) { body["season"] = json!(s); }
        if let Some(e) = episode.or(m.episode) { body["episode"] = json!(e); }
        let _ = self.request("POST", &format!("{}/api/media/history", self.backend()), Some(&body.to_string()));
    }

    fn delete_history(&self, m: &RMedia) {
        let mut qs = format!("tmdbId={}&mediaType={}", m.id, m.media_type);
        if let Some(s) = m.season { qs.push_str(&format!("&season={}", s)); }
        if let Some(e) = m.episode { qs.push_str(&format!("&episode={}", e)); }
        let _ = self.request("DELETE", &format!("{}/api/media/history?{}", self.backend(), qs), None);
    }

    fn watchlist(&self) -> Vec<RMedia> {
        let (s, t) = self.request("GET", &format!("{}/api/media/watchlist", self.backend()), None).unwrap_or((0, String::new()));
        if !(200..300).contains(&s) { return vec![]; }
        let v: Value = serde_json::from_str(&t).unwrap_or(Value::Null);
        let arr = v.as_array().cloned().or_else(|| v["entries"].as_array().cloned()).unwrap_or_default();
        arr.iter().filter_map(|o| Some(RMedia {
            id: o["tmdbId"].as_i64()?,
            media_type: o["mediaType"].as_str().unwrap_or("movie").into(),
            title: o["title"].as_str().unwrap_or("").into(),
            poster: o["posterPath"].as_str().unwrap_or("").into(),
            backdrop: String::new(),
            year: o["year"].as_str().unwrap_or("").into(),
            rating: None, overview: String::new(), season: None, episode: None,
            progress: None, duration: None, external_id: String::new(),
        })).collect()
    }

    fn set_watchlist(&self, m: &RMedia, remove: bool) {
        let body = json!({"tmdbId": m.id, "mediaType": m.media_type, "title": m.title, "posterPath": m.poster, "year": m.year});
        let verb = if remove { "DELETE" } else { "POST" };
        let _ = self.request(verb, &format!("{}/api/media/watchlist", self.backend()), Some(&body.to_string()));
    }

    fn me(&self) -> Option<String> {
        let (_s, t) = self.request("GET", &format!("{}/api/auth/me", self.backend()), None).ok()?;
        let v: Value = serde_json::from_str(&t).ok()?;
        if v["authenticated"].as_bool() == Some(true) { v["user"]["username"].as_str().map(|s| s.to_string()) } else { None }
    }

    fn login(&self, u: &str, p: &str, register: bool) -> Result<String, String> {
        let path = if register { "register" } else { "login" };
        let body = json!({"username": u, "password": p}).to_string();
        let (s, t) = self.request("POST", &format!("{}/api/auth/{}", self.backend(), path), Some(&body))?;
        let v: Value = serde_json::from_str(&t).unwrap_or(Value::Null);
        if !(200..300).contains(&s) { return Err(v["error"].as_str().unwrap_or("Login failed").to_string()); }
        Ok(v["user"]["username"].as_str().unwrap_or(u).to_string())
    }
}

fn url_host(url: &str) -> String {
    let after = url.split("://").nth(1).unwrap_or(url);
    after.split(['/', ':', '?', '#']).next().unwrap_or("").to_string()
}

// ---------------- models ----------------
#[derive(Clone)]
struct RMedia {
    id: i64, media_type: String, title: String, poster: String, backdrop: String,
    year: String, rating: Option<f64>, overview: String,
    season: Option<i64>, episode: Option<i64>, progress: Option<f64>, duration: Option<f64>,
    external_id: String,
}

fn media_from_tmdb(v: &Value, default_type: &str) -> Option<RMedia> {
    let id = v["id"].as_i64()?;
    let mt = v["media_type"].as_str().map(|s| if s == "series" { "tv" } else { s })
        .unwrap_or(if default_type.is_empty() { if v["name"].as_str().is_some() { "tv" } else { "movie" } } else { default_type });
    Some(RMedia {
        id, media_type: mt.to_string(),
        title: v["title"].as_str().or_else(|| v["name"].as_str()).unwrap_or("").into(),
        poster: v["poster_path"].as_str().unwrap_or("").into(),
        backdrop: v["backdrop_path"].as_str().unwrap_or("").into(),
        year: (v["release_date"].as_str().or_else(|| v["first_air_date"].as_str()).unwrap_or("")).chars().take(4).collect(),
        rating: v["vote_average"].as_f64(),
        overview: v["overview"].as_str().unwrap_or("").into(),
        season: None, episode: None, progress: None, duration: None, external_id: String::new(),
    })
}

#[derive(Clone)]
struct Episode { number: i64, name: String, overview: String }

#[derive(Clone)]
struct Detail {
    id: i64, media_type: String, title: String, year: String, overview: String,
    poster: String, backdrop: String, vote_average: Option<f64>, vote_count: Option<i64>,
    runtime: Option<i64>, genres: Vec<String>, imdb_id: Option<String>, tagline: String,
    seasons: Vec<i64>, cast: Vec<(String, String, String)>, trailer_key: Option<String>, logo_path: Option<String>,
}

fn detail_from(v: &Value, ty: &str, id: i64) -> Result<Detail, String> {
    let runtime = v["runtime"].as_i64().or_else(|| v["episode_run_time"].as_array().and_then(|a| a.first()).and_then(|x| x.as_i64()));
    let cast = v["credits"]["cast"].as_array().map(|arr| arr.iter().take(18).filter_map(|c| {
        Some((c["name"].as_str()?.to_string(), c["character"].as_str().unwrap_or("").into(), c["profile_path"].as_str().unwrap_or("").into()))
    }).collect()).unwrap_or_default();
    let trailer_key = v["videos"]["results"].as_array().and_then(|arr| arr.iter().find_map(|x| {
        if x["site"].as_str() == Some("YouTube") && x["type"].as_str() == Some("Trailer") { x["key"].as_str().map(|s| s.to_string()) } else { None }
    }));
    Ok(Detail {
        id, media_type: ty.to_string(),
        title: v["title"].as_str().or_else(|| v["name"].as_str()).unwrap_or("").into(),
        year: (v["release_date"].as_str().or_else(|| v["first_air_date"].as_str()).unwrap_or("")).chars().take(4).collect(),
        overview: v["overview"].as_str().unwrap_or("").into(),
        poster: v["poster_path"].as_str().unwrap_or("").into(),
        backdrop: v["backdrop_path"].as_str().unwrap_or("").into(),
        vote_average: v["vote_average"].as_f64(), vote_count: v["vote_count"].as_i64(),
        runtime,
        genres: v["genres"].as_array().map(|a| a.iter().filter_map(|g| g["name"].as_str().map(|s| s.to_string())).collect()).unwrap_or_default(),
        imdb_id: v["imdb_id"].as_str().map(|s| s.to_string()).or_else(|| v["external_ids"]["imdb_id"].as_str().map(|s| s.to_string())),
        tagline: v["tagline"].as_str().unwrap_or("").into(),
        seasons: v["seasons"].as_array().map(|a| a.iter().filter_map(|s| s["season_number"].as_i64()).filter(|n| *n > 0).collect()).unwrap_or_default(),
        cast, trailer_key,
        logo_path: v["images"]["logos"].as_array().and_then(|logos| {
            logos.iter().find(|l| l["iso_639_1"].as_str() == Some("en"))
                .or_else(|| logos.first())
                .and_then(|l| l["file_path"].as_str().map(|s| s.to_string()))
        }),
    })
}

// ---------------- addons ----------------
#[derive(Clone)]
struct Manifest {
    name: String, version: String, logo: String,
    resources: Vec<String>, id_prefixes: Vec<String>,
    catalogs: Vec<(String, String, String)>, // type, id, name
}

fn normalize_addon_url(raw: &str) -> String {
    let mut u = raw.trim().trim_end_matches('/').to_string();
    if u.is_empty() { return u; }
    if !u.starts_with("http://") && !u.starts_with("https://") { u = format!("https://{}", u); }
    if !u.ends_with("/manifest.json") { u = format!("{}/manifest.json", u); }
    u
}
fn addon_base(url: &str) -> String { normalize_addon_url(url).trim_end_matches("/manifest.json").to_string() }

fn fetch_manifest(api: &Api, url: &str) -> Result<Manifest, String> {
    let v = api.get_json(&normalize_addon_url(url))?;
    let resources = v["resources"].as_array().map(|a| a.iter().filter_map(|r| {
        r.as_str().map(|s| s.to_string()).or_else(|| r["name"].as_str().map(|s| s.to_string()))
    }).collect()).unwrap_or_default();
    Ok(Manifest {
        name: v["name"].as_str().unwrap_or(url).into(),
        version: v["version"].as_str().unwrap_or("").into(),
        logo: v["logo"].as_str().unwrap_or("").into(),
        resources,
        id_prefixes: v["idPrefixes"].as_array().map(|a| a.iter().filter_map(|x| x.as_str().map(|s| s.to_string())).collect()).unwrap_or_default(),
        catalogs: v["catalogs"].as_array().map(|a| a.iter().filter_map(|c| {
            Some((c["type"].as_str()?.to_string(), c["id"].as_str()?.to_string(), c["name"].as_str().unwrap_or("").into()))
        }).collect()).unwrap_or_default(),
    })
}

fn addon_catalog(api: &Api, base_url: &str, ty: &str, id: &str, extra: &[(&str, String)]) -> Vec<RMedia> {
    let ex: Vec<String> = extra.iter().filter(|(_, v)| !v.is_empty()).map(|(k, v)| format!("{}={}", k, url_enc(v))).collect();
    let path = if ex.is_empty() { format!("{}/catalog/{}/{}.json", addon_base(base_url), ty, id) }
        else { format!("{}/catalog/{}/{}/{}.json", addon_base(base_url), ty, id, ex.join("&")) };
    api.get_json(&path).ok()
        .and_then(|v| v["metas"].as_array().cloned())
        .map(|arr| arr.iter().filter_map(|m| {
            let name = m["name"].as_str()?;
            Some(RMedia {
                id: 0,
                media_type: if m["type"].as_str() == Some("series") { "tv".into() } else { "movie".into() },
                title: name.into(),
                poster: m["poster"].as_str().unwrap_or("").into(),
                backdrop: m["background"].as_str().unwrap_or("").into(),
                year: (m["releaseInfo"].as_str().or_else(|| m["year"].as_str()).unwrap_or("")).chars().take(4).collect(),
                rating: m["imdbRating"].as_str().and_then(|s| s.parse().ok()).or_else(|| m["imdbRating"].as_f64()),
                overview: m["description"].as_str().unwrap_or("").into(),
                season: None, episode: None, progress: None, duration: None,
                external_id: m["id"].as_str().unwrap_or("").into(),
            })
        }).collect())
        .unwrap_or_default()
}

#[derive(Clone)]
struct StreamRust {
    title: String, subtitle: String, quality: String,
    is_direct: bool, is_torrent: bool,
    url: Option<String>, info_hash: Option<String>, external: Option<String>,
    addon: String,
}

fn addon_streams(api: &Api, base_url: &str, ty: &str, id: &str, addon_name: &str) -> Vec<StreamRust> {
    let path = format!("{}/stream/{}/{}.json", addon_base(base_url), ty, id);
    api.get_json(&path).ok()
        .and_then(|v| v["streams"].as_array().cloned())
        .map(|arr| arr.iter().filter_map(|s| {
            let name = s["name"].as_str().unwrap_or("");
            let title = s["title"].as_str().unwrap_or("");
            let url = s["url"].as_str().map(|x| x.to_string());
            let info_hash = s["infoHash"].as_str().map(|x| x.to_string());
            let external = s["externalUrl"].as_str().map(|x| x.to_string());
            let desc = s["description"].as_str().unwrap_or("");
            let mut subtitle = addon_name.to_string();
            if !desc.is_empty() { subtitle.push_str(&format!(" · {}", desc)); }
            if info_hash.is_some() { subtitle.push_str(" · torrent — tap opens magnet"); }
            if external.is_some() { subtitle.push_str(" · external service"); }
            Some(StreamRust {
                title: [name, title].iter().filter(|x| !x.is_empty()).cloned().collect::<Vec<_>>().join("\n"),
                subtitle,
                quality: quality_of(name, title, &url, &info_hash),
                is_direct: url.is_some(),
                is_torrent: info_hash.is_some(),
                url, info_hash, external,
                addon: addon_name.to_string(),
            })
        }).collect())
        .unwrap_or_default()
}

fn quality_of(name: &str, title: &str, url: &Option<String>, info_hash: &Option<String>) -> String {
    let t = format!("{} {}", name, title).to_uppercase();
    for q in ["2160P", "4K", "1440P", "1080P", "720P", "480P", "360P"] {
        if t.contains(q) { return if q == "2160P" { "4K".into() } else { q.to_string() }; }
    }
    if t.contains("WEB-DL") || t.contains("BLURAY") || t.contains("HDR") { return "HD".into(); }
    if url.is_some() { "Stream".into() } else if info_hash.is_some() { "Torrent".into() } else { "HD".into() }
}

fn addon_meta(api: &Api, base_url: &str, ty: &str, id: &str) -> Option<Value> {
    let v = api.get_json(&format!("{}/meta/{}/{}.json", addon_base(base_url), ty, id)).ok()?;
    let m = v["meta"].clone();
    if m.as_object().map(|o| o.is_empty()).unwrap_or(true) { None } else { Some(m) }
}

fn resolve_addon_id(api: &Api, manifest: &Manifest, item: &RMedia, imdb_id: &Option<String>) -> Option<String> {
    if manifest.id_prefixes.iter().any(|p| p == "tmdb:") { return Some(format!("tmdb:{}", item.id)); }
    if let Some(imdb) = imdb_id { if !imdb.is_empty() { return Some(imdb.clone()); } }
    // Cinemeta search by title + year (TV especially lacks imdb_id via TMDB proxy).
    let ty = if item.media_type == "tv" { "series" } else { "movie" };
    let v = api.get_json(&format!("{}/catalog/{}/top/search={}.json", CINEMETA, ty, url_enc(&item.title))).ok()?;
    let metas = v["metas"].as_array()?.clone();
    let hit = metas.iter().find(|m| {
        (m["releaseInfo"].as_str().or_else(|| m["year"].as_str()).unwrap_or("")).chars().take(4).collect::<String>() == item.year
    }).or_else(|| metas.first())?;
    let tt = hit["id"].as_str()?;
    if tt.starts_with("tt") { Some(tt.to_string()) } else { None }
}

// ---------------- MDBList ratings ----------------
#[derive(Clone)]
struct RatingScore { label: String, display: String, votes: String, icon: String, accent: String, url: String }

fn agency_meta(source: &str) -> Option<(&'static str, &'static str, fn(f64) -> String)> {
    Some(match source {
        "imdb" => ("IMDb", "imdb", |v| format!("{:.1}", v)),
        "tmdb" | "themoviedb" => ("TMDB", "tmdb", |v| if v <= 10.0 { format!("{}%", (v * 10.0) as i32) } else { format!("{}%", v as i32) }),
        "rottentomatoes" => ("RT Critics", "rottentomatoes", |v| format!("{}%", v as i32)),
        "rottentomatoes_audience" | "audience_score" => ("RT Audience", "rt-audience", |v| format!("{}%", v as i32)),
        "metacritic" => ("Metacritic", "metacritic", |v| format!("{}", v as i32)),
        "metacritic_audience" => ("MC Audience", "metacritic", |v| format!("{}", v as i32)),
        "letterboxd" => ("Letterboxd", "letterboxd", |v| format!("{:.1}/5", v)),
        "trakt" => ("Trakt", "trakt", |v| format!("{}%", v as i32)),
        "rogerebert" | "ebert" => ("RogerEbert.com", "rogerebert", |v| if v >= 0.5 && v <= 4.0 { format!("{}/4", v as i32) } else { format!("{}%", v as i32) }),
        "mdblist" | "mdb" => ("MDBList", "mdblist", |v| format!("{}%", v as i32)),
        "myanimelist" | "mal" => ("MyAnimeList", "myanimelist", |v| if v <= 10.0 { format!("{:.1}", v) } else { format!("{}", v as i32) }),
        "simkl" => ("SIMKL", "simkl", |v| format!("{}%", v as i32)),
        _ => return None,
    })
}

fn compact_votes(v: f64) -> String {
    if v <= 0.0 { return String::new(); }
    let f = |x: f64, suf: &str| {
        if (x.fract()).abs() < 0.05 { format!("{}{}", x as i64, suf) } else { format!("{:.1}{}", x, suf) }
    };
    if v >= 1e6 { f(v / 1e6, "M") } else if v >= 1e3 { f(v / 1e3, "K") } else { format!("{}", v as i64) }
}

fn parse_ratings_doc(doc: &Value) -> Vec<RatingScore> {
    let mut out: Vec<(usize, RatingScore)> = vec![];
    let mut push = |source: &str, value: Option<f64>, score: Option<f64>, votes: Option<f64>, url: Option<String>, out: &mut Vec<(usize, RatingScore)>| {
        let v = match value { Some(v) if v != 0.0 => v, _ => return };
        let key = source.to_lowercase();
        let (label, icon, fmt) = agency_meta(&key).unwrap_or((Box::leak(source.to_string().into_boxed_str()) as &str, "", |x: f64| x.to_string())) as (&'static str, &'static str, fn(f64) -> String);
        let order = ["imdb","tmdb","themoviedb","rottentomatoes","rottentomatoes_audience","audience_score","metacritic","metacritic_audience","letterboxd","trakt","rogerebert","ebert","mdblist","mdb","myanimelist","mal","simkl"].iter().position(|x| *x == key).unwrap_or(99);
        let accent = match score { Some(s) if s >= 75.0 => "#6dbb00", Some(s) if s >= 50.0 => "#f5a623", Some(_) => "#e63946", None => "#8b93a7" }.to_string();
        out.push((order, RatingScore {
            label: label.to_string(), display: fmt(v), votes: compact_votes(votes.unwrap_or(0.0)),
            icon: icon.to_string(), accent,
            url: url.filter(|u| u.starts_with("http")).unwrap_or_default(),
        }));
    };
    if let Some(arr) = doc["ratings"].as_array() {
        for r in arr {
            if let Some(src) = r["source"].as_str() {
                push(src, r["value"].as_f64(), r["score"].as_f64(), r["votes"].as_f64(), r["url"].as_str().map(|s| s.to_string()), &mut out);
            }
        }
    } else if let Some(obj) = doc["ratings"].as_object() {
        for (k, v) in obj {
            push(k, v["value"].as_f64().or_else(|| v.as_f64()), v["score"].as_f64(), v["votes"].as_f64(), v["url"].as_str().map(|s| s.to_string()), &mut out);
        }
    }
    if let Some(score) = doc["score"].as_f64() {
        if !out.iter().any(|(_, r)| r.label == "MDBList") {
            push("mdblist", Some(score), Some(score), doc["votes"].as_f64(), Some("https://mdblist.com".into()), &mut out);
        }
    }
    out.sort_by_key(|(o, _)| *o);
    out.into_iter().map(|(_, r)| r).collect()
}

fn fetch_ratings(api: &Api, media_type: &str, tmdb_id: i64, imdb_id: &Option<String>) -> Result<Vec<RatingScore>, String> {
    let kind = if media_type == "tv" { "show" } else { "movie" };
    // 1) Backend proxy first (keyless for users — server holds MDBLIST_API_KEY).
    let qs = match imdb_id {
        Some(im) if !im.is_empty() => format!("type={}&imdb={}", kind, url_enc(im)),
        _ => format!("type={}&tmdb={}", kind, tmdb_id),
    };
    if let Ok((status, text)) = api.request("GET", &format!("{}/api/media/ratings?{}", api.backend(), qs), None) {
        if (200..300).contains(&status) {
            if let Ok(doc) = serde_json::from_str::<Value>(&text) {
                let ratings = parse_ratings_doc(&doc);
                if !ratings.is_empty() { return Ok(ratings); }
            }
        }
    }
    // 2) Direct MDBList with the user's own key (Settings).
    let key = api.store.lock().unwrap().mdblist_key.clone();
    if key.is_empty() { return Err("no-key".into()); }
    let url = match imdb_id {
        Some(im) if !im.is_empty() => format!("https://api.mdblist.com/imdb/{}/{}?apikey={}", kind, im, url_enc(&key)),
        _ => format!("https://api.mdblist.com/tmdb/{}/{}?apikey={}", kind, tmdb_id, url_enc(&key)),
    };
    let (status, text) = api.request("GET", &url, None)?;
    if status == 401 { return Err("MDBList key rejected — check Settings.".into()); }
    if !(200..300).contains(&status) { return Err(format!("MDBList HTTP {}", status)); }
    let doc: Value = serde_json::from_str(&text).map_err(|e| e.to_string())?;
    Ok(parse_ratings_doc(&doc))
}

// ---------------- images ----------------
#[derive(Clone)]
struct PixImg { w: u32, h: u32, buf: Arc<Vec<u8>> }

impl PixImg {
    fn empty() -> Self { PixImg { w: 0, h: 0, buf: Arc::new(Vec::new()) } }
    fn to_slint(&self) -> slint::Image {
        if self.w == 0 || self.h == 0 { return slint::Image::default(); }
        let mut pb = slint::SharedPixelBuffer::<slint::Rgba8Pixel>::new(self.w, self.h);
        pb.make_mut_bytes().copy_from_slice(&self.buf);
        slint::Image::from_rgba8(pb)
    }
}

fn decode_bytes(bytes: &[u8]) -> Option<PixImg> {
    let img = image::load_from_memory(bytes).ok()?;
    let rgba = img.to_rgba8();
    let (w, h) = rgba.dimensions();
    Some(PixImg { w, h, buf: Arc::new(rgba.into_raw()) })
}

struct ImageCache {
    client: reqwest::blocking::Client,
    cache: Mutex<HashMap<String, PixImg>>,
}

impl ImageCache {
    fn load_pix(&self, url: &str) -> PixImg {
        if url.is_empty() { return PixImg::empty(); }
        if let Some(im) = self.cache.lock().unwrap().get(url) { return im.clone(); }
        let im = self.client.get(url).send().ok()
            .and_then(|r| r.bytes().ok())
            .and_then(|b| decode_bytes(&b))
            .unwrap_or_else(PixImg::empty);
        if im.w > 0 { self.cache.lock().unwrap().insert(url.to_string(), im.clone()); }
        im
    }
    /// UI-thread only (slint::Image is not Send).
    fn load(&self, url: &str) -> slint::Image { self.load_pix(url).to_slint() }
}

fn agency_icons() -> HashMap<String, PixImg> {
    let mut m = HashMap::new();
    let defs: Vec<(&str, &[u8])> = vec![
        ("imdb", include_bytes!("../assets/ratings/imdb.png")),
        ("tmdb", include_bytes!("../assets/ratings/tmdb.png")),
        ("rottentomatoes", include_bytes!("../assets/ratings/rottentomatoes.png")),
        ("rt-audience", include_bytes!("../assets/ratings/rt-audience.png")),
        ("metacritic", include_bytes!("../assets/ratings/metacritic.png")),
        ("letterboxd", include_bytes!("../assets/ratings/letterboxd.png")),
        ("trakt", include_bytes!("../assets/ratings/trakt.png")),
        ("rogerebert", include_bytes!("../assets/ratings/rogerebert.png")),
        ("mdblist", include_bytes!("../assets/ratings/mdblist.png")),
        ("myanimelist", include_bytes!("../assets/ratings/myanimelist.png")),
        ("simkl", include_bytes!("../assets/ratings/simkl.png")),
    ];
    for (name, bytes) in defs {
        if let Some(im) = decode_bytes(bytes) { m.insert(name.to_string(), im); }
    }
    m
}

// ---------------- app state ----------------
struct DetailCache {
    detail: Detail,
    imdb_id: Option<String>,
    self_hosted: Option<(String, String)>,
    streams: Vec<StreamRust>,
    season: i64,
    episode: i64,
}

struct AppInner {
    manifests: HashMap<String, Manifest>,
    detail: Option<DetailCache>,
    hero: Vec<RMedia>,
    hero_images: Vec<PixImg>,
    player: Option<PlayerSess>,
    discover_query: String,
    discover_page: u32,
    discover_type: String,
    genre_ids: Vec<(i64, String)>,
    ratings: Vec<RatingScore>,
}

struct PlayerSess {
    item: RMedia,
    title: String,
    mode: String, // embed | direct
    server_key: String,
    direct_url: String,
    season: i64,
    episode: i64,
}

struct App {
    api: Api,
    images: Arc<ImageCache>,
    icons: HashMap<String, PixImg>,
    inner: Mutex<AppInner>,
}

fn media_key(m: &RMedia) -> String {
    if m.id != 0 { format!("{}:{}", m.media_type, m.id) }
    else if !m.external_id.is_empty() { format!("ext:{}:{}", m.media_type, m.external_id) }
    else { format!("{}:0", m.media_type) }
}

fn to_slint_media(images: &ImageCache, m: &RMedia) -> MediaItem {
    let poster_url = if m.poster.is_empty() { String::new() } else { img_url(&m.poster, "w185") };
    MediaItem {
        key: media_key(m).into(),
        media_type: m.media_type.clone().into(),
        title: m.title.clone().into(),
        year: m.year.clone().into(),
        rating: m.rating.map(|r| format!("{}%", (r * 10.0) as i32)).unwrap_or_default().into(),
        poster: images.load(&poster_url),
        progress: match (m.progress, m.duration) {
            (Some(p), Some(d)) if d > 0.0 => (p / d) as f32,
            _ => 0.0,
        },
        subtitle: {
            let mut s = m.year.clone();
            if let Some(se) = m.season { if !s.is_empty() { s.push_str(" · "); } s.push_str(&format!("S{} E{}", se, m.episode.unwrap_or(1))); }
            s.into()
        },
    }
}

fn open_external(url: &str) {
    #[cfg(target_os = "windows")]
    { let _ = std::process::Command::new("cmd").args(["/C", "start", "", url]).spawn(); }
    #[cfg(target_os = "macos")]
    { let _ = std::process::Command::new("open").arg(url).spawn(); }
    #[cfg(not(any(target_os = "windows", target_os = "macos")))]
    { let _ = std::process::Command::new("xdg-open").arg(url).spawn(); }
}

fn async_ui<T, W, F>(weak_update: W, work: F)
where
    T: Send + 'static,
    W: FnOnce(T) + Send + 'static,
    F: FnOnce() -> T + Send + 'static,
{
    std::thread::spawn(move || {
        let result = work();
        let _ = slint::invoke_from_event_loop(move || weak_update(result));
    });
}

fn run_app() -> Result<(), Box<dyn std::error::Error>> {
    #[cfg(not(target_os = "android"))]
    if std::env::var_os("SLINT_BACKEND").is_none() {
        std::env::set_var("SLINT_BACKEND", "winit");
    }
    let store = Arc::new(Mutex::new(Store::load()));
    let client = reqwest::blocking::Client::builder().timeout(Duration::from_secs(30)).build()?;
    let api = Api { client: client.clone(), store: store.clone() };
    let app = Arc::new(App {
        api,
        images: Arc::new(ImageCache { client, cache: Mutex::new(HashMap::new()) }),
        icons: agency_icons(),
        inner: Mutex::new(AppInner {
            manifests: HashMap::new(),
            detail: None,
            hero: vec![],
            hero_images: vec![],
            player: None,
            discover_query: String::new(),
            discover_page: 1,
            discover_type: "movie".into(),
            genre_ids: vec![],
            ratings: vec![],
        }),
    });

    let ui = MainWindow::new()?; ui.set_backends(ModelRc::new(VecModel::from(vec![slint::SharedString::from("histream — histream.dpdns.org"), slint::SharedString::from("simplex — simplex.yellod.dpdns.org")])));
    ui.set_selected_backend(if store.lock().unwrap().backend.contains("simplex") { 1 } else { 0 });
    { let st = store.lock().unwrap(); ui.set_preferred_server_text(format!("Preferred server: {} · backend: {}", st.preferred_server, st.backend).into()); }
    {
        let weak = ui.as_weak();
        let app_me = Arc::clone(&app);
        std::thread::spawn(move || {
            let txt = match app_me.api.me() {
                Some(u) => format!("Signed in as {} — Continue Watching + Library sync across histream, simplex and this app.", u),
                None => "Not signed in — this device uses a guest identity.".to_string(),
            };
            let _ = slint::invoke_from_event_loop(move || {
                if let Some(ui) = weak.upgrade() { ui.set_account_text(txt.into()); }
            });
        });
    } update_addons_model(&ui, &app);
    update_mdblist_hint(&ui, &app);

    load_home(&ui, &app);

    // hero auto-advance (8s)
    let ui_weak = ui.as_weak();
    let app_t = app.clone();
    let timer = slint::Timer::default();
    timer.start(slint::TimerMode::Repeated, Duration::from_secs(8), move || {
        let Some(ui) = ui_weak.upgrade() else { return };
        let inner = app_t.inner.lock().unwrap();
        if inner.hero.len() > 1 && ui.get_current_page() == "home" {
            let next = ((ui.get_hero_page() + 1) as usize) % inner.hero.len();
            apply_hero(&ui, &app_t, next);
        }
    });
    std::mem::forget(timer);

    wire_callbacks(&ui, &app);
    ui.run()?;
    Ok(())
}

fn update_mdblist_hint(ui: &MainWindow, app: &Arc<App>) {
    let has = !app.api.store.lock().unwrap().mdblist_key.is_empty();
    ui.set_mdblist_hint_text(if has {
        "Key saved on this device — detail pages show IMDb, TMDB, RT Critics/Audience, Metacritic, Letterboxd, Trakt, RogerEbert.com + more."
    } else {
        "No key yet — detail pages show TMDB + IMDb only. Add a free key above to unlock every agency score."
    }.into());
}

fn update_addons_model(ui: &MainWindow, app: &Arc<App>) {
    let store = app.api.store.lock().unwrap();
    let items: Vec<AddonItem> = store.addons.iter().map(|(url, enabled)| {
        let m = app.inner.lock().unwrap().manifests.get(url).cloned();
        AddonItem {
            name: m.as_ref().map(|x| x.name.clone()).unwrap_or_else(|| url.clone()).into(),
            detail: m.as_ref().map(|x| format!("v{} · {} · {}", x.version, x.resources.join(", "), url)).unwrap_or_else(|| url.clone()).into(),
            url: url.clone().into(),
            enabled: *enabled,
            logo: m.as_ref().and_then(|x| if x.logo.is_empty() { None } else { Some(app.images.load(&x.logo)) }).unwrap_or_default(),
        }
    }).collect();
    ui.set_addons(ModelRc::new(VecModel::from(items)));
}

fn apply_hero(ui: &MainWindow, app: &Arc<App>, idx: usize) {
    let inner = app.inner.lock().unwrap();
    if idx >= inner.hero.len() { return; }
    let m = &inner.hero[idx];
    ui.set_hero_page(idx as i32);
    ui.set_hero_count(inner.hero.len() as i32);
    ui.set_hero_kicker(format!("TRENDING · {}", if m.media_type == "tv" { "SERIES" } else { "MOVIE" }).into());
    ui.set_hero_title(m.title.clone().into());
    ui.set_hero_meta(format!("{}  ·  {}% TMDB", m.year, (m.rating.unwrap_or(0.0) * 10.0) as i32).into());
    ui.set_hero_overview(shorten(&m.overview, 220).into());
    if let Some(img) = inner.hero_images.get(idx) { ui.set_hero_image(img.to_slint()); }
}

fn shorten(s: &str, n: usize) -> String {
    if s.chars().count() <= n { s.to_string() } else { format!("{}…", s.chars().take(n).collect::<String>()) }
}

fn load_home(ui: &MainWindow, app: &Arc<App>) {
    let weak = ui.as_weak();
    let app = Arc::clone(app);
    let app_apply = app.clone();
    ui.set_loading(true);
    async_ui(
        move |data: (Vec<RMedia>, Vec<RMedia>, Vec<(String, String, Vec<RMedia>)>, Vec<PixImg>)| {
            let Some(ui) = weak.upgrade() else { return };
            let (hero, hist, sections_plain, hero_images) = data;
            {
                let mut inner = app_apply.inner.lock().unwrap();
                inner.hero = hero;
                inner.hero_images = hero_images;
            }
            let sections: Vec<SectionData> = sections_plain.into_iter().map(|(t, src, items)| SectionData {
                title: t.into(), source: src.into(),
                items: ModelRc::new(VecModel::from(items.iter().take(16).map(|m| to_slint_media(&app_apply.images, m)).collect::<Vec<_>>())),
            }).collect();
            let cont: Vec<MediaItem> = hist.iter().map(|m| to_slint_media(&app_apply.images, m)).collect();
            ui.set_loading(false);
            ui.set_continue_items(ModelRc::new(VecModel::from(cont)));
            ui.set_home_sections(ModelRc::new(VecModel::from(sections)));
            apply_hero(&ui, &app_apply, 0);
        },
        move || {
            let api = &app.api;
            let trending = api.list("trending", &[("type", "all".into())], "");
            let popular_m = api.list("popular", &[("type", "movie".into()), ("page", "1".into())], "movie");
            let top_tv = api.list("top_rated", &[("type", "tv".into()), ("page", "1".into())], "tv");
            let now_p = api.list("now_playing", &[("page", "1".into())], "movie");
            let on_air = api.list("on_the_air", &[("page", "1".into())], "tv");
            let hist = api.history();
            let hero: Vec<RMedia> = trending.iter().filter(|m| !m.backdrop.is_empty()).take(6).cloned().collect();
            let hero_images: Vec<PixImg> = hero.iter().map(|m| app.images.load_pix(&img_url(&m.backdrop, "w780"))).collect();
            let mut sections_plain: Vec<(String, String, Vec<RMedia>)> = vec![
                ("Trending Now".into(), "TMDB · histream".into(), trending),
                ("Popular Movies".into(), "TMDB".into(), popular_m),
                ("Top Rated Series".into(), "TMDB".into(), top_tv),
                ("Now Playing".into(), "TMDB".into(), now_p),
                ("On The Air".into(), "TMDB".into(), on_air),
            ];
            // Preload poster pixels on this worker thread (UI-thread conversion is then cache hits).
            for (_, _, items) in &sections_plain {
                for m in items.iter().take(16) {
                    if !m.poster.is_empty() { app.images.load_pix(&img_url(&m.poster, "w185")); }
                }
            }
            for m in &hist { if !m.poster.is_empty() { app.images.load_pix(&img_url(&m.poster, "w185")); } }
            // addon catalogs as board rows (first 2 enabled addons)
            let enabled: Vec<String> = app.api.store.lock().unwrap().addons.iter().filter(|(_, e)| *e).map(|(u, _)| u.clone()).collect();
            let mut added = 0;
            for url in &enabled {
                if added >= 2 { break; }
                let manifest = match fetch_manifest(api, url) { Ok(m) => m, Err(_) => continue };
                app.inner.lock().unwrap().manifests.insert(url.clone(), manifest.clone());
                for (ty, cid, cname) in manifest.catalogs.iter().take(2) {
                    let items = addon_catalog(api, url, ty, cid, &[]);
                    if !items.is_empty() && added < 2 {
                        for m in items.iter().take(16) {
                            if !m.poster.is_empty() { app.images.load_pix(&m.poster.clone()); }
                        }
                        sections_plain.push((if cname.is_empty() { "Catalog".into() } else { cname.clone() }, manifest.name.clone(), items));
                        added += 1;
                    }
                }
            }
            (hero, hist, sections_plain, hero_images)
        },
    );
}

fn find_item(app: &Arc<App>, key: &str) -> Option<RMedia> {
    let mut inner = app.inner.lock().unwrap();
    // hero + detail first
    if let Some(m) = inner.hero.iter().find(|m| media_key(m) == key) { return Some(m.clone()); }
    if let Some(dc) = &inner.detail {
        let d = &dc.detail;
        if media_key(&RMedia { id: d.id, media_type: d.media_type.clone(), title: d.title.clone(), poster: d.poster.clone(), backdrop: d.backdrop.clone(), year: d.year.clone(), rating: d.vote_average, overview: d.overview.clone(), season: None, episode: None, progress: None, duration: None, external_id: String::new() }) == key {
            return Some(RMedia { id: d.id, media_type: d.media_type.clone(), title: d.title.clone(), poster: d.poster.clone(), backdrop: d.backdrop.clone(), year: d.year.clone(), rating: d.vote_average, overview: d.overview.clone(), season: Some(dc.season), episode: Some(dc.episode), progress: None, duration: None, external_id: String::new() });
        }
    }
    drop(inner);
    // Library/history/watchlist by key
    for m in app.api.history().iter().chain(app.api.watchlist().iter()) {
        if media_key(m) == key { return Some(m.clone()); }
    }
    None
}

fn open_detail(ui: &MainWindow, app: &Arc<App>, key: &str) {
    let weak = ui.as_weak();
    let app = Arc::clone(app);
    let key = key.to_string();
    ui.set_current_page("detail".into());
    ui.set_detail_title("Loading…".into());
    let app_a = Arc::clone(&app);
    async_ui(
        move |res: Result<Detail, String>| {
            let Some(ui) = weak.upgrade() else { return };
            match res {
                Ok(d) => apply_detail(&ui, &app_a, d),
                Err(e) => { ui.set_has_error(true); ui.set_error_text(format!("Couldn’t load this title: {}", e).into()); }
            }
        },
        move || {
            // resolve key → (type, tmdb id)
            let (ty, id) = parse_key(&app, &key)?;
            app.api.detail(&ty, id)
        },
    );
}

fn parse_key(app: &Arc<App>, key: &str) -> Result<(String, i64), String> {
    if let Some(rest) = key.strip_prefix("ext:") {
        let mut parts = rest.splitn(2, ':');
        let ty = parts.next().unwrap_or("movie").to_string();
        let tt = parts.next().unwrap_or("").to_string();
        let api_ty = if ty == "tv" { "series" } else { "movie" };
        let meta = addon_meta(&app.api, CINEMETA, api_ty, &tt).ok_or("meta not found")?;
        let tmdb_id = meta["moviedb_id"].as_i64().or_else(|| meta["moviedb_id"].as_str().and_then(|s| s.parse().ok())).ok_or("no TMDB id")?;
        Ok((ty, tmdb_id))
    } else {
        let mut parts = key.splitn(2, ':');
        let ty = parts.next().unwrap_or("movie").to_string();
        let id: i64 = parts.next().unwrap_or("0").parse().map_err(|_| "bad key".to_string())?;
        Ok((ty, id))
    }
}

fn apply_detail(ui: &MainWindow, app: &Arc<App>, d: Detail) {
    let ty = d.media_type.clone();
    let first_season = d.seasons.first().copied().unwrap_or(1);
    let self_hosted = app.api.check_self_hosted(&d.title, d.id, &ty);
    let poster_img = app.images.load(&img_url(&d.poster, "w500"));
    let backdrop_img = app.images.load(&img_url(&d.backdrop, "w1280"));
    let cast: Vec<PersonItem> = d.cast.iter().map(|(name, ch, photo)| PersonItem {
        name: name.clone().into(),
        character: ch.clone().into(),
        photo: if photo.is_empty() { slint::Image::default() } else { app.images.load(&img_url(photo, "w185")) },
    }).collect();
    let server_list = servers_for(&ty);
    let pref = app.api.store.lock().unwrap().preferred_server.clone();
    let sel_server = server_list.iter().position(|s| s.key == pref).unwrap_or(0);
    let genres = d.genres.clone();
    ui.set_has_error(false);
    ui.set_detail_title(d.title.clone().into());
    ui.set_detail_kicker(format!("{} · TMDB {}{}", if ty == "tv" { "SERIES" } else { "MOVIE" }, d.id, d.imdb_id.as_ref().map(|i| format!(" · {}", i)).unwrap_or_default()).into());
    let mut meta = String::new();
    if !d.year.is_empty() { meta.push_str(&d.year); }
    if let Some(r) = d.runtime { if r > 0 { if !meta.is_empty() { meta.push_str("  ·  "); } meta.push_str(&fmt_runtime(r)); } }
    if let Some(v) = d.vote_average { if !meta.is_empty() { meta.push_str("  ·  "); } meta.push_str(&format!("{}% TMDB score · {} votes", (v * 10.0) as i32, d.vote_count.unwrap_or(0))); }
    if !genres.is_empty() { if !meta.is_empty() { meta.push_str("  ·  "); } meta.push_str(&genres.join(" · ")); }
    ui.set_detail_meta(meta.into());
    ui.set_detail_overview(d.overview.clone().into());
    ui.set_detail_tagline(d.tagline.clone().into());
    ui.set_detail_poster(poster_img);
    match &d.logo_path {
        Some(p) if !p.is_empty() => { ui.set_detail_logo(app.images.load(&img_url(p, "w500"))); ui.set_has_logo(true); }
        _ => { ui.set_detail_logo(slint::Image::default()); ui.set_has_logo(false); }
    }
    ui.set_detail_backdrop(backdrop_img);
    ui.set_is_tv(ty == "tv");
    ui.set_has_trailer(d.trailer_key.is_some());
    ui.set_server_names(ModelRc::new(VecModel::from(server_list.iter().map(|s| slint::SharedString::from(format!("{}{} · {}", if s.unreliable { "⚠ " } else { "" }, s.name, s.quality))).collect::<Vec<slint::SharedString>>())));
    ui.set_selected_server(sel_server as i32);
    ui.set_season_names(ModelRc::new(VecModel::from(d.seasons.iter().map(|s| slint::SharedString::from(format!("Season {}", s))).collect::<Vec<slint::SharedString>>())));
    ui.set_selected_season(0);
    ui.set_selected_episode(1);
    ui.set_cast(ModelRc::new(VecModel::from(cast)));
    let (sh_text, has_sh) = match &self_hosted {
        Some((_, f)) => (format!("Found in your library: {}", f), true),
        None => (String::new(), false),
    };
    ui.set_selfhosted_text(sh_text.into());
    ui.set_has_selfhosted(has_sh);
    {
        let mut inner = app.inner.lock().unwrap();
        inner.detail = Some(DetailCache { detail: d.clone(), imdb_id: d.imdb_id.clone(), self_hosted, streams: vec![], season: first_season, episode: 1 });
        inner.ratings = vec![];
    }
    update_server_desc(ui, app);
    // watchlist state
    let in_wl = app.api.watchlist().iter().any(|w| w.id == d.id && w.media_type == ty);
    ui.set_in_watchlist(in_wl);
    // post history (detail open = intent to watch)
    let item = RMedia { id: d.id, media_type: ty.clone(), title: d.title.clone(), poster: d.poster.clone(), backdrop: d.backdrop.clone(), year: d.year.clone(), rating: d.vote_average, overview: d.overview.clone(), season: Some(first_season), episode: Some(1), progress: Some(5.0), duration: None, external_id: String::new() };
    app.api.post_history(&item, None, None);
    fetch_episodes_and_streams(ui, app, first_season, 1);
    fetch_ratings_ui(ui, app);
}

fn fmt_runtime(min: i64) -> String {
    if min >= 60 { format!("{}h {}m", min / 60, min % 60) } else { format!("{}m", min) }
}

fn current_detail_snapshot(app: &Arc<App>) -> Option<(Detail, i64, i64)> {
    app.inner.lock().unwrap().detail.as_ref().map(|dc| (dc.detail.clone(), dc.season, dc.episode))
}

fn fetch_episodes_and_streams(ui: &MainWindow, app: &Arc<App>, season: i64, episode: i64) {
    let Some((d, _, _)) = current_detail_snapshot(app) else { return };
    if d.media_type == "tv" {
        let eps = app.api.season(d.id, season);
        let weak = ui.as_weak();
        let overview = eps.iter().find(|e| e.number == episode).map(|e| e.overview.clone()).unwrap_or_default();
        ui.set_episodes(ModelRc::new(VecModel::from(eps.iter().map(|e| EpisodeItem {
            number: e.number as i32,
            label: format!("E{}{}", e.number, if e.name.is_empty() { String::new() } else { format!(" · {}", shorten(&e.name, 30)) }).into(),
        }).collect::<Vec<_>>())));
        ui.set_episode_overview(overview.into());
        let _ = weak;
    }
    fetch_streams(ui, app, season, episode);
}

fn fetch_streams(ui: &MainWindow, app: &Arc<App>, season: i64, episode: i64) {
    let Some((d, _, _)) = current_detail_snapshot(app) else { return };
    ui.set_streams_loading(true);
    ui.set_streams_empty(false);
    let weak = ui.as_weak();
    let app = Arc::clone(app);
    let app_a = Arc::clone(&app);
    async_ui(
        move |streams: Vec<StreamRust>| {
            let Some(ui) = weak.upgrade() else { return };
            {
                let mut inner = app_a.inner.lock().unwrap();
                if let Some(dc) = &mut inner.detail { dc.streams = streams.clone(); dc.season = season; dc.episode = episode; }
            }
            apply_streams_filter(&ui, &app_a);
            ui.set_streams_loading(false);
        },
        move || {
            let api = &app.api;
            let ty = d.media_type.clone();
            let item = RMedia { id: d.id, media_type: ty.clone(), title: d.title.clone(), poster: d.poster.clone(), backdrop: String::new(), year: d.year.clone(), rating: None, overview: String::new(), season: None, episode: None, progress: None, duration: None, external_id: String::new() };
            let enabled: Vec<String> = api.store.lock().unwrap().addons.iter().filter(|(_, e)| *e).map(|(u, _)| u.clone()).collect();
            let mut out = vec![];
            for url in &enabled {
                let manifest = match app.inner.lock().unwrap().manifests.get(url).cloned() {
                    Some(m) => m,
                    None => match fetch_manifest(api, url) { Ok(m) => { app.inner.lock().unwrap().manifests.insert(url.clone(), m.clone()); m }, Err(_) => continue },
                };
                if !manifest.resources.iter().any(|r| r == "stream") { continue; } // Cinemeta: no streams
                let rid = match resolve_addon_id(api, &manifest, &item, &d.imdb_id) { Some(r) => r, None => continue };
                let sid = if ty == "tv" { format!("{}:{}:{}", rid, season, episode) } else { rid };
                out.extend(addon_streams(api, url, if ty == "tv" { "series" } else { "movie" }, &sid, &manifest.name));
            }
            out
        },
    );
}

fn apply_streams_filter(ui: &MainWindow, app: &Arc<App>) {
    let inner = app.inner.lock().unwrap();
    let Some(dc) = &inner.detail else { return };
    let mut names: Vec<String> = vec!["All addons".into()];
    for s in &dc.streams { if !names.contains(&s.addon) { names.push(s.addon.clone()); } }
    let sel = ui.get_selected_filter() as usize;
    let filter_name = names.get(sel).cloned();
    let view: Vec<StreamItem> = dc.streams.iter().filter(|s| {
        sel == 0 || filter_name.as_deref() == Some(s.addon.as_str())
    }).map(|s| StreamItem {
        title: shorten(&s.title, 90).into(),
        subtitle: s.subtitle.clone().into(),
        quality: s.quality.clone().into(),
        is_direct: s.is_direct,
        is_torrent: s.is_torrent,
    }).collect();
    ui.set_stream_filters(ModelRc::new(VecModel::from(names.iter().map(|n| slint::SharedString::from(n.as_str())).collect::<Vec<_>>())));
    ui.set_streams(ModelRc::new(VecModel::from(view)));
    ui.set_streams_empty(dc.streams.is_empty());
}

fn fetch_ratings_ui(ui: &MainWindow, app: &Arc<App>) {
    let Some((d, _, _)) = current_detail_snapshot(app) else { return };
    let api = &app.api;
    let has_key = !api.store.lock().unwrap().mdblist_key.is_empty();
    if !has_key {
        apply_fallback_ratings(ui, app, &d);
        return;
    }
    let weak = ui.as_weak();
    let app = Arc::clone(app);
    let app_a = Arc::clone(&app);
    async_ui(
        move |res: Result<Vec<RatingScore>, String>| {
            let Some(ui) = weak.upgrade() else { return };
            match res {
                Ok(ratings) => {
                    app_a.inner.lock().unwrap().ratings = ratings.clone();
                    apply_ratings(&ui, &app_a, ratings);
                }
                Err(e) => {
                    ui.set_ratings_note(format!("MDBList: {} Add a free key in Addons (Settings) to show every agency score.", e).into());
                    let Some((d2, _, _)) = current_detail_snapshot(&app_a) else { return };
                    apply_fallback_ratings(&ui, &app_a, &d2);
                }
            }
        },
        move || fetch_ratings(&app.api, &d.media_type, d.id, &d.imdb_id),
    );
}

fn apply_fallback_ratings(ui: &MainWindow, app: &Arc<App>, d: &Detail) {
    let mut chips: Vec<RatingScore> = vec![];
    if let Some(v) = d.vote_average {
        chips.push(RatingScore { label: "TMDB".into(), display: format!("{}%", (v * 10.0) as i32), votes: String::new(), icon: "tmdb".into(), accent: "#6dbb00".into(), url: format!("https://www.themoviedb.org/{}/{}", if d.media_type == "tv" { "tv" } else { "movie" }, d.id) });
    }
    if let Some(im) = &d.imdb_id {
        chips.push(RatingScore { label: "IMDb".into(), display: im.clone(), votes: String::new(), icon: "imdb".into(), accent: "#8b93a7".into(), url: format!("https://www.imdb.com/title/{}", im) });
    }
    app.inner.lock().unwrap().ratings = chips.clone();
    apply_ratings(ui, app, chips);
    ui.set_ratings_note("Add a free MDBList key in Addons to also show Rotten Tomatoes, Metacritic, Letterboxd, Trakt & RogerEbert.com scores.".into());
}

fn hex_color(s: &str) -> slint::Color {
    let h = s.trim_start_matches('#');
    let n = u32::from_str_radix(h, 16).unwrap_or(0x8b93a7);
    slint::Color::from_rgb_u8(((n >> 16) & 0xff) as u8, ((n >> 8) & 0xff) as u8, (n & 0xff) as u8)
}

fn apply_ratings(ui: &MainWindow, app: &Arc<App>, ratings: Vec<RatingScore>) {
    let items: Vec<RatingItem> = ratings.iter().map(|r| RatingItem {
        label: r.label.clone().into(),
        display: r.display.clone().into(),
        votes: if r.votes.is_empty() { String::new() } else { format!("{} votes", r.votes) }.into(),
        icon: app.icons.get(&r.icon).map(|p| p.to_slint()).unwrap_or_default(),
        has_icon: app.icons.contains_key(&r.icon),
        accent: hex_color(&r.accent),
        url: r.url.clone().into(),
    }).collect();
    ui.set_ratings(ModelRc::new(VecModel::from(items)));
}

fn update_server_desc(ui: &MainWindow, app: &Arc<App>) {
    let Some((d, _, _)) = current_detail_snapshot(app) else { return };
    let list = servers_for(&d.media_type);
    let idx = ui.get_selected_server().max(0) as usize;
    if let Some(s) = list.get(idx) {
        ui.set_server_desc(format!("Server: {} · {} · {} — switch anytime inside the player", s.name, s.quality, s.description).into());
        ui.set_server_play_label(format!("▶ Play · {}", s.name).into());
    }
}

fn selected_server(app: &Arc<App>, ui: &MainWindow, d: &Detail) -> &'static EmbedServer {
    let list = servers_for(&d.media_type);
    let idx = ui.get_selected_server().max(0) as usize;
    list.get(idx).copied().unwrap_or_else(|| server_by_key("videasy"))
}

fn open_player(ui: &MainWindow, app: &Arc<App>, session: PlayerSess) {
    let server = server_by_key(&session.server_key);
    let url = if session.mode == "direct" { session.direct_url.clone() } else {
        server_url(server, &session.item.media_type, session.item.id, session.season as i32, session.episode as i32, &session.item.title, &session.item.year, &app.api.backend())
    };
    let names: Vec<slint::SharedString> = servers_for(&session.item.media_type).iter().filter(|s| s.key != "self-hosted")
        .map(|s| slint::SharedString::from(format!("{} · {}", s.name, s.quality))).collect();
    let sel = servers_for(&session.item.media_type).iter().filter(|s| s.key != "self-hosted").position(|s| s.key == session.server_key).unwrap_or(0);
    ui.set_player_title(session.title.clone().into());
    ui.set_player_meta(if session.mode == "direct" { "Direct Play".into() } else { format!("Server · {} · {}", server.name, if session.item.media_type == "tv" { format!("S{} E{}", session.season, session.episode) } else { String::new() }) }.into());
    ui.set_player_is_direct(session.mode == "direct");
    ui.set_player_server_names(ModelRc::new(VecModel::from(names)));
    ui.set_selected_player_server(sel as i32);
    if !session.item.backdrop.is_empty() {
        ui.set_player_backdrop(app.images.load(&img_url(&session.item.backdrop, "w780")));
    }
    ui.set_player_note(if session.mode == "direct" {
        format!("Direct stream from your addon/library:\n{}", shorten(&url, 140))
    } else {
        format!("Playing via {} — the embed player (same server page as histream web) opens in your browser. Switch servers any time; fullscreen works there.", server.name)
    }.into());
    app.api.post_history(&session.item, Some(session.season), Some(session.episode));
    app.inner.lock().unwrap().player = Some(session);
    ui.set_current_page("player".into());
}

fn play_hero_current(ui: &MainWindow, app: &Arc<App>, direct: bool) {
    let idx = ui.get_hero_page().max(0) as usize;
    let item = { let inner = app.inner.lock().unwrap(); inner.hero.get(idx).cloned() };
    let Some(item) = item else { return };
    if direct {
        open_detail(ui, app, &media_key(&item));
    } else {
        let pref = app.api.store.lock().unwrap().preferred_server.clone();
        let srv = if pref == "self-hosted" { "videasy" } else { pref.as_str() };
        open_player(ui, app, PlayerSess {
            item: item.clone(), title: item.title.clone(), mode: "embed".into(),
            server_key: srv.into(), direct_url: String::new(),
            season: item.season.unwrap_or(1), episode: item.episode.unwrap_or(1),
        });
    }
}

fn load_discover(ui: &MainWindow, app: &Arc<App>, append: bool) {
    let (query, ty, genre_id, page) = {
        let inner = app.inner.lock().unwrap();
        let gid = if ui.get_selected_genre() >= 0 {
            inner.genre_ids.get(ui.get_selected_genre() as usize).map(|(id, _)| *id).unwrap_or(0)
        } else { 0 };
        (inner.discover_query.clone(), inner.discover_type.clone(), gid, inner.discover_page)
    };
    let weak = ui.as_weak();
    let app = Arc::clone(app);
    let app_a = Arc::clone(&app);
    async_ui(
        move |items: Vec<RMedia>| {
            let Some(ui) = weak.upgrade() else { return };
            let slint_items: Vec<MediaItem> = items.iter().map(|m| to_slint_media(&app_a.images, m)).collect();
            let cur: Vec<MediaItem> = if append {
                let mut c: Vec<MediaItem> = ui.get_discover_items().iter().collect();
                c.extend(slint_items);
                c
            } else { slint_items };
            ui.set_discover_items(ModelRc::new(VecModel::from(cur.clone())));
            let rows: Vec<SectionData> = cur.chunks(6).map(|c| SectionData {
                title: "".into(), source: "".into(),
                items: ModelRc::new(VecModel::from(c.to_vec())),
            }).collect();
            ui.set_discover_rows(ModelRc::new(VecModel::from(rows)));
        },
        move || {
            if !query.trim().is_empty() {
                let p = if append { page + 1 } else { 1 };
                app.inner.lock().unwrap().discover_page = p;
                app.api.list("search", &[("q", query.trim().into()), ("page", p.to_string())], "")
                    .into_iter().filter(|m| m.media_type == ty).collect()
            } else {
                let genre = if genre_id != 0 { genre_id.to_string() } else { String::new() };
                app.api.list(if ty == "movie" { "discover_movies" } else { "discover_tv" }, &[("genre", genre), ("page", "1".into())], &ty)
            }
        },
    );
}

fn load_library(ui: &MainWindow, app: &Arc<App>) {
    let weak = ui.as_weak();
    let app = Arc::clone(app);
    let app_a = Arc::clone(&app);
    async_ui(
        move |(hist, wl): (Vec<RMedia>, Vec<RMedia>)| {
            let Some(ui) = weak.upgrade() else { return };
            let to_lib = |m: &RMedia, with_progress: bool| LibItem {
                key: media_key(m).into(),
                media_type: m.media_type.clone().into(),
                title: m.title.clone().into(),
                subtitle: {
                    let mut s = String::new();
                    if m.media_type == "tv" { s.push_str("Series"); } else { s.push_str("Movie"); }
                    if !m.year.is_empty() { s.push_str(&format!(" · {}", m.year)); }
                    if let Some(se) = m.season { s.push_str(&format!(" · S{} E{}", se, m.episode.unwrap_or(1))); }
                    if with_progress {
                        if let (Some(p), Some(d)) = (m.progress, m.duration) {
                            let left = d - p;
                            if left > 0.0 { s.push_str(&format!(" · {} left", fmt_left(left))); }
                        }
                    }
                    s.into()
                },
                poster: if m.poster.is_empty() { slint::Image::default() } else { app_a.images.load(&img_url(&m.poster, "w185")) },
                progress: match (m.progress, m.duration) { (Some(p), Some(d)) if d > 0.0 => (p / d) as f32, _ => 0.0 },
                has_progress: with_progress && m.duration.unwrap_or(0.0) > 0.0,
                season: m.season.unwrap_or(1) as i32,
                episode: m.episode.unwrap_or(1) as i32,
            };
            ui.set_history_items(ModelRc::new(VecModel::from(hist.iter().map(|m| to_lib(m, true)).collect::<Vec<_>>())));
            ui.set_watchlist_items(ModelRc::new(VecModel::from(wl.iter().map(|m| to_lib(m, false)).collect::<Vec<_>>())));
        },
        move || (app.api.history(), app.api.watchlist()),
    );
}

fn fmt_left(sec: f64) -> String {
    let s = sec as i64;
    if s > 3600 { format!("{}h {}m", s / 3600, (s % 3600) / 60) } else { format!("{}m", s / 60) }
}

fn wire_callbacks(ui: &MainWindow, app: &Arc<App>) {
    let app_c = Arc::clone(app);
    let ui_w = ui.as_weak();
    ui.on_nav(move |page| {
        let Some(ui) = ui_w.upgrade() else { return };
        ui.set_current_page(page.clone());
        match page.as_str() {
            "home" => load_home(&ui, &app_c),
            "discover" => {
                // (re)load genres + items for current type
                let ty = if ui.get_type_movie() { "movie" } else { "tv" }.to_string();
                app_c.inner.lock().unwrap().discover_type = ty.clone();
                let weak2 = ui.as_weak();
                let app2 = app_c.clone();
                std::thread::spawn(move || {
                    let gs = app2.api.genres(&ty);
                    let _ = slint::invoke_from_event_loop(move || {
                        let Some(ui) = weak2.upgrade() else { return };
                        app2.inner.lock().unwrap().genre_ids = gs.clone();
                        ui.set_genres(ModelRc::new(VecModel::from(gs.iter().map(|(_, n)| slint::SharedString::from(n.as_str())).collect::<Vec<_>>())));
                        ui.set_selected_genre(-1);
                        load_discover(&ui, &app2, false);
                    });
                });
            }
            "library" => load_library(&ui, &app_c),
            "settings" => {
                ui.set_selected_backend(if app_c.api.backend().contains("simplex") { 1 } else { 0 });
                ui.set_preferred_server_text(format!("Preferred server: {} · backend: {}", app_c.api.store.lock().unwrap().preferred_server, app_c.api.backend()).into());
                update_addons_model(&ui, &app_c);
                update_mdblist_hint(&ui, &app_c);
            }
            _ => {}
        }
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_hero_play(move || { if let Some(ui) = ui_w.upgrade() { play_hero_current(&ui, &app_c, false); } });
    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_hero_details(move || {
        if let Some(ui) = ui_w.upgrade() {
            let idx = ui.get_hero_page().max(0) as usize;
            let item = app_c.inner.lock().unwrap().hero.get(idx).cloned();
            if let Some(m) = item { open_detail(&ui, &app_c, &media_key(&m)); }
        }
    });
    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_hero_dot(move |i| { if let Some(ui) = ui_w.upgrade() { apply_hero(&ui, &app_c, i.max(0) as usize); } });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_item_clicked(move |key| { if let Some(ui) = ui_w.upgrade() { open_detail(&ui, &app_c, &key); } });
    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_item_play(move |key| {
        if let Some(ui) = ui_w.upgrade() {
            if let Some(item) = find_item(&app_c, &key) {
                let pref = app_c.api.store.lock().unwrap().preferred_server.clone();
                let srv = if pref == "self-hosted" { "videasy" } else { pref.as_str() };
                open_player(&ui, &app_c, PlayerSess {
                    item: item.clone(), title: item.title.clone(), mode: "embed".into(), server_key: srv.into(),
                    direct_url: String::new(), season: item.season.unwrap_or(1), episode: item.episode.unwrap_or(1),
                });
            } else {
                open_detail(&ui, &app_c, &key);
            }
        }
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_detail_play(move || {
        let Some(ui) = ui_w.upgrade() else { return };
        let Some((d, season, episode)) = current_detail_snapshot(&app_c) else { return };
        let server = selected_server(&app_c, &ui, &d);
        app_c.api.store.lock().unwrap().preferred_server = server.key.to_string();
        app_c.api.store.lock().unwrap().save();
        let item = RMedia { id: d.id, media_type: d.media_type.clone(), title: d.title.clone(), poster: d.poster.clone(), backdrop: d.backdrop.clone(), year: d.year.clone(), rating: d.vote_average, overview: d.overview.clone(), season: Some(season), episode: Some(episode), progress: None, duration: None, external_id: String::new() };
        if server.key == "self-hosted" {
            let sh = app_c.inner.lock().unwrap().detail.as_ref().and_then(|dc| dc.self_hosted.clone());
            if let Some((url, fname)) = sh {
                open_player(&ui, &app_c, PlayerSess { item, title: fname.clone(), mode: "direct".into(), server_key: "self-hosted".into(), direct_url: url, season, episode });
                return;
            }
        }
        open_player(&ui, &app_c, PlayerSess { item: item.clone(), title: item.title.clone(), mode: "embed".into(), server_key: server.key.into(), direct_url: String::new(), season, episode });
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_detail_trailer(move || {
        if let Some(dc) = app_c.inner.lock().unwrap().detail.as_ref() {
            if let Some(k) = &dc.detail.trailer_key { open_external(&format!("https://www.youtube.com/watch?v={}", k)); }
        }
        let _ = ui_w;
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_detail_watchlist(move || {
        let Some(ui) = ui_w.upgrade() else { return };
        let Some((d, s, e)) = current_detail_snapshot(&app_c) else { return };
        let item = RMedia { id: d.id, media_type: d.media_type.clone(), title: d.title.clone(), poster: d.poster.clone(), backdrop: String::new(), year: d.year.clone(), rating: None, overview: String::new(), season: Some(s), episode: Some(e), progress: None, duration: None, external_id: String::new() };
        let remove = ui.get_in_watchlist();
        app_c.api.set_watchlist(&item, remove);
        ui.set_in_watchlist(!remove);
        ui.set_status_text(if remove { "Removed from Library".into() } else { "Saved to Library".into() });
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_server_changed(move |idx| {
        let Some(ui) = ui_w.upgrade() else { return };
        ui.set_selected_server(idx);
        update_server_desc(&ui, &app_c);
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_season_changed(move |idx| {
        let Some(ui) = ui_w.upgrade() else { return };
        let Some((d, _, _)) = current_detail_snapshot(&app_c) else { return };
        let season = d.seasons.get(idx.max(0) as usize).copied().unwrap_or(1);
        ui.set_selected_episode(1);
        fetch_episodes_and_streams(&ui, &app_c, season, 1);
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_episode_clicked(move |ep| {
        let Some(ui) = ui_w.upgrade() else { return };
        ui.set_selected_episode(ep);
        let Some((_, season, _)) = current_detail_snapshot(&app_c) else { return };
        fetch_episodes_and_streams(&ui, &app_c, season, ep as i64);
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_stream_clicked(move |idx| {
        let Some(ui) = ui_w.upgrade() else { return };
        let (stream, d, season, episode) = {
            let inner = app_c.inner.lock().unwrap();
            let Some(dc) = &inner.detail else { return };
            // map view index → underlying stream via current filter
            let sel = ui.get_selected_filter() as usize;
            let mut names: Vec<String> = vec!["All addons".into()];
            for s in &dc.streams { if !names.contains(&s.addon) { names.push(s.addon.clone()); } }
            let filter_name = names.get(sel).cloned();
            let view: Vec<StreamRust> = dc.streams.iter().filter(|s| sel == 0 || filter_name.as_deref() == Some(s.addon.as_str())).cloned().collect();
            let Some(st) = view.get(idx.max(0) as usize).cloned() else { return };
            (st, dc.detail.clone(), dc.season, dc.episode)
        };
        let item = RMedia { id: d.id, media_type: d.media_type.clone(), title: d.title.clone(), poster: d.poster.clone(), backdrop: d.backdrop.clone(), year: d.year.clone(), rating: d.vote_average, overview: d.overview.clone(), season: Some(season), episode: Some(episode), progress: None, duration: None, external_id: String::new() };
        if let Some(u) = &stream.url {
            open_player(&ui, &app_c, PlayerSess { item, title: stream.title.clone(), mode: "direct".into(), server_key: String::new(), direct_url: u.clone(), season, episode });
        } else if let Some(h) = &stream.info_hash {
            open_external(&format!("magnet:?xt=urn:btih:{}", h));
        } else if let Some(e) = &stream.external {
            open_external(e);
        }
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_filter_changed(move |idx| {
        let Some(ui) = ui_w.upgrade() else { return };
        ui.set_selected_filter(idx);
        apply_streams_filter(&ui, &app_c);
    });

    let app_c = Arc::clone(app);
    ui.on_rating_opened(move |url| { if !url.is_empty() { open_external(&url); } });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_search_submitted(move |text| {
        let Some(ui) = ui_w.upgrade() else { return };
        {
            let mut inner = app_c.inner.lock().unwrap();
            inner.discover_query = text.to_string();
            inner.discover_page = 1;
        }
        ui.set_search_hint(if text.trim().is_empty() { "".into() } else { format!("Search: “{}”", text.trim()).into() });
        ui.set_current_page("search".into());
        load_discover(&ui, &app_c, false);
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_type_changed(move |movie| {
        let Some(ui) = ui_w.upgrade() else { return };
        ui.set_type_movie(movie);
        let ty = if movie { "movie" } else { "tv" }.to_string();
        app_c.inner.lock().unwrap().discover_type = ty.clone();
        let weak2 = ui.as_weak();
        let app2 = app_c.clone();
        std::thread::spawn(move || {
            let gs = app2.api.genres(&ty);
            let _ = slint::invoke_from_event_loop(move || {
                let Some(ui) = weak2.upgrade() else { return };
                app2.inner.lock().unwrap().genre_ids = gs.clone();
                ui.set_genres(ModelRc::new(VecModel::from(gs.iter().map(|(_, n)| slint::SharedString::from(n.as_str())).collect::<Vec<_>>())));
                ui.set_selected_genre(-1);
                load_discover(&ui, &app2, false);
            });
        });
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_genre_changed(move |idx| {
        let Some(ui) = ui_w.upgrade() else { return };
        let cur = ui.get_selected_genre();
        ui.set_selected_genre(if cur == idx { -1 } else { idx });
        load_discover(&ui, &app_c, false);
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_discover_more(move || { if let Some(ui) = ui_w.upgrade() { load_discover(&ui, &app_c, true); } });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_lib_resume(move |key, season, episode| {
        let Some(ui) = ui_w.upgrade() else { return };
        if let Some(item) = find_item(&app_c, &key) {
            let pref = app_c.api.store.lock().unwrap().preferred_server.clone();
            let srv = if pref == "self-hosted" { "videasy" } else { pref.as_str() };
            open_player(&ui, &app_c, PlayerSess {
                item: item.clone(), title: item.title.clone(), mode: "embed".into(), server_key: srv.into(),
                direct_url: String::new(), season: season as i64, episode: episode as i64,
            });
        } else {
            open_detail(&ui, &app_c, &key);
        }
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_lib_remove(move |key| {
        let Some(ui) = ui_w.upgrade() else { return };
        if let Some(item) = find_item(&app_c, &key) {
            app_c.api.delete_history(&item);
            load_library(&ui, &app_c);
        }
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_addon_install(move |raw| {
        let Some(ui) = ui_w.upgrade() else { return };
        let raw = raw.to_string();
        let weak2 = ui.as_weak();
        let app2 = app_c.clone();
        std::thread::spawn(move || {
            let url = normalize_addon_url(&raw);
            let result = fetch_manifest(&app2.api, &url);
            let _ = slint::invoke_from_event_loop(move || {
                let Some(ui) = weak2.upgrade() else { return };
                match result {
                    Ok(m) => {
                        {
                            let mut st = app2.api.store.lock().unwrap();
                            if !st.addons.iter().any(|(u, _)| *u == url) { st.addons.push((url.clone(), true)); }
                            st.save();
                        }
                        app2.inner.lock().unwrap().manifests.insert(url, m.clone());
                        ui.set_status_text(format!("Installed “{}” v{} — catalogs appear on Home, streams on title pages.", m.name, m.version).into());
                        update_addons_model(&ui, &app2);
                    }
                    Err(e) => ui.set_status_text(format!("Couldn’t read that manifest ({}). Paste a full addon URL ending in /manifest.json.", e).into()),
                }
            });
        });
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_addon_toggled(move |idx, enabled| {
        let Some(ui) = ui_w.upgrade() else { return };
        sn_state_set_addon(&app_c, idx as usize, Some(enabled));
        update_addons_model(&ui, &app_c);
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_addon_removed(move |idx| {
        let Some(ui) = ui_w.upgrade() else { return };
        sn_state_set_addon(&app_c, idx as usize, None);
        update_addons_model(&ui, &app_c);
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_backend_apply(move |custom| {
        let Some(ui) = ui_w.upgrade() else { return };
        let custom = custom.to_string();
        let url = if !custom.trim().is_empty() {
            let u = custom.trim().trim_end_matches('/').to_string();
            if !u.starts_with("http://") && !u.starts_with("https://") {
                ui.set_status_text("Enter a valid http(s) backend URL.".into());
                return;
            }
            u
        } else if ui.get_selected_backend() == 1 {
            "https://simplex.yellod.dpdns.org".into()
        } else { "https://histream.dpdns.org".into() };
        {
            let mut st = app_c.api.store.lock().unwrap();
            st.backend = url.clone();
            st.save();
        }
        ui.set_status_text(format!("Backend set to {} — reloading.", url).into());
        ui.set_preferred_server_text(format!("Preferred server: {} · backend: {}", app_c.api.store.lock().unwrap().preferred_server, url).into());
        ui.set_current_page("home".into());
        load_home(&ui, &app_c);
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_mdblist_save(move |key| {
        let Some(ui) = ui_w.upgrade() else { return };
        let key = key.to_string();
        {
            let mut st = app_c.api.store.lock().unwrap();
            if key.trim().is_empty() { st.mdblist_key = String::new(); } else { st.mdblist_key = key.trim().to_string(); }
            st.save();
        }
        update_mdblist_hint(&ui, &app_c);
        ui.set_status_text(if key.trim().is_empty() { "MDBList key removed.".into() } else { "MDBList key saved — open any title to see all agency scores.".into() });
        if ui.get_current_page() == "detail" { fetch_ratings_ui(&ui, &app_c); }
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_login_clicked(move |u, p, register| {
        let Some(ui) = ui_w.upgrade() else { return };
        let (u, p) = (u.to_string(), p.to_string());
        let weak2 = ui.as_weak();
        let app2 = app_c.clone();
        std::thread::spawn(move || {
            let res = app2.api.login(&u, &p, register);
            let _ = slint::invoke_from_event_loop(move || {
                let Some(ui) = weak2.upgrade() else { return };
                match res {
                    Ok(name) => ui.set_account_text(format!("Signed in as {} — Continue Watching + Library sync across histream, simplex and this app.", name).into()),
                    Err(e) => ui.set_account_text(format!("Login failed: {}", e).into()),
                }
            });
        });
    });

    let ui_w = ui.as_weak();
    ui.on_player_close(move || { if let Some(ui) = ui_w.upgrade() { ui.set_current_page("detail".into()); } });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_player_external(move || {
        let Some(ui) = ui_w.upgrade() else { return };
        let Some(sess) = app_c.inner.lock().unwrap().player.clone() else { return };
        let _ = ui;
        let url = if sess.mode == "direct" { sess.direct_url.clone() } else {
            let server = server_by_key(&sess.server_key);
            server_url(server, &sess.item.media_type, sess.item.id, sess.season as i32, sess.episode as i32, &sess.item.title, &sess.item.year, &app_c.api.backend())
        };
        if !url.is_empty() { open_external(&url); }
    });

    let app_c = Arc::clone(app); let ui_w = ui.as_weak();
    ui.on_player_server_changed(move |idx| {
        let Some(ui) = ui_w.upgrade() else { return };
        ui.set_selected_player_server(idx);
        let Some(mut sess) = app_c.inner.lock().unwrap().player.clone() else { return };
        let list: Vec<&EmbedServer> = servers_for(&sess.item.media_type).into_iter().filter(|s| s.key != "self-hosted").collect();
        if let Some(s) = list.get(idx.max(0) as usize) {
            sess.server_key = s.key.to_string();
            app_c.api.store.lock().unwrap().preferred_server = s.key.to_string();
            app_c.api.store.lock().unwrap().save();
            ui.set_player_meta(format!("Server · {} · {}", s.name, if sess.item.media_type == "tv" { format!("S{} E{}", sess.season, sess.episode) } else { String::new() }).into());
            ui.set_player_note(format!("Playing via {} — the embed player opens in your browser. Switch servers any time.", s.name).into());
            app_c.inner.lock().unwrap().player = Some(sess);
        }
    });

    let ui_w = ui.as_weak();
    ui.on_open_url(move |url| { if !url.is_empty() { open_external(&url); } });
}

fn sn_state_set_addon(app: &Arc<App>, idx: usize, enabled: Option<bool>) {
    let mut st = app.api.store.lock().unwrap();
    match enabled {
        Some(on) => { if let Some(a) = st.addons.get_mut(idx) { a.1 = on; } }
        None => { if idx < st.addons.len() { st.addons.remove(idx); } }
    }
    st.save();
}

// PlayerSess needs Clone for the player-server-changed handler.
impl Clone for PlayerSess {
    fn clone(&self) -> Self {
        PlayerSess { item: self.item.clone(), title: self.title.clone(), mode: self.mode.clone(), server_key: self.server_key.clone(), direct_url: self.direct_url.clone(), season: self.season, episode: self.episode }
    }
}

fn main() -> Result<(), Box<dyn std::error::Error>> {
    run_app()
}

/// Android entry point (NativeActivity loads libhistream_one.so and calls this).
#[cfg(target_os = "android")]
#[unsafe(no_mangle)]
fn android_main(app: slint::android::AndroidApp) {
    let _ = slint::android::init(app);
    let _ = run_app();
}
