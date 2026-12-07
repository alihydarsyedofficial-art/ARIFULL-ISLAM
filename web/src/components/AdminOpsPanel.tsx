import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Activity,
  ArrowUp,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  CloudUpload,
  Download,
  ExternalLink,
  Monitor,
  Plus,
  RefreshCw,
  Rocket,
  RotateCcw,
  ShieldAlert,
  Smartphone,
  Trash2,
  Upload,
  Globe,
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
import {
  CLOUDFLARE_DASHBOARD_WORKERS_URL,
  CLOUDFLARE_ONE_CLICK_DEPLOY_URL,
  type CloudflareEdgeConfig,
  type CloudflareWorkerProbeResult,
  loadCloudflareEdgeConfig,
  probeAllCloudflareWorkers,
  sanitizeBackupWorkerUrls,
  sanitizeCloudflareWorkerUrl,
  saveCloudflareEdgeConfig,
  testCloudflareEdgeRelay,
} from '../utils/cloudflareEdge';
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

export interface AdminHealthPanelProps {
  apiBase: string;
  cloudflareConfig?: CloudflareEdgeConfig;
  onCloudflareConfigChange?: (config: CloudflareEdgeConfig) => void;
}

export const AdminHealthPanel: React.FC<AdminHealthPanelProps> = ({
  apiBase,
  cloudflareConfig,
  onCloudflareConfigChange,
}) => {
  const [snapshot, setSnapshot] = useState<HealthSnapshotPayload | null>(null);
  const [loading, setLoading] = useState(false);
  const [probing, setProbing] = useState(false);
  const [error, setError] = useState('');
  const initialCf = cloudflareConfig ?? loadCloudflareEdgeConfig();
  const [cfConfig, setCfConfig] = useState<CloudflareEdgeConfig>(initialCf);
  const [cfUrlDraft, setCfUrlDraft] = useState(initialCf.workerUrl);
  const [cfBackupsDraft, setCfBackupsDraft] = useState<string[]>(initialCf.backupWorkerUrls ?? []);
  const [backupInput, setBackupInput] = useState('');
  const [guideOpen, setGuideOpen] = useState(!initialCf.workerUrl);
  const [cfProbing, setCfProbing] = useState(false);
  const [probingUrl, setProbingUrl] = useState<string | null>(null);
  const [probeMap, setProbeMap] = useState<Record<string, CloudflareWorkerProbeResult>>({});
  const [cfFeedback, setCfFeedback] = useState<{ ok: boolean; text: string } | null>(null);

  useEffect(() => {
    if (!cloudflareConfig) return;
    setCfConfig(cloudflareConfig);
    setCfUrlDraft(cloudflareConfig.workerUrl);
    setCfBackupsDraft(cloudflareConfig.backupWorkerUrls ?? []);
  }, [cloudflareConfig?.workerUrl, cloudflareConfig?.enabled, (cloudflareConfig?.backupWorkerUrls || []).join('|')]);

  const commitCloudflarePool = (
    nextEnabled: boolean,
    rawPrimary: string,
    rawBackups: string[],
    customMessage?: string,
  ) => {
    const cleanUrl = sanitizeCloudflareWorkerUrl(rawPrimary);
    if (rawPrimary.trim() && !cleanUrl) {
      setCfFeedback({
        ok: false,
        text: 'Enter a valid public HTTPS Cloudflare Worker URL (e.g. https://trick-a4if-edge.yourname.workers.dev).',
      });
      return;
    }
    const cleanBackups = sanitizeBackupWorkerUrls(rawBackups, cleanUrl);
    const saved = saveCloudflareEdgeConfig({
      enabled: nextEnabled && Boolean(cleanUrl || cleanBackups.length > 0),
      workerUrl: cleanUrl,
      backupWorkerUrls: cleanBackups,
    });
    setCfConfig(saved);
    setCfUrlDraft(saved.workerUrl);
    setCfBackupsDraft(saved.backupWorkerUrls ?? []);
    onCloudflareConfigChange?.(saved);
    const total = (saved.workerUrl ? 1 : 0) + (saved.backupWorkerUrls?.length ?? 0);
    setCfFeedback({
      ok: true,
      text:
        customMessage ||
        (saved.enabled
          ? `Cloudflare Edge Pool active (${total} worker${total > 1 ? 's' : ''}). Click Publish to sync Android & Web.`
          : total > 0
            ? 'Cloudflare Worker pool saved (relay paused).'
            : 'Cloudflare Edge Relay cleared; using primary Vercel CDN.'),
    });
  };

  const handleAddBackupWorker = () => {
    const clean = sanitizeCloudflareWorkerUrl(backupInput);
    const cleanPrimary = sanitizeCloudflareWorkerUrl(cfUrlDraft);
    if (!clean) {
      setCfFeedback({ ok: false, text: 'Backup Worker URL must be a valid public https:// URL.' });
      return;
    }
    if (
      clean.toLowerCase() === cleanPrimary.toLowerCase() ||
      cfBackupsDraft.some((u) => u.toLowerCase() === clean.toLowerCase())
    ) {
      setCfFeedback({ ok: false, text: 'This Worker URL is already in your edge pool.' });
      return;
    }
    if (cfBackupsDraft.length >= 5) {
      setCfFeedback({ ok: false, text: 'Maximum 5 backup Cloudflare Workers allowed.' });
      return;
    }
    const nextBackups = [...cfBackupsDraft, clean];
    setBackupInput('');
    commitCloudflarePool(
      cfConfig.enabled || Boolean(cleanPrimary),
      cfUrlDraft,
      nextBackups,
      `Added Backup #${nextBackups.length} to automatic failover pool.`,
    );
  };

  const handlePromoteBackup = (targetUrl: string) => {
    const prevPrimary = sanitizeCloudflareWorkerUrl(cfUrlDraft);
    const remaining = cfBackupsDraft.filter((u) => u.toLowerCase() !== targetUrl.toLowerCase());
    const nextBackups = prevPrimary ? [prevPrimary, ...remaining].slice(0, 5) : remaining;
    commitCloudflarePool(true, targetUrl, nextBackups, `Promoted ${targetUrl.replace(/^https:\/\//, '')} to Primary.`);
  };

  const handleRemoveBackup = (targetUrl: string) => {
    const nextBackups = cfBackupsDraft.filter((u) => u.toLowerCase() !== targetUrl.toLowerCase());
    setProbeMap((prev) => {
      const copy = { ...prev };
      delete copy[targetUrl];
      return copy;
    });
    commitCloudflarePool(cfConfig.enabled, cfUrlDraft, nextBackups, 'Removed backup worker from pool.');
  };

  const handleTestSingleWorker = async (url: string) => {
    setProbingUrl(url);
    const res = await testCloudflareEdgeRelay(url);
    setProbeMap((prev) => ({ ...prev, [res.url || url]: res }));
    setProbingUrl(null);
  };

  const handleTestAllWorkers = async () => {
    const urls = Array.from(
      new Set([cfUrlDraft.trim() || cfConfig.workerUrl, ...cfBackupsDraft].filter(Boolean)),
    );
    if (!urls.length) return;
    setCfProbing(true);
    setCfFeedback(null);
    const results = await probeAllCloudflareWorkers(urls);
    const nextMap: Record<string, CloudflareWorkerProbeResult> = { ...probeMap };
    results.forEach((r) => {
      nextMap[r.url || sanitizeCloudflareWorkerUrl(r.url)] = r;
    });
    setProbeMap(nextMap);
    setCfProbing(false);
    const online = results.filter((r) => r.ok);
    const fastest = [...online].sort((a, b) => a.latencyMs - b.latencyMs)[0];
    if (online.length > 0) {
      setCfFeedback({
        ok: true,
        text: `${online.length}/${results.length} Worker(s) Online • Fastest ${fastest.latencyMs}ms${fastest.colo ? ` • POP ${fastest.colo}` : ''}${fastest.version ? ` • v${fastest.version}` : ''}`,
      });
    } else {
      const first = results[0];
      setCfFeedback({
        ok: false,
        text: `${first?.error || 'All Cloudflare Workers unreachable'}${first?.latencyMs ? ` (${first.latencyMs}ms)` : ''}`,
      });
    }
  };

  const loadHealth = useCallback(
    async (withProbe: boolean) => {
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
      } catch (err) {
        setError(err instanceof Error ? err.message : 'Unable to fetch mirror health');
      } finally {
        setLoading(false);
        setProbing(false);
      }
    },
    [apiBase],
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

      {/* Free Cloudflare Edge Acceleration Card (1-Click Deploy + Multi-Worker Failover) */}
      <div
        style={{
          padding: '14px',
          borderRadius: 14,
          background: cfConfig.enabled
            ? 'rgba(34,211,238,0.08)'
            : 'rgba(15,23,42,0.55)',
          border: cfConfig.enabled
            ? '1px solid rgba(34,211,238,0.42)'
            : '1px solid rgba(255,255,255,0.12)',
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
          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <Globe size={16} color="#22D3EE" />
            <div>
              <strong style={{ fontSize: 13 }}>
                Cloudflare Free Edge Relay &amp; Multi-Worker Failover
              </strong>
              <div style={{ fontSize: 10.5, color: '#94A3B8' }}>
                {(() => {
                  const total =
                    (sanitizeCloudflareWorkerUrl(cfUrlDraft) ? 1 : 0) + cfBackupsDraft.length;
                  return total > 0
                    ? `${total} worker${total > 1 ? 's' : ''} configured • up to ${total * 100}k free req/day`
                    : 'Not connected yet • 100k free req/day per Cloudflare Worker';
                })()}
              </div>
            </div>
          </div>
          <ToggleSwitch
            checked={cfConfig.enabled}
            onChange={(checked) => commitCloudflarePool(checked, cfUrlDraft, cfBackupsDraft)}
            label={cfConfig.enabled ? 'Edge Enabled' : 'Disabled'}
            compact
          />
        </div>

        {/* 1-Click Deploy CTA + Step-by-Step Permission Guide Toggle */}
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
          <a
            href={CLOUDFLARE_ONE_CLICK_DEPLOY_URL}
            target="_blank"
            rel="noopener noreferrer"
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: 6,
              padding: '7px 12px',
              borderRadius: 10,
              background: 'linear-gradient(135deg, #F38020 0%, #EA580C 100%)',
              color: '#FFFFFF',
              fontWeight: 700,
              fontSize: 11.5,
              textDecoration: 'none',
            }}
          >
            <Rocket size={13} /> Deploy to Cloudflare (1-Click)
          </a>
          <button
            type="button"
            className="btn-secondary"
            onClick={() => setGuideOpen((prev) => !prev)}
            style={{ fontSize: 11, padding: '6px 10px' }}
          >
            {guideOpen ? <ChevronUp size={13} /> : <ChevronDown size={13} />} Step-by-Step Permission Guide
          </button>
          <a
            href={CLOUDFLARE_DASHBOARD_WORKERS_URL}
            target="_blank"
            rel="noopener noreferrer"
            className="btn-secondary"
            style={{
              fontSize: 11,
              padding: '6px 10px',
              textDecoration: 'none',
              display: 'inline-flex',
              alignItems: 'center',
              gap: 5,
            }}
          >
            <ExternalLink size={12} /> Cloudflare Dashboard
          </a>
        </div>

        {guideOpen && (
          <div
            style={{
              padding: '10px 12px',
              borderRadius: 10,
              background: 'rgba(15,23,42,0.75)',
              border: '1px solid rgba(243,128,32,0.32)',
              fontSize: 11.5,
              color: '#E2E8F0',
              lineHeight: 1.55,
            }}
          >
            <div style={{ fontWeight: 700, color: '#FB923C', marginBottom: 4 }}>
              Cloudflare 1-Click Permission Guide (60 Seconds)
            </div>
            <div>1. উপরের <strong>Deploy to Cloudflare (1-Click)</strong> বাটনে ক্লিক করুন।</div>
            <div>2. আপনার ফ্রি Cloudflare অ্যাকাউন্টে লগইন করে GitHub ও Worker পারমিশন Allow করুন এবং <strong>Deploy</strong> চাপুন।</div>
            <div>3. ডিপ্লয় শেষে পাওয়া <code>https://...workers.dev</code> লিংকটি কপি করে নিচে Paste করুন।</div>
            <div>4. <strong>Test All Workers</strong> দিয়ে স্পিড ও POP চেক করুন এবং নিচের <strong>Publish</strong> বাটনে ক্লিক করলে Android ও Web দুটোতেই সাথে সাথে চালু হয়ে যাবে।</div>
          </div>
        )}

        {/* Primary Worker Quick Connect */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
          <label style={{ fontSize: 11, color: '#CBD5E1', fontWeight: 600 }}>
            Primary Cloudflare Worker URL
          </label>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
            <input
              type="url"
              className="field"
              value={cfUrlDraft}
              onChange={(e) => setCfUrlDraft(e.target.value)}
              placeholder="https://trick-a4if-edge.your-subdomain.workers.dev"
              style={{ flex: 1, minWidth: 210, fontSize: 12 }}
            />
            <button
              type="button"
              className="btn-secondary"
              onClick={() =>
                commitCloudflarePool(
                  cfConfig.enabled || Boolean(cfUrlDraft.trim()),
                  cfUrlDraft,
                  cfBackupsDraft,
                )
              }
              style={{ fontSize: 11, padding: '6px 10px' }}
            >
              <CheckCircle2 size={12} /> Apply Pool
            </button>
            <button
              type="button"
              className="btn-primary"
              disabled={cfProbing || (!cfUrlDraft.trim() && cfBackupsDraft.length === 0)}
              onClick={() => void handleTestAllWorkers()}
              style={{ fontSize: 11, padding: '6px 10px' }}
            >
              <Activity size={12} /> {cfProbing ? 'Testing All…' : 'Test All Workers'}
            </button>
          </div>
          {(() => {
            const pKey = sanitizeCloudflareWorkerUrl(cfUrlDraft);
            const pRes = pKey ? probeMap[pKey] : undefined;
            if (!pRes) return null;
            return (
              <div
                style={{
                  fontSize: 11,
                  color: pRes.ok ? '#4ADE80' : '#FCA5A5',
                  fontFamily: 'monospace',
                }}
              >
                {pRes.ok
                  ? `Primary Online • POP ${pRes.colo || 'CF'}${pRes.version ? ` • v${pRes.version}` : ''} • ${pRes.latencyMs}ms`
                  : `Primary Failed • ${pRes.error} (${pRes.latencyMs}ms)`}
              </div>
            );
          })()}
        </div>

        {/* Backup Free Workers (Failover Pool up to 5) */}
        <div
          style={{
            borderTop: '1px solid rgba(255,255,255,0.08)',
            paddingTop: 10,
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <div style={{ fontSize: 11.5, fontWeight: 600, color: '#E2E8F0' }}>
            Backup Free Workers • Automatic Failover ({cfBackupsDraft.length}/5)
          </div>
          <div style={{ fontSize: 10.5, color: '#94A3B8' }}>
            Add extra free Worker URLs so playback &amp; feeds automatically rotate if one hits 100k/day quota (HTTP 429) or slows down.
          </div>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
            <input
              type="url"
              className="field"
              value={backupInput}
              onChange={(e) => setBackupInput(e.target.value)}
              placeholder="https://trick-a4if-edge-2.your-subdomain.workers.dev"
              style={{ flex: 1, minWidth: 200, fontSize: 12 }}
            />
            <button
              type="button"
              className="btn-secondary"
              disabled={cfBackupsDraft.length >= 5 || !backupInput.trim()}
              onClick={handleAddBackupWorker}
              style={{ fontSize: 11, padding: '6px 10px' }}
            >
              <Plus size={12} /> Add Backup
            </button>
          </div>

          {cfBackupsDraft.length > 0 && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
              {cfBackupsDraft.map((bUrl, idx) => {
                const res = probeMap[bUrl];
                const isTestingThis = probingUrl === bUrl;
                return (
                  <div
                    key={bUrl}
                    style={{
                      padding: '8px 10px',
                      borderRadius: 10,
                      background: 'rgba(15,23,42,0.65)',
                      border: '1px solid rgba(255,255,255,0.09)',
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
                        flexWrap: 'wrap',
                      }}
                    >
                      <div style={{ minWidth: 0, flex: 1 }}>
                        <span
                          style={{
                            fontSize: 10,
                            fontWeight: 700,
                            color: '#22D3EE',
                            marginRight: 6,
                          }}
                        >
                          BACKUP #{idx + 1}
                        </span>
                        <span style={{ fontSize: 11.5, fontFamily: 'monospace', color: '#E2E8F0' }}>
                          {bUrl.replace(/^https:\/\//, '')}
                        </span>
                      </div>
                      <div style={{ display: 'flex', gap: 6 }}>
                        <button
                          type="button"
                          className="btn-secondary"
                          disabled={isTestingThis || cfProbing}
                          onClick={() => void handleTestSingleWorker(bUrl)}
                          style={{ fontSize: 10.5, padding: '4px 8px' }}
                          title="Test latency & POP"
                        >
                          <Activity size={11} /> {isTestingThis ? '…' : 'Test'}
                        </button>
                        <button
                          type="button"
                          className="btn-secondary"
                          onClick={() => handlePromoteBackup(bUrl)}
                          style={{ fontSize: 10.5, padding: '4px 8px' }}
                          title="Promote to Primary Worker"
                        >
                          <ArrowUp size={11} /> Primary
                        </button>
                        <button
                          type="button"
                          className="btn-secondary"
                          onClick={() => handleRemoveBackup(bUrl)}
                          style={{ fontSize: 10.5, padding: '4px 8px', color: '#FCA5A5' }}
                          title="Remove backup worker"
                        >
                          <Trash2 size={11} />
                        </button>
                      </div>
                    </div>
                    {res && (
                      <div
                        style={{
                          fontSize: 10.5,
                          fontFamily: 'monospace',
                          color: res.ok ? '#4ADE80' : '#FCA5A5',
                        }}
                      >
                        {res.ok
                          ? `Online • POP ${res.colo || 'CF'}${res.version ? ` • v${res.version}` : ''} • ${res.latencyMs}ms`
                          : `Failed • ${res.error} (${res.latencyMs}ms)`}
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </div>

        {cfFeedback && (
          <div
            style={{
              fontSize: 11.5,
              color: cfFeedback.ok ? '#4ADE80' : '#FCA5A5',
              padding: '7px 10px',
              borderRadius: 8,
              background: cfFeedback.ok
                ? 'rgba(34,197,94,0.12)'
                : 'rgba(239,68,68,0.12)',
            }}
          >
            {cfFeedback.text}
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
      subtitle: 'Vercel web deployment & mobile browser clients',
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
            placeholder="Snapshot label (e.g. Pre-Release v2.6)…"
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
