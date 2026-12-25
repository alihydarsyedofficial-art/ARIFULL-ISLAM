import type { MediaItem, OfflineMediaRecord } from '../types';
import { getOfflineBlob } from './offlineDb';

export type HomeSectionId = 'continue' | 'smartTabs' | 'series' | 'feed';
export type MoodPreset = 'all' | 'relax' | 'focus' | 'comedy' | 'late_night';
export type OfflineFolder = 'Movies' | 'Songs' | 'Natok' | 'Islamic' | 'Other';
export type NetworkQualityRec = 'hd' | '480p' | '360p';

export interface Batch4Prefs {
  dedupeEnabled: boolean;
  homeSectionOrder: HomeSectionId[];
  hiddenHomeSections: HomeSectionId[];
  moodPreset: MoodPreset;
  autoQualityByNetwork: boolean;
  maxConcurrentDownloads: 1 | 2 | 3;
}

export interface NetworkQualityStatus {
  connectionLabel: string;
  effectiveType: string;
  saveData: boolean;
  recommended: NetworkQualityRec;
  supported: boolean;
  online: boolean;
  rttMs: number;
  downlinkMbps: number;
}

export interface DataUsageSnapshot {
  totalTransferredBytes: number;
  speedBytesPerSec: number;
  resourceCount: number;
}

export interface WebStorageSummary {
  offlineBytes: number;
  usageBytes: number;
  quotaBytes: number;
  indexedDbBytes: number;
  cacheBytes: number;
  persisted: boolean;
  watchedOfflineIds: string[];
  watchedOfflineBytes: number;
  estimateSupported: boolean;
}

const STORAGE_KEY = 'tricka4if_b4_prefs_v1';
const DEFAULT_ORDER: HomeSectionId[] = ['continue', 'smartTabs', 'series', 'feed'];

export const DEFAULT_BATCH4_PREFS: Batch4Prefs = {
  dedupeEnabled: true,
  homeSectionOrder: [...DEFAULT_ORDER],
  hiddenHomeSections: [],
  moodPreset: 'all',
  autoQualityByNetwork: true,
  maxConcurrentDownloads: 2,
};

export const HOME_SECTION_LABELS: Record<HomeSectionId, string> = {
  continue: 'Continue Watching',
  smartTabs: 'Smart Tabs',
  series: 'Series Groups',
  feed: 'Video Feed',
};

export const MOOD_PRESET_LABELS: Record<MoodPreset, string> = {
  all: 'All',
  relax: 'Relax',
  focus: 'Focus',
  comedy: 'Comedy',
  late_night: 'Late Night',
};

const MOOD_KEYWORDS: Record<Exclude<MoodPreset, 'all'>, string[]> = {
  relax: [
    'lofi', 'lo-fi', 'relax', 'calm', 'rain', 'ambient', 'sleep', 'quran', 'tilawat',
    'nasheed', 'ghazal', 'acoustic', 'flute', 'piano', 'nature', 'peaceful', 'slowed',
    'গজল', 'তিলাওয়াত', 'শান্ত', 'বৃষ্টি',
  ],
  focus: [
    'study', 'focus', 'coding', 'tutorial', 'course', 'lecture', 'podcast', 'documentary',
    'science', 'tech', 'programming', 'deep work', 'learn', 'explained', 'history',
    'টিউটোরিয়াল', 'শিক্ষা', 'ইতিহাস', 'বিজ্ঞান',
  ],
  comedy: [
    'comedy', 'funny', 'natok', 'standup', 'stand-up', 'roast', 'prank', 'memes', 'hilarious',
    'hasir', 'cartoon', 'parody', 'sitcom', 'kapil', 'cid', 'taarak',
    'কমেডি', 'হাসির', 'নাটক', 'ফানি',
  ],
  late_night: [
    'late night', 'midnight', 'sad', 'chill', 'story', 'horror', 'mystery', 'crime patrol',
    'adaalat', 'thriller', 'soulful', 'unplugged', 'radio', 'podcast', 'moonlight',
    'রাতের', 'ভৌতিক', 'গল্প', 'রহস্য',
  ],
};

export const OFFLINE_FOLDERS: OfflineFolder[] = ['Movies', 'Songs', 'Natok', 'Islamic', 'Other'];

export function loadBatch4Prefs(): Batch4Prefs {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return { ...DEFAULT_BATCH4_PREFS, homeSectionOrder: [...DEFAULT_ORDER] };
    const parsed = JSON.parse(raw) as Partial<Batch4Prefs>;
    const validIds = new Set<HomeSectionId>(DEFAULT_ORDER);
    const savedOrder = Array.isArray(parsed.homeSectionOrder)
      ? parsed.homeSectionOrder.filter((id): id is HomeSectionId => validIds.has(id))
      : [];
    const mergedOrder: HomeSectionId[] = [
      ...savedOrder,
      ...DEFAULT_ORDER.filter((id) => !savedOrder.includes(id)),
    ];
    const hidden = Array.isArray(parsed.hiddenHomeSections)
      ? parsed.hiddenHomeSections.filter((id): id is HomeSectionId => validIds.has(id) && id !== 'feed')
      : [];
    const mood: MoodPreset =
      parsed.moodPreset && parsed.moodPreset in MOOD_PRESET_LABELS ? parsed.moodPreset : 'all';
    const conc = parsed.maxConcurrentDownloads === 1 || parsed.maxConcurrentDownloads === 3
      ? parsed.maxConcurrentDownloads
      : 2;
    return {
      dedupeEnabled: parsed.dedupeEnabled !== false,
      homeSectionOrder: mergedOrder,
      hiddenHomeSections: hidden,
      moodPreset: mood,
      autoQualityByNetwork: parsed.autoQualityByNetwork !== false,
      maxConcurrentDownloads: conc,
    };
  } catch {
    return { ...DEFAULT_BATCH4_PREFS, homeSectionOrder: [...DEFAULT_ORDER] };
  }
}

export function saveBatch4Prefs(prefs: Batch4Prefs): void {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(prefs));
  } catch {
    // ignore storage quota errors
  }
}

function normalizeTitleTokens(title: string): string[] {
  return title
    .toLowerCase()
    .replace(/\b(official|video|hd|4k|1080p|720p|full|movie|new|latest|reupload|re-upload|lyrics?|audio|song|mv)\b/gi, ' ')
    .replace(/[^\p{L}\p{N}\s]+/gu, ' ')
    .split(/\s+/)
    .filter((tok) => tok.length >= 2);
}

function jaccardSimilarity(a: string[], b: string[]): number {
  if (!a.length || !b.length) return 0;
  const setA = new Set(a);
  const setB = new Set(b);
  let intersect = 0;
  for (const t of setA) {
    if (setB.has(t)) intersect++;
  }
  const union = setA.size + setB.size - intersect;
  return union > 0 ? intersect / union : 0;
}

/** #31 Deduplicate feed/search results by video ID and normalized title similarity. */
export function deduplicateFeedItems(items: MediaItem[]): { items: MediaItem[]; removedCount: number } {
  const seenIds = new Set<string>();
  const kept: Array<{ item: MediaItem; tokens: string[] }> = [];
  let removedCount = 0;

  for (const item of items) {
    if (seenIds.has(item.id)) {
      removedCount++;
      continue;
    }
    const tokens = normalizeTitleTokens(item.title);
    let dupIndex = -1;
    if (tokens.length >= 4) {
      for (let i = 0; i < kept.length; i++) {
        const existing = kept[i];
        if (existing.tokens.length >= 4 && jaccardSimilarity(tokens, existing.tokens) >= 0.82) {
          dupIndex = i;
          break;
        }
      }
    }
    seenIds.add(item.id);
    if (dupIndex >= 0) {
      removedCount++;
      const cur = kept[dupIndex].item;
      const itemScore = (item.isVerifiedChannel ? 2 : 0) + (item.isOfficialChannel ? 2 : 0);
      const curScore = (cur.isVerifiedChannel ? 2 : 0) + (cur.isOfficialChannel ? 2 : 0);
      if (itemScore > curScore || (itemScore === curScore && item.viewsCount > cur.viewsCount)) {
        kept[dupIndex] = { item, tokens };
      }
    } else {
      kept.push({ item, tokens });
    }
  }
  return { items: kept.map((k) => k.item), removedCount };
}

/** #34 Mood-Based Feed Preset filter. */
export function filterByMoodPreset(items: MediaItem[], mood: MoodPreset): MediaItem[] {
  if (mood === 'all') return items;
  const kws = MOOD_KEYWORDS[mood];
  return items.filter((item) => {
    const hay = `${item.title} ${item.channel}`.toLowerCase();
    return kws.some((k) => hay.includes(k));
  });
}

/** #35 Extract YouTube playlist ID from a URL or raw ID. */
export function extractYouTubePlaylistId(rawInput: string): string | null {
  const input = rawInput.trim();
  if (!input) return null;
  try {
    if (/^https?:\/\//i.test(input)) {
      const url = new URL(input);
      const list = url.searchParams.get('list')?.trim();
      if (list && /^[A-Za-z0-9_-]{10,64}$/.test(list)) return list;
    }
  } catch {
    // fall through to regex
  }
  const m = input.match(/[?&]list=([A-Za-z0-9_-]{10,64})/);
  if (m) return m[1];
  if (/^(PL|OLAK|UU|RD|FL|LL)[A-Za-z0-9_-]{8,62}$/.test(input)) return input;
  return null;
}

function parseYouTubeAtomFeed(xmlText: string): MediaItem[] {
  const doc = new DOMParser().parseFromString(xmlText, 'application/xml');
  if (doc.querySelector('parsererror')) return [];
  const entries = Array.from(doc.getElementsByTagName('entry'));
  const items: MediaItem[] = [];
  for (const entry of entries) {
    const idNode = entry.getElementsByTagName('yt:videoId')[0] ?? entry.getElementsByTagName('videoId')[0];
    const videoId = idNode?.textContent?.trim() || '';
    if (!videoId || videoId.length < 6) continue;
    const title = entry.getElementsByTagName('title')[0]?.textContent?.trim() || 'Untitled Video';
    const author = entry.getElementsByTagName('name')[0]?.textContent?.trim() || 'YouTube';
    const publishedRaw = entry.getElementsByTagName('published')[0]?.textContent?.trim() || '';
    const uploadedTimestamp = publishedRaw ? Date.parse(publishedRaw) || Date.now() : Date.now();
    items.push({
      id: videoId,
      title,
      channel: author,
      thumbnailUrl: `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`,
      durationSec: 0,
      durationText: '',
      viewsText: 'Playlist',
      viewsCount: 0,
      uploadedTimestamp,
      source: 'YOUTUBE',
    });
  }
  return items;
}

/** #35 Resolve a public YouTube playlist RSS feed directly without touching api/yt.js. */
export async function resolveYouTubePlaylist(
  rawInput: string,
): Promise<{ ok: true; playlistId: string; items: MediaItem[] } | { ok: false; error: string }> {
  const playlistId = extractYouTubePlaylistId(rawInput);
  if (!playlistId) {
    return { ok: false, error: 'Valid YouTube playlist URL or ID (e.g. PL...) required.' };
  }
  try {
    const res = await fetch(`https://www.youtube.com/feeds/videos.xml?playlist_id=${encodeURIComponent(playlistId)}`, {
      cache: 'no-store',
    });
    if (!res.ok) {
      return { ok: false, error: `Playlist feed returned HTTP ${res.status}. Private or deleted playlists cannot be imported.` };
    }
    const xml = await res.text();
    const items = parseYouTubeAtomFeed(xml);
    if (!items.length) {
      return { ok: false, error: 'No public videos found in this playlist feed.' };
    }
    return { ok: true, playlistId, items };
  } catch {
    return {
      ok: false,
      error: 'Browser CORS blocked direct YouTube RSS fetch. Use the Windows .exe or Android app for direct playlist import.',
    };
  }
}

interface NetworkInformationLike {
  type?: string;
  effectiveType?: string;
  downlink?: number;
  rtt?: number;
  saveData?: boolean;
}

/** #36 Real network quality detection via Network Information API + navigator.onLine. */
export function detectNetworkQuality(): NetworkQualityStatus {
  const online = typeof navigator !== 'undefined' ? navigator.onLine !== false : true;
  if (!online) {
    return {
      connectionLabel: 'Offline',
      effectiveType: 'offline',
      saveData: true,
      recommended: '360p',
      supported: true,
      online: false,
      rttMs: 0,
      downlinkMbps: 0,
    };
  }
  const nav = navigator as Navigator & { connection?: NetworkInformationLike };
  const conn = nav.connection;
  if (!conn) {
    return {
      connectionLabel: 'Online (Standard)',
      effectiveType: 'unknown',
      saveData: false,
      recommended: '480p',
      supported: false,
      online: true,
      rttMs: 0,
      downlinkMbps: 0,
    };
  }
  const eff = (conn.effectiveType || '4g').toLowerCase();
  const netType = (conn.type || '').toLowerCase();
  const saveData = Boolean(conn.saveData);
  const downlink = typeof conn.downlink === 'number' ? conn.downlink : 0;
  const rttMs = typeof conn.rtt === 'number' && Number.isFinite(conn.rtt) ? Math.max(0, Math.round(conn.rtt)) : 0;

  let recommended: NetworkQualityRec = '480p';
  if (saveData || eff === 'slow-2g' || eff === '2g' || (downlink > 0 && downlink < 1.2) || rttMs > 450) {
    recommended = '360p';
  } else if (netType === 'wifi' || netType === 'ethernet' || (eff === '4g' && downlink >= 4)) {
    recommended = 'hd';
  } else if (eff === '3g') {
    recommended = '360p';
  }

  const labelParts = [
    netType ? netType.toUpperCase() : eff.toUpperCase(),
    downlink > 0 ? `${downlink.toFixed(1)} Mbps` : '',
    rttMs > 0 ? `${rttMs}ms RTT` : '',
    saveData ? 'Data Saver' : '',
  ].filter(Boolean);
  return {
    connectionLabel: labelParts.join(' · ') || 'Online',
    effectiveType: eff,
    saveData,
    recommended,
    supported: true,
    online: true,
    rttMs,
    downlinkMbps: downlink,
  };
}

let prevSampleBytes = 0;
let prevSampleTs = 0;

/** #37 Measure real transferred bytes & throughput using Resource Timing API. */
export function sampleLiveDataUsage(): DataUsageSnapshot {
  try {
    const entries = performance.getEntriesByType('resource') as PerformanceResourceTiming[];
    let total = 0;
    for (const e of entries) {
      const bytes = e.transferSize > 0 ? e.transferSize : e.encodedBodySize > 0 ? e.encodedBodySize : 0;
      total += bytes;
    }
    const now = performance.now();
    let speed = 0;
    if (prevSampleTs > 0 && now > prevSampleTs && total >= prevSampleBytes) {
      speed = ((total - prevSampleBytes) * 1000) / (now - prevSampleTs);
    }
    prevSampleBytes = total;
    prevSampleTs = now;
    return {
      totalTransferredBytes: total,
      speedBytesPerSec: speed,
      resourceCount: entries.length,
    };
  } catch {
    return { totalTransferredBytes: 0, speedBytesPerSec: 0, resourceCount: 0 };
  }
}

/** #38 Auto-classify offline downloads into clean folders. */
export function classifyOfflineFolder(title: string, channel: string): OfflineFolder {
  const hay = `${title} ${channel}`.toLowerCase();
  if (/(quran|tilawat|surah|waz|islamic|nasheed|hamd|naat|hadith|tafseer|gojol|ghazal islamic|কুরআন|তিলাওয়াত|ওয়াজ|সূরা|গজল|ইসলামিক|হাদিস)/i.test(hay)) {
    return 'Islamic';
  }
  if (/(natok|telefilm|drama|episode|ep\.?\s*\d|part\s*\d|cid|adaalat|crime patrol|পর্ব|নাটক|টেলিফিল্ম)/i.test(hay)) {
    return 'Natok';
  }
  if (/(full movie|bengali movie|bangla movie|hindi movie|dubbed movie|film|cinema|trailer|মুভি|সিনেমা|পূর্ণদৈর্ঘ্য)/i.test(hay)) {
    return 'Movies';
  }
  if (/(song|music|mp3|audio|official video|mv\b|lyrics|cover|remix|lofi|album|গান|সংগীত|মিউজিক)/i.test(hay)) {
    return 'Songs';
  }
  return 'Other';
}

/** #39 Real storage usage estimate, IndexedDB/Cache breakdown, persistence flag, + watched offline detection. */
export async function inspectWebStorageUsage(
  records: OfflineMediaRecord[],
  watchedIds: Set<string>,
): Promise<WebStorageSummary> {
  const offlineBytes = records.reduce((acc, r) => acc + Math.max(0, r.sizeBytes || 0), 0);
  const watchedRecords = records.filter((r) => {
    const baseId = r.id.replace(/_(mp4|mp3)$/i, '');
    return watchedIds.has(r.id) || watchedIds.has(baseId);
  });
  const watchedOfflineBytes = watchedRecords.reduce((acc, r) => acc + Math.max(0, r.sizeBytes || 0), 0);
  let usageBytes = offlineBytes;
  let quotaBytes = 0;
  let indexedDbBytes = offlineBytes;
  let cacheBytes = 0;
  let persisted = false;
  let estimateSupported = false;
  try {
    if (navigator.storage && typeof navigator.storage.estimate === 'function') {
      const est = await navigator.storage.estimate() as StorageEstimate & {
        usageDetails?: { indexedDB?: number; caches?: number };
      };
      usageBytes = typeof est.usage === 'number' ? est.usage : offlineBytes;
      quotaBytes = typeof est.quota === 'number' ? est.quota : 0;
      if (est.usageDetails) {
        if (typeof est.usageDetails.indexedDB === 'number') indexedDbBytes = est.usageDetails.indexedDB;
        if (typeof est.usageDetails.caches === 'number') cacheBytes = est.usageDetails.caches;
      }
      estimateSupported = true;
    }
    if (navigator.storage && typeof navigator.storage.persisted === 'function') {
      persisted = await navigator.storage.persisted();
    }
  } catch {
    estimateSupported = false;
  }
  return {
    offlineBytes,
    usageBytes,
    quotaBytes,
    indexedDbBytes,
    cacheBytes,
    persisted,
    watchedOfflineIds: watchedRecords.map((r) => r.id),
    watchedOfflineBytes,
    estimateSupported,
  };
}

/** Request browser persistent storage protection so offline downloads aren't evicted. */
export async function requestPersistentWebStorage(): Promise<boolean> {
  try {
    if (navigator.storage && typeof navigator.storage.persist === 'function') {
      return await navigator.storage.persist();
    }
    return false;
  } catch {
    return false;
  }
}

/** Delete browser Cache Storage entries (never touches IndexedDB offline downloads). */
export async function clearUnusedWebCaches(): Promise<number> {
  try {
    if (typeof caches === 'undefined' || typeof caches.keys !== 'function') return 0;
    const keys = await caches.keys();
    let deleted = 0;
    for (const k of keys) {
      if (await caches.delete(k)) deleted += 1;
    }
    return deleted;
  } catch {
    return 0;
  }
}

function encodeWavFromAudioBuffer(buffer: AudioBuffer, startSample: number, endSample: number): Blob {
  const numChannels = Math.min(2, Math.max(1, buffer.numberOfChannels));
  const sampleRate = buffer.sampleRate;
  const length = Math.max(1, endSample - startSample);
  const bytesPerSample = 2;
  const blockAlign = numChannels * bytesPerSample;
  const dataSize = length * blockAlign;
  const arrayBuf = new ArrayBuffer(44 + dataSize);
  const view = new DataView(arrayBuf);
  const writeStr = (offset: number, s: string) => {
    for (let i = 0; i < s.length; i++) view.setUint8(offset + i, s.charCodeAt(i));
  };
  writeStr(0, 'RIFF');
  view.setUint32(4, 36 + dataSize, true);
  writeStr(8, 'WAVE');
  writeStr(12, 'fmt ');
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true);
  view.setUint16(22, numChannels, true);
  view.setUint32(24, sampleRate, true);
  view.setUint32(28, sampleRate * blockAlign, true);
  view.setUint16(32, blockAlign, true);
  view.setUint16(34, 16, true);
  writeStr(36, 'data');
  view.setUint32(40, dataSize, true);

  const channels: Float32Array[] = [];
  for (let ch = 0; ch < numChannels; ch++) channels.push(buffer.getChannelData(ch));
  let offset = 44;
  for (let i = 0; i < length; i++) {
    for (let ch = 0; ch < numChannels; ch++) {
      const sample = Math.max(-1, Math.min(1, channels[ch][startSample + i] || 0));
      view.setInt16(offset, sample < 0 ? sample * 0x8000 : sample * 0x7fff, true);
      offset += 2;
    }
  }
  return new Blob([arrayBuf], { type: 'audio/wav' });
}

function triggerBlobDownload(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  window.setTimeout(() => URL.revokeObjectURL(url), 4000);
}

/** #41 Real local media clip trimmer for offline records (WAV for audio, WebM MediaRecorder for video). */
export async function trimOfflineRecordAndDownload(
  record: OfflineMediaRecord,
  startSec: number,
  endSec: number,
): Promise<{ ok: true; message: string } | { ok: false; error: string }> {
  const safeStart = Math.max(0, startSec);
  if (endSec <= safeStart + 0.5) {
    return { ok: false, error: 'End time must be at least 1 second after start time.' };
  }
  const blob = await getOfflineBlob(record.id);
  if (!blob || blob.size === 0) {
    return { ok: false, error: 'Offline media blob could not be read from local storage.' };
  }
  const safeBase = record.title.replace(/[^a-zA-Z0-9_-]+/g, '_').replace(/^_+|_+$/g, '').slice(0, 32) || 'clip';

  if (record.mimeType.startsWith('audio/')) {
    try {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      const ctx = new AudioCtx();
      try {
        const arr = await blob.arrayBuffer();
        const decoded = await ctx.decodeAudioData(arr);
        const startSample = Math.min(decoded.length - 1, Math.floor(safeStart * decoded.sampleRate));
        const endSample = Math.min(decoded.length, Math.floor(endSec * decoded.sampleRate));
        if (endSample <= startSample + 100) {
          return { ok: false, error: `Selected range exceeds audio duration (${decoded.duration.toFixed(1)}s).` };
        }
        const wav = encodeWavFromAudioBuffer(decoded, startSample, endSample);
        const filename = `${safeBase}_${Math.floor(safeStart)}s-${Math.floor(endSec)}s.wav`;
        triggerBlobDownload(wav, filename);
        return { ok: true, message: `Saved trimmed audio clip: ${filename}` };
      } finally {
        void ctx.close();
      }
    } catch {
      return { ok: false, error: 'Browser could not decode this audio format for trimming.' };
    }
  }

  // Video trim using real HTMLVideoElement.captureStream + MediaRecorder
  const video = document.createElement('video') as HTMLVideoElement & {
    captureStream?: () => MediaStream;
    mozCaptureStream?: () => MediaStream;
  };
  const srcUrl = URL.createObjectURL(blob);
  video.src = srcUrl;
  video.muted = false;
  video.playsInline = true;
  video.preload = 'auto';

  try {
    await new Promise<void>((resolve, reject) => {
      video.onloadedmetadata = () => resolve();
      video.onerror = () => reject(new Error('Could not load video metadata.'));
    });
    const clampedEnd = Math.min(video.duration || endSec, endSec);
    if (clampedEnd <= safeStart + 0.5) {
      return { ok: false, error: `Selected range exceeds video duration (${video.duration.toFixed(1)}s).` };
    }
    const stream = video.captureStream?.() ?? video.mozCaptureStream?.();
    if (!stream || typeof MediaRecorder === 'undefined') {
      return { ok: false, error: 'Your browser does not support video captureStream/MediaRecorder trimming.' };
    }
    const mimeType = MediaRecorder.isTypeSupported('video/webm;codecs=vp8,opus')
      ? 'video/webm;codecs=vp8,opus'
      : 'video/webm';
    const recorder = new MediaRecorder(stream, { mimeType });
    const chunks: Blob[] = [];
    recorder.ondataavailable = (ev) => {
      if (ev.data && ev.data.size > 0) chunks.push(ev.data);
    };
    const stopped = new Promise<void>((resolve) => {
      recorder.onstop = () => resolve();
    });
    video.currentTime = safeStart;
    await new Promise<void>((resolve) => {
      video.onseeked = () => resolve();
    });
    recorder.start(200);
    await video.play();
    await new Promise<void>((resolve) => {
      const check = () => {
        if (video.currentTime >= clampedEnd || video.ended) {
          video.pause();
          resolve();
        } else {
          window.setTimeout(check, 80);
        }
      };
      check();
    });
    recorder.stop();
    await stopped;
    const outBlob = new Blob(chunks, { type: 'video/webm' });
    const filename = `${safeBase}_${Math.floor(safeStart)}s-${Math.floor(clampedEnd)}s.webm`;
    triggerBlobDownload(outBlob, filename);
    return { ok: true, message: `Saved trimmed video clip: ${filename}` };
  } catch (err) {
    return {
      ok: false,
      error: err instanceof Error ? err.message : 'Video trimming failed.',
    };
  } finally {
    video.pause();
    video.src = '';
    URL.revokeObjectURL(srcUrl);
  }
}

export function moveHomeSection(order: HomeSectionId[], id: HomeSectionId, dir: -1 | 1): HomeSectionId[] {
  const idx = order.indexOf(id);
  const target = idx + dir;
  if (idx < 0 || target < 0 || target >= order.length) return order;
  const copy = [...order];
  const [moved] = copy.splice(idx, 1);
  copy.splice(target, 0, moved);
  return copy;
}
