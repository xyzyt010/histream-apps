// Stremio addon protocol client.
// manifest: GET {base}/manifest.json
// catalog:  GET {base}/catalog/{type}/{id}/{extra}.json
// meta:     GET {base}/meta/{type}/{id}.json
// stream:   GET {base}/stream/{type}/{id}.json   (TV: {id}:{season}:{episode})
// works with Cinemeta, Torrentio, Comet, AIOStreams, TMDB catalog addons, …
import { tmdbList, searchAll } from './api.js';

export const CINEMETA = 'https://v3-cinemeta.strem.io';
const KEY = 'hs_addons_v1';
export const loadAddons = () => {
  try { const a = JSON.parse(localStorage.getItem(KEY)); if (Array.isArray(a) && a.length) return a; } catch {}
  return [{ url: CINEMETA, enabled: true }];
};
export const saveAddons = (a) => localStorage.setItem(KEY, JSON.stringify(a));
export const normalizeAddonUrl = (u) => {
  u = (u || '').trim().replace(/\/$/, '');
  if (!u) return u;
  if (!/^https?:\/\//.test(u)) u = 'https://' + u;
  if (!u.endsWith('/manifest.json')) u = u.replace(/\/?$/, '/manifest.json');
  return u;
};
export const addonBase = (url) => normalizeAddonUrl(url).replace(/\/manifest\.json$/, '');
const encExtra = (extra) => Object.entries(extra || {}).filter(([, v]) => v !== undefined && v !== '').map(([k, v]) => `${k}=${encodeURIComponent(v)}`).join('&');

export async function fetchManifest(url) {
  const res = await fetch(normalizeAddonUrl(url));
  if (!res.ok) throw new Error(`manifest ${res.status}`);
  return res.json();
}
export async function addonCatalog(addonUrl, catalog, extra = {}) {
  const ex = encExtra(extra);
  const u = `${addonBase(addonUrl)}/catalog/${catalog.type}/${catalog.id}${ex ? '/' + ex : ''}.json`;
  const res = await fetch(u);
  if (!res.ok) throw new Error(`catalog ${res.status}`);
  const d = await res.json();
  return (d.metas || []).map((m) => ({
    id: m.id, mediaType: m.type === 'series' ? 'tv' : 'movie', title: m.name,
    poster: m.poster, backdrop: m.background, year: (m.releaseInfo || m.year || '').toString().slice(0, 4),
    rating: m.imdbRating ? Number(m.imdbRating) : null, overview: m.description, addon: addonBase(addonUrl),
    raw: m,
  }));
}
// Protocol ids keep ':' RAW (tt0903740:1:1, tmdb:1399:1:1) — encodeURIComponent would break addons.
const rawId = (id) => String(id).replace(/[^A-Za-z0-9:_-]/g, encodeURIComponent);
export const manifestHasStream = (m) =>
  (m?.resources || []).some((r) => (typeof r === 'string' ? r : r.name) === 'stream');
export async function addonStreams(addonUrl, type, id) {
  const res = await fetch(`${addonBase(addonUrl)}/stream/${type}/${rawId(id)}.json`);
  if (!res.ok) throw new Error(`stream ${res.status}`);
  return (await res.json()).streams || [];
}
export async function addonMeta(addonUrl, type, id) {
  const res = await fetch(`${addonBase(addonUrl)}/meta/${type}/${rawId(id)}.json`);
  if (!res.ok) throw new Error(`meta ${res.status}`);
  const d = await res.json();
  return d?.meta && Object.keys(d.meta).length ? d.meta : null; // Cinemeta returns {} for unknown ids
}

// Resolve a TMDB item to the id an addon expects:
//  1. addon advertises tmdb: prefix  -> tmdb:{id}
//  2. known imdb_id (movies: detail.imdb_id) -> tt…
//  3. Cinemeta catalog search by title+year (TV especially)
export async function resolveAddonId(manifest, item, seasonN, episodeN) {
  const prefixes = manifest?.idPrefixes || [];
  if (prefixes.includes('tmdb:')) return `tmdb:${item.id}`;
  if (item.imdbId) return item.imdbId;
  try {
    const found = await addonCatalog(CINEMETA, { type: item.mediaType === 'tv' ? 'series' : 'movie', id: 'top' }, { search: item.title });
    let hit = found.find((m) => String(m.year) === String(item.year)) || found[0];
    if (hit?.id?.startsWith('tt')) {
      // confirm via meta.moviedb_id when available (search previews lack it)
      try {
        const meta = await addonMeta(CINEMETA, item.mediaType === 'tv' ? 'series' : 'movie', hit.id);
        if (meta?.moviedb_id && String(meta.moviedb_id) !== String(item.id)) {
          const alt = found.find((m) => m.id !== hit.id);
          if (alt) hit = alt;
        }
      } catch {}
      return hit.id;
    }
  } catch {}
  // TMDB search fallback by year/title similarity is handled by callers passing imdbId.
  return null;
}
export function qualityOf(stream) {
  const t = `${stream.name || ''} ${stream.title || ''}`;
  const m = t.match(/\b(2160p|4K|1440p|1080p|720p|480p|360p)\b/i);
  if (m) return m[1].toUpperCase().replace('2160P', '4K');
  if (/WEB[- ]?DL|BluRay|HDR|DV\b/i.test(t)) return 'HD';
  return stream.url ? 'Stream' : stream.infoHash ? 'Torrent' : 'HD';
}
export { tmdbList, searchAll };
