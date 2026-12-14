# Shared backend contract — histream / simplex

Both live front-ends are served by the same Next.js app (`media-streamer`):

|                 | histream (primary)                          | simplex (alt)                              |
|-----------------|---------------------------------------------|--------------------------------------------|
| Base URL        | `https://histream.dpdns.org`                | `https://simplex.yellod.dpdns.org`         |
| Stack           | Next.js 16, `/api/tmdb` proxy + media APIs  | Vite SPA calling the same relative APIs    |

All three native apps in this repo talk to the same contract. Base URL is a
user setting (defaults above, custom URL allowed).

## TMDB proxy

`GET {base}/api/tmdb?action=<action>&…` (JSON, TMDB v3 shapes pass through)

| action | params | notes |
|---|---|---|
| `trending` | `type=all\|movie\|tv` | |
| `popular` / `top_rated` | `type`, `page` | |
| `now_playing` / `on_the_air` | `page` | |
| `movie_detail` | `id` | includes top-level `imdb_id`, `credits,videos,similar,recommendations` |
| `tv_detail` | `id` | `seasons[]` present; **no `imdb_id`** (TMDB needs `external_ids`) |
| `tv_season` | `tvId`, `season` | episode list |
| `search` | `q`, `page` | multi search |
| `discover_movies` / `discover_tv` | `genre` (optional id) | |
| `genres` | `type=movie\|tv` | |
| `collection` | `id` | |

Images: `https://image.tmdb.org/t/p/{w185\|w300\|w500\|w780\|w1280\|original}{poster_path}`

## Ratings proxy (MDBList, keyless for clients)

`GET {base}/api/media/ratings?type=movie|show&imdb=tt…` (or `tmdb=<id>`) — server-side
MDBList proxy holding `MDBLIST_API_KEY` (free key from mdblist.com → Preferences → API),
24h in-memory cache. Returns the MDBList document unchanged. 503 when the env key is unset
(clients then fall back to a user-supplied key, then TMDB/IMDb chips).

### IMDb id resolution (for Stremio addons)
Addon stream resources are keyed by IMDb `tt…` ids (Cinemeta, Torrentio, …).
Resolution chain implemented in every app:
1. If the addon manifest `idPrefixes` contains `tmdb:`, send `tmdb:{tmdbId}` (TV: `tmdb:{id}:{s}:{e}`).
2. Else if `imdb_id` is known (movies always; TV when the server adds `external_ids`), send it.
3. Else ask Cinemeta's search catalog (`/catalog/series/{id}/search={title}.json`) and match year → `tt…`.
Optional server patch (one line in `src/lib/tmdb.js`): add `external_ids` to the
`tv_detail` append list → then `external_ids.imdb_id` is available directly.

## Embed servers (server dropdown)

`servers.json` in this directory is generated from `src/lib/embedServers.js`
(priority order, URL templates with `{tmdbId} {season} {episode} {title} {year} {slug}`),
plus a virtual **My Server** (self-hosted) entry. Iframe embeds must use
`allow="autoplay; fullscreen *; picture-in-picture *; encrypted-media *; clipboard-write *"`
(the `*` after `fullscreen` is load-bearing — see the source file).
`encdec` servers resolve through `{base}/api/media/encdec/{key}?type=…&id=…&title=…&year=…`.

## Self-hosted direct play

`GET {base}/api/media/stream/{movies|tv|downloads}/{relativePath}` — range-request
file streaming (206). Library scan/check: `/api/media/library`, `/api/media/check`.

## Personal data (cookie-scoped, guest-first)

`sv_guest` / `sv_token` cookies; native apps persist cookies per backend host.

| endpoint | use |
|---|---|
| `GET/POST /api/auth/me`, `login`, `register`, `preferences` | account (histream + simplex share accounts) |
| `GET/POST/DELETE /api/media/history` | continue watching (`tmdbId, mediaType, title, posterPath, progress, duration, season, episode`) |
| `GET/POST/DELETE /api/media/watchlist` | watchlist |
| `GET /api/media/torrents`, `download-status` | downloads page data |

## Stremio addons

Standard addon protocol (see `research/addon-protocol.md`): paste any
`…/manifest.json` URL. Default-installed: **Cinemeta**
(`https://v3-cinemeta.strem.io/manifest.json`). Catalogs become home-board rows;
`stream` resources are merged into the Streams section next to the embed-server
dropdown. Streams with a `url` get **Direct Play** (native player); `infoHash`
streams are shown with torrent badges (played via external player / webtorrent
where the addon itself provides a playable URL).
