import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Activity,
  CheckCircle2,
  CloudUpload,
  Download,
  Monitor,
  RefreshCw,
  RotateCcw,
  ShieldAlert,
  Smartphone,
  Trash2,
  Upload,
  Globe,
  Wrench,
} from 'lucide-react';
import {
  type AdminConfigBackupSnapshot,
  type FirebaseAdminConfig,
  type PlatformControlConfig,
  type PlatformControlsMap,
  createAdminConfigBackup,
  deleteAdminConfigBackup,
  exportAdminConfigJson,
  importAdminConfigJson,
  listAdminConfigBackups,
  normalizePlatformControls,
} from '../utils/firebaseAdmin';
import { type CloudflareEdgeConfig, webStreamHealthMonitor } from '../utils/cloudflareEdge';
import { clearAiProviderCooldowns, getAiCooldownSnapshot } from '../utils/zeroKeyAiClient';
import { ToggleSwitch } from './ToggleSwitch';

interface HealthEndpointRecord {
  key: string;
  kind: string;
  okCount: number;
  failCount: number;
  avgLatencyMs: number;
  coolingDown: boolean;
  cooldownRemainingSec: number;
  lastError: string;
}

interface HealthSnapshotPayload {
  ok: boolean;
  ts?: number;
  totals?: {
    piped: number;
    invidious: number;
    cobalt: number;
    trackedEndpoints: number;
    healthyEndpoints?: number;
    coolingDownEndpoints?: number;
    youtubeDataApiConfigured: boolean;
    youtubeCookieConfigured?: boolean;
    youtubeCookieAuthReady?: boolean;
    youtubeCookieExpired?: boolean;
    streamCacheEntries: number;
    feedCacheEntries: number;
  };
  endpoints?: HealthEndpointRecord[];
  health?: {
    totals?: HealthSnapshotPayload['totals'];
    endpoints?: HealthEndpointRecord[];
    sources?: HealthEndpointRecord[];
  };
}

export type WebDebugProbeStatus = 'pass' | 'warn' | 'error';

export interface WebFeatureDiagnosticItem {
  id: string;
  featureName: string;
  sourceModule: string;
  status: WebDebugProbeStatus;
  summary: string;
  errorDetail?: string;
  fixActionLabel: string;
  canAutoFix: boolean;
  latencyMs?: number;
}

export interface AdminHealthPanelProps {
  apiBase: string;
  cloudflareConfig?: CloudflareEdgeConfig;
  onCloudflareConfigChange?: (config: CloudflareEdgeConfig) => void;
  firebaseSynced?: boolean;
  failedDownloadsCount?: number;
  stalledDownloadsCount?: number;
  onRecoverStalledDownloads?: () => number;
  onRefreshFirebaseConfig?: () => Promise<boolean>;
  onStatusMessage?: (msg: string) => void;
}

export const AdminHealthPanel: React.FC<AdminHealthPanelProps> = ({
  apiBase,
  cloudflareConfig: _cloudflareConfig,
  onCloudflareConfigChange: _onCloudflareConfigChange,
  firebaseSynced = false,
  failedDownloadsCount = 0,
  stalledDownloadsCount = 0,
  onRecoverStalledDownloads,
  onRefreshFirebaseConfig,
  onStatusMessage,
}) => {
  const [snapshot, setSnapshot] = useState<HealthSnapshotPayload | null>(null);
  const [loading, setLoading] = useState(false);
  const [probing, setProbing] = useState(false);
  const [error, setError] = useState('');
  const [debugRunning, setDebugRunning] = useState(false);
  const [debugItems, setDebugItems] = useState<WebFeatureDiagnosticItem[]>([]);
  const [debugSummary, setDebugSummary] = useState('');
  const [fixFeedback, setFixFeedback] = useState('');
  const [fixFeedbackTone, setFixFeedbackTone] = useState<'ok' | 'warn'>('ok');

  const loadHealth = useCallback(
    async (withProbe: boolean): Promise<HealthSnapshotPayload | null> => {
      if (withProbe) setProbing(true);
      else setLoading(true);
      setError('');
      try {
        const base = apiBase.replace(/\/+$/, '');
        const url = `${base}/api/yt?action=health${withProbe ? '&probe=1' : ''}`;
        const res = await fetch(url, { headers: { Accept: 'application/json' } });
        if (!res.ok) throw new Error(`Health API returned HTTP ${res.status}`);
        const data = (await res.json()) as HealthSnapshotPayload;
        setSnapshot(data);
        return data;
      } catch (err) {
        setError(err instanceof Error ? err.message : 'Unable to fetch mirror health');
        return null;
      } finally {
        setLoading(false);
        setProbing(false);
      }
    },
    [apiBase],
  );

  const runLiveFeatureDebugger = useCallback(async (): Promise<{
    passCount: number;
    warnCount: number;
    errCount: number;
  }> => {
    setDebugRunning(true);
    setFixFeedback('');
    setFixFeedbackTone('ok');
    const base = apiBase.replace(/\/+$/, '');
    const results: WebFeatureDiagnosticItem[] = [];

    const healthPromise = (async (): Promise<{
      item: WebFeatureDiagnosticItem;
      payload: HealthSnapshotPayload | null;
    }> => {
      const t0 = Date.now();
      const payload = await loadHealth(true);
      const ms = Math.max(1, Date.now() - t0);
      if (!payload || !payload.ok) {
        const missingBaseHint = !base
          ? 'No Cloudflare Worker URL configured. Set activeWorkerUrl in app_config/endpoints or deploy Worker on the same origin.'
          : `Unable to reach ${base}/api/yt?action=health&probe=1.`;
        return {
          payload,
          item: {
            id: 'network_edge',
            featureName: 'Origin & Edge Relay',
            sourceModule: 'cloudflare-worker/worker.js • cloudflareEdge.ts',
            status: !base ? 'warn' : 'error',
            summary: !base
              ? `Cloudflare Worker URL not configured (${ms}ms)`
              : `Health probe failed (${ms}ms)`,
            errorDetail: missingBaseHint,
            fixActionLabel: 'Reset Relay Cooldowns',
            canAutoFix: true,
            latencyMs: ms,
          },
        };
      }
      const cooling = payload.totals?.coolingDownEndpoints ?? payload.health?.totals?.coolingDownEndpoints ?? 0;
      const healthy = payload.totals?.healthyEndpoints ?? payload.health?.totals?.healthyEndpoints ?? 0;
      return {
        payload,
        item: {
          id: 'network_edge',
          featureName: 'Origin & Edge Relay',
          sourceModule: 'cloudflare-worker/worker.js • cloudflareEdge.ts',
          status: cooling > 0 && healthy === 0 ? 'warn' : 'pass',
          summary: `${healthy} healthy endpoint(s), ${cooling} cooling down (${ms}ms)`,
          errorDetail: cooling > 0 ? `${cooling} upstream relay mirror(s) currently in cooldown.` : '',
          fixActionLabel: 'Reset Relay Cooldowns',
          canAutoFix: cooling > 0,
          latencyMs: ms,
        },
      };
    })();

    const streamsPromise = (async (): Promise<{
      ytItem: WebFeatureDiagnosticItem;
      mp3Item: WebFeatureDiagnosticItem;
    }> => {
      const t0 = Date.now();
      try {
        const res = await fetch(`${base}/api/yt?action=streams&v=dQw4w9WgXcQ`, {
          headers: { Accept: 'application/json' },
        });
        const ms = Math.max(1, Date.now() - t0);
        const data = (await res.json().catch(() => ({}))) as {
          ok?: boolean;
          error?: string;
          videoStreams?: unknown[];
          audioStreams?: unknown[];
          formats?: unknown[];
        };
        const videoCount = Array.isArray(data.videoStreams)
          ? data.videoStreams.length
          : Array.isArray(data.formats)
            ? data.formats.length
            : 0;
        const audioCount = Array.isArray(data.audioStreams) ? data.audioStreams.length : 0;
        const ytItem: WebFeatureDiagnosticItem =
          res.ok && (videoCount > 0 || audioCount > 0)
            ? {
                id: 'yt_streams',
                featureName: 'YouTube Search & Stream Extractor',
                sourceModule: 'api/yt.ts • cloudflare-worker/worker.js',
                status: 'pass',
                summary: `${videoCount} MP4 + ${audioCount} audio stream(s) extracted (${ms}ms)`,
                fixActionLabel: 'Reset Mirrors',
                canAutoFix: false,
                latencyMs: ms,
              }
            : {
                id: 'yt_streams',
                featureName: 'YouTube Search & Stream Extractor',
                sourceModule: 'api/yt.ts • cloudflare-worker/worker.js',
                status: res.status === 429 || res.status === 403 ? 'error' : 'warn',
                summary: `Stream extraction HTTP ${res.status} (${ms}ms)`,
                errorDetail: data.error || 'Zero playable MP4/audio candidates returned for probe video.',
                fixActionLabel: 'Reset Mirror Pool',
                canAutoFix: true,
                latencyMs: ms,
              };

        const hasAudioSupport = typeof Audio !== 'undefined';
        const mp3Item: WebFeatureDiagnosticItem =
          !hasAudioSupport
            ? {
                id: 'mp3_engine',
                featureName: 'MP3 & Background Audio Engine',
                sourceModule: 'web/src/App.tsx',
                status: 'error',
                summary: 'Browser HTMLAudioElement unavailable',
                errorDetail: 'window.Audio API is missing in this environment.',
                fixActionLabel: 'Check Audio',
                canAutoFix: false,
              }
            : audioCount === 0
              ? {
                  id: 'mp3_engine',
                  featureName: 'MP3 & Background Audio Engine',
                  sourceModule: 'web/src/App.tsx • api/yt.ts',
                  status: 'warn',
                  summary: 'No MP3 audio candidate resolved in probe',
                  errorDetail: 'Audio extraction returned 0 streams; reset mirror cooldowns and re-probe.',
                  fixActionLabel: 'Reset Audio Mirrors',
                  canAutoFix: true,
                }
              : {
                  id: 'mp3_engine',
                  featureName: 'MP3 & Background Audio Engine',
                  sourceModule: 'web/src/App.tsx',
                  status: 'pass',
                  summary: `${audioCount} audio stream(s) ready • MediaSession active`,
                  fixActionLabel: 'Reset Audio Mirrors',
                  canAutoFix: false,
                };
        return { ytItem, mp3Item };
      } catch (err) {
        const ms = Math.max(1, Date.now() - t0);
        const msg = err instanceof Error ? err.message : 'Stream probe request failed';
        return {
          ytItem: {
            id: 'yt_streams',
            featureName: 'YouTube Search & Stream Extractor',
            sourceModule: 'api/yt.ts • cloudflare-worker/worker.js',
            status: 'error',
            summary: `Stream probe error (${ms}ms)`,
            errorDetail: msg,
            fixActionLabel: 'Reset Mirror Pool',
            canAutoFix: true,
            latencyMs: ms,
          },
          mp3Item: {
            id: 'mp3_engine',
            featureName: 'MP3 & Background Audio Engine',
            sourceModule: 'web/src/App.tsx',
            status: 'warn',
            summary: 'Audio verification skipped due to stream error',
            errorDetail: msg,
            fixActionLabel: 'Reset Audio Mirrors',
            canAutoFix: true,
          },
        };
      }
    })();

    const aiPromise = (async (): Promise<WebFeatureDiagnosticItem> => {
      const cooling = getAiCooldownSnapshot();
      const t0 = Date.now();
      let reachNote = '';
      let reachOk = true;
      let status: WebDebugProbeStatus = cooling.length > 0 ? 'warn' : 'pass';
      if (base) {
        try {
          const probeRes = await fetch(`${base}/api/yt?action=health`, {
            headers: { Accept: 'application/json' },
            cache: 'no-store',
          });
          const rtt = Math.max(1, Date.now() - t0);
          reachOk = probeRes.ok;
          reachNote = `Relay HTTP ${probeRes.status} (${rtt}ms)`;
          if (!probeRes.ok) status = 'warn';
        } catch {
          reachOk = false;
          reachNote = 'Relay unreachable';
          status = 'warn';
        }
      } else {
        reachNote = 'Worker URL unset (local rotation only)';
      }
      const rttMs = Math.max(1, Date.now() - t0);
      return {
        id: 'ai_pool',
        featureName: 'Zero-Key & Cloud AI Pool',
        sourceModule: 'web/src/utils/zeroKeyAiClient.ts',
        status,
        summary:
          cooling.length > 0
            ? `${cooling.length} route(s) cooling down • ${reachNote}`
            : `0 active cooldowns • ${reachNote}`,
        errorDetail:
          cooling.length > 0
            ? cooling.map((c) => `${c.routeId} (${c.remainingSec}s)`).join(', ')
            : !reachOk
              ? 'Backend AI relay did not respond OK; direct fallback routes remain active.'
              : '',
        fixActionLabel: 'Clear AI Cooldowns',
        canAutoFix: cooling.length > 0,
        latencyMs: rttMs,
      };
    })();

    const blazefacePromise = (async (): Promise<WebFeatureDiagnosticItem> => {
      const t0 = Date.now();
      try {
        const [modelRes, wasmRes] = await Promise.all([
          fetch('/models/blaze_face_short_range.tflite', { method: 'HEAD' }),
          fetch('/mediapipe/wasm/vision_wasm_internal.js', { method: 'HEAD' }),
        ]);
        const ms = Math.max(1, Date.now() - t0);
        if (!modelRes.ok || !wasmRes.ok) {
          return {
            id: 'blazeface_tflite',
            featureName: 'BlazeFace TFLite & MediaPipe WASM',
            sourceModule: 'web/src/utils/faceBlurEngine.ts',
            status: 'error',
            summary: `Asset check failed (TFLite HTTP ${modelRes.status}, WASM HTTP ${wasmRes.status})`,
            errorDetail: 'Ensure /models/blaze_face_short_range.tflite and /mediapipe/wasm/ are served.',
            fixActionLabel: 'Re-Check Model',
            canAutoFix: true,
            latencyMs: ms,
          };
        }
        return {
          id: 'blazeface_tflite',
          featureName: 'BlazeFace TFLite & MediaPipe WASM',
          sourceModule: 'web/src/utils/faceBlurEngine.ts',
          status: 'pass',
          summary: `TFLite model & WASM runtime served HTTP 200 (${ms}ms)`,
          fixActionLabel: 'Re-Check Model',
          canAutoFix: false,
          latencyMs: ms,
        };
      } catch (err) {
        return {
          id: 'blazeface_tflite',
          featureName: 'BlazeFace TFLite & MediaPipe WASM',
          sourceModule: 'web/src/utils/faceBlurEngine.ts',
          status: 'error',
          summary: 'Failed to reach BlazeFace model assets',
          errorDetail: err instanceof Error ? err.message : 'Asset request failed',
          fixActionLabel: 'Re-Check Model',
          canAutoFix: true,
        };
      }
    })();

    const storagePromise = (async (): Promise<WebFeatureDiagnosticItem> => {
      const hasIdb = typeof indexedDB !== 'undefined';
      if (!hasIdb) {
        return {
          id: 'storage_sync',
          featureName: 'IndexedDB Storage & Firebase Sync',
          sourceModule: 'web/src/utils/downloadQueueEngine.ts • firebaseAdmin.ts',
          status: 'error',
          summary: 'IndexedDB unavailable in this browser context',
          errorDetail: 'Offline library and download resume require IndexedDB support.',
          fixActionLabel: 'Recover Queue',
          canAutoFix: false,
        };
      }
      if (failedDownloadsCount > 0 || stalledDownloadsCount > 0) {
        return {
          id: 'storage_sync',
          featureName: 'IndexedDB Storage & Firebase Sync',
          sourceModule: 'web/src/utils/downloadQueueEngine.ts',
          status: 'warn',
          summary: `${failedDownloadsCount} failed / ${stalledDownloadsCount} stalled download(s)`,
          errorDetail: 'Download queue has failed or stalled tasks; click Recover Queue to resume cleanly.',
          fixActionLabel: 'Recover Queue',
          canAutoFix: true,
        };
      }
      if (!firebaseSynced) {
        return {
          id: 'storage_sync',
          featureName: 'IndexedDB Storage & Firebase Sync',
          sourceModule: 'web/src/utils/firebaseAdmin.ts',
          status: 'warn',
          summary: 'Running on cached local Admin config',
          errorDetail: 'Live Firestore config not currently synced; click Re-Sync Firebase.',
          fixActionLabel: 'Re-Sync Firebase',
          canAutoFix: true,
        };
      }
      return {
        id: 'storage_sync',
        featureName: 'IndexedDB Storage & Firebase Sync',
        sourceModule: 'web/src/utils/downloadQueueEngine.ts • firebaseAdmin.ts',
        status: 'pass',
        summary: 'IndexedDB queue & live Firebase config healthy',
        fixActionLabel: 'Recover Queue',
        canAutoFix: false,
      };
    })();

    const [{ item: netItem }, { ytItem, mp3Item }, aiItem, bfItem, storageItem] = await Promise.all([
      healthPromise,
      streamsPromise,
      aiPromise,
      blazefacePromise,
      storagePromise,
    ]);

    const assembled = [netItem, ytItem, mp3Item, aiItem, bfItem, storageItem];
    const passCount = assembled.filter((i) => i.status === 'pass').length;
    const warnCount = assembled.filter((i) => i.status === 'warn').length;
    const errCount = assembled.filter((i) => i.status === 'error').length;
    setDebugItems(assembled);
    setDebugSummary(
      errCount === 0 && warnCount === 0
        ? `All ${passCount} web subsystems verified healthy.`
        : `${passCount} healthy • ${warnCount} warning(s) • ${errCount} error(s) — click Fix on affected items.`,
    );
    setDebugRunning(false);
    return { passCount, warnCount, errCount };
  }, [apiBase, failedDownloadsCount, firebaseSynced, loadHealth, stalledDownloadsCount]);

  const applyFixForIssue = useCallback(
    async (issueId: string, silent = false): Promise<string> => {
      const beforeIssues = debugItems.filter((d) => d.status !== 'pass').length;
      let note = '';
      if (issueId === 'network_edge' || issueId === 'yt_streams' || issueId === 'mp3_engine') {
        const cleared = webStreamHealthMonitor.clearAllCooldowns();
        const baseNote = apiBase.trim() ? '' : ' (Note: Cloudflare Worker URL is unset in app_config/endpoints.)';
        note = `Reset ${cleared} mirror/relay cooldown(s)${baseNote}.`;
      } else if (issueId === 'ai_pool') {
        const cleared = clearAiProviderCooldowns();
        note = `Cleared ${cleared} AI route cooldown(s).`;
      } else if (issueId === 'storage_sync') {
        const recovered = onRecoverStalledDownloads ? onRecoverStalledDownloads() : 0;
        const synced = onRefreshFirebaseConfig ? await onRefreshFirebaseConfig() : false;
        note = `Recovered ${recovered} queued task(s)${synced ? ' & re-synced Firebase' : ' (Firebase sync returned false)'}.`;
      } else if (issueId === 'blazeface_tflite') {
        try {
          const [modelRes, wasmRes] = await Promise.all([
            fetch('/models/blaze_face_short_range.tflite', { method: 'HEAD', cache: 'no-store' }),
            fetch('/mediapipe/wasm/vision_wasm_internal.js', { method: 'HEAD', cache: 'no-store' }),
          ]);
          note = `Live HEAD check: TFLite HTTP ${modelRes.status}, WASM HTTP ${wasmRes.status}.`;
        } catch (err) {
          note = `Asset check failed: ${err instanceof Error ? err.message : 'network error'}.`;
        }
      }
      if (!silent) {
        const counts = await runLiveFeatureDebugger();
        const afterIssues = counts.warnCount + counts.errCount;
        const resolved = Math.max(0, beforeIssues - afterIssues);
        const fullNote = `${note} Re-probed: resolved ${resolved}, ${afterIssues} remaining.`;
        setFixFeedbackTone(afterIssues === 0 ? 'ok' : 'warn');
        setFixFeedback(fullNote);
        onStatusMessage?.(fullNote);
        return fullNote;
      }
      return note;
    },
    [apiBase, debugItems, onRecoverStalledDownloads, onRefreshFirebaseConfig, onStatusMessage, runLiveFeatureDebugger],
  );

  const handleAutoFixAll = useCallback(async () => {
    const beforeIssues = debugItems.filter((d) => d.status !== 'pass').length;
    const fixable = debugItems.filter((d) => d.status !== 'pass' && d.canAutoFix);
    if (fixable.length === 0) {
      await applyFixForIssue('network_edge', true);
      await applyFixForIssue('ai_pool', true);
    } else {
      for (const item of fixable) {
        await applyFixForIssue(item.id, true);
      }
    }
    const counts = await runLiveFeatureDebugger();
    const afterIssues = counts.warnCount + counts.errCount;
    const resolved = Math.max(0, beforeIssues - afterIssues);
    const summaryMsg =
      afterIssues === 0
        ? `All ${counts.passCount} web subsystems healthy after re-probe.`
        : `Ran ${Math.max(1, fixable.length)} fix action(s): resolved ${resolved}, ${afterIssues} still need attention.`;
    setFixFeedbackTone(afterIssues === 0 ? 'ok' : 'warn');
    setFixFeedback(summaryMsg);
    onStatusMessage?.(summaryMsg);
  }, [applyFixForIssue, debugItems, onStatusMessage, runLiveFeatureDebugger]);

  const handleFixMirror = useCallback(
    async (mirrorKey: string) => {
      webStreamHealthMonitor.clearMirrorCooldown(mirrorKey);
      const msg = `Reset cooldown for mirror ${mirrorKey} and re-probing…`;
      setFixFeedback(msg);
      onStatusMessage?.(msg);
      await loadHealth(true);
    },
    [loadHealth, onStatusMessage],
  );

  useEffect(() => {
    void loadHealth(false);
  }, [loadHealth]);

  const totals = snapshot?.totals ?? snapshot?.health?.totals;
  const endpoints =
    snapshot?.endpoints ?? snapshot?.health?.endpoints ?? snapshot?.health?.sources ?? [];

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
      <div
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          flexWrap: 'wrap',
          gap: 8,
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
          <Activity size={16} color="#22D3EE" />
          <strong style={{ fontSize: 13 }}>Live Mirror Health &amp; Stream Diagnostics</strong>
        </div>
        <div style={{ display: 'flex', gap: 8 }}>
          <button
            type="button"
            className="btn-secondary"
            disabled={loading || probing}
            onClick={() => void loadHealth(false)}
            style={{ fontSize: 11, padding: '6px 10px' }}
          >
            <RefreshCw size={12} /> {loading ? 'Refreshing…' : 'Refresh Stats'}
          </button>
          <button
            type="button"
            className="btn-primary"
            disabled={loading || probing}
            onClick={() => void loadHealth(true)}
            style={{ fontSize: 11, padding: '6px 10px' }}
          >
            <Activity size={12} /> {probing ? 'Probing Mirrors…' : 'Live Probe'}
          </button>
        </div>
      </div>

      {/* Cloudflare Edge relay operates silently in the background when configured; UI card is intentionally hidden. */}

      {/* YouTube Cookie Auth Health Indicator (boolean secret status only — never exposes cookie values) */}
      {totals && (
        <div
          data-testid="admin-cookie-health-pill"
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            flexWrap: 'wrap',
            gap: 8,
            padding: '8px 12px',
            borderRadius: 12,
            background: totals.youtubeCookieExpired
              ? 'rgba(245,158,11,0.12)'
              : totals.youtubeCookieAuthReady
                ? 'rgba(16,185,129,0.10)'
                : 'rgba(255,255,255,0.03)',
            border: `1px solid ${
              totals.youtubeCookieExpired
                ? 'rgba(245,158,11,0.4)'
                : totals.youtubeCookieAuthReady
                  ? 'rgba(16,185,129,0.35)'
                  : 'rgba(255,255,255,0.10)'
            }`,
            fontSize: 12,
          }}
        >
          <span style={{ fontWeight: 600 }}>YouTube Cookie Auth (Bot Bypass)</span>
          <span
            style={{
              fontWeight: 700,
              color: totals.youtubeCookieExpired
                ? '#F59E0B'
                : totals.youtubeCookieAuthReady
                  ? '#10B981'
                  : 'rgba(255,255,255,0.65)',
            }}
          >
            {totals.youtubeCookieExpired
              ? 'Expired — Refresh Server Secret'
              : totals.youtubeCookieAuthReady
                ? 'Active • SAPISIDHASH Ready'
                : totals.youtubeCookieConfigured
                  ? 'Configured (Consent Only)'
                  : 'Not Configured'}
          </span>
        </div>
      )}

      {/* Live Feature & Code Debugger with 1-click Fix */}
      <div
        data-testid="admin-live-debugger-card"
        style={{
          padding: 12,
          borderRadius: 14,
          background: 'rgba(255,255,255,0.03)',
          border: '1px solid rgba(34,211,238,0.28)',
          display: 'flex',
          flexDirection: 'column',
          gap: 10,
        }}
      >
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            flexWrap: 'wrap',
            gap: 8,
          }}
        >
          <div>
            <div style={{ fontSize: 13, fontWeight: 700, color: '#F8FAFC' }}>
              Live Feature &amp; Code Debugger
            </div>
            <div style={{ fontSize: 11, color: '#94A3B8' }}>
              {debugSummary || 'Probes internet routes, YouTube extractor, MP3 audio, AI pool, BlazeFace WASM, and queue state.'}
            </div>
          </div>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            <button
              type="button"
              data-testid="admin-run-live-debug-btn"
              className="btn-primary"
              disabled={debugRunning}
              onClick={() => void runLiveFeatureDebugger()}
              style={{ fontSize: 11, padding: '6px 12px' }}
            >
              <Activity size={12} /> {debugRunning ? 'Probing Live…' : 'Run Live Debug Probe'}
            </button>
            {debugItems.some((d) => d.status !== 'pass' && d.canAutoFix) && (
              <button
                type="button"
                data-testid="admin-auto-fix-all-btn"
                className="btn-secondary"
                disabled={debugRunning}
                onClick={() => void handleAutoFixAll()}
                style={{ fontSize: 11, padding: '6px 12px' }}
              >
                <Wrench size={12} /> Auto-Fix All
              </button>
            )}
          </div>
        </div>

        {fixFeedback && (
          <div
            data-testid="admin-fix-feedback"
            style={{
              padding: '7px 10px',
              borderRadius: 10,
              background:
                fixFeedbackTone === 'ok' ? 'rgba(34,197,94,0.12)' : 'rgba(245,158,11,0.12)',
              border:
                fixFeedbackTone === 'ok'
                  ? '1px solid rgba(34,197,94,0.32)'
                  : '1px solid rgba(245,158,11,0.4)',
              color: fixFeedbackTone === 'ok' ? '#86EFAC' : '#FCD34D',
              fontSize: 11,
            }}
          >
            {fixFeedback}
          </div>
        )}

        {debugItems.length > 0 && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            {debugItems.map((diag) => {
              const isPass = diag.status === 'pass';
              const isErr = diag.status === 'error';
              return (
                <div
                  key={diag.id}
                  data-testid={`admin-debug-item-${diag.id}`}
                  style={{
                    padding: '9px 11px',
                    borderRadius: 10,
                    background: 'rgba(15,23,42,0.55)',
                    border: isPass
                      ? '1px solid rgba(34,197,94,0.3)'
                      : isErr
                        ? '1px solid rgba(239,68,68,0.45)'
                        : '1px solid rgba(245,158,11,0.45)',
                    display: 'flex',
                    flexDirection: 'column',
                    gap: 4,
                  }}
                >
                  <div
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'space-between',
                      gap: 8,
                    }}
                  >
                    <div>
                      <div style={{ fontSize: 12, fontWeight: 700, color: '#F8FAFC' }}>
                        {diag.featureName}
                      </div>
                      <div style={{ fontSize: 10, fontFamily: 'monospace', color: '#38BDF8' }}>
                        {diag.sourceModule}
                      </div>
                    </div>
                    <span
                      style={{
                        padding: '2px 8px',
                        borderRadius: 999,
                        fontSize: 10,
                        fontWeight: 700,
                        background: isPass
                          ? 'rgba(34,197,94,0.16)'
                          : isErr
                            ? 'rgba(239,68,68,0.18)'
                            : 'rgba(245,158,11,0.18)',
                        color: isPass ? '#4ADE80' : isErr ? '#FCA5A5' : '#FBBF24',
                      }}
                    >
                      {diag.status.toUpperCase()}
                    </span>
                  </div>
                  <div style={{ fontSize: 11, color: '#E2E8F0' }}>{diag.summary}</div>
                  {diag.errorDetail && (
                    <div style={{ fontSize: 11, color: '#FCA5A5' }}>{diag.errorDetail}</div>
                  )}
                  {diag.status !== 'pass' && diag.canAutoFix && (
                    <div style={{ marginTop: 4 }}>
                      <button
                        type="button"
                        data-testid={`admin-fix-issue-${diag.id}`}
                        className="btn-primary"
                        disabled={debugRunning}
                        onClick={() => void applyFixForIssue(diag.id)}
                        style={{ fontSize: 11, padding: '5px 10px' }}
                      >
                        <Wrench size={12} /> {diag.fixActionLabel}
                      </button>
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>

      {error && (
        <div
          style={{
            padding: '8px 10px',
            borderRadius: 10,
            background: 'rgba(239,68,68,0.14)',
            border: '1px solid rgba(239,68,68,0.35)',
            color: '#FCA5A5',
            fontSize: 12,
          }}
        >
          {error}
        </div>
      )}

      {totals && (
        <div
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(120px, 1fr))',
            gap: 8,
          }}
        >
          {[
            { label: 'Piped Mirrors', value: String(totals.piped), color: '#22D3EE' },
            { label: 'Invidious Mirrors', value: String(totals.invidious), color: '#A855F7' },
            { label: 'Cobalt v10 Mirrors', value: String(totals.cobalt), color: '#F59E0B' },
            { label: 'Stream Cache', value: String(totals.streamCacheEntries), color: '#22C55E' },
            { label: 'Feed Cache', value: String(totals.feedCacheEntries), color: '#38BDF8' },
            {
              label: 'YouTube API v3',
              value: totals.youtubeDataApiConfigured ? 'Active' : 'Innertube Mode',
              color: totals.youtubeDataApiConfigured ? '#22C55E' : '#94A3B8',
            },
          ].map((stat) => (
            <div
              key={stat.label}
              style={{
                padding: '10px 12px',
                borderRadius: 12,
                background: 'rgba(255,255,255,0.03)',
                border: '1px solid rgba(255,255,255,0.08)',
              }}
            >
              <div style={{ fontSize: 10, color: '#94A3B8', textTransform: 'uppercase' }}>
                {stat.label}
              </div>
              <div style={{ fontSize: 16, fontWeight: 700, color: stat.color, marginTop: 2 }}>
                {stat.value}
              </div>
            </div>
          ))}
        </div>
      )}

      <div
        style={{
          display: 'flex',
          flexDirection: 'column',
          gap: 6,
          maxHeight: 280,
          overflowY: 'auto',
          paddingRight: 4,
        }}
      >
        {endpoints.length === 0 ? (
          <div style={{ fontSize: 12, color: '#94A3B8', padding: '12px 4px' }}>
            No mirror telemetry recorded yet. Click <strong>Live Probe</strong> or play a stream to
            populate live latency and cooldown rankings.
          </div>
        ) : (
          endpoints.map((ep) => (
            <div
              key={`${ep.kind}_${ep.key}`}
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: 8,
                padding: '8px 10px',
                borderRadius: 10,
                background: 'rgba(255,255,255,0.025)',
                border: ep.coolingDown
                  ? '1px solid rgba(245,158,11,0.38)'
                  : '1px solid rgba(255,255,255,0.08)',
                fontSize: 11,
              }}
            >
              <div style={{ minWidth: 0, flex: 1 }}>
                <div
                  style={{
                    fontWeight: 600,
                    color: '#F8FAFC',
                    overflow: 'hidden',
                    textOverflow: 'ellipsis',
                    whiteSpace: 'nowrap',
                  }}
                >
                  [{ep.kind}] {ep.key}
                </div>
                {ep.lastError && (
                  <div style={{ fontSize: 10, color: '#FCA5A5', marginTop: 2 }}>
                    Last error: {ep.lastError}
                  </div>
                )}
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexShrink: 0 }}>
                <span style={{ color: '#4ADE80' }}>OK {ep.okCount}</span>
                <span style={{ color: '#F87171' }}>Fail {ep.failCount}</span>
                <span style={{ color: '#94A3B8' }}>{ep.avgLatencyMs}ms</span>
                {ep.coolingDown ? (
                  <span
                    style={{
                      padding: '2px 7px',
                      borderRadius: 999,
                      background: 'rgba(245,158,11,0.18)',
                      color: '#FBBF24',
                      fontWeight: 600,
                    }}
                  >
                    Cooldown {ep.cooldownRemainingSec}s
                  </span>
                ) : (
                  <span
                    style={{
                      padding: '2px 7px',
                      borderRadius: 999,
                      background: 'rgba(34,197,94,0.16)',
                      color: '#4ADE80',
                      fontWeight: 600,
                    }}
                  >
                    Healthy
                  </span>
                )}
                {(ep.coolingDown || ep.failCount > ep.okCount) && (
                  <button
                    type="button"
                    data-testid={`admin-fix-mirror-${ep.key}`}
                    className="btn-secondary"
                    disabled={loading || probing}
                    onClick={() => void handleFixMirror(ep.key)}
                    style={{ fontSize: 10, padding: '3px 8px' }}
                  >
                    Fix
                  </button>
                )}
              </div>
            </div>
          ))
        )}
      </div>
    </div>
  );
};

export interface AdminPlatformsPanelProps {
  draft: FirebaseAdminConfig;
  onUpdatePlatform: (
    platform: keyof PlatformControlsMap,
    patch: Partial<PlatformControlConfig>,
  ) => void;
}

export const AdminPlatformsPanel: React.FC<AdminPlatformsPanelProps> = ({
  draft,
  onUpdatePlatform,
}) => {
  const controls = normalizePlatformControls(draft.platformControls);
  const cards: Array<{
    key: keyof PlatformControlsMap;
    title: string;
    subtitle: string;
    icon: React.ReactNode;
    accent: string;
  }> = [
    {
      key: 'web',
      title: 'Web App (Browser)',
      subtitle: 'Cloudflare Workers web deployment & mobile browser clients',
      icon: <Globe size={16} color="#22D3EE" />,
      accent: '#22D3EE',
    },
    {
      key: 'androidApk',
      title: 'Android APK',
      subtitle: 'Native Jetpack Compose Android app',
      icon: <Smartphone size={16} color="#22C55E" />,
      accent: '#22C55E',
    },
    {
      key: 'windowsExe',
      title: 'Windows Desktop (EXE)',
      subtitle: 'Electron Windows installer & portable desktop app',
      icon: <Monitor size={16} color="#A855F7" />,
      accent: '#A855F7',
    },
  ];

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
      <div style={{ fontSize: 12, color: '#94A3B8' }}>
        Per-platform kill switches sync in real time via Firestore. Click{' '}
        <strong>Publish Live to All Devices</strong> below to push changes.
      </div>
      {cards.map((card) => {
        const entry = controls[card.key];
        return (
          <div
            key={card.key}
            style={{
              padding: 12,
              borderRadius: 14,
              background: 'rgba(255,255,255,0.03)',
              border: `1px solid ${entry.enabled ? 'rgba(255,255,255,0.1)' : 'rgba(239,68,68,0.45)'}`,
              display: 'flex',
              flexDirection: 'column',
              gap: 10,
            }}
          >
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                {card.icon}
                <div>
                  <div style={{ fontSize: 13, fontWeight: 700, color: '#F8FAFC' }}>{card.title}</div>
                  <div style={{ fontSize: 11, color: '#94A3B8' }}>{card.subtitle}</div>
                </div>
              </div>
              <ToggleSwitch
                checked={entry.enabled}
                onChange={(checked) => onUpdatePlatform(card.key, { enabled: checked })}
                label={entry.enabled ? 'Online' : 'Paused'}
                compact
              />
            </div>

            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 10 }}>
              <ToggleSwitch
                checked={entry.mp4Enabled}
                onChange={(checked) => onUpdatePlatform(card.key, { mp4Enabled: checked })}
                label="MP4 Video"
                compact
              />
              <ToggleSwitch
                checked={entry.mp3Enabled}
                onChange={(checked) => onUpdatePlatform(card.key, { mp3Enabled: checked })}
                label="MP3 Audio"
                compact
              />
              <ToggleSwitch
                checked={entry.downloadsEnabled}
                onChange={(checked) => onUpdatePlatform(card.key, { downloadsEnabled: checked })}
                label="Offline Downloads"
                compact
              />
            </div>

            {!entry.enabled && (
              <input
                type="text"
                value={entry.maintenanceMessage}
                onChange={(e) =>
                  onUpdatePlatform(card.key, { maintenanceMessage: e.target.value.slice(0, 300) })
                }
                placeholder={`Optional pause notice shown on ${card.title}…`}
                className="input-dark"
                style={{ fontSize: 12 }}
              />
            )}
          </div>
        );
      })}
    </div>
  );
};

export interface AdminBackupsPanelProps {
  draft: FirebaseAdminConfig;
  isDesktopApp: boolean;
  onRestoreDraft: (restored: FirebaseAdminConfig, sourceLabel: string) => void;
}

export const AdminBackupsPanel: React.FC<AdminBackupsPanelProps> = ({
  draft,
  isDesktopApp,
  onRestoreDraft,
}) => {
  const [backups, setBackups] = useState<AdminConfigBackupSnapshot[]>([]);
  const [label, setLabel] = useState('');
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [statusMsg, setStatusMsg] = useState('');
  const [errorMsg, setErrorMsg] = useState('');
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const loadBackups = useCallback(async () => {
    setLoading(true);
    setErrorMsg('');
    try {
      const items = await listAdminConfigBackups(25);
      setBackups(items);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Unable to load Cloud backups');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadBackups();
  }, [loadBackups]);

  const handleCreateCloudBackup = async () => {
    setSaving(true);
    setErrorMsg('');
    setStatusMsg('');
    try {
      const created = await createAdminConfigBackup(
        draft,
        label,
        isDesktopApp ? 'windows_exe' : 'web',
      );
      setLabel('');
      setBackups((prev) => [created, ...prev]);
      setStatusMsg(`Cloud snapshot "${created.label}" saved securely to Firestore.`);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Cloud backup failed');
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteCloudBackup = async (id: string) => {
    setErrorMsg('');
    try {
      await deleteAdminConfigBackup(id);
      setBackups((prev) => prev.filter((item) => item.id !== id));
      setStatusMsg('Cloud snapshot removed.');
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Failed to delete snapshot');
    }
  };

  const handleExportLocalJson = () => {
    try {
      const json = exportAdminConfigJson(draft);
      const blob = new Blob([json], { type: 'application/json;charset=utf-8' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `tricka4if-admin-backup-${new Date().toISOString().slice(0, 10)}.json`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      setStatusMsg('Sanitized JSON backup downloaded (password hashes stripped).');
      setErrorMsg('');
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Export failed');
    }
  };

  const handleImportLocalFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setErrorMsg('');
    setStatusMsg('');
    try {
      const text = await file.text();
      const restored = importAdminConfigJson(draft, text);
      onRestoreDraft(restored, `Local JSON (${file.name})`);
      setStatusMsg(`Loaded "${file.name}" into draft. Click Publish Live to apply globally.`);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Invalid JSON backup file');
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
      <div
        style={{
          padding: 12,
          borderRadius: 14,
          background: 'rgba(34,211,238,0.06)',
          border: '1px solid rgba(34,211,238,0.22)',
          display: 'flex',
          flexDirection: 'column',
          gap: 10,
        }}
      >
        <div style={{ fontSize: 13, fontWeight: 700, color: '#E2E8F0' }}>
          Dual Backup Engine (Cloud Firestore + Local JSON)
        </div>
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          <input
            type="text"
            value={label}
            onChange={(e) => setLabel(e.target.value.slice(0, 120))}
            placeholder="Snapshot label"
            className="input-dark"
            style={{ flex: 1, minWidth: 180, fontSize: 12 }}
          />
          <button
            type="button"
            className="btn-primary"
            disabled={saving}
            onClick={() => void handleCreateCloudBackup()}
            style={{ fontSize: 12, padding: '8px 12px' }}
          >
            <CloudUpload size={14} /> {saving ? 'Saving…' : 'Save Cloud Backup'}
          </button>
        </div>

        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          <button
            type="button"
            className="btn-secondary"
            onClick={handleExportLocalJson}
            style={{ fontSize: 12, padding: '7px 12px' }}
          >
            <Download size={13} /> Export JSON File
          </button>
          <button
            type="button"
            className="btn-secondary"
            onClick={() => fileInputRef.current?.click()}
            style={{ fontSize: 12, padding: '7px 12px' }}
          >
            <Upload size={13} /> Import JSON File
          </button>
          <button
            type="button"
            className="btn-secondary"
            disabled={loading}
            onClick={() => void loadBackups()}
            style={{ fontSize: 12, padding: '7px 12px' }}
          >
            <RefreshCw size={13} /> {loading ? 'Loading…' : 'Refresh List'}
          </button>
          <input
            ref={fileInputRef}
            type="file"
            accept="application/json,.json"
            onChange={(e) => void handleImportLocalFile(e)}
            style={{ display: 'none' }}
          />
        </div>
      </div>

      {statusMsg && (
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: 6,
            padding: '8px 10px',
            borderRadius: 10,
            background: 'rgba(34,197,94,0.14)',
            border: '1px solid rgba(34,197,94,0.35)',
            color: '#86EFAC',
            fontSize: 12,
          }}
        >
          <CheckCircle2 size={14} /> {statusMsg}
        </div>
      )}

      {errorMsg && (
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: 6,
            padding: '8px 10px',
            borderRadius: 10,
            background: 'rgba(239,68,68,0.14)',
            border: '1px solid rgba(239,68,68,0.35)',
            color: '#FCA5A5',
            fontSize: 12,
          }}
        >
          <ShieldAlert size={14} /> {errorMsg}
        </div>
      )}

      <div
        style={{
          display: 'flex',
          flexDirection: 'column',
          gap: 8,
          maxHeight: 260,
          overflowY: 'auto',
          paddingRight: 4,
        }}
      >
        {backups.length === 0 ? (
          <div style={{ fontSize: 12, color: '#94A3B8', padding: '10px 4px' }}>
            No Firestore snapshots saved yet. Click <strong>Save Cloud Backup</strong> above to
            create your first 1-click restore point.
          </div>
        ) : (
          backups.map((b) => (
            <div
              key={b.id}
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: 8,
                padding: '9px 11px',
                borderRadius: 12,
                background: 'rgba(255,255,255,0.03)',
                border: '1px solid rgba(255,255,255,0.08)',
              }}
            >
              <div style={{ minWidth: 0, flex: 1 }}>
                <div style={{ fontSize: 12, fontWeight: 700, color: '#F8FAFC' }}>{b.label}</div>
                <div style={{ fontSize: 10, color: '#94A3B8', marginTop: 2 }}>
                  {b.platform.toUpperCase()} • {b.createdByEmail || 'Admin'} •{' '}
                  {b.createdAtMs ? new Date(b.createdAtMs).toLocaleString() : 'Just now'}
                </div>
              </div>
              <div style={{ display: 'flex', gap: 6, flexShrink: 0 }}>
                <button
                  type="button"
                  className="btn-secondary"
                  style={{ fontSize: 11, padding: '5px 9px' }}
                  onClick={() => {
                    try {
                      const restored = importAdminConfigJson(draft, b.configJson);
                      onRestoreDraft(restored, b.label);
                      setStatusMsg(
                        `Restored "${b.label}" into draft. Click Publish Live to deploy.`,
                      );
                      setErrorMsg('');
                    } catch (err) {
                      setErrorMsg(
                        err instanceof Error ? err.message : 'Backup JSON failed validation',
                      );
                    }
                  }}
                >
                  <RotateCcw size={12} /> Restore
                </button>
                <button
                  type="button"
                  className="btn-secondary"
                  style={{ fontSize: 11, padding: '5px 8px', color: '#FCA5A5' }}
                  onClick={() => void handleDeleteCloudBackup(b.id)}
                  title="Delete snapshot"
                >
                  <Trash2 size={12} />
                </button>
              </div>
            </div>
          ))
        )}
      </div>
    </div>
  );
};
