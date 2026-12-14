// MDBList ratings aggregator — ONE call returns IMDb, TMDB, Rotten Tomatoes
// (critics + audience), Metacritic, Letterboxd, Trakt, RogerEbert.com, MDBList,
// MyAnimeList, SIMKL…  Docs: shared-spec/ratings.md
//   GET https://api.mdblist.com/imdb/{movie|show}/{tt}?apikey=KEY
//   GET https://api.mdblist.com/tmdb/{movie|show}/{id}?apikey=KEY  (no-IMDb fallback)
// The key is the user's own (free at mdblist.com → Preferences → API), stored only here.
const KEY_LS = 'hs_mdblist_key';
export const getMdblistKey = () => localStorage.getItem(KEY_LS) || '';
export const setMdblistKey = (k) => { k ? localStorage.setItem(KEY_LS, k.trim()) : localStorage.removeItem(KEY_LS); cache.clear(); };

const cache = new Map();
const pct = (v) => (v == null || v === '' || isNaN(+v) ? '' : `${Math.round(+v)}%`);
const agencies = {
  imdb:                  { label: 'IMDb',           icon: 'imdb',            fmt: (v) => (+v).toFixed(1) },
  tmdb:                  { label: 'TMDB',           icon: 'tmdb',            fmt: (v) => (+v <= 10 ? `${Math.round(+v * 10)}%` : pct(v)) },
  themoviedb:            { label: 'TMDB',           icon: 'tmdb',            fmt: (v) => (+v <= 10 ? `${Math.round(+v * 10)}%` : pct(v)) },
  rottentomatoes:        { label: 'RT Critics',     icon: 'rottentomatoes',  fmt: pct },
  rottentomatoes_audience:{ label: 'RT Audience',   icon: 'rt-audience',     fmt: pct },
  audience_score:        { label: 'RT Audience',    icon: 'rt-audience',     fmt: pct },
  metacritic:            { label: 'Metacritic',     icon: 'metacritic',      fmt: (v) => `${Math.round(+v)}` },
  metacritic_audience:   { label: 'MC Audience',    icon: 'metacritic',      fmt: (v) => `${Math.round(+v)}` },
  letterboxd:            { label: 'Letterboxd',     icon: 'letterboxd',      fmt: (v) => `${(+v).toFixed(1)}★` },
  trakt:                 { label: 'Trakt',          icon: 'trakt',           fmt: pct },
  rogerebert:            { label: 'RogerEbert.com', icon: 'rogerebert',      fmt: (v) => (+v > 0 && +v <= 4 ? '★'.repeat(Math.round(+v)) : pct(v)) },
  ebert:                 { label: 'RogerEbert.com', icon: 'rogerebert',      fmt: (v) => (+v > 0 && +v <= 4 ? '★'.repeat(Math.round(+v)) : pct(v)) },
  mdblist:               { label: 'MDBList',        icon: 'mdblist',         fmt: pct },
  mdb:                   { label: 'MDBList',        icon: 'mdblist',         fmt: pct },
  myanimelist:           { label: 'MyAnimeList',    icon: 'myanimelist',     fmt: (v) => (+v <= 10 ? (+v).toFixed(1) : `${Math.round(+v)}`) },
  mal:                   { label: 'MyAnimeList',    icon: 'myanimelist',     fmt: (v) => (+v <= 10 ? (+v).toFixed(1) : `${Math.round(+v)}`) },
  simkl:                 { label: 'SIMKL',          icon: 'simkl',           fmt: pct },
};
const ORDER = ['imdb', 'tmdb', 'themoviedb', 'rottentomatoes', 'rottentomatoes_audience', 'audience_score', 'metacritic', 'metacritic_audience', 'letterboxd', 'trakt', 'rogerebert', 'ebert', 'mdblist', 'mdb', 'myanimelist', 'mal', 'simkl'];
export const compactVotes = (v) => {
  if (v == null || v === '') return '';
  const n = +v; if (isNaN(n)) return '';
  if (n >= 1e6) return `${(n / 1e6).toFixed(1).replace(/\.0$/, '')}M`;
  if (n >= 1e3) return `${(n / 1e3).toFixed(1).replace(/\.0$/, '')}K`;
  return `${n}`;
};

function normalize(doc) {
  const out = [];
  const push = (source, value, score, votes, url) => {
    if (value == null || value === '' || value === 0) return;
    const key = String(source).toLowerCase();
    const meta = agencies[key];
    out.push({
      source: key, label: meta?.label || source, icon: meta?.icon || null,
      display: meta ? meta.fmt(value) : String(value),
      score: score != null && !isNaN(+score) ? +score : null,
      votes: compactVotes(votes), url: typeof url === 'string' && /^https?:/.test(url) ? url : null,
      order: ORDER.indexOf(key),
    });
  };
  if (Array.isArray(doc?.ratings)) {
    for (const r of doc.ratings) push(r.source, r.value, r.score, r.votes, r.url);
  } else if (doc?.ratings && typeof doc.ratings === 'object') {
    for (const [k, v] of Object.entries(doc.ratings)) push(k, typeof v === 'object' ? (v.value ?? v.score) : v, typeof v === 'object' ? v.score : null, typeof v === 'object' ? v.votes : null, typeof v === 'object' ? v.url : null);
  }
  if (doc?.score != null && !out.some((r) => r.source === 'mdblist' || r.source === 'mdb')) {
    push('mdblist', doc.score, doc.score, doc.votes, 'https://mdblist.com');
  }
  out.sort((a, b) => (a.order < 0 ? 99 : a.order) - (b.order < 0 ? 99 : b.order));
  return out;
}

// Returns {ratings:[…]} or throws (no-key handled by caller via getMdblistKey()).
export async function fetchRatings({ mediaType, tmdbId, imdbId }) {
  const kind = mediaType === 'tv' ? 'show' : 'movie';
  const ck = `${kind}:${imdbId || tmdbId}`;
  if (cache.has(ck)) return cache.get(ck);
  // 1) Backend proxy first (keyless for users — server holds MDBLIST_API_KEY,
  //    exactly like the TMDB proxy). Falls through when not configured.
  try {
    const qs = new URLSearchParams({ type: kind });
    if (imdbId) qs.set('imdb', imdbId); else qs.set('tmdb', String(tmdbId));
    const pres = await fetch(`${getBase()}/api/media/ratings?${qs}`);
    if (pres.ok) {
      const ratings = normalize(await pres.json());
      if (ratings.length) { cache.set(ck, ratings); return ratings; }
    }
  } catch {}
  // 2) Direct MDBList with the user's own key (Settings).
  const key = getMdblistKey();
  if (!key) throw new Error('no-key');
  const url = imdbId
    ? `https://api.mdblist.com/imdb/${kind}/${encodeURIComponent(imdbId)}?apikey=${encodeURIComponent(key)}`
    : `https://api.mdblist.com/tmdb/${kind}/${tmdbId}?apikey=${encodeURIComponent(key)}`;
  const res = await fetch(url);
  if (!res.ok) throw new Error(res.status === 401 ? 'MDBList key rejected (check Settings).' : `MDBList ${res.status}`);
  const doc = await res.json();
  const ratings = normalize(doc);
  cache.set(ck, ratings);
  return ratings;
}
export const ratingIcon = (icon) => `./ratings/${icon}.png`;
