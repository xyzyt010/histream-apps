# Simplex Backend Contract (Single Source of Truth)

All apps in this suite talk **exclusively** to the **Simplex** backend:

- **Base URL:** `https://simplex.yellod.dpdns.org`
- **No secondary backends, no third-party metadata/addon scraping, no external ratings keys.**

## TMDB Proxy (`/api/tmdb`)

`GET https://simplex.yellod.dpdns.org/api/tmdb?action=<action>&...`

| action | params | notes |
|---|---|---|
| `trending` | `type=all\|movie\|tv`, `timeWindow=day\|week` | |
| `popular` / `top_rated` | `type=movie\|tv`, `page` | |
| `now_playing` / `on_the_air` | `page` | |
| `movie_detail` | `id`, optional `compact=hero` | Includes `images.logos`, `credits`, `videos`, `similar`, `recommendations`, `belongs_to_collection`, `release_dates` |
| `tv_detail` | `id`, optional `compact=hero` | Includes `images.logos`, `credits`, `videos`, `similar`, `recommendations`, `created_by`, `seasons`, `content_ratings` |
| `tv_season` | `tvId`, `season` | Episodes with `still_path`, `air_date`, `runtime`, `overview` |
| `collection` | `id` | Franchise `parts[]` |
| `person_detail` | `id` | Biography, facts, `combined_credits.cast` |
| `discover_movies` / `discover_tv` | `with_genres` (or `genre`), `sort_by`, `page`, `vote_count.gte` | |
| `genres` | `type=movie\|tv` | |
| `certifications` | `items=movie:id,tv:id` | Batch age ratings |

Images: `https://image.tmdb.org/t/p/{w185|w300|w500|w780|w1280|original}{path}`

## Smart Search (`/api/media/search`)

- `GET /api/media/search?q=<query>&fast=1` — fast instant preview suggestions (movies, TV, artists/people)
- `GET /api/media/search?q=<query>` — full search including spelling variants, people, and collection expansion

## Servers & Playback (`shared-spec/servers.json`)

Generated from Simplex (`media-streamer-dev/src/lib/embedServers.js` & `animeServers.js`), 43 servers total:
- **Embed servers** (ranked by priority: `vidy`, `vidlove`, `vidrift`, `vidstuck`, `vidbolt`, `cinezo`, `vixsrc`, `vidfast`, `screenscape`, `cinesrc`, `2embed`, `vidsrc`, `videasy`, `bingr`, `filmu`, `vidnest`, `vidking`, `vidup`, `peachify`, `111movies`, ...)
- **Anime servers** (prioritized automatically for Japanese Animation): `/api/anime/embed/<key>?type=...&id=...&season=...&episode=...&title=...&year=...`
- **EncDec servers** (`onetouchtv`): `/api/media/encdec/<site>?type=...`
- **Self-hosted**:
  - `My Server 2`: `https://myserver2.yellod.dpdns.org/embed?...`
  - `My Server`: `GET /api/media/check?title=...&tmdbId=...&type=...` -> `GET /api/media/stream/{movies|tv}/{relativePath}` (HTTP 206 Range streaming)
- **Iframe allow policy:** `autoplay; fullscreen *; picture-in-picture *; encrypted-media *; clipboard-write *`

Server selection **always** lives inside the Player — never on Detail pages.

## Live TV (`/api/live`)

- `GET /api/live/meta` — categories & countries
- `GET /api/live/channels?category=...&country=...&source=...&q=...&page=...&limit=36` — live IPTV HLS & YouTube Live channels

## Personal Data (Cookie-Scoped `sv_guest` / `sv_token`)

| Endpoint | Notes |
|---|---|
| `GET /api/auth/me` | Current user (`401` when guest) |
| `POST /api/auth/login` / `register` / `logout` | Shared Simplex account |
| `GET/POST /api/auth/preferences` | User preferences sync |
| `GET/POST/DELETE /api/media/history` | Continue Watching (`DELETE` uses `?tmdbId=&mediaType=&season=&episode=`) |
| `GET /api/media/history/full` | Full watch history |
| `GET/POST/DELETE /api/media/watchlist` | Saved library (`DELETE` uses `?tmdbId=&mediaType=`) |
