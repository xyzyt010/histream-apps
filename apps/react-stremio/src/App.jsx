import React, { useCallback, useEffect, useRef, useState } from 'react';
import Home from './pages/Home.jsx';
import Discover from './pages/Discover.jsx';
import Detail from './pages/Detail.jsx';
import Person from './pages/Person.jsx';
import Search from './pages/Search.jsx';
import Library from './pages/Library.jsx';
import Live from './pages/Live.jsx';
import Settings from './pages/Settings.jsx';
import Player from './pages/Player.jsx';
import { getWatchlist, img, me, searchFast, toggleWatchlist } from './lib/api.js';
import { SERVERS } from './lib/servers.js';
import {
  BrandMark,
  DiscoverIcon,
  FullscreenIcon,
  HomeIcon,
  LibraryIcon,
  LiveIcon,
  SearchIcon,
  SettingsIcon,
  UserIcon,
} from './components/Icons.jsx';

function parseHash() {
  const h = location.hash.replace(/^#/, '') || '/';
  const [path, qs] = h.split('?');
  const parts = path.split('/').filter(Boolean);
  return { parts, params: new URLSearchParams(qs || '') };
}

export default function App() {
  const [route, setRoute] = useState(parseHash);
  const [preferredServer, setPreferredServerState] = useState(
    () => localStorage.getItem('simplex_preferred_server') || 'vidy',
  );
  const [playerSession, setPlayerSession] = useState(null);
  const [watchlistKeys, setWatchlistKeys] = useState(new Set());
  const [libRefresh, setLibRefresh] = useState(0);
  const [authUser, setAuthUser] = useState(null);

  const [searchDraft, setSearchDraft] = useState('');
  const [suggestions, setSuggestions] = useState([]);
  const [suggestOpen, setSuggestOpen] = useState(false);
  const [activeIdx, setActiveIdx] = useState(-1);
  const searchBoxRef = useRef(null);

  useEffect(() => {
    const onHash = () => {
      const key = location.hash.replace(/^#/, '') || '/';
      const stack = navStackRef.current;
      if (stack[stack.length - 1] !== key) stack.push(key);
      setRoute(parseHash());
      window.scrollTo(0, 0);
    };
    window.addEventListener('hashchange', onHash);
    return () => window.removeEventListener('hashchange', onHash);
  }, []);

  const syncAccount = useCallback(() => {
    getWatchlist().then((list) => {
      setWatchlistKeys(new Set((Array.isArray(list) ? list : []).map((x) => `${x.tmdbId}:${x.mediaType}`)));
    });
    me().then((d) => setAuthUser(d?.authenticated ? d.user : null));
  }, []);

  useEffect(() => { syncAccount(); }, [libRefresh, syncAccount]);

  useEffect(() => {
    const q = searchDraft.trim();
    if (q.length < 2) {
      setSuggestions([]);
      setSuggestOpen(false);
      setActiveIdx(-1);
      return undefined;
    }
    let alive = true;
    const t = setTimeout(() => {
      searchFast(q)
        .then((items) => {
          if (!alive) return;
          setSuggestions(items);
          setActiveIdx(-1);
          setSuggestOpen(items.length > 0);
        })
        .catch(() => { if (alive) setSuggestions([]); });
    }, 160);
    return () => { alive = false; clearTimeout(t); };
  }, [searchDraft]);

  useEffect(() => {
    const onDown = (e) => {
      if (searchBoxRef.current && !searchBoxRef.current.contains(e.target)) setSuggestOpen(false);
    };
    document.addEventListener('mousedown', onDown);
    return () => document.removeEventListener('mousedown', onDown);
  }, []);

  const setPreferredServer = (k) => {
    setPreferredServerState(k);
    localStorage.setItem('simplex_preferred_server', k);
  };

  // In-app navigation stack: Back always moves inside the app (never out).
  const navStackRef = useRef([location.hash.replace(/^#/, '') || '/']);
  const goBack = useCallback(() => {
    const stack = navStackRef.current;
    let target = '/';
    if (stack.length > 1) {
      stack.pop();
      target = stack[stack.length - 1] || '/';
    }
    window.history.replaceState(null, '', `#${target}`);
    setRoute(parseHash());
    window.scrollTo(0, 0);
  }, []);

  // Android hardware Back: close player / leave section, never kill the app.
  useEffect(() => {
    window.__stBack = () => {
      if (playerSession) {
        setPlayerSession(null);
        setLibRefresh((v) => v + 1);
        return;
      }
      goBack();
    };
    return () => { delete window.__stBack; };
  }, [playerSession, goBack]);

  const inWatchlist = useCallback((id, type) => watchlistKeys.has(`${id}:${type}`), [watchlistKeys]);

  const onToggleWatchlist = useCallback(async (item, was) => {
    setWatchlistKeys((prev) => {
      const next = new Set(prev);
      const k = `${item.id}:${item.mediaType}`;
      if (was) next.delete(k);
      else next.add(k);
      return next;
    });
    await toggleWatchlist(
      {
        tmdbId: Number(item.id),
        mediaType: item.mediaType,
        title: item.title,
        posterPath: item.posterPath,
        year: item.year || '',
      },
      was,
    );
    setLibRefresh((v) => v + 1);
  }, []);

  const openItem = useCallback((item) => {
    if (!item?.id) return;
    if (item.mediaType === 'person') {
      location.hash = `#/person/${item.id}`;
      return;
    }
    location.hash = `#/detail/${item.mediaType === 'tv' ? 'tv' : 'movie'}/${item.id}`;
  }, []);

  const openPerson = useCallback((personId) => {
    if (!personId) return;
    location.hash = `#/person/${personId}`;
  }, []);

  const openDiscoverGenre = useCallback((type, genreId) => {
    location.hash = `#/discover?type=${type === 'tv' ? 'tv' : 'movie'}&genre=${genreId}`;
  }, []);

  const playItem = useCallback((item, ep) => {
    const srv = SERVERS.find((s) => s.key === preferredServer && s.key !== 'self-hosted') || SERVERS[0];
    setPlayerSession({
      item,
      title: item.title,
      season: ep?.season || item.season || 1,
      episode: ep?.episode || item.episode || 1,
      mode: 'embed',
      server: srv,
    });
  }, [preferredServer]);

  const playDirect = useCallback(({ url, title, item, fileName }) => {
    setPlayerSession({
      item: item || { id: 0, mediaType: 'movie', title },
      title: fileName || title,
      mode: 'direct',
      directUrl: url,
    });
  }, []);

  const playLive = useCallback((channel, url, suggestions = []) => {
    setPlayerSession({
      item: { id: 0, mediaType: 'movie', title: channel.name, posterPath: channel.logo || null },
      title: channel.name,
      mode: 'direct',
      directUrl: url,
      season: 1,
      episode: 1,
      live: channel,
      liveChannels: suggestions,
    });
  }, []);

  const switchLive = useCallback((channel) => {
    setPlayerSession((prev) => prev ? {
      ...prev,
      item: { ...prev.item, title: channel.name, posterPath: channel.logo || null },
      title: channel.name,
      directUrl: channel.primaryStream || channel.streams?.[0]?.url || '',
      live: channel,
    } : null);
  }, []);

  const submitSearch = (e) => {
    e?.preventDefault();
    const q = searchDraft.trim();
    setSuggestOpen(false);
    if (q) location.hash = `#/search?q=${encodeURIComponent(q)}`;
  };

  const onSearchKey = (e) => {
    if (suggestOpen && suggestions.length) {
      if (e.key === 'ArrowDown') {
        e.preventDefault();
        setActiveIdx((i) => Math.min(i + 1, suggestions.length - 1));
        return;
      }
      if (e.key === 'ArrowUp') {
        e.preventDefault();
        setActiveIdx((i) => Math.max(i - 1, -1));
        return;
      }
      if (e.key === 'Escape') {
        setSuggestOpen(false);
        return;
      }
      if (e.key === 'Enter' && activeIdx >= 0 && suggestions[activeIdx]) {
        e.preventDefault();
        const picked = suggestions[activeIdx];
        setSuggestOpen(false);
        setSearchDraft('');
        openItem(picked);
        return;
      }
    }
    if (e.key === 'Enter') submitSearch(e);
  };

  const toggleFullscreen = () => {
    if (!document.fullscreenElement) document.documentElement.requestFullscreen?.().catch(() => {});
    else document.exitFullscreen?.().catch(() => {});
  };

  const { parts, params } = route;
  const page = parts[0] || 'board';
  const hideTopbar = page === 'detail' || page === 'person';
  const isNav = (name) => (page === name || (name === 'board' && page === '') ? ' on' : '');

  let content = null;
  if (page === 'board' || page === '') {
    content = <Home openItem={openItem} playItem={playItem} refreshKey={libRefresh} />;
  } else if (page === 'discover') {
    content = (
      <Discover
        type={params.get('type')}
        genre={params.get('genre')}
        sort={params.get('sort')}
        openItem={openItem}
        openPerson={openPerson}
        playItem={playItem}
        inWatchlist={inWatchlist}
        onToggleWatchlist={onToggleWatchlist}
      />
    );
  } else if (page === 'search') {
    content = (
      <Search
        query={params.get('q') || ''}
        openItem={openItem}
        openPerson={openPerson}
        playItem={playItem}
      />
    );
  } else if (page === 'detail') {
    content = (
      <Detail
        type={parts[1] === 'tv' ? 'tv' : 'movie'}
        id={parts[2]}
        openItem={openItem}
        openPerson={openPerson}
        openDiscoverGenre={openDiscoverGenre}
        playWithPreferred={playItem}
        playDirect={playDirect}
        inWatchlist={inWatchlist}
        onToggleWatchlist={onToggleWatchlist}
        onBack={goBack}
      />
    );
  } else if (page === 'person') {
    content = (
      <Person
        id={parts[1]}
        openItem={openItem}
        playItem={playItem}
        onBack={goBack}
      />
    );
  } else if (page === 'library') {
    content = (
      <Library
        openItem={openItem}
        playItem={playItem}
        refreshKey={libRefresh}
        onWatchlistSync={() => setLibRefresh((v) => v + 1)}
      />
    );
  } else if (page === 'live') {
    content = <Live onPlayChannel={playLive} />;
  } else if (page === 'settings') {
    content = (
      <Settings
        preferredServer={preferredServer}
        setPreferredServer={setPreferredServer}
        onAuthChange={() => setLibRefresh((v) => v + 1)}
      />
    );
  } else {
    content = <div className="st-empty">Page not found. <a href="#/">Back to Board</a></div>;
  }

  return (
    <div className="st-shell">
      <aside className="st-rail" aria-label="Primary navigation">
        <a className="st-rail-logo" href="#/" title="Simplex">
          <span className="st-logo-tile"><BrandMark /></span>
        </a>
        <nav className="st-rail-nav">
          <a className={`st-rail-item${isNav('board')}`} href="#/">
            <HomeIcon size={23} />
            <span>Home</span>
          </a>
          <a className={`st-rail-item${isNav('discover')}`} href="#/discover?type=movie">
            <DiscoverIcon size={23} />
            <span>Discover</span>
          </a>
          <a className={`st-rail-item${isNav('library')}`} href="#/library">
            <LibraryIcon size={23} />
            <span>Library</span>
          </a>
          <a className={`st-rail-item${isNav('live')}`} href="#/live">
            <LiveIcon size={23} />
            <span>Live</span>
          </a>
        </nav>
        <div className="st-rail-foot">
          <a className={`st-rail-item${isNav('settings')}`} href="#/settings">
            <SettingsIcon size={22} />
            <span>Settings</span>
          </a>
        </div>
      </aside>

      <div className="st-content">
        {!hideTopbar && (
        <header className="st-topbar">
          <a className="st-mobile-brand" href="#/" aria-label="Simplex Home">
            <span className="st-logo-tile is-sm"><BrandMark /></span>
          </a>

          <div className="st-search-wrap" ref={searchBoxRef}>
            <form className="st-search-pill" onSubmit={submitSearch}>
              <input
                value={searchDraft}
                onChange={(e) => setSearchDraft(e.target.value)}
                onFocus={() => { if (suggestions.length) setSuggestOpen(true); }}
                onKeyDown={onSearchKey}
                placeholder="Search anything…"
                aria-label="Search movies, series, and people"
              />
              <button type="submit" className="st-search-icon-btn" aria-label="Search">
                <SearchIcon size={17} />
              </button>
            </form>

            {suggestOpen && suggestions.length > 0 && (
              <div className="st-suggest-menu" role="listbox">
                {suggestions.map((s, idx) => (
                  <button
                    key={`${s.mediaType}-${s.id}`}
                    type="button"
                    className={`st-suggest-row${idx === activeIdx ? ' is-active' : ''}`}
                    onClick={() => {
                      setSuggestOpen(false);
                      setSearchDraft('');
                      openItem(s);
                    }}
                  >
                    {s.posterPath ? (
                      <img src={img(s.posterPath, 'w92')} alt="" />
                    ) : (
                      <span className="st-suggest-thumb">{s.title.slice(0, 2)}</span>
                    )}
                    <span className="st-suggest-text">
                      <strong>{s.title}</strong>
                      <small>
                        {s.mediaType === 'person'
                          ? 'Artist'
                          : `${s.year ? `${s.year} · ` : ''}${s.mediaType === 'tv' ? 'Series' : 'Movie'}`}
                      </small>
                    </span>
                  </button>
                ))}
              </div>
            )}
          </div>

          <div className="st-topbar-tools">
            <button type="button" className="st-top-tool desktop-only" onClick={toggleFullscreen} aria-label="Toggle fullscreen" title="Fullscreen">
              <FullscreenIcon size={18} />
            </button>
            <a className="st-top-tool" href="#/settings" aria-label="Account and Settings" title={authUser ? authUser.username : 'Account'}>
              {authUser ? <span className="st-user-badge">{authUser.username.slice(0, 1).toUpperCase()}</span> : <UserIcon size={18} />}
            </a>
          </div>
        </header>
        )}

        <main className="st-main">{content}</main>
      </div>

      <nav className="st-mobile-dock" aria-label="Mobile navigation">
        <a className={`st-mob-tab${isNav('board')}`} href="#/">
          <HomeIcon size={21} />
          <span>Home</span>
        </a>
        <a className={`st-mob-tab${isNav('discover')}`} href="#/discover?type=movie">
          <DiscoverIcon size={21} />
          <span>Discover</span>
        </a>
        <a className={`st-mob-tab${isNav('library')}`} href="#/library">
          <LibraryIcon size={21} />
          <span>Library</span>
        </a>
        <a className={`st-mob-tab${isNav('live')}`} href="#/live">
          <LiveIcon size={21} />
          <span>Live</span>
        </a>
        <a className={`st-mob-tab${isNav('settings')}`} href="#/settings">
          <SettingsIcon size={21} />
          <span>Settings</span>
        </a>
      </nav>

      {playerSession ? (
        <Player
          session={playerSession}
          preferredServer={preferredServer}
          setPreferredServer={setPreferredServer}
          onOpenItem={(it) => { setPlayerSession(null); openItem(it); }}
          onOpenPerson={(pid) => { setPlayerSession(null); openPerson(pid); }}
          onSwitchLive={switchLive}
          onClose={() => {
            setPlayerSession(null);
            setLibRefresh((v) => v + 1);
          }}
        />
      ) : null}
    </div>
  );
}
