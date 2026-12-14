const { app, BrowserWindow, shell } = require('electron');
const path = require('path');

function createWindow() {
  const win = new BrowserWindow({
    width: 1400, height: 900, minWidth: 900, minHeight: 600,
    backgroundColor: '#181726', autoHideMenuBar: true, title: 'Histream — Stremio style',
    webPreferences: {
      preload: path.join(__dirname, 'preload.cjs'),
      contextIsolation: true, nodeIntegration: false, sandbox: true,
    },
  });
  // Embed players (videasy, vidsrc, …) must keep fullscreen/autoplay permissions.
  win.webContents.session.setPermissionRequestHandler((_wc, permission, cb) => {
    cb(['media', 'fullscreen', 'pointerLock'].includes(permission));
  });
  // The histream API sends no CORS headers (same-origin for the web apps). This
  // desktop client is a different origin, so echo the Origin back for API calls
  // (scoped to the known backends + MDBList; everything else untouched).
  const CORS_HOSTS = ['histream.dpdns.org', 'simplex.yellod.dpdns.org', 'api.mdblist.com'];
  win.webContents.session.webRequest.onHeadersReceived((details, cb) => {
    let host = '';
    try { host = new URL(details.url).hostname; } catch {}
    if (!CORS_HOSTS.includes(host)) return cb({ responseHeaders: details.responseHeaders });
    const origin = (details.responseHeaders['access-control-allow-origin'] || [])[0];
    const headers = { ...details.responseHeaders };
    if (!origin) {
      headers['Access-Control-Allow-Origin'] = ['*'];
      headers['Access-Control-Allow-Headers'] = ['Content-Type, Accept, Range, Authorization'];
      headers['Access-Control-Allow-Methods'] = ['GET, POST, DELETE, OPTIONS'];
    }
    cb({ responseHeaders: headers });
  });
  win.webContents.setWindowOpenHandler(({ url }) => { shell.openExternal(url); return { action: 'deny' }; });
  const devUrl = process.env.HISTREAM_DEV_URL;
  if (devUrl) win.loadURL(devUrl);
  else win.loadFile(path.join(__dirname, '..', 'dist', 'index.html'));
}
app.whenReady().then(createWindow);
app.on('window-all-closed', () => { if (process.platform !== 'darwin') app.quit(); });
app.on('activate', () => { if (BrowserWindow.getAllWindows().length === 0) createWindow(); });
