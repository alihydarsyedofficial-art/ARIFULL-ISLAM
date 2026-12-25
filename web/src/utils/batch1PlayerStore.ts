import type { CSSProperties } from 'react';
import type { SubtitleCue } from '../shared/subtitles/parser';

export type AspectRatioMode = 'fit' | 'fill' | 'zoom' | '16:9';
export type DoubleTapSeekSec = 5 | 10 | 15 | 30;
/** 0 means infinite repeat */
export type RepeatTargetCount = 1 | 3 | 5 | 7 | 10 | 0;

export interface Batch1PlayerPrefs {
  doubleTapSeekSec: DoubleTapSeekSec;
  aspectMode: AspectRatioMode;
  repeatTarget: RepeatTargetCount;
  autoSkipSilence: boolean;
  colorBrightness: number; // 0.5 .. 1.5
  colorContrast: number; // 0.5 .. 1.5
  colorSaturation: number; // 0.0 .. 2.0
  autoplayCountdownEnabled: boolean;
}

export interface TimestampBookmark {
  id: string;
  videoId: string;
  videoTitle: string;
  timeSec: number;
  note: string;
  createdAt: number;
}

export interface DialogueMatch {
  cueId: string;
  timeSec: number;
  text: string;
  translatedText?: string;
}

const PREFS_KEY = 'tricka4if_b1_player_prefs_v1';
const BOOKMARKS_KEY = 'tricka4if_b1_bookmarks_v1';
const MAX_BOOKMARKS = 300;

export const DEFAULT_BATCH1_PREFS: Batch1PlayerPrefs = {
  doubleTapSeekSec: 10,
  aspectMode: 'fit',
  repeatTarget: 1,
  autoSkipSilence: false,
  colorBrightness: 1,
  colorContrast: 1,
  colorSaturation: 1,
  autoplayCountdownEnabled: false,
};

function clamp(num: number, min: number, max: number): number {
  if (!Number.isFinite(num)) return min;
  return Math.min(max, Math.max(min, num));
}

export function loadBatch1Prefs(): Batch1PlayerPrefs {
  try {
    const raw = window.localStorage.getItem(PREFS_KEY);
    if (!raw) return { ...DEFAULT_BATCH1_PREFS };
    const parsed = JSON.parse(raw) as Partial<Batch1PlayerPrefs>;
    const dt = Number(parsed.doubleTapSeekSec);
    const rep = Number(parsed.repeatTarget);
    const aspect = parsed.aspectMode;
    return {
      doubleTapSeekSec: dt === 5 || dt === 10 || dt === 15 || dt === 30 ? dt : 10,
      aspectMode:
        aspect === 'fit' || aspect === 'fill' || aspect === 'zoom' || aspect === '16:9'
          ? aspect
          : 'fit',
      repeatTarget:
        rep === 0 || rep === 1 || rep === 3 || rep === 5 || rep === 7 || rep === 10 ? rep : 1,
      autoSkipSilence: Boolean(parsed.autoSkipSilence),
      colorBrightness: clamp(Number(parsed.colorBrightness ?? 1), 0.5, 1.5),
      colorContrast: clamp(Number(parsed.colorContrast ?? 1), 0.5, 1.5),
      colorSaturation: clamp(Number(parsed.colorSaturation ?? 1), 0, 2),
      autoplayCountdownEnabled: Boolean(parsed.autoplayCountdownEnabled),
    };
  } catch {
    return { ...DEFAULT_BATCH1_PREFS };
  }
}

export function saveBatch1Prefs(prefs: Batch1PlayerPrefs): void {
  try {
    window.localStorage.setItem(PREFS_KEY, JSON.stringify(prefs));
  } catch {
    // ignore storage quota errors
  }
}

export function loadAllBookmarks(): TimestampBookmark[] {
  try {
    const raw = window.localStorage.getItem(BOOKMARKS_KEY);
    if (!raw) return [];
    const arr = JSON.parse(raw);
    if (!Array.isArray(arr)) return [];
    return arr
      .filter(
        (b): b is TimestampBookmark =>
          Boolean(b) &&
          typeof b.id === 'string' &&
          typeof b.videoId === 'string' &&
          typeof b.timeSec === 'number',
      )
      .sort((a, b) => a.timeSec - b.timeSec);
  } catch {
    return [];
  }
}

export function loadBookmarksForVideo(videoId: string): TimestampBookmark[] {
  return loadAllBookmarks()
    .filter((b) => b.videoId === videoId)
    .sort((a, b) => a.timeSec - b.timeSec);
}

export function addTimestampBookmark(
  videoId: string,
  videoTitle: string,
  timeSec: number,
  note: string,
): TimestampBookmark[] {
  const safeSec = Math.max(0, Math.floor(timeSec));
  const cleanNote = note.trim().slice(0, 140) || `Bookmark at ${formatTimestamp(safeSec)}`;
  const entry: TimestampBookmark = {
    id: `bm_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
    videoId,
    videoTitle: videoTitle.slice(0, 140),
    timeSec: safeSec,
    note: cleanNote,
    createdAt: Date.now(),
  };
  const all = [entry, ...loadAllBookmarks()].slice(0, MAX_BOOKMARKS);
  try {
    window.localStorage.setItem(BOOKMARKS_KEY, JSON.stringify(all));
  } catch {
    // ignore
  }
  return all.filter((b) => b.videoId === videoId).sort((a, b) => a.timeSec - b.timeSec);
}

export function removeTimestampBookmark(videoId: string, bookmarkId: string): TimestampBookmark[] {
  const all = loadAllBookmarks().filter((b) => b.id !== bookmarkId);
  try {
    window.localStorage.setItem(BOOKMARKS_KEY, JSON.stringify(all));
  } catch {
    // ignore
  }
  return all.filter((b) => b.videoId === videoId).sort((a, b) => a.timeSec - b.timeSec);
}

export function formatTimestamp(sec: number): string {
  const total = Math.max(0, Math.floor(sec));
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  if (h > 0) {
    return `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  }
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
}

export function resolveEndedRepeatAction(
  completedPlaysSoFar: number,
  target: RepeatTargetCount,
): 'repeat' | 'stop' | 'next' {
  if (target === 0) return 'repeat'; // infinite loop
  if (target === 1) return 'next'; // normal progression
  if (completedPlaysSoFar < target) return 'repeat';
  return 'stop'; // finished exact repeat count -> stop cleanly
}

export function computeVideoStageStyle(
  prefs: Batch1PlayerPrefs,
  pinchScale: number,
  gestureBrightness: number,
  fullBlur: boolean,
): CSSProperties {
  const scale = prefs.aspectMode === 'zoom' ? Math.max(1.25, pinchScale) : pinchScale;
  const objectFit: CSSProperties['objectFit'] =
    prefs.aspectMode === 'fill'
      ? 'fill'
      : prefs.aspectMode === 'zoom'
        ? 'cover'
        : 'contain';

  const effBrightness = clamp(prefs.colorBrightness * gestureBrightness, 0.2, 1.8);
  const filters: string[] = [];
  if (fullBlur) filters.push('blur(22px)');
  if (Math.abs(effBrightness - 1) > 0.01) filters.push(`brightness(${effBrightness.toFixed(2)})`);
  if (Math.abs(prefs.colorContrast - 1) > 0.01) {
    filters.push(`contrast(${prefs.colorContrast.toFixed(2)})`);
  }
  if (Math.abs(prefs.colorSaturation - 1) > 0.01) {
    filters.push(`saturate(${prefs.colorSaturation.toFixed(2)})`);
  }

  return {
    objectFit,
    aspectRatio: prefs.aspectMode === '16:9' ? '16 / 9' : undefined,
    transform: Math.abs(scale - 1) > 0.01 ? `scale(${scale.toFixed(3)})` : undefined,
    transformOrigin: 'center center',
    filter: filters.length > 0 ? filters.join(' ') : undefined,
  };
}

export function filterSubtitleCuesByQuery(
  cues: SubtitleCue[],
  query: string,
  translatedMap: Record<string, string>,
): DialogueMatch[] {
  const q = query.trim().toLowerCase();
  if (!q || cues.length === 0) return [];
  const matches: DialogueMatch[] = [];
  for (const cue of cues) {
    const tr = translatedMap[cue.id] || '';
    const origHit = cue.text.toLowerCase().includes(q);
    const trHit = tr ? tr.toLowerCase().includes(q) : false;
    if (origHit || trHit) {
      matches.push({
        cueId: cue.id,
        timeSec: Math.max(0, Math.floor(cue.startMs / 1000)),
        text: cue.text,
        translatedText: tr || undefined,
      });
      if (matches.length >= 25) break;
    }
  }
  return matches;
}

export function captureVideoFrameSnapshot(
  videoEl: HTMLVideoElement | null,
  videoTitle: string,
): Promise<{ ok: true; filename: string } | { ok: false; reason: string }> {
  return new Promise((resolve) => {
    if (!videoEl || videoEl.readyState < 2 || videoEl.videoWidth <= 0 || videoEl.videoHeight <= 0) {
      resolve({
        ok: false,
        reason: 'Direct video frame unavailable (embed or loading stream).',
      });
      return;
    }
    try {
      const canvas = document.createElement('canvas');
      canvas.width = videoEl.videoWidth;
      canvas.height = videoEl.videoHeight;
      const ctx = canvas.getContext('2d');
      if (!ctx) {
        resolve({ ok: false, reason: 'Canvas context unavailable.' });
        return;
      }
      ctx.drawImage(videoEl, 0, 0, canvas.width, canvas.height);
      const safeTitle = (videoTitle || 'snapshot')
        .replace(/[^a-zA-Z0-9_-]+/g, '_')
        .replace(/^_+|_+$/g, '')
        .slice(0, 42);
      const stamp = formatTimestamp(videoEl.currentTime).replace(/:/g, '-');
      const filename = `${safeTitle || 'frame'}_${stamp}.png`;
      canvas.toBlob((blob) => {
        if (!blob) {
          resolve({
            ok: false,
            reason: 'Frame blocked by stream CORS policy.',
          });
          return;
        }
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = filename;
        a.click();
        window.setTimeout(() => URL.revokeObjectURL(url), 1500);
        resolve({ ok: true, filename });
      }, 'image/png');
    } catch {
      resolve({
        ok: false,
        reason: 'Snapshot unavailable — stream is cross-origin protected.',
      });
    }
  });
}
