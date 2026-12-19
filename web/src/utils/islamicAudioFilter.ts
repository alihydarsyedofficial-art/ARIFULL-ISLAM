/**
 * Real Web Audio API Vocal-Clarity / Background-Music-Attenuation DSP filter (Islamic Mode).
 * Applies a high-pass (140Hz), low-pass (4.2kHz), and vocal-presence peaking filter (~1.4kHz)
 * directly on the playing HTMLMediaElement when CORS permits, gracefully no-oping on tainted embeds.
 */

interface AttachedFilter {
  ctx: AudioContext;
  highPass: BiquadFilterNode;
  voicePeak: BiquadFilterNode;
  lowPass: BiquadFilterNode;
}

const attachedElements = new WeakMap<HTMLMediaElement, AttachedFilter>();

export function applyIslamicVocalFilter(
  element: HTMLMediaElement | null,
  enabled: boolean,
): boolean {
  if (!element || typeof window === 'undefined') return false;
  const AudioCtx =
    window.AudioContext ||
    (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
  if (!AudioCtx) return false;

  try {
    let nodes = attachedElements.get(element);
    if (!nodes) {
      if (!enabled) return true;
      const ctx = new AudioCtx();
      const source = ctx.createMediaElementSource(element);
      const highPass = ctx.createBiquadFilter();
      highPass.type = 'highpass';
      highPass.Q.value = 0.7;

      const voicePeak = ctx.createBiquadFilter();
      voicePeak.type = 'peaking';
      voicePeak.frequency.value = 1450;
      voicePeak.Q.value = 1.1;

      const lowPass = ctx.createBiquadFilter();
      lowPass.type = 'lowpass';
      lowPass.Q.value = 0.7;

      source.connect(highPass);
      highPass.connect(voicePeak);
      voicePeak.connect(lowPass);
      lowPass.connect(ctx.destination);

      nodes = { ctx, highPass, voicePeak, lowPass };
      attachedElements.set(element, nodes);
    }

    if (nodes.ctx.state === 'suspended' && enabled) {
      void nodes.ctx.resume().catch(() => {});
    }

    if (enabled) {
      nodes.highPass.frequency.value = 140;
      nodes.voicePeak.gain.value = 5.5;
      nodes.lowPass.frequency.value = 4200;
    } else {
      nodes.highPass.frequency.value = 20;
      nodes.voicePeak.gain.value = 0;
      nodes.lowPass.frequency.value = 20000;
    }
    return true;
  } catch {
    // Expected on CORS-tainted streams or cross-origin iframes
    return false;
  }
}
