const { app, BrowserWindow, ipcMain, net, shell } = require('electron');
const fs = require('fs');
const path = require('path');

const COOKIE_FILE = () => path.join(app.getPath('userData'), 'simplex-cookies.json');

function loadCookies() {
  try {
    return JSON.parse(fs.readFileSync(COOKIE_FILE(), 'utf8'));
  } catch {
    return {};
  }
}

function saveCookies(jar) {
  try {
    fs.writeFileSync(COOKIE_FILE(), JSON.stringify(jar, null, 2));
  } catch {}
}

ipcMain.handle('simplex-http', async (_event, { url, method = 'GET', headers = {}, body = null }) => {
  const host = new URL(url).hostname;
  const jar = loadCookies();
  const hostJar = jar[host] || {};
  const reqHeaders = { Accept: 'application/json', ...headers };
  const cookieHeader = Object.entries(hostJar).map(([k, v]) => `${k}=${v}`).join('; ');
  if (cookieHeader && !reqHeaders.Cookie) reqHeaders.Cookie = cookieHeader;

  const res = await net.fetch(url, {
    method,
    headers: reqHeaders,
    body: body || undefined,
  });

  const setCookies = typeof res.headers.getSetCookie === 'function'
    ? res.headers.getSetCookie()
    : (res.headers.get('set-cookie') ? [res.headers.get('set-cookie')] : []);

  if (setCookies.length) {
    for (const sc of setCookies) {
      const pair = String(sc).split(';')[0];
      const idx = pair.indexOf('=');
      if (idx > 0) {
        hostJar[pair.slice(0, idx).trim()] = pair.slice(idx + 1).trim();
      }
    }
    jar[host] = hostJar;
    saveCookies(jar);
  }

  const text = await res.text();
  return { status: res.status, text };
});

function createWindow() {
  const win = new BrowserWindow({
    width: 1400,
    height: 900,
    minWidth: 880,
    minHeight: 580,
    backgroundColor: '#0c0b11',
    autoHideMenuBar: true,
    title: 'Simplex — Stremio Edition',
    webPreferences: {
      preload: path.join(__dirname, 'preload.cjs'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });

  // Embed players require fullscreen/autoplay permissions across nested iframes.
  win.webContents.session.setPermissionRequestHandler((_wc, permission, cb) => {
    cb(['media', 'fullscreen', 'pointerLock'].includes(permission));
  });

  win.webContents.setWindowOpenHandler(({ url }) => {
    shell.openExternal(url);
    return { action: 'deny' };
  });

  const devUrl = process.env.SIMPLEX_DEV_URL;
  if (devUrl) win.loadURL(devUrl);
  else win.loadFile(path.join(__dirname, '..', 'dist', 'index.html'));
}

app.whenReady().then(createWindow);
app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
app.on('activate', () => {
  if (BrowserWindow.getAllWindows().length === 0) createWindow();
});
