import { doc, getDoc, type Firestore } from 'firebase/firestore';

export interface EndpointConfig {
  activeWorkerUrl: string;
  fallbackWorkerUrls: string[];
  minApkVersion: string;
  minExeVersion: string;
  minWebVersion: string;
  cutoverCompleted: boolean;
  source: 'env' | 'origin' | 'firestore' | 'cached' | 'unset';
  updatedAtMs: number;
}

const ENDPOINTS_STORAGE_KEY = 'tricka4if_endpoints_config_v1';

const DEFAULT_ENDPOINTS: EndpointConfig = {
  activeWorkerUrl: '',
  fallbackWorkerUrls: [],
  minApkVersion: '2.6.0',
  minExeVersion: '2.6.0',
  minWebVersion: '2.6.0',
  cutoverCompleted: false,
  source: 'unset',
  updatedAtMs: 0,
};

let memoryConfig: EndpointConfig | null = null;

function sanitizeHttpsBase(raw: unknown): string {
  const s = String(raw || '').trim().replace(/\/+$/, '');
  if (!s) return '';
  try {
    const parsed = new URL(s);
    if (parsed.protocol !== 'https:' && parsed.hostname !== 'localhost' && parsed.hostname !== '127.0.0.1') {
      return '';
    }
    return parsed.origin;
  } catch {
    return '';
  }
}

function readStoredConfig(): EndpointConfig | null {
  try {
    const raw = window.localStorage.getItem(ENDPOINTS_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<EndpointConfig>;
    const active = sanitizeHttpsBase(parsed.activeWorkerUrl);
    if (!active) return null;
    return {
      activeWorkerUrl: active,
      fallbackWorkerUrls: Array.isArray(parsed.fallbackWorkerUrls)
        ? parsed.fallbackWorkerUrls.map(sanitizeHttpsBase).filter(Boolean).slice(0, 5)
        : [],
      minApkVersion: String(parsed.minApkVersion || '2.6.0'),
      minExeVersion: String(parsed.minExeVersion || '2.6.0'),
      minWebVersion: String(parsed.minWebVersion || '2.6.0'),
      cutoverCompleted: Boolean(parsed.cutoverCompleted),
      source: 'cached',
      updatedAtMs: Number(parsed.updatedAtMs || 0),
    };
  } catch {
    return null;
  }
}

export function getActiveEndpointConfig(): EndpointConfig {
  if (memoryConfig && memoryConfig.activeWorkerUrl) return memoryConfig;

  // 1. Explicit Vite env override (`VITE_WORKER_BASE_URL`)
  const viteEnv = (import.meta as unknown as { env?: Record<string, string | undefined> }).env;
  const envUrl = sanitizeHttpsBase(viteEnv?.VITE_WORKER_BASE_URL);
  if (envUrl) {
    memoryConfig = { ...DEFAULT_ENDPOINTS, activeWorkerUrl: envUrl, source: 'env' };
    return memoryConfig;
  }

  // 2. Cached Firestore `app_config/endpoints` value
  const stored = typeof window !== 'undefined' ? readStoredConfig() : null;
  if (stored) {
    memoryConfig = stored;
    return stored;
  }

  // 3. Same-origin when served directly from Cloudflare Workers / Pages
  if (typeof window !== 'undefined') {
    const host = window.location.hostname.toLowerCase();
    if (host.endsWith('.workers.dev') || host.endsWith('.pages.dev')) {
      memoryConfig = {
        ...DEFAULT_ENDPOINTS,
        activeWorkerUrl: window.location.origin,
        source: 'origin',
      };
      return memoryConfig;
    }
  }

  return { ...DEFAULT_ENDPOINTS };
}

export function saveActiveWorkerUrlLocally(workerUrl: string): void {
  const safe = sanitizeHttpsBase(workerUrl);
  if (!safe) return;
  const next: EndpointConfig = {
    ...(memoryConfig || DEFAULT_ENDPOINTS),
    activeWorkerUrl: safe,
    source: 'cached',
    updatedAtMs: Date.now(),
  };
  memoryConfig = next;
  try {
    window.localStorage.setItem(ENDPOINTS_STORAGE_KEY, JSON.stringify(next));
  } catch {
    // Ignore storage quota errors
  }
}

export async function syncEndpointsFromFirestore(db: Firestore): Promise<EndpointConfig> {
  try {
    const snap = await getDoc(doc(db, 'app_config', 'endpoints'));
    if (!snap.exists()) return getActiveEndpointConfig();
    const data = snap.data() || {};
    const active = sanitizeHttpsBase(data.activeWorkerUrl);
    if (!active) return getActiveEndpointConfig();
    const next: EndpointConfig = {
      activeWorkerUrl: active,
      fallbackWorkerUrls: Array.isArray(data.fallbackWorkerUrls)
        ? data.fallbackWorkerUrls.map(sanitizeHttpsBase).filter(Boolean).slice(0, 5)
        : [],
      minApkVersion: String(data.minApkVersion || '2.6.0'),
      minExeVersion: String(data.minExeVersion || '2.6.0'),
      minWebVersion: String(data.minWebVersion || '2.6.0'),
      cutoverCompleted: Boolean(data.cutoverCompleted),
      source: 'firestore',
      updatedAtMs: Number(data.updatedAtMs || Date.now()),
    };
    memoryConfig = next;
    try {
      window.localStorage.setItem(ENDPOINTS_STORAGE_KEY, JSON.stringify(next));
    } catch {
      // Ignore storage quota errors
    }
    return next;
  } catch {
    return getActiveEndpointConfig();
  }
}

export function resolveWorkerApiUrl(pathname: string): string {
  const cleanPath = pathname.startsWith('/') ? pathname : `/${pathname}`;
  const cfg = getActiveEndpointConfig();
  if (cfg.activeWorkerUrl) return `${cfg.activeWorkerUrl}${cleanPath}`;
  // Electron local proxy bridge fallback
  if (typeof window !== 'undefined' && window.venomElectron?.apiBaseUrl) {
    return `${window.venomElectron.apiBaseUrl.replace(/\/+$/, '')}${cleanPath}`;
  }
  return cleanPath;
}

export function detectClientPlatform(): 'web' | 'exe' {
  if (typeof window !== 'undefined' && (window.venomElectron || /electron/i.test(navigator.userAgent))) {
    return 'exe';
  }
  return 'web';
}

export function getOrCreateClientDeviceId(): string {
  const key = 'tricka4if_web_device_id_v1';
  try {
    const existing = window.localStorage.getItem(key);
    if (existing && existing.length >= 8) return existing;
    const bytes = new Uint8Array(12);
    crypto.getRandomValues(bytes);
    const created = `web_${Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('')}`;
    window.localStorage.setItem(key, created);
    return created;
  } catch {
    return `web_session_${Date.now()}`;
  }
}

export function describeClientDevice(): string {
  if (typeof navigator === 'undefined') return 'Web Browser';
  const ua = navigator.userAgent || '';
  const platform = detectClientPlatform() === 'exe' ? 'Windows EXE' : 'Web';
  if (/Chrome/i.test(ua) && !/Edg/i.test(ua)) return `${platform} / Chrome`;
  if (/Edg/i.test(ua)) return `${platform} / Edge`;
  if (/Firefox/i.test(ua)) return `${platform} / Firefox`;
  if (/Safari/i.test(ua)) return `${platform} / Safari`;
  return `${platform} / ${navigator.platform || 'Client'}`;
}
