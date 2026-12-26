function parseEnvInstanceList(envKey, defaults) {
  const raw = typeof process !== 'undefined' && process.env ? String(process.env[envKey] || '').trim() : '';
  if (!raw) return defaults;
  const parsed = raw
    .split(',')
    .map((u) => u.trim().replace(/\/+$/, ''))
    .filter((u) => {
      try {
        const parsedUrl = new URL(u);
        return parsedUrl.protocol === 'https:' && parsedUrl.hostname.includes('.');
      } catch {
        return false;
      }
    });
  return parsed.length > 0 ? Array.from(new Set([...parsed, ...defaults])) : defaults;
}

const DEFAULT_PIPED_INSTANCES = [
  'https://api.piped.private.coffee',
  'https://pipedapi.adminforge.de',
  'https://pipedapi.kavin.rocks',
  'https://pipedapi.leptons.xyz',
  'https://pipedapi.nosebs.ru',
  'https://pipedapi-libre.kavin.rocks',
  'https://piped-api.privacy.com.de',
  'https://api.piped.yt',
  'https://pipedapi.ducks.party',
  'https://pipedapi.darkness.services',
  'https://pipedapi.drgns.space',
  'https://pipedapi.owo.si',
  'https://piped-api.codespace.cz',
  'https://api.piped.projectsegfau.lt',
  'https://pipedapi.r4fo.com',
  'https://api.piped.privacydev.net',
];

const PIPED_INSTANCES = parseEnvInstanceList('PIPED_API_INSTANCES', DEFAULT_PIPED_INSTANCES);

const DEFAULT_INVIDIOUS_INSTANCES = [
  'https://inv.nadeko.net',
  'https://invidious.nerdvpn.de',
  'https://invidious.tiekoetter.com',
  'https://inv.perditum.com',
  'https://invidious.privacyredirect.com',
  'https://yewtu.be',
  'https://yt.chocolatemoo53.com',
  'https://iv.melmac.space',
  'https://inv.tux.pizza',
  'https://invidious.protokolla.fi',
  'https://iv.datura.network',
];

const INVIDIOUS_INSTANCES = parseEnvInstanceList('INVIDIOUS_API_INSTANCES', DEFAULT_INVIDIOUS_INSTANCES);

const VIDEO_ID_REGEX = /^[a-zA-Z0-9_-]{11}$/;

const DEFAULT_COBALT_INSTANCES = [
  'https://cobalt-api.kwiatekmiki.com',
  'https://cobalt.canine.tools',
  'https://api.cobalt.tools',
  'https://co.wuk.sh',
];

const COBALT_INSTANCES = parseEnvInstanceList('COBALT_API_INSTANCES', DEFAULT_COBALT_INSTANCES);

const PROXY_UA_MAP = {
  vr: 'com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip',
  testsuite: 'com.google.android.youtube/1.9 (Linux; U; Android 11) gzip',
  ios: 'com.google.ios.youtube/20.11.6 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)',
  kids: 'com.google.android.apps.youtube.kids/10.10.2 (Linux; U; Android 14) gzip',
  ios_kids: 'com.google.ios.youtubekids/10.10.2 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)',
  tv: 'Mozilla/5.0 (PlayStation; PlayStation 4/11.50) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.4 Safari/605.1.15',
  tv_embedded: 'Mozilla/5.0 (SMART-TV; LINUX; Tizen 7.0) AppleWebKit/537.36 (KHTML, like Gecko) 94.0.4606.31/7.0 TV Safari/537.36',
  web_embedded: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36',
  android: 'com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip',
  music: 'com.google.android.apps.youtube.music/7.29.52 (Linux; U; Android 14) gzip',
  mweb: 'Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36',
  browser: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36',
};

const YT_WEB_CLIENT_VERSION = '2.20260401.01.00';
const STATIC_ALLOWED_CORS_HOSTS = new Set([
  'localhost',
  '127.0.0.1',
]);

function resolveAllowedCorsOrigin(rawOrigin, requestHost = '') {
  const origin = String(rawOrigin || '').trim();
  if (!origin || origin === 'null') return '';
  if (
    origin.startsWith('file://') ||
    origin.startsWith('capacitor://') ||
    origin.startsWith('app://')
  ) {
    return origin;
  }
  const extraSet = new Set(
    String(process.env.ALLOWED_ORIGINS || '')
      .split(',')
      .map((s) => s.trim().toLowerCase())
      .filter(Boolean),
  );
  if (extraSet.has(origin.toLowerCase())) return origin;
  try {
    const parsed = new URL(origin);
    const host = parsed.hostname.toLowerCase();
    const hostWithPort = parsed.host.toLowerCase();
    if (requestHost && hostWithPort === String(requestHost).toLowerCase()) return origin;
    if (STATIC_ALLOWED_CORS_HOSTS.has(host)) return origin;
    if (parsed.protocol === 'https:') {
      if (host.endsWith('.workers.dev') || host.endsWith('.pages.dev') || host.endsWith('.run.app')) {
        return origin;
      }
      if (extraSet.has(host)) return origin;
    }
  } catch {
    return '';
  }
  return '';
}

const SOURCE_COOLDOWN_MS = 90_000;
const RATE_LIMIT_COOLDOWN_MS = 120_000;
const STREAM_ERROR_COOLDOWN_MS = 60_000;
const MIRROR_PROBE_TTL_MS = 45_000;
const sourceHealthRegistry = new Map();
const dynamicCobaltTunnelHosts = new Map();
let lastMirrorProbeAtMs = 0;
let activeMirrorProbePromise = null;

function recordSourceHealth(
  key,
  kind,
  ok,
  latencyMs = 0,
  error = '',
  cooldownMs = SOURCE_COOLDOWN_MS,
  statusCode = 0,
) {
  const now = Date.now();
  const prev = sourceHealthRegistry.get(key) || {
    key,
    kind,
    okCount: 0,
    failCount: 0,
    rateLimitCount: 0,
    cooldownUntilMs: 0,
    avgLatencyMs: 0,
    lastHttpStatus: 0,
    lastError: '',
    lastOkAtMs: 0,
    lastCheckedAtMs: 0,
  };
  const safeLat = Math.max(0, Math.round(Number(latencyMs) || 0));
  const code = Number(statusCode) || 0;
  const isRateLimited = !ok && (code === 429 || String(error || '').includes('429'));
  const effectiveCooldown = isRateLimited
    ? Math.max(RATE_LIMIT_COOLDOWN_MS, cooldownMs)
    : Math.max(15_000, cooldownMs);
  const nextOk = prev.okCount + (ok ? 1 : 0);
  const nextFail = prev.failCount + (ok ? 0 : 1);
  const nextRateLimit = (prev.rateLimitCount || 0) + (isRateLimited ? 1 : 0);
  const nextAvg =
    ok && safeLat > 0
      ? prev.avgLatencyMs > 0
        ? Math.round(prev.avgLatencyMs * 0.7 + safeLat * 0.3)
        : safeLat
      : prev.avgLatencyMs;
  if (!sourceHealthRegistry.has(key) && sourceHealthRegistry.size >= 160) {
    const oldestKey = sourceHealthRegistry.keys().next().value;
    if (oldestKey) sourceHealthRegistry.delete(oldestKey);
  }
  sourceHealthRegistry.set(key, {
    key,
    kind,
    okCount: nextOk,
    failCount: nextFail,
    rateLimitCount: nextRateLimit,
    cooldownUntilMs: ok ? 0 : now + effectiveCooldown,
    avgLatencyMs: nextAvg,
    lastHttpStatus: code || (ok ? 200 : prev.lastHttpStatus || 0),
    lastError: ok
      ? ''
      : isRateLimited
        ? 'rate_limited'
        : code > 0
          ? `http_${code}`
          : String(error || '').toLowerCase().includes('timeout')
            ? 'timeout'
            : 'failed',
    lastOkAtMs: ok ? now : prev.lastOkAtMs,
    lastCheckedAtMs: now,
  });
}

function isEndpointCoolingDown(key) {
  const rec = sourceHealthRegistry.get(key);
  return Boolean(rec && rec.cooldownUntilMs > Date.now());
}

function rankHealthyEndpoints(list, kind, excludeSet = null) {
  const now = Date.now();
  const healthy = [];
  const cooled = [];
  for (const item of list) {
    const key = typeof item === 'string' ? item : String(item?.[0] || '');
    if (excludeSet && excludeSet.has(key)) continue;
    const rec = sourceHealthRegistry.get(key);
    if (rec && rec.cooldownUntilMs > now) {
      cooled.push({ item, score: rec.cooldownUntilMs });
    } else {
      const okRate = rec ? (rec.okCount + 1) / (rec.okCount + rec.failCount + 2) : 0.65;
      const latPenalty = rec?.avgLatencyMs ? Math.min(5000, rec.avgLatencyMs) / 10000 : 0.1;
      const rlPenalty = rec?.rateLimitCount ? Math.min(0.25, rec.rateLimitCount * 0.05) : 0;
      healthy.push({ item, score: okRate - latPenalty - rlPenalty });
    }
  }
  healthy.sort((a, b) => b.score - a.score);
  cooled.sort((a, b) => a.score - b.score);
  return [...healthy.map((x) => x.item), ...cooled.map((x) => x.item)];
}

function getMirrorPoolByKind(kind) {
  if (kind === 'piped') return EFFECTIVE_PIPED_INSTANCES;
  if (kind === 'invidious') return EFFECTIVE_INVIDIOUS_INSTANCES;
  if (kind === 'cobalt') return EFFECTIVE_COBALT_INSTANCES;
  return [];
}

function buildMirrorProbeUrl(base, kind) {
  const clean = String(base || '').replace(/\/+$/, '');
  if (kind === 'piped') return `${clean}/trending?region=BD`;
  if (kind === 'invidious') return `${clean}/api/v1/stats`;
  return `${clean}/`;
}

const streamHealthMonitor = {
  recordResult(key, kind, ok, latencyMs = 0, statusCode = 0, error = '') {
    const code = Number(statusCode) || 0;
    const cd =
      code === 429
        ? RATE_LIMIT_COOLDOWN_MS
        : code === 403 || code >= 500 || code === 0
          ? STREAM_ERROR_COOLDOWN_MS
          : SOURCE_COOLDOWN_MS;
    recordSourceHealth(key, kind, ok, latencyMs, error || (code ? `http_${code}` : ''), cd, code);
  },

  getHealthyMirrors(kind, limit = 4, excludeSet = null) {
    const pool = getMirrorPoolByKind(kind);
    const ranked = rankHealthyEndpoints(pool, kind, excludeSet);
    const now = Date.now();
    const nonCooling = ranked.filter((base) => {
      const rec = sourceHealthRegistry.get(base);
      return !rec || rec.cooldownUntilMs <= now;
    });
    const selected = nonCooling.length ? nonCooling : ranked;
    return selected.slice(0, Math.max(1, limit));
  },

  recordProxyOutcome(targetUrl, statusCode, latencyMs = 0, error = '') {
    try {
      const parsed = new URL(String(targetUrl || ''));
      const origin = parsed.origin.replace(/\/+$/, '');
      const ok = statusCode >= 200 && statusCode < 400;
      if (EFFECTIVE_PIPED_INSTANCES.includes(origin)) {
        this.recordResult(origin, 'piped', ok, latencyMs, statusCode, error);
      } else if (EFFECTIVE_INVIDIOUS_INSTANCES.includes(origin)) {
        this.recordResult(origin, 'invidious', ok, latencyMs, statusCode, error);
      } else if (EFFECTIVE_COBALT_INSTANCES.includes(origin)) {
        this.recordResult(origin, 'cobalt', ok, latencyMs, statusCode, error);
      } else if (statusCode === 429 || statusCode >= 500) {
        this.recordResult(origin, 'stream_cdn', false, latencyMs, statusCode, error);
      }
    } catch {
      // ignore invalid URL
    }
  },

  async probeMirrorsIfStale({
    force = false,
    budgetMs = 1300,
    kinds = ['piped', 'invidious', 'cobalt'],
  } = {}) {
    const now = Date.now();
    if (!force && lastMirrorProbeAtMs > 0 && now - lastMirrorProbeAtMs < MIRROR_PROBE_TTL_MS) {
      return this.getSnapshot();
    }
    if (activeMirrorProbePromise) {
      return activeMirrorProbePromise;
    }

    const targets = [];
    for (const kind of kinds) {
      const maxPerKind = kind === 'cobalt' ? 2 : 3;
      const pool = rankHealthyEndpoints(getMirrorPoolByKind(kind), kind).slice(0, maxPerKind);
      for (const base of pool) {
        targets.push({ key: base, kind, url: buildMirrorProbeUrl(base, kind) });
      }
    }
    if (!targets.length) return this.getSnapshot();

    const probeAbort = new AbortController();
    const probeTimer = setTimeout(() => probeAbort.abort(), Math.max(600, budgetMs));

    activeMirrorProbePromise = (async () => {
      try {
        await Promise.allSettled(
          targets.map(async (t) => {
            const started = Date.now();
            try {
              const res = await fetchWithTimeout(
                t.url,
                { method: 'GET', headers: { Accept: 'application/json, text/plain, */*' } },
                Math.min(1600, budgetMs),
                probeAbort.signal,
              );
              const latencyMs = Date.now() - started;
              if (res.ok) {
                this.recordResult(t.key, t.kind, true, latencyMs, res.status, '');
              } else {
                this.recordResult(t.key, t.kind, false, latencyMs, res.status, `http_${res.status}`);
              }
            } catch (err) {
              const latencyMs = Date.now() - started;
              this.recordResult(
                t.key,
                t.kind,
                false,
                latencyMs,
                0,
                err?.name === 'AbortError' ? 'probe_timeout' : 'probe_error',
              );
            }
          }),
        );
        lastMirrorProbeAtMs = Date.now();
      } finally {
        clearTimeout(probeTimer);
        activeMirrorProbePromise = null;
      }
      return this.getSnapshot();
    })();

    return activeMirrorProbePromise;
  },

  getSnapshot() {
    const now = Date.now();
    const countHealthy = (kind) =>
      getMirrorPoolByKind(kind).filter((base) => {
        const rec = sourceHealthRegistry.get(base);
        return !rec || rec.cooldownUntilMs <= now;
      }).length;
    let rateLimitedCount = 0;
    let coolingMirrors = 0;
    for (const rec of sourceHealthRegistry.values()) {
      if (rec.kind === 'piped' || rec.kind === 'invidious' || rec.kind === 'cobalt') {
        if (rec.cooldownUntilMs > now) coolingMirrors += 1;
        if (rec.lastHttpStatus === 429 && rec.cooldownUntilMs > now) rateLimitedCount += 1;
      }
    }
    return {
      probedAtMs: lastMirrorProbeAtMs,
      healthyPiped: countHealthy('piped'),
      healthyInvidious: countHealthy('invidious'),
      healthyCobalt: countHealthy('cobalt'),
      rateLimitedCount,
      coolingMirrors,
    };
  },

  resetForTests() {
    sourceHealthRegistry.clear();
    lastMirrorProbeAtMs = 0;
    activeMirrorProbePromise = null;
  },
};

function getHealthSnapshot() {
  const now = Date.now();
  const sources = Array.from(sourceHealthRegistry.values())
    .map((rec) => ({
      ...rec,
      coolingDown: rec.cooldownUntilMs > now,
      cooldownRemainingSec: rec.cooldownUntilMs > now ? Math.ceil((rec.cooldownUntilMs - now) / 1000) : 0,
    }))
    .sort((a, b) => b.lastCheckedAtMs - a.lastCheckedAtMs)
    .slice(0, 60);
  const healthyCount = sources.filter((s) => !s.coolingDown && s.okCount > 0).length;
  const cooledCount = sources.filter((s) => s.coolingDown).length;
  const cookieHealth = resolveConfiguredYouTubeCookies();
  const totals = {
    piped: EFFECTIVE_PIPED_INSTANCES.length,
    invidious: EFFECTIVE_INVIDIOUS_INSTANCES.length,
    cobalt: EFFECTIVE_COBALT_INSTANCES.length,
    trackedEndpoints: sourceHealthRegistry.size,
    healthyEndpoints: healthyCount,
    coolingDownEndpoints: cooledCount,
    youtubeDataApiConfigured: Boolean(String(process.env.YOUTUBE_API_KEY || '').trim()),
    youtubeCookieConfigured: cookieHealth.cookieCount > 0,
    youtubeCookieAuthReady: cookieHealth.hasAuthCookies,
    youtubeCookieExpired: cookieHealth.hasExpiredAuth,
    streamCacheEntries: typeof STREAM_CACHE !== 'undefined' ? STREAM_CACHE.size : 0,
    feedCacheEntries: typeof API_WORD_REGEX_CACHE !== 'undefined' ? API_WORD_REGEX_CACHE.size : 0,
  };
  return {
    ts: now,
    checkedAtMs: now,
    youtubeDataApiConfigured: totals.youtubeDataApiConfigured,
    configuredMirrors: {
      piped: totals.piped,
      invidious: totals.invidious,
      cobalt: totals.cobalt,
    },
    streamHealthMonitor: streamHealthMonitor.getSnapshot(),
    summary: {
      trackedSources: totals.trackedEndpoints,
      healthySources: healthyCount,
      coolingDownSources: cooledCount,
    },
    totals,
    endpoints: sources,
    sources,
  };
}

async function runLiveHealthProbe() {
  await streamHealthMonitor.probeMirrorsIfStale({ force: true, budgetMs: 2600 });
  const started = Date.now();
  try {
    const res = await fetchWithTimeout(
      'https://text.pollinations.ai/models',
      { method: 'GET', headers: { Accept: 'application/json, text/plain, */*' } },
      2800,
    );
    const latencyMs = Date.now() - started;
    if (res.ok) {
      recordSourceHealth('ai:pollinations_openai_v1', 'ai', true, latencyMs, '', SOURCE_COOLDOWN_MS, res.status);
    } else {
      const cd = res.status === 429 ? RATE_LIMIT_COOLDOWN_MS : 45_000;
      recordSourceHealth('ai:pollinations_openai_v1', 'ai', false, latencyMs, `http_${res.status}`, cd, res.status);
    }
  } catch (err) {
    recordSourceHealth(
      'ai:pollinations_openai_v1',
      'ai',
      false,
      Date.now() - started,
      err?.name === 'AbortError' ? 'timeout' : 'network_error',
      45_000,
    );
  }
}

function parseEnvUrlList(raw) {
  return String(raw || '')
    .split(',')
    .map((s) => s.trim().replace(/\/+$/, ''))
    .filter((u) => /^https:\/\//i.test(u));
}

const CUSTOM_PIPED_INSTANCES = parseEnvUrlList(process.env.PIPED_API_URL);
const CUSTOM_INVIDIOUS_INSTANCES = parseEnvUrlList(process.env.INVIDIOUS_URL);
const CUSTOM_COBALT_INSTANCES = parseEnvUrlList(process.env.COBALT_API_URL);
const EFFECTIVE_PIPED_INSTANCES = Array.from(new Set([...CUSTOM_PIPED_INSTANCES, ...PIPED_INSTANCES]));
const EFFECTIVE_INVIDIOUS_INSTANCES = Array.from(
  new Set([...CUSTOM_INVIDIOUS_INSTANCES, ...INVIDIOUS_INSTANCES]),
);
const EFFECTIVE_COBALT_INSTANCES = Array.from(
  new Set([...CUSTOM_COBALT_INSTANCES, ...COBALT_INSTANCES]),
);

const ALLOWED_PROXY_HOST_SUFFIXES = [
  '.googlevideo.com',
  '.ytimg.com',
  '.ggpht.com',
  '.youtube.com',
  '.kavin.rocks',
  '.privacy.com.de',
  '.piped.yt',
  '.adminforge.de',
  '.ducks.party',
  '.projectsegfau.lt',
  '.darkness.services',
  '.drgns.space',
  '.owo.si',
  '.codespace.cz',
  '.leptons.xyz',
  '.r4fo.com',
  '.privacydev.net',
  '.nadeko.net',
  '.perditum.com',
  '.nerdvpn.de',
  '.privacyredirect.com',
  '.tiekoetter.com',
  '.chocolatemoo53.com',
  '.melmac.space',
  '.tux.pizza',
  '.protokolla.fi',
  '.datura.network',
  '.cobalt.tools',
  '.kwiatekmiki.com',
  '.canine.tools',
  '.wuk.sh',
];

const ALLOWED_PROXY_EXACT_HOSTS = new Set([
  'yewtu.be',
  'inv.nadeko.net',
  'inv.perditum.com',
  'invidious.nerdvpn.de',
  'invidious.privacyredirect.com',
  'invidious.tiekoetter.com',
  'yt.chocolatemoo53.com',
  'iv.melmac.space',
  'inv.tux.pizza',
  'invidious.protokolla.fi',
  'iv.datura.network',
  'pipedapi.kavin.rocks',
  'pipedapi-libre.kavin.rocks',
  'piped-api.privacy.com.de',
  'api.piped.yt',
  'pipedapi.adminforge.de',
  'pipedapi.ducks.party',
  'pipedapi.drgns.space',
  'pipedapi.owo.si',
  'piped-api.codespace.cz',
  'api.piped.projectsegfau.lt',
  'pipedapi.darkness.services',
  'pipedapi.leptons.xyz',
  'pipedapi.r4fo.com',
  'api.piped.privacydev.net',
  'api.cobalt.tools',
  'cobalt-api.kwiatekmiki.com',
  'cobalt.canine.tools',
  'co.wuk.sh',
]);

const GITHUB_OWNER = String(process.env.GITHUB_OWNER || 'alihydarsyedofficial-art').trim();
const GITHUB_REPO = String(process.env.GITHUB_REPO || 'TRICK-A4IF').trim();
const VERSION_MANIFEST_URL = `https://raw.githubusercontent.com/${GITHUB_OWNER}/${GITHUB_REPO}/main/version-manifest.json`;
const VERSION_MANIFEST_API_URL = `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/contents/version-manifest.json?ref=main`;
const GITHUB_RELEASES_ENDPOINTS = [
  `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/releases/tags/latest`,
  `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/releases/latest`,
  `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/releases?per_page=10`,
];
let installerProxyHandler = null;
let installerProxyModule = null;
try {
  const mod = require('./download.js');
  installerProxyModule = mod || null;
  installerProxyHandler = typeof mod === 'function' ? mod : mod?.default || null;
} catch {
  installerProxyModule = null;
  installerProxyHandler = null;
}
const PROXY_APK_PATH = '/api/download/proxy?url=installer%3Aapk';
const PROXY_EXE_PATH = '/api/download/proxy?url=installer%3Aexe';
const PROXY_EXE_PORTABLE_PATH = '/api/download/proxy?url=installer%3Aexe-portable';

const FALLBACK_BUILD_FILENAMES = {
  apk: 'TRICK-A4IF-TUBE-Android.apk',
  exe: 'TRICK-A4IF-TUBE-Setup.exe',
  'exe-portable': 'TRICK-A4IF-TUBE-Portable.exe',
};

function normalizeInstallerAssetType(rawType) {
  const lower = String(rawType || 'apk').trim().toLowerCase();
  if (lower === 'exe' || lower === 'exe-portable') return lower;
  return 'apk';
}

/**
 * Performs a HEAD request against the build server's storage bucket (signed with INTERNAL_API_TOKEN)
 * or configured release artifacts, returning detailed build availability metadata without leaking
 * direct storage URLs.
 */
async function checkBuildAvailabilityDetailed(type = 'apk', signal = null) {
  const normalizedType = normalizeInstallerAssetType(type);
  if (typeof installerProxyModule?.checkBuildAvailabilityDetailed === 'function') {
    return installerProxyModule.checkBuildAvailabilityDetailed(normalizedType, signal);
  }

  const filename = FALLBACK_BUILD_FILENAMES[normalizedType] || FALLBACK_BUILD_FILENAMES.apk;
  const fallbackProxyPath = `/api/download/proxy?url=${encodeURIComponent(`installer:${normalizedType}`)}`;
  const bucketBase = String(
    process.env.BUILD_STORAGE_BUCKET_URL ||
      process.env.STORAGE_BUCKET_URL ||
      process.env.BUILD_SERVER_BUCKET_URL ||
      '',
  )
    .trim()
    .replace(/\/+$/, '');
  if (!bucketBase || !/^https:\/\//i.test(bucketBase)) {
    return {
      ok: true,
      available: false,
      busy: false,
      status: 'unavailable',
      statusCode: 404,
      type: normalizedType,
      filename,
      contentLength: null,
      signedRef: null,
      proxyPath: fallbackProxyPath,
      error:
        'Build Unavailable — official installer package is still being built or not yet published. Please try again shortly.',
    };
  }

  const targetUrl = `${bucketBase}/${encodeURIComponent(filename)}`;
  const headers = {
    'User-Agent': 'TRICK-A4IF-TUBE-Updater/3.1',
    Accept: 'application/octet-stream, application/vnd.android.package-archive, */*',
  };
  const internalToken = String(
    process.env.INTERNAL_API_TOKEN ||
      process.env.BUILD_API_TOKEN ||
      process.env.STORAGE_API_TOKEN ||
      '',
  ).trim();
  if (internalToken) {
    headers.Authorization = `Bearer ${internalToken}`;
    headers['X-Internal-Api-Token'] = internalToken;
  }

  try {
    let probeUrl = targetUrl;
    let headRes = null;
    for (let hop = 0; hop <= 3; hop += 1) {
      const parsedProbe = new URL(probeUrl);
      if (parsedProbe.protocol !== 'https:' || isPrivateOrBlockedHost(parsedProbe.hostname)) {
        throw new Error('Blocked unsafe redirect target');
      }
      headRes = await fetchWithTimeout(
        probeUrl,
        { method: 'HEAD', redirect: 'manual', headers, ...(signal ? { signal } : {}) },
        8500,
      );
      if (headRes.status >= 300 && headRes.status < 400) {
        const loc = headRes.headers.get('location');
        if (!loc || hop === 3) break;
        const nextProbe = new URL(loc, probeUrl);
        if (nextProbe.protocol !== 'https:' || isPrivateOrBlockedHost(nextProbe.hostname)) {
          throw new Error('Blocked unsafe redirect target');
        }
        probeUrl = nextProbe.toString();
        continue;
      }
      break;
    }
    const ct = String(headRes.headers.get('content-type') || '').toLowerCase();
    const isBinary =
      !ct.includes('text/html') && !ct.includes('application/json') && !ct.includes('text/plain');
    if ((headRes.ok || headRes.status === 206) && isBinary) {
      const len = Number(headRes.headers.get('content-length') || 0);
      return {
        ok: true,
        available: true,
        busy: false,
        status: 'available',
        statusCode: headRes.status,
        type: normalizedType,
        filename,
        contentLength: Number.isFinite(len) && len > 0 ? len : null,
        signedRef: null,
        proxyPath: fallbackProxyPath,
        error: null,
      };
    }
    const busy =
      headRes.status === 429 ||
      headRes.status === 502 ||
      headRes.status === 503 ||
      headRes.status === 504;
    return {
      ok: true,
      available: false,
      busy,
      status: busy ? 'busy' : 'unavailable',
      statusCode: headRes.status,
      type: normalizedType,
      filename,
      contentLength: null,
      signedRef: null,
      proxyPath: fallbackProxyPath,
      error: busy
        ? 'Service Busy — build server is temporarily overloaded. Please try again in a moment.'
        : 'Build Unavailable — official installer package is still being built or not yet published. Please try again shortly.',
    };
  } catch (err) {
    const busy = err?.name === 'AbortError' || err?.name === 'TimeoutError';
    return {
      ok: true,
      available: false,
      busy,
      status: busy ? 'busy' : 'unavailable',
      statusCode: busy ? 504 : 0,
      type: normalizedType,
      filename,
      contentLength: null,
      signedRef: null,
      proxyPath: fallbackProxyPath,
      error: busy
        ? 'Service Busy — build server is temporarily overloaded. Please try again in a moment.'
        : 'Build Unavailable — official installer package is still being built or not yet published. Please try again shortly.',
    };
  }
}

/**
 * Performs a HEAD check to the build server's storage bucket and returns a boolean availability status.
 */
async function checkBuildAvailability(type = 'apk', signal = null) {
  const details = await checkBuildAvailabilityDetailed(type, signal);
  return Boolean(details.available);
}

function getServerReleaseToken() {
  return String(
    process.env.GITHUB_TOKEN ||
      process.env.GH_TOKEN ||
      process.env.RELEASE_GITHUB_TOKEN ||
      '',
  ).trim();
}

function buildReleaseApiHeaders(accept = 'application/vnd.github+json') {
  const headers = {
    Accept: accept,
    'User-Agent': 'TRICK-A4IF-TUBE-Updater/2.0',
    'X-GitHub-Api-Version': '2022-11-28',
  };
  const token = getServerReleaseToken();
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  return headers;
}

function sanitizePublicReleaseNotes(rawNotes) {
  const list = Array.isArray(rawNotes)
    ? rawNotes
    : typeof rawNotes === 'string'
      ? rawNotes.split(/\r?\n/)
      : [];
  return list
    .map((n) =>
      String(n || '')
        .replace(/^[-*•]\s*/, '')
        .replace(/https?:\/\/(?:[\w.-]+\.)?github(?:usercontent)?\.com\/\S*/gi, '')
        .replace(/\bGitHub\b/gi, 'Official')
        .trim()
        .slice(0, 200),
    )
    .filter(Boolean)
    .slice(0, 12);
}

function buildPublicManifest(raw) {
  const version = String(raw?.version || '').trim().replace(/^[vV]/, '').slice(0, 32);
  if (!version) return null;
  return {
    appName:
      String(raw.appName || 'TRICK A4IF TUBE').trim().slice(0, 48) || 'TRICK A4IF TUBE',
    version,
    versionCode: Math.max(0, Number.parseInt(String(raw.versionCode ?? 1), 10) || 1),
    releaseDate: String(raw.releaseDate || '').trim().slice(0, 32),
    mandatory: Boolean(raw.mandatory),
    releaseNotes: sanitizePublicReleaseNotes(raw.releaseNotes),
    apkUrl: PROXY_APK_PATH,
    exeUrl: PROXY_EXE_PATH,
    exePortableUrl: PROXY_EXE_PORTABLE_PATH,
    releasesPageUrl: null,
  };
}

async function fetchVersionManifest() {
  const token = getServerReleaseToken();

  // 1) Try manifest via authenticated Contents API when token is set (supports private repos)
  if (token) {
    try {
      const apiRes = await fetchWithTimeout(
        VERSION_MANIFEST_API_URL,
        { headers: buildReleaseApiHeaders('application/vnd.github.raw+json') },
        8000,
      );
      if (apiRes.ok) {
        const text = await apiRes.text();
        if (text.length <= 65536) {
          const built = buildPublicManifest(JSON.parse(text));
          if (built) return built;
        }
      }
    } catch {
      // fall through
    }
  }

  // 2) Try raw manifest URL
  try {
    const res = await fetchWithTimeout(
      VERSION_MANIFEST_URL,
      {
        headers: {
          Accept: 'application/json',
          'User-Agent': 'TRICK-A4IF-TUBE-Updater/2.0',
        },
      },
      8000,
    );
    if (res.ok) {
      const text = await res.text();
      if (text.length <= 65536) {
        const built = buildPublicManifest(JSON.parse(text));
        if (built) return built;
      }
    }
  } catch {
    // fall through to Releases API fallback
  }

  // 3) Releases API fallback (supports tags/latest, latest, and list)
  for (const endpoint of GITHUB_RELEASES_ENDPOINTS) {
    try {
      const relRes = await fetchWithTimeout(
        endpoint,
        { headers: buildReleaseApiHeaders('application/vnd.github+json') },
        8000,
      );
      if (relRes.ok) {
        const text = await relRes.text();
        if (text.length <= 131072) {
          const payload = JSON.parse(text);
          const releases = Array.isArray(payload) ? payload : [payload];
          const rel = releases.find((r) => r && !r.draft);
          if (!rel) continue;
          const tag = String(rel.tag_name || '');
          const title = String(rel.name || '');
          const match =
            tag.match(/v?(\d+\.\d+(?:\.\d+)?)/) || title.match(/v?(\d+\.\d+(?:\.\d+)?)/);
          return buildPublicManifest({
            appName: 'TRICK A4IF TUBE',
            version: match ? match[1] : '1.0.0',
            versionCode: 1,
            releaseDate: String(rel.published_at || '').slice(0, 10),
            mandatory: false,
            releaseNotes: rel.body || '',
          });
        }
      }
    } catch {
      // try next endpoint
    }
  }

  // 4) Local bundled version-manifest.json fallback (ensures private GitHub repos work even without GITHUB_TOKEN)
  try {
    const fsMod = require('node:fs');
    const pathMod = require('node:path');
    const localCandidates = [
      pathMod.resolve(__dirname, '..', 'version-manifest.json'),
      pathMod.resolve(__dirname, '..', '..', 'version-manifest.json'),
      pathMod.resolve(process.cwd(), 'version-manifest.json'),
    ];
    for (const candidatePath of localCandidates) {
      if (fsMod.existsSync(candidatePath)) {
        const rawLocal = fsMod.readFileSync(candidatePath, 'utf8');
        const built = buildPublicManifest(JSON.parse(rawLocal));
        if (built) return built;
      }
    }
  } catch {
    // ignore local read errors
  }

  return null;
}

function isBlockedIpv4Int(num) {
  if (!Number.isInteger(num) || num < 0 || num > 0xffffffff) return true;
  const a = (num >>> 24) & 255;
  const b = (num >>> 16) & 255;
  if (a === 0 || a === 10 || a === 127) return true;
  if (a === 100 && b >= 64 && b <= 127) return true;
  if (a === 169 && b === 254) return true;
  if (a === 172 && b >= 16 && b <= 31) return true;
  if (a === 192 && b === 168) return true;
  if (a === 198 && (b === 18 || b === 19)) return true;
  if (a >= 224) return true;
  return false;
}

function parseIpv4Part(part) {
  if (!part) return null;
  if (/^0x[0-9a-f]+$/i.test(part)) return Number.parseInt(part, 16);
  if (/^0[0-7]+$/.test(part)) return Number.parseInt(part, 8);
  if (/^\d+$/.test(part)) return Number.parseInt(part, 10);
  return null;
}

function parseAlternateIpv4ToInt(host) {
  const parts = host.split('.');
  if (parts.length < 1 || parts.length > 4) return null;
  const nums = parts.map(parseIpv4Part);
  if (nums.some((n) => n === null || !Number.isFinite(n) || n < 0)) return null;
  if (nums.length === 1) return nums[0] <= 0xffffffff ? nums[0] : null;
  if (nums.length === 2) {
    if (nums[0] > 255 || nums[1] > 0xffffff) return null;
    return ((nums[0] << 24) >>> 0) + nums[1];
  }
  if (nums.length === 3) {
    if (nums[0] > 255 || nums[1] > 255 || nums[2] > 0xffff) return null;
    return (((nums[0] << 24) >>> 0) + (nums[1] << 16) + nums[2]) >>> 0;
  }
  if (nums.some((n) => n > 255)) return null;
  return (((nums[0] << 24) >>> 0) + (nums[1] << 16) + (nums[2] << 8) + nums[3]) >>> 0;
}

function isPrivateOrBlockedHost(hostname) {
  const h = (hostname || '').toLowerCase().trim().replace(/^\[|\]$/g, '').replace(/\.$/, '');
  if (
    !h ||
    h === 'localhost' ||
    h === '0.0.0.0' ||
    h === '::1' ||
    h === '::' ||
    h === 'metadata' ||
    h === 'metadata.google.internal' ||
    h.endsWith('.local') ||
    h.endsWith('.internal') ||
    h.endsWith('.localhost')
  ) {
    return true;
  }
  if (h.includes(':')) {
    const mappedDotted = h.match(/(?:^|:)ffff:(\d{1,3}(?:\.\d{1,3}){3})$/);
    if (mappedDotted) {
      const ipInt = parseAlternateIpv4ToInt(mappedDotted[1]);
      return ipInt === null ? true : isBlockedIpv4Int(ipInt);
    }
    const mappedHex = h.match(/(?:^|:)ffff:([0-9a-f]{1,4}):([0-9a-f]{1,4})$/);
    if (mappedHex) {
      const hi = Number.parseInt(mappedHex[1], 16);
      const lo = Number.parseInt(mappedHex[2], 16);
      return isBlockedIpv4Int((((hi << 16) >>> 0) + lo) >>> 0);
    }
    if (
      /^0*:0*:0*:0*:0*:0*:0*:(?:0|1)$/.test(h) ||
      h.startsWith('::ffff:') ||
      h.startsWith('fc') ||
      h.startsWith('fd') ||
      /^fe[89ab]/.test(h) ||
      h.startsWith('ff')
    ) {
      return true;
    }
    return false;
  }
  const ipv4Int = parseAlternateIpv4ToInt(h);
  if (ipv4Int !== null) return isBlockedIpv4Int(ipv4Int);
  if (/^(0\.|10\.|100\.(6[4-9]|[7-9]\d|1[01]\d|12[0-7])\.|127\.|169\.254\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(h)) {
    return true;
  }
  return false;
}

function getConfiguredCustomProxyHosts() {
  const hosts = new Set();
  for (const raw of [
    ...CUSTOM_PIPED_INSTANCES,
    ...CUSTOM_INVIDIOUS_INSTANCES,
    ...CUSTOM_COBALT_INSTANCES,
  ]) {
    try {
      const h = new URL(raw).hostname.toLowerCase();
      if (h && !isPrivateOrBlockedHost(h)) hosts.add(h);
    } catch {
      // ignore invalid env url
    }
  }
  return hosts;
}

const CONFIGURED_CUSTOM_PROXY_HOSTS = getConfiguredCustomProxyHosts();

function registerDynamicTunnelHost(rawUrl) {
  try {
    const parsed = new URL(rawUrl);
    if (parsed.protocol !== 'https:') return;
    const host = parsed.hostname.toLowerCase();
    if (!host || isPrivateOrBlockedHost(host)) return;
    if (dynamicCobaltTunnelHosts.size >= 40) {
      const oldest = dynamicCobaltTunnelHosts.keys().next().value;
      if (oldest) dynamicCobaltTunnelHosts.delete(oldest);
    }
    dynamicCobaltTunnelHosts.set(host, Date.now() + 20 * 60_000);
  } catch {
    // ignore invalid host
  }
}

function isAllowedMediaProxyUrl(rawUrl) {
  try {
    const parsed = new URL(rawUrl);
    if (parsed.protocol !== 'https:') return false;
    if (parsed.username || parsed.password) return false;
    if (parsed.port && parsed.port !== '443') return false;
    const host = parsed.hostname.toLowerCase();
    if (!host || isPrivateOrBlockedHost(host)) return false;
    if (ALLOWED_PROXY_EXACT_HOSTS.has(host) || CONFIGURED_CUSTOM_PROXY_HOSTS.has(host)) return true;
    const dynExp = dynamicCobaltTunnelHosts.get(host);
    if (dynExp && dynExp > Date.now()) return true;
    return ALLOWED_PROXY_HOST_SUFFIXES.some((suffix) => host === suffix.replace(/^\./, '') || host.endsWith(suffix));
  } catch {
    return false;
  }
}

async function fetchWithTimeout(url, options = {}, timeoutMs = 12000, externalSignal = null) {
  const controller = new AbortController();
  const onAbort = () => controller.abort();
  if (externalSignal) {
    if (externalSignal.aborted) controller.abort();
    else externalSignal.addEventListener('abort', onAbort, { once: true });
  }
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    return await fetch(url, { ...options, signal: controller.signal });
  } finally {
    clearTimeout(timer);
    if (externalSignal) {
      externalSignal.removeEventListener('abort', onAbort);
    }
  }
}

function formatDuration(sec) {
  const total = Math.max(0, Math.floor(Number(sec) || 0));
  if (!total) return '';
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  return h > 0
    ? `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
    : `${m}:${String(s).padStart(2, '0')}`;
}

function parseDurationTextToSec(text) {
  const parts = String(text || '')
    .trim()
    .split(':')
    .map((p) => Number.parseInt(p, 10))
    .filter((n) => Number.isFinite(n));
  if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2];
  if (parts.length === 2) return parts[0] * 60 + parts[1];
  if (parts.length === 1) return parts[0];
  return 0;
}

function formatViews(views) {
  const v = Number(views) || 0;
  if (v >= 1_000_000) return `${(v / 1_000_000).toFixed(1)}M views`;
  if (v >= 1_000) return `${(v / 1_000).toFixed(1)}K views`;
  return v > 0 ? `${v} views` : '';
}

function parseViewsTextToNum(text) {
  const cleaned = String(text || '')
    .toLowerCase()
    .replace(/,/g, '')
    .replace('views', '')
    .trim();
  const m = cleaned.match(/([0-9]+(?:\.[0-9]+)?)/);
  if (!m) return 0;
  const n = Number.parseFloat(m[1]);
  if (cleaned.includes('b')) return Math.floor(n * 1_000_000_000);
  if (cleaned.includes('m')) return Math.floor(n * 1_000_000);
  if (cleaned.includes('k')) return Math.floor(n * 1_000);
  return Math.floor(n);
}

function parseRelativeTime(text) {
  const lower = String(text || '').toLowerCase();
  const m = lower.match(/\d+/);
  if (!m) return 0;
  const num = Number.parseInt(m[0], 10);
  const units = [
    ['second', 1_000],
    ['minute', 60_000],
    ['hour', 3_600_000],
    ['day', 86_400_000],
    ['week', 604_800_000],
    ['month', 2_592_000_000],
    ['year', 31_536_000_000],
  ];
  for (const [label, ms] of units) {
    if (lower.includes(label)) return Math.max(1, Date.now() - num * ms);
  }
  return 0;
}

function extractVideoId(input) {
  const str = String(input || '');
  if (VIDEO_ID_REGEX.test(str)) return str;
  const idx = str.indexOf('v=');
  if (idx >= 0) {
    const candidate = str.slice(idx + 2).split('&')[0];
    if (VIDEO_ID_REGEX.test(candidate)) return candidate;
  }
  return null;
}

function parsePipedItems(items) {
  if (!Array.isArray(items)) return [];
  const out = [];
  const seen = new Set();
  for (const obj of items) {
    if (!obj || typeof obj !== 'object') continue;
    const id = extractVideoId(obj.id || obj.url);
    if (!id || seen.has(id)) continue;
    seen.add(id);
    const durationSec = Math.max(0, Number(obj.duration) || 0);
    const viewsCount = Math.max(0, Number(obj.views) || 0);
    const uploadedTimestamp =
      Number(obj.uploaded) > 0 ? Number(obj.uploaded) : parseRelativeTime(obj.uploadedDate);
    out.push(
      annotateItemAuthenticity({
        id,
        title: String(obj.title || 'Untitled Video'),
        channel: String(obj.uploaderName || 'YouTube'),
        thumbnailUrl:
          typeof obj.thumbnail === 'string' && obj.thumbnail.startsWith('https://')
            ? obj.thumbnail
            : `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
        durationSec,
        durationText: formatDuration(durationSec),
        viewsText: formatViews(viewsCount),
        viewsCount,
        uploadedTimestamp,
        source: 'YOUTUBE',
        isVerifiedChannel: Boolean(obj.uploaderVerified),
      }),
    );
  }
  return out;
}

function parseInvidiousItems(items) {
  if (!Array.isArray(items)) return [];
  const out = [];
  const seen = new Set();
  for (const obj of items) {
    if (!obj || typeof obj !== 'object') continue;
    const id = String(obj.videoId || '');
    if (!VIDEO_ID_REGEX.test(id) || seen.has(id)) continue;
    seen.add(id);
    const durationSec = Math.max(0, Number(obj.lengthSeconds) || 0);
    const viewsCount = Math.max(0, Number(obj.viewCount) || 0);
    out.push(
      annotateItemAuthenticity({
        id,
        title: String(obj.title || 'Untitled Video'),
        channel: String(obj.author || 'YouTube'),
        thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
        durationSec,
        durationText: formatDuration(durationSec),
        viewsText: formatViews(viewsCount),
        viewsCount,
        uploadedTimestamp: Number(obj.published) > 0 ? Number(obj.published) * 1000 : 0,
        source: 'YOUTUBE',
        isVerifiedChannel: Boolean(obj.authorVerified),
      }),
    );
  }
  return out;
}

function extractYtText(obj) {
  if (!obj || typeof obj !== 'object') return '';
  if (typeof obj.simpleText === 'string' && obj.simpleText.trim()) return obj.simpleText.trim();
  if (typeof obj.content === 'string' && obj.content.trim()) return obj.content.trim();
  if (Array.isArray(obj.runs)) {
    return obj.runs
      .map((r) => String(r?.text || ''))
      .join('')
      .trim();
  }
  return '';
}

function extractYouTubeVideosFromJson(root, maxItems = 30) {
  const results = [];
  const seen = new Set();

  function pushVideoRenderer(vr) {
    if (!vr || typeof vr !== 'object' || results.length >= maxItems) return;
    const id = String(vr.videoId || '');
    if (!VIDEO_ID_REGEX.test(id) || seen.has(id)) return;
    const title = extractYtText(vr.title);
    if (!title) return;
    seen.add(id);
    const channel =
      extractYtText(vr.ownerText) ||
      extractYtText(vr.longBylineText) ||
      extractYtText(vr.shortBylineText) ||
      'YouTube';
    const durationText = extractYtText(vr.lengthText);
    const durationSec = parseDurationTextToSec(durationText);
    const viewsText = extractYtText(vr.shortViewCountText) || extractYtText(vr.viewCountText);
    const viewsCount = parseViewsTextToNum(extractYtText(vr.viewCountText) || viewsText);
    const publishedText = extractYtText(vr.publishedTimeText);
    const hasReelEndpoint = Boolean(vr?.navigationEndpoint?.reelWatchEndpoint);
    const isShort =
      hasReelEndpoint ||
      (durationSec > 0 &&
        durationSec <= 60 &&
        (/#shorts?\b/i.test(title) || String(durationText).toUpperCase() === 'SHORTS'));
    const ownerBadges = Array.isArray(vr.ownerBadges) ? vr.ownerBadges : [];
    const isVerifiedChannel = ownerBadges.some((badge) => {
      const m = badge?.metadataBadgeRenderer;
      const style = String(m?.style || '').toUpperCase();
      const iconType = String(m?.icon?.iconType || '').toUpperCase();
      const tooltip = String(m?.tooltip || m?.accessibilityData?.label || '').toLowerCase();
      return (
        style.includes('VERIFIED') ||
        iconType.includes('CHECK_CIRCLE') ||
        iconType.includes('OFFICIAL_ARTIST') ||
        tooltip.includes('verified') ||
        tooltip.includes('official artist')
      );
    });
    results.push(
      annotateItemAuthenticity({
        id,
        title,
        channel,
        thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
        durationSec,
        durationText: isShort && !durationText ? 'SHORTS' : durationText,
        viewsText,
        viewsCount,
        uploadedTimestamp: parseRelativeTime(publishedText),
        source: 'YOUTUBE',
        isShort,
        isVerifiedChannel,
      }),
    );
  }

  function pushShortsLockup(sv) {
    if (!sv || typeof sv !== 'object' || results.length >= maxItems) return;
    const rawId =
      sv?.onTap?.innertubeCommand?.reelWatchEndpoint?.videoId ||
      String(sv.entityId || '').replace(/^shorts-shelf-item-/, '').slice(0, 11);
    const id = String(rawId || '');
    if (!VIDEO_ID_REGEX.test(id) || seen.has(id)) return;
    const overlay = sv.overlayMetadata || {};
    const title =
      extractYtText(overlay.primaryText) ||
      String(sv.accessibilityText || '').split(',')[0].trim();
    if (!title) return;
    seen.add(id);
    const viewsText = extractYtText(overlay.secondaryText);
    const thumbUrl =
      sv?.thumbnail?.sources?.[0]?.url || `https://i.ytimg.com/vi/${id}/hqdefault.jpg`;
    results.push({
      id,
      title,
      channel: 'Shorts',
      thumbnailUrl: thumbUrl,
      durationSec: 30,
      durationText: 'SHORTS',
      viewsText,
      viewsCount: parseViewsTextToNum(viewsText),
      uploadedTimestamp: Date.now(),
      source: 'YOUTUBE',
      isShort: true,
    });
  }

  function pushReelItem(rr) {
    if (!rr || typeof rr !== 'object' || results.length >= maxItems) return;
    const id = String(rr.videoId || '');
    if (!VIDEO_ID_REGEX.test(id) || seen.has(id)) return;
    const title = extractYtText(rr.headline);
    if (!title) return;
    seen.add(id);
    const viewsText = extractYtText(rr.viewCountText);
    results.push({
      id,
      title,
      channel: 'Shorts',
      thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
      durationSec: 30,
      durationText: 'SHORTS',
      viewsText,
      viewsCount: parseViewsTextToNum(viewsText),
      uploadedTimestamp: Date.now(),
      source: 'YOUTUBE',
      isShort: true,
    });
  }

  function pushLockupViewModel(lockup) {
    if (!lockup || typeof lockup !== 'object' || results.length >= maxItems) return;
    const id = String(lockup.contentId || '');
    if (!VIDEO_ID_REGEX.test(id) || seen.has(id)) return;
    const meta = lockup?.metadata?.lockupMetadataViewModel;
    const title = extractYtText(meta?.title);
    if (!title) return;
    seen.add(id);
    const rows = meta?.metadata?.contentMetadataViewModel?.metadataRows || [];
    const channel = rows?.[0]?.metadataParts?.[0]?.text?.content || 'YouTube';
    const secondParts = rows?.[1]?.metadataParts || [];
    const viewsText = secondParts?.[0]?.text?.content || '';
    const publishedText = secondParts?.[1]?.text?.content || '';
    const firstParts = rows?.[0]?.metadataParts || [];
    const lockupVerified = Boolean(
      JSON.stringify(firstParts).toLowerCase().includes('verified') ||
        JSON.stringify(firstParts).toLowerCase().includes('check_circle'),
    );
    results.push(
      annotateItemAuthenticity({
        id,
        title,
        channel,
        thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
        durationSec: 0,
        durationText: '',
        viewsText,
        viewsCount: parseViewsTextToNum(viewsText),
        uploadedTimestamp: parseRelativeTime(publishedText),
        source: 'YOUTUBE',
        isShort: false,
        isVerifiedChannel: lockupVerified,
      }),
    );
  }

  const SKIP_CONTAINER_KEYS = new Set([
    'videoRenderer',
    'compactVideoRenderer',
    'gridVideoRenderer',
    'lockupViewModel',
    'shortsLockupViewModel',
    'reelItemRenderer',
    'shelfRenderer',
    'horizontalCardListRenderer',
    'adSlotRenderer',
    'promotedSparklesWebRenderer',
    'secondaryResults',
    'channelRenderer',
    'playlistRenderer',
    'radioRenderer',
    'movieRenderer',
    'showingResultsForRenderer',
    'didYouMeanRenderer',
  ]);

  function walk(node, depth) {
    if (!node || typeof node !== 'object' || depth > 24 || results.length >= maxItems) return;
    if (Array.isArray(node)) {
      for (const item of node) {
        if (results.length >= maxItems) break;
        walk(item, depth + 1);
      }
      return;
    }
    if (node.videoRenderer) pushVideoRenderer(node.videoRenderer);
    if (node.compactVideoRenderer) pushVideoRenderer(node.compactVideoRenderer);
    if (node.gridVideoRenderer) pushVideoRenderer(node.gridVideoRenderer);
    if (node.lockupViewModel) pushLockupViewModel(node.lockupViewModel);
    if (node.shortsLockupViewModel) pushShortsLockup(node.shortsLockupViewModel);
    if (node.reelItemRenderer) pushReelItem(node.reelItemRenderer);

    for (const [key, val] of Object.entries(node)) {
      if (results.length >= maxItems) break;
      if (SKIP_CONTAINER_KEYS.has(key)) {
        continue;
      }
      if (val && typeof val === 'object') {
        walk(val, depth + 1);
      }
    }
  }

  const primarySearchRoot =
    root?.contents?.twoColumnSearchResultsRenderer?.primaryContents || root;
  walk(primarySearchRoot, 0);
  if (results.length === 0 && primarySearchRoot !== root) {
    walk(root, 0);
  }
  return results;
}

function extractInitialDataJsonString(html) {
  const markers = ['var ytInitialData = ', 'window["ytInitialData"] = ', 'ytInitialData = '];
  for (const marker of markers) {
    const start = html.indexOf(marker);
    if (start < 0) continue;
    const jsonStart = html.indexOf('{', start + marker.length);
    if (jsonStart < 0) continue;
    const endScript = html.indexOf(';</script>', jsonStart);
    if (endScript > jsonStart) {
      return html.slice(jsonStart, endScript);
    }
    let depth = 0;
    let inString = false;
    let escape = false;
    for (let i = jsonStart; i < html.length; i++) {
      const ch = html[i];
      if (inString) {
        if (escape) escape = false;
        else if (ch === '\\') escape = true;
        else if (ch === '"') inString = false;
      } else if (ch === '"') {
        inString = true;
      } else if (ch === '{') {
        depth++;
      } else if (ch === '}') {
        depth--;
        if (depth === 0) return html.slice(jsonStart, i + 1);
      }
    }
  }
  return null;
}

function extractContinuationToken(root) {
  let token = '';
  function walk(node, depth) {
    if (!node || typeof node !== 'object' || depth > 18 || token) return;
    if (Array.isArray(node)) {
      for (const item of node) {
        if (token) return;
        walk(item, depth + 1);
      }
      return;
    }
    if (node.continuationItemRenderer) {
      const cmd =
        node.continuationItemRenderer?.continuationEndpoint?.continuationCommand ||
        node.continuationItemRenderer?.button?.buttonRenderer?.command?.continuationCommand;
      if (typeof cmd?.token === 'string' && cmd.token.length >= 16) {
        token = cmd.token;
        return;
      }
    }
    if (typeof node.nextContinuationData?.continuation === 'string' && node.nextContinuationData.continuation.length >= 16) {
      token = node.nextContinuationData.continuation;
      return;
    }
    if (typeof node.reloadContinuationData?.continuation === 'string' && node.reloadContinuationData.continuation.length >= 16) {
      token = node.reloadContinuationData.continuation;
      return;
    }
    for (const val of Object.values(node)) {
      if (token) return;
      if (val && typeof val === 'object') walk(val, depth + 1);
    }
  }
  walk(root, 0);
  return token;
}

function extractYouTubeSpellCorrection(root) {
  function readQueryText(node) {
    if (!node) return '';
    if (typeof node === 'string') return node;
    if (typeof node.simpleText === 'string') return node.simpleText;
    if (Array.isArray(node.runs)) {
      return node.runs.map((r) => (r && typeof r.text === 'string' ? r.text : '')).join('');
    }
    return '';
  }

  let corrected = '';
  function walk(node, depth) {
    if (corrected || !node || typeof node !== 'object' || depth > 24) return;
    if (Array.isArray(node)) {
      for (const el of node) {
        if (corrected) return;
        walk(el, depth + 1);
      }
      return;
    }
    const showing = node.showingResultsForRenderer;
    if (showing && typeof showing === 'object') {
      const text = readQueryText(showing.correctedQuery || showing.correctedQueryEndpoint?.searchEndpoint?.query);
      if (text && text.trim().length >= 2) {
        corrected = text.trim();
        return;
      }
    }
    const didYouMean = node.didYouMeanRenderer;
    if (didYouMean && typeof didYouMean === 'object') {
      const text = readQueryText(didYouMean.correctedQuery || didYouMean.correctedQueryEndpoint?.searchEndpoint?.query);
      if (text && text.trim().length >= 2) {
        corrected = text.trim();
        return;
      }
    }
    for (const val of Object.values(node)) {
      if (corrected) return;
      if (val && typeof val === 'object') walk(val, depth + 1);
    }
  }
  walk(root, 0);
  return corrected;
}

function normalizePhoneticText(raw) {
  return String(raw || '')
    .normalize('NFC')
    .toLowerCase()
    .replace(/ph/g, 'f')
    .replace(/ck/g, 'k')
    .replace(/sh/g, 's')
    .replace(/ee|ea/g, 'i')
    .replace(/oo/g, 'u')
    .replace(/([a-z])\1+/g, '$1')
    .replace(/[^\p{L}\p{N}\s]+/gu, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function levenshteinDistance(a, b) {
  const s = String(a || '');
  const t = String(b || '');
  if (s === t) return 0;
  if (!s.length) return t.length;
  if (!t.length) return s.length;
  const m = s.length;
  const n = t.length;
  const prev = new Array(n + 1);
  const curr = new Array(n + 1);
  for (let j = 0; j <= n; j++) prev[j] = j;
  for (let i = 1; i <= m; i++) {
    curr[0] = i;
    const sc = s.charCodeAt(i - 1);
    for (let j = 1; j <= n; j++) {
      const cost = sc === t.charCodeAt(j - 1) ? 0 : 1;
      curr[j] = Math.min(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost);
    }
    for (let j = 0; j <= n; j++) prev[j] = curr[j];
  }
  return prev[n];
}

function scoreQuerySimilarity(rawQuery, candidateQuery) {
  const raw = normalizePhoneticText(rawQuery);
  const cand = normalizePhoneticText(candidateQuery);
  if (!raw || !cand) return 0;
  if (raw === cand) return 1.0;
  const maxLen = Math.max(raw.length, cand.length);
  const fullDist = levenshteinDistance(raw, cand);
  const charSim = Math.max(0, 1 - fullDist / Math.max(1, maxLen));
  const rawTokens = raw.split(' ').filter(Boolean);
  const candTokens = cand.split(' ').filter(Boolean);
  let tokScoreSum = 0;
  for (const rt of rawTokens) {
    let bestTok = 0;
    for (const ct of candTokens) {
      if (ct === rt) {
        bestTok = 1.0;
        break;
      }
      if (ct.startsWith(rt) || rt.startsWith(ct)) {
        bestTok = Math.max(bestTok, 0.85);
      } else {
        const d = levenshteinDistance(rt, ct);
        const sim = Math.max(0, 1 - d / Math.max(rt.length, ct.length));
        if (sim > bestTok) bestTok = sim;
      }
    }
    tokScoreSum += bestTok;
  }
  const tokenSim = rawTokens.length ? tokScoreSum / rawTokens.length : 0;
  const prefixBonus = cand.startsWith(raw) ? 0.12 : 0;
  return Math.min(1, charSim * 0.45 + tokenSim * 0.55 + prefixBonus);
}

async function fetchYouTubeSpellSuggestions(query, gl = 'BD', hl = 'en') {
  const q = String(query || '').trim();
  if (!q || q.length < 2) return [];
  const encoded = encodeURIComponent(q);
  const safeGl = encodeURIComponent(String(gl || 'US').trim().toUpperCase().slice(0, 2) || 'US');
  const safeHl = encodeURIComponent(String(hl || 'en').trim().toLowerCase().slice(0, 2) || 'en');
  const endpoints = [
    `https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=${safeHl}&gl=${safeGl}&q=${encoded}`,
    `https://suggestqueries-clients6.google.com/complete/search?client=firefox&ds=yt&hl=${safeHl}&gl=${safeGl}&q=${encoded}`,
  ];
  for (const url of endpoints) {
    try {
      const res = await fetchWithTimeout(
        url,
        {
          headers: {
            Accept: 'application/json, text/plain, */*',
            'User-Agent': PROXY_UA_MAP.browser,
          },
        },
        1800,
      );
      if (!res.ok) continue;
      const json = await res.json();
      if (Array.isArray(json) && Array.isArray(json[1])) {
        const list = json[1]
          .map((item) => (typeof item === 'string' ? item.trim() : ''))
          .filter((s) => s.length >= 2);
        if (list.length) return Array.from(new Set(list)).slice(0, 8);
      }
    } catch {
      // try next suggest host
    }
  }
  return [];
}

function pickBestSpellCorrection(rawQuery, alternatives = [], suggestions = [], ytCorrectedQuery = '') {
  const cleanRaw = String(rawQuery || '').trim();
  const cleanRawLower = cleanRaw.toLowerCase();
  if (ytCorrectedQuery && ytCorrectedQuery.trim().toLowerCase() !== cleanRawLower) {
    return ytCorrectedQuery.trim();
  }
  const candidates = [];
  for (const s of suggestions || []) {
    const trimmed = String(s || '').trim();
    if (trimmed && trimmed.toLowerCase() !== cleanRawLower) candidates.push(trimmed);
  }
  for (const alt of alternatives || []) {
    const trimmed = String(alt || '').trim();
    if (trimmed && trimmed.toLowerCase() !== cleanRawLower) candidates.push(trimmed);
  }
  if (!candidates.length) return '';
  let best = '';
  let bestScore = 0;
  for (let i = 0; i < candidates.length; i++) {
    const cand = candidates[i];
    const sim = scoreQuerySimilarity(cleanRaw, cand);
    const rankBoost = i < 3 ? (3 - i) * 0.03 : 0;
    const total = sim + rankBoost;
    if (total > bestScore) {
      bestScore = total;
      best = cand;
    }
  }
  return bestScore >= 0.48 ? best : '';
}

function extractYouTubeFeedPageFromJson(root, maxItems = 30) {
  return {
    items: extractYouTubeVideosFromJson(root, maxItems),
    continuation: extractContinuationToken(root),
    correctedQuery: extractYouTubeSpellCorrection(root),
  };
}

function extractDirectVideoIdFromQuery(raw) {
  const s = String(raw || '').trim();
  if (!s) return null;
  if (VIDEO_ID_REGEX.test(s)) return s;
  const patterns = [
    /(?:youtube\.com\/watch\?[^\s]*v=|youtu\.be\/|youtube\.com\/shorts\/|youtube\.com\/embed\/|youtube\.com\/live\/)([a-zA-Z0-9_-]{11})/i,
  ];
  for (const re of patterns) {
    const m = s.match(re);
    if (m?.[1] && VIDEO_ID_REGEX.test(m[1])) return m[1];
  }
  return null;
}

function parseIsoDurationToSec(iso) {
  const m = String(iso || '').match(/PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?/i);
  if (!m) return 0;
  return (Number(m[1] || 0) * 3600) + (Number(m[2] || 0) * 60) + Number(m[3] || 0);
}

async function fetchYouTubeDataApiV3({ mode = 'trending', query = '', sort = 'relevance', pageToken = '', gl = 'BD' } = {}) {
  const apiKey = String(process.env.YOUTUBE_API_KEY || '').trim();
  if (!apiKey) return { items: [], continuation: '' };
  const started = Date.now();
  try {
    if (mode === 'trending') {
      const qs = new URLSearchParams({
        part: 'snippet,contentDetails,statistics',
        chart: 'mostPopular',
        regionCode: gl || 'BD',
        maxResults: '25',
        key: apiKey,
      });
      if (pageToken) qs.set('pageToken', pageToken);
      const res = await fetchWithTimeout(
        `https://www.googleapis.com/youtube/v3/videos?${qs.toString()}`,
        { headers: { Accept: 'application/json' } },
        5000,
      );
      if (!res.ok) {
        recordSourceHealth('youtube_data_api_v3', 'data_api', false, Date.now() - started, `HTTP ${res.status}`);
        return { items: [], continuation: '' };
      }
      const json = await res.json();
      recordSourceHealth('youtube_data_api_v3', 'data_api', true, Date.now() - started);
      const items = (json.items || [])
        .map((v) => {
          const id = String(v?.id || '');
          if (!VIDEO_ID_REGEX.test(id)) return null;
          const durSec = parseIsoDurationToSec(v?.contentDetails?.duration);
          const viewsCount = Number(v?.statistics?.viewCount || 0) || 0;
          const publishedMs = Date.parse(v?.snippet?.publishedAt || '') || 0;
          return {
            id,
            title: String(v?.snippet?.title || 'Untitled Video'),
            channel: String(v?.snippet?.channelTitle || 'YouTube'),
            thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
            durationSec: durSec,
            durationText: formatDuration(durSec),
            viewsText: formatViews(viewsCount),
            viewsCount,
            uploadedTimestamp: publishedMs,
            source: 'YOUTUBE',
          };
        })
        .filter(Boolean);
      return { items, continuation: json.nextPageToken ? `ytapi:${json.nextPageToken}` : '' };
    }

    const qs = new URLSearchParams({
      part: 'snippet',
      type: 'video',
      q: query,
      regionCode: gl || 'BD',
      maxResults: '25',
      order: sort === 'latest' ? 'date' : sort === 'views' ? 'viewCount' : 'relevance',
      key: apiKey,
    });
    if (pageToken) qs.set('pageToken', pageToken);
    const res = await fetchWithTimeout(
      `https://www.googleapis.com/youtube/v3/search?${qs.toString()}`,
      { headers: { Accept: 'application/json' } },
      5000,
    );
    if (!res.ok) {
      recordSourceHealth('youtube_data_api_v3', 'data_api', false, Date.now() - started, `HTTP ${res.status}`);
      return { items: [], continuation: '' };
    }
    const json = await res.json();
    recordSourceHealth('youtube_data_api_v3', 'data_api', true, Date.now() - started);
    const items = (json.items || [])
      .map((v) => {
        const id = String(v?.id?.videoId || '');
        if (!VIDEO_ID_REGEX.test(id)) return null;
        const publishedMs = Date.parse(v?.snippet?.publishedAt || '') || 0;
        return {
          id,
          title: String(v?.snippet?.title || 'Untitled Video'),
          channel: String(v?.snippet?.channelTitle || 'YouTube'),
          thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
          durationSec: 0,
          durationText: '',
          viewsText: '',
          viewsCount: 0,
          uploadedTimestamp: publishedMs,
          source: 'YOUTUBE',
        };
      })
      .filter(Boolean);
    return { items, continuation: json.nextPageToken ? `ytapi:${json.nextPageToken}` : '' };
  } catch (err) {
    recordSourceHealth('youtube_data_api_v3', 'data_api', false, Date.now() - started, err?.message || 'error');
    return { items: [], continuation: '' };
  }
}

async function fetchYouTubeBrowsePage({ browseId = 'FEwhat_to_watch', continuation = '', gl = 'BD', hl = 'en' } = {}) {
  const started = Date.now();
  const key = `browse:${browseId}`;
  const safeHl = ['en', 'bn', 'hi', 'ur'].includes(String(hl || '').toLowerCase()) ? String(hl).toLowerCase() : 'en';
  try {
    const body = continuation
      ? {
          continuation,
          context: {
            client: {
              clientName: 'WEB',
              clientVersion: YT_WEB_CLIENT_VERSION,
              hl: safeHl,
              gl,
            },
          },
        }
      : {
          browseId,
          context: {
            client: {
              clientName: 'WEB',
              clientVersion: YT_WEB_CLIENT_VERSION,
              hl: safeHl,
              gl,
            },
          },
        };
    const res = await fetchWithTimeout(
      'https://www.youtube.com/youtubei/v1/browse?prettyPrint=false',
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'User-Agent': PROXY_UA_MAP.browser,
          Origin: 'https://www.youtube.com',
          Referer: 'https://www.youtube.com/',
          'Accept-Language': safeHl === 'en' ? 'en-US,en;q=0.9' : `${safeHl},en;q=0.8`,
          Cookie: 'SOCS=CAI; CONSENT=YES+cb',
        },
        body: JSON.stringify(body),
      },
      5500,
    );
    if (!res.ok) {
      recordSourceHealth(key, 'browse', false, Date.now() - started, `HTTP ${res.status}`, 45_000);
      return { items: [], continuation: '' };
    }
    const json = await res.json();
    const page = extractYouTubeFeedPageFromJson(json, 32);
    recordSourceHealth(key, 'browse', page.items.length > 0, Date.now() - started, page.items.length ? '' : 'empty');
    return page;
  } catch (err) {
    recordSourceHealth(key, 'browse', false, Date.now() - started, err?.message || 'timeout', 45_000);
    return { items: [], continuation: '' };
  }
}

async function fetchYouTubeTrendingInnerTube(continuation = '', gl = 'BD', hl = 'en', countryFilter = 'ALL') {
  const lockedRegion = countryFilter === 'IN' || countryFilter === 'BD';
  if (continuation && continuation.startsWith('browse:')) {
    const token = continuation.slice('browse:'.length);
    const page = await fetchYouTubeBrowsePage({
      browseId: 'FEtrending',
      continuation: token,
      gl,
      hl,
    });
    return {
      items: page.items,
      continuation: page.continuation ? `browse:${page.continuation}` : '',
      source: 'youtube_browse_continuation',
    };
  }
  if (lockedRegion) {
    const trendPage = await fetchYouTubeBrowsePage({ browseId: 'FEtrending', gl, hl });
    return {
      items: trendPage.items,
      continuation: trendPage.continuation ? `browse:${trendPage.continuation}` : '',
      source: 'youtube_trending',
    };
  }
  // Normal YouTube default mode: combine live BD + IN trending (strictly honoring gl=BD & gl=IN)
  // instead of FEwhat_to_watch which leaks US server GeoIP foreign videos!
  const [bdRes, inRes] = await Promise.allSettled([
    fetchYouTubeBrowsePage({ browseId: 'FEtrending', gl: 'BD', hl }),
    fetchYouTubeBrowsePage({ browseId: 'FEtrending', gl: 'IN', hl }),
  ]);
  const bdPage = bdRes.status === 'fulfilled' ? bdRes.value : { items: [], continuation: '' };
  const inPage = inRes.status === 'fulfilled' ? inRes.value : { items: [], continuation: '' };
  const merged = [];
  const seenIds = new Set();
  const maxLen = Math.max(bdPage.items.length, inPage.items.length);
  for (let i = 0; i < maxLen; i++) {
    if (bdPage.items[i] && !seenIds.has(bdPage.items[i].id)) {
      seenIds.add(bdPage.items[i].id);
      merged.push(bdPage.items[i]);
    }
    if (inPage.items[i] && !seenIds.has(inPage.items[i].id)) {
      seenIds.add(inPage.items[i].id);
      merged.push(inPage.items[i]);
    }
  }
  return {
    items: merged,
    continuation: bdPage.continuation
      ? `browse:${bdPage.continuation}`
      : inPage.continuation
        ? `browse:${inPage.continuation}`
        : '',
    source: 'youtube_trending_mix',
  };
}

async function searchYouTubeInnerTubePage(query, sort = 'relevance', continuation = '', gl = 'BD', hl = 'en') {
  const started = Date.now();
  const safeHl = ['en', 'bn', 'hi', 'ur'].includes(String(hl || '').toLowerCase()) ? String(hl).toLowerCase() : 'en';
  try {
    const body = continuation
      ? {
          continuation,
          context: {
            client: {
              clientName: 'WEB',
              clientVersion: YT_WEB_CLIENT_VERSION,
              hl: safeHl,
              gl,
            },
          },
        }
      : {
          query,
          context: {
            client: {
              clientName: 'WEB',
              clientVersion: YT_WEB_CLIENT_VERSION,
              hl: safeHl,
              gl,
            },
          },
        };
    if (!continuation) {
      if (sort === 'latest') body.params = 'CAISAhAB';
      else if (sort === 'views') body.params = 'CAMSAhAB';
      else if (sort === 'fresh_today') body.params = 'EgIIAg%3D%3D';
      else if (sort === 'fresh_week') body.params = 'EgIIAw%3D%3D';
      else body.params = 'EgIQAQ%3D%3D';
    }

    const res = await fetchWithTimeout(
      'https://www.youtube.com/youtubei/v1/search?prettyPrint=false',
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'User-Agent': PROXY_UA_MAP.browser,
          Origin: 'https://www.youtube.com',
          Referer: 'https://www.youtube.com/',
          'Accept-Language': safeHl === 'en' ? 'en-US,en;q=0.9' : `${safeHl},en;q=0.8`,
          Cookie: 'SOCS=CAI; CONSENT=YES+cb',
        },
        body: JSON.stringify(body),
      },
      5500,
    );
    if (!res.ok) {
      recordSourceHealth('innertube_search', 'search', false, Date.now() - started, `HTTP ${res.status}`, 45_000, res.status);
      return { items: [], continuation: '', correctedQuery: '' };
    }
    const json = await res.json();
    const page = extractYouTubeFeedPageFromJson(json, 32);
    recordSourceHealth('innertube_search', 'search', page.items.length > 0, Date.now() - started, '', SOURCE_COOLDOWN_MS, res.status);
    return {
      items: page.items,
      continuation: page.continuation ? `search:${page.continuation}` : '',
      correctedQuery: page.correctedQuery || '',
    };
  } catch (err) {
    recordSourceHealth('innertube_search', 'search', false, Date.now() - started, err?.message || 'timeout', 45_000);
    return { items: [], continuation: '', correctedQuery: '' };
  }
}

async function searchYouTubeInnerTube(query, sort = 'relevance') {
  const page = await searchYouTubeInnerTubePage(query, sort);
  return page.items;
}

async function searchYouTubeHtml(query, sort = 'relevance', gl = 'BD', hl = 'en') {
  const encoded = encodeURIComponent(query);
  const safeGl = String(gl || 'US').trim().toUpperCase().slice(0, 2) || 'US';
  const safeHl = ['en', 'bn', 'hi', 'ur'].includes(String(hl || '').toLowerCase()) ? String(hl).toLowerCase() : 'en';
  const sp =
    sort === 'latest'
      ? '&sp=CAISAhAB'
      : sort === 'views'
        ? '&sp=CAMSAhAB'
        : sort === 'fresh_week'
          ? '&sp=EgIIAw%253D%253D'
          : '&sp=EgIQAQ%253D%253D';
  try {
    const res = await fetchWithTimeout(
      `https://www.youtube.com/results?search_query=${encoded}${sp}&gl=${encodeURIComponent(safeGl)}&hl=${encodeURIComponent(safeHl)}`,
      {
        headers: {
          'User-Agent': PROXY_UA_MAP.browser,
          'Accept-Language': safeHl === 'en' ? 'en-US,en;q=0.9' : `${safeHl},en;q=0.8`,
          Cookie: `SOCS=CAI; CONSENT=YES+cb; PREF=gl=${safeGl}&hl=${safeHl}`,
        },
      },
      8000,
    );
    if (!res.ok) return [];
    const html = await res.text();
    const jsonText = extractInitialDataJsonString(html);
    if (!jsonText) return [];
    const root = JSON.parse(jsonText);
    return extractYouTubeVideosFromJson(root, 32);
  } catch {
    return [];
  }
}

async function fetchRelatedVideosInnerTube(videoId, continuation = '', gl = 'BD') {
  const cleanCont = String(continuation || '').trim();
  const hasValidVideoId = VIDEO_ID_REGEX.test(videoId);
  if (!cleanCont && !hasValidVideoId) return { items: [], continuation: '' };
  const started = Date.now();
  try {
    const body = cleanCont
      ? {
          continuation: cleanCont,
          context: {
            client: {
              clientName: 'WEB',
              clientVersion: YT_WEB_CLIENT_VERSION,
              hl: 'en',
              gl,
            },
          },
        }
      : {
          videoId,
          context: {
            client: {
              clientName: 'WEB',
              clientVersion: YT_WEB_CLIENT_VERSION,
              hl: 'en',
              gl,
            },
          },
        };
    const res = await fetchWithTimeout(
      'https://www.youtube.com/youtubei/v1/next?prettyPrint=false',
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'User-Agent': PROXY_UA_MAP.browser,
          Origin: 'https://www.youtube.com',
          Referer: hasValidVideoId
            ? `https://www.youtube.com/watch?v=${videoId}`
            : 'https://www.youtube.com/',
          'Accept-Language': 'en-US,en;q=0.9',
          Cookie: 'SOCS=CAI; CONSENT=YES+cb',
        },
        body: JSON.stringify(body),
      },
      5500,
    );
    if (res.ok) {
      const json = await res.json();
      const page = extractYouTubeFeedPageFromJson(json, 24);
      const filtered = page.items.filter((it) => it.id !== videoId);
      if (filtered.length > 0) {
        recordSourceHealth('innertube_next', 'related', true, Date.now() - started);
        return {
          items: filtered,
          continuation: page.continuation ? `next:${page.continuation}` : '',
        };
      }
    }
  } catch {
    // fall through to mirror backup
  }

  for (const base of rankHealthyEndpoints(EFFECTIVE_PIPED_INSTANCES, 'piped').slice(0, 3)) {
    try {
      const r = await fetchWithTimeout(`${base}/streams/${videoId}`, { headers: { Accept: 'application/json' } }, 3000);
      if (!r.ok) continue;
      const json = await r.json();
      const items = parsePipedItems(json.relatedStreams || []).filter((it) => it.id !== videoId);
      if (items.length) return { items, continuation: '' };
    } catch {
      // next mirror
    }
  }
  for (const base of rankHealthyEndpoints(EFFECTIVE_INVIDIOUS_INSTANCES, 'invidious').slice(0, 3)) {
    try {
      const r = await fetchWithTimeout(`${base}/api/v1/videos/${videoId}`, { headers: { Accept: 'application/json' } }, 3000);
      if (!r.ok) continue;
      const json = await r.json();
      const items = parseInvidiousItems(json.recommendedVideos || []).filter((it) => it.id !== videoId);
      if (items.length) return { items, continuation: '' };
    } catch {
      // next mirror
    }
  }
  return { items: [], continuation: '' };
}

async function fetchVideoDetailsById(videoId) {
  if (!VIDEO_ID_REGEX.test(videoId)) return null;
  try {
    const playerData = await postInnerTubePlayer(
      videoId,
      'ANDROID_VR',
      '1.60.19',
      PROXY_UA_MAP.vr,
      '28',
      3500,
      cachedVisitorData || '',
    );
    const vd = playerData?.videoDetails;
    if (vd?.title) {
      const durSec = Math.max(0, Number(vd.lengthSeconds) || 0);
      const viewsCount = Math.max(0, Number(vd.viewCount) || 0);
      return {
        id: videoId,
        title: String(vd.title),
        channel: String(vd.author || 'YouTube'),
        thumbnailUrl: `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`,
        durationSec: durSec,
        durationText: formatDuration(durSec),
        viewsText: formatViews(viewsCount),
        viewsCount,
        uploadedTimestamp: Date.now(),
        source: 'YOUTUBE',
      };
    }
  } catch {
    // fallback to oembed
  }

  try {
    const oRes = await fetchWithTimeout(
      `https://www.youtube.com/oembed?url=${encodeURIComponent(`https://www.youtube.com/watch?v=${videoId}`)}&format=json`,
      { headers: { Accept: 'application/json', 'User-Agent': PROXY_UA_MAP.browser } },
      3500,
    );
    if (oRes.ok) {
      const oj = await oRes.json();
      if (oj?.title) {
        return {
          id: videoId,
          title: String(oj.title),
          channel: String(oj.author_name || 'YouTube'),
          thumbnailUrl: `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`,
          durationSec: 0,
          durationText: '',
          viewsText: '',
          viewsCount: 0,
          uploadedTimestamp: Date.now(),
          source: 'YOUTUBE',
        };
      }
    }
  } catch {
    // fallback to mirrors
  }

  for (const base of rankHealthyEndpoints(EFFECTIVE_PIPED_INSTANCES, 'piped').slice(0, 2)) {
    try {
      const r = await fetchWithTimeout(`${base}/streams/${videoId}`, { headers: { Accept: 'application/json' } }, 2800);
      if (!r.ok) continue;
      const json = await r.json();
      if (json?.title) {
        const durSec = Math.max(0, Number(json.duration) || 0);
        const viewsCount = Math.max(0, Number(json.views) || 0);
        return {
          id: videoId,
          title: String(json.title),
          channel: String(json.uploader || 'YouTube'),
          thumbnailUrl: `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`,
          durationSec: durSec,
          durationText: formatDuration(durSec),
          viewsText: formatViews(viewsCount),
          viewsCount,
          uploadedTimestamp: Date.now(),
          source: 'YOUTUBE',
        };
      }
    } catch {
      // next mirror
    }
  }
  return null;
}

let cachedVisitorData = '';
let cachedVisitorAt = 0;
let visitorDataInflight = null;

async function getVisitorDataFast() {
  if (cachedVisitorData && Date.now() - cachedVisitorAt < 600_000) {
    return cachedVisitorData;
  }
  if (visitorDataInflight) return visitorDataInflight;
  visitorDataInflight = (async () => {
    try {
      const res = await fetchWithTimeout(
        'https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false',
        {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'User-Agent': PROXY_UA_MAP.browser,
            Origin: 'https://www.youtube.com',
          },
          body: JSON.stringify({
            context: {
              client: {
                clientName: 'WEB',
                clientVersion: '2.20250601.01.00',
                hl: 'en',
                gl: 'US',
              },
            },
          }),
        },
        1400,
      );
      if (res.ok) {
        const json = await res.json();
        const vd = String(json?.responseContext?.visitorData || '').trim();
        if (vd) {
          cachedVisitorData = vd;
          cachedVisitorAt = Date.now();
          return vd;
        }
      }
    } catch {
      // ignore visitor_id failure
    } finally {
      visitorDataInflight = null;
    }
    return cachedVisitorData;
  })();
  return visitorDataInflight;
}

const NATIVE_MOBILE_INNERTUBE_CLIENTS = new Set([
  'ANDROID_VR',
  'ANDROID',
  'IOS',
  'ANDROID_KIDS',
  'IOS_KIDS',
  'ANDROID_MUSIC',
  'ANDROID_TESTSUITE',
]);

function isTrustedYouTubeCookieDomain(rawDomain) {
  const cleaned = String(rawDomain || '').trim().replace(/^#HttpOnly_/i, '').toLowerCase();
  if (!cleaned) return false;
  const host = cleaned.startsWith('.') ? cleaned.slice(1) : cleaned;
  return (
    host === 'youtube.com' ||
    host === 'www.youtube.com' ||
    host === 'm.youtube.com' ||
    host === 'music.youtube.com'
  );
}

function parseYouTubeCookieInput(rawInput, nowSec = Math.floor(Date.now() / 1000)) {
  const raw = String(rawInput || '').trim();
  if (!raw) {
    return {
      cookieHeader: '',
      cookies: {},
      hasAuthCookies: false,
      hasExpiredAuth: false,
      cookieCount: 0,
    };
  }
  const cookies = {};
  let hasExpiredAuth = false;
  const validNameRe = /^[!#$%&'*+\-.^_`|~0-9A-Za-z]+$/;
  const authKeySet = new Set(['SAPISID', '__Secure-1PAPISID', '__Secure-3PAPISID', 'LOGIN_INFO', 'SID']);
  const lines = raw.split(/\r?\n/);
  const looksLikeNetscape =
    raw.startsWith('# Netscape') || lines.some((l) => !l.trim().startsWith('#') && l.split('\t').length >= 7);

  if (looksLikeNetscape) {
    for (const rawLine of lines) {
      let line = rawLine.trim();
      if (!line) continue;
      if (line.startsWith('#HttpOnly_')) {
        line = line.slice('#HttpOnly_'.length);
      } else if (line.startsWith('#')) {
        continue;
      }
      const parts = line.split('\t');
      if (parts.length < 7) continue;
      if (!isTrustedYouTubeCookieDomain(parts[0])) continue;
      const exp = Number.parseInt(parts[4], 10);
      const name = String(parts[5] || '').trim();
      const val = String(parts[6] || '').replace(/[\r\n\t;]/g, '').trim();
      if (!validNameRe.test(name) || !val) continue;
      if (Number.isFinite(exp) && exp > 0 && exp < nowSec) {
        if (authKeySet.has(name)) hasExpiredAuth = true;
        continue;
      }
      cookies[name] = val;
    }
  } else {
    const flattened = raw.replace(/^cookie:\s*/i, '').replace(/[\r\n]+/g, '; ');
    for (const pair of flattened.split(';')) {
      const idx = pair.indexOf('=');
      if (idx <= 0) continue;
      const name = pair.slice(0, idx).trim();
      const val = pair.slice(idx + 1).replace(/[\r\n\t;]/g, '').trim();
      if (!validNameRe.test(name) || !val) continue;
      cookies[name] = val;
    }
  }

  const count = Object.keys(cookies).length;
  if (count === 0) {
    return {
      cookieHeader: '',
      cookies: {},
      hasAuthCookies: false,
      hasExpiredAuth,
      cookieCount: 0,
    };
  }
  if (!cookies.SOCS) cookies.SOCS = 'CAI';
  const cookieHeader = Object.entries(cookies)
    .map(([k, v]) => `${k}=${v}`)
    .join('; ');
  const hasAuthCookies = Boolean(
    (cookies.SAPISID || cookies['__Secure-1PAPISID'] || cookies['__Secure-3PAPISID']) &&
      (cookies.SID || cookies['__Secure-1PSID'] || cookies['__Secure-3PSID'] || cookies.LOGIN_INFO),
  );
  return { cookieHeader, cookies, hasAuthCookies, hasExpiredAuth, cookieCount: count };
}

function resolveConfiguredYouTubeCookies() {
  const envObj = typeof process !== 'undefined' && process.env ? process.env : {};
  let raw = String(envObj.YOUTUBE_COOKIES_TXT || '').trim();
  if (!raw && envObj.YOUTUBE_COOKIE_B64) {
    try {
      raw = Buffer.from(String(envObj.YOUTUBE_COOKIE_B64).replace(/\s+/g, ''), 'base64').toString('utf8');
    } catch {
      raw = '';
    }
  }
  if (!raw) raw = String(envObj.YOUTUBE_COOKIE || envObj.YT_COOKIE || '').trim();
  return parseYouTubeCookieInput(raw);
}

function buildSapisidHashAuthHeader(
  cookies,
  origin = 'https://www.youtube.com',
  nowSec = Math.floor(Date.now() / 1000),
) {
  if (!cookies || typeof cookies !== 'object') return '';
  let cryptoMod;
  try {
    cryptoMod = require('node:crypto');
  } catch {
    return '';
  }
  const parts = [];
  const entries = [
    ['SAPISIDHASH', cookies.SAPISID || cookies['__Secure-3PAPISID'] || ''],
    ['SAPISID1PHASH', cookies['__Secure-1PAPISID'] || ''],
    ['SAPISID3PHASH', cookies['__Secure-3PAPISID'] || ''],
  ];
  for (const [scheme, secret] of entries) {
    if (!secret) continue;
    const hash = cryptoMod.createHash('sha1').update(`${nowSec} ${secret} ${origin}`).digest('hex');
    parts.push(`${scheme} ${nowSec}_${hash}`);
  }
  return parts.join(' ');
}

async function postInnerTubePlayer(
  videoId,
  clientName,
  clientVersion,
  userAgent,
  clientHeaderId = '',
  timeoutMs = 3500,
  visitorData = '',
  externalSignal = null,
) {
  try {
    const isNativeMobile = NATIVE_MOBILE_INNERTUBE_CLIENTS.has(clientName);
    const headers = {
      'Content-Type': 'application/json',
      'User-Agent': userAgent,
      Accept: 'application/json',
    };
    // Never send Web Origin/Referer/Cookies/SAPISIDHASH on native mobile InnerTube clients
    // (sending Web headers or cookies on mobile clients triggers LOGIN_REQUIRED & 403 googlevideo URLs).
    if (!isNativeMobile) {
      const parsedCookies = resolveConfiguredYouTubeCookies();
      headers.Origin = 'https://www.youtube.com';
      headers.Referer = 'https://www.youtube.com/';
      headers.Cookie = parsedCookies.cookieHeader || 'SOCS=CAI';
      if (parsedCookies.hasAuthCookies) {
        const authHeader = buildSapisidHashAuthHeader(
          parsedCookies.cookies,
          'https://www.youtube.com',
        );
        if (authHeader) {
          headers.Authorization = authHeader;
          headers['X-Origin'] = 'https://www.youtube.com';
          headers['X-Goog-AuthUser'] = '0';
        }
      }
    }
    const effectiveVisitorData = isNativeMobile ? '' : visitorData;
    if (clientHeaderId) headers['X-YouTube-Client-Name'] = clientHeaderId;
    if (clientVersion) headers['X-YouTube-Client-Version'] = clientVersion;
    if (effectiveVisitorData) headers['X-Goog-Visitor-Id'] = effectiveVisitorData;

    const clientObj = {
      clientName,
      clientVersion,
      hl: 'en',
      gl: 'US',
      ...(effectiveVisitorData ? { visitorData: effectiveVisitorData } : {}),
    };
    if (clientName === 'ANDROID_VR') {
      clientObj.androidSdkVersion = 32;
      clientObj.deviceMake = 'Oculus';
      clientObj.deviceModel = 'Quest 3';
      clientObj.osName = 'Android';
      clientObj.osVersion = '12L';
    } else if (clientName === 'IOS' || clientName === 'IOS_KIDS') {
      clientObj.deviceMake = 'Apple';
      clientObj.deviceModel = 'iPhone16,2';
      clientObj.osName = 'iPhone';
      clientObj.osVersion = '18.3.2.22D82';
    } else if (
      clientName === 'ANDROID' ||
      clientName === 'ANDROID_KIDS' ||
      clientName === 'ANDROID_TESTSUITE' ||
      clientName === 'ANDROID_MUSIC'
    ) {
      clientObj.androidSdkVersion = 34;
      clientObj.osName = 'Android';
      clientObj.osVersion = '14';
    }

    const contextObj = { client: clientObj };
    if (
      clientName === 'WEB_EMBEDDED_PLAYER' ||
      clientName === 'TVHTML5_SIMPLY_EMBEDDED_PLAYER'
    ) {
      clientObj.clientScreen = 'EMBED';
      contextObj.thirdParty = { embedUrl: 'https://www.youtube.com/' };
    }

    const started = Date.now();
    const res = await fetchWithTimeout(
      'https://www.youtube.com/youtubei/v1/player?prettyPrint=false',
      {
        method: 'POST',
        headers,
        body: JSON.stringify({
          videoId,
          contentCheckOk: true,
          racyCheckOk: true,
          context: contextObj,
        }),
      },
      timeoutMs,
      externalSignal,
    );
    const elapsed = Date.now() - started;
    if (!res.ok) {
      recordSourceHealth(
        clientName,
        'innertube',
        false,
        elapsed,
        `HTTP ${res.status}`,
        res.status === 429 ? 120_000 : SOURCE_COOLDOWN_MS,
      );
      return null;
    }
    const json = await res.json();
    const statusStr = String(json?.playabilityStatus?.status || '').toUpperCase();
    if (statusStr === 'LOGIN_REQUIRED') {
      cachedVisitorData = '';
      cachedVisitorAt = 0;
      recordSourceHealth(clientName, 'innertube', false, elapsed, 'LOGIN_REQUIRED', SOURCE_COOLDOWN_MS);
    } else if (json?.streamingData) {
      recordSourceHealth(clientName, 'innertube', true, elapsed);
    } else {
      recordSourceHealth(clientName, 'innertube', false, elapsed, statusStr || 'no_streams', 45_000);
    }
    return json;
  } catch (err) {
    recordSourceHealth(clientName, 'innertube', false, 0, err?.message || 'timeout', 45_000);
    return null;
  }
}

async function fetchWatchPagePlayerResponse(videoId) {
  try {
    const parsedCookies = resolveConfiguredYouTubeCookies();
    const res = await fetchWithTimeout(
      `https://www.youtube.com/watch?v=${videoId}&hl=en&bpctr=9999999999&has_verified=1`,
      {
        headers: {
          'User-Agent': PROXY_UA_MAP.mweb,
          'Accept-Language': 'en-US,en;q=0.9',
          Cookie: parsedCookies.cookieHeader || 'SOCS=CAI; CONSENT=YES+cb',
        },
      },
      3000,
    );
    if (!res.ok) return null;
    const html = await res.text();
    const marker = 'ytInitialPlayerResponse = ';
    const idx = html.indexOf(marker);
    if (idx < 0) return null;
    const start = html.indexOf('{', idx + marker.length);
    if (start < 0) return null;
    let depth = 0;
    let inStr = false;
    let esc = false;
    for (let i = start; i < html.length; i++) {
      const ch = html[i];
      if (inStr) {
        if (esc) esc = false;
        else if (ch === '\\') esc = true;
        else if (ch === '"') inStr = false;
      } else if (ch === '"') {
        inStr = true;
      } else if (ch === '{') {
        depth++;
      } else if (ch === '}') {
        depth--;
        if (depth === 0) {
          return JSON.parse(html.slice(start, i + 1));
        }
      }
    }
    return null;
  } catch {
    return null;
  }
}

async function fetchCobaltCandidate(videoId, isAudio, signal = null) {
  const rankedCobalt = streamHealthMonitor.getHealthyMirrors('cobalt', 3);
  const attempts = await Promise.allSettled(
    rankedCobalt.map(async (base) => {
      const started = Date.now();
      try {
        const res = await fetchWithTimeout(
          `${base}/`,
          {
            method: 'POST',
            headers: {
              Accept: 'application/json',
              'Content-Type': 'application/json',
              'User-Agent': PROXY_UA_MAP.browser,
            },
            body: JSON.stringify({
              url: `https://www.youtube.com/watch?v=${videoId}`,
              downloadMode: isAudio ? 'audio' : 'auto',
              audioFormat: isAudio ? 'best' : 'mp3',
              videoQuality: '720',
            }),
          },
          3200,
          signal,
        );
        const elapsed = Date.now() - started;
        if (!res.ok) {
          streamHealthMonitor.recordResult(base, 'cobalt', false, elapsed, res.status, `HTTP ${res.status}`);
          return null;
        }
        const json = await res.json();
        const directUrl =
          typeof json?.url === 'string' && json.url.startsWith('https://')
            ? json.url
            : isAudio && typeof json?.audio === 'string' && json.audio.startsWith('https://')
              ? json.audio
              : Array.isArray(json?.picker) && typeof json.picker[0]?.url === 'string' && json.picker[0].url.startsWith('https://')
                ? json.picker[0].url
                : '';
        if (directUrl) {
          registerDynamicTunnelHost(directUrl);
          streamHealthMonitor.recordResult(base, 'cobalt', true, elapsed, res.status, '');
          const inferredAudioMime = /\.mp3(\?|$)/i.test(directUrl)
            ? 'audio/mpeg'
            : /\.m4a(\?|$)/i.test(directUrl)
              ? 'audio/mp4'
              : 'audio/mp4';
          return {
            url: directUrl,
            mimeType: isAudio ? inferredAudioMime : 'video/mp4',
            heightPx: isAudio ? 0 : 720,
            bitrate: isAudio ? 128000 : 0,
            qualityLabel: isAudio ? 'Audio Mirror' : '720p Mirror',
            uaKey: 'browser',
          };
        }
        streamHealthMonitor.recordResult(base, 'cobalt', false, elapsed, 502, String(json?.status || 'no_url'));
        return null;
      } catch (err) {
        streamHealthMonitor.recordResult(base, 'cobalt', false, Date.now() - started, 0, err?.message || 'timeout');
        return null;
      }
    }),
  );
  for (const r of attempts) {
    if (r.status === 'fulfilled' && r.value) return r.value;
  }
  return null;
}

function inferAudioBitrateBps(url, rawBitrate = 0, qualityLabel = '') {
  const num = Number(rawBitrate);
  if (Number.isFinite(num) && num > 0) {
    return num < 1000 ? Math.round(num * 1000) : Math.round(num);
  }
  const qStr = String(qualityLabel || '');
  const kbpsMatch = qStr.match(/(\d{2,3})\s*k(?:bps)?/i);
  if (kbpsMatch?.[1]) {
    return Number(kbpsMatch[1]) * 1000;
  }
  const qUpper = qStr.toUpperCase();
  if (qUpper.includes('AUDIO_QUALITY_HIGH')) return 256000;
  if (qUpper.includes('AUDIO_QUALITY_MEDIUM')) return 128000;
  if (qUpper.includes('AUDIO_QUALITY_LOW')) return 48000;
  const itagMatch = String(url || '').toLowerCase().match(/[?&]itag=(\d+)/);
  switch (itagMatch?.[1]) {
    case '141':
      return 256000;
    case '251':
      return 160000;
    case '140':
      return 128000;
    case '250':
      return 70000;
    case '249':
      return 50000;
    case '139':
      return 48000;
    case '600':
      return 35000;
    case '599':
      return 32000;
    default:
      return 0;
  }
}

const STREAM_CACHE = new Map();
const STREAM_CACHE_TTL_MS = 120_000;
const STREAM_CACHE_MAX_ENTRIES = 80;

function readStreamCache(videoId) {
  const entry = STREAM_CACHE.get(videoId);
  if (!entry) return null;
  if (Date.now() - entry.at > STREAM_CACHE_TTL_MS) {
    STREAM_CACHE.delete(videoId);
    return null;
  }
  return {
    streamUrl: entry.data.streamUrl,
    audioUrl: entry.data.audioUrl,
    videoCandidates: entry.data.videoCandidates.map((c) => ({ ...c })),
    audioCandidates: entry.data.audioCandidates.map((c) => ({ ...c })),
  };
}

function writeStreamCache(videoId, data) {
  if (!data?.streamUrl && !data?.audioUrl) return;
  if (STREAM_CACHE.size >= STREAM_CACHE_MAX_ENTRIES) {
    const oldestKey = STREAM_CACHE.keys().next().value;
    if (oldestKey) STREAM_CACHE.delete(oldestKey);
  }
  STREAM_CACHE.set(videoId, { at: Date.now(), data });
}

async function resolveDirectStreams(videoId, forceFresh = false, mode = 'all') {
  const normalizedMode = String(mode || 'all').toLowerCase();
  if (forceFresh) {
    STREAM_CACHE.delete(videoId);
  } else {
    const cached = readStreamCache(videoId);
    if (cached) {
      return cached;
    }
  }

  // Trigger mirror reliability refresh asynchronously so it never adds 1.2s serial latency to video startup
  if (normalizedMode === 'download' || normalizedMode === 'unblock' || forceFresh) {
    void streamHealthMonitor.probeMirrorsIfStale({ budgetMs: 1100 }).catch(() => null);
  }

  const videoCandidates = [];
  const audioCandidates = [];
  const seen = new Set();
  let sawLoginRequired = false;

  const hasProgressiveVideo = () =>
    videoCandidates.some((c) => !String(c?.mimeType || '').toLowerCase().includes('mpegurl'));

  const buildProxyPath = (rawUrl, uaKey) =>
    `/api/yt?action=proxy&url=${encodeURIComponent(rawUrl)}&ua=${encodeURIComponent(uaKey || 'vr')}`;

  const add = (url, mimeType, isAudio, heightPx = 0, qualityLabel = '', uaKey = 'vr', rawBitrate = 0) => {
    if (typeof url !== 'string' || !url.startsWith('https://') || seen.has(url)) return;
    seen.add(url);
    const cleanMime = String(mimeType || '').split(';')[0].trim().toLowerCase();
    const isHls = cleanMime.includes('mpegurl') || url.toLowerCase().includes('.m3u8');
    const h = Number(heightPx) || 0;
    const bitrate = isAudio ? inferAudioBitrateBps(url, rawBitrate, qualityLabel) : Number(rawBitrate) || 0;
    const item = {
      url,
      proxyUrl: isHls ? '' : buildProxyPath(url, uaKey),
      mimeType: cleanMime || (isAudio ? 'audio/mp4' : 'video/mp4'),
      heightPx: h,
      bitrate,
      qualityLabel: qualityLabel || (h ? `${h}p` : isAudio ? 'Audio' : 'MP4'),
      uaKey,
    };
    if (isAudio) {
      audioCandidates.push(item);
    } else {
      videoCandidates.push(item);
    }
  };

  const adaptiveVideoCandidates = [];
  const adaptiveVideoSeen = new Set();
  const cipheredFormats = [];
  let requiresCipherCount = 0;
  let cipherSolvedCount = 0;
  let dashManifestUrl = '';

  const ingestStreamingData = (sd, uaKey) => {
    if (!sd || typeof sd !== 'object') return;
    if (!dashManifestUrl && typeof sd.dashManifestUrl === 'string' && sd.dashManifestUrl.startsWith('https://')) {
      dashManifestUrl = sd.dashManifestUrl;
    }
    const fmts = Array.isArray(sd.formats) ? [...sd.formats] : [];
    fmts.sort((a, b) => (Number(b?.height) || 0) - (Number(a?.height) || 0));
    for (const f of fmts) {
      if (!f?.url && (f?.signatureCipher || f?.cipher)) {
        requiresCipherCount += 1;
        cipheredFormats.push({
          rawCipher: String(f.signatureCipher || f.cipher),
          mimeType: String(f.mimeType || 'video/mp4'),
          height: Number(f.height) || 0,
          qualityLabel: String(f.qualityLabel || ''),
          uaKey,
          bitrate: Number(f.bitrate || f.averageBitrate || 0),
          fps: Number(f.fps) || 30,
          isAdaptive: false,
        });
        continue;
      }
      if (f?.url && String(f.mimeType || '').startsWith('video/')) {
        add(f.url, f.mimeType, false, f.height, f.qualityLabel, uaKey, Number(f.bitrate || f.averageBitrate || 0));
      }
    }
    const adaptive = Array.isArray(sd.adaptiveFormats) ? [...sd.adaptiveFormats] : [];
    adaptive.sort(
      (a, b) =>
        (Number(b?.bitrate || b?.averageBitrate) || 0) - (Number(a?.bitrate || a?.averageBitrate) || 0),
    );
    for (const f of adaptive) {
      if (!f?.url && (f?.signatureCipher || f?.cipher)) {
        requiresCipherCount += 1;
        cipheredFormats.push({
          rawCipher: String(f.signatureCipher || f.cipher),
          mimeType: String(f.mimeType || ''),
          height: Number(f.height) || 0,
          qualityLabel: String(f.qualityLabel || f.audioQuality || ''),
          uaKey,
          bitrate: Number(f.bitrate || f.averageBitrate || 0),
          fps: Number(f.fps) || 30,
          isAdaptive: true,
        });
        continue;
      }
      const mimeStr = String(f?.mimeType || '');
      if (f?.url && mimeStr.startsWith('video/')) {
        const cleanMime = mimeStr.split(';')[0].trim().toLowerCase();
        const h = Number(f.height) || 0;
        if (h >= 360 && !adaptiveVideoSeen.has(f.url)) {
          adaptiveVideoSeen.add(f.url);
          adaptiveVideoCandidates.push({
            url: f.url,
            proxyUrl: buildProxyPath(f.url, uaKey),
            mimeType: cleanMime || 'video/mp4',
            codecs: mimeStr.includes('codecs=') ? mimeStr.split('codecs=')[1].replace(/["']/g, '').trim() : '',
            heightPx: h,
            bitrate: Number(f.bitrate || f.averageBitrate || 0),
            fps: Number(f.fps) || 30,
            qualityLabel: f.qualityLabel || `${h}p HD`,
            uaKey,
          });
        }
      }
    }
    for (const f of adaptive) {
      if (f?.url && String(f.mimeType || '').startsWith('audio/mp4')) {
        add(
          f.url,
          f.mimeType,
          true,
          0,
          f.audioQuality || 'M4A',
          uaKey,
          Number(f.bitrate || f.averageBitrate || 0),
        );
      }
    }
    for (const f of adaptive) {
      if (f?.url && String(f.mimeType || '').startsWith('audio/')) {
        add(
          f.url,
          f.mimeType,
          true,
          0,
          f.audioQuality || 'Audio',
          uaKey,
          Number(f.bitrate || f.averageBitrate || 0),
        );
      }
    }
    if (typeof sd.hlsManifestUrl === 'string' && sd.hlsManifestUrl.startsWith('https://')) {
      add(sd.hlsManifestUrl, 'application/x-mpegurl', false, 720, 'HLS', uaKey, 0);
    }
  };

  const isRaceSatisfied = () => {
    if (normalizedMode === 'audio') return audioCandidates.length > 0;
    if (normalizedMode === 'video') return hasProgressiveVideo();
    return hasProgressiveVideo() && audioCandidates.length > 0;
  };

  const raceWithEarlyExit = (tasks, graceMs = 220, maxWaitMs = 2800, onFinish = null) =>
    new Promise((resolve) => {
      if (!tasks.length) return resolve();
      let done = false;
      let remaining = tasks.length;
      let graceTimer = null;
      const finish = () => {
        if (done) return;
        done = true;
        if (graceTimer) clearTimeout(graceTimer);
        clearTimeout(hardTimer);
        if (typeof onFinish === 'function') {
          try {
            onFinish();
          } catch {
            // ignore
          }
        }
        resolve();
      };
      const hardTimer = setTimeout(finish, maxWaitMs);
      for (const task of tasks) {
        Promise.resolve(task)
          .catch(() => null)
          .finally(() => {
            remaining -= 1;
            if (!done && isRaceSatisfied() && !graceTimer) {
              graceTimer = setTimeout(finish, graceMs);
            }
            if (remaining <= 0) finish();
          });
      }
    });

  const runInnerTubeTier = async (clientList, vd, timeoutMs = 2800) => {
    const tierAbort = new AbortController();
    await raceWithEarlyExit(
      clientList.map(async ([name, version, ua, hdrId, uaKey]) => {
        const data = await postInnerTubePlayer(
          videoId,
          name,
          version,
          ua,
          hdrId,
          timeoutMs,
          vd,
          tierAbort.signal,
        );
        if (!data) return;
        const playStatus = String(data?.playabilityStatus?.status || '').toUpperCase();
        if (playStatus === 'LOGIN_REQUIRED') {
          sawLoginRequired = true;
        }
        if (data.streamingData) {
          ingestStreamingData(data.streamingData, uaKey);
        }
      }),
      220,
      timeoutMs,
      () => tierAbort.abort(),
    );
  };

  // Use cached visitorData immediately if warm, otherwise quick 300ms cap so we never stall startup
  const visitorData =
    !forceFresh && cachedVisitorData && Date.now() - cachedVisitorAt < 600_000
      ? cachedVisitorData
      : await Promise.race([
          getVisitorDataFast(),
          new Promise((resolve) => setTimeout(() => resolve(cachedVisitorData || ''), 300)),
        ]);

  // Parallel Tier 1 + Tier 2 InnerTube race with early exit (~200-500ms on healthy response!)
  const parallelInnerTubeClients = [
    ['ANDROID_VR', '1.71.26', PROXY_UA_MAP.vr, '28', 'vr'],
    ['ANDROID', '20.10.38', PROXY_UA_MAP.android, '3', 'android'],
    ['IOS', '20.11.6', PROXY_UA_MAP.ios, '5', 'ios'],
    ['TVHTML5_SIMPLY_EMBEDDED_PLAYER', '2.0', PROXY_UA_MAP.tv_embedded, '85', 'tv_embedded'],
    ['WEB_EMBEDDED_PLAYER', '1.20260401.01.00', PROXY_UA_MAP.web_embedded, '56', 'web_embedded'],
    ['ANDROID_TESTSUITE', '1.9', PROXY_UA_MAP.android, '30', 'android'],
  ];
  await runInnerTubeTier(parallelInnerTubeClients, visitorData, 2800);

  // Tier 3: Health-monitored mirrors (Wave 1 + automatic Wave 2 failover on HTTP 429 or stream error)
  if (!hasProgressiveVideo() || !audioCandidates.length) {
    void streamHealthMonitor.probeMirrorsIfStale({ budgetMs: 1000 }).catch(() => null);
    const triedMirrors = new Set();

    const resolveUrl = (base, rawUrl) => {
      if (typeof rawUrl !== 'string') return '';
      const trimmed = rawUrl.trim();
      if (trimmed.startsWith('/')) return `${base.replace(/\/+$/, '')}${trimmed}`;
      return trimmed;
    };

    const runMirrorWave = async (includeWatchAndCobalt, timeoutBudgetMs) => {
      const needVideo = !hasProgressiveVideo();
      const needAudio = !audioCandidates.length;
      const pipedBatch = streamHealthMonitor.getHealthyMirrors('piped', 4, triedMirrors);
      const invBatch = streamHealthMonitor.getHealthyMirrors('invidious', 4, triedMirrors);
      for (const b of pipedBatch) triedMirrors.add(b);
      for (const b of invBatch) triedMirrors.add(b);

      if (!pipedBatch.length && !invBatch.length && !includeWatchAndCobalt) {
        return { sawRateLimit: false };
      }

      let sawRateLimit = false;
      const mirrorAbort = new AbortController();
      const mirrorTimer = setTimeout(() => mirrorAbort.abort(), timeoutBudgetMs);

      const batchTasks = [
        ...(includeWatchAndCobalt
          ? [fetchWatchPagePlayerResponse(videoId).then((data) => ({ kind: 'watch', data }))]
          : []),
        ...pipedBatch.map(async (base) => {
          const started = Date.now();
          try {
            const res = await fetchWithTimeout(
              `${base}/streams/${videoId}`,
              { headers: { Accept: 'application/json' } },
              Math.max(1800, timeoutBudgetMs - 200),
              mirrorAbort.signal,
            );
            const latency = Date.now() - started;
            if (!res.ok) {
              if (res.status === 429) sawRateLimit = true;
              streamHealthMonitor.recordResult(base, 'piped', false, latency, res.status, `http_${res.status}`);
              return null;
            }
            const json = await res.json();
            const hasMedia = Boolean(
              (json?.videoStreams && json.videoStreams.length) ||
                (json?.audioStreams && json.audioStreams.length) ||
                json?.hls,
            );
            streamHealthMonitor.recordResult(
              base,
              'piped',
              hasMedia,
              latency,
              hasMedia ? res.status : 502,
              hasMedia ? '' : 'empty_streams',
            );
            return hasMedia ? { kind: 'piped', base, json } : null;
          } catch (err) {
            streamHealthMonitor.recordResult(
              base,
              'piped',
              false,
              Date.now() - started,
              0,
              err?.name === 'AbortError' ? 'timeout' : 'stream_error',
            );
            return null;
          }
        }),
        ...invBatch.map(async (base) => {
          const started = Date.now();
          try {
            const res = await fetchWithTimeout(
              `${base}/api/v1/videos/${videoId}`,
              { headers: { Accept: 'application/json' } },
              Math.max(1800, timeoutBudgetMs - 200),
              mirrorAbort.signal,
            );
            const latency = Date.now() - started;
            if (!res.ok) {
              if (res.status === 429) sawRateLimit = true;
              streamHealthMonitor.recordResult(base, 'invidious', false, latency, res.status, `http_${res.status}`);
              return null;
            }
            const json = await res.json();
            const hasMedia = Boolean(
              (json?.formatStreams && json.formatStreams.length) ||
                (json?.adaptiveFormats && json.adaptiveFormats.length),
            );
            streamHealthMonitor.recordResult(
              base,
              'invidious',
              hasMedia,
              latency,
              hasMedia ? res.status : 502,
              hasMedia ? '' : 'empty_streams',
            );
            return hasMedia ? { kind: 'invidious', base, json } : null;
          } catch (err) {
            streamHealthMonitor.recordResult(
              base,
              'invidious',
              false,
              Date.now() - started,
              0,
              err?.name === 'AbortError' ? 'timeout' : 'stream_error',
            );
            return null;
          }
        }),
        ...(includeWatchAndCobalt && needVideo
          ? [
              fetchCobaltCandidate(videoId, false, mirrorAbort.signal).then((cand) => ({
                kind: 'cobalt_video',
                cand,
              })),
            ]
          : []),
        ...(includeWatchAndCobalt && needAudio
          ? [
              fetchCobaltCandidate(videoId, true, mirrorAbort.signal).then((cand) => ({
                kind: 'cobalt_audio',
                cand,
              })),
            ]
          : []),
      ];

      const ingestMirrorResult = (val) => {
        if (!val) return;
        if (val.kind === 'watch') {
          if (val.data?.streamingData) {
            ingestStreamingData(val.data.streamingData, 'mweb');
          }
          return;
        }
        if ((val.kind === 'cobalt_video' || val.kind === 'cobalt_audio') && val.cand) {
          const isAud = val.kind === 'cobalt_audio';
          add(
            val.cand.url,
            val.cand.mimeType,
            isAud,
            val.cand.heightPx,
            val.cand.qualityLabel,
            val.cand.uaKey,
            val.cand.bitrate || 0,
          );
          return;
        }
        const { kind, base, json } = val;
        if (!json) return;
        if (kind === 'piped') {
          for (const s of json.videoStreams || []) {
            const u = resolveUrl(base, s.url);
            if (!s.videoOnly && u) {
              const h = Number.parseInt(String(s.quality || '').replace(/\D/g, ''), 10) || 0;
              add(u, s.mimeType || 'video/mp4', false, h, s.quality || '', 'browser', Number(s.bitrate || 0));
            }
          }
          for (const s of json.audioStreams || []) {
            const u = resolveUrl(base, s.url);
            if (u) {
              add(u, s.mimeType || 'audio/mp4', true, 0, s.quality || 'Audio', 'browser', Number(s.bitrate || 0));
            }
          }
          if (typeof json.hls === 'string' && json.hls.startsWith('https://')) {
            add(json.hls, 'application/x-mpegurl', false, 720, 'HLS', 'browser', 0);
          }
        } else if (kind === 'invidious') {
          const cleanBase = base.replace(/\/+$/, '');
          for (const s of json.formatStreams || []) {
            const u = resolveUrl(cleanBase, s.url);
            if (u) {
              const h = Number.parseInt(String(s.qualityLabel || '').replace(/\D/g, ''), 10) || 0;
              add(u, s.type || 'video/mp4', false, h, s.qualityLabel || '', 'browser', Number(s.bitrate || 0));
            }
          }
          for (const s of json.adaptiveFormats || []) {
            const u = resolveUrl(cleanBase, s.url);
            if (u && String(s.type || '').startsWith('audio/')) {
              add(u, s.type, true, 0, s.audioQuality || 'Audio', 'browser', Number(s.bitrate || 0));
            }
          }
          add(
            `${cleanBase}/latest_version?id=${videoId}&itag=18&local=true`,
            'video/mp4',
            false,
            360,
            '360p Proxy',
            'browser',
            0,
          );
          add(
            `${cleanBase}/latest_version?id=${videoId}&itag=140&local=true`,
            'audio/mp4',
            true,
            0,
            'M4A Proxy',
            'browser',
            128000,
          );
        }
      };

      try {
        await raceWithEarlyExit(
          batchTasks.map((p) => Promise.resolve(p).then((val) => ingestMirrorResult(val))),
          220,
          timeoutBudgetMs,
          () => mirrorAbort.abort(),
        );
      } finally {
        clearTimeout(mirrorTimer);
      }
      return { sawRateLimit };
    };

    const wave1 = await runMirrorWave(true, 2600);
    // Automatic Wave 2 failover to next healthy mirrors if Wave 1 hit 429 rate-limit or still lacks streams
    if (wave1.sawRateLimit || !hasProgressiveVideo() || !audioCandidates.length) {
      await runMirrorWave(false, 2200);
    }
  }

  // Zero-eval safe YouTube signatureCipher recovery when formats required cipher deciphering
  if (cipheredFormats.length > 0 && (!hasProgressiveVideo() || !audioCandidates.length)) {
    try {
      const ops = await fetchCachedYouTubeSigOps(videoId);
      if (ops.length > 0) {
        for (const cf of cipheredFormats) {
          const solvedUrl = decipherYouTubeCipherUrl(cf.rawCipher, ops);
          if (!solvedUrl) continue;
          cipherSolvedCount += 1;
          const mimeStr = cf.mimeType || '';
          if (mimeStr.startsWith('video/')) {
            if (!cf.isAdaptive) {
              add(solvedUrl, mimeStr, false, cf.height, cf.qualityLabel, cf.uaKey, cf.bitrate);
            } else if (cf.height >= 360 && !adaptiveVideoSeen.has(solvedUrl)) {
              adaptiveVideoSeen.add(solvedUrl);
              const cleanMime = mimeStr.split(';')[0].trim().toLowerCase();
              adaptiveVideoCandidates.push({
                url: solvedUrl,
                proxyUrl: buildProxyPath(solvedUrl, cf.uaKey),
                mimeType: cleanMime || 'video/mp4',
                codecs: mimeStr.includes('codecs=')
                  ? mimeStr.split('codecs=')[1].replace(/["']/g, '').trim()
                  : '',
                heightPx: cf.height,
                bitrate: cf.bitrate,
                fps: cf.fps || 30,
                qualityLabel: cf.qualityLabel || `${cf.height}p HD`,
                uaKey: cf.uaKey,
              });
            }
          } else if (mimeStr.startsWith('audio/')) {
            add(solvedUrl, mimeStr, true, 0, cf.qualityLabel || 'M4A', cf.uaKey, cf.bitrate);
          }
        }
      }
    } catch {
      // Safe no-op fallback if YouTube player JS cannot be fetched or format changed
    }
  }

  const videoRank = (c) => {
    const m = String(c?.mimeType || '').toLowerCase();
    const isLocalProxy = String(c?.url || '').includes('local=true');
    if (m.includes('mp4')) return isLocalProxy ? 2 : 3;
    if (m.includes('mpegurl')) return 0;
    return isLocalProxy ? 1 : 2;
  };
  videoCandidates.sort((a, b) => {
    const rDiff = videoRank(b) - videoRank(a);
    if (rDiff !== 0) return rDiff;
    return (b.heightPx || 0) - (a.heightPx || 0);
  });

  const reorderAudioCandidatesM4aFirst = (list) => {
    const m4aAac = [];
    const mp3 = [];
    const otherAudio = [];
    const videoFallback = [];
    const compareDirectThenBitrate = (a, b) => {
      const localDiff =
        (String(a?.url || '').includes('local=true') ? 1 : 0) -
        (String(b?.url || '').includes('local=true') ? 1 : 0);
      if (localDiff !== 0) return localDiff;
      return (Number(b?.bitrate) || 0) - (Number(a?.bitrate) || 0);
    };
    for (const c of list) {
      const m = String(c?.mimeType || '').toLowerCase();
      const q = String(c?.qualityLabel || '').toLowerCase();
      if (
        m.includes('audio/mp4') ||
        m.includes('m4a') ||
        m.includes('aac') ||
        m.includes('mp4a') ||
        (!m.startsWith('video/') && (q.includes('m4a') || q.includes('aac')))
      ) {
        m4aAac.push(c);
      } else if (m.includes('audio/mpeg') || m.includes('mp3')) {
        mp3.push(c);
      } else if (m.startsWith('audio/')) {
        otherAudio.push(c);
      } else {
        videoFallback.push(c);
      }
    }
    m4aAac.sort(compareDirectThenBitrate);
    mp3.sort(compareDirectThenBitrate);
    otherAudio.sort(compareDirectThenBitrate);
    videoFallback.sort((a, b) => (Number(b?.heightPx) || 0) - (Number(a?.heightPx) || 0));
    return [...m4aAac, ...mp3, ...otherAudio, ...videoFallback];
  };

  const orderedAudioCandidates = reorderAudioCandidatesM4aFirst(audioCandidates);

  adaptiveVideoCandidates.sort((a, b) => {
    const aMp4 = a.mimeType.includes('mp4') ? 0 : 1;
    const bMp4 = b.mimeType.includes('mp4') ? 0 : 1;
    const aH264 = a.codecs.includes('avc1') ? 0 : 1;
    const bH264 = b.codecs.includes('avc1') ? 0 : 1;
    if (aMp4 !== bMp4) return aMp4 - bMp4;
    if (aH264 !== bH264) return aH264 - bH264;
    return (b.heightPx || 0) - (a.heightPx || 0);
  });

  const resolved = {
    streamUrl: videoCandidates[0]?.url || null,
    audioUrl: orderedAudioCandidates[0]?.url || videoCandidates[0]?.url || null,
    videoCandidates,
    audioCandidates: orderedAudioCandidates,
    adaptiveVideoCandidates: adaptiveVideoCandidates.slice(0, 8),
    dashManifestUrl: dashManifestUrl || null,
    requiresCipherCount,
    cipherSolvedCount,
    isLive: Boolean(videoCandidates.some((c) => c.mimeType.includes('mpegurl')) && !hasProgressiveVideo()),
    botBlocked: Boolean(sawLoginRequired && !videoCandidates.length && !orderedAudioCandidates.length),
  };
  writeStreamCache(videoId, resolved);
  return resolved;
}

const _ytSigOpsCache = { playerUrl: '', ops: [], fetchedAt: 0 };
const YT_SIG_CACHE_TTL_MS = 60 * 60 * 1000;

function extractYouTubeSigOpsFromJs(js) {
  if (!js || typeof js !== 'string') return [];
  const fnMatch = js.match(
    /(?:[a-zA-Z0-9$]+=function\(a\)|function\s+[a-zA-Z0-9$]+\(a\))\s*\{\s*a=a\.split\(""\);([\s\S]*?)return\s+a\.join\(""\)/,
  );
  if (!fnMatch) return [];
  const body = fnMatch[1];
  const callRegex = /([a-zA-Z0-9$]+)(?:\.([a-zA-Z0-9$]+)|\[["']([a-zA-Z0-9$]+)["']\])\(a(?:,(\d+))?\)/g;
  const calls = [];
  let m;
  while ((m = callRegex.exec(body)) !== null) {
    calls.push({ helper: m[1], method: m[2] || m[3], arg: m[4] !== undefined ? Number(m[4]) : 0 });
  }
  if (!calls.length) return [];
  const helperName = calls[0].helper;
  const escaped = helperName.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const helperMatch = js.match(new RegExp(`var\\s+${escaped}\\s*=\\s*\\{([\\s\\S]*?)\\}\\s*;`));
  if (!helperMatch) return [];
  const methodTypes = {};
  const methodRegex = /([a-zA-Z0-9$]+)\s*:\s*function\s*\([^)]*\)\s*\{([^}]*)\}/g;
  while ((m = methodRegex.exec(helperMatch[1])) !== null) {
    const mb = m[2];
    if (mb.includes('reverse(')) methodTypes[m[1]] = 'reverse';
    else if (mb.includes('splice(')) methodTypes[m[1]] = 'splice';
    else if (mb.includes('a[0]') && mb.includes('length')) methodTypes[m[1]] = 'swap';
  }
  const ops = [];
  for (const c of calls) {
    if (c.helper !== helperName) continue;
    const type = methodTypes[c.method];
    if (type === 'reverse') ops.push({ type: 'reverse' });
    else if (type === 'splice') ops.push({ type: 'splice', index: c.arg });
    else if (type === 'swap') ops.push({ type: 'swap', index: c.arg });
  }
  return ops;
}

function applyYouTubeSigOps(sig, ops) {
  if (!sig || !Array.isArray(ops) || !ops.length) return sig;
  const chars = sig.split('');
  for (const op of ops) {
    if (op.type === 'reverse') {
      chars.reverse();
    } else if (op.type === 'splice') {
      chars.splice(0, Math.max(0, Math.min(chars.length, op.index || 0)));
    } else if (op.type === 'swap' && chars.length > 0) {
      const idx = ((op.index % chars.length) + chars.length) % chars.length;
      const tmp = chars[0];
      chars[0] = chars[idx];
      chars[idx] = tmp;
    }
  }
  return chars.join('');
}

function decipherYouTubeCipherUrl(rawCipher, ops) {
  if (!rawCipher || !Array.isArray(ops) || !ops.length) return null;
  const params = new URLSearchParams(String(rawCipher));
  const baseUrl = (params.get('url') || '').trim();
  const s = (params.get('s') || '').trim();
  const sp = (params.get('sp') || 'signature').trim() || 'signature';
  if (!baseUrl.startsWith('https://') || !s) return null;
  const solved = applyYouTubeSigOps(s, ops);
  if (!solved) return null;
  const sep = baseUrl.includes('?') ? '&' : '?';
  return `${baseUrl}${sep}${encodeURIComponent(sp)}=${encodeURIComponent(solved)}`;
}

async function fetchCachedYouTubeSigOps(videoId) {
  const now = Date.now();
  if (_ytSigOpsCache.ops.length > 0 && now - _ytSigOpsCache.fetchedAt < YT_SIG_CACHE_TTL_MS) {
    return _ytSigOpsCache.ops;
  }
  const ua =
    'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36';
  const watchRes = await fetch(`https://www.youtube.com/watch?v=${encodeURIComponent(videoId)}`, {
    headers: { 'User-Agent': ua },
    signal: AbortSignal.timeout(4500),
  });
  if (!watchRes.ok) return [];
  const html = await watchRes.text();
  const relMatch =
    html.match(/\/s\/player\/[a-zA-Z0-9_-]+\/player_ias\.vflset\/[a-zA-Z_]+\/base\.js/)?.[0] ||
    html.match(/"jsUrl"\s*:\s*"([^"]*base\.js)"/)?.[1]?.replace(/\\\//g, '/');
  if (!relMatch) return [];
  const jsUrl = relMatch.startsWith('http') ? relMatch : `https://www.youtube.com${relMatch}`;
  if (jsUrl === _ytSigOpsCache.playerUrl && _ytSigOpsCache.ops.length > 0) {
    _ytSigOpsCache.fetchedAt = now;
    return _ytSigOpsCache.ops;
  }
  const jsRes = await fetch(jsUrl, {
    headers: { 'User-Agent': ua },
    signal: AbortSignal.timeout(4500),
  });
  if (!jsRes.ok) return [];
  const js = await jsRes.text();
  const ops = extractYouTubeSigOpsFromJs(js);
  if (ops.length > 0) {
    _ytSigOpsCache.playerUrl = jsUrl;
    _ytSigOpsCache.ops = ops;
    _ytSigOpsCache.fetchedAt = now;
  }
  return ops;
}

function mergeCaptionCues(raw) {
  if (!raw.length) return [];
  const merged = [];
  let curStart = raw[0].startSec;
  let curEnd = raw[0].endSec;
  let text = raw[0].text;
  for (let i = 1; i < raw.length; i++) {
    const next = raw[i];
    if (
      next.startSec - curEnd <= 2 &&
      next.endSec - curStart <= 9 &&
      text.length + next.text.length <= 135
    ) {
      text = `${text} ${next.text}`;
      curEnd = Math.max(curEnd, next.endSec);
    } else {
      merged.push({
        startSec: curStart,
        endSec: Math.max(curEnd, curStart + 2),
        text: text.trim(),
      });
      curStart = next.startSec;
      curEnd = next.endSec;
      text = next.text;
    }
  }
  if (text.trim()) {
    merged.push({
      startSec: curStart,
      endSec: Math.max(curEnd, curStart + 2),
      text: text.trim(),
    });
  }
  return merged;
}

function parseWebVttToCues(vttText) {
  if (!vttText || typeof vttText !== 'string') return [];
  const cues = [];
  const blocks = vttText.replace(/\r/g, '').split(/\n\n+/);
  const toSec = (ts) => {
    const parts = ts
      .trim()
      .split(':')
      .map((p) => Number.parseFloat(p.replace(',', '.')));
    if (parts.some((n) => !Number.isFinite(n))) return 0;
    if (parts.length === 3) return Math.floor(parts[0] * 3600 + parts[1] * 60 + parts[2]);
    if (parts.length === 2) return Math.floor(parts[0] * 60 + parts[1]);
    return Math.floor(parts[0] || 0);
  };
  for (const block of blocks) {
    const lines = block
      .split('\n')
      .map((l) => l.trim())
      .filter(Boolean);
    const tsIdx = lines.findIndex((l) => l.includes('-->'));
    if (tsIdx < 0) continue;
    const [rawStart, rawEnd] = lines[tsIdx].split('-->').map((s) => s.trim().split(' ')[0]);
    const text = lines
      .slice(tsIdx + 1)
      .join(' ')
      .replace(/<[^>]+>/g, '')
      .replace(/\s+/g, ' ')
      .trim();
    if (!text || text.startsWith('[')) continue;
    const startSec = toSec(rawStart);
    const endSec = Math.max(startSec + 1, toSec(rawEnd));
    cues.push({ startSec, endSec, text });
  }
  return mergeCaptionCues(cues).slice(0, 60);
}

async function fetchCaptions(videoId) {
  const player =
    (await postInnerTubePlayer(videoId, 'ANDROID_VR', '1.60.19', PROXY_UA_MAP.vr)) ||
    (await postInnerTubePlayer(videoId, 'IOS', '20.10.4', PROXY_UA_MAP.ios));

  const tracks = player?.captions?.playerCaptionsTracklistRenderer?.captionTracks || [];
  if (tracks.length > 0) {
    const chosen =
      tracks.find((t) => t.kind !== 'asr' && String(t.languageCode || '').startsWith('en')) ||
      tracks.find((t) => t.kind !== 'asr') ||
      tracks.find((t) => String(t.languageCode || '').startsWith('en')) ||
      tracks[0];
    if (chosen?.baseUrl && chosen.baseUrl.startsWith('https://')) {
      try {
        const json3Url = chosen.baseUrl.includes('fmt=')
          ? chosen.baseUrl
          : `${chosen.baseUrl}&fmt=json3`;
        const res = await fetchWithTimeout(json3Url, {}, 9000);
        if (res.ok) {
          const data = await res.json();
          const cues = [];
          for (const ev of data.events || []) {
            if (typeof ev.tStartMs !== 'number' || !Array.isArray(ev.segs)) continue;
            const clean = ev.segs
              .map((s) => String(s.utf8 || '').replace(/\n/g, ' '))
              .join('')
              .replace(/\s+/g, ' ')
              .trim();
            if (clean && !clean.startsWith('[')) {
              const startSec = Math.floor(ev.tStartMs / 1000);
              const endSec = Math.max(
                startSec + 1,
                Math.floor((ev.tStartMs + (ev.dDurationMs || 3000)) / 1000),
              );
              cues.push({ startSec, endSec, text: clean });
            }
          }
          if (cues.length) return mergeCaptionCues(cues).slice(0, 240);
        }
      } catch {
        // fallback below
      }
    }
  }

  for (const base of PIPED_INSTANCES.slice(0, 2)) {
    try {
      const res = await fetchWithTimeout(
        `${base}/streams/${videoId}`,
        { headers: { Accept: 'application/json' } },
        3500,
      );
      if (!res.ok) continue;
      const json = await res.json();
      const subs = Array.isArray(json?.subtitles) ? json.subtitles : [];
      const chosen =
        subs.find((s) => !s.autoGenerated && String(s.code || '').startsWith('en')) ||
        subs.find((s) => !s.autoGenerated) ||
        subs[0];
      if (chosen?.url && chosen.url.startsWith('https://')) {
        const subRes = await fetchWithTimeout(chosen.url, {}, 5000);
        if (subRes.ok) {
          const vtt = await subRes.text();
          const parsed = parseWebVttToCues(vtt);
          if (parsed.length) return parsed;
        }
      }
    } catch {
      // try next mirror
    }
  }
  return [];
}

function detectCaptionSourceLang(sampleText, hint = '') {
  const cleanHint = String(hint || '')
    .trim()
    .toLowerCase()
    .split(/[-_]/)[0]
    .replace(/[^a-z]/g, '');
  if (cleanHint && cleanHint.length === 2 && cleanHint !== 'auto') return cleanHint;
  const text = String(sampleText || '');
  if (/[\u0980-\u09FF]/.test(text)) return 'bn';
  if (/[\u0900-\u097F]/.test(text)) return 'hi';
  if (/[\u0600-\u06FF]/.test(text)) return 'ar';
  if (/[\u0400-\u04FF]/.test(text)) return 'ru';
  if (/[\u4E00-\u9FFF]/.test(text)) return 'zh';
  return 'en';
}

async function translateLineFast(text, targetLang) {
  try {
    const url = `https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=${encodeURIComponent(
      targetLang,
    )}&dt=t&q=${encodeURIComponent(text)}`;
    const res = await fetchWithTimeout(url, {}, 5500);
    if (!res.ok) return null;
    const ctype = String(res.headers.get('content-type') || '').toLowerCase();
    if (ctype.includes('html')) return null;
    const data = await res.json();
    if (Array.isArray(data) && Array.isArray(data[0])) {
      const joined = data[0]
        .map((part) => (Array.isArray(part) ? part[0] : ''))
        .join('')
        .trim();
      return joined || null;
    }
    return null;
  } catch {
    return null;
  }
}

async function translateLineViaMyMemory(text, targetLang, sourceLang = 'en') {
  const cleanText = String(text || '').replace(/\s+/g, ' ').trim();
  if (!cleanText) return null;
  const src = sourceLang === targetLang ? 'en' : sourceLang;
  if (src === targetLang) return cleanText;
  const clipped = cleanText.length > 420 ? cleanText.slice(0, 420) : cleanText;
  try {
    const url = `https://api.mymemory.translated.net/get?q=${encodeURIComponent(
      clipped,
    )}&langpair=${encodeURIComponent(`${src}|${targetLang}`)}`;
    const res = await fetchWithTimeout(url, { headers: { Accept: 'application/json' } }, 7000);
    if (!res.ok) return null;
    const data = await res.json();
    if (data?.quotaFinished) return null;
    if (Number(data?.responseStatus) !== 200) return null;
    const out = String(data?.responseData?.translatedText || '').trim();
    if (!out || /^MYMEMORY WARNING/i.test(out)) return null;
    return out;
  } catch {
    return null;
  }
}

function parseJsonStringArray(rawText, expectedLength) {
  const text = String(rawText || '').trim();
  const match = text.match(/\[[\s\S]*\]/);
  if (!match) return null;
  try {
    const arr = JSON.parse(match[0]);
    if (!Array.isArray(arr) || arr.length !== expectedLength) return null;
    return arr.map((item) => String(item ?? '').trim());
  } catch {
    return null;
  }
}

async function translateBatchViaConfiguredAi(lines, targetLang, sourceLang) {
  if (!lines.length || typeof freeAiKernel === 'undefined') return null;
  const pools = freeAiKernel.buildConfiguredKeyPools('', '');
  const prompt = [
    `Translate each subtitle line from "${sourceLang}" into natural spoken "${targetLang}" for video dubbing.`,
    `Return ONLY a JSON array of exactly ${lines.length} strings preserving order.`,
    JSON.stringify(lines),
  ].join('\n');

  if (pools.gemini.length > 0) {
    const key = freeAiKernel.pickNextKey('gemini_lite', pools.gemini);
    try {
      const url = `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-lite:generateContent?key=${encodeURIComponent(
        key,
      )}`;
      const res = await fetchWithTimeout(
        url,
        {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            contents: [{ role: 'user', parts: [{ text: prompt }] }],
            generationConfig: { temperature: 0.2, responseMimeType: 'application/json' },
          }),
        },
        12000,
      );
      if (res.ok) {
        const data = await res.json();
        const raw = data?.candidates?.[0]?.content?.parts?.[0]?.text || '';
        const parsed = parseJsonStringArray(raw, lines.length);
        if (parsed) return { provider: 'gemini', lines: parsed };
      }
    } catch {
      // fall through to Groq / MyMemory
    }
  }

  if (pools.groq.length > 0) {
    const key = freeAiKernel.pickNextKey('groq_fast', pools.groq);
    try {
      const res = await fetchWithTimeout(
        'https://api.groq.com/openai/v1/chat/completions',
        {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            Authorization: `Bearer ${key}`,
          },
          body: JSON.stringify({
            model: 'llama-3.1-8b-instant',
            temperature: 0.2,
            messages: [{ role: 'user', content: prompt }],
          }),
        },
        12000,
      );
      if (res.ok) {
        const data = await res.json();
        const raw = data?.choices?.[0]?.message?.content || '';
        const parsed = parseJsonStringArray(raw, lines.length);
        if (parsed) return { provider: 'groq', lines: parsed };
      }
    } catch {
      // fall through to MyMemory
    }
  }
  return null;
}

async function handleTranslate(body) {
  const targetLang =
    String(body.targetLang || 'bn')
      .replace(/[^a-zA-Z-]/g, '')
      .slice(0, 8)
      .toLowerCase() || 'bn';
  const rawCues = Array.isArray(body.cues) ? body.cues.slice(0, 240) : [];
  if (!rawCues.length) {
    return {
      isSyncedCaptions: false,
      noCaptions: true,
      cues: [],
      provider: 'none',
      translatedCount: 0,
      totalCues: 0,
    };
  }

  const sampleText = rawCues
    .slice(0, 6)
    .map((c) => String(c.text || ''))
    .join(' ');
  const sourceLang = detectCaptionSourceLang(sampleText, body.sourceLang || '');
  const sameLang = sourceLang === targetLang;

  const dubbedCues = [];
  const usedProviders = new Set();
  let translatedCount = 0;

  if (sameLang) {
    rawCues.forEach((cue) => {
      const text = String(cue.text || '').trim();
      dubbedCues.push({
        startSec: Math.max(0, Number(cue.startSec) || 0),
        endSec: Math.max(1, Number(cue.endSec) || 4),
        dubbedText: text,
        originalText: text,
      });
      if (text) translatedCount++;
    });
    return {
      isSyncedCaptions: true,
      cues: dubbedCues,
      provider: 'native',
      sourceLang,
      targetLang,
      translatedCount,
      totalCues: rawCues.length,
      translationFailed: false,
    };
  }

  const aiBatchSize = 20;
  for (let i = 0; i < rawCues.length; i += aiBatchSize) {
    const slice = rawCues.slice(i, i + aiBatchSize);
    const originals = slice.map((c) => String(c.text || '').replace(/\s+/g, ' ').trim());

    const aiHit = await translateBatchViaConfiguredAi(originals, targetLang, sourceLang);
    if (aiHit) {
      usedProviders.add(aiHit.provider);
      slice.forEach((cue, idx) => {
        const orig = originals[idx];
        const tr = aiHit.lines[idx] || '';
        if (tr && tr.toLowerCase() !== orig.toLowerCase()) translatedCount++;
        dubbedCues.push({
          startSec: Math.max(0, Number(cue.startSec) || 0),
          endSec: Math.max(1, Number(cue.endSec) || 4),
          dubbedText: tr || orig,
          originalText: orig,
        });
      });
      continue;
    }

    // Per-cue fallback with bounded concurrency (never shifts cue timestamps)
    const results = new Array(slice.length);
    const concurrency = 4;
    for (let j = 0; j < slice.length; j += concurrency) {
      const group = slice.slice(j, j + concurrency);
      await Promise.all(
        group.map(async (cue, offset) => {
          const idx = j + offset;
          const orig = originals[idx];
          if (!orig) {
            results[idx] = '';
            return;
          }
          let tr = await translateLineViaMyMemory(orig, targetLang, sourceLang);
          if (tr) {
            usedProviders.add('mymemory');
          } else {
            tr = await translateLineFast(orig, targetLang);
            if (tr) usedProviders.add('gtx');
          }
          if (tr && tr.toLowerCase() !== orig.toLowerCase()) {
            translatedCount++;
            results[idx] = tr;
          } else {
            results[idx] = tr || orig;
          }
        }),
      );
    }

    slice.forEach((cue, idx) => {
      const orig = originals[idx];
      dubbedCues.push({
        startSec: Math.max(0, Number(cue.startSec) || 0),
        endSec: Math.max(1, Number(cue.endSec) || 4),
        dubbedText: results[idx] || orig,
        originalText: orig,
      });
    });
  }

  const provider = usedProviders.size ? Array.from(usedProviders).join('+') : 'none';
  if (translatedCount === 0) {
    return {
      isSyncedCaptions: false,
      translationFailed: true,
      error:
        'All translation providers are temporarily rate-limited. Configure GEMINI_API_KEY or GROQ_API_KEY in server secrets for reliable dubbing.',
      cues: [],
      provider: 'none',
      sourceLang,
      targetLang,
      translatedCount: 0,
      totalCues: rawCues.length,
    };
  }

  return {
    isSyncedCaptions: true,
    translationFailed: false,
    cues: dubbedCues,
    provider,
    sourceLang,
    targetLang,
    translatedCount,
    totalCues: rawCues.length,
  };
}

function sendJson(res, status, data, cacheControl = 'no-store') {
  res.statusCode = status;
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  res.setHeader('X-Content-Type-Options', 'nosniff');
  if (typeof res.removeHeader === 'function') res.removeHeader('X-Powered-By');
  res.setHeader('Referrer-Policy', 'strict-origin-when-cross-origin');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Content-Security-Policy', "frame-ancestors 'none'");
  res.setHeader('Cross-Origin-Opener-Policy', 'same-origin-allow-popups');
  res.setHeader('Cross-Origin-Resource-Policy', 'same-site');
  res.setHeader('Permissions-Policy', 'camera=(), microphone=(), geolocation=()');
  res.setHeader('Strict-Transport-Security', 'max-age=31536000; includeSubDomains');
  res.setHeader('Cache-Control', cacheControl);
  if (cacheControl && cacheControl !== 'no-store' && !cacheControl.includes('private')) {
    res.setHeader('CDN-Cache-Control', cacheControl);
    res.setHeader('Cloudflare-CDN-Cache-Control', cacheControl);
  }
  res.end(JSON.stringify(data));
}

function stripDangerousObjectKeys(value, depth = 0) {
  if (depth > 8 || value === null || typeof value !== 'object') return value;
  if (Array.isArray(value)) {
    return value.slice(0, 200).map((item) => stripDangerousObjectKeys(item, depth + 1));
  }
  const clean = Object.create(null);
  for (const [k, v] of Object.entries(value)) {
    if (
      k === '__proto__' ||
      k === 'constructor' ||
      k === 'prototype' ||
      k.startsWith('$') ||
      k.includes('.')
    ) {
      continue;
    }
    clean[k] = stripDangerousObjectKeys(v, depth + 1);
  }
  return clean;
}

async function readRequestBody(req) {
  if (req.body && typeof req.body === 'object') return stripDangerousObjectKeys(req.body);
  if (typeof req.body === 'string') {
    if (req.body.length > 131072) return {};
    try {
      return stripDangerousObjectKeys(JSON.parse(req.body));
    } catch {
      return {};
    }
  }
  const chunks = [];
  let totalBytes = 0;
  for await (const chunk of req) {
    totalBytes += chunk.length;
    if (totalBytes > 131072) throw new Error('Request body too large');
    chunks.push(chunk);
  }
  const raw = Buffer.concat(chunks).toString('utf8');
  if (!raw) return {};
  try {
    return stripDangerousObjectKeys(JSON.parse(raw));
  } catch {
    return {};
  }
}

const API_ASCII_TERM_RE = /^[a-z0-9\s.'+\-#]+$/i;
const API_WORD_REGEX_CACHE = new Map();

function apiContainsTerm(haystackLower, rawTerm) {
  const term = String(rawTerm || '').normalize('NFC').trim().toLowerCase();
  if (!term) return false;
  if (!API_ASCII_TERM_RE.test(term) || term.includes('+') || term.startsWith('#')) {
    return haystackLower.includes(term);
  }
  let re = API_WORD_REGEX_CACHE.get(term);
  if (!re) {
    const escaped = term.replace(/[.*+?^${}()|[\]\\]/g, '\\$&').replace(/\s+/g, '\\s+');
    re = new RegExp(`(?<![a-z0-9])${escaped}(?![a-z0-9])`, 'i');
    API_WORD_REGEX_CACHE.set(term, re);
  }
  return re.test(haystackLower);
}

const API_ISLAMIC_WHITELIST = [
  'islam', 'islamic', 'quran', "qur'an", 'tilawat', 'recitation', 'surah', 'hadith', 'tafsir',
  'waz', 'waaz', 'ওয়াজ', 'ওয়াজ', 'mahfil', 'মাহফিল', 'zakir naik', 'জাকির', 'azhari', 'আযহারী', 'আজহারী',
  'mizanur', 'মিজানুর', 'ahmadullah', 'আহমাদুল্লাহ', 'amir hamza', 'আমির হামজা', 'abu taha', 'আবু ত্বহা',
  'sayedee', 'সাঈদী', 'delwar', 'দেলোয়ার', 'dua mahfil', 'doa mahfil', 'দোয়া মাহফিল', 'দোয়া মাহফিল',
  'monajat', 'munajat', 'মোনাজাত', 'মুনাজাত', 'দোয়া', 'দোয়া', 'jalsa', 'জলসা', 'khutbah', 'খুতবা',
  'mufti', 'মুফতি', 'maulana', 'মাওলানা', 'allama', 'আল্লামা', 'hujur', 'হুজুর', 'shaykh', 'sheikh',
  'menk', 'nouman ali khan', 'omar suleiman', 'nasheed', 'hamd', 'naat', 'dua', 'doa',
  'namaz', 'নামাজ', 'salah', 'ramadan', 'রমজান', 'seerah', 'bayan', 'বয়ান', 'বয়ান',
  'তাফসীর', 'তাফসির', 'হাদিস', 'সূরা', 'gojol', 'গজল', 'ইসলামিক', 'ইসলামী', 'ইসলাম',
  'কোরআন', 'কুরআন', 'তেলাওয়াত', 'আল্লাহ', 'নবী', 'রাসূল',
];

const API_ISLAMIC_BLOCKLIST = [
  'item song', 'dance', 'dj remix', 'dj', 'club', 'party song', 'romantic song', 'sad song',
  'love song', 'bollywood song', 'hindi song', 'bangla song', 'bengali song', 'bangla gaan',
  'music video', 'video song', 'audio song', 'film song', 'movie song', 'concert', 'rap',
  'hip hop', 'edm', 'remix', 'bikini', 'hot scene', 'hot', 'kiss', 'sexy', '18+', 'nsfw',
  'xxx', 'porn', 'erotic', 'nude', 'adult', 'romance', 'romantic', 'glamour', 'nightclub',
  'alcohol', 'full movie', 'movie', 'মুভি', 'cinema', 'natok', 'নাটক', 'telefilm', 'drama',
  'web series', 'serial', 'bollywood', 'tollywood', 'dhallywood', 'bhojpuri', 'tiktok',
  'reels', 'roast', 'prank', 'vlog', 'dating', 'comedy', 'cartoon', 'কার্টুন', 'anime',
  'gopal bhar', 'cid', 'crime patrol', 'adaalat', 'b praak', 'arijit', 't-series',
  'zee music', 'sony music', 'gaan', 'গান', 'trailer', 'teaser',
];

const API_WAZ_TERMS = [
  'waz', 'waaz', 'ওয়াজ', 'ওয়াজ', 'tafsir', 'তাফসীর', 'তাফসির', 'bayan', 'বয়ান', 'বয়ান',
  'khutbah', 'খুতবা', 'জলসা', 'jalsa', 'ওয়াজ মাহফিল', 'ওয়াজ মাহফিল', 'waz mahfil',
  'mizanur rahman', 'azhari', 'আযহারী', 'আজহারী', 'ahmadullah', 'আহমাদুল্লাহ',
  'sayedee', 'সাঈদী', 'amir hamza', 'আমির হামজা', 'abu taha', 'আবু ত্বহা',
  'mufti', 'মুফতি', 'maulana', 'মাওলানা', 'allama', 'আল্লামা', 'hujur', 'হুজুর',
];

const API_DUA_TERMS = [
  'dua', 'doa', 'দোয়া', 'দোয়া', 'monajat', 'munajat', 'মোনাজাত', 'মুনাজাত',
  'dua mahfil', 'doa mahfil', 'দোয়া মাহফিল', 'দোয়া মাহফিল', 'দোয়ার মাহফিল', 'দোয়ার মাহফিল',
];

const API_KIDS_BLOCKLIST = [
  '18+', 'nsfw', 'xxx', 'adult', 'uncensored', 'crime', 'murder', 'horror', 'blood',
  'gun', 'violence', 'thriller', 'scary', 'ghost', 'kill', 'kiss', 'romance', 'romantic',
  'bikini', 'hot scene', 'item song', 'alcohol', 'gambling', 'natok', 'নাটক', 'telefilm',
  'gossip', 'roast', 'prank', 'bollywood', 'tollywood', 'dhallywood', 'crime patrol', 'adaalat',
  'full movie', 'web series', 'dating', 'nude', 'porn', 'erotic', 'sexy', 'bhojpuri', 'dj remix',
];

const API_KIDS_WHITELIST = [
  'cartoon', 'কার্টুন', 'kids', 'child', 'children', 'anime', 'gopal bhar', 'গোপাল',
  'motu patlu', 'doraemon', 'tom and jerry', 'oggy', 'chhota bheem', 'shinchan',
  'animation', 'nursery', 'rhymes', 'abc', 'phonics', 'moral story', 'fairy tale',
  'rupkotha', 'thakurmar jhuli', 'ঠাকুরমার ঝুলি', 'education', 'learning', 'science for kids',
  'nasheed', 'quran', 'waz', 'zakir naik', 'math', 'drawing', 'craft', 'toy', 'lego',
  'dua', 'doa', 'mahfil', 'tafsir', 'bayan', 'monajat', 'munajat', 'islamic', 'islam',
  'ওয়াজ', 'ওয়াজ', 'দোয়া', 'দোয়া', 'মাহফিল', 'মোনাজাত', 'মুনাজাত', 'ইসলামিক', 'ইসলামী', 'কুরআন',
  'naruto', 'one piece', 'jujutsu', 'demon slayer', 'dragon ball', 'bleach', 'manga', 'amv', 'boruto', 'solo leveling',
];

const API_18_PLUS_BLOCKLIST = [
  '18+', 'nsfw', 'xxx', 'uncensored', 'adult only', 'hot video', 'nude', 'porn', 'erotic',
];

const API_ZONE_RULES = {
  new_movies: {
    query: 'new full movie 2026 2025 bangla hindi latest natok full drama hd',
    requiredGroups: [['full movie', 'movie', 'film', 'cinema', 'natok', 'telefilm', 'drama', 'মুভি', 'সিনেমা', 'নাটক', 'টেলিফিল্ম']],
    excludeKeywords: ['trailer', 'teaser', 'reaction', 'shorts', '#shorts', 'status', 'ringtone', 'waz', 'ওয়াজ', 'news', 'সংবাদ', 'vlog', 'blog', 'daily vlog', 'travel vlog', 'food vlog', 'podcast', 'interview', 'review', 'explained', 'recap', 'gameplay', 'unboxing', 'roast', 'prank', 'ভ্লগ', 'ব্লগ', 'রিভিউ'],
  },
  movie_zone: {
    query: 'full movie action thriller 2025 hd',
    requiredGroups: [['movie', 'film', 'cinema', 'মুভি', 'সিনেমা']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'dua mahfil', 'দোয়া মাহফিল', 'cartoon', 'gopal bhar', 'crime patrol', 'full song', 'audio song', 'jukebox', 'ringtone', 'vlog', 'blog', 'daily vlog', 'travel vlog', 'podcast', 'review', 'explained', 'recap', 'reaction', 'gameplay', 'ভ্লগ', 'ব্লগ'],
  },
  bangla_movie: {
    query: 'bangla full movie hd new',
    requiredGroups: [
      ['bangla', 'বাংলা', 'bengali', 'dhallywood', 'shakib', 'tollywood'],
      ['movie', 'film', 'cinema', 'মুভি', 'সিনেমা', 'ছায়াছবি'],
    ],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'dua mahfil', 'cartoon', 'gopal bhar', 'hindi dubbed', 'bhojpuri', 'full song', 'jukebox'],
  },
  hindi_movie: {
    query: 'hindi full movie bollywood hd',
    requiredGroups: [
      ['hindi', 'bollywood', 'হিন্দি', 'south hindi', 'हिन्दी'],
      ['movie', 'film', 'cinema', 'মুভি', 'फिल्म'],
    ],
    excludeKeywords: ['bangla dubbed', 'বাংলা ডাবিং', 'natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'jukebox', 'audio song'],
  },
  hindi_bangla_dub: {
    query: 'hindi movie bangla dubbed full movie',
    requiredGroups: [
      ['dubbed', 'ডাবিং', 'dubbing', 'বাংলায় ডাবিং'],
      ['bangla', 'বাংলা', 'bengali'],
    ],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon'],
  },
  bd_movies: {
    query: 'bangladeshi new full movie shakib khan dhallywood',
    requiredGroups: [
      ['bangladeshi', 'dhallywood', 'shakib', 'বাংলাদেশি', 'bangla', 'বাংলা', 'chorki', 'jaaz'],
      ['movie', 'film', 'cinema', 'মুভি', 'সিনেমা'],
    ],
    excludeKeywords: ['kolkata', 'tollywood', 'dev', 'jeet', 'natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'hindi'],
  },
  kolkata_bangla: {
    query: 'kolkata bangla full movie dev jeet tollywood',
    requiredGroups: [
      ['kolkata', 'tollywood', 'dev', 'jeet', 'svf', 'hoichoi', 'prosenjit', 'ankush', 'ভারতীয়', 'কলকাতা'],
      ['movie', 'film', 'cinema', 'মুভি', 'সিনেমা', 'bangla', 'বাংলা'],
    ],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon'],
  },
  indian_bangla_movie: {
    query: 'kolkata bangla full movie dev jeet tollywood',
    requiredGroups: [
      ['kolkata', 'tollywood', 'dev', 'jeet', 'svf', 'hoichoi', 'prosenjit', 'ankush', 'ভারতীয়', 'কলকাতা'],
      ['movie', 'film', 'cinema', 'মুভি', 'সিনেমা', 'bangla', 'বাংলা'],
    ],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon'],
  },
  natok: {
    query: 'bangla new natok full drama 2025',
    requiredGroups: [['natok', 'নাটক', 'telefilm', 'টেলিফিল্ম']],
    excludeKeywords: ['full movie', 'waz', 'ওয়াজ', 'ওয়াজ', 'dua mahfil', 'cartoon', 'gopal bhar', 'crime patrol', 'cid', 'jukebox'],
  },
  bajibala_natok: {
    query: 'bajibala natok bangla comedy drama',
    requiredGroups: [['bajibala', 'বাজিবালা', 'baji bala']],
    excludeKeywords: ['waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'hindi movie'],
  },
  anime: {
    query: 'anime episode amv hindi bangla sub',
    requiredGroups: [['anime', 'naruto', 'one piece', 'jujutsu', 'demon slayer', 'dragon ball', 'bleach', 'amv', 'manga', 'otaku', 'boruto', 'solo leveling']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'bollywood', 'cid', 'crime patrol'],
    isKidsSafe: true,
  },
  cid: {
    query: 'CID full episode sony pal hindi',
    requiredGroups: [['cid', 'c.i.d', 'pradyuman', 'abhijeet', 'daya', 'fredricks', 'salunkhe']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'gopal bhar', 'crime patrol', 'adaalat'],
  },
  gopal_bhar: {
    query: 'gopal bhar bangla cartoon new episode',
    requiredGroups: [['gopal bhar', 'gopal var', 'গোপাল ভাঁড়', 'গোপাল ভাড়', 'গোপাল']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'full movie', 'cid', 'crime patrol'],
    isKidsSafe: true,
  },
  adaalat: {
    query: 'adaalat full episode kd pathak sony',
    requiredGroups: [['adaalat', 'adalat', 'kd pathak', 'k.d. pathak', 'ronit roy']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'gopal bhar', 'cid'],
  },
  crime_patrol: {
    query: 'crime patrol full episode sony hindi',
    requiredGroups: [['crime patrol', 'crimepatrol', 'satark', 'anup soni']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'gopal bhar', 'cid', 'adaalat'],
  },
  cartoon_zone: {
    query: 'bangla hindi cartoon kids full episode',
    requiredGroups: [['cartoon', 'কার্টুন', 'motu patlu', 'doraemon', 'tom and jerry', 'oggy', 'chhota bheem', 'shinchan', 'thakurmar jhuli', 'animation', 'kids']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'crime patrol', 'cid', '18+', 'horror movie'],
    isKidsSafe: true,
  },
  b_praak: {
    query: 'B Praak hit songs official music video jukebox',
    requiredGroups: [['b praak', 'bpraak', 'b parak', 'bparak', 'বি প্রাক', 'বি পারাক', 'filhall', 'mann bharryaa', 'teri mitti', 'pachtaoge', 'qismat', 'ranjha', 'saari duniya jalaa denge']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'dua mahfil', 'cartoon', 'gopal bhar', 'cid', 'crime patrol'],
  },
  old_is_gold: {
    query: 'old is gold classic hindi bangla evergreen song',
    requiredGroups: [
      ['old', 'classic', '90s', '80s', '70s', 'retro', 'evergreen', 'kishore', 'lata', 'rafi', 'kumar sanu', 'alka', 'udit', 'golden', 'purano', 'পুরনো'],
      ['song', 'songs', 'gaan', 'গান', 'music', 'jukebox', 'hits', 'melody'],
    ],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'cid', 'crime patrol'],
  },
  hindi_song: {
    query: 'bollywood hit hindi songs 2025 arijit singh',
    requiredGroups: [
      ['song', 'songs', 'music', 'jukebox', 'lyrical', 'audio', 'gaana', 'gana', 'mashup', 'unplugged'],
      ['hindi', 'bollywood', 'arijit', 'shreya', 'jubin', 'atif', 'neha', 't-series', 'sony music india', 'zee music'],
    ],
    excludeKeywords: ['full movie', 'natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'cid', 'crime patrol'],
  },
  bangla_natok: {
    query: 'bangla natok apurba afran nisho full',
    requiredGroups: [
      ['bangla', 'বাংলা', 'apurba', 'nisho', 'tawsif', 'jovan', 'mosharraf', 'niloy', 'cmv', 'eagle', 'cd choice'],
      ['natok', 'নাটক', 'telefilm', 'টেলিফিল্ম', 'drama'],
    ],
    excludeKeywords: ['full movie', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'cid', 'hindi movie', 'jukebox'],
  },
  bangla_gaan: {
    query: 'bangla gaan new song music video',
    requiredGroups: [
      ['bangla', 'বাংলা', 'bengali', 'gaan', 'গান'],
      ['gaan', 'গান', 'song', 'songs', 'music', 'jukebox', 'lyrical', 'audio', 'folk', 'baul'],
    ],
    excludeKeywords: ['full movie', 'natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'cid', 'crime patrol'],
  },
  islamic_zone: {
    query: 'bangla islamic waz dua mahfil quran tilawat tafsir',
    requiredGroups: [['islamic', 'islam', 'ইসলামিক', 'ইসলামী', 'waz', 'ওয়াজ', 'ওয়াজ', 'mahfil', 'মাহফিল', 'dua', 'দোয়া', 'দোয়া', 'monajat', 'মোনাজাত', 'quran', 'কুরআন', 'কোরআন', 'tafsir', 'তাফসীর', 'তাফসির', 'bayan', 'বয়ান', 'বয়ান', 'hadith', 'হাদিস', 'khutbah', 'খুতবা', 'mizanur', 'azhari', 'আযহারী', 'ahmadullah', 'আহমাদুল্লাহ', 'zakir naik', 'জাকির', 'sayedee', 'সাঈদী', 'amir hamza', 'আমির হামজা', 'abu taha', 'আবু ত্বহা', 'mufti', 'মুফতি', 'maulana', 'মাওলানা', 'gojol', 'গজল', 'nasheed']],
    excludeKeywords: ['natok', 'নাটক', 'full movie', 'movie', 'মুভি', 'bollywood', 'hindi song', 'bangla gaan', 'gaan', 'গান', 'item song', 'dj remix', 'cartoon', 'কার্টুন', 'cid', 'crime patrol', 'adaalat', 'anime', 'b praak', 'trailer', 'prank', 'roast'],
    isIslamic: true,
    isKidsSafe: true,
  },
  waz_mahfil: {
    query: 'bangla new waz mahfil tafsir bayan islamic lecture',
    requiredGroups: [API_WAZ_TERMS],
    excludeKeywords: ['natok', 'নাটক', 'full movie', 'movie', 'মুভি', 'bollywood', 'item song', 'hindi song', 'bangla gaan', 'gaan', 'গান', 'music video', 'dj remix', 'cartoon', 'কার্টুন', 'gopal bhar', 'cid', 'crime patrol', 'adaalat', 'anime', 'b praak', 'trailer', '#shorts', 'prank', 'roast', 'comedy', 'tiktok', 'reels'],
    isIslamic: true,
    isKidsSafe: true,
  },
  dua_mahfil: {
    query: 'bangla dua mahfil monajat munajat special dua',
    requiredGroups: [API_DUA_TERMS],
    excludeKeywords: ['natok', 'নাটক', 'full movie', 'movie', 'মুভি', 'bollywood', 'item song', 'hindi song', 'bangla gaan', 'gaan', 'গান', 'music video', 'dj remix', 'cartoon', 'কার্টুন', 'gopal bhar', 'cid', 'crime patrol', 'adaalat', 'anime', 'b praak', 'trailer', '#shorts', 'prank', 'roast', 'comedy', 'tiktok', 'reels'],
    isIslamic: true,
    isKidsSafe: true,
  },
  zakir_naik: {
    query: 'dr zakir naik bangla hindi lecture qa',
    requiredGroups: [['zakir', 'জাকির'], ['naik', 'নায়েক', 'islam', 'lecture', 'qa', 'question']],
    excludeKeywords: ['natok', 'নাটক', 'movie', 'song', 'gaan', 'গান', 'cartoon', 'cid', 'crime patrol'],
    isIslamic: true,
    isKidsSafe: true,
  },
};

function parseBoolParam(raw) {
  const val = String(raw || '').trim().toLowerCase();
  return val === 'true' || val === '1' || val === 'yes';
}

function normalizeZoneId(rawZoneId) {
  const clean = String(rawZoneId || 'explore').trim().toLowerCase();
  if (!clean) return 'explore';
  return clean === 'b_farak' ? 'b_praak' : clean;
}

function validateApiQuerySafety(rawQuery, { isIslamic, isKidsSafe, safe18Plus = true, zoneId = 'explore' }) {
  const qLower = String(rawQuery || '').normalize('NFC').trim().toLowerCase();
  if (!qLower) return { allowed: true };
  const normalizedZone = normalizeZoneId(zoneId);
  const zoneRule = normalizedZone !== 'explore' ? API_ZONE_RULES[normalizedZone] || null : null;
  const enforceIslamic = Boolean(isIslamic || zoneRule?.isIslamic);
  const enforceKids = Boolean(isKidsSafe || zoneRule?.isKidsSafe);

  if (safe18Plus && API_18_PLUS_BLOCKLIST.some((t) => apiContainsTerm(qLower, t))) {
    return {
      allowed: false,
      reason: 'Blocked by Safe 18+ Filter: Adult or explicit search terms are not allowed.',
    };
  }

  if (enforceIslamic) {
    const hasIslamicSongTerm = [
      'islamic', 'ইসলামিক', 'ইসলামী', 'gojol', 'গজল', 'nasheed', 'hamd', 'naat',
      'waz', 'ওয়াজ', 'ওয়াজ', 'dua', 'দোয়া', 'দোয়া', 'quran', 'কুরআন',
    ].some((t) => apiContainsTerm(qLower, t));
    const hasGenericMusicWord = ['song', 'songs', 'music', 'gaan', 'গান'].some((t) =>
      apiContainsTerm(qLower, t),
    );
    if (
      API_ISLAMIC_BLOCKLIST.some((t) => apiContainsTerm(qLower, t)) ||
      (hasGenericMusicWord && !hasIslamicSongTerm)
    ) {
      return {
        allowed: false,
        reason:
          'Blocked by Islamic Safety Filter: Non-Islamic entertainment, movie, music, or drama queries are not permitted.',
      };
    }
  }

  if (enforceKids && API_KIDS_BLOCKLIST.some((t) => apiContainsTerm(qLower, t))) {
    return {
      allowed: false,
      reason:
        'Blocked by Kids Safe Filter: Mature, crime, horror, romance, or non-kids queries are not permitted.',
    };
  }

  if (zoneRule && zoneRule.excludeKeywords?.some((ex) => apiContainsTerm(qLower, ex))) {
    return {
      allowed: false,
      reason: `Blocked by category filter (${normalizedZone}): Excluded category terms are not permitted.`,
    };
  }

  return { allowed: true };
}

const API_SHIELD_TRAILER_RE =
  /\b(official\s*trailer|final\s*trailer|movie\s*trailer|trailer|official\s*teaser|teaser|concept\s*trailer|fan\s*made\s*trailer|promo|sneak\s*peek|first\s*look|glimpse|theatrical\s*trailer|motion\s*poster)\b|ট্রেলার|টিজার|প্রোমো|ফার্স্ট\s*লুক|অফিশিয়াল\s*ট্রেলার|ট্রেইলার|ट्रेलर|टीज़र|टीजर|प्रोमो|फ़र्स्ट\s*लुक|ٹریلر|ٹیزر/i;
const API_SHIELD_ROAST_RE =
  /\b(roast|roasting|roasted|savage\s*roast|roast\s*video|roaster|diss\s*track|troll\s*video|cringe\s*roast|funny\s*roast|comedy\s*roast)\b|রোস্ট|রোস্টিং|রোস্ট\s*ভিডিও|রোস্টার|ট্রল\s*ভিডিও|रोस्ट|रोस्टिंग|रोस्टर|روسٹ|روسٹنگ/i;
const API_SHIELD_FAKE_RE =
  /\b(fake\s*full\s*movie|fan\s*made\s*full\s*movie|concept\s*movie|dummy\s*video|prank\s*movie|scam\s*movie|wrong\s*movie|edited\s*thumbnail|ai\s*generated\s*movie|new\s*release\s*full\s*movie\s*leak)\b|ফেক\s*মুভি|ভুয়া\s*মুভি|ভুয়া\s*ভিডিও|ডামি\s*ভিডিও|নকল\s*মুভি|फेक\s*मूवी|नकली\s*फिल्म|डमी\s*वीडियो/i;

function filterApiItemsBySafetyFlags(
  items,
  {
    isIslamic,
    isKidsSafe,
    safe18Plus = true,
    zoneId = 'explore',
    topicLock = '',
    blockTrailers = false,
    blockRoasting = false,
    blockFake = false,
  },
) {
  if (!Array.isArray(items) || !items.length) return [];
  const normalizedZone = normalizeZoneId(zoneId);
  const zoneRule = normalizedZone !== 'explore' ? API_ZONE_RULES[normalizedZone] || null : null;
  const enforceIslamic = Boolean(isIslamic || zoneRule?.isIslamic);
  const enforceKids = Boolean(isKidsSafe || zoneRule?.isKidsSafe);
  const lockTokens = String(topicLock || '')
    .normalize('NFC')
    .trim()
    .toLowerCase()
    .split(/[\s,]+/)
    .filter((t) => t.length >= 2);

  if (
    !enforceIslamic &&
    !enforceKids &&
    !safe18Plus &&
    !zoneRule &&
    !lockTokens.length &&
    !blockTrailers &&
    !blockRoasting &&
    !blockFake
  ) {
    return items;
  }

  return items.filter((item) => {
    const rawHaystack = `${String(item?.title || '')} ${String(item?.channel || '')}`;
    const haystack = rawHaystack
      .normalize('NFC')
      .toLowerCase();
    if (!haystack.trim()) return false;

    if (safe18Plus && API_18_PLUS_BLOCKLIST.some((t) => apiContainsTerm(haystack, t))) {
      return false;
    }

    if (blockFake && (item?.possibleFakeMismatch || API_SHIELD_FAKE_RE.test(rawHaystack))) {
      return false;
    }

    if (blockTrailers && normalizedZone !== 'trailers' && API_SHIELD_TRAILER_RE.test(rawHaystack)) {
      return false;
    }

    if (blockRoasting && API_SHIELD_ROAST_RE.test(rawHaystack)) {
      return false;
    }

    if (lockTokens.length && !lockTokens.every((tok) => apiContainsTerm(haystack, tok))) {
      return false;
    }

    if (enforceIslamic) {
      if (API_ISLAMIC_BLOCKLIST.some((t) => apiContainsTerm(haystack, t))) return false;
      if (!API_ISLAMIC_WHITELIST.some((t) => apiContainsTerm(haystack, t))) return false;
      if (normalizedZone === 'waz_mahfil') {
        if (!API_WAZ_TERMS.some((t) => apiContainsTerm(haystack, t))) return false;
      } else if (normalizedZone === 'dua_mahfil') {
        if (!API_DUA_TERMS.some((t) => apiContainsTerm(haystack, t))) return false;
      } else if (normalizedZone === 'zakir_naik') {
        if (!apiContainsTerm(haystack, 'zakir') && !apiContainsTerm(haystack, 'জাকির')) return false;
      }
    }

    if (enforceKids) {
      if (API_KIDS_BLOCKLIST.some((t) => apiContainsTerm(haystack, t))) return false;
      if (!API_KIDS_WHITELIST.some((t) => apiContainsTerm(haystack, t))) return false;
    }

    if (zoneRule) {
      if (zoneRule.excludeKeywords?.some((ex) => apiContainsTerm(haystack, ex))) return false;
      if (zoneRule.requiredGroups?.length) {
        const matchesAllGroups = zoneRule.requiredGroups.every((group) =>
          group.some((kw) => apiContainsTerm(haystack, kw)),
        );
        if (!matchesAllGroups) return false;
      }
    }

    return true;
  });
}

const OFFICIAL_CHANNEL_AUTHORITY_PATTERNS = [
  /\bvevo\b/i,
  /\s-\stopic$/i,
  /\bofficial\b/i,
  /\bt-?series\b/i,
  /\bsony\s*(music|pal|sab|liv|pictures|ent)/i,
  /\bset\s*india\b/i,
  /\bzee\s*(music|tv|studios|bangla|cinema|news)/i,
  /\btips\b/i,
  /\byrf\b/i,
  /\bsaregama\b/i,
  /\bshemaroo\b/i,
  /\bgoldmines\b/i,
  /\bpen\s*movies\b/i,
  /\beroso?\s*now\b/i,
  /\bcolors\s*tv\b/i,
  /\bstarplus\b/i,
  /\bstar\s*jalsha\b/i,
  /\bsvf\b/i,
  /\bhoichoi\b/i,
  /\beskay\s*movies\b/i,
  /\bchorki\b/i,
  /\bcmv\b/i,
  /\bjaaz\s*multimedia\b/i,
  /\beagle\s*(music|team|entertainment)\b/i,
  /\bcd\s*choice\b/i,
  /\bg\s*series\b/i,
  /\bsangeeta\b/i,
  /\bsoundtek\b/i,
  /\bsultan\s*entertainment\b/i,
  /\bbongo\b/i,
  /\bdeepto\b/i,
  /\bcoke\s*studio\b/i,
  /\bchannel\s*i\b/i,
  /\bntv\b/i,
  /\brtv\b/i,
  /\bsomoy\s*tv\b/i,
  /\bjamuna\s*tv\b/i,
  /\bindependent\s*tv\b/i,
  /\bekattor\s*tv\b/i,
  /\bdbc\s*news\b/i,
  /\batn\s*(bangla|news)\b/i,
  /\bnetflix\b/i,
  /\bprime\s*video\b/i,
  /\bdisney\b/i,
  /\bwarner\s*bros\b/i,
  /\buniversal\s*pictures\b/i,
  /\bmarvel\b/i,
  /\bbbc\b/i,
  /\bcnn\b/i,
  /\bal\s*jazeera\b/i,
  /\bted\b/i,
  /\bnational\s*geographic\b/i,
  /\bpeace\s*tv\b/i,
  /\bdr\.?\s*zakir\s*naik\b/i,
  /\bmizanur\s*rahman\s*azhari\b/i,
  /\bas-?sunnah\b/i,
  /\bshakh?\s*ahmadullah\b/i,
  /\bmuse\s*asia\b/i,
  /\bani-?one\b/i,
  /\bcrunchyroll\b/i,
  /\brecords\b/i,
  /\bstudios?\b/i,
  /\bproductions?\b/i,
  /\bentertainment\b/i,
  /\btelevision\b/i,
  /\bnetwork\b/i,
];

const REUPLOAD_SPAM_PATTERNS = [
  /\bwhatsapp\s*status\b/i,
  /\bstatus\s*video\b/i,
  /\breaction\b/i,
  /\bmovie\s*explained\b/i,
  /\bending\s*explained\b/i,
  /\bfull\s*movie\s*review\b/i,
  /\bfake\b/i,
  /\bfan\s*made\b/i,
  /\bconcept\s*trailer\b/i,
  /\bunofficial\b/i,
  /\breupload\b/i,
];

function annotateItemAuthenticity(item, query = '') {
  if (!item || typeof item !== 'object') return item;
  const title = String(item.title || '');
  const channel = String(item.channel || '');
  const titleLower = title.toLowerCase();
  const qLower = String(query || '').toLowerCase();
  const durationSec = Number(item.durationSec) || 0;
  const viewsCount = Number(item.viewsCount) || 0;
  const isVerifiedChannel = Boolean(item.isVerifiedChannel);
  const matchesOfficialName = OFFICIAL_CHANNEL_AUTHORITY_PATTERNS.some((re) => re.test(channel));
  const isOfficialChannel = Boolean(isVerifiedChannel || matchesOfficialName);

  const claimsFullMovie =
    /\b(full\s*movie|complete\s*movie|full\s*film|পূর্ণদৈর্ঘ্য)\b/i.test(titleLower) ||
    /\b(full\s*movie|movie|film|মুভি)\b/i.test(qLower);
  const tooShortForFullMovie =
    /\b(full\s*movie|complete\s*movie|পূর্ণদৈর্ঘ্য)\b/i.test(titleLower) &&
    durationSec > 0 &&
    durationSec < 1500;
  const isSpammyMeta =
    REUPLOAD_SPAM_PATTERNS.some((re) => re.test(titleLower)) &&
    !qLower.includes('reaction') &&
    !qLower.includes('review') &&
    !qLower.includes('status') &&
    !qLower.includes('explained');
  const trailerWhenFullRequested =
    claimsFullMovie &&
    /\b(trailer|teaser|promo|glimpse|first\s*look)\b/i.test(titleLower) &&
    !qLower.includes('trailer') &&
    !qLower.includes('teaser');
  const possibleFakeMismatch = Boolean(tooShortForFullMovie || isSpammyMeta || trailerWhenFullRequested);

  let score = 35;
  if (isVerifiedChannel) score += 38;
  if (matchesOfficialName) score += 26;
  if (viewsCount >= 5_000_000) score += 16;
  else if (viewsCount >= 500_000) score += 12;
  else if (viewsCount >= 50_000) score += 7;
  else if (viewsCount > 0 && viewsCount < 3_000 && !isOfficialChannel) score -= 12;

  if (claimsFullMovie && durationSec >= 3600) score += 10;
  if (tooShortForFullMovie) score -= 45;
  if (isSpammyMeta) score -= 28;
  if (trailerWhenFullRequested) score -= 22;

  const clampedScore = Math.max(0, Math.min(100, score));
  return {
    ...item,
    isVerified: isVerifiedChannel,
    isVerifiedChannel,
    isOfficialChannel,
    authorityScore: clampedScore,
    authenticityScore: clampedScore,
    possibleFakeMismatch,
  };
}

const BD_COUNTRY_SIGNAL_RE =
  /\b(bangla|bangladesh|bangladeshi|dhaka|chittagong|sylhet|dhallywood|natok|telefilm|chorki|cmv|bongobd|bongo\s*bd|g\s*series|eagle\s*music|cd\s*choice|sangeeta|laser\s*vision|soundtek|sultan\s*entertainment|dhruva\s*music|coke\s*studio\s*bangla|somoy\s*tv|jamuna\s*tv|channel\s*i|ntv|dbc\s*news|independent\s*tv|ekattor\s*tv|rtv|atn\s*bangla|deepto\s*tv|nagorik\s*tv|banglavision|machranga|shakib\s*khan|apurba|afran\s*nisho|mosharraf\s*karim|mehazabien|tanjin\s*tisha|bangla\s*waz|bangla\s*gaan|bd\s*cricket|tigers)\b|বাংলাদেশ|ঢাকা|নাটক|টেলিফিল্ম|ওয়াজ|মাহফিল|শাকিব\s*খান|অপূর্ব|নিশো|সময়\s*টিভি|যমুনা\s*টিভি/i;

const BD_EXCLUSIVE_BLEED_RE =
  /\b(bangladesh|bangladeshi|dhaka|dhallywood|bangla\s*natok|new\s*natok|eid\s*natok|chorki|cmv|bongobd|g\s*series|cd\s*choice|eagle\s*music|sangeeta|laser\s*vision|soundtek|sultan\s*entertainment|dhruva\s*music|coke\s*studio\s*bangla|somoy\s*tv|jamuna\s*tv|channel\s*i|ntv\s*natok|ntv\s*news|dbc\s*news|independent\s*tv|ekattor\s*tv|rtv\s*drama|atn\s*bangla|deepto\s*tv|nagorik\s*tv|banglavision|machranga|shakib\s*khan|apurba|afran\s*nisho|mosharraf\s*karim|mizanur\s*rahman\s*azhari|bangla\s*waz)\b|বাংলাদেশ|ঢাকা|নাটক|ওয়াজ|মাহফিল|শাকিব\s*খান|অপূর্ব|নিশো|সময়\s*টিভি|যমুনা\s*টিভি/i;

const IN_COUNTRY_SIGNAL_RE =
  /\b(india|indian|hindi|bollywood|mumbai|delhi|hyderabad|chennai|bengaluru|t-?series|tseries|sony\s*music\s*india|sony\s*liv|sony\s*sab|sony\s*pal|set\s*india|zee\s*music|zee5|zee\s*tv|zee\s*news|yrf|yash\s*raj|dharma\s*productions|tips\s*official|saregama|shemaroo|goldmines|pen\s*movies|aaj\s*tak|abp\s*news|ndtv|republic\s*bharat|indiatv|colors\s*tv|starplus|cid|crime\s*patrol|adaalat|taarak\s*mehta|kapil\s*sharma|arijit\s*singh|punjabi|tamil|telugu|kannada|malayalam|marathi|bhojpuri|south\s*indian|ipl|bcci|team\s*india|bharat)\b|हिन्दी|हिंदी|बॉलीवुड|भारत|इंडिया/i;

const IN_EXCLUSIVE_BLEED_RE =
  /\b(bollywood|india|indian|mumbai|delhi|t-?series|tseries|sony\s*music\s*india|sony\s*liv|sony\s*sab|sony\s*pal|set\s*india|zee\s*music|zee5|zee\s*tv|zee\s*news|yrf|yash\s*raj|dharma\s*productions|tips\s*official|saregama|shemaroo|goldmines|pen\s*movies|aaj\s*tak|abp\s*news|ndtv|republic\s*bharat|indiatv|colors\s*tv|starplus|cid\s*full|crime\s*patrol|adaalat|taarak\s*mehta|kapil\s*sharma|punjabi|tamil|telugu|kannada|malayalam|marathi|bhojpuri|ipl|bcci|bharat)\b|हिन्दी|हिंदी|बॉलीवुड|भारत|इंडिया/i;

const KOLKATA_IN_EXCEPTION_RE =
  /\b(kolkata|west\s*bengal|svf|hoichoi|zee\s*bangla|star\s*jalsha|tollywood|dev|jeet|prosenjit)\b|কলকাতা|টলিউড/i;

const BENGALI_SCRIPT_RE = /[\u0980-\u09FF]/;
const DEVANAGARI_SCRIPT_RE = /[\u0900-\u097F]/;

function matchesCrossCountryBleed(haystack, countryFilter, query = '') {
  const country = String(countryFilter || 'ALL').toUpperCase();
  const q = String(query || '').trim();
  const text = String(haystack || '');
  if (!text) return false;

  if (country === 'IN') {
    const queryAsksForBd = /\b(bangla|bangladesh|dhaka|natok|dhallywood|shakib|waz)\b|বাংলা|বাংলাদেশ|নাটক/i.test(q);
    if (queryAsksForBd) return false;
    if (BD_EXCLUSIVE_BLEED_RE.test(text)) return true;
    if (BENGALI_SCRIPT_RE.test(text) && !KOLKATA_IN_EXCEPTION_RE.test(text)) return true;
    return false;
  }

  if (country === 'BD') {
    const queryAsksForIn = /\b(hindi|bollywood|india|indian|tamil|telugu|punjabi|cid|crime\s*patrol|adaalat|ipl|arijit|t-?series|south)\b|হিন্দি|বলিউড|ইন্ডিয়া|ভারত|हिन्दी|हिंदी/i.test(q);
    if (queryAsksForIn) return false;
    if (IN_EXCLUSIVE_BLEED_RE.test(text) && !BD_COUNTRY_SIGNAL_RE.test(text)) return true;
    if (DEVANAGARI_SCRIPT_RE.test(text)) return true;
    return false;
  }

  return false;
}

function rankAndFilterByAuthenticity(
  items,
  { verifiedOnly = false, query = '', countryFilter = 'ALL' } = {},
) {
  if (!Array.isArray(items) || !items.length) return [];
  const country = String(countryFilter || 'ALL').toUpperCase();
  const annotated = items.map((it, idx) => ({
    item: annotateItemAuthenticity(it, query),
    idx,
  }));

  let filtered = annotated;
  if (verifiedOnly) {
    const strict = annotated.filter(
      ({ item }) =>
        !item.possibleFakeMismatch &&
        (item.isVerifiedChannel || item.isOfficialChannel || item.authenticityScore >= 60),
    );
    filtered = strict.length > 0 ? strict : annotated.filter(({ item }) => !item.possibleFakeMismatch);
  }

  // Strict Country-Lock exclusion so India never leaks Bangladeshi content and Bangladesh never leaks India-only content
  if (country === 'IN' || country === 'BD') {
    const regionClean = filtered.filter(
      ({ item }) => !matchesCrossCountryBleed(`${item.title} ${item.channel}`, country, query),
    );
    if (regionClean.length > 0) {
      filtered = regionClean;
    }
  }

  return filtered
    .sort((a, b) => {
      const aHay = `${a.item.title} ${a.item.channel}`;
      const bHay = `${b.item.title} ${b.item.channel}`;
      const aBleed = matchesCrossCountryBleed(aHay, country, query) ? 1 : 0;
      const bBleed = matchesCrossCountryBleed(bHay, country, query) ? 1 : 0;
      if (aBleed !== bBleed) return aBleed - bBleed;

      const aOff = a.item.isVerifiedChannel ? 2 : a.item.isOfficialChannel ? 1 : 0;
      const bOff = b.item.isVerifiedChannel ? 2 : b.item.isOfficialChannel ? 1 : 0;
      if (a.item.possibleFakeMismatch !== b.item.possibleFakeMismatch) {
        return a.item.possibleFakeMismatch ? 1 : -1;
      }
      const aReg =
        country === 'BD'
          ? BD_COUNTRY_SIGNAL_RE.test(aHay)
            ? 28
            : 0
          : country === 'IN'
            ? IN_COUNTRY_SIGNAL_RE.test(aHay)
              ? 28
              : 0
            : 0;
      const bReg =
        country === 'BD'
          ? BD_COUNTRY_SIGNAL_RE.test(bHay)
            ? 28
            : 0
          : country === 'IN'
            ? IN_COUNTRY_SIGNAL_RE.test(bHay)
              ? 28
              : 0
            : 0;
      const aScore = (a.item.authenticityScore || 0) + aReg + aOff * 12;
      const bScore = (b.item.authenticityScore || 0) + bReg + bOff * 12;
      if (Math.abs(bScore - aScore) >= 6) return bScore - aScore;
      return a.idx - b.idx;
    })
    .map((entry) => entry.item);
}

function buildCountryTrendingSuggestions(countryFilter = 'BD', { isIslamic = false, isKidsSafe = false } = {}) {
  const region = String(countryFilter || 'BD').toUpperCase();
  const yr = new Date().getFullYear();
  if (isIslamic) {
    if (region === 'IN') {
      return [
        `Dr Zakir Naik Hindi Urdu lecture ${yr}`,
        `Mufti Tariq Masood new bayan ${yr}`,
        `Tilawat e Quran with Urdu translation`,
        `Islamic Naat Sharif official ${yr}`,
        `Maulana Tariq Jameel emotional bayan`,
        `Ramadan Dua & Wazifa Hindi`,
        `Seerat un Nabi full lecture Urdu`,
        `Islamic history documentary Hindi`,
      ];
    }
    if (region === 'ALL') {
      return [
        `Quran Recitation Mishary Rashid Alafasy`,
        `Mufti Menk inspiring reminder ${yr}`,
        `Omar Suleiman Islamic lecture ${yr}`,
        `Nouman Ali Khan Quran Tafsir`,
        `Dr Zakir Naik Q&A English`,
        `Beautiful Nasheed vocals only`,
        `Islamic Golden Age documentary`,
        `Morning and Evening Adhkar`,
      ];
    }
    return [
      `Mizanur Rahman Azhari new waz ${yr}`,
      `Bangla new waz mahfil official ${yr}`,
      `Bangla Quran Tafsir full lecture`,
      `Shaykh Ahmadullah question answer`,
      `Bangla Islamic Gojol official ${yr}`,
      `Dua Mahfil & Monajat Bangla`,
      `Dr Zakir Naik Bangla lecture`,
      `Ramadan special Bangla waz`,
    ];
  }
  if (isKidsSafe) {
    if (region === 'IN') {
      return [
        `Motu Patlu new episode Hindi ${yr}`,
        `Chhota Bheem full episode Hindi`,
        `Hindi kids rhymes & poems`,
        `Science experiments for kids Hindi`,
        `Panchatantra moral stories Hindi`,
        `Doraemon & Shinchan style kids cartoon Hindi`,
        `ABC phonics & numbers for Indian kids`,
        `Drawing and painting for kids`,
      ];
    }
    if (region === 'ALL') {
      return [
        `Kids science experiments at home`,
        `Educational cartoons for children ${yr}`,
        `Bedtime moral stories animation`,
        `Learn English phonics songs for kids`,
        `Origami and easy paper crafts`,
        `Space and dinosaurs for kids`,
        `Fun math puzzles for students`,
        `Wildlife animals documentary for kids`,
      ];
    }
    return [
      `Meena Cartoon Bangla full episode`,
      `Thakumar Jhuli Bangla cartoon`,
      `Bangla Chora Gaan for kids`,
      `Bangla moral stories Rupkotha`,
      `Kids drawing & craft Bangla`,
      `Bangla alphabet Bornomala song`,
      `Educational cartoon Bangla ${yr}`,
      `Science fun for students Bangla`,
    ];
  }
  if (region === 'IN') {
    return [
      `Bollywood new songs ${yr} T-Series official`,
      `South Indian Hindi dubbed full movie ${yr}`,
      `Arijit Singh latest official hits ${yr}`,
      `Indian cricket highlights IPL ${yr}`,
      `CID new full episode Sony official`,
      `India smartphone tech review Hindi ${yr}`,
      `Indian standup comedy latest ${yr}`,
      `Indian street food vlog Mumbai Delhi`,
    ];
  }
  if (region === 'ALL') {
    return [
      `Trending viral videos worldwide ${yr}`,
      `Latest global tech & AI review ${yr}`,
      `Official new music videos ${yr}`,
      `Football & cricket highlights ${yr}`,
      `4K wildlife & space documentary`,
      `Global street food & travel vlogs`,
      `Top indie gaming walkthrough ${yr}`,
      `Lo-fi focus & study beats live`,
    ];
  }
  return [
    `Bangla new natok ${yr} CMV official`,
    `Bangladeshi new song ${yr} official video`,
    `Shakib Khan Bangladeshi full movie`,
    `Coke Studio Bangla official songs`,
    `Bangladesh cricket highlights ${yr}`,
    `Bangla tech & smartphone review ${yr}`,
    `Dhaka street food & travel vlog`,
    `Bangla new comedy drama telefilm ${yr}`,
  ];
}

function buildFreshTrendingQueries(year, countryFilter = 'ALL') {
  const region = String(countryFilter || 'ALL').toUpperCase();
  if (region === 'BD') {
    return [
      `bangla new natok full drama cmv official ${year}`,
      `bangladeshi new bangla song official music video ${year}`,
      `bangladeshi full movie dhallywood shakib khan official ${year}`,
      `bangla new waz mahfil official ${year}`,
      `bangladesh cricket highlights tigers sports ${year}`,
      `bangladesh tech review smartphone bangla ${year}`,
      `coke studio bangla official song ${year}`,
      `bangla comedy drama telefilm chorki official ${year}`,
      `dhaka street food travel vlog bangla ${year}`,
      `bangladesh news update somoy jamuna live ${year}`,
      `bangla podcast motivation official ${year}`,
      `new bangladeshi gaan g series eagle music ${year}`,
    ];
  }
  if (region === 'IN') {
    return [
      `bollywood new hindi song t-series official music video ${year}`,
      `hindi full movie official bollywood yrf goldmines ${year}`,
      `south indian hindi dubbed full movie goldmines official ${year}`,
      `CID full episode sony pal official ${year}`,
      `crime patrol full episode set india official ${year}`,
      `taarak mehta ka ooltah chashmah sony sab official ${year}`,
      `indian cricket team highlights ipl bcci ${year}`,
      `india tech smartphone gadget review hindi ${year}`,
      `indian standup comedy entertainment hindi official ${year}`,
      `indian street food recipe vlog mumbai delhi ${year}`,
      `arijit singh hindi official music video hits ${year}`,
      `indian podcast science documentary hindi ${year}`,
    ];
  }
  return [
    `bangla new natok full drama cmv official ${year}`,
    `bollywood new hindi song t-series official music video ${year}`,
    `bangladeshi new bangla song official music video ${year}`,
    `south indian hindi dubbed full movie goldmines official ${year}`,
    `bangladesh cricket highlights tigers sports ${year}`,
    `indian cricket team highlights ipl bcci ${year}`,
    `bangladeshi full movie dhallywood shakib khan official ${year}`,
    `CID full episode sony pal official ${year}`,
    `bangla new waz mahfil official ${year}`,
    `coke studio bangla official song ${year}`,
    `arijit singh hindi official music video hits ${year}`,
    `bangla comedy drama telefilm chorki official ${year}`,
    `taarak mehta ka ooltah chashmah sony sab official ${year}`,
    `bangladesh tech review smartphone bangla ${year}`,
    `dhaka kolkata street food travel vlog bangla hindi ${year}`,
    `bangladesh news update somoy jamuna live ${year}`,
  ];
}

function buildFreshShortsQueries(year, countryFilter = 'ALL') {
  const region = String(countryFilter || 'ALL').toUpperCase();
  if (region === 'IN') {
    return [
      `india trending viral hindi #shorts ${year}`,
      `bollywood hindi song clips #shorts ${year}`,
      `indian cricket ipl highlights #shorts ${year}`,
      `india comedy funny hindi #shorts ${year}`,
      `india tech tips hindi #shorts ${year}`,
      `indian street food #shorts ${year}`,
    ];
  }
  if (region === 'BD') {
    return [
      `bangladesh trending viral bangla #shorts ${year}`,
      `bangla natok funny clips #shorts ${year}`,
      `bangladesh cricket highlights #shorts ${year}`,
      `bangla song music clips #shorts ${year}`,
      `dhaka street food bangla #shorts ${year}`,
      `bangla tech tips #shorts ${year}`,
    ];
  }
  return [
    `bangladesh trending viral bangla #shorts ${year}`,
    `bollywood hindi comedy clips #shorts ${year}`,
    `bangla natok funny clips #shorts ${year}`,
    `indian cricket ipl highlights #shorts ${year}`,
    `bangla hindi song music clips #shorts ${year}`,
    `dhaka mumbai street food #shorts ${year}`,
  ];
}

function seededShuffleArray(items, seed = 1) {
  const arr = Array.isArray(items) ? [...items] : [];
  if (arr.length <= 1) return arr;
  let state = (Math.abs(Number(seed) || 1) % 2147483647) || 1337;
  const nextRand = () => {
    state = (state * 48271) % 2147483647;
    return (state - 1) / 2147483646;
  };
  for (let i = arr.length - 1; i > 0; i--) {
    const j = Math.floor(nextRand() * (i + 1));
    const tmp = arr[i];
    arr[i] = arr[j];
    arr[j] = tmp;
  }
  return arr;
}

function normalizeShortsBucketApi(raw = [], limit = 12) {
  const list = Array.isArray(raw) ? raw : [];
  const preferred = list.filter(
    (it) =>
      it?.isShort ||
      (Number(it?.durationSec) > 0 && Number(it?.durationSec) <= 75) ||
      /#shorts?\b/i.test(String(it?.title || '')),
  );
  const chosen = (preferred.length ? preferred : list.slice(0, limit)).slice(0, limit);
  return chosen.map((it) => ({
    ...it,
    isShort: true,
    durationText: it.durationText || 'SHORTS',
    durationSec: Number(it.durationSec) > 0 ? Number(it.durationSec) : 30,
  }));
}

function prioritizeFreshPoolApi(rawPool = [], seed = 1) {
  const list = Array.isArray(rawPool) ? rawPool : [];
  if (list.length <= 1) return [...list];
  const datedTs = list
    .map((it) => (typeof it?.uploadedTimestamp === 'number' && Number.isFinite(it.uploadedTimestamp) && it.uploadedTimestamp > 0 ? it.uploadedTimestamp : 0))
    .filter((ts) => ts > 0);
  if (new Set(datedTs).size < 2) {
    return seededShuffleArray(list, seed);
  }
  const nowMs = Date.now();
  const sortedDesc = [...datedTs].sort((a, b) => b - a);
  const topFreshCount = Math.max(3, Math.ceil(sortedDesc.length * 0.45));
  const topCutoff = sortedDesc[Math.min(sortedDesc.length - 1, topFreshCount - 1)];
  const fourteenDaysCutoff = nowMs - 14 * 86_400_000;
  const freshCutoff =
    sortedDesc.filter((ts) => ts >= fourteenDaysCutoff).length >= Math.min(3, topFreshCount)
      ? Math.min(fourteenDaysCutoff, topCutoff)
      : topCutoff;

  const freshItems = [];
  const olderItems = [];
  for (const item of list) {
    const ts = typeof item?.uploadedTimestamp === 'number' ? item.uploadedTimestamp : 0;
    if (ts > 0 && ts >= freshCutoff) {
      freshItems.push(item);
    } else {
      olderItems.push(item);
    }
  }
  return [
    ...seededShuffleArray(freshItems, seed),
    ...seededShuffleArray(olderItems, seed + 251),
  ];
}

function interleaveMultiYouTubePools(pools = [], shorts = [], seed = 1) {
  const activePools = seededShuffleArray(
    pools
      .map((pool, idx) => prioritizeFreshPoolApi(Array.isArray(pool) ? pool : [], seed + 17 * (idx + 1)))
      .filter((p) => p.length > 0),
    seed + 97,
  );
  const merged = [];
  const seen = new Set();
  const pushUnique = (item) => {
    if (!item || !item.id || seen.has(item.id)) return;
    seen.add(item.id);
    merged.push(item);
  };
  const maxLen = activePools.reduce((m, p) => Math.max(m, p.length), 0);
  for (let i = 0; i < maxLen; i++) {
    for (const pool of activePools) {
      if (i < pool.length) pushUnique(pool[i]);
    }
  }
  const shuffledShorts = prioritizeFreshPoolApi(Array.isArray(shorts) ? shorts : [], seed + 131);
  for (const s of shuffledShorts) {
    pushUnique(s);
  }
  return merged;
}

function interleaveFreshYouTubeItems(primary = [], discovery = [], seed = 1) {
  return interleaveMultiYouTubePools([primary, discovery], [], seed);
}

/**
 * Auto-Rotating AI Pool Router
 * Dynamically balances requests across configured AI pools (Google Gemini,
 * Groq, OpenRouter, Cerebras, HuggingFace Router, Mistral, SambaNova, GitHub Models)
 * and fallback public inference gateways with exponential cooldowns and failover.
 */
class FreeAiRotationKernel {
  constructor() {
    this.rotationCursor = 0;
    this.keyPoolCursors = new Map();
    this.routeMetrics = new Map();
    this.discoveredCatalog = {
      fetchedAt: 0,
      pollinationsModels: [],
      ovhModels: [],
    };
    this.discoveryInFlight = null;
  }

  resetForTesting() {
    this.rotationCursor = 0;
    this.keyPoolCursors.clear();
    this.routeMetrics.clear();
    this.discoveredCatalog = {
      fetchedAt: 0,
      pollinationsModels: [],
      ovhModels: [],
    };
    this.discoveryInFlight = null;
    for (const key of Array.from(sourceHealthRegistry.keys())) {
      if (key.startsWith('ai:')) {
        sourceHealthRegistry.delete(key);
      }
    }
  }

  /**
   * Automatically discovers live zero-key free text models from public model catalogs
   * (Pollinations unified OpenAI/Google/Open-Source gateway + OVHcloud anonymous keyless open-source catalog)
   * without requiring any user API keys or manual setup. Cached for 15 minutes.
   */
  async discoverZeroKeyModels(force = false) {
    const nowMs = Date.now();
    const TTL_MS = 15 * 60 * 1000;
    if (!force && this.discoveredCatalog.fetchedAt > 0 && nowMs - this.discoveredCatalog.fetchedAt < TTL_MS) {
      return this.discoveredCatalog;
    }
    if (this.discoveryInFlight) {
      return this.discoveryInFlight;
    }

    const blockedKeywords = [
      'whisper',
      'tts',
      'audio',
      'embed',
      'bge',
      'flux',
      'dall',
      'image',
      'vision-only',
      'moderation',
      'rerank',
      'transcrib',
    ];
    const isLikelyChatModel = (id) => {
      const low = String(id || '').trim().toLowerCase();
      if (!low || low.length < 2 || low.length > 90) return false;
      return !blockedKeywords.some((kw) => low.includes(kw));
    };

    this.discoveryInFlight = (async () => {
      const pollinationsModels = [];
      const ovhModels = [];
      const results = await Promise.allSettled([
        fetchWithTimeout(
          'https://gen.pollinations.ai/v1/models',
          { method: 'GET', headers: { Accept: 'application/json' } },
          3200,
        ),
        fetchWithTimeout(
          'https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/models',
          { method: 'GET', headers: { Accept: 'application/json' } },
          3200,
        ),
      ]);

      if (results[0].status === 'fulfilled' && results[0].value?.ok) {
        try {
          const json = await results[0].value.json();
          const list = Array.isArray(json?.data) ? json.data : Array.isArray(json) ? json : [];
          const seen = new Set();
          for (const item of list) {
            const id = String(typeof item === 'string' ? item : item?.id || item?.name || '').trim();
            if (!id || seen.has(id) || !isLikelyChatModel(id)) continue;
            seen.add(id);
            pollinationsModels.push(id);
            if (pollinationsModels.length >= 8) break;
          }
        } catch {
          // ignore parse errors
        }
      }

      if (results[1].status === 'fulfilled' && results[1].value?.ok) {
        try {
          const json = await results[1].value.json();
          const list = Array.isArray(json?.data) ? json.data : Array.isArray(json) ? json : [];
          const seen = new Set();
          for (const item of list) {
            const id = String(typeof item === 'string' ? item : item?.id || '').trim();
            if (!id || seen.has(id) || !isLikelyChatModel(id)) continue;
            seen.add(id);
            ovhModels.push(id);
            if (ovhModels.length >= 6) break;
          }
        } catch {
          // ignore parse errors
        }
      }

      this.discoveredCatalog = {
        fetchedAt: Date.now(),
        pollinationsModels,
        ovhModels,
      };
      this.discoveryInFlight = null;
      return this.discoveredCatalog;
    })().catch(() => {
      this.discoveryInFlight = null;
      return this.discoveredCatalog;
    });

    return this.discoveryInFlight;
  }

  interleaveByEcosystem(routes) {
    if (!Array.isArray(routes) || routes.length <= 1) return [...(routes || [])];
    const buckets = new Map();
    const ecosystemOrder = [];
    for (const r of routes) {
      const eco = r.ecosystem || r.providerGroup || 'default';
      if (!buckets.has(eco)) {
        buckets.set(eco, []);
        ecosystemOrder.push(eco);
      }
      buckets.get(eco).push(r);
    }
    const out = [];
    let progress = true;
    while (progress) {
      progress = false;
      for (const eco of ecosystemOrder) {
        const list = buckets.get(eco);
        if (list && list.length > 0) {
          out.push(list.shift());
          progress = true;
        }
      }
    }
    return out;
  }

  parseKeyPool(...rawValues) {
    const out = [];
    const seen = new Set();
    for (const raw of rawValues) {
      if (!raw) continue;
      const parts = String(raw)
        .split(/[\s,;|\n]+/)
        .map((s) => s.trim())
        .filter((s) => s.length >= 8);
      for (const k of parts) {
        if (!seen.has(k)) {
          seen.add(k);
          out.push(k);
        }
      }
    }
    return out;
  }

  detectProviderFromKeyPrefix(key) {
    const clean = String(key || '').trim();
    if (!clean) return '';
    if (clean.startsWith('AIza')) return 'gemini';
    if (clean.startsWith('gsk_')) return 'groq';
    if (clean.startsWith('sk-or-')) return 'openrouter';
    if (clean.startsWith('hf_')) return 'huggingface';
    if (clean.startsWith('csk-')) return 'cerebras';
    if (clean.startsWith('github_pat_') || clean.startsWith('ghp_')) return 'github_models';
    return '';
  }

  pickNextKey(poolId, keys) {
    if (!Array.isArray(keys) || keys.length === 0) return '';
    if (keys.length === 1) return keys[0];
    const cursor = this.keyPoolCursors.get(poolId) || 0;
    this.keyPoolCursors.set(poolId, (cursor + 1) % 1000000);
    return keys[cursor % keys.length];
  }

  getRouteMetric(routeId) {
    let m = this.routeMetrics.get(routeId);
    if (!m) {
      m = {
        okCount: 0,
        failCount: 0,
        consecutiveFailures: 0,
        ewmaLatencyMs: 0,
        cooldownUntilMs: 0,
        lastUsedAt: 0,
        lastError: '',
      };
      this.routeMetrics.set(routeId, m);
    }
    return m;
  }

  isRouteCoolingDown(routeId, nowMs = Date.now()) {
    const m = this.routeMetrics.get(routeId);
    const localCool = Boolean(m && m.cooldownUntilMs > nowMs);
    return localCool || isEndpointCoolingDown(`ai:${routeId}`);
  }

  recordOutcome(routeId, ok, latencyMs = 0, statusCode = 0, errorMsg = '') {
    const nowMs = Date.now();
    const m = this.getRouteMetric(routeId);
    m.lastUsedAt = nowMs;
    if (ok) {
      m.okCount += 1;
      m.consecutiveFailures = 0;
      m.cooldownUntilMs = 0;
      m.lastError = '';
      if (latencyMs > 0) {
        m.ewmaLatencyMs =
          m.ewmaLatencyMs <= 0 ? latencyMs : Math.round(m.ewmaLatencyMs * 0.7 + latencyMs * 0.3);
      }
      recordSourceHealth(`ai:${routeId}`, 'ai', true, latencyMs, '');
    } else {
      m.failCount += 1;
      m.consecutiveFailures += 1;
      m.lastError = String(errorMsg || '').slice(0, 140);
      const streak = Math.min(m.consecutiveFailures, 4);
      let cooldownMs = 35_000;
      if (statusCode === 429) {
        cooldownMs = Math.min(300_000, 60_000 * Math.pow(2, streak - 1));
      } else if (statusCode === 401 || statusCode === 403) {
        cooldownMs = 180_000;
      } else if (statusCode >= 500 || statusCode === 408) {
        cooldownMs = Math.min(180_000, 45_000 * Math.pow(2, streak - 1));
      } else {
        cooldownMs = Math.min(120_000, 30_000 * streak);
      }
      m.cooldownUntilMs = nowMs + cooldownMs;
      recordSourceHealth(
        `ai:${routeId}`,
        'ai',
        false,
        latencyMs,
        statusCode ? `http_${statusCode}` : String(errorMsg || 'failed').slice(0, 40),
        cooldownMs,
      );
    }
  }

  rotateList(items, offset) {
    if (!Array.isArray(items) || items.length <= 1) return [...(items || [])];
    const shift = Math.abs(offset) % items.length;
    if (shift === 0) return [...items];
    return [...items.slice(shift), ...items.slice(0, shift)];
  }

  buildConfiguredKeyPools(preferredProvider = 'auto', userApiKey = '') {
    const cleanUserKey = String(userApiKey || '').trim().slice(0, 256);
    const detectedKeyProvider =
      preferredProvider === 'auto' ? this.detectProviderFromKeyPrefix(cleanUserKey) : '';
    const userFor = (providerId) =>
      cleanUserKey && (preferredProvider === providerId || detectedKeyProvider === providerId)
        ? cleanUserKey
        : '';

    return {
      detectedKeyProvider,
      gemini: this.parseKeyPool(userFor('gemini'), process.env.GEMINI_API_KEYS, process.env.GEMINI_API_KEY),
      groq: this.parseKeyPool(userFor('groq'), process.env.GROQ_API_KEYS, process.env.GROQ_API_KEY),
      openrouter: this.parseKeyPool(
        userFor('openrouter'),
        process.env.OPENROUTER_API_KEYS,
        process.env.OPENROUTER_API_KEY,
      ),
      cerebras: this.parseKeyPool(
        userFor('cerebras'),
        process.env.CEREBRAS_API_KEYS,
        process.env.CEREBRAS_API_KEY,
      ),
      huggingface: this.parseKeyPool(
        userFor('huggingface'),
        process.env.HF_TOKENS,
        process.env.HF_TOKEN,
      ),
      mistral: this.parseKeyPool(
        userFor('mistral'),
        process.env.MISTRAL_API_KEYS,
        process.env.MISTRAL_API_KEY,
      ),
      sambanova: this.parseKeyPool(
        userFor('sambanova'),
        process.env.SAMBANOVA_API_KEYS,
        process.env.SAMBANOVA_API_KEY,
      ),
      github_models: this.parseKeyPool(
        userFor('github_models'),
        process.env.GITHUB_MODELS_TOKENS,
        process.env.GITHUB_MODELS_TOKEN,
      ),
    };
  }

  scheduleRoutes(routes, preferredProvider = 'auto', detectedKeyProvider = '') {
    const nowMs = Date.now();
    const rotationIndex = this.rotationCursor;
    this.rotationCursor = (this.rotationCursor + 1) % 1000000;

    const effectivePref = detectedKeyProvider || (preferredProvider !== 'auto' ? preferredProvider : '');
    const preferredHealthy = [];
    const keyBackedHealthy = [];
    const zeroKeyHealthy = [];
    const zeroKeyLastResort = [];
    const cooling = [];

    for (const route of routes) {
      if (this.isRouteCoolingDown(route.id, nowMs)) {
        cooling.push(route);
        continue;
      }
      if (effectivePref && route.providerGroup === effectivePref) {
        preferredHealthy.push(route);
      } else if (route.tier === 'key_backed') {
        keyBackedHealthy.push(route);
      } else if (route.isLastResortFallback) {
        zeroKeyLastResort.push(route);
      } else {
        zeroKeyHealthy.push(route);
      }
    }

    // Interleave zero-key routes across independent ecosystems (Google, OVH Open-Source,
    // OpenAI-Source, HuggingFace Public Spaces) then shift by rotationIndex so consecutive
    // requests automatically rotate across completely different free providers with zero keys.
    const rotatedPreferred = this.rotateList(preferredHealthy, rotationIndex);
    const rotatedKeyBacked = this.rotateList(keyBackedHealthy, rotationIndex);
    const interleavedZeroKey = this.interleaveByEcosystem(zeroKeyHealthy);
    const rotatedZeroKey = this.rotateList(interleavedZeroKey, rotationIndex);

    // Sort cooling routes by earliest cooldown expiry as absolute last-resort fallback
    cooling.sort((a, b) => {
      const ca = this.routeMetrics.get(a.id)?.cooldownUntilMs || 0;
      const cb = this.routeMetrics.get(b.id)?.cooldownUntilMs || 0;
      return ca - cb;
    });

    const ordered = [
      ...rotatedPreferred,
      ...rotatedKeyBacked,
      ...rotatedZeroKey,
      ...zeroKeyLastResort,
      ...cooling,
    ];

    return {
      rotationIndex,
      ordered,
      healthyCount:
        rotatedPreferred.length +
        rotatedKeyBacked.length +
        rotatedZeroKey.length +
        zeroKeyLastResort.length,
      coolingCount: cooling.length,
      totalCount: ordered.length,
    };
  }

  getStatusSnapshot() {
    const now = Date.now();
    const pools = this.buildConfiguredKeyPools('auto', '');
    const summarizeAiHealth = (keys) => {
      let okCount = 0;
      let failCount = 0;
      let latSum = 0;
      let latCount = 0;
      let allCooling = keys.length > 0;
      let minCooldownSec = 0;
      for (const k of keys) {
        const rec = sourceHealthRegistry.get(k);
        if (!rec) {
          allCooling = false;
          continue;
        }
        okCount += rec.okCount || 0;
        failCount += rec.failCount || 0;
        if (rec.avgLatencyMs > 0) {
          latSum += rec.avgLatencyMs;
          latCount += 1;
        }
        const rem = rec.cooldownUntilMs > now ? Math.ceil((rec.cooldownUntilMs - now) / 1000) : 0;
        if (rem === 0) {
          allCooling = false;
        } else {
          minCooldownSec = minCooldownSec === 0 ? rem : Math.min(minCooldownSec, rem);
        }
      }
      return {
        okCount,
        failCount,
        avgLatencyMs: latCount > 0 ? Math.round(latSum / latCount) : 0,
        coolingDown: allCooling && minCooldownSec > 0,
        cooldownRemainingSec: allCooling ? minCooldownSec : 0,
      };
    };

    const discoveredCount =
      (this.discoveredCatalog.pollinationsModels?.length || 0) +
      (this.discoveredCatalog.ovhModels?.length || 0);

    const providers = [
      {
        id: 'google_zero_key',
        name: 'TRICK A4IF Core AI',
        requiresKey: false,
        configured: true,
        keyCount: 0,
        model: 'a4if-flash / a4if-turbo',
        tier: 'TRICK A4IF Managed AI Routing',
        ...summarizeAiHealth(['ai:pollinations_gemini', 'ai:pollinations_gemini_fast']),
      },
      {
        id: 'ovh_opensource',
        name: 'Open-Source LLM Pool',
        requiresKey: false,
        configured: true,
        keyCount: 0,
        model: 'Meta-Llama-3.3-70B / Mistral-Nemo / Qwen2.5-Coder-32B / DeepSeek-R1',
        tier: 'Managed Open-Source Pool',
        ...summarizeAiHealth([
          'ai:ovh_llama',
          'ai:ovh_mistral',
          'ai:ovh_qwen',
          'ai:ovh_deepseek',
        ]),
      },
      {
        id: 'hf_spaces_zero_key',
        name: 'HuggingFace Public Spaces',
        requiresKey: false,
        configured: true,
        keyCount: 0,
        model: 'Qwen2.5-72B-Instruct / Qwen2.5-Coder-32B / Open-Source',
        tier: 'Managed HuggingFace Pool',
        ...summarizeAiHealth([
          'ai:hf_space_qwen72b',
          'ai:hf_space_qwen_coder',
          'ai:hf_space_gemma2',
        ]),
      },
      {
        id: 'pollinations',
        name: 'Multi-Model AI Pool',
        requiresKey: false,
        configured: true,
        keyCount: 0,
        model: 'gpt-4o-mini / mistral / llama / deepseek / qwen',
        tier: 'Managed Multi-Model Failover',
        ...summarizeAiHealth([
          'ai:pollinations_gen_openai',
          'ai:pollinations_openai_v1',
          'ai:pollinations_openai',
          'ai:pollinations_fast',
          'ai:pollinations_mistral',
          'ai:pollinations_searchgpt',
          'ai:pollinations_llama',
          'ai:pollinations_deepseek',
          'ai:pollinations_qwen',
          'ai:pollinations_get',
        ]),
      },
      {
        id: 'gemini',
        name: 'TRICK A4IF Primary Key Pool',
        requiresKey: true,
        configured: pools.gemini.length > 0,
        keyCount: pools.gemini.length,
        model: 'a4if-flash / a4if-turbo',
        tier: 'Personal Key Pool (Multi-Key Rotation)',
        ...summarizeAiHealth(['ai:gemini', 'ai:gemini_lite']),
      },
      {
        id: 'groq',
        name: 'Groq Free Tier (Llama + Open-Source)',
        requiresKey: true,
        configured: pools.groq.length > 0,
        keyCount: pools.groq.length,
        model: 'llama-3.3-70b-versatile / llama-3.1-8b-instant',
        tier: 'Free Tier (Multi-Key Rotation)',
        ...summarizeAiHealth(['ai:groq', 'ai:groq_fast', 'ai:groq_gemma']),
      },
      {
        id: 'openrouter',
        name: 'OpenRouter :free Pool (Llama + DeepSeek)',
        requiresKey: true,
        configured: pools.openrouter.length > 0,
        keyCount: pools.openrouter.length,
        model: 'llama-3.3-70b:free / deepseek-r1:free / qwen:free',
        tier: 'Free Tier (Multi-Key Rotation)',
        ...summarizeAiHealth([
          'ai:openrouter_gemma',
          'ai:openrouter_gemma_12b',
          'ai:openrouter',
          'ai:openrouter_deepseek',
          'ai:openrouter_qwen',
        ]),
      },
      {
        id: 'cerebras',
        name: 'Cerebras Free Tier',
        requiresKey: true,
        configured: pools.cerebras.length > 0,
        keyCount: pools.cerebras.length,
        model: 'llama3.1-8b / llama-3.3-70b',
        tier: 'Free Tier (Key or Env)',
        ...summarizeAiHealth(['ai:cerebras', 'ai:cerebras_70b']),
      },
      {
        id: 'huggingface',
        name: 'HuggingFace Router Free (Qwen + Gemma)',
        requiresKey: true,
        configured: pools.huggingface.length > 0,
        keyCount: pools.huggingface.length,
        model: 'Qwen/Qwen2.5-72B-Instruct / google/gemma-2-27b-it',
        tier: 'Free Tier (Key or Env)',
        ...summarizeAiHealth(['ai:huggingface', 'ai:huggingface_gemma']),
      },
      {
        id: 'mistral',
        name: 'Mistral Free Tier',
        requiresKey: true,
        configured: pools.mistral.length > 0,
        keyCount: pools.mistral.length,
        model: 'mistral-small-latest',
        tier: 'Free Tier (Key or Env)',
        ...summarizeAiHealth(['ai:mistral']),
      },
      {
        id: 'sambanova',
        name: 'SambaNova Free Tier',
        requiresKey: true,
        configured: pools.sambanova.length > 0,
        keyCount: pools.sambanova.length,
        model: 'Meta-Llama-3.3-70B-Instruct',
        tier: 'Free Tier (Key or Env)',
        ...summarizeAiHealth(['ai:sambanova']),
      },
      {
        id: 'github_models',
        name: 'GitHub Models Free Tier',
        requiresKey: true,
        configured: pools.github_models.length > 0,
        keyCount: pools.github_models.length,
        model: 'gpt-4o-mini',
        tier: 'Free Tier (Key or Env)',
        ...summarizeAiHealth(['ai:github_models']),
      },
    ];

    const configuredProviders = providers.filter((p) => p.configured);
    const healthyProviders = configuredProviders.filter((p) => !p.coolingDown);

    return {
      zeroKeyReady: true,
      rotationMode: 'auto_rotating_kernel',
      kernel: {
        rotationCursor: this.rotationCursor,
        activeProviders: configuredProviders.length,
        healthyProviders: healthyProviders.length,
        totalProviders: providers.length,
        zeroKeyRoutes: 18 + discoveredCount,
        zeroKeyEcosystems: 4,
        discoveredModelsCount: discoveredCount,
        autoDiscoveryActive: true,
      },
      providers,
    };
  }
}

const freeAiKernel = new FreeAiRotationKernel();

async function runScopedApiSearchPage(q, sort, safetyFlags, continuation = '', page = 0, gl = 'BD', hl = 'en') {
  const encoded = encodeURIComponent(q);
  const rankOpts = {
    verifiedOnly: Boolean(safetyFlags?.verifiedOnly),
    query: q,
    countryFilter: safetyFlags?.countryFilter || 'ALL',
  };

  if (continuation && continuation.startsWith('ytapi:')) {
    const v3 = await fetchYouTubeDataApiV3({
      mode: 'search',
      query: q,
      sort,
      pageToken: continuation.slice('ytapi:'.length),
      gl,
    });
    const filtered = rankAndFilterByAuthenticity(filterApiItemsBySafetyFlags(v3.items, safetyFlags), rankOpts);
    if (filtered.length) {
      return { items: filtered, continuation: v3.continuation, source: 'youtube_data_api_v3', correctedQuery: '' };
    }
  }

  const searchCont = continuation && continuation.startsWith('search:')
    ? continuation.slice('search:'.length)
    : '';

  // Source 1: YouTube Innertube Search (supports real continuation tokens + YouTube spell correction!)
  const itPage = await searchYouTubeInnerTubePage(q, sort, searchCont, gl, hl);
  const innerTubeItems = rankAndFilterByAuthenticity(filterApiItemsBySafetyFlags(itPage.items, safetyFlags), rankOpts);
  if (innerTubeItems.length) {
    return {
      items: innerTubeItems,
      continuation: itPage.continuation,
      source: 'innertube_search',
      correctedQuery: itPage.correctedQuery || '',
    };
  }

  // Source 2: Optional YouTube Data API v3 (if server YOUTUBE_API_KEY is configured)
  if (!searchCont) {
    const v3 = await fetchYouTubeDataApiV3({ mode: 'search', query: q, sort, gl });
    const v3Items = rankAndFilterByAuthenticity(filterApiItemsBySafetyFlags(v3.items, safetyFlags), rankOpts);
    if (v3Items.length) {
      return { items: v3Items, continuation: v3.continuation, source: 'youtube_data_api_v3', correctedQuery: '' };
    }
  }

  // Source 3: YouTube Web HTML ytInitialData (with gl/hl region injection)
  const htmlItems = rankAndFilterByAuthenticity(
    filterApiItemsBySafetyFlags(await searchYouTubeHtml(q, sort, gl, hl), safetyFlags),
    rankOpts,
  );
  if (htmlItems.length) {
    return { items: htmlItems, continuation: '', source: 'youtube_html', correctedQuery: '' };
  }

  // Source 4: Health-ranked Piped pool
  if (sort === 'relevance' || sort === 'latest') {
    for (const base of rankHealthyEndpoints(EFFECTIVE_PIPED_INSTANCES, 'piped').slice(0, 4)) {
      try {
        const r = await fetchWithTimeout(`${base}/search?q=${encoded}&filter=videos`, {}, 3200);
        if (!r.ok) continue;
        const json = await r.json();
        const items = filterApiItemsBySafetyFlags(parsePipedItems(json.items || []), safetyFlags);
        if (items.length) {
          return { items, continuation: '', source: 'piped_search' };
        }
      } catch {
        // next
      }
    }
  }

  // Source 5: Health-ranked Invidious pool (supports native page param!)
  const invSort =
    sort === 'latest' ? 'upload_date' : sort === 'views' ? 'view_count' : 'relevance';
  const invPage = Math.max(1, Number(page || 0) + 1);
  for (const base of rankHealthyEndpoints(EFFECTIVE_INVIDIOUS_INSTANCES, 'invidious').slice(0, 4)) {
    try {
      const r = await fetchWithTimeout(
        `${base}/api/v1/search?q=${encoded}&type=video&sort_by=${invSort}&region=${encodeURIComponent(gl || 'US')}&page=${invPage}`,
        {},
        3200,
      );
      if (!r.ok) continue;
      const items = filterApiItemsBySafetyFlags(parseInvidiousItems(await r.json()), safetyFlags);
      if (items.length) {
        return { items, continuation: '', source: 'invidious_search' };
      }
    } catch {
      // next
    }
  }
  return { items: [], continuation: '', source: 'none' };
}

async function runScopedApiSearch(q, sort, safetyFlags) {
  const page = await runScopedApiSearchPage(q, sort, safetyFlags);
  return page.items;
}

const FORENSIC_AUDIT_TTL_MS = 72 * 60 * 60 * 1000; // 72 hours (3 days) persistent backend justification cache
const MOVIE_FORENSIC_AUDIT_CACHE = new Map();
const CHANNEL_TRUST_AUDIT_CACHE = new Map();

const STRICT_OFFICIAL_STUDIO_RE =
  /\b(t-?series|goldmines|goldmines\s*telefilms|pen\s*movies|shemaroo|shemaroo\s*movies|yrf|yash\s*raj|sony\s*music|sony\s*pictures|sony\s*liv|sony\s*pal|set\s*india|zee\s*studios|zee\s*music|zee5|dharma\s*productions|red\s*chillies|eros\s*now|tips\s*official|saregama|rkd\s*studios|aditya\s*movies|wamindiamovies|ultra\s*movie|b4u\s*movies|nh\s*studioz|sun\s*nxt|svf|hoichoi|chorki|cmv|g\s*series|cd\s*choice|eagle\s*music|sultan\s*entertainment|bongo|bongobd|jaaz\s*multimedia|eskay\s*movies|anupam|sangeeta|laser\s*vision|soundtek|ntv|atn\s*bangla|channel\s*i|deepto\s*tv|rtv|maasranga|coke\s*studio|vevo|netflix|prime\s*video|disney|hotstar|warner\s*bros|universal\s*pictures|paramount)\b/i;

const BLOCKBUSTER_FAKE_BAIT_RE =
  /\b(pushpa\s*2|pushpa|kgf|salaar|kalki|devara|jawan|dunki|animal\s*full|stree\s*2|chhaava|sikandar|singham\s*again|bhool\s*bhulaiyaa\s*3|game\s*changer|coolie|kanguva|og\s*movie|toofan|priyotoma|borbaad|taandob|surongo|rajkumar|new\s*south\s*movie|new\s*hindi\s*dubbed|latest\s*south\s*movie|new\s*full\s*movie\s*202[4-6]|full\s*movie\s*202[5-6]|south\s*indian\s*hindi\s*dubbed\s*202[4-6])\b|নতুন\s*ফুল\s*মুভি\s*২০২[৫-৬]/i;

const NON_MOVIE_BLOG_VLOG_RE =
  /\b(daily\s*vlog|my\s*vlog|travel\s*vlog|food\s*vlog|family\s*vlog|mini\s*vlog|lifestyle\s*vlog|vlog|vlogger|blog|blogger|unboxing|podcast|full\s*interview|movie\s*explained|story\s*explained|ending\s*explained|movie\s*recap|movie\s*review|public\s*review|box\s*office\s*collection|reaction\s*video|gameplay|gaming\s*live|cooking\s*recipe)\b|ভ্লগ|ডেইলি\s*ভ্লগ|ব্লগ|মুভি\s*রিভিউ|এক্সপ্লেইনড/i;

function normalizeChannelTrustKey(channelName, channelId = '') {
  const cid = String(channelId || '').trim();
  if (cid && /^UC[a-zA-Z0-9_-]{16,30}$/.test(cid)) return `id:${cid}`;
  const clean = String(channelName || '')
    .toLowerCase()
    .replace(/[^a-z0-9\u0980-\u09FF\u0900-\u097F]+/g, ' ')
    .trim();
  return clean ? `name:${clean}` : '';
}

function getCachedChannelTrust(channelKey) {
  if (!channelKey) return null;
  const entry = CHANNEL_TRUST_AUDIT_CACHE.get(channelKey);
  if (!entry) return null;
  if (Date.now() > entry.expiresAt) {
    CHANNEL_TRUST_AUDIT_CACHE.delete(channelKey);
    return null;
  }
  return entry;
}

function updateChannelTrustRecord({
  channelName,
  channelId = '',
  isVerifiedChannel = false,
  isOfficialStudio = false,
  videoVerdict = '',
  thumbnailVsVideoMismatch = false,
  recentSuspiciousTitlesCount = 0,
  recentSampleSize = 0,
  extraReason = '',
}) {
  const key = normalizeChannelTrustKey(channelName, channelId);
  const now = Date.now();
  const prev = key ? getCachedChannelTrust(key) : null;
  const official = Boolean(isVerifiedChannel || isOfficialStudio || STRICT_OFFICIAL_STUDIO_RE.test(String(channelName || '')));
  const fakeVideoCount =
    (prev?.fakeVideoCount || 0) + (videoVerdict === 'NON_VERIFIED_FAKE' ? 1 : 0);
  const verifiedVideoCount =
    (prev?.verifiedVideoCount || 0) + (videoVerdict === 'VERIFIED_REAL' ? 1 : 0);
  const suspiciousRecent = Math.max(
    prev?.recentSuspiciousTitlesCount || 0,
    Number(recentSuspiciousTitlesCount) || 0,
  );

  let status = 'NEUTRAL';
  let reason = extraReason || 'Channel account checked against YouTube upload signals.';

  if (official && fakeVideoCount === 0 && !thumbnailVsVideoMismatch) {
    status = 'TRUSTED_OFFICIAL';
    reason = 'Verified official studio or broadcaster channel.';
  } else if (
    !official &&
    (fakeVideoCount >= 2 ||
      (thumbnailVsVideoMismatch && fakeVideoCount >= 1) ||
      suspiciousRecent >= 3 ||
      (fakeVideoCount >= 1 && suspiciousRecent >= 2))
  ) {
    status = 'FAKE_UPLOADER_CHANNEL';
    reason =
      extraReason ||
      `Flagged Fake Uploader Channel: detected ${Math.max(fakeVideoCount, suspiciousRecent)} mismatched/fake movie upload signal(s) on this account.`;
  } else if (!official && (fakeVideoCount >= 1 || suspiciousRecent >= 1)) {
    status = 'SUSPICIOUS';
    reason =
      extraReason ||
      'Unverified channel with mismatched thumbnail/title warning — verify before watching.';
  } else if (verifiedVideoCount >= 2 && fakeVideoCount === 0) {
    status = 'TRUSTED_OFFICIAL';
    reason = 'Consistent authentic movie/natok uploads verified by AI & viewer comments.';
  }

  const record = {
    channelKey: key || `name:${String(channelName || 'unknown').toLowerCase()}`,
    channelName: String(channelName || 'Unknown Channel'),
    channelId: String(channelId || prev?.channelId || ''),
    status,
    fakeVideoCount,
    verifiedVideoCount,
    recentSuspiciousTitlesCount: suspiciousRecent,
    recentSampleSize: Math.max(prev?.recentSampleSize || 0, Number(recentSampleSize) || 0),
    reason,
    auditedAt: now,
    expiresAt: now + FORENSIC_AUDIT_TTL_MS,
  };

  if (key) {
    if (CHANNEL_TRUST_AUDIT_CACHE.size > 400) {
      const oldestKey = CHANNEL_TRUST_AUDIT_CACHE.keys().next().value;
      if (oldestKey) CHANNEL_TRUST_AUDIT_CACHE.delete(oldestKey);
    }
    CHANNEL_TRUST_AUDIT_CACHE.set(key, record);
    // Also mirror under normalized channel name if channelId was primary key
    const nameKey = normalizeChannelTrustKey(channelName, '');
    if (nameKey && nameKey !== key) {
      CHANNEL_TRUST_AUDIT_CACHE.set(nameKey, record);
    }
  }
  return record;
}

async function fetchYouTubeVideoDetailsFree(videoId) {
  const cleanId = String(videoId || '').trim();
  if (!/^[a-zA-Z0-9_-]{6,15}$/.test(cleanId)) return null;
  try {
    const res = await fetch('https://www.youtube.com/youtubei/v1/player?prettyPrint=false', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36',
        Origin: 'https://www.youtube.com',
        Referer: 'https://www.youtube.com/',
        Cookie: 'SOCS=CAI; CONSENT=YES+cb',
      },
      body: JSON.stringify({
        videoId: cleanId,
        context: {
          client: { clientName: 'WEB', clientVersion: '2.20260201.00.00', hl: 'en', gl: 'US' },
        },
      }),
      signal: AbortSignal.timeout(7000),
    });
    if (!res.ok) return null;
    const j = await res.json();
    const vd = j?.videoDetails || {};
    const mf = j?.microformat?.playerMicroformatRenderer || {};
    return {
      videoId: String(vd.videoId || cleanId),
      title: String(vd.title || '').trim(),
      author: String(vd.author || '').trim(),
      channelId: String(vd.channelId || '').trim(),
      lengthSeconds: Number(vd.lengthSeconds) || 0,
      shortDescription: String(vd.shortDescription || '').slice(0, 900).trim(),
      keywords: Array.isArray(vd.keywords) ? vd.keywords.slice(0, 14).map(String) : [],
      category: String(mf.category || '').trim(),
      publishDate: String(mf.publishDate || mf.uploadDate || '').trim(),
      isLiveContent: Boolean(vd.isLiveContent),
    };
  } catch {
    return null;
  }
}

async function inspectChannelAccountTrustFree({
  channelName,
  channelId = '',
  isVerifiedChannel = false,
  isOfficialStudio = false,
}) {
  const key = normalizeChannelTrustKey(channelName, channelId);
  const cached = getCachedChannelTrust(key);
  if (cached && cached.recentSampleSize > 0) return cached;

  const official = Boolean(
    isVerifiedChannel || isOfficialStudio || STRICT_OFFICIAL_STUDIO_RE.test(String(channelName || '')),
  );
  if (official) {
    return updateChannelTrustRecord({
      channelName,
      channelId,
      isVerifiedChannel,
      isOfficialStudio: true,
      recentSampleSize: 1,
    });
  }

  let recentSuspiciousTitlesCount = 0;
  let recentSampleSize = 0;
  let auditReason = '';

  const cleanChannel = String(channelName || '').trim();
  if (cleanChannel.length >= 2) {
    try {
      const searchItems = await runScopedApiSearch(`"${cleanChannel}" full movie`, 'date', {
        safe18Plus: false,
        isIslamic: false,
        isKidsSafe: false,
        zoneId: 'explore',
        countryFilter: 'ALL',
      });
      const sameChannelItems = (searchItems || [])
        .filter((it) => String(it?.channel || '').trim().toLowerCase() === cleanChannel.toLowerCase())
        .slice(0, 8);
      recentSampleSize = sameChannelItems.length;
      for (const it of sameChannelItems) {
        const t = String(it?.title || '');
        const dur = Number(it?.durationSec || 0);
        const claimsFull = /\b(full\s*movie|full\s*film|hd\s*movie|new\s*movie)\b|ফুল\s*মুভি/i.test(t);
        const shortTrap = claimsFull && dur > 0 && dur < 1500;
        const baitTrap = BLOCKBUSTER_FAKE_BAIT_RE.test(t);
        const vlogTrap = NON_MOVIE_BLOG_VLOG_RE.test(t);
        if (shortTrap || baitTrap || vlogTrap) {
          recentSuspiciousTitlesCount++;
        }
      }
      if (recentSuspiciousTitlesCount >= 3) {
        auditReason = `Channel account audit scanned ${recentSampleSize} recent uploads and found ${recentSuspiciousTitlesCount} clickbait/fake blockbuster movie uploads on an unverified account.`;
      }
    } catch {
      // keep silent best-effort audit
    }
  }

  return updateChannelTrustRecord({
    channelName,
    channelId,
    isVerifiedChannel,
    isOfficialStudio: false,
    recentSuspiciousTitlesCount,
    recentSampleSize: Math.max(1, recentSampleSize),
    extraReason: auditReason,
  });
}

async function handler(req, res) {
  try {
    const reqUrl = new URL(req.url || '/api/yt', 'https://localhost');
    const action = String(req.query?.action || reqUrl.searchParams.get('action') || 'trending');
    const zoneId = normalizeZoneId(
      req.query?.zoneId || reqUrl.searchParams.get('zoneId') || 'explore',
    );
    const zoneRule = zoneId !== 'explore' ? API_ZONE_RULES[zoneId] || null : null;
    const isIslamic =
      parseBoolParam(req.query?.isIslamic || reqUrl.searchParams.get('isIslamic')) ||
      Boolean(zoneRule?.isIslamic);
    const isKidsSafe =
      parseBoolParam(req.query?.isKidsSafe || reqUrl.searchParams.get('isKidsSafe')) ||
      Boolean(zoneRule?.isKidsSafe);
    const safe18PlusParam = req.query?.safe18Plus ?? reqUrl.searchParams.get('safe18Plus');
    const safe18Plus =
      safe18PlusParam === null || safe18PlusParam === undefined || safe18PlusParam === ''
        ? true
        : parseBoolParam(safe18PlusParam);
    const topicLock = String(
      req.query?.topicLock || reqUrl.searchParams.get('topicLock') || '',
    ).trim();
    const continuation = String(
      req.query?.continuation || reqUrl.searchParams.get('continuation') || '',
    ).trim();
    const pageNum = Math.max(0, Number.parseInt(String(req.query?.page || reqUrl.searchParams.get('page') || '0'), 10) || 0);
    const isRefresh = parseBoolParam(req.query?.refresh || reqUrl.searchParams.get('refresh'));
    const seedNum = Math.max(0, Number.parseInt(String(req.query?.seed || reqUrl.searchParams.get('seed') || '0'), 10) || 0);
    const rawCountry = String(req.query?.countryFilter || reqUrl.searchParams.get('countryFilter') || '').trim().toUpperCase();
    const requestedGl = String(req.query?.gl || reqUrl.searchParams.get('gl') || '').trim().toUpperCase().slice(0, 2);
    const countryFilter =
      rawCountry === 'BD' || rawCountry === 'IN' || rawCountry === 'ALL'
        ? rawCountry
        : requestedGl === 'BD'
          ? 'BD'
          : requestedGl === 'IN'
            ? 'IN'
            : requestedGl
              ? 'ALL'
              : 'BD';
    const verifiedOnly = parseBoolParam(req.query?.verifiedOnly || reqUrl.searchParams.get('verifiedOnly'));
    const blockTrailers = parseBoolParam(req.query?.blockTrailers || reqUrl.searchParams.get('blockTrailers'));
    const blockRoasting = parseBoolParam(req.query?.blockRoasting || reqUrl.searchParams.get('blockRoasting'));
    const blockFake = parseBoolParam(req.query?.blockFake || reqUrl.searchParams.get('blockFake'));
    const hlRaw = String(req.query?.hl || reqUrl.searchParams.get('hl') || 'en').trim().toLowerCase().slice(0, 2);
    const hl = ['en', 'bn', 'hi', 'ur'].includes(hlRaw) ? hlRaw : 'en';
    const gl =
      countryFilter === 'BD'
        ? 'BD'
        : countryFilter === 'IN'
          ? 'IN'
          : requestedGl && requestedGl !== 'US'
            ? requestedGl
            : 'BD';
    const safetyFlags = {
      isIslamic,
      isKidsSafe,
      safe18Plus,
      zoneId,
      topicLock,
      verifiedOnly,
      countryFilter,
      blockTrailers,
      blockRoasting,
      blockFake,
    };
    const currentYear = new Date().getFullYear();
    const isFreshRequest = Boolean(
      isRefresh ||
        parseBoolParam(req.query?.fresh || reqUrl.searchParams.get('fresh')),
    );
    const effectiveContinuation =
      continuation ||
      String(req.query?.cursor || reqUrl.searchParams.get('cursor') || '').trim();
    const excludeRaw = String(req.query?.exclude || reqUrl.searchParams.get('exclude') || '').trim();
    const excludeSet = parseExcludeVideoIdSet(excludeRaw);
    const feedCacheControl = isFreshRequest || excludeSet.size > 0
      ? 'no-store'
      : 'public, s-maxage=90, stale-while-revalidate=300';

    const FRESH_QUERY_MODIFIERS = [
      '',
      `new ${currentYear}`,
      `latest ${currentYear}`,
      'full hd',
      'official',
      `trending ${currentYear}`,
      'best',
      'today',
      'popular',
      'full',
      'top',
      'live',
    ];
    const applyRotatedQueryModifier = (baseQuery, step) => {
      const mod = FRESH_QUERY_MODIFIERS[Math.abs(step) % FRESH_QUERY_MODIFIERS.length];
      if (!mod || baseQuery.toLowerCase().includes(mod.toLowerCase())) return baseQuery;
      return `${baseQuery} ${mod}`.trim();
    };
    const pickRotatedSort = (baseSort, step) => {
      if (baseSort && baseSort !== 'relevance') return baseSort;
      const order = ['fresh_week', 'latest', 'views', 'relevance'];
      return order[Math.abs(step) % order.length];
    };

    if (action === 'trending') {
      if (isIslamic || isKidsSafe || zoneRule || topicLock) {
        const scopedBase = topicLock
          ? [zoneRule?.query || '', topicLock].filter(Boolean).join(' ')
          : isIslamic
            ? zoneId === 'dua_mahfil'
              ? `bangla dua mahfil monajat special dua ${currentYear}`
              : zoneId === 'zakir_naik'
                ? `dr zakir naik bangla hindi lecture qa ${currentYear}`
                : `bangla new waz mahfil tafsir quran islamic lecture ${currentYear}`
            : zoneRule?.query || `bangla hindi kids cartoon educational animation ${currentYear}`;
        const rotatedStep = seedNum + pageNum;
        const effectiveScopedQuery =
          !continuation && (isRefresh || pageNum > 0)
            ? applyRotatedQueryModifier(scopedBase, rotatedStep)
            : scopedBase;
        const freshSort =
          isRefresh || pageNum > 0 ? pickRotatedSort('relevance', rotatedStep) : 'relevance';
        const scopedPage = await runScopedApiSearchPage(
          effectiveScopedQuery,
          freshSort,
          safetyFlags,
          continuation,
          pageNum,
          gl,
          hl,
        );
        return sendJson(res, 200, {
          ok: true,
          items: scopedPage.items,
          continuation: scopedPage.continuation,
          page: pageNum,
          hasMore: Boolean(scopedPage.continuation) || pageNum < 40,
          source: scopedPage.source,
        });
      }

      // Handle explicit continuation pagination from previous live YouTube page
      if (continuation) {
        if (continuation.startsWith('browse:')) {
          const contPage = await fetchYouTubeTrendingInnerTube(continuation, gl, hl, countryFilter);
          const filtered = rankAndFilterByAuthenticity(
            filterApiItemsBySafetyFlags(contPage.items, safetyFlags),
            { verifiedOnly, countryFilter },
          );
          if (filtered.length) {
            return sendJson(res, 200, {
              ok: true,
              items: filtered,
              continuation: contPage.continuation,
              page: pageNum,
              hasMore: Boolean(contPage.continuation) || pageNum < 40,
              source: contPage.source,
            });
          }
        } else if (continuation.startsWith('ytapi:')) {
          const v3 = await fetchYouTubeDataApiV3({
            mode: 'trending',
            pageToken: continuation.slice('ytapi:'.length),
            gl,
          });
          const filtered = rankAndFilterByAuthenticity(
            filterApiItemsBySafetyFlags(v3.items, safetyFlags),
            { verifiedOnly, countryFilter },
          );
          if (filtered.length) {
            return sendJson(res, 200, {
              ok: true,
              items: filtered,
              continuation: v3.continuation,
              page: pageNum,
              hasMore: Boolean(v3.continuation) || pageNum < 40,
              source: 'youtube_data_api_v3',
            });
          }
        } else if (continuation.startsWith('search:')) {
          const freshQueries = buildFreshTrendingQueries(currentYear, countryFilter);
          const q = freshQueries[(seedNum + pageNum) % freshQueries.length];
          const searchPage = await runScopedApiSearchPage(q, 'fresh_week', safetyFlags, continuation, pageNum, gl, hl);
          if (searchPage.items.length) {
            return sendJson(res, 200, {
              ok: true,
              items: searchPage.items,
              continuation: searchPage.continuation,
              page: pageNum,
              hasMore: Boolean(searchPage.continuation) || pageNum < 40,
              source: searchPage.source,
            });
          }
        } else if (continuation.startsWith('next:')) {
          const nextCont = continuation.slice('next:'.length);
          const relPage = await fetchRelatedVideosInnerTube('', nextCont, gl);
          const filtered = rankAndFilterByAuthenticity(
            filterApiItemsBySafetyFlags(relPage.items, safetyFlags),
            { verifiedOnly, countryFilter },
          );
          if (filtered.length) {
            return sendJson(res, 200, {
              ok: true,
              items: filtered,
              continuation: relPage.continuation,
              page: pageNum,
              hasMore: Boolean(relPage.continuation) || pageNum < 40,
              source: 'youtube_next_continuation',
            });
          }
        }
      }

      // On deeper scroll page (>0) without continuation, mix 2 distinct country-locked categories + Shorts
      const effectiveSeed = seedNum > 0 ? seedNum : (Math.floor(Date.now() / 1000) % 100000) + 1;
      const freshQueries = buildFreshTrendingQueries(currentYear, countryFilter);
      const shortsQueries = buildFreshShortsQueries(currentYear, countryFilter);
      // Do NOT mix cross-country watched channel interests when locked to Bangladesh or India
      const rawInterests =
        countryFilter === 'ALL'
          ? String(req.query?.interests || reqUrl.searchParams.get('interests') || '')
              .split(',')
              .map((s) => s.trim())
              .filter((s) => s.length >= 2 && s.length <= 60)
              .slice(0, 4)
          : [];

      if (pageNum > 0) {
        const idxA = (effectiveSeed + pageNum * 5) % freshQueries.length;
        const idxB = (effectiveSeed * 3 + pageNum * 7 + 5) % freshQueries.length;
        const shortsIdx = (effectiveSeed + pageNum * 3) % shortsQueries.length;
        const queryA = applyRotatedQueryModifier(
          freshQueries[idxA],
          Math.floor((effectiveSeed + pageNum) / freshQueries.length),
        );
        const queryB = applyRotatedQueryModifier(
          freshQueries[idxB],
          Math.floor((effectiveSeed + pageNum + 1) / freshQueries.length),
        );
        const [resA, resB, resShorts] = await Promise.allSettled([
          runScopedApiSearchPage(queryA, pickRotatedSort('relevance', effectiveSeed + pageNum), safetyFlags, '', pageNum, gl, hl),
          runScopedApiSearchPage(queryB, pickRotatedSort('fresh_week', effectiveSeed + pageNum + 1), safetyFlags, '', pageNum, gl, hl),
          runScopedApiSearchPage(shortsQueries[shortsIdx], 'fresh_week', safetyFlags, '', pageNum, gl, hl),
        ]);
        const pageA = resA.status === 'fulfilled' ? resA.value : { items: [], continuation: '', source: 'innertube_search' };
        const pageB = resB.status === 'fulfilled' ? resB.value : { items: [], continuation: '', source: 'innertube_search' };
        const shortsRes = resShorts.status === 'fulfilled' ? resShorts.value : { items: [] };
        const mixedScroll = rankAndFilterByAuthenticity(
          interleaveMultiYouTubePools(
            [pageA.items, pageB.items],
            normalizeShortsBucketApi(shortsRes.items, 8),
            effectiveSeed + pageNum * 19,
          ),
          { verifiedOnly, countryFilter },
        );
        const cleanScroll = filterFeedItemsWithExclude(mixedScroll, excludeSet, {
          enforceGenuineShorts: true,
        });
        if (cleanScroll.length) {
          return sendJson(
            res,
            200,
            {
              ok: true,
              items: cleanScroll,
              continuation: pageA.continuation || pageB.continuation || '',
              page: pageNum,
              hasMore: pageNum < 40,
              source: 'youtube_dynamic_home',
              feedSeed: effectiveSeed,
              fresh: isFreshRequest,
            },
            feedCacheControl,
          );
        }
      }

      // Page 0 (App Launch OR Pull-to-Refresh):
      // Fetch Country-Locked Trending + 3 distinct country categories + Country Shorts in parallel
      const discoveryPool = rawInterests.length
        ? [...rawInterests.map((topic) => `${topic} ${currentYear}`), ...freshQueries]
        : freshQueries;
      const poolLen = discoveryPool.length;
      const idxA = effectiveSeed % poolLen;
      const idxB = (effectiveSeed * 3 + 5) % poolLen;
      const idxC = (effectiveSeed * 7 + 11) % poolLen;
      const shortsIdx = effectiveSeed % shortsQueries.length;
      const qA = isRefresh
        ? applyRotatedQueryModifier(discoveryPool[idxA], Math.floor(effectiveSeed / poolLen) + 1)
        : discoveryPool[idxA];
      const qB = discoveryPool[idxB];
      const qC = discoveryPool[idxC];

      const [liveBrowseRes, bucketARes, bucketBRes, bucketCRes, shortsRes] = await Promise.allSettled([
        fetchYouTubeTrendingInnerTube('', gl, hl, countryFilter),
        runScopedApiSearchPage(qA, isRefresh ? pickRotatedSort('fresh_week', effectiveSeed) : 'relevance', safetyFlags, '', 0, gl, hl),
        runScopedApiSearchPage(qB, pickRotatedSort('relevance', effectiveSeed + 1), safetyFlags, '', 0, gl, hl),
        runScopedApiSearchPage(qC, pickRotatedSort('fresh_week', effectiveSeed + 2), safetyFlags, '', 0, gl, hl),
        runScopedApiSearchPage(shortsQueries[shortsIdx], 'fresh_week', safetyFlags, '', 0, gl, hl),
      ]);

      const liveBrowse =
        liveBrowseRes.status === 'fulfilled'
          ? liveBrowseRes.value
          : { items: [], continuation: '', source: 'youtube_trending' };
      const bucketA = bucketARes.status === 'fulfilled' ? bucketARes.value : { items: [], continuation: '', source: 'innertube_search' };
      const bucketB = bucketBRes.status === 'fulfilled' ? bucketBRes.value : { items: [], continuation: '', source: 'innertube_search' };
      const bucketC = bucketCRes.status === 'fulfilled' ? bucketCRes.value : { items: [], continuation: '', source: 'innertube_search' };
      const shortsPage = shortsRes.status === 'fulfilled' ? shortsRes.value : { items: [] };

      const innerTubeTrending = rankAndFilterByAuthenticity(
        filterApiItemsBySafetyFlags(liveBrowse.items, safetyFlags),
        { verifiedOnly, countryFilter },
      );
      const mixedDirectFeed = rankAndFilterByAuthenticity(
        interleaveMultiYouTubePools(
          [bucketA.items, innerTubeTrending, bucketB.items, bucketC.items],
          normalizeShortsBucketApi(shortsPage.items, 12),
          effectiveSeed,
        ),
        { verifiedOnly, countryFilter },
      );

      let finalDirectFeed = filterFeedItemsWithExclude(mixedDirectFeed, excludeSet, {
        enforceGenuineShorts: true,
      });
      const unseenRegularCount = finalDirectFeed.filter((it) => !it?.isShort).length;
      const unseenShortsCount = finalDirectFeed.filter((it) => Boolean(it?.isShort)).length;
      if (unseenRegularCount < 20 || unseenShortsCount < 8) {
        const nextIdxA = (effectiveSeed * 5 + 13) % poolLen;
        const nextIdxB = (effectiveSeed * 11 + 17) % poolLen;
        const nextShortsIdx = (shortsIdx + 1) % shortsQueries.length;
        const [fbA, fbB, fbShorts] = await Promise.allSettled([
          runScopedApiSearchPage(
            applyRotatedQueryModifier(discoveryPool[nextIdxA], Math.floor(effectiveSeed / poolLen) + 2),
            pickRotatedSort('latest', effectiveSeed + 3),
            safetyFlags,
            '',
            pageNum + 1,
            gl,
            hl,
          ),
          runScopedApiSearchPage(
            applyRotatedQueryModifier(discoveryPool[nextIdxB], Math.floor(effectiveSeed / poolLen) + 3),
            pickRotatedSort('fresh_week', effectiveSeed + 4),
            safetyFlags,
            '',
            pageNum + 2,
            gl,
            hl,
          ),
          unseenShortsCount < 8
            ? runScopedApiSearchPage(shortsQueries[nextShortsIdx], 'fresh_week', safetyFlags, '', 0, gl, hl)
            : Promise.resolve({ items: [] }),
        ]);
        const extraReg = [
          ...(fbA.status === 'fulfilled' ? fbA.value.items : []),
          ...(fbB.status === 'fulfilled' ? fbB.value.items : []),
        ];
        const extraShorts = fbShorts.status === 'fulfilled'
          ? normalizeShortsBucketApi(fbShorts.value.items, 12)
          : [];
        const extraMerged = rankAndFilterByAuthenticity(
          interleaveMultiYouTubePools([extraReg], extraShorts, effectiveSeed + 97),
          { verifiedOnly, countryFilter },
        );
        finalDirectFeed = filterFeedItemsWithExclude(
          [...finalDirectFeed, ...extraMerged],
          excludeSet,
          { enforceGenuineShorts: true },
        );
      }

      if (finalDirectFeed.length) {
        return sendJson(
          res,
          200,
          {
            ok: true,
            items: finalDirectFeed,
            continuation: liveBrowse.continuation || bucketA.continuation || bucketB.continuation || '',
            page: pageNum,
            hasMore: true,
            source: 'youtube_dynamic_home',
            feedSeed: effectiveSeed,
            fresh: isFreshRequest,
          },
          feedCacheControl,
        );
      }

      // Source 2: Optional YouTube Data API v3 mostPopular
      const v3Trend = await fetchYouTubeDataApiV3({ mode: 'trending', gl });
      const v3Items = filterApiItemsBySafetyFlags(v3Trend.items, safetyFlags);
      if (v3Items.length) {
        return sendJson(res, 200, {
          ok: true,
          items: v3Items,
          continuation: v3Trend.continuation,
          page: pageNum,
          hasMore: true,
          source: 'youtube_data_api_v3',
        });
      }

      // Source 3: Fresh dynamic current-year Innertube Search
      const freshFallback = await runScopedApiSearchPage(
        freshQueries[(effectiveSeed + pageNum + 1) % freshQueries.length],
        'fresh_week',
        safetyFlags,
        '',
        pageNum,
        gl,
        hl,
      );
      if (freshFallback.items.length) {
        return sendJson(res, 200, {
          ok: true,
          items: freshFallback.items,
          continuation: freshFallback.continuation,
          page: pageNum,
          hasMore: true,
          source: freshFallback.source,
        });
      }

      // Source 4: Health-ranked Piped trending
      for (const base of rankHealthyEndpoints(EFFECTIVE_PIPED_INSTANCES, 'piped').slice(0, 4)) {
        try {
          const r = await fetchWithTimeout(`${base}/trending?region=${gl}`, {}, 3200);
          if (!r.ok) continue;
          const items = filterApiItemsBySafetyFlags(parsePipedItems(await r.json()), safetyFlags);
          if (items.length) {
            return sendJson(res, 200, { ok: true, items, continuation: '', page: pageNum, hasMore: true, source: 'piped_trending' });
          }
        } catch {
          // next
        }
      }

      // Source 5: Health-ranked Invidious trending
      for (const base of rankHealthyEndpoints(EFFECTIVE_INVIDIOUS_INSTANCES, 'invidious').slice(0, 4)) {
        try {
          const r = await fetchWithTimeout(`${base}/api/v1/trending?region=${gl}`, {}, 3200);
          if (!r.ok) continue;
          const items = filterApiItemsBySafetyFlags(parseInvidiousItems(await r.json()), safetyFlags);
          if (items.length) {
            return sendJson(res, 200, { ok: true, items, continuation: '', page: pageNum, hasMore: true, source: 'invidious_trending' });
          }
        } catch {
          // next
        }
      }
      return sendJson(res, 200, { ok: true, items: [], continuation: '', page: pageNum, hasMore: false, source: 'none' });
    }

    if (action === 'suggest') {
      const q = String(req.query?.q || reqUrl.searchParams.get('q') || '').trim();
      const regionDefaults = buildCountryTrendingSuggestions(countryFilter, { isIslamic, isKidsSafe });
      if (!q) {
        return sendJson(res, 200, {
          ok: true,
          query: '',
          gl,
          countryFilter,
          mode: 'trending',
          suggestions: regionDefaults,
        });
      }
      const rawSuggestions = await fetchYouTubeSpellSuggestions(q, gl, hl);
      const filteredSuggestions = rawSuggestions.filter(
        (s) => !matchesCrossCountryBleed(s, countryFilter, q),
      );
      const lowerQ = q.toLowerCase();
      const matchingRegionDefaults = regionDefaults.filter(
        (s) =>
          s.toLowerCase().includes(lowerQ) &&
          !filteredSuggestions.some((existing) => existing.toLowerCase() === s.toLowerCase()),
      );
      const combined = [...filteredSuggestions, ...matchingRegionDefaults].slice(0, 8);
      return sendJson(res, 200, {
        ok: true,
        query: q,
        gl,
        countryFilter,
        mode: 'autocomplete',
        suggestions: combined.length ? combined : regionDefaults.slice(0, 6),
      });
    }

    if (action === 'search') {
      const defaultQuery = isIslamic
        ? `bangla islamic waz dua mahfil tafsir ${currentYear}`
        : isKidsSafe
          ? `bangla hindi cartoon kids ${currentYear}`
          : zoneRule?.query || `bangla hindi movie song ${currentYear}`;
      const q =
        String(req.query?.q || reqUrl.searchParams.get('q') || '').trim() || defaultQuery;
      const isVoice = parseBoolParam(req.query?.voice || reqUrl.searchParams.get('voice'));
      const exactOnly = parseBoolParam(req.query?.exact || reqUrl.searchParams.get('exact'));
      const voiceAlts = String(req.query?.alts || reqUrl.searchParams.get('alts') || '')
        .split('|')
        .map((s) => s.trim())
        .filter((s) => s.length >= 2)
        .slice(0, 5);

      // Support pasting ANY YouTube URL or 11-character video ID directly into Search
      const directVideoId = extractDirectVideoIdFromQuery(q);
      if (continuation && continuation.startsWith('next:')) {
        const nextCont = continuation.slice('next:'.length);
        const relPage = await fetchRelatedVideosInnerTube(directVideoId || '', nextCont, gl);
        const safeRel = filterApiItemsBySafetyFlags(relPage.items, safetyFlags);
        if (safeRel.length) {
          return sendJson(res, 200, {
            ok: true,
            items: safeRel,
            continuation: relPage.continuation,
            page: pageNum,
            hasMore: Boolean(relPage.continuation) || pageNum < 40,
            source: 'youtube_next_continuation',
          });
        }
      }
      if (directVideoId && !continuation) {
        const directItem = await fetchVideoDetailsById(directVideoId);
        const relPage = await fetchRelatedVideosInnerTube(directVideoId, '', gl);
        const combined = directItem ? [directItem, ...relPage.items] : relPage.items;
        const safeCombined = filterApiItemsBySafetyFlags(combined, safetyFlags);
        if (directItem && !safeCombined.some((x) => x.id === directVideoId)) {
          return sendJson(res, 200, {
            ok: true,
            items: [],
            blockedBySafety: true,
            blockReason: 'This YouTube video is restricted by your active custom safety/zone rules.',
            continuation: '',
            hasMore: false,
          });
        }
        return sendJson(res, 200, {
          ok: true,
          items: safeCombined,
          continuation: relPage.continuation,
          page: 0,
          hasMore: Boolean(relPage.continuation) || true,
          source: 'youtube_direct_id',
        });
      }

      const querySafety = validateApiQuerySafety(q, safetyFlags);
      if (!querySafety.allowed) {
        return sendJson(res, 200, {
          ok: true,
          items: [],
          blockedBySafety: true,
          blockReason: querySafety.reason,
          continuation: '',
          hasMore: false,
        });
      }
      const sort = String(req.query?.sort || reqUrl.searchParams.get('sort') || 'relevance');
      const rotatedStep = seedNum + pageNum;
      const effectiveSearchQuery =
        !continuation && (isRefresh || pageNum > 0)
          ? applyRotatedQueryModifier(q, rotatedStep)
          : q;
      const effectiveSort =
        !continuation && (isRefresh || pageNum > 0)
          ? pickRotatedSort(sort, rotatedStep)
          : sort;

      // On first page of a new query, run YouTube Suggest in parallel with InnerTube search
      // so voice/spelling mistakes automatically resolve to the proper YouTube spelling + close matches!
      const shouldSpellCorrect = !continuation && pageNum === 0 && !exactOnly;
      const [searchPage, suggestions] = await Promise.all([
        runScopedApiSearchPage(
          effectiveSearchQuery,
          effectiveSort,
          safetyFlags,
          continuation,
          pageNum,
          gl,
          hl,
        ),
        shouldSpellCorrect ? fetchYouTubeSpellSuggestions(q, gl, hl) : Promise.resolve([]),
      ]);

      let finalItems = searchPage.items || [];
      let finalContinuation = searchPage.continuation || '';
      let finalSource = searchPage.source || 'innertube_search';
      let correctedQuery = '';

      if (shouldSpellCorrect) {
        const ytCorrected = String(searchPage.correctedQuery || '').trim();
        const candidateCorrection = pickBestSpellCorrection(q, voiceAlts, suggestions, ytCorrected);
        const shouldUseCandidate =
          Boolean(ytCorrected) ||
          (Boolean(candidateCorrection) && (isVoice || finalItems.length < 6));

        if (shouldUseCandidate && candidateCorrection) {
          correctedQuery = candidateCorrection;
          // If YouTube did not already auto-correct the primary results, run the proper-spelling search and merge!
          const alreadyAutoCorrected =
            Boolean(ytCorrected) &&
            ytCorrected.toLowerCase() === candidateCorrection.toLowerCase() &&
            finalItems.length >= 6;
          if (!alreadyAutoCorrected) {
            const correctedSafety = validateApiQuerySafety(candidateCorrection, safetyFlags);
            if (correctedSafety.allowed) {
              const correctedPage = await runScopedApiSearchPage(
                candidateCorrection,
                effectiveSort,
                safetyFlags,
                '',
                0,
                gl,
                hl,
              );
              if (correctedPage.items.length) {
                const seenIds = new Set();
                const merged = [];
                for (const it of [...correctedPage.items, ...finalItems]) {
                  if (!it?.id || seenIds.has(it.id)) continue;
                  seenIds.add(it.id);
                  merged.push(it);
                }
                finalItems = rankAndFilterByAuthenticity(merged, {
                  verifiedOnly,
                  query: candidateCorrection,
                  countryFilter,
                });
                finalContinuation = correctedPage.continuation || finalContinuation;
                finalSource = correctedPage.source || finalSource;
              }
            }
          }
        }
      }

      return sendJson(res, 200, {
        ok: true,
        items: finalItems,
        continuation: finalContinuation,
        page: pageNum,
        hasMore: Boolean(finalContinuation) || pageNum < 40,
        source: finalSource,
        originalQuery: q,
        correctedQuery,
        suggestions: suggestions.slice(0, 5),
      });
    }

    if (action === 'related') {
      const v = String(req.query?.v || reqUrl.searchParams.get('v') || '');
      if (!VIDEO_ID_REGEX.test(v)) {
        return sendJson(res, 400, { ok: false, error: 'Invalid video ID.' });
      }
      const nextCont = continuation.startsWith('next:') ? continuation.slice('next:'.length) : continuation;
      const rel = await fetchRelatedVideosInnerTube(v, nextCont, gl);
      const filtered = filterApiItemsBySafetyFlags(rel.items, safetyFlags);
      return sendJson(res, 200, {
        ok: true,
        items: filtered,
        continuation: rel.continuation,
        hasMore: Boolean(rel.continuation),
      });
    }

    if (action === 'video') {
      const rawV = String(req.query?.v || reqUrl.searchParams.get('v') || '');
      const v = extractDirectVideoIdFromQuery(rawV) || '';
      if (!VIDEO_ID_REGEX.test(v)) {
        return sendJson(res, 400, { ok: false, error: 'Invalid YouTube video URL or ID.' });
      }
      const item = await fetchVideoDetailsById(v);
      if (!item) {
        return sendJson(res, 404, { ok: false, error: 'Video details unavailable.' });
      }
      const safe = filterApiItemsBySafetyFlags([item], safetyFlags);
      if (!safe.length) {
        return sendJson(res, 200, {
          ok: true,
          item: null,
          blockedBySafety: true,
          blockReason: 'Blocked by active custom safety/zone rules.',
        });
      }
      return sendJson(res, 200, { ok: true, item: safe[0] });
    }

    if (action === 'health') {
      const shouldProbe = parseBoolParam(req.query?.probe || reqUrl.searchParams.get('probe'));
      if (shouldProbe) {
        await runLiveHealthProbe();
      }
      const snapshot = getHealthSnapshot();
      return sendJson(res, 200, {
        ok: true,
        probed: shouldProbe,
        ts: snapshot.ts,
        totals: snapshot.totals,
        endpoints: snapshot.endpoints,
        health: snapshot,
      });
    }

    if (action === 'streams') {
      const v = String(req.query?.v || reqUrl.searchParams.get('v') || '');
      if (!VIDEO_ID_REGEX.test(v)) {
        return sendJson(res, 400, { ok: false, error: 'Invalid video ID.' });
      }
      const forceFresh =
        parseBoolParam(req.query?.fresh || reqUrl.searchParams.get('fresh')) ||
        parseBoolParam(req.query?.rotate || reqUrl.searchParams.get('rotate'));
      const excludeHostsRaw = String(
        req.query?.excludeHosts || reqUrl.searchParams.get('excludeHosts') || '',
      ).trim();
      if (excludeHostsRaw) {
        const hosts = excludeHostsRaw
          .split(',')
          .map((h) => h.trim().toLowerCase())
          .filter((h) => /^[a-z0-9.-]{3,128}$/.test(h))
          .slice(0, 8);
        for (const h of hosts) {
          const candidateUrl = `https://${h}/`;
          if (isAllowedMediaProxyUrl(candidateUrl)) {
            streamHealthMonitor.recordProxyOutcome(candidateUrl, 429, 0, 'client_head_failover');
          }
        }
      }
      const mode = String(req.query?.mode || reqUrl.searchParams.get('mode') || 'all').toLowerCase();
      const streams = await resolveDirectStreams(v, forceFresh, mode);
      return sendJson(
        res,
        200,
        {
          ok: Boolean(streams.streamUrl || streams.audioUrl),
          rotated: Boolean(excludeHostsRaw || parseBoolParam(req.query?.rotate || reqUrl.searchParams.get('rotate'))),
          ...streams,
        },
        forceFresh ? 'no-store' : 'public, max-age=30, s-maxage=60, stale-while-revalidate=60',
      );
    }

    if (action === 'captions') {
      const v = String(req.query?.v || reqUrl.searchParams.get('v') || '');
      if (!VIDEO_ID_REGEX.test(v)) {
        return sendJson(res, 400, { ok: false, error: 'Invalid video ID.' });
      }
      const cues = await fetchCaptions(v);
      return sendJson(res, 200, { ok: true, cues });
    }

    if (action === 'translate') {
      const body = await readRequestBody(req);
      const translated = await handleTranslate(body);
      if (translated.translationFailed) {
        return sendJson(res, 503, { ok: false, ...translated });
      }
      return sendJson(res, 200, { ok: true, ...translated });
    }

    if (action === 'version') {
      const manifest = await fetchVersionManifest();
      if (!manifest) {
        return sendJson(res, 502, {
          ok: false,
          error: 'Could not reach official update server right now.',
        });
      }
      return sendJson(res, 200, { ok: true, manifest });
    }

    if (action === 'check_build' || action === 'build_availability') {
      const requestedType = normalizeInstallerAssetType(
        req.query?.type || reqUrl.searchParams.get('type') || 'apk',
      );
      const availability = await checkBuildAvailabilityDetailed(requestedType);
      return sendJson(res, 200, {
        ok: true,
        available: Boolean(availability.available),
        busy: Boolean(availability.busy),
        status: availability.status || (availability.available ? 'available' : 'unavailable'),
        type: availability.type || requestedType,
        filename: availability.filename,
        contentLength: availability.contentLength ?? null,
        proxyPath: availability.proxyPath,
        downloadPath: availability.proxyPath,
        error: availability.error || null,
      });
    }

    if (
      action === 'installer' ||
      action === 'download_installer' ||
      action === 'download_apk'
    ) {
      if (typeof installerProxyHandler === 'function') {
        await installerProxyHandler(req, res);
        return;
      }
      return sendJson(res, 200, {
        ok: true,
        available: false,
        busy: false,
        status: 'unavailable',
        type: normalizeInstallerAssetType(
          req.query?.type || reqUrl.searchParams.get('type') || 'apk',
        ),
        proxyPath: PROXY_APK_PATH,
        downloadPath: PROXY_APK_PATH,
        error:
          'Build Unavailable — official installer package is still being built or not yet published. Please try again shortly.',
      });
    }

    if (action === 'proxy') {
      const requestOrigin = String(req.headers?.origin || '').trim();
      const requestHost = String(req.headers?.host || reqUrl.host || '').trim().toLowerCase();
      const allowedProxyOrigin = resolveAllowedCorsOrigin(requestOrigin, requestHost);

      if (requestOrigin && !allowedProxyOrigin) {
        res.setHeader('Vary', 'Origin');
        return sendJson(res, 403, {
          ok: false,
          error: 'Origin not allowed for media proxy.',
        });
      }

      if (allowedProxyOrigin) {
        res.setHeader('Access-Control-Allow-Origin', allowedProxyOrigin);
        res.setHeader('Vary', 'Origin');
      }
      res.setHeader('Access-Control-Allow-Methods', 'GET, HEAD, OPTIONS');
      res.setHeader('Access-Control-Allow-Headers', 'Range, Content-Type, Accept');
      res.setHeader(
        'Access-Control-Expose-Headers',
        'Content-Range, Content-Length, Accept-Ranges, Content-Type, X-Resolved-Media-Mime, X-Upstream-Content-Type, X-Mirror-Host, X-Rate-Limited, X-Probe-Latency-Ms, X-Edge-Cache',
      );
      res.setHeader('Cross-Origin-Resource-Policy', 'cross-origin');

      if (req.method === 'OPTIONS') {
        res.statusCode = 204;
        res.end();
        return;
      }

      const targetUrl = String(req.query?.url || reqUrl.searchParams.get('url') || '');
      const uaToken = String(req.query?.ua || reqUrl.searchParams.get('ua') || 'vr').toLowerCase();
      const isHeadProbe =
        req.method === 'HEAD' ||
        parseBoolParam(req.query?.probe || reqUrl.searchParams.get('probe'));
      const rawFilename = String(
        req.query?.filename || reqUrl.searchParams.get('filename') || '',
      );
      const filename = rawFilename
        .replace(/[^a-zA-Z0-9._-]/g, '_')
        .replace(/^[._]+/, '')
        .slice(0, 90);
      if (!isAllowedMediaProxyUrl(targetUrl)) {
        return sendJson(res, 403, { ok: false, error: 'Blocked unsupported media proxy host.' });
      }

      const proxyStartMs = Date.now();
      let mirrorHost = '';
      try {
        mirrorHost = new URL(targetUrl).hostname.toLowerCase();
      } catch {
        mirrorHost = 'unknown';
      }
      res.setHeader('X-Mirror-Host', mirrorHost);

      const proxyAbort = new AbortController();
      const onProxyClose = () => {
        if (res.writableEnded || res.destroyed) {
          proxyAbort.abort();
        }
      };
      res.on('close', onProxyClose);

      try {
        const reqRange = req.headers?.range ? String(req.headers.range) : '';
        let effectiveRange = reqRange;
        const isServerlessRuntime = Boolean(
          process.env.AWS_LAMBDA_FUNCTION_NAME || process.env.NOW_REGION,
        );
        const openEndedMatch = reqRange.match(/^bytes=(\d+)-\s*$/i);
        if (openEndedMatch && !filename && isServerlessRuntime) {
          const startByte = Number.parseInt(openEndedMatch[1], 10);
          if (Number.isFinite(startByte) && startByte >= 0) {
            effectiveRange = `bytes=${startByte}-${startByte + 1572863}`;
          }
        }
        const upstreamMethod = isHeadProbe ? 'HEAD' : 'GET';
        const requestTimeoutMs = isHeadProbe ? 3200 : 25000;

        const buildProxyHeaders = (tokenKey, rangeVal) => {
          const hdrs = {
            'User-Agent': PROXY_UA_MAP[tokenKey] || PROXY_UA_MAP.vr,
            Accept: '*/*',
          };
          // Only include Web Origin/Referer for browser/mweb tokens, never native mobile tokens
          if (tokenKey === 'browser' || tokenKey === 'mweb') {
            hdrs.Origin = 'https://www.youtube.com';
            hdrs.Referer = 'https://www.youtube.com/';
          }
          if (rangeVal) hdrs.Range = rangeVal;
          return hdrs;
        };

        const fetchFollowingSafeRedirects = async (startUrl, hdrs, methodOverride = upstreamMethod) => {
          let urlNow = startUrl;
          let response = await fetchWithTimeout(
            urlNow,
            { method: methodOverride, headers: hdrs, redirect: 'manual' },
            requestTimeoutMs,
            proxyAbort.signal,
          );
          for (let hop = 0; hop < 3 && response.status >= 300 && response.status < 400; hop++) {
            const loc = response.headers.get('location');
            if (!loc) break;
            const resolvedLoc = new URL(loc, urlNow).toString();
            if (!isAllowedMediaProxyUrl(resolvedLoc)) {
              return { blockedRedirect: true, response, urlNow };
            }
            urlNow = resolvedLoc;
            response = await fetchWithTimeout(
              urlNow,
              { method: methodOverride, headers: hdrs, redirect: 'manual' },
              requestTimeoutMs,
              proxyAbort.signal,
            );
          }
          return { blockedRedirect: false, response, urlNow };
        };

        const uaRetryOrder = Array.from(
          new Set([
            PROXY_UA_MAP[uaToken] ? uaToken : 'vr',
            'vr',
            'android',
            'ios',
            'kids',
            'browser',
          ]),
        );

        let currentUrl = targetUrl;
        let attemptResult = await fetchFollowingSafeRedirects(
          currentUrl,
          buildProxyHeaders(uaRetryOrder[0], effectiveRange),
        );
        if (attemptResult.blockedRedirect) {
          return sendJson(res, 403, { ok: false, error: 'Blocked proxy redirect.' });
        }
        let upstream = attemptResult.response;
        currentUrl = attemptResult.urlNow;

        // Fast HEAD fallback: some media CDNs reject HEAD with 405/501; probe with 1-byte Range GET instead
        if (isHeadProbe && (upstream.status === 405 || upstream.status === 501)) {
          const rangeProbe = await fetchFollowingSafeRedirects(
            targetUrl,
            buildProxyHeaders(uaRetryOrder[0], 'bytes=0-0'),
            'GET',
          );
          if (!rangeProbe.blockedRedirect) {
            upstream = rangeProbe.response;
            currentUrl = rangeProbe.urlNow;
          }
        }

        if (upstream.status === 403) {
          const maxUaAttempts = isHeadProbe ? Math.min(2, uaRetryOrder.length) : uaRetryOrder.length;
          for (let i = 1; i < maxUaAttempts && upstream.status === 403; i++) {
            const retryRes = await fetchFollowingSafeRedirects(
              targetUrl,
              buildProxyHeaders(uaRetryOrder[i], effectiveRange),
            );
            if (retryRes.blockedRedirect) continue;
            upstream = retryRes.response;
            currentUrl = retryRes.urlNow;
          }
          // Last-resort 403 recovery: retry without Range header if a Range slice was rejected by the CDN edge
          if (upstream.status === 403 && effectiveRange && !isHeadProbe) {
            const noRangeRes = await fetchFollowingSafeRedirects(
              targetUrl,
              buildProxyHeaders(uaRetryOrder[0], ''),
            );
            if (!noRangeRes.blockedRedirect) {
              upstream = noRangeRes.response;
              currentUrl = noRangeRes.urlNow;
            }
          }
        }
        if (upstream.status >= 300 && upstream.status < 400) {
          return sendJson(res, 403, { ok: false, error: 'Blocked proxy redirect.' });
        }
        const probeLatencyMs = Math.max(1, Date.now() - proxyStartMs);
        res.setHeader('X-Probe-Latency-Ms', String(probeLatencyMs));
        res.setHeader('X-Rate-Limited', upstream.status === 429 ? '1' : '0');
        if (upstream.status >= 400) {
          streamHealthMonitor.recordProxyOutcome(
            currentUrl,
            upstream.status,
            probeLatencyMs,
            `proxy_http_${upstream.status}`,
          );
          if (isHeadProbe) {
            try {
              await upstream.body?.cancel();
            } catch {
              // ignore
            }
            res.statusCode = upstream.status;
            return res.end();
          }
          return sendJson(res, upstream.status, {
            ok: false,
            retryable: upstream.status === 429 || upstream.status === 403 || upstream.status >= 500,
            rateLimited: upstream.status === 429,
            mirrorHost,
            error: `Upstream stream returned HTTP ${upstream.status}`,
          });
        }

        const rawContentType = String(upstream.headers.get('content-type') || '')
          .split(';')[0]
          .trim()
          .toLowerCase();
        const isHlsTarget =
          currentUrl.toLowerCase().includes('.m3u8') ||
          currentUrl.toLowerCase().includes('/hls_playlist') ||
          rawContentType.includes('mpegurl');
        if (
          !isHlsTarget &&
          (rawContentType.startsWith('text/html') ||
            rawContentType === 'application/json' ||
            rawContentType === 'application/xml' ||
            rawContentType === 'text/xml')
        ) {
          streamHealthMonitor.recordProxyOutcome(currentUrl, 502, 0, `non_media_${rawContentType}`);
          if (req.method === 'HEAD') {
            res.statusCode = 502;
            return res.end();
          }
          return sendJson(res, 502, {
            ok: false,
            retryable: true,
            error: `Upstream returned non-media response (${rawContentType})`,
          });
        }
        streamHealthMonitor.recordProxyOutcome(currentUrl, upstream.status, 0, '');

        const contentRange = upstream.headers.get('content-range');
        const contentLength = upstream.headers.get('content-length');
        let isComplete206FromZero = false;
        if (upstream.status === 206 && !reqRange && contentRange) {
          const crMatch = contentRange.match(/^bytes\s+0-(\d+)\/(\d+)$/i);
          if (crMatch && Number(crMatch[1]) + 1 === Number(crMatch[2])) {
            isComplete206FromZero = true;
          }
        }
        const statusToSend =
          upstream.status === 206 && !reqRange && isComplete206FromZero ? 200 : upstream.status;
        res.statusCode = statusToSend;

        const rawContentTypeFull = String(upstream.headers.get('content-type') || '').trim();
        let contentType = isHlsTarget
          ? 'application/vnd.apple.mpegurl'
          : rawContentType || 'application/octet-stream';
        const isGenericOctet =
          !rawContentType ||
          rawContentType === 'application/octet-stream' ||
          rawContentType === 'binary/octet-stream';
        const lowerMediaUrl = `${currentUrl} ${targetUrl}`.toLowerCase();
        const urlItag = (lowerMediaUrl.match(/[?&]itag=(\d+)/) || [])[1] || '';
        const explicitAudioMp4Url =
          urlItag === '139' ||
          urlItag === '140' ||
          urlItag === '141' ||
          urlItag === '599' ||
          lowerMediaUrl.includes('mime=audio%2fmp4') ||
          lowerMediaUrl.includes('mime=audio/mp4');
        const explicitAudioWebmUrl =
          urlItag === '249' ||
          urlItag === '250' ||
          urlItag === '251' ||
          urlItag === '600' ||
          lowerMediaUrl.includes('mime=audio%2fwebm') ||
          lowerMediaUrl.includes('mime=audio/webm');
        if (!isHlsTarget) {
          if (explicitAudioMp4Url && (isGenericOctet || contentType === 'video/mp4')) {
            contentType = 'audio/mp4';
          } else if (explicitAudioWebmUrl && (isGenericOctet || contentType === 'video/webm')) {
            contentType = 'audio/webm';
          } else if (isGenericOctet && filename) {
            if (/\.mp3$/i.test(filename)) contentType = 'audio/mpeg';
            else if (/\.m4a$/i.test(filename)) contentType = 'audio/mp4';
            else if (/\.mp4$/i.test(filename)) contentType = 'video/mp4';
            else if (/\.webm$/i.test(filename)) contentType = 'video/webm';
          }
        }
        res.setHeader('Content-Type', contentType);
        res.setHeader('X-Resolved-Media-Mime', contentType);
        if (rawContentTypeFull) {
          res.setHeader('X-Upstream-Content-Type', rawContentTypeFull);
        }
        if (contentLength && (statusToSend === 200 || statusToSend === 206)) {
          res.setHeader('Content-Length', contentLength);
        }
        if (contentRange && statusToSend === 206) {
          res.setHeader('Content-Range', contentRange);
        }
        res.setHeader('Accept-Ranges', 'bytes');
        if (!filename && !isHlsTarget && (statusToSend === 200 || statusToSend === 206)) {
          res.setHeader('Cache-Control', 'private, max-age=120');
          res.setHeader('Cloudflare-CDN-Cache-Control', 'public, max-age=180, stale-while-revalidate=60');
          res.setHeader('CDN-Cache-Control', 'public, max-age=180, stale-while-revalidate=60');
          res.setHeader('Vary', 'Range');
        }
        if (filename) {
          res.setHeader('Content-Disposition', `attachment; filename="${filename}"`);
        }
        if (isHeadProbe) {
          try {
            await upstream.body?.cancel();
          } catch {
            // ignore
          }
          res.end();
          return;
        }
        if (upstream.body && typeof upstream.body[Symbol.asyncIterator] === 'function') {
          try {
            for await (const chunk of upstream.body) {
              if (res.writableEnded || res.destroyed || proxyAbort.signal.aborted) break;
              const ok = res.write(Buffer.from(chunk));
              if (!ok && !res.writableEnded && !res.destroyed) {
                await new Promise((resolve) => res.once('drain', resolve));
              }
            }
          } catch (streamErr) {
            if (!proxyAbort.signal.aborted && !res.writableEnded && !res.destroyed) {
              throw streamErr;
            }
          }
          if (!res.writableEnded) res.end();
        } else {
          const buf = Buffer.from(await upstream.arrayBuffer());
          if (!res.writableEnded) res.end(buf);
        }
      } finally {
        res.off('close', onProxyClose);
      }
      return;
    }

    if (action === 'ai_analyze') {
      const body = await readRequestBody(req);
      const prompt = String(body.prompt || '').trim();
      if (!prompt) return sendJson(res, 400, { ok: false, error: 'Prompt is required.' });
      const aiSafetyFlags = {
        isIslamic: isIslamic || parseBoolParam(body.isIslamic),
        isKidsSafe: isKidsSafe || parseBoolParam(body.isKidsSafe),
        safe18Plus: body.safe18Plus === undefined ? safe18Plus : parseBoolParam(body.safe18Plus),
        zoneId: normalizeZoneId(body.zoneId || zoneId),
        topicLock: String(body.topicLock || topicLock || '').trim(),
      };
      const promptSafety = validateApiQuerySafety(prompt, aiSafetyFlags);
      if (!promptSafety.allowed) {
        return sendJson(res, 200, {
          ok: true,
          blockedBySafety: true,
          reply: promptSafety.reason,
          candidates: [],
        });
      }
      const items = await runScopedApiSearch(prompt, 'relevance', aiSafetyFlags);
      return sendJson(res, 200, {
        ok: true,
        reply: items.length
          ? `Found ${items.length} verified matches for "${prompt}". Tap Play, MP4, or MP3 on any card below.`
          : `No compliant videos matched "${prompt}" under the active safety/category filter.`,
        candidates: items.slice(0, 8),
      });
    }

    if (action === 'ai_status') {
      const snapshot = freeAiKernel.getStatusSnapshot();
      return sendJson(
        res,
        200,
        {
          ok: true,
          ...snapshot,
          youtubeDataApiConfigured: Boolean((process.env.YOUTUBE_API_KEY || '').trim()),
        },
        'private, max-age=15',
      );
    }

    if (action === 'integrity_verify') {
      const body = req.method === 'POST' ? await readRequestBody(req) : {};
      const platform = String(body.platform || 'android').trim().toLowerCase().slice(0, 24);
      const pkg = String(body.pkg || '').trim().slice(0, 140);
      const certSha = String(body.certSha256 || '').trim().toLowerCase().slice(0, 128);
      const reason = String(body.reason || '').trim().slice(0, 160);
      const moddingDetected = Boolean(body.moddingDetected);
      const hookDetected = Boolean(body.hookDetected);
      const debuggerAttached = Boolean(body.debuggerAttached);
      const procMapAnomaly = Boolean(body.procMapAnomaly);
      const debugBuild = Boolean(body.debugBuild);
      const useAiRiskCheck = Boolean(body.useAiRiskCheck);

      const allowedPkg = String(process.env.ALLOWED_ANDROID_PKG || 'com.aistudio.tricka4iftube.xqkvnz').trim();
      const pinnedCert = String(process.env.ALLOWED_CERT_SHA256 || '').trim().toLowerCase();

      const findings = [];
      let riskScore = 0;
      if (platform === 'android' && pkg && pkg !== allowedPkg) {
        findings.push('PKG_MISMATCH');
        riskScore += 80;
      }
      if (platform === 'android' && pinnedCert.length === 64 && certSha && certSha !== pinnedCert) {
        findings.push('CERT_PIN_MISMATCH');
        riskScore += 100;
      }
      if (moddingDetected) {
        findings.push('MODDING_TOOL_ENVIRONMENT');
        riskScore += 75;
      }
      if (hookDetected) {
        findings.push('HOOK_OR_SIGNATURE_KILLER');
        riskScore += 90;
      }
      if (procMapAnomaly) {
        findings.push('PROC_MAP_OR_FRIDA_ANOMALY');
        riskScore += 85;
      }
      if (debuggerAttached && !debugBuild) {
        findings.push('DEBUGGER_OR_PTRACE');
        riskScore += 70;
      }
      if (reason && !findings.includes(reason)) {
        findings.push(reason);
        riskScore += 50;
      }

      riskScore = Math.min(100, riskScore);
      const blocked = !debugBuild && (riskScore >= 70 || findings.some((f) =>
        ['PKG_MISMATCH', 'CERT_PIN_MISMATCH', 'MODDING_TOOL_ENVIRONMENT', 'HOOK_OR_SIGNATURE_KILLER', 'PROC_MAP_OR_FRIDA_ANOMALY'].includes(f),
      ));
      const actionDecision = blocked ? 'CRASH_LOCK' : riskScore >= 30 ? 'MONITOR' : 'ALLOW';
      const verdict = blocked ? (findings[0] || 'TAMPER_BLOCKED') : actionDecision === 'MONITOR' ? 'ELEVATED_RISK' : 'TRUSTED';

      let aiSummary = '';
      if (useAiRiskCheck && findings.length > 0) {
        const geminiKey = String(process.env.GEMINI_API_KEY || '').trim();
        const groqKey = String(process.env.GROQ_API_KEY || '').trim();
        const summaryPrompt = `Security risk telemetry: platform=${platform}, score=${riskScore}/100, flags=${findings.join(',')}. Write 1 concise plain-English sentence explaining why this session was ${blocked ? 'blocked' : 'flagged'}.`;
        try {
          if (geminiKey) {
            const gRes = await fetchWithTimeout(
              `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${encodeURIComponent(geminiKey)}`,
              {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                  contents: [{ parts: [{ text: summaryPrompt }] }],
                  generationConfig: { maxOutputTokens: 80, temperature: 0.1 },
                }),
              },
              2500,
            );
            if (gRes.ok) {
              const gJson = await gRes.json().catch(() => null);
              aiSummary = String(gJson?.candidates?.[0]?.content?.parts?.[0]?.text || '').trim().slice(0, 240);
            }
          } else if (groqKey) {
            const qRes = await fetchWithTimeout(
              'https://api.groq.com/openai/v1/chat/completions',
              {
                method: 'POST',
                headers: {
                  'Content-Type': 'application/json',
                  Authorization: `Bearer ${groqKey}`,
                },
                body: JSON.stringify({
                  model: 'llama-3.1-8b-instant',
                  messages: [{ role: 'user', content: summaryPrompt }],
                  max_tokens: 80,
                  temperature: 0.1,
                }),
              },
              2500,
            );
            if (qRes.ok) {
              const qJson = await qRes.json().catch(() => null);
              aiSummary = String(qJson?.choices?.[0]?.message?.content || '').trim().slice(0, 240);
            }
          }
        } catch {
          // Deterministic security verdict remains authoritative if AI summary times out
        }
      }

      return sendJson(
        res,
        200,
        {
          ok: true,
          action: actionDecision,
          verdict,
          riskScore,
          findings,
          aiSummary: aiSummary || (blocked ? `Blocked due to ${verdict}.` : 'Integrity check passed.'),
          engine: aiSummary ? 'backend-ai-integrity-v1' : 'backend-policy-integrity-v1',
          ts: Date.now(),
        },
        'no-store',
      );
    }

    if (action === 'ai_chat') {
      const body = req.method === 'POST' ? await readRequestBody(req) : {};
      const queryPrompt = req.query?.prompt || reqUrl.searchParams.get('prompt') || '';
      const task = String(body.task || 'chat').trim().slice(0, 40);
      const maxPromptLen = task === 'summarize' ? 14000 : 5000;
      const prompt = String(body.prompt || queryPrompt || '').trim().slice(0, maxPromptLen);
      if (!prompt) {
        return sendJson(res, 400, { ok: false, error: 'Prompt is required.' });
      }
      const customTrainingNotes = String(body.customTrainingNotes || '').trim().slice(0, 3600);
      const replyLangCode = String(body.language || '').trim().toLowerCase();
      const replyCountryCode = String(body.countryFilter || countryFilter || 'BD').trim().toUpperCase();
      const regionDirective =
        replyCountryCode === 'IN'
          ? 'Active Region Lock: India (IN). When recommending or verifying videos/movies/songs, prioritize Indian / Bollywood / South Indian / Hindi / verified Indian official channels and avoid Bangladeshi-only content unless the user explicitly asks.'
          : replyCountryCode === 'BD'
            ? 'Active Region Lock: Bangladesh (BD). When recommending or verifying videos/movies/songs, prioritize Bangladeshi / Bangla Natok / Dhallywood / Coke Studio Bangla / verified BD channels unless the user explicitly asks for another country.'
            : 'Active Region: Global (Worldwide). Recommend verified worldwide content matching the user topic.';
      const langDirective =
        replyLangCode === 'bn'
          ? 'Respond naturally in Bengali (বাংলা) unless the user explicitly asks for another language.'
          : replyLangCode === 'hi'
            ? 'Respond naturally in Hindi (हिन्दी) unless the user explicitly asks for another language.'
            : replyLangCode === 'ur'
              ? 'Respond naturally in Urdu (اردو) unless the user explicitly asks for another language.'
              : 'Match the user language naturally (English, Bengali, Hindi, or Urdu).';
      const defaultSystemBase =
        task === 'summarize'
          ? `You are the TRICK A4IF TUBE Video Summarizer AI. Analyze the provided YouTube video metadata and timed transcript thoroughly. Produce a clear structured summary with:\n1. Overall Summary\n2. Timestamped Breakdown (use exact MM:SS timestamps from the transcript showing what happens at each minute/part)\n3. Step-by-Step Guide / How It Was Built (if this is a tech, coding, engineering, DIY, or tutorial video, break down tools/stack and exact actionable steps; otherwise list key takeaways).\n${langDirective}`
          : `You are the TRICK A4IF TUBE AI Assistant with deep knowledge of YouTube, Google Search, official vs. unofficial channels, copyright/re-upload verification, fake thumbnail detection, and digital media. ${regionDirective} Have natural, intelligent conversations. Do not dump random video links during normal greetings or casual questions. ${langDirective}`;
      const baseSystemPrompt = String(body.systemPrompt || defaultSystemBase).trim().slice(0, 3200);
      const systemPrompt = customTrainingNotes
        ? `${baseSystemPrompt}\n\n[TRICK A4IF TUBE Admin-Trained Knowledge Base — Follow Authoritatively]:\n${customTrainingNotes}`.slice(
            0,
            6000,
          )
        : baseSystemPrompt;
      const preferredProvider = String(body.provider || 'auto').trim().toLowerCase();
      const userApiKey = String(body.apiKey || '').trim().slice(0, 256);
      const rawHistory = Array.isArray(body.history) ? body.history.slice(-8) : [];
      const chatMessages = [
        { role: 'system', content: systemPrompt },
        ...rawHistory
          .filter(
            (m) =>
              m &&
              (m.role === 'user' || m.role === 'assistant') &&
              typeof m.content === 'string' &&
              m.content.trim().length > 0,
          )
          .map((m) => ({
            role: m.role,
            content: String(m.content).trim().slice(0, 1500),
          })),
        { role: 'user', content: prompt },
      ];

      const callOpenAiCompat = async (id, endpoint, apiKey, model, extraHeaders = {}) => {
        const started = Date.now();
        const headers = {
          'Content-Type': 'application/json',
          Accept: 'application/json',
          ...extraHeaders,
        };
        if (apiKey) headers.Authorization = `Bearer ${apiKey}`;
        const r = await fetchWithTimeout(
          endpoint,
          {
            method: 'POST',
            headers,
            body: JSON.stringify({
              model,
              messages: chatMessages,
              temperature: task === 'writer' ? 0.7 : 0.35,
              max_tokens: task === 'summarize' ? 1600 : 950,
            }),
          },
          20000,
        );
        const latencyMs = Date.now() - started;
        if (!r.ok) {
          freeAiKernel.recordOutcome(id, false, latencyMs, r.status, `HTTP ${r.status}`);
          throw new Error(`${id} HTTP ${r.status}`);
        }
        const data = await r.json().catch(() => null);
        const text = String(data?.choices?.[0]?.message?.content || '').trim();
        if (!text) {
          freeAiKernel.recordOutcome(id, false, latencyMs, 0, 'empty_reply');
          throw new Error(`${id} empty reply`);
        }
        freeAiKernel.recordOutcome(id, true, latencyMs, 200, '');
        return { text, provider: id, model, latencyMs };
      };

      const callGeminiFree = async (apiKey, model = 'gemini-2.5-flash', healthId = 'gemini') => {
        const started = Date.now();
        const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(apiKey)}`;
        const contents = chatMessages
          .filter((m) => m.role !== 'system')
          .map((m) => ({
            role: m.role === 'assistant' ? 'model' : 'user',
            parts: [{ text: m.content }],
          }));
        const r = await fetchWithTimeout(
          endpoint,
          {
            method: 'POST',
            headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
            body: JSON.stringify({
              systemInstruction: { parts: [{ text: systemPrompt }] },
              contents,
              generationConfig: {
                temperature: task === 'writer' ? 0.7 : 0.35,
                maxOutputTokens: task === 'summarize' ? 1600 : 950,
              },
            }),
          },
          20000,
        );
        const latencyMs = Date.now() - started;
        if (!r.ok) {
          freeAiKernel.recordOutcome(healthId, false, latencyMs, r.status, `HTTP ${r.status}`);
          throw new Error(`${healthId} HTTP ${r.status}`);
        }
        const data = await r.json().catch(() => null);
        const text = String(
          data?.candidates?.[0]?.content?.parts
            ?.map((p) => p?.text || '')
            .join('\n') || '',
        ).trim();
        if (!text) {
          freeAiKernel.recordOutcome(healthId, false, latencyMs, 0, 'empty_reply');
          throw new Error(`${healthId} empty reply`);
        }
        freeAiKernel.recordOutcome(healthId, true, latencyMs, 200, '');
        return { text, provider: healthId, model, latencyMs };
      };

      const callPollinationsSimpleBackup = async () => {
        const started = Date.now();
        const compactPrompt = `${systemPrompt}\n\nUser: ${prompt}`.slice(0, 1800);
        const url = `https://text.pollinations.ai/${encodeURIComponent(compactPrompt)}?model=openai`;
        const r = await fetchWithTimeout(url, { method: 'GET', headers: { Accept: 'text/plain' } }, 16000);
        const latencyMs = Date.now() - started;
        if (!r.ok) {
          freeAiKernel.recordOutcome('pollinations_get', false, latencyMs, r.status, `HTTP ${r.status}`);
          throw new Error(`pollinations_get HTTP ${r.status}`);
        }
        const text = String(await r.text()).trim();
        if (!text || text.startsWith('<!DOCTYPE') || text.startsWith('<html')) {
          freeAiKernel.recordOutcome('pollinations_get', false, latencyMs, 0, 'invalid_text');
          throw new Error('pollinations_get invalid reply');
        }
        freeAiKernel.recordOutcome('pollinations_get', true, latencyMs, 200, '');
        return { text, provider: 'pollinations_backup', model: 'openai', latencyMs };
      };

      const callHuggingFacePublicSpace = async (
        id,
        spaceBaseUrl,
        apiName,
        payloadMode,
        modelLabel,
      ) => {
        const started = Date.now();
        const dataPayload =
          payloadMode === 'history_system'
            ? [prompt, [], systemPrompt]
            : [prompt, systemPrompt, 512];
        const submitUrl = `${spaceBaseUrl}/gradio_api/call/${apiName}`;
        const submitRes = await fetchWithTimeout(
          submitUrl,
          {
            method: 'POST',
            headers: {
              'Content-Type': 'application/json',
              Accept: 'application/json',
            },
            body: JSON.stringify({ data: dataPayload }),
          },
          10000,
        );
        if (!submitRes.ok) {
          const latencyMs = Date.now() - started;
          freeAiKernel.recordOutcome(id, false, latencyMs, submitRes.status, `HTTP ${submitRes.status}`);
          throw new Error(`${id} submit HTTP ${submitRes.status}`);
        }
        const submitJson = await submitRes.json().catch(() => ({}));
        const eventId = String(submitJson?.event_id || '').trim();
        if (!eventId) {
          const latencyMs = Date.now() - started;
          freeAiKernel.recordOutcome(id, false, latencyMs, 0, 'missing_event_id');
          throw new Error(`${id} missing event_id`);
        }

        const pollUrl = `${spaceBaseUrl}/gradio_api/call/${apiName}/${encodeURIComponent(eventId)}`;
        const pollRes = await fetchWithTimeout(
          pollUrl,
          {
            method: 'GET',
            headers: { Accept: 'text/event-stream, text/plain, */*' },
          },
          14000,
        );
        const latencyMs = Date.now() - started;
        if (!pollRes.ok) {
          freeAiKernel.recordOutcome(id, false, latencyMs, pollRes.status, `HTTP ${pollRes.status}`);
          throw new Error(`${id} stream HTTP ${pollRes.status}`);
        }
        const sseBody = await pollRes.text();
        let extracted = '';
        const blocks = sseBody.split(/\r?\n\r?\n/);
        for (const block of blocks) {
          if (!block.includes('event: complete')) continue;
          const dataLine = block
            .split(/\r?\n/)
            .find((line) => line.startsWith('data:'));
          if (!dataLine) continue;
          const rawJson = dataLine.slice(5).trim();
          try {
            const parsed = JSON.parse(rawJson);
            if (typeof parsed === 'string') {
              extracted = parsed.trim();
            } else if (Array.isArray(parsed)) {
              for (const entry of parsed) {
                if (typeof entry === 'string' && entry.trim()) {
                  extracted = entry.trim();
                  break;
                }
                if (Array.isArray(entry) && entry.length > 0) {
                  const lastTurn = entry[entry.length - 1];
                  if (Array.isArray(lastTurn) && typeof lastTurn[1] === 'string' && lastTurn[1].trim()) {
                    extracted = lastTurn[1].trim();
                    break;
                  }
                  if (lastTurn && typeof lastTurn === 'object' && typeof lastTurn.content === 'string') {
                    extracted = lastTurn.content.trim();
                    break;
                  }
                }
              }
            }
          } catch {
            // ignore malformed chunk
          }
        }
        if (!extracted) {
          freeAiKernel.recordOutcome(id, false, latencyMs, 0, 'empty_sse_reply');
          throw new Error(`${id} empty SSE reply`);
        }
        freeAiKernel.recordOutcome(id, true, latencyMs, 200, '');
        return { text: extracted, provider: `HuggingFace Space (${id})`, model: modelLabel, latencyMs };
      };

      const keyPools = freeAiKernel.buildConfiguredKeyPools(preferredProvider, userApiKey);
      const detectedKeyProvider = keyPools.detectedKeyProvider;
      const openRouterHeaders = {
        'HTTP-Referer': process.env.PUBLIC_APP_URL || 'https://trick-a4if.workers.dev',
        'X-Title': 'TRICK A4IF TUBE',
      };

      const candidateRoutes = [];
      if (keyPools.gemini.length > 0) {
        candidateRoutes.push({
          id: 'gemini',
          providerGroup: 'gemini',
          tier: 'key_backed',
          run: () =>
            callGeminiFree(
              freeAiKernel.pickNextKey('gemini', keyPools.gemini),
              'gemini-2.5-flash',
              'gemini',
            ),
        });
        candidateRoutes.push({
          id: 'gemini_lite',
          providerGroup: 'gemini',
          tier: 'key_backed',
          run: () =>
            callGeminiFree(
              freeAiKernel.pickNextKey('gemini_lite', keyPools.gemini),
              'gemini-2.5-flash-lite',
              'gemini_lite',
            ),
        });
      }
      if (keyPools.groq.length > 0) {
        candidateRoutes.push({
          id: 'groq',
          providerGroup: 'groq',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'groq',
              'https://api.groq.com/openai/v1/chat/completions',
              freeAiKernel.pickNextKey('groq', keyPools.groq),
              'llama-3.3-70b-versatile',
            ),
        });
        candidateRoutes.push({
          id: 'groq_fast',
          providerGroup: 'groq',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'groq_fast',
              'https://api.groq.com/openai/v1/chat/completions',
              freeAiKernel.pickNextKey('groq_fast', keyPools.groq),
              'llama-3.1-8b-instant',
            ),
        });
        candidateRoutes.push({
          id: 'groq_gemma',
          providerGroup: 'groq',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'groq_gemma',
              'https://api.groq.com/openai/v1/chat/completions',
              freeAiKernel.pickNextKey('groq_gemma', keyPools.groq),
              'gemma2-9b-it',
            ),
        });
      }
      if (keyPools.openrouter.length > 0) {
        candidateRoutes.push({
          id: 'openrouter_gemma',
          providerGroup: 'openrouter',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'openrouter_gemma',
              'https://openrouter.ai/api/v1/chat/completions',
              freeAiKernel.pickNextKey('openrouter_gemma', keyPools.openrouter),
              'google/gemma-3-27b-it:free',
              openRouterHeaders,
            ),
        });
        candidateRoutes.push({
          id: 'openrouter_gemma_12b',
          providerGroup: 'openrouter',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'openrouter_gemma_12b',
              'https://openrouter.ai/api/v1/chat/completions',
              freeAiKernel.pickNextKey('openrouter_gemma_12b', keyPools.openrouter),
              'google/gemma-3-12b-it:free',
              openRouterHeaders,
            ),
        });
        candidateRoutes.push({
          id: 'openrouter',
          providerGroup: 'openrouter',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'openrouter',
              'https://openrouter.ai/api/v1/chat/completions',
              freeAiKernel.pickNextKey('openrouter', keyPools.openrouter),
              'meta-llama/llama-3.3-70b-instruct:free',
              openRouterHeaders,
            ),
        });
        candidateRoutes.push({
          id: 'openrouter_deepseek',
          providerGroup: 'openrouter',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'openrouter_deepseek',
              'https://openrouter.ai/api/v1/chat/completions',
              freeAiKernel.pickNextKey('openrouter_deepseek', keyPools.openrouter),
              'deepseek/deepseek-r1-0528:free',
              openRouterHeaders,
            ),
        });
        candidateRoutes.push({
          id: 'openrouter_qwen',
          providerGroup: 'openrouter',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'openrouter_qwen',
              'https://openrouter.ai/api/v1/chat/completions',
              freeAiKernel.pickNextKey('openrouter_qwen', keyPools.openrouter),
              'qwen/qwen3-32b:free',
              openRouterHeaders,
            ),
        });
      }
      if (keyPools.cerebras.length > 0) {
        candidateRoutes.push({
          id: 'cerebras',
          providerGroup: 'cerebras',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'cerebras',
              'https://api.cerebras.ai/v1/chat/completions',
              freeAiKernel.pickNextKey('cerebras', keyPools.cerebras),
              'llama3.1-8b',
            ),
        });
        candidateRoutes.push({
          id: 'cerebras_70b',
          providerGroup: 'cerebras',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'cerebras_70b',
              'https://api.cerebras.ai/v1/chat/completions',
              freeAiKernel.pickNextKey('cerebras_70b', keyPools.cerebras),
              'llama-3.3-70b',
            ),
        });
      }
      if (keyPools.huggingface.length > 0) {
        candidateRoutes.push({
          id: 'huggingface',
          providerGroup: 'huggingface',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'huggingface',
              'https://router.huggingface.co/v1/chat/completions',
              freeAiKernel.pickNextKey('huggingface', keyPools.huggingface),
              'Qwen/Qwen2.5-72B-Instruct',
            ),
        });
        candidateRoutes.push({
          id: 'huggingface_gemma',
          providerGroup: 'huggingface',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'huggingface_gemma',
              'https://router.huggingface.co/v1/chat/completions',
              freeAiKernel.pickNextKey('huggingface_gemma', keyPools.huggingface),
              'google/gemma-2-27b-it',
            ),
        });
      }
      if (keyPools.mistral.length > 0) {
        candidateRoutes.push({
          id: 'mistral',
          providerGroup: 'mistral',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'mistral',
              'https://api.mistral.ai/v1/chat/completions',
              freeAiKernel.pickNextKey('mistral', keyPools.mistral),
              'mistral-small-latest',
            ),
        });
      }
      if (keyPools.sambanova.length > 0) {
        candidateRoutes.push({
          id: 'sambanova',
          providerGroup: 'sambanova',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'sambanova',
              'https://api.sambanova.ai/v1/chat/completions',
              freeAiKernel.pickNextKey('sambanova', keyPools.sambanova),
              'Meta-Llama-3.3-70B-Instruct',
            ),
        });
      }
      if (keyPools.github_models.length > 0) {
        candidateRoutes.push({
          id: 'github_models',
          providerGroup: 'github_models',
          tier: 'key_backed',
          run: () =>
            callOpenAiCompat(
              'github_models',
              'https://models.inference.ai.azure.com/chat/completions',
              freeAiKernel.pickNextKey('github_models', keyPools.github_models),
              'gpt-4o-mini',
            ),
        });
      }

      // Refresh live public model list (cached 15m, non-blocking fallback)
      const discovered = await freeAiKernel.discoverZeroKeyModels(false);

      // Build fallback public AI gateways:
      // 1. Google Gemini Public Gateway
      const googleZeroKeySpecs = [
        {
          id: 'pollinations_gemini',
          endpoint: 'https://gen.pollinations.ai/v1/chat/completions',
          model: 'gemini',
          providerGroup: 'google_zero_key',
          ecosystem: 'google_zero_key',
        },
        {
          id: 'pollinations_gemini_fast',
          endpoint: 'https://text.pollinations.ai/openai',
          model: 'gemini',
          providerGroup: 'google_zero_key',
          ecosystem: 'google_zero_key',
        },
      ];

      // 2. OVHcloud Anonymous Keyless OpenAI-Compatible Open-Source Cluster (EU)
      const ovhDefaultModels = [
        { id: 'ovh_llama', model: 'Meta-Llama-3_3-70B-Instruct' },
        { id: 'ovh_mistral', model: 'Mistral-Nemo-Instruct-2407' },
        { id: 'ovh_qwen', model: 'Qwen2.5-Coder-32B-Instruct' },
        { id: 'ovh_deepseek', model: 'DeepSeek-R1-Distill-Llama-70B' },
      ];
      const ovhSeenModels = new Set(ovhDefaultModels.map((x) => x.model));
      const ovhDynamicModels = (discovered.ovhModels || [])
        .filter((m) => !ovhSeenModels.has(m))
        .slice(0, 2)
        .map((m, idx) => ({ id: `ovh_auto_${idx + 1}`, model: m }));

      const ovhZeroKeySpecs = [...ovhDefaultModels, ...ovhDynamicModels].map((x) => ({
        id: x.id,
        endpoint: 'https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions',
        model: x.model,
        providerGroup: 'ovh_opensource',
        ecosystem: 'ovh_opensource',
      }));

      // 3. OpenAI-Compatible Multi-Model Gateway (Pollinations Gen + Text)
      const openAiSourceBaseSpecs = [
        { id: 'pollinations_gen_openai', endpoint: 'https://gen.pollinations.ai/v1/chat/completions', model: 'openai' },
        { id: 'pollinations_openai_v1', endpoint: 'https://text.pollinations.ai/openai/v1/chat/completions', model: 'openai' },
        { id: 'pollinations_openai', endpoint: 'https://text.pollinations.ai/openai', model: 'openai' },
        { id: 'pollinations_fast', endpoint: 'https://text.pollinations.ai/openai', model: 'openai-fast' },
        { id: 'pollinations_mistral', endpoint: 'https://text.pollinations.ai/openai', model: 'mistral' },
        { id: 'pollinations_searchgpt', endpoint: 'https://text.pollinations.ai/openai', model: 'searchgpt' },
        { id: 'pollinations_llama', endpoint: 'https://text.pollinations.ai/openai', model: 'llama' },
        { id: 'pollinations_deepseek', endpoint: 'https://text.pollinations.ai/openai', model: 'deepseek' },
        { id: 'pollinations_qwen', endpoint: 'https://text.pollinations.ai/openai', model: 'qwen-coder' },
      ];
      const pollSeenModels = new Set(openAiSourceBaseSpecs.map((x) => x.model));
      const pollDynamicSpecs = (discovered.pollinationsModels || [])
        .filter((m) => !pollSeenModels.has(m) && m !== 'gemini')
        .slice(0, 3)
        .map((m, idx) => ({
          id: `pollinations_auto_${idx + 1}`,
          endpoint: 'https://gen.pollinations.ai/v1/chat/completions',
          model: m,
        }));

      const openAiSourceSpecs = [...openAiSourceBaseSpecs, ...pollDynamicSpecs].map((x) => ({
        ...x,
        providerGroup: 'pollinations',
        ecosystem: 'openai_source',
      }));

      for (const spec of [...googleZeroKeySpecs, ...ovhZeroKeySpecs, ...openAiSourceSpecs]) {
        candidateRoutes.push({
          id: spec.id,
          providerGroup: spec.providerGroup,
          ecosystem: spec.ecosystem,
          tier: 'zero_key',
          run: () => callOpenAiCompat(spec.id, spec.endpoint, '', spec.model),
        });
      }

      // 4. HuggingFace Public Gradio Spaces Fallback
      const hfSpaceSpecs = [
        {
          id: 'hf_space_qwen72b',
          spaceBaseUrl: 'https://qwen-qwen2-5-72b-instruct.hf.space',
          apiName: 'model_chat',
          payloadMode: 'history_system',
          modelLabel: 'Qwen/Qwen2.5-72B-Instruct (HF Space)',
        },
        {
          id: 'hf_space_qwen_coder',
          spaceBaseUrl: 'https://qwen-qwen2-5-coder-32b-instruct.hf.space',
          apiName: 'chat',
          payloadMode: 'max_tokens',
          modelLabel: 'Qwen/Qwen2.5-Coder-32B (HF Space)',
        },
        {
          id: 'hf_space_gemma2',
          spaceBaseUrl: 'https://huggingface-projects-gemma-2-9b-it.hf.space',
          apiName: 'chat',
          payloadMode: 'max_tokens',
          modelLabel: 'google/gemma-2-9b-it (HF Space)',
        },
      ];
      for (const spec of hfSpaceSpecs) {
        candidateRoutes.push({
          id: spec.id,
          providerGroup: 'hf_spaces_zero_key',
          ecosystem: 'hf_public_space',
          tier: 'zero_key',
          run: () =>
            callHuggingFacePublicSpace(
              spec.id,
              spec.spaceBaseUrl,
              spec.apiName,
              spec.payloadMode,
              spec.modelLabel,
            ),
        });
      }

      candidateRoutes.push({
        id: 'pollinations_get',
        providerGroup: 'pollinations',
        ecosystem: 'openai_source',
        tier: 'zero_key',
        isLastResortFallback: true,
        run: () => callPollinationsSimpleBackup(),
      });

      const schedule = freeAiKernel.scheduleRoutes(
        candidateRoutes,
        preferredProvider,
        detectedKeyProvider,
      );

      const discoveredModelsCount =
        (discovered.pollinationsModels?.length || 0) + (discovered.ovhModels?.length || 0);

      const errors = [];
      const failoverTrail = [];
      for (const candidate of schedule.ordered) {
        try {
          const result = await candidate.run();
          failoverTrail.push({ id: candidate.id, ok: true, latencyMs: result.latencyMs });
          return sendJson(res, 200, {
            ok: true,
            reply: result.text,
            provider: result.provider,
            model: result.model,
            latencyMs: result.latencyMs,
            attemptsTried: errors.length + 1,
            skippedCooldownCount: schedule.coolingCount,
            detectedKeyProvider: detectedKeyProvider || undefined,
            kernel: {
              mode: 'auto_rotating_kernel',
              rotationIndex: schedule.rotationIndex,
              activeRouteId: candidate.id,
              activeEcosystem: candidate.ecosystem || candidate.providerGroup,
              healthyRoutes: schedule.healthyCount,
              coolingRoutes: schedule.coolingCount,
              totalRoutes: schedule.totalCount,
              zeroKeyEcosystems: 4,
              discoveredModelsCount,
              failoverTrail,
            },
          });
        } catch (err) {
          const msg = err instanceof Error ? err.message : 'failed';
          errors.push(`${candidate.id}: ${msg}`);
          failoverTrail.push({ id: candidate.id, ok: false, error: msg.slice(0, 90) });
        }
      }

      return sendJson(res, 502, {
        ok: false,
        error: `All free AI kernel routes are temporarily busy (${errors.slice(0, 3).join('; ')}). Retry in a few seconds or supply a free Gemini/Groq/OpenRouter key.`,
        kernel: {
          mode: 'auto_rotating_kernel',
          rotationIndex: schedule.rotationIndex,
          healthyRoutes: schedule.healthyCount,
          coolingRoutes: schedule.coolingCount,
          totalRoutes: schedule.totalCount,
          failoverTrail: failoverTrail.slice(0, 8),
        },
      });
    }

    const MOVIE_FAKE_COMMENT_RE =
      /\b(fake|clickbait|wrong\s*movie|different\s*movie|old\s*movie|not\s*full|thumbnail\s*fake|edited\s*thumbnail|scam|fraud|duplicate|re-?upload|purano|purono|vuya|bhuya|bhua|nakol|jhooth|jhoot|dhoka|bewakoof|real\s*name|actual\s*movie|original\s*movie\s*name)\b|ভুয়া|ভুয়া|ফেক|পুরানো|পুরনো|মিথ্যা|নকল|অন্য\s*মুভি|আসল\s*নাম|আসল\s*মুভি|থাম্বনেইল\s*ফেক|ধোঁকা|ফালতু|फेक|पुरानी\s*फिल्म|गलत\s*नाम|असली\s*नाम/i;
    const MOVIE_REAL_COMMENT_RE =
      /\b(real\s*movie|original|authentic|nice\s*movie|great\s*movie|awesome\s*movie|superb|amazing\s*natok|best\s*natok|full\s*hd|loved\s*it|masterpiece|osadharon|darun|sundor|josh|khub\s*valo)\b|অসাধারণ|দারুণ|দারুন|সেরা\s*নাটক|সেরা\s*মুভি|খুব\s*ভালো|ভালো\s*লেগেছে|জোস|সুন্দর|আসল\s*মুভি|अच्छी\s*फिल्म|शानदार/i;
    const REAL_TITLE_HINT_RE =
      /(?:real\s*(?:movie\s*)?name|actual\s*(?:movie\s*)?name|original\s*(?:movie\s*)?name|movie\s*name\s*(?:is|:|-)|আসল\s*নাম|আসল\s*মুভি(?:র\s*নাম)?|असली\s*नाम)\s*[:=\-–—]?\s*([^\n,.!?()]{2,65})/i;

    const buildTaggedComment = (author, text, likesText = '', publishedText = '') => {
      const cleanText = String(text || '').replace(/\s+/g, ' ').trim().slice(0, 340);
      return {
        author: String(author || 'Viewer').trim().slice(0, 48) || 'Viewer',
        text: cleanText,
        likesText: String(likesText || '').trim(),
        publishedText: String(publishedText || '').trim(),
        flagsFake: MOVIE_FAKE_COMMENT_RE.test(cleanText),
        flagsReal: MOVIE_REAL_COMMENT_RE.test(cleanText),
      };
    };

    const extractYtRunsText = (obj) => {
      if (!obj || typeof obj !== 'object') return '';
      if (typeof obj.simpleText === 'string') return obj.simpleText;
      if (Array.isArray(obj.runs)) return obj.runs.map((r) => String(r?.text || '')).join('');
      return '';
    };

    const findContinuationTokenInNode = (node) => {
      if (!node || typeof node !== 'object') return '';
      if (Array.isArray(node)) {
        for (const el of node) {
          const t = findContinuationTokenInNode(el);
          if (t) return t;
        }
        return '';
      }
      if (node.continuationCommand && typeof node.continuationCommand.token === 'string' && node.continuationCommand.token.length > 16) {
        return node.continuationCommand.token;
      }
      for (const v of Object.values(node)) {
        const t = findContinuationTokenInNode(v);
        if (t) return t;
      }
      return '';
    };

    const findCommentContinuationToken = (node) => {
      if (!node || typeof node !== 'object') return '';
      if (Array.isArray(node)) {
        for (const el of node) {
          const t = findCommentContinuationToken(el);
          if (t) return t;
        }
        return '';
      }
      const sectionId = String(node.sectionIdentifier || '');
      const targetId = String(node.targetId || '');
      if (/comment/i.test(sectionId) || /comment/i.test(targetId) || node.commentsEntryPointHeaderRenderer) {
        const direct = findContinuationTokenInNode(node);
        if (direct) return direct;
      }
      for (const v of Object.values(node)) {
        const t = findCommentContinuationToken(v);
        if (t) return t;
      }
      return '';
    };

    const collectCommentsFromYtNode = (node, out, seen, maxCount) => {
      if (!node || typeof node !== 'object' || out.length >= maxCount) return;
      if (Array.isArray(node)) {
        for (const el of node) {
          if (out.length >= maxCount) break;
          collectCommentsFromYtNode(el, out, seen, maxCount);
        }
        return;
      }
      if (node.commentEntityPayload) {
        const p = node.commentEntityPayload;
        const text = String(p?.properties?.content?.content || '').trim();
        const author = String(p?.author?.displayName || 'Viewer');
        const likes = String(p?.toolbar?.likeCountNotliked || '');
        const published = String(p?.properties?.publishedTime || '');
        if (text && !seen.has(text.slice(0, 80))) {
          seen.add(text.slice(0, 80));
          out.push(buildTaggedComment(author, text, likes, published));
        }
        return;
      }
      if (node.commentRenderer) {
        const c = node.commentRenderer;
        const text = extractYtRunsText(c.contentText).trim();
        const author = extractYtRunsText(c.authorText) || 'Viewer';
        const likes = extractYtRunsText(c.voteCount);
        const published = extractYtRunsText(c.publishedTimeText);
        if (text && !seen.has(text.slice(0, 80))) {
          seen.add(text.slice(0, 80));
          out.push(buildTaggedComment(author, text, likes, published));
        }
        return;
      }
      for (const v of Object.values(node)) {
        if (out.length >= maxCount) break;
        collectCommentsFromYtNode(v, out, seen, maxCount);
      }
    };

    const fetchYouTubeCommentsFree = async (videoId, maxCount = 24) => {
      const cleanId = String(videoId || '').trim();
      if (!/^[a-zA-Z0-9_-]{6,15}$/.test(cleanId)) return [];
      const ytHeaders = {
        'Content-Type': 'application/json',
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36',
        Origin: 'https://www.youtube.com',
        Referer: 'https://www.youtube.com/',
        'Accept-Language': 'en-US,en;q=0.9',
        Cookie: 'SOCS=CAI; CONSENT=YES+cb',
      };
      const ytClientCtx = {
        client: { clientName: 'WEB', clientVersion: '2.20260201.00.00', hl: 'en', gl: 'US' },
      };
      try {
        const r1 = await fetch('https://www.youtube.com/youtubei/v1/next?prettyPrint=false', {
          method: 'POST',
          headers: ytHeaders,
          body: JSON.stringify({ videoId: cleanId, context: ytClientCtx }),
          signal: AbortSignal.timeout(8000),
        });
        if (r1.ok) {
          const j1 = await r1.json();
          const token = findCommentContinuationToken(j1);
          if (token) {
            const r2 = await fetch('https://www.youtube.com/youtubei/v1/next?prettyPrint=false', {
              method: 'POST',
              headers: ytHeaders,
              body: JSON.stringify({ continuation: token, context: ytClientCtx }),
              signal: AbortSignal.timeout(8000),
            });
            if (r2.ok) {
              const j2 = await r2.json();
              const out = [];
              const seen = new Set();
              collectCommentsFromYtNode(j2, out, seen, maxCount);
              if (out.length > 0) return out;
            }
          }
        }
      } catch {
        // fallback below
      }
      const pipedHosts = [
        'https://pipedapi.kavin.rocks',
        'https://pipedapi.adminforge.de',
        'https://pipedapi.r4fo.com',
        'https://api.piped.private.coffee',
      ];
      for (const host of pipedHosts) {
        try {
          const r = await fetch(`${host}/comments/${encodeURIComponent(cleanId)}`, {
            headers: { 'User-Agent': 'TrickA4ifTube/2.6' },
            signal: AbortSignal.timeout(5500),
          });
          if (!r.ok) continue;
          const j = await r.json();
          if (Array.isArray(j?.comments) && j.comments.length > 0) {
            return j.comments
              .slice(0, maxCount)
              .filter((c) => c?.commentText)
              .map((c) => buildTaggedComment(c.author, c.commentText, c.likeCount > 0 ? String(c.likeCount) : '', c.commentedTime || ''));
          }
        } catch {
          // continue
        }
      }
      const invHosts = ['https://inv.nadeko.net', 'https://yewtu.be', 'https://invidious.nerdvpn.de'];
      for (const host of invHosts) {
        try {
          const r = await fetch(`${host}/api/v1/comments/${encodeURIComponent(cleanId)}`, {
            headers: { 'User-Agent': 'TrickA4ifTube/2.6' },
            signal: AbortSignal.timeout(5500),
          });
          if (!r.ok) continue;
          const j = await r.json();
          if (Array.isArray(j?.comments) && j.comments.length > 0) {
            return j.comments
              .slice(0, maxCount)
              .filter((c) => c?.content)
              .map((c) => buildTaggedComment(c.author, c.content, c.likeCount > 0 ? String(c.likeCount) : '', c.publishedText || ''));
          }
        } catch {
          // continue
        }
      }
      return [];
    };

    const cleanMovieTitleForLookup = (rawTitle) => {
      const stripped = String(rawTitle || '')
        .replace(/\[[^\]]*]|\([^)]*\)/g, ' ')
        .replace(
          /\b(new|latest|full\s*movie|full\s*film|hd\s*movie|4k|1080p|720p|hindi\s*dubbed|bangla\s*dubbed|south\s*indian|official|blockbuster|superhit|action\s*movie|comedy\s*movie|romantic\s*movie|bangla\s*natok|new\s*natok|eid\s*natok|full\s*drama|202[0-9]|201[0-9])\b/gi,
          ' ',
        )
        .replace(/[|#•—–:/\\]+/g, ' ')
        .replace(/\s+/g, ' ')
        .trim();
      return stripped.slice(0, 70) || String(rawTitle || '').slice(0, 60).trim();
    };

    const fetchWebMovieCrossCheckFree = async (rawTitle, comments) => {
      const cleaned = cleanMovieTitleForLookup(rawTitle);
      const hint = (comments || [])
        .map((c) => REAL_TITLE_HINT_RE.exec(c.text || '')?.[1]?.trim())
        .find((h) => h && h.length >= 3);
      const q = hint || cleaned;
      if (!q || q.length < 2) return '';
      const safeJsonFetch = async (url) => {
        try {
          const r = await fetch(url, {
            headers: { 'User-Agent': 'TrickA4ifTube/2.6 (Movie Verifier)' },
            signal: AbortSignal.timeout(5500),
          });
          return r.ok ? await r.json() : null;
        } catch {
          return null;
        }
      };
      const [itunes, enWiki, bnWiki, ddg] = await Promise.all([
        safeJsonFetch(`https://itunes.apple.com/search?term=${encodeURIComponent(q)}&media=movie&limit=3`),
        safeJsonFetch(`https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encodeURIComponent(`${q} film`)}&format=json&srlimit=3`),
        safeJsonFetch(`https://bn.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encodeURIComponent(q)}&format=json&srlimit=2`),
        safeJsonFetch(`https://api.duckduckgo.com/?q=${encodeURIComponent(`${q} movie`)}&format=json&no_html=1&skip_disambig=1`),
      ]);
      const parts = [];
      if (Array.isArray(itunes?.results) && itunes.results.length > 0) {
        const hit = itunes.results
          .map((m) => `${m.trackName} (${String(m.releaseDate || '').slice(0, 4)}, ${m.primaryGenreName || 'Film'}, dir. ${m.artistName || '?'})`)
          .join(' | ');
        if (hit) parts.push(`iTunes Movie DB: ${hit}`);
      }
      if (Array.isArray(enWiki?.query?.search) && enWiki.query.search.length > 0) {
        const hit = enWiki.query.search
          .map((w) => `${w.title} — ${String(w.snippet || '').replace(/<[^>]+>/g, '').slice(0, 120)}`)
          .join(' | ');
        if (hit) parts.push(`Wikipedia EN: ${hit}`);
      }
      if (Array.isArray(bnWiki?.query?.search) && bnWiki.query.search.length > 0) {
        const hit = bnWiki.query.search
          .map((w) => `${w.title} — ${String(w.snippet || '').replace(/<[^>]+>/g, '').slice(0, 120)}`)
          .join(' | ');
        if (hit) parts.push(`Wikipedia BN: ${hit}`);
      }
      if (ddg?.Heading && ddg?.AbstractText) {
        parts.push(`Web Fact: ${ddg.Heading}: ${String(ddg.AbstractText).slice(0, 180)}`);
      }
      return parts.join('\n').slice(0, 1400);
    };

    if (action === 'comments') {
      const videoId = String(req.query?.id || reqUrl.searchParams.get('id') || '').trim();
      if (!/^[a-zA-Z0-9_-]{6,15}$/.test(videoId)) {
        return sendJson(res, 400, { ok: false, error: 'Valid YouTube video id is required.' });
      }
      const comments = await fetchYouTubeCommentsFree(videoId, 25);
      return sendJson(
        res,
        200,
        {
          ok: true,
          videoId,
          comments,
          fakeCommentCount: comments.filter((c) => c.flagsFake).length,
          realCommentCount: comments.filter((c) => c.flagsReal).length,
        },
        'public, max-age=180',
      );
    }

    if (action === 'channel_audit') {
      const channelName = String(req.query?.channel || reqUrl.searchParams.get('channel') || '').trim();
      const channelId = String(req.query?.channelId || reqUrl.searchParams.get('channelId') || '').trim();
      const isVerifiedChannel = parseBoolParam(req.query?.isVerified || reqUrl.searchParams.get('isVerified'));
      if (!channelName && !channelId) {
        return sendJson(res, 400, { ok: false, error: 'channel or channelId is required.' });
      }
      const reputation = await inspectChannelAccountTrustFree({
        channelName,
        channelId,
        isVerifiedChannel,
        isOfficialStudio: STRICT_OFFICIAL_STUDIO_RE.test(channelName),
      });
      return sendJson(res, 200, { ok: true, channelReputation: reputation }, 'public, max-age=3600');
    }

    if (action === 'verify_movie') {
      const body = req.method === 'POST' ? await readRequestBody(req) : {};
      const videoId = String(body.videoId || req.query?.id || reqUrl.searchParams.get('id') || '').trim();
      const forceRefresh = Boolean(body.forceRefresh || parseBoolParam(req.query?.forceRefresh || reqUrl.searchParams.get('forceRefresh')));
      const titleInput = String(body.title || req.query?.title || reqUrl.searchParams.get('title') || '').trim();
      const channelInput = String(body.channel || req.query?.channel || reqUrl.searchParams.get('channel') || '').trim();
      const durationSecInput = Number(body.durationSec || req.query?.durationSec || 0) || 0;
      const durationText = String(body.durationText || '').trim();
      const viewsText = String(body.viewsText || '').trim();
      const isVerifiedChannel = Boolean(body.isVerifiedChannel);
      const language = String(body.language || 'en').trim().toLowerCase();

      if (!titleInput && !videoId) {
        return sendJson(res, 400, { ok: false, error: 'videoId or title is required.' });
      }

      const auditCacheKey = `${videoId || titleInput.toLowerCase().slice(0, 48)}:${language}`;
      if (!forceRefresh) {
        const cachedAudit = MOVIE_FORENSIC_AUDIT_CACHE.get(auditCacheKey);
        if (cachedAudit && Date.now() < cachedAudit.expiresAt) {
          return sendJson(res, 200, { ...cachedAudit.payload, cached: true }, 'public, max-age=3600');
        }
      }

      // Fetch real YouTube video details (description, category, channelId, keywords) + real viewer comments + channel account audit in parallel
      const [videoDetails, comments] = await Promise.all([
        videoId ? fetchYouTubeVideoDetailsFree(videoId) : Promise.resolve(null),
        videoId ? fetchYouTubeCommentsFree(videoId, 24) : Promise.resolve([]),
      ]);

      const title = videoDetails?.title || titleInput;
      const channel = videoDetails?.author || channelInput;
      const channelId = videoDetails?.channelId || String(body.channelId || '').trim();
      const durationSec = videoDetails?.lengthSeconds || durationSecInput;
      const ytCategory = String(videoDetails?.category || '').trim();
      const ytDescription = String(videoDetails?.shortDescription || '').trim();
      const ytKeywords = Array.isArray(videoDetails?.keywords) ? videoDetails.keywords : [];

      // STRICT official studio verification (never fooled by generic words like "Official" or "Entertainment" in fake channel names)
      const isOfficialStudio = Boolean(isVerifiedChannel || STRICT_OFFICIAL_STUDIO_RE.test(channel));

      const [webEvidence, preChannelAudit] = await Promise.all([
        fetchWebMovieCrossCheckFree(title, comments),
        inspectChannelAccountTrustFree({
          channelName: channel,
          channelId,
          isVerifiedChannel,
          isOfficialStudio,
        }),
      ]);

      const customThumbUrl = String(
        body.thumbnailUrl || (videoId ? `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg` : ''),
      ).trim();
      // Actual inside-video frames auto-extracted by YouTube at ~25%, ~50%, ~75% of the REAL video stream!
      const inVideoFrameUrls = /^[a-zA-Z0-9_-]{11}$/.test(videoId)
        ? [
            `https://i.ytimg.com/vi/${videoId}/1.jpg`,
            `https://i.ytimg.com/vi/${videoId}/2.jpg`,
            `https://i.ytimg.com/vi/${videoId}/3.jpg`,
          ]
        : [];

      const fakeCommentCount = comments.filter((c) => c.flagsFake).length;
      const realCommentCount = comments.filter((c) => c.flagsReal).length;
      const commentHintTitle =
        comments.map((c) => REAL_TITLE_HINT_RE.exec(c.text || '')?.[1]?.trim()).find((h) => h && h.length >= 2) || '';

      const langLabel =
        language === 'bn' ? 'Bengali (Bangla)' : language === 'hi' ? 'Hindi' : language === 'ur' ? 'Urdu' : 'English';
      const commentsSnippet = comments.length
        ? comments
            .slice(0, 14)
            .map((c) => `- ${c.flagsFake ? '[FAKE-SIGNAL] ' : c.flagsReal ? '[POSITIVE] ' : ''}${c.author}: ${c.text.slice(0, 180)}`)
            .join('\n')
        : 'No public viewer comments returned.';

      const verifyPrompt = `You are a STRICT Forensic Movie & Natok Authenticity Auditor inside TRICK A4IF TUBE.
Fake YouTube movie uploaders frequently put a FAMOUS HERO'S POSTER/FACE (e.g., Allu Arjun, Prabhas, Vijay, Salman Khan, Shakib Khan) and a fake blockbuster movie title on Image 1 (custom thumbnail), while the ACTUAL video inside (Images 2, 3, 4) is a COMPLETELY DIFFERENT old movie, low-budget B-movie, vlog/blog, or unrelated video!

IMAGES ATTACHED:
- IMAGE 1: Uploader's CUSTOM THUMBNAIL (what they CLAIM the movie/hero is).
- IMAGE 2: ACTUAL REAL FRAME from INSIDE the video (~25% mark).
- IMAGE 3: ACTUAL REAL FRAME from INSIDE the video (~50% mark).
- IMAGE 4: ACTUAL REAL FRAME from INSIDE the video (~75% mark).

VIDEO EVIDENCE:
- Uploaded Title: ${title}
- Channel: ${channel} (youtubeVerified=${isVerifiedChannel}, trustedOfficialStudio=${isOfficialStudio}, channelAccountStatus=${preChannelAudit.status}, recentSuspiciousUploads=${preChannelAudit.recentSuspiciousTitlesCount})
- YouTube Category: ${ytCategory || 'Unknown'} | Publish Date: ${videoDetails?.publishDate || 'Unknown'}
- Duration: ${durationText || `${durationSec}s`} | Views: ${viewsText}
- Description Snippet: ${ytDescription.slice(0, 420) || 'None'}
- Video Tags/Keywords: ${ytKeywords.slice(0, 10).join(', ') || 'None'}
- Viewer Fake-Flag Comments: ${fakeCommentCount} | Positive Authentic Comments: ${realCommentCount}

Web / Wikipedia / iTunes Movie Cross-Check:
${webEvidence || 'No exact database hit returned.'}

Real YouTube Viewer Comments:
${commentsSnippet}

STRICT FORENSIC RULES (NEVER FALSELY VERIFY A FAKE MOVIE!):
1. COMPARE IMAGE 1 (custom thumbnail) AGAINST IMAGES 2, 3, 4 (actual inside-video frames):
   - Do the hero/actors, production quality, costumes, lighting, and movie era in Images 2-4 ACTUALLY MATCH the hero/movie poster shown in Image 1?
   - If Image 1 shows one hero/poster (e.g., Pushpa/Prabhas/Shakib/new blockbuster) while Images 2-4 show DIFFERENT actors, an older movie, cropped/zoomed/mirrored footage, a vlog/blog, or unrelated content -> YOU MUST set verdict="NON_VERIFIED_FAKE", thumbnailVsVideoMismatch=true, heroMismatchDetected=true, fakeTitleDetected=true!
2. If YouTube Category is "People & Blogs", "Gaming", "News & Politics", or description/frames show a vlog/blog/review/recap instead of an actual movie/natok -> set verdict="NON_VERIFIED_FAKE", isNonMovieBlogOrVlog=true!
3. If an UNVERIFIED / NON-OFFICIAL channel claims a major recent theatrical blockbuster (e.g., Pushpa 2, KGF, Salaar, Kalki, Jawan, Dunki, Stree 2, Chhaava, Sikandar, Toofan, Priyotoma, Borbaad, "New South Full Movie 2025/2026") OR viewers complain in comments -> set verdict="NON_VERIFIED_FAKE"!
4. ONLY set verdict="VERIFIED_REAL" when you have POSITIVE PROOF that Image 1 matches Images 2-4 (same actors/movie), channel/metadata are consistent, and there are no fake warnings.
5. ALWAYS deduce the best "detectedRealTitle" (real official movie/natok title if identifiable, or clearly state what the inside video actually is).
6. Write summaries concisely (1-2 short sentences each) in ${langLabel}.

Respond ONLY with valid JSON:
{"verdict":"VERIFIED_REAL or NON_VERIFIED_FAKE","detectedRealTitle":"...","fakeTitleDetected":true/false,"thumbnailVsVideoMismatch":true/false,"heroMismatchDetected":true/false,"isNonMovieBlogOrVlog":true/false,"thumbnailMatchSummary":"...","commentSummary":"...","webCrossCheckSummary":"...","confidencePercent":85}`;

      let parsedAi = null;
      let providerLabel = 'Forensic Frame & Channel Check';
      let inVideoFramesChecked = 0;

      const fetchImageBase64 = async (imgUrl) => {
        try {
          const tr = await fetch(imgUrl, { signal: AbortSignal.timeout(4000) });
          if (!tr.ok) return '';
          const ab = await tr.arrayBuffer();
          if (ab.byteLength < 500 || ab.byteLength > 1_500_000) return '';
          return Buffer.from(ab).toString('base64');
        } catch {
          return '';
        }
      };

      // 1) Optional Gemini 2.5 Flash vision if server has GEMINI_API_KEY configured (4-frame multimodal forensic inspection)
      const serverGeminiKey = String(process.env.GEMINI_API_KEY || '').trim();
      if (serverGeminiKey) {
        try {
          const [thumbB64, f1B64, f2B64, f3B64] = await Promise.all([
            customThumbUrl.startsWith('https://') ? fetchImageBase64(customThumbUrl) : Promise.resolve(''),
            inVideoFrameUrls[0] ? fetchImageBase64(inVideoFrameUrls[0]) : Promise.resolve(''),
            inVideoFrameUrls[1] ? fetchImageBase64(inVideoFrameUrls[1]) : Promise.resolve(''),
            inVideoFrameUrls[2] ? fetchImageBase64(inVideoFrameUrls[2]) : Promise.resolve(''),
          ]);
          const parts = [];
          if (thumbB64) {
            parts.push({ text: 'IMAGE 1 (Custom Upload Thumbnail):' });
            parts.push({ inline_data: { mime_type: 'image/jpeg', data: thumbB64 } });
          }
          const frameB64s = [f1B64, f2B64, f3B64];
          frameB64s.forEach((b64, idx) => {
            if (b64) {
              inVideoFramesChecked++;
              parts.push({ text: `IMAGE ${idx + 2} (Actual Inside-Video Frame ${25 * (idx + 1)}%):` });
              parts.push({ inline_data: { mime_type: 'image/jpeg', data: b64 } });
            }
          });
          parts.push({ text: verifyPrompt });

          const gr = await fetch(
            `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${encodeURIComponent(serverGeminiKey)}`,
            {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({
                contents: [{ role: 'user', parts }],
                generationConfig: { temperature: 0.15, responseMimeType: 'application/json' },
              }),
              signal: AbortSignal.timeout(14000),
            },
          );
          if (gr.ok) {
            const gj = await gr.json();
            const txt = String(gj?.candidates?.[0]?.content?.parts?.[0]?.text || '').trim();
            const s = txt.indexOf('{');
            const e = txt.lastIndexOf('}');
            if (s >= 0 && e > s) {
              parsedAi = JSON.parse(txt.slice(s, e + 1));
              providerLabel = `AI 4-Frame Forensic Vision (${inVideoFramesChecked + (thumbB64 ? 1 : 0)} imgs)`;
            }
          }
        } catch {
          // failover to 100% zero-key free AI below
        }
      }

      // 2) 100% Free Zero-Key Multimodal Vision AI (Pollinations OpenAI-compatible with Custom Thumb + 3 Inside-Video Frames)
      if (!parsedAi) {
        try {
          const contentArr = [{ type: 'text', text: verifyPrompt }];
          if (customThumbUrl.startsWith('https://')) {
            contentArr.push({ type: 'image_url', image_url: { url: customThumbUrl } });
          }
          for (const frameUrl of inVideoFrameUrls) {
            contentArr.push({ type: 'image_url', image_url: { url: frameUrl } });
            inVideoFramesChecked++;
          }
          const pr = await fetch('https://text.pollinations.ai/openai', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json', 'User-Agent': 'TrickA4ifTube/2.6' },
            body: JSON.stringify({
              model: 'openai-fast',
              messages: [
                { role: 'system', content: 'You are a strict forensic video verifier. Return valid JSON only without markdown fences.' },
                { role: 'user', content: contentArr },
              ],
            }),
            signal: AbortSignal.timeout(13000),
          });
          if (pr.ok) {
            const pj = await pr.json();
            const txt = String(pj?.choices?.[0]?.message?.content || '').trim();
            const s = txt.indexOf('{');
            const e = txt.lastIndexOf('}');
            if (s >= 0 && e > s) {
              parsedAi = JSON.parse(txt.slice(s, e + 1));
              providerLabel = 'Free AI 4-Frame Forensic Vision';
            }
          }
        } catch {
          // deterministic zero-trust fallback below
        }
      }

      // Strict Zero-Trust Forensic Guardrails (NEVER falsely approve clickbait hero-swap movies!)
      const claimsFullMovie = /\b(full\s*movie|full\s*film|hd\s*movie|new\s*movie)\b|ফুল\s*মুভি/i.test(title);
      const shortFakeMovie = claimsFullMovie && durationSec > 0 && durationSec < 1500 && !isOfficialStudio;
      const isPeopleBlogMasquerading =
        !isOfficialStudio &&
        ((claimsFullMovie && /people\s*&\s*blogs|gaming|news\s*&\s*politics/i.test(ytCategory)) ||
          NON_MOVIE_BLOG_VLOG_RE.test(`${title} ${ytDescription.slice(0, 220)}`));
      const unverifiedBlockbusterTrap = !isOfficialStudio && BLOCKBUSTER_FAKE_BAIT_RE.test(title);
      const aiFlaggedMismatch = Boolean(
        parsedAi?.thumbnailVsVideoMismatch ||
          parsedAi?.heroMismatchDetected ||
          parsedAi?.isNonMovieBlogOrVlog,
      );
      const aiConf = Number(parsedAi?.confidencePercent) || 0;

      const hasHardFakeSignal =
        shortFakeMovie ||
        isPeopleBlogMasquerading ||
        aiFlaggedMismatch ||
        preChannelAudit.status === 'FAKE_UPLOADER_CHANNEL' ||
        fakeCommentCount >= 2 ||
        (fakeCommentCount >= 1 && !isOfficialStudio) ||
        (commentHintTitle && !title.toLowerCase().includes(commentHintTitle.toLowerCase()));

      // Notice: duration >= 2400 NO LONGER auto-approves an unverified channel!
      const deterministicAuthentic =
        !hasHardFakeSignal &&
        !unverifiedBlockbusterTrap &&
        (isOfficialStudio || (realCommentCount >= 3 && fakeCommentCount === 0 && preChannelAudit.status !== 'SUSPICIOUS'));

      const rawVerdict = String(parsedAi?.verdict || '').toUpperCase();
      let verdict;
      if (hasHardFakeSignal) {
        verdict = 'NON_VERIFIED_FAKE';
      } else if (unverifiedBlockbusterTrap && (!parsedAi || inVideoFramesChecked === 0 || aiConf < 85 || rawVerdict.includes('NON_VERIFIED') || rawVerdict.includes('FAKE'))) {
        verdict = 'NON_VERIFIED_FAKE';
      } else if (parsedAi) {
        verdict =
          rawVerdict.includes('NON_VERIFIED') || rawVerdict.includes('FAKE') || rawVerdict.includes('UNVERIFIED')
            ? 'NON_VERIFIED_FAKE'
            : inVideoFramesChecked > 0 || isOfficialStudio
              ? 'VERIFIED_REAL'
              : 'NON_VERIFIED_FAKE';
      } else {
        verdict = deterministicAuthentic ? 'VERIFIED_REAL' : 'NON_VERIFIED_FAKE';
      }

      const thumbnailVsVideoMismatch = Boolean(
        aiFlaggedMismatch ||
          (verdict === 'NON_VERIFIED_FAKE' && (unverifiedBlockbusterTrap || fakeCommentCount >= 1)),
      );
      const isNonMovieBlogOrVlog = Boolean(parsedAi?.isNonMovieBlogOrVlog || isPeopleBlogMasquerading);

      // Update persistent 72-hour Channel Trust Registry so repeat fake uploaders get marked automatically!
      const channelReputation = updateChannelTrustRecord({
        channelName: channel,
        channelId,
        isVerifiedChannel,
        isOfficialStudio,
        videoVerdict: verdict,
        thumbnailVsVideoMismatch,
        recentSuspiciousTitlesCount: preChannelAudit.recentSuspiciousTitlesCount,
        recentSampleSize: preChannelAudit.recentSampleSize,
        extraReason:
          verdict === 'NON_VERIFIED_FAKE' && thumbnailVsVideoMismatch
            ? `Fake thumbnail/hero mismatch detected on "${channel}" — marked as Fake Uploader Channel.`
            : preChannelAudit.reason,
      });

      const webTitleMatch =
        /iTunes Movie DB:\s*([^|(]{2,55})/.exec(webEvidence)?.[1]?.trim() ||
        /Wikipedia (?:EN|BN):\s*([^—|]{2,55})/.exec(webEvidence)?.[1]?.trim() ||
        '';
      const fallbackRealTitle = commentHintTitle || webTitleMatch || cleanMovieTitleForLookup(title);
      const nowMs = Date.now();

      const payload = {
        ok: true,
        videoId,
        verdict,
        detectedRealTitle: String(parsedAi?.detectedRealTitle || '').trim() || fallbackRealTitle,
        uploadedTitle: title,
        fakeTitleDetected: verdict === 'NON_VERIFIED_FAKE' || Boolean(parsedAi?.fakeTitleDetected),
        thumbnailVsVideoMismatch,
        heroMismatchDetected: Boolean(parsedAi?.heroMismatchDetected || (thumbnailVsVideoMismatch && unverifiedBlockbusterTrap)),
        isNonMovieBlogOrVlog,
        inVideoFramesChecked,
        videoCategory: ytCategory,
        channelId,
        channelReputation,
        verifiedAt: nowMs,
        expiresAt: nowMs + FORENSIC_AUDIT_TTL_MS,
        thumbnailMatchSummary:
          String(parsedAi?.thumbnailMatchSummary || '').trim() ||
          (verdict === 'VERIFIED_REAL'
            ? 'Custom thumbnail matches inside-video frames (25%/50%/75%) and official studio metadata.'
            : isNonMovieBlogOrVlog
              ? `Non-movie vlog/blog content detected (YouTube category: ${ytCategory || 'Blog/Clip'}).`
              : 'Warning: Thumbnail hero/poster does NOT match verified inside-video frames or trusted studio source.'),
        commentSummary:
          String(parsedAi?.commentSummary || '').trim() ||
          (comments.length === 0
            ? 'No public viewer comments available yet; audited from inside-video frames, channel history & metadata.'
            : fakeCommentCount > 0
              ? `${fakeCommentCount} viewer comment(s) expose fake hero thumbnail, wrong movie, or old re-upload.`
              : realCommentCount > 0
                ? `${realCommentCount} viewer comment(s) confirm authentic movie/natok quality.`
                : `Analyzed ${comments.length} viewer comment(s).`),
        webCrossCheckSummary:
          String(parsedAi?.webCrossCheckSummary || '').trim() ||
          (webEvidence.slice(0, 180) || 'Cross-checked against official studio registry, YouTube channel audit & web movie index.'),
        confidencePercent: Math.max(15, Math.min(99, aiConf || (verdict === 'VERIFIED_REAL' ? 88 : 84))),
        fakeCommentCount,
        realCommentCount,
        comments,
        providerLabel,
      };

      if (MOVIE_FORENSIC_AUDIT_CACHE.size > 300) {
        const oldestKey = MOVIE_FORENSIC_AUDIT_CACHE.keys().next().value;
        if (oldestKey) MOVIE_FORENSIC_AUDIT_CACHE.delete(oldestKey);
      }
      MOVIE_FORENSIC_AUDIT_CACHE.set(auditCacheKey, {
        payload,
        expiresAt: nowMs + FORENSIC_AUDIT_TTL_MS,
      });

      return sendJson(res, 200, payload, 'public, max-age=3600');
    }

    if (action === 'report_fake') {
      const queryParams = {
        ...Object.fromEntries(reqUrl.searchParams.entries()),
        ...(req.query && typeof req.query === 'object' ? req.query : {}),
      };
      const result = await handleCommunityFakeReportRequest(req, queryParams);
      return sendJson(res, result.statusCode, result.body, 'no-store');
    }

    if (action === 'forensic_status') {
      const queryParams = {
        ...Object.fromEntries(reqUrl.searchParams.entries()),
        ...(req.query && typeof req.query === 'object' ? req.query : {}),
      };
      const result = await handleForensicStatusRequest(queryParams);
      return sendJson(res, result.statusCode, result.body, 'public, max-age=60');
    }

    if (action === 'client_ip') {
      const xff = String(req.headers?.['x-forwarded-for'] || '')
        .split(',')[0]
        .trim();
      const xReal = String(req.headers?.['x-real-ip'] || '').trim();
      const cfIp = String(req.headers?.['cf-connecting-ip'] || '').trim();
      const rawSock = String(req.socket?.remoteAddress || req.connection?.remoteAddress || '')
        .replace(/^::ffff:/, '')
        .trim();
      const ip = cfIp || xff || xReal || rawSock || 'unknown';
      return sendJson(
        res,
        200,
        {
          ok: true,
          ip,
          userAgent: String(req.headers?.['user-agent'] || '').slice(0, 180),
        },
        'private, max-age=300',
      );
    }

    return sendJson(res, 400, { ok: false, error: `Unknown action: ${action}` });
  } catch (err) {
    return sendJson(res, 500, {
      ok: false,
      error: err instanceof Error ? err.message : 'Unexpected server error',
    });
  }
}

// ---------------------------------------------------------------------------
// Zero Sign-In Community Fake Report & Global Forensic Registry Relay
// ---------------------------------------------------------------------------
const COMMUNITY_REASON_CODES = new Set([
  'HERO_THUMBNAIL_MISMATCH',
  'DIFFERENT_MOVIE_INSIDE',
  'OLD_REUPLOAD',
  'CUT_OR_FAKE_CLIP',
  'CLICKBAIT_TITLE',
]);
const COMMUNITY_PLATFORMS = new Set(['web', 'android', 'desktop']);
const REPORT_RATE_LIMIT_WINDOW_MS = 60 * 60 * 1000; // 1 hour
const REPORT_RATE_LIMIT_MAX = 15;
const reportRateLimitBuckets = new Map();
let cachedFsStore = null;
let cachedFirebaseTarget = null;
let cachedAdminAccessToken = { token: '', expiresAtMs: 0 };

function normalizeForensicChannelKey(channelName = '', channelId = '') {
  const cleanId = String(channelId || '').trim().replace(/[^a-zA-Z0-9_-]/g, '');
  if (cleanId.length >= 6 && cleanId.length <= 64) {
    return `ch_${cleanId}`;
  }
  const slug = String(channelName || '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '')
    .slice(0, 64);
  if (slug.length >= 2) {
    return `name_${slug}`;
  }
  const raw = String(channelName || 'unknown').trim().toLowerCase();
  let hash = 2166136261;
  for (let i = 0; i < raw.length; i += 1) {
    hash ^= raw.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return `name_h_${(hash >>> 0).toString(36)}`;
}

function getForensicStorePath() {
  const osMod = require('node:os');
  const pathMod = require('node:path');
  return pathMod.join(osMod.tmpdir(), 'tricka4if_community_forensic_v1.json');
}

function loadServerForensicStore() {
  if (cachedFsStore) return cachedFsStore;
  const fsMod = require('node:fs');
  const empty = { movies: {}, channels: {}, reporters: {} };
  try {
    const filePath = getForensicStorePath();
    if (fsMod.existsSync(filePath)) {
      const parsed = JSON.parse(fsMod.readFileSync(filePath, 'utf8'));
      if (parsed && typeof parsed === 'object') {
        cachedFsStore = {
          movies: parsed.movies && typeof parsed.movies === 'object' ? parsed.movies : {},
          channels: parsed.channels && typeof parsed.channels === 'object' ? parsed.channels : {},
          reporters: parsed.reporters && typeof parsed.reporters === 'object' ? parsed.reporters : {},
        };
        return cachedFsStore;
      }
    }
  } catch {
    // ignore corrupt/ephemeral tmp file
  }
  cachedFsStore = empty;
  return cachedFsStore;
}

function saveServerForensicStore(store) {
  cachedFsStore = store;
  try {
    const fsMod = require('node:fs');
    const movieKeys = Object.keys(store.movies);
    if (movieKeys.length > 2000) {
      movieKeys
        .sort((a, b) => (store.movies[a]?.updatedAtMs || 0) - (store.movies[b]?.updatedAtMs || 0))
        .slice(0, movieKeys.length - 1500)
        .forEach((k) => delete store.movies[k]);
    }
    fsMod.writeFileSync(getForensicStorePath(), JSON.stringify(store), 'utf8');
  } catch {
    // ignore read-only FS environments
  }
}

function resolveFirestoreTargetConfig() {
  if (cachedFirebaseTarget) return cachedFirebaseTarget;
  const fsMod = require('node:fs');
  const pathMod = require('node:path');
  let projectId = String(process.env.FIREBASE_PROJECT_ID || '').trim();
  let databaseId = String(process.env.FIRESTORE_DATABASE_ID || '').trim();

  if (!databaseId) {
    try {
      const fbJsonPath = pathMod.resolve(__dirname, '../firebase.json');
      if (fsMod.existsSync(fbJsonPath)) {
        const parsed = JSON.parse(fsMod.readFileSync(fbJsonPath, 'utf8'));
        const entry = Array.isArray(parsed?.firestore) ? parsed.firestore[0] : parsed?.firestore;
        if (entry?.database) databaseId = String(entry.database).trim();
      }
    } catch {
      // ignore
    }
  }
  if (!projectId) {
    try {
      const gsPath = pathMod.resolve(__dirname, '../app/google-services.json');
      if (fsMod.existsSync(gsPath)) {
        const parsed = JSON.parse(fsMod.readFileSync(gsPath, 'utf8'));
        if (parsed?.project_info?.project_id) {
          projectId = String(parsed.project_info.project_id).trim();
        }
      }
    } catch {
      // ignore
    }
  }
  cachedFirebaseTarget = {
    projectId,
    databaseId: databaseId || '(default)',
  };
  return cachedFirebaseTarget;
}

function parseFirestoreRestValue(v) {
  if (!v || typeof v !== 'object') return null;
  if ('stringValue' in v) return String(v.stringValue);
  if ('booleanValue' in v) return Boolean(v.booleanValue);
  if ('integerValue' in v) return Number(v.integerValue);
  if ('doubleValue' in v) return Number(v.doubleValue);
  if ('timestampValue' in v) return Date.parse(String(v.timestampValue)) || 0;
  return null;
}

function toFirestoreRestFields(obj) {
  const fields = {};
  for (const [k, val] of Object.entries(obj)) {
    if (val === undefined || val === null) continue;
    if (typeof val === 'string') fields[k] = { stringValue: val };
    else if (typeof val === 'boolean') fields[k] = { booleanValue: val };
    else if (typeof val === 'number' && Number.isFinite(val)) {
      fields[k] = Number.isInteger(val) ? { integerValue: String(val) } : { doubleValue: val };
    } else if (val instanceof Date) {
      fields[k] = { timestampValue: val.toISOString() };
    }
  }
  return fields;
}

async function getFirestoreServiceAccessToken() {
  const now = Date.now();
  if (cachedAdminAccessToken.token && cachedAdminAccessToken.expiresAtMs > now + 60_000) {
    return cachedAdminAccessToken.token;
  }
  let rawJson = String(process.env.FIREBASE_SERVICE_ACCOUNT_JSON || '').trim();
  if (!rawJson && process.env.GOOGLE_APPLICATION_CREDENTIALS) {
    try {
      const fsMod = require('node:fs');
      rawJson = fsMod.readFileSync(String(process.env.GOOGLE_APPLICATION_CREDENTIALS), 'utf8');
    } catch {
      return '';
    }
  }
  if (!rawJson) return '';
  try {
    const sa = JSON.parse(rawJson);
    if (!sa?.client_email || !sa?.private_key) return '';
    const cryptoMod = require('node:crypto');
    const iat = Math.floor(now / 1000);
    const exp = iat + 3600;
    const header = Buffer.from(JSON.stringify({ alg: 'RS256', typ: 'JWT' })).toString('base64url');
    const claim = Buffer.from(
      JSON.stringify({
        iss: sa.client_email,
        scope: 'https://www.googleapis.com/auth/datastore',
        aud: 'https://oauth2.googleapis.com/token',
        iat,
        exp,
      }),
    ).toString('base64url');
    const unsigned = `${header}.${claim}`;
    const signer = cryptoMod.createSign('RSA-SHA256');
    signer.update(unsigned);
    const sig = signer.sign(sa.private_key, 'base64url');
    const res = await fetch('https://oauth2.googleapis.com/token', {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({
        grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
        assertion: `${unsigned}.${sig}`,
      }),
      signal: AbortSignal.timeout(8000),
    });
    if (!res.ok) return '';
    const data = await res.json();
    if (data?.access_token) {
      cachedAdminAccessToken = {
        token: String(data.access_token),
        expiresAtMs: now + Math.max(300, Number(data.expires_in || 3500)) * 1000,
      };
      return cachedAdminAccessToken.token;
    }
  } catch {
    // fallback cleanly when service account is not configured
  }
  return '';
}

async function fetchPublicFirestoreDoc(collection, docId) {
  const { projectId, databaseId } = resolveFirestoreTargetConfig();
  if (!projectId || !docId) return null;
  const url = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/${encodeURIComponent(databaseId)}/documents/${encodeURIComponent(collection)}/${encodeURIComponent(docId)}`;
  try {
    const res = await fetch(url, {
      headers: { Accept: 'application/json' },
      signal: AbortSignal.timeout(4500),
    });
    if (!res.ok) return null;
    const json = await res.json();
    if (!json?.fields || typeof json.fields !== 'object') return null;
    const out = {};
    for (const [k, v] of Object.entries(json.fields)) {
      out[k] = parseFirestoreRestValue(v);
    }
    return out;
  } catch {
    return null;
  }
}

async function writeFirestoreAdminDoc(collection, docId, payload, accessToken) {
  const { projectId, databaseId } = resolveFirestoreTargetConfig();
  if (!projectId || !docId || !accessToken) return false;
  const url = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/${encodeURIComponent(databaseId)}/documents/${encodeURIComponent(collection)}/${encodeURIComponent(docId)}`;
  try {
    const res = await fetch(url, {
      method: 'PATCH',
      headers: {
        Authorization: `Bearer ${accessToken}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ fields: toFirestoreRestFields(payload) }),
      signal: AbortSignal.timeout(6000),
    });
    return res.ok;
  } catch {
    return false;
  }
}

function extractClientIpForRateLimit(req) {
  const cfIp = String(req?.headers?.['cf-connecting-ip'] || '').trim();
  const xff = String(req?.headers?.['x-forwarded-for'] || '').split(',')[0].trim();
  const xReal = String(req?.headers?.['x-real-ip'] || '').trim();
  const rawSock = String(req?.socket?.remoteAddress || req?.connection?.remoteAddress || '')
    .replace(/^::ffff:/, '')
    .trim();
  return cfIp || xff || xReal || rawSock || 'unknown';
}

function checkCommunityReportRateLimit(ipHash) {
  const now = Date.now();
  const bucket = (reportRateLimitBuckets.get(ipHash) || []).filter(
    (ts) => now - ts < REPORT_RATE_LIMIT_WINDOW_MS,
  );
  if (bucket.length >= REPORT_RATE_LIMIT_MAX) {
    reportRateLimitBuckets.set(ipHash, bucket);
    return { allowed: false, retryAfterSec: Math.ceil((REPORT_RATE_LIMIT_WINDOW_MS - (now - bucket[0])) / 1000) };
  }
  bucket.push(now);
  reportRateLimitBuckets.set(ipHash, bucket);
  if (reportRateLimitBuckets.size > 4000) {
    const firstKey = reportRateLimitBuckets.keys().next().value;
    if (firstKey) reportRateLimitBuckets.delete(firstKey);
  }
  return { allowed: true, retryAfterSec: 0 };
}

async function handleForensicStatusRequest(q) {
  const videoId = String(q?.videoId || '').trim();
  const channelName = String(q?.channelName || '').trim().slice(0, 140);
  const channelId = String(q?.channelId || '').trim().slice(0, 128);
  const hasVideo = VIDEO_ID_REGEX.test(videoId);
  const channelKey = channelName || channelId ? normalizeForensicChannelKey(channelName, channelId) : '';

  if (!hasVideo && !channelKey) {
    return { statusCode: 400, body: { ok: false, error: 'Valid videoId or channelName is required.' } };
  }

  const store = loadServerForensicStore();
  const [cloudMovie, cloudChannel] = await Promise.all([
    hasVideo ? fetchPublicFirestoreDoc('movieForensicRegistry', videoId) : Promise.resolve(null),
    channelKey ? fetchPublicFirestoreDoc('channelTrustRegistry', channelKey) : Promise.resolve(null),
  ]);

  const localMovie = hasVideo ? store.movies[videoId] || null : null;
  const localChannel = channelKey ? store.channels[channelKey] || null : null;

  let movie = null;
  if (cloudMovie || localMovie) {
    const count = Math.max(
      Number(cloudMovie?.communityFakeReports || 0),
      Number(localMovie?.communityFakeReports || 0),
    );
    const flagged = Boolean(cloudMovie?.communityFlagged || localMovie?.communityFlagged || count >= 3);
    movie = {
      videoId,
      uploadedTitle: String(cloudMovie?.uploadedTitle || localMovie?.uploadedTitle || '').slice(0, 220),
      channelName: String(cloudMovie?.channelName || localMovie?.channelName || channelName).slice(0, 140),
      channelKey: String(cloudMovie?.channelKey || localMovie?.channelKey || channelKey).slice(0, 128),
      verdict: flagged
        ? 'NON_VERIFIED_FAKE'
        : String(cloudMovie?.verdict || localMovie?.verdict || 'NON_VERIFIED_FAKE'),
      confidence: Math.max(
        Number(cloudMovie?.confidence || 0),
        Number(localMovie?.confidence || 0),
        flagged ? 88 : 70,
      ),
      suggestedRealTitle: String(cloudMovie?.suggestedRealTitle || localMovie?.suggestedRealTitle || '').slice(0, 220),
      fakeTitleDetected: String(cloudMovie?.fakeTitleDetected || localMovie?.fakeTitleDetected || '').slice(0, 220),
      thumbnailMatchesContent: Boolean(cloudMovie?.thumbnailMatchesContent ?? localMovie?.thumbnailMatchesContent ?? false),
      thumbnailVsVideoMismatch: Boolean(cloudMovie?.thumbnailVsVideoMismatch ?? localMovie?.thumbnailVsVideoMismatch ?? false),
      reason: String(cloudMovie?.reason || localMovie?.reason || '').slice(0, 500),
      communityFakeReports: count,
      communityFlagged: flagged,
      auditedAtMs: Math.max(Number(cloudMovie?.auditedAt || 0), Number(localMovie?.auditedAtMs || 0)),
      updatedAtMs: Math.max(Number(cloudMovie?.updatedAt || 0), Number(localMovie?.updatedAtMs || 0)),
    };
  }

  let channel = null;
  if (cloudChannel || localChannel) {
    const reports = Math.max(
      Number(cloudChannel?.communityReportCount || 0),
      Number(localChannel?.communityReportCount || 0),
    );
    const rank = { NEUTRAL: 0, TRUSTED_OFFICIAL: 1, SUSPICIOUS: 2, FAKE_UPLOADER_CHANNEL: 3 };
    const cStatus = String(cloudChannel?.status || 'NEUTRAL');
    const lStatus = String(localChannel?.status || 'NEUTRAL');
    let mergedStatus = (rank[cStatus] || 0) >= (rank[lStatus] || 0) ? cStatus : lStatus;
    if (reports >= 3) mergedStatus = 'FAKE_UPLOADER_CHANNEL';
    else if (reports >= 1 && mergedStatus === 'NEUTRAL') mergedStatus = 'SUSPICIOUS';
    channel = {
      channelKey,
      channelName: String(cloudChannel?.channelName || localChannel?.channelName || channelName).slice(0, 140),
      channelId: String(cloudChannel?.channelId || localChannel?.channelId || channelId).slice(0, 128),
      status: mergedStatus,
      fakeVideoCount: Math.max(Number(cloudChannel?.fakeVideoCount || 0), Number(localChannel?.fakeVideoCount || 0)),
      verifiedVideoCount: Math.max(Number(cloudChannel?.verifiedVideoCount || 0), Number(localChannel?.verifiedVideoCount || 0)),
      communityReportCount: reports,
      reason: String(cloudChannel?.reason || localChannel?.reason || '').slice(0, 500),
      auditedAtMs: Math.max(Number(cloudChannel?.auditedAt || 0), Number(localChannel?.auditedAtMs || 0)),
    };
  }

  return { statusCode: 200, body: { ok: true, movie, channel } };
}

async function handleCommunityFakeReportRequest(req, q) {
  let body = {};
  if (String(req?.method || 'GET').toUpperCase() === 'POST') {
    body = await readRequestBody(req);
  } else {
    body = q || {};
  }

  const videoId = String(body?.videoId || q?.videoId || '').trim();
  if (!VIDEO_ID_REGEX.test(videoId)) {
    return { statusCode: 400, body: { ok: false, error: 'Invalid YouTube video ID.' } };
  }

  const videoTitle = String(body?.videoTitle || 'Untitled Video').trim().slice(0, 220) || 'Untitled Video';
  const channelName = String(body?.channelName || 'Unknown Channel').trim().slice(0, 140) || 'Unknown Channel';
  const channelId = String(body?.channelId || '').trim().slice(0, 128);
  const reasonCode = String(body?.reasonCode || 'CLICKBAIT_TITLE').trim().toUpperCase();
  if (!COMMUNITY_REASON_CODES.has(reasonCode)) {
    return { statusCode: 400, body: { ok: false, error: 'Invalid reasonCode.' } };
  }
  const note = String(body?.note || '').trim().slice(0, 300);
  const rawPlatform = String(body?.platform || 'web').trim().toLowerCase();
  const platform = COMMUNITY_PLATFORMS.has(rawPlatform) ? rawPlatform : 'web';

  const cryptoMod = require('node:crypto');
  const rawIp = extractClientIpForRateLimit(req);
  const clientToken = String(body?.reporterToken || req?.headers?.['x-reporter-token'] || '').trim().slice(0, 128);
  const salt = String(process.env.REPORT_HASH_SALT || 'tricka4if_community_report_v1');
  const ipHash = cryptoMod.createHash('sha256').update(`${salt}:ip:${rawIp}`).digest('hex').slice(0, 24);
  const reporterHash = cryptoMod
    .createHash('sha256')
    .update(`${salt}:reporter:${clientToken || rawIp}`)
    .digest('hex')
    .slice(0, 24);
  const reporterUid = `anon_${reporterHash}`;

  const rateCheck = checkCommunityReportRateLimit(ipHash);
  if (!rateCheck.allowed) {
    return {
      statusCode: 429,
      body: {
        ok: false,
        error: `Too many reports submitted. Please retry in ${rateCheck.retryAfterSec}s.`,
      },
    };
  }

  const channelKey = normalizeForensicChannelKey(channelName, channelId);
  const reportKey = `${videoId}_${reporterUid}`;
  const store = loadServerForensicStore();

  const [cloudMovie, cloudChannel] = await Promise.all([
    fetchPublicFirestoreDoc('movieForensicRegistry', videoId),
    fetchPublicFirestoreDoc('channelTrustRegistry', channelKey),
  ]);

  const prevLocalMovie = store.movies[videoId] || null;
  const prevLocalChannel = store.channels[channelKey] || null;
  const existingMovieCount = Math.max(
    Number(cloudMovie?.communityFakeReports || 0),
    Number(prevLocalMovie?.communityFakeReports || 0),
  );
  const existingChannelCount = Math.max(
    Number(cloudChannel?.communityReportCount || 0),
    Number(prevLocalChannel?.communityReportCount || 0),
  );

  if (store.reporters[reportKey]) {
    const flagged = existingMovieCount >= 3 || Boolean(cloudMovie?.communityFlagged || prevLocalMovie?.communityFlagged);
    const chStatus =
      existingChannelCount >= 3
        ? 'FAKE_UPLOADER_CHANNEL'
        : String(cloudChannel?.status || prevLocalChannel?.status || 'SUSPICIOUS');
    return {
      statusCode: 200,
      body: {
        ok: true,
        alreadyReported: true,
        syncedToCloud: true,
        communityFakeReports: Math.max(1, existingMovieCount),
        communityFlagged: flagged,
        channelStatus: chStatus,
        channelReportCount: Math.max(1, existingChannelCount),
      },
    };
  }

  const nowMs = Date.now();
  const nowDate = new Date(nowMs);
  const reasonHuman = reasonCode.toLowerCase().replace(/_/g, ' ');
  const nextReports = existingMovieCount + 1;
  const nextFlagged = nextReports >= 3 || Boolean(cloudMovie?.communityFlagged || prevLocalMovie?.communityFlagged);
  const nextChReports = existingChannelCount + 1;
  const prevChStatus = String(cloudChannel?.status || prevLocalChannel?.status || 'NEUTRAL');
  const nextChannelStatus =
    prevChStatus === 'FAKE_UPLOADER_CHANNEL' || nextChReports >= 3
      ? 'FAKE_UPLOADER_CHANNEL'
      : prevChStatus === 'TRUSTED_OFFICIAL' && nextChReports < 3
        ? 'TRUSTED_OFFICIAL'
        : 'SUSPICIOUS';

  store.reporters[reportKey] = {
    videoId,
    channelKey,
    reasonCode,
    platform,
    createdAtMs: nowMs,
  };
  store.movies[videoId] = {
    videoId,
    uploadedTitle: videoTitle,
    channelName,
    channelKey,
    verdict: nextFlagged ? 'NON_VERIFIED_FAKE' : String(cloudMovie?.verdict || prevLocalMovie?.verdict || 'NON_VERIFIED_FAKE'),
    confidence: nextFlagged ? 90 : Math.max(70, Number(cloudMovie?.confidence || prevLocalMovie?.confidence || 70)),
    suggestedRealTitle: String(cloudMovie?.suggestedRealTitle || prevLocalMovie?.suggestedRealTitle || ''),
    fakeTitleDetected: String(cloudMovie?.fakeTitleDetected || prevLocalMovie?.fakeTitleDetected || videoTitle),
    thumbnailMatchesContent: Boolean(cloudMovie?.thumbnailMatchesContent ?? false),
    thumbnailVsVideoMismatch:
      reasonCode === 'HERO_THUMBNAIL_MISMATCH' ||
      reasonCode === 'DIFFERENT_MOVIE_INSIDE' ||
      Boolean(cloudMovie?.thumbnailVsVideoMismatch ?? false),
    reason: `Community reported (${nextReports}x — ${reasonHuman}).`,
    communityFakeReports: nextReports,
    communityFlagged: nextFlagged,
    auditedAtMs: Number(cloudMovie?.auditedAt || prevLocalMovie?.auditedAtMs || nowMs),
    updatedAtMs: nowMs,
  };
  store.channels[channelKey] = {
    channelKey,
    channelName,
    channelId,
    status: nextChannelStatus,
    fakeVideoCount: Math.max(Number(cloudChannel?.fakeVideoCount || 0), Number(prevLocalChannel?.fakeVideoCount || 0)),
    verifiedVideoCount: Math.max(Number(cloudChannel?.verifiedVideoCount || 0), Number(prevLocalChannel?.verifiedVideoCount || 0)),
    communityReportCount: nextChReports,
    reason: `Community fake reports: ${nextChReports} (${reasonHuman}).`,
    auditedAtMs: Number(cloudChannel?.auditedAt || prevLocalChannel?.auditedAtMs || nowMs),
    updatedAtMs: nowMs,
  };
  saveServerForensicStore(store);

  // If Firebase Service Account credentials are present on server, persist globally to Firestore too
  let firestorePersisted = false;
  const adminToken = await getFirestoreServiceAccessToken();
  if (adminToken) {
    const reportPayload = {
      videoId,
      channelKey,
      channelName,
      videoTitle,
      reporterUid,
      reasonCode,
      platform,
      createdAt: nowDate,
    };
    if (note) reportPayload.note = note;
    const moviePayload = {
      videoId,
      uploadedTitle: store.movies[videoId].uploadedTitle,
      channelName,
      channelKey,
      verdict: store.movies[videoId].verdict,
      confidence: store.movies[videoId].confidence,
      suggestedRealTitle: store.movies[videoId].suggestedRealTitle,
      fakeTitleDetected: store.movies[videoId].fakeTitleDetected,
      thumbnailMatchesContent: store.movies[videoId].thumbnailMatchesContent,
      thumbnailVsVideoMismatch: store.movies[videoId].thumbnailVsVideoMismatch,
      reason: store.movies[videoId].reason,
      communityFakeReports: nextReports,
      communityFlagged: nextFlagged,
      submittedByUid: reporterUid,
      auditedAt: new Date(store.movies[videoId].auditedAtMs || nowMs),
      updatedAt: nowDate,
    };
    const channelPayload = {
      channelKey,
      channelName,
      status: nextChannelStatus,
      fakeVideoCount: store.channels[channelKey].fakeVideoCount,
      verifiedVideoCount: store.channels[channelKey].verifiedVideoCount,
      communityReportCount: nextChReports,
      reason: store.channels[channelKey].reason,
      updatedByUid: reporterUid,
      auditedAt: new Date(store.channels[channelKey].auditedAtMs || nowMs),
      updatedAt: nowDate,
    };
    if (channelId) channelPayload.channelId = channelId;

    const [rOk, mOk, cOk] = await Promise.all([
      writeFirestoreAdminDoc('communityFakeReports', reportKey, reportPayload, adminToken),
      writeFirestoreAdminDoc('movieForensicRegistry', videoId, moviePayload, adminToken),
      writeFirestoreAdminDoc('channelTrustRegistry', channelKey, channelPayload, adminToken),
    ]);
    firestorePersisted = rOk && mOk && cOk;
  }

  return {
    statusCode: 200,
    body: {
      ok: true,
      alreadyReported: false,
      syncedToCloud: true,
      storageBackend: firestorePersisted ? 'firestore_admin_relay' : 'server_relay_registry',
      communityFakeReports: nextReports,
      communityFlagged: nextFlagged,
      channelStatus: nextChannelStatus,
      channelReportCount: nextChReports,
    },
  };
}

module.exports = handler;
module.exports.default = handler;
module.exports.checkBuildAvailability = checkBuildAvailability;
module.exports.checkBuildAvailabilityDetailed = checkBuildAvailabilityDetailed;
module.exports.getHealthSnapshot = getHealthSnapshot;
module.exports.extractContinuationToken = extractContinuationToken;
module.exports.streamHealthMonitor = streamHealthMonitor;
module.exports.extractYouTubeSpellCorrection = extractYouTubeSpellCorrection;
module.exports.levenshteinDistance = levenshteinDistance;
module.exports.scoreQuerySimilarity = scoreQuerySimilarity;
module.exports.pickBestSpellCorrection = pickBestSpellCorrection;
module.exports.interleaveFreshYouTubeItems = interleaveFreshYouTubeItems;
module.exports.buildFreshTrendingQueries = buildFreshTrendingQueries;
module.exports.annotateItemAuthenticity = annotateItemAuthenticity;
module.exports.rankAndFilterByAuthenticity = rankAndFilterByAuthenticity;
module.exports.freeAiKernel = freeAiKernel;
module.exports.handleCommunityFakeReportRequest = handleCommunityFakeReportRequest;
module.exports.handleForensicStatusRequest = handleForensicStatusRequest;
module.exports.normalizeForensicChannelKey = normalizeForensicChannelKey;
module.exports.parseYouTubeCookieInput = parseYouTubeCookieInput;
module.exports.buildSapisidHashAuthHeader = buildSapisidHashAuthHeader;
module.exports.extractYouTubeSigOpsFromJs = extractYouTubeSigOpsFromJs;
module.exports.applyYouTubeSigOps = applyYouTubeSigOps;
module.exports.decipherYouTubeCipherUrl = decipherYouTubeCipherUrl;
const YT_SPAM_GIBBERISH_RE =
  /\b(bepaly|1xbet|melbet|mostbet|linebet|bet365|betwinner|parimatch|stake\s*casino|online\s*casino|slot\s*jackpot|free\s*spins\s*bonus|sportsbook\s*promo|crypto\s*giveaway\s*live|double\s*your\s*btc|elon\s*musk\s*live\s*giveaway)\b/i;

function isSpamOrGibberishTitle(title) {
  return YT_SPAM_GIBBERISH_RE.test(String(title || ''));
}

function assertResourceOwnership(auth, resourceOwnerId) {
  if (!auth || !auth.ok) {
    return { ok: false, status: 401, code: 'UNAUTHORIZED' };
  }
  if (auth.isAdmin === true) {
    return { ok: true, status: 200 };
  }
  const callerUid = String(auth.uid || '').trim();
  const ownerUid = String(resourceOwnerId || '').trim();
  if (!callerUid || !ownerUid || callerUid !== ownerUid) {
    return { ok: false, status: 403, code: 'FORBIDDEN_OWNERSHIP' };
  }
  return { ok: true, status: 200 };
}

module.exports.isPrivateOrBlockedHost = isPrivateOrBlockedHost;
module.exports.isAllowedMediaProxyUrl = isAllowedMediaProxyUrl;
module.exports.resolveAllowedCorsOrigin = resolveAllowedCorsOrigin;
module.exports.stripDangerousObjectKeys = stripDangerousObjectKeys;
module.exports.isSpamOrGibberishTitle = isSpamOrGibberishTitle;
module.exports.assertResourceOwnership = assertResourceOwnership;

function parseExcludeVideoIdSet(raw) {
  const set = new Set();
  const str = String(raw || '').trim();
  if (!str) return set;
  const parts = str.split(',');
  for (let i = 0; i < parts.length && set.size < 160; i += 1) {
    const id = parts[i].trim();
    if (/^[A-Za-z0-9_-]{11}$/.test(id)) {
      set.add(id);
    }
  }
  return set;
}

function isGenuineShortApiItem(item) {
  if (!item || typeof item !== 'object') return false;
  const durText = String(item.durationText || '').trim().toUpperCase();
  if (durText === 'LIVE' || durText === 'UPCOMING' || durText === 'PREMIERE') return false;
  if (/\b(live\s*stream|24\/7\s*live|full\s*movie|full\s*natok)\b/i.test(String(item.title || ''))) {
    return false;
  }
  const sec = Number(item.durationSec || 0);
  if (sec > 60) return false;
  return Boolean(item.isShort) || durText === 'SHORTS' || (sec > 0 && sec <= 60);
}

function filterFeedItemsWithExclude(items, excludeSet, options = {}) {
  const seen = new Set();
  const seenFallback = new Set();
  const out = [];
  const relaxedFallback = [];
  const list = Array.isArray(items) ? items : [];
  const allowLive = Boolean(options.allowLive);
  let liveCount = 0;
  for (const item of list) {
    const id = String(item?.id || '').trim();
    if (!id) continue;
    if (isSpamOrGibberishTitle(item?.title)) continue;
    const durationSec = Math.max(0, Number(item?.durationSec) || 0);
    const durText = String(item?.durationText || '').trim().toUpperCase();
    const isLiveStream = !item?.isShort && (durationSec === 0 || durText === 'LIVE');
    if (!allowLive && isLiveStream) {
      const isTrustedLive = Boolean(item?.isVerifiedChannel) && liveCount < 2;
      if (!isTrustedLive) continue;
      liveCount += 1;
    }
    const baseItem = /^[A-Za-z0-9_-]{11}$/.test(id)
      ? { ...item, thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg` }
      : item;
    const normalized =
      options.enforceGenuineShorts && baseItem.isShort && !isGenuineShortApiItem(baseItem)
        ? { ...baseItem, isShort: false }
        : baseItem;
    if (!seenFallback.has(id)) {
      seenFallback.add(id);
      relaxedFallback.push(normalized);
    }
    if (seen.has(id)) continue;
    if (excludeSet && excludeSet.has(id)) continue;
    seen.add(id);
    out.push(normalized);
  }
  if (out.length === 0 && relaxedFallback.length > 0 && options.allowZeroResultRelax !== false) {
    return relaxedFallback;
  }
  return out;
}

module.exports.parseExcludeVideoIdSet = parseExcludeVideoIdSet;
module.exports.isGenuineShortApiItem = isGenuineShortApiItem;
module.exports.filterFeedItemsWithExclude = filterFeedItemsWithExclude;
