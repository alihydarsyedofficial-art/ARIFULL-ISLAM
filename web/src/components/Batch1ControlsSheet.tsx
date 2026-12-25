import React, { useMemo, useState } from 'react';
import {
  Bookmark,
  Camera,
  ChevronDown,
  ChevronUp,
  Lock,
  Maximize2,
  Repeat,
  RotateCcw,
  Search,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  Trash2,
  Zap,
} from 'lucide-react';
import type { SubtitleCue } from '../shared/subtitles/parser';
import {
  type AspectRatioMode,
  type Batch1PlayerPrefs,
  DEFAULT_BATCH1_PREFS,
  type DoubleTapSeekSec,
  type RepeatTargetCount,
  type TimestampBookmark,
  filterSubtitleCuesByQuery,
  formatTimestamp,
} from '../utils/batch1PlayerStore';

export interface Batch1ControlsSheetProps {
  prefs: Batch1PlayerPrefs;
  onUpdatePrefs: (patch: Partial<Batch1PlayerPrefs>) => void;
  currentSec: number;
  isDirectStreamReady: boolean;
  isCorsSafeDirectSrc: boolean;
  repeatCompletedCount: number;
  bookmarks: TimestampBookmark[];
  onAddBookmark: (note: string) => void;
  onDeleteBookmark: (id: string) => void;
  onJumpToSec: (sec: number) => void;
  onStepSeek: (deltaSec: number) => void;
  onCaptureSnapshot: () => Promise<{ ok: boolean; message: string }>;
  onActivateTouchLock: () => void;
  subtitleCues: SubtitleCue[];
  translatedCueMap: Record<string, string>;
}

const DOUBLE_TAP_OPTIONS: DoubleTapSeekSec[] = [5, 10, 15, 30];
const ASPECT_OPTIONS: Array<{ value: AspectRatioMode; label: string }> = [
  { value: 'fit', label: 'Fit' },
  { value: 'fill', label: 'Fill' },
  { value: 'zoom', label: 'Zoom' },
  { value: '16:9', label: '16:9' },
];
const REPEAT_OPTIONS: Array<{ value: RepeatTargetCount; label: string }> = [
  { value: 1, label: '1x' },
  { value: 3, label: '3x' },
  { value: 5, label: '5x' },
  { value: 7, label: '7x' },
  { value: 10, label: '10x' },
  { value: 0, label: '∞' },
];

export const Batch1ControlsSheet: React.FC<Batch1ControlsSheetProps> = ({
  prefs,
  onUpdatePrefs,
  currentSec,
  isDirectStreamReady,
  isCorsSafeDirectSrc,
  repeatCompletedCount,
  bookmarks,
  onAddBookmark,
  onDeleteBookmark,
  onJumpToSec,
  onStepSeek,
  onCaptureSnapshot,
  onActivateTouchLock,
  subtitleCues,
  translatedCueMap,
}) => {
  const [expanded, setExpanded] = useState(false);
  const [snapshotStatus, setSnapshotStatus] = useState('');
  const [bookmarkNote, setBookmarkNote] = useState('');
  const [captionQuery, setCaptionQuery] = useState('');

  const captionMatches = useMemo(
    () => filterSubtitleCuesByQuery(subtitleCues, captionQuery, translatedCueMap),
    [subtitleCues, captionQuery, translatedCueMap],
  );

  const chipStyle = (active: boolean): React.CSSProperties => ({
    minHeight: 30,
    padding: '3px 8px',
    borderRadius: 7,
    fontSize: 11,
    fontWeight: active ? 700 : 500,
    cursor: 'pointer',
    border: `1px solid ${active ? '#e11d48' : '#263044'}`,
    background: active ? 'rgba(225, 29, 72, 0.2)' : '#121826',
    color: active ? '#fff' : '#cbd5e1',
  });

  const sectionLabelStyle: React.CSSProperties = {
    fontSize: 10.5,
    fontWeight: 700,
    color: '#94a3b8',
    letterSpacing: '0.2px',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 6,
  };

  return (
    <div
      style={{
        borderTop: '1px solid #1e293b',
        paddingTop: 6,
        marginTop: 2,
        display: 'flex',
        flexDirection: 'column',
        gap: 6,
      }}
      data-testid="b1-controls-section"
    >
      <button
        type="button"
        className="icon-btn"
        style={{
          width: '100%',
          justifyContent: 'space-between',
          minHeight: 36,
          padding: '6px 10px',
          fontSize: 12,
          fontWeight: 700,
          background: expanded ? 'rgba(255,255,255,0.06)' : 'transparent',
          border: '1px solid rgba(255,255,255,0.08)',
        }}
        data-testid="b1-controls-toggle-btn"
        onClick={() => setExpanded((v) => !v)}
        aria-expanded={expanded}
      >
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
          <SlidersHorizontal size={14} /> Player Controls
        </span>
        {expanded ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
      </button>

      {expanded && (
        <div
          style={{
            display: 'flex',
            flexDirection: 'column',
            gap: 10,
            padding: '8px 8px 6px',
            borderRadius: 10,
            background: '#0b0f18',
            border: '1px solid #1e293b',
          }}
        >
          {/* #1 Touch / Pocket Lock */}
          <button
            type="button"
            className="icon-btn"
            data-testid="b1-touch-lock-btn"
            onClick={onActivateTouchLock}
            style={{ width: '100%', justifyContent: 'flex-start', minHeight: 34, fontSize: 12 }}
          >
            <Lock size={14} /> Lock Screen Touches (Long-press to unlock)
          </button>

          {/* #3 Double-Tap Seek */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
            <span style={sectionLabelStyle}>
              <span>Double-Tap Seek</span>
              <span style={{ color: '#e2e8f0' }}>{prefs.doubleTapSeekSec}s</span>
            </span>
            <div style={{ display: 'flex', gap: 5, flexWrap: 'wrap' }}>
              {DOUBLE_TAP_OPTIONS.map((sec) => (
                <button
                  key={sec}
                  type="button"
                  data-testid={`b1-dt-seek-${sec}`}
                  style={chipStyle(prefs.doubleTapSeekSec === sec)}
                  onClick={() => onUpdatePrefs({ doubleTapSeekSec: sec })}
                >
                  {sec}s
                </button>
              ))}
            </div>
          </div>

          {/* #4 Aspect Ratio & Zoom */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
            <span style={sectionLabelStyle}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <Maximize2 size={11} /> Aspect Ratio
              </span>
            </span>
            <div style={{ display: 'flex', gap: 5, flexWrap: 'wrap' }}>
              {ASPECT_OPTIONS.map((opt) => (
                <button
                  key={opt.value}
                  type="button"
                  data-testid={`b1-aspect-${opt.value}`}
                  style={chipStyle(prefs.aspectMode === opt.value)}
                  onClick={() => onUpdatePrefs({ aspectMode: opt.value })}
                >
                  {opt.label}
                </button>
              ))}
            </div>
          </div>

          {/* #5 Repeat Count */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
            <span style={sectionLabelStyle}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <Repeat size={11} /> Repeat Count
              </span>
              {prefs.repeatTarget !== 1 && (
                <span style={{ color: '#e2e8f0' }}>
                  {prefs.repeatTarget === 0
                    ? `Loop #${repeatCompletedCount + 1}`
                    : `${Math.min(repeatCompletedCount + 1, prefs.repeatTarget)}/${prefs.repeatTarget}`}
                </span>
              )}
            </span>
            <div style={{ display: 'flex', gap: 4, flexWrap: 'wrap' }}>
              {REPEAT_OPTIONS.map((opt) => (
                <button
                  key={opt.value}
                  type="button"
                  data-testid={`b1-repeat-${opt.value}`}
                  style={chipStyle(prefs.repeatTarget === opt.value)}
                  onClick={() => onUpdatePrefs({ repeatTarget: opt.value })}
                >
                  {opt.label}
                </button>
              ))}
            </div>
          </div>

          {/* #11 Precise Step Seek */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
            <span style={sectionLabelStyle}>Step Seek</span>
            <div style={{ display: 'flex', gap: 4 }}>
              <button
                type="button"
                data-testid="b1-step-back-1s"
                style={{ ...chipStyle(false), flex: 1, display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: 2 }}
                onClick={() => onStepSeek(-1)}
              >
                <SkipBack size={11} /> 1s
              </button>
              <button
                type="button"
                data-testid="b1-step-back-frame"
                style={{ ...chipStyle(false), flex: 1 }}
                onClick={() => onStepSeek(-1 / 30)}
              >
                -1f
              </button>
              <button
                type="button"
                data-testid="b1-step-fwd-frame"
                style={{ ...chipStyle(false), flex: 1 }}
                onClick={() => onStepSeek(1 / 30)}
              >
                +1f
              </button>
              <button
                type="button"
                data-testid="b1-step-fwd-1s"
                style={{ ...chipStyle(false), flex: 1, display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: 2 }}
                onClick={() => onStepSeek(1)}
              >
                1s <SkipForward size={11} />
              </button>
            </div>
          </div>

          {/* #6 Frame Snapshot */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
            <button
              type="button"
              data-testid="b1-snapshot-btn"
              style={{
                ...chipStyle(false),
                width: '100%',
                minHeight: 34,
                display: 'inline-flex',
                alignItems: 'center',
                justifyContent: 'center',
                gap: 6,
                opacity: isDirectStreamReady ? 1 : 0.65,
              }}
              onClick={() => {
                void onCaptureSnapshot().then((r) => setSnapshotStatus(r.message));
              }}
            >
              <Camera size={13} /> Save Frame Snapshot (PNG)
            </button>
            {snapshotStatus && (
              <span style={{ fontSize: 10.5, color: '#94a3b8' }}>{snapshotStatus}</span>
            )}
          </div>

          {/* #8 Auto-Skip Silence */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
            <button
              type="button"
              data-testid="b1-skip-silence-btn"
              style={{
                ...chipStyle(prefs.autoSkipSilence),
                width: '100%',
                minHeight: 34,
                display: 'inline-flex',
                alignItems: 'center',
                justifyContent: 'space-between',
              }}
              onClick={() => onUpdatePrefs({ autoSkipSilence: !prefs.autoSkipSilence })}
            >
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                <Zap size={13} /> Auto-Skip Silence
              </span>
              <span>{prefs.autoSkipSilence ? 'ON' : 'OFF'}</span>
            </button>
            {prefs.autoSkipSilence && !isCorsSafeDirectSrc && (
              <span style={{ fontSize: 10, color: '#fbbf24' }}>
                Direct/CORS-safe stream required to read live audio RMS.
              </span>
            )}
          </div>

          {/* #12 Cancelable Autoplay Countdown */}
          <button
            type="button"
            data-testid="b1-autoplay-countdown-btn"
            style={{
              ...chipStyle(prefs.autoplayCountdownEnabled),
              width: '100%',
              minHeight: 34,
              display: 'inline-flex',
              alignItems: 'center',
              justifyContent: 'space-between',
            }}
            onClick={() =>
              onUpdatePrefs({ autoplayCountdownEnabled: !prefs.autoplayCountdownEnabled })
            }
          >
            <span>5s Autoplay Countdown</span>
            <span>{prefs.autoplayCountdownEnabled ? 'ON' : 'OFF'}</span>
          </button>

          {/* #9 Video Color & Clarity Tuner */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
            <span style={sectionLabelStyle}>
              <span>Color &amp; Clarity</span>
              <button
                type="button"
                onClick={() =>
                  onUpdatePrefs({
                    colorBrightness: DEFAULT_BATCH1_PREFS.colorBrightness,
                    colorContrast: DEFAULT_BATCH1_PREFS.colorContrast,
                    colorSaturation: DEFAULT_BATCH1_PREFS.colorSaturation,
                  })
                }
                style={{
                  background: 'none',
                  border: 'none',
                  color: '#94a3b8',
                  fontSize: 10,
                  cursor: 'pointer',
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 3,
                  padding: 0,
                }}
              >
                <RotateCcw size={10} /> Reset
              </button>
            </span>
            <label style={{ fontSize: 10.5, color: '#cbd5e1', display: 'flex', flexDirection: 'column', gap: 2 }}>
              Brightness ({Math.round(prefs.colorBrightness * 100)}%)
              <input
                type="range"
                min={0.5}
                max={1.5}
                step={0.05}
                value={prefs.colorBrightness}
                onChange={(e) => onUpdatePrefs({ colorBrightness: Number(e.target.value) })}
              />
            </label>
            <label style={{ fontSize: 10.5, color: '#cbd5e1', display: 'flex', flexDirection: 'column', gap: 2 }}>
              Contrast ({Math.round(prefs.colorContrast * 100)}%)
              <input
                type="range"
                min={0.5}
                max={1.5}
                step={0.05}
                value={prefs.colorContrast}
                onChange={(e) => onUpdatePrefs({ colorContrast: Number(e.target.value) })}
              />
            </label>
            <label style={{ fontSize: 10.5, color: '#cbd5e1', display: 'flex', flexDirection: 'column', gap: 2 }}>
              Saturation ({Math.round(prefs.colorSaturation * 100)}%)
              <input
                type="range"
                min={0}
                max={2}
                step={0.05}
                value={prefs.colorSaturation}
                onChange={(e) => onUpdatePrefs({ colorSaturation: Number(e.target.value) })}
              />
            </label>
          </div>

          {/* #7 Timestamp Bookmarks & Notes */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
            <span style={sectionLabelStyle}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <Bookmark size={11} /> Bookmarks ({bookmarks.length})
              </span>
              <span>{formatTimestamp(currentSec)}</span>
            </span>
            <div style={{ display: 'flex', gap: 5 }}>
              <input
                type="text"
                data-testid="b1-bookmark-note-input"
                value={bookmarkNote}
                onChange={(e) => setBookmarkNote(e.target.value)}
                placeholder="Optional note at current time"
                style={{
                  flex: 1,
                  minWidth: 0,
                  height: 30,
                  borderRadius: 7,
                  border: '1px solid #263044',
                  background: '#121826',
                  color: '#f8fafc',
                  fontSize: 11,
                  padding: '0 8px',
                }}
              />
              <button
                type="button"
                data-testid="b1-bookmark-save-btn"
                style={chipStyle(true)}
                onClick={() => {
                  onAddBookmark(bookmarkNote);
                  setBookmarkNote('');
                }}
              >
                Save
              </button>
            </div>
            {bookmarks.length > 0 && (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 4, maxHeight: 110, overflowY: 'auto' }}>
                {bookmarks.map((bm) => (
                  <div
                    key={bm.id}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: 6,
                      padding: '4px 6px',
                      borderRadius: 7,
                      background: '#121826',
                      border: '1px solid #1e293b',
                    }}
                  >
                    <button
                      type="button"
                      onClick={() => onJumpToSec(bm.timeSec)}
                      style={{
                        background: 'none',
                        border: 'none',
                        color: '#fb7185',
                        fontSize: 10.5,
                        fontWeight: 700,
                        cursor: 'pointer',
                        padding: 0,
                        flexShrink: 0,
                      }}
                    >
                      {formatTimestamp(bm.timeSec)}
                    </button>
                    <button
                      type="button"
                      onClick={() => onJumpToSec(bm.timeSec)}
                      style={{
                        background: 'none',
                        border: 'none',
                        color: '#e2e8f0',
                        fontSize: 11,
                        cursor: 'pointer',
                        padding: 0,
                        flex: 1,
                        minWidth: 0,
                        textAlign: 'left',
                        overflow: 'hidden',
                        textOverflow: 'ellipsis',
                        whiteSpace: 'nowrap',
                      }}
                    >
                      {bm.note}
                    </button>
                    <button
                      type="button"
                      aria-label="Delete bookmark"
                      onClick={() => onDeleteBookmark(bm.id)}
                      style={{
                        background: 'none',
                        border: 'none',
                        color: '#64748b',
                        cursor: 'pointer',
                        padding: 2,
                        display: 'inline-flex',
                      }}
                    >
                      <Trash2 size={12} />
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* #10 In-Video Dialogue / Caption Search */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
            <span style={sectionLabelStyle}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <Search size={11} /> Dialogue Search
              </span>
              <span>{subtitleCues.length > 0 ? `${subtitleCues.length} lines` : 'No CC'}</span>
            </span>
            <input
              type="text"
              data-testid="b1-dialogue-search-input"
              value={captionQuery}
              onChange={(e) => setCaptionQuery(e.target.value)}
              placeholder={
                subtitleCues.length > 0 ? 'Search captions to jump…' : 'Enable Captions first'
              }
              disabled={subtitleCues.length === 0}
              style={{
                width: '100%',
                boxSizing: 'border-box',
                height: 30,
                borderRadius: 7,
                border: '1px solid #263044',
                background: '#121826',
                color: '#f8fafc',
                fontSize: 11,
                padding: '0 8px',
                opacity: subtitleCues.length > 0 ? 1 : 0.6,
              }}
            />
            {captionQuery.trim().length > 0 && captionMatches.length > 0 && (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 4, maxHeight: 110, overflowY: 'auto' }}>
                {captionMatches.map((m) => (
                  <button
                    key={m.cueId}
                    type="button"
                    onClick={() => onJumpToSec(m.timeSec)}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: 6,
                      width: '100%',
                      padding: '4px 6px',
                      borderRadius: 7,
                      background: '#121826',
                      border: '1px solid #1e293b',
                      cursor: 'pointer',
                      textAlign: 'left',
                    }}
                  >
                    <span style={{ color: '#fb7185', fontSize: 10.5, fontWeight: 700, flexShrink: 0 }}>
                      {formatTimestamp(m.timeSec)}
                    </span>
                    <span
                      style={{
                        color: '#e2e8f0',
                        fontSize: 11,
                        overflow: 'hidden',
                        textOverflow: 'ellipsis',
                        whiteSpace: 'nowrap',
                      }}
                    >
                      {m.translatedText || m.text}
                    </span>
                  </button>
                ))}
              </div>
            )}
            {captionQuery.trim().length > 0 && captionMatches.length === 0 && subtitleCues.length > 0 && (
              <span style={{ fontSize: 10.5, color: '#94a3b8' }}>No matching caption lines found.</span>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
