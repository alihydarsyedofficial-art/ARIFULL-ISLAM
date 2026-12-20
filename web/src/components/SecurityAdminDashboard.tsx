import React, { useCallback, useEffect, useState } from 'react';
import {
  Activity,
  Ban,
  CheckCircle2,
  KeyRound,
  RefreshCw,
  Settings,
  ShieldAlert,
  Trash2,
  Users,
} from 'lucide-react';
import { getAuth } from 'firebase/auth';
import { resolveWorkerApiUrl, saveActiveWorkerUrlLocally } from '../config/endpoints';

type AdminTab = 'overview' | 'codes' | 'devices' | 'blocked' | 'health' | 'settings';

interface CodeRow {
  id: string;
  code: string;
  label: string;
  status: string;
  maxDevices: number;
  usedCount: number;
  durationDays: number;
  allowedPlatforms?: string[];
  lastDeviceName?: string;
  lastNickname?: string;
  lastIpAddress?: string;
  createdAtMs?: number;
}

interface DeviceRow {
  id: string;
  entityType: string;
  deviceName?: string;
  nickname?: string;
  ipAddress?: string;
  platform?: string;
  status?: string;
  wrongAttempts?: number;
  totalAttempts?: number;
  installCount?: number;
  openCount?: number;
  lastTtffMs?: number;
  rebufferEvents?: number;
  lastFailReason?: string;
  lastSeenAtMs?: number;
}

interface BlockedRow {
  id: string;
  entityKey: string;
  entityType: string;
  ipAddress?: string;
  deviceName?: string;
  platform?: string;
  reason?: string;
  source?: string;
  blockedAtMs?: number;
}

interface LogRow {
  id: string;
  eventType: string;
  ipAddress?: string;
  deviceName?: string;
  platform?: string;
  reason?: string;
  createdAtMs?: number;
}

interface HealthPayload {
  worker?: { version: string; status: string; colo: string };
  firestore?: { configured: boolean; reachable: boolean };
  sessionSigning?: { configured: boolean };
  vpn?: { provider: string; apiKeyConfigured: boolean; layer1Active: boolean; layer2Active: boolean; warning?: string };
  translation?: { workersAiBound: boolean; myMemoryAvailable: boolean; libreTranslateConfigured: boolean; activePrimary: string };
  recommendations?: { requests: number; cacheHits: number; cacheMisses: number };
  qoe?: { avgTtffMs: number; totalRebuffers: number };
}

interface SettingsPayload {
  activeWorkerUrl: string;
  fallbackWorkerUrls: string[];
  maxWrongAttempts: number;
  vpnAutoBlock: boolean;
  vpnFailPolicy: 'open' | 'closed';
  allowlistedIps: string[];
  translationProvider: string;
  minApkVersion: string;
  minExeVersion: string;
  minWebVersion: string;
  cutoverCompleted: boolean;
}

async function adminFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const user = getAuth().currentUser;
  if (!user) throw new Error('Sign in with your verified Master Admin Google account first.');
  const idToken = await user.getIdToken();
  const res = await fetch(resolveWorkerApiUrl(path), {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${idToken}`,
      ...(init.headers || {}),
    },
  });
  const json = await res.json().catch(() => null);
  if (!res.ok) {
    throw new Error(json?.error?.message || `Request failed (${res.status})`);
  }
  return json as T;
}

function fmtTime(ms?: number): string {
  if (!ms) return '—';
  try {
    return new Date(ms).toLocaleString();
  } catch {
    return '—';
  }
}

export const SecurityAdminDashboard: React.FC<{ onStatus?: (msg: string) => void }> = ({
  onStatus,
}) => {
  const [tab, setTab] = useState<AdminTab>('overview');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const [stats, setStats] = useState({ installed: 0, active: 0, trying: 0, blocked: 0 });
  const [codes, setCodes] = useState<CodeRow[]>([]);
  const [devices, setDevices] = useState<DeviceRow[]>([]);
  const [blocked, setBlocked] = useState<BlockedRow[]>([]);
  const [logs, setLogs] = useState<LogRow[]>([]);
  const [health, setHealth] = useState<HealthPayload | null>(null);
  const [settings, setSettings] = useState<SettingsPayload>({
    activeWorkerUrl: '',
    fallbackWorkerUrls: [],
    maxWrongAttempts: 2,
    vpnAutoBlock: true,
    vpnFailPolicy: 'open',
    allowlistedIps: [],
    translationProvider: 'auto',
    minApkVersion: '2.6.0',
    minExeVersion: '2.6.0',
    minWebVersion: '2.6.0',
    cutoverCompleted: false,
  });

  // Code generator form
  const [codeLabel, setCodeLabel] = useState('VIP Member');
  const [codeCount, setCodeCount] = useState(1);
  const [codeMaxDevices, setCodeMaxDevices] = useState(1);
  const [codeDurationDays, setCodeDurationDays] = useState(30);
  const [codePlatforms, setCodePlatforms] = useState<string[]>(['web', 'exe', 'apk']);
  const [allowlistDraft, setAllowlistDraft] = useState('');

  const notify = (msg: string) => onStatus?.(msg);

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [devRes, codeRes, healthRes, setRes] = await Promise.all([
        adminFetch<{ stats: typeof stats; devices: DeviceRow[]; blocked: BlockedRow[]; logs: LogRow[] }>('/api/admin/devices'),
        adminFetch<{ codes: CodeRow[] }>('/api/admin/codes'),
        adminFetch<HealthPayload>('/api/admin/health'),
        adminFetch<{ settings: SettingsPayload }>('/api/admin/settings'),
      ]);
      setStats(devRes.stats);
      setDevices(devRes.devices || []);
      setBlocked(devRes.blocked || []);
      setLogs(devRes.logs || []);
      setCodes(codeRes.codes || []);
      setHealth(healthRes);
      if (setRes.settings) {
        setSettings(setRes.settings);
        setAllowlistDraft((setRes.settings.allowlistedIps || []).join(', '));
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to reach Cloudflare Worker Admin API.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  const handleGenerateCodes = async () => {
    try {
      const res = await adminFetch<{ created: CodeRow[]; count: number }>('/api/admin/codes', {
        method: 'POST',
        body: JSON.stringify({
          label: codeLabel,
          count: codeCount,
          maxDevices: codeMaxDevices,
          durationDays: codeDurationDays,
          allowedPlatforms: codePlatforms,
        }),
      });
      notify(`Generated ${res.count} activation code(s).`);
      await loadAll();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Code generation failed.');
    }
  };

  const handleDeleteCode = async (code: string) => {
    try {
      await adminFetch(`/api/admin/codes?code=${encodeURIComponent(code)}`, { method: 'DELETE' });
      notify(`Deleted ${code}.`);
      await loadAll();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Delete failed.');
    }
  };

  const handleBlockAction = async (action: 'block' | 'unblock', entityKey: string, extra?: Partial<BlockedRow>) => {
    try {
      await adminFetch('/api/admin/devices', {
        method: 'POST',
        body: JSON.stringify({
          action,
          entityKey,
          ipAddress: extra?.ipAddress || '',
          deviceName: extra?.deviceName || '',
          reason: extra?.reason || (action === 'block' ? 'ADMIN_MANUAL_BLOCK' : ''),
        }),
      });
      notify(action === 'block' ? `Blocked ${entityKey}.` : `Unblocked ${entityKey}.`);
      await loadAll();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Action failed.');
    }
  };

  const handleSaveSettings = async () => {
    try {
      const payload = {
        ...settings,
        allowlistedIps: allowlistDraft
          .split(',')
          .map((s) => s.trim())
          .filter(Boolean),
      };
      const res = await adminFetch<{ settings: SettingsPayload }>('/api/admin/settings', {
        method: 'PUT',
        body: JSON.stringify(payload),
      });
      setSettings(res.settings);
      if (res.settings.activeWorkerUrl) saveActiveWorkerUrlLocally(res.settings.activeWorkerUrl);
      notify('Settings saved & synced to public app_config/endpoints.');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not save settings.');
    }
  };

  const tabs: Array<{ id: AdminTab; label: string; icon: React.ReactNode }> = [
    { id: 'overview', label: 'Overview', icon: <Activity size={13} /> },
    { id: 'codes', label: 'Codes', icon: <KeyRound size={13} /> },
    { id: 'devices', label: 'Users & Devices', icon: <Users size={13} /> },
    { id: 'blocked', label: 'Blocked', icon: <Ban size={13} /> },
    { id: 'health', label: 'System Health', icon: <ShieldAlert size={13} /> },
    { id: 'settings', label: 'Settings', icon: <Settings size={13} /> },
  ];

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 12, color: '#f2f4ff' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 8 }}>
        <strong style={{ fontSize: 15 }}>Cloudflare Security & Control Studio</strong>
        <button type="button" className="icon-btn" onClick={() => void loadAll()} disabled={loading}>
          <RefreshCw size={13} /> {loading ? 'Refreshing…' : 'Refresh'}
        </button>
      </div>

      <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
        {tabs.map((t) => (
          <button
            key={t.id}
            type="button"
            className={`icon-btn ${tab === t.id ? 'primary' : ''}`}
            onClick={() => setTab(t.id)}
            style={{ fontSize: 12 }}
          >
            {t.icon} {t.label}
          </button>
        ))}
      </div>

      {error && (
        <div style={{ padding: 10, borderRadius: 8, background: 'rgba(255,80,110,0.16)', border: '1px solid rgba(255,80,110,0.45)', fontSize: 12 }}>
          {error}
        </div>
      )}

      {tab === 'overview' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          {!settings.activeWorkerUrl && (
            <div style={{ padding: 10, borderRadius: 8, background: 'rgba(251,191,36,0.14)', border: '1px solid rgba(251,191,36,0.45)', fontSize: 12, color: '#fde68a' }}>
              <strong>Cloudflare Worker URL Required:</strong> Vercel fallback is disabled. Paste your live <code>*.workers.dev</code> URL in the <strong>Settings</strong> tab and click <strong>Save &amp; Publish Endpoints</strong>.
            </div>
          )}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(120px, 1fr))', gap: 8 }}>
            {[
              { label: 'Installed', val: stats.installed, color: '#6ee7ff' },
              { label: 'Active', val: stats.active, color: '#4ade80' },
              { label: 'Trying', val: stats.trying, color: '#fbbf24' },
              { label: 'Blocked', val: stats.blocked, color: '#ff5c77' },
            ].map((s) => (
              <div key={s.label} style={{ padding: 10, borderRadius: 10, background: '#141724', border: '1px solid #262b40' }}>
                <div style={{ fontSize: 11, color: '#9aa2bf' }}>{s.label}</div>
                <div style={{ fontSize: 22, fontWeight: 700, color: s.color }}>{s.val}</div>
              </div>
            ))}
          </div>
          <div style={{ fontSize: 12, color: '#9aa2bf', fontWeight: 600 }}>Recent Security Audit Events</div>
          <div style={{ maxHeight: 240, overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: 6 }}>
            {logs.slice(0, 20).map((l) => (
              <div key={l.id} style={{ padding: 8, borderRadius: 8, background: '#10131e', fontSize: 11 }}>
                <strong>{l.eventType}</strong> • {l.platform || 'web'} • {l.ipAddress || '—'} • {fmtTime(l.createdAtMs)}
                <div style={{ color: '#9aa2bf' }}>{l.deviceName || 'Device'} — {l.reason}</div>
              </div>
            ))}
            {logs.length === 0 && <div style={{ fontSize: 12, color: '#8f96b2' }}>No security events yet.</div>}
          </div>
        </div>
      )}

      {tab === 'codes' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(120px, 1fr))', gap: 8, background: '#121521', padding: 10, borderRadius: 10 }}>
            <input value={codeLabel} onChange={(e) => setCodeLabel(e.target.value)} placeholder="Label" style={{ padding: 6 }} />
            <input type="number" min={1} max={25} value={codeCount} onChange={(e) => setCodeCount(Number(e.target.value))} placeholder="Qty" style={{ padding: 6 }} />
            <input type="number" min={1} max={50} value={codeMaxDevices} onChange={(e) => setCodeMaxDevices(Number(e.target.value))} placeholder="Max Devices" style={{ padding: 6 }} />
            <input type="number" min={1} max={3650} value={codeDurationDays} onChange={(e) => setCodeDurationDays(Number(e.target.value))} placeholder="Days" style={{ padding: 6 }} />
            <button type="button" className="icon-btn primary" onClick={() => void handleGenerateCodes()}>Generate</button>
          </div>
          <div style={{ display: 'flex', gap: 8, fontSize: 11 }}>
            {['web', 'exe', 'apk'].map((p) => (
              <label key={p} style={{ display: 'flex', gap: 4, alignItems: 'center' }}>
                <input
                  type="checkbox"
                  checked={codePlatforms.includes(p)}
                  onChange={(e) =>
                    setCodePlatforms((prev) =>
                      e.target.checked ? [...new Set([...prev, p])] : prev.filter((x) => x !== p),
                    )
                  }
                />
                {p.toUpperCase()}
              </label>
            ))}
          </div>
          <div style={{ maxHeight: 280, overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: 6 }}>
            {codes.map((c) => (
              <div key={c.code} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: 8, borderRadius: 8, background: '#10131e', fontSize: 12 }}>
                <div>
                  <strong style={{ letterSpacing: 0.6 }}>{c.code}</strong> ({c.usedCount}/{c.maxDevices}) • {c.durationDays}d
                  <div style={{ fontSize: 11, color: '#9aa2bf' }}>{c.label} • {(c.allowedPlatforms || []).join(', ')} • {c.lastNickname || c.lastDeviceName || 'Unused'}</div>
                </div>
                <button type="button" className="icon-btn" onClick={() => void handleDeleteCode(c.code)} aria-label={`Delete ${c.code}`}>
                  <Trash2 size={13} />
                </button>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'devices' && (
        <div style={{ maxHeight: 340, overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: 6 }}>
          {devices.filter((d) => d.entityType === 'DEVICE').map((d) => (
            <div key={d.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: 8, borderRadius: 8, background: '#10131e', fontSize: 11, gap: 8 }}>
              <div>
                <strong>{d.nickname || d.deviceName || 'Device'}</strong> ({d.platform}) • {d.status}
                <div style={{ color: '#9aa2bf' }}>
                  IP: {d.ipAddress || '—'} • Wrong: {d.wrongAttempts || 0} • TTFF: {d.lastTtffMs || 0}ms • Rebuffers: {d.rebufferEvents || 0}
                </div>
                <div style={{ color: '#7c84a3' }}>Last seen: {fmtTime(d.lastSeenAtMs)}</div>
              </div>
              <button
                type="button"
                className="icon-btn"
                onClick={() => void handleBlockAction('block', d.id, { ipAddress: d.ipAddress, deviceName: d.deviceName })}
              >
                <Ban size={12} /> Block
              </button>
            </div>
          ))}
          {devices.length === 0 && <div style={{ fontSize: 12, color: '#8f96b2' }}>No tracked devices yet.</div>}
        </div>
      )}

      {tab === 'blocked' && (
        <div style={{ maxHeight: 340, overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: 6 }}>
          {blocked.map((b) => (
            <div key={b.entityKey} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: 8, borderRadius: 8, background: 'rgba(255,80,110,0.09)', border: '1px solid rgba(255,80,110,0.35)', fontSize: 11, gap: 8 }}>
              <div>
                <strong>{b.entityType}</strong> • {b.ipAddress || b.entityKey} • {b.reason}
                <div style={{ color: '#b4bad4' }}>{b.deviceName || '—'} • Source: {b.source} • {fmtTime(b.blockedAtMs)}</div>
              </div>
              <button type="button" className="icon-btn primary" onClick={() => void handleBlockAction('unblock', b.entityKey)}>
                <CheckCircle2 size={12} /> Unblock
              </button>
            </div>
          ))}
          {blocked.length === 0 && <div style={{ fontSize: 12, color: '#8f96b2' }}>No blocked devices or IPs.</div>}
        </div>
      )}

      {tab === 'health' && health && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 8, fontSize: 12 }}>
          <div style={{ padding: 10, borderRadius: 8, background: '#10131e' }}>
            <strong>Worker:</strong> {health.worker?.status} • v{health.worker?.version} • Colo: {health.worker?.colo}
          </div>
          <div style={{ padding: 10, borderRadius: 8, background: '#10131e' }}>
            <strong>Firestore Service Account:</strong> {health.firestore?.configured ? (health.firestore?.reachable ? 'Connected' : 'Error reaching DB') : 'Not configured (set FIREBASE_SERVICE_ACCOUNT_JSON)'}
          </div>
          <div style={{ padding: 10, borderRadius: 8, background: '#10131e' }}>
            <strong>Session Token Signing (HMAC):</strong> {health.sessionSigning?.configured ? 'Configured' : 'Missing SESSION_HMAC_SECRET'}
          </div>
          <div style={{ padding: 10, borderRadius: 8, background: health.vpn?.apiKeyConfigured ? '#10131e' : 'rgba(251,191,36,0.14)', border: health.vpn?.apiKeyConfigured ? 'none' : '1px solid rgba(251,191,36,0.45)' }}>
            <strong>VPN Detection ({health.vpn?.provider}):</strong> Layer-1 Active • Layer-2 {health.vpn?.layer2Active ? 'Active' : 'Missing VPN_API_KEY'}
            {health.vpn?.warning && <div style={{ color: '#fcd34d', marginTop: 4 }}>{health.vpn.warning}</div>}
          </div>
          <div style={{ padding: 10, borderRadius: 8, background: '#10131e' }}>
            <strong>Subtitle Translation:</strong> Primary={health.translation?.activePrimary} • Workers AI={String(health.translation?.workersAiBound)} • MyMemory=Ready
          </div>
          <div style={{ padding: 10, borderRadius: 8, background: '#10131e' }}>
            <strong>Rec Cache & QoE:</strong> Hits={health.recommendations?.cacheHits || 0} / Miss={health.recommendations?.cacheMisses || 0} • Avg TTFF={health.qoe?.avgTtffMs || 0}ms • Rebuffers={health.qoe?.totalRebuffers || 0}
          </div>
        </div>
      )}

      {tab === 'settings' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 8, fontSize: 12 }}>
          <label style={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
            Active Cloudflare Worker URL (synced to Web / EXE / APK)
            <input value={settings.activeWorkerUrl} onChange={(e) => setSettings({ ...settings, activeWorkerUrl: e.target.value })} placeholder="https://trick-a4if.<account>.workers.dev" style={{ padding: 7 }} />
          </label>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <label style={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
              Max Wrong Codes Before Block
              <input type="number" min={1} max={5} value={settings.maxWrongAttempts} onChange={(e) => setSettings({ ...settings, maxWrongAttempts: Number(e.target.value) })} style={{ padding: 7 }} />
            </label>
            <label style={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
              VPN API Fail Policy
              <select value={settings.vpnFailPolicy} onChange={(e) => setSettings({ ...settings, vpnFailPolicy: e.target.value === 'closed' ? 'closed' : 'open' })} style={{ padding: 7 }}>
                <option value="open">Fail Open (recommended)</option>
                <option value="closed">Fail Closed (strict)</option>
              </select>
            </label>
          </div>
          <label style={{ display: 'flex', gap: 6, alignItems: 'center' }}>
            <input type="checkbox" checked={settings.vpnAutoBlock} onChange={(e) => setSettings({ ...settings, vpnAutoBlock: e.target.checked })} />
            Block access while VPN / Proxy / Tor is on and alert Admin (non-permanent)
          </label>
          <label style={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
            Admin IP Allowlist (comma-separated, never blocked by VPN guard)
            <input value={allowlistDraft} onChange={(e) => setAllowlistDraft(e.target.value)} placeholder="203.0.113.10, 198.51.100.4" style={{ padding: 7 }} />
          </label>
          <label style={{ display: 'flex', gap: 6, alignItems: 'center' }}>
            <input type="checkbox" checked={settings.cutoverCompleted} onChange={(e) => setSettings({ ...settings, cutoverCompleted: e.target.checked })} />
            Mark Vercel → Cloudflare Cutover Complete
          </label>
          <button type="button" className="icon-btn primary" onClick={() => void handleSaveSettings()}>
            Save & Publish Endpoints
          </button>
        </div>
      )}
    </div>
  );
};
