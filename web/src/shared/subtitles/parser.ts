/**
 * Safe WebVTT and SRT subtitle parser.
 * Strips all inline markup/tags so cues render purely as escaped React text (zero XSS risk).
 */

export interface SubtitleCue {
  id: string;
  startMs: number;
  endMs: number;
  text: string;
}

export function sanitizeCueText(raw: string): string {
  return String(raw || '')
    .replace(/<[^>]*>/g, '')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/[\u0000-\u0008\u000b\u000c\u000e-\u001f]/g, '')
    .replace(/\s+/g, ' ')
    .trim();
}

function parseTimestampMs(raw: string): number {
  const clean = String(raw || '').trim().replace(',', '.');
  const parts = clean.split(':').map((p) => Number(p));
  if (parts.some((n) => !Number.isFinite(n))) return 0;
  if (parts.length === 3) {
    return Math.round((parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000);
  }
  if (parts.length === 2) {
    return Math.round((parts[0] * 60 + parts[1]) * 1000);
  }
  return 0;
}

export function parseSubtitles(rawText: string): SubtitleCue[] {
  const normalized = String(rawText || '').replace(/\r\n/g, '\n').replace(/\r/g, '\n').trim();
  if (!normalized) return [];
  const blocks = normalized.split(/\n{2,}/);
  const cues: SubtitleCue[] = [];
  let idx = 0;

  for (const block of blocks) {
    const lines = block
      .split('\n')
      .map((l) => l.trim())
      .filter(Boolean);
    if (!lines.length) continue;
    if (lines[0].toUpperCase().startsWith('WEBVTT') || lines[0].startsWith('NOTE')) continue;

    const timingLineIdx = lines.findIndex((l) => l.includes('-->'));
    if (timingLineIdx === -1) continue;

    const [startRaw, endRawWithSettings] = lines[timingLineIdx].split('-->');
    const endRaw = String(endRawWithSettings || '').trim().split(/\s+/)[0];
    const startMs = parseTimestampMs(startRaw);
    const endMs = Math.max(startMs + 200, parseTimestampMs(endRaw));
    const text = sanitizeCueText(lines.slice(timingLineIdx + 1).join(' '));
    if (!text) continue;

    cues.push({
      id: `cue_${idx}`,
      startMs,
      endMs,
      text,
    });
    idx += 1;
  }

  return cues;
}

export function findActiveCue(cues: SubtitleCue[], currentTimeMs: number): SubtitleCue | null {
  if (!cues.length) return null;
  let lo = 0;
  let hi = cues.length - 1;
  while (lo <= hi) {
    const mid = (lo + hi) >> 1;
    const cue = cues[mid];
    if (currentTimeMs < cue.startMs) {
      hi = mid - 1;
    } else if (currentTimeMs > cue.endMs) {
      lo = mid + 1;
    } else {
      return cue;
    }
  }
  return null;
}
