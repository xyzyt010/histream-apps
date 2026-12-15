import React, { useEffect, useState } from 'react';
import { SIMPLEX_BASE, login, logout, me } from '../lib/api.js';
import { SERVERS } from '../lib/servers.js';

export default function Settings({ preferredServer, setPreferredServer, onAuthChange }) {
  const [user, setUser] = useState(null);
  const [cred, setCred] = useState({ u: '', p: '' });
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');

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
        <h3>About</h3>
        <p className="st-note">
          Simplex — Stremio Edition. Powered exclusively by Simplex for catalog metadata, cast filmographies, Live TV, Watchlist, Continue Watching, and 40+ playback servers.
        </p>
      </div>
    </div>
  );
}
