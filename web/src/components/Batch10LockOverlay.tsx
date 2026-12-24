import React, { useState } from 'react';
import { Lock } from 'lucide-react';
import {
  type Batch10SystemPrefs,
  verifySaltedPin,
} from '../utils/batch10SystemStore';

interface Batch10LockOverlayProps {
  prefs: Batch10SystemPrefs;
  onUnlocked: () => void;
}

export const Batch10LockOverlay: React.FC<Batch10LockOverlayProps> = ({
  prefs,
  onUnlocked,
}) => {
  const [pinInput, setPinInput] = useState('');
  const [errorMsg, setErrorMsg] = useState('');
  const [verifying, setVerifying] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!pinInput.trim()) {
      setErrorMsg('Enter your PIN to unlock.');
      return;
    }
    setVerifying(true);
    setErrorMsg('');
    try {
      const ok = await verifySaltedPin(pinInput, prefs);
      if (ok) {
        setPinInput('');
        onUnlocked();
      } else {
        setErrorMsg('Incorrect PIN. Please try again.');
      }
    } finally {
      setVerifying(false);
    }
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="App Locked"
      style={{
        position: 'fixed',
        inset: 0,
        zIndex: 9999,
        background: 'rgba(8, 8, 12, 0.96)',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        padding: 16,
      }}
    >
      <form
        onSubmit={handleSubmit}
        style={{
          width: '100%',
          maxWidth: 340,
          background: 'var(--surface, #14141b)',
          border: '1px solid var(--border, rgba(255,255,255,0.16))',
          borderRadius: 16,
          padding: 20,
          display: 'flex',
          flexDirection: 'column',
          gap: 12,
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
          <Lock size={18} color="var(--primary)" />
          <strong style={{ fontSize: 16 }}>App Auto-Locked</strong>
        </div>
        <div style={{ fontSize: 12.5, color: 'var(--muted)' }}>
          Locked after {prefs.autoLockMinutes} min of inactivity. Enter your local PIN to continue.
        </div>
        <input
          type="password"
          inputMode="numeric"
          autoFocus
          className="field"
          value={pinInput}
          placeholder="4–8 digit PIN"
          onChange={(e) => setPinInput(e.target.value.replace(/\D/g, '').slice(0, 8))}
          aria-label="Unlock PIN"
        />
        {errorMsg && (
          <div style={{ fontSize: 12, color: '#fb7185' }}>{errorMsg}</div>
        )}
        <button
          type="submit"
          className="mini-btn play"
          disabled={verifying}
          style={{ justifyContent: 'center', minHeight: 42 }}
        >
          {verifying ? 'Verifying…' : 'Unlock'}
        </button>
      </form>
    </div>
  );
};
