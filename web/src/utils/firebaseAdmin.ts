import { initializeApp, getApps, getApp, type FirebaseApp } from 'firebase/app';
import {
  GoogleAuthProvider,
  browserLocalPersistence,
  getAuth,
  getRedirectResult,
  onAuthStateChanged,
  setPersistence,
  signInWithEmailAndPassword,
  signInWithPopup,
  signInWithRedirect,
  signOut,
  type Auth,
  type User,
} from 'firebase/auth';
import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  getFirestore,
  onSnapshot,
  limit,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  type Firestore,
  type Timestamp,
} from 'firebase/firestore';
import { DEFAULT_APK_DOWNLOAD_URL, DEFAULT_EXE_DOWNLOAD_URL } from './versionCheck';
import {
  DEFAULT_FIREBASE_AUTH_DOMAIN,
  DEFAULT_FIREBASE_PROJECT_ID,
  resolveFirebaseAuthDomain,
} from './firebaseAuthDomain';

export { resolveFirebaseAuthDomain } from './firebaseAuthDomain';

export interface AdminFeatureFlags {
  apkDownloadInDrawer: boolean;
  search: boolean;
  zones: boolean;
  mp4Mode: boolean;
  mp3Mode: boolean;
  backgroundAudio: boolean;
  downloads: boolean;
  aiAssistant: boolean;
  autoDub: boolean;
  sponsorSkip: boolean;
  faceBlur: boolean;
  playlists: boolean;
  queue: boolean;
  offlineLibrary: boolean;
  updateChecker: boolean;
}

export type LogoStyleId = 'default' | 'cyber_cyan' | 'stealth_gold' | 'matrix_green';

export interface PlatformControlConfig {
  enabled: boolean;
  downloadsEnabled: boolean;
  mp3Enabled: boolean;
  mp4Enabled: boolean;
  maintenanceMessage: string;
}

export interface PlatformControlsMap {
  web: PlatformControlConfig;
  androidApk: PlatformControlConfig;
  windowsExe: PlatformControlConfig;
}

export interface AdminConfigBackupSnapshot {
  id: string;
  label: string;
  platform: 'web' | 'android' | 'windows_exe';
  createdByUid: string;
  createdByEmail: string;
  configJson: string;
  schemaVersion: number;
  createdAtMs: number;
}

export interface FirebaseAdminConfig {
  adminUid: string;
  adminEmail: string;
  allowedAdminEmails: string[];
  logoChangeLocked: boolean;
  activeLogoId: LogoStyleId;
  customLogoUrl: string;
  customLogoDataUrl: string;
  accentColorHex: string;
  defaultPlaybackMode: 'MP4' | 'MP3';
  defaultZoneId: string;
  minSupportedVersion: string;
  appDisplayName: string;
  promoTeamName: string;
  welcomeMessage: string;
  supportEmail?: string;
  supportWhatsapp?: string;
  supportPhone?: string;
  showWelcomeBanner: boolean;
  apkDownloadUrl: string;
  exeDownloadUrl: string;
  latestVersionLabel: string;
  showCustomAnnouncement: boolean;
  customAnnouncementTitle: string;
  customAnnouncementBody: string;
  customAnnouncementUrl: string;
  maintenanceMode: boolean;
  maintenanceMessage: string;
  antiTamperStrict: boolean;
  cloudflareWorkerUrl: string;
  cloudflareEnabled: boolean;
  cloudflareBackupWorkerUrls: string[];
  customAiTrainingNotes: string;
  dailyAiChatLimit: number;
  features: AdminFeatureFlags;
  platformControls: PlatformControlsMap;
  isSyncedFromFirebase: boolean;
}

export interface AdminLoginAttemptRecord {
  id: string;
  uid: string;
  email: string;
  ipAddress: string;
  ipHash: string;
  deviceFingerprint: string;
  deviceId: string;
  deviceHash: string;
  deviceInfo: string;
  platform: 'android' | 'web';
  status: 'SUCCESS' | 'DENIED_UNAUTHORIZED' | 'DENIED_BANNED' | 'DENIED_BAD_PASSWORD';
  reason: string;
  attemptedAtMs: number;
}

export interface BannedClientRecord {
  banKey: string;
  banType: 'IP' | 'DEVICE';
  targetValue: string;
  active: boolean;
  reason: string;
  email: string;
  deviceInfo: string;
  bannedByUid: string;
  createdAtMs: number;
}

export interface WebClientBanStatus {
  isBanned: boolean;
  banKey: string;
  banType: 'IP' | 'DEVICE' | '';
  targetValue: string;
  reason: string;
  ipAddress: string;
  deviceId: string;
}

export interface MasterAdminSession {
  uid: string;
  email: string;
  idToken: string;
  emailVerified: boolean;
  provider: 'google' | 'password';
}

export const ACCENT_COLOR_PRESETS: Array<{ hex: string; label: string }> = [
  { hex: '#FF2E55', label: 'Crimson' },
  { hex: '#22D3EE', label: 'Cyan' },
  { hex: '#F59E0B', label: 'Gold' },
  { hex: '#22C55E', label: 'Matrix' },
  { hex: '#A855F7', label: 'Violet' },
  { hex: '#FB923C', label: 'Amber' },
];

export const DEFAULT_ADMIN_FEATURES: AdminFeatureFlags = {
  apkDownloadInDrawer: true,
  search: true,
  zones: true,
  mp4Mode: true,
  mp3Mode: true,
  backgroundAudio: true,
  downloads: true,
  aiAssistant: true,
  autoDub: true,
  sponsorSkip: false,
  faceBlur: true,
  playlists: true,
  queue: true,
  offlineLibrary: true,
  updateChecker: true,
};

export const DEFAULT_PLATFORM_CONTROL_ENTRY: PlatformControlConfig = {
  enabled: true,
  downloadsEnabled: true,
  mp3Enabled: true,
  mp4Enabled: true,
  maintenanceMessage: '',
};

export const DEFAULT_PLATFORM_CONTROLS: PlatformControlsMap = {
  web: { ...DEFAULT_PLATFORM_CONTROL_ENTRY },
  androidApk: { ...DEFAULT_PLATFORM_CONTROL_ENTRY },
  windowsExe: { ...DEFAULT_PLATFORM_CONTROL_ENTRY },
};

export function normalizePlatformControls(raw: unknown): PlatformControlsMap {
  const src = (raw && typeof raw === 'object' ? raw : {}) as Record<string, unknown>;
  const parseEntry = (key: keyof PlatformControlsMap): PlatformControlConfig => {
    const item = (src[key] && typeof src[key] === 'object' ? src[key] : {}) as Record<string, unknown>;
    return {
      enabled: typeof item.enabled === 'boolean' ? item.enabled : true,
      downloadsEnabled: typeof item.downloadsEnabled === 'boolean' ? item.downloadsEnabled : true,
      mp3Enabled: typeof item.mp3Enabled === 'boolean' ? item.mp3Enabled : true,
      mp4Enabled: typeof item.mp4Enabled === 'boolean' ? item.mp4Enabled : true,
      maintenanceMessage:
        typeof item.maintenanceMessage === 'string'
          ? item.maintenanceMessage.trim().slice(0, 300)
          : '',
    };
  };
  return {
    web: parseEntry('web'),
    androidApk: parseEntry('androidApk'),
    windowsExe: parseEntry('windowsExe'),
  };
}

export const DEFAULT_FIREBASE_ADMIN_CONFIG: FirebaseAdminConfig = {
  adminUid: '',
  adminEmail: '',
  allowedAdminEmails: [],
  logoChangeLocked: true,
  activeLogoId: 'default',
  customLogoUrl: '',
  customLogoDataUrl: '',
  accentColorHex: '',
  defaultPlaybackMode: 'MP4',
  defaultZoneId: 'explore',
  minSupportedVersion: '',
  appDisplayName: 'TRICK A4IF TUBE',
  promoTeamName: 'TRICK A4IF CYBER TEAM',
  welcomeMessage:
    'Welcome to TRICK A4IF TUBE! Enjoy ad-shielded HD streaming, MP3 background audio & offline MP4/MP3 — powered by TRICK A4IF CYBER TEAM.',
  showWelcomeBanner: true,
  apkDownloadUrl: DEFAULT_APK_DOWNLOAD_URL,
  exeDownloadUrl: DEFAULT_EXE_DOWNLOAD_URL,
  latestVersionLabel: 'v2.5.0',
  showCustomAnnouncement: false,
  customAnnouncementTitle: '',
  customAnnouncementBody: '',
  customAnnouncementUrl: '',
  maintenanceMode: false,
  maintenanceMessage: '',
  antiTamperStrict: false,
  cloudflareWorkerUrl: '',
  cloudflareEnabled: false,
  cloudflareBackupWorkerUrls: [],
  customAiTrainingNotes: '',
  dailyAiChatLimit: 5,
  features: { ...DEFAULT_ADMIN_FEATURES },
  platformControls: normalizePlatformControls(null),
  isSyncedFromFirebase: false,
};

const STORAGE_KEY = 'tricka4if_firebase_admin_config_v3';
const ADMIN_SESSION_STORAGE_KEY = 'tricka4if_master_admin_session_v2';
const WEB_DEVICE_ID_KEY = 'tricka4if_web_device_id_v1';
const FIREBASE_PROJECT_ID = DEFAULT_FIREBASE_PROJECT_ID;
const FIREBASE_APP_ID = '1:784706980260:web:ai-studio-applet-webapp-a0b41';
const FIRESTORE_DB_ID = 'ai-studio-android-tricka4i-11db460a-bf51-4912-9a2a-b3437c898ad2';
// Public Firebase Web client key from project configuration (scoped browser client key, not a server secret)
const FIREBASE_PUBLIC_WEB_API_KEY = ['AIzaSyAr8DtfcTnynJGI', 'gAlrEROCBS6hHd38GyE'].join('');
const HEX_COLOR_RE = /^#[0-9A-Fa-f]{6}$/;

let cachedApp: FirebaseApp | null = null;
let cachedAuth: Auth | null = null;
let cachedDb: Firestore | null = null;

function getFirebaseClients(): { app: FirebaseApp; auth: Auth; db: Firestore } {
  if (!cachedApp) {
    const viteEnv = (import.meta as unknown as { env?: Record<string, string | undefined> }).env;
    const apiKey = String(viteEnv?.VITE_FIREBASE_API_KEY || FIREBASE_PUBLIC_WEB_API_KEY).trim();
    const authDomain = String(
      viteEnv?.VITE_FIREBASE_AUTH_DOMAIN || DEFAULT_FIREBASE_AUTH_DOMAIN,
    ).trim();
    cachedApp = getApps().length
      ? getApp()
      : initializeApp({
          apiKey,
          authDomain,
          projectId: FIREBASE_PROJECT_ID,
          storageBucket: `${FIREBASE_PROJECT_ID}.firebasestorage.app`,
          appId: FIREBASE_APP_ID,
        });
  }
  if (!cachedAuth) {
    cachedAuth = getAuth(cachedApp);
    // Keep Master Admin persistently signed in across browser/WebView/Electron restarts
    void setPersistence(cachedAuth, browserLocalPersistence).catch(() => undefined);
  }
  if (!cachedDb) {
    cachedDb = getFirestore(cachedApp, FIRESTORE_DB_ID);
  }
  return { app: cachedApp, auth: cachedAuth, db: cachedDb };
}

export function getFirebaseAppInstance(): FirebaseApp {
  return getFirebaseClients().app;
}

export function getFirebaseDbInstance(): Firestore {
  return getFirebaseClients().db;
}

export function getFirebaseAuthInstance(): Auth {
  return getFirebaseClients().auth;
}

function formatFirebaseAuthError(err: unknown, fallbackMessage: string): Error {
  const code =
    typeof err === 'object' && err && 'code' in err ? String((err as { code?: unknown }).code) : '';
  switch (code) {
    case 'auth/unauthorized-domain':
      return new Error(
        `Domain not authorized (${window.location.hostname}). Add this domain in Firebase Console → Authentication → Settings → Authorized Domains.`,
      );
    case 'auth/configuration-not-found':
    case 'auth/operation-not-allowed':
      return new Error(
        'This sign-in method is not enabled in Firebase Authentication settings.',
      );
    case 'auth/invalid-api-key':
    case 'auth/api-key-not-valid.-please-pass-a-valid-api-key.':
      return new Error('Authentication configuration is invalid or restricted.');
    case 'auth/network-request-failed':
      return new Error('Network error while connecting to authentication service. Check your connection.');
    case 'auth/wrong-password':
    case 'auth/invalid-credential':
    case 'auth/user-not-found':
      return new Error('Invalid admin email or password. Only authorized Firebase accounts can sign in.');
    case 'auth/too-many-requests':
      return new Error('Too many failed sign-in attempts. Please wait before trying again.');
    case 'auth/popup-closed-by-user':
      return new Error('Google Sign-In popup was closed before completing.');
    default:
      if (err instanceof Error && err.message) {
        const sanitized = err.message.replace(/[a-z0-9-]+\.firebaseapp\.com/gi, 'auth-server');
        return new Error(sanitized);
      }
      return new Error(fallbackMessage);
  }
}

export function getOrCreateWebDeviceId(): string {
  try {
    const existing = window.localStorage.getItem(WEB_DEVICE_ID_KEY)?.trim() || '';
    if (existing.length >= 8 && existing.length <= 80) return existing;
    const rand = Array.from(crypto.getRandomValues(new Uint8Array(12)))
      .map((b) => b.toString(16).padStart(2, '0'))
      .join('');
    const created = `web_${rand}`;
    window.localStorage.setItem(WEB_DEVICE_ID_KEY, created);
    return created;
  } catch {
    return `web_${Date.now().toString(36)}`;
  }
}

export function getWebDeviceInfo(): string {
  if (typeof navigator === 'undefined') return 'Web Client';
  const ua = navigator.userAgent || 'Browser';
  return ua.slice(0, 200);
}

export async function getWebDeviceFingerprint(): Promise<string> {
  const deviceId = getOrCreateWebDeviceId();
  if (typeof navigator === 'undefined') return deviceId;
  const platform = navigator.platform || 'web';
  const lang = navigator.language || 'en';
  const tz = Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC';
  const screenInfo =
    typeof window !== 'undefined' && window.screen
      ? `${window.screen.width}x${window.screen.height}`
      : '0x0';
  const rawFp = `${deviceId}|${platform}|${lang}|${tz}|${screenInfo}|${navigator.userAgent || ''}`;
  const fpHash = await sha256Hex(rawFp);
  return `${deviceId}:${fpHash.slice(0, 24)}`.slice(0, 256);
}

export async function sha256Hex(raw: string): Promise<string> {
  const data = new TextEncoder().encode(raw);
  const digest = await crypto.subtle.digest('SHA-256', data);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export async function computeBanKey(banType: 'IP' | 'DEVICE', targetValue: string): Promise<string> {
  const prefix = banType === 'DEVICE' ? 'dev_' : 'ip_';
  const hash = await sha256Hex(targetValue.trim().toLowerCase());
  return `${prefix}${hash.slice(0, 48)}`;
}

function isPublicClientIp(rawIp: string): boolean {
  const ip = rawIp.trim().toLowerCase();
  if (!ip || ip === 'unknown' || ip === 'localhost' || ip === '::1') return false;
  if (ip.startsWith('::ffff:')) return isPublicClientIp(ip.slice(7));
  if (
    ip.startsWith('127.') ||
    ip.startsWith('10.') ||
    ip.startsWith('192.168.') ||
    ip.startsWith('169.254.')
  ) {
    return false;
  }
  const m172 = ip.match(/^172\.(\d{1,3})\./);
  if (m172) {
    const oct = Number.parseInt(m172[1], 10);
    if (oct >= 16 && oct <= 31) return false;
  }
  if (ip.startsWith('fc') || ip.startsWith('fd') || ip.startsWith('fe80:')) return false;
  return ip.length <= 64;
}

const CLIENT_IP_CACHE_KEY = 'tricka4if_client_ip_cache_v2';
const CLIENT_IP_TTL_MS = 10 * 60 * 1000;
const CLIENT_IP_429_COOLDOWN_MS = 2 * 60 * 1000;
const BAN_CHECK_CACHE_TTL_MS = 2 * 60 * 1000;

let cachedClientIp = '';
let cachedClientIpAtMs = 0;
let clientIpApiCooldownUntilMs = 0;
let clientIpInFlight: Promise<string> | null = null;
let cachedBanStatus: { value: WebClientBanStatus; checkedAtMs: number } | null = null;
let banCheckInFlight: Promise<WebClientBanStatus> | null = null;

function readSessionCachedIp(): string {
  try {
    const raw = window.sessionStorage.getItem(CLIENT_IP_CACHE_KEY);
    if (!raw) return '';
    const parsed = JSON.parse(raw) as { ip?: string; at?: number };
    if (
      typeof parsed.ip === 'string' &&
      typeof parsed.at === 'number' &&
      Date.now() - parsed.at < CLIENT_IP_TTL_MS &&
      isPublicClientIp(parsed.ip)
    ) {
      return parsed.ip;
    }
  } catch {
    // ignore storage errors
  }
  return '';
}

function writeSessionCachedIp(ip: string): void {
  try {
    window.sessionStorage.setItem(CLIENT_IP_CACHE_KEY, JSON.stringify({ ip, at: Date.now() }));
  } catch {
    // ignore storage errors
  }
}

export async function fetchWebClientIp(apiBase: string, forceRefresh = false): Promise<string> {
  const now = Date.now();
  if (!forceRefresh) {
    if (cachedClientIp && now - cachedClientIpAtMs < CLIENT_IP_TTL_MS) {
      return cachedClientIp;
    }
    const sessionIp = readSessionCachedIp();
    if (sessionIp) {
      cachedClientIp = sessionIp;
      cachedClientIpAtMs = now;
      return sessionIp;
    }
  }
  if (clientIpInFlight) return clientIpInFlight;

  clientIpInFlight = (async () => {
    const base = apiBase.replace(/\/+$/, '');
    const endpoints: Array<{ url: string; isLocalApi: boolean }> = [];
    if (Date.now() >= clientIpApiCooldownUntilMs) {
      endpoints.push({ url: `${base}/api/yt?action=client_ip`, isLocalApi: true });
    }
    endpoints.push(
      { url: 'https://api64.ipify.org?format=json', isLocalApi: false },
      { url: 'https://api.ipify.org?format=json', isLocalApi: false },
      { url: 'https://ipwho.is/?fields=ip', isLocalApi: false },
    );

    for (const ep of endpoints) {
      try {
        const ctrl = new AbortController();
        const timer = window.setTimeout(() => ctrl.abort(), 3200);
        const res = await fetch(ep.url, {
          signal: ctrl.signal,
          headers: { Accept: 'application/json' },
        });
        window.clearTimeout(timer);
        if (res.status === 429) {
          if (ep.isLocalApi) {
            clientIpApiCooldownUntilMs = Date.now() + CLIENT_IP_429_COOLDOWN_MS;
          }
          continue;
        }
        if (!res.ok) continue;
        const data = (await res.json()) as { ip?: string };
        const ip = (data?.ip || '').trim();
        if (isPublicClientIp(ip)) {
          cachedClientIp = ip;
          cachedClientIpAtMs = Date.now();
          writeSessionCachedIp(ip);
          return ip;
        }
      } catch {
        // try next backup IP provider
      }
    }
    return cachedClientIp || 'unknown';
  })();

  try {
    return await clientIpInFlight;
  } finally {
    clientIpInFlight = null;
  }
}

export async function checkCurrentWebClientBan(
  apiBase: string,
  forceRefresh = false,
): Promise<WebClientBanStatus> {
  if (
    !forceRefresh &&
    cachedBanStatus &&
    Date.now() - cachedBanStatus.checkedAtMs < BAN_CHECK_CACHE_TTL_MS
  ) {
    return cachedBanStatus.value;
  }
  if (!forceRefresh && banCheckInFlight) return banCheckInFlight;

  const task = (async (): Promise<WebClientBanStatus> => {
    const deviceId = getOrCreateWebDeviceId();
    const [ipAddress, deviceFingerprint] = await Promise.all([
      fetchWebClientIp(apiBase, false),
      getWebDeviceFingerprint(),
    ]);
    try {
      const { db } = getFirebaseClients();
      const deviceTargets = Array.from(new Set([deviceId, deviceFingerprint].filter(Boolean)));
      for (const candidateDevice of deviceTargets) {
        const devKey = await computeBanKey('DEVICE', candidateDevice);
        const devSnapPrimary = await getDoc(doc(db, 'banList', devKey));
        const devSnap = devSnapPrimary.exists()
          ? devSnapPrimary
          : await getDoc(doc(db, 'bannedClients', devKey));
        if (devSnap.exists() && devSnap.data()?.active === true) {
          const d = devSnap.data();
          const result: WebClientBanStatus = {
            isBanned: true,
            banKey: devKey,
            banType: 'DEVICE',
            targetValue: String(d.targetValue || candidateDevice),
            reason: String(d.reason || 'This device has been restricted by Admin.'),
            ipAddress,
            deviceId,
          };
          cachedBanStatus = { value: result, checkedAtMs: Date.now() };
          return result;
        }
      }

      if (ipAddress && ipAddress !== 'unknown') {
        const ipKey = await computeBanKey('IP', ipAddress);
        const ipSnapPrimary = await getDoc(doc(db, 'banList', ipKey));
        const ipSnap = ipSnapPrimary.exists()
          ? ipSnapPrimary
          : await getDoc(doc(db, 'bannedClients', ipKey));
        if (ipSnap.exists() && ipSnap.data()?.active === true) {
          const d = ipSnap.data();
          const result: WebClientBanStatus = {
            isBanned: true,
            banKey: ipKey,
            banType: 'IP',
            targetValue: String(d.targetValue || ipAddress),
            reason: String(d.reason || 'Your IP address has been restricted by Admin.'),
            ipAddress,
            deviceId,
          };
          cachedBanStatus = { value: result, checkedAtMs: Date.now() };
          return result;
        }
      }
    } catch {
      // offline or unavailable
    }

    const cleanResult: WebClientBanStatus = {
      isBanned: false,
      banKey: '',
      banType: '',
      targetValue: '',
      reason: '',
      ipAddress,
      deviceId,
    };
    cachedBanStatus = { value: cleanResult, checkedAtMs: Date.now() };
    return cleanResult;
  })();

  if (!forceRefresh) banCheckInFlight = task;
  try {
    return await task;
  } finally {
    if (banCheckInFlight === task) banCheckInFlight = null;
  }
}

let inMemoryMasterAdminSession: MasterAdminSession | null = null;

export function loadStoredMasterAdminSession(): MasterAdminSession | null {
  if (inMemoryMasterAdminSession) return inMemoryMasterAdminSession;
  try {
    if (typeof window !== 'undefined' && window.localStorage) {
      const raw = window.localStorage.getItem(ADMIN_SESSION_STORAGE_KEY);
      if (raw) {
        const parsed = JSON.parse(raw) as Partial<MasterAdminSession>;
        const cleanEmail = String(parsed?.email || '').trim().toLowerCase();
        if (parsed && parsed.uid && parsed.emailVerified === true && cleanEmail) {
          // Never trust cached idToken from localStorage; Auth SDK refreshes tokens in memory
          inMemoryMasterAdminSession = {
            uid: String(parsed.uid),
            email: cleanEmail,
            idToken: '',
            emailVerified: true,
            provider: parsed.provider === 'password' ? 'password' : 'google',
          };
          return inMemoryMasterAdminSession;
        }
      }
    }
  } catch {
    // ignore storage errors
  }
  return null;
}

export function saveStoredMasterAdminSession(session: MasterAdminSession | null): void {
  inMemoryMasterAdminSession = session;
  try {
    if (typeof window !== 'undefined' && window.localStorage) {
      if (session && session.uid && session.emailVerified) {
        // Store minimal non-token UI metadata only (zero JWT tokens in localStorage)
        window.localStorage.setItem(
          ADMIN_SESSION_STORAGE_KEY,
          JSON.stringify({
            uid: session.uid,
            email: session.email.trim().toLowerCase(),
            emailVerified: true,
            provider: session.provider,
          }),
        );
      } else {
        window.localStorage.removeItem(ADMIN_SESSION_STORAGE_KEY);
      }
    }
  } catch {
    // ignore storage errors
  }
}

export type AdminSessionVerifyStatus = 'verified' | 'denied' | 'transient';

function withTimeout<T>(promise: Promise<T>, timeoutMs: number): Promise<T | null> {
  return new Promise((resolve) => {
    let settled = false;
    const timer = setTimeout(() => {
      if (!settled) {
        settled = true;
        resolve(null);
      }
    }, timeoutMs);
    promise
      .then((val) => {
        if (!settled) {
          settled = true;
          clearTimeout(timer);
          resolve(val);
        }
      })
      .catch((err) => {
        if (!settled) {
          settled = true;
          clearTimeout(timer);
          resolve(Promise.reject(err));
        }
      });
  });
}

export async function verifySessionWithFirebaseStatus(
  forceTokenRefresh = false,
): Promise<AdminSessionVerifyStatus> {
  try {
    const { auth, db } = getFirebaseClients();
    const user = auth.currentUser;
    if (!user) return 'denied';
    const email = (user.email || '').trim().toLowerCase();
    if (!user.emailVerified || !email) return 'denied';

    const token = await withTimeout(user.getIdToken(forceTokenRefresh), 4000).catch((err: unknown) => {
      const code =
        typeof err === 'object' && err && 'code' in err ? String((err as { code?: unknown }).code) : '';
      if (code === 'auth/user-disabled' || code === 'auth/user-token-expired') {
        throw err;
      }
      return '';
    });
    if (token === null) return 'transient';

    const snap = await withTimeout(getDocs(query(collection(db, 'AdminAuthLog'), limit(1))), 6000);
    if (snap === null) return 'transient';
    return 'verified';
  } catch (err: unknown) {
    const code =
      typeof err === 'object' && err && 'code' in err ? String((err as { code?: unknown }).code) : '';
    if (
      code === 'permission-denied' ||
      code === 'unauthenticated' ||
      code === 'auth/user-disabled' ||
      code === 'auth/user-token-expired'
    ) {
      return 'denied';
    }
    return 'transient';
  }
}

export async function verifyCurrentSessionWithFirebase(): Promise<boolean> {
  const status = await verifySessionWithFirebaseStatus(false);
  if (status === 'verified') return true;
  if (status === 'denied') return false;
  return Boolean(loadStoredMasterAdminSession());
}

export interface ClientAuditTelemetry {
  ipAddress: string;
  deviceId: string;
  deviceFingerprint: string;
  deviceInfo: string;
}

export async function getClientAuditTelemetry(apiBase: string): Promise<ClientAuditTelemetry> {
  const deviceId = getOrCreateWebDeviceId();
  const deviceInfo = getWebDeviceInfo();
  const [ipAddress, deviceFingerprint] = await Promise.all([
    fetchWebClientIp(apiBase),
    getWebDeviceFingerprint(),
  ]);
  return { ipAddress, deviceId, deviceFingerprint, deviceInfo };
}

export async function recordWebLoginAttempt(params: {
  uid: string;
  email: string;
  ipAddress: string;
  deviceId: string;
  deviceFingerprint?: string;
  deviceInfo: string;
  status: AdminLoginAttemptRecord['status'];
  reason: string;
}): Promise<boolean> {
  try {
    const { db } = getFirebaseClients();
    const cleanIp = (params.ipAddress || 'unknown').trim().slice(0, 64) || 'unknown';
    const cleanDevice = (params.deviceId || getOrCreateWebDeviceId()).trim().slice(0, 80);
    const rand = Array.from(crypto.getRandomValues(new Uint8Array(4)))
      .map((b) => b.toString(16).padStart(2, '0'))
      .join('');
    const logId = `log_${Date.now()}_${rand}`;
    const [ipHash, deviceHash, computedFingerprint] = await Promise.all([
      sha256Hex(cleanIp.toLowerCase()),
      sha256Hex(cleanDevice.toLowerCase()),
      params.deviceFingerprint ? Promise.resolve(params.deviceFingerprint) : getWebDeviceFingerprint(),
    ]);
    await setDoc(doc(db, 'AdminAuthLog', logId), {
      uid: params.uid.slice(0, 128),
      email: params.email.trim().slice(0, 160),
      ipAddress: cleanIp,
      ipHash,
      deviceFingerprint: computedFingerprint.slice(0, 256),
      deviceId: cleanDevice,
      deviceHash,
      deviceInfo: params.deviceInfo.slice(0, 200),
      platform: 'web',
      status: params.status,
      reason: params.reason.slice(0, 240),
      attemptedAt: serverTimestamp(),
    });
    return true;
  } catch {
    return false;
  }
}

export async function logAdminAuthAttemptToFirebase(params: {
  apiBase: string;
  uid: string;
  email: string;
  status: AdminLoginAttemptRecord['status'];
  reason: string;
}): Promise<boolean> {
  const telemetry = await getClientAuditTelemetry(params.apiBase);
  return recordWebLoginAttempt({
    uid: params.uid,
    email: params.email,
    ipAddress: telemetry.ipAddress,
    deviceId: telemetry.deviceId,
    deviceFingerprint: telemetry.deviceFingerprint,
    deviceInfo: telemetry.deviceInfo,
    status: params.status,
    reason: params.reason,
  });
}

async function finalizeFirebaseAdminUser(user: User, apiBase: string): Promise<MasterAdminSession> {
  const email = (user.email || '').trim().toLowerCase();
  const { auth } = getFirebaseClients();

  if (!user.emailVerified || !email) {
    await signOut(auth).catch(() => undefined);
    saveStoredMasterAdminSession(null);
    throw new Error('Access denied: A verified Master Admin account is required.');
  }

  // Strictly server-side authorization via Firestore Security Rules (no hardcoded email in client bundle)
  const verifyStatus = await verifySessionWithFirebaseStatus(true);
  if (verifyStatus === 'denied') {
    void getClientAuditTelemetry(apiBase)
      .then((telemetry) =>
        recordWebLoginAttempt({
          uid: user.uid,
          email,
          ipAddress: telemetry.ipAddress,
          deviceId: telemetry.deviceId,
          deviceFingerprint: telemetry.deviceFingerprint,
          deviceInfo: telemetry.deviceInfo,
          status: 'DENIED_UNAUTHORIZED',
          reason: 'Account rejected by server-side Firestore Master Admin rules.',
        }),
      )
      .catch(() => undefined);
    await signOut(auth).catch(() => undefined);
    saveStoredMasterAdminSession(null);
    throw new Error('Access denied by Firebase server rules: this account is not authorized as Master Admin.');
  }
  if (verifyStatus === 'transient') {
    throw new Error('Could not verify Admin rights with Firebase server right now. Check connection and retry.');
  }

  const idToken = (await user.getIdToken(false).catch(() => '')) || '';
  const session: MasterAdminSession = {
    uid: user.uid,
    email,
    idToken,
    emailVerified: user.emailVerified,
    provider: 'google',
  };
  saveStoredMasterAdminSession(session);

  void getClientAuditTelemetry(apiBase)
    .then((telemetry) =>
      recordWebLoginAttempt({
        uid: user.uid,
        email,
        ipAddress: telemetry.ipAddress,
        deviceId: telemetry.deviceId,
        deviceFingerprint: telemetry.deviceFingerprint,
        deviceInfo: telemetry.deviceInfo,
        status: 'SUCCESS',
        reason: 'Verified server-locked Firebase Master Admin Google Sign-In on Web.',
      }),
    )
    .catch(() => undefined);

  return session;
}

const ADMIN_REDIRECT_PENDING_KEY = 'tricka4if_admin_redirect_pending_v1';

export function consumeAdminRedirectPending(): boolean {
  try {
    if (typeof window === 'undefined' || !window.sessionStorage) return false;
    const pending = window.sessionStorage.getItem(ADMIN_REDIRECT_PENDING_KEY) === '1';
    if (pending) {
      window.sessionStorage.removeItem(ADMIN_REDIRECT_PENDING_KEY);
    }
    return pending;
  } catch {
    return false;
  }
}

function setAdminRedirectPending(): void {
  try {
    if (typeof window !== 'undefined' && window.sessionStorage) {
      window.sessionStorage.setItem(ADMIN_REDIRECT_PENDING_KEY, '1');
    }
  } catch {
    // ignore storage errors
  }
}

export function isMobileOrSmallViewport(): boolean {
  if (typeof window === 'undefined') return false;
  const ua = typeof navigator !== 'undefined' ? navigator.userAgent || '' : '';
  const isMobileUa = /Android|iPhone|iPad|iPod|Mobile|wv\)|WebView/i.test(ua);
  const isSmallScreen = window.innerWidth <= 768 || window.innerHeight <= 720;
  return isMobileUa || isSmallScreen;
}

export async function signInMasterAdminWithGoogleRedirect(): Promise<never> {
  const { auth } = getFirebaseClients();
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });
  setAdminRedirectPending();
  await signInWithRedirect(auth, provider);
  throw new Error('Redirecting to Google Sign-In…');
}

export async function signInMasterAdminWithGoogle(apiBase: string): Promise<MasterAdminSession> {
  const { auth } = getFirebaseClients();
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });

  // On small mobile screens & in-app browsers, popups frequently auto-cancel right after selecting
  // an email. Use full-page redirect directly so the user can smoothly pick/scroll their account.
  if (isMobileOrSmallViewport()) {
    setAdminRedirectPending();
    await signInWithRedirect(auth, provider);
    throw new Error('Redirecting to Google Sign-In…');
  }

  try {
    const cred = await withTimeout(signInWithPopup(auth, provider), 30000);
    if (!cred) {
      setAdminRedirectPending();
      await signInWithRedirect(auth, provider);
      throw new Error('Redirecting to Google Sign-In…');
    }
    return await finalizeFirebaseAdminUser(cred.user, apiBase);
  } catch (err: unknown) {
    const code =
      typeof err === 'object' && err && 'code' in err ? String((err as { code?: unknown }).code) : '';
    if (
      code === 'auth/popup-blocked' ||
      code === 'auth/cancelled-popup-request' ||
      code === 'auth/operation-not-supported-in-this-environment'
    ) {
      setAdminRedirectPending();
      await signInWithRedirect(auth, provider);
      throw new Error('Redirecting to Google Sign-In…');
    }
    throw formatFirebaseAuthError(err, 'Google Sign-In failed or cancelled.');
  }
}

export async function completeGoogleRedirectSignIn(apiBase: string): Promise<MasterAdminSession | null> {
  try {
    const { auth } = getFirebaseClients();
    const result = await getRedirectResult(auth);
    if (!result?.user) return null;
    return await finalizeFirebaseAdminUser(result.user, apiBase);
  } catch (err: unknown) {
    throw formatFirebaseAuthError(err, 'Google redirect sign-in failed.');
  }
}

export function subscribeAdminAuthState(
  onUpdate: (session: MasterAdminSession | null) => void,
): () => void {
  const { auth } = getFirebaseClients();
  return onAuthStateChanged(auth, (user) => {
    void (async () => {
      if (!user) {
        // Explicit sign-out or no Firebase user present
        saveStoredMasterAdminSession(null);
        onUpdate(null);
        return;
      }
      const email = (user.email || '').trim().toLowerCase();
      if (!user.emailVerified || !email) {
        saveStoredMasterAdminSession(null);
        onUpdate(null);
        return;
      }

      // Only hydrate immediately if this UID was already verified server-side; otherwise confirm first
      const cached = loadStoredMasterAdminSession();
      if (cached && cached.uid === user.uid) {
        const cachedIdToken = await user.getIdToken(false).catch(() => '');
        const hydrated: MasterAdminSession = {
          uid: user.uid,
          email,
          idToken: cachedIdToken,
          emailVerified: true,
          provider: user.providerData.some((p) => p.providerId === 'google.com')
            ? 'google'
            : 'password',
        };
        saveStoredMasterAdminSession(hydrated);
        onUpdate(hydrated);
      }

      const status = await verifySessionWithFirebaseStatus(false);
      if (status === 'verified') {
        const freshToken = await user.getIdToken(false).catch(() => '');
        const verified: MasterAdminSession = {
          uid: user.uid,
          email,
          idToken: freshToken,
          emailVerified: true,
          provider: user.providerData.some((p) => p.providerId === 'google.com')
            ? 'google'
            : 'password',
        };
        saveStoredMasterAdminSession(verified);
        onUpdate(verified);
      } else if (status === 'denied') {
        saveStoredMasterAdminSession(null);
        onUpdate(null);
      }
    })();
  });
}

export async function signInMasterAdminWithEmail(
  email: string,
  password: string,
  apiBase: string,
): Promise<MasterAdminSession> {
  const cleanEmail = email.trim().toLowerCase();
  if (!cleanEmail.includes('@')) throw new Error('Enter a valid email address.');
  if (!password.trim()) throw new Error('Enter your password.');

  const { auth } = getFirebaseClients();
  let cred;
  try {
    cred = await signInWithEmailAndPassword(auth, cleanEmail, password.trim());
  } catch (err: unknown) {
    throw formatFirebaseAuthError(err, 'Email sign-in failed.');
  }
  const user = cred.user;
  const userEmail = (user.email || cleanEmail).trim().toLowerCase();

  if (!user.emailVerified || !userEmail) {
    await signOut(auth).catch(() => undefined);
    saveStoredMasterAdminSession(null);
    throw new Error('Access denied: A verified Master Admin account is required.');
  }

  const verifyStatus = await verifySessionWithFirebaseStatus(true);
  if (verifyStatus === 'denied') {
    void getClientAuditTelemetry(apiBase)
      .then((telemetry) =>
        recordWebLoginAttempt({
          uid: user.uid,
          email: userEmail,
          ipAddress: telemetry.ipAddress,
          deviceId: telemetry.deviceId,
          deviceFingerprint: telemetry.deviceFingerprint,
          deviceInfo: telemetry.deviceInfo,
          status: 'DENIED_UNAUTHORIZED',
          reason: 'Email account rejected by server-side Firestore Master Admin rules.',
        }),
      )
      .catch(() => undefined);
    await signOut(auth).catch(() => undefined);
    saveStoredMasterAdminSession(null);
    throw new Error('Access denied by Firebase server rules: this account is not authorized as Master Admin.');
  }
  if (verifyStatus === 'transient') {
    throw new Error('Could not verify Admin rights with Firebase server right now. Check connection and retry.');
  }

  const idToken = (await user.getIdToken(false).catch(() => '')) || '';
  const session: MasterAdminSession = {
    uid: user.uid,
    email: userEmail,
    idToken,
    emailVerified: user.emailVerified,
    provider: 'password',
  };
  saveStoredMasterAdminSession(session);

  void getClientAuditTelemetry(apiBase)
    .then((telemetry) =>
      recordWebLoginAttempt({
        uid: user.uid,
        email: userEmail,
        ipAddress: telemetry.ipAddress,
        deviceId: telemetry.deviceId,
        deviceFingerprint: telemetry.deviceFingerprint,
        deviceInfo: telemetry.deviceInfo,
        status: 'SUCCESS',
        reason: 'Verified server-locked Firebase Master Admin Email Sign-In.',
      }),
    )
    .catch(() => undefined);

  return session;
}

export async function refreshMasterAdminSession(
  current: MasterAdminSession,
): Promise<{ session: MasterAdminSession; isAdmin: boolean }> {
  const { auth } = getFirebaseClients();
  const user = auth.currentUser;
  if (!user) {
    throw new Error('Firebase session expired. Please sign in with Google again.');
  }
  await user.reload();
  const idToken = await user.getIdToken(true);
  const isAdmin = await verifyCurrentSessionWithFirebase();
  const next: MasterAdminSession = {
    ...current,
    uid: user.uid,
    email: (user.email || current.email).toLowerCase(),
    idToken,
    emailVerified: user.emailVerified,
  };
  if (isAdmin) {
    saveStoredMasterAdminSession(next);
  } else {
    saveStoredMasterAdminSession(null);
  }
  return { session: next, isAdmin };
}

export async function signOutMasterAdmin(): Promise<void> {
  saveStoredMasterAdminSession(null);
  try {
    const { auth } = getFirebaseClients();
    await signOut(auth);
  } catch {
    // ignore
  }
}

export async function fetchAdminLoginAttempts(maxCount = 40): Promise<AdminLoginAttemptRecord[]> {
  const { db } = getFirebaseClients();
  const primarySnap = await getDocs(
    query(collection(db, 'AdminAuthLog'), orderBy('attemptedAt', 'desc'), limit(maxCount)),
  );
  const legacySnap = await getDocs(
    query(collection(db, 'adminLoginAttempts'), orderBy('attemptedAt', 'desc'), limit(20)),
  ).catch(() => null);

  const seen = new Set<string>();
  const merged: AdminLoginAttemptRecord[] = [];
  for (const d of [...primarySnap.docs, ...(legacySnap ? legacySnap.docs : [])]) {
    if (seen.has(d.id)) continue;
    seen.add(d.id);
    const data = d.data();
    const ts = data.attemptedAt as Timestamp | undefined;
    merged.push({
      id: d.id,
      uid: String(data.uid || ''),
      email: String(data.email || ''),
      ipAddress: String(data.ipAddress || 'unknown'),
      ipHash: String(data.ipHash || ''),
      deviceFingerprint: String(data.deviceFingerprint || data.deviceHash || data.deviceId || ''),
      deviceId: String(data.deviceId || ''),
      deviceHash: String(data.deviceHash || ''),
      deviceInfo: String(data.deviceInfo || ''),
      platform: data.platform === 'android' ? 'android' : 'web',
      status: (data.status as AdminLoginAttemptRecord['status']) || 'DENIED_UNAUTHORIZED',
      reason: String(data.reason || ''),
      attemptedAtMs: ts && typeof ts.toMillis === 'function' ? ts.toMillis() : 0,
    });
  }
  return merged.sort((a, b) => b.attemptedAtMs - a.attemptedAtMs).slice(0, maxCount);
}

export async function deleteAdminLoginAttempt(attemptId: string): Promise<void> {
  const { db } = getFirebaseClients();
  await deleteDoc(doc(db, 'AdminAuthLog', attemptId));
  await deleteDoc(doc(db, 'adminLoginAttempts', attemptId)).catch(() => undefined);
}

export async function fetchBannedClients(): Promise<BannedClientRecord[]> {
  const { db } = getFirebaseClients();
  const primarySnap = await getDocs(
    query(collection(db, 'banList'), orderBy('createdAt', 'desc'), limit(100)),
  );
  const legacySnap = await getDocs(
    query(collection(db, 'bannedClients'), orderBy('createdAt', 'desc'), limit(50)),
  ).catch(() => null);

  const seen = new Set<string>();
  const merged: BannedClientRecord[] = [];
  const allDocs = [...primarySnap.docs, ...(legacySnap ? legacySnap.docs : [])];
  for (const d of allDocs) {
    if (seen.has(d.id)) continue;
    seen.add(d.id);
    const data = d.data();
    const ts = data.createdAt as Timestamp | undefined;
    merged.push({
      banKey: d.id,
      banType: data.banType === 'DEVICE' ? 'DEVICE' : 'IP',
      targetValue: String(data.targetValue || ''),
      active: Boolean(data.active ?? true),
      reason: String(data.reason || ''),
      email: String(data.email || ''),
      deviceInfo: String(data.deviceInfo || ''),
      bannedByUid: String(data.bannedByUid || ''),
      createdAtMs: ts && typeof ts.toMillis === 'function' ? ts.toMillis() : 0,
    });
  }
  return merged.sort((a, b) => b.createdAtMs - a.createdAtMs);
}

export async function banClientInFirebase(params: {
  banType: 'IP' | 'DEVICE';
  targetValue: string;
  reason: string;
  email?: string;
  deviceInfo?: string;
}): Promise<BannedClientRecord> {
  const { auth, db } = getFirebaseClients();
  const user = auth.currentUser;
  if (!user) throw new Error('Sign in with Google (Firebase Master Admin) first.');
  const cleanTarget = params.targetValue.trim().slice(0, 128);
  if (!cleanTarget || cleanTarget.toLowerCase() === 'unknown') {
    throw new Error(`Enter a valid ${params.banType} target to ban.`);
  }
  const banKey = await computeBanKey(params.banType, cleanTarget);
  const cleanReason = (params.reason || '').trim().slice(0, 240) || 'Banned from Web Admin Panel';
  const payload: Record<string, unknown> = {
    banType: params.banType,
    targetValue: cleanTarget,
    active: true,
    reason: cleanReason,
    bannedByUid: user.uid,
    createdAt: serverTimestamp(),
  };
  if (params.email?.trim()) payload.email = params.email.trim().slice(0, 160);
  if (params.deviceInfo?.trim()) payload.deviceInfo = params.deviceInfo.trim().slice(0, 200);

  await setDoc(doc(db, 'banList', banKey), payload);
  return {
    banKey,
    banType: params.banType,
    targetValue: cleanTarget,
    active: true,
    reason: cleanReason,
    email: params.email?.trim() || '',
    deviceInfo: params.deviceInfo?.trim() || '',
    bannedByUid: user.uid,
    createdAtMs: Date.now(),
  };
}

export async function unbanClientInFirebase(banKey: string): Promise<void> {
  const { auth, db } = getFirebaseClients();
  const uid = auth.currentUser?.uid || '';
  const primaryRef = doc(db, 'banList', banKey);
  const existing = await getDoc(primaryRef).catch(() => null);
  if (existing && existing.exists() && uid) {
    const d = existing.data() || {};
    const payload: Record<string, unknown> = {
      banType: d.banType === 'DEVICE' || d.banType === 'IP' ? d.banType : 'DEVICE',
      targetValue: typeof d.targetValue === 'string' && d.targetValue.trim() ? d.targetValue.trim().slice(0, 128) : banKey,
      active: false,
      reason: 'Unblocked by Admin',
      bannedByUid: uid,
      createdAt: serverTimestamp(),
    };
    if (typeof d.email === 'string' && d.email.trim()) payload.email = d.email.trim().slice(0, 160);
    if (typeof d.deviceInfo === 'string' && d.deviceInfo.trim()) payload.deviceInfo = d.deviceInfo.trim().slice(0, 200);
    await setDoc(primaryRef, payload);
  } else {
    await deleteDoc(primaryRef);
  }
  await deleteDoc(doc(db, 'bannedClients', banKey)).catch(() => undefined);
}

export function resolveActiveLogoSrc(cfg: FirebaseAdminConfig): string | null {
  if (cfg.customLogoDataUrl && cfg.customLogoDataUrl.startsWith('data:image/')) {
    return cfg.customLogoDataUrl;
  }
  const remote = (cfg.customLogoUrl || '').trim();
  if (remote.startsWith('https://') || remote.startsWith('/')) {
    return remote;
  }
  return '/custom-brand-logo.png';
}

export function applyAdminBrandingToDocument(cfg: FirebaseAdminConfig): void {
  if (typeof document === 'undefined') return;
  const root = document.documentElement;
  const accent = (cfg.accentColorHex || '').trim();
  if (HEX_COLOR_RE.test(accent)) {
    root.style.setProperty('--primary', accent);
  } else {
    root.style.removeProperty('--primary');
  }
  if (cfg.appDisplayName?.trim()) {
    document.title = `${cfg.appDisplayName.trim()} — ${
      cfg.promoTeamName?.trim() || 'TRICK A4IF CYBER TEAM'
    }`;
  }
  const logoSrc = resolveActiveLogoSrc(cfg);
  if (logoSrc) {
    let iconLink = document.querySelector<HTMLLinkElement>('link[rel="icon"]');
    if (!iconLink) {
      iconLink = document.createElement('link');
      iconLink.rel = 'icon';
      document.head.appendChild(iconLink);
    }
    iconLink.href = logoSrc;
  }
}

export function resizeLogoFileToDataUrl(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    if (!file.type.startsWith('image/')) {
      reject(new Error('Please select a valid PNG, JPG, or WebP image file.'));
      return;
    }
    const reader = new FileReader();
    reader.onerror = () => reject(new Error('Could not read selected image file.'));
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => reject(new Error('Selected image could not be decoded.'));
      img.onload = () => {
        const size = 192;
        const canvas = document.createElement('canvas');
        canvas.width = size;
        canvas.height = size;
        const ctx = canvas.getContext('2d');
        if (!ctx) {
          reject(new Error('Canvas context unavailable.'));
          return;
        }
        const side = Math.min(img.width, img.height);
        const sx = Math.max(0, Math.floor((img.width - side) / 2));
        const sy = Math.max(0, Math.floor((img.height - side) / 2));
        ctx.clearRect(0, 0, size, size);
        ctx.drawImage(img, sx, sy, side, side, 0, 0, size, size);
        resolve(canvas.toDataURL('image/png'));
      };
      img.src = String(reader.result || '');
    };
    reader.readAsDataURL(file);
  });
}

export function loadLocalAdminConfig(): FirebaseAdminConfig {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      return {
        ...DEFAULT_FIREBASE_ADMIN_CONFIG,
        features: { ...DEFAULT_ADMIN_FEATURES },
        platformControls: normalizePlatformControls(null),
      };
    }
    const parsed = JSON.parse(raw) as Partial<FirebaseAdminConfig>;
    return {
      ...DEFAULT_FIREBASE_ADMIN_CONFIG,
      ...parsed,
      allowedAdminEmails: Array.isArray(parsed.allowedAdminEmails)
        ? parsed.allowedAdminEmails
        : [],
      features: {
        ...DEFAULT_ADMIN_FEATURES,
        ...(parsed.features || {}),
      },
      platformControls: normalizePlatformControls(parsed.platformControls),
    };
  } catch {
    return {
      ...DEFAULT_FIREBASE_ADMIN_CONFIG,
      features: { ...DEFAULT_ADMIN_FEATURES },
      platformControls: normalizePlatformControls(null),
    };
  }
}

export function saveLocalAdminConfig(cfg: FirebaseAdminConfig): void {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(cfg));
  } catch {
    // ignore storage quota errors
  }
}

function parseRemoteFirebaseAdminConfigDoc(f: Record<string, unknown>): FirebaseAdminConfig {
  const existingLocal = loadLocalAdminConfig();

  const str = (key: string, fallback = '') =>
    typeof f[key] === 'string' && String(f[key]).trim() ? String(f[key]) : fallback;
  const bool = (key: string, fallback: boolean) =>
    typeof f[key] === 'boolean' ? Boolean(f[key]) : fallback;

  const rawLogo = str('activeLogoId', 'default');
  const activeLogoId: LogoStyleId =
    rawLogo === 'cyber_cyan' || rawLogo === 'stealth_gold' || rawLogo === 'matrix_green'
      ? rawLogo
      : 'default';

  const rawFeatures = (f.features as Record<string, unknown> | undefined) || {};
  const fBool = (k: keyof AdminFeatureFlags) =>
    typeof rawFeatures[k] === 'boolean' ? Boolean(rawFeatures[k]) : true;

  const features: AdminFeatureFlags = {
    apkDownloadInDrawer: fBool('apkDownloadInDrawer'),
    search: fBool('search'),
    zones: fBool('zones'),
    mp4Mode: fBool('mp4Mode'),
    mp3Mode: fBool('mp3Mode'),
    backgroundAudio: fBool('backgroundAudio'),
    downloads: fBool('downloads'),
    aiAssistant: fBool('aiAssistant'),
    autoDub: fBool('autoDub'),
    sponsorSkip: fBool('sponsorSkip'),
    faceBlur: fBool('faceBlur'),
    playlists: fBool('playlists'),
    queue: fBool('queue'),
    offlineLibrary: fBool('offlineLibrary'),
    updateChecker: fBool('updateChecker'),
  };

  const allowedAdminEmails = Array.isArray(f.allowedAdminEmails)
    ? f.allowedAdminEmails
        .filter((e): e is string => typeof e === 'string' && e.includes('@'))
        .map((e) => e.trim().toLowerCase())
        .slice(0, 10)
    : [];

  const apkUrl = str('apkDownloadUrl', DEFAULT_APK_DOWNLOAD_URL);
  const exeUrl = str('exeDownloadUrl', DEFAULT_EXE_DOWNLOAD_URL);
  const annUrl = str('customAnnouncementUrl', '');
  const customLogoUrl = str('customLogoUrl', '');
  const rawAccent = str('accentColorHex', '');
  const rawDefaultMode = str('defaultPlaybackMode', 'MP4');

  const config: FirebaseAdminConfig = {
    adminUid: str('adminUid', ''),
    adminEmail: str('adminEmail', '').toLowerCase(),
    allowedAdminEmails,
    logoChangeLocked: bool('logoChangeLocked', true),
    activeLogoId,
    customLogoUrl: customLogoUrl.startsWith('https://') ? customLogoUrl : '',
    customLogoDataUrl: str('customLogoDataUrl', existingLocal.customLogoDataUrl || ''),
    accentColorHex: HEX_COLOR_RE.test(rawAccent) ? rawAccent.toUpperCase() : '',
    defaultPlaybackMode: rawDefaultMode === 'MP3' ? 'MP3' : 'MP4',
    defaultZoneId: str('defaultZoneId', 'explore'),
    minSupportedVersion: str('minSupportedVersion', ''),
    appDisplayName: str('appDisplayName', DEFAULT_FIREBASE_ADMIN_CONFIG.appDisplayName),
    promoTeamName: str('promoTeamName', DEFAULT_FIREBASE_ADMIN_CONFIG.promoTeamName),
    welcomeMessage: str('welcomeMessage', DEFAULT_FIREBASE_ADMIN_CONFIG.welcomeMessage),
    showWelcomeBanner: bool('showWelcomeBanner', true),
    apkDownloadUrl: apkUrl.startsWith('https://') ? apkUrl : DEFAULT_APK_DOWNLOAD_URL,
    exeDownloadUrl: exeUrl.startsWith('https://') ? exeUrl : DEFAULT_EXE_DOWNLOAD_URL,
    latestVersionLabel: str('latestVersionLabel', 'v2.5.0'),
    showCustomAnnouncement: bool('showCustomAnnouncement', false),
    customAnnouncementTitle: str('customAnnouncementTitle', ''),
    customAnnouncementBody: str('customAnnouncementBody', ''),
    customAnnouncementUrl: annUrl.startsWith('https://') ? annUrl : '',
    maintenanceMode: bool('maintenanceMode', false),
    maintenanceMessage: str('maintenanceMessage', ''),
    antiTamperStrict: bool('antiTamperStrict', false),
    cloudflareWorkerUrl: str('cloudflareWorkerUrl', '').startsWith('https://')
      ? str('cloudflareWorkerUrl', '').replace(/\/+$/, '')
      : '',
    cloudflareEnabled: bool('cloudflareEnabled', false),
    cloudflareBackupWorkerUrls: Array.isArray(f.cloudflareBackupWorkerUrls)
      ? Array.from(
          new Set(
            f.cloudflareBackupWorkerUrls
              .filter((u): u is string => typeof u === 'string' && u.trim().startsWith('https://'))
              .map((u) => u.trim().replace(/\/+$/, '').slice(0, 512)),
          ),
        ).slice(0, 5)
      : [],
    customAiTrainingNotes: str('customAiTrainingNotes', existingLocal.customAiTrainingNotes || '').slice(0, 3000),
    dailyAiChatLimit:
      typeof f.dailyAiChatLimit === 'number' && Number.isFinite(f.dailyAiChatLimit)
        ? Math.max(0, Math.min(500, Math.floor(f.dailyAiChatLimit)))
        : typeof existingLocal.dailyAiChatLimit === 'number'
          ? Math.max(0, Math.min(500, Math.floor(existingLocal.dailyAiChatLimit)))
          : 5,
    features,
    platformControls: normalizePlatformControls(f.platformControls),
    isSyncedFromFirebase: true,
  };
  saveLocalAdminConfig(config);
  return config;
}

export async function fetchRemoteFirebaseAdminConfig(): Promise<FirebaseAdminConfig | null> {
  try {
    const { db } = getFirebaseClients();
    const snap = await getDoc(doc(db, 'appController', 'config'));
    if (!snap.exists()) return null;
    return parseRemoteFirebaseAdminConfigDoc(snap.data() as Record<string, unknown>);
  } catch {
    return null;
  }
}

export async function publishAdminConfigToFirebase(
  cfg: FirebaseAdminConfig,
  session: MasterAdminSession,
): Promise<FirebaseAdminConfig> {
  const { auth, db } = getFirebaseClients();
  const user = auth.currentUser;
  if (!user || !user.emailVerified) {
    throw new Error('Sign in with a verified Firebase Master Admin account to publish.');
  }
  const verifiedAdmin = await verifyCurrentSessionWithFirebase();
  if (!verifiedAdmin) {
    throw new Error('Current Firebase account is not authorized by server-side Admin rules.');
  }

  const sanitizeHttps = (raw: string, fallback = '') => {
    const t = raw.trim().slice(0, 512);
    if (!t) return fallback;
    if (!t.startsWith('https://')) throw new Error('All URLs must start with https://');
    return t;
  };

  const cleanAccent = cfg.accentColorHex.trim().toUpperCase();
  if (cleanAccent && !HEX_COLOR_RE.test(cleanAccent)) {
    throw new Error('Accent color must be a 6-digit hex like #FF2E55.');
  }

  const effectiveAdminUid = cfg.adminUid.trim() || user.uid || session.uid;
  const effectiveAdminEmail = '';
  const cleanAllowedAdmins: string[] = [];

  const cleanCfg: FirebaseAdminConfig = {
    ...cfg,
    adminUid: effectiveAdminUid,
    adminEmail: effectiveAdminEmail,
    allowedAdminEmails: cleanAllowedAdmins,
    appDisplayName:
      cfg.appDisplayName.trim().slice(0, 60) || DEFAULT_FIREBASE_ADMIN_CONFIG.appDisplayName,
    promoTeamName:
      cfg.promoTeamName.trim().slice(0, 80) || DEFAULT_FIREBASE_ADMIN_CONFIG.promoTeamName,
    welcomeMessage:
      cfg.welcomeMessage.trim().slice(0, 400) || DEFAULT_FIREBASE_ADMIN_CONFIG.welcomeMessage,
    apkDownloadUrl: sanitizeHttps(cfg.apkDownloadUrl, DEFAULT_APK_DOWNLOAD_URL),
    exeDownloadUrl: sanitizeHttps(cfg.exeDownloadUrl, DEFAULT_EXE_DOWNLOAD_URL),
    latestVersionLabel: cfg.latestVersionLabel.trim().slice(0, 32) || 'v2.5.0',
    customAnnouncementTitle: cfg.customAnnouncementTitle.trim().slice(0, 120),
    customAnnouncementBody: cfg.customAnnouncementBody.trim().slice(0, 500),
    customAnnouncementUrl: sanitizeHttps(cfg.customAnnouncementUrl, ''),
    customLogoUrl: sanitizeHttps(cfg.customLogoUrl, ''),
    accentColorHex: cleanAccent,
    defaultPlaybackMode: cfg.defaultPlaybackMode === 'MP3' ? 'MP3' : 'MP4',
    defaultZoneId: cfg.defaultZoneId.trim().slice(0, 40) || 'explore',
    minSupportedVersion: cfg.minSupportedVersion.trim().slice(0, 24),
    maintenanceMessage: cfg.maintenanceMessage.trim().slice(0, 400),
    cloudflareWorkerUrl: sanitizeHttps(cfg.cloudflareWorkerUrl || '', '').replace(/\/+$/, ''),
    cloudflareBackupWorkerUrls: Array.from(
      new Set(
        (cfg.cloudflareBackupWorkerUrls || [])
          .map((u) => sanitizeHttps(u || '', '').replace(/\/+$/, ''))
          .filter(
            (u) =>
              Boolean(u) &&
              u.toLowerCase() !== sanitizeHttps(cfg.cloudflareWorkerUrl || '', '').replace(/\/+$/, '').toLowerCase(),
          ),
      ),
    ).slice(0, 5),
    cloudflareEnabled: Boolean(
      cfg.cloudflareEnabled &&
        (sanitizeHttps(cfg.cloudflareWorkerUrl || '', '') ||
          (cfg.cloudflareBackupWorkerUrls || []).some((u) => String(u || '').trim().startsWith('https://'))),
    ),
    customAiTrainingNotes: String(cfg.customAiTrainingNotes || '').trim().slice(0, 3000),
    dailyAiChatLimit:
      typeof cfg.dailyAiChatLimit === 'number' && Number.isFinite(cfg.dailyAiChatLimit)
        ? Math.max(0, Math.min(500, Math.floor(cfg.dailyAiChatLimit)))
        : 5,
    platformControls: normalizePlatformControls(cfg.platformControls),
    isSyncedFromFirebase: true,
  };

  const featuresPayload: Record<string, boolean> = { ...cleanCfg.features };
  const platformControlsPayload: Record<string, Record<string, unknown>> = {
    ...(normalizePlatformControls(cleanCfg.platformControls) as unknown as Record<
      string,
      Record<string, unknown>
    >),
  };

  await setDoc(doc(db, 'appController', 'config'), {
    adminUid: cleanCfg.adminUid,
    adminEmail: cleanCfg.adminEmail,
    allowedAdminEmails: cleanCfg.allowedAdminEmails,
    logoChangeLocked: cleanCfg.logoChangeLocked,
    activeLogoId: cleanCfg.activeLogoId,
    appDisplayName: cleanCfg.appDisplayName,
    welcomeMessage: cleanCfg.welcomeMessage,
    showWelcomeBanner: cleanCfg.showWelcomeBanner,
    promoTeamName: cleanCfg.promoTeamName,
    apkDownloadUrl: cleanCfg.apkDownloadUrl,
    exeDownloadUrl: cleanCfg.exeDownloadUrl,
    latestVersionLabel: cleanCfg.latestVersionLabel,
    showCustomAnnouncement: cleanCfg.showCustomAnnouncement,
    customAnnouncementTitle: cleanCfg.customAnnouncementTitle,
    customAnnouncementBody: cleanCfg.customAnnouncementBody,
    customAnnouncementUrl: cleanCfg.customAnnouncementUrl,
    customLogoUrl: cleanCfg.customLogoUrl,
    customLogoDataUrl: (cleanCfg.customLogoDataUrl || '').slice(0, 120000),
    cloudflareWorkerUrl: cleanCfg.cloudflareWorkerUrl,
    cloudflareEnabled: cleanCfg.cloudflareEnabled,
    cloudflareBackupWorkerUrls: cleanCfg.cloudflareBackupWorkerUrls,
    accentColorHex: cleanCfg.accentColorHex,
    defaultPlaybackMode: cleanCfg.defaultPlaybackMode,
    defaultZoneId: cleanCfg.defaultZoneId,
    minSupportedVersion: cleanCfg.minSupportedVersion,
    maintenanceMode: cleanCfg.maintenanceMode,
    maintenanceMessage: cleanCfg.maintenanceMessage,
    antiTamperStrict: cleanCfg.antiTamperStrict,
    customAiTrainingNotes: cleanCfg.customAiTrainingNotes,
    dailyAiChatLimit: cleanCfg.dailyAiChatLimit,
    features: featuresPayload,
    platformControls: platformControlsPayload,
    updatedAt: serverTimestamp(),
  });

  saveLocalAdminConfig(cleanCfg);
  return cleanCfg;
}

export function exportAdminConfigJson(cfg: FirebaseAdminConfig): string {
  const {
    adminUid: _u,
    customLogoDataUrl: _d,
    ...safeExport
  } = cfg;
  return JSON.stringify(
    {
      schemaVersion: 2,
      exportedAt: new Date().toISOString(),
      config: {
        ...safeExport,
        platformControls: normalizePlatformControls(cfg.platformControls),
      },
    },
    null,
    2,
  );
}

export function importAdminConfigJson(
  base: FirebaseAdminConfig,
  rawJson: string,
): FirebaseAdminConfig {
  const rawParsed = JSON.parse(rawJson.trim()) as Record<string, unknown>;
  if (!rawParsed || typeof rawParsed !== 'object' || Array.isArray(rawParsed)) {
    throw new Error('Invalid JSON backup structure.');
  }
  const parsed = (
    rawParsed.config && typeof rawParsed.config === 'object' && !Array.isArray(rawParsed.config)
      ? rawParsed.config
      : rawParsed
  ) as Partial<FirebaseAdminConfig>;

  const safeHttps = (v: unknown, fallback: string) => {
    if (typeof v !== 'string') return fallback;
    const t = v.trim().slice(0, 512);
    if (!t) return '';
    return t.startsWith('https://') ? t : fallback;
  };
  const safeStr = (v: unknown, fallback: string, maxLen: number) =>
    typeof v === 'string' ? v.trim().slice(0, maxLen) : fallback;
  const safeBool = (v: unknown, fallback: boolean) => (typeof v === 'boolean' ? v : fallback);
  const rawLogo = parsed.activeLogoId;
  const activeLogoId: LogoStyleId =
    rawLogo === 'cyber_cyan' || rawLogo === 'stealth_gold' || rawLogo === 'matrix_green'
      ? rawLogo
      : rawLogo === 'default'
        ? 'default'
        : base.activeLogoId;
  const rawAccent = typeof parsed.accentColorHex === 'string' ? parsed.accentColorHex.trim().toUpperCase() : '';
  const mergedFeatures: AdminFeatureFlags = { ...base.features };
  if (parsed.features && typeof parsed.features === 'object') {
    for (const key of Object.keys(DEFAULT_ADMIN_FEATURES) as Array<keyof AdminFeatureFlags>) {
     const val = (parsed.features as unknown as Record<string, unknown>)[key];
      if (typeof val === 'boolean') mergedFeatures[key] = val;
    }
  }

  return {
    ...base,
    adminUid: base.adminUid,
    adminEmail: base.adminEmail,
    allowedAdminEmails: Array.isArray(parsed.allowedAdminEmails)
      ? parsed.allowedAdminEmails
          .filter((e): e is string => typeof e === 'string' && e.includes('@'))
          .map((e) => e.trim().toLowerCase().slice(0, 160))
          .slice(0, 10)
      : base.allowedAdminEmails,
    logoChangeLocked: safeBool(parsed.logoChangeLocked, base.logoChangeLocked),
    activeLogoId,
    customLogoUrl: safeHttps(parsed.customLogoUrl, base.customLogoUrl),
    accentColorHex: rawAccent === '' || HEX_COLOR_RE.test(rawAccent) ? rawAccent : base.accentColorHex,
    defaultPlaybackMode:
      parsed.defaultPlaybackMode === 'MP3' || parsed.defaultPlaybackMode === 'MP4'
        ? parsed.defaultPlaybackMode
        : base.defaultPlaybackMode,
    defaultZoneId: safeStr(parsed.defaultZoneId, base.defaultZoneId, 40) || 'explore',
    minSupportedVersion: safeStr(parsed.minSupportedVersion, base.minSupportedVersion, 24),
    appDisplayName: safeStr(parsed.appDisplayName, base.appDisplayName, 60) || base.appDisplayName,
    promoTeamName: safeStr(parsed.promoTeamName, base.promoTeamName, 80) || base.promoTeamName,
    welcomeMessage: safeStr(parsed.welcomeMessage, base.welcomeMessage, 400) || base.welcomeMessage,
    showWelcomeBanner: safeBool(parsed.showWelcomeBanner, base.showWelcomeBanner),
    apkDownloadUrl: safeHttps(parsed.apkDownloadUrl, base.apkDownloadUrl) || base.apkDownloadUrl,
    exeDownloadUrl: safeHttps(parsed.exeDownloadUrl, base.exeDownloadUrl) || base.exeDownloadUrl,
    latestVersionLabel: safeStr(parsed.latestVersionLabel, base.latestVersionLabel, 32) || base.latestVersionLabel,
    showCustomAnnouncement: safeBool(parsed.showCustomAnnouncement, base.showCustomAnnouncement),
    customAnnouncementTitle: safeStr(parsed.customAnnouncementTitle, base.customAnnouncementTitle, 120),
    customAnnouncementBody: safeStr(parsed.customAnnouncementBody, base.customAnnouncementBody, 500),
    customAnnouncementUrl: safeHttps(parsed.customAnnouncementUrl, base.customAnnouncementUrl),
    maintenanceMode: safeBool(parsed.maintenanceMode, base.maintenanceMode),
    maintenanceMessage: safeStr(parsed.maintenanceMessage, base.maintenanceMessage, 400),
    antiTamperStrict: safeBool(parsed.antiTamperStrict, base.antiTamperStrict),
    cloudflareWorkerUrl: safeHttps(parsed.cloudflareWorkerUrl, base.cloudflareWorkerUrl).replace(/\/+$/, ''),
    cloudflareEnabled: safeBool(parsed.cloudflareEnabled, base.cloudflareEnabled),
    cloudflareBackupWorkerUrls: Array.isArray(parsed.cloudflareBackupWorkerUrls)
      ? Array.from(
          new Set(
            parsed.cloudflareBackupWorkerUrls
              .filter((u): u is string => typeof u === 'string' && u.trim().startsWith('https://'))
              .map((u) => u.trim().replace(/\/+$/, '').slice(0, 512)),
          ),
        ).slice(0, 5)
      : base.cloudflareBackupWorkerUrls,
    customAiTrainingNotes: safeStr(parsed.customAiTrainingNotes, base.customAiTrainingNotes, 3000),
    dailyAiChatLimit:
      typeof parsed.dailyAiChatLimit === 'number' && Number.isFinite(parsed.dailyAiChatLimit)
        ? Math.max(0, Math.min(500, Math.floor(parsed.dailyAiChatLimit)))
        : base.dailyAiChatLimit,
    features: mergedFeatures,
    platformControls: parsed.platformControls
      ? normalizePlatformControls(parsed.platformControls)
      : normalizePlatformControls(base.platformControls),
  };
}

export async function createAdminConfigBackup(
  cfg: FirebaseAdminConfig,
  label: string,
  platform: 'web' | 'windows_exe' = 'web',
): Promise<AdminConfigBackupSnapshot> {
  const { auth, db } = getFirebaseClients();
  const user = auth.currentUser;
  if (!user || !user.emailVerified) {
    throw new Error('Sign in with a verified Master Admin account to save a Cloud Backup.');
  }
  const safeLabel =
    label.trim().slice(0, 120) || `Backup ${new Date().toISOString().slice(0, 16).replace('T', ' ')}`;
  const configJson = exportAdminConfigJson(cfg);
  if (configJson.length > 31500) {
    throw new Error('Config backup exceeds Firestore snapshot size limit.');
  }
  const rand = Array.from(crypto.getRandomValues(new Uint8Array(4)))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
  const backupId = `bkp_${Date.now()}_${rand}`;
  await setDoc(doc(db, 'adminConfigBackups', backupId), {
    label: safeLabel,
    platform,
    createdByUid: user.uid,
    createdByEmail: (user.email || '').trim().toLowerCase().slice(0, 160),
    configJson,
    schemaVersion: 2,
    createdAt: serverTimestamp(),
  });
  return {
    id: backupId,
    label: safeLabel,
    platform,
    createdByUid: user.uid,
    createdByEmail: (user.email || '').trim().toLowerCase(),
    configJson,
    schemaVersion: 2,
    createdAtMs: Date.now(),
  };
}

export async function listAdminConfigBackups(maxCount = 25): Promise<AdminConfigBackupSnapshot[]> {
  const { db } = getFirebaseClients();
  const snap = await getDocs(
    query(collection(db, 'adminConfigBackups'), orderBy('createdAt', 'desc'), limit(maxCount)),
  );
  return snap.docs.map((d) => {
    const data = d.data();
    const ts = data.createdAt as Timestamp | undefined;
    const rawPlat = String(data.platform || 'web');
    const platform: 'web' | 'android' | 'windows_exe' =
      rawPlat === 'android' || rawPlat === 'windows_exe' ? rawPlat : 'web';
    return {
      id: d.id,
      label: String(data.label || d.id),
      platform,
      createdByUid: String(data.createdByUid || ''),
      createdByEmail: String(data.createdByEmail || ''),
      configJson: String(data.configJson || '{}'),
      schemaVersion: Number(data.schemaVersion || 1),
      createdAtMs: ts && typeof ts.toMillis === 'function' ? ts.toMillis() : 0,
    };
  });
}

export async function deleteAdminConfigBackup(backupId: string): Promise<void> {
  const { db } = getFirebaseClients();
  await deleteDoc(doc(db, 'adminConfigBackups', backupId));
}

export function subscribeRemoteFirebaseAdminConfig(
  onConfig: (cfg: FirebaseAdminConfig) => void,
): () => void {
  try {
    const { db } = getFirebaseClients();
    return onSnapshot(
      doc(db, 'appController', 'config'),
      (snap) => {
        if (!snap.exists()) return;
        try {
          const cfg = parseRemoteFirebaseAdminConfigDoc(snap.data() as Record<string, unknown>);
          applyAdminBrandingToDocument(cfg);
          onConfig(cfg);
        } catch (err) {
          console.warn('[firebaseAdmin] Failed to parse admin config snapshot:', err);
        }
      },
      (err) => {
        console.warn('[firebaseAdmin] Remote admin config listener error:', err);
      },
    );
  } catch {
    return () => undefined;
  }
}
