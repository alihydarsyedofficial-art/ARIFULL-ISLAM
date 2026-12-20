/**
 * Turbo playback helper:
 * - Fast-start tuned `hls.js` ABR parameters
 * - Centralized `AbortController` manager to eliminate race conditions on fast switching
 * - Origin preconnect/prefetch helpers
 * - Silent TTFF & rebuffer count QoE telemetry collector (zero nagging popups)
 */

import Hls, { type HlsConfig } from 'hls.js';
import {
  describeClientDevice,
  detectClientPlatform,
  getOrCreateClientDeviceId,
  resolveWorkerApiUrl,
} from '../../config/endpoints';

export const TURBO_HLS_CONFIG: Partial<HlsConfig> = {
  lowLatencyMode: false,
  enableWorker: true,
  startLevel: -1, // auto fast start
  abrEwmaDefaultEstimate: 1_500_000, // 1.5 Mbps initial guess avoids slow 144p crawl
  maxBufferLength: 18,
  maxMaxBufferLength: 40,
  backBufferLength: 15,
  fragLoadingTimeOut: 8000,
  manifestLoadingTimeOut: 6000,
  levelLoadingTimeOut: 6000,
  startFragPrefetch: true,
};

export function createTurboHlsInstance(overrides: Partial<HlsConfig> = {}): Hls {
  return new Hls({ ...TURBO_HLS_CONFIG, ...overrides });
}

export class PlaybackAbortManager {
  private controller: AbortController | null = null;

  next(): AbortSignal {
    this.abort();
    this.controller = new AbortController();
    return this.controller.signal;
  }

  abort(): void {
    if (this.controller) {
      this.controller.abort();
      this.controller = null;
    }
  }
}

export function preconnectOrigin(originUrl: string): void {
  if (typeof document === 'undefined' || !originUrl) return;
  try {
    const parsed = new URL(originUrl);
    const id = `ta4-preconnect-${parsed.hostname}`;
    if (document.getElementById(id)) return;
    const link = document.createElement('link');
    link.id = id;
    link.rel = 'preconnect';
    link.href = parsed.origin;
    link.crossOrigin = 'anonymous';
    document.head.appendChild(link);
  } catch {
    // Ignore malformed origins
  }
}

export interface QoeSnapshot {
  ttffMs: number;
  rebufferCount: number;
  sessionDurationMs: number;
}

export class SilentQoeTracker {
  private startRequestMs = 0;
  private firstFrameRecorded = false;
  private ttffMs = 0;
  private rebufferCount = 0;
  private sessionStartMs = Date.now();

  beginLoad(): void {
    this.startRequestMs = performance.now();
    this.firstFrameRecorded = false;
    this.ttffMs = 0;
    this.rebufferCount = 0;
    this.sessionStartMs = Date.now();
  }

  markFirstFrame(): void {
    if (this.firstFrameRecorded || this.startRequestMs <= 0) return;
    this.firstFrameRecorded = true;
    this.ttffMs = Math.max(0, Math.round(performance.now() - this.startRequestMs));
  }

  markRebuffer(): void {
    if (!this.firstFrameRecorded) return;
    this.rebufferCount += 1;
  }

  snapshot(): QoeSnapshot {
    return {
      ttffMs: this.ttffMs,
      rebufferCount: this.rebufferCount,
      sessionDurationMs: Math.max(0, Date.now() - this.sessionStartMs),
    };
  }

  async flushToWorker(eventType: 'install' | 'open' | 'heartbeat' | 'qoe' = 'qoe'): Promise<void> {
    const snap = this.snapshot();
    const url = resolveWorkerApiUrl('/api/telemetry/log');
    if (!url || !url.startsWith('http')) return;
    try {
      await fetch(url, {
        method: 'POST',
        keepalive: true,
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          deviceId: getOrCreateClientDeviceId(),
          deviceName: describeClientDevice(),
          platform: detectClientPlatform(),
          appVersion: '2.6.0',
          eventType,
          ttffMs: snap.ttffMs,
          rebufferCount: snap.rebufferCount,
          sessionDurationMs: snap.sessionDurationMs,
        }),
      });
    } catch {
      // Silent best-effort telemetry
    }
  }
}
