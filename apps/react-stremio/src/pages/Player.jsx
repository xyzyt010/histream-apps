import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import Hls from 'hls.js';
import {
  SIMPLEX_BASE,
  certFromDetail,
  fmtRuntime,
  getDetail,
  getSeason,
  img,
  normalizeItem,
  postHistory,
  ratingText,
} from '../lib/api.js';
import { IFRAME_ALLOW, orderedServers, serverUrl } from '../lib/servers.js';
import { PosterCard } from '../components/PosterCard.jsx';
import { TmdbLogo } from '../components/TmdbLogo.jsx';
import { ArrowLeftIcon, PlayIcon } from '../components/Icons.jsx';

const RECORDER_KEY = 'simplex_recorder_installed';

function recorderInstalled() {
  try { return localStorage.getItem(RECORDER_KEY) !== '0'; } catch { return true; }
}

function fmtClock(secs) {
  const s = Math.max(0, Math.floor(secs));
  const m = Math.floor(s / 60);
  const r = s % 60;
  return `${m}:${String(r).padStart(2, '0')}`;
}

function pickRecorderMime(hasVideo) {
  if (typeof MediaRecorder === 'undefined') return '';
  const list = hasVideo
    ? ['video/mp4;codecs=h264,aac', 'video/webm;codecs=vp9,opus', 'video/webm;codecs=vp8,opus', 'video/webm']
    : ['audio/mp4', 'audio/webm;codecs=opus', 'audio/webm'];
  for (const m of list) {
    try { if (MediaRecorder.isTypeSupported(m)) return m; } catch {}
  }
  return '';
}

function youtubeId(url) {
  const m = String(url || '').match(/(?:v=|\/live\/|youtu\.be\/|\/embed\/|\/shorts\/)([A-Za-z0-9_-]{6,})/);
  return m ? m[1] : '';
}

export default function Player({
  session,
  onClose,
  preferredServer,
  setPreferredServer,
  onOpenItem,
  onOpenPerson,
  onSwitchLive,
}) {
  const {
    item = { id: 0, mediaType: 'movie', title: '' },
    title,
    season: initialSeason = 1,
    episode: initialEpisode = 1,
    mode,
    directUrl,
    live = null,
    liveChannels = [],
  } = session;
  const isLive = Boolean(live);
  const isTv = item.mediaType === 'tv';

  const [season, setSeason] = useState(initialSeason);
  const [episode, setEpisode] = useState(initialEpisode);
  const [streamIdx, setStreamIdx] = useState(0);
  const [detail, setDetail] = useState(null);
  const [episodes, setEpisodes] = useState([]);
  const [epLoading, setEpLoading] = useState(false);
  const [overviewOpen, setOverviewOpen] = useState(false);
  const [loadErr, setLoadErr] = useState('');
  const [useRelay, setUseRelay] = useState(false);
  const [retryNonce, setRetryNonce] = useState(0);
  const [toast, setToast] = useState('');
  const [recState, setRecState] = useState('idle');
  const [recSecs, setRecSecs] = useState(0);
  const [pipOn, setPipOn] = useState(false);
  const videoRef = useRef(null);
  const rootRef = useRef(null);
  const toastTimer = useRef(null);
  const recRef = useRef(null);
  const recChunks = useRef([]);
  const recTimer = useRef(null);
  const recMetaRef = useRef({ name: 'live-channel', ext: 'webm', mime: 'video/webm' });
  const canRecordModule = recorderInstalled();

  const servers = useMemo(
    () => orderedServers({ type: item.mediaType, isAnime: Boolean(item.isAnime), includeSelfHosted: false }),
    [item.mediaType, item.isAnime],
  );

  const initialKey = useMemo(() => {
    if (session.server?.key && servers.some((s) => s.key === session.server.key)) return session.server.key;
    if (item.isAnime) return servers.find((s) => s.anime)?.key || servers[0]?.key || 'vidy';
    if (preferredServer && servers.some((s) => s.key === preferredServer && !s.anime)) return preferredServer;
    return servers.find((s) => !s.anime)?.key || servers[0]?.key || 'vidy';
  }, [session.server?.key, servers, item.isAnime, preferredServer]);

  const [serverKey, setServerKey] = useState(initialKey);
  useEffect(() => { setServerKey(initialKey); }, [initialKey]);
  useEffect(() => { setSeason(initialSeason); setEpisode(initialEpisode); }, [initialSeason, initialEpisode, item.id]);
  useEffect(() => { setStreamIdx(0); }, [live?.id]);

  const liveStreams = isLive
    ? (live?.streams?.length ? live.streams : (directUrl ? [{ url: directUrl, quality: live?.quality || '' }] : []))
    : [];
  const liveDirect = isLive ? (liveStreams[streamIdx]?.url || directUrl) : directUrl;

  const showToast = useCallback((msg) => {
    setToast(msg);
    if (toastTimer.current) clearTimeout(toastTimer.current);
    toastTimer.current = setTimeout(() => setToast(''), 5000);
  }, []);

  useEffect(() => () => { if (toastTimer.current) clearTimeout(toastTimer.current); }, []);

  const server = servers.find((s) => s.key === serverKey) || servers[0];
  const embedUrl = mode === 'embed' && server
    ? serverUrl(server, {
        type: item.mediaType,
        id: item.id,
        season,
        episode,
        title: detail?.title || detail?.name || item.title || title,
        year: String(detail?.release_date || detail?.first_air_date || item.year || '').slice(0, 4),
      })
    : '';

  const rawUrl = mode === 'direct'
    ? (/^https?:\/\//.test(liveDirect || '') ? liveDirect : `${SIMPLEX_BASE}${liveDirect || ''}`)
    : embedUrl;
  const activeUrl = rawUrl || '';
  const relayUrl = activeUrl
    ? `${SIMPLEX_BASE}/api/live/proxy?url=${encodeURIComponent(activeUrl)}`
    : '';
  const requiresRelay = isLive && /^http:\/\//i.test(activeUrl || '');
  const playUrl = (useRelay || requiresRelay) && relayUrl ? relayUrl : activeUrl;

  const ytId = (isLive || mode === 'direct') ? youtubeId(activeUrl) : '';
  const ytUrl = ytId ? `https://www.youtube.com/embed/${ytId}?autoplay=1&rel=0` : '';
  const showsVideo = !ytUrl && Boolean(activeUrl) && (isLive || mode === 'direct');

  // Details for the page below the player (VOD only).
  useEffect(() => {
    let alive = true;
    if (isLive || !item.id) { setDetail(null); return undefined; }
    getDetail(item.mediaType, item.id)
      .then((d) => { if (alive) setDetail(d); })
      .catch(() => {});
    return () => { alive = false; };
  }, [item.id, item.mediaType, isLive]);

  useEffect(() => {
    let alive = true;
    if (!isTv || !detail) { setEpisodes([]); return undefined; }
    setEpLoading(true);
    getSeason(item.id, season)
      .then((d) => { if (alive) setEpisodes(d?.episodes || []); })
      .catch(() => { if (alive) setEpisodes([]); })
      .finally(() => { if (alive) setEpLoading(false); });
    return () => { alive = false; };
  }, [isTv, detail, item.id, season]);

  // Reset relay whenever the source changes.
  useEffect(() => { setUseRelay(false); setLoadErr(''); }, [activeUrl, serverKey]);

  // Direct video / HLS playback with automatic relay fallback for live channels.
  useEffect(() => {
    if (!showsVideo || !playUrl || !videoRef.current) return undefined;
    const video = videoRef.current;
    let hls = null;
    setLoadErr('');
    const src = playUrl;
    const isHls = /\.m3u8(\?|#|$)/i.test(src) || isLive;
    if (isHls && Hls.isSupported()) {
      hls = new Hls({ maxBufferLength: 45, enableWorker: true });
      hls.loadSource(src);
      hls.attachMedia(video);
      hls.on(Hls.Events.ERROR, (_e, data) => {
        if (!data?.fatal) return;
        if (isLive && !useRelay) {
          setUseRelay(true);
        } else {
          setLoadErr('This channel/stream failed to start. Try another source or retry.');
        }
      });
    } else if (isHls && video.canPlayType('application/vnd.apple.mpegurl')) {
      video.src = src;
    } else {
      video.src = src;
    }
    video.play?.().catch(() => {});
    return () => {
      try { hls?.destroy(); } catch {}
      try {
        video.pause();
        video.removeAttribute('src');
        video.load();
      } catch {}
    };
  }, [showsVideo, playUrl, isLive, useRelay, retryNonce]);

  // Continue Watching / history (VOD only).
  useEffect(() => {
    if (isLive || !item?.id) return;
    postHistory({
      tmdbId: item.id,
      mediaType: item.mediaType,
      title: detail?.title || item.title || title,
      posterPath: detail?.poster_path || item.posterPath,
      season: isTv ? season : undefined,
      episode: isTv ? episode : undefined,
      progress: 5,
      duration: 0,
    });
  }, [isLive, item?.id, item?.mediaType, item?.title, item?.posterPath, detail?.title, isTv, season, episode, title]);

  const stopRecording = useCallback(() => {
    const rec = recRef.current;
    if (!rec) return;
    if (rec.state !== 'inactive') {
      setRecState('saving');
      try { rec.stop(); } catch { setRecState('idle'); }
    }
  }, []);

  const saveRecording = useCallback(async (blob, name) => {
    const type = blob.type || 'video/webm';
    const ext = type.includes('mp4') ? 'mp4' : 'webm';
    const fileName = `${name}_${Date.now()}.${ext}`;
    try {
      if (typeof window !== 'undefined' && window.SimplexNative?.saveRecordingBase64) {
        const reader = new FileReader();
        reader.onloadend = () => {
          const b64 = String(reader.result || '').split(',')[1] || '';
          window.SimplexNative.saveRecordingBase64(fileName, type, b64);
          showToast('Recording saved to Downloads/Simplex');
        };
        reader.readAsDataURL(blob);
        return;
      }
      const href = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = href;
      a.download = fileName;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(href), 120000);
      showToast('Recording saved');
    } catch {
      showToast('Recording was captured but could not be saved.');
    }
  }, [showToast]);

  const startRecording = useCallback(() => {
    if (ytUrl) { showToast('YouTube live records inside YouTube — use IPTV channels here.'); return; }
    if (!isLive) { showToast('Recording is available on Live TV channels.'); return; }
    if (typeof MediaRecorder === 'undefined') { showToast('This device cannot record in the app.'); return; }
    const video = videoRef.current;
    if (!video) { showToast('Start the channel first, then record.'); return; }
    let stream = null;
    try {
      stream = typeof video.captureStream === 'function' ? video.captureStream() : video.mozCaptureStream?.();
    } catch {
      stream = null;
    }
    if (!stream || (!stream.getVideoTracks().length && !stream.getAudioTracks().length)) {
      showToast('This stream cannot be captured for recording.');
      return;
    }
    const mime = pickRecorderMime(stream.getVideoTracks().length > 0);
    let rec = null;
    try {
      rec = mime ? new MediaRecorder(stream, { mimeType: mime, videoBitsPerSecond: 6_000_000, audioBitsPerSecond: 160_000 }) : new MediaRecorder(stream);
    } catch {
      try { rec = new MediaRecorder(stream); } catch { rec = null; }
    }
    if (!rec) { showToast('Recording could not start.'); return; }
    recChunks.current = [];
    recMetaRef.current = {
      name: `${(live?.name || 'live-channel').replace(/[^\w.\-]+/g, '-').replace(/^-+|-+$/g, '') || 'live-channel'}_${season}-${episode}`,
      mime: rec.mimeType || mime || 'video/webm',
    };
    rec.ondataavailable = (e) => { if (e.data && e.data.size) recChunks.current.push(e.data); };
    rec.onstop = () => {
      const chunks = recChunks.current;
      recChunks.current = [];
      recRef.current = null;
      if (recTimer.current) { clearInterval(recTimer.current); recTimer.current = null; }
      setRecState('idle');
      setRecSecs(0);
      if (!chunks.length) { showToast('Nothing was captured.'); return; }
      saveRecording(new Blob(chunks, { type: recMetaRef.current.mime }), recMetaRef.current.name);
    };
    rec.start(1000);
    recRef.current = rec;
    setRecState('recording');
    setRecSecs(0);
    recTimer.current = setInterval(() => setRecSecs((s) => s + 1), 1000);
    showToast('Recording started — keeps running while you browse the player.');
  }, [isLive, live, saveRecording, season, episode, showToast, ytUrl]);

  useEffect(() => () => {
    if (recTimer.current) clearInterval(recTimer.current);
    try { if (recRef.current && recRef.current.state !== 'inactive') recRef.current.stop(); } catch {}
  }, []);

  const toggleRecording = () => {
    if (recState === 'recording') stopRecording();
    else startRecording();
  };

  const togglePip = async () => {
    const video = videoRef.current;
    if (!video) { showToast('Start the channel first.'); return; }
    try {
      if (document.pictureInPictureElement) {
        await document.exitPictureInPicture();
        setPipOn(false);
      } else if (video.requestPictureInPicture) {
        await video.requestPictureInPicture();
        setPipOn(true);
      } else {
        showToast('Picture-in-Picture is not supported here.');
      }
    } catch {
      showToast('Picture-in-Picture could not start.');
    }
  };

  const downloadHref = isLive && activeUrl && !ytUrl
    ? `${SIMPLEX_BASE}/api/live/proxy?download=1&name=${encodeURIComponent(`${(live?.name || 'live').replace(/[^\w.\-]+/g, '-')}.mp4`)}&url=${encodeURIComponent(activeUrl)}`
    : '';

  const seasons = (detail?.seasons || []).filter((s) => s.season_number > 0);
  const cast = (detail?.credits?.cast || []).slice(0, 20);
  const similar = useMemo(() => {
    const raw = [...(detail?.recommendations?.results || []), ...(detail?.similar?.results || [])];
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
  }, [detail]);

  const pageTitle = detail?.title || detail?.name || title || item.title || '';
  const year = String(detail?.release_date || detail?.first_air_date || item.year || '').slice(0, 4);
  const cert = detail ? certFromDetail(item.mediaType, detail) : '';
  const runtime = !isTv && detail?.runtime ? fmtRuntime(detail.runtime) : '';
  const score = ratingText(detail?.vote_average ?? item.rating);
  const genres = detail?.genres || [];

  return (
    <div className="st-player" ref={rootRef}>
      <div className="st-player-stage">
        {mode === 'embed' && embedUrl ? (
          <iframe
            key={embedUrl}
            src={embedUrl}
            title={pageTitle}
            allow={IFRAME_ALLOW}
            allowFullScreen
            referrerPolicy="origin"
            onError={() => setLoadErr('This server did not load. Switch server below.')}
          />
        ) : ytUrl ? (
          <iframe key={ytUrl} src={ytUrl} title={pageTitle} allow={IFRAME_ALLOW} allowFullScreen />
        ) : showsVideo ? (
          <video ref={videoRef} controls playsInline autoPlay />
        ) : (
          <div className="st-player-fallback">{loadErr || 'No stream available for this title.'}</div>
        )}
      </div>

      <div className="st-player-content">
        <div className="st-player-headrow">
          <button type="button" className="st-icon-btn" onClick={onClose} aria-label="Back">
            <ArrowLeftIcon size={18} />
          </button>
          <h1>
            {isLive ? <span className="st-player-live-badge">LIVE</span> : null} {pageTitle}
          </h1>
        </div>

        <div className="st-player-meta">
          {isLive ? (
            <>
              {live?.country?.name ? <span>{live.country.name}</span> : null}
              {live?.primaryCategory ? <><span className="st-meta-sep">|</span><span>{live.primaryCategory}</span></> : null}
              {live?.quality ? <><span className="st-meta-sep">|</span><span>{live.quality}</span></> : null}
              {live?.network ? <><span className="st-meta-sep">|</span><span>{live.network}</span></> : null}
            </>
          ) : (
            <>
              {year ? <span>{year}</span> : null}
              {cert ? <><span className="st-meta-sep">|</span><span className="st-cert">{cert}</span></> : null}
              {isTv && seasons.length ? <><span className="st-meta-sep">|</span><span>{seasons.length} Season{seasons.length === 1 ? '' : 's'}</span></> : null}
              {runtime ? <><span className="st-meta-sep">|</span><span>{runtime}</span></> : null}
              {isTv ? <><span className="st-meta-sep">|</span><span>S{season} E{episode}</span></> : null}
              {score ? (
                <>
                  <span className="st-meta-sep">|</span>
                  <span className="st-tmdb-pill"><TmdbLogo size="sm" /><strong>{score}</strong></span>
                </>
              ) : null}
            </>
          )}
        </div>

        <div className="st-player-toolbar">
          {mode === 'embed' && server ? (
            <select
              className="st-player-pill-select"
              value={serverKey}
              onChange={(e) => { setServerKey(e.target.value); setPreferredServer(e.target.value); }}
              aria-label="Switch server"
            >
              {servers.map((s) => (
                <option key={s.key} value={s.key}>
                  {s.name}{s.quality ? ` | ${s.quality}` : ''}{s.anime ? ' | Anime' : ''}
                </option>
              ))}
            </select>
          ) : null}

          {isLive && liveStreams.length > 1 ? (
            <select
              className="st-player-pill-select"
              value={streamIdx}
              onChange={(e) => setStreamIdx(Number(e.target.value))}
              aria-label="Switch stream"
            >
              {liveStreams.map((st, i) => (
                <option key={`${st.url}-${i}`} value={i}>
                  Source {i + 1}{st.quality ? ` | ${st.quality}` : ''}
                </option>
              ))}
            </select>
          ) : null}

          {isLive ? (
            <>
              {canRecordModule && !ytUrl ? (
                <button
                  type="button"
                  className={`st-player-action${recState === 'recording' ? ' is-rec' : ''}`}
                  onClick={toggleRecording}
                  disabled={recState === 'saving'}
                >
                  <span>{recState === 'recording' ? '■' : '●'}</span>
                  {recState === 'recording' ? `Stop & save ${fmtClock(recSecs)}` : recState === 'saving' ? 'Saving…' : 'Record'}
                </button>
              ) : null}
              {showsVideo ? (
                <button type="button" className="st-player-action" onClick={togglePip}>
                  {pipOn ? 'Exit PiP' : 'Picture in picture'}
                </button>
              ) : null}
              {downloadHref ? (
                <a className="st-player-action" href={downloadHref} download>Download</a>
              ) : null}
              <button type="button" className="st-player-action" onClick={() => { setUseRelay(true); setRetryNonce((n) => n + 1); }}>
                Retry via relay
              </button>
            </>
          ) : null}
        </div>

        {isLive && !canRecordModule ? (
          <div className="st-player-live-note">
            Recorder module is uninstalled. Install it in Settings → Live Recorder to record channels.
          </div>
        ) : null}

        {loadErr ? <div className="st-player-card"><p>{loadErr}</p></div> : null}

        {!isLive && detail?.overview ? (
          <div className="st-player-card">
            <p style={{ display: '-webkit-box', WebkitLineClamp: overviewOpen ? 'unset' : 3, WebkitBoxOrient: 'vertical', overflow: 'hidden' }}>
              {detail.overview}
            </p>
            {detail.overview.length > 180 ? (
              <button type="button" className="st-player-action" style={{ marginTop: '0.55rem' }} onClick={() => setOverviewOpen((v) => !v)}>
                {overviewOpen ? 'Less' : 'Read more'}
              </button>
            ) : null}
          </div>
        ) : null}

        {!isLive && genres.length ? (
          <div className="st-player-chips" style={{ marginTop: '0.8rem' }}>
            {genres.slice(0, 6).map((g) => (
              <span key={g.id} className="st-player-chip">{g.name}</span>
            ))}
          </div>
        ) : null}

        {isLive ? (
          <div className="st-player-card">
            <p>
              {live?.streamTitle || live?.statusNote || 'Live channel'} | source: {live?.source || 'broadcast'}.
              {'\n'}Recording, Picture-in-Picture and Download work on IPTV channels. YouTube live stays inside YouTube.
            </p>
            <button type="button" className="st-player-action" style={{ marginTop: '0.6rem' }} onClick={onClose}>
              Browse live channels
            </button>
          </div>
        ) : null}

        {isTv && seasons.length ? (
          <>
            <div className="st-player-section-head">
              <h2>Episodes</h2>
            </div>
            {seasons.length > 1 ? (
              <div className="st-player-chips">
                {seasons.map((s) => (
                  <button
                    key={s.season_number}
                    type="button"
                    className={`st-player-chip${s.season_number === season ? ' on' : ''}`}
                    onClick={() => { setSeason(s.season_number); setEpisode(1); }}
                  >
                    Season {s.season_number}
                  </button>
                ))}
              </div>
            ) : null}
            {epLoading ? <div className="st-player-live-note">Loading episodes…</div> : null}
            {episodes.map((ep) => {
              const current = ep.episode_number === episode;
              return (
                <button
                  key={ep.id || ep.episode_number}
                  type="button"
                  className={`st-player-ep${current ? ' on' : ''}`}
                  onClick={() => { setEpisode(ep.episode_number); rootRef.current?.scrollTo({ top: 0, behavior: 'smooth' }); }}
                >
                  <span className="st-player-ep-still">
                    {ep.still_path ? <img src={img(ep.still_path, 'w300')} alt="" loading="lazy" /> : <span>S{season}E{ep.episode_number}</span>}
                    <span className="st-player-ep-play"><i><PlayIcon size={13} /></i></span>
                  </span>
                  <span className="st-player-ep-copy">
                    <span className="st-player-ep-title"><em>E{ep.episode_number}</em>{ep.name || `Episode ${ep.episode_number}`}</span>
                    <span className="st-player-ep-meta">
                      {[ep.air_date, ep.runtime ? `${ep.runtime}m` : '', ratingText(ep.vote_average)].filter(Boolean).join(' | ')}
                    </span>
                    {ep.overview ? <span className="st-player-ep-ov">{ep.overview}</span> : null}
                  </span>
                </button>
              );
            })}
          </>
        ) : null}

        {!isLive && cast.length ? (
          <>
            <div className="st-player-section-head"><h2>Cast</h2></div>
            <div className="st-player-cast">
              {cast.map((c) => (
                <button key={c.credit_id || c.id} type="button" onClick={() => onOpenPerson?.(c.id)}>
                  <span className="st-cast-face">
                    {c.profile_path ? <img src={img(c.profile_path, 'w185')} alt={c.name} loading="lazy" /> : (c.name || '?').slice(0, 2).toUpperCase()}
                  </span>
                  <strong>{c.name}</strong>
                  <small>{c.character || ''}</small>
                </button>
              ))}
            </div>
          </>
        ) : null}

        {isLive && liveChannels.length ? (
          <>
            <div className="st-player-section-head"><h2>More Live Channels</h2></div>
            <div className="st-player-live-rail">
              {liveChannels.map((ch) => (
                <button key={ch.id} type="button" className="st-player-live-card" onClick={() => onSwitchLive?.(ch)}>
                  <span className="st-player-live-logo">
                    {ch.logo ? <img src={ch.logo} alt="" loading="lazy" /> : (ch.name || '?').slice(0, 2).toUpperCase()}
                  </span>
                  <span className="st-player-live-copy">
                    <strong>{ch.name}</strong>
                    <small>{ch.country?.name || 'Worldwide'} | {ch.primaryCategory || 'Live'}</small>
                  </span>
                </button>
              ))}
            </div>
          </>
        ) : null}

        {!isLive && similar.length ? (
          <>
            <div className="st-player-section-head"><h2>More Like This</h2></div>
            <div className="st-scroller is-flush">
              {similar.map((it) => (
                <PosterCard
                  key={`${it.mediaType}-${it.id}`}
                  item={it}
                  variant="grid"
                  onOpen={onOpenItem}
                />
              ))}
            </div>
          </>
        ) : null}
      </div>

      {toast ? <div className="st-player-toast">{toast}</div> : null}
    </div>
  );
}