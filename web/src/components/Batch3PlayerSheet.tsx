import React, { useState } from 'react';
import {
  ChevronDown,
  ChevronUp,
  Download,
  Moon,
  Subtitles,
} from 'lucide-react';
import {
  AUTO_HIDE_OPTIONS,
  SUBTITLE_COLOR_PRESETS,
  type Batch3PlayerPrefs,
  type SubtitleVerticalPos,
} from '../utils/batch3StudioStore';

export interface Batch3PlayerSheetProps {
  prefs: Batch3PlayerPrefs;
  onUpdatePrefs: (next: Batch3PlayerPrefs) => void;
  bilingualCaptions: boolean;
  onToggleBilingualCaptions: () => void;
  hasSubtitleCues: boolean;
  onExportSubtitles: (format: 'srt' | 'vtt') => { ok: boolean; filename?: string; reason?: string };
}

/**
 * Collapsible obsidian-dark Subtitles & Display section inside the Three-Dot (⋮) menu.
 * Covers Batch 3 Features #21–#25.
 */
export const Batch3PlayerSheet: React.FC<Batch3PlayerSheetProps> = ({
  prefs,
  onUpdatePrefs,
  bilingualCaptions,
  onToggleBilingualCaptions,
  hasSubtitleCues,
  onExportSubtitles,
}) => {
  const [expanded, setExpanded] = useState(false);
  const [exportMsg, setExportMsg] = useState<string | null>(null);

  const chipBtn = (active: boolean): React.CSSProperties => ({
    minHeight: 34,
    padding: '4px 9px',
    borderRadius: 9,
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

  const labelRow: React.CSSProperties = {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    fontSize: 11,
    color: '#cbd5e1',
  };

  return (
    <div
      data-testid="b3-player-section"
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
        data-testid="b3-player-toggle-btn"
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
          <Subtitles size={14} color="#ff4b6e" />
          Subtitles &amp; Display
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
          {/* #22 Bilingual & #23 Export .srt / .vtt */}
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 5 }}>
            <button
              type="button"
              data-testid="b3-bilingual-btn"
              style={chipBtn(bilingualCaptions)}
              onClick={onToggleBilingualCaptions}
            >
              Dual CC {bilingualCaptions ? 'ON' : 'OFF'}
            </button>
            <button
              type="button"
              data-testid="b3-export-srt-btn"
              style={chipBtn(false)}
              onClick={() => {
                const res = onExportSubtitles('srt');
                setExportMsg(res.ok ? `Exported ${res.filename}` : res.reason || 'Export failed.');
              }}
            >
              <Download size={12} /> .SRT
            </button>
            <button
              type="button"
              data-testid="b3-export-vtt-btn"
              style={chipBtn(false)}
              onClick={() => {
                const res = onExportSubtitles('vtt');
                setExportMsg(res.ok ? `Exported ${res.filename}` : res.reason || 'Export failed.');
              }}
            >
              <Download size={12} /> .VTT
            </button>
          </div>

          {!hasSubtitleCues && (
            <div style={{ fontSize: 10.5, color: '#9aa2bf' }}>
              Select a caption language in CC to enable styling preview and .SRT/.VTT export.
            </div>
          )}
          {exportMsg && (
            <div data-testid="b3-export-msg" style={{ fontSize: 10.5, color: '#86efac' }}>
              {exportMsg}
            </div>
          )}

          {/* #21 Subtitle Styling Studio */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
            <div style={{ fontSize: 11, fontWeight: 600, color: '#e2e8f0' }}>
              Subtitle Style
            </div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 2 }}>
              <div style={labelRow}>
                <span>Font Size</span>
                <span>{prefs.subtitleFontSize}px</span>
              </div>
              <input
                type="range"
                data-testid="b3-sub-size-slider"
                min={12}
                max={28}
                step={1}
                value={prefs.subtitleFontSize}
                onChange={(e) =>
                  onUpdatePrefs({ ...prefs, subtitleFontSize: Number(e.target.value) })
                }
                style={{ width: '100%', accentColor: '#ff4b6e' }}
              />
            </div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 2 }}>
              <div style={labelRow}>
                <span>Background Opacity</span>
                <span>{Math.round(prefs.subtitleBgOpacity * 100)}%</span>
              </div>
              <input
                type="range"
                data-testid="b3-sub-bg-slider"
                min={0}
                max={90}
                step={5}
                value={Math.round(prefs.subtitleBgOpacity * 100)}
                onChange={(e) =>
                  onUpdatePrefs({ ...prefs, subtitleBgOpacity: Number(e.target.value) / 100 })
                }
                style={{ width: '100%', accentColor: '#ff4b6e' }}
              />
            </div>
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 5 }}>
              {SUBTITLE_COLOR_PRESETS.map((c) => (
                <button
                  key={c.id}
                  type="button"
                  data-testid={`b3-sub-color-${c.id}`}
                  style={{
                    ...chipBtn(prefs.subtitleColor === c.hex),
                    borderColor: prefs.subtitleColor === c.hex ? c.hex : '#2b324a',
                  }}
                  onClick={() => onUpdatePrefs({ ...prefs, subtitleColor: c.hex })}
                >
                  <span
                    style={{
                      width: 9,
                      height: 9,
                      borderRadius: 99,
                      background: c.hex,
                      display: 'inline-block',
                    }}
                  />
                  {c.label}
                </button>
              ))}
            </div>
            <div style={{ display: 'flex', gap: 5 }}>
              {(
                [
                  ['bottom', 'Bottom'],
                  ['lower_mid', 'Mid'],
                  ['top', 'Top'],
                ] as Array<[SubtitleVerticalPos, string]>
              ).map(([pos, label]) => (
                <button
                  key={pos}
                  type="button"
                  data-testid={`b3-sub-pos-${pos}`}
                  style={{ ...chipBtn(prefs.subtitlePosition === pos), flex: 1 }}
                  onClick={() => onUpdatePrefs({ ...prefs, subtitlePosition: pos })}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          {/* #24 Extra Night Dimmer & Warm Tint */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 5, fontSize: 11, fontWeight: 600, color: '#e2e8f0' }}>
              <Moon size={12} color="#fbbf24" /> Night Dimmer &amp; Warm Tint
            </div>
            <div style={labelRow}>
              <span>Extra Dimmer</span>
              <span>{prefs.nightDimmerPct}%</span>
            </div>
            <input
              type="range"
              data-testid="b3-night-dimmer-slider"
              min={0}
              max={75}
              step={5}
              value={prefs.nightDimmerPct}
              onChange={(e) =>
                onUpdatePrefs({ ...prefs, nightDimmerPct: Number(e.target.value) })
              }
              style={{ width: '100%', accentColor: '#fbbf24' }}
            />
            <div style={labelRow}>
              <span>Warm Eye-Care Tint</span>
              <span>{prefs.warmTintPct}%</span>
            </div>
            <input
              type="range"
              data-testid="b3-warm-tint-slider"
              min={0}
              max={45}
              step={5}
              value={prefs.warmTintPct}
              onChange={(e) =>
                onUpdatePrefs({ ...prefs, warmTintPct: Number(e.target.value) })
              }
              style={{ width: '100%', accentColor: '#fbbf24' }}
            />
          </div>

          {/* #25 Auto-Hide Controls Delay */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
            <div style={{ fontSize: 11, fontWeight: 600, color: '#e2e8f0' }}>
              Auto-Hide Controls
            </div>
            <div style={{ display: 'flex', gap: 5 }}>
              {AUTO_HIDE_OPTIONS.map((sec) => (
                <button
                  key={sec}
                  type="button"
                  data-testid={`b3-autohide-${sec === 0 ? 'never' : sec}`}
                  style={{ ...chipBtn(prefs.autoHideDelaySec === sec), flex: 1 }}
                  onClick={() => onUpdatePrefs({ ...prefs, autoHideDelaySec: sec })}
                >
                  {sec === 0 ? 'Never' : `${sec}s`}
                </button>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
