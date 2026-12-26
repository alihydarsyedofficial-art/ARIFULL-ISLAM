export type ThemeMode = 'OLED' | 'AMOLED' | 'Cinema';
export type DownloadDestination = 'OFFLINE_APP' | 'GALLERY_FILES';
export type DownloadQuality = 'AUTO' | 'HD_720' | 'SD_360';
export type FaceBlurMode = 'OFF' | 'WOMEN_FACES' | 'MEN_FACES' | 'ALL_FACES' | 'FULL_BLUR';
export type EqPreset = 'FLAT' | 'CINEMA' | 'VOCAL' | 'BASS' | 'NIGHT';
export type MainTab = 'EXPLORE' | 'LATEST_MOVIES' | 'QUEUE' | 'OFFLINE';
export type DrawerTab = 'ZONES' | 'PLAYLISTS' | 'SAFETY' | 'PLAYBACK' | 'DOWNLOADS';
export type DurationFilter = 'ALL' | 'SHORT' | 'MEDIUM' | 'LONG';
export type SearchSortOption = 'MOST_RELEVANT' | 'LATEST_UPLOADS' | 'MOST_VIEWED';
export type MediaSource = 'YOUTUBE' | 'DIRECT_STREAM' | 'OFFLINE_LOCAL';
export type PlaybackMode = 'MP4' | 'MP3';
export type AiProvider = 'GEMINI' | 'CLAUDE' | 'OPENAI' | 'CUSTOM';
export type AppLanguage = 'en' | 'bn' | 'hi' | 'ur';
export type CountryFilter = 'ALL' | 'BD' | 'IN';
export type DubVoiceGender = 'auto' | 'male' | 'female';
export type VideoQualityMode = 'AUTO_SMART' | 'P1080' | 'P720' | 'P480' | 'P360';

export interface SponsorSegment {
  startSec: number;
  endSec: number;
  category: string;
}

export interface StreamCandidate {
  url: string;
  mimeType: string;
  container?: OfflineMediaRecord['container'];
  extension?: string;
  isAudioOnly?: boolean;
  heightPx?: number;
  qualityLabel?: string;
  bitrate?: number;
  uaKey?: string;
}

export interface BackgroundPlaybackState {
  isActive: boolean;
  isPlaying: boolean;
  isPreparing: boolean;
  autoplayBlocked?: boolean;
  playbackEngine?: 'direct' | 'embed';
  mediaId?: string;
  title: string;
  channel: string;
  error: string | null;
  currentTimeSec?: number;
  durationSec?: number;
}

export type DubbingLangCode = 'off' | 'bn' | 'hi' | 'en' | 'ur' | 'ar' | 'es';

export interface DubbingLanguageOption {
  code: DubbingLangCode;
  label: string;
  shortLabel: string;
  bcp47: string;
}

export const DUBBING_LANGUAGES: DubbingLanguageOption[] = [
  { code: 'off', label: 'Off', shortLabel: 'Off', bcp47: '' },
  { code: 'bn', label: 'বাংলা (Bangla)', shortLabel: 'বাংলা', bcp47: 'bn-BD' },
  { code: 'hi', label: 'हिन्दी (Hindi)', shortLabel: 'हिन्दी', bcp47: 'hi-IN' },
  { code: 'en', label: 'English', shortLabel: 'EN', bcp47: 'en-US' },
  { code: 'ur', label: 'اردو (Urdu)', shortLabel: 'اردو', bcp47: 'ur-PK' },
  { code: 'ar', label: 'العربية (Arabic)', shortLabel: 'AR', bcp47: 'ar-SA' },
  { code: 'es', label: 'Español', shortLabel: 'ES', bcp47: 'es-ES' },
];

export interface MediaItem {
  id: string;
  title: string;
  channel: string;
  thumbnailUrl: string;
  durationSec: number;
  durationText: string;
  viewsText: string;
  viewsCount: number;
  uploadedTimestamp: number;
  source: MediaSource;
  streamUrl?: string;
  audioUrl?: string;
  mimeType?: string;
  blobUrl?: string;
  startSec?: number;
  streamCandidates?: StreamCandidate[];
  isShort?: boolean;
  isVerified?: boolean;
  isVerifiedChannel?: boolean;
  isOfficialChannel?: boolean;
  authorityScore?: number;
  authenticityScore?: number;
  possibleFakeMismatch?: boolean;
  category?: string;
}

export interface OfflineMediaRecord {
  id: string;
  title: string;
  channel: string;
  mimeType: string;
  container?: 'mp4' | 'mp3' | 'aac' | 'webm' | 'ogg' | 'mpeg_ts' | 'unknown';
  extension?: string;
  sizeBytes: number;
  thumbnailUrl: string;
  createdAt: number;
  blob: Blob;
}

export type DownloadTaskStatus =
  | 'QUEUED'
  | 'DOWNLOADING'
  | 'PAUSED'
  | 'COMPLETED'
  | 'FAILED'
  | 'CANCELLED';

export interface DownloadQueueTask {
  taskId: string;
  item: MediaItem;
  format: 'mp4' | 'mp3';
  qualityLabel: string;
  qualityOverride?: DownloadQuality;
  destinationOverride?: DownloadDestination;
  status: DownloadTaskStatus;
  progressPercent: number;
  downloadedBytes: number;
  totalBytes: number;
  speedBytesPerSec: number;
  statusMessage: string;
  completedMedia?: MediaItem | null;
  createdAtMs: number;
}

export interface WatchHistoryEntry {
  id: string;
  title: string;
  channel: string;
  thumbnailUrl: string;
  durationSec: number;
  durationText: string;
  viewsText: string;
  source: MediaSource;
  watchedAtMs: number;
}

export interface PlaylistModel {
  id: string;
  name: string;
  createdAt: number;
  items: MediaItem[];
}

export interface DubbedCue {
  startSec: number;
  endSec: number;
  dubbedText: string;
  originalText?: string;
  speakerGender?: 'male' | 'female';
}

export interface AutoDubState {
  lang: DubbingLangCode;
  isLoading: boolean;
  isSyncedCaptions: boolean;
  cues: DubbedCue[];
  muteOriginal: boolean;
  showSubtitles: boolean;
  voiceEnabled: boolean;
  voiceGender: DubVoiceGender;
  voiceSpeed: number;
  statusText: string;
  errorText: string;
}

export interface VideoSummaryTimestamp {
  timeSec: number;
  timeLabel: string;
  text: string;
}

export interface VideoSummaryResult {
  overview: string;
  timestamps: VideoSummaryTimestamp[];
  techSteps: string[];
  rawText: string;
  provider?: string;
  model?: string;
}

export type MovieVerifyVerdict = 'UNKNOWN' | 'VERIFIED_REAL' | 'NON_VERIFIED_FAKE';

export type ChannelTrustStatus =
  | 'TRUSTED_OFFICIAL'
  | 'NEUTRAL'
  | 'SUSPICIOUS'
  | 'FAKE_UPLOADER_CHANNEL';

export interface ChannelReputation {
  channelKey: string;
  channelName: string;
  channelId?: string;
  status: ChannelTrustStatus;
  fakeVideoCount: number;
  verifiedVideoCount: number;
  recentSuspiciousTitlesCount: number;
  recentSampleSize?: number;
  communityReportCount?: number;
  reason: string;
  auditedAt: number;
  expiresAt: number;
}

export type CommunityFakeReasonCode =
  | 'HERO_THUMBNAIL_MISMATCH'
  | 'DIFFERENT_MOVIE_INSIDE'
  | 'OLD_REUPLOAD'
  | 'CUT_OR_FAKE_CLIP'
  | 'CLICKBAIT_TITLE';

export interface ViewerComment {
  author: string;
  text: string;
  likesText?: string;
  publishedText?: string;
  flagsFake?: boolean;
  flagsReal?: boolean;
}

export interface MovieVerificationResult {
  videoId: string;
  verdict: MovieVerifyVerdict;
  detectedRealTitle: string;
  uploadedTitle: string;
  fakeTitleDetected: boolean;
  thumbnailVsVideoMismatch?: boolean;
  heroMismatchDetected?: boolean;
  isNonMovieBlogOrVlog?: boolean;
  inVideoFramesChecked?: number;
  videoCategory?: string;
  channelId?: string;
  channelReputation?: ChannelReputation;
  verifiedAt?: number;
  expiresAt?: number;
  thumbnailMatchSummary: string;
  commentSummary: string;
  webCrossCheckSummary: string;
  confidencePercent: number;
  fakeCommentCount: number;
  realCommentCount: number;
  comments: ViewerComment[];
  communityFakeReports?: number;
  communityFlagged?: boolean;
  fromCloudCache?: boolean;
  providerLabel?: string;
  error?: string;
}

export type AudienceVerdict = 'Popular' | 'Mixed' | 'Avoid';

export interface SentimentDistribution {
  positive: number;
  neutral: number;
  negative: number;
}

export interface CommentSentimentAnalysis {
  videoId: string;
  audienceVerdict: AudienceVerdict;
  sentimentSummary: string;
  recurringFeedback: string[];
  commentCount: number;
  positiveCount: number;
  neutralCount: number;
  negativeCount: number;
  sentimentDistribution: SentimentDistribution;
  providerLabel?: string;
}

export interface SafetySettings {
  safe18Plus: boolean;
  kidsZone: boolean;
  islamicMode: boolean;
  pinHash: string | null;
  isLocked: boolean;
  themeMode: ThemeMode;
  sleepGuard: boolean;
  eyeWarmth: number;
  noiseFilter: boolean;
  eqPreset: EqPreset;
  audioBoost: number;
  hdClarity: boolean;
  playbackSpeed: number;
  abLoopA: number | null;
  abLoopB: number | null;
  downloadDestination: DownloadDestination;
  downloadQuality: DownloadQuality;
  autoSponsorSkip: boolean;
  autoQueue: boolean;
  faceBlurMode: FaceBlurMode;
  blockShorts: boolean;
  blockFakeVideos?: boolean;
  blockTrailers?: boolean;
  blockRoasting?: boolean;
  blockExplainClickbait?: boolean;
  videoQualityMode?: VideoQualityMode;
  autoRecoverResolution?: boolean;
  isResolutionLocked?: boolean;
  bilingualCaptions: boolean;
  priorityChannels: string[];
  lockedCategoryId: string;
  verifiedOnly: boolean;
  countryFilter: CountryFilter;
  dubVoiceGender: DubVoiceGender;
  dubVoiceSpeed: number;
  showTopBarLogo?: boolean;
  subscribedChannels?: string[];
}

export interface AiConfig {
  name: string;
  provider: AiProvider;
  model: string;
  apiKey: string;
  customEndpoint: string;
}

export interface AiChatMessage {
  id: string;
  isUser: boolean;
  text: string;
  candidates: MediaItem[];
  attachmentLabel?: string;
  attachmentType?: 'photo' | 'video';
  providerBadge?: string;
  timestampMs?: number;
}

export interface AppUpdateManifest {
  appName: string;
  version: string;
  versionCode: number;
  releaseDate: string;
  mandatory: boolean;
  releaseNotes: string[];
  apkUrl: string | null;
  exeUrl: string | null;
  exePortableUrl: string | null;
  releasesPageUrl: string | null;
}

export interface AppUpdateState {
  currentVersion: string;
  currentVersionCode: number;
  isChecking: boolean;
  isUpdateAvailable: boolean;
  manifest: AppUpdateManifest | null;
  statusMessage: string | null;
  errorMessage: string | null;
  bannerDismissed: boolean;
  lastCheckedAtMs: number | null;
  checkSource: 'cold-start' | 'periodic' | 'manual' | null;
}

export interface ElectronDownloadProgressEvent {
  downloadId: string;
  stage: 'verifying' | 'downloading' | 'saving';
  filename: string;
  format?: 'mp4' | 'mp3';
  percent: number | null;
  receivedBytes: number;
  totalBytes: number;
  chunkIndex: number;
  totalChunks: number;
  speedBytesPerSec: number;
  contentType?: string;
}

export interface VenomElectronBridge {
  apiBaseUrl: string;
  platform?: string;
  isDesktopApp?: boolean;
  probeInstaller?: (options: {
    apiBaseUrl?: string;
    type?: 'apk' | 'exe' | 'exe-portable';
    rawUrl?: string;
  }) => Promise<{
    ok: boolean;
    available: boolean;
    busy: boolean;
    status: 'available' | 'busy' | 'unavailable';
    statusCode: number;
    type: 'apk' | 'exe' | 'exe-portable';
    filename: string;
    contentLength: number | null;
    signedRef: string | null;
    proxyPath: string;
    error: string | null;
  }>;
  probeAndDownloadInstaller?: (options: {
    downloadId?: string;
    apiBaseUrl?: string;
    type?: 'apk' | 'exe' | 'exe-portable';
    rawUrl?: string;
    preverifiedAvailability?: Record<string, unknown> | null;
    revealInFolder?: boolean;
  }) => Promise<{
    ok: boolean;
    started: boolean;
    status: 'available' | 'busy' | 'unavailable';
    filename?: string;
    path?: string;
    sizeBytes?: number;
    verifiedMagic?: boolean;
    error?: string | null;
  }>;
  downloadChunkedMedia?: (options: {
    downloadId?: string;
    apiBaseUrl?: string;
    proxyUrl: string;
    format: 'mp4' | 'mp3';
    candidateMime?: string;
    filename?: string;
    allowMuxedAudioFallback?: boolean;
  }) => Promise<{
    ok: boolean;
    path?: string;
    filename?: string;
    mimeType?: string;
    extension?: string;
    container?: string;
    sizeBytes?: number;
    chunksReceived?: number;
    error?: string | null;
  }>;
  cancelDownload?: (downloadId: string) => Promise<boolean>;
  onDownloadProgress?: (listener: (event: ElectronDownloadProgressEvent) => void) => () => void;
  saveOfflineFile: (
    filename: string,
    bytes: Uint8Array,
  ) => Promise<{ ok: boolean; path?: string; filename?: string; bytesWritten?: number }>;
  toggleMiniAlwaysOnTop: (enabled: boolean) => Promise<boolean>;
  setAudioKeepAwake?: (enabled: boolean) => Promise<boolean>;
  openOfflineFolder: () => Promise<void>;
  setMinimizeToTray?: (enabled: boolean) => Promise<boolean>;
  checkAppUpdate?: (manifestUrl?: string) => Promise<{
    ok: boolean;
    currentVersion: string;
    latestVersion?: string;
    updateAvailable: boolean;
    downloadUrl?: string;
    notes?: string;
    error?: string;
  }>;
  onMediaShortcut?: (listener: (payload: { action: string }) => void) => () => void;
}

declare global {
  interface Window {
    venomElectron?: VenomElectronBridge;
    YT?: {
      Player: new (el: HTMLElement, config: Record<string, unknown>) => {
        getCurrentTime?: () => number;
        seekTo?: (sec: number, allowSeekAhead: boolean) => void;
        setPlaybackRate?: (rate: number) => void;
        setPlaybackQuality?: (suggestedQuality: string) => void;
        setPlaybackQualityRange?: (minQuality: string, maxQuality: string) => void;
        setVolume?: (vol: number) => void;
        mute?: () => void;
        unMute?: () => void;
        playVideo?: () => void;
        pauseVideo?: () => void;
        getDuration?: () => number;
        getPlayerState?: () => number;
        getIframe?: () => HTMLIFrameElement | null;
        destroy?: () => void;
      };
    };
    onYouTubeIframeAPIReady?: () => void;
  }
}
