/// <reference lib="webworker" />

import type { AppUpdateManifest } from '../types';

interface WorkerStartMessage {
  type: 'START';
  apiBase: string;
  publicApiBase?: string;
  intervalMs: number;
  startupDelayMs: number;
  timeoutMs: number;
  checkOnColdStart: boolean;
  currentVersion: string;
  currentVersionCode: number;
  manifestUrl: string;
  releasesApiUrl: string;
  releasesPageUrl: string;
  defaultApkUrl: string;
  defaultExeUrl: string;
  defaultExePortableUrl: string;
}

interface WorkerCheckNowMessage {
  type: 'CHECK_NOW';
  trigger: 'cold-start' | 'periodic' | 'manual';
}

interface WorkerStopMessage {
  type: 'STOP';
}

type IncomingWorkerMessage = WorkerStartMessage | WorkerCheckNowMessage | WorkerStopMessage;

const DEFAULT_PUBLIC_API_BASE = '';

const TRUSTED_GITHUB_HOSTS = new Set([
  'github.com',
  'raw.githubusercontent.com',
  'objects.githubusercontent.com',
  'release-assets.githubusercontent.com',
]);

const TRUSTED_PROXY_HOSTS = new Set<string>([]);

const VERSION_EXTRACT_REGEX = /^[vV]?(\d+(?:\.\d+){1,3})(?:[-+][0-9A-Za-z.-]+)?$/;
const MAX_MANIFEST_BYTES = 131072;

let config: WorkerStartMessage | null = null;
let startupTimer: ReturnType<typeof setTimeout> | null = null;
let intervalTimer: ReturnType<typeof setInterval> | null = null;
let inFlight = false;
let activeAbort: AbortController | null = null;

function isPlainObject(v: unknown): v is Record<string, unknown> {
  return typeof v === 'object' && v !== null && !Array.isArray(v);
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

function sanitizeGitHubUrl(rawUrl: unknown): string | null {
  if (typeof rawUrl !== 'string') return null;
  const trimmed = rawUrl.trim();
  if (!trimmed || trimmed.length > 512) return null;
  if (/[\u0000-\u001f\u007f]/.test(trimmed)) return null;
  if (trimmed.startsWith('/api/download/')) {
    return !trimmed.startsWith('//') && !trimmed.includes('..') ? trimmed : null;
  }
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:') return null;
    if (parsed.username || parsed.password) return null;
    const host = parsed.hostname.toLowerCase();
    if (TRUSTED_GITHUB_HOSTS.has(host)) {
      return parsed.pathname.length > 1 ? trimmed : null;
    }
    if (
      (TRUSTED_PROXY_HOSTS.has(host) ||
        host.endsWith('.workers.dev') ||
        host.endsWith('.pages.dev')) &&
      parsed.pathname.startsWith('/api/download/')
    ) {
      return trimmed;
    }
    return null;
  } catch {
    return null;
  }
}

function extractCleanVersion(raw: unknown): string | null {
  if (typeof raw !== 'string' && typeof raw !== 'number') return null;
  const cleaned = String(raw).trim().slice(0, 32);
  if (!cleaned || !VERSION_EXTRACT_REGEX.test(cleaned)) return null;
  return cleaned.replace(/^[vV]/, '');
}

function parseBooleanFlag(raw: unknown): boolean {
  if (typeof raw === 'boolean') return raw;
  if (typeof raw === 'number') return raw === 1;
  if (typeof raw === 'string') {
    const n = raw.trim().toLowerCase();
    return n === 'true' || n === '1' || n === 'yes';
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
      .map((l) => l.replace(/^[-*•]\s*/, '').trim().slice(0, 200))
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

function isNewerVersion(
  currentVersion: string,
  currentVersionCode: number,
  latestVersion: string,
  latestVersionCode: number,
): boolean {
  const pa = parseSemverParts(latestVersion);
  const pb = parseSemverParts(currentVersion);
  const len = Math.max(pa.length, pb.length);
  for (let i = 0; i < len; i++) {
    const va = pa[i] ?? 0;
    const vb = pb[i] ?? 0;
    if (va !== vb) return va > vb;
  }
  return latestVersionCode > currentVersionCode;
}

function normalizeManifest(raw: Record<string, unknown>, cfg: WorkerStartMessage): AppUpdateManifest | null {
  const version =
    extractCleanVersion(raw.version) ||
    extractCleanVersion(raw.latestVersion) ||
    extractCleanVersion(raw.latest_version) ||
    extractCleanVersion(raw.tag_name);
  if (!version) return null;

  const parsedCode = Number.parseInt(String(raw.versionCode ?? raw.version_code ?? 1), 10);
  const versionCode = Number.isFinite(parsedCode) && parsedCode >= 0 ? parsedCode : 1;

  return {
    appName: String(raw.appName ?? raw.app_name ?? 'TRICK A4IF TUBE').trim().slice(0, 48) || 'TRICK A4IF TUBE',
    version,
    versionCode,
    releaseDate: String(raw.releaseDate ?? raw.release_date ?? raw.published_at ?? '').trim().slice(0, 32),
    mandatory: parseBooleanFlag(raw.mandatory ?? raw.forceUpdate ?? raw.force_update),
    releaseNotes: parseReleaseNotes(raw.releaseNotes ?? raw.release_notes ?? raw.changelog ?? raw.notes),
    apkUrl: sanitizeGitHubUrl(raw.apkUrl ?? raw.apk_url) || cfg.defaultApkUrl,
    exeUrl: sanitizeGitHubUrl(raw.exeUrl ?? raw.exe_url) || cfg.defaultExeUrl,
    exePortableUrl: sanitizeGitHubUrl(raw.exePortableUrl ?? raw.exe_portable_url) || cfg.defaultExePortableUrl,
    releasesPageUrl: sanitizeGitHubUrl(raw.releasesPageUrl ?? raw.releases_page_url ?? raw.html_url) || cfg.releasesPageUrl,
  };
}

function parseManifestText(text: string, cfg: WorkerStartMessage): AppUpdateManifest | null {
  try {
    if (!text || text.length > MAX_MANIFEST_BYTES) return null;
    const cleaned = text.replace(/^\uFEFF/, '').trim();
    if (!cleaned.startsWith('{')) return null;
    const parsed: unknown = JSON.parse(cleaned);
    if (!isPlainObject(parsed)) return null;
    if (isPlainObject(parsed.manifest)) return normalizeManifest(parsed.manifest, cfg);
    return normalizeManifest(parsed, cfg);
  } catch {
    return null;
  }
}

function parseReleaseText(text: string, cfg: WorkerStartMessage): AppUpdateManifest | null {
  try {
    if (!text || text.length > MAX_MANIFEST_BYTES) return null;
    const cleaned = text.replace(/^\uFEFF/, '').trim();
    if (!cleaned.startsWith('{')) return null;
    const parsed: unknown = JSON.parse(cleaned);
    if (!isPlainObject(parsed)) return null;
    const tag = String(parsed.tag_name ?? '');
    const title = String(parsed.name ?? '');
    const match = tag.match(/[vV]?(\d+\.\d+(?:\.\d+)?)/) || title.match(/[vV]?(\d+\.\d+(?:\.\d+)?)/);
    if (!match) return null;

    const assets = Array.isArray(parsed.assets) ? parsed.assets : [];
    let apkUrl: string | null = null;
    let exeUrl: string | null = null;
    let exePortableUrl: string | null = null;
    for (const asset of assets) {
      if (!isPlainObject(asset)) continue;
      const name = String(asset.name ?? '');
      const url = sanitizeGitHubUrl(asset.browser_download_url);
      if (!url) continue;
      if (/\.apk$/i.test(name) && !apkUrl) apkUrl = url;
      else if (/\.exe$/i.test(name) && /setup|installer/i.test(name) && !exeUrl) exeUrl = url;
      else if (/\.exe$/i.test(name) && !exePortableUrl) exePortableUrl = url;
    }
    if (!exeUrl) exeUrl = exePortableUrl;

    return {
      appName: 'TRICK A4IF TUBE',
      version: match[1],
      versionCode: 1,
      releaseDate: String(parsed.published_at ?? '').slice(0, 10),
      mandatory: false,
      releaseNotes: parseReleaseNotes(parsed.body),
      apkUrl: apkUrl || cfg.defaultApkUrl,
      exeUrl: exeUrl || cfg.defaultExeUrl,
      exePortableUrl: exePortableUrl || cfg.defaultExePortableUrl,
      releasesPageUrl: sanitizeGitHubUrl(parsed.html_url) || cfg.releasesPageUrl,
    };
  } catch {
    return null;
  }
}

async function fetchWithAbortTimeout(
  url: string,
  headers: Record<string, string>,
  timeoutMs: number,
  externalSignal: AbortSignal,
): Promise<{ response: Response | null; timedOut: boolean; aborted: boolean }> {
  const safeTimeout = Math.max(500, timeoutMs);
  if (typeof AbortSignal !== 'undefined' && typeof AbortSignal.timeout === 'function') {
    const timeoutSignal = AbortSignal.timeout(safeTimeout);
    const anyFn = (AbortSignal as unknown as { any?: (signals: AbortSignal[]) => AbortSignal }).any;
    let signal: AbortSignal;
    let fallbackCtrl: AbortController | null = null;
    let onExtAbort: (() => void) | null = null;
    let onTimeoutAbort: (() => void) | null = null;

    if (typeof anyFn === 'function') {
      signal = anyFn([externalSignal, timeoutSignal]);
    } else {
      fallbackCtrl = new AbortController();
      onExtAbort = () => fallbackCtrl?.abort(externalSignal.reason);
      onTimeoutAbort = () => fallbackCtrl?.abort(timeoutSignal.reason);
      externalSignal.addEventListener('abort', onExtAbort, { once: true });
      timeoutSignal.addEventListener('abort', onTimeoutAbort, { once: true });
      signal = fallbackCtrl.signal;
    }

    try {
      const response = await fetch(url, { cache: 'no-store', headers, signal });
      return { response, timedOut: false, aborted: false };
    } catch (err) {
      const aborted = externalSignal.aborted;
      const timedOut =
        !aborted &&
        (timeoutSignal.aborted ||
          (err instanceof DOMException && err.name === 'TimeoutError') ||
          (err instanceof Error && err.name === 'TimeoutError'));
      return { response: null, timedOut, aborted };
    } finally {
      if (onExtAbort) externalSignal.removeEventListener('abort', onExtAbort);
      if (onTimeoutAbort) timeoutSignal.removeEventListener('abort', onTimeoutAbort);
    }
  }

  const ctrl = new AbortController();
  let didTimeout = false;
  const onExt = () => ctrl.abort();
  externalSignal.addEventListener('abort', onExt, { once: true });
  const timer = setTimeout(() => {
    didTimeout = true;
    ctrl.abort();
  }, safeTimeout);
  try {
    const response = await fetch(url, { cache: 'no-store', headers, signal: ctrl.signal });
    return { response, timedOut: false, aborted: false };
  } catch {
    return { response: null, timedOut: didTimeout && !externalSignal.aborted, aborted: externalSignal.aborted };
  } finally {
    clearTimeout(timer);
    externalSignal.removeEventListener('abort', onExt);
  }
}

async function executeCheck(trigger: 'cold-start' | 'periodic' | 'manual') {
  if (!config || inFlight) return;
  if (typeof navigator !== 'undefined' && navigator.onLine === false) return;

  inFlight = true;
  const controller = new AbortController();
  activeAbort = controller;
  const cfg = config;
  const checkedAtMs = Date.now();
  let sawTimeout = false;
  let manifest: AppUpdateManifest | null = null;

  try {
    const workerOrigin =
      typeof self !== 'undefined' &&
      self.location?.origin &&
      /^https?:\/\//i.test(self.location.origin)
        ? self.location.origin.replace(/\/+$/, '')
        : '';
    const trimmedBase = (cfg.apiBase || workerOrigin).replace(/\/+$/, '');
    const publicBase = (cfg.publicApiBase || DEFAULT_PUBLIC_API_BASE).replace(/\/+$/, '');
    const attempts: Array<{ url: string; headers: Record<string, string>; isReleaseApi?: boolean }> = [];
    const seenUrls = new Set<string>();
    const addAttempt = (url: string, headers: Record<string, string>, isReleaseApi = false) => {
      if (!url || seenUrls.has(url)) return;
      seenUrls.add(url);
      attempts.push({ url, headers, isReleaseApi });
    };

    const hasPrimaryHttp = /^https?:\/\//i.test(trimmedBase);
    if (hasPrimaryHttp && isLocalLoopbackOrigin(trimmedBase)) {
      // Packaged Electron runs on 127.0.0.1 without GITHUB_TOKEN; prefer deployed Cloudflare Worker proxy first.
      if (/^https?:\/\//i.test(publicBase)) {
        addAttempt(`${publicBase}/api/yt?action=version`, { Accept: 'application/json' });
      }
      addAttempt(`${trimmedBase}/api/yt?action=version`, { Accept: 'application/json' });
    } else {
      if (hasPrimaryHttp) {
        addAttempt(`${trimmedBase}/api/yt?action=version`, { Accept: 'application/json' });
      }
      if (/^https?:\/\//i.test(publicBase)) {
        addAttempt(`${publicBase}/api/yt?action=version`, { Accept: 'application/json' });
      }
    }
    addAttempt(cfg.manifestUrl, { Accept: 'application/json' });
    addAttempt(cfg.releasesApiUrl, { Accept: 'application/vnd.github+json' }, true);

    for (const attempt of attempts) {
      if (controller.signal.aborted) break;
      const res = await fetchWithAbortTimeout(attempt.url, attempt.headers, cfg.timeoutMs, controller.signal);
      if (res.aborted) return;
      if (res.timedOut) {
        sawTimeout = true;
        continue;
      }
      if (res.response?.ok) {
        const text = await res.response.text().catch(() => '');
        const parsed = attempt.isReleaseApi
          ? parseReleaseText(text, cfg)
          : parseManifestText(text, cfg);
        if (parsed) {
          manifest = parsed;
          break;
        }
      }
    }

    if (controller.signal.aborted) return;

    if (!manifest) {
      self.postMessage({
        type: 'RESULT',
        outcome: {
          ok: false,
          isUpdateAvailable: false,
          manifest: null,
          checkedAtMs,
          trigger,
          timedOut: sawTimeout,
          aborted: false,
          error: sawTimeout
            ? 'Version check timed out while contacting GitHub. Will retry automatically.'
            : 'Could not reach GitHub manifest right now.',
        },
      });
      return;
    }

    const available = isNewerVersion(
      cfg.currentVersion,
      cfg.currentVersionCode,
      manifest.version,
      manifest.versionCode,
    );
    self.postMessage({
      type: 'RESULT',
      outcome: {
        ok: true,
        isUpdateAvailable: available,
        manifest,
        checkedAtMs,
        trigger,
        timedOut: false,
        aborted: false,
        error: null,
      },
    });
  } finally {
    if (activeAbort === controller) activeAbort = null;
    inFlight = false;
  }
}

function clearAllTimers() {
  if (startupTimer !== null) {
    clearTimeout(startupTimer);
    startupTimer = null;
  }
  if (intervalTimer !== null) {
    clearInterval(intervalTimer);
    intervalTimer = null;
  }
  activeAbort?.abort();
  activeAbort = null;
}

self.onmessage = (event: MessageEvent<IncomingWorkerMessage>) => {
  const msg = event.data;
  if (!msg || typeof msg !== 'object') return;

  if (msg.type === 'STOP') {
    clearAllTimers();
    config = null;
    return;
  }

  if (msg.type === 'CHECK_NOW') {
    void executeCheck(msg.trigger || 'periodic');
    return;
  }

  if (msg.type === 'START') {
    clearAllTimers();
    config = msg;
    const safeInterval = Math.max(60_000, msg.intervalMs);
    if (msg.checkOnColdStart) {
      startupTimer = setTimeout(() => {
        startupTimer = null;
        void executeCheck('cold-start');
      }, Math.max(0, msg.startupDelayMs));
    }
    intervalTimer = setInterval(() => {
      void executeCheck('periodic');
    }, safeInterval);
  }
};
