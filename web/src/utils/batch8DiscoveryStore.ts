import type { MediaItem } from '../types';

export type UploadDateFilter = 'ALL' | 'TODAY' | 'WEEK' | 'MONTH' | 'YEAR';
export type WatchedMode = 'SHOW' | 'DIM' | 'HIDE';

export interface Batch8DiscoveryPrefs {
  uploadDateFilter: UploadDateFilter; // #71
  minDurationMin: number; // #75 (0..180)
  maxDurationMin: number; // #75 (0..180, 180 means no upper limit)
  regionMixEnabled: boolean; // #74
  bdRatioPct: number; // #74 (0..100, IN = 100 - bdRatioPct)
  pinnedQueries: string[]; // #76
  watchedMode: WatchedMode; // #77
}

export const DEFAULT_BATCH8_PREFS: Batch8DiscoveryPrefs = {
  uploadDateFilter: 'ALL',
  minDurationMin: 0,
  maxDurationMin: 180,
  regionMixEnabled: false,
  bdRatioPct: 60,
  pinnedQueries: [],
  watchedMode: 'SHOW',
};

const STORAGE_KEY = 'tricka4if_b8_discovery_v1';

export const UPLOAD_DATE_LABELS: Record<UploadDateFilter, string> = {
  ALL: 'Any Time',
  TODAY: 'Today',
  WEEK: 'This Week',
  MONTH: 'This Month',
  YEAR: 'This Year',
};

export function loadBatch8Prefs(): Batch8DiscoveryPrefs {
  try {
    if (typeof localStorage === 'undefined') return { ...DEFAULT_BATCH8_PREFS };
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return { ...DEFAULT_BATCH8_PREFS };
    const parsed = JSON.parse(raw) as Partial<Batch8DiscoveryPrefs>;
    const validDates: UploadDateFilter[] = ['ALL', 'TODAY', 'WEEK', 'MONTH', 'YEAR'];
    const validWatched: WatchedMode[] = ['SHOW', 'DIM', 'HIDE'];
    const minD = Math.max(0, Math.min(180, Number(parsed.minDurationMin ?? 0) || 0));
    const maxRaw = Number(parsed.maxDurationMin ?? 180);
    const maxD = Math.max(minD, Math.min(180, Number.isFinite(maxRaw) ? maxRaw : 180));
    const bdPct = Math.max(0, Math.min(100, Number(parsed.bdRatioPct ?? 60)));
    return {
      uploadDateFilter: validDates.includes(parsed.uploadDateFilter as UploadDateFilter)
        ? (parsed.uploadDateFilter as UploadDateFilter)
        : 'ALL',
      minDurationMin: minD,
      maxDurationMin: maxD,
      regionMixEnabled: Boolean(parsed.regionMixEnabled),
      bdRatioPct: Number.isFinite(bdPct) ? Math.round(bdPct) : 60,
      pinnedQueries: Array.isArray(parsed.pinnedQueries)
        ? parsed.pinnedQueries
            .filter((q): q is string => typeof q === 'string' && q.trim().length > 0)
            .slice(0, 20)
        : [],
      watchedMode: validWatched.includes(parsed.watchedMode as WatchedMode)
        ? (parsed.watchedMode as WatchedMode)
        : 'SHOW',
    };
  } catch {
    return { ...DEFAULT_BATCH8_PREFS };
  }
}

export function saveBatch8Prefs(prefs: Batch8DiscoveryPrefs): void {
  try {
    if (typeof localStorage === 'undefined') return;
    localStorage.setItem(STORAGE_KEY, JSON.stringify(prefs));
  } catch {
    // Ignore quota errors gracefully
  }
}

/** Normalize epoch seconds vs milliseconds cleanly. */
export function normalizeTimestampMs(ts: number): number {
  if (!Number.isFinite(ts) || ts <= 0) return 0;
  return ts < 1_000_000_000_000 ? ts * 1000 : ts;
}

/** #71 Upload Date Filter */
export function filterByUploadDate(
  items: MediaItem[],
  filter: UploadDateFilter,
  nowMs: number = Date.now(),
): { items: MediaItem[]; unknownTimestampCount: number } {
  if (filter === 'ALL') return { items, unknownTimestampCount: 0 };
  const windowMs =
    filter === 'TODAY'
      ? 24 * 60 * 60 * 1000
      : filter === 'WEEK'
        ? 7 * 24 * 60 * 60 * 1000
        : filter === 'MONTH'
          ? 30 * 24 * 60 * 60 * 1000
          : 365 * 24 * 60 * 60 * 1000;
  const cutoff = nowMs - windowMs;
  const out: MediaItem[] = [];
  let unknownTimestampCount = 0;
  for (const item of items) {
    const ts = normalizeTimestampMs(item.uploadedTimestamp);
    if (ts <= 0) {
      unknownTimestampCount += 1;
      continue;
    }
    if (ts >= cutoff) {
      out.push(item);
    }
  }
  return { items: out, unknownTimestampCount };
}

/** #72 Exact-Phrase & Exclude-Word Search Operators */
export interface ParsedSearchOperators {
  exactPhrases: string[];
  excludedTerms: string[];
  positiveTerms: string[];
  apiQuery: string;
  hasOperators: boolean;
}

export function parseSearchOperators(rawQuery: string): ParsedSearchOperators {
  const input = (rawQuery || '').trim();
  const exactPhrases: string[] = [];
  const excludedTerms: string[] = [];
  const positiveTerms: string[] = [];

  const tokenRegex = /"([^"]+)"|(-\S+)|(\S+)/g;
  let match: RegExpExecArray | null;
  while ((match = tokenRegex.exec(input)) !== null) {
    if (match[1]) {
      const phrase = match[1].trim().toLowerCase();
      if (phrase) exactPhrases.push(phrase);
    } else if (match[2]) {
      const neg = match[2].slice(1).replace(/^"|"$/g, '').trim().toLowerCase();
      if (neg) excludedTerms.push(neg);
    } else if (match[3]) {
      const pos = match[3].trim();
      if (pos) positiveTerms.push(pos);
    }
  }

  const apiParts = [...positiveTerms, ...exactPhrases];
  return {
    exactPhrases,
    excludedTerms,
    positiveTerms,
    apiQuery: apiParts.join(' ').trim() || input,
    hasOperators: exactPhrases.length > 0 || excludedTerms.length > 0,
  };
}

export function matchesSearchOperators(item: MediaItem, parsed: ParsedSearchOperators): boolean {
  if (!parsed.hasOperators) return true;
  const hay = `${item.title} ${item.channel}`.toLowerCase();
  for (const phrase of parsed.exactPhrases) {
    if (!hay.includes(phrase)) return false;
  }
  for (const excl of parsed.excludedTerms) {
    if (excl && hay.includes(excl)) return false;
  }
  return true;
}

/** #73 Smart Search Autocomplete (Fuzzy + Local History + Remote Suggestions) */
export function levenshteinDistance(a: string, b: string): number {
  const la = a.length;
  const lb = b.length;
  if (la === 0) return lb;
  if (lb === 0) return la;
  if (Math.abs(la - lb) > 4) return 99;
  const dp: number[] = new Array(lb + 1);
  for (let j = 0; j <= lb; j++) dp[j] = j;
  for (let i = 1; i <= la; i++) {
    let prev = dp[0];
    dp[0] = i;
    for (let j = 1; j <= lb; j++) {
      const temp = dp[j];
      const cost = a[i - 1] === b[j - 1] ? 0 : 1;
      dp[j] = Math.min(dp[j] + 1, dp[j - 1] + 1, prev + cost);
      prev = temp;
    }
  }
  return dp[lb];
}

export interface SmartSuggestionItem {
  text: string;
  source: 'history' | 'fuzzy' | 'live';
}

export function rankSmartSuggestions(
  query: string,
  history: string[],
  remoteSuggestions: string[],
  limit = 10,
): SmartSuggestionItem[] {
  const q = (query || '').trim().toLowerCase();
  const seen = new Set<string>();
  const scored: Array<{ item: SmartSuggestionItem; score: number }> = [];

  const pushUnique = (text: string, source: SmartSuggestionItem['source'], score: number) => {
    const clean = text.trim();
    const key = clean.toLowerCase();
    if (!clean || seen.has(key)) return;
    seen.add(key);
    scored.push({ item: { text: clean, source }, score });
  };

  for (const h of history) {
    const hl = h.trim().toLowerCase();
    if (!hl) continue;
    if (!q) {
      pushUnique(h, 'history', 80);
    } else if (hl.startsWith(q)) {
      pushUnique(h, 'history', 120);
    } else if (hl.includes(q)) {
      pushUnique(h, 'history', 100);
    } else {
      const words = hl.split(/\s+/);
      let bestDist = levenshteinDistance(q, hl);
      for (const w of words) {
        if (Math.abs(w.length - q.length) <= 2) {
          bestDist = Math.min(bestDist, levenshteinDistance(q, w));
        }
      }
      if (bestDist <= (q.length >= 5 ? 2 : 1)) {
        pushUnique(h, 'fuzzy', 92 - bestDist * 10);
      }
    }
  }

  for (let i = 0; i < remoteSuggestions.length; i++) {
    const r = remoteSuggestions[i];
    const rl = r.trim().toLowerCase();
    if (!rl) continue;
    const base = Math.max(40, 85 - i * 3);
    const boost = q && rl.startsWith(q) ? 15 : q && rl.includes(q) ? 6 : 0;
    pushUnique(r, 'live', base + boost);
  }

  scored.sort((a, b) => b.score - a.score);
  return scored.slice(0, limit).map((x) => x.item);
}

/** #74 Multi-Region Feed Mixer (Real BD / IN Signal Classification & Ratio Interleaving) */
const BD_SIGNAL_REGEX =
  /(\bbangla\b|\bbangladesh\b|\bdhaka\b|\bnatok\b|\bgojol\b|\bwaz\b|\bprothom alo\b|\bsomoy tv\b|\bjamuna tv\b|\bchannel i\b|\bchorki\b|\bhoichoi bd\b|\bmuslim bangla\b|\bবাংলা\b|\bবাংলাদেশ\b)/i;
const IN_SIGNAL_REGEX =
  /(\bhindi\b|\bindia\b|\bbollywood\b|\bkolkata\b|\btollywood\b|\bmumbai\b|\bdelhi\b|\baaj tak\b|\bzee\b|\bsony\b|\bt-series\b|\byrf\b|\bstar plus\b|\bhindustan\b|\bहिन्दी\b|\bहिंदी\b)/i;

export function classifyItemRegion(item: MediaItem): 'BD' | 'IN' | 'OTHER' {
  const hay = `${item.title} ${item.channel}`;
  const hasBengaliScript = /[\u0980-\u09FF]/.test(hay);
  const hasDevanagariScript = /[\u0900-\u097F]/.test(hay);
  const matchesBd = hasBengaliScript || BD_SIGNAL_REGEX.test(hay);
  const matchesIn = hasDevanagariScript || IN_SIGNAL_REGEX.test(hay);
  if (matchesBd && !matchesIn) return 'BD';
  if (matchesIn && !matchesBd) return 'IN';
  if (matchesBd && matchesIn) {
    return /kolkata|tollywood/i.test(hay) ? 'IN' : 'BD';
  }
  return 'OTHER';
}

export function blendMultiRegionFeed(
  items: MediaItem[],
  enabled: boolean,
  bdRatioPct: number,
): { items: MediaItem[]; bdCount: number; inCount: number; otherCount: number } {
  const bd: MediaItem[] = [];
  const ind: MediaItem[] = [];
  const other: MediaItem[] = [];
  for (const item of items) {
    const r = classifyItemRegion(item);
    if (r === 'BD') bd.push(item);
    else if (r === 'IN') ind.push(item);
    else other.push(item);
  }
  if (!enabled || (bd.length === 0 && ind.length === 0)) {
    return { items, bdCount: bd.length, inCount: ind.length, otherCount: other.length };
  }

  const targetBdFrac = Math.max(0, Math.min(1, bdRatioPct / 100));
  const out: MediaItem[] = [];
  let bi = 0;
  let ii = 0;
  let oi = 0;

  while (bi < bd.length || ii < ind.length) {
    if (bi >= bd.length) {
      out.push(ind[ii++]);
    } else if (ii >= ind.length) {
      out.push(bd[bi++]);
    } else {
      const placed = bi + ii;
      const currentBdFrac = placed === 0 ? 0 : bi / placed;
      if (currentBdFrac <= targetBdFrac) {
        out.push(bd[bi++]);
      } else {
        out.push(ind[ii++]);
      }
    }
    if (oi < other.length && out.length % 4 === 0) {
      out.push(other[oi++]);
    }
  }
  while (oi < other.length) {
    out.push(other[oi++]);
  }
  return { items: out, bdCount: bd.length, inCount: ind.length, otherCount: other.length };
}

/** #75 Video Duration Range Slider (min–max in minutes; max >= 180 means no upper limit) */
export function filterByDurationRange(
  items: MediaItem[],
  minDurationMin: number,
  maxDurationMin: number,
): MediaItem[] {
  if (minDurationMin <= 0 && maxDurationMin >= 180) return items;
  const minSec = Math.max(0, minDurationMin) * 60;
  const hasMax = maxDurationMin < 180;
  const maxSec = maxDurationMin * 60;
  return items.filter((item) => {
    const sec = item.durationSec || 0;
    if (sec <= 0) return false;
    if (sec < minSec) return false;
    if (hasMax && sec > maxSec) return false;
    return true;
  });
}

/** #76 Pinned Search Queries */
export function togglePinnedQuery(prefs: Batch8DiscoveryPrefs, rawQuery: string): Batch8DiscoveryPrefs {
  const clean = rawQuery.trim();
  if (!clean) return prefs;
  const exists = prefs.pinnedQueries.some((q) => q.toLowerCase() === clean.toLowerCase());
  const next = exists
    ? prefs.pinnedQueries.filter((q) => q.toLowerCase() !== clean.toLowerCase())
    : [clean, ...prefs.pinnedQueries].slice(0, 20);
  const updated = { ...prefs, pinnedQueries: next };
  saveBatch8Prefs(updated);
  return updated;
}

/** #79 Topic Tag Discovery (Real keyword extraction from active feed) */
const STOP_WORDS = new Set([
  'the', 'and', 'for', 'with', 'that', 'this', 'from', 'your', 'about', 'what', 'when', 'where',
  'how', 'why', 'who', 'will', 'have', 'has', 'had', 'not', 'but', 'are', 'was', 'were', 'been',
  'into', 'out', 'all', 'can', 'our', 'more', 'very', 'just', 'like', 'video', 'official', 'full',
  'new', 'best', 'top', 'live', 'part', 'episode', 'ep', 'hd', '4k', '1080p', '2024', '2025', '2026',
  'movie', 'song', 'music', 'shorts', 'short', 'clip', 'viral', 'status', 'reel', 'reels',
  'ft', 'vs', 'by', 'of', 'in', 'on', 'at', 'to', 'is', 'it', 'be', 'as', 'an', 'or', 'no', 'so',
]);

export function extractTopicTags(items: MediaItem[], maxTags = 10): string[] {
  const counts = new Map<string, { label: string; count: number }>();
  for (const item of items) {
    const tokens = item.title
      .replace(/[|•·,.:;!?()[\]{}"'`~@#$%^&*+=<>\\/]/g, ' ')
      .split(/\s+/)
      .map((t) => t.trim())
      .filter((t) => t.length >= 3 && !/^\d+$/.test(t));
    const seenInItem = new Set<string>();
    for (const tok of tokens) {
      const lower = tok.toLowerCase();
      if (STOP_WORDS.has(lower) || seenInItem.has(lower)) continue;
      seenInItem.add(lower);
      const existing = counts.get(lower);
      if (existing) {
        existing.count += 1;
      } else {
        counts.set(lower, { label: tok, count: 1 });
      }
    }
  }
  return Array.from(counts.values())
    .filter((x) => x.count >= 2)
    .sort((a, b) => b.count - a.count)
    .slice(0, maxTags)
    .map((x) => x.label);
}

/** #80 Random Good Pick ("Surprise Me") respecting blocklists & watched suppression */
export function pickSurpriseVideo(
  candidates: MediaItem[],
  watchedIds: Set<string>,
  blockedChannels: string[],
  blockedKeywords: string[],
): MediaItem | null {
  const bCh = new Set(blockedChannels.map((c) => c.trim().toLowerCase()).filter(Boolean));
  const bKw = blockedKeywords.map((k) => k.trim().toLowerCase()).filter(Boolean);

  const safePool = candidates.filter((it) => {
    if (bCh.has(it.channel.trim().toLowerCase())) return false;
    const hay = `${it.title} ${it.channel}`.toLowerCase();
    for (const kw of bKw) {
      if (hay.includes(kw)) return false;
    }
    return true;
  });
  if (safePool.length === 0) return null;

  const unwatched = safePool.filter((it) => !watchedIds.has(it.id));
  const pool = unwatched.length > 0 ? unwatched : safePool;
  const idx = Math.floor(Math.random() * pool.length);
  return pool[idx] || null;
}

/** #78 Helper: recent videos from a channel across active feed & history */
export function getChannelRecentVideos(
  channelName: string,
  sources: MediaItem[],
  limit = 16,
): MediaItem[] {
  const target = channelName.trim().toLowerCase();
  if (!target) return [];
  const seen = new Set<string>();
  const matched: MediaItem[] = [];
  for (const item of sources) {
    if (item.channel.trim().toLowerCase() !== target) continue;
    if (seen.has(item.id)) continue;
    seen.add(item.id);
    matched.push(item);
  }
  matched.sort((a, b) => normalizeTimestampMs(b.uploadedTimestamp) - normalizeTimestampMs(a.uploadedTimestamp));
  return matched.slice(0, limit);
}
