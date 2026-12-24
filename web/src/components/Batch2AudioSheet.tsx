import React, { useState } from 'react';
import {
  Car,
  ChevronDown,
  ChevronUp,
  RotateCcw,
  Volume2,
} from 'lucide-react';
import {
  type Batch2AudioPrefs,
  formatBalanceLabel,
} from '../utils/batch2AudioStore';

export interface Batch2AudioSheetProps {
  prefs: Batch2AudioPrefs;
  onUpdatePrefs: (next: Batch2AudioPrefs) => void;
  isCorsSafeDirectSrc: boolean;
  isYouTube: boolean;
  isMp3Mode: boolean;
  onOpenDrivingMode: () => void;
}

/**
 * Collapsible obsidian-dark Audio & Sound Engineering sub-section inside the Three-Dot (⋮) menu.
 * Covers Batch 2 Features #13–#15, #17–#20 (#16 is Android-native headset/call focus handling).
 */
export const Batch2AudioSheet: React.FC<Batch2AudioSheetProps> = ({
  prefs,
  onUpdatePrefs,
  isCorsSafeDirectSrc,
  isYouTube,
  isMp3Mode,
  onOpenDrivingMode,
}) => {
  const [expanded, setExpanded] = useState(false);

  const dspReady = !isYouTube && !isMp3Mode && isCorsSafeDirectSrc;

  const chipBtn = (active: boolean): React.CSSProperties => ({
    minHeight: 36,
    padding: '5px 10px',
    borderRadius: 10,
    border: active ? '1px solid #ff4b6e' : '1px solid #2b324a',
    background: active ? 'rgba(255, 75, 110, 0.16)' : '#171c2d',
    color: active ? '#ff8fa3' : '#e2e8f0',
    fontSize: 11.5,
    fontWeight: 600,
    cursor: 'pointer',
    display: 'inline-flex',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 5,
  });

  const sliderRowStyle: React.CSSProperties = {
    display: 'flex',
    flexDirection: 'column',
    gap: 3,
  };

  const labelRowStyle: React.CSSProperties = {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    fontSize: 11,
    color: '#cbd5e1',
  };

  const hasEqChanges =
    Math.abs(prefs.manualBassDb) > 0.1 || Math.abs(prefs.manualVocalDb) > 0.1;

  return (
    <div
      data-testid="b2-audio-section"
      style={{
        marginTop: 6,
        borderTop: '1px solid #22283d',
        paddingTop: 6,
        display: 'flex',
        flexDirection: 'column',
        gap: 6,
      }}
    >
      <button
        type="button"
        data-testid="b2-audio-toggle-btn"
        onClick={() => setExpanded((v) => !v)}
        style={{
          width: '100%',
          minHeight: 40,
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          padding: '6px 10px',
          borderRadius: 10,
          border: '1px solid #27304a',
          background: '#141826',
          color: '#f1f5f9',
          fontSize: 12.5,
          fontWeight: 600,
          cursor: 'pointer',
        }}
      >
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: 7 }}>
          <Volume2 size={14} color="#ff4b6e" />
          Audio &amp; Sound
        </span>
        {expanded ? <ChevronUp size={15} /> : <ChevronDown size={15} />}
      </button>

      {expanded && (
        <div
          style={{
            background: '#0f1320',
            border: '1px solid #232a40',
            borderRadius: 12,
            padding: 10,
            display: 'flex',
            flexDirection: 'column',
            gap: 10,
          }}
        >
          {/* Toggle Controls */}
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 5 }}>
            <button
              type="button"
              data-testid="b2-loudness-btn"
              style={chipBtn(prefs.loudnessNormalize)}
              onClick={() =>
                onUpdatePrefs({ ...prefs, loudnessNormalize: !prefs.loudnessNormalize })
              }
            >
              Auto Loudness {prefs.loudnessNormalize ? 'ON' : 'OFF'}
            </button>
            <button
              type="button"
              data-testid="b2-slowed-reverb-btn"
              style={chipBtn(prefs.slowedReverb)}
              onClick={() =>
                onUpdatePrefs({ ...prefs, slowedReverb: !prefs.slowedReverb })
              }
            >
              Slowed + Reverb {prefs.slowedReverb ? 'ON' : 'OFF'}
            </button>
            <button
              type="button"
              data-testid="b2-smooth-fade-btn"
              style={chipBtn(prefs.smoothFade)}
              onClick={() =>
                onUpdatePrefs({ ...prefs, smoothFade: !prefs.smoothFade })
              }
            >
              Smooth Fade {prefs.smoothFade ? 'ON' : 'OFF'}
            </button>
            <button
              type="button"
              data-testid="b2-mono-btn"
              style={chipBtn(prefs.monoOutput)}
              onClick={() =>
                onUpdatePrefs({ ...prefs, monoOutput: !prefs.monoOutput })
              }
            >
              Mono Audio {prefs.monoOutput ? 'ON' : 'OFF'}
            </button>
            <button
              type="button"
              data-testid="b2-driving-mode-btn"
              style={chipBtn(false)}
              onClick={onOpenDrivingMode}
            >
              <Car size={13} /> Driving Mode
            </button>
          </div>

          {!dspReady && (
            <div style={{ fontSize: 10.5, color: '#9aa2bf', lineHeight: 1.35 }}>
              DSP filters (Loudness, Reverb, Bass/Vocal EQ, Stereo Balance, Mono) require a
              CORS-safe direct stream. On embedded YouTube iframe, Slowed mode still sets 0.85x speed.
            </div>
          )}

          {/* #15 Manual Bass Boost & Vocal Clarity */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
            <div style={labelRowStyle}>
              <span style={{ fontWeight: 600, color: '#e2e8f0' }}>Manual EQ Bands</span>
              <button
                type="button"
                data-testid="b2-eq-reset-btn"
                disabled={!hasEqChanges}
                onClick={() =>
                  onUpdatePrefs({ ...prefs, manualBassDb: 0, manualVocalDb: 0 })
                }
                style={{
                  background: 'transparent',
                  border: 'none',
                  color: hasEqChanges ? '#ff8fa3' : '#475569',
                  fontSize: 11,
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 3,
                  cursor: hasEqChanges ? 'pointer' : 'default',
                  padding: '2px 4px',
                }}
              >
                <RotateCcw size={11} /> Reset
              </button>
            </div>
            <div style={sliderRowStyle}>
              <div style={labelRowStyle}>
                <span>Bass Boost (120Hz)</span>
                <span>{prefs.manualBassDb > 0 ? `+${prefs.manualBassDb}` : prefs.manualBassDb} dB</span>
              </div>
              <input
                type="range"
                data-testid="b2-bass-slider"
                min={-6}
                max={12}
                step={1}
                value={prefs.manualBassDb}
                onChange={(e) =>
                  onUpdatePrefs({ ...prefs, manualBassDb: Number(e.target.value) })
                }
                style={{ width: '100%', accentColor: '#ff4b6e' }}
              />
            </div>
            <div style={sliderRowStyle}>
              <div style={labelRowStyle}>
                <span>Vocal Clarity (2.2kHz)</span>
                <span>{prefs.manualVocalDb > 0 ? `+${prefs.manualVocalDb}` : prefs.manualVocalDb} dB</span>
              </div>
              <input
                type="range"
                data-testid="b2-vocal-slider"
                min={-6}
                max={12}
                step={1}
                value={prefs.manualVocalDb}
                onChange={(e) =>
                  onUpdatePrefs({ ...prefs, manualVocalDb: Number(e.target.value) })
                }
                style={{ width: '100%', accentColor: '#ff4b6e' }}
              />
            </div>
          </div>

          {/* #18 Left / Right Stereo Balance */}
          <div style={sliderRowStyle}>
            <div style={labelRowStyle}>
              <span style={{ fontWeight: 600, color: '#e2e8f0' }}>L / R Audio Balance</span>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                <span>{formatBalanceLabel(prefs.stereoBalance)}</span>
                {Math.abs(prefs.stereoBalance) >= 0.05 && (
                  <button
                    type="button"
                    data-testid="b2-balance-center-btn"
                    onClick={() => onUpdatePrefs({ ...prefs, stereoBalance: 0 })}
                    style={{
                      background: 'transparent',
                      border: 'none',
                      color: '#ff8fa3',
                      fontSize: 10.5,
                      cursor: 'pointer',
                      padding: 0,
                    }}
                  >
                    Center
                  </button>
                )}
              </span>
            </div>
            <input
              type="range"
              data-testid="b2-balance-slider"
              min={-1}
              max={1}
              step={0.05}
              value={prefs.stereoBalance}
              onChange={(e) =>
                onUpdatePrefs({ ...prefs, stereoBalance: Number(e.target.value) })
              }
              style={{ width: '100%', accentColor: '#ff4b6e' }}
            />
          </div>
        </div>
      )}
    </div>
  );
};
