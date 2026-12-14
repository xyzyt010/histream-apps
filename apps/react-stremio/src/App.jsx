import React, { useCallback, useEffect, useMemo, useState } from 'react';
import Home from './pages/Home.jsx';
import Detail from './pages/Detail.jsx';
import Discover from './pages/Discover.jsx';
import Library from './pages/Library.jsx';
import Player from './pages/Player.jsx';
import { AddonsPage, SettingsPage } from './pages/Addons.jsx';
import { loadAddons, saveAddons } from './lib/addons.js';
import { getWatchlist, getBase } from './lib/api.js';
import { SERVERS } from './lib/servers.js';

function parseHash() {
  const h = location.hash.replace(/^#/, '') || '/';
  const [path, qs] = h.split('?');
  const parts = path.split('/').filter(Boolean);
  return { parts, params: new URLSearchParams(qs || '') };
}

export default function App() {
  const [route, setRoute] = useState(parseHash());
  const [addons, setAddonsState] = useState(() => loadAddons());
  const [preferredServer, setPreferredServerState] = useState(() => localStorage.getItem('hs_preferred_server') || 'videasy');
  const [playerSession, setPlayerSession] = useState(null);
  const [watchlistKeys, setWatchlistKeys] = useState(new Set());
  const [libRefresh, setLibRefresh] = useState(0);
  const [searchDraft, setSearchDraft] = useState('');

  useEffect(() => {
    const onHash = () => { setRoute(parseHash()); window.scrollTo(0, 0); };
    window.addEventListener('hashchange', onHash);
    return () => window.removeEventListener('hashchange', onHash);
  }, []);
  useEffect(() => {
    getWatchlist().then((w) => {
      const list = Array.isArray(w) ? w : w?.entries || [];
      setWatchlistKeys(new Set(list.map((x) => `${x.tmdbId}:${x.mediaType}`)));
    }).catch(() => {});
  }, [libRefresh]);

  const setAddons = (a) => { setAddonsState(a); saveAddons(a); };
  const setPreferredServer = (k) => { setPreferredServerState(k); localStorage.setItem('hs_preferred_server', k); };
  const inWatchlist = useCallback((id, type) => watchlistKeys.has(`${id}:${type}`), [watchlistKeys]);
  const onToggleWatchlist = useCallback((item, was) => {
    setWatchlistKeys((prev) => { const n = new Set(prev); const k = `${item.id}:${item.mediaType}`; was ? n.delete(k) : n.add(k); return n; });
    setLibRefresh((v) => v + 1);
  }, []);

  const openItem = useCallback((item) => {
    location.hash = `#/detail/${item.mediaType}/${item.id}`;
  }, []);
  const playItem = useCallback((item, ep) => {
    const server = SERVERS.find((s) => s.key === preferredServer) || SERVERS[0];
    const srv = server.key === 'self-hosted' ? SERVERS[0] : server;
    setPlayerSession({
      item, title: item.title,
      season: ep?.season || item.season || 1, episode: ep?.episode || item.episode || 1,
      mode: 'embed', server: srv,
    });
  }, [preferredServer]);
  const playWithServer = useCallback((item, server, ep) => {
    setPlayerSession({ item, title: item.title, season: ep?.season || 1, episode: ep?.episode || 1, mode: 'embed', server });
  }, []);
  const playDirect = useCallback(({ url, title, item, fileName }) => {
    setPlayerSession({ item: item || { id: 0, mediaType: 'movie', title }, title: fileName || title, mode: 'direct', directUrl: /^https?:\/\//.test(url) ? url : getBase() + url });
  }, []);

  const { parts, params } = route;
  const page = parts[0] || 'board';
  const navOn = (name) => (page === name || (name === 'discover' && page === 'search') ? ' on' : '');
  const backendLabel = useMemo(() => { try { return new URL(getBase()).hostname.replace('.dpdns.org', ''); } catch { return 'histream'; } }, []);

  let content = null;
  if (page === 'board' || page === '') content = <Home addons={addons} openItem={openItem} playItem={playItem} />;
  else if (page === 'discover') content = <Discover type={params.get('type')} genre={params.get('genre')} openItem={openItem} playItem={playItem} />;
  else if (page === 'search') content = <Discover query={params.get('q') || ''} type={params.get('type')} openItem={openItem} playItem={playItem} />;
  else if (page === 'detail') content = (
    <Detail type={parts[1] === 'tv' ? 'tv' : 'movie'} id={parts[2]} addons={addons}
      preferredServer={preferredServer} setPreferredServer={setPreferredServer}
      playWithServer={playWithServer} playDirect={playDirect} inWatchlist={inWatchlist} onToggleWatchlist={onToggleWatchlist} />
  );
  else if (page === 'library') content = <Library openItem={openItem} playItem={playItem} refreshKey={libRefresh} />;
  else if (page === 'addons') content = <AddonsPage addons={addons} setAddons={setAddons} />;
  else if (page === 'settings') content = <SettingsPage />;
  else content = <div className="empty">Page not found. <a href="#/" style={{ color: '#cbbcff' }}>Back to Board</a></div>;

  const submitSearch = (e) => {
    e.preventDefault();
    if (searchDraft.trim()) location.hash = `#/search?q=${encodeURIComponent(searchDraft.trim())}`;
  };

  return (
    <div className="shell">
      <aside className="rail">
        <a className="rail-logo" href="#/" title="Histream — Board">
          <span className="logo-tile"><svg viewBox="0 0 24 24" fill="white"><path d="M8 5v14l11-7z" /></svg></span>
        </a>
        <nav className="rail-nav">
          <a className={`rail-item${navOn('board')}`} href="#/"><span className="rail-ic">⌂</span><span className="rail-lb">Board</span></a>
          <a className={`rail-item${navOn('discover')}`} href="#/discover?type=movie"><span className="rail-ic">◎</span><span className="rail-lb">Discover</span></a>
          <a className={`rail-item${navOn('library')}`} href="#/library"><span className="rail-ic">▦</span><span className="rail-lb">Library</span></a>
          <a className={`rail-item${navOn('addons')}`} href="#/addons"><span className="rail-ic">＋</span><span className="rail-lb">Addons</span></a>
        </nav>
        <div className="rail-foot">
          <button className="backend-pill" title="Backend — Settings" onClick={() => { location.hash = '#/settings'; }}>{backendLabel}</button>
          <button className="iconbtn" title="Settings" onClick={() => { location.hash = '#/settings'; }}>⚙</button>
        </div>
      </aside>
      <div className="content">
        <header className="topbar">
          <a className="logo mobile-only" href="#/">
            <span className="logo-tile"><svg viewBox="0 0 24 24" fill="white"><path d="M8 5v14l11-7z" /></svg></span>
            <span className="word">HISTREAM</span>
          </a>
          <form className="searchbox" onSubmit={submitSearch}>
            <span aria-hidden>◎</span>
            <input value={searchDraft} onChange={(e) => setSearchDraft(e.target.value)} placeholder="Search movies & series…" aria-label="Search" />
          </form>
        </header>
        <main className="page">{content}</main>
        <footer>
          <b>HISTREAM</b> · Stremio-style React edition · same library as histream.dpdns.org &amp; simplex.yellod.dpdns.org<br />
          This app provides links to third-party services and your configured addons. It does not host any media files.
        </footer>
      </div>
      {playerSession ? (
        <Player session={playerSession} preferredServer={preferredServer} setPreferredServer={setPreferredServer}
          onClose={() => { setPlayerSession(null); setLibRefresh((v) => v + 1); }} />
      ) : null}
    </div>
  );
}
