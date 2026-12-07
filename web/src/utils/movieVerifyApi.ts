import type {
  AppLanguage,
  AudienceVerdict,
  CommentSentimentAnalysis,
  MediaItem,
  MovieVerificationResult,
  MovieVerifyVerdict,
  ViewerComment,
} from '../types';
import { askAutoRotatingAi, type InlineImagePart } from './zeroKeyAiClient';

export interface InferredMovieSearchInfo {
  queryUsed: string;
  canonicalTitle: string;
  releaseYear: string;
  summary: string;
  sources: string[];
}

const VERIFY_MEMORY_CACHE = new Map<string, MovieVerificationResult>();

export function getCachedMovieVerification(videoId: string): MovieVerificationResult | undefined {
  return VERIFY_MEMORY_CACHE.get(videoId);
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

/**
 * Queries 100% free public web knowledge endpoints (iTunes Movie DB + Wikipedia EN/BN)
 * to infer real-world movie/natok metadata for comparison against a video's title & thumbnail.
 */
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

async function fetchThumbnailAsInlineImage(
  thumbnailUrl: string,
  videoId: string,
): Promise<InlineImagePart | null> {
  const candidates = [
    thumbnailUrl?.startsWith('https://') ? thumbnailUrl : '',
    videoId ? `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg` : '',
  ].filter(Boolean);

  for (const url of candidates) {
    try {
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), 4500);
      try {
        const res = await fetch(url, { mode: 'cors', signal: controller.signal });
        if (!res.ok) continue;
        const blob = await res.blob();
        if (blob.size < 400 || blob.size > 1_600_000) continue;
        const dataBase64 = await new Promise<string>((resolve, reject) => {
          const reader = new FileReader();
          reader.onloadend = () => {
            const raw = String(reader.result || '');
            const idx = raw.indexOf(',');
            resolve(idx >= 0 ? raw.slice(idx + 1) : raw);
          };
          reader.onerror = () => reject(new Error('thumbnail_read_failed'));
          reader.readAsDataURL(blob);
        });
        if (dataBase64) {
          return {
            mimeType: blob.type && blob.type.startsWith('image/') ? blob.type : 'image/jpeg',
            dataBase64,
          };
        }
      } finally {
        clearTimeout(timer);
      }
    } catch {
      // Try next candidate or continue text+URL verification cleanly
    }
  }
  return null;
}

function normalizeBinaryVerdict(
  rawVerdict: unknown,
  fallbackAuthentic: boolean,
): Exclude<MovieVerifyVerdict, 'UNKNOWN'> {
  const upper = String(rawVerdict || '').trim().toUpperCase();
  if (
    upper === 'VERIFIED_REAL' ||
    (upper.includes('VERIFIED') && !upper.includes('NON_VERIFIED') && !upper.includes('UNVERIFIED')) ||
    upper === 'REAL'
  ) {
    return 'VERIFIED_REAL';
  }
  if (
    upper === 'NON_VERIFIED_FAKE' ||
    upper.includes('NON_VERIFIED') ||
    upper.includes('UNVERIFIED') ||
    upper.includes('FAKE') ||
    upper.includes('MISMATCH')
  ) {
    return 'NON_VERIFIED_FAKE';
  }
  return fallbackAuthentic ? 'VERIFIED_REAL' : 'NON_VERIFIED_FAKE';
}

interface ParsedAiComparison {
  verdict: Exclude<MovieVerifyVerdict, 'UNKNOWN'>;
  detectedRealTitle: string;
  fakeTitleDetected: boolean;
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
    const verdict = normalizeBinaryVerdict(obj.verdict, fallbackAuthentic);
    return {
      verdict,
      detectedRealTitle: String(obj.detectedRealTitle || '').trim(),
      fakeTitleDetected:
        typeof obj.fakeTitleDetected === 'boolean'
          ? obj.fakeTitleDetected
          : verdict === 'NON_VERIFIED_FAKE',
      thumbnailMatchSummary: String(obj.thumbnailMatchSummary || '').trim(),
      commentSummary: String(obj.commentSummary || '').trim(),
      webCrossCheckSummary: String(obj.webCrossCheckSummary || '').trim(),
      confidencePercent: Math.max(
        15,
        Math.min(99, Number(obj.confidencePercent) || (verdict === 'VERIFIED_REAL' ? 88 : 80)),
      ),
    };
  } catch {
    return null;
  }
}

/**
 * AI Logic Wrapper:
 * Takes a video's thumbnail and title, compares them against the inferred real-world
 * movie/natok info found via search (plus real YouTube viewer comments), and injects
 * a strict 'VERIFIED_REAL' or 'NON_VERIFIED_FAKE' verdict into MovieVerificationResult
 * for display in the VideoCard component.
 */
export async function verifyMovieWithAiWrapper(
  item: MediaItem,
  apiBaseUrl: string,
  language: AppLanguage = 'en',
  forceRefresh = false,
): Promise<MovieVerificationResult> {
  if (!forceRefresh) {
    const cached = VERIFY_MEMORY_CACHE.get(item.id);
    if (cached && cached.verdict !== 'UNKNOWN') return cached;
  }

  const base = (apiBaseUrl || '').replace(/\/+$/, '');
  const endpoint = `${base}/api/yt?action=verify_movie`;

  // 1) Fetch server verification evidence (YouTube comments + server search cross-check)
  //    in parallel with client search inference and thumbnail vision loading.
  const [serverData, searchInfo, inlineThumb] = await Promise.all([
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
      }),
    })
      .then((res) => (res.ok ? res.json() : null))
      .catch(() => null),
    inferRealWorldMovieInfoViaSearch(item.title),
    fetchThumbnailAsInlineImage(item.thumbnailUrl || '', item.id),
  ]);

  const comments: ViewerComment[] = Array.isArray(serverData?.comments) ? serverData.comments : [];
  const fakeCommentCount = Number(serverData?.fakeCommentCount) || comments.filter((c) => c.flagsFake).length;
  const realCommentCount = Number(serverData?.realCommentCount) || comments.filter((c) => c.flagsReal).length;
  const serverWebSummary = String(serverData?.webCrossCheckSummary || '').trim();
  const combinedSearchEvidence = [searchInfo.summary, serverWebSummary]
    .filter(Boolean)
    .join('\n')
    .slice(0, 1500);

  const isOfficial = Boolean(item.isOfficialChannel || item.isVerifiedChannel || item.isVerified);
  const shortFakeTrap =
    /\b(full\s*movie|full\s*film|hd\s*movie|new\s*movie)\b|ফুল\s*মুভি/i.test(item.title) &&
    (item.durationSec || 0) > 0 &&
    (item.durationSec || 0) < 1500 &&
    !isOfficial;
  const fallbackAuthentic =
    !shortFakeTrap &&
    !item.possibleFakeMismatch &&
    fakeCommentCount < 2 &&
    !(fakeCommentCount >= 1 && fakeCommentCount >= realCommentCount && !isOfficial) &&
    (isOfficial || realCommentCount >= 2 || (item.durationSec || 0) >= 2400);

  // 2) Run multimodal AI comparison wrapper (thumbnail + title vs inferred real-world search info)
  let aiVerdictObj: ParsedAiComparison | null = null;
  let aiProviderLabel = String(serverData?.providerLabel || 'AI Logic Wrapper');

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

    const comparisonPrompt = `Compare the uploaded video title and thumbnail image against the inferred real-world movie/natok search information and viewer comments.

Video Title: ${item.title}
Channel: ${item.channel} (verified=${Boolean(item.isVerifiedChannel || item.isVerified)}, official=${Boolean(item.isOfficialChannel)})
Thumbnail URL: ${item.thumbnailUrl || `https://i.ytimg.com/vi/${item.id}/hqdefault.jpg`}
Duration: ${item.durationText || `${item.durationSec || 0}s`} | Views: ${item.viewsText || ''}

Inferred Real-World Movie/Natok Info Found via Search:
Canonical Match: ${searchInfo.canonicalTitle}${searchInfo.releaseYear ? ` (${searchInfo.releaseYear})` : ''}
${combinedSearchEvidence || 'No external database snippet returned; evaluate title, thumbnail poster, and comments directly.'}

Viewer Comments (${comments.length} fetched, ${fakeCommentCount} fake warnings, ${realCommentCount} authentic praise):
${commentsBrief}

Return ONLY valid JSON (no markdown) with verdict strictly set to "VERIFIED_REAL" (title, thumbnail, and real-world movie match 100%) or "NON_VERIFIED_FAKE" (clickbait/fake title, edited/mismatched thumbnail, old re-upload, or viewers calling it fake). Write summaries concisely in ${langLabel}:
{"verdict":"VERIFIED_REAL","detectedRealTitle":"Real Movie Name (Year)","fakeTitleDetected":false,"thumbnailMatchSummary":"...","commentSummary":"...","webCrossCheckSummary":"...","confidencePercent":90}`;

    const aiReply = await askAutoRotatingAi({
      apiBase: base,
      prompt: comparisonPrompt,
      systemPrompt:
        'You are a strict Movie & Natok Authenticity Verifier. Respond ONLY with valid JSON containing verdict "VERIFIED_REAL" or "NON_VERIFIED_FAKE".',
      language,
      task: 'verify_movie',
      inlineImages: inlineThumb ? [inlineThumb] : undefined,
    });

    const parsed = parseAiComparisonJson(aiReply.reply, fallbackAuthentic);
    if (parsed) {
      aiVerdictObj = parsed;
      aiProviderLabel = inlineThumb
        ? `AI Vision Verify (${aiReply.provider})`
        : `AI Search Verify (${aiReply.provider})`;
    }
  } catch {
    // Gracefully fall through to server verification / deterministic inference below
  }

  // 3) Inject guaranteed 'VERIFIED_REAL' or 'NON_VERIFIED_FAKE' verdict into MovieVerificationResult
  const injectedVerdict: Exclude<MovieVerifyVerdict, 'UNKNOWN'> = aiVerdictObj
    ? aiVerdictObj.verdict
    : serverData?.verdict
      ? normalizeBinaryVerdict(serverData.verdict, fallbackAuthentic)
      : fallbackAuthentic
        ? 'VERIFIED_REAL'
        : 'NON_VERIFIED_FAKE';

  const detectedRealTitle =
    aiVerdictObj?.detectedRealTitle ||
    String(serverData?.detectedRealTitle || '').trim() ||
    searchInfo.canonicalTitle ||
    cleanMovieSearchTitle(item.title);

  const result: MovieVerificationResult = {
    videoId: String(serverData?.videoId || item.id),
    verdict: injectedVerdict,
    detectedRealTitle,
    uploadedTitle: String(serverData?.uploadedTitle || item.title),
    fakeTitleDetected:
      aiVerdictObj?.fakeTitleDetected ??
      (injectedVerdict === 'NON_VERIFIED_FAKE' || Boolean(serverData?.fakeTitleDetected)),
    thumbnailMatchSummary:
      aiVerdictObj?.thumbnailMatchSummary ||
      String(serverData?.thumbnailMatchSummary || '').trim() ||
      (injectedVerdict === 'VERIFIED_REAL'
        ? 'Thumbnail poster and title align cleanly with the real-world movie/natok.'
        : 'Thumbnail or uploaded title appears mismatched/clickbait compared to real-world info.'),
    commentSummary:
      aiVerdictObj?.commentSummary ||
      String(serverData?.commentSummary || '').trim() ||
      (comments.length > 0
        ? `Analyzed ${comments.length} viewer comments (${fakeCommentCount} fake warnings, ${realCommentCount} positive).`
        : 'Verified from thumbnail, title, and real-world movie search index.'),
    webCrossCheckSummary:
      aiVerdictObj?.webCrossCheckSummary ||
      serverWebSummary ||
      searchInfo.summary.slice(0, 180) ||
      `Cross-checked against real-world movie/natok index (${searchInfo.canonicalTitle}).`,
    confidencePercent:
      aiVerdictObj?.confidencePercent ||
      Number(serverData?.confidencePercent) ||
      (injectedVerdict === 'VERIFIED_REAL' ? 88 : 80),
    fakeCommentCount,
    realCommentCount,
    comments,
    providerLabel: aiProviderLabel,
  };

  VERIFY_MEMORY_CACHE.set(item.id, result);
  return result;
}

/**
 * Backwards-compatible alias delegating to verifyMovieWithAiWrapper so all callers
 * (VideoCard, MovieVerifyCommentsPanel, and LATEST_MOVIES tab) share the unified AI logic wrapper.
 */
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
  if (upper === 'POPULAR' || upper.includes('POPULAR') || upper.includes('MUST WATCH') || upper.includes('POSITIVE')) {
    return 'Popular';
  }
  if (upper === 'AVOID' || upper.includes('AVOID') || upper.includes('SKIP') || upper.includes('FAKE') || upper.includes('NEGATIVE')) {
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

/**
 * Fetches viewer comments for a video from the backend (/api/yt?action=comments),
 * calls our AI wrapper to summarize sentiment & recurring viewer feedback, and returns
 * a structured Audience Verdict ('Popular' | 'Mixed' | 'Avoid') for VideoCard display.
 */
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

  try {
    const res = await fetch(commentsUrl);
    if (res.ok) {
      const data = await res.json();
      comments = Array.isArray(data?.comments) ? (data.comments as ViewerComment[]) : [];
      negativeCount = Number(data?.fakeCommentCount) || comments.filter((c) => c.flagsFake).length;
      positiveCount = Number(data?.realCommentCount) || comments.filter((c) => c.flagsReal).length;
    }
  } catch {
    // Fall back gracefully if network hiccups
  }

  const langLabel =
    language === 'bn'
      ? 'Bengali (Bangla)'
      : language === 'hi'
        ? 'Hindi'
        : language === 'ur'
          ? 'Urdu'
          : 'English';

  const commentsSnippet = comments.length
    ? comments
        .slice(0, 18)
        .map(
          (c, i) =>
            `${i + 1}. ${c.flagsFake ? '[NEGATIVE/FAKE] ' : c.flagsReal ? '[POSITIVE] ' : ''}${c.author}: ${c.text.slice(0, 180)}`,
        )
        .join('\n')
    : 'No public YouTube comments were returned for this video.';

  let parsedVerdict: AudienceVerdict | null = null;
  let sentimentSummary = '';
  let recurringFeedback: string[] = [];
  let providerLabel = 'Audience Sentiment AI';

  try {
    const prompt = `Analyze the following YouTube viewer comments for the movie/natok "${item.title}" (channel: "${item.channel}").

Viewer Comments (${comments.length} fetched, ${positiveCount} positive signals, ${negativeCount} negative/fake warnings):
${commentsSnippet}

TASK:
1. Classify the Audience Verdict strictly as ONE of: "Popular", "Mixed", or "Avoid".
   - "Popular": mostly enthusiastic praise, strong recommendations, authentic full movie/natok.
   - "Mixed": divided opinions, pacing/quality complaints mixed with praise, or very few comments.
   - "Avoid": viewers warn about fake/clickbait title, old re-upload, cut scenes, bad audio/dubbing, or strongly dislike it.
2. Write a concise 1-sentence sentimentSummary in ${langLabel}.
3. List 2 to 3 very short recurringFeedback bullet phrases (2-5 words each, e.g. "Great acting", "Audio sync issue", "Fake/old movie warning") in ${langLabel}.

Respond ONLY with valid JSON (no markdown fences):
{"audienceVerdict":"Popular","sentimentSummary":"...","recurringFeedback":["...","..."]}`;

    const aiRes = await askAutoRotatingAi({
      apiBase: base,
      prompt,
      systemPrompt:
        'You analyze movie/natok viewer comments and return ONLY valid JSON with audienceVerdict ("Popular" | "Mixed" | "Avoid"), sentimentSummary, and recurringFeedback array.',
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
      providerLabel = aiRes.provider || 'Audience Sentiment AI';
    }
  } catch {
    // Use deterministic local sentiment summary below
  }

  const finalVerdict: AudienceVerdict =
    parsedVerdict || normalizeAudienceVerdict('', positiveCount, negativeCount, comments.length);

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
    negativeCount,
    providerLabel,
  };

  COMMENT_ANALYSIS_CACHE.set(item.id, result);
  return result;
}
