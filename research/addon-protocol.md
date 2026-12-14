# Stremio Addon Protocol — client implementation spec

Researched 2026-12-14 against:

- SDK docs: <https://stremio.github.io/stremio-addon-sdk/> (`protocol.html`, `api/responses/{manifest,meta,stream,subtitles,content.types}.html`, `api/requests/define{Catalog,Meta,Stream,Subtitles}Handler.html`)
- Live Cinemeta: `https://v3-cinemeta.strem.io/manifest.json` → saved as `cinemeta-manifest.json`
- Live official addons via Cinemeta `addon_catalog` (`sample-addon-catalog-all-official.json`): WatchHub (stream), Public Domain Movies (catalog+stream), OpenSubtitles v3 (subtitles)

> **Key finding:** Cinemeta declares **no `stream`/`subtitles` resource** — it is catalog+meta only.
> `GET /stream/movie/tt0111161.json` and `/stream/series/tt0903740:1:1.json` on Cinemeta return **404 HTML**
> (saved as `sample-stream-movie-tt0111161.json` / `sample-stream-series-tt0903740-1-1.json`).
> Stream samples below therefore come from the legal live addons WatchHub + Public Domain Movies.

## 1. Transport

- Base URL = addon `transportUrl`, i.e. the manifest URL minus `/manifest.json`, e.g. `https://v3-cinemeta.strem.io`.
- All routes are GET, JSON, and **must send `Access-Control-Allow-Origin: *`** (server side; client just needs CORS-permissive handling in web).
- Cinemeta answers many routes with **307 Temporary Redirect** to sharded hosts
  (`cinemeta-catalogs.strem.io/...`, `cinemeta-live.strem.io/...`). Client HTTP stack **must follow redirects** (OkHttp/reqwest/fetch defaults do).
- Responses carry `Cache-Control: public, max-age=…` plus body-level cache fields (§5). Honour body cache fields when present.
- Unknown/absent resource on an addon → typically Express-style `404 Cannot GET /…` HTML, not JSON. Treat non-JSON/404 as "no data", not a crash.
- Transports other than HTTP exist (`…/stremio/v1` legacy, `ipfs://…/manifest.json`) — out of scope; support HTTP only.

## 2. Manifest schema

`GET {base}/manifest.json`

| Field | Type | Req | Notes |
|---|---|---|---|
| `id` | string | ✔ | dot-separated addon id, e.g. `com.linvo.cinemeta` |
| `name` | string | ✔ | display name |
| `description` | string | ✔ | |
| `version` | string | ✔ | semver string |
| `logo` | string | | URL to PNG icon (≈256×256, monochrome). Cinemeta: **absent** |
| `background` | string | | URL to PNG/JPG ≥1024×786. Cinemeta: absent |
| `contactEmail` | string | | |
| `resources` | `(string \| ResourceObject)[]` | ✔ | e.g. `["catalog","meta","stream","subtitles","addon_catalog","player","library"]`. Object form: `{name, types?, idPrefixes?}` per-resource overrides (Cinemeta `addon_catalog` listing shows Local addon using this, e.g. `{name:"meta",types:["other"],idPrefixes:["local:","bt:"]}`) |
| `types` | string[] | ✔ | content types from §3; applies to string-form resources |
| `idPrefixes` | string[] | | only called for ids starting with any prefix (plain string prefix match). Absent = all ids. **Ignored for `catalog`** (catalogs are called by definition) |
| `catalogs` | Catalog[] | ✔ | `[]` if no catalog resource |
| `addonCatalogs` | Catalog[] | | only meaningful with `addon_catalog` resource: `{type,id,name}` |
| `config` | Config[] | | user settings, only if `behaviorHints.configurable`; entries `{key,type:"text\|number\|password\|checkbox\|select",default?,title?,options?,required?}`. Values arrive in handlers as strings; `checkbox` checked = `"on"`, unchecked = absent |
| `behaviorHints` | object | | all optional: `adult:bool`, `p2p:bool`, `configurable:bool`, `configurationRequired:bool`, `epgProvider:bool`. Cinemeta live adds undocumented `newEpisodeNotifications:true` → **ignore unknown fields everywhere** |

### Catalog object (in `catalogs[]`)

| Field | Notes |
|---|---|
| `type` ✔, `id` ✔, `name` ✔ | `id` is addon-unique, used in URL |
| `extra` | `[{name✔, isRequired?, options?:string[], optionsLimit?}]`. `optionsLimit` default 1. Docs examples: `search`, `genre`, `skip`, `date` (EPG) |
| `extraSupported` | legacy/short form seen live on Cinemeta: string[] mirror of `extra[].name` |
| `extraRequired` | legacy/short form: names where `isRequired:true` |
| `genres` | legacy/short form on Cinemeta catalogs: the `genre` extra's `options` duplicated |

### Live Cinemeta manifest (`com.linvo.cinemeta`, v3.0.14)

- `resources: ["catalog","meta","addon_catalog"]`, `types: ["movie","series"]`, `idPrefixes: ["tt"]`
- `behaviorHints: {newEpisodeNotifications:true}`, no logo/background
- 8 catalogs, 11 addonCatalogs (`official`/`community` × types incl. `all,channel,tv,Podcasts,other`):

| type | id | name | extraSupported | extraRequired |
|---|---|---|---|---|
| movie | top | Popular | search, genre, skip | — |
| series | top | Popular | search, genre, skip | — |
| movie | year | New | genre, skip | **genre** (options = years 2026…1920) |
| series | year | New | genre, skip | **genre** (options = years 2026…1960) |
| movie | imdbRating | Featured | genre, skip | — |
| series | imdbRating | Featured | genre, skip | — |
| series | last-videos | Last videos | lastVideosIds | **lastVideosIds** (`optionsLimit:100`) |
| series | calendar-videos | Calendar videos | calendarVideosIds | **calendarVideosIds** (`optionsLimit:100`) |

Movie `genre` options: Action, Adventure, Animation, Biography, Comedy, Crime, Documentary, Drama,
Family, Fantasy, History, Horror, Mystery, Romance, Sci-Fi, Sport, Thriller, War, Western.
Series adds: Reality-TV, Talk-Show, Game-Show.

Client rule: derive supported/required extras from `extra[]` if present, else `extraSupported`/`extraRequired`.

## 3. Content types & ID prefixes

Types (SDK `content.types`): `movie`, `series`, `channel` (YouTube channels), `tv` (live TV).
Addons may invent others (Cinemeta addonCatalogs use `all`, `Podcasts`, `other`) — treat `type` as opaque string.

ID = opaque string; prefix is just the start of the string. Prefixes seen in the wild:

| Prefix | Meaning | Episode/video id form |
|---|---|---|
| `tt…` | IMDb, e.g. `tt0111161` | `{metaId}:{season}:{episode}` → `tt0386676:1:1` |
| `tmdb:{id}` | TMDB numeric id, e.g. `tmdb:278` | `tmdb:1396:1:1` |
| `kitsu:{id}` | Kitsu anime entry id | addon-specific (absolute episode numbering per entry; treat whole id as opaque, take it from `meta.videos[].id`) |
| `mal:`, `anidb:`, `anilist:` | other anime DBs | addon-specific, opaque |
| `yt_id:{channelId}` | YouTube channel | `yt_id:{channelId}:{videoId}` |
| `local:`, `bt:` | Local Files addon | opaque |

Rules for the client:

- **Same title under different prefixes = different item** in Stremio (progress/history don't merge). Matching addons = filter by manifest `idPrefixes`/`types` (per-resource object form wins over top-level).
- For series, **use `meta.videos[].id` verbatim** as the stream/subtitle id — don't reconstruct it, except in the TMDB case (§8) where `tmdb:{seriesId}:{s}:{e}` is the convention.
- Movies: videoId == metaId. `tv`: stream id is the **channel** metaId, not the programme videoId.

## 4. URL patterns & `extra` encoding (the critical part)

```
{base}/manifest.json
{base}/catalog/{type}/{catalogId}.json
{base}/catalog/{type}/{catalogId}/{extraProps}.json
{base}/meta/{type}/{id}.json                      (+ optional /{extraProps}.json, e.g. lastVideos=1)
{base}/stream/{type}/{videoId}.json               movie: videoId==id · series: id:s:e · tv: channel id
{base}/subtitles/{type}/{videoId}.json
{base}/subtitles/{type}/{videoId}/{extraProps}.json
{base}/addon_catalog/{type}/{id}.json             → {"addons":[{transportUrl,transportName,manifest},…]}
```

`extraProps` = a query-string serialised into **one path segment**: `key=value&key=value`
(e.g. `genre=Drama&skip=100`), before the trailing `.json`.

Exact encoding rules (verified live against Cinemeta):

- Percent-encode each **value** (and key): space → `%20` (verified: `search=the%20shawshank%20redemption`
  returns exactly 1 hit); `&`, `=`, `/`, `?`, `#`, `%`, non-ASCII must be encoded.
  `+` is also accepted by Cinemeta as space, but **emit `%20`, never `+`**, for portability.
- Join pairs with `&`. Order is not significant to Cinemeta; emit in declared/catalog order for determinism
  (e.g. `search=…&skip=…`, `genre=…&skip=…`).
- `skip`: integer offset into the result list (not a page number). Cinemeta page size is **50**;
  Stremio docs say "standard page size 100, skip multiple of 100, <100 items ⇒ end of catalog" —
  Cinemeta instead returns `hasMore:true`. **Client pagination rule: `skip += metas.count` per page,
  stop on empty page or `hasMore == false`** — works for both conventions.
- `genre`: value must be one of the manifest `options` verbatim (`Sci-Fi`, `Reality-TV` keep hyphens).
- In the **id segment**, do NOT encode `:` or `-._~` (ids like `tt0386676:1:1`, `tmdb:278` go in raw);
  encode space/`/`/`?`/`#`/`%` if ever present. TS `encodeURIComponent` encodes `:` → you need a custom
  id-segment encoder that leaves `:` intact (same in Kotlin `Uri.encode(id, ":")`-style allowlist and
  Rust `percent-encoding` with a custom `AsciiSet`).
- In **extra values**, encode everything except unreserved `A-Za-z0-9-._~` (so `:` inside a search
  string gets encoded — fine).
- Bad input is lenient server-side: `skip=abc` → HTTP 200 with 0 metas. Still, validate client-side.
- `date` extra (Native EPG only): `date=YYYY-MM-DD` (UTC day).

Live-verified examples (Cinemeta, all 200 after following 307):

| URL | Result |
|---|---|
| `/catalog/movie/top.json` | 50 metas, `hasMore:true` |
| `/catalog/movie/top/skip=100.json` | next 50, zero overlap with page 0 and with `skip=50` page |
| `/catalog/movie/top/genre=Drama.json` | 50 metas |
| `/catalog/movie/top/genre=Drama&skip=100.json` | 47 metas |
| `/catalog/movie/top/search=shawshank.json` | 3 metas (minimal previews, §5) |
| `/catalog/movie/top/search=the%20shawshank%20redemption.json` | 1 meta |
| `/catalog/movie/year/genre=1994.json` | 50 metas (required-extra catalog) |
| `/meta/movie/tt0111161.json` | full meta (§6) |
| `/meta/series/tt0386676.json` | meta + 208 videos |
| `/meta/series/tt0386676/lastVideos=1.json` | meta + exactly 1 video (`tt0386676:9:23`) |
| `/meta/series/tt0903740.json` | HTTP 200 `{}` — **empty meta is a valid "not found"** (see §9) |
| `/addon_catalog/all/official.json` | `addons[]` with embedded manifests |

## 5. Catalog response & Meta Preview

```json
{ "metas": [ … ], "hasMore": true, "cacheMaxAge": 14400, "staleRevalidate": 3600, "staleError": 3600 }
```

`cacheMaxAge`/`staleRevalidate`/`staleError` are seconds, optional (catalog feed: 14400/3600/3600; search: 86400/3600/604800).

Meta Preview (each entry of `metas`) — required: `id`, `type`, `name`, `poster` (URL, aspect 1:0.675 poster or 1:1 square, <100 KB).
Optional: `posterShape` (`poster` default | `square` | `landscape`), `genres[]`, `imdbRating` (**string**, "9.3"),
`releaseInfo` (string: `"1994"` movie, `"2005–2013"`/`"2005–"` series — note Cinemeta uses en-dash), `director[]`, `cast[]`,
`links[]` (§6), `description`, `trailers[]` (`{source:ytId,type:"Trailer"|"Clip"}`).

Observed Cinemeta behaviour — **don't assume previews are minimal**:

- *Feed* metas (`/catalog/movie/top.json`) are nearly full metas: cast, description, director, genre+genres,
  background, logo, trailers, trailerStreams, `moviedb_id`, `imdb_id`, ratings, awards, runtime, year, behaviourHints… (30+ keys).
- *Search* metas are minimal: `{id, imdb_id, type, name, releaseInfo, poster, background, links:[], behaviorHints}` — no `moviedb_id`, no genres.
  → Any field beyond the required four must be treated as optional. (Unofficial addons may also add `banner`.)

## 6. Meta response

```json
{ "meta": { …full meta… } }
```

| Field | Type | Notes |
|---|---|---|
| `id` ✔, `type` ✔, `name` ✔ | string | |
| `poster` | string URL | shapes as §5 (`posterShape` same enum) |
| `background` | string URL | detail-page backdrop (<500 KB) |
| `logo` | string URL | detail-page logo |
| `description` | string | |
| `releaseInfo` | string | `"1994"` or `"2005–2013"` / `"2005–"` if ongoing |
| `released` | string | ISO-8601 datetime, e.g. `1994-10-14T00:00:00.000Z` |
| `genres` | string[] | deprecated in favour of `links`, still emitted by Cinemeta (plus duplicate alias `genre[]`) |
| `cast`, `director`, `writer` | string[] | deprecated→links; Cinemeta: `director` can be `null` (The Office) — parse null-safely |
| `imdbRating` | **string** | "9.3", sometimes `""` (e.g. series feed item) — parse defensively |
| `runtime` | string | human-readable `142 min`, `22 min` |
| `language`, `country`, `awards`, `website`, `status` | string | (`status:"Ended"` seen on series) |
| `trailers` | [{source,type}] | `source` = YouTube id, `type` Trailer/Clip; newer: array of Stream objects |
| `trailerStreams` | [{title, ytId}] | Cinemeta-specific duplicate of trailers as streams |
| `links` | MetaLink[] | `{name, category, url}`; categories seen live: `imdb` (name=rating, url=`https://imdb.com/title/tt…`), `share` (`https://www.strem.io/s/…`), `Genres`, `Cast`, `Directors`, `Writers`. Reserved categories not to mint yourself: `imdb`, `share`, `similar`. URL forms: `stremio:///search?search={q%20enc}`, `stremio:///discover/{manifestUrlEnc}/{type}/{catalogId}?{extraQuery}`, `stremio:///detail/{type}/{id}[/{videoId}]`, or plain https |
| `videos` | Video[] | series/channel/tv episodes; movies: absent or implicit single video with id == meta id (Cinemeta movie meta has no `videos`) |
| `behaviorHints` | object | `defaultVideoId` (open detail on that video; movies: own id), `hasScheduledVideos:bool`, `isLive:bool` (tv implies live) |
| Cinemeta extras | | `imdb_id`, `moviedb_id` (**TMDB id as number**, e.g. Shawshank `278`), `tvdb_id` (number\|null), `year` (string, may be `"2005–2013"`), `slug` (`movie/the-shawshank-redemption-0111161`), `popularity` (number), `popularities` (object of numbers — ignore), `dvdRelease` (ISO\|null) |

### Video object (`meta.videos[]`)

Required: `id`, `title`. Cinemeta uses aliases — **accept both**: `name`↔`title`, `number`↔`episode`,
`firstAired`↔`released`. Fields: `season:int`, `episode:int` (0 = specials/webisodes, e.g. `tt0386676:0:1`),
`released` (ISO; omit for TBA rather than placeholder), `thumbnail` URL,
`overview`/`description` (Cinemeta emits both, same text), `streams[]` (if present, client must NOT also
request streams from other addons for that video), `available:bool`, `trailers[]`,
EPG fields `startTime`/`endTime` (ISO, end>start), `runtime`, `releaseInfo`, `genres`, `cast`, `directors`,
`links`, `ratings:[{value,system?,icon?}]`, `background`, `imdbId`.

Example (The Office S1E1 from live meta): `id:"tt0386676:1:1", season:1, episode:1, name:"Pilot", …
thumbnail:"https://episodes.metahub.space/tt0386676/1/1/w780.jpg"`.

## 7. Stream response

`GET /stream/{type}/{videoId}.json` → `{ "streams": [ … ], cacheMaxAge?, staleRevalidate?, staleError? }`.
Order streams highest→lowest quality (docs). Empty array = no streams.

### Stream object — exactly one source must be present

| Field | Notes |
|---|---|
| `url` | direct http(s)/ftp(s)/rtmp link |
| `ytId` | YouTube video id (built-in player) |
| `infoHash` | torrent infohash (40-hex, case-insensitive); `fileIdx` = file index within torrent, **absent ⇒ largest file** |
| `fileIdx` | int; also applies to nzb/archive sources |
| `fileMustInclude` | regex string e.g. `/.mkv$\|.mp4$/i` (not for torrents) |
| `nzbUrl`, `servers[]` | usenet: NZB URL + `nntp(s)://user:pass@host:port/connections` strings |
| `rarUrls`/`zipUrls`/`7zipUrls`/`tgzUrls`/`tarUrls` | `[{url✔, bytes?}]` archive parts |
| `externalUrl` | open in browser (e.g. Netflix/Rakuten link). WatchHub live also emits platform deep links (`androidUrl`, `iosUrl`, `rokuUrl`, `tizenUrl`, …) — ignore unknown fields |

### Display fields — formatting conventions

- `name` (optional): short label, usually quality/service. Live: Public Domain Movies `"1080p"`, WatchHub `"YouTube"`/`"Rakuten TV"`.
  (Many torrent addons put multi-line `"{quality}\n{source}"` in `name`.)
- `title` (optional, docs: soon deprecated in favour of `description`): longer description line.
  Live: `"💾 1.51 GB"` (PDM), `"Rent, Buy"` / `"Subscription"` (WatchHub). Torrent addons commonly encode
  size/seeds/codec here. Client: render `name` as heading, `title`??`description` as subtitle lines; support `\n` in both.
- `description`: successor to `title` — read `description ?: title`.
- `subtitles`: embedded Subtitle objects (§8 shape) attached to this stream.
- `sources`: string[] tracker/DHT entries for `infoHash`: `tracker:{http|udp}://host:port`, `dht:{nodeIdOrInfoHash}`.

### `stream.behaviorHints` (all optional)

| Field | Meaning |
|---|---|
| `bingeGroup` | string identifier; next episode stream with same group auto-selected for binge. Convention: `"{addonId}-{quality}"` e.g. `gobsAddon-720p` |
| `notWebReady` | bool; set true if `url` is http-only or non-MP4 (web client can't play directly) |
| `countryWhitelist` | string[] ISO-3166 alpha-3 **lowercase** country codes where accessible |
| `proxyHeaders` | `{request:{…}, response:{…}}` headers to apply; **requires `notWebReady:true`** |
| `videoHash` | OpenSubtitles hash of the video (for subtitle matching when server can't compute it) |
| `videoSize` | number (bytes, use 64-bit) |
| `filename` | video filename — strongly recommended with `url`; feeds subtitle requests |

Live legal samples (`sample-stream-pdm-movie-tt0063350.json`, Night of the Living Dead):

```json
{"streams":[{"infoHash":"11ea0258…","title":"💾 1.51 GB","fileIdx":0,"name":"1080p"}],
 "cacheMaxAge":604800,"staleRevalidate":7776000,"staleError":31104000}
```

WatchHub (`sample-stream-watchhub-movie-tt0111161.json`): `name:"YouTube", title:"Rent, Buy", externalUrl:…` + platform URLs. Note its series response adds a top-level `copyright` string — ignore unknown top-level keys.

## 8. Subtitles response

Request: `/subtitles/{type}/{videoId}.json` optionally `/{extraProps}.json` with
`videoHash`, `videoSize`, `filename` (from stream `behaviorHints`, else player-detected; all optional).
(Note: an older docs page describes id=OS-hash + `videoID`/`videoSize` extras; the SDK handler definition
and live OpenSubtitles v3 both use **videoId in path** — implement that, and keep extras optional.)

Response `{ "subtitles": [ … ] }`, each: `id`✔ (unique per lang), `url`✔, `lang`✔ (ISO-639-2 if possible),
`label`? (picker override, e.g. `"English [CC]"`). Live OpenSubtitles v3 adds vendor fields
(`SubEncoding`, `subtitleFileName`, `movieReleaseName`, `releaseGroup`, `fpsMilli`, `season`, `episode`, …) — ignore unknowns.
Verified live: movie `tt0111161` → 37 subs; series `tt0386676:1:1` → 89 subs.

## 9. TMDB ↔ IMDb mapping (for TMDB-first clients)

Most stream addons declare only `tt`. A TMDB id must be converted before calling them.

1. **Backend proxy (preferred):** TMDB `GET https://api.themoviedb.org/3/movie/{tmdbId}/external_ids`
   (and `/tv/{tmdbId}/external_ids`) → `{…, "imdb_id":"tt0111161"}`. Requires API key/Bearer →
   **never ship the key in Kotlin/TS/Rust clients; call through your backend.**
   ⚠️ No such proxy exists in `histream-apps` today (`apps/` is empty; `shared-spec/servers.json` only
   has embed-URL templates) — design the client with a configurable `tmdbProxyBaseUrl` and this fallback:
2. **Cinemeta search fallback (no key):** `GET /catalog/{movie|series}/top/search={urlencoded TMDB title}.json`
   (type `tv`→`series`), match candidates by `name` + `releaseInfo` year, then confirm via
   `GET /meta/{type}/{candidateId}.json` checking **`meta.moviedb_id == tmdbId`** (TMDB id, numeric).
   Caveat: minimal *search* previews lack `moviedb_id`, so the meta fetch (or name+year match) is required.
   Reverse direction is free: Cinemeta meta `imdb_id`/`id` = tt…, `moviedb_id` = TMDB id.
3. **No mapping needed** if the target addon declares `tmdb:` — construct `tmdb:{id}` / `tmdb:{id}:{s}:{e}` directly.

## 10. Client implementation notes (Kotlin / TypeScript / Rust)

- **Models:** every field optional except documented requireds; `ignoreUnknownKeys` (Kotlinx), TS structural
  types + runtime guards only where needed, `#[serde(default)]` + deny nothing (Rust). Numbers: `imdbRating`
  is a **string that may be `""`**; `popularity` float; `videoSize`/`bytes` int64; `fileIdx`/`season`/`episode`/`skip` int.
  Nullable fields occur live (`director:null`, `tvdb_id:null`, `dvdRelease:null`, `defaultVideoId:null` on series).
- **Aliases:** accept `genre`|`genres`, video `name`|`title`, `number`|`episode`, `firstAired`|`released`,
  stream `description`|`title` — normalise at parse time.
- **URL building:** one helper `buildPath(resource,type,id,extra:Map)`:
  id-segment encoder allows `: - . _ ~` unescaped; extra values encode all but `A-Za-z0-9-._~` (space→`%20`);
  pairs joined `&`; suffix `.json`. Filter extras against manifest `extraSupported` (catalog) before sending.
- **Manifest gating:** call `meta`/`stream`/`subtitles` only if resource declared (string or object form)
  and `type` ∈ resource types and id matches any `idPrefixes` (resource-level first).
- **Pagination:** `skip += returnedCount`; stop on empty or `hasMore==false` (§4). Don't hardcode page size 100.
- **Errors/empties:** 404/non-JSON → empty result. `{meta:{}}` (200) = not found (live: `tt0903740`).
  Empty `metas`/`streams`/`subtitles` arrays are normal. Follow redirects (Cinemeta 307 shards).
- **Config addons:** if `behaviorHints.configurable`, Stremio appends user config to the transport URL path
  (`{base}/{config}/manifest.json` style deployments vary) — for a pure client, just use the manifest URL given.

## 11. Live samples saved in this directory

| File | Source endpoint | Size / content |
|---|---|---|
| `cinemeta-manifest.json` | `GET v3-cinemeta.strem.io/manifest.json` | 6.4 KB, v3.0.14 |
| `sample-catalog-movie-top.json` | `/catalog/movie/top.json` (via 307) | 50 full-ish metas, `hasMore` |
| `sample-catalog-movie-top-skip100.json` | `…/top/skip=100.json` | 50 metas, disjoint |
| `sample-catalog-movie-top-genre-drama.json` | `…/top/genre=Drama.json` | 50 metas |
| `sample-catalog-movie-top-genre-drama-skip100.json` | `…/genre=Drama&skip=100.json` | 47 metas |
| `sample-catalog-movie-top-search-shawshank.json` | `…/top/search=shawshank.json` | 3 minimal previews |
| `sample-catalog-movie-top-search-encoded.json` | `…/search=game%20of%20thrones&skip=0.json` | encoded-search proof |
| `sample-catalog-series-top.json` | `/catalog/series/top.json` | 50 metas (569 KB) |
| `sample-meta-movie-tt0111161.json` | `/meta/movie/tt0111161.json` | Shawshank, `moviedb_id:278` |
| `sample-meta-series-tt0386676.json` | `/meta/series/tt0386676.json` | The Office, 208 videos |
| `sample-meta-series-tt0903740.json` | `/meta/series/tt0903740.json` | 2 B — `{}` empty meta |
| `sample-stream-movie-tt0111161.json` | Cinemeta `/stream/…` | 404 HTML (no stream resource) |
| `sample-stream-series-tt0903740-1-1.json` | Cinemeta `/stream/series/tt0903740:1:1.json` | 404 HTML |
| `sample-stream-watchhub-movie-tt0111161.json` | `watchhub.strem.io/stream/movie/tt0111161.json` | `externalUrl` deep-link streams |
| `sample-stream-watchhub-series-tt0386676-1-1.json` | WatchHub series episode | externalUrl streams + `copyright` |
| `sample-stream-pdm-movie-tt0063350.json` | Public Domain Movies stream | `infoHash`+`fileIdx`+`name/title` |
| `sample-catalog-pdm.json`, `publicdomainmovies-manifest.json`, `watchhub-manifest.json` | PDM/WatchHub | manifests + catalog |
| `sample-addon-catalog-all-official.json` | Cinemeta `/addon_catalog/all/official.json` | embedded official manifests |
| `sample-subtitles-opensubtitles-movie-tt0111161.json` | OSv3 subtitles movie | 37 subs |
| `sample-subtitles-opensubtitles-series-tt0386676-1-1.json` | OSv3 subtitles series ep | 89 subs |

Docs: <https://stremio.github.io/stremio-addon-sdk/protocol.html> ·
<https://github.com/Stremio/stremio-addon-sdk>
