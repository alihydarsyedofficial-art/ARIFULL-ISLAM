import type { MediaItem, OfflineMediaRecord, WatchHistoryEntry } from '../types';

export interface SmartPlaylistRule {
  id: string;
  name: string;
  keyword: string; // matches title or channel
  maxDurationMin: number; // 0 = no limit
  minStars: number; // 0 = any
}

export interface VideoRatingNote {
  stars: number; // 1..5
  note: string;
  updatedAtMs: number;
}

export interface OfflineIntegrityRecord {
  sha256: string;
  sizeBytes: number;
  recordedAtMs: number;
}

export interface Batch9LibraryPrefs {
  watchLaterMaxDays: number; // #83 (default 30)
  queueAddedAtMs: Record<string, number>; // #83
  smartPlaylists: SmartPlaylistRule[]; // #84
  ratings: Record<string, VideoRatingNote>; // #88
  offlineHashes: Record<string, OfflineIntegrityRecord>; // #90
}

export const DEFAULT_BATCH9_PREFS: Batch9LibraryPrefs = {
  watchLaterMaxDays: 30,
  queueAddedAtMs: {},
  smartPlaylists: [],
  ratings: {},
  offlineHashes: {},
};

const STORAGE_KEY = 'tricka4if_b9_library_v1';

export function loadBatch9Prefs(): Batch9LibraryPrefs {
  try {
    if (typeof localStorage === 'undefined') return { ...DEFAULT_BATCH9_PREFS };
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return { ...DEFAULT_BATCH9_PREFS };
    const parsed = JSON.parse(raw) as Partial<Batch9LibraryPrefs>;
    return {
      watchLaterMaxDays: Math.max(1, Math.min(365, Number(parsed.watchLaterMaxDays) || 30)),
      queueAddedAtMs:
        parsed.queueAddedAtMs && typeof parsed.queueAddedAtMs === 'object'
          ? (parsed.queueAddedAtMs as Record<string, number>)
          : {},
      smartPlaylists: Array.isArray(parsed.smartPlaylists)
        ? parsed.smartPlaylists.slice(0, 30)
        : [],
      ratings:
        parsed.ratings && typeof parsed.ratings === 'object'
          ? (parsed.ratings as Record<string, VideoRatingNote>)
          : {},
      offlineHashes:
        parsed.offlineHashes && typeof parsed.offlineHashes === 'object'
          ? (parsed.offlineHashes as Record<string, OfflineIntegrityRecord>)
          : {},
    };
  } catch {
    return { ...DEFAULT_BATCH9_PREFS };
  }
}

export function saveBatch9Prefs(prefs: Batch9LibraryPrefs): void {
  try {
    if (typeof localStorage === 'undefined') return;
    localStorage.setItem(STORAGE_KEY, JSON.stringify(prefs));
  } catch {
    // Ignore storage quota errors
  }
}

/** #82 Reorder helper */
export function moveArrayItem<T>(list: T[], fromIdx: number, toIdx: number): T[] {
  if (
    fromIdx === toIdx ||
    fromIdx < 0 ||
    toIdx < 0 ||
    fromIdx >= list.length ||
    toIdx >= list.length
  ) {
    return list;
  }
  const copy = [...list];
  const [moved] = copy.splice(fromIdx, 1);
  copy.splice(toIdx, 0, moved);
  return copy;
}

/** #83 Watch Later Cleanup Reminder */
export function recordQueueTimestamps(
  prefs: Batch9LibraryPrefs,
  items: MediaItem[],
  nowMs: number = Date.now(),
): Batch9LibraryPrefs {
  const nextMap = { ...prefs.queueAddedAtMs };
  let changed = false;
  const activeIds = new Set(items.map((x) => x.id));
  for (const item of items) {
    if (!nextMap[item.id]) {
      nextMap[item.id] = nowMs;
      changed = true;
    }
  }
  for (const id of Object.keys(nextMap)) {
    if (!activeIds.has(id)) {
      delete nextMap[id];
      changed = true;
    }
  }
  if (!changed) return prefs;
  const updated = { ...prefs, queueAddedAtMs: nextMap };
  saveBatch9Prefs(updated);
  return updated;
}

export function getStaleQueueIds(
  queue: MediaItem[],
  prefs: Batch9LibraryPrefs,
  nowMs: number = Date.now(),
): string[] {
  const cutoff = nowMs - prefs.watchLaterMaxDays * 24 * 60 * 60 * 1000;
  return queue
    .filter((item) => {
      const added = prefs.queueAddedAtMs[item.id] || 0;
      return added > 0 && added <= cutoff;
    })
    .map((item) => item.id);
}

/** #84 Rule-Based Smart Playlists */
export function evaluateSmartPlaylist(
  rule: SmartPlaylistRule,
  pool: MediaItem[],
  ratings: Record<string, VideoRatingNote>,
): MediaItem[] {
  const kw = rule.keyword.trim().toLowerCase();
  const maxSec = rule.maxDurationMin > 0 ? rule.maxDurationMin * 60 : 0;
  const seen = new Set<string>();
  return pool.filter((item) => {
    if (seen.has(item.id)) return false;
    if (kw) {
      const hay = `${item.title} ${item.channel}`.toLowerCase();
      if (!hay.includes(kw)) return false;
    }
    if (maxSec > 0 && item.durationSec > 0 && item.durationSec > maxSec) {
      return false;
    }
    if (rule.minStars > 0) {
      const rating = ratings[item.id]?.stars || 0;
      if (rating < rule.minStars) return false;
    }
    seen.add(item.id);
    return true;
  });
}

/** #86 Export Playlist (.m3u / .txt / .csv) */
export function formatPlaylistExport(
  name: string,
  items: MediaItem[],
  format: 'm3u' | 'txt' | 'csv',
): { filename: string; content: string; mimeType: string } {
  const safeName = (name || 'playlist').replace(/[^a-zA-Z0-9_-]+/g, '_').slice(0, 48);
  const ytUrl = (id: string) => `https://www.youtube.com/watch?v=${id}`;

  if (format === 'm3u') {
    const lines = ['#EXTM3U', `#PLAYLIST:${name}`];
    for (const item of items) {
      const dur = item.durationSec > 0 ? Math.round(item.durationSec) : -1;
      lines.push(`#EXTINF:${dur},${item.channel} - ${item.title}`);
      lines.push(ytUrl(item.id));
    }
    return {
      filename: `${safeName}.m3u`,
      content: lines.join('\n'),
      mimeType: 'audio/x-mpegurl;charset=utf-8',
    };
  }

  if (format === 'csv') {
    const esc = (v: string) => `"${v.replace(/"/g, '""')}"`;
    const rows = ['Title,Channel,Duration,URL'];
    for (const item of items) {
      rows.push(
        [esc(item.title), esc(item.channel), esc(item.durationText || ''), esc(ytUrl(item.id))].join(','),
      );
    }
    return {
      filename: `${safeName}.csv`,
      content: rows.join('\n'),
      mimeType: 'text/csv;charset=utf-8',
    };
  }

  const lines = items.map(
    (item, idx) => `${idx + 1}. ${item.title} (${item.channel}) - ${ytUrl(item.id)}`,
  );
  return {
    filename: `${safeName}.txt`,
    content: lines.join('\n'),
    mimeType: 'text/plain;charset=utf-8',
  };
}

export function triggerTextDownload(filename: string, content: string, mimeType: string): void {
  if (typeof document === 'undefined') return;
  const blob = new Blob([content], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1500);
}

/** #87 Bulk YouTube URL Import */
export function parseBulkYouTubeUrls(rawText: string): MediaItem[] {
  const regex =
    /(?:https?:\/\/)?(?:www\.|m\.)?(?:youtu\.be\/|youtube\.com\/(?:watch\?[^#\s]*v=|shorts\/|embed\/|live\/))([A-Za-z0-9_-]{11})/gi;
  const bareRegex = /\b([A-Za-z0-9_-]{11})\b/g;
  const ids: string[] = [];
  const seen = new Set<string>();

  let m: RegExpExecArray | null;
  while ((m = regex.exec(rawText)) !== null) {
    const id = m[1];
    if (id && !seen.has(id)) {
      seen.add(id);
      ids.push(id);
    }
  }

  // Fallback for lines containing bare 11-char IDs
  for (const line of rawText.split(/\r?\n/)) {
    const trimmed = line.trim();
    if (/^[A-Za-z0-9_-]{11}$/.test(trimmed) && !seen.has(trimmed)) {
      seen.add(trimmed);
      ids.push(trimmed);
    }
  }
  void bareRegex;

  return ids.slice(0, 100).map((id) => ({
    id,
    title: `YouTube Video (${id})`,
    channel: 'Imported URL',
    thumbnailUrl: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
    durationSec: 0,
    durationText: '',
    viewsText: '',
    viewsCount: 0,
    uploadedTimestamp: Date.now(),
    source: 'YOUTUBE',
  }));
}

/** #88 Save or remove Private Star Rating & Review Note */
export function setVideoRatingNote(
  prefs: Batch9LibraryPrefs,
  videoId: string,
  stars: number,
  note: string,
): Batch9LibraryPrefs {
  const nextRatings = { ...prefs.ratings };
  if (stars <= 0 && !note.trim()) {
    delete nextRatings[videoId];
  } else {
    nextRatings[videoId] = {
      stars: Math.max(1, Math.min(5, Math.round(stars) || 1)),
      note: note.trim().slice(0, 500),
      updatedAtMs: Date.now(),
    };
  }
  const updated = { ...prefs, ratings: nextRatings };
  saveBatch9Prefs(updated);
  return updated;
}

/** #89 Watch History Calendar Grouping */
export interface HistoryDayGroup {
  dateKey: string; // YYYY-MM-DD
  label: string;
  entries: WatchHistoryEntry[];
}

export function groupHistoryByDate(entries: WatchHistoryEntry[]): HistoryDayGroup[] {
  const map = new Map<string, WatchHistoryEntry[]>();
  for (const entry of entries) {
    const d = new Date(entry.watchedAtMs || Date.now());
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    const key = `${y}-${m}-${day}`;
    const bucket = map.get(key) || [];
    bucket.push(entry);
    map.set(key, bucket);
  }
  return Array.from(map.entries())
    .sort((a, b) => b[0].localeCompare(a[0]))
    .map(([dateKey, list]) => ({
      dateKey,
      label: dateKey,
      entries: list,
    }));
}

/** #90 Offline File Integrity Check (real Web Crypto SHA-256) */
export async function computeBlobSha256Hex(blob: Blob): Promise<string> {
  if (typeof crypto === 'undefined' || !crypto.subtle) {
    throw new Error('SHA-256 Web Crypto API is unavailable in this browser context.');
  }
  const buffer = await blob.arrayBuffer();
  const digest = await crypto.subtle.digest('SHA-256', buffer);
  const bytes = new Uint8Array(digest);
  let hex = '';
  for (let i = 0; i < bytes.length; i++) {
    hex += bytes[i].toString(16).padStart(2, '0');
  }
  return hex;
}

export async function verifyOfflineRecordsIntegrity(
  records: OfflineMediaRecord[],
  prefs: Batch9LibraryPrefs,
): Promise<{
  updatedPrefs: Batch9LibraryPrefs;
  matched: number;
  recorded: number;
  mismatchedIds: string[];
}> {
  const nextHashes = { ...prefs.offlineHashes };
  let matched = 0;
  let recorded = 0;
  const mismatchedIds: string[] = [];

  for (const rec of records) {
    if (!rec.blob) continue;
    const hex = await computeBlobSha256Hex(rec.blob);
    const existing = nextHashes[rec.id];
    if (!existing) {
      nextHashes[rec.id] = {
        sha256: hex,
        sizeBytes: rec.sizeBytes,
        recordedAtMs: Date.now(),
      };
      recorded += 1;
    } else if (existing.sha256 === hex) {
      matched += 1;
    } else {
      mismatchedIds.push(rec.id);
    }
  }
  const updatedPrefs = { ...prefs, offlineHashes: nextHashes };
  saveBatch9Prefs(updatedPrefs);
  return { updatedPrefs, matched, recorded, mismatchedIds };
}
