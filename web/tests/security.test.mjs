import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const ROOT = path.resolve(import.meta.dirname, '..', '..');

const ytApi = require(path.join(ROOT, 'api/yt.js'));
const workerMod = await import(path.join(ROOT, 'cloudflare-worker/worker.js'));
const workerConfig = await import(path.join(ROOT, 'cloudflare-worker/src/config.js'));
const { handleSecurityAndAdminRoute } = await import(
  path.join(ROOT, 'cloudflare-worker/src/securityRoutes.js')
);

const worker = workerMod.default;

function readRepoFile(relPath) {
  return fs.readFileSync(path.join(ROOT, relPath), 'utf8');
}

function createMockRes() {
  const headers = new Map();
  let body = '';
  const res = {
    statusCode: 200,
    writableEnded: false,
    destroyed: false,
    setHeader(k, v) {
      headers.set(String(k).toLowerCase(), String(v));
    },
    getHeader(k) {
      return headers.get(String(k).toLowerCase());
    },
    on() {},
    off() {},
    removeListener() {},
    end(chunk = '') {
      body += String(chunk);
      res.writableEnded = true;
    },
    get json() {
      return body ? JSON.parse(body) : null;
    },
    get text() {
      return body;
    },
  };
  return res;
}

test('1. Web CSP removes unsafe-inline/unsafe-eval from script-src and restricts frame-src to YouTube embeds', () => {
  const html = readRepoFile('web/index.html');
  const cspMatch = html.match(/http-equiv="Content-Security-Policy"\s+content="([^"]+)"/i);
  assert.ok(cspMatch, 'CSP meta tag must exist in web/index.html');
  const csp = cspMatch[1];

  const scriptSrc = csp.match(/script-src\s+([^;]+)/i)?.[1] || '';
  assert.ok(scriptSrc.length > 0, 'script-src directive must be present');
  assert.doesNotMatch(scriptSrc, /'unsafe-inline'/i, 'script-src must NOT contain unsafe-inline');
  assert.doesNotMatch(scriptSrc, /'unsafe-eval'/i, 'script-src must NOT contain unsafe-eval');

  const frameSrc = csp.match(/frame-src\s+([^;]+)/i)?.[1]?.trim() || '';
  assert.equal(
    frameSrc,
    'https://www.youtube.com https://www.youtube-nocookie.com',
    'frame-src must explicitly allow only YouTube embed domains',
  );
  assert.match(csp, /object-src\s+'none'/i);
  assert.match(csp, /base-uri\s+'self'/i);
  assert.match(csp, /form-action\s+'self'/i);

  // Zero inline bootstrap <script> blocks in web/index.html
  const inlineScripts = [...html.matchAll(/<script\b([^>]*)>([\s\S]*?)<\/script>/gi)].filter(
    (m) => !/\bsrc=/i.test(m[1]) && m[2].trim().length > 0,
  );
  assert.equal(inlineScripts.length, 0, 'web/index.html must not contain inline script bodies');
});

test('2a. SSRF host validators block loopback, RFC1918, metadata, decimal, octal, hex, short IPv4, and IPv6-mapped IPv4', () => {
  const blockedHosts = [
    '',
    'localhost',
    'LOCALHOST.',
    'sub.localhost',
    '0.0.0.0',
    '0.1.2.3',
    '127.0.0.1',
    '127.1',
    '127.0.1',
    '0177.0.0.1',
    '0x7f000001',
    '2130706433',
    '10.0.0.1',
    '172.16.0.1',
    '172.31.255.255',
    '192.168.1.1',
    '100.64.0.1',
    '169.254.169.254',
    '2852039166',
    '0xa9fea9fe',
    '0251.0376.0251.0376',
    '::',
    '::1',
    '[::1]',
    '::ffff:127.0.0.1',
    '::ffff:169.254.169.254',
    '::ffff:7f00:1',
    'fc00::1',
    'fd12:3456::1',
    'fe80::1',
    'internal.local',
    'metadata.google.internal',
  ];

  for (const host of blockedHosts) {
    assert.equal(
      ytApi.isPrivateOrBlockedHost(host),
      true,
      `api/yt.js must block host: ${host}`,
    );
    assert.equal(
      workerMod.isBlockedEdgeHostname(host),
      true,
      `cloudflare-worker must block host: ${host}`,
    );
    assert.equal(
      workerConfig.isPrivateOrMetadataHost(host),
      true,
      `worker config must block host: ${host}`,
    );
  }

  assert.equal(ytApi.isPrivateOrBlockedHost('rr1---sn-test.googlevideo.com'), false);
  assert.equal(workerMod.isBlockedEdgeHostname('rr1---sn-test.googlevideo.com'), false);
});

test('2b. SSRF URL allowlists block non-https schemes, credentials, custom ports, evil suffixes, and alternate IP URLs', () => {
  const blockedUrls = [
    'http://rr1---sn-abc.googlevideo.com/videoplayback',
    'file:///etc/passwd',
    'data:text/html,<script>alert(1)</script>',
    'gopher://127.0.0.1:6379/_INFO',
    'https://user:pass@rr1---sn-abc.googlevideo.com/videoplayback',
    'https://rr1---sn-abc.googlevideo.com:8443/videoplayback',
    'https://169.254.169.254/latest/meta-data/',
    'https://2130706433/secret',
    'https://0x7f000001/secret',
    'https://0177.0.0.1/secret',
    'https://[::ffff:127.0.0.1]/secret',
    'https://googlevideo.com.evil.example/videoplayback',
    'https://youtube.com.evil.example/watch?v=dQw4w9WgXcQ',
  ];

  for (const url of blockedUrls) {
    assert.equal(
      ytApi.isAllowedMediaProxyUrl(url),
      false,
      `api/yt.js proxy must block URL: ${url}`,
    );
    assert.equal(
      workerMod.isAllowedUpstreamMediaUrl(url),
      false,
      `cloudflare-worker proxy must block URL: ${url}`,
    );
  }

  assert.equal(
    ytApi.isAllowedMediaProxyUrl('https://rr1---sn-abc.googlevideo.com/videoplayback?itag=18'),
    true,
  );
  assert.equal(
    workerMod.isAllowedUpstreamMediaUrl('https://rr1---sn-abc.googlevideo.com/videoplayback?itag=18'),
    true,
  );
});

test('2c. Proxy redirect handling blocks redirects to metadata IPs and enforces max 3 hops', async () => {
  const origFetch = globalThis.fetch;
  try {
    // Worker redirect to AWS/GCP metadata IP must return 403
    globalThis.fetch = async () =>
      new Response(null, {
        status: 302,
        headers: { Location: 'http://169.254.169.254/latest/meta-data/' },
      });

    const badRedirectRes = await worker.fetch(
      new Request(
        'https://tricka4if-edge.workers.dev/api/yt?action=proxy&url=' +
          encodeURIComponent('https://rr1---sn-abc.googlevideo.com/videoplayback'),
        { method: 'GET' },
      ),
      {},
      {},
    );
    assert.equal(badRedirectRes.status, 403);

    // Worker redirect chain > 3 hops must fail closed with 502
    let hopCount = 0;
    globalThis.fetch = async () => {
      hopCount += 1;
      return new Response(null, {
        status: 302,
        headers: { Location: `https://rr${hopCount}---sn-abc.googlevideo.com/videoplayback` },
      });
    };
    const loopRes = await worker.fetch(
      new Request(
        'https://tricka4if-edge.workers.dev/api/yt?action=proxy&url=' +
          encodeURIComponent('https://rr0---sn-abc.googlevideo.com/videoplayback'),
        { method: 'GET' },
      ),
      {},
      {},
    );
    assert.equal(loopRes.status, 502);
    assert.ok(hopCount <= 4, `expected at most 4 requests (initial + 3 hops), got ${hopCount}`);

    // api/yt.js proxy redirect to metadata IP must return 403
    globalThis.fetch = async () =>
      new Response(null, {
        status: 302,
        headers: { Location: 'https://169.254.169.254/latest/meta-data/' },
      });
    const apiRes = createMockRes();
    await ytApi(
      {
        method: 'GET',
        url:
          '/api/yt?action=proxy&url=' +
          encodeURIComponent('https://rr1---sn-abc.googlevideo.com/videoplayback'),
        headers: { host: 'localhost:3000' },
        query: {
          action: 'proxy',
          url: 'https://rr1---sn-abc.googlevideo.com/videoplayback',
        },
      },
      apiRes,
    );
    assert.equal(apiRes.statusCode, 403);
  } finally {
    globalThis.fetch = origFetch;
  }
});

test('3a. CORS allowlist rejects null, arbitrary origins, and never uses wildcard with credentials', async () => {
  const evilOrigins = [
    'null',
    'NULL',
    'https://evil.example',
    'https://attacker.com',
    'file:///etc/passwd',
    'http://evil.localhost.attacker.com',
  ];
  for (const origin of evilOrigins) {
    assert.equal(
      ytApi.resolveAllowedCorsOrigin(origin, 'tricka4if.example.com'),
      '',
      `api/yt.js must reject origin: ${origin}`,
    );
    assert.equal(
      workerMod.resolveAllowedCorsOrigin(origin, '', 'tricka4if.example.com'),
      '',
      `worker must reject origin: ${origin}`,
    );
    assert.equal(
      workerConfig.resolveStrictCorsOrigin(
        new Request('https://tricka4if.example.com/api/admin/codes', { headers: { Origin: origin } }),
        {},
      ),
      '',
      `worker config must reject origin: ${origin}`,
    );
  }

  const blockedCorsRes = await worker.fetch(
    new Request('https://tricka4if-edge.workers.dev/health', {
      headers: { Origin: 'https://evil.example' },
    }),
    {},
    {},
  );
  assert.equal(blockedCorsRes.status, 403);
  assert.equal(blockedCorsRes.headers.get('access-control-allow-origin'), null);

  // Confirm no Access-Control-Allow-Credentials: true combined with wildcard anywhere
  for (const file of ['api/yt.js', 'cloudflare-worker/worker.js', 'cloudflare-worker/src/config.js']) {
    const src = readRepoFile(file);
    assert.doesNotMatch(src, /Access-Control-Allow-Origin['"]?\s*[:=,]\s*['"]\*/);
  }
});

test('3b. Prototype pollution, $-operator keys, and oversized payloads are rejected with 400/413', async () => {
  const dangerousJsonStrings = [
    '{"__proto__":{"polluted":true}}',
    '{"constructor":{"prototype":{"admin":true}}}',
    '{"nested":{"prototype":{"x":1}}}',
    '{"$ne":""}',
    '{"filter":{"$gt":0}}',
  ];

  for (const raw of dangerousJsonStrings) {
    assert.throws(
      () => ytApi.assertSafeJsonPayload(JSON.parse(raw)),
      (err) => err?.statusCode === 400,
      `api/yt.js must reject payload: ${raw}`,
    );

    const workerRes = await worker.fetch(
      new Request('https://tricka4if-edge.workers.dev/api/yt?action=integrity_verify', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: raw,
      }),
      {},
      {},
    );
    assert.equal(workerRes.status, 400, `worker integrity_verify must reject: ${raw}`);

    const secRes = await handleSecurityAndAdminRoute(
      new Request('https://tricka4if-edge.workers.dev/api/security/check', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'CF-Connecting-IP': '198.51.100.42' },
        body: raw,
      }),
      new URL('https://tricka4if-edge.workers.dev/api/security/check'),
      {},
      '',
    );
    assert.equal(secRes.status, 400, `securityRoutes must reject: ${raw}`);
  }

  // Oversized body (>64KB) rejected with 413
  const bigBody = JSON.stringify({ pad: 'a'.repeat(70000) });
  const bigWorkerRes = await worker.fetch(
    new Request('https://tricka4if-edge.workers.dev/api/yt?action=integrity_verify', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: bigBody,
    }),
    {},
    {},
  );
  assert.equal(bigWorkerRes.status, 413);

  await assert.rejects(
    () => ytApi.readRequestBody({ headers: { 'content-length': '70000' }, body: bigBody }),
    (err) => err?.statusCode === 413,
  );
});

test('3c. Unauthorized admin calls fail closed (401), brute-force attempts rate-limit (429), and safeEqual handles length mismatch', async () => {
  assert.equal(workerConfig.safeEqual('secret-a', 'secret-b'), false);
  assert.equal(workerConfig.safeEqual('short', 'much-longer-secret'), false);
  assert.equal(workerConfig.safeEqual('', ''), false);
  assert.equal(workerConfig.safeEqual('exact-match-123', 'exact-match-123'), true);

  // Missing bearer token -> 401
  const noAuthRes = await handleSecurityAndAdminRoute(
    new Request('https://tricka4if-edge.workers.dev/api/admin/codes', {
      method: 'GET',
      headers: { 'CF-Connecting-IP': '203.0.113.10' },
    }),
    new URL('https://tricka4if-edge.workers.dev/api/admin/codes'),
    {},
    '',
  );
  assert.equal(noAuthRes.status, 401);

  // Brute-force burst (>10 failed auth attempts) -> 429
  let hit429 = false;
  for (let i = 0; i < 14; i += 1) {
    const r = await handleSecurityAndAdminRoute(
      new Request('https://tricka4if-edge.workers.dev/api/admin/codes', {
        method: 'GET',
        headers: {
          'CF-Connecting-IP': '203.0.113.99',
          Authorization: 'Bearer invalid.jwt.token',
        },
      }),
      new URL('https://tricka4if-edge.workers.dev/api/admin/codes'),
      {},
      '',
    );
    if (r.status === 429) {
      hit429 = true;
      break;
    }
  }
  assert.equal(hit429, true, 'repeated unauthorized admin requests must trigger 429 rate limit');
});

test('3d. Safe error responses leak zero stack traces or raw upstream details', async () => {
  const apiRes = createMockRes();
  await ytApi(
    {
      method: 'GET',
      url: '/api/yt?action=nonexistent_probe_action',
      headers: { host: 'localhost:3000' },
      query: { action: 'nonexistent_probe_action' },
    },
    apiRes,
  );
  assert.equal(apiRes.statusCode, 400);
  assert.equal(apiRes.json.error, 'Unsupported action.');
  assert.doesNotMatch(apiRes.text, /nonexistent_probe_action/);
  assert.doesNotMatch(apiRes.text, /\bat\s+\S+\s+\(/);

  const workerSrc = readRepoFile('cloudflare-worker/worker.js');
  assert.doesNotMatch(
    workerSrc,
    /error:\s*err\s+instanceof\s+Error\s*\?\s*err\.message/,
    'worker must not expose raw err.message in JSON errors',
  );
  const ytSrc = readRepoFile('api/yt.js');
  assert.doesNotMatch(
    ytSrc,
    /error:\s*err\s+instanceof\s+Error\s*\?\s*err\.message/,
    'api/yt.js must not expose raw err.message in catch responses',
  );
});

test('4. Electron enforces isolation, sandbox, webSecurity, port-pinned will-navigate, and safe https openExternal', () => {
  const mainSrc = readRepoFile('web/electron/main.js');
  assert.match(mainSrc, /contextIsolation:\s*true/);
  assert.match(mainSrc, /nodeIntegration:\s*false/);
  assert.match(mainSrc, /sandbox:\s*true/);
  assert.match(mainSrc, /webSecurity:\s*true/);
  assert.match(mainSrc, /parsed\.port\s*===\s*String\(apiPort\)/);
  assert.match(mainSrc, /parsed\.protocol\s*===\s*'https:'\s*&&\s*!parsed\.username\s*&&\s*!parsed\.password/);
});

test('5. Android WebView blocks untrusted schemes, validates JavascriptInterface bounds, and Manifest enforces safe flags', () => {
  const playerSrc = readRepoFile('app/src/main/java/com/example/ui/components/PlayerStage.kt');
  assert.match(playerSrc, /val scheme = request\?\.url\?\.scheme\?\.lowercase\(\)\.orEmpty\(\)\s*\n\s*if \(scheme != "https"\)/);
  assert.match(playerSrc, /if \(sec in 0\.\.864000\)/);
  assert.match(playerSrc, /if \(width in 1\.\.8192 && height in 1\.\.8192\)/);
  assert.match(playerSrc, /settings\.allowFileAccess = false/);
  assert.match(playerSrc, /settings\.allowContentAccess = false/);
  assert.match(playerSrc, /settings\.mixedContentMode = WebSettings\.MIXED_CONTENT_NEVER_ALLOW/);

  const manifest = readRepoFile('app/src/main/AndroidManifest.xml');
  assert.match(manifest, /android:usesCleartextTraffic="false"/);
  assert.match(manifest, /android:allowBackup="false"/);
  assert.match(manifest, /android:name="\.service\.BackgroundAudioService"\s*\n\s*android:exported="false"/);
  assert.match(manifest, /android:name="androidx\.core\.content\.FileProvider"[\s\S]*?android:exported="false"/);
});

test('6. Web announcement link handler permits only valid https URLs', () => {
  const appSrc = readRepoFile('web/src/App.tsx');
  assert.match(appSrc, /const parsed = new URL\(adminConfig\.customAnnouncementUrl\)/);
  assert.match(appSrc, /if \(parsed\.protocol === 'https:' && !parsed\.username && !parsed\.password\)/);

  const isSafeAnnouncementUrl = (raw) => {
    try {
      const parsed = new URL(raw);
      return parsed.protocol === 'https:' && !parsed.username && !parsed.password;
    } catch {
      return false;
    }
  };
  assert.equal(isSafeAnnouncementUrl('javascript:alert(1)'), false);
  assert.equal(isSafeAnnouncementUrl('data:text/html,hi'), false);
  assert.equal(isSafeAnnouncementUrl('http://example.com'), false);
  assert.equal(isSafeAnnouncementUrl('not-a-url'), false);
  assert.equal(isSafeAnnouncementUrl('https://trick-a4if.example.com/news'), true);
});

test('7. Subtitle translation, installer redirects, and Electron IPC enforce body limits, redirect caps, and safe errors', async () => {
  const { handleSubtitleTranslate } = await import(
    path.join(ROOT, 'cloudflare-worker/src/subtitles.js')
  );

  // Prototype-pollution payload rejected with 400
  const badSubRes = await handleSubtitleTranslate(
    new Request('https://tricka4if-edge.workers.dev/api/subtitles/translate', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: '{"__proto__":{"polluted":true},"targetLang":"bn","cues":[{"id":"1","text":"hi"}]}',
    }),
    {},
    '',
  );
  assert.equal(badSubRes.status, 400);

  // Oversized subtitle batch rejected with 413
  const bigSubRes = await handleSubtitleTranslate(
    new Request('https://tricka4if-edge.workers.dev/api/subtitles/translate', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ pad: 'x'.repeat(70000) }),
    }),
    {},
    '',
  );
  assert.equal(bigSubRes.status, 413);

  const downloadSrc = readRepoFile('api/download.js');
  assert.match(downloadSrc, /for \(let hop = 0; hop <= 3; hop\+\+\)/);
  assert.match(downloadSrc, /Blocked untrusted release redirect/);

  const mainSrc = readRepoFile('web/electron/main.js');
  assert.match(mainSrc, /redirect:\s*'manual'/);
  assert.match(mainSrc, /Blocked untrusted update manifest redirect\./);
  assert.doesNotMatch(mainSrc, /error:\s*err\s+instanceof\s+Error\s*\?\s*err\.message/);

  const dlHandlersSrc = readRepoFile('web/electron/downloadHandlers.js');
  assert.doesNotMatch(dlHandlersSrc, /error:\s*err\s+instanceof\s+Error\s*\?\s*err\.message/);
});
