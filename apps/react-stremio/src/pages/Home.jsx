import React, { useEffect, useRef, useState } from 'react';
import {
  deleteHistory,
  getHeroCompactMeta,
  getHistory,
  img,
  ratingText,
  tmdb,
  tmdbList,
} from '../lib/api.js';
import { BoardRow, Spinner } from '../components/PosterCard.jsx';
import { TmdbLogo } from '../components/TmdbLogo.jsx';
import { PlayIcon } from '../components/Icons.jsx';

export default function Home({ openItem, playItem, refreshKey }) {
  const [heroItems, setHeroItems] = useState([]);
  const [heroMeta, setHeroMeta] = useState({});
  const [hi, setHi] = useState(0);
  const [rows, setRows] = useState([]);
  const [history, setHistory] = useState([]);
  const [loading, setLoading] = useState(true);
  const [heroPaused, setHeroPaused] = useState(false);
  const dragRef = useRef(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let alive = true;
    (async () => {
      try {
        const [trendingAll, trendingM, trendingTv, nowP, topM, popTv, topTv] = await Promise.all([
          tmdb('trending', { type: 'all' }),
          tmdb('trending', { type: 'movie' }),
          tmdb('trending', { type: 'tv' }),
          tmdb('now_playing', {}),
          tmdb('top_rated', { type: 'movie' }),
          tmdb('popular', { type: 'tv' }),
          tmdb('top_rated', { type: 'tv' }),
        ]);
        if (!alive) return;
        const heroes = tmdbList(trendingAll).filter((x) => x.backdropPath && x.mediaType !== 'person').slice(0, 6);
        setHeroItems(heroes);
        setRows([
          { title: 'Trending Movies', items: tmdbList(trendingM), seeAll: '#/discover?type=movie&sort=popular' },
          { title: 'Trending Series', items: tmdbList(trendingTv), seeAll: '#/discover?type=tv&sort=popular' },
          { title: 'In Theaters', items: tmdbList(nowP), seeAll: '#/discover?type=movie&sort=now_playing', inCinema: true },
          { title: 'Top Rated Movies', items: tmdbList(topM), seeAll: '#/discover?type=movie&sort=top_rated' },
          { title: 'Popular Series', items: tmdbList(popTv), seeAll: '#/discover?type=tv&sort=popular' },
          { title: 'Top Rated Series', items: tmdbList(topTv), seeAll: '#/discover?type=tv&sort=top_rated' },
        ]);
        setLoading(false);
        getHeroCompactMeta(heroes).then((meta) => {
          if (alive) setHeroMeta(meta);
        });
      } catch (e) {
        if (alive) {
          setError(e.message || 'Could not load Simplex catalog');
          setLoading(false);
        }
      }
    })();
    return () => { alive = false; };
  }, []);

  useEffect(() => {
    let alive = true;
    getHistory().then((h) => {
      if (!alive || !Array.isArray(h)) return;
      setHistory(
        h.map((x) => ({
          id: x.tmdbId,
          mediaType: x.mediaType === 'tv' ? 'tv' : 'movie',
          title: x.title || 'Untitled',
          posterPath: x.posterPath,
          backdropPath: x.backdropPath,
          season: x.season,
          episode: x.episode,
          progress: x.progress,
          duration: x.duration,
        })),
      );
    });
    return () => { alive = false; };
  }, [refreshKey]);

  useEffect(() => {
    if (heroItems.length < 2 || heroPaused) return undefined;
    const t = setTimeout(() => setHi((v) => (v + 1) % heroItems.length), 7000);
    return () => clearTimeout(t);
  }, [heroItems.length, hi, heroPaused]);

  const heroStep = (d) => {
    if (heroItems.length < 2) return;
    setHi((v) => (v + d + heroItems.length) % heroItems.length);
  };

  const removeHistoryItem = async (item) => {
    setHistory((prev) => prev.filter((x) => !(x.id === item.id && x.mediaType === item.mediaType)));
    await deleteHistory({
      tmdbId: item.id,
      mediaType: item.mediaType,
      season: item.season,
      episode: item.episode,
    });
  };

  if (loading) return <Spinner label="Loading board…" />;

  const hero = heroItems[hi];
  const meta = hero ? heroMeta[`${hero.mediaType}:${hero.id}`] : null;
  const heroScore = hero ? ratingText(hero.rating) : '';

  return (
    <div className="st-board">
      {hero && (
        <section
          className="st-hero"
          onPointerDown={(e) => { dragRef.current = e.clientX; setHeroPaused(true); }}
          onPointerUp={(e) => {
            const startX = dragRef.current;
            dragRef.current = null;
            setHeroPaused(false);
            if (startX == null) return;
            const dx = e.clientX - startX;
            if (dx > 45) heroStep(-1);
            else if (dx < -45) heroStep(1);
          }}
          onPointerCancel={() => { dragRef.current = null; setHeroPaused(false); }}
          onPointerEnter={() => setHeroPaused(true)}
          onPointerLeave={() => setHeroPaused(false)}
        >
          <img
            key={hero.backdropPath}
            draggable={false}
            className="st-hero-bg"
            src={img(hero.backdropPath, 'w1280')}
            alt=""
          />
          <div className="st-hero-scrim" />

          <div className="st-hero-in">
            {meta?.logoPath ? (
              <img
                className="st-hero-logo"
                src={img(meta.logoPath, 'w500')}
                alt={hero.title}
                draggable={false}
              />
            ) : (
              <h1>{hero.title}</h1>
            )}

            <div className="st-hero-meta">
              {heroScore ? (
                <span className="st-tmdb-pill">
                  <TmdbLogo size="md" />
                  <strong>{heroScore}</strong>
                </span>
              ) : null}
              {hero.year ? <span>{hero.year}</span> : null}
              {meta?.duration ? <span>{meta.duration}</span> : null}
              {meta?.cert ? <span className="st-cert">{meta.cert}</span> : null}
            </div>

            <div className="st-hero-actions">
              <button type="button" className="st-btn st-btn-play" onClick={() => playItem(hero)}>
                <PlayIcon size={17} />
                <span>Play</span>
              </button>
              <button type="button" className="st-btn st-btn-glass" onClick={() => openItem(hero)}>
                More details
              </button>
            </div>
          </div>

          {heroItems.length > 1 && (
            <>
              <div className="st-hero-dots" role="tablist" aria-label="Featured titles">
                {heroItems.map((it, idx) => (
                  <button
                    key={`${it.mediaType}-${it.id}`}
                    type="button"
                    className={`st-hero-dot${idx === hi ? ' active' : ''}`}
                    onClick={() => setHi(idx)}
                    aria-label={it.title}
                    aria-selected={idx === hi}
                  >
                    {idx === hi ? (
                      <span
                        key={`${it.id}-${hi}`}
                        className={`st-hero-dot-fill${heroPaused ? ' is-paused' : ''}`}
                        style={{ animationDuration: '7s' }}
                      />
                    ) : null}
                  </button>
                ))}
              </div>
            </>
          )}
        </section>
      )}

      {error ? (
        <div className="st-wrap">
          <div className="st-err">Unable to reach Simplex ({error}).</div>
        </div>
      ) : null}

      <div className="st-rows">
        {history.length > 0 && (
          <BoardRow
            title="Continue Watching"
            items={history}
            seeAllHref="#/library"
            variant="continue"
            onOpen={openItem}
            onPlay={(it) => playItem(it, { season: it.season || 1, episode: it.episode || 1 })}
            onRemove={removeHistoryItem}
          />
        )}
        {rows.map((r) => (
          <BoardRow
            key={r.title}
            title={r.title}
            items={r.items}
            seeAllHref={r.seeAll}
            inCinema={r.inCinema}
            onOpen={openItem}
            onPlay={playItem}
          />
        ))}
      </div>
    </div>
  );
}
