import React, { useEffect, useState } from 'react';
import { SIMPLEX_BASE, login, logout, me } from '../lib/api.js';
import { SERVERS } from '../lib/servers.js';
import { APP_VERSION, RELEASES_URL, checkForUpdate } from '../lib/version.js';

const RECORDER_KEY = 'simplex_recorder_installed';

export default function Settings({ preferredServer, setPreferredServer, onAuthChange }) {
  const [user, setUser] = useState(null);
  const [cred, setCred] = useState({ u: '', p: '' });
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');
  const [updateMsg, setUpdateMsg] = useState('');
  const [updateUrl, setUpdateUrl] = useState('');
  const [checkingUpdate, setCheckingUpdate] = useState(false);
  const [recorderOn, setRecorderOn] = useState(() => {
    try { return localStorage.getItem(RECORDER_KEY) !== '0'; } catch { return true; }
  });

  const doUpdateCheck = async () => {
    setCheckingUpdate(true);
    setUpdateMsg('');
    try {
      const r = await checkForUpdate(APP_VERSION);
      if (r.latest && r.latest !== APP_VERSION) {
        setUpdateMsg(`Update available: ${r.tag}`);
        setUpdateUrl(r.url || RELEASES_URL);
      } else {
        setUpdateUrl('');
        setUpdateMsg(`You’re on the latest version (v${APP_VERSION}).`);
      }
    } catch (e) {
      setUpdateMsg(e.message || 'Could not check for updates.');
    } finally {
      setCheckingUpdate(false);
    }
  };

  const openRelease = (url = RELEASES_URL) => {
    if (typeof window !== 'undefined' && window.SimplexNative?.openUrl) {
      window.SimplexNative.openUrl(url);
    } else if (window.simplexDesktop?.openExternal) {
      window.simplexDesktop.openExternal(url);
    } else {
      window.location.assign(url);
    }
  };

  const toggleRecorder = () => {
    const next = !recorderOn;
    setRecorderOn(next);
    try { localStorage.setItem(RECORDER_KEY, next ? '1' : '0'); } catch {}
    setMsg(next ? 'Live Recorder module installed natively on this device.' : 'Live Recorder module uninstalled.');
  };

  useEffect(() => {
    me().then((d) => setUser(d?.authenticated ? d.user : null));
  }, []);

  const submitAuth = async (register) => {
    setErr('');
    setMsg('');
    try {
      const d = await login(cred.u.trim(), cred.p, register);
      setUser(d?.user || { username: cred.u.trim() });
      setMsg(register ? 'Account created and synced.' : 'Signed in to Simplex.');
      onAuthChange?.();
    } catch (e) {
      setErr(e.message || 'Authentication failed');
    }
  };

  const doLogout = async () => {
    await logout();
    setUser(null);
    setMsg('Signed out.');
    onAuthChange?.();
  };

  return (
    <div className="st-wrap st-settings">
      <h1>Settings</h1>
      <p className="st-sub">Connected to Simplex ({SIMPLEX_BASE.replace('https://', '')})</p>

      <div className="st-card-box">
        <h3>Simplex Account</h3>
        {user ? (
          <div className="st-account-row">
            <div>
              <div className="st-account-name">{user.username}</div>
              <div className="st-account-note">History and watchlist sync automatically across Simplex.</div>
            </div>
            <button type="button" className="st-btn st-btn-glass" onClick={doLogout}>Sign out</button>
          </div>
        ) : (
          <>
            <p className="st-note">Sign in or create an account to sync Continue Watching and Watchlist with Simplex. Without an account, a guest profile is saved on this device.</p>
            <div className="st-field-row">
              <input
                value={cred.u}
                onChange={(e) => setCred({ ...cred, u: e.target.value })}
                placeholder="Username"
                autoComplete="username"
              />
              <input
                type="password"
                value={cred.p}
                onChange={(e) => setCred({ ...cred, p: e.target.value })}
                placeholder="Password"
                autoComplete="current-password"
              />
            </div>
            <div className="st-btn-row">
              <button type="button" className="st-btn st-btn-play" onClick={() => submitAuth(false)}>Sign in</button>
              <button type="button" className="st-btn st-btn-glass" onClick={() => submitAuth(true)}>Create account</button>
            </div>
          </>
        )}
        {msg ? <div className="st-ok">{msg}</div> : null}
        {err ? <div className="st-err">{err}</div> : null}
      </div>

      <div className="st-card-box">
        <h3>Default Playback Server</h3>
        <p className="st-note">Used when pressing Play from the board or detail page. You can switch servers anytime inside the player.</p>
        <div className="st-field-row">
          <select
            className="st-select is-wide"
            value={preferredServer}
            onChange={(e) => setPreferredServer(e.target.value)}
            aria-label="Default server"
          >
            {SERVERS.filter((s) => s.key !== 'self-hosted').map((s) => (
              <option key={s.key} value={s.key}>{s.name}{s.anime ? ' (Anime)' : ''}</option>
            ))}
          </select>
        </div>
      </div>

      <div className="st-card-box">
        <h3>Live Recorder</h3>
        <p className="st-note">
          {recorderOn
            ? 'Installed natively on this device. Record any IPTV channel from its player — files are saved to Downloads/Simplex and the module adds no background services.'
            : 'Uninstalled. Recording controls are hidden from Live TV players. You can reinstall at any time; nothing runs in the background.'}
        </p>
        <div className="st-btn-row">
          <button type="button" className={recorderOn ? 'st-btn st-btn-glass' : 'st-btn st-btn-play'} onClick={toggleRecorder}>
            {recorderOn ? 'Uninstall Live Recorder' : 'Install Live Recorder'}
          </button>
        </div>
      </div>

      <div className="st-card-box">
        <h3>Ad blocking</h3>
        <p className="st-note">
          On. Ad and tracker requests are blocked in the app and inside player embeds, popups are disabled, and ad overlays are stripped automatically.
        </p>
      </div>

      <div className="st-card-box">
        <h3>About</h3>
        <p className="st-note">
          Simplex — Stremio Edition v{APP_VERSION}. Powered exclusively by Simplex for catalog metadata, cast filmographies, Live TV, Watchlist, Continue Watching, and 40+ playback servers.
        </p>
        {updateMsg ? <div className="st-ok">{updateMsg}</div> : null}
        <div className="st-btn-row">
          <button type="button" className="st-btn st-btn-glass" onClick={doUpdateCheck} disabled={checkingUpdate}>
            {checkingUpdate ? 'Checking…' : 'Check for updates'}
          </button>
          {updateUrl ? (
            <button type="button" className="st-btn st-btn-play" onClick={() => openRelease(updateUrl)}>Download update</button>
          ) : (
            <button type="button" className="st-btn st-btn-glass" onClick={() => openRelease(RELEASES_URL)}>Release notes</button>
          )}
        </div>
      </div>
    </div>
  );
}
