import React, { useMemo, useState } from 'react';
import {
  Calendar,
  CheckSquare,
  Download,
  FileText,
  GripVertical,
  Link2,
  ListPlus,
  Play,
  ShieldCheck,
  Star,
  Trash2,
  ArrowUp,
  ArrowDown,
  Clock,
  Layers,
  X,
} from 'lucide-react';
import type { MediaItem, OfflineMediaRecord, PlaylistModel, WatchHistoryEntry } from '../types';
import {
  type Batch9LibraryPrefs,
  evaluateSmartPlaylist,
  formatPlaylistExport,
  getStaleQueueIds,
  groupHistoryByDate,
  moveArrayItem,
  parseBulkYouTubeUrls,
  saveBatch9Prefs,
  setVideoRatingNote,
  triggerTextDownload,
  verifyOfflineRecordsIntegrity,
} from '../utils/batch9LibraryStore';

const AVATAR_COLORS = ['#E53935', '#1E88E5', '#43A047', '#8E24AA', '#FB8C00', '#00897B'];
function chColor(name: string): string {
  let h = 0;
  for (let i = 0; i < name.length; i++) h = (h * 31 + name.charCodeAt(i)) | 0;
  return AVATAR_COLORS[Math.abs(h) % AVATAR_COLORS.length];
}

const pillBtn = (active: boolean): React.CSSProperties => ({
  minHeight: 32,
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

/** #85 Pinned Favorite Channels Bar (compact circular avatar bar at top of Home) */
export const Batch9PinnedChannelsBar: React.FC<{
  channels: string[];
  onSelectChannel: (channel: string) => void;
}> = ({ channels, onSelectChannel }) => {
  const unique = useMemo(() => {
    const seen = new Set<string>();
    return channels.filter((c) => {
      const k = c.trim().toLowerCase();
      if (!k || seen.has(k)) return false;
      seen.add(k);
      return true;
    }).slice(0, 14);
  }, [channels]);

  if (unique.length === 0) return null;

  return (
    <div
      data-testid="b9-pinned-channels-bar"
      style={{
        display: 'flex',
        alignItems: 'center',
        gap: 10,
        overflowX: 'auto',
        padding: '4px 0 6px',
        scrollbarWidth: 'thin',
      }}
    >
      {unique.map((ch) => (
        <button
          key={ch}
          type="button"
          onClick={() => onSelectChannel(ch)}
          title={ch}
          style={{
            background: 'transparent',
            border: 'none',
            cursor: 'pointer',
            display: 'flex',
            flexDirection: 'column',
            alignItems: 'center',
            gap: 4,
            minWidth: 52,
            maxWidth: 68,
            flexShrink: 0,
            padding: 0,
          }}
        >
          <span
            style={{
              width: 40,
              height: 40,
              borderRadius: '50%',
              background: chColor(ch),
              border: '2px solid #2a3350',
              color: '#ffffff',
              fontSize: 15,
              fontWeight: 700,
              display: 'inline-flex',
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            {(ch.trim()[0] || '?').toUpperCase()}
          </span>
          <span
            style={{
              fontSize: 10,
              color: '#cbd5e1',
              maxWidth: 64,
              overflow: 'hidden',
              textOverflow: 'ellipsis',
              whiteSpace: 'nowrap',
            }}
          >
            {ch}
          </span>
        </button>
      ))}
    </div>
  );
};

export interface Batch9QueueToolsProps {
  prefs: Batch9LibraryPrefs;
  queue: MediaItem[];
  playlists: PlaylistModel[];
  watchHistory: WatchHistoryEntry[];
  feedPool: MediaItem[];
  onUpdatePrefs: (next: Batch9LibraryPrefs) => void;
  onUpdateQueue: (next: MediaItem[]) => void;
  onAddPlaylist: (name: string, items: MediaItem[]) => void;
  onPlayMedia: (item: MediaItem) => void;
  onQueueItems: (items: MediaItem[]) => void;
  onExportMessage?: (msg: string) => void;
}

/**
 * Unified Batch 9 Queue, Playlist & History Tools:
 * #81 Multi-Select, #82 Drag-and-Drop Reorder, #83 Watch Later Cleanup Reminder,
 * #84 Rule-Based Smart Playlists, #86 Export (.m3u/.txt/.csv),
 * #87 Bulk URL Import, #88 Private Star Rating & Review Note,
 * #89 Watch History Calendar View.
 */
export const Batch9QueueTools: React.FC<Batch9QueueToolsProps> = ({
  prefs,
  queue,
  playlists,
  watchHistory,
  feedPool,
  onUpdatePrefs,
  onUpdateQueue,
  onAddPlaylist,
  onPlayMedia,
  onQueueItems,
  onExportMessage,
}) => {
  const [openTab, setOpenTab] = useState<'none' | 'smart' | 'import' | 'export' | 'calendar' | 'cleanup'>('none');
  const [selectMode, setSelectMode] = useState(false);
  const [selectedIndices, setSelectedIndices] = useState<Set<number>>(new Set());
  const [dragIdx, setDragIdx] = useState<number | null>(null);

  // #84 Smart Playlist draft
  const [spName, setSpName] = useState('');
  const [spKeyword, setSpKeyword] = useState('');
  const [spMaxMin, setSpMaxMin] = useState('15');
  const [spMinStars, setSpMinStars] = useState('0');

  // #87 Bulk URL Import
  const [bulkText, setBulkText] = useState('');
  const [bulkPlaylistName, setBulkPlaylistName] = useState('Imported Links');
  const [bulkFeedback, setBulkFeedback] = useState<string | null>(null);

  // #88 Rating & Note modal target
  const [ratingTarget, setRatingTarget] = useState<{ id: string; title: string } | null>(null);
  const [draftStars, setDraftStars] = useState(4);
  const [draftNote, setDraftNote] = useState('');

  // #89 Calendar date filter
  const [selectedDay, setSelectedDay] = useState<string | null>(null);

  const staleIds = useMemo(() => getStaleQueueIds(queue, prefs), [queue, prefs]);
  const historyGroups = useMemo(() => groupHistoryByDate(watchHistory), [watchHistory]);
  const combinedPool = useMemo<MediaItem[]>(() => {
    const historyItems: MediaItem[] = watchHistory.map((w) => ({
      id: w.id,
      title: w.title,
      channel: w.channel,
      thumbnailUrl: w.thumbnailUrl,
      durationSec: w.durationSec,
      durationText: w.durationText,
      viewsText: w.viewsText,
      viewsCount: 0,
      uploadedTimestamp: w.watchedAtMs,
      source: w.source,
    }));
    return [...queue, ...feedPool, ...historyItems];
  }, [queue, feedPool, watchHistory]);

  const toggleIndex = (idx: number) => {
    setSelectedIndices((prev) => {
      const next = new Set(prev);
      if (next.has(idx)) next.delete(idx);
      else next.add(idx);
      return next;
    });
  };

  const openRatingEditor = (id: string, title: string) => {
    const existing = prefs.ratings[id];
    setDraftStars(existing?.stars || 4);
    setDraftNote(existing?.note || '');
    setRatingTarget({ id, title });
  };

  const handleBulkExport = (name: string, items: MediaItem[], format: 'm3u' | 'txt' | 'csv') => {
    if (items.length === 0) return;
    const out = formatPlaylistExport(name, items, format);
    triggerTextDownload(out.filename, out.content, out.mimeType);
    onExportMessage?.(`Exported ${out.filename} (${items.length} items)`);
  };

  return (
    <div data-testid="b9-queue-tools" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
      <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', alignItems: 'center' }}>
        <button
          type="button"
          style={pillBtn(selectMode)}
          data-testid="b9-select-mode-btn"
          onClick={() => {
            setSelectMode(!selectMode);
            setSelectedIndices(new Set());
          }}
        >
          <CheckSquare size={12} /> {selectMode ? `Cancel (${selectedIndices.size})` : 'Batch Select'}
        </button>

        {staleIds.length > 0 && (
          <button
            type="button"
            style={pillBtn(openTab === 'cleanup' || true)}
            data-testid="b9-stale-badge-btn"
            onClick={() => setOpenTab(openTab === 'cleanup' ? 'none' : 'cleanup')}
          >
            <Clock size={12} /> {staleIds.length} Old ({prefs.watchLaterMaxDays}d+)
          </button>
        )}

        <button
          type="button"
          style={pillBtn(openTab === 'smart')}
          data-testid="b9-smart-playlists-btn"
          onClick={() => setOpenTab(openTab === 'smart' ? 'none' : 'smart')}
        >
          <Layers size={12} /> Smart Playlists ({prefs.smartPlaylists.length})
        </button>

        <button
          type="button"
          style={pillBtn(openTab === 'import')}
          data-testid="b9-bulk-import-btn"
          onClick={() => setOpenTab(openTab === 'import' ? 'none' : 'import')}
        >
          <Link2 size={12} /> Bulk URL Import
        </button>

        <button
          type="button"
          style={pillBtn(openTab === 'export')}
          data-testid="b9-export-btn"
          onClick={() => setOpenTab(openTab === 'export' ? 'none' : 'export')}
        >
          <Download size={12} /> Export
        </button>

        <button
          type="button"
          style={pillBtn(openTab === 'calendar')}
          data-testid="b9-calendar-btn"
          onClick={() => setOpenTab(openTab === 'calendar' ? 'none' : 'calendar')}
        >
          <Calendar size={12} /> History Calendar
        </button>

        <button
          type="button"
          style={pillBtn(openTab === 'cleanup')}
          data-testid="b9-cleanup-settings-btn"
          onClick={() => setOpenTab(openTab === 'cleanup' ? 'none' : 'cleanup')}
        >
          <Clock size={12} /> Cleanup ({prefs.watchLaterMaxDays}d)
        </button>
      </div>

      {/* #81 Batch Multi-Select Toolbar */}
      {selectMode && queue.length > 0 && (
        <div
          style={{
            display: 'flex',
            gap: 8,
            flexWrap: 'wrap',
            alignItems: 'center',
            padding: 8,
            borderRadius: 10,
            background: '#111521',
            border: '1px solid #28324c',
          }}
        >
          <button
            type="button"
            style={pillBtn(false)}
            onClick={() => setSelectedIndices(new Set(queue.map((_, i) => i)))}
          >
            Select All
          </button>
          <button
            type="button"
            disabled={selectedIndices.size === 0}
            style={pillBtn(true)}
            onClick={() => {
              const items = queue.filter((_, i) => selectedIndices.has(i));
              onAddPlaylist(`Selected (${items.length})`, items);
              setSelectMode(false);
              setSelectedIndices(new Set());
            }}
          >
            <ListPlus size={12} /> Save as Playlist
          </button>
          <button
            type="button"
            disabled={selectedIndices.size === 0}
            style={pillBtn(false)}
            onClick={() => {
              const items = queue.filter((_, i) => selectedIndices.has(i));
              handleBulkExport('selected_queue', items, 'm3u');
            }}
          >
            <Download size={12} /> Export M3U
          </button>
          <button
            type="button"
            disabled={selectedIndices.size === 0}
            style={pillBtn(false)}
            onClick={() => {
              onUpdateQueue(queue.filter((_, i) => !selectedIndices.has(i)));
              setSelectedIndices(new Set());
            }}
          >
            <Trash2 size={12} /> Delete ({selectedIndices.size})
          </button>
        </div>
      )}

      {/* #83 Watch Later Cleanup Reminder */}
      {openTab === 'cleanup' && (
        <div
          data-testid="b9-cleanup-panel"
          style={{
            padding: 10,
            borderRadius: 10,
            background: '#111521',
            border: '1px solid #242b40',
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 8 }}>
            <span style={{ fontSize: 12, color: '#e2e8f0', fontWeight: 600 }}>
              Watch Later Cleanup Age: {prefs.watchLaterMaxDays} days ({staleIds.length} stale item(s))
            </span>
            <div style={{ display: 'flex', gap: 6 }}>
              {[7, 14, 30, 60, 90].map((d) => (
                <button
                  key={d}
                  type="button"
                  style={pillBtn(prefs.watchLaterMaxDays === d)}
                  onClick={() => {
                    const next = { ...prefs, watchLaterMaxDays: d };
                    saveBatch9Prefs(next);
                    onUpdatePrefs(next);
                  }}
                >
                  {d}d
                </button>
              ))}
            </div>
          </div>
          {staleIds.length > 0 && (
            <button
              type="button"
              style={{ ...pillBtn(true), alignSelf: 'flex-start' }}
              onClick={() => {
                const staleSet = new Set(staleIds);
                onUpdateQueue(queue.filter((x) => !staleSet.has(x.id)));
              }}
            >
              <Trash2 size={12} /> Remove {staleIds.length} Stale Video(s)
            </button>
          )}
        </div>
      )}

      {/* #84 Rule-Based Smart Playlists */}
      {openTab === 'smart' && (
        <div
          data-testid="b9-smart-panel"
          style={{
            padding: 10,
            borderRadius: 10,
            background: '#111521',
            border: '1px solid #242b40',
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input
              type="text"
              value={spName}
              onChange={(e) => setSpName(e.target.value)}
              placeholder="Playlist name (e.g. Short Islamic)"
              style={{ flex: 1, minWidth: 140, background: '#0b0e17', border: '1px solid #27304a', borderRadius: 8, padding: '6px 9px', color: '#f1f5f9', fontSize: 12 }}
            />
            <input
              type="text"
              value={spKeyword}
              onChange={(e) => setSpKeyword(e.target.value)}
              placeholder="Keyword (e.g. islamic)"
              style={{ flex: 1, minWidth: 120, background: '#0b0e17', border: '1px solid #27304a', borderRadius: 8, padding: '6px 9px', color: '#f1f5f9', fontSize: 12 }}
            />
            <input
              type="number"
              min={0}
              max={180}
              value={spMaxMin}
              onChange={(e) => setSpMaxMin(e.target.value)}
              placeholder="Max min"
              title="Max duration in minutes (0 = any)"
              style={{ width: 78, background: '#0b0e17', border: '1px solid #27304a', borderRadius: 8, padding: '6px 8px', color: '#f1f5f9', fontSize: 12 }}
            />
            <input
              type="number"
              min={0}
              max={5}
              value={spMinStars}
              onChange={(e) => setSpMinStars(e.target.value)}
              placeholder="Stars"
              title="Minimum star rating (0 = any)"
              style={{ width: 64, background: '#0b0e17', border: '1px solid #27304a', borderRadius: 8, padding: '6px 8px', color: '#f1f5f9', fontSize: 12 }}
            />
            <button
              type="button"
              disabled={!spName.trim()}
              style={pillBtn(true)}
              onClick={() => {
                const next = {
                  ...prefs,
                  smartPlaylists: [
                    {
                      id: `sp_${Date.now()}`,
                      name: spName.trim(),
                      keyword: spKeyword.trim(),
                      maxDurationMin: Math.max(0, Number(spMaxMin) || 0),
                      minStars: Math.max(0, Math.min(5, Number(spMinStars) || 0)),
                    },
                    ...prefs.smartPlaylists,
                  ],
                };
                saveBatch9Prefs(next);
                onUpdatePrefs(next);
                setSpName('');
                setSpKeyword('');
              }}
            >
              Add Rule
            </button>
          </div>
          {prefs.smartPlaylists.map((rule) => {
            const matches = evaluateSmartPlaylist(rule, combinedPool, prefs.ratings);
            return (
              <div
                key={rule.id}
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  gap: 8,
                  padding: '6px 8px',
                  borderRadius: 8,
                  background: '#0b0e17',
                  border: '1px solid #1e2436',
                }}
              >
                <div style={{ minWidth: 0 }}>
                  <div style={{ fontSize: 12, fontWeight: 600, color: '#f1f5f9' }}>
                    {rule.name} ({matches.length})
                  </div>
                  <div style={{ fontSize: 10.5, color: '#94a3b8' }}>
                    {[
                      rule.keyword ? `kw="${rule.keyword}"` : 'any keyword',
                      rule.maxDurationMin > 0 ? `< ${rule.maxDurationMin}m` : 'any duration',
                      rule.minStars > 0 ? `≥ ${rule.minStars}★` : 'any rating',
                    ].join(' • ')}
                  </div>
                </div>
                <div style={{ display: 'flex', gap: 4 }}>
                  <button
                    type="button"
                    disabled={matches.length === 0}
                    style={pillBtn(true)}
                    onClick={() => onQueueItems(matches)}
                  >
                    <Play size={11} /> Queue All
                  </button>
                  <button
                    type="button"
                    style={pillBtn(false)}
                    onClick={() => {
                      const next = {
                        ...prefs,
                        smartPlaylists: prefs.smartPlaylists.filter((r) => r.id !== rule.id),
                      };
                      saveBatch9Prefs(next);
                      onUpdatePrefs(next);
                    }}
                  >
                    <Trash2 size={11} />
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* #87 Bulk URL Import */}
      {openTab === 'import' && (
        <div
          data-testid="b9-import-panel"
          style={{
            padding: 10,
            borderRadius: 10,
            background: '#111521',
            border: '1px solid #242b40',
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <input
            type="text"
            value={bulkPlaylistName}
            onChange={(e) => setBulkPlaylistName(e.target.value)}
            placeholder="Target playlist name"
            style={{ background: '#0b0e17', border: '1px solid #27304a', borderRadius: 8, padding: '6px 9px', color: '#f1f5f9', fontSize: 12 }}
          />
          <textarea
            rows={4}
            value={bulkText}
            onChange={(e) => setBulkText(e.target.value)}
            placeholder="Paste multiple YouTube URLs or 11-char IDs (one per line)..."
            data-testid="b9-bulk-textarea"
            style={{ background: '#0b0e17', border: '1px solid #27304a', borderRadius: 8, padding: 8, color: '#f1f5f9', fontSize: 12, resize: 'vertical' }}
          />
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', alignItems: 'center' }}>
            <button
              type="button"
              disabled={!bulkText.trim()}
              style={pillBtn(true)}
              data-testid="b9-bulk-build-btn"
              onClick={() => {
                const items = parseBulkYouTubeUrls(bulkText);
                if (items.length === 0) {
                  setBulkFeedback('No valid YouTube IDs found.');
                  return;
                }
                onAddPlaylist(bulkPlaylistName.trim() || 'Imported Links', items);
                onQueueItems(items);
                setBulkFeedback(`Imported & queued ${items.length} unique video(s).`);
                setBulkText('');
              }}
            >
              <ListPlus size={12} /> Build Playlist &amp; Queue
            </button>
            {bulkFeedback && <span style={{ fontSize: 11.5, color: '#93c5fd' }}>{bulkFeedback}</span>}
          </div>
        </div>
      )}

      {/* #86 Export Playlist (.m3u / .txt / .csv) */}
      {openTab === 'export' && (
        <div
          data-testid="b9-export-panel"
          style={{
            padding: 10,
            borderRadius: 10,
            background: '#111521',
            border: '1px solid #242b40',
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <div style={{ fontSize: 11.5, color: '#cbd5e1', fontWeight: 600 }}>
            Export Up Next Queue ({queue.length})
          </div>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            {(['m3u', 'txt', 'csv'] as const).map((fmt) => (
              <button
                key={fmt}
                type="button"
                disabled={queue.length === 0}
                style={pillBtn(false)}
                onClick={() => handleBulkExport('up_next_queue', queue, fmt)}
              >
                <FileText size={12} /> .{fmt.toUpperCase()}
              </button>
            ))}
          </div>
          {playlists.length > 0 && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
              <div style={{ fontSize: 11.5, color: '#cbd5e1', fontWeight: 600 }}>
                Saved Playlists ({playlists.length})
              </div>
              {playlists.map((pl) => (
                <div key={pl.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 6, fontSize: 11.5, color: '#e2e8f0' }}>
                  <span>{pl.name} ({pl.items.length})</span>
                  <div style={{ display: 'flex', gap: 4 }}>
                    {(['m3u', 'txt', 'csv'] as const).map((fmt) => (
                      <button
                        key={fmt}
                        type="button"
                        disabled={pl.items.length === 0}
                        style={{ ...pillBtn(false), minHeight: 28, padding: '2px 8px' }}
                        onClick={() => handleBulkExport(pl.name, pl.items, fmt)}
                      >
                        .{fmt}
                      </button>
                    ))}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {/* #89 Watch History Calendar View */}
      {openTab === 'calendar' && (
        <div
          data-testid="b9-calendar-panel"
          style={{
            padding: 10,
            borderRadius: 10,
            background: '#111521',
            border: '1px solid #242b40',
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          {historyGroups.length === 0 ? (
            <div style={{ fontSize: 11.5, color: '#94a3b8' }}>No watch history dates recorded yet.</div>
          ) : (
            <>
              <div style={{ display: 'flex', gap: 6, overflowX: 'auto' }}>
                <button
                  type="button"
                  style={pillBtn(selectedDay === null)}
                  onClick={() => setSelectedDay(null)}
                >
                  All Days ({watchHistory.length})
                </button>
                {historyGroups.map((g) => (
                  <button
                    key={g.dateKey}
                    type="button"
                    style={pillBtn(selectedDay === g.dateKey)}
                    onClick={() => setSelectedDay(g.dateKey)}
                  >
                    {g.dateKey} ({g.entries.length})
                  </button>
                ))}
              </div>
              {historyGroups
                .filter((g) => !selectedDay || g.dateKey === selectedDay)
                .slice(0, 7)
                .map((g) => (
                  <div key={g.dateKey} style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
                    <div style={{ fontSize: 11, fontWeight: 700, color: '#ff8fa3' }}>{g.dateKey}</div>
                    {g.entries.slice(0, 12).map((entry) => {
                      const r = prefs.ratings[entry.id];
                      return (
                        <div
                          key={`${g.dateKey}_${entry.id}`}
                          style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8, fontSize: 11.5, padding: '4px 6px', borderRadius: 6, background: '#0b0e17' }}
                        >
                          <span
                            style={{ flex: 1, minWidth: 0, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap', cursor: 'pointer', color: '#e2e8f0' }}
                            onClick={() =>
                              onPlayMedia({
                                id: entry.id,
                                title: entry.title,
                                channel: entry.channel,
                                thumbnailUrl: entry.thumbnailUrl,
                                durationSec: entry.durationSec,
                                durationText: entry.durationText,
                                viewsText: entry.viewsText,
                                viewsCount: 0,
                                uploadedTimestamp: entry.watchedAtMs,
                                source: entry.source,
                              })
                            }
                          >
                            {entry.title}
                          </span>
                          <button
                            type="button"
                            style={{ ...pillBtn(Boolean(r)), minHeight: 26, padding: '1px 7px' }}
                            onClick={() => openRatingEditor(entry.id, entry.title)}
                          >
                            <Star size={11} fill={r ? 'currentColor' : 'none'} />
                            {r ? `${r.stars}` : 'Rate'}
                          </button>
                        </div>
                      );
                    })}
                  </div>
                ))}
            </>
          )}
        </div>
      )}

      {/* #82 Drag-and-Drop Reorder + #81 Select + #88 Star Rating for Queue Items */}
      {queue.length > 0 && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
          {queue.map((item, idx) => {
            const rating = prefs.ratings[item.id];
            const isStale = staleIds.includes(item.id);
            return (
              <div
                key={`b9q_${item.id}_${idx}`}
                draggable
                onDragStart={() => setDragIdx(idx)}
                onDragOver={(e) => e.preventDefault()}
                onDrop={() => {
                  if (dragIdx !== null && dragIdx !== idx) {
                    onUpdateQueue(moveArrayItem(queue, dragIdx, idx));
                  }
                  setDragIdx(null);
                }}
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 8,
                  padding: '6px 10px',
                  borderRadius: 10,
                  background: '#0e121e',
                  border: isStale ? '1px solid #854d0e' : '1px solid #1f273c',
                }}
              >
                {selectMode && (
                  <input
                    type="checkbox"
                    checked={selectedIndices.has(idx)}
                    onChange={() => toggleIndex(idx)}
                    aria-label={`Select ${item.title}`}
                  />
                )}
                <span title="Drag to reorder" style={{ color: '#64748b', cursor: 'grab', display: 'inline-flex' }}>
                  <GripVertical size={14} />
                </span>
                <div style={{ flex: 1, minWidth: 0 }}>
                  <div style={{ fontSize: 12, fontWeight: 600, color: '#f1f5f9', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                    {idx + 1}. {item.title}
                  </div>
                  <div style={{ fontSize: 10.5, color: '#94a3b8' }}>
                    {item.channel}
                    {isStale ? ' • Old' : ''}
                    {rating ? ` • ${rating.stars}★` : ''}
                  </div>
                </div>
                <button
                  type="button"
                  aria-label={`Play ${item.title}`}
                  onClick={() => {
                    onUpdateQueue(queue.filter((_, i) => i !== idx));
                    onPlayMedia(item);
                  }}
                  style={{ ...pillBtn(true), minHeight: 28, padding: '2px 7px' }}
                >
                  <Play size={11} />
                </button>
                <button
                  type="button"
                  aria-label="Move up"
                  disabled={idx === 0}
                  onClick={() => onUpdateQueue(moveArrayItem(queue, idx, idx - 1))}
                  style={{ ...pillBtn(false), minHeight: 28, padding: '2px 6px', opacity: idx === 0 ? 0.35 : 1 }}
                >
                  <ArrowUp size={11} />
                </button>
                <button
                  type="button"
                  aria-label="Move down"
                  disabled={idx === queue.length - 1}
                  onClick={() => onUpdateQueue(moveArrayItem(queue, idx, idx + 1))}
                  style={{ ...pillBtn(false), minHeight: 28, padding: '2px 6px', opacity: idx === queue.length - 1 ? 0.35 : 1 }}
                >
                  <ArrowDown size={11} />
                </button>
                <button
                  type="button"
                  aria-label={`Rate ${item.title}`}
                  onClick={() => openRatingEditor(item.id, item.title)}
                  style={{ ...pillBtn(Boolean(rating)), minHeight: 28, padding: '2px 7px' }}
                >
                  <Star size={11} fill={rating ? 'currentColor' : 'none'} />
                </button>
                <button
                  type="button"
                  aria-label={`Remove ${item.title}`}
                  onClick={() => onUpdateQueue(queue.filter((_, i) => i !== idx))}
                  style={{ ...pillBtn(false), minHeight: 28, padding: '2px 6px' }}
                >
                  <Trash2 size={11} />
                </button>
              </div>
            );
          })}
        </div>
      )}

      {/* #88 Private Star Rating & Review Note Editor Modal */}
      {ratingTarget && (
        <div
          role="dialog"
          aria-modal="true"
          onClick={() => setRatingTarget(null)}
          style={{
            position: 'fixed',
            inset: 0,
            zIndex: 1250,
            background: 'rgba(5, 7, 14, 0.8)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            padding: 16,
          }}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            style={{
              width: '100%',
              maxWidth: 420,
              background: '#0f1320',
              border: '1px solid #26304b',
              borderRadius: 14,
              padding: 14,
              display: 'flex',
              flexDirection: 'column',
              gap: 10,
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <strong style={{ fontSize: 13.5, color: '#f8fafc', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                Rate &amp; Note: {ratingTarget.title}
              </strong>
              <button type="button" onClick={() => setRatingTarget(null)} style={{ background: 'transparent', border: 'none', color: '#cbd5e1', cursor: 'pointer' }}>
                <X size={16} />
              </button>
            </div>
            <div style={{ display: 'flex', gap: 6 }}>
              {[1, 2, 3, 4, 5].map((s) => (
                <button
                  key={s}
                  type="button"
                  style={pillBtn(draftStars >= s)}
                  onClick={() => setDraftStars(s)}
                >
                  <Star size={13} fill={draftStars >= s ? 'currentColor' : 'none'} /> {s}
                </button>
              ))}
            </div>
            <textarea
              rows={3}
              value={draftNote}
              onChange={(e) => setDraftNote(e.target.value)}
              placeholder="Write your private review note..."
              style={{ background: '#0b0e17', border: '1px solid #27304a', borderRadius: 8, padding: 8, color: '#f1f5f9', fontSize: 12 }}
            />
            <div style={{ display: 'flex', gap: 8, justifyContent: 'flex-end' }}>
              <button
                type="button"
                style={pillBtn(false)}
                onClick={() => {
                  onUpdatePrefs(setVideoRatingNote(prefs, ratingTarget.id, 0, ''));
                  setRatingTarget(null);
                }}
              >
                Clear
              </button>
              <button
                type="button"
                style={pillBtn(true)}
                onClick={() => {
                  onUpdatePrefs(setVideoRatingNote(prefs, ratingTarget.id, draftStars, draftNote));
                  setRatingTarget(null);
                }}
              >
                Save Note
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

/** #90 Real SHA-256 Offline File Integrity Check Panel */
export const Batch9OfflineIntegrityBar: React.FC<{
  records: OfflineMediaRecord[];
  prefs: Batch9LibraryPrefs;
  onUpdatePrefs: (next: Batch9LibraryPrefs) => void;
}> = ({ records, prefs, onUpdatePrefs }) => {
  const [busy, setBusy] = useState(false);
  const [status, setStatus] = useState<string | null>(null);

  if (records.length === 0) return null;

  const hashedCount = records.filter((r) => Boolean(prefs.offlineHashes[r.id])).length;

  return (
    <div
      data-testid="b9-integrity-bar"
      style={{
        display: 'flex',
        flexWrap: 'wrap',
        alignItems: 'center',
        justifyContent: 'space-between',
        gap: 8,
        padding: '8px 12px',
        borderRadius: 10,
        background: '#0f1320',
        border: '1px solid #20273c',
      }}
    >
      <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 11.5, color: '#cbd5e1' }}>
        <ShieldCheck size={14} color="#4ade80" />
        <span>
          SHA-256 Integrity: {hashedCount}/{records.length} fingerprinted
        </span>
        {status && <span style={{ color: '#93c5fd', fontWeight: 600 }}>• {status}</span>}
      </div>
      <button
        type="button"
        disabled={busy}
        style={pillBtn(true)}
        data-testid="b9-verify-sha256-btn"
        onClick={() => {
          setBusy(true);
          setStatus('Hashing…');
          void verifyOfflineRecordsIntegrity(records, prefs)
            .then((res) => {
              onUpdatePrefs(res.updatedPrefs);
              if (res.mismatchedIds.length > 0) {
                setStatus(`${res.mismatchedIds.length} MISMATCH! ${res.matched} OK, ${res.recorded} saved.`);
              } else {
                setStatus(`${res.matched} verified OK, ${res.recorded} newly hashed.`);
              }
            })
            .catch((err) => {
              setStatus(err instanceof Error ? err.message : 'Hash verification failed');
            })
            .finally(() => setBusy(false));
        }}
      >
        <ShieldCheck size={12} /> {busy ? 'Checking…' : 'Verify SHA-256'}
      </button>
    </div>
  );
};
