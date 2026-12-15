import React, { useEffect, useMemo, useState } from 'react';
import { getPerson, img, normalizeItem } from '../lib/api.js';
import { PosterCard, Spinner } from '../components/PosterCard.jsx';
import { ArrowLeftIcon } from '../components/Icons.jsx';

const PAGE_SIZE = 30;

function isSelfOrGuest(character) {
  if (!character) return false;
  const c = String(character).toLowerCase();
  return c.includes('self') || c.includes('guest');
}

function formatDate(v) {
  if (!v) return '';
  const d = new Date(v);
  return Number.isNaN(d.getTime()) ? v : d.toLocaleDateString('en-US', { year: 'numeric', month: 'short', day: 'numeric' });
}

export default function Person({ id, openItem, playItem, onBack }) {
  const [person, setPerson] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [filter, setFilter] = useState('all');
  const [page, setPage] = useState(1);
  const [bioOpen, setBioOpen] = useState(false);

  useEffect(() => {
    let alive = true;
    setLoading(true);
    setError('');
    setFilter('all');
    setPage(1);
    setBioOpen(false);
    getPerson(id)
      .then((d) => { if (alive) setPerson(d); })
      .catch((e) => { if (alive) setError(e.message || 'Could not load person'); })
      .finally(() => { if (alive) setLoading(false); });
    return () => { alive = false; };
  }, [id]);

  const credits = useMemo(() => {
    const raw = person?.combined_credits?.cast || [];
    const seen = new Set();
    const out = [];
    for (const c of raw) {
      if (c.media_type !== 'movie' && c.media_type !== 'tv') continue;
      const k = `${c.media_type}-${c.id}`;
      if (seen.has(k)) continue;
      seen.add(k);
      out.push(c);
    }
    out.sort((a, b) => {
      const aSelf = isSelfOrGuest(a.character) ? 1 : 0;
      const bSelf = isSelfOrGuest(b.character) ? 1 : 0;
      if (aSelf !== bSelf) return aSelf - bSelf;
      return (b.popularity || 0) - (a.popularity || 0);
    });
    return out.map(normalizeItem);
  }, [person]);

  const movies = useMemo(() => credits.filter((c) => c.mediaType === 'movie'), [credits]);
  const tv = useMemo(() => credits.filter((c) => c.mediaType === 'tv'), [credits]);
  const filtered = filter === 'movie' ? movies : filter === 'tv' ? tv : credits;
  const totalPages = Math.max(1, Math.ceil(filtered.length / PAGE_SIZE));
  const safePage = Math.min(page, totalPages);
  const pageItems = filtered.slice((safePage - 1) * PAGE_SIZE, safePage * PAGE_SIZE);

  if (loading) return <Spinner label="Loading profile…" />;
  if (error || !person) return <div className="st-wrap"><div className="st-err">{error || 'Person unavailable'}</div></div>;

  const facts = [
    person.known_for_department ? ['Known for', person.known_for_department] : null,
    person.birthday ? ['Born', formatDate(person.birthday)] : null,
    person.place_of_birth ? ['Birthplace', person.place_of_birth] : null,
    person.deathday ? ['Died', formatDate(person.deathday)] : null,
  ].filter(Boolean);

  return (
    <div className="st-wrap st-person-page">
      <button type="button" className="st-back-btn" onClick={onBack} aria-label="Back">
        <ArrowLeftIcon size={18} />
      </button>

      <div className="st-person-hero">
        <div className="st-person-photo">
          {person.profile_path ? (
            <img src={img(person.profile_path, 'w500')} alt={person.name} />
          ) : (
            <span className="st-poster-fallback">{(person.name || '?').slice(0, 2).toUpperCase()}</span>
          )}
        </div>
        <div className="st-person-copy">
          <h1>{person.name}</h1>
          {facts.length > 0 && (
            <div className="st-person-facts">
              {facts.map(([k, v]) => (
                <span key={k}>
                  <small>{k}</small> <strong>{v}</strong>
                </span>
              ))}
            </div>
          )}
          {person.biography && (
            <div className="st-overview-wrap">
              <p className={`st-person-bio${bioOpen ? ' is-open' : ''}`}>{person.biography}</p>
              {person.biography.length > 260 && (
                <button type="button" className="st-more-link" onClick={() => setBioOpen((v) => !v)}>
                  {bioOpen ? 'Show less' : 'More'}
                </button>
              )}
            </div>
          )}
        </div>
      </div>

      <div className="st-person-tabs">
        {[
          ['all', 'All', credits.length],
          ['movie', 'Movies', movies.length],
          ['tv', 'TV Shows', tv.length],
        ].map(([k, label, count]) => (
          <button
            key={k}
            type="button"
            className={`st-tab-pill${filter === k ? ' active' : ''}`}
            onClick={() => { setFilter(k); setPage(1); }}
          >
            <span>{label}</span>
            <span className="st-tab-count">{count}</span>
          </button>
        ))}
      </div>

      {pageItems.length > 0 ? (
        <div className="st-grid is-tight">
          {pageItems.map((it) => (
            <PosterCard
              key={`${it.mediaType}-${it.id}`}
              item={it}
              variant="grid"
              subText={it.character ? `as ${it.character}` : it.year}
              onOpen={openItem}
              onPlay={playItem}
            />
          ))}
        </div>
      ) : (
        <div className="st-empty">No credits available.</div>
      )}

      {totalPages > 1 && (
        <div className="st-pagination">
          <button
            type="button"
            className="st-page-btn"
            disabled={safePage <= 1}
            onClick={() => setPage((p) => Math.max(1, p - 1))}
          >
            Prev
          </button>
          <span className="st-page-info">Page {safePage} of {totalPages}</span>
          <button
            type="button"
            className="st-page-btn"
            disabled={safePage >= totalPages}
            onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
          >
            Next
          </button>
        </div>
      )}
    </div>
  );
}
