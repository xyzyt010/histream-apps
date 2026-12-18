# histream-apps

Current release: **v1.2.0** (Android APK + Linux/Windows desktop, tag `v1.2.0`).

Four editions planned around **one backend only — Simplex**
(`https://simplex.yellod.dpdns.org`): all catalog data, TMDB logos/cast,
collections, search, live TV, the 43-server embed/anime/self-hosted catalogue,
history/watchlist and the shared account come from Simplex and nothing else.
See [`shared-spec/architecture.md`](shared-spec/architecture.md) and
[`shared-spec/backend.md`](shared-spec/backend.md).

| # | App | Stack | Style | Status |
|---|---|---|---|---|
| 1 | [`apps/react-stremio`](apps/react-stremio) | React 19 + Vite, Electron, Capacitor | **Stremio v5** — official-style compact dock, scroll-away thin search bar, Board, Discover, proper Details page, YouTube-style player page, Live TV + native recorder | Active — Web, Linux/Windows, Android |
| 2 | [`apps/kotlin-nuvio`](apps/kotlin-nuvio) | Kotlin Multiplatform + Compose | **Nuvio mobile** — static compact icons-only dock, auto-advancing logo hero, inverted-white Play, YouTube-style player page | Active — Android, Linux/Windows |
| 3 | [`apps/rust-one`](apps/rust-one) | Rust + Slint + Skia | Histream One — custom native design | Baseline (phase-2 upgrade) |
| 4 | `apps/lvgl-one` | C/C++ + LVGL | Embedded / high-FPS native | Planned (phase 2) |

## Shared design rules (first two apps)

- **TMDB logo, simple and proper** — the official transparent TMDB mark next to a
  plain numeric score (e.g. `TMDB 8.4`). No star glyphs, no boxed rating tiles.
- **No description on Home** — heroes show the TMDB title-logo artwork, minimal
  meta (`Series • 2026 • 2 Seasons • PG-13 • TMDB 7.7`), Play/Details buttons and
  slide indicators only.
- **Minimal text elsewhere** — clean section titles, clean poster cards
  (title + year), no clutter badges.
- **Deep details** — title logo, age rating, clickable genre chips, episode
  stills/progress, franchise collection rails, **clickable cast opening full
  Person/filmography screens**, and More Like This.
- **Servers live only in the Player** — detail pages stay clean; all 43 Simplex
  servers (embeds, anime, EncDec, Home Server + My Server self-hosted) are
  switchable inside the player. Catalogue: [`shared-spec/servers.json`](shared-spec/servers.json)
  (generated from Simplex `embedServers.js`; Kotlin list regenerated with
  `scripts/gen_servers_kt.py`).

Screenshots: [`docs/screenshots/`](docs/screenshots/) — React board/detail/person,
Kotlin home/phone/detail, Rust home.

### v1.2.0 highlights

- **Android-first player pages** (both apps): 16:9 video pinned to the top on black, title/meta with `|` separators, server/stream switcher, description card, episodes, cast and More Like This below — no overlays on the video, hardware Back closes the player.
- **Fullscreen that works**: Nuvio's WebView rotates to landscape/immersive and restores on exit without recreating the player (no black screen); Stremio's iframe fullscreen uses a native black overlay with the same rotation.
- **Live TV**: Stremio channels open in the same player page with Record & save (native `Downloads/Simplex` saving on Android), Picture-in-Picture, Download, stream switching and relay retry. The Live Recorder module can be installed/uninstalled in Settings.
- **Ad blocking in depth**: request-level ad/tracker blocklists in Android WebView/Capacitor and Electron, popups disabled, in-page popunder/overlay stripping.
- **Navigation**: Stremio's Back never leaves the app (in-app route stack); Nuvio pops its own screen stack.
- **Versioned & updateable**: v1.2.0 everywhere; Settings/Profile shows the version with a GitHub-release update check.

## Build

CI (`.github/workflows/build.yml`) builds everything on every push and attaches
artifacts: web bundle, Electron AppImage/deb + Windows installers, Capacitor APK,
Kotlin APK + `.deb` + `.msi`, Rust Linux tarball + Windows `.exe` + Android build.
Tags `v*` publish a GitHub Release with all artifacts.

```bash
# React (web dev server)
cd apps/react-stremio && npm install && npm run dev
# Electron desktop:  npm run desktop:pack
# Android APK:       npm run build && npx cap sync android && cd android && ./gradlew assembleDebug

# Kotlin desktop (JDK 21 required)
cd apps/kotlin-nuvio
./gradlew :composeApp:run                                  # desktop app (NUVIO_PHONE_PREVIEW=1 for phone size)
./gradlew :androidApp:assembleDebug                        # Android APK (needs SDK 37)

# Rust (Slint + Skia)
cd apps/rust-one && cargo build --release
```

## Disclaimer

These apps host no media. Playback comes from the Simplex embed servers and
self-hosted libraries you control. Only access content you own or are authorised
to access. TMDB and other brand marks belong to their respective owners and are
shown nominatively.
