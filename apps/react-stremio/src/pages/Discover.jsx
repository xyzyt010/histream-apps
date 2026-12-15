import React, { useEffect, useState } from 'react';
import {
  certFromDetail,
  discover,
  fmtRuntime,
  getDetail,
  getGenres,
  img,
  pickLogoPath,
  ratingText,
  tmdbList,
} from '../lib/api.js';
import { PosterCard, Spinner } from '../components/PosterCard.jsx';
import { TmdbLogo } from '../components/TmdbLogo.jsx';
import { BookmarkIcon, PlayIcon } from '../components/Icons.jsx';

export default function Discover({
  type,
  genre,
  sort,
  openItem,
  openPerson,
  playItem,
  inWatchlist,
  onToggleWatchlist,
}) {
  const [mediaType, setMediaType] = useState(type === 'tv' ? 'tv' : 'movie');
  const [sortBy, setSortBy] = useState(sort || 'popular');
  const [genreId, setGenreId] = useState(genre || '');
  const [genreList, setGenreList] = useState([]);
  const [items, setItems] = useState([]);
  const [page, setPage] = useState(1);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState('');
  const [selected, setSelected] = useState(null);
  const [preview, setPreview] = useState(null);

  useEffect(() => { setMediaType(type === 'tv' ? 'tv' : 'movie'); }, [type]);
  useEffect(() => { if (sort) setSortBy(sort); }, [sort]);
  useEffect(() => { setGenreId(genre || ''); }, [genre]);

  useEffect(() => {
    getGenres(mediaType).then(setGenreList).catch(() => setGenreList([]));
  }, [mediaType]);

  useEffect(() => {
    let alive = true;
    setLoading(true);
    setError('');
    setPage(1);
    discover(mediaType, { genre: genreId || undefined, sortBy, page: 1 })
      .then((d) => {
        if (!alive) return;
        const list = tmdbList(d);
        setItems(list);
        setSelected(list[0] || null);
      })
      .catch((e) => alive && setError(e.message))
      .finally(() => alive && setLoading(false));
    return () => { alive = false; };
  }, [mediaType, genreId, sortBy]);

  useEffect(() => {
    if (!selected?.id) { setPreview(null); return undefined; }
    let alive = true;
    getDetail(selected.mediaType, selected.id)
      .then((d) => { if (alive) setPreview(d); })
      .catch(() => { if (alive) setPreview(null); });
    return () => { alive = false; };
  }, [selected?.id, selected?.mediaType]);

  const loadMore = async () => {
    if (loadingMore) return;
    setLoadingMore(true);
    const next = page + 1;
    try {
      const d = await discover(mediaType, { genre: genreId || undefined, sortBy, page: next });
      setItems((prev) => [...prev, ...tmdbList(d)]);
      setPage(next);
    } catch {}
    setLoadingMore(false);
  };

  const resetFilters = () => {
    setSortBy('popular');
    setGenreId('');
  };

  const previewLogo = pickLogoPath(preview);
  const previewScore = ratingText(preview?.vote_average ?? selected?.rating);
  const previewYear = (preview?.release_date || preview?.first_air_date || selected?.year || '').slice(0, 4);
  const previewRuntime = selected?.mediaType === 'tv'
    ? (preview?.number_of_seasons ? `${preview.number_of_seasons} Season${preview.number_of_seasons === 1 ? '' : 's'}` : '')
    : fmtRuntime(preview?.runtime);
  const previewCert = preview ? certFromDetail(selected?.mediaType || 'movie', preview) : '';
  const previewCast = (preview?.credits?.cast || []).slice(0, 6);
  const previewGenres = (preview?.genres || []).slice(0, 4);
  const saved = selected ? inWatchlist?.(selected.id, selected.mediaType) : false;

  return (
    <div className="st-discover">
      <div className="st-discover-toolbar">
        <select
          className="st-select"
          value={mediaType}
          onChange={(e) => { setMediaType(e.target.value); setGenreId(''); setSortBy('popular'); }}
          aria-label="Media type"
        >
          <option value="movie">Movies</option>
          <option value="tv">Series</option>
        </select>

        <select
          className="st-select"
          value={sortBy}
          onChange={(e) => setSortBy(e.target.value)}
          aria-label="Sort order"
        >
          <option value="popular">Popular</option>
          <option value="top_rated">Top Rated</option>
          <option value={mediaType === 'tv' ? 'on_the_air' : 'now_playing'}>
            {mediaType === 'tv' ? 'On The Air' : 'In Theaters'}
          </option>
        </select>

        <select
          className="st-select"
          value={genreId}
          onChange={(e) => setGenreId(e.target.value)}
          aria-label="Genre"
        >
          <option value="">All Genres</option>
          {genreList.map((g) => (
            <option key={g.id} value={String(g.id)}>{g.name}</option>
          ))}
        </select>

        {(genreId || sortBy !== 'popular') && (
          <button type="button" className="st-reset-btn" onClick={resetFilters}>
            Reset Filters
          </button>
        )}
      </div>

      {error ? <div className="st-wrap"><div className="st-err">{error}</div></div> : null}

      {loading ? (
        <Spinner label="Loading catalog…" />
      ) : items.length ? (
        <div className="st-discover-body">
          <div className="st-discover-main">
            <div className="st-grid">
              {items.map((it, idx) => (
                <PosterCard
                  key={`${it.mediaType}-${it.id}-${idx}`}
                  item={it}
                  variant="grid"
                  selected={selected?.id === it.id && selected?.mediaType === it.mediaType}
                  onOpen={(clicked) => {
                    if (window.innerWidth < 1024 || (selected?.id === clicked.id && selected?.mediaType === clicked.mediaType)) {
                      openItem(clicked);
                    } else {
                      setSelected(clicked);
                    }
                  }}
                  onPlay={playItem}
                />
              ))}
            </div>
            <div className="st-load-more">
              <button type="button" className="st-btn st-btn-glass" onClick={loadMore} disabled={loadingMore}>
                {loadingMore ? 'Loading…' : 'Load more'}
              </button>
            </div>
          </div>

          {selected && (
            <aside className="st-preview-panel">
              {preview?.backdrop_path && (
                <img className="st-preview-bg" src={img(preview.backdrop_path, 'w780')} alt="" />
              )}
              <div className="st-preview-inner">
                <div className="st-preview-head">
                  {previewLogo ? (
                    <img className="st-preview-logo" src={img(previewLogo, 'w500')} alt={selected.title} />
                  ) : (
                    <h3>{selected.title}</h3>
                  )}
                  <div className="st-preview-facts">
                    {previewRuntime ? <span>{previewRuntime}</span> : null}
                    {previewYear ? <span>{previewYear}</span> : null}
                    {previewCert ? <span className="st-cert">{previewCert}</span> : null}
                    {previewScore ? (
                      <span className="st-tmdb-inline">
                        <TmdbLogo size="sm" />
                        <strong>{previewScore}</strong>
                      </span>
                    ) : null}
                  </div>
                </div>

                {(preview?.overview || selected.overview) && (
                  <p className="st-preview-overview">{preview?.overview || selected.overview}</p>
                )}

                {previewGenres.length > 0 && (
                  <div className="st-preview-group">
                    <span className="st-group-label">GENRES</span>
                    <div className="st-chip-wrap">
                      {previewGenres.map((g) => (
                        <button
                          key={g.id}
                          type="button"
                          className="st-chip-btn"
                          onClick={() => setGenreId(String(g.id))}
                        >
                          {g.name}
                        </button>
                      ))}
                    </div>
                  </div>
                )}

                {previewCast.length > 0 && (
                  <div className="st-preview-group">
                    <span className="st-group-label">CAST</span>
                    <div className="st-chip-wrap">
                      {previewCast.map((c) => (
                        <button
                          key={c.credit_id || c.id}
                          type="button"
                          className="st-chip-btn"
                          onClick={() => openPerson(c.id)}
                        >
                          {c.name}
                        </button>
                      ))}
                    </div>
                  </div>
                )}

                <div className="st-preview-foot">
                  <button
                    type="button"
                    className={`st-circle-btn${saved ? ' is-active' : ''}`}
                    onClick={() => onToggleWatchlist?.(selected, saved)}
                    aria-label={saved ? 'Remove from Library' : 'Add to Library'}
                    title={saved ? 'In Library' : 'Add to Library'}
                  >
                    <BookmarkIcon size={17} filled={saved} />
                  </button>
                  <button
                    type="button"
                    className="st-show-pill"
                    onClick={() => openItem(selected)}
                  >
                    <span>Details</span>
                    <span className="st-green-dot" onClick={(e) => { e.stopPropagation(); playItem(selected); }}>
                      <PlayIcon size={15} />
                    </span>
                  </button>
                </div>
              </div>
            </aside>
          )}
        </div>
      ) : (
        <div className="st-empty">No titles matched this filter.</div>
      )}
    </div>
  );
}
