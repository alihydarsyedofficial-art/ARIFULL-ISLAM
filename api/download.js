const crypto = require('node:crypto');

const GITHUB_OWNER = String(process.env.GITHUB_OWNER || 'alihydarsyedofficial-art').trim();
const GITHUB_REPO = String(process.env.GITHUB_REPO || 'TRICK-A4IF').trim();
const VERSION_MANIFEST_URL = `https://raw.githubusercontent.com/${GITHUB_OWNER}/${GITHUB_REPO}/main/version-manifest.json`;
const VERSION_MANIFEST_API_URL = `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/contents/version-manifest.json?ref=main`;
const GITHUB_RELEASES_API_URL = `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/releases/tags/latest`;
const GITHUB_RELEASES_LIST_URL = `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/releases?per_page=10`;

const TRUSTED_RELEASE_HOSTS = new Set([
  'github.com',
  'api.github.com',
  'raw.githubusercontent.com',
  'objects.githubusercontent.com',
  'release-assets.githubusercontent.com',
  'github-releases.githubusercontent.com',
]);

const DEFAULT_ASSETS = {
  apk: {
    url: `https://github.com/${GITHUB_OWNER}/${GITHUB_REPO}/releases/download/latest/TRICK-A4IF-TUBE-Android.apk`,
    filename: 'TRICK-A4IF-TUBE-Android.apk',
    mime: 'application/vnd.android.package-archive',
  },
  exe: {
    url: `https://github.com/${GITHUB_OWNER}/${GITHUB_REPO}/releases/download/latest/TRICK-A4IF-TUBE-Setup.exe`,
    filename: 'TRICK-A4IF-TUBE-Setup.exe',
    mime: 'application/octet-stream',
  },
  'exe-portable': {
    url: `https://github.com/${GITHUB_OWNER}/${GITHUB_REPO}/releases/download/latest/TRICK-A4IF-TUBE-Portable.exe`,
    filename: 'TRICK-A4IF-TUBE-Portable.exe',
    mime: 'application/octet-stream',
  },
};

const PROXY_TOKEN_TTL_MS = 10 * 60 * 1000;
const ASSET_CACHE_TTL_MS = 60 * 1000;
const EPHEMERAL_FALLBACK_SECRET = crypto.randomBytes(32).toString('hex');
const resolvedAssetCache = new Map();

function getProxySigningSecret() {
  return (
    String(
      process.env.DOWNLOAD_PROXY_SECRET ||
        process.env.INTERNAL_API_TOKEN ||
        process.env.BUILD_API_TOKEN ||
        process.env.STORAGE_API_TOKEN ||
        '',
    ).trim() || EPHEMERAL_FALLBACK_SECRET
  );
}

function getInternalApiToken() {
  return String(
    process.env.INTERNAL_API_TOKEN ||
      process.env.BUILD_API_TOKEN ||
      process.env.STORAGE_API_TOKEN ||
      '',
  ).trim();
}

function getBuildStorageBucketBase() {
  return String(
    process.env.BUILD_STORAGE_BUCKET_URL ||
      process.env.STORAGE_BUCKET_URL ||
      process.env.BUILD_SERVER_BUCKET_URL ||
      '',
  )
    .trim()
    .replace(/\/+$/, '');
}

function normalizeAssetType(rawType) {
  const lower = String(rawType || 'apk').trim().toLowerCase();
  if (lower === 'exe' || lower === 'exe-portable') return lower;
  return 'apk';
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

function getGitHubReleaseToken() {
  return String(
    process.env.GITHUB_TOKEN || process.env.GH_TOKEN || process.env.RELEASE_GITHUB_TOKEN || '',
  ).trim();
}

function getDirectEnvOverrideUrl(normalizedType) {
  const raw =
    normalizedType === 'apk'
      ? process.env.APK_DOWNLOAD_URL
      : normalizedType === 'exe-portable'
        ? process.env.EXE_PORTABLE_DOWNLOAD_URL
        : process.env.EXE_DOWNLOAD_URL;
  return String(raw || '').trim();
}

function getConfiguredOverrideHosts() {
  const hosts = new Set();
  const candidates = [
    getBuildStorageBucketBase(),
    process.env.APK_DOWNLOAD_URL,
    process.env.EXE_DOWNLOAD_URL,
    process.env.EXE_PORTABLE_DOWNLOAD_URL,
  ];
  for (const raw of candidates) {
    const u = String(raw || '').trim();
    if (!u || !/^https:\/\//i.test(u)) continue;
    try {
      const host = new URL(u).hostname.toLowerCase();
      if (host && !isPrivateOrBlockedHost(host)) hosts.add(host);
    } catch {
      // ignore invalid URL
    }
  }
  return hosts;
}

function isSafeReleaseHttpsUrl(rawUrl) {
  if (typeof rawUrl !== 'string') return false;
  const trimmed = rawUrl.trim();
  if (!trimmed || trimmed.length > 2048) return false;
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:') return false;
    if (parsed.username || parsed.password) return false;
    const host = parsed.hostname.toLowerCase();
    if (isPrivateOrBlockedHost(host)) return false;
    if (TRUSTED_RELEASE_HOSTS.has(host)) return true;
    if (getConfiguredOverrideHosts().has(host)) return true;
    return false;
  } catch {
    return false;
  }
}

function sanitizeDownloadFilename(rawName, fallbackName) {
  const cleaned = String(rawName || '')
    .replace(/[^a-zA-Z0-9._-]/g, '_')
    .replace(/^[._]+/, '')
    .slice(0, 120);
  return cleaned || fallbackName;
}

function buildUpstreamHeaders(targetUrl, accept = 'application/octet-stream, application/vnd.android.package-archive, */*') {
  const headers = {
    Accept: accept,
    'User-Agent': 'TRICK-A4IF-TUBE-Downloader/3.2',
  };
  let host = '';
  try {
    host = new URL(targetUrl).hostname.toLowerCase();
  } catch {
    host = '';
  }

  const bucketBase = getBuildStorageBucketBase();
  let bucketHost = '';
  if (bucketBase && /^https:\/\//i.test(bucketBase)) {
    try {
      bucketHost = new URL(bucketBase).hostname.toLowerCase();
    } catch {
      bucketHost = '';
    }
  }

  if (bucketHost && host === bucketHost) {
    const internalToken = getInternalApiToken();
    if (internalToken) {
      headers.Authorization = `Bearer ${internalToken}`;
      headers['X-Internal-Api-Token'] = internalToken;
    }
    return headers;
  }

  const ghToken = getGitHubReleaseToken();
  if (ghToken && (host === 'api.github.com' || host === 'github.com' || host === 'raw.githubusercontent.com')) {
    headers.Authorization = `Bearer ${ghToken}`;
    if (host === 'api.github.com') {
      headers['X-GitHub-Api-Version'] = '2022-11-28';
      // Private GitHub release asset downloads require exact Accept: application/octet-stream
      if (/\/releases\/assets\/\d+/i.test(targetUrl)) {
        headers.Accept = 'application/octet-stream';
      }
    }
  }
  return headers;
}

/**
 * Follows GitHub/CDN redirects safely while stripping Authorization headers when crossing
 * from api.github.com to signed object-storage URLs (objects.githubusercontent.com / S3 / Azure).
 * Without stripping Authorization on redirect, private repo release asset downloads fail with 400/403.
 */
async function fetchAssetFollowingRedirects(targetUrl, options = {}, timeoutMs = 20000, signal = null) {
  if (!isSafeReleaseHttpsUrl(targetUrl)) {
    throw new Error('Blocked untrusted release asset URL.');
  }
  let currentUrl = targetUrl;
  let currentHeaders = { ...(options.headers || {}) };
  const method = options.method || 'GET';

  for (let hop = 0; hop <= 3; hop++) {
    const res = await fetchWithTimeout(
      currentUrl,
      {
        ...options,
        method,
        redirect: 'manual',
        headers: currentHeaders,
      },
      timeoutMs,
      signal,
    );
    if (res.status >= 300 && res.status < 400) {
      const location = res.headers.get('location');
      if (!location) return res;
      let nextUrl = '';
      try {
        nextUrl = new URL(location, currentUrl).toString();
      } catch {
        return res;
      }
      if (!isSafeReleaseHttpsUrl(nextUrl)) {
        return res;
      }
      try {
        await res.body?.cancel?.();
      } catch {
        // ignore cancel error
      }
      const prevHost = new URL(currentUrl).hostname.toLowerCase();
      const nextHost = new URL(nextUrl).hostname.toLowerCase();
      if (prevHost !== nextHost) {
        // Strip GitHub/internal auth headers on cross-host redirect to signed CDN/object URLs
        const stripped = {};
        for (const [k, v] of Object.entries(currentHeaders)) {
          const lower = k.toLowerCase();
          if (
            lower === 'authorization' ||
            lower === 'x-github-api-version' ||
            lower === 'x-internal-api-token'
          ) {
            continue;
          }
          stripped[k] = v;
        }
        currentHeaders = stripped;
      }
      currentUrl = nextUrl;
      continue;
    }
    return res;
  }

  throw new Error('Too many upstream redirects while fetching release asset.');
}

function signProxyRef(payload) {
  const body = Buffer.from(
    JSON.stringify({
      t: normalizeAssetType(payload.type),
      u: String(payload.url || ''),
      f: String(payload.filename || ''),
      e: Date.now() + PROXY_TOKEN_TTL_MS,
    }),
    'utf8',
  ).toString('base64url');
  const sig = crypto
    .createHmac('sha256', getProxySigningSecret())
    .update(`v1.${body}`)
    .digest('base64url');
  return `v1.${body}.${sig}`;
}

function verifyProxyRef(token) {
  const raw = String(token || '').trim();
  if (!raw || raw.length > 2048) return null;
  const parts = raw.split('.');
  if (parts.length !== 3 || parts[0] !== 'v1') return null;
  const [, body, providedSig] = parts;
  const expectedSig = crypto
    .createHmac('sha256', getProxySigningSecret())
    .update(`v1.${body}`)
    .digest('base64url');

  const a = Buffer.from(providedSig, 'utf8');
  const b = Buffer.from(expectedSig, 'utf8');
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
    return null;
  }

  try {
    const parsed = JSON.parse(Buffer.from(body, 'base64url').toString('utf8'));
    if (!parsed || typeof parsed !== 'object') return null;
    if (typeof parsed.e !== 'number' || parsed.e < Date.now()) return null;
    const type = normalizeAssetType(parsed.t);
    const url = String(parsed.u || '').trim();
    if (!isSafeReleaseHttpsUrl(url)) return null;
    const meta = DEFAULT_ASSETS[type] || DEFAULT_ASSETS.apk;
    return {
      type,
      url,
      filename: sanitizeDownloadFilename(parsed.f, meta.filename),
    };
  } catch {
    return null;
  }
}

async function fetchWithTimeout(url, options = {}, timeoutMs = 20000, externalSignal = null) {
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

function pickAssetDownloadUrl(asset) {
  const ghToken = getGitHubReleaseToken();
  const apiAssetUrl = String(asset?.url || '').trim();
  const browserUrl = String(asset?.browser_download_url || '').trim();
  // On private GitHub repos (where GITHUB_TOKEN is set), GitHub's REST API asset URL works
  // with Accept: application/octet-stream while browser_download_url returns 404.
  if (ghToken && isSafeReleaseHttpsUrl(apiAssetUrl) && /api\.github\.com\/repos\/.+\/releases\/assets\/\d+/i.test(apiAssetUrl)) {
    return apiAssetUrl;
  }
  if (isSafeReleaseHttpsUrl(browserUrl)) return browserUrl;
  if (isSafeReleaseHttpsUrl(apiAssetUrl)) return apiAssetUrl;
  return '';
}

function matchAssetFromList(assets, type) {
  if (!Array.isArray(assets)) return null;
  for (const a of assets) {
    const name = String(a?.name || '');
    const url = pickAssetDownloadUrl(a);
    if (!url) continue;
    if (type === 'apk' && /\.apk$/i.test(name)) {
      return {
        url,
        filename: sanitizeDownloadFilename(name, DEFAULT_ASSETS.apk.filename),
        size: Number(a?.size || 0) || null,
      };
    }
    if (type === 'exe' && /\.exe$/i.test(name) && /setup|installer/i.test(name)) {
      return {
        url,
        filename: sanitizeDownloadFilename(name, DEFAULT_ASSETS.exe.filename),
        size: Number(a?.size || 0) || null,
      };
    }
    if (type === 'exe-portable' && /\.exe$/i.test(name) && /portable/i.test(name)) {
      return {
        url,
        filename: sanitizeDownloadFilename(name, DEFAULT_ASSETS['exe-portable'].filename),
        size: Number(a?.size || 0) || null,
      };
    }
  }
  if (type === 'exe' || type === 'exe-portable') {
    const anyExe = assets.find((a) => /\.exe$/i.test(String(a?.name || '')) && Boolean(pickAssetDownloadUrl(a)));
    if (anyExe) {
      return {
        url: pickAssetDownloadUrl(anyExe),
        filename: sanitizeDownloadFilename(anyExe.name, DEFAULT_ASSETS[type].filename),
        size: Number(anyExe?.size || 0) || null,
      };
    }
  }
  return null;
}

async function resolveAssetTarget(type, signal = null) {
  const normalizedType = normalizeAssetType(type);
  const cached = resolvedAssetCache.get(normalizedType);
  if (cached && cached.expiresAt > Date.now()) {
    return cached.value;
  }

  const meta = DEFAULT_ASSETS[normalizedType] || DEFAULT_ASSETS.apk;

  // 1) Direct per-asset env override (Cloudflare R2, Firebase Storage, Backblaze, CDN — zero GitHub dependency)
  const directOverride = getDirectEnvOverrideUrl(normalizedType);
  if (directOverride && isSafeReleaseHttpsUrl(directOverride)) {
    const value = {
      url: directOverride,
      filename: meta.filename,
      size: null,
      busy: false,
    };
    resolvedAssetCache.set(normalizedType, { value, expiresAt: Date.now() + ASSET_CACHE_TTL_MS });
    return value;
  }

  // 2) Private/external build storage bucket override
  const bucketBase = getBuildStorageBucketBase();
  if (bucketBase && /^https:\/\//i.test(bucketBase)) {
    const value = {
      url: `${bucketBase}/${encodeURIComponent(meta.filename)}`,
      filename: meta.filename,
      size: null,
      busy: false,
    };
    resolvedAssetCache.set(normalizedType, { value, expiresAt: Date.now() + ASSET_CACHE_TTL_MS });
    return value;
  }

  let sawBusy = false;
  for (const apiUrl of [GITHUB_RELEASES_API_URL, GITHUB_RELEASES_LIST_URL]) {
    try {
      const relRes = await fetchWithTimeout(
        apiUrl,
        { headers: buildUpstreamHeaders(apiUrl, 'application/vnd.github+json') },
        7000,
        signal,
      );
      if (relRes.status === 429 || relRes.status === 502 || relRes.status === 503 || relRes.status === 504) {
        sawBusy = true;
      }
      if (relRes.ok) {
        const rel = await relRes.json();
        const releases = Array.isArray(rel) ? rel : [rel];
        for (const r of releases) {
          if (r?.draft) continue;
          const matched = matchAssetFromList(r?.assets, normalizedType);
          if (matched) {
            const value = { ...matched, busy: false };
            resolvedAssetCache.set(normalizedType, { value, expiresAt: Date.now() + ASSET_CACHE_TTL_MS });
            return value;
          }
        }
      }
    } catch (err) {
      if (err?.name === 'AbortError' || err?.name === 'TimeoutError') sawBusy = true;
    }
  }

  const manifestSources = getGitHubReleaseToken()
    ? [
        { url: VERSION_MANIFEST_API_URL, accept: 'application/vnd.github.raw+json' },
        { url: VERSION_MANIFEST_URL, accept: 'application/json' },
      ]
    : [{ url: VERSION_MANIFEST_URL, accept: 'application/json' }];

  for (const src of manifestSources) {
    try {
      const res = await fetchWithTimeout(
        src.url,
        { headers: buildUpstreamHeaders(src.url, src.accept) },
        6000,
        signal,
      );
      if (res.status === 429 || res.status === 502 || res.status === 503 || res.status === 504) {
        sawBusy = true;
      }
      if (res.ok) {
        const json = await res.json();
        const candidate =
          normalizedType === 'apk'
            ? json?.apkUrl
            : normalizedType === 'exe-portable'
              ? json?.exePortableUrl || json?.exeUrl
              : json?.exeUrl;
        if (isSafeReleaseHttpsUrl(candidate)) {
          const value = { url: candidate.trim(), filename: meta.filename, size: null, busy: false };
          resolvedAssetCache.set(normalizedType, { value, expiresAt: Date.now() + ASSET_CACHE_TTL_MS });
          return value;
        }
      }
    } catch (err) {
      if (err?.name === 'AbortError' || err?.name === 'TimeoutError') sawBusy = true;
    }
  }

  return { url: meta.url, filename: meta.filename, size: null, busy: sawBusy };
}

function isBinaryContentType(ct) {
  const lower = String(ct || '').toLowerCase();
  if (!lower) return true;
  return !lower.includes('text/html') && !lower.includes('application/json') && !lower.includes('text/plain');
}

function isBusyStatus(statusCode) {
  return statusCode === 429 || statusCode === 502 || statusCode === 503 || statusCode === 504;
}

function hasExpectedBinaryMagic(type, firstChunk) {
  if (!firstChunk || firstChunk.byteLength < 2) return false;
  const b0 = firstChunk[0];
  const b1 = firstChunk[1];
  if (type === 'apk') {
    // ZIP/APK magic: PK (0x50 0x4B)
    return b0 === 0x50 && b1 === 0x4b;
  }
  // Windows PE/EXE magic: MZ (0x4D 0x5A)
  return b0 === 0x4d && b1 === 0x5a;
}

async function probeAssetAvailability(targetUrl, signal = null) {
  try {
    const isGitHubApiAsset = /api\.github\.com\/repos\/.+\/releases\/assets\/\d+/i.test(targetUrl);
    // GitHub API release asset endpoint supports GET + Range (not HEAD) for 302 redirect to signed object URL
    const headRes = isGitHubApiAsset
      ? { ok: false, status: 405, headers: new Headers() }
      : await fetchAssetFollowingRedirects(
          targetUrl,
          {
            method: 'HEAD',
            headers: buildUpstreamHeaders(targetUrl),
          },
          9000,
          signal,
        );
    const ct = String(headRes.headers.get('content-type') || '').toLowerCase();
    if ((headRes.ok || headRes.status === 206) && isBinaryContentType(ct)) {
      const contentLen = Number(headRes.headers.get('content-length') || 0);
      return {
        available: true,
        busy: false,
        statusCode: headRes.status,
        contentLength: Number.isFinite(contentLen) && contentLen > 0 ? contentLen : null,
      };
    }

    if (headRes.status === 405 || headRes.status === 403 || headRes.status === 400) {
      const rangeRes = await fetchAssetFollowingRedirects(
        targetUrl,
        {
          method: 'GET',
          headers: {
            ...buildUpstreamHeaders(targetUrl),
            Range: 'bytes=0-3',
          },
        },
        9000,
        signal,
      );
      const rct = String(rangeRes.headers.get('content-type') || '').toLowerCase();
      try {
        await rangeRes.body?.cancel?.();
      } catch {
        // ignore cancel errors
      }
      if ((rangeRes.ok || rangeRes.status === 206) && isBinaryContentType(rct)) {
        const cr = String(rangeRes.headers.get('content-range') || '');
        const match = cr.match(/\/(\d+)$/);
        const total = match ? Number(match[1]) : Number(rangeRes.headers.get('content-length') || 0);
        return {
          available: true,
          busy: false,
          statusCode: rangeRes.status,
          contentLength: Number.isFinite(total) && total > 0 ? total : null,
        };
      }
      return {
        available: false,
        busy: isBusyStatus(rangeRes.status),
        statusCode: rangeRes.status,
        contentLength: null,
      };
    }

    return {
      available: false,
      busy: isBusyStatus(headRes.status),
      statusCode: headRes.status,
      contentLength: null,
    };
  } catch (err) {
    const busy = err?.name === 'AbortError' || err?.name === 'TimeoutError';
    return {
      available: false,
      busy,
      statusCode: busy ? 504 : 0,
      contentLength: null,
    };
  }
}

async function checkBuildAvailabilityDetailed(type = 'apk', signal = null) {
  const normalizedType = normalizeAssetType(type);
  const meta = DEFAULT_ASSETS[normalizedType] || DEFAULT_ASSETS.apk;
  const resolvedTarget = await resolveAssetTarget(normalizedType, signal);
  const filename = resolvedTarget.filename || meta.filename;
  const probe = await probeAssetAvailability(resolvedTarget.url, signal);

  if (probe.available) {
    const signedRef = signProxyRef({
      type: normalizedType,
      url: resolvedTarget.url,
      filename,
    });
    return {
      ok: true,
      available: true,
      busy: false,
      status: 'available',
      statusCode: probe.statusCode || 200,
      type: normalizedType,
      filename,
      contentLength: probe.contentLength || resolvedTarget.size || null,
      signedRef,
      proxyPath: `/api/download/proxy?url=${encodeURIComponent(signedRef)}`,
      error: null,
    };
  }

  const busy = Boolean(probe.busy || resolvedTarget.busy);
  return {
    ok: true,
    available: false,
    busy,
    status: busy ? 'busy' : 'unavailable',
    statusCode: probe.statusCode || (busy ? 503 : 404),
    type: normalizedType,
    filename,
    contentLength: null,
    signedRef: null,
    proxyPath: `/api/download/proxy?url=${encodeURIComponent(`installer:${normalizedType}`)}`,
    error: busy
      ? 'Service Busy — build server is temporarily overloaded. Please try again in a moment.'
      : 'Build Unavailable — official installer package is still being built or not yet published. Please try again shortly.',
  };
}

async function checkBuildAvailability(type = 'apk', signal = null) {
  const details = await checkBuildAvailabilityDetailed(type, signal);
  return Boolean(details.available);
}

function sendJson(res, statusCode, payload) {
  res.statusCode = statusCode;
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('Strict-Transport-Security', 'max-age=31536000; includeSubDomains');
  res.setHeader('X-Content-Type-Options', 'nosniff');
  if (typeof res.removeHeader === 'function') res.removeHeader('X-Powered-By');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Content-Security-Policy', "frame-ancestors 'none'");
  res.setHeader('Cross-Origin-Opener-Policy', 'same-origin-allow-popups');
  res.setHeader('Cross-Origin-Resource-Policy', 'same-site');
  res.setHeader('Referrer-Policy', 'strict-origin-when-cross-origin');
  res.setHeader('Permissions-Policy', 'camera=(), microphone=(), geolocation=()');
  res.end(JSON.stringify(payload));
}

async function handler(req, res) {
  const reqAbort = new AbortController();
  const onClientClose = () => {
    if (res.writableEnded || res.destroyed) {
      reqAbort.abort();
    }
  };
  res.on('close', onClientClose);

  try {
    const reqUrl = new URL(req.url || '/api/download', 'https://localhost');
    const pathname = reqUrl.pathname || '/api/download';
    const rawType = String(req.query?.type || reqUrl.searchParams.get('type') || 'apk').toLowerCase();
    const isProbe =
      String(req.query?.probe || reqUrl.searchParams.get('probe') || '').trim() === '1';
    const rawProxyParam = String(req.query?.url || reqUrl.searchParams.get('url') || '').trim();
    const isProxyRoute = pathname.endsWith('/proxy') || Boolean(rawProxyParam);

    if (isProbe) {
      const type = normalizeAssetType(rawType);
      const details = await checkBuildAvailabilityDetailed(type, reqAbort.signal);
      sendJson(res, 200, details);
      return;
    }

    let type = normalizeAssetType(rawType);
    let targetUrl = '';
    let downloadFilename = (DEFAULT_ASSETS[type] || DEFAULT_ASSETS.apk).filename;

    if (isProxyRoute && rawProxyParam) {
      if (rawProxyParam.startsWith('installer:')) {
        type = normalizeAssetType(rawProxyParam.slice('installer:'.length));
        const resolved = await resolveAssetTarget(type, reqAbort.signal);
        targetUrl = resolved.url;
        downloadFilename = resolved.filename || (DEFAULT_ASSETS[type] || DEFAULT_ASSETS.apk).filename;
      } else {
        const verified = verifyProxyRef(rawProxyParam);
        if (!verified) {
          sendJson(res, 403, {
            ok: false,
            status: 'forbidden',
            error: 'Invalid or expired download proxy token. Please retry the download.',
          });
          return;
        }
        type = verified.type;
        targetUrl = verified.url;
        downloadFilename = verified.filename;
      }
    } else {
      const resolved = await resolveAssetTarget(type, reqAbort.signal);
      targetUrl = resolved.url;
      downloadFilename = resolved.filename || (DEFAULT_ASSETS[type] || DEFAULT_ASSETS.apk).filename;
    }

    const meta = DEFAULT_ASSETS[type] || DEFAULT_ASSETS.apk;
    const upstreamHeaders = buildUpstreamHeaders(targetUrl);
    const incomingRange = String(req.headers?.range || '').trim();
    if (/^bytes=\d*-\d*$/i.test(incomingRange)) {
      upstreamHeaders.Range = incomingRange;
    }

    const upstream = await fetchAssetFollowingRedirects(
      targetUrl,
      {
        method: req.method === 'HEAD' ? 'HEAD' : 'GET',
        headers: upstreamHeaders,
      },
      30000,
      reqAbort.signal,
    );

    if (!upstream.ok && upstream.status !== 206) {
      const busy = isBusyStatus(upstream.status);
      sendJson(res, busy ? 503 : upstream.status === 404 ? 404 : 502, {
        ok: false,
        busy,
        status: busy ? 'busy' : 'unavailable',
        error: busy
          ? 'Service Busy — build server is temporarily overloaded. Please try again in a moment.'
          : 'Build Unavailable — installer package is still being built or temporarily unavailable. Please try again shortly.',
      });
      return;
    }

    const contentType = String(upstream.headers.get('content-type') || '').toLowerCase();
    if (!isBinaryContentType(contentType)) {
      sendJson(res, 404, {
        ok: false,
        busy: false,
        status: 'unavailable',
        error: 'Build Unavailable — installer package is not ready yet. Please try again shortly.',
      });
      return;
    }

    if (req.method === 'HEAD') {
      res.statusCode = upstream.status === 206 ? 206 : 200;
      res.setHeader('Content-Type', meta.mime);
      res.setHeader('Content-Disposition', `attachment; filename="${downloadFilename}"`);
      res.setHeader('X-Content-Type-Options', 'nosniff');
      res.setHeader('Cache-Control', 'no-store');
      const contentLen = upstream.headers.get('content-length');
      if (contentLen) res.setHeader('Content-Length', contentLen);
      const acceptRanges = upstream.headers.get('accept-ranges');
      if (acceptRanges) res.setHeader('Accept-Ranges', acceptRanges);
      res.end();
      return;
    }

    if (!upstream.body) {
      sendJson(res, 502, {
        ok: false,
        busy: false,
        status: 'unavailable',
        error: 'Build Unavailable — empty installer response.',
      });
      return;
    }

    const reader = upstream.body.getReader();
    let firstRead = null;
    try {
      while (true) {
        const chunk = await reader.read();
        if (chunk.done) break;
        if (chunk.value && chunk.value.byteLength > 0) {
          firstRead = Buffer.from(chunk.value);
          break;
        }
      }
    } catch {
      firstRead = null;
    }

    const isOffsetRange = incomingRange && !/^bytes=0-/i.test(incomingRange);
    if (!firstRead || (!isOffsetRange && !hasExpectedBinaryMagic(type, firstRead))) {
      try {
        await reader.cancel();
      } catch {
        // ignore
      }
      sendJson(res, 502, {
        ok: false,
        busy: false,
        status: 'unavailable',
        error: 'Build Unavailable — installer package failed binary integrity verification.',
      });
      return;
    }

    res.statusCode = upstream.status === 206 ? 206 : 200;
    res.setHeader('Content-Type', meta.mime);
    res.setHeader('Content-Disposition', `attachment; filename="${downloadFilename}"`);
    res.setHeader('X-Content-Type-Options', 'nosniff');
    res.setHeader('Cache-Control', 'no-store');
    res.setHeader('Accept-Ranges', upstream.headers.get('accept-ranges') || 'bytes');
    const contentLen = upstream.headers.get('content-length');
    if (contentLen) res.setHeader('Content-Length', contentLen);
    const contentRange = upstream.headers.get('content-range');
    if (contentRange) res.setHeader('Content-Range', contentRange);

    try {
      const okFirst = res.write(firstRead);
      if (!okFirst && !res.writableEnded && !res.destroyed) {
        await new Promise((resolve) => res.once('drain', resolve));
      }
      while (!res.writableEnded && !res.destroyed && !reqAbort.signal.aborted) {
        const { done, value } = await reader.read();
        if (done) break;
        if (value && value.byteLength > 0) {
          const ok = res.write(Buffer.from(value));
          if (!ok && !res.writableEnded && !res.destroyed) {
            await new Promise((resolve) => res.once('drain', resolve));
          }
        }
      }
    } finally {
      try {
        reader.releaseLock();
      } catch {
        // ignore lock release error
      }
    }
    if (!res.writableEnded && !res.destroyed) res.end();
  } catch (err) {
    const busy = err?.name === 'AbortError' || err?.name === 'TimeoutError';
    if (!res.headersSent) {
      sendJson(res, busy ? 504 : 500, {
        ok: false,
        busy,
        status: busy ? 'busy' : 'unavailable',
        error: busy
          ? 'Service Busy — download timed out. Please try again in a moment.'
          : 'Download stream temporarily unavailable. Please try again.',
      });
    } else if (!res.writableEnded && !res.destroyed) {
      res.end();
    }
  } finally {
    res.off('close', onClientClose);
  }
}

handler.checkBuildAvailability = checkBuildAvailability;
handler.checkBuildAvailabilityDetailed = checkBuildAvailabilityDetailed;
handler._internal = {
  signProxyRef,
  verifyProxyRef,
  hasExpectedBinaryMagic,
  isPrivateOrBlockedHost,
  isSafeReleaseHttpsUrl,
  clearCache: () => resolvedAssetCache.clear(),
};

module.exports = handler;
module.exports.default = handler;
module.exports.checkBuildAvailability = checkBuildAvailability;
module.exports.checkBuildAvailabilityDetailed = checkBuildAvailabilityDetailed;
module.exports._internal = handler._internal;
