import { CURRENT_APP_VERSION } from './versionCheck';

export interface LiveBuildInfo {
  version: string;
  buildId: string;
  checkedAt: number;
  hasNewBuild: boolean;
}

const BUILD_STORAGE_KEY = 'tricka4if_active_build_v1';
const AUTO_RELOAD_GUARD_KEY = 'tricka4if_auto_reload_once_v1';

export function getCurrentBuildId(): string {
  const metaBuild =
    typeof document !== 'undefined'
      ? document.querySelector('meta[name="x-build-id"]')?.getAttribute('content')?.trim()
      : '';
  return `${CURRENT_APP_VERSION}:${metaBuild || 'live'}`;
}

export function withCacheBust(url: string, buildId = getCurrentBuildId()): string {
  const clean = String(url || '').trim();
  if (!clean || clean.startsWith('data:') || clean.startsWith('blob:')) return clean;
  try {
    const parsed = new URL(clean, typeof window !== 'undefined' ? window.location.origin : 'https://localhost');
    parsed.searchParams.set('_v', encodeURIComponent(buildId));
    if (clean.startsWith('http://') || clean.startsWith('https://')) {
      return parsed.toString();
    }
    return `${parsed.pathname}${parsed.search}`;
  } catch {
    const sep = clean.includes('?') ? '&' : '?';
    return `${clean}${sep}_v=${encodeURIComponent(buildId)}`;
  }
}

export async function purgeStaleCachesAndWorkers(): Promise<void> {
  try {
    if (typeof caches !== 'undefined' && typeof caches.keys === 'function') {
      const keys = await caches.keys();
      await Promise.all(
        keys
          .filter((k) => !k.includes('tricka4if-keep'))
          .map((k) => caches.delete(k).catch(() => false)),
      );
    }
  } catch {
    // ignore cache api limitations
  }

  try {
    if (typeof navigator !== 'undefined' && 'serviceWorker' in navigator) {
      const regs = await navigator.serviceWorker.getRegistrations();
      await Promise.all(regs.map((r) => r.update().catch(() => r)));
    }
  } catch {
    // ignore service worker errors
  }
}

function compareSemverVersions(a: string, b: string): number {
  const parse = (v: string) =>
    String(v || '')
      .trim()
      .replace(/^[vV]/, '')
      .split('-')[0]
      .split('.')
      .map((p) => {
        const n = parseInt(p, 10);
        return Number.isFinite(n) && n >= 0 ? n : 0;
      });
  const pa = parse(a);
  const pb = parse(b);
  const len = Math.max(pa.length, pb.length, 3);
  for (let i = 0; i < len; i++) {
    const da = pa[i] ?? 0;
    const db = pb[i] ?? 0;
    if (da !== db) return da > db ? 1 : -1;
  }
  return 0;
}

export async function checkAndApplyLiveUpdate(
  apiBase = '',
  options: { autoReloadOnNewVersion?: boolean } = {},
): Promise<LiveBuildInfo> {
  const currentBuildId = getCurrentBuildId();
  const prevBuildId =
    typeof window !== 'undefined' ? window.localStorage.getItem(BUILD_STORAGE_KEY) || '' : '';

  if (prevBuildId && prevBuildId !== currentBuildId) {
    await purgeStaleCachesAndWorkers();
    try {
      window.localStorage.setItem(BUILD_STORAGE_KEY, currentBuildId);
      window.sessionStorage.removeItem(AUTO_RELOAD_GUARD_KEY);
    } catch {
      // ignore storage errors
    }
  } else if (!prevBuildId && typeof window !== 'undefined') {
    try {
      window.localStorage.setItem(BUILD_STORAGE_KEY, currentBuildId);
    } catch {
      // ignore
    }
  }

  try {
    const manifestUrl = withCacheBust(`${apiBase}/api/yt?action=version`, `${Date.now()}`);
    const res = await fetch(manifestUrl, { cache: 'no-store' });
    if (res.ok) {
      const json = await res.json();
      const remoteVer = String(json?.manifest?.version || '').trim().replace(/^[vV]/, '');
      const hasNewBuild = Boolean(remoteVer && compareSemverVersions(remoteVer, CURRENT_APP_VERSION) > 0);

      if (
        hasNewBuild &&
        options.autoReloadOnNewVersion &&
        typeof window !== 'undefined' &&
        window.sessionStorage.getItem(AUTO_RELOAD_GUARD_KEY) !== remoteVer
      ) {
        window.sessionStorage.setItem(AUTO_RELOAD_GUARD_KEY, remoteVer);
        await purgeStaleCachesAndWorkers();
        window.location.replace(withCacheBust(window.location.href, `${remoteVer}-${Date.now()}`));
      }

      return {
        version: remoteVer || CURRENT_APP_VERSION,
        buildId: currentBuildId,
        checkedAt: Date.now(),
        hasNewBuild,
      };
    }
  } catch {
    // ignore network errors
  }

  return {
    version: CURRENT_APP_VERSION,
    buildId: currentBuildId,
    checkedAt: Date.now(),
    hasNewBuild: false,
  };
}
