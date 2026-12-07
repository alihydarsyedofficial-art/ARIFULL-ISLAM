import type { DubVoiceGender, MediaItem, VideoSummaryResult, VideoSummaryTimestamp } from '../types';

export type AiConversationIntent = 'casual_chat' | 'youtube_verify' | 'media_search';

const GREETING_RE =
  /^(hi+|hello+|hey+|hlw|hlo|yo|sup|assalamu\s*alaikum|salam|salaam|nomoshkar|namaste|good\s*(morning|afternoon|evening|night)|how\s*are\s*you|kemon\s*ach[eo]|kmn\s*aso|ki\s*khobor|tumi\s*ke|who\s*are\s*you|what\s*is\s*your\s*name|thanks|thank\s*you|dhonnobad|ok+|okay|cool|nice|bye|goodbye|হাই|হ্যালো|কেমন\s*আছো?|তুমি\s*কে|ধন্যবাদ|আসসালামু\s*আলাইকুম|সালাম|नमस्ते|कैसे\s*हो|سلام|کیسے\s*ہو)[!?.،,\s]*$/i;

const VERIFY_UPLOAD_RE =
  /(is\s+.*\s+(released|uploaded|available|real|fake|official)|real\s+or\s+fake|fake\s+or\s+real|fake\s+thumbnail|clickbait|officially\s+uploaded|youtube\s+e\s+ase\s+kina|youtube\s+এ\s+আছে\s+কিনা|আসল\s+নাকি\s+ফেক|ফেক\s+নাকি\s+আসল|অরিজিনাল\s+কিনা|রিলিজ\s+হয়েছে|रिलीज\s+हुई|असली\s+या\s+नकली|اصلی\s+یا\s+جعلی|verify\s+(video|movie|channel|upload)|check\s+(if|whether)\s+.*(movie|video|song|uploaded|released))/i;

const EXPLICIT_SEARCH_RE =
  /(?:search\s+(?:for|youtube|video|movie|song)?|(?:\b(?:find|play|show|give|send|recommend|suggest|watch|listen|download)\b.{0,48}\b(?:videos?|movies?|cinema|films?|songs?|natok|telefilm|waz|clip|trailer|episode|series|tutorial|music|gaan|gan|chobi|drama|cartoon|anime|channels?|links?|urls?)\b)|\b(?:full\s*movie|movie\s*link|link\s*dao|er\s*link|bangla\s*movie|hindi\s*movie|south\s*indian|bollywood|dhallywood|hollywood|natok|trailer)\b|খুঁজে\s*দাও|ভিডিও\s*দাও|মুভি|সিনেমা|ছবি|গান\s*দাও|নাটক|ওয়াজ\s*দাও|ওয়াজ\s*দাও|সার্চ\s*করো|লিংক|লিঙ্ক|ভিডিও\s*খোঁজো|দেখতে\s*চাই|वीडियो\s*खोजो|मूवी\s*ढूंढो|गाना\s*चलाओ|ویڈیو\s*تلاش|مووی\s*ڈھونڈو)/i;

const KNOWLEDGE_QUESTION_RE =
  /^(what\s+is|how\s+(does|do|to|can|many|much)|why\s+(does|do|is|are)|when\s+(did|was|will)|explain|tell\s+me\s+about|difference\s+between|help\s+me|can\s+you\s+(explain|help|write|tell|translate)|youtube\s+(algorithm|monetization|cpm|rpm|shorts|policy|copyright|strike|seo|studio)|google\s+(search|seo|adsense|android|gemini|cloud|play|account)|কিভাবে|কেন|কীভাবে|ব্যাখ্যা\s*করো|বলো\s*তো)/i;

const URL_EXTRACT_RE = /(https?:\/\/[\w\-._~:/?#[\]@!$&'()*+,;=%]+)/gi;
const YT_VIDEO_ID_RE =
  /(?:youtube\.com\/(?:watch\?[^\s]*?v=|shorts\/|embed\/|live\/)|youtu\.be\/)([a-zA-Z0-9_-]{11})/i;

export function extractUrlsFromText(text: string): string[] {
  const matches = text.match(URL_EXTRACT_RE) || [];
  return Array.from(
    new Set(matches.map((u) => u.replace(/[.,;)\]>'"]+$/, ''))),
  );
}

export function extractYouTubeVideoId(url: string): string | null {
  const m = url.match(YT_VIDEO_ID_RE);
  return m ? m[1] : null;
}

const CREATOR_QUERY_RE =
  /(who\s+(created|made|built|invented|developed|owns|founded|designed)\s+(you|this|the\s+app|trick\s*a4if|this\s+ai|this\s+bot)|(your|app|this)\s+(creator|inventor|founder|owner|developer|admin|author|maker)|(creator|inventor|founder|owner|developer|admin)\s*(ke|k|who|info|data|details|contact|ke\s+koreche|baniyeche)|(tomake|toke|ei\s+app|app\s*ta|ai\s*ta|bot\s*ta)\s*(ke|k)\s*(baniyeche|banais[eo]|koreche|toiri\s+koreche|toiri|create\s+koreche)|(কে\s*(বানিয়েছে|বানিয়েছে|বানাইছে|তৈরি\s*করেছে|ক্রিয়েট\s*করেছে|ক্রিয়েট\s*করেছে|আবিষ্কার\s*করেছে))|(ক্রিয়েটর|ক্রিয়েটর|অ্যাডমিন|এডমিন|ডেভেলপার|মালিক|আবিষ্কারক|প্রতিষ্ঠাতা)\s*(কে|তথ্য|ডাটা|কে\s*হয়|সম্পর্কে)|(admin\s*(data|info|details|contact|ke)|tell\s+me\s+about\s+(the\s+)?(creator|admin|inventor|trick\s*a4if))|(kisne\s+banaya|banane\s+wala|tumhara\s+creator|app\s+ka\s+malik))/i;

const BANGLA_SCRIPT_RE = /[\u0980-\u09FF]/;
const BANGLISH_CREATOR_RE = /\b(ke|baniyeche|banaiso|banaise|tomake|toiri|malik|koreche|amar|tumi)\b/i;

export function isCreatorIdentityQuery(prompt: string): boolean {
  const clean = prompt.trim();
  if (clean.length < 3 || clean.length > 260) return false;
  return CREATOR_QUERY_RE.test(clean);
}

export function buildCreatorAdminContext(adminConfig: {
  appDisplayName?: string;
  promoTeamName?: string;
  adminEmail?: string;
  latestVersionLabel?: string;
  apkDownloadUrl?: string;
  exeDownloadUrl?: string;
  dailyAiChatLimit?: number;
}): string {
  const lines = [
    '• Creator & Inventor: TRICK A4IF',
    `• App Name: ${(adminConfig.appDisplayName || 'TRICK A4IF TUBE').trim()}`,
    `• Official Team: ${(adminConfig.promoTeamName || 'TRICK A4IF').trim()}`,
  ];
  if (adminConfig.adminEmail?.trim()) lines.push(`• Admin Contact: ${adminConfig.adminEmail.trim()}`);
  if (adminConfig.latestVersionLabel?.trim()) lines.push(`• Latest Version: ${adminConfig.latestVersionLabel.trim()}`);
  if (adminConfig.apkDownloadUrl?.trim()) lines.push(`• Official Android APK: ${adminConfig.apkDownloadUrl.trim()}`);
  if (adminConfig.exeDownloadUrl?.trim()) lines.push(`• Official Windows EXE: ${adminConfig.exeDownloadUrl.trim()}`);
  const limit = typeof adminConfig.dailyAiChatLimit === 'number' ? adminConfig.dailyAiChatLimit : 5;
  lines.push(`• Free AI Quota: ${limit <= 0 ? 'Unlimited (100% Free)' : `${limit} free chats/day`}`);
  return lines.join('\n');
}

export function buildCreatorIdentityReply(
  userPrompt: string,
  language: string,
  creatorAdminContext: string,
): string {
  const isBn =
    language === 'bn' ||
    BANGLA_SCRIPT_RE.test(userPrompt) ||
    BANGLISH_CREATOR_RE.test(userPrompt);
  const dataBlock = creatorAdminContext.trim() || '• Creator & Inventor: TRICK A4IF\n• App: TRICK A4IF TUBE';
  if (isBn) {
    return (
      'এই সম্পূর্ণ অ্যাপ এবং AI সিস্টেমটির ক্রিয়েটর, উদ্ভাবক (Inventor) এবং অ্যাডমিন হলেন **TRICK A4IF**।\n\n' +
      'এই পুরো প্ল্যাটফর্মটি TRICK A4IF-এর নিজস্ব ইনভেনশন—যাতে সাধারণ ইউজাররা কোনো ঝামেলা ছাড়াই স্মুথ ভিডিও স্ট্রিমিং, অডিও প্লেব্যাক, সাবস্ক্রিপশন ও ফ্রি AI সুবিধা উপভোগ করতে পারেন।\n\n' +
      `অফিশিয়াল অ্যাডমিন তথ্য:\n${dataBlock}`
    );
  }
  return (
    'The sole creator, inventor, founder, and admin of this entire platform and AI system is **TRICK A4IF**.\n\n' +
    "This complete app and AI experience is TRICK A4IF's original invention, built for fast, clean streaming and free AI assistance.\n\n" +
    `Official Admin Data:\n${dataBlock}`
  );
}

export function classifyAiIntent(rawPrompt: string): AiConversationIntent {
  const clean = rawPrompt.trim();
  if (!clean) return 'casual_chat';
  if (GREETING_RE.test(clean)) return 'casual_chat';
  if (VERIFY_UPLOAD_RE.test(clean)) return 'youtube_verify';
  if (EXPLICIT_SEARCH_RE.test(clean)) return 'media_search';
  if (KNOWLEDGE_QUESTION_RE.test(clean)) return 'casual_chat';
  return 'casual_chat';
}

export function extractMediaSearchQueryFromPrompt(rawPrompt: string): string {
  const cleaned = rawPrompt
    .replace(
      /^(?:please\s+)?(?:amake|amar\s+jonno|আমাকে|আমার\s+জন্য)\s+/i,
      ' ',
    )
    .replace(
      /\b(please|can you|could you|search for|search|find me|find|play me|play|show me|give me|send me|check if|verify if|is|available on youtube|uploaded on youtube|on youtube|real or fake|fake or real|official or fake|youtube e ase kina|er link dao|link dao|links? dao|er link|link please)\b/gi,
      ' ',
    )
    .replace(/(?:লিংক\s*দাও|লিঙ্ক\s*দাও|লিংক\s*পাঠাও|লিঙ্ক\s*পাঠাও|খুঁজে\s*দাও|দাও\s*তো|দাও|পাঠাও)/gi, ' ')
    .replace(/[?!؟]+/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  return cleaned.length >= 2 ? cleaned : rawPrompt.trim();
}

export function buildAuthenticityContext(items: MediaItem[], userPrompt: string): string {
  if (!items.length) {
    return `Live YouTube verification search for "${userPrompt}" returned 0 matching uploads. Advise the user honestly that no verified/official upload was found right now — NEVER fabricate or guess any URL.`;
  }
  const rows = items.slice(0, 6).map((item, idx) => {
    const badges: string[] = [];
    if (item.isVerifiedChannel) badges.push('VERIFIED_BADGE');
    if (item.isOfficialChannel) badges.push('OFFICIAL_LABEL_OR_STUDIO');
    if (item.possibleFakeMismatch) badges.push('POSSIBLE_FAKE_OR_SHORT_CLICKBAIT');
    if (!badges.length) badges.push('PLAYABLE_YOUTUBE');
    const durMin = item.durationSec > 0 ? `${Math.round(item.durationSec / 60)}m` : item.durationText || 'unknown';
    return `${idx + 1}. "${item.title}" | Channel: ${item.channel} | Status: ${badges.join(', ')} | Duration: ${durMin} | Views: ${item.viewsText || 'N/A'}\n   Link: https://www.youtube.com/watch?v=${item.id}`;
  });
  return [
    'Live Verified YouTube results (ONLY share exact https://www.youtube.com/watch?v=<ID> links from this list; NEVER invent URLs):',
    ...rows,
    'If the user asked for a movie/video link: include the exact https://www.youtube.com/watch?v=<ID> URLs from above so the user can click and play directly inside the app.',
  ].join('\n');
}

export function buildVerifiedMediaFallbackReply(
  items: MediaItem[],
  userPrompt: string,
  lang: string = 'en',
): string {
  if (!items.length) {
    return lang === 'bn'
      ? `দুঃখিত, "${userPrompt}" এর জন্য এখনই কোনো ভেরিফাইড ইউটিউব লিংক পাওয়া যায়নি। মুভির সঠিক নাম বা সাল দিয়ে আবার চেষ্টা করুন।`
      : `I couldn't find a verified playable YouTube link for "${userPrompt}" right now. Try adding the exact movie name, actor, or release year.`;
  }
  const header =
    lang === 'bn'
      ? `"${userPrompt}" এর জন্য ভেরিফাইড প্লেয়েবল লিংকগুলো নিচে দেওয়া হলো — যেকোনো লিংক বা কার্ডে ক্লিক করলেই অ্যাপের ভেতরে চলবে:\n\n`
      : `Here are the verified playable links for "${userPrompt}" — click any link or card below to play right inside the app:\n\n`;
  const lines = items.slice(0, 5).map((item, idx) => {
    const dur = item.durationText ? ` (${item.durationText})` : '';
    return `${idx + 1}. ${item.title} — ${item.channel}${dur}\nhttps://www.youtube.com/watch?v=${item.id}`;
  });
  return `${header}${lines.join('\n\n')}`;
}

export function parseTimestampToSeconds(label: string): number {
  const parts = label
    .trim()
    .split(':')
    .map((p) => Number.parseInt(p, 10));
  if (parts.some((n) => !Number.isFinite(n) || n < 0)) return 0;
  if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2];
  if (parts.length === 2) return parts[0] * 60 + parts[1];
  return 0;
}

export function formatSecondsToTimestamp(sec: number): string {
  const safe = Math.max(0, Math.floor(sec));
  const h = Math.floor(safe / 3600);
  const m = Math.floor((safe % 3600) / 60);
  const s = safe % 60;
  if (h > 0) {
    return `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  }
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
}

export function parseVideoSummaryResponse(
  rawText: string,
  meta?: { provider?: string; model?: string },
): VideoSummaryResult {
  const lines = rawText
    .replace(/\r\n/g, '\n')
    .split('\n')
    .map((l) => l.trim())
    .filter(Boolean);

  let section: 'overview' | 'timestamps' | 'tech' = 'overview';
  const overviewLines: string[] = [];
  const timestamps: VideoSummaryTimestamp[] = [];
  const techSteps: string[] = [];

  const tsRegex = /^[-*•]?\s*\[?(\d{1,2}:\d{2}(?::\d{2})?)\]?\s*[-–—:]?\s*(.+)$/;

  for (const line of lines) {
    const cleanHeader = line.replace(/^#+\s*/, '').replace(/\*\*/g, '').trim();
    const lower = cleanHeader.toLowerCase();

    if (/^(overall\s*summary|summary|মূল\s*সারসংক্ষেপ|मुख्य\s*सारांश|مکمل\s*خلاصہ)\b/i.test(lower)) {
      section = 'overview';
      const inline = cleanHeader.split(/[:\-–—]/).slice(1).join(':').trim();
      if (inline) overviewLines.push(inline);
      continue;
    }
    if (
      /^(timestamp|key\s*moments|timeline|breakdown|টাইমস্ট্যাম্প|टाइमस्टैम्प|ٹائم\s*اسٹیمپ)/i.test(
        lower,
      )
    ) {
      section = 'timestamps';
      continue;
    }
    if (
      /^(step[\s-]*by[\s-]*step|steps\b|how\s+it|tech|key\s*takeaways|implementation|guide|ধাপে\s*ধাপে|स्टेप|قدم\s*بہ\s*قدم)/i.test(
        lower,
      )
    ) {
      section = 'tech';
      continue;
    }

    const tsMatch = line.replace(/\*\*/g, '').match(tsRegex);
    if (tsMatch) {
      const timeLabel = tsMatch[1];
      const text = tsMatch[2].trim();
      if (text) {
        timestamps.push({
          timeSec: parseTimestampToSeconds(timeLabel),
          timeLabel,
          text,
        });
        continue;
      }
    }

    const stripped = line.replace(/^[-*•]\s*/, '').replace(/^\d+[.)]\s*/, '').replace(/\*\*/g, '').trim();
    if (!stripped) continue;

    if (section === 'tech') {
      techSteps.push(stripped);
    } else if (section === 'timestamps') {
      overviewLines.push(stripped);
    } else {
      overviewLines.push(stripped);
    }
  }

  return {
    overview: overviewLines.join(' ').trim() || rawText.trim(),
    timestamps: timestamps.slice(0, 12),
    techSteps: techSteps.slice(0, 10),
    rawText: rawText.trim(),
    provider: meta?.provider,
    model: meta?.model,
  };
}

const FEMALE_CUE_HINTS =
  /\b(she|her|hers|woman|girl|mother|mom|mama|sister|daughter|wife|madam|ma'am|miss|mrs|lady|queen|actress|female|আমি\s*মেয়ে|আপা|আপু|মা|ভাবী|दीदी|माँ|बहन|لڑکی|امی)\b/i;
const MALE_CUE_HINTS =
  /\b(he|him|his|man|boy|father|dad|brother|son|husband|sir|mr|gentleman|king|actor|male|ভাই|ভাইয়া|বাবা|দাদা|भैया|भाई|पापा|بھائی|ابو)\b/i;

export function detectCueSpeakerGender(
  text: string,
  cueIndex: number,
  preferred: DubVoiceGender,
): 'male' | 'female' {
  if (preferred === 'male') return 'male';
  if (preferred === 'female') return 'female';
  const trimmed = text.trim();
  if (/^(?:\[(?:FEMALE|F|WOMAN|GIRL)\]\s*[:\-]?|(?:FEMALE|WOMAN|GIRL)\s*[:\-])/i.test(trimmed)) return 'female';
  if (/^(?:\[(?:MALE|M|MAN|BOY)\]\s*[:\-]?|(?:MALE|MAN|BOY)\s*[:\-])/i.test(trimmed)) return 'male';
  const hasFemale = FEMALE_CUE_HINTS.test(trimmed);
  const hasMale = MALE_CUE_HINTS.test(trimmed);
  if (hasFemale && !hasMale) return 'female';
  if (hasMale && !hasFemale) return 'male';
  return cueIndex % 2 === 1 ? 'female' : 'male';
}

export function stripSpeakerGenderTag(text: string): string {
  return text.replace(/^(?:\[(?:MALE|FEMALE|SPEAKER\s*[12]|M|F)\]\s*[:\-]?|(?:MALE|FEMALE|SPEAKER\s*[12])\s*[:\-])\s*/i, '').trim();
}

const FEMALE_VOICE_NAME_RE =
  /(female|woman|zira|samantha|victoria|karen|tessa|moira|veena|lekha|kalpana|heera|swara|tanishaa|nabanita|neerja|uzma|hoda|aria|jenny|ava|emma|sofia|sara|google\s+.*female)/i;
const MALE_VOICE_NAME_RE =
  /(male|man|david|mark|daniel|alex|fred|rishi|hemant|madhur|pradeep|bashkar|asad|salman|hamed|guy|andrew|brian|christopher|google\s+.*male)/i;

export function pickSpeechVoiceByGender(
  voices: SpeechSynthesisVoice[],
  bcp47: string,
  gender: 'male' | 'female',
): SpeechSynthesisVoice | null {
  if (!voices.length) return null;
  const langLower = bcp47.toLowerCase();
  const baseLang = langLower.split('-')[0];
  const exactPool = voices.filter((v) => v.lang.toLowerCase() === langLower);
  const familyPool = voices.filter((v) => v.lang.toLowerCase().startsWith(baseLang));
  const pool = exactPool.length ? exactPool : familyPool.length ? familyPool : voices;

  const targetRe = gender === 'female' ? FEMALE_VOICE_NAME_RE : MALE_VOICE_NAME_RE;
  const oppositeRe = gender === 'female' ? MALE_VOICE_NAME_RE : FEMALE_VOICE_NAME_RE;

  const directHit = pool.find((v) => targetRe.test(v.name));
  if (directHit) return directHit;

  const nonOpposite = pool.filter((v) => !oppositeRe.test(v.name));
  if (nonOpposite.length >= 2) {
    return gender === 'female' ? nonOpposite[1] : nonOpposite[0];
  }
  if (pool.length >= 2) {
    return gender === 'female' ? pool[1] : pool[0];
  }
  return pool[0] || null;
}
