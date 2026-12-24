import type { MediaItem } from '../types';

export type RumbleCutHz = 80 | 100 | 120;

export interface Batch7AudioPrefs {
  /** #62 Smoothly fade volume to 0 over the final 30s before sleep timer pauses. */
  sleepFadeOutEnabled: boolean;
  /** #64 Warn/skip when adding a duplicate video ID to Up Next Queue. */
  duplicateQueueGuard: boolean;
  /** #65 Restore last saved Up Next Queue across restarts. */
  autoRestoreQueue: boolean;
  /** #67 Preserve natural vocal pitch when playback speed changes. */
  pitchLockEnabled: boolean;
  /** #68 Real Web Audio high-pass filter to remove fan/wind rumble. */
  rumbleCutEnabled: boolean;
  rumbleCutHz: RumbleCutHz;
  /** #70 Remember preferred playback speed per channel. */
  perChannelSpeedMemory: boolean;
}

export interface CustomEqPreset {
  id: string;
  name: string;
  manualBassDb: number;
  manualVocalDb: number;
  loudnessNormalize: boolean;
  slowedReverb: boolean;
  rumbleCutEnabled: boolean;
  rumbleCutHz: RumbleCutHz;
}

const PREFS_KEY = 'tricka4if_b7_audio_prefs_v1';
const EQ_PRESETS_KEY = 'tricka4if_b7_eq_presets_v1';
const LIKED_TRACKS_KEY = 'tricka4if_b7_liked_tracks_v1';
const SAVED_QUEUE_KEY = 'tricka4if_b7_saved_queue_v1';
const LYRICS_NOTES_KEY = 'tricka4if_b7_lyrics_notes_v1';
const CHANNEL_SPEED_KEY = 'tricka4if_b7_channel_speeds_v1';

export const RUMBLE_CUT_OPTIONS: RumbleCutHz[] = [80, 100, 120];

export const DEFAULT_BATCH7_PREFS: Batch7AudioPrefs = {
  sleepFadeOutEnabled: true,
  duplicateQueueGuard: true,
  autoRestoreQueue: true,
  pitchLockEnabled: true,
  rumbleCutEnabled: false,
  rumbleCutHz: 100,
  perChannelSpeedMemory: true,
};

export function loadBatch7Prefs(): Batch7AudioPrefs {
  try {
    const raw = window.localStorage.getItem(PREFS_KEY);
    if (!raw) return { ...DEFAULT_BATCH7_PREFS };
    const p = JSON.parse(raw) as Partial<Batch7AudioPrefs>;
    const hz: RumbleCutHz = p.rumbleCutHz === 80 || p.rumbleCutHz === 120 ? p.rumbleCutHz : 100;
    return {
      sleepFadeOutEnabled: p.sleepFadeOutEnabled !== false,
      duplicateQueueGuard: p.duplicateQueueGuard !== false,
      autoRestoreQueue: p.autoRestoreQueue !== false,
      pitchLockEnabled: p.pitchLockEnabled !== false,
      rumbleCutEnabled: Boolean(p.rumbleCutEnabled),
      rumbleCutHz: hz,
      perChannelSpeedMemory: p.perChannelSpeedMemory !== false,
    };
  } catch {
    return { ...DEFAULT_BATCH7_PREFS };
  }
}

export function saveBatch7Prefs(prefs: Batch7AudioPrefs): Batch7AudioPrefs {
  try {
    window.localStorage.setItem(PREFS_KEY, JSON.stringify(prefs));
  } catch {
    // ignore storage quota
  }
  return prefs;
}

/** #63 Liked Songs/Tracks store & real Fisher-Yates shuffle mix. */
export function loadLikedTracks(): MediaItem[] {
  try {
    const raw = window.localStorage.getItem(LIKED_TRACKS_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed)
      ? parsed.filter((x): x is MediaItem => Boolean(x && typeof x.id === 'string' && x.title))
      : [];
  } catch {
    return [];
  }
}

export function isTrackLiked(id: string): boolean {
  if (!id) return false;
  return loadLikedTracks().some((t) => t.id === id);
}

export function toggleLikedTrack(item: MediaItem): { liked: boolean; tracks: MediaItem[] } {
  const existing = loadLikedTracks();
  const has = existing.some((t) => t.id === item.id);
  const next = has
    ? existing.filter((t) => t.id !== item.id)
    : [{ ...item, streamUrl: undefined, audioUrl: undefined, streamCandidates: undefined }, ...existing].slice(0, 250);
  try {
    window.localStorage.setItem(LIKED_TRACKS_KEY, JSON.stringify(next));
  } catch {
    // ignore storage quota
  }
  return { liked: !has, tracks: next };
}

export function shuffleMediaList(items: MediaItem[]): MediaItem[] {
  const arr = [...items];
  for (let i = arr.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [arr[i], arr[j]] = [arr[j], arr[i]];
  }
  return arr;
}

/** #65 Persist & restore active Up Next Queue locally (capped at 60 items). */
export function savePersistedQueue(items: MediaItem[]): void {
  try {
    const compact = items.slice(0, 60).map((it) => ({
      id: it.id,
      title: it.title,
      channel: it.channel,
      durationSec: it.durationSec || 0,
      durationText: it.durationText || '',
      viewsText: it.viewsText || '',
      viewsCount: it.viewsCount || 0,
      uploadedTimestamp: it.uploadedTimestamp || 0,
      thumbnailUrl: it.thumbnailUrl || '',
      source: it.source === 'OFFLINE_LOCAL' ? 'YOUTUBE' : it.source,
    }));
    window.localStorage.setItem(SAVED_QUEUE_KEY, JSON.stringify(compact));
  } catch {
    // ignore storage quota
  }
}

export function loadPersistedQueue(): MediaItem[] {
  try {
    const raw = window.localStorage.getItem(SAVED_QUEUE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed)
      ? parsed.filter((x): x is MediaItem => Boolean(x && typeof x.id === 'string' && x.title))
      : [];
  } catch {
    return [];
  }
}

/** #66 Custom EQ Preset Saver. */
export function loadCustomEqPresets(): CustomEqPreset[] {
  try {
    const raw = window.localStorage.getItem(EQ_PRESETS_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed)
      ? parsed.filter((x): x is CustomEqPreset => Boolean(x && typeof x.id === 'string' && x.name))
      : [];
  } catch {
    return [];
  }
}

export function saveCustomEqPreset(
  preset: Omit<CustomEqPreset, 'id'>,
): CustomEqPreset[] {
  const safeName = preset.name.trim();
  if (!safeName) return loadCustomEqPresets();
  const entry: CustomEqPreset = {
    ...preset,
    name: safeName.slice(0, 32),
    id: `eq_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
  };
  const next = [entry, ...loadCustomEqPresets().filter((p) => p.name.toLowerCase() !== safeName.toLowerCase())].slice(0, 30);
  try {
    window.localStorage.setItem(EQ_PRESETS_KEY, JSON.stringify(next));
  } catch {
    // ignore storage quota
  }
  return next;
}

export function deleteCustomEqPreset(id: string): CustomEqPreset[] {
  const next = loadCustomEqPresets().filter((p) => p.id !== id);
  try {
    window.localStorage.setItem(EQ_PRESETS_KEY, JSON.stringify(next));
  } catch {
    // ignore storage quota
  }
  return next;
}

function readStringMap(key: string): Record<string, string> {
  try {
    const raw = window.localStorage.getItem(key);
    if (!raw) return {};
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === 'object' && !Array.isArray(parsed)
      ? (parsed as Record<string, string>)
      : {};
  } catch {
    return {};
  }
}

function writeStringMap(key: string, map: Record<string, string>, maxEntries: number): void {
  try {
    const keys = Object.keys(map);
    if (keys.length > maxEntries) {
      for (const k of keys.slice(0, keys.length - maxEntries)) delete map[k];
    }
    window.localStorage.setItem(key, JSON.stringify(map));
  } catch {
    // ignore storage quota
  }
}

/** #69 Per-video manual Lyrics / Study Notes editor. */
export function loadLyricsNote(videoId: string): string {
  if (!videoId) return '';
  return readStringMap(LYRICS_NOTES_KEY)[videoId] || '';
}

export function saveLyricsNote(videoId: string, text: string): void {
  if (!videoId) return;
  const map = readStringMap(LYRICS_NOTES_KEY);
  const trimmed = text.trim();
  if (!trimmed) delete map[videoId];
  else map[videoId] = text.slice(0, 15000);
  writeStringMap(LYRICS_NOTES_KEY, map, 150);
}

/** #70 Per-Channel Playback Speed Memory. */
function normalizeChannelKey(channel: string): string {
  return channel.trim().toLowerCase().replace(/\s+/g, ' ');
}

export function loadChannelSpeedMap(): Record<string, number> {
  try {
    const raw = window.localStorage.getItem(CHANNEL_SPEED_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === 'object' && !Array.isArray(parsed)
      ? (parsed as Record<string, number>)
      : {};
  } catch {
    return {};
  }
}

export function getSavedSpeedForChannel(channel: string): number | null {
  const key = normalizeChannelKey(channel);
  if (!key) return null;
  const val = Number(loadChannelSpeedMap()[key]);
  return Number.isFinite(val) && val >= 0.25 && val <= 3.0 ? val : null;
}

export function saveSpeedForChannel(channel: string, speed: number | null): void {
  const key = normalizeChannelKey(channel);
  if (!key) return;
  const map = loadChannelSpeedMap();
  if (speed === null || !Number.isFinite(speed) || speed < 0.25 || speed > 3.0) {
    delete map[key];
  } else {
    map[key] = Math.round(speed * 100) / 100;
  }
  const keys = Object.keys(map);
  if (keys.length > 200) {
    for (const k of keys.slice(0, keys.length - 200)) delete map[k];
  }
  try {
    window.localStorage.setItem(CHANNEL_SPEED_KEY, JSON.stringify(map));
  } catch {
    // ignore storage quota
  }
}

/** #62 Compute linear fade-out multiplier over the final 30 seconds of Sleep Timer. */
export function computeSleepFadeMultiplier(
  enabled: boolean,
  remainingSec: number | null | undefined,
): number {
  if (!enabled || remainingSec === null || remainingSec === undefined) return 1;
  if (remainingSec <= 0) return 0.02;
  if (remainingSec > 30) return 1;
  return Math.max(0.02, Math.min(1, remainingSec / 30));
}
