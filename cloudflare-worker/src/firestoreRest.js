/**
 * Pure Web Standards Firestore REST client for Cloudflare Workers.
 * Uses RS256 OAuth2 Service Account JWT via crypto.subtle — NO firebase-admin required.
 */

import {
  DEFAULT_FIRESTORE_DB_ID,
  DEFAULT_FIRESTORE_PROJECT_ID,
  base64UrlDecode,
  base64UrlEncode,
} from './config.js';

let cachedToken = { accessToken: '', expiresAtMs: 0, cacheKey: '' };
let cachedPrivateKey = { pem: '', cryptoKey: null };

function resolveServiceAccount(env) {
  const rawJson = String(env?.FIREBASE_SERVICE_ACCOUNT_JSON || '').trim();
  if (rawJson) {
    try {
      const parsed = JSON.parse(rawJson);
      if (parsed.client_email && parsed.private_key) {
        return {
          clientEmail: String(parsed.client_email).trim(),
          privateKey: String(parsed.private_key).replace(/\\n/g, '\n'),
          projectId: String(parsed.project_id || env?.FIREBASE_PROJECT_ID || DEFAULT_FIRESTORE_PROJECT_ID).trim(),
          dbId: String(env?.FIRESTORE_DB_ID || DEFAULT_FIRESTORE_DB_ID).trim(),
        };
      }
    } catch {
      return null;
    }
  }
  const clientEmail = String(env?.FIREBASE_CLIENT_EMAIL || '').trim();
  const privateKey = String(env?.FIREBASE_PRIVATE_KEY || '').replace(/\\n/g, '\n').trim();
  if (!clientEmail || !privateKey) return null;
  return {
    clientEmail,
    privateKey,
    projectId: String(env?.FIREBASE_PROJECT_ID || DEFAULT_FIRESTORE_PROJECT_ID).trim(),
    dbId: String(env?.FIRESTORE_DB_ID || DEFAULT_FIRESTORE_DB_ID).trim(),
  };
}

export function isFirestoreConfigured(env) {
  return Boolean(resolveServiceAccount(env));
}

function pemToArrayBuffer(pem) {
  const body = String(pem || '')
    .replace(/-----BEGIN [^-]+-----/g, '')
    .replace(/-----END [^-]+-----/g, '')
    .replace(/\s+/g, '');
  const bin = atob(body);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i += 1) bytes[i] = bin.charCodeAt(i);
  return bytes.buffer;
}

async function importServicePrivateKey(pem) {
  if (cachedPrivateKey.pem === pem && cachedPrivateKey.cryptoKey) {
    return cachedPrivateKey.cryptoKey;
  }
  const key = await crypto.subtle.importKey(
    'pkcs8',
    pemToArrayBuffer(pem),
    { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
    false,
    ['sign'],
  );
  cachedPrivateKey = { pem, cryptoKey: key };
  return key;
}

async function getOAuthAccessToken(sa) {
  const nowMs = Date.now();
  const cacheKey = `${sa.clientEmail}:${sa.projectId}`;
  if (cachedToken.accessToken && cachedToken.cacheKey === cacheKey && nowMs < cachedToken.expiresAtMs - 60_000) {
    return cachedToken.accessToken;
  }
  const nowSec = Math.floor(nowMs / 1000);
  const header = base64UrlEncode(new TextEncoder().encode(JSON.stringify({ alg: 'RS256', typ: 'JWT' })));
  const claim = base64UrlEncode(
    new TextEncoder().encode(
      JSON.stringify({
        iss: sa.clientEmail,
        scope: 'https://www.googleapis.com/auth/datastore',
        aud: 'https://oauth2.googleapis.com/token',
        iat: nowSec,
        exp: nowSec + 3600,
      }),
    ),
  );
  const signingInput = `${header}.${claim}`;
  const key = await importServicePrivateKey(sa.privateKey);
  const sig = await crypto.subtle.sign(
    'RSASSA-PKCS1-v1_5',
    key,
    new TextEncoder().encode(signingInput),
  );
  const assertion = `${signingInput}.${base64UrlEncode(new Uint8Array(sig))}`;

  const tokenRes = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion,
    }),
  });
  if (!tokenRes.ok) {
    throw new Error(`OAuth token exchange failed (${tokenRes.status})`);
  }
  const data = await tokenRes.json();
  if (!data?.access_token) {
    throw new Error('OAuth token response missing access_token');
  }
  cachedToken = {
    accessToken: String(data.access_token),
    expiresAtMs: nowMs + (Number(data.expires_in) || 3600) * 1000,
    cacheKey,
  };
  return cachedToken.accessToken;
}

export function encodeFirestoreValue(val) {
  if (val === null || val === undefined) return { nullValue: null };
  if (typeof val === 'boolean') return { booleanValue: val };
  if (typeof val === 'number') {
    if (!Number.isFinite(val)) return { integerValue: '0' };
    if (Number.isInteger(val)) return { integerValue: String(val) };
    return { doubleValue: val };
  }
  if (typeof val === 'string') return { stringValue: val };
  if (Array.isArray(val)) {
    return { arrayValue: { values: val.map((item) => encodeFirestoreValue(item)) } };
  }
  if (typeof val === 'object') {
    const fields = {};
    for (const [k, v] of Object.entries(val)) {
      if (v !== undefined) fields[k] = encodeFirestoreValue(v);
    }
    return { mapValue: { fields } };
  }
  return { stringValue: String(val) };
}

export function decodeFirestoreValue(fv) {
  if (!fv || typeof fv !== 'object') return null;
  if ('stringValue' in fv) return fv.stringValue;
  if ('booleanValue' in fv) return Boolean(fv.booleanValue);
  if ('integerValue' in fv) return Number(fv.integerValue);
  if ('doubleValue' in fv) return Number(fv.doubleValue);
  if ('timestampValue' in fv) return fv.timestampValue;
  if ('nullValue' in fv) return null;
  if ('arrayValue' in fv) {
    const list = fv.arrayValue?.values;
    return Array.isArray(list) ? list.map((item) => decodeFirestoreValue(item)) : [];
  }
  if ('mapValue' in fv) {
    const out = {};
    const fields = fv.mapValue?.fields || {};
    for (const [k, v] of Object.entries(fields)) out[k] = decodeFirestoreValue(v);
    return out;
  }
  return null;
}

function decodeDocument(doc) {
  if (!doc || !doc.name) return null;
  const parts = String(doc.name).split('/');
  const id = parts[parts.length - 1] || '';
  const data = {};
  const fields = doc.fields || {};
  for (const [k, v] of Object.entries(fields)) data[k] = decodeFirestoreValue(v);
  return { id, data, updateTime: doc.updateTime || '' };
}

function buildDocsRoot(sa) {
  return `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(sa.projectId)}/databases/${encodeURIComponent(sa.dbId)}/documents`;
}

export async function firestoreRequest(env, pathSuffix, options = {}) {
  const sa = resolveServiceAccount(env);
  if (!sa) {
    const err = new Error('FIRESTORE_NOT_CONFIGURED');
    err.code = 'FIRESTORE_NOT_CONFIGURED';
    throw err;
  }
  const token = await getOAuthAccessToken(sa);
  const url = `${buildDocsRoot(sa)}${pathSuffix}`;
  const res = await fetch(url, {
    ...options,
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
      ...(options.headers || {}),
    },
  });
  return res;
}

export async function fsGetDoc(env, collection, docId) {
  const res = await firestoreRequest(
    env,
    `/${encodeURIComponent(collection)}/${encodeURIComponent(docId)}`,
    { method: 'GET' },
  );
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`Firestore GET failed (${res.status})`);
  return decodeDocument(await res.json());
}

export async function fsSetDoc(env, collection, docId, data) {
  const fields = {};
  for (const [k, v] of Object.entries(data || {})) {
    if (v !== undefined) fields[k] = encodeFirestoreValue(v);
  }
  const res = await firestoreRequest(
    env,
    `/${encodeURIComponent(collection)}/${encodeURIComponent(docId)}`,
    {
      method: 'PATCH',
      body: JSON.stringify({ fields }),
    },
  );
  if (!res.ok) throw new Error(`Firestore SET failed (${res.status})`);
  return decodeDocument(await res.json());
}

export async function fsPatchDoc(env, collection, docId, partialData) {
  const keys = Object.keys(partialData || {}).filter((k) => partialData[k] !== undefined);
  if (!keys.length) return fsGetDoc(env, collection, docId);
  const fields = {};
  for (const k of keys) fields[k] = encodeFirestoreValue(partialData[k]);
  const mask = keys.map((k) => `updateMask.fieldPaths=${encodeURIComponent(k)}`).join('&');
  const res = await firestoreRequest(
    env,
    `/${encodeURIComponent(collection)}/${encodeURIComponent(docId)}?${mask}`,
    {
      method: 'PATCH',
      body: JSON.stringify({ fields }),
    },
  );
  if (!res.ok) throw new Error(`Firestore PATCH failed (${res.status})`);
  return decodeDocument(await res.json());
}

export async function fsDeleteDoc(env, collection, docId) {
  const res = await firestoreRequest(
    env,
    `/${encodeURIComponent(collection)}/${encodeURIComponent(docId)}`,
    { method: 'DELETE' },
  );
  if (res.status === 404) return false;
  if (!res.ok) throw new Error(`Firestore DELETE failed (${res.status})`);
  return true;
}

export async function fsListCollection(env, collection, pageSize = 100) {
  const safeSize = Math.max(1, Math.min(300, Number(pageSize) || 100));
  const res = await firestoreRequest(
    env,
    `/${encodeURIComponent(collection)}?pageSize=${safeSize}`,
    { method: 'GET' },
  );
  if (res.status === 404) return [];
  if (!res.ok) throw new Error(`Firestore LIST failed (${res.status})`);
  const json = await res.json();
  const docs = Array.isArray(json?.documents) ? json.documents : [];
  return docs.map((d) => decodeDocument(d)).filter(Boolean);
}

export { base64UrlDecode };
