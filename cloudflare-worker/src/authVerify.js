/**
 * Firebase Auth ID Token verifier (Google public JWK + crypto.subtle RS256),
 * Admin UID/email authorization, and HMAC-SHA256 activation session tokens.
 */

import {
  DEFAULT_FIRESTORE_PROJECT_ID,
  base64UrlDecode,
  base64UrlEncode,
  safeEqual,
} from './config.js';

const GOOGLE_JWK_URL =
  'https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com';

let jwkCache = { keys: new Map(), expiresAtMs: 0 };

async function getGoogleJwks() {
  const now = Date.now();
  if (jwkCache.keys.size > 0 && now < jwkCache.expiresAtMs) {
    return jwkCache.keys;
  }
  const res = await fetch(GOOGLE_JWK_URL, { headers: { Accept: 'application/json' } });
  if (!res.ok) throw new Error(`Failed to fetch Firebase JWK certs (${res.status})`);
  const cc = String(res.headers.get('Cache-Control') || '');
  const maxAgeMatch = cc.match(/max-age=(\d+)/i);
  const maxAgeSec = maxAgeMatch ? Math.max(300, Math.min(21600, Number(maxAgeMatch[1]))) : 3600;
  const json = await res.json();
  const map = new Map();
  for (const jwk of Array.isArray(json?.keys) ? json.keys : []) {
    if (!jwk?.kid) continue;
    const cryptoKey = await crypto.subtle.importKey(
      'jwk',
      jwk,
      { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
      false,
      ['verify'],
    );
    map.set(jwk.kid, cryptoKey);
  }
  jwkCache = { keys: map, expiresAtMs: now + maxAgeSec * 1000 };
  return map;
}

export async function verifyFirebaseIdToken(token, env) {
  const raw = String(token || '').trim();
  if (!raw || raw.length > 16384) return null;
  const parts = raw.split('.');
  if (parts.length !== 3 || !parts[2]) return null;

  let header;
  let payload;
  try {
    header = JSON.parse(new TextDecoder().decode(base64UrlDecode(parts[0])));
    payload = JSON.parse(new TextDecoder().decode(base64UrlDecode(parts[1])));
  } catch {
    return null;
  }
  const alg = String(header?.alg || '').trim();
  if (!alg || alg.toLowerCase() === 'none' || alg !== 'RS256') return null;
  if (typeof header?.kid !== 'string' || !header.kid.trim()) return null;
  if (header?.typ !== undefined && String(header.typ).toUpperCase() !== 'JWT') return null;

  const projectId = String(env?.FIREBASE_PROJECT_ID || DEFAULT_FIRESTORE_PROJECT_ID).trim();
  const nowSec = Math.floor(Date.now() / 1000);
  if (payload?.aud !== projectId) return null;
  if (payload?.iss !== `https://securetoken.google.com/${projectId}`) return null;
  if (!payload?.sub || typeof payload.sub !== 'string') return null;
  if (typeof payload.exp !== 'number' || payload.exp <= nowSec - 30) return null;
  if (typeof payload.iat !== 'number' || payload.iat > nowSec + 60) return null;

  const jwks = await getGoogleJwks();
  const pubKey = jwks.get(header.kid);
  if (!pubKey) return null;

  const sigBytes = base64UrlDecode(parts[2]);
  const signedBytes = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  const ok = await crypto.subtle.verify('RSASSA-PKCS1-v1_5', pubKey, sigBytes, signedBytes);
  if (!ok) return null;

  return {
    uid: payload.sub,
    email: String(payload.email || '').trim().toLowerCase(),
    emailVerified: payload.email_verified === true,
    name: String(payload.name || '').trim(),
  };
}

export function isAuthorizedAdmin(user, env) {
  if (!user || !user.uid || user.emailVerified !== true) return false;
  const userEmail = String(user.email || '').trim().toLowerCase();

  const rawAdminUids = String(env?.ADMIN_UIDS || '').trim();
  const rawAdminEmails = String(env?.ADMIN_EMAILS || '').trim().toLowerCase();

  // Fail closed when neither ADMIN_UIDS nor ADMIN_EMAILS is configured as a Worker Secret/Var
  if (!rawAdminUids && !rawAdminEmails) return false;

  if (rawAdminUids) {
    // Strict single-UID binding: reject comma-separated multi-admin sprawl
    const pinnedUid = rawAdminUids.split(',').map((s) => s.trim()).filter(Boolean);
    if (pinnedUid.length !== 1 || !safeEqual(user.uid, pinnedUid[0])) return false;
  }

  if (rawAdminEmails) {
    const pinnedEmail = rawAdminEmails.split(',').map((s) => s.trim()).filter(Boolean);
    if (pinnedEmail.length !== 1 || !safeEqual(userEmail, pinnedEmail[0])) return false;
  }

  return true;
}

export async function requireAdminAuth(request, env) {
  const authHeader = String(request.headers.get('Authorization') || '');
  if (!authHeader.toLowerCase().startsWith('bearer ')) {
    return { ok: false, status: 401, code: 'AUTH_REQUIRED', message: 'Admin bearer token required.' };
  }
  const token = authHeader.slice(7).trim();
  if (!token) {
    return { ok: false, status: 401, code: 'AUTH_REQUIRED', message: 'Empty bearer token.' };
  }
  let user;
  try {
    user = await verifyFirebaseIdToken(token, env);
  } catch {
    return { ok: false, status: 503, code: 'AUTH_VERIFY_UNAVAILABLE', message: 'Unable to verify token.' };
  }
  if (!user) {
    return { ok: false, status: 401, code: 'INVALID_TOKEN', message: 'Invalid or expired Firebase ID token.' };
  }
  if (!isAuthorizedAdmin(user, env)) {
    return { ok: false, status: 403, code: 'ADMIN_FORBIDDEN', message: 'Verified admin account required.' };
  }
  return { ok: true, user };
}

async function importHmacKey(secret) {
  return crypto.subtle.importKey(
    'raw',
    new TextEncoder().encode(String(secret)),
    { name: 'HMAC', hash: 'SHA-256' },
    false,
    ['sign', 'verify'],
  );
}

export function isSessionSecretConfigured(env) {
  return String(env?.SESSION_HMAC_SECRET || '').trim().length >= 24;
}

export async function signActivationToken(claims, env) {
  const secret = String(env?.SESSION_HMAC_SECRET || '').trim();
  if (secret.length < 24) return '';
  const body = base64UrlEncode(new TextEncoder().encode(JSON.stringify(claims)));
  const key = await importHmacKey(secret);
  const sig = await crypto.subtle.sign('HMAC', key, new TextEncoder().encode(body));
  return `${body}.${base64UrlEncode(new Uint8Array(sig))}`;
}

export async function verifyActivationToken(token, env) {
  const secret = String(env?.SESSION_HMAC_SECRET || '').trim();
  if (secret.length < 24) return null;
  const parts = String(token || '').trim().split('.');
  if (parts.length !== 2) return null;
  const key = await importHmacKey(secret);
  const sig = await crypto.subtle.sign('HMAC', key, new TextEncoder().encode(parts[0]));
  const expected = base64UrlEncode(new Uint8Array(sig));
  if (!safeEqual(expected, parts[1])) return null;
  try {
    const claims = JSON.parse(new TextDecoder().decode(base64UrlDecode(parts[0])));
    if (!claims || typeof claims.exp !== 'number' || claims.exp < Date.now()) return null;
    return claims;
  } catch {
    return null;
  }
}
