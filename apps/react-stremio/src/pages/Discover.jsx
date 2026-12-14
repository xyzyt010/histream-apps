import React, { useEffect, useState } from 'react';
import { discover, genres as fetchGenres, searchAll, tmdbList } from '../lib/api.js';
import { PosterCard, Spinner } from './ui.jsx';

// Discover (Stremio) + Search results share this grid page.
export default function Discover({ query, type, genre, openItem, playItem }) {
  const [mediaType, setMediaType] = useState(type === 'tv' ? 'tv' : 'movie');
  const [genreId, setGenreId] = useState(genre || '');
  const [genreList, setGenreList] = useState([]);
  const [items, setItems] = useState([]);
  const [page, setPage] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => { setMediaType(type === 'tv' ? 'tv' : 'movie'); }, [type]);
  useEffect(() => { setGenreId(genre || ''); }, [genre]);
  useEffect(() => { fetchGenres(mediaType).then((g) => setGenreList(g)).catch(() => {}); }, [mediaType]);

  useEffect(() => {
    let alive = true;
    setLoading(true); setError(''); setPage(1);
    const load = query
      ? searchAll(query).then((d) => tmdbList(d).filter((x) => x.mediaType === mediaType || !type))
      : discover(mediaType, { genre: genreId || undefined }).then((d) => tmdbList(d));
    load.then((list) => alive && setItems(list)).catch((e) => alive && setError(e.message)).finally(() => alive && setLoading(false));
    return () => { alive = false; };
  }, [query, mediaType, genreId]); // eslint-disable-line

  const loadMore = async () => {
    const next = page + 1;
    try {
      const d = query ? await searchAll(query, next) : await discover(mediaType, { genre: genreId || undefined, page: next });
      setItems((v) => [...v, ...tmdbList(d)]); setPage(next);
    } catch {}
  };

  return (
    <div>
      <div className="filters">
        <div className="seg">
          <button className={mediaType === 'movie' ? 'on' : ''} onClick={() => setMediaType('movie')}>Movies</button>
          <button className={mediaType === 'tv' ? 'on' : ''} onClick={() => setMediaType('tv')}>Series</button>
        </div>
        {!query && genreList.map((g) => (
          <button key={g.id} className={`gchip ${String(genreId) === String(g.id) ? 'on' : ''}`} onClick={() => setGenreId(String(genreId) === String(g.id) ? '' : g.id)}>{g.name}</button>
        ))}
        {query ? <span className="chip purple">Search: “{query}”</span> : null}
      </div>
      {error ? <div className="wrap"><div className="err">{error}</div></div> : null}
      {loading ? <Spinner /> : items.length ? (
        <>
          <div className="grid">
            {items.map((it, i) => <PosterCard key={`${it.id}-${it.mediaType}-${i}`} item={it} onOpen={openItem} onPlay={playItem} />)}
          </div>
          <div style={{ textAlign: 'center', paddingBottom: 50 }}><button className="btn btn-ghost" onClick={loadMore}>Load more</button></div>
        </>
      ) : <div className="empty">Nothing found. Try the other tab or a different spelling.</div>}
    </div>
  );
}
