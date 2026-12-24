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

export type WebNetworkTier = 'fast' | 'good' | 'constrained' | 'slow';

export interface WebAdaptiveNetworkProfile {
  tier: WebNetworkTier;
  label: string;
  saveData: boolean;
  initialBitrateBps: number;
  startLevel: number;
  maxBufferLength: number;
  maxMaxBufferLength: number;
  backBufferLength: number;
  fragLoadingTimeOut: number;
  streamResolveTimeoutMs: number;
  headFetchTimeoutMs: number;
  preloadBytes: number;
  feedPrefetchCount: number;
  upcomingPrefetchCount: number;
  allowForceHd: boolean;
}

export function resolveWebAdaptiveNetworkProfile(): WebAdaptiveNetworkProfile {
  const navConn =
    typeof navigator !== 'undefined'
      ? (
          navigator as unknown as {
            connection?: {
              effectiveType?: string;
              downlink?: number;
              rtt?: number;
              saveData?: boolean;
            };
          }
        ).connection
      : undefined;
  const saveData = Boolean(navConn?.saveData);
  const eff = String(navConn?.effectiveType || '').toLowerCase();
  const downlink = Number(navConn?.downlink || 0);
  const rtt = Number(navConn?.rtt || 0);

  let tier: WebNetworkTier = 'fast';
  if (saveData || eff === 'slow-2g' || eff === '2g' || (downlink > 0 && downlink < 1)) {
    tier = 'slow';
  } else if (eff === '3g' || (downlink > 0 && downlink < 3) || rtt >= 250) {
    tier = 'constrained';
  } else if (downlink >= 3 && downlink < 8) {
    tier = 'good';
  } else if (eff === '4g' && downlink <= 0) {
    tier = 'good';
  }

  switch (tier) {
    case 'slow':
      return {
        tier,
        label: '2G',
        saveData,
        initialBitrateBps: 280_000,
        startLevel: 0,
        maxBufferLength: 12,
        maxMaxBufferLength: 24,
        backBufferLength: 6,
        fragLoadingTimeOut: 14_000,
        streamResolveTimeoutMs: 13_000,
        headFetchTimeoutMs: 0,
        preloadBytes: 0,
        feedPrefetchCount: saveData ? 0 : 1,
        upcomingPrefetchCount: saveData ? 0 : 1, // URL-only light pre-resolve on 2G
        allowForceHd: false,
      };
    case 'constrained':
      return {
        tier,
        label: '3G',
        saveData,
        initialBitrateBps: 550_000,
        startLevel: 0,
        maxBufferLength: 18,
        maxMaxBufferLength: 36,
        backBufferLength: 8,
        fragLoadingTimeOut: 11_000,
        streamResolveTimeoutMs: 10_500,
        headFetchTimeoutMs: 7_000,
        preloadBytes: 65_536,
        feedPrefetchCount: 2,
        upcomingPrefetchCount: 1,
        allowForceHd: false,
      };
    case 'good':
      return {
        tier,
        label: '4G',
        saveData,
        initialBitrateBps: 1_200_000,
        startLevel: 0,
        maxBufferLength: 24,
        maxMaxBufferLength: 48,
        backBufferLength: 12,
        fragLoadingTimeOut: 9_000,
        streamResolveTimeoutMs: 8_000,
        headFetchTimeoutMs: 5_000,
        preloadBytes: 131_072,
        feedPrefetchCount: 4,
        upcomingPrefetchCount: 2,
        allowForceHd: true,
      };
    case 'fast':
    default:
      return {
        tier: 'fast',
        label: '5G/WIFI',
        saveData,
        initialBitrateBps: 2_800_000,
        startLevel: -1,
        maxBufferLength: 30,
        maxMaxBufferLength: 60,
        backBufferLength: 15,
        fragLoadingTimeOut: 8_000,
        streamResolveTimeoutMs: 6_500,
        headFetchTimeoutMs: 3_500,
        preloadBytes: 262_144,
        feedPrefetchCount: 6,
        upcomingPrefetchCount: 2,
        allowForceHd: true,
      };
  }
}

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
