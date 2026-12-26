import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';
import {
  resolveFinalDownloadMetadata,
  isMetadataCompatibleWithFormat,
  parseMp4FtypBrands,
  hasAudioOnlyMp4Brand,
  hasAudioOnlyCodecParam,
  selectDownloadCandidates,
} from '../src/utils/downloadFormat.ts';

const require = createRequire(import.meta.url);
const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, '..', '..');

const downloadHandler = require(path.join(repoRoot, 'api', 'download.js'));
const webDownloadHandler = require(path.join(repoRoot, 'web', 'api', 'download.js'));
const ytHandler = require(path.join(repoRoot, 'api', 'yt.js'));

function createMockRes() {
  const headers = {};
  const chunks = [];
  const res = {
    statusCode: 200,
    headersSent: false,
    writableEnded: false,
    destroyed: false,
    on: () => {},
    once: () => {},
    off: () => {},
    removeListener: () => {},
    setHeader(k, v) {
      headers[String(k).toLowerCase()] = v;
    },
    writeHead(s, h) {
      res.statusCode = s;
      res.headersSent = true;
      Object.entries(h || {}).forEach(([k, v]) => {
        headers[String(k).toLowerCase()] = v;
      });
    },
    status(s) {
      res.statusCode = s;
      return {
        json(obj) {
          chunks.push(Buffer.from(JSON.stringify(obj), 'utf8'));
          res.writableEnded = true;
        },
        send(b) {
          chunks.push(Buffer.isBuffer(b) ? b : Buffer.from(String(b), 'utf8'));
          res.writableEnded = true;
        },
      };
    },
    write(chunk) {
      res.headersSent = true;
      chunks.push(Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk));
      return true;
    },
    end(chunk) {
      res.headersSent = true;
      if (chunk) {
        chunks.push(Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk));
      }
      res.writableEnded = true;
    },
    get headers() {
      return headers;
    },
    get bodyBuffer() {
      return Buffer.concat(chunks);
    },
    get bodyText() {
      return Buffer.concat(chunks).toString('utf8');
    },
  };
  return res;
}

test('APK & EXE installer proxy signs opaque tokens, checks availability, verifies PK/MZ magic, and never leaks GitHub URLs', async () => {
  const origFetch = global.fetch;
  downloadHandler._internal.clearCache();

  try {
    const fakeApk = Buffer.concat([Buffer.from([0x50, 0x4b, 0x03, 0x04]), Buffer.alloc(2048, 0x41)]);
    const fakeExe = Buffer.concat([Buffer.from([0x4d, 0x5a, 0x90, 0x00]), Buffer.alloc(2048, 0x42)]);

    global.fetch = async (url, init = {}) => {
      const u = String(url);
      if (u.includes('api.github.com/repos/') && u.includes('/releases')) {
        return new Response(
          JSON.stringify({
            draft: false,
            assets: [
              {
                name: 'TRICK-A4IF-TUBE-Android.apk',
                browser_download_url: 'https://github.com/example/private/releases/download/latest/TRICK-A4IF-TUBE-Android.apk',
                url: 'https://api.github.com/repos/example/private/releases/assets/101',
                size: fakeApk.length,
              },
              {
                name: 'TRICK-A4IF-TUBE-Setup.exe',
                browser_download_url: 'https://github.com/example/private/releases/download/latest/TRICK-A4IF-TUBE-Setup.exe',
                url: 'https://api.github.com/repos/example/private/releases/assets/102',
                size: fakeExe.length,
              },
            ],
          }),
          { status: 200, headers: { 'content-type': 'application/json' } },
        );
      }
      if (u.endsWith('.apk')) {
        if (init.method === 'HEAD') {
          return new Response(null, {
            status: 200,
            headers: {
              'content-type': 'application/vnd.android.package-archive',
              'content-length': String(fakeApk.length),
            },
          });
        }
        return new Response(fakeApk, {
          status: 200,
          headers: {
            'content-type': 'application/vnd.android.package-archive',
            'content-length': String(fakeApk.length),
          },
        });
      }
      if (u.endsWith('.exe')) {
        if (init.method === 'HEAD') {
          return new Response(null, {
            status: 200,
            headers: {
              'content-type': 'application/octet-stream',
              'content-length': String(fakeExe.length),
            },
          });
        }
        return new Response(fakeExe, {
          status: 200,
          headers: {
            'content-type': 'application/octet-stream',
            'content-length': String(fakeExe.length),
          },
        });
      }
      return new Response('not found', { status: 404 });
    };

    // 1. Probe APK availability -> returns signedRef & proxyPath with zero github URLs
    const probeRes = createMockRes();
    await downloadHandler(
      { method: 'GET', url: '/api/download?type=apk&probe=1', query: { type: 'apk', probe: '1' }, headers: {} },
      probeRes,
    );
    assert.equal(probeRes.statusCode, 200);
    const probeText = probeRes.bodyText;
    assert.ok(!probeText.toLowerCase().includes('github.com'), 'Probe response must never expose github.com');
    assert.ok(!probeText.toLowerCase().includes('githubusercontent'), 'Probe response must never expose githubusercontent');
    const probeJson = JSON.parse(probeText);
    assert.equal(probeJson.available, true);
    assert.equal(probeJson.status, 'available');
    assert.ok(probeJson.proxyPath.startsWith('/api/download/proxy?url='));

    // 2. Tampered proxy token -> HTTP 403
    const badTokenRes = createMockRes();
    await downloadHandler(
      {
        method: 'GET',
        url: '/api/download/proxy?url=v1.tampered.badsignature',
        query: { url: 'v1.tampered.badsignature' },
        headers: {},
      },
      badTokenRes,
    );
    assert.equal(badTokenRes.statusCode, 403);

    // 3. Valid signed proxy URL streams verified APK bytes (PK magic) without leaking upstream headers
    const signedUrlParam = new URL(probeJson.proxyPath, 'https://localhost').searchParams.get('url');
    const apkRes = createMockRes();
    await downloadHandler(
      {
        method: 'GET',
        url: probeJson.proxyPath,
        query: { url: signedUrlParam },
        headers: {},
      },
      apkRes,
    );
    assert.equal(apkRes.statusCode, 200);
    assert.equal(apkRes.bodyBuffer[0], 0x50);
    assert.equal(apkRes.bodyBuffer[1], 0x4b);
    assert.equal(apkRes.bodyBuffer.length, fakeApk.length);
    assert.ok(!JSON.stringify(apkRes.headers).toLowerCase().includes('github'));

    // 4. EXE proxy stream verifies MZ magic
    const exeProbeRes = createMockRes();
    await downloadHandler(
      { method: 'GET', url: '/api/download?type=exe&probe=1', query: { type: 'exe', probe: '1' }, headers: {} },
      exeProbeRes,
    );
    const exeProbeJson = JSON.parse(exeProbeRes.bodyText);
    assert.equal(exeProbeJson.available, true);
    const exeToken = new URL(exeProbeJson.proxyPath, 'https://localhost').searchParams.get('url');
    const exeRes = createMockRes();
    await downloadHandler(
      { method: 'GET', url: exeProbeJson.proxyPath, query: { url: exeToken }, headers: {} },
      exeRes,
    );
    assert.equal(exeRes.statusCode, 200);
    assert.equal(exeRes.bodyBuffer[0], 0x4d);
    assert.equal(exeRes.bodyBuffer[1], 0x5a);
    assert.equal(exeRes.bodyBuffer.length, fakeExe.length);

    // 5. Busy server returns clear Service Busy status without leaking internal URLs
    downloadHandler._internal.clearCache();
    global.fetch = async () => new Response('rate limited', { status: 503 });
    const busyRes = createMockRes();
    await downloadHandler(
      { method: 'GET', url: '/api/download?type=apk&probe=1', query: { type: 'apk', probe: '1' }, headers: {} },
      busyRes,
    );
    const busyJson = JSON.parse(busyRes.bodyText);
    assert.equal(busyJson.available, false);
    assert.equal(busyJson.busy, true);
    assert.equal(busyJson.status, 'busy');
    assert.ok(!busyRes.bodyText.toLowerCase().includes('github'));

    // 6. Verify web/api/download.js exports identical handler contract
    assert.equal(typeof webDownloadHandler, 'function');
    assert.equal(typeof webDownloadHandler.checkBuildAvailability, 'function');
  } finally {
    global.fetch = origFetch;
    downloadHandler._internal.clearCache();
  }
});

test('Media proxy normalizes audio-only itag=140 headers, exposes X-Upstream-Content-Type, and sets private Range cache', async () => {
  const origFetch = global.fetch;
  try {
    global.fetch = async () =>
      new Response(Buffer.from([0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x64, 0x61, 0x73, 0x68]), {
        status: 206,
        headers: {
          'content-type': 'video/mp4; codecs="mp4a.40.2"',
          'content-range': 'bytes 0-11/512000',
          'content-length': '12',
        },
      });
    const res = createMockRes();
    const target = 'https://rr1---sn-test.googlevideo.com/videoplayback?itag=140&mime=audio%2Fmp4';
    await ytHandler(
      {
        method: 'GET',
        url: '/api/yt?action=proxy&ua=vr&url=' + encodeURIComponent(target),
        query: { action: 'proxy', ua: 'vr', url: target },
        headers: { range: 'bytes=0-511999' },
      },
      res,
    );
    assert.equal(res.statusCode, 206);
    assert.equal(res.headers['content-type'], 'audio/mp4');
    assert.equal(res.headers['x-resolved-media-mime'], 'audio/mp4');
    assert.equal(res.headers['x-upstream-content-type'], 'video/mp4; codecs="mp4a.40.2"');
    assert.equal(res.headers['cache-control'], 'private, max-age=120');
    assert.equal(res.headers['vary'], 'Range');
  } finally {
    global.fetch = origFetch;
  }
});

test('resolveFinalDownloadMetadata resolves M4A vs MP3 mismatches, compatible ftyp brands, codecs param, and ADTS AAC', () => {
  const dashM4a = new Uint8Array([
    0x00, 0x00, 0x00, 0x18,
    0x66, 0x74, 0x79, 0x70,
    0x64, 0x61, 0x73, 0x68,
    0x00, 0x00, 0x00, 0x00,
    0x69, 0x73, 0x6f, 0x36,
    0x6d, 0x70, 0x34, 0x31,
  ]);
  const dashMeta = resolveFinalDownloadMetadata('mp3', 'audio/mp4', 'video/mp4', dashM4a.buffer);
  assert.equal(dashMeta.mimeType, 'audio/mp4');
  assert.equal(dashMeta.extension, 'm4a');
  assert.equal(isMetadataCompatibleWithFormat('mp3', dashMeta, false), true);

  const compatM4a = new Uint8Array([
    0x00, 0x00, 0x00, 0x18,
    0x66, 0x74, 0x79, 0x70,
    0x69, 0x73, 0x6f, 0x6d,
    0x00, 0x00, 0x00, 0x00,
    0x4d, 0x34, 0x41, 0x20,
    0x6d, 0x70, 0x34, 0x32,
  ]);
  assert.deepEqual(parseMp4FtypBrands(compatM4a.buffer), {
    majorBrand: 'isom',
    compatibleBrands: ['M4A ', 'mp42'],
  });
  assert.equal(hasAudioOnlyMp4Brand(compatM4a.buffer), true);
  assert.equal(hasAudioOnlyCodecParam('video/mp4; codecs="mp4a.40.2"'), true);
  assert.equal(hasAudioOnlyCodecParam('video/mp4; codecs="avc1.64001F, mp4a.40.2"'), false);

  const adts = new Uint8Array([0xff, 0xf1, 0x50, 0x80, 0x02, 0x1f, 0xfc, 0x00]);
  const adtsMeta = resolveFinalDownloadMetadata('mp3', 'audio/mp4', 'application/octet-stream', adts.buffer);
  assert.equal(adtsMeta.container, 'aac');
  assert.equal(adtsMeta.mimeType, 'audio/aac');
  assert.equal(adtsMeta.extension, 'aac');

  const ranked = selectDownloadCandidates(
    'mp3',
    [],
    [
      { url: 'https://rr1.googlevideo.com/mp3', mimeType: 'audio/mpeg', bitrate: 128000, isAudioOnly: true },
      { url: 'https://rr1.googlevideo.com/m4a128', mimeType: 'audio/mp4', bitrate: 128000, isAudioOnly: true },
      { url: 'https://rr1.googlevideo.com/m4a256', mimeType: 'audio/mp4', bitrate: 256000, isAudioOnly: true },
    ],
    [],
    720,
  );
  assert.deepEqual(
    ranked.map((c) => c.url),
    [
      'https://rr1.googlevideo.com/m4a256',
      'https://rr1.googlevideo.com/m4a128',
      'https://rr1.googlevideo.com/mp3',
    ],
  );
});

test('Electron local proxy CORS, /api/download/proxy routing, preload.js, and Cloudflare wrangler.toml stay in parity', () => {
  const electronMain = fs.readFileSync(path.join(repoRoot, 'web', 'electron', 'main.js'), 'utf8');
  assert.ok(electronMain.includes('X-Resolved-Media-Mime'));
  assert.ok(electronMain.includes('X-Upstream-Content-Type'));
  assert.ok(electronMain.includes('Content-Disposition'));
  assert.ok(electronMain.includes("reqUrl.pathname === '/api/download/proxy'"));
  assert.ok(electronMain.includes('venom:probeInstaller'));
  assert.ok(electronMain.includes('venom:probeAndDownloadInstaller'));
  assert.ok(electronMain.includes('venom:downloadChunkedMedia'));
  assert.ok(electronMain.includes('preload.js'));

  const electronPreload = fs.readFileSync(path.join(repoRoot, 'web', 'electron', 'preload.js'), 'utf8');
  assert.ok(electronPreload.includes('probeInstaller'));
  assert.ok(electronPreload.includes('probeAndDownloadInstaller'));
  assert.ok(electronPreload.includes('downloadChunkedMedia'));
  assert.ok(electronPreload.includes('onDownloadProgress'));

  const rootWrangler = fs.readFileSync(path.join(repoRoot, 'wrangler.toml'), 'utf8');
  assert.ok(rootWrangler.includes('run_worker_first = ["/api/*", "/health"]'), 'wrangler.toml must route /api/* and /health through Worker first');
  assert.ok(rootWrangler.includes('main = "cloudflare-worker/worker.js"'));
  assert.equal(fs.existsSync(path.join(repoRoot, 'vercel.json')), false);
  assert.equal(fs.existsSync(path.join(repoRoot, 'web', 'vercel.json')), false);
  assert.equal(fs.existsSync(path.join(repoRoot, 'web', 'public', 'assets', 'aistudio')), false);
});

test('Electron desktop downloadHandlers match Web/Android probeAndDownloadInstaller and 2MB chunked proxy logic', async () => {
  const os = require('node:os');
  const http = require('node:http');
  const {
    probeAndDownloadInstallerElectron,
    downloadChunkedVerifiedMediaElectron,
  } = require(path.join(repoRoot, 'web', 'electron', 'downloadHandlers.js'));

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'venom-electron-dl-'));
  const fakeExe = Buffer.concat([Buffer.from([0x4d, 0x5a, 0x90, 0x00]), Buffer.alloc(8192, 0x55)]);

  // Build 140KB fake DASH M4A payload (mislabeled upstream as video/mp4; codecs="mp4a.40.2")
  const m4aHeader = Buffer.from([
    0x00, 0x00, 0x00, 0x18,
    0x66, 0x74, 0x79, 0x70,
    0x64, 0x61, 0x73, 0x68,
    0x00, 0x00, 0x00, 0x00,
    0x69, 0x73, 0x6f, 0x36,
    0x4d, 0x34, 0x41, 0x20,
  ]);
  const m4aPayload = Buffer.concat([m4aHeader, Buffer.alloc(140 * 1024 - m4aHeader.length, 0x2a)]);

  let proxyRouteHitCount = 0;
  let rangeSliceCount = 0;

  const server = http.createServer((req, res) => {
    const reqUrl = new URL(req.url || '/', 'http://127.0.0.1');
    if (reqUrl.pathname === '/api/download' && reqUrl.searchParams.get('probe') === '1') {
      res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
      res.end(
        JSON.stringify({
          ok: true,
          available: true,
          busy: false,
          status: 'available',
          statusCode: 200,
          type: 'exe',
          filename: 'TRICK-A4IF-TUBE-Setup.exe',
          contentLength: fakeExe.length,
          signedRef: 'v1.mocktoken.sig',
          proxyPath: '/api/download/proxy?url=v1.mocktoken.sig',
          error: null,
        }),
      );
      return;
    }
    if (reqUrl.pathname === '/api/download/proxy') {
      proxyRouteHitCount += 1;
      res.writeHead(200, {
        'Content-Type': 'application/octet-stream',
        'Content-Length': String(fakeExe.length),
        'Content-Disposition': 'attachment; filename="TRICK-A4IF-TUBE-Setup.exe"',
      });
      res.end(fakeExe);
      return;
    }
    if (reqUrl.pathname === '/api/yt' && reqUrl.searchParams.get('action') === 'proxy') {
      rangeSliceCount += 1;
      const range = String(req.headers.range || '');
      const match = range.match(/bytes=(\d+)-(\d*)/i);
      if (match) {
        const start = Number(match[1]);
        const end = match[2] ? Math.min(m4aPayload.length - 1, Number(match[2])) : m4aPayload.length - 1;
        const slice = m4aPayload.subarray(start, end + 1);
        res.writeHead(206, {
          'Content-Type': 'audio/mp4',
          'X-Resolved-Media-Mime': 'audio/mp4',
          'X-Upstream-Content-Type': 'video/mp4; codecs="mp4a.40.2"',
          'Accept-Ranges': 'bytes',
          'Content-Range': `bytes ${start}-${end}/${m4aPayload.length}`,
          'Content-Length': String(slice.length),
        });
        res.end(slice);
        return;
      }
      res.writeHead(200, { 'Content-Type': 'audio/mp4', 'Content-Length': String(m4aPayload.length) });
      res.end(m4aPayload);
      return;
    }
    res.writeHead(404);
    res.end('not found');
  });

  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  const base = `http://127.0.0.1:${port}`;

  try {
    // 1. Electron installer probe + signed proxy download + MZ magic verification + progress
    const instProgress = [];
    const instOutcome = await probeAndDownloadInstallerElectron({
      apiBaseUrl: base,
      type: 'exe',
      destinationDir: tmpDir,
      onProgress: (p) => instProgress.push(p),
    });
    assert.equal(instOutcome.ok, true);
    assert.equal(instOutcome.verifiedMagic, true);
    assert.equal(instOutcome.sizeBytes, fakeExe.length);
    assert.equal(proxyRouteHitCount, 1);
    assert.ok(instProgress.some((p) => p.stage === 'verifying'));
    assert.ok(instProgress.some((p) => p.stage === 'saving' && p.percent === 100));
    const savedExe = fs.readFileSync(instOutcome.path);
    assert.equal(savedExe[0], 0x4d);
    assert.equal(savedExe[1], 0x5a);

    // 2. Electron chunked media download (64KB slices across 140KB M4A -> 3 Range chunks)
    const mediaProgress = [];
    const mediaOutcome = await downloadChunkedVerifiedMediaElectron({
      proxyUrl: `${base}/api/yt?action=proxy&ua=vr&url=mock`,
      format: 'mp3',
      candidateMime: 'audio/mp4',
      filename: 'Test_Song.mp3',
      destinationDir: tmpDir,
      chunkBytes: 64 * 1024,
      onProgress: (p) => mediaProgress.push(p),
    });
    assert.equal(mediaOutcome.ok, true);
    assert.equal(mediaOutcome.mimeType, 'audio/mp4');
    assert.equal(mediaOutcome.extension, 'm4a');
    assert.equal(mediaOutcome.filename, 'Test_Song.m4a');
    assert.equal(mediaOutcome.sizeBytes, m4aPayload.length);
    assert.equal(rangeSliceCount, 3);
    assert.equal(mediaOutcome.headerDiagnostics.length, 3);
    assert.equal(mediaOutcome.headerDiagnostics[0].upstreamContentType, 'video/mp4; codecs="mp4a.40.2"');
    assert.ok(mediaProgress.some((p) => p.stage === 'saving' && p.percent === 100));
    assert.equal(fs.readFileSync(mediaOutcome.path).length, m4aPayload.length);
  } finally {
    server.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('api/yt.js and web/api/yt.js stay in exact sync and expose health, ai_status, and cached client_ip', async () => {
  const webYtHandler = require(path.join(repoRoot, 'web', 'api', 'yt.js'));
  assert.strictEqual(webYtHandler, ytHandler, 'web/api/yt.js must re-export canonical root api/yt.js without code duplication');

  const healthRes = createMockRes();
  await ytHandler(
    { method: 'GET', url: '/api/yt?action=health', query: { action: 'health' }, headers: {} },
    healthRes,
  );
  assert.equal(healthRes.statusCode, 200);
  const healthJson = JSON.parse(healthRes.bodyText);
  assert.equal(healthJson.ok, true);
  assert.ok(healthJson.health && typeof healthJson.health === 'object', 'health endpoint must return health snapshot object');

  const aiStatusRes = createMockRes();
  await ytHandler(
    { method: 'GET', url: '/api/yt?action=ai_status', query: { action: 'ai_status' }, headers: {} },
    aiStatusRes,
  );
  assert.equal(aiStatusRes.statusCode, 200);
  const aiStatusJson = JSON.parse(aiStatusRes.bodyText);
  assert.equal(aiStatusJson.ok, true);
  assert.ok(Array.isArray(aiStatusJson.providers) && aiStatusJson.providers.length >= 5, 'ai_status must list 5+ real providers');

  const ipRes = createMockRes();
  await ytHandler(
    {
      method: 'GET',
      url: '/api/yt?action=client_ip',
      query: { action: 'client_ip' },
      headers: { 'x-forwarded-for': '203.0.113.42' },
    },
    ipRes,
  );
  assert.equal(ipRes.statusCode, 200);
  assert.ok(String(ipRes.headers['cache-control'] || '').includes('max-age='), 'client_ip must emit Cache-Control to avoid 429 bursts');
  const ipJson = JSON.parse(ipRes.bodyText);
  assert.equal(ipJson.ok, true);
  assert.equal(ipJson.ip, '203.0.113.42');
});

test('api/download.js and web/api/download.js stay in exact sync and support private GitHub release assets with auth-stripped redirects', async () => {
  assert.strictEqual(webDownloadHandler, downloadHandler, 'web/api/download.js must re-export canonical root api/download.js without code duplication');

  const origFetch = global.fetch;
  const origToken = process.env.GITHUB_TOKEN;
  process.env.GITHUB_TOKEN = 'ghp_test_private_repo_token_123';
  downloadHandler._internal.clearCache();

  const seenRequests = [];
  const fakeApk = Buffer.concat([Buffer.from([0x50, 0x4b, 0x03, 0x04]), Buffer.alloc(4096, 0x77)]);

  try {
    global.fetch = async (url, init = {}) => {
      const u = String(url);
      const hdrs = init.headers || {};
      seenRequests.push({ url: u, method: init.method || 'GET', headers: { ...hdrs } });

      if (u.includes('api.github.com/repos/') && u.includes('/releases/tags/latest')) {
        assert.equal(hdrs.Authorization, 'Bearer ghp_test_private_repo_token_123');
        return new Response(
          JSON.stringify({
            draft: false,
            assets: [
              {
                name: 'TRICK-A4IF-TUBE-Android.apk',
                browser_download_url: 'https://github.com/example/private/releases/download/latest/TRICK-A4IF-TUBE-Android.apk',
                url: 'https://api.github.com/repos/example/private/releases/assets/999',
                size: fakeApk.length,
              },
            ],
          }),
          { status: 200, headers: { 'content-type': 'application/json' } },
        );
      }

      if (u === 'https://api.github.com/repos/example/private/releases/assets/999') {
        assert.equal(hdrs.Authorization, 'Bearer ghp_test_private_repo_token_123');
        assert.equal(hdrs.Accept, 'application/octet-stream');
        return new Response(null, {
          status: 302,
          headers: {
            location: 'https://objects.githubusercontent.com/github-production-release-asset/signed-private.apk?sig=ok',
          },
        });
      }

      if (u.startsWith('https://objects.githubusercontent.com/')) {
        assert.equal(hdrs.Authorization, undefined, 'Authorization header MUST be stripped on cross-host redirect');
        return new Response(fakeApk, {
          status: 200,
          headers: {
            'content-type': 'application/vnd.android.package-archive',
            'content-length': String(fakeApk.length),
          },
        });
      }

      return new Response('not found', { status: 404 });
    };

    const probeRes = createMockRes();
    await downloadHandler(
      { method: 'GET', url: '/api/download?type=apk&probe=1', query: { type: 'apk', probe: '1' }, headers: {} },
      probeRes,
    );
    assert.equal(probeRes.statusCode, 200);
    const probeJson = JSON.parse(probeRes.bodyText);
    assert.equal(probeJson.available, true);
    assert.ok(
      seenRequests.some((r) => r.url === 'https://api.github.com/repos/example/private/releases/assets/999'),
      'Private repo mode must use GitHub Release Asset API URL instead of browser_download_url',
    );

    const token = new URL(probeJson.proxyPath, 'https://localhost').searchParams.get('url');
    const dlRes = createMockRes();
    await downloadHandler(
      { method: 'GET', url: probeJson.proxyPath, query: { url: token }, headers: {} },
      dlRes,
    );
    assert.equal(dlRes.statusCode, 200);
    assert.equal(dlRes.bodyBuffer[0], 0x50);
    assert.equal(dlRes.bodyBuffer[1], 0x4b);
    assert.equal(dlRes.bodyBuffer.length, fakeApk.length);
  } finally {
    global.fetch = origFetch;
    if (origToken === undefined) delete process.env.GITHUB_TOKEN;
    else process.env.GITHUB_TOKEN = origToken;
    downloadHandler._internal.clearCache();
  }
});

test('api/yt.js unified health payload, Free AI GET validation, key auto-detection, 429 cooldown failover, and private-repo local version fallback', async () => {
  const origFetch = global.fetch;

  try {
    // 1. Unified health payload contains both top-level totals/endpoints AND nested health
    const healthRes = createMockRes();
    await ytHandler(
      { method: 'GET', url: '/api/yt?action=health', query: { action: 'health' }, headers: {} },
      healthRes,
    );
    assert.equal(healthRes.statusCode, 200);
    const healthJson = JSON.parse(healthRes.bodyText);
    assert.ok(healthJson.totals && typeof healthJson.totals.piped === 'number');
    assert.ok(Array.isArray(healthJson.endpoints));
    assert.ok(healthJson.health && typeof healthJson.health.totals === 'object');

    // 2. GET action=ai_chat with empty prompt returns 400 cleanly (no ReferenceError on q.prompt)
    const emptyAiRes = createMockRes();
    await ytHandler(
      { method: 'GET', url: '/api/yt?action=ai_chat', query: { action: 'ai_chat' }, headers: {} },
      emptyAiRes,
    );
    assert.equal(emptyAiRes.statusCode, 400);
    assert.equal(JSON.parse(emptyAiRes.bodyText).ok, false);

    // 3. Zero-key AI 429 cooldown failover rotates to next zero-key endpoint automatically
    let aiFetchCount = 0;
    global.fetch = async (url) => {
      const u = String(url);
      if (u.includes('text.pollinations.ai')) {
        aiFetchCount += 1;
        if (aiFetchCount === 1) {
          return new Response('Too Many Requests', { status: 429 });
        }
        return new Response(
          JSON.stringify({ choices: [{ message: { content: 'Rotated Free AI Ready' } }] }),
          { status: 200, headers: { 'content-type': 'application/json' } },
        );
      }
      if (u.includes('api.groq.com')) {
        return new Response(
          JSON.stringify({ choices: [{ message: { content: 'Groq Auto-Detected OK' } }] }),
          { status: 200, headers: { 'content-type': 'application/json' } },
        );
      }
      return new Response('unavailable', { status: 404 });
    };

    const aiFailoverRes = createMockRes();
    await ytHandler(
      {
        method: 'POST',
        url: '/api/yt?action=ai_chat',
        query: { action: 'ai_chat' },
        headers: { 'content-type': 'application/json' },
        body: { prompt: 'Check status', provider: 'auto' },
      },
      aiFailoverRes,
    );
    assert.equal(aiFailoverRes.statusCode, 200);
    const aiFailoverJson = JSON.parse(aiFailoverRes.bodyText);
    assert.equal(aiFailoverJson.ok, true);
    assert.equal(aiFailoverJson.reply, 'Rotated Free AI Ready');
    assert.ok(aiFetchCount >= 2, 'Must fail over after HTTP 429');

    // 4. Key prefix auto-detection routes gsk_ key straight to Groq in auto mode
    const groqKeyRes = createMockRes();
    await ytHandler(
      {
        method: 'POST',
        url: '/api/yt?action=ai_chat',
        query: { action: 'ai_chat' },
        headers: { 'content-type': 'application/json' },
        body: { prompt: 'Test key routing', provider: 'auto', apiKey: 'gsk_test_key_123456' },
      },
      groqKeyRes,
    );
    assert.equal(groqKeyRes.statusCode, 200);
    const groqKeyJson = JSON.parse(groqKeyRes.bodyText);
    assert.equal(groqKeyJson.ok, true);
    assert.equal(groqKeyJson.reply, 'Groq Auto-Detected OK');

    // 5. Private repo fallback: action=version falls back to bundled version-manifest.json if GitHub returns 404
    global.fetch = async () => new Response('Not Found', { status: 404 });
    const verRes = createMockRes();
    await ytHandler(
      { method: 'GET', url: '/api/yt?action=version', query: { action: 'version' }, headers: {} },
      verRes,
    );
    assert.equal(verRes.statusCode, 200);
    const verJson = JSON.parse(verRes.bodyText);
    assert.equal(verJson.ok, true);
    assert.ok(verJson.manifest && typeof verJson.manifest.version === 'string');
    assert.ok(verJson.manifest.apkUrl.startsWith('/api/download/'));
  } finally {
    global.fetch = origFetch;
  }
});

test('Root and worker wrangler.toml configs stay synced for Cloudflare Workers deployment', () => {
  const rootWrangler = fs.readFileSync(path.join(repoRoot, 'wrangler.toml'), 'utf8');
  const workerWrangler = fs.readFileSync(path.join(repoRoot, 'cloudflare-worker', 'wrangler.toml'), 'utf8');

  for (const [label, cfg] of [
    ['wrangler.toml', rootWrangler],
    ['cloudflare-worker/wrangler.toml', workerWrangler],
  ]) {
    assert.ok(cfg.includes('name = "trick-a4if"'), `${label} must target worker trick-a4if`);
    assert.ok(cfg.includes('FIRESTORE_DB_ID = "ai-studio-android-tricka4i-11db460a-bf51-4912-9a2a-b3437c898ad2"'), `${label} must keep FIRESTORE_DB_ID synced`);
    assert.ok(cfg.includes('FIREBASE_PROJECT_ID = "ai-studio-applet-webapp-a0b41"'), `${label} must keep FIREBASE_PROJECT_ID synced`);
  }
  assert.ok(rootWrangler.includes('not_found_handling = "single-page-application"'));
});

test('versionCheck.ts disables Vercel fallback, trusts Cloudflare Workers /api/download/* proxy URLs, and infers platforms accurately', async () => {
  const {
    sanitizeGitHubUrl,
    parseManifestPayload,
    inferInstallerPlatform,
    DEFAULT_PUBLIC_API_BASE,
  } = await import('../src/utils/versionCheck.ts');

  assert.equal(DEFAULT_PUBLIC_API_BASE, '');
  assert.equal(sanitizeGitHubUrl('/api/download/proxy?url=installer%3Aapk'), '/api/download/proxy?url=installer%3Aapk');
  assert.equal(sanitizeGitHubUrl('/api/download/exe-portable'), '/api/download/exe-portable');
  assert.equal(sanitizeGitHubUrl('https://trick-a4if.vercel.app/api/download/apk'), null);
  assert.equal(
    sanitizeGitHubUrl('https://trick-a4if.example.workers.dev/api/download/apk'),
    'https://trick-a4if.example.workers.dev/api/download/apk',
  );
  assert.equal(sanitizeGitHubUrl('//evil.example/api/download/apk'), null);
  assert.equal(sanitizeGitHubUrl('/api/download/../secret'), null);
  assert.equal(sanitizeGitHubUrl('https://evil.example/api/download/apk'), null);

  const parsed = parseManifestPayload({
    ok: true,
    manifest: {
      version: '2.1.0',
      versionCode: 5,
      apkUrl: '/api/download/proxy?url=installer%3Aapk',
      exeUrl: 'https://trick-a4if.example.workers.dev/api/download/exe',
      exePortableUrl: '/api/download/exe-portable',
    },
  });
  assert.ok(parsed);
  assert.equal(parsed.apkUrl, '/api/download/proxy?url=installer%3Aapk');
  assert.equal(parsed.exeUrl, 'https://trick-a4if.example.workers.dev/api/download/exe');
  assert.equal(parsed.exePortableUrl, '/api/download/exe-portable');

  assert.equal(inferInstallerPlatform('/api/download/exe-portable'), 'exe-portable');
  assert.equal(inferInstallerPlatform('/api/download/proxy?url=installer%3Aexe-portable'), 'exe-portable');
  assert.equal(inferInstallerPlatform('/api/download/exe'), 'exe');
  assert.equal(inferInstallerPlatform('/api/download/proxy?url=installer%3Aexe'), 'exe');
  assert.equal(inferInstallerPlatform('/api/download/apk'), 'apk');
});

test('Electron downloadHandlers fall back from unavailable local 127.0.0.1 proxy to remote Vercel proxy for private repos', async () => {
  const os = require('node:os');
  const http = require('node:http');
  const { probeAndDownloadInstallerElectron } = require(path.join(
    repoRoot,
    'web',
    'electron',
    'downloadHandlers.js',
  ));

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'venom-electron-fallback-'));
  const fakeExe = Buffer.concat([Buffer.from([0x4d, 0x5a, 0x90, 0x00]), Buffer.alloc(4096, 0x61)]);
  let localProbeHits = 0;
  let remoteProbeHits = 0;
  let remoteDownloadHits = 0;

  // Simulates local packaged Electron API without GITHUB_TOKEN on a private repo
  const localServer = http.createServer((req, res) => {
    localProbeHits += 1;
    res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
    res.end(
      JSON.stringify({
        ok: true,
        available: false,
        busy: false,
        status: 'unavailable',
        statusCode: 404,
        type: 'exe',
        error: 'Private repo unavailable locally',
      }),
    );
  });

  // Simulates deployed Vercel proxy with GITHUB_TOKEN configured
  const remoteServer = http.createServer((req, res) => {
    const reqUrl = new URL(req.url || '/', 'http://127.0.0.1');
    if (reqUrl.pathname === '/api/download' && reqUrl.searchParams.get('probe') === '1') {
      remoteProbeHits += 1;
      res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
      res.end(
        JSON.stringify({
          ok: true,
          available: true,
          busy: false,
          status: 'available',
          statusCode: 200,
          type: 'exe',
          filename: 'TRICK-A4IF-TUBE-Setup.exe',
          contentLength: fakeExe.length,
          signedRef: 'v1.remote.sig',
          proxyPath: '/api/download/proxy?url=v1.remote.sig',
          error: null,
        }),
      );
      return;
    }
    if (reqUrl.pathname === '/api/download/proxy') {
      remoteDownloadHits += 1;
      res.writeHead(200, {
        'Content-Type': 'application/octet-stream',
        'Content-Length': String(fakeExe.length),
      });
      res.end(fakeExe);
      return;
    }
    res.writeHead(404);
    res.end('not found');
  });

  await Promise.all([
    new Promise((resolve) => localServer.listen(0, '127.0.0.1', resolve)),
    new Promise((resolve) => remoteServer.listen(0, '127.0.0.1', resolve)),
  ]);

  const localBase = `http://127.0.0.1:${localServer.address().port}`;
  const remoteBase = `http://127.0.0.1:${remoteServer.address().port}`;

  try {
    const outcome = await probeAndDownloadInstallerElectron({
      apiBaseUrl: localBase,
      fallbackApiBaseUrl: remoteBase,
      type: 'exe',
      destinationDir: tmpDir,
    });
    assert.equal(outcome.ok, true);
    assert.equal(outcome.verifiedMagic, true);
    assert.equal(outcome.sizeBytes, fakeExe.length);
    assert.equal(localProbeHits, 1);
    assert.equal(remoteProbeHits, 1);
    assert.equal(remoteDownloadHits, 1);

    const electronMain = fs.readFileSync(path.join(repoRoot, 'web', 'electron', 'main.js'), 'utf8');
    assert.ok(electronMain.includes('/api/download/exe-portable'));
    assert.ok(electronMain.includes('getPublicFallbackApiBase'));
    assert.ok(!electronMain.toLowerCase().includes('aistudio'));
  } finally {
    localServer.close();
    remoteServer.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('StreamHealthMonitor tracks HTTP 429 cooldowns, ranks healthy mirrors first, and records proxy outcomes', () => {
  const { streamHealthMonitor } = ytHandler;
  assert.ok(streamHealthMonitor, 'streamHealthMonitor must be exported');
  streamHealthMonitor.resetForTests();

  try {
    const initialMirrors = streamHealthMonitor.getHealthyMirrors('piped', 4);
    assert.ok(initialMirrors.length >= 2, 'Should have multiple piped mirrors');
    const firstMirror = initialMirrors[0];
    const secondMirror = initialMirrors[1];

    // Trip HTTP 429 rate-limit cooldown on firstMirror and mark secondMirror healthy
    streamHealthMonitor.recordResult(firstMirror, 'piped', false, 240, 429, 'rate_limited');
    streamHealthMonitor.recordResult(secondMirror, 'piped', true, 120, 200, '');

    const reranked = streamHealthMonitor.getHealthyMirrors('piped', 4);
    assert.equal(reranked[0], secondMirror, 'Healthy mirror must rank before 429 rate-limited mirror');
    assert.ok(!reranked.includes(firstMirror) || reranked.indexOf(firstMirror) > reranked.indexOf(secondMirror));

    const snap = streamHealthMonitor.getSnapshot();
    assert.ok(snap && typeof snap === 'object');
    const firstEntry = (snap.mirrors || snap.endpoints || []).find((m) => m.key === firstMirror || m.url === firstMirror);
    if (firstEntry) {
      assert.ok((firstEntry.rateLimitCount || 0) >= 1, 'Must increment rateLimitCount on 429');
    }

    // recordProxyOutcome should also track 429 on an invidious mirror
    const invMirrors = streamHealthMonitor.getHealthyMirrors('invidious', 3);
    streamHealthMonitor.recordProxyOutcome(`${invMirrors[0]}/latest_version?id=dQw4w9WgXcQ&itag=18`, 429, 300, 'upstream_429');
    const invAfter = streamHealthMonitor.getHealthyMirrors('invidious', 3);
    assert.notEqual(invAfter[0], invMirrors[0], 'Rate-limited invidious mirror must move out of top slot');
  } finally {
    streamHealthMonitor.resetForTests();
  }
});

test('Dynamic YouTube feed interleaving varies feed order across app launch seeds without duplicates', () => {
  const { interleaveFreshYouTubeItems, buildFreshTrendingQueries } = ytHandler;
  const queries = buildFreshTrendingQueries();
  assert.ok(Array.isArray(queries) && queries.length >= 10, 'Must rotate across 10+ diverse YouTube queries');

  const primary = Array.from({ length: 10 }, (_, i) => ({ id: `home_${i}`, title: `Home Video ${i}` }));
  const discovery = Array.from({ length: 10 }, (_, i) => ({ id: `disc_${i}`, title: `Discovery Video ${i}` }));

  const feedLaunch1 = interleaveFreshYouTubeItems(primary, discovery, 101);
  const feedLaunch2 = interleaveFreshYouTubeItems(primary, discovery, 204);

  assert.equal(feedLaunch1.length, 20);
  assert.equal(new Set(feedLaunch1.map((v) => v.id)).size, 20, 'No duplicate videos allowed');
  assert.notDeepEqual(
    feedLaunch1.map((v) => v.id),
    feedLaunch2.map((v) => v.id),
    'Different app open seeds must produce a fresh YouTube feed order',
  );
});

test('Voice search spell correction and fuzzy search filter handle misspellings and Banglish gracefully', async () => {
  const { extractYouTubeSpellCorrection, scoreQuerySimilarity, pickBestSpellCorrection } = ytHandler;

  const ytMockResponse = {
    contents: {
      twoColumnSearchResultsRenderer: {
        primaryContents: {
          sectionListRenderer: {
            contents: [
              {
                itemSectionRenderer: {
                  contents: [
                    {
                      showingResultsForRenderer: {
                        correctedQuery: {
                          runs: [{ text: 'arijit singh ' }, { text: 'new song' }],
                        },
                      },
                    },
                  ],
                },
              },
            ],
          },
        },
      },
    },
  };
  assert.equal(extractYouTubeSpellCorrection(ytMockResponse), 'arijit singh new song');
  assert.ok(scoreQuerySimilarity('arijet singh', 'arijit singh') > 0.75);

  const picked = pickBestSpellCorrection(
    'arijet singh',
    ['arjit singh'],
    ['arijit singh songs', 'arijit singh'],
    '',
  );
  assert.ok(picked.toLowerCase().includes('arijit singh'), `Expected corrected Arijit Singh query, got "${picked}"`);

  // Verify web/src/utils/zones.ts fuzzy filter keeps close matches and never wipes valid YouTube results to []
  const { filterAndRankSearchResults } = await import('../src/utils/zones.ts');
  const defaultSafety = {
    islamicMode: false,
    kidsZone: false,
    safeMode: false,
    lockedCategoryId: '',
    blockedKeywords: [],
    priorityChannels: [],
  };
  const sampleItems = [
    {
      id: 'vid11111111',
      title: 'Arijit Singh Best Romantic Song 2026',
      channel: 'T-Series',
      durationSec: 240,
      views: 500000,
    },
    {
      id: 'vid22222222',
      title: 'নতুন বাংলা নাটক ২০২৬ | Full Natok',
      channel: 'Bangla Vision',
      durationSec: 1800,
      views: 250000,
    },
  ];
  const fuzzyHits = filterAndRankSearchResults(sampleItems, 'arijet singh', defaultSafety, 'explore', '');
  assert.ok(fuzzyHits.length >= 1, 'Misspelled query must still match Arijit Singh video');
  assert.equal(fuzzyHits[0].id, 'vid11111111');

  const banglishHits = filterAndRankSearchResults([sampleItems[1]], 'notun bangla natok', defaultSafety, 'explore', '');
  assert.equal(banglishHits.length, 1, 'Banglish query against Bangla Unicode title must not wipe YouTube results to []');
});

test('Cloudflare Worker edge relay enforces SSRF allowlist, /health HEAD probe, and proxy HEAD 429 headers', async () => {
  const workerMod = await import('../../cloudflare-worker/worker.js');
  const worker = workerMod.default;
  const internal = worker._internal;

  assert.equal(
    internal.isAllowedUpstreamMediaUrl('https://rr1---sn-4g5e6nsz.googlevideo.com/videoplayback?itag=140'),
    true,
  );
  assert.equal(internal.isAllowedUpstreamMediaUrl('https://pipedproxy-fra.kavin.rocks/videoplayback'), true);
  assert.equal(internal.isAllowedUpstreamMediaUrl('http://127.0.0.1:8080/secret'), false);
  assert.equal(internal.isAllowedUpstreamMediaUrl('https://evil.example.com/payload.mp4'), false);
  assert.equal(internal.isAllowedUpstreamMediaUrl('https://169.254.169.254/latest/meta-data/'), false);

  // /health HEAD & GET probes return 200 with X-Edge-Colo and X-Worker-Version
  const healthReq = new Request('https://tricka4if-edge.workers.dev/health', { method: 'HEAD' });
  const healthRes = await worker.fetch(healthReq, { ORIGIN_API_BASE: 'https://trick-a4if-origin.workers.dev' }, {});
  assert.equal(healthRes.status, 200);
  assert.ok(healthRes.headers.get('X-Edge-Colo'));
  assert.equal(healthRes.headers.get('X-Worker-Version'), '3.0.0');

  const getHealthRes = await worker.fetch(
    new Request('https://tricka4if-edge.workers.dev/health', { method: 'GET' }),
    { ORIGIN_API_BASE: 'https://trick-a4if-origin.workers.dev' },
    {},
  );
  assert.equal(getHealthRes.status, 200);
  const getHealthJson = await getHealthRes.json();
  assert.equal(getHealthJson.ok, true);
  assert.equal(getHealthJson.edge, 'cloudflare');
  assert.equal(getHealthJson.version, '3.0.0');

  // /api/yt?action=health falls back cleanly on Edge when origin returns 451 DEPLOYMENT_DISABLED
  const origFetch = global.fetch;
  try {
    global.fetch = async (url) => {
      if (String(url).includes('trick-a4if-origin.workers.dev')) {
        return new Response('DEPLOYMENT_DISABLED', { status: 451 });
      }
      return new Response(null, {
        status: 429,
        headers: { 'content-type': 'text/plain' },
      });
    };
    const apiHealthRes = await worker.fetch(
      new Request('https://tricka4if-edge.workers.dev/api/yt?action=health', { method: 'GET' }),
      { ORIGIN_API_BASE: 'https://trick-a4if-origin.workers.dev' },
      {},
    );
    assert.equal(apiHealthRes.status, 200);
    const apiHealthJson = await apiHealthRes.json();
    assert.equal(apiHealthJson.ok, true);
    assert.equal(apiHealthJson.source, 'cf-edge-health');
    assert.ok(Array.isArray(apiHealthJson.endpoints) && apiHealthJson.endpoints.length > 0);

    const probeUrl =
      'https://tricka4if-edge.workers.dev/api/yt?action=proxy&url=' +
      encodeURIComponent('https://rr3---sn.googlevideo.com/videoplayback?itag=18') +
      '&ua=vr';
    const probeRes = await worker.fetch(new Request(probeUrl, { method: 'HEAD' }), {}, {});
    assert.equal(probeRes.status, 429);
    assert.equal(probeRes.headers.get('X-Rate-Limited'), '1');
    assert.equal(probeRes.headers.get('X-Mirror-Host'), 'rr3---sn.googlevideo.com');
  } finally {
    global.fetch = origFetch;
  }
});

test('api/yt.js supports fast HEAD proxy probe with 405->Range fallback, Cloudflare-CDN-Cache-Control, and StreamMirrorHealthMonitor 429 failover', async () => {
  const origFetch = global.fetch;
  const { streamHealthMonitor } = ytHandler;
  streamHealthMonitor.resetForTests();

  try {
    // 1. api/yt.js HEAD probe: upstream returns 405 on HEAD, falls back to 1-byte Range GET -> 206 OK with edge headers
    let sawRangeFallback = false;
    global.fetch = async (_url, init) => {
      if (init?.method === 'HEAD') {
        return new Response(null, { status: 405 });
      }
      if (init?.headers && /^bytes=0-[01]$/.test(String(init.headers.Range || ''))) {
        sawRangeFallback = true;
        return new Response(new Uint8Array([0x00]), {
          status: 206,
          headers: {
            'content-type': 'video/mp4',
            'content-length': '1',
            'content-range': 'bytes 0-0/1048576',
          },
        });
      }
      return new Response(null, { status: 500 });
    };

    const headRes = createMockRes();
    await ytHandler(
      {
        method: 'HEAD',
        url: '/api/yt?action=proxy&url=https%3A%2F%2Frr2---sn.googlevideo.com%2Fvideoplayback%3Fitag%3D18&ua=vr',
        query: {
          action: 'proxy',
          url: 'https://rr2---sn.googlevideo.com/videoplayback?itag=18',
          ua: 'vr',
        },
        headers: {},
      },
      headRes,
    );
    assert.equal(sawRangeFallback, true, 'HEAD 405 must automatically fall back to 1-byte Range GET');
    assert.ok(headRes.statusCode === 200 || headRes.statusCode === 206, `Expected 200/206, got ${headRes.statusCode}`);
    assert.equal(headRes.headers['x-mirror-host'], 'rr2---sn.googlevideo.com');
    assert.ok(String(headRes.headers['cloudflare-cdn-cache-control'] || '').includes('max-age=180'));

    // 2. Client StreamMirrorHealthMonitor probes with HEAD, cools down HTTP 429 mirror, and fails over to healthy mirror
    const {
      StreamMirrorHealthMonitor,
      sanitizeCloudflareWorkerUrl,
      testCloudflareEdgeRelay,
    } = await import('../src/utils/cloudflareEdge.ts');

    assert.equal(
      sanitizeCloudflareWorkerUrl('https://tricka4if-edge.example.workers.dev/'),
      'https://tricka4if-edge.example.workers.dev',
    );
    assert.equal(
      sanitizeCloudflareWorkerUrl('tricka4if-edge.example.workers.dev/'),
      'https://tricka4if-edge.example.workers.dev',
    );
    assert.equal(sanitizeCloudflareWorkerUrl('http://localhost:8787'), '');
    assert.equal(sanitizeCloudflareWorkerUrl('https://127.0.0.1/test'), '');

    // testCloudflareEdgeRelay must reject arbitrary HTML 200 responses and accept valid Worker JSON /health
    global.fetch = async (url) => {
      if (String(url).includes('html-spa.example.com')) {
        return new Response('<!doctype html><html><body>SPA</body></html>', {
          status: 200,
          headers: { 'content-type': 'text/html' },
        });
      }
      return new Response(JSON.stringify({ ok: true, edge: 'cloudflare', version: '2.2', colo: 'SIN' }), {
        status: 200,
        headers: {
          'content-type': 'application/json',
          'x-edge-colo': 'SIN',
          'x-worker-version': '2.2',
          'x-edge-cache': 'EDGE-HEALTH',
        },
      });
    };
    const htmlProbe = await testCloudflareEdgeRelay('https://html-spa.example.com');
    assert.equal(htmlProbe.ok, false);
    assert.match(htmlProbe.error, /not a Trick A4if Worker/i);

    const healthyProbe = await testCloudflareEdgeRelay('tricka4if-edge.example.workers.dev');
    assert.equal(healthyProbe.ok, true);
    assert.equal(healthyProbe.colo, 'SIN');
    assert.equal(healthyProbe.version, '2.2');

    const monitor = new StreamMirrorHealthMonitor();
    const statusPhases = [];
    let headCalls = 0;

    global.fetch = async (url, init) => {
      const u = String(url);
      if (init?.method === 'HEAD') {
        headCalls += 1;
        if (u.includes('bad-mirror.kavin.rocks')) {
          return new Response(null, {
            status: 429,
            headers: { 'x-rate-limited': '1', 'x-mirror-host': 'bad-mirror.kavin.rocks' },
          });
        }
        return new Response(null, {
          status: 200,
          headers: {
            'content-type': 'video/mp4',
            'x-edge-colo': 'SIN',
            'x-mirror-host': 'good-mirror.kavin.rocks',
          },
        });
      }
      return new Response(null, { status: 404 });
    };

    const result = await monitor.selectHealthyCandidate(
      [
        { url: 'https://bad-mirror.kavin.rocks/videoplayback?itag=18', mimeType: 'video/mp4', uaKey: 'vr' },
        { url: 'https://good-mirror.kavin.rocks/videoplayback?itag=18', mimeType: 'video/mp4', uaKey: 'vr' },
      ],
      'https://trick-a4if.workers.dev',
      {
        config: { enabled: true, workerUrl: 'https://tricka4if-edge.example.workers.dev' },
        onStatus: (st) => statusPhases.push(st.phase),
      },
    );

    assert.equal(headCalls, 2, 'Should HEAD-probe first mirror (429) then fail over to second mirror');
    assert.ok(result.selected);
    assert.equal(result.selected.url, 'https://good-mirror.kavin.rocks/videoplayback?itag=18');
    assert.equal(result.needsMirrorRotation, false);
    assert.ok(result.failedHosts.includes('bad-mirror.kavin.rocks'));
    assert.equal(monitor.isHostCoolingDown('bad-mirror.kavin.rocks'), true);
    assert.equal(result.status.phase, 'ready');
    assert.equal(result.status.viaCloudflare, true);
    assert.equal(result.status.edgeColo, 'SIN');
    assert.ok(statusPhases.includes('probing'));
    assert.ok(statusPhases.includes('failover'));
    assert.ok(statusPhases.includes('ready'));
  } finally {
    global.fetch = origFetch;
    streamHealthMonitor.resetForTests();
  }
});

test('feedRandomizer generates non-colliding organic seeds across zone switches and refreshes', async () => {
  const {
    buildSeededInterestsParam,
    generateOrganicFeedSeed,
    getDiscoveryBucketTriplet,
    partitionFeedBySeenHistory,
    touchRollingSeenSet,
    extractRecentChannelKeys,
  } = await import('../src/utils/feedRandomizer.ts');

  const recentZoneSeeds = new Map();
  let lastGlobalSeed = 0;

  // 6 consecutive loads for the same zone must produce distinct seeds and avoid %18 collisions with the immediately preceding 4 seeds
  const exploreSeeds = [];
  for (let i = 0; i < 6; i++) {
    const seed = generateOrganicFeedSeed('explore', recentZoneSeeds, lastGlobalSeed);
    assert.ok(seed >= 1 && seed <= 999983, `Seed out of bounds: ${seed}`);
    if (lastGlobalSeed > 0) {
      assert.notEqual(seed % 18, lastGlobalSeed % 18, 'Adjacent loads must not collide on discovery bucket (% 18)');
    }
    const prevFour = exploreSeeds.slice(-4);
    prevFour.forEach((prev) => {
      assert.notEqual(seed % 18, prev % 18, 'Zone seed must rotate away from recent 4 discovery buckets');
    });
    exploreSeeds.push(seed);
    lastGlobalSeed = seed;
  }
  assert.equal(new Set(exploreSeeds).size, 6, 'All 6 generated seeds must be unique');
  assert.equal(recentZoneSeeds.get('explore').length, 6, 'Zone seed history must cap at 6 entries');

  // Switching to a different zone must avoid colliding with the previous global seed's 3-bucket discovery triplet
  const prevTriplet = new Set(getDiscoveryBucketTriplet(lastGlobalSeed));
  const musicSeed = generateOrganicFeedSeed('music', recentZoneSeeds, lastGlobalSeed);
  assert.notEqual(musicSeed % 18, lastGlobalSeed % 18, 'Cross-zone switch must avoid previous global %18 bucket');
  const nextTriplet = getDiscoveryBucketTriplet(musicSeed);
  const tripletOverlapCount = nextTriplet.filter((b) => prevTriplet.has(b)).length;
  assert.equal(tripletOverlapCount, 0, 'Cross-zone seed should avoid overlapping previous discovery bucket triplet');

  // partitionFeedBySeenHistory separates strictly unseen, cross-zone overlaps, and same-zone repeats
  const part = partitionFeedBySeenHistory(
    [
      { id: 'active_0001' },
      { id: 'fresh_00001' },
      { id: 'fresh_00001' }, // duplicate in batch
      { id: 'cross_00001' },
      { id: 'same_000001' },
    ],
    {
      currentSessionSeen: new Set(['active_0001']),
      globalSeen: new Set(['cross_00001', 'same_000001']),
      zoneSeen: new Set(['same_000001']),
      refreshSeen: new Set(),
    },
  );
  assert.deepEqual(part.strictlyUnseen.map((x) => x.id), ['fresh_00001']);
  assert.deepEqual(part.crossZoneOverlap.map((x) => x.id), ['cross_00001']);
  assert.deepEqual(part.sameZoneRepeat.map((x) => x.id), ['same_000001']);

  // LRU rolling seen-ID tracker must move re-seen IDs to newest position and trim oldest entries
  let seen = new Set(['vid_oldest_1', 'vid_mid_0002', 'vid_new_0003']);
  seen = touchRollingSeenSet(seen, ['vid_oldest_1', 'vid_fresh_04', 'vid_fresh_05'], 4, 3);
  assert.deepEqual(
    Array.from(seen),
    ['vid_oldest_1', 'vid_fresh_04', 'vid_fresh_05'],
    'LRU touch must preserve re-touched ID and evict oldest untouched IDs',
  );

  // extractRecentChannelKeys normalizes and keeps last N channels for page seams
  const seam = extractRecentChannelKeys(
    [
      { channel: 'Alpha' },
      { channel: 'Beta ' },
      { channel: ' Gamma' },
      { channel: 'Delta' },
    ],
    3,
  );
  assert.deepEqual(seam, ['beta', 'gamma', 'delta']);

  // buildSeededInterestsParam deduplicates, sanitizes separators, and samples deterministically
  const interestsA = buildSeededInterestsParam(
    ['Tech, Daily', 'tech daily', 'Cooking Lab', 'Cricket HD', 'Space Science', 'x'],
    12345,
    2,
  );
  const interestsB = buildSeededInterestsParam(
    ['Tech, Daily', 'tech daily', 'Cooking Lab', 'Cricket HD', 'Space Science', 'x'],
    12345,
    2,
  );
  assert.equal(interestsA, interestsB, 'Same seed must sample identical interests');
  const pickedList = interestsA.split(',').filter(Boolean);
  assert.equal(pickedList.length, 2, 'Should sample up to maxCount interests');
  assert.ok(!pickedList.includes('x'), 'Single-char noise should be filtered out');
});

test('feedRandomizer enforces 3-channel sliding diversity, Shorts pacing, and least-recently-seen backfill', async () => {
  const {
    shuffleFeedOrganically,
    orderBackfillByLeastRecentlySeen,
  } = await import('../src/utils/feedRandomizer.ts');

  const channels = ['ChannelA', 'ChannelB', 'ChannelC', 'ChannelD', 'ChannelE'];
  const items = [];
  for (let i = 0; i < 20; i++) {
    items.push({
      id: `vid_${String(i).padStart(7, '0')}`,
      title: i % 4 === 0 ? `Quick Clip #shorts ${i}` : `Full Episode Video ${i}`,
      channel: channels[i % channels.length],
      thumbnail: '',
      durationText: i % 4 === 0 ? '0:42' : '12:30',
      durationSec: i % 4 === 0 ? 42 : 750,
      views: 10000 + i * 100,
      isShort: i % 4 === 0,
    });
  }

  const ordered = shuffleFeedOrganically(items, 424242, {
    recentChannels: ['channela', 'channelb', 'channelc'],
    channelWindowSize: 3,
  });

  assert.equal(ordered.length, items.length);
  assert.equal(new Set(ordered.map((it) => it.id)).size, items.length, 'Shuffle must preserve every item without duplicates');
  assert.ok(
    !['channela', 'channelb', 'channelc'].includes(ordered[0].channel.toLowerCase()),
    `First item across page seam should avoid recent 3 channels, got ${ordered[0].channel}`,
  );

  // Verify no immediate back-to-back channel repeats and no 3+ consecutive Shorts in mixed feed
  let consecutiveShorts = 0;
  for (let i = 0; i < ordered.length; i++) {
    if (i > 0) {
      assert.notEqual(
        ordered[i].channel.toLowerCase(),
        ordered[i - 1].channel.toLowerCase(),
        `Adjacent items at ${i - 1}/${i} repeated channel ${ordered[i].channel}`,
      );
    }
    consecutiveShorts = ordered[i].isShort ? consecutiveShorts + 1 : 0;
    assert.ok(consecutiveShorts <= 2, `Mixed feed had ${consecutiveShorts} consecutive Shorts at index ${i}`);
  }

  // Backfill must surface least-recently-seen IDs before items seen moments ago
  const exposureOrder = new Set([
    'old_vid_001',
    'old_vid_002',
    'old_vid_003',
    'old_vid_004',
    'recent_0005',
    'recent_0006',
    'recent_0007',
    'recent_0008',
  ]);
  const backfillPool = Array.from(exposureOrder).map((id, idx) => ({
    id,
    title: `Backfill ${id}`,
    channel: channels[idx % channels.length],
    thumbnail: '',
    durationText: '8:15',
    durationSec: 495,
    views: 5000,
    isShort: false,
  }));

  const backfilled = orderBackfillByLeastRecentlySeen(backfillPool, exposureOrder, 91919);
  const firstHalfIds = new Set(backfilled.slice(0, 4).map((x) => x.id));
  assert.deepEqual(
    firstHalfIds,
    new Set(['old_vid_001', 'old_vid_002', 'old_vid_003', 'old_vid_004']),
    'Older half of LRU exposure history must be prioritized before most-recently-seen items',
  );
});

test('FeedSentinelController debounces intersection bursts, blocks duplicate page loads, and stays synchronized across rapid zone switches', async () => {
  const { FeedSentinelController } = await import('../src/utils/feedSentinel.ts');

  let clock = 1000;
  let nextTimerId = 1;
  const timers = new Map();
  const advanceTime = (ms) => {
    clock += ms;
    const due = Array.from(timers.entries())
      .filter(([, t]) => t.at <= clock)
      .sort((a, b) => a[1].at - b[1].at);
    for (const [id, t] of due) {
      if (!timers.has(id)) continue;
      timers.delete(id);
      t.fn();
    }
  };

  let observerCreations = 0;
  let observerDisconnects = 0;
  let activeObserverCb = null;
  let observedNode = null;

  const createMockObserver = (cb) => {
    observerCreations += 1;
    activeObserverCb = cb;
    const instance = {
      observe(node) {
        observedNode = node;
      },
      unobserve(node) {
        if (observedNode === node) observedNode = null;
      },
      disconnect() {
        observerDisconnects += 1;
        if (activeObserverCb === cb) activeObserverCb = null;
        observedNode = null;
      },
    };
    return instance;
  };

  const makeSentinel = (top = 500) => ({
    isConnected: true,
    getBoundingClientRect: () => ({ top, bottom: top + 48, width: 320, height: 48 }),
  });

  const triggers = [];
  let resolveInFlight = null;

  const controller = new FeedSentinelController({
    onTriggerLoad: (payload) => {
      triggers.push(payload);
      return new Promise((resolve) => {
        resolveInFlight = resolve;
      });
    },
    rootMarginPx: 420,
    debounceMs: 150,
    postLoadCheckDelayMs: 180,
    zoneSwitchSettleMs: 280,
    minAutoTriggerIntervalMs: 300,
    createObserver: createMockObserver,
    now: () => clock,
    getViewportHeight: () => 800,
    setTimer: (fn, ms) => {
      const id = nextTimerId++;
      timers.set(id, { fn, at: clock + ms });
      return id;
    },
    clearTimer: (id) => {
      timers.delete(id);
    },
  });

  // 1. Session 1 mounts sentinel and emits a rapid burst of 3 intersecting entries -> debounces into 1 trigger
  const sentinel1 = makeSentinel(600);
  controller.beginTransition(1, 280);
  controller.attachSentinel(sentinel1);
  controller.syncState({
    enabled: true,
    sessionId: 1,
    page: 0,
    isLoadingInitial: false,
    isLoadingMore: false,
    hasMore: true,
    consecutiveEmptyLoads: 0,
  });
  assert.equal(observerCreations, 1);
  assert.equal(observedNode, sentinel1);

  activeObserverCb([{ isIntersecting: true }]);
  advanceTime(50);
  activeObserverCb([{ isIntersecting: true }]);
  advanceTime(50);
  activeObserverCb([{ isIntersecting: true }]);
  advanceTime(250);
  assert.deepEqual(triggers, [{ expectedSessionId: 1, expectedPage: 0 }]);

  // 2. While session 1 page 0 is in flight, repeated intersection events cannot fire a duplicate load
  activeObserverCb([{ isIntersecting: true }]);
  advanceTime(400);
  assert.equal(triggers.length, 1, 'In-flight lock must prevent duplicate load for same (sessionId, page)');

  // 3. Rapid zone switch (session 1 -> session 2 -> session 3) synchronously disconnects observer and cancels stale timers
  const staleObserverCb = activeObserverCb;
  controller.beginTransition(2, 280);
  assert.ok(observerDisconnects >= 1, 'beginTransition must synchronously disconnect active observer');
  staleObserverCb?.([{ isIntersecting: true }]);
  controller.beginTransition(3, 280);
  resolveInFlight?.();
  await Promise.resolve();

  const sentinel3 = makeSentinel(650);
  controller.attachSentinel(sentinel3);
  controller.syncState({
    enabled: true,
    sessionId: 3,
    page: 0,
    isLoadingInitial: false,
    isLoadingMore: false,
    hasMore: true,
    consecutiveEmptyLoads: 0,
  });

  // Before 280ms settle window expires, no trigger may fire for session 3
  advanceTime(200);
  assert.equal(triggers.length, 1, 'Zone-switch settle window must delay premature triggers');

  // After settle window + cooldown expires, exactly one trigger fires for session 3 page 0 (never session 2)
  advanceTime(150);
  assert.deepEqual(triggers, [
    { expectedSessionId: 1, expectedPage: 0 },
    { expectedSessionId: 3, expectedPage: 0 },
  ]);

  // 4. Re-syncing session 3 after page 0 -> page 1 completes keeps same observer and advances to page 1 cleanly
  const creationsBeforePage1 = observerCreations;
  resolveInFlight?.();
  await Promise.resolve();
  controller.syncState({
    enabled: true,
    sessionId: 3,
    page: 1,
    isLoadingInitial: false,
    isLoadingMore: false,
    hasMore: true,
    consecutiveEmptyLoads: 0,
  });
  assert.equal(observerCreations, creationsBeforePage1, 'Observer must not be recreated when page advances in same session');
  advanceTime(320);
  assert.deepEqual(triggers, [
    { expectedSessionId: 1, expectedPage: 0 },
    { expectedSessionId: 3, expectedPage: 0 },
    { expectedSessionId: 3, expectedPage: 1 },
  ]);

  controller.dispose();
  assert.equal(timers.size, 0, 'dispose must clear all pending timers');
});

test('First-party Firebase Auth reverse proxy and strict Firebase-only admin security (no public signup, no local password layer)', async () => {
  const { resolveFirebaseAuthDomain, DEFAULT_FIREBASE_AUTH_DOMAIN } = await import(
    '../src/utils/firebaseAuthDomain.ts'
  );

  // 1. Production HTTPS domain uses first-party host instead of *.firebaseapp.com
  assert.equal(
    resolveFirebaseAuthDomain({
      location: { protocol: 'https:', host: 'trick-a4if.workers.dev', hostname: 'trick-a4if.workers.dev' },
    }),
    'trick-a4if.workers.dev',
  );
  assert.equal(
    resolveFirebaseAuthDomain({
      location: { protocol: 'https:', host: 'tube.example.com', hostname: 'tube.example.com' },
    }),
    'tube.example.com',
  );
  // Explicit override domain wins when valid; invalid override is ignored
  assert.equal(
    resolveFirebaseAuthDomain({
      overrideDomain: 'https://auth.customdomain.org/',
      location: { protocol: 'https:', host: 'trick-a4if.workers.dev', hostname: 'trick-a4if.workers.dev' },
    }),
    'auth.customdomain.org',
  );
  assert.equal(
    resolveFirebaseAuthDomain({
      overrideDomain: 'javascript:alert(1)',
      location: { protocol: 'https:', host: 'trick-a4if.workers.dev', hostname: 'trick-a4if.workers.dev' },
    }),
    'trick-a4if.workers.dev',
  );
  // Local dev / Electron file:// falls back cleanly to default authDomain
  assert.equal(
    resolveFirebaseAuthDomain({
      location: { protocol: 'http:', host: 'localhost:5173', hostname: 'localhost' },
    }),
    DEFAULT_FIREBASE_AUTH_DOMAIN,
  );
  assert.equal(
    resolveFirebaseAuthDomain({
      location: { protocol: 'file:', host: '', hostname: '' },
    }),
    DEFAULT_FIREBASE_AUTH_DOMAIN,
  );

  // 2. Cloudflare wrangler.toml serves SPA assets cleanly with Worker API routes prioritized
  const rootWrangler = fs.readFileSync(path.join(repoRoot, 'wrangler.toml'), 'utf8');
  assert.ok(rootWrangler.includes('run_worker_first = ["/api/*", "/health"]'));
  assert.ok(rootWrangler.includes('not_found_handling = "single-page-application"'));

  // 3. Static security assertions: no public admin signup, no legacy secondary removal password layer
  const firebaseAdminSrc = fs.readFileSync(
    path.join(repoRoot, 'web', 'src', 'utils', 'firebaseAdmin.ts'),
    'utf8',
  );
  const webAppSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');
  const androidRepoSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'firebase', 'AdminControllerRepository.kt'),
    'utf8',
  );

  assert.equal(firebaseAdminSrc.includes('createUserWithEmailAndPassword'), false);
  assert.equal(firebaseAdminSrc.includes('signUpMasterAdminWithEmail'), false);
  assert.equal(firebaseAdminSrc.includes('createSaltedAdminHash'), false);
  assert.equal(firebaseAdminSrc.includes('verifySaltedAdminPassword'), false);
  assert.equal(webAppSrc.includes('Create Admin Account'), false);
  assert.equal(webAppSrc.includes('signUpMasterAdminWithEmail'), false);
  assert.equal(webAppSrc.includes('Unlocked (Local Session)'), false);
  assert.equal(androidRepoSrc.includes('verifyRemovalPassword'), false);
  assert.equal(androidRepoSrc.includes('computeSaltedSha256'), false);
});

test('web/src/App.tsx delegates IntersectionObserver to Ref-based FeedSentinelController and prioritizes fresh videos', async () => {
  const webAppSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');

  // 1. App.tsx must wire FeedSentinelController via callback ref & transition guards (no legacy manual observer hooks)
  assert.ok(webAppSrc.includes("import { FeedSentinelController } from './utils/feedSentinel'"));
  assert.ok(webAppSrc.includes('getFeedSentinelController().beginTransition('));
  assert.ok(webAppSrc.includes('getFeedSentinelController().attachSentinel(node)'));
  assert.ok(webAppSrc.includes('getFeedSentinelController().syncState('));
  assert.ok(webAppSrc.includes('feedSentinelControllerRef.current?.markManualTrigger()'));
  assert.equal(webAppSrc.includes('feedObserverRef'), false, 'Legacy manual feedObserverRef should be removed');
  assert.equal(webAppSrc.includes('sentinelMountTick'), false, 'Legacy sentinelMountTick should be removed');
  assert.ok(webAppSrc.includes('prioritizeFresh: true'), 'App.tsx must enable freshness-first feed ordering');

  // 2. shuffleFeedOrganically places fresh uploads ahead of older evergreen videos while preserving 3-channel diversity & seed variation
  const { shuffleFeedOrganically } = await import('../src/utils/feedRandomizer.ts');
  const now = Date.UTC(2026, 10, 30, 12, 0, 0);
  const DAY = 24 * 60 * 60 * 1000;
  const channels = ['NewsBD', 'TechLab', 'SportsHD', 'MusicHub', 'IslamDaily', 'ComedyBox'];
  const mixedAgeItems = [
    // 6 fresh videos (<= 3 days old)
    ...Array.from({ length: 6 }, (_, i) => ({
      id: `fresh_vid_0${i}`,
      title: `Brand New Upload ${i}`,
      channel: channels[i % channels.length],
      thumbnail: '',
      durationText: '10:00',
      durationSec: 600,
      views: 5000 + i * 100,
      uploadedTimestamp: now - (i + 1) * 12 * 60 * 60 * 1000,
      isShort: false,
    })),
    // 6 older videos (> 200 days old)
    ...Array.from({ length: 6 }, (_, i) => ({
      id: `older_vid_0${i}`,
      title: `Classic Archive Video ${i}`,
      channel: channels[(i + 2) % channels.length],
      thumbnail: '',
      durationText: '14:00',
      durationSec: 840,
      views: 900000 + i * 100,
      uploadedTimestamp: now - (220 + i * 15) * DAY,
      isShort: false,
    })),
  ];

  const shuffled1 = shuffleFeedOrganically(mixedAgeItems, 10101, { prioritizeFresh: true, nowMs: now });
  const shuffled2 = shuffleFeedOrganically(mixedAgeItems, 90909, { prioritizeFresh: true, nowMs: now });

  assert.equal(shuffled1.length, 12);
  const topSixIds1 = shuffled1.slice(0, 6).map((x) => x.id);
  assert.ok(
    topSixIds1.every((id) => id.startsWith('fresh_vid_')),
    `Expected all 6 fresh uploads at the front of the feed, got: ${topSixIds1.join(', ')}`,
  );
  assert.notDeepEqual(
    shuffled1.slice(0, 6).map((x) => x.id),
    shuffled2.slice(0, 6).map((x) => x.id),
    'Different seeds must still vary the order within the fresh tier',
  );

  // 3. Backend interleaveFreshYouTubeItems also surfaces newer uploadedTimestamp items first
  const { interleaveFreshYouTubeItems } = ytHandler;
  const primaryMixed = [
    { id: 'old_p_00001', title: 'Old Primary 1', uploadedTimestamp: now - 400 * DAY },
    { id: 'old_p_00002', title: 'Old Primary 2', uploadedTimestamp: now - 350 * DAY },
    { id: 'new_p_00001', title: 'New Primary 1', uploadedTimestamp: now - 1 * DAY },
    { id: 'new_p_00002', title: 'New Primary 2', uploadedTimestamp: now - 2 * DAY },
  ];
  const discoveryMixed = [
    { id: 'old_d_00001', title: 'Old Discovery 1', uploadedTimestamp: now - 500 * DAY },
    { id: 'old_d_00002', title: 'Old Discovery 2', uploadedTimestamp: now - 450 * DAY },
    { id: 'new_d_00001', title: 'New Discovery 1', uploadedTimestamp: now - 1 * DAY },
    { id: 'new_d_00002', title: 'New Discovery 2', uploadedTimestamp: now - 3 * DAY },
  ];
  const backendFeed = interleaveFreshYouTubeItems(primaryMixed, discoveryMixed, 333);
  const firstFour = backendFeed.slice(0, 4).map((x) => x.id);
  assert.ok(
    firstFour.every((id) => id.startsWith('new_')),
    `Backend interleaver must surface fresh uploads first, got: ${firstFour.join(', ')}`,
  );
});

test('FreeAiRotationKernel auto-rotates routes across calls, cycles multi-key pools, and applies exponential cooldowns', async () => {
  const { freeAiKernel } = ytHandler;
  assert.ok(freeAiKernel, 'api/yt.js must export freeAiKernel');
  freeAiKernel.resetForTesting();

  const origFetch = global.fetch;
  const origGroqKeys = process.env.GROQ_API_KEYS;
  const origGeminiKeys = process.env.GEMINI_API_KEYS;

  try {
    // 1. Multi-key pool parsing & round-robin cycling
    process.env.GROQ_API_KEYS = 'gsk_alpha_key_11111, gsk_beta_key_22222';
    process.env.GEMINI_API_KEYS = 'AIzaSyTestKeyOne11111,AIzaSyTestKeyTwo22222';
    const pools = freeAiKernel.buildConfiguredKeyPools('auto', '');
    assert.deepEqual(pools.groq, ['gsk_alpha_key_11111', 'gsk_beta_key_22222']);
    assert.deepEqual(pools.gemini, ['AIzaSyTestKeyOne11111', 'AIzaSyTestKeyTwo22222']);
    assert.equal(freeAiKernel.pickNextKey('groq', pools.groq), 'gsk_alpha_key_11111');
    assert.equal(freeAiKernel.pickNextKey('groq', pools.groq), 'gsk_beta_key_22222');
    assert.equal(freeAiKernel.pickNextKey('groq', pools.groq), 'gsk_alpha_key_11111');

    // Clear env keys to test pure zero-key rotation
    delete process.env.GROQ_API_KEYS;
    delete process.env.GEMINI_API_KEYS;
    freeAiKernel.resetForTesting();

    // 2. ai_status exposes full kernel telemetry and all 9 provider families
    const statusRes = createMockRes();
    await ytHandler(
      { method: 'GET', url: '/api/yt?action=ai_status', query: { action: 'ai_status' }, headers: {} },
      statusRes,
    );
    assert.equal(statusRes.statusCode, 200);
    const statusJson = JSON.parse(statusRes.bodyText);
    assert.equal(statusJson.rotationMode, 'auto_rotating_kernel');
    assert.ok(statusJson.kernel && statusJson.kernel.zeroKeyRoutes >= 8);
    assert.ok(statusJson.providers.length >= 9);

    // 3. Consecutive zero-key ai_chat calls auto-rotate activeRouteId & increment rotationIndex
    global.fetch = async (url) => {
      const u = String(url);
      if (u.includes('text.pollinations.ai')) {
        return new Response(
          JSON.stringify({ choices: [{ message: { content: 'Kernel OK' } }] }),
          { status: 200, headers: { 'content-type': 'application/json' } },
        );
      }
      return new Response('not found', { status: 404 });
    };

    const call1Res = createMockRes();
    await ytHandler(
      {
        method: 'POST',
        url: '/api/yt?action=ai_chat',
        query: { action: 'ai_chat' },
        headers: { 'content-type': 'application/json' },
        body: { prompt: 'Hello 1', provider: 'auto' },
      },
      call1Res,
    );
    const call2Res = createMockRes();
    await ytHandler(
      {
        method: 'POST',
        url: '/api/yt?action=ai_chat',
        query: { action: 'ai_chat' },
        headers: { 'content-type': 'application/json' },
        body: { prompt: 'Hello 2', provider: 'auto' },
      },
      call2Res,
    );

    const j1 = JSON.parse(call1Res.bodyText);
    const j2 = JSON.parse(call2Res.bodyText);
    assert.equal(j1.ok, true);
    assert.equal(j2.ok, true);
    assert.ok(j1.kernel && j2.kernel, 'ai_chat must return kernel telemetry');
    assert.equal(j2.kernel.rotationIndex, j1.kernel.rotationIndex + 1, 'Kernel rotationIndex must increment on every call');
    assert.notEqual(
      j1.kernel.activeRouteId,
      j2.kernel.activeRouteId,
      'Auto-rotating kernel must rotate active route across consecutive calls',
    );

    // 4. Exponential cooldown on 429 skips failing route on subsequent schedule
    const coolingRouteId = 'pollinations_openai_v1';
    freeAiKernel.recordOutcome(coolingRouteId, false, 120, 429, 'rate_limited');
    const cd1Ms = freeAiKernel.getRouteMetric(coolingRouteId).cooldownUntilMs - Date.now();
    freeAiKernel.recordOutcome(coolingRouteId, false, 120, 429, 'rate_limited');
    const cd2Ms = freeAiKernel.getRouteMetric(coolingRouteId).cooldownUntilMs - Date.now();
    assert.ok(cd1Ms >= 55_000 && cd2Ms > cd1Ms, `Expected exponential 429 backoff (cd1Ms=${cd1Ms}, cd2Ms=${cd2Ms})`);
    assert.equal(freeAiKernel.isRouteCoolingDown(coolingRouteId), true);

    const sampleRoutes = [
      { id: 'pollinations_openai_v1', providerGroup: 'pollinations', tier: 'zero_key' },
      { id: 'pollinations_fast', providerGroup: 'pollinations', tier: 'zero_key' },
      { id: 'pollinations_mistral', providerGroup: 'pollinations', tier: 'zero_key' },
    ];
    const sched = freeAiKernel.scheduleRoutes(sampleRoutes, 'auto', '');
    assert.notEqual(
      sched.ordered[0].id,
      coolingRouteId,
      'Cooling-down route must be deprioritized behind healthy zero-key routes',
    );
    assert.equal(sched.ordered[sched.ordered.length - 1].id, coolingRouteId);
  } finally {
    global.fetch = origFetch;
    if (origGroqKeys === undefined) delete process.env.GROQ_API_KEYS;
    else process.env.GROQ_API_KEYS = origGroqKeys;
    if (origGeminiKeys === undefined) delete process.env.GEMINI_API_KEYS;
    else process.env.GEMINI_API_KEYS = origGeminiKeys;
    freeAiKernel.resetForTesting();
  }
});

test('Zero-Key Auto-Discovering AI Kernel rotates across Google, OVHcloud anonymous Open-Source, HuggingFace Gradio Spaces, and OpenAI-Source without any API key', async () => {
  const { freeAiKernel } = ytHandler;
  freeAiKernel.resetForTesting();
  const origFetch = global.fetch;

  try {
    // 1. Live zero-key model auto-discovery parses gen.pollinations.ai/v1/models and oai.endpoints.kepler.ai.cloud.ovh.net/v1/models
    let sawOvhAuthHeader = false;
    global.fetch = async (url, init = {}) => {
      const u = String(url);
      if (u === 'https://gen.pollinations.ai/v1/models') {
        return new Response(
          JSON.stringify({
            data: [{ id: 'openai-large' }, { id: 'whisper-large-v3' }, { id: 'gemini-search' }],
          }),
          { status: 200, headers: { 'content-type': 'application/json' } },
        );
      }
      if (u === 'https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/models') {
        return new Response(
          JSON.stringify({
            data: [{ id: 'Meta-Llama-3_3-70B-Instruct' }, { id: 'Qwen2.5-72B-Instruct' }, { id: 'bge-m3-embed' }],
          }),
          { status: 200, headers: { 'content-type': 'application/json' } },
        );
      }
      if (u === 'https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions') {
        if (init?.headers && (init.headers.Authorization || init.headers.authorization)) {
          sawOvhAuthHeader = true;
        }
        return new Response(
          JSON.stringify({ choices: [{ message: { content: 'OVH Anonymous Open-Source OK' } }] }),
          { status: 200, headers: { 'content-type': 'application/json' } },
        );
      }
      if (u.includes('.hf.space/gradio_api/call/') && init?.method === 'POST') {
        return new Response(JSON.stringify({ event_id: 'evt_hf_12345' }), {
          status: 200,
          headers: { 'content-type': 'application/json' },
        });
      }
      if (u.includes('.hf.space/gradio_api/call/') && u.endsWith('/evt_hf_12345')) {
        return new Response(
          'event: generating\ndata: ["Thinking..."]\n\nevent: complete\ndata: ["HuggingFace Zero-Key Space OK"]\n\n',
          { status: 200, headers: { 'content-type': 'text/event-stream' } },
        );
      }
      return new Response('unavailable', { status: 404 });
    };

    const discovered = await freeAiKernel.discoverZeroKeyModels(true);
    assert.deepEqual(discovered.pollinationsModels, ['openai-large', 'gemini-search']);
    assert.deepEqual(discovered.ovhModels, ['Meta-Llama-3_3-70B-Instruct', 'Qwen2.5-72B-Instruct']);

    // 2. OVHcloud anonymous keyless call succeeds with ZERO Authorization header
    const ovhRes = createMockRes();
    await ytHandler(
      {
        method: 'POST',
        url: '/api/yt?action=ai_chat',
        query: { action: 'ai_chat' },
        headers: { 'content-type': 'application/json' },
        body: { prompt: 'Test OVH keyless', provider: 'ovh_opensource' },
      },
      ovhRes,
    );
    assert.equal(ovhRes.statusCode, 200);
    const ovhJson = JSON.parse(ovhRes.bodyText);
    assert.equal(ovhJson.ok, true);
    assert.equal(ovhJson.reply, 'OVH Anonymous Open-Source OK');
    assert.equal(sawOvhAuthHeader, false, 'OVH anonymous zero-key tier must NOT send Authorization header');
    assert.equal(ovhJson.kernel.zeroKeyEcosystems, 4);
    assert.ok(ovhJson.kernel.discoveredModelsCount >= 4);

    // 3. HuggingFace Public Gradio Space 2-step SSE call succeeds with ZERO HF token
    const hfRes = createMockRes();
    await ytHandler(
      {
        method: 'POST',
        url: '/api/yt?action=ai_chat',
        query: { action: 'ai_chat' },
        headers: { 'content-type': 'application/json' },
        body: { prompt: 'Test HF Space', provider: 'hf_spaces_zero_key' },
      },
      hfRes,
    );
    assert.equal(hfRes.statusCode, 200);
    const hfJson = JSON.parse(hfRes.bodyText);
    assert.equal(hfJson.ok, true);
    assert.equal(hfJson.reply, 'HuggingFace Zero-Key Space OK');
    assert.ok(String(hfJson.provider).includes('HuggingFace Space'));

    // 4. interleaveByEcosystem rotates across all 4 ecosystems without clustering one provider
    const interleaved = freeAiKernel.interleaveByEcosystem([
      { id: 'g1', ecosystem: 'google_zero_key' },
      { id: 'g2', ecosystem: 'google_zero_key' },
      { id: 'o1', ecosystem: 'ovh_opensource' },
      { id: 'p1', ecosystem: 'openai_source' },
      { id: 'h1', ecosystem: 'hf_public_space' },
    ]);
    assert.deepEqual(
      interleaved.slice(0, 4).map((x) => x.ecosystem),
      ['google_zero_key', 'ovh_opensource', 'openai_source', 'hf_public_space'],
    );

    // 5. Web zeroKeyAiClient integrates official Google Firebase AI Logic SDK (zero manual API key)
    const zeroKeyClientSrc = fs.readFileSync(
      path.join(repoRoot, 'web', 'src', 'utils', 'zeroKeyAiClient.ts'),
      'utf8',
    );
    const fullScreenAiSrc = fs.readFileSync(
      path.join(repoRoot, 'web', 'src', 'components', 'FullScreenAiBotModal.tsx'),
      'utf8',
    );
    const adminAiSrc = fs.readFileSync(
      path.join(repoRoot, 'web', 'src', 'components', 'AdminAiSupportPanel.tsx'),
      'utf8',
    );
    assert.ok(zeroKeyClientSrc.includes("from 'firebase/ai'"));
    assert.ok(zeroKeyClientSrc.includes('new GoogleAIBackend()'));
    assert.ok(
      fullScreenAiSrc.includes('askAutoRotatingAi') ||
        fullScreenAiSrc.includes('askZeroKeyAutoRotatingAi') ||
        webAppSrc.includes('askAutoRotatingAi'),
    );
    assert.ok(
      adminAiSrc.includes('askAutoRotatingAi') || adminAiSrc.includes('askZeroKeyAutoRotatingAi'),
    );
  } finally {
    global.fetch = origFetch;
    freeAiKernel.resetForTesting();
  }
});

test('Verified/Official authenticity scoring, anti-fake full-movie check, regional BD/IN queries, and zero deprecated Gemini 3.x/4.x IDs', async () => {
  const {
    annotateItemAuthenticity,
    rankAndFilterByAuthenticity,
    buildFreshTrendingQueries,
  } = ytHandler;

  const officialMovie = annotateItemAuthenticity({
    id: 'vidOfficial1',
    title: 'New Bangla Full Movie 2026 | Official Release',
    channel: 'Chorki Official',
    durationSec: 7200,
    views: 950000,
    isVerifiedChannel: true,
  });
  const fakeShortMovie = annotateItemAuthenticity({
    id: 'vidFakeShrt1',
    title: 'New Bangla Full Movie 2026 HD Full Film',
    channel: 'Random Reupload 99',
    durationSec: 420,
    views: 1200,
    isVerifiedChannel: false,
  });

  assert.equal(officialMovie.isVerifiedChannel, true);
  assert.equal(officialMovie.isOfficialChannel, true);
  assert.equal(officialMovie.possibleFakeMismatch, false);
  assert.equal(fakeShortMovie.possibleFakeMismatch, true);
  assert.ok(officialMovie.authenticityScore > fakeShortMovie.authenticityScore);

  const rankedAll = rankAndFilterByAuthenticity([fakeShortMovie, officialMovie], { verifiedOnly: false });
  assert.equal(rankedAll[0].id, 'vidOfficial1');

  const verifiedOnly = rankAndFilterByAuthenticity([fakeShortMovie, officialMovie], { verifiedOnly: true });
  assert.equal(verifiedOnly.length, 1);
  assert.equal(verifiedOnly[0].id, 'vidOfficial1');

  const bdQueries = buildFreshTrendingQueries(2026, 'BD');
  const inQueries = buildFreshTrendingQueries(2026, 'IN');
  assert.ok(bdQueries.some((q) => /bangladesh|bangla/i.test(q)));
  assert.ok(inQueries.some((q) => /india|hindi|bollywood/i.test(q)));

  const { classifyAiIntent, parseVideoSummaryResponse, detectCueSpeakerGender } = await import(
    '../src/utils/aiIntent.ts'
  );
  assert.equal(classifyAiIntent('Hi'), 'casual_chat');
  assert.equal(classifyAiIntent('Hello how are you?'), 'casual_chat');
  assert.equal(classifyAiIntent('Is this full movie actually uploaded on YouTube or fake?'), 'youtube_verify');
  assert.equal(classifyAiIntent('Find Arijit Singh latest songs'), 'media_search');

  const summary = parseVideoSummaryResponse(
    'SUMMARY:\nClear overview of building the app.\nTIMESTAMPS:\n- 00:45 - Setup and dependencies\n- 03:15 - Core player architecture\nSTEPS:\n1. Configure environment\n2. Implement playback',
  );
  assert.ok(summary.overview.includes('Clear overview'));
  assert.equal(summary.timestamps.length, 2);
  assert.equal(summary.timestamps[1].timeSec, 195);
  assert.equal(summary.techSteps.length, 2);
  assert.equal(detectCueSpeakerGender('[Female] Hello everyone', 0, 'auto'), 'female');
  assert.equal(detectCueSpeakerGender('[Male] Welcome back', 1, 'auto'), 'male');

  // Guard: no deprecated fake model IDs in Web or API
  const filesToCheck = [
    path.join(repoRoot, 'api', 'yt.js'),
    path.join(repoRoot, 'web', 'api', 'yt.js'),
    path.join(repoRoot, 'web', 'src', 'components', 'AdminAiSupportPanel.tsx'),
    path.join(repoRoot, 'web', 'src', 'components', 'SlideDrawer.tsx'),
    path.join(repoRoot, 'web', 'src', 'App.tsx'),
  ];
  for (const fp of filesToCheck) {
    const content = fs.readFileSync(fp, 'utf8');
    assert.ok(!/gemini-3\.8|gemini-3\.5|gemini-4-argon/i.test(content), `Deprecated model ID found in ${fp}`);
  }
  const appSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');
  const drawerSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'SlideDrawer.tsx'), 'utf8');
  assert.equal(appSrc.includes('type="checkbox"'), false, 'App.tsx must not use raw checkbox inputs');
  assert.equal(drawerSrc.includes('type="checkbox"'), false, 'SlideDrawer.tsx must not use raw checkbox inputs');
});

test('Web resumable download queue engine supports byte-exact HTTP Range Pause, Resume, Cancel and Android-Web parity', async () => {
  const {
    WebDownloadControlSignal,
    createResumableRangeSession,
    fetchResumableRangeMedia,
  } = await import('../src/utils/downloadQueueEngine.ts');

  const origFetch = global.fetch;
  // Build deterministic 96 KB valid MP4 payload (ftypisom header + sequential byte pattern)
  const totalLen = 96 * 1024;
  const payload = new Uint8Array(totalLen);
  const ftyp = [
    0x00, 0x00, 0x00, 0x18,
    0x66, 0x74, 0x79, 0x70,
    0x69, 0x73, 0x6f, 0x6d,
    0x00, 0x00, 0x02, 0x00,
    0x69, 0x73, 0x6f, 0x6d,
    0x6d, 0x70, 0x34, 0x31,
  ];
  payload.set(ftyp, 0);
  for (let i = ftyp.length; i < totalLen; i++) {
    payload[i] = (i * 17 + 31) & 0xff;
  }

  const seenRanges = [];
  const chunkSize = 32 * 1024;

  try {
    global.fetch = async (_url, init = {}) => {
      const rangeHeader = String(init?.headers?.Range || '');
      seenRanges.push(rangeHeader);
      const m = rangeHeader.match(/bytes=(\d+)-(\d*)/i);
      const start = m ? Number(m[1]) : 0;
      const end = m && m[2] ? Math.min(totalLen - 1, Number(m[2])) : totalLen - 1;
      const slice = payload.subarray(start, end + 1);
      return new Response(slice, {
        status: 206,
        headers: {
          'content-type': 'video/mp4',
          'content-range': `bytes ${start}-${end}/${totalLen}`,
          'content-length': String(slice.byteLength),
        },
      });
    };

    // 1. Start download, pause cleanly after first 32 KB slice
    const session = createResumableRangeSession();
    const ctrl1 = new WebDownloadControlSignal();
    const firstPass = await fetchResumableRangeMedia({
      proxyUrl: 'https://trick-a4if.workers.dev/api/yt?action=proxy&url=mock',
      format: 'mp4',
      candidateMime: 'video/mp4',
      session,
      control: ctrl1,
      chunkBytes: chunkSize,
      onProgress: (p) => {
        if (p.downloadedBytes >= chunkSize && !ctrl1.isPaused()) {
          ctrl1.pause();
        }
      },
    });
    assert.equal(firstPass.ok, false);
    assert.equal(firstPass.paused, true);
    assert.equal(session.downloadedBytes, chunkSize);
    assert.equal(seenRanges[0], `bytes=0-${chunkSize - 1}`);

    // 2. Resume from saved byte offset without re-downloading bytes 0..32767
    const ctrl2 = new WebDownloadControlSignal();
    const secondPass = await fetchResumableRangeMedia({
      proxyUrl: 'https://trick-a4if.workers.dev/api/yt?action=proxy&url=mock',
      format: 'mp4',
      candidateMime: 'video/mp4',
      session,
      control: ctrl2,
      chunkBytes: chunkSize,
    });
    assert.equal(secondPass.ok, true);
    assert.ok(secondPass.blob);
    assert.equal(seenRanges[1], `bytes=${chunkSize}-${chunkSize * 2 - 1}`);
    assert.equal(seenRanges[2], `bytes=${chunkSize * 2}-${totalLen - 1}`);

    const assembled = new Uint8Array(await secondPass.blob.arrayBuffer());
    assert.equal(assembled.byteLength, totalLen);
    assert.deepEqual(assembled, payload, 'Resumed MP4 blob must be 100% byte-identical to upstream');

    // 3. Cancel immediately resets partial session
    const cancelSession = createResumableRangeSession();
    const cancelCtrl = new WebDownloadControlSignal();
    cancelCtrl.cancel();
    const cancelledPass = await fetchResumableRangeMedia({
      proxyUrl: 'https://trick-a4if.workers.dev/api/yt?action=proxy&url=mock',
      format: 'mp4',
      candidateMime: 'video/mp4',
      session: cancelSession,
      control: cancelCtrl,
      chunkBytes: chunkSize,
    });
    assert.equal(cancelledPass.ok, false);
    assert.equal(cancelledPass.cancelled, true);
    assert.equal(cancelSession.downloadedBytes, 0);

    // 4. Verify Android <-> Web Download Queue & Watch History parity
    const webAppSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');
    const androidDlSrc = fs.readFileSync(
      path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'DownloadQueueSection.kt'),
      'utf8',
    );
    assert.ok(webAppSrc.includes('ActiveDownloadMiniBar'));
    assert.ok(webAppSrc.includes('DownloadQueuePanel'));
    assert.ok(webAppSrc.includes('watch_history_section'));
    assert.ok(androidDlSrc.includes('ActiveDownloadMiniBar'));
    assert.ok(androidDlSrc.includes('DownloadQueuePanel'));
  } finally {
    global.fetch = origFetch;
  }
});

test('Persistent Download Queue survives restart on Android disk store and Web IndexedDB partials', () => {
  const androidStoreSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'data', 'DownloadQueuePersistenceStore.kt'),
    'utf8',
  );
  const androidVmSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'viewmodel', 'TubeViewModel.kt'),
    'utf8',
  );
  const webOfflineDbSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'utils', 'offlineDb.ts'), 'utf8');
  const webAppSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');

  assert.ok(androidStoreSrc.includes('download_queue_v1.json'));
  assert.ok(androidStoreSrc.includes('restoreQueueAndCleanupOrphans'));
  assert.ok(androidVmSrc.includes('hydratePersistedDownloadQueue'));

  assert.ok(webOfflineDbSrc.includes("STORE_DOWNLOAD_QUEUE = 'download_queue_partials'"));
  assert.ok(webOfflineDbSrc.includes('DB_VERSION = 3'));
  assert.ok(webOfflineDbSrc.includes('export async function savePersistedDownloadTask'));
  assert.ok(webOfflineDbSrc.includes('export async function loadPersistedDownloadQueue'));
  assert.ok(webAppSrc.includes('loadPersistedDownloadQueue'));
  assert.ok(webAppSrc.includes('persistDownloadTaskToDb'));
  assert.ok(webAppSrc.includes("window.addEventListener('beforeunload'"));
});

test('Smart Sleep Timer (15/30/45/60m, End of Video, +5m) & quick seek polish have Android <-> Web parity', () => {
  const androidVmSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'viewmodel', 'TubeViewModel.kt'),
    'utf8',
  );
  const androidStageSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'PlayerStage.kt'),
    'utf8',
  );
  const webAppSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');
  const webPlayerSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'PlayerHost.tsx'), 'utf8');

  assert.ok(androidVmSrc.includes('sleepTimerEndOfVideo'));
  assert.ok(androidVmSrc.includes('fun setSleepTimerEndOfVideo'));
  assert.ok(androidVmSrc.includes('fun extendSleepTimerMinutes'));
  assert.ok(androidStageSrc.includes('SleepTimerOverlayCard'));
  assert.ok(androidStageSrc.includes('player_sleep_timer_btn'));
  assert.ok(androidStageSrc.includes('player_seek_back_10_btn'));
  assert.ok(androidStageSrc.includes('player_seek_forward_10_btn'));
  assert.ok(androidStageSrc.includes('player_hud_feedback_pill'));

  assert.ok(webAppSrc.includes('sleepTimerEndOfVideo'));
  assert.ok(webAppSrc.includes('setSleepTimerEndOfVideoMode'));
  assert.ok(webAppSrc.includes('extendSleepTimerMinutes'));
  assert.ok(webPlayerSrc.includes('web-sleep-timer-panel'));
  assert.ok(webPlayerSrc.includes('web-sleep-end-of-video'));
  assert.ok(webPlayerSrc.includes('web-sleep-extend-5m'));
  const webOverflowSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'PlayerOverflowMenu.tsx'), 'utf8');
  assert.ok(webOverflowSrc.includes('player-seek-back-10'));
  assert.ok(webOverflowSrc.includes('player-seek-forward-10'));
  assert.ok(webPlayerSrc.includes('player-hud-toast'));
});

test('Zero-sign-in community fake report relay, Web/Android audio DSP, Android 11+ anti-tamper queries, and vq cleanup parity', async () => {
  const uniqueVid = `relay${Date.now().toString(36).slice(-6)}`.padEnd(11, 'x').slice(0, 11);
  const chanName = `RelayTestChannel_${Date.now().toString(36)}`;

  // 1) Deduplicate identical reporter token and verify 3 unique reporters trigger global FAKE badge
  const tokens = ['anon_tok_1_abcdef', 'anon_tok_1_abcdef', 'anon_tok_2_abcdef', 'anon_tok_3_abcdef'];
  const responses = [];
  for (const token of tokens) {
    const res = createMockRes();
    await ytHandler(
      {
        method: 'POST',
        url: '/api/yt?action=report_fake',
        query: { action: 'report_fake' },
        headers: { 'x-forwarded-for': `198.51.100.${10 + responses.length}` },
        body: {
          videoId: uniqueVid,
          videoTitle: 'Fake Dubbed Full Movie 2026',
          channelName: chanName,
          reasonCode: 'HERO_THUMBNAIL_MISMATCH',
          platform: 'web',
          reporterToken: token,
        },
      },
      res,
    );
    assert.equal(res.statusCode, 200);
    responses.push(JSON.parse(res.bodyText));
  }
  assert.equal(responses[0].alreadyReported, false);
  assert.equal(responses[1].alreadyReported, true);
  assert.equal(responses[3].communityFakeReports, 3);
  assert.equal(responses[3].communityFlagged, true);
  assert.equal(responses[3].channelStatus, 'FAKE_UPLOADER_CHANNEL');

  const statusRes = createMockRes();
  await ytHandler(
    {
      method: 'GET',
      url: `/api/yt?action=forensic_status&videoId=${uniqueVid}&channelName=${encodeURIComponent(chanName)}`,
      query: { action: 'forensic_status', videoId: uniqueVid, channelName: chanName },
      headers: {},
    },
    statusRes,
  );
  assert.equal(statusRes.statusCode, 200);
  const statusJson = JSON.parse(statusRes.bodyText);
  assert.equal(statusJson.ok, true);
  assert.equal(statusJson.movie.communityFakeReports, 3);
  assert.equal(statusJson.movie.communityFlagged, true);
  assert.equal(statusJson.channel.status, 'FAKE_UPLOADER_CHANNEL');

  // 2) Verify Web Noise Filter switch, iframe warning/direct-stream button, and vq=hd1080 removal
  const webPlayerSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'PlayerHost.tsx'), 'utf8');
  const webDrawerSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'SlideDrawer.tsx'), 'utf8');
  const webOverflowSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'PlayerOverflowMenu.tsx'), 'utf8');
  assert.ok(webOverflowSrc.includes('player-noise-filter-switch'));
  assert.ok(webOverflowSrc.includes('unlock-direct-stream-dsp-btn'));
  assert.ok(webDrawerSrc.includes('noiseFilter'));
  assert.ok(!webPlayerSrc.includes('&vq='), 'Deprecated &vq= query param must be removed from Web YouTube embed');

  // 3) Verify Android manifest <queries>, native NoiseSuppressor, active-speech dubbing ducking, and vq cleanup
  const manifestSrc = fs.readFileSync(path.join(repoRoot, 'app', 'src', 'main', 'AndroidManifest.xml'), 'utf8');
  const androidStageSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'PlayerStage.kt'),
    'utf8',
  );
  const androidDubSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'util', 'VideoDubbingSpeaker.kt'),
    'utf8',
  );
  const androidFeedSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'VideoFeedGrid.kt'),
    'utf8',
  );
  assert.ok(manifestSrc.includes('bin.mt.plus'));
  assert.ok(manifestSrc.includes('org.lsposed.manager'));
  assert.ok(androidStageSrc.includes('android.media.audiofx.NoiseSuppressor'));
  assert.ok(!androidStageSrc.includes('&vq='), 'Deprecated &vq= query param must be removed from Android YouTube embed');
  assert.ok(androidDubSrc.includes('UtteranceProgressListener'));
  assert.ok(androidFeedSrc.includes('feed_sleep_timer_badge'));
});

test('Playback stability & YouTube-style minimize parity: no 1s reload auto-reverse, SEEK_CLOSEST scrubbing, live resume, capped player height, and persistent Web mini-player', () => {
  const androidStageSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'PlayerStage.kt'),
    'utf8',
  );
  const androidVmSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'viewmodel', 'TubeViewModel.kt'),
    'utf8',
  );
  const androidMainSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'MainActivity.kt'),
    'utf8',
  );
  const webPlayerSrc = fs.readFileSync(
    path.join(repoRoot, 'web', 'src', 'components', 'PlayerHost.tsx'),
    'utf8',
  );
  const webAppSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');
  const webCssSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'styles.css'), 'utf8');

  // 1) Android YouTubeWebPlayer must NOT put startPositionSec into tagKey (caused 1-second auto-reload/reverse)
  assert.ok(androidStageSrc.includes('val initialStartSec = remember(safeVideoId, reloadNonce)'));
  assert.ok(androidStageSrc.includes('val tagKey = "${safeVideoId}_$reloadNonce"'));
  assert.ok(!androidStageSrc.includes('val tagKey = "${safeVideoId}_${reloadNonce}_$startPositionSec"'));

  // 2) Android NativeDspMediaPlayer accurate SEEK_CLOSEST + scrubbing guard + fast 1KB direct probe + smooth Play/Pause
  assert.ok(androidStageSrc.includes('MediaPlayer.SEEK_CLOSEST'));
  assert.ok(androidStageSrc.includes('isUserScrubbing'));
  assert.ok(androidStageSrc.includes('seekGuardUntilMs'));
  assert.ok(androidStageSrc.includes('onValueChangeFinished'));
  assert.ok(androidStageSrc.includes('toggleNativePlayPause'));
  assert.ok(androidStageSrc.includes('needsChunkedProxyFor'));

  // 3) Android TubeViewModel preserves liveResumeMs and never hijacks an already-playing YouTube stream back to 0:00
  assert.ok(androidVmSrc.includes('val liveResumeMs = maxOf('));
  assert.ok(androidVmSrc.includes('lastKnownForegroundPlaying &&'));

  // 4) Android YouTube-style minimize overlay button, swipe-down handle, capped expanded height so feed stays visible
  assert.ok(androidStageSrc.includes('player_overlay_minimize_btn'));
  assert.ok(androidStageSrc.includes('player_drag_minimize_handle'));
  assert.ok(androidStageSrc.includes('player_system_pip_btn'));
  assert.ok(androidMainSrc.includes('maxExpandedPlayerHeightDp'));

  // 5) Web persistent mounted live mini-player + seekGuardUntilRef + responsive Play/Pause
  assert.ok(webPlayerSrc.includes('seekGuardUntilRef'));
  assert.ok(webPlayerSrc.includes('player-shell-minimized'));
  assert.ok(webPlayerSrc.includes('player-stage-minimize-btn'));
  assert.ok(webAppSrc.includes('isMinimized={effectiveIsMiniPlayer}'));
  assert.ok(webCssSrc.includes('.player-shell.player-shell-minimized'));
});

test('Auto-floating mini-player when scrolling away from active video player has Android <-> Web parity', () => {
  const androidGridSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'VideoFeedGrid.kt'),
    'utf8',
  );
  const androidMainSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'MainActivity.kt'),
    'utf8',
  );
  const androidStageSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'PlayerStage.kt'),
    'utf8',
  );
  const webAppSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');
  const webPlayerSrc = fs.readFileSync(
    path.join(repoRoot, 'web', 'src', 'components', 'PlayerHost.tsx'),
    'utf8',
  );
  const webCssSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'styles.css'), 'utf8');

  // Android scroll-away detection + animated spacer + draggable floating PiP card
  assert.ok(androidGridSrc.includes('onScrollAwayFromPlayerChanged'));
  assert.ok(androidGridSrc.includes('scrollToTopNonce'));
  assert.ok(androidMainSrc.includes('isScrollFloatingMini'));
  assert.ok(androidMainSrc.includes('animateDpAsState'));
  assert.ok(androidMainSrc.includes('onFloatingDragDelta'));
  assert.ok(androidStageSrc.includes('floating_mini_player_drag_handle'));
  assert.ok(androidStageSrc.includes('mini_player_expand_btn'));
  assert.ok(androidStageSrc.includes('detectDragGestures'));

  // Web IntersectionObserver scroll-away floating mini-player + reserved height + pointer drag
  assert.ok(webAppSrc.includes('isScrollFloatingMini'));
  assert.ok(webAppSrc.includes('reservedPlayerHeight'));
  assert.ok(webAppSrc.includes('new IntersectionObserver'));
  assert.ok(webPlayerSrc.includes('floating-mini-player-drag-handle'));
  assert.ok(webPlayerSrc.includes('handleMiniDragPointerDown'));
  assert.ok(webCssSrc.includes('.player-mini-drag-bar'));
});

test('Root package.json and package-lock.json exist and stay synced for Cloudflare Workers/Pages npm clean-install', () => {
  const rootPkg = JSON.parse(fs.readFileSync(path.join(repoRoot, 'package.json'), 'utf8'));
  const rootLock = JSON.parse(fs.readFileSync(path.join(repoRoot, 'package-lock.json'), 'utf8'));

  assert.equal(rootPkg.name, rootLock.name);
  assert.equal(rootPkg.version, rootLock.version);
  assert.equal(rootLock.lockfileVersion, 3);
  assert.equal(rootLock.packages[''].name, rootPkg.name);
  assert.equal(rootLock.packages[''].version, rootPkg.version);
  assert.ok(typeof rootPkg.scripts.build === 'string' && rootPkg.scripts.build.includes('web'));
  assert.ok(typeof rootPkg.scripts.deploy === 'string' && rootPkg.scripts.deploy.includes('wrangler deploy'));
});

test('Fast MP4 stream extraction, parallel batch failover, and advanced background preloading stay synced across Worker, API, Android, and Web', () => {
  const workerSrc = fs.readFileSync(path.join(repoRoot, 'cloudflare-worker', 'worker.js'), 'utf8');
  const apiSrc = fs.readFileSync(path.join(repoRoot, 'api', 'yt.js'), 'utf8');
  const prebufSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'service', 'PrebufferedAudioDataSource.kt'),
    'utf8',
  );
  const mediaApiSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'data', 'MediaApiClient.kt'),
    'utf8',
  );
  const vmSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'viewmodel', 'TubeViewModel.kt'),
    'utf8',
  );
  const stageSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'PlayerStage.kt'),
    'utf8',
  );
  const gridSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'VideoFeedGrid.kt'),
    'utf8',
  );
  const mainSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'MainActivity.kt'),
    'utf8',
  );
  const webAppSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');
  const webPlayerSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'PlayerHost.tsx'), 'utf8');

  // 1) Backend early-exit racing + proxyUrl inclusion
  assert.ok(workerSrc.includes('raceWithEarlyExit'));
  assert.ok(apiSrc.includes('raceWithEarlyExit'));
  assert.ok(apiSrc.includes('proxyUrl:'));

  // 2) Android 0ms PrewarmedVideoHeadCache + in-flight deduplication + fixed server-IP-bound ranking
  assert.ok(prebufSrc.includes('object PrewarmedVideoHeadCache'));
  assert.ok(prebufSrc.includes('VIDEO_FAST_PROBE_BYTES'));
  assert.ok(mediaApiSrc.includes('inFlightStreamFetches'));
  assert.ok(mediaApiSrc.includes('getCachedStreamFor'));
  assert.ok(mediaApiSrc.includes('prewarmVideoStreamHead'));
  assert.ok(mediaApiSrc.includes('cloudServerDirectUrls'));

  // 3) Android ViewModel + Grid scroll-based & upcoming background prewarming
  assert.ok(vmSrc.includes('prefetchVisibleFeedStreams'));
  assert.ok(vmSrc.includes('prewarmUpcomingVideosAfter'));
  assert.ok(gridSrc.includes('onVisibleItemsChanged'));
  assert.ok(mainSrc.includes('prefetchVisibleFeedStreams'));

  // 4) Android PlayerStage 0ms prewarmed cache consumption + parallel 4-way batch failover
  assert.ok(stageSrc.includes('PrewarmedVideoHeadCache.get(media.id)'));
  assert.ok(stageSrc.includes('PrewarmedVideoHeadCache.put('));
  assert.ok(stageSrc.includes('PrewarmedVideoHeadCache.invalidate(media.id)'));
  assert.ok(stageSrc.includes('completedBatchCount'));
  assert.ok(stageSrc.includes('.take(4)'));

  // 5) Web cache-first MP4 resolution, 15-min stream cache TTL, upcoming queue prewarmer, and tighter watchdogs
  assert.ok(webAppSrc.includes('now - cached.at < 900_000'));
  assert.ok(webAppSrc.includes("resolveStreamsFast(item.id, 7500, false, 'all')"));
  assert.ok(webAppSrc.includes('Worker 4b: Pre-warm'));
  assert.ok(webPlayerSrc.includes('4800'));
});

test('Animated skeleton placeholders and 256KB MP4 RAM pre-buffering have Android <-> Web parity', () => {
  const androidGridSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'VideoFeedGrid.kt'),
    'utf8',
  );
  const prebufSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'service', 'PrebufferedAudioDataSource.kt'),
    'utf8',
  );
  const mediaApiSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'data', 'MediaApiClient.kt'),
    'utf8',
  );
  const stageSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'PlayerStage.kt'),
    'utf8',
  );
  const webAppSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');
  const webPlayerSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'PlayerHost.tsx'), 'utf8');
  const webCssSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'styles.css'), 'utf8');

  // 1) Android animated shimmer skeleton cards (initial + pagination + Shorts)
  assert.ok(androidGridSrc.includes('rememberFeedShimmerBrush'));
  assert.ok(androidGridSrc.includes('VideoFeedSkeletonCard'));
  assert.ok(androidGridSrc.includes('ShortSkeletonCard'));
  assert.ok(androidGridSrc.includes('feed_skeleton_loading_header'));
  assert.ok(androidGridSrc.includes('video_more_skeleton_card_'));

  // 2) Web animated shimmer skeleton grids (initial + pagination + Shorts) + buffering shimmer bar
  assert.ok(webAppSrc.includes('video-skeleton-card'));
  assert.ok(webAppSrc.includes('short-skeleton-card'));
  assert.ok(webAppSrc.includes('video-skeleton-more-wrap'));
  assert.ok(webCssSrc.includes('@keyframes skeletonShimmerSweep'));
  assert.ok(webPlayerSrc.includes('player-buffering-shimmer-bar'));

  // 3) True 256KB MP4 RAM pre-buffering + eager first-window prefetch + universal PrebufferedHttpMediaDataSource playback
  assert.ok(prebufSrc.includes('VIDEO_PREBUFFER_BYTES = 256 * 1024'));
  assert.ok(prebufSrc.includes('schedulePrefetch(headBytes.size.toLong())'));
  assert.ok(mediaApiSrc.includes('AudioStreamPreloader.VIDEO_PREBUFFER_BYTES'));
  assert.ok(stageSrc.includes('canUsePrebufferedMp4'));
  assert.ok(stageSrc.includes('if (embedError != null && !latestIsDirectStreamLoading && !isVideoPlaying)'));
  assert.ok(webAppSrc.includes('prebufferMp4Head'));
});

test('Audit regression guards: HLS proxy exclusion, early-exit fetch aborts, cancellable probes, shared prefetch pool, and responsive shimmer', async () => {
  // 1) Behavioral test on Cloudflare Worker: HLS .m3u8 gets empty proxyUrl, MP4 gets proxyUrl, and slow losing InnerTube fetch aborts on early exit
  const workerMod = await import('../../cloudflare-worker/worker.js');
  const worker = workerMod.default;
  const origFetch = global.fetch;
  let abortedLosingFetches = 0;
  try {
    let callIdx = 0;
    global.fetch = async (url, init) => {
      const u = String(url);
      if (u.includes('/youtubei/v1/player')) {
        callIdx += 1;
        if (callIdx === 1) {
          return new Response(
            JSON.stringify({
              playabilityStatus: { status: 'OK' },
              streamingData: {
                formats: [
                  {
                    url: 'https://rr1---sn-test.googlevideo.com/videoplayback?itag=18',
                    mimeType: 'video/mp4; codecs="avc1.42001E, mp4a.40.2"',
                    height: 360,
                    qualityLabel: '360p',
                    bitrate: 650000,
                  },
                ],
                adaptiveFormats: [
                  {
                    url: 'https://rr1---sn-test.googlevideo.com/videoplayback?itag=140',
                    mimeType: 'audio/mp4; codecs="mp4a.40.2"',
                    audioQuality: 'AUDIO_QUALITY_MEDIUM',
                    bitrate: 128000,
                  },
                ],
                hlsManifestUrl: 'https://manifest.googlevideo.com/api/manifest/hls_variant/example/master.m3u8',
              },
            }),
            { status: 200, headers: { 'content-type': 'application/json' } },
          );
        }
        return await new Promise((_resolve, reject) => {
          const onAbort = () => {
            abortedLosingFetches += 1;
            const err = new Error('Aborted');
            err.name = 'AbortError';
            reject(err);
          };
          if (init?.signal?.aborted) {
            onAbort();
          } else {
            init?.signal?.addEventListener('abort', onAbort, { once: true });
          }
        });
      }
      return new Response(null, { status: 404 });
    };

    const edgeRes = await worker.fetch(
      new Request('https://tricka4if-edge.workers.dev/api/yt?action=streams&v=dQw4w9WgXcQ&fresh=1', { method: 'GET' }),
      {},
      {},
    );
    assert.equal(edgeRes.status, 200);
    const body = await edgeRes.json();
    const mp4Cand = (body.videoCandidates || []).find((c) => String(c.mimeType).includes('mp4'));
    const hlsCand = (body.videoCandidates || []).find(
      (c) => String(c.mimeType).includes('mpegurl') || String(c.url).includes('.m3u8'),
    );
    assert.ok(mp4Cand && mp4Cand.proxyUrl.startsWith('/api/yt?action=proxy'), 'MP4 candidate must keep proxyUrl');
    assert.ok(hlsCand, 'HLS candidate should be present');
    assert.equal(hlsCand.proxyUrl, '', 'HLS .m3u8 manifest must NOT be wrapped in byte-range proxyUrl');
    assert.ok(abortedLosingFetches >= 1, 'Losing InnerTube fetches must be aborted when race exits early');
  } finally {
    global.fetch = origFetch;
  }

  // 2) Web TypeScript fallback fix + prebufferMp4Head body drain + PlayerHost mediaRef watchdog fix
  const webAppSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');
  const webPlayerSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'PlayerHost.tsx'), 'utf8');
  assert.ok(!webAppSrc.includes('healthyHost:'), 'Invalid MirrorProbeStatus field healthyHost must be removed');
  assert.ok(!webAppSrc.includes('probedCount:'), 'Invalid MirrorProbeStatus field probedCount must be removed');
  assert.ok(webAppSrc.includes('await res.arrayBuffer()'), 'prebufferMp4Head must drain response body bytes');
  assert.ok(webPlayerSrc.includes('const mediaRef = useRef(media)'), 'PlayerHost must sync mediaRef for watchdog');
  assert.ok(
    webPlayerSrc.includes('[isYouTube, isMp3Mode, directSrc, media.id, directCandidateIdx, directCandidates.length]'),
    'PlayerHost loadWatchdog effect must depend on media.id rather than full media object',
  );

  // 3) Backend api/yt.js HLS proxy skip + tierAbort cancellation
  const apiSrc = fs.readFileSync(path.join(repoRoot, 'api', 'yt.js'), 'utf8');
  assert.ok(apiSrc.includes("proxyUrl: isHls ? '' : buildProxyPath(url, uaKey)"));
  assert.ok(apiSrc.includes('() => tierAbort.abort()'));

  // 4) Android audit fixes: cancellable OkHttp preload, shared daemon pool, explicit startInitialPrefetch, IOException rethrow, atomic dedupe, 4KB probe, shared responsive shimmer
  const prebufSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'service', 'PrebufferedAudioDataSource.kt'),
    'utf8',
  );
  const mediaApiSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'data', 'MediaApiClient.kt'),
    'utf8',
  );
  const stageSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'PlayerStage.kt'),
    'utf8',
  );
  const gridSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'VideoFeedGrid.kt'),
    'utf8',
  );

  assert.ok(prebufSrc.includes('suspend fun preloadHeadCancellable('));
  assert.ok(prebufSrc.includes('SHARED_PREFETCH_EXECUTOR'));
  assert.ok(prebufSrc.includes('fun startInitialPrefetch()'));
  assert.ok(prebufSrc.includes('throw e'));
  assert.ok(mediaApiSrc.includes('val existing = inFlightStreamFetches.putIfAbsent(inFlightKey, candidate)'));
  assert.ok(mediaApiSrc.includes('preloadHeadCancellable('));
  assert.ok(mediaApiSrc.includes('val isHlsCandidate = DownloadFormatResolver.isHlsCandidate(directUrl, mime)'));
  assert.ok(stageSrc.includes('matchesActiveCandidates'));
  assert.ok(stageSrc.includes('AudioStreamPreloader.VIDEO_FAST_PROBE_BYTES'));
  assert.ok(stageSrc.includes('preparedPrebuffered.startInitialPrefetch()'));
  assert.ok(gridSrc.includes('rememberSharedFeedShimmerProgress'));
  assert.ok(gridSrc.includes('feed_refresh_shimmer_strip'));
  assert.ok(!gridSrc.includes('-320f + shifted * 1240f'));
});

test('Cloudflare Worker serves full-stack SPA static assets when ASSETS binding exists and trusts .workers.dev/.pages.dev', async () => {
  const workerMod = await import('../../cloudflare-worker/worker.js');
  const worker = workerMod.default;
  const { resolveAllowedCorsOrigin } = worker._internal;

  assert.equal(resolveAllowedCorsOrigin('https://trick-a4if.example.workers.dev'), 'https://trick-a4if.example.workers.dev');
  assert.equal(resolveAllowedCorsOrigin('https://trick-a4if.pages.dev'), 'https://trick-a4if.pages.dev');

  const assetsMock = {
    async fetch(req) {
      const u = new URL(req.url);
      if (u.pathname === '/' || u.pathname === '/index.html') {
        return new Response('<!doctype html><html><body>TRICK A4IF TUBE</body></html>', {
          status: 200,
          headers: { 'content-type': 'text/html; charset=utf-8' },
        });
      }
      return new Response('Not Found', { status: 404 });
    },
  };

  // Root HTML serves bundled web app when ASSETS binding is present
  const rootHtmlRes = await worker.fetch(
    new Request('https://trick-a4if.workers.dev/', { headers: { Accept: 'text/html' } }),
    { ASSETS: assetsMock },
    {},
  );
  assert.equal(rootHtmlRes.status, 200);
  const htmlText = await rootHtmlRes.text();
  assert.ok(htmlText.includes('TRICK A4IF TUBE'));

  // SPA navigation route falls back to /index.html
  const spaRes = await worker.fetch(
    new Request('https://trick-a4if.workers.dev/watch/dQw4w9WgXcQ', { headers: { Accept: 'text/html' } }),
    { ASSETS: assetsMock },
    {},
  );
  assert.equal(spaRes.status, 200);

  // /health always returns Edge JSON even when ASSETS binding is present
  const healthRes = await worker.fetch(
    new Request('https://trick-a4if.workers.dev/health'),
    { ASSETS: assetsMock },
    {},
  );
  assert.equal(healthRes.status, 200);
  const healthJson = await healthRes.json();
  assert.equal(healthJson.ok, true);
  assert.equal(healthJson.staticAssetsHosted, true);

  const { isTrustedGitHubDownloadUrl } = await import('../src/utils/versionCheck.ts');
  assert.equal(isTrustedGitHubDownloadUrl('https://trick-a4if.myaccount.workers.dev/api/download/apk'), true);
  assert.equal(isTrustedGitHubDownloadUrl('https://trick-a4if.pages.dev/api/download/exe'), true);

  const rootWrangler = fs.readFileSync(path.join(repoRoot, 'wrangler.toml'), 'utf8');
  assert.ok(rootWrangler.includes('directory = "web/dist"'));
  assert.ok(rootWrangler.includes('binding = "ASSETS"'));
});

test('Drawer cleanup, slide-out Gemini tab, strict MP4/MP3 lock, and Tier 2 YouTube bot unblockers stay in parity across Web, Worker, and Android', () => {
  const workerSrc = fs.readFileSync(path.join(repoRoot, 'cloudflare-worker', 'worker.js'), 'utf8');
  const webAppSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');
  const webDrawerSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'SlideDrawer.tsx'), 'utf8');
  const webCssSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'styles.css'), 'utf8');
  const vmSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'viewmodel', 'TubeViewModel.kt'),
    'utf8',
  );
  const mediaApiSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'data', 'MediaApiClient.kt'),
    'utf8',
  );
  const androidDrawerSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'SlideDrawerContent.kt'),
    'utf8',
  );

  // 1. Control panel removes Cloudflare/update cards and Check Updates buttons; single Gemini launcher lives in TopBar
  assert.equal(androidDrawerSrc.includes('drawer_cloudflare_edge_card'), false);
  assert.equal(androidDrawerSrc.includes('drawer_app_updates_card'), false);
  assert.equal(androidDrawerSrc.includes('check_updates_btn'), false);
  assert.equal(webDrawerSrc.includes('Check Updates'), false);
  assert.equal(webDrawerSrc.includes('onOpenFullScreenAi'), false);
  assert.ok(webAppSrc.includes('topbar-ai-btn'));
  assert.ok(webCssSrc.includes('control-panel-fullscreen'));

  // 2. Strict MP4 lock: neither Android nor Web auto-flips MP4 loading into MP3 mode
  assert.equal(vmSrc.includes('playbackMode = PlaybackMode.MP3'), true);
  const retryDirectIdx = vmSrc.indexOf('fun retryDirectStream(');
  const nextFnIdx = vmSrc.indexOf('fun addToQueue(', retryDirectIdx);
  const retryDirectBody = vmSrc.slice(retryDirectIdx, nextFnIdx);
  assert.equal(retryDirectBody.includes('PlaybackMode.MP3'), false);
  assert.equal(webAppSrc.includes("setPlaybackMode('MP3');\n        void startMp3AudioEngine"), false);

  // 3. YouTube Tier 2 embed/testsuite bot-unblockers present in both Worker and Android MediaApiClient
  for (const clientName of ['TVHTML5_SIMPLY_EMBEDDED_PLAYER', 'WEB_EMBEDDED_PLAYER', 'ANDROID_TESTSUITE']) {
    assert.ok(workerSrc.includes(clientName), `Worker must include ${clientName}`);
    assert.ok(mediaApiSrc.includes(`clientName = "${clientName}"`), `Android tier2UnblockClients must include ${clientName}`);
  }
});

test('BlazeFace TFLite assets, category de-duplication, 5-tab Control Panel, Unlisted gallery controls, and Admin Live Debugger Fix stay in parity', () => {
  // 1. Bundled BlazeFace TFLite model present on both Android and Web
  const androidTflite = path.join(repoRoot, 'app', 'src', 'main', 'assets', 'blaze_face_short_range.tflite');
  const webTflite = path.join(repoRoot, 'web', 'public', 'models', 'blaze_face_short_range.tflite');
  assert.equal(fs.existsSync(androidTflite), true, 'Android BlazeFace .tflite must exist');
  assert.equal(fs.existsSync(webTflite), true, 'Web BlazeFace .tflite must exist');
  assert.ok(fs.statSync(androidTflite).size > 100_000, 'Android BlazeFace .tflite must be non-trivial');
  assert.ok(fs.statSync(webTflite).size > 100_000, 'Web BlazeFace .tflite must be non-trivial');

  // 2. Duplicate/unwanted categories removed from active zone catalogs across Android and Web
  const zoneCatalogSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'util', 'ZoneCatalog.kt'),
    'utf8',
  );
  const webZonesSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'utils', 'zones.ts'), 'utf8');
  assert.equal(zoneCatalogSrc.includes('id = "bajibala_natok"'), false);
  assert.equal(zoneCatalogSrc.includes('id = "bangla_natok"'), false);
  assert.ok(zoneCatalogSrc.includes('id = "natok"'));
  assert.equal(webZonesSrc.includes("id: 'bajibala_natok'"), false);
  assert.equal(webZonesSrc.includes("id: 'bangla_natok'"), false);
  assert.ok(webZonesSrc.includes("id: 'natok'"));

  // 3. Full-screen 5-tab Control Panel + no nav_tab_ai + Unlisted direct gallery actions + Admin Live Debugger
  const mediaModelsSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'model', 'MediaModels.kt'),
    'utf8',
  );
  const mainActivitySrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'MainActivity.kt'),
    'utf8',
  );
  const videoFeedGridSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'VideoFeedGrid.kt'),
    'utf8',
  );
  const adminStudioSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'AdminStudioOpsPanels.kt'),
    'utf8',
  );
  const adminOpsWebSrc = fs.readFileSync(
    path.join(repoRoot, 'web', 'src', 'components', 'AdminOpsPanel.tsx'),
    'utf8',
  );
  const webAppSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');

  for (const tabName of ['ZONES', 'PLAYLISTS', 'SAFETY', 'PLAYBACK', 'DOWNLOADS']) {
    assert.ok(mediaModelsSrc.includes(tabName), `Android DrawerTab missing ${tabName}`);
  }
  assert.equal(mediaModelsSrc.includes('AI_BOT,'), false);
  assert.equal(mainActivitySrc.includes('nav_tab_ai'), false);
  assert.ok(mainActivitySrc.includes('topbar_fullscreen_ai_btn'));

  assert.ok(videoFeedGridSrc.includes('unlisted_video_direct_card'));
  assert.ok(videoFeedGridSrc.includes('unlisted_gallery_mp4_btn'));
  assert.ok(videoFeedGridSrc.includes('unlisted_gallery_mp3_btn'));
  assert.ok(webAppSrc.includes('unlisted-video-direct-card'));

  assert.ok(adminStudioSrc.includes('admin_live_debugger_card'));
  assert.ok(adminStudioSrc.includes('admin_run_live_debug_btn'));
  assert.ok(adminStudioSrc.includes('admin_auto_fix_all_btn'));
  assert.ok(adminOpsWebSrc.includes('admin-live-debugger-card'));
  assert.ok(adminOpsWebSrc.includes('admin-run-live-debug-btn'));
  assert.ok(adminOpsWebSrc.includes('admin-auto-fix-all-btn'));
});

test('Responsive mobile/desktop dashboards, header filter removal into control panel, and movie/islamic category deduplication stay in parity', async () => {
  const zoneCatalogSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'util', 'ZoneCatalog.kt'),
    'utf8',
  );
  const mainActivitySrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'MainActivity.kt'),
    'utf8',
  );
  const androidDrawerSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'SlideDrawerContent.kt'),
    'utf8',
  );
  const webZonesSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'utils', 'zones.ts'), 'utf8');
  const webAppSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');
  const webDrawerSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'SlideDrawer.tsx'), 'utf8');
  const webCssSrc = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'styles.css'), 'utf8');

  // 1. Overlapping movie/natok/islamic duplicates removed from ZONES while normalized cleanly
  for (const removedId of [
    'new_movies',
    'bd_movies',
    'indian_bangla_movie',
    'kolkata_bangla',
    'waz_mahfil',
    'dua_mahfil',
    'zakir_naik',
  ]) {
    assert.equal(zoneCatalogSrc.includes(`id = "${removedId}"`), false, `Android ZONES must exclude ${removedId}`);
    assert.equal(webZonesSrc.includes(`id: '${removedId}'`), false, `Web ZONES must exclude ${removedId}`);
  }
  for (const keptId of ['movie_zone', 'bangla_movie', 'hindi_movie', 'hindi_bangla_dub', 'natok', 'islamic_zone']) {
    assert.ok(zoneCatalogSrc.includes(`id = "${keptId}"`), `Android ZONES must include ${keptId}`);
    assert.ok(webZonesSrc.includes(`id: '${keptId}'`), `Web ZONES must include ${keptId}`);
  }
  const { resolveZoneById, normalizeZoneId } = await import('../src/utils/zones.ts');
  assert.equal(normalizeZoneId('new_movies'), 'movie_zone');
  assert.equal(normalizeZoneId('bd_movies'), 'bangla_movie');
  assert.equal(normalizeZoneId('indian_bangla_movie'), 'bangla_movie');
  assert.equal(normalizeZoneId('waz_mahfil'), 'islamic_zone');
  assert.equal(resolveZoneById('dua_mahfil').id, 'islamic_zone');

  // 2. Topbar filter/slider toggle removed from header and moved inside Control Panel
  assert.equal(mainActivitySrc.includes('topbar_filters_btn'), false);
  assert.equal(mainActivitySrc.includes('advanced_search_filters'), false);
  assert.equal(webAppSrc.includes('topbar-filters-btn'), false);
  assert.equal(webAppSrc.includes('SearchFilterPanel'), false);

  assert.ok(androidDrawerSrc.includes('onDurationFilterChange'));
  assert.ok(androidDrawerSrc.includes('onSortChange'));
  assert.ok(androidDrawerSrc.includes('onResetFilters'));
  assert.ok(webDrawerSrc.includes('onSelectDuration'));
  assert.ok(webDrawerSrc.includes('onSelectSort'));
  assert.ok(webDrawerSrc.includes('onResetFilters'));

  // 3. Upgraded full-screen Control Panel & Mobile/Windows responsive dashboard parity (status strip removed per user request)
  assert.equal(androidDrawerSrc.includes('control_panel_status_strip'), false);
  assert.ok(androidDrawerSrc.includes('ControlPanelSectionCard'));
  assert.ok(androidDrawerSrc.includes('GridCells.Adaptive'));
  assert.ok(mainActivitySrc.includes('nav_rail_controls'));

  assert.equal(webDrawerSrc.includes('control-panel-summary-strip'), false);
  assert.ok(webDrawerSrc.includes('control-panel-bento-grid'));
  assert.ok(webDrawerSrc.includes('control-panel-section-card'));
  assert.ok(webAppSrc.includes('dashboard-nav'));
  assert.ok(webAppSrc.includes('desktop-rail-only-btn'));
  assert.ok(webCssSrc.includes('.control-panel-bento-grid'));
  assert.ok(webCssSrc.includes('@media (min-width: 900px)'));
  assert.ok(webCssSrc.includes('.drawer-sheet.control-panel-fullscreen'));
});

test('Server-side YouTube cookies (Netscape cookies.txt / base64 / header), SAPISIDHASH signing, and native-client isolation stay synced across api/yt.js and Cloudflare Worker', async () => {
  const workerMod = await import('../../cloudflare-worker/worker.js');
  const worker = workerMod.default;
  const apiMod = await import('../../api/yt.js');
  const apiExports = apiMod.default?.parseYouTubeCookieInput ? apiMod.default : apiMod;

  const fixedNow = 1_800_000_000;
  const futureExp = fixedNow + 86_400;
  const pastExp = fixedNow - 10;
  const sampleNetscape = [
    '# Netscape HTTP Cookie File',
    `.youtube.com\tTRUE\t/\tTRUE\t${futureExp}\tSAPISID\ttest_sapisid_val`,
    `.youtube.com\tTRUE\t/\tTRUE\t${futureExp}\t__Secure-1PAPISID\ttest_1p_val`,
    `.youtube.com\tTRUE\t/\tTRUE\t${futureExp}\t__Secure-3PAPISID\ttest_3p_val`,
    `#HttpOnly_.youtube.com\tTRUE\t/\tTRUE\t${futureExp}\tSID\ttest_sid_val`,
    `.youtube.com\tTRUE\t/\tTRUE\t${pastExp}\tLOGIN_INFO\texpired_login_val`,
    `.example.com\tTRUE\t/\tTRUE\t${futureExp}\tEVIL_COOKIE\tshould_be_ignored`,
  ].join('\n');

  const apiParsed = apiExports.parseYouTubeCookieInput(sampleNetscape, fixedNow);
  const edgeParsed = worker._internal.parseYouTubeCookieInput(sampleNetscape, fixedNow);

  assert.equal(apiParsed.cookieHeader, edgeParsed.cookieHeader);
  assert.equal(apiParsed.hasAuthCookies, true);
  assert.equal(edgeParsed.hasAuthCookies, true);
  assert.equal(apiParsed.hasExpiredAuth, true);
  assert.equal(edgeParsed.hasExpiredAuth, true);
  assert.equal(apiParsed.cookieHeader.includes('EVIL_COOKIE'), false);
  assert.equal(apiParsed.cookieHeader.includes('LOGIN_INFO'), false);
  assert.ok(apiParsed.cookieHeader.includes('SOCS=CAI'));
  assert.ok(apiParsed.cookieHeader.includes('SID=test_sid_val'));
  assert.equal(/[\r\n\t]/.test(apiParsed.cookieHeader), false);

  const apiAuth = apiExports.buildSapisidHashAuthHeader(apiParsed.cookies, 'https://www.youtube.com', fixedNow);
  const edgeAuth = await worker._internal.buildEdgeSapisidHashAuthHeader(
    edgeParsed.cookies,
    'https://www.youtube.com',
    fixedNow,
  );
  assert.equal(apiAuth, edgeAuth);
  assert.ok(apiAuth.includes('SAPISIDHASH '));
  assert.ok(apiAuth.includes('SAPISID1PHASH '));
  assert.ok(apiAuth.includes('SAPISID3PHASH '));

  // Verify Worker /health exposes boolean flag ONLY — never raw cookie secret
  const healthRes = await worker.fetch(
    new Request('https://trick-a4if.workers.dev/health'),
    { YOUTUBE_COOKIES_TXT: sampleNetscape },
    {},
  );
  assert.equal(healthRes.status, 200);
  const healthText = await healthRes.text();
  const healthJson = JSON.parse(healthText);
  assert.equal(healthJson.youtubeCookieConfigured, true);
  assert.equal(healthJson.youtubeCookieAuthReady, true);
  assert.equal(healthText.includes('test_sapisid_val'), false);
  assert.equal(healthText.includes('test_sid_val'), false);

  // Verify strict client isolation on Cloudflare Worker InnerTube requests
  const origFetch = global.fetch;
  const captured = [];
  try {
    global.fetch = async (url, init) => {
      if (String(url).includes('/youtubei/v1/player')) {
        const body = JSON.parse(String(init?.body || '{}'));
        captured.push({
          clientName: body?.context?.client?.clientName,
          headers: init?.headers || {},
        });
      }
      return new Response(JSON.stringify({ playabilityStatus: { status: 'UNPLAYABLE' } }), {
        status: 200,
        headers: { 'content-type': 'application/json' },
      });
    };
    await worker.fetch(
      new Request('https://trick-a4if.workers.dev/api/yt?action=streams&v=dQw4w9WgXcQ&fresh=1'),
      { YOUTUBE_COOKIES_TXT: sampleNetscape },
      {},
    );
  } finally {
    global.fetch = origFetch;
  }

  const nativeHits = captured.filter((c) =>
    ['ANDROID_VR', 'ANDROID', 'IOS', 'ANDROID_TESTSUITE'].includes(c.clientName),
  );
  const webHits = captured.filter((c) =>
    ['WEB', 'WEB_EMBEDDED_PLAYER', 'TVHTML5_SIMPLY_EMBEDDED_PLAYER', 'TVHTML5'].includes(c.clientName),
  );
  assert.ok(nativeHits.length > 0 && webHits.length > 0);
  for (const h of nativeHits) {
    assert.equal(h.headers.Cookie, undefined, `${h.clientName} must NOT receive Cookie`);
    assert.equal(h.headers.Authorization, undefined, `${h.clientName} must NOT receive Authorization`);
  }
  for (const h of webHits) {
    assert.ok(String(h.headers.Cookie || '').includes('SID=test_sid_val'), `${h.clientName} must receive parsed Cookie`);
    assert.ok(String(h.headers.Authorization || '').includes('SAPISIDHASH '), `${h.clientName} must receive SAPISIDHASH`);
  }

  // Static secret guard: zero hardcoded real YouTube session cookies in backend files
  const workerSrc = fs.readFileSync(path.join(repoRoot, 'cloudflare-worker', 'worker.js'), 'utf8');
  const apiSrc = fs.readFileSync(path.join(repoRoot, 'api', 'yt.js'), 'utf8');
  assert.equal(/LOGIN_INFO=[A-Za-z0-9%_-]{20,}/.test(workerSrc), false);
  assert.equal(/LOGIN_INFO=[A-Za-z0-9%_-]{20,}/.test(apiSrc), false);
  assert.equal(/SAPISID=[A-Za-z0-9/_-]{16,}/.test(workerSrc), false);
  assert.equal(/SAPISID=[A-Za-z0-9/_-]{16,}/.test(apiSrc), false);
});

test('Advanced playback stack: Web hls.js + strict MP4 lock, backend adaptive/cipher/cookie-expiry, Android Media3 ExoPlayer, cookie health UI, and silent pre-probe', () => {
  const playerHostSrc = fs.readFileSync(
    path.join(repoRoot, 'web', 'src', 'components', 'PlayerHost.tsx'),
    'utf8',
  );
  assert.ok(playerHostSrc.includes("import Hls from 'hls.js'"));
  assert.ok(playerHostSrc.includes('isDirectHls'));
  assert.ok(playerHostSrc.includes('src={isDirectHls ? undefined : directSrc}'));
  assert.ok(playerHostSrc.includes('mediaErrCode'));
  assert.ok(playerHostSrc.includes('mediaErrCode === 4'));
  assert.ok(playerHostSrc.includes('mediaErrCode === 2'));
  assert.ok(playerHostSrc.includes('mediaErrCode === 3'));
  assert.ok(playerHostSrc.includes("if (!isMp3Mode && audioSet.has(u) && !String(mime || '').startsWith('video/')) return;"));
  assert.ok(playerHostSrc.includes("if (cleanMime.startsWith('audio/') && !isMp3Mode) return;"));

  for (const relPath of ['api/yt.js', path.join('cloudflare-worker', 'worker.js')]) {
    const src = fs.readFileSync(path.join(repoRoot, relPath), 'utf8');
    assert.ok(src.includes('adaptiveVideoCandidates'), `${relPath} must emit adaptiveVideoCandidates`);
    assert.ok(src.includes('requiresCipherCount'), `${relPath} must track requiresCipherCount`);
    assert.ok(src.includes('dashManifestUrl'), `${relPath} must capture dashManifestUrl`);
    assert.ok(src.includes('youtubeCookieExpired'), `${relPath} must expose boolean youtubeCookieExpired`);
    assert.ok(src.includes('isLive'), `${relPath} must expose isLive`);
  }

  const media3Src = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'Media3StreamPlayer.kt'),
    'utf8',
  );
  assert.ok(media3Src.includes('HlsMediaSource'));
  assert.ok(media3Src.includes('DashMediaSource'));
  assert.ok(media3Src.includes('MergingMediaSource'));
  assert.ok(media3Src.includes('DefaultTrackSelector'));
  assert.ok(media3Src.includes('isMedia3PreferredStream'));

  const playerStageSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'PlayerStage.kt'),
    'utf8',
  );
  assert.ok(playerStageSrc.includes('isMedia3PreferredStream(activeDirectUrl, currentMedia.mimeType)'));
  assert.ok(playerStageSrc.includes('NativeDspMediaPlayer'));

  const adminWebSrc = fs.readFileSync(
    path.join(repoRoot, 'web', 'src', 'components', 'AdminOpsPanel.tsx'),
    'utf8',
  );
  assert.ok(adminWebSrc.includes('admin-cookie-health-pill'));
  assert.ok(adminWebSrc.includes('youtubeCookieExpired'));

  const adminAndroidSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'AdminStudioOpsPanels.kt'),
    'utf8',
  );
  assert.ok(adminAndroidSrc.includes('admin_cookie_health_card'));
  assert.ok(adminAndroidSrc.includes('fetchYouTubeCookieHealthStatus'));

  const mediaApiSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'data', 'MediaApiClient.kt'),
    'utf8',
  );
  assert.ok(mediaApiSrc.includes('fun silentPreProbePlayable'));
  assert.ok(mediaApiSrc.includes('fun fetchYouTubeCookieHealthStatus'));
  assert.ok(mediaApiSrc.includes('adaptiveVideoCandidates'));
  assert.ok(mediaApiSrc.includes('requiresCipherCount'));
  assert.ok(mediaApiSrc.includes('dashManifestUrl'));
});

test('Zero AI Studio UI labels, Firebase Admin email connect UI, hardened MT Manager anti-reverse shield, and backend AI integrity_verify endpoint', async () => {
  const aiFiles = [
    path.join('app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'PersonalAiBotPane.kt'),
    path.join('app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'FullScreenAiBotModal.kt'),
    path.join('app', 'src', 'main', 'java', 'com', 'example', 'data', 'AiAssistantClient.kt'),
    path.join('web', 'src', 'components', 'FullScreenAiBotModal.tsx'),
  ];
  for (const relPath of aiFiles) {
    const src = fs.readFileSync(path.join(repoRoot, relPath), 'utf8');
    assert.equal(/AI Studio|aistudio\.google\.com/i.test(src), false, `${relPath} must not contain AI Studio branding`);
  }

  const adminAndroid = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'AdminAccessSecuritySection.kt'),
    'utf8',
  );
  const adminWeb = fs.readFileSync(
    path.join(repoRoot, 'web', 'src', 'components', 'AdminAccessPanel.tsx'),
    'utf8',
  );
  assert.ok(adminAndroid.includes('admin_firebase_email_status_badge'));
  assert.ok(adminAndroid.includes('Server-locked single owner'));
  assert.equal(adminAndroid.includes('MASTER_ADMIN_EMAIL'), false);
  assert.ok(adminWeb.includes('admin-firebase-email-status-badge'));
  assert.ok(adminWeb.includes('Server-locked single owner'));
  assert.equal(adminWeb.includes('MASTER_ADMIN_EMAIL'), false);

  const guardSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'security', 'AntiTamperGuard.kt'),
    'utf8',
  );
  assert.ok(guardSrc.includes('isFridaPortOpen'));
  assert.ok(guardSrc.includes('hasSignatureKillerApkArtifact'));
  assert.ok(guardSrc.includes('hasHookApplicationClass'));
  assert.ok(guardSrc.includes('wipeSensitiveRuntimeState'));
  assert.ok(guardSrc.includes('verifyIntegrityWithBackendAsync'));
  assert.ok(guardSrc.includes('player.normal.np'));
  assert.ok(guardSrc.includes('com.reqable.android'));

  const mainActivitySrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'MainActivity.kt'),
    'utf8',
  );
  assert.ok(mainActivitySrc.includes('override fun onResume()'));
  assert.ok(mainActivitySrc.includes('verifyIntegrityWithBackendAsync'));

  const manifestSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'AndroidManifest.xml'),
    'utf8',
  );
  assert.ok(manifestSrc.includes('player.normal.np'));
  assert.ok(manifestSrc.includes('com.reqable.android'));
  assert.ok(manifestSrc.includes('bin.mt.termex'));

  // Test backend api/yt.js integrity_verify endpoint behavior
  const cleanRes = createMockRes();
  await ytHandler(
    {
      method: 'POST',
      url: '/api/yt?action=integrity_verify',
      query: { action: 'integrity_verify' },
      headers: { 'content-type': 'application/json' },
      body: {
        platform: 'android',
        pkg: 'com.aistudio.tricka4iftube.xqkvnz',
        moddingDetected: false,
        hookDetected: false,
        debuggerAttached: false,
        procMapAnomaly: false,
        debugBuild: false,
      },
    },
    cleanRes,
  );
  assert.equal(cleanRes.statusCode, 200);
  const cleanJson = JSON.parse(cleanRes.bodyText);
  assert.equal(cleanJson.ok, true);
  assert.equal(cleanJson.action, 'ALLOW');

  const tamperRes = createMockRes();
  await ytHandler(
    {
      method: 'POST',
      url: '/api/yt?action=integrity_verify',
      query: { action: 'integrity_verify' },
      headers: { 'content-type': 'application/json' },
      body: {
        platform: 'android',
        pkg: 'com.aistudio.tricka4iftube.xqkvnz',
        moddingDetected: true,
        hookDetected: true,
        reason: 'MODDING_TOOL_ENVIRONMENT',
        debugBuild: false,
      },
    },
    tamperRes,
  );
  assert.equal(tamperRes.statusCode, 200);
  const tamperJson = JSON.parse(tamperRes.bodyText);
  assert.equal(tamperJson.ok, true);
  assert.equal(tamperJson.action, 'CRASH_LOCK');
  assert.ok(tamperJson.riskScore >= 70);

  // Test Cloudflare Worker edge integrity_verify endpoint behavior
  const workerMod = await import('../../cloudflare-worker/worker.js');
  const worker = workerMod.default;
  const edgeRes = await worker.fetch(
    new Request('https://trick-a4if.workers.dev/api/yt?action=integrity_verify', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        platform: 'android',
        pkg: 'com.evil.cloned.app',
        debugBuild: false,
      }),
    }),
    {},
    {},
  );
  assert.equal(edgeRes.status, 200);
  const edgeJson = await edgeRes.json();
  assert.equal(edgeJson.action, 'CRASH_LOCK');
  assert.ok(edgeJson.findings.includes('PKG_MISMATCH'));
});

test('Real UTKFace TFLite gender model (model_gender_q.tflite) is bundled for Android & Web and wired into FaceGenderBlurEngine', () => {
  const androidModelPath = path.join(repoRoot, 'app', 'src', 'main', 'assets', 'model_gender_q.tflite');
  const webModelPath = path.join(repoRoot, 'web', 'public', 'models', 'model_gender_q.tflite');
  assert.ok(fs.existsSync(androidModelPath), 'Android model_gender_q.tflite asset must exist');
  assert.ok(fs.existsSync(webModelPath), 'Web model_gender_q.tflite asset must exist');

  const androidBuf = fs.readFileSync(androidModelPath);
  const webBuf = fs.readFileSync(webModelPath);
  assert.equal(androidBuf.length, 1356880);
  assert.equal(webBuf.length, 1356880);
  assert.equal(androidBuf.subarray(4, 8).toString('ascii'), 'TFL3');
  assert.equal(webBuf.subarray(4, 8).toString('ascii'), 'TFL3');

  const engineSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'util', 'FaceGenderBlurEngine.kt'),
    'utf8',
  );
  assert.ok(engineSrc.includes('import org.tensorflow.lite.Interpreter'));
  assert.ok(engineSrc.includes('model_gender_q.tflite'));
  assert.ok(engineSrc.includes('predictWomanLogitWithTflite'));
  assert.ok(engineSrc.includes('resolveNeuralHysteresisGender'));
  assert.ok(engineSrc.includes('GENDER_MODEL_INPUT_SIZE: Int = 128'));

  const webEngineSrc = fs.readFileSync(
    path.join(repoRoot, 'web', 'src', 'utils', 'faceBlurEngine.ts'),
    'utf8',
  );
  assert.ok(webEngineSrc.includes('const SCAN_W = 384;'));
  assert.ok(webEngineSrc.includes('const SCAN_H = 216;'));
});

test('Audit fixes: cleaned uploads/cookies, zero AI Studio in web/package.json, Web TFLite gender inference wired, Media3 TextureView blur, and zero-eval cipher solver', async () => {
  // 1) Uploaded large archives & leftover cookie file removed
  const uploadDir = path.join(repoRoot, 'public', 'assets', 'aistudio');
  if (fs.existsSync(uploadDir)) {
    const leftovers = fs.readdirSync(uploadDir);
    assert.deepEqual(leftovers, [], `Unexpected leftover files in public/assets/aistudio: ${leftovers.join(', ')}`);
  }

  // 2) web/package.json cleaned
  const webPkg = JSON.parse(fs.readFileSync(path.join(repoRoot, 'web', 'package.json'), 'utf8'));
  assert.equal(/AI Studio/i.test(webPkg.description || ''), false);
  assert.equal(/aistudio/i.test(webPkg.build?.appId || ''), false);

  // 3) Web/EXE FaceBlurTracker loads & runs real model_gender_q.tflite via pure-TS FlatBuffer runner
  const runnerPath = path.join(repoRoot, 'web', 'src', 'utils', 'tfliteGenderRunner.ts');
  assert.ok(fs.existsSync(runnerPath));
  const webEngineSrc = fs.readFileSync(
    path.join(repoRoot, 'web', 'src', 'utils', 'faceBlurEngine.ts'),
    'utf8',
  );
  assert.ok(webEngineSrc.includes("loadBundledGenderModel('/models/model_gender_q.tflite')"));
  assert.ok(webEngineSrc.includes('buildGenderInputFromCanvas'));
  assert.ok(webEngineSrc.includes('BlazeFace + UTKFace Gender TFLite'));

  // 4) Android Media3StreamPlayer supports TextureView + FaceGenderBlurEngine when face blur is ON
  const media3Src = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'Media3StreamPlayer.kt'),
    'utf8',
  );
  assert.ok(media3Src.includes('enableFaceBlurScan'));
  assert.ok(media3Src.includes('FaceGenderBlurEngine'));
  assert.ok(media3Src.includes('setVideoTextureView'));
  const stageSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'PlayerStage.kt'),
    'utf8',
  );
  assert.ok(stageSrc.includes('enableFaceBlurScan = latestSafetyState.faceBlurMode.needsFaceDetection'));
  assert.equal(stageSrc.includes('!latestSafetyState.faceBlurMode.needsFaceDetection &&'), false);

  // 5) Zero-eval YouTube signatureCipher deciphering on api/yt.js + cloudflare-worker/worker.js + Android
  const samplePlayerJs = `
    var Xy={
      aa:function(a){a.reverse()},
      bb:function(a,b){a.splice(0,b)},
      cc:function(a,b){var c=a[0];a[0]=a[b%a.length];a[b%a.length]=c}
    };
    var Zz=function(a){a=a.split("");Xy.cc(a,3);Xy.aa(a);Xy.bb(a,1);return a.join("")};
  `;
  const expectedOps = [
    { type: 'swap', index: 3 },
    { type: 'reverse' },
    { type: 'splice', index: 1 },
  ];
  const nodeOps = ytHandler.extractYouTubeSigOpsFromJs(samplePlayerJs);
  assert.deepEqual(nodeOps, expectedOps);
  // Trace "ABCDEF": swap(0,3)->"DBCAEF", reverse->"FEACBD", splice(0,1)->"EACBD"
  assert.equal(ytHandler.applyYouTubeSigOps('ABCDEF', nodeOps), 'EACBD');
  const rawCipher = 'url=https%3A%2F%2Frr1---sn.googlevideo.com%2Fvideoplayback%3Fitag%3D18&sp=sig&s=ABCDEF';
  const solvedNode = ytHandler.decipherYouTubeCipherUrl(rawCipher, nodeOps);
  assert.equal(solvedNode, 'https://rr1---sn.googlevideo.com/videoplayback?itag=18&sig=EACBD');

  const workerMod = await import('../../cloudflare-worker/worker.js');
  const edgeOps = workerMod.extractEdgeSigOpsFromJs(samplePlayerJs);
  assert.deepEqual(edgeOps, expectedOps);
  assert.equal(workerMod.decipherEdgeCipherUrl(rawCipher, edgeOps), solvedNode);

  const ktSolverSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'data', 'YouTubeCipherSolver.kt'),
    'utf8',
  );
  assert.ok(ktSolverSrc.includes('extractSigOpsFromPlayerJs'));
  assert.ok(ktSolverSrc.includes('decipherFormatUrl'));
  const apiSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'data', 'MediaApiClient.kt'),
    'utf8',
  );
  assert.ok(apiSrc.includes('YouTubeCipherSolver.fetchActiveSigOps'));
  assert.ok(apiSrc.includes('cipherSolvedCount'));
});

test('Advanced Features suite wired across Android APK, Web, Backend, Cloudflare Edge, and Electron EXE with SponsorBlock removed and TRICK A4IF Team credit', () => {
  const requiredFiles = [
    path.join('app', 'src', 'main', 'java', 'com', 'example', 'util', 'VideoChaptersParser.kt'),
    path.join('app', 'src', 'main', 'java', 'com', 'example', 'util', 'NetworkDataSaver.kt'),
    path.join('app', 'src', 'main', 'java', 'com', 'example', 'util', 'DownloadHealthRepair.kt'),
    path.join('app', 'src', 'main', 'java', 'com', 'example', 'security', 'PinBiometricLockHelper.kt'),
    path.join('app', 'src', 'main', 'java', 'com', 'example', 'firebase', 'CloudUserSyncRepository.kt'),
    path.join('app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'AdvancedFeaturesStrip.kt'),
    path.join('web', 'src', 'utils', 'advancedPlayerFeatures.ts'),
    path.join('web', 'src', 'utils', 'cloudUserSync.ts'),
    path.join('web', 'src', 'utils', 'islamicAudioFilter.ts'),
    path.join('web', 'src', 'components', 'AdvancedFeaturesBar.tsx'),
  ];
  for (const rel of requiredFiles) {
    assert.ok(fs.existsSync(path.join(repoRoot, rel)), `Missing required file: ${rel}`);
  }
  assert.equal(
    fs.existsSync(path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'data', 'SponsorBlockClient.kt')),
    false,
    'SponsorBlockClient.kt should be removed',
  );

  const stripSrc = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'AdvancedFeaturesStrip.kt'),
    'utf8',
  );
  assert.ok(stripSrc.includes('TRICK A4IF Team'));
  assert.equal(/AI Studio/i.test(stripSrc), false);

  const barSrc = fs.readFileSync(
    path.join(repoRoot, 'web', 'src', 'components', 'AdvancedFeaturesBar.tsx'),
    'utf8',
  );
  assert.ok(barSrc.includes('TRICK A4IF Team'));
  assert.equal(/AI Studio/i.test(barSrc), false);

  const mainJs = fs.readFileSync(path.join(repoRoot, 'web', 'electron', 'main.js'), 'utf8');
  assert.ok(mainJs.includes('setupSystemTrayAndShortcuts'));
  assert.ok(mainJs.includes('globalShortcut'));
  assert.ok(mainJs.includes('MediaPlayPause'));

  const preloadJs = fs.readFileSync(path.join(repoRoot, 'web', 'electron', 'preload.js'), 'utf8');
  assert.ok(preloadJs.includes('onMediaShortcut'));

  const apiJs = fs.readFileSync(path.join(repoRoot, 'api', 'yt.js'), 'utf8');
  assert.equal(apiJs.includes("action === 'sponsorblock'"), false);

  const workerJs = fs.readFileSync(path.join(repoRoot, 'cloudflare-worker', 'worker.js'), 'utf8');
  assert.equal(workerJs.includes("edgeAction === 'sponsorblock'"), false);
  assert.equal(workerJs.includes('https://sponsor.ajay.app/api/skipSegments'), false);

  const media3Src = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'Media3StreamPlayer.kt'),
    'utf8',
  );
  assert.ok(media3Src.includes('vocalFilterEnabled'));
  assert.ok(media3Src.includes('Equalizer(0, exoPlayer.audioSessionId)'));
});

test('Content Shield (Fake/Trailers/Roasting/AI Explain) and Smart Resolution auto-upgrade recovery stay in parity across Android, Web/EXE, and API', async () => {
  const {
    evaluateShieldItem,
    filterItemsWithContentShield,
    isTrailerText,
    isRoastText,
    isExplainText,
    isFakeDummyText,
  } = await import('../src/utils/contentShield.ts');

  assert.equal(isTrailerText('Pushpa 2 Official Trailer'), true);
  assert.equal(isTrailerText('নতুন মুভি ট্রেলার ২০২৫'), true);
  assert.equal(isRoastText('Cringe TikTok Roasting Video'), true);
  assert.equal(isExplainText('Movie Explained in Bangla'), true);
  assert.equal(isExplainText('মুভি এক্সপ্লেইন ভংচং'), true);
  assert.equal(isFakeDummyText('Fake Full Movie 2025'), true);

  const defaultSafety = {
    blockFakeVideos: true,
    blockTrailers: true,
    blockRoasting: false,
    blockExplainClickbait: false,
  };
  const items = [
    { id: 'real1', title: 'Official Full Natok 2025', channel: 'Chorki Official', durationSec: 2400, isVerifiedChannel: true },
    { id: 'fake1', title: 'New Release Full Movie 2025', channel: 'Random Clip', durationSec: 300, isVerifiedChannel: false },
    { id: 'tr1', title: 'Big Movie Official Teaser', channel: 'Studio', durationSec: 120, isVerifiedChannel: true },
    { id: 'ro1', title: 'Savage Roast Video', channel: 'RoasterX', durationSec: 600, isVerifiedChannel: false },
    { id: 'ex1', title: 'Ending Explained in Bangla', channel: 'RecapHub', durationSec: 700, isVerifiedChannel: false },
  ];

  const defaultRes = filterItemsWithContentShield(items, defaultSafety, 'explore');
  assert.equal(defaultRes.stats.fakeBlocked, 1);
  assert.equal(defaultRes.stats.trailerBlocked, 1);
  assert.equal(defaultRes.stats.roastBlocked, 0);
  assert.equal(defaultRes.stats.explainBlocked, 0);
  assert.ok(defaultRes.allowed.some((it) => it.id === 'real1'));

  const strictRes = filterItemsWithContentShield(
    items,
    { ...defaultSafety, blockRoasting: true, blockExplainClickbait: true },
    'explore',
  );
  assert.equal(strictRes.stats.totalBlocked, 4);
  assert.equal(strictRes.allowed.length, 1);
  assert.equal(strictRes.allowed[0].id, 'real1');
  assert.equal(evaluateShieldItem(items[2], defaultSafety, null, 'trailers'), 'SAFE');

  const androidShield = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'util', 'ContentShieldFilter.kt'),
    'utf8',
  );
  const androidShieldAi = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'firebase', 'ContentShieldAiService.kt'),
    'utf8',
  );
  const androidMedia3 = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'Media3StreamPlayer.kt'),
    'utf8',
  );
  const androidStage = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'PlayerStage.kt'),
    'utf8',
  );
  const webPlayerHost = fs.readFileSync(
    path.join(repoRoot, 'web', 'src', 'components', 'PlayerHost.tsx'),
    'utf8',
  );
  const apiJs = fs.readFileSync(path.join(repoRoot, 'api', 'yt.js'), 'utf8');

  assert.ok(androidShield.includes('object ContentShieldFilter'));
  assert.ok(androidShieldAi.includes('gemini-4-hydrogen'));
  assert.ok(androidShieldAi.includes('gemini-3.5-flash-lite'));
  assert.ok(androidMedia3.includes('VideoQualityMode.AUTO_SMART'));
  assert.ok(androidMedia3.includes('Upgraded to 1080p'));
  assert.ok(androidStage.includes('shield_block_overlay'));
  assert.ok(androidStage.includes('player_quality_badge'));
  assert.ok(webPlayerHost.includes('shield-block-overlay'));
  assert.ok(webPlayerHost.includes('player-quality-badge'));
  assert.ok(webPlayerHost.includes('Upgraded to 1080p'));
  assert.ok(apiJs.includes('blockTrailers'));
  assert.ok(apiJs.includes('blockRoasting'));
  assert.ok(apiJs.includes('blockFake'));
});

test('Negative security assertions block SSRF alternate IPs, prototype pollution, invalid CORS, unauthorized admin access, and unsafe URLs', async () => {
  const workerMod = await import('../../cloudflare-worker/worker.js');
  const worker = workerMod.default;
  const workerInternal = worker._internal;

  const ssrfHosts = [
    '127.0.0.1',
    '2130706433',
    '0177.0.0.1',
    '0x7f000001',
    '127.1',
    '::1',
    '[::ffff:127.0.0.1]',
    '::ffff:7f00:1',
    '169.254.169.254',
    '10.0.0.1',
    '172.16.0.1',
    '192.168.1.1',
    '100.64.0.1',
    'metadata.google.internal',
    'localhost',
  ];
  for (const host of ssrfHosts) {
    assert.equal(ytHandler.isPrivateOrBlockedHost(host), true, `api/yt.js must block ${host}`);
    assert.equal(downloadHandler._internal.isPrivateOrBlockedHost(host), true, `api/download.js must block ${host}`);
    assert.equal(workerInternal.isPrivateOrMetadataHost(host), true, `worker must block ${host}`);
  }

  const ssrfUrls = [
    'http://rr1---sn-abc.googlevideo.com/videoplayback',
    'https://user:pass@rr1---sn-abc.googlevideo.com/videoplayback',
    'https://127.0.0.1/videoplayback',
    'https://2130706433/videoplayback',
    'https://0177.0.0.1/videoplayback',
    'https://0x7f000001/videoplayback',
    'https://[::ffff:127.0.0.1]/videoplayback',
    'https://169.254.169.254/latest/meta-data/',
    'https://evil.example/videoplayback',
  ];
  for (const badUrl of ssrfUrls) {
    assert.equal(ytHandler.isAllowedMediaProxyUrl(badUrl), false, `api/yt.js proxy must block ${badUrl}`);
    assert.equal(workerInternal.isAllowedUpstreamMediaUrl(badUrl), false, `worker proxy must block ${badUrl}`);
  }
  assert.equal(ytHandler.isAllowedMediaProxyUrl('https://rr1---sn-abc.googlevideo.com/videoplayback'), true);
  assert.equal(workerInternal.isAllowedUpstreamMediaUrl('https://rr1---sn-abc.googlevideo.com/videoplayback'), true);

  const polluted = JSON.parse('{"__proto__":{"polluted":true},"constructor":{"bad":1},"prototype":{"x":1},"$gt":1,"a.b":"drop","safe":"ok"}');
  const cleanApi = ytHandler.stripDangerousObjectKeys(polluted);
  const cleanWorker = workerInternal.sanitizeJsonObject(polluted);
  assert.equal(cleanApi.safe, 'ok');
  assert.equal(cleanWorker.safe, 'ok');
  assert.equal('polluted' in {}, false);
  assert.equal(Object.prototype.hasOwnProperty.call(cleanApi, '__proto__'), false);
  assert.equal(Object.prototype.hasOwnProperty.call(cleanApi, 'constructor'), false);
  assert.equal(Object.prototype.hasOwnProperty.call(cleanApi, 'prototype'), false);
  assert.equal(Object.prototype.hasOwnProperty.call(cleanApi, '$gt'), false);
  assert.equal(Object.prototype.hasOwnProperty.call(cleanApi, 'a.b'), false);
  assert.equal(Object.prototype.hasOwnProperty.call(cleanWorker, '__proto__'), false);
  assert.equal(Object.prototype.hasOwnProperty.call(cleanWorker, '$gt'), false);
  assert.equal(Object.prototype.hasOwnProperty.call(cleanWorker, 'a.b'), false);

  const invalidOrigins = ['https://evil.example', 'http://evil.workers.dev', 'http://attacker.pages.dev', 'null'];
  for (const origin of invalidOrigins) {
    assert.equal(ytHandler.resolveAllowedCorsOrigin(origin, 'app.example.com'), '', `api/yt.js must reject CORS origin ${origin}`);
    assert.equal(workerInternal.resolveAllowedCorsOrigin(origin, '', 'edge.example.com'), '', `worker must reject CORS origin ${origin}`);
  }

  const unauthAdminRes = await worker.fetch(
    new Request('https://edge.example.workers.dev/api/admin/codes', { method: 'GET' }),
    {},
  );
  assert.equal(unauthAdminRes.status, 401);

  const algNoneHeader = Buffer.from(JSON.stringify({ alg: 'none', typ: 'JWT', kid: 'k1' })).toString('base64url');
  const algNonePayload = Buffer.from(JSON.stringify({ sub: 'attacker', email: 'admin@example.com', email_verified: true, exp: Math.floor(Date.now() / 1000) + 3600, iat: Math.floor(Date.now() / 1000) })).toString('base64url');
  const algNoneToken = `${algNoneHeader}.${algNonePayload}.sig`;
  const algNoneRes = await worker.fetch(
    new Request('https://edge.example.workers.dev/api/admin/codes', {
      method: 'GET',
      headers: { Authorization: `Bearer ${algNoneToken}` },
    }),
    { ADMIN_UIDS: 'attacker' },
  );
  assert.equal(algNoneRes.status, 401);

  const badCorsRes = await worker.fetch(
    new Request('https://edge.example.workers.dev/health', {
      method: 'GET',
      headers: { Origin: 'https://evil.example' },
    }),
    {},
  );
  assert.equal(badCorsRes.status, 403);

  const indexHtml = fs.readFileSync(path.join(repoRoot, 'web', 'index.html'), 'utf8');
  assert.equal(/script-src[^;]*'unsafe-inline'/.test(indexHtml), false, 'CSP script-src must not allow unsafe-inline');
  assert.equal(/script-src[^;]*'unsafe-eval'/.test(indexHtml), false, 'CSP script-src must not allow unsafe-eval');
  assert.equal(/script-src[^;]*'wasm-unsafe-eval'/.test(indexHtml), true, 'CSP script-src must allow wasm-unsafe-eval for MediaPipe WASM');
  assert.ok(indexHtml.includes("worker-src 'self' blob:;"));
  assert.ok(indexHtml.includes('frame-src https://www.youtube.com https://www.youtube-nocookie.com;'));

  const electronMain = fs.readFileSync(path.join(repoRoot, 'web', 'electron', 'main.js'), 'utf8');
  assert.ok(electronMain.includes('contextIsolation: true'));
  assert.ok(electronMain.includes('nodeIntegration: false'));
  assert.ok(electronMain.includes('sandbox: true'));
  assert.ok(electronMain.includes('webSecurity: true'));
  assert.ok(electronMain.includes('isTrustedIpcEvent'));

  const playerStageKt = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'components', 'PlayerStage.kt'),
    'utf8',
  );
  assert.ok(playerStageKt.includes('if (scheme != "https")'));
  assert.ok(playerStageKt.includes('settings.allowFileAccess = false'));
  assert.ok(playerStageKt.includes('settings.allowContentAccess = false'));
  assert.ok(playerStageKt.includes('settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW'));

  const urlSecurityKt = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'util', 'UrlSecurity.kt'),
    'utf8',
  );
  assert.ok(urlSecurityKt.includes('metadata.google.internal'));
  assert.ok(urlSecurityKt.includes('parseAlternateIpv4'));
  assert.ok(urlSecurityKt.includes('rawUserInfo'));

  const workerClientKt = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'security', 'WorkerSecurityClient.kt'),
    'utf8',
  );
  assert.ok(workerClientKt.includes('UrlSecurity.validateStrictHttpsUrl'));
  assert.ok(workerClientKt.includes('instanceFollowRedirects = false'));

  const manifestXml = fs.readFileSync(
    path.join(repoRoot, 'app', 'src', 'main', 'AndroidManifest.xml'),
    'utf8',
  );
  assert.ok(manifestXml.includes('android:usesCleartextTraffic="false"'));
  assert.ok(manifestXml.includes('android:allowBackup="false"'));

  const workerConfigJs = fs.readFileSync(path.join(repoRoot, 'cloudflare-worker', 'src', 'config.js'), 'utf8');
  assert.ok(workerConfigJs.includes("frame-ancestors 'none'"));
  assert.ok(workerConfigJs.includes('Cross-Origin-Opener-Policy'));
  assert.ok(workerConfigJs.includes('Cross-Origin-Resource-Policy'));

  const appTsx = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'App.tsx'), 'utf8');
  const modalTsx = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'FullScreenAiBotModal.tsx'), 'utf8');
  const adminAiTsx = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'AdminAiSupportPanel.tsx'), 'utf8');
  assert.equal(/\bSparkles\b/.test(appTsx), false);
  assert.equal(/\bBot\b/.test(modalTsx), false);
  assert.equal(/\bWand2\b/.test(adminAiTsx), false);
  assert.ok(indexHtml.includes('TRICK A4IF'));
  assert.equal(/gemini/i.test(indexHtml), false);

  const mainActivityKt = fs.readFileSync(path.join(repoRoot, 'app', 'src', 'main', 'java', 'com', 'example', 'MainActivity.kt'), 'utf8');
  assert.equal(mainActivityKt.includes('Icons.Filled.SmartToy'), false);

  // V2 assertions: server-side ownership 403, spam/bepaly blocker, login rate limit 429 + Retry-After, fmtFilter, channel name, Logout, RLS
  assert.equal(ytHandler.isSpamOrGibberishTitle('bepaly live sports promo'), true);
  assert.equal(ytHandler.isSpamOrGibberishTitle('Official Bangla Natok 2026'), false);
  assert.equal(ytHandler.assertResourceOwnership({ ok: true, uid: 'user_a', isAdmin: false }, 'user_b').status, 403);
  assert.equal(ytHandler.assertResourceOwnership({ ok: true, uid: 'user_a', isAdmin: false }, 'user_a').ok, true);
  assert.equal(workerMod.assertResourceOwnership({ ok: true, uid: 'user_a', isAdmin: false }, 'user_b').status, 403);
  assert.equal(workerMod.isSpamOrGibberishTitle('bepaly casino live'), true);

  let got429 = false;
  let gotRetryAfter = '';
  for (let i = 0; i < 6; i += 1) {
    const r = await worker.fetch(
      new Request('https://edge.example.workers.dev/api/auth/activate', {
        method: 'POST',
        headers: { 'CF-Connecting-IP': '198.51.100.77', 'Content-Type': 'application/json' },
        body: JSON.stringify({ code: 'INVALID', deviceId: 'dev_test_001' }),
      }),
      {},
    );
    if (r.status === 429) {
      got429 = true;
      gotRetryAfter = String(r.headers.get('Retry-After') || '');
      break;
    }
  }
  assert.equal(got429, true, 'Auth endpoint must return 429 after 5 attempts');
  assert.ok(Number(gotRetryAfter) >= 1, '429 response must include Retry-After header');

  const dlQueueTsx = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'DownloadQueuePanel.tsx'), 'utf8');
  assert.ok(dlQueueTsx.includes('const [fmtFilter, setFmtFilter]'));

  const playerHostTsx = fs.readFileSync(path.join(repoRoot, 'web', 'src', 'components', 'PlayerHost.tsx'), 'utf8');
  assert.ok(playerHostTsx.includes('data-testid="player-channel-name"'));

  assert.ok(appTsx.includes('data-testid="admin-topbar-logout-btn"'));
  assert.ok(appTsx.includes('data-testid="admin-sidebar-logout-btn"'));

  const rulesTxt = fs.readFileSync(path.join(repoRoot, 'firestore.rules'), 'utf8');
  assert.ok(rulesTxt.includes('match /watchEvents/{eventId}'));
  assert.ok(rulesTxt.includes('match /playbackResume/{videoId}'));
});

test('V3: fresh=1 & exclude= returns strictly non-overlapping new video IDs and filters live/spam Shorts', async () => {
  const { createRequire } = await import('node:module');
  const require = createRequire(import.meta.url);
  const ytApi = require('../../api/yt.js');
  const workerMod = await import('../../cloudflare-worker/worker.js');

  const batch1 = [
    { id: 'vid00000001', title: 'Bangla Natok 2026 Full HD', isShort: false, durationSec: 1800, durationText: '30:00' },
    { id: 'vid00000002', title: 'Bepaly official casino bonus', isShort: false, durationSec: 300, durationText: '5:00' },
    { id: 'vid00000003', title: 'Dhaka Street Food #shorts', isShort: true, durationSec: 35, durationText: 'SHORTS' },
    { id: 'vid00000004', title: '24/7 Live News Stream', isShort: true, durationSec: 0, durationText: 'LIVE' },
    { id: 'vid00000005', title: 'New Bangla Movie 2026', isShort: false, durationSec: 5400, durationText: '1:30:00' },
  ];
  const excludeSet = ytApi.parseExcludeVideoIdSet('vid00000001');
  const filtered = ytApi.filterFeedItemsWithExclude(batch1, excludeSet, { enforceGenuineShorts: true });

  assert.equal(filtered.some((x) => x.id === 'vid00000001'), false);
  assert.equal(filtered.some((x) => x.id === 'vid00000002'), false);
  assert.equal(filtered.find((x) => x.id === 'vid00000003')?.isShort, true);
  assert.equal(filtered.find((x) => x.id === 'vid00000004')?.isShort, false);
  assert.equal(filtered.some((x) => x.id === 'vid00000005'), true);

  const edgeFresh = workerMod.filterEdgeFeedItems(batch1, 'vid00000001,vid00000003', 4242);
  assert.equal(edgeFresh.some((x) => x.id === 'vid00000001' || x.id === 'vid00000003' || x.id === 'vid00000002'), false);
  assert.ok(edgeFresh.some((x) => x.id === 'vid00000005'));
});

test('V3: CSS dense grid, 16:9 uniform thumbs, Shorts flex rail, and Admin live RLS probe', () => {
  const css = fs.readFileSync(path.resolve(__dirname, '../src/styles.css'), 'utf8');
  assert.ok(css.includes('grid-template-columns: repeat(auto-fill, minmax(280px, 1fr))'));
  assert.ok(css.includes('grid-auto-flow: dense'));
  assert.ok(css.includes('aspect-ratio: 16 / 9'));
  assert.ok(css.includes('aspect-ratio: 9 / 16'));

  const rules = fs.readFileSync(path.resolve(__dirname, '../../firestore.rules'), 'utf8');
  assert.ok(rules.includes('function hasNoPrivilegeEscalationFields'));
  assert.ok(rules.includes('match /watchHistory/{videoId}'));
  assert.ok(rules.includes('match /playlists/{playlistId}'));
  assert.ok(rules.includes('match /offlineSync/{itemId}'));

  const dash = fs.readFileSync(path.resolve(__dirname, '../src/components/SecurityAdminDashboard.tsx'), 'utf8');
  assert.ok(dash.includes('data-testid="rls-live-status-card"'));
  assert.ok(dash.includes('runLiveRlsProbe'));
});

test('V4: Worker native InnerTube extractor parses videoRenderer & shortsLockupViewModel cleanly', async () => {
  const { extractEdgeInnerTubeItems, filterEdgeFeedItems } = await import('../../cloudflare-worker/worker.js');
  const mockPayload = {
    contents: [
      {
        videoRenderer: {
          videoId: 'dQw4w9WgXcQ',
          title: { runs: [{ text: 'Bangla New Natok 2026 Full HD' }] },
          ownerText: { runs: [{ text: 'Official Drama Channel' }] },
          lengthText: { simpleText: '42:15' },
          shortViewCountText: { simpleText: '1.2M views' },
        },
      },
      {
        shortsLockupViewModel: {
          onTap: { innertubeCommand: { reelWatchEndpoint: { videoId: 'abcDEF12345' } } },
          overlayMetadata: {
            primaryText: { content: 'Viral Cricket Short #shorts' },
            secondaryText: { content: '450K views' },
          },
        },
      },
    ],
  };
  const extracted = extractEdgeInnerTubeItems(mockPayload);
  assert.equal(extracted.length, 2);
  assert.equal(extracted[0].id, 'dQw4w9WgXcQ');
  assert.equal(extracted[0].channel, 'Official Drama Channel');
  assert.equal(extracted[0].durationSec, 2535);
  assert.equal(extracted[1].id, 'abcDEF12345');
  assert.equal(extracted[1].isShort, true);

  // Zero-result exclude relaxation guardrail: if exclude covers all valid items, relax instead of returning []
  const relaxed = filterEdgeFeedItems(extracted, 'dQw4w9WgXcQ,abcDEF12345', 42);
  assert.equal(relaxed.length, 2, 'filterEdgeFeedItems must relax exclude when all valid items would be wiped');
});

test('V4: api/yt.js filterFeedItemsWithExclude relaxes exclude instead of emptying feed', async () => {
  const { createRequire } = await import('node:module');
  const req = createRequire(import.meta.url);
  const { filterFeedItemsWithExclude } = req('../../api/yt.js');
  const sample = [
    { id: 'vid12345678', title: 'Clean Music Video Official', isShort: false, durationSec: 210 },
    { id: 'vid87654321', title: 'Clean Tech Review 2026', isShort: false, durationSec: 600 },
  ];
  const allExcluded = new Set(['vid12345678', 'vid87654321']);
  const res = filterFeedItemsWithExclude(sample, allExcluded);
  assert.equal(res.length, 2, 'filterFeedItemsWithExclude must relax exclude when all clean items are excluded');
});
