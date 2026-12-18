import React, { useEffect, useMemo, useState } from 'react';
import { searchFull } from '../lib/api.js';
import { PosterCard, Spinner } from '../components/PosterCard.jsx';

export default function Search({ query, openItem, openPerson, playItem }) {
  const [results, setResults] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [filter, setFilter] = useState('all');

  useEffect(() => {
    const q = (query || '').trim();
    if (!q) { setResults([]); setError(''); return undefined; }
    let alive = true;
    setLoading(true);
    setError('');
    setFilter('all');
    searchFull(q)
      .then((list) => { if (alive) setResults(list); })
      .catch((e) => { if (alive) setError(e.message || 'Search failed'); })
      .finally(() => { if (alive) setLoading(false); });
    return () => { alive = false; };
  }, [query]);

  const counts = useMemo(() => ({
    all: results.length,
    movie: results.filter((x) => x.mediaType === 'movie').length,
    tv: results.filter((x) => x.mediaType === 'tv').length,
    person: results.filter((x) => x.mediaType === 'person').length,
  }), [results]);

  const visible = useMemo(() => {
    if (filter !== 'all') return results.filter((x) => x.mediaType === filter);
    // Titles first, people last (stable within each group).
    return [...results].sort((a, b) => (a.mediaType === 'person' ? 1 : 0) - (b.mediaType === 'person' ? 1 : 0));
  }, [results, filter]);

  if (!query?.trim()) {
    return <div className="st-empty">Type in the search bar above to find movies, series, or cast.</div>;
  }

  return (
    <div className="st-wrap">
      <div className="st-search-head">
        <div>
          <h1>Results for “{query}”</h1>
          {!loading && <p className="st-sub">{visible.length} {visible.length === 1 ? 'result' : 'results'}</p>}
        </div>
        <div className="st-person-tabs">
          {[
            ['all', 'All', counts.all],
            ['movie', 'Movies', counts.movie],
            ['tv', 'Series', counts.tv],
            ['person', 'People', counts.person],
          ].map(([k, label, n]) => (
            <button
              key={k}
              type="button"
              className={`st-tab-pill${filter === k ? ' active' : ''}`}
              onClick={() => setFilter(k)}
            >
              <span>{label}</span>
              <span className="st-tab-count">{n}</span>
            </button>
          ))}
        </div>
      </div>

      {error ? <div className="st-err">{error}</div> : null}
      {loading ? (
        <Spinner label="Searching Simplex…" />
      ) : visible.length ? (
        <div className="st-grid is-tight">
          {visible.map((it, idx) => (
            <PosterCard
              key={`${it.mediaType}-${it.id}-${idx}`}
              item={it}
              variant="grid"
              onOpen={(clicked) => (clicked.mediaType === 'person' ? openPerson(clicked.id) : openItem(clicked))}
              onPlay={playItem}
            />
          ))}
        </div>
      ) : (
        <div className="st-empty">Nothing matched “{query}”.</div>
      )}
    </div>
  );
}
