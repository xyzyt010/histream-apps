import React, { useEffect, useState } from 'react';
import { getHistory, getWatchlist, deleteHistory, img } from '../lib/api.js';
import { Spinner, fmtLeft } from './ui.jsx';

export default function Library({ openItem, playItem, refreshKey }) {
  const [history, setHistory] = useState([]);
  const [watchlist, setWatchlist] = useState([]);
  const [loading, setLoading] = useState(true);

  const load = async () => {
    const [h, w] = await Promise.all([getHistory(), getWatchlist()]);
    setHistory(Array.isArray(h) ? h : []);
    setWatchlist(Array.isArray(w) ? w : (w?.entries || []));
    setLoading(false);
  };
  useEffect(() => { load(); }, [refreshKey]); // eslint-disable-line

  if (loading) return <Spinner label="Loading library…" />;
  return (
    <div className="wrap" style={{ maxWidth: 1100 }}>
      <span className="hero-kicker">Library</span>
      <h1 style={{ fontSize: 32, margin: '8px 0 4px' }}>Continue &amp; saved</h1>
      <p className="lede">Synced with your histream / simplex account (guest cookie on this device if you haven’t signed in).</p>

      <h2 style={{ marginTop: 30 }}>Continue Watching</h2>
      {history.length === 0 ? <p className="lede">Nothing here yet — press Play on anything and it will show up.</p> : history.map((h, i) => {
        const item = { id: h.tmdbId, mediaType: h.mediaType, title: h.title, posterPath: h.posterPath, season: h.season, episode: h.episode };
        const pct = h.duration ? Math.min(100, (h.progress / h.duration) * 100) : 0;
        return (
          <div className="lib-item" key={i} onClick={() => openItem(item)}>
            {h.posterPath ? <img src={img(h.posterPath, 'w185')} alt="" /> : <span style={{ width: 52 }} />}
            <div style={{ flex: 1, minWidth: 0 }}>
              <h3>{h.title} {h.mediaType === 'tv' && h.season ? <span className="chip" style={{ marginLeft: 6 }}>S{h.season} E{h.episode}</span> : null}</h3>
              <div className="s">{fmtLeft((h.duration || 0) - (h.progress || 0))}</div>
              <div className="progress"><i style={{ width: `${pct}%` }} /></div>
            </div>
            <button className="btn btn-play" style={{ padding: '10px 16px' }} onClick={(e) => { e.stopPropagation(); playItem(item, { season: h.season || 1, episode: h.episode || 1 }); }}>▶ Resume</button>
            <button className="mini danger x" onClick={async (e) => { e.stopPropagation(); await deleteHistory(`tmdbId=${h.tmdbId}&mediaType=${h.mediaType}${h.season ? `&season=${h.season}&episode=${h.episode}` : ''}`); load(); }}>Remove</button>
          </div>
        );
      })}

      <h2 style={{ marginTop: 40 }}>Library (Watchlist)</h2>
      {watchlist.length === 0 ? <p className="lede">Tap “+ Library” on any title to save it here.</p> : watchlist.map((w, i) => {
        const item = { id: w.tmdbId, mediaType: w.mediaType, title: w.title, posterPath: w.posterPath };
        return (
          <div className="lib-item" key={i} onClick={() => openItem(item)}>
            {w.posterPath ? <img src={img(w.posterPath, 'w185')} alt="" /> : <span style={{ width: 52 }} />}
            <div><h3>{w.title}</h3><div className="s">{w.mediaType === 'tv' ? 'Series' : 'Movie'}{w.year ? ` · ${w.year}` : ''}</div></div>
            <span className="mini x on">Saved</span>
          </div>
        );
      })}
    </div>
  );
}
