const {
  app,
  BrowserWindow,
  ipcMain,
  shell,
  powerSaveBlocker,
  session,
  Tray,
  Menu,
  globalShortcut,
  nativeImage,
} = require('electron');
const http = require('node:http');
const fsSync = require('node:fs');
const fs = require('node:fs/promises');
const path = require('node:path');
const {
  probeInstallerBuild,
  probeAndDownloadInstallerElectron,
  downloadChunkedVerifiedMediaElectron,
} = require('./downloadHandlers');

// Ensure instant smooth video & background MP3 playback in Windows EXE without Chromium autoplay gates
app.commandLine.appendSwitch('autoplay-policy', 'no-user-gesture-required');

let mainWindow = null;
let appTray = null;
let localApiServer = null;
let localApiPort = 0;
let audioPowerSaveBlockerId = null;
let minimizeToTrayEnabled = false;
let latestUpdateStatusLabel = 'Check for Updates';
const activeDownloads = new Map();

function sendMediaShortcut(action) {
  if (!mainWindow || mainWindow.isDestroyed()) return;
  try {
    mainWindow.webContents.send('venom:mediaShortcut', { action: String(action || '') });
  } catch {
    // ignore closed renderer
  }
}

function setupSystemTrayAndShortcuts() {
  try {
    if (!appTray) {
      const iconPath = path.join(__dirname, 'icon.ico');
      const icon = fsSync.existsSync(iconPath)
        ? nativeImage.createFromPath(iconPath)
        : nativeImage.createEmpty();
      appTray = new Tray(icon);
      appTray.setToolTip('TRICK A4IF TUBE — by TRICK A4IF Team');
      rebuildTrayContextMenu();
      appTray.on('double-click', () => {
        if (!mainWindow || mainWindow.isDestroyed()) return;
        mainWindow.show();
        mainWindow.focus();
      });
    }
  } catch (err) {
    console.warn('Tray init skipped:', err);
  }

  const shortcutBindings = [
    ['MediaPlayPause', 'play_pause'],
    ['MediaNextTrack', 'next'],
    ['MediaPreviousTrack', 'prev'],
    ['CommandOrControl+Shift+P', 'play_pause'],
  ];
  for (const [accelerator, action] of shortcutBindings) {
    try {
      if (!globalShortcut.isRegistered(accelerator)) {
        globalShortcut.register(accelerator, () => sendMediaShortcut(action));
      }
    } catch {
      // OS may reserve specific hardware media key
    }
  }
}

function rebuildTrayContextMenu() {
  if (!appTray) return;
  try {
    const contextMenu = Menu.buildFromTemplate([
      {
        label: 'Show / Hide Player',
        click: () => {
          if (!mainWindow || mainWindow.isDestroyed()) return;
          if (mainWindow.isVisible()) mainWindow.hide();
          else {
            mainWindow.show();
            mainWindow.focus();
          }
        },
      },
      {
        label: `Minimize to Tray: ${minimizeToTrayEnabled ? 'ON' : 'OFF'}`,
        click: () => {
          minimizeToTrayEnabled = !minimizeToTrayEnabled;
          rebuildTrayContextMenu();
        },
      },
      { type: 'separator' },
      { label: 'Play / Pause', click: () => sendMediaShortcut('play_pause') },
      { label: 'Next Video', click: () => sendMediaShortcut('next') },
      { label: 'Previous Video', click: () => sendMediaShortcut('prev') },
      { label: 'Mute / Unmute', click: () => sendMediaShortcut('mute') },
      { type: 'separator' },
      {
        label: latestUpdateStatusLabel,
        click: () => {
          if (!mainWindow || mainWindow.isDestroyed()) return;
          mainWindow.show();
          mainWindow.focus();
          sendMediaShortcut('check_update');
        },
      },
      {
        label: 'Open Offline Folder',
        click: async () => {
          const baseDir = getOfflineDir();
          await fs.mkdir(baseDir, { recursive: true });
          await shell.openPath(baseDir);
        },
      },
      { label: 'Quit TRICK A4IF TUBE', click: () => app.quit() },
    ]);
    appTray.setContextMenu(contextMenu);
  } catch {
    // ignore tray menu rebuild errors
  }
}

function compareSemver(a, b) {
  const parse = (v) =>
    String(v || '0.0.0')
      .replace(/^v/i, '')
      .split('.')
      .slice(0, 3)
      .map((n) => Number.parseInt(n, 10) || 0);
  const pa = parse(a);
  const pb = parse(b);
  for (let i = 0; i < 3; i += 1) {
    if (pa[i] > pb[i]) return 1;
    if (pa[i] < pb[i]) return -1;
  }
  return 0;
}

function isBlockedIpv4Int(num) {
  if (!Number.isInteger(num) || num < 0 || num > 0xffffffff) return true;
  const a = (num >>> 24) & 255;
  const b = (num >>> 16) & 255;
  if (a === 0 || a === 10 || a === 127) return true;
  if (a === 100 && b >= 64 && b <= 127) return true;
  if (a === 169 && b === 254) return true;
  if (a === 172 && b >= 16 && b <= 31) return true;
  if (a === 192 && b === 168) return true;
  if (a === 198 && (b === 18 || b === 19)) return true;
  if (a >= 224) return true;
  return false;
}

function parseIpv4Part(part) {
  if (!part) return null;
  if (/^0x[0-9a-f]+$/i.test(part)) return Number.parseInt(part, 16);
  if (/^0[0-7]+$/.test(part)) return Number.parseInt(part, 8);
  if (/^\d+$/.test(part)) return Number.parseInt(part, 10);
  return null;
}

function parseAlternateIpv4ToInt(host) {
  const parts = host.split('.');
  if (parts.length < 1 || parts.length > 4) return null;
  const nums = parts.map(parseIpv4Part);
  if (nums.some((n) => n === null || !Number.isFinite(n) || n < 0)) return null;
  if (nums.length === 1) return nums[0] <= 0xffffffff ? nums[0] : null;
  if (nums.length === 2) {
    if (nums[0] > 255 || nums[1] > 0xffffff) return null;
    return ((nums[0] << 24) >>> 0) + nums[1];
  }
  if (nums.length === 3) {
    if (nums[0] > 255 || nums[1] > 255 || nums[2] > 0xffff) return null;
    return (((nums[0] << 24) >>> 0) + (nums[1] << 16) + nums[2]) >>> 0;
  }
  if (nums.some((n) => n > 255)) return null;
  return (((nums[0] << 24) >>> 0) + (nums[1] << 16) + (nums[2] << 8) + nums[3]) >>> 0;
}

function isPrivateOrMetadataHost(hostname) {
  const h = String(hostname || '').toLowerCase().trim().replace(/^\[|\]$/g, '').replace(/\.$/, '');
  if (
    !h ||
    h === 'localhost' ||
    h === '0.0.0.0' ||
    h === '::1' ||
    h === '::' ||
    h === 'metadata' ||
    h === 'metadata.google.internal' ||
    h.endsWith('.local') ||
    h.endsWith('.internal') ||
    h.endsWith('.localhost')
  ) {
    return true;
  }
  if (h.includes(':')) {
    const mappedDotted = h.match(/(?:^|:)ffff:(\d{1,3}(?:\.\d{1,3}){3})$/);
    if (mappedDotted) {
      const ipInt = parseAlternateIpv4ToInt(mappedDotted[1]);
      return ipInt === null ? true : isBlockedIpv4Int(ipInt);
    }
    const mappedHex = h.match(/(?:^|:)ffff:([0-9a-f]{1,4}):([0-9a-f]{1,4})$/);
    if (mappedHex) {
      const hi = Number.parseInt(mappedHex[1], 16);
      const lo = Number.parseInt(mappedHex[2], 16);
      return isBlockedIpv4Int((((hi << 16) >>> 0) + lo) >>> 0);
    }
    if (
      /^0*:0*:0*:0*:0*:0*:0*:(?:0|1)$/.test(h) ||
      h.startsWith('::ffff:') ||
      h.startsWith('fc') ||
      h.startsWith('fd') ||
      /^fe[89ab]/.test(h) ||
      h.startsWith('ff')
    ) {
      return true;
    }
    return false;
  }
  const ipv4Int = parseAlternateIpv4ToInt(h);
  if (ipv4Int !== null) return isBlockedIpv4Int(ipv4Int);
  return false;
}

function isSafePublicHttpsUrl(rawUrl) {
  try {
    const parsed = new URL(String(rawUrl || '').trim());
    if (parsed.protocol !== 'https:' || parsed.username || parsed.password) return false;
    if (parsed.port && parsed.port !== '443') return false;
    if (isPrivateOrMetadataHost(parsed.hostname)) return false;
    return true;
  } catch {
    return false;
  }
}

function isTrustedIpcEvent(event) {
  const frameUrl = String(event?.senderFrame?.url || event?.sender?.getURL?.() || '').trim();
  if (!frameUrl) return false;
  try {
    const parsed = new URL(frameUrl);
    if (parsed.protocol === 'file:') return true;
    return isSafeLocalOrigin(parsed.origin);
  } catch {
    return false;
  }
}

function setAudioKeepAwakeState(enabled) {
  if (enabled) {
    if (audioPowerSaveBlockerId === null || !powerSaveBlocker.isStarted(audioPowerSaveBlockerId)) {
      audioPowerSaveBlockerId = powerSaveBlocker.start('prevent-app-suspension');
    }
    return true;
  }
  if (audioPowerSaveBlockerId !== null) {
    if (powerSaveBlocker.isStarted(audioPowerSaveBlockerId)) {
      powerSaveBlocker.stop(audioPowerSaveBlockerId);
    }
    audioPowerSaveBlockerId = null;
  }
  return false;
}

function resolveModuleHandler(candidates) {
  for (const candidate of candidates) {
    try {
      const mod = require(candidate);
      if (typeof mod === 'function') return mod;
      if (mod && typeof mod.default === 'function') return mod.default;
    } catch {
      // try next path
    }
  }
  return null;
}

function loadApiHandler() {
  const handler = resolveModuleHandler([
    path.join(process.resourcesPath || '', 'api', 'yt.js'),
    path.resolve(__dirname, '..', '..', 'api', 'yt.js'),
    path.resolve(__dirname, '..', '..', 'web', 'api', 'yt.js'),
    path.resolve(__dirname, '..', 'api', 'yt.js'),
  ]);
  if (!handler) {
    throw new Error('Unable to locate api/yt.js handler for Electron desktop backend.');
  }
  return handler;
}

function loadDownloadHandler() {
  return resolveModuleHandler([
    path.join(process.resourcesPath || '', 'api', 'download.js'),
    path.resolve(__dirname, '..', '..', 'api', 'download.js'),
    path.resolve(__dirname, '..', '..', 'web', 'api', 'download.js'),
    path.resolve(__dirname, '..', 'api', 'download.js'),
  ]);
}

function getOfflineDir() {
  return path.resolve(app.getPath('userData'), 'offline_media');
}

function getInstallerDownloadsDir() {
  try {
    return path.resolve(app.getPath('downloads'));
  } catch {
    return getOfflineDir();
  }
}

function resolvePreloadScriptPath() {
  const jsPath = path.join(__dirname, 'preload.js');
  if (fsSync.existsSync(jsPath)) return jsPath;
  return path.join(__dirname, 'preload.cjs');
}

function isSafeLocalOrigin(origin) {
  if (!origin || origin === 'null') return false;
  if (origin.startsWith('file://')) return true;
  try {
    const parsed = new URL(origin);
    if (parsed.protocol !== 'http:') return false;
    const host = parsed.hostname.toLowerCase();
    if (host !== '127.0.0.1' && host !== 'localhost') return false;
    return localApiPort > 0 && Number(parsed.port) === localApiPort;
  } catch {
    return false;
  }
}

const STATIC_MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.mjs': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.ico': 'image/x-icon',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
  '.ttf': 'font/ttf',
  '.wasm': 'application/wasm',
};

function getDistDir() {
  return path.resolve(__dirname, '..', 'dist');
}

function isAllowedOAuthPopupUrl(rawUrl) {
  try {
    const parsed = new URL(rawUrl);
    if (
      parsed.protocol === 'http:' &&
      (parsed.hostname === '127.0.0.1' || parsed.hostname === 'localhost')
    ) {
      return true;
    }
    if (parsed.protocol !== 'https:') return false;
    const host = parsed.hostname.toLowerCase();
    return (
      host === 'accounts.google.com' ||
      host.endsWith('.firebaseapp.com') ||
      host.endsWith('.web.app') ||
      host === 'apis.google.com'
    );
  } catch {
    return false;
  }
}

async function tryServeDistAsset(reqUrl, req, res) {
  if (req.method !== 'GET' && req.method !== 'HEAD') {
    return false;
  }
  const distRoot = getDistDir();
  let relPath = '';
  try {
    relPath = decodeURIComponent(reqUrl.pathname || '/').replace(/^\/+/, '');
  } catch {
    res.statusCode = 400;
    res.end('Bad Request');
    return true;
  }
  if (relPath.includes('\0') || relPath.includes('..')) {
    res.statusCode = 403;
    res.end('Forbidden');
    return true;
  }

  const candidatePath = relPath
    ? path.resolve(distRoot, relPath)
    : path.join(distRoot, 'index.html');
  if (candidatePath !== distRoot && !candidatePath.startsWith(distRoot + path.sep)) {
    res.statusCode = 403;
    res.end('Forbidden');
    return true;
  }

  let fileToServe = candidatePath;
  try {
    const stat = await fs.stat(fileToServe);
    if (stat.isDirectory()) {
      fileToServe = path.join(fileToServe, 'index.html');
      await fs.stat(fileToServe);
    }
  } catch {
    if (path.extname(relPath)) {
      return false;
    }
    fileToServe = path.join(distRoot, 'index.html');
    try {
      await fs.stat(fileToServe);
    } catch {
      return false;
    }
  }

  const ext = path.extname(fileToServe).toLowerCase();
  res.statusCode = 200;
  res.setHeader('Content-Type', STATIC_MIME_TYPES[ext] || 'application/octet-stream');
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Content-Security-Policy', "frame-ancestors 'none'");
  res.setHeader('Cross-Origin-Opener-Policy', 'same-origin-allow-popups');
  res.setHeader('Cross-Origin-Resource-Policy', 'same-origin');
  res.setHeader('Referrer-Policy', 'strict-origin-when-cross-origin');
  res.setHeader('Permissions-Policy', 'camera=(), microphone=(), geolocation=()');
  res.setHeader(
    'Cache-Control',
    ext === '.html' ? 'no-cache' : 'public, max-age=31536000, immutable',
  );
  if (req.method === 'HEAD') {
    res.end();
    return true;
  }
  const data = await fs.readFile(fileToServe);
  res.end(data);
  return true;
}

async function startLocalApiServer() {
  const ytHandler = loadApiHandler();
  const downloadHandler = loadDownloadHandler();

  return new Promise((resolve, reject) => {
    const server = http.createServer(async (req, res) => {
      const origin = String(req.headers.origin || '');
      if (isSafeLocalOrigin(origin)) {
        res.setHeader('Access-Control-Allow-Origin', origin);
        res.setHeader('Vary', 'Origin');
        res.setHeader('Access-Control-Allow-Methods', 'GET, HEAD, POST, OPTIONS');
        res.setHeader('Access-Control-Allow-Headers', 'Content-Type, Range, Accept');
        res.setHeader(
          'Access-Control-Expose-Headers',
          'Content-Length, Content-Range, Accept-Ranges, Content-Type, Content-Disposition, X-Resolved-Media-Mime, X-Upstream-Content-Type, X-Mirror-Host, X-Rate-Limited, X-Probe-Latency-Ms, X-Edge-Cache, X-Edge-Colo',
        );
      }

      if (req.method === 'OPTIONS') {
        res.statusCode = 204;
        res.end();
        return;
      }

      const reqUrl = new URL(req.url || '/', 'http://127.0.0.1');
      if (reqUrl.pathname === '/api/yt') {
        req.query = Object.fromEntries(reqUrl.searchParams.entries());
        try {
          await ytHandler(req, res);
        } catch (err) {
          if (!res.headersSent) {
            res.statusCode = 500;
            res.setHeader('Content-Type', 'application/json; charset=utf-8');
            res.end(
              JSON.stringify({
                ok: false,
                error: 'Local API failure',
              }),
            );
          }
        }
        return;
      }

      const downloadShortcutTypes = {
        '/api/download/apk': 'apk',
        '/api/download/exe': 'exe',
        '/api/download/exe-portable': 'exe-portable',
      };
      if (
        reqUrl.pathname === '/api/download' ||
        reqUrl.pathname === '/api/download/proxy' ||
        Object.prototype.hasOwnProperty.call(downloadShortcutTypes, reqUrl.pathname)
      ) {
        req.query = Object.fromEntries(reqUrl.searchParams.entries());
        if (!req.query.type && downloadShortcutTypes[reqUrl.pathname]) {
          req.query.type = downloadShortcutTypes[reqUrl.pathname];
        }
        try {
          if (downloadHandler) {
            await downloadHandler(req, res);
          } else {
            if (!req.query.action) req.query.action = 'version';
            await ytHandler(req, res);
          }
        } catch (err) {
          if (!res.headersSent) {
            res.statusCode = 500;
            res.setHeader('Content-Type', 'application/json; charset=utf-8');
            res.end(
              JSON.stringify({
                ok: false,
                error: 'Installer download error',
              }),
            );
          }
        }
        return;
      }

      if (!reqUrl.pathname.startsWith('/api/')) {
        try {
          const served = await tryServeDistAsset(reqUrl, req, res);
          if (served) return;
        } catch (err) {
          if (!res.headersSent) {
            res.statusCode = 500;
            res.end('Static asset error');
          }
          return;
        }
      }

      res.statusCode = 404;
      res.setHeader('Content-Type', 'application/json; charset=utf-8');
      res.end(JSON.stringify({ ok: false, error: 'Not found' }));
    });

    server.on('error', reject);
    server.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      if (!addr || typeof addr === 'string') {
        reject(new Error('Failed to bind local API port'));
        return;
      }
      localApiServer = server;
      localApiPort = addr.port;
      resolve(addr.port);
    });
  });
}

function createWindow(apiPort) {
  mainWindow = new BrowserWindow({
    width: 1320,
    height: 860,
    minWidth: 900,
    minHeight: 620,
    backgroundColor: '#05050A',
    title: 'TRICK A4IF TUBE — Powered by TRICK A4IF',
    autoHideMenuBar: true,
    webPreferences: {
      preload: resolvePreloadScriptPath(),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      webSecurity: true,
      backgroundThrottling: false,
      additionalArguments: [`--api-port=${apiPort}`],
    },
  });

  // Deny unexpected OS/hardware permission requests from embedded web content by default
  if (session?.defaultSession?.setPermissionRequestHandler) {
    session.defaultSession.setPermissionRequestHandler((_webContents, permission, callback) => {
      const allowed = new Set(['fullscreen', 'clipboard-sanitized-write', 'mediaKeySystem']);
      callback(allowed.has(permission));
    });
  }

  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (isAllowedOAuthPopupUrl(url)) {
      return {
        action: 'allow',
        overrideBrowserWindowOptions: {
          width: 520,
          height: 680,
          autoHideMenuBar: true,
          webPreferences: {
            contextIsolation: true,
            nodeIntegration: false,
            sandbox: true,
            webSecurity: true,
          },
        },
      };
    }
    if (isSafePublicHttpsUrl(url)) {
      shell.openExternal(new URL(url).toString());
    }
    return { action: 'deny' };
  });

  mainWindow.webContents.on('will-navigate', (event, targetUrl) => {
    try {
      const parsed = new URL(targetUrl);
      const devUrlRaw = process.env.ELECTRON_DEV_URL || '';
      const allowedDevOrigin = /^http:\/\/(127\.0\.0\.1|localhost):\d+/.test(devUrlRaw)
        ? new URL(devUrlRaw).origin
        : '';
      const isLocalApp =
        isSafeLocalOrigin(parsed.origin) ||
        (Boolean(allowedDevOrigin) && parsed.origin === allowedDevOrigin);
      if (isLocalApp || isAllowedOAuthPopupUrl(targetUrl)) {
        return;
      }
      event.preventDefault();
      if (isSafePublicHttpsUrl(targetUrl)) {
        shell.openExternal(parsed.toString());
      }
    } catch {
      event.preventDefault();
    }
  });

  try {
    const ses = mainWindow.webContents.session;
    ses.webRequest.onHeadersReceived(
      { urls: [`http://127.0.0.1:${apiPort}/*`, `http://localhost:${apiPort}/*`] },
      (details, callback) => {
        callback({
          responseHeaders: {
            ...details.responseHeaders,
            'X-Content-Type-Options': ['nosniff'],
            'Referrer-Policy': ['strict-origin-when-cross-origin'],
            'X-Frame-Options': ['DENY'],
            'Content-Security-Policy': ["frame-ancestors 'none'"],
            'Cross-Origin-Opener-Policy': ['same-origin-allow-popups'],
            'Cross-Origin-Resource-Policy': ['same-origin'],
            'Permissions-Policy': ['camera=(), microphone=(), geolocation=()'],
          },
        });
      },
    );
  } catch {
    // ignore if webRequest unavailable in constrained environment
  }

  const devUrl = process.env.ELECTRON_DEV_URL;
  if (devUrl && /^http:\/\/(127\.0\.0\.1|localhost):\d+/.test(devUrl)) {
    mainWindow.loadURL(devUrl);
  } else {
    mainWindow.loadURL(`http://127.0.0.1:${apiPort}/`);
  }

  mainWindow.on('minimize', (event) => {
    if (minimizeToTrayEnabled && appTray && !mainWindow.isDestroyed()) {
      event.preventDefault();
      mainWindow.hide();
    }
  });

  mainWindow.on('closed', () => {
    setAudioKeepAwakeState(false);
    for (const controller of activeDownloads.values()) {
      controller.abort();
    }
    activeDownloads.clear();
    mainWindow = null;
  });
}

function getEffectiveApiBase(requestedBase) {
  const localBase = localApiPort > 0 ? `http://127.0.0.1:${localApiPort}` : '';
  const clean = String(requestedBase || '').trim().replace(/\/+$/, '');
  if (!clean) return localBase;
  try {
    const parsed = new URL(clean);
    if (parsed.username || parsed.password) return localBase;
    const host = parsed.hostname.toLowerCase();
    // Allow our own local Electron API server
    if (
      parsed.protocol === 'http:' &&
      (host === '127.0.0.1' || host === 'localhost') &&
      localApiPort > 0 &&
      Number(parsed.port) === localApiPort
    ) {
      return localBase;
    }
    // Only allow public HTTPS origins (reject private/loopback/link-local hosts)
    if (parsed.protocol !== 'https:') return localBase;
    if (isPrivateOrMetadataHost(host)) {
      return localBase;
    }
    return `${parsed.protocol}//${parsed.host}`;
  } catch {
    return localBase;
  }
}

function getPublicFallbackApiBase() {
  const envBase = String(process.env.TRICK_A4IF_PUBLIC_API_BASE || '').trim().replace(/\/+$/, '');
  if (envBase && /^https:\/\//i.test(envBase)) return envBase;
  return '';
}

function emitRendererProgress(sender, downloadId, payload) {
  if (!sender || sender.isDestroyed()) return;
  try {
    sender.send('venom:downloadProgress', {
      downloadId,
      ...payload,
    });
  } catch {
    // ignore closed renderer
  }
}

ipcMain.handle('venom:probeInstaller', async (event, payload) => {
  if (!isTrustedIpcEvent(event) || !payload || typeof payload !== 'object') {
    return { ok: false, error: 'Blocked untrusted IPC request' };
  }
  const safeType = ['apk', 'exe', 'exe-portable'].includes(String(payload.type || ''))
    ? String(payload.type)
    : 'apk';
  return probeInstallerBuild({
    apiBaseUrl: getEffectiveApiBase(payload.apiBaseUrl),
    fallbackApiBaseUrl: getPublicFallbackApiBase(),
    type: safeType,
    rawUrl: typeof payload.rawUrl === 'string' && isSafePublicHttpsUrl(payload.rawUrl) ? payload.rawUrl : '',
  });
});

ipcMain.handle('venom:probeAndDownloadInstaller', async (event, payload) => {
  if (!isTrustedIpcEvent(event) || !payload || typeof payload !== 'object') {
    return { ok: false, error: 'Blocked untrusted IPC request' };
  }
  const downloadId = String(payload.downloadId || `inst_${Date.now()}`).replace(/[^a-zA-Z0-9_-]/g, '').slice(0, 64);
  const controller = new AbortController();
  activeDownloads.set(downloadId, controller);
  try {
    const result = await probeAndDownloadInstallerElectron({
      apiBaseUrl: getEffectiveApiBase(payload?.apiBaseUrl),
      fallbackApiBaseUrl: getPublicFallbackApiBase(),
      type: payload?.type,
      rawUrl: payload?.rawUrl,
      preverifiedAvailability: payload?.preverifiedAvailability || null,
      destinationDir: getInstallerDownloadsDir(),
      signal: controller.signal,
      onProgress: (progress) => emitRendererProgress(event.sender, downloadId, progress),
    });
    if (result.ok && result.path && payload?.revealInFolder) {
      shell.showItemInFolder(result.path);
    }
    return result;
  } finally {
    activeDownloads.delete(downloadId);
  }
});

ipcMain.handle('venom:downloadChunkedMedia', async (event, payload) => {
  if (!isTrustedIpcEvent(event) || !payload || typeof payload !== 'object') {
    return { ok: false, error: 'Blocked untrusted IPC request' };
  }
  const downloadId = String(payload.downloadId || `media_${Date.now()}`).replace(/[^a-zA-Z0-9_-]/g, '').slice(0, 64);
  const rawProxyUrl = String(payload?.proxyUrl || '').trim();
  const base = getEffectiveApiBase(payload?.apiBaseUrl);
  const resolvedProxyUrl = rawProxyUrl.startsWith('/')
    ? `${base}${rawProxyUrl}`
    : rawProxyUrl;

  const localPrefix = localApiPort > 0 ? `http://127.0.0.1:${localApiPort}/api/yt?` : '';
  if (!resolvedProxyUrl.startsWith(`${base}/api/yt?`) && (!localPrefix || !resolvedProxyUrl.startsWith(localPrefix))) {
    return { ok: false, error: 'Blocked untrusted desktop proxy URL' };
  }

  const controller = new AbortController();
  activeDownloads.set(downloadId, controller);
  try {
    return await downloadChunkedVerifiedMediaElectron({
      proxyUrl: resolvedProxyUrl,
      format: payload?.format === 'mp4' ? 'mp4' : 'mp3',
      candidateMime: String(payload?.candidateMime || ''),
      filename: String(payload?.filename || 'media'),
      destinationDir: getOfflineDir(),
      allowMuxedAudioFallback: Boolean(payload?.allowMuxedAudioFallback),
      signal: controller.signal,
      onProgress: (progress) => emitRendererProgress(event.sender, downloadId, progress),
    });
  } finally {
    activeDownloads.delete(downloadId);
  }
});

ipcMain.handle('venom:cancelDownload', async (_event, downloadId) => {
  const key = String(downloadId || '');
  const controller = activeDownloads.get(key);
  if (controller) {
    controller.abort();
    activeDownloads.delete(key);
    return true;
  }
  return false;
});

ipcMain.handle('venom:saveOfflineFile', async (event, payload) => {
  if (!isTrustedIpcEvent(event) || !payload || typeof payload !== 'object') {
    return { ok: false, error: 'Blocked untrusted IPC request' };
  }
  try {
    const rawName = String(payload?.filename || 'media.mp4');
    const safeBaseName = path
      .basename(rawName)
      .replace(/[^a-zA-Z0-9._-]/g, '_')
      .replace(/^\.+/, '')
      .slice(0, 120);

    if (!safeBaseName) {
      return { ok: false, error: 'Invalid filename' };
    }

    const bytes = payload?.bytes;
    if (!(bytes instanceof Uint8Array) && !Buffer.isBuffer(bytes)) {
      return { ok: false, error: 'Invalid binary payload' };
    }

    const MAX_IPC_SAVE_BYTES = 256 * 1024 * 1024;
    if (bytes.byteLength > MAX_IPC_SAVE_BYTES) {
      return { ok: false, error: 'Offline payload exceeds maximum allowed size.' };
    }

    const allowedMediaExts = new Set(['.m4a', '.mp3', '.aac', '.ogg', '.webm', '.mp4', '.ts', '.mkv']);
    const ext = path.extname(safeBaseName).toLowerCase();
    const finalName = allowedMediaExts.has(ext) ? safeBaseName : `${safeBaseName}.m4a`;

    const baseDir = getOfflineDir();
    await fs.mkdir(baseDir, { recursive: true });

    const resolvedTarget = path.resolve(baseDir, finalName);
    if (!resolvedTarget.startsWith(baseDir + path.sep)) {
      return { ok: false, error: 'Blocked unsafe file path' };
    }

    const buf = Buffer.from(bytes);
    await fs.writeFile(resolvedTarget, buf);
    return { ok: true, path: resolvedTarget, filename: finalName, bytesWritten: buf.byteLength };
  } catch (err) {
    return {
      ok: false,
      error: err instanceof Error ? err.message : 'Failed to save offline file',
    };
  }
});

ipcMain.handle('venom:toggleMiniAlwaysOnTop', async (_event, enabled) => {
  const flag = Boolean(enabled);
  if (mainWindow && !mainWindow.isDestroyed()) {
    mainWindow.setAlwaysOnTop(flag, 'floating');
    return mainWindow.isAlwaysOnTop();
  }
  return false;
});

ipcMain.handle('venom:setAudioKeepAwake', async (_event, enabled) => {
  return setAudioKeepAwakeState(Boolean(enabled));
});

ipcMain.handle('venom:openOfflineFolder', async () => {
  const baseDir = getOfflineDir();
  await fs.mkdir(baseDir, { recursive: true });
  await shell.openPath(baseDir);
});

ipcMain.handle('venom:setMinimizeToTray', async (_event, enabled) => {
  minimizeToTrayEnabled = Boolean(enabled);
  rebuildTrayContextMenu();
  return minimizeToTrayEnabled;
});

ipcMain.handle('venom:checkAppUpdate', async (_event, manifestUrlRaw) => {
  const currentVersion = app.getVersion() || '0.0.0';
  const manifestUrl = String(
    manifestUrlRaw || process.env.TRICK_A4IF_UPDATE_MANIFEST_URL || '',
  ).trim();
  if (!manifestUrl) {
    return {
      ok: false,
      currentVersion,
      updateAvailable: false,
      error: 'No HTTPS release manifest URL configured.',
    };
  }
  if (!isSafePublicHttpsUrl(manifestUrl)) {
    return {
      ok: false,
      currentVersion,
      updateAvailable: false,
      error: 'Update manifest URL must be a public HTTPS URL.',
    };
  }
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 8000);
  try {
    const res = await fetch(manifestUrl, {
      method: 'GET',
      headers: { Accept: 'application/json' },
      signal: controller.signal,
    });
    if (!res.ok) {
      return {
        ok: false,
        currentVersion,
        updateAvailable: false,
        error: `Manifest HTTP ${res.status}`,
      };
    }
    const data = await res.json();
    const latestVersion = String(data?.version || data?.latestVersion || '').trim();
    const downloadUrl = String(data?.downloadUrl || data?.exeDownloadUrl || '').trim();
    const notes = String(data?.notes || '').trim().slice(0, 400);
    if (!latestVersion) {
      return {
        ok: false,
        currentVersion,
        updateAvailable: false,
        error: 'Release manifest missing version field.',
      };
    }
    const updateAvailable = compareSemver(latestVersion, currentVersion) > 0;
    latestUpdateStatusLabel = updateAvailable
      ? `Update Available: v${latestVersion}`
      : `Up to date (v${currentVersion})`;
    rebuildTrayContextMenu();
    return {
      ok: true,
      currentVersion,
      latestVersion,
      updateAvailable,
      downloadUrl: isSafePublicHttpsUrl(downloadUrl) ? downloadUrl : '',
      notes,
    };
  } catch (err) {
    return {
      ok: false,
      currentVersion,
      updateAvailable: false,
      error: err instanceof Error ? err.message : 'Update check failed.',
    };
  } finally {
    clearTimeout(timeout);
  }
});

app.whenReady().then(async () => {
  if (process.platform === 'win32') {
    app.setAppUserModelId('com.tricka4if.tube');
  }
  try {
    // Prevent YouTube Error 153 inside Electron (127.0.0.1 origin) by sending a clean Referer on embed requests
    session.defaultSession.webRequest.onBeforeSendHeaders(
      {
        urls: [
          'https://www.youtube-nocookie.com/*',
          'https://www.youtube.com/embed/*',
          'https://youtube.com/embed/*',
        ],
      },
      (details, callback) => {
        const nextHeaders = { ...details.requestHeaders };
        const ref = String(nextHeaders.Referer || nextHeaders.referer || '');
        if (!ref || ref.startsWith('http://127.0.0.1:') || ref.startsWith('http://localhost:')) {
          nextHeaders.Referer = 'https://www.youtube-nocookie.com/';
          delete nextHeaders.referer;
        }
        callback({ requestHeaders: nextHeaders });
      },
    );
  } catch (err) {
    console.warn('Electron embed header hook skipped:', err);
  }
  try {
    const port = await startLocalApiServer();
    createWindow(port);
    setupSystemTrayAndShortcuts();
  } catch (err) {
    console.error('Electron bootstrap error:', err);
    app.quit();
  }

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0 && localApiPort > 0) {
      createWindow(localApiPort);
    }
  });
});

app.on('will-quit', () => {
  try {
    globalShortcut.unregisterAll();
  } catch {
    // ignore
  }
  if (appTray) {
    try {
      appTray.destroy();
    } catch {
      // ignore
    }
    appTray = null;
  }
});

app.on('window-all-closed', () => {
  setAudioKeepAwakeState(false);
  for (const controller of activeDownloads.values()) {
    controller.abort();
  }
  activeDownloads.clear();
  if (localApiServer) {
    localApiServer.close();
    localApiServer = null;
  }
  if (process.platform !== 'darwin') {
    app.quit();
  }
});
