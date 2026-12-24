import React, { useState } from 'react';
import {
  Bookmark,
  BookmarkCheck,
  Calendar,
  Clock,
  Eye,
  EyeOff,
  Globe,
  Hash,
  ListPlus,
  Play,
  Search,
  Shuffle,
  SlidersHorizontal,
  Trash2,
  User,
  X,
} from 'lucide-react';
import type { MediaItem } from '../types';
import {
  type Batch8DiscoveryPrefs,
  saveBatch8Prefs,
  togglePinnedQuery,
  UPLOAD_DATE_LABELS,
  type UploadDateFilter,
  type WatchedMode,
} from '../utils/batch8DiscoveryStore';

export interface Batch8DiscoveryToolsProps {
  prefs: Batch8DiscoveryPrefs;
  currentSearchQuery: string;
  isSearchActive: boolean;
  unknownTimestampCount: number;
  bdItemCount: number;
  inItemCount: number;
  topicTags: string[];
  onUpdatePrefs: (next: Batch8DiscoveryPrefs) => void;
  onRunSearchQuery: (query: string) => void;
  onSurpriseMe: () => void;
}

/**
 * Compact obsidian-dark collapsible Search & Discovery controls for Batch 8 (#71–#80).
 * Preserves clean YouTube-style feed layout without extra clutter.
 */
export const Batch8DiscoveryTools: React.FC<Batch8DiscoveryToolsProps> = ({
  prefs,
  currentSearchQuery,
  isSearchActive,
  unknownTimestampCount,
  bdItemCount,
  inItemCount,
  topicTags,
  onUpdatePrefs,
  onRunSearchQuery,
  onSurpriseMe,
}) => {
  const [openPanel, setOpenPanel] = useState<'none' | 'filters' | 'mixer' | 'pins' | 'tags'>('none');
  const [pinDraft, setPinDraft] = useState('');

  const updateAndSave = (next: Batch8DiscoveryPrefs) => {
    saveBatch8Prefs(next);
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

  const activeFilterCount =
    (prefs.uploadDateFilter !== 'ALL' ? 1 : 0) +
    (prefs.minDurationMin > 0 || prefs.maxDurationMin < 180 ? 1 : 0) +
    (prefs.watchedMode !== 'SHOW' ? 1 : 0);

  const cycleWatchedMode = () => {
    const order: WatchedMode[] = ['SHOW', 'DIM', 'HIDE'];
    const idx = order.indexOf(prefs.watchedMode);
    const next = order[(idx + 1) % order.length];
    updateAndSave({ ...prefs, watchedMode: next });
  };

  const trimmedQuery = currentSearchQuery.trim();
  const isCurrentQueryPinned =
    trimmedQuery.length > 0 &&
    prefs.pinnedQueries.some((q) => q.toLowerCase() === trimmedQuery.toLowerCase());

  return (
    <div
      data-testid="b8-discovery-tools"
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
        {/* #71 & #75 Combined Filters toggle */}
        <button
          type="button"
          style={pillBtn(openPanel === 'filters' || activeFilterCount > 0)}
          data-testid="b8-filters-btn"
          onClick={() => setOpenPanel(openPanel === 'filters' ? 'none' : 'filters')}
        >
          <SlidersHorizontal size={12} />
          {activeFilterCount > 0 ? `Filters (${activeFilterCount})` : 'Filters'}
        </button>

        {/* #77 Quick Watched Videos Show/Dim/Hide cycle */}
        <button
          type="button"
          style={pillBtn(prefs.watchedMode !== 'SHOW')}
          data-testid="b8-watched-mode-btn"
          onClick={cycleWatchedMode}
        >
          {prefs.watchedMode === 'HIDE' ? <EyeOff size={12} /> : <Eye size={12} />}
          {prefs.watchedMode === 'SHOW'
            ? 'Watched: Show'
            : prefs.watchedMode === 'DIM'
              ? 'Watched: Dim'
              : 'Watched: Hide'}
        </button>

        {/* #74 Multi-Region Feed Mixer */}
        <button
          type="button"
          style={pillBtn(openPanel === 'mixer' || prefs.regionMixEnabled)}
          data-testid="b8-mixer-btn"
          onClick={() => setOpenPanel(openPanel === 'mixer' ? 'none' : 'mixer')}
        >
          <Globe size={12} />
          {prefs.regionMixEnabled
            ? `Mix ${prefs.bdRatioPct}% BD / ${100 - prefs.bdRatioPct}% IN`
            : 'Region Mix'}
        </button>

        {/* #76 Pinned Search Queries */}
        <button
          type="button"
          style={pillBtn(openPanel === 'pins' || prefs.pinnedQueries.length > 0)}
          data-testid="b8-pins-btn"
          onClick={() => setOpenPanel(openPanel === 'pins' ? 'none' : 'pins')}
        >
          <Bookmark size={12} />
          {prefs.pinnedQueries.length > 0 ? `Pinned (${prefs.pinnedQueries.length})` : 'Pinned'}
        </button>

        {/* #76 Quick pin current search */}
        {isSearchActive && trimmedQuery && (
          <button
            type="button"
            style={pillBtn(isCurrentQueryPinned)}
            data-testid="b8-pin-current-btn"
            onClick={() => onUpdatePrefs(togglePinnedQuery(prefs, trimmedQuery))}
          >
            {isCurrentQueryPinned ? <BookmarkCheck size={12} /> : <Bookmark size={12} />}
            {isCurrentQueryPinned ? 'Pinned Query' : 'Pin Query'}
          </button>
        )}

        {/* #79 Topic Tags */}
        {topicTags.length > 0 && (
          <button
            type="button"
            style={pillBtn(openPanel === 'tags')}
            data-testid="b8-topics-btn"
            onClick={() => setOpenPanel(openPanel === 'tags' ? 'none' : 'tags')}
          >
            <Hash size={12} /> Topics ({topicTags.length})
          </button>
        )}

        {/* #80 Surprise Me */}
        <button
          type="button"
          style={pillBtn(false)}
          data-testid="b8-surprise-btn"
          onClick={onSurpriseMe}
        >
          <Shuffle size={12} /> Surprise Me
        </button>
      </div>

      {openPanel === 'filters' && (
        <div
          data-testid="b8-filters-panel"
          style={{
            background: '#111521',
            border: '1px solid #242b40',
            borderRadius: 10,
            padding: 12,
            display: 'flex',
            flexDirection: 'column',
            gap: 10,
          }}
        >
          {/* #71 Upload Date Filter */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 11.5, color: '#cbd5e1', fontWeight: 600 }}>
              <Calendar size={13} /> Upload Date
            </div>
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
              {(Object.keys(UPLOAD_DATE_LABELS) as UploadDateFilter[]).map((key) => (
                <button
                  key={key}
                  type="button"
                  style={pillBtn(prefs.uploadDateFilter === key)}
                  data-testid={`b8-date-${key.toLowerCase()}`}
                  onClick={() => updateAndSave({ ...prefs, uploadDateFilter: key })}
                >
                  {UPLOAD_DATE_LABELS[key]}
                </button>
              ))}
            </div>
            {prefs.uploadDateFilter !== 'ALL' && unknownTimestampCount > 0 && (
              <div style={{ fontSize: 11, color: '#94a3b8' }}>
                {unknownTimestampCount} item(s) omitted because upload timestamp metadata is missing.
              </div>
            )}
          </div>

          {/* #75 Duration Range Slider */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontSize: 11.5, color: '#cbd5e1', fontWeight: 600 }}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                <Clock size={13} /> Duration Range
              </span>
              <span style={{ color: '#ff8fa3' }}>
                {prefs.minDurationMin}m – {prefs.maxDurationMin >= 180 ? '180m+' : `${prefs.maxDurationMin}m`}
              </span>
            </div>
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
              <label style={{ display: 'flex', flexDirection: 'column', gap: 4, fontSize: 11, color: '#94a3b8' }}>
                Min ({prefs.minDurationMin} min)
                <input
                  type="range"
                  min={0}
                  max={180}
                  step={5}
                  value={prefs.minDurationMin}
                  data-testid="b8-dur-min"
                  onChange={(e) => {
                    const nextMin = Number(e.target.value);
                    updateAndSave({
                      ...prefs,
                      minDurationMin: nextMin,
                      maxDurationMin: Math.max(nextMin, prefs.maxDurationMin),
                    });
                  }}
                />
              </label>
              <label style={{ display: 'flex', flexDirection: 'column', gap: 4, fontSize: 11, color: '#94a3b8' }}>
                Max ({prefs.maxDurationMin >= 180 ? '180+ min' : `${prefs.maxDurationMin} min`})
                <input
                  type="range"
                  min={0}
                  max={180}
                  step={5}
                  value={prefs.maxDurationMin}
                  data-testid="b8-dur-max"
                  onChange={(e) => {
                    const nextMax = Number(e.target.value);
                    updateAndSave({
                      ...prefs,
                      minDurationMin: Math.min(prefs.minDurationMin, nextMax),
                      maxDurationMin: nextMax,
                    });
                  }}
                />
              </label>
            </div>
          </div>

          {/* #72 Operator Help */}
          <div style={{ fontSize: 11, color: '#94a3b8', display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: 6 }}>
            <span>
              Search operators: use <strong style={{ color: '#e2e8f0' }}>&quot;exact phrase&quot;</strong> and{' '}
              <strong style={{ color: '#e2e8f0' }}>-exclude</strong>
            </span>
            {activeFilterCount > 0 && (
              <button
                type="button"
                style={{ ...pillBtn(false), minHeight: 28, padding: '2px 8px' }}
                onClick={() =>
                  updateAndSave({
                    ...prefs,
                    uploadDateFilter: 'ALL',
                    minDurationMin: 0,
                    maxDurationMin: 180,
                    watchedMode: 'SHOW',
                  })
                }
              >
                Reset Filters
              </button>
            )}
          </div>
        </div>
      )}

      {openPanel === 'mixer' && (
        <div
          data-testid="b8-mixer-panel"
          style={{
            background: '#111521',
            border: '1px solid #242b40',
            borderRadius: 10,
            padding: 12,
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
            <span style={{ fontSize: 12, fontWeight: 600, color: '#e2e8f0' }}>
              Multi-Region Feed Mixer (BD / IN)
            </span>
            <button
              type="button"
              style={pillBtn(prefs.regionMixEnabled)}
              data-testid="b8-mixer-toggle"
              onClick={() => updateAndSave({ ...prefs, regionMixEnabled: !prefs.regionMixEnabled })}
            >
              {prefs.regionMixEnabled ? 'ON' : 'OFF'}
            </button>
          </div>
          <label style={{ display: 'flex', flexDirection: 'column', gap: 4, fontSize: 11.5, color: '#cbd5e1' }}>
            <span>
              Ratio: <strong>{prefs.bdRatioPct}% BD</strong> / <strong>{100 - prefs.bdRatioPct}% IN</strong>
            </span>
            <input
              type="range"
              min={0}
              max={100}
              step={10}
              value={prefs.bdRatioPct}
              data-testid="b8-mixer-slider"
              onChange={(e) => updateAndSave({ ...prefs, bdRatioPct: Number(e.target.value) })}
            />
          </label>
          <div style={{ fontSize: 11, color: '#94a3b8' }}>
            Detected in active feed: {bdItemCount} BD • {inItemCount} IN (blends real loaded feed items proportionally).
          </div>
        </div>
      )}

      {openPanel === 'pins' && (
        <div
          data-testid="b8-pins-panel"
          style={{
            background: '#111521',
            border: '1px solid #242b40',
            borderRadius: 10,
            padding: 12,
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input
              type="text"
              value={pinDraft}
              onChange={(e) => setPinDraft(e.target.value)}
              placeholder='Pin query (supports "exact" -exclude)'
              data-testid="b8-pin-input"
              style={{
                flex: 1,
                minWidth: 180,
                background: '#0b0e17',
                border: '1px solid #27304a',
                borderRadius: 8,
                padding: '7px 10px',
                color: '#f1f5f9',
                fontSize: 12,
              }}
            />
            <button
              type="button"
              disabled={!pinDraft.trim()}
              style={pillBtn(true)}
              data-testid="b8-pin-add-btn"
              onClick={() => {
                onUpdatePrefs(togglePinnedQuery(prefs, pinDraft));
                setPinDraft('');
              }}
            >
              <Bookmark size={12} /> Pin
            </button>
          </div>
          {prefs.pinnedQueries.length === 0 ? (
            <div style={{ fontSize: 11.5, color: '#94a3b8' }}>No pinned queries yet.</div>
          ) : (
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
              {prefs.pinnedQueries.map((q) => (
                <div
                  key={q}
                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 4,
                    background: '#0b0e17',
                    border: '1px solid #262e45',
                    borderRadius: 999,
                    padding: '2px 4px 2px 10px',
                  }}
                >
                  <button
                    type="button"
                    onClick={() => onRunSearchQuery(q)}
                    style={{
                      background: 'transparent',
                      border: 'none',
                      color: '#e2e8f0',
                      fontSize: 11.5,
                      fontWeight: 600,
                      cursor: 'pointer',
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: 4,
                    }}
                  >
                    <Search size={11} /> {q}
                  </button>
                  <button
                    type="button"
                    aria-label={`Remove pinned query ${q}`}
                    onClick={() => onUpdatePrefs(togglePinnedQuery(prefs, q))}
                    style={{
                      background: 'transparent',
                      border: 'none',
                      color: '#94a3b8',
                      cursor: 'pointer',
                      display: 'inline-flex',
                      padding: 4,
                    }}
                  >
                    <Trash2 size={12} />
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {openPanel === 'tags' && topicTags.length > 0 && (
        <div
          data-testid="b8-tags-panel"
          style={{
            background: '#111521',
            border: '1px solid #242b40',
            borderRadius: 10,
            padding: 10,
            display: 'flex',
            flexWrap: 'wrap',
            gap: 6,
          }}
        >
          {topicTags.map((tag) => (
            <button
              key={tag}
              type="button"
              style={pillBtn(false)}
              onClick={() => onRunSearchQuery(tag)}
            >
              <Hash size={11} /> {tag}
            </button>
          ))}
        </div>
      )}
    </div>
  );
};

export interface ChannelQuickPreviewModalProps {
  channelName: string;
  videos: MediaItem[];
  onClose: () => void;
  onPlay: (item: MediaItem) => void;
  onAddToQueue: (item: MediaItem) => void;
  onSearchFullChannel: (channelName: string) => void;
}

/** #78 Channel Quick-Preview Sheet (compact obsidian overlay without leaving current screen) */
export const ChannelQuickPreviewModal: React.FC<ChannelQuickPreviewModalProps> = ({
  channelName,
  videos,
  onClose,
  onPlay,
  onAddToQueue,
  onSearchFullChannel,
}) => {
  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={`Channel preview: ${channelName}`}
      data-testid="b8-channel-preview-modal"
      onClick={onClose}
      style={{
        position: 'fixed',
        inset: 0,
        zIndex: 1200,
        background: 'rgba(5, 7, 14, 0.78)',
        display: 'flex',
        alignItems: 'flex-end',
        justifyContent: 'center',
        padding: 12,
      }}
    >
      <div
        onClick={(e) => e.stopPropagation()}
        style={{
          width: '100%',
          maxWidth: 560,
          maxHeight: '78vh',
          background: '#0f1320',
          border: '1px solid #252d44',
          borderRadius: 16,
          padding: 14,
          display: 'flex',
          flexDirection: 'column',
          gap: 10,
          overflow: 'hidden',
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8, minWidth: 0 }}>
            <User size={16} color="#ff8fa3" />
            <div style={{ minWidth: 0 }}>
              <div style={{ fontSize: 14, fontWeight: 700, color: '#f8fafc', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                {channelName}
              </div>
              <div style={{ fontSize: 11, color: '#94a3b8' }}>
                {videos.length} video(s) in current feed / history
              </div>
            </div>
          </div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
            <button
              type="button"
              onClick={() => {
                onClose();
                onSearchFullChannel(channelName);
              }}
              style={{
                padding: '6px 10px',
                borderRadius: 999,
                border: '1px solid #ff4b6e',
                background: 'rgba(255, 75, 110, 0.16)',
                color: '#ff8fa3',
                fontSize: 11.5,
                fontWeight: 600,
                cursor: 'pointer',
                display: 'inline-flex',
                alignItems: 'center',
                gap: 4,
              }}
            >
              <Search size={12} /> Browse All
            </button>
            <button
              type="button"
              aria-label="Close channel preview"
              onClick={onClose}
              style={{
                width: 34,
                height: 34,
                borderRadius: 999,
                border: '1px solid #262e45',
                background: '#161b2c',
                color: '#e2e8f0',
                cursor: 'pointer',
                display: 'inline-flex',
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <X size={15} />
            </button>
          </div>
        </div>

        <div style={{ overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: 8 }}>
          {videos.length === 0 ? (
            <div style={{ fontSize: 12, color: '#94a3b8', padding: '12px 4px' }}>
              No cached videos for this channel yet. Tap Browse All to fetch live uploads.
            </div>
          ) : (
            videos.map((v) => (
              <div
                key={v.id}
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 10,
                  padding: 6,
                  borderRadius: 10,
                  background: '#14192a',
                  border: '1px solid #1f273d',
                }}
              >
                <img
                  src={v.thumbnailUrl}
                  alt={v.title}
                  loading="lazy"
                  style={{ width: 96, height: 54, borderRadius: 6, objectFit: 'cover', flexShrink: 0, cursor: 'pointer' }}
                  onClick={() => {
                    onClose();
                    onPlay(v);
                  }}
                />
                <div style={{ flex: 1, minWidth: 0, cursor: 'pointer' }} onClick={() => { onClose(); onPlay(v); }}>
                  <div style={{ fontSize: 12.5, fontWeight: 600, color: '#f1f5f9', display: '-webkit-box', WebkitLineClamp: 2, WebkitBoxOrient: 'vertical', overflow: 'hidden' }}>
                    {v.title}
                  </div>
                  <div style={{ fontSize: 11, color: '#94a3b8', marginTop: 2 }}>
                    {[v.durationText, v.viewsText].filter(Boolean).join(' • ')}
                  </div>
                </div>
                <div style={{ display: 'flex', gap: 4 }}>
                  <button
                    type="button"
                    aria-label={`Play ${v.title}`}
                    onClick={() => { onClose(); onPlay(v); }}
                    style={{ width: 32, height: 32, borderRadius: 999, border: '1px solid #2b3552', background: '#1b2238', color: '#f8fafc', cursor: 'pointer', display: 'inline-flex', alignItems: 'center', justifyContent: 'center' }}
                  >
                    <Play size={13} />
                  </button>
                  <button
                    type="button"
                    aria-label={`Add ${v.title} to queue`}
                    onClick={() => onAddToQueue(v)}
                    style={{ width: 32, height: 32, borderRadius: 999, border: '1px solid #2b3552', background: '#1b2238', color: '#cbd5e1', cursor: 'pointer', display: 'inline-flex', alignItems: 'center', justifyContent: 'center' }}
                  >
                    <ListPlus size={13} />
                  </button>
                </div>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
};
