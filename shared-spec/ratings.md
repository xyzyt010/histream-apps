# Ratings — historical MDBList design (superseded)

> **Current suite rule (Simplex-only):** the first two apps show only the simple
> proper TMDB score — the official TMDB logo (`rating-icons/tmdb.svg`) plus a plain
> numeric score — from Simplex data. No MDBList keys, no star glyphs, no rating
> tiles. The MDBList notes below are kept as research history for the Rust app.

# Ratings aggregator — MDBList (wired into all 3 apps)

One call returns every agency's score. No firing five different services.

## Endpoint (verified against MDBList docs + live 401 probe, 2026-12-14)

```
GET https://api.mdblist.com/imdb/{movie|show}/{tt…}?apikey={KEY}
GET https://api.mdblist.com/tmdb/{movie|show}/{tmdbId}?apikey={KEY}   ← fallback when no IMDb id
```

- Auth: `?apikey=` (or `Authorization: Bearer`). Key is **per-user, stored locally**
  in each app's Settings (free at mdblist.com → Preferences → API; 1,000 req/day free tier).
  Never commit a key to the repo.
- **Preferred (keyless for users): the histream backend proxy** —
  `GET {backend}/api/media/ratings?type=movie|show&imdb=tt…|tmdb=<id>` holds the key
  server-side (`MDBLIST_API_KEY` in the server's `.env.local`, exactly like the TMDB
  proxy key), caches 24h, and returns the same MDBList JSON. All three apps try the
  proxy first and only use a locally-stored key if the proxy isn't configured
  (503 → fall through). Backend endpoint: `media-streamer/src/app/api/media/ratings/route.js`;
  set the env var and restart/redeploy the server to enable it.
- Unknown id → `404 {"error":"Item not found"}` · bad key → `401`.
- Response contains `ratings[]` of `{source, value, score, votes, url}`
  (`value` on the source's own scale, `score` normalised 0–100, `url` sometimes null).
  Parsers also tolerate the legacy `{ratings:{imdb:9.3,…}}` map shape.

## Agencies rendered (in this order, when present)

| source key | display | icon (`rating-icons/`) | value shown |
|---|---|---|---|
| `imdb` | IMDb | `imdb.png` (yellow tile) | `9.3` |
| `tmdb` / `themoviedb` | TMDB | `tmdb.png` (official blue icon) | `78%` |
| `rottentomatoes` | RT Critics | `rottentomatoes.png` (tomato) | `91%` |
| `rottentomatoes_audience` | RT Audience | `rt-audience.png` (popcorn, Wikimedia) | `88%` |
| `metacritic` | Metacritic | `metacritic.png` (yellow M) | `82` |
| `metacritic_audience` | MC Audience | `metacritic.png` | `/100` |
| `letterboxd` | Letterboxd | `letterboxd.png` (triple dot) | `3.9★` |
| `trakt` | Trakt | `trakt.png` (red check) | `86%` |
| `rogerebert` / `ebert` | RogerEbert.com | `rogerebert.png` (official logo, white) | `★★★★` / % |
| `mdblist` / `mdb` | MDBList | `mdblist.png` | `90%` |
| `myanimelist` / `mal` | MyAnimeList | `myanimelist.png` | `/10` |
| `simkl` | SIMKL | `simkl.png` | `%` |
| anything else | raw source name | first-letter tile | raw value |

Rules: chip colour from `score` (≥75 green · ≥50 amber · else red), votes compact
(`1.2M`), whole chip links to the source `url` when present. Panel closes with
“Ratings via MDBList ↗ https://mdblist.com” attribution.

Fallbacks (no key / API down): show TMDB ★ (from TMDB `vote_average`) and IMDb
(if `imdb_id` resolved) with their icons + a one-line hint to add a free MDBList
key in Settings. Poster cards keep the single TMDB star — one MDBList call per
*detail page*, never per card (quota).

## Icons provenance (`shared-spec/rating-icons/`, PNG 512 + SVG)

SimpleIcons CDN (brand glyphs): imdb, rottentomatoes, metacritic (recoloured
brand yellow for dark UI), letterboxd, trakt, mdblist, myanimelist, simkl.
Official assets: TMDB apple-touch icon (themoviedb.org), RT Audience popcorn
(Wikimedia Commons “Rotten Tomatoes positive audience.svg”), RogerEbert.com
header logo SVG (rogerebert.com theme asset via web.archive.org, recoloured
white for dark UI). Brand marks belong to their owners; shown nominatively
next to each score.
