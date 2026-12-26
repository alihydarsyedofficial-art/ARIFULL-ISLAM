/**
 * Centralized Cloudflare Worker runtime config, CORS, security headers,
 * SHA-256 helpers, and lightweight isolate rate limiter.
 * Zero hardcoded third-party secrets or vercel.app fallbacks.
 */

export const DEFAULT_FIRESTORE_PROJECT_ID = 'ai-studio-applet-webapp-a0b41';
export const DEFAULT_FIRESTORE_DB_ID =
  'ai-studio-android-tricka4i-11db460a-bf51-4912-9a2a-b3437c898ad2';
export const DEFAULT_MAX_WRONG_ATTEMPTS = 2;
export const WORKER_VERSION = '3.0.0';

const RATE_LIMIT_BUCKETS = new Map();
const MAX_RATE_BUCKETS = 4000;

export function getOriginApiBase(env) {
  const configured = String(env?.ORIGIN_API_BASE || '').trim().replace(/\/+$/, '');
  if (!configured) return '';
  try {
    const parsed = new URL(configured);
    if (parsed.protocol !== 'https:') return '';
    return parsed.origin;
  } catch {
    return '';
  }
}

export function getClientIp(request) {
  const cfIp = String(request.headers.get('CF-Connecting-IP') || '').trim();
  if (cfIp) return cfIp.slice(0, 64);
  const realIp = String(request.headers.get('X-Real-IP') || '').trim();
  if (realIp) return realIp.slice(0, 64);
  const fwd = String(request.headers.get('X-Forwarded-For') || '')
    .split(',')[0]
    .trim();
  if (fwd) return fwd.slice(0, 64);
  return 'unknown';
}

export function resolveStrictCorsOrigin(request, env) {
  const rawOrigin = String(request.headers.get('Origin') || '').trim();
  if (!rawOrigin || rawOrigin === 'null') return '';
  if (
    rawOrigin.startsWith('file://') ||
    rawOrigin.startsWith('capacitor://') ||
    rawOrigin.startsWith('app://') ||
    rawOrigin.startsWith('ionic://')
  ) {
    return rawOrigin;
  }
  const extraSet = new Set(
    String(env?.ALLOWED_ORIGINS || '')
      .split(',')
      .map((s) => s.trim().toLowerCase())
      .filter(Boolean),
  );
  if (extraSet.has(rawOrigin.toLowerCase())) return rawOrigin;
  try {
    const parsed = new URL(rawOrigin);
    const reqUrl = new URL(request.url);
    const host = parsed.hostname.toLowerCase();
    if (parsed.host.toLowerCase() === reqUrl.host.toLowerCase()) return rawOrigin;
    if (host === 'localhost' || host === '127.0.0.1') return rawOrigin;
    if (extraSet.has(host)) return rawOrigin;
    if (parsed.protocol === 'https:') {
      if (host.endsWith('.workers.dev') || host.endsWith('.pages.dev') || host.endsWith('.run.app')) {
        return rawOrigin;
      }
    }
  } catch {
    return '';
  }
  return '';
}

export function buildSecurityHeaders(allowedOrigin = '', extra = {}) {
  const headers = {
    'Strict-Transport-Security': 'max-age=31536000; includeSubDomains',
    'X-Content-Type-Options': 'nosniff',
    'X-Frame-Options': 'DENY',
    'Content-Security-Policy': "frame-ancestors 'none'",
    'Cross-Origin-Opener-Policy': 'same-origin-allow-popups',
    'Cross-Origin-Resource-Policy': 'same-site',
    'Referrer-Policy': 'strict-origin-when-cross-origin',
    'Permissions-Policy': 'camera=(), microphone=(), geolocation=()',
    'Access-Control-Allow-Methods': 'GET, POST, PUT, DELETE, HEAD, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type, Authorization, Range, Accept, X-Device-Id, X-App-Platform',
    'Access-Control-Expose-Headers':
      'Content-Length, Content-Range, Content-Type, Accept-Ranges, X-Edge-Cache, X-Edge-Colo, X-Worker-Version',
    'Vary': 'Origin',
    'X-Worker-Version': WORKER_VERSION,
    ...extra,
  };
  if (allowedOrigin) {
    headers['Access-Control-Allow-Origin'] = allowedOrigin;
  }
  return headers;
}

export function jsonResponse(payload, status = 200, allowedOrigin = '', extraHeaders = {}) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: buildSecurityHeaders(allowedOrigin, {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
      ...extraHeaders,
    }),
  });
}

export function errorResponse(code, message, status = 400, allowedOrigin = '', extraHeaders = {}) {
  return jsonResponse(
    {
      ok: false,
      error: {
        code: String(code || 'ERROR').slice(0, 64),
        message: String(message || 'Request could not be completed.').slice(0, 240),
      },
      ts: Date.now(),
    },
    status,
    allowedOrigin,
    extraHeaders,
  );
}

export async function sha256Hex(input) {
  const bytes = new TextEncoder().encode(String(input || ''));
  const digest = await crypto.subtle.digest('SHA-256', bytes);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export function safeEqual(a, b) {
  const sa = String(a || '');
  const sb = String(b || '');
  if (sa.length !== sb.length || sa.length === 0) return false;
  let diff = 0;
  for (let i = 0; i < sa.length; i += 1) {
    diff |= sa.charCodeAt(i) ^ sb.charCodeAt(i);
  }
  return diff === 0;
}

export function normalizePlatform(raw) {
  const val = String(raw || '').trim().toLowerCase();
  if (val === 'apk' || val === 'android') return 'apk';
  if (val === 'exe' || val === 'windows' || val === 'desktop' || val === 'electron') return 'exe';
  return 'web';
}

export function checkRateLimit(bucketKey, maxRequests = 30, windowMs = 60_000) {
  const now = Date.now();
  if (RATE_LIMIT_BUCKETS.size > MAX_RATE_BUCKETS) {
    for (const [k, v] of RATE_LIMIT_BUCKETS.entries()) {
      if (now > v.resetAt) RATE_LIMIT_BUCKETS.delete(k);
    }
  }
  const existing = RATE_LIMIT_BUCKETS.get(bucketKey);
  if (!existing || now > existing.resetAt) {
    RATE_LIMIT_BUCKETS.set(bucketKey, { count: 1, resetAt: now + windowMs });
    return { allowed: true, remaining: maxRequests - 1, resetAt: now + windowMs };
  }
  if (existing.count >= maxRequests) {
    const retryAfterSec = Math.max(1, Math.ceil((existing.resetAt - now) / 1000));
    return { allowed: false, remaining: 0, resetAt: existing.resetAt, retryAfterSec };
  }
  existing.count += 1;
  return { allowed: true, remaining: maxRequests - existing.count, resetAt: existing.resetAt, retryAfterSec: 0 };
}

export function assertResourceOwnership(auth, resourceOwnerId) {
  if (!auth || !auth.ok) {
    return { ok: false, status: 401, code: 'UNAUTHORIZED', message: 'Authentication required.' };
  }
  if (auth.isAdmin === true) {
    return { ok: true, status: 200 };
  }
  const callerUid = String(auth.uid || '').trim();
  const ownerUid = String(resourceOwnerId || '').trim();
  if (!callerUid || !ownerUid || callerUid !== ownerUid) {
    return { ok: false, status: 403, code: 'FORBIDDEN_OWNERSHIP', message: 'Forbidden: resource ownership mismatch.' };
  }
  return { ok: true, status: 200 };
}

const WORKER_SPAM_GIBBERISH_RE =
  /\b(bepaly|1xbet|melbet|mostbet|linebet|bet365|betwinner|parimatch|stake\s*casino|online\s*casino|slot\s*jackpot|free\s*spins\s*bonus|sportsbook\s*promo|crypto\s*giveaway\s*live|double\s*your\s*btc|elon\s*musk\s*live\s*giveaway)\b/i;

export function isSpamOrGibberishTitle(title) {
  return WORKER_SPAM_GIBBERISH_RE.test(String(title || ''));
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
  if (nums.length === 1) {
    return nums[0] <= 0xffffffff ? nums[0] : null;
  }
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

export function isPrivateOrMetadataHost(hostname) {
  const h = String(hostname || '')
    .trim()
    .toLowerCase()
    .replace(/^\[|\]$/g, '')
    .replace(/\.$/, '');
  if (!h) return true;
  if (
    h === 'localhost' ||
    h === '::1' ||
    h === '::' ||
    h === '0.0.0.0' ||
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
      h === '::1' ||
      h === '::' ||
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
  if (ipv4Int !== null) {
    return isBlockedIpv4Int(ipv4Int);
  }
  if (/^(0\.|10\.|100\.(6[4-9]|[7-9]\d|1[01]\d|12[0-7])\.|127\.|169\.254\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(h)) {
    return true;
  }
  return false;
}

export function sanitizeJsonObject(value, depth = 0) {
  if (depth > 8 || value === null || typeof value !== 'object') return value;
  if (Array.isArray(value)) {
    return value.slice(0, 200).map((item) => sanitizeJsonObject(item, depth + 1));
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
    clean[k] = sanitizeJsonObject(v, depth + 1);
  }
  return clean;
}

export async function readSafeJsonBody(request, maxBytes = 65536) {
  const lenHeader = Number(request.headers.get('content-length') || 0);
  if (Number.isFinite(lenHeader) && lenHeader > maxBytes) {
    return { ok: false, tooLarge: true, data: null };
  }
  let raw = '';
  try {
    raw = await request.text();
  } catch {
    return { ok: false, tooLarge: false, data: null };
  }
  if (raw.length > maxBytes) {
    return { ok: false, tooLarge: true, data: null };
  }
  if (!raw.trim()) {
    return { ok: true, tooLarge: false, data: Object.create(null) };
  }
  try {
    const parsed = JSON.parse(raw);
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      return { ok: false, tooLarge: false, data: null };
    }
    return { ok: true, tooLarge: false, data: sanitizeJsonObject(parsed) };
  } catch {
    return { ok: false, tooLarge: false, data: null };
  }
}

export function base64UrlEncode(bytes) {
  let bin = '';
  const view = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  for (let i = 0; i < view.length; i += 1) bin += String.fromCharCode(view[i]);
  return btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

export function base64UrlDecode(str) {
  const padded = String(str || '').replace(/-/g, '+').replace(/_/g, '/');
  const padLen = (4 - (padded.length % 4)) % 4;
  const bin = atob(padded + '='.repeat(padLen));
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i += 1) out[i] = bin.charCodeAt(i);
  return out;
}

export function generateActivationCode(prefix = 'TA4') {
  const alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  const rand = new Uint8Array(12);
  crypto.getRandomValues(rand);
  const chars = Array.from(rand, (b) => alphabet[b % alphabet.length]).join('');
  const cleanPrefix = String(prefix || 'TA4')
    .toUpperCase()
    .replace(/[^A-Z0-9]/g, '')
    .slice(0, 6) || 'TA4';
  return `${cleanPrefix}-${chars.slice(0, 4)}-${chars.slice(4, 8)}-${chars.slice(8, 12)}`;
}
