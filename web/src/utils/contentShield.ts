import type { MediaItem, SafetySettings } from '../types';

export type ShieldBlockCategory =
  | 'SAFE'
  | 'FAKE_THUMBNAIL'
  | 'TRAILER'
  | 'ROAST'
  | 'EXPLAIN_RECAP'
  | 'CLICKBAIT_HOOK';

export interface ShieldVerdict {
  videoId: string;
  category: ShieldBlockCategory;
  confidence: number;
  reasonBn: string;
  source: 'rule' | 'ai' | 'cloud';
  detectedAtMs: number;
  ttlMs: number;
}

export interface ShieldFilterStats {
  totalBlocked: number;
  fakeBlocked: number;
  trailerBlocked: number;
  roastBlocked: number;
  explainBlocked: number;
}

export interface ShieldFilterResult {
  allowed: MediaItem[];
  stats: ShieldFilterStats;
}

export const SHIELD_VERDICT_TTL_MS = 72 * 60 * 60 * 1000;
const SHIELD_CACHE_KEY = 'tricka4if_content_shield_cache_v1';

const TRAILER_RE =
  /\b(official\s*trailer|final\s*trailer|movie\s*trailer|trailer|official\s*teaser|teaser|concept\s*trailer|fan\s*made\s*trailer|sneak\s*peek|official\s*promo|curtain\s*raiser|theatrical\s*trailer|trailer\s*reaction|teaser\s*review|upcoming\s*movie\s*trailer|motion\s*poster)\b|ট্রেলার|টিজার|প্রোমো|ফার্স্ট\s*লুক|অফিশিয়াল\s*ট্রেলার|ট্রেইলার|ट्रेलर|टीज़र|टीजर|प्रोमो|फ़र्स्ट\s*लुक|ٹریلر|ٹیزر/i;

const ROAST_RE =
  /\b(roast|roasting|roasted|savage\s*roast|roast\s*video|roaster|diss\s*track|troll\s*video|cringe\s*roast|funny\s*roast|exposed\s*roast|carryminati\s*style|reaction\s*roast|comedy\s*roast|tiktok\s*roast|reels\s*roast)\b|রোস্ট|রোস্টিং|রোস্ট\s*ভিডিও|রোস্টার|ট্রল\s*ভিডিও|কটাক্ষ|ফানি\s*রোস্ট|रोस्ट|रोस्टिंग|रोस्ट\s*वीडियो|रोस्टर|ट्रोल\s*वीडियो|روسٹ|روسٹنگ/i;

const EXPLAIN_CLICKBAIT_RE =
  /\b(movie\s*explained|story\s*explained|ending\s*explained|full\s*movie\s*explained|film\s*explained|explained\s*in\s*(bangla|bengali|hindi|urdu|english)|movie\s*recap|story\s*recap|plot\s*explained|movie\s*review|honest\s*review|public\s*review|spoiler\s*explained|breakdown|full\s*story\s*in\s*\d+\s*min|coming\s*soon|watch\s*before\s*deleted|leaked\s*full\s*movie|full\s*movie\s*facts|scene\s*explained)\b|এক্সপ্লেইন|এক্সপ্লেইনড|গল্প\s*ব্যাখ্যা|মুভি\s*ব্যাখ্যা|রিক্যাপ|মুভি\s*রিভিউ|রিভিউ\s*ভিডিও|ভংচং|এখন\s*আসছে|একটু\s*পর\s*আসবে|কাহিনি\s*সংক্ষেপ|कहानी\s*एक्सप्लेन|एक्सप्लेन|रीकैप|मूवी\s*रिव्यू|समझाया|ایکسپلین|ریکیپ/i;

const SPAM_GIBBERISH_RE =
  /\b(bepaly|1xbet|melbet|mostbet|linebet|bet365|betwinner|parimatch|stake\s*casino|online\s*casino|slot\s*jackpot|free\s*spins\s*bonus|sportsbook\s*promo|crypto\s*giveaway\s*live|double\s*your\s*btc|elon\s*musk\s*live\s*giveaway)\b/i;

const FAKE_DUMMY_RE =
  /\b(fake\s*full\s*movie|fan\s*made\s*full\s*movie|concept\s*movie|dummy\s*video|prank\s*movie|full\s*movie\s*in\s*hindi\s*dubbed\s*\d{4}\s*new\s*leaked|clickbait|scam\s*movie|wrong\s*movie|edited\s*thumbnail|ai\s*generated\s*movie|full\s*movie\s*part\s*1\s*whatsapp|status\s*full\s*movie|new\s*release\s*full\s*movie\s*leak)\b|ফেক\s*মুভি|ভুয়া\s*মুভি|ভুয়া\s*ভিডিও|ডামি\s*ভিডিও|নকল\s*মুভি|এডিটেড\s*থাম্বনেইল|লিংক\s*ডেসক্রিপশনে|फेक\s*मूवी|नकली\s*फिल्म|डमी\s*वीडियो|गलत\s*थंबनेल/i;

const FULL_MOVIE_CLAIM_RE =
  /\b(full\s*movie|complete\s*movie|full\s*film|full\s*natok|full\s*episode|full\s*cinema)\b|ফুল\s*মুভি|পূর্ণ\s*সিনেমা|ফুল\s*নাটক|পর্ব\s*সম্পূর্ণ|फुल\s*मूवी|पूरी\s*फिल्म/i;

const AUTHENTIC_FULL_RE =
  /\b(official\s*full\s*movie|official\s*full\s*natok|full\s*hd\s*movie|hd\s*full\s*movie)\b/i;

export function shieldCategoryLabelBn(category: ShieldBlockCategory): string {
  switch (category) {
    case 'FAKE_THUMBNAIL':
      return 'ফেক থাম্বনেইল বা ভুয়া মুভি';
    case 'TRAILER':
      return 'ট্রেলার / টিজার';
    case 'ROAST':
      return 'রোস্টিং ভিডিও';
    case 'EXPLAIN_RECAP':
      return 'এক্সপ্লেইন / রিক্যাপ ভিডিও';
    case 'CLICKBAIT_HOOK':
      return 'ভংচং / বিভ্রান্তিকর ভিডিও';
    default:
      return 'নিরাপদ';
  }
}

export function loadShieldVerdictCache(): Record<string, ShieldVerdict> {
  try {
    const raw = window.localStorage.getItem(SHIELD_CACHE_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw) as Record<string, ShieldVerdict>;
    const now = Date.now();
    const clean: Record<string, ShieldVerdict> = {};
    for (const [id, v] of Object.entries(parsed || {})) {
      if (v && typeof v.detectedAtMs === 'number' && now - v.detectedAtMs <= (v.ttlMs || SHIELD_VERDICT_TTL_MS)) {
        clean[id] = v;
      }
    }
    return clean;
  } catch {
    return {};
  }
}

export function saveShieldVerdict(verdict: ShieldVerdict): void {
  try {
    const cache = loadShieldVerdictCache();
    cache[verdict.videoId] = verdict;
    // Keep cache compact (max 350 recent entries)
    const entries = Object.entries(cache)
      .sort((a, b) => b[1].detectedAtMs - a[1].detectedAtMs)
      .slice(0, 350);
    window.localStorage.setItem(SHIELD_CACHE_KEY, JSON.stringify(Object.fromEntries(entries)));
  } catch {
    // ignore storage quota errors
  }
}

export function getCachedShieldVerdict(videoId: string): ShieldVerdict | null {
  if (!videoId) return null;
  const cache = loadShieldVerdictCache();
  return cache[videoId] || null;
}

export function evaluateShieldItem(
  item: MediaItem,
  safety: SafetySettings,
  cachedVerdict: ShieldVerdict | null = null,
  activeZoneId = 'explore',
): ShieldBlockCategory {
  const blockFake = safety.blockFakeVideos !== false;
  const blockTrailers = safety.blockTrailers !== false;
  const blockRoasting = Boolean(safety.blockRoasting);
  const blockExplain = Boolean(safety.blockExplainClickbait);

  if (cachedVerdict && Date.now() - cachedVerdict.detectedAtMs <= (cachedVerdict.ttlMs || SHIELD_VERDICT_TTL_MS) && cachedVerdict.confidence >= 0.72) {
    if (cachedVerdict.category === 'FAKE_THUMBNAIL' && blockFake) return 'FAKE_THUMBNAIL';
    if (cachedVerdict.category === 'TRAILER' && blockTrailers && activeZoneId !== 'trailers') return 'TRAILER';
    if (cachedVerdict.category === 'ROAST' && blockRoasting) return 'ROAST';
    if (
      (cachedVerdict.category === 'EXPLAIN_RECAP' || cachedVerdict.category === 'CLICKBAIT_HOOK') &&
      (blockExplain || (blockFake && cachedVerdict.confidence >= 0.9))
    ) {
      return cachedVerdict.category;
    }
  }

  const combined = `${item.title || ''} ${item.channel || ''}`;

  if (blockFake) {
    if (item.possibleFakeMismatch) return 'FAKE_THUMBNAIL';
    if (FAKE_DUMMY_RE.test(combined) || SPAM_GIBBERISH_RE.test(combined)) return 'FAKE_THUMBNAIL';
    const dur = Number(item.durationSec || 0);
    if (
      FULL_MOVIE_CLAIM_RE.test(item.title || '') &&
      !item.isVerifiedChannel &&
      !item.isOfficialChannel &&
      dur > 0 &&
      dur <= 720 &&
      !AUTHENTIC_FULL_RE.test(item.title || '')
    ) {
      return 'FAKE_THUMBNAIL';
    }
  }

  if (blockTrailers && activeZoneId !== 'trailers' && TRAILER_RE.test(combined)) {
    return 'TRAILER';
  }

  if (blockRoasting && ROAST_RE.test(combined)) {
    return 'ROAST';
  }

  if (blockExplain && EXPLAIN_CLICKBAIT_RE.test(combined)) {
    return 'EXPLAIN_RECAP';
  }

  return 'SAFE';
}

export function filterItemsWithContentShield(
  items: MediaItem[],
  safety: SafetySettings,
  activeZoneId = 'explore',
): ShieldFilterResult {
  if (!Array.isArray(items) || items.length === 0) {
    return {
      allowed: [],
      stats: { totalBlocked: 0, fakeBlocked: 0, trailerBlocked: 0, roastBlocked: 0, explainBlocked: 0 },
    };
  }
  const cache = typeof window !== 'undefined' ? loadShieldVerdictCache() : {};
  const allowed: MediaItem[] = [];
  let fakeBlocked = 0;
  let trailerBlocked = 0;
  let roastBlocked = 0;
  let explainBlocked = 0;

  for (const item of items) {
    const verdict = evaluateShieldItem(item, safety, cache[item.id] || null, activeZoneId);
    if (verdict === 'SAFE') {
      allowed.push(item);
    } else if (verdict === 'FAKE_THUMBNAIL') {
      fakeBlocked += 1;
    } else if (verdict === 'TRAILER') {
      trailerBlocked += 1;
    } else if (verdict === 'ROAST') {
      roastBlocked += 1;
    } else {
      explainBlocked += 1;
    }
  }

  if (allowed.length === 0 && items.length > 0) {
    const nonFakeFallback = items.filter((item) => {
      const cat = evaluateShieldItem(
        item,
        { ...safety, blockTrailers: false, blockRoasting: false, blockExplainClickbait: false },
        cache[item.id] || null,
        activeZoneId,
      );
      return cat === 'SAFE';
    });
    if (nonFakeFallback.length > 0) {
      return {
        allowed: nonFakeFallback,
        stats: {
          totalBlocked: items.length - nonFakeFallback.length,
          fakeBlocked,
          trailerBlocked: 0,
          roastBlocked: 0,
          explainBlocked: 0,
        },
      };
    }
  }

  return {
    allowed,
    stats: {
      totalBlocked: fakeBlocked + trailerBlocked + roastBlocked + explainBlocked,
      fakeBlocked,
      trailerBlocked,
      roastBlocked,
      explainBlocked,
    },
  };
}

export function isTrailerText(text: string): boolean {
  return TRAILER_RE.test(text || '');
}

export function isRoastText(text: string): boolean {
  return ROAST_RE.test(text || '');
}

export function isExplainText(text: string): boolean {
  return EXPLAIN_CLICKBAIT_RE.test(text || '');
}

export function isSpamOrGibberishText(text: string): boolean {
  return SPAM_GIBBERISH_RE.test(text || '');
}

export function isFakeDummyText(text: string): boolean {
  return FAKE_DUMMY_RE.test(text || '') || SPAM_GIBBERISH_RE.test(text || '');
}
