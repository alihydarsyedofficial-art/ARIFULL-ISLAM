import { getAllOfflineMedia, saveOfflineMedia } from './offlineDb';
import type { MediaItem } from '../types';

export interface NetworkProfile {
  isWifiOrUnmetered: boolean;
  isSlowNetwork: boolean;
  effectiveType: string;
  downlinkMbps: number;
  saveData: boolean;
}

interface NavigatorConnectionLike {
  type?: string;
  effectiveType?: string;
  downlink?: number;
  saveData?: boolean;
}

export function detectNetworkProfile(): NetworkProfile {
  const nav = typeof navigator !== 'undefined' ? (navigator as Navigator & { connection?: NavigatorConnectionLike }) : null;
  const conn = nav?.connection;
  const rawType = String(conn?.type || '').toLowerCase();
  const effectiveType = String(conn?.effectiveType || '4g').toLowerCase();
  const downlinkMbps = Number(conn?.downlink || 10);
  const saveData = Boolean(conn?.saveData);
  const isSlowNetwork =
    saveData ||
    effectiveType === 'slow-2g' ||
    effectiveType === '2g' ||
    effectiveType === '3g' ||
    downlinkMbps < 1.8;
  const isWifiOrUnmetered =
    !saveData &&
    (rawType === 'wifi' ||
      rawType === 'ethernet' ||
      (!rawType && effectiveType === '4g' && downlinkMbps >= 4.5));
  return {
    isWifiOrUnmetered,
    isSlowNetwork,
    effectiveType,
    downlinkMbps,
    saveData,
  };
}

export interface TurboProgressInfo {
  pct: number;
  downloadedBytes: number;
  totalBytes: number;
  speedBytesPerSec: number;
  activeThreads: number;
  turboActive: boolean;
}

export interface TurboDownloadResult {
  buffer: ArrayBuffer;
  contentType: string;
  upstreamContentType: string;
  sourceUrl: string;
  usedTurboParallel: boolean;
}

/**
 * Adaptive Turbo Multi-Connection Parallel Range Downloader.
 * - Splits downloads into adaptive chunks (512 KB on slow networks so chunks never time out,
 *   1.5 MB on fast Wi-Fi) and pulls 4-6 chunks in parallel across healthy CDN mirrors.
 * - Automatically retries failed chunks up to 4x with backoff + mirror URL rotation so even
 *   on very slow or unstable connections, downloaded bytes are never lost.
 */
export async function downloadMediaTurbo(options: {
  candidateUrls: string[];
  signal?: AbortSignal;
  onProgress?: (info: TurboProgressInfo) => void;
}): Promise<TurboDownloadResult> {
  const urls = options.candidateUrls.filter(Boolean);
  if (urls.length === 0) {
    throw new Error('No downloadable stream URLs available.');
  }

  const net = detectNetworkProfile();
  const concurrency = net.isSlowNetwork ? 4 : 6;
  const chunkSize = net.isSlowNetwork ? 512 * 1024 : 1536 * 1024;
  const startTimeMs = Date.now();

  let probeUrl = urls[0];
  let totalBytes = 0;
  let supportsRanges = false;
  let detectedContentType = '';
  let detectedUpstreamType = '';

  // 1) Fast Range probe (bytes=0-1) to detect total size & partial-content support across mirrors
  for (const url of urls) {
    try {
      const ctrl = new AbortController();
      const onAbort = () => ctrl.abort();
      options.signal?.addEventListener('abort', onAbort, { once: true });
      const timer = window.setTimeout(() => ctrl.abort(), 7000);
      try {
        const res = await fetch(url, {
          headers: { Range: 'bytes=0-1' },
          signal: ctrl.signal,
        });
        if (res.status === 206) {
          const cr = res.headers.get('content-range') || '';
          const match = /\/(\d+)$/.exec(cr);
          const total = match ? Number(match[1]) : 0;
          if (total > 0) {
            probeUrl = url;
            totalBytes = total;
            supportsRanges = true;
            detectedContentType = res.headers.get('content-type') || '';
            detectedUpstreamType = res.headers.get('x-upstream-content-type') || '';
            // Consume tiny 2-byte body cleanly
            await res.arrayBuffer().catch(() => undefined);
            break;
          }
        } else if (res.ok) {
          const cl = Number(res.headers.get('content-length') || 0);
          probeUrl = url;
          totalBytes = cl;
          detectedContentType = res.headers.get('content-type') || '';
          detectedUpstreamType = res.headers.get('x-upstream-content-type') || '';
          // Abort full body download from probe if we only wanted headers
          ctrl.abort();
          break;
        }
      } finally {
        window.clearTimeout(timer);
        options.signal?.removeEventListener('abort', onAbort);
      }
    } catch {
      if (options.signal?.aborted) throw new DOMException('Aborted', 'AbortError');
    }
  }

  // 2) Parallel Turbo Multi-Chunk Download when server supports HTTP 206 Range and file >= 768 KB
  if (supportsRanges && totalBytes >= 768 * 1024 && totalBytes <= 420 * 1024 * 1024) {
    const orderedUrls = [probeUrl, ...urls.filter((u) => u !== probeUrl)];
    const ranges: Array<{ idx: number; start: number; end: number }> = [];
    let offset = 0;
    let idx = 0;
    while (offset < totalBytes) {
      const end = Math.min(totalBytes - 1, offset + chunkSize - 1);
      ranges.push({ idx, start: offset, end });
      offset = end + 1;
      idx++;
    }

    const parts = new Array<Uint8Array>(ranges.length);
    let nextRangeCursor = 0;
    let downloadedBytes = 0;
    let activeThreads = 0;
    let failedHardError: Error | null = null;

    const emitProgress = () => {
      const elapsedSec = Math.max(0.15, (Date.now() - startTimeMs) / 1000);
      const speedBytesPerSec = Math.round(downloadedBytes / elapsedSec);
      const pct = Math.min(99, Math.round((downloadedBytes / totalBytes) * 100));
      options.onProgress?.({
        pct,
        downloadedBytes,
        totalBytes,
        speedBytesPerSec,
        activeThreads,
        turboActive: true,
      });
    };

    const fetchChunkWithRetry = async (chunk: { idx: number; start: number; end: number }) => {
      const expectedLen = chunk.end - chunk.start + 1;
      let lastErr: Error = new Error('Chunk fetch failed');

      for (let attempt = 0; attempt < 4; attempt++) {
        if (options.signal?.aborted) {
          throw new DOMException('Aborted', 'AbortError');
        }
        const targetUrl = orderedUrls[(chunk.idx + attempt) % orderedUrls.length];
        const ctrl = new AbortController();
        const onAbort = () => ctrl.abort();
        options.signal?.addEventListener('abort', onAbort, { once: true });
        const timeoutMs = net.isSlowNetwork ? 24000 : 14000;
        const timer = window.setTimeout(() => ctrl.abort(), timeoutMs);
        try {
          const res = await fetch(targetUrl, {
            headers: { Range: `bytes=${chunk.start}-${chunk.end}` },
            signal: ctrl.signal,
          });
          if (res.status === 206 || (res.ok && ranges.length === 1)) {
            const ab = await res.arrayBuffer();
            if (ab.byteLength === expectedLen || (chunk.end === totalBytes - 1 && ab.byteLength > 0)) {
              parts[chunk.idx] = new Uint8Array(ab);
              downloadedBytes += ab.byteLength;
              emitProgress();
              return;
            }
            lastErr = new Error(`Short chunk ${ab.byteLength}/${expectedLen}`);
          } else {
            lastErr = new Error(`HTTP ${res.status}`);
          }
        } catch (err) {
          if (options.signal?.aborted) throw err;
          lastErr = err instanceof Error ? err : new Error('Chunk timeout');
        } finally {
          window.clearTimeout(timer);
          options.signal?.removeEventListener('abort', onAbort);
        }
        await new Promise((r) => window.setTimeout(r, 280 * (attempt + 1)));
      }
      throw lastErr;
    };

    const worker = async () => {
      activeThreads++;
      try {
        while (!failedHardError && !options.signal?.aborted) {
          const cursor = nextRangeCursor++;
          if (cursor >= ranges.length) break;
          await fetchChunkWithRetry(ranges[cursor]);
        }
      } catch (err) {
        if (!failedHardError) {
          failedHardError = err instanceof Error ? err : new Error('Turbo download failed');
        }
      } finally {
        activeThreads = Math.max(0, activeThreads - 1);
      }
    };

    try {
      const workerCount = Math.min(concurrency, ranges.length);
      await Promise.all(Array.from({ length: workerCount }, () => worker()));
      if (!failedHardError && parts.every(Boolean)) {
        const merged = new Uint8Array(totalBytes);
        let writePos = 0;
        for (const p of parts) {
          merged.set(p, writePos);
          writePos += p.byteLength;
        }
        options.onProgress?.({
          pct: 100,
          downloadedBytes: totalBytes,
          totalBytes,
          speedBytesPerSec: Math.round(totalBytes / Math.max(0.15, (Date.now() - startTimeMs) / 1000)),
          activeThreads: 0,
          turboActive: true,
        });
        return {
          buffer: merged.buffer,
          contentType: detectedContentType,
          upstreamContentType: detectedUpstreamType,
          sourceUrl: probeUrl,
          usedTurboParallel: true,
        };
      }
    } catch {
      if (options.signal?.aborted) throw new DOMException('Aborted', 'AbortError');
      // Fall through cleanly to single-stream fallback below
    }
  }

  // 3) Resilient single-stream fallback across all mirrors (for non-Range servers or small files)
  let lastError: Error = new Error('Stream download failed');
  for (const url of urls) {
    try {
      const res = await fetch(url, { signal: options.signal });
      if (!res.ok) {
        lastError = new Error(`HTTP ${res.status}`);
        continue;
      }
      const total = Number(res.headers.get('content-length') || totalBytes || 0);
      const ct = res.headers.get('content-type') || detectedContentType;
      const upstreamCt = res.headers.get('x-upstream-content-type') || detectedUpstreamType;

      if (!res.body) {
        const ab = await res.arrayBuffer();
        return {
          buffer: ab,
          contentType: ct,
          upstreamContentType: upstreamCt,
          sourceUrl: url,
          usedTurboParallel: false,
        };
      }

      const reader = res.body.getReader();
      const chunks: Uint8Array[] = [];
      let received = 0;
      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        if (value) {
          chunks.push(value);
          received += value.byteLength;
          const elapsedSec = Math.max(0.15, (Date.now() - startTimeMs) / 1000);
          options.onProgress?.({
            pct: total > 0 ? Math.min(99, Math.round((received / total) * 100)) : 50,
            downloadedBytes: received,
            totalBytes: total || received,
            speedBytesPerSec: Math.round(received / elapsedSec),
            activeThreads: 1,
            turboActive: false,
          });
        }
      }
      const merged = new Uint8Array(received);
      let pos = 0;
      for (const c of chunks) {
        merged.set(c, pos);
        pos += c.byteLength;
      }
      return {
        buffer: merged.buffer,
        contentType: ct,
        upstreamContentType: upstreamCt,
        sourceUrl: url,
        usedTurboParallel: false,
      };
    } catch (err) {
      if (options.signal?.aborted) throw err;
      lastError = err instanceof Error ? err : new Error('Download stream interrupted');
    }
  }
  throw lastError;
}

const WIFI_BACKUP_INFLIGHT = new Set<string>();
const WIFI_BACKUP_DONE = new Set<string>();
const WIFI_BACKUP_MAX_VIDEO_BYTES = 110 * 1024 * 1024; // Cap automatic Wi-Fi backup at 110 MB per video

/**
 * Wi-Fi Smart Backup Engine:
 * When the device is on Wi-Fi / unmetered high-speed network and watching a YouTube video,
 * silently caches a clean playback backup in IndexedDB Offline Library in the background
 * (without interrupting the player) so sudden network drops or replays stay 100% smooth.
 */
export async function maybeBackupPlayingVideoOnWifi(options: {
  item: MediaItem;
  candidateUrls: string[];
  onSaved?: () => void;
}): Promise<boolean> {
  const { item, candidateUrls } = options;
  if (!item?.id || item.source !== 'YOUTUBE' || candidateUrls.length === 0) return false;
  if (WIFI_BACKUP_INFLIGHT.has(item.id) || WIFI_BACKUP_DONE.has(item.id)) return false;

  const net = detectNetworkProfile();
  if (!net.isWifiOrUnmetered || net.saveData) return false;

  const backupId = `${item.id}_mp4`;
  WIFI_BACKUP_INFLIGHT.add(item.id);
  try {
    const existing = await getAllOfflineMedia().catch(() => []);
    if (existing.some((r) => r.id === backupId || r.id === item.id)) {
      WIFI_BACKUP_DONE.add(item.id);
      return false;
    }

    // Check size before committing Wi-Fi backup so we never bloat browser storage
    const probeUrl = candidateUrls[0];
    const probeRes = await fetch(probeUrl, { headers: { Range: 'bytes=0-1' } }).catch(() => null);
    if (!probeRes || (!probeRes.ok && probeRes.status !== 206)) return false;
    const cr = probeRes.headers.get('content-range') || '';
    const m = /\/(\d+)$/.exec(cr);
    const totalBytes = m ? Number(m[1]) : Number(probeRes.headers.get('content-length') || 0);
    await probeRes.arrayBuffer().catch(() => undefined);
    if (totalBytes <= 0 || totalBytes > WIFI_BACKUP_MAX_VIDEO_BYTES) {
      return false;
    }

    const result = await downloadMediaTurbo({ candidateUrls });
    if (result.buffer.byteLength < 64 * 1024) return false;
    const mime =
      result.upstreamContentType && result.upstreamContentType.startsWith('video/')
        ? result.upstreamContentType.split(';')[0]
        : 'video/mp4';

    await saveOfflineMedia({
      id: backupId,
      title: item.title,
      channel: item.channel,
      thumbnailUrl: item.thumbnailUrl || '',
      mimeType: mime,
      sizeBytes: result.buffer.byteLength,
      createdAt: Date.now(),
      blob: new Blob([result.buffer], { type: mime }),
    });
    WIFI_BACKUP_DONE.add(item.id);
    options.onSaved?.();
    return true;
  } catch {
    return false;
  } finally {
    WIFI_BACKUP_INFLIGHT.delete(item.id);
  }
}

/**
 * Decodes & warms up video thumbnail bitmaps in the browser cache in the background
 * so feed cards render without flicker.
 */
export function prewarmThumbnailsBackground(items: MediaItem[], limit = 8): void {
  if (typeof window === 'undefined' || typeof Image === 'undefined') return;
  for (const item of items.slice(0, limit)) {
    const url = item?.thumbnailUrl;
    if (!url || !url.startsWith('https://')) continue;
    try {
      const img = new Image();
      img.decoding = 'async';
      img.src = url;
    } catch {
      // ignore
    }
  }
}
