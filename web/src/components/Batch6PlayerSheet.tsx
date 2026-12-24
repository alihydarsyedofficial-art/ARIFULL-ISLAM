import React, { useState } from 'react';
import {
  BookmarkPlus,
  ChevronDown,
  ChevronUp,
  Gauge,
  ListVideo,
  RotateCcw,
  Scissors,
  Trash2,
  Volume2,
  X,
} from 'lucide-react';
import {
  DEFAULT_SPEED_STEPS,
  formatClock,
  VOLUME_STEP_OPTIONS,
  type AbClipBookmark,
  type Batch6PlayerPrefs,
  type ParsedChapter,
  type TrackTrim,
} from '../utils/batch6PlayerStore';

export interface Batch6PlayerSheetProps {
  prefs: Batch6PlayerPrefs;
  onUpdatePrefs: (next: Batch6PlayerPrefs) => void;
  activeSpeed: number;
  onSelectSpeed: (speed: number) => void;
  volumePct: number;
  onStepVolume: (deltaPct: number) => void;
  currentSec: number;
  durationSec: number;
  isYouTube: boolean;
  isCorsSafeDirectSrc: boolean;
  trim: TrackTrim;
  onUpdateTrim: (next: TrackTrim) => void;
  chaptersText: string;
  chapters: ParsedChapter[];
  onSaveChaptersText: (text: string) => void;
  onJumpToSec: (sec: number) => void;
  abLoopA: number | null;
  abLoopB: number | null;
  abClips: AbClipBookmark[];
  onSaveAbClip: (label: string) => void;
  onApplyAbClip: (clip: AbClipBookmark) => void;
  onDeleteAbClip: (clipId: string) => void;
}

/**
 * Collapsible obsidian-dark Advanced Player section inside the Three-Dot (⋮) menu.
 * Covers Batch 6 Features #51–#60 cleanly with zero main-player clutter.
 */
export const Batch6PlayerSheet: React.FC<Batch6PlayerSheetProps> = ({
  prefs,
  onUpdatePrefs,
  activeSpeed,
  onSelectSpeed,
  volumePct,
  onStepVolume,
  currentSec,
  durationSec,
  isYouTube,
  isCorsSafeDirectSrc,
  trim,
  onUpdateTrim,
  chaptersText,
  chapters,
  onSaveChaptersText,
  onJumpToSec,
  abLoopA,
  abLoopB,
  abClips,
  onSaveAbClip,
  onApplyAbClip,
  onDeleteAbClip,
}) => {
  const [expanded, setExpanded] = useState(false);
  const [customSpeedInput, setCustomSpeedInput] = useState('');
  const [clipLabelInput, setClipLabelInput] = useState('');
  const [chapterDraft, setChapterDraft] = useState(chaptersText);
  const [showChaptersEditor, setShowChaptersEditor] = useState(false);

  const chipBtn = (active: boolean): React.CSSProperties => ({
    minHeight: 32,
    padding: '4px 8px',
    borderRadius: 8,
    border: active ? '1px solid #ff4b6e' : '1px solid #2b324a',
    background: active ? 'rgba(255, 75, 110, 0.16)' : '#171c2d',
    color: active ? '#ff8fa3' : '#e2e8f0',
    fontSize: 11,
    fontWeight: 600,
    cursor: 'pointer',
    display: 'inline-flex',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 4,
  });

  const miniLabel: React.CSSProperties = {
    fontSize: 11,
    fontWeight: 600,
    color: '#cbd5e1',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 6,
  };

  const canSaveAb = abLoopA !== null && abLoopB !== null && abLoopB > abLoopA;

  const handleAddSpeedStep = () => {
    const val = Number(customSpeedInput);
    if (!Number.isFinite(val) || val < 0.25 || val > 3.0) return;
    const rounded = Math.round(val * 100) / 100;
    onUpdatePrefs({
      ...prefs,
      customSpeedSteps: [...prefs.customSpeedSteps, rounded],
    });
    setCustomSpeedInput('');
    onSelectSpeed(rounded);
  };

  return (
    <div
      data-testid="b6-player-section"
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
        data-testid="b6-player-toggle-btn"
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
          <Gauge size={14} color="#ff4b6e" />
          Advanced Controls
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
          {/* #51 Hold-to-2x, #54 Storyboard, #56 Tab Hide Auto-Pause, #60 Ambient Glow */}
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 5 }}>
            <button
              type="button"
              data-testid="b6-hold2x-btn"
              style={chipBtn(prefs.holdTo2xEnabled)}
              onClick={() =>
                onUpdatePrefs({ ...prefs, holdTo2xEnabled: !prefs.holdTo2xEnabled })
              }
            >
              Hold 2× {prefs.holdTo2xEnabled ? 'ON' : 'OFF'}
            </button>
            <button
              type="button"
              data-testid="b6-tab-autopause-btn"
              style={chipBtn(prefs.autoPauseOnTabHide)}
              onClick={() =>
                onUpdatePrefs({ ...prefs, autoPauseOnTabHide: !prefs.autoPauseOnTabHide })
              }
            >
              Tab-Hide Pause {prefs.autoPauseOnTabHide ? 'ON' : 'OFF'}
            </button>
            <button
              type="button"
              data-testid="b6-storyboard-btn"
              style={chipBtn(prefs.storyboardPreviewEnabled)}
              onClick={() =>
                onUpdatePrefs({
                  ...prefs,
                  storyboardPreviewEnabled: !prefs.storyboardPreviewEnabled,
                })
              }
            >
              Scrub Preview {prefs.storyboardPreviewEnabled ? 'ON' : 'OFF'}
            </button>
            <button
              type="button"
              data-testid="b6-ambient-glow-btn"
              style={chipBtn(prefs.ambientGlowEnabled)}
              onClick={() =>
                onUpdatePrefs({ ...prefs, ambientGlowEnabled: !prefs.ambientGlowEnabled })
              }
            >
              Ambient Glow {prefs.ambientGlowEnabled ? 'ON' : 'OFF'}
            </button>
          </div>
          {prefs.storyboardPreviewEnabled && (isYouTube || !isCorsSafeDirectSrc) && (
            <div style={{ fontSize: 10.5, color: '#94a3b8', lineHeight: 1.35 }}>
              Scrub preview uses video thumbnail fallback on embedded/CORS-restricted streams.
            </div>
          )}

          {/* #52 Custom Speed Steps Editor */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
            <div style={miniLabel}>
              <span>Speed Presets ({activeSpeed.toFixed(2).replace(/\.00$/, '')}×)</span>
              <button
                type="button"
                style={{
                  background: 'transparent',
                  border: 'none',
                  color: '#94a3b8',
                  fontSize: 10.5,
                  cursor: 'pointer',
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 3,
                }}
                onClick={() =>
                  onUpdatePrefs({ ...prefs, customSpeedSteps: [...DEFAULT_SPEED_STEPS] })
                }
              >
                <RotateCcw size={11} /> Reset
              </button>
            </div>
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 4 }}>
              {prefs.customSpeedSteps.map((spd) => {
                const isAct = Math.abs(activeSpeed - spd) < 0.02;
                return (
                  <div key={spd} style={{ display: 'inline-flex', alignItems: 'center', gap: 1 }}>
                    <button
                      type="button"
                      style={{
                        ...chipBtn(isAct),
                        borderRadius: prefs.customSpeedSteps.length > 1 ? '8px 0 0 8px' : 8,
                        padding: '4px 7px',
                      }}
                      onClick={() => onSelectSpeed(spd)}
                    >
                      {spd}×
                    </button>
                    {prefs.customSpeedSteps.length > 1 && (
                      <button
                        type="button"
                        aria-label={`Remove ${spd}x speed`}
                        style={{
                          minHeight: 32,
                          padding: '0 4px',
                          borderRadius: '0 8px 8px 0',
                          border: '1px solid #2b324a',
                          borderLeft: 'none',
                          background: '#171c2d',
                          color: '#94a3b8',
                          cursor: 'pointer',
                        }}
                        onClick={() =>
                          onUpdatePrefs({
                            ...prefs,
                            customSpeedSteps: prefs.customSpeedSteps.filter((v) => v !== spd),
                          })
                        }
                      >
                        <X size={11} />
                      </button>
                    )}
                  </div>
                );
              })}
            </div>
            <div style={{ display: 'flex', gap: 5 }}>
              <input
                type="number"
                min={0.25}
                max={3}
                step={0.05}
                value={customSpeedInput}
                onChange={(e) => setCustomSpeedInput(e.target.value)}
                placeholder="0.25 – 3.0"
                data-testid="b6-speed-input"
                style={{
                  flex: 1,
                  minWidth: 0,
                  height: 30,
                  borderRadius: 7,
                  border: '1px solid #2b324a',
                  background: '#151929',
                  color: '#f1f5f9',
                  fontSize: 11.5,
                  padding: '0 8px',
                }}
              />
              <button
                type="button"
                data-testid="b6-speed-add-btn"
                style={chipBtn(false)}
                onClick={handleAddSpeedStep}
              >
                Add
              </button>
            </div>
          </div>

          {/* #57 Fine Volume Step Control */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
            <div style={miniLabel}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <Volume2 size={12} /> Fine Volume ({volumePct}%)
              </span>
              <span style={{ display: 'inline-flex', gap: 4 }}>
                {VOLUME_STEP_OPTIONS.map((st) => (
                  <button
                    key={st}
                    type="button"
                    style={{ ...chipBtn(prefs.volumeStepPct === st), minHeight: 26, padding: '2px 6px' }}
                    onClick={() => onUpdatePrefs({ ...prefs, volumeStepPct: st })}
                  >
                    {st}%
                  </button>
                ))}
              </span>
            </div>
            <div style={{ display: 'flex', gap: 6 }}>
              <button
                type="button"
                data-testid="b6-vol-down-btn"
                style={{ ...chipBtn(false), flex: 1 }}
                onClick={() => onStepVolume(-prefs.volumeStepPct)}
              >
                −{prefs.volumeStepPct}%
              </button>
              <button
                type="button"
                data-testid="b6-vol-up-btn"
                style={{ ...chipBtn(false), flex: 1 }}
                onClick={() => onStepVolume(prefs.volumeStepPct)}
              >
                +{prefs.volumeStepPct}%
              </button>
            </div>
          </div>

          {/* #55 Per-Track Intro / Outro Trim */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
            <div style={miniLabel}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <Scissors size={12} /> Intro / Outro Trim
              </span>
              {(trim.introSec > 0 || trim.outroSec > 0) && (
                <button
                  type="button"
                  style={{
                    background: 'transparent',
                    border: 'none',
                    color: '#ff8fa3',
                    fontSize: 10.5,
                    cursor: 'pointer',
                  }}
                  onClick={() => onUpdateTrim({ introSec: 0, outroSec: 0 })}
                >
                  Clear
                </button>
              )}
            </div>
            <div style={{ display: 'flex', gap: 5, flexWrap: 'wrap' }}>
              <button
                type="button"
                style={chipBtn(trim.introSec > 0)}
                onClick={() => onUpdateTrim({ ...trim, introSec: Math.floor(currentSec) })}
              >
                Skip Intro: {formatClock(trim.introSec)}
              </button>
              <button
                type="button"
                style={chipBtn(trim.outroSec > 0)}
                onClick={() => {
                  const rem =
                    durationSec > currentSec ? Math.floor(durationSec - currentSec) : trim.outroSec;
                  onUpdateTrim({ ...trim, outroSec: Math.max(0, rem) });
                }}
              >
                Cut Outro: {trim.outroSec}s
              </button>
            </div>
          </div>

          {/* #59 Save A–B Loop as Clip Bookmark */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
            <div style={miniLabel}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <BookmarkPlus size={12} /> A–B Clip Bookmarks ({abClips.length})
              </span>
            </div>
            {canSaveAb ? (
              <div style={{ display: 'flex', gap: 5 }}>
                <input
                  type="text"
                  value={clipLabelInput}
                  onChange={(e) => setClipLabelInput(e.target.value)}
                  placeholder={`Name (${formatClock(abLoopA!)}–${formatClock(abLoopB!)})`}
                  style={{
                    flex: 1,
                    minWidth: 0,
                    height: 30,
                    borderRadius: 7,
                    border: '1px solid #2b324a',
                    background: '#151929',
                    color: '#f1f5f9',
                    fontSize: 11.5,
                    padding: '0 8px',
                  }}
                />
                <button
                  type="button"
                  data-testid="b6-save-ab-clip-btn"
                  style={chipBtn(true)}
                  onClick={() => {
                    onSaveAbClip(clipLabelInput);
                    setClipLabelInput('');
                  }}
                >
                  Save
                </button>
              </div>
            ) : (
              <div style={{ fontSize: 10.5, color: '#94a3b8' }}>
                Set both A and B loop points above to save a reusable clip.
              </div>
            )}
            {abClips.length > 0 && (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 4, maxHeight: 110, overflowY: 'auto' }}>
                {abClips.slice(0, 8).map((c) => (
                  <div
                    key={c.id}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'space-between',
                      gap: 6,
                      padding: '4px 7px',
                      borderRadius: 7,
                      background: '#161b2c',
                      fontSize: 11,
                      color: '#e2e8f0',
                    }}
                  >
                    <button
                      type="button"
                      style={{
                        background: 'transparent',
                        border: 'none',
                        color: '#e2e8f0',
                        textAlign: 'left',
                        flex: 1,
                        minWidth: 0,
                        cursor: 'pointer',
                        overflow: 'hidden',
                        textOverflow: 'ellipsis',
                        whiteSpace: 'nowrap',
                        fontSize: 11,
                      }}
                      onClick={() => onApplyAbClip(c)}
                    >
                      {c.label} · {formatClock(c.startSec)}–{formatClock(c.endSec)}
                    </button>
                    <button
                      type="button"
                      aria-label="Delete clip"
                      style={{
                        background: 'transparent',
                        border: 'none',
                        color: '#94a3b8',
                        cursor: 'pointer',
                        padding: 2,
                      }}
                      onClick={() => onDeleteAbClip(c.id)}
                    >
                      <Trash2 size={12} />
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* #58 Chapters Parser & Jump List */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
            <div style={miniLabel}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <ListVideo size={12} /> Chapters ({chapters.length})
              </span>
              <button
                type="button"
                style={{
                  background: 'transparent',
                  border: 'none',
                  color: '#ff8fa3',
                  fontSize: 10.5,
                  cursor: 'pointer',
                }}
                onClick={() => {
                  setChapterDraft(chaptersText);
                  setShowChaptersEditor((v) => !v);
                }}
              >
                {showChaptersEditor ? 'Hide' : 'Paste List'}
              </button>
            </div>
            {showChaptersEditor && (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
                <textarea
                  value={chapterDraft}
                  onChange={(e) => setChapterDraft(e.target.value)}
                  rows={3}
                  placeholder={'0:00 Intro\n1:45 Main Topic\n5:10 Summary'}
                  style={{
                    width: '100%',
                    borderRadius: 7,
                    border: '1px solid #2b324a',
                    background: '#151929',
                    color: '#f1f5f9',
                    fontSize: 11,
                    padding: 6,
                    resize: 'vertical',
                  }}
                />
                <button
                  type="button"
                  style={chipBtn(true)}
                  onClick={() => {
                    onSaveChaptersText(chapterDraft);
                    setShowChaptersEditor(false);
                  }}
                >
                  Save Chapters
                </button>
              </div>
            )}
            {chapters.length > 0 ? (
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 4, maxHeight: 92, overflowY: 'auto' }}>
                {chapters.map((ch) => (
                  <button
                    key={`${ch.startSec}-${ch.title}`}
                    type="button"
                    style={{ ...chipBtn(false), maxWidth: '100%' }}
                    onClick={() => onJumpToSec(ch.startSec)}
                  >
                    {formatClock(ch.startSec)} {ch.title.slice(0, 22)}
                  </button>
                ))}
              </div>
            ) : (
              <div style={{ fontSize: 10.5, color: '#94a3b8' }}>
                No chapters loaded — paste timestamp lines from the video description.
              </div>
            )}
          </div>

          <div style={{ fontSize: 10, color: '#64748b', lineHeight: 1.3 }}>
            Rotation lock (Portrait/Landscape) is enforced on the Android app build; Web/EXE follows system/fullscreen orientation.
          </div>
        </div>
      )}
    </div>
  );
};
