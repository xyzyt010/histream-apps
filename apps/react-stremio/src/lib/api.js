// Histream/Simplex backend client — same contract as histream.dpdns.org:
//   GET {base}/api/tmdb?action=...   TMDB proxy (key stays server-side)
//   /api/media/history|watchlist    guest-cookie scoped personal data
//   /api/auth/*                     shared histream/simplex account
export const DEFAULT_BACKENDS = [
  { label: 'histream', url: 'https://histream.dpdns.org' },
  { label: 'simplex', url: 'https://simplex.yellod.dpdns.org' },
];
const IMG = 'https://image.tmdb.org/t/p';
export const img = (path, size = 'w500') => (path ? `${IMG}/${size}${path}` : '');

let base = localStorage.getItem('hs_backend') || DEFAULT_BACKENDS[0].url;
export const getBase = () => base.replace(/\/$/, '');
export function setBase(url) {
  base = (url || '').replace(/\/$/, '');
  localStorage.setItem('hs_backend', base);
}

async function req(url, opts = {}) {
  const res = await fetch(url, { credentials: 'include', headers: { Accept: 'application/json' }, ...opts });
  if (!res.ok) throw new Error((await res.json().catch(() => null))?.error || `Request failed (${res.status})`);
  return res.json();
}
export const tmdb = (action, params = {}) => {
  const qs = new URLSearchParams({ action });
  for (const [k, v] of Object.entries(params)) if (v !== undefined && v !== null && v !== '') qs.set(k, String(v));
  return req(`${getBase()}/api/tmdb?${qs}`);
};
export const tmdbList = (d) => (d?.results || []).map(normalizeTmdb);
export function normalizeTmdb(r) {
  return {
    id: r.id, mediaType: r.media_type === 'tv' ? 'tv' : r.media_type === 'movie' ? 'movie' : (r.name ? 'tv' : 'movie'),
    title: r.title || r.name || '', posterPath: r.poster_path, backdropPath: r.backdrop_path,
    year: (r.release_date || r.first_air_date || '').slice(0, 4), rating: r.vote_average, overview: r.overview,
  };
}
export const detail = (type, id) => tmdb(type === 'movie' ? 'movie_detail' : 'tv_detail', { id });
export const season = (tvId, s) => tmdb('tv_season', { tvId, season: s });
export const searchAll = (q, page = 1) => tmdb('search', { q, page });
export const discover = (type, { genre, page = 1 } = {}) =>
  tmdb(type === 'movie' ? 'discover_movies' : 'discover_tv', { genre, page });
export const genres = (type) => tmdb('genres', { type }).then((d) => d.genres || []);

// personal data
export const getHistory = () => req(`${getBase()}/api/media/history`).catch(() => []);
export const postHistory = (body) =>
  req(`${getBase()}/api/media/history`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }).catch(() => null);
export const deleteHistory = (qs) => req(`${getBase()}/api/media/history?${qs}`, { method: 'DELETE' }).catch(() => null);
export const getWatchlist = () => req(`${getBase()}/api/media/watchlist`).then((d) => d?.entries || d || []).catch(() => []);
export const postWatchlist = (body, remove = false) =>
  req(`${getBase()}/api/media/watchlist`, { method: remove ? 'DELETE' : 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }).catch(() => null);
export const me = () => req(`${getBase()}/api/auth/me`).catch(() => ({ authenticated: false }));
export const login = (username, password, register = false) =>
  req(`${getBase()}/api/auth/${register ? 'register' : 'login'}`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ username, password }) });
