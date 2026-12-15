// Single backend client: Simplex ONLY (https://simplex.yellod.dpdns.org)
export const SIMPLEX_BASE = 'https://simplex.yellod.dpdns.org';
const TMDB_IMG = 'https://image.tmdb.org/t/p';

export const img = (path, size = 'w500') => {
  if (!path) return '';
  if (/^https?:\/\//i.test(path)) return path;
  return `${TMDB_IMG}/${size}${path}`;
};

const isNativeCapacitor = () => {
  try {
    return Boolean(window.Capacitor?.isNativePlatform?.());
  } catch {
    return false;
  }
};

const isElectron = () => {
  try {
    return Boolean(window.simplexDesktop?.request);
  } catch {
    return false;
  }
};

const isSameOriginHost = () => {
  try {
    if (typeof window === 'undefined') return false;
    const { protocol, hostname } = window.location;
    if (protocol === 'file:') return false;
    if (hostname === 'simplex.yellod.dpdns.org') return true;
    // Vite dev/preview proxy serves /api cleanly on localhost/127.0.0.1
    if ((hostname === 'localhost' || hostname === '127.0.0.1') && !isNativeCapacitor() && !isElectron()) {
      return true;
    }
    return false;
  } catch {
    return false;
  }
};

export const apiUrl = (path) => {
  if (/^https?:\/\//i.test(path)) return path;
  const clean = path.startsWith('/') ? path : `/${path}`;
  return isSameOriginHost() ? clean : `${SIMPLEX_BASE}${clean}`;
};

const COOKIE_JAR_KEY = 'simplex_cookie_jar_v1';
function loadJar() {
  try { return JSON.parse(localStorage.getItem(COOKIE_JAR_KEY) || '{}'); } catch { return {}; }
}
function saveJar(jar) {
  try { localStorage.setItem(COOKIE_JAR_KEY, JSON.stringify(jar)); } catch {}
}

async function req(path, opts = {}) {
  const url = apiUrl(path);
  const absUrl = path.startsWith('http') ? path : `${SIMPLEX_BASE}${path.startsWith('/') ? path : `/${path}`}`;

  if (isElectron()) {
    const res = await window.simplexDesktop.request({
      url: absUrl,
      method: opts.method || 'GET',
      headers: opts.headers || {},
      body: opts.body || null,
    });
    let data = null;
    try { data = res.text ? JSON.parse(res.text) : null; } catch { data = null; }
    if (res.status < 200 || res.status >= 300) {
      throw new Error(data?.error || `Request failed (${res.status})`);
    }
    return data;
  }

  if (isNativeCapacitor()) {
    const { CapacitorHttp } = await import('@capacitor/core');
    const jar = loadJar();
    const headers = { Accept: 'application/json', ...(opts.headers || {}) };
    const jarStr = Object.entries(jar).map(([k, v]) => `${k}=${v}`).join('; ');
    if (jarStr) headers.Cookie = jarStr;
    let bodyData;
    try { bodyData = opts.body ? JSON.parse(opts.body) : undefined; } catch { bodyData = opts.body; }
    const res = await CapacitorHttp.request({
      method: opts.method || 'GET',
      url: absUrl,
      headers,
      data: bodyData,
      responseType: 'json',
      connectTimeout: 30000,
      readTimeout: 30000,
    });
    const sc = res.headers?.['set-cookie'] || res.headers?.['Set-Cookie'];
    if (sc) {
      for (const c of Array.isArray(sc) ? sc : [sc]) {
        const pair = String(c).split(';')[0];
        const i = pair.indexOf('=');
        if (i > 0) jar[pair.slice(0, i).trim()] = pair.slice(i + 1).trim();
      }
      saveJar(jar);
    }
    const parsed = typeof res.data === 'string' ? (() => { try { return JSON.parse(res.data); } catch { return null; } })() : res.data;
    if (res.status < 200 || res.status >= 300) {
      throw new Error(parsed?.error || `Request failed (${res.status})`);
    }
    return parsed;
  }

  const res = await fetch(url, {
    credentials: 'include',
    headers: { Accept: 'application/json', ...(opts.headers || {}) },
    ...opts,
  });
  const data = await res.json().catch(() => null);
  if (!res.ok) throw new Error(data?.error || `Request failed (${res.status})`);
  return data;
}

// Short in-memory cache for TMDB/search calls
const memCache = new Map();
const CACHE_TTL = 5 * 60 * 1000;

function cachedReq(path, ttl = CACHE_TTL) {
  const hit = memCache.get(path);
  if (hit && hit.exp > Date.now()) return hit.promise;
  const promise = req(path).catch((err) => {
    memCache.delete(path);
    throw err;
  });
  memCache.set(path, { promise, exp: Date.now() + ttl });
  return promise;
}

export function tmdb(action, params = {}) {
  const qs = new URLSearchParams({ action });
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null && v !== '') qs.set(k, String(v));
  }
  return cachedReq(`/api/tmdb?${qs.toString()}`);
}

export function mediaTypeOf(r) {
  if (!r) return 'movie';
  if (r.media_type === 'person') return 'person';
  if (r.media_type === 'tv' || r.mediaType === 'tv' || r.type === 'tv') return 'tv';
  if (r.media_type === 'movie' || r.mediaType === 'movie' || r.type === 'movie') return 'movie';
  if (r.first_air_date || (r.name && !r.title)) return 'tv';
  return 'movie';
}

export function normalizeItem(r) {
  const mt = mediaTypeOf(r);
  return {
    id: r.id,
    mediaType: mt,
    title: r.title || r.name || 'Untitled',
    posterPath: r.poster_path || r.posterPath || r.profile_path || null,
    backdropPath: r.backdrop_path || r.backdropPath || null,
    year: String(r.release_date || r.first_air_date || r.year || '').slice(0, 4),
    rating: Number(r.vote_average) > 0 ? Number(r.vote_average) : null,
    overview: r.overview || '',
    character: r.character || '',
    popularity: Number(r.popularity) || 0,
    genreIds: r.genre_ids || [],
  };
}

export const tmdbList = (d) => (d?.results || []).filter((x) => x?.id).map(normalizeItem);

export const ratingText = (val) => {
  const n = Number(val);
  return Number.isFinite(n) && n > 0 ? n.toFixed(1) : '';
};

export const fmtRuntime = (min) => {
  const n = Number(min);
  if (!Number.isFinite(n) || n <= 0) return '';
  const h = Math.floor(n / 60);
  const m = n % 60;
  if (h && m) return `${h}h ${m}m`;
  if (h) return `${h}h`;
  return `${m}m`;
};

export const fmtLeft = (sec) => {
  const s = Number(sec);
  if (!Number.isFinite(s) || s <= 0) return '';
  if (s >= 3600) return `${Math.floor(s / 3600)}h ${Math.floor((s % 3600) / 60)}m left`;
  return `${Math.max(1, Math.floor(s / 60))}m left`;
};

const COUNTRY_ORDER = ['US', 'GB', 'CA', 'AU', 'NZ', 'IE'];
export function certFromDetail(type, d) {
  if (!d) return '';
  const entries = [];
  if (type === 'tv') {
    for (const r of d.content_ratings?.results || []) {
      if (r?.rating) entries.push({ country: String(r.iso_3166_1 || '').toUpperCase(), cert: String(r.rating).trim() });
    }
  } else {
    for (const r of d.release_dates?.results || []) {
      for (const item of r.release_dates || []) {
        if (item?.certification) entries.push({ country: String(r.iso_3166_1 || '').toUpperCase(), cert: String(item.certification).trim() });
      }
    }
  }
  if (!entries.length) return '';
  entries.sort((a, b) => {
    const ia = COUNTRY_ORDER.indexOf(a.country);
    const ib = COUNTRY_ORDER.indexOf(b.country);
    return (ia < 0 ? 99 : ia) - (ib < 0 ? 99 : ib);
  });
  const rated = entries.find((e) => !['NR', 'UR', 'N/A'].includes(e.cert.toUpperCase()));
  return (rated || entries[0]).cert;
}

export function pickLogoPath(detail) {
  const logos = (detail?.images?.logos || []).filter((l) => l?.file_path);
  if (!logos.length) return null;
  const en = logos.find((l) => l.iso_639_1 === 'en');
  return (en || logos[0]).file_path;
}

export async function getHeroCompactMeta(items) {
  const map = {};
  await Promise.allSettled(
    items.map(async (item) => {
      const action = item.mediaType === 'tv' ? 'tv_detail' : 'movie_detail';
      const d = await tmdb(action, { id: item.id, compact: 'hero' });
      const logoPath = pickLogoPath(d);
      const seasons = d?.number_of_seasons || (d?.seasons || []).length || 0;
      const duration = item.mediaType === 'tv'
        ? (seasons ? `${seasons} Season${seasons === 1 ? '' : 's'}` : '')
        : fmtRuntime(d?.runtime);
      const cert = certFromDetail(item.mediaType, d);
      map[`${item.mediaType}:${item.id}`] = { logoPath, duration, cert };
    }),
  );
  return map;
}

export const getDetail = (type, id) => tmdb(type === 'tv' ? 'tv_detail' : 'movie_detail', { id });
export const getSeason = (tvId, season) => tmdb('tv_season', { tvId, season });
export const getCollection = (id) => tmdb('collection', { id });
export const getPerson = (id) => tmdb('person_detail', { id });
export const getGenres = (type) => tmdb('genres', { type }).then((d) => d?.genres || []);

export const discover = (type, { genre, sortBy = 'popularity.desc', page = 1 } = {}) => {
  if (sortBy === 'now_playing' && type === 'movie') return tmdb('now_playing', { page });
  if (sortBy === 'on_the_air' && type === 'tv') return tmdb('on_the_air', { page });
  if (sortBy === 'top_rated' && !genre) return tmdb('top_rated', { type, page });
  return tmdb(type === 'movie' ? 'discover_movies' : 'discover_tv', {
    genre: genre || undefined,
    sort_by: sortBy === 'top_rated' ? 'vote_average.desc' : 'popularity.desc',
    'vote_count.gte': type === 'tv' ? 30 : 80,
    page,
  });
};

export async function searchFast(q) {
  const query = (q || '').trim();
  if (query.length < 2) return [];
  const d = await cachedReq(`/api/media/search?q=${encodeURIComponent(query)}&fast=1`, 180_000);
  const results = d?.results || [];
  const people = results.filter((x) => x.media_type === 'person').slice(0, 2);
  const titles = results.filter((x) => x.media_type !== 'person');
  return [...titles.slice(0, Math.max(0, 7 - people.length)), ...people].map(normalizeItem);
}

export async function searchFull(q) {
  const query = (q || '').trim();
  if (!query) return [];
  const d = await cachedReq(`/api/media/search?q=${encodeURIComponent(query)}`, 300_000);
  return (d?.results || []).map(normalizeItem);
}

export const getLiveMeta = () => cachedReq('/api/live/meta', 600_000);
export const getLiveChannels = ({ category = 'all', country = 'all', source = 'all', q = '', page = 1, limit = 36 } = {}) => {
  const qs = new URLSearchParams({ category, country, source, q, page: String(page), limit: String(limit) });
  return req(`/api/live/channels?${qs.toString()}`);
};

export const checkSelfHosted = (title, tmdbId, type) => {
  const qs = new URLSearchParams({ title: title || '', tmdbId: String(tmdbId), type });
  return req(`/api/media/check?${qs.toString()}`).catch(() => null);
};

// Personal data (Simplex cookie-scoped)
export const getHistory = () => req('/api/media/history').catch(() => []);
export const getFullHistory = () => req('/api/media/history/full').catch(() => []);
export const postHistory = (body) =>
  req('/api/media/history', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  }).catch(() => null);

export const deleteHistory = ({ tmdbId, mediaType, season, episode }) => {
  const qs = new URLSearchParams({ tmdbId: String(tmdbId), mediaType });
  if (season != null) qs.set('season', String(season));
  if (episode != null) qs.set('episode', String(episode));
  return req(`/api/media/history?${qs.toString()}`, { method: 'DELETE' }).catch(() => null);
};

export const getWatchlist = () =>
  req('/api/media/watchlist').then((d) => (Array.isArray(d) ? d : d?.entries || [])).catch(() => []);

export const toggleWatchlist = (body, remove = false) => {
  if (remove) {
    const qs = new URLSearchParams({ tmdbId: String(body.tmdbId), mediaType: body.mediaType });
    return req(`/api/media/watchlist?${qs.toString()}`, { method: 'DELETE' }).catch(() => null);
  }
  return req('/api/media/watchlist', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  }).catch(() => null);
};

export const me = () => req('/api/auth/me').catch(() => ({ authenticated: false }));
export const login = (username, password, register = false) =>
  req(`/api/auth/${register ? 'register' : 'login'}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
export const logout = () => req('/api/auth/logout', { method: 'POST' }).catch(() => null);

export function isAnimeItem(detail) {
  if (!detail) return false;
  const hasAnim = (detail.genres || []).some((g) => g.name === 'Animation' || g === 'Animation');
  if (!hasAnim) return false;
  return (
    detail.original_language === 'ja' ||
    (detail.origin_country || []).includes('JP') ||
    (detail.spoken_languages || []).some((l) => l.iso_639_1 === 'ja')
  );
}
