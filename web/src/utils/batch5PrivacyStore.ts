export type FamilyProfileId = 'default' | 'kids' | 'focus';

export interface FamilyProfileDef {
  id: FamilyProfileId;
  label: string;
  description: string;
  forceHideShorts: boolean;
  defaultMood: 'all' | 'focus' | 'comedy' | 'relax';
}

export interface Batch5PrivacyPrefs {
  incognitoMode: boolean;
  breakReminderMinutes: number; // 0 = off, 15, 30, 45, 60, 120
  dailyLimitMinutes: number; // 0 = off, 30, 60, 120, 180
  activeProfileId: FamilyProfileId;
  privacyShieldHint: boolean;
}

const PREFS_KEY = 'tricka4if_b5_privacy_v1';
const USAGE_KEY = 'tricka4if_b5_daily_usage_v1';

export const BREAK_INTERVAL_OPTIONS = [0, 15, 30, 45, 60, 120] as const;
export const DAILY_LIMIT_OPTIONS = [0, 30, 60, 120, 180] as const;

export const FAMILY_PROFILES: FamilyProfileDef[] = [
  {
    id: 'default',
    label: 'Default',
    description: 'Full access with your normal feed preferences.',
    forceHideShorts: false,
    defaultMood: 'all',
  },
  {
    id: 'kids',
    label: 'Kids Safe',
    description: 'Hides Shorts automatically and prefers safe family/learning content.',
    forceHideShorts: true,
    defaultMood: 'comedy',
  },
  {
    id: 'focus',
    label: 'Study / Focus',
    description: 'Hides Shorts and switches feed mood to Focus.',
    forceHideShorts: true,
    defaultMood: 'focus',
  },
];

export const DEFAULT_BATCH5_PREFS: Batch5PrivacyPrefs = {
  incognitoMode: false,
  breakReminderMinutes: 0,
  dailyLimitMinutes: 0,
  activeProfileId: 'default',
  privacyShieldHint: false,
};

export function loadBatch5Prefs(): Batch5PrivacyPrefs {
  try {
    const raw = window.localStorage.getItem(PREFS_KEY);
    if (!raw) return { ...DEFAULT_BATCH5_PREFS };
    const p = JSON.parse(raw) as Partial<Batch5PrivacyPrefs>;
    const validProfiles = new Set<FamilyProfileId>(['default', 'kids', 'focus']);
    const profile: FamilyProfileId = p.activeProfileId && validProfiles.has(p.activeProfileId)
      ? p.activeProfileId
      : 'default';
    return {
      incognitoMode: Boolean(p.incognitoMode),
      breakReminderMinutes: typeof p.breakReminderMinutes === 'number' && BREAK_INTERVAL_OPTIONS.includes(p.breakReminderMinutes as (typeof BREAK_INTERVAL_OPTIONS)[number])
        ? p.breakReminderMinutes
        : 0,
      dailyLimitMinutes: typeof p.dailyLimitMinutes === 'number' && DAILY_LIMIT_OPTIONS.includes(p.dailyLimitMinutes as (typeof DAILY_LIMIT_OPTIONS)[number])
        ? p.dailyLimitMinutes
        : 0,
      activeProfileId: profile,
      privacyShieldHint: Boolean(p.privacyShieldHint),
    };
  } catch {
    return { ...DEFAULT_BATCH5_PREFS };
  }
}

export function saveBatch5Prefs(prefs: Batch5PrivacyPrefs): void {
  try {
    window.localStorage.setItem(PREFS_KEY, JSON.stringify(prefs));
  } catch {
    // ignore quota errors
  }
}

function todayKey(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/** #44 Track real active screen-time seconds per day in localStorage. */
export function loadTodayScreenTimeSec(): number {
  try {
    const raw = window.localStorage.getItem(USAGE_KEY);
    if (!raw) return 0;
    const obj = JSON.parse(raw) as { date?: string; sec?: number };
    if (obj.date !== todayKey()) return 0;
    return typeof obj.sec === 'number' && obj.sec >= 0 ? Math.floor(obj.sec) : 0;
  } catch {
    return 0;
  }
}

export function addTodayScreenTimeSec(deltaSec: number): number {
  const next = loadTodayScreenTimeSec() + Math.max(0, Math.floor(deltaSec));
  try {
    window.localStorage.setItem(USAGE_KEY, JSON.stringify({ date: todayKey(), sec: next }));
  } catch {
    // ignore
  }
  return next;
}

export function formatMinutesLabel(min: number): string {
  if (min <= 0) return 'Off';
  if (min >= 60 && min % 60 === 0) return `${min / 60}h`;
  return `${min}m`;
}

/** #48 Extract valid 11-char YouTube ID from URL or share text. */
export function extractSharedYouTubeId(raw: string): string | null {
  const text = raw.trim();
  if (!text) return null;
  if (/^[A-Za-z0-9_-]{11}$/.test(text)) return text;
  const match = text.match(
    /(?:youtu\.be\/|youtube\.com\/(?:watch\?[^#\s]*v=|shorts\/|embed\/|live\/))([A-Za-z0-9_-]{11})/i,
  );
  return match?.[1] || null;
}

export function readDeepLinkVideoIdFromLocation(): string | null {
  try {
    const params = new URLSearchParams(window.location.search);
    const v = params.get('v')?.trim() || '';
    if (/^[A-Za-z0-9_-]{11}$/.test(v)) return v;
    const hash = window.location.hash || '';
    const m = hash.match(/play=([A-Za-z0-9_-]{11})/);
    return m?.[1] || null;
  } catch {
    return null;
  }
}

export function isElectronDesktopEnv(): boolean {
  try {
    const win = window as unknown as { venomElectron?: unknown; electronAPI?: unknown };
    return Boolean(win.venomElectron || win.electronAPI || /Electron\//i.test(navigator.userAgent));
  } catch {
    return false;
  }
}

const BACKUP_KEYS = [
  'tricka4if_b1_player_prefs_v1',
  'tricka4if_b1_bookmarks_v1',
  'tricka4if_b2_audio_prefs_v1',
  'tricka4if_b3_player_prefs_v1',
  'tricka4if_b3_feed_prefs_v1',
  'tricka4if_b3_continue_v1',
  'tricka4if_b4_prefs_v1',
  'tricka4if_b5_privacy_v1',
  'tricka4if_b6_player_prefs_v1',
  'tricka4if_b7_audio_prefs_v1',
  'tricka4if_b8_discovery_v1',
  'tricka4if_b9_library_v1',
  'tricka4if_b10_system_v1',
] as const;

/** #47 Export all local Batch 1–10 settings, bookmarks, smart tabs, blocklist, and profiles as JSON. */
export function exportLocalBackupJson(): { ok: true; filename: string } | { ok: false; error: string } {
  try {
    const payload: Record<string, unknown> = {};
    for (const key of BACKUP_KEYS) {
      const val = window.localStorage.getItem(key);
      if (val !== null) {
        try {
          payload[key] = JSON.parse(val);
        } catch {
          payload[key] = val;
        }
      }
    }
    const wrapper = {
      app: 'TRICK_A4IF_TUBE',
      schemaVersion: 2,
      exportedAt: new Date().toISOString(),
      data: payload,
    };
    const json = JSON.stringify(wrapper, null, 2);
    const blob = new Blob([json], { type: 'application/json' });
    const filename = `trick_a4if_tube_backup_${todayKey()}.json`;
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    window.setTimeout(() => URL.revokeObjectURL(url), 4000);
    return { ok: true, filename };
  } catch (err) {
    return { ok: false, error: err instanceof Error ? err.message : 'Backup export failed.' };
  }
}

/** #47 Safely validate and restore local JSON backup into allowlisted keys only. */
export function importLocalBackupJson(rawText: string): { ok: true; restoredKeys: number } | { ok: false; error: string } {
  if (rawText.length > 2_000_000) {
    return { ok: false, error: 'Backup file is too large (max 2 MB).' };
  }
  try {
    const parsed = JSON.parse(rawText) as { app?: string; data?: Record<string, unknown> };
    if (!parsed || typeof parsed !== 'object' || parsed.app !== 'TRICK_A4IF_TUBE' || !parsed.data || typeof parsed.data !== 'object') {
      return { ok: false, error: 'Invalid backup format.' };
    }
    const allowSet = new Set<string>(BACKUP_KEYS);
    let restoredKeys = 0;
    for (const [k, v] of Object.entries(parsed.data)) {
      if (!allowSet.has(k)) continue;
      if (typeof v === 'string') {
        window.localStorage.setItem(k, v);
      } else {
        window.localStorage.setItem(k, JSON.stringify(v));
      }
      restoredKeys++;
    }
    if (restoredKeys === 0) {
      return { ok: false, error: 'No recognized settings found in backup file.' };
    }
    return { ok: true, restoredKeys };
  } catch {
    return { ok: false, error: 'Could not parse backup JSON file.' };
  }
}
