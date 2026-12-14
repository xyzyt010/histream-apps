import React, { useEffect, useMemo, useState } from 'react';
import { detail, season as fetchSeason, img, getBase, postWatchlist } from '../lib/api.js';
import { SERVERS, serverUrl } from '../lib/servers.js';
import { fetchManifest, addonStreams, resolveAddonId, qualityOf, manifestHasStream } from '../lib/addons.js';
import { Spinner, PlayGlyph, fmtRuntime } from './ui.jsx';
import { fetchRatings, getMdblistKey, ratingIcon } from '../lib/ratings.js';

// MDBList panel: one aggregator call → IMDb/TMDB/RT/Metacritic/Letterboxd/Trakt/Ebert… chips
// with the agencies’ official icons. Without a key it degrades to TMDB+IMDb chips + hint.
function RatingsPanel({ mediaType, tmdbId, imdbId, tmdbRating }) {
  const [ratings, setRatings] = useState(null);
  const [state, setState] = useState(getMdblistKey() ? 'loading' : 'nokey');
  const [err, setErr] = useState('');
  useEffect(() => {
    if (!getMdblistKey()) { setState('nokey'); return; }
    let alive = true;
    setState('loading');
    fetchRatings({ mediaType, tmdbId, imdbId })
      .then((r) => { if (alive) { setRatings(r); setState('done'); } })
      .catch((e) => { if (alive) { setErr(e.message); setState('error'); } });
    return () => { alive = false; };
  }, [mediaType, tmdbId, imdbId]);

  const chip = (r, i) => {
    const cls = `rate-chip ${r.score == null ? '' : r.score >= 75 ? 'good' : r.score >= 50 ? 'mid' : 'low'}`;
    const inner = (<>
      {r.icon ? <img src={ratingIcon(r.icon)} alt={r.label} width="20" height="20" /> : <span className="ric-letter">{r.label.slice(0, 1)}</span>}
      <span className="rl">{r.label}</span><b>{r.display}</b>{r.votes ? <span className="rv">{r.votes} votes</span> : null}
    </>);
    return r.url
      ? <a key={i} className={cls} href={r.url} target="_blank" rel="noreferrer" title={`${r.label} — open source score`}>{inner}</a>
      : <span key={i} className={cls}>{inner}</span>;
  };
  const fallback = [];
  if (tmdbRating) fallback.push({ label: 'TMDB', icon: 'tmdb', display: `${Math.round(tmdbRating * 10)}%`, score: tmdbRating * 10, votes: '', url: `https://www.themoviedb.org/${mediaType === 'tv' ? 'tv' : 'movie'}/${tmdbId}` });
  if (imdbId) fallback.push({ label: 'IMDb', icon: 'imdb', display: '', score: null, votes: imdbId, url: `https://www.imdb.com/title/${imdbId}` });

  if (state === 'loading') return <div className="ratings-panel"><span className="ratings-note">Loading ratings from all agencies (MDBList)…</span></div>;
  if (state === 'done' && ratings?.length) return (
    <div className="ratings-panel">
      <div className="ratings-row">{ratings.map(chip)}</div>
      <div className="ratings-note">Ratings via <a href="https://mdblist.com" target="_blank" rel="noreferrer">MDBList</a> — tap any score to open it at the source.</div>
    </div>
  );
  return (
    <div className="ratings-panel">
      <div className="ratings-row">{fallback.map(chip)}</div>
      <div className="ratings-note">
        {state === 'error' ? <>MDBList: {err} </> : null}
        Add a free <a href="https://mdblist.com" target="_blank" rel="noreferrer">MDBList</a> key in <a href="#/settings">Settings</a> to also show Rotten Tomatoes, Metacritic, Letterboxd, Trakt &amp; RogerEbert.com scores.
      </div>
    </div>
  );
}

export default function Detail({ type, id, addons, preferredServer, setPreferredServer, playWithServer, playDirect, inWatchlist, onToggleWatchlist }) {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [seasonN, setSeasonN] = useState(1);
  const [episodeN, setEpisodeN] = useState(1);
  const [episodes, setEpisodes] = useState([]);
  const [streams, setStreams] = useState([]);
  const [streamsState, setStreamsState] = useState('idle');
  const [selfHosted, setSelfHosted] = useState(null);
  const [serverKey, setServerKey] = useState(preferredServer || 'videasy');

  const title = data?.title || data?.name || '';
  const year = (data?.release_date || data?.first_air_date || '').slice(0, 4);
  const runtime = type === 'movie' ? data?.runtime : data?.episode_run_time?.[0];
  const imdbId = data?.imdb_id || data?.external_ids?.imdb_id || null;
  const item = useMemo(() => ({ id: Number(id), mediaType: type, title, year, imdbId, posterPath: data?.poster_path, backdropPath: data?.backdrop_path }), [id, type, title, year, imdbId, data]);

  useEffect(() => {
    let alive = true;
    setData(null); setError(''); setStreams([]); setSelfHosted(null);
    detail(type, id).then((d) => {
      if (!alive) return;
      setData(d);
      const first = (d.seasons || []).find((s) => s.season_number > 0)?.season_number || 1;
      setSeasonN(first); setEpisodeN(1);
    }).catch((e) => alive && setError(e.message));
    return () => { alive = false; };
  }, [type, id]);

  useEffect(() => {
    if (type !== 'tv' || !data) return;
    let alive = true;
    fetchSeason(id, seasonN).then((d) => alive && setEpisodes(d.episodes || [])).catch(() => {});
    return () => { alive = false; };
  }, [type, id, seasonN, data]);

  // self-hosted library check (My Server)
  useEffect(() => {
    if (!title) return;
    let alive = true;
    const qs = new URLSearchParams({ title, tmdbId: id, type });
    fetch(`${getBase()}/api/media/check?${qs}`, { credentials: 'include' })
      .then((r) => r.json()).then((d) => { if (alive && d?.status === 'ready') setSelfHosted(d); })
      .catch(() => {});
    return () => { alive = false; };
  }, [title, id, type]);

  // addon streams (merged next to the server dropdown)
  useEffect(() => {
    if (!data) return;
    let alive = true;
    setStreamsState('loading');
    (async () => {
      const out = [];
      for (const a of (addons || []).filter((x) => x.enabled)) {
        try {
          const m = await fetchManifest(a.url);
          if (!manifestHasStream(m)) continue; // e.g. Cinemeta: catalog/meta only
          const prefixes = m.idPrefixes || [];
          if (prefixes.length && !(imdbId && prefixes.some((p) => imdbId.startsWith(p))) && !(prefixes.includes('tmdb:'))) continue;
          const rid = await resolveAddonId(m, item, seasonN, episodeN);
          if (!rid) continue;
          const streamId = type === 'tv' ? `${rid}:${seasonN}:${episodeN}` : rid;
          const list = await addonStreams(a.url, type === 'tv' ? 'series' : 'movie', streamId);
          for (const s of list) out.push({ ...s, addonName: m.name || a.url, addonUrl: a.url });
        } catch {}
      }
      if (alive) { setStreams(out); setStreamsState(out.length ? 'done' : 'empty'); }
    })();
    return () => { alive = false; };
  }, [data, addons, seasonN, episodeN]); // eslint-disable-line

  const server = SERVERS.find((s) => s.key === serverKey) || SERVERS[0];
  const serverParams = { type, id: Number(id), season: seasonN, episode: episodeN, title, year };
  const watchlisted = inWatchlist?.(Number(id), type);

  if (error) return <div className="wrap"><div className="err">Couldn’t load this title: {error}</div></div>;
  if (!data) return <Spinner label="Loading details…" />;

  const cast = data.credits?.cast || [];
  const trailer = (data.videos?.results || []).find((v) => v.site === 'YouTube' && v.type === 'Trailer');
  const playServer = () => {
    setPreferredServer(serverKey);
    if (server.key === 'self-hosted' && selfHosted) {
      playDirect({ url: getBase() + selfHosted.streamUrl, title, fileName: selfHosted.fileName, item });
    } else playWithServer(item, server, { season: seasonN, episode: episodeN });
  };

  return (
    <div>
      <section className="detail-hero">
        <img className="bg" src={img(data.backdrop_path, 'w1280')} alt="" />
        <div className="detail-grid">
          <div className="detail-poster">{data.poster_path ? <img src={img(data.poster_path, 'w500')} alt={title} /> : null}</div>
          <div className="detail">
            <span className="hero-kicker">{type === 'tv' ? 'Series' : 'Movie'} · TMDB {id}{imdbId ? ` · ${imdbId}` : ''}</span>
            <h1>{title}</h1>
            <div className="metaline">
              {year ? <span>{year}</span> : null}
              {runtime ? <span>{fmtRuntime(runtime)}</span> : null}
              {data.vote_average ? <span className="chip gold">★ {Number(data.vote_average).toFixed(1)} ({data.vote_count})</span> : null}
              {data.genres?.map((g) => <span key={g.id} className="chip">{g.name}</span>)}
            </div>
            <RatingsPanel mediaType={type} tmdbId={Number(id)} imdbId={imdbId} tmdbRating={data.vote_average} />
            {data.tagline ? <div style={{ fontStyle: 'italic', color: '#cbbcff' }}>“{data.tagline}”</div> : null}
            <p className="overview">{data.overview}</p>
            <div className="btnrow">
              <button className="btn btn-play" onClick={playServer}><PlayGlyph /> Play · {server.name}</button>
              {selfHosted && server.key !== 'self-hosted' ? (
                <button className="btn btn-green" onClick={() => playDirect({ url: getBase() + selfHosted.streamUrl, title, fileName: selfHosted.fileName, item })}>▶ My Server Direct</button>
              ) : null}
              {trailer ? <a className="btn btn-ghost" href={`https://www.youtube.com/watch?v=${trailer.key}`} target="_blank" rel="noreferrer">Trailer</a> : null}
              <button className={watchlisted ? 'btn btn-ghost' : 'btn btn-ghost'} onClick={async () => { onToggleWatchlist?.(item, watchlisted); await postWatchlist({ tmdbId: Number(id), mediaType: type, title, posterPath: data.poster_path, year }, watchlisted).catch(() => {}); }}>
                {watchlisted ? '✓ In Library' : '+ Library'}
              </button>
            </div>
          </div>
        </div>
      </section>

      {type === 'tv' && (
        <>
          <h2 className="section-title">Episodes <span className="hint">pick season &amp; episode — servers and addons follow</span></h2>
          <div className="episodes">
            <select className="season-sel" value={seasonN} onChange={(e) => { setSeasonN(Number(e.target.value)); setEpisodeN(1); }}>
              {(data.seasons || []).filter((s) => s.season_number > 0 || s.episode_count > 1).map((s) => (
                <option key={s.id} value={s.season_number}>Season {s.season_number}{s.name && s.season_number === 0 ? ` — ${s.name}` : ''}</option>
              ))}
            </select>
            {episodes.map((e) => (
              <button key={e.id || e.episode_number} className={`epbtn ${episodeN === e.episode_number ? 'on' : ''}`} onClick={() => setEpisodeN(e.episode_number)}>
                E{e.episode_number} {e.name ? `· ${e.name}`.slice(0, 42) : ''}
              </button>
            ))}
          </div>
          {episodes.find((e) => e.episode_number === episodeN)?.overview ? (
            <p style={{ padding: '10px 44px 0', color: 'var(--dim)', lineHeight: 1.65, maxWidth: 900 }}>{episodes.find((e) => e.episode_number === episodeN).overview}</p>
          ) : null}
        </>
      )}

      <h2 className="section-title">Streams <span className="hint">embed servers (dropdown) + your addons, one list</span></h2>
      <div className="streams-wrap">
        <div className="panel">
          <h3>Server</h3>
          <div className="note">Same server catalogue as histream, in priority order. Unreliable servers sit at the bottom. Your choice is remembered across sessions.</div>
          <select className="server-select" value={serverKey} onChange={(e) => { setServerKey(e.target.value); setPreferredServer(e.target.value); }} aria-label="Streaming server">
            {SERVERS.filter((s) => (type === 'movie' ? s.supportsMovie : s.supportsTv)).map((s) => (
              <option key={s.key} value={s.key}>{s.priority < 90 ? '' : s.unreliable ? '⚠ ' : ''}{s.name} · {s.quality}</option>
            ))}
          </select>
          <div className="server-meta">
            <span className="chip purple">{server.name}</span><span className="chip">{server.quality}</span>
            <span className="chip">{server.kind}</span>{server.unreliable ? <span className="chip gold">⚠ unreliable</span> : null}
          </div>
          <p className="note" style={{ marginTop: 12 }}>{server.description}</p>
          {server.key === 'self-hosted' ? (
            selfHosted ? <div className="ok">Found in your library: {selfHosted.fileName}</div> : <div className="note" style={{ marginTop: 10 }}>Not in the self-hosted library for this title yet.</div>
          ) : null}
          <div className="btnrow">
            <button className="btn btn-play" onClick={playServer}><PlayGlyph /> Play</button>
            {server.key !== 'self-hosted' ? <a className="btn btn-ghost" href={serverUrl(server, serverParams, getBase())} target="_blank" rel="noreferrer">Open server ↗</a> : null}
          </div>
        </div>

        <div>
          {streamsState === 'loading' ? <div className="note" style={{ padding: 6 }}>Asking your addons for streams…</div> : null}
          {streamsState === 'empty' ? (
            <div className="panel"><h3>No addon streams</h3><div className="note">No enabled addon returned a stream for this title/episode. Cinemeta is a catalog/metadata addon (no streams) — install a stream addon in <a href="#/addons" style={{ color: '#cbbcff' }}>Addons</a>, e.g. Torrentio or Comet. Embed servers on the left always work.</div></div>
          ) : (
            <div className="stream-list">
              {streams.map((s, i) => (
                <button key={i} className="stream" onClick={() => s.url && playDirect({ url: s.url, title: s.title || s.name || title, item, headers: s.behaviorHints?.proxyHeaders })} disabled={!s.url && !s.externalUrl}>
                  <span className="badge">{s.infoHash ? '🧲' : s.externalUrl ? '↗' : '▶'}</span>
                  <span>
                    <span className="t">{s.name || ''}{s.name && s.title ? '\n' : ''}{s.title || ''}</span>
                    <span className="s">{s.addonName}{s.description ? ` · ${s.description}` : ''}{s.infoHash ? ' · torrent — open in your torrent client / external player' : ''}{s.externalUrl ? ' · external service' : ''}</span>
                  </span>
                  <span className="q">
                    <span className={s.url ? 'chip green' : 'chip purple'}>{qualityOf(s)}</span>
                    {s.url ? <span className="chip gold">Direct Play</span> : null}
                  </span>
                </button>
              ))}
            </div>
          )}
        </div>
      </div>

      {cast.length > 0 && (
        <>
          <h2 className="section-title">Cast</h2>
          <div className="castrow">
            {cast.slice(0, 18).map((c) => (
              <div className="person" key={c.credit_id || c.id}>
                <div className="face">{c.profile_path ? <img src={img(c.profile_path, 'w185')} alt={c.name} loading="lazy" /> : null}</div>
                <b>{c.name}</b><span>{c.character}</span>
              </div>
            ))}
          </div>
        </>
      )}
    </div>
  );
}
