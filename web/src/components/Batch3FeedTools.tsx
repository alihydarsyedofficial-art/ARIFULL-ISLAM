import React, { useState } from 'react';
import {
  Ban,
  History,
  Layers,
  Pause,
  Play,
  Plus,
  Trash2,
  X,
} from 'lucide-react';
import type { MediaItem } from '../types';
import {
  type Batch3FeedPrefs,
  type ContinueWatchingEntry,
  type SeriesEpisodeGroup,
  type SmartCategory,
  clearSearchHistory,
  deleteSearchHistoryEntry,
  saveBatch3FeedPrefs,
} from '../utils/batch3StudioStore';

export interface Batch3FeedToolsProps {
  continueWatching: ContinueWatchingEntry[];
  feedPrefs: Batch3FeedPrefs;
  activeSmartCategoryId: string | null;
  seriesGroups: SeriesEpisodeGroup[];
  onResumeMedia: (media: MediaItem) => void;
  onRemoveContinueWatching: (id: string) => void;
  onSelectSmartCategory: (id: string | null) => void;
  onUpdateFeedPrefs: (next: Batch3FeedPrefs) => void;
  onSelectSearchHistory: (query: string) => void;
}

function fmtShortTime(sec: number): string {
  const s = Math.max(0, Math.floor(sec));
  const m = Math.floor(s / 60);
  const r = s % 60;
  return `${m}:${String(r).padStart(2, '0')}`;
}

/**
 * Compact obsidian-dark Home Feed utilities covering Batch 3 Features #26–#30:
 * Continue Watching row, Custom Smart Categories, Series/Episode Auto-Grouping,
 * Channel/Keyword Blocklist, and Search History Controls.
 */
export const Batch3FeedTools: React.FC<Batch3FeedToolsProps> = ({
  continueWatching,
  feedPrefs,
  activeSmartCategoryId,
  seriesGroups,
  onResumeMedia,
  onRemoveContinueWatching,
  onSelectSmartCategory,
  onUpdateFeedPrefs,
  onSelectSearchHistory,
}) => {
  const [panel, setPanel] = useState<'none' | 'smart' | 'block' | 'history'>('none');
  const [catLabel, setCatLabel] = useState('');
  const [catKeywords, setCatKeywords] = useState('');
  const [blockChannelDraft, setBlockChannelDraft] = useState('');
  const [blockKeywordDraft, setBlockKeywordDraft] = useState('');

  const updateAndSave = (next: Batch3FeedPrefs) => {
    saveBatch3FeedPrefs(next);
    onUpdateFeedPrefs(next);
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

  const handleAddSmartCategory = () => {
    const label = catLabel.trim().slice(0, 24);
    const kws = catKeywords
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean)
      .slice(0, 8);
    if (!label || !kws.length) return;
    const created: SmartCategory = {
      id: `${Date.now().toString(36)}`,
      label,
      keywords: kws,
    };
    updateAndSave({
      ...feedPrefs,
      smartCategories: [...feedPrefs.smartCategories, created].slice(0, 20),
    });
    setCatLabel('');
    setCatKeywords('');
  };

  const blockedCount = feedPrefs.blockedChannels.length + feedPrefs.blockedKeywords.length;

  return (
    <div
      data-testid="b3-feed-tools"
      style={{
        display: 'flex',
        flexDirection: 'column',
        gap: 10,
        marginBottom: 12,
      }}
    >
      {/* #26 Continue Watching Row */}
      {continueWatching.length > 0 && (
        <div data-testid="b3-continue-watching-row" style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
          <div style={{ fontSize: 12, fontWeight: 700, color: '#e2e8f0' }}>
            Continue Watching
          </div>
          <div
            style={{
              display: 'flex',
              gap: 10,
              overflowX: 'auto',
              paddingBottom: 4,
              scrollbarWidth: 'thin',
            }}
          >
            {continueWatching.slice(0, 12).map((entry) => {
              const pct =
                entry.durationSec > 0
                  ? Math.max(4, Math.min(100, Math.round((entry.positionSec / entry.durationSec) * 100)))
                  : 18;
              return (
                <div
                  key={entry.media.id}
                  data-testid={`b3-continue-card-${entry.media.id}`}
                  style={{
                    minWidth: 168,
                    maxWidth: 168,
                    borderRadius: 10,
                    background: '#111521',
                    border: '1px solid #22293e',
                    overflow: 'hidden',
                    flexShrink: 0,
                    position: 'relative',
                  }}
                >
                  <button
                    type="button"
                    onClick={() => onResumeMedia({ ...entry.media, startSec: entry.positionSec })}
                    style={{
                      width: '100%',
                      background: 'transparent',
                      border: 'none',
                      padding: 0,
                      textAlign: 'left',
                      cursor: 'pointer',
                      color: '#f1f5f9',
                    }}
                  >
                    <div style={{ position: 'relative', height: 92, background: '#07090f' }}>
                      {entry.media.thumbnailUrl && (
                        <img
                          src={entry.media.thumbnailUrl}
                          alt={entry.media.title}
                          style={{ width: '100%', height: '100%', objectFit: 'cover', display: 'block' }}
                        />
                      )}
                      <span
                        style={{
                          position: 'absolute',
                          right: 6,
                          bottom: 8,
                          padding: '1px 5px',
                          borderRadius: 4,
                          background: 'rgba(0,0,0,0.8)',
                          fontSize: 10,
                          color: '#fff',
                          fontWeight: 600,
                        }}
                      >
                        {fmtShortTime(entry.positionSec)}
                      </span>
                      <div style={{ position: 'absolute', left: 0, right: 0, bottom: 0, height: 3, background: 'rgba(255,255,255,0.2)' }}>
                        <div style={{ width: `${pct}%`, height: '100%', background: '#ff4b6e' }} />
                      </div>
                    </div>
                    <div
                      style={{
                        padding: '6px 8px',
                        fontSize: 11.5,
                        fontWeight: 600,
                        lineHeight: 1.25,
                        display: '-webkit-box',
                        WebkitLineClamp: 2,
                        WebkitBoxOrient: 'vertical',
                        overflow: 'hidden',
                      }}
                    >
                      {entry.media.title}
                    </div>
                  </button>
                  <button
                    type="button"
                    aria-label="Remove from continue watching"
                    onClick={() => onRemoveContinueWatching(entry.media.id)}
                    style={{
                      position: 'absolute',
                      top: 4,
                      right: 4,
                      width: 24,
                      height: 24,
                      borderRadius: 99,
                      border: 'none',
                      background: 'rgba(0,0,0,0.72)',
                      color: '#fff',
                      display: 'inline-flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      cursor: 'pointer',
                    }}
                  >
                    <X size={12} />
                  </button>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* Compact Control Strip (#27 Smart Categories, #28 Series Grouping, #29 Blocklist, #30 Search History) */}
      <div style={{ display: 'flex', gap: 6, overflowX: 'auto', alignItems: 'center', paddingBottom: 2 }}>
        {feedPrefs.smartCategories.length > 0 && (
          <button
            type="button"
            style={pillBtn(activeSmartCategoryId === null)}
            onClick={() => onSelectSmartCategory(null)}
          >
            All Feed
          </button>
        )}
        {feedPrefs.smartCategories.map((cat) => (
          <button
            key={cat.id}
            type="button"
            data-testid={`b3-smart-tab-${cat.id}`}
            style={pillBtn(activeSmartCategoryId === cat.id)}
            onClick={() =>
              onSelectSmartCategory(activeSmartCategoryId === cat.id ? null : cat.id)
            }
          >
            {cat.label}
          </button>
        ))}
        <button
          type="button"
          data-testid="b3-open-smart-btn"
          style={pillBtn(panel === 'smart')}
          onClick={() => setPanel((p) => (p === 'smart' ? 'none' : 'smart'))}
        >
          <Plus size={12} /> Smart Tab
        </button>
        <button
          type="button"
          data-testid="b3-series-toggle-btn"
          style={pillBtn(feedPrefs.seriesGroupingEnabled)}
          onClick={() =>
            updateAndSave({
              ...feedPrefs,
              seriesGroupingEnabled: !feedPrefs.seriesGroupingEnabled,
            })
          }
        >
          <Layers size={12} /> Series {feedPrefs.seriesGroupingEnabled ? 'ON' : 'OFF'}
        </button>
        <button
          type="button"
          data-testid="b3-open-block-btn"
          style={pillBtn(panel === 'block' || blockedCount > 0)}
          onClick={() => setPanel((p) => (p === 'block' ? 'none' : 'block'))}
        >
          <Ban size={12} /> Blocklist{blockedCount > 0 ? ` (${blockedCount})` : ''}
        </button>
        <button
          type="button"
          data-testid="b3-open-history-btn"
          style={pillBtn(panel === 'history')}
          onClick={() => setPanel((p) => (p === 'history' ? 'none' : 'history'))}
        >
          <History size={12} /> Search History
        </button>
      </div>

      {/* #27 Custom Smart Categories Editor */}
      {panel === 'smart' && (
        <div
          data-testid="b3-smart-panel"
          style={{
            background: '#0f1320',
            border: '1px solid #262e45',
            borderRadius: 12,
            padding: 10,
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
            <input
              type="text"
              data-testid="b3-smart-label-input"
              placeholder="Tab name (e.g. Natok)"
              value={catLabel}
              onChange={(e) => setCatLabel(e.target.value)}
              style={{
                flex: '1 1 120px',
                minHeight: 34,
                borderRadius: 8,
                border: '1px solid #2b324a',
                background: '#161b2c',
                color: '#f8fafc',
                fontSize: 12,
                padding: '0 9px',
              }}
            />
            <input
              type="text"
              data-testid="b3-smart-kw-input"
              placeholder="Keywords (comma separated)"
              value={catKeywords}
              onChange={(e) => setCatKeywords(e.target.value)}
              style={{
                flex: '2 1 180px',
                minHeight: 34,
                borderRadius: 8,
                border: '1px solid #2b324a',
                background: '#161b2c',
                color: '#f8fafc',
                fontSize: 12,
                padding: '0 9px',
              }}
            />
            <button
              type="button"
              data-testid="b3-smart-add-btn"
              style={pillBtn(true)}
              onClick={handleAddSmartCategory}
            >
              Add
            </button>
          </div>
          {feedPrefs.smartCategories.length > 0 && (
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
              {feedPrefs.smartCategories.map((cat) => (
                <span
                  key={cat.id}
                  style={{
                    fontSize: 11,
                    color: '#e2e8f0',
                    background: '#171c2d',
                    border: '1px solid #2b324a',
                    borderRadius: 8,
                    padding: '4px 8px',
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 6,
                  }}
                >
                  {cat.label}: {cat.keywords.join(', ')}
                  <button
                    type="button"
                    aria-label={`Delete ${cat.label}`}
                    onClick={() => {
                      if (activeSmartCategoryId === cat.id) onSelectSmartCategory(null);
                      updateAndSave({
                        ...feedPrefs,
                        smartCategories: feedPrefs.smartCategories.filter((c) => c.id !== cat.id),
                      });
                    }}
                    style={{ background: 'transparent', border: 'none', color: '#fb7185', cursor: 'pointer', padding: 0 }}
                  >
                    <Trash2 size={11} />
                  </button>
                </span>
              ))}
            </div>
          )}
        </div>
      )}

      {/* #29 Channel / Keyword Blocklist */}
      {panel === 'block' && (
        <div
          data-testid="b3-block-panel"
          style={{
            background: '#0f1320',
            border: '1px solid #262e45',
            borderRadius: 12,
            padding: 10,
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
            <input
              type="text"
              data-testid="b3-block-channel-input"
              placeholder="Block channel name"
              value={blockChannelDraft}
              onChange={(e) => setBlockChannelDraft(e.target.value)}
              style={{
                flex: '1 1 150px',
                minHeight: 34,
                borderRadius: 8,
                border: '1px solid #2b324a',
                background: '#161b2c',
                color: '#f8fafc',
                fontSize: 12,
                padding: '0 9px',
              }}
            />
            <button
              type="button"
              data-testid="b3-block-channel-add-btn"
              style={pillBtn(true)}
              onClick={() => {
                const v = blockChannelDraft.trim();
                if (!v) return;
                if (!feedPrefs.blockedChannels.some((c) => c.toLowerCase() === v.toLowerCase())) {
                  updateAndSave({
                    ...feedPrefs,
                    blockedChannels: [...feedPrefs.blockedChannels, v],
                  });
                }
                setBlockChannelDraft('');
              }}
            >
              Block Channel
            </button>
          </div>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
            <input
              type="text"
              data-testid="b3-block-kw-input"
              placeholder="Block keyword"
              value={blockKeywordDraft}
              onChange={(e) => setBlockKeywordDraft(e.target.value)}
              style={{
                flex: '1 1 150px',
                minHeight: 34,
                borderRadius: 8,
                border: '1px solid #2b324a',
                background: '#161b2c',
                color: '#f8fafc',
                fontSize: 12,
                padding: '0 9px',
              }}
            />
            <button
              type="button"
              data-testid="b3-block-kw-add-btn"
              style={pillBtn(true)}
              onClick={() => {
                const v = blockKeywordDraft.trim();
                if (!v) return;
                if (!feedPrefs.blockedKeywords.some((k) => k.toLowerCase() === v.toLowerCase())) {
                  updateAndSave({
                    ...feedPrefs,
                    blockedKeywords: [...feedPrefs.blockedKeywords, v],
                  });
                }
                setBlockKeywordDraft('');
              }}
            >
              Block Word
            </button>
          </div>
          {blockedCount > 0 && (
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
              {feedPrefs.blockedChannels.map((ch) => (
                <span key={`ch-${ch}`} style={pillBtn(false)}>
                  CH: {ch}
                  <button
                    type="button"
                    aria-label={`Unblock channel ${ch}`}
                    onClick={() =>
                      updateAndSave({
                        ...feedPrefs,
                        blockedChannels: feedPrefs.blockedChannels.filter((x) => x !== ch),
                      })
                    }
                    style={{ background: 'transparent', border: 'none', color: '#fb7185', cursor: 'pointer', padding: 0 }}
                  >
                    <X size={11} />
                  </button>
                </span>
              ))}
              {feedPrefs.blockedKeywords.map((kw) => (
                <span key={`kw-${kw}`} style={pillBtn(false)}>
                  KW: {kw}
                  <button
                    type="button"
                    aria-label={`Unblock keyword ${kw}`}
                    onClick={() =>
                      updateAndSave({
                        ...feedPrefs,
                        blockedKeywords: feedPrefs.blockedKeywords.filter((x) => x !== kw),
                      })
                    }
                    style={{ background: 'transparent', border: 'none', color: '#fb7185', cursor: 'pointer', padding: 0 }}
                  >
                    <X size={11} />
                  </button>
                </span>
              ))}
            </div>
          )}
        </div>
      )}

      {/* #30 Search History Controls */}
      {panel === 'history' && (
        <div
          data-testid="b3-history-panel"
          style={{
            background: '#0f1320',
            border: '1px solid #262e45',
            borderRadius: 12,
            padding: 10,
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6, justifyContent: 'space-between', alignItems: 'center' }}>
            <button
              type="button"
              data-testid="b3-history-pause-btn"
              style={pillBtn(feedPrefs.searchHistoryPaused)}
              onClick={() =>
                updateAndSave({
                  ...feedPrefs,
                  searchHistoryPaused: !feedPrefs.searchHistoryPaused,
                })
              }
            >
              {feedPrefs.searchHistoryPaused ? <Play size={12} /> : <Pause size={12} />}
              {feedPrefs.searchHistoryPaused ? 'Resume Recording' : 'Pause History'}
            </button>
            {feedPrefs.searchHistory.length > 0 && (
              <button
                type="button"
                data-testid="b3-history-clear-btn"
                style={pillBtn(false)}
                onClick={() => onUpdateFeedPrefs(clearSearchHistory(feedPrefs))}
              >
                <Trash2 size={12} /> Clear All
              </button>
            )}
          </div>
          {feedPrefs.searchHistory.length === 0 ? (
            <div style={{ fontSize: 11, color: '#9aa2bf' }}>
              {feedPrefs.searchHistoryPaused ? 'Search history recording is paused.' : 'No saved search queries yet.'}
            </div>
          ) : (
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
              {feedPrefs.searchHistory.map((q) => (
                <span
                  key={q}
                  style={{
                    minHeight: 32,
                    borderRadius: 999,
                    background: '#171c2d',
                    border: '1px solid #2b324a',
                    color: '#e2e8f0',
                    fontSize: 11.5,
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 4,
                    padding: '0 8px',
                  }}
                >
                  <button
                    type="button"
                    onClick={() => onSelectSearchHistory(q)}
                    style={{ background: 'transparent', border: 'none', color: '#e2e8f0', cursor: 'pointer', fontSize: 11.5, padding: '4px 2px' }}
                  >
                    {q}
                  </button>
                  <button
                    type="button"
                    aria-label={`Delete search ${q}`}
                    onClick={() => onUpdateFeedPrefs(deleteSearchHistoryEntry(feedPrefs, q))}
                    style={{ background: 'transparent', border: 'none', color: '#94a3b8', cursor: 'pointer', padding: 2 }}
                  >
                    <X size={11} />
                  </button>
                </span>
              ))}
            </div>
          )}
        </div>
      )}

      {/* #28 Series / Episode Auto-Grouping Shelf */}
      {feedPrefs.seriesGroupingEnabled && seriesGroups.length > 0 && (
        <div data-testid="b3-series-shelf" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          <div style={{ fontSize: 12, fontWeight: 700, color: '#e2e8f0' }}>
            Grouped Series ({seriesGroups.length})
          </div>
          {seriesGroups.slice(0, 6).map((group) => (
            <div
              key={group.key}
              style={{
                background: '#0f1320',
                border: '1px solid #22293e',
                borderRadius: 10,
                padding: 8,
                display: 'flex',
                flexDirection: 'column',
                gap: 6,
              }}
            >
              <div style={{ fontSize: 12, fontWeight: 700, color: '#ff8fa3' }}>
                {group.seriesTitle} ({group.episodes.length} episodes)
              </div>
              <div style={{ display: 'flex', gap: 6, overflowX: 'auto' }}>
                {group.episodes.map(({ item, episodeNum }) => (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => onResumeMedia(item)}
                    style={{
                      ...pillBtn(false),
                      borderRadius: 8,
                    }}
                  >
                    Ep {episodeNum}
                  </button>
                ))}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
