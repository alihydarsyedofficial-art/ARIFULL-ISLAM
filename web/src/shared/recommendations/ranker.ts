/**
 * Client-side recommendation ranking engine with:
 * - Weighted token Jaccard / TF-IDF-lite similarity
 * - Zone / category affinity tracking
 * - Completion (>60%) reward & quick-skip (<15%) penalty
 * - Exponential recency decay
 * - Watched suppression
 * - Creator diversity cap (max 2 consecutive videos from same creator)
 * - Cold-start balanced fallback
 * - Bounded IndexedDB watch-history ring buffer (max 300 entries)
 */

export interface RankableVideo {
  id: string;
  title: string;
  channel?: string;
  author?: string;
  zone?: string;
  category?: string;
  views?: number;
  publishedMs?: number;
  durationSec?: number;
}

export interface WatchSignalEntry {
  videoId: string;
  title: string;
  channel: string;
  zone: string;
  completionRatio: number; // 0..1
  skippedEarly: boolean;
  watchedAtMs: number;
}

const DB_NAME = 'tricka4if_recs_v1';
const STORE_NAME = 'history';
const MAX_HISTORY_ENTRIES = 300;
const HALF_LIFE_MS = 7 * 24 * 60 * 60 * 1000; // 7-day recency decay
const STOP_WORDS = new Set([
  'the', 'and', 'for', 'with', 'that', 'this', 'from', 'your', 'about', 'official',
  'video', 'full', 'new', 'hd', '4k', 'live', 'music', 'song', 'episode', 'part',
]);

function openHistoryDb(): Promise<IDBDatabase | null> {
  if (typeof indexedDB === 'undefined') return Promise.resolve(null);
  return new Promise((resolve) => {
    try {
      const req = indexedDB.open(DB_NAME, 1);
      req.onupgradeneeded = () => {
        const db = req.result;
        if (!db.objectStoreNames.contains(STORE_NAME)) {
          const store = db.createObjectStore(STORE_NAME, { keyPath: 'videoId' });
          store.createIndex('watchedAtMs', 'watchedAtMs', { unique: false });
        }
      };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => resolve(null);
    } catch {
      resolve(null);
    }
  });
}

export async function recordWatchSignal(entry: WatchSignalEntry): Promise<void> {
  const db = await openHistoryDb();
  if (!db) return;
  try {
    await new Promise<void>((resolve) => {
      const tx = db.transaction(STORE_NAME, 'readwrite');
      const store = tx.objectStore(STORE_NAME);
      store.put({
        ...entry,
        completionRatio: Math.max(0, Math.min(1, entry.completionRatio)),
        watchedAtMs: entry.watchedAtMs || Date.now(),
      });
      tx.oncomplete = () => resolve();
      tx.onerror = () => resolve();
    });
    // Trim ring buffer if > MAX_HISTORY_ENTRIES
    const all = await loadWatchHistory();
    if (all.length > MAX_HISTORY_ENTRIES) {
      const toDrop = all.slice(MAX_HISTORY_ENTRIES);
      const tx = db.transaction(STORE_NAME, 'readwrite');
      const store = tx.objectStore(STORE_NAME);
      for (const old of toDrop) store.delete(old.videoId);
    }
  } finally {
    db.close();
  }
}

export async function loadWatchHistory(): Promise<WatchSignalEntry[]> {
  const db = await openHistoryDb();
  if (!db) return [];
  try {
    return await new Promise<WatchSignalEntry[]>((resolve) => {
      const tx = db.transaction(STORE_NAME, 'readonly');
      const req = tx.objectStore(STORE_NAME).getAll();
      req.onsuccess = () => {
        const rows = Array.isArray(req.result) ? (req.result as WatchSignalEntry[]) : [];
        rows.sort((a, b) => (b.watchedAtMs || 0) - (a.watchedAtMs || 0));
        resolve(rows);
      };
      req.onerror = () => resolve([]);
    });
  } finally {
    db.close();
  }
}

function tokenize(text: string): Set<string> {
  const out = new Set<string>();
  const words = String(text || '')
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, ' ')
    .split(/\s+/);
  for (const w of words) {
    if (w.length >= 3 && !STOP_WORDS.has(w)) out.add(w);
  }
  return out;
}

function jaccard(a: Set<string>, b: Set<string>): number {
  if (a.size === 0 || b.size === 0) return 0;
  let inter = 0;
  for (const tok of a) {
    if (b.has(tok)) inter += 1;
  }
  const union = a.size + b.size - inter;
  return union > 0 ? inter / union : 0;
}

function normalizeCreator(v: RankableVideo): string {
  return String(v.channel || v.author || 'unknown').trim().toLowerCase();
}

export function rankRecommendations<T extends RankableVideo>(
  candidates: T[],
  history: WatchSignalEntry[],
  options: { activeZone?: string; maxConsecutiveCreator?: number; nowMs?: number } = {},
): T[] {
  if (!Array.isArray(candidates) || candidates.length === 0) return [];
  const nowMs = options.nowMs || Date.now();
  const maxConsec = Math.max(1, options.maxConsecutiveCreator ?? 2);
  const activeZone = String(options.activeZone || '').trim().toLowerCase();

  // Deduplicate by video id
  const uniqueMap = new Map<string, T>();
  for (const item of candidates) {
    if (item?.id && !uniqueMap.has(item.id)) uniqueMap.set(item.id, item);
  }
  const pool = Array.from(uniqueMap.values());

  // Cold start fallback: balanced ordering with creator diversity cap
  if (!history.length) {
    return applyCreatorDiversityCap(pool, maxConsec);
  }

  const watchedIds = new Set<string>();
  const zoneWeights = new Map<string, number>();
  const creatorWeights = new Map<string, number>();
  const positiveTokenSets: Array<{ tokens: Set<string>; weight: number }> = [];

  for (const entry of history) {
    watchedIds.add(entry.videoId);
    const ageMs = Math.max(0, nowMs - (entry.watchedAtMs || nowMs));
    const decay = Math.pow(0.5, ageMs / HALF_LIFE_MS);

    let engagement = 0.2;
    if (entry.completionRatio >= 0.6) engagement = 1.0;
    else if (entry.completionRatio >= 0.3) engagement = 0.55;
    else if (entry.skippedEarly || entry.completionRatio < 0.15) engagement = -0.45;

    const w = engagement * decay;
    const z = String(entry.zone || '').trim().toLowerCase();
    if (z) zoneWeights.set(z, (zoneWeights.get(z) || 0) + w);
    const c = String(entry.channel || '').trim().toLowerCase();
    if (c) creatorWeights.set(c, (creatorWeights.get(c) || 0) + w);
    if (w > 0) {
      positiveTokenSets.push({ tokens: tokenize(`${entry.title} ${entry.channel}`), weight: w });
    }
  }

  const scored = pool.map((video, index) => {
    const vTokens = tokenize(`${video.title} ${video.channel || video.author || ''}`);
    const vZone = String(video.zone || video.category || '').trim().toLowerCase();
    const vCreator = normalizeCreator(video);

    let simScore = 0;
    for (const ref of positiveTokenSets.slice(0, 40)) {
      simScore += jaccard(vTokens, ref.tokens) * ref.weight;
    }

    const zoneAffinity = (zoneWeights.get(vZone) || 0) * 0.65;
    const creatorAffinity = (creatorWeights.get(vCreator) || 0) * 0.55;
    const activeZoneBoost = activeZone && vZone === activeZone ? 0.5 : 0;
    const freshnessBonus = video.publishedMs
      ? Math.max(0, 1 - (nowMs - video.publishedMs) / (30 * 86_400_000)) * 0.35
      : 0;
    const watchedPenalty = watchedIds.has(video.id) ? -3.5 : 0;
    const positionTieBreaker = (pool.length - index) / (pool.length * 10);

    return {
      video,
      score:
        simScore * 2.2 +
        zoneAffinity +
        creatorAffinity +
        activeZoneBoost +
        freshnessBonus +
        watchedPenalty +
        positionTieBreaker,
    };
  });

  scored.sort((a, b) => b.score - a.score);
  return applyCreatorDiversityCap(
    scored.map((s) => s.video),
    maxConsec,
  );
}

function applyCreatorDiversityCap<T extends RankableVideo>(list: T[], maxConsec: number): T[] {
  const result: T[] = [];
  const deferred: T[] = [];

  for (const item of list) {
    const creator = normalizeCreator(item);
    const tail = result.slice(-maxConsec);
    const wouldExceed =
      tail.length === maxConsec && tail.every((prev) => normalizeCreator(prev) === creator);
    if (wouldExceed) {
      deferred.push(item);
    } else {
      result.push(item);
    }
  }

  // Re-insert deferred items cleanly where spacing allows
  for (const item of deferred) {
    const creator = normalizeCreator(item);
    let inserted = false;
    for (let i = 0; i <= result.length; i += 1) {
      const before = i > 0 ? normalizeCreator(result[i - 1]) : '';
      const after = i < result.length ? normalizeCreator(result[i]) : '';
      if (before !== creator && after !== creator) {
        result.splice(i, 0, item);
        inserted = true;
        break;
      }
    }
    if (!inserted) result.push(item);
  }
  return result;
}
