// Shared ad/tracker blocklist + in-page ad neutraliser (web / Capacitor / Electron).
export const BLOCKED_AD_DOMAINS = [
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

export function isAdUrl(url) {
  if (!url) return false;
  let host = '';
  try { host = new URL(url, location?.href || 'https://x/').hostname.toLowerCase(); } catch { return false; }
  if (!host) return false;
  if (BLOCKED_AD_DOMAINS.some((d) => host === d || host.endsWith(`.${d}`))) return true;
  if (host.startsWith('ads.') || host.startsWith('ad.') || host.startsWith('banner.')) return true;
  if (host.includes('.ads.') || host.includes('.adserver.')) return true;
  const path = (() => { try { return new URL(url).pathname.toLowerCase(); } catch { return ''; } })();
  return path.includes('/ads/') || path.includes('/adserver') || path.includes('/advert') ||
    path.includes('popunder') || path.includes('prebid');
}

const AD_SELECTORS = [
  '.adsbygoogle', 'ins.adsbygoogle', '[id^="google_ads"]', '[id*="popunder"]',
  '[class*="popunder"]', '[class*="ad-overlay"]', '[class*="ad_overlay"]',
  '[id*="ad-overlay"]', '[class*="sponsored-content"]',
];

let installed = false;

/** In-page defence: block popunders, strip known ad overlays, block ad iframes. */
export function installWebAdblock() {
  if (installed || typeof window === 'undefined') return;
  installed = true;

  try {
    window.open = function blockedWindowOpen() { return null; };
  } catch {}

  try {
    const clean = () => {
      document.querySelectorAll(AD_SELECTORS.join(',')).forEach((el) => el.remove());
      document.querySelectorAll('iframe[src]').forEach((frame) => {
        if (isAdUrl(frame.getAttribute('src'))) frame.remove();
      });
    };
    clean();
    const observer = new MutationObserver(() => clean());
    observer.observe(document.documentElement, { childList: true, subtree: true });
    setInterval(clean, 2500);
  } catch {}

  try {
    document.addEventListener('click', (e) => {
      const link = e.target?.closest?.('a[href]');
      if (link && isAdUrl(link.href)) {
        e.preventDefault();
        e.stopPropagation();
      }
    }, true);
  } catch {}
}