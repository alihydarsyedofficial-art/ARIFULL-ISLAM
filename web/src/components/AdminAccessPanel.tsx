import React, { useCallback, useEffect, useState } from 'react';
import { Ban, CheckCircle2, Globe, Laptop, RefreshCw, ShieldAlert, Trash2 } from 'lucide-react';
import {
  banClientInFirebase,
  deleteAdminLoginAttempt,
  fetchAdminLoginAttempts,
  fetchBannedClients,
  getClientAuditTelemetry,
  logAdminAuthAttemptToFirebase,
  signInMasterAdminWithGoogle,
  unbanClientInFirebase,
  type AdminLoginAttemptRecord,
  type BannedClientRecord,
  type ClientAuditTelemetry,
  type FirebaseAdminConfig,
  type MasterAdminSession,
} from '../utils/firebaseAdmin';
import { ErrorBoundary } from './ErrorBoundary';
import { SecurityAdminDashboard } from './SecurityAdminDashboard';

interface AdminAccessPanelProps {
  apiBase: string;
  adminConfig: FirebaseAdminConfig;
  adminSession: MasterAdminSession | null;
  onAdminSessionChange: (session: MasterAdminSession | null) => void;
  onUpdateAdminConfig: (updater: (prev: FirebaseAdminConfig) => FirebaseAdminConfig) => void;
  onStatus: (msg: string) => void;
  onBanListChanged: () => void;
}

function formatAuditTime(ms: number): string {
  if (!ms) return 'Just now';
  try {
    return new Date(ms).toLocaleString();
  } catch {
    return 'Recently';
  }
}

export const AdminAccessPanel: React.FC<AdminAccessPanelProps> = ({
  apiBase,
  adminConfig,
  adminSession,
  onAdminSessionChange,
  onUpdateAdminConfig,
  onStatus,
  onBanListChanged,
}) => {
  const [attempts, setAttempts] = useState<AdminLoginAttemptRecord[]>([]);
  const [bans, setBans] = useState<BannedClientRecord[]>([]);
  const [loading, setLoading] = useState(false);
  const [reauthing, setReauthing] = useState(false);
  const [clientTelemetry, setClientTelemetry] = useState<ClientAuditTelemetry | null>(null);
  const [allowedEmailsDraft, setAllowedEmailsDraft] = useState(
    (adminConfig.allowedAdminEmails || []).join(', '),
  );
  const [banType, setBanType] = useState<'IP' | 'DEVICE'>('IP');
  const [banTarget, setBanTarget] = useState('');
  const [banReason, setBanReason] = useState('Suspicious or unauthorized login attempt');

  useEffect(() => {
    setAllowedEmailsDraft((adminConfig.allowedAdminEmails || []).join(', '));
  }, [adminConfig.allowedAdminEmails]);

  useEffect(() => {
    let active = true;
    getClientAuditTelemetry(apiBase)
      .then((t) => {
        if (active) setClientTelemetry(t);
      })
      .catch(() => undefined);
    return () => {
      active = false;
    };
  }, [apiBase]);

  const refreshAll = useCallback(async () => {
    if (!adminSession?.emailVerified) return;
    setLoading(true);
    try {
      const [attList, banList, telemetry] = await Promise.all([
        fetchAdminLoginAttempts(40),
        fetchBannedClients(),
        getClientAuditTelemetry(apiBase).catch(() => null),
      ]);
      setAttempts(attList);
      setBans(banList);
      if (telemetry) setClientTelemetry(telemetry);
    } catch (err) {
      onStatus(err instanceof Error ? err.message : 'Could not load Firebase access logs.');
    } finally {
      setLoading(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [adminSession?.emailVerified, apiBase]);

  useEffect(() => {
    if (adminSession?.emailVerified) {
      void refreshAll();
    }
  }, [adminSession?.emailVerified, refreshAll]);

  const handleBan = async (payload: {
    banType: 'IP' | 'DEVICE';
    targetValue: string;
    reason: string;
    email?: string;
    deviceInfo?: string;
  }) => {
    try {
      const created = await banClientInFirebase(payload);
      onStatus(`Banned ${created.banType}: ${created.targetValue}`);
      await refreshAll();
      onBanListChanged();
    } catch (err) {
      onStatus(err instanceof Error ? err.message : 'Could not apply ban.');
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
      <div
        style={{
          padding: 10,
          borderRadius: 10,
          background: 'var(--surface-2)',
          border: '1px solid var(--border)',
          display: 'flex',
          flexDirection: 'column',
          gap: 6,
        }}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
          <strong style={{ fontSize: 12 }}>Firebase Admin Email Connection</strong>
          <span
            data-testid="admin-firebase-email-status-badge"
            style={{
              fontSize: 10,
              fontWeight: 700,
              padding: '2px 8px',
              borderRadius: 999,
              background: adminSession?.emailVerified ? 'rgba(34,197,94,0.18)' : 'rgba(148,163,184,0.18)',
              border: `1px solid ${adminSession?.emailVerified ? 'rgba(34,197,94,0.45)' : 'rgba(148,163,184,0.4)'}`,
              color: adminSession?.emailVerified ? '#4ade80' : 'var(--text-muted)',
            }}
          >
            {adminSession?.emailVerified ? 'Firebase Connected' : 'Sign In Required'}
          </span>
        </div>
        <div className="card-meta">
          Primary Firebase Admin:{' '}
          <strong>{adminConfig.adminEmail || adminSession?.email || 'Resolved via Firebase'}</strong>
        </div>
        <input
          className="field"
          type="email"
          data-testid="admin-primary-email-input"
          disabled={!adminSession?.emailVerified}
          placeholder={adminSession?.email || 'Primary Firebase Admin Gmail'}
          value={adminConfig.adminEmail || ''}
          onChange={(e) => {
            const val = e.target.value.trim().toLowerCase().slice(0, 160);
            onUpdateAdminConfig((prev) => ({ ...prev, adminEmail: val }));
          }}
        />
        <input
          className="field"
          disabled={!adminSession?.emailVerified}
          placeholder="Authorized Admin Gmail list (comma-separated)"
          value={allowedEmailsDraft}
          onChange={(e) => {
            const raw = e.target.value;
            setAllowedEmailsDraft(raw);
            const parsed = Array.from(
              new Set(
                raw
                  .split(/[,;\n]+/)
                  .map((v) => v.trim().toLowerCase())
                  .filter((v) => v.includes('@')),
              ),
            ).slice(0, 10);
            onUpdateAdminConfig((prev) => ({ ...prev, allowedAdminEmails: parsed }));
          }}
        />
        <div className="card-meta">
          Tap &ldquo;Publish All Changes to Firebase&rdquo; below to save updated admin emails.
        </div>
        {clientTelemetry && (
          <div className="card-meta" style={{ wordBreak: 'break-word' }}>
            Current Client IP: <strong>{clientTelemetry.ipAddress}</strong> • Device ID:{' '}
            <strong>{clientTelemetry.deviceId}</strong>
          </div>
        )}
      </div>

      {/* Manual IP / Device Ban Form */}
      <div
        style={{
          padding: 10,
          borderRadius: 10,
          background: 'var(--surface-2)',
          border: '1px solid var(--border)',
          display: 'flex',
          flexDirection: 'column',
          gap: 6,
        }}
      >
        <strong style={{ fontSize: 12 }}>Ban IP Address or Device ID</strong>
        <div style={{ display: 'flex', gap: 6 }}>
          <button
            className={`mini-btn ${banType === 'IP' ? 'play' : ''}`}
            style={{ flex: 1, justifyContent: 'center' }}
            onClick={() => setBanType('IP')}
          >
            <Globe size={12} /> IP Address
          </button>
          <button
            className={`mini-btn ${banType === 'DEVICE' ? 'play' : ''}`}
            style={{ flex: 1, justifyContent: 'center' }}
            onClick={() => setBanType('DEVICE')}
          >
            <Laptop size={12} /> Device ID
          </button>
        </div>
        <input
          className="field"
          placeholder={banType === 'IP' ? 'Target IP (e.g. 103.45.12.8)' : 'Target Device ID'}
          value={banTarget}
          onChange={(e) => setBanTarget(e.target.value)}
        />
        <input
          className="field"
          placeholder="Ban reason (displayed to blocked client)"
          value={banReason}
          onChange={(e) => setBanReason(e.target.value)}
        />
        <button
          className="mini-btn"
          style={{
            justifyContent: 'center',
            background: 'rgba(239,68,68,0.18)',
            borderColor: 'rgba(239,68,68,0.55)',
            color: '#f87171',
          }}
          disabled={!adminSession?.emailVerified || !banTarget.trim()}
          onClick={async () => {
            await handleBan({
              banType,
              targetValue: banTarget,
              reason: banReason,
            });
            setBanTarget('');
          }}
        >
          <Ban size={12} /> Apply {banType} Ban Now
        </button>
      </div>

      {/* Login Attempts Audit Trail */}
      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          gap: 6,
          flexWrap: 'wrap',
        }}
      >
        <strong style={{ fontSize: 12 }}>
          <ShieldAlert size={13} style={{ verticalAlign: 'middle', marginRight: 4 }} />
          AdminAuthLog ({attempts.length})
        </strong>
        <div style={{ display: 'flex', gap: 6 }}>
          <button
            className="mini-btn play"
            disabled={reauthing}
            onClick={async () => {
              setReauthing(true);
              try {
                const session = await signInMasterAdminWithGoogle(apiBase);
                onAdminSessionChange(session);
                onStatus(`Logged Firebase login attempt to AdminAuthLog (${session.email}).`);
                await refreshAll();
              } catch (err) {
                onAdminSessionChange(null);
                onStatus(err instanceof Error ? err.message : 'Firebase login attempt failed.');
              } finally {
                setReauthing(false);
              }
            }}
          >
            {reauthing ? 'Signing in…' : 'Verify / Switch Google'}
          </button>
          {adminSession?.emailVerified && (
            <button
              className="mini-btn"
              disabled={reauthing || loading}
              onClick={async () => {
                setReauthing(true);
                try {
                  const logged = await logAdminAuthAttemptToFirebase({
                    apiBase,
                    uid: adminSession.uid,
                    email: adminSession.email,
                    status: 'SUCCESS',
                    reason: 'Manual Master Admin audit checkpoint recorded in AdminAuthLog.',
                  });
                  onStatus(
                    logged
                      ? 'Recorded current IP & device fingerprint checkpoint to AdminAuthLog.'
                      : 'Could not write checkpoint to AdminAuthLog.',
                  );
                  await refreshAll();
                } finally {
                  setReauthing(false);
                }
              }}
            >
              Log Check
            </button>
          )}
          <button
            className="mini-btn"
            disabled={!adminSession?.emailVerified || loading}
            onClick={() => void refreshAll()}
          >
            <RefreshCw size={12} /> {loading ? 'Loading…' : 'Refresh'}
          </button>
        </div>
      </div>

      {!adminSession?.emailVerified ? (
        <div className="card-meta">
          Sign in with your verified Firebase Admin Google account to inspect AdminAuthLog (IP,
          email, device fingerprint, timestamp) and manage banList.
        </div>
      ) : attempts.length === 0 ? (
        <div className="card-meta">
          {loading ? 'Fetching audit logs…' : 'No login attempts recorded yet.'}
        </div>
      ) : (
        <div
          style={{
            display: 'flex',
            flexDirection: 'column',
            gap: 6,
            maxHeight: 220,
            overflowY: 'auto',
          }}
        >
          {attempts.map((log) => {
            const ok = log.status === 'SUCCESS';
            return (
              <div
                key={log.id}
                style={{
                  padding: 8,
                  borderRadius: 10,
                  background: ok ? 'rgba(34,197,94,0.08)' : 'rgba(239,68,68,0.10)',
                  border: `1px solid ${ok ? 'rgba(34,197,94,0.35)' : 'rgba(239,68,68,0.4)'}`,
                  display: 'flex',
                  flexDirection: 'column',
                  gap: 4,
                  fontSize: 11,
                }}
              >
                <div
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    gap: 6,
                  }}
                >
                  <strong style={{ overflow: 'hidden', textOverflow: 'ellipsis' }}>
                    {log.email || '(no email)'}
                  </strong>
                  <span style={{ color: ok ? '#4ade80' : '#f87171', fontWeight: 700 }}>
                    {log.status}
                  </span>
                </div>
                <div className="card-meta">
                  IP: <strong>{log.ipAddress}</strong> • {log.platform.toUpperCase()} •{' '}
                  {formatAuditTime(log.attemptedAtMs)}
                </div>
                <div className="card-meta" style={{ wordBreak: 'break-word' }}>
                  Fingerprint: {log.deviceFingerprint || log.deviceId} • {log.deviceInfo || 'Unknown'}
                </div>
                {log.reason && <div>{log.reason}</div>}
                <div style={{ display: 'flex', gap: 6, marginTop: 2 }}>
                  {log.ipAddress && log.ipAddress !== 'unknown' && (
                    <button
                      className="mini-btn"
                      onClick={() =>
                        void handleBan({
                          banType: 'IP',
                          targetValue: log.ipAddress,
                          reason: `Banned IP from login attempt by ${log.email}`,
                          email: log.email,
                          deviceInfo: log.deviceInfo,
                        })
                      }
                    >
                      <Ban size={11} /> Ban IP
                    </button>
                  )}
                  {log.deviceId && (
                    <button
                      className="mini-btn"
                      onClick={() =>
                        void handleBan({
                          banType: 'DEVICE',
                          targetValue: log.deviceId,
                          reason: `Banned Device from login attempt by ${log.email}`,
                          email: log.email,
                          deviceInfo: log.deviceInfo,
                        })
                      }
                    >
                      <Laptop size={11} /> Ban Device
                    </button>
                  )}
                  <button
                    className="mini-btn"
                    style={{ marginLeft: 'auto' }}
                    title="Delete audit log"
                    onClick={async () => {
                      try {
                        await deleteAdminLoginAttempt(log.id);
                        setAttempts((prev) => prev.filter((x) => x.id !== log.id));
                        onStatus('Deleted login audit entry.');
                      } catch (err) {
                        onStatus(err instanceof Error ? err.message : 'Delete failed.');
                      }
                    }}
                  >
                    <Trash2 size={11} />
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Active Banned Clients */}
      <strong style={{ fontSize: 12, marginTop: 4 }}>Active IP & Device Bans ({bans.length})</strong>
      {bans.length === 0 ? (
        <div className="card-meta">No banned IPs or devices right now.</div>
      ) : (
        <div
          style={{
            display: 'flex',
            flexDirection: 'column',
            gap: 6,
            maxHeight: 160,
            overflowY: 'auto',
          }}
        >
          {bans.map((ban) => (
            <div
              key={ban.banKey}
              style={{
                padding: 8,
                borderRadius: 10,
                background: 'var(--surface-2)',
                border: '1px solid var(--border)',
                display: 'flex',
                alignItems: 'center',
                gap: 8,
                fontSize: 11,
              }}
            >
              <div style={{ flex: 1, minWidth: 0 }}>
                <div style={{ fontWeight: 700, overflow: 'hidden', textOverflow: 'ellipsis' }}>
                  [{ban.banType}] {ban.targetValue}
                </div>
                <div className="card-meta">
                  {ban.reason} • {formatAuditTime(ban.createdAtMs)}
                </div>
                {(ban.email || ban.deviceInfo) && (
                  <div className="card-meta">
                    {[ban.email, ban.deviceInfo].filter(Boolean).join(' • ')}
                  </div>
                )}
              </div>
              <button
                className="mini-btn play"
                onClick={async () => {
                  try {
                    await unbanClientInFirebase(ban.banKey);
                    setBans((prev) => prev.filter((x) => x.banKey !== ban.banKey));
                    onStatus(`Unbanned ${ban.banType}: ${ban.targetValue}`);
                    onBanListChanged();
                  } catch (err) {
                    onStatus(err instanceof Error ? err.message : 'Could not unban.');
                  }
                }}
              >
                <CheckCircle2 size={12} /> Unban
              </button>
            </div>
          ))}
        </div>
      )}

      {adminSession?.emailVerified && (
        <div style={{ marginTop: 8, paddingTop: 10, borderTop: '1px solid rgba(255,255,255,0.1)' }}>
          <ErrorBoundary title="Cloudflare Security Studio Recovery">
            <SecurityAdminDashboard onStatus={onStatus} />
          </ErrorBoundary>
        </div>
      )}
    </div>
  );
};
