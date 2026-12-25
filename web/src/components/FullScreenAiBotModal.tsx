import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  Bot,
  Brain,
  Check,
  CheckCircle2,
  Copy,
  Download,
  Film,
  ImagePlus,
  Play,
  Plus,
  Send,
  Settings,
  ShieldCheck,
  Trash2,
  X,
} from 'lucide-react';
import type {
  AiChatMessage,
  AiConfig,
  AppLanguage,
  MediaItem,
  SafetySettings,
} from '../types';
import type { FirebaseAdminConfig } from '../utils/firebaseAdmin';
import { askAutoRotatingAi, type InlineImagePart } from '../utils/zeroKeyAiClient';
import {
  buildAuthenticityContext,
  buildCreatorAdminContext,
  buildCreatorIdentityReply,
  buildVerifiedMediaFallbackReply,
  classifyAiIntent,
  extractMediaSearchQueryFromPrompt,
  extractYouTubeVideoId,
  isCreatorIdentityQuery,
} from '../utils/aiIntent';
import {
  buildSystemMemoryPrompt,
  createEmptyMemoryProfile,
  getDailyAiUsedCount,
  incrementDailyAiUsage,
  learnFromAiExchange,
  loadPersistedAiChat,
  loadUserAiMemory,
  savePersistedAiChat,
  saveUserAiMemory,
  type UserAiMemoryProfile,
} from '../utils/userAiMemory';
import { annotateWebItemAuthenticity } from '../utils/zones';
import { getLanguageNameForPrompt, t } from '../utils/i18n';

interface FullScreenAiBotModalProps {
  open: boolean;
  userKey: string;
  initialPrompt?: string;
  apiBase: string;
  language: AppLanguage;
  safety: SafetySettings;
  aiConfig: AiConfig;
  adminConfig: FirebaseAdminConfig;
  onClose: () => void;
  onClearInitialPrompt?: () => void;
  onUpdateAiConfig: (cfg: AiConfig) => void;
  onPlayMedia: (item: MediaItem) => void;
  onPlayYouTubeId: (videoId: string, titleHint?: string) => void;
  onDownloadMedia: (item: MediaItem, format: 'mp4' | 'mp3') => void;
  onAddToPlaylist: (item: MediaItem) => void;
}

interface PendingAttachment {
  kind: 'photo' | 'video';
  label: string;
  previewUrl: string;
  frames: InlineImagePart[];
}

const URL_SPLIT_RE = /(https?:\/\/[\w\-._~:/?#[\]@!$&'()*+,;=%]+)/gi;

async function resizeImageFileToPart(file: File): Promise<PendingAttachment> {
  const objectUrl = URL.createObjectURL(file);
  try {
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const el = new Image();
      el.onload = () => resolve(el);
      el.onerror = () => reject(new Error('Could not decode selected photo'));
      el.src = objectUrl;
    });
    const maxEdge = 1024;
    const scale = Math.min(1, maxEdge / Math.max(img.naturalWidth || 1, img.naturalHeight || 1));
    const width = Math.max(1, Math.round((img.naturalWidth || 512) * scale));
    const height = Math.max(1, Math.round((img.naturalHeight || 512) * scale));
    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext('2d');
    if (!ctx) throw new Error('Canvas unavailable');
    ctx.drawImage(img, 0, 0, width, height);
    const dataUrl = canvas.toDataURL('image/jpeg', 0.82);
    const dataBase64 = dataUrl.split(',')[1] || '';
    return {
      kind: 'photo',
      label: file.name || 'Photo',
      previewUrl: dataUrl,
      frames: [{ mimeType: 'image/jpeg', dataBase64 }],
    };
  } finally {
    URL.revokeObjectURL(objectUrl);
  }
}

async function extractVideoKeyframes(file: File): Promise<PendingAttachment> {
  const objectUrl = URL.createObjectURL(file);
  const video = document.createElement('video');
  video.muted = true;
  video.playsInline = true;
  video.preload = 'auto';
  video.src = objectUrl;

  try {
    await new Promise<void>((resolve, reject) => {
      const timer = window.setTimeout(() => reject(new Error('Video metadata timed out')), 12_000);
      video.onloadedmetadata = () => {
        window.clearTimeout(timer);
        resolve();
      };
      video.onerror = () => {
        window.clearTimeout(timer);
        reject(new Error('Unsupported video format in this browser'));
      };
    });

    const duration = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : 1;
    const samplePoints =
      duration <= 2 ? [0.1] : [0.08, 0.35, 0.65, 0.88].map((r) => Math.max(0.05, Math.min(duration - 0.05, duration * r)));

    const maxEdge = 768;
    const vw = video.videoWidth || 640;
    const vh = video.videoHeight || 360;
    const scale = Math.min(1, maxEdge / Math.max(vw, vh));
    const canvas = document.createElement('canvas');
    canvas.width = Math.max(1, Math.round(vw * scale));
    canvas.height = Math.max(1, Math.round(vh * scale));
    const ctx = canvas.getContext('2d');
    if (!ctx) throw new Error('Canvas unavailable');

    const frames: InlineImagePart[] = [];
    let previewUrl = '';

    for (const targetSec of samplePoints) {
      await new Promise<void>((resolve) => {
        const timer = window.setTimeout(resolve, 2500);
        const onSeeked = () => {
          window.clearTimeout(timer);
          video.removeEventListener('seeked', onSeeked);
          resolve();
        };
        video.addEventListener('seeked', onSeeked);
        try {
          video.currentTime = targetSec;
        } catch {
          window.clearTimeout(timer);
          video.removeEventListener('seeked', onSeeked);
          resolve();
        }
      });
      ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
      const dataUrl = canvas.toDataURL('image/jpeg', 0.78);
      if (!previewUrl) previewUrl = dataUrl;
      const b64 = dataUrl.split(',')[1] || '';
      if (b64) {
        frames.push({ mimeType: 'image/jpeg', dataBase64: b64 });
      }
    }

    if (!frames.length) {
      throw new Error('Could not extract frames from video');
    }

    return {
      kind: 'video',
      label: `${file.name || 'Video'} (${frames.length} frames)`,
      previewUrl,
      frames,
    };
  } finally {
    video.pause();
    video.removeAttribute('src');
    video.load();
    URL.revokeObjectURL(objectUrl);
  }
}

function sanitizeReplyYouTubeLinks(replyText: string, candidates: MediaItem[]): string {
  if (!candidates.length) return replyText;
  const verifiedIds = new Set(candidates.map((c) => c.id));
  let fallbackIdx = 0;
  return replyText.replace(URL_SPLIT_RE, (rawUrl) => {
    const clean = rawUrl.replace(/[.,;)\]>'"]+$/, '');
    const trailing = rawUrl.slice(clean.length);
    const ytId = extractYouTubeVideoId(clean);
    if (!ytId) return rawUrl;
    if (verifiedIds.has(ytId)) {
      return `https://www.youtube.com/watch?v=${ytId}${trailing}`;
    }
    const replacement = candidates[fallbackIdx % candidates.length];
    fallbackIdx += 1;
    return `https://www.youtube.com/watch?v=${replacement.id}${trailing}`;
  });
}

export const FullScreenAiBotModal: React.FC<FullScreenAiBotModalProps> = ({
  open,
  userKey,
  initialPrompt,
  apiBase,
  language,
  safety,
  aiConfig,
  adminConfig,
  onClose,
  onClearInitialPrompt,
  onUpdateAiConfig,
  onPlayMedia,
  onPlayYouTubeId,
  onDownloadMedia,
  onAddToPlaylist,
}) => {
  const [messages, setMessages] = useState<AiChatMessage[]>(() => loadPersistedAiChat(userKey));
  const [memory, setMemory] = useState<UserAiMemoryProfile>(() => loadUserAiMemory(userKey));
  const [prompt, setPrompt] = useState('');
  const [busy, setBusy] = useState(false);
  const [errorText, setErrorText] = useState('');
  const [statusBadge, setStatusBadge] = useState('Zero-Key Auto-Rotating Free AI Pool');
  const [showMemoryPanel, setShowMemoryPanel] = useState(false);
  const [showSettingsPanel, setShowSettingsPanel] = useState(false);
  const [customFactDraft, setCustomFactDraft] = useState('');
  const [attachment, setAttachment] = useState<PendingAttachment | null>(null);
  const [attachmentBusy, setAttachmentBusy] = useState(false);
  const [copiedId, setCopiedId] = useState<string | null>(null);

  const abortRef = useRef<AbortController | null>(null);
  const photoInputRef = useRef<HTMLInputElement | null>(null);
  const videoInputRef = useRef<HTMLInputElement | null>(null);
  const scrollEndRef = useRef<HTMLDivElement | null>(null);
  const lastInitialPromptRef = useRef<string>('');

  // Reload per-user memory & chat when userKey changes
  useEffect(() => {
    setMemory(loadUserAiMemory(userKey));
    setMessages(loadPersistedAiChat(userKey));
  }, [userKey]);

  // Persist unlimited chat history
  useEffect(() => {
    savePersistedAiChat(messages, userKey);
  }, [messages, userKey]);

  // Auto-scroll to newest message
  useEffect(() => {
    if (!open) return;
    scrollEndRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' });
  }, [messages, busy, open]);

  // Close on Escape
  useEffect(() => {
    if (!open) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, onClose]);

  const fetchVerifiedYouTubeCandidates = useCallback(
    async (query: string, signal?: AbortSignal): Promise<MediaItem[]> => {
      const base = apiBase.replace(/\/+$/, '');
      const runPass = async (q: string, countryFilter: string): Promise<MediaItem[]> => {
        const params = new URLSearchParams({
          action: 'search',
          q,
          countryFilter,
          gl: countryFilter === 'ALL' ? 'BD' : countryFilter,
          hl: language || 'en',
          isIslamic: safety.islamicMode ? '1' : '0',
          isKidsSafe: safety.kidsZone ? '1' : '0',
        });
        const res = await fetch(`${base}/api/yt?${params.toString()}`, {
          headers: { Accept: 'application/json' },
          signal,
        });
        if (!res.ok) return [];
        const data = await res.json().catch(() => ({}));
        const rawItems: MediaItem[] = Array.isArray(data?.items) ? data.items : [];
        return rawItems
          .filter((item) => item && typeof item.id === 'string' && /^[a-zA-Z0-9_-]{11}$/.test(item.id))
          .slice(0, 6)
          .map((item) => annotateWebItemAuthenticity(item));
      };

      try {
        const firstPass = await runPass(query, safety.countryFilter || 'ALL');
        if (firstPass.length > 0) return firstPass;
        // Second-pass global fallback with broader query
        const cleanFallback = query.replace(/\b(full\s*movie|link|links|youtube)\b/gi, '').trim() || query;
        return await runPass(`${cleanFallback} official`, 'ALL');
      } catch {
        return [];
      }
    },
    [apiBase, language, safety.countryFilter, safety.islamicMode, safety.kidsZone],
  );

  const handleSend = useCallback(
    async (overridePrompt?: string) => {
      const rawText = (overridePrompt ?? prompt).trim();
      const pending = overridePrompt ? null : attachment;
      if (!rawText && !pending) return;

      const effectivePrompt =
        rawText ||
        (pending?.kind === 'video'
          ? 'Analyze this uploaded video frame-by-frame and explain what is happening.'
          : 'Analyze this uploaded photo in detail and answer clearly.');

      const dailyLimit =
        typeof adminConfig.dailyAiChatLimit === 'number' && Number.isFinite(adminConfig.dailyAiChatLimit)
          ? Math.max(0, Math.floor(adminConfig.dailyAiChatLimit))
          : 5;
      const usedToday = getDailyAiUsedCount(userKey);
      if (dailyLimit > 0 && usedToday >= dailyLimit) {
        const isBn = language === 'bn' || /[\u0980-\u09FF]/.test(effectivePrompt);
        const limitText = isBn
          ? `আজকের ফ্রি AI চ্যাট লিমিট (${dailyLimit}/${dailyLimit}) শেষ হয়ে গেছে। আগামীকাল আবার ফ্রি লিমিট রিসেট হবে (অ্যাডমিন TRICK A4IF চাইলে লিমিট বাড়াতে পারবেন)।`
          : `You've reached today's free AI chat limit (${dailyLimit}/${dailyLimit}). Your free quota resets tomorrow automatically (Admin TRICK A4IF can adjust this limit anytime).`;
        setMessages((prev) => [
          ...prev,
          {
            id: `u_${Date.now()}_lim`,
            isUser: true,
            text: effectivePrompt,
            candidates: [],
            attachmentLabel: pending?.label,
            attachmentType: pending?.kind,
            timestampMs: Date.now(),
          },
          {
            id: `a_${Date.now()}_lim`,
            isUser: false,
            text: limitText,
            candidates: [],
            providerBadge: 'Free Daily Quota',
            timestampMs: Date.now(),
          },
        ]);
        if (!overridePrompt) {
          setPrompt('');
          setAttachment(null);
        }
        return;
      }

      setErrorText('');
      if (!overridePrompt) {
        setPrompt('');
        setAttachment(null);
      }

      const userMsg: AiChatMessage = {
        id: `u_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
        isUser: true,
        text: effectivePrompt,
        candidates: [],
        attachmentLabel: pending?.label,
        attachmentType: pending?.kind,
        timestampMs: Date.now(),
      };
      setMessages((prev) => [...prev, userMsg]);

      const creatorContext = buildCreatorAdminContext(adminConfig);
      if (!pending && isCreatorIdentityQuery(effectivePrompt)) {
        const creatorReply = buildCreatorIdentityReply(effectivePrompt, language, creatorContext);
        incrementDailyAiUsage(userKey);
        const updatedMemory = learnFromAiExchange(memory, effectivePrompt, []);
        setMemory(updatedMemory);
        setMessages((prev) => [
          ...prev,
          {
            id: `a_${Date.now()}_creator`,
            isUser: false,
            text: creatorReply,
            candidates: [],
            providerBadge: 'TRICK A4IF Official',
            timestampMs: Date.now(),
          },
        ]);
        return;
      }

      abortRef.current?.abort();
      const ctrl = new AbortController();
      abortRef.current = ctrl;
      setBusy(true);

      try {
        const intent = pending ? 'casual_chat' : classifyAiIntent(effectivePrompt);
        let candidates: MediaItem[] = [];
        let authenticityContext = '';

        if (intent === 'media_search' || intent === 'youtube_verify') {
          const searchQ = extractMediaSearchQueryFromPrompt(effectivePrompt);
          candidates = await fetchVerifiedYouTubeCandidates(searchQ, ctrl.signal);
          authenticityContext = buildAuthenticityContext(candidates, effectivePrompt);
        }

        // Self-train user memory from this conversation exchange
        const updatedMemory = learnFromAiExchange(memory, effectivePrompt, candidates);
        setMemory(updatedMemory);
        const memoryPrompt = buildSystemMemoryPrompt(updatedMemory);

        const langName = getLanguageNameForPrompt(language);
        const systemParts = [
          `You are ${aiConfig.name || 'TRICK A4IF AI Assistant'}, a free intelligent multimodal assistant invented and created by TRICK A4IF inside TRICK A4IF TUBE.`,
          'OFFICIAL CREATOR RULE: Your creator, inventor, founder, and admin is TRICK A4IF. This entire app and AI platform is TRICK A4IF\'s original invention. Whenever asked who created you, who made this app, or for admin details, always proudly credit TRICK A4IF and share the Official Admin Data below.',
          `Reply naturally in the user's language (default UI language: ${langName}; mirror Bangla, Banglish, Hindi, Urdu, or English automatically).`,
          'You can analyze uploaded photos and video frames, recommend real movies/songs/natoks, and remember user preferences.',
          'CRITICAL LINK RULE: NEVER invent, guess, or fabricate YouTube URLs. ONLY output exact https://www.youtube.com/watch?v=<ID> URLs that appear in the Verified YouTube Results block below.',
          `[OFFICIAL CREATOR & ADMIN DATA]\n${creatorContext}`,
        ];
        if (memoryPrompt) systemParts.push(memoryPrompt);
        if (authenticityContext) systemParts.push(authenticityContext);

        const recentHistory = messages.slice(-12).map((m) => ({
          role: (m.isUser ? 'user' : 'assistant') as 'user' | 'assistant',
          content: m.text,
        }));

        let replyText = '';
        let providerBadge = '';

        try {
          const aiRes = await askAutoRotatingAi({
            apiBase,
            prompt: effectivePrompt,
            systemPrompt: systemParts.join('\n\n'),
            customTrainingNotes: adminConfig.customAiTrainingNotes,
            language: langName,
            countryFilter: safety.countryFilter || 'ALL',
            preferredProvider: aiConfig.apiKey
              ? aiConfig.provider.toLowerCase()
              : 'auto',
            optionalApiKey: aiConfig.apiKey || undefined,
            task: intent === 'casual_chat' ? 'chat' : 'media_search',
            history: recentHistory,
            inlineImages: pending?.frames,
            signal: ctrl.signal,
          });
          replyText = sanitizeReplyYouTubeLinks(aiRes.reply, candidates);
          providerBadge = `${aiRes.provider} • ${aiRes.model}`;
          setStatusBadge(`${aiRes.provider} (${aiRes.model}) • ${aiRes.latencyMs}ms`);
        } catch (aiErr) {
          if (aiErr instanceof DOMException && aiErr.name === 'AbortError') {
            throw aiErr;
          }
          // If media search returned real verified videos, still deliver working clickable links!
          if (candidates.length > 0) {
            replyText = buildVerifiedMediaFallbackReply(
              candidates,
              effectivePrompt,
              /[\u0980-\u09FF]/.test(effectivePrompt) || language === 'bn' ? 'bn' : 'en',
            );
            providerBadge = 'Verified YouTube Search Fallback';
            setStatusBadge('Verified YouTube Fallback (Links Ready)');
          } else {
            throw aiErr;
          }
        }

        // Guarantee at least one verified link is visible when user explicitly asked for links
        if (
          candidates.length > 0 &&
          !replyText.includes('youtube.com/watch?v=') &&
          !replyText.includes('youtu.be/')
        ) {
          const topLinks = candidates
            .slice(0, 3)
            .map((c, i) => `${i + 1}. ${c.title}\nhttps://www.youtube.com/watch?v=${c.id}`)
            .join('\n');
          replyText = `${replyText}\n\nVerified Playable Links:\n${topLinks}`;
        }

        incrementDailyAiUsage(userKey);
        const botMsg: AiChatMessage = {
          id: `a_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
          isUser: false,
          text: replyText,
          candidates,
          providerBadge,
          timestampMs: Date.now(),
        };
        setMessages((prev) => [...prev, botMsg]);
      } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') {
          setErrorText('Stopped generation.');
        } else {
          setErrorText(
            err instanceof Error
              ? err.message
              : 'AI service temporarily busy. Tap Send to auto-switch free provider.',
          );
        }
      } finally {
        setBusy(false);
      }
    },
    [
      adminConfig,
      aiConfig.apiKey,
      aiConfig.name,
      aiConfig.provider,
      apiBase,
      attachment,
      fetchVerifiedYouTubeCandidates,
      language,
      memory,
      messages,
      prompt,
      safety.countryFilter,
      userKey,
    ],
  );

  // Trigger initialPrompt automatically when opened from "Ask AI About This Video"
  useEffect(() => {
    if (!open || !initialPrompt?.trim()) return;
    if (lastInitialPromptRef.current === initialPrompt) return;
    lastInitialPromptRef.current = initialPrompt;
    void handleSend(initialPrompt);
    onClearInitialPrompt?.();
  }, [open, initialPrompt, handleSend, onClearInitialPrompt]);

  const handlePhotoSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setAttachmentBusy(true);
    setErrorText('');
    try {
      const att = await resizeImageFileToPart(file);
      setAttachment(att);
    } catch (err) {
      setErrorText(err instanceof Error ? err.message : 'Failed to load photo.');
    } finally {
      setAttachmentBusy(false);
    }
  };

  const handleVideoSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setAttachmentBusy(true);
    setErrorText('');
    try {
      const att = await extractVideoKeyframes(file);
      setAttachment(att);
    } catch (err) {
      setErrorText(err instanceof Error ? err.message : 'Failed to extract video frames.');
    } finally {
      setAttachmentBusy(false);
    }
  };

  const handleCopyUrl = async (id: string, url: string) => {
    try {
      await navigator.clipboard.writeText(url);
      setCopiedId(id);
      window.setTimeout(() => setCopiedId((prev) => (prev === id ? null : prev)), 1800);
    } catch {
      // ignore clipboard errors
    }
  };

  const handleAddMemoryFact = () => {
    const clean = customFactDraft.trim();
    if (!clean) return;
    const next = saveUserAiMemory({
      ...memory,
      learnedFacts: Array.from(new Set([...memory.learnedFacts, clean])).slice(-24),
    });
    setMemory(next);
    setCustomFactDraft('');
  };

  const handleRemoveMemoryFact = (fact: string) => {
    const next = saveUserAiMemory({
      ...memory,
      learnedFacts: memory.learnedFacts.filter((f) => f !== fact),
    });
    setMemory(next);
  };

  const handleResetMemory = () => {
    const empty = saveUserAiMemory(createEmptyMemoryProfile(userKey));
    setMemory(empty);
  };

  const renderMessageTextWithClickableLinks = useCallback(
    (text: string) => {
      const parts = text.split(URL_SPLIT_RE);
      return parts.map((part, idx) => {
        if (!/^https?:\/\//i.test(part)) {
          return <React.Fragment key={idx}>{part}</React.Fragment>;
        }
        const cleanUrl = part.replace(/[.,;)\]>'"]+$/, '');
        const trailing = part.slice(cleanUrl.length);
        const ytId = extractYouTubeVideoId(cleanUrl);
        if (ytId) {
          return (
            <React.Fragment key={idx}>
              <button
                type="button"
                className="ai-inline-link-btn"
                onClick={() => {
                  onPlayYouTubeId(ytId);
                  onClose();
                }}
                title="Play directly inside TRICK A4IF TUBE"
              >
                <Play size={11} /> {cleanUrl}
              </button>
              {trailing}
            </React.Fragment>
          );
        }
        let safeHref = '';
        try {
          const parsed = new URL(cleanUrl);
          if (parsed.protocol === 'https:' || parsed.protocol === 'http:') {
            safeHref = parsed.href;
          }
        } catch {
          safeHref = '';
        }
        if (!safeHref) {
          return <React.Fragment key={idx}>{part}</React.Fragment>;
        }
        return (
          <React.Fragment key={idx}>
            <a
              href={safeHref}
              target="_blank"
              rel="noopener noreferrer"
              className="ai-inline-ext-link"
            >
              {cleanUrl}
            </a>
            {trailing}
          </React.Fragment>
        );
      });
    },
    [onClose, onPlayYouTubeId],
  );

  const quickStarters = useMemo(
    () =>
      (safety.countryFilter || 'ALL') === 'IN'
        ? [
            'Give me verified Bollywood full movie links',
            'Find latest Arijit Singh official songs',
            'Remember that I love Hindi action & thriller movies',
            'Analyze my uploaded photo or video',
          ]
        : [
            'বাংলা নতুন ফুল মুভির ভেরিফাইড লিংক দাও',
            'নতুন বাংলা নাটকের লিংক দাও',
            'মনে রাখো আমি বাংলা মুভি ও টেক ভিডিও পছন্দ করি',
            'Give me verified South Indian Hindi dubbed full movie links',
          ],
    [safety.countryFilter],
  );

  if (!open) return null;

  const memoryTraitCount =
    memory.favoriteGenres.length +
    memory.favoriteChannels.length +
    memory.learnedFacts.length +
    (memory.displayName ? 1 : 0);

  return (
    <div
      className="fullscreen-ai-overlay"
      role="dialog"
      aria-modal="true"
      aria-label="Full-Screen AI Bot Studio"
    >
      <header className="fullscreen-ai-header">
        <div className="fullscreen-ai-title-wrap">
          <button
            type="button"
            className="icon-btn"
            onClick={onClose}
            aria-label="Back to videos"
            title="Back"
          >
            <ArrowLeft size={18} />
          </button>
          <div className="fullscreen-ai-avatar" aria-hidden="true">
            <Bot size={18} />
          </div>
          <div style={{ minWidth: 0 }}>
            <div className="fullscreen-ai-heading">
              <span>{aiConfig.name || 'TRICK A4IF AI Assistant'}</span>
              {(() => {
                const limit =
                  typeof adminConfig.dailyAiChatLimit === 'number' &&
                  Number.isFinite(adminConfig.dailyAiChatLimit)
                    ? Math.max(0, Math.floor(adminConfig.dailyAiChatLimit))
                    : 5;
                const used = getDailyAiUsedCount(userKey);
                const rem = limit <= 0 ? Infinity : Math.max(0, limit - used);
                return (
                  <span className="ai-unlimited-badge" data-testid="ai-daily-quota-badge">
                    {limit <= 0 ? 'FREE' : `${rem}/${limit} FREE`}
                  </span>
                );
              })()}
            </div>
            <div className="fullscreen-ai-subtitle">
              Built by TRICK A4IF • 100% Free • {memory.conversationCount} chats trained
            </div>
          </div>
        </div>

        <div className="fullscreen-ai-actions">
          <button
            type="button"
            className={`mini-btn ${showMemoryPanel ? 'play' : ''}`}
            onClick={() => {
              setShowMemoryPanel((v) => !v);
              setShowSettingsPanel(false);
            }}
            title="Per-user Self-Training AI Memory"
          >
            <Brain size={14} /> Memory ({memoryTraitCount})
          </button>
          <button
            type="button"
            className={`mini-btn ${showSettingsPanel ? 'play' : ''}`}
            onClick={() => {
              setShowSettingsPanel((v) => !v);
              setShowMemoryPanel(false);
            }}
            title="AI Engine Settings"
          >
            <Settings size={14} /> Engine
          </button>
          {messages.length > 0 && (
            <button
              type="button"
              className="mini-btn"
              onClick={() => {
                abortRef.current?.abort();
                setMessages([]);
                setErrorText('');
              }}
              title="Clear chat history"
            >
              <Trash2 size={14} />
            </button>
          )}
          <button
            type="button"
            className="icon-btn"
            onClick={onClose}
            aria-label="Close Full-Screen AI Assistant"
          >
            <X size={18} />
          </button>
        </div>
      </header>

      {showMemoryPanel && (
        <section className="ai-memory-box" aria-label="Self-training user memory">
          <div className="ai-memory-head">
            <div>
              <strong>Self-Training User Memory</strong>
              <div className="card-meta">
                Profile: <code>{memory.userKey}</code> • Automatically learns your tastes from every chat
              </div>
            </div>
            <button type="button" className="mini-btn" onClick={handleResetMemory}>
              <Trash2 size={12} /> Reset Memory
            </button>
          </div>
          <div className="ai-memory-pills">
            {memory.displayName && <span className="ai-mem-pill">Name: {memory.displayName}</span>}
            <span className="ai-mem-pill">Lang: {memory.preferredLanguage}</span>
            {memory.favoriteGenres.map((g) => (
              <span key={g} className="ai-mem-pill">
                Genre: {g}
              </span>
            ))}
            {memory.favoriteChannels.map((c) => (
              <span key={c} className="ai-mem-pill">
                Channel: {c}
              </span>
            ))}
          </div>
          {memory.learnedFacts.length > 0 && (
            <div className="ai-memory-facts">
              {memory.learnedFacts.map((fact) => (
                <div key={fact} className="ai-memory-fact-row">
                  <span>• {fact}</span>
                  <button
                    type="button"
                    className="mini-btn"
                    onClick={() => handleRemoveMemoryFact(fact)}
                    aria-label="Remove memory fact"
                  >
                    <X size={11} />
                  </button>
                </div>
              ))}
            </div>
          )}
          <div style={{ display: 'flex', gap: 8 }}>
            <input
              className="field"
              placeholder="Save a preference or note"
              value={customFactDraft}
              onChange={(e) => setCustomFactDraft(e.target.value)}
              onKeyDown={(e) => e.key === 'Enter' && handleAddMemoryFact()}
            />
            <button type="button" className="mini-btn play" onClick={handleAddMemoryFact}>
              <Plus size={13} /> Save
            </button>
          </div>
        </section>
      )}

      {showSettingsPanel && (
        <section className="ai-memory-box" aria-label="AI Engine Settings">
          <div className="ai-memory-head">
            <strong>Multi-Provider Free AI Pool &amp; Optional Key</strong>
            <span className="card-meta">Zero-key auto-rotation active by default</span>
          </div>
          <div className="ai-settings-grid">
            <input
              className="field"
              placeholder="Bot Name"
              value={aiConfig.name}
              onChange={(e) => onUpdateAiConfig({ ...aiConfig, name: e.target.value })}
            />
            <select
              className="field"
              value={aiConfig.provider}
              onChange={(e) => {
                const provider = e.target.value as AiConfig['provider'];
                const defaultModel =
                  provider === 'GEMINI'
                    ? 'gemini-2.5-flash'
                    : provider === 'CLAUDE'
                      ? 'claude-3-5-sonnet-latest'
                      : 'gpt-4o-mini';
                onUpdateAiConfig({ ...aiConfig, provider, model: defaultModel });
              }}
            >
              <option value="GEMINI">TRICK A4IF Cloud AI (Free Pool)</option>
              <option value="CLAUDE">Anthropic Claude</option>
              <option value="OPENAI">OpenAI</option>
              <option value="CUSTOM">Custom HTTPS API</option>
            </select>
            {aiConfig.provider === 'GEMINI' ? (
              <select
                className="field"
                value={
                  ['gemini-2.5-flash', 'gemini-2.5-flash-lite', 'gemini-2.5-pro'].includes(
                    aiConfig.model,
                  )
                    ? aiConfig.model
                    : 'gemini-2.5-flash'
                }
                onChange={(e) => onUpdateAiConfig({ ...aiConfig, model: e.target.value })}
              >
                <option value="gemini-2.5-flash">TRICK A4IF Flash</option>
                <option value="gemini-2.5-flash-lite">TRICK A4IF Turbo</option>
                <option value="gemini-2.5-pro">TRICK A4IF Ultra</option>
              </select>
            ) : (
              <input
                className="field"
                placeholder="Model ID"
                value={aiConfig.model}
                onChange={(e) => onUpdateAiConfig({ ...aiConfig, model: e.target.value })}
              />
            )}
            <input
              className="field"
              type="password"
              placeholder="Optional personal API key (leave empty for free pool)"
              value={aiConfig.apiKey}
              onChange={(e) => onUpdateAiConfig({ ...aiConfig, apiKey: e.target.value })}
            />
          </div>
        </section>
      )}

      <main className="fullscreen-ai-messages">
        {messages.length === 0 && (
          <div className="fullscreen-ai-empty">
            <div className="fullscreen-ai-hero-icon">
              <Bot size={34} />
            </div>
            <h2>{aiConfig.name || 'TRICK A4IF AI Assistant'}</h2>
            <p>
              Unlimited chat, Photo &amp; Video analysis, Verified Clickable YouTube Movie Links that
              play right inside the app, and automatic per-user Self-Training Memory.
            </p>
            <div className="ai-quick-chips" style={{ justifyContent: 'center' }}>
              {quickStarters.map((sample) => (
                <button
                  key={sample}
                  type="button"
                  className="ai-quick-chip"
                  disabled={busy}
                  onClick={() => void handleSend(sample)}
                >
                  {sample}
                </button>
              ))}
            </div>
          </div>
        )}

        {messages.map((msg) => (
          <div
            key={msg.id}
            className={`fullscreen-ai-bubble ${msg.isUser ? 'user' : 'bot'}`}
          >
            <div className="fullscreen-ai-bubble-meta">
              <span>{msg.isUser ? memory.displayName || 'You' : aiConfig.name || 'AI Assistant'}</span>
              {msg.attachmentLabel && (
                <span className="ai-attach-tag">
                  {msg.attachmentType === 'video' ? <Film size={11} /> : <ImagePlus size={11} />}{' '}
                  {msg.attachmentLabel}
                </span>
              )}
              {msg.providerBadge && <span className="ai-provider-tag">{msg.providerBadge}</span>}
            </div>

            <div className="fullscreen-ai-bubble-text">
              {renderMessageTextWithClickableLinks(msg.text)}
            </div>

            {msg.candidates.length > 0 && (
              <div className="ai-movie-card-grid">
                {msg.candidates.map((c) => {
                  const ytUrl = `https://www.youtube.com/watch?v=${c.id}`;
                  return (
                    <div key={c.id} className="ai-movie-card">
                      <div
                        className="ai-movie-thumb"
                        onClick={() => {
                          onPlayMedia(c);
                          onClose();
                        }}
                      >
                        <img src={c.thumbnailUrl} alt={c.title} loading="lazy" />
                        {c.durationText && <span className="duration-badge">{c.durationText}</span>}
                      </div>
                      <div className="ai-movie-body">
                        <div className="ai-movie-title">{c.title}</div>
                        <div className="card-meta" style={{ display: 'flex', gap: 5, flexWrap: 'wrap', alignItems: 'center' }}>
                          <span>{c.channel}</span>
                          {c.isVerifiedChannel && (
                            <span className="verified-badge">
                              <CheckCircle2 size={10} /> {t(language, 'verifiedBadge')}
                            </span>
                          )}
                          {!c.isVerifiedChannel && c.isOfficialChannel && (
                            <span className="official-badge">
                              <ShieldCheck size={10} /> {t(language, 'officialBadge')}
                            </span>
                          )}
                        </div>
                        <div className="ai-movie-actions">
                          <button
                            type="button"
                            className="mini-btn play"
                            onClick={() => {
                              onPlayMedia(c);
                              onClose();
                            }}
                          >
                            <Play size={12} /> Play In-App
                          </button>
                          <button
                            type="button"
                            className="mini-btn"
                            onClick={() => void handleCopyUrl(c.id, ytUrl)}
                          >
                            {copiedId === c.id ? <Check size={12} /> : <Copy size={12} />}
                            {copiedId === c.id ? 'Copied' : 'Link'}
                          </button>
                          <button
                            type="button"
                            className="mini-btn"
                            onClick={() => onDownloadMedia(c, 'mp4')}
                          >
                            <Download size={12} /> MP4
                          </button>
                          <button
                            type="button"
                            className="mini-btn"
                            onClick={() => onDownloadMedia(c, 'mp3')}
                          >
                            <Download size={12} /> MP3
                          </button>
                          <button
                            type="button"
                            className="mini-btn"
                            onClick={() => onAddToPlaylist(c)}
                          >
                            <Plus size={12} /> Save
                          </button>
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        ))}

        {busy && (
          <div className="fullscreen-ai-bubble bot">
            <div className="fullscreen-ai-bubble-meta">
              <span>{aiConfig.name || 'AI Assistant'}</span>
              <button
                type="button"
                className="mini-btn"
                onClick={() => abortRef.current?.abort()}
              >
                Stop
              </button>
            </div>
            <div className="card-meta">Thinking &amp; verifying playable links…</div>
          </div>
        )}

        {errorText && (
          <div className="ai-error-banner" role="alert">
            <span>{errorText}</span>
            <button type="button" className="mini-btn" onClick={() => setErrorText('')}>
              Dismiss
            </button>
          </div>
        )}

        <div ref={scrollEndRef} />
      </main>

      <footer className="fullscreen-ai-composer">
        <input
          ref={photoInputRef}
          type="file"
          accept="image/*"
          style={{ display: 'none' }}
          onChange={handlePhotoSelected}
        />
        <input
          ref={videoInputRef}
          type="file"
          accept="video/*"
          style={{ display: 'none' }}
          onChange={handleVideoSelected}
        />

        {attachment && (
          <div className="ai-attachment-preview">
            <img src={attachment.previewUrl} alt={attachment.label} />
            <div style={{ flex: 1, minWidth: 0 }}>
              <div style={{ fontSize: 12.5, fontWeight: 700, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                {attachment.kind === 'video' ? 'Video Keyframes Ready' : 'Photo Attached'}
              </div>
              <div className="card-meta">{attachment.label}</div>
            </div>
            <button
              type="button"
              className="mini-btn"
              onClick={() => setAttachment(null)}
              aria-label="Remove attachment"
            >
              <X size={13} />
            </button>
          </div>
        )}

        <div className="fullscreen-ai-input-row">
          <button
            type="button"
            className="icon-btn"
            disabled={busy || attachmentBusy}
            onClick={() => photoInputRef.current?.click()}
            title="Upload Photo for AI Vision"
            aria-label="Upload photo"
          >
            <ImagePlus size={18} />
          </button>
          <button
            type="button"
            className="icon-btn"
            disabled={busy || attachmentBusy}
            onClick={() => videoInputRef.current?.click()}
            title="Upload Video for AI Keyframe Analysis"
            aria-label="Upload video"
          >
            <Film size={18} />
          </button>
          <input
            className="field fullscreen-ai-input"
            placeholder={
              attachmentBusy
                ? 'Preparing media frames…'
                : 'Ask anything, request a movie link, or analyze a photo/video (unlimited)…'
            }
            value={prompt}
            onChange={(e) => setPrompt(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.shiftKey) {
                e.preventDefault();
                void handleSend();
              }
            }}
          />
          <button
            type="button"
            className="icon-btn primary"
            disabled={busy || attachmentBusy || (!prompt.trim() && !attachment)}
            onClick={() => void handleSend()}
            aria-label="Send message"
          >
            <Send size={17} />
          </button>
        </div>
      </footer>
    </div>
  );
};
