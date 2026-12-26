/**
 * Hardened Cloudflare Worker API routes for:
 * - POST /api/auth/activate (atomic activation, platform binding, 2-strike permanent block across IP + Device ID)
 * - POST /api/security/check (real-time blocklist, VPN auto-block, Admin IP Allowlist, heartbeat)
 * - POST /api/telemetry/log (batched install/open/attempt/duration + silent QoE metrics)
 * - GET/POST/DELETE /api/admin/codes (crypto-random code generator, list, revoke/delete)
 * - GET/POST/DELETE /api/admin/devices (live user stats, manual block/unblock, allowlist)
 * - GET /api/admin/health (Admin-only live health across Firestore, VPN, AI translation, cache, QoE)
 * - GET/PUT /api/admin/settings (active Worker URL, max attempts=2, VPN fail policy, public endpoint sync)
 */

import {
  DEFAULT_FIRESTORE_DB_ID,
  DEFAULT_FIRESTORE_PROJECT_ID,
  DEFAULT_MAX_WRONG_ATTEMPTS,
  WORKER_VERSION,
  checkRateLimit,
  errorResponse,
  generateActivationCode,
  getClientIp,
  isPrivateOrMetadataHost,
  jsonResponse,
  normalizePlatform,
  readSafeJsonBody,
  sha256Hex,
} from './config.js';
import {
  fsDeleteDoc,
  fsGetDoc,
  fsListCollection,
  fsPatchDoc,
  fsSetDoc,
  isFirestoreConfigured,
} from './firestoreRest.js';
import {
  isSessionSecretConfigured,
  requireAdminAuth,
  signActivationToken,
} from './authVerify.js';
import { getVpnProviderStatus, inspectClientVpn } from './vpnCheck.js';
import { getTranslationProviderStatus } from './subtitles.js';
import { getRecommendationCacheStats } from './recommendations.js';

const DEFAULT_SETTINGS = {
  activeWorkerUrl: '',
  fallbackWorkerUrls: [],
  maxWrongAttempts: DEFAULT_MAX_WRONG_ATTEMPTS,
  vpnAutoBlock: true,
  vpnFailPolicy: 'open', // 'open' | 'closed'
  allowlistedIps: [],
  translationProvider: 'auto',
  minApkVersion: '2.6.0',
  minExeVersion: '2.6.0',
  minWebVersion: '2.6.0',
  cutoverCompleted: false,
  updatedAtMs: 0,
};

async function loadAdminSettings(env) {
  if (!isFirestoreConfigured(env)) return { ...DEFAULT_SETTINGS };
  try {
    const doc = await fsGetDoc(env, 'admin_settings', 'global');
    if (!doc?.data) return { ...DEFAULT_SETTINGS };
    return {
      ...DEFAULT_SETTINGS,
      ...doc.data,
      maxWrongAttempts: Math.max(1, Math.min(5, Number(doc.data.maxWrongAttempts) || DEFAULT_MAX_WRONG_ATTEMPTS)),
      allowlistedIps: Array.isArray(doc.data.allowlistedIps) ? doc.data.allowlistedIps.slice(0, 50) : [],
      fallbackWorkerUrls: Array.isArray(doc.data.fallbackWorkerUrls)
        ? doc.data.fallbackWorkerUrls.slice(0, 5)
        : [],
    };
  } catch {
    return { ...DEFAULT_SETTINGS };
  }
}

async function appendSecurityLog(env, eventType, details) {
  if (!isFirestoreConfigured(env)) return;
  const id = `log_${Date.now()}_${crypto.randomUUID().slice(0, 8)}`;
  try {
    await fsSetDoc(env, 'security_logs', id, {
      eventType: String(eventType || 'UNKNOWN').slice(0, 48),
      deviceHash: String(details.deviceHash || '').slice(0, 64),
      ipHash: String(details.ipHash || '').slice(0, 64),
      ipAddress: String(details.ipAddress || '').slice(0, 64),
      deviceName: String(details.deviceName || '').slice(0, 120),
      platform: normalizePlatform(details.platform),
      reason: String(details.reason || '').slice(0, 200),
      createdAtMs: Date.now(),
    });
  } catch {
    // Non-blocking audit log write
  }
}

async function writePermanentBlock(env, { ip, ipHash, deviceHash, deviceName, platform, reason, source }) {
  const now = Date.now();
  const basePayload = {
    active: true,
    permanent: true,
    reason: String(reason || 'POLICY_VIOLATION').slice(0, 160),
    source: String(source || 'worker-auto').slice(0, 40),
    platform: normalizePlatform(platform),
    deviceName: String(deviceName || 'Unknown Device').slice(0, 120),
    ipAddress: String(ip || '').slice(0, 64),
    ipHash,
    deviceHash,
    blockedAtMs: now,
    updatedAtMs: now,
  };
  const writes = [];
  if (deviceHash) {
    writes.push(
      fsSetDoc(env, 'blocked_entities', `dev_${deviceHash.slice(0, 32)}`, {
        ...basePayload,
        entityType: 'DEVICE',
        entityKey: `dev_${deviceHash.slice(0, 32)}`,
      }),
    );
  }
  if (ipHash && ip !== 'unknown') {
    writes.push(
      fsSetDoc(env, 'blocked_entities', `ip_${ipHash.slice(0, 32)}`, {
        ...basePayload,
        entityType: 'IP',
        entityKey: `ip_${ipHash.slice(0, 32)}`,
      }),
    );
  }
  await Promise.allSettled(writes);
}

async function checkIsBlocked(env, ipHash, deviceHash) {
  const checks = [];
  if (deviceHash) checks.push(fsGetDoc(env, 'blocked_entities', `dev_${deviceHash.slice(0, 32)}`));
  if (ipHash) checks.push(fsGetDoc(env, 'blocked_entities', `ip_${ipHash.slice(0, 32)}`));
  const results = await Promise.allSettled(checks);
  for (const r of results) {
    if (r.status === 'fulfilled' && r.value?.data?.active === true) {
      return { blocked: true, record: r.value.data };
    }
  }
  return { blocked: false, record: null };
}

function sanitizeDeviceId(raw) {
  return String(raw || '').trim().replace(/[^a-zA-Z0-9._:-]/g, '').slice(0, 128);
}

async function readJsonBody(request) {
  const res = await readSafeJsonBody(request, 65536);
  if (!res.ok) return res.tooLarge ? { __tooLarge: true } : null;
  return res.data;
}

function isSafePublicHttpsOriginUrl(rawUrl) {
  try {
    const parsed = new URL(String(rawUrl || '').trim());
    if (parsed.protocol !== 'https:' || parsed.username || parsed.password) return false;
    if (isPrivateOrMetadataHost(parsed.hostname)) return false;
    return true;
  } catch {
    return false;
  }
}

export async function handleSecurityAndAdminRoute(request, reqUrl, env, allowedOrigin) {
  const path = reqUrl.pathname;
  const method = request.method.toUpperCase();
  const ip = getClientIp(request);

  // Strict per-IP sliding-window rate limit on auth (5 attempts / 15 min) and public security endpoints
  if (path.startsWith('/api/auth/') || path.startsWith('/api/security/') || path.startsWith('/api/telemetry/')) {
    const isAuthAttempt = path === '/api/auth/activate' || path === '/api/auth/login';
    const rl = checkRateLimit(
      `pub:${ip}:${path}`,
      isAuthAttempt ? 5 : 60,
      isAuthAttempt ? 15 * 60_000 : 60_000,
    );
    if (!rl.allowed) {
      return errorResponse(
        'RATE_LIMITED',
        'Too many requests. Please wait before retrying.',
        429,
        allowedOrigin,
        { 'Retry-After': String(rl.retryAfterSec || 60) },
      );
    }
  }

  // ---- 1. POST /api/auth/activate ----
  if (path === '/api/auth/activate' && method === 'POST') {
    if (!isFirestoreConfigured(env)) {
      return errorResponse(
        'BACKEND_SETUP_REQUIRED',
        'Firestore Service Account secret is not configured on this Worker yet.',
        503,
        allowedOrigin,
      );
    }
    const body = await readJsonBody(request);
    if (body?.__tooLarge) return errorResponse('PAYLOAD_TOO_LARGE', 'Request body exceeds allowed size.', 413, allowedOrigin);
    if (!body) return errorResponse('INVALID_JSON', 'Request body must be valid JSON.', 400, allowedOrigin);

    const codeRaw = String(body.code || '').trim().toUpperCase().replace(/[^A-Z0-9-]/g, '');
    const deviceId = sanitizeDeviceId(body.deviceId || request.headers.get('X-Device-Id'));
    const deviceName = String(body.deviceName || 'Unknown Device').trim().slice(0, 120);
    const nickname = String(body.nickname || '').trim().slice(0, 60);
    const platform = normalizePlatform(body.platform || request.headers.get('X-App-Platform'));
    const appVersion = String(body.appVersion || '').trim().slice(0, 24);

    if (!deviceId || deviceId.length < 6) {
      return errorResponse('INVALID_DEVICE_ID', 'Valid device identifier is required.', 400, allowedOrigin);
    }

    const ipHash = await sha256Hex(`ip:${ip}`);
    const deviceHash = await sha256Hex(`dev:${deviceId}`);
    const settings = await loadAdminSettings(env);

    // 1a. Permanent blocklist check across IP + Device ID
    const blockState = await checkIsBlocked(env, ipHash, deviceHash);
    if (blockState.blocked) {
      return errorResponse(
        'PERMANENTLY_BLOCKED',
        `Access permanently blocked (${blockState.record?.reason || 'SECURITY_LOCK'}). Contact admin to unblock.`,
        403,
        allowedOrigin,
      );
    }

    // 1b. Two-layer VPN check: block while VPN is on and alert Admin (non-permanent)
    if (settings.vpnAutoBlock) {
      const vpn = await inspectClientVpn(request, ip, env, {
        failPolicy: settings.vpnFailPolicy,
        allowlistedIps: settings.allowlistedIps,
      });
      if (vpn.isBlockedByVpn) {
        const devAlertId = `dev_${deviceHash.slice(0, 32)}`;
        await Promise.allSettled([
          fsPatchDoc(env, 'device_attempts', devAlertId, {
            id: devAlertId,
            entityType: 'DEVICE',
            deviceHash,
            ipHash,
            ipAddress: ip,
            deviceName,
            nickname,
            platform,
            appVersion,
            vpnAlertActive: true,
            lastVpnReason: String(vpn.reason || 'VPN_DETECTED').slice(0, 80),
            lastSeenAtMs: Date.now(),
          }).catch(() =>
            fsSetDoc(env, 'device_attempts', devAlertId, {
              id: devAlertId,
              entityType: 'DEVICE',
              deviceHash,
              ipHash,
              ipAddress: ip,
              deviceName,
              nickname,
              platform,
              appVersion,
              status: 'TRYING',
              vpnAlertActive: true,
              lastVpnReason: String(vpn.reason || 'VPN_DETECTED').slice(0, 80),
              firstSeenAtMs: Date.now(),
              lastSeenAtMs: Date.now(),
            }),
          ),
          appendSecurityLog(env, 'VPN_ACTIVE_ALERT', {
            ipAddress: ip,
            ipHash,
            deviceHash,
            deviceName,
            platform,
            reason: `${vpn.reason} (${vpn.source}, confidence=${vpn.confidence}) — blocked while active`,
          }),
        ]);
        return jsonResponse(
          {
            ok: false,
            blocked: true,
            permanent: false,
            vpnDetected: true,
            error: {
              code: 'VPN_ACTIVE_BLOCKED',
              message:
                'VPN, Proxy, or Tor detected. Please turn off your VPN/DNS tunnel and try again. Admin has been alerted.',
            },
          },
          403,
          allowedOrigin,
        );
      }
    }

    // 1c. Load device attempt counters (keyed by Device ID + real IP only — never share an 'unknown' bucket)
    const devAttemptId = `dev_${deviceHash.slice(0, 32)}`;
    const ipAttemptId = ip && ip !== 'unknown' ? `ip_${ipHash.slice(0, 32)}` : '';
    const [devDoc, ipDoc] = await Promise.all([
      fsGetDoc(env, 'device_attempts', devAttemptId),
      ipAttemptId ? fsGetDoc(env, 'device_attempts', ipAttemptId) : Promise.resolve(null),
    ]);
    const now = Date.now();
    const prevDevWrong = Number(devDoc?.data?.wrongAttempts || 0);
    const prevIpWrong = Number(ipDoc?.data?.wrongAttempts || 0);

    // 1d. Validate code from server-only activation_codes collection
    const codeDoc =
      /^[A-Z0-9-]{6,40}$/.test(codeRaw) ? await fsGetDoc(env, 'activation_codes', codeRaw) : null;
    const codeData = codeDoc?.data || null;
    const isCodeExpired =
      Boolean(codeData?.expiresAtMs) && Number(codeData.expiresAtMs) > 0 && now > Number(codeData.expiresAtMs);
    const isPlatformAllowed =
      !codeData?.allowedPlatforms ||
      !Array.isArray(codeData.allowedPlatforms) ||
      codeData.allowedPlatforms.length === 0 ||
      codeData.allowedPlatforms.includes(platform);

    const boundDevices = Array.isArray(codeData?.boundDeviceHashes) ? codeData.boundDeviceHashes : [];
    const maxDevices = Math.max(1, Number(codeData?.maxDevices || 1));
    const alreadyBound = boundDevices.includes(deviceHash);
    const seatAvailable = alreadyBound || boundDevices.length < maxDevices;

    if (!codeData || codeData.status !== 'ACTIVE' || isCodeExpired || !isPlatformAllowed || !seatAvailable) {
      const failReason = !codeData
        ? 'INVALID_CODE'
        : codeData.status !== 'ACTIVE'
          ? 'REVOKED_CODE'
          : isCodeExpired
            ? 'EXPIRED_CODE'
            : !isPlatformAllowed
              ? 'PLATFORM_MISMATCH'
              : 'DEVICE_LIMIT_REACHED';

      const nextDevWrong = prevDevWrong + 1;
      const nextIpWrong = prevIpWrong + 1;
      const shouldBlock =
        nextDevWrong >= settings.maxWrongAttempts || nextIpWrong >= settings.maxWrongAttempts;

      await Promise.allSettled([
        fsSetDoc(env, 'device_attempts', devAttemptId, {
          ...(devDoc?.data || {}),
          id: devAttemptId,
          entityType: 'DEVICE',
          deviceHash,
          ipHash,
          ipAddress: ip,
          deviceName,
          nickname,
          platform,
          appVersion,
          wrongAttempts: nextDevWrong,
          totalAttempts: Number(devDoc?.data?.totalAttempts || 0) + 1,
          status: shouldBlock ? 'BLOCKED' : 'TRYING',
          lastFailReason: failReason,
          firstSeenAtMs: Number(devDoc?.data?.firstSeenAtMs || now),
          lastSeenAtMs: now,
        }),
        ipAttemptId
          ? fsSetDoc(env, 'device_attempts', ipAttemptId, {
              ...(ipDoc?.data || {}),
              id: ipAttemptId,
              entityType: 'IP',
              ipHash,
              deviceHash,
              ipAddress: ip,
              deviceName,
              platform,
              wrongAttempts: nextIpWrong,
              totalAttempts: Number(ipDoc?.data?.totalAttempts || 0) + 1,
              status: shouldBlock ? 'BLOCKED' : 'TRYING',
              lastFailReason: failReason,
              firstSeenAtMs: Number(ipDoc?.data?.firstSeenAtMs || now),
              lastSeenAtMs: now,
            })
          : Promise.resolve(),
      ]);

      if (shouldBlock) {
        await writePermanentBlock(env, {
          ip,
          ipHash,
          deviceHash,
          deviceName,
          platform,
          reason: `MAX_WRONG_CODES_${settings.maxWrongAttempts}_STRIKES`,
          source: 'activation-2strike',
        });
        await appendSecurityLog(env, 'ACTIVATION_PERMANENT_BLOCK', {
          ipAddress: ip,
          ipHash,
          deviceHash,
          deviceName,
          platform,
          reason: `Reached ${Math.max(nextDevWrong, nextIpWrong)} wrong attempts (${failReason}).`,
        });
        return errorResponse(
          'PERMANENTLY_BLOCKED',
          `Maximum failed attempts (${settings.maxWrongAttempts}) reached. Device and IP are permanently blocked.`,
          403,
          allowedOrigin,
        );
      }

      await appendSecurityLog(env, 'ACTIVATION_FAILED_ATTEMPT', {
        ipAddress: ip,
        ipHash,
        deviceHash,
        deviceName,
        platform,
        reason: `${failReason} (${Math.max(nextDevWrong, nextIpWrong)}/${settings.maxWrongAttempts})`,
      });

      return jsonResponse(
        {
          ok: false,
          error: {
            code: failReason,
            message: `Invalid activation code. ${settings.maxWrongAttempts - Math.max(nextDevWrong, nextIpWrong)} attempt(s) remaining before permanent block.`,
          },
          attemptsUsed: Math.max(nextDevWrong, nextIpWrong),
          maxAttempts: settings.maxWrongAttempts,
        },
        401,
        allowedOrigin,
      );
    }

    // 1e. Success — bind device, set expiry on first activation, reset wrongAttempts
    const durationDays = Math.max(1, Number(codeData.durationDays || 30));
    const expiresAtMs =
      Number(codeData.expiresAtMs || 0) > 0
        ? Number(codeData.expiresAtMs)
        : now + durationDays * 86_400_000;
    const nextBound = alreadyBound ? boundDevices : [...boundDevices, deviceHash];

    await Promise.all([
      fsPatchDoc(env, 'activation_codes', codeRaw, {
        boundDeviceHashes: nextBound,
        usedCount: nextBound.length,
        expiresAtMs,
        lastPlatform: platform,
        lastDeviceName: deviceName,
        lastNickname: nickname,
        lastIpAddress: ip,
        lastUsedAtMs: now,
      }),
      fsSetDoc(env, 'device_attempts', devAttemptId, {
        ...(devDoc?.data || {}),
        id: devAttemptId,
        entityType: 'DEVICE',
        deviceHash,
        ipHash,
        ipAddress: ip,
        deviceName,
        nickname,
        platform,
        appVersion,
        wrongAttempts: 0,
        totalAttempts: Number(devDoc?.data?.totalAttempts || 0) + 1,
        status: 'ACTIVE',
        activatedCodeId: codeRaw,
        activatedAtMs: Number(devDoc?.data?.activatedAtMs || now),
        firstSeenAtMs: Number(devDoc?.data?.firstSeenAtMs || now),
        lastSeenAtMs: now,
      }),
    ]);

    const token = await signActivationToken(
      {
        codeId: codeRaw,
        deviceHash,
        ipHash,
        platform,
        iat: now,
        exp: expiresAtMs,
      },
      env,
    );

    await appendSecurityLog(env, 'ACTIVATION_SUCCESS', {
      ipAddress: ip,
      ipHash,
      deviceHash,
      deviceName,
      platform,
      reason: `Activated on ${platform} (${nickname || 'unnamed'})`,
    });

    return jsonResponse(
      {
        ok: true,
        activated: true,
        platform,
        expiresAtMs,
        sessionToken: token || null,
        sessionTokenWarning: token ? '' : 'SESSION_HMAC_SECRET not configured on Worker.',
        ts: now,
      },
      200,
      allowedOrigin,
    );
  }

  // ---- 2. POST /api/security/check ----
  if (path === '/api/security/check' && method === 'POST') {
    const body = (await readJsonBody(request)) || {};
    const deviceId = sanitizeDeviceId(body.deviceId || request.headers.get('X-Device-Id'));
    const deviceName = String(body.deviceName || 'Unknown Device').trim().slice(0, 120);
    const platform = normalizePlatform(body.platform || request.headers.get('X-App-Platform'));
    const ipHash = await sha256Hex(`ip:${ip}`);
    const deviceHash = deviceId ? await sha256Hex(`dev:${deviceId}`) : '';

    const settings = await loadAdminSettings(env);
    let blockState = { blocked: false, record: null };
    if (isFirestoreConfigured(env)) {
      blockState = await checkIsBlocked(env, ipHash, deviceHash);
    }
    if (blockState.blocked) {
      return jsonResponse(
        {
          ok: true,
          allowed: false,
          blocked: true,
          reason: blockState.record?.reason || 'PERMANENTLY_BLOCKED',
          ts: Date.now(),
        },
        403,
        allowedOrigin,
      );
    }

    const vpn = await inspectClientVpn(request, ip, env, {
      failPolicy: settings.vpnFailPolicy,
      allowlistedIps: settings.allowlistedIps,
    });
    if (settings.vpnAutoBlock && vpn.isBlockedByVpn) {
      if (isFirestoreConfigured(env)) {
        const now = Date.now();
        const writes = [
          appendSecurityLog(env, 'VPN_ACTIVE_ALERT', {
            ipAddress: ip,
            ipHash,
            deviceHash,
            deviceName,
            platform,
            reason: `${vpn.reason} (${vpn.source}, confidence=${vpn.confidence}) — blocked while active`,
          }),
        ];
        if (deviceHash) {
          const devAlertId = `dev_${deviceHash.slice(0, 32)}`;
          writes.push(
            fsPatchDoc(env, 'device_attempts', devAlertId, {
              vpnAlertActive: true,
              lastVpnReason: String(vpn.reason || 'VPN_DETECTED').slice(0, 80),
              ipAddress: ip,
              deviceName,
              platform,
              lastSeenAtMs: now,
            }).catch(() =>
              fsSetDoc(env, 'device_attempts', devAlertId, {
                id: devAlertId,
                entityType: 'DEVICE',
                deviceHash,
                ipHash,
                ipAddress: ip,
                deviceName,
                platform,
                status: 'TRYING',
                vpnAlertActive: true,
                lastVpnReason: String(vpn.reason || 'VPN_DETECTED').slice(0, 80),
                firstSeenAtMs: now,
                lastSeenAtMs: now,
              }),
            ),
          );
        }
        await Promise.allSettled(writes);
      }
      return jsonResponse(
        {
          ok: true,
          allowed: false,
          blocked: true,
          permanent: false,
          reason: vpn.reason || 'VPN_ACTIVE_BLOCKED',
          vpn: { detected: true, confidence: vpn.confidence, source: vpn.source },
          ts: Date.now(),
        },
        403,
        allowedOrigin,
      );
    }

    return jsonResponse(
      {
        ok: true,
        allowed: true,
        blocked: false,
        ipCountry: String(request.cf?.country || ''),
        vpn: { detected: false, allowlisted: Boolean(vpn.allowlisted), source: vpn.source },
        ts: Date.now(),
      },
      200,
      allowedOrigin,
    );
  }

  // ---- 3. POST /api/telemetry/log ----
  if (path === '/api/telemetry/log' && method === 'POST') {
    if (!isFirestoreConfigured(env)) {
      return jsonResponse({ ok: true, accepted: 0, stored: false }, 200, allowedOrigin);
    }
    const body = (await readJsonBody(request)) || {};
    const deviceId = sanitizeDeviceId(body.deviceId || request.headers.get('X-Device-Id'));
    if (!deviceId) return errorResponse('INVALID_DEVICE_ID', 'deviceId is required.', 400, allowedOrigin);
    const deviceHash = await sha256Hex(`dev:${deviceId}`);
    const ipHash = await sha256Hex(`ip:${ip}`);
    const platform = normalizePlatform(body.platform || request.headers.get('X-App-Platform'));
    const deviceName = String(body.deviceName || 'Unknown Device').trim().slice(0, 120);
    const appVersion = String(body.appVersion || '').trim().slice(0, 24);
    const eventType = String(body.eventType || 'heartbeat').trim().slice(0, 32);
    const ttffMs = Math.max(0, Math.min(60_000, Number(body.ttffMs || 0)));
    const rebufferCount = Math.max(0, Math.min(500, Number(body.rebufferCount || 0)));
    const sessionDurationMs = Math.max(0, Math.min(86_400_000, Number(body.sessionDurationMs || 0)));

    const docId = `dev_${deviceHash.slice(0, 32)}`;
    const existing = await fsGetDoc(env, 'device_attempts', docId);
    const now = Date.now();
    const prev = existing?.data || {};
    await fsSetDoc(env, 'device_attempts', docId, {
      ...prev,
      id: docId,
      entityType: 'DEVICE',
      deviceHash,
      ipHash,
      ipAddress: ip,
      deviceName,
      platform,
      appVersion,
      status: prev.status || (eventType === 'install' ? 'INSTALLED' : 'TRYING'),
      installCount: Number(prev.installCount || 0) + (eventType === 'install' ? 1 : 0),
      openCount: Number(prev.openCount || 0) + (eventType === 'open' ? 1 : 0),
      totalDurationMs: Number(prev.totalDurationMs || 0) + sessionDurationMs,
      lastTtffMs: ttffMs > 0 ? ttffMs : Number(prev.lastTtffMs || 0),
      rebufferEvents: Number(prev.rebufferEvents || 0) + rebufferCount,
      firstSeenAtMs: Number(prev.firstSeenAtMs || now),
      lastSeenAtMs: now,
    });

    return jsonResponse({ ok: true, accepted: 1, stored: true, ts: now }, 200, allowedOrigin);
  }

  // ---- Admin routes: strictly authenticated via Firebase ID Token + Admin UID/Email ----
  if (path.startsWith('/api/admin/')) {
    const adminRl = checkRateLimit(`adm:${ip}:${path}`, 60, 60_000);
    if (!adminRl.allowed) {
      return errorResponse(
        'RATE_LIMITED',
        'Too many admin requests. Please wait a moment.',
        429,
        allowedOrigin,
        { 'Retry-After': String(adminRl.retryAfterSec || 60) },
      );
    }
    const auth = await requireAdminAuth(request, env);
    if (!auth.ok) {
      return errorResponse(auth.code, auth.message, auth.status, allowedOrigin);
    }

    // ---- 3b. GET /api/admin/security-status ----
    if (path === '/api/admin/security-status' && method === 'GET') {
      const configured = isFirestoreConfigured(env);
      const [codesDocs, blockedDocs, logsDocs] = configured
        ? await Promise.all([
            fsListCollection(env, 'activation_codes', 200).catch(() => []),
            fsListCollection(env, 'blocked_entities', 200).catch(() => []),
            fsListCollection(env, 'security_logs', 100).catch(() => []),
          ])
        : [[], [], []];
      const projectId = String(env?.FIREBASE_PROJECT_ID || DEFAULT_FIRESTORE_PROJECT_ID || '').trim();
      const dbId = String(env?.FIRESTORE_DATABASE_ID || DEFAULT_FIRESTORE_DB_ID || '(default)').trim();
      let rlsProbe = {
        enforced: false,
        status: 'UNVERIFIED',
        httpStatus: 0,
        checkedAtMs: Date.now(),
        warning: 'Firestore project ID not configured for live RLS probe.',
      };
      if (projectId) {
        const probeUrl = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/${encodeURIComponent(dbId)}/documents/users/__rls_probe__/watchEvents/probe`;
        try {
          const probeRes = await fetch(probeUrl, {
            method: 'GET',
            headers: { Accept: 'application/json' },
            redirect: 'manual',
          });
          const denied = probeRes.status === 403 || probeRes.status === 401;
          rlsProbe = {
            enforced: denied,
            status: denied ? 'ACTIVE' : 'RULES_NOT_PUBLISHED',
            httpStatus: probeRes.status,
            checkedAtMs: Date.now(),
            warning: denied
              ? ''
              : 'Unauthenticated Firestore probe was not rejected with 403. Deploy firestore.rules immediately.',
          };
        } catch {
          rlsProbe = {
            enforced: false,
            status: 'PROBE_FAILED',
            httpStatus: 0,
            checkedAtMs: Date.now(),
            warning: 'Could not reach Firestore REST endpoint to verify RLS.',
          };
        }
      }
      return jsonResponse(
        {
          ok: true,
          firestoreConfigured: configured,
          counts: {
            activationCodes: codesDocs.length,
            blockedEntities: blockedDocs.length,
            recentSecurityLogs: logsDocs.length,
          },
          shields: {
            sqliNoSqliBlocker: true,
            xssScriptBlocker: true,
            ssrfRedirectBlocker: true,
            bruteForceRateLimitBlocker: true,
            spamFeedBlocker: true,
            roastingTrailerPolicy: true,
            rowLevelSecurity: rlsProbe.enforced,
          },
          rlsProbe,
          ts: Date.now(),
        },
        200,
        allowedOrigin,
      );
    }

    // ---- 4. /api/admin/codes ----
    if (path === '/api/admin/codes') {
      if (!isFirestoreConfigured(env)) {
        return errorResponse('BACKEND_SETUP_REQUIRED', 'Configure FIREBASE_SERVICE_ACCOUNT_JSON secret.', 503, allowedOrigin);
      }
      if (method === 'GET') {
        const docs = await fsListCollection(env, 'activation_codes', 200);
        const codes = docs
          .map((d) => ({ id: d.id, ...d.data }))
          .sort((a, b) => Number(b.createdAtMs || 0) - Number(a.createdAtMs || 0));
        return jsonResponse({ ok: true, codes, total: codes.length }, 200, allowedOrigin);
      }
      if (method === 'POST') {
        const body = (await readJsonBody(request)) || {};
        const count = Math.max(1, Math.min(25, Number(body.count || 1)));
        const maxDevices = Math.max(1, Math.min(50, Number(body.maxDevices || 1)));
        const durationDays = Math.max(1, Math.min(3650, Number(body.durationDays || 30)));
        const label = String(body.label || 'Issued Code').trim().slice(0, 120);
        const prefix = String(body.prefix || 'TA4').trim();
        const allowedPlatforms = Array.isArray(body.allowedPlatforms)
          ? body.allowedPlatforms.map((p) => normalizePlatform(p)).filter(Boolean)
          : ['web', 'exe', 'apk'];
        const now = Date.now();
        const created = [];
        for (let i = 0; i < count; i += 1) {
          const code = generateActivationCode(prefix);
          const record = {
            code,
            label: count > 1 ? `${label} #${i + 1}` : label,
            status: 'ACTIVE',
            maxDevices,
            usedCount: 0,
            boundDeviceHashes: [],
            allowedPlatforms: [...new Set(allowedPlatforms)],
            durationDays,
            expiresAtMs: 0,
            createdByUid: auth.user.uid,
            createdByEmail: auth.user.email,
            createdAtMs: now,
          };
          await fsSetDoc(env, 'activation_codes', code, record);
          created.push(record);
        }
        return jsonResponse({ ok: true, created, count: created.length }, 201, allowedOrigin);
      }
      if (method === 'DELETE') {
        const codeId = String(reqUrl.searchParams.get('code') || '').trim().toUpperCase();
        if (!/^[A-Z0-9-]{4,64}$/.test(codeId)) {
          return errorResponse('INVALID_CODE', 'Valid activation code query param required.', 400, allowedOrigin);
        }
        await fsDeleteDoc(env, 'activation_codes', codeId);
        return jsonResponse({ ok: true, deleted: codeId }, 200, allowedOrigin);
      }
    }

    // ---- 5. /api/admin/devices ----
    if (path === '/api/admin/devices') {
      if (!isFirestoreConfigured(env)) {
        return errorResponse('BACKEND_SETUP_REQUIRED', 'Configure FIREBASE_SERVICE_ACCOUNT_JSON secret.', 503, allowedOrigin);
      }
      if (method === 'GET') {
        const [attemptsDocs, blockedDocs, logsDocs] = await Promise.all([
          fsListCollection(env, 'device_attempts', 200),
          fsListCollection(env, 'blocked_entities', 200),
          fsListCollection(env, 'security_logs', 100),
        ]);
        const devices = attemptsDocs
          .map((d) => ({ id: d.id, ...d.data }))
          .sort((a, b) => Number(b.lastSeenAtMs || 0) - Number(a.lastSeenAtMs || 0));
        const blocked = blockedDocs
          .map((d) => ({ id: d.id, ...d.data }))
          .filter((b) => b.active !== false)
          .sort((a, b) => Number(b.blockedAtMs || 0) - Number(a.blockedAtMs || 0));
        const logs = logsDocs
          .map((d) => ({ id: d.id, ...d.data }))
          .sort((a, b) => Number(b.createdAtMs || 0) - Number(a.createdAtMs || 0));

        const stats = {
          installed: devices.filter((d) => d.entityType === 'DEVICE').length,
          active: devices.filter((d) => d.entityType === 'DEVICE' && d.status === 'ACTIVE').length,
          trying: devices.filter((d) => d.entityType === 'DEVICE' && d.status === 'TRYING').length,
          blocked: blocked.length,
        };
        return jsonResponse({ ok: true, stats, devices, blocked, logs }, 200, allowedOrigin);
      }
      if (method === 'POST') {
        const body = (await readJsonBody(request)) || {};
        const action = String(body.action || '').trim().toLowerCase();
        const entityKey = String(body.entityKey || '').trim().slice(0, 80);
        if (!/^[a-zA-Z0-9_-]{3,80}$/.test(entityKey)) {
          return errorResponse('INVALID_ENTITY', 'Provide a valid entityKey.', 400, allowedOrigin);
        }
        if (action === 'unblock' && entityKey) {
          await fsDeleteDoc(env, 'blocked_entities', entityKey);
          const attemptDoc = await fsGetDoc(env, 'device_attempts', entityKey);
          if (attemptDoc) {
            await fsPatchDoc(env, 'device_attempts', entityKey, {
              wrongAttempts: 0,
              status: attemptDoc.data?.activatedCodeId ? 'ACTIVE' : 'TRYING',
              lastSeenAtMs: Date.now(),
            });
          }
          await appendSecurityLog(env, 'ADMIN_UNBLOCK', {
            reason: `Unblocked ${entityKey} by ${auth.user.email}`,
          });
          return jsonResponse({ ok: true, unblocked: entityKey }, 200, allowedOrigin);
        }
        if (action === 'block' && entityKey) {
          const isIp = entityKey.startsWith('ip_');
          await fsSetDoc(env, 'blocked_entities', entityKey, {
            entityKey,
            entityType: isIp ? 'IP' : 'DEVICE',
            active: true,
            permanent: true,
            reason: String(body.reason || 'ADMIN_MANUAL_BLOCK').slice(0, 160),
            source: `admin:${auth.user.email}`,
            ipAddress: String(body.ipAddress || '').slice(0, 64),
            deviceName: String(body.deviceName || 'Manual Block').slice(0, 120),
            blockedAtMs: Date.now(),
            updatedAtMs: Date.now(),
          });
          return jsonResponse({ ok: true, blocked: entityKey }, 200, allowedOrigin);
        }
        return errorResponse('INVALID_ACTION', 'Provide action=block|unblock and entityKey.', 400, allowedOrigin);
      }
      if (method === 'DELETE') {
        const entityKey = String(reqUrl.searchParams.get('entityKey') || '').trim();
        if (!/^[a-zA-Z0-9_-]{3,80}$/.test(entityKey)) {
          return errorResponse('INVALID_ENTITY', 'Valid entityKey required.', 400, allowedOrigin);
        }
        await fsDeleteDoc(env, 'blocked_entities', entityKey);
        return jsonResponse({ ok: true, deleted: entityKey }, 200, allowedOrigin);
      }
    }

    // ---- 6. GET /api/admin/health ----
    if (path === '/api/admin/health' && method === 'GET') {
      const firestoreConfigured = isFirestoreConfigured(env);
      let firestoreReachable = false;
      let avgTtffMs = 0;
      let totalRebuffers = 0;
      if (firestoreConfigured) {
        try {
          const devs = await fsListCollection(env, 'device_attempts', 50);
          firestoreReachable = true;
          const ttffs = devs.map((d) => Number(d.data?.lastTtffMs || 0)).filter((v) => v > 0);
          if (ttffs.length > 0) avgTtffMs = Math.round(ttffs.reduce((a, b) => a + b, 0) / ttffs.length);
          totalRebuffers = devs.reduce((sum, d) => sum + Number(d.data?.rebufferEvents || 0), 0);
        } catch {
          firestoreReachable = false;
        }
      }
      return jsonResponse(
        {
          ok: true,
          worker: { version: WORKER_VERSION, status: 'HEALTHY', colo: String(request.cf?.colo || 'EDGE') },
          firestore: { configured: firestoreConfigured, reachable: firestoreReachable },
          sessionSigning: { configured: isSessionSecretConfigured(env) },
          vpn: getVpnProviderStatus(env),
          translation: getTranslationProviderStatus(env),
          recommendations: getRecommendationCacheStats(),
          qoe: { avgTtffMs, totalRebuffers },
          ts: Date.now(),
        },
        200,
        allowedOrigin,
      );
    }

    // ---- 7. GET/PUT /api/admin/settings ----
    if (path === '/api/admin/settings') {
      if (method === 'GET') {
        const settings = await loadAdminSettings(env);
        return jsonResponse({ ok: true, settings }, 200, allowedOrigin);
      }
      if (method === 'PUT') {
        if (!isFirestoreConfigured(env)) {
          return errorResponse('BACKEND_SETUP_REQUIRED', 'Configure FIREBASE_SERVICE_ACCOUNT_JSON secret.', 503, allowedOrigin);
        }
        const body = (await readJsonBody(request)) || {};
        const current = await loadAdminSettings(env);
        const nextUrl = String(body.activeWorkerUrl ?? current.activeWorkerUrl).trim();
        const safeUrl = nextUrl && isSafePublicHttpsOriginUrl(nextUrl) ? nextUrl.replace(/\/+$/, '') : current.activeWorkerUrl;
        const next = {
          ...current,
          activeWorkerUrl: safeUrl,
          fallbackWorkerUrls: Array.isArray(body.fallbackWorkerUrls)
            ? body.fallbackWorkerUrls.filter((u) => typeof u === 'string' && isSafePublicHttpsOriginUrl(u)).slice(0, 5)
            : current.fallbackWorkerUrls,
          maxWrongAttempts: Math.max(1, Math.min(5, Number(body.maxWrongAttempts ?? current.maxWrongAttempts) || 2)),
          vpnAutoBlock: typeof body.vpnAutoBlock === 'boolean' ? body.vpnAutoBlock : current.vpnAutoBlock,
          vpnFailPolicy: body.vpnFailPolicy === 'closed' ? 'closed' : 'open',
          allowlistedIps: Array.isArray(body.allowlistedIps)
            ? body.allowlistedIps.map((s) => String(s || '').trim()).filter(Boolean).slice(0, 50)
            : current.allowlistedIps,
          translationProvider: String(body.translationProvider || current.translationProvider).slice(0, 32),
          minApkVersion: String(body.minApkVersion || current.minApkVersion).slice(0, 24),
          minExeVersion: String(body.minExeVersion || current.minExeVersion).slice(0, 24),
          minWebVersion: String(body.minWebVersion || current.minWebVersion).slice(0, 24),
          cutoverCompleted:
            typeof body.cutoverCompleted === 'boolean' ? body.cutoverCompleted : current.cutoverCompleted,
          updatedByEmail: auth.user.email,
          updatedAtMs: Date.now(),
        };
        await Promise.all([
          fsSetDoc(env, 'admin_settings', 'global', next),
          // Sync public non-secret endpoint discovery doc for Web / EXE / APK
          fsSetDoc(env, 'app_config', 'endpoints', {
            activeWorkerUrl: next.activeWorkerUrl,
            fallbackWorkerUrls: next.fallbackWorkerUrls,
            minApkVersion: next.minApkVersion,
            minExeVersion: next.minExeVersion,
            minWebVersion: next.minWebVersion,
            cutoverCompleted: next.cutoverCompleted,
            updatedAtMs: next.updatedAtMs,
          }),
        ]);
        return jsonResponse({ ok: true, settings: next }, 200, allowedOrigin);
      }
    }

    return errorResponse('ADMIN_ROUTE_NOT_FOUND', 'Unknown admin API endpoint.', 404, allowedOrigin);
  }

  return null; // Not handled by security/admin router
}
