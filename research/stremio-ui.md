# Stremio UI — replication research (inspired-by, own backend)

> Scope: visual/layout research for a NEW React app inspired by Stremio's UI language.
> Use the measurements and tokens below; do **not** copy Stremio's logo, trade dress,
> screenshots as product assets, or addon trademarks. Backend, catalogs and streams are ours.
>
> Sources fetched 2026-12-14:
> - Live app CSS: `https://web.strem.io/` → `a3ce992e32a6317be6e6cfb4269fe4dc108016b6/styles/main.css` (521,011 bytes, minified; hash segment may rotate on redeploy — re-fetch `/` to find the current one)
> - Live app HTML meta: `<meta name="theme-color" content="#2a2843">`
> - Marketing site: `https://www.stremio.com/` + `/features` HTML/CSS (`/assets/root-*.css`, `index-*.css`, `Button-*.css`)
> - Legacy open-source v4: `github.com/Stremio/stremio-web` `src/App/styles.less`, `github.com/Stremio/stremio-colors` (palette README)
> - Screenshots downloaded to `./stremio/` (see §9)

**Critical distinction — there are two Stremio UIs in the wild:**

| | Stremio 5 (live at web.strem.io today) | Stremio 4 (GitHub `stremio-web` master, older desktop) |
|---|---|---|
| Font | **PlusJakartaSans** (`@font-face` in live CSS) | Roboto |
| Top bar height | `--horizontal-nav-bar-size: 5.5rem` | `4rem` |
| Side rail width | `--vertical-nav-bar-size: 6rem` | `5.2rem` |
| Background | gradient `#0c0b11 → #1a173e` (see §1) | flat `@color-background-dark2` / `#2A2843` family |
| Accent | `#7b5bf5` | purple family (`#664181` primary, `#A970CD` variant) via `@stremio/stremio-colors` |

This doc specs **v5 as primary** (what users see now), with v4/legacy values marked `legacy`.
At the live root font-size below 1600px (`14px`), `5.5rem ≈ 77px`; at 16px root it is 88px. Always implement in `rem`.

---

## 1. Colors — verified hex values

### 1.1 Live v5 `:root` tokens (verbatim from `web.strem.io/.../styles/main.css`)

```css
:root{
  --background-color-primary:#0c0b11;          /* rgb(12,11,17)   near-black violet */
  --background-color-secondary:#1a173e;        /* rgb(26,23,62)   deep navy-violet */
  --foreground-color-primary:rgba(255,255,255,0.9);
  --foreground-color-secondary:#cac4d0;
  --accent-color:#7b5bf5;                      /* rgb(123,91,245) THE purple */
  --action-color:#22b365;                      /* rgb(34,179,101) green = play/confirm */
  --notice-color:#f6c700;
  --notice-foreground-color:#0c0b11;
  --warning-color:#ffa500;
  --danger-color:#dc2626;
  --surface-background-color:rgba(255,255,255,0.05);  /* cards, search, chips, hover */
  --modal-background-color:#0f0d20;            /* rgb(15,13,32)   dropdowns/modals */
  --outer-glow:0px 0px 15px color-mix(in srgb,var(--accent-background-color) 37%,transparent);
  --color-facebook:#1877F1; --color-x:#000000; --color-reddit:#FF4500;
  --color-imdb:#f5c518;                        /* IMDb badge yellow */
  --color-trakt:#ffffff;
  --color-placeholder:#60606080;
  --color-placeholder-text:color-mix(in srgb,var(--foreground-color-primary) 50%,transparent);
  --color-placeholder-background:var(--surface-background-color);
  --player-foreground-color:rgba(255,255,255,0.9);
}
body{background:linear-gradient(41deg,var(--background-color-primary) 0%,var(--background-color-secondary) 100%)}
```

- The parent-session guess `#191a2f` is close but **not** a live token: the real pair is
  `#0c0b11` (41° gradient start) and `#1a173e` (end). `#191a2f` sits between them and
  legacy `#201F33/#161523` (below).
- `--theme-color` meta (browser chrome / splash) is **`#2a2843`** — legacy `@color-background`.
- Selection/focus: `--focus-outline-size:2px`, outline `2px solid var(--foreground-color-primary)` inset (`outline-offset:-2px`).
- Scrollbars: `6px` (`--scroll-bar-size`); legacy thumb `@color-secondaryvariant2-light1`, track `@color-background-dark2`; v5 scrollbar thumb turns accent-purple on hover (DeepWiki corroboration of `styles.less:129-145`).

### 1.2 Tokens referenced in components but NOT defined in static `:root`

`--accent-background-color`, `--action-background-color`, `--action-foreground-color`,
`--overlay-background-color`, `--drop-shadow-color` are used throughout the live CSS
(selected nav tab colour, stream play chip, detail panel bg, glow) but have **no static
definition in `main.css`** — they are evidently injected at runtime (theme colour-scheme
in JS). For our app, define them as:

```css
--accent-background-color:#7b5bf5;   /* = --accent-color; selected tab in screenshots is purple */
--action-background-color:#22b365;   /* = --action-color; play circles in screenshots are this green */
--action-foreground-color:#ffffff;
--overlay-background-color:rgba(12,11,17,0.55); /* panel over backdrop art + blur(8px) */
```

(Flagged as derived, not CSS-verbatim. Everything else in §1.1 is verbatim.)

### 1.3 Marketing site (stremio.com) colours

From live marketing CSS (`root-D4eS03z_.css`, `index-CODLKBQm.css`, `Button-N_no2gl_.css`), by frequency:

| Hex | Use |
|---|---|
| `#181726` | dark ink on light sections (also `rgba(24,23,38,…)` text at 55%/8% alpha) |
| `#7b5bf5` | purple accent — titles, underlines, button text on white |
| `#1155d9 → #7b5bf5` | brand gradient: `linear-gradient(9deg,#1155d9,#7b5bf5)` (purple ribbon, footer clip-path, account button, nav active underline) |
| `#f2f2f2` / `#efefef` | light section backgrounds |
| `#dce3f4` | pale blue-grey section bg |
| `#6dbb00` | legacy `.button` green (download CTA), `.button.darker{background:#8a5aab}` |
| `#e63946` | sign-out/danger hover on marketing site |

Marketing buttons: pill `border-radius:3.75rem`, `font-size:16px; font-weight:700`,
hover `opacity:.85`; white variant = white bg + `#7b5bf5` text + 3px white border,
`min-height:3.75rem; padding:8px 28px`.

### 1.4 Legacy palette (`@stremio/stremio-colors`, v4) — for reference only

| Name | Hex | | Name | Hex |
|---|---|---|---|---|
| background | `#2A2843` (= live `theme-color`) | | primary | `#664181` |
| background-dark1 | `#201F33` | | primary-light1..5 | `#744992 #8152A3 #8E60AF #9A71B7 #A682C0` |
| background-dark2 | `#161523` | | primary-dark1..5 | `#593870 #4B305F #3E274E #301F3D #23162C` |
| background-dark3 | `#0C0C13` | | primaryvariant1 | `#A970CD` |
| background-light1..3 | `#343252 #3E3C62 #484572` | | secondary | `#3B4B81` |
| surface | `#BFBFBF` … `#FFF` | | accent3 (green) | `#22B365` ← same green as v5 `--action-color` |
| accent5 (amber) | `#FFBA19` | | accent1/2 | `#FF7070` / `#E65535` |

Corroborating DeepWiki summary of an intermediate v5 build lists the same values under
older names: `--primary-background-color:rgba(12,11,17,1)`, `--secondary-background-color:rgba(26,23,62,1)`,
`--primary-accent-color:rgb(123,91,245)`, `--secondary-accent-color:rgba(34,179,101,1)`,
`--tertiary-accent-color:rgba(246,199,0,1)`, `--quaternary-accent-color:rgba(18,69,166,1)`,
`--warning-accent-color:rgba(255,165,0,1)`, `--danger-accent-color:rgba(220,38,38,1)`,
`--modal-background-color:rgba(15,13,32,1)`, `--overlay-color:rgba(255,255,255,0.05)`.

---

## 2. Typography

- **Family (v5):** `@font-face{font-family:PlusJakartaSans;src:url(../../fonts/PlusJakartaSans.ttf)}`
  Stack: `PlusJakartaSans, Arial, Helvetica, TwemojiFlags, "sans-serif"` on `html`.
  (`TwemojiFlags` = flag-emoji subset font. Marketing site: `Plus Jakarta Sans, Open Sans, sans-serif`.)
  Free stand-in: Google Fonts **Plus Jakarta Sans** (same family, by the same designer) — drop-in.
- **Root scale (v5):** `html{font-size}` by viewport width — `≥2800px:18px`, `≤2800px:16px`, `≤2200px:15px`, `≤1600px:14px`.
  (v4 identical ladder, plus `line-height:1.2em` and `*{font-size:1rem}` reset.)
- **Weights in use:** 300 (secondary labels), 400 (body/empty-state), **500 (most UI text — titles, search, buttons: `font-weight:500` everywhere)**, 600 (hero title/logo text), 700 (marketing buttons only).
- **Key sizes (live CSS):**
  - Board row title: `1.6rem / 500`
  - Top-bar title: `1.2rem / 500`, `letter-spacing:.01rem`
  - Search input: `500`, placeholder at `opacity:.6`
  - Hero/meta-preview name: `1.7rem / 600`, `line-height:1.2`
  - Addon name: `1.6rem`; section header `1.1rem`; section label `1.1rem / 300`
  - Pill button label: `1.1rem / 500`
  - Empty-state message: `2rem / 400`
  - See-all label: `500` (1rem in placeholder skeleton)

---

## 3. App frame / layout (desktop ≥801px)

```
┌────────┬───────────────────────────────────────────────────────────────┐
│ rail   │  top bar (5.5rem):  [back]  TITLE …flex…  [ search pill 30rem ]  [icons]  │
│ 6rem   ├───────────────────────────────────────────────────────────────┤
│ logo   │                                                               │
│ 2.5rem │  board content (padding-left: rail 6rem + 1rem)               │
│        │    ┌─ spotlight hero (backdrop art, 38–56rem tall) ─ ...      │
│  🏠    │    Continue Watching  ─ ─ ─ ─ ─ ─ ─ ─ ─See all ›               │
│  🧭    │    [poster][poster][poster][poster][poster][poster]           │
│  📚    │    Popular Movies     ─ ─ ─ ─ ─ ─ ─ ─ ─See all ›               │
│  🧩    │    [poster]…                                                  │
│  ⚙️    │    Popular Series …                                           │
└────────┴───────────────────────────────────────────────────────────────┘
```

- **Top bar** (`.horizontal-nav-bar-container`): `height:var(--horizontal-nav-bar-size)` = **5.5rem**,
  flex row, `justify-content:space-between`, right padding `1rem`, top padding = safe-area inset.
  - Logo cell: `width:var(--vertical-nav-bar-size)` (6rem) square, logo img **2.5rem × 2.5rem**, `opacity:.9`, `object-fit:contain`.
  - Title (when page has one): `flex:4 0 0`, ellipsis.
  - Right buttons container: `gap:.5rem`; menu toggle `padding:.75rem; border-radius:.75rem`.
- **Search bar** (`.search-bar-container`): `--search-bar-size:3.25rem`; in top bar `height:3.25rem; width:30rem`.
  `background:var(--surface-background-color)` (white 5%), `border-radius:3.25rem` (full pill),
  input `padding:0 .5rem 0 2rem`, submit icon `1.7rem` at `opacity:.6`, right `padding:0 1.5rem`.
  Dropdown menu: `background:var(--modal-background-color)` (#0f0d20), `border-radius:var(--border-radius)` (.75rem), `top:100%`, `padding:1rem`, `gap:1.5rem`.
- **Left rail** (`.vertical-nav-bar-container`): `width:6rem`, column, `gap:1rem`, `padding:1rem 0`, scrollbar hidden.
  Nav tab button: square `calc(6rem - 1.2rem)` (min 3.5rem), `border-radius:.75rem`, column centred;
  icon **2.2rem × 2.2rem** `margin-bottom:.5rem` + label beneath. States: hover → surface bg, label `opacity:.6`;
  **selected → icon+label colour `var(--accent-background-color)` (purple #7b5bf5), full opacity**;
  focus → `2px` inset outline. Tabs (from screenshots): Home, Discover, Library, Addons, Settings (+ logo on top).
- **Global:** `--border-radius:.75rem`; `--top-overlay-size:5.25rem`; `--overlap-size:3rem`;
  `--transparency-gradient-pad:6rem`; safe-area insets exposed as vars; `zoom:var(--interface-scale)` (1).
  Body is the 41° gradient (§1.1) over full viewport; `html{background:var(--background-color-primary)}`.
- **Mobile (≤800px):** rail becomes a **bottom bar**: row, `height:6rem`, `padding:0 1rem`, space-between,
  last tab hidden in one variant; labels under icons (Home / Discover / Library / Addons / Settings in screenshot).
  Top bar keeps logo + search pill (flex) + cast icon button. Detail panel becomes bottom sheet
  (`--panel-bottom-gap:calc(4.5rem + safe-area)`).

---

## 4. Board / Home

- Container: column flex; content `padding-left:calc(6rem + 1rem)` to clear the rail;
  `scroll-padding-top:calc(5.5rem + safe-area)`. When a spotlight is shown a gradient
  overlay (same 41° body gradient) fades in on scroll (`opacity 0→1`, `.2s`) clipped below the top bar.
- **Spotlight / hero** (`.spotlight`): `height:clamp(38rem, min(62vh, 56vw), 56rem)`; backdrop img
  `object-fit:cover; object-position:72% 22%`, starts `scale(1.06)` + fades `opacity .9s` (Ken-Burns settle);
  mobile `height:min(72vh, 130vw, 42rem)`. Scrim: horizontal gradient from `--background-color-primary`
  (≈97% → 0%) so text/art melt into the page (light-scheme stops: 97%/90%/58%/16%/0% at 0/24/42/60/74%).
  Hero content (logo image or `1.7rem/600` title, facts row, description, actions) sits lower-left;
  first board row overlaps it: `.board-spotlight + .board-row{margin-top:-3.5rem}`.
- **Catalog rows / meta rows:** each row `margin:1rem 0 2rem`; header row `padding:0 1rem; margin-bottom:.25rem`,
  title left (`1.6rem/500`), **"See all" pill** right: `height:2.5rem; border-radius:2.5rem; padding:0 .5rem 0 1rem`,
  `opacity:.6`, icon `1.5rem`, hover/focus → surface bg + `opacity:1`. (Mobile screenshot shows the same pill, opaque.)
- **Meta items** (`.meta-item-container`): `padding:1rem` (`.5rem` compact/mobile), horizontal scroll-snap row
  (`scroll-snap-align:start`). Rows fit ~9 landscape / ~10 poster items before clipping at desktop widths
  (CSS hides `nth-child(n+9)` landscape, `n+10` poster at the widest breakpoint — implement with overflow-x scroll + fade, not hard clipping).
- Skeletons while loading: placeholder rows reuse the same header (title `1.6rem/500` in placeholder-text colour).

### Poster shapes (exact ratios from `:root`)

| Shape class | Ratio var | Value | Meaning |
|---|---|---|---|
| poster | `--poster-shape-ratio:1.464` | height = width × 1.464 (≈ **2:3**; implement `aspect-ratio: 1 / 1.464`) | default movie/series art |
| landscape | `--landscape-shape-ratio:0.5625` | height = width × 0.5625 = **16:9** | Continue-Watching / channels |
| square | — | `padding-top:100%` (1:1) | square catalogs |

Poster behaviour: image `object-fit:cover; opacity:.9`; on hover/focus/active the image **scales 1.05**
(`transition:transform .1s`) and the frame gets `box-shadow:0 0 0 .2rem var(--foreground-color-primary)`
(white ring). Runtime art radius visually ≈ `--border-radius` (0.75rem) — screenshots show ~12px corners.

### Card overlays seen in screenshots (implement these badges)

- **Continue Watching:** circular play button centred (white ring + ▶), thin **progress bar** at bottom
  edge of the poster, episode badge top-right (`+13` white pill, dark text).
- **IN CINEMA chip:** top-left dark translucent pill with ticket icon + uppercase text.
- Meta-item name/facts sit below the poster in grid views; in board rows the poster alone is the card.

---

## 5. Detail page (meta + streams + addons)

Desktop ≥801px is a **two-zone layout over full-bleed backdrop art**:

- **Hero (left):** absolutely positioned under the top bar:
  `top:calc(5.5rem + safe-area + 1.5rem)`, `left:calc(3.5rem - .5rem)`,
  `width:calc(100% - 27.5rem - 2rem - 3.5rem + .5rem)`, `max-width:calc(50rem + .5rem + 3.5rem)`.
  Contains: title logo image (height up to `min(9rem, 30rem/ratio…)`, ratio `2.58`) or `600` title,
  facts row (year · runtime · IMDb badge `#f5c518` · rating), description, genre/cast **chips**
  (surface-bg pills), and action buttons. Entry animation `content-enter .45s` (translateY .75rem settle).
- **Panel (right rail):** `.panel{ position:absolute; right:2rem; bottom:2rem; top:calc(5.5rem + safe-area + 1rem); width:27.5rem;`
  **`border-radius:1.5rem; backdrop-filter:blur(8px) saturate(1.2); background:var(--overlay-background-color)`**
  (narrower breakpoint: `right:1.25rem; width:23rem`). Header `padding:1.25rem 1.25rem 0`, body scrolls with
  fade masks top/bottom (`mask-image:linear-gradient(180deg,transparent,#000 .75rem,#000 calc(100% - 3rem),transparent)`),
  body `padding:.5rem .625rem 2rem`. **This panel hosts the Videos (seasons/episodes) / Streams tabs.**
- **Stream rows** (`.stream`): CSS grid `grid-template-columns:minmax(0,1fr) auto; gap:1.125rem`,
  `padding:1rem .875rem 1rem 1.125rem`, `border-radius:.75rem`, hover/focus → surface bg (`.15s` ease);
  play chip appears/highlights `var(--action-background-color)` (green) on hover; `.last-used` row keeps
  surface bg + green play permanently. Row content: source/addon name, quality/resolution, size, seeders,
  filename — ours: source, quality, size, languages. Skeleton streams use 60%/40% line placeholders.
  Verified inner specs: name `.9375rem/600`, line-height `1.3125rem`; description `.8125rem/1.25rem`
  at 64% white; optional left thumbnail `8rem × 5rem`, `border-radius:.5rem`, placeholder bg;
  flag/badge chip `background:var(--notice-color)` (#f6c700), `border-radius:4px`, `.65625rem/800`,
  uppercase, height `1.25rem`, dark text (`#0c0b11`).
- **Episodes/videos list:** grouped under the panel (`stream-groups{padding:0 1rem}`, agenda placeholders `gap:.25rem`
  match the Calendar/agenda styling — same component family).
- **Addon install:** detail modal (`.addon-details-container`): icon/logo **5rem** square left,
  name `1.6rem`, version beside it; sections `margin-top:1rem`, header `1.1rem/500`, label `1.1rem/300`;
  install/uninstall buttons (`uninstall{ background:var(--surface-background-color)}`); add-by-URL modal
  (`.add-addon-modal`, `.addon-url-input`) with a text input + Add button.
- Mobile: hero stacks full-width, panel docks to bottom as sheet, content scrolls (`overflow-y:auto`).

Screenshot evidence: `discover-front-*.png` right panel shows the pattern compactly —
logo title, facts row (`12 min · 2015 · 5.1 [IMDb]`), synopsis, `GENRES`/`CAST` chip pills,
bottom actions: two round icon buttons + wide dark pill `Show` with **green circular ▶** (`#22b365`).

---

## 6. Discover / Library / Calendar / Addons boards

- **Discover:** toolbar row `padding:1.5rem`, `gap:1.5rem`; select inputs `flex:0 1 15rem`, surface bg,
  height 2.75rem-class, rounded `.75rem`; only first 3 selects + a Filter button visible (rest behind filter popover).
  Below: poster grid (`padding:0 1.5rem`) with a **hover preview panel on the right** (see §5 screenshot).
  Types: Movies/Series/Channels… + Sort (Popular) + Genre in the screenshot.
- **Library:** same toolbar (selects `flex-basis:15rem; height:2.75rem; margin-right:1.5rem`);
  poster **grid** `grid-gap:.5rem; padding:0 1.5rem` (meta items `padding:1rem`, `.5rem` compact).
  Empty state: centred illustration `12rem × 12rem`, message `2rem/400`, bottom margin `2rem`.
- **Calendar:** row layout `padding:0 0 1.5rem 1.5rem; gap:.5rem`; main column `gap:1rem`;
  day-grouped agenda list (`agenda` placeholder rows) — releases by day with poster thumbs.
- **Addons:** list rows (`.addon-container`): name `1.6rem` (`1.3rem` compact), icon, configure/uninstall
  (surface) buttons; catalog of community/official addons available to install from the same row pattern.
- All four reuse the §3 top bar (title centred-left, search right) and the §4 meta-item/poster components.

---

## 7. Buttons & controls

| Control | Spec (live CSS) |
|---|---|
| Primary pill button (`.button-container`, error/modal contexts) | `height:3.5rem; min-width:8rem; padding:0 2.5rem; border-radius:3.5rem; background:var(--surface-background-color); label 1.1rem/500` |
| Action button (`.action-button`) | `flex:1; height:3.5rem; padding:1.2rem; border-radius:3.5rem; background:var(--action-background-color)` (green) |
| Play button (detail hero) | `.play-button`: `height:3.5rem; padding:0 1.75rem; border-radius:999px; gap:.75rem; background:var(--action-background-color)` (compact: `3rem / 0 1.25rem`) |
| Play | circular, green bg `#22b365` (§1.2 derived), white ▶; on poster cards = white ring + ▶, turns green on hover. Verified poster play layer: `4rem × 4rem` circle centred, icon `2.25rem`, default bg `--background-color-primary` at `opacity:.4` with inset white ring (`box-shadow:inset 0 0 0 .15rem`), hover/focus → action (green) bg at `opacity:1` |
| Icon buttons | `.75rem` radius, `.75rem` padding in top bar; nav tabs §3 |
| See-all pill | `2.5rem` high, fully rounded, `opacity:.6 → 1` on hover |
| Chips (genre/cast) | surface bg, full pill, small text |
| Disabled | `opacity:.3` (`.cancel-button`, `.disabled`) |
| Focus | `2px solid foreground-primary`, inset offset `-2px`, on `:focus-visible` |
| Press | `transition:scale 100ms ease-out` on button containers |
| Marketing CTA | pill `3.75rem`, `16px/700`, hover `opacity:.85` (§1.3) |

---

## 8. Ready-to-paste token set for our React app

```css
:root{
  --bg-0:#0c0b11; --bg-1:#1a173e;                       /* 41deg gradient */
  --fg:rgba(255,255,255,.9); --fg-2:#cac4d0;
  --accent:#7b5bf5; --action:#22b365; --notice:#f6c700;
  --warning:#ffa500; --danger:#dc2626;
  --surface:rgba(255,255,255,.05); --modal:#0f0d20;
  --imdb:#f5c518;
  --radius:.75rem; --radius-panel:1.5rem;
  --nav-h:5.5rem; --rail-w:6rem; --search-h:3.25rem;
  --poster-ratio:1.464; --landscape-ratio:.5625;
  --glow:0 0 15px rgba(123,91,245,.37);
}
body{background:linear-gradient(41deg,var(--bg-0),var(--bg-1));}
html{font-family:"Plus Jakarta Sans",Arial,Helvetica,sans-serif; color:var(--fg);}
.poster{aspect-ratio:1/1.464; border-radius:var(--radius); overflow:hidden;}
.poster img{width:100%;height:100%;object-fit:cover;opacity:.9;transition:transform .1s;}
.poster:hover img{transform:scale(1.05);}
.poster:hover{box-shadow:0 0 0 .2rem var(--fg);}        /* white focus ring */
.search{height:var(--search-h);border-radius:99px;background:var(--surface);}
.tab[aria-selected="true"]{color:var(--accent);}
.btn-pill{height:3.5rem;border-radius:99px;padding:0 2.5rem;background:var(--surface);font-weight:500;}
.btn-action{background:var(--action);}                    /* green play/confirm */
.panel{width:27.5rem;border-radius:1.5rem;backdrop-filter:blur(8px) saturate(1.2);
       background:rgba(12,11,17,.55);}
.stream{display:grid;grid-template-columns:1fr auto;gap:1.125rem;padding:1rem .875rem 1rem 1.125rem;border-radius:.75rem;}
.stream:hover{background:var(--surface);}
```

Layout checklist: 6rem left icon rail (2.2rem icons, purple selected) · 5.5rem top bar with
30rem×3.25rem centred pill search · board rows (`1.6rem/500` title + `See all` pill) of
`1/1.464` posters with hover scale+white ring · spotlight hero `clamp(38rem,62vh,56rem)` with
`-3.5rem` row overlap · detail = left hero + 27.5rem blurred glass panel (radius 1.5rem) holding
episode/stream rows · mobile = bottom tab bar + bottom-sheet panel · root font 14–18px by width.

---

## 9. Downloaded reference screenshots (`./stremio/`)

| File | Size px | What it shows |
|---|---|---|
| `desktop-app-mockup-BxefV8jA.png` | 691×581 | Desktop board: left purple-icon rail (home/compass/library/addons/settings), centred pill search, top-right icon cluster, "Continue Watching" (play circles, progress bars, `+13` badge), "Popular Movies" (`IN CINEMA` chips), "See all ›" |
| `discover-front-DrlBUI6G.png` | 986×659 | Discover: filter selects (Movies/Popular/Genre), poster grid, right detail-preview panel (logo, `12 min · 2015 · 5.1 IMDb`, synopsis, genre/cast chips, Show + green play) |
| `screencapture-mobile-app-v2-BnE3NYLh.png` | 396×678 | Mobile board: logo + `Search anything…` pill + cast btn, rows with `See all` pills/badges, bottom tab bar Home/Discover/Library/Addons/Settings |
| `posters-perspective-home-Do9gR1kn.png` | 1218×552 | Marketing-only 3D poster fan (not app UI — poster radius/aspect reference only) |

Source URLs: `https://www.stremio.com/assets/<filename>` (homepage + `/features`).
Also fetchable but not saved (keep to 4 files): `tv-mockup-C63daBc2.png`,
`player-demo-2--soEwDua.png` (player controls), `devices-home-mobile-DboakmhS.png`.

## 10. Uncertainties / honesty notes

- `--accent-background-color`, `--action-background-color`, `--overlay-background-color` are
  **referenced but not defined** in the fetched static CSS (runtime-injected). Values in §1.2 are
  inferred from `--accent-color`/`--action-color` + screenshot colours — treat as derived.
- Poster corner radius is not in the class rules extracted (likely shared `.poster` base/inline);
  ~0.75rem matches screenshots and `--border-radius`.
- v4 values (Roboto, 4rem/5.2rem bars, `#2A2843` flat bg) are from GitHub master `styles.less` —
  do not mix with v5 tokens in one theme.
- Live CSS hash path (`a3ce992e…`) will rotate; re-fetch `https://web.strem.io/` HTML to relocate `styles/main.css`.
