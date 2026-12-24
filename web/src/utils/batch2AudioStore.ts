export interface Batch2AudioPrefs {
  loudnessNormalize: boolean;
  slowedReverb: boolean;
  manualBassDb: number; // -6 .. +12 dB
  manualVocalDb: number; // -6 .. +12 dB
  smoothFade: boolean;
  stereoBalance: number; // -1 (L) .. 0 (Center) .. +1 (R)
  monoOutput: boolean;
}

export const DEFAULT_BATCH2_AUDIO_PREFS: Batch2AudioPrefs = {
  loudnessNormalize: false,
  slowedReverb: false,
  manualBassDb: 0,
  manualVocalDb: 0,
  smoothFade: false,
  stereoBalance: 0,
  monoOutput: false,
};

const PREFS_KEY = 'tricka4if_b2_audio_prefs_v1';

export function clampNum(value: number, min: number, max: number, fallback: number): number {
  if (!Number.isFinite(value)) return fallback;
  return Math.max(min, Math.min(max, value));
}

export function loadBatch2AudioPrefs(): Batch2AudioPrefs {
  try {
    const raw = window.localStorage.getItem(PREFS_KEY);
    if (!raw) return { ...DEFAULT_BATCH2_AUDIO_PREFS };
    const p = JSON.parse(raw) as Partial<Batch2AudioPrefs>;
    return {
      loudnessNormalize: Boolean(p.loudnessNormalize),
      slowedReverb: Boolean(p.slowedReverb),
      manualBassDb: clampNum(Number(p.manualBassDb), -6, 12, 0),
      manualVocalDb: clampNum(Number(p.manualVocalDb), -6, 12, 0),
      smoothFade: Boolean(p.smoothFade),
      stereoBalance: clampNum(Number(p.stereoBalance), -1, 1, 0),
      monoOutput: Boolean(p.monoOutput),
    };
  } catch {
    return { ...DEFAULT_BATCH2_AUDIO_PREFS };
  }
}

export function saveBatch2AudioPrefs(prefs: Batch2AudioPrefs): void {
  try {
    window.localStorage.setItem(PREFS_KEY, JSON.stringify(prefs));
  } catch {
    // localStorage quota or private mode
  }
}

export function formatBalanceLabel(pan: number): string {
  const safe = clampNum(pan, -1, 1, 0);
  if (Math.abs(safe) < 0.05) return 'Center';
  const pct = Math.round(Math.abs(safe) * 100);
  return safe < 0 ? `L ${pct}%` : `R ${pct}%`;
}

/**
 * Generates a real stereo decaying algorithmic room impulse response buffer
 * for Web Audio ConvolverNode (Slowed + Reverb mode).
 */
export function createRoomImpulseResponse(
  ctx: AudioContext,
  durationSec = 2.1,
  decay = 2.6,
): AudioBuffer {
  const sampleRate = ctx.sampleRate || 44100;
  const length = Math.max(1, Math.floor(sampleRate * durationSec));
  const buffer = ctx.createBuffer(2, length, sampleRate);
  for (let ch = 0; ch < 2; ch += 1) {
    const channelData = buffer.getChannelData(ch);
    let seed = ch === 0 ? 133791 : 918273;
    let prev = 0;
    for (let i = 0; i < length; i += 1) {
      // Deterministic PRNG so impulse curve is consistent across sessions
      seed = (seed * 1664525 + 1013904223) >>> 0;
      const white = (seed / 0xffffffff) * 2 - 1;
      const env = Math.pow(1 - i / length, decay);
      // Light 1-pole low-pass smoothing for warm room tail (not harsh hiss)
      const smoothed = prev * 0.35 + white * 0.65;
      prev = smoothed;
      channelData[i] = smoothed * env * 0.72;
    }
  }
  return buffer;
}
