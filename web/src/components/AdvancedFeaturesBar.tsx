import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Cast,
  Cloud,
  FastForward,
  Lock,
  Repeat,
  Rewind,
  Share2,
  ShieldCheck,
  Sliders,
  Wifi,
} from 'lucide-react';
import type { MediaItem, SafetySettings } from '../types';
import {
  EXTENDED_SPEED_PRESETS,
  buildSafeShareUrl,
  fetchSponsorSegments,
  findActiveSponsorSegment,
  formatTimestamp,
  getActiveChapterIndex,
  getRecommendedMaxHeight,
  hashPinSalted,
  isOnMeteredNetwork,
  parseVideoChapters,
  resolveAbLoopJump,
  type SponsorSegment,
} from '../utils/advancedPlayerFeatures';
import { pushCloudUserSync } from '../utils/cloudUserSync';
import { applyIslamicVocalFilter } from '../utils/islamicAudioFilter';

interface AdvancedFeaturesBarProps {
  media: MediaItem;
  currentSec: number;
  safety: SafetySettings;
  apiBase: string;
  description?: string;
  videoRef?: React.RefObject<HTMLVideoElement | null>;
  onSeekSec: (sec: number) => void;
  onUpdateAbLoop: (a: number | null, b: number | null) => void;
  onSetSpeed?: (speed: number) => void;
  onCycleSpeed: () => void;
  onNext?: () => void;
  onPrev?: () => void;
  onTogglePlayPause?: () => void;
  onToggleMute?: () => void;
  vocalFilterOn?: boolean;
  onToggleVocalFilter?: () => boolean;
}

const PIN_STORAGE_KEY = 'tricka4if_web_pin_hash_v1';

export const AdvancedFeaturesBar: React.FC<AdvancedFeaturesBarProps> = ({
  media,
  currentSec,
  safety,
  apiBase,
  description = '',
  videoRef,
  onSeekSec,
  onUpdateAbLoop,
  onSetSpeed,
  onCycleSpeed,
  onNext,
  onPrev,
  onTogglePlayPause,
  onToggleMute,
  vocalFilterOn: externalVocalFilterOn,
  onToggleVocalFilter,
}) => {
  // #1 SponsorBlock
  const [sbSegments, setSbSegments] = useState<SponsorSegment[]>([]);
  const skippedRef = useRef<Set<string>>(new Set());

  // #2 Video Chapters
  const chapters = useMemo(() => parseVideoChapters(description), [description]);
  const activeChapterIdx = useMemo(
    () => getActiveChapterIndex(chapters, currentSec),
    [chapters, currentSec],
  );

  // #7 Data Saver & Wi-Fi-Only
  const [dataSaver, setDataSaver] = useState(false);
  const [wifiOnly, setWifiOnly] = useState(false);

  // #10 Islamic Vocal Filter (controlled by PlayerHost when provided to avoid duplicate AudioContext)
  const [localVocalFilterOn, setLocalVocalFilterOn] = useState(Boolean(safety.islamicMode));
  const vocalFilterOn = externalVocalFilterOn ?? localVocalFilterOn;

  // #9 PIN Lock
  const [showPinModal, setShowPinModal] = useState(false);
  const [pinInput, setPinInput] = useState('');
  const [pinHash, setPinHash] = useState<string>(() => {
    try {
      return localStorage.getItem(PIN_STORAGE_KEY) || '';
    } catch {
      return '';
    }
  });

  // Feedback banner
  const [statusMsg, setStatusMsg] = useState<string | null>(null);

  // Load real SponsorBlock segments per video
  useEffect(() => {
    skippedRef.current = new Set();
    if (!safety.autoSponsorSkip || !/^[A-Za-z0-9_-]{11}$/.test(media.id)) {
      setSbSegments([]);
      return;
    }
    let cancelled = false;
    void fetchSponsorSegments(media.id, apiBase).then((segs) => {
      if (!cancelled) setSbSegments(segs);
    });
    return () => {
      cancelled = true;
    };
  }, [media.id, apiBase, safety.autoSponsorSkip]);

  // Enforce SponsorBlock auto-skip live
  useEffect(() => {
    if (!safety.autoSponsorSkip || !sbSegments.length) return;
    const hit = findActiveSponsorSegment(sbSegments, currentSec, skippedRef.current);
    if (hit) {
      skippedRef.current.add(hit.uuid);
      setStatusMsg(`SponsorBlock skipped: ${hit.label}`);
      onSeekSec(Math.ceil(hit.endSec));
    }
  }, [currentSec, sbSegments, safety.autoSponsorSkip, onSeekSec]);

  // Enforce A-B loop live
  useEffect(() => {
    const jumpTo = resolveAbLoopJump(currentSec, safety.abLoopA, safety.abLoopB);
    if (jumpTo !== null) {
      onSeekSec(jumpTo);
    }
  }, [currentSec, safety.abLoopA, safety.abLoopB, onSeekSec]);

  // Apply standalone Web Audio API vocal filter only when NOT controlled by PlayerHost's audio graph
  useEffect(() => {
    if (onToggleVocalFilter) return;
    applyIslamicVocalFilter(videoRef?.current ?? null, vocalFilterOn);
  }, [onToggleVocalFilter, videoRef, vocalFilterOn, media.id]);

  // #12 Connect Electron EXE System Tray & Global Media Shortcuts
  useEffect(() => {
    const bridge = (
      window as unknown as {
        venomElectron?: {
          onMediaShortcut?: (cb: (p: { action?: string }) => void) => () => void;
        };
      }
    ).venomElectron;
    if (!bridge?.onMediaShortcut) return;
    return bridge.onMediaShortcut((payload) => {
      switch (payload?.action) {
        case 'play_pause':
          onTogglePlayPause?.();
          break;
        case 'next':
          onNext?.();
          break;
        case 'prev':
          onPrev?.();
          break;
        case 'mute':
          onToggleMute?.();
          break;
        default:
          break;
      }
    });
  }, [onNext, onPrev, onToggleMute, onTogglePlayPause]);

  const handleCast = async () => {
    const el = videoRef?.current as (HTMLVideoElement & {
      remote?: { prompt?: () => Promise<void> };
    }) | null;
    if (el?.remote?.prompt) {
      try {
        await el.remote.prompt();
        return;
      } catch {
        // user canceled or unsupported device
      }
    }
    setStatusMsg('Remote Cast requires Chrome/Edge + Cast device on same Wi-Fi.');
  };

  const handleShare = async () => {
    const rawDirect =
      media.source !== 'YOUTUBE' &&
      media.source !== 'OFFLINE_LOCAL' &&
      media.streamUrl &&
      /^https:\/\//i.test(media.streamUrl)
        ? media.streamUrl
        : null;
    const isYtId = /^[A-Za-z0-9_-]{11}$/.test(String(media.id || '').trim());
    if (media.source === 'OFFLINE_LOCAL' && !rawDirect && !isYtId) {
      setStatusMsg('Offline file has no share link');
      return;
    }
    const built = buildSafeShareUrl(rawDirect || media.id, media.title);
    const { url, text } = built;
    if (navigator.share) {
      try {
        await navigator.share({ title: media.title, text, url });
        return;
      } catch {
        // cancelled
      }
    }
    let copied = false;
    if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
      try {
        await navigator.clipboard.writeText(url);
        copied = true;
      } catch {
        copied = false;
      }
    }
    if (!copied && typeof document !== 'undefined') {
      try {
        const tempInput = document.createElement('textarea');
        tempInput.value = url;
        tempInput.setAttribute('readonly', '');
        tempInput.style.position = 'fixed';
        tempInput.style.opacity = '0';
        tempInput.style.pointerEvents = 'none';
        document.body.appendChild(tempInput);
        tempInput.select();
        copied = document.execCommand('copy');
        document.body.removeChild(tempInput);
      } catch {
        copied = false;
      }
    }
    setStatusMsg(copied ? 'Share link copied!' : url);
  };

  const handleCloudSync = async () => {
    const platform = (window as unknown as { venomElectron?: { isDesktopApp?: boolean } })
      .venomElectron?.isDesktopApp
      ? 'desktop'
      : 'web';
    const res = await pushCloudUserSync(
      {
        lastVideoId: media.id,
        lastPositionSec: currentSec,
        autoSponsorSkip: safety.autoSponsorSkip,
        dataSaverEnabled: dataSaver,
        wifiOnlyDownload: wifiOnly,
        islamicVocalFilter: vocalFilterOn,
      },
      platform,
    );
    setStatusMsg(res.message);
  };

  const handlePinAction = async () => {
    const clean = pinInput.trim();
    if (!/^\d{4,8}$/.test(clean)) {
      setStatusMsg('Enter 4 to 8 digits for PIN');
      return;
    }
    const hashed = await hashPinSalted(clean);
    if (pinHash) {
      if (hashed === pinHash) {
        setStatusMsg('PIN verified ✓');
        setShowPinModal(false);
        setPinInput('');
      } else {
        setStatusMsg('Incorrect PIN');
      }
    } else {
      try {
        localStorage.setItem(PIN_STORAGE_KEY, hashed);
      } catch {
        // ignore storage quota
      }
      setPinHash(hashed);
      setStatusMsg('App PIN saved (SHA-256)');
      setShowPinModal(false);
      setPinInput('');
    }
  };

  const chipStyle: React.CSSProperties = {
    display: 'inline-flex',
    alignItems: 'center',
    gap: 5,
    padding: '5px 10px',
    borderRadius: 999,
    fontSize: 11,
    fontWeight: 600,
    border: '1px solid rgba(148,163,184,0.28)',
    background: 'rgba(15,23,42,0.72)',
    color: '#e2e8f0',
    cursor: 'pointer',
    whiteSpace: 'nowrap',
  };

  return (
    <div
      data-testid="advanced-features-bar"
      style={{
        display: 'flex',
        flexDirection: 'column',
        gap: 6,
        padding: '6px 10px',
        background: 'rgba(2,6,23,0.72)',
        borderTop: '1px solid rgba(148,163,184,0.16)',
      }}
    >
      {statusMsg && (
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            fontSize: 11,
            color: '#e0f2fe',
            background: 'rgba(14,165,233,0.16)',
            border: '1px solid rgba(56,189,248,0.35)',
            borderRadius: 8,
            padding: '4px 10px',
          }}
        >
          <span>{statusMsg}</span>
          <button
            type="button"
            onClick={() => setStatusMsg(null)}
            style={{ background: 'none', border: 'none', color: '#7dd3fc', cursor: 'pointer', fontSize: 11 }}
          >
            OK
          </button>
        </div>
      )}

      {chapters.length > 0 && (
        <div
          data-testid="web-video-chapters-row"
          style={{ display: 'flex', gap: 6, overflowX: 'auto', paddingBottom: 2 }}
        >
          {chapters.map((ch, idx) => (
            <button
              key={`${ch.startSec}_${idx}`}
              type="button"
              onClick={() => onSeekSec(ch.startSec)}
              style={{
                ...chipStyle,
                background: idx === activeChapterIdx ? 'rgba(14,165,233,0.28)' : chipStyle.background,
                borderColor: idx === activeChapterIdx ? '#38bdf8' : 'rgba(148,163,184,0.28)',
              }}
            >
              {ch.formattedTime} {ch.title}
            </button>
          ))}
        </div>
      )}

      <div style={{ display: 'flex', alignItems: 'center', gap: 6, overflowX: 'auto' }}>
        <button
          type="button"
          data-testid="adv-sponsorblock-btn"
          style={chipStyle}
          onClick={() =>
            setStatusMsg(
              sbSegments.length ? `SponsorBlock: ${sbSegments.length} segments active` : 'No sponsor segments for this video',
            )
          }
        >
          <ShieldCheck size={13} />
          {safety.autoSponsorSkip ? `SB ${sbSegments.length}` : 'SB OFF'}
        </button>

        <button
          type="button"
          data-testid="adv-rewind-10s-btn"
          style={chipStyle}
          onClick={() => onSeekSec(Math.max(0, currentSec - 10))}
        >
          <Rewind size={13} /> -10s
        </button>
        <button
          type="button"
          data-testid="adv-forward-10s-btn"
          style={chipStyle}
          onClick={() => onSeekSec(currentSec + 10)}
        >
          <FastForward size={13} /> +10s
        </button>

        <button
          type="button"
          data-testid="adv-speed-btn"
          style={chipStyle}
          onClick={() => {
            if (onSetSpeed) {
              const curIdx = EXTENDED_SPEED_PRESETS.indexOf(
                safety.playbackSpeed as (typeof EXTENDED_SPEED_PRESETS)[number],
              );
              const next = EXTENDED_SPEED_PRESETS[(curIdx + 1) % EXTENDED_SPEED_PRESETS.length];
              onSetSpeed(next);
            } else {
              onCycleSpeed();
            }
          }}
        >
          <Sliders size={13} /> {safety.playbackSpeed}x
        </button>

        <button
          type="button"
          data-testid="adv-ab-loop-btn"
          style={chipStyle}
          onClick={() => {
            if (safety.abLoopA === null) {
              onUpdateAbLoop(Math.floor(currentSec), null);
              setStatusMsg(`Loop A set at ${formatTimestamp(currentSec)}`);
            } else if (safety.abLoopB === null && currentSec > safety.abLoopA) {
              onUpdateAbLoop(safety.abLoopA, Math.floor(currentSec));
              setStatusMsg(`A-B Loop active: ${formatTimestamp(safety.abLoopA)} → ${formatTimestamp(currentSec)}`);
            } else {
              onUpdateAbLoop(null, null);
              setStatusMsg('A-B Loop cleared');
            }
          }}
        >
          <Repeat size={13} />
          {safety.abLoopA !== null && safety.abLoopB !== null
            ? 'A-B ON'
            : safety.abLoopA !== null
              ? 'Set B'
              : 'A-B'}
        </button>

        <button
          type="button"
          data-testid="adv-data-saver-btn"
          style={{
            ...chipStyle,
            borderColor: dataSaver ? '#22c55e' : 'rgba(148,163,184,0.28)',
          }}
          onClick={() => {
            const next = !dataSaver;
            setDataSaver(next);
            setStatusMsg(
              next
                ? `Data Saver ON (max ${getRecommendedMaxHeight(true)}p, metered=${isOnMeteredNetwork() ? 'yes' : 'no'})`
                : 'Data Saver OFF',
            );
          }}
        >
          <Wifi size={13} /> {dataSaver ? 'Saver ON' : 'Data'}
        </button>

        <button
          type="button"
          data-testid="adv-wifi-only-btn"
          style={{
            ...chipStyle,
            borderColor: wifiOnly ? '#38bdf8' : 'rgba(148,163,184,0.28)',
          }}
          onClick={() => {
            const next = !wifiOnly;
            setWifiOnly(next);
            setStatusMsg(next ? 'Wi-Fi-Only Download Guard ON' : 'Wi-Fi-Only Download Guard OFF');
          }}
        >
          {wifiOnly ? 'WiFi ✓' : 'WiFi DL'}
        </button>

        <button
          type="button"
          data-testid="adv-islamic-vocal-btn"
          style={{
            ...chipStyle,
            borderColor: vocalFilterOn ? '#a78bfa' : 'rgba(148,163,184,0.28)',
          }}
          onClick={() => {
            const next = !vocalFilterOn;
            let ok = false;
            if (onToggleVocalFilter) {
              ok = onToggleVocalFilter();
            } else {
              setLocalVocalFilterOn(next);
              ok = applyIslamicVocalFilter(videoRef?.current ?? null, next);
            }
            setStatusMsg(
              next
                ? ok
                  ? 'Islamic Vocal Filter ON (music frequencies reduced)'
                  : 'Filter active for direct streams (embed CORS restricts audio graph)'
                : 'Islamic Vocal Filter OFF',
            );
          }}
        >
          Vocal Filter
        </button>

        <button
          type="button"
          data-testid="adv-pin-lock-btn"
          style={chipStyle}
          onClick={() => setShowPinModal(true)}
        >
          <Lock size={13} /> {pinHash ? 'PIN ON' : 'Lock'}
        </button>

        <button
          type="button"
          data-testid="adv-cloud-sync-btn"
          style={chipStyle}
          onClick={() => void handleCloudSync()}
        >
          <Cloud size={13} /> Sync
        </button>

        <button
          type="button"
          data-testid="adv-cast-btn"
          style={chipStyle}
          onClick={() => void handleCast()}
        >
          <Cast size={13} /> Cast TV
        </button>

        <button
          type="button"
          data-testid="adv-share-btn"
          style={chipStyle}
          onClick={() => void handleShare()}
        >
          <Share2 size={13} /> Share
        </button>

        <span
          data-testid="trick-a4if-team-badge"
          style={{
            marginLeft: 'auto',
            fontSize: 10,
            fontWeight: 700,
            letterSpacing: 0.4,
            color: '#38bdf8',
            whiteSpace: 'nowrap',
            paddingLeft: 8,
          }}
        >
          TRICK A4IF Team
        </span>
      </div>

      {showPinModal && (
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: 8,
            padding: '6px 10px',
            borderRadius: 8,
            background: 'rgba(15,23,42,0.95)',
            border: '1px solid rgba(148,163,184,0.35)',
          }}
        >
          <input
            type="password"
            inputMode="numeric"
            maxLength={8}
            placeholder={pinHash ? 'Verify PIN' : 'Set 4-8 digit PIN'}
            value={pinInput}
            onChange={(e) => setPinInput(e.target.value.replace(/\D/g, '').slice(0, 8))}
            style={{
              padding: '4px 8px',
              borderRadius: 6,
              border: '1px solid rgba(148,163,184,0.4)',
              background: '#020617',
              color: '#f8fafc',
              fontSize: 12,
              width: 140,
            }}
          />
          <button type="button" style={chipStyle} onClick={() => void handlePinAction()}>
            {pinHash ? 'Verify' : 'Save'}
          </button>
          {pinHash && (
            <button
              type="button"
              style={chipStyle}
              onClick={async () => {
                if ((await hashPinSalted(pinInput)) === pinHash) {
                  try {
                    localStorage.removeItem(PIN_STORAGE_KEY);
                  } catch {
                    // ignore
                  }
                  setPinHash('');
                  setPinInput('');
                  setShowPinModal(false);
                  setStatusMsg('App PIN cleared');
                } else {
                  setStatusMsg('Enter current PIN to clear');
                }
              }}
            >
              Clear
            </button>
          )}
          <button type="button" style={chipStyle} onClick={() => setShowPinModal(false)}>
            Close
          </button>
        </div>
      )}
    </div>
  );
};
