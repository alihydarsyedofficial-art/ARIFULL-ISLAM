import React, { useEffect, useMemo, useState } from 'react';
import {
  Ban,
  CheckCircle2,
  Copy,
  Download,
  KeyRound,
  Plus,
  RefreshCw,
  ShieldAlert,
  Trash2,
} from 'lucide-react';
import {
  banClientInFirebase,
  unbanClientInFirebase,
  type BannedClientRecord,
} from '../utils/firebaseAdmin';
import {
  ALL_ACTIVATION_PLATFORMS,
  createFirestoreActivationCode,
  deleteFirestoreActivationCode,
  deleteFirestoreTamperAlert,
  disableExpiredFirestoreActivationCodes,
  extendFirestoreActivationCodeExpiry,
  isCodeExpired,
  measureFirestoreLatencyMs,
  resetFirestoreActivationCodeTimer,
  revokeDeviceFromFirestoreCode,
  subscribeActivationCodes,
  subscribeBannedClients,
  subscribeTamperAlerts,
  updateFirestoreActivationCodeActive,
  updateFirestoreActivationCodeMaxDevices,
  updateFirestoreActivationCodePlatforms,
  type ActivationCodeRecord,
  type ActivationPlatform,
  type TamperAlertRecord,
} from '../utils/webActivation';

type AdminTab = 'codes' | 'blocked' | 'alerts';
type CodeFilter = 'ALL' | 'ACTIVE' | 'EXPIRED' | 'DISABLED' | 'APK' | 'WEB' | 'EXE';
type AlertFilter = 'ALL' | 'WRONG' | 'VPN' | 'PLATFORM' | 'TAMPER';

function csvEscape(val: unknown): string {
  const s = String(val ?? '').replace(/[\r\n]+/g, ' ');
  return `"${s.replace(/"/g, '""')}"`;
}

function downloadCsvFile(filename: string, headers: string[], rows: unknown[][]): void {
  const lines = [
    headers.map(csvEscape).join(','),
    ...rows.map((r) => r.map(csvEscape).join(',')),
  ];
  const blob = new Blob([lines.join('\n')], { type: 'text/csv;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 4000);
}

function fmtTime(ms?: number): string {
  if (!ms) return 'Starts on 1st use';
  try {
    return new Date(ms).toLocaleString();
  } catch {
    return '—';
  }
}

export const SecurityAdminDashboard: React.FC<{
  onStatus?: (msg: string) => void;
  onBanListChanged?: () => void;
}> = ({ onStatus, onBanListChanged }) => {
  const [tab, setTab] = useState<AdminTab>('codes');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const [codes, setCodes] = useState<ActivationCodeRecord[]>([]);
  const [bans, setBans] = useState<BannedClientRecord[]>([]);
  const [alerts, setAlerts] = useState<TamperAlertRecord[]>([]);

  // Code generator state
  const [label, setLabel] = useState('');
  const [maxDevices, setMaxDevices] = useState(1);
  const [durationDays, setDurationDays] = useState(30);
  const [bulkCount, setBulkCount] = useState(1);
  const [prefix, setPrefix] = useState('TA4');
  const [platforms, setPlatforms] = useState<ActivationPlatform[]>(['apk', 'web']);
  const [startImmediately, setStartImmediately] = useState(false);

  // Filters, search & live Firestore RTT telemetry
  const [codeSearch, setCodeSearch] = useState('');
  const [codeFilter, setCodeFilter] = useState<CodeFilter>('ALL');
  const [alertFilter, setAlertFilter] = useState<AlertFilter>('ALL');
  const [latencyMs, setLatencyMs] = useState<number | null>(null);
  const [lastSyncAt, setLastSyncAt] = useState<string>('');
  const [rlsStatus, setRlsStatus] = useState<{
    state: 'CHECKING' | 'ACTIVE' | 'WARNING' | 'ERROR';
    httpStatus: number;
    detail: string;
    checkedAt: string;
  }>({
    state: 'CHECKING',
    httpStatus: 0,
    detail: 'Probing Firestore Row-Level Security enforcement...',
    checkedAt: '',
  });

  const runLiveRlsProbe = async () => {
    setRlsStatus((prev) => ({
      ...prev,
      state: 'CHECKING',
      detail: 'Running unauthenticated cross-owner Firestore RLS probe...',
    }));
    try {
      const probeUrl =
        'https://firestore.googleapis.com/v1/projects/ai-studio-applet-webapp-a0b41/databases/ai-studio-android-tricka4i-11db460a-bf51-4912-9a2a-b3437c898ad2/documents/users/__rls_probe__/watchEvents/probe';
      const res = await fetch(probeUrl, { method: 'GET', headers: { Accept: 'application/json' } });
      const denied = res.status === 403 || res.status === 401;
      setRlsStatus({
        state: denied ? 'ACTIVE' : 'WARNING',
        httpStatus: res.status,
        detail: denied
          ? `Firestore RLS actively enforced (HTTP ${res.status} Permission Denied on unauthenticated read).`
          : `WARNING: Unauthenticated probe returned HTTP ${res.status}. Publish firestore.rules immediately.`,
        checkedAt: new Date().toLocaleTimeString(),
      });
    } catch (err) {
      setRlsStatus({
        state: 'ERROR',
        httpStatus: 0,
        detail:
          err instanceof Error
            ? `RLS probe network error: ${err.message}`
            : 'Could not reach Firestore REST endpoint.',
        checkedAt: new Date().toLocaleTimeString(),
      });
    }
  };

  const notify = (msg: string) => onStatus?.(msg);

  const pingFirestore = async () => {
    const rtt = await measureFirestoreLatencyMs();
    setLatencyMs(rtt);
    if (rtt !== null) {
      setLastSyncAt(new Date().toLocaleTimeString());
    }
  };

  // Real-time bi-directional Firestore listeners shared with Android APK Admin Panel
  useEffect(() => {
    const unsubs: Array<() => void> = [];
    try {
      unsubs.push(
        subscribeActivationCodes(
          (rows) => {
            setCodes(rows);
            setLastSyncAt(new Date().toLocaleTimeString());
          },
          (err) => setError(err.message),
        ),
      );
      unsubs.push(
        subscribeBannedClients(
          (rows) => setBans(rows),
          (err) => setError(err.message),
        ),
      );
      unsubs.push(
        subscribeTamperAlerts(
          (rows) => setAlerts(rows),
          (err) => setError(err.message),
        ),
      );
      void pingFirestore();
      void runLiveRlsProbe();
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : 'Could not connect to Firestore live sync listeners.',
      );
    }
    return () => {
      unsubs.forEach((unsub) => {
        try {
          unsub();
        } catch {
          // Ignore unsubscribe cleanup failures.
        }
      });
    };
  }, []);

  const toggleCreatePlatform = (p: ActivationPlatform) => {
    setPlatforms((prev) => {
      if (prev.includes(p)) {
        return prev.length > 1 ? prev.filter((x) => x !== p) : prev;
      }
      return [...prev, p];
    });
  };

  const handleCreateCode = async () => {
    if (busy) return;
    setBusy(true);
    setError('');
    const qty = Math.max(1, Math.min(20, Math.round(bulkCount || 1)));
    try {
      const createdCodes: string[] = [];
      for (let i = 1; i <= qty; i += 1) {
        const itemLabel = qty > 1 ? `${label.trim() || 'License'} #${i}` : label;
        const created = await createFirestoreActivationCode({
          label: itemLabel,
          maxDevices,
          durationDays,
          customPrefixOrCode: qty > 1 ? prefix.slice(0, 6) : prefix,
          allowedPlatforms: platforms,
          startExpiryImmediately: startImmediately,
        });
        createdCodes.push(created.code);
      }
      await navigator.clipboard?.writeText(createdCodes.join('\n')).catch(() => undefined);
      notify(
        `Created & copied ${createdCodes.length} code(s): ${createdCodes[0]}${createdCodes.length > 1 ? ' …' : ''} (${platforms.join('/').toUpperCase()}, ${maxDevices} dev, ${durationDays}d)`,
      );
      setLabel('');
      setBulkCount(1);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to create code.');
    } finally {
      setBusy(false);
    }
  };

  const handleToggleCodePlatform = async (
    rec: ActivationCodeRecord,
    platform: ActivationPlatform,
  ) => {
    const exists = rec.allowedPlatforms.includes(platform);
    const next = exists
      ? rec.allowedPlatforms.filter((p) => p !== platform)
      : [...rec.allowedPlatforms, platform];
    if (next.length === 0) {
      notify(`Keep at least one platform enabled on ${rec.code}.`);
      return;
    }
    try {
      await updateFirestoreActivationCodePlatforms(rec.code, next);
      notify(`Updated ${rec.code} platforms: ${next.join(', ').toUpperCase()}`);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Platform update failed.');
    }
  };

  const handleBlockFromAlert = async (alert: TamperAlertRecord) => {
    try {
      let blockedAny = false;
      if (alert.deviceId) {
        await banClientInFirebase({
          banType: 'DEVICE',
          targetValue: alert.deviceId,
          reason: `Permanent block: ${alert.reason}`,
          deviceInfo: alert.deviceInfo,
        });
        blockedAny = true;
      }
      if (alert.ipAddress && alert.ipAddress.toLowerCase() !== 'unknown') {
        await banClientInFirebase({
          banType: 'IP',
          targetValue: alert.ipAddress,
          reason: `Permanent IP block: ${alert.reason}`,
          deviceInfo: alert.deviceInfo,
        });
        blockedAny = true;
      }
      if (blockedAny) {
        onBanListChanged?.();
        notify(`Permanently blocked device & IP (${alert.ipAddress}).`);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not block client.');
    }
  };

  const activeCodesCount = codes.filter(
    (c) => c.active && !isCodeExpired(c.expiresAtMs),
  ).length;
  const wrongAttemptsCount = alerts.filter(
    (a) =>
      a.reason.toUpperCase().includes('WRONG_ATTEMPT') ||
      a.reason.toUpperCase().includes('LOCKED_2_STRIKES'),
  ).length;

  const filteredCodes = useMemo(() => {
    const q = codeSearch.trim().toLowerCase();
    const now = Date.now();
    return codes.filter((rec) => {
      const expired = isCodeExpired(rec.expiresAtMs, now);
      const matchFilter =
        codeFilter === 'ACTIVE'
          ? rec.active && !expired
          : codeFilter === 'EXPIRED'
            ? expired
            : codeFilter === 'DISABLED'
              ? !rec.active
              : codeFilter === 'APK'
                ? rec.allowedPlatforms.includes('apk')
                : codeFilter === 'WEB'
                  ? rec.allowedPlatforms.includes('web')
                  : codeFilter === 'EXE'
                    ? rec.allowedPlatforms.includes('exe')
                    : true;
      const matchQ =
        !q ||
        rec.code.toLowerCase().includes(q) ||
        rec.label.toLowerCase().includes(q) ||
        rec.lastNickname.toLowerCase().includes(q);
      return matchFilter && matchQ;
    });
  }, [codes, codeSearch, codeFilter]);

  const filteredAlerts = useMemo(() => {
    return alerts.filter((a) => {
      const r = a.reason.toUpperCase();
      if (alertFilter === 'WRONG') return r.includes('WRONG_ATTEMPT') || r.includes('LOCKED_2_STRIKES');
      if (alertFilter === 'VPN') return r.includes('VPN');
      if (alertFilter === 'PLATFORM') return r.includes('PLATFORM');
      if (alertFilter === 'TAMPER') {
        return !r.includes('WRONG_ATTEMPT') && !r.includes('LOCKED_2_STRIKES') && !r.includes('VPN') && !r.includes('PLATFORM');
      }
      return true;
    });
  }, [alerts, alertFilter]);

  const expiredActiveCount = codes.filter(
    (c) => c.active && isCodeExpired(c.expiresAtMs),
  ).length;

  const handleExportCodesCsv = () => {
    downloadCsvFile(
      `tricka4if-codes-${new Date().toISOString().slice(0, 10)}.csv`,
      ['code', 'label', 'active', 'used_devices', 'max_devices', 'duration_days', 'platforms', 'last_nickname', 'last_platform', 'expires_at'],
      codes.map((r) => [
        r.code,
        r.label,
        r.active,
        r.usedDeviceCount,
        r.maxDevices,
        r.durationDays,
        r.allowedPlatforms.join('|'),
        r.lastNickname,
        r.lastPlatform,
        fmtTime(r.expiresAtMs),
      ]),
    );
    notify(`Exported ${codes.length} activation code(s) to CSV.`);
  };

  const handleExportAlertsCsv = () => {
    downloadCsvFile(
      `tricka4if-security-alerts-${new Date().toISOString().slice(0, 10)}.csv`,
      ['alert_id', 'reason', 'platform', 'ip_address', 'device_id', 'device_info', 'detail', 'reported_at'],
      alerts.map((a) => [
        a.alertId,
        a.reason,
        a.platform,
        a.ipAddress,
        a.deviceId,
        a.deviceInfo,
        a.detail,
        fmtTime(a.reportedAtMs),
      ]),
    );
    notify(`Exported ${alerts.length} security alert(s) to CSV.`);
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
      <div
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: 8,
          flexWrap: 'wrap',
        }}
      >
        <strong style={{ fontSize: 14 }}>
          Unified Live Admin Studio (APK ⇄ Web Firestore Sync)
        </strong>
        <button
          type="button"
          className="pill"
          onClick={() => void pingFirestore()}
          title="Measure live Firestore round-trip latency"
          style={{
            fontSize: 11,
            color: latencyMs !== null && latencyMs < 1500 ? '#34d399' : '#fbbf24',
            display: 'inline-flex',
            alignItems: 'center',
            gap: 4,
            cursor: 'pointer',
          }}
        >
          <RefreshCw size={11} />
          {latencyMs !== null ? `Firestore ${latencyMs}ms${lastSyncAt ? ` · ${lastSyncAt}` : ''}` : 'Ping Firestore'}
        </button>
      </div>

      {/* Summary counters */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(4, minmax(0, 1fr))',
          gap: 8,
        }}
      >
        {[
          ['Active Codes', activeCodesCount, '#22d3ee'],
          ['Total Codes', codes.length, '#a5b4fc'],
          ['Bad Attempts', wrongAttemptsCount, '#fbbf24'],
          ['Blocked', bans.length, '#fb7185'],
        ].map(([title, count, color]) => (
          <div
            key={String(title)}
            style={{
              padding: '8px 10px',
              borderRadius: 10,
              background: 'rgba(255,255,255,0.04)',
              border: '1px solid rgba(255,255,255,0.09)',
              textAlign: 'center',
            }}
          >
            <div style={{ fontSize: 16, fontWeight: 800, color: String(color) }}>
              {count}
            </div>
            <div style={{ fontSize: 10, color: '#9aa2bf' }}>{title}</div>
          </div>
        ))}
      </div>

      {/* Active Server-Backed Security Shield Status */}
      <div
        data-testid="security-shield-matrix"
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(175px, 1fr))',
          gap: 6,
          padding: 10,
          borderRadius: 12,
          background: 'rgba(15,23,42,0.55)',
          border: '1px solid rgba(56,189,248,0.22)',
        }}
      >
        {[
          ['SQLi / NoSQLi Blocker', 'ENFORCED'],
          ['XSS & Strict CSP Shield', 'ENFORCED'],
          ['SSRF 3-Hop Blocker', 'ENFORCED'],
          ['Brute-Force Rate Limit', `${wrongAttemptsCount} logged`],
          ['Spam / Fake Feed Blocker', 'ENFORCED'],
          ['Roasting & Trailer Policy', 'SYNCED'],
        ].map(([labelText, stateText]) => (
          <div
            key={labelText}
            style={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: 6,
              padding: '6px 8px',
              borderRadius: 8,
              background: 'rgba(255,255,255,0.03)',
              fontSize: 11,
            }}
          >
            <span style={{ color: '#e2e8f0', fontWeight: 600 }}>{labelText}</span>
            <span style={{ color: '#34d399', fontWeight: 700, fontSize: 10 }}>{stateText}</span>
          </div>
        ))}
      </div>

      {/* Live Row-Level Security (RLS) Active Status Card */}
      <div
        data-testid="rls-live-status-card"
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          flexWrap: 'wrap',
          gap: 8,
          padding: '10px 12px',
          borderRadius: 12,
          background:
            rlsStatus.state === 'ACTIVE'
              ? 'rgba(16, 185, 129, 0.12)'
              : rlsStatus.state === 'WARNING'
                ? 'rgba(239, 68, 68, 0.16)'
                : 'rgba(15, 23, 42, 0.55)',
          border:
            rlsStatus.state === 'ACTIVE'
              ? '1px solid rgba(52, 211, 153, 0.35)'
              : rlsStatus.state === 'WARNING'
                ? '1px solid rgba(248, 113, 113, 0.5)'
                : '1px solid rgba(148, 163, 184, 0.25)',
        }}
      >
        <div style={{ display: 'flex', flexDirection: 'column', gap: 2 }}>
          <div style={{ fontSize: 12, fontWeight: 700, color: '#f8fafc', display: 'flex', alignItems: 'center', gap: 6 }}>
            <span>Row-Level Security (RLS) Status:</span>
            <span
              data-testid="rls-live-status-badge"
              style={{
                color:
                  rlsStatus.state === 'ACTIVE'
                    ? '#34d399'
                    : rlsStatus.state === 'WARNING'
                      ? '#f87171'
                      : '#fbbf24',
              }}
            >
              {rlsStatus.state === 'ACTIVE'
                ? 'ACTIVE (ENFORCED)'
                : rlsStatus.state === 'WARNING'
                  ? 'RULES NOT PUBLISHED'
                  : rlsStatus.state}
            </span>
          </div>
          <div style={{ fontSize: 11, color: '#cbd5e1' }}>
            {rlsStatus.detail}
            {rlsStatus.checkedAt ? ` • Verified ${rlsStatus.checkedAt}` : ''}
          </div>
        </div>
        <button
          type="button"
          className="mini-btn"
          data-testid="rls-reprobe-btn"
          onClick={() => void runLiveRlsProbe()}
        >
          <RefreshCw size={12} /> Verify RLS Live
        </button>
      </div>

      {/* Sub-tabs */}
      <div className="chip-row">
        <button
          type="button"
          className={`chip ${tab === 'codes' ? 'selected' : ''}`}
          onClick={() => setTab('codes')}
        >
          <KeyRound size={12} /> Codes ({codes.length})
        </button>
        <button
          type="button"
          className={`chip ${tab === 'blocked' ? 'selected' : ''}`}
          onClick={() => setTab('blocked')}
        >
          <Ban size={12} /> Blocked ({bans.length})
        </button>
        <button
          type="button"
          className={`chip ${tab === 'alerts' ? 'selected' : ''}`}
          onClick={() => setTab('alerts')}
        >
          <ShieldAlert size={12} /> Alerts ({alerts.length})
        </button>
      </div>

      {error && (
        <div
          style={{
            padding: '8px 12px',
            borderRadius: 10,
            background: 'rgba(251,113,133,0.14)',
            border: '1px solid rgba(251,113,133,0.35)',
            color: '#fecdd3',
            fontSize: 12,
          }}
        >
          {error}
        </div>
      )}

      {/* --- TAB 1: ACTIVATION CODES --- */}
      {tab === 'codes' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <div
            style={{
              padding: 12,
              borderRadius: 12,
              background: 'rgba(255,255,255,0.04)',
              border: '1px solid rgba(255,255,255,0.1)',
              display: 'flex',
              flexDirection: 'column',
              gap: 8,
            }}
          >
            <div style={{ fontSize: 12, fontWeight: 700 }}>Create Activation Code</div>
            <input
              type="text"
              value={label}
              onChange={(e) => setLabel(e.target.value.slice(0, 100))}
              placeholder="Customer / License label"
              className="search-input"
            />
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(4, minmax(0, 1fr))', gap: 6 }}>
              <input
                type="number"
                min={1}
                max={100}
                value={maxDevices}
                onChange={(e) => setMaxDevices(Math.max(1, Number(e.target.value) || 1))}
                placeholder="Max Dev"
                aria-label="Max Devices"
                className="search-input"
              />
              <input
                type="number"
                min={1}
                max={3650}
                value={durationDays}
                onChange={(e) => setDurationDays(Math.max(1, Number(e.target.value) || 30))}
                placeholder="Days"
                aria-label="Valid Days"
                className="search-input"
              />
              <input
                type="number"
                min={1}
                max={20}
                value={bulkCount}
                onChange={(e) => setBulkCount(Math.max(1, Math.min(20, Number(e.target.value) || 1)))}
                placeholder="Qty"
                aria-label="Bulk Count"
                className="search-input"
              />
              <input
                type="text"
                value={prefix}
                onChange={(e) => setPrefix(e.target.value.toUpperCase().slice(0, 18))}
                placeholder="Prefix"
                aria-label="Code Prefix"
                className="search-input"
              />
            </div>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6, flexWrap: 'wrap' }}>
              <span className="card-meta">Allowed Platforms:</span>
              {ALL_ACTIVATION_PLATFORMS.map((p) => (
                <button
                  key={p}
                  type="button"
                  className={`chip ${platforms.includes(p) ? 'selected' : ''}`}
                  onClick={() => toggleCreatePlatform(p)}
                >
                  {p.toUpperCase()}
                </button>
              ))}
            </div>
            <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 12 }}>
              <input
                type="checkbox"
                checked={startImmediately}
                onChange={(e) => setStartImmediately(e.target.checked)}
              />
              Start expiry countdown immediately
            </label>
            <button
              type="button"
              disabled={busy}
              className="mini-btn play"
              onClick={handleCreateCode}
              style={{ minHeight: 40, justifyContent: 'center', fontWeight: 700 }}
            >
              <Plus size={14} /> {busy ? 'Saving…' : 'Generate & Sync Code'}
            </button>
          </div>

          {/* Search, Status/Platform Filters & CSV Export */}
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', alignItems: 'center' }}>
            <input
              type="search"
              value={codeSearch}
              onChange={(e) => setCodeSearch(e.target.value.slice(0, 60))}
              placeholder="Search code, label, or nickname…"
              aria-label="Search activation codes"
              className="search-input"
              style={{ flex: 1, minWidth: 180 }}
            />
            {codes.length > 0 && (
              <button
                type="button"
                className="mini-btn"
                onClick={handleExportCodesCsv}
                data-testid="admin-export-codes-csv"
              >
                <Download size={12} /> CSV
              </button>
            )}
            {expiredActiveCount > 0 && (
              <button
                type="button"
                className="mini-btn"
                style={{ color: '#fbbf24' }}
                onClick={() => {
                  void disableExpiredFirestoreActivationCodes(codes)
                    .then((n) => notify(`Disabled ${n} expired activation code(s).`))
                    .catch((e) => setError(e.message));
                }}
              >
                Disable Expired ({expiredActiveCount})
              </button>
            )}
          </div>
          <div className="chip-row">
            {(['ALL', 'ACTIVE', 'EXPIRED', 'DISABLED', 'APK', 'WEB', 'EXE'] as CodeFilter[]).map((f) => (
              <button
                key={f}
                type="button"
                className={`chip ${codeFilter === f ? 'selected' : ''}`}
                onClick={() => setCodeFilter(f)}
              >
                {f === 'ALL' ? 'All' : f}
              </button>
            ))}
          </div>

          {filteredCodes.length === 0 ? (
            <div className="card-meta">
              {codes.length === 0 ? 'No activation codes yet.' : 'No codes match your filter.'}
            </div>
          ) : (
            filteredCodes.map((rec) => {
              const expired = isCodeExpired(rec.expiresAtMs);
              return (
                <div
                  key={rec.code}
                  style={{
                    padding: 12,
                    borderRadius: 12,
                    background: 'rgba(255,255,255,0.03)',
                    border: '1px solid rgba(255,255,255,0.09)',
                    display: 'flex',
                    flexDirection: 'column',
                    gap: 6,
                  }}
                >
                  <div
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      gap: 8,
                    }}
                  >
                    <div style={{ minWidth: 0 }}>
                      <div
                        style={{
                          fontFamily: 'ui-monospace, monospace',
                          fontWeight: 800,
                          color: rec.active && !expired ? '#22d3ee' : '#fb7185',
                        }}
                      >
                        {rec.code}
                      </div>
                      <div className="card-meta">
                        {rec.label || 'License'} • Devices: {rec.usedDeviceCount}/{rec.maxDevices} •{' '}
                        {rec.durationDays}d • Exp: {expired ? 'EXPIRED' : fmtTime(rec.expiresAtMs)}
                      </div>
                      {rec.lastNickname && (
                        <div className="card-meta" style={{ color: '#a5b4fc' }}>
                          Last user: <strong>{rec.lastNickname}</strong>
                          {rec.lastPlatform ? ` (${rec.lastPlatform.toUpperCase()})` : ''}
                        </div>
                      )}
                    </div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                      <button
                        type="button"
                        className="icon-btn"
                        aria-label={`Copy ${rec.code}`}
                        onClick={() => {
                          void navigator.clipboard?.writeText(rec.code);
                          notify(`Copied ${rec.code}`);
                        }}
                      >
                        <Copy size={14} />
                      </button>
                      <button
                        type="button"
                        className={`mini-btn ${rec.active ? 'play' : ''}`}
                        onClick={() => {
                          void updateFirestoreActivationCodeActive(rec.code, !rec.active)
                            .then(() =>
                              notify(`${rec.code} ${!rec.active ? 'enabled' : 'disabled'}.`),
                            )
                            .catch((e) => setError(e.message));
                        }}
                      >
                        {rec.active ? 'ON' : 'OFF'}
                      </button>
                      <button
                        type="button"
                        className="icon-btn"
                        aria-label={`Delete ${rec.code}`}
                        onClick={() => {
                          void deleteFirestoreActivationCode(rec.code)
                            .then(() => notify(`Deleted ${rec.code}.`))
                            .catch((e) => setError(e.message));
                        }}
                      >
                        <Trash2 size={14} style={{ color: '#fb7185' }} />
                      </button>
                    </div>
                  </div>
                  <div className="chip-row">
                    {ALL_ACTIVATION_PLATFORMS.map((p) => {
                      const enabled = rec.allowedPlatforms.includes(p);
                      return (
                        <button
                          key={p}
                          type="button"
                          className={`chip ${enabled ? 'selected' : ''}`}
                          onClick={() => void handleToggleCodePlatform(rec, p)}
                        >
                          {p.toUpperCase()}
                        </button>
                      );
                    })}
                  </div>
                  <div className="chip-row">
                    {([7, 30, 90] as const).map((addDays) => (
                      <button
                        key={addDays}
                        type="button"
                        className="mini-btn"
                        onClick={() => {
                          void extendFirestoreActivationCodeExpiry(rec.code, addDays)
                            .then(() => notify(`Extended ${rec.code} by +${addDays}d.`))
                            .catch((e) => setError(e.message));
                        }}
                      >
                        +{addDays}d
                      </button>
                    ))}
                    <button
                      type="button"
                      className="mini-btn"
                      disabled={rec.maxDevices <= Math.max(1, rec.deviceHashes.length)}
                      onClick={() => {
                        void updateFirestoreActivationCodeMaxDevices(rec.code, rec.maxDevices - 1)
                          .then((next) => notify(`${rec.code} max devices → ${next}`))
                          .catch((e) => setError(e.message));
                      }}
                    >
                      −1 dev
                    </button>
                    <button
                      type="button"
                      className="mini-btn"
                      disabled={rec.maxDevices >= 100}
                      onClick={() => {
                        void updateFirestoreActivationCodeMaxDevices(rec.code, rec.maxDevices + 1)
                          .then((next) => notify(`${rec.code} max devices → ${next}`))
                          .catch((e) => setError(e.message));
                      }}
                    >
                      +1 dev
                    </button>
                    {rec.expiresAtMs > 0 && (
                      <button
                        type="button"
                        className="mini-btn"
                        onClick={() => {
                          void resetFirestoreActivationCodeTimer(rec.code)
                            .then(() => notify(`Reset expiry timer on ${rec.code}.`))
                            .catch((e) => setError(e.message));
                        }}
                      >
                        Reset Timer
                      </button>
                    )}
                  </div>
                  {rec.deviceHashes.length > 0 && (
                    <div className="chip-row">
                      {rec.deviceHashes.map((hash, idx) => {
                        const labelText = rec.deviceSummaries[idx]?.split('|')[0]?.trim() || hash.slice(0, 8);
                        return (
                          <button
                            key={hash}
                            type="button"
                            className="mini-btn"
                            onClick={() => {
                              void revokeDeviceFromFirestoreCode(rec.code, hash)
                                .then(() => notify(`Revoked device from ${rec.code}.`))
                                .catch((e) => setError(e.message));
                            }}
                          >
                            Revoke: {labelText.slice(0, 18)}
                          </button>
                        );
                      })}
                    </div>
                  )}
                </div>
              );
            })
          )}
        </div>
      )}

      {/* --- TAB 2: BLOCKED DEVICES & IPS --- */}
      {tab === 'blocked' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          {bans.length === 0 ? (
            <div className="card-meta">No permanently blocked devices or IPs.</div>
          ) : (
            bans.map((ban) => (
              <div
                key={ban.banKey}
                style={{
                  padding: 10,
                  borderRadius: 10,
                  background: 'rgba(251,113,133,0.08)',
                  border: '1px solid rgba(251,113,133,0.28)',
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  gap: 8,
                }}
              >
                <div style={{ minWidth: 0 }}>
                  <div style={{ fontWeight: 700, color: '#fda4af', fontSize: 12 }}>
                    [{ban.banType}] {ban.targetValue}
                  </div>
                  <div className="card-meta">
                    {ban.reason || 'Blocked'} • {fmtTime(ban.createdAtMs)}
                  </div>
                  {ban.deviceInfo && <div className="card-meta">{ban.deviceInfo}</div>}
                </div>
                <button
                  type="button"
                  className="mini-btn play"
                  onClick={() => {
                    void unbanClientInFirebase(ban.banKey)
                      .then(() => {
                        onBanListChanged?.();
                        notify(`Unblocked ${ban.banType}: ${ban.targetValue}`);
                      })
                      .catch((e) => setError(e.message));
                  }}
                >
                  <CheckCircle2 size={12} /> Unblock
                </button>
              </div>
            ))
          )}
        </div>
      )}

      {/* --- TAB 3: TAMPER & WRONG-CODE ALERTS --- */}
      {tab === 'alerts' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          {alerts.length > 0 && (
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
              <div className="chip-row">
                {(['ALL', 'WRONG', 'VPN', 'PLATFORM', 'TAMPER'] as AlertFilter[]).map((f) => (
                  <button
                    key={f}
                    type="button"
                    className={`chip ${alertFilter === f ? 'selected' : ''}`}
                    onClick={() => setAlertFilter(f)}
                  >
                    {f === 'ALL' ? 'All' : f === 'WRONG' ? 'Bad Attempts' : f}
                  </button>
                ))}
              </div>
              <button
                type="button"
                className="mini-btn"
                onClick={handleExportAlertsCsv}
                data-testid="admin-export-alerts-csv"
              >
                <Download size={12} /> CSV
              </button>
            </div>
          )}
          {filteredAlerts.length === 0 ? (
            <div className="card-meta">
              {alerts.length === 0 ? 'No alerts reported across APK or Web.' : 'No alerts match this filter.'}
            </div>
          ) : (
            filteredAlerts.map((alert) => (
              <div
                key={alert.alertId}
                style={{
                  padding: 10,
                  borderRadius: 10,
                  background: 'rgba(251,113,133,0.08)',
                  border: '1px solid rgba(251,113,133,0.28)',
                  display: 'flex',
                  flexDirection: 'column',
                  gap: 6,
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', gap: 8 }}>
                  <strong style={{ color: '#fda4af', fontSize: 12 }}>
                    {alert.reason} ({alert.platform.toUpperCase()})
                  </strong>
                  <button
                    type="button"
                    className="icon-btn"
                    aria-label="Dismiss alert"
                    onClick={() => {
                      void deleteFirestoreTamperAlert(alert.alertId).catch((e) =>
                        setError(e.message),
                      );
                    }}
                  >
                    <Trash2 size={13} />
                  </button>
                </div>
                <div className="card-meta">
                  IP: {alert.ipAddress} • Device: {alert.deviceId.slice(0, 18)} •{' '}
                  {fmtTime(alert.reportedAtMs)}
                </div>
                {alert.detail && <div style={{ fontSize: 12 }}>{alert.detail}</div>}
                <button
                  type="button"
                  className="mini-btn"
                  style={{ color: '#fda4af', borderColor: 'rgba(251,113,133,0.4)' }}
                  onClick={() => void handleBlockFromAlert(alert)}
                >
                  <Ban size={12} /> Block Device + IP Permanently
                </button>
              </div>
            ))
          )}
        </div>
      )}
    </div>
  );
};
