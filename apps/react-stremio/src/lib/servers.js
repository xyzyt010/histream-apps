import serverSpec from '../../../../shared-spec/servers.json';
import { SIMPLEX_BASE } from './api.js';

export const IFRAME_ALLOW = serverSpec.iframeAllow;
export const SERVERS = serverSpec.servers;

export function slugify(t) {
  return (t || '')
    .replace(/\s*[—–-]\s*s\d+e\d+.*$/i, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-|-$/g, '');
}

export function serverUrl(server, p) {
  const tpl = p.type === 'movie' ? server.movieUrl : server.tvUrl;
  if (!tpl) return '';
  const slug = slugify(p.title);
  let u = tpl
    .replaceAll('{tmdbId}', String(p.id))
    .replaceAll('{season}', String(p.season || 1))
    .replaceAll('{episode}', String(p.episode || 1))
    .replaceAll('{year}', String(p.year || ''))
    .replaceAll('{slug}', slug)
    .replaceAll('{title}', encodeURIComponent(p.title || ''));
  if (u.startsWith('/')) u = `${SIMPLEX_BASE}${u}`;
  return u;
}

export function orderedServers({ type = 'movie', isAnime = false, includeSelfHosted = false } = {}) {
  const list = SERVERS.filter((s) => {
    if (s.key === 'self-hosted') return includeSelfHosted;
    return type === 'movie' ? s.supportsMovie : s.supportsTv;
  });
  const regular = list.filter((s) => !s.anime && s.key !== 'self-hosted');
  const anime = list.filter((s) => s.anime).sort((a, b) => (a.animeRank ?? 50) - (b.animeRank ?? 50));
  const selfHosted = list.filter((s) => s.key === 'self-hosted');
  return isAnime ? [...anime, ...regular, ...selfHosted] : [...regular, ...anime, ...selfHosted];
}
