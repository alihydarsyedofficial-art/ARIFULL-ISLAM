import type { MediaItem } from '../types';

export const SESSION_SEEN_FEED_IDS_KEY = 'tricka4if_seen_feed_ids_v1';
export const SESSION_ZONE_SEEN_IDS_KEY = 'tricka4if_zone_seen_ids_v1';
export const SESSION_SEED_HISTORY_KEY = 'tricka4if_feed_seed_history_v1';

export interface OrganicShuffleOptions {
  recentChannels?: string[];
  isShortsOnly?: boolean;
  channelWindowSize?: number;
  prioritizeFresh?: boolean;
  nowMs?: number;
}

export interface PersistedSeedHistory {
  recentZoneSeeds: Map<string, number[]>;
  lastGlobalSeed: number;
}

export interface SeenPartitionOptions {
  currentSessionSeen?: ReadonlySet<string>;
  globalSeen?: ReadonlySet<string>;
  zoneSeen?: ReadonlySet<string>;
  refreshSeen?: ReadonlySet<string>;
}

export interface SeenPartitionResult<T extends Pick<MediaItem, 'id'>> {
  strictlyUnseen: T[];
  crossZoneOverlap: T[];
  sameZoneRepeat: T[];
}

export const MAX_TAB_SEEN_IDS = 120;

export function isGenuineVerticalShort(
  item: Pick<MediaItem, 'isShort' | 'durationText' | 'durationSec' | 'title'>,
): boolean {
  const durText = String(item.durationText || '').trim().toUpperCase();
  if (durText === 'LIVE' || durText === 'UPCOMING' || durText === 'PREMIERE') return false;
  if (/(live\s*stream|24\/7\s*live|full\s*movie|full\s*natok|full\s*episode)/i.test(item.title || '')) {
    return false;
  }
  if (item.durationSec > 60) return false;
  if (item.isShort) return true;
  if (durText === 'SHORTS') return true;
  if (item.durationSec > 0 && item.durationSec <= 60) return true;
  return /#shorts?\b/i.test(item.title || '');
}

export function isShortFormItem(
  item: Pick<MediaItem, 'isShort' | 'durationText' | 'durationSec' | 'title'>,
): boolean {
  return isGenuineVerticalShort(item);
}

export function buildExcludeIdsParam(
  seenSets: ReadonlyArray<ReadonlySet<string> | undefined | null>,
  maxIds = MAX_TAB_SEEN_IDS,
): string {
  const collected: string[] = [];
  const dedup = new Set<string>();
  for (const set of seenSets) {
    if (!set) continue;
    const arr = Array.from(set);
    for (let i = arr.length - 1; i >= 0; i -= 1) {
      const id = String(arr[i] || '').trim();
      if (!/^[A-Za-z0-9_-]{11}$/.test(id) || dedup.has(id)) continue;
      dedup.add(id);
      collected.push(id);
      if (collected.length >= maxIds) return collected.join(',');
    }
  }
  return collected.join(',');
}

export function filterFreshUnseenBatch<T extends Pick<MediaItem, 'id'>>(
  items: ReadonlyArray<T>,
  seenIds: ReadonlySet<string>,
  minTarget = 24,
): { freshItems: T[]; exhausted: boolean } {
  const freshItems: T[] = [];
  const batchIds = new Set<string>();
  for (const item of items) {
    const id = item?.id?.trim();
    if (!id || batchIds.has(id) || seenIds.has(id)) continue;
    batchIds.add(id);
    freshItems.push(item);
  }
  return {
    freshItems,
    exhausted: items.length > 0 && freshItems.length < Math.min(4, minTarget),
  };
}

export function normalizeChannelKey(channel: string | undefined | null): string {
  return (channel || '').trim().toLowerCase();
}

export function extractRecentChannelKeys(
  items: ReadonlyArray<Pick<MediaItem, 'channel'>>,
  count = 3,
): string[] {
  if (count <= 0 || items.length === 0) return [];
  return items
    .slice(-count)
    .map((it) => normalizeChannelKey(it?.channel))
    .filter(Boolean);
}

export function createMulberry32Prng(seed: number): () => number {
  let state = (Math.abs(Math.floor(seed)) >>> 0) || 0x9e3779b9;
  return () => {
    state = (state + 0x6d2b79f5) | 0;
    let t = Math.imul(state ^ (state >>> 15), 1 | state);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

export function nextCryptoRandomUint32(): number {
  const cryptoObj = typeof globalThis !== 'undefined' ? globalThis.crypto : undefined;
  if (cryptoObj && typeof cryptoObj.getRandomValues === 'function') {
    const buf = new Uint32Array(1);
    cryptoObj.getRandomValues(buf);
    return buf[0] >>> 0;
  }
  const perfNow = typeof performance !== 'undefined' ? Math.floor(performance.now() * 1000) : 0;
  return ((Math.floor(Math.random() * 0xffffffff) ^ Date.now() ^ perfNow) >>> 0) || 1;
}

/**
 * Mirrors the backend `/api/yt.js` discovery bucket selection triplet so client seed
 * generation can avoid overlapping any of the 3 parallel discovery pools on consecutive
 * zone switches or refreshes.
 */
export function getDiscoveryBucketTriplet(seed: number, poolSize = 18): [number, number, number] {
  const s = Math.max(1, Math.floor(Math.abs(seed)));
  const len = Math.max(3, Math.floor(poolSize));
  return [s % len, (s * 3 + 5) % len, (s * 7 + 11) % len];
}

/**
 * Generates a high-entropy seed in [1..999983] scored against recent seeds so that:
 * - Its 3-bucket discovery triplet (% 18) minimizes/avoids overlap with the previous
 *   global load and recent zone loads.
 * - Its query-modifier (% 12), Shorts query (% 7), and sort (% 4) buckets rotate cleanly.
 */
export function generateOrganicFeedSeed(
  zoneKey: string,
  recentZoneSeeds: Map<string, number[]>,
  lastGlobalSeed: number,
): number {
  const prevForZone = recentZoneSeeds.get(zoneKey) ?? [];
  const blockedPrimaryMod18 = new Set<number>();
  const recentTripletBuckets = new Set<number>();
  const lastGlobalTriplet = new Set<number>();
  const blockedMod12 = new Set<number>();
  const blockedMod7 = new Set<number>();
  const blockedMod4 = new Set<number>();

  if (lastGlobalSeed > 0) {
    blockedPrimaryMod18.add(lastGlobalSeed % 18);
    blockedMod12.add(lastGlobalSeed % 12);
    blockedMod4.add(lastGlobalSeed % 4);
    getDiscoveryBucketTriplet(lastGlobalSeed).forEach((b) => {
      lastGlobalTriplet.add(b);
      recentTripletBuckets.add(b);
    });
  }

  prevForZone.slice(-4).forEach((s, idx) => {
    if (s > 0) {
      blockedPrimaryMod18.add(s % 18);
      blockedMod12.add(s % 12);
      blockedMod7.add(s % 7);
      if (idx >= Math.max(0, prevForZone.slice(-4).length - 2)) {
        getDiscoveryBucketTriplet(s).forEach((b) => recentTripletBuckets.add(b));
      }
    }
  });

  let bestSeed = 1;
  let bestPenalty = Number.POSITIVE_INFINITY;

  for (let attempt = 0; attempt < 36; attempt++) {
    const raw = (nextCryptoRandomUint32() % 999983) + 1;
    if (raw === lastGlobalSeed || prevForZone.includes(raw)) continue;

    let penalty = 0;
    const triplet = getDiscoveryBucketTriplet(raw);
    if (blockedPrimaryMod18.has(raw % 18)) penalty += 100;
    for (const bucket of triplet) {
      if (lastGlobalTriplet.has(bucket)) penalty += 25;
      else if (recentTripletBuckets.has(bucket)) penalty += 10;
    }
    if (blockedMod12.has(raw % 12)) penalty += 12;
    if (blockedMod7.has(raw % 7)) penalty += 8;
    if (blockedMod4.has(raw % 4)) penalty += 4;

    if (penalty < bestPenalty) {
      bestPenalty = penalty;
      bestSeed = raw;
      if (penalty === 0) break;
    }
  }

  const nextHistory = [...prevForZone.slice(-5), bestSeed];
  recentZoneSeeds.set(zoneKey, nextHistory);
  return bestSeed;
}

/**
 * Updates a rolling seen-ID set in strict LRU recency order (oldest first, newest last)
 * and trims the oldest entries once `maxSize` is exceeded.
 */
export function touchRollingSeenSet(
  set: Set<string>,
  ids: Iterable<string>,
  maxSize: number,
  retainSize: number,
): Set<string> {
  for (const rawId of ids) {
    const id = typeof rawId === 'string' ? rawId.trim() : '';
    if (!id) continue;
    if (set.has(id)) {
      set.delete(id);
    }
    set.add(id);
  }
  if (set.size <= maxSize) return set;
  return new Set(Array.from(set).slice(-retainSize));
}

/**
 * Partitions candidate items into strictly unseen items, cross-zone overlaps, and
 * same-zone repeats while deduplicating by `id` and skipping items already present
 * in the active feed session.
 */
export function partitionFeedBySeenHistory<T extends Pick<MediaItem, 'id'>>(
  items: ReadonlyArray<T>,
  options: SeenPartitionOptions,
): SeenPartitionResult<T> {
  const strictlyUnseen: T[] = [];
  const crossZoneOverlap: T[] = [];
  const sameZoneRepeat: T[] = [];
  const batchSeen = new Set<string>();

  for (const item of items) {
    const id = item?.id?.trim();
    if (!id || batchSeen.has(id)) continue;
    if (options.currentSessionSeen?.has(id)) continue;
    batchSeen.add(id);

    const isSameZoneOrRefresh = Boolean(
      options.zoneSeen?.has(id) || options.refreshSeen?.has(id),
    );
    const isGlobalSeen = Boolean(options.globalSeen?.has(id));

    if (!isSameZoneOrRefresh && !isGlobalSeen) {
      strictlyUnseen.push(item);
    } else if (!isSameZoneOrRefresh && isGlobalSeen) {
      crossZoneOverlap.push(item);
    } else {
      sameZoneRepeat.push(item);
    }
  }

  return { strictlyUnseen, crossZoneOverlap, sameZoneRepeat };
}

export function loadSessionSeenFeedIds(): Set<string> {
  try {
    if (typeof window === 'undefined' || !window.sessionStorage) return new Set<string>();
    const raw = window.sessionStorage.getItem(SESSION_SEEN_FEED_IDS_KEY);
    if (!raw) return new Set<string>();
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return new Set<string>();
    return new Set(
      parsed
        .filter((x): x is string => typeof x === 'string' && x.length >= 6 && x.length <= 32)
        .slice(-320),
    );
  } catch {
    return new Set<string>();
  }
}

export function saveSessionSeenFeedIds(set: Set<string>): void {
  try {
    if (typeof window === 'undefined' || !window.sessionStorage) return;
    window.sessionStorage.setItem(
      SESSION_SEEN_FEED_IDS_KEY,
      JSON.stringify(Array.from(set).slice(-320)),
    );
  } catch {
    // ignore storage quota / private mode errors
  }
}

export function loadSessionZoneSeenHistory(): Map<string, Set<string>> {
  const result = new Map<string, Set<string>>();
  try {
    if (typeof window === 'undefined' || !window.sessionStorage) return result;
    const raw = window.sessionStorage.getItem(SESSION_ZONE_SEEN_IDS_KEY);
    if (!raw) return result;
    const parsed = JSON.parse(raw) as Record<string, unknown>;
    if (!parsed || typeof parsed !== 'object') return result;
    for (const [zoneKey, ids] of Object.entries(parsed).slice(-16)) {
      if (!Array.isArray(ids)) continue;
      const clean = ids
        .filter((x): x is string => typeof x === 'string' && x.length >= 6 && x.length <= 32)
        .slice(-MAX_TAB_SEEN_IDS);
      if (clean.length > 0) {
        result.set(zoneKey, new Set(clean));
      }
    }
    return result;
  } catch {
    return result;
  }
}

export function saveSessionZoneSeenHistory(map: Map<string, Set<string>>): void {
  try {
    if (typeof window === 'undefined' || !window.sessionStorage) return;
    const out: Record<string, string[]> = {};
    for (const [zoneKey, set] of Array.from(map.entries()).slice(-16)) {
      const clean = Array.from(set)
        .filter((x) => typeof x === 'string' && x.length >= 6 && x.length <= 32)
        .slice(-MAX_TAB_SEEN_IDS);
      if (clean.length > 0) {
        out[zoneKey] = clean;
      }
    }
    window.sessionStorage.setItem(SESSION_ZONE_SEEN_IDS_KEY, JSON.stringify(out));
  } catch {
    // ignore storage quota / private mode errors
  }
}

/**
 * Deterministically samples up to `maxCount` sanitized interest/channel hints for the
 * backend `/api/yt?action=trending&interests=...` mixer using the request seed so the
 * Home feed organically rotates between user interests and global discovery pools.
 */
export function buildSeededInterestsParam(
  candidates: ReadonlyArray<string | undefined | null>,
  seed: number,
  maxCount = 2,
): string {
  if (maxCount <= 0 || candidates.length === 0) return '';
  const deduped: string[] = [];
  const seen = new Set<string>();
  for (const raw of candidates) {
    const clean = (raw || '')
      .replace(/[,;|]+/g, ' ')
      .replace(/\s+/g, ' ')
      .trim()
      .slice(0, 48);
    if (clean.length < 2) continue;
    const key = clean.toLowerCase();
    if (seen.has(key)) continue;
    seen.add(key);
    deduped.push(clean);
  }
  if (deduped.length === 0) return '';
  const rand = createMulberry32Prng(seed + 193);
  const pool = [...deduped];
  for (let i = pool.length - 1; i > 0; i--) {
    const j = Math.floor(rand() * (i + 1));
    const tmp = pool[i];
    pool[i] = pool[j];
    pool[j] = tmp;
  }
  return pool.slice(0, Math.min(maxCount, pool.length)).join(',');
}

export function loadSessionSeedHistory(): PersistedSeedHistory {
  const empty: PersistedSeedHistory = {
    recentZoneSeeds: new Map<string, number[]>(),
    lastGlobalSeed: 0,
  };
  try {
    if (typeof window === 'undefined' || !window.sessionStorage) return empty;
    const raw = window.sessionStorage.getItem(SESSION_SEED_HISTORY_KEY);
    if (!raw) return empty;
    const parsed = JSON.parse(raw) as {
      lastGlobalSeed?: unknown;
      zones?: Record<string, unknown>;
    };
    const recentZoneSeeds = new Map<string, number[]>();
    if (parsed && typeof parsed === 'object' && parsed.zones && typeof parsed.zones === 'object') {
      const entries = Object.entries(parsed.zones).slice(-24);
      for (const [zoneKey, seeds] of entries) {
        if (!Array.isArray(seeds)) continue;
        const cleanSeeds = seeds
          .filter((n): n is number => typeof n === 'number' && Number.isFinite(n) && n > 0)
          .map((n) => Math.floor(n))
          .slice(-6);
        if (cleanSeeds.length > 0) {
          recentZoneSeeds.set(zoneKey, cleanSeeds);
        }
      }
    }
    const lastGlobalSeed =
      typeof parsed?.lastGlobalSeed === 'number' &&
      Number.isFinite(parsed.lastGlobalSeed) &&
      parsed.lastGlobalSeed > 0
        ? Math.floor(parsed.lastGlobalSeed)
        : 0;
    return { recentZoneSeeds, lastGlobalSeed };
  } catch {
    return empty;
  }
}

export function saveSessionSeedHistory(
  recentZoneSeeds: Map<string, number[]>,
  lastGlobalSeed: number,
): void {
  try {
    if (typeof window === 'undefined' || !window.sessionStorage) return;
    const zonesObj: Record<string, number[]> = {};
    const entries = Array.from(recentZoneSeeds.entries()).slice(-24);
    for (const [zoneKey, seeds] of entries) {
      const clean = seeds
        .filter((n) => Number.isFinite(n) && n > 0)
        .map((n) => Math.floor(n))
        .slice(-6);
      if (clean.length > 0) {
        zonesObj[zoneKey] = clean;
      }
    }
    window.sessionStorage.setItem(
      SESSION_SEED_HISTORY_KEY,
      JSON.stringify({
        lastGlobalSeed: Number.isFinite(lastGlobalSeed) && lastGlobalSeed > 0 ? Math.floor(lastGlobalSeed) : 0,
        zones: zonesObj,
      }),
    );
  } catch {
    // ignore storage quota / private mode errors
  }
}

/**
 * Produces an organic YouTube Home-style feed ordering:
 * 1. When `prioritizeFresh` is enabled (default true) and items have varying
 *    `uploadedTimestamp` values, partitions items into recency tiers (newest/fresh
 *    uploads first, then recent, then evergreen/older) and applies a seeded
 *    Fisher–Yates shuffle (Mulberry32 PRNG) within each tier so fresh uploads
 *    always lead the feed while still feeling organic across refreshes.
 * 2. Enforces a sliding channel-diversity window (default 3 cards) so neither
 *    a desktop row nor a page seam clusters videos from the same channel.
 * 3. Keeps Shorts paced naturally (max 2 consecutive in mixed feeds).
 */
export function shuffleFeedOrganically(
  items: MediaItem[],
  seed: number,
  options?: OrganicShuffleOptions,
): MediaItem[] {
  if (items.length <= 1) return [...items];

  const seededFisherYates = <T,>(arr: T[], prngSeed: number): T[] => {
    const copy = [...arr];
    const rand = createMulberry32Prng(prngSeed);
    for (let i = copy.length - 1; i > 0; i--) {
      const j = Math.floor(rand() * (i + 1));
      const tmp = copy[i];
      copy[i] = copy[j];
      copy[j] = tmp;
    }
    return copy;
  };

  type TieredCandidate = { item: MediaItem; recencyTier: number };
  let remaining: TieredCandidate[] = [];

  const prioritizeFresh = options?.prioritizeFresh !== false;
  const datedTimestamps = items
    .map((it) => (typeof it.uploadedTimestamp === 'number' && Number.isFinite(it.uploadedTimestamp) && it.uploadedTimestamp > 0 ? it.uploadedTimestamp : 0))
    .filter((ts) => ts > 0);
  const hasTimestampSpread = prioritizeFresh && new Set(datedTimestamps).size >= 2;

  if (hasTimestampSpread) {
    const nowMs = options?.nowMs ?? Date.now();
    const FOURTEEN_DAYS_MS = 14 * 86_400_000;
    const NINETY_DAYS_MS = 90 * 86_400_000;
    const sortedTsDesc = [...datedTimestamps].sort((a, b) => b - a);
    const minFreshTarget = Math.max(3, Math.ceil(sortedTsDesc.length * 0.4));
    const top40Cutoff = sortedTsDesc[Math.min(sortedTsDesc.length - 1, minFreshTarget - 1)];
    const top75Cutoff = sortedTsDesc[Math.min(sortedTsDesc.length - 1, Math.ceil(sortedTsDesc.length * 0.75) - 1)];

    // Prefer true calendar freshness (<=14d) when enough fresh videos exist; otherwise use top-40% recency quartile
    const countWithin14d = sortedTsDesc.filter((ts) => nowMs - ts <= FOURTEEN_DAYS_MS).length;
    const freshCutoff = countWithin14d >= Math.min(3, minFreshTarget)
      ? Math.min(nowMs - FOURTEEN_DAYS_MS, top40Cutoff)
      : top40Cutoff;
    const recentCutoff = Math.min(nowMs - NINETY_DAYS_MS, top75Cutoff);

    const freshBucket: MediaItem[] = [];
    const recentBucket: MediaItem[] = [];
    const evergreenBucket: MediaItem[] = [];

    for (const item of items) {
      const ts =
        typeof item.uploadedTimestamp === 'number' && Number.isFinite(item.uploadedTimestamp)
          ? item.uploadedTimestamp
          : 0;
      if (ts > 0 && ts >= freshCutoff) {
        freshBucket.push(item);
      } else if (ts > 0 && ts >= recentCutoff) {
        recentBucket.push(item);
      } else {
        evergreenBucket.push(item);
      }
    }

    const shuffledFresh = seededFisherYates(freshBucket, seed);
    const shuffledRecent = seededFisherYates(recentBucket, seed + 313);
    const shuffledEvergreen = seededFisherYates(evergreenBucket, seed + 733);

    remaining = [
      ...shuffledFresh.map((item) => ({ item, recencyTier: 0 })),
      ...shuffledRecent.map((item) => ({ item, recencyTier: 1 })),
      ...shuffledEvergreen.map((item) => ({ item, recencyTier: 2 })),
    ];
  } else {
    remaining = seededFisherYates(items, seed).map((item) => ({ item, recencyTier: 0 }));
  }

  const windowSize = Math.max(1, Math.min(5, options?.channelWindowSize ?? 3));
  const recentWindow: string[] = (options?.recentChannels ?? [])
    .map((ch) => normalizeChannelKey(ch))
    .filter(Boolean)
    .slice(-windowSize);

  const ordered: MediaItem[] = [];
  let consecutiveShorts = 0;
  const isShortsOnly = Boolean(options?.isShortsOnly);

  while (remaining.length > 0) {
    let bestIdx = 0;
    let bestScore = Number.POSITIVE_INFINITY;
    const leadRecencyTier = remaining[0].recencyTier;
    const lookahead = Math.min(remaining.length, 16);
    const immediatePrev = recentWindow.length > 0 ? recentWindow[recentWindow.length - 1] : '';

    for (let i = 0; i < lookahead; i++) {
      const { item: candidate, recencyTier } = remaining[i];
      const chKey = normalizeChannelKey(candidate.channel);
      const candIsShort = isShortFormItem(candidate);
      const inWindow = Boolean(chKey && recentWindow.includes(chKey));
      const sameImmediate = Boolean(chKey && immediatePrev && chKey === immediatePrev);
      const tooManyShorts = !isShortsOnly && candIsShort && consecutiveShorts >= 2;

      let diversityTier = 4;
      if (!inWindow && !tooManyShorts) {
        diversityTier = 0;
      } else if (!sameImmediate && !tooManyShorts) {
        diversityTier = 1;
      } else if (!inWindow) {
        diversityTier = 2;
      } else if (!sameImmediate) {
        diversityTier = 3;
      }

      // Strongly keep lead recency tier in front, while still allowing a 1-tier reach
      // if needed to break an immediate same-channel repeat or Shorts cluster.
      const tierPenalty = Math.max(0, recencyTier - leadRecencyTier) * 2;
      const score = diversityTier + tierPenalty;

      if (score < bestScore) {
        bestScore = score;
        bestIdx = i;
        if (score === 0) break;
      }
    }

    const [{ item: picked }] = remaining.splice(bestIdx, 1);
    ordered.push(picked);
    const pickedCh = normalizeChannelKey(picked.channel);
    if (pickedCh) {
      recentWindow.push(pickedCh);
      if (recentWindow.length > windowSize) {
        recentWindow.shift();
      }
    }
    consecutiveShorts = isShortFormItem(picked) ? consecutiveShorts + 1 : 0;
  }

  return ordered;
}

/**
 * When a narrow category has to backfill previously seen items, ranks them by LRU
 * exposure recency so videos seen earliest in the session appear before videos
 * seen moments ago, while still shuffling organically within each recency tier.
 */
export function orderBackfillByLeastRecentlySeen(
  items: MediaItem[],
  exposureOrder: Set<string>,
  seed: number,
  options?: OrganicShuffleOptions,
): MediaItem[] {
  if (items.length <= 1) return [...items];

  const rankById = new Map<string, number>();
  let idx = 0;
  exposureOrder.forEach((id) => {
    rankById.set(id, idx);
    idx += 1;
  });

  const sortedByAge = [...items].sort((a, b) => {
    const rankA = rankById.has(a.id) ? rankById.get(a.id)! : -1;
    const rankB = rankById.has(b.id) ? rankById.get(b.id)! : -1;
    return rankA - rankB;
  });

  const splitPoint = Math.ceil(sortedByAge.length / 2);
  const olderHalf = sortedByAge.slice(0, splitPoint);
  const newerHalf = sortedByAge.slice(splitPoint);

  const shuffledOlder = shuffleFeedOrganically(olderHalf, seed, options);
  if (newerHalf.length === 0) return shuffledOlder;

  const seamChannels = extractRecentChannelKeys(
    shuffledOlder,
    options?.channelWindowSize ?? 3,
  );
  const shuffledNewer = shuffleFeedOrganically(newerHalf, seed + 7919, {
    ...options,
    recentChannels: seamChannels.length > 0 ? seamChannels : options?.recentChannels,
  });

  return [...shuffledOlder, ...shuffledNewer];
}
