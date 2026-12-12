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
 *   5. Vercel Origin API fallback (`ORIGIN_API_BASE`)
 * - Media Proxy (`action=proxy`):
 *   - Multi-UA automatic 403 retry (`vr` -> `android` -> `ios` -> `kids` -> `browser`)
 *   - Safe redirect follower with SSRF allowlist
 *   - Open-ended Range chunking (2MB slices) for instant mobile video start & zero stall
 * - Feeds (`trending` / `search` / `suggest`):
 *   - Edge-cached origin relay with automatic Piped/Invidious fallback if origin fails
 */

const DEFAULT_ORIGIN_API = 'https://trick-a4if.vercel.app';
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
  'trick-a4if.vercel.app',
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
  web_safari:
    'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15',
  browser:
    'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36',
};

const CACHEABLE_JSON_ACTIONS = new Set([
  'trending',
  'search',
  'related',
  'suggest',
  'captions',
  'sponsors',
  'version',
]);

const STATIC_ALLOWED_ORIGIN_HOSTS = new Set([
  'trick-a4if.vercel.app',
  'localhost',
  '127.0.0.1',
]);

function resolveAllowedCorsOrigin(rawOrigin, extraAllowedCsv = '', requestHost = '') {
  const origin = String(rawOrigin || '').trim();
  if (!origin) return '';
  if (origin === 'null' || origin.startsWith('file://') || origin.startsWith('capacitor://') || origin.startsWith('app://')) {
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
    if (host.startsWith('trick-a4if') && host.endsWith('.vercel.app')) return origin;
    if (host.endsWith('.run.app')) return origin;
    if (extraSet.has(host)) return origin;
  } catch {
    return '';
  }
  return '';
}

function corsHeaders(extra = {}, allowedOrigin = '') {
  const base = {
    'Access-Control-Allow-Methods': 'GET, POST, HEAD, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type, Range, Accept, Authorization',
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
    const host = parsed.hostname.toLowerCase();
    if (!host || host === 'localhost' || host === '127.0.0.1' || host === '::1') return false;
    if (/^(10\.|127\.|169\.254\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(host)) return false;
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

async function fetchWithTimeout(url, options = {}, timeoutMs = 4500) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    return await fetch(url, { ...options, signal: controller.signal });
  } finally {
    clearTimeout(timer);
  }
}

async function postEdgeInnerTubePlayer(videoId, spec, timeoutMs = 2800) {
  const isNative = ['ANDROID_VR', 'ANDROID', 'IOS', 'ANDROID_TESTSUITE', 'ANDROID_CREATOR'].includes(spec.clientName);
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
  if (!isNative) {
    headers.Origin = 'https://www.youtube.com';
    headers.Referer = 'https://www.youtube.com/';
    headers.Cookie = 'SOCS=CAI; CONSENT=YES+cb';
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
    const h = Number(heightPx) || 0;
    const item = {
      url,
      proxyUrl: buildProxyPath(url, uaKey),
      mimeType: cleanMime || (isAudio ? 'audio/mp4' : 'video/mp4'),
      heightPx: h,
      bitrate: Number(bitrate) || 0,
      qualityLabel: qualityLabel || (h ? `${h}p` : isAudio ? 'Audio' : 'MP4'),
      uaKey,
    };
    if (isAudio) audioCandidates.push(item);
    else videoCandidates.push(item);
  };

  const ingestStreamingData = (sd, uaKey) => {
    if (!sd || typeof sd !== 'object') return;
    const formats = Array.isArray(sd.formats) ? [...sd.formats] : [];
    formats.sort((a, b) => (Number(b?.height) || 0) - (Number(a?.height) || 0));
    for (const f of formats) {
      if (f?.url && String(f.mimeType || '').startsWith('video/')) {
        add(f.url, f.mimeType, false, f.height, f.qualityLabel, uaKey, f.bitrate || f.averageBitrate || 0);
      }
    }
    const adaptive = Array.isArray(sd.adaptiveFormats) ? [...sd.adaptiveFormats] : [];
    adaptive.sort(
      (a, b) => (Number(b?.bitrate || b?.averageBitrate) || 0) - (Number(a?.bitrate || a?.averageBitrate) || 0),
    );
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

  // Layer 1 + Layer 2: Race active 2026 InnerTube clients (ANDROID_VR, IOS, ANDROID, TVHTML5, WEB Safari) in parallel from Cloudflare Edge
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

  const tier1Results = await Promise.allSettled(
    edgeInnerTubeSpecs.map(async (spec) => ({
      uaKey: spec.uaKey,
      data: await postEdgeInnerTubePlayer(videoId, spec, 3400),
    })),
  );
  for (const r of tier1Results) {
    if (r.status === 'fulfilled' && r.value?.data?.streamingData) {
      ingestStreamingData(r.value.data.streamingData, r.value.uaKey);
    }
  }

  // Layer 3 & Layer 4: Piped + Invidious parallel race directly from Cloudflare Edge if progressive video or audio missing
  if (!hasProgressiveVideo() || !audioCandidates.length) {
    const mirrorPromises = [
      ...PIPED_INSTANCES.slice(0, 3).map(async (base) => {
        try {
          const res = await fetchWithTimeout(`${base}/streams/${videoId}`, { headers: { Accept: 'application/json' } }, 2400);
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
      ...INVIDIOUS_INSTANCES.slice(0, 3).map(async (base) => {
        try {
          const res = await fetchWithTimeout(`${base}/api/v1/videos/${videoId}`, { headers: { Accept: 'application/json' } }, 2400);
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
    await Promise.allSettled(mirrorPromises);
  }

  // Layer 5: Vercel Origin API backup if Cloudflare Edge mirrors returned empty
  if (!videoCandidates.length && !audioCandidates.length) {
    const originBase = String(env?.ORIGIN_API_BASE || DEFAULT_ORIGIN_API).replace(/\/+$/, '');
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

  const payload = {
    ok: Boolean(videoCandidates.length || audioCandidates.length),
    edgeExtracted: true,
    colo,
    streamUrl: videoCandidates[0]?.url || null,
    audioUrl: audioCandidates[0]?.url || null,
    videoCandidates,
    audioCandidates,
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

  const fetchWithSafeRedirects = async (initialUrl, method, headers, maxHops = 5) => {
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

async function handleOriginApiRelay(request, reqUrl, env, ctx, colo) {
  const originBase = String(env?.ORIGIN_API_BASE || DEFAULT_ORIGIN_API).replace(/\/+$/, '');
  const action = String(reqUrl.searchParams.get('action') || '').trim().toLowerCase();
  const isRefresh = reqUrl.searchParams.get('refresh') === '1' || reqUrl.searchParams.get('fresh') === '1';

  // Directly pipe media proxy requests straight from Cloudflare's edge PoP to cut latency & buffering
  if (reqUrl.pathname === '/api/yt' && action === 'proxy') {
    return handleDirectEdgeProxy(request, reqUrl, colo);
  }

  // Extract direct streams right on Cloudflare Edge so signed googlevideo URLs match CF Edge IP!
  if (reqUrl.pathname === '/api/yt' && action === 'streams') {
    return handleDirectEdgeStreams(request, reqUrl, env, ctx, colo);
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

  const upstreamRes = await fetchWithTimeout(
    upstreamUrl,
    {
      method: request.method,
      headers: forwardHeaders,
      body: request.method === 'GET' || request.method === 'HEAD' ? undefined : request.body,
      redirect: 'follow',
    },
    12000,
  );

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

    if (reqUrl.pathname === '/' || reqUrl.pathname === '/health') {
      const originBase = String(env?.ORIGIN_API_BASE || DEFAULT_ORIGIN_API).replace(/\/+$/, '');
      const payload = {
        ok: true,
        service: 'TRICK A4IF TUBE Cloudflare Edge Relay',
        version: '2.1',
        engine: '5-layer-edge',
        edge: 'cloudflare',
        directStreams: true,
        capabilities: ['streams', 'proxy', 'feeds', 'edge-cache'],
        origin: originBase,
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
            'X-Worker-Version': '2.1',
          },
          allowedOrigin,
        ),
      });
    }

    if (reqUrl.pathname === '/api/yt' || reqUrl.pathname.startsWith('/api/download')) {
      const relayed = await handleOriginApiRelay(request, reqUrl, env, ctx, colo);
      return applyAllowedOriginHeader(relayed, allowedOrigin);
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
    inferNormalizedAudioMime,
    resolveAllowedCorsOrigin,
  },
};

export default worker;
export { isAllowedUpstreamMediaUrl, inferNormalizedAudioMime, resolveAllowedCorsOrigin };
