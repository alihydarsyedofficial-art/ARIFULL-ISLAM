import {
  BlobReader,
  BlobWriter,
  TextReader,
  Uint8ArrayWriter,
  ZipWriter,
  configure as configureZipJs,
} from '@zip.js/zip.js';
import type {
  AiConfig,
  AppLanguage,
  MediaItem,
  OfflineMediaRecord,
  PlaylistModel,
  SafetySettings,
  WatchHistoryEntry,
} from '../types';
import type { ResolvedDownloadMetadata } from './downloadFormat';
import { containerForMime, extensionForMime, normalizeMediaMime } from './downloadFormat';

const DB_NAME = 'trick_a4if_tube_offline_db';
const STORE_OFFLINE = 'offline_media';
const STORE_CHUNKS = 'offline_media_chunks';
const STORE_DOWNLOAD_QUEUE = 'download_queue_partials';
const DB_VERSION = 3;

export const LARGE_BLOB_THRESHOLD_BYTES = 8 * 1024 * 1024;
export const BLOB_CHUNK_SIZE_BYTES = 4 * 1024 * 1024;
const ZIP_STREAM_CHUNK_BYTES = 256 * 1024;

interface StoredOfflineMeta {
  id: string;
  title: string;
  channel: string;
  mimeType: string;
  container?: OfflineMediaRecord['container'];
  extension?: string;
  sizeBytes: number;
  thumbnailUrl: string;
  createdAt: number;
  isChunked?: boolean;
  chunkCount?: number;
  blob?: Blob;
}

interface StoredBlobChunk {
  key: string;
  mediaId: string;
  index: number;
  chunk: Blob;
}

export interface StorageEstimateInfo {
  usageBytes: number;
  quotaBytes: number;
  availableBytes: number;
  percentUsed: number;
  isPersisted: boolean;
}

export interface ExportFileResult {
  ok: boolean;
  filename: string;
  method: 'electron' | 'file-picker' | 'browser-download';
  error?: string;
}

export interface ExportLibraryBackupResult {
  ok: boolean;
  exportedCount: number;
  totalBytes: number;
  compressedBytes?: number;
  method: 'file-picker-zip' | 'electron-zip' | 'browser-zip' | 'directory-picker';
  filename?: string;
  error?: string;
}

export interface ZipManifestItem {
  id: string;
  filename: string;
  title: string;
  channel: string;
  mimeType: string;
  sizeBytes: number;
  createdAt: number;
}

export interface OfflineLibraryZipStreamResult {
  stream: ReadableStream<Uint8Array>;
  filename: string;
  manifestJson: string;
  itemCount: number;
  uncompressedBytes: number;
}

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_OFFLINE)) {
        db.createObjectStore(STORE_OFFLINE, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_CHUNKS)) {
        const chunkStore = db.createObjectStore(STORE_CHUNKS, { keyPath: 'key' });
        chunkStore.createIndex('by_mediaId', 'mediaId', { unique: false });
      }
      if (!db.objectStoreNames.contains(STORE_DOWNLOAD_QUEUE)) {
        db.createObjectStore(STORE_DOWNLOAD_QUEUE, { keyPath: 'taskId' });
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

export interface PersistedDownloadQueueRecord {
  taskId: string;
  item: MediaItem;
  format: 'mp4' | 'mp3';
  qualityLabel: string;
  status: 'QUEUED' | 'DOWNLOADING' | 'PAUSED' | 'FAILED';
  progressPercent: number;
  downloadedBytes: number;
  totalBytes: number;
  supportsRange: boolean;
  resumableProxyUrl: string;
  candidateMime: string;
  allowMuxedAudioFallback: boolean;
  resolvedMeta: ResolvedDownloadMetadata | null;
  statusMessage: string;
  createdAtMs: number;
  updatedAtMs: number;
  partialBlob?: Blob | null;
  hlsManifestUrl?: string;
  hlsUaKey?: string;
  hlsNextIndex?: number;
  hlsTotalSegments?: number;
  hlsFirstSegMime?: string;
  hlsSegmentsBlob?: Blob | null;
}

const STALE_PARTIAL_DOWNLOAD_MS = 24 * 60 * 60 * 1000;

export async function savePersistedDownloadTask(
  record: PersistedDownloadQueueRecord,
): Promise<void> {
  try {
    if (typeof indexedDB === 'undefined') return;
    const db = await openDb();
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE_DOWNLOAD_QUEUE, 'readwrite');
      tx.objectStore(STORE_DOWNLOAD_QUEUE).put(record);
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
  } catch {
    // Non-fatal: keep in-memory download session running even if IDB quota is tight
  }
}

export async function deletePersistedDownloadTask(taskId: string): Promise<void> {
  try {
    if (typeof indexedDB === 'undefined' || !taskId) return;
    const db = await openDb();
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE_DOWNLOAD_QUEUE, 'readwrite');
      tx.objectStore(STORE_DOWNLOAD_QUEUE).delete(taskId);
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
  } catch {
    // ignore
  }
}

export async function loadPersistedDownloadQueue(): Promise<PersistedDownloadQueueRecord[]> {
  try {
    if (typeof indexedDB === 'undefined') return [];
    const db = await openDb();
    const rows = await new Promise<PersistedDownloadQueueRecord[]>((resolve, reject) => {
      const tx = db.transaction(STORE_DOWNLOAD_QUEUE, 'readonly');
      const req = tx.objectStore(STORE_DOWNLOAD_QUEUE).getAll();
      req.onsuccess = () => resolve((req.result as PersistedDownloadQueueRecord[]) || []);
      req.onerror = () => reject(req.error);
    });
    const now = Date.now();
    const valid: PersistedDownloadQueueRecord[] = [];
    const staleIds: string[] = [];
    for (const row of rows) {
      if (!row || typeof row.taskId !== 'string' || !row.item?.id) {
        if (row?.taskId) staleIds.push(row.taskId);
        continue;
      }
      const ageMs = now - (row.updatedAtMs || row.createdAtMs || 0);
      if (ageMs > STALE_PARTIAL_DOWNLOAD_MS) {
        staleIds.push(row.taskId);
        continue;
      }
      valid.push(row);
    }
    if (staleIds.length > 0) {
      await Promise.all(staleIds.map((id) => deletePersistedDownloadTask(id)));
    }
    return valid.sort((a, b) => (b.createdAtMs || 0) - (a.createdAtMs || 0));
  } catch {
    return [];
  }
}

export async function clearCompletedPersistedDownloads(activeTaskIds: string[]): Promise<void> {
  try {
    if (typeof indexedDB === 'undefined') return;
    const keepSet = new Set(activeTaskIds);
    const db = await openDb();
    const rows = await new Promise<PersistedDownloadQueueRecord[]>((resolve, reject) => {
      const tx = db.transaction(STORE_DOWNLOAD_QUEUE, 'readonly');
      const req = tx.objectStore(STORE_DOWNLOAD_QUEUE).getAll();
      req.onsuccess = () => resolve((req.result as PersistedDownloadQueueRecord[]) || []);
      req.onerror = () => reject(req.error);
    });
    const toDelete = rows.map((r) => r.taskId).filter((id) => !keepSet.has(id));
    if (!toDelete.length) return;
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE_DOWNLOAD_QUEUE, 'readwrite');
      const store = tx.objectStore(STORE_DOWNLOAD_QUEUE);
      for (const id of toDelete) {
        store.delete(id);
      }
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
  } catch {
    // ignore
  }
}

export async function requestPersistentStorage(): Promise<boolean> {
  try {
    if (typeof navigator === 'undefined' || !navigator.storage) return false;
    const already = navigator.storage.persisted ? await navigator.storage.persisted() : false;
    if (already) return true;
    return navigator.storage.persist ? await navigator.storage.persist() : false;
  } catch {
    return false;
  }
}

export async function getStorageEstimate(): Promise<StorageEstimateInfo> {
  try {
    if (typeof navigator === 'undefined' || !navigator.storage?.estimate) {
      return {
        usageBytes: 0,
        quotaBytes: 0,
        availableBytes: 0,
        percentUsed: 0,
        isPersisted: false,
      };
    }
    const [est, isPersisted] = await Promise.all([
      navigator.storage.estimate(),
      navigator.storage.persisted
        ? navigator.storage.persisted().catch(() => false)
        : Promise.resolve(false),
    ]);
    const usageBytes = Math.max(0, Number(est.usage) || 0);
    const quotaBytes = Math.max(0, Number(est.quota) || 0);
    const availableBytes = Math.max(0, quotaBytes - usageBytes);
    const percentUsed =
      quotaBytes > 0 ? Math.min(100, Math.round((usageBytes / quotaBytes) * 100)) : 0;
    return { usageBytes, quotaBytes, availableBytes, percentUsed, isPersisted };
  } catch {
    return {
      usageBytes: 0,
      quotaBytes: 0,
      availableBytes: 0,
      percentUsed: 0,
      isPersisted: false,
    };
  }
}

function deleteChunksForIdInStore(chunkStore: IDBObjectStore, mediaId: string): Promise<void> {
  return new Promise((resolve, reject) => {
    const idx = chunkStore.index('by_mediaId');
    const cursorReq = idx.openKeyCursor(IDBKeyRange.only(mediaId));
    cursorReq.onsuccess = () => {
      const cursor = cursorReq.result;
      if (cursor) {
        chunkStore.delete(cursor.primaryKey);
        cursor.continue();
      } else {
        resolve();
      }
    };
    cursorReq.onerror = () => reject(cursorReq.error);
  });
}

function readChunksForMedia(db: IDBDatabase, mediaId: string, mimeType: string): Promise<Blob> {
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_CHUNKS, 'readonly');
    const idx = tx.objectStore(STORE_CHUNKS).index('by_mediaId');
    const req = idx.getAll(IDBKeyRange.only(mediaId));
    req.onsuccess = () => {
      const rows = ((req.result as StoredBlobChunk[]) || []).sort((a, b) => a.index - b.index);
      const parts = rows.map((r) => r.chunk);
      resolve(new Blob(parts, { type: mimeType || 'application/octet-stream' }));
    };
    req.onerror = () => reject(req.error);
  });
}

export async function getAllOfflineMedia(): Promise<OfflineMediaRecord[]> {
  try {
    const db = await openDb();
    const metas = await new Promise<StoredOfflineMeta[]>((resolve, reject) => {
      const tx = db.transaction(STORE_OFFLINE, 'readonly');
      const req = tx.objectStore(STORE_OFFLINE).getAll();
      req.onsuccess = () => resolve((req.result as StoredOfflineMeta[]) || []);
      req.onerror = () => reject(req.error);
    });

    const records: OfflineMediaRecord[] = [];
    for (const meta of metas) {
      const normalizedMetaMime = normalizeMediaMime(meta.mimeType);
      const isGenericMime = !normalizedMetaMime || normalizedMetaMime === 'application/octet-stream';
      const fallbackAudio = meta.id.endsWith('_mp3') || /^(mp3|m4a|ogg|weba)$/i.test(meta.extension || '');
      const canonicalMime = isGenericMime
        ? fallbackAudio
          ? meta.extension === 'm4a'
            ? 'audio/mp4'
            : meta.extension === 'ogg'
              ? 'audio/ogg'
              : 'audio/mpeg'
          : 'video/mp4'
        : normalizedMetaMime;
      const resolvedContainer =
        meta.container && meta.container !== 'unknown' ? meta.container : containerForMime(canonicalMime);
      let assembledBlob: Blob;
      if (meta.isChunked) {
        assembledBlob = await readChunksForMedia(db, meta.id, canonicalMime);
      } else if (meta.blob instanceof Blob) {
        assembledBlob =
          meta.blob.type === canonicalMime
            ? meta.blob
            : new Blob([meta.blob], { type: canonicalMime });
      } else {
        continue;
      }
      records.push({
        id: meta.id,
        title: meta.title,
        channel: meta.channel,
        mimeType: canonicalMime,
        container: resolvedContainer,
        extension: meta.extension || extensionForMime(canonicalMime),
        sizeBytes: meta.sizeBytes || assembledBlob.size,
        thumbnailUrl: meta.thumbnailUrl,
        createdAt: meta.createdAt,
        blob: assembledBlob,
      });
    }
    return records.sort((a, b) => b.createdAt - a.createdAt);
  } catch {
    return [];
  }
}

function resolveCanonicalOfflineMime(meta: StoredOfflineMeta): string {
  const normalizedMetaMime = normalizeMediaMime(meta.mimeType);
  const isGenericMime = !normalizedMetaMime || normalizedMetaMime === 'application/octet-stream';
  const fallbackAudio = meta.id.endsWith('_mp3') || /^(mp3|m4a|ogg|weba)$/i.test(meta.extension || '');
  return isGenericMime
    ? fallbackAudio
      ? meta.extension === 'm4a'
        ? 'audio/mp4'
        : meta.extension === 'ogg'
          ? 'audio/ogg'
          : 'audio/mpeg'
      : 'video/mp4'
    : normalizedMetaMime;
}

export async function getOfflineBlob(id: string): Promise<Blob | null> {
  if (!id || !id.trim()) return null;
  try {
    const db = await openDb();
    const meta = await new Promise<StoredOfflineMeta | undefined>((resolve, reject) => {
      const tx = db.transaction(STORE_OFFLINE, 'readonly');
      const req = tx.objectStore(STORE_OFFLINE).get(id);
      req.onsuccess = () => resolve(req.result as StoredOfflineMeta | undefined);
      req.onerror = () => reject(req.error);
    });
    if (!meta) return null;
    const canonicalMime = resolveCanonicalOfflineMime(meta);
    if (meta.isChunked) {
      return await readChunksForMedia(db, meta.id, canonicalMime);
    }
    if (meta.blob instanceof Blob) {
      return meta.blob.type === canonicalMime
        ? meta.blob
        : new Blob([meta.blob], { type: canonicalMime });
    }
    return null;
  } catch {
    return null;
  }
}

export async function saveOfflineMedia(record: OfflineMediaRecord): Promise<void> {
  await requestPersistentStorage();

  const blobSize = record.blob.size || record.sizeBytes || 0;
  const estimate = await getStorageEstimate();
  if (estimate.quotaBytes > 0 && blobSize > estimate.availableBytes * 0.98) {
    throw new Error(
      `Not enough offline storage available (${formatBytes(estimate.availableBytes)} free, need ${formatBytes(blobSize)}). Export or delete old items first.`,
    );
  }

  const db = await openDb();

  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE_CHUNKS, 'readwrite');
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
    tx.onabort = () => reject(tx.error || new Error('Chunk cleanup transaction aborted'));
    deleteChunksForIdInStore(tx.objectStore(STORE_CHUNKS), record.id).catch(reject);
  });

  const rawMetaMime = normalizeMediaMime(record.mimeType);
  const rawBlobMime = normalizeMediaMime(record.blob.type);
  const fallbackAudio = record.id.endsWith('_mp3') || /^(mp3|m4a|ogg|weba)$/i.test(record.extension || '');
  const canonicalMime =
    (rawMetaMime && rawMetaMime !== 'application/octet-stream' ? rawMetaMime : '') ||
    (rawBlobMime && rawBlobMime !== 'application/octet-stream' ? rawBlobMime : '') ||
    (fallbackAudio ? 'audio/mpeg' : 'video/mp4');
  const resolvedContainer =
    record.container && record.container !== 'unknown'
      ? record.container
      : containerForMime(canonicalMime);
  const resolvedExt = record.extension || extensionForMime(canonicalMime);
  const alignedBlob =
    record.blob.type === canonicalMime
      ? record.blob
      : new Blob([record.blob], { type: canonicalMime });

  if (blobSize < LARGE_BLOB_THRESHOLD_BYTES) {
    const meta: StoredOfflineMeta = {
      id: record.id,
      title: record.title,
      channel: record.channel,
      mimeType: canonicalMime,
      container: resolvedContainer,
      extension: resolvedExt,
      sizeBytes: blobSize,
      thumbnailUrl: record.thumbnailUrl,
      createdAt: record.createdAt,
      isChunked: false,
      chunkCount: 0,
      blob: alignedBlob,
    };
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE_OFFLINE, 'readwrite');
      tx.objectStore(STORE_OFFLINE).put(meta);
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
    return;
  }

  const totalChunks = Math.ceil(blobSize / BLOB_CHUNK_SIZE_BYTES);
  try {
    for (let index = 0; index < totalChunks; index++) {
      const start = index * BLOB_CHUNK_SIZE_BYTES;
      const end = Math.min(blobSize, start + BLOB_CHUNK_SIZE_BYTES);
      const slice = alignedBlob.slice(start, end, canonicalMime);
      const chunkEntry: StoredBlobChunk = {
        key: `${record.id}#${String(index).padStart(6, '0')}`,
        mediaId: record.id,
        index,
        chunk: slice,
      };
      await new Promise<void>((resolve, reject) => {
        const tx = db.transaction(STORE_CHUNKS, 'readwrite');
        tx.objectStore(STORE_CHUNKS).put(chunkEntry);
        tx.oncomplete = () => resolve();
        tx.onerror = () => reject(tx.error);
      });
    }

    const meta: StoredOfflineMeta = {
      id: record.id,
      title: record.title,
      channel: record.channel,
      mimeType: canonicalMime,
      container: resolvedContainer,
      extension: resolvedExt,
      sizeBytes: blobSize,
      thumbnailUrl: record.thumbnailUrl,
      createdAt: record.createdAt,
      isChunked: true,
      chunkCount: totalChunks,
    };
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE_OFFLINE, 'readwrite');
      tx.objectStore(STORE_OFFLINE).put(meta);
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
  } catch (err) {
    await deleteOfflineMedia(record.id).catch(() => undefined);
    throw err;
  }
}

export async function deleteOfflineMedia(id: string): Promise<void> {
  const db = await openDb();
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction([STORE_OFFLINE, STORE_CHUNKS], 'readwrite');
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
    tx.onabort = () => reject(tx.error || new Error('Delete transaction aborted'));
    tx.objectStore(STORE_OFFLINE).delete(id);
    deleteChunksForIdInStore(tx.objectStore(STORE_CHUNKS), id).catch(reject);
  });
}

export async function deleteOfflineMediaBatch(ids: string[]): Promise<number> {
  const uniqueIds = Array.from(new Set(ids.map((v) => v.trim()).filter(Boolean)));
  if (!uniqueIds.length) return 0;
  const db = await openDb();
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction([STORE_OFFLINE, STORE_CHUNKS], 'readwrite');
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
    tx.onabort = () => reject(tx.error || new Error('Batch delete transaction aborted'));
    const offlineStore = tx.objectStore(STORE_OFFLINE);
    const chunkStore = tx.objectStore(STORE_CHUNKS);
    for (const id of uniqueIds) {
      offlineStore.delete(id);
      void deleteChunksForIdInStore(chunkStore, id).catch(reject);
    }
  });
  return uniqueIds.length;
}

let zipJsConfigured = false;
function ensureZipJsConfigured(): void {
  if (zipJsConfigured) return;
  zipJsConfigured = true;
  try {
    configureZipJs({
      useWebWorkers: typeof Worker === 'function',
      useCompressionStream: typeof CompressionStream === 'function',
    });
  } catch {
    // Keep library defaults if runtime forbids worker configuration
  }
}

interface SaveFilePickerHandle {
  createWritable: () => Promise<FileSystemWritableLike>;
}

interface FileSystemWritableLike extends WritableStream<Uint8Array> {
  write?: (data: Blob | Uint8Array | BufferSource | string) => Promise<void>;
  close: () => Promise<void>;
}

function getSaveFilePicker():
  | ((opts: Record<string, unknown>) => Promise<SaveFilePickerHandle>)
  | null {
  if (typeof window === 'undefined') return null;
  const candidate = (
    window as unknown as {
      showSaveFilePicker?: (opts: Record<string, unknown>) => Promise<SaveFilePickerHandle>;
    }
  ).showSaveFilePicker;
  return typeof candidate === 'function' ? candidate.bind(window) : null;
}

export function sanitizeExportFilename(title: string, mimeType: string, fallbackId = 'media'): string {
  const ext = extensionForMime(mimeType);
  const stripped = String(title || fallbackId)
    .replace(/[\\/:*?"<>|\u0000-\u001f]+/g, '_')
    .replace(/\.+/g, '.')
    .replace(/^\.+|\.+$/g, '')
    .trim()
    .slice(0, 72);
  const base = stripped || fallbackId.replace(/[^a-zA-Z0-9_-]/g, '_') || 'media';
  if (new RegExp(`\\.${ext}$`, 'i').test(base)) return base;
  return `${base}.${ext}`;
}

function triggerBrowserBlobDownload(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.rel = 'noopener noreferrer';
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 10_000);
}

function createPullBlobStream(blob: Blob): ReadableStream<Uint8Array> {
  if (typeof blob.stream === 'function') {
    return blob.stream() as unknown as ReadableStream<Uint8Array>;
  }
  let offset = 0;
  const totalSize = blob.size;
  return new ReadableStream<Uint8Array>({
    async pull(controller) {
      if (offset >= totalSize) {
        controller.close();
        return;
      }
      const end = Math.min(totalSize, offset + ZIP_STREAM_CHUNK_BYTES);
      const buf = await blob.slice(offset, end).arrayBuffer();
      offset = end;
      if (buf.byteLength > 0) {
        controller.enqueue(new Uint8Array(buf));
      }
      if (offset >= totalSize) {
        controller.close();
      }
    },
  });
}

function createPullIndexedDbRecordStream(
  db: IDBDatabase,
  meta: StoredOfflineMeta,
): ReadableStream<Uint8Array> {
  if (!meta.isChunked) {
    if (meta.blob instanceof Blob) {
      return createPullBlobStream(meta.blob);
    }
    return new ReadableStream<Uint8Array>({
      start(controller) {
        controller.close();
      },
    });
  }

  const chunkCount = Math.max(0, meta.chunkCount || 0);
  let nextChunkIndex = 0;
  let currentReader: ReadableStreamDefaultReader<Uint8Array> | null = null;
  let fallbackLoaded = false;

  const openNextChunkReader = async (): Promise<ReadableStreamDefaultReader<Uint8Array> | null> => {
    if (chunkCount > 0) {
      while (nextChunkIndex < chunkCount) {
        const idx = nextChunkIndex++;
        const key = `${meta.id}#${String(idx).padStart(6, '0')}`;
        const row = await new Promise<StoredBlobChunk | undefined>((resolve, reject) => {
          const tx = db.transaction(STORE_CHUNKS, 'readonly');
          const req = tx.objectStore(STORE_CHUNKS).get(key);
          req.onsuccess = () => resolve(req.result as StoredBlobChunk | undefined);
          req.onerror = () => reject(req.error);
        });
        if (row?.chunk instanceof Blob && row.chunk.size > 0) {
          return createPullBlobStream(row.chunk).getReader();
        }
      }
      return null;
    }

    if (!fallbackLoaded) {
      fallbackLoaded = true;
      const assembled = await readChunksForMedia(db, meta.id, meta.mimeType);
      if (assembled.size > 0) {
        return createPullBlobStream(assembled).getReader();
      }
    }
    return null;
  };

  return new ReadableStream<Uint8Array>({
    async pull(controller) {
      try {
        while (true) {
          if (!currentReader) {
            currentReader = await openNextChunkReader();
            if (!currentReader) {
              controller.close();
              return;
            }
          }
          const { done, value } = await currentReader.read();
          if (done) {
            try {
              currentReader.releaseLock();
            } catch {
              // ignore lock release
            }
            currentReader = null;
            continue;
          }
          if (value && value.byteLength > 0) {
            controller.enqueue(value instanceof Uint8Array ? value : new Uint8Array(value));
            return;
          }
        }
      } catch (err) {
        if (currentReader) {
          await currentReader.cancel(err).catch(() => undefined);
          currentReader = null;
        }
        controller.error(err);
      }
    },
    async cancel(reason) {
      if (currentReader) {
        await currentReader.cancel(reason).catch(() => undefined);
        currentReader = null;
      }
    },
  });
}

interface ZipArchiveEntrySpec {
  archivePath: string;
  mtimeMs: number;
  label: string;
  sizeBytes: number;
  createInput: () => BlobReader | ReadableStream<Uint8Array>;
}

function buildManifestEntries<
  T extends {
    id: string;
    title: string;
    channel: string;
    mimeType: string;
    sizeBytes: number;
    createdAt: number;
  },
>(
  items: T[],
  getSize: (item: T) => number,
): {
  filename: string;
  manifestJson: string;
  manifestEntries: ZipManifestItem[];
  uncompressedBytes: number;
} {
  const dateStamp = new Date().toISOString().slice(0, 10);
  const filename = `TRICK-A4IF-Offline-Backup-${dateStamp}.zip`;
  const usedNames = new Set<string>();

  const uniqueNameFor = (item: T): string => {
    const base = sanitizeExportFilename(item.title, item.mimeType, item.id);
    if (!usedNames.has(base.toLowerCase())) {
      usedNames.add(base.toLowerCase());
      return base;
    }
    const dot = base.lastIndexOf('.');
    const stem = dot > 0 ? base.slice(0, dot) : base;
    const ext = dot > 0 ? base.slice(dot) : '';
    let n = 2;
    while (usedNames.has(`${stem}_${n}${ext}`.toLowerCase())) n++;
    const finalName = `${stem}_${n}${ext}`;
    usedNames.add(finalName.toLowerCase());
    return finalName;
  };

  let uncompressedBytes = 0;
  const manifestEntries: ZipManifestItem[] = items.map((item) => {
    const size = Math.max(0, getSize(item));
    uncompressedBytes += size;
    return {
      id: item.id,
      filename: `media/${uniqueNameFor(item)}`,
      title: item.title,
      channel: item.channel,
      mimeType: item.mimeType,
      sizeBytes: size,
      createdAt: item.createdAt,
    };
  });

  const manifestJson = JSON.stringify(
    {
      app: 'TRICK A4IF TUBE',
      format: 'trick-a4if-offline-backup-zip-v2',
      compressionEngine: 'zip.js-streaming-zip64',
      exportedAt: new Date().toISOString(),
      itemCount: manifestEntries.length,
      totalMediaBytes: uncompressedBytes,
      items: manifestEntries,
    },
    null,
    2,
  );

  return { filename, manifestJson, manifestEntries, uncompressedBytes };
}

async function populateZipWriter<T>(
  zipWriter: ZipWriter<T>,
  manifestJson: string,
  entries: ZipArchiveEntrySpec[],
  onProgress?: (completed: number, total: number, currentTitle: string) => void,
): Promise<T> {
  await zipWriter.add('manifest.json', new TextReader(manifestJson), {
    level: 6,
    lastModDate: new Date(),
  });

  for (let i = 0; i < entries.length; i++) {
    const entry = entries[i];
    onProgress?.(i, entries.length, entry.label);
    const input = entry.createInput();
    await zipWriter.add(entry.archivePath.replace(/^\/+/, ''), input, {
      level: 6,
      zip64: true,
      lastModDate: new Date(
        Number.isFinite(entry.mtimeMs) && entry.mtimeMs > 0 ? entry.mtimeMs : Date.now(),
      ),
      uncompressedSize: entry.sizeBytes > 0 ? entry.sizeBytes : undefined,
    });
  }

  const result = await zipWriter.close();
  onProgress?.(entries.length, entries.length, 'Backup complete');
  return result;
}

async function streamEntriesToFileHandle(
  handle: SaveFilePickerHandle,
  filename: string,
  manifestJson: string,
  entries: ZipArchiveEntrySpec[],
  uncompressedBytes: number,
  onProgress?: (completed: number, total: number, currentTitle: string) => void,
): Promise<ExportLibraryBackupResult> {
  ensureZipJsConfigured();
  let fileWritable: FileSystemWritableLike | null = null;
  try {
    fileWritable = await handle.createWritable();
    let compressedBytes = 0;
    const byteCounter = new TransformStream<Uint8Array, Uint8Array>({
      transform(chunk, controller) {
        compressedBytes += chunk.byteLength;
        controller.enqueue(chunk);
      },
    });

    const pipePromise = byteCounter.readable.pipeTo(fileWritable);
    const zipWriter = new ZipWriter(byteCounter.writable, {
      zip64: true,
      bufferedWrite: false,
      keepOrder: true,
      useCompressionStream: typeof CompressionStream === 'function',
    });

    await populateZipWriter(zipWriter, manifestJson, entries, onProgress);
    await pipePromise;

    return {
      ok: true,
      exportedCount: entries.length,
      totalBytes: uncompressedBytes,
      compressedBytes,
      method: 'file-picker-zip',
      filename,
    };
  } catch (err) {
    if (fileWritable && typeof fileWritable.abort === 'function') {
      await fileWritable.abort(err).catch(() => undefined);
    }
    return {
      ok: false,
      exportedCount: 0,
      totalBytes: 0,
      method: 'file-picker-zip',
      error: err instanceof Error ? err.message : 'Failed to stream ZIP backup to file.',
    };
  }
}

async function exportEntriesWithFallbackWriter(
  filename: string,
  manifestJson: string,
  entries: ZipArchiveEntrySpec[],
  uncompressedBytes: number,
  onProgress?: (completed: number, total: number, currentTitle: string) => void,
): Promise<ExportLibraryBackupResult> {
  ensureZipJsConfigured();
  try {
    if (typeof window !== 'undefined' && window.venomElectron?.saveOfflineFile) {
      const zipWriter = new ZipWriter(new Uint8ArrayWriter(), {
        zip64: true,
        bufferedWrite: false,
        keepOrder: true,
        useCompressionStream: typeof CompressionStream === 'function',
      });
      const bytes = await populateZipWriter(zipWriter, manifestJson, entries, onProgress);
      const res = await window.venomElectron.saveOfflineFile(filename, bytes);
      if (!res?.ok) {
        return {
          ok: false,
          exportedCount: 0,
          totalBytes: 0,
          method: 'electron-zip',
          error: 'Could not save ZIP backup to desktop offline folder.',
        };
      }
      return {
        ok: true,
        exportedCount: entries.length,
        totalBytes: uncompressedBytes,
        compressedBytes: bytes.byteLength,
        method: 'electron-zip',
        filename,
      };
    }

    const zipWriter = new ZipWriter(new BlobWriter('application/zip'), {
      zip64: true,
      bufferedWrite: false,
      keepOrder: true,
      useCompressionStream: typeof CompressionStream === 'function',
    });
    const zipBlob = await populateZipWriter(zipWriter, manifestJson, entries, onProgress);
    triggerBrowserBlobDownload(zipBlob, filename);
    return {
      ok: true,
      exportedCount: entries.length,
      totalBytes: uncompressedBytes,
      compressedBytes: zipBlob.size,
      method: 'browser-zip',
      filename,
    };
  } catch (err) {
    return {
      ok: false,
      exportedCount: 0,
      totalBytes: 0,
      method: 'browser-zip',
      error: err instanceof Error ? err.message : 'Failed to build compressed ZIP archive.',
    };
  }
}

export function createOfflineLibraryZipStream(
  records: OfflineMediaRecord[],
  onProgress?: (completed: number, total: number, currentTitle: string) => void,
): OfflineLibraryZipStreamResult {
  ensureZipJsConfigured();
  const { filename, manifestJson, manifestEntries, uncompressedBytes } = buildManifestEntries(
    records,
    (rec) => rec.blob.size || rec.sizeBytes || 0,
  );

  const entries: ZipArchiveEntrySpec[] = records.map((rec, idx) => ({
    archivePath: manifestEntries[idx].filename,
    mtimeMs: rec.createdAt || Date.now(),
    label: rec.title,
    sizeBytes: manifestEntries[idx].sizeBytes,
    createInput: () => createPullBlobStream(rec.blob),
  }));

  const passThrough = new TransformStream<Uint8Array, Uint8Array>();
  const zipWriter = new ZipWriter(passThrough.writable, {
    zip64: true,
    bufferedWrite: false,
    keepOrder: true,
    useCompressionStream: typeof CompressionStream === 'function',
  });

  void populateZipWriter(zipWriter, manifestJson, entries, onProgress).catch((err) => {
    void passThrough.writable.abort(err).catch(() => undefined);
  });

  return {
    stream: passThrough.readable,
    filename,
    manifestJson,
    itemCount: records.length,
    uncompressedBytes,
  };
}

export async function exportOfflineMediaItem(record: OfflineMediaRecord): Promise<ExportFileResult> {
  const filename = sanitizeExportFilename(record.title, record.mimeType, record.id);
  try {
    if (typeof window !== 'undefined' && window.venomElectron?.saveOfflineFile) {
      const bytes = new Uint8Array(await record.blob.arrayBuffer());
      const res = await window.venomElectron.saveOfflineFile(filename, bytes);
      if (!res?.ok) {
        return {
          ok: false,
          filename,
          method: 'electron',
          error: 'Could not save file to desktop folder.',
        };
      }
      return { ok: true, filename, method: 'electron' };
    }

    const showSaveFilePicker = getSaveFilePicker();
    if (showSaveFilePicker) {
      try {
        const handle = await showSaveFilePicker({ suggestedName: filename });
        const writable = await handle.createWritable();
        await createPullBlobStream(record.blob).pipeTo(
          writable as unknown as WritableStream<Uint8Array>,
        );
        return { ok: true, filename, method: 'file-picker' };
      } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') {
          return { ok: false, filename, method: 'file-picker', error: 'Export cancelled.' };
        }
      }
    }

    triggerBrowserBlobDownload(record.blob, filename);
    return { ok: true, filename, method: 'browser-download' };
  } catch (err) {
    return {
      ok: false,
      filename,
      method: 'browser-download',
      error: err instanceof Error ? err.message : 'Failed to export media file.',
    };
  }
}

export async function exportOfflineLibraryAsZip(
  records: OfflineMediaRecord[],
  onProgress?: (completed: number, total: number, currentTitle: string) => void,
): Promise<ExportLibraryBackupResult> {
  if (!records.length) {
    return {
      ok: false,
      exportedCount: 0,
      totalBytes: 0,
      method: 'browser-zip',
      error: 'Offline library is empty — nothing to export.',
    };
  }

  const { filename, manifestJson, manifestEntries, uncompressedBytes } = buildManifestEntries(
    records,
    (rec) => rec.blob.size || rec.sizeBytes || 0,
  );

  const entries: ZipArchiveEntrySpec[] = records.map((rec, idx) => ({
    archivePath: manifestEntries[idx].filename,
    mtimeMs: rec.createdAt || Date.now(),
    label: rec.title,
    sizeBytes: manifestEntries[idx].sizeBytes,
    createInput: () =>
      typeof rec.blob.stream === 'function' ? createPullBlobStream(rec.blob) : new BlobReader(rec.blob),
  }));

  const showSaveFilePicker = getSaveFilePicker();
  if (showSaveFilePicker && !window.venomElectron?.saveOfflineFile) {
    let filePickerHandle: SaveFilePickerHandle | null = null;
    try {
      filePickerHandle = await showSaveFilePicker({
        suggestedName: filename,
        types: [
          {
            description: 'ZIP Archive',
            accept: { 'application/zip': ['.zip'] },
          },
        ],
      });
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') {
        return {
          ok: false,
          exportedCount: 0,
          totalBytes: 0,
          method: 'file-picker-zip',
          error: 'Backup export cancelled.',
        };
      }
      filePickerHandle = null;
    }

    if (filePickerHandle) {
      return streamEntriesToFileHandle(
        filePickerHandle,
        filename,
        manifestJson,
        entries,
        uncompressedBytes,
        onProgress,
      );
    }
  }

  return exportEntriesWithFallbackWriter(filename, manifestJson, entries, uncompressedBytes, onProgress);
}

export async function exportAllOfflineMediaAsZip(
  onProgress?: (completed: number, total: number, currentTitle: string) => void,
): Promise<ExportLibraryBackupResult> {
  const dateStamp = new Date().toISOString().slice(0, 10);
  const suggestedFilename = `TRICK-A4IF-Offline-Backup-${dateStamp}.zip`;

  const showSaveFilePicker = getSaveFilePicker();
  let filePickerHandle: SaveFilePickerHandle | null = null;
  if (showSaveFilePicker && !window.venomElectron?.saveOfflineFile) {
    try {
      filePickerHandle = await showSaveFilePicker({
        suggestedName: suggestedFilename,
        types: [
          {
            description: 'ZIP Archive',
            accept: { 'application/zip': ['.zip'] },
          },
        ],
      });
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') {
        return {
          ok: false,
          exportedCount: 0,
          totalBytes: 0,
          method: 'file-picker-zip',
          error: 'Backup export cancelled.',
        };
      }
      filePickerHandle = null;
    }
  }

  const db = await openDb();
  const metas = await new Promise<StoredOfflineMeta[]>((resolve, reject) => {
    const tx = db.transaction(STORE_OFFLINE, 'readonly');
    const req = tx.objectStore(STORE_OFFLINE).getAll();
    req.onsuccess = () => resolve((req.result as StoredOfflineMeta[]) || []);
    req.onerror = () => reject(req.error);
  });

  const sortedMetas = metas.sort((a, b) => b.createdAt - a.createdAt);
  if (!sortedMetas.length) {
    return {
      ok: false,
      exportedCount: 0,
      totalBytes: 0,
      method: filePickerHandle ? 'file-picker-zip' : 'browser-zip',
      error: 'Offline library is empty — nothing to export.',
    };
  }

  const { filename, manifestJson, manifestEntries, uncompressedBytes } = buildManifestEntries(
    sortedMetas,
    (meta) => meta.sizeBytes || meta.blob?.size || 0,
  );

  const entries: ZipArchiveEntrySpec[] = sortedMetas.map((meta, idx) => ({
    archivePath: manifestEntries[idx].filename,
    mtimeMs: meta.createdAt || Date.now(),
    label: meta.title,
    sizeBytes: manifestEntries[idx].sizeBytes,
    createInput: () => createPullIndexedDbRecordStream(db, meta),
  }));

  if (filePickerHandle) {
    return streamEntriesToFileHandle(
      filePickerHandle,
      filename,
      manifestJson,
      entries,
      uncompressedBytes,
      onProgress,
    );
  }

  return exportEntriesWithFallbackWriter(filename, manifestJson, entries, uncompressedBytes, onProgress);
}

export async function exportOfflineLibraryBackup(
  records?: OfflineMediaRecord[],
  onProgress?: (completed: number, total: number, currentTitle: string) => void,
): Promise<ExportLibraryBackupResult> {
  if (!records) {
    return exportAllOfflineMediaAsZip(onProgress);
  }
  return exportOfflineLibraryAsZip(records, onProgress);
}

const KEY_SAFETY = 'tricka4if_safety_v1';
const KEY_PLAYLISTS = 'tricka4if_playlists_v1';
const KEY_AI_CONFIG = 'tricka4if_ai_config_v1';
const KEY_TOPIC_LOCK = 'tricka4if_topic_lock_v1';
const KEY_APP_LANG = 'tricka4if_app_lang_v1';
const KEY_WATCH_HISTORY = 'tricka4if_watch_history_v1';
const MAX_WATCH_HISTORY_ITEMS = 40;

export const DEFAULT_SAFETY: SafetySettings = {
  safe18Plus: true,
  kidsZone: false,
  islamicMode: false,
  pinHash: null,
  isLocked: false,
  themeMode: 'OLED',
  sleepGuard: false,
  eyeWarmth: 0,
  noiseFilter: false,
  eqPreset: 'FLAT',
  audioBoost: 1,
  hdClarity: true,
  playbackSpeed: 1,
  abLoopA: null,
  abLoopB: null,
  downloadDestination: 'GALLERY_FILES',
  downloadQuality: 'HD_720',
  autoSponsorSkip: false,
  autoQueue: true,
  faceBlurMode: 'OFF',
  blockShorts: false,
  blockFakeVideos: true,
  blockTrailers: true,
  blockRoasting: false,
  blockExplainClickbait: false,
  videoQualityMode: 'AUTO_SMART',
  autoRecoverResolution: true,
  isResolutionLocked: false,
  bilingualCaptions: true,
  priorityChannels: [],
  lockedCategoryId: '',
  verifiedOnly: false,
  countryFilter: 'ALL',
  dubVoiceGender: 'auto',
  dubVoiceSpeed: 1,
  showTopBarLogo: true,
  subscribedChannels: [],
};

export const DEFAULT_AI_CONFIG: AiConfig = {
  name: 'A4IF Personal AI',
  provider: 'GEMINI',
  model: 'gemini-2.5-flash',
  apiKey: '',
  customEndpoint: '',
};

export function loadSafetySettings(): SafetySettings {
  try {
    const raw = localStorage.getItem(KEY_SAFETY);
    if (!raw) return DEFAULT_SAFETY;
    const parsed = JSON.parse(raw) as Partial<SafetySettings>;
    const rawBlur = (parsed as { faceBlurMode?: string }).faceBlurMode;
    const migratedBlur: SafetySettings['faceBlurMode'] =
      rawBlur === 'FACE_ZONE'
        ? 'ALL_FACES'
        : rawBlur === 'WOMEN_FACES' ||
            rawBlur === 'MEN_FACES' ||
            rawBlur === 'ALL_FACES' ||
            rawBlur === 'FULL_BLUR' ||
            rawBlur === 'OFF'
          ? rawBlur
          : 'OFF';
    const rawLocked = typeof parsed.lockedCategoryId === 'string' ? parsed.lockedCategoryId : '';
    const migratedLocked = rawLocked === 'b_farak' ? 'b_praak' : rawLocked;
    const rawCountry = String(parsed.countryFilter || 'ALL').toUpperCase();
    const countryFilter: SafetySettings['countryFilter'] =
      rawCountry === 'ALL' || rawCountry === 'IN' || rawCountry === 'BD' ? rawCountry : 'ALL';
    const rawGender = String(parsed.dubVoiceGender || 'auto').toLowerCase();
    const dubVoiceGender: SafetySettings['dubVoiceGender'] =
      rawGender === 'male' || rawGender === 'female' ? rawGender : 'auto';
    const rawDubSpeed = Number(parsed.dubVoiceSpeed);
    const dubVoiceSpeed =
      Number.isFinite(rawDubSpeed) && rawDubSpeed >= 0.5 && rawDubSpeed <= 2
        ? Math.round(rawDubSpeed * 20) / 20
        : 1;
    const rawQuality = String(parsed.videoQualityMode || 'AUTO_SMART').toUpperCase();
    const videoQualityMode: SafetySettings['videoQualityMode'] =
      rawQuality === 'P1080' ||
      rawQuality === 'P720' ||
      rawQuality === 'P480' ||
      rawQuality === 'P360' ||
      rawQuality === 'AUTO_SMART'
        ? rawQuality
        : 'AUTO_SMART';
    return {
      ...DEFAULT_SAFETY,
      ...parsed,
      faceBlurMode: migratedBlur,
      lockedCategoryId: migratedLocked,
      verifiedOnly: Boolean(parsed.verifiedOnly),
      blockFakeVideos: parsed.blockFakeVideos !== false,
      blockTrailers: parsed.blockTrailers !== false,
      blockRoasting: Boolean(parsed.blockRoasting),
      blockExplainClickbait: Boolean(parsed.blockExplainClickbait),
      videoQualityMode,
      autoRecoverResolution: parsed.autoRecoverResolution !== false,
      isResolutionLocked: Boolean(parsed.isResolutionLocked),
      countryFilter,
      dubVoiceGender,
      dubVoiceSpeed,
      subscribedChannels: Array.isArray(parsed.subscribedChannels)
        ? parsed.subscribedChannels.filter((c): c is string => typeof c === 'string' && c.trim().length > 0)
        : [],
    };
  } catch {
    return DEFAULT_SAFETY;
  }
}

export function loadAppLanguage(): AppLanguage {
  try {
    const raw = (localStorage.getItem(KEY_APP_LANG) || 'en').trim().toLowerCase();
    if (raw === 'bn' || raw === 'hi' || raw === 'ur' || raw === 'en') return raw;
    return 'en';
  } catch {
    return 'en';
  }
}

export function saveAppLanguage(lang: AppLanguage): void {
  try {
    localStorage.setItem(KEY_APP_LANG, lang);
  } catch {
    // ignore
  }
}

export function saveSafetySettings(s: SafetySettings): void {
  try {
    localStorage.setItem(KEY_SAFETY, JSON.stringify(s));
  } catch {
    // ignore storage quota
  }
}

export function loadPlaylists(): PlaylistModel[] {
  try {
    const raw = localStorage.getItem(KEY_PLAYLISTS);
    return raw ? (JSON.parse(raw) as PlaylistModel[]) : [];
  } catch {
    return [];
  }
}

export function savePlaylists(list: PlaylistModel[]): void {
  try {
    localStorage.setItem(KEY_PLAYLISTS, JSON.stringify(list));
  } catch {
    // ignore
  }
}

export function loadAiConfig(): AiConfig {
  try {
    const raw = localStorage.getItem(KEY_AI_CONFIG);
    if (!raw) return DEFAULT_AI_CONFIG;
    const merged = { ...DEFAULT_AI_CONFIG, ...JSON.parse(raw) } as AiConfig;
    if (/^gemini-(?:1\.5|2\.0|3\.[0-9])-flash-lite$/i.test(merged.model)) {
      merged.model = 'gemini-2.5-flash-lite';
    } else if (/^gemini-(?:1\.5|2\.0|3\.[0-9])-flash$/i.test(merged.model)) {
      merged.model = 'gemini-2.5-flash';
    } else if (/^gemini-(?:1\.5-pro|4-[a-z0-9-]+)$/i.test(merged.model)) {
      merged.model = 'gemini-2.5-pro';
    }
    return merged;
  } catch {
    return DEFAULT_AI_CONFIG;
  }
}

export function saveAiConfig(cfg: AiConfig): void {
  try {
    localStorage.setItem(KEY_AI_CONFIG, JSON.stringify(cfg));
  } catch {
    // ignore
  }
}

export function loadTopicLock(): string {
  try {
    return localStorage.getItem(KEY_TOPIC_LOCK) || '';
  } catch {
    return '';
  }
}

export function saveTopicLock(val: string): void {
  try {
    localStorage.setItem(KEY_TOPIC_LOCK, val);
  } catch {
    // ignore
  }
}

export function loadWatchHistory(): WatchHistoryEntry[] {
  try {
    const raw = localStorage.getItem(KEY_WATCH_HISTORY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed
      .filter(
        (entry): entry is WatchHistoryEntry =>
          Boolean(entry) &&
          typeof entry.id === 'string' &&
          entry.id.trim().length > 0 &&
          typeof entry.title === 'string',
      )
      .slice(0, MAX_WATCH_HISTORY_ITEMS);
  } catch {
    return [];
  }
}

export function saveWatchHistory(entries: WatchHistoryEntry[]): void {
  try {
    localStorage.setItem(KEY_WATCH_HISTORY, JSON.stringify(entries.slice(0, MAX_WATCH_HISTORY_ITEMS)));
  } catch {
    // ignore storage quota
  }
}

export function recordWatchHistoryItem(
  existing: WatchHistoryEntry[],
  item: MediaItem,
): WatchHistoryEntry[] {
  if (!item?.id || item.source === 'OFFLINE_LOCAL') return existing;
  const entry: WatchHistoryEntry = {
    id: item.id,
    title: item.title,
    channel: item.channel,
    thumbnailUrl: item.thumbnailUrl || '',
    durationSec: item.durationSec || 0,
    durationText: item.durationText || '',
    viewsText: item.viewsText || '',
    source: item.source,
    watchedAtMs: Date.now(),
  };
  const next = [entry, ...existing.filter((e) => e.id !== item.id)].slice(0, MAX_WATCH_HISTORY_ITEMS);
  saveWatchHistory(next);
  return next;
}

export function clearWatchHistory(): void {
  try {
    localStorage.removeItem(KEY_WATCH_HISTORY);
  } catch {
    // ignore
  }
}

export function formatBytes(bytes: number): string {
  if (bytes >= 1_073_741_824) return `${(bytes / 1_073_741_824).toFixed(2)} GB`;
  if (bytes >= 1_048_576) return `${(bytes / 1_048_576).toFixed(1)} MB`;
  if (bytes >= 1_024) return `${(bytes / 1_024).toFixed(1)} KB`;
  return `${bytes} B`;
}
