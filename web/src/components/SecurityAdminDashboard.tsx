import React, { useEffect, useState } from 'react';
import {
  Ban,
  CheckCircle2,
  Copy,
  KeyRound,
  Plus,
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
  isCodeExpired,
  revokeDeviceFromFirestoreCode,
  subscribeActivationCodes,
  subscribeBannedClients,
  subscribeTamperAlerts,
  updateFirestoreActivationCodeActive,
  updateFirestoreActivationCodePlatforms,
  type ActivationCodeRecord,
  type ActivationPlatform,
  type TamperAlertRecord,
} from '../utils/webActivation';

type AdminTab = 'codes' | 'blocked' | 'alerts';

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
  const [prefix, setPrefix] = useState('TA4');
  const [platforms, setPlatforms] = useState<ActivationPlatform[]>(['apk', 'web']);
  const [startImmediately, setStartImmediately] = useState(false);

  const notify = (msg: string) => onStatus?.(msg);

  // Real-time bi-directional Firestore listeners shared with Android APK Admin Panel
  useEffect(() => {
    const unsubs: Array<() => void> = [];
    try {
      unsubs.push(
        subscribeActivationCodes(
          (rows) => setCodes(rows),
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
    try {
      const created = await createFirestoreActivationCode({
        label,
        maxDevices,
        durationDays,
        customPrefixOrCode: prefix,
        allowedPlatforms: platforms,
        startExpiryImmediately: startImmediately,
      });
      await navigator.clipboard?.writeText(created.code).catch(() => undefined);
      notify(
        `Created & copied ${created.code} (${created.allowedPlatforms.join('/').toUpperCase()}, ${created.maxDevices} dev, ${created.durationDays}d)`,
      );
      setLabel('');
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
        <span className="pill" style={{ fontSize: 11, color: '#34d399' }}>
          ● Live
        </span>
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
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr', gap: 6 }}>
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

          {codes.length === 0 ? (
            <div className="card-meta">No activation codes yet.</div>
          ) : (
            codes.map((rec) => {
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
          {alerts.length === 0 ? (
            <div className="card-meta">No alerts reported across APK or Web.</div>
          ) : (
            alerts.map((alert) => (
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
