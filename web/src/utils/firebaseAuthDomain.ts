export const DEFAULT_FIREBASE_PROJECT_ID = 'ai-studio-applet-webapp-a0b41';
export const DEFAULT_FIREBASE_AUTH_DOMAIN = `${DEFAULT_FIREBASE_PROJECT_ID}.firebaseapp.com`;

const VALID_HOST_RE =
  /^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+(?::\d{1,5})?$/i;

export interface AuthDomainLocationLike {
  protocol?: string;
  host?: string;
  hostname?: string;
}

/**
 * Resolves the Firebase Auth domain so Google Sign-In routes through the app's
 * own first-party reverse-proxied `/__/auth/*` endpoint on deployed HTTPS origins
 * instead of exposing `*.firebaseapp.com` in the Google Sign-In flow.
 */
export function resolveFirebaseAuthDomain(options?: {
  overrideDomain?: string;
  location?: AuthDomainLocationLike | null;
  fallbackDomain?: string;
}): string {
  const fallback = (options?.fallbackDomain || DEFAULT_FIREBASE_AUTH_DOMAIN).trim();
  const rawOverride = (options?.overrideDomain || '').trim();
  if (rawOverride) {
    const cleanedOverride = rawOverride.replace(/^https?:\/\//i, '').replace(/\/.*$/, '');
    if (
      rawOverride.indexOf('/') === -1 ||
      /^https?:\/\/[^/\s]+(?:\/)?$/i.test(rawOverride)
    ) {
      if (VALID_HOST_RE.test(cleanedOverride)) {
        return cleanedOverride.toLowerCase();
      }
    }
  }

  const loc =
    options && 'location' in options
      ? options.location
      : typeof window !== 'undefined'
        ? window.location
        : null;

  if (loc && loc.protocol === 'https:') {
    const hostname = (loc.hostname || '').trim().toLowerCase();
    const host = (loc.host || hostname).trim().toLowerCase();
    const isLocalHost =
      !hostname ||
      hostname === 'localhost' ||
      hostname === '127.0.0.1' ||
      hostname === '::1' ||
      hostname.endsWith('.local');
    const isFirebaseDefaultHost =
      hostname.endsWith('.firebaseapp.com') || hostname.endsWith('.web.app');

    if (!isLocalHost && !isFirebaseDefaultHost && VALID_HOST_RE.test(host)) {
      return host;
    }
  }

  return fallback;
}
