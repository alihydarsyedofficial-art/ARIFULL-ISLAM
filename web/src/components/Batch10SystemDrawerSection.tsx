import React, { useMemo, useState } from 'react';
import {
  Activity,
  ChevronDown,
  ChevronUp,
  Copy,
  Link2,
  Lock,
  Monitor,
  Palette,
  RefreshCw,
  Shield,
  Users,
} from 'lucide-react';
import {
  BATCH10_ACCENT_PRESETS,
  type Batch10SystemPrefs,
  type FamilyProfileId,
  clearWorkerLatencySamples,
  cleanTrackingUrl,
  computeWorkerLatencyStats,
  createSaltedPinHash,
  hasPinConfigured,
  loadFeatureUsageStats,
  resetFeatureUsageStats,
} from '../utils/batch10SystemStore';

interface Batch10SystemDrawerSectionProps {
  prefs: Batch10SystemPrefs;
  isAdminAuthorized: boolean;
  announcementEnabled: boolean;
  onUpdatePrefs: (next: Batch10SystemPrefs) => void;
  onSwitchProfile: (profile: FamilyProfileId) => void;
  onLockNow: () => void;
  onProbeWorkerLatency: () => Promise<void>;
}

const LOCK_OPTIONS = [0, 1, 5, 15, 30];

function formatDateTimeLocal(ms: number): string {
  if (!ms || ms <= 0) return '';
  const d = new Date(ms);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export const Batch10SystemDrawerSection: React.FC<Batch10SystemDrawerSectionProps> = ({
  prefs,
  isAdminAuthorized,
  announcementEnabled,
  onUpdatePrefs,
  onSwitchProfile,
  onLockNow,
  onProbeWorkerLatency,
}) => {
  const [expanded, setExpanded] = useState(false);
  const [adminTelemetryOpen, setAdminTelemetryOpen] = useState(false);
  const [pinDraft, setPinDraft] = useState('');
  const [pinStatus, setPinStatus] = useState('');
  const [rawLinkInput, setRawLinkInput] = useState('');
  const [copyStatus, setCopyStatus] = useState('');
  const [updateMsg, setUpdateMsg] = useState('');
  const [checkingUpdate, setCheckingUpdate] = useState(false);
  const [telemetryTick, setTelemetryTick] = useState(0);
  const [probing, setProbing] = useState(false);

  const isElectron = Boolean(window.venomElectron?.isDesktopApp);
  const pinSet = hasPinConfigured(prefs);

  const cleanedPreview = useMemo(() => cleanTrackingUrl(rawLinkInput), [rawLinkInput]);

  const usageStats = useMemo(
    () => loadFeatureUsageStats(),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [telemetryTick, adminTelemetryOpen],
  );
  const latencyStats = useMemo(
    () => computeWorkerLatencyStats(),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [telemetryTick, adminTelemetryOpen],
  );

  const handleSavePin = async () => {
    const res = await createSaltedPinHash(pinDraft);
    if (!res.ok) {
      setPinStatus(res.error);
      return;
    }
    onUpdatePrefs({
      ...prefs,
      pinSaltHex: res.saltHex,
      pinHashHex: res.hashHex,
      autoLockMinutes: prefs.autoLockMinutes > 0 ? prefs.autoLockMinutes : 5,
    });
    setPinDraft('');
    setPinStatus('PIN saved locally (salted SHA-256).');
  };

  const handleClearPin = () => {
    onUpdatePrefs({ ...prefs, pinSaltHex: '', pinHashHex: '', autoLockMinutes: 0 });
    setPinStatus('PIN removed and auto-lock disabled.');
  };

  const handleToggleTray = async () => {
    const nextVal = !prefs.minimizeToTray;
    onUpdatePrefs({ ...prefs, minimizeToTray: nextVal });
    if (window.venomElectron?.setMinimizeToTray) {
      await window.venomElectron.setMinimizeToTray(nextVal).catch(() => undefined);
    }
  };

  const handleCheckUpdate = async () => {
    if (!window.venomElectron?.checkAppUpdate) {
      setUpdateMsg('Desktop auto-update check is available only in Windows EXE.');
      return;
    }
    setCheckingUpdate(true);
    setUpdateMsg('');
    try {
      const res = await window.venomElectron.checkAppUpdate(prefs.updateManifestUrl);
      if (!res.ok) {
        setUpdateMsg(res.error || 'Update check failed.');
      } else if (res.updateAvailable) {
        setUpdateMsg(`Update available: v${res.latestVersion} (current v${res.currentVersion}).`);
      } else {
        setUpdateMsg(`Up to date (v${res.currentVersion}).`);
      }
    } catch {
      setUpdateMsg('Unable to reach release manifest.');
    } finally {
      setCheckingUpdate(false);
    }
  };

  const handleProbeLatency = async () => {
    setProbing(true);
    try {
      await onProbeWorkerLatency();
    } finally {
      setProbing(false);
      setTelemetryTick((t) => t + 1);
    }
  };

  const svgPoints = useMemo(() => {
    const samples = latencyStats.samples;
    if (samples.length === 0) return '';
    const w = 260;
    const h = 68;
    const maxVal = Math.max(200, latencyStats.maxMs);
    return samples
      .map((s, idx) => {
        const x = samples.length === 1 ? w / 2 : (idx / (samples.length - 1)) * w;
        const y = h - 4 - Math.min(1, s.latencyMs / maxVal) * (h - 10);
        return `${x.toFixed(1)},${y.toFixed(1)}`;
      })
      .join(' ');
  }, [latencyStats]);

  return (
    <section
      className="control-panel-section"
      style={{ marginTop: 10 }}
      aria-label="Profiles, Security, Accessibility & System"
    >
      <button
        type="button"
        onClick={() => setExpanded((v) => !v)}
        style={{
          width: '100%',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          background: 'transparent',
          border: 'none',
          color: 'var(--text)',
          padding: 0,
          cursor: 'pointer',
          minHeight: 36,
        }}
      >
        <span className="control-panel-section-title">
          <Shield size={15} color="var(--primary)" />
          Profiles, Lock &amp; Accessibility
        </span>
        {expanded ? <ChevronUp size={16} /> : <ChevronDown size={16} />}
      </button>

      {expanded && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 12, marginTop: 4 }}>
          {/* #91 Multi-Profile Family Switcher */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 12, color: 'var(--muted)' }}>
              <Users size={13} /> Family Profile (Local Isolated)
            </div>
            <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
              {(['ADULT', 'KIDS', 'GUEST'] as FamilyProfileId[]).map((pid) => {
                const active = prefs.activeProfile === pid;
                return (
                  <button
                    key={pid}
                    type="button"
                    className={`mini-btn ${active ? 'play' : ''}`}
                    onClick={() => onSwitchProfile(pid)}
                  >
                    {pid === 'ADULT' ? 'Adult' : pid === 'KIDS' ? 'Kids' : 'Guest'}
                  </button>
                );
              })}
            </div>
          </div>

          {/* #92 Auto-Lock After Inactivity */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 12, color: 'var(--muted)' }}>
              <Lock size={13} /> Auto-Lock After Inactivity
            </div>
            <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
              {LOCK_OPTIONS.map((min) => (
                <button
                  key={min}
                  type="button"
                  className={`mini-btn ${prefs.autoLockMinutes === min ? 'play' : ''}`}
                  onClick={() => onUpdatePrefs({ ...prefs, autoLockMinutes: min })}
                >
                  {min === 0 ? 'Off' : `${min}m`}
                </button>
              ))}
              {pinSet && (
                <button type="button" className="mini-btn" onClick={onLockNow}>
                  Lock Now
                </button>
              )}
            </div>
            <div style={{ display: 'flex', gap: 6, alignItems: 'center' }}>
              <input
                type="password"
                inputMode="numeric"
                className="field"
                value={pinDraft}
                placeholder={pinSet ? 'New 4–8 digit PIN' : 'Set 4–8 digit PIN'}
                onChange={(e) => setPinDraft(e.target.value.replace(/\D/g, '').slice(0, 8))}
                style={{ flex: 1 }}
              />
              <button type="button" className="mini-btn play" onClick={handleSavePin}>
                Save PIN
              </button>
              {pinSet && (
                <button type="button" className="mini-btn" onClick={handleClearPin}>
                  Clear
                </button>
              )}
            </div>
            {pinStatus && <div style={{ fontSize: 11.5, color: 'var(--muted)' }}>{pinStatus}</div>}
          </div>

          {/* #93 Custom Accent Color Picker */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 12, color: 'var(--muted)' }}>
              <Palette size={13} /> Accent Color (Obsidian Safe)
            </div>
            <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
              {BATCH10_ACCENT_PRESETS.map((preset) => {
                const selected = prefs.accentColorHex === preset.hex;
                return (
                  <button
                    key={preset.id}
                    type="button"
                    className={`mini-btn ${selected ? 'play' : ''}`}
                    onClick={() => onUpdatePrefs({ ...prefs, accentColorHex: preset.hex })}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: 5,
                      borderColor: selected && preset.hex ? preset.hex : undefined,
                    }}
                  >
                    <span
                      style={{
                        width: 10,
                        height: 10,
                        borderRadius: '50%',
                        background: preset.hex || '#e5e7eb',
                        display: 'inline-block',
                      }}
                    />
                    {preset.label}
                  </button>
                );
              })}
            </div>
          </div>

          {/* #94 UI Density & Font Scale + #95 High-Contrast */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8, flexWrap: 'wrap' }}>
              <span style={{ fontSize: 12, color: 'var(--muted)' }}>UI Density</span>
              <div style={{ display: 'flex', gap: 6 }}>
                <button
                  type="button"
                  className={`mini-btn ${prefs.uiDensity === 'COMFORT' ? 'play' : ''}`}
                  onClick={() => onUpdatePrefs({ ...prefs, uiDensity: 'COMFORT' })}
                >
                  Comfort
                </button>
                <button
                  type="button"
                  className={`mini-btn ${prefs.uiDensity === 'COMPACT' ? 'play' : ''}`}
                  onClick={() => onUpdatePrefs({ ...prefs, uiDensity: 'COMPACT' })}
                >
                  Compact
                </button>
              </div>
            </div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 12, color: 'var(--muted)' }}>
                <span>Font Scale</span>
                <span>{prefs.fontScale.toFixed(2)}x</span>
              </div>
              <input
                type="range"
                min={0.9}
                max={1.25}
                step={0.05}
                value={prefs.fontScale}
                onChange={(e) =>
                  onUpdatePrefs({ ...prefs, fontScale: Number.parseFloat(e.target.value) || 1.0 })
                }
                aria-label="Font Scale"
              />
            </div>
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8 }}>
              <span style={{ fontSize: 12, color: 'var(--muted)' }}>High-Contrast Borders &amp; Focus</span>
              <button
                type="button"
                className={`mini-btn ${prefs.highContrastMode ? 'play' : ''}`}
                onClick={() => onUpdatePrefs({ ...prefs, highContrastMode: !prefs.highContrastMode })}
              >
                {prefs.highContrastMode ? 'ON' : 'OFF'}
              </button>
            </div>
          </div>

          {/* #96 Tracking-Free Share Link Cleaner */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8 }}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6, fontSize: 12, color: 'var(--muted)' }}>
                <Link2 size={13} /> Clean Share Links
              </span>
              <button
                type="button"
                className={`mini-btn ${prefs.stripTrackingOnShare ? 'play' : ''}`}
                onClick={() =>
                  onUpdatePrefs({ ...prefs, stripTrackingOnShare: !prefs.stripTrackingOnShare })
                }
              >
                {prefs.stripTrackingOnShare ? 'Auto Strip ON' : 'OFF'}
              </button>
            </div>
            <div style={{ display: 'flex', gap: 6 }}>
              <input
                className="field"
                value={rawLinkInput}
                placeholder="Paste URL with si=, pp=, utm_* params"
                onChange={(e) => {
                  setRawLinkInput(e.target.value);
                  setCopyStatus('');
                }}
              />
              <button
                type="button"
                className="mini-btn"
                disabled={!cleanedPreview.valid}
                onClick={() => {
                  if (!cleanedPreview.valid || !navigator.clipboard) return;
                  navigator.clipboard
                    .writeText(cleanedPreview.cleaned)
                    .then(() =>
                      setCopyStatus(
                        cleanedPreview.removedParams.length > 0
                          ? `Removed: ${cleanedPreview.removedParams.join(', ')}`
                          : 'Copied clean URL.',
                      ),
                    )
                    .catch(() => setCopyStatus('Clipboard permission denied.'));
                }}
              >
                <Copy size={12} /> Copy
              </button>
            </div>
            {cleanedPreview.valid && rawLinkInput.trim() && (
              <div style={{ fontSize: 11.5, color: 'var(--muted)', wordBreak: 'break-all' }}>
                {cleanedPreview.cleaned}
                {copyStatus ? ` — ${copyStatus}` : ''}
              </div>
            )}
          </div>

          {/* #100 Windows EXE Tray & Real HTTPS Manifest Update Checker */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 12, color: 'var(--muted)' }}>
              <Monitor size={13} /> Desktop Tray &amp; Auto-Update {isElectron ? '(EXE)' : '(Desktop Only)'}
            </div>
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8 }}>
              <span style={{ fontSize: 12 }}>Minimize to System Tray</span>
              <button
                type="button"
                className={`mini-btn ${prefs.minimizeToTray ? 'play' : ''}`}
                disabled={!isElectron}
                onClick={handleToggleTray}
              >
                {prefs.minimizeToTray ? 'ON' : 'OFF'}
              </button>
            </div>
            <div style={{ display: 'flex', gap: 6 }}>
              <input
                className="field"
                value={prefs.updateManifestUrl}
                placeholder="HTTPS release manifest URL (version JSON)"
                onChange={(e) => onUpdatePrefs({ ...prefs, updateManifestUrl: e.target.value })}
              />
              <button
                type="button"
                className="mini-btn play"
                disabled={checkingUpdate}
                onClick={handleCheckUpdate}
              >
                <RefreshCw size={12} /> {checkingUpdate ? 'Checking' : 'Check'}
              </button>
            </div>
            {updateMsg && <div style={{ fontSize: 11.5, color: 'var(--muted)' }}>{updateMsg}</div>}
          </div>

          {/* #97, #98, #99 Admin-Only Telemetry, Schedule & Latency History */}
          {isAdminAuthorized && (
            <div
              style={{
                borderTop: '1px solid var(--border)',
                paddingTop: 10,
                display: 'flex',
                flexDirection: 'column',
                gap: 8,
              }}
            >
              <button
                type="button"
                onClick={() => setAdminTelemetryOpen((v) => !v)}
                style={{
                  width: '100%',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  background: 'transparent',
                  border: 'none',
                  color: 'var(--text)',
                  padding: 0,
                  cursor: 'pointer',
                  fontSize: 12.5,
                  fontWeight: 700,
                }}
              >
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                  <Activity size={13} color="var(--secondary)" /> Admin Telemetry &amp; Schedule
                </span>
                {adminTelemetryOpen ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
              </button>

              {adminTelemetryOpen && (
                <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                  {/* #97 Anonymized Feature Usage Stats */}
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                      <span style={{ fontSize: 11.5, color: 'var(--muted)' }}>
                        Anonymized Feature Counters (Local, Zero PII)
                      </span>
                      <button
                        type="button"
                        className="mini-btn"
                        onClick={() => {
                          resetFeatureUsageStats();
                          setTelemetryTick((t) => t + 1);
                        }}
                      >
                        Reset
                      </button>
                    </div>
                    {Object.keys(usageStats).length === 0 ? (
                      <div style={{ fontSize: 11.5, color: 'var(--muted)' }}>No feature events recorded yet.</div>
                    ) : (
                      <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
                        {Object.entries(usageStats).map(([k, v]) => (
                          <span
                            key={k}
                            style={{
                              fontSize: 11,
                              padding: '3px 7px',
                              borderRadius: 8,
                              border: '1px solid var(--border)',
                            }}
                          >
                            {k}: <strong>{v}</strong>
                          </span>
                        ))}
                      </div>
                    )}
                  </div>

                  {/* #98 Scheduled Announcement Window */}
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
                    <div style={{ fontSize: 11.5, color: 'var(--muted)' }}>
                      Announcement Schedule Window ({announcementEnabled ? 'Banner ON' : 'Banner OFF'})
                    </div>
                    <input
                      type="datetime-local"
                      className="field"
                      value={formatDateTimeLocal(prefs.announcementStartAtMs)}
                      aria-label="Announcement start time"
                      onChange={(e) => {
                        const ms = e.target.value ? new Date(e.target.value).getTime() : 0;
                        onUpdatePrefs({
                          ...prefs,
                          announcementStartAtMs: Number.isFinite(ms) ? ms : 0,
                        });
                      }}
                    />
                    <input
                      type="datetime-local"
                      className="field"
                      value={formatDateTimeLocal(prefs.announcementEndAtMs)}
                      aria-label="Announcement end time"
                      onChange={(e) => {
                        const ms = e.target.value ? new Date(e.target.value).getTime() : 0;
                        onUpdatePrefs({
                          ...prefs,
                          announcementEndAtMs: Number.isFinite(ms) ? ms : 0,
                        });
                      }}
                    />
                  </div>

                  {/* #99 Worker Latency & Error History SVG Chart */}
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 6 }}>
                      <span style={{ fontSize: 11.5, color: 'var(--muted)' }}>
                        24h Worker Latency ({latencyStats.count} req)
                      </span>
                      <div style={{ display: 'flex', gap: 5 }}>
                        <button type="button" className="mini-btn play" disabled={probing} onClick={handleProbeLatency}>
                          {probing ? 'Probing' : 'Probe'}
                        </button>
                        <button
                          type="button"
                          className="mini-btn"
                          onClick={() => {
                            clearWorkerLatencySamples();
                            setTelemetryTick((t) => t + 1);
                          }}
                        >
                          Clear
                        </button>
                      </div>
                    </div>
                    <div style={{ fontSize: 11.5, color: 'var(--muted)' }}>
                      Avg: <strong>{latencyStats.avgMs}ms</strong> · P95: <strong>{latencyStats.p95Ms}ms</strong> · Err:{' '}
                      <strong>{latencyStats.errorRatePct}%</strong>
                    </div>
                    {latencyStats.samples.length > 0 ? (
                      <svg
                        width="100%"
                        viewBox="0 0 260 68"
                        style={{
                          background: 'rgba(0,0,0,0.28)',
                          borderRadius: 10,
                          border: '1px solid var(--border)',
                        }}
                        role="img"
                        aria-label="Worker latency history chart"
                      >
                        <polyline
                          fill="none"
                          stroke="var(--primary)"
                          strokeWidth="2"
                          points={svgPoints}
                        />
                        {latencyStats.samples.map((s, idx) => {
                          if (s.ok) return null;
                          const maxVal = Math.max(200, latencyStats.maxMs);
                          const x =
                            latencyStats.samples.length === 1
                              ? 130
                              : (idx / (latencyStats.samples.length - 1)) * 260;
                          const y = 64 - Math.min(1, s.latencyMs / maxVal) * 58;
                          return <circle key={`${s.tsMs}-${idx}`} cx={x} cy={y} r="3" fill="#fb7185" />;
                        })}
                      </svg>
                    ) : (
                      <div style={{ fontSize: 11.5, color: 'var(--muted)' }}>
                        No live /api/yt samples recorded in the last 24h.
                      </div>
                    )}
                  </div>
                </div>
              )}
            </div>
          )}
        </div>
      )}
    </section>
  );
};
