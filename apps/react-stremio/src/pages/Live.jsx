import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import Hls from 'hls.js';
import { getLiveChannels, getLiveMeta } from '../lib/api.js';
import { IFRAME_ALLOW } from '../lib/servers.js';
import { Spinner } from '../components/PosterCard.jsx';
import { CloseIcon, SearchIcon } from '../components/Icons.jsx';

const FAV_KEY = 'simplex_live_favs';
function loadFavs() {
  try { return JSON.parse(localStorage.getItem(FAV_KEY) || '[]'); } catch { return []; }
}

function isYouTubeUrl(u) {
  return /youtube\.com|youtu\.be/i.test(String(u || ''));
}

function toYouTubeEmbed(url) {
  const m = String(url || '').match(/(?:v=|\/live\/|youtu\.be\/|\/embed\/)([A-Za-z0-9_-]{6,})/);
  return m ? `https://www.youtube.com/embed/${m[1]}?autoplay=1&rel=0` : url;
}

export default function Live() {
  const [channels, setChannels] = useState([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(1);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [categories, setCategories] = useState([]);
  const [countries, setCountries] = useState([]);
  const [category, setCategory] = useState('all');
  const [country, setCountry] = useState('all');
  const [source, setSource] = useState('all');
  const [query, setQuery] = useState('');
  const [favorites, setFavorites] = useState(loadFavs);
  const [active, setActive] = useState(null);
  const [streamIdx, setStreamIdx] = useState(0);
  const [playerErr, setPlayerErr] = useState('');
  const videoRef = useRef(null);

  useEffect(() => {
    getLiveMeta()
      .then((m) => {
        if (m?.categories) setCategories(m.categories);
        if (m?.countries) setCountries(m.countries);
      })
      .catch(() => {});
  }, []);

  const fetchList = useCallback(async (cat, ctry, src, q, pageNum, append) => {
    if (append) setLoadingMore(true); else setLoading(true);
    try {
      const effectiveCat = cat === 'favorites' ? 'all' : cat;
      const d = await getLiveChannels({ category: effectiveCat, country: ctry, source: src, q, page: pageNum, limit: 36 });
      setChannels((prev) => (append ? [...prev, ...(d?.channels || [])] : (d?.channels || [])));
      setTotal(d?.total || 0);
    } catch {
      if (!append) { setChannels([]); setTotal(0); }
    } finally {
      setLoading(false);
      setLoadingMore(false);
    }
  }, []);

  useEffect(() => {
    const t = setTimeout(() => {
      setPage(1);
      fetchList(category, country, source, query, 1, false);
    }, 180);
    return () => clearTimeout(t);
  }, [category, country, source, query, fetchList]);

  const toggleFav = (id, e) => {
    e?.stopPropagation();
    setFavorites((prev) => {
      const next = prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id];
      try { localStorage.setItem(FAV_KEY, JSON.stringify(next)); } catch {}
      return next;
    });
  };

  const visible = useMemo(
    () => (category === 'favorites' ? channels.filter((c) => favorites.includes(c.id)) : channels),
    [channels, favorites, category],
  );

  const streams = active?.streams?.length ? active.streams : active ? [{ url: active.primaryStream }] : [];
  const streamUrl = streams[Math.min(streamIdx, streams.length - 1)]?.url || active?.primaryStream || '';
  const isYt = active ? (active.source === 'youtube' || isYouTubeUrl(streamUrl)) : false;

  useEffect(() => {
    const video = videoRef.current;
    if (!active || isYt || !video || !streamUrl) return undefined;
    setPlayerErr('');
    let hls = null;
    if (Hls.isSupported()) {
      hls = new Hls({ enableWorker: true });
      hls.loadSource(streamUrl);
      hls.attachMedia(video);
      hls.on(Hls.Events.ERROR, (_e, d) => {
        if (d?.fatal) setPlayerErr('Channel stream failed to start.');
      });
    } else if (video.canPlayType('application/vnd.apple.mpegurl')) {
      video.src = streamUrl;
    } else {
      setPlayerErr('Stream format unsupported in this browser.');
    }
    video.play?.().catch(() => {});
    return () => { try { hls?.destroy(); } catch {} };
  }, [active?.id, streamUrl, isYt]);

  return (
    <div className="st-wrap">
      <div className="st-search-head">
        <div>
          <h1>Live TV</h1>
          <p className="st-sub">Channels from Simplex</p>
        </div>
        <div className="st-live-search">
          <SearchIcon size={15} />
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Filter channels…"
            aria-label="Filter live channels"
          />
        </div>
      </div>

      <div className="st-discover-toolbar is-inline">
        <select className="st-select" value={source} onChange={(e) => setSource(e.target.value)} aria-label="Source">
          <option value="all">All Sources</option>
          <option value="broadcast">IPTV Broadcast</option>
          <option value="youtube">YouTube Live</option>
        </select>
        <select className="st-select" value={country} onChange={(e) => setCountry(e.target.value)} aria-label="Country">
          {countries.length ? countries.map((c) => (
            <option key={c.code} value={c.code}>{c.name}</option>
          )) : <option value="all">All Countries</option>}
        </select>
      </div>

      <div className="st-filter-pills">
        <button type="button" className={`st-chip-btn${category === 'all' ? ' active' : ''}`} onClick={() => setCategory('all')}>All</button>
        <button type="button" className={`st-chip-btn${category === 'favorites' ? ' active' : ''}`} onClick={() => setCategory('favorites')}>
          Favorites{favorites.length ? ` (${favorites.length})` : ''}
        </button>
        {categories.filter((c) => c.id !== 'all').slice(0, 14).map((c) => (
          <button
            key={c.id}
            type="button"
            className={`st-chip-btn${category === c.id ? ' active' : ''}`}
            onClick={() => setCategory(c.id)}
          >
            {c.name}
          </button>
        ))}
      </div>

      {loading ? (
        <Spinner label="Loading channels…" />
      ) : visible.length ? (
        <>
          <div className="st-live-grid">
            {visible.map((ch) => {
              const fav = favorites.includes(ch.id);
              return (
                <div
                  key={ch.id}
                  className="st-live-card"
                  role="button"
                  tabIndex={0}
                  onClick={() => { setActive(ch); setStreamIdx(0); setPlayerErr(''); }}
                  onKeyDown={(e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); setActive(ch); setStreamIdx(0); } }}
                >
                  <div className="st-live-logo">
                    {ch.logo ? (
                      <img src={ch.logo} alt="" loading="lazy" onError={(e) => { e.currentTarget.style.display = 'none'; }} />
                    ) : (
                      <span>{(ch.name || '?').slice(0, 2).toUpperCase()}</span>
                    )}
                    <span className="st-live-dot" />
                  </div>
                  <div className="st-live-info">
                    <div className="st-live-name">{ch.name}</div>
                    <div className="st-live-meta">{ch.country?.name || 'Worldwide'} · {ch.primaryCategory || 'Live'}</div>
                  </div>
                  <button
                    type="button"
                    className={`st-fav-btn${fav ? ' is-fav' : ''}`}
                    onClick={(e) => toggleFav(ch.id, e)}
                    aria-label="Favorite channel"
                  >
                    {fav ? '♥' : '♡'}
                  </button>
                </div>
              );
            })}
          </div>
          {channels.length < total && category !== 'favorites' && (
            <div className="st-load-more">
              <button
                type="button"
                className="st-btn st-btn-glass"
                disabled={loadingMore}
                onClick={() => { const next = page + 1; setPage(next); fetchList(category, country, source, query, next, true); }}
              >
                {loadingMore ? 'Loading…' : 'Load more'}
              </button>
            </div>
          )}
        </>
      ) : (
        <div className="st-empty">No live channels matched.</div>
      )}

      {active && (
        <div className="st-modal-backdrop" onClick={() => setActive(null)}>
          <div className="st-trailer-modal" onClick={(e) => e.stopPropagation()}>
            <div className="st-trailer-head">
              <span>{active.name}</span>
              <button type="button" className="st-icon-btn" onClick={() => setActive(null)} aria-label="Close channel">
                <CloseIcon size={16} />
              </button>
            </div>
            <div className="st-trailer-frame">
              {isYt ? (
                <iframe src={toYouTubeEmbed(streamUrl)} title={active.name} allow={IFRAME_ALLOW} allowFullScreen />
              ) : (
                <video ref={videoRef} controls playsInline autoPlay style={{ width: '100%', height: '100%', background: '#000' }} />
              )}
            </div>
            {playerErr ? <div className="st-err" style={{ margin: 12 }}>{playerErr}</div> : null}
          </div>
        </div>
      )}
    </div>
  );
}
