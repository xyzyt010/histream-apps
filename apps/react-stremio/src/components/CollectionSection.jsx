import React, { useEffect, useState } from 'react';
import { getCollection, img, normalizeItem } from '../lib/api.js';
import { ChevronLeftIcon, ChevronRightIcon } from './Icons.jsx';

export default function CollectionSection({ collectionId, collectionName, currentId, onOpen }) {
  const [collection, setCollection] = useState(null);

  useEffect(() => {
    if (!collectionId) return undefined;
    let alive = true;
    getCollection(collectionId)
      .then((d) => {
        if (alive && Array.isArray(d?.parts) && d.parts.length > 1) setCollection(d);
      })
      .catch(() => {});
    return () => { alive = false; };
  }, [collectionId]);

  if (!collection) return null;
  const parts = [...collection.parts]
    .sort((a, b) => new Date(a.release_date || 0) - new Date(b.release_date || 0))
    .map((p) => normalizeItem({ ...p, media_type: 'movie' }));
  if (parts.length < 2) return null;

  const currentIndex = parts.findIndex((p) => String(p.id) === String(currentId));
  const prevMovie = currentIndex > 0 ? parts[currentIndex - 1] : null;
  const nextMovie = currentIndex >= 0 && currentIndex < parts.length - 1 ? parts[currentIndex + 1] : null;

  return (
    <section className="st-collection">
      <div className="st-collection-head">
        <div>
          <span className="st-collection-kicker">Movie Series · {parts.length} films</span>
          <h3>{collection.name || collectionName}</h3>
        </div>
        <div className="st-collection-nav">
          {prevMovie ? (
            <button type="button" className="st-col-btn" onClick={() => onOpen(prevMovie)}>
              <ChevronLeftIcon size={14} />
              <span>{prevMovie.title}</span>
            </button>
          ) : null}
          {nextMovie ? (
            <button type="button" className="st-col-btn is-primary" onClick={() => onOpen(nextMovie)}>
              <span>{nextMovie.title}</span>
              <ChevronRightIcon size={14} />
            </button>
          ) : null}
        </div>
      </div>
      <div className="st-scroller is-compact">
        {parts.map((part) => {
          const isCurrent = String(part.id) === String(currentId);
          return (
            <div
              key={part.id}
              className={`st-col-card${isCurrent ? ' is-current' : ''}`}
              onClick={() => onOpen(part)}
              role="button"
              tabIndex={0}
              onKeyDown={(e) => {
                if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onOpen(part); }
              }}
            >
              <div className="st-col-poster">
                {part.posterPath ? (
                  <img src={img(part.posterPath, 'w342')} alt={part.title} loading="lazy" />
                ) : (
                  <span className="st-poster-fallback">{part.title.slice(0, 2)}</span>
                )}
                {isCurrent && <span className="st-now-badge">Current</span>}
              </div>
              <div className="st-col-title">{part.title}</div>
              {part.year ? <div className="st-col-year">{part.year}</div> : null}
            </div>
          );
        })}
      </div>
    </section>
  );
}
