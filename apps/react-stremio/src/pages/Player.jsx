import React, { useEffect, useMemo, useRef, useState } from 'react';
import Hls from 'hls.js';
import { SIMPLEX_BASE, postHistory } from '../lib/api.js';
import { IFRAME_ALLOW, orderedServers, serverUrl } from '../lib/servers.js';
import { ArrowLeftIcon, ChevronLeftIcon, ChevronRightIcon } from '../components/Icons.jsx';

export default function Player({ session, onClose, preferredServer, setPreferredServer, onEpisodeStep }) {
  const videoRef = useRef(null);
  const { item, title, season = 1, episode = 1, mode, directUrl } = session;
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
  const [loadErr, setLoadErr] = useState('');

  useEffect(() => { setServerKey(initialKey); }, [initialKey]);

  const server = servers.find((s) => s.key === serverKey) || servers[0];
  const embedUrl = mode === 'embed' && server
    ? serverUrl(server, { type: item.mediaType, id: item.id, season, episode, title: item.title, year: item.year })
    : '';
  const activeUrl = mode === 'direct'
    ? (/^https?:\/\//.test(directUrl || '') ? directUrl : `${SIMPLEX_BASE}${directUrl || ''}`)
    : embedUrl;
  const ytId = mode === 'direct' ? (String(activeUrl || '').match(/(?:v=|\/live\/|youtu\.be\/|\/embed\/|\/shorts\/)([A-Za-z0-9_-]{6,})/)?.[1] || '') : '';
  const ytUrl = ytId ? `https://www.youtube.com/embed/${ytId}?autoplay=1&rel=0` : '';

  useEffect(() => {
    setLoadErr('');
    if (item?.id) {
      postHistory({
        tmdbId: item.id,
        mediaType: item.mediaType,
        title: item.title,
        posterPath: item.posterPath,
        season: item.mediaType === 'tv' ? season : undefined,
        episode: item.mediaType === 'tv' ? episode : undefined,
        progress: 5,
        duration: 0,
      });
    }
  }, [activeUrl, item?.id, item?.mediaType, item?.title, item?.posterPath, season, episode]);

  useEffect(() => {
    if (mode !== 'direct' || !activeUrl || !videoRef.current) return undefined;
    const video = videoRef.current;
    let hls = null;
    if (/\.m3u8(\?|$)/i.test(activeUrl) && Hls.isSupported()) {
      hls = new Hls({ maxBufferLength: 60 });
      hls.loadSource(activeUrl);
      hls.attachMedia(video);
      hls.on(Hls.Events.ERROR, (_e, d) => {
        if (d?.fatal) setLoadErr('Stream failed to start. Try another channel or server.');
      });
    } else {
      video.src = activeUrl;
    }
    video.play?.().catch(() => {});
    return () => hls?.destroy();
  }, [mode, activeUrl]);

  return (
    <div className="st-player">
      <div className="st-player-bar">
        <button type="button" className="st-icon-btn" onClick={onClose} aria-label="Back">
          <ArrowLeftIcon size={18} />
        </button>

        <div className="st-player-title">
          <strong>{title}</strong>
          {item.mediaType === 'tv' ? <span>S{season} · E{episode}</span> : null}
        </div>

        {item.mediaType === 'tv' && mode === 'embed' && (
          <div className="st-player-ep-nav">
            <button
              type="button"
              className="st-icon-btn"
              disabled={episode <= 1}
              onClick={() => onEpisodeStep?.(-1)}
              aria-label="Previous episode"
              title="Previous episode"
            >
              <ChevronLeftIcon size={16} />
            </button>
            <button
              type="button"
              className="st-icon-btn"
              onClick={() => onEpisodeStep?.(1)}
              aria-label="Next episode"
              title="Next episode"
            >
              <ChevronRightIcon size={16} />
            </button>
          </div>
        )}

        {mode === 'embed' && (
          <select
            className="st-player-server"
            value={serverKey}
            onChange={(e) => {
              setServerKey(e.target.value);
              setPreferredServer(e.target.value);
            }}
            aria-label="Switch Simplex server"
          >
            {servers.map((s) => (
              <option key={s.key} value={s.key}>
                {s.name}{s.anime ? ' · Anime' : ''}{s.unreliable ? ' · Alt' : ''}
              </option>
            ))}
          </select>
        )}

      </div>

      {mode === 'embed' || ytUrl ? (
        (mode === 'embed' ? embedUrl : ytUrl) ? (
          <iframe
            key={mode === 'embed' ? embedUrl : ytUrl}
            src={mode === 'embed' ? embedUrl : ytUrl}
            title={title}
            allow={IFRAME_ALLOW}
            allowFullScreen
            referrerPolicy="origin"
            onError={() => setLoadErr('This server did not load. Switch server above.')}
          />
        ) : (
          <div className="st-player-fallback">No stream URL for {server?.name}.</div>
        )
      ) : (
        <video ref={videoRef} controls playsInline autoPlay />
      )}

      {loadErr ? (
        <div className="st-player-toast">
          {loadErr}
        </div>
      ) : null}
    </div>
  );
}
