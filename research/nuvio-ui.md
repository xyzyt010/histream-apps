# Nuvio App UI — Replication Research Report

_Researched 2026-12-14 for an inspired-by Kotlin Compose app with its own backend. This report records **specs/measurements** (colours, sizes, layout structure) so the new app can look similar in spirit; it is not a copy of Nuvio's code, assets, fonts, or branding. Note the upstream repo is GPL-3.0 — do not lift code/assets from it into a differently-licensed project without legal review._

## 0. Sources & method

| Source | What was used |
|---|---|
| `https://nuvio.tv/` (Next.js site) | Rendered copy/strings in the page JS chunk, 4 CSS bundles (`--nv-*`/`--nu-*` tokens, fonts), `theme-color` meta, OG image |
| `https://github.com/NuvioMedia/NuvioMobile` (default branch **`cmp-rewrite`**, HEAD `6ae08514ce0bbc2cef23fd3263691d74188f4b57` at research time) | README (raw), public GitHub API tree (2,950 paths, not cloned), and individual raw files via `raw.githubusercontent.com` for theme/layout specs: `core/ui/Theme.kt`, `ThemeColors.kt`, `Tokens.kt`, `ShelfComponents.kt`, `NavigationBar.kt`, `FloatingNavigationBar.android.kt`, `features/home/**`, `features/details/components/{DetailHero,DetailActionButtons,DetailMetaInfo}.kt`, `features/streams/{StreamsScreen,StreamCard,StreamBadgeChip,ProviderFilterRow}.kt`, `features/player/{PlayerControls,PlayerControlActions,PlayerTimeline,PlayerBadges,PlayerLayout,skip/SkipIntroButton,PlayerPlaybackOverlays}.kt` |
| Screenshots on nuvio.tv | Downloaded to `research/nuvio/` (see §1). All four are labelled "fictional" previews using public-domain posters (per site copy) — composition/layout is representative, artwork/title text is not real catalogue data |

Verified vs. inferred is flagged throughout: **[verified]** = read in source/CSS or measured in a file; **[screenshot]** = observed in a downloaded preview only.

## 1. Downloaded reference images

Directory: `/home/ubuntu/histream-apps/research/nuvio/`

| File | Size (px) | Source URL | Content |
|---|---|---|---|
| `phone-home-fictional.webp` | 852×1847 | `https://nuvio.tv/assets/screens/phone-home-fictional.webp` | Phone home: hero carousel, Continue Watching, Popular-Movies row, floating pill nav |
| `phone-library-fictional.webp` | 852×1846 | `https://nuvio.tv/assets/screens/phone-library-fictional.webp` | Phone library ("Simkl Watchlist"): segmented pills, chips, poster rows, "in library" check badges |
| `wide-hero-fictional.webp` | 1672×941 | `https://nuvio.tv/assets/screens/wide-hero-fictional.webp` | **TV app** (separate codebase, see §9): left icon rail, poster rows, blue focus ring |
| `wide-profiles-fictional.webp` | 1658×949 | `https://nuvio.tv/assets/screens/wide-profiles-fictional.webp` | TV profile picker on dark-teal mesh background |
| `og-home.jpg` *(extra)* | 1200×630 | `https://nuvio.tv/og/home.jpg?v=xuycjm` | Website hero/OG: logo + headline over overlapping phone & TV mockups |
| `nuvio-app-logo-wordmark.webp` *(extra)* | 434×138 | `https://nuvio.tv/assets/nuvio-app-logo-wordmark.webp` | Logo wordmark only (transparent) |

## 2. Distribution (Android + iOS + desktop + TV) **[verified]**

From README + nuvio.tv platform tabs + GitHub org repo list (`NuvioMedia`):

- **Android phone:** Google Play (`com.nuvio.app`) and direct APKs from GitHub Releases (`androidApp-full-{arm64-v8a,armeabi-v7a,x86,x86_64}-release.apk`; latest release at research time: `1.0.1`).
- **iPhone/iOS:** **not** on the App Store — sideload via AltStore/SideStore by adding the source URL `https://raw.githubusercontent.com/NuvioMedia/NuvioMobile/cmp-rewrite/store.json` (beta: `store-beta.json`); an `.ipa` ships in the same GitHub release. Website copy states "TestFlight unavailable right now".
- **Desktop:** separate repo `NuvioDesktop` — Windows/macOS/Linux, explicitly **alpha/beta, testers only** ("intended for testing, not daily use" per nuvio.tv).
- **Android TV / Google TV:** separate repo `NuvioTV` ("Official Nuvio Android TV Repository"), D-pad-first interface.
- **Samsung Tizen / LG webOS TVs:** separate repo `NuvioTVSmart` (+ wrapper repos `NuvioTVWebOS`, `NuvioTizen`, `NuvioTVTizenBrew`, and an installer app) — Nuvio Web wrapped for the TV OS.
- **Web:** site links a `NuvioWeb` releases page and mentions a web dashboard for managing library/progress (GitHub API returned a 301 for that repo name at research time — treat existence/URL as unconfirmed).
- **Mobile codebase:** Kotlin Multiplatform + Compose Multiplatform shared UI (`composeApp`), with `androidApp`, `iosApp`, and `desktopMain` source sets; GPL-3.0.

For the new app only the **Android phone/tablet Compose** behaviour is in scope below; TV/desktop/web variants exist but are different layouts/codebases — don't conflate them (notably the wide-hero screenshot and its blue focus accent are the TV app, not mobile).

## 3. Colour system (mobile app) **[verified]**

The mobile app is **dark-only** in practice: `Theme.kt` always builds a `darkColorScheme(...)` (there is no light scheme) and forces `fontScale = 1f` (§4). "Theme" in Nuvio = choice of **accent palette**, 12 built-ins + a custom HSV picker. **Default is `WHITE`** (`LocalAppTheme = AppTheme.WHITE`, `NuvioTheme(appTheme = AppTheme.WHITE)`), i.e. a monochrome white-accent look — this matches the phone screenshots (white pills/progress/badges).

### 3.1 Default palette — WHITE (use this for a faithful default look)

| Token | Hex |
|---|---|
| `primary` / accent (`secondary`) | `#F5F5F5` |
| `secondary` (accentStrong/variant) | `#E0E0E0` |
| `onPrimary` / onAccent | `#111111` |
| `primaryContainer` / focusBackground | `#303030` |
| `focusRing` | `#FFFFFF` |
| `background` | `#0D0D0D` (pure `#000000` if AMOLED mode on) |
| `surface` (backgroundElevated) | `#1A1A1A` |
| `surfaceVariant` (backgroundCard) | `#222222` |
| `onBackground` / `onSurface` / textPrimary | `#F5F7F8` |
| `onSurfaceVariant` / textMuted | `#969CA3` |
| textSecondary | `#B8BEC5` |
| `outline` / borderDefault | `#252A2A` (borderSubtle = same @ 55% alpha; borderStrong `#3A4040`) |
| `error` / danger | `#E36A8A`, onError `#FCE5EC` |
| success / warning / info | `#66BB6A` / `#FFC857` / `#42A5F5` |
| Player: controls bg / timeline track / timeline fill / buffering | black @ 72% / white @ 30% / accent / accent |
| Parental-guide surface | `#5D1F1F` |
| Shimmer / skeleton overlays | white @ 10% / white @ 6% |

Selected nav surfaces are `accent @ 15%` (see §6.1) — with WHITE accent that reads as a dark-grey oval on the translucent bar in screenshots.

### 3.2 All built-in accent palettes (from `ThemeColors.kt`) **[verified]**

Each palette only changes accent/gradient/focus tint + a *tinted* near-black background trio. `onAccent` is `#111111` on the light accents, white on dark ones.

| Theme | Accent (secondary) | Variant | Accent gradient | Background / Elevated / Card |
|---|---|---|---|---|
| **Gold** | `#E8A91C` | `#9A6200` | `#8A5700 → #E8A91C → #FFF1A8 → #FFD45C → #9A6200` | `#0F0E0B` / `#1D1A14` / `#262116` |
| **Jade** | `#22D37C` | `#0BBF9A` | `#7BF08D → #22D37C → #0BBF9A` | `#0B0F0D` / `#141D18` / `#16251D` |
| **RoseGold** | `#EC70A9` | `#B75AFF` | `#B75AFF → #EC70A9 → #FFB37A` | `#100C0F` / `#1F161D` / `#281A24` |
| **ArcticBlue** | `#3185F5` | `#4D55E8` | `#4DE3FF → #3185F5 → #4D55E8` | `#0B0E14` / `#141A24` / `#161E2A` |
| **Graphite** | `#AAB2BE` | `#687381` | `#F3F5F7 → #AAB2BE → #687381` | `#0C0D0F` / `#17191D` / `#20242A` |
| **Crimson** | `#E53935` | `#C62828` | (solid) | `#0D0D0D` / `#1A1A1A` / `#241A1A` |
| **Ocean** | `#1E88E5` | `#1565C0` | (solid) | `#0D0D0F` / `#1A1A1A` / `#1A1F24` |
| **Violet** | `#8E24AA` | `#6A1B9A` | (solid) | `#0D0D0F` / `#1A1A1A` / `#1F1A24` |
| **Emerald** | `#43A047` | `#2E7D32` | (solid) | `#0D0D0D` / `#1A1A1A` / `#1A241A` |
| **Amber** | `#FB8C00` | `#EF6C00` | (solid) | `#0F0D0D` / `#1E1A1A` / `#24201A` |
| **Rose** | `#D81B60` | `#C2185B` | (solid) | `#0D0D0D` / `#1A1A1A` / `#241A1F` |
| **White (default)** | `#F5F5F5` | `#E0E0E0` | (solid) | `#0D0D0D` / `#1A1A1A` / `#222222` |

Gradients are applied to selected nav icons and to the player timeline fill via a gradient mask/brush (`accentBrush()`); focus rings use each palette's `focusRing` (e.g. Gold `#FFD45C`).

### 3.3 Website colours (nuvio.tv) — related but *different* from the app **[verified in CSS]**

Don't copy these into the app palette by mistake: web dark bg is `#121212` (app: `#0D0D0D`), and the web has light mode the app lacks.

- Light: bg `#FBFBFD`, panel `#FFFFFF`, panel-raised `#F3F4F8`, fg `#090A0E`, action `#090A0E`, action-fg `#FBFBFD`, line `rgba(9,10,14,0.11)`.
- Dark (`.dark` / `--app-bg`): bg `#121212`, secondary/panel `#191919`, panel-raised `#222222`, fg/stage-fg `#F6F7F9`, action `#F6F7F9`, action-fg `#121212`, line `rgba(255,255,255,0.10)`.
- "Stage" (hero/marketing bands): `#07080B`, raised `#0E1015`, fg `#F6F7F9`.
- `theme-color` meta: `#fbfbfd` (light) / `#121212` (dark).
- Brand mark: the play-triangle logo uses a blue→purple→pink gradient. Pixel-sampled from `og-home.jpg` (JPEG, approximate only): `#356CC7` / `#4C56DA` (blue) → `#9B5CE1` / `#A557F9` / `#B853EF` (purple-magenta). No source hex for the gradient was found in CSS/README.
- Screenshot pixel check: phone screenshots' corners/background measure `#0C0C0C`–`#0D0D0D`, consistent with app bg `#0D0D0D` (JPEG/WebP noise aside).

## 4. Typography **[verified]**

- **Family: JetBrains Sans**, weights **Regular 400 / SemiBold 600 / Bold 700 only** (web ships the same three `.woff2`; app ships three `.ttf`). No Medium/MediumItalic/ExtraBold files — "Black"weight requests in code fall back to Bold. Web additionally uses **JetBrains Mono** for code/labels; the app type scale does not use a mono face.
- **System font scale is locked**: the theme provides `Density(fontScale = 1f)`, so accessibility font scaling is ignored in-app. (Flagging as a behaviour to consciously accept/reject in the new app.)
- Type scale (sp / line-height sp), all JetBrains Sans:

| Token | Size/LH | Token | Size/LH |
|---|---|---|---|
| labelXs | 11/14 | bodyLg | 16/22 |
| labelSm | 12/15 | titleSm | 18/22 |
| bodySm | 13/18 | titleMd | 22/26 |
| bodyMd | 14/20 | titleLg | 28/32 |
| bodyApp | 15/22 | headline | 26/30 |
| displaySm | 32/36 | pageDisplay | 38/42 |
| displayMd | 48/52 | | |

- Letter-spacing: pageDisplay `-1.2sp`, headline `-0.8sp`, label `+0.8sp`, otherwise 0.
- Material 3 mapping used by components: displayLarge→pageDisplay(38, Bold), headlineLarge→headline(26, SemiBold), titleLarge→titleSm(18, SemiBold), titleMedium→bodyLg(16, SemiBold), bodyLarge→bodyApp(15), bodyMedium→bodyMd(14), labelLarge→bodyMd(14, SemiBold), labelMedium→labelSm(12, SemiBold, +0.8 tracking). Several components override sizes inline (noted per screen below).

## 5. Shape, spacing, motion tokens **[verified]**

From `Tokens.kt` (the single source components pull from):

- **Radius:** xs 4, sm 6, md 8, **lg 12**, xl 16, xxl 24, full 999dp. Semantic: `card = 24`, `compactCard = 12`, `sheet = 24`, `dialog = 28`, `button = 16`, `chip = full(pill)`, `poster = 12`, `avatar = full`, `playerPanel = 24`.
- **Component overrides (common, screenshot-faithful):** hero bottom corners **28dp** (home + detail reserved space), big pill CTAs **40dp** ("View Details", detail Play — effectively pill at their heights), stream cards **12dp**, stream badges **6dp**, filter chips **16dp**, skip button **16dp**, resume banner **18dp**, nav bar **full pill**.
- **Spacing scale:** 0, .5, 1…96dp (1,2,3,4,5,6,7,8,10,12,14,16,18,20,22,24,28,32,36,40,48,56,64,72,80,96). Semantic defaults: screenHorizontal **16dp**, screenTop 10, screenBottom 18, sectionGap 24, listGap 12, railGap 14, cardPadding 18 (compact 14), dialog/sheet padding 20, controlGap 8, playerOverlayPadding 24.
- **Home section horizontal padding is responsive** (overrides the 16dp default): `<768dp → 16`, `≥768 → 24`, `≥1024 → 28`, `≥1440 → 32`. **[verified]**
- **Poster defaults (user-adjustable in-app):** width **126dp**, height 189dp (aspect 0.675 ≈ 2:3), corner radius **12dp**. Landscape variant: width = portrait width × 180/110 (≈206dp at default), aspect 1.77 (16:9). Poster title below art (bodyMd 14, 1 line), year/detail below that (labelSmall, muted). Shelf row item spacing **10dp**, header-to-row gap 10dp (controlGap 8 + 2). **[verified]**
- **Border:** hairline 0.5dp, thin 1dp, medium 2dp. **Elevation:** flat 0 / raised 2 / modal 8 / overlay 12 / playerControls 4.
- **Icons:** xs 12, sm 16, md 20, lg 24, xl 32, xxl 40dp.
- **Motion:** fast 150ms, normal 220ms, sheet enter 300 / exit 250, slow 400, cinematic 700; standard easing `CubicBezier(0.2,0,0,1)`.
- **Breakpoints (`Tokens`):** largePhone 420, tablet 600, largeTablet 840, desktop 1024, playerWide 1280dp. ⚠️ Components use their own cut-offs too (home hero: 600/840/1200; streams tablet layout: ≥768dp; home padding: 768/1024/1440) — replicate per-component, not one global breakpoint.

## 6. Navigation chrome: floating pill bottom bar (phone) vs icon rail (TV)

### 6.1 Phone/tablet — floating pill bottom navigation **[verified]**

4 tabs: **Home, Search, Library, Profile** (Profile tab can show the user's avatar image instead of an icon) **[verified tab enum + screenshot]**.

- Detached floating pill, centred, **max width 400dp** (Android impl), full-pill radius, sits above content with bottom padding = system nav inset + extra + 8dp.
- Horizontal inset **28dp** when labels shown → **58dp** when labels collapse on scroll (common impl: 28→58; Android "jelly" impl: `58 − 30×labelFraction`).
- Bar fill: `#1C1C1E` at **55% alpha with blur-through (Haze, blurRadius 24dp)** when a backdrop is supplied, else 82% alpha; Android impl uses a glass surface + animated "jelly" selected pill with accent glow.
- Height: ~**64dp with labels** (48dp track + 16dp label allowance), collapsing to **48dp icons-only**; item icon 28dp (24dp compact), label 11sp (labelXs), selected label SemiBold, unselected muted `#969CA3`.
- Selected state: pill-shaped highlight `accent @ 15%` behind the item; selected icon tinted white with the accent gradient masked in. On the WHITE default theme this renders as the near-black oval seen in screenshots.
- Labels **fade/slide away while scrolling** (labelFraction 0–1, 300ms), bar narrows accordingly. An optional older "classic" flat bar (icon row + top divider, no labels) also exists in code as a setting.
- Content gets bottom padding so lists clear the floating bar (e.g. stream list reserves `nuvioSafeBottomPadding(80dp)` at the end).

### 6.2 TV/wide — left icon rail **[screenshot]**

In `wide-hero-fictional.webp` (TV app): narrow left vertical rail, icons only (home/compass-discover/search/library/settings gear), selected home icon accent-blue, generous vertical spacing, content starts to its right. The mobile codebase has the concept of a "vertical bar" inset (`LocalVerticalBarPadding`, `withVerticalBar()`) that pads wide layouts, but the screenshot's rail+blue-focus styling is the separate NuvioTV app — for a phone/tablet Compose app, bottom pill (§6.1) is the pattern to copy; use a rail only if targeting TV/tablet-D-pad form factors.

## 7. Screen-by-screen layout

### 7.1 Home **[verified + screenshot]**

A single `LazyColumn` (zero screen padding; sections pad themselves): **Hero → Continue Watching (+Upcoming) → catalog/collection shelves** in user-configurable order. Empty states are centred cards (title + message + optional Retry pill).

**Hero carousel (top, full-bleed):**

- Infinite-looping `HorizontalPager` (custom gesture layer, 16% width-swipe or 300dp/s velocity to turn), **auto-advance every 8000ms** when visible, cross-fade/parallax between pages (background translateX −5.5% of width × offset, content −18%, background scale 1.14, scroll parallax 0.3, overscroll-stretch zoom).
- Container clipped with **bottom corners 28dp** only.
- Height: phone = min(viewport×0.82 …) clamped **360–760dp** (width-based fallback `width×1.16`); ≥600dp: `w×0.58` clamp 320–380; ≥840dp: `w×0.46` clamp 340–420; ≥1200dp: `w×0.42` clamp 360–440.
- Background: banner/backdrop image, `Crop`, scale 1.08–1.14, vertical gradient scrim from bg@2% → 12% → 34% → 78%, plus a bottom fade strip (170–220dp by breakpoint) to solid background.
- Content block anchored **bottom-centre on phone, bottom-start on tablet**:
  - Logo image (if available) at **62% of content width, aspect 2.6, max-width 480dp** (tablet: 54–58%, max 520–640dp), else title text `displaySmall`, Black/Bold, centred (phone) / start (tablet), ≤2 lines.
  - 12dp gap, then meta row(s): `Type • Genre • Year • Runtime` in labelLarge SemiBold white (dots are 4dp circles @70%), IMDb rating appended as "IMDb ★x.x" with the number in IMDb yellow; optional second row for badges/language/MDBList ratings row.
  - Phone only: **"View Details" pill** — inverted colours (`onBackground` fill `#F5F7F8`, `background` text), radius **40dp**, padding **28×12dp**, text titleMedium Bold, 14dp below meta.
  - 12dp gap, then **dot indicators**: 8dp tall pills, inactive width 8dp @35% alpha, active width animates 8→32dp @92% alpha, 8dp spacing, tappable. (Exactly as in `phone-home-fictional.webp`.)

**Continue Watching row:** shelf header (below), landscape 16:9 cards (default ≈206dp wide, radius 12dp) with: bottom-left stacked `Type` (9–10sp) / title (12–14sp, SemiBold) / year (9–10sp) over a bottom scrim; top-right status badge ("1h 2m left", radius 4dp, black translucent bg, 8–10sp white Semibold); bottom progress pill — 3dp tall, inset 8–9dp sides / 3–4dp bottom, track black@30%, fill accent, full-width-of-card (§7 note: fill is `fillMaxWidth(fraction)` inside a card-width track inset by padding). A wide-card variant (art left, text right, progress + "%" label) exists for some styles.

**Catalog shelves:** header row = section title (`titleLarge` 18sp SemiBold, textPrimary) with a 40dp square "view all" button (radius 16dp tokens `Radius.xl`, surface fill, muted chevron-right icon) at the right — in screenshots this appears as a dark circle with `>`. Rows are horizontal `LazyRow`s (10dp item spacing, bleeding to screen edges with section padding as first/last content padding). Poster card: art 126×189dp radius 12dp, title ≤1 line below (14sp), release year below (12sp muted); watched/in-library badges overlaid on art (screenshot: white circle w/ dark check at top-right).

### 7.2 Library (phone) **[screenshot]**

From `phone-library-fictional.webp` (library screen code itself was not deep-read; treat as visual spec):

- Large page title ~38sp Bold ("Simkl Watchlist") at 16dp inset, small 4-square grid/view-toggle icon top-right.
- Segmented toggle: two full-pill chips ("Saved" = outlined light, "Cloud" = dark fill/muted text), ~36–40dp tall.
- Sort dropdown chip: dark pill with "Tracker order ⌄".
- Sections ("Watching", "Plan to Watch") as 22–26sp SemiBold headings with a circular `>` button at right; horizontal poster rows (126dp art, radius ~12dp, title+year below, white check-circle badge top-right on library items).
- Same floating pill nav with Library selected.

### 7.3 Detail page (movie/series) **[verified]**

`LazyColumn`, hero first, then configurable sections (ACTIONS, OVERVIEW, EPISODES, CAST, TRAILERS, PRODUCTION, COMMENTS, DETAILS, COLLECTION, MORE_LIKE_THIS — grouped into tabs when more than one group is configured; mobile default flow is one stacked list).

**Hero:**

- Height: phone `(width × 1.33)` clamped **420–760dp**; tablet `(width × 0.42)` clamped 300–420dp (a separate two-pane `TabletDetailHero` exists for large widths).
- Backdrop `Crop` at scale 1.08 with scroll parallax (translateY = scroll×0.5), overscroll stretch; optional **autoplaying muted trailer** cross-fades over the backdrop (300ms), tap toggles mute, mute icon white 22dp (phone) at top-right @72% alpha.
- Bottom gradient scrim stops: transparent → bg@4% (16%) → 14% (32%) → 34% (50%) → 62% (68%) → 84% (84%) → solid bg (100%), strip height 320dp phone / 360dp tablet.
- Bottom-centre content: logo **60% width (max 560dp), 80dp tall** (tablet 56% / 72dp), else display title centred; 8dp gap; genres (max 3, joined " • ") bodyMedium muted centred. (Phone home hero is centred like this; detail hero keeps logo+genres centred at all phone sizes.)

**Actions row (first section under hero):** **[verified]**

- Container max-width **420dp phone / 520dp tablet**, height **52dp phone / 56dp tablet**, left-aligned row, 12dp gaps.
- **Play button:** `weight(1f)` (fills remaining width), shape **40dp**, inverted fill (`onBackground` `#F5F7F8` when enabled, `background` text; disabled → `surfaceVariant` fill + 38%-alpha text and label switches to "Playback unavailable"). Content: play icon 18dp (20dp tablet) + 8dp spacer + label `titleSmall` (18sp). Long-press = manual stream picking.
- **Secondary actions:** 52dp **circles** — an expandable "•••" (`MoreHoriz`, rotates 90° when open) reveals Watch/Unwatch (check-circle), Save/Add-to-library (bookmark/plus), and Shuffle items with a 240ms expand/fade/scale (0.86→1) animation; active state inverts to `onBackground` fill, inactive is translucent `surfaceVariant`; icons 21dp; haptic tick on each tap. If shuffle is active it pins permanently next to Play.

**Overview (`DetailMetaInfo`):**

- Meta flow-row (14dp/8dp gaps): release line and runtime in `titleMedium` Bold; age-rating badge (6dp radius, 8×4dp padding, outlined); IMDb rating (label + yellow number); user's own star rating widget.
- Optional horizontally-scrolling external-ratings row (MDBList etc.).
- Director / Writer as label–value rows; description expandable from 3 lines, bodyMd with 22sp line height.

**Episodes (series):** season-based episode list (card styles configurable) — click episode → streams; long-press actions. (Episode card internals not deep-spec'd here.)

**Remaining sections:** Cast rail, Trailers rail, Production companies, Trakt comments, Additional-info (label/value list), Collection & "More like this" poster rails — all using the same shelf header (18sp title) + 126dp poster cards as §7.1. A floating header overlay appears on scroll (DetailFloatingHeader).

### 7.4 Streams / addons screen **[verified]**

This is the "pick a source" screen reached from Play. Mobile layout, top → bottom (all on solid app background, or over a cinematic backdrop — below):

```
┌─────────────────────────────────────┐
│ ←(40dp circle)                      │  back, top-left overlay
│        [logo 80dp | title]          │  hero block 140dp
│  [Resume from 42% ▓▓▓ banner]       │  optional
│  ⟳ All | AddonA | AddonB …          │  provider filter chips (scroll-x)
│  Addon Group Name        fetching…  │  section header (only when filter=All)
│  ┌───────────────────────────────┐  │
│  │ [badges]            [logo]    │  │
│  │ Stream Name 14sp Bold  addon  │  │
│  │ subtitle 12sp muted           │  │
│  └───────────────────────────────┘  │
│  … cards, 10dp apart …              │
└─────────────────────────────────────┘
```

- **Back button:** 40dp circle, `background @45%` fill, top-start, 12dp start inset (top inset 8dp, or 52dp under native-tab-bar hosts).
- **Hero block (movie):** 140dp tall, centred: logo image 80dp tall / 85% width if available, else title text 28sp Black, tracking −0.5sp, centred, ≤2 lines.
- **Hero block (episode):** 220dp tall area with episode artwork; content bottom-aligned at 16dp inset: episode badge `S1 E2` style text 14sp Bold in **accent**, episode title 24sp Bold, show title 13sp Medium muted. In *cinematic* mode the whole screen background is the (feathered) artwork with a black@34% scrim, and unwatched-episode thumbnails are blurred 18dp; otherwise a lighter header treatment with gradient fade to bg.
- **Resume banner (optional):** radius **18dp**, fill `surface @72%` (backdrop-blurred), padding 14×10dp, text "Resume from 42%" / "Resume from 12:34" in labelLarge SemiBold; 12dp screen inset, 4dp vertical.
- **Provider/addon filter row:** horizontally scrolling, 12×8dp padding, 8dp gaps. First chip = refresh (icon-only, spinning while loading), then "All" + one chip per addon (only groups with streams/loading). Chips: height 36dp, radius **16dp**, horizontal padding 14dp, label 14sp (selected: Bold on accent fill; unselected: SemiBold on `surfaceVariant@60%`), press scale 0.96. Selected filter hides group headers and scrolls list to top.
- **List:** `LazyColumn`, 12dp horizontal/vertical content padding, **10dp gap** between cards (spacer after each), bottom spacer clears floating nav.
  - **Group headers** (shown only when filter = All): addon name 14sp Bold @90% with right-aligned shimmering "Fetching…" in accent while that addon loads; if an addon has multiple sources, a sub-header per source (12sp SemiBold, muted, 12×6dp padding).
  - **StreamCard:** full-width row, `heightIn(min=68dp)`, radius **12dp**, padding **14dp**, elevation 2dp soft shadow; default fill **white @5%** on dark; *current/outlined* state = accent @12% fill + 1dp accent@52% border. Contents:
    - Optional **badge row on top** (setting: `TOP` or `BOTTOM` placement; 6dp gap below / 5dp above respectively).
    - **Name:** 14sp Bold / 20sp line height, 1 line ellipsis (debrid-cached streams may append " - <Provider> Instant" in same style, animated in).
    - **Subtitle:** the stream `description` text, 12sp/18sp, muted, 2dp below name.
    - **Right rail (optional setting):** addon logo 28dp (radius 6dp) with addon name in 10sp muted beneath, 12dp from text. This is the de-facto "server/addon" identifier on the card.
  - **Badges** (in a horizontally-scrollable row, 4dp gaps — quality info is *not* hard-coded chips, each source supplies its own):
    - *Image badges:* source-provided badge images (this is where 4K/HDR/DV/codec/audio tags normally come from — the app *derives* matches by regex rules over filename/stream text incl. parsed resolution/quality/codec/HDR/audio, then renders the matched badge **images**). Chip: height **20dp**, radius **6dp**, image height 16dp, width 34–92dp, padding 3×2dp; optional filled background from source `tagColor` and/or 1dp border from `borderColor`.
    - *Label badges:* text badges in the source's own colours (or surfacePopover/textPrimary fallback), height 20dp, radius 6dp, 6dp horizontal padding, 12sp Bold.
    - *File-size badge:* "SIZE 1.4 GB" style — height 20dp, radius 6dp, `surfacePopover` fill, 1dp subtle border, 6dp padding, 12sp Bold. Toggleable in settings.
  - **Play action: there is no Play button on the card.** Tapping anywhere on a selectable card starts playback (internal player, resume position applied). Unsupported torrent cards tap → toast. **Long-press** (only for playable/external/debrid-candidate streams) opens a bottom sheet: stream name (titleLarge) + subtitle, then rows *Copy link*, *Open in internal/external player*, *Download file*.
  - Tablet (≥768dp) uses a two-pane `TabletStreamsLayout` (hero/repo details left, list right) — same cards/filters.

### 7.5 Player **[verified]**

Full-screen video with auto-hiding overlay controls over gradient scrims (top 160dp black@70%→transparent; bottom 260dp transparent→black@80%).

- **Current (default, non-legacy) layout:**
  - *Top-right toolbar only:* switch-engine (SwapHoriz), watch-party (Groups, accent when active), lock/unlock, close (X, 48dp). Title is **not** at the top in this layout.
  - *Centre controls:* `Replay10` / Play-Pause (custom icons; spinner while buffering) / `Forward10` in a row — bare icons, no button circles/backgrounds; phone metrics: play icon **34dp**, side icons 26dp, gap **56dp**, paddings 13/10dp (scales up: ≥768dp 38dp/72dp gap; ≥1024dp 42dp/88dp; ≥1440dp 44dp/112dp). Vertically centred, lifted by `centerLift` (10dp phone) / enough to clear the bottom stack on short screens.
  - *Bottom stack* (20dp horizontal padding on phone, safe-area aware), in order:
    1. Title 18sp Bold (titleLg token overridden by metrics; scales 18→28sp by width), episode line `S1 • E2 Title` 14sp white@90%, **player badges** (smaller image chips: height 17dp, image 13dp, width 28–78dp, radius 6), release-info line 12sp white@68%.
    2. Chapter title line (if chapters exist).
    3. **Timeline:** custom slider, no thumb; track height **6dp, grows to 10dp while scrubbing**; track white@30%, buffered portion accent@35%, played portion accent brush/gradient; chapter ticks 2dp black@60%; touch height 48dp, visual height 24dp. Time text is *not* beside the slider in this layout (runtime sits at the right of the action row).
    4. **Action row:** horizontally scrollable, first **5 actions visible** + chevron expander when more; buttons are bare 48dp `IconButton`s, icons 24dp (Next-episode 40dp); order: Next Episode (SkipNext) → Subtitles → Audio → Chapters (Toc) → Sources → Episodes → Speed → Aspect/Resize → External player → Stream info → Video settings → Submit intro. Runtime/elapsed clock (tap toggles remaining) right-aligned, bodyMd+2sp, white@90%.
  - **Skip button:** bottom-start, above the bottom stack (aligned with slider edge padding); card fill `#1E1E1E @85%`, radius **16dp**, padding 18×12dp, SkipNext icon 20dp + label 14sp ("Skip Intro"/"Skip Recap"/"Skip Outro"/"Skip to Post-Credits"…), with a 3dp progress bar under the card that drains over **10s** and auto-hides the button when controls are hidden.
  - **Next Episode card:** bottom-end counterpart to Skip (thumbnail/title/countdown autoplay UI) — exists, specs not deep-read.
  - **Opening overlay:** full-screen artwork + logo + title + back while loading/resolving; gesture overlays give volume/brightness/seek feedback; locked state shows a centred lock affordance.
- **Legacy layout (setting):** title block top-left (title 18sp Bold, episode line, stream name + provider italic), circular black@35% icon buttons top-right (flag/swap/groups/lock/build/back), same centre controls, and a bottom `ProgressControls` block (slider + time pill + action pills). If in doubt, replicate the current default above.

### 7.6 Profiles & other screens **[screenshot]**

- **Profile picker (TV):** centred logo, "Who's watching?" (~48sp) + muted subtitle, row of circular avatars; selected profile gets a thick white ring + gold star badge and gold "PRIMARY" caption (TV app's gold-accent theme echo). Background is a dark teal-green mesh gradient (`#024945`→near-black sampled) — the mobile app has a matching `ProfileMeshBackground` concept.
- **Search/Library/Profile tabs** reuse home shelf/poster components; library screenshot in §7.2.

## 8. Website (nuvio.tv) — for reference/marketing parity only

- Fonts: JetBrains Sans (400/600/700 `.woff2`) + JetBrains Mono. Page bg light `#FBFBFD` / dark `#121212`; dark "stage" hero band `#07080B`.
- Layout tokens: gutter 20dp→32dp (≥640px)→48dp (≥1024px), max width **78rem (1248px)**, stage radius `clamp(1.25rem, …, 2rem)`, phone-bezel radius `clamp(0.75rem,…,1.375rem)`, screen radius `clamp(0.4rem,…,0.875rem)`, pill 9999px.
- Page structure: centred hero ("Built for every screen you watch on.") with download CTA over overlapping phone+TV mockups → platform tabs (Phone / TV / Desktop / webOS) with per-platform download buttons → feature sections (profiles, ExoPlayer/mpv playback with animated skip-intro demo, library sync) with device-framed screenshots → services grid (Trakt, Simkl, TMDB, MDBList, Jellyfin/Emby/Plex, IntroDB…) → open-source/supporters → closing CTA on stage background. Footer disclaimer: "Nuvio does not host, store or provide any media" / GPLv3.

## 9. Translation cheat-sheet for the new Compose app

Suggested default (WHITE-palette mobile look), all **dark scheme**:

```
primary            = #F5F5F5   onPrimary        = #111111
primaryContainer   = #303030   secondary        = #E0E0E0
background         = #0D0D0D   onBackground     = #F5F7F8
surface            = #1A1A1A   onSurface        = #F5F7F8
surfaceVariant     = #222222   onSurfaceVariant = #969CA3
outline            = #252A2A   error            = #E36A8A
```
Shapes: poster/compactCard 12dp, button 16dp (40dp for hero-scale CTAs), card 24dp, sheet 24dp, dialog 28dp, chip pill, badges 6dp, hero bottom 28dp, nav pill.
Type: JetBrains Sans 400/600/700 with the §4 scale; screen padding 16dp (24/28/32 at ≥768/1024/1440), section gap 24dp title→row 10dp, shelf spacing 10dp.
Chrome: floating pill nav (§6.1) with blur; hide labels on scroll.
Hero: auto-advancing pager (8s), bottom-anchored logo+meta, inverted pill CTA + elongating dots.
Detail: tall hero (1.33×width), inverted 52dp Play (40dp radius) + 52dp circular secondary actions behind "•••".
Streams: grouped cards (12dp radius, white@5%), source image/label/size badges (20dp tall, 6dp radius, top *or* bottom), addon logo+name right rail, filter chip row (36dp/16dp radius); **tap card = play, long-press = actions sheet**.
Player: centre bare-icon transport, bottom title→badges→gradient timeline→first-5-actions row, bottom-start skip card (16dp radius, 10s drain).

### Caveats / things not to over-copy from screenshots

1. Screenshots are **fictional composites** (public-domain posters, invented titles) — layout is faithful, content is not.
2. `wide-hero-fictional.webp` is the **TV app**: left icon rail, blue focus ring — not the mobile/tablet layout (mobile wide uses tablet heroes + two-pane streams, same bottom pill nav family).
3. Accent colour is **user-selectable** (12 palettes + custom); WHITE is only the default. Gold appears in TV/profile shots because that theme is gold-accented there.
4. Several sizes are **user settings** with defaults quoted here: poster width 126dp/radius 12dp, badge placement top/bottom, player legacy vs current layout, detail section order/tabs, AMOLED black background.
5. The mobile app ships iOS via sideloading and desktop/TV as separate repos — distribution channels in §2 are deliberately asymmetric; the new app's own distribution/backend choices are out of scope for this UI research.

## Appendix — source file map (upstream, for re-verification)

- Theme/palettes/type: `composeApp/src/commonMain/kotlin/com/nuvio/app/core/ui/{Theme,ThemeColors,Tokens,TypeScale,AppTheme,CustomThemeColors}.kt`, fonts in `composeResources/font/jetbrains_sans_{regular,semibold,bold}.ttf`
- Nav: `core/ui/{NavigationBar,FloatingNavigationBar}.kt`, `androidMain/.../FloatingNavigationBar.android.kt`, `iosMain/.../FloatingNavigationBar.ios.kt`
- Home: `features/home/HomeScreen.kt`, `features/home/components/{HomeHeroSection,HomeHeroMetaRows,HomeCatalogSection,HomePosterCard,HomeContinueWatchingSection,HomeSectionLayout}.kt`, `core/ui/ShelfComponents.kt` (poster card + shelf header)
- Detail: `features/details/MetaDetailsScreen.kt`, `features/details/components/{DetailHero,DetailActionButtons,DetailMetaInfo,DetailSeriesContent,…}.kt`
- Streams: `features/streams/{StreamsScreen,StreamCard,StreamBadgeChip,ProviderFilterRow,StreamsTabletLayout,StreamBadgeRules,StreamModels}.kt`
- Player: `features/player/{PlayerControls,PlayerControlActions,PlayerTimeline,PlayerBadges,PlayerLayout,PlayerPlaybackOverlays}.kt`, `features/player/skip/SkipIntroButton.kt`
- Web: nuvio.tv `_next/static/css/*.css` (`--nv-*` tokens), page chunk strings; README at `raw.githubusercontent.com/NuvioMedia/NuvioMobile/cmp-rewrite/README.md`
