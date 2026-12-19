/**
 * Real, zero-simulation advanced playback & utility suite for Web and Electron EXE:
 *  - #1 SponsorBlock (https://sponsor.ajay.app/api/skipSegments + backend proxy fallback)
 *  - #2 Video Chapters parser (from real video descriptions)
 *  - #5 A-B Loop enforcement & extended 0.25x–3.0x speed presets
 *  - #7 Data Saver & Wi-Fi-Only Download Guard (navigator.connection + user toggle)
 *  - #9 Salted SHA-256 PIN Lock (Web Crypto API)
 *  - #13 Safe LAN / TV Cast / Share URL builder
 *  - #14 Download Health check & stall auto-repair detector
 */

export interface SponsorSegment {
  uuid: string;
  startSec: number;
  endSec: number;
  category: string;
  label: string;
}

export interface VideoChapter {
  title: string;
  startSec: number;
  formattedTime: string;
}

export const EXTENDED_SPEED_PRESETS = [0.25, 0.5, 0.75, 1, 1.25, 1.5, 1.75, 2, 2.5, 3] as const;

export const SPONSORBLOCK_CATEGORIES = [
  'sponsor',
  'intro',
  'outro',
  'selfpromo',
  'interaction',
  'music_offtopic',
] as const;

const sbCache = new Map<string, { ts: number; segments: SponsorSegment[] }>();
const SB_CACHE_TTL_MS = 15 * 60 * 1000;

function sponsorLabel(category: string): string {
  switch ((category || '').toLowerCase()) {
    case 'sponsor':
      return 'Sponsor';
    case 'intro':
      return 'Intro';
    case 'outro':
      return 'Outro';
    case 'selfpromo':
      return 'Self-Promo';
    case 'interaction':
      return 'Subscribe Reminder';
    case 'music_offtopic':
      return 'Non-Music';
    default:
      return 'Skipped Segment';
  }
}

export function parseSponsorSegmentsJson(raw: unknown): SponsorSegment[] {
  const arr = Array.isArray(raw)
    ? raw
    : raw && typeof raw === 'object' && Array.isArray((raw as { segments?: unknown[] }).segments)
      ? (raw as { segments: unknown[] }).segments
      : [];
  const out: SponsorSegment[] = [];
  for (let i = 0; i < arr.length; i++) {
    const item = arr[i] as { UUID?: string; segment?: number[]; category?: string };
    if (!item || !Array.isArray(item.segment) || item.segment.length < 2) continue;
    const startSec = Number(item.segment[0]);
    const endSec = Number(item.segment[1]);
    if (!Number.isFinite(startSec) || !Number.isFinite(endSec) || endSec <= startSec + 0.5) continue;
    const category = String(item.category || 'sponsor');
    out.push({
      uuid: String(item.UUID || `sb_${i}`),
      startSec,
      endSec,
      category,
      label: sponsorLabel(category),
    });
  }
  return out.sort((a, b) => a.startSec - b.startSec);
}

export function findActiveSponsorSegment(
  segments: SponsorSegment[],
  currentSec: number,
  skippedSet: Set<string>,
): SponsorSegment | null {
  for (const seg of segments) {
    if (!skippedSet.has(seg.uuid) && currentSec >= seg.startSec && currentSec < seg.endSec - 0.35) {
      return seg;
    }
  }
  return null;
}

export async function fetchSponsorSegments(
  videoId: string,
  apiBase = '',
): Promise<SponsorSegment[]> {
  const cleanId = String(videoId || '').trim();
  if (!/^[A-Za-z0-9_-]{11}$/.test(cleanId)) return [];
  const now = Date.now();
  const cached = sbCache.get(cleanId);
  if (cached && now - cached.ts < SB_CACHE_TTL_MS) return cached.segments;

  const cats = encodeURIComponent(JSON.stringify(SPONSORBLOCK_CATEGORIES));
  const endpoints = [
    apiBase
      ? `${apiBase.replace(/\/+$/, '')}/api/yt?action=sponsorblock&videoId=${cleanId}`
      : `/api/yt?action=sponsorblock&videoId=${cleanId}`,
    `https://sponsor.ajay.app/api/skipSegments?videoID=${cleanId}&categories=${cats}`,
  ];

  let segments: SponsorSegment[] = [];
  for (const url of endpoints) {
    try {
      const res = await fetch(url, { headers: { Accept: 'application/json' } });
      if (res.status === 404) {
        segments = [];
        break;
      }
      if (!res.ok) continue;
      const data = await res.json();
      segments = parseSponsorSegmentsJson(data);
      break;
    } catch {
      continue;
    }
  }
  sbCache.set(cleanId, { ts: now, segments });
  return segments;
}

export function formatTimestamp(totalSec: number): string {
  const s = Math.max(0, Math.floor(totalSec));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = s % 60;
  const pad = (n: number) => String(n).padStart(2, '0');
  return h > 0 ? `${h}:${pad(m)}:${pad(sec)}` : `${m}:${pad(sec)}`;
}

export function parseVideoChapters(description?: string | null): VideoChapter[] {
  if (!description || !description.trim()) return [];
  const lineRegex = /^\s*[\[(]?(\d{1,2}):(\d{2})(?::(\d{2}))?[\])]?\s*[-–—:|•]?\s*(.{2,90}?)\s*$/;
  const bySec = new Map<number, string>();
  for (const line of description.split(/\r?\n/)) {
    const m = line.match(lineRegex);
    if (!m) continue;
    const g1 = Number(m[1]);
    const g2 = Number(m[2]);
    const g3 = m[3] ? Number(m[3]) : null;
    if (g2 >= 60 || (g3 !== null && g3 >= 60)) continue;
    const startSec = g3 !== null ? g1 * 3600 + g2 * 60 + g3 : g1 * 60 + g2;
    const title = m[4].trim().replace(/[-–—:]+$/, '').trim();
    if (title.length >= 2 && !bySec.has(startSec)) {
      bySec.set(startSec, title);
    }
  }
  const chapters = Array.from(bySec.entries())
    .sort((a, b) => a[0] - b[0])
    .map(([startSec, title]) => ({
      title,
      startSec,
      formattedTime: formatTimestamp(startSec),
    }));
  return chapters.length >= 2 ? chapters : [];
}

export function getActiveChapterIndex(chapters: VideoChapter[], currentSec: number): number {
  if (!chapters.length) return -1;
  let active = 0;
  for (let i = 0; i < chapters.length; i++) {
    if (currentSec >= chapters[i].startSec) active = i;
    else break;
  }
  return active;
}

export function resolveAbLoopJump(
  currentSec: number,
  loopA: number | null,
  loopB: number | null,
): number | null {
  if (loopA === null || loopB === null) return null;
  if (loopB <= loopA + 0.5) return null;
  if (currentSec >= loopB) return loopA;
  return null;
}

export function isOnMeteredNetwork(): boolean {
  if (typeof navigator === 'undefined') return false;
  const conn = (navigator as unknown as { connection?: { type?: string; saveData?: boolean } })
    .connection;
  if (!conn) return false;
  if (conn.saveData) return true;
  return conn.type === 'cellular' || conn.type === 'wimax';
}

export function shouldBlockDownloadForWifiOnly(wifiOnly: boolean): boolean {
  if (!wifiOnly) return false;
  return isOnMeteredNetwork();
}

export function getRecommendedMaxHeight(dataSaverEnabled: boolean): number {
  if (!dataSaverEnabled) return 1080;
  return isOnMeteredNetwork() ? 360 : 480;
}

export async function hashPinSalted(pin: string, salt = 'tricka4if_pin_v1'): Promise<string> {
  const clean = String(pin || '').trim();
  if (!clean) return '';
  const data = new TextEncoder().encode(`${salt}:${clean}`);
  if (typeof crypto !== 'undefined' && crypto.subtle?.digest) {
    const digest = await crypto.subtle.digest('SHA-256', data);
    return Array.from(new Uint8Array(digest))
      .map((b) => b.toString(16).padStart(2, '0'))
      .join('');
  }
  // Deterministic fallback hash only if Web Crypto is unavailable (non-browser Node tests)
  let h = 2166136261;
  for (let i = 0; i < data.length; i++) {
    h ^= data[i];
    h = Math.imul(h, 16777619);
  }
  return `fnv_${(h >>> 0).toString(16).padStart(8, '0')}`;
}

export function buildSafeShareUrl(videoIdOrUrl: string, title?: string): {
  url: string;
  text: string;
} {
  const raw = String(videoIdOrUrl || '').trim();
  const isYtId = /^[A-Za-z0-9_-]{11}$/.test(raw);
  const url = isYtId
    ? `https://youtu.be/${raw}`
    : /^https:\/\//i.test(raw)
      ? raw
      : 'https://trick-a4if.vercel.app';
  const label = title ? `${title.trim()} — TRICK A4IF TUBE` : 'TRICK A4IF TUBE';
  return { url, text: `${label}\n${url}` };
}

export interface DownloadHealthStatus {
  healthy: boolean;
  reason: string;
  shouldAutoRepair: boolean;
}

export function evaluateDownloadBlobHealth(bytes: Uint8Array): DownloadHealthStatus {
  if (!bytes || bytes.byteLength === 0) {
    return { healthy: false, reason: 'Empty (0 byte) download', shouldAutoRepair: true };
  }
  if (bytes.byteLength < 16 * 1024) {
    const head = new TextDecoder().decode(bytes.subarray(0, 128)).toLowerCase();
    if (head.includes('<!doctype') || head.includes('<html') || head.includes('"error"')) {
      return {
        healthy: false,
        reason: 'Error HTML saved instead of media',
        shouldAutoRepair: true,
      };
    }
    return {
      healthy: false,
      reason: `Truncated payload (${bytes.byteLength} bytes)`,
      shouldAutoRepair: true,
    };
  }
  return {
    healthy: true,
    reason: `Healthy (${Math.round(bytes.byteLength / 1024)} KB)`,
    shouldAutoRepair: false,
  };
}
