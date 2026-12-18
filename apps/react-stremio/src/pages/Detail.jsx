import React, { useEffect, useMemo, useState } from 'react';
import {
  certFromDetail,
  checkSelfHosted,
  fmtRuntime,
  getDetail,
  getHistory,
  getSeason,
  img,
  isAnimeItem,
  normalizeItem,
  pickLogoPath,
  ratingText,
} from '../lib/api.js';
import { PosterCard, Spinner } from '../components/PosterCard.jsx';
import { TmdbLogo } from '../components/TmdbLogo.jsx';
import CollectionSection from '../components/CollectionSection.jsx';
import { ArrowLeftIcon, BookmarkIcon, CloseIcon, PlayIcon } from '../components/Icons.jsx';
import { IFRAME_ALLOW } from '../lib/servers.js';

export default function Detail({
  type,
  id,
  openItem,
  openPerson,
  openDiscoverGenre,
  playWithPreferred,
  playDirect,
  inWatchlist,
  onToggleWatchlist,
  onBack,
}) {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [seasonN, setSeasonN] = useState(1);
  const [episodes, setEpisodes] = useState([]);
  const [epLoading, setEpLoading] = useState(false);
  const [historyMap, setHistoryMap] = useState({});
  const [selfHosted, setSelfHosted] = useState(null);
  const [overviewOpen, setOverviewOpen] = useState(false);
  const [trailerOpen, setTrailerOpen] = useState(false);

  useEffect(() => {
    let alive = true;
    setData(null);
    setError('');
    setSelfHosted(null);
    setOverviewOpen(false);
    setTrailerOpen(false);
    getDetail(type, id)
      .then((d) => {
        if (!alive) return;
        setData(d);
        const firstSeason = (d.seasons || []).find((s) => s.season_number > 0)?.season_number || 1;
        setSeasonN(firstSeason);
      })
      .catch((e) => alive && setError(e.message || 'Could not load title'));
    return () => { alive = false; };
  }, [type, id]);

  useEffect(() => {
    if (type !== 'tv' || !data) return undefined;
    let alive = true;
    setEpLoading(true);
    getSeason(id, seasonN)
      .then((d) => { if (alive) setEpisodes(d?.episodes || []); })
      .catch(() => { if (alive) setEpisodes([]); })
      .finally(() => { if (alive) setEpLoading(false); });
    return () => { alive = false; };
  }, [type, id, seasonN, data]);

  useEffect(() => {
    if (type !== 'tv' || !id) return undefined;
    let alive = true;
    getHistory().then((list) => {
      if (!alive || !Array.isArray(list)) return;
      const map = {};
      for (const e of list) {
        if (String(e.tmdbId) === String(id) && e.mediaType === 'tv' && e.season != null && e.episode != null) {
          map[`${e.season}-${e.episode}`] = e;
        }
      }
      setHistoryMap(map);
    });
    return () => { alive = false; };
  }, [type, id]);

  const title = data?.title || data?.name || '';
  useEffect(() => {
    if (!title) return undefined;
    let alive = true;
    checkSelfHosted(title, id, type).then((d) => {
      if (alive && d?.status === 'ready') setSelfHosted(d);
    });
    return () => { alive = false; };
  }, [title, id, type]);

  const item = useMemo(() => ({
    id: Number(id),
    mediaType: type,
    title,
    year: String(data?.release_date || data?.first_air_date || '').slice(0, 4),
    posterPath: data?.poster_path || null,
    backdropPath: data?.backdrop_path || null,
    rating: data?.vote_average || null,
    isAnime: isAnimeItem(data),
  }), [id, type, title, data]);

  const trailer = useMemo(() => {
    const vids = data?.videos?.results || [];
    return vids.find((v) => v.site === 'YouTube' && /trailer|teaser/i.test(v.type))
      || vids.find((v) => v.site === 'YouTube')
      || null;
  }, [data]);

  const similar = useMemo(() => {
    const raw = [...(data?.recommendations?.results || []), ...(data?.similar?.results || [])];
    const seen = new Set();
    const out = [];
    for (const r of raw) {
      if (!r?.id || !r?.poster_path) continue;
      const it = normalizeItem(r);
      const k = `${it.mediaType}-${it.id}`;
      if (seen.has(k)) continue;
      seen.add(k);
      out.push(it);
      if (out.length >= 16) break;
    }
    return out;
  }, [data]);

  if (error) return <div className="st-wrap"><div className="st-err">{error}</div></div>;
  if (!data) return <Spinner label="Loading details…" />;

  const logoPath = pickLogoPath(data);
  const year = item.year;
  const runtime = type === 'tv' ? '' : fmtRuntime(data.runtime);
  const seasons = (data.seasons || []).filter((s) => s.season_number > 0);
  const cert = certFromDetail(type, data);
  const score = ratingText(data.vote_average);
  const genres = data.genres || [];
  const cast = (data.credits?.cast || []).slice(0, 20);
  const director = (data.credits?.crew || []).find((c) => c.job === 'Director');
  const creators = data.created_by || [];
  const saved = inWatchlist?.(Number(id), type);

  const playTarget = () => {
    if (selfHosted?.streamUrl) {
      playDirect({ url: selfHosted.streamUrl, title, item, fileName: selfHosted.fileName });
      return;
    }
    playWithPreferred(item, { season: seasonN, episode: 1 });
  };

  return (
    <div className="st-detail-page">
      <section className="st-detail-hero">
        {data.backdrop_path && (
          <img className="st-detail-bg" src={img(data.backdrop_path, 'w1280')} alt="" />
        )}
        <div className="st-detail-scrim" />

        <div className="st-detail-zones">
          <div className="st-detail-left">
            <button type="button" className="st-back-btn" onClick={onBack} aria-label="Back">
              <ArrowLeftIcon size={18} />
            </button>

            {logoPath ? (
              <img className="st-detail-logo" src={img(logoPath, 'w500')} alt={title} draggable={false} />
            ) : (
              <h1>{title}</h1>
            )}

            {data.tagline ? <div className="st-detail-tagline">{data.tagline}</div> : null}

            <div className="st-detail-facts">
              {score ? (
                <span className="st-tmdb-pill">
                  <TmdbLogo size="md" />
                  <strong>{score}</strong>
                </span>
              ) : null}
              {year ? <span>{year}</span> : null}
              {cert ? <span className="st-cert">{cert}</span> : null}
              {runtime ? <span>{runtime}</span> : null}
              {type === 'tv' && seasons.length > 0 ? (
                <span>{seasons.length} Season{seasons.length === 1 ? '' : 's'}</span>
              ) : null}
            </div>

            {data.overview ? (
              <div className="st-overview-wrap">
                <p className={`st-detail-overview${overviewOpen ? ' is-open' : ''}`}>{data.overview}</p>
                {data.overview.length > 190 && (
                  <button type="button" className="st-more-link" onClick={() => setOverviewOpen((v) => !v)}>
                    {overviewOpen ? 'Less' : 'More'}
                  </button>
                )}
              </div>
            ) : null}

            {genres.length > 0 && (
              <div className="st-detail-group">
                <span className="st-group-label">GENRES</span>
                <div className="st-chip-wrap">
                  {genres.slice(0, 5).map((g) => (
                    <button
                      key={g.id}
                      type="button"
                      className="st-chip-btn"
                      onClick={() => openDiscoverGenre(type, g.id)}
                    >
                      {g.name}
                    </button>
                  ))}
                </div>
              </div>
            )}

            {(director || creators.length > 0) && (
              <div className="st-detail-crew">
                <span className="st-group-label">{director ? 'DIRECTOR' : 'CREATOR'}</span>
                <div className="st-chip-wrap">
                  {director ? (
                    <button type="button" className="st-chip-btn" onClick={() => openPerson(director.id)}>
                      {director.name}
                    </button>
                  ) : (
                    creators.map((cr) => (
                      <button key={cr.id} type="button" className="st-chip-btn" onClick={() => openPerson(cr.id)}>
                        {cr.name}
                      </button>
                    ))
                  )}
                </div>
              </div>
            )}

            <div className="st-detail-actions">
              <button type="button" className="st-btn st-btn-play" onClick={playTarget}>
                <PlayIcon size={17} />
                <span>{selfHosted ? 'Direct Play' : 'Play'}</span>
              </button>
              <button
                type="button"
                className={`st-circle-btn${saved ? ' is-active' : ''}`}
                onClick={() => onToggleWatchlist?.(item, saved)}
                aria-label={saved ? 'In Library' : 'Add to Library'}
                title={saved ? 'In Library' : 'Add to Library'}
              >
                <BookmarkIcon size={18} filled={saved} />
              </button>
              {trailer && (
                <button type="button" className="st-btn st-btn-glass" onClick={() => setTrailerOpen(true)}>
                  Trailer
                </button>
              )}
            </div>
          </div>

          <aside className="st-glass-panel">
            {type === 'tv' ? (
              <>
                <div className="st-panel-head">
                  <h3>Episodes</h3>
                  <select
                    className="st-select is-sm"
                    value={seasonN}
                    onChange={(e) => setSeasonN(Number(e.target.value))}
                    aria-label="Season"
                  >
                    {seasons.map((s) => (
                      <option key={s.id || s.season_number} value={s.season_number}>
                        Season {s.season_number}
                      </option>
                    ))}
                  </select>
                </div>
                <div className="st-panel-body">
                  {epLoading ? (
                    <Spinner label="" />
                  ) : episodes.length ? (
                    episodes.map((ep) => {
                      const hist = historyMap[`${seasonN}-${ep.episode_number}`];
                      const pct = hist?.duration ? Math.min(100, Math.round((hist.progress / hist.duration) * 100)) : 0;
                      return (
                        <button
                          key={ep.id || ep.episode_number}
                          type="button"
                          className="st-ep-row"
                          onClick={() => playWithPreferred(item, { season: seasonN, episode: ep.episode_number })}
                        >
                          <div className="st-ep-still">
                            {ep.still_path ? (
                              <img src={img(ep.still_path, 'w300')} alt="" loading="lazy" />
                            ) : (
                              <span>S{seasonN}E{ep.episode_number}</span>
                            )}
                            {pct > 0 && <span className="st-ep-prog"><i style={{ width: `${pct}%` }} /></span>}
                          </div>
                          <div className="st-ep-copy">
                            <div className="st-ep-title">
                              <span className="st-ep-num">E{ep.episode_number}</span>
                              {ep.name || `Episode ${ep.episode_number}`}
                            </div>
                            <div className="st-ep-meta">
                              {ep.runtime ? `${ep.runtime}m` : ''}
                              {ep.runtime && ep.air_date ? ' | ' : ''}
                              {ep.air_date || ''}
                            </div>
                            {ep.overview ? <div className="st-ep-overview">{ep.overview}</div> : null}
                          </div>
                          <span className="st-ep-play"><PlayIcon size={14} /></span>
                        </button>
                      );
                    })
                  ) : (
                    <div className="st-panel-empty">No episodes available for this season.</div>
                  )}
                </div>
              </>
            ) : (
              <>
                <div className="st-panel-head">
                  <h3>Playback</h3>
                </div>
                <div className="st-panel-body st-movie-panel">
                  <button
                    type="button"
                    className="st-stream-row is-primary"
                    onClick={() => playWithPreferred(item, { season: 1, episode: 1 })}
                  >
                    <div>
                      <div className="st-stream-name">Simplex Player</div>
                      <div className="st-stream-sub">40+ servers | switch inside player</div>
                    </div>
                    <span className="st-ep-play is-green"><PlayIcon size={15} /></span>
                  </button>

                  {selfHosted?.streamUrl && (
                    <button
                      type="button"
                      className="st-stream-row"
                      onClick={() => playDirect({ url: selfHosted.streamUrl, title, item, fileName: selfHosted.fileName })}
                    >
                      <div>
                        <div className="st-stream-name">My Server | Direct</div>
                        <div className="st-stream-sub">{selfHosted.fileName}</div>
                      </div>
                      <span className="st-ep-play is-green"><PlayIcon size={15} /></span>
                    </button>
                  )}

                  <div className="st-panel-facts">
                    {data.status && <div><span>Status</span><strong>{data.status}</strong></div>}
                    {data.original_language && <div><span>Language</span><strong>{data.original_language.toUpperCase()}</strong></div>}
                    {data.release_date && <div><span>Released</span><strong>{data.release_date}</strong></div>}
                  </div>
                </div>
              </>
            )}
          </aside>
        </div>
      </section>

      <div className="st-detail-sections">
        {data.belongs_to_collection && (
          <CollectionSection
            collectionId={data.belongs_to_collection.id}
            collectionName={data.belongs_to_collection.name}
            currentId={id}
            onOpen={openItem}
          />
        )}

        {cast.length > 0 && (
          <section className="st-section">
            <div className="st-section-head">
              <h2>Cast</h2>
            </div>
            <div className="st-cast-rail">
              {cast.map((c) => (
                <button
                  key={c.credit_id || c.id}
                  type="button"
                  className="st-cast-card"
                  onClick={() => openPerson(c.id)}
                >
                  <div className="st-cast-face">
                    {c.profile_path ? (
                      <img src={img(c.profile_path, 'w185')} alt={c.name} loading="lazy" />
                    ) : (
                      <span className="st-poster-fallback">{(c.name || '?').slice(0, 2).toUpperCase()}</span>
                    )}
                  </div>
                  <div className="st-cast-name">{c.name}</div>
                  {c.character ? <div className="st-cast-role">{c.character}</div> : null}
                </button>
              ))}
            </div>
          </section>
        )}

        {similar.length > 0 && (
          <section className="st-section">
            <div className="st-section-head">
              <h2>More Like This</h2>
            </div>
            <div className="st-scroller is-flush">
              {similar.map((it) => (
                <PosterCard
                  key={`${it.mediaType}-${it.id}`}
                  item={it}
                  variant="grid"
                  onOpen={openItem}
                  onPlay={playWithPreferred}
                />
              ))}
            </div>
          </section>
        )}
      </div>

      {trailerOpen && trailer && (
        <div className="st-modal-backdrop" onClick={() => setTrailerOpen(false)}>
          <div className="st-trailer-modal" onClick={(e) => e.stopPropagation()}>
            <div className="st-trailer-head">
              <span>{title} — Trailer</span>
              <button type="button" className="st-icon-btn" onClick={() => setTrailerOpen(false)} aria-label="Close trailer">
                <CloseIcon size={16} />
              </button>
            </div>
            <div className="st-trailer-frame">
              <iframe
                src={`https://www.youtube.com/embed/${trailer.key}?autoplay=1&rel=0&modestbranding=1`}
                title={`${title} Trailer`}
                allow={IFRAME_ALLOW}
                allowFullScreen
              />
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
