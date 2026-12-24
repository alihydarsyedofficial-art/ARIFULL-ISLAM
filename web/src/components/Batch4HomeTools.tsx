import React, { useState } from 'react';
import {
  ArrowDown,
  ArrowUp,
  Eye,
  EyeOff,
  Filter,
  LayoutList,
  ListPlus,
  ShieldOff,
} from 'lucide-react';
import type { MediaItem } from '../types';
import {
  type Batch4Prefs,
  HOME_SECTION_LABELS,
  MOOD_PRESET_LABELS,
  type MoodPreset,
  moveHomeSection,
  resolveYouTubePlaylist,
  saveBatch4Prefs,
} from '../utils/batch4Store';

export interface Batch4HomeToolsProps {
  prefs: Batch4Prefs;
  dedupeRemovedCount: number;
  blockShorts: boolean;
  onUpdatePrefs: (next: Batch4Prefs) => void;
  onToggleBlockShorts: () => void;
  onImportPlaylistToQueue: (items: MediaItem[], playlistId: string) => void;
}

/**
 * Compact obsidian-dark Home controls covering Batch 4 Features #31–#35:
 * Dedupe/Re-upload Filter, Home Layout Builder, Shorts Hide Toggle,
 * Mood-Based Feed Presets, and YouTube Playlist URL Import.
 */
export const Batch4HomeTools: React.FC<Batch4HomeToolsProps> = ({
  prefs,
  dedupeRemovedCount,
  blockShorts,
  onUpdatePrefs,
  onToggleBlockShorts,
  onImportPlaylistToQueue,
}) => {
  const [openPanel, setOpenPanel] = useState<'none' | 'layout' | 'playlist'>('none');
  const [playlistUrl, setPlaylistUrl] = useState('');
  const [isImporting, setIsImporting] = useState(false);
  const [importFeedback, setImportFeedback] = useState<string | null>(null);

  const updateAndSave = (next: Batch4Prefs) => {
    saveBatch4Prefs(next);
    onUpdatePrefs(next);
  };

  const pillBtn = (active: boolean): React.CSSProperties => ({
    minHeight: 34,
    padding: '4px 10px',
    borderRadius: 999,
    border: active ? '1px solid #ff4b6e' : '1px solid #262e45',
    background: active ? 'rgba(255, 75, 110, 0.16)' : '#121624',
    color: active ? '#ff8fa3' : '#cbd5e1',
    fontSize: 11.5,
    fontWeight: 600,
    cursor: 'pointer',
    display: 'inline-flex',
    alignItems: 'center',
    gap: 5,
    whiteSpace: 'nowrap',
    flexShrink: 0,
  });

  const handleImportPlaylist = async () => {
    setIsImporting(true);
    setImportFeedback(null);
    const res = await resolveYouTubePlaylist(playlistUrl);
    setIsImporting(false);
    if (res.ok) {
      onImportPlaylistToQueue(res.items, res.playlistId);
      setImportFeedback(`Imported ${res.items.length} videos into Queue.`);
      setPlaylistUrl('');
    } else {
      setImportFeedback(res.error);
    }
  };

  return (
    <div
      data-testid="b4-home-tools"
      style={{ display: 'flex', flexDirection: 'column', gap: 8, marginBottom: 10 }}
    >
      <div
        style={{
          display: 'flex',
          gap: 6,
          overflowX: 'auto',
          alignItems: 'center',
          paddingBottom: 2,
          scrollbarWidth: 'thin',
        }}
      >
        {/* #31 Dedupe toggle */}
        <button
          type="button"
          style={pillBtn(prefs.dedupeEnabled)}
          data-testid="b4-dedupe-btn"
          onClick={() => updateAndSave({ ...prefs, dedupeEnabled: !prefs.dedupeEnabled })}
        >
          <Filter size={12} />
          {prefs.dedupeEnabled
            ? dedupeRemovedCount > 0
              ? `Dedupe (${dedupeRemovedCount})`
              : 'Dedupe ON'
            : 'Dedupe'}
        </button>

        {/* #33 Shorts Hide Toggle */}
        <button
          type="button"
          style={pillBtn(blockShorts)}
          data-testid="b4-hide-shorts-btn"
          onClick={onToggleBlockShorts}
        >
          <ShieldOff size={12} />
          {blockShorts ? 'Shorts Hidden' : 'Hide Shorts'}
        </button>

        {/* #34 Mood Presets */}
        {(Object.keys(MOOD_PRESET_LABELS) as MoodPreset[]).map((mood) => (
          <button
            key={mood}
            type="button"
            style={pillBtn(prefs.moodPreset === mood && mood !== 'all')}
            data-testid={`b4-mood-${mood}`}
            onClick={() => updateAndSave({ ...prefs, moodPreset: mood })}
          >
            {MOOD_PRESET_LABELS[mood]}
          </button>
        ))}

        {/* #32 Layout Builder */}
        <button
          type="button"
          style={pillBtn(openPanel === 'layout')}
          data-testid="b4-layout-btn"
          onClick={() => setOpenPanel(openPanel === 'layout' ? 'none' : 'layout')}
        >
          <LayoutList size={12} /> Layout
        </button>

        {/* #35 YouTube Playlist Import */}
        <button
          type="button"
          style={pillBtn(openPanel === 'playlist')}
          data-testid="b4-playlist-import-btn"
          onClick={() => setOpenPanel(openPanel === 'playlist' ? 'none' : 'playlist')}
        >
          <ListPlus size={12} /> Import Playlist
        </button>
      </div>

      {openPanel === 'layout' && (
        <div
          data-testid="b4-layout-panel"
          style={{
            background: '#111521',
            border: '1px solid #242b40',
            borderRadius: 10,
            padding: 10,
            display: 'flex',
            flexDirection: 'column',
            gap: 6,
          }}
        >
          <div style={{ fontSize: 11.5, color: '#94a3b8', fontWeight: 600 }}>
            Show / Hide &amp; Reorder Home Sections
          </div>
          {prefs.homeSectionOrder.map((secId, idx) => {
            const isHidden = prefs.hiddenHomeSections.includes(secId);
            return (
              <div
                key={secId}
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  padding: '6px 8px',
                  borderRadius: 8,
                  background: '#0b0e17',
                  border: '1px solid #1e2436',
                  gap: 8,
                }}
              >
                <span style={{ fontSize: 12, color: isHidden ? '#64748b' : '#e2e8f0', fontWeight: 600 }}>
                  {HOME_SECTION_LABELS[secId]}
                </span>
                <div style={{ display: 'flex', gap: 4 }}>
                  <button
                    type="button"
                    disabled={idx === 0}
                    aria-label={`Move ${HOME_SECTION_LABELS[secId]} up`}
                    onClick={() =>
                      updateAndSave({ ...prefs, homeSectionOrder: moveHomeSection(prefs.homeSectionOrder, secId, -1) })
                    }
                    style={{ ...pillBtn(false), padding: '4px 7px', opacity: idx === 0 ? 0.4 : 1 }}
                  >
                    <ArrowUp size={12} />
                  </button>
                  <button
                    type="button"
                    disabled={idx === prefs.homeSectionOrder.length - 1}
                    aria-label={`Move ${HOME_SECTION_LABELS[secId]} down`}
                    onClick={() =>
                      updateAndSave({ ...prefs, homeSectionOrder: moveHomeSection(prefs.homeSectionOrder, secId, 1) })
                    }
                    style={{
                      ...pillBtn(false),
                      padding: '4px 7px',
                      opacity: idx === prefs.homeSectionOrder.length - 1 ? 0.4 : 1,
                    }}
                  >
                    <ArrowDown size={12} />
                  </button>
                  {secId !== 'feed' && (
                    <button
                      type="button"
                      aria-label={isHidden ? `Show ${HOME_SECTION_LABELS[secId]}` : `Hide ${HOME_SECTION_LABELS[secId]}`}
                      onClick={() => {
                        const nextHidden = isHidden
                          ? prefs.hiddenHomeSections.filter((x) => x !== secId)
                          : [...prefs.hiddenHomeSections, secId];
                        updateAndSave({ ...prefs, hiddenHomeSections: nextHidden });
                      }}
                      style={{ ...pillBtn(!isHidden), padding: '4px 7px' }}
                    >
                      {isHidden ? <EyeOff size={12} /> : <Eye size={12} />}
                    </button>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}

      {openPanel === 'playlist' && (
        <div
          data-testid="b4-playlist-panel"
          style={{
            background: '#111521',
            border: '1px solid #242b40',
            borderRadius: 10,
            padding: 10,
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input
              type="text"
              value={playlistUrl}
              onChange={(e) => setPlaylistUrl(e.target.value)}
              placeholder="Paste YouTube playlist URL or PL... ID"
              data-testid="b4-playlist-input"
              style={{
                flex: 1,
                minWidth: 200,
                background: '#0b0e17',
                border: '1px solid #27304a',
                borderRadius: 8,
                padding: '8px 10px',
                color: '#f1f5f9',
                fontSize: 12,
              }}
            />
            <button
              type="button"
              disabled={isImporting || !playlistUrl.trim()}
              onClick={() => void handleImportPlaylist()}
              data-testid="b4-playlist-submit"
              style={{ ...pillBtn(true), padding: '8px 12px', opacity: isImporting ? 0.6 : 1 }}
            >
              {isImporting ? 'Importing…' : 'Add to Queue'}
            </button>
          </div>
          {importFeedback && (
            <div style={{ fontSize: 11.5, color: '#93c5fd' }} data-testid="b4-playlist-feedback">
              {importFeedback}
            </div>
          )}
        </div>
      )}
    </div>
  );
};
