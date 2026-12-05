import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import test from 'node:test';

const require = createRequire(import.meta.url);
const ts = require('typescript');

async function loadTypeScriptModule(sourceUrl) {
  const { readFile } = await import('node:fs/promises');
  const source = await readFile(sourceUrl, 'utf8');
  const compiled = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
  }).outputText;
  const module = { exports: {} }; 
  const wrapper = new Function('exports', 'require', 'module', compiled);
  wrapper(module.exports, require, module);
  return module.exports;
}

const mp3 = await loadTypeScriptModule(new URL('../src/utils/mp3Downloader.ts', import.meta.url));
const mp4 = await loadTypeScriptModule(new URL('../src/utils/mp4Downloader.ts', import.meta.url));
const candidate = (url) => ({ url, mimeType: 'audio/mp4' });

test('MP3 downloader survives one candidate failure and uses fallback', async () => {
  let attempt = 0;
  const ok = await mp3.runMp3DownloadFlow({
    title: 'track',
    primaryCandidates: [candidate('https://primary')],
    muxedAudioFallback: [candidate('https://fallback')],
    tryCandidates: async (items) => {
      attempt += 1;
      if (attempt === 1) throw new Error('network failure');
      return items.some((item) => item.url === 'https://fallback');
    },
  });
  assert.equal(ok, true);
  assert.equal(attempt, 3);
});

test('MP4 downloader continues to HLS after direct streams throw', async () => {
  let hlsUrl = '';
  const ok = await mp4.runMp4DownloadFlow({
    title: 'video',
    maxHeight: 720,
    primaryCandidates: [candidate('https://direct')],
    hlsCandidates: [{ url: 'https://playlist.m3u8', uaKey: 'ios' }],
    tryPrimary: async () => { throw new Error('direct failed'); },
    fetchHlsBlob: async (url) => { hlsUrl = url; return new Uint8Array([1, 2, 3]); },
    onHlsSuccess: () => {},
    onHlsError: (message) => { throw new Error(message); },
  });
  assert.equal(ok, true);
  assert.equal(hlsUrl, 'https://playlist.m3u8');
});
