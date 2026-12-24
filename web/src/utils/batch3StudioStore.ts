import type { MediaItem } from '../types';
import type { SubtitleCue } from '../shared/subtitles/parser';

export type SubtitleVerticalPos = 'bottom' | 'lower_mid' | 'top';
export type AutoHideDelaySec = 2 | 4 | 6 | 0; // 0 = Never

export interface SmartCategory {
  id: string;
  label: string;
  keywords: string[];
}

export interface ContinueWatchingEntry {
  media: MediaItem;
  positionSec: number;
  durationSec: number;
  updatedAtMs: number;
}

export interface SeriesEpisodeGroup {
  key: string;
  seriesTitle: string;
  episodes: Array<{ item: MediaItem; episodeNum: number }>;
}

export interface Batch3PlayerPrefs {
  subtitleFontSize: number; // 12..28
  subtitleColor: string; // #FFFFFF | #FDE047 | #67E8F9 | #86EFAC
  subtitleBgOpacity: number; // 0..0.9
  subtitlePosition: SubtitleVerticalPos;
  nightDimmerPct: number; // 0..75
  warmTintPct: number; // 0..45
  autoHideDelaySec: AutoHideDelaySec;
}

export interface Batch3FeedPrefs {
  smartCategories: SmartCategory[];
  blockedChannels: string[];
  blockedKeywords: string[];
  seriesGroupingEnabled: boolean;
  searchHistoryPaused: boolean;
  searchHistory: string[];
}

export const SUBTITLE_COLOR_PRESETS = [
  { id: 'white', label: 'White', hex: '#FFFFFF' },
  { id: 'yellow', label: 'Yellow', hex: '#FDE047' },
  { id: 'cyan', label: 'Cyan', hex: '#67E8F9' },
  { id: 'green', label: 'Green', hex: '#86EFAC' },
] as const;

export const AUTO_HIDE_OPTIONS: AutoHideDelaySec[] = [2, 4, 6, 0];

export const DEFAULT_BATCH3_PLAYER_PREFS: Batch3PlayerPrefs = {
  subtitleFontSize: 14,
  subtitleColor: '#FFFFFF',
  subtitleBgOpacity: 0.72,
  subtitlePosition: 'bottom',
  nightDimmerPct: 0,
  warmTintPct: 0,
  autoHideDelaySec: 4,
};

export const DEFAULT_BATCH3_FEED_PREFS: Batch3FeedPrefs = {
  smartCategories: [],
  blockedChannels: [],
  blockedKeywords: [],
  seriesGroupingEnabled: false,
  searchHistoryPaused: false,
  searchHistory: [],
};

const PLAYER_PREFS_KEY = 'tricka4if_b3_player_prefs_v1';
const FEED_PREFS_KEY = 'tricka4if_b3_feed_prefs_v1';
const CONTINUE_WATCH_KEY = 'tricka4if_b3_continue_watching_v1';
const MAX_CONTINUE_ITEMS = 24;
const MAX_SEARCH_HISTORY = 30;

function clamp(val: number, min: number, max: number, fallback: number): number {
  if (!Number.isFinite(val)) return fallback;
  return Math.max(min, Math.min(max, val));
}

export function loadBatch3PlayerPrefs(): Batch3PlayerPrefs {
  try {
    const raw = window.localStorage.getItem(PLAYER_PREFS_KEY);
    if (!raw) return { ...DEFAULT_BATCH3_PLAYER_PREFS };
    const p = JSON.parse(raw) as Partial<Batch3PlayerPrefs>;
    const allowedColors = SUBTITLE_COLOR_PRESETS.map((c) => c.hex);
    const pos: SubtitleVerticalPos =
      p.subtitlePosition === 'top' || p.subtitlePosition === 'lower_mid' ? p.subtitlePosition : 'bottom';
    const rawHide = Number(p.autoHideDelaySec);
    const autoHide: AutoHideDelaySec =
      rawHide === 2 || rawHide === 4 || rawHide === 6 || rawHide === 0 ? rawHide : 4;
    return {
      subtitleFontSize: clamp(Number(p.subtitleFontSize), 12, 28, 14),
      subtitleColor: allowedColors.includes(p.subtitleColor as (typeof allowedColors)[number])
        ? String(p.subtitleColor)
        : '#FFFFFF',
      subtitleBgOpacity: clamp(Number(p.subtitleBgOpacity), 0, 0.9, 0.72),
      subtitlePosition: pos,
      nightDimmerPct: clamp(Number(p.nightDimmerPct), 0, 75, 0),
      warmTintPct: clamp(Number(p.warmTintPct), 0, 45, 0),
      autoHideDelaySec: autoHide,
    };
  } catch {
    return { ...DEFAULT_BATCH3_PLAYER_PREFS };
  }
}

export function saveBatch3PlayerPrefs(prefs: Batch3PlayerPrefs): void {
  try {
    window.localStorage.setItem(PLAYER_PREFS_KEY, JSON.stringify(prefs));
  } catch {
    // ignore storage quota
  }
}

export function loadBatch3FeedPrefs(): Batch3FeedPrefs {
  try {
    const raw = window.localStorage.getItem(FEED_PREFS_KEY);
    if (!raw) return { ...DEFAULT_BATCH3_FEED_PREFS };
    const p = JSON.parse(raw) as Partial<Batch3FeedPrefs>;
    return {
      smartCategories: Array.isArray(p.smartCategories)
        ? p.smartCategories
            .filter(
              (c): c is SmartCategory =>
                Boolean(c && typeof c.id === 'string' && typeof c.label === 'string' && Array.isArray(c.keywords)),
            )
            .slice(0, 20)
        : [],
      blockedChannels: Array.isArray(p.blockedChannels)
        ? p.blockedChannels.map((s) => String(s).trim()).filter(Boolean).slice(0, 100)
        : [],
      blockedKeywords: Array.isArray(p.blockedKeywords)
        ? p.blockedKeywords.map((s) => String(s).trim()).filter(Boolean).slice(0, 100)
        : [],
      seriesGroupingEnabled: Boolean(p.seriesGroupingEnabled),
      searchHistoryPaused: Boolean(p.searchHistoryPaused),
      searchHistory: Array.isArray(p.searchHistory)
        ? p.searchHistory.map((s) => String(s).trim()).filter(Boolean).slice(0, MAX_SEARCH_HISTORY)
        : [],
    };
  } catch {
    return { ...DEFAULT_BATCH3_FEED_PREFS };
  }
}

export function saveBatch3FeedPrefs(prefs: Batch3FeedPrefs): void {
  try {
    window.localStorage.setItem(FEED_PREFS_KEY, JSON.stringify(prefs));
  } catch {
    // ignore
  }
}

export function loadContinueWatching(): ContinueWatchingEntry[] {
  try {
    const raw = window.localStorage.getItem(CONTINUE_WATCH_KEY);
    if (!raw) return [];
    const arr = JSON.parse(raw);
    if (!Array.isArray(arr)) return [];
    return arr
      .filter(
        (e): e is ContinueWatchingEntry =>
          Boolean(
            e &&
              e.media &&
              typeof e.media.id === 'string' &&
              Number.isFinite(Number(e.positionSec)) &&
              Number(e.positionSec) >= 5,
          ),
      )
      .sort((a, b) => (b.updatedAtMs || 0) - (a.updatedAtMs || 0))
      .slice(0, MAX_CONTINUE_ITEMS);
  } catch {
    return [];
  }
}

export function recordContinueWatching(
  media: MediaItem,
  positionSec: number,
  durationSec: number,
): ContinueWatchingEntry[] {
  const safePos = Math.floor(Math.max(0, positionSec));
  const safeDur = Math.floor(Math.max(0, durationSec));
  const existing = loadContinueWatching().filter((e) => e.media.id !== media.id);
  // Remove if finished (>= 95%) or barely started (< 10s)
  const isFinished = safeDur > 20 && safePos >= safeDur * 0.95;
  const next =
    isFinished || safePos < 10
      ? existing
      : [
          {
            media: { ...media, startSec: safePos },
            positionSec: safePos,
            durationSec: safeDur,
            updatedAtMs: Date.now(),
          },
          ...existing,
        ].slice(0, MAX_CONTINUE_ITEMS);
  try {
    window.localStorage.setItem(CONTINUE_WATCH_KEY, JSON.stringify(next));
  } catch {
    // ignore
  }
  return next;
}

export function removeContinueWatching(videoId: string): ContinueWatchingEntry[] {
  const next = loadContinueWatching().filter((e) => e.media.id !== videoId);
  try {
    window.localStorage.setItem(CONTINUE_WATCH_KEY, JSON.stringify(next));
  } catch {
    // ignore
  }
  return next;
}

function formatCueTime(ms: number, sep: ',' | '.'): string {
  const safe = Math.max(0, Math.round(ms));
  const hrs = Math.floor(safe / 3600000);
  const mins = Math.floor((safe % 3600000) / 60000);
  const secs = Math.floor((safe % 60000) / 1000);
  const millis = safe % 1000;
  return `${String(hrs).padStart(2, '0')}:${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}${sep}${String(millis).padStart(3, '0')}`;
}

export function buildSrtContent(
  cues: SubtitleCue[],
  translatedMap: Record<string, string>,
  bilingual: boolean,
): string {
  return cues
    .map((cue, idx) => {
      const tr = (translatedMap[cue.id] || '').trim();
      const orig = (cue.text || '').trim();
      const body = bilingual && tr && tr !== orig ? `${orig}\n${tr}` : tr || orig;
      return `${idx + 1}\n${formatCueTime(cue.startMs, ',')} --> ${formatCueTime(cue.endMs, ',')}\n${body}`;
    })
    .join('\n\n');
}

export function buildVttContent(
  cues: SubtitleCue[],
  translatedMap: Record<string, string>,
  bilingual: boolean,
): string {
  const blocks = cues.map((cue) => {
    const tr = (translatedMap[cue.id] || '').trim();
    const orig = (cue.text || '').trim();
    const body = bilingual && tr && tr !== orig ? `${orig}\n${tr}` : tr || orig;
    return `${formatCueTime(cue.startMs, '.')} --> ${formatCueTime(cue.endMs, '.')}\n${body}`;
  });
  return `WEBVTT\n\n${blocks.join('\n\n')}\n`;
}

export function downloadSubtitleFile(
  videoTitle: string,
  format: 'srt' | 'vtt',
  cues: SubtitleCue[],
  translatedMap: Record<string, string>,
  bilingual: boolean,
): { ok: boolean; filename?: string; reason?: string } {
  if (!cues.length) {
    return { ok: false, reason: 'Load captions first to export subtitles.' };
  }
  try {
    const content =
      format === 'srt'
        ? buildSrtContent(cues, translatedMap, bilingual)
        : buildVttContent(cues, translatedMap, bilingual);
    const safeName = videoTitle
      .replace(/[^a-zA-Z0-9_-]+/g, '_')
      .replace(/^_+|_+$/g, '')
      .slice(0, 42) || 'subtitles';
    const filename = `${safeName}.${format}`;
    const mime = format === 'srt' ? 'application/x-subrip;charset=utf-8' : 'text/vtt;charset=utf-8';
    const blob = new Blob([content], { type: mime });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    window.setTimeout(() => URL.revokeObjectURL(url), 1500);
    return { ok: true, filename };
  } catch {
    return { ok: false, reason: 'Browser blocked subtitle file download.' };
  }
}

export function filterOutBlockedItems(items: MediaItem[], prefs: Batch3FeedPrefs): MediaItem[] {
  const chBlock = prefs.blockedChannels.map((c) => c.toLowerCase()).filter(Boolean);
  const kwBlock = prefs.blockedKeywords.map((k) => k.toLowerCase()).filter(Boolean);
  if (!chBlock.length && !kwBlock.length) return items;
  return items.filter((item) => {
    const ch = (item.channel || '').toLowerCase();
    const title = (item.title || '').toLowerCase();
    if (chBlock.some((b) => ch.includes(b))) return false;
    if (kwBlock.some((k) => title.includes(k) || ch.includes(k))) return false;
    return true;
  });
}

export function filterBySmartCategory(
  items: MediaItem[],
  category: SmartCategory | null,
): MediaItem[] {
  if (!category || !category.keywords.length) return items;
  const kws = category.keywords.map((k) => k.toLowerCase().trim()).filter(Boolean);
  if (!kws.length) return items;
  return items.filter((item) => {
    const hay = `${item.title || ''} ${item.channel || ''} ${item.category || ''}`.toLowerCase();
    return kws.some((k) => hay.includes(k));
  });
}

const EPISODE_REGEX =
  /(?:episode|ep\.?|part|পর্ব|s\d+\s*e)\s*[-:#.]?\s*(\d{1,4})/i;

export function groupSeriesEpisodes(items: MediaItem[]): SeriesEpisodeGroup[] {
  const buckets = new Map<string, SeriesEpisodeGroup>();
  for (const item of items) {
    const title = (item.title || '').trim();
    const match = EPISODE_REGEX.exec(title);
    if (!match) continue;
    const epNum = Number.parseInt(match[1], 10);
    if (!Number.isFinite(epNum) || epNum <= 0) continue;
    const prefix = title
      .slice(0, match.index)
      .replace(/[\s\-|:\u2013\u2014[\]()]+$/g, '')
      .trim();
    const baseTitle = prefix.length >= 2 ? prefix : (item.channel || '').trim();
    if (baseTitle.length < 2) continue;
    const key = baseTitle.toLowerCase().replace(/\s+/g, ' ');
    const existing = buckets.get(key);
    if (existing) {
      if (!existing.episodes.some((e) => e.item.id === item.id)) {
        existing.episodes.push({ item, episodeNum: epNum });
      }
    } else {
      buckets.set(key, {
        key,
        seriesTitle: baseTitle,
        episodes: [{ item, episodeNum: epNum }],
      });
    }
  }
  return Array.from(buckets.values())
    .filter((g) => g.episodes.length >= 2)
    .map((g) => ({
      ...g,
      episodes: g.episodes.sort((a, b) => a.episodeNum - b.episodeNum),
    }))
    .sort((a, b) => b.episodes.length - a.episodes.length);
}

export function addSearchHistoryEntry(prefs: Batch3FeedPrefs, query: string): Batch3FeedPrefs {
  const q = query.trim();
  if (!q || prefs.searchHistoryPaused) return prefs;
  const deduped = [
    q,
    ...prefs.searchHistory.filter((item) => item.toLowerCase() !== q.toLowerCase()),
  ].slice(0, MAX_SEARCH_HISTORY);
  const next = { ...prefs, searchHistory: deduped };
  saveBatch3FeedPrefs(next);
  return next;
}

export function deleteSearchHistoryEntry(prefs: Batch3FeedPrefs, query: string): Batch3FeedPrefs {
  const next = {
    ...prefs,
    searchHistory: prefs.searchHistory.filter((item) => item !== query),
  };
  saveBatch3FeedPrefs(next);
  return next;
}

export function clearSearchHistory(prefs: Batch3FeedPrefs): Batch3FeedPrefs {
  const next = { ...prefs, searchHistory: [] };
  saveBatch3FeedPrefs(next);
  return next;
}
