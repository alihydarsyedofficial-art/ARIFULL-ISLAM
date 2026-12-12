import type { ResolvedDownloadMetadata } from './downloadFormat';

function isSlowNetworkConnection(): boolean {
  const nav =
    typeof navigator !== 'undefined'
      ? (navigator as Navigator & {
          connection?: { effectiveType?: string; downlink?: number; saveData?: boolean };
        })
      : null;
  const conn = nav?.connection;
  if (!conn) return false;
  const eff = String(conn.effectiveType || '4g').toLowerCase();
  const downlink = Number(conn.downlink || 10);
  return (
    Boolean(conn.saveData) ||
    eff === 'slow-2g' ||
    eff === '2g' ||
    eff === '3g' ||
    downlink < 1.8
  );
}

function defaultResolveMetadata(
  requestedFormat: 'mp4' | 'mp3',
  candidateMime: string,
  responseContentType: string,
  firstChunk: ArrayBuffer,
): ResolvedDownloadMetadata {
  const bytes = new Uint8Array(firstChunk, 0, Math.min(firstChunk.byteLength, 32));
  const cleanResp = String(responseContentType || '').split(';')[0].trim().toLowerCase();
  const cleanCand = String(candidateMime || '').split(';')[0].trim().toLowerCase();
  const isMp4 =
    bytes.length >= 8 &&
    bytes[4] === 0x66 &&
    bytes[5] === 0x74 &&
    bytes[6] === 0x79 &&
    bytes[7] === 0x70;
  const isMp3 = bytes.length >= 3 && bytes[0] === 0x49 && bytes[1] === 0x44 && bytes[2] === 0x33;
  const isAac = bytes.length >= 2 && bytes[0] === 0xff && (bytes[1] & 0xf6) === 0xf0;
  if (isMp3) return { mimeType: 'audio/mpeg', extension: 'mp3', isAudio: true, container: 'mp3' };
  if (isAac) return { mimeType: 'audio/aac', extension: 'aac', isAudio: true, container: 'aac' };
  if (isMp4) {
    const isAudio = requestedFormat === 'mp3' || cleanResp.startsWith('audio/') || cleanCand.startsWith('audio/');
    return isAudio
      ? { mimeType: 'audio/mp4', extension: 'm4a', isAudio: true, container: 'mp4' }
      : { mimeType: 'video/mp4', extension: 'mp4', isAudio: false, container: 'mp4' };
  }
  const fallbackAudio = requestedFormat === 'mp3' || cleanResp.startsWith('audio/');
  return fallbackAudio
    ? { mimeType: cleanResp.startsWith('audio/') ? cleanResp : 'audio/mp4', extension: 'm4a', isAudio: true, container: 'mp4' }
    : { mimeType: cleanResp.startsWith('video/') ? cleanResp : 'video/mp4', extension: 'mp4', isAudio: false, container: 'mp4' };
}

function defaultIsMetadataCompatible(
  requestedFormat: 'mp4' | 'mp3',
  meta: ResolvedDownloadMetadata,
  allowMuxedAudioFallback = true,
): boolean {
  const mime = String(meta.mimeType || '').split(';')[0].trim().toLowerCase();
  if (requestedFormat === 'mp3') {
    if (meta.isAudio || mime.startsWith('audio/')) return true;
    return allowMuxedAudioFallback && (mime === 'video/mp4' || mime === 'video/webm');
  }
  return !meta.isAudio && (mime.startsWith('video/') || mime === 'application/octet-stream');
}

/**
 * Cooperative Pause/Cancel signal for Web queued downloads.
 * Mirrors Android's `DownloadControlSignal`: calling `pause()` or `cancel()`
 * immediately aborts any in-flight `fetch` AbortControllers so network I/O stops
 * on the exact chunk boundary without wasting bandwidth.
 */
export class WebDownloadControlSignal {
  private paused = false;
  private cancelled = false;
  private readonly controllers = new Set<AbortController>();

  pause(): void {
    this.paused = true;
    this.abortAll();
  }

  cancel(): void {
    this.cancelled = true;
    this.abortAll();
  }

  isPaused(): boolean {
    return this.paused;
  }

  isCancelled(): boolean {
    return this.cancelled;
  }

  isStopped(): boolean {
    return this.paused || this.cancelled;
  }

  register(ctrl: AbortController): void {
    this.controllers.add(ctrl);
    if (this.isStopped()) {
      try {
        ctrl.abort();
      } catch {
        // ignore
      }
    }
  }

  unregister(ctrl: AbortController): void {
    this.controllers.delete(ctrl);
  }

  private abortAll(): void {
    for (const ctrl of this.controllers) {
      try {
        ctrl.abort();
      } catch {
        // ignore
      }
    }
    this.controllers.clear();
  }
}

/**
 * Contiguous byte-exact partial session retained across Pause -> Resume.
 * Because chunks are fetched strictly sequentially (Range: bytes=offset-end),
 * every completed byte in `chunks` forms a valid contiguous prefix `[0, downloadedBytes)`.
 */
export interface ResumableRangeSession {
  chunks: Uint8Array[];
  downloadedBytes: number;
  totalBytes: number;
  supportsRange: boolean;
  resolvedMeta: ResolvedDownloadMetadata | null;
  resumableProxyUrl: string;
  candidateMime: string;
  allowMuxedAudioFallback: boolean;
  hlsSegments?: Uint8Array[];
  hlsNextIndex?: number;
  hlsTotalSegments?: number;
  hlsManifestUrl?: string;
  hlsUaKey?: string;
  hlsFirstSegMime?: string;
  hlsHeaderSample?: Uint8Array;
  hlsHeaderLen?: number;
}

export function createResumableRangeSession(): ResumableRangeSession {
  return {
    chunks: [],
    downloadedBytes: 0,
    totalBytes: 0,
    supportsRange: false,
    resolvedMeta: null,
    resumableProxyUrl: '',
    candidateMime: '',
    allowMuxedAudioFallback: false,
  };
}

export function resetResumableSession(session: ResumableRangeSession): void {
  session.chunks = [];
  session.downloadedBytes = 0;
  session.totalBytes = 0;
  session.supportsRange = false;
  session.resolvedMeta = null;
  session.hlsSegments = undefined;
  session.hlsNextIndex = undefined;
  session.hlsTotalSegments = undefined;
  session.hlsManifestUrl = undefined;
  session.hlsUaKey = undefined;
  session.hlsFirstSegMime = undefined;
  session.hlsHeaderSample = undefined;
  session.hlsHeaderLen = undefined;
}

export interface ResumableDownloadProgress {
  downloadedBytes: number;
  totalBytes: number;
  percent: number;
  speedBytesPerSec: number;
  chunkIndex: number;
  totalChunks: number;
}

export interface ResumableDownloadOutcome {
  ok: boolean;
  paused?: boolean;
  cancelled?: boolean;
  expiredUrl?: boolean;
  blob?: Blob;
  meta?: ResolvedDownloadMetadata;
  session: ResumableRangeSession;
  error?: string;
  httpStatus?: number;
}

const DEFAULT_FAST_CHUNK_BYTES = 1024 * 1024; // 1 MB contiguous slices on fast/Wi-Fi
const DEFAULT_SLOW_CHUNK_BYTES = 512 * 1024; // 512 KB contiguous slices on slow networks

function extractHeaderMime(res: Response): {
  rawContentType: string;
  headerMime: string;
} {
  const rawContentTypeFull = String(res.headers.get('content-type') || '').trim();
  const rawContentType = rawContentTypeFull.split(';')[0].trim().toLowerCase();
  const upstreamContentType = String(res.headers.get('x-upstream-content-type') || '').trim();
  const resolvedHeaderMimeFull = String(res.headers.get('x-resolved-media-mime') || '').trim();
  const resolvedHeaderMime = resolvedHeaderMimeFull.split(';')[0].trim().toLowerCase();

  const headerMime =
    resolvedHeaderMime && resolvedHeaderMime !== 'application/octet-stream'
      ? upstreamContentType.toLowerCase().includes('codecs=') &&
        upstreamContentType.split(';')[0].trim().toLowerCase() === resolvedHeaderMime
        ? upstreamContentType
        : resolvedHeaderMimeFull
      : rawContentTypeFull || upstreamContentType;

  return { rawContentType, headerMime };
}

function isRejectedNonMediaType(rawContentType: string): boolean {
  if (!rawContentType) return false;
  return (
    rawContentType.startsWith('text/') ||
    rawContentType.includes('application/json') ||
    rawContentType.includes('application/xml') ||
    rawContentType.includes('mpegurl')
  );
}

function extractPrefixBytes(chunks: Uint8Array[], maxBytes = 200): Uint8Array {
  let total = 0;
  for (const c of chunks) {
    total += c.byteLength;
    if (total >= maxBytes) break;
  }
  const len = Math.min(maxBytes, total);
  const out = new Uint8Array(len);
  let pos = 0;
  for (const c of chunks) {
    if (pos >= len) break;
    const take = Math.min(c.byteLength, len - pos);
    out.set(c.subarray(0, take), pos);
    pos += take;
  }
  return out;
}

function toOwnedArrayBuffer(bytes: Uint8Array): ArrayBuffer {
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  return copy.buffer;
}

/**
 * Pause/Resume-safe contiguous HTTP Range downloader.
 *
 * - Fetches sequential slices (`Range: bytes=offset-end`) and appends every received
 *   byte directly into `session.chunks` so pausing at any moment retains 100% of
 *   downloaded progress and resumes cleanly from `Range: bytes=<downloadedBytes>-...`.
 * - Automatically detects expired signed URLs (HTTP 403/410) during resume so the caller
 *   can refresh stream URLs and continue from the saved byte offset.
 */
export async function fetchResumableRangeMedia(options: {
  proxyUrl: string;
  format: 'mp4' | 'mp3';
  candidateMime: string;
  allowMuxedAudioFallback?: boolean;
  session: ResumableRangeSession;
  control: WebDownloadControlSignal;
  chunkBytes?: number;
  inactivityTimeoutMs?: number;
  resolveMetadata?: (
    requestedFormat: 'mp4' | 'mp3',
    candidateMime: string,
    responseContentType: string,
    firstChunk: ArrayBuffer,
  ) => ResolvedDownloadMetadata;
  isMetadataCompatible?: (
    requestedFormat: 'mp4' | 'mp3',
    meta: ResolvedDownloadMetadata,
    allowMuxedAudioFallback?: boolean,
  ) => boolean;
  onProgress?: (progress: ResumableDownloadProgress) => void;
}): Promise<ResumableDownloadOutcome> {
  const {
    proxyUrl,
    format,
    candidateMime,
    allowMuxedAudioFallback = false,
    session,
    control,
    onProgress,
  } = options;
  const resolveMetadataFn = options.resolveMetadata ?? defaultResolveMetadata;
  const isCompatibleFn = options.isMetadataCompatible ?? defaultIsMetadataCompatible;

  if (control.isCancelled()) {
    resetResumableSession(session);
    return { ok: false, cancelled: true, session };
  }
  if (control.isPaused()) {
    return { ok: false, paused: true, session };
  }

  const isSlowNet = isSlowNetworkConnection();
  const chunkSize =
    options.chunkBytes && options.chunkBytes >= 16 * 1024
      ? options.chunkBytes
      : isSlowNet
        ? DEFAULT_SLOW_CHUNK_BYTES
        : DEFAULT_FAST_CHUNK_BYTES;
  const inactivityTimeoutMs =
    options.inactivityTimeoutMs ?? (isSlowNet ? 30_000 : 22_000);

  session.resumableProxyUrl = proxyUrl;
  session.candidateMime = candidateMime;
  session.allowMuxedAudioFallback = allowMuxedAudioFallback;

  const sessionStartMs = Date.now();
  const startOffsetBytes = session.downloadedBytes;

  const emitProgress = (chunkIdx: number) => {
    const elapsedSec = Math.max(0.15, (Date.now() - sessionStartMs) / 1000);
    const bytesThisSession = Math.max(0, session.downloadedBytes - startOffsetBytes);
    const speedBytesPerSec = Math.round(bytesThisSession / elapsedSec);
    const knownTotal = session.totalBytes;
    const percent =
      knownTotal > 0
        ? Math.min(99, Math.max(0, Math.round((session.downloadedBytes / knownTotal) * 100)))
        : session.downloadedBytes > 0
          ? 50
          : 0;
    const totalChunks = knownTotal > 0 ? Math.max(1, Math.ceil(knownTotal / chunkSize)) : Math.max(1, chunkIdx);
    onProgress?.({
      downloadedBytes: session.downloadedBytes,
      totalBytes: knownTotal,
      percent,
      speedBytesPerSec,
      chunkIndex: Math.min(totalChunks, Math.max(1, chunkIdx)),
      totalChunks,
    });
  };

  let sliceIndex = Math.max(1, Math.floor(session.downloadedBytes / chunkSize) + 1);

  while (true) {
    if (control.isCancelled()) {
      resetResumableSession(session);
      return { ok: false, cancelled: true, session };
    }
    if (control.isPaused()) {
      return { ok: false, paused: true, session };
    }

    // Completed check when totalBytes is known
    if (session.totalBytes > 0 && session.downloadedBytes >= session.totalBytes && session.resolvedMeta) {
      break;
    }

    const offset = session.downloadedBytes;
    const rangeEnd =
      session.totalBytes > 0
        ? Math.min(session.totalBytes - 1, offset + chunkSize - 1)
        : offset + chunkSize - 1;
    const useRangeHeader = offset > 0 || session.totalBytes === 0 || session.supportsRange;
    const rangeHeader = useRangeHeader ? `bytes=${offset}-${rangeEnd}` : null;

    let sliceSucceeded = false;
    let sliceEndedStream = false;
    let lastError = 'Network error';
    let lastHttpStatus = 0;

    for (let attempt = 0; attempt < 3; attempt++) {
      if (control.isCancelled()) {
        resetResumableSession(session);
        return { ok: false, cancelled: true, session };
      }
      if (control.isPaused()) {
        return { ok: false, paused: true, session };
      }

      const ctrl = new AbortController();
      control.register(ctrl);
      let watchdog: ReturnType<typeof setTimeout> | null = setTimeout(
        () => ctrl.abort(),
        inactivityTimeoutMs,
      );
      const resetWatchdog = () => {
        if (watchdog) clearTimeout(watchdog);
        watchdog = setTimeout(() => ctrl.abort(), inactivityTimeoutMs);
      };

      try {
        const res = await fetch(proxyUrl, {
          signal: ctrl.signal,
          headers: rangeHeader ? { Range: rangeHeader } : undefined,
        });
        resetWatchdog();
        lastHttpStatus = res.status;

        if (res.status === 416 && offset > 0 && session.totalBytes > 0 && offset >= session.totalBytes) {
          sliceSucceeded = true;
          sliceEndedStream = true;
          break;
        }

        if (res.status === 403 || res.status === 410) {
          return {
            ok: false,
            expiredUrl: offset > 0,
            error: `HTTP ${res.status}`,
            httpStatus: res.status,
            session,
          };
        }

        if (res.status === 429) {
          return {
            ok: false,
            error: 'HTTP 429',
            httpStatus: 429,
            session,
          };
        }

        if (!res.ok) {
          lastError = `HTTP ${res.status}`;
          if (res.status >= 400 && res.status < 500 && res.status !== 408) {
            return {
              ok: false,
              error: lastError,
              httpStatus: res.status,
              session,
            };
          }
          continue;
        }

        const { rawContentType, headerMime } = extractHeaderMime(res);
        if (isRejectedNonMediaType(rawContentType)) {
          return {
            ok: false,
            error: `Rejected upstream type (${rawContentType})`,
            httpStatus: res.status,
            session,
          };
        }

        const contentRange = String(res.headers.get('content-range') || '');
        const contentLength = Number(res.headers.get('content-length') || 0);
        const crMatch = contentRange.match(/bytes\s+(\d+)-(\d+)\/(\d+|\*)/i);

        if (res.status === 206 && crMatch) {
          session.supportsRange = true;
          const totalFromHeader = crMatch[3] && crMatch[3] !== '*' ? Number(crMatch[3]) : 0;
          if (totalFromHeader > 0) {
            session.totalBytes = totalFromHeader;
          }
        } else if (res.status === 200) {
          // Server ignored Range and returned the full file from byte 0
          if (offset > 0) {
            session.chunks = [];
            session.downloadedBytes = 0;
            session.resolvedMeta = null;
          }
          if (contentLength > 0) {
            session.totalBytes = contentLength;
          }
          session.supportsRange = false;
        }

        const beforeSliceBytes = session.downloadedBytes;
        let lastEmitMs = 0;

        if (!res.body || typeof res.body.getReader !== 'function') {
          const ab = await res.arrayBuffer();
          if (control.isCancelled()) {
            resetResumableSession(session);
            return { ok: false, cancelled: true, session };
          }
          if (ab.byteLength > 0) {
            session.chunks.push(new Uint8Array(ab));
            session.downloadedBytes += ab.byteLength;
          }
          emitProgress(sliceIndex);
        } else {
          const reader = res.body.getReader();
          try {
            while (true) {
              if (control.isCancelled()) {
                await reader.cancel().catch(() => undefined);
                resetResumableSession(session);
                return { ok: false, cancelled: true, session };
              }
              if (control.isPaused()) {
                await reader.cancel().catch(() => undefined);
                return { ok: false, paused: true, session };
              }
              const { done, value } = await reader.read();
              resetWatchdog();
              if (done) break;
              if (value && value.byteLength > 0) {
                session.chunks.push(value);
                session.downloadedBytes += value.byteLength;
                const now = Date.now();
                if (now - lastEmitMs >= 160) {
                  lastEmitMs = now;
                  emitProgress(sliceIndex);
                }
              }
            }
          } finally {
            try {
              reader.releaseLock();
            } catch {
              // ignore
            }
          }
          emitProgress(sliceIndex);
        }

        const sliceBytesRead = session.downloadedBytes - beforeSliceBytes;

        // Verify Slice 0 signature + container compatibility as soon as we have the first bytes
        if (!session.resolvedMeta) {
          if (session.downloadedBytes < 1024 && (session.totalBytes === 0 || session.totalBytes >= 1024)) {
            return {
              ok: false,
              error: 'Empty stream',
              httpStatus: res.status,
              session,
            };
          }
          const prefix = extractPrefixBytes(session.chunks, 200);
          const asciiPrefix = new TextDecoder().decode(prefix).trimStart().toLowerCase();
          if (
            asciiPrefix.startsWith('<!doctype') ||
            asciiPrefix.startsWith('<html') ||
            asciiPrefix.startsWith('#extm3u') ||
            asciiPrefix.startsWith('{')
          ) {
            return {
              ok: false,
              error: 'Upstream returned HTML/JSON instead of media stream',
              httpStatus: res.status,
              session,
            };
          }
          const meta = resolveMetadataFn(
            format,
            candidateMime,
            headerMime,
            toOwnedArrayBuffer(prefix),
          );
          if (!isCompatibleFn(format, meta, allowMuxedAudioFallback)) {
            return {
              ok: false,
              error: `Format mismatch (expected ${format.toUpperCase()}, got ${meta.mimeType})`,
              httpStatus: res.status,
              session,
            };
          }
          session.resolvedMeta = meta;
        }

        if (res.status === 200) {
          // Single full response completed the file
          session.totalBytes = Math.max(session.totalBytes, session.downloadedBytes);
          sliceSucceeded = true;
          sliceEndedStream = true;
          break;
        }

        if (sliceBytesRead <= 0) {
          lastError = 'Empty slice';
          continue;
        }

        sliceSucceeded = true;
        if (session.totalBytes > 0 && session.downloadedBytes >= session.totalBytes) {
          sliceEndedStream = true;
        } else if (session.totalBytes === 0 && sliceBytesRead < chunkSize) {
          session.totalBytes = session.downloadedBytes;
          sliceEndedStream = true;
        }
        break;
      } catch (err) {
        if (control.isCancelled()) {
          resetResumableSession(session);
          return { ok: false, cancelled: true, session };
        }
        if (control.isPaused()) {
          return { ok: false, paused: true, session };
        }
        lastError =
          err instanceof DOMException && err.name === 'AbortError'
            ? 'Connection stalled or timed out'
            : err instanceof Error
              ? err.message
              : 'Network error';
      } finally {
        if (watchdog) clearTimeout(watchdog);
        control.unregister(ctrl);
      }

      if (attempt < 2) {
        await new Promise((r) => setTimeout(r, 250 * (attempt + 1)));
      }
    }

    if (control.isCancelled()) {
      resetResumableSession(session);
      return { ok: false, cancelled: true, session };
    }
    if (control.isPaused()) {
      return { ok: false, paused: true, session };
    }

    if (!sliceSucceeded) {
      return {
        ok: false,
        error: lastError,
        httpStatus: lastHttpStatus,
        session,
      };
    }

    sliceIndex += 1;
    if (sliceEndedStream) break;
  }

  if (!session.resolvedMeta || session.downloadedBytes <= 0) {
    return {
      ok: false,
      error: 'Download produced empty media payload',
      session,
    };
  }

  const finalBytes = session.downloadedBytes;
  const elapsedSec = Math.max(0.15, (Date.now() - sessionStartMs) / 1000);
  const totalChunks = Math.max(1, Math.ceil(finalBytes / chunkSize));
  onProgress?.({
    downloadedBytes: finalBytes,
    totalBytes: finalBytes,
    percent: 100,
    speedBytesPerSec: Math.round(Math.max(0, finalBytes - startOffsetBytes) / elapsedSec),
    chunkIndex: totalChunks,
    totalChunks,
  });

  const finalBlob = new Blob(session.chunks as unknown as BlobPart[], {
    type: session.resolvedMeta.mimeType,
  });
  return {
    ok: true,
    blob: finalBlob,
    meta: session.resolvedMeta,
    session,
  };
}

/**
 * Pause/Resume-safe HLS (.m3u8) segment downloader.
 * Retains completed segments in `session.hlsSegments` across Pause/Resume.
 */
export async function fetchResumableHlsMedia(options: {
  manifestUrl: string;
  uaKey: string;
  maxHeight: number;
  apiBase: string;
  session: ResumableRangeSession;
  control: WebDownloadControlSignal;
  resolveMetadata?: (
    requestedFormat: 'mp4' | 'mp3',
    candidateMime: string,
    responseContentType: string,
    firstChunk: ArrayBuffer,
  ) => ResolvedDownloadMetadata;
  onProgress?: (progress: ResumableDownloadProgress) => void;
}): Promise<ResumableDownloadOutcome> {
  const { manifestUrl, uaKey, maxHeight, apiBase, session, control, onProgress } = options;
  const resolveMetadataFn = options.resolveMetadata ?? defaultResolveMetadata;

  if (control.isCancelled()) {
    resetResumableSession(session);
    return { ok: false, cancelled: true, session };
  }
  if (control.isPaused()) {
    return { ok: false, paused: true, session };
  }

  const wrapProxy = (rawUrl: string) =>
    rawUrl.includes('/api/yt?')
      ? rawUrl
      : `${apiBase}/api/yt?action=proxy&url=${encodeURIComponent(rawUrl)}&ua=${encodeURIComponent(uaKey || 'ios')}`;

  const fetchTextWithControl = async (rawUrl: string): Promise<string> => {
    const ctrl = new AbortController();
    control.register(ctrl);
    const timer = setTimeout(() => ctrl.abort(), 15_000);
    try {
      const res = await fetch(wrapProxy(rawUrl), { signal: ctrl.signal });
      if (!res.ok) throw new Error(`HLS playlist HTTP ${res.status}`);
      return await res.text();
    } finally {
      clearTimeout(timer);
      control.unregister(ctrl);
    }
  };

  let activePlaylistUrl = session.hlsManifestUrl || manifestUrl;
  let playlistText: string;
  try {
    playlistText = await fetchTextWithControl(activePlaylistUrl);
  } catch (err) {
    if (control.isCancelled()) {
      resetResumableSession(session);
      return { ok: false, cancelled: true, session };
    }
    if (control.isPaused()) {
      return { ok: false, paused: true, session };
    }
    return {
      ok: false,
      error: err instanceof Error ? err.message : 'HLS playlist fetch failed',
      session,
    };
  }

  if (!playlistText.includes('#EXTM3U')) {
    return { ok: false, error: 'Invalid HLS playlist', session };
  }

  if (playlistText.includes('#EXT-X-STREAM-INF')) {
    const lines = playlistText.split(/\r?\n/);
    let bestUrl = '';
    let bestHeight = -1;
    let fallbackUrl = '';
    for (let i = 0; i < lines.length; i++) {
      const line = lines[i].trim();
      if (!line.startsWith('#EXT-X-STREAM-INF')) continue;
      const nextLine = (lines[i + 1] || '').trim();
      if (!nextLine || nextLine.startsWith('#')) continue;
      const resolved = new URL(nextLine, activePlaylistUrl).toString();
      if (!fallbackUrl) fallbackUrl = resolved;
      const resMatch = line.match(/RESOLUTION=\d+x(\d+)/i);
      const h = resMatch?.[1] ? Number.parseInt(resMatch[1], 10) : 360;
      if (h <= maxHeight && h >= bestHeight) {
        bestHeight = h;
        bestUrl = resolved;
      }
    }
    activePlaylistUrl = bestUrl || fallbackUrl;
    if (!activePlaylistUrl) {
      return { ok: false, error: 'No playable HLS variants', session };
    }
    session.hlsManifestUrl = activePlaylistUrl;
    session.hlsUaKey = uaKey;
    try {
      playlistText = await fetchTextWithControl(activePlaylistUrl);
    } catch (err) {
      if (control.isCancelled()) {
        resetResumableSession(session);
        return { ok: false, cancelled: true, session };
      }
      if (control.isPaused()) {
        return { ok: false, paused: true, session };
      }
      return {
        ok: false,
        error: err instanceof Error ? err.message : 'HLS variant playlist fetch failed',
        session,
      };
    }
  }

  const segments = playlistText
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter((l) => l && !l.startsWith('#'))
    .map((seg) => new URL(seg, activePlaylistUrl).toString());

  if (!segments.length) {
    return { ok: false, error: 'HLS playlist has no media segments', session };
  }

  const parts = session.hlsSegments ?? [];
  session.hlsSegments = parts;
  session.hlsTotalSegments = segments.length;
  let firstSegMime = session.hlsFirstSegMime || 'video/mp2t';
  const headerSample = session.hlsHeaderSample ?? new Uint8Array(200);
  session.hlsHeaderSample = headerSample;
  let headerLen = session.hlsHeaderLen ?? 0;

  const startIdx = Math.min(session.hlsNextIndex ?? 0, segments.length);
  const startedAt = Date.now();
  const startBytes = session.downloadedBytes;

  for (let idx = startIdx; idx < segments.length; idx++) {
    if (control.isCancelled()) {
      resetResumableSession(session);
      return { ok: false, cancelled: true, session };
    }
    if (control.isPaused()) {
      return { ok: false, paused: true, session };
    }

    const segUrl = segments[idx];
    let segBuf: Uint8Array | null = null;
    let lastSegErr = 'HLS segment download failed';

    for (let retry = 0; retry < 2; retry++) {
      if (control.isStopped()) break;
      const ctrl = new AbortController();
      control.register(ctrl);
      const timer = setTimeout(() => ctrl.abort(), 20_000);
      try {
        const res = await fetch(wrapProxy(segUrl), { signal: ctrl.signal });
        if (!res.ok) throw new Error(`HLS segment HTTP ${res.status}`);
        if (idx === 0) {
          const ct = String(res.headers.get('content-type') || '')
            .split(';')[0]
            .trim()
            .toLowerCase();
          if (ct.startsWith('video/')) {
            firstSegMime = ct;
            session.hlsFirstSegMime = ct;
          }
        }
        segBuf = new Uint8Array(await res.arrayBuffer());
        break;
      } catch (err) {
        if (control.isStopped()) break;
        lastSegErr = err instanceof Error ? err.message : 'HLS segment error';
      } finally {
        clearTimeout(timer);
        control.unregister(ctrl);
      }
    }

    if (control.isCancelled()) {
      resetResumableSession(session);
      return { ok: false, cancelled: true, session };
    }
    if (control.isPaused()) {
      return { ok: false, paused: true, session };
    }
    if (!segBuf || !segBuf.byteLength) {
      return { ok: false, error: lastSegErr, session };
    }

    if (headerLen < headerSample.byteLength) {
      const copyLen = Math.min(segBuf.byteLength, headerSample.byteLength - headerLen);
      headerSample.set(segBuf.subarray(0, copyLen), headerLen);
      headerLen += copyLen;
      session.hlsHeaderLen = headerLen;
    }

    parts.push(segBuf);
    session.downloadedBytes += segBuf.byteLength;
    session.hlsNextIndex = idx + 1;
    const estTotal = Math.round((session.downloadedBytes / (idx + 1)) * segments.length);
    session.totalBytes = estTotal;

    const pct = Math.min(99, Math.max(1, Math.round(((idx + 1) / segments.length) * 100)));
    const elapsedSec = Math.max(0.2, (Date.now() - startedAt) / 1000);
    const speedBytesPerSec = Math.round(
      Math.max(0, session.downloadedBytes - startBytes) / elapsedSec,
    );
    onProgress?.({
      downloadedBytes: session.downloadedBytes,
      totalBytes: estTotal,
      percent: pct,
      speedBytesPerSec,
      chunkIndex: idx + 1,
      totalChunks: segments.length,
    });
  }

  const meta = resolveMetadataFn(
    'mp4',
    firstSegMime,
    firstSegMime,
    toOwnedArrayBuffer(headerSample),
  );
  session.resolvedMeta = meta;
  session.totalBytes = session.downloadedBytes;

  onProgress?.({
    downloadedBytes: session.downloadedBytes,
    totalBytes: session.downloadedBytes,
    percent: 100,
    speedBytesPerSec: Math.round(
      Math.max(0, session.downloadedBytes - startBytes) / Math.max(0.2, (Date.now() - startedAt) / 1000),
    ),
    chunkIndex: segments.length,
    totalChunks: segments.length,
  });

  return {
    ok: true,
    blob: new Blob(parts as unknown as BlobPart[], { type: meta.mimeType }),
    meta,
    session,
  };
}
