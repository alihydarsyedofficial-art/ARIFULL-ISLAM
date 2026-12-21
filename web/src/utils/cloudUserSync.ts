import { doc, getDoc, setDoc } from 'firebase/firestore';
import { getFirebaseAuthInstance, getFirebaseDbInstance } from './firebaseAdmin';

export interface CloudSyncProfile {
  synced: boolean;
  message: string;
  updatedAtMs?: number;
  lastVideoId?: string;
  lastPositionSec?: number;
  autoSponsorSkip?: boolean;
  dataSaverEnabled?: boolean;
  wifiOnlyDownload?: boolean;
  islamicVocalFilter?: boolean;
}

const COLLECTION = 'user_sync_profiles';

/**
 * Real Firebase Firestore cross-platform sync (Web <-> EXE <-> APK).
 * Strictly gated behind authenticated Firebase user — never anonymous auth.
 */
export async function pushCloudUserSync(
  payload: Omit<CloudSyncProfile, 'synced' | 'message' | 'updatedAtMs'>,
  platform: 'web' | 'desktop' = 'web',
): Promise<CloudSyncProfile> {
  try {
    const auth = getFirebaseAuthInstance();
    const user = auth.currentUser;
    if (!user?.uid) {
      return {
        synced: false,
        message: 'Sign in with Google first to sync across APK, Web & EXE',
      };
    }
    const db = getFirebaseDbInstance();
    const updatedAtMs = Date.now();
    await setDoc(
      doc(db, COLLECTION, user.uid),
      {
        uid: user.uid,
        platform,
        lastVideoId: String(payload.lastVideoId || ''),
        lastPositionSec: Math.max(0, Math.floor(Number(payload.lastPositionSec) || 0)),
        autoSponsorSkip: Boolean(payload.autoSponsorSkip ?? false),
        dataSaverEnabled: Boolean(payload.dataSaverEnabled ?? false),
        wifiOnlyDownload: Boolean(payload.wifiOnlyDownload ?? false),
        islamicVocalFilter: Boolean(payload.islamicVocalFilter ?? false),
        updatedAtMs,
      },
      { merge: true },
    );
    return { synced: true, message: 'Synced to cloud', updatedAtMs, ...payload };
  } catch (err) {
    return {
      synced: false,
      message: err instanceof Error ? err.message : 'Cloud sync unavailable right now',
    };
  }
}

export async function pullCloudUserSync(): Promise<CloudSyncProfile> {
  try {
    const auth = getFirebaseAuthInstance();
    const user = auth.currentUser;
    if (!user?.uid) {
      return {
        synced: false,
        message: 'Sign in with Google to restore cloud state',
      };
    }
    const db = getFirebaseDbInstance();
    const snap = await getDoc(doc(db, COLLECTION, user.uid));
    if (!snap.exists()) {
      return { synced: false, message: 'No cloud backup yet' };
    }
    const d = snap.data();
    return {
      synced: true,
      message: 'Restored from cloud',
      updatedAtMs: Number(d.updatedAtMs) || 0,
      lastVideoId: String(d.lastVideoId || ''),
      lastPositionSec: Number(d.lastPositionSec) || 0,
      autoSponsorSkip: Boolean(d.autoSponsorSkip ?? false),
      dataSaverEnabled: Boolean(d.dataSaverEnabled ?? false),
      wifiOnlyDownload: Boolean(d.wifiOnlyDownload ?? false),
      islamicVocalFilter: Boolean(d.islamicVocalFilter ?? false),
    };
  } catch (err) {
    return {
      synced: false,
      message: err instanceof Error ? err.message : 'Cloud restore failed',
    };
  }
}
