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
  Film,
  Headphones,
  Languages,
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
  Sparkles,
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
  type VideoSummaryResult,
} from '../types';
import { MovieVerifyCommentsPanel } from './MovieVerifyCommentsPanel';
import { buildSafeShareUrl } from '../utils/advancedPlayerFeatures';
import type { AdminFeatureFlags } from '../utils/firebaseAdmin';
import { TURBO_HLS_CONFIG } from '../shared/player/turboPlayer';
import { findActiveCue, type SubtitleCue } from '../shared/subtitles/parser';
import { fetchVideoSubtitles, translateCueWindow } from '../shared/subtitles/translator';
import { PlayerOverflowMenu } from './PlayerOverflowMenu';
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
}

type YtInstance = {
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
}) => {
  const stageWrapperRef = useRef<HTMLDivElement | null>(null);
  const ytHostRef = useRef<HTMLDivElement | null>(null);
  const ytPlayerRef = useRef<YtInstance | null>(null);
  const htmlMediaRef = useRef<HTMLVideoElement | null>(null);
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
  const noiseGateRafRef = useRef<number | null>(null);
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
  const lastSkippedSponsorEndRef = useRef(-1);
  const playbackSpeedRef = useRef(safety.playbackSpeed);
  const hdClarityRef = useRef(safety.hdClarity);
  const autoFallbackIdsRef = useRef<Set<string>>(new Set());
  const onVideoEndedRef = useRef(onVideoEnded);
  const onRetryDirectStreamRef = useRef(onRetryDirectStream);
  const mediaRef = useRef(media);

  useEffect(() => {
    playbackSpeedRef.current = safety.playbackSpeed;
  }, [safety.playbackSpeed]);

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
    setStartDraft(safety.abLoopA !== null ? String(safety.abLoopA) : '');
    setEndDraft(safety.abLoopB !== null ? String(safety.abLoopB) : '');
  }, [safety.abLoopA, safety.abLoopB]);

  useEffect(() => {
    lastSkippedSponsorEndRef.current = -1;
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
  }, [media.id, media.source, media.streamUrl]);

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

  const activeSubtitleText = useMemo(() => {
    if (subtitleLang === 'off' || !subtitleCues.length) return '';
    const cue = findActiveCue(subtitleCues, Math.round(currentSec * 1000));
    if (!cue) return '';
    return translatedCueMap[cue.id] || cue.text;
  }, [subtitleLang, subtitleCues, currentSec, translatedCueMap]);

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
        while (hostEl.firstChild) {
          hostEl.removeChild(hostEl.firstChild);
        }
      }
      return;
    }

    let cancelled = false;
    let playbackStarted = false;
    let lastYtState = -1;
    const readyFallbackTimer = window.setTimeout(() => {
      if (!cancelled) setIsVideoReady(true);
    }, 1200);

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
    }, 4200);

    const hostEl = ytHostRef.current;
    if (hostEl) {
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
        if (!cancelled) setIsVideoReady(true);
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
                  if (hdClarityRef.current) {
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
                  if (hdClarityRef.current) {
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
                if (ev.data === 0) onVideoEndedRef.current();
              },
              onError: (ev: { data: number }) => {
                if (cancelled) return;
                playbackStarted = true;
                const code = Number(ev.data || 0);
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

    if (isDirectHls) {
      // Safari / iOS native HLS playback
      if (el.canPlayType('application/vnd.apple.mpegurl')) {
        el.src = directSrc;
        startPlayback();
      } else if (Hls.isSupported()) {
        const navConn = (navigator as unknown as { connection?: { effectiveType?: string; saveData?: boolean } }).connection;
        const slowNet = Boolean(navConn?.saveData) || /(^|-)2g|3g/.test(String(navConn?.effectiveType || ''));
        hlsInstance = new Hls({
          ...TURBO_HLS_CONFIG,
          enableWorker: true,
          lowLatencyMode: false,
          capLevelToPlayerSize: true,
          maxBufferLength: slowNet ? 18 : 30,
          maxMaxBufferLength: slowNet ? 36 : 60,
          startLevel: slowNet ? 0 : -1,
        });
        hlsInstance.loadSource(directSrc);
        hlsInstance.attachMedia(el);
        hlsInstance.on(Hls.Events.MANIFEST_PARSED, () => {
          setIsVideoReady(true);
          startPlayback();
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
      if (hlsInstance) {
        hlsInstance.destroy();
        hlsInstance = null;
      }
    };
  }, [isYouTube, isMp3Mode, directSrc, media.id, directCandidateIdx, directCandidates.length]);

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
    try {
      const yt = ytPlayerRef.current;
      if (yt) {
        yt.setPlaybackRate?.(safety.playbackSpeed);
        if (targetVolumePct <= 0) {
          yt.mute?.();
        } else {
          yt.unMute?.();
          yt.setVolume?.(targetVolumePct);
        }
      }
    } catch {
      // ignore
    }
    const el = htmlMediaRef.current;
    if (el) {
      el.playbackRate = safety.playbackSpeed;
      el.volume = Math.max(0, Math.min(1, targetVolumePct / 100));
    }
  }, [safety.playbackSpeed, targetVolumePct]);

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

        hp.connect(voicePeak);
        voicePeak.connect(lp);
        lp.connect(bass);
        bass.connect(treble);
        treble.connect(compressor);
        compressor.connect(analyser);
        analyser.connect(noiseGateGain);
        noiseGateGain.connect(gain);
        gain.connect(ctx.destination);

        audioCtxRef.current = ctx;
        highpassFilterRef.current = hp;
        voiceBandFilterRef.current = voicePeak;
        lowpassFilterRef.current = lp;
        bassFilterRef.current = bass;
        trebleFilterRef.current = treble;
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
      // Real 300Hz–3400Hz speech-band isolation + Islamic vocal clarity mode
      hp.frequency.setTargetAtTime(safety.noiseFilter ? 280 : useVocalDsp ? 140 : 20, now, 0.04);
      hp.Q.setTargetAtTime(safety.noiseFilter ? 0.9 : 0.707, now, 0.04);
      voicePeak.frequency.setTargetAtTime(useVocalDsp ? 1450 : 1800, now, 0.04);
      voicePeak.gain.setTargetAtTime(safety.noiseFilter ? 3.5 : useVocalDsp ? 5.5 : 0, now, 0.04);
      lp.frequency.setTargetAtTime(safety.noiseFilter ? 3600 : useVocalDsp ? 4200 : 20000, now, 0.04);
      compressor.ratio.setTargetAtTime(safety.noiseFilter ? 5.0 : 2.0, now, 0.04);
      compressor.threshold.setTargetAtTime(safety.noiseFilter ? -28 : -18, now, 0.04);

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
      gain.gain.setTargetAtTime(Math.max(0.5, Math.min(2.0, safety.audioBoost)), now, 0.04);

      if (noiseGateRafRef.current !== null) {
        window.clearInterval(noiseGateRafRef.current);
        noiseGateRafRef.current = null;
      }
      if (safety.noiseFilter) {
        const samples = new Float32Array(analyser.fftSize);
        let noiseFloorRms = 0.014;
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
          const gateTarget = rms >= threshold ? 1.0 : 0.16;
          noiseGateGain.gain.setTargetAtTime(
            gateTarget,
            audioCtxRef.current.currentTime,
            gateTarget > 0.5 ? 0.015 : 0.085,
          );
        }, 35);
      } else {
        noiseGateGain.gain.setTargetAtTime(1.0, now, 0.04);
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
    utter.rate = Math.max(
      0.75,
      Math.min(1.8, safety.playbackSpeed * (activeCueGender === 'female' ? 1.05 : 1.01)),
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
      <div className="player-stage-wrapper" ref={stageWrapperRef}>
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
              onOpenSummarizer={
                features.aiAssistant
                  ? () => {
                      if (!showSummarizer && !videoSummary && !summaryBusy) {
                        void handleSummarizeVideo();
                      } else {
                        setShowSummarizer((v) => !v);
                      }
                    }
                  : undefined
              }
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
            />
          </div>
        )}
        <div
          className={isMp3Mode ? 'player-stage mp3-mode-stage' : 'player-stage'}
          style={brightnessBoosted && !isMp3Mode ? { filter: 'brightness(1.25)' } : undefined}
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
                  style={safety.faceBlurMode === 'FULL_BLUR' ? { filter: 'blur(22px)' } : undefined}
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
                    onVideoEndedRef.current();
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
                    : isYouTube
                      ? blurLabel
                      : blurredFaceCount > 0
                        ? `${blurLabel} • ${blurredFaceCount} masked`
                        : `${blurLabel} • Active`}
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

          {hudToast && !embedError && (
            <div className="player-hud-toast" role="status" aria-live="polite" data-testid="player-hud-toast">
              {hudToast}
            </div>
          )}

          {activeSubtitleText && !isMp3Mode && (
            <div
              role="region"
              aria-live="polite"
              style={{
                position: 'absolute',
                bottom: 54,
                left: '50%',
                transform: 'translateX(-50%)',
                maxWidth: '88%',
                padding: '4px 10px',
                borderRadius: 6,
                background: 'rgba(0,0,0,0.72)',
                color: '#ffffff',
                fontSize: 13,
                lineHeight: 1.35,
                textAlign: 'center',
                pointerEvents: 'none',
                zIndex: 14,
              }}
            >
              {activeSubtitleText}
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
            <div className="player-title-block">
              <div className="player-title-text">{media.title}</div>
              <div className="card-meta" style={{ display: 'flex', alignItems: 'center', flexWrap: 'wrap', gap: 8 }}>
                <span>
                  {media.channel}
                  {isMp3Mode ? ' • Audio' : media.source === 'OFFLINE_LOCAL' ? ' • Offline' : ''}
                  {isAbActive && !isMp3Mode ? ` • A-B ${safety.abLoopA}s–${safety.abLoopB}s` : ''}
                </span>
                {media.channel && onToggleSubscribeChannel && (
                  <button
                    type="button"
                    data-testid="player-subscribe-btn"
                    onClick={() => onToggleSubscribeChannel(media.channel)}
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
          </div>
          <div className="player-controls-row">
            <div
              className="player-control-group primary-group"
              role="group"
              aria-label="Playback and mode controls"
            >
              <button
                type="button"
                className="icon-btn primary"
                disabled={isMp3Mode && bgPlayback.isPreparing}
                onClick={togglePlayPause}
                title={effectiveIsPlaying ? 'Pause' : 'Play'}
                aria-label={effectiveIsPlaying ? 'Pause playback' : 'Play playback'}
              >
                {effectiveIsPlaying ? <Pause size={15} /> : <Play size={15} />}
                <span>
                  {isMp3Mode && bgPlayback.isPreparing
                    ? 'Wait…'
                    : effectiveIsPlaying
                      ? 'Pause'
                      : 'Play'}
                </span>
              </button>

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

              <button
                type="button"
                className="icon-btn icon-only"
                onClick={onNext}
                title="Next Video"
                aria-label="Next video"
              >
                <SkipForward size={15} />
              </button>
            </div>

            <div
              className="player-control-group"
              role="group"
              aria-label="Downloads and share controls"
            >
              {features.downloads && media.source !== 'OFFLINE_LOCAL' && (
                <div style={{ position: 'relative' }}>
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
                  {showDownloadPicker && (
                    <div
                      role="menu"
                      aria-label="Unified download options"
                      style={{
                        position: 'absolute',
                        bottom: '115%',
                        left: 0,
                        minWidth: 256,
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
            <div className="sleep-timer-chips">
              <button
                type="button"
                className={`mini-btn ${!isSleepActive ? 'play' : ''}`}
                onClick={() => {
                  onSetSleepTimerMinutes(0);
                  showHudToast('Sleep Off');
                }}
              >
                {t(language, 'sleepTimerOff')}
              </button>
              {[15, 30, 45, 60].map((mins) => {
                const isSelected =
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
                    className={`mini-btn ${isSelected ? 'play' : ''}`}
                    onClick={() => {
                      onSetSleepTimerMinutes(mins);
                      showHudToast(`Sleep ${mins}m`);
                    }}
                  >
                    {mins}m
                  </button>
                );
              })}
              {onSetSleepTimerEndOfVideo && (
                <button
                  type="button"
                  className={`mini-btn ${sleepTimerEndOfVideo ? 'play' : ''}`}
                  onClick={() => {
                    const next = !sleepTimerEndOfVideo;
                    onSetSleepTimerEndOfVideo(next);
                    showHudToast(next ? 'Sleep: End of video' : 'Sleep Off');
                  }}
                  data-testid="web-sleep-end-of-video"
                >
                  {t(language, 'sleepTimerEndOfVideo')}
                </button>
              )}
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

        {features.aiAssistant && (
          <div className="summarizer-card">
            <div className="summarizer-header">
              <button
                type="button"
                className="mini-btn"
                onClick={() => {
                  if (!showSummarizer && !videoSummary && !summaryBusy) {
                    void handleSummarizeVideo();
                  } else {
                    setShowSummarizer((v) => !v);
                  }
                }}
                style={{ border: 'none', background: 'transparent', padding: 0, fontWeight: 700, color: 'var(--secondary)' }}
              >
                <Sparkles size={14} /> {t(language, 'summarizerTitle')}
                {showSummarizer ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
              </button>
              <button
                type="button"
                className="mini-btn play"
                disabled={summaryBusy}
                onClick={() => void handleSummarizeVideo()}
              >
                <Sparkles size={12} />{' '}
                {summaryBusy ? t(language, 'summarizingButton') : t(language, 'summarizeButton')}
              </button>
            </div>

            {showSummarizer && (
              <>
                {summaryError && (
                  <div style={{ fontSize: 12, color: '#fb7185' }}>{summaryError}</div>
                )}
                {!videoSummary && !summaryBusy && !summaryError && (
                  <div className="card-meta">{t(language, 'summaryEmptyHint')}</div>
                )}
                {videoSummary && (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                    <div>
                      <div className="summarizer-section-title">
                        {t(language, 'summaryOverview')}
                        {videoSummary.provider ? ` • ${videoSummary.provider}` : ''}
                      </div>
                      <div className="summarizer-overview">{videoSummary.overview}</div>
                    </div>

                    {videoSummary.timestamps.length > 0 && (
                      <div>
                        <div className="summarizer-section-title">
                          {t(language, 'summaryTimestamps')}
                        </div>
                        <div className="summarizer-timestamps">
                          {videoSummary.timestamps.map((ts, idx) => (
                            <div key={`${ts.timeLabel}_${idx}`} className="timestamp-row">
                              <button
                                type="button"
                                className="timestamp-chip"
                                onClick={() =>
                                  isMp3Mode ? onSeekMp3(ts.timeSec) : seekTo(ts.timeSec)
                                }
                              >
                                {ts.timeLabel}
                              </button>
                              <span>{ts.text}</span>
                            </div>
                          ))}
                        </div>
                      </div>
                    )}

                    {videoSummary.techSteps.length > 0 && (
                      <div>
                        <div className="summarizer-section-title">
                          {t(language, 'summaryTechSteps')}
                        </div>
                        <ol className="summarizer-steps">
                          {videoSummary.techSteps.map((step, idx) => (
                            <li key={idx}>{step}</li>
                          ))}
                        </ol>
                      </div>
                    )}
                  </div>
                )}
              </>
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
    </section>
  );
};
