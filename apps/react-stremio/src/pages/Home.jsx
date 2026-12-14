import React, { useEffect, useState } from 'react';
import { tmdb, tmdbList, img, getHistory } from '../lib/api.js';
import { addonCatalog, fetchManifest } from '../lib/addons.js';
import { Row, Spinner, PlayGlyph } from './ui.jsx';

export default function Home({ addons, openItem, playItem }) {
  const [heroItems, setHeroItems] = useState([]);
  const [hi, setHi] = useState(0);
  const [rows, setRows] = useState([]);
  const [history, setHistory] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    let alive = true;
    (async () => {
      try {
        const [trending, popularM, topTv, nowP, onAir] = await Promise.all([
          tmdb('trending', { type: 'all' }), tmdb('popular', { type: 'movie' }),
          tmdb('top_rated', { type: 'tv' }), tmdb('now_playing', {}), tmdb('on_the_air', {}),
        ]);
        if (!alive) return;
        const tr = tmdbList(trending).filter((x) => x.backdropPath);
        setHeroItems(tr.slice(0, 6));
        setRows([
          { title: 'Trending Now', source: 'TMDB · histream', items: tmdbList(trending) },
          { title: 'Popular Movies', source: 'TMDB', items: tmdbList(popularM), more: '#/discover?type=movie' },
          { title: 'Top Rated Series', source: 'TMDB', items: tmdbList(topTv), more: '#/discover?type=tv' },
          { title: 'Now Playing', source: 'TMDB', items: tmdbList(nowP) },
          { title: 'On The Air', source: 'TMDB', items: tmdbList(onAir) },
        ]);
      } catch (e) { if (alive) setError(e.message); }
      if (alive) setLoading(false);
    })();
    getHistory().then((h) => alive && setHistory(Array.isArray(h) ? h : [])).catch(() => {});
    return () => { alive = false; };
  }, []);

  useEffect(() => {
    if (heroItems.length < 2) return;
    const t = setInterval(() => setHi((v) => (v + 1) % heroItems.length), 7000);
    return () => clearInterval(t);
  }, [heroItems.length]);

  // Stremio board: addon catalogs appear as board rows under the TMDB rows.
  const [addonRows, setAddonRows] = useState([]);
  useEffect(() => {
    let alive = true;
    (async () => {
      const out = [];
      for (const a of (addons || []).filter((x) => x.enabled)) {
        try {
          const m = await fetchManifest(a.url);
          for (const cat of (m.catalogs || []).slice(0, 2)) {
            try {
              const items = await addonCatalog(a.url, cat, {});
              if (items.length) out.push({ title: cat.name || 'Catalog', source: m.name || 'Addon', items });
            } catch {}
          }
        } catch {}
        if (out.length >= 2) break;
      }
      if (alive) setAddonRows(out);
    })();
    return () => { alive = false; };
  }, [addons]);

  const hero = heroItems[hi];
  const continueItems = history.map((h) => ({
    id: h.tmdbId, mediaType: h.mediaType, title: h.title, posterPath: h.posterPath,
    season: h.season, episode: h.episode, progress: h.progress, duration: h.duration,
  }));

  if (loading) return <Spinner label="Loading your board…" />;
  return (
    <div>
      {hero && (
        <section className="hero">
          <img className="bg" src={img(hero.backdropPath, 'w1280')} alt="" />
          <div className="hero-in">
            <span className="hero-kicker">TRENDING · {hero.mediaType === 'tv' ? 'SERIES' : 'MOVIE'}</span>
            <h1>{hero.title}</h1>
            <div className="hero-meta">
              {hero.year ? <span>{hero.year}</span> : null}
              {hero.rating ? <span className="chip"><img src="./ratings/tmdb.png" alt="TMDB" />{Math.round(Number(hero.rating) * 10)}% · TMDB score</span> : null}
              <span className="chip">TMDB {hero.id}</span>
            </div>
            <p>{hero.overview}</p>
            <div className="btnrow">
              <button className="btn btn-play" onClick={() => playItem(hero)}><PlayGlyph /> Play</button>
              <button className="btn btn-ghost" onClick={() => openItem(hero)}>Details</button>
            </div>
          </div>
        </section>
      )}
      {error ? <div className="wrap"><div className="err">Couldn’t reach the histream backend ({error}).<br />Check Settings → backend URL, then reload.</div></div> : null}
      {continueItems.length > 0 && (
        <Row title="Continue Watching" source="histream" items={continueItems} onOpen={openItem} onPlay={playItem} />
      )}
      {rows.map((r) => <Row key={r.title} title={r.title} source={r.source} items={r.items} onOpen={openItem} onPlay={playItem} moreHref={r.more} />)}
      {addonRows.map((r) => <Row key={r.title + r.source} title={r.title} source={r.source} items={r.items} onOpen={openItem} onPlay={playItem} />)}
    </div>
  );
}
