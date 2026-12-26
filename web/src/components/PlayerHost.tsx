import React, { useEffect, useMemo, useRef, useState } from 'react';
import Hls from 'hls.js';
import {
  Bell,
  BellRing,
  Check,
  ChevronDown,
  ChevronUp,
  Download,
  EyeOff,
  FastForward,
  FileText,
  Film,
  Headphones,
  Languages,
  Lock,
  Moon,
  Music,
  Pause,
  PictureInPicture2,
  Play,
  RefreshCw,
  Repeat,
  RotateCcw,
  RotateCw,
  Share2,
  SkipForward,
  Subtitles,
  Volume2,
  VolumeX,
  X,
} from 'lucide-react';
import {
  DUBBING_LANGUAGES,
  type AppLanguage,
  type AutoDubState,
  type BackgroundPlaybackState,
  type DubVoiceGender,
  type DubbingLangCode,
  type MediaItem,
  type MovieVerificationResult,
  type PlaybackMode,
  type SafetySettings,
  type SponsorSegment,
  type VideoQualityMode,
  type VideoSummaryResult,
} from '../types';
import {
  shieldCategoryLabelBn,
  type ShieldBlockCategory,
} from '../utils/contentShield';
import {
  analyzeVideoWithShieldAi,
  captureVideoFrameBase64,
} from '../utils/contentShieldAi';
import { MovieVerifyCommentsPanel } from './MovieVerifyCommentsPanel';
import { buildSafeShareUrl } from '../utils/advancedPlayerFeatures';
import type { AdminFeatureFlags } from '../utils/firebaseAdmin';
import {
  TURBO_HLS_CONFIG,
  preconnectOrigin,
  resolveWebAdaptiveNetworkProfile,
} from '../shared/player/turboPlayer';
import { findActiveCue, type SubtitleCue } from '../shared/subtitles/parser';
import { fetchVideoSubtitles, translateCueWindow } from '../shared/subtitles/translator';
import { PlayerOverflowMenu } from './PlayerOverflowMenu';
import { Batch1ControlsSheet } from './Batch1ControlsSheet';
import { Batch2AudioSheet } from './Batch2AudioSheet';
import { Batch3PlayerSheet } from './Batch3PlayerSheet';
import { Batch6PlayerSheet } from './Batch6PlayerSheet';
import { Batch7AudioSheet } from './Batch7AudioSheet';
import { DrivingModeOverlay } from './DrivingModeOverlay';
import {
  type Batch1PlayerPrefs,
  type TimestampBookmark,
  addTimestampBookmark,
  captureVideoFrameSnapshot,
  computeVideoStageStyle,
  loadBatch1Prefs,
  loadBookmarksForVideo,
  removeTimestampBookmark,
  resolveEndedRepeatAction,
  saveBatch1Prefs,
} from '../utils/batch1PlayerStore';
import {
  type Batch2AudioPrefs,
  createRoomImpulseResponse,
  loadBatch2AudioPrefs,
  saveBatch2AudioPrefs,
} from '../utils/batch2AudioStore';
import {
  type Batch3PlayerPrefs,
  downloadSubtitleFile,
  loadBatch3PlayerPrefs,
  recordContinueWatching,
  saveBatch3PlayerPrefs,
} from '../utils/batch3StudioStore';
import {
  type AbClipBookmark,
  type Batch6PlayerPrefs,
  type TrackTrim,
  addAbClipBookmark,
  formatClock,
  getActiveChapterIndex,
  loadAbClipBookmarks,
  loadBatch6Prefs,
  loadSavedChaptersText,
  loadTrackTrim,
  parseChaptersText,
  removeAbClipBookmark,
  sampleAmbientRgbFromThumbnail,
  sampleAmbientRgbFromVideo,
  saveBatch6Prefs,
  saveChaptersText,
  saveTrackTrim,
} from '../utils/batch6PlayerStore';
import {
  type Batch7AudioPrefs,
  type CustomEqPreset,
  computeSleepFadeMultiplier,
  deleteCustomEqPreset,
  getSavedSpeedForChannel,
  isTrackLiked,
  loadBatch7Prefs,
  loadCustomEqPresets,
  loadLikedTracks,
  loadLyricsNote,
  saveBatch7Prefs,
  saveCustomEqPreset,
  saveLyricsNote,
  saveSpeedForChannel,
  toggleLikedTrack,
} from '../utils/batch7AudioStore';
import {
  buildStreamProxyUrl,
  loadCloudflareEdgeConfig,
  resolveEdgeApiBase,
  type MirrorProbeStatus,
} from '../utils/cloudflareEdge';
import {
  FaceBlurTracker,
  getFaceBlurLabel,
  isMenBlurEnabled,
  isWomenBlurEnabled,
  needsAutoFaceDetection,
} from '../utils/faceBlurEngine';
import { askAutoRotatingAi } from '../utils/zeroKeyAiClient';
import {
  detectCueSpeakerGender,
  formatSecondsToTimestamp,
  parseVideoSummaryResponse,
  pickSpeechVoiceByGender,
  stripSpeakerGenderTag,
} from '../utils/aiIntent';
import { getLanguageNameForPrompt, t } from '../utils/i18n';

interface PlayerHostProps {
  media: MediaItem;
  playbackMode: PlaybackMode;
  bgPlayback: BackgroundPlaybackState;
  features: AdminFeatureFlags;
  safety: SafetySettings;
  language: AppLanguage;
  apiBase: string;
  customAiTrainingNotes?: string;
  sponsorSegments: SponsorSegment[];
  autoDub: AutoDubState;
  mirrorProbeStatus?: MirrorProbeStatus;
  onSwitchPlaybackMode: (mode: PlaybackMode, startSec?: number) => void;
  onToggleMp3PlayPause: () => void;
  onSeekMp3: (sec: number) => void;
  onSelectDubLang: (lang: DubbingLangCode) => void;
  onSelectDubVoiceGender: (gender: DubVoiceGender) => void;
  onSelectDubVoiceSpeed: (speed: number) => void;
  onToggleDubMuteOriginal: (mute: boolean) => void;
  onToggleDubSubtitles: (show: boolean) => void;
  onToggleDubVoice: (enabled: boolean) => void;
  onToggleBilingualCaptions: () => void;
  onStartBackgroundPlay: (item: MediaItem, startSec?: number) => void;
  onCycleFaceBlur: () => void;
  onToggleWomenFaceBlur: () => void;
  onToggleMenFaceBlur: () => void;
  onToggleNoiseFilter?: () => void;
  onUpdateAbLoop: (a: number | null, b: number | null) => void;
  onCycleSpeed: () => void;
  onPrevious?: () => void;
  onNext: () => void;
  onVideoEnded: () => void;
  onRetryDirectStream: (item: MediaItem, resumeSec?: number) => void;
  onDownload: (
    item: MediaItem,
    format: 'mp4' | 'mp3',
    destinationOverride?: undefined,
    qualityOverride?: 'AUTO' | 'HD_720' | 'SD_360',
  ) => void;
  onMinimize: () => void;
  onExpand?: () => void;
  isMinimized?: boolean;
  onClose: () => void;
  isChannelSubscribed?: boolean;
  onToggleSubscribeChannel?: (channel: string) => void;
  movieVerification?: MovieVerificationResult;
  onMovieVerificationReady?: (result: MovieVerificationResult) => void;
  isReportedFake?: boolean;
  onReportFake?: (item: MediaItem) => void;
  sleepTimerRemainingSec?: number | null;
  sleepTimerEndOfVideo?: boolean;
  sleepPauseNonce?: number;
  onSetSleepTimerMinutes?: (minutes: number) => void;
  onSetSleepTimerEndOfVideo?: (enabled: boolean) => void;
  onExtendSleepTimer?: (extraMinutes?: number) => void;
  onPlayLocalFile?: (file: File) => void;
  onShuffleLikedMix?: (tracks: MediaItem[]) => void;
  batch7PrefsOverride?: Batch7AudioPrefs;
  onBatch7PrefsChanged?: (next: Batch7AudioPrefs) => void;
  onUpdateVideoQuality?: (mode: VideoQualityMode, autoRecover: boolean, locked: boolean) => void;
  shieldBlockReason?: { category: ShieldBlockCategory; reasonBn: string } | null;
  onShieldVerdictBlocked?: (category: ShieldBlockCategory, reasonBn: string) => void;
  onShieldAllowOnce?: () => void;
}

type YtInstance = {
  getCurrentTime?: () => number;
  seekTo?: (sec: number, allowSeekAhead: boolean) => void;
  setPlaybackRate?: (rate: number) => void;
  setPlaybackQuality?: (suggestedQuality: string) => void;
  setPlaybackQualityRange?: (minQuality: string, maxQuality: string) => void;
  getVolume?: () => number;
  setVolume?: (vol: number) => void;
  mute?: () => void;
  unMute?: () => void;
  playVideo?: () => void;
  pauseVideo?: () => void;
  getIframe?: () => HTMLIFrameElement | null;
  destroy?: () => void;
};

let ytApiLoadPromise: Promise<void> | null = null;

export function ensureYouTubeIframeApi(): Promise<void> {
  if (window.YT?.Player) return Promise.resolve();
  if (ytApiLoadPromise) return ytApiLoadPromise;
  ytApiLoadPromise = new Promise((resolve) => {
    const prev = window.onYouTubeIframeAPIReady;
    window.onYouTubeIframeAPIReady = () => {
      prev?.();
      resolve();
    };
    const existing = document.querySelector('script[src="https://www.youtube.com/iframe_api"]');
    if (!existing) {
      const script = document.createElement('script');
      script.src = 'https://www.youtube.com/iframe_api';
      script.async = true;
      document.head.appendChild(script);
    }
  });
  return ytApiLoadPromise;
}

export function safeDestroyYtPlayer(playerRef: React.MutableRefObject<YtInstance | null>) {
  const player = playerRef.current;
  playerRef.current = null;
  if (!player) return;
  try {
    const iframe = typeof player.getIframe === 'function' ? player.getIframe() : null;
    if (typeof player.destroy === 'function') {
      if (!iframe || (iframe.parentNode && iframe.parentNode.contains(iframe))) {
        player.destroy();
      }
    }
  } catch (err) {
    console.warn('[PlayerHost] Ignored safeDestroyYtPlayer warning:', err);
  }
}

export const PlayerHost: React.FC<PlayerHostProps> = ({
  media,
  playbackMode,
  bgPlayback,
  features,
  safety,
  language,
  apiBase,
  customAiTrainingNotes,
  sponsorSegments,
  autoDub,
  mirrorProbeStatus,
  onSwitchPlaybackMode,
  onToggleMp3PlayPause,
  onSeekMp3,
  onSelectDubLang,
  onSelectDubVoiceGender,
  onSelectDubVoiceSpeed,
  onToggleDubMuteOriginal,
  onToggleDubSubtitles,
  onToggleDubVoice,
  onToggleBilingualCaptions,
  onStartBackgroundPlay,
  onCycleFaceBlur,
  onToggleWomenFaceBlur,
  onToggleMenFaceBlur,
  onToggleNoiseFilter,
  onUpdateAbLoop,
  onCycleSpeed,
  onPrevious,
  onNext,
  onVideoEnded,
  onRetryDirectStream,
  onDownload,
  onMinimize,
  onExpand,
  isMinimized = false,
  onClose,
  isChannelSubscribed = false,
  onToggleSubscribeChannel,
  movieVerification,
  onMovieVerificationReady,
  isReportedFake = false,
  onReportFake,
  sleepTimerRemainingSec = null,
  sleepTimerEndOfVideo = false,
  sleepPauseNonce = 0,
  onSetSleepTimerMinutes,
  onSetSleepTimerEndOfVideo,
  onExtendSleepTimer,
  onPlayLocalFile,
  onShuffleLikedMix,
  batch7PrefsOverride,
  onBatch7PrefsChanged,
  onUpdateVideoQuality,
  shieldBlockReason = null,
  onShieldVerdictBlocked,
  onShieldAllowOnce,
}) => {
  const stageWrapperRef = useRef<HTMLDivElement | null>(null);
  const ytHostRef = useRef<HTMLDivElement | null>(null);
  const ytPlayerRef = useRef<YtInstance | null>(null);
  const htmlMediaRef = useRef<HTMLVideoElement | null>(null);
  const hlsRef = useRef<Hls | null>(null);
  const shieldScannedIdRef = useRef<string>('');
  const [activeVideoHeight, setActiveVideoHeight] = useState<number>(0);
  const [showQualityPicker, setShowQualityPicker] = useState<boolean>(false);
  const blurCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const faceTrackerRef = useRef<FaceBlurTracker | null>(null);
  const autoBlurDirectIdsRef = useRef<Set<string>>(new Set());
  const directDecodeRetryIdsRef = useRef<Set<string>>(new Set());
  const audioCtxRef = useRef<AudioContext | null>(null);
  const mediaSourceMapRef = useRef<WeakMap<HTMLMediaElement, MediaElementAudioSourceNode>>(
    new WeakMap(),
  );
  const activeSourceNodeRef = useRef<MediaElementAudioSourceNode | null>(null);
  const highpassFilterRef = useRef<BiquadFilterNode | null>(null);
  const voiceBandFilterRef = useRef<BiquadFilterNode | null>(null);
  const lowpassFilterRef = useRef<BiquadFilterNode | null>(null);
  const compressorRef = useRef<DynamicsCompressorNode | null>(null);
  const analyserRef = useRef<AnalyserNode | null>(null);
  const noiseGateGainRef = useRef<GainNode | null>(null);
  const gainNodeRef = useRef<GainNode | null>(null);
  const bassFilterRef = useRef<BiquadFilterNode | null>(null);
  const trebleFilterRef = useRef<BiquadFilterNode | null>(null);
  const manualBassRef = useRef<BiquadFilterNode | null>(null);
  const manualVocalRef = useRef<BiquadFilterNode | null>(null);
  const reverbConvolverRef = useRef<ConvolverNode | null>(null);
  const reverbDryGainRef = useRef<GainNode | null>(null);
  const reverbWetGainRef = useRef<GainNode | null>(null);
  const monoGainRef = useRef<GainNode | null>(null);
  const pannerRef = useRef<StereoPannerNode | null>(null);
  const fadeGainRef = useRef<GainNode | null>(null);
  const noiseGateRafRef = useRef<number | null>(null);
  const [batch2Prefs, setBatch2Prefs] = useState<Batch2AudioPrefs>(() => loadBatch2AudioPrefs());
  const batch2PrefsRef = useRef<Batch2AudioPrefs>(batch2Prefs);
  const [batch3Prefs, setBatch3Prefs] = useState<Batch3PlayerPrefs>(() => loadBatch3PlayerPrefs());
  const updateBatch3Prefs = (next: Batch3PlayerPrefs) => {
    setBatch3Prefs(next);
    saveBatch3PlayerPrefs(next);
  };
  const [batch6Prefs, setBatch6Prefs] = useState<Batch6PlayerPrefs>(() => loadBatch6Prefs());
  const batch6PrefsRef = useRef<Batch6PlayerPrefs>(batch6Prefs);
  const updateBatch6Prefs = (next: Batch6PlayerPrefs) => {
    const saved = saveBatch6Prefs(next);
    setBatch6Prefs(saved);
    batch6PrefsRef.current = saved;
  };
  const [batch6SpeedOverride, setBatch6SpeedOverride] = useState<number | null>(null);
  const [localBatch7Prefs, setLocalBatch7Prefs] = useState<Batch7AudioPrefs>(() => loadBatch7Prefs());
  const batch7Prefs = batch7PrefsOverride ?? localBatch7Prefs;
  const updateBatch7Prefs = (next: Batch7AudioPrefs) => {
    const saved = saveBatch7Prefs(next);
    setLocalBatch7Prefs(saved);
    onBatch7PrefsChanged?.(saved);
  };
  const [likedTracksCount, setLikedTracksCount] = useState<number>(() => loadLikedTracks().length);
  const [currentLiked, setCurrentLiked] = useState<boolean>(() => isTrackLiked(media.id));
  const [customEqPresets, setCustomEqPresets] = useState<CustomEqPreset[]>(() => loadCustomEqPresets());
  const [lyricsNote, setLyricsNote] = useState<string>(() => loadLyricsNote(media.id));
  const [savedChannelSpeed, setSavedChannelSpeed] = useState<number | null>(() =>
    getSavedSpeedForChannel(media.channel),
  );
  const [hold2xActive, setHold2xActive] = useState(false);
  const hold2xTimerRef = useRef<number | null>(null);
  const hold2xOriginRef = useRef<{ x: number; y: number } | null>(null);
  const [fineVolumePct, setFineVolumePct] = useState<number | null>(null);
  const [trackTrim, setTrackTrim] = useState<TrackTrim>(() => loadTrackTrim(media.id));
  const appliedIntroTrimRef = useRef(false);
  const appliedOutroTrimRef = useRef(false);
  const [chaptersText, setChaptersText] = useState<string>(() => loadSavedChaptersText(media.id));
  const chapters = useMemo(() => parseChaptersText(chaptersText), [chaptersText]);
  const [abClips, setAbClips] = useState<AbClipBookmark[]>(() => loadAbClipBookmarks(media.id));
  const [ambientRgb, setAmbientRgb] = useState<string | null>(null);
  const ambientCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const [scrubHoverFrac, setScrubHoverFrac] = useState<number | null>(null);
  const [scrubPreviewUrl, setScrubPreviewUrl] = useState<string | null>(null);
  const scrubVideoRef = useRef<HTMLVideoElement | null>(null);
  const scrubFrameCacheRef = useRef<Map<string, string>>(new Map());
  const [showDrivingMode, setShowDrivingMode] = useState(false);
  const updateBatch2Prefs = (next: Batch2AudioPrefs) => {
    setBatch2Prefs(next);
    batch2PrefsRef.current = next;
    saveBatch2AudioPrefs(next);
  };
  const effectivePlaybackSpeed = hold2xActive
    ? 2.0
    : batch2Prefs.slowedReverb
      ? 0.85
      : batch6SpeedOverride ?? safety.playbackSpeed;
  const triggerSmoothFadeIn = () => {
    if (!batch2PrefsRef.current.smoothFade) return;
    const ctx = audioCtxRef.current;
    const fadeGain = fadeGainRef.current;
    if (!ctx || !fadeGain || ctx.state === 'closed') return;
    try {
      const now = ctx.currentTime;
      fadeGain.gain.cancelScheduledValues(now);
      fadeGain.gain.setValueAtTime(0.02, now);
      fadeGain.gain.linearRampToValueAtTime(1.0, now + 0.55);
    } catch {
      // ignore
    }
  };
  const triggerSmoothFadeOutThen = (cb: () => void) => {
    if (!batch2PrefsRef.current.smoothFade) {
      cb();
      return;
    }
    const ctx = audioCtxRef.current;
    const fadeGain = fadeGainRef.current;
    if (!ctx || !fadeGain || ctx.state === 'closed') {
      cb();
      return;
    }
    try {
      const now = ctx.currentTime;
      fadeGain.gain.cancelScheduledValues(now);
      fadeGain.gain.setValueAtTime(Math.max(0.02, fadeGain.gain.value), now);
      fadeGain.gain.linearRampToValueAtTime(0.01, now + 0.28);
      window.setTimeout(() => {
        cb();
        try {
          if (fadeGainRef.current && audioCtxRef.current && audioCtxRef.current.state !== 'closed') {
            const t2 = audioCtxRef.current.currentTime;
            fadeGainRef.current.gain.setValueAtTime(1.0, t2);
          }
        } catch {
          // ignore
        }
      }, 290);
    } catch {
      cb();
    }
  };
  const [isDubSpeaking, setIsDubSpeaking] = useState(false);

  const [currentSec, setCurrentSec] = useState(0);
  const [isPlaying, setIsPlaying] = useState(false);
  const [isVideoReady, setIsVideoReady] = useState(false);
  const [needsUserTap, setNeedsUserTap] = useState(false);
  const [embedError, setEmbedError] = useState<string | null>(null);
  const [showAbOverlay, setShowAbOverlay] = useState(false);
  const [showSleepPanel, setShowSleepPanel] = useState(false);
  const [showDubPanel, setShowDubPanel] = useState(false);
  const [showSummarizer, setShowSummarizer] = useState(false);
  const [hudToast, setHudToast] = useState<string | null>(null);
  const hudToastTimerRef = useRef<number | null>(null);
  const [shareCopied, setShareCopied] = useState(false);
  const shareCopiedTimerRef = useRef<number | null>(null);
  const [vocalFilterOverride, setVocalFilterOverride] = useState<boolean>(
    Boolean(safety.islamicMode),
  );
  const [brightnessBoosted, setBrightnessBoosted] = useState(false);
  const [dataSaverOn, setDataSaverOn] = useState(false);
  const [wifiOnlyOn, setWifiOnlyOn] = useState(false);
  const [showDownloadPicker, setShowDownloadPicker] = useState(false);
  const downloadAnchorRef = useRef<HTMLDivElement | null>(null);
  const [batch1Prefs, setBatch1Prefs] = useState<Batch1PlayerPrefs>(() => loadBatch1Prefs());
  const batch1PrefsRef = useRef<Batch1PlayerPrefs>(batch1Prefs);
  const [bookmarks, setBookmarks] = useState<TimestampBookmark[]>(() =>
    loadBookmarksForVideo(media.id),
  );
  const [touchLocked, setTouchLocked] = useState(false);
  const [unlockProgressPct, setUnlockProgressPct] = useState(0);
  const unlockTimerRef = useRef<number | null>(null);
  const unlockRafRef = useRef<number | null>(null);
  const [repeatCompletedCount, setRepeatCompletedCount] = useState(0);
  const repeatCompletedRef = useRef(0);
  const [autoplayCountdownSec, setAutoplayCountdownSec] = useState<number | null>(null);
  const [pinchScale, setPinchScale] = useState(1);
  const pinchStartDistRef = useRef<number | null>(null);
  const pinchStartScaleRef = useRef(1);
  const [gestureBrightness, setGestureBrightness] = useState(1);
  const [gestureHud, setGestureHud] = useState<string | null>(null);
  const gestureHudTimerRef = useRef<number | null>(null);
  const gestureStateRef = useRef<{
    startX: number;
    startY: number;
    mode: 'none' | 'bright' | 'vol' | 'seek';
    originBright: number;
    originVol: number;
    originSec: number;
    pendingSeekSec: number | null;
    moved: boolean;
  } | null>(null);
  const lastTapRef = useRef<{ time: number; side: 'left' | 'right' }>({ time: 0, side: 'left' });
  const silenceSinceRef = useRef<number | null>(null);
  const handleTrackEndedRef = useRef<() => void>(() => {});
  const [downloadFormatChoice, setDownloadFormatChoice] = useState<'mp4' | 'mp3'>('mp4');
  const [downloadQualityChoice, setDownloadQualityChoice] = useState<'AUTO' | 'HD_720' | 'SD_360'>(
    safety.downloadQuality,
  );
  const [miniDragOffset, setMiniDragOffset] = useState<{ x: number; y: number }>({ x: 0, y: 0 });
  const miniDragStartRef = useRef<{
    pointerX: number;
    pointerY: number;
    originX: number;
    originY: number;
  } | null>(null);
  const [isMutedShortcut, setIsMutedShortcut] = useState(false);
  const [summaryBusy, setSummaryBusy] = useState(false);
  const [summaryError, setSummaryError] = useState('');
  const [videoSummary, setVideoSummary] = useState<VideoSummaryResult | null>(null);
  const summaryAbortRef = useRef<AbortController | null>(null);
  const [blurredFaceCount, setBlurredFaceCount] = useState(0);
  const [forceProxyForBlur, setForceProxyForBlur] = useState(false);
  const [directCandidateIdx, setDirectCandidateIdx] = useState(0);
  const [subtitleLang, setSubtitleLang] = useState('off');
  const [subtitleSourceLang, setSubtitleSourceLang] = useState('en');
  const [subtitleCues, setSubtitleCues] = useState<SubtitleCue[]>([]);
  const [translatedCueMap, setTranslatedCueMap] = useState<Record<string, string>>({});
  const [subtitleStatus, setSubtitleStatus] = useState('');
  const [startDraft, setStartDraft] = useState(safety.abLoopA?.toString() ?? '');
  const [endDraft, setEndDraft] = useState(safety.abLoopB?.toString() ?? '');
  const lastSpokenRef = useRef('');
  const appliedStartSeekRef = useRef(false);
  const seekGuardUntilRef = useRef(0);
  const playbackSpeedRef = useRef(safety.playbackSpeed);
  const hdClarityRef = useRef(safety.hdClarity);
  const autoFallbackIdsRef = useRef<Set<string>>(new Set());
  const onVideoEndedRef = useRef(onVideoEnded);
  const onRetryDirectStreamRef = useRef(onRetryDirectStream);
  const mediaRef = useRef(media);

  useEffect(() => {
    playbackSpeedRef.current = effectivePlaybackSpeed;
  }, [effectivePlaybackSpeed]);

  useEffect(() => {
    setVocalFilterOverride(Boolean(safety.islamicMode));
  }, [safety.islamicMode]);

  useEffect(() => {
    hdClarityRef.current = safety.hdClarity;
    if (safety.hdClarity && ytPlayerRef.current) {
      try {
        ytPlayerRef.current.setPlaybackQualityRange?.('hd720', 'hd1080');
        ytPlayerRef.current.setPlaybackQuality?.('hd1080');
      } catch {
        // ignore
      }
    }
  }, [safety.hdClarity]);

  useEffect(() => {
    onVideoEndedRef.current = onVideoEnded;
  }, [onVideoEnded]);

  useEffect(() => {
    onRetryDirectStreamRef.current = onRetryDirectStream;
  }, [onRetryDirectStream]);

  useEffect(() => {
    mediaRef.current = media;
  }, [media]);

  useEffect(() => {
    void ensureYouTubeIframeApi();
  }, []);

  useEffect(() => {
    const hostEl = ytHostRef.current;
    if (!hostEl) return;
    if (isVideoReady || embedError) {
      hostEl.style.backgroundImage = '';
    }
  }, [isVideoReady, embedError]);

  useEffect(() => {
    setStartDraft(safety.abLoopA !== null ? String(safety.abLoopA) : '');
    setEndDraft(safety.abLoopB !== null ? String(safety.abLoopB) : '');
  }, [safety.abLoopA, safety.abLoopB]);

  useEffect(() => {
    setDirectCandidateIdx(0);
    setForceProxyForBlur(false);
    appliedStartSeekRef.current = false;
    summaryAbortRef.current?.abort();
    setVideoSummary(null);
    setSummaryError('');
    setSummaryBusy(false);
    setSubtitleCues([]);
    setTranslatedCueMap({});
    setSubtitleStatus('');
    setShowDownloadPicker(false);
    setBookmarks(loadBookmarksForVideo(media.id));
    setRepeatCompletedCount(0);
    repeatCompletedRef.current = 0;
    setAutoplayCountdownSec(null);
    setPinchScale(1);
    silenceSinceRef.current = null;
  }, [media.id, media.source, media.streamUrl]);

  useEffect(() => {
    batch1PrefsRef.current = batch1Prefs;
    saveBatch1Prefs(batch1Prefs);
  }, [batch1Prefs]);

  useEffect(() => {
    if (autoplayCountdownSec === null) return;
    if (autoplayCountdownSec <= 0) {
      setAutoplayCountdownSec(null);
      onVideoEndedRef.current();
      return;
    }
    const timer = window.setTimeout(() => {
      setAutoplayCountdownSec((prev) => (prev === null ? null : prev - 1));
    }, 1000);
    return () => window.clearTimeout(timer);
  }, [autoplayCountdownSec]);

  useEffect(() => {
    return () => {
      if (unlockTimerRef.current !== null) window.clearTimeout(unlockTimerRef.current);
      if (unlockRafRef.current !== null) window.cancelAnimationFrame(unlockRafRef.current);
      if (gestureHudTimerRef.current !== null) window.clearTimeout(gestureHudTimerRef.current);
    };
  }, []);

  useEffect(() => {
    if (!showDownloadPicker) return;
    const onPointerDown = (e: PointerEvent) => {
      if (downloadAnchorRef.current && !downloadAnchorRef.current.contains(e.target as Node)) {
        setShowDownloadPicker(false);
      }
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setShowDownloadPicker(false);
    };
    document.addEventListener('pointerdown', onPointerDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('pointerdown', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [showDownloadPicker]);

  useEffect(() => {
    if (subtitleLang === 'off' || !subtitleCues.length) return;
    if (subtitleSourceLang.slice(0, 2) === subtitleLang.slice(0, 2)) return;
    const active = findActiveCue(subtitleCues, Math.round(currentSec * 1000));
    if (active && translatedCueMap[active.id]) return;
    const ctrl = new AbortController();
    void translateCueWindow({
      videoId: media.id,
      sourceLang: subtitleSourceLang,
      targetLang: subtitleLang,
      cues: subtitleCues,
      currentTimeMs: Math.round(currentSec * 1000),
      signal: ctrl.signal,
    }).then((tRes) => {
      if (!ctrl.signal.aborted && Object.keys(tRes.translatedMap).length > 0) {
        setTranslatedCueMap((prev) => ({ ...prev, ...tRes.translatedMap }));
      }
    });
    return () => ctrl.abort();
  }, [subtitleLang, subtitleSourceLang, subtitleCues, currentSec, media.id]);

  const activeSubtitleCueData = useMemo(() => {
    if (subtitleLang === 'off' || !subtitleCues.length) return null;
    const cue = findActiveCue(subtitleCues, Math.round(currentSec * 1000));
    if (!cue) return null;
    const translated = (translatedCueMap[cue.id] || '').trim();
    const original = (cue.text || '').trim();
    return {
      original,
      primary: translated || original,
      showBoth: Boolean(safety.bilingualCaptions && translated && original && translated !== original),
    };
  }, [subtitleLang, subtitleCues, currentSec, translatedCueMap, safety.bilingualCaptions]);
  const activeSubtitleText = activeSubtitleCueData?.primary || '';

  useEffect(() => {
    return () => {
      summaryAbortRef.current?.abort();
    };
  }, []);

  const isMp3Mode = playbackMode === 'MP3';
  const isYouTube = media.source === 'YOUTUBE' && !isMp3Mode;
  const isHlsUrl = (u: string): boolean => {
    const low = String(u || '').toLowerCase();
    return low.includes('.m3u8') || low.includes('mpegurl') || low.includes('/hls/');
  };
  const directCandidates = useMemo(() => {
    const progressive: string[] = [];
    const hlsList: string[] = [];
    const audioSet = new Set<string>(media.audioUrl ? [media.audioUrl] : []);
    const pushCandidate = (raw?: string | null, mime?: string | null) => {
      const u = String(raw || '').trim();
      if (!u) return;
      // Strict MP4 lock: NEVER fall back to an audio-only track inside the <video> player
      if (!isMp3Mode && audioSet.has(u) && !String(mime || '').startsWith('video/')) return;
      const cleanMime = String(mime || '').toLowerCase();
      if (cleanMime.startsWith('audio/') && !isMp3Mode) return;
      if (isHlsUrl(u) || cleanMime.includes('mpegurl')) {
        if (!hlsList.includes(u)) hlsList.push(u);
      } else if (!progressive.includes(u)) {
        progressive.push(u);
      }
    };
    pushCandidate(media.blobUrl, 'video/mp4');
    pushCandidate(media.streamUrl, media.mimeType);
    if (Array.isArray(media.streamCandidates)) {
      for (const c of media.streamCandidates) {
        pushCandidate(c?.url, c?.mimeType);
      }
    }
    if (isMp3Mode) {
      pushCandidate(media.audioUrl, 'audio/mp4');
    }
    return [...progressive, ...hlsList];
  }, [isMp3Mode, media.blobUrl, media.streamUrl, media.mimeType, media.streamCandidates, media.audioUrl]);
  const rawDirectSrc = directCandidates[directCandidateIdx] || directCandidates[0] || '';
  const isDirectHls = !isYouTube && !isMp3Mode && isHlsUrl(rawDirectSrc);
  const edgeCfg = useMemo(() => loadCloudflareEdgeConfig(), []);
  const effectiveApiBase = useMemo(() => resolveEdgeApiBase('', edgeCfg), [edgeCfg]);
  const isAlreadyCorsSafeSrc = useMemo(() => {
    const src = rawDirectSrc.trim();
    if (!src) return false;
    if (src.startsWith('blob:') || src.startsWith('data:') || src.startsWith('/')) return true;
    if (src.includes('/api/yt?')) return true;
    if (edgeCfg.enabled && edgeCfg.workerUrl && src.startsWith(edgeCfg.workerUrl)) return true;
    try {
      if (typeof window !== 'undefined' && /^https?:$/i.test(window.location.protocol)) {
        return new URL(src, window.location.href).origin === window.location.origin;
      }
    } catch {
      return false;
    }
    return false;
  }, [rawDirectSrc, edgeCfg]);
  const needsProxyForFaceBlur =
    features.faceBlur &&
    !isMp3Mode &&
    !isYouTube &&
    needsAutoFaceDetection(safety.faceBlurMode) &&
    Boolean(rawDirectSrc) &&
    /^https?:\/\//i.test(rawDirectSrc) &&
    (!isAlreadyCorsSafeSrc || forceProxyForBlur);
  const directSrc = useMemo(() => {
    if (!rawDirectSrc) return '';
    if (needsProxyForFaceBlur && !rawDirectSrc.includes('/api/yt?')) {
      return buildStreamProxyUrl(rawDirectSrc, effectiveApiBase, 'vr');
    }
    return rawDirectSrc;
  }, [rawDirectSrc, needsProxyForFaceBlur, effectiveApiBase]);
  const isCorsSafeDirectSrc = isAlreadyCorsSafeSrc || needsProxyForFaceBlur;
  const isDubActive = autoDub.lang !== 'off';
  const shouldSpeakDub = isDubActive && autoDub.voiceEnabled;
  const targetVolumePct = !shouldSpeakDub
    ? 100
    : autoDub.muteOriginal
      ? 0
      : isDubSpeaking
        ? 10
        : 78;

  useEffect(() => {
    setEmbedError(null);
    setCurrentSec(0);
    setIsVideoReady(false);
    setNeedsUserTap(false);
    setIsPlaying(false);
    lastSpokenRef.current = '';

    if (!isYouTube || isMp3Mode) {
      safeDestroyYtPlayer(ytPlayerRef);
      const hostEl = ytHostRef.current;
      if (hostEl) {
        hostEl.style.backgroundImage = '';
        while (hostEl.firstChild) {
          hostEl.removeChild(hostEl.firstChild);
        }
      }
      return;
    }

    let cancelled = false;
    let playbackStarted = false;
    let triedStandardEmbed = false;
    let standardFallbackTimer: number | null = null;
    let lastYtState = -1;
    const readyFallbackTimer = window.setTimeout(() => {
      if (!cancelled) setIsVideoReady(true);
    }, 4500);

    // Smart Watchdog: only switch to direct stream if YouTube stays truly unstarted/blocked
    // (never tear down an already buffering/playing/user-paused YouTube player).
    const stallFallbackTimer = window.setTimeout(() => {
      if (cancelled || playbackStarted || lastYtState === 1 || lastYtState === 2 || lastYtState === 3) {
        return;
      }
      const curT = Number(ytPlayerRef.current?.getCurrentTime?.() || 0);
      if (curT < 0.2 && !autoFallbackIdsRef.current.has(media.id)) {
        autoFallbackIdsRef.current.add(media.id);
        setIsVideoReady(false);
        setEmbedError(null);
        onRetryDirectStreamRef.current(media, 0);
      }
    }, 8500);

    const hostEl = ytHostRef.current;
    if (hostEl) {
      const safePoster = media.thumbnailUrl && /^https?:\/\//i.test(media.thumbnailUrl)
        ? media.thumbnailUrl.replace(/['"()\\]/g, '')
        : '';
      hostEl.style.backgroundImage = safePoster ? `url("${safePoster}")` : '';
      hostEl.style.backgroundSize = 'cover';
      hostEl.style.backgroundPosition = 'center';
      hostEl.style.backgroundRepeat = 'no-repeat';
      safeDestroyYtPlayer(ytPlayerRef);
      while (hostEl.firstChild) {
        hostEl.removeChild(hostEl.firstChild);
      }
      const safeId = media.id.replace(/[^a-zA-Z0-9_-]/g, '');
      const origin =
        typeof window !== 'undefined' && /^https?:\/\//i.test(window.location.origin)
          ? `&origin=${encodeURIComponent(window.location.origin)}`
          : '';
      const iframe = document.createElement('iframe');
      iframe.id = 'tricka4if-yt-embed-frame';
      iframe.loading = 'eager';
      iframe.src = `https://www.youtube-nocookie.com/embed/${safeId}?autoplay=1&playsinline=1&rel=0&modestbranding=1&iv_load_policy=3&enablejsapi=1&fs=1${origin}`;
      iframe.title = media.title || 'TRICK A4IF TUBE Player';
      iframe.allow =
        'accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share; fullscreen';
      iframe.setAttribute('allowfullscreen', 'true');
      iframe.setAttribute('playsinline', '1');
      iframe.referrerPolicy = 'strict-origin-when-cross-origin';
      iframe.style.position = 'absolute';
      iframe.style.inset = '0';
      iframe.style.width = '100%';
      iframe.style.height = '100%';
      iframe.style.border = '0';
      iframe.style.display = 'block';
      iframe.onload = () => {
        // Keep poster visible briefly until YouTube Player API signals ready/playing (fallback timer covers blocked APIs)
      };
      hostEl.appendChild(iframe);

      ensureYouTubeIframeApi().then(() => {
        if (cancelled || !window.YT?.Player || !document.getElementById('tricka4if-yt-embed-frame')) {
          return;
        }
        try {
          ytPlayerRef.current = new window.YT.Player(iframe, {
            host: 'https://www.youtube-nocookie.com',
            events: {
              onReady: (ev: { target: YtInstance }) => {
                if (cancelled) return;
                setIsVideoReady(true);
                try {
                  const netProfile = resolveWebAdaptiveNetworkProfile();
                  if (hdClarityRef.current && netProfile.allowForceHd) {
                    ev.target.setPlaybackQualityRange?.('hd720', 'hd1080');
                    ev.target.setPlaybackQuality?.('hd1080');
                  }
                  ev.target.setPlaybackRate?.(playbackSpeedRef.current);
                  ev.target.playVideo?.();
                } catch {
                  // ignore mobile autoplay gate
                }
              },
              onStateChange: (ev: { data: number; target?: YtInstance }) => {
                if (cancelled) return;
                lastYtState = ev.data;
                if (ev.data === 1 || ev.data === 3) {
                  const netProfile = resolveWebAdaptiveNetworkProfile();
                  if (hdClarityRef.current && netProfile.allowForceHd) {
                    try {
                      ev.target?.setPlaybackQualityRange?.('hd720', 'hd1080');
                      ev.target?.setPlaybackQuality?.('hd1080');
                    } catch {
                      // ignore
                    }
                  }
                }
                if (ev.data === 1 || ev.data === 2 || ev.data === 3) {
                  setIsVideoReady(true);
                }
                if (ev.data === 1 || ev.data === 3) {
                  playbackStarted = true;
                }
                setIsPlaying(ev.data === 1);
                if (ev.data === 0) handleTrackEndedRef.current();
              },
              onError: (ev: { data: number }) => {
                if (cancelled) return;
                const code = Number(ev.data || 0);
                if ([101, 150, 152, 153].includes(code) && !triedStandardEmbed) {
                  triedStandardEmbed = true;
                  setIsVideoReady(false);
                  setEmbedError(null);
                  try {
                    iframe.src = `https://www.youtube.com/embed/${safeId}?autoplay=1&playsinline=1&rel=0&modestbranding=1&iv_load_policy=3&enablejsapi=1&fs=1${origin}`;
                    if (standardFallbackTimer !== null) window.clearTimeout(standardFallbackTimer);
                    standardFallbackTimer = window.setTimeout(() => {
                      if (cancelled || playbackStarted || lastYtState === 1 || lastYtState === 2 || lastYtState === 3) {
                        return;
                      }
                      if (!autoFallbackIdsRef.current.has(media.id)) {
                        autoFallbackIdsRef.current.add(media.id);
                        const curT = Number(ytPlayerRef.current?.getCurrentTime?.() || 0);
                        setIsVideoReady(false);
                        setEmbedError(null);
                        onRetryDirectStreamRef.current(media, Math.floor(curT));
                      }
                    }, 4500);
                    return;
                  } catch {
                    // fall through to direct stream fallback
                  }
                }
                playbackStarted = true;
                if ([2, 4, 5, 100, 101, 150, 152, 153].includes(code)) {
                  if (!autoFallbackIdsRef.current.has(media.id)) {
                    autoFallbackIdsRef.current.add(media.id);
                    const curT = Number(ytPlayerRef.current?.getCurrentTime?.() || 0);
                    setIsVideoReady(false);
                    setEmbedError(null);
                    onRetryDirectStreamRef.current(media, Math.floor(curT));
                    return;
                  }
                }
                setEmbedError('Unable to load this video right now.');
              },
            },
          });
        } catch {
          setIsVideoReady(true);
        }
      });
    }

    return () => {
      cancelled = true;
      window.clearTimeout(readyFallbackTimer);
      window.clearTimeout(stallFallbackTimer);
      if (standardFallbackTimer !== null) window.clearTimeout(standardFallbackTimer);
      safeDestroyYtPlayer(ytPlayerRef);
    };
  }, [media.id, isYouTube, isMp3Mode]);

  useEffect(() => {
    if (isYouTube || isMp3Mode) return;
    const el = htmlMediaRef.current;
    if (!el || !directSrc) return;
    setNeedsUserTap(false);

    let hlsInstance: Hls | null = null;
    let hlsRecoveredNetwork = false;
    let hlsRecoveredMedia = false;
    let hlsFrameFallbackTimer: number | null = null;

    const startPlayback = () => {
      const playPromise = el.play();
      if (playPromise && typeof playPromise.catch === 'function') {
        playPromise.catch(() => {
          setNeedsUserTap(true);
        });
      }
    };

    const advanceOrRefresh = (reasonMsg: string) => {
      if (directCandidateIdx + 1 < directCandidates.length) {
        setIsVideoReady(false);
        setDirectCandidateIdx((idx) => idx + 1);
        return;
      }
      if (!directDecodeRetryIdsRef.current.has(mediaRef.current.id)) {
        directDecodeRetryIdsRef.current.add(mediaRef.current.id);
        const curT = Math.floor(el.currentTime || 0);
        setIsVideoReady(false);
        onRetryDirectStreamRef.current(mediaRef.current, curT);
        return;
      }
      setEmbedError(reasonMsg);
    };

    if (/^https?:\/\//i.test(directSrc)) {
      preconnectOrigin(directSrc);
    }

    if (isDirectHls) {
      // Safari / iOS native HLS playback
      if (el.canPlayType('application/vnd.apple.mpegurl')) {
        el.src = directSrc;
        startPlayback();
      } else if (Hls.isSupported()) {
        const netProfile = resolveWebAdaptiveNetworkProfile();
        hlsInstance = new Hls({
          ...TURBO_HLS_CONFIG,
          enableWorker: true,
          lowLatencyMode: false,
          capLevelToPlayerSize: true,
          abrEwmaDefaultEstimate: netProfile.initialBitrateBps,
          maxBufferLength: netProfile.maxBufferLength,
          maxMaxBufferLength: netProfile.maxMaxBufferLength,
          backBufferLength: netProfile.backBufferLength,
          fragLoadingTimeOut: netProfile.fragLoadingTimeOut,
          startLevel: netProfile.startLevel,
        });
        hlsRef.current = hlsInstance;
        hlsInstance.loadSource(directSrc);
        hlsInstance.attachMedia(el);
        hlsInstance.on(Hls.Events.MANIFEST_PARSED, () => {
          startPlayback();
          // Reveal video once first frame decodes (onLoadedData/onCanPlay/onPlay), with 1800ms safety reveal
          if (hlsFrameFallbackTimer !== null) window.clearTimeout(hlsFrameFallbackTimer);
          hlsFrameFallbackTimer = window.setTimeout(() => {
            setIsVideoReady(true);
          }, 1800);
        });
        hlsInstance.on(Hls.Events.LEVEL_SWITCHED, (_ev, data) => {
          const lvl = hlsInstance?.levels?.[data?.level];
          if (lvl && lvl.height > 0) {
            setActiveVideoHeight(lvl.height);
          }
        });
        hlsInstance.on(Hls.Events.ERROR, (_ev, data) => {
          if (!data?.fatal) return;
          if (data.type === Hls.ErrorTypes.NETWORK_ERROR && !hlsRecoveredNetwork) {
            hlsRecoveredNetwork = true;
            hlsInstance?.startLoad();
            return;
          }
          if (data.type === Hls.ErrorTypes.MEDIA_ERROR && !hlsRecoveredMedia) {
            hlsRecoveredMedia = true;
            hlsInstance?.recoverMediaError();
            return;
          }
          hlsInstance?.destroy();
          hlsInstance = null;
          hlsRef.current = null;
          advanceOrRefresh('HLS stream failed or expired — tap Retry Stream for fresh candidates.');
        });
      } else {
        advanceOrRefresh('HLS playback is not supported in this browser — tap Retry Stream or MP3 Audio.');
      }
    } else {
      startPlayback();
    }

    // Load timeout watchdog: if a direct mirror hangs before metadata/frames arrive, rotate fast to next mirror or refresh once
    const loadWatchdog = window.setTimeout(() => {
      const currentEl = htmlMediaRef.current;
      if (!currentEl || currentEl.readyState >= 2) return;
      if (directCandidateIdx + 1 < directCandidates.length) {
        setIsVideoReady(false);
        setDirectCandidateIdx((idx) => idx + 1);
      } else if (!directDecodeRetryIdsRef.current.has(mediaRef.current.id)) {
        directDecodeRetryIdsRef.current.add(mediaRef.current.id);
        setIsVideoReady(false);
        onRetryDirectStreamRef.current(mediaRef.current, Math.floor(currentEl.currentTime || 0));
      }
    }, 4800);
    return () => {
      window.clearTimeout(loadWatchdog);
      if (hlsFrameFallbackTimer !== null) window.clearTimeout(hlsFrameFallbackTimer);
      if (hlsInstance) {
        hlsInstance.destroy();
        hlsInstance = null;
        hlsRef.current = null;
      }
    };
  }, [isYouTube, isMp3Mode, directSrc, media.id, directCandidateIdx, directCandidates.length]);

  // Smart Resolution Picker & 8s HLS Auto-Upgrade Recovery Loop
  useEffect(() => {
    const mode: VideoQualityMode = safety.videoQualityMode || 'AUTO_SMART';
    const autoRecover = safety.autoRecoverResolution !== false;
    const locked = Boolean(safety.isResolutionLocked);
    const maxH = mode === 'P1080' ? 1080 : mode === 'P720' ? 720 : mode === 'P480' ? 480 : mode === 'P360' ? 360 : 1080;

    const yt = ytPlayerRef.current;
    if (yt && typeof yt.setPlaybackQuality === 'function') {
      const ytQ = mode === 'P1080' ? 'hd1080' : mode === 'P720' ? 'hd720' : mode === 'P480' ? 'large' : mode === 'P360' ? 'medium' : 'auto';
      try {
        yt.setPlaybackQuality(ytQ);
        if (locked && mode !== 'AUTO_SMART' && typeof yt.setPlaybackQualityRange === 'function') {
          yt.setPlaybackQualityRange(ytQ, ytQ);
        }
      } catch {
        // ignore iframe quality hint errors
      }
    }

    const applyHlsLevel = () => {
      const hls = hlsRef.current;
      if (!hls || !Array.isArray(hls.levels) || hls.levels.length === 0) return;
      if (mode === 'AUTO_SMART') {
        hls.autoLevelCapping = -1;
        hls.currentLevel = -1;
      } else {
        const idx = hls.levels.reduce((best, lvl, i) => {
          if (lvl.height <= maxH && lvl.height > (hls.levels[best]?.height || 0)) return i;
          return best;
        }, 0);
        if (locked) {
          hls.currentLevel = idx;
          hls.autoLevelCapping = idx;
        } else {
          hls.autoLevelCapping = idx;
          hls.currentLevel = -1;
        }
      }
    };
    applyHlsLevel();

    if (mode !== 'AUTO_SMART' || !autoRecover || locked || isMp3Mode) return;
    let lastNoticeTier = 0;
    const timer = window.setInterval(() => {
      const hls = hlsRef.current;
      const el = htmlMediaRef.current;
      if (!hls || !el || el.paused || !Array.isArray(hls.levels) || hls.levels.length === 0) return;
      const estBps = Number((hls as unknown as { bandwidthEstimate?: number }).bandwidthEstimate || 0);
      const bufferedAhead = (() => {
        try {
          for (let i = 0; i < el.buffered.length; i += 1) {
            if (el.buffered.start(i) <= el.currentTime && el.currentTime <= el.buffered.end(i)) {
              return el.buffered.end(i) - el.currentTime;
            }
          }
        } catch {
          return 0;
        }
        return 0;
      })();
      if (estBps >= 3_800_000 && bufferedAhead >= 6 && activeVideoHeight > 0 && activeVideoHeight < 900) {
        const idx1080 = hls.levels.findIndex((l) => l.height >= 1000);
        if (idx1080 >= 0) {
          hls.nextLevel = idx1080;
          if (lastNoticeTier < 1080) {
            lastNoticeTier = 1080;
            setHudToast('Upgraded to 1080p');
          }
        }
      } else if (estBps >= 1_800_000 && bufferedAhead >= 5 && activeVideoHeight > 0 && activeVideoHeight < 600) {
        const idx720 = hls.levels.findIndex((l) => l.height >= 700 && l.height < 1000);
        if (idx720 >= 0) {
          hls.nextLevel = idx720;
          if (lastNoticeTier < 720) {
            lastNoticeTier = 720;
            setHudToast('Upgraded to 720p');
          }
        }
      }
    }, 8_000);
    return () => window.clearInterval(timer);
  }, [
    safety.videoQualityMode,
    safety.autoRecoverResolution,
    safety.isResolutionLocked,
    activeVideoHeight,
    isMp3Mode,
    media.id,
  ]);

  // Pause & mute immediately when Content Shield blocks active video
  useEffect(() => {
    if (!shieldBlockReason) return;
    try {
      htmlMediaRef.current?.pause();
      if (htmlMediaRef.current) htmlMediaRef.current.muted = true;
    } catch {
      // ignore
    }
    try {
      ytPlayerRef.current?.pauseVideo?.();
      ytPlayerRef.current?.mute?.();
    } catch {
      // ignore
    }
  }, [shieldBlockReason]);

  // Layer-2 play-time AI Content Shield scan (~3.5s after playback starts)
  useEffect(() => {
    if (isMp3Mode || shieldBlockReason) return;
    const explainOn = Boolean(safety.blockExplainClickbait);
    const fakeOn = safety.blockFakeVideos !== false;
    if (!explainOn && !fakeOn) return;
    if (shieldScannedIdRef.current === media.id) return;

    const ac = new AbortController();
    const timer = window.setTimeout(async () => {
      shieldScannedIdRef.current = media.id;
      const frame = captureVideoFrameBase64(htmlMediaRef.current);
      const earlyCaption = (autoDub.cues || [])
        .slice(0, 6)
        .map((c) => c.originalText || c.dubbedText)
        .join(' ')
        .slice(0, 500);
      const verdict = await analyzeVideoWithShieldAi({
        item: media,
        earlyCaptionSnippet: earlyCaption,
        frames: frame ? [frame] : undefined,
        signal: ac.signal,
      });
      if (!verdict || ac.signal.aborted) return;
      const highConf = verdict.confidence >= 0.72;
      const shouldBlock =
        highConf &&
        ((verdict.category === 'FAKE_THUMBNAIL' && fakeOn) ||
          ((verdict.category === 'EXPLAIN_RECAP' || verdict.category === 'CLICKBAIT_HOOK') &&
            (explainOn || (fakeOn && verdict.confidence >= 0.9))) ||
          (verdict.category === 'TRAILER' && safety.blockTrailers !== false) ||
          (verdict.category === 'ROAST' && Boolean(safety.blockRoasting)));
      if (shouldBlock && onShieldVerdictBlocked) {
        onShieldVerdictBlocked(
          verdict.category,
          verdict.reasonBn || shieldCategoryLabelBn(verdict.category),
        );
      }
    }, 3_500);
    return () => {
      window.clearTimeout(timer);
      ac.abort();
    };
  }, [
    media.id,
    isMp3Mode,
    safety.blockExplainClickbait,
    safety.blockFakeVideos,
    safety.blockTrailers,
    safety.blockRoasting,
    shieldBlockReason,
    onShieldVerdictBlocked,
    autoDub.cues,
  ]);

  useEffect(() => {
    if (!features.faceBlur || isMp3Mode || safety.faceBlurMode === 'OFF') {
      autoBlurDirectIdsRef.current.delete(media.id);
      return;
    }
    if (isYouTube && !autoBlurDirectIdsRef.current.has(media.id)) {
      autoBlurDirectIdsRef.current.add(media.id);
      const curT = Number(ytPlayerRef.current?.getCurrentTime?.() || 0);
      onRetryDirectStreamRef.current(media, Math.floor(curT));
    }
  }, [features.faceBlur, isMp3Mode, isYouTube, safety.faceBlurMode, media.id]);

  useEffect(() => {
    const mode = safety.faceBlurMode;
    const canvas = blurCanvasRef.current;
    if (!features.faceBlur || isMp3Mode || isYouTube || !needsAutoFaceDetection(mode)) {
      setBlurredFaceCount(0);
      faceTrackerRef.current?.reset();
      if (canvas) {
        const ctx = canvas.getContext('2d');
        ctx?.clearRect(0, 0, canvas.width, canvas.height);
      }
      return;
    }

    if (!faceTrackerRef.current) {
      faceTrackerRef.current = new FaceBlurTracker();
    } else {
      faceTrackerRef.current.reset();
    }

    let cancelled = false;
    let running = false;

    const tick = async () => {
      if (cancelled || running) return;
      const video = htmlMediaRef.current;
      const overlay = blurCanvasRef.current;
      const tracker = faceTrackerRef.current;
      if (!video || !overlay || !tracker) return;
      if (video.readyState < 2 || video.videoWidth < 16) return;
      running = true;
      try {
        const faces = await tracker.scanVideoFrame(video);
        if (cancelled) return;
        if (tracker.isFrameTainted() && !forceProxyForBlur && /^https?:\/\//i.test(rawDirectSrc) && !rawDirectSrc.includes('/api/yt?')) {
          setForceProxyForBlur(true);
          return;
        }
        const count = tracker.renderOverlay(overlay, video, faces, mode);
        setBlurredFaceCount(count);
      } finally {
        running = false;
      }
    };

    const intervalId = window.setInterval(() => {
      void tick();
    }, 180);
    void tick();

    return () => {
      cancelled = true;
      window.clearInterval(intervalId);
    };
  }, [features.faceBlur, isMp3Mode, isYouTube, safety.faceBlurMode, media.id, directSrc]);

  useEffect(() => {
    const baseVol = fineVolumePct ?? targetVolumePct;
    // #62 Sleep Timer Smooth Fade-Out over final 30s
    const sleepFade = computeSleepFadeMultiplier(
      batch7Prefs.sleepFadeOutEnabled,
      sleepTimerRemainingSec,
    );
    const effectiveVol = Math.max(0, Math.min(100, Math.round(baseVol * sleepFade)));
    try {
      const yt = ytPlayerRef.current;
      if (yt) {
        yt.setPlaybackRate?.(effectivePlaybackSpeed);
        if (effectiveVol <= 0) {
          yt.mute?.();
        } else {
          yt.unMute?.();
          yt.setVolume?.(effectiveVol);
        }
      }
    } catch {
      // ignore
    }
    const el = htmlMediaRef.current as (HTMLVideoElement & {
      preservesPitch?: boolean;
      webkitPreservesPitch?: boolean;
      mozPreservesPitch?: boolean;
    }) | null;
    if (el) {
      // #67 Real Pitch Lock toggle
      if ('preservesPitch' in el) el.preservesPitch = batch7Prefs.pitchLockEnabled;
      if ('webkitPreservesPitch' in el) el.webkitPreservesPitch = batch7Prefs.pitchLockEnabled;
      if ('mozPreservesPitch' in el) el.mozPreservesPitch = batch7Prefs.pitchLockEnabled;
      el.playbackRate = effectivePlaybackSpeed;
      el.volume = Math.max(0, Math.min(1, effectiveVol / 100));
    }
  }, [effectivePlaybackSpeed, targetVolumePct, fineVolumePct, batch7Prefs.sleepFadeOutEnabled, batch7Prefs.pitchLockEnabled, sleepTimerRemainingSec]);

  // Reset per-video Batch 6 & Batch 7 local state on video change
  useEffect(() => {
    setTrackTrim(loadTrackTrim(media.id));
    appliedIntroTrimRef.current = false;
    appliedOutroTrimRef.current = false;
    setChaptersText(loadSavedChaptersText(media.id));
    setAbClips(loadAbClipBookmarks(media.id));
    setScrubHoverFrac(null);
    setScrubPreviewUrl(null);
    scrubFrameCacheRef.current.clear();
    setCurrentLiked(isTrackLiked(media.id));
    setLikedTracksCount(loadLikedTracks().length);
    setLyricsNote(loadLyricsNote(media.id));
    const chSpd = getSavedSpeedForChannel(media.channel);
    setSavedChannelSpeed(chSpd);
    if (batch7Prefs.perChannelSpeedMemory && chSpd !== null) {
      setBatch6SpeedOverride(chSpd);
    }
  }, [media.id, media.channel]);

  useEffect(() => {
    setBatch6SpeedOverride(null);
  }, [safety.playbackSpeed]);

  // #55 Enforce user-configured Intro / Outro Trim cleanly (zero SponsorBlock)
  useEffect(() => {
    if (isMp3Mode || !isPlaying) return;
    const dur =
      (htmlMediaRef.current && Number.isFinite(htmlMediaRef.current.duration) && htmlMediaRef.current.duration > 0
        ? htmlMediaRef.current.duration
        : 0) ||
      bgPlayback.durationSec ||
      media.durationSec ||
      0;
    if (trackTrim.introSec > 0 && !appliedIntroTrimRef.current && currentSec < trackTrim.introSec - 0.5) {
      appliedIntroTrimRef.current = true;
      seekTo(trackTrim.introSec);
      showGestureHud(`Skipped intro (${formatClock(trackTrim.introSec)})`);
      return;
    }
    if (
      trackTrim.outroSec > 0 &&
      !appliedOutroTrimRef.current &&
      dur > trackTrim.introSec + trackTrim.outroSec + 2 &&
      currentSec >= dur - trackTrim.outroSec
    ) {
      appliedOutroTrimRef.current = true;
      handleTrackEndedRef.current();
    }
  }, [currentSec, isPlaying, isMp3Mode, trackTrim, bgPlayback.durationSec, media.durationSec]);

  // #56 Auto-pause on tab/window hide ONLY while Background Play is OFF
  useEffect(() => {
    const onVisibility = () => {
      if (!document.hidden) return;
      if (!batch6PrefsRef.current.autoPauseOnTabHide) return;
      if (bgPlayback.isActive || isMp3Mode) return;
      if (isYouTube && ytPlayerRef.current) {
        try {
          ytPlayerRef.current.pauseVideo?.();
        } catch {
          // ignore
        }
      } else if (htmlMediaRef.current && !htmlMediaRef.current.paused) {
        htmlMediaRef.current.pause();
      }
    };
    document.addEventListener('visibilitychange', onVisibility);
    return () => document.removeEventListener('visibilitychange', onVisibility);
  }, [bgPlayback.isActive, isMp3Mode, isYouTube]);

  // #60 Real throttled Ambient Cinema Glow color sampling
  useEffect(() => {
    if (!batch6Prefs.ambientGlowEnabled || isMinimized || isMp3Mode) {
      setAmbientRgb(null);
      return;
    }
    let cancelled = false;
    if (!ambientCanvasRef.current) {
      ambientCanvasRef.current = document.createElement('canvas');
    }
    const sampleThumb = () => {
      if (!media.thumbnailUrl) return;
      void sampleAmbientRgbFromThumbnail(media.thumbnailUrl).then((rgb) => {
        if (!cancelled && rgb) setAmbientRgb(rgb);
      });
    };
    sampleThumb();
    if (isYouTube || !isCorsSafeDirectSrc) {
      return () => {
        cancelled = true;
      };
    }
    const id = window.setInterval(() => {
      if (document.hidden || !ambientCanvasRef.current) return;
      const rgb = sampleAmbientRgbFromVideo(htmlMediaRef.current, ambientCanvasRef.current);
      if (rgb && !cancelled) setAmbientRgb(rgb);
    }, 1500);
    return () => {
      cancelled = true;
      window.clearInterval(id);
    };
  }, [batch6Prefs.ambientGlowEnabled, isMinimized, isMp3Mode, isYouTube, isCorsSafeDirectSrc, media.id, media.thumbnailUrl]);

  // #51 Clean up Hold-to-2x timer on unmount
  useEffect(() => {
    return () => {
      if (hold2xTimerRef.current !== null) {
        window.clearTimeout(hold2xTimerRef.current);
        hold2xTimerRef.current = null;
      }
    };
  }, []);

  // #54 Offscreen frame extraction for direct CORS-safe storyboard scrub preview
  useEffect(() => {
    if (
      scrubHoverFrac === null ||
      !batch6Prefs.storyboardPreviewEnabled ||
      isYouTube ||
      !isCorsSafeDirectSrc ||
      !directSrc
    ) {
      return;
    }
    const dur =
      (htmlMediaRef.current && Number.isFinite(htmlMediaRef.current.duration) && htmlMediaRef.current.duration > 0
        ? htmlMediaRef.current.duration
        : 0) ||
      bgPlayback.durationSec ||
      media.durationSec ||
      0;
    if (dur <= 0) return;
    const targetSec = Math.max(0, Math.min(dur - 0.5, Math.floor(scrubHoverFrac * dur)));
    const bucket = Math.floor(targetSec / 5) * 5;
    const cacheKey = `${media.id}:${bucket}`;
    const cached = scrubFrameCacheRef.current.get(cacheKey);
    if (cached) {
      setScrubPreviewUrl(cached);
      return;
    }
    let sv = scrubVideoRef.current;
    if (!sv) {
      sv = document.createElement('video');
      sv.muted = true;
      sv.crossOrigin = 'anonymous';
      sv.preload = 'metadata';
      scrubVideoRef.current = sv;
    }
    if (sv.src !== directSrc) {
      sv.src = directSrc;
    }
    const onSeeked = () => {
      try {
        if (!sv || sv.videoWidth < 8) return;
        const c = document.createElement('canvas');
        c.width = 144;
        c.height = Math.max(72, Math.round((sv.videoHeight / sv.videoWidth) * 144));
        const ctx = c.getContext('2d');
        if (!ctx) return;
        ctx.drawImage(sv, 0, 0, c.width, c.height);
        const url = c.toDataURL('image/jpeg', 0.65);
        scrubFrameCacheRef.current.set(cacheKey, url);
        if (scrubFrameCacheRef.current.size > 40) {
          const firstKey = scrubFrameCacheRef.current.keys().next().value;
          if (firstKey) scrubFrameCacheRef.current.delete(firstKey);
        }
        setScrubPreviewUrl(url);
      } catch {
        setScrubPreviewUrl(null);
      }
    };
    sv.addEventListener('seeked', onSeeked, { once: true });
    try {
      sv.currentTime = bucket;
    } catch {
      sv.removeEventListener('seeked', onSeeked);
    }
    return () => {
      sv?.removeEventListener('seeked', onSeeked);
    };
  }, [scrubHoverFrac, batch6Prefs.storyboardPreviewEnabled, isYouTube, isCorsSafeDirectSrc, directSrc, media.id, bgPlayback.durationSec, media.durationSec]);

  useEffect(() => {
    return () => {
      if (noiseGateRafRef.current !== null) {
        window.clearInterval(noiseGateRafRef.current);
        noiseGateRafRef.current = null;
      }
      try {
        activeSourceNodeRef.current?.disconnect();
      } catch {
        // ignore
      }
      activeSourceNodeRef.current = null;
      const ctx = audioCtxRef.current;
      audioCtxRef.current = null;
      if (ctx && ctx.state !== 'closed') {
        void ctx.close().catch(() => undefined);
      }
    };
  }, []);

  useEffect(() => {
    const el = htmlMediaRef.current;
    if (!el || isYouTube || isMp3Mode || !isCorsSafeDirectSrc) return;
    try {
      const Ctx =
        window.AudioContext ||
        (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      if (!Ctx) return;

      let ctx = audioCtxRef.current;
      if (!ctx || ctx.state === 'closed') {
        ctx = new Ctx();
        const hp = ctx.createBiquadFilter();
        hp.type = 'highpass';
        hp.frequency.value = 20;
        hp.Q.value = 0.707;

        const voicePeak = ctx.createBiquadFilter();
        voicePeak.type = 'peaking';
        voicePeak.frequency.value = 1800;
        voicePeak.Q.value = 0.85;
        voicePeak.gain.value = 0;

        const lp = ctx.createBiquadFilter();
        lp.type = 'lowpass';
        lp.frequency.value = 20000;
        lp.Q.value = 0.707;

        const bass = ctx.createBiquadFilter();
        bass.type = 'lowshelf';
        bass.frequency.value = 180;

        const treble = ctx.createBiquadFilter();
        treble.type = 'highshelf';
        treble.frequency.value = 3400;

        const compressor = ctx.createDynamicsCompressor();
        compressor.threshold.value = -24;
        compressor.knee.value = 18;
        compressor.ratio.value = 3.5;
        compressor.attack.value = 0.008;
        compressor.release.value = 0.16;

        const analyser = ctx.createAnalyser();
        analyser.fftSize = 512;
        analyser.smoothingTimeConstant = 0.75;

        const noiseGateGain = ctx.createGain();
        noiseGateGain.gain.value = 1.0;

        const gain = ctx.createGain();

        const manualBass = ctx.createBiquadFilter();
        manualBass.type = 'lowshelf';
        manualBass.frequency.value = 120;
        manualBass.gain.value = 0;

        const manualVocal = ctx.createBiquadFilter();
        manualVocal.type = 'peaking';
        manualVocal.frequency.value = 2200;
        manualVocal.Q.value = 1.1;
        manualVocal.gain.value = 0;

        const convolver = ctx.createConvolver();
        convolver.buffer = createRoomImpulseResponse(ctx, 2.1, 2.6);
        const reverbDry = ctx.createGain();
        reverbDry.gain.value = 1.0;
        const reverbWet = ctx.createGain();
        reverbWet.gain.value = 0.0;

        const monoGain = ctx.createGain();
        monoGain.gain.value = 1.0;

        const panner =
          typeof ctx.createStereoPanner === 'function' ? ctx.createStereoPanner() : null;
        if (panner) {
          panner.pan.value = 0;
        }

        const fadeGain = ctx.createGain();
        fadeGain.gain.value = 1.0;

        hp.connect(voicePeak);
        voicePeak.connect(lp);
        lp.connect(bass);
        bass.connect(treble);
        treble.connect(manualBass);
        manualBass.connect(manualVocal);
        manualVocal.connect(compressor);
        compressor.connect(analyser);
        analyser.connect(noiseGateGain);
        noiseGateGain.connect(gain);
        gain.connect(reverbDry);
        gain.connect(convolver);
        convolver.connect(reverbWet);
        reverbDry.connect(monoGain);
        reverbWet.connect(monoGain);
        if (panner) {
          monoGain.connect(panner);
          panner.connect(fadeGain);
        } else {
          monoGain.connect(fadeGain);
        }
        fadeGain.connect(ctx.destination);

        audioCtxRef.current = ctx;
        highpassFilterRef.current = hp;
        voiceBandFilterRef.current = voicePeak;
        lowpassFilterRef.current = lp;
        bassFilterRef.current = bass;
        trebleFilterRef.current = treble;
        manualBassRef.current = manualBass;
        manualVocalRef.current = manualVocal;
        reverbConvolverRef.current = convolver;
        reverbDryGainRef.current = reverbDry;
        reverbWetGainRef.current = reverbWet;
        monoGainRef.current = monoGain;
        pannerRef.current = panner;
        fadeGainRef.current = fadeGain;
        compressorRef.current = compressor;
        analyserRef.current = analyser;
        noiseGateGainRef.current = noiseGateGain;
        gainNodeRef.current = gain;
      }

      const hp = highpassFilterRef.current;
      const voicePeak = voiceBandFilterRef.current;
      const lp = lowpassFilterRef.current;
      const bass = bassFilterRef.current;
      const treble = trebleFilterRef.current;
      const compressor = compressorRef.current;
      const analyser = analyserRef.current;
      const noiseGateGain = noiseGateGainRef.current;
      const gain = gainNodeRef.current;
      if (!hp || !voicePeak || !lp || !bass || !treble || !compressor || !analyser || !noiseGateGain || !gain) {
        return;
      }

      let src = mediaSourceMapRef.current.get(el);
      if (!src) {
        src = ctx.createMediaElementSource(el);
        mediaSourceMapRef.current.set(el, src);
      }
      if (activeSourceNodeRef.current !== src) {
        try {
          activeSourceNodeRef.current?.disconnect();
        } catch {
          // ignore
        }
        src.connect(hp);
        activeSourceNodeRef.current = src;
      }

      const now = ctx.currentTime;
      const useVocalDsp = !safety.noiseFilter && vocalFilterOverride;
      // Real 300Hz–3400Hz speech-band isolation + #68 Voice Rumble Cut high-pass filter
      const baseHp = safety.noiseFilter ? 280 : useVocalDsp ? 140 : 20;
      const effectiveHp = batch7Prefs.rumbleCutEnabled
        ? Math.max(baseHp, batch7Prefs.rumbleCutHz)
        : baseHp;
      hp.frequency.setTargetAtTime(effectiveHp, now, 0.04);
      hp.Q.setTargetAtTime(safety.noiseFilter ? 0.9 : 0.707, now, 0.04);
      voicePeak.frequency.setTargetAtTime(useVocalDsp ? 1450 : 1800, now, 0.04);
      voicePeak.gain.setTargetAtTime(safety.noiseFilter ? 3.5 : useVocalDsp ? 5.5 : 0, now, 0.04);
      lp.frequency.setTargetAtTime(safety.noiseFilter ? 3600 : useVocalDsp ? 4200 : 20000, now, 0.04);

      if (batch2Prefs.loudnessNormalize) {
        compressor.ratio.setTargetAtTime(6.0, now, 0.04);
        compressor.threshold.setTargetAtTime(-24, now, 0.04);
        compressor.knee.setTargetAtTime(24, now, 0.04);
      } else {
        compressor.ratio.setTargetAtTime(safety.noiseFilter ? 5.0 : 2.0, now, 0.04);
        compressor.threshold.setTargetAtTime(safety.noiseFilter ? -28 : -18, now, 0.04);
        compressor.knee.setTargetAtTime(18, now, 0.04);
      }

      const eqMap: Record<SafetySettings['eqPreset'], [number, number]> = {
        FLAT: [0, 0],
        CINEMA: [4, 3],
        VOCAL: [-2, 5],
        BASS: [7, 0],
        NIGHT: [-3, -2],
      };
      const [bGain, tGain] = eqMap[safety.eqPreset];
      bass.gain.setTargetAtTime(safety.noiseFilter ? Math.min(bGain, 0) - 2 : bGain, now, 0.04);
      treble.gain.setTargetAtTime(tGain, now, 0.04);
      manualBassRef.current?.gain.setTargetAtTime(batch2Prefs.manualBassDb, now, 0.04);
      manualVocalRef.current?.gain.setTargetAtTime(batch2Prefs.manualVocalDb, now, 0.04);
      const loudnessMakeup = batch2Prefs.loudnessNormalize ? 1.18 : 1.0;
      gain.gain.setTargetAtTime(
        Math.max(0.5, Math.min(2.2, safety.audioBoost * loudnessMakeup)),
        now,
        0.04,
      );
      reverbDryGainRef.current?.gain.setTargetAtTime(batch2Prefs.slowedReverb ? 0.78 : 1.0, now, 0.05);
      reverbWetGainRef.current?.gain.setTargetAtTime(batch2Prefs.slowedReverb ? 0.42 : 0.0, now, 0.05);
      if (monoGainRef.current) {
        monoGainRef.current.channelCount = batch2Prefs.monoOutput ? 1 : 2;
        monoGainRef.current.channelCountMode = batch2Prefs.monoOutput ? 'explicit' : 'max';
      }
      if (pannerRef.current) {
        pannerRef.current.pan.setTargetAtTime(
          Math.max(-1, Math.min(1, batch2Prefs.stereoBalance)),
          now,
          0.03,
        );
      }

      if (noiseGateRafRef.current !== null) {
        window.clearInterval(noiseGateRafRef.current);
        noiseGateRafRef.current = null;
      }
      const needRmsLoop = safety.noiseFilter || batch1Prefs.autoSkipSilence;
      if (needRmsLoop) {
        const samples = new Float32Array(analyser.fftSize);
        let noiseFloorRms = 0.014;
        silenceSinceRef.current = null;
        noiseGateRafRef.current = window.setInterval(() => {
          if (!audioCtxRef.current || audioCtxRef.current.state !== 'running') return;
          analyser.getFloatTimeDomainData(samples);
          let sumSq = 0;
          for (let i = 0; i < samples.length; i += 1) {
            sumSq += samples[i] * samples[i];
          }
          const rms = Math.sqrt(sumSq / samples.length);
          if (rms < noiseFloorRms * 1.4) {
            noiseFloorRms = noiseFloorRms * 0.92 + rms * 0.08;
          }
          const threshold = Math.max(0.012, Math.min(0.045, noiseFloorRms * 1.85));
          if (safety.noiseFilter) {
            const gateTarget = rms >= threshold ? 1.0 : 0.16;
            noiseGateGain.gain.setTargetAtTime(
              gateTarget,
              audioCtxRef.current.currentTime,
              gateTarget > 0.5 ? 0.015 : 0.085,
            );
          } else {
            noiseGateGain.gain.setTargetAtTime(1.0, audioCtxRef.current.currentTime, 0.04);
          }
          if (batch1PrefsRef.current.autoSkipSilence && htmlMediaRef.current && !htmlMediaRef.current.paused) {
            const baseSpeed = playbackSpeedRef.current || 1;
            const nowMs = Date.now();
            if (rms < Math.max(0.011, threshold * 0.85)) {
              if (silenceSinceRef.current === null) silenceSinceRef.current = nowMs;
              if (nowMs - silenceSinceRef.current > 450) {
                const fastSpeed = Math.min(2.5, Math.max(baseSpeed, 2.2));
                if (Math.abs(htmlMediaRef.current.playbackRate - fastSpeed) > 0.05) {
                  htmlMediaRef.current.playbackRate = fastSpeed;
                }
              }
            } else {
              silenceSinceRef.current = null;
              if (Math.abs(htmlMediaRef.current.playbackRate - baseSpeed) > 0.05) {
                htmlMediaRef.current.playbackRate = baseSpeed;
              }
            }
          }
        }, 45);
      } else {
        silenceSinceRef.current = null;
        noiseGateGain.gain.setTargetAtTime(1.0, now, 0.04);
        if (htmlMediaRef.current && Math.abs(htmlMediaRef.current.playbackRate - safety.playbackSpeed) > 0.05) {
          htmlMediaRef.current.playbackRate = safety.playbackSpeed;
        }
      }

      if (!el.paused && ctx.state === 'suspended') {
        void ctx.resume().catch(() => undefined);
      }
    } catch {
      // ignore cross-origin audio graph limits
    }
    return () => {
      if (noiseGateRafRef.current !== null) {
        window.clearInterval(noiseGateRafRef.current);
        noiseGateRafRef.current = null;
      }
    };
  }, [
    isYouTube,
    isMp3Mode,
    isCorsSafeDirectSrc,
    media.id,
    directSrc,
    safety.eqPreset,
    safety.noiseFilter,
    safety.audioBoost,
    safety.playbackSpeed,
    batch1Prefs.autoSkipSilence,
    batch2Prefs,
    batch7Prefs.rumbleCutEnabled,
    batch7Prefs.rumbleCutHz,
    vocalFilterOverride,
  ]);

  useEffect(() => {
    if (isMp3Mode || !isPlaying) return;
    const timer = window.setInterval(() => {
      if (Date.now() < seekGuardUntilRef.current) return;
      let t = 0;
      if (isYouTube && ytPlayerRef.current?.getCurrentTime) {
        t = Number(ytPlayerRef.current.getCurrentTime()) || 0;
      } else if (htmlMediaRef.current) {
        t = htmlMediaRef.current.currentTime || 0;
      }
      const sec = Math.floor(t);
      setCurrentSec(sec);
      if (
        safety.abLoopA !== null &&
        safety.abLoopB !== null &&
        safety.abLoopB > safety.abLoopA &&
        t >= safety.abLoopB
      ) {
        seekTo(safety.abLoopA);
      }
    }, 350);
    return () => window.clearInterval(timer);
  }, [isMp3Mode, isPlaying, isYouTube, safety.abLoopA, safety.abLoopB]);

  const showHudToast = (label: string) => {
    setHudToast(label);
    if (hudToastTimerRef.current !== null) {
      window.clearTimeout(hudToastTimerRef.current);
    }
    hudToastTimerRef.current = window.setTimeout(() => {
      setHudToast(null);
      hudToastTimerRef.current = null;
    }, 900);
  };

  const handleCopyMediaLink = async () => {
    const rawDirect =
      media.source !== 'YOUTUBE' &&
      media.source !== 'OFFLINE_LOCAL' &&
      media.streamUrl &&
      /^https:\/\//i.test(media.streamUrl)
        ? media.streamUrl
        : null;
    const isYtId = /^[A-Za-z0-9_-]{11}$/.test(String(media.id || '').trim());
    if (media.source === 'OFFLINE_LOCAL' && !rawDirect && !isYtId) {
      showHudToast('Offline file has no share link');
      return;
    }
    const targetUrl = rawDirect || buildSafeShareUrl(media.id, media.title).url;

    let copied = false;
    if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
      try {
        await navigator.clipboard.writeText(targetUrl);
        copied = true;
      } catch {
        copied = false;
      }
    }
    if (!copied && typeof document !== 'undefined') {
      try {
        const tempInput = document.createElement('textarea');
        tempInput.value = targetUrl;
        tempInput.setAttribute('readonly', '');
        tempInput.style.position = 'fixed';
        tempInput.style.opacity = '0';
        tempInput.style.pointerEvents = 'none';
        document.body.appendChild(tempInput);
        tempInput.select();
        copied = document.execCommand('copy');
        document.body.removeChild(tempInput);
      } catch {
        copied = false;
      }
    }

    if (copied) {
      setShareCopied(true);
      if (shareCopiedTimerRef.current !== null) {
        window.clearTimeout(shareCopiedTimerRef.current);
      }
      shareCopiedTimerRef.current = window.setTimeout(() => {
        setShareCopied(false);
        shareCopiedTimerRef.current = null;
      }, 2000);
      showHudToast('Link copied!');
    } else {
      showHudToast('Could not copy link');
    }
  };

  useEffect(() => {
    setShareCopied(false);
    if (shareCopiedTimerRef.current !== null) {
      window.clearTimeout(shareCopiedTimerRef.current);
      shareCopiedTimerRef.current = null;
    }
  }, [media.id]);

  useEffect(() => {
    return () => {
      if (hudToastTimerRef.current !== null) {
        window.clearTimeout(hudToastTimerRef.current);
      }
      if (shareCopiedTimerRef.current !== null) {
        window.clearTimeout(shareCopiedTimerRef.current);
      }
    };
  }, []);

  useEffect(() => {
    if (!sleepPauseNonce) return;
    if (htmlMediaRef.current && !htmlMediaRef.current.paused) {
      htmlMediaRef.current.pause();
    }
    try {
      ytPlayerRef.current?.pauseVideo?.();
    } catch {
      // ignore
    }
    setIsPlaying(false);
    showHudToast('Sleep Timer • Paused');
  }, [sleepPauseNonce]);

  const seekTo = (sec: number) => {
    const safeSec = Math.max(0, Math.floor(sec));
    seekGuardUntilRef.current = Date.now() + 900;
    if (isYouTube && ytPlayerRef.current?.seekTo) {
      ytPlayerRef.current.seekTo(safeSec, true);
    } else if (htmlMediaRef.current) {
      htmlMediaRef.current.currentTime = safeSec;
    }
    setCurrentSec(safeSec);
  };

  const seekRelative = (deltaSec: number) => {
    if (isMp3Mode) {
      const baseSec = Math.floor(bgPlayback.currentTimeSec || 0);
      const nextSec = Math.max(0, baseSec + deltaSec);
      onSeekMp3(nextSec);
    } else if (isYouTube && ytPlayerRef.current?.getCurrentTime) {
      const baseSec = Number(ytPlayerRef.current.getCurrentTime() || currentSec || 0);
      seekTo(Math.max(0, baseSec + deltaSec));
    } else if (htmlMediaRef.current) {
      const baseSec = Number(htmlMediaRef.current.currentTime || currentSec || 0);
      const dur = Number(htmlMediaRef.current.duration || 0);
      const target = Math.max(0, dur > 0 ? Math.min(dur, baseSec + deltaSec) : baseSec + deltaSec);
      seekTo(target);
    } else {
      seekTo(Math.max(0, currentSec + deltaSec));
    }
    showHudToast(deltaSec > 0 ? `+${deltaSec}s` : `${deltaSec}s`);
  };

  const showGestureHud = (label: string) => {
    setGestureHud(label);
    if (gestureHudTimerRef.current !== null) window.clearTimeout(gestureHudTimerRef.current);
    gestureHudTimerRef.current = window.setTimeout(() => setGestureHud(null), 900);
  };

  const stepSeekExact = (deltaSec: number) => {
    if (isMp3Mode) {
      onSeekMp3(Math.max(0, (bgPlayback.currentTimeSec || 0) + deltaSec));
      showGestureHud(deltaSec > 0 ? `+${deltaSec.toFixed(deltaSec < 1 ? 2 : 0)}s` : `${deltaSec.toFixed(Math.abs(deltaSec) < 1 ? 2 : 0)}s`);
      return;
    }
    if (isYouTube && ytPlayerRef.current?.getCurrentTime && ytPlayerRef.current?.seekTo) {
      const cur = Number(ytPlayerRef.current.getCurrentTime() || currentSec || 0);
      const next = Math.max(0, cur + deltaSec);
      ytPlayerRef.current.seekTo(next, true);
      setCurrentSec(Math.floor(next));
      showGestureHud(deltaSec > 0 ? `+${deltaSec.toFixed(deltaSec < 1 ? 2 : 0)}s` : `${deltaSec.toFixed(Math.abs(deltaSec) < 1 ? 2 : 0)}s`);
      return;
    }
    const el = htmlMediaRef.current;
    if (el) {
      const dur = Number.isFinite(el.duration) && el.duration > 0 ? el.duration : Infinity;
      const next = Math.max(0, Math.min(dur, el.currentTime + deltaSec));
      seekGuardUntilRef.current = Date.now() + 700;
      el.currentTime = next;
      setCurrentSec(Math.floor(next));
      showGestureHud(deltaSec > 0 ? `+${deltaSec.toFixed(deltaSec < 1 ? 2 : 0)}s` : `${deltaSec.toFixed(Math.abs(deltaSec) < 1 ? 2 : 0)}s`);
    }
  };

  const updateBatch1Prefs = (patch: Partial<Batch1PlayerPrefs>) => {
    setBatch1Prefs((prev) => {
      const next = { ...prev, ...patch };
      if (patch.repeatTarget !== undefined) {
        repeatCompletedRef.current = 0;
        setRepeatCompletedCount(0);
      }
      return next;
    });
  };

  const handleTrackEnded = () => {
    const nextCompleted = repeatCompletedRef.current + 1;
    const action = resolveEndedRepeatAction(nextCompleted, batch1PrefsRef.current.repeatTarget);
    if (action === 'repeat') {
      repeatCompletedRef.current = nextCompleted;
      setRepeatCompletedCount(nextCompleted);
      if (isYouTube && ytPlayerRef.current?.seekTo) {
        ytPlayerRef.current.seekTo(0, true);
        ytPlayerRef.current.playVideo?.();
      } else if (htmlMediaRef.current) {
        htmlMediaRef.current.currentTime = 0;
        void htmlMediaRef.current.play().catch(() => undefined);
      }
      setIsPlaying(true);
      showGestureHud(
        batch1PrefsRef.current.repeatTarget === 0
          ? `Loop #${nextCompleted + 1}`
          : `Repeat ${nextCompleted + 1}/${batch1PrefsRef.current.repeatTarget}`,
      );
      return;
    }
    if (action === 'stop') {
      repeatCompletedRef.current = 0;
      setRepeatCompletedCount(0);
      setIsPlaying(false);
      showGestureHud(`Repeat complete (${batch1PrefsRef.current.repeatTarget}x)`);
      return;
    }
    if (batch1PrefsRef.current.autoplayCountdownEnabled) {
      setAutoplayCountdownSec(5);
      return;
    }
    onVideoEndedRef.current();
  };
  handleTrackEndedRef.current = handleTrackEnded;

  const beginUnlockHold = () => {
    if (unlockTimerRef.current !== null) window.clearTimeout(unlockTimerRef.current);
    if (unlockRafRef.current !== null) window.cancelAnimationFrame(unlockRafRef.current);
    const startMs = Date.now();
    const holdMs = 650;
    const tick = () => {
      const pct = Math.min(100, ((Date.now() - startMs) / holdMs) * 100);
      setUnlockProgressPct(pct);
      if (pct < 100) {
        unlockRafRef.current = window.requestAnimationFrame(tick);
      }
    };
    unlockRafRef.current = window.requestAnimationFrame(tick);
    unlockTimerRef.current = window.setTimeout(() => {
      setTouchLocked(false);
      setUnlockProgressPct(0);
      showGestureHud('Unlocked');
    }, holdMs);
  };

  const cancelUnlockHold = () => {
    if (unlockTimerRef.current !== null) {
      window.clearTimeout(unlockTimerRef.current);
      unlockTimerRef.current = null;
    }
    if (unlockRafRef.current !== null) {
      window.cancelAnimationFrame(unlockRafRef.current);
      unlockRafRef.current = null;
    }
    setUnlockProgressPct(0);
  };

  const handleStageTouchStart = (e: React.TouchEvent<HTMLDivElement>) => {
    if (touchLocked || isMinimized || isMp3Mode) return;
    if (e.touches.length === 2 && !isYouTube) {
      const dx = e.touches[0].clientX - e.touches[1].clientX;
      const dy = e.touches[0].clientY - e.touches[1].clientY;
      pinchStartDistRef.current = Math.hypot(dx, dy);
      pinchStartScaleRef.current = pinchScale;
      gestureStateRef.current = null;
      return;
    }
    if (e.touches.length === 1) {
      const t = e.touches[0];
      const rect = e.currentTarget.getBoundingClientRect();
      // Leave top corners and bottom control strip untouched
      if (t.clientY - rect.top < 48 || rect.bottom - t.clientY < 56) return;
      const originVol =
        htmlMediaRef.current?.volume ??
        Math.min(1, Math.max(0, Number(ytPlayerRef.current?.getVolume?.() ?? 100) / 100));
      gestureStateRef.current = {
        startX: t.clientX,
        startY: t.clientY,
        mode: 'none',
        originBright: gestureBrightness,
        originVol,
        originSec: currentSec,
        pendingSeekSec: null,
        moved: false,
      };
    }
  };

  const handleStageTouchMove = (e: React.TouchEvent<HTMLDivElement>) => {
    if (touchLocked || isMinimized || isMp3Mode) return;
    if (e.touches.length === 2 && pinchStartDistRef.current && !isYouTube) {
      const dx = e.touches[0].clientX - e.touches[1].clientX;
      const dy = e.touches[0].clientY - e.touches[1].clientY;
      const dist = Math.hypot(dx, dy);
      const next = Math.min(2.5, Math.max(1, pinchStartScaleRef.current * (dist / pinchStartDistRef.current)));
      setPinchScale(next);
      showGestureHud(`Zoom ${next.toFixed(1)}x`);
      return;
    }
    const st = gestureStateRef.current;
    if (!st || e.touches.length !== 1) return;
    const t = e.touches[0];
    const dx = t.clientX - st.startX;
    const dy = t.clientY - st.startY;
    if (st.mode === 'none') {
      if (Math.hypot(dx, dy) < 14) return;
      st.moved = true;
      if (Math.abs(dx) > Math.abs(dy) * 1.2) {
        st.mode = 'seek';
      } else {
        const rect = e.currentTarget.getBoundingClientRect();
        st.mode = st.startX - rect.left < rect.width * 0.5 ? 'bright' : 'vol';
      }
    }
    if (st.mode === 'bright') {
      const nextBright = Math.min(1.25, Math.max(0.25, st.originBright - dy / 220));
      setGestureBrightness(nextBright);
      showGestureHud(`Brightness ${Math.round(nextBright * 100)}%`);
    } else if (st.mode === 'vol') {
      const nextVol = Math.min(1, Math.max(0, st.originVol - dy / 220));
      if (htmlMediaRef.current) {
        htmlMediaRef.current.muted = nextVol <= 0.01;
        htmlMediaRef.current.volume = nextVol;
      } else if (ytPlayerRef.current?.setVolume) {
        ytPlayerRef.current.setVolume(Math.round(nextVol * 100));
      }
      showGestureHud(`Volume ${Math.round(nextVol * 100)}%`);
    } else if (st.mode === 'seek') {
      const delta = Math.round(dx / 5);
      const target = Math.max(0, st.originSec + delta);
      st.pendingSeekSec = target;
      showGestureHud(`Seek ${delta >= 0 ? `+${delta}` : delta}s`);
    }
  };

  const handleStageTouchEnd = (e: React.TouchEvent<HTMLDivElement>) => {
    if (pinchStartDistRef.current && e.touches.length < 2) {
      pinchStartDistRef.current = null;
    }
    const st = gestureStateRef.current;
    gestureStateRef.current = null;
    if (!st || touchLocked || isMinimized || isMp3Mode) return;
    if (st.mode === 'seek' && st.pendingSeekSec !== null) {
      seekTo(st.pendingSeekSec);
      return;
    }
    if (!st.moved && e.changedTouches.length === 1) {
      const rect = e.currentTarget.getBoundingClientRect();
      const side: 'left' | 'right' =
        e.changedTouches[0].clientX - rect.left < rect.width * 0.5 ? 'left' : 'right';
      const now = Date.now();
      if (now - lastTapRef.current.time < 320 && lastTapRef.current.side === side) {
        const delta = side === 'left' ? -batch1Prefs.doubleTapSeekSec : batch1Prefs.doubleTapSeekSec;
        seekRelative(delta);
        lastTapRef.current = { time: 0, side };
      } else {
        lastTapRef.current = { time: now, side };
      }
    }
  };

  // #51 Hold-to-2x Speed Gesture (non-conflicting pointer hold)
  const cancelHold2x = () => {
    if (hold2xTimerRef.current !== null) {
      window.clearTimeout(hold2xTimerRef.current);
      hold2xTimerRef.current = null;
    }
    hold2xOriginRef.current = null;
    setHold2xActive(false);
  };
  const handleStagePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!batch6Prefs.holdTo2xEnabled || touchLocked || isMinimized || isMp3Mode) return;
    if (e.button !== 0 && e.pointerType === 'mouse') return;
    const rect = e.currentTarget.getBoundingClientRect();
    if (e.clientY - rect.top < 52 || rect.bottom - e.clientY < 60) return;
    cancelHold2x();
    hold2xOriginRef.current = { x: e.clientX, y: e.clientY };
    hold2xTimerRef.current = window.setTimeout(() => {
      hold2xTimerRef.current = null;
      setHold2xActive(true);
    }, 380);
  };
  const handleStagePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    const origin = hold2xOriginRef.current;
    if (!origin || hold2xActive) return;
    if (Math.hypot(e.clientX - origin.x, e.clientY - origin.y) > 12) {
      cancelHold2x();
    }
  };

  const effectiveIsPlaying = isMp3Mode ? bgPlayback.isPlaying : isPlaying;

  const togglePlayPause = () => {
    if (isMp3Mode) {
      onToggleMp3PlayPause();
      return;
    }
    if (isYouTube) {
      const nextPlaying = !isPlaying;
      setIsPlaying(nextPlaying);
      const yt = ytPlayerRef.current;
      if (yt) {
        try {
          if (nextPlaying) {
            yt.playVideo?.();
          } else {
            yt.pauseVideo?.();
          }
        } catch {
          // ignore
        }
        return;
      }
      // Fallback: postMessage directly to the embedded YouTube iframe if YT.Player hasn't finished binding yet
      const iframe = ytHostRef.current?.querySelector('iframe');
      if (iframe?.contentWindow) {
        try {
          iframe.contentWindow.postMessage(
            JSON.stringify({
              event: 'command',
              func: nextPlaying ? 'playVideo' : 'pauseVideo',
              args: '',
            }),
            '*',
          );
        } catch {
          // ignore
        }
      }
      return;
    }
    const el = htmlMediaRef.current;
    if (!el) return;
    if (el.paused) {
      setIsPlaying(true);
      el.play()
        .then(() => {
          setNeedsUserTap(false);
          setIsPlaying(true);
        })
        .catch(() => {
          setIsPlaying(false);
          setNeedsUserTap(true);
        });
    } else {
      el.pause();
      setIsPlaying(false);
    }
  };

  const toggleMuteShortcut = () => {
    if (isYouTube && ytPlayerRef.current) {
      const nextMuted = !isMutedShortcut;
      try {
        if (nextMuted) ytPlayerRef.current.mute?.();
        else ytPlayerRef.current.unMute?.();
      } catch {
        // ignore
      }
      setIsMutedShortcut(nextMuted);
      showHudToast(nextMuted ? 'Muted' : 'Unmuted');
      return;
    }
    const el = htmlMediaRef.current;
    if (!el) return;
    el.muted = !el.muted;
    setIsMutedShortcut(el.muted);
    showHudToast(el.muted ? 'Muted' : 'Unmuted');
  };

  const toggleFullscreenShortcut = () => {
    const target = stageWrapperRef.current || htmlMediaRef.current;
    if (!target) return;
    try {
      if (document.fullscreenElement) {
        void document.exitFullscreen?.();
        showHudToast('Exit Fullscreen');
      } else {
        void target.requestFullscreen?.();
        showHudToast('Fullscreen');
      }
    } catch {
      // ignore fullscreen denial
    }
  };

  const shortcutsStateRef = useRef({
    togglePlayPause,
    seekRelative,
    toggleMuteShortcut,
    toggleFullscreenShortcut,
    onCycleSpeed,
    effectiveIsPlaying,
    playbackSpeed: safety.playbackSpeed,
  });
  shortcutsStateRef.current = {
    togglePlayPause,
    seekRelative,
    toggleMuteShortcut,
    toggleFullscreenShortcut,
    onCycleSpeed,
    effectiveIsPlaying,
    playbackSpeed: safety.playbackSpeed,
  };

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.ctrlKey || e.metaKey || e.altKey) return;
      const target = e.target as HTMLElement | null;
      if (
        target &&
        (target.tagName === 'INPUT' ||
          target.tagName === 'TEXTAREA' ||
          target.tagName === 'SELECT' ||
          target.isContentEditable)
      ) {
        return;
      }
      const key = e.key;
      const lower = key.toLowerCase();
      const s = shortcutsStateRef.current;
      if (key === ' ' || lower === 'k') {
        e.preventDefault();
        s.togglePlayPause();
        showHudToast(s.effectiveIsPlaying ? 'Paused' : 'Playing');
      } else if (lower === 'j' || key === 'ArrowLeft') {
        e.preventDefault();
        s.seekRelative(-10);
      } else if (lower === 'l' || key === 'ArrowRight') {
        e.preventDefault();
        s.seekRelative(10);
      } else if (lower === 'm') {
        e.preventDefault();
        s.toggleMuteShortcut();
      } else if (lower === 'f') {
        e.preventDefault();
        s.toggleFullscreenShortcut();
      } else if (key === '>' || key === '<') {
        e.preventDefault();
        s.onCycleSpeed();
        const steps = [0.75, 1, 1.25, 1.5, 2];
        const next = steps.find((v) => v > s.playbackSpeed + 0.01) || steps[0];
        showHudToast(`${next}x`);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, []);

  const activeCueInfo = useMemo(() => {
    if (!isDubActive || !autoDub.cues.length) return null;
    for (let i = autoDub.cues.length - 1; i >= 0; i--) {
      const c = autoDub.cues[i];
      if (currentSec >= c.startSec && currentSec <= c.endSec + 1) {
        const gender =
          autoDub.voiceGender === 'male'
            ? 'male'
            : autoDub.voiceGender === 'female'
              ? 'female'
              : c.speakerGender || detectCueSpeakerGender(c.dubbedText, i, autoDub.voiceGender);
        return { cue: c, index: i, gender: gender as 'male' | 'female' };
      }
    }
    return null;
  }, [isDubActive, autoDub.cues, autoDub.voiceGender, currentSec]);
  const activeCue = activeCueInfo?.cue || null;
  const activeCueGender = activeCueInfo?.gender || 'male';

  const [availableVoices, setAvailableVoices] = useState<SpeechSynthesisVoice[]>(() => {
    if (typeof window === 'undefined' || !('speechSynthesis' in window)) return [];
    return window.speechSynthesis.getVoices?.() || [];
  });

  useEffect(() => {
    if (typeof window === 'undefined' || !('speechSynthesis' in window)) return;
    const syncVoices = () => {
      setAvailableVoices(window.speechSynthesis.getVoices?.() || []);
    };
    syncVoices();
    window.speechSynthesis.addEventListener?.('voiceschanged', syncVoices);
    return () => {
      window.speechSynthesis.removeEventListener?.('voiceschanged', syncVoices);
    };
  }, []);

  const missingDubVoiceNotice = useMemo(() => {
    if (!shouldSpeakDub) return '';
    if (typeof window === 'undefined' || !('speechSynthesis' in window)) {
      return 'Browser TTS voice engine is unavailable — captions only.';
    }
    const langObj = DUBBING_LANGUAGES.find((l) => l.code === autoDub.lang);
    const targetPrefix = String(langObj?.bcp47 || autoDub.lang || '')
      .toLowerCase()
      .split('-')[0];
    if (!targetPrefix) return '';
    if (!availableVoices.length) return '';
    const hasMatch = availableVoices.some((v) =>
      String(v.lang || '')
        .toLowerCase()
        .startsWith(targetPrefix),
    );
    if (hasMatch) return '';
    return `No ${langObj?.label || targetPrefix.toUpperCase()} voice installed on this device/browser. Captions work, but spoken dubbing needs a system ${langObj?.label || ''} TTS voice pack.`;
  }, [shouldSpeakDub, autoDub.lang, availableVoices]);

  useEffect(() => {
    if (!('speechSynthesis' in window)) return;
    if (!shouldSpeakDub || !isPlaying) {
      window.speechSynthesis.cancel();
      setIsDubSpeaking(false);
      return;
    }
    if (!activeCue) return;
    const cleanText = stripSpeakerGenderTag(activeCue.dubbedText);
    if (!cleanText) return;
    const key = `${activeCue.startSec}_${activeCueGender}_${cleanText}`;
    if (key === lastSpokenRef.current) return;
    lastSpokenRef.current = key;

    const langObj = DUBBING_LANGUAGES.find((l) => l.code === autoDub.lang);
    const utter = new SpeechSynthesisUtterance(cleanText);
    if (langObj?.bcp47) utter.lang = langObj.bcp47;
    const voices = availableVoices.length
      ? availableVoices
      : window.speechSynthesis.getVoices?.() || [];
    const matchedVoice = pickSpeechVoiceByGender(
      voices,
      langObj?.bcp47 || 'en-US',
      activeCueGender,
    );
    if (matchedVoice) {
      utter.voice = matchedVoice;
    }
    utter.pitch = activeCueGender === 'female' ? 1.14 : 0.88;
    const dubVoiceSpeed =
      typeof autoDub.voiceSpeed === 'number' && Number.isFinite(autoDub.voiceSpeed)
        ? Math.max(0.5, Math.min(2.0, autoDub.voiceSpeed))
        : 1.0;
    utter.rate = Math.max(
      0.5,
      Math.min(2.0, safety.playbackSpeed * dubVoiceSpeed * (activeCueGender === 'female' ? 1.05 : 1.01)),
    );
    utter.onstart = () => setIsDubSpeaking(true);
    utter.onend = () => setIsDubSpeaking(false);
    utter.onerror = () => setIsDubSpeaking(false);
    window.speechSynthesis.cancel();
    window.speechSynthesis.speak(utter);
  }, [
    activeCue,
    activeCueGender,
    availableVoices,
    shouldSpeakDub,
    isPlaying,
    autoDub.lang,
    autoDub.voiceSpeed,
    safety.playbackSpeed,
  ]);

  const handleSummarizeVideo = async () => {
    if (summaryBusy) return;
    setShowSummarizer(true);
    setSummaryBusy(true);
    setSummaryError('');
    summaryAbortRef.current?.abort();
    const ctrl = new AbortController();
    summaryAbortRef.current = ctrl;

    try {
      let captionLines: string[] = [];
      if (media.source !== 'OFFLINE_LOCAL' && /^[a-zA-Z0-9_-]{11}$/.test(media.id)) {
        const capBase = (apiBase || effectiveApiBase || '').replace(/\/+$/, '');
        const capRes = await fetch(
          `${capBase}/api/yt?action=captions&v=${encodeURIComponent(media.id)}`,
          { signal: ctrl.signal },
        ).catch(() => null);
        if (capRes && capRes.ok) {
          const capData = (await capRes.json().catch(() => ({}))) as {
            cues?: Array<{ startSec?: number; text?: string }>;
          };
          if (Array.isArray(capData.cues) && capData.cues.length > 0) {
            const stride = Math.max(1, Math.floor(capData.cues.length / 80));
            for (let i = 0; i < capData.cues.length && captionLines.length < 85; i += stride) {
              const c = capData.cues[i];
              const txt = String(c?.text || '').replace(/\s+/g, ' ').trim();
              if (txt) {
                captionLines.push(`[${formatSecondsToTimestamp(Number(c?.startSec || 0))}] ${txt}`);
              }
            }
          }
        }
      }

      const langName = getLanguageNameForPrompt(language);
      const summaryPrompt = [
        `Video Title: ${media.title}`,
        `Channel: ${media.channel}`,
        `Duration: ${media.durationText || (media.durationSec ? formatSecondsToTimestamp(media.durationSec) : 'Unknown')}`,
        `Output Language: ${langName}`,
        captionLines.length > 0
          ? `Real Video Captions:\n${captionLines.join('\n').slice(0, 9500)}`
          : 'No timed captions were returned by YouTube; summarize clearly from the title, channel, and duration while noting that captions were unavailable.',
        '',
        'Format strictly with these headings:',
        'Overall Summary:',
        '<2-4 clear sentences>',
        'Timestamp Breakdown:',
        '- MM:SS - <key moment based on captions or timeline>',
        'Step-by-Step Build / Key Guide:',
        '1. <concrete technical/build step or main takeaway>',
      ].join('\n');

      const aiRes = await askAutoRotatingAi({
        apiBase: apiBase || effectiveApiBase || '',
        prompt: summaryPrompt,
        customTrainingNotes: customAiTrainingNotes || '',
        language,
        task: 'summarize',
        signal: ctrl.signal,
      });

      const parsed = parseVideoSummaryResponse(aiRes.reply, {
        provider: aiRes.provider,
        model: aiRes.model,
      });
      setVideoSummary(parsed);
    } catch (err) {
      if ((err as Error).name !== 'AbortError') {
        setSummaryError(
          err instanceof Error ? err.message : 'Could not summarize this video right now.',
        );
      }
    } finally {
      setSummaryBusy(false);
    }
  };

  useEffect(() => {
    return () => {
      if ('speechSynthesis' in window) window.speechSynthesis.cancel();
    };
  }, []);

  const isAbActive =
    safety.abLoopA !== null && safety.abLoopB !== null && safety.abLoopB > safety.abLoopA;
  const blurLabel = getFaceBlurLabel(safety.faceBlurMode);
  const womenBlurOn = isWomenBlurEnabled(safety.faceBlurMode);
  const menBlurOn = isMenBlurEnabled(safety.faceBlurMode);
  const autoFaceBlurActive = needsAutoFaceDetection(safety.faceBlurMode);
  const qualityLabel =
    safety.downloadQuality === 'AUTO'
      ? 'Best'
      : safety.downloadQuality === 'HD_720'
        ? '720p'
        : '360p';

  const fmtTime = (sec: number) => {
    const s = Math.max(0, Math.floor(sec || 0));
    const m = Math.floor(s / 60);
    const r = s % 60;
    return `${m}:${String(r).padStart(2, '0')}`;
  };

  const isSleepActive = sleepTimerRemainingSec !== null || sleepTimerEndOfVideo;

  useEffect(() => {
    if (!isMinimized) {
      setMiniDragOffset({ x: 0, y: 0 });
    }
  }, [isMinimized, media.id]);

  const handleMiniDragPointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!isMinimized) return;
    e.preventDefault();
    const startX = e.clientX;
    const startY = e.clientY;
    miniDragStartRef.current = {
      pointerX: startX,
      pointerY: startY,
      originX: miniDragOffset.x,
      originY: miniDragOffset.y,
    };
    let latestDx = 0;
    let latestDy = 0;
    const onMove = (ev: PointerEvent) => {
      const st = miniDragStartRef.current;
      if (!st) return;
      latestDx = ev.clientX - st.pointerX;
      latestDy = ev.clientY - st.pointerY;
      const maxLeft = -Math.max(0, window.innerWidth - 368);
      const maxUp = -Math.max(0, window.innerHeight - 280);
      setMiniDragOffset({
        x: Math.min(80, Math.max(maxLeft, st.originX + latestDx)),
        y: Math.min(120, Math.max(maxUp, st.originY + latestDy)),
      });
    };
    const onUp = () => {
      miniDragStartRef.current = null;
      window.removeEventListener('pointermove', onMove);
      window.removeEventListener('pointerup', onUp);
      window.removeEventListener('pointercancel', onUp);
      // Quick swipe gestures: swipe down / swipe right dismisses; big swipe up without horizontal drag expands
      if (latestDy > 72 || latestDx > 110) {
        onClose();
      } else if (latestDy < -96 && Math.abs(latestDx) < 60 && Math.abs(latestDy) > 96) {
        onExpand?.();
      } else if (latestDy > 0 || latestDx > 0) {
        setMiniDragOffset({ x: 0, y: 0 });
      }
    };
    window.addEventListener('pointermove', onMove);
    window.addEventListener('pointerup', onUp);
    window.addEventListener('pointercancel', onUp);
  };

  const resumeStorageKey = 'trick_a4if_resume_positions_v1';
  const lastSavedResumeRef = useRef(0);
  const readSavedResumeSec = (id: string): number => {
    try {
      const raw = window.localStorage.getItem(resumeStorageKey);
      if (!raw) return 0;
      const map = JSON.parse(raw) as Record<string, number>;
      return Math.max(0, Math.floor(Number(map[id] || 0)));
    } catch {
      return 0;
    }
  };
  const writeSavedResumeSec = (id: string, sec: number, force = false) => {
    const now = Date.now();
    if (!force && now - lastSavedResumeRef.current < 5000) return;
    lastSavedResumeRef.current = now;
    try {
      const raw = window.localStorage.getItem(resumeStorageKey);
      const map: Record<string, number> = raw ? (JSON.parse(raw) as Record<string, number>) : {};
      if (sec <= 2) {
        delete map[id];
      } else {
        map[id] = Math.floor(sec);
      }
      const keys = Object.keys(map);
      if (keys.length > 80) {
        keys.slice(0, keys.length - 80).forEach((k) => delete map[k]);
      }
      window.localStorage.setItem(resumeStorageKey, JSON.stringify(map));
    } catch {
      // ignore storage quota errors
    }
    const effDur = bgPlayback.durationSec || media.durationSec || 0;
    let isIncognito = false;
    try {
      const rawB5 = window.localStorage.getItem('tricka4if_b5_privacy_v1');
      if (rawB5) isIncognito = Boolean((JSON.parse(rawB5) as { incognitoMode?: boolean }).incognitoMode);
    } catch {
      isIncognito = false;
    }
    if (!isIncognito) {
      recordContinueWatching(media, sec, effDur);
    }
  };

  useEffect(() => {
    const effDur = bgPlayback.durationSec || media.durationSec || 0;
    if (currentSec > 2 && (effDur <= 0 || currentSec < effDur - 5)) {
      writeSavedResumeSec(media.id, currentSec);
    }
  }, [media.id, media.durationSec, bgPlayback.durationSec, currentSec]);

  return (
    <section
      className={`player-shell${isMinimized ? ' player-shell-minimized' : ''}`}
      data-testid={isMinimized ? 'live-mini-player-shell' : 'expanded-player-shell'}
      style={
        isMinimized && (miniDragOffset.x !== 0 || miniDragOffset.y !== 0)
          ? { transform: `translate3d(${miniDragOffset.x}px, ${miniDragOffset.y}px, 0)` }
          : undefined
      }
    >
      {isMinimized && (
        <div
          className="player-mini-drag-bar"
          data-testid="floating-mini-player-drag-handle"
          onPointerDown={handleMiniDragPointerDown}
          title="Drag to move floating mini-player"
        >
          <span className="player-mini-drag-pill" />
        </div>
      )}
      <div
        className="player-stage-wrapper"
        ref={stageWrapperRef}
        style={
          !isMinimized && !isMp3Mode && batch6Prefs.ambientGlowEnabled && ambientRgb
            ? {
                boxShadow: `0 0 38px 2px rgba(${ambientRgb}, 0.34), 0 0 84px 6px rgba(${ambientRgb}, 0.16)`,
                transition: 'box-shadow 0.9s ease',
              }
            : undefined
        }
      >
        {!isMinimized && (
          <button
            type="button"
            className="player-stage-minimize-btn"
            data-testid="player-stage-minimize-btn"
            onClick={onMinimize}
            title="Minimize to mini-player (browse other videos)"
            aria-label="Minimize video to mini-player"
          >
            <ChevronDown size={20} />
          </button>
        )}
        {!isMinimized && (
          <div
            style={{
              position: 'absolute',
              top: 8,
              right: 8,
              zIndex: 35,
            }}
          >
            <PlayerOverflowMenu
              videoId={media.id}
              videoRef={htmlMediaRef}
              currentSec={currentSec}
              subtitleLang={subtitleLang}
              subtitleStatus={subtitleStatus}
              playbackSpeed={safety.playbackSpeed}
              abLoopA={safety.abLoopA}
              abLoopB={safety.abLoopB}
              vocalFilterOn={vocalFilterOverride}
              brightnessBoosted={brightnessBoosted}
              dataSaverOn={dataSaverOn}
              wifiOnlyOn={wifiOnlyOn}
              onSelectSubtitleLang={(code) => {
                setSubtitleLang(code);
                if (code === 'off') {
                  setSubtitleCues([]);
                  setTranslatedCueMap({});
                  setSubtitleStatus('');
                  return;
                }
                setSubtitleStatus('Loading captions…');
                void fetchVideoSubtitles(media.id, code).then((res) => {
                  if (!res.available) {
                    setSubtitleCues([]);
                    setTranslatedCueMap({});
                    setSubtitleStatus(res.message || 'No captions available.');
                    return;
                  }
                  setSubtitleSourceLang(res.activeLang || 'en');
                  setSubtitleCues(res.cues);
                  setSubtitleStatus('');
                  if (res.activeLang.slice(0, 2) !== code.slice(0, 2)) {
                    void translateCueWindow({
                      videoId: media.id,
                      sourceLang: res.activeLang || 'en',
                      targetLang: code,
                      cues: res.cues,
                      currentTimeMs: Math.round(currentSec * 1000),
                    }).then((tRes) => setTranslatedCueMap(tRes.translatedMap));
                  } else {
                    setTranslatedCueMap({});
                  }
                });
              }}
              onCycleSpeed={onCycleSpeed}
              onSeekSec={(sec) => (isMp3Mode ? onSeekMp3(sec) : seekTo(sec))}
              onToggleBrightness={() => setBrightnessBoosted((v) => !v)}
              onVolumeUp={() => {
                const el = htmlMediaRef.current;
                if (el) {
                  el.muted = false;
                  el.volume = Math.min(1, Math.round((el.volume + 0.15) * 100) / 100);
                }
              }}
              onToggleAbLoop={() => {
                if (safety.abLoopA === null) {
                  onUpdateAbLoop(Math.floor(currentSec), null);
                } else if (safety.abLoopB === null && currentSec > safety.abLoopA) {
                  onUpdateAbLoop(safety.abLoopA, Math.floor(currentSec));
                } else {
                  onUpdateAbLoop(null, null);
                }
              }}
              onToggleDataSaver={setDataSaverOn}
              onToggleWifiOnly={setWifiOnlyOn}
              onToggleVocalFilter={() => {
                const next = !vocalFilterOverride;
                setVocalFilterOverride(next);
                return !isYouTube && !isMp3Mode && isCorsSafeDirectSrc;
              }}
              onTogglePiP={onMinimize}
              isYouTube={isYouTube}
              isMp3Mode={isMp3Mode}
              noiseFilterOn={safety.noiseFilter}
              womenBlurOn={womenBlurOn}
              menBlurOn={menBlurOn}
              faceBlurMode={safety.faceBlurMode}
              sleepTimerActive={isSleepActive}
              needsDirectStreamUnlock={
                safety.noiseFilter ||
                safety.eqPreset !== 'FLAT' ||
                safety.audioBoost > 1.05 ||
                needsAutoFaceDetection(safety.faceBlurMode)
              }
              onToggleNoiseFilter={
                onToggleNoiseFilter
                  ? () => {
                      onToggleNoiseFilter();
                      showHudToast(
                        !safety.noiseFilter
                          ? `${t(language, 'noiseFilter')}: ON`
                          : `${t(language, 'noiseFilter')}: OFF`,
                      );
                    }
                  : undefined
              }
              onToggleWomenFaceBlur={features.faceBlur ? onToggleWomenFaceBlur : undefined}
              onToggleMenFaceBlur={features.faceBlur ? onToggleMenFaceBlur : undefined}
              onCycleFaceBlur={features.faceBlur ? onCycleFaceBlur : undefined}
              onOpenSleepTimer={onSetSleepTimerMinutes ? () => setShowSleepPanel((v) => !v) : undefined}
              onOpenDubPanel={features.autoDub ? () => setShowDubPanel((v) => !v) : undefined}
              onRefreshPlayback={
                media.source === 'YOUTUBE' ? () => onRetryDirectStream(media, currentSec) : undefined
              }
              onStartBackgroundPlay={
                features.backgroundAudio
                  ? () =>
                      onStartBackgroundPlay(
                        media,
                        isMp3Mode ? Math.floor(bgPlayback.currentTimeSec || 0) : currentSec,
                      )
                  : undefined
              }
              onSetBlurOff={() => {
                if (safety.faceBlurMode === 'WOMEN_FACES') onToggleWomenFaceBlur();
                else if (safety.faceBlurMode === 'MEN_FACES') onToggleMenFaceBlur();
                else if (safety.faceBlurMode !== 'OFF') onCycleFaceBlur();
              }}
              batch1Slot={
                <Batch1ControlsSheet
                  prefs={batch1Prefs}
                  onUpdatePrefs={updateBatch1Prefs}
                  currentSec={currentSec}
                  isDirectStreamReady={!isYouTube && Boolean(htmlMediaRef.current && htmlMediaRef.current.readyState >= 2)}
                  isCorsSafeDirectSrc={isCorsSafeDirectSrc}
                  repeatCompletedCount={repeatCompletedCount}
                  bookmarks={bookmarks}
                  onAddBookmark={(note) => {
                    const updated = addTimestampBookmark(media.id, media.title, currentSec, note);
                    setBookmarks(updated);
                    showGestureHud('Bookmark saved');
                  }}
                  onDeleteBookmark={(id) => {
                    setBookmarks(removeTimestampBookmark(media.id, id));
                  }}
                  onJumpToSec={(sec) => (isMp3Mode ? onSeekMp3(sec) : seekTo(sec))}
                  onStepSeek={stepSeekExact}
                  onCaptureSnapshot={async () => {
                    if (isYouTube) {
                      return {
                        ok: false,
                        message: 'Unavailable on embedded player — use direct MP4 stream.',
                      };
                    }
                    const res = await captureVideoFrameSnapshot(htmlMediaRef.current, media.title);
                    if (res.ok) return { ok: true, message: `Saved ${res.filename}` };
                    return { ok: false, message: res.reason };
                  }}
                  onActivateTouchLock={() => {
                    setTouchLocked(true);
                    showGestureHud('Screen locked');
                  }}
                  subtitleCues={subtitleCues}
                  translatedCueMap={translatedCueMap}
                />
              }
              batch2Slot={
                <Batch2AudioSheet
                  prefs={batch2Prefs}
                  onUpdatePrefs={updateBatch2Prefs}
                  isCorsSafeDirectSrc={isCorsSafeDirectSrc}
                  isYouTube={isYouTube}
                  isMp3Mode={isMp3Mode}
                  onOpenDrivingMode={() => setShowDrivingMode(true)}
                />
              }
              batch3Slot={
                <Batch3PlayerSheet
                  prefs={batch3Prefs}
                  onUpdatePrefs={updateBatch3Prefs}
                  bilingualCaptions={Boolean(safety.bilingualCaptions)}
                  onToggleBilingualCaptions={onToggleBilingualCaptions}
                  hasSubtitleCues={subtitleCues.length > 0}
                  onExportSubtitles={(format) =>
                    downloadSubtitleFile(
                      media.title,
                      format,
                      subtitleCues,
                      translatedCueMap,
                      Boolean(safety.bilingualCaptions),
                    )
                  }
                />
              }
              batch6Slot={
                <Batch6PlayerSheet
                  prefs={batch6Prefs}
                  onUpdatePrefs={updateBatch6Prefs}
                  activeSpeed={effectivePlaybackSpeed}
                  onSelectSpeed={(spd) => {
                    setBatch6SpeedOverride(spd);
                    showGestureHud(`${spd}×`);
                  }}
                  volumePct={Math.round(fineVolumePct ?? targetVolumePct)}
                  onStepVolume={(delta) => {
                    const base = fineVolumePct ?? targetVolumePct;
                    const next = Math.max(0, Math.min(100, Math.round(base + delta)));
                    setFineVolumePct(next);
                    showGestureHud(`Volume ${next}%`);
                  }}
                  currentSec={currentSec}
                  durationSec={
                    (htmlMediaRef.current && Number.isFinite(htmlMediaRef.current.duration) && htmlMediaRef.current.duration > 0
                      ? htmlMediaRef.current.duration
                      : 0) ||
                    bgPlayback.durationSec ||
                    media.durationSec ||
                    0
                  }
                  isYouTube={isYouTube}
                  isCorsSafeDirectSrc={isCorsSafeDirectSrc}
                  trim={trackTrim}
                  onUpdateTrim={(next) => setTrackTrim(saveTrackTrim(media.id, next))}
                  chaptersText={chaptersText}
                  chapters={chapters}
                  onSaveChaptersText={(text) => {
                    saveChaptersText(media.id, text);
                    setChaptersText(text);
                  }}
                  onJumpToSec={(sec) => (isMp3Mode ? onSeekMp3(sec) : seekTo(sec))}
                  abLoopA={safety.abLoopA}
                  abLoopB={safety.abLoopB}
                  abClips={abClips}
                  onSaveAbClip={(label) => {
                    if (safety.abLoopA === null || safety.abLoopB === null || safety.abLoopB <= safety.abLoopA) return;
                    addAbClipBookmark({
                      videoId: media.id,
                      videoTitle: media.title,
                      channel: media.channel,
                      thumbnailUrl: media.thumbnailUrl,
                      startSec: safety.abLoopA,
                      endSec: safety.abLoopB,
                      label,
                    });
                    setAbClips(loadAbClipBookmarks(media.id));
                    showGestureHud('Clip saved');
                  }}
                  onApplyAbClip={(clip) => {
                    onUpdateAbLoop(clip.startSec, clip.endSec);
                    seekTo(clip.startSec);
                    showGestureHud(`Loop ${formatClock(clip.startSec)}–${formatClock(clip.endSec)}`);
                  }}
                  onDeleteAbClip={(clipId) => {
                    removeAbClipBookmark(clipId);
                    setAbClips(loadAbClipBookmarks(media.id));
                  }}
                />
              }
              batch7Slot={
                <Batch7AudioSheet
                  prefs={batch7Prefs}
                  onUpdatePrefs={updateBatch7Prefs}
                  isCorsSafeDirectSrc={isCorsSafeDirectSrc}
                  isYouTube={isYouTube}
                  isLiked={currentLiked}
                  likedCount={likedTracksCount}
                  onToggleLike={() => {
                    const res = toggleLikedTrack(media);
                    setCurrentLiked(res.liked);
                    setLikedTracksCount(res.tracks.length);
                    showGestureHud(res.liked ? 'Added to Liked' : 'Removed from Liked');
                  }}
                  onShuffleLiked={() => {
                    const all = loadLikedTracks();
                    if (!all.length) return;
                    onShuffleLikedMix?.(all);
                  }}
                  onPlayLocalFile={(file) => onPlayLocalFile?.(file)}
                  customEqPresets={customEqPresets}
                  onSaveEqPreset={(name) => {
                    const next = saveCustomEqPreset({
                      name,
                      manualBassDb: batch2Prefs.manualBassDb,
                      manualVocalDb: batch2Prefs.manualVocalDb,
                      loudnessNormalize: batch2Prefs.loudnessNormalize,
                      slowedReverb: batch2Prefs.slowedReverb,
                      rumbleCutEnabled: batch7Prefs.rumbleCutEnabled,
                      rumbleCutHz: batch7Prefs.rumbleCutHz,
                    });
                    setCustomEqPresets(next);
                    showGestureHud(`Saved EQ "${name}"`);
                  }}
                  onApplyEqPreset={(p) => {
                    updateBatch2Prefs({
                      ...batch2Prefs,
                      manualBassDb: p.manualBassDb,
                      manualVocalDb: p.manualVocalDb,
                      loudnessNormalize: p.loudnessNormalize,
                      slowedReverb: p.slowedReverb,
                    });
                    updateBatch7Prefs({
                      ...batch7Prefs,
                      rumbleCutEnabled: p.rumbleCutEnabled,
                      rumbleCutHz: p.rumbleCutHz,
                    });
                    showGestureHud(`EQ: ${p.name}`);
                  }}
                  onDeleteEqPreset={(id) => setCustomEqPresets(deleteCustomEqPreset(id))}
                  lyricsNote={lyricsNote}
                  onSaveLyricsNote={(text) => {
                    saveLyricsNote(media.id, text);
                    setLyricsNote(text);
                  }}
                  channelName={media.channel}
                  savedChannelSpeed={savedChannelSpeed}
                  activeSpeed={effectivePlaybackSpeed}
                  onSaveChannelSpeed={(spd) => {
                    saveSpeedForChannel(media.channel, spd);
                    setSavedChannelSpeed(spd);
                    showGestureHud(spd ? `Channel ${spd}× saved` : 'Channel speed cleared');
                  }}
                />
              }
            />
          </div>
        )}
        <div
          className={isMp3Mode ? 'player-stage mp3-mode-stage' : 'player-stage'}
          style={
            !isMp3Mode && (brightnessBoosted || Math.abs(gestureBrightness - 1) > 0.01)
              ? {
                  filter: `brightness(${((brightnessBoosted ? 1.25 : 1) * gestureBrightness).toFixed(2)})`,
                }
              : undefined
          }
          onTouchStart={handleStageTouchStart}
          onTouchMove={handleStageTouchMove}
          onTouchEnd={handleStageTouchEnd}
          onPointerDown={handleStagePointerDown}
          onPointerMove={handleStagePointerMove}
          onPointerUp={cancelHold2x}
          onPointerCancel={cancelHold2x}
          onPointerLeave={cancelHold2x}
        >
          {isMp3Mode ? (
            <div className="mp3-audio-stage">
              <span className={`mp3-status-pill ${bgPlayback.error ? 'is-error' : ''}`}>
                <Music size={12} /> MP3 AUDIO MODE • VIDEO OFF • BACKGROUND ACTIVE
              </span>
              <div className="mp3-cover-wrap">
                {media.thumbnailUrl ? (
                  <img src={media.thumbnailUrl} alt={media.title} />
                ) : (
                  <div
                    style={{
                      width: '100%',
                      height: '100%',
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                    }}
                  >
                    <Headphones size={36} color="var(--secondary)" />
                  </div>
                )}
              </div>
              <div className="mp3-track-title" title={media.title}>
                {media.title}
              </div>
              <div className={`card-meta mp3-status-text ${bgPlayback.error ? 'is-error' : ''}`}>
                {bgPlayback.error
                  ? bgPlayback.error
                  : bgPlayback.isPreparing
                    ? 'Connecting MP3 audio stream…'
                    : bgPlayback.isPlaying
                      ? bgPlayback.playbackEngine === 'embed'
                        ? 'Playing audio-only mode (video OFF • continues in background)'
                        : 'Playing audio in MP3 mode (continues in background)'
                      : 'Audio paused — tap Play'}
              </div>
              {(bgPlayback.durationSec || media.durationSec || 0) > 0 ? (
                (() => {
                  const effDur = Math.floor(bgPlayback.durationSec || media.durationSec || 0);
                  return (
                    <div className="mp3-seek-row">
                      <span>{fmtTime(bgPlayback.currentTimeSec || 0)}</span>
                      <input
                        type="range"
                        aria-label="MP3 playback position"
                        min={0}
                        max={effDur}
                        value={Math.min(effDur, Math.floor(bgPlayback.currentTimeSec || 0))}
                        onChange={(e) => onSeekMp3(Number(e.target.value))}
                      />
                      <span>{fmtTime(effDur)}</span>
                    </div>
                  );
                })()
              ) : null}
              <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', justifyContent: 'center' }}>
                <button
                  className="icon-btn primary"
                  disabled={bgPlayback.isPreparing}
                  onClick={onToggleMp3PlayPause}
                >
                  {bgPlayback.isPlaying ? <Pause size={15} /> : <Play size={15} />}
                  {bgPlayback.isPreparing
                    ? 'Connecting…'
                    : bgPlayback.autoplayBlocked
                      ? 'Play MP3'
                      : bgPlayback.error
                        ? 'Retry MP3'
                        : bgPlayback.isPlaying
                          ? 'Pause MP3'
                          : 'Play MP3'}
                </button>
                <button className="icon-btn" onClick={onNext}>
                  <SkipForward size={15} /> Next
                </button>
                {features.mp4Mode && (
                  <button className="icon-btn" onClick={() => onSwitchPlaybackMode('MP4')}>
                    <Film size={15} /> Switch to MP4 Video
                  </button>
                )}
              </div>
            </div>
          ) : (
            <>
              {!isVideoReady && !embedError && media.thumbnailUrl && (
                <div className="player-poster-backdrop" aria-hidden="true">
                  <img src={media.thumbnailUrl} alt="" />
                  <div className="player-poster-badge">Loading stream…</div>
                </div>
              )}

              <div
                id="tricka4if-yt-iframe-host"
                ref={ytHostRef}
                className={`yt-host ${isYouTube ? 'active-layer' : 'hidden-layer'}`}
              />

              {!isYouTube && (
                <video
                  ref={htmlMediaRef}
                  key={`${media.id}_${directSrc}_${isCorsSafeDirectSrc ? 'cors' : 'raw'}`}
                  src={isDirectHls ? undefined : directSrc}
                  crossOrigin={isCorsSafeDirectSrc ? 'anonymous' : undefined}
                  controls
                  autoPlay
                  playsInline
                  preload="auto"
                  poster={media.thumbnailUrl || undefined}
                  className="native-media active-layer"
                  style={computeVideoStageStyle(
                    batch1Prefs,
                    pinchScale,
                    gestureBrightness,
                    safety.faceBlurMode === 'FULL_BLUR',
                  )}
                  onLoadedMetadata={(e) => {
                    const el = e.currentTarget;
                    const desiredStart = (media.startSec || 0) > 1
                      ? (media.startSec || 0)
                      : readSavedResumeSec(media.id);
                    if (
                      !appliedStartSeekRef.current &&
                      desiredStart > 2 &&
                      Number.isFinite(el.duration) &&
                      desiredStart < el.duration - 4
                    ) {
                      appliedStartSeekRef.current = true;
                      el.currentTime = desiredStart;
                    }
                  }}
                  onLoadedData={() => setIsVideoReady(true)}
                  onCanPlay={() => setIsVideoReady(true)}
                  onPlay={() => {
                    setIsVideoReady(true);
                    setNeedsUserTap(false);
                    setIsPlaying(true);
                    if (audioCtxRef.current?.state === 'suspended') {
                      void audioCtxRef.current.resume().catch(() => undefined);
                    }
                    triggerSmoothFadeIn();
                  }}
                  onPause={(e) => {
                    setIsPlaying(false);
                    const el = e.currentTarget;
                    const exactSec = Number.isFinite(el.currentTime) ? el.currentTime : currentSec;
                    const dur = Number.isFinite(el.duration) && el.duration > 0
                      ? el.duration
                      : (bgPlayback.durationSec || media.durationSec || 0);
                    if (dur > 0 && exactSec >= dur * 0.95) {
                      writeSavedResumeSec(media.id, 0, true);
                    } else if (exactSec > 2) {
                      writeSavedResumeSec(media.id, exactSec, true);
                    }
                  }}
                  onEnded={() => {
                    writeSavedResumeSec(media.id, 0, true);
                    handleTrackEndedRef.current();
                  }}
                  onError={(e) => {
                    if (directCandidateIdx + 1 < directCandidates.length) {
                      setIsVideoReady(false);
                      setDirectCandidateIdx((idx) => idx + 1);
                      return;
                    }
                    if (!directDecodeRetryIdsRef.current.has(media.id)) {
                      directDecodeRetryIdsRef.current.add(media.id);
                      const curT = Math.floor(htmlMediaRef.current?.currentTime || currentSec || 0);
                      setIsVideoReady(false);
                      onRetryDirectStreamRef.current(media, curT);
                      return;
                    }
                    const mediaErrCode = e.currentTarget.error?.code || 0;
                    const errReason =
                      mediaErrCode === 4
                        ? 'Video codec or stream format unsupported by browser.'
                        : mediaErrCode === 2
                          ? 'Stream link expired or blocked by network (403/timeout).'
                          : mediaErrCode === 3
                            ? 'Video decode failed midway — tap Retry Stream.'
                            : 'Direct stream could not play.';
                    setEmbedError(
                      autoFaceBlurActive
                        ? `${errReason} (Face Blur active) — try Retry Stream or MP3 Mode.`
                        : `${errReason} Tap Retry Stream or Play MP3 Audio.`,
                    );
                  }}
                />
              )}

              {!isVideoReady && !embedError && (
                <div className="player-buffering-shimmer-bar" aria-hidden="true" />
              )}

              {features.faceBlur && !isYouTube && !embedError && autoFaceBlurActive && (
                <canvas ref={blurCanvasRef} className="face-blur-canvas" aria-hidden="true" />
              )}

              {!isYouTube && needsUserTap && !embedError && (
                <button
                  type="button"
                  className="player-tap-play-overlay"
                  onClick={() => {
                    const el = htmlMediaRef.current;
                    if (el) {
                      el.play()
                        .then(() => {
                          setNeedsUserTap(false);
                          setIsVideoReady(true);
                        })
                        .catch(() => undefined);
                    }
                  }}
                >
                  <span className="player-tap-play-pill">▶ Tap to Play Video</span>
                </button>
              )}

              {features.faceBlur && !embedError && safety.faceBlurMode === 'FULL_BLUR' && (
                <div className="full-blur-shield" />
              )}

              {features.faceBlur && !embedError && safety.faceBlurMode !== 'OFF' && (
                <div className="blur-badge">
                  <EyeOff size={12} />{' '}
                  {safety.faceBlurMode === 'FULL_BLUR'
                    ? 'Full Blur'
                    : blurredFaceCount > 0
                      ? `${blurLabel} • ${blurredFaceCount}`
                      : blurLabel}
                </div>
              )}
            </>
          )}

          {isDubActive && autoDub.showSubtitles && activeCue && !embedError && (
            <div className="dub-subtitle-pill">
              {safety.bilingualCaptions &&
                activeCue.originalText &&
                activeCue.originalText.toLowerCase() !== activeCue.dubbedText.toLowerCase() && (
                  <div className="bilingual-original-line">{activeCue.originalText}</div>
                )}
              <div>
                <span className={`speaker-gender-badge ${activeCueGender}`}>
                  {activeCueGender === 'female' ? 'Female' : 'Male'}
                </span>
                {stripSpeakerGenderTag(activeCue.dubbedText)}
              </div>
            </div>
          )}

          {showAbOverlay && !embedError && (
            <div className="ab-overlay">
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <strong style={{ fontSize: 13 }}>A-B Loop • Current: {currentSec}s</strong>
                <button className="mini-btn" onClick={() => setShowAbOverlay(false)}>
                  <X size={13} /> Close
                </button>
              </div>
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, alignItems: 'center' }}>
                <input
                  type="number"
                  className="field"
                  style={{ width: 92 }}
                  placeholder="Start (s)"
                  value={startDraft}
                  onChange={(e) => {
                    setStartDraft(e.target.value);
                    const a = e.target.value === '' ? null : Number(e.target.value);
                    onUpdateAbLoop(Number.isFinite(a) ? a : null, safety.abLoopB);
                  }}
                />
                <button
                  className="mini-btn play"
                  onClick={() => {
                    setStartDraft(String(currentSec));
                    onUpdateAbLoop(currentSec, safety.abLoopB);
                  }}
                >
                  Set A ({currentSec}s)
                </button>
                <input
                  type="number"
                  className="field"
                  style={{ width: 92 }}
                  placeholder="End (s)"
                  value={endDraft}
                  onChange={(e) => {
                    setEndDraft(e.target.value);
                    const b = e.target.value === '' ? null : Number(e.target.value);
                    onUpdateAbLoop(safety.abLoopA, Number.isFinite(b) ? b : null);
                  }}
                />
                <button
                  className="mini-btn play"
                  onClick={() => {
                    setEndDraft(String(currentSec));
                    onUpdateAbLoop(safety.abLoopA, currentSec);
                  }}
                >
                  Set B ({currentSec}s)
                </button>
                <button
                  className="mini-btn"
                  onClick={() => {
                    setStartDraft('');
                    setEndDraft('');
                    onUpdateAbLoop(null, null);
                  }}
                >
                  Clear
                </button>
              </div>
            </div>
          )}

          {isSleepActive && !embedError && (
            <button
              type="button"
              className="player-sleep-badge"
              data-testid="web-sleep-timer-badge"
              onClick={() => setShowSleepPanel((v) => !v)}
              title={t(language, 'sleepTimerTitle')}
            >
              <Moon size={12} />
              <span>
                {sleepTimerEndOfVideo
                  ? t(language, 'sleepTimerEndOfVideo')
                  : `Sleep ${fmtTime(sleepTimerRemainingSec || 0)}`}
              </span>
            </button>
          )}

          {!isMp3Mode && !isMinimized && !embedError && (
            <div
              style={{
                position: 'absolute',
                top: 10,
                right: 10,
                zIndex: 28,
                display: 'flex',
                flexDirection: 'column',
                alignItems: 'flex-end',
                gap: 6,
              }}
            >
              <button
                type="button"
                data-testid="player-quality-badge"
                onClick={(e) => {
                  e.stopPropagation();
                  setShowQualityPicker((v) => !v);
                }}
                style={{
                  minHeight: 32,
                  padding: '4px 10px',
                  borderRadius: 999,
                  border: '1px solid rgba(255,255,255,0.24)',
                  background: 'rgba(11,15,24,0.82)',
                  color: '#f8fafc',
                  fontSize: 11,
                  fontWeight: 700,
                  cursor: 'pointer',
                  backdropFilter: 'blur(8px)',
                }}
              >
                {activeVideoHeight > 0
                  ? `${activeVideoHeight}p`
                  : (safety.videoQualityMode || 'AUTO_SMART') === 'AUTO_SMART'
                    ? 'Auto'
                    : (safety.videoQualityMode || 'AUTO_SMART').replace('P', '') + 'p'}{' '}
                • {safety.isResolutionLocked ? 'Lock' : 'Auto'}
              </button>
              {showQualityPicker && (
                <div
                  data-testid="player-quality-picker"
                  onClick={(e) => e.stopPropagation()}
                  style={{
                    width: 220,
                    padding: 10,
                    borderRadius: 12,
                    border: '1px solid rgba(255,255,255,0.18)',
                    background: 'rgba(15,23,42,0.96)',
                    color: '#f8fafc',
                    display: 'flex',
                    flexDirection: 'column',
                    gap: 6,
                    boxShadow: '0 10px 28px rgba(0,0,0,0.45)',
                  }}
                >
                  <div style={{ fontSize: 11, fontWeight: 700, opacity: 0.85 }}>
                    Video Quality
                  </div>
                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: 5 }}>
                    {(['AUTO_SMART', 'P1080', 'P720', 'P480', 'P360'] as VideoQualityMode[]).map((mode) => {
                      const active = (safety.videoQualityMode || 'AUTO_SMART') === mode;
                      const label = mode === 'AUTO_SMART' ? 'Auto Smart' : `${mode.replace('P', '')}p`;
                      return (
                        <button
                          key={mode}
                          type="button"
                          data-testid={`quality-option-${mode}`}
                          onClick={() => {
                            onUpdateVideoQuality?.(
                              mode,
                              safety.autoRecoverResolution !== false,
                              mode === 'AUTO_SMART' ? false : Boolean(safety.isResolutionLocked),
                            );
                          }}
                          style={{
                            padding: '5px 9px',
                            borderRadius: 8,
                            border: active ? '1px solid #38bdf8' : '1px solid rgba(255,255,255,0.14)',
                            background: active ? 'rgba(56,189,248,0.22)' : 'rgba(255,255,255,0.06)',
                            color: '#f8fafc',
                            fontSize: 11,
                            fontWeight: 700,
                            cursor: 'pointer',
                          }}
                        >
                          {label}
                        </button>
                      );
                    })}
                  </div>
                  <button
                    type="button"
                    data-testid="quality-toggle-auto-recover"
                    onClick={() =>
                      onUpdateVideoQuality?.(
                        safety.videoQualityMode || 'AUTO_SMART',
                        safety.autoRecoverResolution === false,
                        Boolean(safety.isResolutionLocked),
                      )
                    }
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      padding: '6px 8px',
                      borderRadius: 8,
                      border: '1px solid rgba(255,255,255,0.12)',
                      background: 'rgba(255,255,255,0.05)',
                      color: '#f8fafc',
                      fontSize: 11,
                      cursor: 'pointer',
                    }}
                  >
                    <span>{t(language, 'autoRecoverQuality')}</span>
                    <strong>{safety.autoRecoverResolution !== false ? 'ON' : 'OFF'}</strong>
                  </button>
                  <button
                    type="button"
                    data-testid="quality-toggle-lock"
                    onClick={() =>
                      onUpdateVideoQuality?.(
                        safety.videoQualityMode || 'AUTO_SMART',
                        safety.autoRecoverResolution !== false,
                        !safety.isResolutionLocked,
                      )
                    }
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      padding: '6px 8px',
                      borderRadius: 8,
                      border: '1px solid rgba(255,255,255,0.12)',
                      background: 'rgba(255,255,255,0.05)',
                      color: '#f8fafc',
                      fontSize: 11,
                      cursor: 'pointer',
                    }}
                  >
                    <span>{t(language, 'lockResolution')}</span>
                    <strong>{safety.isResolutionLocked ? 'ON' : 'OFF'}</strong>
                  </button>
                </div>
              )}
            </div>
          )}

          {shieldBlockReason && (
            <div
              data-testid="shield-block-overlay"
              onClick={(e) => e.stopPropagation()}
              style={{
                position: 'absolute',
                inset: 0,
                zIndex: 55,
                background: 'rgba(8, 11, 20, 0.94)',
                display: 'flex',
                flexDirection: 'column',
                alignItems: 'center',
                justifyContent: 'center',
                gap: 12,
                padding: 20,
                textAlign: 'center',
                color: '#f8fafc',
              }}
            >
              <div style={{ fontSize: 15, fontWeight: 800, color: '#fb7185' }}>
                TRICK A4IF Smart Shield
              </div>
              <div style={{ fontSize: 13, fontWeight: 700 }}>
                {shieldCategoryLabelBn(shieldBlockReason.category)}
              </div>
              <div style={{ fontSize: 12, opacity: 0.85, maxWidth: 340 }}>
                {shieldBlockReason.reasonBn}
              </div>
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 10, justifyContent: 'center' }}>
                <button
                  type="button"
                  data-testid="shield-skip-next-btn"
                  onClick={() => onNext()}
                  style={{
                    minHeight: 44,
                    padding: '8px 16px',
                    borderRadius: 10,
                    border: 'none',
                    background: '#0ea5e9',
                    color: '#fff',
                    fontSize: 13,
                    fontWeight: 700,
                    cursor: 'pointer',
                  }}
                >
                  পরবর্তী আসল ভিডিও চালান
                </button>
                <button
                  type="button"
                  data-testid="shield-allow-once-btn"
                  onClick={() => {
                    try {
                      if (htmlMediaRef.current) htmlMediaRef.current.muted = false;
                      ytPlayerRef.current?.unMute?.();
                    } catch {
                      // ignore
                    }
                    onShieldAllowOnce?.();
                  }}
                  style={{
                    minHeight: 44,
                    padding: '8px 14px',
                    borderRadius: 10,
                    border: '1px solid rgba(255,255,255,0.28)',
                    background: 'transparent',
                    color: '#f8fafc',
                    fontSize: 12,
                    fontWeight: 600,
                    cursor: 'pointer',
                  }}
                >
                  শুধু এইবার দেখুন
                </button>
              </div>
            </div>
          )}

          {hudToast && !embedError && (
            <div className="player-hud-toast" role="status" aria-live="polite" data-testid="player-hud-toast">
              {hudToast}
            </div>
          )}

          {/* #24 Extra Night Dimmer & Warm Eye-Care Tint (non-blocking) */}
          {!isMp3Mode && (batch3Prefs.nightDimmerPct > 0 || batch3Prefs.warmTintPct > 0) && (
            <div
              aria-hidden="true"
              data-testid="b3-night-overlay"
              style={{
                position: 'absolute',
                inset: 0,
                pointerEvents: 'none',
                zIndex: 11,
                background:
                  batch3Prefs.warmTintPct > 0
                    ? `linear-gradient(rgba(0,0,0,${(batch3Prefs.nightDimmerPct / 100).toFixed(2)}), rgba(0,0,0,${(batch3Prefs.nightDimmerPct / 100).toFixed(2)})), rgba(255,140,26,${(batch3Prefs.warmTintPct / 100 * 0.55).toFixed(2)})`
                    : `rgba(0,0,0,${(batch3Prefs.nightDimmerPct / 100).toFixed(2)})`,
              }}
            />
          )}

          {activeSubtitleCueData && !isMp3Mode && (
            <div
              role="region"
              aria-live="polite"
              data-testid="b3-styled-subtitle"
              style={{
                position: 'absolute',
                top: batch3Prefs.subtitlePosition === 'top' ? 50 : undefined,
                bottom:
                  batch3Prefs.subtitlePosition === 'bottom'
                    ? 54
                    : batch3Prefs.subtitlePosition === 'lower_mid'
                      ? '24%'
                      : undefined,
                left: '50%',
                transform: 'translateX(-50%)',
                maxWidth: '90%',
                padding: '5px 11px',
                borderRadius: 7,
                background: `rgba(0,0,0,${batch3Prefs.subtitleBgOpacity.toFixed(2)})`,
                color: batch3Prefs.subtitleColor,
                fontSize: batch3Prefs.subtitleFontSize,
                lineHeight: 1.35,
                textAlign: 'center',
                pointerEvents: 'none',
                zIndex: 14,
              }}
            >
              {activeSubtitleCueData.showBoth && (
                <div style={{ fontSize: '0.82em', opacity: 0.84, marginBottom: 2 }}>
                  {activeSubtitleCueData.original}
                </div>
              )}
              <div>{activeSubtitleCueData.primary}</div>
            </div>
          )}

          {embedError && (
            <div className="player-error-overlay">
              <div style={{ fontSize: 14 }}>{embedError}</div>
              <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', justifyContent: 'center' }}>
                <button
                  className="icon-btn primary"
                  onClick={() => {
                    setEmbedError(null);
                    onNext();
                  }}
                >
                  <SkipForward size={15} /> Play Next Video
                </button>
                {media.source !== 'OFFLINE_LOCAL' && (
                  <button
                    className="icon-btn"
                    onClick={() => {
                      setEmbedError(null);
                      setDirectCandidateIdx(0);
                      onRetryDirectStream(media, currentSec);
                    }}
                  >
                    <RefreshCw size={15} /> Retry Stream
                  </button>
                )}
                {features.mp3Mode && (
                  <button
                    className="icon-btn"
                    onClick={() => {
                      setEmbedError(null);
                      onSwitchPlaybackMode('MP3', currentSec);
                    }}
                  >
                    <Music size={15} /> Play MP3 Audio
                  </button>
                )}
              </div>
            </div>
          )}
          {hold2xActive && !isMinimized && (
            <div
              data-testid="b6-hold2x-pill"
              style={{
                position: 'absolute',
                top: 12,
                left: '50%',
                transform: 'translateX(-50%)',
                background: 'rgba(11, 15, 24, 0.88)',
                border: '1px solid rgba(255, 75, 110, 0.5)',
                color: '#ff8fa3',
                fontSize: 12,
                fontWeight: 700,
                padding: '4px 12px',
                borderRadius: 999,
                pointerEvents: 'none',
                zIndex: 43,
              }}
            >
              2.0× Hold
            </div>
          )}
          {!isMinimized &&
            !isMp3Mode &&
            (batch6Prefs.storyboardPreviewEnabled || chapters.length > 0) &&
            (() => {
              const effDur =
                (htmlMediaRef.current &&
                Number.isFinite(htmlMediaRef.current.duration) &&
                htmlMediaRef.current.duration > 0
                  ? htmlMediaRef.current.duration
                  : 0) ||
                bgPlayback.durationSec ||
                media.durationSec ||
                0;
              if (effDur <= 0) return null;
              const hoverSec =
                scrubHoverFrac !== null ? Math.floor(scrubHoverFrac * effDur) : null;
              const hoverChIdx =
                hoverSec !== null ? getActiveChapterIndex(chapters, hoverSec) : -1;
              const hoverCh = hoverChIdx >= 0 ? chapters[hoverChIdx] : null;
              const previewImg =
                !isYouTube && isCorsSafeDirectSrc && scrubPreviewUrl
                  ? scrubPreviewUrl
                  : media.thumbnailUrl;
              return (
                <div
                  data-testid="b6-scrub-preview-rail"
                  onPointerMove={(e) => {
                    const r = e.currentTarget.getBoundingClientRect();
                    if (r.width > 0) {
                      setScrubHoverFrac(Math.max(0, Math.min(1, (e.clientX - r.left) / r.width)));
                    }
                  }}
                  onPointerLeave={() => setScrubHoverFrac(null)}
                  onClick={(e) => {
                    const r = e.currentTarget.getBoundingClientRect();
                    if (r.width > 0) {
                      const f = Math.max(0, Math.min(1, (e.clientX - r.left) / r.width));
                      seekTo(Math.floor(f * effDur));
                    }
                  }}
                  style={{
                    position: 'absolute',
                    left: 0,
                    right: 0,
                    bottom: 0,
                    height: 12,
                    zIndex: 36,
                    cursor: 'pointer',
                  }}
                >
                  {scrubHoverFrac !== null && hoverSec !== null && (
                    <div
                      data-testid="b6-scrub-tooltip"
                      style={{
                        position: 'absolute',
                        bottom: 18,
                        left: `${Math.min(84, Math.max(16, scrubHoverFrac * 100))}%`,
                        transform: 'translateX(-50%)',
                        background: 'rgba(11, 15, 24, 0.94)',
                        border: '1px solid #2b324a',
                        borderRadius: 10,
                        padding: 4,
                        display: 'flex',
                        flexDirection: 'column',
                        alignItems: 'center',
                        gap: 3,
                        pointerEvents: 'none',
                        maxWidth: 168,
                      }}
                    >
                      {batch6Prefs.storyboardPreviewEnabled && previewImg && (
                        <img
                          src={previewImg}
                          alt="Seek preview"
                          style={{
                            width: 140,
                            height: 78,
                            objectFit: 'cover',
                            borderRadius: 6,
                            display: 'block',
                          }}
                        />
                      )}
                      <span style={{ fontSize: 11, fontWeight: 700, color: '#f8fafc' }}>
                        {formatClock(hoverSec)}
                        {!isYouTube && isCorsSafeDirectSrc && scrubPreviewUrl ? '' : ' • Thumb'}
                      </span>
                      {hoverCh && (
                        <span
                          style={{
                            fontSize: 10,
                            color: '#cbd5e1',
                            textAlign: 'center',
                            maxWidth: 148,
                            overflow: 'hidden',
                            textOverflow: 'ellipsis',
                            whiteSpace: 'nowrap',
                          }}
                        >
                          {hoverCh.title}
                        </span>
                      )}
                    </div>
                  )}
                </div>
              );
            })()}
          {gestureHud && !isMinimized && (
            <div
              data-testid="b1-gesture-hud"
              style={{
                position: 'absolute',
                top: '50%',
                left: '50%',
                transform: 'translate(-50%, -50%)',
                background: 'rgba(11, 15, 24, 0.86)',
                border: '1px solid rgba(255,255,255,0.16)',
                color: '#f8fafc',
                fontSize: 12,
                fontWeight: 700,
                padding: '6px 12px',
                borderRadius: 999,
                pointerEvents: 'none',
                zIndex: 42,
              }}
            >
              {gestureHud}
            </div>
          )}
          {autoplayCountdownSec !== null && !isMinimized && (
            <div
              data-testid="b1-autoplay-countdown-overlay"
              style={{
                position: 'absolute',
                inset: 0,
                background: 'rgba(10, 12, 18, 0.82)',
                display: 'flex',
                flexDirection: 'column',
                alignItems: 'center',
                justifyContent: 'center',
                gap: 10,
                zIndex: 44,
              }}
            >
              <div style={{ color: '#f8fafc', fontSize: 15, fontWeight: 700 }}>
                Next video in {autoplayCountdownSec}s
              </div>
              <div style={{ display: 'flex', gap: 10 }}>
                <button
                  type="button"
                  className="icon-btn primary"
                  onClick={() => {
                    setAutoplayCountdownSec(null);
                    onVideoEndedRef.current();
                  }}
                >
                  Play Now
                </button>
                <button
                  type="button"
                  className="icon-btn"
                  onClick={() => setAutoplayCountdownSec(null)}
                >
                  Cancel
                </button>
              </div>
            </div>
          )}
          {touchLocked && !isMinimized && (
            <div
              data-testid="b1-touch-lock-overlay"
              style={{
                position: 'absolute',
                inset: 0,
                zIndex: 48,
                background: 'rgba(0,0,0,0.08)',
                display: 'flex',
                alignItems: 'flex-start',
                justifyContent: 'center',
                paddingTop: 12,
                touchAction: 'none',
              }}
              onClick={(e) => e.stopPropagation()}
            >
              <button
                type="button"
                data-testid="b1-touch-unlock-btn"
                onPointerDown={beginUnlockHold}
                onPointerUp={cancelUnlockHold}
                onPointerLeave={cancelUnlockHold}
                onPointerCancel={cancelUnlockHold}
                style={{
                  position: 'relative',
                  overflow: 'hidden',
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 6,
                  minHeight: 36,
                  padding: '6px 14px',
                  borderRadius: 999,
                  border: '1px solid rgba(255,255,255,0.28)',
                  background: 'rgba(11, 15, 24, 0.9)',
                  color: '#f8fafc',
                  fontSize: 12,
                  fontWeight: 700,
                  cursor: 'pointer',
                  userSelect: 'none',
                }}
              >
                <span
                  aria-hidden="true"
                  style={{
                    position: 'absolute',
                    left: 0,
                    top: 0,
                    bottom: 0,
                    width: `${unlockProgressPct}%`,
                    background: 'rgba(225, 29, 72, 0.45)',
                    pointerEvents: 'none',
                  }}
                />
                <Lock size={13} style={{ position: 'relative' }} />
                <span style={{ position: 'relative' }}>Locked • Hold to unlock</span>
              </button>
            </div>
          )}
          {isMinimized && (
            <button
              type="button"
              className="player-mini-stage-expand-hit"
              onClick={() => onExpand?.()}
              aria-label="Expand video player"
              title="Tap to expand player"
            />
          )}
        </div>
      </div>

      {isMinimized ? (
        <div className="player-mini-controls" data-testid="player-mini-controls">
          <div
            className="player-mini-meta"
            role="button"
            tabIndex={0}
            onClick={() => onExpand?.()}
            onKeyDown={(e) => {
              if (e.key === 'Enter' || e.key === ' ') {
                e.preventDefault();
                onExpand?.();
              }
            }}
          >
            <div className="player-mini-title">
              {isMp3Mode ? `🎵 ${media.title}` : media.title}
            </div>
            <div className="player-mini-sub">
              {media.channel} • {effectiveIsPlaying ? 'Playing' : 'Paused'} • Tap to expand
            </div>
          </div>
          <div className="player-mini-actions">
            <button
              type="button"
              className="mini-btn play"
              onClick={togglePlayPause}
              aria-label={effectiveIsPlaying ? 'Pause' : 'Play'}
              title={effectiveIsPlaying ? 'Pause' : 'Play'}
            >
              {effectiveIsPlaying ? <Pause size={13} /> : <Play size={13} />}
            </button>
            <button
              type="button"
              className="mini-btn"
              onClick={() => onExpand?.()}
              aria-label="Expand player"
              title="Expand player"
            >
              <ChevronUp size={14} />
            </button>
            <button
              type="button"
              className="mini-btn"
              onClick={onNext}
              aria-label="Next video"
              title="Next video"
            >
              <SkipForward size={13} />
            </button>
            <button
              type="button"
              className="mini-btn"
              onClick={onClose}
              aria-label="Close player"
              title="Close player"
            >
              <X size={13} />
            </button>
          </div>
        </div>
      ) : (
      <div className="player-footer">
        <div className="player-footer-top">
          <div style={{ display: 'flex', alignItems: 'center', gap: 10, minWidth: 0, flex: 1 }}>
            {(() => {
              const mediaMeta = media as unknown as Record<string, string | undefined>;
              const resolvedChannel = (
                media.channel ||
                mediaMeta.channelTitle ||
                mediaMeta.author ||
                mediaMeta.uploader ||
                'TRICK A4IF Channel'
              ).trim();
              const avatarChar = (resolvedChannel[0] || 'T').toUpperCase();
              return (
            <div className="player-title-block">
              <div className="player-title-text">{media.title}</div>
              <div className="card-meta" style={{ display: 'flex', alignItems: 'center', flexWrap: 'wrap', gap: 8, marginTop: 4 }}>
                <span
                  aria-hidden="true"
                  style={{
                    width: 24,
                    height: 24,
                    borderRadius: 999,
                    background: 'linear-gradient(135deg, var(--primary), #fb7185)',
                    color: '#ffffff',
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    fontSize: 11.5,
                    fontWeight: 800,
                    flexShrink: 0,
                  }}
                >
                  {avatarChar}
                </span>
                <span
                  data-testid="player-channel-name"
                  style={{ color: '#f8fafc', fontWeight: 700, fontSize: 13.5, letterSpacing: '0.01em' }}
                >
                  {resolvedChannel}
                </span>
                {(isMp3Mode || media.source === 'OFFLINE_LOCAL' || (isAbActive && !isMp3Mode)) && (
                  <span style={{ color: 'var(--muted)', fontSize: 12 }}>
                    {isMp3Mode ? '• Audio' : media.source === 'OFFLINE_LOCAL' ? '• Offline' : ''}
                    {isAbActive && !isMp3Mode ? ` • A-B ${safety.abLoopA}s–${safety.abLoopB}s` : ''}
                  </span>
                )}
                {resolvedChannel && onToggleSubscribeChannel && (
                  <button
                    type="button"
                    data-testid="player-subscribe-btn"
                    onClick={() => onToggleSubscribeChannel(resolvedChannel)}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: 5,
                      padding: '4px 12px',
                      borderRadius: 999,
                      border: 'none',
                      cursor: 'pointer',
                      fontSize: 11.5,
                      fontWeight: 700,
                      background: isChannelSubscribed ? 'rgba(255,255,255,0.14)' : '#ffffff',
                      color: isChannelSubscribed ? '#f8fafc' : '#0f0f0f',
                    }}
                  >
                    {isChannelSubscribed ? <BellRing size={12} /> : <Bell size={12} />}
                    {isChannelSubscribed ? 'Subscribed' : 'Subscribe'}
                  </button>
                )}
              </div>
            </div>
              );
            })()}
          </div>
          <div className="player-controls-anchor" ref={downloadAnchorRef}>
            <div
              className="player-controls-row"
              role="toolbar"
              aria-label="Player feature controls"
            >
              {(features.mp4Mode || features.mp3Mode) && (
                <div className="mode-switcher-pill" role="group" aria-label="Playback mode switcher">
                  {features.mp4Mode && (
                    <button
                      type="button"
                      className={`mode-switcher-btn ${!isMp3Mode ? 'active-mp4' : ''}`}
                      onClick={() => onSwitchPlaybackMode('MP4')}
                      title="Play in MP4 Video Mode"
                      aria-pressed={!isMp3Mode}
                    >
                      <Film size={13} /> MP4
                    </button>
                  )}
                  {features.mp3Mode && (
                    <button
                      type="button"
                      className={`mode-switcher-btn ${isMp3Mode ? 'active-mp3' : ''}`}
                      onClick={() => onSwitchPlaybackMode('MP3', currentSec)}
                      title="Turn Video OFF & Play in Audio-Only Mode"
                      aria-pressed={isMp3Mode}
                    >
                      <Music size={13} /> Audio-Only
                    </button>
                  )}
                </div>
              )}

              {features.downloads && media.source !== 'OFFLINE_LOCAL' && (
                <button
                  type="button"
                  className="icon-btn primary"
                  data-testid="player-download-btn"
                  onClick={() => setShowDownloadPicker((v) => !v)}
                  title="Download video or audio"
                  aria-label="Download media"
                  aria-expanded={showDownloadPicker}
                >
                  <Download size={15} />
                  <span>Download</span>
                </button>
              )}

              <button
                type="button"
                className={`icon-btn ${shareCopied ? 'active' : ''}`}
                data-testid="player-share-btn"
                onClick={() => void handleCopyMediaLink()}
                title={shareCopied ? 'Link copied!' : 'Copy direct media link'}
                aria-label={
                  shareCopied
                    ? 'Direct media link copied to clipboard'
                    : 'Share and copy direct media link'
                }
              >
                {shareCopied ? <Check size={15} /> : <Share2 size={15} />}
                <span>{shareCopied ? 'Copied' : 'Share'}</span>
              </button>

              <button
                type="button"
                className="icon-btn icon-only"
                onClick={onNext}
                title="Next Video"
                aria-label="Next video"
              >
                <SkipForward size={15} />
              </button>

              <button
                type="button"
                className="icon-btn icon-only"
                onClick={onMinimize}
                title="Mini / Floating Player"
                aria-label="Minimize to floating player"
              >
                <PictureInPicture2 size={15} />
              </button>

              <button
                type="button"
                className="icon-btn icon-only"
                onClick={onClose}
                title="Close Player"
                aria-label="Close player"
              >
                <X size={15} />
              </button>
            </div>

            {features.downloads && media.source !== 'OFFLINE_LOCAL' && showDownloadPicker && (
              <div
                role="menu"
                aria-label="Unified download options"
                style={{
                  position: 'absolute',
                  bottom: 'calc(100% + 8px)',
                  left: 0,
                  width: 'min(264px, calc(100vw - 24px))',
                  minWidth: 0,
                  background: 'var(--surface)',
                  border: '1px solid var(--border)',
                  borderRadius: 14,
                  padding: 10,
                  display: 'flex',
                  flexDirection: 'column',
                  gap: 8,
                  zIndex: 55,
                  boxShadow: '0 14px 36px rgba(0,0,0,0.55)',
                }}
              >
                <div style={{ fontSize: 12, fontWeight: 700, color: 'var(--text)' }}>
                  Download Options
                </div>
                <div style={{ display: 'flex', gap: 6 }}>
                  <button
                    type="button"
                    data-testid="player-download-format-mp4-tab"
                    className={`icon-btn ${downloadFormatChoice === 'mp4' ? 'primary' : ''}`}
                    style={{ flex: 1, justifyContent: 'center', fontSize: 12 }}
                    onClick={() => setDownloadFormatChoice('mp4')}
                  >
                    <Film size={13} /> MP4 Video
                  </button>
                  <button
                    type="button"
                    data-testid="player-download-format-mp3-tab"
                    className={`icon-btn ${downloadFormatChoice === 'mp3' ? 'primary' : ''}`}
                    style={{ flex: 1, justifyContent: 'center', fontSize: 12 }}
                    onClick={() => setDownloadFormatChoice('mp3')}
                  >
                    <Music size={13} /> MP3 Audio
                  </button>
                </div>

                {downloadFormatChoice === 'mp4' ? (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
                    {(
                      [
                        ['AUTO', 'Best HD', 'Up to 1080p • auto-resolved'],
                        ['HD_720', '720p HD', 'Up to 720p • balanced size'],
                        ['SD_360', '360p Fast', 'Up to 360p • data saver'],
                      ] as const
                    ).map(([key, title, desc]) => {
                      const active = downloadQualityChoice === key;
                      return (
                        <button
                          key={key}
                          type="button"
                          data-testid={`player-download-quality-${key.toLowerCase()}`}
                          className={`icon-btn ${active ? 'primary' : ''}`}
                          style={{
                            width: '100%',
                            justifyContent: 'flex-start',
                            flexDirection: 'column',
                            alignItems: 'flex-start',
                            gap: 1,
                            padding: '7px 10px',
                          }}
                          onClick={() => setDownloadQualityChoice(key)}
                        >
                          <span style={{ fontSize: 12, fontWeight: 700 }}>{title}</span>
                          <span style={{ fontSize: 10, opacity: 0.8 }}>{desc}</span>
                        </button>
                      );
                    })}
                  </div>
                ) : (
                  <div
                    style={{
                      borderRadius: 10,
                      border: '1px solid var(--border)',
                      padding: '8px 10px',
                      fontSize: 11,
                      color: 'var(--text)',
                    }}
                  >
                    <div style={{ fontWeight: 700, marginBottom: 2 }}>Best available audio</div>
                    <div style={{ opacity: 0.78 }}>
                      Highest real bitrate extracted automatically when download starts.
                    </div>
                  </div>
                )}

                <button
                  type="button"
                  data-testid={
                    downloadFormatChoice === 'mp4'
                      ? 'player-download-mp4-btn'
                      : 'player-download-mp3-btn'
                  }
                  className="icon-btn primary"
                  style={{ justifyContent: 'center', width: '100%', fontWeight: 700 }}
                  onClick={() => {
                    setShowDownloadPicker(false);
                    const conn = (navigator as Navigator & { connection?: { type?: string } }).connection;
                    if (wifiOnlyOn && conn?.type === 'cellular') {
                      showHudToast('Wi-Fi Only ON — connect to Wi-Fi to download');
                      return;
                    }
                    if (downloadFormatChoice === 'mp4') {
                      onDownload(media, 'mp4', undefined, downloadQualityChoice);
                    } else {
                      onDownload(media, 'mp3');
                    }
                  }}
                >
                  <Download size={14} />{' '}
                  {downloadFormatChoice === 'mp4'
                    ? `Download ${
                        downloadQualityChoice === 'AUTO'
                          ? 'Best HD'
                          : downloadQualityChoice === 'HD_720'
                            ? '720p HD'
                            : '360p Fast'
                      }`
                    : 'Download MP3'}
                </button>
              </div>
            )}
          </div>
        </div>

        {showSleepPanel && onSetSleepTimerMinutes && (
          <div className="sleep-timer-panel" data-testid="web-sleep-timer-panel">
            <div className="sleep-timer-panel-head">
              <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                <Moon size={14} style={{ color: 'var(--secondary)' }} />
                <strong style={{ fontSize: 13 }}>
                  {t(language, 'sleepTimerTitle')}
                  {sleepTimerEndOfVideo
                    ? ` • ${t(language, 'sleepTimerEndOfVideo')}`
                    : sleepTimerRemainingSec !== null
                      ? ` • ${fmtTime(sleepTimerRemainingSec)}`
                      : ''}
                </strong>
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                {sleepTimerRemainingSec !== null && onExtendSleepTimer && (
                  <button
                    type="button"
                    className="mini-btn play"
                    onClick={() => {
                      onExtendSleepTimer(5);
                      showHudToast('Sleep +5m');
                    }}
                    data-testid="web-sleep-extend-5m"
                  >
                    {t(language, 'sleepTimerExtend5m')}
                  </button>
                )}
                <button
                  type="button"
                  className="mini-btn"
                  onClick={() => setShowSleepPanel(false)}
                  aria-label="Close sleep timer"
                >
                  <X size={13} />
                </button>
              </div>
            </div>
            <div className="select-dropdown-wrap">
              <select
                className="select-dropdown"
                aria-label={t(language, 'sleepTimerTitle')}
                data-testid="web-sleep-timer-select"
                value={
                  sleepTimerEndOfVideo
                    ? 'eov'
                    : sleepTimerRemainingSec === null
                      ? '0'
                      : sleepTimerRemainingSec <= 900
                        ? '15'
                        : sleepTimerRemainingSec <= 1800
                          ? '30'
                          : sleepTimerRemainingSec <= 2700
                            ? '45'
                            : '60'
                }
                onChange={(e) => {
                  const val = e.target.value;
                  if (val === 'eov') {
                    onSetSleepTimerEndOfVideo?.(true);
                    showHudToast('Sleep: End of video');
                  } else {
                    const mins = Number(val);
                    if (sleepTimerEndOfVideo) onSetSleepTimerEndOfVideo?.(false);
                    onSetSleepTimerMinutes(mins);
                    showHudToast(mins === 0 ? 'Sleep Off' : `Sleep ${mins}m`);
                  }
                }}
              >
                <option value="0">{t(language, 'sleepTimerOff')}</option>
                <option value="15">15 min</option>
                <option value="30">30 min</option>
                <option value="45">45 min</option>
                <option value="60">60 min</option>
                {onSetSleepTimerEndOfVideo && (
                  <option value="eov" data-testid="web-sleep-end-of-video">
                    {t(language, 'sleepTimerEndOfVideo')}
                  </option>
                )}
              </select>
              <ChevronDown size={15} className="select-dropdown-chevron" aria-hidden="true" />
            </div>
          </div>
        )}

        {showDubPanel && (
          <div
            style={{
              background: 'var(--surface-2)',
              border: '1px solid var(--border)',
              borderRadius: 12,
              padding: 10,
              display: 'flex',
              flexDirection: 'column',
              gap: 8,
            }}
          >
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                gap: 8,
                flexWrap: 'wrap',
              }}
            >
              <strong style={{ fontSize: 13, color: 'var(--secondary)' }}>
                Bilingual Captions &amp; AI Dubbing {autoDub.isLoading ? '(Translating…)' : ''}
              </strong>
              <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                <button
                  className={`mini-btn ${safety.bilingualCaptions ? 'play' : ''}`}
                  onClick={onToggleBilingualCaptions}
                >
                  <Languages size={13} /> Bilingual CC
                </button>
                <button
                  className={`mini-btn ${autoDub.voiceEnabled ? 'play' : ''}`}
                  onClick={() => onToggleDubVoice(!autoDub.voiceEnabled)}
                >
                  <Volume2 size={13} /> {autoDub.voiceEnabled ? `${t(language, 'dubVoiceSpeak')}: ON` : 'Captions Only'}
                </button>
                <button
                  className={`mini-btn ${autoDub.muteOriginal ? 'play' : ''}`}
                  onClick={() => onToggleDubMuteOriginal(!autoDub.muteOriginal)}
                >
                  {autoDub.muteOriginal ? <VolumeX size={13} /> : <Volume2 size={13} />}
                  {autoDub.muteOriginal ? t(language, 'dubMuteOriginal') : 'Duck 10%'}
                </button>
                <button
                  className={`mini-btn ${autoDub.showSubtitles ? 'play' : ''}`}
                  onClick={() => onToggleDubSubtitles(!autoDub.showSubtitles)}
                >
                  <Subtitles size={13} /> {t(language, 'dubSubtitles')}
                </button>
              </div>
            </div>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6, flexWrap: 'wrap' }}>
              <span className="card-meta">{t(language, 'dubVoiceLabel')}:</span>
              {(
                [
                  ['auto', t(language, 'dubVoiceAuto')],
                  ['male', t(language, 'dubVoiceMale')],
                  ['female', t(language, 'dubVoiceFemale')],
                ] as [DubVoiceGender, string][]
              ).map(([gender, label]) => (
                <button
                  key={gender}
                  type="button"
                  className={`chip ${autoDub.voiceGender === gender ? 'selected' : ''}`}
                  onClick={() => onSelectDubVoiceGender(gender)}
                >
                  {label}
                </button>
              ))}
            </div>
            {(() => {
              const currentDubSpeed =
                typeof autoDub.voiceSpeed === 'number' && Number.isFinite(autoDub.voiceSpeed)
                  ? Math.max(0.5, Math.min(2.0, autoDub.voiceSpeed))
                  : 1.0;
              const formatSpeed = (v: number) => `${v.toFixed(2).replace(/0+$/, '').replace(/\.$/, '.0')}x`;
              const presets = [0.75, 1.0, 1.15, 1.25, 1.5, 1.75];
              return (
                <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                  <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8, flexWrap: 'wrap' }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                      <span className="card-meta">{t(language, 'dubVoiceSpeedLabel')}:</span>
                      <span
                        className="pill"
                        style={{ fontSize: 11, fontWeight: 700, padding: '2px 7px' }}
                      >
                        {formatSpeed(currentDubSpeed)}
                      </span>
                    </div>
                    {Math.abs(currentDubSpeed - 1.0) >= 0.01 && (
                      <button
                        type="button"
                        className="mini-btn"
                        onClick={() => onSelectDubVoiceSpeed(1.0)}
                      >
                        {t(language, 'dubVoiceSpeedReset')}
                      </button>
                    )}
                  </div>
                  <div className="chip-row">
                    {presets.map((preset) => (
                      <button
                        key={preset}
                        type="button"
                        className={`chip ${Math.abs(currentDubSpeed - preset) < 0.02 ? 'selected' : ''}`}
                        onClick={() => onSelectDubVoiceSpeed(preset)}
                      >
                        {formatSpeed(preset)}
                      </button>
                    ))}
                  </div>
                  <input
                    type="range"
                    min={0.5}
                    max={2.0}
                    step={0.05}
                    value={currentDubSpeed}
                    aria-label={t(language, 'dubVoiceSpeedLabel')}
                    onChange={(e) => {
                      const next = Math.round(Number(e.target.value) * 20) / 20;
                      onSelectDubVoiceSpeed(Math.max(0.5, Math.min(2.0, next)));
                    }}
                    style={{ width: '100%' }}
                  />
                  <div className="card-meta" style={{ fontSize: 11 }}>
                    {t(language, 'dubVoiceSpeedHint')}
                  </div>
                </div>
              );
            })()}
            <div className="chip-row">
              {DUBBING_LANGUAGES.map((lang) => (
                <button
                  key={lang.code}
                  className={`chip ${autoDub.lang === lang.code ? 'secondary-selected' : ''}`}
                  onClick={() => onSelectDubLang(lang.code)}
                >
                  {lang.label}
                </button>
              ))}
            </div>
            {(autoDub.errorText || autoDub.statusText) && (
              <div
                style={{ fontSize: 12, color: autoDub.errorText ? '#fb7185' : 'var(--muted)' }}
              >
                {autoDub.errorText || autoDub.statusText}
              </div>
            )}
            {missingDubVoiceNotice && (
              <div
                data-testid="web-dub-missing-voice-notice"
                style={{ fontSize: 11.5, color: '#fbbf24' }}
              >
                {missingDubVoiceNotice}
              </div>
            )}
          </div>
        )}

        <MovieVerifyCommentsPanel
          media={media}
          apiBaseUrl={apiBase}
          appLanguage={language}
          externalVerification={movieVerification}
          onVerificationReady={onMovieVerificationReady}
          isReportedFake={isReportedFake}
          onReportFake={onReportFake}
        />
      </div>
      )}
      {showDrivingMode && (
        <DrivingModeOverlay
          title={media.title}
          isPlaying={isMp3Mode ? bgPlayback.isPlaying : isPlaying}
          onPrev={() => {
            triggerSmoothFadeOutThen(() => {
              if (onPrevious) onPrevious();
              else if (isMp3Mode) onSeekMp3(0);
              else seekTo(0);
            });
          }}
          onTogglePlayPause={() => {
            if (isMp3Mode) {
              onToggleMp3PlayPause();
              return;
            }
            if (isYouTube && ytPlayerRef.current) {
              try {
                if (isPlaying) ytPlayerRef.current.pauseVideo?.();
                else ytPlayerRef.current.playVideo?.();
              } catch {
                // ignore
              }
              return;
            }
            const el = htmlMediaRef.current;
            if (!el) return;
            if (el.paused) void el.play().catch(() => undefined);
            else el.pause();
          }}
          onNext={() => triggerSmoothFadeOutThen(onNext)}
          onSeekForward15={() => {
            if (isMp3Mode) onSeekMp3((bgPlayback.currentTimeSec || 0) + 15);
            else seekTo(currentSec + 15);
          }}
          onClose={() => setShowDrivingMode(false)}
        />
      )}
    </section>
  );
};
