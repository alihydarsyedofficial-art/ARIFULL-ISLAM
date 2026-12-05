const fs = require('node:fs/promises');
const path = require('node:path');

const INSTALLER_FILENAMES = {
  apk: 'TRICK-A4IF-TUBE-Android.apk',
  exe: 'TRICK-A4IF-TUBE-Setup.exe',
  'exe-portable': 'TRICK-A4IF-TUBE-Portable.exe',
};

const ALLOWED_MEDIA_EXTENSIONS = new Set([
  '.m4a',
  '.mp3',
  '.aac',
  '.ogg',
  '.webm',
  '.mp4',
  '.ts',
  '.mkv',
  '.apk',
  '.exe',
]);

const DEFAULT_CHUNK_BYTES = 2 * 1024 * 1024; // 2 MB per Range slice
const DEFAULT_SLICE_TIMEOUT_MS = 25_000;
const DEFAULT_PUBLIC_API_BASE = 'https://trick-a4if.vercel.app';

function isLocalLoopbackOrigin(rawOrigin) {
  try {
    const parsed = new URL(String(rawOrigin || '').trim());
    const host = parsed.hostname.toLowerCase();
    return host === '127.0.0.1' || host === 'localhost' || host === '::1';
  } catch {
    return false;
  }
}

function normalizeInstallerType(rawType) {
  const lower = String(rawType || 'apk').trim().toLowerCase();
  if (lower === 'exe' || lower === 'exe-portable') return lower;
  return 'apk';
}

function inferInstallerPlatform(rawUrl) {
  const lower = String(rawUrl || '').toLowerCase();
  if (
    lower.includes('exe-portable') ||
    lower.includes('exe_portable') ||
    (lower.includes('portable') && (lower.endsWith('.exe') || lower.includes('exe')))
  ) {
    return 'exe-portable';
  }
  if (
    lower.endsWith('.exe') ||
    lower.includes('type=exe') ||
    lower.includes('/api/download/exe') ||
    lower.includes('installer:exe') ||
    lower.includes('installer%3aexe')
  ) {
    return 'exe';
  }
  return 'apk';
}

function sanitizeFilename(rawName, fallbackName = 'media.m4a') {
  const cleaned = path
    .basename(String(rawName || ''))
    .replace(/[^a-zA-Z0-9._-]/g, '_')
    .replace(/^[._]+/, '')
    .slice(0, 120);
  return cleaned || fallbackName;
}

function isRejectedTextOrPlaylistContentType(rawContentType) {
  const clean = String(rawContentType || '').split(';')[0].trim().toLowerCase();
  if (!clean) return false;
  return (
    clean.startsWith('text/') ||
    clean.includes('application/json') ||
    clean.includes('application/xml') ||
    clean.includes('mpegurl') ||
    clean.includes('html')
  );
}

function looksLikeTextOrPlaylistBuffer(buf) {
  if (!buf || buf.byteLength === 0) return true;
  const sample = Buffer.from(buf.subarray(0, Math.min(buf.byteLength, 128)))
    .toString('utf8')
    .trimStart()
    .toLowerCase();
  return (
    sample.startsWith('<!doctype') ||
    sample.startsWith('<html') ||
    sample.startsWith('#extm3u') ||
    sample.startsWith('<?xml') ||
    (sample.startsWith('{') && sample.includes('"error"'))
  );
}

function hasExpectedInstallerMagic(type, buf) {
  if (!buf || buf.byteLength < 2) return false;
  const b0 = buf[0];
  const b1 = buf[1];
  if (type === 'apk') {
    return b0 === 0x50 && b1 === 0x4b; // PK
  }
  return b0 === 0x4d && b1 === 0x5a; // MZ
}

function parseMp4FtypBrands(buf) {
  if (!buf || buf.byteLength < 12) return null;
  if (buf[4] !== 0x66 || buf[5] !== 0x74 || buf[6] !== 0x79 || buf[7] !== 0x70) {
    return null;
  }
  const boxSize = Math.min(
    buf.byteLength,
    ((buf[0] << 24) | (buf[1] << 16) | (buf[2] << 8) | buf[3]) >>> 0 || buf.byteLength,
  );
  const majorBrand = Buffer.from(buf.subarray(8, 12)).toString('ascii');
  const compatibleBrands = [];
  for (let off = 16; off + 4 <= boxSize; off += 4) {
    compatibleBrands.push(Buffer.from(buf.subarray(off, off + 4)).toString('ascii'));
  }
  return { majorBrand, compatibleBrands };
}

function hasAudioOnlyMp4Brand(buf) {
  const brands = parseMp4FtypBrands(buf);
  if (!brands) return false;
  const all = [brands.majorBrand, ...brands.compatibleBrands].map((b) => b.trim().toUpperCase());
  return all.some((b) => b === 'M4A' || b === 'M4B' || b === 'M4P' || b === 'F4A');
}

function hasAudioOnlyCodecParam(rawMime) {
  const lower = String(rawMime || '').toLowerCase();
  const match = lower.match(/codecs\s*=\s*"?([^";]+)"?/i);
  if (!match) return false;
  const codecs = match[1]
    .split(',')
    .map((c) => c.trim())
    .filter(Boolean);
  if (!codecs.length) return false;
  const hasVideo = codecs.some(
    (c) =>
      c.startsWith('avc') ||
      c.startsWith('hev') ||
      c.startsWith('hvc') ||
      c.startsWith('vp8') ||
      c.startsWith('vp9') ||
      c.startsWith('vp09') ||
      c.startsWith('av01'),
  );
  const hasAudio = codecs.some(
    (c) =>
      c.startsWith('mp4a') ||
      c.startsWith('opus') ||
      c.startsWith('vorbis') ||
      c.startsWith('mp3') ||
      c.startsWith('ac-3') ||
      c.startsWith('ec-3') ||
      c.startsWith('flac'),
  );
  return hasAudio && !hasVideo;
}

function sniffMediaContainer(buf) {
  if (!buf || buf.byteLength < 4) return 'unknown';
  if (buf.byteLength >= 12 && buf[4] === 0x66 && buf[5] === 0x74 && buf[6] === 0x79 && buf[7] === 0x70) {
    return hasAudioOnlyMp4Brand(buf) ? 'm4a' : 'mp4';
  }
  if (buf[0] === 0x49 && buf[1] === 0x44 && buf[2] === 0x33) return 'mp3';
  if (buf[0] === 0xff && (buf[1] & 0xf6) === 0xf0) return 'aac';
  if (buf[0] === 0xff && (buf[1] & 0xe0) === 0xe0) return 'mp3';
  if (buf[0] === 0x1a && buf[1] === 0x45 && buf[2] === 0xdf && buf[3] === 0xa3) return 'webm';
  if (buf[0] === 0x4f && buf[1] === 0x67 && buf[2] === 0x67 && buf[3] === 0x53) return 'ogg';
  if (buf[0] === 0x47 && (buf.byteLength < 189 || buf[188] === 0x47)) return 'ts';
  return 'unknown';
}

function resolveMediaMetadata(format, candidateMime, responseContentType, headerBuf) {
  const wantAudio = format === 'mp3';
  const container = sniffMediaContainer(headerBuf);
  const ftyp = parseMp4FtypBrands(headerBuf);
  const cleanResp = String(responseContentType || '').split(';')[0].trim().toLowerCase();
  const cleanCand = String(candidateMime || '').split(';')[0].trim().toLowerCase();
  const audioCodec = hasAudioOnlyCodecParam(responseContentType) || hasAudioOnlyCodecParam(candidateMime);
  const audioBrand = hasAudioOnlyMp4Brand(headerBuf);

  const isDashM4a =
    container === 'mp4' &&
    wantAudio &&
    (audioBrand ||
      audioCodec ||
      cleanResp.startsWith('audio/') ||
      cleanCand.startsWith('audio/') ||
      (ftyp &&
        ['dash', 'iso5', 'iso6', 'isom'].includes(ftyp.majorBrand.trim().toLowerCase()) &&
        (cleanCand.includes('audio') || cleanResp.includes('audio'))));

  if (container === 'm4a' || isDashM4a) {
    return { mimeType: 'audio/mp4', extension: 'm4a', container: 'm4a', isAudio: true, ftyp };
  }
  if (container === 'mp3') {
    return { mimeType: 'audio/mpeg', extension: 'mp3', container: 'mp3', isAudio: true, ftyp };
  }
  if (container === 'aac') {
    return { mimeType: 'audio/aac', extension: 'aac', container: 'aac', isAudio: true, ftyp };
  }
  if (container === 'ogg') {
    return { mimeType: 'audio/ogg', extension: 'ogg', container: 'ogg', isAudio: true, ftyp };
  }
  if (container === 'webm') {
    const isAudio = wantAudio || cleanResp.startsWith('audio/') || cleanCand.startsWith('audio/');
    return {
      mimeType: isAudio ? 'audio/webm' : 'video/webm',
      extension: 'webm',
      container: 'webm',
      isAudio,
      ftyp,
    };
  }
  if (container === 'ts') {
    return { mimeType: 'video/mp2t', extension: 'ts', container: 'ts', isAudio: false, ftyp };
  }
  if (container === 'mp4') {
    return { mimeType: 'video/mp4', extension: 'mp4', container: 'mp4', isAudio: false, ftyp };
  }

  if (wantAudio) {
    if (cleanResp.includes('mpeg') || cleanCand.includes('mpeg')) {
      return { mimeType: 'audio/mpeg', extension: 'mp3', container: 'unknown', isAudio: true, ftyp };
    }
    return { mimeType: 'audio/mp4', extension: 'm4a', container: 'unknown', isAudio: true, ftyp };
  }
  return { mimeType: 'video/mp4', extension: 'mp4', container: 'unknown', isAudio: false, ftyp };
}

function ensureSafeDestinationPath(destinationDir, rawFilename, fallbackExt = '.m4a') {
  const baseDir = path.resolve(destinationDir);
  const safeBase = sanitizeFilename(rawFilename, `media${fallbackExt}`);
  const ext = path.extname(safeBase).toLowerCase();
  const finalName = ALLOWED_MEDIA_EXTENSIONS.has(ext) ? safeBase : `${safeBase}${fallbackExt}`;
  const resolvedTarget = path.resolve(baseDir, finalName);
  if (!resolvedTarget.startsWith(baseDir + path.sep)) {
    throw new Error('Blocked unsafe file destination path');
  }
  return { baseDir, finalName, resolvedTarget };
}

async function fetchWithTimeout(url, options = {}, timeoutMs = DEFAULT_SLICE_TIMEOUT_MS, externalSignal = null) {
  const controller = new AbortController();
  const onAbort = () => controller.abort();
  if (externalSignal) {
    if (externalSignal.aborted) controller.abort();
    else externalSignal.addEventListener('abort', onAbort, { once: true });
  }
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    return await fetch(url, { ...options, signal: controller.signal });
  } finally {
    clearTimeout(timer);
    if (externalSignal) {
      externalSignal.removeEventListener('abort', onAbort);
    }
  }
}

function parseContentRangeTotal(contentRange) {
  const match = String(contentRange || '').match(/bytes\s+\d+-\d+\/(\d+)/i);
  return match ? Number(match[1]) : 0;
}

async function probeSingleInstallerOrigin({ base, platform, fallbackName, signal }) {
  try {
    const qs = new URLSearchParams({ probe: '1', type: platform });
    const res = await fetchWithTimeout(
      `${base}/api/download?${qs.toString()}`,
      { method: 'GET', headers: { Accept: 'application/json' } },
      10_000,
      signal,
    );
    const data = await res.json().catch(() => null);
    if (res.ok && data && typeof data === 'object') {
      const available = Boolean(data.available);
      const busy = Boolean(data.busy || data.status === 'busy');
      return {
        ok: true,
        available,
        busy,
        status: available ? 'available' : busy ? 'busy' : 'unavailable',
        statusCode: Number(data.statusCode || res.status || 200),
        type: platform,
        filename: sanitizeFilename(data.filename, fallbackName),
        contentLength: Number(data.contentLength || 0) || null,
        signedRef: typeof data.signedRef === 'string' ? data.signedRef : null,
        proxyPath:
          typeof data.proxyPath === 'string' && data.proxyPath.startsWith('/api/download/')
            ? data.proxyPath
            : `/api/download/proxy?url=${encodeURIComponent(`installer:${platform}`)}`,
        resolvedApiBase: base,
        error: available
          ? null
          : String(
              data.error ||
                (busy
                  ? 'Service Busy — build server is temporarily overloaded. Please try again in a moment.'
                  : 'Build Unavailable — official installer package is still being built or not yet published.'),
            ),
      };
    }

    const busy = res.status === 429 || res.status === 502 || res.status === 503 || res.status === 504;
    return {
      ok: true,
      available: false,
      busy,
      status: busy ? 'busy' : 'unavailable',
      statusCode: res.status,
      type: platform,
      filename: fallbackName,
      contentLength: null,
      signedRef: null,
      proxyPath: `/api/download/proxy?url=${encodeURIComponent(`installer:${platform}`)}`,
      resolvedApiBase: base,
      error: busy
        ? 'Service Busy — build server is temporarily overloaded. Please try again in a moment.'
        : 'Build Unavailable — official installer package is temporarily unavailable.',
    };
  } catch (err) {
    const busy = err?.name === 'AbortError' || err?.name === 'TimeoutError';
    return {
      ok: true,
      available: false,
      busy,
      status: busy ? 'busy' : 'unavailable',
      statusCode: busy ? 504 : 0,
      type: platform,
      filename: fallbackName,
      contentLength: null,
      signedRef: null,
      proxyPath: `/api/download/proxy?url=${encodeURIComponent(`installer:${platform}`)}`,
      resolvedApiBase: base,
      error: busy
        ? 'Service Busy — build availability check timed out. Please try again shortly.'
        : 'Build Unavailable — could not reach installer service.',
    };
  }
}

/**
 * Probes installer availability through the internal server `/api/download?probe=1&type=...`
 * without ever exposing upstream GitHub or storage bucket URLs.
 * Automatically falls back to the deployed Vercel proxy when running locally against a private repo.
 */
async function probeInstallerBuild({
  apiBaseUrl,
  fallbackApiBaseUrl = DEFAULT_PUBLIC_API_BASE,
  type,
  rawUrl,
  signal,
} = {}) {
  const platform = normalizeInstallerType(type || inferInstallerPlatform(rawUrl));
  const fallbackName = INSTALLER_FILENAMES[platform] || INSTALLER_FILENAMES.apk;
  const base = String(apiBaseUrl || '').trim().replace(/\/+$/, '');
  const fallbackBase =
    fallbackApiBaseUrl === null
      ? ''
      : String(fallbackApiBaseUrl || DEFAULT_PUBLIC_API_BASE).trim().replace(/\/+$/, '');

  const primaryOrigin = /^https?:\/\//i.test(base) ? base : '';
  const secondaryOrigin =
    /^https?:\/\//i.test(fallbackBase) && fallbackBase.toLowerCase() !== primaryOrigin.toLowerCase()
      ? fallbackBase
      : '';

  if (!primaryOrigin && !secondaryOrigin) {
    return {
      ok: true,
      available: false,
      busy: false,
      status: 'unavailable',
      statusCode: 0,
      type: platform,
      filename: fallbackName,
      contentLength: null,
      signedRef: null,
      proxyPath: `/api/download/proxy?url=${encodeURIComponent(`installer:${platform}`)}`,
      resolvedApiBase: '',
      error: 'Build Unavailable — local desktop proxy is not ready.',
    };
  }

  const primaryResult = primaryOrigin
    ? await probeSingleInstallerOrigin({ base: primaryOrigin, platform, fallbackName, signal })
    : null;

  if (primaryResult && primaryResult.available) {
    return primaryResult;
  }

  // Packaged Windows EXE runs on 127.0.0.1 without GITHUB_TOKEN; retry against Vercel proxy for private repos.
  if (
    secondaryOrigin &&
    (!primaryResult || (!primaryResult.available && !primaryResult.busy && isLocalLoopbackOrigin(primaryOrigin)))
  ) {
    const fallbackResult = await probeSingleInstallerOrigin({
      base: secondaryOrigin,
      platform,
      fallbackName,
      signal,
    });
    if (fallbackResult.available || !primaryResult) {
      return fallbackResult;
    }
  }

  return primaryResult;
}

/**
 * Electron desktop counterpart of Web/Android `probeAndDownloadInstaller`:
 * - Probes availability (or reuses preverified availability)
 * - Fetches strictly through signed `/api/download/proxy?url=...`
 * - Validates HTTP status, non-HTML/JSON Content-Type, and PK/MZ binary magic
 * - Emits chunk/byte/speed progress callbacks matching Web UI metrics
 * - Atomically writes the verified installer to `destinationDir`
 */
async function probeAndDownloadInstallerElectron({
  apiBaseUrl,
  fallbackApiBaseUrl = DEFAULT_PUBLIC_API_BASE,
  type,
  rawUrl,
  preverifiedAvailability = null,
  destinationDir,
  onProgress = () => {},
  signal = null,
} = {}) {
  const platform = normalizeInstallerType(type || inferInstallerPlatform(rawUrl));
  const fallbackName = INSTALLER_FILENAMES[platform] || INSTALLER_FILENAMES.apk;
  const base = String(apiBaseUrl || '').trim().replace(/\/+$/, '');

  let availability = preverifiedAvailability;
  if (!availability || !availability.available || !availability.proxyPath) {
    onProgress({
      stage: 'verifying',
      filename: fallbackName,
      percent: null,
      receivedBytes: 0,
      totalBytes: 0,
      chunkIndex: 0,
      totalChunks: 0,
      speedBytesPerSec: 0,
    });
    availability = await probeInstallerBuild({
      apiBaseUrl: base,
      fallbackApiBaseUrl,
      type: platform,
      rawUrl,
      signal,
    });
  }

  if (!availability.available) {
    return {
      ok: false,
      started: false,
      status: availability.busy ? 'busy' : 'unavailable',
      filename: availability.filename || fallbackName,
      sizeBytes: 0,
      verifiedMagic: false,
      error:
        availability.error ||
        (availability.busy
          ? 'Service Busy — build server is temporarily overloaded.'
          : 'Build Unavailable — official installer package is not ready yet.'),
    };
  }

  const proxyPath =
    typeof availability.proxyPath === 'string' && availability.proxyPath.startsWith('/api/download/')
      ? availability.proxyPath
      : `/api/download/proxy?url=${encodeURIComponent(`installer:${platform}`)}`;
  const downloadOrigin =
    typeof availability.resolvedApiBase === 'string' && /^https?:\/\//i.test(availability.resolvedApiBase)
      ? availability.resolvedApiBase.replace(/\/+$/, '')
      : base;
  const downloadUrl = `${downloadOrigin}${proxyPath}`;
  const targetFilename = sanitizeFilename(availability.filename, fallbackName);
  const startedAt = Date.now();

  try {
    const res = await fetchWithTimeout(
      downloadUrl,
      {
        method: 'GET',
        headers: {
          Accept: 'application/octet-stream, application/vnd.android.package-archive, */*',
        },
      },
      60_000,
      signal,
    );

    const contentType = String(res.headers.get('content-type') || '').trim();
    if (!res.ok) {
      const errBody = await res.json().catch(() => null);
      const busy =
        res.status === 429 ||
        res.status === 502 ||
        res.status === 503 ||
        res.status === 504 ||
        Boolean(errBody?.busy);
      return {
        ok: false,
        started: false,
        status: busy ? 'busy' : 'unavailable',
        filename: targetFilename,
        sizeBytes: 0,
        verifiedMagic: false,
        error:
          errBody?.error ||
          (busy
            ? 'Service Busy — installer proxy temporarily overloaded.'
            : `Build Unavailable — installer proxy returned HTTP ${res.status}.`),
      };
    }

    if (isRejectedTextOrPlaylistContentType(contentType)) {
      return {
        ok: false,
        started: false,
        status: 'unavailable',
        filename: targetFilename,
        sizeBytes: 0,
        verifiedMagic: false,
        error: `Build Unavailable — proxy returned unexpected content-type (${contentType}).`,
      };
    }

    const totalBytes =
      Number(res.headers.get('content-length') || 0) || Number(availability.contentLength || 0) || 0;
    const chunks = [];
    let receivedBytes = 0;
    let chunkIndex = 0;
    let verifiedMagic = false;
    let headerChecked = false;
    let lastEmitMs = 0;

    if (res.body && typeof res.body.getReader === 'function') {
      const reader = res.body.getReader();
      try {
        while (true) {
          const { done, value } = await reader.read();
          if (done) break;
          if (!value || value.byteLength === 0) continue;
          const buf = Buffer.from(value);
          if (!headerChecked) {
            headerChecked = true;
            if (looksLikeTextOrPlaylistBuffer(buf) || !hasExpectedInstallerMagic(platform, buf)) {
              try {
                await reader.cancel();
              } catch {
                // ignore
              }
              return {
                ok: false,
                started: false,
                status: 'unavailable',
                filename: targetFilename,
                sizeBytes: 0,
                verifiedMagic: false,
                error: 'Build Unavailable — installer package failed binary magic verification.',
              };
            }
            verifiedMagic = true;
          }
          chunks.push(buf);
          receivedBytes += buf.byteLength;
          chunkIndex += 1;
          const now = Date.now();
          if (now - lastEmitMs >= 120 || (totalBytes > 0 && receivedBytes >= totalBytes)) {
            lastEmitMs = now;
            const elapsedSec = Math.max(0.15, (now - startedAt) / 1000);
            const percent =
              totalBytes > 0
                ? Math.min(99, Math.max(1, Math.round((receivedBytes / totalBytes) * 100)))
                : null;
            onProgress({
              stage: 'downloading',
              filename: targetFilename,
              percent,
              receivedBytes,
              totalBytes,
              chunkIndex,
              totalChunks: totalBytes > 0 ? Math.max(chunkIndex, Math.ceil(totalBytes / 65536)) : chunkIndex,
              speedBytesPerSec: Math.round(receivedBytes / elapsedSec),
            });
          }
        }
      } finally {
        try {
          reader.releaseLock();
        } catch {
          // ignore
        }
      }
    } else {
      const ab = await res.arrayBuffer();
      const buf = Buffer.from(ab);
      if (looksLikeTextOrPlaylistBuffer(buf) || !hasExpectedInstallerMagic(platform, buf)) {
        return {
          ok: false,
          started: false,
          status: 'unavailable',
          filename: targetFilename,
          sizeBytes: 0,
          verifiedMagic: false,
          error: 'Build Unavailable — installer package failed binary magic verification.',
        };
      }
      verifiedMagic = true;
      chunks.push(buf);
      receivedBytes = buf.byteLength;
      chunkIndex = 1;
    }

    if (!verifiedMagic || receivedBytes < 64) {
      return {
        ok: false,
        started: false,
        status: 'unavailable',
        filename: targetFilename,
        sizeBytes: receivedBytes,
        verifiedMagic: false,
        error: 'Build Unavailable — installer stream ended unexpectedly.',
      };
    }

    const finalBuf = Buffer.concat(chunks);
    const { baseDir, finalName, resolvedTarget } = ensureSafeDestinationPath(
      destinationDir,
      targetFilename,
      platform === 'apk' ? '.apk' : '.exe',
    );
    await fs.mkdir(baseDir, { recursive: true });
    onProgress({
      stage: 'saving',
      filename: finalName,
      percent: 100,
      receivedBytes: finalBuf.byteLength,
      totalBytes: finalBuf.byteLength,
      chunkIndex,
      totalChunks: Math.max(1, chunkIndex),
      speedBytesPerSec: Math.round(finalBuf.byteLength / Math.max(0.15, (Date.now() - startedAt) / 1000)),
    });

    const tmpPath = `${resolvedTarget}.part-${Date.now()}`;
    await fs.writeFile(tmpPath, finalBuf);
    await fs.rename(tmpPath, resolvedTarget);

    return {
      ok: true,
      started: true,
      status: 'available',
      filename: finalName,
      path: resolvedTarget,
      sizeBytes: finalBuf.byteLength,
      verifiedMagic: true,
      error: null,
    };
  } catch (err) {
    const busy = err?.name === 'AbortError' || err?.name === 'TimeoutError';
    return {
      ok: false,
      started: false,
      status: busy ? 'busy' : 'unavailable',
      filename: targetFilename,
      sizeBytes: 0,
      verifiedMagic: false,
      error: busy
        ? 'Service Busy — installer download timed out. Please retry.'
        : err instanceof Error
          ? err.message
          : 'Installer download failed.',
    };
  }
}

/**
 * Electron desktop counterpart of Web `fetchChunkedVerifiedBlob` & Android `downloadProgressiveWithRangeChunking`:
 * - Downloads media via 2MB HTTP Range chunks from the local `/api/yt?action=proxy` route
 * - Validates headers (`Content-Type`, `X-Resolved-Media-Mime`, `X-Upstream-Content-Type`, `Content-Range`)
 * - Falls back to clean single-GET on HTTP 416/403
 * - Sniffs container magic + MP4 `ftyp` brands to resolve M4A vs MP3 mismatches cleanly
 * - Emits per-chunk progress metrics and saves verified binary with preserved extension
 */
async function downloadChunkedVerifiedMediaElectron({
  proxyUrl,
  format = 'mp3',
  candidateMime = '',
  filename = 'media',
  destinationDir,
  allowMuxedAudioFallback = false,
  chunkBytes = DEFAULT_CHUNK_BYTES,
  onProgress = () => {},
  signal = null,
} = {}) {
  const wantAudio = format === 'mp3';
  const startedAt = Date.now();
  const headerDiagnostics = [];
  const allBuffers = [];
  let receivedBytes = 0;
  let totalExpected = 0;
  let detectedHeaderMime = '';
  let lastStatus = 0;

  const emitProgress = (chunkIndex, totalChunks, contentType = '') => {
    const elapsedSec = Math.max(0.15, (Date.now() - startedAt) / 1000);
    const speedBytesPerSec = Math.round(receivedBytes / elapsedSec);
    const percent =
      totalExpected > 0
        ? Math.min(100, Math.max(0, Math.round((receivedBytes / totalExpected) * 100)))
        : null;
    onProgress({
      stage: 'downloading',
      filename,
      format,
      percent,
      receivedBytes,
      totalBytes: totalExpected,
      chunkIndex,
      totalChunks,
      speedBytesPerSec,
      contentType,
    });
  };

  async function fetchSlice(rangeHeader, sliceIndex) {
    const res = await fetchWithTimeout(
      proxyUrl,
      {
        method: 'GET',
        headers: rangeHeader ? { Range: rangeHeader } : undefined,
      },
      DEFAULT_SLICE_TIMEOUT_MS,
      signal,
    );
    lastStatus = res.status;

    const rawContentTypeFull = String(res.headers.get('content-type') || '').trim();
    const cleanContentType = rawContentTypeFull.split(';')[0].trim().toLowerCase();
    const upstreamContentType = String(res.headers.get('x-upstream-content-type') || '').trim();
    const resolvedHeaderMimeFull = String(res.headers.get('x-resolved-media-mime') || '').trim();
    const resolvedHeaderMime = resolvedHeaderMimeFull.split(';')[0].trim().toLowerCase();
    const contentRange = String(res.headers.get('content-range') || '').trim();
    const contentLength = Number(res.headers.get('content-length') || 0) || 0;
    const acceptRanges = String(res.headers.get('accept-ranges') || '').trim();

    const effectiveMime =
      resolvedHeaderMime && resolvedHeaderMime !== 'application/octet-stream'
        ? upstreamContentType.toLowerCase().includes('codecs=') &&
          upstreamContentType.split(';')[0].trim().toLowerCase() === resolvedHeaderMime
          ? upstreamContentType
          : resolvedHeaderMimeFull
        : rawContentTypeFull || upstreamContentType;

    headerDiagnostics.push({
      sliceIndex,
      rangeHeader: rangeHeader || 'single-get',
      status: res.status,
      contentType: rawContentTypeFull,
      upstreamContentType,
      resolvedMediaMime: resolvedHeaderMimeFull,
      candidateMime,
      contentRange,
      contentLength,
      acceptRanges,
    });

    if (res.status === 416) {
      return { retrySingleGet: true, status: 416, buf: Buffer.alloc(0), effectiveMime };
    }
    if (!res.ok && res.status !== 206) {
      throw new Error(`HTTP ${res.status}`);
    }
    if (isRejectedTextOrPlaylistContentType(cleanContentType)) {
      throw new Error(`Rejected upstream type (${cleanContentType})`);
    }

    const crTotal = parseContentRangeTotal(contentRange);
    if (crTotal > 0 && totalExpected <= 0) {
      totalExpected = crTotal;
    } else if (res.status === 200 && contentLength > 0 && totalExpected <= 0) {
      totalExpected = contentLength;
    }

    const ab = await res.arrayBuffer();
    const buf = Buffer.from(ab);
    if (sliceIndex === 1 && (buf.byteLength < 64 || looksLikeTextOrPlaylistBuffer(buf))) {
      throw new Error('Received HTML/playlist instead of media');
    }

    return {
      retrySingleGet: false,
      status: res.status,
      buf,
      effectiveMime,
      isPartial: res.status === 206,
      contentRangeTotal: crTotal,
    };
  }

  try {
    let firstSlice;
    try {
      firstSlice = await fetchSlice(`bytes=0-${chunkBytes - 1}`, 1);
      if (firstSlice.retrySingleGet) {
        firstSlice = await fetchSlice(null, 1);
      }
    } catch (err) {
      if (lastStatus === 403) {
        firstSlice = await fetchSlice(null, 1);
      } else {
        throw err;
      }
    }

    detectedHeaderMime = firstSlice.effectiveMime || '';
    allBuffers.push(firstSlice.buf);
    receivedBytes += firstSlice.buf.byteLength;

    const estChunks =
      totalExpected > 0
        ? firstSlice.isPartial
          ? Math.max(1, Math.ceil(totalExpected / chunkBytes))
          : 1
        : 1;
    emitProgress(1, estChunks, detectedHeaderMime);

    if (firstSlice.isPartial && totalExpected > receivedBytes) {
      let sliceIdx = 1;
      while (receivedBytes < totalExpected) {
        sliceIdx += 1;
        const rangeStart = receivedBytes;
        const rangeEnd = Math.min(totalExpected - 1, rangeStart + chunkBytes - 1);
        let sliceData = null;
        let lastErr = null;
        for (let attempt = 0; attempt < 3; attempt += 1) {
          try {
            sliceData = await fetchSlice(`bytes=${rangeStart}-${rangeEnd}`, sliceIdx);
            if (sliceData && sliceData.buf.byteLength > 0) break;
          } catch (err) {
            lastErr = err;
          }
        }
        if (!sliceData || sliceData.buf.byteLength === 0) {
          throw lastErr || new Error('Chunk transfer interrupted');
        }
        allBuffers.push(sliceData.buf);
        receivedBytes += sliceData.buf.byteLength;
        emitProgress(sliceIdx, Math.max(sliceIdx, Math.ceil(totalExpected / chunkBytes)), detectedHeaderMime);
      }
    }

    const fullBuffer = Buffer.concat(allBuffers);
    if (fullBuffer.byteLength < 64) {
      return {
        ok: false,
        error: 'Downloaded media stream was empty',
        headerDiagnostics,
      };
    }

    const headerSample = fullBuffer.subarray(0, Math.min(fullBuffer.byteLength, 256));
    const meta = resolveMediaMetadata(format, candidateMime, detectedHeaderMime, headerSample);

    if (wantAudio && !meta.isAudio && !allowMuxedAudioFallback) {
      return {
        ok: false,
        error: `Skipped mismatched video stream (${meta.mimeType}) for MP3 download`,
        mimeType: meta.mimeType,
        extension: meta.extension,
        container: meta.container,
        headerDiagnostics,
      };
    }
    if (!wantAudio && meta.isAudio) {
      return {
        ok: false,
        error: `Skipped audio-only stream (${meta.mimeType}) for MP4 download`,
        mimeType: meta.mimeType,
        extension: meta.extension,
        container: meta.container,
        headerDiagnostics,
      };
    }

    const baseNameNoExt = sanitizeFilename(filename, 'media').replace(/\.[a-z0-9]{2,5}$/i, '');
    const targetName = `${baseNameNoExt}.${meta.extension}`;
    const { baseDir, finalName, resolvedTarget } = ensureSafeDestinationPath(
      destinationDir,
      targetName,
      `.${meta.extension}`,
    );
    await fs.mkdir(baseDir, { recursive: true });
    const tmpPath = `${resolvedTarget}.part-${Date.now()}`;
    await fs.writeFile(tmpPath, fullBuffer);
    await fs.rename(tmpPath, resolvedTarget);

    onProgress({
      stage: 'saving',
      filename: finalName,
      format,
      percent: 100,
      receivedBytes: fullBuffer.byteLength,
      totalBytes: fullBuffer.byteLength,
      chunkIndex: headerDiagnostics.length,
      totalChunks: headerDiagnostics.length,
      speedBytesPerSec: Math.round(fullBuffer.byteLength / Math.max(0.15, (Date.now() - startedAt) / 1000)),
      contentType: meta.mimeType,
    });

    return {
      ok: true,
      path: resolvedTarget,
      filename: finalName,
      mimeType: meta.mimeType,
      extension: meta.extension,
      container: meta.container,
      isAudio: meta.isAudio,
      sizeBytes: fullBuffer.byteLength,
      chunksReceived: headerDiagnostics.length,
      headerDiagnostics,
      error: null,
    };
  } catch (err) {
    return {
      ok: false,
      error: err instanceof Error ? err.message : 'Chunked media download failed',
      headerDiagnostics,
    };
  }
}

module.exports = {
  INSTALLER_FILENAMES,
  inferInstallerPlatform,
  hasExpectedInstallerMagic,
  sniffMediaContainer,
  parseMp4FtypBrands,
  hasAudioOnlyMp4Brand,
  hasAudioOnlyCodecParam,
  resolveMediaMetadata,
  probeInstallerBuild,
  probeAndDownloadInstallerElectron,
  downloadChunkedVerifiedMediaElectron,
};
