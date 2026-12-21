/**
 * TRICK A4IF TUBE — Free Cloudflare Edge Relay & Stream Mirror Health Monitor
 *
 * Provides:
 * 1. Free Cloudflare Worker URL config & validation (stored locally + synced with Hidden Admin Panel)
 * 2. Fast HEAD reliability probing before full playback or download transfer
 * 3. Automatic HTTP 429 rate-limit & stream error cooldown + mirror failover rotation
 * 4. Compact UI telemetry (`MirrorProbeStatus`) for Player Bar & Download Status
 */

export const CLOUDFLARE_ONE_CLICK_DEPLOY_URL =
  'https://deploy.workers.cloudflare.com/?url=https://github.com/alihydarsyedofficial-art/TRICK-A4IF/tree/main/cloudflare-worker';
export const CLOUDFLARE_DASHBOARD_WORKERS_URL =
  'https://dash.cloudflare.com/?to=/:account/workers-and-pages';

export interface CloudflareEdgeConfig {
  enabled: boolean;
  workerUrl: string;
  backupWorkerUrls?: string[];
}

export interface CloudflareWorkerProbeResult {
  url: string;
  ok: boolean;
  latencyMs: number;
  colo: string;
  version: string;
  rateLimited: boolean;
  error: string;
}

export type MirrorProbePhase = 'idle' | 'probing' | 'ready' | 'failover' | 'degraded';

export interface MirrorProbeStatus {
  phase: MirrorProbePhase;
  activeMirrorLabel: string;
  mirrorHost: string;
  latencyMs: number;
  failoverCount: number;
  viaCloudflare: boolean;
  edgeColo?: string;
  detail: string;
  updatedAt: number;
}

export interface HeadProbeOutcome {
  ok: boolean;
  statusCode: number;
  latencyMs: number;
  mirrorHost: string;
  mirrorLabel: string;
  viaCloudflare: boolean;
  edgeColo: string;
  rateLimited: boolean;
  upstreamReportedMirror?: boolean;
  resolvedProxyUrl: string;
  contentType: string;
  error: string;
}

export interface ProbedCandidateResult<T extends { url: string; uaKey?: string }> {
  selected: T | null;
  selectedProxyUrl: string;
  outcome: HeadProbeOutcome | null;
  rateLimitedDetected: boolean;
  needsMirrorRotation: boolean;
  failedHosts: string[];
  status: MirrorProbeStatus;
}

const STORAGE_KEY = 'trick_a4if_cloudflare_edge_v1';
const RATE_LIMIT_COOLDOWN_MS = 120_000;
const STREAM_ERROR_COOLDOWN_MS = 60_000;

export const DEFAULT_MIRROR_PROBE_STATUS: MirrorProbeStatus = {
  phase: 'idle',
  activeMirrorLabel: '',
  mirrorHost: '',
  latencyMs: 0,
  failoverCount: 0,
  viaCloudflare: false,
  detail: '',
  updatedAt: 0,
};

export function sanitizeCloudflareWorkerUrl(raw: string): string {
  const trimmed = String(raw || '').trim();
  if (!trimmed) return '';
  try {
    const withProto = /^https?:\/\//i.test(trimmed) ? trimmed : `https://${trimmed}`;
    const parsed = new URL(withProto);
    if (parsed.protocol !== 'https:') return '';
    const host = parsed.hostname.toLowerCase();
    if (!host || host === 'localhost' || host === '127.0.0.1' || host === '::1') return '';
    if (/^(10\.|127\.|169\.254\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(host)) return '';
    return `${parsed.protocol}//${parsed.host}`.replace(/\/+$/, '');
  } catch {
    return '';
  }
}

export function sanitizeBackupWorkerUrls(
  urls?: string[],
  primaryUrl = '',
): string[] {
  if (!Array.isArray(urls)) return [];
  const cleanPrimary = sanitizeCloudflareWorkerUrl(primaryUrl).toLowerCase();
  const seen = new Set<string>();
  const out: string[] = [];
  for (const raw of urls) {
    const clean = sanitizeCloudflareWorkerUrl(raw);
    const key = clean.toLowerCase();
    if (!clean || key === cleanPrimary || seen.has(key)) continue;
    seen.add(key);
    out.push(clean);
    if (out.length >= 5) break;
  }
  return out;
}

export function getCloudflareWorkerPool(config?: CloudflareEdgeConfig): string[] {
  const cfg = config ?? loadCloudflareEdgeConfig();
  const primary = sanitizeCloudflareWorkerUrl(cfg.workerUrl);
  const backups = sanitizeBackupWorkerUrls(cfg.backupWorkerUrls, primary);
  return primary ? [primary, ...backups] : backups;
}

export function loadCloudflareEdgeConfig(): CloudflareEdgeConfig {
  const envUrl = sanitizeCloudflareWorkerUrl(
    (typeof import.meta !== 'undefined' &&
      (import.meta as unknown as { env?: Record<string, string> }).env?.VITE_CLOUDFLARE_WORKER_URL) ||
      '',
  );
  try {
    if (typeof window !== 'undefined' && window.localStorage) {
      const raw = window.localStorage.getItem(STORAGE_KEY);
      if (raw) {
        const parsed = JSON.parse(raw) as Partial<CloudflareEdgeConfig>;
        const cleanUrl = sanitizeCloudflareWorkerUrl(parsed.workerUrl || '') || envUrl;
        const cleanBackups = sanitizeBackupWorkerUrls(parsed.backupWorkerUrls, cleanUrl);
        return {
          enabled: Boolean(parsed.enabled && (cleanUrl || cleanBackups.length > 0)),
          workerUrl: cleanUrl,
          backupWorkerUrls: cleanBackups,
        };
      }
    }
  } catch {
    // ignore storage errors
  }
  return {
    enabled: Boolean(envUrl),
    workerUrl: envUrl,
    backupWorkerUrls: [],
  };
}

export function saveCloudflareEdgeConfig(next: CloudflareEdgeConfig): CloudflareEdgeConfig {
  const cleanUrl = sanitizeCloudflareWorkerUrl(next.workerUrl);
  const cleanBackups = sanitizeBackupWorkerUrls(next.backupWorkerUrls, cleanUrl);
  const normalized: CloudflareEdgeConfig = {
    enabled: Boolean(next.enabled && (cleanUrl || cleanBackups.length > 0)),
    workerUrl: cleanUrl,
    backupWorkerUrls: cleanBackups,
  };
  try {
    if (typeof window !== 'undefined' && window.localStorage) {
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify(normalized));
    }
  } catch {
    // ignore storage errors
  }
  return normalized;
}

export function resolveEdgeApiBase(defaultApiBase: string, config?: CloudflareEdgeConfig): string {
  const cfg = config ?? loadCloudflareEdgeConfig();
  const pool = getCloudflareWorkerPool(cfg);
  if (cfg.enabled && pool.length > 0) {
    return pool[0].replace(/\/+$/, '');
  }
  return String(defaultApiBase || '').replace(/\/+$/, '');
}

export function extractMirrorHostFromUrl(rawUrl: string): string {
  const clean = String(rawUrl || '').trim();
  if (!clean) return 'direct';
  try {
    if (clean.includes('/api/yt?') || clean.includes('action=proxy')) {
      const fakeOrigin = clean.startsWith('http') ? clean : `https://local.invalid${clean.startsWith('/') ? '' : '/'}${clean}`;
      const u = new URL(fakeOrigin);
      const inner = u.searchParams.get('url');
      if (inner) return new URL(inner).hostname.toLowerCase();
    }
    return new URL(clean).hostname.toLowerCase();
  } catch {
    return 'mirror';
  }
}

export function classifyMirrorLabel(host: string, viaCloudflare: boolean): string {
  const h = String(host || '').toLowerCase();
  const baseLabel = h.includes('googlevideo.com')
    ? 'Direct CDN'
    : h.includes('piped') || h.includes('kavin.rocks')
      ? 'Piped Mirror'
      : h.includes('invidious') || h.includes('nadeko') || h.includes('yewtu') || h.includes('perditum')
        ? 'Invidious Mirror'
        : h.includes('cobalt') || h.includes('imput')
          ? 'Cobalt Relay'
        : h.includes('workers.dev') || h.includes('pages.dev')
          ? 'CF Edge'
          : h
            ? h.split('.').slice(-2).join('.')
            : 'Stream Mirror';
  return viaCloudflare ? `CF Edge • ${baseLabel}` : baseLabel;
}

export function buildStreamProxyUrl(
  rawUrl: string,
  base: string,
  uaKey = 'vr',
  extraParams?: Record<string, string>,
): string {
  const cleanBase = String(base || '').replace(/\/+$/, '');
  const cleanRaw = String(rawUrl || '').trim();
  if (!cleanRaw) return '';
  if (cleanRaw.includes('/api/yt?')) {
    const pathAndQuery = cleanRaw.slice(cleanRaw.indexOf('/api/yt?'));
    const full = `${cleanBase}${pathAndQuery}`;
    if (!extraParams) return full;
    const sep = full.includes('?') ? '&' : '?';
    const qs = new URLSearchParams(extraParams).toString();
    return qs ? `${full}${sep}${qs}` : full;
  }
  const params = new URLSearchParams({
    action: 'proxy',
    url: cleanRaw,
    ua: uaKey || 'vr',
  });
  if (extraParams) {
    Object.entries(extraParams).forEach(([k, v]) => {
      if (v) params.set(k, v);
    });
  }
  return `${cleanBase}/api/yt?${params.toString()}`;
}

export async function testCloudflareEdgeRelay(
  workerUrl: string,
): Promise<CloudflareWorkerProbeResult> {
  const clean = sanitizeCloudflareWorkerUrl(workerUrl);
  if (!clean) {
    return {
      url: String(workerUrl || '').trim(),
      ok: false,
      latencyMs: 0,
      colo: '',
      version: '',
      rateLimited: false,
      error: 'Enter a valid https:// Cloudflare Worker URL.',
    };
  }
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), 3800);
  const startedAt = Date.now();
  try {
    const res = await fetch(`${clean}/health`, {
      method: 'GET',
      headers: { Accept: 'application/json' },
      signal: ctrl.signal,
    });
    const latencyMs = Math.max(1, Date.now() - startedAt);
    let payload: Record<string, unknown> | null = null;
    try {
      payload = (await res.json()) as Record<string, unknown>;
    } catch {
      payload = null;
    }
    const colo =
      res.headers.get('x-edge-colo') ||
      (typeof payload?.colo === 'string' ? payload.colo : '') ||
      'CF';
    const version =
      res.headers.get('x-worker-version') ||
      (typeof payload?.version === 'string' ? payload.version : '');
    const rateLimited = res.status === 429;
    const hasEdgeHeaders =
      res.headers.get('x-edge-cache') === 'EDGE-HEALTH' ||
      Boolean(res.headers.get('x-worker-version'));
    const ok = res.ok && (payload?.ok === true || hasEdgeHeaders);
    webStreamHealthMonitor.reportWorkerOutcome(clean, ok, res.status, latencyMs);
    if (!ok) {
      return {
        url: clean,
        ok: false,
        latencyMs,
        colo,
        version,
        rateLimited,
        error: rateLimited
          ? 'Quota/Rate Limit (HTTP 429)'
          : res.ok && payload === null && !hasEdgeHeaders
            ? 'Endpoint is not a Trick A4if Worker (/health returned non-JSON)'
            : res.ok && payload?.ok === false
              ? 'Edge Worker reported unhealthy'
              : `Edge Worker returned HTTP ${res.status}`,
      };
    }
    return {
      url: clean,
      ok: true,
      latencyMs,
      colo,
      version,
      rateLimited: false,
      error: '',
    };
  } catch (err) {
    const latencyMs = Math.max(1, Date.now() - startedAt);
    webStreamHealthMonitor.reportWorkerOutcome(clean, false, 0, latencyMs);
    return {
      url: clean,
      ok: false,
      latencyMs,
      colo: '',
      version: '',
      rateLimited: false,
      error: err instanceof Error ? err.message : 'Unable to reach Cloudflare Worker',
    };
  } finally {
    clearTimeout(timer);
  }
}

export async function probeAllCloudflareWorkers(
  urls: string[],
): Promise<CloudflareWorkerProbeResult[]> {
  const unique = Array.from(new Set(urls.map((u) => String(u || '').trim()).filter(Boolean)));
  return Promise.all(unique.map((u) => testCloudflareEdgeRelay(u)));
}

interface HostHealthRecord {
  okCount: number;
  failCount: number;
  rateLimitCount: number;
  avgLatencyMs: number;
  cooldownUntilMs: number;
  lastStatus: number;
}

export class StreamMirrorHealthMonitor {
  private hosts = new Map<string, HostHealthRecord>();
  private workerCooldownUntil = new Map<string, number>();
  private workerLatencyMs = new Map<string, number>();

  resetForTests(): void {
    this.hosts.clear();
    this.workerCooldownUntil.clear();
    this.workerLatencyMs.clear();
  }

  clearAllCooldowns(): number {
    let cleared = 0;
    this.workerCooldownUntil.forEach(() => {
      cleared += 1;
    });
    this.workerCooldownUntil.clear();
    this.hosts.forEach((rec, host) => {
      if (rec.cooldownUntilMs > 0 || rec.failCount > rec.okCount) {
        this.hosts.set(host, {
          ...rec,
          cooldownUntilMs: 0,
          rateLimitCount: 0,
        });
        cleared += 1;
      }
    });
    return cleared;
  }

  clearMirrorCooldown(hostOrKey: string): boolean {
    const clean = String(hostOrKey || '').trim().toLowerCase();
    if (!clean) return false;
    let found = false;
    this.hosts.forEach((rec, host) => {
      if (host.toLowerCase().includes(clean) || clean.includes(host.toLowerCase())) {
        this.hosts.set(host, { ...rec, cooldownUntilMs: 0, rateLimitCount: 0 });
        found = true;
      }
    });
    this.workerCooldownUntil.forEach((_, workerUrl) => {
      if (workerUrl.toLowerCase().includes(clean)) {
        this.workerCooldownUntil.delete(workerUrl);
        found = true;
      }
    });
    return found;
  }

  reportWorkerOutcome(workerUrl: string, ok: boolean, statusCode = 200, latencyMs = 0): void {
    const clean = sanitizeCloudflareWorkerUrl(workerUrl).toLowerCase();
    if (!clean) return;
    if (ok) {
      this.workerCooldownUntil.delete(clean);
      if (latencyMs > 0) this.workerLatencyMs.set(clean, latencyMs);
    } else {
      const cooldownMs =
        statusCode === 429 ? RATE_LIMIT_COOLDOWN_MS : statusCode === 0 || statusCode >= 500 ? 45_000 : 20_000;
      this.workerCooldownUntil.set(clean, Date.now() + cooldownMs);
    }
  }

  getHealthyWorkerPool(config?: CloudflareEdgeConfig): string[] {
    const cfg = config ?? loadCloudflareEdgeConfig();
    if (!cfg.enabled) return [];
    const pool = getCloudflareWorkerPool(cfg);
    if (!pool.length) return [];
    const now = Date.now();
    const healthy = pool.filter((u) => (this.workerCooldownUntil.get(u.toLowerCase()) || 0) <= now);
    if (!healthy.length) return [];
    const primary = sanitizeCloudflareWorkerUrl(cfg.workerUrl).toLowerCase();
    return [...healthy].sort((a, b) => {
      if (a.toLowerCase() === primary) return -1;
      if (b.toLowerCase() === primary) return 1;
      return (this.workerLatencyMs.get(a.toLowerCase()) || 250) - (this.workerLatencyMs.get(b.toLowerCase()) || 250);
    });
  }

  isHostCoolingDown(host: string): boolean {
    const rec = this.hosts.get(host.toLowerCase());
    return Boolean(rec && rec.cooldownUntilMs > Date.now());
  }

  recordOutcome(host: string, ok: boolean, statusCode: number, latencyMs = 0): void {
    const key = String(host || 'mirror').toLowerCase();
    const prev = this.hosts.get(key) || {
      okCount: 0,
      failCount: 0,
      rateLimitCount: 0,
      avgLatencyMs: 0,
      cooldownUntilMs: 0,
      lastStatus: 0,
    };
    const isRateLimited = statusCode === 429;
    const now = Date.now();
    const cooldownMs = ok
      ? 0
      : isRateLimited
        ? RATE_LIMIT_COOLDOWN_MS
        : statusCode === 403 || statusCode >= 500 || statusCode === 0
          ? STREAM_ERROR_COOLDOWN_MS
          : 25_000;
    const nextAvg =
      latencyMs > 0
        ? prev.avgLatencyMs > 0
          ? Math.round(prev.avgLatencyMs * 0.7 + latencyMs * 0.3)
          : Math.round(latencyMs)
        : prev.avgLatencyMs;

    this.hosts.set(key, {
      okCount: prev.okCount + (ok ? 1 : 0),
      failCount: prev.failCount + (ok ? 0 : 1),
      rateLimitCount: prev.rateLimitCount + (isRateLimited ? 1 : 0),
      avgLatencyMs: nextAvg,
      cooldownUntilMs: ok ? 0 : Math.max(prev.cooldownUntilMs, now + cooldownMs),
      lastStatus: statusCode,
    });
  }

  rankCandidates<T extends { url: string }>(candidates: T[]): T[] {
    const now = Date.now();
    const scoreOf = (cand: T): number => {
      const host = extractMirrorHostFromUrl(cand.url);
      const rec = this.hosts.get(host);
      if (!rec) return 0.75;
      if (rec.cooldownUntilMs > now) return -10 - rec.rateLimitCount;
      const total = Math.max(1, rec.okCount + rec.failCount);
      const okRate = rec.okCount / total;
      const latPenalty = Math.min(rec.avgLatencyMs, 3500) / 3500 * 0.25;
      return okRate - latPenalty - rec.rateLimitCount * 0.15;
    };
    return [...candidates].sort((a, b) => scoreOf(b) - scoreOf(a));
  }

  getActiveEdgeBase(defaultApiBase: string, config?: CloudflareEdgeConfig): {
    base: string;
    viaCloudflare: boolean;
  } {
    const healthyWorkers = this.getHealthyWorkerPool(config);
    if (healthyWorkers.length > 0) {
      return { base: healthyWorkers[0], viaCloudflare: true };
    }
    return { base: String(defaultApiBase || '').replace(/\/+$/, ''), viaCloudflare: false };
  }

  async probeCandidateWithHead(
    rawCandidateUrl: string,
    defaultApiBase: string,
    uaKey = 'vr',
    config?: CloudflareEdgeConfig,
    timeoutMs = 2200,
    fetchImpl: typeof fetch = fetch,
  ): Promise<HeadProbeOutcome> {
    const mirrorHost = extractMirrorHostFromUrl(rawCandidateUrl);
    const edgeChoice = this.getActiveEdgeBase(defaultApiBase, config);

    const runHeadOnBase = async (base: string, viaCloudflare: boolean): Promise<HeadProbeOutcome> => {
      const probeUrl = buildStreamProxyUrl(rawCandidateUrl, base, uaKey, { probe: '1' });
      const resolvedProxyUrl = buildStreamProxyUrl(rawCandidateUrl, base, uaKey);
      const mirrorLabel = classifyMirrorLabel(mirrorHost, viaCloudflare);
      const ctrl = new AbortController();
      const timer = setTimeout(() => ctrl.abort(), timeoutMs);
      const t0 = Date.now();
      try {
        const res = await fetchImpl(probeUrl, {
          method: 'HEAD',
          signal: ctrl.signal,
        });
        const latencyMs = Math.max(1, Date.now() - t0);
        const contentType = res.headers.get('x-resolved-media-mime') || res.headers.get('content-type') || '';
        const edgeColo = res.headers.get('x-edge-colo') || '';
        const upstreamReportedMirror = Boolean(res.headers.get('x-mirror-host'));
        const rateLimited = res.status === 429 || res.headers.get('x-rate-limited') === '1';
        const isMediaContent =
          !contentType ||
          (!contentType.toLowerCase().includes('text/html') &&
            !contentType.toLowerCase().includes('application/json'));
        const ok = res.status >= 200 && res.status < 400 && isMediaContent && !rateLimited;
        this.recordOutcome(mirrorHost, ok, res.status, latencyMs);
        return {
          ok,
          statusCode: res.status,
          latencyMs,
          mirrorHost,
          mirrorLabel,
          viaCloudflare,
          edgeColo,
          rateLimited,
          upstreamReportedMirror,
          resolvedProxyUrl,
          contentType,
          error: ok ? '' : rateLimited ? 'HTTP 429 rate-limited' : `HTTP ${res.status}`,
        };
      } catch (err) {
        const latencyMs = Math.max(1, Date.now() - t0);
        const message = err instanceof Error ? err.message : 'HEAD probe failed';
        this.recordOutcome(mirrorHost, false, 0, latencyMs);
        return {
          ok: false,
          statusCode: 0,
          latencyMs,
          mirrorHost,
          mirrorLabel,
          viaCloudflare,
          edgeColo: '',
          rateLimited: false,
          upstreamReportedMirror: false,
          resolvedProxyUrl,
          contentType: '',
          error: message,
        };
      } finally {
        clearTimeout(timer);
      }
    };

    const primaryOutcome = await runHeadOnBase(edgeChoice.base, edgeChoice.viaCloudflare);
    const workerItselfFailed =
      primaryOutcome.statusCode === 0 ||
      primaryOutcome.statusCode >= 500 ||
      (primaryOutcome.statusCode === 429 && !primaryOutcome.upstreamReportedMirror);
    if (edgeChoice.viaCloudflare && !primaryOutcome.ok && workerItselfFailed) {
      this.reportWorkerOutcome(edgeChoice.base, false, primaryOutcome.statusCode, primaryOutcome.latencyMs);
      const nextHealthy = this.getHealthyWorkerPool(config).find(
        (u) => u.toLowerCase() !== edgeChoice.base.toLowerCase(),
      );
      if (nextHealthy) {
        const backupOutcome = await runHeadOnBase(nextHealthy, true);
        if (backupOutcome.ok) return backupOutcome;
        this.reportWorkerOutcome(nextHealthy, false, backupOutcome.statusCode, backupOutcome.latencyMs);
      }
      return runHeadOnBase(String(defaultApiBase || '').replace(/\/+$/, ''), false);
    }
    if (edgeChoice.viaCloudflare && (primaryOutcome.ok || primaryOutcome.upstreamReportedMirror)) {
      this.reportWorkerOutcome(edgeChoice.base, true, primaryOutcome.statusCode, primaryOutcome.latencyMs);
    }
    return primaryOutcome;
  }

  async selectHealthyCandidate<T extends { url: string; uaKey?: string }>(
    candidates: T[],
    defaultApiBase: string,
    options?: {
      maxProbes?: number;
      timeoutMs?: number;
      config?: CloudflareEdgeConfig;
      onStatus?: (status: MirrorProbeStatus) => void;
      fetchImpl?: typeof fetch;
    },
  ): Promise<ProbedCandidateResult<T>> {
    const ranked = this.rankCandidates(candidates);
    const maxProbes = Math.max(1, options?.maxProbes ?? 4);
    const failedHosts: string[] = [];
    let rateLimitedDetected = false;
    let failoverCount = 0;

    const emit = (status: MirrorProbeStatus) => {
      options?.onStatus?.(status);
      return status;
    };

    if (!ranked.length) {
      const status = emit({
        phase: 'degraded',
        activeMirrorLabel: 'No Mirror',
        mirrorHost: '',
        latencyMs: 0,
        failoverCount: 0,
        viaCloudflare: false,
        detail: 'No stream candidates available',
        updatedAt: Date.now(),
      });
      return {
        selected: null,
        selectedProxyUrl: '',
        outcome: null,
        rateLimitedDetected: false,
        needsMirrorRotation: true,
        failedHosts,
        status,
      };
    }

    const edgeState = this.getActiveEdgeBase(defaultApiBase, options?.config);
    for (let i = 0; i < Math.min(ranked.length, maxProbes); i++) {
      const cand = ranked[i];
      const host = extractMirrorHostFromUrl(cand.url);
      const label = classifyMirrorLabel(host, edgeState.viaCloudflare);

      emit({
        phase: failoverCount > 0 ? 'failover' : 'probing',
        activeMirrorLabel: label,
        mirrorHost: host,
        latencyMs: 0,
        failoverCount,
        viaCloudflare: edgeState.viaCloudflare,
        detail:
          failoverCount > 0
            ? `Failover #${failoverCount} • HEAD probing ${label}…`
            : `HEAD probing ${label}…`,
        updatedAt: Date.now(),
      });

      const outcome = await this.probeCandidateWithHead(
        cand.url,
        defaultApiBase,
        cand.uaKey || 'vr',
        options?.config,
        options?.timeoutMs ?? 2200,
        options?.fetchImpl ?? fetch,
      );

      if (outcome.ok) {
        const readyStatus = emit({
          phase: 'ready',
          activeMirrorLabel: outcome.mirrorLabel,
          mirrorHost: outcome.mirrorHost,
          latencyMs: outcome.latencyMs,
          failoverCount,
          viaCloudflare: outcome.viaCloudflare,
          edgeColo: outcome.edgeColo,
          detail:
            failoverCount > 0
              ? `${outcome.mirrorLabel} • ${outcome.latencyMs}ms (after failover)`
              : `${outcome.mirrorLabel} • ${outcome.latencyMs}ms`,
          updatedAt: Date.now(),
        });
        return {
          selected: cand,
          selectedProxyUrl: outcome.resolvedProxyUrl,
          outcome,
          rateLimitedDetected,
          needsMirrorRotation: false,
          failedHosts,
          status: readyStatus,
        };
      }

      if (outcome.rateLimited) rateLimitedDetected = true;
      if (outcome.mirrorHost && !failedHosts.includes(outcome.mirrorHost)) {
        failedHosts.push(outcome.mirrorHost);
      }
      failoverCount += 1;
    }

    const degradedStatus = emit({
      phase: rateLimitedDetected ? 'failover' : 'degraded',
      activeMirrorLabel: rateLimitedDetected ? 'Rotating Mirrors (429)' : 'Rotating Mirrors',
      mirrorHost: failedHosts[failedHosts.length - 1] || '',
      latencyMs: 0,
      failoverCount,
      viaCloudflare: edgeState.viaCloudflare,
      detail: rateLimitedDetected
        ? '429 rate-limit detected • Rotating to backup mirrors…'
        : 'Mirror probe failed • Rotating to backup mirrors…',
      updatedAt: Date.now(),
    });

    return {
      selected: null,
      selectedProxyUrl: '',
      outcome: null,
      rateLimitedDetected,
      needsMirrorRotation: true,
      failedHosts,
      status: degradedStatus,
    };
  }
}

export const webStreamHealthMonitor = new StreamMirrorHealthMonitor();
