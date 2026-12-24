import React from 'react';
import { Clock } from 'lucide-react';

export interface Batch5BreakOverlayProps {
  title: string;
  subtitle: string;
  onContinue: () => void;
  onDismissAndClose?: () => void;
}

/**
 * Calm obsidian-dark Screen Time / Break Reminder overlay (Batch 5 #44).
 */
export const Batch5BreakOverlay: React.FC<Batch5BreakOverlayProps> = ({
  title,
  subtitle,
  onContinue,
  onDismissAndClose,
}) => (
  <div
    data-testid="b5-break-overlay"
    role="dialog"
    aria-modal="true"
    style={{
      position: 'fixed',
      inset: 0,
      zIndex: 9500,
      background: 'rgba(5, 6, 12, 0.88)',
      display: 'flex',
      alignItems: 'center',
      justifyContent: 'center',
      padding: 20,
    }}
  >
    <div
      style={{
        width: '100%',
        maxWidth: 380,
        background: '#111521',
        border: '1px solid #262e45',
        borderRadius: 16,
        padding: 22,
        display: 'flex',
        flexDirection: 'column',
        gap: 12,
        textAlign: 'center',
        color: '#f1f5f9',
      }}
    >
      <Clock size={30} style={{ margin: '0 auto', color: '#ff8fa3' }} />
      <div style={{ fontSize: 18, fontWeight: 700 }}>{title}</div>
      <div style={{ fontSize: 13, color: '#94a3b8', lineHeight: 1.5 }}>{subtitle}</div>
      <div style={{ display: 'flex', gap: 8, justifyContent: 'center', marginTop: 6 }}>
        {onDismissAndClose && (
          <button
            type="button"
            className="mini-btn"
            onClick={onDismissAndClose}
            style={{ minHeight: 40, padding: '0 16px' }}
          >
            Pause Player
          </button>
        )}
        <button
          type="button"
          className="mini-btn"
          data-testid="b5-break-continue-btn"
          onClick={onContinue}
          style={{
            minHeight: 40,
            padding: '0 16px',
            background: 'rgba(255, 75, 110, 0.2)',
            borderColor: '#ff4b6e',
            color: '#ff8fa3',
            fontWeight: 700,
          }}
        >
          Continue 10m
        </button>
      </div>
    </div>
  </div>
);
