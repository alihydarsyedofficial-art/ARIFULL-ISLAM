import React, { useEffect, useRef, useState } from 'react';
import {
  ArrowLeft,
  Compass,
  Download,
  EyeOff,
  Filter,
  Globe,
  ListVideo,
  Lock,
  Moon,
  Music,
  Palette,
  Play,
  Plus,
  RotateCcw,
  Shield,
  Shuffle,
  Sliders,
  Star,
  Trash2,
  Unlock,
  X,
} from 'lucide-react';
import type {
  AiConfig,
  AppLanguage,
  AppUpdateState,
  DownloadQuality,
  DrawerTab,
  DubVoiceGender,
  DurationFilter,
  EqPreset,
  FaceBlurMode,
  MediaItem,
  PlaylistModel,
  SafetySettings,
  SearchSortOption,
  ThemeMode,
} from '../types';
import { resolveActiveLogoSrc, type FirebaseAdminConfig } from '../utils/firebaseAdmin';
import { CountryRegionSelector } from './CountryRegionSelector';
import {
  faceBlurFromGenderToggles,
  isMenBlurEnabled,
  isWomenBlurEnabled,
} from '../utils/faceBlurEngine';
import {
  ZONES,
  hashPin,
  resolveZoneById,
} from '../utils/zones';
import {
  APP_LANGUAGES,
  t,
} from '../utils/i18n';
import { ToggleSwitch } from './ToggleSwitch';

const DURATION_OPTIONS: ReadonlyArray<readonly [DurationFilter, string]> = [
  ['ALL', 'Any'],
  ['SHORT', 'Short (<5m)'],
  ['MEDIUM', 'Medium (5-20m)'],
  ['LONG', 'Long (>20m)'],
];

const SORT_OPTIONS: ReadonlyArray<readonly [SearchSortOption, string]> = [
  ['MOST_RELEVANT', 'Most Relevant'],
  ['LATEST_UPLOADS', 'Latest Uploads'],
  ['MOST_VIEWED', 'Most Viewed'],
];

interface SlideDrawerProps {
  open: boolean;
  activeZoneId: string;
  customTopicLock: string;
  safety: SafetySettings;
  language: AppLanguage;
  playlists: PlaylistModel[];
  aiConfig?: AiConfig;
  adminConfig: FirebaseAdminConfig;
  apiBase?: string;
  durationFilter?: DurationFilter;
  searchSort?: SearchSortOption;
  activeFilterCount?: number;
  onSelectDuration?: (val: DurationFilter) => void;
  onSelectSort?: (val: SearchSortOption) => void;
  onResetFilters?: () => void;
  onClose: () => void;
  onSelectZone: (zoneId: string) => void;
  onChangeTopicLock: (val: string) => void;
  onUpdateSafety: (updater: (prev: SafetySettings) => SafetySettings) => void;
  onChangeLanguage: (lang: AppLanguage) => void;
  onCreatePlaylist: (name: string) => void;
  onRenamePlaylist: (id: string, name: string) => void;
  onDeletePlaylist: (id: string) => void;
  onPlayPlaylist: (pl: PlaylistModel, startIndex: number, shuffle: boolean) => void;
  onRemovePlaylistItem: (playlistId: string, itemId: string) => void;
  onUpdateAiConfig?: (cfg: AiConfig) => void;
  onPlayMedia?: (item: MediaItem) => void;
  onDownloadMedia?: (item: MediaItem, format: 'mp4' | 'mp3') => void;
  onTogglePriorityChannel: (channel: string) => void;
  appUpdate: AppUpdateState;
  onCheckForUpdates?: () => void;
  onDownloadUpdateUrl?: (url: string) => void;
  onOpenUpdateDetails?: () => void;
  onOpenHiddenController: () => void;
  sleepTimerRemainingSec?: number | null;
  sleepTimerEndOfVideo?: boolean;
  onSetSleepTimerMinutes?: (minutes: number) => void;
  onSetSleepTimerEndOfVideo?: (enabled: boolean) => void;
  onExtendSleepTimer?: (extraMinutes?: number) => void;
}

export const SlideDrawer: React.FC<SlideDrawerProps> = ({
  open,
  activeZoneId,
  customTopicLock,
  safety,
  language,
  playlists,
  adminConfig,
  durationFilter = 'ALL',
  searchSort = 'MOST_RELEVANT',
  activeFilterCount,
  onSelectDuration,
  onSelectSort,
  onResetFilters,
  onClose,
  onSelectZone,
  onChangeTopicLock,
  onUpdateSafety,
  onChangeLanguage,
  onCreatePlaylist,
  onRenamePlaylist,
  onDeletePlaylist,
  onPlayPlaylist,
  onRemovePlaylistItem,
  onTogglePriorityChannel,
  appUpdate,
  onOpenHiddenController,
  sleepTimerRemainingSec = null,
  sleepTimerEndOfVideo = false,
  onSetSleepTimerMinutes,
  onSetSleepTimerEndOfVideo,
  onExtendSleepTimer,
}) => {
  const [tab, setTab] = useState<DrawerTab>('ZONES');
  const [pinDraft, setPinDraft] = useState('');
  const [pinMsg, setPinMsg] = useState('');
  const [newPlName, setNewPlName] = useState('');
  const [selectedPlId, setSelectedPlId] = useState<string | null>(null);
  const [renamingPlId, setRenamingPlId] = useState<string | null>(null);
  const [renamePlDraft, setRenamePlDraft] = useState('');
  const secretTapCountRef = useRef(0);
  const lastSecretTapRef = useRef(0);

  const handleHiddenBuildTap = () => {
    const now = Date.now();
    if (now - lastSecretTapRef.current > 2400) {
      secretTapCountRef.current = 0;
    }
    lastSecretTapRef.current = now;
    secretTapCountRef.current += 1;
    if (secretTapCountRef.current >= 5) {
      secretTapCountRef.current = 0;
      onClose();
      onOpenHiddenController();
    }
  };

  const f = adminConfig.features;

  useEffect(() => {
    if (
      (tab === 'ZONES' && !f.zones) ||
      (tab === 'PLAYLISTS' && !f.playlists)
    ) {
      setTab('SAFETY');
    }
  }, [tab, f.zones, f.playlists]);

  if (!open) return null;

  const selectedPlaylist = playlists.find((p) => p.id === selectedPlId) || null;

  const handlePinSubmit = async () => {
    if (!/^\d{4}$/.test(pinDraft)) {
      setPinMsg('Enter a 4-digit numeric PIN.');
      return;
    }
    const hashed = await hashPin(pinDraft);
    if (!safety.pinHash) {
      onUpdateSafety((s) => ({ ...s, pinHash: hashed, isLocked: true }));
      setPinMsg('Parental PIN set and locked.');
    } else if (safety.isLocked) {
      if (hashed === safety.pinHash) {
        onUpdateSafety((s) => ({ ...s, isLocked: false }));
        setPinMsg('Safety controls unlocked.');
      } else {
        setPinMsg('Incorrect PIN.');
      }
    } else {
      onUpdateSafety((s) => ({ ...s, pinHash: hashed, isLocked: true }));
      setPinMsg('PIN updated and locked.');
    }
    setPinDraft('');
  };

  const activeLogoSrc = resolveActiveLogoSrc(adminConfig);
  const computedActiveFilterCount =
    typeof activeFilterCount === 'number'
      ? activeFilterCount
      : (durationFilter !== 'ALL' ? 1 : 0) +
        (searchSort !== 'MOST_RELEVANT' ? 1 : 0) +
        (safety.countryFilter && safety.countryFilter !== 'ALL' ? 1 : 0) +
        (safety.verifiedOnly ? 1 : 0);
  const currentZoneLabel = resolveZoneById(activeZoneId).label;

  return (
    <div className="drawer-backdrop" onClick={onClose}>
      <aside className="drawer-sheet control-panel-fullscreen" onClick={(e) => e.stopPropagation()}>
        <div className="control-panel-inner">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 10, minWidth: 0 }}>
              <button
                type="button"
                className="icon-btn"
                onClick={onClose}
                aria-label="Back"
                title="Back"
              >
                <ArrowLeft size={16} />
              </button>
              {activeLogoSrc && (
                <img
                  src={activeLogoSrc}
                  alt={`${adminConfig.appDisplayName} logo`}
                  className="brand-logo-img"
                  style={{ width: 36, height: 36 }}
                />
              )}
              <div style={{ minWidth: 0 }}>
                <div className="brand-pill" style={{ fontSize: 16 }}>{adminConfig.appDisplayName}</div>
                <div className="card-meta" style={{ color: 'var(--secondary)' }}>{adminConfig.promoTeamName} • Control Panel</div>
              </div>
            </div>
            <button type="button" className="icon-btn" onClick={onClose} aria-label="Close menu">
              <X size={16} />
            </button>
          </div>

          <div className="control-panel-summary-strip" aria-label="Control Panel active summary">
            <span className="control-panel-status-pill active">{currentZoneLabel}</span>
            <span
              className={`control-panel-status-pill ${safety.countryFilter && safety.countryFilter !== 'ALL' ? 'active' : ''}`}
            >
              {safety.countryFilter === 'BD'
                ? '🇧🇩 Bangladesh'
                : safety.countryFilter === 'IN'
                  ? '🇮🇳 India'
                  : '🌐 Global'}
            </span>
            {computedActiveFilterCount > 0 && (
              <span className="control-panel-status-pill active">
                {computedActiveFilterCount} Filter(s) Active
              </span>
            )}
            {safety.islamicMode && <span className="control-panel-status-pill active">Islamic Safe</span>}
            {safety.kidsZone && <span className="control-panel-status-pill active">Kids Safe</span>}
            <span className="control-panel-status-pill">{safety.themeMode}</span>
          </div>

          <div className="control-panel-tabs" role="tablist" aria-label="Control Panel sections">
            {f.zones && (
              <button
                type="button"
                role="tab"
                aria-selected={tab === 'ZONES'}
                className={`mini-btn control-panel-tab ${tab === 'ZONES' ? 'play' : ''}`}
                onClick={() => setTab('ZONES')}
              >
                <Compass size={14} /> Categories
              </button>
            )}
            {f.playlists && (
              <button
                type="button"
                role="tab"
                aria-selected={tab === 'PLAYLISTS'}
                className={`mini-btn control-panel-tab ${tab === 'PLAYLISTS' ? 'play' : ''}`}
                onClick={() => setTab('PLAYLISTS')}
              >
                <ListVideo size={14} /> Playlists
              </button>
            )}
            <button
              type="button"
              role="tab"
              aria-selected={tab === 'SAFETY'}
              className={`mini-btn control-panel-tab ${tab === 'SAFETY' ? 'play' : ''}`}
              onClick={() => setTab('SAFETY')}
            >
              <Shield size={14} /> {computedActiveFilterCount > 0 ? 'Filters & Safety' : 'Safety'}
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={tab === 'PLAYBACK'}
              className={`mini-btn control-panel-tab ${tab === 'PLAYBACK' ? 'play' : ''}`}
              onClick={() => setTab('PLAYBACK')}
            >
              <Sliders size={14} /> Playback
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={tab === 'DOWNLOADS'}
              className={`mini-btn control-panel-tab ${tab === 'DOWNLOADS' ? 'play' : ''}`}
              onClick={() => setTab('DOWNLOADS')}
            >
              <Download size={14} /> Downloads
            </button>
          </div>

        {tab === 'ZONES' && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            {safety.lockedCategoryId && (
              <div
                style={{
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  gap: 8,
                  padding: '8px 10px',
                  borderRadius: 10,
                  background: 'color-mix(in srgb, var(--secondary) 18%, var(--surface-2))',
                  border: '1px solid var(--secondary)',
                }}
              >
                <div style={{ minWidth: 0 }}>
                  <div style={{ fontSize: 12, fontWeight: 700, display: 'flex', alignItems: 'center', gap: 5 }}>
                    <Lock size={13} color="var(--secondary)" />
                    Locked: {(ZONES.find((z) => z.id === safety.lockedCategoryId)?.label) || safety.lockedCategoryId}
                  </div>
                  <div className="card-meta">Only this category&apos;s videos will show</div>
                </div>
                {!safety.isLocked && (
                  <button
                    className="mini-btn"
                    onClick={() => onUpdateSafety((s) => ({ ...s, lockedCategoryId: '' }))}
                  >
                    Unlock
                  </button>
                )}
              </div>
            )}
            <input
              className="field"
              placeholder="Custom Artist / Topic Lock (e.g. B Praak, Waz, Natok)"
              value={customTopicLock}
              onChange={(e) => onChangeTopicLock(e.target.value)}
            />
            <div className="control-panel-zones-grid">
              {ZONES.map((z) => {
                const isCatLocked = safety.lockedCategoryId === z.id;
                return (
                  <div
                    key={z.id}
                    className={`control-panel-zone-tile ${activeZoneId === z.id ? 'is-selected' : ''} ${isCatLocked ? 'is-locked' : ''}`}
                  >
                    <button
                      type="button"
                      className="control-panel-zone-btn"
                      onClick={() => {
                        onSelectZone(z.id);
                        onClose();
                      }}
                    >
                      {z.label}
                    </button>
                    {z.id !== 'explore' && (
                      <button
                        type="button"
                        className={`icon-btn ${isCatLocked ? 'active' : ''}`}
                        disabled={safety.isLocked}
                        title={isCatLocked ? `Unlock ${z.label}` : `Lock strictly to ${z.label}`}
                        aria-label={isCatLocked ? `Unlock ${z.label}` : `Lock strictly to ${z.label}`}
                        style={{
                          minWidth: 40,
                          minHeight: 40,
                          borderColor: isCatLocked ? 'var(--secondary)' : undefined,
                          color: isCatLocked ? 'var(--secondary)' : undefined,
                        }}
                        onClick={() => {
                          const nextLocked = isCatLocked ? '' : z.id;
                          onUpdateSafety((s) => ({ ...s, lockedCategoryId: nextLocked }));
                          if (nextLocked) {
                            onClose();
                          }
                        }}
                      >
                        {isCatLocked ? <Lock size={14} /> : <Unlock size={14} />}
                      </button>
                    )}
                  </div>
                );
              })}
            </div>
          </div>
        )}

        {tab === 'PLAYLISTS' && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
            {selectedPlaylist ? (
              <>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <button className="mini-btn" onClick={() => setSelectedPlId(null)}>← Back</button>
                  <strong style={{ fontSize: 14 }}>{selectedPlaylist.name}</strong>
                </div>
                <div style={{ display: 'flex', gap: 6 }}>
                  <button
                    className="mini-btn play"
                    disabled={!selectedPlaylist.items.length}
                    onClick={() => {
                      onPlayPlaylist(selectedPlaylist, 0, false);
                      onClose();
                    }}
                  >
                    <Play size={12} /> Play All
                  </button>
                  <button
                    className="mini-btn"
                    disabled={!selectedPlaylist.items.length}
                    onClick={() => {
                      onPlayPlaylist(selectedPlaylist, 0, true);
                      onClose();
                    }}
                  >
                    <Shuffle size={12} /> Shuffle
                  </button>
                </div>
                {!selectedPlaylist.items.length && (
                  <div className="card-meta">No videos yet. Tap +List on any video card to add.</div>
                )}
                {selectedPlaylist.items.map((item, idx) => (
                  <div
                    key={item.id}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: 8,
                      padding: 8,
                      borderRadius: 10,
                      background: 'var(--surface-2)',
                    }}
                  >
                    <div
                      style={{ flex: 1, minWidth: 0, cursor: 'pointer' }}
                      onClick={() => {
                        onPlayPlaylist(selectedPlaylist, idx, false);
                        onClose();
                      }}
                    >
                      <div style={{ fontSize: 12, fontWeight: 600, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                        {item.title}
                      </div>
                      <div className="card-meta">{item.channel}</div>
                    </div>
                    <button
                      className="mini-btn"
                      onClick={() => onRemovePlaylistItem(selectedPlaylist.id, item.id)}
                    >
                      <Trash2 size={12} />
                    </button>
                  </div>
                ))}
              </>
            ) : (
              <>
                <div style={{ display: 'flex', gap: 6 }}>
                  <input
                    className="field"
                    placeholder="New playlist name…"
                    value={newPlName}
                    onChange={(e) => setNewPlName(e.target.value)}
                  />
                  <button
                    className="icon-btn primary"
                    onClick={() => {
                      if (!newPlName.trim()) return;
                      onCreatePlaylist(newPlName.trim());
                      setNewPlName('');
                    }}
                  >
                    <Plus size={15} />
                  </button>
                </div>
                <div className="control-panel-playlists-grid">
                {playlists.map((pl) => (
                  <div
                    key={pl.id}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: 6,
                      padding: 10,
                      borderRadius: 10,
                      background: 'var(--surface-2)',
                    }}
                  >
                    {renamingPlId === pl.id ? (
                      <>
                        <input
                          className="field"
                          style={{ flex: 1, minWidth: 0 }}
                          value={renamePlDraft}
                          autoFocus
                          onChange={(e) => setRenamePlDraft(e.target.value)}
                          onKeyDown={(e) => {
                            if (e.key === 'Enter' && renamePlDraft.trim()) {
                              onRenamePlaylist(pl.id, renamePlDraft.trim());
                              setRenamingPlId(null);
                              setRenamePlDraft('');
                            } else if (e.key === 'Escape') {
                              setRenamingPlId(null);
                              setRenamePlDraft('');
                            }
                          }}
                        />
                        <button
                          className="mini-btn play"
                          onClick={() => {
                            if (renamePlDraft.trim()) onRenamePlaylist(pl.id, renamePlDraft.trim());
                            setRenamingPlId(null);
                            setRenamePlDraft('');
                          }}
                        >
                          Save
                        </button>
                        <button
                          className="mini-btn"
                          onClick={() => {
                            setRenamingPlId(null);
                            setRenamePlDraft('');
                          }}
                        >
                          Cancel
                        </button>
                      </>
                    ) : (
                      <>
                        <div style={{ flex: 1, cursor: 'pointer' }} onClick={() => setSelectedPlId(pl.id)}>
                          <div style={{ fontSize: 13, fontWeight: 600 }}>{pl.name}</div>
                          <div className="card-meta">{pl.items.length} item(s)</div>
                        </div>
                        <button
                          className="mini-btn"
                          onClick={() => {
                            setRenamingPlId(pl.id);
                            setRenamePlDraft(pl.name);
                          }}
                        >
                          Rename
                        </button>
                        <button className="mini-btn" onClick={() => onDeletePlaylist(pl.id)}>
                          <Trash2 size={12} />
                        </button>
                      </>
                    )}
                  </div>
                ))}
                </div>
              </>
            )}
          </div>
        )}

        {tab === 'SAFETY' && (
          <div className="control-panel-bento-grid" style={{ fontSize: 13 }}>
            <section className="control-panel-section-card">
              <div className="control-panel-section-header">
                <div className="control-panel-section-title">
                  <Filter size={15} style={{ color: 'var(--primary)' }} />
                  <span>Feed &amp; Search Filters</span>
                </div>
                {computedActiveFilterCount > 0 && onResetFilters && (
                  <button
                    type="button"
                    className="mini-btn"
                    onClick={onResetFilters}
                    title="Reset search filters"
                  >
                    <RotateCcw size={12} /> Reset ({computedActiveFilterCount})
                  </button>
                )}
              </div>
              <CountryRegionSelector
                value={safety.countryFilter || 'BD'}
                language={language}
                variant="settings"
                onChange={(country) => onUpdateSafety((s) => ({ ...s, countryFilter: country }))}
              />
              <div>
                <div className="card-meta" style={{ marginBottom: 4 }}>{t(language, 'languageLabel')}</div>
                <div className="chip-row">
                  {APP_LANGUAGES.map((opt) => (
                    <button
                      key={opt.code}
                      type="button"
                      className={`chip ${language === opt.code ? 'selected' : ''}`}
                      onClick={() => onChangeLanguage(opt.code)}
                    >
                      {opt.nativeLabel}
                    </button>
                  ))}
                </div>
              </div>
              {onSelectDuration && (
                <div>
                  <div className="card-meta" style={{ marginBottom: 4 }}>Duration</div>
                  <div className="chip-row">
                    {DURATION_OPTIONS.map(([val, label]) => (
                      <button
                        key={val}
                        type="button"
                        className={`chip ${durationFilter === val ? 'selected' : ''}`}
                        onClick={() => onSelectDuration(val)}
                      >
                        {label}
                      </button>
                    ))}
                  </div>
                </div>
              )}
              {onSelectSort && (
                <div>
                  <div className="card-meta" style={{ marginBottom: 4 }}>Sort By</div>
                  <div className="chip-row">
                    {SORT_OPTIONS.map(([val, label]) => (
                      <button
                        key={val}
                        type="button"
                        className={`chip ${searchSort === val ? 'secondary-selected' : ''}`}
                        onClick={() => onSelectSort(val)}
                      >
                        {label}
                      </button>
                    ))}
                  </div>
                </div>
              )}
              <ToggleSwitch
                label={t(language, 'verifiedOnly')}
                description={t(language, 'verifiedOnlyHint')}
                checked={safety.verifiedOnly}
                onChange={(checked) => onUpdateSafety((s) => ({ ...s, verifiedOnly: checked }))}
              />
            </section>

            <section className="control-panel-section-card">
              <div className="control-panel-section-header">
                <div className="control-panel-section-title">
                  <Shield size={15} style={{ color: 'var(--primary)' }} />
                  <span>Safety Shields &amp; Content Lock</span>
                </div>
              </div>
              <ToggleSwitch
                label={t(language, 'safe18Plus')}
                checked={safety.safe18Plus}
                disabled={safety.isLocked}
                onChange={(checked) => onUpdateSafety((s) => ({ ...s, safe18Plus: checked }))}
              />
              <ToggleSwitch
                label={t(language, 'kidsZone')}
                checked={safety.kidsZone}
                disabled={safety.isLocked}
                onChange={(checked) => onUpdateSafety((s) => ({ ...s, kidsZone: checked }))}
              />
              <ToggleSwitch
                label={t(language, 'islamicMode')}
                description={safety.islamicMode ? 'Educational & Islamic whitelist ON' : 'Filter music & non-educational feeds'}
                checked={safety.islamicMode}
                disabled={safety.isLocked}
                onChange={(checked) => onUpdateSafety((s) => ({ ...s, islamicMode: checked }))}
              />
              <ToggleSwitch
                label={t(language, 'blockShorts')}
                checked={safety.blockShorts}
                onChange={(checked) => onUpdateSafety((s) => ({ ...s, blockShorts: checked }))}
              />
            </section>

            <section className="control-panel-section-card">
              <div className="control-panel-section-header">
                <div className="control-panel-section-title">
                  {safety.isLocked ? <Lock size={15} style={{ color: 'var(--secondary)' }} /> : <Unlock size={15} style={{ color: 'var(--primary)' }} />}
                  <span>Parental 4-Digit PIN</span>
                </div>
                <span className="card-meta">{safety.isLocked ? 'Locked' : safety.pinHash ? 'Unlocked' : 'Not Set'}</span>
              </div>
              <div style={{ display: 'flex', gap: 6 }}>
                <input
                  className="field"
                  type="password"
                  maxLength={4}
                  placeholder={safety.isLocked ? 'Enter PIN to unlock' : 'Set / Change 4-digit PIN'}
                  value={pinDraft}
                  onChange={(e) => setPinDraft(e.target.value.replace(/\D/g, '').slice(0, 4))}
                />
                <button className="icon-btn primary" onClick={handlePinSubmit}>
                  {safety.isLocked ? <Unlock size={14} /> : <Lock size={14} />}
                </button>
              </div>
              {pinMsg && <div className="card-meta">{pinMsg}</div>}
            </section>

            <section className="control-panel-section-card">
              <div className="control-panel-section-header">
                <div className="control-panel-section-title">
                  <EyeOff size={15} style={{ color: 'var(--secondary)' }} />
                  <span>Auto-Detect Face Blur (BlazeFace)</span>
                </div>
              </div>
              <ToggleSwitch
                label="Women Face Blur (Auto-Detect)"
                checked={isWomenBlurEnabled(safety.faceBlurMode)}
                onChange={(checked) =>
                  onUpdateSafety((s) => ({
                    ...s,
                    faceBlurMode: faceBlurFromGenderToggles(
                      checked,
                      s.faceBlurMode === 'FULL_BLUR' ? false : isMenBlurEnabled(s.faceBlurMode),
                    ),
                  }))
                }
              />
              <ToggleSwitch
                label="Men Face Blur (Auto-Detect)"
                checked={isMenBlurEnabled(safety.faceBlurMode)}
                onChange={(checked) =>
                  onUpdateSafety((s) => ({
                    ...s,
                    faceBlurMode: faceBlurFromGenderToggles(
                      s.faceBlurMode === 'FULL_BLUR' ? false : isWomenBlurEnabled(s.faceBlurMode),
                      checked,
                    ),
                  }))
                }
              />
              <div className="chip-row">
                {(
                  [
                    ['OFF', 'Blur Off'],
                    ['WOMEN_FACES', 'Women Blur'],
                    ['MEN_FACES', 'Men Blur'],
                    ['ALL_FACES', 'All Faces'],
                    ['FULL_BLUR', 'Full Blur'],
                  ] as [FaceBlurMode, string][]
                ).map(([mode, label]) => (
                  <button
                    key={mode}
                    className={`chip ${safety.faceBlurMode === mode ? 'secondary-selected' : ''}`}
                    onClick={() => onUpdateSafety((s) => ({ ...s, faceBlurMode: mode }))}
                  >
                    {label}
                  </button>
                ))}
              </div>
            </section>
          </div>
        )}

        {tab === 'PLAYBACK' && (
          <div className="control-panel-bento-grid" style={{ fontSize: 13 }}>
            <section className="control-panel-section-card">
              <div className="control-panel-section-header">
                <div className="control-panel-section-title">
                  <Sliders size={15} style={{ color: 'var(--primary)' }} />
                  <span>Video Quality &amp; Playback</span>
                </div>
              </div>
              <ToggleSwitch
                label={t(language, 'hdClarity')}
                checked={safety.hdClarity}
                onChange={(checked) => onUpdateSafety((s) => ({ ...s, hdClarity: checked }))}
              />
              <ToggleSwitch
                label={t(language, 'autoSponsorSkip')}
                checked={safety.autoSponsorSkip}
                onChange={(checked) => onUpdateSafety((s) => ({ ...s, autoSponsorSkip: checked }))}
              />
              <ToggleSwitch
                label={t(language, 'autoQueue')}
                checked={safety.autoQueue}
                onChange={(checked) => onUpdateSafety((s) => ({ ...s, autoQueue: checked }))}
              />
              <ToggleSwitch
                label={t(language, 'bilingualCaptions')}
                checked={safety.bilingualCaptions}
                onChange={(checked) => onUpdateSafety((s) => ({ ...s, bilingualCaptions: checked }))}
              />
              <ToggleSwitch
                label={t(language, 'sleepGuard')}
                checked={safety.sleepGuard}
                onChange={(checked) => onUpdateSafety((s) => ({ ...s, sleepGuard: checked }))}
              />
              <div>
                <div className="card-meta" style={{ marginBottom: 4 }}>{t(language, 'dubVoiceLabel')}</div>
                <div className="chip-row">
                  {(
                    [
                      ['auto', t(language, 'dubVoiceAuto')],
                      ['male', t(language, 'dubVoiceMale')],
                      ['female', t(language, 'dubVoiceFemale')],
                    ] as [DubVoiceGender, string][]
                  ).map(([g, label]) => (
                    <button
                      key={g}
                      type="button"
                      className={`chip ${safety.dubVoiceGender === g ? 'selected' : ''}`}
                      onClick={() => onUpdateSafety((s) => ({ ...s, dubVoiceGender: g }))}
                    >
                      {label}
                    </button>
                  ))}
                </div>
              </div>
            </section>

            <section className="control-panel-section-card">
              <div className="control-panel-section-header">
                <div className="control-panel-section-title">
                  <Moon size={15} style={{ color: 'var(--secondary)' }} />
                  <span>{t(language, 'sleepTimerTitle')}</span>
                </div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                  {sleepTimerEndOfVideo ? (
                    <span className="card-meta" style={{ color: 'var(--secondary)', fontWeight: 700 }}>
                      {t(language, 'sleepTimerEndOfVideo')}
                    </span>
                  ) : sleepTimerRemainingSec !== null ? (
                    <>
                      <span className="card-meta" style={{ color: 'var(--secondary)', fontWeight: 700 }}>
                        {Math.floor(sleepTimerRemainingSec / 60)}:
                        {String(sleepTimerRemainingSec % 60).padStart(2, '0')}
                      </span>
                      {onExtendSleepTimer && (
                        <button
                          type="button"
                          className="mini-btn play"
                          onClick={() => onExtendSleepTimer(5)}
                        >
                          {t(language, 'sleepTimerExtend5m')}
                        </button>
                      )}
                    </>
                  ) : null}
                </div>
              </div>
              {onSetSleepTimerMinutes && (
                <div className="sleep-timer-panel" data-testid="drawer-sleep-timer-panel">
                  <div className="sleep-timer-chips">
                    <button
                      type="button"
                      className={`mini-btn ${sleepTimerRemainingSec === null && !sleepTimerEndOfVideo ? 'play' : ''}`}
                      onClick={() => onSetSleepTimerMinutes(0)}
                    >
                      {t(language, 'sleepTimerOff')}
                    </button>
                    {[15, 30, 45, 60].map((mins) => {
                      const active =
                        !sleepTimerEndOfVideo &&
                        sleepTimerRemainingSec !== null &&
                        (mins === 15
                          ? sleepTimerRemainingSec <= 900
                          : mins === 30
                            ? sleepTimerRemainingSec > 900 && sleepTimerRemainingSec <= 1800
                            : mins === 45
                              ? sleepTimerRemainingSec > 1800 && sleepTimerRemainingSec <= 2700
                              : sleepTimerRemainingSec > 2700);
                      return (
                        <button
                          key={mins}
                          type="button"
                          className={`mini-btn ${active ? 'play' : ''}`}
                          onClick={() => onSetSleepTimerMinutes(mins)}
                        >
                          {mins}m
                        </button>
                      );
                    })}
                    {onSetSleepTimerEndOfVideo && (
                      <button
                        type="button"
                        className={`mini-btn ${sleepTimerEndOfVideo ? 'play' : ''}`}
                        onClick={() => onSetSleepTimerEndOfVideo(!sleepTimerEndOfVideo)}
                      >
                        {t(language, 'sleepTimerEndOfVideo')}
                      </button>
                    )}
                  </div>
                </div>
              )}
              <div style={{ marginTop: 4 }}>
                <div className="control-panel-section-title" style={{ marginBottom: 6 }}>
                  <Palette size={15} style={{ color: 'var(--primary)' }} />
                  <span>Theme &amp; Visual Comfort</span>
                </div>
                <div className="chip-row">
                  {(['OLED', 'AMOLED', 'Cinema'] as ThemeMode[]).map((theme) => (
                    <button
                      key={theme}
                      className={`chip ${safety.themeMode === theme ? 'selected' : ''}`}
                      onClick={() => onUpdateSafety((s) => ({ ...s, themeMode: theme }))}
                    >
                      {theme}
                    </button>
                  ))}
                </div>
              </div>
              <div className="slider-control-container">
                <span className="card-meta slider-control-label" title="Eye Protection Warmth">
                  Eye Warmth
                </span>
                <div className="slider-track-wrap">
                  <input
                    type="range"
                    aria-label="Eye Protection Warmth"
                    min={0}
                    max={0.45}
                    step={0.05}
                    value={safety.eyeWarmth}
                    onChange={(e) => onUpdateSafety((s) => ({ ...s, eyeWarmth: Number(e.target.value) }))}
                  />
                </div>
                <span className="slider-value-pill">{Math.round(safety.eyeWarmth * 100)}%</span>
              </div>
            </section>

            <section className="control-panel-section-card" style={{ gridColumn: '1 / -1' }}>
              <div className="control-panel-section-header">
                <div className="control-panel-section-title">
                  <Music size={15} style={{ color: 'var(--secondary)' }} />
                  <span>Audio DSP &amp; Boost</span>
                </div>
              </div>
              <div>
                <div className="card-meta" style={{ marginBottom: 4 }}>Audio DSP EQ Preset</div>
                <div className="chip-row">
                  {(['FLAT', 'CINEMA', 'VOCAL', 'BASS', 'NIGHT'] as EqPreset[]).map((eq) => (
                    <button
                      key={eq}
                      className={`chip ${safety.eqPreset === eq ? 'secondary-selected' : ''}`}
                      onClick={() => onUpdateSafety((s) => ({ ...s, eqPreset: eq }))}
                    >
                      {eq}
                    </button>
                  ))}
                </div>
              </div>
              <ToggleSwitch
                label={`${t(language, 'noiseFilter')} (300Hz–3.4kHz Gate)`}
                checked={safety.noiseFilter}
                onChange={(checked) => onUpdateSafety((s) => ({ ...s, noiseFilter: checked }))}
              />
              <div className="slider-control-container">
                <span className="card-meta slider-control-label" title="Audio Boost">
                  Audio Boost
                </span>
                <div className="slider-track-wrap">
                  <input
                    type="range"
                    aria-label="Audio Boost"
                    min={0.7}
                    max={2.0}
                    step={0.1}
                    value={safety.audioBoost}
                    onChange={(e) => onUpdateSafety((s) => ({ ...s, audioBoost: Number(e.target.value) }))}
                  />
                </div>
                <span className="slider-value-pill">{Math.round(safety.audioBoost * 100)}%</span>
              </div>
            </section>
          </div>
        )}

        {tab === 'DOWNLOADS' && (
          <div className="control-panel-bento-grid" style={{ fontSize: 13 }}>
            <section className="control-panel-section-card">
              <div className="control-panel-section-header">
                <div className="control-panel-section-title">
                  <Download size={15} style={{ color: 'var(--primary)' }} />
                  <span>Download Quality &amp; Gallery</span>
                </div>
              </div>
              <div>
                <div className="card-meta" style={{ marginBottom: 4 }}>Download Quality (MP4)</div>
                <div className="chip-row">
                  {(
                    [
                      ['AUTO', 'Best HD'],
                      ['HD_720', '720p HD'],
                      ['SD_360', '360p Fast'],
                    ] as [DownloadQuality, string][]
                  ).map(([q, label]) => (
                    <button
                      key={q}
                      className={`chip ${safety.downloadQuality === q ? 'selected' : ''}`}
                      onClick={() => onUpdateSafety((s) => ({ ...s, downloadQuality: q }))}
                    >
                      {label}
                    </button>
                  ))}
                </div>
              </div>
              <div>
                <div className="card-meta" style={{ marginBottom: 4 }}>Download Destination</div>
                <div className="chip-row">
                  <button
                    className={`chip ${safety.downloadDestination === 'OFFLINE_APP' ? 'selected' : ''}`}
                    onClick={() => onUpdateSafety((s) => ({ ...s, downloadDestination: 'OFFLINE_APP' }))}
                  >
                    Offline App
                  </button>
                  <button
                    className={`chip ${safety.downloadDestination === 'GALLERY_FILES' ? 'selected' : ''}`}
                    onClick={() => onUpdateSafety((s) => ({ ...s, downloadDestination: 'GALLERY_FILES' }))}
                  >
                    Offline + Save to Gallery / Files
                  </button>
                </div>
              </div>
              <div
                style={{
                  padding: 12,
                  borderRadius: 12,
                  background: 'var(--surface)',
                  border: '1px solid var(--border)',
                }}
              >
                <div style={{ fontSize: 13, fontWeight: 700, color: 'var(--primary)', marginBottom: 4 }}>
                  Unlisted YouTube Videos &amp; Direct Gallery Save
                </div>
                <div className="card-meta" style={{ lineHeight: 1.5 }}>
                  Paste any YouTube or Unlisted link in the search bar to play it in MP4 or MP3 mode or download directly to your device Gallery/Files.
                </div>
              </div>
            </section>

            <section className="control-panel-section-card">
              <div className="control-panel-section-header">
                <div className="control-panel-section-title">
                  <Star size={15} style={{ color: 'var(--secondary)' }} />
                  <span>Priority Feed Channels</span>
                </div>
              </div>
              {safety.priorityChannels.length === 0 ? (
                <div className="card-meta">Tap ★ on any video card to pin its channel to the top of Explore.</div>
              ) : (
                <div className="chip-row">
                  {safety.priorityChannels.map((ch) => (
                    <button
                      key={ch}
                      className="chip secondary-selected"
                      onClick={() => onTogglePriorityChannel(ch)}
                    >
                      ★ {ch} ✕
                    </button>
                  ))}
                </div>
              )}
            </section>
          </div>
        )}

        <div className="hidden-controller-trigger">
          <span onClick={handleHiddenBuildTap} role="presentation">
            v{appUpdate.currentVersion} • A4IF
          </span>
        </div>
        </div>
      </aside>
    </div>
  );
};
