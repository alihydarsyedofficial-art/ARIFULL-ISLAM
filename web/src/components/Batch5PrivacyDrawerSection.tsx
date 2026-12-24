import React, { useRef, useState } from 'react';
import {
  Clock,
  Download,
  EyeOff,
  Monitor,
  Shield,
  Upload,
  Users,
} from 'lucide-react';
import {
  BREAK_INTERVAL_OPTIONS,
  type Batch5PrivacyPrefs,
  DAILY_LIMIT_OPTIONS,
  FAMILY_PROFILES,
  type FamilyProfileDef,
  exportLocalBackupJson,
  formatMinutesLabel,
  importLocalBackupJson,
  isElectronDesktopEnv,
  saveBatch5Prefs,
} from '../utils/batch5PrivacyStore';

export interface Batch5PrivacyDrawerSectionProps {
  prefs: Batch5PrivacyPrefs;
  todayScreenTimeSec: number;
  onUpdatePrefs: (next: Batch5PrivacyPrefs) => void;
  onSelectProfile: (profile: FamilyProfileDef) => void;
  onBackupRestored: () => void;
}

/**
 * Clean obsidian-dark Privacy, Family & OS Integration card for Batch 5 (#42, #44, #45, #47, #50).
 */
export const Batch5PrivacyDrawerSection: React.FC<Batch5PrivacyDrawerSectionProps> = ({
  prefs,
  todayScreenTimeSec,
  onUpdatePrefs,
  onSelectProfile,
  onBackupRestored,
}) => {
  const fileRef = useRef<HTMLInputElement | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);
  const isElectron = isElectronDesktopEnv();

  const updateAndSave = (next: Batch5PrivacyPrefs) => {
    saveBatch5Prefs(next);
    onUpdatePrefs(next);
  };

  const pillBtn = (active: boolean): React.CSSProperties => ({
    minHeight: 34,
    padding: '4px 10px',
    borderRadius: 999,
    border: active ? '1px solid #ff4b6e' : '1px solid #262e45',
    background: active ? 'rgba(255, 75, 110, 0.16)' : '#121624',
    color: active ? '#ff8fa3' : '#cbd5e1',
    fontSize: 11.5,
    fontWeight: 600,
    cursor: 'pointer',
    display: 'inline-flex',
    alignItems: 'center',
    gap: 5,
    whiteSpace: 'nowrap',
  });

  const usedMin = Math.floor(todayScreenTimeSec / 60);

  return (
    <section
      className="control-panel-section-card"
      data-testid="b5-privacy-section"
    >
      <div className="control-panel-section-header">
        <div className="control-panel-section-title">
          <Shield size={15} style={{ color: 'var(--primary)' }} />
          <span>Privacy, Family &amp; Backup</span>
        </div>
      </div>

      {/* #42 Incognito / Private Watch Mode */}
      <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
        <button
          type="button"
          style={pillBtn(prefs.incognitoMode)}
          data-testid="b5-incognito-btn"
          onClick={() => updateAndSave({ ...prefs, incognitoMode: !prefs.incognitoMode })}
        >
          <EyeOff size={13} />
          {prefs.incognitoMode ? 'Incognito ON (History Paused)' : 'Incognito Mode'}
        </button>
        <div className="card-meta">
          Pauses watch history, search history, and Continue Watching updates while enabled.
        </div>
      </div>

      {/* #45 Kids / Family Profiles */}
      <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
        <div className="card-meta" style={{ display: 'inline-flex', alignItems: 'center', gap: 5 }}>
          <Users size={13} /> Family Profile
        </div>
        <div className="chip-row">
          {FAMILY_PROFILES.map((profile) => (
            <button
              key={profile.id}
              type="button"
              style={pillBtn(prefs.activeProfileId === profile.id)}
              data-testid={`b5-profile-${profile.id}`}
              onClick={() => {
                updateAndSave({ ...prefs, activeProfileId: profile.id });
                onSelectProfile(profile);
              }}
            >
              {profile.label}
            </button>
          ))}
        </div>
      </div>

      {/* #44 Screen Time Limit & Break Reminder */}
      <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
        <div className="card-meta" style={{ display: 'inline-flex', alignItems: 'center', gap: 5 }}>
          <Clock size={13} /> Break Reminder · Today: {usedMin}m
        </div>
        <div className="chip-row">
          {BREAK_INTERVAL_OPTIONS.map((min) => (
            <button
              key={min}
              type="button"
              style={pillBtn(prefs.breakReminderMinutes === min)}
              data-testid={`b5-break-${min}`}
              onClick={() => updateAndSave({ ...prefs, breakReminderMinutes: min })}
            >
              {formatMinutesLabel(min)}
            </button>
          ))}
        </div>
        <div className="card-meta">Daily Limit</div>
        <div className="chip-row">
          {DAILY_LIMIT_OPTIONS.map((min) => (
            <button
              key={min}
              type="button"
              style={pillBtn(prefs.dailyLimitMinutes === min)}
              data-testid={`b5-daily-${min}`}
              onClick={() => updateAndSave({ ...prefs, dailyLimitMinutes: min })}
            >
              {formatMinutesLabel(min)}
            </button>
          ))}
        </div>
      </div>

      {/* #47 Local JSON Backup & Restore */}
      <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
        <button
          type="button"
          style={pillBtn(false)}
          data-testid="b5-backup-export-btn"
          onClick={() => {
            const res = exportLocalBackupJson();
            setFeedback(res.ok ? `Exported ${res.filename}` : res.error);
          }}
        >
          <Download size={13} /> Export Backup (.json)
        </button>
        <button
          type="button"
          style={pillBtn(false)}
          data-testid="b5-backup-import-btn"
          onClick={() => fileRef.current?.click()}
        >
          <Upload size={13} /> Restore Backup
        </button>
        <input
          ref={fileRef}
          type="file"
          accept=".json,application/json"
          style={{ display: 'none' }}
          onChange={(e) => {
            const file = e.target.files?.[0];
            if (!file) return;
            void file.text().then((text) => {
              const res = importLocalBackupJson(text);
              if (res.ok) {
                setFeedback(`Restored ${res.restoredKeys} setting groups.`);
                onBackupRestored();
              } else {
                setFeedback(res.error);
              }
            });
            e.target.value = '';
          }}
        />
      </div>

      {feedback && (
        <div className="card-meta" style={{ color: '#93c5fd' }} data-testid="b5-feedback">
          {feedback}
        </div>
      )}

      {/* #50 Electron System Tray & Shortcuts Status */}
      <div className="card-meta" style={{ display: 'inline-flex', alignItems: 'center', gap: 5 }}>
        <Monitor size={13} />
        {isElectron
          ? 'Windows System Tray & media keys active (Ctrl+Shift+P Play/Pause).'
          : 'System Tray & global media keys activate automatically inside the Windows .exe build.'}
      </div>
    </section>
  );
};
