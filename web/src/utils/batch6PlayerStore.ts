export type RotationLockMode = 'AUTO' | 'PORTRAIT' | 'LANDSCAPE';

export interface Batch6PlayerPrefs {
  /** #51 Press-and-hold video surface for temporary 2x playback. */
  holdTo2xEnabled: boolean;
  /** #52 Custom sorted playback speed steps between 0.25x and 3.0x. */
  customSpeedSteps: number[];
  /** #53 Orientation preference (enforced on Android; honest note on Web/EXE). */
  rotationLock: RotationLockMode;
  /** #54 Show storyboard/direct preview thumbnail while scrubbing. */
  storyboardPreviewEnabled: boolean;
  /** #56 Auto-pause when tab/window hides ONLY if Background Play is OFF. */
  autoPauseOnTabHide: boolean;
  /** #57 Fine volume increment step (1 / 5 / 10 %). */
  volumeStepPct: 1 | 5 | 10;
  /** #60 Soft color-sampled ambient glow around the player container. */
  ambientGlowEnabled: boolean;
}

export interface TrackTrim {
  introSec: number;
  outroSec: number;
}

export interface ParsedChapter {
  title: string;
  startSec: number;
}

export interface AbClipBookmark {
  id: string;
  videoId: string;
  videoTitle: string;
  channel: string;
  thumbnailUrl: string;
  startSec: number;
  endSec: number;
  label: string;
  createdAt: number;
}

const PREFS_KEY = 'tricka4if_b6_player_prefs_v1';
const TRIMS_KEY = 'tricka4if_b6_track_trims_v1';
const CHAPTERS_KEY = 'tricka4if_b6_chapters_v1';
const CLIPS_KEY = 'tricka4if_b6_ab_clips_v1';

export const DEFAULT_SPEED_STEPS = [0.5, 0.75, 1, 1.25, 1.5, 2];
export const VOLUME_STEP_OPTIONS: Array<1 | 5 | 10> = [1, 5, 10];

export const DEFAULT_BATCH6_PREFS: Batch6PlayerPrefs = {
  holdTo2xEnabled: true,
  customSpeedSteps: [...DEFAULT_SPEED_STEPS],
  rotationLock: 'AUTO',
  storyboardPreviewEnabled: true,
  autoPauseOnTabHide: true,
  volumeStepPct: 5,
  ambientGlowEnabled: true,
};

export function normalizeSpeedSteps(steps: unknown): number[] {
  if (!Array.isArray(steps)) return [...DEFAULT_SPEED_STEPS];
  const cleaned = Array.from(
    new Set(
      steps
        .map((n) => Number(n))
        .filter((n) => Number.isFinite(n) && n >= 0.25 && n <= 3.0)
        .map((n) => Math.round(n * 100) / 100),
    ),
  ).sort((a, b) => a - b);
  return cleaned.length > 0 ? cleaned.slice(0, 12) : [...DEFAULT_SPEED_STEPS];
}

export function loadBatch6Prefs(): Batch6PlayerPrefs {
  try {
    const raw = window.localStorage.getItem(PREFS_KEY);
    if (!raw) return { ...DEFAULT_BATCH6_PREFS, customSpeedSteps: [...DEFAULT_SPEED_STEPS] };
    const p = JSON.parse(raw) as Partial<Batch6PlayerPrefs>;
    const rot: RotationLockMode =
      p.rotationLock === 'PORTRAIT' || p.rotationLock === 'LANDSCAPE' ? p.rotationLock : 'AUTO';
    const step: 1 | 5 | 10 =
      p.volumeStepPct === 1 || p.volumeStepPct === 10 ? p.volumeStepPct : 5;
    return {
      holdTo2xEnabled: p.holdTo2xEnabled !== false,
      customSpeedSteps: normalizeSpeedSteps(p.customSpeedSteps),
      rotationLock: rot,
      storyboardPreviewEnabled: p.storyboardPreviewEnabled !== false,
      autoPauseOnTabHide: p.autoPauseOnTabHide !== false,
      volumeStepPct: step,
      ambientGlowEnabled: p.ambientGlowEnabled !== false,
    };
  } catch {
    return { ...DEFAULT_BATCH6_PREFS, customSpeedSteps: [...DEFAULT_SPEED_STEPS] };
  }
}

export function saveBatch6Prefs(prefs: Batch6PlayerPrefs): Batch6PlayerPrefs {
  const normalized: Batch6PlayerPrefs = {
    ...prefs,
    customSpeedSteps: normalizeSpeedSteps(prefs.customSpeedSteps),
  };
  try {
    window.localStorage.setItem(PREFS_KEY, JSON.stringify(normalized));
  } catch {
    // ignore quota errors
  }
  return normalized;
}

function readJsonMap<T>(key: string): Record<string, T> {
  try {
    const raw = window.localStorage.getItem(key);
    if (!raw) return {};
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === 'object' && !Array.isArray(parsed)
      ? (parsed as Record<string, T>)
      : {};
  } catch {
    return {};
  }
}

function writeJsonMap<T>(key: string, map: Record<string, T>, maxEntries: number): void {
  try {
    const keys = Object.keys(map);
    if (keys.length > maxEntries) {
      for (const k of keys.slice(0, keys.length - maxEntries)) {
        delete map[k];
      }
    }
    window.localStorage.setItem(key, JSON.stringify(map));
  } catch {
    // ignore quota errors
  }
}

/** #55 Load per-video user-configured intro/outro trim seconds. */
export function loadTrackTrim(videoId: string): TrackTrim {
  if (!videoId) return { introSec: 0, outroSec: 0 };
  const map = readJsonMap<TrackTrim>(TRIMS_KEY);
  const found = map[videoId];
  if (!found) return { introSec: 0, outroSec: 0 };
  return {
    introSec: Math.max(0, Math.floor(Number(found.introSec) || 0)),
    outroSec: Math.max(0, Math.floor(Number(found.outroSec) || 0)),
  };
}

export function saveTrackTrim(videoId: string, trim: TrackTrim): TrackTrim {
  const safe: TrackTrim = {
    introSec: Math.max(0, Math.floor(Number(trim.introSec) || 0)),
    outroSec: Math.max(0, Math.floor(Number(trim.outroSec) || 0)),
  };
  if (!videoId) return safe;
  const map = readJsonMap<TrackTrim>(TRIMS_KEY);
  if (safe.introSec === 0 && safe.outroSec === 0) {
    delete map[videoId];
  } else {
    map[videoId] = safe;
  }
  writeJsonMap(TRIMS_KEY, map, 300);
  return safe;
}

/** #58 Parse real chapter timestamps (`0:00 Intro`, `1:23 - Topic`, `[01:02:03] End`). */
const CHAPTER_LINE_RE =
  /^\s*[\[\(]?(\d{1,2}):(\d{2})(?::(\d{2}))?[\]\)]?\s*[-–—:|•]?\s*(.{2,90}?)\s*$/;

export function parseChaptersText(raw: string | null | undefined): ParsedChapter[] {
  if (!raw || !raw.trim()) return [];
  const bySec = new Map<number, string>();
  for (const line of raw.split(/\r?\n/)) {
    const m = CHAPTER_LINE_RE.exec(line);
    if (!m) continue;
    const g1 = Number(m[1]);
    const g2 = Number(m[2]);
    const hasHours = Boolean(m[3]);
    const g3 = hasHours ? Number(m[3]) : 0;
    if (!Number.isFinite(g1) || !Number.isFinite(g2) || !Number.isFinite(g3)) continue;
    if (g2 >= 60 || (hasHours && g3 >= 60)) continue;
    const startSec = hasHours ? g1 * 3600 + g2 * 60 + g3 : g1 * 60 + g2;
    const title = m[4].trim().replace(/[-–—:]+$/, '').trim();
    if (title.length >= 2 && !bySec.has(startSec)) {
      bySec.set(startSec, title);
    }
  }
  const sorted = Array.from(bySec.entries())
    .sort((a, b) => a[0] - b[0])
    .map(([startSec, title]) => ({ title, startSec }));
  return sorted.length >= 2 ? sorted : [];
}

export function getActiveChapterIndex(chapters: ParsedChapter[], currentSec: number): number {
  if (!chapters.length) return -1;
  let idx = 0;
  for (let i = 0; i < chapters.length; i++) {
    if (currentSec >= chapters[i].startSec) idx = i;
    else break;
  }
  return idx;
}

export function loadSavedChaptersText(videoId: string): string {
  if (!videoId) return '';
  const map = readJsonMap<string>(CHAPTERS_KEY);
  return typeof map[videoId] === 'string' ? map[videoId] : '';
}

export function saveChaptersText(videoId: string, text: string): ParsedChapter[] {
  if (!videoId) return [];
  const map = readJsonMap<string>(CHAPTERS_KEY);
  const trimmed = text.trim();
  if (!trimmed) {
    delete map[videoId];
  } else {
    map[videoId] = trimmed.slice(0, 15000);
  }
  writeJsonMap(CHAPTERS_KEY, map, 120);
  return parseChaptersText(trimmed);
}

/** #59 Saved A–B loop clip bookmarks stored locally. */
export function loadAbClipBookmarks(videoId?: string): AbClipBookmark[] {
  try {
    const raw = window.localStorage.getItem(CLIPS_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    const list = parsed.filter(
      (x): x is AbClipBookmark =>
        Boolean(x && typeof x.id === 'string' && typeof x.videoId === 'string' && x.endSec > x.startSec),
    );
    return videoId ? list.filter((c) => c.videoId === videoId) : list;
  } catch {
    return [];
  }
}

export function addAbClipBookmark(
  entry: Omit<AbClipBookmark, 'id' | 'createdAt'>,
): AbClipBookmark[] {
  const startSec = Math.max(0, Math.floor(entry.startSec));
  const endSec = Math.max(startSec + 1, Math.floor(entry.endSec));
  const next: AbClipBookmark = {
    ...entry,
    startSec,
    endSec,
    label: entry.label.trim() || `Clip ${formatClock(startSec)}–${formatClock(endSec)}`,
    id: `clip_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
    createdAt: Date.now(),
  };
  const all = [next, ...loadAbClipBookmarks()].slice(0, 150);
  try {
    window.localStorage.setItem(CLIPS_KEY, JSON.stringify(all));
  } catch {
    // ignore quota errors
  }
  return all;
}

export function removeAbClipBookmark(id: string): AbClipBookmark[] {
  const next = loadAbClipBookmarks().filter((c) => c.id !== id);
  try {
    window.localStorage.setItem(CLIPS_KEY, JSON.stringify(next));
  } catch {
    // ignore quota errors
  }
  return next;
}

export function formatClock(totalSec: number): string {
  const s = Math.max(0, Math.floor(Number(totalSec) || 0));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = s % 60;
  if (h > 0) return `${h}:${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
  return `${m}:${String(sec).padStart(2, '0')}`;
}

/**
 * #60 Sample real average dominant RGB from a direct CORS-safe video element.
 * Returns null if the canvas is tainted or video is not ready.
 */
export function sampleAmbientRgbFromVideo(
  video: HTMLVideoElement | null,
  scratchCanvas: HTMLCanvasElement,
): string | null {
  if (!video || video.readyState < 2 || video.videoWidth < 8 || video.videoHeight < 8) {
    return null;
  }
  try {
    scratchCanvas.width = 16;
    scratchCanvas.height = 16;
    const ctx = scratchCanvas.getContext('2d', { willReadFrequently: true });
    if (!ctx) return null;
    ctx.drawImage(video, 0, 0, 16, 16);
    const data = ctx.getImageData(0, 0, 16, 16).data;
    let r = 0;
    let g = 0;
    let b = 0;
    let count = 0;
    for (let i = 0; i < data.length; i += 4) {
      const a = data[i + 3];
      if (a < 128) continue;
      // Bias slightly toward vivid pixels so ambient glow stays rich, not flat grey
      const pr = data[i];
      const pg = data[i + 1];
      const pb = data[i + 2];
      const maxC = Math.max(pr, pg, pb);
      const minC = Math.min(pr, pg, pb);
      const weight = 1 + (maxC - minC) / 96;
      r += pr * weight;
      g += pg * weight;
      b += pb * weight;
      count += weight;
    }
    if (count <= 0) return null;
    const rr = Math.min(230, Math.max(24, Math.round(r / count)));
    const gg = Math.min(230, Math.max(20, Math.round(g / count)));
    const bb = Math.min(240, Math.max(28, Math.round(b / count)));
    return `${rr}, ${gg}, ${bb}`;
  } catch {
    return null;
  }
}

/**
 * #60 Sample ambient RGB from a CORS-enabled thumbnail URL (runs once per video).
 */
export function sampleAmbientRgbFromThumbnail(url: string): Promise<string | null> {
  return new Promise((resolve) => {
    if (!url || !/^https?:\/\//i.test(url)) {
      resolve(null);
      return;
    }
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => {
      try {
        const c = document.createElement('canvas');
        c.width = 16;
        c.height = 16;
        const ctx = c.getContext('2d', { willReadFrequently: true });
        if (!ctx) {
          resolve(null);
          return;
        }
        ctx.drawImage(img, 0, 0, 16, 16);
        const data = ctx.getImageData(0, 0, 16, 16).data;
        let r = 0;
        let g = 0;
        let b = 0;
        let count = 0;
        for (let i = 0; i < data.length; i += 4) {
          r += data[i];
          g += data[i + 1];
          b += data[i + 2];
          count += 1;
        }
        if (!count) {
          resolve(null);
          return;
        }
        resolve(
          `${Math.min(220, Math.max(28, Math.round(r / count)))}, ${Math.min(220, Math.max(22, Math.round(g / count)))}, ${Math.min(230, Math.max(32, Math.round(b / count)))}`,
        );
      } catch {
        resolve(null);
      }
    };
    img.onerror = () => resolve(null);
    img.src = url;
  });
}
