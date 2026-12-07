import React, { useCallback, useEffect, useState } from 'react';
import {
  Activity,
  Bot,
  CheckCircle2,
  KeyRound,
  Send,
  ShieldAlert,
  Sparkles,
  Wand2,
  Filter,
} from 'lucide-react';
import type {
  AdminLoginAttemptRecord,
  BannedClientRecord,
  FirebaseAdminConfig,
} from '../utils/firebaseAdmin';
import { askZeroKeyAutoRotatingAi } from '../utils/zeroKeyAiClient';

interface AiProviderStatus {
  id: string;
  name: string;
  requiresKey: boolean;
  configured: boolean;
  keyCount?: number;
  model: string;
  tier: string;
  coolingDown?: boolean;
  cooldownRemainingSec?: number;
  avgLatencyMs?: number;
  okCount?: number;
  failCount?: number;
}

interface AiKernelTelemetry {
  rotationCursor: number;
  activeProviders: number;
  healthyProviders: number;
  totalProviders: number;
  zeroKeyRoutes: number;
  zeroKeyEcosystems?: number;
  discoveredModelsCount?: number;
}

interface AdminAiMessage {
  id: string;
  role: 'user' | 'assistant';
  content: string;
  provider?: string;
  model?: string;
  latencyMs?: number;
  rotationIndex?: number;
  attemptsTried?: number;
  task?: string;
}

export interface AdminAiSupportPanelProps {
  apiBase: string;
  draft: FirebaseAdminConfig;
  loginAttempts: AdminLoginAttemptRecord[];
  bannedClients: BannedClientRecord[];
  onApplyDraftPatch: (patch: Partial<FirebaseAdminConfig>, statusNote: string) => void;
}

export const AdminAiSupportPanel: React.FC<AdminAiSupportPanelProps> = ({
  apiBase,
  draft,
  loginAttempts,
  bannedClients,
  onApplyDraftPatch,
}) => {
  const [providers, setProviders] = useState<AiProviderStatus[]>([]);
  const [kernelInfo, setKernelInfo] = useState<AiKernelTelemetry | null>(null);
  const [selectedProvider, setSelectedProvider] = useState<string>('auto');
  const [sessionApiKey, setSessionApiKey] = useState<string>('');
  const [input, setInput] = useState<string>('');
  const [writerTopic, setWriterTopic] = useState<string>('');
  const [writerLang, setWriterLang] = useState<'en' | 'bn'>('bn');
  const [ruleGoal, setRuleGoal] = useState<string>('');
  const [busy, setBusy] = useState<boolean>(false);
  const [error, setError] = useState<string>('');
  const [appliedNote, setAppliedNote] = useState<string>('');
  const [trainingDraft, setTrainingDraft] = useState<string>(draft.customAiTrainingNotes || '');
  const [messages, setMessages] = useState<AdminAiMessage[]>([
    {
      id: 'ai_welcome',
      role: 'assistant',
      provider: 'Auto-Rotating AI Kernel',
      content:
        'Free Auto-Rotating AI Pool is online — automatically rotates Google Firebase AI (Gemini 2.5 Flash / 2.5 Lite), Google Gemini Public Gateway, OVHcloud Anonymous Open-Source (Llama / Mistral / Qwen / DeepSeek), HuggingFace Public Spaces & OpenAI-Source routes, while still supporting optional manual API keys.',
    },
  ]);

  useEffect(() => {
    setTrainingDraft(draft.customAiTrainingNotes || '');
  }, [draft.customAiTrainingNotes]);

  const base = apiBase.replace(/\/+$/, '');

  const loadAiStatus = useCallback(async () => {
    try {
      const res = await fetch(`${base}/api/yt?action=ai_status`, {
        headers: { Accept: 'application/json' },
      });
      if (!res.ok) return;
      const data = (await res.json()) as {
        providers?: AiProviderStatus[];
        kernel?: AiKernelTelemetry;
      };
      if (Array.isArray(data.providers)) {
        setProviders(data.providers);
      }
      if (data.kernel) {
        setKernelInfo(data.kernel);
      }
    } catch {
      // ignore offline
    }
  }, [base]);

  useEffect(() => {
    void loadAiStatus();
  }, [loadAiStatus]);

  const sendToFreeAi = async (params: {
    userLabel: string;
    prompt: string;
    systemPrompt: string;
    task: 'chat' | 'diagnostics' | 'writer' | 'rules';
  }): Promise<string | null> => {
    setBusy(true);
    setError('');
    setAppliedNote('');
    const userMsg: AdminAiMessage = {
      id: `u_${Date.now()}`,
      role: 'user',
      content: params.userLabel,
      task: params.task,
    };
    setMessages((prev) => [...prev.slice(-14), userMsg]);

    try {
      const history = messages
        .filter((m) => m.id !== 'ai_welcome')
        .slice(-6)
        .map((m) => ({ role: m.role, content: m.content }));

      const data = await askZeroKeyAutoRotatingAi({
        apiBase: base,
        prompt: params.prompt,
        systemPrompt: params.systemPrompt,
        customTrainingNotes: trainingDraft.trim() || draft.customAiTrainingNotes || '',
        preferredProvider: selectedProvider,
        optionalApiKey: sessionApiKey.trim() || '',
        task: params.task,
        history,
      });
      setMessages((prev) => [
        ...prev,
        {
          id: `a_${Date.now()}`,
          role: 'assistant',
          content: data.reply,
          provider: data.provider || 'free-ai',
          model: data.model || '',
          latencyMs: data.latencyMs,
          rotationIndex: data.rotationIndex,
          attemptsTried: data.attemptsTried,
          task: params.task,
        },
      ]);
      return data.reply;
    } catch (err) {
      setError(err instanceof Error ? err.message : 'AI request failed');
      return null;
    } finally {
      setBusy(false);
      void loadAiStatus();
    }
  };

  const handleRunDiagnostics = async () => {
    let healthSummary = 'Health endpoint unavailable';
    try {
      const hRes = await fetch(`${base}/api/yt?action=health`, {
        headers: { Accept: 'application/json' },
      });
      if (hRes.ok) {
        const h = await hRes.json();
        const totals = h.totals ?? h.health?.totals ?? null;
        const endpoints = h.endpoints ?? h.health?.endpoints ?? h.health?.sources ?? [];
        healthSummary = JSON.stringify(
          {
            totals,
            coolingDown: endpoints.filter((e: { coolingDown?: boolean }) => e.coolingDown).slice(0, 8),
            topHealthy: endpoints.filter((e: { coolingDown?: boolean }) => !e.coolingDown).slice(0, 8),
          },
          null,
          0,
        );
      }
    } catch {
      // ignore
    }
    const deniedCount = loginAttempts.filter((a) => a.status !== 'SUCCESS').length;
    const activeBans = bannedClients.filter((b) => b.active).length;

    await sendToFreeAi({
      userLabel: 'Run AI Stream Health & Security Diagnostics',
      task: 'diagnostics',
      systemPrompt:
        'You are a senior streaming infrastructure and security SRE for TRICK A4IF TUBE. Analyze the live telemetry and provide 4 concise bullet points: stream health, mirror cooldowns, security posture, and recommended admin actions.',
      prompt: `Analyze live telemetry:\nMirror Health: ${healthSummary}\nRecent Login Attempts: ${loginAttempts.length} total, ${deniedCount} denied\nActive IP/Device Bans: ${activeBans}\nMaintenance Mode: ${draft.maintenanceMode}\nPlatform Controls: ${JSON.stringify(draft.platformControls)}`,
    });
  };

  const handleGenerateAnnouncement = async (applyTo: 'announcement' | 'welcome') => {
    const topic =
      writerTopic.trim() ||
      (applyTo === 'welcome'
        ? `${draft.appDisplayName} ad-shielded HD video, MP3 background audio & live YouTube feed`
        : `New ${draft.latestVersionLabel} update with faster MP3 playback and infinite fresh YouTube feed`);
    const langLabel = writerLang === 'bn' ? 'Bangla' : 'English';
    const reply = await sendToFreeAi({
      userLabel: `AI Write ${applyTo === 'welcome' ? 'Welcome Banner' : 'Push Announcement'} (${langLabel}): ${topic}`,
      task: 'writer',
      systemPrompt:
        applyTo === 'welcome'
          ? `Write ONE punchy welcome banner message (max 220 characters) in ${langLabel} for ${draft.appDisplayName} by ${draft.promoTeamName}. Output ONLY the message text with no quotes or markdown.`
          : `Write a crisp app announcement in ${langLabel}. Format strictly as two lines:\nTITLE: <max 65 chars>\nBODY: <max 260 chars>\nNo markdown or extra commentary.`,
      prompt: `Topic: ${topic}`,
    });
    if (!reply) return;

    if (applyTo === 'welcome') {
      const cleaned = reply.replace(/^["']|["']$/g, '').trim().slice(0, 400);
      if (cleaned) {
        onApplyDraftPatch(
          { welcomeMessage: cleaned, showWelcomeBanner: true },
          'AI Welcome Banner applied to draft! Click Publish Live to deploy.',
        );
        setAppliedNote('Applied AI text to Welcome Banner draft.');
      }
    } else {
      const titleMatch = reply.match(/TITLE:\s*(.+)/i);
      const bodyMatch = reply.match(/BODY:\s*([\s\S]+)/i);
      const title = (titleMatch?.[1] || `${draft.appDisplayName} Update`).trim().slice(0, 120);
      const body = (bodyMatch?.[1] || reply).trim().slice(0, 500);
      onApplyDraftPatch(
        {
          showCustomAnnouncement: true,
          customAnnouncementTitle: title,
          customAnnouncementBody: body,
        },
        'AI Announcement applied to Push & Links draft! Click Publish Live to deploy.',
      );
      setAppliedNote('Applied AI Title + Body to Push Announcement draft.');
    }
  };

  const handleRuleHelper = async () => {
    const goal =
      ruleGoal.trim() ||
      'Keep YouTube feed fresh with latest Bangla/Hindi movies, natok, Islamic waz, and kids-safe filtering without spam or clickbait';
    await sendToFreeAi({
      userLabel: `AI YouTube Feed & Safety Rule Helper: ${goal}`,
      task: 'rules',
      systemPrompt:
        'You are a YouTube content moderation and curation architect for TRICK A4IF TUBE. Give concrete recommended zone query templates, blocked keyword lists, Safe 18+ / Islamic / Kids rules, and freshness settings in concise bullets.',
      prompt: `Current defaultZoneId=${draft.defaultZoneId}, defaultPlaybackMode=${draft.defaultPlaybackMode}. Goal: ${goal}`,
    });
  };

  const handleChatSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const q = input.trim();
    if (!q || busy) return;
    setInput('');
    await sendToFreeAi({
      userLabel: q,
      task: 'chat',
      systemPrompt: `You are the built-in Admin AI Support Assistant for ${draft.appDisplayName} (${draft.promoTeamName}). Help the admin manage Web, Android APK, Windows EXE, YouTube live feeds, mirrors, backups, and security policies concisely in English or Bangla.`,
      prompt: q,
    });
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
      {/* Provider bar */}
      <div
        style={{
          padding: 12,
          borderRadius: 14,
          background: 'rgba(168,85,247,0.08)',
          border: '1px solid rgba(168,85,247,0.28)',
          display: 'flex',
          flexDirection: 'column',
          gap: 10,
        }}
      >
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            flexWrap: 'wrap',
            gap: 8,
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <Sparkles size={16} color="#C084FC" />
            <strong style={{ fontSize: 13 }}>
              TRICK A4IF Managed AI Engine (Gemini 2.5 + Multi-Provider Failover)
            </strong>
          </div>
          <span
            style={{
              fontSize: 11,
              padding: '3px 9px',
              borderRadius: 999,
              background: 'rgba(34,197,94,0.16)',
              color: '#4ADE80',
              fontWeight: 600,
            }}
          >
            {kernelInfo
              ? `Cycle #${kernelInfo.rotationCursor} • ${kernelInfo.zeroKeyRoutes} Managed Routes • ${kernelInfo.zeroKeyEcosystems ?? 4} Pools`
              : 'Managed AI Routing Online'}
          </span>
        </div>

        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
          <span
            style={{
              fontSize: 10,
              padding: '3px 8px',
              borderRadius: 999,
              background: 'rgba(34,197,94,0.16)',
              border: '1px solid rgba(34,197,94,0.38)',
              color: '#86EFAC',
            }}
          >
            Google Firebase AI (gemini-2.5-flash / gemini-2.5-flash-lite)
          </span>
          {providers.filter((p) => !p.requiresKey || p.configured).map((p) => {
            const isCooling = Boolean(p.coolingDown);
            const stateLabel = isCooling
              ? `Cooldown ${p.cooldownRemainingSec ?? 0}s`
              : p.avgLatencyMs
                ? `Active • ${p.avgLatencyMs}ms`
                : !p.requiresKey
                  ? 'Active'
                  : p.keyCount && p.keyCount > 1
                    ? `Active (${p.keyCount} keys)`
                    : 'Active';
            return (
              <span
                key={p.id}
                style={{
                  fontSize: 10,
                  padding: '3px 8px',
                  borderRadius: 999,
                  background: isCooling
                    ? 'rgba(245,158,11,0.16)'
                    : 'rgba(34,211,238,0.14)',
                  border: isCooling
                    ? '1px solid rgba(245,158,11,0.4)'
                    : '1px solid rgba(34,211,238,0.35)',
                  color: isCooling ? '#FBBF24' : '#67E8F9',
                }}
              >
                {p.name} • {stateLabel}
              </span>
            );
          })}
        </div>

        <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          <select
            className="input-dark"
            value={selectedProvider}
            onChange={(e) => setSelectedProvider(e.target.value)}
            style={{ fontSize: 12 }}
          >
            <option value="auto">Automatic AI Routing (Gemini 2.5 + Backend Failover)</option>
            <option value="firebase_google">Google Firebase AI (gemini-2.5-flash / gemini-2.5-flash-lite)</option>
            <option value="google_zero_key">Google Gemini Backend Pool</option>
            <option value="ovh_opensource">Open-Source LLM Pool (Llama / Mistral / Qwen / DeepSeek)</option>
            <option value="hf_spaces_zero_key">HuggingFace Public Spaces (Qwen / Gemma)</option>
            <option value="pollinations">Multi-Model Backend Pool</option>
          </select>

          <details style={{ fontSize: 11, color: '#94A3B8' }}>
            <summary style={{ cursor: 'pointer', userSelect: 'none' }}>
              Optional: Custom API Key Override (Advanced)
            </summary>
            <div style={{ position: 'relative', display: 'flex', alignItems: 'center', marginTop: 6 }}>
              <KeyRound
                size={13}
                color="#94A3B8"
                style={{ position: 'absolute', left: 10, pointerEvents: 'none' }}
              />
              <input
                type="password"
                value={sessionApiKey}
                onChange={(e) => setSessionApiKey(e.target.value)}
                placeholder="Optional personal API key (leave empty to use built-in AI)"
                className="input-dark"
                style={{ fontSize: 12, paddingLeft: 30, width: '100%' }}
              />
            </div>
          </details>
        </div>
      </div>

      {/* Train TRICK A4IF AI (Synced to Firestore & injected into Web, API, and Android AI) */}
      {/* Daily Free AI Chat Limit per User (100% Free — Admin can raise/lower/set Unlimited) */}
      <div
        data-testid="admin-daily-ai-limit-card"
        style={{
          padding: 12,
          borderRadius: 14,
          background: 'rgba(168,85,247,0.08)',
          border: '1px solid rgba(168,85,247,0.32)',
          display: 'flex',
          flexDirection: 'column',
          gap: 8,
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8 }}>
          <strong style={{ fontSize: 13, color: '#D8B4FE', display: 'flex', alignItems: 'center', gap: 6 }}>
            <Sparkles size={15} /> Daily Free AI Chat Limit (Per User)
          </strong>
          <span
            className="card-meta"
            style={{
              padding: '2px 9px',
              borderRadius: 999,
              background: 'rgba(168,85,247,0.22)',
              color: '#F3E8FF',
              fontWeight: 700,
            }}
          >
            {(draft.dailyAiChatLimit ?? 5) <= 0 ? 'Unlimited' : `${draft.dailyAiChatLimit ?? 5} / day`}
          </span>
        </div>
        <div style={{ fontSize: 11, color: '#94A3B8' }}>
          100% free zero-key AI APIs only (no paid API required). Default is 5 free chats/day; adjust anytime or pick Unlimited (0).
        </div>
        <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
          {[
            { value: 5, label: '5 / day' },
            { value: 10, label: '10 / day' },
            { value: 25, label: '25 / day' },
            { value: 50, label: '50 / day' },
            { value: 0, label: 'Unlimited' },
          ].map((preset) => {
            const active = (draft.dailyAiChatLimit ?? 5) === preset.value;
            return (
              <button
                key={preset.value}
                type="button"
                className={active ? 'btn-primary' : 'btn-secondary'}
                onClick={() => {
                  onApplyDraftPatch(
                    { dailyAiChatLimit: preset.value },
                    `Free AI daily limit set to ${preset.label} in draft! Click Publish Live to deploy.`,
                  );
                  setAppliedNote(`Daily free AI limit (${preset.label}) applied to draft. Click Publish Live to deploy.`);
                }}
                style={{ fontSize: 11, padding: '6px 11px' }}
              >
                {preset.label}
              </button>
            );
          })}
        </div>
      </div>

      {/* Train TRICK A4IF AI — Persisted in Firebase Admin Config */}
      <div
        style={{
          padding: 12,
          borderRadius: 14,
          background: 'rgba(34,211,238,0.07)',
          border: '1px solid rgba(34,211,238,0.3)',
          display: 'flex',
          flexDirection: 'column',
          gap: 8,
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8 }}>
          <strong style={{ fontSize: 13, color: '#67E8F9', display: 'flex', alignItems: 'center', gap: 6 }}>
            <Bot size={15} /> Train TRICK A4IF AI (Custom Knowledge &amp; Behavior)
          </strong>
          <span className="card-meta">{trainingDraft.length} / 3000</span>
        </div>
        <div style={{ fontSize: 11, color: '#94A3B8' }}>
          Instructions saved here sync through Firebase Admin Config and automatically guide TRICK A4IF AI replies &amp; video summaries across Web and Android APK.
        </div>
        <textarea
          className="input-dark"
          rows={4}
          maxLength={3000}
          value={trainingDraft}
          onChange={(e) => setTrainingDraft(e.target.value.slice(0, 3000))}
          placeholder="Example: Always greet users warmly as TRICK A4IF TUBE Assistant. Mention that MP3 background audio and Verified Only filter are available in the top bar. Official support channel: TRICK A4IF CYBER TEAM."
          style={{ fontSize: 12, resize: 'vertical', lineHeight: 1.45 }}
        />
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          <button
            type="button"
            className="btn-primary"
            disabled={busy}
            onClick={() => {
              const cleaned = trainingDraft.trim().slice(0, 3000);
              onApplyDraftPatch(
                { customAiTrainingNotes: cleaned },
                'TRICK A4IF AI training notes applied! Click Publish Live to sync across all devices.',
              );
              setAppliedNote('AI training saved to draft. Click Publish Live to deploy globally.');
            }}
            style={{ fontSize: 11, padding: '7px 12px' }}
          >
            Save Training
          </button>
          <button
            type="button"
            className="btn-secondary"
            disabled={busy}
            onClick={() => {
              void sendToFreeAi({
                userLabel: 'Test Trained TRICK A4IF AI',
                task: 'chat',
                systemPrompt: `You are TRICK A4IF TUBE Assistant. Confirm you received the Admin Training Knowledge and briefly summarize how you will help users in 2-3 sentences.`,
                prompt: 'Introduce yourself using your latest TRICK A4IF training knowledge.',
              });
            }}
            style={{ fontSize: 11, padding: '7px 12px' }}
          >
            Test Trained AI
          </button>
          <button
            type="button"
            className="btn-secondary"
            disabled={busy || !trainingDraft}
            onClick={() => {
              setTrainingDraft('');
              onApplyDraftPatch(
                { customAiTrainingNotes: '' },
                'Cleared custom AI training notes in draft.',
              );
              setAppliedNote('Custom AI training notes cleared in draft.');
            }}
            style={{ fontSize: 11, padding: '7px 12px' }}
          >
            Clear
          </button>
        </div>
      </div>

      {/* 3 One-Click Admin AI Tools */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(230px, 1fr))',
          gap: 10,
        }}
      >
        {/* 1. Diagnostics */}
        <div
          style={{
            padding: 12,
            borderRadius: 12,
            background: 'rgba(255,255,255,0.03)',
            border: '1px solid rgba(255,255,255,0.08)',
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 12, fontWeight: 700 }}>
            <Activity size={14} color="#22D3EE" /> AI Stream &amp; Security Diagnostics
          </div>
          <div style={{ fontSize: 11, color: '#94A3B8', flex: 1 }}>
            Inspects live mirror cooldowns, failed login attempts, and platform flags to suggest instant fixes.
          </div>
          <button
            type="button"
            className="btn-secondary"
            disabled={busy}
            onClick={() => void handleRunDiagnostics()}
            style={{ fontSize: 11, padding: '7px 10px' }}
          >
            <Activity size={13} /> {busy ? 'Analyzing…' : 'Diagnose Now'}
          </button>
        </div>

        {/* 2. AI Writer */}
        <div
          style={{
            padding: 12,
            borderRadius: 12,
            background: 'rgba(255,255,255,0.03)',
            border: '1px solid rgba(255,255,255,0.08)',
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
            <span style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 12, fontWeight: 700 }}>
              <Wand2 size={14} color="#F59E0B" /> AI Banner &amp; Notice Writer
            </span>
            <select
              className="input-dark"
              value={writerLang}
              onChange={(e) => setWriterLang(e.target.value === 'en' ? 'en' : 'bn')}
              style={{ fontSize: 10, padding: '2px 6px', width: 'auto' }}
            >
              <option value="bn">বাংলা</option>
              <option value="en">EN</option>
            </select>
          </div>
          <input
            type="text"
            className="input-dark"
            value={writerTopic}
            onChange={(e) => setWriterTopic(e.target.value.slice(0, 180))}
            placeholder="Topic (e.g. Eid release, faster MP3)…"
            style={{ fontSize: 11 }}
          />
          <div style={{ display: 'flex', gap: 6 }}>
            <button
              type="button"
              className="btn-secondary"
              disabled={busy}
              onClick={() => void handleGenerateAnnouncement('welcome')}
              style={{ flex: 1, fontSize: 11, padding: '6px 8px' }}
            >
              Write Welcome
            </button>
            <button
              type="button"
              className="btn-primary"
              disabled={busy}
              onClick={() => void handleGenerateAnnouncement('announcement')}
              style={{ flex: 1, fontSize: 11, padding: '6px 8px' }}
            >
              Write &amp; Apply Notice
            </button>
          </div>
        </div>

        {/* 3. AI Rule Helper */}
        <div
          style={{
            padding: 12,
            borderRadius: 12,
            background: 'rgba(255,255,255,0.03)',
            border: '1px solid rgba(255,255,255,0.08)',
            display: 'flex',
            flexDirection: 'column',
            gap: 8,
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 12, fontWeight: 700 }}>
            <Filter size={14} color="#4ADE80" /> AI YouTube Feed Rule Helper
          </div>
          <input
            type="text"
            className="input-dark"
            value={ruleGoal}
            onChange={(e) => setRuleGoal(e.target.value.slice(0, 180))}
            placeholder="Feed rule goal (e.g. fresh Bangla natok, zero spam)…"
            style={{ fontSize: 11 }}
          />
          <button
            type="button"
            className="btn-secondary"
            disabled={busy}
            onClick={() => void handleRuleHelper()}
            style={{ fontSize: 11, padding: '7px 10px' }}
          >
            <Filter size={13} /> Generate Feed Rules
          </button>
        </div>
      </div>

      {appliedNote && (
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: 6,
            padding: '8px 10px',
            borderRadius: 10,
            background: 'rgba(34,197,94,0.14)',
            border: '1px solid rgba(34,197,94,0.35)',
            color: '#86EFAC',
            fontSize: 12,
          }}
        >
          <CheckCircle2 size={14} /> {appliedNote}
        </div>
      )}

      {error && (
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: 6,
            padding: '8px 10px',
            borderRadius: 10,
            background: 'rgba(239,68,68,0.14)',
            border: '1px solid rgba(239,68,68,0.35)',
            color: '#FCA5A5',
            fontSize: 12,
          }}
        >
          <ShieldAlert size={14} /> {error}
        </div>
      )}

      {/* Live AI Chat Transcript */}
      <div
        style={{
          display: 'flex',
          flexDirection: 'column',
          gap: 8,
          maxHeight: 260,
          overflowY: 'auto',
          padding: 10,
          borderRadius: 12,
          background: 'rgba(5,7,14,0.65)',
          border: '1px solid rgba(255,255,255,0.08)',
        }}
      >
        {messages.map((m) => (
          <div
            key={m.id}
            style={{
              alignSelf: m.role === 'user' ? 'flex-end' : 'flex-start',
              maxWidth: '92%',
              padding: '9px 12px',
              borderRadius: 12,
              background:
                m.role === 'user'
                  ? 'rgba(255,46,85,0.22)'
                  : 'rgba(255,255,255,0.05)',
              border:
                m.role === 'user'
                  ? '1px solid rgba(255,46,85,0.4)'
                  : '1px solid rgba(255,255,255,0.1)',
              fontSize: 12,
              lineHeight: 1.5,
              whiteSpace: 'pre-wrap',
            }}
          >
            {m.role === 'assistant' && m.provider && (
              <div
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 6,
                  fontSize: 10,
                  color: '#C084FC',
                  marginBottom: 4,
                  fontWeight: 600,
                }}
              >
                <Bot size={11} /> {m.provider}
                {m.model ? ` (${m.model})` : ''}
                {typeof m.rotationIndex === 'number' ? ` • Cycle #${m.rotationIndex + 1}` : ''}
                {m.attemptsTried && m.attemptsTried > 1 ? ` • ${m.attemptsTried} tries` : ''}
                {m.latencyMs ? ` • ${m.latencyMs}ms` : ''}
              </div>
            )}
            {m.content}
          </div>
        ))}
      </div>

      <form onSubmit={(e) => void handleChatSubmit(e)} style={{ display: 'flex', gap: 8 }}>
        <input
          type="text"
          className="input-dark"
          value={input}
          onChange={(e) => setInput(e.target.value)}
          placeholder="Ask Free AI Support anything (English or বাংলা)…"
          disabled={busy}
          style={{ flex: 1, fontSize: 12 }}
        />
        <button
          type="submit"
          className="btn-primary"
          disabled={busy || !input.trim()}
          style={{ fontSize: 12, padding: '8px 14px' }}
        >
          <Send size={13} /> {busy ? 'Sending…' : 'Send'}
        </button>
      </form>
    </div>
  );
};
