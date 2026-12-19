/**
 * Runtime Anti-Tamper & Reverse-Engineering Signature Guard for TRICK A4IF TUBE (Web / WebView / Electron).
 *
 * Scans window globals, user-agent/referrer markers, injected DOM scripts, and hooked native APIs
 * for common APK modding / reverse-engineering tools (MT Manager, NP Manager, APK Editor,
 * Lucky Patcher, Xposed/LSPosed, Frida) and triggers a state wipe + forced lockout/crash on detection.
 */

export interface TamperCheckResult {
  tampered: boolean;
  signature: string | null;
  details: string | null;
}

const GLOBAL_TAMPER_TOKENS = [
  'mtmanager',
  'mt_manager',
  'bin_mt',
  'binmt',
  'apksignaturekiller',
  'pmshook',
  'hookapplication',
  'npmanager',
  'np_manager',
  'apkeditor',
  'luckypatcher',
  'xposedbridge',
  'lsposed',
  'edxposed',
  '__frida__',
  'frida_agent',
  'sandhook',
];

const UA_AND_SCRIPT_TOKENS = [
  'mtmanager',
  'bin.mt.plus',
  'apksignaturekiller',
  'np.manager',
  'apkeditor',
  'luckypatcher',
  'xposed',
  'lsposed',
  'frida-gadget',
  'frida-agent',
  'gum-js-loop',
  'reqable',
  'httpcanary',
  'mt_hook',
  'np_hook',
];

export function detectTamperingSignatures(): TamperCheckResult {
  if (typeof window === 'undefined') {
    return { tampered: false, signature: null, details: null };
  }

  try {
    // 1. Inspect window global keys for injected MT Manager / Hook / Frida / Xposed bridges
    const winKeys = Object.getOwnPropertyNames(window);
    for (const key of winKeys) {
      const lower = key.toLowerCase();
      for (const token of GLOBAL_TAMPER_TOKENS) {
        if (lower.includes(token)) {
          return {
            tampered: true,
            signature: `GLOBAL_HOOK:${token.toUpperCase()}`,
            details: `Unauthorized runtime hook object detected on window (${key}).`,
          };
        }
      }
    }

    // 2. Inspect User-Agent & document referrer for patched WebView containers
    const ua = (navigator.userAgent || '').toLowerCase();
    const ref = (document.referrer || '').toLowerCase();
    for (const token of UA_AND_SCRIPT_TOKENS) {
      if (ua.includes(token) || ref.includes(token)) {
        return {
          tampered: true,
          signature: `ENV_SIGNATURE:${token.toUpperCase()}`,
          details: `Tampered container environment signature detected (${token}).`,
        };
      }
    }

    // 3. Inspect injected <script> and <meta> elements for runtime patcher scripts
    const scripts = document.querySelectorAll('script[src], meta[name], meta[content]');
    for (const el of Array.from(scripts)) {
      const src = (el.getAttribute('src') || '').toLowerCase();
      const name = (el.getAttribute('name') || '').toLowerCase();
      const content = (el.getAttribute('content') || '').toLowerCase();
      const combined = `${src} ${name} ${content}`;
      for (const token of UA_AND_SCRIPT_TOKENS) {
        if (combined.includes(token)) {
          return {
            tampered: true,
            signature: `DOM_INJECTION:${token.toUpperCase()}`,
            details: `Injected patching artifact detected in document (${token}).`,
          };
        }
      }
    }

    // 4. Inspect critical native APIs for known patcher/MT/Frida monkey-patching wrappers
    const nativeTargets: Array<[string, unknown]> = [
      ['fetch', window.fetch],
      ['xhr.open', typeof XMLHttpRequest !== 'undefined' ? XMLHttpRequest.prototype?.open : null],
      ['crypto.digest', window.crypto?.subtle?.digest],
    ];
    for (const [label, fn] of nativeTargets) {
      if (typeof fn !== 'function') continue;
      let fnSource = '';
      try {
        fnSource = Function.prototype.toString.call(fn).toLowerCase();
      } catch {
        continue;
      }
      for (const token of GLOBAL_TAMPER_TOKENS) {
        if (fnSource.includes(token)) {
          return {
            tampered: true,
            signature: `API_HOOK:${label.toUpperCase()}:${token.toUpperCase()}`,
            details: `Native API ${label} was intercepted by a patching hook.`,
          };
        }
      }
    }
  } catch (err) {
    // If inspecting standard browser globals throws a SecurityError due to hostile Proxy traps
    if (err instanceof Error && /proxy|hook|tamper/i.test(err.message)) {
      return {
        tampered: true,
        signature: 'PROXY_TRAP_TAMPER',
        details: err.message,
      };
    }
  }

  return { tampered: false, signature: null, details: null };
}

/**
 * Purges local/session state and offline IndexedDB cache when tampering is detected.
 */
export function purgeSensitiveAppState(): void {
  try {
    window.localStorage.clear();
  } catch {
    // ignore
  }
  try {
    window.sessionStorage.clear();
  } catch {
    // ignore
  }
  try {
    if (typeof indexedDB !== 'undefined') {
      indexedDB.deleteDatabase('trick_a4if_tube_offline_db');
    }
  } catch {
    // ignore
  }
}

export interface BackendIntegrityVerdict {
  ok: boolean;
  action: 'ALLOW' | 'MONITOR' | 'CRASH_LOCK';
  riskScore: number;
  verdict: string;
  aiSummary?: string;
}

/**
 * Verifies detected client tampering signals with the backend AI-assisted integrity API.
 */
export async function verifyIntegrityWithBackend(
  apiBase: string,
  check: TamperCheckResult,
): Promise<BackendIntegrityVerdict | null> {
  const base = String(apiBase || '').trim().replace(/\/+$/, '');
  if (!base.startsWith('https://')) return null;
  try {
    const res = await fetch(`${base}/api/yt?action=integrity_verify`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        platform: 'web',
        reason: check.signature || '',
        hookDetected: Boolean(check.tampered),
        moddingDetected: Boolean(check.tampered),
        useAiRiskCheck: Boolean(check.tampered),
      }),
    });
    if (!res.ok) return null;
    return (await res.json()) as BackendIntegrityVerdict;
  } catch {
    return null;
  }
}

