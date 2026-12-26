import { getAI, getGenerativeModel, GoogleAIBackend } from 'firebase/ai';
import { getFirebaseAppInstance } from './firebaseAdmin';
import type { MediaItem } from '../types';
import {
  getCachedShieldVerdict,
  saveShieldVerdict,
  shieldCategoryLabelBn,
  SHIELD_VERDICT_TTL_MS,
  type ShieldBlockCategory,
  type ShieldVerdict,
} from './contentShield';

const SHIELD_AI_MODELS = ['gemini-2.5-flash', 'gemini-2.5-flash-lite'] as const;
const SHIELD_AI_TIMEOUT_MS = 25_000;

export interface ShieldAiFrameInput {
  mimeType: string;
  dataBase64: string;
}

export interface ShieldAiScanParams {
  item: MediaItem;
  earlyCaptionSnippet?: string;
  frames?: ShieldAiFrameInput[];
  thumbnailFrame?: ShieldAiFrameInput | null;
  signal?: AbortSignal;
}

function normalizeCategory(raw: unknown): ShieldBlockCategory {
  const s = String(raw || '').trim().toUpperCase();
  if (s === 'FAKE_THUMBNAIL' || s === 'FAKE' || s === 'DUMMY') return 'FAKE_THUMBNAIL';
  if (s === 'TRAILER' || s === 'TEASER' || s === 'PROMO') return 'TRAILER';
  if (s === 'ROAST' || s === 'ROASTING') return 'ROAST';
  if (s === 'EXPLAIN_RECAP' || s === 'EXPLAIN' || s === 'RECAP' || s === 'REVIEW') return 'EXPLAIN_RECAP';
  if (s === 'CLICKBAIT_HOOK' || s === 'CLICKBAIT' || s === 'VHONGCHONG') return 'CLICKBAIT_HOOK';
  return 'SAFE';
}

function parseVerdictJson(videoId: string, rawText: string): ShieldVerdict | null {
  try {
    const cleaned = rawText
      .replace(/^```json\s*/i, '')
      .replace(/^```\s*/i, '')
      .replace(/\s*```$/i, '')
      .trim();
    const start = cleaned.indexOf('{');
    const end = cleaned.lastIndexOf('}');
    if (start === -1 || end <= start) return null;
    const obj = JSON.parse(cleaned.slice(start, end + 1)) as {
      verdict?: unknown;
      confidence?: unknown;
      reasonBn?: unknown;
    };
    const category = normalizeCategory(obj.verdict);
    const rawConf = Number(obj.confidence);
    const confidence = Number.isFinite(rawConf) ? Math.max(0, Math.min(1, rawConf > 1 ? rawConf / 100 : rawConf)) : 0.7;
    const reasonBn =
      typeof obj.reasonBn === 'string' && obj.reasonBn.trim().length > 0
        ? obj.reasonBn.trim().slice(0, 180)
        : category === 'SAFE'
          ? 'ভিডিওটি নিরাপদ ও আসল মনে হয়েছে।'
          : `${shieldCategoryLabelBn(category)} শনাক্ত হয়েছে।`;
    return {
      videoId,
      category,
      confidence,
      reasonBn,
      source: 'ai',
      detectedAtMs: Date.now(),
      ttlMs: SHIELD_VERDICT_TTL_MS,
    };
  } catch {
    return null;
  }
}

/**
 * Layer-2 multimodal play-time scanner using TRICK A4IF Cloud AI.
 * Inspects title, channel, duration, early caption/transcript, thumbnail, and live playback frames
 * to detect misleading "explain / vhongchong" intros, fake thumbnails, trailers, or roasting clips.
 */
export async function analyzeVideoWithShieldAi(params: ShieldAiScanParams): Promise<ShieldVerdict | null> {
  const videoId = String(params.item?.id || '').trim();
  if (!videoId) return null;

  const cached = getCachedShieldVerdict(videoId);
  if (cached && cached.source === 'ai') {
    return cached;
  }

  if (params.signal?.aborted) return null;

  const durationMin = params.item.durationSec > 0 ? Math.round(params.item.durationSec / 60) : 0;
  const captionSnippet = String(params.earlyCaptionSnippet || '').trim().slice(0, 600);
  const prompt = [
    'Classify this video strictly into one JSON verdict for viewer protection.',
    `Title: ${params.item.title || 'Unknown'}`,
    `Channel: ${params.item.channel || 'Unknown'}`,
    `Duration: ${params.item.durationText || `${durationMin}m`} (${params.item.durationSec || 0}s)`,
    `Verified channel: ${params.item.isVerifiedChannel || params.item.isOfficialChannel ? 'yes' : 'no'}`,
    captionSnippet ? `Early audio/caption (first ~15s): ${captionSnippet}` : 'Early audio/caption: unavailable',
    '',
    'Allowed verdicts:',
    '- "SAFE": Real full video, movie, song, natok, waz, tutorial, or documentary matching its title/thumbnail.',
    '- "FAKE_THUMBNAIL": Fake/dummy upload, wrong movie/video inside, or edited clickbait thumbnail.',
    '- "EXPLAIN_RECAP": Movie/story explained, recap, review, or voice-over narration instead of actual content.',
    '- "CLICKBAIT_HOOK": "Vhongchong" stalling intro (e.g. "wait for it", "coming soon", looping slide, misleading hype hook).',
    '- "TRAILER": Official/fan-made trailer, teaser, promo, glimpse, or first look.',
    '- "ROAST": Roasting, diss, troll, or mockery video.',
    '',
    'Return ONLY raw JSON: {"verdict":"...","confidence":0.0-1.0,"reasonBn":"short 1-sentence reason in natural Bangla"}',
  ].join('\n');

  const inlineParts: Array<{ inlineData: { mimeType: string; data: string } }> = [];
  if (params.thumbnailFrame?.dataBase64) {
    inlineParts.push({
      inlineData: {
        mimeType: params.thumbnailFrame.mimeType || 'image/jpeg',
        data: params.thumbnailFrame.dataBase64,
      },
    });
  }
  if (Array.isArray(params.frames)) {
    for (const f of params.frames.slice(0, 2)) {
      if (f?.dataBase64) {
        inlineParts.push({
          inlineData: {
            mimeType: f.mimeType || 'image/jpeg',
            data: f.dataBase64,
          },
        });
      }
    }
  }

  for (const modelId of SHIELD_AI_MODELS) {
    if (params.signal?.aborted) return null;
    let timeoutId: ReturnType<typeof setTimeout> | null = null;
    let onAbort: (() => void) | null = null;
    try {
      const app = getFirebaseAppInstance();
      const ai = getAI(app, { backend: new GoogleAIBackend() });
      const model = getGenerativeModel(ai, {
        model: modelId,
        generationConfig: {
          temperature: 0.1,
          maxOutputTokens: 512,
          responseMimeType: 'application/json',
        },
        systemInstruction:
          'You are the TRICK A4IF Smart Shield classifier. Analyze title, captions, and frames objectively. Output ONLY valid JSON matching {"verdict": string, "confidence": number, "reasonBn": string}.',
      });

      const input = inlineParts.length > 0 ? [...inlineParts, prompt] : prompt;
      const timeoutPromise = new Promise<never>((_, reject) => {
        timeoutId = setTimeout(() => reject(new Error('shield_ai_timeout')), SHIELD_AI_TIMEOUT_MS);
      });
      const abortPromise = params.signal
        ? new Promise<never>((_, reject) => {
            onAbort = () => reject(new DOMException('Aborted', 'AbortError'));
            params.signal!.addEventListener('abort', onAbort, { once: true });
          })
        : null;

      const result = await Promise.race([
        model.generateContent(input as Parameters<typeof model.generateContent>[0]),
        timeoutPromise,
        ...(abortPromise ? [abortPromise] : []),
      ]);
      const text = String(result?.response?.text?.() || '').trim();
      const verdict = parseVerdictJson(videoId, text);
      if (verdict) {
        saveShieldVerdict(verdict);
        return verdict;
      }
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') {
        return null;
      }
      // failover to next model quietly
    } finally {
      if (timeoutId !== null) clearTimeout(timeoutId);
      if (params.signal && onAbort) params.signal.removeEventListener('abort', onAbort);
    }
  }

  return null;
}

/**
 * Safely captures a compressed JPEG frame from a playing HTMLVideoElement when CORS allows.
 */
export function captureVideoFrameBase64(videoEl: HTMLVideoElement | null): ShieldAiFrameInput | null {
  if (!videoEl || videoEl.readyState < 2 || videoEl.videoWidth <= 0 || videoEl.videoHeight <= 0) {
    return null;
  }
  try {
    const targetW = Math.min(360, videoEl.videoWidth);
    const targetH = Math.max(120, Math.round((videoEl.videoHeight / videoEl.videoWidth) * targetW));
    const canvas = document.createElement('canvas');
    canvas.width = targetW;
    canvas.height = targetH;
    const ctx = canvas.getContext('2d');
    if (!ctx) return null;
    ctx.drawImage(videoEl, 0, 0, targetW, targetH);
    const dataUrl = canvas.toDataURL('image/jpeg', 0.65);
    const commaIdx = dataUrl.indexOf(',');
    if (commaIdx === -1) return null;
    return {
      mimeType: 'image/jpeg',
      dataBase64: dataUrl.slice(commaIdx + 1),
    };
  } catch {
    // Tainted cross-origin canvas — fall back gracefully to metadata + caption scan
    return null;
  }
}
