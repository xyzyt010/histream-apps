import React, { useEffect, useRef, useState } from 'react';
import Hls from 'hls.js';
import { SERVERS, serverUrl, IFRAME_ALLOW } from '../lib/servers.js';
import { getBase, postHistory } from '../lib/api.js';

// Player overlay. Two modes:
//  embed  — third-party server page in an iframe (same allow-list as histream; fullscreen * is load-bearing)
//  direct — native <video> for addon/self-hosted URLs (HLS via hls.js), with "open externally" escape hatch
export default function Player({ session, onClose, preferredServer, setPreferredServer }) {
  const videoRef = useRef(null);
  const [serverKey, setServerKey] = useState(session.server?.key || preferredServer || 'videasy');
  const [loadErr, setLoadErr] = useState('');
  if (!session) return null;
  const { item, title, season = 1, episode = 1, mode, directUrl } = session;
  const server = SERVERS.find((s) => s.key === serverKey) || SERVERS[0];
  const embedUrl = mode === 'embed' ? serverUrl(server, { type: item.mediaType, id: item.id, season, episode, title: item.title, year: item.year }, getBase()) : '';

  useEffect(() => {
    setLoadErr('');
    postHistory({ tmdbId: item.id, mediaType: item.mediaType, title: item.title, posterPath: item.posterPath, season: item.mediaType === 'tv' ? season : undefined, episode: item.mediaType === 'tv' ? episode : undefined, progress: 5, duration: 0 }).catch(() => {});
  }, [embedUrl, directUrl]); // eslint-disable-line

  useEffect(() => {
    if (mode !== 'direct' || !directUrl || !videoRef.current) return;
    const video = videoRef.current;
    let hls = null;
    if (/\.m3u8(\?|$)/i.test(directUrl) && Hls.isSupported()) {
      hls = new Hls({ maxBufferLength: 60 });
      hls.loadSource(directUrl); hls.attachMedia(video);
      hls.on(Hls.Events.ERROR, (_e, d) => { if (d?.fatal) setLoadErr('This stream couldn’t be played in-browser. Try “Open externally”.'); });
    } else {
      video.src = directUrl;
    }
    video.play?.().catch(() => {});
    return () => hls?.destroy();
  }, [mode, directUrl]);

  const errback = () => setLoadErr('The embed didn’t load (server may be down or blocking iframes). Pick another server above, or open it externally.');

  return (
    <div className="player">
      <div className="player-bar">
        <button className="iconbtn" onClick={onClose} title="Back">←</button>
        <span className="title">{title}{item.mediaType === 'tv' ? ` · S${season} E${episode}` : ''}</span>
        {mode === 'embed' && (
          <select className="server-switch" value={serverKey} onChange={(e) => { setServerKey(e.target.value); setPreferredServer(e.target.value); }} aria-label="Switch server">
            {SERVERS.filter((s) => s.key !== 'self-hosted' && (item.mediaType === 'movie' ? s.supportsMovie : s.supportsTv)).map((s) => (
              <option key={s.key} value={s.key} style={{ color: '#111' }}>{s.name}</option>
            ))}
          </select>
        )}
        {(mode === 'direct' ? directUrl : embedUrl) ? (
          <a className="btn btn-ghost" style={{ padding: '9px 14px' }} href={mode === 'direct' ? directUrl : embedUrl} target="_blank" rel="noreferrer">Open externally ↗</a>
        ) : null}
      </div>
      {mode === 'embed' ? (
        embedUrl ? (
          <iframe key={embedUrl} src={embedUrl} title={title} allow={IFRAME_ALLOW} allowFullScreen referrerPolicy="origin"
            onError={errback} />
        ) : <div className="player-fallback">No embed URL for {server.name}.</div>
      ) : (
        <video ref={videoRef} controls playsInline autoPlay style={{ width: '100%', height: '100%', background: '#000' }} />
      )}
      {loadErr ? (
        <div className="player-fallback" style={{ position: 'absolute', bottom: 20, left: '50%', transform: 'translateX(-50%)', background: '#181726ee', borderRadius: 12, border: '1px solid #ffffff2a' }}>
          {loadErr}
          {mode === 'embed' && embedUrl ? <div><a href={embedUrl} target="_blank" rel="noreferrer">{embedUrl}</a></div> : null}
        </div>
      ) : null}
    </div>
  );
}
