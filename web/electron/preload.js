const { contextBridge, ipcRenderer } = require('electron');

function readApiPort() {
  const arg = process.argv.find((item) => item.startsWith('--api-port='));
  if (!arg) return '';
  const port = Number.parseInt(arg.slice('--api-port='.length), 10);
  if (!Number.isFinite(port) || port <= 0 || port > 65535) return '';
  return `http://127.0.0.1:${port}`;
}

const apiBaseUrl = readApiPort();

contextBridge.exposeInMainWorld('venomElectron', {
  apiBaseUrl,
  platform: process.platform,
  isDesktopApp: true,
  probeInstaller: (options) => {
    return ipcRenderer.invoke('venom:probeInstaller', {
      apiBaseUrl: options?.apiBaseUrl || apiBaseUrl,
      type: options?.type,
      rawUrl: options?.rawUrl,
    });
  },
  probeAndDownloadInstaller: (options) => {
    return ipcRenderer.invoke('venom:probeAndDownloadInstaller', {
      downloadId: options?.downloadId,
      apiBaseUrl: options?.apiBaseUrl || apiBaseUrl,
      type: options?.type,
      rawUrl: options?.rawUrl,
      preverifiedAvailability: options?.preverifiedAvailability || null,
      revealInFolder: Boolean(options?.revealInFolder),
    });
  },
  downloadChunkedMedia: (options) => {
    return ipcRenderer.invoke('venom:downloadChunkedMedia', {
      downloadId: options?.downloadId,
      apiBaseUrl: options?.apiBaseUrl || apiBaseUrl,
      proxyUrl: options?.proxyUrl,
      format: options?.format,
      candidateMime: options?.candidateMime,
      filename: options?.filename,
      allowMuxedAudioFallback: Boolean(options?.allowMuxedAudioFallback),
    });
  },
  cancelDownload: (downloadId) => {
    return ipcRenderer.invoke('venom:cancelDownload', String(downloadId || ''));
  },
  onDownloadProgress: (listener) => {
    if (typeof listener !== 'function') return () => {};
    const wrapped = (_event, payload) => listener(payload);
    ipcRenderer.on('venom:downloadProgress', wrapped);
    return () => {
      ipcRenderer.removeListener('venom:downloadProgress', wrapped);
    };
  },
  saveOfflineFile: (filename, bytes) => {
    const safeBytes = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes || []);
    return ipcRenderer.invoke('venom:saveOfflineFile', {
      filename: String(filename || 'media.mp4'),
      bytes: safeBytes,
    });
  },
  toggleMiniAlwaysOnTop: (enabled) => {
    return ipcRenderer.invoke('venom:toggleMiniAlwaysOnTop', Boolean(enabled));
  },
  setAudioKeepAwake: (enabled) => {
    return ipcRenderer.invoke('venom:setAudioKeepAwake', Boolean(enabled));
  },
  openOfflineFolder: () => {
    return ipcRenderer.invoke('venom:openOfflineFolder');
  },
  setMinimizeToTray: (enabled) => {
    return ipcRenderer.invoke('venom:setMinimizeToTray', Boolean(enabled));
  },
  checkAppUpdate: (manifestUrl) => {
    return ipcRenderer.invoke('venom:checkAppUpdate', String(manifestUrl || ''));
  },
  onMediaShortcut: (listener) => {
    if (typeof listener !== 'function') return () => {};
    const wrapped = (_event, payload) => listener(payload);
    ipcRenderer.on('venom:mediaShortcut', wrapped);
    return () => {
      ipcRenderer.removeListener('venom:mediaShortcut', wrapped);
    };
  },
});
