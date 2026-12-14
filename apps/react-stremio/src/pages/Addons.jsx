import React, { useEffect, useState } from 'react';
import { DEFAULT_BACKENDS, getBase, setBase, me, login } from '../lib/api.js';
import { normalizeAddonUrl, fetchManifest, loadAddons, saveAddons, CINEMETA } from '../lib/addons.js';
import { getMdblistKey, setMdblistKey } from '../lib/ratings.js';

const POPULAR = [
  { name: 'Cinemeta (official)', url: CINEMETA, note: 'Catalogs + metadata (IMDb). No streams — pair with a stream addon.' },
  { name: 'Public Domain Movies', url: 'https://publicdomainmovies.pages.dev/manifest.json', note: 'Legal public-domain films, playable streams.' },
  { name: 'WatchHub (official)', url: 'https://watchhub.strem.io/manifest.json', note: '“Where to watch” purchase/rent links.' },
];

export function AddonsPage({ addons, setAddons }) {
  const [draft, setDraft] = useState('');
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');
  const [manifests, setManifests] = useState({});

  useEffect(() => {
    addons.forEach(async (a) => {
      try { const m = await fetchManifest(a.url); setManifests((v) => ({ ...v, [a.url]: m })); } catch {}
    });
  }, [addons]); // eslint-disable-line

  const persist = (next) => { setAddons(next); saveAddons(next); };
  const install = async (raw) => {
    setErr(''); setMsg('');
    const url = normalizeAddonUrl(raw);
    try {
      const m = await fetchManifest(url);
      if (addons.some((a) => a.url === url)) { setMsg(`“${m.name}” is already installed.`); return; }
      persist([...addons, { url, enabled: true }]);
      setManifests((v) => ({ ...v, [url]: m }));
      setMsg(`Installed “${m.name}” v${m.version || ''} — its catalogs now appear on the Board, and its streams on title pages.`);
      setDraft('');
    } catch (e) { setErr(`Couldn’t read that manifest (${e.message}). Paste a full addon URL ending in /manifest.json.`); }
  };

  return (
    <div className="wrap">
      <span className="hero-kicker">Addons</span>
      <h1>Install addons</h1>
      <p className="lede">Any Stremio-compatible addon works — paste its manifest URL. Catalogs become rows on the Board; stream addons merge into the Streams list on every title page, next to the histream server dropdown. Install only addons you trust, for content you own or are authorised to access.</p>

      <div className="card">
        <h3>Install by URL</h3>
        <div className="field">
          <input value={draft} onChange={(e) => setDraft(e.target.value)} placeholder="https://…/manifest.json" onKeyDown={(e) => e.key === 'Enter' && install(draft)} />
          <button className="btn btn-play" onClick={() => install(draft)}>Install addon</button>
        </div>
        {msg ? <div className="ok">{msg}</div> : null}
        {err ? <div className="err">{err}</div> : null}
        <div style={{ marginTop: 16, display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          {POPULAR.map((p) => (
            <button key={p.url} className="mini" title={p.note} onClick={() => install(p.url)}>+ {p.name}</button>
          ))}
        </div>
        <p className="note" style={{ color: 'var(--dim)', fontSize: 12.5, marginTop: 10, lineHeight: 1.6 }}>
          Popular stream addons people pair with histream: Torrentio, Comet, AIOStreams — configure them on their sites, then paste the generated manifest URL here.
        </p>
      </div>

      <div className="card">
        <h3>Installed ({addons.length})</h3>
        {addons.map((a) => {
          const m = manifests[a.url];
          return (
            <div className="addon" key={a.url}>
              {m?.logo ? <img src={m.logo} alt="" /> : <span style={{ width: 48, height: 48, borderRadius: 10, background: 'var(--accent)', display: 'grid', placeItems: 'center', fontWeight: 900 }}>H</span>}
              <div style={{ minWidth: 0 }}>
                <b>{m?.name || a.url}</b>
                <div style={{ color: 'var(--dim)', fontSize: 12.5, marginTop: 2, wordBreak: 'break-all' }}>
                  {m ? `${m.version || ''} · ${(m.resources || []).map((r) => typeof r === 'string' ? r : r.name).join(', ')} · ${a.url}` : a.url}
                </div>
              </div>
              <div className="switch">
                <button className={`mini ${a.enabled ? 'on' : ''}`} onClick={() => persist(addons.map((x) => x.url === a.url ? { ...x, enabled: !x.enabled } : x))}>{a.enabled ? 'On' : 'Off'}</button>
                <button className="mini danger" onClick={() => persist(addons.filter((x) => x.url !== a.url))}>Remove</button>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}

export function SettingsPage() {
  const [mdbKey, setMdbKey] = useState(getMdblistKey());
  const [mdbMsg, setMdbMsg] = useState('');
  const [backend, setBackend] = useState(getBase());
  const [custom, setCustom] = useState('');
  const [user, setUser] = useState(null);
  const [cred, setCred] = useState({ u: '', p: '' });
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');

  useEffect(() => { me().then((d) => setUser(d.authenticated ? d.user : null)); }, []);
  const applyBackend = (url) => {
    try { const u = new URL(url); if (!/^https?:$/.test(u.protocol)) throw 0; } catch { setErr('Enter a valid http(s) backend URL.'); return; }
    setBase(url); setBackend(url); setMsg(`Backend set to ${url}. Reloading data…`); setErr('');
    setTimeout(() => location.reload(), 500);
  };
  const doLogin = async (register) => {
    setErr(''); setMsg('');
    try { const d = await login(cred.u, cred.p, register); setUser(d.user || { username: cred.u }); setMsg(register ? 'Account created — welcome!' : 'Signed in. History/watchlist now sync to your account.'); }
    catch (e) { setErr(e.message); }
  };

  return (
    <div className="wrap">
      <span className="hero-kicker">Settings</span>
      <h1>Settings</h1>
      <p className="lede">One account and library for histream + simplex. Switch backend if one is down — both serve the same catalogue.</p>

      <div className="card">
        <h3>Backend</h3>
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          {DEFAULT_BACKENDS.map((b) => (
            <button key={b.url} className={`mini ${backend === b.url ? 'on' : ''}`} onClick={() => applyBackend(b.url)}>{b.label} · {b.url.replace('https://', '')}</button>
          ))}
        </div>
        <div className="field">
          <input value={custom} onChange={(e) => setCustom(e.target.value)} placeholder="Custom backend URL — https://your-instance.example" />
          <button className="btn btn-ghost" onClick={() => applyBackend(custom)}>Use custom backend</button>
        </div>
        <p style={{ color: 'var(--dim)', fontSize: 12.5, marginTop: 10 }}>Current: {backend}</p>
      </div>

      <div className="card">
        <h3>Account</h3>
        {user ? (
          <div className="ok">Signed in as <b>{user.username}</b>. Continue Watching + Library sync across histream, simplex and this app.</div>
        ) : (
          <>
            <p style={{ color: 'var(--dim)', fontSize: 13.5, lineHeight: 1.6 }}>No email, no password reset theatre — pick a username. Without an account this device uses a guest cookie.</p>
            <div className="field">
              <input value={cred.u} onChange={(e) => setCred({ ...cred, u: e.target.value })} placeholder="Username" autoComplete="username" />
              <input type="password" value={cred.p} onChange={(e) => setCred({ ...cred, p: e.target.value })} placeholder="Password" autoComplete="current-password" />
            </div>
            <div className="btnrow">
              <button className="btn btn-play" onClick={() => doLogin(false)}>Sign in</button>
              <button className="btn btn-ghost" onClick={() => doLogin(true)}>Create account</button>
            </div>
          </>
        )}
        {msg ? <div className="ok">{msg}</div> : null}
        {err ? <div className="err">{err}</div> : null}
      </div>

      <div className="card">
        <h3>Ratings — MDBList</h3>
        <p style={{ color: 'var(--dim)', fontSize: 13.5, lineHeight: 1.65 }}>
          One MDBList call fills every score on a title page: IMDb, TMDB, Rotten Tomatoes (critics + audience),
          Metacritic, Letterboxd, Trakt, RogerEbert.com and more — each with its official logo and a link to the source.
          Get a <b>free</b> key at <a href="https://mdblist.com" target="_blank" rel="noreferrer" style={{ color: '#cbbcff' }}>mdblist.com</a> → Preferences → API (1,000 requests/day).
          The key stays on this device only.
        </p>
        <div className="field">
          <input type="password" value={mdbKey} onChange={(e) => setMdbKey(e.target.value)} placeholder="MDBList API key" autoComplete="off" />
          <button className="btn btn-play" onClick={() => { setMdblistKey(mdbKey); setMdbMsg(mdbKey ? 'MDBList key saved — open any title to see all agency scores.' : 'MDBList key removed.'); }}>Save key</button>
          {mdbKey ? <button className="btn btn-ghost" onClick={() => { setMdbKey(''); setMdblistKey(''); setMdbMsg('MDBList key removed.'); }}>Remove</button> : null}
        </div>
        {mdbMsg ? <div className="ok">{mdbMsg}</div> : null}
      </div>

      <div className="card">
        <h3>About this app</h3>
        <p style={{ color: 'var(--dim)', lineHeight: 1.7, fontSize: 13.5 }}>
          “Histream Stremio” is the React edition of the histream suite — Stremio-style Board, Discover and Streams, powered by the same histream/simplex TMDB backend, server catalogue and self-hosted library as the web apps. Sister apps: Kotlin/Compose (Nuvio style) and Histream One (Slint + Skia native). This app hosts no media; playback comes from the servers/addons you configure.
        </p>
      </div>
    </div>
  );
}
