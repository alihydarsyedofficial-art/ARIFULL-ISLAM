import React, { useEffect, useRef, useState } from 'react';
import {
  Cast,
  Cloud,
  EyeOff,
  FastForward,
  FileText,
  Headphones,
  Languages,
  Lock,
  Moon,
  MoreVertical,
  PictureInPicture2,
  RefreshCw,
  Repeat,
  Rewind,
  Sliders,
  Subtitles,
  Sun,
  Volume2,
  Wifi,
  X,
} from 'lucide-react';
import { SUPPORTED_SUBTITLE_LANGUAGES } from '../shared/subtitles/translator';
import {
  formatTimestamp,
  getRecommendedMaxHeight,
  hashPinSalted,
  isOnMeteredNetwork,
} from '../utils/advancedPlayerFeatures';
import { pushCloudUserSync } from '../utils/cloudUserSync';

export interface PlayerOverflowMenuProps {
  videoId?: string;
  videoRef?: React.RefObject<HTMLVideoElement | null>;
  currentSec?: number;
  subtitleLang: string;
  subtitleStatus?: string;
  playbackSpeed: number;
  abLoopA?: number | null;
  abLoopB?: number | null;
  vocalFilterOn?: boolean;
  brightnessBoosted?: boolean;
  dataSaverOn?: boolean;
  wifiOnlyOn?: boolean;
  onSelectSubtitleLang: (code: string) => void;
  onCycleSpeed: () => void;
  onSeekSec?: (sec: number) => void;
  onToggleBrightness?: () => void;
  onVolumeUp?: () => void;
  onTogglePiP?: () => void;
  onToggleAbLoop?: () => void;
  onToggleDataSaver?: (next: boolean) => void;
  onToggleWifiOnly?: (next: boolean) => void;
  onToggleVocalFilter?: () => boolean;
  isYouTube?: boolean;
  isMp3Mode?: boolean;
  noiseFilterOn?: boolean;
  womenBlurOn?: boolean;
  menBlurOn?: boolean;
  faceBlurMode?: string;
  sleepTimerActive?: boolean;
  needsDirectStreamUnlock?: boolean;
  onToggleNoiseFilter?: () => void;
  onToggleWomenFaceBlur?: () => void;
  onToggleMenFaceBlur?: () => void;
  onCycleFaceBlur?: () => void;
  onOpenSleepTimer?: () => void;
  onOpenDubPanel?: () => void;
  onOpenSummarizer?: () => void;
  onRefreshPlayback?: () => void;
  onStartBackgroundPlay?: () => void;
  onSetBlurOff?: () => void;
}

const PIN_STORAGE_KEY = 'tricka4if_web_pin_hash_v1';

/**
 * Single YouTube-style Three-Dot (`⋮`) overlay menu on the top-right corner of the video stage.
 * Consolidates all secondary player tools so the primary action bar stays clean and unclipped:
 * -10s / +10s Seek, Bright, Vol +, Speed, A-B Loop, BN CC (Captions),
 * Data / Wi-Fi Mode, Vocal Filter, Lock (PIN), Sync, Cast TV, and Picture-in-Picture.
 */
export const PlayerOverflowMenu: React.FC<PlayerOverflowMenuProps> = ({
  videoId = '',
  videoRef,
  currentSec = 0,
  subtitleLang,
  subtitleStatus,
  playbackSpeed,
  abLoopA = null,
  abLoopB = null,
  vocalFilterOn = false,
  brightnessBoosted = false,
  dataSaverOn = false,
  wifiOnlyOn = false,
  onSelectSubtitleLang,
  onCycleSpeed,
  onSeekSec,
  onToggleBrightness,
  onVolumeUp,
  onTogglePiP,
  onToggleAbLoop,
  onToggleDataSaver,
  onToggleWifiOnly,
  onToggleVocalFilter,
  isYouTube = false,
  isMp3Mode = false,
  noiseFilterOn = false,
  womenBlurOn = false,
  menBlurOn = false,
  faceBlurMode = 'OFF',
  sleepTimerActive = false,
  needsDirectStreamUnlock = false,
  onToggleNoiseFilter,
  onToggleWomenFaceBlur,
  onToggleMenFaceBlur,
  onCycleFaceBlur,
  onOpenSleepTimer,
  onOpenDubPanel,
  onOpenSummarizer,
  onRefreshPlayback,
  onStartBackgroundPlay,
  onSetBlurOff,
}) => {
  const [open, setOpen] = useState(false);
  const [showCcPicker, setShowCcPicker] = useState(false);
  const [showPinForm, setShowPinForm] = useState(false);
  const [pinInput, setPinInput] = useState('');
  const [pinHash, setPinHash] = useState<string>(() => {
    try {
      return localStorage.getItem(PIN_STORAGE_KEY) || '';
    } catch {
      return '';
    }
  });
  const [hint, setHint] = useState('');
  const menuRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!open && !showCcPicker && !showPinForm) return;
    const onOutside = (e: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
        setOpen(false);
        setShowCcPicker(false);
        setShowPinForm(false);
      }
    };
    document.addEventListener('mousedown', onOutside);
    return () => document.removeEventListener('mousedown', onOutside);
  }, [open, showCcPicker, showPinForm]);

  const handleCastTv = async () => {
    setHint('');
    const videoEl = videoRef?.current as (HTMLVideoElement & {
      remote?: { prompt?: () => Promise<void> };
    }) | null;
    if (videoEl?.remote?.prompt) {
      try {
        await videoEl.remote.prompt();
        setOpen(false);
        return;
      } catch {
        // User cancelled or no cast receiver found
      }
    }
    const nav = navigator as Navigator & {
      presentation?: { defaultRequest?: unknown };
    };
    if (nav.presentation) {
      setHint('Use browser Cast / AirPlay button in the address bar.');
      return;
    }
    setHint('Casting is unavailable in this browser.');
  };

  const handleCloudSync = async () => {
    const platform = (window as unknown as { venomElectron?: { isDesktopApp?: boolean } })
      .venomElectron?.isDesktopApp
      ? 'desktop'
      : 'web';
    const res = await pushCloudUserSync(
      {
        lastVideoId: videoId,
        lastPositionSec: Math.floor(currentSec),
        dataSaverEnabled: dataSaverOn,
        wifiOnlyDownload: wifiOnlyOn,
        islamicVocalFilter: vocalFilterOn,
      },
      platform,
    );
    setHint(res.message);
  };

  const handlePinAction = async () => {
    const clean = pinInput.trim();
    if (!/^\d{4,8}$/.test(clean)) {
      setHint('Enter 4 to 8 digits for PIN.');
      return;
    }
    const hashed = await hashPinSalted(clean);
    if (pinHash) {
      if (hashed === pinHash) {
        setHint('PIN verified');
        setPinInput('');
        setShowPinForm(false);
      } else {
        setHint('Incorrect PIN');
      }
    } else {
      try {
        localStorage.setItem(PIN_STORAGE_KEY, hashed);
      } catch {
        // ignore storage quota
      }
      setPinHash(hashed);
      setPinInput('');
      setShowPinForm(false);
      setHint('App PIN saved');
    }
  };

  const itemStyle: React.CSSProperties = {
    justifyContent: 'flex-start',
    width: '100%',
    fontSize: 12,
    minHeight: 38,
    padding: '6px 10px',
    gap: 8,
  };

  const abLabel =
    abLoopA !== null && abLoopB !== null
      ? `A-B ON (${formatTimestamp(abLoopA)}–${formatTimestamp(abLoopB)})`
      : abLoopA !== null
        ? `A-B Set B (A: ${formatTimestamp(abLoopA)})`
        : 'A-B Loop';

  return (
    <div ref={menuRef} className="player-stage-overflow-wrap" style={{ position: 'relative' }}>
      <button
        type="button"
        className="player-stage-more-btn"
        data-testid="player-stage-more-btn"
        aria-label="More playback options"
        title="More playback options"
        onClick={() => {
          setOpen((v) => !v);
          setShowCcPicker(false);
          setShowPinForm(false);
          setHint('');
        }}
        style={{
          minWidth: 40,
          minHeight: 40,
          borderRadius: 999,
          border: 'none',
          background: 'rgba(0,0,0,0.58)',
          color: '#ffffff',
          display: 'inline-flex',
          alignItems: 'center',
          justifyContent: 'center',
          cursor: 'pointer',
          backdropFilter: 'blur(6px)',
        }}
      >
        <MoreVertical size={20} />
      </button>

      {showCcPicker && (
        <div
          role="menu"
          style={{
            position: 'absolute',
            top: '110%',
            right: 0,
            minWidth: 200,
            maxWidth: 'calc(100vw - 24px)',
            background: '#111421',
            border: '1px solid #2b324a',
            borderRadius: 12,
            padding: 8,
            zIndex: 60,
            boxShadow: '0 10px 30px rgba(0,0,0,0.55)',
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 6 }}>
            <strong style={{ fontSize: 12, color: '#f8fafc' }}>Captions &amp; Translate</strong>
            <button
              type="button"
              onClick={() => {
                setShowCcPicker(false);
                setOpen(true);
              }}
              style={{ background: 'none', border: 'none', color: '#9aa2bf', cursor: 'pointer', padding: 4 }}
              aria-label="Close captions menu"
            >
              <X size={14} />
            </button>
          </div>
          {subtitleStatus && (
            <div style={{ fontSize: 11, color: '#9aa2bf', marginBottom: 6 }}>{subtitleStatus}</div>
          )}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 2, maxHeight: 240, overflowY: 'auto' }}>
            {SUPPORTED_SUBTITLE_LANGUAGES.map((lang) => (
              <button
                key={lang.code}
                type="button"
                className={`icon-btn ${subtitleLang === lang.code ? 'primary' : ''}`}
                style={{ justifyContent: 'flex-start', fontSize: 12, width: '100%', minHeight: 36 }}
                onClick={() => {
                  onSelectSubtitleLang(lang.code);
                  setShowCcPicker(false);
                }}
              >
                {lang.label}
              </button>
            ))}
          </div>
        </div>
      )}

      {showPinForm && (
        <div
          role="dialog"
          aria-label="App PIN Lock"
          style={{
            position: 'absolute',
            top: '110%',
            right: 0,
            width: 'min(240px, calc(100vw - 24px))',
            background: '#111421',
            border: '1px solid #2b324a',
            borderRadius: 12,
            padding: 10,
            zIndex: 60,
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
            boxShadow: '0 10px 30px rgba(0,0,0,0.55)',
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <strong style={{ fontSize: 12, color: '#f8fafc' }}>
              {pinHash ? 'Verify or Clear PIN' : 'Set 4–8 Digit PIN'}
            </strong>
            <button
              type="button"
              onClick={() => setShowPinForm(false)}
              style={{ background: 'none', border: 'none', color: '#9aa2bf', cursor: 'pointer', padding: 4 }}
              aria-label="Close PIN modal"
            >
              <X size={14} />
            </button>
          </div>
          <input
            type="password"
            inputMode="numeric"
            maxLength={8}
            value={pinInput}
            onChange={(e) => setPinInput(e.target.value.replace(/\D/g, '').slice(0, 8))}
            placeholder={pinHash ? 'Enter PIN' : '4–8 digits'}
            style={{
              padding: '8px 10px',
              borderRadius: 8,
              border: '1px solid #334155',
              background: '#020617',
              color: '#f8fafc',
              fontSize: 13,
            }}
          />
          <div style={{ display: 'flex', gap: 6 }}>
            <button
              type="button"
              className="icon-btn primary"
              style={{ flex: 1, justifyContent: 'center', fontSize: 12 }}
              onClick={() => void handlePinAction()}
            >
              {pinHash ? 'Verify' : 'Save'}
            </button>
            {pinHash && (
              <button
                type="button"
                className="icon-btn"
                style={{ fontSize: 12 }}
                onClick={async () => {
                  if ((await hashPinSalted(pinInput)) === pinHash) {
                    try {
                      localStorage.removeItem(PIN_STORAGE_KEY);
                    } catch {
                      // ignore
                    }
                    setPinHash('');
                    setPinInput('');
                    setShowPinForm(false);
                    setHint('PIN cleared');
                  } else {
                    setHint('Enter current PIN to clear');
                  }
                }}
              >
                Clear
              </button>
            )}
          </div>
          {hint && <div style={{ fontSize: 11, color: '#9aa2bf' }}>{hint}</div>}
        </div>
      )}

      {open && (
        <div
          role="menu"
          data-testid="player-overflow-menu-panel"
          style={{
            position: 'absolute',
            top: '110%',
            right: 0,
            width: 'min(248px, calc(100vw - 24px))',
            maxHeight: 'min(340px, 60vh)',
            overflowY: 'auto',
            background: '#111421',
            border: '1px solid #2b324a',
            borderRadius: 14,
            padding: 8,
            zIndex: 60,
            display: 'flex',
            flexDirection: 'column',
            gap: 3,
            boxShadow: '0 14px 36px rgba(0,0,0,0.6)',
          }}
        >
          {/* Quick -10s / +10s Seek */}
          {onSeekSec && (
            <div style={{ display: 'flex', gap: 4, marginBottom: 2 }}>
              <button
                type="button"
                className="icon-btn"
                data-testid="player-seek-back-10"
                style={{ ...itemStyle, flex: 1, justifyContent: 'center' }}
                onClick={() => {
                  onSeekSec(Math.max(0, currentSec - 10));
                  setOpen(false);
                }}
              >
                <Rewind size={14} /> -10s
              </button>
              <button
                type="button"
                className="icon-btn"
                data-testid="player-seek-forward-10"
                style={{ ...itemStyle, flex: 1, justifyContent: 'center' }}
                onClick={() => {
                  onSeekSec(currentSec + 10);
                  setOpen(false);
                }}
              >
                <FastForward size={14} /> +10s
              </button>
            </div>
          )}

          {/* Brightness */}
          {onToggleBrightness && (
            <button
              type="button"
              className={`icon-btn ${brightnessBoosted ? 'primary' : ''}`}
              style={itemStyle}
              onClick={() => onToggleBrightness()}
            >
              <Sun size={14} /> Bright: {brightnessBoosted ? 'High' : 'Auto'}
            </button>
          )}

          {/* Volume + */}
          {onVolumeUp && (
            <button
              type="button"
              className="icon-btn"
              style={itemStyle}
              onClick={() => onVolumeUp()}
            >
              <Volume2 size={14} /> Vol +
            </button>
          )}

          {/* Speed */}
          <button
            type="button"
            className="icon-btn"
            style={itemStyle}
            onClick={() => onCycleSpeed()}
          >
            <Sliders size={14} /> Speed: {playbackSpeed}x
          </button>

          {/* A-B Loop */}
          {onToggleAbLoop && (
            <button
              type="button"
              className={`icon-btn ${abLoopA !== null ? 'primary' : ''}`}
              style={itemStyle}
              onClick={() => onToggleAbLoop()}
            >
              <Repeat size={14} /> {abLabel}
            </button>
          )}

          {/* Captions / BN CC */}
          <button
            type="button"
            className={`icon-btn ${subtitleLang !== 'off' ? 'primary' : ''}`}
            style={itemStyle}
            onClick={() => {
              setOpen(false);
              setShowCcPicker(true);
            }}
          >
            <Subtitles size={14} /> {subtitleLang === 'bn' ? 'BN CC' : `CC (${subtitleLang.toUpperCase()})`}
          </button>

          {/* Data / Wi-Fi Mode */}
          {onToggleDataSaver && (
            <button
              type="button"
              className={`icon-btn ${dataSaverOn ? 'primary' : ''}`}
              style={itemStyle}
              onClick={() => {
                const next = !dataSaverOn;
                onToggleDataSaver(next);
                setHint(
                  next
                    ? `Data Saver ON (max ${getRecommendedMaxHeight(true)}p${isOnMeteredNetwork() ? ', metered' : ''})`
                    : 'Data Saver OFF',
                );
              }}
            >
              <Wifi size={14} /> {dataSaverOn ? 'Data Saver ON' : 'Data Mode'}
            </button>
          )}
          {onToggleWifiOnly && (
            <button
              type="button"
              className={`icon-btn ${wifiOnlyOn ? 'primary' : ''}`}
              style={itemStyle}
              onClick={() => {
                const next = !wifiOnlyOn;
                onToggleWifiOnly(next);
                setHint(next ? 'Wi-Fi-Only downloads ON' : 'Wi-Fi-Only downloads OFF');
              }}
            >
              <Wifi size={14} /> {wifiOnlyOn ? 'Wi-Fi Only ON' : 'Wi-Fi Mode'}
            </button>
          )}

          {/* Vocal Filter */}
          {onToggleVocalFilter && (
            <button
              type="button"
              className={`icon-btn ${vocalFilterOn ? 'primary' : ''}`}
              style={itemStyle}
              onClick={() => {
                onToggleVocalFilter();
              }}
            >
              <Sliders size={14} /> Vocal Filter: {vocalFilterOn ? 'ON' : 'OFF'}
            </button>
          )}

          {/* Lock (PIN) */}
          <button
            type="button"
            className={`icon-btn ${pinHash ? 'primary' : ''}`}
            style={itemStyle}
            onClick={() => {
              setOpen(false);
              setShowPinForm(true);
              setHint('');
            }}
          >
            <Lock size={14} /> {pinHash ? 'Lock (PIN ON)' : 'Lock'}
          </button>

          {/* Sync */}
          <button
            type="button"
            className="icon-btn"
            style={itemStyle}
            onClick={() => void handleCloudSync()}
          >
            <Cloud size={14} /> Sync
          </button>

          {/* Picture-in-Picture */}
          {onTogglePiP && (
            <button
              type="button"
              className="icon-btn"
              style={itemStyle}
              onClick={() => {
                onTogglePiP();
                setOpen(false);
              }}
            >
              <PictureInPicture2 size={14} /> Picture-in-Picture
            </button>
          )}

          {/* Background Player */}
          {onStartBackgroundPlay && (
            <button
              type="button"
              className="icon-btn"
              style={itemStyle}
              onClick={() => {
                onStartBackgroundPlay();
                setOpen(false);
              }}
            >
              <Headphones size={14} /> Background Player
            </button>
          )}

          {/* Face Blur (single consolidated control) */}
          {!isMp3Mode && (onToggleWomenFaceBlur || onToggleMenFaceBlur) && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 4, paddingTop: 2 }}>
              <div style={{ fontSize: 11, fontWeight: 700, color: '#9aa2bf', padding: '0 4px' }}>
                Face Blur
              </div>
              <div style={{ display: 'flex', gap: 4 }}>
                {onSetBlurOff && (
                  <button
                    type="button"
                    className={`icon-btn ${faceBlurMode === 'OFF' ? 'primary' : ''}`}
                    style={{ ...itemStyle, flex: 1, justifyContent: 'center', fontSize: 11 }}
                    onClick={() => onSetBlurOff()}
                  >
                    Off
                  </button>
                )}
                {onToggleWomenFaceBlur && (
                  <button
                    type="button"
                    className={`icon-btn ${womenBlurOn ? 'primary' : ''}`}
                    style={{ ...itemStyle, flex: 1, justifyContent: 'center', fontSize: 11 }}
                    onClick={() => onToggleWomenFaceBlur()}
                  >
                    <EyeOff size={13} /> Women
                  </button>
                )}
                {onToggleMenFaceBlur && (
                  <button
                    type="button"
                    className={`icon-btn ${menBlurOn ? 'primary' : ''}`}
                    style={{ ...itemStyle, flex: 1, justifyContent: 'center', fontSize: 11 }}
                    onClick={() => onToggleMenFaceBlur()}
                  >
                    <EyeOff size={13} /> Men
                  </button>
                )}
              </div>
            </div>
          )}

          {/* Noise Filter (Web Audio Voice Gate) */}
          {!isMp3Mode && onToggleNoiseFilter && (
            <button
              type="button"
              role="switch"
              aria-checked={noiseFilterOn}
              data-testid="player-noise-filter-switch"
              className={`icon-btn ${noiseFilterOn ? 'primary' : ''}`}
              style={itemStyle}
              disabled={isYouTube}
              onClick={() => onToggleNoiseFilter()}
            >
              <Volume2 size={14} /> Noise Filter: {noiseFilterOn ? 'ON' : 'OFF'}
            </button>
          )}

          {/* Unlock Direct Stream DSP/Blur */}
          {isYouTube && !isMp3Mode && needsDirectStreamUnlock && onRefreshPlayback && (
            <button
              type="button"
              className="icon-btn primary"
              data-testid="unlock-direct-stream-dsp-btn"
              style={itemStyle}
              onClick={() => {
                onRefreshPlayback();
                setOpen(false);
              }}
            >
              <RefreshCw size={14} /> Unlock EQ &amp; Blur (Direct Stream)
            </button>
          )}

          {/* Sleep Timer */}
          {onOpenSleepTimer && (
            <button
              type="button"
              data-testid="player-sleep-timer-btn"
              className={`icon-btn ${sleepTimerActive ? 'primary' : ''}`}
              style={itemStyle}
              onClick={() => {
                onOpenSleepTimer();
                setOpen(false);
              }}
            >
              <Moon size={14} /> Sleep Timer
            </button>
          )}

          {/* Dubbing / Bilingual CC */}
          {!isMp3Mode && onOpenDubPanel && (
            <button
              type="button"
              className="icon-btn"
              style={itemStyle}
              onClick={() => {
                onOpenDubPanel();
                setOpen(false);
              }}
            >
              <Languages size={14} /> Dubbing &amp; Bilingual CC
            </button>
          )}

          {/* Summary */}
          {onOpenSummarizer && (
            <button
              type="button"
              className="icon-btn"
              style={itemStyle}
              onClick={() => {
                onOpenSummarizer();
                setOpen(false);
              }}
            >
              <FileText size={14} /> Video Summary
            </button>
          )}

          {/* Refresh Stream (skip when Unlock EQ & Blur above already invokes onRefreshPlayback) */}
          {!isMp3Mode && onRefreshPlayback && !(isYouTube && needsDirectStreamUnlock) && (
            <button
              type="button"
              className="icon-btn"
              style={itemStyle}
              onClick={() => {
                onRefreshPlayback();
                setOpen(false);
              }}
            >
              <RefreshCw size={14} /> Refresh Playback
            </button>
          )}

          {/* Cast TV */}
          <button
            type="button"
            className="icon-btn"
            style={itemStyle}
            onClick={() => void handleCastTv()}
          >
            <Cast size={14} /> Cast TV
          </button>

          {hint && (
            <div style={{ fontSize: 11, color: '#9aa2bf', padding: '4px 8px', borderTop: '1px solid #1e293b' }}>
              {hint}
            </div>
          )}
        </div>
      )}
    </div>
  );
};
