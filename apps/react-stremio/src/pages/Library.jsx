import React, { useEffect, useMemo, useState } from 'react';
import { deleteHistory, fmtLeft, getHistory, getWatchlist, toggleWatchlist } from '../lib/api.js';
import { PosterCard, Spinner } from '../components/PosterCard.jsx';

export default function Library({ openItem, playItem, refreshKey, onWatchlistSync }) {
  const [history, setHistory] = useState([]);
  const [watchlist, setWatchlist] = useState([]);
  const [tab, setTab] = useState('all'); // all | continue | watchlist
  const [typeFilter, setTypeFilter] = useState('all'); // all | movie | tv
  const [loading, setLoading] = useState(true);

  const load = async () => {
    const [h, w] = await Promise.all([getHistory(), getWatchlist()]);
    setHistory(
      (Array.isArray(h) ? h : []).map((x) => ({
        id: x.tmdbId,
        mediaType: x.mediaType === 'tv' ? 'tv' : 'movie',
        title: x.title || 'Untitled',
        posterPath: x.posterPath,
        season: x.season,
        episode: x.episode,
        progress: x.progress,
        duration: x.duration,
      })),
    );
    setWatchlist(
      (Array.isArray(w) ? w : []).map((x) => ({
        id: x.tmdbId,
        mediaType: x.mediaType === 'tv' ? 'tv' : 'movie',
        title: x.title || 'Untitled',
        posterPath: x.posterPath,
        year: x.year || '',
      })),
    );
    setLoading(false);
  };

  useEffect(() => { load(); }, [refreshKey]);

  const filterByType = (list) => (typeFilter === 'all' ? list : list.filter((x) => x.mediaType === typeFilter));
  const shownHistory = useMemo(() => filterByType(history), [history, typeFilter]);
  const shownWatchlist = useMemo(() => filterByType(watchlist), [watchlist, typeFilter]);

  const removeHistory = async (item) => {
    setHistory((prev) => prev.filter((x) => !(x.id === item.id && x.mediaType === item.mediaType)));
    await deleteHistory({ tmdbId: item.id, mediaType: item.mediaType, season: item.season, episode: item.episode });
  };

  const removeWatchlist = async (item) => {
    setWatchlist((prev) => prev.filter((x) => !(x.id === item.id && x.mediaType === item.mediaType)));
    await toggleWatchlist({ tmdbId: item.id, mediaType: item.mediaType, title: item.title, posterPath: item.posterPath, year: item.year }, true);
    onWatchlistSync?.();
  };

  if (loading) return <Spinner label="Loading library…" />;

  return (
    <div className="st-wrap">
      <div className="st-search-head">
        <div>
          <h1>Library</h1>
          <p className="st-sub">Synced with your Simplex account</p>
        </div>
        <div className="st-person-tabs">
          {[
            ['all', 'All'],
            ['continue', 'Continue Watching'],
            ['watchlist', 'Watchlist'],
          ].map(([k, label]) => (
            <button
              key={k}
              type="button"
              className={`st-tab-pill${tab === k ? ' active' : ''}`}
              onClick={() => setTab(k)}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      <div className="st-filter-pills">
        {[
          ['all', 'All'],
          ['movie', 'Movies'],
          ['tv', 'Series'],
        ].map(([k, label]) => (
          <button
            key={k}
            type="button"
            className={`st-chip-btn${typeFilter === k ? ' active' : ''}`}
            onClick={() => setTypeFilter(k)}
          >
            {label}
          </button>
        ))}
      </div>

      {(tab === 'all' || tab === 'continue') && (
        <section className="st-lib-section">
          <h2 className="st-lib-title">Continue Watching</h2>
          {shownHistory.length === 0 ? (
            <div className="st-empty-inline">Nothing in progress right now.</div>
          ) : (
            <div className="st-grid is-tight">
              {shownHistory.map((item, idx) => {
                const pct = item.duration ? Math.min(100, Math.round(((item.progress || 0) / item.duration) * 100)) : 28;
                const left = item.duration && item.progress ? fmtLeft(item.duration - item.progress) : '';
                const sub = [
                  item.mediaType === 'tv' && item.season ? `S${item.season} E${item.episode || 1}` : 'Movie',
                  left,
                ].filter(Boolean).join(' · ');
                return (
                  <PosterCard
                    key={`cw-${item.mediaType}-${item.id}-${idx}`}
                    item={item}
                    variant="grid"
                    badgeText={item.mediaType === 'tv' && item.season ? `S${item.season} E${item.episode || 1}` : ''}
                    progress={pct}
                    subText={sub}
                    onOpen={openItem}
                    onPlay={(it) => playItem(it, { season: it.season || 1, episode: it.episode || 1 })}
                    onRemove={removeHistory}
                  />
                );
              })}
            </div>
          )}
        </section>
      )}

      {(tab === 'all' || tab === 'watchlist') && (
        <section className="st-lib-section">
          <h2 className="st-lib-title">Watchlist</h2>
          {shownWatchlist.length === 0 ? (
            <div className="st-empty-inline">Bookmark any movie or series to save it here.</div>
          ) : (
            <div className="st-grid is-tight">
              {shownWatchlist.map((item, idx) => (
                <PosterCard
                  key={`wl-${item.mediaType}-${item.id}-${idx}`}
                  item={item}
                  variant="grid"
                  subText={[item.mediaType === 'tv' ? 'Series' : 'Movie', item.year].filter(Boolean).join(' · ')}
                  onOpen={openItem}
                  onPlay={playItem}
                  onRemove={removeWatchlist}
                />
              ))}
            </div>
          )}
        </section>
      )}
    </div>
  );
}
