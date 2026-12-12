import React, { useEffect, useRef, useState } from 'react';
import { askAutoRotatingAi } from '../utils/zeroKeyAiClient';
import {
  ArrowLeft,
  Bot,
  CheckCircle2,
  Compass,
  Download,
  Globe,
  ListVideo,
  Lock,
  Monitor,
  Moon,
  Play,
  Plus,
  RefreshCw,
  Send,
  Shield,
  Shuffle,
  Sliders,
  Smartphone,
  Sparkles,
  Trash2,
  Unlock,
  X,
} from 'lucide-react';
import type {
  AiChatMessage,
  AiConfig,
  AppLanguage,
  AppUpdateState,
  DownloadQuality,
  DrawerTab,
  DubVoiceGender,
  EqPreset,
  FaceBlurMode,
  MediaItem,
  PlaylistModel,
  SafetySettings,
  ThemeMode,
} from '../types';
import {
  DEFAULT_APK_DOWNLOAD_URL,
  DEFAULT_EXE_DOWNLOAD_URL,
  formatLastCheckedTime,
} from '../utils/versionCheck';
import { resolveActiveLogoSrc, type FirebaseAdminConfig } from '../utils/firebaseAdmin';
import { CountryRegionSelector } from './CountryRegionSelector';
import {
  faceBlurFromGenderToggles,
  isMenBlurEnabled,
  isWomenBlurEnabled,
} from '../utils/faceBlurEngine';
import {
  ZONES,
  annotateWebItemAuthenticity,
  hashPin,
  matchesZoneCategory,
  resolveZoneById,
  validateSafetySearchQuery,
  validateStrictHttpsEndpoint,
} from '../utils/zones';
import {
  APP_LANGUAGES,
  getLanguageNameForPrompt,
  t,
} from '../utils/i18n';
import {
  buildAuthenticityContext,
  buildCreatorAdminContext,
  buildCreatorIdentityReply,
  classifyAiIntent,
  extractMediaSearchQueryFromPrompt,
  isCreatorIdentityQuery,
} from '../utils/aiIntent';
import { getDailyAiUsedCount, incrementDailyAiUsage } from '../utils/userAiMemory';
import { ToggleSwitch } from './ToggleSwitch';

interface SlideDrawerProps {
  open: boolean;
  activeZoneId: string;
  customTopicLock: string;
  safety: SafetySettings;
  language: AppLanguage;
  playlists: PlaylistModel[];
  aiConfig: AiConfig;
  adminConfig: FirebaseAdminConfig;
  apiBase: string;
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
  onUpdateAiConfig: (cfg: AiConfig) => void;
  onPlayMedia: (item: MediaItem) => void;
  onDownloadMedia: (item: MediaItem, format: 'mp4' | 'mp3') => void;
  onTogglePriorityChannel: (channel: string) => void;
  appUpdate: AppUpdateState;
  onCheckForUpdates: () => void;
  onDownloadUpdateUrl: (url: string) => void;
  onOpenUpdateDetails: () => void;
  onOpenHiddenController: () => void;
  onOpenFullScreenAi?: () => void;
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
  aiConfig,
  adminConfig,
  apiBase,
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
  onUpdateAiConfig,
  onPlayMedia,
  onDownloadMedia,
  onTogglePriorityChannel,
  appUpdate,
  onCheckForUpdates,
  onDownloadUpdateUrl,
  onOpenUpdateDetails,
  onOpenHiddenController,
  onOpenFullScreenAi,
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
  const [aiPrompt, setAiPrompt] = useState('');
  const [aiMessages, setAiMessages] = useState<AiChatMessage[]>([]);
  const [aiBusy, setAiBusy] = useState(false);
  const [aiErr, setAiErr] = useState('');
  const [aiKeyTestMsg, setAiKeyTestMsg] = useState('');
  const [aiStatusBadge, setAiStatusBadge] = useState('TRICK A4IF AI Assistant');
  const abortRef = useRef<AbortController | null>(null);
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
      (tab === 'PLAYLISTS' && !f.playlists) ||
      (tab === 'AI_BOT' && !f.aiAssistant)
    ) {
      setTab('SAFETY');
    }
  }, [tab, f.zones, f.playlists, f.aiAssistant]);

  useEffect(() => {
    return () => {
      abortRef.current?.abort();
    };
  }, []);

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

  const buildAssistantSystemPrompt = (intent: 'casual_chat' | 'youtube_verify' | 'media_search'): string => {
    const langName = getLanguageNameForPrompt(language);
    const activeCountry = safety.countryFilter || 'BD';
    const regionDirective =
      activeCountry === 'IN'
        ? 'Active Region Lock: INDIA (gl=IN). Prioritize Indian / Bollywood / Hindi / Indian YouTube channels and topics; avoid unrelated Bangladeshi content unless the user explicitly asks for Bangladesh.'
        : activeCountry === 'BD'
          ? 'Active Region Lock: BANGLADESH (gl=BD). Prioritize Bangladeshi / Bangla Natok / Dhaka / Bangladeshi YouTube channels and topics; avoid unrelated Indian content unless the user explicitly asks for India.'
          : 'Active Region Lock: GLOBAL (ALL countries).';
    const creatorContext = buildCreatorAdminContext(adminConfig);
    const baseLines = [
      `You are ${aiConfig.name || 'TRICK A4IF AI'}, the free intelligent conversational assistant invented and created by TRICK A4IF inside ${adminConfig.appDisplayName}.`,
      'OFFICIAL CREATOR RULE: Your creator, inventor, founder, and admin is TRICK A4IF. This entire platform and AI experience is TRICK A4IF\'s original invention. Whenever asked who created you or for admin info, always proudly credit TRICK A4IF and share the Official Admin Data below.',
      `Reply naturally in the user's language (current app language: ${langName}).`,
      regionDirective,
      'You have deep expertise on YouTube (channels, verification badges, official labels/studios, copyright/Content ID, Shorts, thumbnails, monetization, fake clickbait movie re-uploads), Google products & search, tech/coding, and general conversation.',
      intent === 'casual_chat'
        ? 'The user is greeting you or chatting/asking a general question. Reply warmly, naturally, and directly WITHOUT listing random videos or dumping links.'
        : intent === 'youtube_verify'
          ? 'The user wants to verify if a movie, song, or video is legitimately/officially uploaded on YouTube vs. fake/clickbait. Use the live YouTube search verification evidence provided to give an honest, clear authenticity verdict (distinguishing verified/official studio channels from unverified short clickbait clips).'
          : 'The user explicitly asked to find or recommend YouTube videos. Briefly introduce the verified/top matching videos provided below.',
      'Never fabricate fake URLs, fake view counts, or claim a movie is officially uploaded unless supported by verified/official channel evidence.',
      `\n[OFFICIAL CREATOR & ADMIN DATA]\n${creatorContext}`,
    ];
    if (adminConfig.customAiTrainingNotes?.trim()) {
      baseLines.push(`\n[TRICK A4IF ADMIN TRAINING KNOWLEDGE]\n${adminConfig.customAiTrainingNotes.trim()}`);
    }
    return baseLines.join('\n');
  };

  const callBackendAi = async (
    promptText: string,
    systemPrompt: string,
    signal: AbortSignal,
    optionalKey = '',
  ): Promise<string> => {
    const history = aiMessages.slice(-6).map((m) => ({
      role: (m.isUser ? 'user' : 'assistant') as 'user' | 'assistant',
      content: m.text,
    }));
    const res = await askAutoRotatingAi({
      apiBase,
      prompt: promptText,
      systemPrompt,
      customTrainingNotes: adminConfig.customAiTrainingNotes || '',
      language,
      countryFilter: safety.countryFilter || 'BD',
      preferredProvider: 'auto',
      optionalApiKey: optionalKey,
      task: 'chat',
      history,
      signal,
    });
    const lat = res.latencyMs > 0 ? ` • ${res.latencyMs}ms` : '';
    setAiStatusBadge(`${res.provider}${res.model ? ` (${res.model})` : ''}${lat}`);
    return res.reply;
  };

  const callUserGeminiApi = async (
    promptText: string,
    candidates: MediaItem[],
    intent: 'casual_chat' | 'youtube_verify' | 'media_search',
    signal: AbortSignal,
  ): Promise<string> => {
    const key = aiConfig.apiKey.trim();
    const rawModel = (aiConfig.model || 'gemini-2.5-flash').trim();
    const normalizedGeminiModel =
      /^gemini-(?:1\.5|2\.0|3\.[0-9])-flash-lite$/i.test(rawModel)
        ? 'gemini-2.5-flash-lite'
        : /^gemini-(?:1\.5|2\.0|3\.[0-9])-flash$/i.test(rawModel)
          ? 'gemini-2.5-flash'
          : /^gemini-(?:1\.5-pro|4-[a-z0-9-]+)$/i.test(rawModel)
            ? 'gemini-2.5-pro'
            : rawModel;
    const model = encodeURIComponent(normalizedGeminiModel);
    const systemPrompt = buildAssistantSystemPrompt(intent);
    const contextBlock =
      intent === 'youtube_verify'
        ? `\n\n${buildAuthenticityContext(candidates, promptText)}`
        : intent === 'media_search' && candidates.length > 0
          ? `\n\nTop matching YouTube videos:\n${candidates
              .slice(0, 6)
              .map(
                (c, i) =>
                  `${i + 1}. ${c.title} — ${c.channel}${c.isVerifiedChannel ? ' [Verified]' : c.isOfficialChannel ? ' [Official]' : ''} (${c.durationText || 'Video'})`,
              )
              .join('\n')}`
          : '';
    const userPayload = `${promptText}${contextBlock}`;
    const fullPrompt = `${systemPrompt}\n\nUser: ${userPayload}`;

    if (!key && aiConfig.provider !== 'CLAUDE' && aiConfig.provider !== 'CUSTOM') {
      return await callBackendAi(userPayload, systemPrompt, signal, '');
    }

    if (aiConfig.provider === 'GEMINI') {
      if (!key) {
        return await callBackendAi(userPayload, systemPrompt, signal, '');
      }
      const resp = await fetch(
        `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`,
        {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'x-goog-api-key': key,
          },
          body: JSON.stringify({
            contents: [{ parts: [{ text: fullPrompt }] }],
          }),
          signal,
        },
      );
      const json = await resp.json().catch(() => ({}));
      if (!resp.ok) {
        if (resp.status === 429 || resp.status >= 500) {
          return await callBackendAi(userPayload, systemPrompt, signal, '');
        }
        throw new Error(json?.error?.message || `Gemini API error (${resp.status})`);
      }
      setAiStatusBadge(`Gemini • ${normalizedGeminiModel}`);
      return (
        json?.candidates?.[0]?.content?.parts?.[0]?.text?.trim() ||
        'Gemini returned an empty reply.'
      );
    }

    if (aiConfig.provider === 'OPENAI' || aiConfig.provider === 'CUSTOM') {
      const endpoint =
        aiConfig.provider === 'OPENAI'
          ? 'https://api.openai.com/v1/chat/completions'
          : aiConfig.customEndpoint.trim();
      const resp = await fetch(endpoint, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${key}`,
        },
        body: JSON.stringify({
          model: aiConfig.model || 'gpt-4o-mini',
          messages: [
            { role: 'system', content: systemPrompt },
            { role: 'user', content: userPayload },
          ],
        }),
        signal,
      });
      const json = await resp.json().catch(() => ({}));
      if (!resp.ok) {
        throw new Error(json?.error?.message || `API error (${resp.status})`);
      }
      setAiStatusBadge(`${aiConfig.provider} • ${aiConfig.model || 'gpt-4o-mini'}`);
      return json?.choices?.[0]?.message?.content?.trim() || 'Provider returned an empty reply.';
    }

    const resp = await fetch('https://api.anthropic.com/v1/messages', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-api-key': key,
        'anthropic-version': '2023-06-01',
        'anthropic-dangerous-direct-browser-access': 'true',
      },
      body: JSON.stringify({
        model: aiConfig.model || 'claude-3-5-sonnet-latest',
        max_tokens: 550,
        system: systemPrompt,
        messages: [{ role: 'user', content: userPayload }],
      }),
      signal,
    });
    const json = await resp.json().catch(() => ({}));
    if (!resp.ok) {
      throw new Error(json?.error?.message || `Claude API error (${resp.status})`);
    }
    setAiStatusBadge(`Claude • ${aiConfig.model || 'claude-3-5-sonnet-latest'}`);
    return json?.content?.[0]?.text?.trim() || 'Claude returned an empty reply.';
  };

  const handleTestAiKey = async () => {
    setAiKeyTestMsg('');
    setAiErr('');
    setAiKeyTestMsg('Testing AI connection…');
    try {
      const ctrl = new AbortController();
      const reply = await callUserGeminiApi('Reply with OK in 2 words.', [], 'casual_chat', ctrl.signal);
      setAiKeyTestMsg(`Connected! (${reply.slice(0, 40)})`);
    } catch (err) {
      setAiKeyTestMsg(err instanceof Error ? err.message : 'AI connection failed.');
    }
  };

  const handleSendAi = async (overridePrompt?: string) => {
    const clean = (typeof overridePrompt === 'string' ? overridePrompt : aiPrompt).trim();
    if (!clean || aiBusy) return;
    setAiErr('');
    if (aiConfig.apiKey.trim() && aiConfig.provider === 'CUSTOM') {
      const check = validateStrictHttpsEndpoint(aiConfig.customEndpoint);
      if (!check.valid) {
        setAiErr(check.reason || 'Invalid custom endpoint.');
        return;
      }
    }
    const intent = classifyAiIntent(clean);
    const effectiveZoneId = (safety.lockedCategoryId || activeZoneId || 'explore').trim();
    const zone = resolveZoneById(effectiveZoneId);
    const isIslamic = safety.islamicMode || Boolean(zone.isIslamic);
    const isKidsSafe = safety.kidsZone || Boolean(zone.isKidsSafe);

    if (intent !== 'casual_chat') {
      const safetyQueryCheck = validateSafetySearchQuery(clean, safety, effectiveZoneId);
      if (!safetyQueryCheck.allowed) {
        setAiErr(safetyQueryCheck.reason || 'Search blocked by active Islamic/Kids/18+ safety policy.');
        return;
      }
    }

    const dailyLimit =
      typeof adminConfig.dailyAiChatLimit === 'number' && Number.isFinite(adminConfig.dailyAiChatLimit)
        ? Math.max(0, Math.floor(adminConfig.dailyAiChatLimit))
        : 5;
    if (dailyLimit > 0 && getDailyAiUsedCount() >= dailyLimit) {
      const isBn = language === 'bn' || /[\u0980-\u09FF]/.test(clean);
      const limitMsg = isBn
        ? `আজকের ফ্রি AI চ্যাট লিমিট (${dailyLimit}/${dailyLimit}) শেষ হয়ে গেছে। আগামীকাল আবার ফ্রি লিমিট রিসেট হবে (অ্যাডমিন TRICK A4IF চাইলে লিমিট বাড়াতে পারবেন)।`
        : `You've reached today's free AI chat limit (${dailyLimit}/${dailyLimit}). Your free quota resets tomorrow automatically (Admin TRICK A4IF can adjust this limit anytime).`;
      setAiPrompt('');
      setAiMessages((prev) => [
        ...prev,
        { id: `u_${Date.now()}`, isUser: true, text: clean, candidates: [] },
        { id: `a_${Date.now()}_lim`, isUser: false, text: limitMsg, candidates: [] },
      ]);
      return;
    }

    if (isCreatorIdentityQuery(clean)) {
      const creatorReply = buildCreatorIdentityReply(
        clean,
        language,
        buildCreatorAdminContext(adminConfig),
      );
      incrementDailyAiUsage();
      setAiPrompt('');
      setAiMessages((prev) => [
        ...prev,
        { id: `u_${Date.now()}`, isUser: true, text: clean, candidates: [] },
        { id: `a_${Date.now()}_creator`, isUser: false, text: creatorReply, candidates: [] },
      ]);
      return;
    }

    abortRef.current?.abort();
    const ctrl = new AbortController();
    abortRef.current = ctrl;
    setAiBusy(true);
    setAiPrompt('');
    setAiMessages((prev) => [...prev, { id: `u_${Date.now()}`, isUser: true, text: clean, candidates: [] }]);

    try {
      let candidates: MediaItem[] = [];
      if (intent === 'media_search' || intent === 'youtube_verify') {
        const extractedQuery = extractMediaSearchQueryFromPrompt(clean);
        const activeCountry = safety.countryFilter || 'BD';
        const scopedParams = new URLSearchParams({
          action: 'search',
          q: extractedQuery,
          zoneId: intent === 'youtube_verify' ? 'explore' : effectiveZoneId,
          isIslamic: isIslamic ? '1' : '0',
          isKidsSafe: isKidsSafe ? '1' : '0',
          safe18Plus: safety.safe18Plus ? '1' : '0',
          verifiedOnly: safety.verifiedOnly ? '1' : '0',
          countryFilter: activeCountry,
          gl: activeCountry === 'ALL' ? 'US' : activeCountry,
          hl: language,
          strictCategory: intent === 'youtube_verify' ? '0' : '1',
        });
        if (customTopicLock.trim() && intent !== 'youtube_verify') {
          scopedParams.set('topicLock', customTopicLock.trim());
        }
        const searchRes = await fetch(`${apiBase}/api/yt?${scopedParams.toString()}`, {
          signal: ctrl.signal,
        }).catch(() => null);
        const searchData = searchRes && searchRes.ok ? await searchRes.json().catch(() => ({})) : {};
        if (searchData?.blockedBySafety) {
          setAiErr(searchData.blockReason || 'Search blocked by active Islamic/Kids/18+ safety policy.');
          setAiMessages((prev) => [
            ...prev,
            {
              id: `a_${Date.now()}`,
              isUser: false,
              text: searchData.blockReason || 'Blocked by active safety filter.',
              candidates: [],
            },
          ]);
          return;
        }
        const rawItems = (Array.isArray(searchData.items) ? searchData.items : []) as MediaItem[];
        const effectiveAiSafety: SafetySettings = {
          ...safety,
          islamicMode: isIslamic,
          kidsZone: isKidsSafe,
        };
        candidates = rawItems
          .map((item) => annotateWebItemAuthenticity(item))
          .filter((item) =>
            intent === 'youtube_verify'
              ? true
              : matchesZoneCategory(item, effectiveZoneId, customTopicLock, effectiveAiSafety, extractedQuery),
          )
          .slice(0, 5);
      }

      const replyText = await callUserGeminiApi(clean, candidates, intent, ctrl.signal);
      incrementDailyAiUsage();
      setAiMessages((prev) => [
        ...prev,
        {
          id: `a_${Date.now()}`,
          isUser: false,
          text: replyText,
          candidates: intent === 'casual_chat' ? [] : candidates,
        },
      ]);
    } catch (err) {
      if ((err as Error).name !== 'AbortError') {
        setAiErr(err instanceof Error ? err.message : 'AI request failed. Verify your API key and connection.');
      }
    } finally {
      setAiBusy(false);
    }
  };

  const resolvedApkUrl = adminConfig.apkDownloadUrl || appUpdate.manifest?.apkUrl || DEFAULT_APK_DOWNLOAD_URL;
  const resolvedExeUrl = adminConfig.exeDownloadUrl || appUpdate.manifest?.exeUrl || DEFAULT_EXE_DOWNLOAD_URL;
  const activeLogoSrc = resolveActiveLogoSrc(adminConfig);

  return (
    <div className="drawer-backdrop" onClick={onClose}>
      <aside className="drawer-sheet" onClick={(e) => e.stopPropagation()}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8, minWidth: 0 }}>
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
              <div className="card-meta" style={{ color: 'var(--secondary)' }}>{adminConfig.promoTeamName} • Official Edition</div>
            </div>
          </div>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Close menu">
            <X size={16} />
          </button>
        </div>

        {f.apkDownloadInDrawer && (
          <div className="apk-drawer-card">
            <div style={{ minWidth: 0 }}>
              <div style={{ fontSize: 13, fontWeight: 700, display: 'flex', alignItems: 'center', gap: 6 }}>
                <Smartphone size={14} color="var(--primary)" /> Download Android APK
              </div>
              <div className="card-meta">
                {adminConfig.latestVersionLabel || `v${appUpdate.currentVersion}`} • Official Direct Installer
              </div>
            </div>
            <button
              className="mini-btn play"
              onClick={() => onDownloadUpdateUrl(resolvedApkUrl)}
            >
              <Download size={12} /> APK
            </button>
          </div>
        )}

        <div
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            padding: '8px 10px',
            borderRadius: 12,
            background: safety.islamicMode ? 'color-mix(in srgb, var(--secondary) 18%, var(--surface-2))' : 'var(--surface-2)',
            border: `1px solid ${safety.islamicMode ? 'var(--secondary)' : 'var(--border)'}`,
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <Shield size={16} color={safety.islamicMode ? 'var(--secondary)' : 'var(--muted)'} />
            <div>
              <div style={{ fontSize: 13, fontWeight: 600 }}>{t(language, 'islamicMode')}</div>
              <div className="card-meta">
                {safety.islamicMode ? 'Educational & Islamic whitelist ON' : 'Filter music & non-educational feeds'}
              </div>
            </div>
          </div>
          <ToggleSwitch
            checked={safety.islamicMode}
            disabled={safety.isLocked}
            ariaLabel={t(language, 'islamicMode')}
            onChange={(checked) => onUpdateSafety((s) => ({ ...s, islamicMode: checked }))}
          />
        </div>

        <div style={{ display: 'flex', gap: 4 }}>
          {f.zones && (
            <button className={`mini-btn ${tab === 'ZONES' ? 'play' : ''}`} style={{ flex: 1, justifyContent: 'center' }} onClick={() => setTab('ZONES')}>
              <Compass size={13} /> {t(language, 'zonesTab')}
            </button>
          )}
          {f.playlists && (
            <button className={`mini-btn ${tab === 'PLAYLISTS' ? 'play' : ''}`} style={{ flex: 1, justifyContent: 'center' }} onClick={() => setTab('PLAYLISTS')}>
              <ListVideo size={13} /> {t(language, 'playlistsTab')}
            </button>
          )}
          <button className={`mini-btn ${tab === 'SAFETY' ? 'play' : ''}`} style={{ flex: 1, justifyContent: 'center' }} onClick={() => setTab('SAFETY')}>
            <Sliders size={13} /> {t(language, 'safetyTab')}
          </button>
          {f.aiAssistant && (
            <button className={`mini-btn ${tab === 'AI_BOT' ? 'play' : ''}`} style={{ flex: 1, justifyContent: 'center' }} onClick={() => setTab('AI_BOT')}>
              <Bot size={13} /> {t(language, 'aiBotTab')}
            </button>
          )}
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
              placeholder="Custom Artist / Topic Lock (e.g. B Praak, Waz, Dua Mahfil)"
              value={customTopicLock}
              onChange={(e) => onChangeTopicLock(e.target.value)}
            />
            <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
              {ZONES.map((z) => {
                const isCatLocked = safety.lockedCategoryId === z.id;
                return (
                  <div key={z.id} style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                    <button
                      className={`chip ${activeZoneId === z.id || isCatLocked ? 'selected' : ''}`}
                      style={{ flex: 1, textAlign: 'left', borderRadius: 10, padding: '9px 12px' }}
                      onClick={() => {
                        onSelectZone(z.id);
                        onClose();
                      }}
                    >
                      {z.label}
                    </button>
                    {z.id !== 'explore' && (
                      <button
                        className={`icon-btn ${isCatLocked ? 'active' : ''}`}
                        disabled={safety.isLocked}
                        title={isCatLocked ? `Unlock ${z.label}` : `Lock strictly to ${z.label}`}
                        aria-label={isCatLocked ? `Unlock ${z.label}` : `Lock strictly to ${z.label}`}
                        style={{
                          width: 34,
                          height: 34,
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
              </>
            )}
          </div>
        )}

        {tab === 'SAFETY' && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 10, fontSize: 13 }}>
            <div
              style={{
                display: 'flex',
                flexDirection: 'column',
                gap: 8,
                padding: 10,
                borderRadius: 12,
                background: 'var(--surface-2)',
                border: '1px solid var(--border)',
              }}
            >
              <div className="card-meta" style={{ fontWeight: 700, color: 'var(--secondary)', display: 'flex', alignItems: 'center', gap: 5 }}>
                <Globe size={13} /> {t(language, 'languageLabel')} &amp; {t(language, 'regionLabel')}
              </div>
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
              <CountryRegionSelector
                value={safety.countryFilter || 'BD'}
                language={language}
                variant="settings"
                onChange={(country) => onUpdateSafety((s) => ({ ...s, countryFilter: country }))}
              />
              <div className="card-meta" style={{ marginTop: 2 }}>{t(language, 'dubVoiceLabel')}</div>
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

            <ToggleSwitch
              label={t(language, 'verifiedOnly')}
              description={t(language, 'verifiedOnlyHint')}
              checked={safety.verifiedOnly}
              onChange={(checked) => onUpdateSafety((s) => ({ ...s, verifiedOnly: checked }))}
            />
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
              label={t(language, 'blockShorts')}
              checked={safety.blockShorts}
              onChange={(checked) => onUpdateSafety((s) => ({ ...s, blockShorts: checked }))}
            />
            <ToggleSwitch
              label={t(language, 'bilingualCaptions')}
              checked={safety.bilingualCaptions}
              onChange={(checked) => onUpdateSafety((s) => ({ ...s, bilingualCaptions: checked }))}
            />
            <ToggleSwitch
              label={t(language, 'hdClarity')}
              checked={safety.hdClarity}
              onChange={(checked) => onUpdateSafety((s) => ({ ...s, hdClarity: checked }))}
            />
            <ToggleSwitch
              label={t(language, 'sleepGuard')}
              checked={safety.sleepGuard}
              onChange={(checked) => onUpdateSafety((s) => ({ ...s, sleepGuard: checked }))}
            />

            {onSetSleepTimerMinutes && (
              <div className="sleep-timer-panel" data-testid="drawer-sleep-timer-panel">
                <div className="sleep-timer-panel-head">
                  <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                    <Moon size={14} style={{ color: 'var(--secondary)' }} />
                    <strong style={{ fontSize: 12.5 }}>{t(language, 'sleepTimerTitle')}</strong>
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

            <div
              style={{
                display: 'flex',
                flexDirection: 'column',
                gap: 8,
                padding: 10,
                borderRadius: 12,
                background: 'var(--surface-2)',
                border: '1px solid var(--border)',
              }}
            >
              <div className="card-meta" style={{ fontWeight: 700, color: 'var(--secondary)' }}>
                Auto-Detect Face Blur &amp; Privacy Shield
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
            </div>

            <div>
              <div className="card-meta" style={{ marginBottom: 4 }}>Priority Feed Channels</div>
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
            </div>

            <div>
              <div className="card-meta" style={{ marginBottom: 4 }}>Parental 4-Digit PIN</div>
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
              {pinMsg && <div className="card-meta" style={{ marginTop: 4 }}>{pinMsg}</div>}
            </div>

            <div>
              <div className="card-meta" style={{ marginBottom: 4 }}>Theme</div>
              <div className="chip-row">
                {(['OLED', 'AMOLED', 'Cinema'] as ThemeMode[]).map((t) => (
                  <button
                    key={t}
                    className={`chip ${safety.themeMode === t ? 'selected' : ''}`}
                    onClick={() => onUpdateSafety((s) => ({ ...s, themeMode: t }))}
                  >
                    {t}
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
                  Offline + Save File
                </button>
              </div>
            </div>

            {f.updateChecker && (
              <div
                style={{
                  marginTop: 6,
                  padding: 12,
                  borderRadius: 12,
                  background: 'var(--surface-2)',
                  border: `1px solid ${appUpdate.isUpdateAvailable ? 'var(--primary)' : 'var(--border)'}`,
                  display: 'flex',
                  flexDirection: 'column',
                  gap: 8,
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <strong style={{ fontSize: 13 }}>App Updates &amp; Installers</strong>
                  <span className="card-meta">v{appUpdate.currentVersion}</span>
                </div>
                <div
                  className="card-meta"
                  style={appUpdate.isUpdateAvailable ? { color: 'var(--primary)', fontWeight: 600 } : undefined}
                >
                  {appUpdate.isChecking
                    ? 'Checking GitHub version manifest…'
                    : appUpdate.errorMessage
                      ? appUpdate.errorMessage
                      : appUpdate.isUpdateAvailable && appUpdate.manifest
                        ? `Update v${appUpdate.manifest.version} is available on GitHub!`
                        : appUpdate.manifest
                          ? `Up to date (Latest: v${appUpdate.manifest.version})`
                          : 'Check GitHub manifest for latest APK & EXE releases.'}
                </div>
                <div className="card-meta" style={{ fontSize: 11 }}>
                  Auto-checks on startup &amp; every 6h • Last checked: {formatLastCheckedTime(appUpdate.lastCheckedAtMs)}
                </div>
                <div style={{ display: 'flex', gap: 6 }}>
                  <button
                    className="mini-btn"
                    style={{ flex: 1, justifyContent: 'center' }}
                    disabled={appUpdate.isChecking}
                    onClick={onCheckForUpdates}
                  >
                    <RefreshCw size={12} /> {appUpdate.isChecking ? 'Checking…' : 'Check Updates'}
                  </button>
                  {appUpdate.manifest && (
                    <button
                      className="mini-btn"
                      onClick={() => {
                        onClose();
                        onOpenUpdateDetails();
                      }}
                    >
                      Notes
                    </button>
                  )}
                </div>
                <div style={{ display: 'flex', gap: 6 }}>
                  <button
                    className="mini-btn play"
                    style={{ flex: 1, justifyContent: 'center' }}
                    onClick={() => onDownloadUpdateUrl(resolvedApkUrl)}
                  >
                    <Smartphone size={12} /> Android APK
                  </button>
                  <button
                    className="mini-btn"
                    style={{ flex: 1, justifyContent: 'center' }}
                    onClick={() => onDownloadUpdateUrl(resolvedExeUrl)}
                  >
                    <Monitor size={12} /> Windows EXE
                  </button>
                </div>
              </div>
            )}
          </div>
        )}

        {tab === 'AI_BOT' && f.aiAssistant && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 6 }}>
              <div
                className="card-meta"
                style={{
                  flex: 1,
                  color: '#4ADE80',
                  padding: '6px 9px',
                  borderRadius: 10,
                  background: 'rgba(34,197,94,0.1)',
                  border: '1px solid rgba(34,197,94,0.28)',
                }}
              >
                {aiStatusBadge} •{' '}
                {(safety.countryFilter || 'BD') === 'IN'
                  ? '🇮🇳 India Lock'
                  : (safety.countryFilter || 'BD') === 'BD'
                    ? '🇧🇩 Bangladesh Lock'
                    : '🌍 Global'}
              </div>
              {aiMessages.length > 0 && (
                <button
                  type="button"
                  className="mini-btn"
                  title="Clear AI chat history"
                  onClick={() => {
                    abortRef.current?.abort();
                    setAiMessages([]);
                    setAiErr('');
                  }}
                >
                  <Trash2 size={12} /> Clear
                </button>
              )}
            </div>
            {onOpenFullScreenAi && (
              <button
                type="button"
                className="icon-btn primary"
                style={{ width: '100%', justifyContent: 'center', fontSize: 12.5 }}
                onClick={() => {
                  onClose();
                  onOpenFullScreenAi();
                }}
              >
                <Sparkles size={15} /> Open Full-Screen AI Studio (Photo • Video • Memory)
              </button>
            )}
            <details
              style={{
                borderRadius: 10,
                padding: '6px 8px',
                background: 'rgba(255,255,255,0.03)',
                border: '1px solid rgba(255,255,255,0.08)',
              }}
            >
              <summary style={{ cursor: 'pointer', fontSize: 11, color: 'var(--secondary)' }}>
                AI Settings &amp; API Key
              </summary>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 6, marginTop: 8 }}>
                <input
                  className="field"
                  placeholder="AI Bot Name"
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
                  <option value="GEMINI">Google Gemini</option>
                  <option value="CLAUDE">Anthropic Claude</option>
                  <option value="OPENAI">OpenAI</option>
                  <option value="CUSTOM">Custom API (HTTPS)</option>
                </select>
                {aiConfig.provider === 'GEMINI' ? (
                  <select
                    className="field"
                    value={
                      ['gemini-2.5-flash', 'gemini-2.5-flash-lite', 'gemini-2.5-pro'].includes(aiConfig.model)
                        ? aiConfig.model
                        : 'gemini-2.5-flash'
                    }
                    onChange={(e) => onUpdateAiConfig({ ...aiConfig, model: e.target.value })}
                  >
                    <option value="gemini-2.5-flash">gemini-2.5-flash</option>
                    <option value="gemini-2.5-flash-lite">gemini-2.5-flash-lite</option>
                    <option value="gemini-2.5-pro">gemini-2.5-pro</option>
                  </select>
                ) : (
                  <input
                    className="field"
                    placeholder="Model ID"
                    value={aiConfig.model}
                    onChange={(e) => onUpdateAiConfig({ ...aiConfig, model: e.target.value })}
                  />
                )}
                {aiConfig.provider === 'CUSTOM' && (
                  <input
                    className="field"
                    placeholder="https://your-custom-api.example.com/v1/chat/completions"
                    value={aiConfig.customEndpoint}
                    onChange={(e) => onUpdateAiConfig({ ...aiConfig, customEndpoint: e.target.value })}
                  />
                )}
                <div style={{ display: 'flex', gap: 6 }}>
                  <input
                    className="field"
                    type="password"
                    placeholder="API Key (optional)"
                    value={aiConfig.apiKey}
                    onChange={(e) => onUpdateAiConfig({ ...aiConfig, apiKey: e.target.value })}
                  />
                  <button className="mini-btn" onClick={handleTestAiKey}>
                    Test
                  </button>
                </div>
                {aiKeyTestMsg && <div className="card-meta" style={{ color: 'var(--secondary)' }}>{aiKeyTestMsg}</div>}
              </div>
            </details>
            <div style={{ display: 'flex', gap: 6 }}>
              <input
                className="field"
                placeholder={t(language, 'aiAskPlaceholder')}
                value={aiPrompt}
                onChange={(e) => setAiPrompt(e.target.value)}
                onKeyDown={(e) => e.key === 'Enter' && void handleSendAi()}
              />
              <button
                className="icon-btn primary"
                onClick={() => void handleSendAi()}
                disabled={aiBusy}
                aria-label={t(language, 'aiSend')}
              >
                <Send size={14} />
              </button>
            </div>
            {aiBusy && (
              <button className="mini-btn" onClick={() => abortRef.current?.abort()}>
                {t(language, 'aiThinking')} • Cancel
              </button>
            )}
            {aiErr && <div style={{ color: '#fb7185', fontSize: 12 }}>{aiErr}</div>}

            <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
              {aiMessages.length === 0 && (
                <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                  <div
                    style={{
                      padding: 10,
                      borderRadius: 10,
                      background: 'var(--surface-2)',
                      fontSize: 12,
                      lineHeight: 1.5,
                      color: 'var(--muted)',
                    }}
                  >
                    {t(language, 'aiGreeting')}
                  </div>
                  <div className="ai-quick-chips">
                    {(
                      (safety.countryFilter || 'BD') === 'IN'
                        ? [
                            'Find latest Bollywood official songs',
                            'Is Pushpa 2 full movie officially on YouTube?',
                            'How does YouTube channel verification work?',
                            'Find India trending tech videos',
                          ]
                        : (safety.countryFilter || 'BD') === 'BD'
                          ? [
                              'Find latest Bangla Natok official',
                              'Is Toofan full movie officially on YouTube?',
                              'How to spot fake movie uploads on YouTube?',
                              'Find Coke Studio Bangla official songs',
                            ]
                          : [
                              'Find global trending tech videos',
                              'How to spot fake movie uploads on YouTube?',
                              'Explain YouTube Content ID & copyright',
                              'Find 4K nature documentaries',
                            ]
                    ).map((promptSample) => (
                      <button
                        key={promptSample}
                        type="button"
                        className="ai-quick-chip"
                        disabled={aiBusy}
                        onClick={() => void handleSendAi(promptSample)}
                      >
                        {promptSample}
                      </button>
                    ))}
                  </div>
                </div>
              )}
              {aiMessages.map((msg) => (
                <div
                  key={msg.id}
                  style={{
                    padding: 10,
                    borderRadius: 10,
                    background: msg.isUser ? 'color-mix(in srgb, var(--primary) 18%, var(--surface-2))' : 'var(--surface-2)',
                    fontSize: 12,
                    lineHeight: 1.5,
                    whiteSpace: 'pre-wrap',
                  }}
                >
                  <div>{msg.text}</div>
                  {msg.candidates.length > 0 && (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 6, marginTop: 8 }}>
                      {msg.candidates.map((c) => (
                        <div key={c.id} style={{ padding: 6, borderRadius: 8, background: 'var(--surface)' }}>
                          <div style={{ fontWeight: 600 }}>
                            {c.title}
                            {c.isVerifiedChannel && (
                              <span className="verified-badge">
                                <CheckCircle2 size={10} /> {t(language, 'verifiedBadge')}
                              </span>
                            )}
                            {!c.isVerifiedChannel && c.isOfficialChannel && (
                              <span className="official-badge">{t(language, 'officialBadge')}</span>
                            )}
                            {c.possibleFakeMismatch && (
                              <span className="caution-fake-badge">{t(language, 'cautionFakeBadge')}</span>
                            )}
                          </div>
                          <div className="card-meta">{c.channel}{c.durationText ? ` • ${c.durationText}` : ''}</div>
                          <div style={{ display: 'flex', gap: 5, marginTop: 4 }}>
                            <button
                              className="mini-btn play"
                              onClick={() => {
                                onPlayMedia(c);
                                onClose();
                              }}
                            >
                              <Play size={11} /> Play
                            </button>
                            <button className="mini-btn" onClick={() => onDownloadMedia(c, 'mp4')}>
                              <Download size={11} /> MP4
                            </button>
                            <button className="mini-btn" onClick={() => onDownloadMedia(c, 'mp3')}>
                              <Download size={11} /> MP3
                            </button>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              ))}
            </div>
          </div>
        )}
        <div className="hidden-controller-trigger">
          <span onClick={handleHiddenBuildTap} role="presentation">
            v{appUpdate.currentVersion} • A4IF
          </span>
        </div>
      </aside>
    </div>
  );
};
