import React, { useRef, useState } from 'react';
import {
  Ban,
  KeyRound,
  RefreshCw,
  ShieldCheck,
  User,
} from 'lucide-react';
import {
  resolveActiveLogoSrc,
  signInMasterAdminWithGoogle,
  type FirebaseAdminConfig,
  type MasterAdminSession,
} from '../utils/firebaseAdmin';
import {
  MAX_WRONG_ACTIVATION_ATTEMPTS,
  normalizeActivationCode,
  redeemWebActivationCode,
  savedWebCode,
  savedWebNickname,
  type ActivationAccessState,
} from '../utils/webActivation';

interface ActivationGateModalProps {
  state: ActivationAccessState;
  adminConfig: FirebaseAdminConfig;
  apiBase: string;
  onAccessGranted: (next: Extract<ActivationAccessState, { status: 'allowed' }>) => void;
  onStateUpdate: (next: ActivationAccessState) => void;
  onRetryCheck: () => void;
  onAdminSignedIn: (session: MasterAdminSession) => void;
}

export const ActivationGateModal: React.FC<ActivationGateModalProps> = ({
  state,
  adminConfig,
  apiBase,
  onAccessGranted,
  onStateUpdate,
  onRetryCheck,
  onAdminSignedIn,
}) => {
  const [nickname, setNickname] = useState(() => savedWebNickname());
  const [code, setCode] = useState(() => savedWebCode());
  const [busy, setBusy] = useState(false);
  const [adminBusy, setAdminBusy] = useState(false);
  const [localError, setLocalError] = useState('');
  const [showAdminHint, setShowAdminHint] = useState(false);
  const tapCountRef = useRef(0);
  const lastTapMsRef = useRef(0);

  const logoSrc = resolveActiveLogoSrc(adminConfig);
  const appName = adminConfig.appDisplayName || 'TRICK A4IF TUBE';
  const promoTeam = adminConfig.promoTeamName || 'TRICK A4IF Team';

  const registerSecretTap = () => {
    const now = Date.now();
    if (now - lastTapMsRef.current > 2500) tapCountRef.current = 0;
    lastTapMsRef.current = now;
    tapCountRef.current += 1;
    if (tapCountRef.current >= 5) {
      tapCountRef.current = 0;
      setShowAdminHint(true);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (busy) return;
    setLocalError('');
    const cleanCode = normalizeActivationCode(code);
    setCode(cleanCode);
    setBusy(true);
    try {
      const res = await redeemWebActivationCode({
        rawCode: cleanCode,
        nickname,
        apiBase,
      });
      if (res.ok) {
        onAccessGranted(res.state);
      } else if (res.blocked && res.ban) {
        onStateUpdate({ status: 'blocked', ban: res.ban });
      } else {
        setLocalError(res.error);
        if (state.status === 'requires_activation') {
          onStateUpdate({
            ...state,
            errorMessage: res.error,
            attemptsUsed: res.attemptsUsed,
          });
        }
      }
    } finally {
      setBusy(false);
    }
  };

  const handleAdminSignIn = async () => {
    if (adminBusy) return;
    setAdminBusy(true);
    setLocalError('');
    try {
      const session = await signInMasterAdminWithGoogle(apiBase);
      onAdminSignedIn(session);
      onAccessGranted({
        status: 'allowed',
        reason: 'ADMIN_VERIFIED',
        code: '',
        expiresAtMs: 0,
      });
    } catch (err) {
      setLocalError(
        err instanceof Error ? err.message : 'Master Admin Google Sign-In failed.',
      );
    } finally {
      setAdminBusy(false);
    }
  };

  const displayedError =
    localError || (state.status === 'requires_activation' ? state.errorMessage : '');
  const attemptsUsed =
    state.status === 'requires_activation' ? state.attemptsUsed : 0;
  const maxAttempts =
    state.status === 'requires_activation'
      ? state.maxAttempts
      : MAX_WRONG_ACTIVATION_ATTEMPTS;
  const attemptsLeft = Math.max(0, maxAttempts - attemptsUsed);

  return (
    <div
      style={{
        position: 'fixed',
        inset: 0,
        zIndex: 9999,
        display: 'flex',
        alignItems: 'flex-start',
        justifyContent: 'center',
        padding: '14px 14px 36px',
        background:
          'radial-gradient(circle at top, rgba(34,211,238,0.16), transparent 55%), #05070e',
        color: '#f5f7ff',
        overflowY: 'auto',
        WebkitOverflowScrolling: 'touch',
      }}
      data-testid="web-activation-gate"
    >
      <div
        style={{
          width: '100%',
          maxWidth: 440,
          borderRadius: 20,
          padding: 24,
          background: 'rgba(13, 18, 32, 0.94)',
          border:
            state.status === 'blocked'
              ? '1px solid rgba(251,113,133,0.45)'
              : '1px solid rgba(148,163,184,0.22)',
          boxShadow: '0 24px 60px rgba(0,0,0,0.65)',
          display: 'flex',
          flexDirection: 'column',
          gap: 16,
        }}
      >
        {/* Brand Header (tap logo 5x to reveal hidden Master Admin Sign-In) */}
        <div
          onClick={registerSecretTap}
          data-testid="activation-gate-logo"
          style={{
            display: 'flex',
            flexDirection: 'column',
            alignItems: 'center',
            gap: 8,
            cursor: 'pointer',
            userSelect: 'none',
          }}
        >
          {logoSrc ? (
            <img
              src={logoSrc}
              alt={appName}
              style={{
                width: 64,
                height: 64,
                borderRadius: 16,
                objectFit: 'cover',
                border: '1px solid rgba(255,255,255,0.16)',
              }}
            />
          ) : (
            <div
              style={{
                width: 64,
                height: 64,
                borderRadius: 16,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                background: 'rgba(34,211,238,0.16)',
                color: '#22d3ee',
              }}
            >
              <ShieldCheck size={32} />
            </div>
          )}
          <div style={{ fontSize: 19, fontWeight: 800, letterSpacing: '0.04em' }}>
            {appName}
          </div>
          <div style={{ fontSize: 12, color: '#9aa2bf', textAlign: 'center' }}>
            {state.status === 'checking'
              ? 'Verifying access with secure cloud registry…'
              : state.status === 'blocked'
                ? 'Access Restricted'
                : 'Enter your Nickname & Activation Code to unlock Web mode'}
          </div>
        </div>

        {/* Hidden Master Admin Google Sign-In — anchored near the TOP once revealed by 5 logo taps */}
        {showAdminHint && (
          <button
            type="button"
            onClick={handleAdminSignIn}
            disabled={adminBusy}
            data-testid="activation-admin-signin-btn"
            style={{
              minHeight: 48,
              width: '100%',
              borderRadius: 12,
              border: '1px solid rgba(34,211,238,0.45)',
              background: 'rgba(34,211,238,0.16)',
              color: '#e0f2fe',
              fontSize: 13,
              fontWeight: 700,
              cursor: adminBusy ? 'wait' : 'pointer',
            }}
          >
            {adminBusy
              ? 'Opening Master Admin Sign-In…'
              : 'Master Admin Google Sign-In'}
          </button>
        )}

        {/* Checking state */}
        {state.status === 'checking' && (
          <div
            style={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              gap: 10,
              padding: '20px 0',
              color: '#9aa2bf',
              fontSize: 13,
            }}
          >
            <RefreshCw size={18} className="spin" /> Checking license &amp; device status…
          </div>
        )}

        {/* Blocked / 2-Strike Permanent Ban screen */}
        {state.status === 'blocked' && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            <div
              style={{
                padding: 14,
                borderRadius: 14,
                background: 'rgba(251,113,133,0.12)',
                border: '1px solid rgba(251,113,133,0.35)',
                color: '#fecdd3',
                display: 'flex',
                flexDirection: 'column',
                gap: 6,
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: 8, fontWeight: 700 }}>
                <Ban size={18} /> Permanently Blocked
              </div>
              <div style={{ fontSize: 13 }}>
                {state.ban.reason || 'This browser/IP has been restricted by Admin.'}
              </div>
              <div style={{ fontSize: 11, opacity: 0.85, wordBreak: 'break-all' }}>
                Type: {state.ban.banType} • Device ID: {state.ban.deviceId || '—'}
                {state.ban.ipAddress && state.ban.ipAddress !== 'unknown'
                  ? ` • IP: ${state.ban.ipAddress}`
                  : ''}
              </div>
            </div>
            {(adminConfig.supportEmail || adminConfig.supportWhatsapp) && (
              <div style={{ fontSize: 12, color: '#9aa2bf', textAlign: 'center' }}>
                Need help? Contact Admin:{' '}
                {[adminConfig.supportEmail, adminConfig.supportWhatsapp]
                  .filter(Boolean)
                  .join(' • ')}
              </div>
            )}
            <button
              type="button"
              onClick={onRetryCheck}
              style={{
                minHeight: 48,
                borderRadius: 12,
                border: '1px solid rgba(148,163,184,0.3)',
                background: 'rgba(255,255,255,0.06)',
                color: '#f5f7ff',
                fontWeight: 600,
                cursor: 'pointer',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                gap: 8,
              }}
            >
              <RefreshCw size={16} /> Check Unblock Status
            </button>
          </div>
        )}

        {/* Requires Activation Form */}
        {state.status === 'requires_activation' && (
          <form onSubmit={handleSubmit} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            <label style={{ display: 'flex', flexDirection: 'column', gap: 6, fontSize: 12 }}>
              <span style={{ color: '#cbd5e1', display: 'flex', alignItems: 'center', gap: 6 }}>
                <User size={14} /> Nickname
              </span>
              <input
                type="text"
                value={nickname}
                onChange={(e) => setNickname(e.target.value.slice(0, 60))}
                placeholder="Enter your name"
                autoComplete="nickname"
                required
                data-testid="activation-nickname-input"
                style={{
                  minHeight: 48,
                  padding: '0 14px',
                  borderRadius: 12,
                  border: '1px solid rgba(148,163,184,0.28)',
                  background: 'rgba(255,255,255,0.05)',
                  color: '#f5f7ff',
                  fontSize: 14,
                }}
              />
            </label>

            <label style={{ display: 'flex', flexDirection: 'column', gap: 6, fontSize: 12 }}>
              <span style={{ color: '#cbd5e1', display: 'flex', alignItems: 'center', gap: 6 }}>
                <KeyRound size={14} /> Activation Code
              </span>
              <input
                type="text"
                value={code}
                onChange={(e) => setCode(normalizeActivationCode(e.target.value).slice(0, 40))}
                placeholder="TA4-XXXX-XXXX"
                autoCapitalize="characters"
                spellCheck={false}
                required
                data-testid="activation-code-input"
                style={{
                  minHeight: 48,
                  padding: '0 14px',
                  borderRadius: 12,
                  border: '1px solid rgba(148,163,184,0.28)',
                  background: 'rgba(255,255,255,0.05)',
                  color: '#f5f7ff',
                  fontSize: 15,
                  fontFamily: 'ui-monospace, SFMono-Regular, Menlo, monospace',
                  letterSpacing: '0.08em',
                }}
              />
            </label>

            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                fontSize: 11,
                color: attemptsLeft <= 1 ? '#fbbf24' : '#9aa2bf',
              }}
            >
              <span>Platform: WEB (Synced with APK)</span>
              <span>
                Attempts left: {attemptsLeft}/{maxAttempts}
              </span>
            </div>

            {displayedError && (
              <div
                role="alert"
                style={{
                  padding: '10px 12px',
                  borderRadius: 10,
                  background: 'rgba(251,113,133,0.14)',
                  border: '1px solid rgba(251,113,133,0.35)',
                  color: '#fecdd3',
                  fontSize: 12,
                }}
              >
                {displayedError}
              </div>
            )}

            <button
              type="submit"
              disabled={busy}
              data-testid="activation-submit-btn"
              style={{
                minHeight: 48,
                borderRadius: 12,
                border: 'none',
                background: 'linear-gradient(135deg, #06b6d4, #2563eb)',
                color: '#fff',
                fontWeight: 700,
                fontSize: 14,
                cursor: busy ? 'wait' : 'pointer',
              }}
            >
              {busy ? 'Verifying…' : 'Activate & Enter'}
            </button>
          </form>
        )}

        {/* Footer secret tap area */}
        <div
          style={{
            borderTop: '1px solid rgba(148,163,184,0.14)',
            paddingTop: 10,
            display: 'flex',
            flexDirection: 'column',
            alignItems: 'center',
          }}
        >
          <div
            onClick={registerSecretTap}
            style={{ fontSize: 11, color: '#64748b', cursor: 'pointer', userSelect: 'none' }}
          >
            Secured by {promoTeam} • Live Cloud Sync
          </div>
        </div>
      </div>
    </div>
  );
};
