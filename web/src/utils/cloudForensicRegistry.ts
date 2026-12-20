import {
  doc,
  getDoc,
  serverTimestamp,
  setDoc,
  updateDoc,
  writeBatch,
  type Timestamp,
} from 'firebase/firestore';
import type {
  ChannelReputation,
  ChannelTrustStatus,
  CommunityFakeReasonCode,
  MovieVerificationResult,
} from '../types';
import { getFirebaseAuthInstance, getFirebaseDbInstance } from './firebaseAdmin';

const VIDEO_ID_RE = /^[a-zA-Z0-9_-]{11}$/;
const SAFE_ID_RE = /^[a-zA-Z0-9_-]{1,128}$/;
const CLOUD_FORENSIC_TTL_MS = 72 * 60 * 60 * 1000; // 72 hours shared global TTL

export interface CloudMovieForensicRecord {
  videoId: string;
  uploadedTitle: string;
  channelName: string;
  channelKey: string;
  verdict: 'VERIFIED_REAL' | 'NON_VERIFIED_FAKE';
  confidence: number;
  suggestedRealTitle: string;
  fakeTitleDetected: string;
  thumbnailMatchesContent: boolean;
  thumbnailVsVideoMismatch: boolean;
  thumbnailHeroName?: string;
  videoActualHeroName?: string;
  reason: string;
  communityFakeReports: number;
  communityFlagged: boolean;
  auditedAtMs: number;
  updatedAtMs: number;
}

export interface CommunityReportSubmissionInput {
  videoId: string;
  videoTitle: string;
  channelName: string;
  channelId?: string;
  reasonCode: CommunityFakeReasonCode;
  note?: string;
}

const LOCAL_FAKE_REPORTS_STORAGE_KEY = 'tricka4if_community_fake_reports_v1';
const ANON_REPORTER_TOKEN_KEY = 'tricka4if_anon_reporter_token_v1';
const MAX_LOCAL_FAKE_REPORTS = 500;

function getOrCreateAnonymousReporterToken(): string {
  if (typeof window === 'undefined') return '';
  try {
    const existing = window.localStorage.getItem(ANON_REPORTER_TOKEN_KEY);
    if (existing && existing.length >= 16) return existing;
    const bytes = new Uint8Array(16);
    if (!window.crypto?.getRandomValues) return '';
    window.crypto.getRandomValues(bytes);
    const token = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
    window.localStorage.setItem(ANON_REPORTER_TOKEN_KEY, token);
    return token;
  } catch {
    return '';
  }
}

function resolveForensicApiBase(): string {
  if (typeof window === 'undefined') return '';
  try {
    const win = window as unknown as { __TRICKA4IF_API_BASE__?: string };
    if (win.__TRICKA4IF_API_BASE__) return String(win.__TRICKA4IF_API_BASE__).replace(/\/+$/, '');
    const origin = window.location?.origin || '';
    if (/^https?:\/\//i.test(origin)) return origin.replace(/\/+$/, '');
  } catch {
    // ignore
  }
  return '';
}

export interface LocalFakeReportEntry {
  videoId: string;
  channelKey: string;
  channelName: string;
  videoTitle: string;
  reasonCode: CommunityFakeReasonCode;
  note?: string;
  reportedAtMs: number;
  syncedToCloud: boolean;
}

export interface CommunityReportSubmissionResult {
  ok: boolean;
  alreadyReported?: boolean;
  syncedToCloud?: boolean;
  communityFakeReports: number;
  communityFlagged: boolean;
  channelStatus?: ChannelTrustStatus;
  error?: string;
}

function loadLocalFakeReportsMap(): Record<string, LocalFakeReportEntry> {
  if (typeof window === 'undefined') return {};
  try {
    const raw = window.localStorage.getItem(LOCAL_FAKE_REPORTS_STORAGE_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw) as unknown;
    if (!parsed || typeof parsed !== 'object') return {};
    return parsed as Record<string, LocalFakeReportEntry>;
  } catch {
    return {};
  }
}

function saveLocalFakeReportsMap(map: Record<string, LocalFakeReportEntry>): void {
  if (typeof window === 'undefined') return;
  try {
    const entries = Object.entries(map);
    const trimmed =
      entries.length > MAX_LOCAL_FAKE_REPORTS
        ? Object.fromEntries(
            entries
              .sort((a, b) => (b[1]?.reportedAtMs || 0) - (a[1]?.reportedAtMs || 0))
              .slice(0, MAX_LOCAL_FAKE_REPORTS),
          )
        : map;
    window.localStorage.setItem(LOCAL_FAKE_REPORTS_STORAGE_KEY, JSON.stringify(trimmed));
  } catch {
    // ignore storage quota errors
  }
}

export function getLocalReportedFakeVideoMap(): Record<string, LocalFakeReportEntry> {
  return loadLocalFakeReportsMap();
}

export function normalizeCloudChannelKey(channelName: string, channelId = ''): string {
  const cleanId = String(channelId || '')
    .trim()
    .replace(/[^a-zA-Z0-9_-]/g, '');
  if (cleanId.length >= 6 && cleanId.length <= 64) {
    return `ch_${cleanId}`;
  }
  const slug = String(channelName || '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '')
    .slice(0, 64);
  if (slug.length >= 2) {
    return `name_${slug}`;
  }
  // Fallback deterministic ASCII hash for non-Latin channel names (e.g., Bangla/Hindi)
  const raw = String(channelName || 'unknown').trim().toLowerCase();
  let hash = 2166136261;
  for (let i = 0; i < raw.length; i += 1) {
    hash ^= raw.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return `name_h_${(hash >>> 0).toString(36)}`;
}

function toEpochMs(value: unknown, fallback = Date.now()): number {
  if (!value) return fallback;
  if (typeof value === 'number' && Number.isFinite(value)) return value;
  if (typeof (value as Timestamp).toMillis === 'function') {
    return (value as Timestamp).toMillis();
  }
  if (value instanceof Date) return value.getTime();
  return fallback;
}

function clampString(val: unknown, maxLen: number, fallback = ''): string {
  const s = String(val ?? fallback).trim();
  return s.length > maxLen ? s.slice(0, maxLen) : s;
}

function clampInt(val: unknown, min: number, max: number, fallback = 0): number {
  const n = Math.round(Number(val));
  if (!Number.isFinite(n)) return fallback;
  return Math.max(min, Math.min(max, n));
}

function normalizeTrustStatus(raw: unknown): ChannelTrustStatus {
  const s = String(raw || '').toUpperCase();
  if (
    s === 'TRUSTED_OFFICIAL' ||
    s === 'SUSPICIOUS' ||
    s === 'FAKE_UPLOADER_CHANNEL' ||
    s === 'NEUTRAL'
  ) {
    return s;
  }
  return 'NEUTRAL';
}

async function fetchServerForensicStatus(params: {
  videoId?: string;
  channelName?: string;
  channelId?: string;
}): Promise<{ movie?: CloudMovieForensicRecord | null; channel?: ChannelReputation | null } | null> {
  try {
    const base = resolveForensicApiBase();
    if (!base) return null;
    const qs = new URLSearchParams({ action: 'forensic_status' });
    if (params.videoId) qs.set('videoId', params.videoId);
    if (params.channelName) qs.set('channelName', params.channelName);
    if (params.channelId) qs.set('channelId', params.channelId);
    const res = await fetch(`${base}/api/yt?${qs.toString()}`, {
      headers: { Accept: 'application/json' },
    });
    if (!res.ok) return null;
    const data = (await res.json()) as {
      ok?: boolean;
      movie?: Record<string, unknown> | null;
      channel?: Record<string, unknown> | null;
    };
    if (!data?.ok) return null;
    let movie: CloudMovieForensicRecord | null = null;
    if (data.movie && typeof data.movie === 'object' && params.videoId) {
      const m = data.movie;
      movie = {
        videoId: params.videoId,
        uploadedTitle: clampString(m.uploadedTitle, 220),
        channelName: clampString(m.channelName, 140),
        channelKey: clampString(m.channelKey, 128),
        verdict: m.verdict === 'VERIFIED_REAL' ? 'VERIFIED_REAL' : 'NON_VERIFIED_FAKE',
        confidence: clampInt(m.confidence, 0, 100, 75),
        suggestedRealTitle: clampString(m.suggestedRealTitle, 220),
        fakeTitleDetected: clampString(m.fakeTitleDetected, 220),
        thumbnailMatchesContent: Boolean(m.thumbnailMatchesContent),
        thumbnailVsVideoMismatch: Boolean(m.thumbnailVsVideoMismatch),
        reason: clampString(m.reason, 500),
        communityFakeReports: clampInt(m.communityFakeReports, 0, 100000, 0),
        communityFlagged: Boolean(m.communityFlagged),
        auditedAtMs: toEpochMs(m.auditedAtMs, Date.now()),
        updatedAtMs: toEpochMs(m.updatedAtMs, Date.now()),
      };
    }
    let channel: ChannelReputation | null = null;
    if (data.channel && typeof data.channel === 'object') {
      const c = data.channel;
      const auditedAt = toEpochMs(c.auditedAtMs, Date.now());
      channel = {
        channelKey: clampString(c.channelKey, 128),
        channelName: clampString(c.channelName, 140, params.channelName || ''),
        channelId: c.channelId ? clampString(c.channelId, 128) : params.channelId || undefined,
        status: normalizeTrustStatus(c.status),
        fakeVideoCount: clampInt(c.fakeVideoCount, 0, 10000, 0),
        verifiedVideoCount: clampInt(c.verifiedVideoCount, 0, 10000, 0),
        recentSuspiciousTitlesCount: 0,
        communityReportCount: clampInt(c.communityReportCount, 0, 100000, 0),
        reason: clampString(c.reason, 500),
        auditedAt,
        expiresAt: auditedAt + CLOUD_FORENSIC_TTL_MS,
      };
    }
    return { movie, channel };
  } catch {
    return null;
  }
}

export async function fetchCloudMovieForensic(
  videoId: string,
): Promise<CloudMovieForensicRecord | null> {
  if (!VIDEO_ID_RE.test(videoId)) return null;
  let firestoreRecord: CloudMovieForensicRecord | null = null;
  try {
    const db = getFirebaseDbInstance();
    const snap = await getDoc(doc(db, 'movieForensicRegistry', videoId));
    if (snap.exists()) {
      const d = snap.data() as Record<string, unknown>;
      const verdict = d.verdict === 'VERIFIED_REAL' ? 'VERIFIED_REAL' : 'NON_VERIFIED_FAKE';
      const auditedAtMs = toEpochMs(d.auditedAt, 0);
      const updatedAtMs = toEpochMs(d.updatedAt, auditedAtMs || Date.now());
      firestoreRecord = {
        videoId,
        uploadedTitle: clampString(d.uploadedTitle, 220),
        channelName: clampString(d.channelName, 140),
        channelKey: clampString(d.channelKey, 128),
        verdict,
        confidence: clampInt(d.confidence, 0, 100, 75),
        suggestedRealTitle: clampString(d.suggestedRealTitle, 220),
        fakeTitleDetected: clampString(d.fakeTitleDetected, 220),
        thumbnailMatchesContent: Boolean(d.thumbnailMatchesContent),
        thumbnailVsVideoMismatch: Boolean(d.thumbnailVsVideoMismatch),
        thumbnailHeroName: d.thumbnailHeroName ? clampString(d.thumbnailHeroName, 120) : undefined,
        videoActualHeroName: d.videoActualHeroName
          ? clampString(d.videoActualHeroName, 120)
          : undefined,
        reason: clampString(d.reason, 500),
        communityFakeReports: clampInt(d.communityFakeReports, 0, 100000, 0),
        communityFlagged: Boolean(d.communityFlagged),
        auditedAtMs,
        updatedAtMs,
      };
    }
  } catch {
    // fall through to server relay lookup
  }

  const relay = await fetchServerForensicStatus({ videoId });
  const relayMovie = relay?.movie || null;
  if (!firestoreRecord) return relayMovie;
  if (!relayMovie) return firestoreRecord;

  const mergedReports = Math.max(
    firestoreRecord.communityFakeReports,
    relayMovie.communityFakeReports,
  );
  const mergedFlagged =
    firestoreRecord.communityFlagged || relayMovie.communityFlagged || mergedReports >= 3;
  return {
    ...firestoreRecord,
    verdict: mergedFlagged ? 'NON_VERIFIED_FAKE' : firestoreRecord.verdict,
    communityFakeReports: mergedReports,
    communityFlagged: mergedFlagged,
    updatedAtMs: Math.max(firestoreRecord.updatedAtMs, relayMovie.updatedAtMs),
  };
}

export function isCloudForensicFresh(record: CloudMovieForensicRecord): boolean {
  if (!record || !record.auditedAtMs) return false;
  return Date.now() - record.auditedAtMs < CLOUD_FORENSIC_TTL_MS;
}

export async function fetchCloudChannelTrust(
  channelName: string,
  channelId = '',
): Promise<ChannelReputation | null> {
  const channelKey = normalizeCloudChannelKey(channelName, channelId);
  if (!SAFE_ID_RE.test(channelKey)) return null;
  let firestoreRep: ChannelReputation | null = null;
  try {
    const db = getFirebaseDbInstance();
    const snap = await getDoc(doc(db, 'channelTrustRegistry', channelKey));
    if (snap.exists()) {
      const d = snap.data() as Record<string, unknown>;
      const auditedAt = toEpochMs(d.auditedAt, Date.now());
      firestoreRep = {
        channelKey,
        channelName: clampString(d.channelName, 140, channelName),
        channelId: d.channelId ? clampString(d.channelId, 128) : channelId || undefined,
        status: normalizeTrustStatus(d.status),
        fakeVideoCount: clampInt(d.fakeVideoCount, 0, 10000, 0),
        verifiedVideoCount: clampInt(d.verifiedVideoCount, 0, 10000, 0),
        recentSuspiciousTitlesCount: 0,
        communityReportCount: clampInt(d.communityReportCount, 0, 100000, 0),
        reason: clampString(d.reason, 500),
        auditedAt,
        expiresAt: auditedAt + CLOUD_FORENSIC_TTL_MS,
      };
    }
  } catch {
    // fall through to server relay lookup
  }

  const relay = await fetchServerForensicStatus({ channelName, channelId });
  const relayCh = relay?.channel || null;
  if (!firestoreRep) return relayCh;
  if (!relayCh) return firestoreRep;

  const mergedReports = Math.max(firestoreRep.communityReportCount ?? 0, relayCh.communityReportCount ?? 0);
  const mergedStatus: ChannelTrustStatus =
    firestoreRep.status === 'FAKE_UPLOADER_CHANNEL' ||
    relayCh.status === 'FAKE_UPLOADER_CHANNEL' ||
    mergedReports >= 3
      ? 'FAKE_UPLOADER_CHANNEL'
      : firestoreRep.status === 'SUSPICIOUS' || relayCh.status === 'SUSPICIOUS'
        ? 'SUSPICIOUS'
        : firestoreRep.status;
  return {
    ...firestoreRep,
    status: mergedStatus,
    communityReportCount: mergedReports,
  };
}

export async function publishCloudMovieForensic(
  result: MovieVerificationResult,
  channelName: string,
  channelId = '',
): Promise<boolean> {
  if (!VIDEO_ID_RE.test(result.videoId)) return false;
  if (result.verdict !== 'VERIFIED_REAL' && result.verdict !== 'NON_VERIFIED_FAKE') return false;
  try {
    const auth = getFirebaseAuthInstance();
    const uid = auth.currentUser?.uid;
    if (!uid) return false;

    const db = getFirebaseDbInstance();
    const ref = doc(db, 'movieForensicRegistry', result.videoId);
    const channelKey = normalizeCloudChannelKey(channelName, channelId || result.channelId || '');
    const uploadedTitle = clampString(result.uploadedTitle || 'Untitled Video', 220, 'Untitled Video');
    const safeChannelName = clampString(channelName || 'Unknown Channel', 140, 'Unknown Channel');
    const reason = clampString(
      result.thumbnailMatchSummary || result.webCrossCheckSummary || result.commentSummary || '',
      500,
    );

    const existingSnap = await getDoc(ref);
    if (!existingSnap.exists()) {
      await setDoc(ref, {
        videoId: result.videoId,
        uploadedTitle,
        channelName: safeChannelName,
        channelKey,
        verdict: result.verdict,
        confidence: clampInt(result.confidencePercent, 0, 100, 75),
        suggestedRealTitle: clampString(result.detectedRealTitle, 220),
        fakeTitleDetected: result.fakeTitleDetected ? uploadedTitle : '',
        thumbnailMatchesContent: result.verdict === 'VERIFIED_REAL' && !result.thumbnailVsVideoMismatch,
        thumbnailVsVideoMismatch: Boolean(result.thumbnailVsVideoMismatch),
        reason,
        communityFakeReports: 0,
        communityFlagged: false,
        submittedByUid: uid,
        auditedAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    } else {
      await updateDoc(ref, {
        uploadedTitle,
        channelName: safeChannelName,
        channelKey,
        verdict: result.verdict,
        confidence: clampInt(result.confidencePercent, 0, 100, 75),
        suggestedRealTitle: clampString(result.detectedRealTitle, 220),
        fakeTitleDetected: result.fakeTitleDetected ? uploadedTitle : '',
        thumbnailMatchesContent: result.verdict === 'VERIFIED_REAL' && !result.thumbnailVsVideoMismatch,
        thumbnailVsVideoMismatch: Boolean(result.thumbnailVsVideoMismatch),
        reason,
        submittedByUid: uid,
        auditedAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }
    return true;
  } catch {
    return false;
  }
}

export async function publishCloudChannelTrust(rep: ChannelReputation): Promise<boolean> {
  const channelKey = normalizeCloudChannelKey(rep.channelName, rep.channelId || '');
  if (!SAFE_ID_RE.test(channelKey)) return false;
  try {
    const auth = getFirebaseAuthInstance();
    const uid = auth.currentUser?.uid;
    if (!uid) return false;

    const db = getFirebaseDbInstance();
    const ref = doc(db, 'channelTrustRegistry', channelKey);
    const safeName = clampString(rep.channelName || 'Unknown Channel', 140, 'Unknown Channel');
    const safeChannelId = clampString(rep.channelId || '', 128);
    const safeReason = clampString(rep.reason || 'Forensic channel trust audit', 500);
    const existingSnap = await getDoc(ref);

    if (!existingSnap.exists()) {
      const payload: Record<string, unknown> = {
        channelKey,
        channelName: safeName,
        status: normalizeTrustStatus(rep.status),
        fakeVideoCount: clampInt(rep.fakeVideoCount, 0, 10000, 0),
        verifiedVideoCount: clampInt(rep.verifiedVideoCount, 0, 10000, 0),
        communityReportCount: clampInt(rep.communityReportCount, 0, 100000, 0),
        reason: safeReason,
        updatedByUid: uid,
        auditedAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      if (safeChannelId) payload.channelId = safeChannelId;
      await setDoc(ref, payload);
    } else {
      const prev = existingSnap.data() as Record<string, unknown>;
      const prevFake = clampInt(prev.fakeVideoCount, 0, 10000, 0);
      const prevVerified = clampInt(prev.verifiedVideoCount, 0, 10000, 0);
      const nextFake = Math.max(prevFake, clampInt(rep.fakeVideoCount, 0, 10000, 0));
      const nextVerified = Math.max(prevVerified, clampInt(rep.verifiedVideoCount, 0, 10000, 0));
      const updatePayload: Record<string, unknown> = {
        channelName: safeName,
        status: normalizeTrustStatus(rep.status),
        fakeVideoCount: nextFake,
        verifiedVideoCount: nextVerified,
        reason: safeReason,
        updatedByUid: uid,
        auditedAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      if (safeChannelId) updatePayload.channelId = safeChannelId;
      await updateDoc(ref, updatePayload);
    }
    return true;
  } catch {
    return false;
  }
}

export async function hasUserReportedFakeVideo(videoId: string): Promise<boolean> {
  if (!VIDEO_ID_RE.test(videoId)) return false;
  const localMap = loadLocalFakeReportsMap();
  if (localMap[videoId]) return true;
  try {
    const auth = getFirebaseAuthInstance();
    const uid = auth.currentUser?.uid;
    if (!uid) return false;
    const db = getFirebaseDbInstance();
    const snap = await getDoc(doc(db, 'communityFakeReports', `${videoId}_${uid}`));
    return snap.exists();
  } catch {
    return false;
  }
}

export async function submitCloudCommunityFakeReport(
  input: CommunityReportSubmissionInput,
): Promise<CommunityReportSubmissionResult> {
  if (!VIDEO_ID_RE.test(input.videoId)) {
    return {
      ok: false,
      communityFakeReports: 0,
      communityFlagged: false,
      error: 'Invalid video ID.',
    };
  }

  const channelKey = normalizeCloudChannelKey(input.channelName, input.channelId || '');
  const safeTitle = clampString(input.videoTitle || 'Untitled Video', 220, 'Untitled Video');
  const safeChannel = clampString(input.channelName || 'Unknown Channel', 140, 'Unknown Channel');
  const safeNote = clampString(input.note || '', 300);
  const localMap = loadLocalFakeReportsMap();

  if (localMap[input.videoId]) {
    const cloudMovie = await fetchCloudMovieForensic(input.videoId);
    const prevCount = Math.max(1, cloudMovie?.communityFakeReports || 1);
    const prevFlagged = Boolean(cloudMovie?.communityFlagged) || prevCount >= 3;
    return {
      ok: true,
      alreadyReported: true,
      syncedToCloud: Boolean(localMap[input.videoId].syncedToCloud),
      communityFakeReports: prevCount,
      communityFlagged: prevFlagged,
    };
  }

  const persistLocalReport = (syncedToCloud: boolean) => {
    const nextMap = loadLocalFakeReportsMap();
    nextMap[input.videoId] = {
      videoId: input.videoId,
      channelKey,
      channelName: safeChannel,
      videoTitle: safeTitle,
      reasonCode: input.reasonCode,
      note: safeNote || undefined,
      reportedAtMs: Date.now(),
      syncedToCloud,
    };
    saveLocalFakeReportsMap(nextMap);
  };

  try {
    const auth = getFirebaseAuthInstance();
    const uid = auth.currentUser?.uid;

    // Zero-sign-in global relay flow: submit via rate-limited server endpoint so anonymous viewers
    // contribute to the global 3+ verified-fake badge without ever needing to sign in.
    if (!uid) {
      const platform =
        typeof window !== 'undefined' &&
        (window as unknown as { venomElectron?: { isDesktopApp?: boolean } }).venomElectron
          ?.isDesktopApp
          ? 'desktop'
          : 'web';
      try {
        const base = resolveForensicApiBase();
        if (!base) return { ok: false, syncedToCloud: false, communityFakeReports: 0, communityFlagged: false, error: 'Cloudflare Worker URL is not configured.' };
        const reporterToken = getOrCreateAnonymousReporterToken();
        const res = await fetch(`${base}/api/yt?action=report_fake`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
          body: JSON.stringify({
            videoId: input.videoId,
            videoTitle: safeTitle,
            channelName: safeChannel,
            channelId: clampString(input.channelId || '', 128),
            reasonCode: input.reasonCode,
            note: safeNote || undefined,
            platform,
            reporterToken,
          }),
        });
        const data = (await res.json().catch(() => ({}))) as {
          ok?: boolean;
          alreadyReported?: boolean;
          syncedToCloud?: boolean;
          communityFakeReports?: number;
          communityFlagged?: boolean;
          channelStatus?: ChannelTrustStatus;
          error?: string;
        };
        if (res.ok && data.ok) {
          persistLocalReport(true);
          return {
            ok: true,
            alreadyReported: Boolean(data.alreadyReported),
            syncedToCloud: Boolean(data.syncedToCloud ?? true),
            communityFakeReports: clampInt(data.communityFakeReports, 1, 100000, 1),
            communityFlagged: Boolean(data.communityFlagged),
            channelStatus: normalizeTrustStatus(data.channelStatus || 'SUSPICIOUS'),
          };
        }
        if (res.status === 429) {
          return {
            ok: false,
            syncedToCloud: false,
            communityFakeReports: 0,
            communityFlagged: false,
            error: data.error || 'Report rate limit reached. Please wait before submitting again.',
          };
        }
      } catch {
        // Offline / relay unreachable -> graceful local fallback below
      }

      const [cloudMovie, cloudChannel] = await Promise.all([
        fetchCloudMovieForensic(input.videoId),
        fetchCloudChannelTrust(input.channelName, input.channelId || ''),
      ]);
      const nextReports = (cloudMovie?.communityFakeReports || 0) + 1;
      const nextFlagged = nextReports >= 3 || Boolean(cloudMovie?.communityFlagged);
      const nextChReports = (cloudChannel?.communityReportCount || 0) + 1;
      const prevStatus = cloudChannel?.status || 'NEUTRAL';
      const nextChannelStatus: ChannelTrustStatus =
        prevStatus === 'FAKE_UPLOADER_CHANNEL' || nextChReports >= 3
          ? 'FAKE_UPLOADER_CHANNEL'
          : prevStatus === 'TRUSTED_OFFICIAL' && nextChReports < 3
            ? 'TRUSTED_OFFICIAL'
            : 'SUSPICIOUS';

      persistLocalReport(false);
      return {
        ok: true,
        syncedToCloud: false,
        communityFakeReports: nextReports,
        communityFlagged: nextFlagged,
        channelStatus: nextChannelStatus,
      };
    }

    // Background authenticated flow (e.g., active Admin session): atomic Firestore batch + local save
    const db = getFirebaseDbInstance();
    const reportId = `${input.videoId}_${uid}`;
    const reportRef = doc(db, 'communityFakeReports', reportId);
    const existingReport = await getDoc(reportRef);
    if (existingReport.exists()) {
      const movieSnap = await getDoc(doc(db, 'movieForensicRegistry', input.videoId));
      const prevCount = movieSnap.exists()
        ? clampInt((movieSnap.data() as Record<string, unknown>).communityFakeReports, 0, 100000, 1)
        : 1;
      const prevFlagged = movieSnap.exists()
        ? Boolean((movieSnap.data() as Record<string, unknown>).communityFlagged)
        : prevCount >= 3;
      persistLocalReport(true);
      return {
        ok: true,
        alreadyReported: true,
        syncedToCloud: true,
        communityFakeReports: prevCount,
        communityFlagged: prevFlagged,
      };
    }

    const platform =
      typeof window !== 'undefined' &&
      (window as unknown as { venomElectron?: { isDesktopApp?: boolean } }).venomElectron
        ?.isDesktopApp
        ? 'desktop'
        : 'web';

    const movieRef = doc(db, 'movieForensicRegistry', input.videoId);
    const channelRef = doc(db, 'channelTrustRegistry', channelKey);
    const [movieSnap, channelSnap] = await Promise.all([getDoc(movieRef), getDoc(channelRef)]);

    const batch = writeBatch(db);
    const reportDoc: Record<string, unknown> = {
      videoId: input.videoId,
      channelKey,
      channelName: safeChannel,
      videoTitle: safeTitle,
      reporterUid: uid,
      reasonCode: input.reasonCode,
      platform,
      createdAt: serverTimestamp(),
    };
    if (safeNote) reportDoc.note = safeNote;
    batch.set(reportRef, reportDoc);

    let nextReports = 1;
    let nextFlagged = false;
    if (movieSnap.exists()) {
      const prev = movieSnap.data() as Record<string, unknown>;
      nextReports = clampInt(prev.communityFakeReports, 0, 100000, 0) + 1;
      nextFlagged = nextReports >= 3 || Boolean(prev.communityFlagged);
      batch.update(movieRef, {
        communityFakeReports: nextReports,
        communityFlagged: nextFlagged,
        updatedAt: serverTimestamp(),
      });
    } else {
      batch.set(movieRef, {
        videoId: input.videoId,
        uploadedTitle: safeTitle,
        channelName: safeChannel,
        channelKey,
        verdict: 'NON_VERIFIED_FAKE',
        confidence: 70,
        suggestedRealTitle: '',
        fakeTitleDetected: safeTitle,
        thumbnailMatchesContent: false,
        thumbnailVsVideoMismatch:
          input.reasonCode === 'HERO_THUMBNAIL_MISMATCH' ||
          input.reasonCode === 'DIFFERENT_MOVIE_INSIDE',
        reason: `Community reported (${input.reasonCode.toLowerCase().replace(/_/g, ' ')}). Pending forensic re-check.`,
        communityFakeReports: 1,
        communityFlagged: false,
        submittedByUid: uid,
        auditedAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }

    let nextChannelStatus: ChannelTrustStatus = 'SUSPICIOUS';
    if (channelSnap.exists()) {
      const prevCh = channelSnap.data() as Record<string, unknown>;
      const nextChReports = clampInt(prevCh.communityReportCount, 0, 100000, 0) + 1;
      const prevStatus = normalizeTrustStatus(prevCh.status);
      nextChannelStatus =
        prevStatus === 'FAKE_UPLOADER_CHANNEL' || nextChReports >= 3
          ? 'FAKE_UPLOADER_CHANNEL'
          : prevStatus === 'TRUSTED_OFFICIAL' && nextChReports < 3
            ? 'TRUSTED_OFFICIAL'
            : 'SUSPICIOUS';
      batch.update(channelRef, {
        communityReportCount: nextChReports,
        status: nextChannelStatus,
        reason: `Community fake reports: ${nextChReports} (${input.reasonCode.toLowerCase().replace(/_/g, ' ')}).`,
        updatedByUid: uid,
        updatedAt: serverTimestamp(),
      });
    } else {
      const chPayload: Record<string, unknown> = {
        channelKey,
        channelName: safeChannel,
        status: 'SUSPICIOUS',
        fakeVideoCount: 0,
        verifiedVideoCount: 0,
        communityReportCount: 1,
        reason: `1 community report (${input.reasonCode.toLowerCase().replace(/_/g, ' ')}).`,
        updatedByUid: uid,
        auditedAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      const cleanChId = clampString(input.channelId || '', 128);
      if (cleanChId) chPayload.channelId = cleanChId;
      batch.set(channelRef, chPayload);
    }

    await batch.commit();
    persistLocalReport(true);
    return {
      ok: true,
      syncedToCloud: true,
      communityFakeReports: nextReports,
      communityFlagged: nextFlagged,
      channelStatus: nextChannelStatus,
    };
  } catch {
    // Graceful offline / fallback local persistence so viewer report never fails
    persistLocalReport(false);
    return {
      ok: true,
      syncedToCloud: false,
      communityFakeReports: 1,
      communityFlagged: false,
      channelStatus: 'SUSPICIOUS',
    };
  }
}
