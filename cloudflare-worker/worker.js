/**
 * TRICK A4IF TUBE — Free Cloudflare Worker Edge Relay (v2.0 — 5-Layer Edge Engine)
 * Zero-cost edge caching, direct Cloudflare Edge stream extraction & byte-range streaming
 * (100,000 free requests/day on Cloudflare Workers Free tier).
 *
 * 5-Layer Backup Architecture:
 * - Stream Resolution (`action=streams`):
 *   1. Direct InnerTube Tier 1 (ANDROID_VR + IOS) signed directly for Cloudflare Edge IP (zero IP-mismatch 403!)
 *   2. Direct InnerTube Tier 2 Unblockers (TVHTML5_SIMPLY_EMBEDDED_PLAYER + ANDROID_TESTSUITE + WEB_EMBEDDED_PLAYER)
 *   3. Piped Mirror Cluster (parallel fast race)
 *   4. Invidious Mirror Cluster (parallel fast race)
 *   5. Optional External Origin API fallback (`ORIGIN_API_BASE` if explicitly configured)
 * - Media Proxy (`action=proxy`):
 *   - Multi-UA automatic 403 retry (`vr` -> `android` -> `ios` -> `kids` -> `browser`)
 *   - Safe redirect follower with SSRF allowlist
 *   - Open-ended Range chunking (2MB slices) for instant mobile video start & zero stall
 * - Feeds (`trending` / `search` / `suggest`):
 *   - Edge-cached origin relay with automatic Piped/Invidious fallback if origin fails
 */

import { handleSecurityAndAdminRoute } from './src/securityRoutes.js';
import { handleSubtitleTracks, handleSubtitleTranslate } from './src/subtitles.js';
import { handleRecommendations } from './src/recommendations.js';
import { WORKER_VERSION, isPrivateOrMetadataHost, readSafeJsonBody, sanitizeJsonObject,
  assertResourceOwnership,
  isSpamOrGibberishTitle,
} from './src/config.js';

const DEFAULT_ORIGIN_API = '';
const VIDEO_ID_REGEX = /^[a-zA-Z0-9_-]{11}$/;

const ALLOWED_MEDIA_HOST_SUFFIXES = [
  'googlevideo.com',
  'youtube.com',
  'youtu.be',
  'ytimg.com',
  'ggpht.com',
  'piped.yt',
  'kavin.rocks',
  'privacy.com.de',
  'adminforge.de',
  'ducks.party',
  'leptons.xyz',
  'darkness.services',
  'drgns.space',
  'owo.si',
  'codespace.cz',
  'projectsegfau.lt',
  'r4fo.com',
  'privacydev.net',
  'nadeko.net',
  'perditum.com',
  'nerdvpn.de',
  'privacyredirect.com',
  'tiekoetter.com',
  'chocolatemoo53.com',
  'yewtu.be',
  'melmac.space',
  'tux.pizza',
  'protokolla.fi',
  'datura.network',
  'cobalt.tools',
  'imput.net',
  'hyper.lol',
  'private.coffee',
  'nosebs.ru',
];

const PIPED_INSTANCES = [
  'https://api.piped.private.coffee',
  'https://pipedapi.ducks.party',
  'https://pipedapi.kavin.rocks',
  'https://pipedapi.leptons.xyz',
  'https://pipedapi-libre.kavin.rocks',
  'https://pipedapi.reallyaweso.me',
];

const INVIDIOUS_INSTANCES = [
  'https://inv.nadeko.net',
  'https://invidious.nerdvpn.de',
  'https://invidious.tiekoetter.com',
  'https://yt.chocolatemoo53.com',
  'https://yewtu.be',
  'https://invidious.darkness.services',
];

const UA_PROFILES = {
  vr: 'com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip',
  vr_171: 'com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip',
  android: 'com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip',
  ios: 'com.google.ios.youtube/20.11.6 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)',
  kids: 'com.google.android.apps.youtube.kids/10.10.2 (Linux; U; Android 14) gzip',
  tv: 'Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version',
  tv_embedded: 'Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version',
  web_safari:
    'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15',
  web_embedded:
    'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36',
  browser:
    'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36',
};

const CACHEABLE_JSON_ACTIONS = new Set([
  'trending',
  'search',
  'related',
  'suggest',
  'captions',
  'version',
]);

const STATIC_ALLOWED_ORIGIN_HOSTS = new Set([
  'localhost',
  '127.0.0.1',
]);

function resolveAllowedCorsOrigin(rawOrigin, extraAllowedCsv = '', requestHost = '') {
  const origin = String(rawOrigin || '').trim();
  if (!origin || origin === 'null') return '';
  if (origin.startsWith('file://') || origin.startsWith('capacitor://') || origin.startsWith('app://')) {
    return origin;
  }
  const extraSet = new Set(
    String(extraAllowedCsv || '')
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
    if (STATIC_ALLOWED_ORIGIN_HOSTS.has(host)) return origin;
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

function corsHeaders(extra = {}, allowedOrigin = '') {
  const base = {
    'X-Content-Type-Options': 'nosniff',
    'Referrer-Policy': 'strict-origin-when-cross-origin',
    'X-Frame-Options': 'DENY',
    'Permissions-Policy': 'camera=(), microphone=(), geolocation=()',
    'Strict-Transport-Security': 'max-age=31536000; includeSubDomains',
    'Access-Control-Allow-Methods': 'GET, POST, PUT, DELETE, HEAD, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type, Range, Accept, Authorization, X-Device-Id, X-App-Platform',
    'Access-Control-Expose-Headers':
      'Content-Length, Content-Range, Content-Type, Accept-Ranges, Content-Disposition, X-Resolved-Media-Mime, X-Upstream-Content-Type, X-Edge-Cache, X-Edge-Colo, X-Worker-Version, X-Mirror-Host, X-Rate-Limited, X-Probe-Latency-Ms',
    'Vary': 'Origin',
    ...extra,
  };
  if (allowedOrigin) {
    base['Access-Control-Allow-Origin'] = allowedOrigin;
  }
  return base;
}

function applyAllowedOriginHeader(response, allowedOrigin) {
  if (!response) return response;
  const headers = new Headers(response.headers);
  if (allowedOrigin) {
    headers.set('Access-Control-Allow-Origin', allowedOrigin);
  } else {
    headers.delete('Access-Control-Allow-Origin');
  }
  headers.set('Vary', 'Origin');
  return new Response(response.body, {
    status: response.status,
    statusText: response.statusText,
    headers,
  });
}

function isAllowedUpstreamMediaUrl(rawUrl) {
  try {
    const parsed = new URL(String(rawUrl || '').trim());
    if (parsed.protocol !== 'https:') return false;
    if (parsed.username || parsed.password) return false;
    if (parsed.port && parsed.port !== '443') return false;
    const host = parsed.hostname.toLowerCase().replace(/^\[|\]$/g, '');
    if (!host || isPrivateOrMetadataHost(host)) {
      return false;
    }
    return ALLOWED_MEDIA_HOST_SUFFIXES.some(
      (suffix) => host === suffix || host.endsWith(`.${suffix}`),
    );
  } catch {
    return false;
  }
}

function inferNormalizedAudioMime(targetUrl, upstreamContentType) {
  const ct = String(upstreamContentType || '').toLowerCase();
  const u = String(targetUrl || '').toLowerCase();
  if (
    u.includes('itag=140') ||
    u.includes('itag=139') ||
    u.includes('itag=141') ||
    u.includes('mime=audio%2fmp4') ||
    u.includes('mime=audio/mp4') ||
    (ct.includes('video/mp4') && /codecs=["']?mp4a/i.test(ct) && !/avc1|av01|vp0?9|hev1|hvc1/i.test(ct))
  ) {
    return 'audio/mp4';
  }
  return ct.split(';')[0].trim() || 'application/octet-stream';
}

async function fetchWithTimeout(url, options = {}, timeoutMs = 4500, externalSignal = null) {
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

function decodeCookieBase64IfNeeded(raw) {
  const trimmed = String(raw || '').trim();
  if (!trimmed) return '';
  try {
    if (typeof atob === 'function') {
      const bin = atob(trimmed.replace(/\s+/g, ''));
      const bytes = new Uint8Array(bin.length);
      for (let i = 0; i < bin.length; i += 1) bytes[i] = bin.charCodeAt(i);
      return new TextDecoder().decode(bytes);
    }
  } catch {
    return trimmed;
  }
  return trimmed;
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

function resolveEdgeYouTubeCookies(env = {}) {
  const raw =
    env?.YOUTUBE_COOKIES_TXT ||
    (env?.YOUTUBE_COOKIE_B64 ? decodeCookieBase64IfNeeded(env.YOUTUBE_COOKIE_B64) : '') ||
    env?.YOUTUBE_COOKIE ||
    env?.YT_COOKIE ||
    '';
  return parseYouTubeCookieInput(raw);
}

async function sha1HexEdge(input) {
  const data = new TextEncoder().encode(String(input));
  const digest = await crypto.subtle.digest('SHA-1', data);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

async function buildEdgeSapisidHashAuthHeader(
  cookies,
  origin = 'https://www.youtube.com',
  nowSec = Math.floor(Date.now() / 1000),
) {
  if (!cookies || typeof cookies !== 'object') return '';
  const parts = [];
  const entries = [
    ['SAPISIDHASH', cookies.SAPISID || cookies['__Secure-3PAPISID'] || ''],
    ['SAPISID1PHASH', cookies['__Secure-1PAPISID'] || ''],
    ['SAPISID3PHASH', cookies['__Secure-3PAPISID'] || ''],
  ];
  for (const [scheme, secret] of entries) {
    if (!secret) continue;
    try {
      const hash = await sha1HexEdge(`${nowSec} ${secret} ${origin}`);
      parts.push(`${scheme} ${nowSec}_${hash}`);
    } catch {
      // skip if Web Crypto unavailable
    }
  }
  return parts.join(' ');
}

const NATIVE_EDGE_INNERTUBE_CLIENTS = new Set([
  'ANDROID_VR',
  'ANDROID',
  'IOS',
  'ANDROID_TESTSUITE',
  'ANDROID_CREATOR',
]);

async function postEdgeInnerTubePlayer(
  videoId,
  spec,
  timeoutMs = 2800,
  externalSignal = null,
  parsedCookies = null,
) {
  const isNative = NATIVE_EDGE_INNERTUBE_CLIENTS.has(spec.clientName);
  const clientObj = {
    clientName: spec.clientName,
    clientVersion: spec.clientVersion,
    hl: 'en',
    gl: 'US',
    ...(spec.extraClientFields || {}),
  };
  const context = { client: clientObj };
  if (spec.clientName === 'TVHTML5_SIMPLY_EMBEDDED_PLAYER' || spec.clientName === 'WEB_EMBEDDED_PLAYER') {
    clientObj.clientScreen = 'EMBED';
    context.thirdParty = { embedUrl: 'https://www.youtube.com/' };
  }
  const headers = {
    'Content-Type': 'application/json',
    'User-Agent': spec.userAgent,
    Accept: 'application/json',
    'X-YouTube-Client-Name': spec.clientId,
    'X-YouTube-Client-Version': spec.clientVersion,
  };
  // Strictly send Web Cookie / SAPISIDHASH ONLY to Web/Embed/TV clients — never to native mobile clients
  if (!isNative) {
    headers.Origin = 'https://www.youtube.com';
    headers.Referer = 'https://www.youtube.com/';
    headers.Cookie = parsedCookies?.cookieHeader || 'SOCS=CAI; CONSENT=YES+cb';
    if (parsedCookies?.hasAuthCookies) {
      const authHeader = await buildEdgeSapisidHashAuthHeader(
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
  const cpnAlphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_';
  let cpn = '';
  for (let i = 0; i < 16; i += 1) {
    cpn += cpnAlphabet[Math.floor(Math.random() * cpnAlphabet.length)];
  }
  const reqPayload = {
    videoId,
    cpn,
    contentCheckOk: true,
    racyCheckOk: true,
    context,
  };
  if (!isNative) {
    reqPayload.playbackContext = {
      contentPlaybackContext: { html5Preference: 'HTML5_PREF_WANTS' },
    };
  }
  try {
    const res = await fetchWithTimeout(
      'https://www.youtube.com/youtubei/v1/player?prettyPrint=false',
      {
        method: 'POST',
        headers,
        body: JSON.stringify(reqPayload),
      },
      timeoutMs,
      externalSignal,
    );
    if (!res.ok) return null;
    return await res.json();
  } catch {
    return null;
  }
}

/**
 * 5-Layer Direct Stream Resolver executed directly on Cloudflare's Edge PoP.
 * Because InnerTube streams are signed for Cloudflare's Edge IP, proxying them via
 * the same Cloudflare Worker eliminates Vercel IP-mismatch HTTP 403 errors and 4.5MB limits.
 */
async function handleDirectEdgeStreams(request, reqUrl, env, ctx, colo) {
  const videoId = String(reqUrl.searchParams.get('v') || '').trim();
  if (!VIDEO_ID_REGEX.test(videoId)) {
    return new Response(JSON.stringify({ ok: false, error: 'Invalid video ID.' }), {
      status: 400,
      headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo }),
    });
  }

  const forceFresh =
    reqUrl.searchParams.get('fresh') === '1' || reqUrl.searchParams.get('rotate') === '1';
  const canCache =
    request.method === 'GET' && !forceFresh && typeof caches !== 'undefined' && caches?.default;

  if (canCache) {
    const cacheKey = new Request(reqUrl.toString(), { method: 'GET' });
    const cached = await caches.default.match(cacheKey);
    if (cached) {
      const hitHeaders = new Headers(cached.headers);
      hitHeaders.set('X-Edge-Cache', 'HIT');
      hitHeaders.set('X-Edge-Colo', colo);
      Object.entries(corsHeaders()).forEach(([k, v]) => hitHeaders.set(k, v));
      return new Response(cached.body, { status: cached.status, headers: hitHeaders });
    }
  }

  const videoCandidates = [];
  const audioCandidates = [];
  const seen = new Set();

  const buildProxyPath = (rawUrl, uaKey) =>
    `/api/yt?action=proxy&url=${encodeURIComponent(rawUrl)}&ua=${encodeURIComponent(uaKey || 'vr')}`;

  const add = (url, mimeType, isAudio, heightPx = 0, qualityLabel = '', uaKey = 'vr', bitrate = 0) => {
    if (typeof url !== 'string' || !url.startsWith('https://') || seen.has(url)) return;
    seen.add(url);
    const cleanMime = String(mimeType || '').split(';')[0].trim().toLowerCase();
    const isHls = cleanMime.includes('mpegurl') || url.toLowerCase().includes('.m3u8');
    const h = Number(heightPx) || 0;
    const item = {
      url,
      proxyUrl: isHls ? '' : buildProxyPath(url, uaKey),
      mimeType: cleanMime || (isAudio ? 'audio/mp4' : 'video/mp4'),
      heightPx: h,
      bitrate: Number(bitrate) || 0,
      qualityLabel: qualityLabel || (h ? `${h}p` : isAudio ? 'Audio' : 'MP4'),
      uaKey,
    };
    if (isAudio) audioCandidates.push(item);
    else videoCandidates.push(item);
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
    const formats = Array.isArray(sd.formats) ? [...sd.formats] : [];
    formats.sort((a, b) => (Number(b?.height) || 0) - (Number(a?.height) || 0));
    for (const f of formats) {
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
        add(f.url, f.mimeType, false, f.height, f.qualityLabel, uaKey, f.bitrate || f.averageBitrate || 0);
      }
    }
    const adaptive = Array.isArray(sd.adaptiveFormats) ? [...sd.adaptiveFormats] : [];
    adaptive.sort(
      (a, b) => (Number(b?.bitrate || b?.averageBitrate) || 0) - (Number(a?.bitrate || a?.averageBitrate) || 0),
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
        add(f.url, f.mimeType, true, 0, f.audioQuality || 'M4A', uaKey, f.bitrate || f.averageBitrate || 0);
      }
    }
    for (const f of adaptive) {
      if (f?.url && String(f.mimeType || '').startsWith('audio/')) {
        add(f.url, f.mimeType, true, 0, f.audioQuality || 'Audio', uaKey, f.bitrate || f.averageBitrate || 0);
      }
    }
    if (typeof sd.hlsManifestUrl === 'string' && sd.hlsManifestUrl.startsWith('https://')) {
      add(sd.hlsManifestUrl, 'application/x-mpegurl', false, 720, 'HLS', uaKey, 0);
    }
  };

  const hasProgressiveVideo = () =>
    videoCandidates.some((c) => !String(c.mimeType || '').includes('mpegurl'));

  // Layer 1 + Layer 2: Race active 2026 InnerTube Tier 1 + Tier 2 Embed/TestSuite unblockers from Cloudflare Edge
  const edgeInnerTubeSpecs = [
    {
      clientName: 'ANDROID_VR',
      clientId: '28',
      clientVersion: '1.61.48',
      userAgent: UA_PROFILES.vr,
      uaKey: 'vr',
      extraClientFields: { deviceMake: 'Oculus', deviceModel: 'Quest 3', osName: 'Android', osVersion: '12L', androidSdkVersion: 32 },
    },
    {
      clientName: 'ANDROID_VR',
      clientId: '28',
      clientVersion: '1.71.26',
      userAgent: UA_PROFILES.vr_171,
      uaKey: 'vr_171',
      extraClientFields: { deviceMake: 'Oculus', deviceModel: 'Quest 3', osName: 'Android', osVersion: '12L', androidSdkVersion: 32 },
    },
    {
      clientName: 'IOS',
      clientId: '5',
      clientVersion: '20.11.6',
      userAgent: UA_PROFILES.ios,
      uaKey: 'ios',
      extraClientFields: { deviceMake: 'Apple', deviceModel: 'iPhone16,2', osName: 'iPhone', osVersion: '18.3.2.22D82' },
    },
    {
      clientName: 'ANDROID',
      clientId: '3',
      clientVersion: '20.10.38',
      userAgent: UA_PROFILES.android,
      uaKey: 'android',
      extraClientFields: { osName: 'Android', osVersion: '14', androidSdkVersion: 34 },
    },
    {
      clientName: 'TVHTML5_SIMPLY_EMBEDDED_PLAYER',
      clientId: '85',
      clientVersion: '2.0',
      userAgent: UA_PROFILES.tv_embedded,
      uaKey: 'tv_embedded',
      extraClientFields: { clientScreen: 'EMBED' },
    },
    {
      clientName: 'WEB_EMBEDDED_PLAYER',
      clientId: '56',
      clientVersion: '1.20260401.01.00',
      userAgent: UA_PROFILES.web_embedded,
      uaKey: 'web_embedded',
      extraClientFields: { clientScreen: 'EMBED' },
    },
    {
      clientName: 'ANDROID_TESTSUITE',
      clientId: '30',
      clientVersion: '1.9',
      userAgent: UA_PROFILES.android,
      uaKey: 'android',
      extraClientFields: { osName: 'Android', osVersion: '14', androidSdkVersion: 34 },
    },
    {
      clientName: 'TVHTML5',
      clientId: '7',
      clientVersion: '7.20250923.13.00',
      userAgent: UA_PROFILES.tv,
      uaKey: 'tv',
      extraClientFields: {},
    },
    {
      clientName: 'WEB',
      clientId: '1',
      clientVersion: '2.20260401.01.00',
      userAgent: UA_PROFILES.web_safari,
      uaKey: 'web_safari',
      extraClientFields: {},
    },
  ];

  // Early-exit parallel race helper: resolves immediately (+ 240ms quality grace) once progressive video + audio arrive
  const raceWithEarlyExit = (tasks, isSatisfied, graceMs = 240, maxWaitMs = 3400, onFinish = null) =>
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
            if (!done && isSatisfied() && !graceTimer) {
              graceTimer = setTimeout(finish, graceMs);
            }
            if (remaining <= 0) finish();
          });
      }
    });

  let loginRequiredHits = 0;
  const parsedEdgeCookies = resolveEdgeYouTubeCookies(env);
  const innerTubeAbort = new AbortController();
  await raceWithEarlyExit(
    edgeInnerTubeSpecs.map(async (spec) => {
      const data = await postEdgeInnerTubePlayer(
        videoId,
        spec,
        3000,
        innerTubeAbort.signal,
        parsedEdgeCookies,
      );
      const pStatus = String(data?.playabilityStatus?.status || '').toUpperCase();
      if (pStatus === 'LOGIN_REQUIRED') {
        loginRequiredHits += 1;
      }
      if (data?.streamingData) {
        ingestStreamingData(data.streamingData, spec.uaKey);
      }
    }),
    () => hasProgressiveVideo() && audioCandidates.length > 0,
    240,
    3300,
    () => innerTubeAbort.abort(),
  );

  // Layer 3 & Layer 4: Piped + Invidious parallel early-exit race if progressive video or audio missing
  if (!hasProgressiveVideo() || !audioCandidates.length) {
    const mirrorAbort = new AbortController();
    const mirrorPromises = [
      ...PIPED_INSTANCES.slice(0, 4).map(async (base) => {
        try {
          const res = await fetchWithTimeout(
            `${base}/streams/${videoId}`,
            { headers: { Accept: 'application/json' } },
            2400,
            mirrorAbort.signal,
          );
          if (!res.ok) return;
          const json = await res.json();
          for (const s of json?.videoStreams || []) {
            if (!s?.videoOnly && s?.url) {
              const u = s.url.startsWith('/') ? `${base}${s.url}` : s.url;
              const h = parseInt(String(s.quality || '').replace(/[^\d]/g, ''), 10) || 360;
              add(u, s.mimeType || 'video/mp4', false, h, s.quality || `${h}p`, 'browser', s.bitrate || 0);
            }
          }
          for (const s of json?.audioStreams || []) {
            if (s?.url) {
              const u = s.url.startsWith('/') ? `${base}${s.url}` : s.url;
              add(u, s.mimeType || 'audio/mp4', true, 0, s.quality || 'M4A', 'browser', s.bitrate || 128000);
            }
          }
          if (typeof json?.hls === 'string' && json.hls.startsWith('https://')) {
            add(json.hls, 'application/x-mpegurl', false, 720, 'HLS', 'browser', 0);
          }
        } catch {
          // skip failed mirror
        }
      }),
      ...INVIDIOUS_INSTANCES.slice(0, 4).map(async (base) => {
        try {
          const res = await fetchWithTimeout(
            `${base}/api/v1/videos/${videoId}`,
            { headers: { Accept: 'application/json' } },
            2400,
            mirrorAbort.signal,
          );
          if (!res.ok) return;
          const json = await res.json();
          for (const s of json?.formatStreams || []) {
            if (s?.url) {
              const u = s.url.startsWith('/') ? `${base}${s.url}` : s.url;
              const h = parseInt(String(s.qualityLabel || '').replace(/[^\d]/g, ''), 10) || 360;
              add(u, s.type || 'video/mp4', false, h, s.qualityLabel || `${h}p`, 'browser', 0);
            }
          }
          for (const s of json?.adaptiveFormats || []) {
            if (s?.url && String(s.type || '').startsWith('audio/')) {
              const u = s.url.startsWith('/') ? `${base}${s.url}` : s.url;
              add(u, s.type, true, 0, 'M4A', 'browser', s.bitrate || 128000);
            }
          }
        } catch {
          // skip failed mirror
        }
      }),
    ];
    await raceWithEarlyExit(
      mirrorPromises,
      () => hasProgressiveVideo() && audioCandidates.length > 0,
      220,
      2500,
      () => mirrorAbort.abort(),
    );
  }

  // Layer 5: Optional external origin backup (only runs when ORIGIN_API_BASE is explicitly set)
  const originBase = String(env?.ORIGIN_API_BASE || DEFAULT_ORIGIN_API).replace(/\/+$/, '');
  if (originBase && !videoCandidates.length && !audioCandidates.length) {
    try {
      const originRes = await fetchWithTimeout(
        `${originBase}${reqUrl.pathname}${reqUrl.search}`,
        { method: 'GET', headers: { Accept: 'application/json' } },
        4500,
      );
      if (originRes.ok) {
        const originHeaders = new Headers(originRes.headers);
        Object.entries(corsHeaders()).forEach(([k, v]) => originHeaders.set(k, v));
        originHeaders.set('X-Edge-Cache', 'ORIGIN-FALLBACK');
        originHeaders.set('X-Edge-Colo', colo);
        return new Response(originRes.body, { status: originRes.status, headers: originHeaders });
      }
    } catch {
      // fall through to clean JSON response
    }
  }

  // Zero-eval safe signatureCipher recovery on Cloudflare Edge
  if (cipheredFormats.length > 0 && (!hasProgressiveVideo() || !audioCandidates.length)) {
    try {
      const ops = await fetchCachedEdgeSigOps(videoId);
      if (ops.length > 0) {
        for (const cf of cipheredFormats) {
          const solvedUrl = decipherEdgeCipherUrl(cf.rawCipher, ops);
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
      // Safe fallback
    }
  }

  videoCandidates.sort((a, b) => {
    const aHls = a.mimeType.includes('mpegurl') ? 1 : 0;
    const bHls = b.mimeType.includes('mpegurl') ? 1 : 0;
    if (aHls !== bHls) return aHls - bHls;
    return (b.heightPx || 0) - (a.heightPx || 0);
  });
  audioCandidates.sort((a, b) => {
    const aM4a = a.mimeType.includes('mp4') ? 0 : 1;
    const bM4a = b.mimeType.includes('mp4') ? 0 : 1;
    if (aM4a !== bM4a) return aM4a - bM4a;
    return (b.bitrate || 0) - (a.bitrate || 0);
  });

  adaptiveVideoCandidates.sort((a, b) => {
    const aMp4 = a.mimeType.includes('mp4') ? 0 : 1;
    const bMp4 = b.mimeType.includes('mp4') ? 0 : 1;
    const aH264 = a.codecs.includes('avc1') ? 0 : 1;
    const bH264 = b.codecs.includes('avc1') ? 0 : 1;
    if (aMp4 !== bMp4) return aMp4 - bMp4;
    if (aH264 !== bH264) return aH264 - bH264;
    return (b.heightPx || 0) - (a.heightPx || 0);
  });

  const payload = {
    ok: Boolean(videoCandidates.length || audioCandidates.length),
    edgeExtracted: true,
    youtubeCookieConfigured: parsedEdgeCookies.cookieCount > 0,
    youtubeCookieExpired: parsedEdgeCookies.hasExpiredAuth,
    requiresCipherCount,
    cipherSolvedCount,
    dashManifestUrl: dashManifestUrl || null,
    isLive: Boolean(videoCandidates.some((c) => c.mimeType.includes('mpegurl')) && !hasProgressiveVideo()),
    botBlocked: Boolean(loginRequiredHits >= 3 && !videoCandidates.length && !audioCandidates.length),
    colo,
    streamUrl: videoCandidates[0]?.url || null,
    audioUrl: audioCandidates[0]?.url || null,
    videoCandidates,
    audioCandidates,
    adaptiveVideoCandidates: adaptiveVideoCandidates.slice(0, 8),
  };

  const response = new Response(JSON.stringify(payload), {
    status: 200,
    headers: corsHeaders({
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': forceFresh ? 'no-store' : 'public, max-age=45, s-maxage=60',
      'X-Edge-Cache': 'CF-EDGE-DIRECT',
      'X-Edge-Colo': colo,
    }),
  });

  if (canCache && payload.ok && ctx && typeof ctx.waitUntil === 'function') {
    const cacheKey = new Request(reqUrl.toString(), { method: 'GET' });
    ctx.waitUntil(caches.default.put(cacheKey, response.clone()));
  }

  return response;
}

async function handleDirectEdgeProxy(request, reqUrl, colo) {
  const targetUrl = String(reqUrl.searchParams.get('url') || '').trim();
  const uaKey = String(reqUrl.searchParams.get('ua') || 'vr').trim().toLowerCase();
  const isProbe = request.method === 'HEAD' || reqUrl.searchParams.get('probe') === '1';
  const filename = String(reqUrl.searchParams.get('filename') || '').trim();

  if (!isAllowedUpstreamMediaUrl(targetUrl)) {
    return new Response(JSON.stringify({ ok: false, error: 'Blocked untrusted media target' }), {
      status: 403,
      headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo }),
    });
  }

  const parsedTarget = new URL(targetUrl);
  const mirrorHost = parsedTarget.hostname;
  const startedAt = Date.now();
  const rawRangeHeader = request.headers.get('Range') || '';

  // Cap open-ended streaming Ranges to 2MB slices so mobile/web video starts instantly without stalled sockets
  let effectiveRange = rawRangeHeader;
  const openEnded = rawRangeHeader.match(/^bytes=(\d+)-\s*$/i);
  if (openEnded && !filename && !isProbe) {
    const startByte = Number.parseInt(openEnded[1], 10);
    if (Number.isFinite(startByte) && startByte >= 0) {
      effectiveRange = `bytes=${startByte}-${startByte + 2097151}`;
    }
  } else if (!effectiveRange && isProbe) {
    effectiveRange = 'bytes=0-0';
  }

  const buildUpstreamHeaders = (profileKey, rangeVal) => {
    const h = {
      'User-Agent': UA_PROFILES[profileKey] || UA_PROFILES.vr,
      Accept: '*/*',
    };
    if (profileKey === 'browser' || profileKey === 'web_embedded') {
      h.Origin = 'https://www.youtube.com';
      h.Referer = 'https://www.youtube.com/';
    }
    if (rangeVal) h.Range = rangeVal;
    return h;
  };

  const fetchWithSafeRedirects = async (initialUrl, method, headers, maxHops = 3) => {
    let current = initialUrl;
    for (let hop = 0; hop <= maxHops; hop++) {
      const res = await fetch(current, {
        method,
        headers,
        redirect: 'manual',
      });
      if (res.status >= 300 && res.status < 400) {
        const loc = res.headers.get('location');
        if (!loc) return res;
        let nextUrl = '';
        try {
          nextUrl = new URL(loc, current).toString();
        } catch {
          return new Response(JSON.stringify({ ok: false, error: 'Invalid upstream redirect' }), {
            status: 403,
            headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo }),
          });
        }
        if (!isAllowedUpstreamMediaUrl(nextUrl)) {
          return new Response(JSON.stringify({ ok: false, error: 'Blocked untrusted redirect target' }), {
            status: 403,
            headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo }),
          });
        }
        current = nextUrl;
        continue;
      }
      return res;
    }
    return new Response(JSON.stringify({ ok: false, error: 'Too many upstream redirects' }), {
      status: 502,
      headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo }),
    });
  };

  const uaRetryOrder = Array.from(
    new Set([UA_PROFILES[uaKey] ? uaKey : 'vr', 'vr', 'android', 'ios', 'kids', 'browser']),
  );

  try {
    let upstreamRes = await fetchWithSafeRedirects(
      targetUrl,
      isProbe ? 'HEAD' : 'GET',
      buildUpstreamHeaders(uaRetryOrder[0], effectiveRange),
    );

    // Some CDNs return 405/501 on HEAD; fall back to a 1-byte Range GET probe
    if (isProbe && (upstreamRes.status === 405 || upstreamRes.status === 501)) {
      upstreamRes = await fetchWithSafeRedirects(
        targetUrl,
        'GET',
        buildUpstreamHeaders(uaRetryOrder[0], 'bytes=0-0'),
      );
    }

    // Automatic multi-UA retry if upstream returns HTTP 403
    if (upstreamRes.status === 403) {
      const maxTries = isProbe ? 2 : uaRetryOrder.length;
      for (let i = 1; i < maxTries && upstreamRes.status === 403; i++) {
        try {
          await upstreamRes.body?.cancel();
        } catch {
          // ignore
        }
        upstreamRes = await fetchWithSafeRedirects(
          targetUrl,
          isProbe ? 'HEAD' : 'GET',
          buildUpstreamHeaders(uaRetryOrder[i], effectiveRange),
        );
      }
    }

    const latencyMs = Math.max(1, Date.now() - startedAt);
    const upstreamCt = upstreamRes.headers.get('content-type') || 'application/octet-stream';
    const resolvedMime = inferNormalizedAudioMime(targetUrl, upstreamCt);
    const isRateLimited = upstreamRes.status === 429;

    const outHeaders = corsHeaders({
      'Content-Type': resolvedMime,
      'X-Resolved-Media-Mime': resolvedMime,
      'X-Upstream-Content-Type': upstreamCt,
      'X-Edge-Cache': 'CF-EDGE-PIPE',
      'X-Edge-Colo': colo,
      'X-Mirror-Host': mirrorHost,
      'X-Rate-Limited': isRateLimited ? '1' : '0',
      'X-Probe-Latency-Ms': String(latencyMs),
      'Accept-Ranges': upstreamRes.headers.get('accept-ranges') || 'bytes',
      'Cache-Control': isProbe
        ? 'no-store'
        : 'public, max-age=120, s-maxage=180, stale-while-revalidate=60',
      Vary: 'Range',
    });

    const contentRange = upstreamRes.headers.get('content-range');
    const contentLength = upstreamRes.headers.get('content-length');
    if (contentRange) outHeaders['Content-Range'] = contentRange;
    if (contentLength) outHeaders['Content-Length'] = contentLength;

    if (filename && !isProbe) {
      const safeName = filename.replace(/[^a-zA-Z0-9._-]+/g, '_').slice(0, 96);
      if (safeName) outHeaders['Content-Disposition'] = `attachment; filename="${safeName}"`;
    }

    if (isProbe) {
      try {
        await upstreamRes.body?.cancel();
      } catch {
        // ignore cancel errors
      }
      return new Response(null, { status: upstreamRes.status, headers: outHeaders });
    }

    return new Response(upstreamRes.body, {
      status: upstreamRes.status,
      headers: outHeaders,
    });
  } catch (err) {
    const latencyMs = Math.max(1, Date.now() - startedAt);
    return new Response(
      request.method === 'HEAD'
        ? null
        : JSON.stringify({
            ok: false,
            error: err instanceof Error ? err.message : 'Edge proxy failed',
            mirrorHost,
          }),
      {
        status: 502,
        headers: corsHeaders({
          'Content-Type': 'application/json; charset=utf-8',
          'X-Edge-Colo': colo,
          'X-Mirror-Host': mirrorHost,
          'X-Probe-Latency-Ms': String(latencyMs),
        }),
      },
    );
  }
}

function formatEdgeDuration(sec) {
  const s = Math.max(0, Math.floor(Number(sec) || 0));
  if (!s) return '';
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const r = s % 60;
  if (h > 0) return `${h}:${String(m).padStart(2, '0')}:${String(r).padStart(2, '0')}`;
  return `${m}:${String(r).padStart(2, '0')}`;
}

function formatEdgeViews(views) {
  const v = Math.max(0, Number(views) || 0);
  if (!v) return '';
  if (v >= 1_000_000_000) return `${(v / 1_000_000_000).toFixed(1).replace(/\.0$/, '')}B views`;
  if (v >= 1_000_000) return `${(v / 1_000_000).toFixed(1).replace(/\.0$/, '')}M views`;
  if (v >= 1_000) return `${(v / 1_000).toFixed(1).replace(/\.0$/, '')}K views`;
  return `${v} views`;
}

function extractEdgeVideoIdFromUrl(rawUrl) {
  const s = String(rawUrl || '').trim();
  const match = s.match(/(?:v=|\/shorts\/|\/watch\/|\/vi\/)([a-zA-Z0-9_-]{11})/);
  if (match) return match[1];
  return VIDEO_ID_REGEX.test(s) ? s : '';
}

function normalizePipedEdgeItems(rawItems) {
  if (!Array.isArray(rawItems)) return [];
  const seen = new Set();
  const out = [];
  for (const obj of rawItems) {
    if (!obj || typeof obj !== 'object') continue;
    const id = extractEdgeVideoIdFromUrl(obj.url || obj.id || '');
    if (!id || seen.has(id)) continue;
    seen.add(id);
    const durationSec = Math.max(0, Number(obj.duration) || 0);
    const viewsCount = Math.max(0, Number(obj.views) || 0);
    const isShort = Boolean(obj.isShort) || (durationSec > 0 && durationSec <= 65 && /#shorts?\b/i.test(String(obj.title || '')));
    out.push({
      id,
      title: String(obj.title || 'Untitled Video'),
      channel: String(obj.uploaderName || 'YouTube'),
      thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
      durationSec,
      durationText: isShort && !durationSec ? 'SHORTS' : formatEdgeDuration(durationSec),
      viewsText: formatEdgeViews(viewsCount),
      viewsCount,
      uploadedTimestamp: Number(obj.uploaded) > 0 ? Number(obj.uploaded) : 0,
      source: 'YOUTUBE',
      isShort,
      isVerifiedChannel: Boolean(obj.uploaderVerified),
    });
  }
  return out;
}

function normalizeInvidiousEdgeItems(rawItems) {
  if (!Array.isArray(rawItems)) return [];
  const seen = new Set();
  const out = [];
  for (const obj of rawItems) {
    if (!obj || typeof obj !== 'object') continue;
    const id = String(obj.videoId || '').trim();
    if (!VIDEO_ID_REGEX.test(id) || seen.has(id)) continue;
    seen.add(id);
    const durationSec = Math.max(0, Number(obj.lengthSeconds) || 0);
    const viewsCount = Math.max(0, Number(obj.viewCount) || 0);
    out.push({
      id,
      title: String(obj.title || 'Untitled Video'),
      channel: String(obj.author || 'YouTube'),
      thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
      durationSec,
      durationText: formatEdgeDuration(durationSec),
      viewsText: formatEdgeViews(viewsCount),
      viewsCount,
      uploadedTimestamp: Number(obj.published) > 0 ? Number(obj.published) * 1000 : 0,
      source: 'YOUTUBE',
      isShort: false,
      isVerifiedChannel: Boolean(obj.authorVerified),
    });
  }
  return out;
}

const EDGE_EXPLORE_QUERY_BUCKETS = {
  BD: [
    'bangla new natok 2026',
    'bangla trending song official',
    'bangladesh news live today',
    'bangla comedy natok full',
    'cricket highlights bangladesh',
    'tech review bangla 2026',
    'bangla waz mahfil new',
    'bangla travel vlog',
  ],
  IN: [
    'hindi new song 2026 official',
    'indian comedy show latest',
    'cricket highlights india',
    'bollywood music hits 2026',
    'tech review hindi 2026',
    'indian street food vlog',
  ],
  GLOBAL: [
    'trending music video 2026',
    'world news today',
    'tech review 2026',
    'sports highlights today',
    'documentary full hd',
    'gaming highlights 2026',
  ],
};

const EDGE_SHORTS_QUERY_BUCKETS = {
  BD: ['bangla funny shorts', 'bangla viral shorts', 'cricket shorts', 'music shorts'],
  IN: ['hindi viral shorts', 'comedy shorts india', 'cricket shorts', 'music shorts'],
  GLOBAL: ['viral shorts', 'funny shorts', 'tech shorts', 'sports shorts'],
};

function parseEdgeDurationTextToSec(text) {
  const s = String(text || '').trim();
  if (!s || /live|upcoming|premiere/i.test(s)) return 0;
  const parts = s.split(':').map((p) => Number.parseInt(p, 10));
  if (parts.some((n) => !Number.isFinite(n) || n < 0)) return 0;
  if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2];
  if (parts.length === 2) return parts[0] * 60 + parts[1];
  return parts.length === 1 ? parts[0] : 0;
}

function parseEdgeViewsText(text) {
  const raw = String(text || '').replace(/,/g, '').trim();
  const m = raw.match(/([0-9]+(?:\.[0-9]+)?)\s*([KMB])?/i);
  if (!m) return 0;
  const num = Number.parseFloat(m[1]);
  if (!Number.isFinite(num)) return 0;
  const unit = (m[2] || '').toUpperCase();
  if (unit === 'B') return Math.round(num * 1_000_000_000);
  if (unit === 'M') return Math.round(num * 1_000_000);
  if (unit === 'K') return Math.round(num * 1_000);
  return Math.round(num);
}

function extractEdgeRunText(obj) {
  if (!obj) return '';
  if (typeof obj === 'string') return obj.trim();
  if (typeof obj.simpleText === 'string') return obj.simpleText.trim();
  if (typeof obj.content === 'string') return obj.content.trim();
  if (Array.isArray(obj.runs)) {
    return obj.runs.map((r) => String(r?.text || '')).join('').trim();
  }
  return '';
}

function extractEdgeInnerTubeItems(payload, options = {}) {
  const seen = new Set();
  const out = [];
  const stack = [payload];
  let visited = 0;

  while (stack.length > 0 && visited < 18000 && out.length < 80) {
    const node = stack.pop();
    visited += 1;
    if (!node || typeof node !== 'object') continue;
    if (Array.isArray(node)) {
      for (let i = node.length - 1; i >= 0; i -= 1) {
        if (node[i] && typeof node[i] === 'object') stack.push(node[i]);
      }
      continue;
    }

    const vr = node.videoRenderer || node.compactVideoRenderer || node.gridVideoRenderer;
    if (vr && typeof vr === 'object') {
      const id = String(vr.videoId || '').trim();
      if (VIDEO_ID_REGEX.test(id) && !seen.has(id)) {
        const title = extractEdgeRunText(vr.title);
        if (title) {
          seen.add(id);
          const channel =
            extractEdgeRunText(vr.ownerText) ||
            extractEdgeRunText(vr.longBylineText) ||
            extractEdgeRunText(vr.shortBylineText) ||
            'YouTube';
          const durationText = extractEdgeRunText(vr.lengthText);
          const durationSec = parseEdgeDurationTextToSec(durationText);
          const viewsText =
            extractEdgeRunText(vr.shortViewCountText) ||
            extractEdgeRunText(vr.viewCountText) ||
            '';
          const viewsCount = parseEdgeViewsText(viewsText);
          const thumbs = vr.thumbnail?.thumbnails;
          const thumbUrl =
            Array.isArray(thumbs) && thumbs.length > 0 && typeof thumbs[thumbs.length - 1]?.url === 'string'
              ? thumbs[thumbs.length - 1].url
              : `https://i.ytimg.com/vi/${id}/hqdefault.jpg`;
          const isShort =
            Boolean(options.forceShort) ||
            (durationSec > 0 && durationSec <= 60 && /#shorts?\b/i.test(title));
          const isVerifiedChannel = Array.isArray(vr.ownerBadges)
            ? vr.ownerBadges.some((b) =>
                /VERIFIED/i.test(String(b?.metadataBadgeRenderer?.style || '')),
              )
            : false;
          out.push({
            id,
            title,
            channel,
            thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
            durationSec,
            durationText: durationText || (isShort ? 'SHORTS' : formatEdgeDuration(durationSec)),
            viewsText: viewsText || formatEdgeViews(viewsCount),
            viewsCount,
            uploadedTimestamp: 0,
            source: 'YOUTUBE',
            isShort,
            isVerifiedChannel,
          });
        }
      }
    }

    const sv = node.shortsLockupViewModel || node.reelItemRenderer;
    if (sv && typeof sv === 'object') {
      const id = String(
        sv.videoId ||
          sv.onTap?.innertubeCommand?.reelWatchEndpoint?.videoId ||
          sv.navigationEndpoint?.reelWatchEndpoint?.videoId ||
          '',
      ).trim();
      if (VIDEO_ID_REGEX.test(id) && !seen.has(id)) {
        const title =
          extractEdgeRunText(sv.overlayMetadata?.primaryText) ||
          extractEdgeRunText(sv.headline) ||
          extractEdgeRunText(sv.accessibilityText) ||
          'YouTube Short';
        seen.add(id);
        const viewsText =
          extractEdgeRunText(sv.overlayMetadata?.secondaryText) ||
          extractEdgeRunText(sv.viewCountText) ||
          '';
        const viewsCount = parseEdgeViewsText(viewsText);
        out.push({
          id,
          title,
          channel: 'YouTube Shorts',
          thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
          durationSec: 45,
          durationText: 'SHORTS',
          viewsText: viewsText || formatEdgeViews(viewsCount),
          viewsCount,
          uploadedTimestamp: 0,
          source: 'YOUTUBE',
          isShort: true,
          isVerifiedChannel: false,
        });
      }
    }

    for (const val of Object.values(node)) {
      if (val && typeof val === 'object') stack.push(val);
    }
  }
  return out;
}

const EDGE_CONSENT_COOKIE = 'SOCS=CAESEwgDEgk0ODE3Nzk3MjQaAmVuIAEaBgiA_LyaBg; CONSENT=YES+';

function parseIso8601DurationSec(iso) {
  const m = String(iso || '').match(/^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/i);
  if (!m) return 0;
  return (Number(m[1] || 0) * 3600) + (Number(m[2] || 0) * 60) + Number(m[3] || 0);
}

async function fetchEdgeYouTubeDataApi(mode, { gl = 'BD', query = '', maxResults = 36, apiKey = '' } = {}) {
  const key = String(apiKey || '').trim();
  if (!key) return [];
  try {
    if (mode === 'trending') {
      const url = `https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails,statistics&chart=mostPopular&regionCode=${encodeURIComponent(gl)}&maxResults=${Math.min(50, maxResults)}&key=${encodeURIComponent(key)}`;
      const res = await fetchWithTimeout(url, { headers: { Accept: 'application/json' } }, 4000);
      if (!res.ok) return [];
      const data = await res.json();
      return (Array.isArray(data?.items) ? data.items : []).map((it) => {
        const id = String(it?.id || '').trim();
        if (!VIDEO_ID_REGEX.test(id)) return null;
        const durationSec = parseIso8601DurationSec(it?.contentDetails?.duration);
        const viewsCount = Math.max(0, Number(it?.statistics?.viewCount) || 0);
        const title = String(it?.snippet?.title || 'Untitled Video');
        const isShort = durationSec > 0 && durationSec <= 60 && /#shorts?\b/i.test(title);
        return {
          id,
          title,
          channel: String(it?.snippet?.channelTitle || 'YouTube'),
          thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
          durationSec,
          durationText: isShort ? 'SHORTS' : formatEdgeDuration(durationSec),
          viewsText: formatEdgeViews(viewsCount),
          viewsCount,
          uploadedTimestamp: it?.snippet?.publishedAt ? Date.parse(it.snippet.publishedAt) || 0 : 0,
          source: 'YOUTUBE',
          isShort,
          isVerifiedChannel: false,
        };
      }).filter(Boolean);
    }

    const searchUrl = `https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&regionCode=${encodeURIComponent(gl)}&maxResults=${Math.min(40, maxResults)}&q=${encodeURIComponent(query)}&key=${encodeURIComponent(key)}`;
    const sRes = await fetchWithTimeout(searchUrl, { headers: { Accept: 'application/json' } }, 4000);
    if (!sRes.ok) return [];
    const sData = await sRes.json();
    const ids = (Array.isArray(sData?.items) ? sData.items : [])
      .map((it) => String(it?.id?.videoId || '').trim())
      .filter((id) => VIDEO_ID_REGEX.test(id));
    if (!ids.length) return [];

    const detailsUrl = `https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails,statistics&id=${encodeURIComponent(ids.join(','))}&key=${encodeURIComponent(key)}`;
    const dRes = await fetchWithTimeout(detailsUrl, { headers: { Accept: 'application/json' } }, 4000);
    if (!dRes.ok) return [];
    const dData = await dRes.json();
    return (Array.isArray(dData?.items) ? dData.items : []).map((it) => {
      const id = String(it?.id || '').trim();
      if (!VIDEO_ID_REGEX.test(id)) return null;
      const durationSec = parseIso8601DurationSec(it?.contentDetails?.duration);
      const viewsCount = Math.max(0, Number(it?.statistics?.viewCount) || 0);
      const title = String(it?.snippet?.title || 'Untitled Video');
      const isShort = durationSec > 0 && durationSec <= 60 && /#shorts?\b/i.test(title);
      return {
        id,
        title,
        channel: String(it?.snippet?.channelTitle || 'YouTube'),
        thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
        durationSec,
        durationText: isShort ? 'SHORTS' : formatEdgeDuration(durationSec),
        viewsText: formatEdgeViews(viewsCount),
        viewsCount,
        uploadedTimestamp: it?.snippet?.publishedAt ? Date.parse(it.snippet.publishedAt) || 0 : 0,
        source: 'YOUTUBE',
        isShort,
        isVerifiedChannel: false,
      };
    }).filter(Boolean);
  } catch {
    return [];
  }
}

async function fetchEdgeInnerTubeFeed(endpoint, bodyPayload, gl = 'BD', hl = 'en', timeoutMs = 4200) {
  const clients = [
    {
      clientName: 'ANDROID',
      clientVersion: '19.44.38',
      clientId: '3',
      userAgent: 'com.google.android.youtube/19.44.38 (Linux; U; Android 14; en_US; Pixel 8 Pro) gzip',
      extra: { androidSdkVersion: 34, osName: 'Android', osVersion: '14' },
      isWeb: false,
    },
    {
      clientName: 'WEB',
      clientVersion: '2.20250214.01.00',
      clientId: '1',
      userAgent: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36',
      extra: {},
      isWeb: true,
    },
  ];
  for (const c of clients) {
    try {
      const payload = {
        context: {
          client: {
            clientName: c.clientName,
            clientVersion: c.clientVersion,
            hl: hl || 'en',
            gl: gl || 'BD',
            ...c.extra,
          },
        },
        ...bodyPayload,
      };
      const headers = {
        'Content-Type': 'application/json',
        Accept: 'application/json',
        'User-Agent': c.userAgent,
        'X-YouTube-Client-Name': c.clientId,
        'X-YouTube-Client-Version': c.clientVersion,
      };
      if (c.isWeb) {
        headers.Origin = 'https://www.youtube.com';
        headers.Referer = 'https://www.youtube.com/';
        headers.Cookie = EDGE_CONSENT_COOKIE;
      }
      const res = await fetchWithTimeout(
        `https://www.youtube.com/youtubei/v1/${endpoint}?prettyPrint=false`,
        { method: 'POST', headers, body: JSON.stringify(payload) },
        timeoutMs,
      );
      if (!res.ok) continue;
      const json = await res.json();
      if (json && typeof json === 'object') return json;
    } catch {
      // try next InnerTube client
    }
  }
  return null;
}

function extractYtInitialDataFromHtml(html) {
  const text = String(html || '');
  const markers = ['var ytInitialData = ', 'window["ytInitialData"] = ', 'ytInitialData = '];
  for (const marker of markers) {
    const startIdx = text.indexOf(marker);
    if (startIdx === -1) continue;
    const jsonStart = text.indexOf('{', startIdx + marker.length);
    if (jsonStart === -1) continue;
    let depth = 0;
    let inStr = false;
    let escaped = false;
    const limit = Math.min(text.length, jsonStart + 1_800_000);
    for (let i = jsonStart; i < limit; i += 1) {
      const ch = text[i];
      if (inStr) {
        if (escaped) {
          escaped = false;
        } else if (ch === '\\') {
          escaped = true;
        } else if (ch === '"') {
          inStr = false;
        }
        continue;
      }
      if (ch === '"') {
        inStr = true;
      } else if (ch === '{') {
        depth += 1;
      } else if (ch === '}') {
        depth -= 1;
        if (depth === 0) {
          try {
            return JSON.parse(text.slice(jsonStart, i + 1));
          } catch {
            break;
          }
        }
      }
    }
  }
  return null;
}

async function fetchEdgeYouTubeHtmlData(url, gl = 'BD', hl = 'en', timeoutMs = 4400) {
  try {
    const res = await fetchWithTimeout(
      url,
      {
        method: 'GET',
        headers: {
          Accept: 'text/html,application/xhtml+xml',
          'Accept-Language': `${hl || 'en'}-${gl || 'BD'},en;q=0.9`,
          'User-Agent':
            'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36',
          Cookie: EDGE_CONSENT_COOKIE,
        },
      },
      timeoutMs,
    );
    if (!res.ok) return null;
    const html = await res.text();
    return extractYtInitialDataFromHtml(html);
  } catch {
    return null;
  }
}

async function handleEdgeFeedFallback(action, reqUrl, colo, env = {}) {
  if (action === 'suggest') {
    const q = String(reqUrl.searchParams.get('q') || '').trim();
    if (!q) {
      return new Response(JSON.stringify({ ok: true, suggestions: [], source: 'cf-edge-suggest' }), {
        status: 200,
        headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo, 'X-Edge-Cache': 'CF-EDGE-FALLBACK' }),
      });
    }
    try {
      const res = await fetchWithTimeout(
        `https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=${encodeURIComponent(q)}`,
        { headers: { Accept: 'application/json' } },
        2800,
      );
      if (res.ok) {
        const data = await res.json();
        const suggestions = Array.isArray(data?.[1]) ? data[1].map((s) => String(s)).filter(Boolean).slice(0, 10) : [];
        return new Response(JSON.stringify({ ok: true, suggestions, source: 'cf-edge-suggest' }), {
          status: 200,
          headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo, 'X-Edge-Cache': 'CF-EDGE-FALLBACK' }),
        });
      }
    } catch {
      // fall through
    }
    return null;
  }

  const gl = String(reqUrl.searchParams.get('gl') || 'BD').trim().toUpperCase().slice(0, 2) || 'BD';
  const isFreshFallback =
    reqUrl.searchParams.get('fresh') === '1' ||
    reqUrl.searchParams.get('refresh') === '1' ||
    Boolean((reqUrl.searchParams.get('exclude') || '').trim());
  const rawSeed = Math.max(0, Number.parseInt(reqUrl.searchParams.get('seed') || '0', 10) || 0);
  const contParam = String(reqUrl.searchParams.get('continuation') || '').trim();
  const contSeedMatch = contParam.match(/^edge_seed_(\d+)$/);
  const fallbackSeed = contSeedMatch ? Math.max(1, Number.parseInt(contSeedMatch[1], 10) || 1) : rawSeed;
  const nextContinuation = `edge_seed_${(fallbackSeed + 17) % 999983 || 19}`;
  const fallbackExcludeRaw = reqUrl.searchParams.get('exclude') || '';
  const fallbackCacheHeader = isFreshFallback ? 'no-store' : 'public, max-age=45, s-maxage=90';

  if (action === 'trending') {
    const zoneId = String(reqUrl.searchParams.get('zoneId') || 'explore').trim().toLowerCase();
    const hl = String(reqUrl.searchParams.get('hl') || 'en').trim().slice(0, 5) || 'en';
    const isShortsZone = zoneId === 'shorts';
    const regionKey = gl === 'BD' || gl === 'IN' ? gl : 'GLOBAL';
    const queryPool = isShortsZone
      ? EDGE_SHORTS_QUERY_BUCKETS[regionKey] || EDGE_SHORTS_QUERY_BUCKETS.GLOBAL
      : EDGE_EXPLORE_QUERY_BUCKETS[regionKey] || EDGE_EXPLORE_QUERY_BUCKETS.GLOBAL;
    const primaryIdx = fallbackSeed % queryPool.length;
    const secondaryIdx = (primaryIdx + 2) % queryPool.length;
    const tertiaryIdx = (primaryIdx + 4) % queryPool.length;
    const shortsPool = EDGE_SHORTS_QUERY_BUCKETS[regionKey] || EDGE_SHORTS_QUERY_BUCKETS.GLOBAL;
    const shortsQuery = shortsPool[fallbackSeed % shortsPool.length];
    const filterOpts = { allowLive: false, maxLiveItems: 2 };

    // Strategy 1: Official YouTube Data API v3 (if env.YOUTUBE_API_KEY is configured)
    const ytApiKey = String(env?.YOUTUBE_API_KEY || '').trim();
    if (ytApiKey) {
      const apiRaw = isShortsZone
        ? await fetchEdgeYouTubeDataApi('search', { gl, query: queryPool[primaryIdx], maxResults: 32, apiKey: ytApiKey })
        : await fetchEdgeYouTubeDataApi('trending', { gl, maxResults: 42, apiKey: ytApiKey });
      const items = filterEdgeFeedItems(apiRaw, fallbackExcludeRaw, fallbackSeed, filterOpts);
      if (items.length >= 10) {
        return new Response(
          JSON.stringify({ ok: true, items: items.slice(0, 48), continuation: nextContinuation, hasMore: true, source: 'cf-edge-yt-api-v3', colo }),
          {
            status: 200,
            headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': fallbackCacheHeader, 'X-Edge-Colo': colo, 'X-Edge-Cache': 'CF-EDGE-YTAPI' }),
          },
        );
      }
    }

    // Strategy 2: Hardened Multi-Client InnerTube (ANDROID + WEB)
    try {
      const tasks = isShortsZone
        ? [
            fetchEdgeInnerTubeFeed('search', { query: queryPool[primaryIdx] }, gl, hl, 4200),
            fetchEdgeInnerTubeFeed('search', { query: queryPool[secondaryIdx] }, gl, hl, 4200),
          ]
        : [
            fetchEdgeInnerTubeFeed('browse', { browseId: 'FEtrending' }, gl, hl, 4200),
            fetchEdgeInnerTubeFeed('search', { query: queryPool[primaryIdx], params: 'EgIQAQ%3D%3D' }, gl, hl, 4200),
            fetchEdgeInnerTubeFeed('search', { query: queryPool[secondaryIdx], params: 'EgIQAQ%3D%3D' }, gl, hl, 4200),
            fetchEdgeInnerTubeFeed('search', { query: shortsQuery }, gl, hl, 3800),
          ];
      const settled = await Promise.allSettled(tasks);
      const merged = [];
      for (let i = 0; i < settled.length; i += 1) {
        if (settled[i].status !== 'fulfilled' || !settled[i].value) continue;
        merged.push(...extractEdgeInnerTubeItems(settled[i].value, { forceShort: isShortsZone }));
      }
      const items = filterEdgeFeedItems(merged, fallbackExcludeRaw, fallbackSeed, filterOpts);
      if (items.length > 0) {
        return new Response(
          JSON.stringify({ ok: true, items: items.slice(0, 48), continuation: nextContinuation, hasMore: true, source: 'cf-edge-innertube', colo }),
          {
            status: 200,
            headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': fallbackCacheHeader, 'X-Edge-Colo': colo, 'X-Edge-Cache': 'CF-EDGE-INNERTUBE' }),
          },
        );
      }
    } catch {
      // fall through to Strategy 3
    }

    // Strategy 3: YouTube HTML ytInitialData Extractor (Videos-only sp=EgIQAQ==)
    try {
      const htmlUrls = isShortsZone
        ? [
            `https://www.youtube.com/results?search_query=${encodeURIComponent(queryPool[primaryIdx])}`,
            `https://www.youtube.com/results?search_query=${encodeURIComponent(queryPool[secondaryIdx])}`,
          ]
        : [
            `https://www.youtube.com/results?search_query=${encodeURIComponent(queryPool[primaryIdx])}&sp=EgIQAQ%253D%253D`,
            `https://www.youtube.com/results?search_query=${encodeURIComponent(queryPool[secondaryIdx])}&sp=EgIQAQ%253D%253D`,
            `https://www.youtube.com/feed/trending?gl=${encodeURIComponent(gl)}`,
          ];
      const htmlSettled = await Promise.allSettled(htmlUrls.map((u) => fetchEdgeYouTubeHtmlData(u, gl, hl, 4400)));
      const htmlMerged = [];
      for (const r of htmlSettled) {
        if (r.status === 'fulfilled' && r.value) {
          htmlMerged.push(...extractEdgeInnerTubeItems(r.value, { forceShort: isShortsZone }));
        }
      }
      const items = filterEdgeFeedItems(htmlMerged, fallbackExcludeRaw, fallbackSeed, filterOpts);
      if (items.length > 0) {
        return new Response(
          JSON.stringify({ ok: true, items: items.slice(0, 48), continuation: nextContinuation, hasMore: true, source: 'cf-edge-yt-html', colo }),
          {
            status: 200,
            headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': fallbackCacheHeader, 'X-Edge-Colo': colo, 'X-Edge-Cache': 'CF-EDGE-HTML' }),
          },
        );
      }
    } catch {
      // fall through to Strategy 4
    }

    // Strategy 4: Piped/Invidious Last Resort ONLY (query diverse search buckets, NOT livestream-heavy /trending)
    const mirrorQueries = [queryPool[primaryIdx], queryPool[secondaryIdx], queryPool[tertiaryIdx]];
    for (const base of PIPED_INSTANCES.slice(0, 3)) {
      try {
        const qRes = await Promise.allSettled(
          mirrorQueries.slice(0, 2).map((mq) =>
            fetchWithTimeout(`${base}/search?q=${encodeURIComponent(mq)}&filter=videos`, { headers: { Accept: 'application/json' } }, 3400),
          ),
        );
        const rawMerged = [];
        for (const r of qRes) {
          if (r.status === 'fulfilled' && r.value.ok) {
            const json = await r.value.json();
            rawMerged.push(...normalizePipedEdgeItems(json?.items));
          }
        }
        const items = filterEdgeFeedItems(rawMerged, fallbackExcludeRaw, fallbackSeed, filterOpts);
        if (items.length > 0) {
          return new Response(
            JSON.stringify({ ok: true, items: items.slice(0, 48), continuation: nextContinuation, hasMore: true, source: 'cf-edge-piped-search', colo }),
            {
              status: 200,
              headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': fallbackCacheHeader, 'X-Edge-Colo': colo, 'X-Edge-Cache': 'CF-EDGE-FALLBACK' }),
            },
          );
        }
      } catch {
        // try next mirror
      }
    }
    for (const base of INVIDIOUS_INSTANCES.slice(0, 3)) {
      try {
        const res = await fetchWithTimeout(
          `${base}/api/v1/search?q=${encodeURIComponent(queryPool[primaryIdx])}&type=video`,
          { headers: { Accept: 'application/json' } },
          3400,
        );
        if (!res.ok) continue;
        const items = filterEdgeFeedItems(normalizeInvidiousEdgeItems(await res.json()), fallbackExcludeRaw, fallbackSeed, filterOpts);
        if (items.length > 0) {
          return new Response(
            JSON.stringify({ ok: true, items: items.slice(0, 48), continuation: nextContinuation, hasMore: true, source: 'cf-edge-invidious-search', colo }),
            {
              status: 200,
              headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': fallbackCacheHeader, 'X-Edge-Colo': colo, 'X-Edge-Cache': 'CF-EDGE-FALLBACK' }),
            },
          );
        }
      } catch {
        // try next mirror
      }
    }
    return null;
  }

  if (action === 'search') {
    const q = String(reqUrl.searchParams.get('q') || '').trim();
    if (!q) return null;
    const hl = String(reqUrl.searchParams.get('hl') || 'en').trim().slice(0, 5) || 'en';
    const zoneId = String(reqUrl.searchParams.get('zoneId') || '').trim().toLowerCase();
    const sortMode = String(reqUrl.searchParams.get('sort') || '').trim().toLowerCase();
    const wantsLive = /\blive\b/i.test(q);
    const filterOpts = { allowLive: wantsLive, maxLiveItems: wantsLive ? 20 : 2 };

    // Strategy 1: Official YouTube Data API v3
    const ytApiKey = String(env?.YOUTUBE_API_KEY || '').trim();
    if (ytApiKey) {
      const apiRaw = await fetchEdgeYouTubeDataApi('search', { gl, query: q, maxResults: 36, apiKey: ytApiKey });
      const items = filterEdgeFeedItems(apiRaw, fallbackExcludeRaw, fallbackSeed, filterOpts);
      if (items.length > 0) {
        return new Response(
          JSON.stringify({ ok: true, items: items.slice(0, 48), continuation: nextContinuation, hasMore: true, source: 'cf-edge-yt-api-v3', colo }),
          {
            status: 200,
            headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': fallbackCacheHeader, 'X-Edge-Colo': colo, 'X-Edge-Cache': 'CF-EDGE-YTAPI' }),
          },
        );
      }
    }

    // Strategy 2: Multi-Client InnerTube Search
    const searchPayload = { query: q };
    if (sortMode === 'date') {
      searchPayload.params = 'CAI%3D';
    }
    try {
      const json = await fetchEdgeInnerTubeFeed('search', searchPayload, gl, hl, 4400);
      if (json) {
        const extracted = extractEdgeInnerTubeItems(json, { forceShort: zoneId === 'shorts' });
        const items = filterEdgeFeedItems(extracted, fallbackExcludeRaw, fallbackSeed, filterOpts);
        if (items.length > 0) {
          return new Response(
            JSON.stringify({ ok: true, items: items.slice(0, 48), continuation: nextContinuation, hasMore: true, source: 'cf-edge-innertube-search', colo }),
            {
              status: 200,
              headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': fallbackCacheHeader, 'X-Edge-Colo': colo, 'X-Edge-Cache': 'CF-EDGE-INNERTUBE' }),
            },
          );
        }
      }
    } catch {
      // fall through to Strategy 3
    }

    // Strategy 3: YouTube HTML ytInitialData Search
    try {
      const sp = sortMode === 'date' ? '&sp=CAI%253D' : '&sp=EgIQAQ%253D%253D';
      const htmlData = await fetchEdgeYouTubeHtmlData(
        `https://www.youtube.com/results?search_query=${encodeURIComponent(q)}${sp}`,
        gl,
        hl,
        4400,
      );
      if (htmlData) {
        const extracted = extractEdgeInnerTubeItems(htmlData, { forceShort: zoneId === 'shorts' });
        const items = filterEdgeFeedItems(extracted, fallbackExcludeRaw, fallbackSeed, filterOpts);
        if (items.length > 0) {
          return new Response(
            JSON.stringify({ ok: true, items: items.slice(0, 48), continuation: nextContinuation, hasMore: true, source: 'cf-edge-yt-html-search', colo }),
            {
              status: 200,
              headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': fallbackCacheHeader, 'X-Edge-Colo': colo, 'X-Edge-Cache': 'CF-EDGE-HTML' }),
            },
          );
        }
      }
    } catch {
      // fall through to Strategy 4
    }

    // Strategy 4: Piped / Invidious Last Resort
    for (const base of PIPED_INSTANCES.slice(0, 3)) {
      try {
        const res = await fetchWithTimeout(`${base}/search?q=${encodeURIComponent(q)}&filter=videos`, { headers: { Accept: 'application/json' } }, 3400);
        if (!res.ok) continue;
        const json = await res.json();
        const items = filterEdgeFeedItems(normalizePipedEdgeItems(json?.items), fallbackExcludeRaw, fallbackSeed, filterOpts);
        if (items.length) {
          return new Response(
            JSON.stringify({ ok: true, items, continuation: nextContinuation, hasMore: true, source: 'cf-edge-piped-search', colo }),
            {
              status: 200,
              headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': fallbackCacheHeader, 'X-Edge-Colo': colo, 'X-Edge-Cache': 'CF-EDGE-FALLBACK' }),
            },
          );
        }
      } catch {
        // try next mirror
      }
    }
    for (const base of INVIDIOUS_INSTANCES.slice(0, 3)) {
      try {
        const res = await fetchWithTimeout(`${base}/api/v1/search?q=${encodeURIComponent(q)}&type=video`, { headers: { Accept: 'application/json' } }, 3400);
        if (!res.ok) continue;
        const items = filterEdgeFeedItems(normalizeInvidiousEdgeItems(await res.json()), fallbackExcludeRaw, fallbackSeed, filterOpts);
        if (items.length) {
          return new Response(
            JSON.stringify({ ok: true, items, continuation: nextContinuation, hasMore: true, source: 'cf-edge-invidious-search', colo }),
            {
              status: 200,
              headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': fallbackCacheHeader, 'X-Edge-Colo': colo, 'X-Edge-Cache': 'CF-EDGE-FALLBACK' }),
            },
          );
        }
      } catch {
        // try next mirror
      }
    }
    return null;
  }

  if (action === 'related') {
    const v = String(reqUrl.searchParams.get('v') || '').trim();
    if (!VIDEO_ID_REGEX.test(v)) return null;
    try {
      const json = await fetchEdgeInnerTubeFeed('next', { videoId: v }, gl, 'en', 3600);
      if (json) {
        const items = filterEdgeFeedItems(extractEdgeInnerTubeItems(json), fallbackExcludeRaw, 0).filter((it) => it.id !== v);
        if (items.length > 0) {
          return new Response(
            JSON.stringify({ ok: true, items: items.slice(0, 24), continuation: '', source: 'cf-edge-innertube-next', colo }),
            {
              status: 200,
              headers: corsHeaders({
                'Content-Type': 'application/json; charset=utf-8',
                'Cache-Control': 'public, max-age=60, s-maxage=120',
                'X-Edge-Colo': colo,
                'X-Edge-Cache': 'CF-EDGE-INNERTUBE',
              }),
            },
          );
        }
      }
    } catch {
      // fall through to Piped
    }
    for (const base of PIPED_INSTANCES.slice(0, 3)) {
      try {
        const res = await fetchWithTimeout(`${base}/streams/${v}`, { headers: { Accept: 'application/json' } }, 3000);
        if (!res.ok) continue;
        const json = await res.json();
        const items = normalizePipedEdgeItems(json?.relatedStreams);
        if (items.length) {
          return new Response(
            JSON.stringify({ ok: true, items, continuation: '', source: 'cf-edge-piped', colo }),
            {
              status: 200,
              headers: corsHeaders({
                'Content-Type': 'application/json; charset=utf-8',
                'Cache-Control': 'public, max-age=60, s-maxage=120',
                'X-Edge-Colo': colo,
                'X-Edge-Cache': 'CF-EDGE-FALLBACK',
              }),
            },
          );
        }
      } catch {
        // try next mirror
      }
    }
    return null;
  }

  if (action === 'health') {
    const withProbe = reqUrl.searchParams.get('probe') === '1';
    const pipedTargets = PIPED_INSTANCES.slice(0, 3);
    const invidiousTargets = INVIDIOUS_INSTANCES.slice(0, 3);
    const endpoints = [];

    if (withProbe) {
      const probeUrls = [
        ...pipedTargets.map((base) => ({ key: base.replace(/^https:\/\//, ''), kind: 'piped', probeUrl: `${base}/trending?region=US` })),
        ...invidiousTargets.map((base) => ({ key: base.replace(/^https:\/\//, ''), kind: 'invidious', probeUrl: `${base}/api/v1/trending?region=US` })),
      ];
      const settled = await Promise.all(
        probeUrls.map(async (entry) => {
          const t0 = Date.now();
          try {
            const r = await fetchWithTimeout(entry.probeUrl, { method: 'HEAD' }, 2600);
            const ms = Math.max(1, Date.now() - t0);
            const ok = r.ok || r.status === 405;
            return {
              key: entry.key,
              kind: entry.kind,
              okCount: ok ? 1 : 0,
              failCount: ok ? 0 : 1,
              avgLatencyMs: ms,
              coolingDown: !ok,
              cooldownRemainingSec: ok ? 0 : 30,
              lastError: ok ? '' : `HTTP ${r.status}`,
            };
          } catch (err) {
            const ms = Math.max(1, Date.now() - t0);
            return {
              key: entry.key,
              kind: entry.kind,
              okCount: 0,
              failCount: 1,
              avgLatencyMs: ms,
              coolingDown: true,
              cooldownRemainingSec: 30,
              lastError: err instanceof Error && err.name === 'AbortError' ? 'timeout' : 'unreachable',
            };
          }
        }),
      );
      endpoints.push(...settled);
    } else {
      pipedTargets.forEach((base) =>
        endpoints.push({
          key: base.replace(/^https:\/\//, ''),
          kind: 'piped',
          okCount: 1,
          failCount: 0,
          avgLatencyMs: 0,
          coolingDown: false,
          cooldownRemainingSec: 0,
          lastError: '',
        }),
      );
      invidiousTargets.forEach((base) =>
        endpoints.push({
          key: base.replace(/^https:\/\//, ''),
          kind: 'invidious',
          okCount: 1,
          failCount: 0,
          avgLatencyMs: 0,
          coolingDown: false,
          cooldownRemainingSec: 0,
          lastError: '',
        }),
      );
    }

    const healthyCount = endpoints.filter((e) => !e.coolingDown).length;
    const coolingCount = endpoints.length - healthyCount;
    return new Response(
      JSON.stringify({
        ok: true,
        source: 'cf-edge-health',
        edge: 'cloudflare',
        version: '2.2',
        colo,
        ts: Date.now(),
        totals: {
          piped: PIPED_INSTANCES.length,
          invidious: INVIDIOUS_INSTANCES.length,
          cobalt: 0,
          trackedEndpoints: endpoints.length,
          healthyEndpoints: healthyCount,
          coolingDownEndpoints: coolingCount,
          youtubeDataApiConfigured: false,
          streamCacheEntries: 0,
          feedCacheEntries: 0,
        },
        endpoints,
      }),
      {
        status: 200,
        headers: corsHeaders({
          'Content-Type': 'application/json; charset=utf-8',
          'Cache-Control': 'no-store',
          'X-Edge-Colo': colo,
          'X-Worker-Version': '2.2',
          'X-Edge-Cache': 'CF-EDGE-HEALTH',
        }),
      },
    );
  }

  return null;
}

async function handleDirectEdgeCaptions(request, reqUrl, colo) {
  const videoId = String(reqUrl.searchParams.get('v') || '').trim();
  if (!VIDEO_ID_REGEX.test(videoId)) {
    return new Response(JSON.stringify({ ok: false, cues: [], error: 'Invalid video ID.' }), {
      status: 400,
      headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo }),
    });
  }

  const captionSpec = {
    clientName: 'ANDROID',
    clientVersion: '20.10.38',
    clientId: '3',
    userAgent: 'com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip',
    extraClientFields: { osName: 'Android', osVersion: '14', androidSdkVersion: 34 },
  };
  const playerJson = await postEdgeInnerTubePlayer(videoId, captionSpec, 3500);
  const tracks = playerJson?.captions?.playerCaptionsTracklistRenderer?.captionTracks;
  if (!Array.isArray(tracks) || tracks.length === 0) {
    return new Response(
      JSON.stringify({ ok: true, videoId, isSyncedCaptions: false, noCaptions: true, cues: [], lang: '' }),
      {
        status: 200,
        headers: corsHeaders({
          'Content-Type': 'application/json; charset=utf-8',
          'Cache-Control': 'public, max-age=180',
          'X-Edge-Colo': colo,
          'X-Edge-Cache': 'CF-EDGE-CAPTIONS',
        }),
      },
    );
  }

  const chosen =
    tracks.find((t) => /^en(-|$)/i.test(String(t?.languageCode || ''))) ||
    tracks.find((t) => t?.kind !== 'asr') ||
    tracks[0];
  const baseUrl = String(chosen?.baseUrl || '').trim();
  if (!baseUrl.startsWith('https://')) {
    return new Response(
      JSON.stringify({ ok: true, videoId, isSyncedCaptions: false, noCaptions: true, cues: [], lang: '' }),
      {
        status: 200,
        headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo }),
      },
    );
  }

  const jsonUrl = `${baseUrl}${baseUrl.includes('?') ? '&' : '?'}fmt=json3`;
  const cues = [];
  try {
    const capRes = await fetchWithTimeout(jsonUrl, { method: 'GET' }, 3500);
    if (capRes.ok) {
      const data = await capRes.json();
      const events = Array.isArray(data?.events) ? data.events : [];
      for (const ev of events) {
        if (!Array.isArray(ev?.segs)) continue;
        const text = ev.segs
          .map((s) => String(s?.utf8 || ''))
          .join('')
          .replace(/\s+/g, ' ')
          .trim();
        if (!text) continue;
        const startSec = Math.max(0, (Number(ev.tStartMs) || 0) / 1000);
        const durSec = Math.max(1, (Number(ev.dDurationMs) || 3000) / 1000);
        cues.push({ startSec, endSec: startSec + durSec, text });
        if (cues.length >= 240) break;
      }
    }
  } catch {
    // fall through with empty cues
  }

  return new Response(
    JSON.stringify({
      ok: true,
      videoId,
      isSyncedCaptions: cues.length > 0,
      noCaptions: cues.length === 0,
      lang: String(chosen?.languageCode || ''),
      cues,
    }),
    {
      status: 200,
      headers: corsHeaders({
        'Content-Type': 'application/json; charset=utf-8',
        'Cache-Control': 'public, max-age=300',
        'X-Edge-Colo': colo,
        'X-Edge-Cache': 'CF-EDGE-CAPTIONS',
      }),
    },
  );
}

async function translateEdgeBatchWithAi(lines, targetLang, env) {
  const prompt = [
    `Translate each numbered caption line strictly into language code "${targetLang}".`,
    'Preserve line count and return ONLY a JSON array of translated strings (no markdown, no explanations).',
    JSON.stringify(lines),
  ].join('\n');

  const geminiKey = String(env?.GEMINI_API_KEY || '').trim();
  if (geminiKey) {
    try {
      const res = await fetchWithTimeout(
        `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=${encodeURIComponent(geminiKey)}`,
        {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            contents: [{ parts: [{ text: prompt }] }],
            generationConfig: { temperature: 0.2, responseMimeType: 'application/json' },
          }),
        },
        8000,
      );
      if (res.ok) {
        const data = await res.json();
        const raw = data?.candidates?.[0]?.content?.parts?.[0]?.text || '';
        const parsed = JSON.parse(raw);
        if (Array.isArray(parsed) && parsed.length === lines.length) {
          return { provider: 'gemini', lines: parsed.map((v) => String(v || '').trim()) };
        }
      }
    } catch {
      // fall through to Groq / MyMemory
    }
  }

  const groqKey = String(env?.GROQ_API_KEY || '').trim();
  if (groqKey) {
    try {
      const res = await fetchWithTimeout(
        'https://api.groq.com/openai/v1/chat/completions',
        {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            Authorization: `Bearer ${groqKey}`,
          },
          body: JSON.stringify({
            model: 'llama-3.1-8b-instant',
            temperature: 0.2,
            messages: [{ role: 'user', content: prompt }],
          }),
        },
        8000,
      );
      if (res.ok) {
        const data = await res.json();
        const raw = String(data?.choices?.[0]?.message?.content || '')
          .replace(/^```(?:json)?/i, '')
          .replace(/```$/, '')
          .trim();
        const parsed = JSON.parse(raw);
        if (Array.isArray(parsed) && parsed.length === lines.length) {
          return { provider: 'groq', lines: parsed.map((v) => String(v || '').trim()) };
        }
      }
    } catch {
      // fall through to MyMemory
    }
  }
  return null;
}

async function translateEdgeLineMyMemory(text, targetLang, sourceLang = 'en') {
  const clean = String(text || '').trim().slice(0, 480);
  if (!clean) return '';
  const src = /^[a-z]{2}(-[A-Z]{2})?$/i.test(sourceLang) && sourceLang.toLowerCase() !== targetLang.toLowerCase()
    ? sourceLang
    : 'en';
  try {
    const url = `https://api.mymemory.translated.net/get?q=${encodeURIComponent(clean)}&langpair=${encodeURIComponent(`${src}|${targetLang}`)}`;
    const res = await fetchWithTimeout(url, { method: 'GET' }, 4500);
    if (!res.ok) return '';
    const data = await res.json();
    const translated = String(data?.responseData?.translatedText || '').trim();
    if (!translated || /MYMEMORY WARNING/i.test(translated)) return '';
    return translated;
  } catch {
    return '';
  }
}

async function handleDirectEdgeTranslate(request, env, colo) {
  let body = {};
  try {
    body = await request.json();
  } catch {
    body = {};
  }
  const targetLang =
    String(body?.targetLang || 'bn')
      .replace(/[^a-zA-Z-]/g, '')
      .slice(0, 8)
      .toLowerCase() || 'bn';
  const sourceLang =
    String(body?.sourceLang || 'en')
      .replace(/[^a-zA-Z-]/g, '')
      .slice(0, 8)
      .toLowerCase() || 'en';
  const rawCues = Array.isArray(body?.cues) ? body.cues.slice(0, 240) : [];
  if (rawCues.length === 0) {
    return new Response(
      JSON.stringify({ isSyncedCaptions: false, noCaptions: true, cues: [], provider: 'none', translatedCount: 0, totalCues: 0 }),
      {
        status: 200,
        headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo }),
      },
    );
  }

  const dubbedCues = [];
  const usedProviders = new Set();
  let translatedCount = 0;

  if (sourceLang === targetLang) {
    rawCues.forEach((cue) => {
      const text = String(cue?.text || '').trim();
      dubbedCues.push({
        startSec: Math.max(0, Number(cue?.startSec) || 0),
        endSec: Math.max(1, Number(cue?.endSec) || 4),
        dubbedText: text,
        originalText: text,
      });
      if (text) translatedCount += 1;
    });
    return new Response(
      JSON.stringify({
        isSyncedCaptions: true,
        translationFailed: false,
        cues: dubbedCues,
        provider: 'native',
        sourceLang,
        targetLang,
        translatedCount,
        totalCues: rawCues.length,
      }),
      {
        status: 200,
        headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo }),
      },
    );
  }

  const batchSize = 20;
  for (let i = 0; i < rawCues.length; i += batchSize) {
    const slice = rawCues.slice(i, i + batchSize);
    const originals = slice.map((c) => String(c?.text || '').replace(/\s+/g, ' ').trim());
    const aiHit = await translateEdgeBatchWithAi(originals, targetLang, env);
    if (aiHit) {
      usedProviders.add(aiHit.provider);
      slice.forEach((cue, idx) => {
        const orig = originals[idx];
        const tr = aiHit.lines[idx] || '';
        if (tr && tr.toLowerCase() !== orig.toLowerCase()) translatedCount += 1;
        dubbedCues.push({
          startSec: Math.max(0, Number(cue?.startSec) || 0),
          endSec: Math.max(1, Number(cue?.endSec) || 4),
          dubbedText: tr || orig,
          originalText: orig,
        });
      });
      continue;
    }

    const results = new Array(slice.length);
    for (let j = 0; j < slice.length; j += 4) {
      const group = slice.slice(j, j + 4);
      await Promise.all(
        group.map(async (_cue, offset) => {
          const idx = j + offset;
          const orig = originals[idx];
          if (!orig) {
            results[idx] = '';
            return;
          }
          const tr = await translateEdgeLineMyMemory(orig, targetLang, sourceLang);
          if (tr) usedProviders.add('mymemory');
          if (tr && tr.toLowerCase() !== orig.toLowerCase()) {
            translatedCount += 1;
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
        startSec: Math.max(0, Number(cue?.startSec) || 0),
        endSec: Math.max(1, Number(cue?.endSec) || 4),
        dubbedText: results[idx] || orig,
        originalText: orig,
      });
    });
  }

  if (translatedCount === 0) {
    return new Response(
      JSON.stringify({
        isSyncedCaptions: false,
        translationFailed: true,
        error: 'Translation providers rate-limited. Set GEMINI_API_KEY or GROQ_API_KEY in Cloudflare Worker Secrets.',
        cues: [],
        provider: 'none',
        sourceLang,
        targetLang,
        translatedCount: 0,
        totalCues: rawCues.length,
      }),
      {
        status: 503,
        headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo }),
      },
    );
  }

  return new Response(
    JSON.stringify({
      isSyncedCaptions: true,
      translationFailed: false,
      cues: dubbedCues,
      provider: usedProviders.size ? Array.from(usedProviders).join('+') : 'mymemory',
      sourceLang,
      targetLang,
      translatedCount,
      totalCues: rawCues.length,
    }),
    {
      status: 200,
      headers: corsHeaders({
        'Content-Type': 'application/json; charset=utf-8',
        'X-Edge-Colo': colo,
        'X-Edge-Cache': 'CF-EDGE-TRANSLATE',
      }),
    },
  );
}

async function handleOriginApiRelay(request, reqUrl, env, ctx, colo) {
  const originBase = String(env?.ORIGIN_API_BASE || DEFAULT_ORIGIN_API).replace(/\/+$/, '');
  const action = String(reqUrl.searchParams.get('action') || '').trim().toLowerCase();
  const hasExcludeParam = Boolean((reqUrl.searchParams.get('exclude') || '').trim());
  const isRefresh =
    reqUrl.searchParams.get('refresh') === '1' ||
    reqUrl.searchParams.get('fresh') === '1' ||
    hasExcludeParam;

  // Directly pipe media proxy requests straight from Cloudflare's edge PoP to cut latency & buffering
  if (reqUrl.pathname === '/api/yt' && action === 'proxy') {
    return handleDirectEdgeProxy(request, reqUrl, colo);
  }

  // Extract direct streams right on Cloudflare Edge so signed googlevideo URLs match CF Edge IP!
  if (reqUrl.pathname === '/api/yt' && action === 'streams') {
    return handleDirectEdgeStreams(request, reqUrl, env, ctx, colo);
  }

  // Native Cloudflare Edge captions & translation so standalone Cloudflare deployments need zero Vercel origin!
  if (reqUrl.pathname === '/api/yt' && action === 'captions') {
    return handleDirectEdgeCaptions(request, reqUrl, colo);
  }
  if (reqUrl.pathname === '/api/yt' && action === 'translate' && request.method === 'POST') {
    return handleDirectEdgeTranslate(request, env, colo);
  }

  const upstreamUrl = `${originBase}${reqUrl.pathname}${reqUrl.search}`;
  const canEdgeCache =
    request.method === 'GET' &&
    reqUrl.pathname === '/api/yt' &&
    CACHEABLE_JSON_ACTIONS.has(action) &&
    !isRefresh &&
    typeof caches !== 'undefined' &&
    caches?.default;

  if (canEdgeCache) {
    const cacheKey = new Request(reqUrl.toString(), { method: 'GET' });
    const cached = await caches.default.match(cacheKey);
    if (cached) {
      const hitHeaders = new Headers(cached.headers);
      hitHeaders.set('X-Edge-Cache', 'HIT');
      hitHeaders.set('X-Edge-Colo', colo);
      Object.entries(corsHeaders()).forEach(([k, v]) => hitHeaders.set(k, v));
      return new Response(cached.body, { status: cached.status, headers: hitHeaders });
    }
  }

  const forwardHeaders = new Headers();
  ['accept', 'content-type', 'range', 'user-agent'].forEach((h) => {
    const v = request.headers.get(h);
    if (v) forwardHeaders.set(h, v);
  });

  let upstreamRes = null;
  try {
    let currentRelayUrl = upstreamUrl;
    for (let hop = 0; hop <= 3; hop += 1) {
      const parsedHop = new URL(currentRelayUrl);
      if (parsedHop.protocol !== 'https:' || isPrivateOrMetadataHost(parsedHop.hostname)) {
        upstreamRes = null;
        break;
      }
      const res = await fetchWithTimeout(
        currentRelayUrl,
        {
          method: hop === 0 ? request.method : 'GET',
          headers: forwardHeaders,
          body: hop === 0 && request.method !== 'GET' && request.method !== 'HEAD' ? request.body : undefined,
          redirect: 'manual',
        },
        12000,
      );
      if (res.status >= 300 && res.status < 400) {
        const loc = res.headers.get('location');
        if (!loc || hop === 3) {
          upstreamRes = res;
          break;
        }
        const nextUrl = new URL(loc, currentRelayUrl);
        if (nextUrl.protocol !== 'https:' || isPrivateOrMetadataHost(nextUrl.hostname)) {
          upstreamRes = null;
          break;
        }
        currentRelayUrl = nextUrl.toString();
        continue;
      }
      upstreamRes = res;
      break;
    }
  } catch {
    upstreamRes = null;
  }

  if (
    (!upstreamRes || !upstreamRes.ok) &&
    (request.method === 'GET' || request.method === 'HEAD') &&
    reqUrl.pathname === '/api/yt' &&
    ['trending', 'search', 'suggest', 'related', 'health'].includes(action)
  ) {
    const edgeFallback = await handleEdgeFeedFallback(action, reqUrl, colo, env);
    if (edgeFallback) {
      if (canEdgeCache && action !== 'health' && ctx && typeof ctx.waitUntil === 'function') {
        const cacheKey = new Request(reqUrl.toString(), { method: 'GET' });
        ctx.waitUntil(caches.default.put(cacheKey, edgeFallback.clone()));
      }
      return edgeFallback;
    }
  }

  if (!upstreamRes) {
    return new Response(
      JSON.stringify({ ok: false, error: 'Origin relay unavailable and edge fallback missed', colo }),
      {
        status: 502,
        headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo }),
      },
    );
  }

  const outHeaders = new Headers(upstreamRes.headers);
  Object.entries(corsHeaders()).forEach(([k, v]) => outHeaders.set(k, v));
  outHeaders.set('X-Edge-Cache', canEdgeCache ? 'MISS' : 'BYPASS');
  outHeaders.set('X-Edge-Colo', colo);

  if (canEdgeCache && upstreamRes.ok) {
    const ttlSec = action === 'trending' ? 60 : action === 'suggest' ? 300 : 90;
    outHeaders.set('Cache-Control', `public, max-age=${ttlSec}, s-maxage=${ttlSec * 2}`);
    const responseToReturn = new Response(upstreamRes.body, {
      status: upstreamRes.status,
      headers: outHeaders,
    });
    const cacheKey = new Request(reqUrl.toString(), { method: 'GET' });
    if (ctx && typeof ctx.waitUntil === 'function') {
      ctx.waitUntil(caches.default.put(cacheKey, responseToReturn.clone()));
    }
    return responseToReturn;
  }

  if (isRefresh) {
    outHeaders.set('Cache-Control', 'no-store');
    outHeaders.set('CDN-Cache-Control', 'no-store');
  }
  return new Response(request.method === 'HEAD' ? null : upstreamRes.body, {
    status: upstreamRes.status,
    headers: outHeaders,
  });
}

const worker = {
  async fetch(request, env = {}, ctx = null) {
    const reqUrl = new URL(request.url);
    const colo = String(request.cf?.colo || 'EDGE');
    const requestOrigin = String(request.headers?.get('Origin') || '').trim();
    const allowedOrigin = resolveAllowedCorsOrigin(
      requestOrigin,
      env?.ALLOWED_ORIGINS || '',
      reqUrl.host,
    );

    if (requestOrigin && !allowedOrigin) {
      return new Response(
        JSON.stringify({ ok: false, error: 'Origin not allowed on edge relay' }),
        {
          status: 403,
          headers: {
            'Content-Type': 'application/json; charset=utf-8',
            'X-Edge-Colo': colo,
            Vary: 'Origin',
          },
        },
      );
    }

    if (request.method === 'OPTIONS') {
      return new Response(null, {
        status: 204,
        headers: corsHeaders({ 'X-Edge-Colo': colo }, allowedOrigin),
      });
    }

    // Modular security, activation (2-strike lock), telemetry, admin, subtitle, and recommendation routes
    if (
      reqUrl.pathname.startsWith('/api/auth/') ||
      reqUrl.pathname.startsWith('/api/security/') ||
      reqUrl.pathname.startsWith('/api/telemetry/') ||
      reqUrl.pathname.startsWith('/api/admin/')
    ) {
      const secRes = await handleSecurityAndAdminRoute(request, reqUrl, env, allowedOrigin);
      if (secRes) return secRes;
    }

    if (reqUrl.pathname === '/api/subtitles/tracks' && request.method === 'GET') {
      return handleSubtitleTracks(request, reqUrl, env, allowedOrigin);
    }

    if (reqUrl.pathname === '/api/subtitles/translate' && request.method === 'POST') {
      return handleSubtitleTranslate(request, env, allowedOrigin);
    }

    if (reqUrl.pathname === '/api/recommendations' && request.method === 'GET') {
      return handleRecommendations(request, reqUrl, env, allowedOrigin, async ({ zone, region, q }) => {
        const fakeUrl = new URL('/api/yt', reqUrl.origin);
        fakeUrl.searchParams.set('action', q ? 'search' : 'trending');
        fakeUrl.searchParams.set('region', region);
        if (q) fakeUrl.searchParams.set('q', q);
        else if (zone && zone !== 'all') fakeUrl.searchParams.set('zone', zone);
        const relayRes = await handleOriginApiRelay(
          new Request(fakeUrl.toString(), { method: 'GET' }),
          fakeUrl,
          env,
          ctx,
          colo,
        );
        if (!relayRes || !relayRes.ok) return [];
        const data = await relayRes.json().catch(() => null);
        return Array.isArray(data?.items) ? data.items : Array.isArray(data?.videos) ? data.videos : [];
      });
    }

    const hasAssetsBinding = Boolean(env?.ASSETS && typeof env.ASSETS.fetch === 'function');
    const wantsHealthJson =
      reqUrl.pathname === '/health' ||
      reqUrl.searchParams.get('format') === 'json' ||
      reqUrl.searchParams.get('health') === '1';

    if (reqUrl.pathname === '/api/yt' && reqUrl.searchParams.get('action') === 'integrity_verify') {
      let body = Object.create(null);
      if (request.method === 'POST') {
        const parsedBody = await readSafeJsonBody(request, 32768);
        if (parsedBody.tooLarge) {
          return new Response(JSON.stringify({ ok: false, error: 'Payload too large' }), {
            status: 413,
            headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo }, allowedOrigin),
          });
        }
        body = parsedBody.ok && parsedBody.data ? parsedBody.data : Object.create(null);
      }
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

      const allowedPkg = String(env?.ALLOWED_ANDROID_PKG || 'com.aistudio.tricka4iftube.xqkvnz').trim();
      const pinnedCert = String(env?.ALLOWED_CERT_SHA256 || '').trim().toLowerCase();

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
      if (useAiRiskCheck && findings.length > 0 && env?.GEMINI_API_KEY) {
        try {
          const gRes = await fetchWithTimeout(
            `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${encodeURIComponent(String(env.GEMINI_API_KEY).trim())}`,
            {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({
                contents: [{
                  parts: [{
                    text: `Security telemetry: platform=${platform}, score=${riskScore}/100, flags=${findings.join(',')}. Write 1 concise sentence explaining why this session was ${blocked ? 'blocked' : 'flagged'}.`,
                  }],
                }],
                generationConfig: { maxOutputTokens: 80, temperature: 0.1 },
              }),
            },
            2500,
          );
          if (gRes.ok) {
            const gJson = await gRes.json().catch(() => null);
            aiSummary = String(gJson?.candidates?.[0]?.content?.parts?.[0]?.text || '').trim().slice(0, 240);
          }
        } catch {
          // Deterministic verdict stays authoritative
        }
      }

      return new Response(
        JSON.stringify({
          ok: true,
          action: actionDecision,
          verdict,
          riskScore,
          findings,
          aiSummary: aiSummary || (blocked ? `Blocked due to ${verdict}.` : 'Integrity check passed.'),
          engine: aiSummary ? 'cf-edge-ai-integrity-v1' : 'cf-edge-policy-integrity-v1',
          colo,
          ts: Date.now(),
        }),
        {
          status: 200,
          headers: corsHeaders(
            {
              'Content-Type': 'application/json; charset=utf-8',
              'Cache-Control': 'no-store',
              'X-Edge-Colo': colo,
            },
            allowedOrigin,
          ),
        },
      );
    }

    if (reqUrl.pathname === '/api/yt' || reqUrl.pathname.startsWith('/api/download')) {
      const relayed = await handleOriginApiRelay(request, reqUrl, env, ctx, colo);
      return applyAllowedOriginHeader(relayed, allowedOrigin);
    }

    // Serve hosted Web App & static assets when deployed with Cloudflare Static Assets binding
    if (hasAssetsBinding && !wantsHealthJson) {
      const acceptHeader = String(request.headers?.get('Accept') || '').toLowerCase();
      const explicitlyRequestsJsonOnly =
        reqUrl.pathname === '/' &&
        acceptHeader.includes('application/json') &&
        !acceptHeader.includes('text/html');
      if (!explicitlyRequestsJsonOnly) {
        const assetRes = await env.ASSETS.fetch(request);
        if (assetRes.status !== 404) {
          return assetRes;
        }
        const lastSegment = reqUrl.pathname.split('/').pop() || '';
        const isNavigationReq =
          (request.method === 'GET' || request.method === 'HEAD') &&
          !lastSegment.includes('.');
        if (isNavigationReq) {
          const spaIndexReq = new Request(new URL('/index.html', reqUrl.origin).toString(), request);
          const spaRes = await env.ASSETS.fetch(spaIndexReq);
          if (spaRes.ok) return spaRes;
        }
        return assetRes;
      }
    }

    if (reqUrl.pathname === '/' || reqUrl.pathname === '/health') {
      const originBase = String(env?.ORIGIN_API_BASE || DEFAULT_ORIGIN_API).replace(/\/+$/, '');
      const cookieState = resolveEdgeYouTubeCookies(env);
      const payload = {
        ok: true,
        service: 'TRICK A4IF TUBE Cloudflare Edge Relay',
        version: WORKER_VERSION,
        engine: '5-layer-edge',
        edge: 'cloudflare',
        directStreams: true,
        youtubeCookieConfigured: cookieState.cookieCount > 0,
        youtubeCookieAuthReady: cookieState.hasAuthCookies,
        youtubeCookieExpired: cookieState.hasExpiredAuth,
        staticAssetsHosted: hasAssetsBinding,
        capabilities: hasAssetsBinding
          ? ['streams', 'proxy', 'feeds', 'edge-cache', 'static-assets', 'security', 'subtitles', 'recommendations']
          : ['streams', 'proxy', 'feeds', 'edge-cache', 'security', 'subtitles', 'recommendations'],
        origin: originBase || 'edge-standalone',
        colo,
        ts: Date.now(),
      };
      return new Response(request.method === 'HEAD' ? null : JSON.stringify(payload), {
        status: 200,
        headers: corsHeaders(
          {
            'Content-Type': 'application/json; charset=utf-8',
            'Cache-Control': 'no-store',
            'X-Edge-Cache': 'EDGE-HEALTH',
            'X-Edge-Colo': colo,
            'X-Worker-Version': WORKER_VERSION,
          },
          allowedOrigin,
        ),
      });
    }

    return new Response(JSON.stringify({ ok: false, error: 'Route not enabled on edge relay' }), {
      status: 404,
      headers: corsHeaders(
        { 'Content-Type': 'application/json; charset=utf-8', 'X-Edge-Colo': colo },
        allowedOrigin,
      ),
    });
  },
  // Exported helpers for automated Node parity tests
  _internal: {
    isAllowedUpstreamMediaUrl,
    isPrivateOrMetadataHost,
    sanitizeJsonObject,
    inferNormalizedAudioMime,
    resolveAllowedCorsOrigin,
    parseYouTubeCookieInput,
    buildEdgeSapisidHashAuthHeader,
    extractEdgeSigOpsFromJs,
    applyEdgeSigOps,
    decipherEdgeCipherUrl,
  },
};

const _edgeSigOpsCache = { playerUrl: '', ops: [], fetchedAt: 0 };
const EDGE_SIG_CACHE_TTL_MS = 60 * 60 * 1000;

function extractEdgeSigOpsFromJs(js) {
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

function applyEdgeSigOps(sig, ops) {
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

function decipherEdgeCipherUrl(rawCipher, ops) {
  if (!rawCipher || !Array.isArray(ops) || !ops.length) return null;
  const params = new URLSearchParams(String(rawCipher));
  const baseUrl = (params.get('url') || '').trim();
  const s = (params.get('s') || '').trim();
  const sp = (params.get('sp') || 'signature').trim() || 'signature';
  if (!baseUrl.startsWith('https://') || !s) return null;
  const solved = applyEdgeSigOps(s, ops);
  if (!solved) return null;
  const sep = baseUrl.includes('?') ? '&' : '?';
  return `${baseUrl}${sep}${encodeURIComponent(sp)}=${encodeURIComponent(solved)}`;
}

async function fetchCachedEdgeSigOps(videoId) {
  const now = Date.now();
  if (_edgeSigOpsCache.ops.length > 0 && now - _edgeSigOpsCache.fetchedAt < EDGE_SIG_CACHE_TTL_MS) {
    return _edgeSigOpsCache.ops;
  }
  const ua =
    'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36';
  const watchRes = await fetchWithTimeout(
    `https://www.youtube.com/watch?v=${encodeURIComponent(videoId)}`,
    { headers: { 'User-Agent': ua } },
    4000,
  );
  if (!watchRes.ok) return [];
  const html = await watchRes.text();
  const relMatch =
    html.match(/\/s\/player\/[a-zA-Z0-9_-]+\/player_ias\.vflset\/[a-zA-Z_]+\/base\.js/)?.[0] ||
    html.match(/"jsUrl"\s*:\s*"([^"]*base\.js)"/)?.[1]?.replace(/\\\//g, '/');
  if (!relMatch) return [];
  const jsUrl = relMatch.startsWith('http') ? relMatch : `https://www.youtube.com${relMatch}`;
  if (jsUrl === _edgeSigOpsCache.playerUrl && _edgeSigOpsCache.ops.length > 0) {
    _edgeSigOpsCache.fetchedAt = now;
    return _edgeSigOpsCache.ops;
  }
  const jsRes = await fetchWithTimeout(jsUrl, { headers: { 'User-Agent': ua } }, 4000);
  if (!jsRes.ok) return [];
  const js = await jsRes.text();
  const ops = extractEdgeSigOpsFromJs(js);
  if (ops.length > 0) {
    _edgeSigOpsCache.playerUrl = jsUrl;
    _edgeSigOpsCache.ops = ops;
    _edgeSigOpsCache.fetchedAt = now;
  }
  return ops;
}

export default worker;
function filterEdgeFeedItems(items, excludeRaw = '', seed = 0, options = {}) {
  const allowLive = Boolean(options?.allowLive);
  const maxLiveItems = Number.isFinite(options?.maxLiveItems) ? options.maxLiveItems : 2;
  const excludeSet = new Set();
  for (const part of String(excludeRaw || '').split(',')) {
    const id = part.trim();
    if (/^[A-Za-z0-9_-]{11}$/.test(id)) excludeSet.add(id);
    if (excludeSet.size >= 160) break;
  }
  const seen = new Set();
  const seenFallback = new Set();
  const clean = [];
  const relaxedFallback = [];
  let liveIncluded = 0;
  let fallbackLiveIncluded = 0;
  for (const rawItem of Array.isArray(items) ? items : []) {
    const id = String(rawItem?.id || '').trim();
    if (!VIDEO_ID_REGEX.test(id)) continue;
    if (isSpamOrGibberishTitle(rawItem?.title)) continue;
    const durationSec = Math.max(0, Number(rawItem?.durationSec) || 0);
    const durText = String(rawItem?.durationText || '').trim().toUpperCase();
    const isLiveStream = !rawItem?.isShort && (durationSec === 0 || durText === 'LIVE');
    if (!allowLive && isLiveStream) {
      const isTrustedNewsLive = Boolean(rawItem?.isVerifiedChannel) && /\b(news|tv|live|24|jamuna|somoy|ekattor|bbc|cnn|al\s*jazeera)\b/i.test(`${rawItem?.channel || ''} ${rawItem?.title || ''}`);
      if (!isTrustedNewsLive) continue;
    }
    const item = {
      ...rawItem,
      id,
      thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
    };
    if (!seenFallback.has(id)) {
      if (!isLiveStream || allowLive || fallbackLiveIncluded < maxLiveItems) {
        if (isLiveStream) fallbackLiveIncluded += 1;
        seenFallback.add(id);
        relaxedFallback.push(item);
      }
    }
    if (seen.has(id) || excludeSet.has(id)) continue;
    if (isLiveStream && !allowLive && liveIncluded >= maxLiveItems) continue;
    if (isLiveStream) liveIncluded += 1;
    seen.add(id);
    clean.push(item);
  }
  const target = clean.length > 0 ? clean : relaxedFallback;
  if (seed > 0 && target.length > 1) {
    let state = (Math.abs(seed) % 2147483647) || 1337;
    for (let i = target.length - 1; i > 0; i -= 1) {
      state = (state * 48271) % 2147483647;
      const j = state % (i + 1);
      const tmp = target[i];
      target[i] = target[j];
      target[j] = tmp;
    }
  }
  return target;
}

export {
  extractEdgeInnerTubeItems,
  extractYtInitialDataFromHtml,
  filterEdgeFeedItems,
  isAllowedUpstreamMediaUrl,
  isPrivateOrMetadataHost,
  sanitizeJsonObject,
  assertResourceOwnership,
  isSpamOrGibberishTitle,
  inferNormalizedAudioMime,
  resolveAllowedCorsOrigin,
  parseYouTubeCookieInput,
  buildEdgeSapisidHashAuthHeader,
  extractEdgeSigOpsFromJs,
  applyEdgeSigOps,
  decipherEdgeCipherUrl,
};
