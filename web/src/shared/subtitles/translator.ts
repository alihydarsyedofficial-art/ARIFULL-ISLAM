/**
 * Two-tier on-the-fly subtitle translator:
 * - Tier 1: Browser built-in Chromium Translator API (`self.Translator`) when available (zero latency, free, private)
 * - Tier 2: Cloudflare Worker `/api/subtitles/translate` (Workers AI / MyMemory / LibreTranslate + Edge Cache)
 * Windowed translation around current playback timestamp + IndexedDB cache for instant reuse.
 */

import { resolveWorkerApiUrl } from '../../config/endpoints';
import { sanitizeCueText, type SubtitleCue } from './parser';

const DB_NAME = 'tricka4if_sub_cache_v1';
const STORE_NAME = 'translations';

interface BrowserTranslatorInstance {
  translate: (text: string) => Promise<string>;
}

interface BrowserTranslatorGlobal {
  create?: (opts: { sourceLanguage: string; targetLanguage: string }) => Promise<BrowserTranslatorInstance>;
}

function openSubCacheDb(): Promise<IDBDatabase | null> {
  if (typeof indexedDB === 'undefined') return Promise.resolve(null);
  return new Promise((resolve) => {
    try {
      const req = indexedDB.open(DB_NAME, 1);
      req.onupgradeneeded = () => {
        if (!req.result.objectStoreNames.contains(STORE_NAME)) {
          req.result.createObjectStore(STORE_NAME);
        }
      };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => resolve(null);
    } catch {
      resolve(null);
    }
  });
}

async function readCachedMap(cacheKey: string): Promise<Record<string, string> | null> {
  const db = await openSubCacheDb();
  if (!db) return null;
  try {
    return await new Promise((resolve) => {
      const tx = db.transaction(STORE_NAME, 'readonly');
      const req = tx.objectStore(STORE_NAME).get(cacheKey);
      req.onsuccess = () => resolve((req.result as Record<string, string>) || null);
      req.onerror = () => resolve(null);
    });
  } finally {
    db.close();
  }
}

async function writeCachedMap(cacheKey: string, map: Record<string, string>): Promise<void> {
  const db = await openSubCacheDb();
  if (!db) return;
  try {
    await new Promise<void>((resolve) => {
      const tx = db.transaction(STORE_NAME, 'readwrite');
      tx.objectStore(STORE_NAME).put(map, cacheKey);
      tx.oncomplete = () => resolve();
      tx.onerror = () => resolve();
    });
  } finally {
    db.close();
  }
}

export interface SubtitleTrackInfo {
  lang: string;
  name: string;
  isAuto: boolean;
}

export interface SubtitleLoadResult {
  available: boolean;
  message: string;
  tracks: SubtitleTrackInfo[];
  activeLang: string;
  cues: SubtitleCue[];
}

export async function fetchVideoSubtitles(
  videoId: string,
  lang = '',
  signal?: AbortSignal,
): Promise<SubtitleLoadResult> {
  const qs = new URLSearchParams({ v: videoId });
  if (lang) qs.set('lang', lang);
  const url = resolveWorkerApiUrl(`/api/subtitles/tracks?${qs.toString()}`);
  try {
    const res = await fetch(url, { signal, headers: { Accept: 'application/json' } });
    if (!res.ok) {
      return {
        available: false,
        message: 'No captions available for this video.',
        tracks: [],
        activeLang: '',
        cues: [],
      };
    }
    const data = await res.json();
    const rawCues = Array.isArray(data?.cues) ? data.cues : [];
    const cues: SubtitleCue[] = rawCues.map((c: Record<string, unknown>, i: number) => ({
      id: `cue_${i}`,
      startMs: Number(c.startMs || 0),
      endMs: Number(c.endMs || 2500),
      text: sanitizeCueText(String(c.text || '')),
    }));
    return {
      available: Boolean(data?.available && cues.length > 0),
      message: cues.length > 0 ? '' : String(data?.message || 'No captions available for this video.'),
      tracks: Array.isArray(data?.tracks) ? data.tracks : [],
      activeLang: String(data?.activeLang || ''),
      cues,
    };
  } catch {
    return {
      available: false,
      message: 'No captions available for this video.',
      tracks: [],
      activeLang: '',
      cues: [],
    };
  }
}

export async function translateCueWindow(params: {
  videoId: string;
  sourceLang: string;
  targetLang: string;
  cues: SubtitleCue[];
  currentTimeMs: number;
  windowSize?: number;
  signal?: AbortSignal;
}): Promise<{ translatedMap: Record<string, string>; provider: string }> {
  const { videoId, sourceLang, targetLang, cues, currentTimeMs, signal } = params;
  const windowSize = Math.max(5, Math.min(30, params.windowSize ?? 18));
  if (!cues.length || !targetLang || sourceLang.slice(0, 2) === targetLang.slice(0, 2)) {
    return { translatedMap: {}, provider: 'source' };
  }

  const cacheKey = `${videoId}:${sourceLang.slice(0, 2)}->${targetLang.slice(0, 2)}`;
  const existing = (await readCachedMap(cacheKey)) || {};

  // Pick cues starting near current playback time that aren't cached yet
  const startIdx = Math.max(
    0,
    cues.findIndex((c) => c.endMs >= currentTimeMs),
  );
  const windowCues = cues
    .slice(startIdx, startIdx + windowSize)
    .filter((c) => c.text && !existing[c.id]);

  if (!windowCues.length) {
    return { translatedMap: existing, provider: 'indexeddb-cache' };
  }

  // Tier 1: Built-in Chromium Translator API (on-device, instant, free)
  const win = typeof self !== 'undefined' ? (self as unknown as { Translator?: BrowserTranslatorGlobal }) : null;
  if (win?.Translator?.create) {
    try {
      const translator = await win.Translator.create({
        sourceLanguage: sourceLang.slice(0, 2),
        targetLanguage: targetLang.slice(0, 2),
      });
      const updated = { ...existing };
      for (const cue of windowCues) {
        if (signal?.aborted) break;
        const t = await translator.translate(cue.text);
        updated[cue.id] = sanitizeCueText(t || cue.text);
      }
      await writeCachedMap(cacheKey, updated);
      return { translatedMap: updated, provider: 'browser-translator-api' };
    } catch {
      // Fall through cleanly to Tier 2 Worker API
    }
  }

  // Tier 2: Cloudflare Worker translation chain (when Worker URL is configured)
  const endpoint = resolveWorkerApiUrl('/api/subtitles/translate');
  if (endpoint) {
    try {
      const res = await fetch(endpoint, {
        method: 'POST',
        signal,
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        body: JSON.stringify({
          sourceLang: sourceLang.slice(0, 2),
          targetLang: targetLang.slice(0, 2),
          cues: windowCues.map((c) => ({ id: c.id, text: c.text })),
        }),
      });
      if (res.ok) {
        const data = await res.json();
        const updated = { ...existing };
        const rows = Array.isArray(data?.translations) ? data.translations : [];
        let added = 0;
        for (const row of rows) {
          if (row?.id && row?.text && !row?.untranslated) {
            updated[String(row.id)] = sanitizeCueText(String(row.text));
            added += 1;
          }
        }
        if (added > 0) {
          await writeCachedMap(cacheKey, updated);
          return { translatedMap: updated, provider: String(data?.provider || 'worker') };
        }
      }
    } catch {
      // Fall through cleanly to Tier 3 free keyless MyMemory chunk fallback
    }
  }

  // Tier 3: Free keyless chunked MyMemory REST API (works without Worker or API keys)
  try {
    const src = sourceLang.slice(0, 2) || 'en';
    const dst = targetLang.slice(0, 2);
    const updated = { ...existing };
    const batchSize = 3;
    let translatedAny = false;
    for (let i = 0; i < windowCues.length; i += batchSize) {
      if (signal?.aborted) break;
      const slice = windowCues.slice(i, i + batchSize);
      await Promise.all(
        slice.map(async (cue) => {
          const text = sanitizeCueText(cue.text).slice(0, 420);
          if (!text) return;
          try {
            const url = `https://api.mymemory.translated.net/get?q=${encodeURIComponent(text)}&langpair=${encodeURIComponent(`${src}|${dst}`)}`;
            const res = await fetch(url, { signal, headers: { Accept: 'application/json' } });
            if (!res.ok) return;
            const json = await res.json();
            const raw = String(json?.responseData?.translatedText || '').trim();
            if (raw && !/MYMEMORY WARNING/i.test(raw)) {
              updated[cue.id] = sanitizeCueText(raw);
              translatedAny = true;
            }
          } catch {
            // keep cue untranslated on transient error
          }
        }),
      );
    }
    if (translatedAny) {
      await writeCachedMap(cacheKey, updated);
      return { translatedMap: updated, provider: 'mymemory-free' };
    }
  } catch {
    // ignore
  }
  return { translatedMap: existing, provider: 'unavailable' };
}

export const SUPPORTED_SUBTITLE_LANGUAGES: Array<{ code: string; label: string }> = [
  { code: 'off', label: 'Off' },
  { code: 'en', label: 'English' },
  { code: 'bn', label: 'বাংলা (Bangla)' },
  { code: 'hi', label: 'हिन्दी (Hindi)' },
  { code: 'ur', label: 'اردو (Urdu)' },
  { code: 'ar', label: 'العربية (Arabic)' },
  { code: 'es', label: 'Español (Spanish)' },
  { code: 'fr', label: 'Français (French)' },
  { code: 'pt', label: 'Português (Portuguese)' },
  { code: 'id', label: 'Bahasa Indonesia' },
];
