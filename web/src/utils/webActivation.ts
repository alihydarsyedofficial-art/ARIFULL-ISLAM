import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  limit,
  onSnapshot,
  orderBy,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  type DocumentSnapshot,
  type Timestamp,
  type Unsubscribe,
} from 'firebase/firestore';
import {
  checkCurrentWebClientBan,
  computeBanKey,
  fetchWebClientIp,
  getFirebaseAuthInstance,
  getFirebaseDbInstance,
  getOrCreateWebDeviceId,
  getWebDeviceFingerprint,
  getWebDeviceInfo,
  sha256Hex,
  verifyCurrentSessionWithFirebase,
  type BannedClientRecord,
  type WebClientBanStatus,
} from './firebaseAdmin';

export type ActivationPlatform = 'apk' | 'web' | 'exe';
export const ALL_ACTIVATION_PLATFORMS: ActivationPlatform[] = ['apk', 'web', 'exe'];
export const MAX_WRONG_ACTIVATION_ATTEMPTS = 2;

const COLLECTION_CODES = 'activationCodes';
const COLLECTION_TAMPER_ALERTS = 'tamperAlerts';
const COLLECTION_BAN_LIST = 'banList';

const KEY_SAVED_CODE = 'tricka4if_web_activation_code_v1';
const KEY_SAVED_NICKNAME = 'tricka4if_web_nickname_v1';
const KEY_EXPIRES_AT_MS = 'tricka4if_web_activation_expires_v1';
const KEY_LAST_VERIFIED_MS = 'tricka4if_web_activation_verified_v1';
const KEY_WRONG_ATTEMPTS = 'tricka4if_web_activation_wrong_v1';
const KEY_PERM_LOCKED = 'tricka4if_web_activation_locked_v1';
const KEY_PERM_LOCK_REASON = 'tricka4if_web_activation_lock_reason_v1';
const DAY_MS = 86_400_000;
const CODE_ID_REGEX = /^[A-Z0-9-]{6,40}$/;
const CODE_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

export interface ActivationCodeRecord {
  code: string;
  label: string;
  active: boolean;
  maxDevices: number;
  usedDeviceCount: number;
  deviceHashes: string[];
  deviceSummaries: string[];
  allowedPlatforms: ActivationPlatform[];
  lastPlatform: string;
  durationDays: number;
  expiresAtMs: number;
  lastDeviceInfo: string;
  lastIpHash: string;
  lastNickname: string;
  createdByUid: string;
  createdAtMs: number;
  updatedAtMs: number;
}

export interface TamperAlertRecord {
  alertId: string;
  deviceId: string;
  deviceHash: string;
  ipAddress: string;
  ipHash: string;
  reason: string;
  detail: string;
  deviceInfo: string;
  platform: 'android' | 'web';
  appVersion: string;
  reportedAtMs: number;
}

export type ActivationAccessState =
  | { status: 'checking' }
  | { status: 'allowed'; reason: string; code: string; expiresAtMs: number }
  | { status: 'blocked'; ban: WebClientBanStatus }
  | {
      status: 'requires_activation';
      errorMessage: string;
      deviceId: string;
      ipAddress: string;
      attemptsUsed: number;
      maxAttempts: number;
    };

export function normalizeActivationCode(raw: string): string {
  return String(raw || '')
    .trim()
    .toUpperCase()
    .replace(/\s+/g, '')
    .replace(/[^A-Z0-9-]/g, '');
}

export function isValidActivationCodeFormat(raw: string): boolean {
  return CODE_ID_REGEX.test(normalizeActivationCode(raw));
}

export function normalizeAllowedPlatforms(raw: unknown): ActivationPlatform[] {
  const arr = Array.isArray(raw) ? raw : [];
  const cleaned: ActivationPlatform[] = [];
  for (const item of arr) {
    const val = String(item || '').trim().toLowerCase();
    if ((val === 'apk' || val === 'web' || val === 'exe') && !cleaned.includes(val)) {
      cleaned.push(val);
    }
  }
  return cleaned.length > 0 ? cleaned : ['apk', 'web'];
}

export function isPlatformAllowed(
  allowedPlatforms: string[] | undefined,
  platform: ActivationPlatform,
): boolean {
  if (!Array.isArray(allowedPlatforms) || allowedPlatforms.length === 0) return true;
  const target = platform.toLowerCase();
  return allowedPlatforms.some((p) => String(p || '').trim().toLowerCase() === target);
}

export function generateActivationCode(prefix = 'TA4'): string {
  const cleanPrefix =
    normalizeActivationCode(prefix).replace(/-/g, '').slice(0, 6) || 'TA4';
  const chunk = (len: number): string => {
    const bytes = new Uint8Array(len);
    crypto.getRandomValues(bytes);
    let out = '';
    for (let i = 0; i < len; i++) {
      out += CODE_ALPHABET[bytes[i] % CODE_ALPHABET.length];
    }
    return out;
  };
  return `${cleanPrefix}-${chunk(4)}-${chunk(4)}`;
}

export function computeExpiresAtMs(
  existingExpiresAtMs: number,
  durationDays: number,
  nowMs: number,
): number {
  if (existingExpiresAtMs > 0) return existingExpiresAtMs;
  const safeDays = Math.max(1, Math.min(3650, Math.round(durationDays || 30)));
  return nowMs + safeDays * DAY_MS;
}

export function isCodeExpired(expiresAtMs: number, nowMs = Date.now()): boolean {
  return expiresAtMs > 0 && nowMs > expiresAtMs;
}

function readStorage(key: string): string {
  try {
    return localStorage.getItem(key) || '';
  } catch {
    return '';
  }
}

function writeStorage(key: string, value: string): void {
  try {
    localStorage.setItem(key, value);
  } catch {
    // Ignore storage quota errors in private mode.
  }
}

function removeStorage(key: string): void {
  try {
    localStorage.removeItem(key);
  } catch {
    // Ignore.
  }
}

export function savedWebNickname(): string {
  return readStorage(KEY_SAVED_NICKNAME);
}

export function saveWebNickname(nickname: string): void {
  writeStorage(KEY_SAVED_NICKNAME, String(nickname || '').trim().slice(0, 60));
}

export function savedWebCode(): string {
  return normalizeActivationCode(readStorage(KEY_SAVED_CODE));
}

const KEY_CACHE_SEAL = 'tricka4if_web_activation_seal_v1';

async function computeWebCacheSeal(code: string, expiresAtMs: number, lastVerifiedMs: number): Promise<string> {
  const deviceId = getOrCreateWebDeviceId();
  return sha256Hex(`ta4_web_vault|${deviceId}|${code}|${expiresAtMs}|${lastVerifiedMs}`);
}

async function saveVerifiedWebCode(code: string, expiresAtMs: number): Promise<void> {
  const safeExpiry = Math.max(0, expiresAtMs);
  const verifiedAt = Date.now();
  writeStorage(KEY_SAVED_CODE, code);
  writeStorage(KEY_EXPIRES_AT_MS, String(safeExpiry));
  writeStorage(KEY_LAST_VERIFIED_MS, String(verifiedAt));
  try {
    const seal = await computeWebCacheSeal(code, safeExpiry, verifiedAt);
    writeStorage(KEY_CACHE_SEAL, seal);
  } catch {
    // Non-fatal in restricted WebCrypto contexts.
  }
}

export function clearSavedWebCode(): void {
  removeStorage(KEY_SAVED_CODE);
  removeStorage(KEY_EXPIRES_AT_MS);
  removeStorage(KEY_LAST_VERIFIED_MS);
  removeStorage(KEY_CACHE_SEAL);
}

/** Logs out the user's saved Web activation session without triggering any ban or strike. */
export function logoutWebActivationSession(): void {
  clearSavedWebCode();
}

/**
 * Returns the cached persistent session synchronously on page load so logged-in
 * users do not see a login/checking flash on refresh. Background startup verification
 * still enforces bans, expiry, and Admin revocations in real time.
 */
export function getInitialWebActivationState(): ActivationAccessState {
  if (isWebLocallyLocked()) return { status: 'checking' };
  const cachedCode = savedWebCode();
  if (!isValidActivationCodeFormat(cachedCode)) return { status: 'checking' };
  const lastVerifiedMs = Number(readStorage(KEY_LAST_VERIFIED_MS)) || 0;
  const cachedExpiryMs = Number(readStorage(KEY_EXPIRES_AT_MS)) || 0;
  const storedSeal = readStorage(KEY_CACHE_SEAL);
  const nowMs = Date.now();
  if (storedSeal && lastVerifiedMs > 0 && nowMs >= lastVerifiedMs && !isCodeExpired(cachedExpiryMs, nowMs)) {
    return {
      status: 'allowed',
      reason: 'PERSISTENT_SESSION',
      code: cachedCode,
      expiresAtMs: cachedExpiryMs,
    };
  }
  return { status: 'checking' };
}

export function wrongWebAttemptsCount(): number {
  const n = Number(readStorage(KEY_WRONG_ATTEMPTS));
  return Number.isFinite(n) && n >= 0 ? Math.floor(n) : 0;
}

export function isWebLocallyLocked(): boolean {
  return readStorage(KEY_PERM_LOCKED) === '1';
}

export function clearWebLocalLock(): void {
  removeStorage(KEY_PERM_LOCKED);
  removeStorage(KEY_WRONG_ATTEMPTS);
  removeStorage(KEY_PERM_LOCK_REASON);
}

function timestampToMs(val: unknown): number {
  if (!val) return 0;
  if (typeof val === 'number' && Number.isFinite(val)) return val;
  const ts = val as Partial<Timestamp>;
  if (typeof ts.toMillis === 'function') {
    try {
      return ts.toMillis();
    } catch {
      return 0;
    }
  }
  return 0;
}

function parseActivationRecord(snap: DocumentSnapshot): ActivationCodeRecord {
  const d = (snap.data() || {}) as Record<string, unknown>;
  const deviceHashes = Array.isArray(d.deviceHashes)
    ? d.deviceHashes.filter((x): x is string => typeof x === 'string')
    : [];
  const deviceSummaries = Array.isArray(d.deviceSummaries)
    ? d.deviceSummaries.filter((x): x is string => typeof x === 'string')
    : [];
  const rawPlatforms = Array.isArray(d.allowedPlatforms) ? d.allowedPlatforms : [];
  const allowedPlatforms =
    rawPlatforms.length === 0
      ? (['apk', 'web'] as ActivationPlatform[])
      : normalizeAllowedPlatforms(rawPlatforms);
  return {
    code: typeof d.code === 'string' && d.code.trim() ? d.code.trim() : snap.id,
    label: typeof d.label === 'string' ? d.label : '',
    active: d.active !== false,
    maxDevices: Math.max(1, Math.min(100, Number(d.maxDevices) || 1)),
    usedDeviceCount: Math.max(0, Number(d.usedDeviceCount) || deviceHashes.length),
    deviceHashes,
    deviceSummaries,
    allowedPlatforms,
    lastPlatform: typeof d.lastPlatform === 'string' ? d.lastPlatform : '',
    durationDays: Math.max(1, Math.min(3650, Number(d.durationDays) || 30)),
    expiresAtMs: Number(d.expiresAtMs) || 0,
    lastDeviceInfo: typeof d.lastDeviceInfo === 'string' ? d.lastDeviceInfo : '',
    lastIpHash: typeof d.lastIpHash === 'string' ? d.lastIpHash : '',
    lastNickname: typeof d.lastNickname === 'string' ? d.lastNickname : '',
    createdByUid: typeof d.createdByUid === 'string' ? d.createdByUid : '',
    createdAtMs: timestampToMs(d.createdAt),
    updatedAtMs: timestampToMs(d.updatedAt),
  };
}

async function checkAdminUnblockedFlag(
  deviceId: string,
  deviceFingerprint: string,
  ipAddress: string,
): Promise<boolean> {
  try {
    const db = getFirebaseDbInstance();
    const devTargets = Array.from(new Set([deviceId, deviceFingerprint].filter(Boolean)));
    for (const candidate of devTargets) {
      const key = await computeBanKey('DEVICE', candidate);
      const snap = await getDoc(doc(db, COLLECTION_BAN_LIST, key));
      if (snap.exists() && snap.data()?.active === false) return true;
    }
    if (ipAddress && ipAddress !== 'unknown') {
      const ipKey = await computeBanKey('IP', ipAddress);
      const snap = await getDoc(doc(db, COLLECTION_BAN_LIST, ipKey));
      if (snap.exists() && snap.data()?.active === false) return true;
    }
  } catch {
    // Ignore transient network errors.
  }
  return false;
}

export async function reportWebTamperAlert(params: {
  reason: string;
  detail?: string;
  apiBase: string;
  appVersion?: string;
}): Promise<void> {
  try {
    const db = getFirebaseDbInstance();
    const deviceId = getOrCreateWebDeviceId();
    const [ipAddress, deviceFingerprint] = await Promise.all([
      fetchWebClientIp(params.apiBase, false),
      getWebDeviceFingerprint(),
    ]);
    const safeIp = (ipAddress || 'unknown').slice(0, 64);
    const [deviceHash, ipHash] = await Promise.all([
      sha256Hex(deviceFingerprint || deviceId),
      sha256Hex(safeIp),
    ]);
    const alertId = `web_tamper_${Date.now()}_${deviceHash.slice(0, 8)}`;
    await setDoc(doc(db, COLLECTION_TAMPER_ALERTS, alertId), {
      deviceId: deviceId.slice(0, 128),
      deviceHash,
      ipAddress: safeIp,
      ipHash,
      reason: String(params.reason || 'TAMPER_DETECTED').trim().slice(0, 240),
      detail: String(params.detail || '').trim().slice(0, 400),
      deviceInfo: getWebDeviceInfo().slice(0, 200),
      platform: 'web',
      appVersion: String(params.appVersion || '2.6.0').slice(0, 32),
      reportedAt: serverTimestamp(),
    });
  } catch {
    // Best-effort telemetry.
  }
}

async function writeWebAutoStrikeBans(params: {
  deviceId: string;
  ipAddress: string;
  reason: string;
  deviceInfo: string;
}): Promise<void> {
  const db = getFirebaseDbInstance();
  const safeReason = params.reason.startsWith('Permanent block after ')
    ? params.reason.slice(0, 240)
    : `Permanent block after 2 wrong activation codes (${params.reason}).`.slice(0, 240);

  if (params.deviceId && params.deviceId.toLowerCase() !== 'unknown') {
    const devKey = await computeBanKey('DEVICE', params.deviceId);
    await setDoc(doc(db, COLLECTION_BAN_LIST, devKey), {
      banType: 'DEVICE',
      targetValue: params.deviceId.slice(0, 128),
      active: true,
      reason: safeReason,
      deviceInfo: params.deviceInfo.slice(0, 200),
      bannedByUid: 'AUTO_2_STRIKE',
      createdAt: serverTimestamp(),
    }).catch(() => undefined);
  }
  if (params.ipAddress && params.ipAddress.toLowerCase() !== 'unknown') {
    const ipKey = await computeBanKey('IP', params.ipAddress);
    await setDoc(doc(db, COLLECTION_BAN_LIST, ipKey), {
      banType: 'IP',
      targetValue: params.ipAddress.slice(0, 128),
      active: true,
      reason: safeReason,
      deviceInfo: params.deviceInfo.slice(0, 200),
      bannedByUid: 'AUTO_2_STRIKE',
      createdAt: serverTimestamp(),
    }).catch(() => undefined);
  }
}

async function recordWebWrongAttempt(params: {
  reason: string;
  nickname: string;
  apiBase: string;
  deviceId: string;
  ipAddress: string;
  deviceInfo: string;
}): Promise<{ attempts: number; locked: boolean; lockReason: string }> {
  const nextCount = wrongWebAttemptsCount() + 1;
  const locked = nextCount >= MAX_WRONG_ACTIVATION_ATTEMPTS;
  const lockReason = `Permanent block after ${nextCount} wrong activation codes (${params.reason}).`;
  writeStorage(KEY_WRONG_ATTEMPTS, String(nextCount));
  if (locked) {
    writeStorage(KEY_PERM_LOCKED, '1');
    writeStorage(KEY_PERM_LOCK_REASON, lockReason);
  }
  await reportWebTamperAlert({
    reason: locked ? 'ACTIVATION_LOCKED_2_STRIKES' : 'ACTIVATION_WRONG_ATTEMPT_1',
    detail: `Nickname=${params.nickname || 'User'} | Attempt=${nextCount}/${MAX_WRONG_ACTIVATION_ATTEMPTS} | Reason=${params.reason} | At=${new Date().toLocaleString()}`,
    apiBase: params.apiBase,
  });
  if (locked) {
    await writeWebAutoStrikeBans({
      deviceId: params.deviceId,
      ipAddress: params.ipAddress,
      reason: lockReason,
      deviceInfo: params.deviceInfo,
    });
  }
  return { attempts: nextCount, locked, lockReason };
}

export async function checkWebStartupAccess(apiBase: string): Promise<ActivationAccessState> {
  const deviceId = getOrCreateWebDeviceId();
  const [banStatus, deviceFingerprint] = await Promise.all([
    checkCurrentWebClientBan(apiBase, true),
    getWebDeviceFingerprint(),
  ]);

  if (banStatus.isBanned) {
    clearSavedWebCode();
    return { status: 'blocked', ban: banStatus };
  }

  if (isWebLocallyLocked()) {
    const unblocked = await checkAdminUnblockedFlag(
      deviceId,
      deviceFingerprint,
      banStatus.ipAddress,
    );
    if (unblocked) {
      clearWebLocalLock();
    }
  }

  // Verified Master Admin bypasses activation gate to manage codes, platforms, & bans.
  const isAdminVerified = await verifyCurrentSessionWithFirebase().catch(() => false);
  if (isAdminVerified) {
    return { status: 'allowed', reason: 'ADMIN_VERIFIED', code: '', expiresAtMs: 0 };
  }

  if (isWebLocallyLocked()) {
    clearSavedWebCode();
    return {
      status: 'blocked',
      ban: {
        isBanned: true,
        banKey: '',
        banType: 'DEVICE',
        targetValue: deviceId,
        reason:
          readStorage(KEY_PERM_LOCK_REASON) ||
          'Permanently blocked after 2 wrong activation codes. Contact Admin to unblock.',
        ipAddress: banStatus.ipAddress,
        deviceId,
      },
    };
  }

  const cachedCode = savedWebCode();
  if (!cachedCode) {
    return {
      status: 'requires_activation',
      errorMessage: '',
      deviceId,
      ipAddress: banStatus.ipAddress,
      attemptsUsed: wrongWebAttemptsCount(),
      maxAttempts: MAX_WRONG_ACTIVATION_ATTEMPTS,
    };
  }

  const deviceHash = await sha256Hex(deviceFingerprint || deviceId);
  const nowMs = Date.now();
  try {
    const db = getFirebaseDbInstance();
    const snap = await getDoc(doc(db, COLLECTION_CODES, cachedCode));
    if (!snap.exists()) {
      clearSavedWebCode();
      return {
        status: 'requires_activation',
        errorMessage: 'Activation code is no longer valid. Enter a valid code.',
        deviceId,
        ipAddress: banStatus.ipAddress,
        attemptsUsed: wrongWebAttemptsCount(),
        maxAttempts: MAX_WRONG_ACTIVATION_ATTEMPTS,
      };
    }
    const rec = parseActivationRecord(snap);
    if (!rec.active) {
      clearSavedWebCode();
      return {
        status: 'requires_activation',
        errorMessage: 'This activation code has been disabled by Admin.',
        deviceId,
        ipAddress: banStatus.ipAddress,
        attemptsUsed: wrongWebAttemptsCount(),
        maxAttempts: MAX_WRONG_ACTIVATION_ATTEMPTS,
      };
    }
    if (isCodeExpired(rec.expiresAtMs, nowMs)) {
      clearSavedWebCode();
      return {
        status: 'requires_activation',
        errorMessage: 'This activation code has expired. Request a new code.',
        deviceId,
        ipAddress: banStatus.ipAddress,
        attemptsUsed: wrongWebAttemptsCount(),
        maxAttempts: MAX_WRONG_ACTIVATION_ATTEMPTS,
      };
    }
    if (!isPlatformAllowed(rec.allowedPlatforms, 'web')) {
      clearSavedWebCode();
      return {
        status: 'requires_activation',
        errorMessage: 'This activation code is not enabled for Web access.',
        deviceId,
        ipAddress: banStatus.ipAddress,
        attemptsUsed: wrongWebAttemptsCount(),
        maxAttempts: MAX_WRONG_ACTIVATION_ATTEMPTS,
      };
    }
    if (!rec.deviceHashes.includes(deviceHash)) {
      clearSavedWebCode();
      return {
        status: 'requires_activation',
        errorMessage: 'This browser/device was removed from the activation code.',
        deviceId,
        ipAddress: banStatus.ipAddress,
        attemptsUsed: wrongWebAttemptsCount(),
        maxAttempts: MAX_WRONG_ACTIVATION_ATTEMPTS,
      };
    }
    await saveVerifiedWebCode(rec.code, rec.expiresAtMs);
    return {
      status: 'allowed',
      reason: 'CODE_VERIFIED',
      code: rec.code,
      expiresAtMs: rec.expiresAtMs,
    };
  } catch {
    const lastVerifiedMs = Number(readStorage(KEY_LAST_VERIFIED_MS)) || 0;
    const cachedExpiryMs = Number(readStorage(KEY_EXPIRES_AT_MS)) || 0;
    const storedSeal = readStorage(KEY_CACHE_SEAL);
    const expectedSeal = await computeWebCacheSeal(cachedCode, cachedExpiryMs, lastVerifiedMs).catch(() => '');
    const sealValid = Boolean(storedSeal && expectedSeal && storedSeal === expectedSeal);
    const clockValid = lastVerifiedMs > 0 && nowMs >= lastVerifiedMs;
    if (sealValid && clockValid && !isCodeExpired(cachedExpiryMs, nowMs)) {
      return {
        status: 'allowed',
        reason: 'PERSISTENT_SESSION',
        code: cachedCode,
        expiresAtMs: cachedExpiryMs,
      };
    }
    return {
      status: 'requires_activation',
      errorMessage: 'Could not verify activation code. Check internet and retry.',
      deviceId,
      ipAddress: banStatus.ipAddress,
      attemptsUsed: wrongWebAttemptsCount(),
      maxAttempts: MAX_WRONG_ACTIVATION_ATTEMPTS,
    };
  }
}

export async function redeemWebActivationCode(params: {
  rawCode: string;
  nickname: string;
  apiBase: string;
}): Promise<{ ok: true; state: Extract<ActivationAccessState, { status: 'allowed' }> } | { ok: false; error: string; blocked: boolean; attemptsUsed: number; ban?: WebClientBanStatus }> {
  const code = normalizeActivationCode(params.rawCode);
  const cleanNick = String(params.nickname || '').trim().slice(0, 60);
  if (!cleanNick) {
    return {
      ok: false,
      error: 'Enter your nickname before activating.',
      blocked: false,
      attemptsUsed: wrongWebAttemptsCount(),
    };
  }
  if (!isValidActivationCodeFormat(code)) {
    return {
      ok: false,
      error: 'Enter a valid activation code (e.g. TA4-XXXX-XXXX).',
      blocked: false,
      attemptsUsed: wrongWebAttemptsCount(),
    };
  }

  saveWebNickname(cleanNick);
  const deviceId = getOrCreateWebDeviceId();
  const deviceInfo = getWebDeviceInfo().slice(0, 200);
  const [banStatus, deviceFingerprint] = await Promise.all([
    checkCurrentWebClientBan(params.apiBase, true),
    getWebDeviceFingerprint(),
  ]);
  if (banStatus.isBanned) {
    return {
      ok: false,
      error: banStatus.reason || 'This device or IP address is permanently restricted by Admin.',
      blocked: true,
      attemptsUsed: MAX_WRONG_ACTIVATION_ATTEMPTS,
      ban: banStatus,
    };
  }
  if (isWebLocallyLocked()) {
    return {
      ok: false,
      error:
        readStorage(KEY_PERM_LOCK_REASON) ||
        'Permanently blocked after 2 wrong activation codes. Contact Admin to unblock.',
      blocked: true,
      attemptsUsed: MAX_WRONG_ACTIVATION_ATTEMPTS,
    };
  }

  const ipAddress = banStatus.ipAddress || 'unknown';
  const [deviceHash, ipHash] = await Promise.all([
    sha256Hex(deviceFingerprint || deviceId),
    sha256Hex(ipAddress),
  ]);
  const nowMs = Date.now();
  const dateLabel = new Date(nowMs).toLocaleDateString(undefined, { day: '2-digit', month: 'short' });
  const summary = `${cleanNick} | ${deviceInfo} | web | ${dateLabel}`.slice(0, 180);

  type TxResult =
    | { kind: 'ok'; expiresAtMs: number }
    | { kind: 'platform_denied'; message: string }
    | { kind: 'strike'; reason: string; message: string };

  let txResult: TxResult;
  try {
    const db = getFirebaseDbInstance();
    txResult = await runTransaction(db, async (txn) => {
      const ref = doc(db, COLLECTION_CODES, code);
      const snap = await txn.get(ref);
      if (!snap.exists()) {
        return { kind: 'strike', reason: 'INVALID_CODE', message: 'Activation code not found.' };
      }
      const rec = parseActivationRecord(snap);
      if (!rec.active) {
        return {
          kind: 'strike',
          reason: 'CODE_DISABLED',
          message: 'This activation code has been disabled by Admin.',
        };
      }
      if (isCodeExpired(rec.expiresAtMs, nowMs)) {
        return {
          kind: 'strike',
          reason: 'CODE_EXPIRED',
          message: 'This activation code has expired.',
        };
      }
      if (!isPlatformAllowed(rec.allowedPlatforms, 'web')) {
        return {
          kind: 'platform_denied',
          message: 'This activation code is not enabled for Web access. Ask Admin to enable Web.',
        };
      }
      const alreadyBound = rec.deviceHashes.includes(deviceHash);
      if (!alreadyBound && rec.deviceHashes.length >= rec.maxDevices) {
        return {
          kind: 'strike',
          reason: 'DEVICE_LIMIT_REACHED',
          message: `Maximum device limit (${rec.maxDevices}) reached for this activation code.`,
        };
      }
      const nextHashes = alreadyBound ? rec.deviceHashes : [...rec.deviceHashes, deviceHash];
      const nextSummaries = alreadyBound ? rec.deviceSummaries : [...rec.deviceSummaries, summary];
      const nextExpiry = computeExpiresAtMs(rec.expiresAtMs, rec.durationDays, nowMs);
      txn.update(ref, {
        deviceHashes: nextHashes,
        deviceSummaries: nextSummaries,
        usedDeviceCount: nextHashes.length,
        expiresAtMs: nextExpiry,
        lastDeviceInfo: deviceInfo,
        lastIpHash: ipHash,
        lastNickname: cleanNick,
        lastPlatform: 'web',
        updatedAt: serverTimestamp(),
      });
      return { kind: 'ok', expiresAtMs: nextExpiry };
    });
  } catch (err) {
    return {
      ok: false,
      error:
        err instanceof Error
          ? err.message
          : 'Could not verify activation code. Check internet and retry.',
      blocked: false,
      attemptsUsed: wrongWebAttemptsCount(),
    };
  }

  if (txResult.kind === 'ok') {
    clearWebLocalLock();
    await saveVerifiedWebCode(code, txResult.expiresAtMs);
    return {
      ok: true,
      state: {
        status: 'allowed',
        reason: 'CODE_VERIFIED',
        code,
        expiresAtMs: txResult.expiresAtMs,
      },
    };
  }

  if (txResult.kind === 'platform_denied') {
    await reportWebTamperAlert({
      reason: 'PLATFORM_NOT_ALLOWED',
      detail: `Nickname=${cleanNick} | Code=${code} | Platform=web | Denied by allowedPlatforms`,
      apiBase: params.apiBase,
    });
    return {
      ok: false,
      error: txResult.message,
      blocked: false,
      attemptsUsed: wrongWebAttemptsCount(),
    };
  }

  const strike = await recordWebWrongAttempt({
    reason: txResult.reason,
    nickname: cleanNick,
    apiBase: params.apiBase,
    deviceId,
    ipAddress,
    deviceInfo,
  });
  if (strike.locked) {
    return {
      ok: false,
      error: `Maximum failed attempts (${MAX_WRONG_ACTIVATION_ATTEMPTS}) reached. Permanently blocked.`,
      blocked: true,
      attemptsUsed: strike.attempts,
      ban: {
        isBanned: true,
        banKey: '',
        banType: 'DEVICE',
        targetValue: deviceId,
        reason: strike.lockReason,
        ipAddress,
        deviceId,
      },
    };
  }
  const left = Math.max(0, MAX_WRONG_ACTIVATION_ATTEMPTS - strike.attempts);
  return {
    ok: false,
    error: `${txResult.message} ${left} attempt(s) remaining before permanent block.`,
    blocked: false,
    attemptsUsed: strike.attempts,
  };
}

export function observeWebActiveCodeStatus(
  codeId: string,
  onRevoked: (nextState: ActivationAccessState) => void,
): Unsubscribe {
  const cleanCode = normalizeActivationCode(codeId);
  if (!cleanCode) return () => undefined;
  let active = true;
  let innerUnsub: Unsubscribe | null = null;
  const deviceId = getOrCreateWebDeviceId();

  void (async () => {
    try {
      const fp = await getWebDeviceFingerprint();
      const deviceHash = await sha256Hex(fp || deviceId);
      if (!active) return;
      const db = getFirebaseDbInstance();
      innerUnsub = onSnapshot(
        doc(db, COLLECTION_CODES, cleanCode),
        (snap) => {
          if (!active) return;
          if (!snap.exists()) {
            clearSavedWebCode();
            onRevoked({
              status: 'requires_activation',
              errorMessage: 'Activation code was removed by Admin.',
              deviceId,
              ipAddress: 'unknown',
              attemptsUsed: wrongWebAttemptsCount(),
              maxAttempts: MAX_WRONG_ACTIVATION_ATTEMPTS,
            });
            return;
          }
          const rec = parseActivationRecord(snap);
          const nowMs = Date.now();
          if (!rec.active) {
            clearSavedWebCode();
            onRevoked({
              status: 'requires_activation',
              errorMessage: 'This activation code has been disabled by Admin.',
              deviceId,
              ipAddress: 'unknown',
              attemptsUsed: wrongWebAttemptsCount(),
              maxAttempts: MAX_WRONG_ACTIVATION_ATTEMPTS,
            });
          } else if (isCodeExpired(rec.expiresAtMs, nowMs)) {
            clearSavedWebCode();
            onRevoked({
              status: 'requires_activation',
              errorMessage: 'This activation code has expired.',
              deviceId,
              ipAddress: 'unknown',
              attemptsUsed: wrongWebAttemptsCount(),
              maxAttempts: MAX_WRONG_ACTIVATION_ATTEMPTS,
            });
          } else if (!isPlatformAllowed(rec.allowedPlatforms, 'web')) {
            clearSavedWebCode();
            onRevoked({
              status: 'requires_activation',
              errorMessage: 'Web access was disabled for this activation code by Admin.',
              deviceId,
              ipAddress: 'unknown',
              attemptsUsed: wrongWebAttemptsCount(),
              maxAttempts: MAX_WRONG_ACTIVATION_ATTEMPTS,
            });
          } else if (!rec.deviceHashes.includes(deviceHash)) {
            clearSavedWebCode();
            onRevoked({
              status: 'requires_activation',
              errorMessage: 'This browser/device was removed from the activation code by Admin.',
              deviceId,
              ipAddress: 'unknown',
              attemptsUsed: wrongWebAttemptsCount(),
              maxAttempts: MAX_WRONG_ACTIVATION_ATTEMPTS,
            });
          }
        },
        () => undefined,
      );
    } catch {
      // Ignore listener setup error.
    }
  })();

  return () => {
    active = false;
    innerUnsub?.();
  };
}

export function observeWebClientBanLive(
  apiBase: string,
  onBanUpdate: (event: { isBanned: boolean; unblocked?: boolean; ban?: WebClientBanStatus }) => void,
): Unsubscribe {
  let active = true;
  const unsubs: Unsubscribe[] = [];
  const deviceId = getOrCreateWebDeviceId();

  void (async () => {
    try {
      const [ipAddress, fp] = await Promise.all([
        fetchWebClientIp(apiBase, false),
        getWebDeviceFingerprint(),
      ]);
      if (!active) return;
      const db = getFirebaseDbInstance();
      const targets: Array<{ banType: 'DEVICE' | 'IP'; value: string }> = [
        { banType: 'DEVICE', value: deviceId },
      ];
      if (fp && fp !== deviceId) targets.push({ banType: 'DEVICE', value: fp });
      if (ipAddress && ipAddress !== 'unknown') targets.push({ banType: 'IP', value: ipAddress });

      for (const target of targets) {
        const key = await computeBanKey(target.banType, target.value);
        if (!active) return;
        const unsub = onSnapshot(
          doc(db, COLLECTION_BAN_LIST, key),
          (snap) => {
            if (!active || !snap.exists()) return;
            const d = snap.data() || {};
            if (d.active === true) {
              clearSavedWebCode();
              onBanUpdate({
                isBanned: true,
                ban: {
                  isBanned: true,
                  banKey: key,
                  banType: target.banType,
                  targetValue: String(d.targetValue || target.value),
                  reason: String(d.reason || 'Restricted by Admin.'),
                  ipAddress,
                  deviceId,
                },
              });
            } else if (d.active === false) {
              clearWebLocalLock();
              onBanUpdate({ isBanned: false, unblocked: true });
            }
          },
          () => undefined,
        );
        unsubs.push(unsub);
      }
    } catch {
      // Ignore.
    }
  })();

  return () => {
    active = false;
    unsubs.forEach((u) => u());
  };
}

// --- Unified Master Admin Firestore CRUD & Real-Time Listeners ---

export async function createFirestoreActivationCode(params: {
  label: string;
  maxDevices: number;
  durationDays: number;
  customPrefixOrCode?: string;
  allowedPlatforms: ActivationPlatform[];
  startExpiryImmediately?: boolean;
}): Promise<ActivationCodeRecord> {
  const auth = getFirebaseAuthInstance();
  const db = getFirebaseDbInstance();
  const user = auth.currentUser;
  if (!user) throw new Error('Master Admin Google Sign-In required.');

  const safeLabel = String(params.label || '').trim().slice(0, 120) || 'Customer License';
  const safeMax = Math.max(1, Math.min(100, Math.round(params.maxDevices || 1)));
  const safeDays = Math.max(1, Math.min(3650, Math.round(params.durationDays || 30)));
  const safePlatforms = normalizeAllowedPlatforms(params.allowedPlatforms);
  const normalizedCustom = normalizeActivationCode(params.customPrefixOrCode || '');
  const code = isValidActivationCodeFormat(normalizedCustom)
    ? normalizedCustom
    : generateActivationCode(params.customPrefixOrCode || 'TA4');

  const nowMs = Date.now();
  const expiresAtMs = params.startExpiryImmediately
    ? computeExpiresAtMs(0, safeDays, nowMs)
    : 0;

  await setDoc(doc(db, COLLECTION_CODES, code), {
    code,
    label: safeLabel,
    active: true,
    maxDevices: safeMax,
    usedDeviceCount: 0,
    deviceHashes: [],
    deviceSummaries: [],
    allowedPlatforms: safePlatforms,
    durationDays: safeDays,
    expiresAtMs,
    lastDeviceInfo: '',
    lastIpHash: '',
    lastNickname: '',
    createdByUid: user.uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  return {
    code,
    label: safeLabel,
    active: true,
    maxDevices: safeMax,
    usedDeviceCount: 0,
    deviceHashes: [],
    deviceSummaries: [],
    allowedPlatforms: safePlatforms,
    lastPlatform: '',
    durationDays: safeDays,
    expiresAtMs,
    lastDeviceInfo: '',
    lastIpHash: '',
    lastNickname: '',
    createdByUid: user.uid,
    createdAtMs: nowMs,
    updatedAtMs: nowMs,
  };
}

export async function updateFirestoreActivationCodeActive(
  codeId: string,
  active: boolean,
): Promise<void> {
  const db = getFirebaseDbInstance();
  await updateDoc(doc(db, COLLECTION_CODES, codeId), {
    active,
    updatedAt: serverTimestamp(),
  });
}

export async function updateFirestoreActivationCodePlatforms(
  codeId: string,
  platforms: ActivationPlatform[],
): Promise<void> {
  const db = getFirebaseDbInstance();
  const safePlatforms = normalizeAllowedPlatforms(platforms);
  await updateDoc(doc(db, COLLECTION_CODES, codeId), {
    allowedPlatforms: safePlatforms,
    updatedAt: serverTimestamp(),
  });
}

export async function extendFirestoreActivationCodeExpiry(
  codeId: string,
  addDays: number,
): Promise<number> {
  const safeAdd = Math.max(1, Math.min(365, Math.round(addDays || 30)));
  const db = getFirebaseDbInstance();
  return runTransaction(db, async (txn) => {
    const ref = doc(db, COLLECTION_CODES, codeId);
    const snap = await txn.get(ref);
    if (!snap.exists()) throw new Error('Activation code not found.');
    const rec = parseActivationRecord(snap);
    const nowMs = Date.now();
    const nextExpiry =
      rec.expiresAtMs > 0
        ? Math.max(nowMs, rec.expiresAtMs) + safeAdd * 86_400_000
        : 0;
    const nextDays = Math.max(1, Math.min(3650, rec.durationDays + safeAdd));
    txn.update(ref, {
      durationDays: nextDays,
      expiresAtMs: nextExpiry,
      updatedAt: serverTimestamp(),
    });
    return nextExpiry;
  });
}

export async function updateFirestoreActivationCodeMaxDevices(
  codeId: string,
  requestedMax: number,
): Promise<number> {
  const db = getFirebaseDbInstance();
  return runTransaction(db, async (txn) => {
    const ref = doc(db, COLLECTION_CODES, codeId);
    const snap = await txn.get(ref);
    if (!snap.exists()) throw new Error('Activation code not found.');
    const rec = parseActivationRecord(snap);
    const minAllowed = Math.max(1, rec.deviceHashes.length);
    const nextMax = Math.max(minAllowed, Math.min(100, Math.round(requestedMax || minAllowed)));
    txn.update(ref, {
      maxDevices: nextMax,
      updatedAt: serverTimestamp(),
    });
    return nextMax;
  });
}

export async function resetFirestoreActivationCodeTimer(codeId: string): Promise<void> {
  const db = getFirebaseDbInstance();
  await updateDoc(doc(db, COLLECTION_CODES, codeId), {
    expiresAtMs: 0,
    updatedAt: serverTimestamp(),
  });
}

export async function disableExpiredFirestoreActivationCodes(
  codes: ActivationCodeRecord[],
): Promise<number> {
  const nowMs = Date.now();
  const targets = codes.filter((c) => c.active && isCodeExpired(c.expiresAtMs, nowMs));
  if (targets.length === 0) return 0;
  const db = getFirebaseDbInstance();
  await Promise.all(
    targets.map((c) =>
      updateDoc(doc(db, COLLECTION_CODES, c.code), {
        active: false,
        updatedAt: serverTimestamp(),
      }),
    ),
  );
  return targets.length;
}

export async function measureFirestoreLatencyMs(): Promise<number | null> {
  try {
    const db = getFirebaseDbInstance();
    const t0 = performance.now();
    await getDoc(doc(db, 'appController', 'config'));
    return Math.max(1, Math.round(performance.now() - t0));
  } catch {
    return null;
  }
}

export async function revokeDeviceFromFirestoreCode(
  codeId: string,
  deviceHash: string,
): Promise<void> {
  const db = getFirebaseDbInstance();
  await runTransaction(db, async (txn) => {
    const ref = doc(db, COLLECTION_CODES, codeId);
    const snap = await txn.get(ref);
    if (!snap.exists()) return;
    const rec = parseActivationRecord(snap);
    const idx = rec.deviceHashes.indexOf(deviceHash);
    if (idx < 0) return;
    const nextHashes = rec.deviceHashes.filter((_, i) => i !== idx);
    const nextSummaries = rec.deviceSummaries.filter((_, i) => i !== idx);
    txn.update(ref, {
      deviceHashes: nextHashes,
      deviceSummaries: nextSummaries,
      usedDeviceCount: nextHashes.length,
      updatedAt: serverTimestamp(),
    });
  });
}

export async function deleteFirestoreActivationCode(codeId: string): Promise<void> {
  const db = getFirebaseDbInstance();
  await deleteDoc(doc(db, COLLECTION_CODES, codeId));
}

export async function deleteFirestoreTamperAlert(alertId: string): Promise<void> {
  const db = getFirebaseDbInstance();
  await deleteDoc(doc(db, COLLECTION_TAMPER_ALERTS, alertId));
}

export function subscribeActivationCodes(
  onData: (rows: ActivationCodeRecord[]) => void,
  onError?: (err: Error) => void,
  maxItems = 80,
): Unsubscribe {
  const db = getFirebaseDbInstance();
  const q = query(
    collection(db, COLLECTION_CODES),
    orderBy('createdAt', 'desc'),
    limit(maxItems),
  );
  return onSnapshot(
    q,
    (snap) => onData(snap.docs.map(parseActivationRecord)),
    (err) => onError?.(err),
  );
}

export function subscribeTamperAlerts(
  onData: (rows: TamperAlertRecord[]) => void,
  onError?: (err: Error) => void,
  maxItems = 80,
): Unsubscribe {
  const db = getFirebaseDbInstance();
  const q = query(
    collection(db, COLLECTION_TAMPER_ALERTS),
    orderBy('reportedAt', 'desc'),
    limit(maxItems),
  );
  return onSnapshot(
    q,
    (snap) => {
      const list: TamperAlertRecord[] = snap.docs.map((d) => {
        const data = d.data() || {};
        return {
          alertId: d.id,
          deviceId: String(data.deviceId || ''),
          deviceHash: String(data.deviceHash || ''),
          ipAddress: String(data.ipAddress || ''),
          ipHash: String(data.ipHash || ''),
          reason: String(data.reason || ''),
          detail: String(data.detail || ''),
          deviceInfo: String(data.deviceInfo || ''),
          platform: data.platform === 'web' ? 'web' : 'android',
          appVersion: String(data.appVersion || ''),
          reportedAtMs: timestampToMs(data.reportedAt),
        };
      });
      onData(list);
    },
    (err) => onError?.(err),
  );
}

export function subscribeBannedClients(
  onData: (rows: BannedClientRecord[]) => void,
  onError?: (err: Error) => void,
  maxItems = 100,
): Unsubscribe {
  const db = getFirebaseDbInstance();
  const q = query(
    collection(db, COLLECTION_BAN_LIST),
    orderBy('createdAt', 'desc'),
    limit(maxItems),
  );
  return onSnapshot(
    q,
    (snap) => {
      const list: BannedClientRecord[] = [];
      for (const d of snap.docs) {
        const data = d.data() || {};
        if (data.active === false) continue;
        list.push({
          banKey: d.id,
          banType: data.banType === 'DEVICE' ? 'DEVICE' : 'IP',
          targetValue: String(data.targetValue || ''),
          active: true,
          reason: String(data.reason || ''),
          email: String(data.email || ''),
          deviceInfo: String(data.deviceInfo || ''),
          bannedByUid: String(data.bannedByUid || ''),
          createdAtMs: timestampToMs(data.createdAt),
        });
      }
      onData(list);
    },
    (err) => onError?.(err),
  );
}
