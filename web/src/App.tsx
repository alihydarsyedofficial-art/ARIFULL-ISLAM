import React, { Suspense, lazy, startTransition, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { ErrorBoundary } from './components/ErrorBoundary';
import {
  Activity,
  ArrowLeft,
  Bell,
  BellRing,
  CheckCircle2,
  CheckSquare,
  Clock,
  Cloud,
  CloudUpload,
  Compass,
  Copy,
  Download,
  ExternalLink,
  Eye,
  EyeOff,
  Film,
  Flag,
  FolderOpen,
  HardDrive,
  Headphones,
  ImagePlus,
  Layers,
  ListMusic,
  Megaphone,
  Menu,
  MessageSquare,
  Mic,
  MicOff,
  Monitor,
  MoreVertical,
  Music,
  Palette,
  Pause,
  Play,
  Plus,
  RefreshCw,
  RotateCcw,
  Search,
  Share2,
  ShieldCheck,
  Shuffle,
  SkipForward,
  Sliders,
  Smartphone,
  Square,
  Star,
  Trash2,
  Upload,
  X,
  Zap,
} from 'lucide-react';
import { PlayerHost, ensureYouTubeIframeApi, safeDestroyYtPlayer } from './components/PlayerHost';
import { resolveWebAdaptiveNetworkProfile } from './shared/player/turboPlayer';
import { SlideDrawer } from './components/SlideDrawer';
import { Batch3FeedTools } from './components/Batch3FeedTools';
import { Batch4HomeTools } from './components/Batch4HomeTools';
import { Batch4StorageTools } from './components/Batch4StorageTools';
import {
  Batch9OfflineIntegrityBar,
  Batch9PinnedChannelsBar,
  Batch9QueueTools,
} from './components/Batch9LibraryTools';
import {
  type Batch9LibraryPrefs,
  loadBatch9Prefs,
  recordQueueTimestamps,
} from './utils/batch9LibraryStore';
import {
  Batch8DiscoveryTools,
  ChannelQuickPreviewModal,
} from './components/Batch8DiscoveryTools';
import {
  type Batch8DiscoveryPrefs,
  blendMultiRegionFeed,
  extractTopicTags,
  filterByDurationRange,
  filterByUploadDate,
  getChannelRecentVideos,
  loadBatch8Prefs,
  matchesSearchOperators,
  parseSearchOperators,
  pickSurpriseVideo,
  rankSmartSuggestions,
} from './utils/batch8DiscoveryStore';
import { Batch5PrivacyDrawerSection } from './components/Batch5PrivacyDrawerSection';
import { Batch5BreakOverlay } from './components/Batch5BreakOverlay';
import {
  type Batch5PrivacyPrefs,
  addTodayScreenTimeSec,
  loadBatch5Prefs,
  loadTodayScreenTimeSec,
  readDeepLinkVideoIdFromLocation,
} from './utils/batch5PrivacyStore';
import { Batch10SystemDrawerSection } from './components/Batch10SystemDrawerSection';
import { Batch10LockOverlay } from './components/Batch10LockOverlay';
import {
  type Batch10SystemPrefs,
  type FamilyProfileId,
  cleanTrackingUrl,
  getProfileDefaultSnapshot,
  hasPinConfigured,
  incrementFeatureUsage,
  isAnnouncementActiveAt,
  loadBatch10Prefs,
  loadProfileSnapshot,
  recordWorkerLatencySample,
  saveBatch10Prefs,
  saveProfileSnapshot,
} from './utils/batch10SystemStore';
import {
  type Batch7AudioPrefs,
  loadBatch7Prefs,
  loadPersistedQueue,
  savePersistedQueue,
  shuffleMediaList,
} from './utils/batch7AudioStore';
import {
  type Batch4Prefs,
  type OfflineFolder,
  classifyOfflineFolder,
  deduplicateFeedItems,
  filterByMoodPreset,
  loadBatch4Prefs,
} from './utils/batch4Store';
import {
  type Batch3FeedPrefs,
  type ContinueWatchingEntry,
  addSearchHistoryEntry,
  filterBySmartCategory,
  filterOutBlockedItems,
  groupSeriesEpisodes,
  loadBatch3FeedPrefs,
  loadContinueWatching,
  removeContinueWatching,
} from './utils/batch3StudioStore';
import { loadPersistedAiChat, loadUserAiMemory } from './utils/userAiMemory';
import { ToggleSwitch } from './components/ToggleSwitch';
import { CountryRegionSelector } from './components/CountryRegionSelector';
import { ActiveDownloadMiniBar, DownloadQueuePanel } from './components/DownloadQueuePanel';
import {
  WebDownloadControlSignal,
  createResumableRangeSession,
  fetchResumableHlsMedia,
  fetchResumableRangeMedia,
  resetResumableSession,
  type ResumableRangeSession,
} from './utils/downloadQueueEngine';

const AudienceSentimentSummary = lazy(() =>
  import('./components/AudienceSentimentSummary').then((m) => ({
    default: m.AudienceSentimentSummary,
  })),
);
const FullScreenAiBotModal = lazy(() =>
  import('./components/FullScreenAiBotModal').then((m) => ({
    default: m.FullScreenAiBotModal,
  })),
);
const AdminAccessPanel = lazy(() =>
  import('./components/AdminAccessPanel').then((m) => ({
    default: m.AdminAccessPanel,
  })),
);
const AdminBackupsPanel = lazy(() =>
  import('./components/AdminOpsPanel').then((m) => ({
    default: m.AdminBackupsPanel,
  })),
);
const AdminHealthPanel = lazy(() =>
  import('./components/AdminOpsPanel').then((m) => ({
    default: m.AdminHealthPanel,
  })),
);
const AdminPlatformsPanel = lazy(() =>
  import('./components/AdminOpsPanel').then((m) => ({
    default: m.AdminPlatformsPanel,
  })),
);
const AdminAiSupportPanel = lazy(() =>
  import('./components/AdminAiSupportPanel').then((m) => ({
    default: m.AdminAiSupportPanel,
  })),
);
const CommunityFakeReportModal = lazy(() =>
  import('./components/CommunityFakeReportModal').then((m) => ({
    default: m.CommunityFakeReportModal,
  })),
);
import {
  DEFAULT_MIRROR_PROBE_STATUS,
  buildStreamProxyUrl,
  extractMirrorHostFromUrl,
  loadCloudflareEdgeConfig,
  resolveEdgeApiBase,
  saveCloudflareEdgeConfig,
  webStreamHealthMonitor,
  type CloudflareEdgeConfig,
  type MirrorProbeStatus,
} from './utils/cloudflareEdge';
import {
  buildExcludeIdsParam,
  buildSeededInterestsParam,
  isGenuineVerticalShort,
  MAX_TAB_SEEN_IDS,
  extractRecentChannelKeys,
  generateOrganicFeedSeed,
  isShortFormItem as isShortFormWebItem,
  loadSessionSeedHistory,
  loadSessionSeenFeedIds,
  loadSessionZoneSeenHistory,
  orderBackfillByLeastRecentlySeen,
  partitionFeedBySeenHistory,
  saveSessionSeedHistory,
  saveSessionSeenFeedIds,
  saveSessionZoneSeenHistory,
  shuffleFeedOrganically,
  touchRollingSeenSet,
} from './utils/feedRandomizer';
import { FeedSentinelController } from './utils/feedSentinel';
import type {
  AiConfig,
  AppLanguage,
  AppUpdateState,
  AutoDubState,
  BackgroundPlaybackState,
  CommentSentimentAnalysis,
  CommunityFakeReasonCode,
  CountryFilter,
  DownloadDestination,
  DownloadQueueTask,
  DubVoiceGender,
  DubbingLangCode,
  DurationFilter,
  FaceBlurMode,
  MainTab,
  MediaItem,
  MovieVerificationResult,
  OfflineMediaRecord,
  PlaybackMode,
  PlaylistModel,
  SafetySettings,
  SearchSortOption,
  SponsorSegment,
  StreamCandidate,
  WatchHistoryEntry,
  DownloadQuality,
} from './types';
import {
  ACCENT_COLOR_PRESETS,
  DEFAULT_ADMIN_FEATURES,
  DEFAULT_FIREBASE_ADMIN_CONFIG,
  applyAdminBrandingToDocument,
  checkCurrentWebClientBan,
  completeGoogleRedirectSignIn,
  consumeAdminRedirectPending,
  exportAdminConfigJson,
  fetchAdminLoginAttempts,
  fetchBannedClients,
  fetchRemoteFirebaseAdminConfig,
  importAdminConfigJson,
  loadLocalAdminConfig,
  loadStoredMasterAdminSession,
  normalizePlatformControls,
  publishAdminConfigToFirebase,
  resizeLogoFileToDataUrl,
  resolveActiveLogoSrc,
  saveLocalAdminConfig,
  signInMasterAdminWithEmail,
  signInMasterAdminWithGoogle,
  signInMasterAdminWithGoogleRedirect,
  signOutMasterAdmin,
  subscribeAdminAuthState,
  verifyCurrentSessionWithFirebase,
  type AdminFeatureFlags,
  type AdminLoginAttemptRecord,
  type BannedClientRecord,
  type FirebaseAdminConfig,
  type LogoStyleId,
  type MasterAdminSession,
  type WebClientBanStatus,
} from './utils/firebaseAdmin';
import { ActivationGateModal } from './components/ActivationGateModal';
import {
  checkWebStartupAccess,
  getInitialWebActivationState,
  logoutWebActivationSession,
  observeWebActiveCodeStatus,
  observeWebClientBanLive,
  type ActivationAccessState,
} from './utils/webActivation';
import {
  DEFAULT_AI_CONFIG,
  DEFAULT_SAFETY,
  clearCompletedPersistedDownloads,
  clearWatchHistory,
  deleteOfflineMedia,
  deleteOfflineMediaBatch,
  deletePersistedDownloadTask,
  exportAllOfflineMediaAsZip,
  exportOfflineMediaItem,
  formatBytes,
  getAllOfflineMedia,
  getStorageEstimate,
  loadAiConfig,
  loadAppLanguage,
  loadPersistedDownloadQueue,
  loadPlaylists,
  loadSafetySettings,
  loadTopicLock,
  loadWatchHistory,
  recordWatchHistoryItem,
  saveAiConfig,
  saveAppLanguage,
  saveOfflineMedia,
  savePersistedDownloadTask,
  savePlaylists,
  saveSafetySettings,
  saveTopicLock,
  saveWatchHistory,
  type PersistedDownloadQueueRecord,
  type StorageEstimateInfo,
} from './utils/offlineDb';
import {
  buildOfflineMediaRecord,
  extensionForMime,
  inferMimeFromStreamUrl,
  isHlsStream,
  isMetadataCompatibleWithFormat,
  parseMp4FtypBrands,
  reorderAudioCandidatesM4aFirst,
  resolveFinalDownloadMetadata,
  selectDownloadCandidates,
  selectHlsVideoCandidates,
  sniffContainerFromBuffer,
} from './utils/downloadFormat';
import {
  detectTamperingSignatures,
  purgeSensitiveAppState,
  verifyIntegrityWithBackend,
  type TamperCheckResult,
} from './utils/tamperGuard';
import {
  CURRENT_APP_VERSION,
  CURRENT_VERSION_CODE,
  DEFAULT_APK_DOWNLOAD_URL,
  DEFAULT_EXE_DOWNLOAD_URL,
  DEFAULT_REQUEST_TIMEOUT_MS,
  DEFAULT_UPDATE_CHECK_INTERVAL_MS,
  checkAppVersion,
  checkBuildAvailability,
  compareSemver,
  detectPreferredInstallerPlatform,
  getDismissedUpdateVersion,
  getLastUpdateCheckTime,
  inferInstallerPlatform,
  isHiddenUpstreamHostUrl,
  probeAndDownloadInstaller,
  saveDismissedUpdateVersion,
  startPeriodicVersionCheck,
  type VersionCheckOutcome,
} from './utils/versionCheck';
import {
  ZONES,
  annotateWebItemAuthenticity,
  filterAndRankSearchResults,
  getCountryTrendingSuggestions,
  isLatestMovieOrNatok,
  matchesCrossCountryBleed,
  matchesZoneCategory,
  resolveZoneById,
  validateSafetySearchQuery,
} from './utils/zones';
import {
  filterItemsWithContentShield,
  type ShieldBlockCategory,
} from './utils/contentShield';
import {
  analyzeVideoCommentsSentiment,
  getChannelTrustReputation,
  loadAllCachedMovieVerifications,
  patchCachedMovieCommunityReport,
  verifyMovieWithAiWrapper,
} from './utils/movieVerifyApi';
import {
  getLocalReportedFakeVideoMap,
  type CommunityReportSubmissionResult,
} from './utils/cloudForensicRegistry';
import {
  detectNetworkProfile,
  maybeBackupPlayingVideoOnWifi,
  prewarmThumbnailsBackground,
} from './utils/turboDownloader';
import {
  getFaceBlurLabel,
  needsAutoFaceDetection,
} from './utils/faceBlurEngine';
import {
  APP_LANGUAGES,
  isRtlLanguage,
  t,
} from './utils/i18n';
import { detectCueSpeakerGender } from './utils/aiIntent';

const LATEST_MOVIES: MainTab = 'LATEST_MOVIES';
const LATEST_UPLOAD_CUTOFF_DAYS_DEFAULT = 90;
const DAY_MS = 24 * 60 * 60 * 1000;
const LATEST_MOVIES_SMART_REFRESH_COOLDOWN_MS = 3 * 60 * 1000; // 3-minute minimum freshness window

function fisherYatesShuffle<T>(items: readonly T[]): T[] {
  const arr = [...items];
  for (let i = arr.length - 1; i > 0; i -= 1) {
    const j = Math.floor(Math.random() * (i + 1));
    [arr[i], arr[j]] = [arr[j], arr[i]];
  }
  return arr;
}
const LATEST_MOVIES_SMART_REFRESH_TICK_MS = 60 * 1000; // check foreground freshness every 60s
const LATEST_MOVIES_LAST_FETCH_STORAGE_KEY = 'tricka4if_latest_movies_last_fetch_ms';

function readLastLatestMoviesFetchAt(): number {
  try {
    const raw = window.sessionStorage.getItem(LATEST_MOVIES_LAST_FETCH_STORAGE_KEY);
    const parsed = Number(raw);
    return Number.isFinite(parsed) && parsed > 0 ? parsed : 0;
  } catch {
    return 0;
  }
}

function writeLastLatestMoviesFetchAt(ts: number): void {
  try {
    window.sessionStorage.setItem(LATEST_MOVIES_LAST_FETCH_STORAGE_KEY, String(ts));
  } catch {
    // ignore storage quota
  }
}

function isMarkedLatestByTimestamp(item: MediaItem, maxAgeDays: number, nowMs: number): boolean {
  const ts = Number(item.uploadedTimestamp) || 0;
  if (ts > 0) {
    return nowMs - ts <= maxAgeDays * DAY_MS;
  }
  // When YouTube omits relative publish time on certain surfaces, fall back to recent-year/latest title cues
  return /\b(2026|2025|new|latest|just\s*released|today)\b|নতুন|লেটেস্ট/i.test(item.title || '');
}

const SILENT_UNLOCK_WAV =
  'data:audio/wav;base64,UklGRigAAABXQVZFZm10IBIAAAABAAEARKwAAIhYAQACABAAAABkYXRhAgAAAAEA';

const DEFAULT_DUB: AutoDubState = {
  lang: 'off',
  isLoading: false,
  isSyncedCaptions: false,
  cues: [],
  muteOriginal: true,
  showSubtitles: true,
  voiceEnabled: true,
  voiceGender: 'auto',
  voiceSpeed: 1,
  statusText: '',
  errorText: '',
};

const DEFAULT_BG_AUDIO: BackgroundPlaybackState = {
  isActive: false,
  isPlaying: false,
  isPreparing: false,
  playbackEngine: 'direct',
  title: '',
  channel: '',
  error: null,
  currentTimeSec: 0,
  durationSec: 0,
};

const ADMIN_FEATURE_LABELS: Array<{ key: keyof AdminFeatureFlags; label: string }> = [
  { key: 'search', label: 'YouTube Search Bar' },
  { key: 'zones', label: 'Zone Categories' },
  { key: 'mp4Mode', label: 'MP4 Video Playback Mode' },
  { key: 'mp3Mode', label: 'MP3 Audio-Only Mode' },
  { key: 'backgroundAudio', label: 'Background Audio Playback' },
  { key: 'downloads', label: 'MP4 / MP3 Downloads' },
  { key: 'aiAssistant', label: 'TRICK A4IF Assistant' },
  { key: 'autoDub', label: 'Auto Dub / Bilingual CC' },
  { key: 'faceBlur', label: 'Privacy Face Blur' },
  { key: 'playlists', label: 'Playlists' },
  { key: 'queue', label: 'Up Next Queue Tab' },
  { key: 'offlineLibrary', label: 'Offline Library Tab' },
];

interface ZoneChipBarProps {
  activeZoneId: string;
  isSearchActive: boolean;
  onSelectZone: (zoneId: string) => void;
}

const ZoneChipBar = React.memo(function ZoneChipBar({
  activeZoneId,
  isSearchActive,
  onSelectZone,
}: ZoneChipBarProps) {
  return (
    <div className="chip-row">
      {ZONES.map((z) => (
        <button
          key={z.id}
          className={`chip ${activeZoneId === z.id && !isSearchActive ? 'selected' : ''}`}
          onClick={() => onSelectZone(z.id)}
        >
          {z.label}
        </button>
      ))}
    </div>
  );
});

interface VideoGridFeatureFlags {
  mp4Mode: boolean;
  mp3Mode: boolean;
  downloads: boolean;
  playlists: boolean;
  queue: boolean;
}

const YT_AVATAR_COLORS = [
  '#E53935',
  '#1E88E5',
  '#43A047',
  '#8E24AA',
  '#FB8C00',
  '#00897B',
  '#D81B60',
  '#3949AB',
];

function getChannelAvatarColor(channel: string): string {
  const s = (channel || 'Y').trim().toLowerCase();
  let hash = 0;
  for (let i = 0; i < s.length; i++) {
    hash = (hash * 31 + s.charCodeAt(i)) | 0;
  }
  return YT_AVATAR_COLORS[Math.abs(hash) % YT_AVATAR_COLORS.length];
}

function getChannelInitial(channel: string): string {
  const match = (channel || '').trim().match(/[a-zA-Z0-9\u0980-\u09FF\u0900-\u097F]/);
  return match ? match[0].toUpperCase() : 'Y';
}

interface VideoCardProps {
  item: MediaItem;
  isPriority: boolean;
  isSubscribed?: boolean;
  isAvailableOffline: boolean;
  features: VideoGridFeatureFlags;
  isMenuOpen: boolean;
  onToggleMenu: (id: string | null) => void;
  onPlay: (item: MediaItem, preferredMode?: PlaybackMode) => void;
  onTogglePriority: (channel: string) => void;
  onToggleSubscribe?: (channel: string) => void;
  onDownload: (item: MediaItem, format: 'mp4' | 'mp3') => void;
  onAddToPlaylist: (item: MediaItem) => void;
  onAddToQueue: (item: MediaItem) => void;
  onAskAi?: (item: MediaItem) => void;
  onShare?: (item: MediaItem) => void;
  movieVerification?: MovieVerificationResult;
  isVerifyingMovie?: boolean;
  showQuickVerifyChip?: boolean;
  onVerifyMovie?: (item: MediaItem) => void;
  commentAnalysis?: CommentSentimentAnalysis;
  isAnalyzingComments?: boolean;
  showAnalyzeCommentsBtn?: boolean;
  onAnalyzeComments?: (item: MediaItem) => void;
  isReportedFake?: boolean;
  onReportFake?: (item: MediaItem) => void;
  isWatched?: boolean;
  dimWatched?: boolean;
  onOpenChannelPreview?: (channel: string) => void;
}

const VideoActionMenu = React.memo(function VideoActionMenu({
  item,
  isPriority,
  isSubscribed = false,
  features,
  onClose,
  onPlay,
  onTogglePriority,
  onToggleSubscribe,
  onDownload,
  onAddToPlaylist,
  onAddToQueue,
  onAskAi,
  onShare,
  onReportFake,
}: {
  item: MediaItem;
  isPriority: boolean;
  isSubscribed?: boolean;
  features: VideoGridFeatureFlags;
  onClose: () => void;
  onPlay: (item: MediaItem, preferredMode?: PlaybackMode) => void;
  onTogglePriority: (channel: string) => void;
  onToggleSubscribe?: (channel: string) => void;
  onDownload: (item: MediaItem, format: 'mp4' | 'mp3') => void;
  onAddToPlaylist: (item: MediaItem) => void;
  onAddToQueue: (item: MediaItem) => void;
  onAskAi?: (item: MediaItem) => void;
  onShare?: (item: MediaItem) => void;
  onReportFake?: (item: MediaItem) => void;
}) {
  return (
    <div
      className="yt-card-menu"
      role="menu"
      onClick={(e) => e.stopPropagation()}
    >
      {features.mp4Mode && (
        <button
          type="button"
          className="yt-menu-item"
          onClick={() => {
            onClose();
            onPlay(item, 'MP4');
          }}
        >
          <Play size={14} /> Play Video (MP4)
        </button>
      )}
      {features.mp3Mode && (
        <button
          type="button"
          className="yt-menu-item"
          onClick={() => {
            onClose();
            onPlay(item, 'MP3');
          }}
        >
          <Music size={14} /> Background Audio (MP3)
        </button>
      )}
      {features.downloads && (
        <>
          <button
            type="button"
            className="yt-menu-item"
            onClick={() => {
              onClose();
              onDownload(item, 'mp4');
            }}
          >
            <Download size={14} /> Download Video (MP4)
          </button>
          <button
            type="button"
            className="yt-menu-item"
            onClick={() => {
              onClose();
              onDownload(item, 'mp3');
            }}
          >
            <Download size={14} /> Download Audio (MP3)
          </button>
        </>
      )}
      {features.queue && (
        <button
          type="button"
          className="yt-menu-item"
          onClick={() => {
            onClose();
            onAddToQueue(item);
          }}
        >
          <ListMusic size={14} /> Add to Up Next Queue
        </button>
      )}
      {features.playlists && (
        <button
          type="button"
          className="yt-menu-item"
          onClick={() => {
            onClose();
            onAddToPlaylist(item);
          }}
        >
          <Plus size={14} /> Save to Playlist
        </button>
      )}
      {onAskAi && (
        <button
          type="button"
          className="yt-menu-item"
          onClick={() => {
            onClose();
            onAskAi(item);
          }}
        >
          <Zap size={14} /> Ask TRICK A4IF About This Video
        </button>
      )}
      {onShare && (
        <button
          type="button"
          className="yt-menu-item"
          onClick={() => {
            onClose();
            onShare(item);
          }}
        >
          <Share2 size={14} /> Share / Copy Link
        </button>
      )}
      {onToggleSubscribe && item.channel && (
        <button
          type="button"
          className="yt-menu-item"
          onClick={() => {
            onClose();
            onToggleSubscribe(item.channel);
          }}
        >
          {isSubscribed ? <BellRing size={14} /> : <Bell size={14} />}
          {isSubscribed ? 'Subscribed ✓ (Unsubscribe)' : 'Subscribe to Channel'}
        </button>
      )}
      <button
        type="button"
        className="yt-menu-item"
        onClick={() => {
          onClose();
          onTogglePriority(item.channel);
        }}
      >
        <Star size={14} fill={isPriority ? 'currentColor' : 'none'} />
        {isPriority ? 'Unpin Priority Channel' : 'Pin Priority Channel'}
      </button>
      {onReportFake && (
        <button
          type="button"
          className="yt-menu-item"
          style={{ color: '#fca5a5' }}
          onClick={() => {
            onClose();
            onReportFake(item);
          }}
        >
          <Flag size={14} /> Report Fake Movie / Channel
        </button>
      )}
    </div>
  );
});

const VideoCard = React.memo(function VideoCard({
  item,
  isPriority,
  isSubscribed = false,
  isAvailableOffline,
  features,
  isMenuOpen,
  onToggleMenu,
  onPlay,
  onTogglePriority,
  onToggleSubscribe,
  onDownload,
  onAddToPlaylist,
  onAddToQueue,
  onAskAi,
  onShare,
  movieVerification,
  isVerifyingMovie = false,
  showQuickVerifyChip = false,
  onVerifyMovie,
  commentAnalysis,
  isAnalyzingComments = false,
  showAnalyzeCommentsBtn = false,
  onAnalyzeComments,
  isReportedFake = false,
  onReportFake,
  isWatched = false,
  dimWatched = false,
  onOpenChannelPreview,
}: VideoCardProps) {
  const isAiVerifiedReal = movieVerification?.verdict === 'VERIFIED_REAL';
  const isAiNonVerified = movieVerification?.verdict === 'NON_VERIFIED_FAKE';
  const channelRep =
    movieVerification?.channelReputation || getChannelTrustReputation(item.channel);
  const isFakeUploaderChannel = channelRep?.status === 'FAKE_UPLOADER_CHANNEL';
  const verdictChipStyle =
    commentAnalysis?.audienceVerdict === 'Popular'
      ? {
          bg: 'rgba(22,163,74,0.22)',
          border: 'rgba(74,222,128,0.45)',
          color: '#4ade80',
        }
      : commentAnalysis?.audienceVerdict === 'Avoid'
        ? {
            bg: 'rgba(220,38,38,0.24)',
            border: 'rgba(248,113,113,0.45)',
            color: '#f87171',
          }
        : {
            bg: 'rgba(217,119,6,0.22)',
            border: 'rgba(251,191,36,0.45)',
            color: '#fbbf24',
          };
  return (
    <article
      className="video-card yt-clean-card"
      style={isWatched && dimWatched ? { opacity: 0.52 } : undefined}
    >
      <div className="thumb-wrap yt-clean-thumb" onClick={() => onPlay(item)}>
        <img src={item.thumbnailUrl} alt={item.title} loading="lazy" decoding="async" />
        {isWatched && (
          <span
            style={{
              position: 'absolute',
              left: 8,
              top: 8,
              fontSize: 10,
              fontWeight: 700,
              padding: '2px 6px',
              borderRadius: 6,
              background: 'rgba(11, 14, 23, 0.85)',
              border: '1px solid #334155',
              color: '#cbd5e1',
            }}
          >
            Watched
          </span>
        )}
        {isAvailableOffline && (
          <span className="offline-available-badge" title="Saved to your local Offline Library">
            <CheckCircle2 size={11} /> Offline
          </span>
        )}
        {item.durationText && <span className="duration-badge">{item.durationText}</span>}
      </div>
      <div className="yt-meta-row">
        <div
          className="yt-channel-avatar"
          style={{ backgroundColor: getChannelAvatarColor(item.channel), cursor: 'pointer' }}
          onClick={(e) => {
            if (onOpenChannelPreview) {
              e.stopPropagation();
              onOpenChannelPreview(item.channel);
            } else {
              onPlay(item);
            }
          }}
          title={`Preview ${item.channel}`}
          aria-label={`Preview channel ${item.channel}`}
        >
          {getChannelInitial(item.channel)}
        </div>
        <div className="yt-meta-text" onClick={() => onPlay(item)}>
          <div className="card-title yt-card-title">{item.title}</div>
          <div className="card-meta yt-card-meta" style={{ display: 'flex', alignItems: 'center', flexWrap: 'wrap', gap: 4 }}>
            <span
              role={onOpenChannelPreview ? 'button' : undefined}
              tabIndex={onOpenChannelPreview ? 0 : undefined}
              style={
                onOpenChannelPreview
                  ? { cursor: 'pointer', textDecoration: 'underline', textDecorationColor: 'rgba(148,163,184,0.35)' }
                  : undefined
              }
              onClick={
                onOpenChannelPreview
                  ? (e) => {
                      e.stopPropagation();
                      onOpenChannelPreview(item.channel);
                    }
                  : undefined
              }
              onKeyDown={
                onOpenChannelPreview
                  ? (e) => {
                      if (e.key === 'Enter' || e.key === ' ') {
                        e.preventDefault();
                        e.stopPropagation();
                        onOpenChannelPreview(item.channel);
                      }
                    }
                  : undefined
              }
              title={onOpenChannelPreview ? `Quick preview ${item.channel}` : undefined}
            >
              {isPriority ? '★ ' : ''}
              {item.channel}
            </span>
            {isFakeUploaderChannel && (
              <span
                style={{
                  fontSize: 10,
                  fontWeight: 800,
                  padding: '1px 7px',
                  borderRadius: 999,
                  background: 'rgba(185,28,28,0.32)',
                  border: '1px solid rgba(248,113,113,0.55)',
                  color: '#fecaca',
                }}
                title={channelRep?.reason || 'Flagged Fake Uploader Channel: uploads fake/mismatched movies'}
              >
                🚫 Fake Channel
              </span>
            )}
            {isVerifyingMovie ? (
              <span
                style={{
                  fontSize: 10,
                  fontWeight: 700,
                  padding: '1px 6px',
                  borderRadius: 999,
                  background: 'rgba(56,189,248,0.18)',
                  color: '#7dd3fc',
                }}
              >
                AI Auditing…
              </span>
            ) : isAiVerifiedReal ? (
              <span
                style={{
                  fontSize: 10,
                  fontWeight: 800,
                  padding: '1px 7px',
                  borderRadius: 999,
                  background: 'rgba(22,163,74,0.22)',
                  color: '#4ade80',
                }}
                title="4-frame AI verified thumbnail matches inside-video frames, studio & viewer comments"
              >
                ✓ Verified • Real
              </span>
            ) : isAiNonVerified ? (
              <span
                style={{
                  fontSize: 10,
                  fontWeight: 800,
                  padding: '1px 7px',
                  borderRadius: 999,
                  background: 'rgba(220,38,38,0.24)',
                  color: '#f87171',
                }}
                title={
                  movieVerification?.thumbnailMatchSummary ||
                  'AI detected hero thumbnail swap, fake title, or non-movie mismatch'
                }
              >
                {movieVerification?.isNonMovieBlogOrVlog
                  ? '⚠ Non-Movie Vlog'
                  : movieVerification?.thumbnailVsVideoMismatch
                    ? '⚠ Hero/Video Mismatch'
                    : '⚠ Non-Verified'}
              </span>
            ) : (
              <>
                {item.isVerifiedChannel && (
                  <span className="verified-badge" title="Verified YouTube Channel">
                    <CheckCircle2 size={10} /> Verified
                  </span>
                )}
                {!item.isVerifiedChannel && item.isOfficialChannel && (
                  <span className="official-badge" title="Recognized Official Studio / Label">
                    <ShieldCheck size={10} /> Official
                  </span>
                )}
                {item.possibleFakeMismatch && (
                  <span className="caution-fake-badge" title="Possible fake/clickbait upload mismatch">
                    ⚠ Non-Verified
                  </span>
                )}
                {showQuickVerifyChip && onVerifyMovie && (
                  <button
                    type="button"
                    onClick={(e) => {
                      e.stopPropagation();
                      onVerifyMovie(item);
                    }}
                    style={{
                      fontSize: 10,
                      fontWeight: 700,
                      padding: '1px 7px',
                      borderRadius: 999,
                      border: '1px solid rgba(56,189,248,0.35)',
                      background: 'rgba(56,189,248,0.14)',
                      color: '#bae6fd',
                      cursor: 'pointer',
                    }}
                  >
                    AI Verify
                  </button>
                )}
              </>
            )}
            {movieVerification?.fromCloudCache && (
              <span
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 3,
                  fontSize: 9.5,
                  fontWeight: 700,
                  padding: '1px 6px',
                  borderRadius: 999,
                  background: 'rgba(56,189,248,0.14)',
                  border: '1px solid rgba(56,189,248,0.32)',
                  color: '#7dd3fc',
                }}
                title="Instant result synced from Global Cloud Forensic Registry"
              >
                <Cloud size={9} /> Cloud
              </span>
            )}
            {((movieVerification?.communityFakeReports || 0) > 0 ||
              movieVerification?.communityFlagged) && (
              <span
                style={{
                  fontSize: 9.5,
                  fontWeight: 800,
                  padding: '1px 6px',
                  borderRadius: 999,
                  background: movieVerification?.communityFlagged
                    ? 'rgba(220,38,38,0.28)'
                    : 'rgba(245,158,11,0.22)',
                  border: movieVerification?.communityFlagged
                    ? '1px solid rgba(248,113,113,0.5)'
                    : '1px solid rgba(251,191,36,0.45)',
                  color: movieVerification?.communityFlagged ? '#fecaca' : '#fde68a',
                }}
                title="Community fake movie reports recorded for this upload"
              >
                🚩{' '}
                {movieVerification?.communityFlagged
                  ? `Community Flagged (${movieVerification.communityFakeReports || 3})`
                  : `${movieVerification?.communityFakeReports || 1} Report${(movieVerification?.communityFakeReports || 1) > 1 ? 's' : ''}`}
              </span>
            )}
            {(showQuickVerifyChip || Boolean(movieVerification)) && onReportFake && (
              <button
                type="button"
                onClick={(e) => {
                  e.stopPropagation();
                  onReportFake(item);
                }}
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 3,
                  fontSize: 10,
                  fontWeight: 700,
                  padding: '1px 7px',
                  borderRadius: 999,
                  border: isReportedFake
                    ? '1px solid rgba(251,191,36,0.4)'
                    : '1px solid rgba(248,113,113,0.4)',
                  background: isReportedFake
                    ? 'rgba(245,158,11,0.16)'
                    : 'rgba(220,38,38,0.16)',
                  color: isReportedFake ? '#fde68a' : '#fecaca',
                  cursor: 'pointer',
                }}
                title="Report fake thumbnail, clickbait title, or wrong movie inside (no sign-in required)"
              >
                <Flag size={9} /> {isReportedFake ? 'Reported ✓' : 'Report Fake'}
              </button>
            )}
            {item.viewsText ? <span>• {item.viewsText}</span> : null}
          </div>
          {movieVerification &&
            movieVerification.verdict !== 'UNKNOWN' &&
            movieVerification.detectedRealTitle && (
              <div
                style={{
                  marginTop: 3,
                  fontSize: 11.5,
                  fontWeight: 700,
                  color: isAiNonVerified ? '#fbbf24' : '#4ade80',
                  whiteSpace: 'nowrap',
                  overflow: 'hidden',
                  textOverflow: 'ellipsis',
                }}
                title={movieVerification.detectedRealTitle}
              >
                {isAiNonVerified ? 'AI Real Name: ' : 'Verified Name: '}
                {movieVerification.detectedRealTitle}
              </div>
            )}
          {showAnalyzeCommentsBtn && onAnalyzeComments && (
            <div
              onClick={(e) => e.stopPropagation()}
              style={{
                marginTop: 6,
                display: 'flex',
                flexDirection: 'column',
                gap: 5,
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', flexWrap: 'wrap', gap: 6 }}>
                <button
                  type="button"
                  disabled={isAnalyzingComments}
                  onClick={(e) => {
                    e.stopPropagation();
                    onAnalyzeComments(item);
                  }}
                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 4,
                    fontSize: 11,
                    fontWeight: 700,
                    padding: '3px 9px',
                    borderRadius: 999,
                    border: '1px solid rgba(168,85,247,0.42)',
                    background: isAnalyzingComments
                      ? 'rgba(168,85,247,0.12)'
                      : 'rgba(168,85,247,0.2)',
                    color: '#e9d5ff',
                    cursor: isAnalyzingComments ? 'wait' : 'pointer',
                  }}
                >
                  <MessageSquare size={11} />
                  {isAnalyzingComments
                    ? 'Analyzing Comments…'
                    : commentAnalysis
                      ? 'Re-analyze Comments'
                      : 'Analyze Comments'}
                </button>
                {commentAnalysis && (
                  <span
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: 4,
                      fontSize: 10.5,
                      fontWeight: 800,
                      padding: '2px 8px',
                      borderRadius: 999,
                      background: verdictChipStyle.bg,
                      border: `1px solid ${verdictChipStyle.border}`,
                      color: verdictChipStyle.color,
                    }}
                    title={`Audience Verdict: ${commentAnalysis.audienceVerdict} (${commentAnalysis.commentCount} comments analyzed)`}
                  >
                    Audience Verdict: {commentAnalysis.audienceVerdict}
                  </span>
                )}
              </div>
              {commentAnalysis && (
                <Suspense fallback={null}>
                  <AudienceSentimentSummary
                    commentAnalysis={commentAnalysis}
                    movieVerification={movieVerification}
                  />
                </Suspense>
              )}
            </div>
          )}
          {!commentAnalysis &&
            movieVerification &&
            movieVerification.verdict !== 'UNKNOWN' &&
            ((movieVerification.comments?.length || 0) > 0 ||
              movieVerification.realCommentCount > 0 ||
              movieVerification.fakeCommentCount > 0) && (
              <Suspense fallback={null}>
                <AudienceSentimentSummary movieVerification={movieVerification} />
              </Suspense>
            )}
        </div>
        <div className="yt-menu-anchor">
          <button
            type="button"
            className="yt-more-btn"
            aria-label="More options"
            aria-expanded={isMenuOpen}
            onClick={(e) => {
              e.stopPropagation();
              onToggleMenu(isMenuOpen ? null : item.id);
            }}
          >
            <MoreVertical size={17} />
          </button>
          {isMenuOpen && (
            <VideoActionMenu
              item={item}
              isPriority={isPriority}
              isSubscribed={isSubscribed}
              features={features}
              onClose={() => onToggleMenu(null)}
              onPlay={onPlay}
              onTogglePriority={onTogglePriority}
              onToggleSubscribe={onToggleSubscribe}
              onDownload={onDownload}
              onAddToPlaylist={onAddToPlaylist}
              onAddToQueue={onAddToQueue}
              onAskAi={onAskAi}
              onShare={onShare}
              onReportFake={onReportFake}
            />
          )}
        </div>
      </div>
    </article>
  );
});

const ShortCard = React.memo(function ShortCard({
  item,
  isPriority,
  isSubscribed = false,
  isAvailableOffline,
  features,
  isMenuOpen,
  onToggleMenu,
  onPlay,
  onTogglePriority,
  onToggleSubscribe,
  onDownload,
  onAddToPlaylist,
  onAddToQueue,
  onAskAi,
  onShare,
}: VideoCardProps) {
  return (
    <article className="yt-short-card" onClick={() => onPlay(item)}>
      <div className="yt-short-thumb">
        <img src={item.thumbnailUrl} alt={item.title} loading="lazy" decoding="async" />
        <div className="yt-short-scrim" />
        {isAvailableOffline && (
          <span className="offline-available-badge" style={{ left: 8, right: 'auto', top: 8 }}>
            <CheckCircle2 size={11} />
          </span>
        )}
        <div className="yt-short-menu-anchor">
          <button
            type="button"
            className="yt-more-btn yt-short-more-btn"
            aria-label="Short options"
            aria-expanded={isMenuOpen}
            onClick={(e) => {
              e.stopPropagation();
              onToggleMenu(isMenuOpen ? null : `short_${item.id}`);
            }}
          >
            <MoreVertical size={16} />
          </button>
          {isMenuOpen && (
            <VideoActionMenu
              item={item}
              isPriority={isPriority}
              isSubscribed={isSubscribed}
              features={features}
              onClose={() => onToggleMenu(null)}
              onPlay={onPlay}
              onTogglePriority={onTogglePriority}
              onToggleSubscribe={onToggleSubscribe}
              onDownload={onDownload}
              onAddToPlaylist={onAddToPlaylist}
              onAddToQueue={onAddToQueue}
              onAskAi={onAskAi}
              onShare={onShare}
            />
          )}
        </div>
        <div className="yt-short-overlay-text">
          <div className="yt-short-title">{item.title}</div>
          {item.viewsText && <div className="yt-short-views">{item.viewsText}</div>}
        </div>
      </div>
    </article>
  );
});

interface VideoGridProps {
  items: MediaItem[];
  priorityChannels: string[];
  subscribedChannels?: string[];
  offlineMediaIds: Set<string>;
  features: VideoGridFeatureFlags;
  isShortsOnlyMode?: boolean;
  blockShorts?: boolean;
  onOpenShortsZone?: () => void;
  onPlay: (item: MediaItem, preferredMode?: PlaybackMode) => void;
  onTogglePriority: (channel: string) => void;
  onToggleSubscribe?: (channel: string) => void;
  onDownload: (item: MediaItem, format: 'mp4' | 'mp3') => void;
  onAddToPlaylist: (item: MediaItem) => void;
  onAddToQueue: (item: MediaItem) => void;
  onAskAi?: (item: MediaItem) => void;
  onShare?: (item: MediaItem) => void;
  isNewMoviesTab?: boolean;
  isLatestMoviesTab?: boolean;
  movieVerifications?: Record<string, MovieVerificationResult>;
  verifyingMovieIds?: Record<string, boolean>;
  onVerifyMovie?: (item: MediaItem) => void;
  commentAnalyses?: Record<string, CommentSentimentAnalysis>;
  analyzingCommentIds?: Record<string, boolean>;
  onAnalyzeComments?: (item: MediaItem) => void;
  reportedFakeVideoIds?: Record<string, boolean>;
  onReportFake?: (item: MediaItem) => void;
  watchedIds?: Set<string>;
  dimWatched?: boolean;
  onOpenChannelPreview?: (channel: string) => void;
}

const VideoGrid = React.memo(function VideoGrid({
  items,
  priorityChannels,
  subscribedChannels = [],
  offlineMediaIds,
  features,
  isShortsOnlyMode = false,
  blockShorts = false,
  onOpenShortsZone,
  onPlay,
  onTogglePriority,
  onToggleSubscribe,
  onDownload,
  onAddToPlaylist,
  onAddToQueue,
  onAskAi,
  onShare,
  isNewMoviesTab = false,
  isLatestMoviesTab = false,
  movieVerifications = {},
  verifyingMovieIds = {},
  onVerifyMovie,
  commentAnalyses = {},
  analyzingCommentIds = {},
  onAnalyzeComments,
  reportedFakeVideoIds = {},
  onReportFake,
  watchedIds,
  dimWatched = false,
  onOpenChannelPreview,
}: VideoGridProps) {
  const [openMenuId, setOpenMenuId] = useState<string | null>(null);
  const priorityChannelSet = useMemo(
    () => new Set(priorityChannels.map((c) => c.toLowerCase())),
    [priorityChannels],
  );
  const subscribedChannelSet = useMemo(
    () => new Set(subscribedChannels.map((c) => c.toLowerCase())),
    [subscribedChannels],
  );

  useEffect(() => {
    if (!openMenuId) return;
    const handleDocClick = () => setOpenMenuId(null);
    document.addEventListener('click', handleDocClick);
    return () => document.removeEventListener('click', handleDocClick);
  }, [openMenuId]);

  const { shortsList, regularList } = useMemo(() => {
    if (isShortsOnlyMode) {
      return { shortsList: items, regularList: [] as MediaItem[] };
    }
    if (blockShorts) {
      return { shortsList: [] as MediaItem[], regularList: items };
    }
    const shorts: MediaItem[] = [];
    const regular: MediaItem[] = [];
    for (const it of items) {
      if (isShortFormWebItem(it)) shorts.push(it);
      else regular.push(it);
    }
    return { shortsList: shorts, regularList: regular };
  }, [items, isShortsOnlyMode, blockShorts]);

  if (isShortsOnlyMode) {
    return (
      <div className="yt-shorts-grid">
        {shortsList.map((item) => (
          <ShortCard
            key={item.id}
            item={item}
            isPriority={priorityChannelSet.has(item.channel.toLowerCase())}
            isSubscribed={subscribedChannelSet.has(item.channel.toLowerCase())}
            isAvailableOffline={offlineMediaIds.has(item.id)}
            features={features}
            isMenuOpen={openMenuId === `short_${item.id}`}
            onToggleMenu={setOpenMenuId}
            onPlay={onPlay}
            onTogglePriority={onTogglePriority}
            onToggleSubscribe={onToggleSubscribe}
            onDownload={onDownload}
            onAddToPlaylist={onAddToPlaylist}
            onAddToQueue={onAddToQueue}
            onAskAi={onAskAi}
            onShare={onShare}
          />
        ))}
      </div>
    );
  }

  const cleanShortsList = shortsList.filter((item) => isGenuineVerticalShort(item));
  const showShortsShelf = cleanShortsList.length >= 2;
  const firstBatchCount = regularList.length >= 6 ? 6 : regularList.length;
  const firstBatch = showShortsShelf ? regularList.slice(0, firstBatchCount) : regularList;
  const remainingBatch = showShortsShelf ? regularList.slice(firstBatchCount) : [];

  return (
    <div className="yt-feed-stack">
      {firstBatch.length > 0 && (
        <div className="video-grid">
          {firstBatch.map((item) => (
            <VideoCard
              key={item.id}
              item={item}
              isPriority={priorityChannelSet.has(item.channel.toLowerCase())}
              isSubscribed={subscribedChannelSet.has(item.channel.toLowerCase())}
              isAvailableOffline={offlineMediaIds.has(item.id)}
              features={features}
              isMenuOpen={openMenuId === item.id}
              onToggleMenu={setOpenMenuId}
              onPlay={onPlay}
              onTogglePriority={onTogglePriority}
              onToggleSubscribe={onToggleSubscribe}
              onDownload={onDownload}
              onAddToPlaylist={onAddToPlaylist}
              onAddToQueue={onAddToQueue}
              onAskAi={onAskAi}
              onShare={onShare}
              movieVerification={movieVerifications[item.id]}
              isVerifyingMovie={Boolean(verifyingMovieIds[item.id])}
              showQuickVerifyChip={isNewMoviesTab || isLatestMovieOrNatok(item)}
              onVerifyMovie={onVerifyMovie}
              commentAnalysis={commentAnalyses[item.id]}
              isAnalyzingComments={Boolean(analyzingCommentIds[item.id])}
              showAnalyzeCommentsBtn={isLatestMoviesTab}
              onAnalyzeComments={onAnalyzeComments}
              isReportedFake={Boolean(reportedFakeVideoIds[item.id])}
              onReportFake={onReportFake}
              isWatched={watchedIds?.has(item.id) || false}
              dimWatched={dimWatched}
              onOpenChannelPreview={onOpenChannelPreview}
            />
          ))}
        </div>
      )}

      {showShortsShelf && (
        <section className="yt-shorts-shelf" aria-label="YouTube Shorts">
          <div className="yt-shorts-header">
            <div className="yt-shorts-title-group">
              <span className="yt-shorts-icon-badge" aria-hidden="true">
                <Zap size={14} fill="currentColor" />
              </span>
              <span className="yt-shorts-heading">Shorts</span>
            </div>
            {onOpenShortsZone && (
              <button type="button" className="yt-shorts-viewall-btn" onClick={onOpenShortsZone}>
                View all
              </button>
            )}
          </div>
          <div className="yt-shorts-row">
            {cleanShortsList.slice(0, 12).map((item) => (
              <ShortCard
                key={item.id}
                item={item}
                isPriority={priorityChannelSet.has(item.channel.toLowerCase())}
                isSubscribed={subscribedChannelSet.has(item.channel.toLowerCase())}
                isAvailableOffline={offlineMediaIds.has(item.id)}
                features={features}
                isMenuOpen={openMenuId === `short_${item.id}`}
                onToggleMenu={setOpenMenuId}
                onPlay={onPlay}
                onTogglePriority={onTogglePriority}
                onToggleSubscribe={onToggleSubscribe}
                onDownload={onDownload}
                onAddToPlaylist={onAddToPlaylist}
                onAddToQueue={onAddToQueue}
                onAskAi={onAskAi}
                onShare={onShare}
              />
            ))}
          </div>
        </section>
      )}

      {remainingBatch.length > 0 && (
        <div className="video-grid">
          {remainingBatch.map((item) => (
            <VideoCard
              key={item.id}
              item={item}
              isPriority={priorityChannelSet.has(item.channel.toLowerCase())}
              isSubscribed={subscribedChannelSet.has(item.channel.toLowerCase())}
              isAvailableOffline={offlineMediaIds.has(item.id)}
              features={features}
              isMenuOpen={openMenuId === item.id}
              onToggleMenu={setOpenMenuId}
              onPlay={onPlay}
              onTogglePriority={onTogglePriority}
              onToggleSubscribe={onToggleSubscribe}
              onDownload={onDownload}
              onAddToPlaylist={onAddToPlaylist}
              onAddToQueue={onAddToQueue}
              onAskAi={onAskAi}
              onShare={onShare}
              movieVerification={movieVerifications[item.id]}
              isVerifyingMovie={Boolean(verifyingMovieIds[item.id])}
              showQuickVerifyChip={isNewMoviesTab || isLatestMovieOrNatok(item)}
              onVerifyMovie={onVerifyMovie}
              commentAnalysis={commentAnalyses[item.id]}
              isAnalyzingComments={Boolean(analyzingCommentIds[item.id])}
              showAnalyzeCommentsBtn={isLatestMoviesTab}
              onAnalyzeComments={onAnalyzeComments}
              isReportedFake={Boolean(reportedFakeVideoIds[item.id])}
              onReportFake={onReportFake}
              isWatched={watchedIds?.has(item.id) || false}
              dimWatched={dimWatched}
              onOpenChannelPreview={onOpenChannelPreview}
            />
          ))}
        </div>
      )}
    </div>
  );
});

interface OfflineMediaCardProps {
  rec: OfflineMediaRecord;
  selectionMode: boolean;
  isSelected: boolean;
  onToggleSelect: (id: string) => void;
  onPlay: (rec: OfflineMediaRecord) => void;
  onExport: (rec: OfflineMediaRecord) => void;
  onDelete: (id: string) => void;
}

const OfflineMediaCard = React.memo(function OfflineMediaCard({
  rec,
  selectionMode,
  isSelected,
  onToggleSelect,
  onPlay,
  onExport,
  onDelete,
}: OfflineMediaCardProps) {
  const isAudio = rec.mimeType.startsWith('audio/');
  return (
    <article
      className={`video-card ${isSelected ? 'selected-card' : ''}`}
      onClick={selectionMode ? () => onToggleSelect(rec.id) : undefined}
      style={selectionMode ? { cursor: 'pointer' } : undefined}
    >
      <div className="card-body">
        <div style={{ display: 'flex', alignItems: 'flex-start', gap: 10 }}>
          {selectionMode && (
            <button
              type="button"
              className={`mini-btn ${isSelected ? 'play' : ''}`}
              aria-label={isSelected ? `Deselect ${rec.title}` : `Select ${rec.title}`}
              aria-pressed={isSelected}
              onClick={(e) => {
                e.stopPropagation();
                onToggleSelect(rec.id);
              }}
              style={{ flexShrink: 0, padding: '6px 8px' }}
            >
              {isSelected ? <CheckSquare size={14} /> : <Square size={14} />}
            </button>
          )}
          {rec.thumbnailUrl ? (
            <img
              src={rec.thumbnailUrl}
              alt={rec.title}
              loading="lazy"
              decoding="async"
              style={{
                width: 68,
                height: 42,
                objectFit: 'cover',
                borderRadius: 8,
                flexShrink: 0,
                background: '#000',
              }}
            />
          ) : null}
          <div style={{ flex: 1, minWidth: 0 }}>
            <div className="card-title" onClick={selectionMode ? undefined : () => onPlay(rec)}>
              {rec.title}
            </div>
            <div className="card-meta">
              {isAudio ? 'Offline Audio (MP3/M4A)' : 'Offline Video (MP4)'} •{' '}
              {formatBytes(rec.sizeBytes)}
            </div>
          </div>
        </div>
        {!selectionMode && (
          <div className="card-actions">
            <button className="mini-btn play" onClick={() => onPlay(rec)}>
              <Play size={11} /> Play
            </button>
            <button
              className="mini-btn"
              onClick={() => onExport(rec)}
              title="Export file to device storage"
            >
              <Download size={11} /> Export
            </button>
            <button className="mini-btn danger" onClick={() => onDelete(rec.id)}>
              <Trash2 size={11} /> Delete
            </button>
          </div>
        )}
      </div>
    </article>
  );
});

interface OfflineLibraryGridProps {
  records: OfflineMediaRecord[];
  selectionMode: boolean;
  selectedIds: Set<string>;
  onToggleSelect: (id: string) => void;
  onPlay: (rec: OfflineMediaRecord) => void;
  onExport: (rec: OfflineMediaRecord) => void;
  onDelete: (id: string) => void;
}

const OfflineLibraryGrid = React.memo(function OfflineLibraryGrid({
  records,
  selectionMode,
  selectedIds,
  onToggleSelect,
  onPlay,
  onExport,
  onDelete,
}: OfflineLibraryGridProps) {
  return (
    <div className="video-grid">
      {records.map((rec) => (
        <OfflineMediaCard
          key={rec.id}
          rec={rec}
          selectionMode={selectionMode}
          isSelected={selectedIds.has(rec.id)}
          onToggleSelect={onToggleSelect}
          onPlay={onPlay}
          onExport={onExport}
          onDelete={onDelete}
        />
      ))}
    </div>
  );
});

export default function App() {
  const apiBase = window.venomElectron?.apiBaseUrl || '';
  const [cloudflareConfig, setCloudflareConfig] = useState<CloudflareEdgeConfig>(() =>
    loadCloudflareEdgeConfig(),
  );
  const effectiveApiBase = useMemo(
    () => resolveEdgeApiBase(apiBase, cloudflareConfig),
    [apiBase, cloudflareConfig],
  );
  const fetchApiWithEdgeFallback = useCallback(
    async (pathAndQuery: string, init?: RequestInit): Promise<Response> => {
      const normalizedPath = pathAndQuery.startsWith('/') ? pathAndQuery : `/${pathAndQuery}`;
      const healthyWorkers = webStreamHealthMonitor.getHealthyWorkerPool(cloudflareConfig);
      for (const workerBase of healthyWorkers) {
        if (!workerBase || workerBase === apiBase) continue;
        const t0 = Date.now();
        try {
          const edgeRes = await fetch(`${workerBase}${normalizedPath}`, init);
          const ms = Math.max(1, Date.now() - t0);
          const isOk =
            edgeRes.ok || (edgeRes.status >= 400 && edgeRes.status < 500 && edgeRes.status !== 429);
          recordWorkerLatencySample({
            tsMs: Date.now(),
            latencyMs: ms,
            ok: isOk,
            statusCode: edgeRes.status,
          });
          if (isOk) {
            webStreamHealthMonitor.reportWorkerOutcome(workerBase, true, edgeRes.status, ms);
            return edgeRes;
          }
          webStreamHealthMonitor.reportWorkerOutcome(workerBase, false, edgeRes.status, ms);
        } catch (err) {
          if (err instanceof DOMException && err.name === 'AbortError') throw err;
          const failMs = Math.max(1, Date.now() - t0);
          recordWorkerLatencySample({
            tsMs: Date.now(),
            latencyMs: failMs,
            ok: false,
            statusCode: 0,
          });
          webStreamHealthMonitor.reportWorkerOutcome(workerBase, false, 0, failMs);
          // Rotate automatically to the next backup Cloudflare Worker before falling back to primary origin
        }
      }
      const originT0 = Date.now();
      try {
        const originRes = await fetch(`${apiBase}${normalizedPath}`, init);
        recordWorkerLatencySample({
          tsMs: Date.now(),
          latencyMs: Math.max(1, Date.now() - originT0),
          ok: originRes.ok || (originRes.status >= 400 && originRes.status < 500 && originRes.status !== 429),
          statusCode: originRes.status,
        });
        return originRes;
      } catch (err) {
        if (!(err instanceof DOMException && err.name === 'AbortError')) {
          recordWorkerLatencySample({
            tsMs: Date.now(),
            latencyMs: Math.max(1, Date.now() - originT0),
            ok: false,
            statusCode: 0,
          });
        }
        throw err;
      }
    },
    [apiBase, cloudflareConfig],
  );

  const [activeTab, setActiveTab] = useState<MainTab>('EXPLORE');
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [activeZoneId, setActiveZoneId] = useState('explore');
  const [batch3FeedPrefs, setBatch3FeedPrefs] = useState<Batch3FeedPrefs>(() =>
    loadBatch3FeedPrefs(),
  );
  const [batch4Prefs, setBatch4Prefs] = useState<Batch4Prefs>(() => loadBatch4Prefs());
  const batch4PrefsRef = useRef<Batch4Prefs>(batch4Prefs);
  useEffect(() => {
    batch4PrefsRef.current = batch4Prefs;
  }, [batch4Prefs]);
  const [batch8Prefs, setBatch8Prefs] = useState<Batch8DiscoveryPrefs>(() => loadBatch8Prefs());
  const [channelPreviewTarget, setChannelPreviewTarget] = useState<string | null>(null);
  const [batch9Prefs, setBatch9Prefs] = useState<Batch9LibraryPrefs>(() => loadBatch9Prefs());
  const [batch10Prefs, setBatch10Prefs] = useState<Batch10SystemPrefs>(() => loadBatch10Prefs());
  const [b10Locked, setB10Locked] = useState(false);
  const b10LastActivityRef = useRef<number>(Date.now());
  const updateBatch10Prefs = useCallback((next: Batch10SystemPrefs) => {
    setBatch10Prefs(next);
    saveBatch10Prefs(next);
  }, []);
  useEffect(() => {
    const root = document.documentElement;
    root.setAttribute('data-b10-density', batch10Prefs.uiDensity);
    root.setAttribute('data-b10-contrast', batch10Prefs.highContrastMode ? 'HIGH' : 'NORMAL');
    root.setAttribute('data-b10-fontscale', '1');
    root.style.setProperty('--b10-font-scale', String(batch10Prefs.fontScale));
    if (batch10Prefs.accentColorHex) {
      root.style.setProperty('--primary', batch10Prefs.accentColorHex);
    } else {
      root.style.removeProperty('--primary');
    }
  }, [
    batch10Prefs.uiDensity,
    batch10Prefs.highContrastMode,
    batch10Prefs.fontScale,
    batch10Prefs.accentColorHex,
  ]);
  useEffect(() => {
    if (window.venomElectron?.setMinimizeToTray) {
      window.venomElectron.setMinimizeToTray(batch10Prefs.minimizeToTray).catch(() => undefined);
    }
  }, [batch10Prefs.minimizeToTray]);
  useEffect(() => {
    if (batch10Prefs.autoLockMinutes <= 0 || !hasPinConfigured(batch10Prefs)) return;
    const markActive = () => {
      b10LastActivityRef.current = Date.now();
    };
    window.addEventListener('pointerdown', markActive, { passive: true });
    window.addEventListener('keydown', markActive);
    window.addEventListener('touchstart', markActive, { passive: true });
    const id = window.setInterval(() => {
      const idleMs = Date.now() - b10LastActivityRef.current;
      if (idleMs >= batch10Prefs.autoLockMinutes * 60_000) {
        setB10Locked(true);
      }
    }, 15_000);
    return () => {
      window.removeEventListener('pointerdown', markActive);
      window.removeEventListener('keydown', markActive);
      window.removeEventListener('touchstart', markActive);
      window.clearInterval(id);
    };
  }, [batch10Prefs.autoLockMinutes, batch10Prefs.pinHashHex, batch10Prefs.pinSaltHex]);
  const [batch5Prefs, setBatch5Prefs] = useState<Batch5PrivacyPrefs>(() => loadBatch5Prefs());
  const batch5PrefsRef = useRef<Batch5PrivacyPrefs>(batch5Prefs);
  useEffect(() => {
    batch5PrefsRef.current = batch5Prefs;
  }, [batch5Prefs]);
  const [todayScreenTimeSec, setTodayScreenTimeSec] = useState<number>(() => loadTodayScreenTimeSec());
  const [breakOverlayMsg, setBreakOverlayMsg] = useState<string | null>(null);
  const b5SessionSecRef = useRef(0);
  const b5NextBreakRef = useRef(
    batch5Prefs.breakReminderMinutes > 0 ? batch5Prefs.breakReminderMinutes * 60 : 0,
  );
  const b5NextDailyRef = useRef(
    batch5Prefs.dailyLimitMinutes > 0 ? batch5Prefs.dailyLimitMinutes * 60 : 0,
  );
  useEffect(() => {
    const timer = window.setInterval(() => {
      b5SessionSecRef.current += 15;
      const used = addTodayScreenTimeSec(15);
      setTodayScreenTimeSec(used);
      const prefs = batch5PrefsRef.current;
      if (prefs.dailyLimitMinutes > 0 && b5NextDailyRef.current > 0 && used >= b5NextDailyRef.current) {
        setBreakOverlayMsg(`Daily screen-time limit (${prefs.dailyLimitMinutes}m) reached.`);
        b5NextDailyRef.current = 0;
      } else if (
        prefs.breakReminderMinutes > 0 &&
        b5NextBreakRef.current > 0 &&
        b5SessionSecRef.current >= b5NextBreakRef.current
      ) {
        setBreakOverlayMsg(`You have been watching for ${prefs.breakReminderMinutes} minutes.`);
        b5NextBreakRef.current = 0;
      }
    }, 15000);
    return () => window.clearInterval(timer);
  }, []);
  const [activeOfflineFolder, setActiveOfflineFolder] = useState<OfflineFolder | 'ALL'>('ALL');
  const [activeSmartCategoryId, setActiveSmartCategoryId] = useState<string | null>(null);
  const [continueWatchingList, setContinueWatchingList] = useState<ContinueWatchingEntry[]>(() =>
    loadContinueWatching(),
  );
  const [customTopicLock, setCustomTopicLock] = useState<string>(() => loadTopicLock());
  const [safety, setSafety] = useState<SafetySettings>(() => loadSafetySettings());
  const [shieldBlockReason, setShieldBlockReason] = useState<{
    category: ShieldBlockCategory;
    reasonBn: string;
  } | null>(null);
  const shieldAllowedOnceIdsRef = useRef<Set<string>>(new Set());
  const [language, setLanguage] = useState<AppLanguage>(() => loadAppLanguage());
  const [playlists, setPlaylists] = useState<PlaylistModel[]>(() => loadPlaylists());
  const [aiConfig, setAiConfig] = useState<AiConfig>(() => loadAiConfig());
  const [movieVerifications, setMovieVerifications] = useState<
    Record<string, MovieVerificationResult>
  >(() => loadAllCachedMovieVerifications());
  const [verifyingMovieIds, setVerifyingMovieIds] = useState<Record<string, boolean>>({});
  const [reportFakeTarget, setReportFakeTarget] = useState<MediaItem | null>(null);
  const [reportedFakeVideoIds, setReportedFakeVideoIds] = useState<Record<string, boolean>>(() => {
    const map = getLocalReportedFakeVideoMap();
    const out: Record<string, boolean> = {};
    for (const id of Object.keys(map)) {
      out[id] = true;
    }
    return out;
  });
  const [commentAnalyses, setCommentAnalyses] = useState<Record<string, CommentSentimentAnalysis>>({});
  const [analyzingCommentIds, setAnalyzingCommentIds] = useState<Record<string, boolean>>({});
  const discoveredLatestMoviesRef = useRef<Map<string, MediaItem>>(new Map());
  const [discoveredMoviesVersion, setDiscoveredMoviesVersion] = useState(0);
  const [latestMoviesFilterWindow, setLatestMoviesFilterWindow] = useState<
    'LATEST' | 'DAYS_7' | 'DAYS_30' | 'VERIFIED_ONLY'
  >('LATEST');
  const [isLoadingLatestMovies, setIsLoadingLatestMovies] = useState(false);

  const collectLatestMoviesForAutoShift = useCallback((items: MediaItem[]) => {
    const store = discoveredLatestMoviesRef.current;
    let changed = false;
    for (const it of items) {
      if (it?.id && isLatestMovieOrNatok(it)) {
        const prev = store.get(it.id);
        if (!prev || (it.uploadedTimestamp || 0) > (prev.uploadedTimestamp || 0)) {
          store.set(it.id, it);
          changed = true;
        }
      }
    }
    if (store.size > 80) {
      const sortedEntries = Array.from(store.entries()).sort(
        (a, b) => (b[1].uploadedTimestamp || 0) - (a[1].uploadedTimestamp || 0),
      );
      store.clear();
      sortedEntries.slice(0, 70).forEach(([k, v]) => store.set(k, v));
      changed = true;
    }
    if (changed) {
      setDiscoveredMoviesVersion((v) => v + 1);
    }
  }, []);

  const verifyMovieCardWeb = useCallback(
    async (item: MediaItem, forceRefresh = false) => {
      if (!item?.id) return;
      if (!forceRefresh && movieVerifications[item.id]?.verdict && movieVerifications[item.id].verdict !== 'UNKNOWN') {
        return;
      }
      setVerifyingMovieIds((prev) => ({ ...prev, [item.id]: true }));
      try {
        const res = await verifyMovieWithAiWrapper(item, apiBase, language, forceRefresh);
        setMovieVerifications((prev) => ({ ...prev, [item.id]: res }));
      } catch {
        // silent best-effort on card
      } finally {
        setVerifyingMovieIds((prev) => {
          const next = { ...prev };
          delete next[item.id];
          return next;
        });
      }
    },
    [apiBase, language, movieVerifications],
  );

  const handleCommunityFakeReportSubmitted = useCallback(
    (
      item: MediaItem,
      result: CommunityReportSubmissionResult,
      reasonCode: CommunityFakeReasonCode,
      runReAuditNow: boolean,
    ) => {
      setReportedFakeVideoIds((prev) => ({ ...prev, [item.id]: true }));
      const reasonSummary = `Viewer reported (${reasonCode.toLowerCase().replace(/_/g, ' ')}).`;
      const patched = patchCachedMovieCommunityReport(
        item.id,
        item.channel,
        movieVerifications[item.id]?.channelId || '',
        result.communityFakeReports,
        result.communityFlagged,
        result.channelStatus,
        item.title,
        reasonSummary,
      );
      setMovieVerifications((prev) => ({ ...prev, [item.id]: patched }));
      const shouldReAudit = result.communityFlagged || runReAuditNow;
      setStatusBanner(
        result.communityFlagged
          ? `Community Flagged (${result.communityFakeReports} reports): triggering automatic AI forensic re-audit for "${item.title.slice(0, 48)}"…`
          : shouldReAudit
            ? `Fake report recorded — running fresh AI forensic re-audit…`
            : `Fake report recorded for "${item.title.slice(0, 48)}".`,
      );
      if (shouldReAudit) {
        void verifyMovieCardWeb(item, true);
      }
    },
    [movieVerifications, verifyMovieCardWeb],
  );

  const analyzeMovieCommentsWeb = useCallback(
    async (item: MediaItem, forceRefresh = false) => {
      if (!item?.id) return;
      setAnalyzingCommentIds((prev) => ({ ...prev, [item.id]: true }));
      try {
        const res = await analyzeVideoCommentsSentiment(
          item,
          effectiveApiBase || apiBase,
          language,
          forceRefresh,
        );
        setCommentAnalyses((prev) => ({ ...prev, [item.id]: res }));
      } catch {
        // silent best-effort on card
      } finally {
        setAnalyzingCommentIds((prev) => {
          const next = { ...prev };
          delete next[item.id];
          return next;
        });
      }
    },
    [apiBase, effectiveApiBase, language],
  );

  const lastLatestMoviesFetchAtRef = useRef<number>(readLastLatestMoviesFetchAt());
  const latestMoviesFetchInFlightRef = useRef<boolean>(false);
  const [lastLatestMoviesFetchedAt, setLastLatestMoviesFetchedAt] = useState<number>(
    () => lastLatestMoviesFetchAtRef.current,
  );

  const loadLatestMoviesCatalog = useCallback(
    async (
      forceRefresh = false,
      options?: { ignoreCooldown?: boolean; requireForeground?: boolean },
    ) => {
      const ignoreCooldown = Boolean(options?.ignoreCooldown);
      const requireForeground = Boolean(options?.requireForeground);

      if (
        requireForeground &&
        typeof document !== 'undefined' &&
        document.visibilityState !== 'visible'
      ) {
        return;
      }
      if (latestMoviesFetchInFlightRef.current) return;

      const nowMs = Date.now();
      const elapsedSinceLastFetch = nowMs - (lastLatestMoviesFetchAtRef.current || 0);
      const hasFreshCatalog =
        lastLatestMoviesFetchAtRef.current > 0 &&
        elapsedSinceLastFetch < LATEST_MOVIES_SMART_REFRESH_COOLDOWN_MS;

      // Timestamped last-fetch guard prevents redundant API calls when catalog is still fresh
      if (!ignoreCooldown && hasFreshCatalog && discoveredLatestMoviesRef.current.size > 0) {
        return;
      }

      if (!forceRefresh && discoveredLatestMoviesRef.current.size >= 8 && hasFreshCatalog) {
        const topUnverified = Array.from(discoveredLatestMoviesRef.current.values())
          .sort((a, b) => (b.uploadedTimestamp || 0) - (a.uploadedTimestamp || 0))
          .slice(0, 4);
        void (async () => {
          for (const item of topUnverified) {
            await verifyMovieCardWeb(item, false);
          }
        })();
        return;
      }

      latestMoviesFetchInFlightRef.current = true;
      setIsLoadingLatestMovies(true);
      try {
        const params = new URLSearchParams();
        params.set('action', 'search');
        params.set('zoneId', 'movie_zone');
        params.set('q', 'new full movie 2026 2025 bangla hindi latest natok full drama hd');
        params.set('sort', 'date');
        params.set('gl', safety.countryFilter === 'IN' ? 'IN' : 'BD');
        params.set('hl', language);
        params.set('safe18Plus', String(Boolean(safety.safe18Plus)));
        params.set('isIslamic', String(Boolean(safety.islamicMode)));
        params.set('isKidsSafe', String(Boolean(safety.kidsZone)));
        const res = await fetchApiWithEdgeFallback(`/api/yt?${params.toString()}`);
        if (!res.ok) return;
        const data = await res.json();
        const seenLatestIds = new Set<string>();
        const incoming: MediaItem[] = [];
        const pushUnique = (rawList: unknown) => {
          if (!Array.isArray(rawList)) return;
          for (const rawItem of rawList as MediaItem[]) {
            if (!rawItem?.id || seenLatestIds.has(rawItem.id)) continue;
            seenLatestIds.add(rawItem.id);
            incoming.push(annotateWebItemAuthenticity(rawItem));
          }
        };
        pushUnique(data?.items);
        if (incoming.length < 16) {
          const extraParams = new URLSearchParams(params);
          extraParams.set('q', 'latest bangla natok 2026 full drama new hindi dubbed full movie hd');
          const extraRes = await fetchApiWithEdgeFallback(`/api/yt?${extraParams.toString()}`).catch(() => null);
          if (extraRes?.ok) {
            const extraData = await extraRes.json().catch(() => null);
            pushUnique(extraData?.items);
          }
        }
        const completedAt = Date.now();
        lastLatestMoviesFetchAtRef.current = completedAt;
        writeLastLatestMoviesFetchAt(completedAt);
        setLastLatestMoviesFetchedAt(completedAt);
        collectLatestMoviesForAutoShift(incoming);
        const topToVerify = incoming.filter((it) => isLatestMovieOrNatok(it)).slice(0, 4);
        void (async () => {
          for (const item of topToVerify) {
            await verifyMovieCardWeb(item, false);
          }
        })();
      } catch {
        // Keep previously discovered latest movies cleanly
      } finally {
        latestMoviesFetchInFlightRef.current = false;
        setIsLoadingLatestMovies(false);
      }
    },
    [
      collectLatestMoviesForAutoShift,
      fetchApiWithEdgeFallback,
      language,
      safety.countryFilter,
      safety.islamicMode,
      safety.kidsZone,
      safety.safe18Plus,
      verifyMovieCardWeb,
    ],
  );

  // Foreground-only Smart Refresh for the Latest Movies tab:
  // Periodically triggers ONLY when the app is visible/active in the foreground and the
  // timestamped last-fetch check confirms the cooldown window has elapsed.
  useEffect(() => {
    if (activeTab !== LATEST_MOVIES) return;
    if (typeof document === 'undefined' || typeof window === 'undefined') return;

    const triggerSmartRefreshIfStale = () => {
      if (document.visibilityState !== 'visible') return;
      if (latestMoviesFetchInFlightRef.current) return;
      const elapsed = Date.now() - (lastLatestMoviesFetchAtRef.current || 0);
      if (
        lastLatestMoviesFetchAtRef.current === 0 ||
        elapsed >= LATEST_MOVIES_SMART_REFRESH_COOLDOWN_MS
      ) {
        void loadLatestMoviesCatalog(true, { requireForeground: true });
      }
    };

    // Immediate foreground check when entering the Latest Movies tab
    triggerSmartRefreshIfStale();

    const intervalId = window.setInterval(
      triggerSmartRefreshIfStale,
      LATEST_MOVIES_SMART_REFRESH_TICK_MS,
    );
    const onVisibilityChange = () => {
      if (document.visibilityState === 'visible') {
        triggerSmartRefreshIfStale();
      }
    };
    const onWindowFocus = () => {
      triggerSmartRefreshIfStale();
    };

    document.addEventListener('visibilitychange', onVisibilityChange);
    window.addEventListener('focus', onWindowFocus);
    return () => {
      window.clearInterval(intervalId);
      document.removeEventListener('visibilitychange', onVisibilityChange);
      window.removeEventListener('focus', onWindowFocus);
    };
  }, [activeTab, loadLatestMoviesCatalog]);

  const latestMoviesFeed = useMemo(() => {
    void discoveredMoviesVersion;
    const nowMs = Date.now();
    const maxAgeDays =
      latestMoviesFilterWindow === 'DAYS_7'
        ? 7
        : latestMoviesFilterWindow === 'DAYS_30'
          ? 30
          : LATEST_UPLOAD_CUTOFF_DAYS_DEFAULT;

    const allDiscovered = Array.from(discoveredLatestMoviesRef.current.values());
    const timestampFiltered = allDiscovered.filter((item) => {
      if (!isMarkedLatestByTimestamp(item, maxAgeDays, nowMs)) return false;
      if (latestMoviesFilterWindow === 'VERIFIED_ONLY') {
        return movieVerifications[item.id]?.verdict === 'VERIFIED_REAL';
      }
      return true;
    });

    const chosen =
      timestampFiltered.length > 0 || latestMoviesFilterWindow === 'VERIFIED_ONLY'
        ? timestampFiltered
        : allDiscovered;

    return [...chosen].sort((a, b) => {
      const aVer = movieVerifications[a.id];
      const bVer = movieVerifications[b.id];
      const aFakeChannel =
        aVer?.channelReputation?.status === 'FAKE_UPLOADER_CHANNEL' ||
        getChannelTrustReputation(a.channel)?.status === 'FAKE_UPLOADER_CHANNEL';
      const bFakeChannel =
        bVer?.channelReputation?.status === 'FAKE_UPLOADER_CHANNEL' ||
        getChannelTrustReputation(b.channel)?.status === 'FAKE_UPLOADER_CHANNEL';
      const aTier =
        aVer?.verdict === 'VERIFIED_REAL' && !aFakeChannel
          ? 2
          : aVer?.verdict === 'NON_VERIFIED_FAKE' || aFakeChannel
            ? 0
            : 1;
      const bTier =
        bVer?.verdict === 'VERIFIED_REAL' && !bFakeChannel
          ? 2
          : bVer?.verdict === 'NON_VERIFIED_FAKE' || bFakeChannel
            ? 0
            : 1;
      if (bTier !== aTier) return bTier - aTier;
      const tsDiff = (b.uploadedTimestamp || 0) - (a.uploadedTimestamp || 0);
      if (tsDiff !== 0) return tsDiff;
      return (b.authenticityScore || 0) - (a.authenticityScore || 0);
    });
  }, [discoveredMoviesVersion, latestMoviesFilterWindow, movieVerifications]);

  useEffect(() => {
    saveAppLanguage(language);
    if (typeof document !== 'undefined') {
      document.documentElement.lang = language;
      document.documentElement.dir = isRtlLanguage(language) ? 'rtl' : 'ltr';
    }
  }, [language]);

  const [searchQuery, setSearchQuery] = useState('');
  const [submittedSearchQuery, setSubmittedSearchQuery] = useState('');
  const [searchCorrectedQuery, setSearchCorrectedQuery] = useState('');
  const [searchOriginalQuery, setSearchOriginalQuery] = useState('');
  const [searchSuggestions, setSearchSuggestions] = useState<string[]>([]);
  const [liveSuggestions, setLiveSuggestions] = useState<string[]>(() =>
    getCountryTrendingSuggestions(loadSafetySettings().countryFilter, loadSafetySettings()),
  );
  const [searchBoxFocused, setSearchBoxFocused] = useState(false);
  const searchBoxWrapRef = useRef<HTMLDivElement | null>(null);
  const liveSuggestAbortRef = useRef<AbortController | null>(null);
  const [isVoiceListening, setIsVoiceListening] = useState(false);
  const voiceRecRef = useRef<{ stop?: () => void; abort?: () => void } | null>(null);
  const relatedAbortRef = useRef<AbortController | null>(null);
  const activePlayVideoIdRef = useRef<string>('');
  const [isSearchActive, setIsSearchActive] = useState(false);
  const [fullScreenAiOpen, setFullScreenAiOpen] = useState(false);
  const [fullScreenAiInitialPrompt, setFullScreenAiInitialPrompt] = useState('');
  const [durationFilter, setDurationFilter] = useState<DurationFilter>('ALL');
  const [searchSort, setSearchSort] = useState<SearchSortOption>('MOST_RELEVANT');

  // 5-Worker Silent Background Bootstrap & CDN Warmup on App Launch / Install:
  // Pre-loads YouTube Player API, warms up CDN/Edge API mirrors, hydrates 72h forensic cache,
  // and readies AI providers so videos start instantly and downloads run in Turbo Mode.
  useEffect(() => {
    try {
      loadUserAiMemory('guest_local');
      loadPersistedAiChat('guest_local');
      loadAllCachedMovieVerifications();
    } catch {
      // ignore storage errors
    }
    const ctrl = new AbortController();
    void Promise.allSettled([
      // Worker 1: Preload YouTube IFrame API immediately for instant video activation
      ensureYouTubeIframeApi(),
      // Worker 2: Warm up CDN & Edge API health mirror pool
      fetchApiWithEdgeFallback('/api/yt?action=health', { signal: ctrl.signal }),
      // Worker 3: Warm up Free AI provider rotation kernel
      fetchApiWithEdgeFallback('/api/yt?action=ai_providers', { signal: ctrl.signal }),
    ]);
    return () => ctrl.abort();
  }, [fetchApiWithEdgeFallback]);

  const activeFilterCount = useMemo(() => {
    let count = 0;
    if (durationFilter !== 'ALL') count++;
    if (searchSort !== 'MOST_RELEVANT') count++;
    if (safety.verifiedOnly) count++;
    if ((safety.countryFilter || 'ALL') !== 'ALL') count++;
    return count;
  }, [durationFilter, searchSort, safety.verifiedOnly, safety.countryFilter]);

  useEffect(() => {
    if (!searchBoxFocused) return;
    const handleOutside = (ev: MouseEvent) => {
      if (searchBoxWrapRef.current && !searchBoxWrapRef.current.contains(ev.target as Node)) {
        setSearchBoxFocused(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, [searchBoxFocused]);

  useEffect(() => {
    const activeCountry: CountryFilter = safety.countryFilter || 'ALL';
    const trimmed = searchQuery.trim();
    const localDefaults = getCountryTrendingSuggestions(activeCountry, safety);
    if (!trimmed) {
      setLiveSuggestions(localDefaults);
    }
    if (!searchBoxFocused && !trimmed) return;

    const timer = window.setTimeout(async () => {
      liveSuggestAbortRef.current?.abort();
      const ctrl = new AbortController();
      liveSuggestAbortRef.current = ctrl;
      try {
        const params = new URLSearchParams({
          action: 'suggest',
          q: trimmed,
          countryFilter: activeCountry,
          gl: activeCountry === 'ALL' ? 'BD' : activeCountry,
          hl: language,
          isIslamic: safety.islamicMode ? '1' : '0',
          isKidsSafe: safety.kidsZone ? '1' : '0',
        });
        const res = await fetchApiWithEdgeFallback(`/api/yt?${params.toString()}`, {
          signal: ctrl.signal,
        });
        if (!res.ok) return;
        const json = await res.json().catch(() => ({}));
        const rawList = Array.isArray(json?.suggestions)
          ? (json.suggestions as unknown[]).filter(
              (item): item is string => typeof item === 'string' && item.trim().length > 0,
            )
          : [];
        const filtered = rawList.filter(
          (item) => !matchesCrossCountryBleed(item, activeCountry, trimmed),
        );
        const smart = rankSmartSuggestions(
          trimmed,
          batch3FeedPrefs.searchHistory || [],
          filtered.length > 0 ? filtered : localDefaults,
          8,
        ).map((x) => x.text);
        if (smart.length > 0) {
          setLiveSuggestions(smart);
        } else if (!trimmed) {
          setLiveSuggestions(localDefaults);
        }
      } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') return;
        const fallbackSmart = rankSmartSuggestions(
          trimmed,
          batch3FeedPrefs.searchHistory || [],
          localDefaults,
          8,
        ).map((x) => x.text);
        setLiveSuggestions(fallbackSmart.length > 0 ? fallbackSmart : localDefaults);
      }
    }, trimmed ? 160 : 60);

    return () => {
      window.clearTimeout(timer);
      liveSuggestAbortRef.current?.abort();
    };
  }, [
    searchQuery,
    searchBoxFocused,
    safety.countryFilter,
    safety.islamicMode,
    safety.kidsZone,
    language,
    batch3FeedPrefs.searchHistory,
    fetchApiWithEdgeFallback,
  ]);

  const [rawFeed, setRawFeed] = useState<MediaItem[]>([]);
  const rawFeedRef = useRef<MediaItem[]>([]);
  const [isLoadingFeed, setIsLoadingFeed] = useState(true);
  const [isLoadingMoreFeed, setIsLoadingMoreFeed] = useState(false);
  const [feedHasMore, setFeedHasMore] = useState<boolean>(true);
  const [feedContinuation, setFeedContinuation] = useState<string>('');
  const [feedSessionId, setFeedSessionId] = useState<number>(0);
  const [unlistedDirectItem, setUnlistedDirectItem] = useState<MediaItem | null>(null);
  const feedSentinelControllerRef = useRef<FeedSentinelController | null>(null);
  const [mirrorProbeStatus, setMirrorProbeStatus] = useState<MirrorProbeStatus>(
    DEFAULT_MIRROR_PROBE_STATUS,
  );
  const [feedError, setFeedError] = useState<string | null>(null);
  const feedPaginationRef = useRef<{
    sessionId: number;
    zoneId: string;
    topicLock: string;
    safetySnapshot: SafetySettings;
    isSearch: boolean;
    seed: number;
    lastGlobalSeed: number;
    page: number;
    continuation: string;
    hasMore: boolean;
    isLoadingInitial: boolean;
    isLoadingMore: boolean;
    consecutiveEmptyLoads: number;
    seenIds: Set<string>;
    recentRefreshSeenIds: Set<string>;
    recentGlobalSeenIds: Set<string>;
    recentZoneSeenIds: Map<string, Set<string>>;
    recentZoneSeeds: Map<string, number[]>;
    zoneVisitCounts: Map<string, number>;
    relatedAnchorCursor: number;
    baseParams: URLSearchParams | null;
    initialAbort: AbortController | null;
    loadMoreAbort: AbortController | null;
  }>({
    sessionId: 0,
    zoneId: 'explore',
    topicLock: '',
    safetySnapshot: safety,
    isSearch: false,
    seed: 0,
    lastGlobalSeed: 0,
    page: 0,
    continuation: '',
    hasMore: true,
    isLoadingInitial: false,
    isLoadingMore: false,
    consecutiveEmptyLoads: 0,
    seenIds: new Set<string>(),
    recentRefreshSeenIds: new Set<string>(),
    recentGlobalSeenIds: new Set<string>(),
    recentZoneSeenIds: new Map<string, Set<string>>(),
    recentZoneSeeds: new Map<string, number[]>(),
    zoneVisitCounts: new Map<string, number>(),
    relatedAnchorCursor: 0,
    baseParams: null,
    initialAbort: null,
    loadMoreAbort: null,
  });
  const loadMoreFeedRef = useRef<
    (options?: { expectedSessionId?: number; expectedPage?: number; manual?: boolean }) => Promise<void>
  >(async () => {});
  const getFeedSentinelController = useCallback(() => {
    if (!feedSentinelControllerRef.current) {
      feedSentinelControllerRef.current = new FeedSentinelController({
        onTriggerLoad: ({ expectedSessionId, expectedPage }) =>
          loadMoreFeedRef.current({ expectedSessionId, expectedPage }),
        rootMarginPx: 420,
        debounceMs: 150,
        postLoadCheckDelayMs: 180,
        zoneSwitchSettleMs: 280,
        minAutoTriggerIntervalMs: 300,
      });
    }
    return feedSentinelControllerRef.current;
  }, []);
  const setFeedSentinelRef = useCallback(
    (node: HTMLDivElement | null) => {
      getFeedSentinelController().attachSentinel(node);
    },
    [getFeedSentinelController],
  );

  const [currentMedia, setCurrentMedia] = useState<MediaItem | null>(null);
  const [playbackMode, setPlaybackMode] = useState<PlaybackMode>('MP4');
  const [sponsorSegments, setSponsorSegments] = useState<SponsorSegment[]>([]);
  const [isMiniPlayer, setIsMiniPlayer] = useState(false);
  const [isScrollFloatingMini, setIsScrollFloatingMini] = useState(false);
  const [reservedPlayerHeight, setReservedPlayerHeight] = useState(0);
  const [batch7Prefs, setBatch7Prefs] = useState<Batch7AudioPrefs>(() => loadBatch7Prefs());
  const batch7PrefsRef = useRef<Batch7AudioPrefs>(batch7Prefs);
  useEffect(() => {
    batch7PrefsRef.current = batch7Prefs;
  }, [batch7Prefs]);
  const localObjectUrlRef = useRef<string | null>(null);
  const [duplicateQueuePrompt, setDuplicateQueuePrompt] = useState<MediaItem | null>(null);
  const [upNextQueue, setUpNextQueue] = useState<MediaItem[]>(() =>
    loadBatch7Prefs().autoRestoreQueue ? loadPersistedQueue() : [],
  );
  useEffect(() => {
    setBatch9Prefs((prev) => recordQueueTimestamps(prev, upNextQueue));
  }, [upNextQueue]);
  const upNextQueueRef = useRef<MediaItem[]>(upNextQueue);
  useEffect(() => {
    upNextQueueRef.current = upNextQueue;
    if (batch7Prefs.autoRestoreQueue) {
      savePersistedQueue(upNextQueue);
    }
  }, [upNextQueue, batch7Prefs.autoRestoreQueue]);
  const [watchHistory, setWatchHistory] = useState<WatchHistoryEntry[]>(() => loadWatchHistory());
  const [downloadQueue, setDownloadQueue] = useState<DownloadQueueTask[]>([]);
  const downloadQueueRef = useRef<DownloadQueueTask[]>([]);
  const activeDownloadTasksRef = useRef<Set<string>>(new Set());
  const downloadControllersRef = useRef<Map<string, WebDownloadControlSignal>>(new Map());
  const downloadSessionsRef = useRef<Map<string, ResumableRangeSession>>(new Map());
  const lastPersistedBytesRef = useRef<Map<string, number>>(new Map());
  const [sleepTimerRemainingSec, setSleepTimerRemainingSec] = useState<number | null>(null);
  const [sleepTimerEndOfVideo, setSleepTimerEndOfVideo] = useState(false);
  const [sleepPauseNonce, setSleepPauseNonce] = useState(0);
  const sleepTimerEndOfVideoRef = useRef(false);
  sleepTimerEndOfVideoRef.current = sleepTimerEndOfVideo;
  const [offlineRecords, setOfflineRecords] = useState<OfflineMediaRecord[]>([]);
  const [offlineFilter, setOfflineFilter] = useState<'ALL' | 'VIDEO' | 'AUDIO'>('ALL');
  const [offlineSelectionMode, setOfflineSelectionMode] = useState(false);
  const [selectedOfflineIds, setSelectedOfflineIds] = useState<Set<string>>(() => new Set());
  const [isDeletingOfflineBatch, setIsDeletingOfflineBatch] = useState(false);
  const [storageInfo, setStorageInfo] = useState<StorageEstimateInfo | null>(null);
  const [isExportingBackup, setIsExportingBackup] = useState(false);
  const [shuffleOffline, setShuffleOffline] = useState(false);

  const [statusBanner, setStatusBanner] = useState<string | null>(null);
  const [downloadProgress, setDownloadProgress] = useState<{
    label: string;
    percent: number | null;
    receivedBytes: number;
    totalBytes: number;
    chunkIndex: number;
    totalChunks: number;
    speedBytesPerSec: number;
    indeterminate: boolean;
  } | null>(null);
  const [lastDownloadedItem, setLastDownloadedItem] = useState<MediaItem | null>(null);
  const [retryDownloadRequest, setRetryDownloadRequest] = useState<{
    item: MediaItem;
    format: 'mp4' | 'mp3';
  } | null>(null);
  const [addToPlaylistTarget, setAddToPlaylistTarget] = useState<MediaItem | null>(null);
  const [newPlaylistDraft, setNewPlaylistDraft] = useState('');
  const [autoDub, setAutoDub] = useState<AutoDubState>(DEFAULT_DUB);
  const [bgPlayback, setBgPlayback] = useState<BackgroundPlaybackState>(DEFAULT_BG_AUDIO);
  const [welcomeDismissed, setWelcomeDismissed] = useState(
    () => window.localStorage.getItem('tricka4if_welcome_dismissed') === '1',
  );
  const [announcementDismissed, setAnnouncementDismissed] = useState(false);
  const [adminConfig, setAdminConfig] = useState<FirebaseAdminConfig>(() => loadLocalAdminConfig());
  useEffect(() => {
    if (!adminConfig.isSyncedFromFirebase) return;
    const synced = saveCloudflareEdgeConfig({
      enabled: Boolean(adminConfig.cloudflareEnabled),
      workerUrl: adminConfig.cloudflareWorkerUrl || '',
      backupWorkerUrls: adminConfig.cloudflareBackupWorkerUrls || [],
    });
    setCloudflareConfig(synced);
  }, [
    adminConfig.isSyncedFromFirebase,
    adminConfig.cloudflareEnabled,
    adminConfig.cloudflareWorkerUrl,
    (adminConfig.cloudflareBackupWorkerUrls || []).join('|'),
  ]);
  const [webBanStatus, setWebBanStatus] = useState<WebClientBanStatus | null>(null);
  const [banCheckVersion, setBanCheckVersion] = useState(0);
  const [activationState, setActivationState] = useState<ActivationAccessState>(() =>
    getInitialWebActivationState(),
  );
  const [activationCheckTick, setActivationCheckTick] = useState(0);
  const [showHiddenController, setShowHiddenController] = useState(false);
  const [controllerTab, setControllerTab] = useState<
    'health' | 'ai' | 'platforms' | 'backups' | 'brand' | 'features' | 'push' | 'access' | 'security'
  >('health');
  const [adminSidebarOpen, setAdminSidebarOpen] = useState(false);
  const [adminLoginLogs, setAdminLoginLogs] = useState<AdminLoginAttemptRecord[]>([]);
  const [adminBanRecords, setAdminBanRecords] = useState<BannedClientRecord[]>([]);
  const [adminSession, setAdminSession] = useState<MasterAdminSession | null>(() =>
    loadStoredMasterAdminSession(),
  );
  const [isPublishingAdmin, setIsPublishingAdmin] = useState(false);
  const [controllerUnlocked, setControllerUnlocked] = useState(false);
  const [controllerStatus, setControllerStatus] = useState('');
  const [showEmailAdminAuth, setShowEmailAdminAuth] = useState(false);
  const [adminEmailInput, setAdminEmailInput] = useState('');
  const [adminPasswordInput, setAdminPasswordInput] = useState('');
  const [isSyncingAdmin, setIsSyncingAdmin] = useState(false);
  const [showAdminJsonImport, setShowAdminJsonImport] = useState(false);
  const [adminJsonDraft, setAdminJsonDraft] = useState('');
  const [maintTapCount, setMaintTapCount] = useState(0);
  const logoTapCountRef = useRef(0);
  const lastLogoTapMsRef = useRef(0);
  const handleBrandLogoSecretTap = useCallback(() => {
    const now = Date.now();
    if (now - lastLogoTapMsRef.current > 2500) {
      logoTapCountRef.current = 0;
    }
    lastLogoTapMsRef.current = now;
    logoTapCountRef.current += 1;
    if (logoTapCountRef.current >= 5) {
      logoTapCountRef.current = 0;
      setShowHiddenController(true);
    }
  }, []);
  const [appUpdate, setAppUpdate] = useState<AppUpdateState>(() => ({
    currentVersion: CURRENT_APP_VERSION,
    currentVersionCode: CURRENT_VERSION_CODE,
    isChecking: false,
    isUpdateAvailable: false,
    manifest: null,
    statusMessage: null,
    errorMessage: null,
    bannerDismissed: false,
    lastCheckedAtMs: getLastUpdateCheckTime() || null,
    checkSource: null,
  }));
  const [tamperBreach, setTamperBreach] = useState<TamperCheckResult | null>(null);
  const preferredPlatform = useMemo(() => detectPreferredInstallerPlatform(), []);

  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const customLogoInputRef = useRef<HTMLInputElement | null>(null);
  const bgAudioRef = useRef<HTMLAudioElement | null>(null);
  const bgAudioEngineRef = useRef<'none' | 'html5' | 'yt_fallback'>('none');
  const ytBgHostRef = useRef<HTMLDivElement | null>(null);
  const ytBgPlayerRef = useRef<{
    getCurrentTime?: () => number;
    getDuration?: () => number;
    getPlayerState?: () => number;
    seekTo?: (sec: number, allowSeekAhead: boolean) => void;
    setPlaybackRate?: (rate: number) => void;
    setVolume?: (vol: number) => void;
    mute?: () => void;
    unMute?: () => void;
    playVideo?: () => void;
    pauseVideo?: () => void;
    getIframe?: () => HTMLIFrameElement | null;
    destroy?: () => void;
  } | null>(null);
  const bgStreamSessionRef = useRef<number>(0);
  const bgPrefetchAbortRef = useRef<AbortController | null>(null);
  const bgPreloadBlobUrlRef = useRef<string | null>(null);
  const bgKeepPlayerOpenRef = useRef<boolean>(false);
  const ytBgPollTimerRef = useRef<number | null>(null);
  const bgCandidateUrlsRef = useRef<string[]>([]);
  const bgCandidateIdxRef = useRef<number>(0);
  const bgPendingSeekSecRef = useRef<number>(0);
  const bgActiveItemRef = useRef<MediaItem | null>(null);
  const bgUserPausedRef = useRef<boolean>(false);
  const lastBgAutoResumeMsRef = useRef<number>(0);
  const bgHiddenAutoResumeCountRef = useRef<number>(0);
  const lastMediaSessionSyncMsRef = useRef<number>(0);
  const bgCurrentTimeSecRef = useRef<number>(0);
  const bgDurationSecRef = useRef<number>(0);
  const lastBgUiTimeSyncMsRef = useRef<number>(0);
  const lastBgUiSecRef = useRef<number>(-1);
  const streamCacheRef = useRef<Map<string, { at: number; data: Record<string, unknown> }>>(new Map());
  const inflightStreamRef = useRef<Map<string, Promise<Record<string, unknown>>>>(new Map());
  const playerAnchorRef = useRef<HTMLDivElement | null>(null);
  const blobUrlsRef = useRef<string[]>([]);
  const lastBanCheckMsRef = useRef<number>(0);
  const appliedRemoteDefaultsRef = useRef<boolean>(false);
  const userSwitchedZoneRef = useRef<boolean>(false);
  const prevTopicLockRef = useRef<string>(customTopicLock);
  const safetyLockedCategoryRef = useRef<string>(safety.lockedCategoryId || '');
  safetyLockedCategoryRef.current = safety.lockedCategoryId || '';
  const handleNextRef = useRef<() => void>(() => {});
  const handlePrevBgRef = useRef<() => void>(() => {});
  const bgEndedHandlerRef = useRef<() => void>(() => {});

  const triggerTamperProtection = useCallback((result: TamperCheckResult) => {
    purgeSensitiveAppState();
    setCurrentMedia(null);
    setRawFeed([]);
    setUpNextQueue([]);
    setPlaylists([]);
    setOfflineRecords([]);
    setSafety(DEFAULT_SAFETY);
    setAiConfig(DEFAULT_AI_CONFIG);
    setTamperBreach(result);
    void verifyIntegrityWithBackend(
      resolveEdgeApiBase('', loadCloudflareEdgeConfig()),
      result,
    );
    window.setTimeout(() => {
      throw new Error(`SECURITY_TAMPER_DETECTED:${result.signature || 'INTEGRITY_BREACH'}`);
    }, 0);
  }, []);

  useEffect(() => {
    const runIntegrityCheck = () => {
      const check = detectTamperingSignatures();
      if (check.tampered) {
        triggerTamperProtection(check);
      }
    };
    runIntegrityCheck();
    const intervalId = window.setInterval(runIntegrityCheck, 15000);
    const onVisChange = () => {
      if (document.visibilityState === 'visible') runIntegrityCheck();
    };
    document.addEventListener('visibilitychange', onVisChange);
    return () => {
      window.clearInterval(intervalId);
      document.removeEventListener('visibilitychange', onVisChange);
    };
  }, [triggerTamperProtection]);

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', safety.themeMode);
    saveSafetySettings(safety);
  }, [safety]);

  useEffect(() => {
    savePlaylists(playlists);
  }, [playlists]);

  useEffect(() => {
    saveAiConfig(aiConfig);
  }, [aiConfig]);

  useEffect(() => {
    saveTopicLock(customTopicLock);
    if (prevTopicLockRef.current === customTopicLock) return;
    prevTopicLockRef.current = customTopicLock;
    const timer = window.setTimeout(() => {
      const targetZone = safetyLockedCategoryRef.current.trim() || activeZoneId;
      void loadZoneFeedRef.current(targetZone);
    }, 450);
    return () => window.clearTimeout(timer);
  }, [customTopicLock, activeZoneId]);

  useEffect(() => {
    applyAdminBrandingToDocument(adminConfig);
  }, [adminConfig]);

  useEffect(() => {
    if (activeTab === 'QUEUE' && !adminConfig.features.queue) {
      setActiveTab('EXPLORE');
    } else if (activeTab === 'OFFLINE' && !adminConfig.features.offlineLibrary) {
      setActiveTab('EXPLORE');
    }
  }, [activeTab, adminConfig.features.queue, adminConfig.features.offlineLibrary]);

  useEffect(() => {
    let active = true;
    const runBanCheck = () => {
      lastBanCheckMsRef.current = Date.now();
      checkCurrentWebClientBan(apiBase)
        .then((st) => {
          if (active) setWebBanStatus(st);
        })
        .catch(() => undefined);
    };
    runBanCheck();
    const onFocusOrVisible = () => {
      if (document.visibilityState !== 'hidden' && Date.now() - lastBanCheckMsRef.current > 120_000) {
        runBanCheck();
      }
    };
    document.addEventListener('visibilitychange', onFocusOrVisible);
    window.addEventListener('focus', onFocusOrVisible);
    return () => {
      active = false;
      document.removeEventListener('visibilitychange', onFocusOrVisible);
      window.removeEventListener('focus', onFocusOrVisible);
    };
  }, [apiBase, banCheckVersion]);

  useEffect(() => {
    const keepAwake = Boolean(bgPlayback.isActive && bgPlayback.isPlaying);
    window.venomElectron?.setAudioKeepAwake?.(keepAwake).catch(() => undefined);
    return () => {
      window.venomElectron?.setAudioKeepAwake?.(false).catch(() => undefined);
    };
  }, [bgPlayback.isActive, bgPlayback.isPlaying]);

  useEffect(() => {
    if (!showHiddenController || !controllerUnlocked || !adminSession?.emailVerified) return;
    let active = true;
    Promise.all([
      fetchAdminLoginAttempts(30).catch(() => [] as AdminLoginAttemptRecord[]),
      fetchBannedClients().catch(() => [] as BannedClientRecord[]),
    ]).then(([logs, bans]) => {
      if (!active) return;
      setAdminLoginLogs(logs);
      setAdminBanRecords(bans);
    });
    return () => {
      active = false;
    };
  }, [showHiddenController, controllerUnlocked, adminSession?.emailVerified, banCheckVersion]);

  useEffect(() => {
    const unsubscribe = subscribeAdminAuthState((session) => {
      setAdminSession(session);
      if (!session?.emailVerified) {
        setControllerUnlocked(false);
      }
    });
    const hadRedirectPending = consumeAdminRedirectPending();
    if (hadRedirectPending) {
      setShowHiddenController(true);
    }
    completeGoogleRedirectSignIn(apiBase)
      .then((redirectSession) => {
        if (redirectSession) {
          setWebBanStatus(null);
          setAdminSession(redirectSession);
          setControllerUnlocked(true);
          setShowHiddenController(true);
          setActivationState({
            status: 'allowed',
            reason: 'ADMIN_VERIFIED',
            code: '',
            expiresAtMs: 0,
          });
          setControllerStatus(`Verified Master Admin Google Sign-In (${redirectSession.email}).`);
        } else if (hadRedirectPending) {
          setControllerStatus('Google Sign-In returned without completing. Please tap Sign In again.');
        }
      })
      .catch((err) => {
        if (hadRedirectPending) {
          setShowHiddenController(true);
        }
        setControllerStatus(err instanceof Error ? err.message : 'Google Sign-In failed.');
      });
    return () => unsubscribe();
  }, [apiBase]);

  useEffect(() => {
    if (!adminSession?.emailVerified) {
      setControllerUnlocked(false);
      return;
    }
    let active = true;
    verifyCurrentSessionWithFirebase()
      .then((ok) => {
        if (active) setControllerUnlocked(ok);
      })
      .catch(() => {
        if (active) setControllerUnlocked(false);
      });
    return () => {
      active = false;
    };
  }, [adminSession]);

  useEffect(() => {
    let lock: { release: () => Promise<void> } | null = null;
    if (safety.sleepGuard && 'wakeLock' in navigator) {
      (
        navigator as unknown as {
          wakeLock: { request: (t: string) => Promise<{ release: () => Promise<void> }> };
        }
      ).wakeLock
        .request('screen')
        .then((l) => {
          lock = l;
        })
        .catch(() => undefined);
    }
    return () => {
      lock?.release().catch(() => undefined);
    };
  }, [safety.sleepGuard]);

  const refreshOfflineLibrary = async () => {
    const [items, estimate] = await Promise.all([getAllOfflineMedia(), getStorageEstimate()]);
    setOfflineRecords(items);
    setStorageInfo(estimate);
  };

  const applyVersionCheckOutcome = useCallback((outcome: VersionCheckOutcome, manual: boolean) => {
    const commitUpdate = () => {
      const manifest = outcome.manifest;
      if (!outcome.ok || !manifest) {
        setAppUpdate((prev) => ({
          ...prev,
          isChecking: false,
          errorMessage: manual
            ? outcome.error || 'Could not reach official update server right now.'
            : prev.errorMessage,
        }));
        return;
      }
      const dismissedVer = getDismissedUpdateVersion();
      const shouldHideBanner = !manual && !manifest.mandatory && dismissedVer === manifest.version;
      setAppUpdate((prev) => ({
        ...prev,
        isChecking: false,
        isUpdateAvailable: outcome.isUpdateAvailable,
        manifest,
        errorMessage: null,
        bannerDismissed: manual ? false : shouldHideBanner,
        lastCheckedAtMs: outcome.checkedAtMs,
        checkSource: outcome.trigger,
        statusMessage: outcome.isUpdateAvailable
          ? `Update v${manifest.version} is available!`
          : `Up to date (v${CURRENT_APP_VERSION}).`,
      }));
      if (manual) {
        saveDismissedUpdateVersion(null);
        setStatusBanner(
          outcome.isUpdateAvailable
            ? `New version v${manifest.version} available — download APK or EXE now.`
            : `You are running the latest version (v${CURRENT_APP_VERSION}).`,
        );
      }
    };

    if (manual) {
      commitUpdate();
    } else {
      startTransition(commitUpdate);
    }
  }, []);

  const checkForUpdates = async (manual = false) => {
    setAppUpdate((prev) => ({
      ...prev,
      isChecking: true,
      errorMessage: null,
      bannerDismissed: manual ? false : prev.bannerDismissed,
    }));
    const outcome = await checkAppVersion(apiBase, {
      trigger: manual ? 'manual' : 'periodic',
    });
    applyVersionCheckOutcome(outcome, manual);
  };

  const handleDownloadInstallerUrl = async (url: string) => {
    const clean = (url || '').trim();
    const isAdminCustomExternal =
      clean.startsWith('https://') &&
      !isHiddenUpstreamHostUrl(clean) &&
      (clean === adminConfig.apkDownloadUrl || clean === adminConfig.exeDownloadUrl);
    if (isAdminCustomExternal) {
      window.open(clean, '_blank', 'noopener,noreferrer');
      return;
    }
    const platform = inferInstallerPlatform(clean);
    const platformLabel =
      platform === 'apk'
        ? 'Android APK'
        : platform === 'exe-portable'
          ? 'Windows Portable EXE'
          : 'Windows EXE';

    setLastDownloadedItem(null);
    setRetryDownloadRequest(null);
    setDownloadProgress({
      label: `${platformLabel} • Checking build server`,
      percent: null,
      receivedBytes: 0,
      totalBytes: 0,
      chunkIndex: 0,
      totalChunks: 0,
      speedBytesPerSec: 0,
      indeterminate: true,
    });
    setStatusBanner(`Checking ${platformLabel} build availability…`);

    // 1) Pre-flight build availability check (HEAD against build storage bucket via server)
    const availability = await checkBuildAvailability(apiBase, platform);
    if (!availability.available) {
      setDownloadProgress(null);
      if (availability.busy || availability.status === 'busy') {
        const msg =
          availability.error && /^service busy/i.test(availability.error)
            ? availability.error
            : `Service Busy — ${platformLabel} build server is temporarily overloaded. Please try again in a moment.`;
        setStatusBanner(msg);
      } else {
        const msg =
          availability.error && /^build unavailable/i.test(availability.error)
            ? availability.error
            : `Build Unavailable — ${platformLabel} installer is still being built or not yet published. Please try again shortly.`;
        setStatusBanner(msg);
      }
      return;
    }

    // 2) Download strictly through signed server-side `/api/download/proxy?url=...` endpoint
    const outcome = await probeAndDownloadInstaller(apiBase, clean, {
      preverifiedAvailability: availability,
      onProgress: (p) => {
        if (p.stage === 'verifying') {
          setDownloadProgress({
            label: `${platformLabel} • Verifying build`,
            percent: null,
            receivedBytes: 0,
            totalBytes: 0,
            chunkIndex: 0,
            totalChunks: 0,
            speedBytesPerSec: 0,
            indeterminate: true,
          });
          setStatusBanner(`Verifying ${platformLabel} build availability…`);
          return;
        }
        const pctLabel = p.percent !== null ? `${p.percent}%` : formatBytes(p.receivedBytes);
        const totalSuffix = p.totalBytes > 0 ? ` / ${formatBytes(p.totalBytes)}` : '';
        const speedSuffix = p.speedBytesPerSec > 0 ? ` • ${formatBytes(p.speedBytesPerSec)}/s` : '';
        setDownloadProgress({
          label: `${platformLabel} • ${p.filename}`,
          percent: p.percent,
          receivedBytes: p.receivedBytes,
          totalBytes: p.totalBytes,
          chunkIndex: p.chunkIndex,
          totalChunks: p.totalChunks,
          speedBytesPerSec: p.speedBytesPerSec,
          indeterminate: p.percent === null,
        });
        setStatusBanner(
          p.stage === 'saving'
            ? `Saving ${p.filename} (${formatBytes(p.receivedBytes || p.totalBytes)})…`
            : `Downloading ${platformLabel} ${pctLabel} • ${formatBytes(p.receivedBytes)}${totalSuffix}${speedSuffix}`,
        );
      },
    });

    setDownloadProgress(null);
    if (outcome.ok) {
      const sizeText =
        outcome.sizeBytes && outcome.sizeBytes > 0 ? ` (${formatBytes(outcome.sizeBytes)})` : '';
      setStatusBanner(
        `Downloaded ${outcome.filename || platformLabel}${sizeText} — check your downloads folder.`,
      );
    } else if (outcome.status === 'busy') {
      setStatusBanner(
        outcome.error ||
          `Service Busy — ${platformLabel} build server is temporarily overloaded. Please try again in a moment.`,
      );
    } else {
      setStatusBanner(
        outcome.error ||
          `Build Unavailable — ${platformLabel} installer is temporarily unavailable. Please try again shortly.`,
      );
    }
  };

  const handleExportSingleOffline = async (rec: OfflineMediaRecord) => {
    setStatusBanner(`Exporting "${rec.title.slice(0, 36)}" to device storage…`);
    const result = await exportOfflineMediaItem(rec);
    if (result.ok) {
      setStatusBanner(
        result.method === 'electron'
          ? `Saved "${result.filename}" to your desktop offline folder.`
          : `Exported "${result.filename}" to device storage.`,
      );
    } else if (result.error) {
      setStatusBanner(result.error);
    }
  };

  const handleExportLibraryBackup = async () => {
    if (!offlineRecords.length || isExportingBackup) return;
    setIsExportingBackup(true);
    setStatusBanner(`Streaming ${offlineRecords.length} offline file(s) into compressed ZIP backup…`);
    try {
      const result = await exportAllOfflineMediaAsZip((done, total, title) => {
        if (done < total) {
          setStatusBanner(`Compressing (${done + 1}/${total}): ${title.slice(0, 34)}…`);
        }
      });
      if (result.ok) {
        const sizeLabel =
          result.compressedBytes && result.compressedBytes > 0
            ? `${formatBytes(result.compressedBytes)} ZIP`
            : formatBytes(result.totalBytes);
        setStatusBanner(
          result.filename
            ? `Backed up ${result.exportedCount} file(s) (${sizeLabel}) to ${result.filename}.`
            : `Backed up ${result.exportedCount} file(s) (${sizeLabel}) to device storage!`,
        );
      } else if (result.error) {
        setStatusBanner(result.error);
      }
    } finally {
      setIsExportingBackup(false);
    }
  };

  const updateAdminConfig = useCallback(
    (updater: (prev: FirebaseAdminConfig) => FirebaseAdminConfig) => {
      setAdminConfig((prev) => {
        const next = updater(prev);
        saveLocalAdminConfig(next);
        return next;
      });
    },
    [],
  );

  const syncAdminFromFirebase = useCallback(async (showFeedback = false) => {
    setIsSyncingAdmin(true);
    try {
      const remote = await fetchRemoteFirebaseAdminConfig();
      if (remote) {
        setAdminConfig(remote);
        if (!appliedRemoteDefaultsRef.current && remote.isSyncedFromFirebase) {
          appliedRemoteDefaultsRef.current = true;
          if (
            remote.defaultPlaybackMode === 'MP3' &&
            remote.features.mp3Mode &&
            !activePlayVideoIdRef.current
          ) {
            setPlaybackMode('MP3');
          }
          const defaultZone = remote.defaultZoneId?.trim();
          if (
            defaultZone &&
            defaultZone !== 'explore' &&
            !safetyLockedCategoryRef.current.trim() &&
            !userSwitchedZoneRef.current
          ) {
            void loadZoneFeedRef.current(defaultZone);
          }
        }
        if (showFeedback) {
          setControllerStatus('Synced live configuration from Firebase.');
        }
      } else if (showFeedback) {
        setControllerStatus('No remote Firebase config published yet — using local config.');
      }
    } finally {
      setIsSyncingAdmin(false);
    }
  }, []);

  useEffect(() => {
    const persistedSeen = loadSessionSeenFeedIds();
    if (persistedSeen.size > 0 && feedPaginationRef.current.recentGlobalSeenIds.size === 0) {
      feedPaginationRef.current.recentGlobalSeenIds = persistedSeen;
    }
    const persistedZoneSeen = loadSessionZoneSeenHistory();
    if (persistedZoneSeen.size > 0 && feedPaginationRef.current.recentZoneSeenIds.size === 0) {
      feedPaginationRef.current.recentZoneSeenIds = persistedZoneSeen;
    }
    const persistedSeeds = loadSessionSeedHistory();
    if (persistedSeeds.recentZoneSeeds.size > 0 && feedPaginationRef.current.recentZoneSeeds.size === 0) {
      feedPaginationRef.current.recentZoneSeeds = persistedSeeds.recentZoneSeeds;
    }
    if (persistedSeeds.lastGlobalSeed > 0 && feedPaginationRef.current.lastGlobalSeed === 0) {
      feedPaginationRef.current.lastGlobalSeed = persistedSeeds.lastGlobalSeed;
    }
    refreshOfflineLibrary();
    loadZoneFeed(safety.lockedCategoryId?.trim() || 'explore');
    syncAdminFromFirebase(false);
    const stopPeriodicCheck = startPeriodicVersionCheck({
      apiBase,
      intervalMs: DEFAULT_UPDATE_CHECK_INTERVAL_MS,
      timeoutMs: DEFAULT_REQUEST_TIMEOUT_MS,
      checkOnColdStart: true,
      useWorker: true,
      onResult: (outcome) => applyVersionCheckOutcome(outcome, false),
    });
    return () => {
      stopPeriodicCheck();
      feedSentinelControllerRef.current?.dispose();
      feedSentinelControllerRef.current = null;
      feedPaginationRef.current.initialAbort?.abort();
      feedPaginationRef.current.loadMoreAbort?.abort();
      feedPaginationRef.current.initialAbort = null;
      feedPaginationRef.current.loadMoreAbort = null;
      bgPrefetchAbortRef.current?.abort();
      bgPrefetchAbortRef.current = null;
      if (bgPreloadBlobUrlRef.current) {
        URL.revokeObjectURL(bgPreloadBlobUrlRef.current);
        bgPreloadBlobUrlRef.current = null;
      }
      blobUrlsRef.current.forEach((u) => URL.revokeObjectURL(u));
    };
  }, [apiBase, applyVersionCheckOutcome, syncAdminFromFirebase]);

  const loadZoneFeed = async (
    zoneId: string,
    safetyOverride?: SafetySettings,
    options?: { forceFresh?: boolean },
  ) => {
    const effectiveSafety = safetyOverride ?? safety;
    const lockedId = effectiveSafety.lockedCategoryId?.trim() || '';
    const requestedZone = resolveZoneById(zoneId);

    if (lockedId && requestedZone.id !== resolveZoneById(lockedId).id) {
      const lockedZone = resolveZoneById(lockedId);
      setStatusBanner(`Category Locked to "${lockedZone.label}". Unlock in Zones tab to switch.`);
      setActiveZoneId(lockedZone.id);
      if (!options?.forceFresh && !isSearchActiveRef.current && activeZoneId === lockedZone.id && rawFeed.length > 0) return;
    }

    if (effectiveSafety.islamicMode && requestedZone.id !== 'explore' && !requestedZone.isIslamic) {
      setStatusBanner('Islamic Mode is ON — only Islamic, Waz & Dua Mahfil categories are allowed.');
      return;
    }

    if (effectiveSafety.kidsZone && requestedZone.id !== 'explore' && !requestedZone.isKidsSafe) {
      setStatusBanner('Kids Mode is ON — only Kids-safe categories are allowed.');
      return;
    }

    let effectiveZone = lockedId ? resolveZoneById(lockedId) : requestedZone;
    if (effectiveZone.id === 'explore') {
      if (effectiveSafety.islamicMode) {
        effectiveZone = resolveZoneById('islamic_zone');
      } else if (effectiveSafety.kidsZone) {
        effectiveZone = resolveZoneById('cartoon_zone');
      }
    }

    const isIslamicFlag = Boolean(effectiveSafety.islamicMode || effectiveZone.isIslamic);
    const isKidsSafeFlag = Boolean(effectiveSafety.kidsZone || effectiveZone.isKidsSafe);
    const isSafe18PlusFlag = Boolean(effectiveSafety.safe18Plus);
    const trimmedTopicLock = customTopicLock.trim();
    const effectiveFilterSafety: SafetySettings = {
      ...effectiveSafety,
      islamicMode: isIslamicFlag,
      kidsZone: isKidsSafeFlag,
    };

    const tracker = feedPaginationRef.current;
    tracker.initialAbort?.abort();
    tracker.loadMoreAbort?.abort();
    const controller = new AbortController();
    const sessionId = ++tracker.sessionId;
    getFeedSentinelController().beginTransition(sessionId, 280);

    // Record outgoing feed IDs into BOTH the rolling cross-zone LRU exposure set AND the outgoing
    // zone's history so switching zones or returning to a zone never repeats recent videos.
    const outgoingZoneId = tracker.zoneId || activeZoneId;
    if (rawFeedRef.current.length > 0) {
      const outgoingIds = rawFeedRef.current.map((it) => it?.id).filter((id): id is string => Boolean(id));
      let outgoingZoneHistory = tracker.recentZoneSeenIds.get(outgoingZoneId);
      if (!outgoingZoneHistory) {
        outgoingZoneHistory = new Set<string>();
        tracker.recentZoneSeenIds.set(outgoingZoneId, outgoingZoneHistory);
      }
      tracker.recentGlobalSeenIds = touchRollingSeenSet(
        tracker.recentGlobalSeenIds,
        outgoingIds,
        320,
        240,
      );
      tracker.recentZoneSeenIds.set(
        outgoingZoneId,
        touchRollingSeenSet(outgoingZoneHistory, outgoingIds, 180, 130),
      );
      if (options?.forceFresh) {
        tracker.recentRefreshSeenIds = touchRollingSeenSet(
          tracker.recentRefreshSeenIds,
          outgoingIds,
          160,
          120,
        );
      }
      saveSessionSeenFeedIds(tracker.recentGlobalSeenIds);
      saveSessionZoneSeenHistory(tracker.recentZoneSeenIds);
    }
    if (!options?.forceFresh) {
      tracker.recentRefreshSeenIds.clear();
    }

    const visitCount = (tracker.zoneVisitCounts.get(effectiveZone.id) ?? 0) + 1;
    tracker.zoneVisitCounts.set(effectiveZone.id, visitCount);
    const organicSeed = generateOrganicFeedSeed(
      effectiveZone.id,
      tracker.recentZoneSeeds,
      tracker.lastGlobalSeed,
    );
    tracker.lastGlobalSeed = organicSeed;
    saveSessionSeedHistory(tracker.recentZoneSeeds, tracker.lastGlobalSeed);
    tracker.seed = organicSeed;
    tracker.isSearch = false;
    tracker.zoneId = effectiveZone.id;
    tracker.topicLock = trimmedTopicLock;
    tracker.safetySnapshot = effectiveFilterSafety;
    tracker.initialAbort = controller;
    tracker.loadMoreAbort = null;
    tracker.page = 0;
    tracker.continuation = '';
    tracker.hasMore = true;
    tracker.isLoadingInitial = true;
    tracker.isLoadingMore = false;
    tracker.consecutiveEmptyLoads = 0;
    tracker.seenIds = new Set<string>();
    tracker.relatedAnchorCursor = 0;
    tracker.baseParams = null;

    if (sessionId > 1 && typeof window !== 'undefined' && window.scrollY > 120) {
      window.scrollTo({ top: 0, behavior: 'auto' });
    }

    setFeedSessionId(sessionId);
    setActiveZoneId(effectiveZone.id);
    setIsSearchActive(false);
    setUnlistedDirectItem(null);
    setSubmittedSearchQuery('');
    setSearchCorrectedQuery('');
    setSearchOriginalQuery('');
    setSearchSuggestions([]);
    setRawFeed([]);
    rawFeedRef.current = [];
    setFeedContinuation('');
    setFeedHasMore(true);
    setIsLoadingMoreFeed(false);
    setIsLoadingFeed(true);
    setFeedError(null);
    try {
      const params = new URLSearchParams();
      const effectiveCountry: CountryFilter = effectiveSafety.countryFilter || 'ALL';
      const effectiveGl = effectiveCountry === 'IN' ? 'IN' : 'BD';
      params.set('zoneId', effectiveZone.id);
      params.set('isIslamic', String(isIslamicFlag));
      params.set('isKidsSafe', String(isKidsSafeFlag));
      params.set('safe18Plus', String(isSafe18PlusFlag));
      params.set('countryFilter', effectiveCountry);
      params.set('gl', effectiveGl);
      params.set('hl', language);
      params.set('verifiedOnly', effectiveSafety.verifiedOnly ? '1' : '0');
      params.set('blockFake', effectiveSafety.blockFakeVideos !== false ? '1' : '0');
      params.set('blockTrailers', effectiveSafety.blockTrailers !== false ? '1' : '0');
      params.set('blockRoasting', effectiveSafety.blockRoasting ? '1' : '0');
      params.set('strictCategory', 'true');
      params.set('page', '0');
      const refreshSeedVal = options?.forceFresh
        ? Math.max(1, ((Date.now() ^ organicSeed) >>> 0) % 999983)
        : organicSeed;
      params.set('seed', String(refreshSeedVal));
      if (options?.forceFresh || visitCount > 1 || tracker.recentGlobalSeenIds.size > 0) {
        params.set('refresh', '1');
        params.set('fresh', '1');
      }
      const tabSeenSet = tracker.recentZoneSeenIds.get(effectiveZone.id);
      const excludeParam = buildExcludeIdsParam(
        [tabSeenSet, tracker.recentRefreshSeenIds, tracker.recentGlobalSeenIds],
        MAX_TAB_SEEN_IDS,
      );
      if (excludeParam) {
        params.set('exclude', excludeParam);
      }
      if (trimmedTopicLock) {
        params.set('topicLock', trimmedTopicLock);
      }
      if (effectiveZone.id === 'explore' && !trimmedTopicLock && !isIslamicFlag && !isKidsSafeFlag) {
        params.set('action', 'trending');
        // Keep BD/IN locked explore feeds pure by skipping cross-region channel interest seeds
        if (effectiveCountry === 'ALL') {
          const seededInterests = buildSeededInterestsParam(
            [...effectiveSafety.priorityChannels, currentMedia?.channel],
            organicSeed,
            2,
          );
          if (seededInterests) {
            params.set('interests', seededInterests);
          }
        }
      } else {
        params.set('action', 'search');
        const scopedTopicQuery =
          effectiveZone.id === 'explore' && trimmedTopicLock
            ? [
                trimmedTopicLock,
                isIslamicFlag ? 'islamic waz dua' : '',
                isKidsSafeFlag ? 'kids cartoon' : '',
              ]
                .filter(Boolean)
                .join(' ')
            : trimmedTopicLock
              ? `${effectiveZone.query} ${trimmedTopicLock}`
              : effectiveZone.query;
        params.set('q', scopedTopicQuery);
        if (effectiveZone.id === 'movie_zone') {
          params.set('sort', 'date');
        }
      }
      tracker.baseParams = new URLSearchParams(params.toString());
      const res = await fetchApiWithEdgeFallback(`/api/yt?${params.toString()}`, {
        signal: controller.signal,
      });
      let data = await res.json();
      if (sessionId !== feedPaginationRef.current.sessionId) return;
      let incoming = Array.isArray(data.items)
        ? (data.items as MediaItem[]).map((it) => annotateWebItemAuthenticity(it?.id && (!it.thumbnailUrl || /proxy\.piped|invidious/i.test(it.thumbnailUrl)) ? { ...it, thumbnailUrl: `https://i.ytimg.com/vi/${it.id}/hqdefault.jpg` } : it))
        : [];
      if (incoming.length === 0 && params.has('exclude')) {
        const retryParams = new URLSearchParams(params.toString());
        retryParams.delete('exclude');
        retryParams.set('seed', String(((refreshSeedVal + 7919) % 999983) || 1));
        const retryRes = await fetchApiWithEdgeFallback(`/api/yt?${retryParams.toString()}`, {
          signal: controller.signal,
        });
        if (retryRes.ok) {
          const retryData = await retryRes.json();
          if (sessionId !== feedPaginationRef.current.sessionId) return;
          if (Array.isArray(retryData.items) && retryData.items.length > 0) {
            data = retryData;
            incoming = (retryData.items as MediaItem[]).map((it) => annotateWebItemAuthenticity(it));
          }
        }
      }
      const seen = new Set<string>();
      let strictlyScoped = incoming.filter((it) => {
        if (!it?.id || seen.has(it.id)) return false;
        if (!matchesZoneCategory(it, effectiveZone.id, trimmedTopicLock, effectiveFilterSafety)) {
          return false;
        }
        seen.add(it.id);
        return true;
      });
      if (
        strictlyScoped.length === 0 &&
        incoming.length > 0 &&
        !isIslamicFlag &&
        !isKidsSafeFlag &&
        !trimmedTopicLock &&
        (effectiveZone.id === 'explore' || effectiveZone.id === 'latest')
      ) {
        const relaxedSeen = new Set<string>();
        strictlyScoped = incoming.filter((it) => {
          if (!it?.id || relaxedSeen.has(it.id)) return false;
          relaxedSeen.add(it.id);
          return true;
        });
      }

      // Partition candidates into strictly unseen, cross-zone overlaps, and same-zone repeats so
      // switching zones or refreshing strongly favors genuinely unseen videos.
      const zoneHistory = tracker.recentZoneSeenIds.get(effectiveZone.id);
      const initialPartition = partitionFeedBySeenHistory(strictlyScoped, {
        globalSeen: tracker.recentGlobalSeenIds,
        zoneSeen: zoneHistory,
        refreshSeen: tracker.recentRefreshSeenIds,
      });

      let initialPageIndex = 0;
      let nextCont = typeof data.continuation === 'string' ? data.continuation.trim() : '';
      let nextHasMore = Boolean(data.hasMore ?? true);

      let unseenFresh = [...initialPartition.strictlyUnseen];
      const crossZoneSeen = [...initialPartition.crossZoneOverlap];
      const sameZoneSeen = [...initialPartition.sameZoneRepeat];

      // If switching zones or refreshing overlapped heavily with recently exposed videos,
      // run one fast organic backfill request with a fresh non-colliding randomized seed so the
      // user lands on genuinely fresh content instead of repeats from another zone.
      if (unseenFresh.length < 24 && strictlyScoped.length > 0) {
        try {
          const backfillSeed = generateOrganicFeedSeed(
            `${effectiveZone.id}:backfill`,
            tracker.recentZoneSeeds,
            tracker.lastGlobalSeed,
          );
          tracker.lastGlobalSeed = backfillSeed;
          saveSessionSeedHistory(tracker.recentZoneSeeds, tracker.lastGlobalSeed);
          const backfillParams = new URLSearchParams(params.toString());
          backfillParams.set('page', '1');
          backfillParams.set('seed', String(backfillSeed));
          backfillParams.set('refresh', '1');
          backfillParams.set('fresh', '1');
          const mergedExclude = buildExcludeIdsParam(
            [
              new Set(unseenFresh.map((x) => x.id)),
              tabSeenSet,
              tracker.recentRefreshSeenIds,
              tracker.recentGlobalSeenIds,
            ],
            MAX_TAB_SEEN_IDS,
          );
          if (mergedExclude) backfillParams.set('exclude', mergedExclude);
          backfillParams.delete('continuation');
          const backfillRes = await fetchApiWithEdgeFallback(`/api/yt?${backfillParams.toString()}`, {
            signal: controller.signal,
          });
          if (backfillRes.ok) {
            const backfillData = await backfillRes.json();
            if (sessionId !== feedPaginationRef.current.sessionId) return;
            const backfillItems = Array.isArray(backfillData.items)
              ? (backfillData.items as MediaItem[])
              : [];
            const scopedBackfill = backfillItems.filter((it) => {
              if (!it?.id || seen.has(it.id)) return false;
              if (!matchesZoneCategory(it, effectiveZone.id, trimmedTopicLock, effectiveFilterSafety)) {
                return false;
              }
              seen.add(it.id);
              return true;
            });
            const backfillPartition = partitionFeedBySeenHistory(scopedBackfill, {
              globalSeen: tracker.recentGlobalSeenIds,
              zoneSeen: zoneHistory,
              refreshSeen: tracker.recentRefreshSeenIds,
            });
            if (backfillPartition.strictlyUnseen.length > 0) {
              unseenFresh = [...unseenFresh, ...backfillPartition.strictlyUnseen];
              initialPageIndex = 1;
              const backfillCont =
                typeof backfillData.continuation === 'string'
                  ? backfillData.continuation.trim()
                  : '';
              if (backfillCont) {
                nextCont = backfillCont;
              }
              if (typeof backfillData.hasMore === 'boolean') {
                nextHasMore = nextHasMore || backfillData.hasMore;
              }
            }
            if (backfillPartition.crossZoneOverlap.length > 0) {
              crossZoneSeen.push(...backfillPartition.crossZoneOverlap);
            }
            if (backfillPartition.sameZoneRepeat.length > 0) {
              sameZoneSeen.push(...backfillPartition.sameZoneRepeat);
            }
          }
        } catch (backfillErr: unknown) {
          if (backfillErr instanceof DOMException && backfillErr.name === 'AbortError') throw backfillErr;
          // keep primary page results if backfill fails
        }
      }

      if (sessionId !== feedPaginationRef.current.sessionId) return;

      const isShortsOnlyZone = effectiveZone.id === 'shorts';
      let finalInitialFeed: MediaItem[] = strictlyScoped;
      if (unseenFresh.length > 0 || strictlyScoped.length > 0) {
        const shuffledUnseen = shuffleFeedOrganically(unseenFresh, organicSeed, {
          isShortsOnly: isShortsOnlyZone,
          prioritizeFresh: true,
        });
        if (shuffledUnseen.length >= 6) {
          finalInitialFeed = shuffledUnseen;
        } else if (shuffledUnseen.length > 0) {
          const seamChannels = extractRecentChannelKeys(shuffledUnseen, 3);
          const orderedCrossZone = orderBackfillByLeastRecentlySeen(
            crossZoneSeen,
            tracker.recentGlobalSeenIds,
            organicSeed + 4999,
            {
              recentChannels: seamChannels,
              isShortsOnly: isShortsOnlyZone,
            },
          );
          const combinedWithCross = [...shuffledUnseen, ...orderedCrossZone];
          if (combinedWithCross.length >= 6 || sameZoneSeen.length === 0) {
            finalInitialFeed = combinedWithCross;
          } else {
            const nextSeamChannels = extractRecentChannelKeys(combinedWithCross, 3);
            const orderedSameZone = orderBackfillByLeastRecentlySeen(
              sameZoneSeen,
              tracker.recentGlobalSeenIds,
              organicSeed + 7919,
              {
                recentChannels: nextSeamChannels,
                isShortsOnly: isShortsOnlyZone,
              },
            );
            finalInitialFeed = [...combinedWithCross, ...orderedSameZone];
          }
        } else {
          // Zone pool cycled completely — reset only this zone's history and serve least-recently-seen first
          zoneHistory?.clear();
          tracker.recentRefreshSeenIds.clear();
          const preferredFallback = crossZoneSeen.length >= 6 ? crossZoneSeen : strictlyScoped;
          finalInitialFeed = orderBackfillByLeastRecentlySeen(
            preferredFallback,
            tracker.recentGlobalSeenIds,
            organicSeed + 104729,
            {
              isShortsOnly: isShortsOnlyZone,
            },
          );
        }
      }

      const committedIds = finalInitialFeed
        .map((it) => it?.id)
        .filter((id): id is string => Boolean(id));
      const committedSeen = new Set<string>(committedIds);
      let targetZoneHistory = tracker.recentZoneSeenIds.get(effectiveZone.id);
      if (!targetZoneHistory) {
        targetZoneHistory = new Set<string>();
        tracker.recentZoneSeenIds.set(effectiveZone.id, targetZoneHistory);
      }
      tracker.recentGlobalSeenIds = touchRollingSeenSet(
        tracker.recentGlobalSeenIds,
        committedIds,
        320,
        240,
      );
      tracker.recentZoneSeenIds.set(
        effectiveZone.id,
        touchRollingSeenSet(targetZoneHistory, committedIds, MAX_TAB_SEEN_IDS, MAX_TAB_SEEN_IDS),
      );
      saveSessionSeenFeedIds(tracker.recentGlobalSeenIds);
      saveSessionZoneSeenHistory(tracker.recentZoneSeenIds);

      collectLatestMoviesForAutoShift(finalInitialFeed);
      let committedFeed = finalInitialFeed;
      if (effectiveZone.id === 'movie_zone') {
        const mergedMap = new Map<string, MediaItem>();
        finalInitialFeed.forEach((it) => {
          if (it?.id) mergedMap.set(it.id, it);
        });
        discoveredLatestMoviesRef.current.forEach((it, id) => {
          if (!mergedMap.has(id)) mergedMap.set(id, it);
        });
        committedFeed = Array.from(mergedMap.values()).sort(
          (a, b) => (b.uploadedTimestamp || 0) - (a.uploadedTimestamp || 0),
        );
      }

      tracker.seenIds = committedSeen;
      tracker.continuation = nextCont;
      tracker.page = initialPageIndex;
      tracker.hasMore = nextHasMore;
      tracker.consecutiveEmptyLoads = 0;
      rawFeedRef.current = committedFeed;
      setRawFeed(committedFeed);
      setFeedContinuation(nextCont);
      setFeedHasMore(nextHasMore);

      if (effectiveZone.id === 'movie_zone' && committedFeed.length > 0) {
        const topToVerify = committedFeed.slice(0, 4);
        void (async () => {
          for (const item of topToVerify) {
            if (sessionId !== feedPaginationRef.current.sessionId) break;
            await verifyMovieCardWeb(item, false);
          }
        })();
      }
    } catch (err: unknown) {
      if (err instanceof DOMException && err.name === 'AbortError') return;
      if (sessionId !== feedPaginationRef.current.sessionId) return;
      tracker.hasMore = false;
      setFeedHasMore(false);
      setFeedError('Could not load videos right now. Tap Reload.');
    } finally {
      if (sessionId === feedPaginationRef.current.sessionId) {
        feedPaginationRef.current.isLoadingInitial = false;
        if (feedPaginationRef.current.initialAbort === controller) {
          feedPaginationRef.current.initialAbort = null;
        }
        setIsLoadingFeed(false);
      }
    }
  };

  const loadMoreFeed = useCallback(
    async (options?: { expectedSessionId?: number; expectedPage?: number; manual?: boolean }) => {
      const tracker = feedPaginationRef.current;
      if (
        options?.expectedSessionId !== undefined &&
        options.expectedSessionId !== tracker.sessionId
      ) {
        return;
      }
      if (
        options?.expectedPage !== undefined &&
        options.expectedPage !== tracker.page
      ) {
        return;
      }
      if (tracker.isLoadingInitial || tracker.isLoadingMore || !tracker.hasMore) return;
      if (options?.manual) {
        feedSentinelControllerRef.current?.markManualTrigger();
        tracker.consecutiveEmptyLoads = 0;
      } else if (tracker.consecutiveEmptyLoads >= 3) {
        return;
      }
      const baseParams = tracker.baseParams;
      if (!baseParams) return;
      if (tracker.page >= 40) {
        tracker.hasMore = false;
        setFeedHasMore(false);
        return;
      }

      const sessionId = tracker.sessionId;
      const sessionZone = resolveZoneById(tracker.zoneId);
      const sessionSafety = tracker.safetySnapshot;
      const sessionTopicLock = tracker.topicLock;
      const sessionIsSearch = tracker.isSearch;

      tracker.isLoadingMore = true;
      tracker.loadMoreAbort?.abort();
      const controller = new AbortController();
      tracker.loadMoreAbort = controller;
      setIsLoadingMoreFeed(true);

      let effectivePage = tracker.page + 1;
      const activeContinuationToken = tracker.continuation.trim();
      let nextContinuation = activeContinuationToken;
      let continuationChainBroken = !activeContinuationToken;
      const pageSeed = generateOrganicFeedSeed(
        `${sessionZone.id}:page`,
        tracker.recentZoneSeeds,
        tracker.lastGlobalSeed,
      );
      tracker.lastGlobalSeed = pageSeed;
      saveSessionSeedHistory(tracker.recentZoneSeeds, tracker.lastGlobalSeed);

      try {
        const seen = new Set<string>(tracker.seenIds);
        rawFeedRef.current.forEach((x) => {
          if (x?.id) seen.add(x.id);
        });
        const collected: MediaItem[] = [];
        const crossZoneOverlap: MediaItem[] = [];
        const sameZoneRepeat: MediaItem[] = [];
        const overlapSeen = new Set<string>();
        const sameZoneSeenBuf = new Set<string>();
        const activeZoneHistory = tracker.recentZoneSeenIds.get(sessionZone.id);

        const ingestCandidates = (candidates: MediaItem[]) => {
          if (sessionIsSearch) {
            let freshAdded = 0;
            for (const x of candidates) {
              if (!x?.id || seen.has(x.id)) continue;
              seen.add(x.id);
              collected.push(x);
              freshAdded += 1;
            }
            return freshAdded;
          }
          const part = partitionFeedBySeenHistory(candidates, {
            currentSessionSeen: seen,
            globalSeen: tracker.recentGlobalSeenIds,
            zoneSeen: activeZoneHistory,
            refreshSeen: tracker.recentRefreshSeenIds,
          });
          for (const x of part.strictlyUnseen) {
            seen.add(x.id);
            collected.push(x);
          }
          for (const x of part.crossZoneOverlap) {
            if (!overlapSeen.has(x.id)) {
              overlapSeen.add(x.id);
              crossZoneOverlap.push(x);
            }
          }
          for (const x of part.sameZoneRepeat) {
            if (!sameZoneSeenBuf.has(x.id)) {
              sameZoneSeenBuf.add(x.id);
              sameZoneRepeat.push(x);
            }
          }
          return part.strictlyUnseen.length;
        };

        const fetchOnePage = async (
          pageNum: number,
          contToken: string,
          requestSeed: number,
          forceRotatedRefresh = false,
        ) => {
          const nextParams = new URLSearchParams(baseParams.toString());
          nextParams.set('page', String(pageNum));
          nextParams.set('seed', String(requestSeed));
          if (forceRotatedRefresh && !contToken) {
            nextParams.set('refresh', '1');
          } else {
            nextParams.delete('refresh');
          }
          if (contToken) {
            nextParams.set('continuation', contToken);
          } else {
            nextParams.delete('continuation');
          }
          try {
            const res = await fetchApiWithEdgeFallback(`/api/yt?${nextParams.toString()}`, {
              signal: controller.signal,
            });
            if (!res.ok) {
              return { continuation: '', hasMore: false, stale: false, failed: true, addedCount: 0 };
            }
            const data = await res.json();
            if (sessionId !== feedPaginationRef.current.sessionId) {
              return { continuation: '', hasMore: false, stale: true, failed: false, addedCount: 0 };
            }
            const incoming = Array.isArray(data.items) ? (data.items as MediaItem[]) : [];
            const scoped = incoming.filter((it) =>
              matchesZoneCategory(it, sessionZone.id, sessionTopicLock, sessionSafety),
            );
            const addedCount = ingestCandidates(scoped);
            const returnedCont =
              typeof data.continuation === 'string' ? data.continuation.trim() : '';
            return {
              continuation: returnedCont,
              hasMore: Boolean(data.hasMore ?? true),
              stale: false,
              failed: false,
              addedCount,
            };
          } catch (err) {
            if (err instanceof DOMException && err.name === 'AbortError') throw err;
            return { continuation: '', hasMore: false, stale: false, failed: true, addedCount: 0 };
          }
        };

        // Always send feedContinuation when advancing beyond initial results, paired with a fresh
        // organic pageSeed so discovery buckets rotate cleanly across pages.
        const first = await fetchOnePage(
          effectivePage,
          activeContinuationToken,
          pageSeed,
          !activeContinuationToken,
        );
        if (first.stale || sessionId !== feedPaginationRef.current.sessionId) return;
        nextContinuation = first.continuation;
        if (
          first.failed ||
          !nextContinuation ||
          (activeContinuationToken && nextContinuation === activeContinuationToken) ||
          first.addedCount === 0
        ) {
          continuationChainBroken = true;
        }

        // If continuation yielded < 4 globally unseen items, try a rotated discovery page with a
        // fresh randomized seed and refresh=1 so backend query modifiers & sorts rotate organically.
        if (collected.length < 4 && effectivePage < 39) {
          effectivePage += 1;
          const rotatedSeed = generateOrganicFeedSeed(
            `${sessionZone.id}:rot`,
            tracker.recentZoneSeeds,
            tracker.lastGlobalSeed,
          );
          tracker.lastGlobalSeed = rotatedSeed;
          saveSessionSeedHistory(tracker.recentZoneSeeds, tracker.lastGlobalSeed);
          const rotated = await fetchOnePage(effectivePage, '', rotatedSeed, true);
          if (rotated.stale || sessionId !== feedPaginationRef.current.sessionId) return;
          if (rotated.continuation) {
            nextContinuation = rotated.continuation;
          }
          if (rotated.failed || rotated.addedCount === 0) {
            continuationChainBroken = true;
          }
        }

        // Zero-stall broken-chain recovery: whenever the YouTube continuation token chain breaks
        // or yields < 4 unseen videos, automatically fetch Related Videos across up to 3 distinct
        // anchor IDs selected with a seeded stride across the loaded feed.
        if ((continuationChainBroken || collected.length < 4) && rawFeedRef.current.length > 0) {
          const validAnchors = rawFeedRef.current
            .map((item) => item?.id)
            .filter((id): id is string => Boolean(id && /^[A-Za-z0-9_-]{11}$/.test(id)));

          if (validAnchors.length > 0) {
            const maxAnchorAttempts = Math.min(3, validAnchors.length);
            const triedAnchors = new Set<string>();
            const anchorStride = validAnchors.length > 3 ? 3 : 1;
            const anchorOffset = pageSeed % validAnchors.length;
            for (let attempt = 0; attempt < maxAnchorAttempts && collected.length < 6; attempt++) {
              const idx =
                (validAnchors.length -
                  1 -
                  ((tracker.relatedAnchorCursor + anchorOffset + attempt * anchorStride) %
                    validAnchors.length) +
                  validAnchors.length) %
                validAnchors.length;
              const anchorId = validAnchors[idx];
              if (!anchorId || triedAnchors.has(anchorId)) continue;
              triedAnchors.add(anchorId);
              try {
                const relParams = new URLSearchParams({
                  action: 'related',
                  v: anchorId,
                  zoneId: sessionZone.id,
                  seed: String(pageSeed + attempt * 37),
                  isIslamic: String(sessionSafety.islamicMode),
                  isKidsSafe: String(sessionSafety.kidsZone),
                  safe18Plus: String(Boolean(sessionSafety.safe18Plus)),
                });
                if (sessionTopicLock) relParams.set('topicLock', sessionTopicLock);
                const relRes = await fetchApiWithEdgeFallback(`/api/yt?${relParams.toString()}`, {
                  signal: controller.signal,
                });
                if (!relRes.ok) continue;
                const relData = await relRes.json();
                if (sessionId !== feedPaginationRef.current.sessionId) return;
                const relItems = Array.isArray(relData.items) ? (relData.items as MediaItem[]) : [];
                const compliantRel = relItems.filter((it) =>
                  matchesZoneCategory(it, sessionZone.id, sessionTopicLock, sessionSafety),
                );
                ingestCandidates(compliantRel);
                if (
                  !nextContinuation &&
                  typeof relData.continuation === 'string' &&
                  relData.continuation.trim()
                ) {
                  nextContinuation = relData.continuation.trim();
                }
              } catch (err) {
                if (err instanceof DOMException && err.name === 'AbortError') throw err;
                // continue to next anchor ID
              }
            }
            tracker.relatedAnchorCursor =
              (tracker.relatedAnchorCursor + maxAnchorAttempts * anchorStride) % validAnchors.length;
          }
        }

        if (sessionId !== feedPaginationRef.current.sessionId) return;

        // Only fall back to cross-zone overlap (and last-resort same-zone repeats) when strictly
        // unseen discovery yielded < 4 items, preserving a continuous feed while minimizing repeats.
        const overlapFallback: MediaItem[] = [];
        if (collected.length < 4) {
          for (const x of crossZoneOverlap) {
            if (x.id && !seen.has(x.id)) {
              seen.add(x.id);
              overlapFallback.push(x);
            }
          }
          if (collected.length + overlapFallback.length < 4) {
            for (const x of sameZoneRepeat) {
              if (x.id && !seen.has(x.id)) {
                seen.add(x.id);
                overlapFallback.push(x);
              }
            }
          }
        }

        const totalNewItems = collected.length + overlapFallback.length;
        if (totalNewItems > 0) {
          tracker.consecutiveEmptyLoads = 0;
          const seamRecentChannels = extractRecentChannelKeys(rawFeedRef.current, 3);
          const isShortsOnlyZone = !sessionIsSearch && sessionZone.id === 'shorts';
          let batchToAppend: MediaItem[] = [...collected, ...overlapFallback];
          if (!sessionIsSearch) {
            const shuffledFresh = shuffleFeedOrganically(collected, pageSeed, {
              recentChannels: seamRecentChannels,
              isShortsOnly: isShortsOnlyZone,
              prioritizeFresh: true,
            });
            const channelsAfterFresh =
              shuffledFresh.length > 0
                ? extractRecentChannelKeys([...rawFeedRef.current.slice(-3), ...shuffledFresh], 3)
                : seamRecentChannels;
            const shuffledOverlap = orderBackfillByLeastRecentlySeen(
              overlapFallback,
              tracker.recentGlobalSeenIds,
              pageSeed + 3571,
              {
                recentChannels: channelsAfterFresh,
                isShortsOnly: isShortsOnlyZone,
              },
            );
            batchToAppend = [...shuffledFresh, ...shuffledOverlap];
          }

          const appendedIds = batchToAppend
            .map((x) => x?.id)
            .filter((id): id is string => Boolean(id));
          let zoneHistory = tracker.recentZoneSeenIds.get(sessionZone.id);
          if (!zoneHistory) {
            zoneHistory = new Set<string>();
            tracker.recentZoneSeenIds.set(sessionZone.id, zoneHistory);
          }
          tracker.recentGlobalSeenIds = touchRollingSeenSet(
            tracker.recentGlobalSeenIds,
            appendedIds,
            320,
            240,
          );
          tracker.recentZoneSeenIds.set(
            sessionZone.id,
            touchRollingSeenSet(zoneHistory, appendedIds, 180, 130),
          );
          saveSessionSeenFeedIds(tracker.recentGlobalSeenIds);
          saveSessionZoneSeenHistory(tracker.recentZoneSeenIds);

          const merged = [...rawFeedRef.current, ...batchToAppend];
          rawFeedRef.current = merged;
          setRawFeed(merged);
        } else {
          tracker.consecutiveEmptyLoads += 1;
        }
        const nextHasMore =
          effectivePage < 40 &&
          (totalNewItems > 0 ||
            (Boolean(nextContinuation) && tracker.consecutiveEmptyLoads < 3) ||
            (effectivePage < 30 && tracker.consecutiveEmptyLoads < 3));
        tracker.seenIds = seen;
        tracker.continuation = nextContinuation;
        tracker.page = effectivePage;
        tracker.hasMore = nextHasMore;
        setFeedContinuation(nextContinuation);
        setFeedHasMore(nextHasMore);
      } catch (err: unknown) {
        if (err instanceof DOMException && err.name === 'AbortError') return;
        // keep existing feed intact on transient pagination error
        if (sessionId === feedPaginationRef.current.sessionId) {
          tracker.consecutiveEmptyLoads += 1;
        }
      } finally {
        if (sessionId === feedPaginationRef.current.sessionId) {
          feedPaginationRef.current.isLoadingMore = false;
          if (feedPaginationRef.current.loadMoreAbort === controller) {
            feedPaginationRef.current.loadMoreAbort = null;
          }
          setIsLoadingMoreFeed(false);
        }
      }
    },
    [fetchApiWithEdgeFallback],
  );

  loadMoreFeedRef.current = loadMoreFeed;

  // Keep the Ref-based FeedSentinelController synchronized with live feed state without
  // recreating the IntersectionObserver across page appends or rapid zone switches.
  useEffect(() => {
    const tracker = feedPaginationRef.current;
    getFeedSentinelController().syncState({
      enabled: activeTab === 'EXPLORE',
      sessionId: feedSessionId,
      page: tracker.page,
      isLoadingInitial: isLoadingFeed,
      isLoadingMore: isLoadingMoreFeed,
      hasMore: feedHasMore,
      consecutiveEmptyLoads: tracker.consecutiveEmptyLoads,
    });
  }, [
    activeTab,
    feedHasMore,
    isLoadingFeed,
    isLoadingMoreFeed,
    feedSessionId,
    rawFeed.length,
    getFeedSentinelController,
  ]);

  const handleUpdateSafety = (updater: (prev: SafetySettings) => SafetySettings) => {
    const prev = safety;
    const next = updater(prev);
    setSafety(next);
    if (next.dubVoiceSpeed !== prev.dubVoiceSpeed) {
      const safeSpeed =
        typeof next.dubVoiceSpeed === 'number' && Number.isFinite(next.dubVoiceSpeed)
          ? Math.max(0.5, Math.min(2.0, next.dubVoiceSpeed))
          : 1;
      setAutoDub((dub) => (dub.voiceSpeed === safeSpeed ? dub : { ...dub, voiceSpeed: safeSpeed }));
    }

    const prevLock = prev.lockedCategoryId || '';
    const nextLock = next.lockedCategoryId || '';
    if (nextLock !== prevLock) {
      if (nextLock) {
        const z = resolveZoneById(nextLock);
        setStatusBanner(`Category Locked: Only "${z.label}" content will appear.`);
        void loadZoneFeed(z.id, next);
      } else {
        setStatusBanner('Category Lock removed.');
        void loadZoneFeed(activeZoneId, next);
      }
      return;
    }

    if (next.islamicMode && !prev.islamicMode) {
      const target = 'islamic_zone';
      setStatusBanner('Islamic Mode ON: Loading verified Waz, Dua Mahfil & Tafsir.');
      void loadZoneFeed(target, next);
      return;
    }

    if (next.kidsZone && !prev.kidsZone) {
      const target = resolveZoneById(activeZoneId).isKidsSafe ? activeZoneId : 'cartoon_zone';
      setStatusBanner('Kids Mode ON: Loading Cartoon & Kids safe zone.');
      void loadZoneFeed(target, next);
      return;
    }

    if (
      next.countryFilter !== prev.countryFilter ||
      next.verifiedOnly !== prev.verifiedOnly ||
      next.safe18Plus !== prev.safe18Plus
    ) {
      if (isSearchActive && submittedSearchQuery.trim()) {
        void runSearch(submittedSearchQuery, searchSort);
      } else {
        void loadZoneFeed(activeZoneId, next, { forceFresh: true });
      }
    }
  };

  const runSearch = async (
    queryOverride?: string,
    sortOverride?: SearchSortOption,
    searchOptions?: { voice?: boolean; alternatives?: string[]; exact?: boolean },
  ) => {
    const q = (queryOverride ?? searchQuery).trim();
    if (!q) {
      loadZoneFeed(safety.lockedCategoryId || activeZoneId);
      return;
    }
    if (!batch5PrefsRef.current.incognitoMode) {
      setBatch3FeedPrefs((prev) => addSearchHistoryEntry(prev, q));
    }

    const effectiveZoneId = safety.lockedCategoryId?.trim() || activeZoneId;
    const lockedZone = effectiveZoneId !== 'explore' ? resolveZoneById(effectiveZoneId) : null;
    const extractDirectYtId = (raw: string): string | null => {
      const trimmed = raw.trim();
      if (/^[A-Za-z0-9_-]{11}$/.test(trimmed)) return trimmed;
      const m = trimmed.match(
        /(?:youtu\.be\/|youtube\.com\/(?:watch\?[^#\s]*v=|shorts\/|embed\/|live\/))([A-Za-z0-9_-]{11})/i,
      );
      return m?.[1] || null;
    };
    const directYtId = extractDirectYtId(q);
    const isDirectYtLookup = Boolean(directYtId);
    if (!isDirectYtLookup) {
      setUnlistedDirectItem(null);
      const querySafetyCheck = validateSafetySearchQuery(q, safety, effectiveZoneId);
      if (!querySafetyCheck.allowed) {
        const tracker = feedPaginationRef.current;
        tracker.initialAbort?.abort();
        tracker.loadMoreAbort?.abort();
        const blockedSessionId = ++tracker.sessionId;
        getFeedSentinelController().beginTransition(blockedSessionId, 280);
        tracker.isSearch = true;
        tracker.initialAbort = null;
        tracker.loadMoreAbort = null;
        tracker.page = 0;
        tracker.continuation = '';
        tracker.hasMore = false;
        tracker.isLoadingInitial = false;
        tracker.isLoadingMore = false;
        tracker.consecutiveEmptyLoads = 0;
        tracker.seenIds = new Set<string>();
        tracker.baseParams = null;
        setFeedSessionId(blockedSessionId);
        setSubmittedSearchQuery(q);
        setSearchCorrectedQuery('');
        setSearchOriginalQuery('');
        setSearchSuggestions([]);
        setIsSearchActive(true);
        rawFeedRef.current = [];
        setRawFeed([]);
        setFeedContinuation('');
        setFeedHasMore(false);
        setIsLoadingMoreFeed(false);
        setIsLoadingFeed(false);
        const reason =
          querySafetyCheck.reason ||
          'Blocked by active safety filter: Non-compliant content cannot be searched.';
        setFeedError(reason);
        setStatusBanner(reason);
        return;
      }
    }

    const isIslamicFlag = Boolean(safety.islamicMode || lockedZone?.isIslamic);
    const isKidsSafeFlag = Boolean(safety.kidsZone || lockedZone?.isKidsSafe);
    const trimmedTopicLock = customTopicLock.trim();
    const effectiveSearchSafety: SafetySettings = {
      ...safety,
      islamicMode: isIslamicFlag,
      kidsZone: isKidsSafeFlag,
    };

    const tracker = feedPaginationRef.current;
    tracker.initialAbort?.abort();
    tracker.loadMoreAbort?.abort();
    const controller = new AbortController();
    const sessionId = ++tracker.sessionId;
    getFeedSentinelController().beginTransition(sessionId, 280);
    const searchSeed = generateOrganicFeedSeed(
      `search:${effectiveZoneId}`,
      tracker.recentZoneSeeds,
      tracker.lastGlobalSeed,
    );
    tracker.lastGlobalSeed = searchSeed;
    saveSessionSeedHistory(tracker.recentZoneSeeds, tracker.lastGlobalSeed);
    tracker.seed = searchSeed;
    tracker.isSearch = true;
    tracker.zoneId = effectiveZoneId;
    tracker.topicLock = trimmedTopicLock;
    tracker.safetySnapshot = effectiveSearchSafety;
    tracker.initialAbort = controller;
    tracker.loadMoreAbort = null;
    tracker.page = 0;
    tracker.continuation = '';
    tracker.hasMore = true;
    tracker.isLoadingInitial = true;
    tracker.isLoadingMore = false;
    tracker.consecutiveEmptyLoads = 0;
    tracker.seenIds = new Set<string>();
    tracker.relatedAnchorCursor = 0;
    tracker.baseParams = null;

    if (typeof window !== 'undefined' && window.scrollY > 120) {
      window.scrollTo({ top: 0, behavior: 'auto' });
    }

    setFeedSessionId(sessionId);
    setSubmittedSearchQuery(q);
    setSearchCorrectedQuery('');
    setSearchOriginalQuery(q);
    setSearchSuggestions([]);
    setIsSearchActive(true);
    rawFeedRef.current = [];
    setRawFeed([]);
    setFeedContinuation('');
    setFeedHasMore(true);
    setIsLoadingMoreFeed(false);
    setIsLoadingFeed(true);
    setFeedError(null);
    const effectiveSort = sortOverride ?? searchSort;
    const apiSort =
      effectiveSort === 'LATEST_UPLOADS'
        ? 'latest'
        : effectiveSort === 'MOST_VIEWED'
          ? 'views'
          : 'relevance';
    const scopedParts = [q];
    if (!isDirectYtLookup) {
      if (trimmedTopicLock && !q.toLowerCase().includes(trimmedTopicLock.toLowerCase())) {
        scopedParts.push(trimmedTopicLock);
      }
      if (lockedZone) {
        const anchor = lockedZone.keywords[0] || lockedZone.label;
        if (anchor && !q.toLowerCase().includes(anchor.toLowerCase())) {
          scopedParts.push(anchor);
        }
      }
      if (safety.kidsZone && !/cartoon|kids|anime|gopal/i.test(q)) {
        scopedParts.push('kids cartoon');
      }
      if (
        safety.islamicMode &&
        !/islam|quran|waz|dua|mahfil|tafsir|zakir|azhari|ওয়াজ|ওয়াজ|দোয়া|দোয়া/i.test(q)
      ) {
        scopedParts.push('islamic waz dua');
      }
    }
    const parsedOps = parseSearchOperators(q);
    const scopedQuery = isDirectYtLookup
      ? q
      : parsedOps.hasOperators
        ? [parsedOps.apiQuery, ...scopedParts.slice(1)].filter(Boolean).join(' ')
        : scopedParts.join(' ');
    try {
      const effectiveCountry: CountryFilter = safety.countryFilter || 'ALL';
      const effectiveGl = effectiveCountry === 'IN' ? 'IN' : 'BD';
      const searchParams = new URLSearchParams({
        action: 'search',
        q: scopedQuery,
        sort: apiSort,
        zoneId: effectiveZoneId,
        isIslamic: String(isIslamicFlag),
        isKidsSafe: String(isKidsSafeFlag),
        safe18Plus: String(Boolean(safety.safe18Plus)),
        countryFilter: effectiveCountry,
        gl: effectiveGl,
        hl: language,
        verifiedOnly: safety.verifiedOnly ? '1' : '0',
        blockFake: safety.blockFakeVideos !== false ? '1' : '0',
        blockTrailers: safety.blockTrailers !== false ? '1' : '0',
        blockRoasting: safety.blockRoasting ? '1' : '0',
        strictCategory: 'true',
      });
      if (trimmedTopicLock) {
        searchParams.set('topicLock', trimmedTopicLock);
      }
      if (searchOptions?.voice) {
        searchParams.set('voice', '1');
        if (searchOptions.alternatives?.length) {
          searchParams.set('alts', searchOptions.alternatives.slice(0, 5).join('|'));
        }
      }
      if (searchOptions?.exact) {
        searchParams.set('exact', '1');
      }
      searchParams.set('page', '0');
      searchParams.set('seed', String(Math.floor(Date.now() / 1000) % 100000));
      tracker.baseParams = new URLSearchParams(searchParams.toString());
      const res = await fetchApiWithEdgeFallback(`/api/yt?${searchParams.toString()}`, {
        signal: controller.signal,
      });
      const data = await res.json();
      if (sessionId !== feedPaginationRef.current.sessionId) return;
      if (data.blockedBySafety) {
        tracker.hasMore = false;
        tracker.continuation = '';
        rawFeedRef.current = [];
        setRawFeed([]);
        setFeedContinuation('');
        setFeedHasMore(false);
        const serverReason =
          String(data.blockReason || '').trim() ||
          'Blocked by server safety filter for active Islamic/Kids category.';
        setFeedError(serverReason);
        setStatusBanner(serverReason);
        return;
      }
      const corrected = typeof data.correctedQuery === 'string' ? data.correctedQuery.trim() : '';
      const effectiveSearchQuery = corrected || q;
      const rawSugg = Array.isArray(data.suggestions)
        ? data.suggestions.filter(
            (s: unknown): s is string =>
              typeof s === 'string' &&
              s.trim().length > 0 &&
              !matchesCrossCountryBleed(s, effectiveSearchSafety.countryFilter, effectiveSearchQuery),
          )
        : [];
      setSearchCorrectedQuery(corrected);
      setSearchOriginalQuery(typeof data.originalQuery === 'string' && data.originalQuery.trim() ? data.originalQuery.trim() : q);
      setSearchSuggestions(rawSugg.slice(0, 5));

      const incoming = Array.isArray(data.items) ? (data.items as MediaItem[]) : [];
      const seen = new Set<string>();
      let strictlyCompliant = incoming.filter((it) => {
        if (!it?.id || seen.has(it.id)) return false;
        if (
          !(isDirectYtLookup && it.id === directYtId) &&
          !isDirectYtLookup &&
          !matchesZoneCategory(
            it,
            effectiveZoneId,
            trimmedTopicLock,
            effectiveSearchSafety,
            effectiveSearchQuery,
          )
        ) {
          return false;
        }
        seen.add(it.id);
        return true;
      });
      let resolvedDirectControl: MediaItem | null = null;
      if (isDirectYtLookup && directYtId) {
        let exactItem = strictlyCompliant.find((it) => it.id === directYtId) || null;
        if (!exactItem) {
          let resolvedTitle = `YouTube Video (${directYtId})`;
          let resolvedChannel = 'Unlisted / Direct Link';
          let resolvedDurationSec = 0;
          try {
            const streamRes = await fetchApiWithEdgeFallback(
              `/api/yt?action=streams&v=${encodeURIComponent(directYtId)}`,
              { signal: controller.signal },
            );
            if (streamRes.ok) {
              const streamJson = (await streamRes.json()) as Record<string, unknown>;
              if (typeof streamJson.title === 'string' && streamJson.title.trim()) {
                resolvedTitle = streamJson.title.trim();
              }
              if (typeof streamJson.channel === 'string' && streamJson.channel.trim()) {
                resolvedChannel = streamJson.channel.trim();
              }
              if (typeof streamJson.durationSec === 'number' && streamJson.durationSec > 0) {
                resolvedDurationSec = streamJson.durationSec;
              }
            }
          } catch {
            // fallback to oEmbed metadata below
          }
          if (resolvedTitle.startsWith('YouTube Video (')) {
            try {
              const oembedRes = await fetch(
                `https://www.youtube.com/oembed?url=${encodeURIComponent(
                  `https://www.youtube.com/watch?v=${directYtId}`,
                )}&format=json`,
                { signal: controller.signal },
              );
              if (oembedRes.ok) {
                const oembedJson = (await oembedRes.json()) as {
                  title?: string;
                  author_name?: string;
                };
                if (oembedJson.title?.trim()) resolvedTitle = oembedJson.title.trim();
                if (oembedJson.author_name?.trim()) resolvedChannel = oembedJson.author_name.trim();
              }
            } catch {
              // keep ID fallback
            }
          }
          exactItem = {
            id: directYtId,
            title: resolvedTitle,
            channel: resolvedChannel,
            thumbnailUrl: `https://i.ytimg.com/vi/${directYtId}/hqdefault.jpg`,
            durationSec: resolvedDurationSec,
            durationText: resolvedDurationSec > 0 ? `${Math.floor(resolvedDurationSec / 60)}:${String(resolvedDurationSec % 60).padStart(2, '0')}` : '',
            viewsText: 'Unlisted / Direct',
            viewsCount: 0,
            uploadedTimestamp: Date.now(),
            source: 'YOUTUBE',
          };
          seen.add(exactItem.id);
          strictlyCompliant = [exactItem, ...strictlyCompliant];
        }
        resolvedDirectControl = exactItem;
      }
      setUnlistedDirectItem(resolvedDirectControl);
      const nextCont = typeof data.continuation === 'string' ? data.continuation.trim() : '';
      const nextHasMore = Boolean(data.hasMore ?? (strictlyCompliant.length >= 4));
      tracker.seenIds = seen;
      tracker.continuation = nextCont;
      tracker.page = 0;
      tracker.hasMore = nextHasMore;
      tracker.consecutiveEmptyLoads = 0;
      collectLatestMoviesForAutoShift(strictlyCompliant);
      rawFeedRef.current = strictlyCompliant;
      setRawFeed(strictlyCompliant);
      setFeedContinuation(nextCont);
      setFeedHasMore(nextHasMore);
      if (!strictlyCompliant.length) {
        setFeedError(
          'No compliant videos matched that search under the active category/safety filter.',
        );
      }
    } catch (err: unknown) {
      if (err instanceof DOMException && err.name === 'AbortError') return;
      if (sessionId !== feedPaginationRef.current.sessionId) return;
      tracker.hasMore = false;
      setFeedHasMore(false);
      setFeedError('Search failed. Please retry.');
    } finally {
      if (sessionId === feedPaginationRef.current.sessionId) {
        feedPaginationRef.current.isLoadingInitial = false;
        if (feedPaginationRef.current.initialAbort === controller) {
          feedPaginationRef.current.initialAbort = null;
        }
        setIsLoadingFeed(false);
      }
    }
  };

  const startVoiceSearch = () => {
    if (isVoiceListening) {
      try {
        voiceRecRef.current?.stop?.();
      } catch {
        // ignore
      }
      setIsVoiceListening(false);
      return;
    }
    const w = window as unknown as {
      SpeechRecognition?: new () => {
        lang: string;
        continuous: boolean;
        interimResults: boolean;
        maxAlternatives: number;
        onresult: ((ev: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
        onerror: ((ev: { error?: string }) => void) | null;
        onend: (() => void) | null;
        start: () => void;
        stop: () => void;
        abort: () => void;
      };
      webkitSpeechRecognition?: new () => {
        lang: string;
        continuous: boolean;
        interimResults: boolean;
        maxAlternatives: number;
        onresult: ((ev: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
        onerror: ((ev: { error?: string }) => void) | null;
        onend: (() => void) | null;
        start: () => void;
        stop: () => void;
        abort: () => void;
      };
    };
    const SpeechRecCtor = w.SpeechRecognition || w.webkitSpeechRecognition;
    if (!SpeechRecCtor) {
      setStatusBanner('Voice search is not supported in this browser — type your query instead.');
      return;
    }
    try {
      const rec = new SpeechRecCtor();
      rec.lang = navigator.language || 'bn-BD';
      rec.continuous = false;
      rec.interimResults = false;
      rec.maxAlternatives = 5;
      voiceRecRef.current = rec;
      setIsVoiceListening(true);
      setStatusBanner('Listening… speak the video name (Bangla, Banglish, or English).');
      rec.onresult = (ev) => {
        setIsVoiceListening(false);
        const firstResult = ev.results?.[0];
        if (!firstResult || !firstResult.length) return;
        const transcripts: string[] = [];
        for (let i = 0; i < firstResult.length; i++) {
          const t = String(firstResult[i]?.transcript || '').trim();
          if (t && !transcripts.includes(t)) transcripts.push(t);
        }
        const primary = transcripts[0] || '';
        if (!primary) return;
        setSearchQuery(primary);
        setStatusBanner(`Voice heard: "${primary}" — finding best YouTube match…`);
        void runSearch(primary, undefined, {
          voice: true,
          alternatives: transcripts.slice(1, 5),
        });
      };
      rec.onerror = (ev) => {
        setIsVoiceListening(false);
        if (ev?.error && ev.error !== 'aborted' && ev.error !== 'no-speech') {
          setStatusBanner(`Voice search error (${ev.error}). Please allow microphone access.`);
        }
      };
      rec.onend = () => {
        setIsVoiceListening(false);
      };
      rec.start();
    } catch {
      setIsVoiceListening(false);
      setStatusBanner('Could not start voice recognition.');
    }
  };

  const effectiveFeedZoneId = (safety.lockedCategoryId || '').trim() || activeZoneId;

  const filteredFeedResult = useMemo(() => {
    const activeFeedZone = resolveZoneById(effectiveFeedZoneId);
    const effectiveFeedSafety: SafetySettings = {
      ...safety,
      islamicMode: Boolean(safety.islamicMode || activeFeedZone.isIslamic),
      kidsZone: Boolean(safety.kidsZone || activeFeedZone.isKidsSafe),
    };
    const base = isSearchActive
      ? filterAndRankSearchResults(
          rawFeed,
          searchCorrectedQuery || submittedSearchQuery || searchQuery,
          effectiveFeedSafety,
          effectiveFeedZoneId,
          customTopicLock,
        )
      : rawFeed.filter((it) =>
          matchesZoneCategory(it, effectiveFeedZoneId, customTopicLock, effectiveFeedSafety),
        );

    const activeSearchRaw = submittedSearchQuery || searchQuery;
    const parsedSearchOps = isSearchActive ? parseSearchOperators(activeSearchRaw) : null;
    const opFiltered =
      parsedSearchOps && parsedSearchOps.hasOperators
        ? base.filter((it) => matchesSearchOperators(it, parsedSearchOps))
        : base;

    const withoutShorts =
      safety.blockShorts && effectiveFeedZoneId !== 'shorts'
        ? opFiltered.filter((it) => {
            const isShortDur = it.durationSec > 0 && it.durationSec <= 60;
            const isShortTitle = /#shorts?\b/i.test(it.title);
            return !(it.isShort || isShortDur || isShortTitle);
          })
        : opFiltered;

    const shieldRes = filterItemsWithContentShield(
      withoutShorts,
      effectiveFeedSafety,
      effectiveFeedZoneId,
    );
    const byShield = shieldRes.allowed;

    const byDuration = byShield.filter((it) => {
      if (durationFilter === 'ALL') return true;
      if (durationFilter === 'SHORT') return it.durationSec > 0 && it.durationSec < 300;
      if (durationFilter === 'MEDIUM') return it.durationSec >= 300 && it.durationSec <= 1200;
      return it.durationSec > 1200;
    });

    const byRange = filterByDurationRange(
      byDuration,
      batch8Prefs.minDurationMin,
      batch8Prefs.maxDurationMin,
    );

    const dateRes = filterByUploadDate(byRange, batch8Prefs.uploadDateFilter);
    const byDate = dateRes.items;

    const watchedLookup = new Set(watchHistory.map((w) => w.id));
    const byWatched =
      batch8Prefs.watchedMode === 'HIDE'
        ? byDate.filter((it) => !watchedLookup.has(it.id))
        : byDate;

    const sorted =
      searchSort === 'LATEST_UPLOADS'
        ? [...byWatched].sort((a, b) => b.uploadedTimestamp - a.uploadedTimestamp)
        : searchSort === 'MOST_VIEWED'
          ? [...byWatched].sort((a, b) => b.viewsCount - a.viewsCount)
          : [...byWatched];

    if (safety.priorityChannels.length > 0) {
      const pSet = new Set(safety.priorityChannels.map((c) => c.toLowerCase()));
      sorted.sort((a, b) => {
        const aPin = pSet.has(a.channel.toLowerCase()) ? 0 : 1;
        const bPin = pSet.has(b.channel.toLowerCase()) ? 0 : 1;
        return aPin - bPin;
      });
    }
    const unblocked = filterOutBlockedItems(sorted, batch3FeedPrefs);
    const activeSmartCat = activeSmartCategoryId
      ? batch3FeedPrefs.smartCategories.find((c) => c.id === activeSmartCategoryId) || null
      : null;
    const smartFiltered = filterBySmartCategory(unblocked, activeSmartCat);
    const moodFiltered = !isSearchActive
      ? filterByMoodPreset(smartFiltered, batch4Prefs.moodPreset)
      : smartFiltered;
    const deduped = batch4Prefs.dedupeEnabled
      ? deduplicateFeedItems(moodFiltered)
      : { items: moodFiltered, removedCount: 0 };
    const mixed = blendMultiRegionFeed(
      deduped.items,
      batch8Prefs.regionMixEnabled,
      batch8Prefs.bdRatioPct,
    );
    return {
      items: mixed.items,
      removedCount: deduped.removedCount,
      unknownTimestampCount: dateRes.unknownTimestampCount,
      bdCount: mixed.bdCount,
      inCount: mixed.inCount,
      shieldBlockedCount: shieldRes.stats.totalBlocked,
      topicTags: extractTopicTags(deduped.items, 10),
    };
  }, [
    rawFeed,
    isSearchActive,
    submittedSearchQuery,
    searchCorrectedQuery,
    searchQuery,
    activeZoneId,
    customTopicLock,
    safety,
    durationFilter,
    searchSort,
    batch3FeedPrefs,
    activeSmartCategoryId,
    batch4Prefs.dedupeEnabled,
    batch4Prefs.moodPreset,
    batch8Prefs.uploadDateFilter,
    batch8Prefs.minDurationMin,
    batch8Prefs.maxDurationMin,
    batch8Prefs.regionMixEnabled,
    batch8Prefs.bdRatioPct,
    batch8Prefs.watchedMode,
    watchHistory,
  ]);
  const filteredFeed = filteredFeedResult.items;
  const batch4DedupeRemoved = filteredFeedResult.removedCount;
  const batch8UnknownTsCount = filteredFeedResult.unknownTimestampCount;
  const batch8BdCount = filteredFeedResult.bdCount;
  const batch8InCount = filteredFeedResult.inCount;
  const shieldBlockedCount = filteredFeedResult.shieldBlockedCount;
  const batch8TopicTags = filteredFeedResult.topicTags;

  const batch3SeriesGroups = useMemo(
    () => (batch3FeedPrefs.seriesGroupingEnabled ? groupSeriesEpisodes(filteredFeed) : []),
    [batch3FeedPrefs.seriesGroupingEnabled, filteredFeed],
  );

  const togglePriorityChannel = (channel: string) => {
    const clean = channel.trim();
    if (!clean) return;
    const exists = safety.priorityChannels.some((c) => c.toLowerCase() === clean.toLowerCase());
    setSafety((prev) => {
      const hasChannel = prev.priorityChannels.some((c) => c.toLowerCase() === clean.toLowerCase());
      const next = hasChannel
        ? prev.priorityChannels.filter((c) => c.toLowerCase() !== clean.toLowerCase())
        : [...prev.priorityChannels, clean];
      return { ...prev, priorityChannels: next };
    });
    setStatusBanner(
      exists ? `Removed "${clean}" from Priority Feed.` : `Pinned "${clean}" to Priority Feed ★`,
    );
  };

  const toggleSubscribeChannel = useCallback((channel: string) => {
    const clean = channel.trim();
    if (!clean) return;
    setSafety((prev) => {
      const current = prev.subscribedChannels || [];
      const exists = current.some((c) => c.toLowerCase() === clean.toLowerCase());
      const next = exists
        ? current.filter((c) => c.toLowerCase() !== clean.toLowerCase())
        : [...current, clean];
      setStatusBanner(
        exists
          ? `Unsubscribed from ${clean}`
          : `Subscribed to ${clean} (saved locally — no login needed)`,
      );
      return { ...prev, subscribedChannels: next };
    });
  }, []);

  const cycleFaceBlur = () => {
    const order: FaceBlurMode[] = ['OFF', 'WOMEN_FACES', 'MEN_FACES', 'ALL_FACES', 'FULL_BLUR'];
    const nextIdx = (order.indexOf(safety.faceBlurMode) + 1) % order.length;
    const next = order[nextIdx];
    setSafety((prev) => ({ ...prev, faceBlurMode: next }));
    setStatusBanner(null);
  };

  const toggleWomenFaceBlur = () => {
    setSafety((prev) => {
      const nextMode: FaceBlurMode = prev.faceBlurMode === 'WOMEN_FACES' ? 'OFF' : 'WOMEN_FACES';
      return { ...prev, faceBlurMode: nextMode };
    });
    setStatusBanner(null);
  };

  const toggleMenFaceBlur = () => {
    setSafety((prev) => {
      const nextMode: FaceBlurMode = prev.faceBlurMode === 'MEN_FACES' ? 'OFF' : 'MEN_FACES';
      return { ...prev, faceBlurMode: nextMode };
    });
    setStatusBanner(null);
  };

  const generateAutoDub = async (media: MediaItem, lang: DubbingLangCode) => {
    if (lang === 'off') {
      setAutoDub((prev) => ({
        ...prev,
        lang: 'off',
        isLoading: false,
        cues: [],
        muteOriginal: false,
        statusText: '',
        errorText: '',
      }));
      return;
    }
    const preferredGender: DubVoiceGender = safety.dubVoiceGender || 'auto';
    const preferredSpeed =
      typeof safety.dubVoiceSpeed === 'number' && Number.isFinite(safety.dubVoiceSpeed)
        ? Math.max(0.5, Math.min(2.0, safety.dubVoiceSpeed))
        : 1;
    setAutoDub((prev) => ({
      ...prev,
      lang,
      isLoading: true,
      cues: [],
      muteOriginal: true,
      voiceGender: preferredGender,
      voiceSpeed: preferredSpeed,
      statusText: 'Fetching captions & translating for Auto Video Dubbing…',
      errorText: '',
    }));
    try {
      let captions: Array<{ startSec: number; endSec: number; text: string }> = [];
      if (media.source === 'YOUTUBE') {
        const capRes = await fetchApiWithEdgeFallback(
          `/api/yt?action=captions&v=${encodeURIComponent(media.id)}`,
        );
        const capData = await capRes.json();
        captions = Array.isArray(capData.cues) ? capData.cues : [];
      }
      const txRes = await fetchApiWithEdgeFallback('/api/yt?action=translate', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ targetLang: lang, title: media.title, cues: captions }),
      });
      const txData = await txRes.json();
      if (!txRes.ok || txData.translationFailed) {
        setAutoDub((prev) => ({
          ...prev,
          lang,
          isLoading: false,
          isSyncedCaptions: false,
          cues: [],
          muteOriginal: false,
          statusText: '',
          errorText:
            String(txData.error || '') ||
            'Translation providers are temporarily rate-limited. Try again shortly.',
        }));
        return;
      }
      const rawCues = Array.isArray(txData.cues) ? txData.cues : [];
      const cues = rawCues.map((c: { startSec: number; endSec: number; originalText?: string; dubbedText?: string }, idx: number) => ({
        startSec: Number(c.startSec) || 0,
        endSec: Number(c.endSec) || (Number(c.startSec) || 0) + 3,
        originalText: String(c.originalText || ''),
        dubbedText: String(c.dubbedText || ''),
        speakerGender: detectCueSpeakerGender(
          String(c.dubbedText || c.originalText || ''),
          idx,
          preferredGender,
        ),
      }));
      if (txData.noCaptions || cues.length === 0) {
        setAutoDub((prev) => ({
          ...prev,
          lang,
          isLoading: false,
          isSyncedCaptions: false,
          cues: [],
          muteOriginal: false,
          statusText: '',
          errorText: 'No captions or subtitles are available for this video.',
        }));
        return;
      }
      const translatedCount =
        typeof txData.translatedCount === 'number' ? txData.translatedCount : cues.length;
      const providerLabel = String(txData.provider || '').trim();
      setAutoDub((prev) => ({
        ...prev,
        lang,
        isLoading: false,
        isSyncedCaptions: Boolean(txData.isSyncedCaptions),
        cues,
        muteOriginal: true,
        voiceGender: preferredGender,
        voiceSpeed: preferredSpeed,
        statusText: `Auto Dub active • ${translatedCount}/${cues.length} lines${providerLabel ? ` (${providerLabel})` : ''}`,
        errorText: '',
      }));
    } catch {
      setAutoDub((prev) => ({
        ...prev,
        isLoading: false,
        muteOriginal: false,
        statusText: '',
        errorText: 'Auto dubbing failed. Tap a language to retry.',
      }));
    }
  };

  const loadSponsorSegments = async (_item: MediaItem) => {
    setSponsorSegments([]);
  };

  const MEDIA_SESSION_THROTTLE_MS = 10_000;
  const BG_SEEKBAR_INTERVAL_MS = 1000;
  const getMonotonicMs = useCallback(
    () =>
      typeof performance !== 'undefined' && typeof performance.now === 'function'
        ? performance.now()
        : Date.now(),
    [],
  );

  const isMp3SeekbarMounted = Boolean(
    currentMedia && playbackMode === 'MP3' && !isMiniPlayer && activeTab === 'EXPLORE',
  );

  const commitBgUiTime = useCallback(
    (curSec: number, durSec?: number, force = false) => {
      const hasValidCur = Number.isFinite(curSec) && curSec >= 0;
      const hasValidDur = durSec !== undefined && Number.isFinite(durSec) && durSec > 0;
      const prevDur = bgDurationSecRef.current;
      if (hasValidCur) {
        bgCurrentTimeSecRef.current = curSec;
      }
      if (hasValidDur) {
        bgDurationSecRef.current = durSec;
      }
      if (!force && typeof document !== 'undefined' && document.visibilityState === 'hidden') {
        return;
      }
      const wholeSec = Math.floor(hasValidCur ? curSec : bgCurrentTimeSecRef.current);
      const wholeDur = Math.floor(hasValidDur ? durSec : bgDurationSecRef.current);
      const now = getMonotonicMs();
      if (
        !force &&
        wholeSec === lastBgUiSecRef.current &&
        (!hasValidDur || wholeDur === Math.floor(prevDur))
      ) {
        return;
      }
      if (!force && now - lastBgUiTimeSyncMsRef.current < BG_SEEKBAR_INTERVAL_MS) {
        return;
      }
      lastBgUiTimeSyncMsRef.current = now;
      lastBgUiSecRef.current = wholeSec;
      setBgPlayback((prev) => {
        if (!prev.isActive) return prev;
        const resolvedDur = wholeDur > 0 ? wholeDur : Math.floor(prev.durationSec || 0);
        if (
          Math.floor(prev.currentTimeSec ?? 0) === wholeSec &&
          Math.floor(prev.durationSec ?? 0) === resolvedDur
        ) {
          return prev;
        }
        return {
          ...prev,
          currentTimeSec: wholeSec,
          durationSec: resolvedDur,
        };
      });
    },
    [getMonotonicMs],
  );

  // Dedicated drift-corrected 1Hz (1000ms) UI seekbar clock while background audio is active
  // and the MP3 seekbar is actually mounted & visible. Underlying engines (HTML5 timeupdate
  // ~4-15Hz, YT fallback poll) write strictly to refs so React never re-renders faster than 1Hz
  // and executes 0Hz UI ticks while paused, hidden, minimized, or on another tab.
  useEffect(() => {
    if (!bgPlayback.isActive || !isMp3SeekbarMounted) return;

    const readLiveBgProgress = (): { cur: number; dur: number } => {
      if (bgAudioEngineRef.current === 'yt_fallback' && ytBgPlayerRef.current) {
        const cur = Math.max(
          0,
          Number(ytBgPlayerRef.current.getCurrentTime?.() ?? bgCurrentTimeSecRef.current ?? 0),
        );
        const dur = Math.max(
          0,
          Number(ytBgPlayerRef.current.getDuration?.() ?? bgDurationSecRef.current ?? 0),
        );
        return { cur, dur };
      }
      const audio = bgAudioRef.current;
      if (audio && bgAudioEngineRef.current === 'html5' && audio.src && audio.src !== SILENT_UNLOCK_WAV) {
        const cur = Number.isFinite(audio.currentTime) ? audio.currentTime : bgCurrentTimeSecRef.current;
        const dur =
          Number.isFinite(audio.duration) && audio.duration > 0
            ? audio.duration
            : bgDurationSecRef.current;
        return { cur, dur };
      }
      return { cur: bgCurrentTimeSecRef.current, dur: bgDurationSecRef.current };
    };

    const hydrateNow = () => {
      if (typeof document !== 'undefined' && document.visibilityState === 'hidden') return;
      const { cur, dur } = readLiveBgProgress();
      commitBgUiTime(cur, dur > 0 ? dur : undefined, true);
    };

    // Hydrate immediately when opening/returning to the MP3 seekbar (even if paused)
    hydrateNow();
    if (!bgPlayback.isPlaying) return;

    let timerId: number | null = null;
    let cancelled = false;

    const stopClock = () => {
      if (timerId !== null) {
        window.clearTimeout(timerId);
        timerId = null;
      }
    };

    const scheduleNext = (delayMs: number) => {
      stopClock();
      if (cancelled) return;
      if (typeof document !== 'undefined' && document.visibilityState === 'hidden') return;
      const safeDelay = Math.max(16, Math.round(delayMs));
      const targetAt = getMonotonicMs() + safeDelay;
      timerId = window.setTimeout(() => {
        timerId = null;
        if (cancelled) return;
        if (typeof document !== 'undefined' && document.visibilityState === 'hidden') return;
        const now = getMonotonicMs();
        const elapsedSinceLastCommit = now - lastBgUiTimeSyncMsRef.current;
        if (elapsedSinceLastCommit < BG_SEEKBAR_INTERVAL_MS - 15) {
          scheduleNext(BG_SEEKBAR_INTERVAL_MS - elapsedSinceLastCommit);
          return;
        }
        const { cur, dur } = readLiveBgProgress();
        commitBgUiTime(cur, dur > 0 ? dur : undefined, true);
        const overshoot = Math.min(250, Math.max(0, getMonotonicMs() - targetAt));
        scheduleNext(BG_SEEKBAR_INTERVAL_MS - overshoot);
      }, safeDelay);
    };

    const onVisibilityChange = () => {
      if (document.visibilityState === 'hidden') {
        stopClock();
      } else {
        hydrateNow();
        scheduleNext(BG_SEEKBAR_INTERVAL_MS);
      }
    };

    scheduleNext(BG_SEEKBAR_INTERVAL_MS);
    document.addEventListener('visibilitychange', onVisibilityChange);
    return () => {
      cancelled = true;
      stopClock();
      document.removeEventListener('visibilitychange', onVisibilityChange);
    };
  }, [bgPlayback.isActive, bgPlayback.isPlaying, isMp3SeekbarMounted, commitBgUiTime, getMonotonicMs]);

  const syncMediaSessionPosition = useCallback((audio: HTMLAudioElement, force = false) => {
    if (!('mediaSession' in navigator) || typeof navigator.mediaSession.setPositionState !== 'function')
      return;
    const now = Date.now();
    if (!force && now - lastMediaSessionSyncMsRef.current < MEDIA_SESSION_THROTTLE_MS) {
      return;
    }
    const dur = audio.duration;
    const pos = audio.currentTime;
    if (Number.isFinite(dur) && dur > 0 && Number.isFinite(pos) && pos >= 0 && pos <= dur) {
      try {
        navigator.mediaSession.setPositionState({
          duration: dur,
          playbackRate: audio.playbackRate || 1,
          position: pos,
        });
        lastMediaSessionSyncMsRef.current = now;
      } catch {
        // ignore unsupported browser edge cases
      }
    }
  }, []);

  const destroyYtBgAudioFallback = useCallback(() => {
    if (ytBgPollTimerRef.current !== null) {
      window.clearInterval(ytBgPollTimerRef.current);
      ytBgPollTimerRef.current = null;
    }
    safeDestroyYtPlayer(ytBgPlayerRef);
    const host = ytBgHostRef.current;
    if (host) {
      while (host.firstChild) {
        host.removeChild(host.firstChild);
      }
    }
  }, []);

  useEffect(() => {
    return () => {
      destroyYtBgAudioFallback();
    };
  }, [destroyYtBgAudioFallback]);

  const stopBackgroundPlay = useCallback(() => {
    bgStreamSessionRef.current += 1;
    bgPrefetchAbortRef.current?.abort();
    bgPrefetchAbortRef.current = null;
    if (bgPreloadBlobUrlRef.current) {
      URL.revokeObjectURL(bgPreloadBlobUrlRef.current);
      bgPreloadBlobUrlRef.current = null;
    }
    bgUserPausedRef.current = true;
    bgAudioEngineRef.current = 'none';
    bgCandidateUrlsRef.current = [];
    bgCandidateIdxRef.current = 0;
    bgPendingSeekSecRef.current = 0;
    bgCurrentTimeSecRef.current = 0;
    bgDurationSecRef.current = 0;
    lastBgUiTimeSyncMsRef.current = 0;
    lastBgUiSecRef.current = -1;
    lastMediaSessionSyncMsRef.current = 0;
    bgActiveItemRef.current = null;
    destroyYtBgAudioFallback();
    const audio = bgAudioRef.current;
    if (audio) {
      audio.pause();
      audio.removeAttribute('src');
      audio.load();
    }
    if ('mediaSession' in navigator) {
      try {
        navigator.mediaSession.playbackState = 'none';
      } catch {
        // ignore
      }
    }
    setBgPlayback(DEFAULT_BG_AUDIO);
  }, [destroyYtBgAudioFallback]);

  const syncDirectOrYtMediaSessionPosition = useCallback(
    (curSec: number, durSec: number, rate: number, force = false) => {
      if (
        !('mediaSession' in navigator) ||
        typeof navigator.mediaSession.setPositionState !== 'function'
      )
        return;
      const now = Date.now();
      if (!force && now - lastMediaSessionSyncMsRef.current < MEDIA_SESSION_THROTTLE_MS) {
        return;
      }
      if (
        Number.isFinite(durSec) &&
        durSec > 0 &&
        Number.isFinite(curSec) &&
        curSec >= 0 &&
        curSec <= durSec
      ) {
        try {
          navigator.mediaSession.setPositionState({
            duration: durSec,
            playbackRate: rate || 1,
            position: curSec,
          });
          lastMediaSessionSyncMsRef.current = now;
        } catch {
          // ignore
        }
      }
    },
    [],
  );

  const seekMp3 = (sec: number) => {
    if (!Number.isFinite(sec)) return;
    const safeSec = Math.max(0, sec);
    bgPendingSeekSecRef.current = safeSec;
    if (bgAudioEngineRef.current === 'yt_fallback' && ytBgPlayerRef.current) {
      ytBgPlayerRef.current.seekTo?.(safeSec, true);
      const dur = Number(ytBgPlayerRef.current.getDuration?.() || bgDurationSecRef.current || 0);
      commitBgUiTime(safeSec, dur > 0 ? dur : undefined, true);
      syncDirectOrYtMediaSessionPosition(safeSec, dur, safety.playbackSpeed, true);
      return;
    }
    const audio = bgAudioRef.current;
    if (!audio) return;
    audio.currentTime = safeSec;
    commitBgUiTime(safeSec, Number.isFinite(audio.duration) ? audio.duration : undefined, true);
    syncMediaSessionPosition(audio, true);
  };

  const registerBgMediaSession = useCallback(
    (item: MediaItem) => {
      if (!('mediaSession' in navigator)) return;
      try {
        navigator.mediaSession.metadata = new MediaMetadata({
          title: item.title,
          artist: item.channel,
          album: `${adminConfig.appDisplayName} • Background Audio`,
          artwork: item.thumbnailUrl
            ? [
                { src: item.thumbnailUrl, sizes: '480x360', type: 'image/jpeg' },
                { src: item.thumbnailUrl, sizes: '512x512', type: 'image/jpeg' },
              ]
            : [],
        });
        navigator.mediaSession.playbackState = 'playing';
      } catch {
        // ignore metadata errors on legacy engines
      }
      const safeHandler = (action: MediaSessionAction, fn: MediaSessionActionHandler) => {
        try {
          navigator.mediaSession.setActionHandler(action, fn);
        } catch {
          // some actions unsupported on older browsers
        }
      };
      safeHandler('play', () => {
        bgUserPausedRef.current = false;
        if (bgAudioEngineRef.current === 'yt_fallback' && ytBgPlayerRef.current) {
          ytBgPlayerRef.current.unMute?.();
          ytBgPlayerRef.current.setVolume?.(100);
          ytBgPlayerRef.current.playVideo?.();
        } else {
          bgAudioRef.current?.play().catch(() => undefined);
        }
      });
      safeHandler('pause', () => {
        bgUserPausedRef.current = true;
        if (bgAudioEngineRef.current === 'yt_fallback' && ytBgPlayerRef.current) {
          ytBgPlayerRef.current.pauseVideo?.();
        } else {
          bgAudioRef.current?.pause();
        }
      });
      safeHandler('seekto', (details) => {
        if (typeof details.seekTime === 'number') seekMp3(details.seekTime);
      });
      safeHandler('seekbackward', (details) => {
        const cur =
          bgAudioEngineRef.current === 'yt_fallback'
            ? Number(ytBgPlayerRef.current?.getCurrentTime?.() || 0)
            : bgAudioRef.current?.currentTime || 0;
        seekMp3(cur - (details.seekOffset || 10));
      });
      safeHandler('seekforward', (details) => {
        const cur =
          bgAudioEngineRef.current === 'yt_fallback'
            ? Number(ytBgPlayerRef.current?.getCurrentTime?.() || 0)
            : bgAudioRef.current?.currentTime || 0;
        seekMp3(cur + (details.seekOffset || 10));
      });
      safeHandler('previoustrack', () => {
        const cur =
          bgAudioEngineRef.current === 'yt_fallback'
            ? Number(ytBgPlayerRef.current?.getCurrentTime?.() || 0)
            : bgAudioRef.current?.currentTime || 0;
        if (cur > 4) seekMp3(0);
        else handlePrevBgRef.current();
      });
      safeHandler('nexttrack', () => handleNextRef.current());
      safeHandler('stop', () => stopBackgroundPlay());
    },
    [adminConfig.appDisplayName, stopBackgroundPlay],
  );

  const startYtBgAudioFallback = useCallback(
    async (
      item: MediaItem,
      startSec: number,
      sessionId: number,
      keepPlayerOpen: boolean,
      hostDomain: 'youtube-nocookie' | 'youtube' = 'youtube-nocookie',
    ): Promise<boolean> => {
      const cleanId = item.id.replace(/[^a-zA-Z0-9_-]/g, '');
      if (item.source === 'OFFLINE_LOCAL' || !/^[a-zA-Z0-9_-]{11}$/.test(cleanId)) {
        stopBackgroundPlay();
        setStatusBanner('Audio playback is unavailable for this item.');
        return false;
      }

      const audio = bgAudioRef.current;
      if (audio) {
        audio.pause();
        audio.removeAttribute('src');
        audio.load();
      }
      destroyYtBgAudioFallback();

      const hostEl = ytBgHostRef.current;
      if (!hostEl || sessionId !== bgStreamSessionRef.current) {
        return false;
      }

      bgAudioEngineRef.current = 'yt_fallback';
      const embedHost =
        hostDomain === 'youtube' ? 'https://www.youtube.com' : 'https://www.youtube-nocookie.com';
      const safeStart = Math.max(0, Math.floor(startSec || 0));
      const origin =
        typeof window !== 'undefined' && /^https?:\/\//i.test(window.location.origin)
          ? `&origin=${encodeURIComponent(window.location.origin)}`
          : '';
      const iframe = document.createElement('iframe');
      iframe.id = 'tricka4if-yt-bg-audio-frame';
      iframe.src = `${embedHost}/embed/${cleanId}?autoplay=1&playsinline=1&rel=0&modestbranding=1&enablejsapi=1${
        safeStart > 0 ? `&start=${safeStart}` : ''
      }${origin}`;
      iframe.title = `${item.title || 'Audio'} (Audio-Only Mode)`;
      iframe.allow = 'autoplay; encrypted-media';
      iframe.setAttribute('playsinline', '1');
      iframe.referrerPolicy = 'strict-origin-when-cross-origin';
      iframe.style.width = '200px';
      iframe.style.height = '200px';
      iframe.style.border = '0';
      hostEl.appendChild(iframe);

      setBgPlayback((p) => ({
        ...p,
        isActive: true,
        isPreparing: true,
        isPlaying: false,
        playbackEngine: 'embed',
        error: null,
        currentTimeSec: safeStart,
        durationSec: item.durationSec || p.durationSec || 0,
      }));

      await ensureYouTubeIframeApi();
      if (
        sessionId !== bgStreamSessionRef.current ||
        !window.YT?.Player ||
        !document.getElementById('tricka4if-yt-bg-audio-frame')
      ) {
        return false;
      }

      const startPollLoop = () => {
        if (ytBgPollTimerRef.current !== null) return;
        ytBgPollTimerRef.current = window.setInterval(() => {
          if (sessionId !== bgStreamSessionRef.current || bgAudioEngineRef.current !== 'yt_fallback')
            return;
          const yt = ytBgPlayerRef.current;
          if (!yt) return;
          const cur = Math.max(0, Number(yt.getCurrentTime?.() || 0));
          const dur = Math.max(0, Number(yt.getDuration?.() || item.durationSec || 0));
          bgCurrentTimeSecRef.current = cur;
          bgPendingSeekSecRef.current = Math.floor(cur);
          if (dur > 0) bgDurationSecRef.current = dur;
          syncDirectOrYtMediaSessionPosition(cur, dur, safety.playbackSpeed, false);
        }, 1000);
      };

      try {
        ytBgPlayerRef.current = new window.YT.Player(iframe, {
          host: embedHost,
          events: {
            onReady: (ev: {
              target: {
                unMute?: () => void;
                setVolume?: (v: number) => void;
                setPlaybackRate?: (r: number) => void;
                seekTo?: (s: number, a: boolean) => void;
                playVideo?: () => void;
                getDuration?: () => number;
                getPlayerState?: () => number;
              };
            }) => {
              if (sessionId !== bgStreamSessionRef.current || bgAudioEngineRef.current !== 'yt_fallback')
                return;
              try {
                ev.target.unMute?.();
                ev.target.setVolume?.(100);
                ev.target.setPlaybackRate?.(safety.playbackSpeed);
                if (safeStart > 1) ev.target.seekTo?.(safeStart, true);
                ev.target.playVideo?.();
              } catch {
                // ignore mobile autoplay lock
              }
              startPollLoop();
              window.setTimeout(() => {
                if (sessionId !== bgStreamSessionRef.current || bgAudioEngineRef.current !== 'yt_fallback')
                  return;
                const st =
                  typeof ev.target.getPlayerState === 'function' ? ev.target.getPlayerState() : -1;
                const dur = Math.max(0, Number(ev.target.getDuration?.() || item.durationSec || 0));
                if (st !== 1 && st !== 3) {
                  setBgPlayback((p) => ({
                    ...p,
                    isPreparing: false,
                    isPlaying: false,
                    autoplayBlocked: true,
                    playbackEngine: 'embed',
                    durationSec: dur > 0 ? dur : p.durationSec,
                    error: 'Tap Play MP3 to allow browser audio.',
                  }));
                }
              }, 3500);
            },
            onStateChange: (ev: { data: number }) => {
              if (sessionId !== bgStreamSessionRef.current || bgAudioEngineRef.current !== 'yt_fallback')
                return;
              const st = ev.data;
              if (st === 1) {
                const dur = Math.max(
                  0,
                  Number(ytBgPlayerRef.current?.getDuration?.() || item.durationSec || 0),
                );
                const cur = Math.max(
                  0,
                  Number(ytBgPlayerRef.current?.getCurrentTime?.() || safeStart),
                );
                bgCurrentTimeSecRef.current = cur;
                if (dur > 0) bgDurationSecRef.current = dur;
                lastBgUiSecRef.current = Math.floor(cur);
                lastBgUiTimeSyncMsRef.current = getMonotonicMs();
                startPollLoop();
                setBgPlayback((p) => ({
                  ...p,
                  isActive: true,
                  isPreparing: false,
                  isPlaying: true,
                  playbackEngine: 'embed',
                  error: null,
                  currentTimeSec: Math.floor(cur),
                  durationSec: dur > 0 ? dur : p.durationSec,
                }));
                registerBgMediaSession(item);
                syncDirectOrYtMediaSessionPosition(cur, dur, safety.playbackSpeed, true);
                setStatusBanner(
                  bgKeepPlayerOpenRef.current
                    ? `MP3 Audio-Only Mode active (Video OFF): ${item.title.slice(0, 34)}`
                    : `Background Audio active: ${item.title.slice(0, 38)}`,
                );
              } else if (st === 2) {
                const cur = Math.max(
                  0,
                  Number(ytBgPlayerRef.current?.getCurrentTime?.() || bgCurrentTimeSecRef.current),
                );
                const dur = Math.max(
                  0,
                  Number(ytBgPlayerRef.current?.getDuration?.() || bgDurationSecRef.current || 0),
                );
                bgCurrentTimeSecRef.current = cur;
                setBgPlayback((p) => ({
                  ...p,
                  isPreparing: false,
                  isPlaying: false,
                  currentTimeSec: Math.floor(cur),
                }));
                if ('mediaSession' in navigator) {
                  try {
                    navigator.mediaSession.playbackState = 'paused';
                  } catch {
                    // ignore
                  }
                }
                syncDirectOrYtMediaSessionPosition(cur, dur, safety.playbackSpeed, true);
              } else if (st === 0) {
                bgEndedHandlerRef.current();
              }
            },
            onError: () => {
              if (sessionId !== bgStreamSessionRef.current || bgAudioEngineRef.current !== 'yt_fallback')
                return;
              if (hostDomain === 'youtube-nocookie') {
                void startYtBgAudioFallback(item, safeStart, sessionId, keepPlayerOpen, 'youtube');
                return;
              }
              destroyYtBgAudioFallback();
              bgActiveItemRef.current = item;
              setBgPlayback((p) => ({
                ...p,
                isActive: true,
                isPreparing: false,
                isPlaying: false,
                playbackEngine: 'embed',
                mediaId: item.id,
                title: item.title,
                channel: item.channel,
                error: 'Direct audio stream unavailable. Retrying alternate source or switch to MP4.',
              }));
              setStatusBanner(
                'Trying alternate audio source — tap Next or switch to MP4 if needed.',
              );
            },
          },
        });
        return true;
      } catch {
        destroyYtBgAudioFallback();
        bgActiveItemRef.current = item;
        setBgPlayback((p) => ({
          ...p,
          isActive: true,
          isPreparing: false,
          isPlaying: false,
          playbackEngine: 'embed',
          error: 'Could not initialize audio playback. Tap Retry MP3.',
        }));
        setStatusBanner('Could not initialize audio-only playback.');
        return false;
      }
    },
    [
      destroyYtBgAudioFallback,
      getMonotonicMs,
      registerBgMediaSession,
      safety.playbackSpeed,
      stopBackgroundPlay,
      syncDirectOrYtMediaSessionPosition,
    ],
  );

  const toggleBackgroundPlayPause = () => {
    const liveSec =
      bgCurrentTimeSecRef.current || bgPlayback.currentTimeSec || bgPendingSeekSecRef.current || 0;

    // 1) Synchronous user-gesture unlock when browser autoplay paused an ALREADY loaded player!
    if (bgPlayback.autoplayBlocked) {
      if (bgAudioEngineRef.current === 'yt_fallback' && ytBgPlayerRef.current) {
        bgUserPausedRef.current = false;
        try {
          ytBgPlayerRef.current.unMute?.();
          ytBgPlayerRef.current.setVolume?.(100);
          if (liveSec > 1) ytBgPlayerRef.current.seekTo?.(liveSec, true);
          ytBgPlayerRef.current.playVideo?.();
        } catch {
          // fall through
        }
        setBgPlayback((p) => ({
          ...p,
          isPreparing: false,
          autoplayBlocked: false,
          error: null,
        }));
        return;
      }
      const audioBlocked = bgAudioRef.current;
      if (audioBlocked && audioBlocked.src && audioBlocked.src !== SILENT_UNLOCK_WAV) {
        bgUserPausedRef.current = false;
        audioBlocked.loop = false;
        audioBlocked.muted = false;
        setBgPlayback((p) => ({
          ...p,
          isPreparing: false,
          autoplayBlocked: false,
          error: null,
        }));
        audioBlocked.play().catch(() => {
          if (bgActiveItemRef.current) {
            void startYtBgAudioFallback(
              bgActiveItemRef.current,
              liveSec,
              bgStreamSessionRef.current,
              Boolean(currentMedia && playbackMode === 'MP3'),
            );
          }
        });
        return;
      }
    }

    if (bgPlayback.error && (bgActiveItemRef.current || currentMedia)) {
      const target = bgActiveItemRef.current || currentMedia!;
      void startMp3AudioEngine(
        target,
        Boolean(currentMedia && playbackMode === 'MP3'),
        liveSec,
      );
      return;
    }

    if (bgAudioEngineRef.current === 'yt_fallback' && ytBgPlayerRef.current) {
      const yt = ytBgPlayerRef.current;
      const st =
        typeof yt.getPlayerState === 'function' ? yt.getPlayerState() : bgPlayback.isPlaying ? 1 : 2;
      if (st === 1 || bgPlayback.isPlaying) {
        bgUserPausedRef.current = true;
        yt.pauseVideo?.();
        setBgPlayback((p) => ({ ...p, isPreparing: false, isPlaying: false, autoplayBlocked: false }));
      } else {
        bgUserPausedRef.current = false;
        yt.unMute?.();
        yt.setVolume?.(100);
        yt.playVideo?.();
        setBgPlayback((p) => ({ ...p, isPreparing: false, autoplayBlocked: false, error: null }));
      }
      return;
    }

    const audio = bgAudioRef.current;
    if (audio && audio.src && audio.src !== SILENT_UNLOCK_WAV) {
      if (audio.paused) {
        bgUserPausedRef.current = false;
        audio.play().catch(() => {
          if (bgActiveItemRef.current) {
            void startYtBgAudioFallback(
              bgActiveItemRef.current,
              liveSec,
              bgStreamSessionRef.current,
              Boolean(currentMedia && playbackMode === 'MP3'),
            );
          }
        });
      } else {
        bgUserPausedRef.current = true;
        audio.pause();
      }
      return;
    }

    if (bgActiveItemRef.current || currentMedia) {
      const target = bgActiveItemRef.current || currentMedia!;
      void startMp3AudioEngine(
        target,
        Boolean(currentMedia && playbackMode === 'MP3'),
        liveSec,
      );
    }
  };

  const tryNextBgCandidate = useCallback(() => {
    if (bgAudioEngineRef.current !== 'html5') return false;
    const audio = bgAudioRef.current;
    const urls = bgCandidateUrlsRef.current;
    const nextIdx = bgCandidateIdxRef.current + 1;
    // Preserve exact playback timestamp so mirror switches NEVER rewind to 0:00 at 10-40s!
    const resumeAtSec = Math.max(
      0,
      Math.floor(
        (audio && Number.isFinite(audio.currentTime) && audio.currentTime > 1
          ? audio.currentTime
          : 0) ||
          bgCurrentTimeSecRef.current ||
          bgPendingSeekSecRef.current ||
          0,
      ),
    );
    bgPendingSeekSecRef.current = resumeAtSec;
    if (!audio || nextIdx >= urls.length) {
      const activeItem = bgActiveItemRef.current;
      if (
        activeItem &&
        activeItem.source !== 'OFFLINE_LOCAL' &&
        /^[a-zA-Z0-9_-]{11}$/.test(activeItem.id)
      ) {
        void startYtBgAudioFallback(
          activeItem,
          resumeAtSec,
          bgStreamSessionRef.current,
          bgKeepPlayerOpenRef.current,
        );
        return true;
      }
      stopBackgroundPlay();
      setStatusBanner('MP3 audio stream unavailable for this video right now.');
      return false;
    }
    bgCandidateIdxRef.current = nextIdx;
    audio.loop = false;
    audio.src = urls[nextIdx];
    audio.playbackRate = safety.playbackSpeed;
    audio.play().catch(() => undefined);
    return true;
  }, [safety.playbackSpeed, startYtBgAudioFallback, stopBackgroundPlay]);

  useEffect(() => {
    const handleBackgroundLifecycle = () => {
      if (!bgActiveItemRef.current) return;
      const isVisible = document.visibilityState === 'visible';
      if (isVisible) {
        bgHiddenAutoResumeCountRef.current = 0;
      }

      if (bgAudioEngineRef.current === 'yt_fallback' && ytBgPlayerRef.current) {
        const yt = ytBgPlayerRef.current;
        const st = typeof yt.getPlayerState === 'function' ? yt.getPlayerState() : -1;
        const cur = Math.max(0, Number(yt.getCurrentTime?.() || bgCurrentTimeSecRef.current || 0));
        const dur = Math.max(0, Number(yt.getDuration?.() || bgDurationSecRef.current || 0));
        bgCurrentTimeSecRef.current = cur;
        if (dur > 0) bgDurationSecRef.current = dur;
        if (
          !isVisible &&
          !bgUserPausedRef.current &&
          st !== 1 &&
          st !== 0 &&
          bgHiddenAutoResumeCountRef.current < 4
        ) {
          const now = Date.now();
          if (now - lastBgAutoResumeMsRef.current > 1200) {
            lastBgAutoResumeMsRef.current = now;
            bgHiddenAutoResumeCountRef.current += 1;
            try {
              yt.unMute?.();
              yt.setVolume?.(100);
              yt.playVideo?.();
            } catch {
              // ignore
            }
          }
        }
        if ('mediaSession' in navigator) {
          try {
            navigator.mediaSession.playbackState = st === 1 ? 'playing' : 'paused';
            syncDirectOrYtMediaSessionPosition(cur, dur, safety.playbackSpeed, true);
          } catch {
            // ignore
          }
        }
        return;
      }

      const audio = bgAudioRef.current;
      if (!audio || bgAudioEngineRef.current !== 'html5') return;
      if (Number.isFinite(audio.currentTime)) {
        bgCurrentTimeSecRef.current = audio.currentTime;
      }
      if (Number.isFinite(audio.duration) && audio.duration > 0) {
        bgDurationSecRef.current = audio.duration;
      }
      if (
        !isVisible &&
        !bgUserPausedRef.current &&
        audio.src &&
        audio.src !== SILENT_UNLOCK_WAV &&
        audio.paused &&
        !audio.ended &&
        bgHiddenAutoResumeCountRef.current < 4
      ) {
        const now = Date.now();
        if (now - lastBgAutoResumeMsRef.current > 1200) {
          lastBgAutoResumeMsRef.current = now;
          bgHiddenAutoResumeCountRef.current += 1;
          audio.play().catch(() => undefined);
        }
      }
      if ('mediaSession' in navigator) {
        try {
          navigator.mediaSession.playbackState = audio.paused ? 'paused' : 'playing';
          syncMediaSessionPosition(audio, true);
        } catch {
          // ignore
        }
      }
    };
    document.addEventListener('visibilitychange', handleBackgroundLifecycle);
    window.addEventListener('pagehide', handleBackgroundLifecycle);
    window.addEventListener('pageshow', handleBackgroundLifecycle);
    return () => {
      document.removeEventListener('visibilitychange', handleBackgroundLifecycle);
      window.removeEventListener('pagehide', handleBackgroundLifecycle);
      window.removeEventListener('pageshow', handleBackgroundLifecycle);
    };
  }, [
    safety.playbackSpeed,
    syncDirectOrYtMediaSessionPosition,
    syncMediaSessionPosition,
  ]);

  useEffect(() => {
    if (webBanStatus?.isBanned) {
      stopBackgroundPlay();
      setCurrentMedia(null);
      setIsMiniPlayer(false);
      setShowHiddenController(false);
    }
  }, [webBanStatus?.isBanned, stopBackgroundPlay]);

  // Unified Firestore startup activation gate check (APK + Web parity)
  useEffect(() => {
    let active = true;
    checkWebStartupAccess(apiBase)
      .then((nextState) => {
        if (!active) return;
        setActivationState(nextState);
        if (nextState.status === 'blocked') {
          setWebBanStatus(nextState.ban);
        }
      })
      .catch(() => {
        if (!active) return;
        setActivationState((prev) =>
          prev.status === 'allowed'
            ? prev
            : {
                status: 'requires_activation',
                errorMessage: 'Could not verify activation right now. Please try again.',
                deviceId: '',
                ipAddress: 'unknown',
                attemptsUsed: 0,
                maxAttempts: 2,
              },
        );
      });
    return () => {
      active = false;
    };
  }, [apiBase, activationCheckTick]);

  // Re-evaluate startup gate if verified Master Admin signs out
  useEffect(() => {
    if (
      activationState.status === 'allowed' &&
      activationState.reason === 'ADMIN_VERIFIED' &&
      !adminSession?.emailVerified
    ) {
      setActivationCheckTick((v) => v + 1);
    }
  }, [activationState, adminSession?.emailVerified]);

  // Real-time Firestore ban/unblock listener (mirrors Android observeCurrentClientBan)
  useEffect(() => {
    return observeWebClientBanLive(apiBase, (event) => {
      if (event.isBanned && event.ban) {
        stopBackgroundPlay();
        setCurrentMedia(null);
        setIsMiniPlayer(false);
        setShowHiddenController(false);
        setWebBanStatus(event.ban);
        setActivationState({ status: 'blocked', ban: event.ban });
      } else if (event.unblocked) {
        setWebBanStatus(null);
        setBanCheckVersion((v) => v + 1);
        setActivationCheckTick((v) => v + 1);
      }
    });
  }, [apiBase, stopBackgroundPlay]);

  // Real-time Firestore active code listener (disabling/revoking/platform toggle in APK locks Web instantly)
  const activeLicenseCode =
    activationState.status === 'allowed' && activationState.reason !== 'ADMIN_VERIFIED'
      ? activationState.code
      : '';
  useEffect(() => {
    if (!activeLicenseCode) return;
    return observeWebActiveCodeStatus(activeLicenseCode, (revokedState) => {
      stopBackgroundPlay();
      setCurrentMedia(null);
      setIsMiniPlayer(false);
      setActivationState(revokedState);
    });
  }, [activeLicenseCode, stopBackgroundPlay]);

  useEffect(() => {
    const audio = bgAudioRef.current;
    if (audio) {
      audio.playbackRate = safety.playbackSpeed;
      if (bgAudioEngineRef.current === 'html5' && audio.src && audio.src !== SILENT_UNLOCK_WAV) {
        syncMediaSessionPosition(audio, true);
      }
    }
    try {
      if (bgAudioEngineRef.current === 'yt_fallback' && ytBgPlayerRef.current) {
        ytBgPlayerRef.current.setPlaybackRate?.(safety.playbackSpeed);
        syncDirectOrYtMediaSessionPosition(
          Number(ytBgPlayerRef.current.getCurrentTime?.() || bgCurrentTimeSecRef.current || 0),
          Number(ytBgPlayerRef.current.getDuration?.() || bgDurationSecRef.current || 0),
          safety.playbackSpeed,
          true,
        );
      }
    } catch {
      // ignore
    }
  }, [safety.playbackSpeed, syncDirectOrYtMediaSessionPosition, syncMediaSessionPosition]);

  const resolveStreamsFast = useCallback(
    async (
      videoId: string,
      timeoutMs = 10000,
      forceFresh = false,
      mode: 'all' | 'audio' | 'video' | 'download' | 'unblock' = 'all',
      options?: { rotate?: boolean; excludeHosts?: string[] },
    ): Promise<Record<string, unknown>> => {
      const cleanId = videoId.trim().replace(/_(mp4|mp3)$/i, '');
      if (!cleanId) return {};
      const rotateRequested = Boolean(options?.rotate || (options?.excludeHosts && options.excludeHosts.length > 0));
      const effectiveForceFresh = forceFresh || rotateRequested;
      const cacheKey = `${cleanId}:${mode}`;
      const now = Date.now();
      if (effectiveForceFresh) {
        streamCacheRef.current.delete(cacheKey);
        streamCacheRef.current.delete(`${cleanId}:all`);
      } else {
        const cached =
          streamCacheRef.current.get(cacheKey) || streamCacheRef.current.get(`${cleanId}:all`);
        if (cached && now - cached.at < 900_000) {
          return cached.data;
        }
        const existing = inflightStreamRef.current.get(cacheKey);
        if (existing) return existing;
      }

      let reqPromise: Promise<Record<string, unknown>> | null = null;
      reqPromise = (async () => {
        const ctrl = new AbortController();
        const timer = window.setTimeout(() => ctrl.abort(), timeoutMs);
        try {
          const freshParam = effectiveForceFresh ? '&fresh=1' : '';
          const modeParam = mode !== 'all' ? `&mode=${mode}` : '';
          const rotateParam = rotateRequested ? '&rotate=1' : '';
          const excludeParam =
            options?.excludeHosts && options.excludeHosts.length > 0
              ? `&excludeHosts=${encodeURIComponent(options.excludeHosts.slice(0, 8).join(','))}`
              : '';
          const res = await fetchApiWithEdgeFallback(
            `/api/yt?action=streams&v=${encodeURIComponent(cleanId)}${modeParam}${freshParam}${rotateParam}${excludeParam}`,
            { signal: ctrl.signal },
          );
          if (!res.ok) {
            throw new Error(`HTTP ${res.status}`);
          }
          const json = (await res.json()) as Record<string, unknown>;
          const hasStreams =
            (Array.isArray(json.audioCandidates) && json.audioCandidates.length > 0) ||
            (Array.isArray(json.videoCandidates) && json.videoCandidates.length > 0) ||
            Boolean(json.streamUrl) ||
            Boolean(json.audioUrl);
          if (hasStreams) {
            if (streamCacheRef.current.size >= 64) {
              const oldestKey = streamCacheRef.current.keys().next().value;
              if (oldestKey) streamCacheRef.current.delete(oldestKey);
            }
            streamCacheRef.current.set(cacheKey, { at: Date.now(), data: json });
          }
          return json;
        } finally {
          window.clearTimeout(timer);
          if (reqPromise && inflightStreamRef.current.get(cacheKey) === reqPromise) {
            inflightStreamRef.current.delete(cacheKey);
          }
        }
      })();

      if (!effectiveForceFresh) {
        inflightStreamRef.current.set(cacheKey, reqPromise);
      }
      return reqPromise;
    },
    [fetchApiWithEdgeFallback],
  );

  const startMp3AudioEngine = async (item: MediaItem, keepPlayerOpen: boolean, startSec = 0) => {
    const sessionId = ++bgStreamSessionRef.current;
    bgPrefetchAbortRef.current?.abort();
    bgPrefetchAbortRef.current = null;
    if (bgPreloadBlobUrlRef.current) {
      URL.revokeObjectURL(bgPreloadBlobUrlRef.current);
      bgPreloadBlobUrlRef.current = null;
    }
    bgKeepPlayerOpenRef.current = keepPlayerOpen;
    bgUserPausedRef.current = false;
    lastBgAutoResumeMsRef.current = 0;
    bgHiddenAutoResumeCountRef.current = 0;
    bgAudioEngineRef.current = 'none';
    bgActiveItemRef.current = item;
    bgPendingSeekSecRef.current = Math.max(0, Math.floor(startSec || 0));
    bgCurrentTimeSecRef.current = bgPendingSeekSecRef.current;
    bgDurationSecRef.current = item.durationSec || 0;
    lastBgUiSecRef.current = bgPendingSeekSecRef.current;
    lastBgUiTimeSyncMsRef.current = getMonotonicMs();
    lastMediaSessionSyncMsRef.current = 0;
    destroyYtBgAudioFallback();

    if (keepPlayerOpen) {
      setPlaybackMode('MP3');
      setCurrentMedia(item);
      setIsMiniPlayer(false);
      setActiveTab('EXPLORE');
      setStatusBanner(null);
    } else {
      setCurrentMedia(null);
      setIsMiniPlayer(false);
      setStatusBanner(null);
    }

    const audioEl = bgAudioRef.current;
    if (audioEl && (!audioEl.currentSrc || audioEl.paused)) {
      try {
        audioEl.loop = true;
        audioEl.src = SILENT_UNLOCK_WAV;
        audioEl.muted = false;
        const unlockPromise = audioEl.play();
        if (unlockPromise && typeof unlockPromise.catch === 'function') {
          unlockPromise.catch(() => undefined);
        }
      } catch {
        // ignore unlock edge cases
      }
    }

    registerBgMediaSession(item);

    setBgPlayback({
      isActive: true,
      isPlaying: false,
      isPreparing: true,
      autoplayBlocked: false,
      playbackEngine: 'direct',
      mediaId: item.id,
      title: item.title,
      channel: item.channel,
      error: null,
      currentTimeSec: bgPendingSeekSecRef.current,
      durationSec: item.durationSec || 0,
    });

    try {
      const candidateUrls: string[] = [];
      const rawAudioCandidates: StreamCandidate[] = [];
      const addRawAudioUnique = (cand: StreamCandidate) => {
        const clean = String(cand?.url || '').trim();
        if (!clean || isHlsStream(clean, cand.mimeType)) return;
        if (!rawAudioCandidates.some((existing) => existing.url === clean)) {
          rawAudioCandidates.push({ ...cand, url: clean });
        }
      };
      const addProxiedUnique = (rawUrl: string, uaKey = 'vr') => {
        const clean = String(rawUrl || '').trim();
        if (!clean || isHlsStream(clean)) return;
        const targetUrl =
          clean.startsWith('blob:') || clean.includes('/api/yt?')
            ? clean
            : buildStreamProxyUrl(clean, effectiveApiBase, uaKey);
        if (!candidateUrls.includes(targetUrl)) candidateUrls.push(targetUrl);
      };

      if (item.blobUrl) {
        candidateUrls.push(item.blobUrl);
        setMirrorProbeStatus(DEFAULT_MIRROR_PROBE_STATUS);
      } else {
        const preResolvedAudio: StreamCandidate[] = [];
        if (item.audioUrl && !isHlsStream(item.audioUrl)) {
          preResolvedAudio.push({
            url: item.audioUrl,
            mimeType: inferMimeFromStreamUrl(item.audioUrl),
            uaKey: 'vr',
          });
        }
        if (Array.isArray(item.streamCandidates)) {
          for (const sc of item.streamCandidates) {
            if (sc?.url && !isHlsStream(sc.url, sc.mimeType)) {
              preResolvedAudio.push(sc);
            }
          }
        }
        for (const sc of reorderAudioCandidatesM4aFirst(preResolvedAudio, true)) {
          addRawAudioUnique(sc);
        }
        if (!rawAudioCandidates.length) {
          const data = await resolveStreamsFast(item.id, 9500, false, 'audio');
          if (sessionId !== bgStreamSessionRef.current) return;
          const audioList = (Array.isArray(data.audioCandidates)
            ? data.audioCandidates
            : []) as StreamCandidate[];
          const videoList = (Array.isArray(data.videoCandidates)
            ? data.videoCandidates
            : []) as StreamCandidate[];
          const merged = reorderAudioCandidatesM4aFirst([...audioList, ...videoList], true);

          const seenHostMime = new Set<string>();
          for (const cand of merged) {
            const host = extractMirrorHostFromUrl(cand.url) || cand.url.slice(0, 32);
            const hostMimeKey = `${host}|${(cand.mimeType || '').split(';')[0].toLowerCase()}`;
            if (seenHostMime.has(hostMimeKey) && rawAudioCandidates.length >= 2) continue;
            seenHostMime.add(hostMimeKey);
            addRawAudioUnique(cand);
            if (rawAudioCandidates.length >= 5) break;
          }
        }

        // Fast HEAD reliability pre-probe with automatic 429 mirror rotation before committing audio stream
        if (rawAudioCandidates.length > 0) {
          let probed = await webStreamHealthMonitor.selectHealthyCandidate(
            rawAudioCandidates,
            apiBase,
            {
              config: cloudflareConfig,
              maxProbes: 3,
              timeoutMs: 2800,
              onStatus: (status) => {
                if (sessionId === bgStreamSessionRef.current) {
                  setMirrorProbeStatus(status);
                }
              },
            },
          );
          if (sessionId !== bgStreamSessionRef.current) return;

          if (probed.needsMirrorRotation) {
            const rotatedData = await resolveStreamsFast(item.id, 10500, true, 'audio', {
              rotate: true,
              excludeHosts: probed.failedHosts,
            }).catch(() => ({} as Record<string, unknown>));
            if (sessionId !== bgStreamSessionRef.current) return;
            const rotatedMerged = reorderAudioCandidatesM4aFirst(
              [
                ...((Array.isArray(rotatedData.audioCandidates)
                  ? rotatedData.audioCandidates
                  : []) as StreamCandidate[]),
                ...((Array.isArray(rotatedData.videoCandidates)
                  ? rotatedData.videoCandidates
                  : []) as StreamCandidate[]),
              ],
              true,
            ).filter((c) => c?.url && !isHlsStream(c.url, c.mimeType));
            if (rotatedMerged.length > 0) {
              probed = await webStreamHealthMonitor.selectHealthyCandidate(rotatedMerged, apiBase, {
                config: cloudflareConfig,
                maxProbes: 3,
                timeoutMs: 2800,
                onStatus: (status) => {
                  if (sessionId === bgStreamSessionRef.current) {
                    setMirrorProbeStatus(status);
                  }
                },
              });
              if (sessionId !== bgStreamSessionRef.current) return;
              for (const rc of rotatedMerged) addRawAudioUnique(rc);
            }
          }

          if (probed.selectedProxyUrl) {
            candidateUrls.push(probed.selectedProxyUrl);
          }
          for (const rc of rawAudioCandidates) {
            addProxiedUnique(rc.url, rc.uaKey || 'vr');
            if (candidateUrls.length >= 5) break;
          }
        }
      }

      if (sessionId !== bgStreamSessionRef.current) return;

      if (!candidateUrls.length) {
        await startYtBgAudioFallback(item, bgPendingSeekSecRef.current, sessionId, keepPlayerOpen);
        return;
      }

      bgAudioEngineRef.current = 'html5';
      bgCandidateUrlsRef.current = candidateUrls;

      const MOBILE_AUDIO_PREFETCH_BYTES = 500 * 1024; // 500 KB head pre-fetch for low-latency mobile playback
      const isMobileAudioDevice =
        typeof navigator !== 'undefined' &&
        (/Android|iPhone|iPad|iPod|Mobile|CriOS|FxiOS/i.test(navigator.userAgent || '') ||
          (navigator.maxTouchPoints > 1 &&
            typeof window !== 'undefined' &&
            window.innerWidth <= 1024));

      const prefetchMobileAudioBuffer = async (
        streamUrl: string,
      ): Promise<{
        ok: boolean;
        rejected: boolean;
        bufferedBytes: number;
        contentType: string;
        blobUrl: string | null;
      }> => {
        if (!isMobileAudioDevice || streamUrl.startsWith('blob:') || bgPendingSeekSecRef.current > 0) {
          return { ok: true, rejected: false, bufferedBytes: 0, contentType: '', blobUrl: null };
        }
        const ctrl = new AbortController();
        bgPrefetchAbortRef.current = ctrl;
        const abortTimer = window.setTimeout(() => ctrl.abort(), 2200);
        const startedMs = performance.now();
        try {
          const res = await fetch(streamUrl, {
            method: 'GET',
            headers: { Range: `bytes=0-${MOBILE_AUDIO_PREFETCH_BYTES - 1}` },
            signal: ctrl.signal,
            cache: 'default',
          });
          if (!res.ok) {
            const hardReject = res.status === 403 || res.status === 404 || res.status === 410 || res.status >= 500;
            console.warn('[MP3 Preload] Candidate rejected during 500KB mobile pre-fetch', {
              status: res.status,
              contentType: res.headers.get('content-type') || '',
              url: streamUrl.slice(0, 96),
            });
            return { ok: false, rejected: hardReject, bufferedBytes: 0, contentType: '', blobUrl: null };
          }
          const ct = String(
            res.headers.get('x-resolved-media-mime') || res.headers.get('content-type') || '',
          )
            .split(';')[0]
            .trim()
            .toLowerCase();
          if (ct.startsWith('text/') || ct.includes('json') || ct.includes('xml') || ct.includes('mpegurl')) {
            return { ok: false, rejected: true, bufferedBytes: 0, contentType: ct, blobUrl: null };
          }

          const contentRange = String(res.headers.get('content-range') || '');
          const crMatch = contentRange.match(/bytes\s+0-(\d+)\/(\d+)/i);
          const totalStreamBytes = crMatch
            ? Number(crMatch[2])
            : res.status === 200
              ? Number(res.headers.get('content-length') || 0)
              : 0;

          const parts: Uint8Array[] = [];
          let bufferedBytes = 0;
          let hitEof = false;

          if (res.body && typeof res.body.getReader === 'function') {
            const reader = res.body.getReader();
            try {
              while (bufferedBytes < MOBILE_AUDIO_PREFETCH_BYTES) {
                const { done, value } = await reader.read();
                if (done) {
                  hitEof = true;
                  break;
                }
                if (value && value.byteLength > 0) {
                  const remaining = MOBILE_AUDIO_PREFETCH_BYTES - bufferedBytes;
                  const slice = value.byteLength > remaining ? value.subarray(0, remaining) : value;
                  parts.push(slice);
                  bufferedBytes += slice.byteLength;
                  if (bufferedBytes >= MOBILE_AUDIO_PREFETCH_BYTES) {
                    await reader.cancel().catch(() => undefined);
                    break;
                  }
                }
              }
            } finally {
              try {
                reader.releaseLock();
              } catch {
                // ignore
              }
            }
          } else {
            const ab = await res.arrayBuffer();
            const take = Math.min(ab.byteLength, MOBILE_AUDIO_PREFETCH_BYTES);
            parts.push(new Uint8Array(ab, 0, take));
            bufferedBytes = take;
            hitEof = ab.byteLength <= MOBILE_AUDIO_PREFETCH_BYTES;
          }

          if (sessionId !== bgStreamSessionRef.current) {
            return { ok: false, rejected: false, bufferedBytes: 0, contentType: ct, blobUrl: null };
          }

          const isCompleteWithinPrefetch =
            bufferedBytes > 1024 &&
            ((totalStreamBytes > 0 && totalStreamBytes <= bufferedBytes) ||
              (res.status === 200 && hitEof && bufferedBytes < MOBILE_AUDIO_PREFETCH_BYTES));

          let preloadBlobUrl: string | null = null;
          if (isCompleteWithinPrefetch) {
            const mime = ct.startsWith('audio/') || ct.startsWith('video/') ? ct : 'audio/mp4';
            preloadBlobUrl = URL.createObjectURL(new Blob(parts as unknown as BlobPart[], { type: mime }));
            bgPreloadBlobUrlRef.current = preloadBlobUrl;
          }

          console.info('[MP3 Preload] Mobile 500KB buffer ready', {
            bufferedBytes,
            totalStreamBytes: totalStreamBytes || null,
            status: res.status,
            contentType: ct || 'unknown',
            usedLocalBlob: Boolean(preloadBlobUrl),
            elapsedMs: Math.round(performance.now() - startedMs),
          });
          return {
            ok: true,
            rejected: false,
            bufferedBytes,
            contentType: ct,
            blobUrl: preloadBlobUrl,
          };
        } catch {
          // Timeout or transient abort on preload should not block falling back to direct <audio> playback
          return { ok: true, rejected: false, bufferedBytes: 0, contentType: '', blobUrl: null };
        } finally {
          window.clearTimeout(abortTimer);
          if (bgPrefetchAbortRef.current === ctrl) {
            bgPrefetchAbortRef.current = null;
          }
        }
      };

      const waitForAudioBufferReady = (el: HTMLAudioElement, timeoutMs: number): Promise<void> => {
        if (el.readyState >= 2) return Promise.resolve();
        return new Promise<void>((resolve) => {
          let settled = false;
          const finish = () => {
            if (settled) return;
            settled = true;
            window.clearTimeout(timer);
            el.removeEventListener('canplay', finish);
            el.removeEventListener('loadeddata', finish);
            el.removeEventListener('error', finish);
            resolve();
          };
          const timer = window.setTimeout(finish, timeoutMs);
          el.addEventListener('canplay', finish, { once: true });
          el.addEventListener('loadeddata', finish, { once: true });
          el.addEventListener('error', finish, { once: true });
        });
      };

      const audio = bgAudioRef.current;
      let startedHtml5 = false;
      if (audio) {
        for (let idx = 0; idx < candidateUrls.length; idx++) {
          if (sessionId !== bgStreamSessionRef.current || bgAudioEngineRef.current !== 'html5') return;
          bgCandidateIdxRef.current = idx;
          let playTimer: number | null = null;
          try {
            const candidateUrl = candidateUrls[idx];
            const preload = await prefetchMobileAudioBuffer(candidateUrl);
            if (sessionId !== bgStreamSessionRef.current || bgAudioEngineRef.current !== 'html5') return;
            if (preload.rejected) {
              continue;
            }

            audio.loop = false;
            audio.preload = 'auto';
            audio.src = preload.blobUrl || candidateUrl;
            audio.playbackRate = safety.playbackSpeed;
            if (isMobileAudioDevice) {
              audio.load();
              await waitForAudioBufferReady(audio, preload.bufferedBytes > 0 ? 1200 : 1800);
              if (sessionId !== bgStreamSessionRef.current || bgAudioEngineRef.current !== 'html5') return;
            }

            const playTimeout = new Promise<never>((_, reject) => {
              playTimer = window.setTimeout(() => reject(new Error('CandidatePlayTimeout')), 3500);
            });
            await Promise.race([audio.play(), playTimeout]);
            startedHtml5 = true;
            break;
          } catch (err) {
            const errName =
              err && typeof err === 'object' && 'name' in err
                ? String((err as { name?: string }).name)
                : '';
            if (errName === 'NotAllowedError') {
              setBgPlayback((p) => ({
                ...p,
                isPreparing: false,
                isPlaying: false,
                autoplayBlocked: true,
                error: 'Tap Play MP3 to allow browser audio.',
              }));
              return;
            }
          } finally {
            if (playTimer !== null) window.clearTimeout(playTimer);
          }
        }
      }

      if (sessionId !== bgStreamSessionRef.current) return;
      if (!startedHtml5) {
        if (item.source !== 'OFFLINE_LOCAL' && /^[a-zA-Z0-9_-]{11}$/.test(item.id)) {
          await startYtBgAudioFallback(item, bgPendingSeekSecRef.current, sessionId, keepPlayerOpen);
          return;
        }
        setBgPlayback((p) => ({
          ...p,
          isPreparing: false,
          isPlaying: false,
          error: 'Tap Play MP3 to retry audio.',
        }));
        return;
      }

      registerBgMediaSession(item);
      setStatusBanner(null);
    } catch {
      if (sessionId !== bgStreamSessionRef.current) return;
      if (item.source !== 'OFFLINE_LOCAL' && /^[a-zA-Z0-9_-]{11}$/.test(item.id)) {
        await startYtBgAudioFallback(item, bgPendingSeekSecRef.current, sessionId, keepPlayerOpen);
        return;
      }
      setBgPlayback((p) => ({
        ...p,
        isPreparing: false,
        isPlaying: false,
        error: 'Tap Play to start MP3 background audio.',
      }));
    }
  };

  const handlePreviousBg = () => {
    if (!filteredFeed.length) return;
    const activeId = bgActiveItemRef.current?.id || currentMedia?.id;
    const idx = filteredFeed.findIndex((x) => x.id === activeId);
    const prevIdx = idx > 0 ? idx - 1 : filteredFeed.length - 1;
    void startMp3AudioEngine(
      filteredFeed[prevIdx],
      Boolean(currentMedia && playbackMode === 'MP3'),
      0,
    );
  };

  const startBackgroundPlay = async (item: MediaItem, startSec = 0) => {
    if (
      playbackMode === 'MP3' &&
      bgPlayback.isActive &&
      bgActiveItemRef.current?.id === item.id &&
      !bgPlayback.error
    ) {
      bgKeepPlayerOpenRef.current = false;
      setCurrentMedia(null);
      setIsMiniPlayer(false);
      setStatusBanner(null);
      return;
    }
    const resumeSec =
      startSec > 0
        ? startSec
        : bgActiveItemRef.current?.id === item.id
          ? Math.floor(bgCurrentTimeSecRef.current || bgPlayback.currentTimeSec || 0)
          : 0;
    await startMp3AudioEngine(item, false, resumeSec);
  };

  const playMedia = (item: MediaItem, preferredMode?: PlaybackMode) => {
    const isAudioOnlyFile = Boolean(item.mimeType?.startsWith('audio/'));
    let nextMode: PlaybackMode = preferredMode ?? (isAudioOnlyFile ? 'MP3' : playbackMode);
    const activePlatformCtrl = normalizePlatformControls(adminConfig.platformControls)[
      window.venomElectron?.isDesktopApp ? 'windowsExe' : 'web'
    ];
    if (nextMode === 'MP3' && (!adminConfig.features.mp3Mode || !activePlatformCtrl.mp3Enabled)) {
      nextMode = 'MP4';
    }
    if (
      nextMode === 'MP4' &&
      (!adminConfig.features.mp4Mode || !activePlatformCtrl.mp4Enabled) &&
      adminConfig.features.mp3Mode &&
      activePlatformCtrl.mp3Enabled
    ) {
      nextMode = 'MP3';
    }

    setPlaybackMode(nextMode);
    setCurrentMedia(item);
    if (!batch5PrefsRef.current.incognitoMode) {
      setWatchHistory((prev) => recordWatchHistoryItem(prev, item));
    }
    setIsMiniPlayer(false);
    setIsScrollFloatingMini(false);
    setActiveTab('EXPLORE');
    window.requestAnimationFrame(() => {
      if (playerAnchorRef.current) {
        playerAnchorRef.current.scrollIntoView({ behavior: 'smooth', block: 'start' });
      } else {
        window.scrollTo({ top: 0, behavior: 'smooth' });
      }
    });

    // Fetch live related YouTube Up-Next videos filtered by active custom safety rules
    activePlayVideoIdRef.current = item.id;
    relatedAbortRef.current?.abort();
    if (item.source === 'YOUTUBE' && /^[a-zA-Z0-9_-]{11}$/.test(item.id) && safety.autoQueue) {
      const relController = new AbortController();
      relatedAbortRef.current = relController;
      const targetVideoId = item.id;
      const effectiveZone = resolveZoneById(safety.lockedCategoryId?.trim() || activeZoneId);
      const relParams = new URLSearchParams({
        action: 'related',
        v: targetVideoId,
        zoneId: effectiveZone.id,
        isIslamic: String(Boolean(safety.islamicMode || effectiveZone.isIslamic)),
        isKidsSafe: String(Boolean(safety.kidsZone || effectiveZone.isKidsSafe)),
        safe18Plus: String(Boolean(safety.safe18Plus)),
      });
      if (customTopicLock.trim()) relParams.set('topicLock', customTopicLock.trim());
      fetchApiWithEdgeFallback(`/api/yt?${relParams.toString()}`, { signal: relController.signal })
        .then((r) => (r.ok ? r.json() : null))
        .then((d) => {
          if (relController.signal.aborted || activePlayVideoIdRef.current !== targetVideoId) return;
          if (!d || !Array.isArray(d.items) || !d.items.length) return;
          const relItems = (d.items as MediaItem[]).filter(
            (x) =>
              x.id !== targetVideoId &&
              matchesZoneCategory(x, effectiveZone.id, customTopicLock.trim(), {
                ...safety,
                islamicMode: Boolean(safety.islamicMode || effectiveZone.isIslamic),
                kidsZone: Boolean(safety.kidsZone || effectiveZone.isKidsSafe),
              }),
          );
          if (relItems.length) {
            setUpNextQueue((prev) => {
              if (prev.length >= 6) return prev;
              const seen = new Set(prev.map((p) => p.id));
              return [...prev, ...relItems.filter((r) => !seen.has(r.id)).slice(0, 6)];
            });
          }
        })
        .catch(() => undefined);
    }

    if (nextMode === 'MP3') {
      if (
        bgPlayback.isActive &&
        bgActiveItemRef.current?.id === item.id &&
        !bgPlayback.error &&
        (!item.startSec || item.startSec <= 0)
      ) {
        bgKeepPlayerOpenRef.current = true;
        bgActiveItemRef.current = item;
        setStatusBanner(null);
        return;
      }
      void startMp3AudioEngine(item, true, Math.max(0, Math.floor(item.startSec || 0)));
    } else {
      stopBackgroundPlay();
      loadSponsorSegments(item);
      if (autoDub.lang !== 'off') {
        generateAutoDub(item, autoDub.lang);
      }
    }
  };

  const switchPlaybackMode = (mode: PlaybackMode, startSec = 0) => {
    if (mode === 'MP3' && !adminConfig.features.mp3Mode) return;
    if (mode === 'MP4' && !adminConfig.features.mp4Mode) return;
    const resumeSec = Math.max(
      0,
      Math.floor(
        startSec || (mode === 'MP4' ? bgCurrentTimeSecRef.current || bgPlayback.currentTimeSec || 0 : 0),
      ),
    );
    setPlaybackMode(mode);
    if (!currentMedia) return;
    const updated = { ...currentMedia, startSec: resumeSec };
    setCurrentMedia(updated);
    if (mode === 'MP3') {
      void startMp3AudioEngine(updated, true, resumeSec);
    } else {
      stopBackgroundPlay();
      setStatusBanner(null);
      loadSponsorSegments(updated);
      if (autoDub.lang !== 'off') {
        generateAutoDub(updated, autoDub.lang);
      }
    }
  };

  const playOfflineRecord = (rec: OfflineMediaRecord) => {
    const blobUrl = URL.createObjectURL(rec.blob);
    blobUrlsRef.current.push(blobUrl);
    playMedia({
      id: rec.id,
      title: rec.title,
      channel: rec.channel,
      thumbnailUrl: rec.thumbnailUrl,
      durationSec: 0,
      durationText: rec.mimeType.startsWith('audio/') ? 'Offline MP3' : 'Offline MP4',
      viewsText: formatBytes(rec.sizeBytes),
      viewsCount: 0,
      uploadedTimestamp: rec.createdAt,
      source: 'OFFLINE_LOCAL',
      mimeType: rec.mimeType,
      blobUrl,
    });
  };

  const handleNext = () => {
    const stayInBgAudio = Boolean(bgActiveItemRef.current && !currentMedia);
    const activeId = currentMedia?.id || bgActiveItemRef.current?.id;
    if (upNextQueue.length) {
      const [next, ...rest] = upNextQueue;
      setUpNextQueue(rest);
      if (stayInBgAudio) {
        void startMp3AudioEngine(next, false, 0);
      } else {
        playMedia(next);
      }
      return;
    }
    if (filteredFeed.length) {
      const idx = filteredFeed.findIndex((x) => x.id === activeId);
      const nextItem = filteredFeed[(idx + 1) % filteredFeed.length];
      if (stayInBgAudio) {
        void startMp3AudioEngine(nextItem, false, 0);
      } else {
        playMedia(nextItem);
      }
    }
  };

  handleNextRef.current = handleNext;
  handlePrevBgRef.current = handlePreviousBg;

  const setSleepTimerMinutes = useCallback((minutes: number) => {
    setSleepTimerEndOfVideo(false);
    if (minutes <= 0) {
      setSleepTimerRemainingSec(null);
      setStatusBanner('Sleep Timer turned off.');
      return;
    }
    setSleepTimerRemainingSec(minutes * 60);
    setStatusBanner(`Sleep Timer set for ${minutes} min.`);
  }, []);

  const setSleepTimerEndOfVideoMode = useCallback((enabled: boolean) => {
    setSleepTimerRemainingSec(null);
    setSleepTimerEndOfVideo(enabled);
    setStatusBanner(
      enabled
        ? 'Sleep Timer: will pause at the end of this video.'
        : 'Sleep Timer turned off.',
    );
  }, []);

  const extendSleepTimerMinutes = useCallback((extraMinutes = 5) => {
    setSleepTimerEndOfVideo(false);
    setSleepTimerRemainingSec((prev) => {
      const next = (prev ?? 0) + extraMinutes * 60;
      setStatusBanner(`Sleep Timer extended (+${extraMinutes} min).`);
      return next;
    });
  }, []);

  useEffect(() => {
    if (sleepTimerRemainingSec === null) return;
    if (sleepTimerRemainingSec <= 0) {
      setSleepTimerRemainingSec(null);
      setSleepPauseNonce((n) => n + 1);
      if (bgAudioRef.current && !bgAudioRef.current.paused) {
        bgAudioRef.current.pause();
      }
      try {
        ytBgPlayerRef.current?.pauseVideo?.();
      } catch {
        // ignore
      }
      setBgPlayback((prev) => (prev.isActive ? { ...prev, isPlaying: false } : prev));
      setStatusBanner('Sleep Timer finished — playback paused.');
      return;
    }
    const timerId = window.setTimeout(() => {
      setSleepTimerRemainingSec((prev) => (prev !== null ? Math.max(0, prev - 1) : null));
    }, 1000);
    return () => window.clearTimeout(timerId);
  }, [sleepTimerRemainingSec]);

  const handleVideoEnded = () => {
    if (sleepTimerEndOfVideoRef.current) {
      setSleepTimerEndOfVideo(false);
      setSleepPauseNonce((n) => n + 1);
      if (bgAudioRef.current && !bgAudioRef.current.paused) {
        bgAudioRef.current.pause();
      }
      try {
        ytBgPlayerRef.current?.pauseVideo?.();
      } catch {
        // ignore
      }
      setBgPlayback((prev) => (prev.isActive ? { ...prev, isPlaying: false } : prev));
      setStatusBanner('Sleep Timer: paused at end of video.');
      return;
    }
    if (safety.autoQueue && filteredFeed.length > 0) {
      const curIdx = filteredFeed.findIndex((x) => x.id === currentMedia?.id);
      const findCandidate = (excludeIds: Set<string>): MediaItem | null => {
        for (let step = 1; step <= filteredFeed.length; step++) {
          const candidate = filteredFeed[(curIdx + step) % filteredFeed.length];
          if (candidate && !excludeIds.has(candidate.id)) {
            return candidate;
          }
        }
        return null;
      };

      if (upNextQueue.length > 0) {
        const [firstQueued, ...rest] = upNextQueue;
        const exclude = new Set<string>([
          ...(currentMedia?.id ? [currentMedia.id] : []),
          ...upNextQueue.map((q) => q.id),
        ]);
        const nextCandidate = findCandidate(exclude);
        if (nextCandidate) {
          setUpNextQueue([...rest, nextCandidate]);
          setStatusBanner(`Auto-Queue added "${nextCandidate.title}" to Up Next.`);
        } else {
          setUpNextQueue(rest);
        }
        playMedia(firstQueued);
        return;
      }

      const firstAuto = findCandidate(new Set(currentMedia?.id ? [currentMedia.id] : []));
      if (firstAuto) {
        const followingAuto = findCandidate(
          new Set([...(currentMedia?.id ? [currentMedia.id] : []), firstAuto.id]),
        );
        if (followingAuto) {
          setUpNextQueue([followingAuto]);
          setStatusBanner(
            `Auto-Queue playing "${firstAuto.title}" • Queued "${followingAuto.title}" next.`,
          );
        } else {
          setStatusBanner(`Auto-Queue playing "${firstAuto.title}".`);
        }
        playMedia(firstAuto);
        return;
      }
    }

    if (upNextQueue.length > 0) {
      const [next, ...rest] = upNextQueue;
      setUpNextQueue(rest);
      playMedia(next);
      return;
    }
    setStatusBanner('Video finished — tap Next, scroll down to browse, or search another video.');
  };

  bgEndedHandlerRef.current = () => {
    if (playbackMode === 'MP3' && currentMedia) {
      handleVideoEnded();
      return;
    }
    if (!bgActiveItemRef.current) {
      stopBackgroundPlay();
      return;
    }
    if (upNextQueue.length > 0) {
      const [next, ...rest] = upNextQueue;
      setUpNextQueue(rest);
      void startMp3AudioEngine(next, false, 0);
      return;
    }
    if (safety.autoQueue && filteredFeed.length > 0) {
      const endedId = bgActiveItemRef.current.id;
      const idx = filteredFeed.findIndex((x) => x.id === endedId);
      const next = filteredFeed.length > 1 ? filteredFeed[(idx + 1) % filteredFeed.length] : null;
      if (next && next.id !== endedId) {
        void startMp3AudioEngine(next, false, 0);
        return;
      }
    }
    stopBackgroundPlay();
  };

  const handleRetryDirectStream = async (item: MediaItem, resumeSec = 0) => {
    setStatusBanner(`Connecting fast MP4 stream for ${item.title}…`);
    try {
      // Cache-first resolution: reuse background pre-warmed streams immediately instead of waiting on a fresh 14s unblock fetch
      let data = await resolveStreamsFast(item.id, 7500, false, 'all');
      const extractCandidates = (payload: Record<string, unknown>): StreamCandidate[] => {
        const rawVideoCandidates = (Array.isArray(payload.videoCandidates)
          ? payload.videoCandidates
          : []) as StreamCandidate[];
        const progressiveCandidates = rawVideoCandidates.filter(
          (c) => c?.url && !isHlsStream(c.url, c.mimeType),
        );
        const list = progressiveCandidates.length ? progressiveCandidates : rawVideoCandidates;
        if (!list.length && typeof payload.streamUrl === 'string' && payload.streamUrl) {
          return [{ url: payload.streamUrl, mimeType: 'video/mp4', uaKey: 'vr' }];
        }
        return list.filter((c) => Boolean(c?.url));
      };

      let rawChosen = extractCandidates(data);
      let probed = await webStreamHealthMonitor.selectHealthyCandidate(rawChosen, apiBase, {
        config: cloudflareConfig,
        maxProbes: 4,
        timeoutMs: 2600,
        onStatus: setMirrorProbeStatus,
      });

      // Automatic failover to fresh rotated healthy mirrors if cache missed, expired, or hit HTTP 403/429
      if (!rawChosen.length || probed.needsMirrorRotation) {
        setStatusBanner(`Rotating to backup mirrors for ${item.title}…`);
        data = await resolveStreamsFast(item.id, 9500, true, 'unblock', {
          rotate: true,
          excludeHosts: probed.failedHosts,
        });
        const rotatedChosen = extractCandidates(data);
        if (rotatedChosen.length > 0) {
          rawChosen = rotatedChosen;
          probed = await webStreamHealthMonitor.selectHealthyCandidate(rotatedChosen, apiBase, {
            config: cloudflareConfig,
            maxProbes: 4,
            timeoutMs: 2600,
            onStatus: setMirrorProbeStatus,
          });
        }
      }

      const proxiedCandidates: StreamCandidate[] = rawChosen.map((c) => ({
        ...c,
        url: buildStreamProxyUrl(c.url, effectiveApiBase, c.uaKey || 'vr'),
      }));

      // Promote the HEAD-verified healthy mirror URL to the front of the candidate list
      const fallbackRawUrl =
        probed.selectedProxyUrl ||
        proxiedCandidates[0]?.url ||
        (typeof data.streamUrl === 'string' && data.streamUrl
          ? buildStreamProxyUrl(data.streamUrl, effectiveApiBase, 'vr')
          : '');
      if (fallbackRawUrl) {
        const orderedCandidates = probed.selectedProxyUrl
          ? [
              {
                ...(probed.selected || { url: fallbackRawUrl, mimeType: 'video/mp4' }),
                url: probed.selectedProxyUrl,
              },
              ...proxiedCandidates.filter((c) => c.url !== probed.selectedProxyUrl),
            ]
          : proxiedCandidates;
        playMedia(
          {
            ...item,
            source: 'DIRECT_STREAM',
            streamUrl: fallbackRawUrl,
            streamCandidates: orderedCandidates,
            mimeType: 'video/mp4',
            startSec: Math.max(0, Math.floor(resumeSec || 0)),
          },
          'MP4',
        );
        const edgeSuffix = probed.status.viaCloudflare
          ? ` via CF Edge${probed.status.edgeColo ? ` (${probed.status.edgeColo})` : ''}`
          : '';
        setStatusBanner(
          needsAutoFaceDetection(safety.faceBlurMode)
            ? `Direct MP4 active${edgeSuffix} — Live Face Blur auto-detecting!`
            : `Playing via Direct Unblocked Stream${edgeSuffix}.`,
        );
      } else {
        setStatusBanner('MP4 video stream temporarily busy — retrying via backup mirror.');
      }
    } catch {
      setStatusBanner('Could not resolve direct stream right now. Please tap Retry.');
    }
  };

  const fetchChunkedVerifiedBlob = async (
    baseProxyUrl: string,
    format: 'mp4' | 'mp3',
    candidateMime: string,
    title: string,
    allowMuxedAudioFallback = false,
  ): Promise<{ blob: Blob; meta: ReturnType<typeof resolveFinalDownloadMetadata> }> => {
    const netProfile = detectNetworkProfile();
    const CHUNK_BYTES = netProfile.isSlowNetwork ? 512 * 1024 : 1536 * 1024;
    const TURBO_CONCURRENCY = netProfile.isSlowNetwork ? 4 : 6;
    const INACTIVITY_TIMEOUT_MS = netProfile.isSlowNetwork ? 32_000 : 22_000;
    const downloadStartedAt = Date.now();
    const shortTitle = title.slice(0, 32);

    const emitChunkMetrics = (
      receivedBytes: number,
      totalBytes: number,
      chunkIndex: number,
      totalChunks: number,
    ) => {
      const elapsedSec = Math.max(0.15, (Date.now() - downloadStartedAt) / 1000);
      const speedBytesPerSec = Math.round(receivedBytes / elapsedSec);
      const percent =
        totalBytes > 0
          ? Math.min(100, Math.max(0, Math.round((receivedBytes / totalBytes) * 100)))
          : null;
      setDownloadProgress({
        label: `${format.toUpperCase()} • ${shortTitle}`,
        percent,
        receivedBytes,
        totalBytes,
        chunkIndex,
        totalChunks,
        speedBytesPerSec,
        indeterminate: percent === null,
      });
      const pctText = percent !== null ? `${percent}%` : formatBytes(receivedBytes);
      const sizeText =
        totalBytes > 0
          ? `${formatBytes(receivedBytes)} / ${formatBytes(totalBytes)}`
          : formatBytes(receivedBytes);
      const chunkText = totalChunks > 1 ? ` • Chunk ${chunkIndex}/${totalChunks}` : '';
      const speedText = speedBytesPerSec > 0 ? ` • ${formatBytes(speedBytesPerSec)}/s` : '';
      setStatusBanner(
        `Downloading ${format.toUpperCase()} ${pctText} • ${sizeText}${chunkText}${speedText}`,
      );
    };

    const readStreamSlice = async (
      rangeHeader: string | null,
      receivedSoFar: number,
      knownTotal: number,
      chunkIndex: number,
    ): Promise<{
      chunks: Uint8Array[];
      bytesRead: number;
      status: number;
      contentRange: string;
      resolvedMimeHeader: string;
      rawContentTypeFull: string;
      upstreamContentType: string;
      totalLengthHeader: number;
      resolvedTotalBytes: number;
    }> => {
      const controller = new AbortController();
      let watchdog = window.setTimeout(() => controller.abort(), INACTIVITY_TIMEOUT_MS);
      const resetWatchdog = () => {
        window.clearTimeout(watchdog);
        watchdog = window.setTimeout(() => controller.abort(), INACTIVITY_TIMEOUT_MS);
      };

      try {
        const res = await fetch(baseProxyUrl, {
          signal: controller.signal,
          headers: rangeHeader ? { Range: rangeHeader } : undefined,
        });
        resetWatchdog();

        const rawContentTypeFull = String(res.headers.get('content-type') || '').trim();
        const rawContentType = rawContentTypeFull.split(';')[0].trim().toLowerCase();
        const upstreamContentType = String(res.headers.get('x-upstream-content-type') || '').trim();
        const resolvedHeaderMimeFull = String(res.headers.get('x-resolved-media-mime') || '').trim();
        const resolvedHeaderMime = resolvedHeaderMimeFull.split(';')[0].trim().toLowerCase();
        const acceptRanges = String(res.headers.get('accept-ranges') || '');
        const contentRange = String(res.headers.get('content-range') || '');
        const totalLengthHeader = Number(res.headers.get('content-length') || 0);

        // Preserve codec parameter when available so resolveFinalDownloadMetadata can detect audio-only MP4 codecs
        const headerMime =
          resolvedHeaderMime && resolvedHeaderMime !== 'application/octet-stream'
            ? upstreamContentType.toLowerCase().includes('codecs=') &&
              upstreamContentType.split(';')[0].trim().toLowerCase() === resolvedHeaderMime
              ? upstreamContentType
              : resolvedHeaderMimeFull
            : rawContentTypeFull || upstreamContentType;

        if (format === 'mp3') {
          const logFn = !res.ok ? console.warn : console.info;
          logFn('[MP3 Download Chunk] Response headers', {
            title: shortTitle,
            chunkIndex,
            rangeHeader: rangeHeader || 'none',
            status: res.status,
            contentType: rawContentTypeFull || '(missing)',
            upstreamContentType: upstreamContentType || '(none)',
            resolvedMediaMime: resolvedHeaderMimeFull || '(none)',
            candidateMime: candidateMime || '(none)',
            contentRange: contentRange || '(none)',
            contentLength: totalLengthHeader || 0,
            acceptRanges: acceptRanges || '(none)',
          });
        }

        if (!res.ok) {
          throw new Error(`HTTP ${res.status}`);
        }

        if (
          rawContentType.startsWith('text/') ||
          rawContentType.includes('application/json') ||
          rawContentType.includes('application/xml') ||
          rawContentType.includes('mpegurl')
        ) {
          if (format === 'mp3') {
            console.warn('[MP3 Download Chunk] Rejected non-media content-type', {
              chunkIndex,
              rawContentTypeFull,
              upstreamContentType,
              candidateMime,
            });
          }
          throw new Error(`Rejected upstream type (${rawContentType})`);
        }

        // Extract true full-file size from Content-Range immediately on Slice 0 so % never jumps backwards
        const crMatch = contentRange.match(/bytes\s+\d+-\d+\/(\d+)/i);
        const contentRangeTotal = crMatch ? Number(crMatch[1]) : 0;
        const resolvedTotalBytes =
          knownTotal > 0
            ? knownTotal
            : contentRangeTotal > 0
              ? contentRangeTotal
              : res.status === 200 && totalLengthHeader > 0
                ? totalLengthHeader
                : 0;
        const estTotalChunks =
          resolvedTotalBytes > 0
            ? res.status === 206
              ? Math.max(1, Math.ceil(resolvedTotalBytes / CHUNK_BYTES))
              : 1
            : chunkIndex;

        if (!res.body || typeof res.body.getReader !== 'function') {
          const ab = await res.arrayBuffer();
          if (ab.byteLength < 1024 && receivedSoFar === 0) {
            throw new Error('Empty stream');
          }
          const combined = receivedSoFar + ab.byteLength;
          emitChunkMetrics(
            combined,
            Math.max(resolvedTotalBytes, combined),
            chunkIndex,
            Math.max(1, estTotalChunks),
          );
          return {
            chunks: [new Uint8Array(ab)],
            bytesRead: ab.byteLength,
            status: res.status,
            contentRange,
            resolvedMimeHeader: headerMime,
            rawContentTypeFull,
            upstreamContentType,
            totalLengthHeader: ab.byteLength,
            resolvedTotalBytes: Math.max(resolvedTotalBytes, combined),
          };
        }

        const reader = res.body.getReader();
        const sliceChunks: Uint8Array[] = [];
        let sliceBytes = 0;
        let lastReportMs = 0;

        try {
          while (true) {
            const { done, value } = await reader.read();
            resetWatchdog();
            if (done) break;
            if (value && value.byteLength > 0) {
              sliceChunks.push(value);
              sliceBytes += value.byteLength;
              const now = Date.now();
              if (now - lastReportMs >= 180) {
                lastReportMs = now;
                const combined = receivedSoFar + sliceBytes;
                emitChunkMetrics(
                  combined,
                  resolvedTotalBytes,
                  chunkIndex,
                  estTotalChunks,
                );
              }
            }
          }
        } finally {
          try {
            reader.releaseLock();
          } catch {
            // ignore
          }
        }

        const finalCombined = receivedSoFar + sliceBytes;
        emitChunkMetrics(
          finalCombined,
          resolvedTotalBytes > 0 ? resolvedTotalBytes : finalCombined,
          chunkIndex,
          estTotalChunks,
        );

        return {
          chunks: sliceChunks,
          bytesRead: sliceBytes,
          status: res.status,
          contentRange,
          resolvedMimeHeader: headerMime,
          rawContentTypeFull,
          upstreamContentType,
          totalLengthHeader,
          resolvedTotalBytes,
        };
      } finally {
        window.clearTimeout(watchdog);
      }
    };

    // Probe Slice 0 (2 MB) via Range request first to bypass googlevideo single-GET throttling
    let slice0 = await readStreamSlice(`bytes=0-${CHUNK_BYTES - 1}`, 0, 0, 1).catch(async (err) => {
      const msg = err instanceof Error ? err.message : '';
      if (msg.includes('HTTP 416') || msg.includes('HTTP 400')) {
        return readStreamSlice(null, 0, 0, 1);
      }
      throw err;
    });

    if (slice0.bytesRead < 1024) {
      throw new Error('Empty stream');
    }

    // Build first-200-byte signature header for immediate HTML/M3U8 & container verification
    const firstSliceCombined = new Uint8Array(Math.min(200, slice0.bytesRead));
    let copied = 0;
    for (const part of slice0.chunks) {
      if (copied >= 200) break;
      const take = Math.min(part.byteLength, 200 - copied);
      firstSliceCombined.set(part.subarray(0, take), copied);
      copied += take;
    }
    const asciiPrefix = new TextDecoder().decode(firstSliceCombined).trimStart().toLowerCase();
    if (
      asciiPrefix.startsWith('<!doctype') ||
      asciiPrefix.startsWith('<html') ||
      asciiPrefix.startsWith('#extm3u') ||
      asciiPrefix.startsWith('{')
    ) {
      throw new Error('Upstream returned HTML/JSON instead of media stream');
    }

    const meta = resolveFinalDownloadMetadata(
      format,
      candidateMime,
      slice0.resolvedMimeHeader,
      firstSliceCombined.buffer,
    );
    if (format === 'mp3') {
      const sniffedContainer = sniffContainerFromBuffer(firstSliceCombined.buffer);
      const ftypBrands = parseMp4FtypBrands(firstSliceCombined.buffer);
      const leadingHex = Array.from(firstSliceCombined.subarray(0, 12))
        .map((b) => b.toString(16).padStart(2, '0'))
        .join(' ');
      const compatible = isMetadataCompatibleWithFormat(format, meta, allowMuxedAudioFallback);
      const logFn = compatible ? console.info : console.warn;
      logFn('[MP3 Download Chunk] Slice 0 container & MIME verification', {
        title: shortTitle,
        candidateMime,
        rawContentType: slice0.rawContentTypeFull,
        upstreamContentType: slice0.upstreamContentType,
        resolvedMimeHeader: slice0.resolvedMimeHeader,
        sniffedContainer,
        ftypMajorBrand: ftypBrands.majorBrand || '(none)',
        ftypCompatibleBrands: ftypBrands.compatibleBrands,
        leadingHex,
        resolvedMeta: meta,
        compatible,
        allowMuxedAudioFallback,
      });
    }
    if (!isMetadataCompatibleWithFormat(format, meta, allowMuxedAudioFallback)) {
      throw new Error(`Format mismatch (expected ${format.toUpperCase()}, got ${meta.mimeType})`);
    }

    const allChunks: Uint8Array[] = [...slice0.chunks];
    let writtenBytes = slice0.bytesRead;

    // Parse total size from Content-Range: bytes 0-2097151/12345678
    const totalExpected = slice0.resolvedTotalBytes;
    let currentChunkIndex = 1;

    if (slice0.status === 206 && totalExpected > writtenBytes) {
      const remainingRanges: Array<{ idx: number; start: number; end: number }> = [];
      let cursor = writtenBytes;
      let chunkNo = 2;
      while (cursor < totalExpected) {
        const end = Math.min(totalExpected - 1, cursor + CHUNK_BYTES - 1);
        remainingRanges.push({ idx: chunkNo - 2, start: cursor, end });
        cursor = end + 1;
        chunkNo++;
      }
      const totalChunks = 1 + remainingRanges.length;
      const orderedParts = new Array<Uint8Array[]>(remainingRanges.length);
      let nextIdx = 0;
      let completedChunks = 1;
      let turboBytes = writtenBytes;
      let fatalTurboErr: Error | null = null;

      const turboWorker = async () => {
        while (!fatalTurboErr) {
          const i = nextIdx++;
          if (i >= remainingRanges.length) break;
          const r = remainingRanges[i];
          let chunkOk = false;
          let lastChunkErr: unknown = null;
          for (let attempt = 0; attempt < 4; attempt++) {
            try {
              const nextSlice = await readStreamSlice(
                `bytes=${r.start}-${r.end}`,
                turboBytes,
                totalExpected,
                Math.min(totalChunks, completedChunks + 1),
              );
              if (nextSlice.bytesRead <= 0) {
                throw new Error('Empty slice');
              }
              orderedParts[r.idx] = nextSlice.chunks;
              turboBytes += nextSlice.bytesRead;
              completedChunks += 1;
              emitChunkMetrics(turboBytes, totalExpected, completedChunks, totalChunks);
              chunkOk = true;
              break;
            } catch (err) {
              lastChunkErr = err;
              await new Promise((resWait) => window.setTimeout(resWait, 250 * (attempt + 1)));
            }
          }
          if (!chunkOk) {
            fatalTurboErr =
              lastChunkErr instanceof Error
                ? lastChunkErr
                : new Error('Turbo chunked download interrupted');
            return;
          }
        }
      };

      const workerCount = Math.min(TURBO_CONCURRENCY, remainingRanges.length);
      await Promise.all(Array.from({ length: workerCount }, () => turboWorker()));
      if (fatalTurboErr) {
        throw fatalTurboErr;
      }
      for (const partList of orderedParts) {
        if (partList) allChunks.push(...partList);
      }
      writtenBytes = turboBytes;
      emitChunkMetrics(writtenBytes, totalExpected, totalChunks, totalChunks);
    } else {
      emitChunkMetrics(writtenBytes, Math.max(totalExpected, writtenBytes), 1, 1);
    }

    return {
      blob: new Blob(allChunks as unknown as BlobPart[], { type: meta.mimeType }),
      meta,
    };
  };

  const fetchHlsVerifiedBlob = async (
    manifestUrl: string,
    uaKey: string,
    maxHeight: number,
    title: string,
  ): Promise<{ blob: Blob; meta: ReturnType<typeof resolveFinalDownloadMetadata> }> => {
    const shortTitle = title.slice(0, 32);
    const startedAt = Date.now();
    const wrapProxy = (rawUrl: string) =>
      rawUrl.includes('/api/yt?')
        ? rawUrl
        : `${effectiveApiBase || apiBase}/api/yt?action=proxy&url=${encodeURIComponent(rawUrl)}&ua=${encodeURIComponent(uaKey || 'ios')}`;

    const fetchTextWithTimeout = async (rawUrl: string): Promise<string> => {
      const ctrl = new AbortController();
      const timer = window.setTimeout(() => ctrl.abort(), 15_000);
      try {
        const res = await fetch(wrapProxy(rawUrl), { signal: ctrl.signal });
        if (!res.ok) throw new Error(`HLS playlist HTTP ${res.status}`);
        return await res.text();
      } finally {
        window.clearTimeout(timer);
      }
    };

    let activePlaylistUrl = manifestUrl;
    let playlistText = await fetchTextWithTimeout(activePlaylistUrl);
    if (!playlistText.includes('#EXTM3U')) {
      throw new Error('Invalid HLS playlist');
    }

    if (playlistText.includes('#EXT-X-STREAM-INF')) {
      const lines = playlistText.split(/\r?\n/);
      let bestUrl = '';
      let bestHeight = -1;
      let fallbackUrl = '';
      for (let i = 0; i < lines.length; i++) {
        const line = lines[i].trim();
        if (!line.startsWith('#EXT-X-STREAM-INF')) continue;
        const nextLine = (lines[i + 1] || '').trim();
        if (!nextLine || nextLine.startsWith('#')) continue;
        const resolved = new URL(nextLine, activePlaylistUrl).toString();
        if (!fallbackUrl) fallbackUrl = resolved;
        const resMatch = line.match(/RESOLUTION=\d+x(\d+)/i);
        const h = resMatch?.[1] ? Number.parseInt(resMatch[1], 10) : 360;
        if (h <= maxHeight && h >= bestHeight) {
          bestHeight = h;
          bestUrl = resolved;
        }
      }
      activePlaylistUrl = bestUrl || fallbackUrl;
      if (!activePlaylistUrl) throw new Error('No playable HLS variants');
      playlistText = await fetchTextWithTimeout(activePlaylistUrl);
    }

    const segments = playlistText
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter((l) => l && !l.startsWith('#'))
      .map((seg) => new URL(seg, activePlaylistUrl).toString());

    if (!segments.length) {
      throw new Error('HLS playlist has no media segments');
    }

    const parts: Uint8Array[] = [];
    let receivedBytes = 0;
    let firstSegMime = 'video/mp2t';
    const headerSample = new Uint8Array(200);
    let headerLen = 0;

    for (let idx = 0; idx < segments.length; idx++) {
      const segUrl = segments[idx];
      let segBuf: Uint8Array | null = null;
      let lastSegErr: unknown = null;
      for (let retry = 0; retry < 2; retry++) {
        const ctrl = new AbortController();
        const timer = window.setTimeout(() => ctrl.abort(), 20_000);
        try {
          const res = await fetch(wrapProxy(segUrl), { signal: ctrl.signal });
          if (!res.ok) throw new Error(`HLS segment HTTP ${res.status}`);
          if (idx === 0) {
            const ct = String(res.headers.get('content-type') || '')
              .split(';')[0]
              .trim()
              .toLowerCase();
            if (ct.startsWith('video/')) firstSegMime = ct;
          }
          segBuf = new Uint8Array(await res.arrayBuffer());
          break;
        } catch (err) {
          lastSegErr = err;
        } finally {
          window.clearTimeout(timer);
        }
      }
      if (!segBuf || !segBuf.byteLength) {
        throw lastSegErr instanceof Error ? lastSegErr : new Error('HLS segment download failed');
      }
      if (headerLen < headerSample.byteLength) {
        const copyLen = Math.min(segBuf.byteLength, headerSample.byteLength - headerLen);
        headerSample.set(segBuf.subarray(0, copyLen), headerLen);
        headerLen += copyLen;
      }
      parts.push(segBuf);
      receivedBytes += segBuf.byteLength;
      const pct = Math.min(99, Math.max(1, Math.round(((idx + 1) / segments.length) * 100)));
      const elapsedSec = Math.max(0.2, (Date.now() - startedAt) / 1000);
      const speedBytesPerSec = Math.round(receivedBytes / elapsedSec);
      setDownloadProgress({
        label: `MP4 • ${shortTitle}`,
        percent: pct,
        receivedBytes,
        totalBytes: Math.round((receivedBytes / (idx + 1)) * segments.length),
        chunkIndex: idx + 1,
        totalChunks: segments.length,
        speedBytesPerSec,
        indeterminate: false,
      });
      setStatusBanner(
        `Downloading MP4 ${pct}% • ${formatBytes(receivedBytes)} • Segment ${idx + 1}/${segments.length}`,
      );
    }

    const meta = resolveFinalDownloadMetadata(
      'mp4',
      firstSegMime,
      firstSegMime,
      headerSample.buffer,
    );
    setDownloadProgress({
      label: `MP4 • ${shortTitle}`,
      percent: 100,
      receivedBytes,
      totalBytes: receivedBytes,
      chunkIndex: segments.length,
      totalChunks: segments.length,
      speedBytesPerSec: Math.round(receivedBytes / Math.max(0.2, (Date.now() - startedAt) / 1000)),
      indeterminate: false,
    });
    return {
      blob: new Blob(parts as unknown as BlobPart[], { type: meta.mimeType }),
      meta,
    };
  };

  const MAX_CONCURRENT_DOWNLOADS = 2;
  const PERSIST_CHECKPOINT_BYTES = 1_572_864; // ~1.5 MB IndexedDB checkpoint interval

  const persistDownloadTaskToDb = useCallback(
    (task: DownloadQueueTask, forcePaused = false) => {
      if (task.status === 'COMPLETED' || task.status === 'CANCELLED') {
        lastPersistedBytesRef.current.delete(task.taskId);
        void deletePersistedDownloadTask(task.taskId);
        return;
      }
      const session = downloadSessionsRef.current.get(task.taskId);
      const effectiveStatus: PersistedDownloadQueueRecord['status'] =
        forcePaused && (task.status === 'DOWNLOADING' || task.status === 'QUEUED')
          ? 'PAUSED'
          : task.status;
      const partialBlob =
        session && session.chunks.length > 0
          ? new Blob(session.chunks as unknown as BlobPart[], {
              type:
                session.resolvedMeta?.mimeType ||
                session.candidateMime ||
                'application/octet-stream',
            })
          : null;
      const hlsSegmentsBlob =
        session?.hlsSegments && session.hlsSegments.length > 0
          ? new Blob(session.hlsSegments as unknown as BlobPart[], {
              type: session.hlsFirstSegMime || 'video/mp2t',
            })
          : null;
      const downloadedBytes = session?.downloadedBytes ?? task.downloadedBytes;
      const totalBytes = Math.max(session?.totalBytes ?? 0, task.totalBytes);
      const progressPercent =
        totalBytes > 0
          ? Math.min(99, Math.max(0, Math.round((downloadedBytes / totalBytes) * 100)))
          : task.progressPercent;
      lastPersistedBytesRef.current.set(task.taskId, downloadedBytes);
      const record: PersistedDownloadQueueRecord = {
        taskId: task.taskId,
        item: task.item,
        format: task.format,
        qualityLabel: task.qualityLabel,
        status: effectiveStatus,
        progressPercent,
        downloadedBytes,
        totalBytes,
        supportsRange: Boolean(session?.supportsRange),
        resumableProxyUrl: session?.resumableProxyUrl || '',
        candidateMime: session?.candidateMime || '',
        allowMuxedAudioFallback: Boolean(session?.allowMuxedAudioFallback),
        resolvedMeta: session?.resolvedMeta ?? null,
        statusMessage:
          effectiveStatus === 'PAUSED'
            ? 'Paused — tap Resume to continue'
            : task.statusMessage,
        createdAtMs: task.createdAtMs,
        updatedAtMs: Date.now(),
        partialBlob,
        hlsManifestUrl: session?.hlsManifestUrl,
        hlsUaKey: session?.hlsUaKey,
        hlsNextIndex: session?.hlsNextIndex,
        hlsTotalSegments: session?.hlsTotalSegments,
        hlsFirstSegMime: session?.hlsFirstSegMime,
        hlsSegmentsBlob,
      };
      void savePersistedDownloadTask(record);
    },
    [],
  );

  const updateDownloadTask = useCallback(
    (taskId: string, updater: (task: DownloadQueueTask) => DownloadQueueTask) => {
      const next = downloadQueueRef.current.map((t) => (t.taskId === taskId ? updater(t) : t));
      downloadQueueRef.current = next;
      setDownloadQueue(next);
    },
    [],
  );

  const removeDownloadTask = useCallback((taskId: string) => {
    const next = downloadQueueRef.current.filter((t) => t.taskId !== taskId);
    downloadQueueRef.current = next;
    setDownloadQueue(next);
    lastPersistedBytesRef.current.delete(taskId);
    void deletePersistedDownloadTask(taskId);
  }, []);

  // Hydrate persisted incomplete Web download queue & partial binary bytes from IndexedDB on startup
  useEffect(() => {
    let cancelled = false;
    void (async () => {
      const persisted = await loadPersistedDownloadQueue();
      if (cancelled || !persisted.length) return;
      const restoredTasks: DownloadQueueTask[] = [];
      for (const rec of persisted) {
        if (downloadQueueRef.current.some((t) => t.taskId === rec.taskId)) continue;
        const session = createResumableRangeSession();
        session.supportsRange = rec.supportsRange;
        session.resumableProxyUrl = rec.resumableProxyUrl || '';
        session.candidateMime = rec.candidateMime || '';
        session.allowMuxedAudioFallback = Boolean(rec.allowMuxedAudioFallback);
        session.resolvedMeta = rec.resolvedMeta ?? null;
        session.totalBytes = rec.totalBytes || 0;

        if (rec.hlsSegmentsBlob instanceof Blob && rec.hlsSegmentsBlob.size > 0 && rec.hlsManifestUrl) {
          const buf = await rec.hlsSegmentsBlob.arrayBuffer();
          const bytes = new Uint8Array(buf);
          session.hlsSegments = [bytes];
          session.hlsManifestUrl = rec.hlsManifestUrl;
          session.hlsUaKey = rec.hlsUaKey || 'ios';
          session.hlsNextIndex = rec.hlsNextIndex ?? 0;
          session.hlsTotalSegments = rec.hlsTotalSegments ?? 0;
          session.hlsFirstSegMime = rec.hlsFirstSegMime || 'video/mp2t';
          const sampleLen = Math.min(200, bytes.byteLength);
          const sample = new Uint8Array(200);
          sample.set(bytes.subarray(0, sampleLen), 0);
          session.hlsHeaderSample = sample;
          session.hlsHeaderLen = sampleLen;
          session.downloadedBytes = bytes.byteLength;
        } else if (rec.partialBlob instanceof Blob && rec.partialBlob.size > 0) {
          const buf = await rec.partialBlob.arrayBuffer();
          const bytes = new Uint8Array(buf);
          session.chunks = [bytes];
          session.downloadedBytes = bytes.byteLength;
        } else {
          session.downloadedBytes = 0;
        }

        downloadSessionsRef.current.set(rec.taskId, session);
        lastPersistedBytesRef.current.set(rec.taskId, session.downloadedBytes);
        const restoredStatus: DownloadQueueTask['status'] =
          rec.status === 'FAILED' ? 'FAILED' : 'PAUSED';
        const restoredPct =
          session.totalBytes > 0
            ? Math.min(99, Math.max(0, Math.round((session.downloadedBytes / session.totalBytes) * 100)))
            : rec.progressPercent;
        restoredTasks.push({
          taskId: rec.taskId,
          item: rec.item,
          format: rec.format,
          qualityLabel: rec.qualityLabel,
          status: restoredStatus,
          progressPercent: restoredPct,
          downloadedBytes: session.downloadedBytes,
          totalBytes: session.totalBytes,
          speedBytesPerSec: 0,
          statusMessage:
            restoredStatus === 'FAILED'
              ? rec.statusMessage || 'Download interrupted. Tap Retry.'
              : session.downloadedBytes > 0
                ? `Restored ${formatBytes(session.downloadedBytes)} — tap Resume`
                : 'Paused — tap Resume to continue',
          completedMedia: null,
          createdAtMs: rec.createdAtMs || Date.now(),
        });
      }
      if (!cancelled && restoredTasks.length > 0) {
        const merged = [...downloadQueueRef.current, ...restoredTasks];
        downloadQueueRef.current = merged;
        setDownloadQueue(merged);
      }
    })();

    const handleBeforeUnload = () => {
      for (const ctrl of downloadControllersRef.current.values()) {
        ctrl.pause();
      }
      for (const task of downloadQueueRef.current) {
        if (task.status !== 'COMPLETED' && task.status !== 'CANCELLED') {
          persistDownloadTaskToDb(task, true);
        }
      }
    };
    window.addEventListener('beforeunload', handleBeforeUnload);
    return () => {
      cancelled = true;
      window.removeEventListener('beforeunload', handleBeforeUnload);
      handleBeforeUnload();
      downloadControllersRef.current.clear();
      downloadSessionsRef.current.clear();
      activeDownloadTasksRef.current.clear();
    };
  }, [persistDownloadTaskToDb]);

  const executeDownloadTaskRef = useRef<(taskId: string) => Promise<void>>(async () => {});

  const pumpDownloadQueue = useCallback(() => {
    const maxLimit = batch4PrefsRef.current.maxConcurrentDownloads || 2;
    while (activeDownloadTasksRef.current.size < maxLimit) {
      const nextTask = downloadQueueRef.current.find(
        (task) =>
          task.status === 'QUEUED' && !activeDownloadTasksRef.current.has(task.taskId),
      );
      if (!nextTask) break;
      activeDownloadTasksRef.current.add(nextTask.taskId);
      void executeDownloadTaskRef.current(nextTask.taskId);
    }
  }, []);

  const executeDownloadTask = async (taskId: string) => {
    const taskSnapshot = downloadQueueRef.current.find((t) => t.taskId === taskId);
    if (!taskSnapshot) {
      activeDownloadTasksRef.current.delete(taskId);
      return;
    }

    const { item, format } = taskSnapshot;
    const control = new WebDownloadControlSignal();
    downloadControllersRef.current.set(taskId, control);

    let session = downloadSessionsRef.current.get(taskId);
    if (!session) {
      session = createResumableRangeSession();
      downloadSessionsRef.current.set(taskId, session);
    }

    const effectiveQuality = taskSnapshot.qualityOverride ?? safety.downloadQuality;
    const maxHeight =
      effectiveQuality === 'SD_360' ? 360 : effectiveQuality === 'HD_720' ? 720 : 1080;
    const cleanVideoId = item.id.trim().replace(/_(mp4|mp3)$/i, '');
    const safeTitle = item.title.replace(/[^a-zA-Z0-9._-]+/g, '_').slice(0, 64) || cleanVideoId;
    const uaFallbacks = ['vr', 'android', 'ios', 'kids', 'browser'];

    updateDownloadTask(taskId, (t) => ({
      ...t,
      status: 'DOWNLOADING',
      statusMessage: session!.downloadedBytes > 0 ? 'Resuming…' : 'Connecting stream…',
    }));

    const onTaskProgress = (p: {
      downloadedBytes: number;
      totalBytes: number;
      percent: number;
      speedBytesPerSec: number;
    }) => {
      let updatedSnapshot: DownloadQueueTask | null = null;
      updateDownloadTask(taskId, (t) => {
        if (t.status !== 'DOWNLOADING') return t;
        updatedSnapshot = {
          ...t,
          downloadedBytes: p.downloadedBytes,
          totalBytes: p.totalBytes > 0 ? p.totalBytes : t.totalBytes,
          progressPercent: p.percent,
          speedBytesPerSec: p.speedBytesPerSec,
          statusMessage: '',
        };
        return updatedSnapshot;
      });
      const lastSaved = lastPersistedBytesRef.current.get(taskId) ?? 0;
      if (updatedSnapshot && p.downloadedBytes - lastSaved >= PERSIST_CHECKPOINT_BYTES) {
        persistDownloadTaskToDb(updatedSnapshot, false);
      }
    };

    try {
      const resolveBundle = async (forceFresh: boolean, excludeHosts?: string[]) => {
        const modeHint = 'download' as const;
        const rotateOpts =
          excludeHosts && excludeHosts.length > 0 ? { rotate: true, excludeHosts } : undefined;
        let data = await resolveStreamsFast(
          cleanVideoId,
          16000,
          forceFresh,
          modeHint,
          rotateOpts,
        ).catch(() => ({} as Record<string, unknown>));
        const hasAny =
          (Array.isArray(data.audioCandidates) && data.audioCandidates.length > 0) ||
          (Array.isArray(data.videoCandidates) && data.videoCandidates.length > 0) ||
          Boolean(data.audioUrl) ||
          Boolean(data.streamUrl);
        if (!hasAny && !forceFresh) {
          data = await resolveStreamsFast(
            cleanVideoId,
            18000,
            true,
            modeHint,
            rotateOpts,
          ).catch(() => ({} as Record<string, unknown>));
        }
        const videoCandidates = (Array.isArray(data.videoCandidates)
          ? data.videoCandidates
          : []) as StreamCandidate[];
        const audioCandidates = (Array.isArray(data.audioCandidates)
          ? data.audioCandidates
          : []) as StreamCandidate[];

        const preResolved: StreamCandidate[] = [];
        if (format === 'mp3') {
          if (
            typeof data.audioUrl === 'string' &&
            (data.audioUrl.startsWith('https://') || data.audioUrl.startsWith('/api/yt?'))
          ) {
            preResolved.push({
              url: data.audioUrl,
              mimeType: inferMimeFromStreamUrl(data.audioUrl),
              isAudioOnly: true,
              uaKey: 'vr',
            });
          }
          if (
            !forceFresh &&
            item.audioUrl &&
            (item.audioUrl.startsWith('https://') || item.audioUrl.startsWith('/api/yt?'))
          ) {
            preResolved.push({
              url: item.audioUrl,
              mimeType: inferMimeFromStreamUrl(item.audioUrl),
              isAudioOnly: true,
              uaKey: 'vr',
            });
          }
        } else {
          if (
            typeof data.streamUrl === 'string' &&
            (data.streamUrl.startsWith('https://') || data.streamUrl.startsWith('/api/yt?'))
          ) {
            preResolved.push({
              url: data.streamUrl,
              mimeType: isHlsStream(data.streamUrl) ? 'application/x-mpegurl' : 'video/mp4',
              isAudioOnly: false,
              uaKey: 'vr',
            });
          }
          if (
            !forceFresh &&
            item.streamUrl &&
            (item.streamUrl.startsWith('https://') || item.streamUrl.startsWith('/api/yt?'))
          ) {
            preResolved.push({
              url: item.streamUrl,
              mimeType: isHlsStream(item.streamUrl) ? 'application/x-mpegurl' : 'video/mp4',
              isAudioOnly: false,
              uaKey: 'vr',
            });
          }
        }

        const primaryCandidates = selectDownloadCandidates(
          format,
          preResolved,
          audioCandidates,
          videoCandidates,
          maxHeight,
          false,
        );
        const hlsCandidates =
          format === 'mp4' ? selectHlsVideoCandidates(preResolved, videoCandidates) : [];
        const muxedAudioFallback =
          format === 'mp3'
            ? selectDownloadCandidates('mp3', [], [], videoCandidates, 360, true)
            : [];
        return {
          data,
          primaryCandidates,
          hlsCandidates,
          muxedAudioFallback,
          botBlocked: Boolean(data.botBlocked),
        };
      };

      let downloadedBlob: Blob | null = null;
      let resolvedMeta: ReturnType<typeof resolveFinalDownloadMetadata> | null = null;
      let lastErr = '';
      let sawBotBlocked = false;
      const failedMirrorHosts = new Set<string>();

      // Fast-path byte-exact Resume on existing HLS or HTTP Range session
      if (session.hlsManifestUrl && (session.hlsNextIndex ?? 0) > 0 && format === 'mp4') {
        const hlsRes = await fetchResumableHlsMedia({
          manifestUrl: session.hlsManifestUrl,
          uaKey: session.hlsUaKey || 'ios',
          maxHeight,
          apiBase: effectiveApiBase || apiBase,
          session,
          control,
          resolveMetadata: resolveFinalDownloadMetadata,
          onProgress: onTaskProgress,
        });
        if (hlsRes.paused) {
          updateDownloadTask(taskId, (t) => ({
            ...t,
            status: 'PAUSED',
            speedBytesPerSec: 0,
            statusMessage: 'Paused — tap Resume to continue',
          }));
          return;
        }
        if (hlsRes.cancelled) {
          downloadSessionsRef.current.delete(taskId);
          removeDownloadTask(taskId);
          return;
        }
        if (hlsRes.ok && hlsRes.blob && hlsRes.meta) {
          downloadedBlob = hlsRes.blob;
          resolvedMeta = hlsRes.meta;
        } else {
          lastErr = hlsRes.error || 'HLS resume failed';
          resetResumableSession(session);
        }
      } else if (session.resumableProxyUrl && session.downloadedBytes > 0) {
        const directResume = await fetchResumableRangeMedia({
          proxyUrl: session.resumableProxyUrl,
          format,
          candidateMime: session.candidateMime || (format === 'mp3' ? 'audio/mp4' : 'video/mp4'),
          allowMuxedAudioFallback: session.allowMuxedAudioFallback,
          session,
          control,
          resolveMetadata: resolveFinalDownloadMetadata,
          isMetadataCompatible: isMetadataCompatibleWithFormat,
          onProgress: onTaskProgress,
        });
        if (directResume.paused) {
          updateDownloadTask(taskId, (t) => ({
            ...t,
            status: 'PAUSED',
            speedBytesPerSec: 0,
            statusMessage: 'Paused — tap Resume to continue',
          }));
          return;
        }
        if (directResume.cancelled) {
          downloadSessionsRef.current.delete(taskId);
          removeDownloadTask(taskId);
          return;
        }
        if (directResume.ok && directResume.blob && directResume.meta) {
          downloadedBlob = directResume.blob;
          resolvedMeta = directResume.meta;
        } else if (directResume.expiredUrl) {
          updateDownloadTask(taskId, (t) => ({
            ...t,
            statusMessage: 'Refreshing expired link & resuming…',
          }));
        } else {
          lastErr = directResume.error || 'Resume interrupted';
          resetResumableSession(session);
        }
      }

      const attemptCandidates = async (
        candidates: StreamCandidate[],
        allowMuxedAudioFallback: boolean,
      ): Promise<'ok' | 'paused' | 'cancelled' | 'failed'> => {
        if (!candidates.length) return 'failed';
        if (control.isCancelled()) return 'cancelled';
        if (control.isPaused()) return 'paused';

        const probeResult = await webStreamHealthMonitor.selectHealthyCandidate(
          candidates,
          apiBase,
          {
            config: cloudflareConfig,
            maxProbes: 4,
            timeoutMs: 3200,
            onStatus: setMirrorProbeStatus,
          },
        );
        probeResult.failedHosts.forEach((h) => failedMirrorHosts.add(h));

        const orderedCandidates: StreamCandidate[] = [];
        if (probeResult.selected) orderedCandidates.push(probeResult.selected);
        for (const c of candidates) {
          if (!orderedCandidates.some((existing) => existing.url === c.url)) {
            orderedCandidates.push(c);
          }
        }

        for (const cand of orderedCandidates.slice(0, 6)) {
          const triedUas = Array.from(new Set([cand.uaKey || 'vr', ...uaFallbacks]));
          const candExt = extensionForMime(cand.mimeType) || (format === 'mp3' ? 'm4a' : 'mp4');
          const host = extractMirrorHostFromUrl(cand.url);
          for (const ua of triedUas.slice(0, 3)) {
            if (control.isCancelled()) return 'cancelled';
            if (control.isPaused()) return 'paused';

            const rawCandUrl = cand.url;
            const proxyUrl = rawCandUrl.includes('/api/yt?')
              ? rawCandUrl
              : buildStreamProxyUrl(rawCandUrl, effectiveApiBase, ua, {
                  filename: `${safeTitle}.${candExt}`,
                });
            const outcome = await fetchResumableRangeMedia({
              proxyUrl,
              format,
              candidateMime: cand.mimeType,
              allowMuxedAudioFallback,
              session: session!,
              control,
              resolveMetadata: resolveFinalDownloadMetadata,
              isMetadataCompatible: isMetadataCompatibleWithFormat,
              onProgress: onTaskProgress,
            });
            if (outcome.paused) return 'paused';
            if (outcome.cancelled) return 'cancelled';
            if (outcome.ok && outcome.blob && outcome.meta) {
              downloadedBlob = outcome.blob;
              resolvedMeta = outcome.meta;
              return 'ok';
            }

            const msg = outcome.error || 'Network error';
            lastErr = msg;
            const isRateLimit = outcome.httpStatus === 429 || msg.includes('429');
            if (host) {
              failedMirrorHosts.add(host);
              webStreamHealthMonitor.recordOutcome(host, false, isRateLimit ? 429 : 502, 0);
            }
            if (isRateLimit) {
              setMirrorProbeStatus({
                phase: 'failover',
                activeMirrorLabel: '429 Failover • Rotating mirrors',
                mirrorHost: host,
                latencyMs: 0,
                failoverCount: failedMirrorHosts.size,
                detail: 'Rate limit detected during download — switching mirror',
                viaCloudflare: Boolean(cloudflareConfig.enabled && cloudflareConfig.workerUrl),
                updatedAt: Date.now(),
              });
            }
            // If we failed before downloading any bytes or format mismatch, reset partial session before switching candidates
            if (session!.downloadedBytes === 0 || msg.includes('Format mismatch')) {
              resetResumableSession(session!);
            }
            if (isRateLimit || msg.includes('502') || msg.includes('503') || !msg.includes('403')) {
              break;
            }
          }
        }
        return 'failed';
      };

      if (!downloadedBlob || !resolvedMeta) {
        let bundle = await resolveBundle(session.downloadedBytes > 0);
        sawBotBlocked = bundle.botBlocked;

        if (
          !bundle.primaryCandidates.length &&
          !bundle.hlsCandidates.length &&
          !bundle.muxedAudioFallback.length
        ) {
          bundle = await resolveBundle(true);
          sawBotBlocked = sawBotBlocked || bundle.botBlocked;
        }

        let attemptState = await attemptCandidates(bundle.primaryCandidates, false);
        if (attemptState === 'paused') {
          updateDownloadTask(taskId, (t) => ({
            ...t,
            status: 'PAUSED',
            speedBytesPerSec: 0,
            statusMessage: 'Paused — tap Resume to continue',
          }));
          return;
        }
        if (attemptState === 'cancelled') {
          downloadSessionsRef.current.delete(taskId);
          removeDownloadTask(taskId);
          return;
        }

        if (
          attemptState !== 'ok' &&
          (bundle.primaryCandidates.length > 0 || failedMirrorHosts.size > 0)
        ) {
          const excludeList = Array.from(failedMirrorHosts);
          updateDownloadTask(taskId, (t) => ({
            ...t,
            statusMessage:
              excludeList.length > 0
                ? `Rotating mirrors (${excludeList.length} busy)…`
                : 'Refreshing stream link…',
          }));
          const freshBundle = await resolveBundle(true, excludeList);
          sawBotBlocked = sawBotBlocked || freshBundle.botBlocked;
          if (freshBundle.primaryCandidates.length > 0) {
            bundle = freshBundle;
            attemptState = await attemptCandidates(freshBundle.primaryCandidates, false);
            if (attemptState === 'paused') {
              updateDownloadTask(taskId, (t) => ({
                ...t,
                status: 'PAUSED',
                speedBytesPerSec: 0,
                statusMessage: 'Paused — tap Resume to continue',
              }));
              return;
            }
            if (attemptState === 'cancelled') {
              downloadSessionsRef.current.delete(taskId);
              removeDownloadTask(taskId);
              return;
            }
          } else if (
            freshBundle.hlsCandidates.length > 0 ||
            freshBundle.muxedAudioFallback.length > 0
          ) {
            bundle = freshBundle;
          }
        }

        if (attemptState !== 'ok' && format === 'mp4' && bundle.hlsCandidates.length > 0) {
          resetResumableSession(session);
          for (const hlsCand of bundle.hlsCandidates.slice(0, 2)) {
            const hlsRes = await fetchResumableHlsMedia({
              manifestUrl: hlsCand.url,
              uaKey: hlsCand.uaKey || 'ios',
              maxHeight,
              apiBase: effectiveApiBase || apiBase,
              session,
              control,
              resolveMetadata: resolveFinalDownloadMetadata,
              onProgress: onTaskProgress,
            });
            if (hlsRes.paused) {
              updateDownloadTask(taskId, (t) => ({
                ...t,
                status: 'PAUSED',
                speedBytesPerSec: 0,
                statusMessage: 'Paused — tap Resume to continue',
              }));
              return;
            }
            if (hlsRes.cancelled) {
              downloadSessionsRef.current.delete(taskId);
              removeDownloadTask(taskId);
              return;
            }
            if (hlsRes.ok && hlsRes.blob && hlsRes.meta) {
              downloadedBlob = hlsRes.blob;
              resolvedMeta = hlsRes.meta;
              attemptState = 'ok';
              break;
            }
            lastErr = hlsRes.error || 'HLS fallback failed';
            resetResumableSession(session);
          }
        }

        if (attemptState !== 'ok' && format === 'mp3' && bundle.muxedAudioFallback.length > 0) {
          resetResumableSession(session);
          attemptState = await attemptCandidates(bundle.muxedAudioFallback, true);
          if (attemptState === 'paused') {
            updateDownloadTask(taskId, (t) => ({
              ...t,
              status: 'PAUSED',
              speedBytesPerSec: 0,
              statusMessage: 'Paused — tap Resume to continue',
            }));
            return;
          }
          if (attemptState === 'cancelled') {
            downloadSessionsRef.current.delete(taskId);
            removeDownloadTask(taskId);
            return;
          }
        }

        if (attemptState !== 'ok' || !downloadedBlob || !resolvedMeta) {
          const failMsg =
            !bundle.primaryCandidates.length &&
            !bundle.hlsCandidates.length &&
            !bundle.muxedAudioFallback.length
              ? sawBotBlocked
                ? 'YouTube temporarily rate-limited stream lookup. Tap Retry.'
                : `Direct ${format.toUpperCase()} stream unavailable right now. Tap Retry.`
              : `Download failed (${lastErr || 'stream blocked'}). Tap Retry.`;
          updateDownloadTask(taskId, (t) => ({
            ...t,
            status: 'FAILED',
            speedBytesPerSec: 0,
            statusMessage: failMsg,
          }));
          setRetryDownloadRequest({ item, format });
          setStatusBanner(failMsg);
          return;
        }
      }

      const record = buildOfflineMediaRecord({
        id: `${item.id}_${format}`,
        title: item.title,
        channel: item.channel,
        thumbnailUrl: item.thumbnailUrl,
        createdAt: Date.now(),
        blob: downloadedBlob,
        meta: resolvedMeta,
      });
      await saveOfflineMedia(record);
      await refreshOfflineLibrary();

      const finalFileName = `${safeTitle}.${record.extension || (format === 'mp3' ? 'm4a' : 'mp4')}`;
      const effectiveDestination =
        taskSnapshot.destinationOverride ?? safety.downloadDestination;
      if (effectiveDestination === 'GALLERY_FILES') {
        if (window.venomElectron?.saveOfflineFile) {
          const bytes = new Uint8Array(await record.blob.arrayBuffer());
          await window.venomElectron.saveOfflineFile(finalFileName, bytes);
        } else {
          const dlUrl = URL.createObjectURL(record.blob);
          const a = document.createElement('a');
          a.href = dlUrl;
          a.download = finalFileName;
          document.body.appendChild(a);
          a.click();
          a.remove();
          window.setTimeout(() => URL.revokeObjectURL(dlUrl), 3000);
        }
      }

      const playableUrl = URL.createObjectURL(record.blob);
      blobUrlsRef.current.push(playableUrl);
      const completedItem: MediaItem = {
        id: record.id,
        title: record.title,
        channel: record.channel,
        thumbnailUrl: record.thumbnailUrl,
        durationSec: 0,
        durationText: format === 'mp3' ? 'Offline MP3' : 'Offline MP4',
        viewsText: formatBytes(record.sizeBytes),
        viewsCount: 0,
        uploadedTimestamp: record.createdAt,
        source: 'OFFLINE_LOCAL',
        mimeType: record.mimeType,
        blobUrl: playableUrl,
      };

      downloadSessionsRef.current.delete(taskId);
      lastPersistedBytesRef.current.delete(taskId);
      void deletePersistedDownloadTask(taskId);
      updateDownloadTask(taskId, (t) => ({
        ...t,
        status: 'COMPLETED',
        progressPercent: 100,
        downloadedBytes: record.sizeBytes,
        totalBytes: record.sizeBytes,
        speedBytesPerSec: 0,
        statusMessage: 'Saved to Offline Library',
        completedMedia: completedItem,
      }));
      setLastDownloadedItem(completedItem);
      setDownloadProgress(null);
      setRetryDownloadRequest(null);
      setStatusBanner(
        `Downloaded ${format.toUpperCase()} (${formatBytes(
          record.sizeBytes,
        )}) to Offline Library — ready to play!`,
      );
    } catch (err) {
      if (control.isCancelled()) {
        downloadSessionsRef.current.delete(taskId);
        removeDownloadTask(taskId);
        return;
      }
      if (control.isPaused()) {
        updateDownloadTask(taskId, (t) => ({
          ...t,
          status: 'PAUSED',
          speedBytesPerSec: 0,
          statusMessage: 'Paused — tap Resume to continue',
        }));
        return;
      }
      const errMsg =
        err instanceof Error && err.message
          ? err.message
          : 'Download interrupted. Tap Retry.';
      updateDownloadTask(taskId, (t) => ({
        ...t,
        status: 'FAILED',
        speedBytesPerSec: 0,
        statusMessage: errMsg,
      }));
      setRetryDownloadRequest({ item, format });
      setStatusBanner(errMsg);
    } finally {
      const latestTask = downloadQueueRef.current.find((t) => t.taskId === taskId);
      if (latestTask && (latestTask.status === 'PAUSED' || latestTask.status === 'FAILED')) {
        persistDownloadTaskToDb(latestTask, false);
      }
      downloadControllersRef.current.delete(taskId);
      activeDownloadTasksRef.current.delete(taskId);
      pumpDownloadQueue();
    }
  };
  executeDownloadTaskRef.current = executeDownloadTask;

  const pauseDownload = useCallback(
    (taskId: string) => {
      const ctrl = downloadControllersRef.current.get(taskId);
      if (ctrl) {
        ctrl.pause();
      }
      let pausedTask: DownloadQueueTask | null = null;
      updateDownloadTask(taskId, (t) => {
        if (t.status !== 'DOWNLOADING' && t.status !== 'QUEUED') return t;
        pausedTask = {
          ...t,
          status: 'PAUSED',
          speedBytesPerSec: 0,
          statusMessage: 'Paused — tap Resume to continue',
        };
        return pausedTask;
      });
      if (pausedTask) {
        persistDownloadTaskToDb(pausedTask, true);
      }
      pumpDownloadQueue();
    },
    [persistDownloadTaskToDb, pumpDownloadQueue, updateDownloadTask],
  );

  const resumeDownload = useCallback(
    (taskId: string) => {
      let resumedTask: DownloadQueueTask | null = null;
      updateDownloadTask(taskId, (t) => {
        if (t.status !== 'PAUSED') return t;
        resumedTask = {
          ...t,
          status: 'QUEUED',
          statusMessage: 'Queued to resume…',
        };
        return resumedTask;
      });
      if (resumedTask) {
        persistDownloadTaskToDb(resumedTask, false);
      }
      pumpDownloadQueue();
    },
    [persistDownloadTaskToDb, pumpDownloadQueue, updateDownloadTask],
  );

  const retryDownload = useCallback(
    (taskId: string) => {
      downloadSessionsRef.current.delete(taskId);
      lastPersistedBytesRef.current.delete(taskId);
      let retriedTask: DownloadQueueTask | null = null;
      updateDownloadTask(taskId, (t) => {
        retriedTask = {
          ...t,
          status: 'QUEUED',
          progressPercent: 0,
          downloadedBytes: 0,
          totalBytes: 0,
          speedBytesPerSec: 0,
          statusMessage: 'Retrying…',
          completedMedia: null,
        };
        return retriedTask;
      });
      if (retriedTask) {
        persistDownloadTaskToDb(retriedTask, false);
      }
      pumpDownloadQueue();
    },
    [persistDownloadTaskToDb, pumpDownloadQueue, updateDownloadTask],
  );

  const cancelDownload = useCallback(
    (taskId: string) => {
      const ctrl = downloadControllersRef.current.get(taskId);
      if (ctrl) {
        ctrl.cancel();
        downloadControllersRef.current.delete(taskId);
      }
      downloadSessionsRef.current.delete(taskId);
      activeDownloadTasksRef.current.delete(taskId);
      removeDownloadTask(taskId);
      pumpDownloadQueue();
    },
    [pumpDownloadQueue, removeDownloadTask],
  );

  const clearCompletedDownloads = useCallback(() => {
    const next = downloadQueueRef.current.filter(
      (task) =>
        task.status === 'DOWNLOADING' ||
        task.status === 'QUEUED' ||
        task.status === 'PAUSED',
    );
    downloadQueueRef.current = next;
    setDownloadQueue(next);
    void clearCompletedPersistedDownloads(next.map((t) => t.taskId));
  }, []);

  const handleDownload = async (
    item: MediaItem,
    format: 'mp4' | 'mp3',
    destinationOverride?: DownloadDestination,
    qualityOverride?: DownloadQuality,
  ) => {
    const activePlatformCtrl = normalizePlatformControls(adminConfig.platformControls)[
      window.venomElectron?.isDesktopApp ? 'windowsExe' : 'web'
    ];
    if (!adminConfig.features.downloads || !activePlatformCtrl.downloadsEnabled) {
      setStatusBanner('Downloads are currently paused by Admin for this platform.');
      return;
    }

    const cleanVideoId = item.id.trim().replace(/_(mp4|mp3)$/i, '');
    const taskId = `${cleanVideoId}_${format}`;
    const existing = downloadQueueRef.current.find((t) => t.taskId === taskId);

    if (existing) {
      if (existing.status === 'DOWNLOADING' || existing.status === 'QUEUED') {
        setStatusBanner(
          `${format.toUpperCase()} download already active for "${item.title.slice(0, 32)}".`,
        );
        return;
      }
      if (existing.status === 'PAUSED') {
        resumeDownload(taskId);
        setStatusBanner(`Resuming ${format.toUpperCase()} — ${item.title.slice(0, 32)}…`);
        return;
      }
      if (existing.status === 'FAILED' || existing.status === 'CANCELLED') {
        retryDownload(taskId);
        setStatusBanner(`Retrying ${format.toUpperCase()} — ${item.title.slice(0, 32)}…`);
        return;
      }
      // If previously COMPLETED, replace with a fresh download task
      removeDownloadTask(taskId);
    }

    const chosenQuality = qualityOverride ?? safety.downloadQuality;
    const qualityTag = format === 'mp4' ? chosenQuality.replace('_', ' ') : 'Audio';
    const newTask: DownloadQueueTask = {
      taskId,
      item,
      format,
      qualityLabel: qualityTag,
      qualityOverride: format === 'mp4' ? qualityOverride : undefined,
      destinationOverride,
      status: 'QUEUED',
      progressPercent: 0,
      downloadedBytes: 0,
      totalBytes: 0,
      speedBytesPerSec: 0,
      statusMessage:
        destinationOverride === 'GALLERY_FILES'
          ? 'Queued for Gallery / Device Save'
          : 'Added to download queue',
      completedMedia: null,
      createdAtMs: Date.now(),
    };
    const nextQueue = [newTask, ...downloadQueueRef.current];
    downloadQueueRef.current = nextQueue;
    setDownloadQueue(nextQueue);
    persistDownloadTaskToDb(newTask, false);
    setStatusBanner(
      destinationOverride === 'GALLERY_FILES'
        ? `Saving ${format.toUpperCase()} (${qualityTag}) to Gallery — ${item.title.slice(0, 32)}`
        : `Queued ${format.toUpperCase()} (${qualityTag}) — ${item.title.slice(0, 32)}`,
    );
    pumpDownloadQueue();
  };

  const handleImportFiles = async (files: FileList | null) => {
    if (!files?.length) return;
    let importedCount = 0;
    try {
      for (const file of Array.from(files)) {
        const lowerName = file.name.toLowerCase();
        const inferredMime =
          file.type ||
          (/\.mp3$/i.test(lowerName)
            ? 'audio/mpeg'
            : /\.(m4a|aac)$/i.test(lowerName)
              ? 'audio/mp4'
              : /\.(ogg|opus)$/i.test(lowerName)
                ? 'audio/ogg'
                : /\.wav$/i.test(lowerName)
                  ? 'audio/wav'
                  : /\.webm$/i.test(lowerName)
                    ? 'video/webm'
                    : 'video/mp4');
        const record: OfflineMediaRecord = {
          id: `local_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
          title: file.name,
          channel: 'Local Device File',
          mimeType: inferredMime,
          sizeBytes: file.size,
          thumbnailUrl: '',
          createdAt: Date.now(),
          blob: file,
        };
        await saveOfflineMedia(record);
        importedCount++;
      }
      await refreshOfflineLibrary();
      setStatusBanner(`Imported ${importedCount} local file(s) into Offline Library.`);
    } catch (err) {
      await refreshOfflineLibrary();
      setStatusBanner(
        err instanceof Error && err.message
          ? err.message
          : `Imported ${importedCount} of ${files.length} file(s); storage limit reached.`,
      );
    }
  };

  const playMediaRef = useRef(playMedia);
  playMediaRef.current = playMedia;
  // #48 Deep-Link receiver (?v=<id> or #play=<id>) on Web/EXE startup
  useEffect(() => {
    const deepLinkId = readDeepLinkVideoIdFromLocation();
    if (!deepLinkId) return;
    const timer = window.setTimeout(() => {
      playMediaRef.current({
        id: deepLinkId,
        title: `Shared Video (${deepLinkId})`,
        channel: 'Shared Link',
        durationSec: 0,
        durationText: '',
        viewsText: '',
        viewsCount: 0,
        uploadedTimestamp: 0,
        thumbnailUrl: `https://i.ytimg.com/vi/${deepLinkId}/hqdefault.jpg`,
        source: 'YOUTUBE',
      });
    }, 0);
    return () => window.clearTimeout(timer);
  }, []);
  const handleDownloadRef = useRef(handleDownload);
  handleDownloadRef.current = handleDownload;
  const loadZoneFeedRef = useRef(loadZoneFeed);
  loadZoneFeedRef.current = loadZoneFeed;
  const runSearchRef = useRef(runSearch);
  runSearchRef.current = runSearch;
  const togglePriorityRef = useRef(togglePriorityChannel);
  togglePriorityRef.current = togglePriorityChannel;
  const playOfflineRef = useRef(playOfflineRecord);
  playOfflineRef.current = playOfflineRecord;
  const exportOfflineRef = useRef(handleExportSingleOffline);
  exportOfflineRef.current = handleExportSingleOffline;
  const refreshOfflineRef = useRef(refreshOfflineLibrary);
  refreshOfflineRef.current = refreshOfflineLibrary;

  const isSearchActiveRef = useRef(isSearchActive);
  isSearchActiveRef.current = isSearchActive;
  const searchQueryRef = useRef(searchQuery);
  searchQueryRef.current = searchQuery;
  const currentMediaIdRef = useRef<string | null>(currentMedia?.id ?? null);
  currentMediaIdRef.current = currentMedia?.id ?? null;

  const stopPlaybackIfDeleted = useCallback(
    (deletedIdSet: Set<string>) => {
      if (currentMediaIdRef.current && deletedIdSet.has(currentMediaIdRef.current)) {
        setCurrentMedia(null);
        setIsMiniPlayer(false);
      }
      if (bgActiveItemRef.current?.id && deletedIdSet.has(bgActiveItemRef.current.id)) {
        stopBackgroundPlay();
      }
    },
    [stopBackgroundPlay],
  );

  const handlePlayGridItem = useCallback((item: MediaItem, preferredMode?: PlaybackMode) => {
    playMediaRef.current(item, preferredMode);
  }, []);

  // Worker 4: Silent Background Feed Pre-Warmer, 128KB MP4 Head Pre-Bufferer & Forensic Movie Justification
  const prewarmedFeedIdsRef = useRef<Set<string>>(new Set());
  const prebufferedHeadIdsRef = useRef<Set<string>>(new Set());
  const prebufferMp4Head = useCallback(
    async (videoId: string, payload: Record<string, unknown>) => {
      if (!videoId || prebufferedHeadIdsRef.current.has(videoId)) return;
      const netProfile = resolveWebAdaptiveNetworkProfile();
      if (netProfile.preloadBytes <= 0) return;
      const rawCands = (Array.isArray(payload.videoCandidates)
        ? payload.videoCandidates
        : []) as StreamCandidate[];
      const progressiveList = rawCands.filter((c) => c?.url && !isHlsStream(c.url, c.mimeType));
      if (!progressiveList.length) return;
      prebufferedHeadIdsRef.current.add(videoId);
      try {
        // Pre-verify mirror health on the exact active Edge/Origin proxy route used by handleRetryDirectStream
        const probed = await webStreamHealthMonitor.selectHealthyCandidate(
          progressiveList.slice(0, 2),
          apiBase,
          {
            config: cloudflareConfig,
            maxProbes: 2,
            timeoutMs: 2200,
          },
        );
        const targetProxyUrl = probed.selectedProxyUrl;
        if (!targetProxyUrl) return;
        const ctrl = new AbortController();
        const timer = window.setTimeout(() => ctrl.abort(), netProfile.headFetchTimeoutMs || 5000);
        try {
          const res = await fetch(targetProxyUrl, {
            method: 'GET',
            headers: { Range: `bytes=0-${netProfile.preloadBytes - 1}` },
            signal: ctrl.signal,
          });
          if (res.ok) {
            // Drain body so HTTP/Edge caches commit the warmed slice instead of aborting
            await res.arrayBuffer();
          }
        } finally {
          window.clearTimeout(timer);
        }
      } catch {
        // silent background edge warm-up
      }
    },
    [apiBase, cloudflareConfig],
  );

  useEffect(() => {
    if (!filteredFeed.length) return;
    // Decode top 8 video thumbnails immediately in background so cards render cleanly
    prewarmThumbnailsBackground(filteredFeed, 8);

    let cancelled = false;
    const netProfile = resolveWebAdaptiveNetworkProfile();
    // Pre-resolve streams for top visible videos in background scaled by real network speed
    const streamPrewarmTargets = filteredFeed
      .filter(
        (it) =>
          it.source === 'YOUTUBE' &&
          /^[a-zA-Z0-9_-]{11}$/.test(it.id) &&
          !prewarmedFeedIdsRef.current.has(it.id),
      )
      .slice(0, netProfile.feedPrefetchCount);

    if (streamPrewarmTargets.length > 0) {
      for (const it of streamPrewarmTargets) prewarmedFeedIdsRef.current.add(it.id);
      const timer = window.setTimeout(() => {
        void Promise.allSettled(
          streamPrewarmTargets.map(async (it, idx) => {
            const payload = await resolveStreamsFast(it.id, netProfile.streamResolveTimeoutMs, false, 'all');
            if (!cancelled && idx < 2 && netProfile.preloadBytes > 0) {
              await prebufferMp4Head(it.id, payload);
            }
          }),
        );
      }, 350);

      // Silently pre-audit newly discovered movies/natoks in background (72h cache)
      const movieAuditTargets = filteredFeed
        .filter(
          (it) =>
            isLatestMovieOrNatok(it) &&
            !movieVerifications[it.id] &&
            !verifyingMovieIds[it.id],
        )
        .slice(0, 3);
      if (movieAuditTargets.length > 0) {
        void (async () => {
          for (const mv of movieAuditTargets) {
            if (cancelled) break;
            await verifyMovieCardWeb(mv, false);
          }
        })();
      }
      return () => {
        cancelled = true;
        window.clearTimeout(timer);
      };
    }
    return () => {
      cancelled = true;
    };
  }, [filteredFeed, movieVerifications, prebufferMp4Head, resolveStreamsFast, verifyMovieCardWeb, verifyingMovieIds]);

  // Worker 4a: Instant Fallback Pre-Initializer for the active YouTube video
  // Resolves & warms the first 256KB slice silently in the background so embed failures switch in 0ms.
  useEffect(() => {
    if (!currentMedia || currentMedia.source !== 'YOUTUBE' || playbackMode !== 'MP4') return;
    if (!/^[a-zA-Z0-9_-]{11}$/.test(currentMedia.id)) return;
    if (prebufferedHeadIdsRef.current.has(currentMedia.id)) return;
    const netProfile = resolveWebAdaptiveNetworkProfile();
    if (netProfile.saveData) return;
    let cancelled = false;
    const activeId = currentMedia.id;
    const timer = window.setTimeout(() => {
      void (async () => {
        try {
          const payload = await resolveStreamsFast(activeId, netProfile.streamResolveTimeoutMs, false, 'all');
          if (!cancelled && netProfile.preloadBytes > 0) {
            await prebufferMp4Head(activeId, payload);
          }
        } catch {
          // silent background fallback warm-up
        }
      })();
    }, 250);
    return () => {
      cancelled = true;
      window.clearTimeout(timer);
    };
  }, [currentMedia, playbackMode, prebufferMp4Head, resolveStreamsFast]);

  // Worker 4b: Pre-warm & pre-buffer upcoming queue/feed videos scaled by real network speed
  useEffect(() => {
    if (!currentMedia) return;
    const netProfile = resolveWebAdaptiveNetworkProfile();
    if (netProfile.upcomingPrefetchCount <= 0) return;
    const activeIdx = filteredFeed.findIndex((it) => it.id === currentMedia.id);
    const upcomingPool = [
      ...upNextQueue.filter((it) => it.id !== currentMedia.id),
      ...(activeIdx >= 0 ? filteredFeed.slice(activeIdx + 1, activeIdx + 4) : filteredFeed.slice(0, 3)),
    ];
    const targets: MediaItem[] = [];
    const seen = new Set<string>([currentMedia.id]);
    for (const cand of upcomingPool) {
      if (targets.length >= netProfile.upcomingPrefetchCount) break;
      if (
        cand.source === 'YOUTUBE' &&
        /^[a-zA-Z0-9_-]{11}$/.test(cand.id) &&
        !seen.has(cand.id) &&
        !prewarmedFeedIdsRef.current.has(cand.id)
      ) {
        seen.add(cand.id);
        targets.push(cand);
      }
    }
    if (!targets.length) return;
    for (const it of targets) prewarmedFeedIdsRef.current.add(it.id);
    let cancelled = false;
    const timer = window.setTimeout(() => {
      void Promise.allSettled(
        targets.map(async (it, idx) => {
          const payload = await resolveStreamsFast(it.id, netProfile.streamResolveTimeoutMs, false, 'all');
          if (!cancelled && idx === 0 && netProfile.preloadBytes > 0) {
            await prebufferMp4Head(it.id, payload);
          }
        }),
      );
    }, 1200);
    return () => {
      cancelled = true;
      window.clearTimeout(timer);
    };
  }, [currentMedia, filteredFeed, upNextQueue, prebufferMp4Head, resolveStreamsFast]);

  // Worker 5: Wi-Fi Smart Playback Backup Engine
  // While watching a YouTube video on Wi-Fi, silently backs up a local copy in IndexedDB
  // so slow/dropped connections or future replays stay 100% smooth without buffering.
  useEffect(() => {
    if (!currentMedia || currentMedia.source !== 'YOUTUBE') return;
    if (!/^[a-zA-Z0-9_-]{11}$/.test(currentMedia.id)) return;
    const net = detectNetworkProfile();
    if (!net.isWifiOrUnmetered || net.saveData) return;

    let cancelled = false;
    const targetItem = currentMedia;
    const timer = window.setTimeout(() => {
      void (async () => {
        try {
          const data = await resolveStreamsFast(targetItem.id, 10000, false, 'download');
          if (cancelled) return;
          const videoCands = (Array.isArray(data.videoCandidates)
            ? data.videoCandidates
            : []) as StreamCandidate[];
          const progressive = videoCands
            .filter((c) => c?.url && !isHlsStream(c.url, c.mimeType))
            .slice(0, 3)
            .map((c) =>
              c.url.includes('/api/yt?')
                ? c.url
                : buildStreamProxyUrl(c.url, effectiveApiBase, c.uaKey || 'vr'),
            );
          if (!progressive.length || cancelled) return;
          await maybeBackupPlayingVideoOnWifi({
            item: targetItem,
            candidateUrls: progressive,
            onSaved: () => {
              if (!cancelled) void refreshOfflineRef.current();
            },
          });
        } catch {
          // silent background Wi-Fi backup
        }
      })();
    }, 5500);

    return () => {
      cancelled = true;
      window.clearTimeout(timer);
    };
  }, [currentMedia, effectiveApiBase, resolveStreamsFast]);

  const handleDownloadGridItem = useCallback((item: MediaItem, format: 'mp4' | 'mp3') => {
    void handleDownloadRef.current(item, format);
  }, []);

  const handleTogglePriorityChannel = useCallback((channel: string) => {
    togglePriorityRef.current(channel);
  }, []);

  const handleAddToPlaylistGridItem = useCallback((item: MediaItem) => {
    setAddToPlaylistTarget(item);
  }, []);

  const handleAddToQueueGridItem = useCallback((item: MediaItem) => {
    if (batch7PrefsRef.current.duplicateQueueGuard && upNextQueueRef.current.some((x) => x.id === item.id)) {
      setDuplicateQueuePrompt(item);
      return;
    }
    setUpNextQueue((q) => [...q, item]);
    setStatusBanner(`Added "${item.title}" to Up Next queue.`);
  }, []);

  const handlePlayLocalFile = useCallback((file: File) => {
    if (localObjectUrlRef.current) {
      try {
        URL.revokeObjectURL(localObjectUrlRef.current);
      } catch {
        // ignore
      }
    }
    const objUrl = URL.createObjectURL(file);
    localObjectUrlRef.current = objUrl;
    const isAudio = file.type.startsWith('audio/');
    const cleanTitle = file.name.replace(/\.[^.]+$/, '') || 'Local Media';
    const localItem: MediaItem = {
      id: `local_${Date.now()}`,
      title: cleanTitle,
      channel: 'Local Device',
      durationSec: 0,
      durationText: '',
      viewsText: '',
      viewsCount: 0,
      uploadedTimestamp: Date.now(),
      thumbnailUrl: '',
      source: 'OFFLINE_LOCAL',
      streamUrl: objUrl,
      mimeType: file.type || (isAudio ? 'audio/mpeg' : 'video/mp4'),
    };
    playMediaRef.current(localItem, isAudio ? 'MP3' : 'MP4');
  }, []);

  const handleShuffleLikedMix = useCallback((tracks: MediaItem[]) => {
    if (!tracks.length) return;
    const mixed = shuffleMediaList(tracks);
    const [first, ...rest] = mixed;
    setUpNextQueue(rest);
    playMediaRef.current(first);
    setStatusBanner(`Playing shuffled Liked mix (${mixed.length} tracks).`);
  }, []);

  const handleSelectZoneChip = useCallback(
    (zoneId: string) => {
      userSwitchedZoneRef.current = true;
      if (zoneId === 'explore' && !safety.isLocked && safety.countryFilter !== 'ALL') {
        const restored: SafetySettings = { ...safety, countryFilter: 'ALL' };
        setSafety(restored);
        void loadZoneFeedRef.current('explore', restored, { forceFresh: true });
        return;
      }
      void loadZoneFeedRef.current(zoneId);
    },
    [safety],
  );

  const handleSelectDurationFilter = useCallback((val: DurationFilter) => {
    setDurationFilter(val);
  }, []);

  const handleSelectSortOption = useCallback((val: SearchSortOption) => {
    setSearchSort(val);
    if (isSearchActiveRef.current && searchQueryRef.current.trim()) {
      void runSearchRef.current(searchQueryRef.current, val);
    }
  }, []);

  const handlePlayOfflineItem = useCallback((rec: OfflineMediaRecord) => {
    playOfflineRef.current(rec);
  }, []);

  const handleExportOfflineItem = useCallback((rec: OfflineMediaRecord) => {
    void exportOfflineRef.current(rec);
  }, []);

  const handleDeleteOfflineItem = useCallback(
    (id: string) => {
      void (async () => {
        await deleteOfflineMedia(id);
        stopPlaybackIfDeleted(new Set([id]));
        setSelectedOfflineIds((prev) => {
          if (!prev.has(id)) return prev;
          const next = new Set(prev);
          next.delete(id);
          return next;
        });
        await refreshOfflineRef.current();
        setStatusBanner('Removed file from Offline Library.');
      })();
    },
    [stopPlaybackIfDeleted],
  );

  const handleToggleSelectOffline = useCallback((id: string) => {
    setSelectedOfflineIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  }, []);

  const offlineAvailableIdSet = useMemo(() => {
    const ids = new Set<string>();
    for (const rec of offlineRecords) {
      ids.add(rec.id);
      if (rec.id.endsWith('_mp4') || rec.id.endsWith('_mp3')) {
        ids.add(rec.id.slice(0, -4));
      }
    }
    return ids;
  }, [offlineRecords]);

  const filteredOfflineRecords = useMemo(() => {
    let base = offlineRecords;
    if (offlineFilter === 'VIDEO') {
      base = base.filter((r) => !r.mimeType.startsWith('audio/'));
    } else if (offlineFilter === 'AUDIO') {
      base = base.filter((r) => r.mimeType.startsWith('audio/'));
    }
    if (activeOfflineFolder !== 'ALL') {
      base = base.filter((r) => classifyOfflineFolder(r.title, r.channel) === activeOfflineFolder);
    }
    return base;
  }, [offlineRecords, offlineFilter, activeOfflineFolder]);

  const watchedIdSet = useMemo(() => new Set(watchHistory.map((w) => w.id)), [watchHistory]);

  const selectedOfflineSummary = useMemo(() => {
    let count = 0;
    let totalBytes = 0;
    for (const rec of offlineRecords) {
      if (selectedOfflineIds.has(rec.id)) {
        count++;
        totalBytes += rec.sizeBytes || 0;
      }
    }
    return { count, totalBytes };
  }, [offlineRecords, selectedOfflineIds]);

  useEffect(() => {
    setSelectedOfflineIds((prev) => {
      if (!prev.size) return prev;
      const validIds = new Set(offlineRecords.map((r) => r.id));
      let changed = false;
      const next = new Set<string>();
      for (const id of prev) {
        if (validIds.has(id)) next.add(id);
        else changed = true;
      }
      return changed ? next : prev;
    });
  }, [offlineRecords]);

  const handleDeleteSelectedOffline = useCallback(async () => {
    const ids = Array.from(selectedOfflineIds);
    if (!ids.length || isDeletingOfflineBatch) return;
    setIsDeletingOfflineBatch(true);
    try {
      const deletedCount = await deleteOfflineMediaBatch(ids);
      stopPlaybackIfDeleted(new Set(ids));
      setSelectedOfflineIds(new Set());
      setOfflineSelectionMode(false);
      await refreshOfflineRef.current();
      setStatusBanner(
        `Removed ${deletedCount} selected file${deletedCount === 1 ? '' : 's'} from Offline Library.`,
      );
    } catch (err) {
      setStatusBanner(err instanceof Error ? err.message : 'Could not delete selected files.');
    } finally {
      setIsDeletingOfflineBatch(false);
    }
  }, [isDeletingOfflineBatch, selectedOfflineIds, stopPlaybackIfDeleted]);

  const videoGridFeatures = useMemo<VideoGridFeatureFlags>(
    () => ({
      mp4Mode: adminConfig.features.mp4Mode,
      mp3Mode: adminConfig.features.mp3Mode,
      downloads: adminConfig.features.downloads,
      playlists: adminConfig.features.playlists,
      queue: adminConfig.features.queue,
    }),
    [
      adminConfig.features.mp4Mode,
      adminConfig.features.mp3Mode,
      adminConfig.features.downloads,
      adminConfig.features.playlists,
      adminConfig.features.queue,
    ],
  );

  // Auto-float video into a floating mini-player when scrolling away from the active player
  // Must stay above all early returns so React hook count never changes across renders (#310).
  useEffect(() => {
    if (!currentMedia || activeTab !== 'EXPLORE' || isMiniPlayer) {
      setIsScrollFloatingMini(false);
      return;
    }
    const anchor = playerAnchorRef.current;
    if (!anchor) return;
    if (anchor.offsetHeight > 120) {
      setReservedPlayerHeight(anchor.offsetHeight);
    }
    if (typeof IntersectionObserver === 'undefined') return;

    const observer = new IntersectionObserver(
      (entries) => {
        const entry = entries[0];
        if (!entry) return;
        if (!entry.isIntersecting && entry.boundingClientRect.bottom < 80) {
          if (anchor.offsetHeight > 120) {
            setReservedPlayerHeight(anchor.offsetHeight);
          }
          setIsScrollFloatingMini(true);
        } else if (entry.isIntersecting && entry.intersectionRatio >= 0.2) {
          setIsScrollFloatingMini(false);
        }
      },
      {
        threshold: [0, 0.2, 0.5],
        rootMargin: '-64px 0px 0px 0px',
      },
    );
    observer.observe(anchor);
    return () => observer.disconnect();
  }, [currentMedia?.id, activeTab, isMiniPlayer, playbackMode]);

  if (tamperBreach?.tampered) {
    return (
      <div className="tamper-lockout-screen" role="alert">
        <div style={{ maxWidth: 420, display: 'flex', flexDirection: 'column', gap: 10 }}>
          <strong style={{ color: '#ff2e55', fontSize: 18 }}>Security Integrity Violation</strong>
          <div style={{ fontSize: 13, color: '#a1a1b5', lineHeight: 1.5 }}>
            App execution suspended and local state cleared due to detected tampering or patching hooks ({tamperBreach.signature}).
          </div>
        </div>
      </div>
    );
  }

  const activeLogoSrc = resolveActiveLogoSrc(adminConfig);

  if (
    activationState.status !== 'allowed' &&
    !(showHiddenController && adminSession?.emailVerified)
  ) {
    return (
      <ActivationGateModal
        state={activationState}
        adminConfig={adminConfig}
        apiBase={apiBase}
        onAccessGranted={(next) => {
          setWebBanStatus(null);
          setActivationState(next);
          setStatusBanner(
            next.reason === 'ADMIN_VERIFIED'
              ? 'Master Admin verified.'
              : `Activated with ${next.code}.`,
          );
        }}
        onStateUpdate={(next) => {
          setActivationState(next);
          if (next.status === 'blocked') {
            setWebBanStatus(next.ban);
          }
        }}
        onRetryCheck={() => {
          setActivationState({ status: 'checking' });
          setActivationCheckTick((v) => v + 1);
        }}
        onAdminSignedIn={(session) => {
          setWebBanStatus(null);
          setAdminSession(session);
          if (!session?.emailVerified) setControllerUnlocked(false);
          if (session?.emailVerified) {
            setActivationState({
              status: 'allowed',
              reason: 'ADMIN_VERIFIED',
              code: '',
              expiresAtMs: 0,
            });
          }
          setShowHiddenController(true);
          setControllerTab('access');
          setControllerStatus(`Verified Firebase Master Admin Google Sign-In (${session.email}).`);
        }}
      />
    );
  }

  if (webBanStatus?.isBanned && !showHiddenController) {
    return (
      <div className="tamper-lockout-screen" role="alert">
        <div style={{ maxWidth: 420, display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 10 }}>
          {activeLogoSrc && (
            <img
              src={activeLogoSrc}
              alt={`${adminConfig.appDisplayName} logo`}
              className="brand-logo-img"
              onClick={handleBrandLogoSecretTap}
              style={{ width: 64, height: 64, borderRadius: 16, cursor: 'pointer' }}
            />
          )}
          <strong style={{ color: '#f87171', fontSize: 19 }}>
            Access Restricted ({webBanStatus.banType} Banned)
          </strong>
          <div style={{ fontSize: 13, color: '#a1a1b5', lineHeight: 1.55 }}>
            {webBanStatus.reason ||
              'Access from this IP address or device has been restricted by the administrator.'}
          </div>
          <div style={{ fontSize: 11, color: '#71717a' }}>
            IP: {webBanStatus.ipAddress} • Device: {webBanStatus.deviceId.slice(0, 18)}
          </div>
          <span
            style={{ fontSize: 11, opacity: 0.35, cursor: 'default', marginTop: 12, userSelect: 'none' }}
            onClick={() => {
              const next = maintTapCount + 1;
              if (next >= 5) {
                setMaintTapCount(0);
                setShowHiddenController(true);
              } else {
                setMaintTapCount(next);
              }
            }}
          >
            {adminConfig.promoTeamName}
          </span>
        </div>
      </div>
    );
  }

  const minSupportedVer = adminConfig.minSupportedVersion?.trim() || '';
  const isVersionBlocked = Boolean(
    minSupportedVer && compareSemver(CURRENT_APP_VERSION, minSupportedVer) < 0,
  );

  if (isVersionBlocked && !showHiddenController) {
    return (
      <div className="tamper-lockout-screen" role="alert">
        <div style={{ maxWidth: 420, display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 10 }}>
          {activeLogoSrc && (
            <img
              src={activeLogoSrc}
              alt={`${adminConfig.appDisplayName} logo`}
              className="brand-logo-img"
              onClick={handleBrandLogoSecretTap}
              style={{ width: 64, height: 64, borderRadius: 16, cursor: 'pointer' }}
            />
          )}
          <strong style={{ color: 'var(--primary)', fontSize: 19 }}>Update Required</strong>
          <div style={{ fontSize: 13, color: '#a1a1b5', lineHeight: 1.55 }}>
            Your installed version (v{CURRENT_APP_VERSION}) is older than the minimum required version (v{minSupportedVer}). Please refresh or contact {adminConfig.promoTeamName} to continue.
          </div>
          <span
            style={{ fontSize: 11, opacity: 0.35, cursor: 'default', marginTop: 12, userSelect: 'none' }}
            onClick={() => {
              const next = maintTapCount + 1;
              if (next >= 5) {
                setMaintTapCount(0);
                setShowHiddenController(true);
              } else {
                setMaintTapCount(next);
              }
            }}
          >
            {adminConfig.promoTeamName}
          </span>
        </div>
      </div>
    );
  }

  if (adminConfig.maintenanceMode && !showHiddenController) {
    return (
      <div className="tamper-lockout-screen" role="alert">
        <div style={{ maxWidth: 420, display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 10 }}>
          {activeLogoSrc && (
            <img
              src={activeLogoSrc}
              alt={`${adminConfig.appDisplayName} logo`}
              className="brand-logo-img"
              onClick={handleBrandLogoSecretTap}
              style={{ width: 64, height: 64, borderRadius: 16, cursor: 'pointer' }}
            />
          )}
          <strong style={{ color: 'var(--primary)', fontSize: 19 }}>{adminConfig.appDisplayName}</strong>
          <div style={{ fontSize: 13, color: '#a1a1b5', lineHeight: 1.55 }}>
            {adminConfig.maintenanceMessage ||
              `App is currently under maintenance by ${adminConfig.promoTeamName}. Please check back shortly.`}
          </div>
          <span
            style={{ fontSize: 11, opacity: 0.35, cursor: 'default', marginTop: 12, userSelect: 'none' }}
            onClick={() => {
              const next = maintTapCount + 1;
              if (next >= 5) {
                setMaintTapCount(0);
                setShowHiddenController(true);
              } else {
                setMaintTapCount(next);
              }
            }}
          >
            {adminConfig.promoTeamName}
          </span>
        </div>
      </div>
    );
  }

  const brandAccentColor =
    adminConfig.accentColorHex && /^#[0-9A-Fa-f]{6}$/.test(adminConfig.accentColorHex)
      ? adminConfig.accentColorHex
      : adminConfig.activeLogoId === 'cyber_cyan'
        ? '#22d3ee'
        : adminConfig.activeLogoId === 'stealth_gold'
          ? '#f59e0b'
          : adminConfig.activeLogoId === 'matrix_green'
            ? '#22c55e'
            : 'var(--primary)';

  const effectiveIsMiniPlayer = isMiniPlayer || isScrollFloatingMini || activeTab !== 'EXPLORE';

  const showTopBackBtn =
    !drawerOpen &&
    (isSearchActive ||
      activeTab !== 'EXPLORE' ||
      activeZoneId !== 'explore' ||
      Boolean(currentMedia && !effectiveIsMiniPlayer));

  const handleTopBack = () => {
    if (currentMedia && !effectiveIsMiniPlayer) {
      setIsScrollFloatingMini(false);
      setIsMiniPlayer(true);
      window.venomElectron?.toggleMiniAlwaysOnTop(true);
    } else if (isSearchActive) {
      setSearchQuery('');
      setSearchCorrectedQuery('');
      setSearchOriginalQuery('');
      setSearchSuggestions([]);
      setIsSearchActive(false);
      setDurationFilter('ALL');
      setSearchSort('MOST_RELEVANT');
      handleSelectZoneChip('explore');
    } else if (activeTab !== 'EXPLORE') {
      setActiveTab('EXPLORE');
    } else if (activeZoneId !== 'explore') {
      handleSelectZoneChip('explore');
    }
  };

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="topbar-row">
          {showTopBackBtn ? (
            <button
              type="button"
              className="icon-btn"
              onClick={handleTopBack}
              aria-label="Back to Normal YouTube Home"
              title="Back to Normal YouTube Home"
            >
              <ArrowLeft size={18} />
            </button>
          ) : (
            <button
              type="button"
              className="icon-btn slide-menu-dots-btn"
              style={{ position: 'relative' }}
              onClick={() => setDrawerOpen(true)}
              aria-label="Open Control Panel"
              title="All Controls, Filters & Tabs"
            >
              <MoreVertical size={18} />
              {activeFilterCount > 0 && <span className="menu-update-dot" aria-hidden="true" />}
            </button>
          )}
          {safety.showTopBarLogo !== false && activeLogoSrc && (
            <img
              src={activeLogoSrc}
              alt={`${adminConfig.appDisplayName} logo`}
              className="brand-logo-img"
              onClick={handleBrandLogoSecretTap}
              style={{ cursor: 'pointer' }}
            />
          )}
          {safety.showTopBarLogo !== false && (
            <span className="brand-pill" style={{ color: brandAccentColor }}>
              {adminConfig.appDisplayName}
            </span>
          )}
          {adminConfig.features.search ? (
            <>
              <div className="search-box-wrap" ref={searchBoxWrapRef}>
                <div className="search-box">
                  <input
                    placeholder={t(language, 'searchPlaceholder')}
                    value={searchQuery}
                    onFocus={() => setSearchBoxFocused(true)}
                    onChange={(e) => {
                      setSearchQuery(e.target.value);
                      setSearchBoxFocused(true);
                    }}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') {
                        setSearchBoxFocused(false);
                        void runSearch();
                      } else if (e.key === 'Escape') {
                        setSearchBoxFocused(false);
                      }
                    }}
                  />
                  {searchQuery && (
                    <button
                      type="button"
                      className="search-clear-btn"
                      aria-label="Clear search"
                      onClick={() => {
                        setSearchQuery('');
                        setSearchCorrectedQuery('');
                        setSearchOriginalQuery('');
                        setSearchSuggestions([]);
                        setIsSearchActive(false);
                        setDurationFilter('ALL');
                        setSearchSort('MOST_RELEVANT');
                        loadZoneFeed(activeZoneId);
                      }}
                    >
                      <X size={15} />
                    </button>
                  )}
                  <button
                    type="button"
                    className={`search-inline-btn mic-btn ${isVoiceListening ? 'listening' : ''}`}
                    onClick={startVoiceSearch}
                    aria-label={isVoiceListening ? 'Stop voice search' : 'Voice search'}
                    title={isVoiceListening ? 'Listening… tap to stop' : 'Voice Search (Auto Spell Fix)'}
                  >
                    {isVoiceListening ? <MicOff size={16} /> : <Mic size={16} />}
                  </button>
                  <button
                    type="button"
                    className="search-inline-btn submit-btn"
                    onClick={() => {
                      setSearchBoxFocused(false);
                      void runSearch();
                    }}
                    aria-label="Search videos"
                    title="Search"
                  >
                    <Search size={16} />
                  </button>
                </div>

                {searchBoxFocused && liveSuggestions.length > 0 && (
                  <div
                    className="search-suggest-box"
                    role="listbox"
                    aria-label="Country-locked search suggestions"
                  >
                    <div className="suggest-header">
                      <span className="suggest-region-label">
                        {(safety.countryFilter || 'ALL') === 'IN'
                          ? '🇮🇳 India Suggestions'
                          : (safety.countryFilter || 'ALL') === 'BD'
                            ? '🇧🇩 Bangladesh Suggestions'
                            : '🌍 Global Suggestions'}
                      </span>
                      <div className="suggest-region-pills">
                        {(
                          [
                            ['BD', '🇧🇩 BD'],
                            ['IN', '🇮🇳 IN'],
                            ['ALL', '🌍 All'],
                          ] as [CountryFilter, string][]
                        ).map(([code, label]) => (
                          <button
                            key={code}
                            type="button"
                            className={`suggest-pill ${(safety.countryFilter || 'ALL') === code ? 'active' : ''}`}
                            onMouseDown={(e) => e.preventDefault()}
                            onClick={() => {
                              handleUpdateSafety((s) => ({ ...s, countryFilter: code }));
                              setLiveSuggestions(getCountryTrendingSuggestions(code, safety));
                            }}
                          >
                            {label}
                          </button>
                        ))}
                      </div>
                    </div>
                    <div className="suggest-list">
                      {liveSuggestions.map((sug) => (
                        <div key={sug} className="suggest-row">
                          <button
                            type="button"
                            className="suggest-main"
                            onMouseDown={(e) => e.preventDefault()}
                            onClick={() => {
                              setSearchQuery(sug);
                              setSearchBoxFocused(false);
                              void runSearch(sug);
                            }}
                          >
                            <Search size={13} style={{ color: 'var(--muted)', flexShrink: 0 }} />
                            <span>{sug}</span>
                          </button>
                          <button
                            type="button"
                            className="suggest-fill-btn"
                            title="Fill into search bar"
                            aria-label={`Fill ${sug}`}
                            onMouseDown={(e) => e.preventDefault()}
                            onClick={() => setSearchQuery(sug)}
                          >
                            ↖
                          </button>
                        </div>
                      ))}
                    </div>
                  </div>
                )}
              </div>
              <button
                className="icon-btn primary desktop-search-btn"
                onClick={() => {
                  setSearchBoxFocused(false);
                  void runSearch();
                }}
                aria-label="Search"
              >
                <Search size={16} />
              </button>
            </>
          ) : (
            <div style={{ flex: 1 }} />
          )}
          {activeTab === 'EXPLORE' && adminConfig.features.zones && (
            <button
              type="button"
              className="icon-btn topbar-refresh-btn"
              disabled={isLoadingFeed}
              title="Refresh feed"
              aria-label="Refresh feed"
              onClick={() => {
                if (isSearchActive && submittedSearchQuery) {
                  void runSearch(submittedSearchQuery);
                } else {
                  void loadZoneFeed(activeZoneId, undefined, { forceFresh: true });
                }
              }}
            >
              <RefreshCw size={16} />
            </button>
          )}
          {adminConfig.features.aiAssistant && (
            <button
              type="button"
              className="icon-btn topbar-ai-btn"
              onClick={() => {
                setFullScreenAiOpen(true);
              }}
              title="TRICK A4IF Smart Studio"
              aria-label="Open TRICK A4IF Smart Studio"
            >
              <Zap size={17} />
            </button>
          )}
        </div>
      </header>

      <main className="main-container">
        {isSearchActive && searchCorrectedQuery && (
          <div
            className="status-banner"
            style={{
              justifyContent: 'space-between',
              flexWrap: 'wrap',
              gap: 8,
              marginBottom: 10,
            }}
            role="status"
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap', fontSize: 13 }}>
              <span>
                Showing results for{' '}
                <strong style={{ color: brandAccentColor }}>{searchCorrectedQuery}</strong>
              </span>
              {searchOriginalQuery &&
                searchOriginalQuery.toLowerCase() !== searchCorrectedQuery.toLowerCase() && (
                  <button
                    type="button"
                    className="mini-btn"
                    onClick={() => {
                      setSearchQuery(searchOriginalQuery);
                      void runSearch(searchOriginalQuery, undefined, { exact: true });
                    }}
                  >
                    Search instead for &ldquo;{searchOriginalQuery}&rdquo;
                  </button>
                )}
              {searchSuggestions.slice(0, 3).map((sug) =>
                sug.toLowerCase() !== searchCorrectedQuery.toLowerCase() ? (
                  <button
                    key={sug}
                    type="button"
                    className="mini-btn"
                    onClick={() => {
                      setSearchQuery(sug);
                      void runSearch(sug);
                    }}
                  >
                    {sug}
                  </button>
                ) : null,
              )}
            </div>
          </div>
        )}
        {activeTab !== 'OFFLINE' && (
          <ActiveDownloadMiniBar
            tasks={downloadQueue}
            language={language}
            onOpenQueue={() => setActiveTab('OFFLINE')}
            onPause={pauseDownload}
            onResume={resumeDownload}
            onCancel={cancelDownload}
          />
        )}
        {statusBanner && (
          <div className="status-banner" role="status" aria-live="polite">
            <div className="status-banner-content">
              <div className="status-banner-top" style={{ flexWrap: 'wrap', gap: 6 }}>
                <span className="status-banner-text">{statusBanner}</span>
                {/* Mirror failover runs silently in background — hidden from normal users */}
                {downloadProgress && (
                  <span className="status-progress-badge">
                    {downloadProgress.percent !== null ? `${downloadProgress.percent}%` : '…'}
                  </span>
                )}
              </div>
              {downloadProgress && (
                <>
                  <div
                    className="status-progress-track"
                    role="progressbar"
                    aria-label={downloadProgress.label}
                    aria-valuemin={0}
                    aria-valuemax={100}
                    aria-valuenow={downloadProgress.percent ?? undefined}
                  >
                    <div
                      className={`status-progress-fill${
                        downloadProgress.indeterminate ? ' indeterminate' : ''
                      }`}
                      style={
                        downloadProgress.percent !== null
                          ? { width: `${Math.min(100, Math.max(0, downloadProgress.percent))}%` }
                          : undefined
                      }
                    />
                  </div>
                  <div className="status-progress-meta">
                    <span>
                      {downloadProgress.receivedBytes > 0
                        ? downloadProgress.totalBytes > 0
                          ? `${formatBytes(downloadProgress.receivedBytes)} / ${formatBytes(
                              downloadProgress.totalBytes,
                            )}`
                          : `${formatBytes(downloadProgress.receivedBytes)} downloaded`
                        : downloadProgress.label}
                    </span>
                    <span>
                      {downloadProgress.totalChunks > 1
                        ? `Chunk ${downloadProgress.chunkIndex}/${downloadProgress.totalChunks}`
                        : ''}
                      {downloadProgress.speedBytesPerSec > 0
                        ? `${downloadProgress.totalChunks > 1 ? ' • ' : ''}${formatBytes(
                            downloadProgress.speedBytesPerSec,
                          )}/s`
                        : ''}
                    </span>
                  </div>
                </>
              )}
            </div>
            <div style={{ display: 'flex', gap: 8, flexShrink: 0 }}>
              {retryDownloadRequest && (
                <button
                  className="mini-btn play"
                  onClick={() => {
                    const req = retryDownloadRequest;
                    setRetryDownloadRequest(null);
                    void handleDownload(req.item, req.format);
                  }}
                >
                  <RefreshCw size={12} /> Retry
                </button>
              )}
              {lastDownloadedItem && (
                <button
                  className="mini-btn play"
                  onClick={() => {
                    playMedia(lastDownloadedItem);
                    setStatusBanner(null);
                    setDownloadProgress(null);
                    setLastDownloadedItem(null);
                  }}
                >
                  <Play size={12} /> Play Now
                </button>
              )}
              <button
                className="mini-btn"
                onClick={() => {
                  setStatusBanner(null);
                  setDownloadProgress(null);
                  setLastDownloadedItem(null);
                  setRetryDownloadRequest(null);
                }}
              >
                Dismiss
              </button>
            </div>
          </div>
        )}

        {isAnnouncementActiveAt(
          adminConfig.showCustomAnnouncement,
          batch10Prefs.announcementStartAtMs,
          batch10Prefs.announcementEndAtMs,
        ) &&
          !announcementDismissed &&
          (adminConfig.customAnnouncementTitle || adminConfig.customAnnouncementBody) && (
            <div className="admin-announcement-banner">
              <div style={{ display: 'flex', flexDirection: 'column', gap: 4, minWidth: 0 }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 6, flexWrap: 'wrap' }}>
                  <Megaphone size={14} color="var(--secondary)" />
                  <strong style={{ fontSize: 13 }}>
                    {adminConfig.customAnnouncementTitle || 'New Feature Announcement'}
                  </strong>
                </div>
                {adminConfig.customAnnouncementBody && (
                  <div style={{ fontSize: 12, color: 'var(--muted)', lineHeight: 1.45 }}>
                    {adminConfig.customAnnouncementBody}
                  </div>
                )}
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 6, flexShrink: 0 }}>
                {adminConfig.customAnnouncementUrl && (
                  <button
                    className="mini-btn play"
                    onClick={() => {
                      try {
                        const parsed = new URL(adminConfig.customAnnouncementUrl);
                        if (parsed.protocol === 'https:' && !parsed.username && !parsed.password) {
                          window.open(parsed.toString(), '_blank', 'noopener,noreferrer');
                        }
                      } catch {
                        // ignore invalid announcement URL
                      }
                    }}
                  >
                    <ExternalLink size={12} /> Open
                  </button>
                )}
                <button
                  className="mini-btn"
                  aria-label="Dismiss announcement"
                  onClick={() => setAnnouncementDismissed(true)}
                >
                  <X size={12} />
                </button>
              </div>
            </div>
          )}

        {currentMedia && (
          <div
            ref={playerAnchorRef}
            className={!effectiveIsMiniPlayer ? 'watch-two-col' : undefined}
            style={{
              width: '100%',
              flexShrink: 0,
              minHeight:
                isScrollFloatingMini && !isMiniPlayer && activeTab === 'EXPLORE' && reservedPlayerHeight > 0
                  ? `${reservedPlayerHeight}px`
                  : undefined,
            }}
          >
            <div className="watch-primary-col">
            <PlayerHost
              media={currentMedia}
              playbackMode={playbackMode}
              bgPlayback={bgPlayback}
              features={adminConfig.features}
              safety={safety}
              language={language}
              apiBase={apiBase}
              customAiTrainingNotes={adminConfig.customAiTrainingNotes}
              sponsorSegments={sponsorSegments}
              autoDub={autoDub}
              mirrorProbeStatus={mirrorProbeStatus}
              movieVerification={movieVerifications[currentMedia.id]}
              onMovieVerificationReady={(res) =>
                setMovieVerifications((prev) => ({ ...prev, [res.videoId]: res }))
              }
              isReportedFake={Boolean(reportedFakeVideoIds[currentMedia.id])}
              onReportFake={setReportFakeTarget}
              onSwitchPlaybackMode={switchPlaybackMode}
              onToggleMp3PlayPause={toggleBackgroundPlayPause}
              onSeekMp3={seekMp3}
              onSelectDubLang={(lang) => generateAutoDub(currentMedia, lang)}
              onSelectDubVoiceGender={(gender) => {
                setAutoDub((prev) => ({
                  ...prev,
                  voiceGender: gender,
                  cues: prev.cues.map((c, idx) => ({
                    ...c,
                    speakerGender: detectCueSpeakerGender(
                      c.dubbedText || c.originalText || '',
                      idx,
                      gender,
                    ),
                  })),
                }));
                handleUpdateSafety((s) => ({ ...s, dubVoiceGender: gender }));
              }}
              onSelectDubVoiceSpeed={(speed) => {
                const safeSpeed = Math.max(0.5, Math.min(2.0, Math.round(speed * 20) / 20));
                setAutoDub((prev) => ({ ...prev, voiceSpeed: safeSpeed }));
                handleUpdateSafety((s) => ({ ...s, dubVoiceSpeed: safeSpeed }));
              }}
              onToggleDubMuteOriginal={(mute) =>
                setAutoDub((prev) => ({ ...prev, muteOriginal: mute }))
              }
              onToggleDubSubtitles={(show) =>
                setAutoDub((prev) => ({ ...prev, showSubtitles: show }))
              }
              onToggleDubVoice={(enabled) =>
                setAutoDub((prev) => ({ ...prev, voiceEnabled: enabled }))
              }
              onToggleBilingualCaptions={() =>
                setSafety((s) => ({ ...s, bilingualCaptions: !s.bilingualCaptions }))
              }
              onStartBackgroundPlay={startBackgroundPlay}
              onCycleFaceBlur={cycleFaceBlur}
              onToggleWomenFaceBlur={toggleWomenFaceBlur}
              onToggleMenFaceBlur={toggleMenFaceBlur}
              onToggleNoiseFilter={() =>
                setSafety((s) => ({ ...s, noiseFilter: !s.noiseFilter }))
              }
              onUpdateAbLoop={(a, b) => setSafety((s) => ({ ...s, abLoopA: a, abLoopB: b }))}
              onCycleSpeed={() => {
                const steps = [0.75, 1, 1.25, 1.5, 2];
                const next = steps.find((v) => v > safety.playbackSpeed + 0.01) || steps[0];
                setSafety((s) => ({ ...s, playbackSpeed: next }));
                if (bgAudioRef.current) {
                  bgAudioRef.current.playbackRate = next;
                }
                try {
                  ytBgPlayerRef.current?.setPlaybackRate?.(next);
                } catch {
                  // ignore
                }
              }}
              onPrevious={() => {
                setShieldBlockReason(null);
                handlePreviousBg();
              }}
              onNext={() => {
                setShieldBlockReason(null);
                handleNext();
              }}
              onUpdateVideoQuality={(mode, autoRecover, locked) =>
                handleUpdateSafety((s) => ({
                  ...s,
                  videoQualityMode: mode,
                  autoRecoverResolution: autoRecover,
                  isResolutionLocked: locked,
                }))
              }
              shieldBlockReason={shieldBlockReason}
              onShieldVerdictBlocked={(category, reasonBn) => {
                if (currentMedia?.id && shieldAllowedOnceIdsRef.current.has(currentMedia.id)) return;
                setShieldBlockReason({ category, reasonBn });
              }}
              onShieldAllowOnce={() => {
                if (currentMedia?.id) shieldAllowedOnceIdsRef.current.add(currentMedia.id);
                setShieldBlockReason(null);
              }}
              onVideoEnded={handleVideoEnded}
              onRetryDirectStream={handleRetryDirectStream}
              onDownload={handleDownload}
              isMinimized={effectiveIsMiniPlayer}
              onMinimize={() => {
                setIsScrollFloatingMini(false);
                setIsMiniPlayer(true);
                window.venomElectron?.toggleMiniAlwaysOnTop(true);
              }}
              onExpand={() => {
                setIsMiniPlayer(false);
                setIsScrollFloatingMini(false);
                setActiveTab('EXPLORE');
                window.venomElectron?.toggleMiniAlwaysOnTop(false);
                window.requestAnimationFrame(() => {
                  if (playerAnchorRef.current) {
                    playerAnchorRef.current.scrollIntoView({ behavior: 'smooth', block: 'start' });
                  } else {
                    window.scrollTo({ top: 0, behavior: 'smooth' });
                  }
                });
              }}
              onClose={() => {
                if (playbackMode === 'MP3') {
                  stopBackgroundPlay();
                }
                setCurrentMedia(null);
                setIsMiniPlayer(false);
                setIsScrollFloatingMini(false);
                setReservedPlayerHeight(0);
                window.venomElectron?.toggleMiniAlwaysOnTop(false);
              }}
              isChannelSubscribed={(safety.subscribedChannels || []).some(
                (c) => c.toLowerCase() === (currentMedia.channel || '').toLowerCase(),
              )}
              onToggleSubscribeChannel={toggleSubscribeChannel}
              sleepTimerRemainingSec={sleepTimerRemainingSec}
              sleepTimerEndOfVideo={sleepTimerEndOfVideo}
              sleepPauseNonce={sleepPauseNonce}
              onSetSleepTimerMinutes={setSleepTimerMinutes}
              onSetSleepTimerEndOfVideo={setSleepTimerEndOfVideoMode}
              onExtendSleepTimer={extendSleepTimerMinutes}
              onPlayLocalFile={handlePlayLocalFile}
              onShuffleLikedMix={handleShuffleLikedMix}
              batch7PrefsOverride={batch7Prefs}
              onBatch7PrefsChanged={setBatch7Prefs}
            />
            </div>
            {duplicateQueuePrompt && (
              <div
                role="dialog"
                aria-label="Duplicate queue item"
                style={{
                  position: 'fixed',
                  inset: 0,
                  background: 'rgba(0,0,0,0.6)',
                  zIndex: 120,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  padding: 16,
                }}
              >
                <div
                  style={{
                    background: '#121624',
                    border: '1px solid #2b324a',
                    borderRadius: 14,
                    padding: 16,
                    maxWidth: 340,
                    width: '100%',
                    display: 'flex',
                    flexDirection: 'column',
                    gap: 10,
                    color: '#f1f5f9',
                  }}
                >
                  <strong style={{ fontSize: 14 }}>Already in Up Next Queue</strong>
                  <span style={{ fontSize: 12, color: '#cbd5e1' }}>
                    &ldquo;{duplicateQueuePrompt.title}&rdquo; is already queued. Add it again or skip?
                  </span>
                  <div style={{ display: 'flex', gap: 8, justifyContent: 'flex-end' }}>
                    <button
                      type="button"
                      className="icon-btn"
                      onClick={() => setDuplicateQueuePrompt(null)}
                    >
                      Skip
                    </button>
                    <button
                      type="button"
                      className="icon-btn primary"
                      onClick={() => {
                        const target = duplicateQueuePrompt;
                        setDuplicateQueuePrompt(null);
                        setUpNextQueue((q) => [...q, target]);
                      }}
                    >
                      Add Anyway
                    </button>
                  </div>
                </div>
              </div>
            )}
            {!effectiveIsMiniPlayer && (
              <aside className="watch-up-next-rail" aria-label="Up Next and Related videos">
                <div className="watch-rail-header">
                  <strong>Up Next ({upNextQueue.length})</strong>
                  {upNextQueue.length > 0 && (
                    <button
                      type="button"
                      className="chip"
                      onClick={() => setUpNextQueue([])}
                    >
                      Clear
                    </button>
                  )}
                </div>
                {upNextQueue.length > 0 && (
                  <div className="watch-rail-list">
                    {upNextQueue.map((item, idx) => (
                      <div
                        key={`rail-q-${item.id}-${idx}`}
                        className="watch-rail-item"
                        onClick={() => {
                          setUpNextQueue((prev) => prev.filter((_, i) => i !== idx));
                          playMedia(item);
                        }}
                      >
                        <img src={item.thumbnailUrl} alt={item.title} className="watch-rail-thumb" loading="lazy" />
                        <div className="watch-rail-meta">
                          <div className="watch-rail-title">{item.title}</div>
                          <div className="watch-rail-sub">{item.channel}</div>
                        </div>
                        <button
                          type="button"
                          className="icon-btn"
                          aria-label={`Remove ${item.title} from queue`}
                          onClick={(ev) => {
                            ev.stopPropagation();
                            setUpNextQueue((prev) => prev.filter((_, i) => i !== idx));
                          }}
                        >
                          <Trash2 size={14} />
                        </button>
                      </div>
                    ))}
                  </div>
                )}
                <div className="watch-rail-header" style={{ marginTop: upNextQueue.length > 0 ? 12 : 4 }}>
                  <strong>Related Videos</strong>
                </div>
                <div className="watch-rail-list">
                  {filteredFeed
                    .filter((it) => it.id !== currentMedia.id && !upNextQueue.some((q) => q.id === it.id))
                    .slice(0, 10)
                    .map((item) => (
                      <div
                        key={`rail-rel-${item.id}`}
                        className="watch-rail-item"
                        onClick={() => playMedia(item)}
                      >
                        <img src={item.thumbnailUrl} alt={item.title} className="watch-rail-thumb" loading="lazy" />
                        <div className="watch-rail-meta">
                          <div className="watch-rail-title">{item.title}</div>
                          <div className="watch-rail-sub">{item.channel}</div>
                        </div>
                      </div>
                    ))}
                </div>
              </aside>
            )}
          </div>
        )}

        {activeTab === 'EXPLORE' && (
          <>
            {(safety.subscribedChannels || []).length > 0 && (
              <div
                data-testid="subscribed-channels-strip"
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 6,
                  overflowX: 'auto',
                  padding: '2px 0 4px',
                }}
              >
                {(safety.subscribedChannels || []).map((ch) => (
                  <button
                    key={ch}
                    type="button"
                    className="mini-btn"
                    onClick={() => {
                      setSearchQuery(ch);
                      void runSearch(ch);
                    }}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: 5,
                      borderRadius: 999,
                      whiteSpace: 'nowrap',
                      flexShrink: 0,
                    }}
                  >
                    <BellRing size={12} /> {ch}
                  </button>
                ))}
              </div>
            )}

            {isLoadingFeed ? (
              <div role="status" aria-live="polite" aria-label="Fetching fresh streams">
                <div className="feed-skeleton-status">
                  <span className="feed-skeleton-dot" aria-hidden="true" />
                  <span>Fetching fresh streams &amp; pre-warming playback…</span>
                </div>
                {!isSearchActive && activeZoneId === 'shorts' ? (
                  <div className="yt-shorts-grid">
                    {Array.from({ length: 8 }).map((_, idx) => (
                      <div key={`short-skel-${idx}`} className="short-skeleton-card skeleton-shimmer">
                        <div className="video-skeleton-line w-92 skeleton-shimmer" />
                        <div className="video-skeleton-line w-46 skeleton-shimmer" />
                      </div>
                    ))}
                  </div>
                ) : (
                  <div className="video-grid">
                    {Array.from({ length: 8 }).map((_, idx) => (
                      <div key={`vid-skel-${idx}`} className="video-skeleton-card">
                        <div className="video-skeleton-thumb skeleton-shimmer">
                          <div className="video-skeleton-duration" />
                        </div>
                        <div className="video-skeleton-meta">
                          <div className="video-skeleton-avatar skeleton-shimmer" />
                          <div className="video-skeleton-lines">
                            <div className="video-skeleton-line w-92 skeleton-shimmer" />
                            <div className="video-skeleton-line w-68 skeleton-shimmer" />
                            <div className="video-skeleton-line w-46 skeleton-shimmer" />
                          </div>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            ) : feedError || !filteredFeed.length ? (
              <div className="empty-state-card">
                <div style={{ fontWeight: 700, fontSize: 15 }}>
                  {feedError || 'No videos matched the active zone or filter.'}
                </div>
                <div className="card-meta">
                  {isSearchActive
                    ? 'Retry your search or switch back to the active zone feed.'
                    : 'Tap below to refresh trending or try another search term.'}
                </div>
                <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', justifyContent: 'center' }}>
                  {isSearchActive && (
                    <button className="icon-btn primary" onClick={() => void runSearch()}>
                      <RefreshCw size={15} /> Retry Search
                    </button>
                  )}
                  <button
                    className={isSearchActive ? 'icon-btn' : 'icon-btn primary'}
                    onClick={() => void loadZoneFeed(activeZoneId, undefined, { forceFresh: true })}
                  >
                    <RefreshCw size={15} /> {isSearchActive ? 'Browse Zone' : 'Reload Fresh Feed'}
                  </button>
                </div>
              </div>
            ) : (
              <>
                {isSearchActive && unlistedDirectItem && (
                  <div
                    data-testid="unlisted-video-direct-card"
                    style={{
                      margin: '0 0 14px',
                      padding: '12px 14px',
                      borderRadius: 14,
                      background: 'rgba(15, 23, 42, 0.85)',
                      border: '1px solid rgba(56, 189, 248, 0.45)',
                      display: 'flex',
                      flexDirection: 'column',
                      gap: 10,
                    }}
                  >
                    <div style={{ display: 'flex', gap: 12, alignItems: 'center' }}>
                      <img
                        src={
                          unlistedDirectItem.thumbnailUrl ||
                          `https://i.ytimg.com/vi/${unlistedDirectItem.id}/hqdefault.jpg`
                        }
                        alt={unlistedDirectItem.title}
                        style={{
                          width: 108,
                          height: 62,
                          objectFit: 'cover',
                          borderRadius: 8,
                          flexShrink: 0,
                          background: '#000',
                        }}
                      />
                      <div style={{ flex: 1, minWidth: 0 }}>
                        <div
                          style={{
                            fontSize: 10.5,
                            fontWeight: 700,
                            letterSpacing: '0.06em',
                            color: '#38bdf8',
                            marginBottom: 2,
                          }}
                        >
                          UNLISTED / DIRECT VIDEO
                        </div>
                        <div
                          style={{
                            fontSize: 14,
                            fontWeight: 700,
                            color: '#f8fafc',
                            overflow: 'hidden',
                            textOverflow: 'ellipsis',
                            whiteSpace: 'nowrap',
                          }}
                        >
                          {unlistedDirectItem.title}
                        </div>
                        <div style={{ fontSize: 12, color: '#94a3b8' }}>
                          {unlistedDirectItem.channel}
                          {unlistedDirectItem.durationText ? ` • ${unlistedDirectItem.durationText}` : ''}
                        </div>
                      </div>
                    </div>
                    <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                      {adminConfig.features.mp4Mode && (
                        <button
                          type="button"
                          className="icon-btn primary"
                          data-testid="unlisted-play-mp4-btn"
                          onClick={() => playMedia(unlistedDirectItem, 'MP4')}
                        >
                          <Play size={14} /> Play MP4
                        </button>
                      )}
                      {adminConfig.features.mp3Mode && (
                        <button
                          type="button"
                          className="icon-btn"
                          data-testid="unlisted-play-mp3-btn"
                          onClick={() => playMedia(unlistedDirectItem, 'MP3')}
                        >
                          <Music size={14} /> Play MP3
                        </button>
                      )}
                      {adminConfig.features.downloads && (
                        <>
                          <button
                            type="button"
                            className="icon-btn"
                            data-testid="unlisted-gallery-mp4-btn"
                            onClick={() => void handleDownload(unlistedDirectItem, 'mp4', 'GALLERY_FILES')}
                          >
                            <Download size={14} /> Gallery MP4
                          </button>
                          <button
                            type="button"
                            className="icon-btn"
                            data-testid="unlisted-gallery-mp3-btn"
                            onClick={() => void handleDownload(unlistedDirectItem, 'mp3', 'GALLERY_FILES')}
                          >
                            <Music size={14} /> Gallery MP3
                          </button>
                        </>
                      )}
                    </div>
                  </div>
                )}
                <VideoGrid
                  items={filteredFeed}
                  priorityChannels={safety.priorityChannels}
                  subscribedChannels={safety.subscribedChannels || []}
                  offlineMediaIds={offlineAvailableIdSet}
                  features={videoGridFeatures}
                  isShortsOnlyMode={!isSearchActive && activeZoneId === 'shorts'}
                  isNewMoviesTab={!isSearchActive && activeZoneId === 'movie_zone'}
                  movieVerifications={movieVerifications}
                  verifyingMovieIds={verifyingMovieIds}
                  onVerifyMovie={(item) => void verifyMovieCardWeb(item, false)}
                  reportedFakeVideoIds={reportedFakeVideoIds}
                  onReportFake={setReportFakeTarget}
                  blockShorts={safety.blockShorts}
                  onOpenShortsZone={() => handleSelectZoneChip('shorts')}
                  onPlay={handlePlayGridItem}
                  watchedIds={watchedIdSet}
                  dimWatched={batch8Prefs.watchedMode === 'DIM'}
                  onOpenChannelPreview={(ch) => setChannelPreviewTarget(ch)}
                  onTogglePriority={handleTogglePriorityChannel}
                  onToggleSubscribe={toggleSubscribeChannel}
                  onDownload={handleDownloadGridItem}
                  onAddToPlaylist={handleAddToPlaylistGridItem}
                  onAddToQueue={handleAddToQueueGridItem}
                  onAskAi={(item) => {
                    setFullScreenAiInitialPrompt(
                      `Analyze this video and tell me key highlights or similar official recommendations: "${item.title}" by ${item.channel} (https://www.youtube.com/watch?v=${item.id})`,
                    );
                    setFullScreenAiOpen(true);
                  }}
                  onShare={(item) => {
                    const rawUrl = `https://www.youtube.com/watch?v=${item.id}`;
                    const url = batch10Prefs.stripTrackingOnShare ? cleanTrackingUrl(rawUrl).cleaned : rawUrl;
                    incrementFeatureUsage('share_link');
                    if (navigator.share) {
                      navigator.share({ title: item.title, url }).catch(() => {});
                    } else if (navigator.clipboard) {
                      navigator.clipboard
                        .writeText(url)
                        .then(() => setStatusBanner(`Copied clean link: ${url}`))
                        .catch(() => {});
                    }
                  }}
                />
                {isLoadingMoreFeed && (
                  <div className="video-skeleton-more-wrap" aria-hidden="true">
                    {!isSearchActive && activeZoneId === 'shorts' ? (
                      <div className="yt-shorts-grid">
                        {Array.from({ length: 4 }).map((_, idx) => (
                          <div key={`short-more-skel-${idx}`} className="short-skeleton-card skeleton-shimmer">
                            <div className="video-skeleton-line w-92 skeleton-shimmer" />
                            <div className="video-skeleton-line w-46 skeleton-shimmer" />
                          </div>
                        ))}
                      </div>
                    ) : (
                      <div className="video-grid">
                        {Array.from({ length: 4 }).map((_, idx) => (
                          <div key={`vid-more-skel-${idx}`} className="video-skeleton-card">
                            <div className="video-skeleton-thumb skeleton-shimmer">
                              <div className="video-skeleton-duration" />
                            </div>
                            <div className="video-skeleton-meta">
                              <div className="video-skeleton-avatar skeleton-shimmer" />
                              <div className="video-skeleton-lines">
                                <div className="video-skeleton-line w-92 skeleton-shimmer" />
                                <div className="video-skeleton-line w-68 skeleton-shimmer" />
                                <div className="video-skeleton-line w-46 skeleton-shimmer" />
                              </div>
                            </div>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                )}
                <div
                  key={`sentinel-${feedSessionId}`}
                  ref={setFeedSentinelRef}
                  className="feed-infinite-footer"
                  data-feed-session={feedSessionId}
                  data-has-continuation={feedContinuation ? '1' : '0'}
                >
                  {isLoadingMoreFeed ? (
                    <span className="card-meta">Fetching more streams…</span>
                  ) : feedHasMore ? (
                    <button
                      type="button"
                      className="mini-btn"
                      onClick={() =>
                        void loadMoreFeed({ expectedSessionId: feedSessionId, manual: true })
                      }
                    >
                      <RefreshCw size={13} /> Load More Videos
                    </button>
                  ) : (
                    <button
                      type="button"
                      className="mini-btn"
                      onClick={() => void loadZoneFeed(activeZoneId, undefined, { forceFresh: true })}
                    >
                      <RefreshCw size={13} /> Refresh New Videos
                    </button>
                  )}
                </div>
              </>
            )}
          </>
        )}

        {activeTab === LATEST_MOVIES && (
          <section
            style={{ display: 'flex', flexDirection: 'column', gap: 12 }}
            aria-label="Latest Movies and Natok"
          >
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: 8,
              }}
            >
              <div>
                <h2 style={{ margin: 0, fontSize: 18, display: 'flex', alignItems: 'center', gap: 8 }}>
                  <Film size={18} /> Latest Movies &amp; Natok ({latestMoviesFeed.length})
                </h2>
                <div className="card-meta" style={{ marginTop: 2 }}>
                  Filtered by newest upload timestamp with AI Real vs Fake Title &amp; Thumbnail Verification
                  {lastLatestMoviesFetchedAt > 0 && (
                    <span style={{ marginLeft: 8, color: '#94a3b8' }}>
                      • Smart Refresh synced{' '}
                      {Math.max(0, Math.floor((Date.now() - lastLatestMoviesFetchedAt) / 60000)) < 1
                        ? 'just now'
                        : `${Math.floor((Date.now() - lastLatestMoviesFetchedAt) / 60000)}m ago`}
                    </span>
                  )}
                </div>
              </div>
              <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                <button
                  type="button"
                  className="mini-btn"
                  disabled={isLoadingLatestMovies}
                  onClick={() => void loadLatestMoviesCatalog(true, { ignoreCooldown: true })}
                >
                  <RefreshCw size={13} /> {isLoadingLatestMovies ? 'Loading…' : 'Refresh Latest'}
                </button>
                <button
                  type="button"
                  className="mini-btn play"
                  disabled={latestMoviesFeed.length === 0}
                  onClick={() => {
                    const batch = latestMoviesFeed.slice(0, 6);
                    void (async () => {
                      for (const item of batch) {
                        await verifyMovieCardWeb(item, false);
                      }
                    })();
                  }}
                >
                  <ShieldCheck size={13} /> AI Verify Top
                </button>
              </div>
            </div>

            <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
              {(
                [
                  ['LATEST', 'All Latest'],
                  ['DAYS_7', 'Last 7 Days'],
                  ['DAYS_30', 'Last 30 Days'],
                  ['VERIFIED_ONLY', '✓ Verified Real Only'],
                ] as const
              ).map(([key, label]) => (
                <button
                  key={key}
                  type="button"
                  className={`chip ${latestMoviesFilterWindow === key ? 'selected' : ''}`}
                  onClick={() => setLatestMoviesFilterWindow(key)}
                >
                  {label}
                </button>
              ))}
            </div>

            {isLoadingLatestMovies && latestMoviesFeed.length === 0 ? (
              <div className="empty-state-card">
                <div style={{ fontWeight: 700, fontSize: 15 }}>Fetching latest uploaded movies &amp; natoks…</div>
                <div className="card-meta">Scanning newest uploads and running AI real-title checks.</div>
              </div>
            ) : latestMoviesFeed.length === 0 ? (
              <div className="empty-state-card">
                <div style={{ fontWeight: 700, fontSize: 15 }}>
                  {latestMoviesFilterWindow === 'VERIFIED_ONLY'
                    ? 'No AI-Verified Real movies yet'
                    : 'No latest movies discovered yet'}
                </div>
                <div className="card-meta">
                  {latestMoviesFilterWindow === 'VERIFIED_ONLY'
                    ? 'Tap "All Latest" and click AI Verify to verify titles, thumbnails, and viewer comments.'
                    : 'Tap Refresh Latest to pull newly uploaded movies & natoks automatically.'}
                </div>
                <div style={{ display: 'flex', gap: 8, justifyContent: 'center', marginTop: 10 }}>
                  {latestMoviesFilterWindow !== 'LATEST' && (
                    <button
                      type="button"
                      className="icon-btn"
                      onClick={() => setLatestMoviesFilterWindow('LATEST')}
                    >
                      Show All Latest
                    </button>
                  )}
                  <button
                    type="button"
                    className="icon-btn primary"
                    onClick={() => void loadLatestMoviesCatalog(true, { ignoreCooldown: true })}
                  >
                    <RefreshCw size={14} /> Fetch Latest Movies
                  </button>
                </div>
              </div>
            ) : (
              <VideoGrid
                items={latestMoviesFeed}
                priorityChannels={safety.priorityChannels}
                subscribedChannels={safety.subscribedChannels || []}
                offlineMediaIds={offlineAvailableIdSet}
                features={videoGridFeatures}
                isNewMoviesTab={true}
                isLatestMoviesTab={true}
                movieVerifications={movieVerifications}
                verifyingMovieIds={verifyingMovieIds}
                onVerifyMovie={(item) => void verifyMovieCardWeb(item, false)}
                reportedFakeVideoIds={reportedFakeVideoIds}
                onReportFake={setReportFakeTarget}
                commentAnalyses={commentAnalyses}
                analyzingCommentIds={analyzingCommentIds}
                onAnalyzeComments={(item) =>
                  void analyzeMovieCommentsWeb(item, Boolean(commentAnalyses[item.id]))
                }
                blockShorts={true}
                onPlay={handlePlayGridItem}
                onTogglePriority={handleTogglePriorityChannel}
                onToggleSubscribe={toggleSubscribeChannel}
                onDownload={handleDownloadGridItem}
                onAddToPlaylist={handleAddToPlaylistGridItem}
                onAddToQueue={handleAddToQueueGridItem}
                onAskAi={(item) => {
                  setFullScreenAiInitialPrompt(
                    `Verify this movie/natok, check if the title/thumbnail is real or fake, and give real movie info: "${item.title}" by ${item.channel} (https://www.youtube.com/watch?v=${item.id})`,
                  );
                  setFullScreenAiOpen(true);
                }}
                onShare={(item) => {
                  const rawUrl = `https://www.youtube.com/watch?v=${item.id}`;
                  const url = batch10Prefs.stripTrackingOnShare ? cleanTrackingUrl(rawUrl).cleaned : rawUrl;
                  incrementFeatureUsage('share_link');
                  if (navigator.share) {
                    navigator.share({ title: item.title, url }).catch(() => {});
                  } else if (navigator.clipboard) {
                    navigator.clipboard
                      .writeText(url)
                      .then(() => setStatusBanner(`Copied clean link: ${url}`))
                      .catch(() => {});
                  }
                }}
              />
            )}
          </section>
        )}

        {activeTab === 'QUEUE' && (
          <section style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <h2 style={{ margin: 0, fontSize: 18 }}>Up Next Queue ({upNextQueue.length})</h2>
              {upNextQueue.length > 0 && (
                <button className="mini-btn" onClick={() => setUpNextQueue([])}>
                  Clear Queue
                </button>
              )}
            </div>
            {!upNextQueue.length && (
              <div className="empty-state-card">
                <div style={{ fontWeight: 700, fontSize: 15 }}>Your Up Next Queue is empty</div>
                <div className="card-meta">
                  Tap +Queue on any video in Explore to line up continuous playback.
                </div>
                <button className="icon-btn primary" onClick={() => setActiveTab('EXPLORE')}>
                  <Compass size={15} /> Browse Explore
                </button>
              </div>
            )}
            <Batch9QueueTools
              prefs={batch9Prefs}
              queue={upNextQueue}
              playlists={playlists}
              watchHistory={watchHistory}
              feedPool={rawFeed}
              onUpdatePrefs={setBatch9Prefs}
              onUpdateQueue={setUpNextQueue}
              onAddPlaylist={(name, items) => {
                setPlaylists((prev) => [
                  {
                    id: `pl_${Date.now()}`,
                    name,
                    createdAt: Date.now(),
                    items,
                  },
                  ...prev,
                ]);
              }}
              onPlayMedia={(item) => playMedia(item)}
              onQueueItems={(items) => {
                setUpNextQueue((prev) => {
                  const seen = new Set(prev.map((x) => x.id));
                  return [...prev, ...items.filter((x) => !seen.has(x.id))];
                });
              }}
              onExportMessage={(msg) => setStatusBanner(msg)}
            />

            {watchHistory.length > 0 && (
              <div className="watch-history-section" data-testid="watch_history_section">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <h3 style={{ margin: 0, fontSize: 15, display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                    <Clock size={15} /> {t(language, 'watchHistoryTitle')} ({watchHistory.length})
                  </h3>
                  <button
                    className="mini-btn"
                    onClick={() => {
                      clearWatchHistory();
                      setWatchHistory([]);
                    }}
                    data-testid="watch_history_clear_btn"
                  >
                    <Trash2 size={12} /> {t(language, 'watchHistoryClear')}
                  </button>
                </div>
                {watchHistory.map((entry) => (
                  <div key={entry.id} className="watch-history-row">
                    {entry.thumbnailUrl && (
                      <img
                        src={entry.thumbnailUrl}
                        alt={entry.title}
                        className="watch-history-thumb"
                        loading="lazy"
                      />
                    )}
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <div
                        style={{
                          fontWeight: 600,
                          fontSize: 13,
                          overflow: 'hidden',
                          textOverflow: 'ellipsis',
                          whiteSpace: 'nowrap',
                        }}
                      >
                        {entry.title}
                      </div>
                      <div className="card-meta">
                        {entry.channel}
                        {entry.durationText ? ` • ${entry.durationText}` : ''}
                      </div>
                    </div>
                    <button
                      className="mini-btn play"
                      onClick={() =>
                        playMedia({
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
                      <Play size={12} /> Play
                    </button>
                    <button
                      className="mini-btn"
                      aria-label={`Remove ${entry.title} from history`}
                      onClick={() => {
                        setWatchHistory((prev) => {
                          const next = prev.filter((e) => e.id !== entry.id);
                          saveWatchHistory(next);
                          return next;
                        });
                      }}
                    >
                      <X size={12} />
                    </button>
                  </div>
                ))}
              </div>
            )}
          </section>
        )}

        {activeTab === 'OFFLINE' && (
          <section style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: 8,
              }}
            >
              <div>
                <h2 style={{ margin: 0, fontSize: 18 }}>
                  Offline MP4/MP3 Library ({filteredOfflineRecords.length})
                </h2>
                {storageInfo && storageInfo.quotaBytes > 0 && (
                  <div className="card-meta" style={{ marginTop: 2 }}>
                    Storage: {formatBytes(storageInfo.usageBytes)} used of{' '}
                    {formatBytes(storageInfo.quotaBytes)} ({storageInfo.percentUsed}%)
                    {storageInfo.isPersisted ? ' • Persistent' : ''}
                  </div>
                )}
              </div>
              <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                <input
                  ref={fileInputRef}
                  type="file"
                  accept="video/*,audio/*"
                  multiple
                  hidden
                  onChange={(e) => handleImportFiles(e.target.files)}
                />
                {offlineRecords.length > 0 && (
                  <button
                    className={`icon-btn ${offlineSelectionMode ? 'primary' : ''}`}
                    onClick={() => {
                      if (offlineSelectionMode) {
                        setOfflineSelectionMode(false);
                        setSelectedOfflineIds(new Set());
                      } else {
                        setOfflineSelectionMode(true);
                      }
                    }}
                  >
                    <CheckSquare size={15} /> {offlineSelectionMode ? 'Cancel' : 'Select'}
                  </button>
                )}
                <button className="icon-btn primary" onClick={() => fileInputRef.current?.click()}>
                  <Plus size={15} /> Import Files
                </button>
                <button
                  className="icon-btn"
                  disabled={!offlineRecords.length || isExportingBackup}
                  onClick={handleExportLibraryBackup}
                  title="Back up all offline media files & manifest to device storage"
                >
                  <Download size={15} /> {isExportingBackup ? 'Exporting…' : 'Export Backup'}
                </button>
                <button
                  className={`icon-btn ${shuffleOffline ? 'active' : ''}`}
                  onClick={() => setShuffleOffline((v) => !v)}
                >
                  <Shuffle size={15} /> Shuffle
                </button>
                <button
                  className="icon-btn"
                  disabled={!filteredOfflineRecords.length}
                  onClick={() => {
                    const list = shuffleOffline
                      ? fisherYatesShuffle(filteredOfflineRecords)
                      : filteredOfflineRecords;
                    if (!list.length) return;
                    playOfflineRecord(list[0]);
                  }}
                >
                  <Play size={15} /> Play All
                </button>
                {window.venomElectron?.openOfflineFolder && (
                  <button
                    className="icon-btn"
                    onClick={() => window.venomElectron?.openOfflineFolder()}
                  >
                    <FolderOpen size={15} /> Open Folder
                  </button>
                )}
              </div>
            </div>

            <Batch4StorageTools
              prefs={batch4Prefs}
              offlineRecords={offlineRecords}
              watchedIds={watchedIdSet}
              activeFolder={activeOfflineFolder}
              activeDownloadSpeedBytesPerSec={downloadQueue.reduce(
                (acc, task) => acc + (task.status === 'DOWNLOADING' ? task.speedBytesPerSec || 0 : 0),
                0,
              )}
              onSelectFolder={setActiveOfflineFolder}
              onUpdatePrefs={(next) => {
                setBatch4Prefs(next);
                batch4PrefsRef.current = next;
                pumpDownloadQueue();
              }}
              onDeleteWatchedOffline={(ids) => {
                void (async () => {
                  if (!ids.length) return;
                  const deleted = await deleteOfflineMediaBatch(ids);
                  stopPlaybackIfDeleted(new Set(ids));
                  await refreshOfflineRef.current();
                  setStatusBanner(`Removed ${deleted} watched offline file(s).`);
                })();
              }}
            />

            <Batch9OfflineIntegrityBar
              records={offlineRecords}
              prefs={batch9Prefs}
              onUpdatePrefs={setBatch9Prefs}
            />

            <DownloadQueuePanel
              tasks={downloadQueue}
              language={language}
              onPause={pauseDownload}
              onResume={resumeDownload}
              onRetry={retryDownload}
              onCancel={cancelDownload}
              onClearDone={clearCompletedDownloads}
              onPlayCompleted={(media) => playMedia(media)}
            />

            {offlineRecords.length > 0 && (
              <div className="chip-row">
                {(
                  [
                    ['ALL', `All (${offlineRecords.length})`],
                    ['VIDEO', 'Video'],
                    ['AUDIO', 'Audio'],
                  ] as const
                ).map(([key, label]) => (
                  <button
                    key={key}
                    className={`chip ${offlineFilter === key ? 'selected' : ''}`}
                    onClick={() => setOfflineFilter(key)}
                  >
                    {label}
                  </button>
                ))}
              </div>
            )}

            {offlineSelectionMode && offlineRecords.length > 0 && (
              <div className="selection-toolbar" role="region" aria-label="Offline selection actions">
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                  <strong style={{ fontSize: 13 }}>{selectedOfflineSummary.count} selected</strong>
                  {selectedOfflineSummary.count > 0 && (
                    <span className="card-meta">
                      ({formatBytes(selectedOfflineSummary.totalBytes)})
                    </span>
                  )}
                </div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 6, flexWrap: 'wrap' }}>
                  {(() => {
                    const allFilteredSelected =
                      filteredOfflineRecords.length > 0 &&
                      filteredOfflineRecords.every((r) => selectedOfflineIds.has(r.id));
                    return (
                      <button
                        className="mini-btn"
                        disabled={!filteredOfflineRecords.length}
                        onClick={() => {
                          setSelectedOfflineIds((prev) => {
                            const next = new Set(prev);
                            if (allFilteredSelected) {
                              for (const r of filteredOfflineRecords) next.delete(r.id);
                            } else {
                              for (const r of filteredOfflineRecords) next.add(r.id);
                            }
                            return next;
                          });
                        }}
                      >
                        {allFilteredSelected ? 'Deselect All' : 'Select All'}
                      </button>
                    );
                  })()}
                  <button
                    className="mini-btn danger"
                    disabled={selectedOfflineSummary.count === 0 || isDeletingOfflineBatch}
                    onClick={() => void handleDeleteSelectedOffline()}
                  >
                    <Trash2 size={12} />{' '}
                    {isDeletingOfflineBatch
                      ? 'Deleting…'
                      : `Delete Selected (${selectedOfflineSummary.count})`}
                  </button>
                  <button
                    className="mini-btn"
                    onClick={() => {
                      setOfflineSelectionMode(false);
                      setSelectedOfflineIds(new Set());
                    }}
                  >
                    Done
                  </button>
                </div>
              </div>
            )}

            {!filteredOfflineRecords.length && (
              <div className="empty-state-card">
                <div style={{ fontWeight: 700, fontSize: 15 }}>
                  {offlineRecords.length
                    ? `No ${offlineFilter.toLowerCase()} files in your Offline Library`
                    : 'No offline media saved yet'}
                </div>
                <div className="card-meta">
                  {offlineRecords.length
                    ? 'Switch the filter above to view your other saved files.'
                    : 'Download any MP4 or MP3 from Explore, or tap Import Files above to play local videos offline.'}
                </div>
              </div>
            )}
            <OfflineLibraryGrid
              records={filteredOfflineRecords}
              selectionMode={offlineSelectionMode}
              selectedIds={selectedOfflineIds}
              onToggleSelect={handleToggleSelectOffline}
              onPlay={handlePlayOfflineItem}
              onExport={handleExportOfflineItem}
              onDelete={handleDeleteOfflineItem}
            />
          </section>
        )}
        <footer className="cyber-team-footer">
          <div>
            <strong style={{ color: 'var(--text)' }}>{adminConfig.promoTeamName}</strong> • Official
            Ad-Shielded Media Suite
          </div>
          <span className="cyber-team-pill">VERIFIED BUILD</span>
        </footer>
      </main>

      {/* Persistent live mini-player is now rendered seamlessly by mounted <PlayerHost isMinimized /> above */}

      <div
        id="tricka4if-yt-bg-audio-host"
        ref={ytBgHostRef}
        className="sr-only-audio"
        aria-hidden="true"
      />

      <audio
        ref={bgAudioRef}
        className="sr-only-audio"
        playsInline
        preload="auto"
        onStalled={() => {
          const audio = bgAudioRef.current;
          if (
            audio &&
            bgAudioEngineRef.current === 'html5' &&
            audio.src &&
            audio.src !== SILENT_UNLOCK_WAV &&
            !bgUserPausedRef.current &&
            bgActiveItemRef.current &&
            audio.paused &&
            !audio.ended
          ) {
            window.setTimeout(() => {
              bgAudioRef.current?.play().catch(() => undefined);
            }, 250);
          }
        }}
        onPlay={(e) => {
          const audio = e.currentTarget;
          if (!audio.src || audio.src === SILENT_UNLOCK_WAV || bgAudioEngineRef.current !== 'html5') {
            return;
          }
          setBgPlayback((p) => ({
            ...p,
            isPreparing: false,
            isPlaying: true,
            playbackEngine: 'direct',
            error: null,
          }));
          if ('mediaSession' in navigator) {
            try {
              navigator.mediaSession.playbackState = 'playing';
            } catch {
              // ignore
            }
          }
          syncMediaSessionPosition(audio, true);
        }}
        onPause={(e) => {
          const audio = e.currentTarget;
          if (!audio.src || audio.src === SILENT_UNLOCK_WAV || bgAudioEngineRef.current !== 'html5')
            return;
          setBgPlayback((p) => ({ ...p, isPlaying: false }));
          if ('mediaSession' in navigator) {
            try {
              navigator.mediaSession.playbackState = 'paused';
            } catch {
              // ignore
            }
          }
          syncMediaSessionPosition(audio, true);
          if (
            document.visibilityState === 'hidden' &&
            !bgUserPausedRef.current &&
            bgActiveItemRef.current &&
            !audio.ended &&
            bgHiddenAutoResumeCountRef.current < 4
          ) {
            const now = Date.now();
            if (now - lastBgAutoResumeMsRef.current > 1200) {
              lastBgAutoResumeMsRef.current = now;
              bgHiddenAutoResumeCountRef.current += 1;
              window.setTimeout(() => {
                const cur = bgAudioRef.current;
                if (
                  cur &&
                  !bgUserPausedRef.current &&
                  cur.paused &&
                  !cur.ended &&
                  document.visibilityState === 'hidden'
                ) {
                  cur.play().catch(() => undefined);
                }
              }, 160);
            }
          }
        }}
        onLoadedMetadata={(e) => {
          const el = e.currentTarget;
          if (!el.src || el.src === SILENT_UNLOCK_WAV || bgAudioEngineRef.current !== 'html5') return;
          const dur = el.duration;
          if (
            bgPendingSeekSecRef.current > 1 &&
            Number.isFinite(dur) &&
            bgPendingSeekSecRef.current < dur - 2
          ) {
            el.currentTime = bgPendingSeekSecRef.current;
            bgPendingSeekSecRef.current = 0;
          }
          commitBgUiTime(el.currentTime, Number.isFinite(dur) && dur > 0 ? dur : undefined, true);
          syncMediaSessionPosition(el, true);
        }}
        onTimeUpdate={(e) => {
          const el = e.currentTarget;
          if (!el.src || el.src === SILENT_UNLOCK_WAV || bgAudioEngineRef.current !== 'html5') return;
          const cur = el.currentTime;
          if (Number.isFinite(cur)) {
            bgCurrentTimeSecRef.current = cur;
            bgPendingSeekSecRef.current = Math.floor(cur);
            if (Number.isFinite(el.duration) && el.duration > 0) {
              bgDurationSecRef.current = el.duration;
            }
            syncMediaSessionPosition(el, false);
          }
        }}
        onEnded={() => {
          const audio = bgAudioRef.current;
          if (!audio || !audio.src || audio.src === SILENT_UNLOCK_WAV || bgAudioEngineRef.current !== 'html5')
            return;
          // Guard against premature mid-stream truncation at 10-40s!
          const curPos = Number.isFinite(audio.currentTime) ? audio.currentTime : bgCurrentTimeSecRef.current;
          const expectedDur = Math.max(
            Number.isFinite(audio.duration) && audio.duration > 0 ? audio.duration : 0,
            bgActiveItemRef.current?.durationSec || 0,
            bgDurationSecRef.current || 0,
          );
          if (expectedDur > 20 && curPos > 3 && curPos < expectedDur - 4) {
            bgCurrentTimeSecRef.current = curPos;
            bgPendingSeekSecRef.current = Math.floor(curPos);
            tryNextBgCandidate();
            return;
          }
          bgEndedHandlerRef.current();
        }}
        onError={() => {
          const audio = bgAudioRef.current;
          if (!audio || !audio.src || audio.src === SILENT_UNLOCK_WAV || bgAudioEngineRef.current !== 'html5')
            return;
          tryNextBgCandidate();
        }}
      />

      {bgPlayback.isActive &&
        !(currentMedia && effectiveIsMiniPlayer) &&
        (!currentMedia || playbackMode !== 'MP3') && (
          <div className="bg-audio-bar">
            <Headphones size={18} color="var(--secondary)" />
            <div
              className="bg-audio-bar-info"
              role="button"
              tabIndex={0}
              title="Tap to open MP3 Player"
              onClick={() => {
                if (!bgActiveItemRef.current) return;
                bgKeepPlayerOpenRef.current = true;
                setPlaybackMode('MP3');
                setCurrentMedia(bgActiveItemRef.current);
                setIsMiniPlayer(false);
                setActiveTab('EXPLORE');
                window.requestAnimationFrame(() => {
                  if (playerAnchorRef.current) {
                    playerAnchorRef.current.scrollIntoView({ behavior: 'smooth', block: 'start' });
                  } else {
                    window.scrollTo({ top: 0, behavior: 'smooth' });
                  }
                });
              }}
              onKeyDown={(e) => {
                if (e.key === 'Enter' || e.key === ' ') {
                  e.preventDefault();
                  if (!bgActiveItemRef.current) return;
                  bgKeepPlayerOpenRef.current = true;
                  setPlaybackMode('MP3');
                  setCurrentMedia(bgActiveItemRef.current);
                  setIsMiniPlayer(false);
                  setActiveTab('EXPLORE');
                  window.requestAnimationFrame(() => {
                    if (playerAnchorRef.current) {
                      playerAnchorRef.current.scrollIntoView({ behavior: 'smooth', block: 'start' });
                    } else {
                      window.scrollTo({ top: 0, behavior: 'smooth' });
                    }
                  });
                }
              }}
            >
              <div
                style={{
                  fontSize: 13,
                  fontWeight: 700,
                  overflow: 'hidden',
                  textOverflow: 'ellipsis',
                  whiteSpace: 'nowrap',
                }}
              >
                {bgPlayback.title}
              </div>
              <div className="card-meta">
                {bgPlayback.error
                  ? bgPlayback.error
                  : bgPlayback.isPreparing
                    ? 'Connecting MP3 background audio…'
                    : bgPlayback.isPlaying
                      ? `${bgPlayback.channel} • Playing in background (tap to open)`
                      : `${bgPlayback.channel} • Paused (tap to open)`}
              </div>
            </div>
            <button
              className="mini-btn play"
              disabled={bgPlayback.isPreparing}
              onClick={toggleBackgroundPlayPause}
            >
              {bgPlayback.isPlaying ? <Pause size={12} /> : <Play size={12} />}
              {bgPlayback.isPreparing ? 'Wait…' : bgPlayback.isPlaying ? 'Pause' : 'Play'}
            </button>
            <button className="mini-btn" onClick={handleNext} title="Next track">
              <SkipForward size={12} />
            </button>
            <button className="mini-btn" onClick={stopBackgroundPlay} title="Stop background audio">
              <Square size={12} />
            </button>
          </div>
        )}

      <nav className="bottom-nav dashboard-nav" aria-label="Main dashboard navigation">
        <button
          className={`icon-btn ${activeTab === 'EXPLORE' ? 'primary' : ''}`}
          onClick={() => setActiveTab('EXPLORE')}
        >
          <Compass size={16} /> <span>{t(language, 'explore')}</span>
        </button>
        <button
          className={`icon-btn ${activeTab === LATEST_MOVIES ? 'primary' : ''}`}
          onClick={() => {
            setActiveTab(LATEST_MOVIES);
            void loadLatestMoviesCatalog(false);
          }}
          aria-label="Open Latest Movies tab"
        >
          <Film size={16} /> <span>Latest{latestMoviesFeed.length > 0 ? ` (${latestMoviesFeed.length})` : ''}</span>
        </button>
        {adminConfig.features.queue && (
          <button
            className={`icon-btn ${activeTab === 'QUEUE' ? 'primary' : ''}`}
            onClick={() => setActiveTab('QUEUE')}
          >
            <ListMusic size={16} /> <span>{t(language, 'queue')} ({upNextQueue.length})</span>
          </button>
        )}
        {adminConfig.features.offlineLibrary && (
          <button
            className={`icon-btn ${activeTab === 'OFFLINE' ? 'primary' : ''}`}
            onClick={() => setActiveTab('OFFLINE')}
          >
            <HardDrive size={16} /> <span>{t(language, 'offline')} ({offlineRecords.length})</span>
            {(() => {
              const activeDlCount = downloadQueue.filter(
                (task) =>
                  task.status === 'DOWNLOADING' ||
                  task.status === 'QUEUED' ||
                  task.status === 'PAUSED',
              ).length;
              return activeDlCount > 0 ? (
                <span className="nav-active-dl-dot" title={`${activeDlCount} active downloads`}>
                  {activeDlCount}
                </span>
              ) : null;
            })()}
          </button>
        )}
        <button
          type="button"
          className={`icon-btn desktop-rail-only-btn ${drawerOpen ? 'primary' : ''}`}
          onClick={() => setDrawerOpen(true)}
          aria-label="Open Control Panel"
        >
          <Sliders size={16} /> <span>Controls</span>
        </button>
      </nav>

      <SlideDrawer
        open={drawerOpen}
        activeZoneId={activeZoneId}
        customTopicLock={customTopicLock}
        safety={safety}
        language={language}
        playlists={playlists}
        aiConfig={aiConfig}
        adminConfig={adminConfig}
        apiBase={apiBase}
        durationFilter={durationFilter}
        searchSort={searchSort}
        activeFilterCount={activeFilterCount}
        onSelectDuration={handleSelectDurationFilter}
        onSelectSort={handleSelectSortOption}
        onResetFilters={() => {
          setDurationFilter('ALL');
          setSearchSort('MOST_RELEVANT');
          handleUpdateSafety((s) => ({ ...s, verifiedOnly: false, countryFilter: 'ALL' }));
        }}
        onClose={() => setDrawerOpen(false)}
        activeLicenseCode={activeLicenseCode}
        shieldBlockedCount={shieldBlockedCount}
        activeLicenseExpiresAtMs={
          activationState.status === 'allowed' ? activationState.expiresAtMs : 0
        }
        onLogoutLicense={() => {
          setDrawerOpen(false);
          stopBackgroundPlay();
          setCurrentMedia(null);
          setIsMiniPlayer(false);
          logoutWebActivationSession();
          setActivationState({
            status: 'requires_activation',
            errorMessage: 'Logged out. Enter your activation code anytime to sign back in.',
            deviceId: '',
            ipAddress: 'unknown',
            attemptsUsed: 0,
            maxAttempts: 2,
          });
        }}
        onSelectZone={(id) => {
          userSwitchedZoneRef.current = true;
          setActiveTab('EXPLORE');
          void loadZoneFeed(id);
        }}
        onChangeTopicLock={(v) => setCustomTopicLock(v)}
        onUpdateSafety={handleUpdateSafety}
        onChangeLanguage={(lang) => {
          setLanguage(lang);
          if (isSearchActive && submittedSearchQuery.trim()) {
            void runSearch(submittedSearchQuery, searchSort);
          } else {
            void loadZoneFeed(activeZoneId, safety, { forceFresh: true });
          }
        }}
        onCreatePlaylist={(name) =>
          setPlaylists((prev) => [
            { id: `pl_${Date.now()}`, name, createdAt: Date.now(), items: [] },
            ...prev,
          ])
        }
        onRenamePlaylist={(id, name) =>
          setPlaylists((prev) => prev.map((p) => (p.id === id ? { ...p, name } : p)))
        }
        onDeletePlaylist={(id) => setPlaylists((prev) => prev.filter((p) => p.id !== id))}
        onPlayPlaylist={(pl, idx, shuffle) => {
          const ordered = shuffle
            ? fisherYatesShuffle(pl.items)
            : pl.items.slice(idx);
          if (!ordered.length) return;
          playMedia(ordered[0]);
          setUpNextQueue(ordered.slice(1));
        }}
        onRemovePlaylistItem={(plId, itemId) =>
          setPlaylists((prev) =>
            prev.map((p) =>
              p.id === plId ? { ...p, items: p.items.filter((i) => i.id !== itemId) } : p,
            ),
          )
        }
        onUpdateAiConfig={(cfg) => setAiConfig(cfg)}
        onPlayMedia={playMedia}
        onDownloadMedia={handleDownload}
        onTogglePriorityChannel={togglePriorityChannel}
        appUpdate={appUpdate}
        onOpenHiddenController={() => {
          setControllerStatus('');
          setShowHiddenController(true);
        }}
        sleepTimerRemainingSec={sleepTimerRemainingSec}
        sleepTimerEndOfVideo={sleepTimerEndOfVideo}
        onSetSleepTimerMinutes={setSleepTimerMinutes}
        onSetSleepTimerEndOfVideo={setSleepTimerEndOfVideoMode}
        onExtendSleepTimer={extendSleepTimerMinutes}
        batch5Slot={
          <>
            <details
              style={{
                borderRadius: 12,
                border: '1px solid rgba(255,255,255,0.1)',
                background: 'rgba(255,255,255,0.03)',
                padding: '10px 12px',
                marginBottom: 10,
              }}
            >
              <summary
                style={{
                  cursor: 'pointer',
                  fontSize: 13,
                  fontWeight: 700,
                  color: 'var(--text)',
                }}
              >
                Feed &amp; Discovery Tools
              </summary>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8, marginTop: 10 }}>
                <Batch9PinnedChannelsBar
                  channels={[...safety.priorityChannels, ...(safety.subscribedChannels || [])]}
                  onSelectChannel={(ch) => {
                    setDrawerOpen(false);
                    setChannelPreviewTarget(ch);
                  }}
                />
                <Batch8DiscoveryTools
                  prefs={batch8Prefs}
                  currentSearchQuery={isSearchActive ? submittedSearchQuery || searchQuery : searchQuery}
                  isSearchActive={isSearchActive}
                  unknownTimestampCount={batch8UnknownTsCount}
                  bdItemCount={batch8BdCount}
                  inItemCount={batch8InCount}
                  topicTags={batch8TopicTags}
                  onUpdatePrefs={setBatch8Prefs}
                  onRunSearchQuery={(q) => {
                    setDrawerOpen(false);
                    setSearchQuery(q);
                    void runSearch(q);
                  }}
                  onSurpriseMe={() => {
                    const picked = pickSurpriseVideo(
                      filteredFeed.length > 0 ? filteredFeed : rawFeed,
                      watchedIdSet,
                      batch3FeedPrefs.blockedChannels || [],
                      batch3FeedPrefs.blockedKeywords || [],
                    );
                    if (picked) {
                      setDrawerOpen(false);
                      playMedia(picked);
                    }
                  }}
                />
                <Batch4HomeTools
                  prefs={batch4Prefs}
                  dedupeRemovedCount={batch4DedupeRemoved}
                  blockShorts={safety.blockShorts}
                  onUpdatePrefs={(next) => {
                    setBatch4Prefs(next);
                    batch4PrefsRef.current = next;
                    pumpDownloadQueue();
                  }}
                  onToggleBlockShorts={() =>
                    setSafety((s) => ({ ...s, blockShorts: !s.blockShorts }))
                  }
                  onImportPlaylistToQueue={(items) => {
                    setUpNextQueue((prev) => {
                      const existing = new Set(prev.map((x) => x.id));
                      return [...prev, ...items.filter((x) => !existing.has(x.id))];
                    });
                  }}
                />
                <Batch3FeedTools
                  continueWatching={
                    batch4Prefs.hiddenHomeSections.includes('continue') ? [] : continueWatchingList
                  }
                  feedPrefs={batch3FeedPrefs}
                  activeSmartCategoryId={activeSmartCategoryId}
                  seriesGroups={
                    batch4Prefs.hiddenHomeSections.includes('series') ? [] : batch3SeriesGroups
                  }
                  onResumeMedia={(item) => {
                    setDrawerOpen(false);
                    playMedia(item);
                    setContinueWatchingList(loadContinueWatching());
                  }}
                  onRemoveContinueWatching={(id) => {
                    setContinueWatchingList(removeContinueWatching(id));
                  }}
                  onSelectSmartCategory={(id) => setActiveSmartCategoryId(id)}
                  onUpdateFeedPrefs={(next) => setBatch3FeedPrefs(next)}
                  onSelectSearchHistory={(q) => {
                    setDrawerOpen(false);
                    setSearchQuery(q);
                    void runSearch(q);
                  }}
                />
              </div>
            </details>
            <Batch5PrivacyDrawerSection
              prefs={batch5Prefs}
              todayScreenTimeSec={todayScreenTimeSec}
              onUpdatePrefs={(next) => {
                setBatch5Prefs(next);
                batch5PrefsRef.current = next;
                b5NextBreakRef.current =
                  next.breakReminderMinutes > 0
                    ? b5SessionSecRef.current + next.breakReminderMinutes * 60
                    : 0;
                b5NextDailyRef.current =
                  next.dailyLimitMinutes > 0
                    ? Math.max(todayScreenTimeSec, next.dailyLimitMinutes * 60)
                    : 0;
              }}
              onSelectProfile={(profile) => {
                setSafety((s) => ({ ...s, blockShorts: profile.forceHideShorts }));
                setBatch4Prefs((prev) => {
                  const next = { ...prev, moodPreset: profile.defaultMood };
                  batch4PrefsRef.current = next;
                  return next;
                });
              }}
              onBackupRestored={() => {
                setBatch3FeedPrefs(loadBatch3FeedPrefs());
                setBatch4Prefs(loadBatch4Prefs());
                setBatch5Prefs(loadBatch5Prefs());
                const nextB7 = loadBatch7Prefs();
                setBatch7Prefs(nextB7);
                batch7PrefsRef.current = nextB7;
                setBatch8Prefs(loadBatch8Prefs());
                setBatch9Prefs(loadBatch9Prefs());
                setBatch10Prefs(loadBatch10Prefs());
              }}
            />
            <Batch10SystemDrawerSection
              prefs={batch10Prefs}
              isAdminAuthorized={Boolean(controllerUnlocked && adminSession?.emailVerified)}
              announcementEnabled={adminConfig.showCustomAnnouncement}
              onUpdatePrefs={updateBatch10Prefs}
              onSwitchProfile={(nextProfile: FamilyProfileId) => {
                saveProfileSnapshot(batch10Prefs.activeProfile, {
                  blockShorts: safety.blockShorts,
                  moodPreset: batch4Prefs.moodPreset,
                  activeZoneId,
                  savedAtMs: Date.now(),
                });
                try {
                  window.localStorage.setItem(
                    `tricka4if_b10_profile_${batch10Prefs.activeProfile}_queue_v1`,
                    JSON.stringify(upNextQueueRef.current.slice(0, 100)),
                  );
                } catch {
                  // ignore quota errors
                }
                const restored = loadProfileSnapshot(nextProfile) || getProfileDefaultSnapshot(nextProfile);
                try {
                  const rawQueue = window.localStorage.getItem(
                    `tricka4if_b10_profile_${nextProfile}_queue_v1`,
                  );
                  const parsedQueue = rawQueue ? JSON.parse(rawQueue) : [];
                  setUpNextQueue(Array.isArray(parsedQueue) ? parsedQueue : []);
                } catch {
                  setUpNextQueue([]);
                }
                setSafety((s) => ({ ...s, blockShorts: restored.blockShorts }));
                setBatch4Prefs((prev) => {
                  const next = {
                    ...prev,
                    moodPreset: (['all', 'relax', 'focus', 'comedy', 'late_night'].includes(restored.moodPreset)
                      ? restored.moodPreset
                      : 'all') as typeof prev.moodPreset,
                  };
                  batch4PrefsRef.current = next;
                  return next;
                });
                handleSelectZoneChip(restored.activeZoneId || 'explore');
                updateBatch10Prefs({ ...batch10Prefs, activeProfile: nextProfile });
                incrementFeatureUsage('profile_switch');
              }}
              onLockNow={() => setB10Locked(true)}
              onProbeWorkerLatency={async () => {
                try {
                  await fetchApiWithEdgeFallback('/api/yt?action=health');
                } catch {
                  // recorded inside fetchApiWithEdgeFallback
                }
              }}
            />
          </>
        }
      />

      {b10Locked && hasPinConfigured(batch10Prefs) && (
        <Batch10LockOverlay
          prefs={batch10Prefs}
          onUnlocked={() => {
            b10LastActivityRef.current = Date.now();
            setB10Locked(false);
          }}
        />
      )}

      {breakOverlayMsg && (
        <Batch5BreakOverlay
          title="Take a Short Break"
          subtitle={breakOverlayMsg}
          onDismissAndClose={() => {
            setBreakOverlayMsg(null);
            setCurrentMedia(null);
          }}
          onContinue={() => {
            setBreakOverlayMsg(null);
            b5NextBreakRef.current = b5SessionSecRef.current + 600;
            if (batch5Prefs.dailyLimitMinutes > 0) {
              b5NextDailyRef.current = todayScreenTimeSec + 600;
            }
          }}
        />
      )}

      {fullScreenAiOpen && (
        <Suspense fallback={null}>
          <FullScreenAiBotModal
            open={fullScreenAiOpen}
            userKey={adminSession?.email || 'guest_local'}
            initialPrompt={fullScreenAiInitialPrompt}
            apiBase={apiBase}
            language={language}
            safety={safety}
            aiConfig={aiConfig}
            adminConfig={adminConfig}
            onClose={() => setFullScreenAiOpen(false)}
            onClearInitialPrompt={() => setFullScreenAiInitialPrompt('')}
            onUpdateAiConfig={(cfg) => setAiConfig(cfg)}
            onPlayMedia={playMedia}
            onPlayYouTubeId={(videoId, titleHint) => {
              playMedia({
                id: videoId,
                title: titleHint || `YouTube Video (${videoId})`,
                channel: 'YouTube Verified',
                durationSec: 0,
                durationText: '',
                viewsText: '',
                viewsCount: 0,
                uploadedTimestamp: 0,
                thumbnailUrl: `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`,
                source: 'YOUTUBE',
              });
            }}
            onDownloadMedia={handleDownload}
            onAddToPlaylist={handleAddToPlaylistGridItem}
          />
        </Suspense>
      )}

      {showHiddenController && (
        <div className="admin-fullpage-overlay">
          <div className="admin-fullpage-topbar">
            <div style={{ display: 'flex', alignItems: 'center', gap: 10, minWidth: 0 }}>
              {controllerUnlocked && (
                <button
                  type="button"
                  className="mini-btn admin-mobile-menu-btn"
                  aria-label="Toggle admin sidebar"
                  onClick={() => setAdminSidebarOpen((v) => !v)}
                >
                  <Menu size={15} />
                </button>
              )}
              <div style={{ minWidth: 0 }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                  <strong style={{ color: 'var(--secondary)', fontSize: 15 }}>
                    TRICK A4IF Master Admin Studio
                  </strong>
                  <span
                    style={{
                      fontSize: 10,
                      fontWeight: 700,
                      padding: '2px 8px',
                      borderRadius: 999,
                      background: 'rgba(34,211,238,0.14)',
                      border: '1px solid rgba(34,211,238,0.35)',
                      color: '#67E8F9',
                    }}
                  >
                    DEV: TRICK A4IF
                  </span>
                </div>
                <div className="card-meta">
                  {adminConfig.isSyncedFromFirebase ? 'Firebase Cloud Synced' : 'Local Cache'} •{' '}
                  {controllerUnlocked && adminSession?.emailVerified
                    ? `Master Admin (${adminSession.email})`
                    : 'LOCKED — Master Admin Only'}
                </div>
              </div>
            </div>
            <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              {controllerUnlocked && adminSession?.emailVerified && (
                <>
                  <button
                    type="button"
                    className="mini-btn"
                    onClick={() => {
                      setAdminSidebarOpen(false);
                      setShowHiddenController(false);
                    }}
                  >
                    YouTube
                  </button>
                  <button
                    type="button"
                    data-testid="admin-topbar-logout-btn"
                    className="mini-btn"
                    style={{
                      background: 'rgba(239,68,68,0.18)',
                      borderColor: 'rgba(248,113,113,0.55)',
                      color: '#FCA5A5',
                      fontWeight: 700,
                    }}
                    onClick={async () => {
                      await signOutMasterAdmin();
                      setAdminSession(null);
                      setControllerUnlocked(false);
                      setAdminSidebarOpen(false);
                      setControllerStatus('Signed out cleanly. Admin Studio locked.');
                    }}
                  >
                    Logout
                  </button>
                </>
              )}
              <button
                type="button"
                className="mini-btn"
                aria-label="Minimize Admin Studio"
                onClick={() => {
                  setAdminSidebarOpen(false);
                  setShowHiddenController(false);
                }}
              >
                <X size={14} /> Close
              </button>
            </div>
          </div>

          <div className="admin-fullpage-body">
            {!controllerUnlocked ? (
              <div
                style={{
                  flex: 1,
                  display: 'flex',
                  alignItems: 'flex-start',
                  justifyContent: 'center',
                  padding: '12px 14px 36px',
                  overflowY: 'auto',
                  WebkitOverflowScrolling: 'touch',
                }}
              >
                <div
                  style={{
                    width: 'min(480px, 96vw)',
                    background: 'var(--surface)',
                    border: '1px solid var(--secondary)',
                    borderRadius: 18,
                    padding: 16,
                    display: 'flex',
                    flexDirection: 'column',
                    gap: 10,
                  }}
                >
                <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                  <button
                    className="icon-btn primary"
                    style={{ flex: 1, minHeight: 48, justifyContent: 'center' }}
                    disabled={isPublishingAdmin}
                    onClick={async () => {
                      setIsPublishingAdmin(true);
                      setControllerStatus('');
                      try {
                        const session = await signInMasterAdminWithGoogle(apiBase);
                        setWebBanStatus(null);
                        setAdminSession(session);
                        setControllerUnlocked(true);
                        setActivationState({
                          status: 'allowed',
                          reason: 'ADMIN_VERIFIED',
                          code: '',
                          expiresAtMs: 0,
                        });
                        setControllerStatus(
                          `Verified Master Admin Google Sign-In (${session.email}).`,
                        );
                      } catch (err) {
                        setControllerStatus(
                          err instanceof Error ? err.message : 'Google Sign-In failed or cancelled.',
                        );
                      } finally {
                        setIsPublishingAdmin(false);
                      }
                    }}
                  >
                    {isPublishingAdmin
                      ? 'Verifying Admin Account…'
                      : 'Sign In with Google (Master Admin)'}
                  </button>
                  <button
                    className="icon-btn"
                    style={{ minHeight: 48 }}
                    disabled={isSyncingAdmin}
                    onClick={() => syncAdminFromFirebase(true)}
                  >
                    <RefreshCw size={14} /> {isSyncingAdmin ? 'Syncing…' : 'Sync'}
                  </button>
                </div>

                {controllerStatus && (
                  <div
                    role="alert"
                    style={{
                      padding: '8px 10px',
                      borderRadius: 10,
                      background: 'rgba(239,68,68,0.14)',
                      border: '1px solid rgba(239,68,68,0.35)',
                      color: '#fecaca',
                      fontSize: 12,
                    }}
                  >
                    {controllerStatus}
                  </div>
                )}

                <button
                  type="button"
                  className="mini-btn"
                  style={{ alignSelf: 'flex-start', minHeight: 40 }}
                  disabled={isPublishingAdmin}
                  onClick={() => {
                    setIsPublishingAdmin(true);
                    setControllerStatus('Opening full-page Google Sign-In…');
                    void signInMasterAdminWithGoogleRedirect().catch((err) => {
                      setControllerStatus(
                        err instanceof Error ? err.message : 'Redirecting to Google Sign-In…',
                      );
                    });
                  }}
                >
                  Full-Page Google Sign-In (Best for Mobile)
                </button>

                <div
                  style={{
                    padding: 10,
                    borderRadius: 10,
                    background: 'var(--surface-2)',
                    border: '1px solid var(--border)',
                    fontSize: 12,
                    color: 'var(--muted)',
                  }}
                >
                  TRICK A4IF Master Admin Lock: Only a verified Google account authorized by server-side security rules can access this panel. Every login attempt (IP, device &amp; email) is audited.
                </div>

                <button
                  type="button"
                  className="mini-btn"
                  style={{ alignSelf: 'flex-start' }}
                  onClick={() => setShowEmailAdminAuth((v) => !v)}
                >
                  {showEmailAdminAuth
                    ? 'Hide Email / Password Login'
                    : 'Use Email / Password (Firebase Auth)'}
                </button>

                {showEmailAdminAuth && (
                  <div
                    style={{
                      display: 'flex',
                      flexDirection: 'column',
                      gap: 8,
                      padding: 10,
                      borderRadius: 10,
                      border: '1px solid var(--border)',
                      background: 'var(--surface-2)',
                    }}
                  >
                    <div className="card-meta" style={{ fontSize: 11 }}>
                      Sign in only with an authorized Admin Email &amp; Password created directly in Firebase Authentication. Public account creation is disabled.
                    </div>
                    <input
                      className="text-input"
                      type="email"
                      autoComplete="email"
                      placeholder="Authorized Firebase Admin email…"
                      value={adminEmailInput}
                      onChange={(e) => setAdminEmailInput(e.target.value)}
                    />
                    <input
                      className="text-input"
                      type="password"
                      autoComplete="current-password"
                      placeholder="Firebase Admin password…"
                      value={adminPasswordInput}
                      onChange={(e) => setAdminPasswordInput(e.target.value)}
                    />
                    <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                      <button
                        type="button"
                        className="icon-btn primary"
                        style={{ flex: 1, justifyContent: 'center' }}
                        disabled={isPublishingAdmin}
                        onClick={async () => {
                          setIsPublishingAdmin(true);
                          try {
                            const session = await signInMasterAdminWithEmail(
                              adminEmailInput,
                              adminPasswordInput,
                              apiBase,
                            );
                            setWebBanStatus(null);
                            setAdminSession(session);
                            setControllerUnlocked(true);
                            setActivationState({
                              status: 'allowed',
                              reason: 'ADMIN_VERIFIED',
                              code: '',
                              expiresAtMs: 0,
                            });
                            setAdminPasswordInput('');
                            setControllerStatus(`Verified Firebase Master Admin (${session.email}).`);
                          } catch (err) {
                            setControllerStatus(
                              err instanceof Error
                                ? err.message
                                : 'Firebase email authentication failed.',
                            );
                          } finally {
                            setIsPublishingAdmin(false);
                          }
                        }}
                      >
                        {isPublishingAdmin ? 'Authenticating…' : 'Sign In with Email'}
                      </button>
                    </div>
                  </div>
                )}
                {controllerStatus && <div className="card-meta">{controllerStatus}</div>}
                </div>
              </div>
            ) : (
              <>
                <div
                  className={`admin-sidebar-backdrop ${adminSidebarOpen ? 'open' : ''}`}
                  onClick={() => setAdminSidebarOpen(false)}
                />
                <aside className={`admin-sidebar ${adminSidebarOpen ? 'open' : ''}`}>
                  {(
                    [
                      ['health', 'Health & Mirrors', <Activity key="ic" size={15} />],
                      ['ai', 'TRICK A4IF Assistant', <Zap key="ic" size={15} />],
                      ['platforms', 'Platforms (Web/APK/EXE)', <Layers key="ic" size={15} />],
                      ['backups', 'Backups & Restore', <CloudUpload key="ic" size={15} />],
                      ['brand', 'Brand & Look', <Palette key="ic" size={15} />],
                      ['features', 'Features & Modes', <Sliders key="ic" size={15} />],
                      ['push', 'Push & Releases', <Megaphone key="ic" size={15} />],
                      ['access', 'Security Logs & Bans', <ShieldCheck key="ic" size={15} />],
                      ['security', 'Advanced', <HardDrive key="ic" size={15} />],
                    ] as const
                  ).map(([id, label, icon]) => (
                    <button
                      key={id}
                      type="button"
                      className={`admin-nav-btn ${controllerTab === id ? 'active' : ''}`}
                      onClick={() => {
                        setControllerTab(id);
                        setAdminSidebarOpen(false);
                      }}
                    >
                      {icon}
                      <span>{label}</span>
                    </button>
                  ))}

                  <div
                    style={{
                      marginTop: 'auto',
                      padding: '10px 8px 4px',
                      borderTop: '1px solid rgba(255,255,255,0.08)',
                      display: 'flex',
                      flexDirection: 'column',
                      gap: 8,
                    }}
                  >
                    <button
                      type="button"
                      data-testid="admin-sidebar-logout-btn"
                      className="admin-nav-btn"
                      style={{
                        background: 'rgba(239,68,68,0.16)',
                        border: '1px solid rgba(248,113,113,0.45)',
                        color: '#FCA5A5',
                        fontWeight: 700,
                        justifyContent: 'center',
                      }}
                      onClick={async () => {
                        await signOutMasterAdmin();
                        setAdminSession(null);
                        setControllerUnlocked(false);
                        setAdminSidebarOpen(false);
                        setControllerStatus('Signed out cleanly. Admin Studio locked.');
                      }}
                    >
                      <span>Logout Admin Session</span>
                    </button>
                    <div style={{ fontSize: 11, color: '#64748B' }}>
                      Powered by <strong style={{ color: '#E2E8F0' }}>TRICK A4IF</strong>
                    </div>
                  </div>
                </aside>

                <div className="admin-main-stage">
                  {/* Live KPI Overview Strip */}
                  <div className="admin-kpi-grid">
                    <div className="admin-kpi-card">
                      <span style={{ fontSize: 10, color: '#94A3B8', textTransform: 'uppercase' }}>
                        Cloud Sync
                      </span>
                      <strong style={{ fontSize: 14, color: adminConfig.isSyncedFromFirebase ? '#4ADE80' : '#FBBF24' }}>
                        {adminConfig.isSyncedFromFirebase ? 'Firestore Live' : 'Local Draft'}
                      </strong>
                    </div>
                    <div className="admin-kpi-card">
                      <span style={{ fontSize: 10, color: '#94A3B8', textTransform: 'uppercase' }}>
                        Platforms Online
                      </span>
                      <strong style={{ fontSize: 14, color: '#22D3EE' }}>
                        {[
                          normalizePlatformControls(adminConfig.platformControls).web.enabled ? 'Web' : null,
                          normalizePlatformControls(adminConfig.platformControls).androidApk.enabled ? 'APK' : null,
                          normalizePlatformControls(adminConfig.platformControls).windowsExe.enabled ? 'EXE' : null,
                        ]
                          .filter(Boolean)
                          .join(' • ') || 'All Paused'}
                      </strong>
                    </div>
                    <div className="admin-kpi-card">
                      <span style={{ fontSize: 10, color: '#94A3B8', textTransform: 'uppercase' }}>
                        Security Bans
                      </span>
                      <strong style={{ fontSize: 14, color: '#F87171' }}>
                        {adminBanRecords.filter((b) => b.active).length} Active
                      </strong>
                    </div>
                    <div className="admin-kpi-card">
                      <span style={{ fontSize: 10, color: '#94A3B8', textTransform: 'uppercase' }}>
                        Auth Audit Logs
                      </span>
                      <strong style={{ fontSize: 14, color: '#C084FC' }}>
                        {adminLoginLogs.length} Events
                      </strong>
                    </div>
                  </div>

                  {controllerStatus && (
                    <div
                      style={{
                        padding: '9px 12px',
                        borderRadius: 12,
                        background: 'rgba(34,211,238,0.1)',
                        border: '1px solid rgba(34,211,238,0.28)',
                        color: '#E2E8F0',
                        fontSize: 12,
                      }}
                    >
                      {controllerStatus}
                    </div>
                  )}

                  <div className="admin-section-card">
                    <ErrorBoundary title="Admin Panel Safe Recovery">
                    <Suspense
                      fallback={
                        <div style={{ padding: 18, color: '#94A3B8', fontSize: 13 }}>
                          Loading admin module...
                        </div>
                      }
                    >
                      {controllerTab === 'health' && (
                        <AdminHealthPanel
                          apiBase={effectiveApiBase}
                          cloudflareConfig={cloudflareConfig}
                          firebaseSynced={adminConfig.isSyncedFromFirebase}
                          failedDownloadsCount={
                            downloadQueue.filter((t) => t.status === 'FAILED').length
                          }
                          stalledDownloadsCount={
                            downloadQueue.filter(
                              (t) =>
                                t.status === 'DOWNLOADING' &&
                                !activeDownloadTasksRef.current.has(t.taskId),
                            ).length
                          }
                          onRecoverStalledDownloads={() => {
                            let recovered = 0;
                            const nextQueue = downloadQueueRef.current.map((t) => {
                              const isStalled =
                                t.status === 'DOWNLOADING' &&
                                !activeDownloadTasksRef.current.has(t.taskId);
                              if (t.status === 'FAILED' || isStalled) {
                                recovered += 1;
                                return {
                                  ...t,
                                  status: 'QUEUED' as const,
                                  statusMessage: 'Auto-recovered — queued…',
                                };
                              }
                              return t;
                            });
                            if (recovered > 0) {
                              downloadQueueRef.current = nextQueue;
                              setDownloadQueue(nextQueue);
                              pumpDownloadQueue();
                            }
                            return recovered;
                          }}
                          onRefreshFirebaseConfig={async () => {
                            await syncAdminFromFirebase(false);
                            return true;
                          }}
                          onStatusMessage={(msg) => setControllerStatus(msg)}
                          onCloudflareConfigChange={(cfg) => {
                            setCloudflareConfig(cfg);
                            updateAdminConfig((prev) => ({
                              ...prev,
                              cloudflareWorkerUrl: cfg.workerUrl,
                              cloudflareEnabled: cfg.enabled,
                              cloudflareBackupWorkerUrls: cfg.backupWorkerUrls ?? [],
                            }));
                            const total = (cfg.workerUrl ? 1 : 0) + (cfg.backupWorkerUrls?.length ?? 0);
                            setControllerStatus(
                              cfg.enabled && total > 0
                                ? `Cloudflare Edge Pool ready (${total} worker${total > 1 ? 's' : ''}). Click Publish to sync Android & Web.`
                                : 'Cloudflare Edge Relay updated in draft.',
                            );
                          }}
                        />
                      )}

                      {controllerTab === 'ai' && (
                        <AdminAiSupportPanel
                          apiBase={apiBase}
                          draft={adminConfig}
                          loginAttempts={adminLoginLogs}
                          bannedClients={adminBanRecords}
                          onApplyDraftPatch={(patch, statusNote) => {
                            updateAdminConfig((prev) => ({ ...prev, ...patch }));
                            setControllerStatus(statusNote);
                          }}
                        />
                      )}

                      {controllerTab === 'platforms' && (
                        <AdminPlatformsPanel
                          draft={adminConfig}
                          onUpdatePlatform={(platformKey, patch) => {
                            updateAdminConfig((prev) => {
                              const current = normalizePlatformControls(prev.platformControls);
                              return {
                                ...prev,
                                platformControls: {
                                  ...current,
                                  [platformKey]: {
                                    ...current[platformKey],
                                    ...patch,
                                  },
                                },
                              };
                            });
                          }}
                        />
                      )}

                      {controllerTab === 'backups' && (
                        <AdminBackupsPanel
                          draft={adminConfig}
                          isDesktopApp={Boolean(window.venomElectron?.isDesktopApp)}
                          onRestoreDraft={(restored, sourceLabel) => {
                            updateAdminConfig(() => restored);
                            setControllerStatus(
                              `Restored "${sourceLabel}" into draft. Click Publish All Changes to deploy live.`,
                            );
                          }}
                        />
                      )}

                      {controllerTab === 'access' && (
                        <AdminAccessPanel
                          apiBase={apiBase}
                          adminConfig={adminConfig}
                          adminSession={adminSession}
                          onAdminSessionChange={(session) => {
                            setAdminSession(session);
                            if (!session?.emailVerified) setControllerUnlocked(false);
                          }}
                          onUpdateAdminConfig={updateAdminConfig}
                          onStatus={setControllerStatus}
                          onBanListChanged={() => setBanCheckVersion((v) => v + 1)}
                        />
                      )}
                    </Suspense>
                    </ErrorBoundary>

                {controllerTab === 'brand' && (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                    <div className="admin-logo-preview-card">
                      {activeLogoSrc ? (
                        <img
                          src={activeLogoSrc}
                          alt="Custom App Logo Preview"
                          className="brand-logo-img"
                          style={{ width: 48, height: 48, borderRadius: 12 }}
                        />
                      ) : (
                        <div
                          className="brand-logo-img"
                          style={{
                            width: 48,
                            height: 48,
                            borderRadius: 12,
                            display: 'flex',
                            alignItems: 'center',
                            justifyContent: 'center',
                            fontWeight: 800,
                            color: brandAccentColor,
                          }}
                        >
                          A4
                        </div>
                      )}
                      <div style={{ minWidth: 0, flex: 1 }}>
                        <div style={{ fontSize: 14, fontWeight: 700, color: brandAccentColor }}>
                          {adminConfig.appDisplayName}
                        </div>
                        <div className="card-meta">{adminConfig.promoTeamName}</div>
                      </div>
                    </div>

                    <div>
                      <div className="card-meta" style={{ marginBottom: 6 }}>
                        Custom App Logo (Upload Image or Cloud HTTPS URL)
                      </div>
                      <input
                        ref={customLogoInputRef}
                        type="file"
                        accept="image/png,image/jpeg,image/webp,image/svg+xml"
                        hidden
                        onChange={async (e) => {
                          const file = e.target.files?.[0];
                          e.target.value = '';
                          if (!file) return;
                          try {
                            const dataUrl = await resizeLogoFileToDataUrl(file);
                            updateAdminConfig((prev) => ({ ...prev, customLogoDataUrl: dataUrl }));
                            setControllerStatus(
                              'Custom app logo uploaded & applied to header, drawer & favicon!',
                            );
                          } catch (err) {
                            setControllerStatus(
                              err instanceof Error ? err.message : 'Could not process logo image.',
                            );
                          }
                        }}
                      />
                      <div style={{ display: 'flex', gap: 6, marginBottom: 6 }}>
                        <button
                          className="icon-btn primary"
                          style={{ flex: 1, justifyContent: 'center' }}
                          onClick={() => customLogoInputRef.current?.click()}
                        >
                          <ImagePlus size={14} /> Upload Custom Logo
                        </button>
                        <button
                          className="icon-btn"
                          title="Clear custom logo"
                          onClick={() => {
                            updateAdminConfig((prev) => ({
                              ...prev,
                              customLogoDataUrl: '',
                              customLogoUrl: '',
                            }));
                            setControllerStatus('Cleared custom logo; reverted to preset.');
                          }}
                        >
                          <Trash2 size={14} />
                        </button>
                      </div>
                      <input
                        className="field"
                        value={adminConfig.customLogoUrl}
                        placeholder="Remote Custom Logo URL"
                        onChange={(e) =>
                          updateAdminConfig((prev) => ({ ...prev, customLogoUrl: e.target.value }))
                        }
                      />
                    </div>

                    <div>
                      <div className="card-meta" style={{ marginBottom: 6 }}>
                        Logo Style Presets
                      </div>
                      <div className="chip-row">
                        {(
                          [
                            ['default', 'Crimson Classic'],
                            ['cyber_cyan', 'Cyber Cyan'],
                            ['stealth_gold', 'Stealth Gold'],
                            ['matrix_green', 'Matrix Green'],
                          ] as Array<[LogoStyleId, string]>
                        ).map(([id, label]) => (
                          <button
                            key={id}
                            className={`chip ${
                              adminConfig.activeLogoId === id ? 'secondary-selected' : ''
                            }`}
                            onClick={() => {
                              updateAdminConfig((prev) => ({ ...prev, activeLogoId: id }));
                              setControllerStatus(`Applied logo preset: ${label}`);
                            }}
                          >
                            {label}
                          </button>
                        ))}
                      </div>
                    </div>

                    <div>
                      <div className="card-meta" style={{ marginBottom: 6 }}>
                        Brand Accent Color
                      </div>
                      <div className="accent-swatch-row">
                        {ACCENT_COLOR_PRESETS.map(({ hex, label }) => (
                          <button
                            key={hex}
                            type="button"
                            title={`${label} (${hex})`}
                            className={`accent-swatch-btn ${
                              adminConfig.accentColorHex.toUpperCase() === hex ? 'selected' : ''
                            }`}
                            style={{ background: hex }}
                            onClick={() =>
                              updateAdminConfig((prev) => ({ ...prev, accentColorHex: hex }))
                            }
                          />
                        ))}
                        <input
                          type="color"
                          aria-label="Pick custom brand accent color"
                          value={
                            /^#[0-9A-Fa-f]{6}$/.test(adminConfig.accentColorHex)
                              ? adminConfig.accentColorHex
                              : '#ff2e55'
                          }
                          onChange={(e) =>
                            updateAdminConfig((prev) => ({
                              ...prev,
                              accentColorHex: e.target.value.toUpperCase(),
                            }))
                          }
                          style={{
                            width: 32,
                            height: 28,
                            border: 'none',
                            background: 'none',
                            cursor: 'pointer',
                          }}
                        />
                        {adminConfig.accentColorHex && (
                          <button
                            className="mini-btn"
                            onClick={() =>
                              updateAdminConfig((prev) => ({ ...prev, accentColorHex: '' }))
                            }
                          >
                            Default
                          </button>
                        )}
                      </div>
                    </div>

                    <input
                      className="field"
                      value={adminConfig.appDisplayName}
                      placeholder="App Display Name"
                      onChange={(e) =>
                        updateAdminConfig((prev) => ({ ...prev, appDisplayName: e.target.value }))
                      }
                    />
                    <input
                      className="field"
                      value={adminConfig.promoTeamName}
                      placeholder="Promo Team Name"
                      onChange={(e) =>
                        updateAdminConfig((prev) => ({ ...prev, promoTeamName: e.target.value }))
                      }
                    />
                    <ToggleSwitch
                      checked={adminConfig.showWelcomeBanner}
                      onChange={(checked) =>
                        updateAdminConfig((prev) => ({
                          ...prev,
                          showWelcomeBanner: checked,
                        }))
                      }
                      label="Show Welcome Banner"
                      compact
                    />
                    <input
                      className="field"
                      value={adminConfig.welcomeMessage}
                      placeholder="Welcome banner message"
                      onChange={(e) =>
                        updateAdminConfig((prev) => ({ ...prev, welcomeMessage: e.target.value }))
                      }
                    />
                  </div>
                )}

                {controllerTab === 'features' && (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                    <div className="card-meta">
                      Hide or show any feature immediately, or apply a quick profile. Click
                      &ldquo;Publish All Changes to Firebase&rdquo; below to push globally.
                    </div>
                    <div style={{ display: 'flex', gap: 6 }}>
                      <button
                        className="mini-btn"
                        style={{ flex: 1, justifyContent: 'center' }}
                        onClick={() => {
                          updateAdminConfig((prev) => ({
                            ...prev,
                            features: { ...DEFAULT_ADMIN_FEATURES },
                          }));
                          setControllerStatus('Enabled all 15 features.');
                        }}
                      >
                        Enable All
                      </button>
                      <button
                        className="mini-btn"
                        style={{ flex: 1, justifyContent: 'center' }}
                        onClick={() => {
                          updateAdminConfig((prev) => ({
                            ...prev,
                            features: {
                              apkDownloadInDrawer: true,
                              search: true,
                              zones: true,
                              mp4Mode: true,
                              mp3Mode: true,
                              backgroundAudio: true,
                              downloads: false,
                              aiAssistant: false,
                              autoDub: false,
                              sponsorSkip: false,
                              faceBlur: false,
                              playlists: false,
                              queue: false,
                              offlineLibrary: false,
                              updateChecker: true,
                            },
                          }));
                          setControllerStatus('Applied Lite / Minimal mode.');
                        }}
                      >
                        Minimal Mode
                      </button>
                    </div>
                    <div
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: 8,
                      }}
                    >
                      <span style={{ fontSize: 13 }}>Default Playback Mode</span>
                      <div style={{ display: 'flex', gap: 6 }}>
                        <button
                          className={`mini-btn ${
                            adminConfig.defaultPlaybackMode !== 'MP3' ? 'play' : ''
                          }`}
                          onClick={() => {
                            updateAdminConfig((prev) => ({ ...prev, defaultPlaybackMode: 'MP4' }));
                            setPlaybackMode('MP4');
                          }}
                        >
                          MP4 Video
                        </button>
                        <button
                          className={`mini-btn ${
                            adminConfig.defaultPlaybackMode === 'MP3' ? 'play' : ''
                          }`}
                          onClick={() => {
                            updateAdminConfig((prev) => ({ ...prev, defaultPlaybackMode: 'MP3' }));
                            setPlaybackMode('MP3');
                          }}
                        >
                          MP3 Audio
                        </button>
                      </div>
                    </div>
                    <input
                      className="field"
                      value={adminConfig.defaultZoneId}
                      placeholder="Default Startup Zone ID"
                      onChange={(e) =>
                        updateAdminConfig((prev) => ({ ...prev, defaultZoneId: e.target.value }))
                      }
                    />
                    {ADMIN_FEATURE_LABELS.map(({ key, label }) => (
                      <ToggleSwitch
                        key={key}
                        checked={adminConfig.features[key]}
                        onChange={(checked) =>
                          updateAdminConfig((prev) => ({
                            ...prev,
                            features: { ...prev.features, [key]: checked },
                          }))
                        }
                        label={label}
                        compact
                      />
                    ))}
                  </div>
                )}

                {controllerTab === 'push' && (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                    <ToggleSwitch
                      checked={adminConfig.showCustomAnnouncement}
                      onChange={(checked) => {
                        setAnnouncementDismissed(false);
                        updateAdminConfig((prev) => ({
                          ...prev,
                          showCustomAnnouncement: checked,
                        }));
                      }}
                      label="Show Live New-Feature Announcement Banner"
                      compact
                    />
                    <input
                      className="field"
                      value={adminConfig.customAnnouncementTitle}
                      placeholder="Announcement Title"
                      onChange={(e) =>
                        updateAdminConfig((prev) => ({
                          ...prev,
                          customAnnouncementTitle: e.target.value,
                        }))
                      }
                    />
                    <input
                      className="field"
                      value={adminConfig.customAnnouncementBody}
                      placeholder="Announcement Message"
                      onChange={(e) =>
                        updateAdminConfig((prev) => ({
                          ...prev,
                          customAnnouncementBody: e.target.value,
                        }))
                      }
                    />
                    <input
                      className="field"
                      value={adminConfig.customAnnouncementUrl}
                      placeholder="Optional Action URL"
                      onChange={(e) =>
                        updateAdminConfig((prev) => ({
                          ...prev,
                          customAnnouncementUrl: e.target.value,
                        }))
                      }
                    />
                  </div>
                )}

                {controllerTab === 'security' && (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                    <ToggleSwitch
                      checked={adminConfig.logoChangeLocked}
                      onChange={(checked) =>
                        updateAdminConfig((prev) => ({
                          ...prev,
                          logoChangeLocked: checked,
                        }))
                      }
                      label="Block Logo Changes (Firebase Lock)"
                      compact
                    />
                    <ToggleSwitch
                      checked={adminConfig.maintenanceMode}
                      onChange={(checked) =>
                        updateAdminConfig((prev) => ({
                          ...prev,
                          maintenanceMode: checked,
                        }))
                      }
                      label="Maintenance Mode Lock"
                      compact
                    />
                    <input
                      className="field"
                      value={adminConfig.maintenanceMessage}
                      placeholder="Maintenance lock message"
                      onChange={(e) =>
                        updateAdminConfig((prev) => ({
                          ...prev,
                          maintenanceMessage: e.target.value,
                        }))
                      }
                    />
                    <div className="card-meta" style={{ fontSize: 12 }}>
                      Strict Firebase-only security is active: Admin access is verified exclusively through Firebase Authentication &amp; server-side Firestore rules with zero local/hardcoded passwords.
                    </div>
                    <div style={{ display: 'flex', gap: 6, marginTop: 4 }}>
                      <button
                        className="mini-btn"
                        style={{ flex: 1, justifyContent: 'center' }}
                        onClick={() => {
                          const json = exportAdminConfigJson(adminConfig);
                          if (navigator.clipboard?.writeText) {
                            void navigator.clipboard.writeText(json);
                          }
                          const blob = new Blob([json], { type: 'application/json' });
                          const url = URL.createObjectURL(blob);
                          const a = document.createElement('a');
                          a.href = url;
                          a.download = 'trick-a4if-admin-config.json';
                          a.click();
                          window.setTimeout(() => URL.revokeObjectURL(url), 4000);
                          setControllerStatus('Exported & copied Admin Config JSON!');
                        }}
                      >
                        <Copy size={12} /> Export JSON
                      </button>
                      <button
                        className="mini-btn"
                        style={{ flex: 1, justifyContent: 'center' }}
                        onClick={() => setShowAdminJsonImport((v) => !v)}
                      >
                        <Upload size={12} /> Import JSON
                      </button>
                      <button
                        className="mini-btn"
                        title="Reset admin config to factory defaults"
                        onClick={() => {
                          updateAdminConfig((prev) => ({
                            ...DEFAULT_FIREBASE_ADMIN_CONFIG,
                            adminUid: prev.adminUid,
                            adminEmail: prev.adminEmail,
                            allowedAdminEmails: [],
                            features: { ...DEFAULT_ADMIN_FEATURES },
                          }));
                          setControllerStatus('Reset admin panel to factory defaults.');
                        }}
                      >
                        <RotateCcw size={12} /> Reset
                      </button>
                    </div>
                    {showAdminJsonImport && (
                      <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                        <textarea
                          className="field"
                          rows={4}
                          placeholder="Paste exported Admin Config JSON…"
                          value={adminJsonDraft}
                          onChange={(e) => setAdminJsonDraft(e.target.value)}
                          style={{ height: 'auto', padding: 8, fontFamily: 'monospace', fontSize: 11 }}
                        />
                        <button
                          className="mini-btn play"
                          onClick={() => {
                            try {
                              const next = importAdminConfigJson(adminConfig, adminJsonDraft);
                              updateAdminConfig(() => next);
                              setAdminJsonDraft('');
                              setShowAdminJsonImport(false);
                              setControllerStatus('Imported Admin Config JSON successfully!');
                            } catch {
                              setControllerStatus('Invalid JSON format.');
                            }
                          }}
                        >
                          Apply Imported JSON
                        </button>
                      </div>
                    )}
                  </div>
                )}

                <div style={{ display: 'flex', flexDirection: 'column', gap: 6, marginTop: 4 }}>
                  <button
                    className="icon-btn primary"
                    style={{ width: '100%', justifyContent: 'center' }}
                    disabled={isPublishingAdmin}
                    onClick={async () => {
                      if (!adminSession || !adminSession.emailVerified) {
                        setControllerUnlocked(false);
                        setControllerStatus(
                          'Sign in with Google (Firebase Master Admin) to publish globally to Firebase.',
                        );
                        return;
                      }
                      setIsPublishingAdmin(true);
                      try {
                        const published = await publishAdminConfigToFirebase(
                          adminConfig,
                          adminSession,
                        );
                        setAdminConfig(published);
                        setControllerStatus(
                          'Published all features, logo & branding live to Firebase!',
                        );
                      } catch (err) {
                        setControllerStatus(
                          err instanceof Error ? err.message : 'Firebase publish failed.',
                        );
                      } finally {
                        setIsPublishingAdmin(false);
                      }
                    }}
                  >
                    {isPublishingAdmin
                      ? 'Publishing to Firebase…'
                      : adminSession?.emailVerified
                        ? `Publish All Changes to Firebase (${adminSession.email})`
                        : 'Sign In with Google (Firebase Admin) to Publish'}
                  </button>

                  <div style={{ display: 'flex', gap: 8 }}>
                    <button
                      className="mini-btn"
                      style={{ flex: 1, justifyContent: 'center' }}
                      disabled={isSyncingAdmin}
                      onClick={() => syncAdminFromFirebase(true)}
                    >
                      <RefreshCw size={12} /> {isSyncingAdmin ? 'Syncing…' : 'Pull from Firebase'}
                    </button>
                    {adminSession && (
                      <button
                        className="mini-btn"
                        onClick={async () => {
                          await signOutMasterAdmin();
                          setAdminSession(null);
                          setControllerUnlocked(false);
                          setControllerStatus('Signed out Master Admin session.');
                        }}
                      >
                        Sign Out
                      </button>
                    )}
                    <button
                      className="mini-btn"
                      onClick={() => {
                        setControllerUnlocked(false);
                        setAdminSidebarOpen(false);
                        setControllerStatus('Controller re-locked.');
                      }}
                    >
                      Lock
                    </button>
                  </div>
                </div>
                </div>
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {controllerUnlocked && adminSession?.emailVerified && !showHiddenController && (
        <button
          type="button"
          onClick={() => {
            setControllerStatus('');
            setShowHiddenController(true);
          }}
          style={{
            position: 'fixed',
            right: 16,
            bottom: 84,
            zIndex: 1200,
            display: 'inline-flex',
            alignItems: 'center',
            gap: 6,
            padding: '10px 14px',
            borderRadius: 999,
            border: '1px solid rgba(34,211,238,0.55)',
            background: 'rgba(15,23,42,0.92)',
            color: '#67E8F9',
            fontSize: 12,
            fontWeight: 700,
            cursor: 'pointer',
            boxShadow: '0 6px 20px rgba(0,0,0,0.45)',
          }}
        >
          Admin Studio
        </button>
      )}

      {addToPlaylistTarget && (
        <div
          className="drawer-backdrop"
          style={{ alignItems: 'center', justifyContent: 'center' }}
          onClick={() => setAddToPlaylistTarget(null)}
        >
          <div
            style={{
              width: 'min(360px, 92vw)',
              background: 'var(--surface)',
              border: '1px solid var(--border)',
              borderRadius: 16,
              padding: 16,
              display: 'flex',
              flexDirection: 'column',
              gap: 10,
            }}
            onClick={(e) => e.stopPropagation()}
          >
            <strong>Add to Playlist</strong>
            <div className="card-meta">{addToPlaylistTarget.title}</div>
            {playlists.map((pl) => (
              <button
                key={pl.id}
                className="icon-btn"
                onClick={() => {
                  setPlaylists((prev) =>
                    prev.map((p) =>
                      p.id === pl.id && !p.items.some((x) => x.id === addToPlaylistTarget.id)
                        ? { ...p, items: [...p.items, addToPlaylistTarget] }
                        : p,
                    ),
                  );
                  setStatusBanner(`Added to playlist "${pl.name}".`);
                  setAddToPlaylistTarget(null);
                }}
              >
                {pl.name} ({pl.items.length})
              </button>
            ))}
            <form
              onSubmit={(e) => {
                e.preventDefault();
                const name = newPlaylistDraft.trim();
                if (!name) return;
                setPlaylists((prev) => [
                  {
                    id: `pl_${Date.now()}`,
                    name: name.slice(0, 80),
                    createdAt: Date.now(),
                    items: [addToPlaylistTarget],
                  },
                  ...prev,
                ]);
                setStatusBanner(`Created "${name.slice(0, 80)}" and added video.`);
                setNewPlaylistDraft('');
                setAddToPlaylistTarget(null);
              }}
              style={{ display: 'flex', gap: 8, marginTop: 4 }}
            >
              <input
                type="text"
                className="search-input"
                value={newPlaylistDraft}
                onChange={(e) => setNewPlaylistDraft(e.target.value.slice(0, 80))}
                placeholder="New playlist name"
                aria-label="New playlist name"
                style={{ flex: 1 }}
              />
              <button
                type="submit"
                className="icon-btn primary"
                disabled={!newPlaylistDraft.trim()}
                data-testid="create-playlist-submit-btn"
              >
                <Plus size={14} /> Create
              </button>
            </form>
          </div>
        </div>
      )}

      {reportFakeTarget && (
        <Suspense fallback={null}>
          <CommunityFakeReportModal
            item={reportFakeTarget}
            appLanguage={language}
            movieVerification={movieVerifications[reportFakeTarget.id]}
            onClose={() => setReportFakeTarget(null)}
            onSubmitted={handleCommunityFakeReportSubmitted}
            onTriggerReAudit={(item) => void verifyMovieCardWeb(item, true)}
          />
        </Suspense>
      )}

      {channelPreviewTarget && (
        <ChannelQuickPreviewModal
          channelName={channelPreviewTarget}
          videos={getChannelRecentVideos(channelPreviewTarget, [
            ...rawFeed,
            ...watchHistory.map((w) => ({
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
            })),
          ])}
          onClose={() => setChannelPreviewTarget(null)}
          onPlay={(item) => playMedia(item)}
          onAddToQueue={(item) => handleAddToQueueGridItem(item)}
          onSearchFullChannel={(ch) => {
            setSearchQuery(ch);
            void runSearch(ch);
          }}
        />
      )}

      {safety.eyeWarmth > 0.01 && (
        <div className="eye-warmth-overlay" style={{ opacity: safety.eyeWarmth }} />
      )}
    </div>
  );
}
