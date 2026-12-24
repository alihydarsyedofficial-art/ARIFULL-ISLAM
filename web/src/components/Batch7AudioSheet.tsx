import React, { useRef, useState } from 'react';
import {
  AudioLines,
  ChevronDown,
  ChevronUp,
  FolderOpen,
  Heart,
  NotebookPen,
  Save,
  Shuffle,
  Trash2,
} from 'lucide-react';
import {
  RUMBLE_CUT_OPTIONS,
  type Batch7AudioPrefs,
  type CustomEqPreset,
} from '../utils/batch7AudioStore';

export interface Batch7AudioSheetProps {
  prefs: Batch7AudioPrefs;
  onUpdatePrefs: (next: Batch7AudioPrefs) => void;
  isCorsSafeDirectSrc: boolean;
  isYouTube: boolean;
  isLiked: boolean;
  likedCount: number;
  onToggleLike: () => void;
  onShuffleLiked: () => void;
  onPlayLocalFile: (file: File) => void;
  customEqPresets: CustomEqPreset[];
  onSaveEqPreset: (name: string) => void;
  onApplyEqPreset: (preset: CustomEqPreset) => void;
  onDeleteEqPreset: (id: string) => void;
  lyricsNote: string;
  onSaveLyricsNote: (text: string) => void;
  channelName: string;
  savedChannelSpeed: number | null;
  activeSpeed: number;
  onSaveChannelSpeed: (speed: number | null) => void;
}

/**
 * Collapsible obsidian-dark Audio & Music Studio section inside the Three-Dot (⋮) menu.
 * Covers Batch 7 Features #61–#70 cleanly with zero main-player clutter.
 */
export const Batch7AudioSheet: React.FC<Batch7AudioSheetProps> = ({
  prefs,
  onUpdatePrefs,
  isCorsSafeDirectSrc,
  isYouTube,
  isLiked,
  likedCount,
  onToggleLike,
  onShuffleLiked,
  onPlayLocalFile,
  customEqPresets,
  onSaveEqPreset,
  onApplyEqPreset,
  onDeleteEqPreset,
  lyricsNote,
  onSaveLyricsNote,
  channelName,
  savedChannelSpeed,
  activeSpeed,
  onSaveChannelSpeed,
}) => {
  const [expanded, setExpanded] = useState(false);
  const [presetName, setPresetName] = useState('');
  const [showNotesEditor, setShowNotesEditor] = useState(false);
  const [notesDraft, setNotesDraft] = useState(lyricsNote);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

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

  return (
    <div
      data-testid="b7-audio-section"
      style={{
        marginTop: 6,
        borderTop: '1px solid #22283d',
        paddingTop: 6,
        display: 'flex',
        flexDirection: 'column',
        gap: 6,
      }}
    >
      <input
        ref={fileInputRef}
        type="file"
        accept="audio/*,video/*"
        style={{ display: 'none' }}
        onChange={(e) => {
          const f = e.target.files?.[0];
          if (f) onPlayLocalFile(f);
          e.target.value = '';
        }}
      />
      <button
        type="button"
        data-testid="b7-audio-toggle-btn"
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
          <AudioLines size={14} color="#ff4b6e" />
          Music &amp; Pro Audio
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
          {/* #61 Local Media File, #63 Liked Tracks & Shuffle Mix */}
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 5 }}>
            <button
              type="button"
              data-testid="b7-local-file-btn"
              style={chipBtn(false)}
              onClick={() => fileInputRef.current?.click()}
            >
              <FolderOpen size={12} /> Open Local File
            </button>
            <button
              type="button"
              data-testid="b7-like-track-btn"
              style={chipBtn(isLiked)}
              onClick={onToggleLike}
            >
              <Heart size={12} fill={isLiked ? '#ff8fa3' : 'none'} />
              {isLiked ? 'Liked' : 'Like'} ({likedCount})
            </button>
            {likedCount > 0 && (
              <button
                type="button"
                data-testid="b7-shuffle-liked-btn"
                style={chipBtn(false)}
                onClick={onShuffleLiked}
              >
                <Shuffle size={12} /> Shuffle Liked
              </button>
            )}
          </div>

          {/* #62 Sleep Fade-Out, #64 Duplicate Queue Guard, #65 Restore Queue, #67 Pitch Lock */}
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 5 }}>
            <button
              type="button"
              data-testid="b7-sleep-fade-btn"
              style={chipBtn(prefs.sleepFadeOutEnabled)}
              onClick={() =>
                onUpdatePrefs({ ...prefs, sleepFadeOutEnabled: !prefs.sleepFadeOutEnabled })
              }
            >
              Sleep Fade-Out {prefs.sleepFadeOutEnabled ? 'ON' : 'OFF'}
            </button>
            <button
              type="button"
              data-testid="b7-pitch-lock-btn"
              style={chipBtn(prefs.pitchLockEnabled)}
              onClick={() =>
                onUpdatePrefs({ ...prefs, pitchLockEnabled: !prefs.pitchLockEnabled })
              }
            >
              Pitch Lock {prefs.pitchLockEnabled ? 'ON' : 'OFF'}
            </button>
            <button
              type="button"
              data-testid="b7-dup-queue-btn"
              style={chipBtn(prefs.duplicateQueueGuard)}
              onClick={() =>
                onUpdatePrefs({ ...prefs, duplicateQueueGuard: !prefs.duplicateQueueGuard })
              }
            >
              Dup Queue Guard {prefs.duplicateQueueGuard ? 'ON' : 'OFF'}
            </button>
            <button
              type="button"
              data-testid="b7-restore-queue-btn"
              style={chipBtn(prefs.autoRestoreQueue)}
              onClick={() =>
                onUpdatePrefs({ ...prefs, autoRestoreQueue: !prefs.autoRestoreQueue })
              }
            >
              Restore Queue {prefs.autoRestoreQueue ? 'ON' : 'OFF'}
            </button>
          </div>

          {/* #68 Voice Rumble Cut (High-Pass Filter) */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
            <div style={miniLabel}>
              <span>Rumble Cut (High-Pass)</span>
              <button
                type="button"
                data-testid="b7-rumble-toggle-btn"
                style={{ ...chipBtn(prefs.rumbleCutEnabled), minHeight: 26, padding: '2px 7px' }}
                onClick={() =>
                  onUpdatePrefs({ ...prefs, rumbleCutEnabled: !prefs.rumbleCutEnabled })
                }
              >
                {prefs.rumbleCutEnabled ? 'ON' : 'OFF'}
              </button>
            </div>
            {prefs.rumbleCutEnabled && (
              <div style={{ display: 'flex', gap: 5 }}>
                {RUMBLE_CUT_OPTIONS.map((hz) => (
                  <button
                    key={hz}
                    type="button"
                    style={{ ...chipBtn(prefs.rumbleCutHz === hz), flex: 1 }}
                    onClick={() => onUpdatePrefs({ ...prefs, rumbleCutHz: hz })}
                  >
                    {hz} Hz
                  </button>
                ))}
              </div>
            )}
            {(isYouTube || !isCorsSafeDirectSrc) && (
              <div style={{ fontSize: 10, color: '#94a3b8' }}>
                High-pass filter &amp; Pitch Lock apply on direct/local streams (embedded YouTube manages audio natively).
              </div>
            )}
          </div>

          {/* #70 Per-Channel Speed Memory */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
            <div style={miniLabel}>
              <span>Channel Speed Memory</span>
              <button
                type="button"
                style={{ ...chipBtn(prefs.perChannelSpeedMemory), minHeight: 26, padding: '2px 7px' }}
                onClick={() =>
                  onUpdatePrefs({ ...prefs, perChannelSpeedMemory: !prefs.perChannelSpeedMemory })
                }
              >
                {prefs.perChannelSpeedMemory ? 'ON' : 'OFF'}
              </button>
            </div>
            {channelName && (
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 5 }}>
                <button
                  type="button"
                  style={chipBtn(savedChannelSpeed !== null)}
                  onClick={() => onSaveChannelSpeed(activeSpeed)}
                >
                  Save {activeSpeed}× for {channelName.slice(0, 14)}
                </button>
                {savedChannelSpeed !== null && (
                  <button
                    type="button"
                    style={chipBtn(false)}
                    onClick={() => onSaveChannelSpeed(null)}
                  >
                    Clear ({savedChannelSpeed}×)
                  </button>
                )}
              </div>
            )}
          </div>

          {/* #66 Custom EQ Preset Saver */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
            <div style={miniLabel}>
              <span>Custom EQ Presets ({customEqPresets.length})</span>
            </div>
            <div style={{ display: 'flex', gap: 5 }}>
              <input
                type="text"
                value={presetName}
                onChange={(e) => setPresetName(e.target.value)}
                placeholder="Preset name (e.g. Lecture)"
                data-testid="b7-eq-preset-input"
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
                data-testid="b7-eq-preset-save-btn"
                style={chipBtn(false)}
                onClick={() => {
                  if (!presetName.trim()) return;
                  onSaveEqPreset(presetName.trim());
                  setPresetName('');
                }}
              >
                <Save size={12} /> Save
              </button>
            </div>
            {customEqPresets.length > 0 && (
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 4 }}>
                {customEqPresets.map((p) => (
                  <div key={p.id} style={{ display: 'inline-flex', alignItems: 'center' }}>
                    <button
                      type="button"
                      style={{ ...chipBtn(false), borderRadius: '8px 0 0 8px' }}
                      onClick={() => onApplyEqPreset(p)}
                    >
                      {p.name}
                    </button>
                    <button
                      type="button"
                      aria-label={`Delete preset ${p.name}`}
                      style={{
                        minHeight: 32,
                        padding: '0 5px',
                        borderRadius: '0 8px 8px 0',
                        border: '1px solid #2b324a',
                        borderLeft: 'none',
                        background: '#171c2d',
                        color: '#94a3b8',
                        cursor: 'pointer',
                      }}
                      onClick={() => onDeleteEqPreset(p.id)}
                    >
                      <Trash2 size={11} />
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* #69 Manual Lyrics / Study Notes Editor */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
            <div style={miniLabel}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <NotebookPen size={12} /> Lyrics / Notes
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
                  setNotesDraft(lyricsNote);
                  setShowNotesEditor((v) => !v);
                }}
              >
                {showNotesEditor ? 'Hide' : lyricsNote ? 'Edit' : 'Add'}
              </button>
            </div>
            {showNotesEditor ? (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
                <textarea
                  value={notesDraft}
                  onChange={(e) => setNotesDraft(e.target.value)}
                  rows={4}
                  placeholder="Write lyrics, study points, or personal notes…"
                  data-testid="b7-lyrics-input"
                  style={{
                    width: '100%',
                    borderRadius: 7,
                    border: '1px solid #2b324a',
                    background: '#151929',
                    color: '#f1f5f9',
                    fontSize: 11.5,
                    padding: 6,
                    resize: 'vertical',
                  }}
                />
                <div style={{ display: 'flex', gap: 5 }}>
                  <button
                    type="button"
                    data-testid="b7-lyrics-save-btn"
                    style={{ ...chipBtn(true), flex: 1 }}
                    onClick={() => {
                      onSaveLyricsNote(notesDraft);
                      setShowNotesEditor(false);
                    }}
                  >
                    Save Notes
                  </button>
                  {lyricsNote && (
                    <button
                      type="button"
                      style={chipBtn(false)}
                      onClick={() => {
                        setNotesDraft('');
                        onSaveLyricsNote('');
                        setShowNotesEditor(false);
                      }}
                    >
                      Clear
                    </button>
                  )}
                </div>
              </div>
            ) : (
              lyricsNote && (
                <div
                  style={{
                    fontSize: 11,
                    color: '#cbd5e1',
                    whiteSpace: 'pre-wrap',
                    maxHeight: 84,
                    overflowY: 'auto',
                    background: '#151929',
                    borderRadius: 7,
                    padding: 6,
                  }}
                >
                  {lyricsNote}
                </div>
              )
            )}
          </div>
        </div>
      )}
    </div>
  );
};
