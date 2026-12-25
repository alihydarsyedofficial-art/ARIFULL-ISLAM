import React, { useEffect, useMemo, useState } from 'react';
import {
  Activity,
  FolderOpen,
  HardDrive,
  Scissors,
  Trash2,
  Wifi,
} from 'lucide-react';
import type { OfflineMediaRecord } from '../types';
import { formatBytes } from '../utils/offlineDb';
import {
  type Batch4Prefs,
  OFFLINE_FOLDERS,
  type OfflineFolder,
  type WebStorageSummary,
  classifyOfflineFolder,
  clearUnusedWebCaches,
  detectNetworkQuality,
  inspectWebStorageUsage,
  requestPersistentWebStorage,
  sampleLiveDataUsage,
  saveBatch4Prefs,
  trimOfflineRecordAndDownload,
} from '../utils/batch4Store';

export interface Batch4StorageToolsProps {
  prefs: Batch4Prefs;
  offlineRecords: OfflineMediaRecord[];
  watchedIds: Set<string>;
  activeFolder: OfflineFolder | 'ALL';
  activeDownloadSpeedBytesPerSec: number;
  onSelectFolder: (folder: OfflineFolder | 'ALL') => void;
  onUpdatePrefs: (next: Batch4Prefs) => void;
  onDeleteWatchedOffline: (ids: string[]) => void;
}

/**
 * Compact obsidian-dark Downloads/Storage tools covering Batch 4 Features #36–#41:
 * Auto Quality by Network, Live Data Usage & Speed Meter, Auto-Sorted Offline Folders,
 * Smart Storage Manager, Concurrent Download Limiter, and Local Video/MP3 Clip Trimmer.
 */
export const Batch4StorageTools: React.FC<Batch4StorageToolsProps> = ({
  prefs,
  offlineRecords,
  watchedIds,
  activeFolder,
  activeDownloadSpeedBytesPerSec,
  onSelectFolder,
  onUpdatePrefs,
  onDeleteWatchedOffline,
}) => {
  const [netStatus, setNetStatus] = useState(() => detectNetworkQuality());
  const [dataUsage, setDataUsage] = useState(() => sampleLiveDataUsage());
  const [storage, setStorage] = useState<WebStorageSummary | null>(null);
  const [trimOpen, setTrimOpen] = useState(false);
  const [trimId, setTrimId] = useState<string>('');
  const [trimStart, setTrimStart] = useState('0');
  const [trimEnd, setTrimEnd] = useState('15');
  const [trimBusy, setTrimBusy] = useState(false);
  const [trimFeedback, setTrimFeedback] = useState<string | null>(null);
  const [storageNote, setStorageNote] = useState<string | null>(null);

  useEffect(() => {
    const timer = window.setInterval(() => {
      setNetStatus(detectNetworkQuality());
      setDataUsage(sampleLiveDataUsage());
    }, 3000);
    return () => window.clearInterval(timer);
  }, []);

  useEffect(() => {
    let active = true;
    void inspectWebStorageUsage(offlineRecords, watchedIds).then((info) => {
      if (active) setStorage(info);
    });
    return () => {
      active = false;
    };
  }, [offlineRecords, watchedIds]);

  const folderCounts = useMemo(() => {
    const counts: Record<OfflineFolder, number> = {
      Movies: 0,
      Songs: 0,
      Natok: 0,
      Islamic: 0,
      Other: 0,
    };
    for (const r of offlineRecords) {
      counts[classifyOfflineFolder(r.title, r.channel)] += 1;
    }
    return counts;
  }, [offlineRecords]);

  const updateAndSave = (next: Batch4Prefs) => {
    saveBatch4Prefs(next);
    onUpdatePrefs(next);
  };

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
  });

  const handleTrim = async () => {
    const rec = offlineRecords.find((r) => r.id === (trimId || offlineRecords[0]?.id));
    if (!rec) return;
    setTrimBusy(true);
    setTrimFeedback(null);
    const res = await trimOfflineRecordAndDownload(rec, Number(trimStart) || 0, Number(trimEnd) || 15);
    setTrimBusy(false);
    setTrimFeedback(res.ok ? res.message : res.error);
  };

  const liveSpeed = Math.max(dataUsage.speedBytesPerSec, activeDownloadSpeedBytesPerSec);
  const usedPct = storage && storage.quotaBytes > 0
    ? Math.min(100, Math.round((storage.usageBytes / storage.quotaBytes) * 100))
    : 0;

  return (
    <div
      data-testid="b4-storage-tools"
      style={{
        display: 'flex',
        flexDirection: 'column',
        gap: 10,
        padding: 12,
        borderRadius: 12,
        background: '#0f1320',
        border: '1px solid #20273c',
        marginBottom: 12,
      }}
    >
      {/* #36 Network Auto-Quality & #37 Live Data Meter */}
      <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
          <button
            type="button"
            style={pillBtn(prefs.autoQualityByNetwork)}
            data-testid="b4-auto-quality-btn"
            onClick={() => updateAndSave({ ...prefs, autoQualityByNetwork: !prefs.autoQualityByNetwork })}
          >
            <Wifi size={12} /> Auto Quality: {prefs.autoQualityByNetwork ? netStatus.recommended.toUpperCase() : 'OFF'}
          </button>
          <span style={{ fontSize: 11, color: '#94a3b8' }}>{netStatus.connectionLabel}</span>
        </div>
        <div
          data-testid="b4-data-meter"
          style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 11.5, color: '#93c5fd', fontWeight: 600 }}
        >
          <Activity size={13} />
          <span>{formatBytes(dataUsage.totalTransferredBytes)}</span>
          <span style={{ color: '#64748b' }}>•</span>
          <span>{formatBytes(liveSpeed)}/s</span>
        </div>
      </div>

      {/* #40 Concurrent Download Limiter & #39 Smart Storage Manager */}
      <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 6, flexWrap: 'wrap' }}>
          <span style={{ fontSize: 11, color: '#94a3b8', fontWeight: 600 }}>Max Parallel:</span>
          {([1, 2, 3] as const).map((limit) => (
            <button
              key={limit}
              type="button"
              style={pillBtn(prefs.maxConcurrentDownloads === limit)}
              data-testid={`b4-dl-limit-${limit}`}
              onClick={() => updateAndSave({ ...prefs, maxConcurrentDownloads: limit })}
            >
              {limit}
            </button>
          ))}
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
          <span style={{ fontSize: 11, color: '#cbd5e1', display: 'inline-flex', alignItems: 'center', gap: 4 }}>
            <HardDrive size={12} />
            {storage
              ? `Offline ${formatBytes(storage.offlineBytes)}${storage.cacheBytes > 0 ? ` · Cache ${formatBytes(storage.cacheBytes)}` : ''}${storage.quotaBytes > 0 ? ` (${usedPct}% quota)` : ''}`
              : 'Measuring…'}
          </span>
          {storage && storage.estimateSupported && !storage.persisted && (
            <button
              type="button"
              style={pillBtn(false)}
              data-testid="b4-persist-storage-btn"
              onClick={() => {
                void requestPersistentWebStorage().then(async (granted) => {
                  const info = await inspectWebStorageUsage(offlineRecords, watchedIds);
                  setStorage(info);
                  setStorageNote(
                    granted
                      ? 'Persistent storage enabled — downloads protected.'
                      : 'Browser declined persistent storage lock.',
                  );
                });
              }}
            >
              Protect Storage
            </button>
          )}
          {storage && storage.cacheBytes > 0 && (
            <button
              type="button"
              style={pillBtn(false)}
              data-testid="b4-clear-cache-btn"
              onClick={() => {
                void clearUnusedWebCaches().then(async (removed) => {
                  const info = await inspectWebStorageUsage(offlineRecords, watchedIds);
                  setStorage(info);
                  setStorageNote(`Cleared ${removed} browser cache bucket(s).`);
                });
              }}
            >
              <Trash2 size={12} /> Clear Cache
            </button>
          )}
          {storage && storage.watchedOfflineIds.length > 0 && (
            <button
              type="button"
              style={{ ...pillBtn(false), borderColor: '#7f1d1d', color: '#fca5a5' }}
              data-testid="b4-delete-watched-btn"
              onClick={() => onDeleteWatchedOffline(storage.watchedOfflineIds)}
            >
              <Trash2 size={12} /> Clear Watched ({storage.watchedOfflineIds.length} · {formatBytes(storage.watchedOfflineBytes)})
            </button>
          )}
        </div>
      </div>

      {storage && storage.quotaBytes > 0 && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
          <div style={{ width: '100%', height: 5, borderRadius: 999, background: '#1e2436', overflow: 'hidden' }}>
            <div
              style={{
                width: `${usedPct}%`,
                height: '100%',
                borderRadius: 999,
                background: usedPct > 85 ? '#ef4444' : usedPct > 60 ? '#f59e0b' : '#22d3ee',
                transition: 'width 200ms ease',
              }}
            />
          </div>
          <div style={{ fontSize: 10.5, color: '#94a3b8', display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: 6 }}>
            <span>
              Used {formatBytes(storage.usageBytes)} / {formatBytes(storage.quotaBytes)}
              {storage.persisted ? ' · Protected' : ''}
            </span>
            <span>{dataUsage.resourceCount} requests measured</span>
          </div>
        </div>
      )}
      {storageNote && (
        <div style={{ fontSize: 11, color: '#93c5fd' }} data-testid="b4-storage-note">
          {storageNote}
        </div>
      )}

      {/* #38 Auto-Sorted Offline Folders + #41 Clip Trimmer Toggle */}
      <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', alignItems: 'center' }}>
        <span style={{ fontSize: 11, color: '#94a3b8', display: 'inline-flex', alignItems: 'center', gap: 4 }}>
          <FolderOpen size={12} /> Folders:
        </span>
        <button
          type="button"
          style={pillBtn(activeFolder === 'ALL')}
          onClick={() => onSelectFolder('ALL')}
        >
          All ({offlineRecords.length})
        </button>
        {OFFLINE_FOLDERS.map((folder) => (
          <button
            key={folder}
            type="button"
            style={pillBtn(activeFolder === folder)}
            data-testid={`b4-folder-${folder.toLowerCase()}`}
            onClick={() => onSelectFolder(folder)}
          >
            {folder} ({folderCounts[folder]})
          </button>
        ))}
        {offlineRecords.length > 0 && (
          <button
            type="button"
            style={pillBtn(trimOpen)}
            data-testid="b4-trim-toggle-btn"
            onClick={() => setTrimOpen(!trimOpen)}
          >
            <Scissors size={12} /> Clip Trimmer
          </button>
        )}
      </div>

      {/* #41 Local Video / MP3 Clip Trimmer */}
      {trimOpen && offlineRecords.length > 0 && (
        <div
          data-testid="b4-trim-panel"
          style={{
            background: '#0b0e17',
            border: '1px solid #1e2436',
            borderRadius: 10,
            padding: 10,
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <select
            value={trimId || offlineRecords[0]?.id || ''}
            onChange={(e) => setTrimId(e.target.value)}
            style={{
              background: '#111521',
              border: '1px solid #27304a',
              borderRadius: 8,
              color: '#f1f5f9',
              padding: '7px 8px',
              fontSize: 12,
            }}
          >
            {offlineRecords.map((r) => (
              <option key={r.id} value={r.id}>
                {r.mimeType.startsWith('audio/') ? '[Audio]' : '[Video]'} {r.title}
              </option>
            ))}
          </select>
          <div style={{ display: 'flex', gap: 8, alignItems: 'center', flexWrap: 'wrap' }}>
            <label style={{ fontSize: 11.5, color: '#94a3b8' }}>
              Start (s):{' '}
              <input
                type="number"
                min={0}
                value={trimStart}
                onChange={(e) => setTrimStart(e.target.value)}
                style={{
                  width: 68,
                  background: '#111521',
                  border: '1px solid #27304a',
                  borderRadius: 6,
                  color: '#f1f5f9',
                  padding: '4px 6px',
                }}
              />
            </label>
            <label style={{ fontSize: 11.5, color: '#94a3b8' }}>
              End (s):{' '}
              <input
                type="number"
                min={1}
                value={trimEnd}
                onChange={(e) => setTrimEnd(e.target.value)}
                style={{
                  width: 68,
                  background: '#111521',
                  border: '1px solid #27304a',
                  borderRadius: 6,
                  color: '#f1f5f9',
                  padding: '4px 6px',
                }}
              />
            </label>
            <button
              type="button"
              disabled={trimBusy}
              onClick={() => void handleTrim()}
              data-testid="b4-trim-run-btn"
              style={{ ...pillBtn(true), opacity: trimBusy ? 0.6 : 1 }}
            >
              <Scissors size={12} /> {trimBusy ? 'Trimming…' : 'Trim & Save'}
            </button>
          </div>
          {trimFeedback && (
            <div style={{ fontSize: 11.5, color: '#93c5fd' }} data-testid="b4-trim-feedback">
              {trimFeedback}
            </div>
          )}
        </div>
      )}
    </div>
  );
};
