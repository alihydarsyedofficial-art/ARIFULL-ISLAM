export type FamilyProfileId = 'ADULT' | 'KIDS' | 'GUEST';
export type UiDensityMode = 'COMFORT' | 'COMPACT';

export interface AccentPreset {
  id: string;
  label: string;
  hex: string;
}

export const BATCH10_ACCENT_PRESETS: AccentPreset[] = [
  { id: 'default', label: 'Default', hex: '' },
  { id: 'crimson', label: 'Crimson', hex: '#FF4B6E' },
  { id: 'cyan', label: 'Cyan', hex: '#38BDF8' },
  { id: 'emerald', label: 'Emerald', hex: '#34D399' },
  { id: 'amber', label: 'Amber', hex: '#FBBF24' },
  { id: 'violet', label: 'Violet', hex: '#A78BFA' },
  { id: 'rose', label: 'Rose', hex: '#FB7185' },
];

export interface WorkerLatencySample {
  tsMs: number;
  latencyMs: number;
  ok: boolean;
  statusCode: number;
}

export interface ProfileSnapshot {
  blockShorts: boolean;
  moodPreset: string;
  activeZoneId: string;
  savedAtMs: number;
}

export interface Batch10SystemPrefs {
  activeProfile: FamilyProfileId;
  autoLockMinutes: number; // 0 = off, 1, 5, 15, 30
  pinSaltHex: string;
  pinHashHex: string;
  accentColorHex: string;
  uiDensity: UiDensityMode;
  fontScale: number; // 0.9 - 1.25
  highContrastMode: boolean;
  stripTrackingOnShare: boolean;
  announcementStartAtMs: number; // 0 = no lower bound
  announcementEndAtMs: number; // 0 = no upper bound
  minimizeToTray: boolean;
  updateManifestUrl: string;
}

export interface CleanedUrlResult {
  cleaned: string;
  removedParams: string[];
  valid: boolean;
}

export interface WorkerLatencyStats {
  count: number;
  avgMs: number;
  p95Ms: number;
  errorRatePct: number;
  maxMs: number;
  samples: WorkerLatencySample[];
}

export const DEFAULT_BATCH10_PREFS: Batch10SystemPrefs = {
  activeProfile: 'ADULT',
  autoLockMinutes: 0,
  pinSaltHex: '',
  pinHashHex: '',
  accentColorHex: '',
  uiDensity: 'COMFORT',
  fontScale: 1.0,
  highContrastMode: false,
  stripTrackingOnShare: true,
  announcementStartAtMs: 0,
  announcementEndAtMs: 0,
  minimizeToTray: false,
  updateManifestUrl: '',
};

const STORAGE_KEY_PREFS = 'tricka4if_b10_system_v1';
const STORAGE_KEY_STATS = 'tricka4if_b10_usage_stats_v1';
const STORAGE_KEY_LATENCY = 'tricka4if_b10_worker_latency_v1';
const STORAGE_KEY_PROFILE_PREFIX = 'tricka4if_b10_profile_';

const MAX_LATENCY_SAMPLES = 240;
const LATENCY_WINDOW_MS = 24 * 60 * 60 * 1000;

const TRACKING_PARAMS = new Set([
  'si',
  'pp',
  'feature',
  'fbclid',
  'gclid',
  'ref',
  'ref_src',
  'igshid',
  'mc_cid',
  'mc_eid',
  'yclid',
  'dclid',
]);

function clampFontScale(value: number): number {
  if (!Number.isFinite(value)) return 1.0;
  return Math.round(Math.max(0.9, Math.min(1.25, value)) * 100) / 100;
}

export function loadBatch10Prefs(): Batch10SystemPrefs {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY_PREFS);
    if (!raw) return { ...DEFAULT_BATCH10_PREFS };
    const parsed = JSON.parse(raw) as Partial<Batch10SystemPrefs>;
    const profile: FamilyProfileId =
      parsed.activeProfile === 'KIDS' || parsed.activeProfile === 'GUEST'
        ? parsed.activeProfile
        : 'ADULT';
    const density: UiDensityMode = parsed.uiDensity === 'COMPACT' ? 'COMPACT' : 'COMFORT';
    const validLock = [0, 1, 5, 15, 30].includes(Number(parsed.autoLockMinutes))
      ? Number(parsed.autoLockMinutes)
      : 0;
    const validAccent =
      typeof parsed.accentColorHex === 'string' &&
      (parsed.accentColorHex === '' || /^#[0-9A-Fa-f]{6}$/.test(parsed.accentColorHex))
        ? parsed.accentColorHex
        : '';
    return {
      activeProfile: profile,
      autoLockMinutes: validLock,
      pinSaltHex: typeof parsed.pinSaltHex === 'string' ? parsed.pinSaltHex : '',
      pinHashHex: typeof parsed.pinHashHex === 'string' ? parsed.pinHashHex : '',
      accentColorHex: validAccent,
      uiDensity: density,
      fontScale: clampFontScale(Number(parsed.fontScale ?? 1.0)),
      highContrastMode: Boolean(parsed.highContrastMode),
      stripTrackingOnShare: parsed.stripTrackingOnShare !== false,
      announcementStartAtMs: Math.max(0, Number(parsed.announcementStartAtMs || 0)),
      announcementEndAtMs: Math.max(0, Number(parsed.announcementEndAtMs || 0)),
      minimizeToTray: Boolean(parsed.minimizeToTray),
      updateManifestUrl: typeof parsed.updateManifestUrl === 'string' ? parsed.updateManifestUrl.trim() : '',
    };
  } catch {
    return { ...DEFAULT_BATCH10_PREFS };
  }
}

export function saveBatch10Prefs(prefs: Batch10SystemPrefs): void {
  try {
    window.localStorage.setItem(STORAGE_KEY_PREFS, JSON.stringify(prefs));
  } catch {
    // ignore storage quota errors
  }
}

// #91 Multi-Profile Family Switcher (local isolated snapshots)
export function saveProfileSnapshot(profile: FamilyProfileId, snapshot: ProfileSnapshot): void {
  try {
    window.localStorage.setItem(
      `${STORAGE_KEY_PROFILE_PREFIX}${profile}_v1`,
      JSON.stringify(snapshot),
    );
  } catch {
    // ignore
  }
}

export function loadProfileSnapshot(profile: FamilyProfileId): ProfileSnapshot | null {
  try {
    const raw = window.localStorage.getItem(`${STORAGE_KEY_PROFILE_PREFIX}${profile}_v1`);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<ProfileSnapshot>;
    return {
      blockShorts: Boolean(parsed.blockShorts),
      moodPreset: typeof parsed.moodPreset === 'string' ? parsed.moodPreset : 'all',
      activeZoneId: typeof parsed.activeZoneId === 'string' ? parsed.activeZoneId : 'explore',
      savedAtMs: Number(parsed.savedAtMs || 0),
    };
  } catch {
    return null;
  }
}

export function getProfileDefaultSnapshot(profile: FamilyProfileId): ProfileSnapshot {
  if (profile === 'KIDS') {
    return {
      blockShorts: true,
      moodPreset: 'focus',
      activeZoneId: 'islamic',
      savedAtMs: Date.now(),
    };
  }
  if (profile === 'GUEST') {
    return {
      blockShorts: true,
      moodPreset: 'all',
      activeZoneId: 'explore',
      savedAtMs: Date.now(),
    };
  }
  return {
    blockShorts: false,
    moodPreset: 'all',
    activeZoneId: 'explore',
    savedAtMs: Date.now(),
  };
}

// #92 Auto-Lock PIN hashing (salted SHA-256 via Web Crypto API — never plaintext)
function bytesToHex(bytes: Uint8Array): string {
  return Array.from(bytes)
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export function hasPinConfigured(prefs: Batch10SystemPrefs): boolean {
  return Boolean(prefs.pinSaltHex && prefs.pinHashHex && prefs.pinHashHex.length === 64);
}

export async function createSaltedPinHash(
  pin: string,
): Promise<{ ok: true; saltHex: string; hashHex: string } | { ok: false; error: string }> {
  const clean = pin.trim();
  if (!/^\d{4,8}$/.test(clean)) {
    return { ok: false, error: 'PIN must be 4 to 8 digits.' };
  }
  if (!globalThis.crypto?.subtle || !globalThis.crypto?.getRandomValues) {
    return { ok: false, error: 'Secure Web Crypto API is unavailable on this origin.' };
  }
  const saltBytes = new Uint8Array(16);
  globalThis.crypto.getRandomValues(saltBytes);
  const saltHex = bytesToHex(saltBytes);
  const data = new TextEncoder().encode(`${saltHex}:${clean}`);
  const digest = await globalThis.crypto.subtle.digest('SHA-256', data);
  return { ok: true, saltHex, hashHex: bytesToHex(new Uint8Array(digest)) };
}

export async function verifySaltedPin(pin: string, prefs: Batch10SystemPrefs): Promise<boolean> {
  if (!hasPinConfigured(prefs)) return true;
  if (!globalThis.crypto?.subtle) return false;
  const clean = pin.trim();
  const data = new TextEncoder().encode(`${prefs.pinSaltHex}:${clean}`);
  const digest = await globalThis.crypto.subtle.digest('SHA-256', data);
  const candidate = bytesToHex(new Uint8Array(digest));
  if (candidate.length !== prefs.pinHashHex.length) return false;
  let diff = 0;
  for (let i = 0; i < candidate.length; i += 1) {
    diff |= candidate.charCodeAt(i) ^ prefs.pinHashHex.charCodeAt(i);
  }
  return diff === 0;
}

// #96 Tracking-Free Share Link Cleaner
export function cleanTrackingUrl(rawUrl: string): CleanedUrlResult {
  const trimmed = String(rawUrl || '').trim();
  if (!trimmed) return { cleaned: '', removedParams: [], valid: false };
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
      return { cleaned: trimmed, removedParams: [], valid: false };
    }
    const removed: string[] = [];
    const keys = Array.from(parsed.searchParams.keys());
    for (const key of keys) {
      const lower = key.toLowerCase();
      if (TRACKING_PARAMS.has(lower) || lower.startsWith('utm_')) {
        removed.push(key);
        parsed.searchParams.delete(key);
      }
    }
    return {
      cleaned: parsed.toString(),
      removedParams: Array.from(new Set(removed)),
      valid: true,
    };
  } catch {
    return { cleaned: trimmed, removedParams: [], valid: false };
  }
}

// #97 Anonymized Feature Usage Stats (NO personal watch history, NO video IDs/titles)
export function loadFeatureUsageStats(): Record<string, number> {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY_STATS);
    if (!raw) return {};
    const parsed = JSON.parse(raw) as Record<string, unknown>;
    const clean: Record<string, number> = {};
    for (const [k, v] of Object.entries(parsed)) {
      if (/^[a-z0-9_]{2,40}$/.test(k) && typeof v === 'number' && Number.isFinite(v) && v >= 0) {
        clean[k] = Math.floor(v);
      }
    }
    return clean;
  } catch {
    return {};
  }
}

export function incrementFeatureUsage(featureKey: string): void {
  const safeKey = String(featureKey || '')
    .toLowerCase()
    .replace(/[^a-z0-9_]/g, '_')
    .slice(0, 40);
  if (!safeKey || safeKey.length < 2) return;
  try {
    const current = loadFeatureUsageStats();
    current[safeKey] = (current[safeKey] || 0) + 1;
    window.localStorage.setItem(STORAGE_KEY_STATS, JSON.stringify(current));
  } catch {
    // ignore
  }
}

export function resetFeatureUsageStats(): void {
  try {
    window.localStorage.removeItem(STORAGE_KEY_STATS);
  } catch {
    // ignore
  }
}

// #98 Scheduled Admin Announcements
export function isAnnouncementActiveAt(
  enabled: boolean,
  startAtMs: number,
  endAtMs: number,
  nowMs: number = Date.now(),
): boolean {
  if (!enabled) return false;
  if (startAtMs > 0 && nowMs < startAtMs) return false;
  if (endAtMs > 0 && nowMs > endAtMs) return false;
  return true;
}

// #99 Worker Latency & Error History 24h Ring Buffer
export function loadWorkerLatencySamples(nowMs: number = Date.now()): WorkerLatencySample[] {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY_LATENCY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    const cutoff = nowMs - LATENCY_WINDOW_MS;
    return parsed
      .filter(
        (s): s is WorkerLatencySample =>
          Boolean(s) &&
          typeof s.tsMs === 'number' &&
          s.tsMs >= cutoff &&
          typeof s.latencyMs === 'number' &&
          Number.isFinite(s.latencyMs) &&
          s.latencyMs >= 0 &&
          typeof s.ok === 'boolean' &&
          typeof s.statusCode === 'number',
      )
      .slice(-MAX_LATENCY_SAMPLES);
  } catch {
    return [];
  }
}

export function recordWorkerLatencySample(sample: WorkerLatencySample): void {
  try {
    const now = sample.tsMs > 0 ? sample.tsMs : Date.now();
    const current = loadWorkerLatencySamples(now);
    current.push({
      tsMs: now,
      latencyMs: Math.max(0, Math.round(sample.latencyMs)),
      ok: Boolean(sample.ok),
      statusCode: Number.isFinite(sample.statusCode) ? sample.statusCode : 0,
    });
    const trimmed = current.slice(-MAX_LATENCY_SAMPLES);
    window.localStorage.setItem(STORAGE_KEY_LATENCY, JSON.stringify(trimmed));
  } catch {
    // ignore
  }
}

export function clearWorkerLatencySamples(): void {
  try {
    window.localStorage.removeItem(STORAGE_KEY_LATENCY);
  } catch {
    // ignore
  }
}

export function computeWorkerLatencyStats(nowMs: number = Date.now()): WorkerLatencyStats {
  const samples = loadWorkerLatencySamples(nowMs);
  if (samples.length === 0) {
    return { count: 0, avgMs: 0, p95Ms: 0, errorRatePct: 0, maxMs: 0, samples: [] };
  }
  const latencies = samples.map((s) => s.latencyMs).sort((a, b) => a - b);
  const sum = latencies.reduce((acc, v) => acc + v, 0);
  const avgMs = Math.round(sum / latencies.length);
  const p95Index = Math.min(latencies.length - 1, Math.floor(latencies.length * 0.95));
  const p95Ms = latencies[p95Index];
  const maxMs = latencies[latencies.length - 1];
  const errCount = samples.filter((s) => !s.ok).length;
  const errorRatePct = Math.round((errCount / samples.length) * 1000) / 10;
  return { count: samples.length, avgMs, p95Ms, errorRatePct, maxMs, samples };
}
