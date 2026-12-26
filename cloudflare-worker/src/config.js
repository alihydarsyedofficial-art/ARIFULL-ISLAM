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
  if (!rawOrigin || rawOrigin.toLowerCase() === 'null') return '';
  // Native Electron / Capacitor / Android WebView origins
  if (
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
    'X-Content-Type-Options': 'nosniff',
    'Referrer-Policy': 'strict-origin-when-cross-origin',
    'Permissions-Policy': 'camera=(), microphone=(), geolocation=()',
    'Content-Security-Policy': "default-src 'none'; frame-ancestors 'none'",
    'Cross-Origin-Opener-Policy': 'same-origin-allow-popups',
    'Cross-Origin-Resource-Policy': 'cross-origin',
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
  const maxLen = Math.max(sa.length, sb.length);
  let diff = sa.length ^ sb.length;
  for (let i = 0; i < maxLen; i += 1) {
    const ca = i < sa.length ? sa.charCodeAt(i) : 0;
    const cb = i < sb.length ? sb.charCodeAt(i) : 0;
    diff |= ca ^ cb;
  }
  return maxLen > 0 && diff === 0;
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
    return { allowed: false, remaining: 0, resetAt: existing.resetAt };
  }
  existing.count += 1;
  return { allowed: true, remaining: maxRequests - existing.count, resetAt: existing.resetAt };
}

function parseIpv4Part(part) {
  if (/^0x[0-9a-f]+$/i.test(part)) return Number.parseInt(part, 16);
  if (/^0[0-7]+$/.test(part)) return Number.parseInt(part, 8);
  if (/^\d+$/.test(part)) return Number.parseInt(part, 10);
  return Number.NaN;
}

export function isPrivateOrMetadataHost(hostname) {
  const h = String(hostname || '').trim().toLowerCase().replace(/^\[|\]$/g, '').replace(/\.$/, '');
  if (!h || h === 'localhost' || h === '::' || h === '::1' || h === '0.0.0.0') return true;
  if (h.endsWith('.local') || h.endsWith('.internal') || h.endsWith('.localhost')) return true;
  if (h.includes(':')) return true;
  if (/^[0-9a-fx.]+$/i.test(h)) {
    const parts = h.split('.');
    if (parts.length >= 1 && parts.length <= 4 && parts.every(Boolean)) {
      const nums = parts.map(parseIpv4Part);
      if (nums.every((n) => Number.isFinite(n) && n >= 0)) {
        let value = 0;
        let valid = true;
        if (nums.length === 1 && nums[0] <= 0xffffffff) value = nums[0] >>> 0;
        else if (nums.length === 2 && nums[0] <= 255 && nums[1] <= 0xffffff) value = ((nums[0] << 24) | nums[1]) >>> 0;
        else if (nums.length === 3 && nums[0] <= 255 && nums[1] <= 255 && nums[2] <= 0xffff) value = ((nums[0] << 24) | (nums[1] << 16) | nums[2]) >>> 0;
        else if (nums.length === 4 && nums.every((n) => n <= 255)) value = ((nums[0] << 24) | (nums[1] << 16) | (nums[2] << 8) | nums[3]) >>> 0;
        else valid = false;
        if (valid) {
          const a = (value >>> 24) & 255;
          const b = (value >>> 16) & 255;
          if (
            a === 0 || a === 10 || a === 127 ||
            (a === 100 && b >= 64 && b <= 127) ||
            (a === 169 && b === 254) ||
            (a === 172 && b >= 16 && b <= 31) ||
            (a === 192 && b === 168) ||
            a >= 224
          ) return true;
        }
      }
    }
  }
  return false;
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
