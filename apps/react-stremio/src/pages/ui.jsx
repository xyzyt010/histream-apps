import React from 'react';
import { img } from '../lib/api.js';

export const Spinner = ({ label = 'Loading…' }) => (
  <div className="spin"><div className="ring" /><div>{label}</div></div>
);
export const PlayGlyph = () => (
  <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor"><path d="M8 5v14l11-7z" /></svg>
);
export function PosterCard({ item, onOpen, onPlay }) {
  const poster = item.poster || img(item.posterPath, 'w500');
  return (
    <div className="poster" onClick={() => onOpen(item)}>
      <div className="art">
        {poster ? <img src={poster} alt={item.title} loading="lazy" /> : null}
        {item.rating ? <span className="rate">★ {Number(item.rating).toFixed(1)}</span> : null}
        <div className="hover-play" onClick={(e) => { e.stopPropagation(); onPlay?.(item); }}>
          <span><svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor"><path d="M8 5v14l11-7z" /></svg></span>
        </div>
      </div>
      <h3>{item.title}</h3>
      <p className="sub">{item.year || ''}{item.mediaType === 'tv' ? ' · Series' : ''}</p>
    </div>
  );
}
export function WideCard({ item, onOpen }) {
  const bg = item.backdrop || img(item.backdropPath, 'w780');
  return (
    <div className="wide-card" onClick={() => onOpen(item)}>
      <div className="art">{bg ? <img src={bg} alt={item.title} loading="lazy" /> : null}
        {item.rating ? <span className="rate" style={{ position: 'absolute', top: 8, left: 8, padding: '3px 7px', borderRadius: 6, background: '#000a', fontSize: 11, fontWeight: 800, color: '#ffd28a' }}>★ {Number(item.rating).toFixed(1)}</span> : null}
      </div>
      <h3>{item.title}</h3><p className="sub">{item.year || ''}</p>
    </div>
  );
}
export function Row({ title, source, items, onOpen, onPlay, moreHref }) {
  if (!items?.length) return null;
  return (
    <section className="row">
      <div className="row-head"><h2>{title}</h2>{source ? <span className="src">{source}</span> : null}
        {moreHref ? <a href={moreHref}>MORE&nbsp;›</a> : null}</div>
      <div className="scroller">
        {items.map((it, i) => <PosterCard key={`${it.id}-${it.mediaType}-${i}`} item={it} onOpen={onOpen} onPlay={onPlay} />)}
      </div>
    </section>
  );
}
export const fmtRuntime = (m) => (!m ? '' : m >= 60 ? `${Math.floor(m / 60)}h ${m % 60}m` : `${m}m`);
export const fmtLeft = (s) => (!s || s <= 0 ? '' : s > 3600 ? `${Math.floor(s / 3600)}h ${Math.floor((s % 3600) / 60)}m left` : `${Math.floor(s / 60)}m left`);
