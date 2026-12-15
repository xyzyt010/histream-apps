# Scalable 4-App Suite Architecture

This repository is structured as a scalable 4-app native & cross-platform suite all powered by **one shared Simplex backend** (`https://simplex.yellod.dpdns.org`) and **one shared contract** (`shared-spec/`).

## The 4 Apps

| App | Directory | Stack | UI Inspiration | Platforms | Status |
|---|---|---|---|---|---|
| 1 | `apps/react-stremio` | React 19 + Vite + Electron + Capacitor | Stremio v5 | Web, Linux, Windows, Android | **Active (Primary Focus)** |
| 2 | `apps/kotlin-nuvio` | Kotlin Multiplatform + Compose | Nuvio Mobile | Android, Linux, Windows | **Active (Primary Focus)** |
| 3 | `apps/rust-one` | Rust + Slint + Skia (planned upgrade to `rust-slint`) | Custom Native | Linux, Windows, Android | **Baseline (Phase 2 Upgrade)** |
| 4 | `apps/lvgl-one` | C/C++ + LVGL (planned) | Embedded / High-FPS Native | Linux, Desktop, Embedded | **Planned (Phase 2)** |

## Shared Design Rules Across All 4 Apps

1. **Single Backend (`Simplex`):** All TMDB catalog data, logos, cast/person depth, collections, search, live TV, server embeds, self-hosted streaming, auth, history, and watchlist flow solely through `https://simplex.yellod.dpdns.org`.
2. **Clean TMDB Branding:** Always render the crisp transparent gradient TMDB logo (`shared-spec/rating-icons/tmdb.svg` / `tmdb.png`) alongside simple numeric scores (e.g. `8.4`), never boxed tiles or verbose score labels.
3. **No Description on Home:** Home hero shows TMDB artwork logo, minimal compact meta chips, CTA button(s), and slide indicators. Zero overview paragraphs on Home.
4. **Minimal Scannable Text:** Clean section headings without source tags, clean cards without cluttered corner badges.
5. **Deep, Interactive Detail & Cast:** TMDB title logo artwork, age rating, clickable genre chips, episode stills + progress, franchise collection rails, clickable cast opening full Person/Filmography screens, and More Like This recommendations.
6. **Player-Only Server Switching:** Detail pages stay clean; all 43 Simplex embed/anime/encdec/self-hosted servers are selectable directly inside the Player.
