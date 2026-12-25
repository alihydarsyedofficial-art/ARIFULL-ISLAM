import { getAI, getGenerativeModel, GoogleAIBackend } from 'firebase/ai';
import { getFirebaseAppInstance } from './firebaseAdmin';

export interface AiHistoryMessage {
  role: 'user' | 'assistant';
  content: string;
}

export interface AutoRotatingAiResult {
  ok: true;
  reply: string;
  provider: string;
  model: string;
  ecosystem: 'google_firebase_ai' | 'backend_ai_pool';
  latencyMs: number;
  rotationIndex: number;
  attemptsTried: number;
  activeRouteId: string;
  discoveredModelsCount?: number;
}

interface RouteCooldownState {
  cooldownUntilMs: number;
  consecutiveFailures: number;
}

export interface InlineImagePart {
  mimeType: string;
  dataBase64: string;
}

const GOOGLE_FREE_ROTATION_MODELS = [
  'gemini-2.5-flash',
  'gemini-2.5-flash-lite',
  'gemini-2.5-pro',
] as const;

let rotationCursor = 0;
const routeCooldowns = new Map<string, RouteCooldownState>();

function isRouteCooling(routeId: string, nowMs = Date.now()): boolean {
  const state = routeCooldowns.get(routeId);
  return Boolean(state && state.cooldownUntilMs > nowMs);
}

function recordRouteOutcome(routeId: string, ok: boolean, isRateLimit = false): void {
  const nowMs = Date.now();
  if (ok) {
    routeCooldowns.delete(routeId);
    return;
  }
  const prev = routeCooldowns.get(routeId) || { cooldownUntilMs: 0, consecutiveFailures: 0 };
  const streak = Math.min(prev.consecutiveFailures + 1, 4);
  const baseMs = isRateLimit ? 90_000 : 60_000;
  const cooldownMs = Math.min(300_000, baseMs * Math.pow(2, streak - 1));
  routeCooldowns.set(routeId, {
    cooldownUntilMs: nowMs + cooldownMs,
    consecutiveFailures: streak,
  });
}

export function resetAiRotationForTesting(): void {
  rotationCursor = 0;
  routeCooldowns.clear();
}

export function getAiRotationCursor(): number {
  return rotationCursor;
}

export function clearAiProviderCooldowns(): number {
  const count = routeCooldowns.size;
  routeCooldowns.clear();
  return count;
}

export function getAiCooldownSnapshot(): Array<{ routeId: string; remainingSec: number; failures: number }> {
  const now = Date.now();
  const out: Array<{ routeId: string; remainingSec: number; failures: number }> = [];
  routeCooldowns.forEach((state, routeId) => {
    if (state.cooldownUntilMs > now) {
      out.push({
        routeId,
        remainingSec: Math.ceil((state.cooldownUntilMs - now) / 1000),
        failures: state.consecutiveFailures,
      });
    }
  });
  return out;
}

async function callFirebaseGoogleAi(
  modelId: string,
  systemPrompt: string,
  prompt: string,
  history: AiHistoryMessage[],
  signal?: AbortSignal,
  inlineImages?: InlineImagePart[],
): Promise<{ text: string; latencyMs: number }> {
  const started = Date.now();
  if (signal?.aborted) {
    throw new DOMException('Aborted', 'AbortError');
  }

  const app = getFirebaseAppInstance();
  const ai = getAI(app, { backend: new GoogleAIBackend() });
  const model = getGenerativeModel(ai, {
    model: modelId,
    systemInstruction: systemPrompt || undefined,
  });

  const historyBlock = history
    .slice(-12)
    .map((m) => `${m.role === 'assistant' ? 'Assistant' : 'User'}: ${m.content.slice(0, 600)}`)
    .join('\n');
  const finalPrompt = historyBlock
    ? `Recent conversation:\n${historyBlock}\n\nUser: ${prompt}`
    : prompt;

  let timeoutId: ReturnType<typeof setTimeout> | null = null;
  let onAbort: (() => void) | null = null;

  const abortPromise = signal
    ? new Promise<never>((_, reject) => {
        if (signal.aborted) {
          reject(new DOMException('Aborted', 'AbortError'));
          return;
        }
        onAbort = () => reject(new DOMException('Aborted', 'AbortError'));
        signal.addEventListener('abort', onAbort, { once: true });
      })
    : null;

  const timeoutPromise = new Promise<never>((_, reject) => {
    timeoutId = setTimeout(() => reject(new Error('TRICK A4IF Cloud AI timeout')), 25_000);
  });

  const requestInput =
    inlineImages && inlineImages.length > 0
      ? [
          ...inlineImages.slice(0, 4).map((img) => ({
            inlineData: {
              mimeType: img.mimeType || 'image/jpeg',
              data: img.dataBase64,
            },
          })),
          finalPrompt,
        ]
      : finalPrompt;

  try {
    const result = await Promise.race([
      model.generateContent(requestInput as Parameters<typeof model.generateContent>[0]),
      timeoutPromise,
      ...(abortPromise ? [abortPromise] : []),
    ]);

    const text = String(result?.response?.text?.() || '').trim();
    if (!text) {
      throw new Error('TRICK A4IF Cloud AI returned empty response');
    }
    return { text, latencyMs: Math.max(1, Date.now() - started) };
  } finally {
    if (timeoutId !== null) {
      clearTimeout(timeoutId);
    }
    if (signal && onAbort) {
      signal.removeEventListener('abort', onAbort);
    }
  }
}

export async function askAutoRotatingAi(params: {
  apiBase: string;
  prompt: string;
  systemPrompt?: string;
  customTrainingNotes?: string;
  language?: string;
  countryFilter?: string;
  preferredProvider?: string;
  optionalApiKey?: string;
  task?: string;
  history?: AiHistoryMessage[];
  inlineImages?: InlineImagePart[];
  signal?: AbortSignal;
}): Promise<AutoRotatingAiResult> {
  const base = params.apiBase.replace(/\/+$/, '');
  const pref = String(params.preferredProvider || 'auto').trim().toLowerCase();
  const manualKey = String(params.optionalApiKey || '').trim();
  const history = Array.isArray(params.history) ? params.history : [];
  const hasImages = Array.isArray(params.inlineImages) && params.inlineImages.length > 0;
  const trainingNotes = String(params.customTrainingNotes || '').trim().slice(0, 3000);
  const baseSystemPrompt =
    params.systemPrompt ||
    'You are the TRICK A4IF TUBE Assistant. Give natural, accurate, helpful answers in the same language as the user (English, Bangla, Hindi, or Urdu).';
  const systemPrompt = trainingNotes
    ? `${baseSystemPrompt}\n\n[TRICK A4IF ADMIN TRAINING KNOWLEDGE]\n${trainingNotes}`
    : baseSystemPrompt;

  const cycle = rotationCursor++;
  let attemptsTried = 0;
  const errors: string[] = [];

  const runGoogleFirebaseTier = async (): Promise<AutoRotatingAiResult | null> => {
    const startIdx = hasImages ? 0 : cycle % GOOGLE_FREE_ROTATION_MODELS.length;
    const orderedModels = [
      ...GOOGLE_FREE_ROTATION_MODELS.slice(startIdx),
      ...GOOGLE_FREE_ROTATION_MODELS.slice(0, startIdx),
    ];

    for (const modelId of orderedModels) {
      const routeId = `web_firebase_${modelId}`;
      if (isRouteCooling(routeId)) continue;
      attemptsTried += 1;
      try {
        const res = await callFirebaseGoogleAi(
          modelId,
          systemPrompt,
          params.prompt,
          history,
          params.signal,
          params.inlineImages,
        );
        recordRouteOutcome(routeId, true);
        return {
          ok: true,
          reply: res.text,
          provider: 'TRICK A4IF Cloud AI',
          model: modelId,
          ecosystem: 'google_firebase_ai',
          latencyMs: res.latencyMs,
          rotationIndex: cycle,
          attemptsTried,
          activeRouteId: routeId,
        };
      } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') {
          throw err;
        }
        const msg = err instanceof Error ? err.message : 'firebase_ai_failed';
        const is429 = msg.includes('429') || msg.toLowerCase().includes('quota');
        recordRouteOutcome(routeId, false, is429);
        errors.push(`${routeId}: ${msg.slice(0, 80)}`);
      }
    }
    return null;
  };

  const runBackendPoolTier = async (): Promise<AutoRotatingAiResult> => {
    attemptsTried += 1;
    const res = await fetch(`${base}/api/yt?action=ai_chat`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
      body: JSON.stringify({
        prompt: params.prompt,
        systemPrompt: baseSystemPrompt,
        customTrainingNotes: trainingNotes || undefined,
        language: params.language || undefined,
        countryFilter: params.countryFilter || undefined,
        provider: pref === 'firebase_google' ? 'auto' : pref,
        apiKey: manualKey || undefined,
        task: params.task || 'chat',
        history: history.slice(-6),
      }),
      signal: params.signal,
    });

    const data = (await res.json().catch(() => ({}))) as {
      ok?: boolean;
      reply?: string;
      provider?: string;
      model?: string;
      latencyMs?: number;
      attemptsTried?: number;
      error?: string;
      kernel?: {
        rotationIndex?: number;
        activeRouteId?: string;
        discoveredModelsCount?: number;
      };
    };

    if (!res.ok || !data.ok || !data.reply) {
      throw new Error(data.error || `AI endpoint unavailable (${res.status})`);
    }

    return {
      ok: true,
      reply: String(data.reply).trim(),
      provider: String(data.provider || 'AI Backend'),
      model: String(data.model || 'auto'),
      ecosystem: 'backend_ai_pool',
      latencyMs: typeof data.latencyMs === 'number' ? data.latencyMs : 0,
      rotationIndex:
        typeof data.kernel?.rotationIndex === 'number' ? data.kernel.rotationIndex : cycle,
      attemptsTried:
        typeof data.attemptsTried === 'number' ? attemptsTried + data.attemptsTried - 1 : attemptsTried,
      activeRouteId: String(data.kernel?.activeRouteId || 'pool'),
      discoveredModelsCount: data.kernel?.discoveredModelsCount,
    };
  };

  // Manual key supplied: route to backend pool with that key so custom/manual key works directly
  if (manualKey) {
    return await runBackendPoolTier();
  }

  // Multimodal photo/video frames always route to Google Firebase AI Vision first
  const shouldTryGoogleFirst =
    hasImages || pref === 'firebase_google' || (pref === 'auto' && cycle % 2 === 0);
  const canTryGoogleFallback =
    pref === 'auto' || pref === 'firebase_google' || pref === 'gemini';

  if (shouldTryGoogleFirst) {
    const googleReply = await runGoogleFirebaseTier();
    if (googleReply) return googleReply;
    return await runBackendPoolTier();
  }

  try {
    return await runBackendPoolTier();
  } catch (backendErr) {
    if (backendErr instanceof DOMException && backendErr.name === 'AbortError') {
      throw backendErr;
    }
    if (canTryGoogleFallback) {
      const googleFallback = await runGoogleFirebaseTier();
      if (googleFallback) return googleFallback;
    }
    const msg = backendErr instanceof Error ? backendErr.message : 'All AI routes failed';
    throw new Error(errors.length > 0 ? `${msg} (${errors[0]})` : msg);
  }
}

export { askAutoRotatingAi as askZeroKeyAutoRotatingAi };
