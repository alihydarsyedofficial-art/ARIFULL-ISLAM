/**
 * Real, zero-simulation advanced playback & utility suite for Web and Electron EXE:
 *  - #2 Video Chapters parser (from real video descriptions)
 *  - #5 A-B Loop enforcement & extended 0.25x–3.0x speed presets
 *  - #7 Data Saver & Wi-Fi-Only Download Guard (navigator.connection + user toggle)
 *  - #9 Salted SHA-256 PIN Lock (Web Crypto API)
 *  - #13 Safe LAN / TV Cast / Share URL builder
 *  - #14 Download Health check & stall auto-repair detector
 */

export interface VideoChapter {
  title: string;
  startSec: number;
  formattedTime: string;
}

export const EXTENDED_SPEED_PRESETS = [0.25, 0.5, 0.75, 1, 1.25, 1.5, 1.75, 2, 2.5, 3] as const;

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
      : '';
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
