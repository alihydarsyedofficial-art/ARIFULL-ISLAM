import type { AppUpdateManifest } from '../types';

export const CURRENT_APP_VERSION = '2.6.0';
export const CURRENT_VERSION_CODE = 26;

export const DEFAULT_PUBLIC_API_BASE = 'https://trick-a4if.vercel.app';
export const DEFAULT_GITHUB_MANIFEST_URL =
  'https://raw.githubusercontent.com/alihydarsyedofficial-art/TRICK-A4IF/main/version-manifest.json';
export const DEFAULT_GITHUB_RELEASES_API_URL =
  'https://api.github.com/repos/alihydarsyedofficial-art/TRICK-A4IF/releases/tags/latest';
export const DEFAULT_RELEASES_PAGE_URL =
  'https://github.com/alihydarsyedofficial-art/TRICK-A4IF/releases/tag/latest';
export const DEFAULT_APK_DOWNLOAD_URL =
  'https://github.com/alihydarsyedofficial-art/TRICK-A4IF/releases/download/latest/TRICK-A4IF-TUBE-Android.apk';
export const DEFAULT_EXE_DOWNLOAD_URL =
  'https://github.com/alihydarsyedofficial-art/TRICK-A4IF/releases/download/latest/TRICK-A4IF-TUBE-Setup.exe';
export const DEFAULT_EXE_PORTABLE_URL =
  'https://github.com/alihydarsyedofficial-art/TRICK-A4IF/releases/download/latest/TRICK-A4IF-TUBE-Portable.exe';

/** Default background periodic update check interval: 6 hours */
export const DEFAULT_UPDATE_CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000;
export const MIN_UPDATE_CHECK_INTERVAL_MS = 60 * 1000; // 1 minute safety floor
export const DEFAULT_REQUEST_TIMEOUT_MS = 5000; // 5 seconds per endpoint via AbortSignal.timeout(5000)
export const DEFAULT_RETRY_BACKOFF_BASE_MS = 5 * 60 * 1000; // 5 minutes initial retry on timeout/error
const STARTUP_CHECK_DELAY_MS = 1500;
const MAX_MANIFEST_TEXT_BYTES = 131072; // 128 KB safety cap
const LAST_CHECK_STORAGE_KEY = 'tricka4if_last_update_check_ms_v1';
const DISMISSED_VERSION_STORAGE_KEY = 'tricka4if_dismissed_update_version_v1';
const CACHED_MANIFEST_STORAGE_KEY = 'tricka4if_cached_update_manifest_v1';

const TRUSTED_GITHUB_HOSTS = new Set([
  'github.com',
  'raw.githubusercontent.com',
  'objects.githubusercontent.com',
  'release-assets.githubusercontent.com',
]);

const TRUSTED_PROXY_HOSTS = new Set([
  'trick-a4if.vercel.app',
]);

const VERSION_EXTRACT_REGEX = /^[vV]?(\d+(?:\.\d+){1,3})(?:[-+][0-9A-Za-z.-]+)?$/;

export type VersionCheckTrigger = 'cold-start' | 'periodic' | 'manual';

export interface VersionCheckOutcome {
  ok: boolean;
  isUpdateAvailable: boolean;
  manifest: AppUpdateManifest | null;
  checkedAtMs: number;
  trigger: VersionCheckTrigger;
  error: string | null;
  timedOut?: boolean;
  aborted?: boolean;
}

export interface PeriodicVersionCheckOptions {
  apiBase: string;
  /** Interval between background checks in ms (defaults to 6 hours) */
  intervalMs?: number;
  /** Delay before running the cold-start check so initial paint stays smooth */
  startupDelayMs?: number;
  /** Always run a background check on every cold start (default: true) */
  checkOnColdStart?: boolean;
  /** Per-endpoint network timeout in ms (default: 5000ms via AbortSignal.timeout) */
  timeoutMs?: number;
  /** Initial retry delay after a timeout/network failure before exponential backoff (default: 5 min) */
  retryBackoffBaseMs?: number;
  /** Use a dedicated Web Worker when available to keep checks off the main thread (default: true) */
  useWorker?: boolean;
  onResult: (outcome: VersionCheckOutcome) => void;
}

interface FetchManifestDiagnostics {
  manifest: AppUpdateManifest | null;
  timedOut: boolean;
  aborted: boolean;
  error: string | null;
}

function isLocalLoopbackOrigin(rawOrigin: string): boolean {
  try {
    const parsed = new URL(rawOrigin);
    const host = parsed.hostname.toLowerCase();
    return host === '127.0.0.1' || host === 'localhost' || host === '::1';
  } catch {
    return false;
  }
}

export function isTrustedGitHubDownloadUrl(rawUrl: string | null | undefined): boolean {
  if (!rawUrl || typeof rawUrl !== 'string') return false;
  const trimmed = rawUrl.trim();
  if (!trimmed || trimmed.length > 512) return false;
  if (/[\u0000-\u001f\u007f]/.test(trimmed)) return false;

  // Allow relative internal download proxy paths returned by /api/yt?action=version
  if (trimmed.startsWith('/api/download/')) {
    return !trimmed.startsWith('//') && !trimmed.includes('..');
  }

  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:') return false;
    if (parsed.username || parsed.password) return false;
    const host = parsed.hostname.toLowerCase();
    if (TRUSTED_GITHUB_HOSTS.has(host)) {
      return parsed.pathname.length > 1;
    }
    if (
      (TRUSTED_PROXY_HOSTS.has(host) ||
        host.endsWith('.vercel.app') ||
        host.endsWith('.workers.dev') ||
        host.endsWith('.pages.dev')) &&
      parsed.pathname.startsWith('/api/download/')
    ) {
      return true;
    }
    return false;
  } catch {
    return false;
  }
}

export function sanitizeGitHubUrl(rawUrl: string | null | undefined): string | null {
  if (!rawUrl) return null;
  const trimmed = rawUrl.trim();
  return isTrustedGitHubDownloadUrl(trimmed) ? trimmed : null;
}

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function extractCleanVersion(raw: unknown): string | null {
  if (typeof raw !== 'string' && typeof raw !== 'number') return null;
  const cleaned = String(raw).trim().slice(0, 32);
  if (!cleaned) return null;
  const match = cleaned.match(VERSION_EXTRACT_REGEX);
  if (!match) return null;
  return cleaned.replace(/^[vV]/, '');
}

function parseBooleanFlag(raw: unknown): boolean {
  if (typeof raw === 'boolean') return raw;
  if (typeof raw === 'number') return raw === 1;
  if (typeof raw === 'string') {
    const normalized = raw.trim().toLowerCase();
    return normalized === 'true' || normalized === '1' || normalized === 'yes';
  }
  return false;
}

function parseReleaseNotes(raw: unknown): string[] {
  if (Array.isArray(raw)) {
    return raw
      .slice(0, 12)
      .map((n) => String(n ?? '').replace(/^[-*•]\s*/, '').trim().slice(0, 200))
      .filter(Boolean);
  }
  if (typeof raw === 'string') {
    return raw
      .split(/\r?\n/)
      .map((line) => line.replace(/^[-*•]\s*/, '').trim().slice(0, 200))
      .filter(Boolean)
      .slice(0, 12);
  }
  return [];
}

function parseSemverParts(version: string): number[] {
  const cleaned = String(version || '')
    .trim()
    .replace(/^[vV]/, '')
    .split(/[-+]/)[0];
  if (!cleaned) return [0, 0, 0];
  const parts = cleaned
    .split('.')
    .slice(0, 4)
    .map((p) => Number.parseInt(p.replace(/\D/g, ''), 10) || 0);
  while (parts.length < 3) parts.push(0);
  return parts;
}

export function compareSemver(a: string, b: string): number {
  const pa = parseSemverParts(a);
  const pb = parseSemverParts(b);
  const len = Math.max(pa.length, pb.length);
  for (let i = 0; i < len; i++) {
    const va = pa[i] ?? 0;
    const vb = pb[i] ?? 0;
    if (va !== vb) return va > vb ? 1 : -1;
  }
  return 0;
}

export function isNewerVersion(
  currentVersion: string,
  currentVersionCode: number,
  latestVersion: string,
  latestVersionCode: number,
): boolean {
  const cmp = compareSemver(latestVersion, currentVersion);
  if (cmp > 0) return true;
  if (cmp < 0) return false;
  return latestVersionCode > currentVersionCode;
}

function normalizeManifest(raw: Record<string, unknown>): AppUpdateManifest | null {
  const version =
    extractCleanVersion(raw.version) ||
    extractCleanVersion(raw.latestVersion) ||
    extractCleanVersion(raw.latest_version) ||
    extractCleanVersion(raw.tag_name);
  if (!version) return null;

  const rawCode = raw.versionCode ?? raw.version_code ?? raw.buildNumber ?? 1;
  const parsedCode = Number.parseInt(String(rawCode), 10);
  const versionCode = Number.isFinite(parsedCode) && parsedCode >= 0 ? parsedCode : 1;

  const appNameRaw = String(raw.appName ?? raw.app_name ?? 'TRICK A4IF TUBE')
    .trim()
    .slice(0, 48);
  const releaseDateRaw = String(raw.releaseDate ?? raw.release_date ?? raw.published_at ?? '')
    .trim()
    .slice(0, 32);

  const notes = parseReleaseNotes(
    raw.releaseNotes ?? raw.release_notes ?? raw.changelog ?? raw.notes,
  );

  const apkCandidate = (raw.apkUrl ?? raw.apk_url ?? raw.androidUrl ?? raw.android_url) as
    | string
    | undefined;
  const exeCandidate = (raw.exeUrl ?? raw.exe_url ?? raw.windowsUrl ?? raw.windows_url) as
    | string
    | undefined;
  const portableCandidate = (raw.exePortableUrl ?? raw.exe_portable_url ?? raw.portableUrl) as
    | string
    | undefined;
  const releasesPageCandidate = (raw.releasesPageUrl ?? raw.releases_page_url ?? raw.html_url) as
    | string
    | undefined;

  return {
    appName: appNameRaw || 'TRICK A4IF TUBE',
    version,
    versionCode,
    releaseDate: releaseDateRaw,
    mandatory: parseBooleanFlag(raw.mandatory ?? raw.forceUpdate ?? raw.force_update),
    releaseNotes: notes,
    apkUrl: sanitizeGitHubUrl(apkCandidate) || DEFAULT_APK_DOWNLOAD_URL,
    exeUrl: sanitizeGitHubUrl(exeCandidate) || DEFAULT_EXE_DOWNLOAD_URL,
    exePortableUrl: sanitizeGitHubUrl(portableCandidate) || DEFAULT_EXE_PORTABLE_URL,
    releasesPageUrl: sanitizeGitHubUrl(releasesPageCandidate) || DEFAULT_RELEASES_PAGE_URL,
  };
}

/**
 * Safely parses a GitHub manifest JSON string or object, stripping UTF-8 BOMs,
 * unwrapping `{ manifest: {...} }` proxy envelopes, and rejecting malformed payloads.
 */
export function parseManifestPayload(input: string | Record<string, unknown>): AppUpdateManifest | null {
  try {
    let parsed: unknown = input;
    if (typeof input === 'string') {
      if (input.length > MAX_MANIFEST_TEXT_BYTES) return null;
      const cleaned = input.replace(/^\uFEFF/, '').trim();
      if (!cleaned || (!cleaned.startsWith('{') && !cleaned.startsWith('['))) return null;
      parsed = JSON.parse(cleaned);
    }
    if (!isPlainObject(parsed)) return null;

    if (isPlainObject(parsed.manifest)) {
      return normalizeManifest(parsed.manifest);
    }
    return normalizeManifest(parsed);
  } catch {
    return null;
  }
}

/**
 * Fallback parser for GitHub Releases REST API responses (`/releases/tags/latest`).
 */
export function parseGitHubReleasePayload(input: string | Record<string, unknown>): AppUpdateManifest | null {
  try {
    let parsed: unknown = input;
    if (typeof input === 'string') {
      if (input.length > MAX_MANIFEST_TEXT_BYTES) return null;
      const cleaned = input.replace(/^\uFEFF/, '').trim();
      if (!cleaned.startsWith('{')) return null;
      parsed = JSON.parse(cleaned);
    }
    if (!isPlainObject(parsed)) return null;

    const tag = String(parsed.tag_name ?? '');
    const title = String(parsed.name ?? '');
    const versionMatch =
      tag.match(/[vV]?(\d+\.\d+(?:\.\d+)?)/) || title.match(/[vV]?(\d+\.\d+(?:\.\d+)?)/);
    const version = versionMatch ? versionMatch[1] : null;
    if (!version) return null;

    const assets = Array.isArray(parsed.assets) ? parsed.assets : [];
    let apkUrl: string | null = null;
    let exeUrl: string | null = null;
    let exePortableUrl: string | null = null;

    for (const asset of assets) {
      if (!isPlainObject(asset)) continue;
      const name = String(asset.name ?? '');
      const url = sanitizeGitHubUrl(asset.browser_download_url as string | undefined);
      if (!url) continue;
      if (/\.apk$/i.test(name) && !apkUrl) {
        apkUrl = url;
      } else if (/\.exe$/i.test(name) && /setup|installer/i.test(name) && !exeUrl) {
        exeUrl = url;
      } else if (/\.exe$/i.test(name) && !exePortableUrl) {
        exePortableUrl = url;
      }
    }
    if (!exeUrl) exeUrl = exePortableUrl;

    return {
      appName: 'TRICK A4IF TUBE',
      version,
      versionCode: 1,
      releaseDate: String(parsed.published_at ?? '').slice(0, 10),
      mandatory: false,
      releaseNotes: parseReleaseNotes(parsed.body),
      apkUrl: apkUrl || DEFAULT_APK_DOWNLOAD_URL,
      exeUrl: exeUrl || DEFAULT_EXE_DOWNLOAD_URL,
      exePortableUrl: exePortableUrl || DEFAULT_EXE_PORTABLE_URL,
      releasesPageUrl:
        sanitizeGitHubUrl(parsed.html_url as string | undefined) || DEFAULT_RELEASES_PAGE_URL,
    };
  } catch {
    return null;
  }
}

interface TimedFetchResult {
  response: Response | null;
  timedOut: boolean;
  aborted: boolean;
}

async function fetchWithTimeout(
  url: string,
  init: RequestInit,
  timeoutMs: number,
  externalSignal?: AbortSignal,
): Promise<TimedFetchResult> {
  if (externalSignal?.aborted) {
    return { response: null, timedOut: false, aborted: true };
  }

  const safeTimeout = Math.max(500, timeoutMs);

  // Prefer native AbortSignal.timeout(5000) (+ AbortSignal.any when combining external cancel signal)
  if (typeof AbortSignal !== 'undefined' && typeof AbortSignal.timeout === 'function') {
    const timeoutSignal = AbortSignal.timeout(safeTimeout);
    let combinedSignal: AbortSignal = timeoutSignal;
    let fallbackController: AbortController | null = null;
    let onExtAbort: (() => void) | null = null;
    let onTimeoutAbort: (() => void) | null = null;

    if (externalSignal) {
      const anyFn = (AbortSignal as unknown as { any?: (signals: AbortSignal[]) => AbortSignal }).any;
      if (typeof anyFn === 'function') {
        combinedSignal = anyFn([externalSignal, timeoutSignal]);
      } else {
        fallbackController = new AbortController();
        onExtAbort = () => fallbackController?.abort(externalSignal.reason);
        onTimeoutAbort = () => fallbackController?.abort(timeoutSignal.reason);
        externalSignal.addEventListener('abort', onExtAbort, { once: true });
        timeoutSignal.addEventListener('abort', onTimeoutAbort, { once: true });
        combinedSignal = fallbackController.signal;
      }
    }

    try {
      const response = await fetch(url, {
        ...init,
        signal: combinedSignal,
      });
      return { response, timedOut: false, aborted: false };
    } catch (err) {
      const abortedByCaller = Boolean(externalSignal?.aborted);
      const isTimeoutErr =
        !abortedByCaller &&
        (timeoutSignal.aborted ||
          (err instanceof DOMException && err.name === 'TimeoutError') ||
          (err instanceof Error && err.name === 'TimeoutError'));
      return {
        response: null,
        timedOut: isTimeoutErr,
        aborted: abortedByCaller,
      };
    } finally {
      if (externalSignal && onExtAbort) {
        externalSignal.removeEventListener('abort', onExtAbort);
      }
      if (onTimeoutAbort) {
        timeoutSignal.removeEventListener('abort', onTimeoutAbort);
      }
    }
  }

  // Legacy fallback for runtimes without AbortSignal.timeout
  const controller = new AbortController();
  let didTimeout = false;
  let didExternalAbort = false;

  const onExternalAbort = () => {
    didExternalAbort = true;
    controller.abort();
  };

  if (externalSignal) {
    externalSignal.addEventListener('abort', onExternalAbort, { once: true });
  }

  const timerId = globalThis.setTimeout(() => {
    didTimeout = true;
    controller.abort();
  }, safeTimeout);

  try {
    const response = await fetch(url, {
      ...init,
      signal: controller.signal,
    });
    return { response, timedOut: false, aborted: false };
  } catch {
    return {
      response: null,
      timedOut: didTimeout && !didExternalAbort,
      aborted: didExternalAbort,
    };
  } finally {
    globalThis.clearTimeout(timerId);
    if (externalSignal) {
      externalSignal.removeEventListener('abort', onExternalAbort);
    }
  }
}

async function readResponseTextSafe(res: Response): Promise<string | null> {
  try {
    const text = await res.text();
    if (!text || text.length > MAX_MANIFEST_TEXT_BYTES) return null;
    return text;
  } catch {
    return null;
  }
}

async function fetchManifestWithDiagnostics(
  apiBase: string,
  options?: { signal?: AbortSignal; timeoutMs?: number },
): Promise<FetchManifestDiagnostics> {
  const timeoutMs = options?.timeoutMs ?? DEFAULT_REQUEST_TIMEOUT_MS;
  const signal = options?.signal;
  let sawTimeout = false;

  const trimmedBase = String(apiBase || '').replace(/\/+$/, '');
  const canUseLocalOrSameOrigin =
    /^https?:\/\//i.test(trimmedBase) ||
    (!trimmedBase &&
      typeof window !== 'undefined' &&
      /^https?:$/i.test(window.location?.protocol || ''));

  const proxyCandidates: string[] = [];
  const pushUniqueProxy = (url: string) => {
    if (url && !proxyCandidates.includes(url)) proxyCandidates.push(url);
  };

  const isLoopback = /^https?:\/\//i.test(trimmedBase) && isLocalLoopbackOrigin(trimmedBase);
  if (isLoopback) {
    // Packaged Electron / localhost has no private GITHUB_TOKEN; prefer deployed Vercel proxy first.
    pushUniqueProxy(`${DEFAULT_PUBLIC_API_BASE}/api/yt?action=version`);
    pushUniqueProxy(`${trimmedBase}/api/yt?action=version`);
  } else {
    if (canUseLocalOrSameOrigin) {
      pushUniqueProxy(`${trimmedBase}/api/yt?action=version`);
    }
    const publicVersionUrl = `${DEFAULT_PUBLIC_API_BASE}/api/yt?action=version`;
    if (trimmedBase.toLowerCase() !== DEFAULT_PUBLIC_API_BASE.toLowerCase()) {
      pushUniqueProxy(publicVersionUrl);
    }
  }

  // 1) Prefer authenticated Vercel/same-origin API proxy (works on private GitHub repos)
  for (const proxyUrl of proxyCandidates) {
    const proxyAttempt = await fetchWithTimeout(
      proxyUrl,
      {
        cache: 'no-store',
        headers: { Accept: 'application/json' },
      },
      timeoutMs,
      signal,
    );
    if (proxyAttempt.aborted) {
      return { manifest: null, timedOut: false, aborted: true, error: null };
    }
    if (proxyAttempt.timedOut) {
      sawTimeout = true;
    } else if (proxyAttempt.response?.ok) {
      const text = await readResponseTextSafe(proxyAttempt.response);
      const parsed = text ? parseManifestPayload(text) : null;
      if (parsed) {
        return { manifest: parsed, timedOut: false, aborted: false, error: null };
      }
    }
  }

  // 2) Direct raw GitHub version-manifest.json fallback (public repos only)
  const rawAttempt = await fetchWithTimeout(
    DEFAULT_GITHUB_MANIFEST_URL,
    {
      cache: 'no-store',
      headers: { Accept: 'application/json' },
    },
    timeoutMs,
    signal,
  );
  if (rawAttempt.aborted) {
    return { manifest: null, timedOut: false, aborted: true, error: null };
  }
  if (rawAttempt.timedOut) {
    sawTimeout = true;
  } else if (rawAttempt.response?.ok) {
    const text = await readResponseTextSafe(rawAttempt.response);
    const parsed = text ? parseManifestPayload(text) : null;
    if (parsed) {
      return { manifest: parsed, timedOut: false, aborted: false, error: null };
    }
  }

  // 3) GitHub Releases API fallback in case raw.githubusercontent.com is slow/blocked
  const releaseAttempt = await fetchWithTimeout(
    DEFAULT_GITHUB_RELEASES_API_URL,
    {
      cache: 'no-store',
      headers: { Accept: 'application/vnd.github+json' },
    },
    timeoutMs,
    signal,
  );
  if (releaseAttempt.aborted) {
    return { manifest: null, timedOut: false, aborted: true, error: null };
  }
  if (releaseAttempt.timedOut) {
    sawTimeout = true;
  } else if (releaseAttempt.response?.ok) {
    const text = await readResponseTextSafe(releaseAttempt.response);
    const parsed = text ? parseGitHubReleasePayload(text) : null;
    if (parsed) {
      return { manifest: parsed, timedOut: false, aborted: false, error: null };
    }
  }

  return {
    manifest: null,
    timedOut: sawTimeout,
    aborted: false,
    error: sawTimeout
      ? 'Version check timed out while contacting TRICK A4IF update server. Will retry automatically.'
      : 'Could not reach TRICK A4IF update server right now.',
  };
}

export async function fetchAppUpdateManifest(
  apiBase: string,
  signal?: AbortSignal,
  timeoutMs = DEFAULT_REQUEST_TIMEOUT_MS,
): Promise<AppUpdateManifest | null> {
  const result = await fetchManifestWithDiagnostics(apiBase, { signal, timeoutMs });
  return result.manifest;
}

export async function checkAppVersion(
  apiBase: string,
  options?: { trigger?: VersionCheckTrigger; signal?: AbortSignal; timeoutMs?: number },
): Promise<VersionCheckOutcome> {
  const checkedAtMs = Date.now();
  const trigger: VersionCheckTrigger = options?.trigger ?? 'manual';
  const diagnostics = await fetchManifestWithDiagnostics(apiBase, {
    signal: options?.signal,
    timeoutMs: options?.timeoutMs,
  });

  if (!diagnostics.manifest) {
    return {
      ok: false,
      isUpdateAvailable: false,
      manifest: null,
      checkedAtMs,
      trigger,
      timedOut: diagnostics.timedOut,
      aborted: diagnostics.aborted,
      error: diagnostics.error,
    };
  }

  const available = isNewerVersion(
    CURRENT_APP_VERSION,
    CURRENT_VERSION_CODE,
    diagnostics.manifest.version,
    diagnostics.manifest.versionCode,
  );
  saveLastUpdateCheckTime(checkedAtMs);
  saveCachedUpdateManifest(diagnostics.manifest);
  return {
    ok: true,
    isUpdateAvailable: available,
    manifest: diagnostics.manifest,
    checkedAtMs,
    trigger,
    timedOut: false,
    aborted: false,
    error: null,
  };
}

export function getLastUpdateCheckTime(): number {
  try {
    const raw = localStorage.getItem(LAST_CHECK_STORAGE_KEY);
    const parsed = raw ? Number.parseInt(raw, 10) : 0;
    return Number.isFinite(parsed) && parsed > 0 ? parsed : 0;
  } catch {
    return 0;
  }
}

export function saveLastUpdateCheckTime(timestampMs: number): void {
  try {
    localStorage.setItem(LAST_CHECK_STORAGE_KEY, String(Math.floor(timestampMs)));
  } catch {
    // ignore storage errors
  }
}

export function getCachedUpdateManifest(): AppUpdateManifest | null {
  try {
    const raw = localStorage.getItem(CACHED_MANIFEST_STORAGE_KEY);
    if (!raw || raw.length > MAX_MANIFEST_TEXT_BYTES) return null;
    return parseManifestPayload(raw);
  } catch {
    return null;
  }
}

export function saveCachedUpdateManifest(manifest: AppUpdateManifest | null): void {
  try {
    if (manifest) {
      localStorage.setItem(CACHED_MANIFEST_STORAGE_KEY, JSON.stringify(manifest));
    } else {
      localStorage.removeItem(CACHED_MANIFEST_STORAGE_KEY);
    }
  } catch {
    // ignore storage errors
  }
}

export function getDismissedUpdateVersion(): string | null {
  try {
    return localStorage.getItem(DISMISSED_VERSION_STORAGE_KEY) || null;
  } catch {
    return null;
  }
}

export function saveDismissedUpdateVersion(version: string | null): void {
  try {
    if (version) {
      localStorage.setItem(DISMISSED_VERSION_STORAGE_KEY, version);
    } else {
      localStorage.removeItem(DISMISSED_VERSION_STORAGE_KEY);
    }
  } catch {
    // ignore storage errors
  }
}

export function shouldRunBackgroundUpdateCheck(
  intervalMs = DEFAULT_UPDATE_CHECK_INTERVAL_MS,
  nowMs = Date.now(),
): boolean {
  const lastCheck = getLastUpdateCheckTime();
  if (!lastCheck) return true;
  return nowMs - lastCheck >= Math.max(MIN_UPDATE_CHECK_INTERVAL_MS, intervalMs);
}

export function getNextScheduledCheckDelayMs(
  intervalMs = DEFAULT_UPDATE_CHECK_INTERVAL_MS,
  nowMs = Date.now(),
): number {
  const safeInterval = Math.max(MIN_UPDATE_CHECK_INTERVAL_MS, intervalMs);
  const lastCheck = getLastUpdateCheckTime();
  if (!lastCheck) return safeInterval;
  const remaining = safeInterval - (nowMs - lastCheck);
  return remaining > MIN_UPDATE_CHECK_INTERVAL_MS ? remaining : safeInterval;
}

export function formatLastCheckedTime(timestampMs: number | null): string {
  if (!timestampMs || !Number.isFinite(timestampMs)) return 'Not checked yet';
  const diffSec = Math.max(0, Math.floor((Date.now() - timestampMs) / 1000));
  if (diffSec < 60) return 'Just now';
  const diffMin = Math.floor(diffSec / 60);
  if (diffMin < 60) return `${diffMin}m ago`;
  const diffHours = Math.floor(diffMin / 60);
  if (diffHours < 24) return `${diffHours}h ago`;
  const diffDays = Math.floor(diffHours / 24);
  return `${diffDays}d ago`;
}

export function detectPreferredInstallerPlatform(): 'android' | 'windows' | 'other' {
  if (typeof navigator === 'undefined') return 'other';
  const ua = navigator.userAgent || '';
  if (/android/i.test(ua)) return 'android';
  if (/windows/i.test(ua) || (typeof window !== 'undefined' && Boolean(window.venomElectron))) {
    return 'windows';
  }
  return 'other';
}

/**
 * Starts a background periodic version checker every 6 hours (and on cold start):
 * - Prefers a dedicated Web Worker (`versionCheckWorker.ts`) so network polling,
 *   timeout handling (`AbortSignal.timeout(5000)`), and manifest parsing run completely
 *   off the main thread without interrupting the user's playback session.
 * - Automatically falls back to a main-thread `setInterval` + `requestIdleCallback`
 *   scheduler if Web Workers are unavailable (e.g., restricted environments or SSR).
 * - Returns a cleanup function that terminates the worker and clears all timers/listeners.
 */
export function startPeriodicVersionCheck(options: PeriodicVersionCheckOptions): () => void {
  const intervalMs = Math.max(
    MIN_UPDATE_CHECK_INTERVAL_MS,
    options.intervalMs ?? DEFAULT_UPDATE_CHECK_INTERVAL_MS,
  );
  const startupDelayMs = Math.max(0, options.startupDelayMs ?? STARTUP_CHECK_DELAY_MS);
  const checkOnColdStart = options.checkOnColdStart ?? true;
  const timeoutMs = options.timeoutMs ?? DEFAULT_REQUEST_TIMEOUT_MS;
  const retryBackoffBaseMs = Math.max(
    MIN_UPDATE_CHECK_INTERVAL_MS,
    Math.min(intervalMs, options.retryBackoffBaseMs ?? DEFAULT_RETRY_BACKOFF_BASE_MS),
  );
  const preferWorker = options.useWorker ?? true;

  let disposed = false;
  let inFlight = false;
  let consecutiveFailures = 0;
  let startupTimer: ReturnType<typeof globalThis.setTimeout> | null = null;
  let idleHandle: number | null = null;
  let periodicInterval: ReturnType<typeof globalThis.setInterval> | null = null;
  let retryTimer: ReturnType<typeof globalThis.setTimeout> | null = null;
  let activeAbort: AbortController | null = null;
  let worker: Worker | null = null;
  let fallbackStarted = false;

  const deliverResult = (outcome: VersionCheckOutcome) => {
    if (disposed) return;
    if (outcome.ok && outcome.manifest) {
      saveLastUpdateCheckTime(outcome.checkedAtMs);
      saveCachedUpdateManifest(outcome.manifest);
    }
    try {
      options.onResult(outcome);
    } catch {
      // Never let a UI callback error break background scheduling
    }
  };

  const runWhenIdle = (task: () => void) => {
    if (disposed) return;
    const ric = (globalThis as unknown as {
      requestIdleCallback?: (cb: () => void, opts?: { timeout: number }) => number;
    }).requestIdleCallback;
    if (typeof ric === 'function') {
      idleHandle = ric(
        () => {
          idleHandle = null;
          if (!disposed) task();
        },
        { timeout: 4000 },
      );
    } else {
      task();
    }
  };

  const scheduleRetryBackoff = () => {
    if (disposed) return;
    if (retryTimer !== null) {
      globalThis.clearTimeout(retryTimer);
      retryTimer = null;
    }
    consecutiveFailures = Math.min(consecutiveFailures + 1, 6);
    const delayMs = Math.min(
      intervalMs,
      retryBackoffBaseMs * Math.pow(2, consecutiveFailures - 1),
    );
    retryTimer = globalThis.setTimeout(() => {
      retryTimer = null;
      triggerCheck('periodic', false);
    }, delayMs);
  };

  const runMainThreadCheck = async (trigger: VersionCheckTrigger, force = false) => {
    if (disposed || inFlight) return;
    if (typeof navigator !== 'undefined' && navigator.onLine === false) {
      scheduleRetryBackoff();
      return;
    }
    if (
      !force &&
      typeof document !== 'undefined' &&
      document.visibilityState === 'hidden'
    ) {
      return;
    }

    inFlight = true;
    const controller = new AbortController();
    activeAbort = controller;
    try {
      const outcome = await checkAppVersion(options.apiBase, {
        trigger,
        signal: controller.signal,
        timeoutMs,
      });
      if (!disposed && !controller.signal.aborted && !outcome.aborted) {
        if (outcome.ok) {
          consecutiveFailures = 0;
        } else {
          scheduleRetryBackoff();
        }
        deliverResult(outcome);
      }
    } catch {
      if (!disposed && !controller.signal.aborted) {
        scheduleRetryBackoff();
        deliverResult({
          ok: false,
          isUpdateAvailable: false,
          manifest: null,
          checkedAtMs: Date.now(),
          trigger,
          timedOut: false,
          aborted: false,
          error: 'Unexpected error while checking for updates.',
        });
      }
    } finally {
      if (activeAbort === controller) {
        activeAbort = null;
      }
      inFlight = false;
    }
  };

  const startMainThreadFallback = () => {
    if (disposed || fallbackStarted) return;
    fallbackStarted = true;
    if (checkOnColdStart || shouldRunBackgroundUpdateCheck(intervalMs)) {
      startupTimer = globalThis.setTimeout(() => {
        startupTimer = null;
        runWhenIdle(() => {
          void runMainThreadCheck('cold-start', true);
        });
      }, startupDelayMs);
    }
    periodicInterval = globalThis.setInterval(() => {
      void runMainThreadCheck('periodic', false);
    }, intervalMs);
  };

  const triggerCheck = (trigger: VersionCheckTrigger, force: boolean) => {
    if (disposed) return;
    if (worker) {
      worker.postMessage({ type: 'CHECK_NOW', trigger });
    } else {
      void runMainThreadCheck(trigger, force);
    }
  };

  // Hydrate immediately if a cached newer manifest was already discovered previously
  const cachedManifest = getCachedUpdateManifest();
  if (
    cachedManifest &&
    isNewerVersion(
      CURRENT_APP_VERSION,
      CURRENT_VERSION_CODE,
      cachedManifest.version,
      cachedManifest.versionCode,
    )
  ) {
    deliverResult({
      ok: true,
      isUpdateAvailable: true,
      manifest: cachedManifest,
      checkedAtMs: getLastUpdateCheckTime() || Date.now(),
      trigger: 'cold-start',
      timedOut: false,
      aborted: false,
      error: null,
    });
  }

  // Prefer dedicated Web Worker for 6-hour background polling; fall back cleanly to setInterval
  const canSpawnWorker =
    preferWorker &&
    typeof Worker === 'function' &&
    typeof window !== 'undefined' &&
    window.location?.protocol !== 'file:';

  if (canSpawnWorker) {
    try {
      const resolvedApiBase =
        options.apiBase || (typeof window !== 'undefined' ? window.location.origin : '');
      const w = new Worker(new URL('./versionCheckWorker.ts', import.meta.url), {
        type: 'module',
      });
      worker = w;
      w.onmessage = (event: MessageEvent<{ type?: string; outcome?: VersionCheckOutcome }>) => {
        if (disposed || event.data?.type !== 'RESULT' || !event.data.outcome) return;
        const outcome = event.data.outcome;
        if (outcome.ok) {
          consecutiveFailures = 0;
        } else {
          scheduleRetryBackoff();
        }
        deliverResult(outcome);
      };
      w.onerror = () => {
        if (worker === w) {
          worker = null;
          w.terminate();
        }
        startMainThreadFallback();
      };
      w.postMessage({
        type: 'START',
        apiBase: resolvedApiBase,
        publicApiBase: DEFAULT_PUBLIC_API_BASE,
        intervalMs,
        startupDelayMs,
        timeoutMs,
        checkOnColdStart: checkOnColdStart || shouldRunBackgroundUpdateCheck(intervalMs),
        currentVersion: CURRENT_APP_VERSION,
        currentVersionCode: CURRENT_VERSION_CODE,
        manifestUrl: DEFAULT_GITHUB_MANIFEST_URL,
        releasesApiUrl: DEFAULT_GITHUB_RELEASES_API_URL,
        releasesPageUrl: DEFAULT_RELEASES_PAGE_URL,
        defaultApkUrl: DEFAULT_APK_DOWNLOAD_URL,
        defaultExeUrl: DEFAULT_EXE_DOWNLOAD_URL,
        defaultExePortableUrl: DEFAULT_EXE_PORTABLE_URL,
      });
    } catch {
      worker = null;
      startMainThreadFallback();
    }
  } else {
    startMainThreadFallback();
  }

  const checkIfDue = () => {
    if (shouldRunBackgroundUpdateCheck(intervalMs)) {
      triggerCheck('periodic', false);
    }
  };

  const handleVisibilityChange = () => {
    if (document.visibilityState === 'visible') {
      checkIfDue();
    }
  };

  const handleWindowFocus = () => {
    checkIfDue();
  };

  const handleOnline = () => {
    consecutiveFailures = 0;
    const elapsed = Date.now() - getLastUpdateCheckTime();
    if (elapsed >= MIN_UPDATE_CHECK_INTERVAL_MS) {
      triggerCheck('periodic', false);
    }
  };

  const handleStorageSync = (event: StorageEvent) => {
    if (disposed) return;
    if (
      event.key === CACHED_MANIFEST_STORAGE_KEY ||
      event.key === DISMISSED_VERSION_STORAGE_KEY
    ) {
      const syncedManifest = getCachedUpdateManifest();
      if (!syncedManifest) return;
      const available = isNewerVersion(
        CURRENT_APP_VERSION,
        CURRENT_VERSION_CODE,
        syncedManifest.version,
        syncedManifest.versionCode,
      );
      deliverResult({
        ok: true,
        isUpdateAvailable: available,
        manifest: syncedManifest,
        checkedAtMs: getLastUpdateCheckTime() || Date.now(),
        trigger: 'periodic',
        timedOut: false,
        aborted: false,
        error: null,
      });
    }
  };

  if (typeof document !== 'undefined') {
    document.addEventListener('visibilitychange', handleVisibilityChange);
  }
  if (typeof window !== 'undefined') {
    window.addEventListener('focus', handleWindowFocus);
    window.addEventListener('online', handleOnline);
    window.addEventListener('storage', handleStorageSync);
  }

  return () => {
    disposed = true;
    activeAbort?.abort();
    activeAbort = null;
    if (worker) {
      try {
        worker.postMessage({ type: 'STOP' });
      } catch {
        // ignore
      }
      worker.terminate();
      worker = null;
    }
    if (startupTimer !== null) {
      globalThis.clearTimeout(startupTimer);
      startupTimer = null;
    }
    if (idleHandle !== null) {
      const cic = (globalThis as unknown as { cancelIdleCallback?: (id: number) => void })
        .cancelIdleCallback;
      cic?.(idleHandle);
      idleHandle = null;
    }
    if (periodicInterval !== null) {
      globalThis.clearInterval(periodicInterval);
      periodicInterval = null;
    }
    if (retryTimer !== null) {
      globalThis.clearTimeout(retryTimer);
      retryTimer = null;
    }
    if (typeof document !== 'undefined') {
      document.removeEventListener('visibilitychange', handleVisibilityChange);
    }
    if (typeof window !== 'undefined') {
      window.removeEventListener('focus', handleWindowFocus);
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('storage', handleStorageSync);
    }
  };
}

export type InstallerPlatformType = 'apk' | 'exe' | 'exe-portable';

const INSTALLER_FILENAMES: Record<InstallerPlatformType, string> = {
  apk: 'TRICK-A4IF-TUBE-Android.apk',
  exe: 'TRICK-A4IF-TUBE-Setup.exe',
  'exe-portable': 'TRICK-A4IF-TUBE-Portable.exe',
};

export interface BuildAvailabilityInfo {
  ok: boolean;
  available: boolean;
  busy: boolean;
  status: 'available' | 'busy' | 'unavailable';
  statusCode: number;
  type: InstallerPlatformType;
  filename: string;
  contentLength: number | null;
  signedRef: string | null;
  proxyPath: string;
  resolvedApiBase?: string;
  error: string | null;
}

export interface InstallerDownloadProgress {
  stage: 'verifying' | 'downloading' | 'saving';
  filename: string;
  percent: number | null;
  receivedBytes: number;
  totalBytes: number;
  chunkIndex: number;
  totalChunks: number;
  speedBytesPerSec: number;
}

export interface InstallerDownloadOptions {
  preverifiedAvailability?: BuildAvailabilityInfo | null;
  onProgress?: (progress: InstallerDownloadProgress) => void;
}

export interface InstallerDownloadOutcome {
  ok: boolean;
  started: boolean;
  status?: 'available' | 'busy' | 'unavailable';
  filename?: string;
  sizeBytes?: number;
  error?: string;
}

export function isHiddenUpstreamHostUrl(rawUrl: string | null | undefined): boolean {
  if (!rawUrl || typeof rawUrl !== 'string') return false;
  try {
    const parsed = new URL(rawUrl.trim());
    const host = parsed.hostname.toLowerCase();
    return (
      host === 'github.com' ||
      host.endsWith('.github.com') ||
      host === 'githubusercontent.com' ||
      host.endsWith('.githubusercontent.com')
    );
  } catch {
    return false;
  }
}

export function inferInstallerPlatform(rawUrl: string | null | undefined): InstallerPlatformType {
  const lower = String(rawUrl || '').toLowerCase();
  if (
    lower.includes('exe-portable') ||
    lower.includes('exe_portable') ||
    (lower.includes('portable') && (lower.endsWith('.exe') || lower.includes('exe')))
  ) {
    return 'exe-portable';
  }
  if (
    lower.endsWith('.exe') ||
    lower.includes('type=exe') ||
    lower.includes('/api/download/exe') ||
    lower.includes('installer:exe') ||
    lower.includes('installer%3aexe')
  ) {
    return 'exe';
  }
  return 'apk';
}

function resolveApiOrigin(apiBase: string): string {
  const trimmed = (apiBase || '').trim().replace(/\/+$/, '');
  if (trimmed && /^https?:\/\//i.test(trimmed)) return trimmed;
  if (typeof window !== 'undefined' && /^https?:\/\//i.test(window.location.origin)) {
    return window.location.origin.replace(/\/+$/, '');
  }
  return '';
}

function hasValidInstallerBinaryMagic(platform: InstallerPlatformType, buf: Uint8Array): boolean {
  if (buf.byteLength < 2) return false;
  if (platform === 'apk') {
    return buf[0] === 0x50 && buf[1] === 0x4b; // PK
  }
  return buf[0] === 0x4d && buf[1] === 0x5a; // MZ
}

function triggerBlobAnchorDownload(blob: Blob, filename: string): boolean {
  if (typeof document === 'undefined') return false;
  const blobUrl = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = blobUrl;
  a.download = filename;
  a.style.display = 'none';
  document.body.appendChild(a);
  a.click();
  window.setTimeout(() => {
    a.remove();
    URL.revokeObjectURL(blobUrl);
  }, 4000);
  return true;
}

export async function checkBuildAvailability(
  apiBase: string,
  platform: InstallerPlatformType,
): Promise<BuildAvailabilityInfo> {
  const fallbackName = INSTALLER_FILENAMES[platform] || INSTALLER_FILENAMES.apk;
  const fallbackProxyPath = `/api/download/proxy?url=${encodeURIComponent(`installer:${platform}`)}`;

  // Electron desktop parity: delegate build probe directly to native Electron handler
  if (typeof window !== 'undefined' && window.venomElectron?.probeInstaller) {
    try {
      const electronRes = await window.venomElectron.probeInstaller({
        apiBaseUrl: apiBase || window.venomElectron.apiBaseUrl,
        type: platform,
      });
      if (electronRes && typeof electronRes === 'object') {
        return electronRes;
      }
    } catch {
      // fall through to HTTP probe against local/web origin
    }
  }

  const resolvedBase = resolveApiOrigin(apiBase);
  if (!resolvedBase) {
    return {
      ok: true,
      available: false,
      busy: false,
      status: 'unavailable',
      statusCode: 0,
      type: platform,
      filename: fallbackName,
      contentLength: null,
      signedRef: null,
      proxyPath: fallbackProxyPath,
      error: 'Build Unavailable — installer server origin is unavailable.',
    };
  }

  const probeSingleOrigin = async (origin: string): Promise<BuildAvailabilityInfo> => {
    const controller = new AbortController();
    const timer = window.setTimeout(() => controller.abort(), 10_000);
    try {
      const qs = new URLSearchParams({ probe: '1', type: platform });
      const res = await fetch(`${origin}/api/download?${qs.toString()}`, {
        method: 'GET',
        signal: controller.signal,
      });
      const data = (await res.json().catch(() => null)) as Partial<BuildAvailabilityInfo> | null;
      if (res.ok && data) {
        const available = Boolean(data.available);
        const busy = Boolean(data.busy || data.status === 'busy');
        return {
          ok: true,
          available,
          busy,
          status: available ? 'available' : busy ? 'busy' : 'unavailable',
          statusCode: Number(data.statusCode || res.status || 200),
          type: platform,
          filename: String(data.filename || fallbackName),
          contentLength: Number(data.contentLength || 0) || null,
          signedRef: typeof data.signedRef === 'string' ? data.signedRef : null,
          proxyPath:
            typeof data.proxyPath === 'string' && data.proxyPath.startsWith('/api/download/')
              ? data.proxyPath
              : fallbackProxyPath,
          resolvedApiBase: origin,
          error: available
            ? null
            : String(
                data.error ||
                  (busy
                    ? 'Service Busy — build server is temporarily overloaded. Please try again in a moment.'
                    : 'Build Unavailable — official installer package is still being built or not yet published.'),
              ),
        };
      }

      const busy = res.status === 429 || res.status === 502 || res.status === 503 || res.status === 504;
      return {
        ok: true,
        available: false,
        busy,
        status: busy ? 'busy' : 'unavailable',
        statusCode: res.status,
        type: platform,
        filename: fallbackName,
        contentLength: null,
        signedRef: null,
        proxyPath: fallbackProxyPath,
        resolvedApiBase: origin,
        error: busy
          ? 'Service Busy — build server is temporarily overloaded. Please try again in a moment.'
          : 'Build Unavailable — official installer package is temporarily unavailable.',
      };
    } catch (err) {
      const busy = err instanceof DOMException && err.name === 'AbortError';
      return {
        ok: true,
        available: false,
        busy,
        status: busy ? 'busy' : 'unavailable',
        statusCode: busy ? 504 : 0,
        type: platform,
        filename: fallbackName,
        contentLength: null,
        signedRef: null,
        proxyPath: fallbackProxyPath,
        resolvedApiBase: origin,
        error: busy
          ? 'Service Busy — build check timed out. Please try again shortly.'
          : 'Build Unavailable — could not reach installer server.',
      };
    } finally {
      window.clearTimeout(timer);
    }
  };

  const primaryResult = await probeSingleOrigin(resolvedBase);
  if (
    !primaryResult.available &&
    !primaryResult.busy &&
    isLocalLoopbackOrigin(resolvedBase) &&
    resolvedBase.toLowerCase() !== DEFAULT_PUBLIC_API_BASE.toLowerCase()
  ) {
    const publicResult = await probeSingleOrigin(DEFAULT_PUBLIC_API_BASE);
    if (publicResult.available) {
      return publicResult;
    }
  }
  return primaryResult;
}

export async function probeAndDownloadInstaller(
  apiBase: string,
  rawUrl: string | null | undefined,
  options: InstallerDownloadOptions = {},
): Promise<InstallerDownloadOutcome> {
  if (typeof document === 'undefined') {
    return { ok: false, started: false, status: 'unavailable', error: 'Browser document unavailable.' };
  }

  const platform = inferInstallerPlatform(rawUrl);
  const fallbackName = INSTALLER_FILENAMES[platform] || INSTALLER_FILENAMES.apk;
  const onProgress = options.onProgress;

  // Electron desktop parity: use native IPC handler with signed proxy, magic checks & live progress
  if (typeof window !== 'undefined' && window.venomElectron?.probeAndDownloadInstaller) {
    const downloadId = `inst_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
    const unsubscribe = window.venomElectron.onDownloadProgress
      ? window.venomElectron.onDownloadProgress((evt) => {
          if (evt.downloadId !== downloadId) return;
          onProgress?.({
            stage: evt.stage,
            filename: evt.filename || fallbackName,
            percent: evt.percent,
            receivedBytes: evt.receivedBytes,
            totalBytes: evt.totalBytes,
            chunkIndex: evt.chunkIndex,
            totalChunks: evt.totalChunks,
            speedBytesPerSec: evt.speedBytesPerSec,
          });
        })
      : () => {};
    try {
      const electronOutcome = await window.venomElectron.probeAndDownloadInstaller({
        downloadId,
        apiBaseUrl: apiBase || window.venomElectron.apiBaseUrl,
        type: platform,
        rawUrl: rawUrl || undefined,
        preverifiedAvailability: (options.preverifiedAvailability as unknown as Record<string, unknown>) || null,
        revealInFolder: true,
      });
      return {
        ok: Boolean(electronOutcome.ok),
        started: Boolean(electronOutcome.started),
        status: electronOutcome.status,
        filename: electronOutcome.filename || fallbackName,
        sizeBytes: electronOutcome.sizeBytes || 0,
        error: electronOutcome.error || undefined,
      };
    } catch (err) {
      return {
        ok: false,
        started: false,
        status: 'unavailable',
        filename: fallbackName,
        error: err instanceof Error ? err.message : 'Desktop installer download failed.',
      };
    } finally {
      unsubscribe();
    }
  }

  const resolvedBase = resolveApiOrigin(apiBase);
  if (!resolvedBase) {
    return {
      ok: false,
      started: false,
      status: 'unavailable',
      filename: fallbackName,
      error: 'Build Unavailable — internal download proxy is unavailable.',
    };
  }

  let availability = options.preverifiedAvailability || null;
  if (!availability || !availability.available || !availability.proxyPath) {
    onProgress?.({
      stage: 'verifying',
      filename: fallbackName,
      percent: null,
      receivedBytes: 0,
      totalBytes: 0,
      chunkIndex: 0,
      totalChunks: 0,
      speedBytesPerSec: 0,
    });
    availability = await checkBuildAvailability(resolvedBase, platform);
  }

  if (!availability.available) {
    return {
      ok: false,
      started: false,
      status: availability.busy ? 'busy' : 'unavailable',
      filename: availability.filename || fallbackName,
      error:
        availability.error ||
        (availability.busy
          ? 'Service Busy — build server is temporarily overloaded. Please try again in a moment.'
          : 'Build Unavailable — official installer package is not ready yet.'),
    };
  }

  const targetFilename = availability.filename || fallbackName;
  const downloadOrigin = availability.resolvedApiBase || resolvedBase;
  const proxyUrl = `${downloadOrigin}${availability.proxyPath}`;
  const startedAt = Date.now();
  const controller = new AbortController();
  const timer = window.setTimeout(() => controller.abort(), 90_000);

  try {
    const res = await fetch(proxyUrl, {
      method: 'GET',
      signal: controller.signal,
    });

    if (!res.ok) {
      const errJson = (await res.json().catch(() => null)) as { error?: string; busy?: boolean } | null;
      const busy =
        res.status === 429 ||
        res.status === 502 ||
        res.status === 503 ||
        res.status === 504 ||
        Boolean(errJson?.busy);
      return {
        ok: false,
        started: false,
        status: busy ? 'busy' : 'unavailable',
        filename: targetFilename,
        error:
          errJson?.error ||
          (busy
            ? 'Service Busy — installer proxy is temporarily overloaded.'
            : 'Build Unavailable — installer package is temporarily unavailable.'),
      };
    }

    const ct = String(res.headers.get('content-type') || '').toLowerCase();
    if (ct.includes('text/html') || ct.includes('application/json') || ct.includes('text/plain')) {
      return {
        ok: false,
        started: false,
        status: 'unavailable',
        filename: targetFilename,
        error: 'Build Unavailable — proxy returned an invalid installer payload.',
      };
    }

    const totalBytes =
      Number(res.headers.get('content-length') || 0) || Number(availability.contentLength || 0) || 0;
    const chunks: Uint8Array[] = [];
    let receivedBytes = 0;
    let chunkIndex = 0;
    let magicVerified = false;
    let lastReportMs = 0;

    if (res.body && typeof res.body.getReader === 'function') {
      const reader = res.body.getReader();
      try {
        while (true) {
          const { done, value } = await reader.read();
          if (done) break;
          if (!value || value.byteLength === 0) continue;
          if (!magicVerified) {
            if (!hasValidInstallerBinaryMagic(platform, value)) {
              try {
                await reader.cancel();
              } catch {
                // ignore
              }
              return {
                ok: false,
                started: false,
                status: 'unavailable',
                filename: targetFilename,
                error: 'Build Unavailable — installer package failed binary integrity verification.',
              };
            }
            magicVerified = true;
          }
          chunks.push(value);
          receivedBytes += value.byteLength;
          chunkIndex += 1;
          const now = Date.now();
          if (now - lastReportMs >= 140 || (totalBytes > 0 && receivedBytes >= totalBytes)) {
            lastReportMs = now;
            const elapsedSec = Math.max(0.15, (now - startedAt) / 1000);
            const percent =
              totalBytes > 0
                ? Math.min(99, Math.max(1, Math.round((receivedBytes / totalBytes) * 100)))
                : null;
            onProgress?.({
              stage: 'downloading',
              filename: targetFilename,
              percent,
              receivedBytes,
              totalBytes,
              chunkIndex,
              totalChunks: totalBytes > 0 ? Math.max(chunkIndex, Math.ceil(totalBytes / 65536)) : chunkIndex,
              speedBytesPerSec: Math.round(receivedBytes / elapsedSec),
            });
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
      const buf = new Uint8Array(ab);
      if (!hasValidInstallerBinaryMagic(platform, buf)) {
        return {
          ok: false,
          started: false,
          status: 'unavailable',
          filename: targetFilename,
          error: 'Build Unavailable — installer package failed binary integrity verification.',
        };
      }
      magicVerified = true;
      chunks.push(buf);
      receivedBytes = buf.byteLength;
      chunkIndex = 1;
    }

    if (!magicVerified || receivedBytes < 64) {
      return {
        ok: false,
        started: false,
        status: 'unavailable',
        filename: targetFilename,
        error: 'Build Unavailable — installer transfer was incomplete.',
      };
    }

    onProgress?.({
      stage: 'saving',
      filename: targetFilename,
      percent: 100,
      receivedBytes,
      totalBytes: receivedBytes,
      chunkIndex,
      totalChunks: Math.max(1, chunkIndex),
      speedBytesPerSec: Math.round(receivedBytes / Math.max(0.15, (Date.now() - startedAt) / 1000)),
    });

    const blob = new Blob(chunks as unknown as BlobPart[], {
      type: platform === 'apk' ? 'application/vnd.android.package-archive' : 'application/octet-stream',
    });
    const started = triggerBlobAnchorDownload(blob, targetFilename);
    return {
      ok: started,
      started,
      status: 'available',
      filename: targetFilename,
      sizeBytes: receivedBytes,
    };
  } catch (err) {
    const busy = err instanceof DOMException && err.name === 'AbortError';
    return {
      ok: false,
      started: false,
      status: busy ? 'busy' : 'unavailable',
      filename: targetFilename,
      error: busy
        ? 'Service Busy — installer download timed out. Please try again.'
        : 'Build Unavailable — installer download failed. Please try again shortly.',
    };
  } finally {
    window.clearTimeout(timer);
  }
}

export function triggerDirectInstallerDownload(
  apiBase: string,
  platform: InstallerPlatformType,
): boolean {
  void probeAndDownloadInstaller(apiBase, platform === 'apk' ? 'app.apk' : 'app.exe');
  return true;
}

export function openTrustedReleaseDownload(
  rawUrl: string | null | undefined,
  apiBase = '',
): boolean {
  void probeAndDownloadInstaller(apiBase, rawUrl);
  return true;
}

