# histream-apps

Three native editions of the **histream / simplex** streaming apps — same TMDB
backend (`histream.dpdns.org` / `simplex.yellod.dpdns.org`), same 16-server
catalogue and self-hosted library, three different stacks and UI styles:

| App | Stack | Style | Platforms |
|---|---|---|---|
| [`apps/react-stremio`](apps/react-stremio) | React 19 + Vite, Electron, Capacitor | **Stremio** (Board / Discover / Streams) | Web, Linux/Windows desktop, Android APK |
| [`apps/kotlin-nuvio`](apps/kotlin-nuvio) | Kotlin Multiplatform + Compose Multiplatform | **Nuvio** (floating pill nav, hero pager, inverted-white Play) | Android APK, Linux `.deb`, Windows `.msi` |
| [`apps/rust-one`](apps/rust-one) | Rust + Slint (Skia renderer) | **Histream One** — original custom design (left rail, violet→teal glass) | Linux/Windows binaries, Android (`.so` + APK via CI) |

Every edition ships the same feature set:

- **Home board** — trending hero spotlight + TMDB rows + your addons' catalogs as rows
- **Detail page** — ratings from **every agency via one MDBList call** (IMDb, TMDB,
  Rotten Tomatoes Critics + Audience, Metacritic, Letterboxd, Trakt, RogerEbert.com…)
  with the agencies' **official logo icons**, plus a **server dropdown**
  (the histream 16-embed catalogue in priority order + “My Server” self-hosted
  direct play) sitting next to **addon streams** (Direct Play / torrent / external)
- **Stremio addons** — paste any `…/manifest.json` (Cinemeta preinstalled;
  Torrentio/Comet/etc. work). Catalogs become rows; streams merge into Streams.
  TMDB → IMDb id resolution included (movie `imdb_id`, `tmdb:` prefixes, Cinemeta search).
- **Library sync** — Continue Watching + Watchlist + shared histream/simplex account
  (guest cookie on first run), episode/season pickers for series
- **Settings** — backend switcher (histream ↔ simplex ↔ custom URL), your own free
  MDBList key, account sign-in

Screenshots: [`docs/screenshots/`](docs/screenshots/) — React board/detail,
Kotlin home, Rust home, rating-icon set.

## Shared contract

[`shared-spec/backend.md`](shared-spec/backend.md) documents the API both servers
expose (`/api/tmdb?action=…`, `/api/media/*`, `/api/auth/*`, `/api/media/check`,
`/api/media/stream/…`). [`shared-spec/servers.json`](shared-spec/servers.json) is
generated from the web app's `embedServers.js` (priority order + URL templates).
[`shared-spec/ratings.md`](shared-spec/ratings.md) documents the MDBList wiring and
icon provenance. [`research/`](research/) holds the Nuvio/Stremio/addon-protocol
research notes and live protocol samples.

### Ratings (MDBList)

One aggregator call returns all scores — the apps never query five services:

```
GET https://api.mdblist.com/imdb/{movie|show}/{tt…}?apikey=YOUR_KEY
GET https://api.mdblist.com/tmdb/{movie|show}/{id}?apikey=YOUR_KEY   (fallback)
```

Apps first try your backend's `/api/media/ratings` proxy (set `MDBLIST_API_KEY` in the
server's `.env.local` — free key from mdblist.com → Preferences → API — and the apps
need **no key at all**, exactly like the TMDB proxy). If the proxy isn't configured,
paste a personal key in Settings instead; it's stored only on-device. Without either,
detail pages show TMDB + IMDb chips (with icons) plus a hint. Poster cards always
show only the TMDB score (one call per detail page — quota-friendly).

### Browser-origin note (React web build)

The histream API sends no CORS headers (its own web apps are same-origin). The
Electron build injects CORS headers for the known backends (see
`apps/react-stremio/electron/main.cjs`). For a hosted web build, either serve it
from the same origin as a backend or add this to the Next.js app's
`middleware.js`:

```js
export function middleware(req) {
  const res = NextResponse.next();
  if (req.nextUrl.pathname.startsWith('/api/')) {
    res.headers.set('Access-Control-Allow-Origin', '*');
    res.headers.set('Access-Control-Allow-Credentials', 'true');
    res.headers.set('Access-Control-Allow-Headers', 'Content-Type, Accept, Range');
    res.headers.set('Access-Control-Allow-Methods', 'GET,POST,DELETE,OPTIONS');
  }
  return res;
}
export const config = { matcher: '/api/:path*' };
```

Native apps (Kotlin/Rust) maintain their own cookie jars and are unaffected.

## Build

CI (`.github/workflows/build.yml`) builds everything on every push and attaches
artifacts: web bundle, Electron AppImage/deb + Windows installers, Capacitor APK,
Kotlin APK + `.deb` + `.msi`, Rust Linux tarball + Windows `.exe` + Android build.

Local quick starts:

```bash
# React (web dev server)
cd apps/react-stremio && npm install && npm run dev        # http://localhost:5174
# Electron desktop:  npm run desktop:pack
# Android APK:       npm run build && npx cap sync android && cd android && ./gradlew assembleDebug

# Kotlin desktop (JDK 21 required)
cd apps/kotlin-nuvio
./gradlew :composeApp:run                                  # desktop app
./gradlew :androidApp:assembleDebug                        # Android APK (needs SDK 37)

# Rust (Slint + Skia)
cd apps/rust-one && cargo build --release                  # ./target/release/histream-one
SLINT_BACKEND=skia ./target/release/histream-one           # default in-app
```

## Disclaimer

These apps host no media. Playback comes from the embed servers and addons you
configure, and from self-hosted libraries you control. Only install addons you
trust and only access content you own or are authorised to access. Brand logos
(IMDb, TMDB, Rotten Tomatoes, Metacritic, Letterboxd, Trakt, RogerEbert.com,
MDBList…) belong to their respective owners and are shown nominatively next to
each score.
