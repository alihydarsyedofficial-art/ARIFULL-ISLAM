import React from 'react';
import { FastForward, Pause, Play, SkipBack, SkipForward, X } from 'lucide-react';

export interface DrivingModeOverlayProps {
  title: string;
  isPlaying: boolean;
  onPrev: () => void;
  onTogglePlayPause: () => void;
  onNext: () => void;
  onSeekForward15: () => void;
  onClose: () => void;
}

/**
 * High-contrast minimal obsidian overlay (#20) with 4 oversized buttons
 * designed for safe hands-on Car / Driving playback control.
 */
export const DrivingModeOverlay: React.FC<DrivingModeOverlayProps> = ({
  title,
  isPlaying,
  onPrev,
  onTogglePlayPause,
  onNext,
  onSeekForward15,
  onClose,
}) => {
  const bigBtnStyle = (primary = false): React.CSSProperties => ({
    flex: 1,
    minHeight: 88,
    borderRadius: 18,
    border: primary ? '2px solid #ff4b6e' : '1.5px solid #334155',
    background: primary ? '#ff4b6e' : '#111521',
    color: '#ffffff',
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    fontSize: 16,
    fontWeight: 700,
    cursor: 'pointer',
    touchAction: 'manipulation',
  });

  return (
    <div
      data-testid="b2-driving-mode-overlay"
      role="dialog"
      aria-label="Driving Mode"
      style={{
        position: 'fixed',
        inset: 0,
        zIndex: 1200,
        background: '#05060a',
        color: '#ffffff',
        padding: '20px 18px',
        display: 'flex',
        flexDirection: 'column',
        justifyContent: 'space-between',
        gap: 18,
      }}
    >
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 12 }}>
        <div style={{ minWidth: 0 }}>
          <div style={{ fontSize: 12, fontWeight: 700, color: '#94a3b8', letterSpacing: 1 }}>
            DRIVING MODE
          </div>
          <div
            style={{
              fontSize: 18,
              fontWeight: 700,
              color: '#f8fafc',
              overflow: 'hidden',
              textOverflow: 'ellipsis',
              whiteSpace: 'nowrap',
              marginTop: 4,
            }}
          >
            {title}
          </div>
        </div>
        <button
          type="button"
          data-testid="b2-driving-close-btn"
          onClick={onClose}
          aria-label="Exit driving mode"
          style={{
            minWidth: 52,
            minHeight: 52,
            borderRadius: 14,
            border: '1.5px solid #334155',
            background: '#111521',
            color: '#ffffff',
            display: 'inline-flex',
            alignItems: 'center',
            justifyContent: 'center',
            cursor: 'pointer',
            flexShrink: 0,
          }}
        >
          <X size={24} />
        </button>
      </div>

      <div
        style={{
          flex: 1,
          display: 'grid',
          gridTemplateColumns: '1fr 1fr',
          gap: 14,
          alignContent: 'center',
          maxWidth: 640,
          width: '100%',
          alignSelf: 'center',
        }}
      >
        <button
          type="button"
          data-testid="b2-driving-prev-btn"
          style={bigBtnStyle(false)}
          onClick={onPrev}
        >
          <SkipBack size={34} />
          <span>Prev</span>
        </button>
        <button
          type="button"
          data-testid="b2-driving-play-pause-btn"
          style={bigBtnStyle(true)}
          onClick={onTogglePlayPause}
        >
          {isPlaying ? <Pause size={36} /> : <Play size={36} />}
          <span>{isPlaying ? 'Pause' : 'Play'}</span>
        </button>
        <button
          type="button"
          data-testid="b2-driving-next-btn"
          style={bigBtnStyle(false)}
          onClick={onNext}
        >
          <SkipForward size={34} />
          <span>Next</span>
        </button>
        <button
          type="button"
          data-testid="b2-driving-fwd15-btn"
          style={bigBtnStyle(false)}
          onClick={onSeekForward15}
        >
          <FastForward size={34} />
          <span>+15s</span>
        </button>
      </div>

      <div style={{ textAlign: 'center', fontSize: 12, color: '#64748b' }}>
        Keep eyes on the road • Large controls enabled
      </div>
    </div>
  );
};
