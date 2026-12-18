const { app, BrowserWindow, ipcMain, net, shell, session } = require('electron');
const fs = require('fs');
const path = require('path');

const BLOCKED_AD_DOMAINS = [
  'doubleclick.net', 'googlesyndication.com', 'googleadservices.com', 'googletagservices.com',
  'adservice.google.com', 'ads.google.com', 'adnxs.com', 'adsrvr.org', 'rubiconproject.com',
  'pubmatic.com', 'openx.net', 'criteo.com', 'criteo.net', 'taboola.com', 'outbrain.com',
  'mgid.com', 'revcontent.com', 'popads.net', 'popcash.net', 'propellerads.com',
  'propellerclick.com', 'onetag-sys.com', 'adsterra.com', 'exoclick.com', 'exosrv.com',
  'juicyads.com', 'trafficjunky.net', 'clickadu.com', 'hilltopads.net', 'monetag.com',
  'monetag.in', 'adcash.com', 'adskeeper.com', 'adskeeper.co.uk', 'a-ads.com',
  'bidvertiser.com', 'clickaine.com', 'clicksor.com', 'displaycontentnetwork.com',
  'evadav.com', 'galaksion.com', 'kadam.net', 'media.net', 'popunder.ru', 'popmyads.com',
  'revenuehits.com', 'adfoc.us', 'adf.ly', 'shorte.st', 'linkbucks.com', 'yllix.com',
  'google-analytics.com', 'googletagmanager.com', 'hotjar.com', 'mixpanel.com',
  'segment.io', 'amplitude.com', 'scorecardresearch.com', 'quantserve.com',
];

function isAdUrl(rawUrl) {
  let parsed;
  try { parsed = new URL(rawUrl); } catch { return false; }
  const host = parsed.hostname.toLowerCase();
  if (BLOCKED_AD_DOMAINS.some((d) => host === d || host.endsWith(`.${d}`))) return true;
  if (host.startsWith('ads.') || host.startsWith('ad.') || host.startsWith('banner.')) return true;
  if (host.includes('.ads.') || host.includes('.adserver.')) return true;
  const p = parsed.pathname.toLowerCase();
  return p.includes('/ads/') || p.includes('/adserver') || p.includes('/advert') ||
    p.includes('popunder') || p.includes('prebid');
}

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

ipcMain.handle('simplex-open-external', async (_event, url) => {
  if (typeof url === 'string' && /^https?:\/\//.test(url)) { try { await shell.openExternal(url); } catch {} }
  return true;
});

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

  const ses = win.webContents.session;
  ses.webRequest.onBeforeRequest({ urls: ['<all_urls>'] }, (details, callback) => {
    callback({ cancel: isAdUrl(details.url) });
  });
  // Block popups/popunders entirely (ads use these for external opens).
  ses.setPermissionRequestHandler((_wc, permission, cb) => {
    cb(['media', 'fullscreen', 'pointerLock'].includes(permission));
  });
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https:\/\/github\.com\/xyzyt010\//.test(url)) shell.openExternal(url);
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
