/**
 * SSRF-allowlisted subtitle track fetch/proxy & on-the-fly translation chain.
 * Translation priority:
 *   1. Cloudflare Workers AI binding (`env.AI`, `@cf/meta/m2m100-1.2b`)
 *   2. MyMemory free public API (optional `env.MYMEMORY_EMAIL`)
 *   3. Optional LibreTranslate (`env.LIBRETRANSLATE_URL` + `env.TRANSLATE_API_KEY`)
 * Caches results in Cloudflare Cache API (24h TTL) to stay well within free tiers.
 */

import { errorResponse, jsonResponse, isPrivateOrMetadataHost } from './config.js';

const VIDEO_ID_RE = /^[a-zA-Z0-9_-]{11}$/;
const LANG_RE = /^[a-z]{2,3}(?:-[A-Za-z0-9]{2,4})?$/;
const ALLOWED_CAPTION_HOSTS = ['youtube.com', 'www.youtube.com', 'm.youtube.com'];

export function getTranslationProviderStatus(env) {
  const hasWorkersAi = Boolean(env?.AI && typeof env.AI.run === 'function');
  const hasLibre = Boolean(String(env?.LIBRETRANSLATE_URL || '').trim());
  return {
    workersAiBound: hasWorkersAi,
    myMemoryAvailable: true,
    libreTranslateConfigured: hasLibre,
    activePrimary: hasWorkersAi ? 'cloudflare-workers-ai' : hasLibre ? 'libretranslate' : 'mymemory',
  };
}

function isAllowedCaptionUrl(rawUrl) {
  try {
    const parsed = new URL(String(rawUrl || ''));
    if (parsed.protocol !== 'https:') return false;
    const host = parsed.hostname.toLowerCase();
    if (isPrivateOrMetadataHost(host)) return false;
    return ALLOWED_CAPTION_HOSTS.some((h) => host === h || host.endsWith(`.${h}`));
  } catch {
    return false;
  }
}

function stripTagsAndEntities(text) {
  return String(text || '')
    .replace(/<[^>]*>/g, '')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/\s+/g, ' ')
    .trim();
}

export async function handleSubtitleTracks(request, reqUrl, env, allowedOrigin) {
  const videoId = String(reqUrl.searchParams.get('v') || reqUrl.searchParams.get('videoId') || '').trim();
  if (!VIDEO_ID_RE.test(videoId)) {
    return errorResponse('INVALID_VIDEO_ID', 'Valid 11-character videoId is required.', 400, allowedOrigin);
  }

  const cacheKey = `https://edge-subtitle-tracks.internal/v1/${encodeURIComponent(videoId)}`;
  let cache = null;
  try {
    if (typeof caches !== 'undefined' && caches.default) {
      cache = caches.default;
      const hit = await cache.match(cacheKey);
      if (hit) {
        const data = await hit.json();
        return jsonResponse(data, 200, allowedOrigin, { 'X-Edge-Cache': 'HIT' });
      }
    }
  } catch {
    cache = null;
  }

  let tracks = [];
  let cues = [];
  const requestedLang = String(reqUrl.searchParams.get('lang') || '').trim();
  try {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 5000);
    const watchRes = await fetch(`https://www.youtube.com/watch?v=${encodeURIComponent(videoId)}`, {
      signal: controller.signal,
      headers: {
        'User-Agent':
          'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36',
        'Accept-Language': 'en-US,en;q=0.9',
      },
    });
    clearTimeout(timer);
    if (watchRes.ok) {
      const html = await watchRes.text();
      const match = html.match(/"captionTracks"\s*:\s*(\[[\s\S]*?\])\s*,\s*"audioTracks"/);
      if (match) {
        const parsedTracks = JSON.parse(match[1]);
        if (Array.isArray(parsedTracks)) {
          tracks = parsedTracks
            .filter((t) => t?.baseUrl && isAllowedCaptionUrl(t.baseUrl))
            .slice(0, 20)
            .map((t) => ({
              lang: String(t.languageCode || 'en').slice(0, 16),
              name: stripTagsAndEntities(t.name?.simpleText || t.name?.runs?.[0]?.text || t.languageCode || 'Captions'),
              isAuto: String(t.kind || '').toLowerCase() === 'asr',
              baseUrl: String(t.baseUrl),
            }));
        }
      }
    }
  } catch {
    // Gracefully return empty honest result below
  }

  const chosenTrack =
    tracks.find((t) => requestedLang && t.lang.toLowerCase() === requestedLang.toLowerCase()) ||
    tracks.find((t) => t.lang.startsWith('en') && !t.isAuto) ||
    tracks[0] ||
    null;

  if (chosenTrack && reqUrl.searchParams.get('includeCues') !== '0' && isAllowedCaptionUrl(chosenTrack.baseUrl)) {
    try {
      const sep = chosenTrack.baseUrl.includes('?') ? '&' : '?';
      const json3Url = `${chosenTrack.baseUrl}${sep}fmt=json3`;
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), 5000);
      const capRes = await fetch(json3Url, { signal: controller.signal });
      clearTimeout(timer);
      if (capRes.ok) {
        const capJson = await capRes.json();
        const events = Array.isArray(capJson?.events) ? capJson.events : [];
        cues = events
          .filter((ev) => Array.isArray(ev?.segs) && typeof ev.tStartMs === 'number')
          .slice(0, 1200)
          .map((ev) => ({
            startMs: Math.max(0, Math.round(ev.tStartMs)),
            endMs: Math.max(0, Math.round((ev.tStartMs || 0) + (ev.dDurationMs || 2500))),
            text: stripTagsAndEntities(ev.segs.map((s) => s?.utf8 || '').join('')),
          }))
          .filter((c) => c.text.length > 0);
      }
    } catch {
      cues = [];
    }
  }

  const payload = {
    ok: true,
    videoId,
    available: tracks.length > 0,
    message: tracks.length > 0 ? '' : 'No captions available for this video.',
    tracks: tracks.map(({ baseUrl: _omitted, ...safe }) => safe),
    activeLang: chosenTrack?.lang || '',
    cues,
    ts: Date.now(),
  };

  if (cache && !requestedLang) {
    try {
      await cache.put(
        cacheKey,
        new Response(JSON.stringify(payload), {
          headers: { 'Content-Type': 'application/json', 'Cache-Control': 'public, max-age=1800' },
        }),
      );
    } catch {
      // Best effort cache
    }
  }

  return jsonResponse(payload, 200, allowedOrigin, { 'X-Edge-Cache': 'MISS' });
}

async function translateViaWorkersAi(text, sourceLang, targetLang, env) {
  if (!env?.AI || typeof env.AI.run !== 'function') return null;
  try {
    const out = await env.AI.run('@cf/meta/m2m100-1.2b', {
      text,
      source_lang: sourceLang || 'en',
      target_lang: targetLang,
    });
    const translated = String(out?.translated_text || '').trim();
    return translated ? { text: translated, provider: 'cloudflare-workers-ai' } : null;
  } catch {
    return null;
  }
}

async function translateViaMyMemory(text, sourceLang, targetLang, env) {
  try {
    const src = sourceLang && sourceLang !== 'auto' ? sourceLang.slice(0, 2) : 'en';
    const tgt = targetLang.slice(0, 2);
    if (src === tgt) return { text, provider: 'passthrough' };
    const params = new URLSearchParams({ q: text.slice(0, 480), langpair: `${src}|${tgt}` });
    const email = String(env?.MYMEMORY_EMAIL || '').trim();
    if (email) params.set('de', email);
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 5000);
    const res = await fetch(`https://api.mymemory.translated.net/get?${params.toString()}`, {
      signal: controller.signal,
      headers: { Accept: 'application/json' },
    });
    clearTimeout(timer);
    if (!res.ok) return null;
    const data = await res.json();
    const translated = String(data?.responseData?.translatedText || '').trim();
    if (!translated || /MYMEMORY WARNING/i.test(translated)) return null;
    return { text: translated, provider: 'mymemory' };
  } catch {
    return null;
  }
}

async function translateViaLibre(text, sourceLang, targetLang, env) {
  const baseUrl = String(env?.LIBRETRANSLATE_URL || '').trim().replace(/\/+$/, '');
  if (!baseUrl) return null;
  try {
    const parsed = new URL(baseUrl);
    if (parsed.protocol !== 'https:' || isPrivateOrMetadataHost(parsed.hostname)) return null;
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 5000);
    const res = await fetch(`${parsed.origin}/translate`, {
      method: 'POST',
      signal: controller.signal,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        q: text,
        source: sourceLang || 'auto',
        target: targetLang,
        format: 'text',
        api_key: String(env?.TRANSLATE_API_KEY || '').trim() || undefined,
      }),
    });
    clearTimeout(timer);
    if (!res.ok) return null;
    const data = await res.json();
    const translated = String(data?.translatedText || '').trim();
    return translated ? { text: translated, provider: 'libretranslate' } : null;
  } catch {
    return null;
  }
}

export async function handleSubtitleTranslate(request, env, allowedOrigin) {
  const MAX_BYTES = 65536;
  const declaredLen = Number(request.headers.get('Content-Length') || 0);
  if (Number.isFinite(declaredLen) && declaredLen > MAX_BYTES) {
    return errorResponse('BODY_TOO_LARGE', 'Request body too large.', 413, allowedOrigin);
  }
  let body;
  try {
    const raw = await request.text();
    if (raw.length > MAX_BYTES) {
      return errorResponse('BODY_TOO_LARGE', 'Request body too large.', 413, allowedOrigin);
    }
    const parsed = raw ? JSON.parse(raw) : {};
    const hasBadKey = (val, depth = 0) => {
      if (depth > 6) return true;
      if (!val || typeof val !== 'object') return false;
      if (Array.isArray(val)) return val.length > 200 || val.some((x) => hasBadKey(x, depth + 1));
      for (const [k, v] of Object.entries(val)) {
        if (k === '__proto__' || k === 'constructor' || k === 'prototype' || k.startsWith('$')) return true;
        if (hasBadKey(v, depth + 1)) return true;
      }
      return false;
    };
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed) || hasBadKey(parsed)) {
      return errorResponse('INVALID_PAYLOAD', 'Disallowed fields in request body.', 400, allowedOrigin);
    }
    body = parsed;
  } catch {
    return errorResponse('INVALID_JSON', 'Expected JSON body.', 400, allowedOrigin);
  }
  const sourceLang = String(body?.sourceLang || 'en').trim().toLowerCase();
  const targetLang = String(body?.targetLang || '').trim().toLowerCase();
  const rawCues = Array.isArray(body?.cues) ? body.cues : [];

  if (!LANG_RE.test(targetLang)) {
    return errorResponse('INVALID_TARGET_LANG', 'Provide a valid ISO target language code.', 400, allowedOrigin);
  }
  if (rawCues.length === 0 || rawCues.length > 40) {
    return errorResponse('INVALID_CUE_BATCH', 'Provide between 1 and 40 subtitle cues per batch.', 400, allowedOrigin);
  }

  const normalized = rawCues.map((c) => ({
    id: String(c?.id ?? '').slice(0, 40),
    text: stripTagsAndEntities(c?.text || '').slice(0, 420),
  }));

  const cacheSig = await crypto.subtle.digest(
    'SHA-256',
    new TextEncoder().encode(`${sourceLang}->${targetLang}:${JSON.stringify(normalized)}`),
  );
  const hashHex = Array.from(new Uint8Array(cacheSig)).map((b) => b.toString(16).padStart(2, '0')).join('').slice(0, 32);
  const cacheUrl = `https://edge-translate-cache.internal/v1/${hashHex}`;

  let cache = null;
  try {
    if (typeof caches !== 'undefined' && caches.default) {
      cache = caches.default;
      const hit = await cache.match(cacheUrl);
      if (hit) {
        const data = await hit.json();
        return jsonResponse(data, 200, allowedOrigin, { 'X-Edge-Cache': 'HIT' });
      }
    }
  } catch {
    cache = null;
  }

  // Translate in compact chunks of 5 joined by sentinel to stay fast & free-tier friendly
  const translations = [];
  let providerUsed = 'unavailable';
  const joinedSep = ' ||| ';
  for (let i = 0; i < normalized.length; i += 5) {
    const slice = normalized.slice(i, i + 5);
    const nonEmpty = slice.filter((s) => s.text.length > 0);
    if (!nonEmpty.length) {
      for (const s of slice) translations.push({ id: s.id, text: '' });
      continue;
    }
    const combined = nonEmpty.map((s) => s.text).join(joinedSep);
    const res =
      (await translateViaWorkersAi(combined, sourceLang, targetLang, env)) ||
      (await translateViaMyMemory(combined, sourceLang, targetLang, env)) ||
      (await translateViaLibre(combined, sourceLang, targetLang, env));

    if (res && res.text) {
      providerUsed = res.provider;
      const parts = res.text.split(/\s*\|\|\|\s*/);
      let pi = 0;
      for (const s of slice) {
        if (!s.text) {
          translations.push({ id: s.id, text: '' });
        } else {
          translations.push({ id: s.id, text: stripTagsAndEntities(parts[pi] || s.text) });
          pi += 1;
        }
      }
    } else {
      for (const s of slice) translations.push({ id: s.id, text: s.text, untranslated: true });
    }
  }

  const payload = {
    ok: true,
    sourceLang,
    targetLang,
    provider: providerUsed,
    translations,
    ts: Date.now(),
  };

  if (cache && providerUsed !== 'unavailable') {
    try {
      await cache.put(
        cacheUrl,
        new Response(JSON.stringify(payload), {
          headers: { 'Content-Type': 'application/json', 'Cache-Control': 'public, max-age=86400' },
        }),
      );
    } catch {
      // Best effort cache
    }
  }

  return jsonResponse(payload, 200, allowedOrigin, { 'X-Edge-Cache': 'MISS' });
}
