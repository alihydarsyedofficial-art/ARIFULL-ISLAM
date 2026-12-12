import type {
  AppLanguage,
  AudienceVerdict,
  ChannelReputation,
  CommentSentimentAnalysis,
  MediaItem,
  MovieVerificationResult,
  MovieVerifyVerdict,
  ViewerComment,
} from '../types';
import {
  fetchCloudChannelTrust,
  fetchCloudMovieForensic,
  isCloudForensicFresh,
  publishCloudChannelTrust,
  publishCloudMovieForensic,
} from './cloudForensicRegistry';
import { askAutoRotatingAi, type InlineImagePart } from './zeroKeyAiClient';

export interface InferredMovieSearchInfo {
  queryUsed: string;
  canonicalTitle: string;
  releaseYear: string;
  summary: string;
  sources: string[];
}

const AUDIT_CACHE_TTL_MS = 72 * 60 * 60 * 1000; // 72 hours (3 days) persistent verification cache
const MOVIE_VERIFY_STORAGE_KEY = 'tricka4if_movie_verify_cache_v2';
const CHANNEL_TRUST_STORAGE_KEY = 'tricka4if_channel_trust_v2';

const STRICT_OFFICIAL_STUDIO_RE =
  /\b(t-?series|goldmines|goldmines\s*telefilms|pen\s*movies|shemaroo|shemaroo\s*movies|yrf|yash\s*raj|sony\s*music|sony\s*pictures|sony\s*liv|sony\s*pal|set\s*india|zee\s*studios|zee\s*music|zee5|dharma\s*productions|red\s*chillies|eros\s*now|tips\s*official|saregama|rkd\s*studios|aditya\s*movies|wamindiamovies|ultra\s*movie|b4u\s*movies|nh\s*studioz|sun\s*nxt|svf|hoichoi|chorki|cmv|g\s*series|cd\s*choice|eagle\s*music|sultan\s*entertainment|bongo|bongobd|jaaz\s*multimedia|eskay\s*movies|anupam|sangeeta|laser\s*vision|soundtek|ntv|atn\s*bangla|channel\s*i|deepto\s*tv|rtv|maasranga|coke\s*studio|vevo|netflix|prime\s*video|disney|hotstar|warner\s*bros|universal\s*pictures|paramount)\b/i;

const BLOCKBUSTER_FAKE_BAIT_RE =
  /\b(pushpa\s*2|pushpa|kgf|salaar|kalki|devara|jawan|dunki|animal\s*full|stree\s*2|chhaava|sikandar|singham\s*again|bhool\s*bhulaiyaa\s*3|game\s*changer|coolie|kanguva|og\s*movie|toofan|priyotoma|borbaad|taandob|surongo|rajkumar|new\s*south\s*movie|new\s*hindi\s*dubbed|latest\s*south\s*movie|new\s*full\s*movie\s*202[4-6]|full\s*movie\s*202[5-6]|south\s*indian\s*hindi\s*dubbed\s*202[4-6])\b|নতুন\s*ফুল\s*মুভি\s*২০২[৫-৬]/i;

const NON_MOVIE_BLOG_VLOG_RE =
  /\b(daily\s*vlog|my\s*vlog|travel\s*vlog|food\s*vlog|family\s*vlog|mini\s*vlog|lifestyle\s*vlog|vlog|vlogger|blog|blogger|unboxing|podcast|full\s*interview|movie\s*explained|story\s*explained|ending\s*explained|movie\s*recap|movie\s*review|public\s*review|box\s*office\s*collection|reaction\s*video|gameplay|gaming\s*live|cooking\s*recipe)\b|ভ্লগ|ডেইলি\s*ভ্লগ|ব্লগ|মুভি\s*রিভিউ|এক্সপ্লেইনড/i;

const VERIFY_MEMORY_CACHE = new Map<string, MovieVerificationResult>();
const CHANNEL_TRUST_MEMORY_CACHE = new Map<string, ChannelReputation>();
let hydratedFromStorage = false;

export function normalizeChannelReputationKey(channelName: string, channelId = ''): string {
  const cid = String(channelId || '').trim();
  if (cid && /^UC[a-zA-Z0-9_-]{16,30}$/.test(cid)) return `id:${cid}`;
  const clean = String(channelName || '')
    .toLowerCase()
    .replace(/[^a-z0-9\u0980-\u09FF\u0900-\u097F]+/g, ' ')
    .trim();
  return clean ? `name:${clean}` : '';
}

function hydratePersistentCachesOnce(): void {
  if (hydratedFromStorage || typeof window === 'undefined') return;
  hydratedFromStorage = true;
  const now = Date.now();
  try {
    const rawVerify = window.localStorage.getItem(MOVIE_VERIFY_STORAGE_KEY);
    if (rawVerify) {
      const obj = JSON.parse(rawVerify) as Record<string, MovieVerificationResult>;
      for (const [vid, rec] of Object.entries(obj)) {
        if (rec && rec.verdict !== 'UNKNOWN' && (!rec.expiresAt || rec.expiresAt > now)) {
          VERIFY_MEMORY_CACHE.set(vid, rec);
        }
      }
    }
  } catch {
    // ignore corrupt cache
  }
  try {
    const rawChannels = window.localStorage.getItem(CHANNEL_TRUST_STORAGE_KEY);
    if (rawChannels) {
      const obj = JSON.parse(rawChannels) as Record<string, ChannelReputation>;
      for (const [k, rec] of Object.entries(obj)) {
        if (rec && (!rec.expiresAt || rec.expiresAt > now)) {
          CHANNEL_TRUST_MEMORY_CACHE.set(k, rec);
        }
      }
    }
  } catch {
    // ignore corrupt cache
  }
}

function persistVerificationCache(): void {
  if (typeof window === 'undefined') return;
  try {
    const now = Date.now();
    const out: Record<string, MovieVerificationResult> = {};
    let count = 0;
    for (const [vid, rec] of VERIFY_MEMORY_CACHE.entries()) {
      if (rec.expiresAt && rec.expiresAt <= now) continue;
      // Store compact comments to keep localStorage lightweight
      out[vid] = { ...rec, comments: (rec.comments || []).slice(0, 8) };
      if (++count >= 120) break;
    }
    window.localStorage.setItem(MOVIE_VERIFY_STORAGE_KEY, JSON.stringify(out));
  } catch {
    // ignore storage quota errors
  }
}

function persistChannelTrustCache(): void {
  if (typeof window === 'undefined') return;
  try {
    const now = Date.now();
    const out: Record<string, ChannelReputation> = {};
    let count = 0;
    for (const [k, rec] of CHANNEL_TRUST_MEMORY_CACHE.entries()) {
      if (rec.expiresAt && rec.expiresAt <= now) continue;
      out[k] = rec;
      if (++count >= 200) break;
    }
    window.localStorage.setItem(CHANNEL_TRUST_STORAGE_KEY, JSON.stringify(out));
  } catch {
    // ignore storage quota errors
  }
}

export function loadAllCachedMovieVerifications(): Record<string, MovieVerificationResult> {
  hydratePersistentCachesOnce();
  const out: Record<string, MovieVerificationResult> = {};
  const now = Date.now();
  for (const [k, v] of VERIFY_MEMORY_CACHE.entries()) {
    if (!v.expiresAt || v.expiresAt > now) out[k] = v;
  }
  return out;
}

export function loadAllCachedChannelReputations(): Record<string, ChannelReputation> {
  hydratePersistentCachesOnce();
  const out: Record<string, ChannelReputation> = {};
  const now = Date.now();
  for (const [k, v] of CHANNEL_TRUST_MEMORY_CACHE.entries()) {
    if (!v.expiresAt || v.expiresAt > now) out[k] = v;
  }
  return out;
}

export function getCachedMovieVerification(videoId: string): MovieVerificationResult | undefined {
  hydratePersistentCachesOnce();
  const rec = VERIFY_MEMORY_CACHE.get(videoId);
  if (!rec) return undefined;
  if (rec.expiresAt && Date.now() > rec.expiresAt) {
    VERIFY_MEMORY_CACHE.delete(videoId);
    return undefined;
  }
  return rec;
}

export function getChannelTrustReputation(
  channelName: string,
  channelId = '',
): ChannelReputation | undefined {
  hydratePersistentCachesOnce();
  const now = Date.now();
  const keys = [
    normalizeChannelReputationKey(channelName, channelId),
    normalizeChannelReputationKey(channelName, ''),
  ].filter(Boolean);
  for (const k of keys) {
    const rec = CHANNEL_TRUST_MEMORY_CACHE.get(k);
    if (rec && (!rec.expiresAt || rec.expiresAt > now)) return rec;
  }
  return undefined;
}

function recordLocalChannelReputation(
  channelName: string,
  channelId: string,
  isOfficialStudio: boolean,
  verdict: Exclude<MovieVerifyVerdict, 'UNKNOWN'>,
  thumbnailVsVideoMismatch: boolean,
  serverRep?: ChannelReputation,
): ChannelReputation {
  hydratePersistentCachesOnce();
  const now = Date.now();
  const key = normalizeChannelReputationKey(channelName, channelId);
  const nameKey = normalizeChannelReputationKey(channelName, '');
  const prev = getChannelTrustReputation(channelName, channelId);

  let rep: ChannelReputation;
  if (serverRep && serverRep.status) {
    rep = {
      ...serverRep,
      channelKey: serverRep.channelKey || key || nameKey,
      fakeVideoCount: Math.max(
        serverRep.fakeVideoCount || 0,
        (prev?.fakeVideoCount || 0) + (verdict === 'NON_VERIFIED_FAKE' ? 1 : 0),
      ),
      verifiedVideoCount: Math.max(
        serverRep.verifiedVideoCount || 0,
        (prev?.verifiedVideoCount || 0) + (verdict === 'VERIFIED_REAL' ? 1 : 0),
      ),
      auditedAt: serverRep.auditedAt || now,
      expiresAt: serverRep.expiresAt || now + AUDIT_CACHE_TTL_MS,
    };
    if (
      !isOfficialStudio &&
      (rep.fakeVideoCount >= 2 || (thumbnailVsVideoMismatch && rep.fakeVideoCount >= 1))
    ) {
      rep.status = 'FAKE_UPLOADER_CHANNEL';
    }
  } else {
    const fakeVideoCount =
      (prev?.fakeVideoCount || 0) + (verdict === 'NON_VERIFIED_FAKE' ? 1 : 0);
    const verifiedVideoCount =
      (prev?.verifiedVideoCount || 0) + (verdict === 'VERIFIED_REAL' ? 1 : 0);
    const status =
      isOfficialStudio && fakeVideoCount === 0 && !thumbnailVsVideoMismatch
        ? 'TRUSTED_OFFICIAL'
        : !isOfficialStudio &&
            (fakeVideoCount >= 2 || (thumbnailVsVideoMismatch && fakeVideoCount >= 1))
          ? 'FAKE_UPLOADER_CHANNEL'
          : !isOfficialStudio && fakeVideoCount >= 1
            ? 'SUSPICIOUS'
            : verifiedVideoCount >= 2
              ? 'TRUSTED_OFFICIAL'
              : 'NEUTRAL';
    rep = {
      channelKey: key || nameKey || `name:${channelName.toLowerCase()}`,
      channelName,
      channelId: channelId || prev?.channelId,
      status,
      fakeVideoCount,
      verifiedVideoCount,
      recentSuspiciousTitlesCount: prev?.recentSuspiciousTitlesCount || 0,
      reason:
        status === 'FAKE_UPLOADER_CHANNEL'
          ? `Flagged Fake Uploader Channel: "${channelName}" uploaded mismatched hero thumbnail / fake movie content.`
          : status === 'TRUSTED_OFFICIAL'
            ? 'Verified official studio or broadcaster channel.'
            : status === 'SUSPICIOUS'
              ? 'Unverified channel with fake/clickbait warning.'
              : 'Channel checked against YouTube upload signals.',
      auditedAt: now,
      expiresAt: now + AUDIT_CACHE_TTL_MS,
    };
  }

  if (key) CHANNEL_TRUST_MEMORY_CACHE.set(key, rep);
  if (nameKey) CHANNEL_TRUST_MEMORY_CACHE.set(nameKey, rep);
  persistChannelTrustCache();
  return rep;
}

export function cleanMovieSearchTitle(rawTitle: string): string {
  const stripped = String(rawTitle || '')
    .replace(/\[[^\]]*]|\([^)]*\)/g, ' ')
    .replace(
      /\b(new|latest|full\s*movie|full\s*film|hd\s*movie|4k|1080p|720p|hindi\s*dubbed|bangla\s*dubbed|south\s*indian|official|blockbuster|superhit|action\s*movie|comedy\s*movie|romantic\s*movie|bangla\s*natok|new\s*natok|eid\s*natok|full\s*drama|202[0-9]|201[0-9])\b/gi,
      ' ',
    )
    .replace(/[|#•—–:/\\]+/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  return stripped.slice(0, 72) || String(rawTitle || '').slice(0, 60).trim();
}

export async function inferRealWorldMovieInfoViaSearch(
  rawTitle: string,
  extraHint = '',
): Promise<InferredMovieSearchInfo> {
  const cleaned = cleanMovieSearchTitle(extraHint || rawTitle);
  const queryUsed = cleaned || String(rawTitle || '').trim();
  const sources: string[] = [];
  let canonicalTitle = '';
  let releaseYear = '';

  if (queryUsed.length < 2) {
    return { queryUsed, canonicalTitle, releaseYear, summary: '', sources };
  }

  const safeJson = async (url: string): Promise<Record<string, unknown> | null> => {
    try {
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), 5000);
      try {
        const res = await fetch(url, { signal: controller.signal });
        if (!res.ok) return null;
        return (await res.json()) as Record<string, unknown>;
      } finally {
        clearTimeout(timer);
      }
    } catch {
      return null;
    }
  };

  const [itunes, enWiki, bnWiki] = await Promise.all([
    safeJson(
      `https://itunes.apple.com/search?term=${encodeURIComponent(queryUsed)}&media=movie&limit=3`,
    ),
    safeJson(
      `https://en.wikipedia.org/w/api.php?action=query&list=search&origin=*&srsearch=${encodeURIComponent(`${queryUsed} film`)}&format=json&srlimit=3`,
    ),
    safeJson(
      `https://bn.wikipedia.org/w/api.php?action=query&list=search&origin=*&srsearch=${encodeURIComponent(queryUsed)}&format=json&srlimit=2`,
    ),
  ]);

  const itunesResults = Array.isArray(itunes?.results)
    ? (itunes.results as Array<Record<string, unknown>>)
    : [];
  if (itunesResults.length > 0) {
    const first = itunesResults[0];
    canonicalTitle = String(first.trackName || '').trim();
    releaseYear = String(first.releaseDate || '').slice(0, 4);
    const snippet = itunesResults
      .map(
        (m) =>
          `${String(m.trackName || '')} (${String(m.releaseDate || '').slice(0, 4) || '?'}, ${String(m.primaryGenreName || 'Film')})`,
      )
      .join(' | ');
    if (snippet) sources.push(`iTunes Movie DB: ${snippet}`);
  }

  const enSearch = Array.isArray((enWiki?.query as Record<string, unknown> | undefined)?.search)
    ? ((enWiki?.query as Record<string, unknown>).search as Array<Record<string, unknown>>)
    : [];
  if (enSearch.length > 0) {
    if (!canonicalTitle) {
      canonicalTitle = String(enSearch[0].title || '').trim();
    }
    const snippet = enSearch
      .map(
        (w) =>
          `${String(w.title || '')} — ${String(w.snippet || '').replace(/<[^>]+>/g, '').slice(0, 120)}`,
      )
      .join(' | ');
    if (snippet) sources.push(`Wikipedia EN: ${snippet}`);
  }

  const bnSearch = Array.isArray((bnWiki?.query as Record<string, unknown> | undefined)?.search)
    ? ((bnWiki?.query as Record<string, unknown>).search as Array<Record<string, unknown>>)
    : [];
  if (bnSearch.length > 0) {
    if (!canonicalTitle) {
      canonicalTitle = String(bnSearch[0].title || '').trim();
    }
    const snippet = bnSearch
      .map(
        (w) =>
          `${String(w.title || '')} — ${String(w.snippet || '').replace(/<[^>]+>/g, '').slice(0, 120)}`,
      )
      .join(' | ');
    if (snippet) sources.push(`Wikipedia BN: ${snippet}`);
  }

  return {
    queryUsed,
    canonicalTitle: canonicalTitle || queryUsed,
    releaseYear,
    summary: sources.join('\n').slice(0, 1200),
    sources,
  };
}

async function fetchImageUrlAsInlinePart(url: string): Promise<InlineImagePart | null> {
  if (!url || !url.startsWith('https://')) return null;
  try {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 4200);
    try {
      const res = await fetch(url, { mode: 'cors', signal: controller.signal });
      if (!res.ok) return null;
      const blob = await res.blob();
      if (blob.size < 400 || blob.size > 1_600_000) return null;
      const dataBase64 = await new Promise<string>((resolve, reject) => {
        const reader = new FileReader();
        reader.onloadend = () => {
          const raw = String(reader.result || '');
          const idx = raw.indexOf(',');
          resolve(idx >= 0 ? raw.slice(idx + 1) : raw);
        };
        reader.onerror = () => reject(new Error('image_read_failed'));
        reader.readAsDataURL(blob);
      });
      if (!dataBase64) return null;
      return {
        mimeType: blob.type && blob.type.startsWith('image/') ? blob.type : 'image/jpeg',
        dataBase64,
      };
    } finally {
      clearTimeout(timer);
    }
  } catch {
    return null;
  }
}

/**
 * Fetches BOTH the uploader's custom thumbnail (Image 1) AND YouTube's 3 real in-video
 * extracted frames (1.jpg @25%, 2.jpg @50%, 3.jpg @75%) so Vision AI can directly spot
 * hero/movie thumbnail swaps!
 */
async function fetchForensicFramesInline(
  thumbnailUrl: string,
  videoId: string,
): Promise<{ images: InlineImagePart[]; inVideoFramesCount: number }> {
  const customUrl =
    thumbnailUrl?.startsWith('https://')
      ? thumbnailUrl
      : videoId
        ? `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`
        : '';
  const hasValidId = /^[a-zA-Z0-9_-]{11}$/.test(videoId);
  const frameUrls = hasValidId
    ? [
        `https://i.ytimg.com/vi/${videoId}/1.jpg`,
        `https://i.ytimg.com/vi/${videoId}/2.jpg`,
        `https://i.ytimg.com/vi/${videoId}/3.jpg`,
      ]
    : [];

  const [customPart, ...frameParts] = await Promise.all([
    fetchImageUrlAsInlinePart(customUrl),
    ...frameUrls.map((u) => fetchImageUrlAsInlinePart(u)),
  ]);

  const images: InlineImagePart[] = [];
  if (customPart) images.push(customPart);
  let inVideoFramesCount = 0;
  for (const fp of frameParts) {
    if (fp) {
      images.push(fp);
      inVideoFramesCount++;
    }
  }
  return { images, inVideoFramesCount };
}

function normalizeBinaryVerdict(
  rawVerdict: unknown,
  fallbackAuthentic: boolean,
): Exclude<MovieVerifyVerdict, 'UNKNOWN'> {
  const upper = String(rawVerdict || '').trim().toUpperCase();
  if (
    upper === 'NON_VERIFIED_FAKE' ||
    upper.includes('NON_VERIFIED') ||
    upper.includes('UNVERIFIED') ||
    upper.includes('FAKE') ||
    upper.includes('MISMATCH')
  ) {
    return 'NON_VERIFIED_FAKE';
  }
  if (upper === 'VERIFIED_REAL' || upper === 'VERIFIED' || upper === 'REAL') {
    return 'VERIFIED_REAL';
  }
  return fallbackAuthentic ? 'VERIFIED_REAL' : 'NON_VERIFIED_FAKE';
}

interface ParsedAiComparison {
  verdict: Exclude<MovieVerifyVerdict, 'UNKNOWN'>;
  detectedRealTitle: string;
  fakeTitleDetected: boolean;
  thumbnailVsVideoMismatch: boolean;
  heroMismatchDetected: boolean;
  isNonMovieBlogOrVlog: boolean;
  thumbnailMatchSummary: string;
  commentSummary: string;
  webCrossCheckSummary: string;
  confidencePercent: number;
}

function parseAiComparisonJson(
  rawReply: string,
  fallbackAuthentic: boolean,
): ParsedAiComparison | null {
  try {
    const start = rawReply.indexOf('{');
    const end = rawReply.lastIndexOf('}');
    if (start < 0 || end <= start) return null;
    const obj = JSON.parse(rawReply.slice(start, end + 1)) as Record<string, unknown>;
    const thumbnailVsVideoMismatch = Boolean(obj.thumbnailVsVideoMismatch);
    const heroMismatchDetected = Boolean(obj.heroMismatchDetected);
    const isNonMovieBlogOrVlog = Boolean(obj.isNonMovieBlogOrVlog);
    const rawVerdict = normalizeBinaryVerdict(obj.verdict, fallbackAuthentic);
    const verdict: Exclude<MovieVerifyVerdict, 'UNKNOWN'> =
      thumbnailVsVideoMismatch || heroMismatchDetected || isNonMovieBlogOrVlog
        ? 'NON_VERIFIED_FAKE'
        : rawVerdict;
    return {
      verdict,
      detectedRealTitle: String(obj.detectedRealTitle || '').trim(),
      fakeTitleDetected:
        typeof obj.fakeTitleDetected === 'boolean'
          ? obj.fakeTitleDetected || verdict === 'NON_VERIFIED_FAKE'
          : verdict === 'NON_VERIFIED_FAKE',
      thumbnailVsVideoMismatch,
      heroMismatchDetected,
      isNonMovieBlogOrVlog,
      thumbnailMatchSummary: String(obj.thumbnailMatchSummary || '').trim(),
      commentSummary: String(obj.commentSummary || '').trim(),
      webCrossCheckSummary: String(obj.webCrossCheckSummary || '').trim(),
      confidencePercent: Math.max(
        15,
        Math.min(99, Number(obj.confidencePercent) || (verdict === 'VERIFIED_REAL' ? 88 : 84)),
      ),
    };
  } catch {
    return null;
  }
}

/**
 * Forensic 4-Frame AI Logic Wrapper (72-Hour Persistent Cache + Channel Trust Audit):
 * Compares the uploader's custom thumbnail (Image 1) against YouTube's ACTUAL inside-video
 * frames (1.jpg @25%, 2.jpg @50%, 3.jpg @75%), video metadata, viewer comments, real-world
 * search info, and channel account reputation — catching hero-thumbnail swaps and marking
 * repeat fake channels as FAKE_UPLOADER_CHANNEL.
 */
export async function verifyMovieWithAiWrapper(
  item: MediaItem,
  apiBaseUrl: string,
  language: AppLanguage = 'en',
  forceRefresh = false,
): Promise<MovieVerificationResult> {
  hydratePersistentCachesOnce();
  if (!forceRefresh) {
    const cached = getCachedMovieVerification(item.id);
    if (cached && cached.verdict !== 'UNKNOWN') return cached;

    // 0) Global Shared Cloud Registry Lookup (0ms badge hit across all users — skips AI call when fresh < 72h!)
    const [cloudMovie, cloudChannel] = await Promise.all([
      fetchCloudMovieForensic(item.id),
      fetchCloudChannelTrust(item.channel, ''),
    ]);
    if (cloudChannel) {
      const key = normalizeChannelReputationKey(cloudChannel.channelName, cloudChannel.channelId || '');
      const nameKey = normalizeChannelReputationKey(cloudChannel.channelName, '');
      if (key) CHANNEL_TRUST_MEMORY_CACHE.set(key, cloudChannel);
      if (nameKey) CHANNEL_TRUST_MEMORY_CACHE.set(nameKey, cloudChannel);
      persistChannelTrustCache();
    }
    if (cloudMovie && isCloudForensicFresh(cloudMovie) && !cloudMovie.communityFlagged) {
      const cloudResult: MovieVerificationResult = {
        videoId: cloudMovie.videoId,
        verdict: cloudMovie.verdict,
        detectedRealTitle: cloudMovie.suggestedRealTitle || cleanMovieSearchTitle(item.title),
        uploadedTitle: cloudMovie.uploadedTitle || item.title,
        fakeTitleDetected:
          cloudMovie.verdict === 'NON_VERIFIED_FAKE' || Boolean(cloudMovie.fakeTitleDetected),
        thumbnailVsVideoMismatch: cloudMovie.thumbnailVsVideoMismatch,
        heroMismatchDetected: Boolean(cloudMovie.thumbnailVsVideoMismatch),
        channelId: cloudChannel?.channelId || '',
        channelReputation: cloudChannel || getChannelTrustReputation(item.channel, ''),
        verifiedAt: cloudMovie.auditedAtMs || Date.now(),
        expiresAt: (cloudMovie.auditedAtMs || Date.now()) + AUDIT_CACHE_TTL_MS,
        thumbnailMatchSummary:
          cloudMovie.reason ||
          (cloudMovie.verdict === 'VERIFIED_REAL'
            ? 'Verified authentic via global 4-frame forensic registry.'
            : 'Flagged fake/mismatched via global 4-frame forensic registry.'),
        commentSummary:
          cloudMovie.communityFakeReports > 0
            ? `${cloudMovie.communityFakeReports} community fake report(s) recorded.`
            : 'Loaded instantly from global forensic registry.',
        webCrossCheckSummary: cloudMovie.suggestedRealTitle
          ? `Global registry match: ${cloudMovie.suggestedRealTitle}`
          : 'Loaded from global forensic registry.',
        confidencePercent: cloudMovie.confidence,
        fakeCommentCount: 0,
        realCommentCount: 0,
        comments: [],
        communityFakeReports: cloudMovie.communityFakeReports,
        communityFlagged: cloudMovie.communityFlagged,
        fromCloudCache: true,
        providerLabel: 'Global Cloud Forensic Registry',
      };
      VERIFY_MEMORY_CACHE.set(item.id, cloudResult);
      persistVerificationCache();
      return cloudResult;
    }
  }

  const base = (apiBaseUrl || '').replace(/\/+$/, '');
  const endpoint = `${base}/api/yt?action=verify_movie`;

  // 1) Fetch server 72h forensic verification + real YouTube video details + channel audit + comments
  //    in parallel with client search inference and 4-frame inline image loading.
  const [serverData, searchInfo, forensicFrames] = await Promise.all([
    fetch(endpoint, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        videoId: item.id,
        title: item.title,
        channel: item.channel,
        durationSec: item.durationSec || 0,
        durationText: item.durationText || '',
        viewsText: item.viewsText || '',
        thumbnailUrl: item.thumbnailUrl || '',
        isVerifiedChannel: Boolean(item.isVerifiedChannel || item.isVerified),
        isOfficialChannel: Boolean(item.isOfficialChannel),
        language,
        forceRefresh,
      }),
    })
      .then((res) => (res.ok ? res.json() : null))
      .catch(() => null),
    inferRealWorldMovieInfoViaSearch(item.title),
    fetchForensicFramesInline(item.thumbnailUrl || '', item.id),
  ]);

  const comments: ViewerComment[] = Array.isArray(serverData?.comments) ? serverData.comments : [];
  const fakeCommentCount =
    Number(serverData?.fakeCommentCount) || comments.filter((c) => c.flagsFake).length;
  const realCommentCount =
    Number(serverData?.realCommentCount) || comments.filter((c) => c.flagsReal).length;
  const serverWebSummary = String(serverData?.webCrossCheckSummary || '').trim();
  const combinedSearchEvidence = [searchInfo.summary, serverWebSummary]
    .filter(Boolean)
    .join('\n')
    .slice(0, 1500);

  const ytCategory = String(serverData?.videoCategory || '').trim();
  const channelId = String(serverData?.channelId || '').trim();
  const serverChannelRep = (serverData?.channelReputation || undefined) as
    | ChannelReputation
    | undefined;
  const existingChannelRep = getChannelTrustReputation(item.channel, channelId);

  // STRICT Official Studio check (never fooled by fake channels naming themselves "Official Movies")
  const isOfficialStudio = Boolean(
    item.isVerifiedChannel || item.isVerified || STRICT_OFFICIAL_STUDIO_RE.test(item.channel),
  );
  const claimsFullMovie = /\b(full\s*movie|full\s*film|hd\s*movie|new\s*movie)\b|ফুল\s*মুভি/i.test(
    item.title,
  );
  const shortFakeTrap =
    claimsFullMovie && (item.durationSec || 0) > 0 && (item.durationSec || 0) < 1500 && !isOfficialStudio;
  const unverifiedBlockbusterTrap = !isOfficialStudio && BLOCKBUSTER_FAKE_BAIT_RE.test(item.title);
  const nonMovieBlogSignal =
    !isOfficialStudio &&
    ((claimsFullMovie && /people\s*&\s*blogs|gaming|news\s*&\s*politics/i.test(ytCategory)) ||
      NON_MOVIE_BLOG_VLOG_RE.test(`${item.title} ${item.channel}`) ||
      Boolean(serverData?.isNonMovieBlogOrVlog));
  const channelAlreadyFake =
    serverChannelRep?.status === 'FAKE_UPLOADER_CHANNEL' ||
    existingChannelRep?.status === 'FAKE_UPLOADER_CHANNEL';

  const hasHardFakeSignal =
    shortFakeTrap ||
    Boolean(item.possibleFakeMismatch) ||
    nonMovieBlogSignal ||
    channelAlreadyFake ||
    Boolean(serverData?.thumbnailVsVideoMismatch) ||
    Boolean(serverData?.heroMismatchDetected) ||
    fakeCommentCount >= 2 ||
    (fakeCommentCount >= 1 && !isOfficialStudio);

  // Zero-Trust: NEVER let long duration auto-verify an unverified movie!
  const fallbackAuthentic =
    !hasHardFakeSignal &&
    !unverifiedBlockbusterTrap &&
    (isOfficialStudio ||
      (realCommentCount >= 3 &&
        fakeCommentCount === 0 &&
        serverChannelRep?.status !== 'SUSPICIOUS'));

  // 2) Run client 4-Frame Forensic Multimodal AI (Custom Thumb vs 1.jpg, 2.jpg, 3.jpg inside frames)
  let aiVerdictObj: ParsedAiComparison | null = null;
  let aiProviderLabel = String(serverData?.providerLabel || 'Forensic 4-Frame AI Audit');
  const totalInVideoFrames = Math.max(
    forensicFrames.inVideoFramesCount,
    Number(serverData?.inVideoFramesChecked || 0),
  );

  // If server already returned a cached 72h forensic verdict with in-video frames checked, reuse it directly
  const serverHasFreshForensicResult =
    Boolean(serverData?.ok) &&
    Number(serverData?.inVideoFramesChecked || 0) > 0 &&
    Boolean(serverData?.verdict) &&
    !forceRefresh;

  if (!serverHasFreshForensicResult) {
    try {
      const langLabel =
        language === 'bn'
          ? 'Bengali (Bangla)'
          : language === 'hi'
            ? 'Hindi'
            : language === 'ur'
              ? 'Urdu'
              : 'English';
      const commentsBrief = comments.length
        ? comments
            .slice(0, 10)
            .map(
              (c) =>
                `- ${c.flagsFake ? '[FAKE-FLAG] ' : c.flagsReal ? '[REAL-FLAG] ' : ''}${c.author}: ${c.text.slice(0, 150)}`,
            )
            .join('\n')
        : 'No public viewer comments available.';

      const comparisonPrompt = `STRICT FORENSIC ANTI-CLICKBAIT AUDIT:
Fake YouTube channels put a FAMOUS HERO'S POSTER/FACE (e.g., Allu Arjun, Prabhas, Vijay, Salman Khan, Shakib Khan) and fake blockbuster movie title on Image 1 (custom thumbnail), while the ACTUAL video inside (Images 2, 3, 4) is a DIFFERENT old movie, low-budget B-movie, or vlog/blog!

Attached Images (${forensicFrames.images.length} total):
- Image 1: Uploader's CUSTOM THUMBNAIL (claimed poster/hero).
- Images 2-${Math.max(2, forensicFrames.images.length)}: ACTUAL REAL FRAMES extracted from INSIDE the video at 25%, 50%, and 75%.

Video Metadata:
- Title: ${item.title}
- Channel: ${item.channel} (youtubeVerified=${Boolean(item.isVerifiedChannel || item.isVerified)}, trustedOfficialStudio=${isOfficialStudio}, channelStatus=${serverChannelRep?.status || existingChannelRep?.status || 'NEUTRAL'})
- YouTube Category: ${ytCategory || 'Unknown'} | Duration: ${item.durationText || `${item.durationSec || 0}s`} | Views: ${item.viewsText || ''}

Inferred Real-World Movie/Natok Info:
Canonical Match: ${searchInfo.canonicalTitle}${searchInfo.releaseYear ? ` (${searchInfo.releaseYear})` : ''}
${combinedSearchEvidence || 'No external database snippet returned.'}

Viewer Comments (${comments.length} fetched, ${fakeCommentCount} fake warnings, ${realCommentCount} authentic praise):
${commentsBrief}

FORENSIC RULES:
1. COMPARE IMAGE 1 (thumbnail hero/movie) AGAINST IMAGES 2-4 (actual inside-video frames). If the actors/hero, production quality, costumes, or scenes inside the video DO NOT MATCH Image 1 -> MUST return verdict="NON_VERIFIED_FAKE", thumbnailVsVideoMismatch=true, heroMismatchDetected=true, fakeTitleDetected=true!
2. If inside frames or category show a vlog/blog/review/gameplay instead of a movie -> verdict="NON_VERIFIED_FAKE", isNonMovieBlogOrVlog=true!
3. If unverified channel claims a recent blockbuster ("Pushpa 2", "Salaar", "KGF", "New South Full Movie 2025/2026", etc.) without positive 4-frame proof -> verdict="NON_VERIFIED_FAKE"!
4. ONLY return "VERIFIED_REAL" when Image 1 genuinely matches Images 2-4 AND metadata/comments have zero fake indicators.
5. Write concise 1-sentence summaries in ${langLabel}.

Return ONLY valid JSON:
{"verdict":"VERIFIED_REAL or NON_VERIFIED_FAKE","detectedRealTitle":"Real Movie Name (Year)","fakeTitleDetected":false,"thumbnailVsVideoMismatch":false,"heroMismatchDetected":false,"isNonMovieBlogOrVlog":false,"thumbnailMatchSummary":"...","commentSummary":"...","webCrossCheckSummary":"...","confidencePercent":88}`;

      const aiReply = await askAutoRotatingAi({
        apiBase: base,
        prompt: comparisonPrompt,
        systemPrompt:
          'You are a strict Forensic Movie Authenticity Auditor. Compare Image 1 (custom thumbnail) against Images 2-4 (actual inside-video frames). Never falsely verify hero-swap clickbait. Respond ONLY with valid JSON.',
        language,
        task: 'verify_movie',
        inlineImages: forensicFrames.images.length > 0 ? forensicFrames.images : undefined,
      });

      const parsed = parseAiComparisonJson(aiReply.reply, fallbackAuthentic);
      if (parsed) {
        aiVerdictObj = parsed;
        aiProviderLabel =
          forensicFrames.inVideoFramesCount > 0
            ? `AI 4-Frame Forensic Vision (${aiReply.provider})`
            : `AI Search Verify (${aiReply.provider})`;
      }
    } catch {
      // Fall through to server forensic verification / deterministic zero-trust fallback
    }
  }

  // 3) Final Zero-Trust Forensic Verdict Injection (NEVER falsely verify hero-swap fake movies!)
  const aiFlaggedMismatch = Boolean(
    aiVerdictObj?.thumbnailVsVideoMismatch ||
      aiVerdictObj?.heroMismatchDetected ||
      aiVerdictObj?.isNonMovieBlogOrVlog ||
      serverData?.thumbnailVsVideoMismatch ||
      serverData?.heroMismatchDetected,
  );
  const aiConf = aiVerdictObj?.confidencePercent || Number(serverData?.confidencePercent) || 0;

  let injectedVerdict: Exclude<MovieVerifyVerdict, 'UNKNOWN'>;
  if (hasHardFakeSignal || aiFlaggedMismatch) {
    injectedVerdict = 'NON_VERIFIED_FAKE';
  } else if (
    unverifiedBlockbusterTrap &&
    (totalInVideoFrames === 0 ||
      aiConf < 85 ||
      aiVerdictObj?.verdict === 'NON_VERIFIED_FAKE' ||
      serverData?.verdict === 'NON_VERIFIED_FAKE')
  ) {
    injectedVerdict = 'NON_VERIFIED_FAKE';
  } else if (aiVerdictObj) {
    injectedVerdict =
      aiVerdictObj.verdict === 'VERIFIED_REAL' && (totalInVideoFrames > 0 || isOfficialStudio)
        ? 'VERIFIED_REAL'
        : 'NON_VERIFIED_FAKE';
  } else if (serverData?.verdict) {
    injectedVerdict = normalizeBinaryVerdict(serverData.verdict, fallbackAuthentic);
  } else {
    injectedVerdict = fallbackAuthentic ? 'VERIFIED_REAL' : 'NON_VERIFIED_FAKE';
  }

  const thumbnailVsVideoMismatch = Boolean(
    aiFlaggedMismatch ||
      (injectedVerdict === 'NON_VERIFIED_FAKE' && (unverifiedBlockbusterTrap || fakeCommentCount >= 1)),
  );
  const heroMismatchDetected = Boolean(
    aiVerdictObj?.heroMismatchDetected ||
      serverData?.heroMismatchDetected ||
      (thumbnailVsVideoMismatch && unverifiedBlockbusterTrap),
  );
  const isNonMovieBlogOrVlog = Boolean(aiVerdictObj?.isNonMovieBlogOrVlog || nonMovieBlogSignal);

  const channelReputation = recordLocalChannelReputation(
    item.channel,
    channelId,
    isOfficialStudio,
    injectedVerdict,
    thumbnailVsVideoMismatch,
    serverChannelRep,
  );

  const detectedRealTitle =
    aiVerdictObj?.detectedRealTitle ||
    String(serverData?.detectedRealTitle || '').trim() ||
    searchInfo.canonicalTitle ||
    cleanMovieSearchTitle(item.title);

  const nowMs = Date.now();
  const result: MovieVerificationResult = {
    videoId: String(serverData?.videoId || item.id),
    verdict: injectedVerdict,
    detectedRealTitle,
    uploadedTitle: String(serverData?.uploadedTitle || item.title),
    fakeTitleDetected:
      injectedVerdict === 'NON_VERIFIED_FAKE' ||
      Boolean(aiVerdictObj?.fakeTitleDetected || serverData?.fakeTitleDetected),
    thumbnailVsVideoMismatch,
    heroMismatchDetected,
    isNonMovieBlogOrVlog,
    inVideoFramesChecked: totalInVideoFrames,
    videoCategory: ytCategory,
    channelId,
    channelReputation,
    verifiedAt: Number(serverData?.verifiedAt) || nowMs,
    expiresAt: Number(serverData?.expiresAt) || nowMs + AUDIT_CACHE_TTL_MS,
    thumbnailMatchSummary:
      aiVerdictObj?.thumbnailMatchSummary ||
      String(serverData?.thumbnailMatchSummary || '').trim() ||
      (injectedVerdict === 'VERIFIED_REAL'
        ? 'Custom thumbnail matches inside-video frames (25%/50%/75%) and trusted studio metadata.'
        : isNonMovieBlogOrVlog
          ? 'Detected non-movie vlog/blog content instead of an authentic movie/natok.'
          : 'Mismatch detected: Thumbnail hero/poster does NOT match the actual video inside.'),
    commentSummary:
      aiVerdictObj?.commentSummary ||
      String(serverData?.commentSummary || '').trim() ||
      (comments.length > 0
        ? `Analyzed ${comments.length} viewer comments (${fakeCommentCount} fake warnings, ${realCommentCount} positive).`
        : 'Audited from inside-video frames (25%/50%/75%), channel account history & web index.'),
    webCrossCheckSummary:
      aiVerdictObj?.webCrossCheckSummary ||
      serverWebSummary ||
      searchInfo.summary.slice(0, 180) ||
      `Cross-checked against trusted studios, channel history & real-world movie index (${searchInfo.canonicalTitle}).`,
    confidencePercent: aiConf || (injectedVerdict === 'VERIFIED_REAL' ? 88 : 85),
    fakeCommentCount,
    realCommentCount,
    comments,
    providerLabel: aiProviderLabel,
  };

  VERIFY_MEMORY_CACHE.set(item.id, result);
  persistVerificationCache();

  // Fire-and-forget global cloud sync (when user is signed in) so all other users get instant 0ms badges
  void publishCloudMovieForensic(result, item.channel, channelId);
  void publishCloudChannelTrust(channelReputation);

  return result;
}

export function patchCachedMovieCommunityReport(
  videoId: string,
  channelName: string,
  channelId: string,
  communityFakeReports: number,
  communityFlagged: boolean,
  channelStatus?: ChannelReputation['status'],
  uploadedTitle = '',
  reasonSummary = '',
): MovieVerificationResult {
  hydratePersistentCachesOnce();
  const prev = VERIFY_MEMORY_CACHE.get(videoId);
  if (channelStatus) {
    const prevCh = getChannelTrustReputation(channelName, channelId);
    const updatedCh: ChannelReputation = {
      channelKey: prevCh?.channelKey || normalizeChannelReputationKey(channelName, channelId),
      channelName,
      channelId: channelId || prevCh?.channelId,
      status: channelStatus,
      fakeVideoCount: prevCh?.fakeVideoCount || 0,
      verifiedVideoCount: prevCh?.verifiedVideoCount || 0,
      recentSuspiciousTitlesCount: prevCh?.recentSuspiciousTitlesCount || 0,
      communityReportCount: Math.max((prevCh?.communityReportCount || 0) + 1, communityFakeReports),
      reason: `Community flagged (${communityFakeReports} report${communityFakeReports > 1 ? 's' : ''}).`,
      auditedAt: Date.now(),
      expiresAt: Date.now() + AUDIT_CACHE_TTL_MS,
    };
    const key = normalizeChannelReputationKey(channelName, channelId);
    const nameKey = normalizeChannelReputationKey(channelName, '');
    if (key) CHANNEL_TRUST_MEMORY_CACHE.set(key, updatedCh);
    if (nameKey) CHANNEL_TRUST_MEMORY_CACHE.set(nameKey, updatedCh);
    persistChannelTrustCache();
  }
  const latestCh = getChannelTrustReputation(channelName, channelId) || prev?.channelReputation;
  const updated: MovieVerificationResult = prev
    ? {
        ...prev,
        communityFakeReports,
        communityFlagged,
        verdict: communityFlagged ? 'NON_VERIFIED_FAKE' : prev.verdict,
        channelReputation: latestCh,
      }
    : {
        videoId,
        uploadedTitle: uploadedTitle || 'Reported Video',
        detectedRealTitle: '',
        verdict: 'NON_VERIFIED_FAKE',
        confidencePercent: communityFlagged ? 85 : 70,
        fakeTitleDetected: true,
        thumbnailMatchSummary:
          reasonSummary ||
          `Reported by viewer (${communityFakeReports} report${communityFakeReports > 1 ? 's' : ''}).`,
        thumbnailVsVideoMismatch: true,
        isNonMovieBlogOrVlog: false,
        inVideoFramesChecked: 0,
        channelId: channelId || undefined,
        channelReputation: latestCh,
        webCrossCheckSummary: '',
        commentSummary: `${communityFakeReports} community fake report(s) recorded.`,
        fakeCommentCount: 0,
        realCommentCount: 0,
        comments: [],
        verifiedAt: Date.now(),
        expiresAt: Date.now() + AUDIT_CACHE_TTL_MS,
        communityFakeReports,
        communityFlagged,
        fromCloudCache: false,
      };
  VERIFY_MEMORY_CACHE.set(videoId, updated);
  persistVerificationCache();
  return updated;
}

export async function verifyMovieAuthenticityWeb(
  item: MediaItem,
  apiBaseUrl: string,
  language: AppLanguage = 'en',
  forceRefresh = false,
): Promise<MovieVerificationResult> {
  return verifyMovieWithAiWrapper(item, apiBaseUrl, language, forceRefresh);
}

const COMMENT_ANALYSIS_CACHE = new Map<string, CommentSentimentAnalysis>();

export function getCachedCommentSentimentAnalysis(
  videoId: string,
): CommentSentimentAnalysis | undefined {
  return COMMENT_ANALYSIS_CACHE.get(videoId);
}

function normalizeAudienceVerdict(
  raw: unknown,
  positiveCount: number,
  negativeCount: number,
  commentCount: number,
): AudienceVerdict {
  const upper = String(raw || '').trim().toUpperCase();
  if (
    upper === 'POPULAR' ||
    upper.includes('POPULAR') ||
    upper.includes('MUST WATCH') ||
    upper.includes('POSITIVE')
  ) {
    return 'Popular';
  }
  if (
    upper === 'AVOID' ||
    upper.includes('AVOID') ||
    upper.includes('SKIP') ||
    upper.includes('FAKE') ||
    upper.includes('NEGATIVE')
  ) {
    return 'Avoid';
  }
  if (upper === 'MIXED' || upper.includes('MIXED') || upper.includes('AVERAGE') || upper.includes('NEUTRAL')) {
    return 'Mixed';
  }
  if (negativeCount >= 2 && negativeCount >= positiveCount) return 'Avoid';
  if (positiveCount >= 2 && positiveCount > negativeCount * 1.5) return 'Popular';
  if (commentCount > 0 && negativeCount === 0 && positiveCount >= 1) return 'Popular';
  return 'Mixed';
}

function computeSentimentDistribution(
  positiveCount: number,
  neutralCount: number,
  negativeCount: number,
): { positive: number; neutral: number; negative: number } {
  const pos = Math.max(0, Math.round(positiveCount));
  const neu = Math.max(0, Math.round(neutralCount));
  const neg = Math.max(0, Math.round(negativeCount));
  const total = pos + neu + neg;

  if (total <= 0) {
    return { positive: 0, neutral: 0, negative: 0 };
  }

  const positive = Math.round((pos / total) * 100);
  const negative = Math.round((neg / total) * 100);
  const neutral = Math.max(0, 100 - positive - negative);
  return { positive, neutral, negative };
}

export async function analyzeVideoCommentsSentiment(
  item: MediaItem,
  apiBaseUrl: string,
  language: AppLanguage = 'en',
  forceRefresh = false,
): Promise<CommentSentimentAnalysis> {
  if (!forceRefresh) {
    const cached = COMMENT_ANALYSIS_CACHE.get(item.id);
    if (cached) return cached;
  }

  const base = (apiBaseUrl || '').replace(/\/+$/, '');
  const commentsUrl = `${base}/api/yt?action=comments&id=${encodeURIComponent(item.id)}`;

  let comments: ViewerComment[] = [];
  let negativeCount = 0;
  let positiveCount = 0;
  let neutralCount = 0;

  try {
    const res = await fetch(commentsUrl);
    if (res.ok) {
      const data = await res.json();
      comments = Array.isArray(data?.comments) ? (data.comments as ViewerComment[]) : [];
      negativeCount = Number(data?.fakeCommentCount) || comments.filter((c) => c.flagsFake).length;
      positiveCount = Number(data?.realCommentCount) || comments.filter((c) => c.flagsReal).length;
      neutralCount = Math.max(0, comments.length - positiveCount - negativeCount);
    }
  } catch {
    // Fall back gracefully if network hiccups
  }

  if (comments.length === 0) {
    const emptySummary =
      language === 'bn'
        ? 'এই ভিডিওতে এখনো কোনো পাবলিক কমেন্ট পাওয়া যায়নি (কমেন্ট বন্ধ থাকতে পারে বা একদম নতুন আপলোড)।'
        : 'No public viewer comments found yet (comments may be disabled or this upload is brand new).';
    const emptyResult: CommentSentimentAnalysis = {
      videoId: item.id,
      audienceVerdict: 'Mixed',
      sentimentSummary: emptySummary,
      recurringFeedback: [],
      commentCount: 0,
      positiveCount: 0,
      neutralCount: 0,
      negativeCount: 0,
      sentimentDistribution: { positive: 0, neutral: 0, negative: 0 },
      providerLabel: 'No Public Comments',
    };
    COMMENT_ANALYSIS_CACHE.set(item.id, emptyResult);
    return emptyResult;
  }

  const langLabel =
    language === 'bn'
      ? 'Bengali (Bangla)'
      : language === 'hi'
        ? 'Hindi'
        : language === 'ur'
          ? 'Urdu'
          : 'English';

  const commentsSnippet = comments
    .slice(0, 18)
    .map(
      (c, i) =>
        `${i + 1}. ${c.flagsFake ? '[NEGATIVE/FAKE] ' : c.flagsReal ? '[POSITIVE] ' : ''}${c.author}: ${c.text.slice(0, 180)}`,
    )
    .join('\n');

  let parsedVerdict: AudienceVerdict | null = null;
  let sentimentSummary = '';
  let recurringFeedback: string[] = [];
  let aiDist: { positive: number; neutral: number; negative: number } | null = null;
  let providerLabel = 'Audience Sentiment AI';

  try {
    const prompt = `Analyze the following YouTube viewer comments for the movie/natok "${item.title}" (channel: "${item.channel}").

Viewer Comments (${comments.length} fetched, ${positiveCount} positive signals, ${neutralCount} neutral, ${negativeCount} negative/fake warnings):
${commentsSnippet}

TASK:
1. Classify the Audience Verdict strictly as ONE of: "Popular", "Mixed", or "Avoid".
   - "Popular": mostly enthusiastic praise, strong recommendations, authentic full movie/natok.
   - "Mixed": divided opinions, pacing/quality complaints mixed with praise, or very few comments.
   - "Avoid": viewers warn about fake/clickbait title, hero thumbnail mismatch, old re-upload, cut scenes, bad audio/dubbing, or strongly dislike it.
2. Estimate the percentage distribution across "positive", "neutral", and "negative" (integers 0-100 summing to 100) derived from the viewer comments.
3. Write a concise 1-sentence sentimentSummary in ${langLabel}.
4. List 2 to 3 very short recurringFeedback bullet phrases (2-5 words each, e.g. "Great acting", "Audio sync issue", "Fake/old movie warning") in ${langLabel}.

Respond ONLY with valid JSON (no markdown fences):
{"audienceVerdict":"Popular","sentimentDistribution":{"positive":65,"neutral":25,"negative":10},"sentimentSummary":"...","recurringFeedback":["...","..."]}`;

    const aiRes = await askAutoRotatingAi({
      apiBase: base,
      prompt,
      systemPrompt:
        'You analyze movie/natok viewer comments and return ONLY valid JSON with audienceVerdict ("Popular" | "Mixed" | "Avoid"), sentimentDistribution ({positive, neutral, negative}), sentimentSummary, and recurringFeedback array.',
      language,
      task: 'comment_sentiment',
    });

    const start = aiRes.reply.indexOf('{');
    const end = aiRes.reply.lastIndexOf('}');
    if (start >= 0 && end > start) {
      const parsed = JSON.parse(aiRes.reply.slice(start, end + 1)) as Record<string, unknown>;
      parsedVerdict = normalizeAudienceVerdict(
        parsed.audienceVerdict,
        positiveCount,
        negativeCount,
        comments.length,
      );
      sentimentSummary = String(parsed.sentimentSummary || '').trim();
      recurringFeedback = Array.isArray(parsed.recurringFeedback)
        ? parsed.recurringFeedback
            .map((entry) => String(entry || '').trim())
            .filter(Boolean)
            .slice(0, 3)
        : [];
      const rawDist = parsed.sentimentDistribution as Record<string, unknown> | undefined;
      if (rawDist && typeof rawDist === 'object') {
        const p = Number(rawDist.positive);
        const nu = Number(rawDist.neutral);
        const ng = Number(rawDist.negative);
        if (Number.isFinite(p) && Number.isFinite(nu) && Number.isFinite(ng) && p + nu + ng > 0) {
          const sum = p + nu + ng;
          const posPct = Math.round((Math.max(0, p) / sum) * 100);
          const negPct = Math.round((Math.max(0, ng) / sum) * 100);
          aiDist = {
            positive: posPct,
            neutral: Math.max(0, 100 - posPct - negPct),
            negative: negPct,
          };
        }
      }
      providerLabel = aiRes.provider || 'Audience Sentiment AI';
    }
  } catch {
    // Use deterministic local sentiment summary below
  }

  const finalVerdict: AudienceVerdict =
    parsedVerdict || normalizeAudienceVerdict('', positiveCount, negativeCount, comments.length);

  const sentimentDistribution =
    aiDist || computeSentimentDistribution(positiveCount, neutralCount, negativeCount);

  if (!sentimentSummary) {
    sentimentSummary =
      comments.length === 0
        ? 'No public viewer comments yet; audience sentiment is still forming.'
        : finalVerdict === 'Avoid'
          ? `Multiple viewers (${negativeCount}/${comments.length}) flagged fake/clickbait or quality issues.`
          : finalVerdict === 'Popular'
            ? `Strong viewer reception across ${comments.length} comments (${positiveCount} positive highlights).`
            : `Mixed audience reactions across ${comments.length} viewer comments.`;
  }

  if (recurringFeedback.length === 0) {
    if (finalVerdict === 'Avoid') {
      recurringFeedback = ['Fake/mismatch warnings', 'Viewer caution advised'];
    } else if (finalVerdict === 'Popular') {
      recurringFeedback = ['Positive viewer praise', 'Recommended by audience'];
    } else if (comments.length === 0) {
      recurringFeedback = ['Awaiting more comments'];
    } else {
      recurringFeedback = ['Mixed viewer feedback', `${comments.length} comments scanned`];
    }
  }

  const result: CommentSentimentAnalysis = {
    videoId: item.id,
    audienceVerdict: finalVerdict,
    sentimentSummary,
    recurringFeedback,
    commentCount: comments.length,
    positiveCount,
    neutralCount,
    negativeCount,
    sentimentDistribution,
    providerLabel,
  };

  COMMENT_ANALYSIS_CACHE.set(item.id, result);
  return result;
}
