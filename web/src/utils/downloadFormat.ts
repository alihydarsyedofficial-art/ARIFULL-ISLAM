import type { OfflineMediaRecord, StreamCandidate } from '../types';

export type MediaContainer = 'mp4' | 'mp3' | 'aac' | 'webm' | 'ogg' | 'mpeg_ts' | 'unknown';

export interface ResolvedDownloadMetadata {
  mimeType: string;
  extension: string;
  isAudio: boolean;
  container: MediaContainer;
}

const AUDIO_ONLY_ITAGS = new Set(['139', '140', '141', '249', '250', '251', '599', '600']);
const MUXED_VIDEO_ITAGS = new Set(['18', '22', '37', '38', '43', '59', '78']);

function extractItag(lowerUrl: string): string | null {
  const m = lowerUrl.match(/[?&]itag=(\d+)/);
  return m ? m[1] : null;
}

export function normalizeMediaMime(mimeType: string): string {
  const clean = String(mimeType || '').split(';')[0].trim().toLowerCase();
  if (clean === 'audio/mp3' || clean === 'audio/x-mpeg' || clean === 'audio/mpeg3') return 'audio/mpeg';
  if (clean === 'audio/x-m4a' || clean === 'audio/m4a') return 'audio/mp4';
  if (clean === 'audio/x-aac') return 'audio/aac';
  return clean;
}

export function hasAudioOnlyCodecParam(rawMimeType: string): boolean {
  const raw = String(rawMimeType || '').toLowerCase();
  const codecMatch = raw.match(/codecs\s*=\s*["']?([^"';]+)/i);
  if (!codecMatch?.[1]) return false;
  const codecs = codecMatch[1]
    .split(',')
    .map((c) => c.trim())
    .filter(Boolean);
  if (!codecs.length) return false;
  const hasVideoCodec = codecs.some((c) =>
    /^(avc[13]|hev1|hvc1|vp0?8|vp0?9|av01|mp4v|theora)/i.test(c),
  );
  if (hasVideoCodec) return false;
  return codecs.some((c) => /^(mp4a|opus|vorbis|aac|mp3|ac-3|ec-3|flac)/i.test(c));
}

export function containerForMime(mimeType: string): MediaContainer {
  const m = normalizeMediaMime(mimeType);
  if (m === 'audio/mpeg') return 'mp3';
  if (m === 'audio/aac') return 'aac';
  if (m === 'audio/mp4' || m === 'video/mp4') return 'mp4';
  if (m === 'audio/webm' || m === 'video/webm') return 'webm';
  if (m === 'audio/ogg' || m === 'video/ogg') return 'ogg';
  if (m === 'video/mp2t') return 'mpeg_ts';
  return 'unknown';
}

export function isMetadataCompatibleWithFormat(
  requestedFormat: 'mp4' | 'mp3',
  meta: ResolvedDownloadMetadata,
  allowMuxedAudioFallback = true,
): boolean {
  const mime = normalizeMediaMime(meta.mimeType);
  if (requestedFormat === 'mp3') {
    if (meta.isAudio || mime.startsWith('audio/')) return true;
    if (allowMuxedAudioFallback && (mime === 'video/mp4' || mime === 'video/webm' || mime === 'application/octet-stream')) {
      return true;
    }
    return false;
  }
  if (!meta.isAudio && (mime.startsWith('video/') || mime === 'application/octet-stream')) {
    return true;
  }
  return false;
}

export function isHlsStream(url: string, mimeType?: string): boolean {
  const m = String(mimeType || '').toLowerCase();
  const u = String(url || '').toLowerCase();
  return m.includes('mpegurl') || u.includes('.m3u8') || u.includes('/hls_playlist');
}

export function inferMimeFromStreamUrl(url: string): string {
  const rawLower = String(url || '').toLowerCase();
  let effectiveLower = rawLower;
  const nestedUrlMatch = rawLower.match(/[?&]url=([^&]+)/);
  if (nestedUrlMatch?.[1]) {
    try {
      effectiveLower = decodeURIComponent(nestedUrlMatch[1]).toLowerCase();
    } catch {
      effectiveLower = rawLower;
    }
  }
  const mimeMatch = effectiveLower.match(/[?&]mime=([^&]+)/) || rawLower.match(/[?&]mime=([^&]+)/);
  if (mimeMatch?.[1]) {
    try {
      const decoded = normalizeMediaMime(decodeURIComponent(mimeMatch[1]));
      if (decoded.startsWith('audio/') || decoded.startsWith('video/')) return decoded;
    } catch {
      // ignore
    }
  }
  const itag = extractItag(effectiveLower) || extractItag(rawLower);
  if (itag === '139' || itag === '140' || itag === '141' || itag === '599') return 'audio/mp4';
  if (itag === '249' || itag === '250' || itag === '251' || itag === '600') return 'audio/webm';
  if (itag === '18' || itag === '22' || itag === '37' || itag === '38' || itag === '59' || itag === '78') return 'video/mp4';
  if (itag === '43') return 'video/webm';
  if (/\.mp3(\?|$|#)|[?&](?:format|audioformat)=mp3\b/.test(effectiveLower)) return 'audio/mpeg';
  if (/\.m4a(\?|$|#)/.test(effectiveLower)) return 'audio/mp4';
  if (/\.ogg(\?|$|#)/.test(effectiveLower)) return 'audio/ogg';
  if (/\.weba(\?|$|#)/.test(effectiveLower)) return 'audio/webm';
  if (/\.mp4(\?|$|#)/.test(effectiveLower)) return 'video/mp4';
  if (/\.webm(\?|$|#)/.test(effectiveLower)) return 'video/webm';
  return '';
}

export function isAudioCandidate(cand: Pick<StreamCandidate, 'url' | 'mimeType' | 'isAudioOnly'>): boolean {
  if (isHlsStream(cand.url, cand.mimeType)) return false;
  const m = normalizeMediaMime(cand.mimeType);
  const urlMime = inferMimeFromStreamUrl(cand.url);
  if (m.startsWith('video/') || urlMime.startsWith('video/')) return false;
  const lowerUrl = String(cand.url || '').toLowerCase();
  if (lowerUrl.includes('mime=video') || lowerUrl.includes('mime%3dvideo')) return false;
  const itag = extractItag(lowerUrl);
  if (itag && MUXED_VIDEO_ITAGS.has(itag)) return false;
  if (m.startsWith('audio/') || urlMime.startsWith('audio/')) return true;
  if (lowerUrl.includes('mime=audio') || lowerUrl.includes('mime%3daudio')) return true;
  if (itag && AUDIO_ONLY_ITAGS.has(itag)) return true;
  return Boolean(cand.isAudioOnly) && (!m || m === 'application/octet-stream');
}

export function isVideoCandidate(cand: Pick<StreamCandidate, 'url' | 'mimeType' | 'isAudioOnly'>): boolean {
  if (isHlsStream(cand.url, cand.mimeType)) return false;
  if (isAudioCandidate(cand)) return false;
  const m = normalizeMediaMime(cand.mimeType);
  const urlMime = inferMimeFromStreamUrl(cand.url);
  if (m.startsWith('audio/') || urlMime.startsWith('audio/')) return false;
  if (m && !m.startsWith('video/') && m !== 'application/octet-stream') return false;
  if (m.startsWith('video/') || urlMime.startsWith('video/')) return true;
  const itag = extractItag(String(cand.url || '').toLowerCase());
  if (itag && MUXED_VIDEO_ITAGS.has(itag)) return true;
  return !cand.isAudioOnly;
}

export function extensionForMime(mimeType: string): string {
  const m = String(mimeType || '').split(';')[0].trim().toLowerCase();
  if (m.includes('audio/mpeg') || m === 'audio/mp3') return 'mp3';
  if (m.includes('audio/mp4') || m.includes('m4a') || m.includes('aac')) return 'm4a';
  if (m.includes('audio/webm')) return 'webm';
  if (m.includes('audio/ogg')) return 'ogg';
  if (m.includes('audio/wav')) return 'wav';
  if (m.includes('video/webm')) return 'webm';
  if (m.includes('video/mp2t')) return 'ts';
  if (m.includes('video/x-matroska')) return 'mkv';
  return 'mp4';
}

export function sniffContainerFromBuffer(buf: ArrayBuffer): MediaContainer {
  const bytes = new Uint8Array(buf, 0, Math.min(buf.byteLength, 200));
  if (bytes.length < 4) return 'unknown';

  const b0 = bytes[0];
  const b1 = bytes[1];
  const b2 = bytes[2];
  const b3 = bytes[3];

  if (b0 === 0x49 && b1 === 0x44 && b2 === 0x33) return 'mp3';
  if (b0 === 0xff && (b1 & 0xf6) === 0xf0) return 'aac';
  if (b0 === 0xff && (b1 & 0xe0) === 0xe0 && (b1 & 0x18) !== 0x08 && (b1 & 0x06) !== 0x00) {
    return 'mp3';
  }
  if (
    bytes.length >= 8 &&
    bytes[4] === 0x66 &&
    bytes[5] === 0x74 &&
    bytes[6] === 0x79 &&
    bytes[7] === 0x70
  ) {
    return 'mp4';
  }
  if (b0 === 0x1a && b1 === 0x45 && b2 === 0xdf && b3 === 0xa3) return 'webm';
  if (b0 === 0x4f && b1 === 0x67 && b2 === 0x67 && b3 === 0x53) return 'ogg';
  if (b0 === 0x47 && (bytes.length < 189 || bytes[188] === 0x47)) return 'mpeg_ts';

  return 'unknown';
}

export function parseMp4FtypBrands(buf: ArrayBuffer): {
  majorBrand: string;
  compatibleBrands: string[];
} {
  const bytes = new Uint8Array(buf, 0, Math.min(buf.byteLength, 96));
  if (
    bytes.length < 12 ||
    bytes[4] !== 0x66 ||
    bytes[5] !== 0x74 ||
    bytes[6] !== 0x79 ||
    bytes[7] !== 0x70
  ) {
    return { majorBrand: '', compatibleBrands: [] };
  }
  const readFourCc = (offset: number) =>
    String.fromCharCode(bytes[offset], bytes[offset + 1], bytes[offset + 2], bytes[offset + 3]);
  const majorBrand = readFourCc(8);
  const rawBoxSize =
    ((bytes[0] << 24) | (bytes[1] << 16) | (bytes[2] << 8) | bytes[3]) >>> 0;
  const ftypEnd =
    rawBoxSize >= 16 && rawBoxSize <= bytes.length ? rawBoxSize : bytes.length;
  const compatibleBrands: string[] = [];
  for (let off = 16; off + 4 <= ftypEnd; off += 4) {
    compatibleBrands.push(readFourCc(off));
  }
  return { majorBrand, compatibleBrands };
}

export function hasAudioOnlyMp4Brand(buf: ArrayBuffer): boolean {
  const { majorBrand, compatibleBrands } = parseMp4FtypBrands(buf);
  if (!majorBrand) return false;
  const allBrands = [majorBrand, ...compatibleBrands].map((b) => b.toUpperCase());
  return allBrands.some((b) => b === 'M4A ' || b === 'M4B ');
}

export function hasDashMp4Brand(buf: ArrayBuffer): boolean {
  const { majorBrand, compatibleBrands } = parseMp4FtypBrands(buf);
  if (!majorBrand) return false;
  const allBrands = [majorBrand, ...compatibleBrands].map((b) => b.toUpperCase());
  return allBrands.some(
    (b) => b === 'DASH' || b === 'ISO5' || b === 'ISO6' || b === 'MP42' || b === 'ISOM',
  );
}

export function estimateAudioBitrate(
  cand: Pick<StreamCandidate, 'url' | 'mimeType' | 'bitrate' | 'qualityLabel'>,
): number {
  const num = Number(cand.bitrate);
  if (Number.isFinite(num) && num > 0) {
    return num < 1000 ? Math.round(num * 1000) : Math.round(num);
  }
  const qStr = String(cand.qualityLabel || '');
  const kbpsMatch = qStr.match(/(\d{2,3})\s*k(?:bps)?/i);
  if (kbpsMatch?.[1]) return Number(kbpsMatch[1]) * 1000;
  const qUpper = qStr.toUpperCase();
  if (qUpper.includes('AUDIO_QUALITY_HIGH')) return 256000;
  if (qUpper.includes('AUDIO_QUALITY_MEDIUM')) return 128000;
  if (qUpper.includes('AUDIO_QUALITY_LOW')) return 48000;

  const rawLower = String(cand.url || '').toLowerCase();
  let effectiveLower = rawLower;
  const nestedUrlMatch = rawLower.match(/[?&]url=([^&]+)/);
  if (nestedUrlMatch?.[1]) {
    try {
      effectiveLower = decodeURIComponent(nestedUrlMatch[1]).toLowerCase();
    } catch {
      effectiveLower = rawLower;
    }
  }
  const itag = extractItag(effectiveLower) || extractItag(rawLower);
  switch (itag) {
    case '141':
      return 256000;
    case '251':
      return 160000;
    case '140':
      return 128000;
    case '250':
      return 70000;
    case '249':
      return 50000;
    case '139':
      return 48000;
    case '600':
      return 35000;
    case '599':
      return 32000;
    default:
      return 0;
  }
}

export function isM4aAacCandidate(
  cand: Pick<StreamCandidate, 'url' | 'mimeType' | 'qualityLabel'>,
): boolean {
  const rawMime = String(cand.mimeType || '').toLowerCase();
  const normalized = normalizeMediaMime(cand.mimeType || inferMimeFromStreamUrl(cand.url));
  if (
    normalized === 'audio/mp4' ||
    normalized === 'audio/aac' ||
    rawMime.includes('mp4a') ||
    rawMime.includes('m4a') ||
    rawMime.includes('aac')
  ) {
    return true;
  }
  const urlMime = inferMimeFromStreamUrl(cand.url);
  if (urlMime === 'audio/mp4' || urlMime === 'audio/aac') return true;
  const label = String(cand.qualityLabel || '').toLowerCase();
  return !normalized.startsWith('video/') && (label.includes('m4a') || label.includes('aac'));
}

function isMp3Candidate(cand: Pick<StreamCandidate, 'url' | 'mimeType'>): boolean {
  const normalized = normalizeMediaMime(cand.mimeType || inferMimeFromStreamUrl(cand.url));
  return normalized === 'audio/mpeg' || normalized.includes('mp3');
}

function audioPlaybackContainerRank(cand: Pick<StreamCandidate, 'url' | 'mimeType' | 'qualityLabel'>): number {
  if (isM4aAacCandidate(cand)) return 0;
  if (isMp3Candidate(cand)) return 1;
  const m = normalizeMediaMime(cand.mimeType || inferMimeFromStreamUrl(cand.url));
  if (m === 'audio/webm') return 2;
  if (m === 'audio/ogg') return 3;
  if (m.startsWith('audio/')) return 4;
  if (m === 'video/mp4') return 5;
  return 6;
}

function compareByDirectThenBitrateDesc(a: StreamCandidate, b: StreamCandidate): number {
  const localDiff = (a.url.includes('local=true') ? 1 : 0) - (b.url.includes('local=true') ? 1 : 0);
  if (localDiff !== 0) return localDiff;
  return estimateAudioBitrate(b) - estimateAudioBitrate(a);
}

export function reorderAudioCandidatesM4aFirst(
  candidates: StreamCandidate[],
  allowVideoFallback = false,
): StreamCandidate[] {
  const m4aAac: StreamCandidate[] = [];
  const mp3: StreamCandidate[] = [];
  const otherAudio: StreamCandidate[] = [];
  const videoFallback: StreamCandidate[] = [];

  for (const c of candidates) {
    if (!c?.url || isHlsStream(c.url, c.mimeType)) continue;
    if (!allowVideoFallback && !isAudioCandidate(c)) continue;

    const m = normalizeMediaMime(c.mimeType || inferMimeFromStreamUrl(c.url));
    if (isM4aAacCandidate(c)) {
      m4aAac.push(c);
    } else if (isMp3Candidate(c)) {
      mp3.push(c);
    } else if (m.startsWith('audio/') || isAudioCandidate(c)) {
      otherAudio.push(c);
    } else if (allowVideoFallback) {
      videoFallback.push(c);
    }
  }

  m4aAac.sort(compareByDirectThenBitrateDesc);
  mp3.sort(compareByDirectThenBitrateDesc);
  otherAudio.sort((a, b) => {
    const rankDiff = audioPlaybackContainerRank(a) - audioPlaybackContainerRank(b);
    if (rankDiff !== 0) return rankDiff;
    return compareByDirectThenBitrateDesc(a, b);
  });
  videoFallback.sort((a, b) => {
    const rankDiff = audioPlaybackContainerRank(a) - audioPlaybackContainerRank(b);
    if (rankDiff !== 0) return rankDiff;
    return (b.heightPx || 0) - (a.heightPx || 0);
  });

  return [...m4aAac, ...mp3, ...otherAudio, ...videoFallback];
}

export function rankAudioCandidates(
  candidates: StreamCandidate[],
  allowVideoFallback = false,
): StreamCandidate[] {
  return reorderAudioCandidatesM4aFirst(candidates, allowVideoFallback);
}

function isAllowedCandidateUrl(u: string): boolean {
  const trimmed = String(u || '').trim();
  if (!trimmed) return false;
  return (
    trimmed.startsWith('https://') ||
    trimmed.startsWith('http://') ||
    trimmed.startsWith('/api/') ||
    trimmed.startsWith('//')
  );
}

export function selectHlsVideoCandidates(
  preResolved: StreamCandidate[],
  videoPool: StreamCandidate[],
): StreamCandidate[] {
  const byUrl = new Map<string, StreamCandidate>();
  for (const c of [...videoPool, ...preResolved]) {
    const u = String(c?.url || '').trim();
    if (!u || !isAllowedCandidateUrl(u) || !isHlsStream(u, c.mimeType)) continue;
    if (!byUrl.has(u)) {
      byUrl.set(u, {
        ...c,
        url: u,
        mimeType: 'application/x-mpegurl',
        isAudioOnly: false,
      });
    }
  }
  return Array.from(byUrl.values());
}

export function selectDownloadCandidates(
  format: 'mp4' | 'mp3',
  preResolved: StreamCandidate[],
  audioPool: StreamCandidate[],
  videoPool: StreamCandidate[],
  maxHeight: number,
  allowMuxedFallbackForAudio = true,
): StreamCandidate[] {
  const dedupeAndNormalize = (list: StreamCandidate[], isAudioTarget: boolean): StreamCandidate[] => {
    const byUrl = new Map<string, StreamCandidate>();
    for (const c of list) {
      const u = String(c?.url || '').trim();
      if (!isAllowedCandidateUrl(u)) continue;
      const rawMime = normalizeMediaMime(c.mimeType);
      const urlMime = inferMimeFromStreamUrl(u);
      const canonicalMime =
        (rawMime.startsWith(isAudioTarget ? 'audio/' : 'video/') ? rawMime : '') ||
        (urlMime.startsWith(isAudioTarget ? 'audio/' : 'video/') ? urlMime : '') ||
        (isAudioTarget ? 'audio/mp4' : 'video/mp4');
      const bitrate = isAudioTarget ? estimateAudioBitrate(c) : c.bitrate;
      const normalized: StreamCandidate = {
        ...c,
        url: u,
        mimeType: canonicalMime,
        container: containerForMime(canonicalMime),
        extension: extensionForMime(canonicalMime),
        bitrate,
        isAudioOnly: isAudioTarget,
      };
      const existing = byUrl.get(u);
      if (!existing) {
        byUrl.set(u, normalized);
      } else {
        const mergedMime =
          rawMime.startsWith(isAudioTarget ? 'audio/' : 'video/')
            ? rawMime
            : existing.mimeType || normalized.mimeType;
        byUrl.set(u, {
          ...existing,
          ...normalized,
          mimeType: mergedMime,
          container: containerForMime(mergedMime),
          extension: extensionForMime(mergedMime),
          bitrate: Math.max(Number(existing.bitrate || 0), Number(normalized.bitrate || 0)) || undefined,
          qualityLabel: existing.qualityLabel || normalized.qualityLabel,
          uaKey: existing.uaKey || normalized.uaKey,
        });
      }
    }
    return Array.from(byUrl.values());
  };

  if (format === 'mp3') {
    const audioOnly = [...audioPool, ...preResolved].filter((c) => isAudioCandidate(c));
    const mergedUnique = dedupeAndNormalize(audioOnly, true);
    const rankedAudio = reorderAudioCandidatesM4aFirst(mergedUnique, false);
    if (rankedAudio.length > 0 || !allowMuxedFallbackForAudio) {
      return rankedAudio;
    }
    const muxedMp4Fallback = [...videoPool, ...preResolved]
      .filter((c) => {
        if (!isVideoCandidate(c)) return false;
        const m = normalizeMediaMime(c.mimeType || inferMimeFromStreamUrl(c.url));
        return m === 'video/mp4' || m === 'video/webm' || !m;
      })
      .sort((a, b) => (a.heightPx || 9999) - (b.heightPx || 9999));
    return dedupeAndNormalize(muxedMp4Fallback, false);
  }

  const videoRank = (c: StreamCandidate): number => {
    const m = normalizeMediaMime(c.mimeType || inferMimeFromStreamUrl(c.url));
    if (m === 'video/mp4') return 0;
    if (m === 'video/webm') return 1;
    return 2;
  };
  const filtered = [...videoPool, ...preResolved].filter((c) => isVideoCandidate(c));
  filtered.sort((a, b) => {
    const rDiff = videoRank(a) - videoRank(b);
    if (rDiff !== 0) return rDiff;
    const localDiff = (a.url.includes('local=true') ? 1 : 0) - (b.url.includes('local=true') ? 1 : 0);
    if (localDiff !== 0) return localDiff;
    const ah = a.heightPx || 0;
    const bh = b.heightPx || 0;
    const aInCap = ah > 0 && ah <= maxHeight ? 0 : 1;
    const bInCap = bh > 0 && bh <= maxHeight ? 0 : 1;
    if (aInCap !== bInCap) return aInCap - bInCap;
    return aInCap === 0 ? bh - ah : ah - bh;
  });
  return dedupeAndNormalize(filtered, false);
}

export function resolveFinalDownloadMetadata(
  requestedFormat: 'mp4' | 'mp3',
  candidateMime: string,
  responseContentType: string,
  firstChunk: ArrayBuffer,
): ResolvedDownloadMetadata {
  const cleanResp = normalizeMediaMime(responseContentType);
  const cleanCand = normalizeMediaMime(candidateMime);
  const container = sniffContainerFromBuffer(firstChunk);
  const audioOnlyMp4 = container === 'mp4' && hasAudioOnlyMp4Brand(firstChunk);
  const audioOnlyRespCodec = hasAudioOnlyCodecParam(responseContentType);
  const audioOnlyCandCodec = hasAudioOnlyCodecParam(candidateMime);
  const isMislabeledDashM4a =
    container === 'mp4' &&
    requestedFormat === 'mp3' &&
    (cleanCand.startsWith('audio/') || audioOnlyCandCodec) &&
    (cleanResp === 'video/mp4' || cleanResp === 'application/octet-stream' || !cleanResp) &&
    hasDashMp4Brand(firstChunk);

  const effectiveAudio =
    container === 'mp3' || container === 'aac' || container === 'ogg' || audioOnlyMp4
      ? true
      : container === 'mpeg_ts'
        ? false
        : audioOnlyRespCodec || isMislabeledDashM4a
          ? true
          : cleanResp.startsWith('audio/')
            ? true
            : cleanResp.startsWith('video/')
              ? false
              : requestedFormat === 'mp3' || cleanCand.startsWith('audio/');

  switch (container) {
    case 'mp3':
      return { mimeType: 'audio/mpeg', extension: 'mp3', isAudio: true, container };
    case 'aac':
      return { mimeType: 'audio/aac', extension: 'aac', isAudio: true, container };
    case 'mp4':
      return effectiveAudio
        ? { mimeType: 'audio/mp4', extension: 'm4a', isAudio: true, container }
        : { mimeType: 'video/mp4', extension: 'mp4', isAudio: false, container };
    case 'webm':
      return effectiveAudio
        ? { mimeType: 'audio/webm', extension: 'webm', isAudio: true, container }
        : { mimeType: 'video/webm', extension: 'webm', isAudio: false, container };
    case 'ogg':
      return { mimeType: 'audio/ogg', extension: 'ogg', isAudio: true, container };
    case 'mpeg_ts':
      return { mimeType: 'video/mp2t', extension: 'ts', isAudio: false, container };
    default: {
      const chosenMime =
        cleanResp.startsWith('audio/') || cleanResp.startsWith('video/')
          ? cleanResp
          : cleanCand.startsWith('audio/') || cleanCand.startsWith('video/')
            ? cleanCand
            : effectiveAudio
              ? 'audio/mpeg'
              : 'video/mp4';
      return {
        mimeType: chosenMime,
        extension: extensionForMime(chosenMime),
        isAudio: chosenMime.startsWith('audio/'),
        container: containerForMime(chosenMime),
      };
    }
  }
}

export function buildOfflineMediaRecord(params: {
  id: string;
  title: string;
  channel: string;
  thumbnailUrl: string;
  createdAt?: number;
  blob: Blob;
  meta: ResolvedDownloadMetadata;
}): OfflineMediaRecord {
  const canonicalMime = normalizeMediaMime(params.meta.mimeType) || (params.meta.isAudio ? 'audio/mpeg' : 'video/mp4');
  const resolvedContainer =
    params.meta.container && params.meta.container !== 'unknown'
      ? params.meta.container
      : containerForMime(canonicalMime);
  const ext = params.meta.extension || extensionForMime(canonicalMime);
  const alignedBlob =
    params.blob.type === canonicalMime
      ? params.blob
      : new Blob([params.blob], { type: canonicalMime });
  return {
    id: params.id,
    title: params.title,
    channel: params.channel,
    mimeType: canonicalMime,
    container: resolvedContainer,
    extension: ext,
    sizeBytes: alignedBlob.size,
    thumbnailUrl: params.thumbnailUrl,
    createdAt: params.createdAt ?? Date.now(),
    blob: alignedBlob,
  };
}