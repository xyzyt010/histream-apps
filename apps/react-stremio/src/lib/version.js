export const APP_VERSION = '1.2.0';
export const UPDATE_REPO = 'xyzyt010/histream-apps';
export const RELEASES_URL = `https://github.com/${UPDATE_REPO}/releases/latest`;

export async function checkForUpdate(currentVersion = APP_VERSION) {
  const res = await fetch(`https://api.github.com/repos/${UPDATE_REPO}/releases/latest`, {
    headers: { Accept: 'application/vnd.github+json' },
    cache: 'no-store',
  });
  if (!res.ok) throw new Error(`Update check failed (${res.status})`);
  const data = await res.json();
  const tag = String(data?.tag_name || '').trim();
  return { tag, latest: tag.replace(/^v/, ''), url: data?.html_url || RELEASES_URL };
}