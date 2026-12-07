import type { AiChatMessage, MediaItem } from '../types';

export interface UserAiMemoryProfile {
  userKey: string;
  displayName: string;
  preferredLanguage: string;
  favoriteGenres: string[];
  favoriteChannels: string[];
  recentTopics: string[];
  learnedFacts: string[];
  conversationCount: number;
  updatedAtMs: number;
}

const DEFAULT_USER_KEY = 'guest_local';
const PROFILE_PREFIX = 'a4if_ai_memory_profile_v1_';
const CHAT_PREFIX = 'a4if_ai_chat_history_v1_';

function sanitizeKey(raw?: string): string {
  const clean = String(raw || '').trim().toLowerCase().replace(/[^a-z0-9_@.-]/g, '');
  return clean || DEFAULT_USER_KEY;
}

export function createEmptyMemoryProfile(userKey = DEFAULT_USER_KEY): UserAiMemoryProfile {
  return {
    userKey: sanitizeKey(userKey),
    displayName: '',
    preferredLanguage: 'auto',
    favoriteGenres: [],
    favoriteChannels: [],
    recentTopics: [],
    learnedFacts: [],
    conversationCount: 0,
    updatedAtMs: 0,
  };
}

export function loadUserAiMemory(userKey = DEFAULT_USER_KEY): UserAiMemoryProfile {
  const key = sanitizeKey(userKey);
  try {
    const raw =
      localStorage.getItem(`${PROFILE_PREFIX}${key}`) ||
      (key !== DEFAULT_USER_KEY ? localStorage.getItem(`${PROFILE_PREFIX}${DEFAULT_USER_KEY}`) : null);
    if (!raw) return createEmptyMemoryProfile(key);
    const parsed = JSON.parse(raw) as Partial<UserAiMemoryProfile>;
    return {
      userKey: key,
      displayName: String(parsed.displayName || ''),
      preferredLanguage: String(parsed.preferredLanguage || 'auto'),
      favoriteGenres: Array.isArray(parsed.favoriteGenres) ? parsed.favoriteGenres.slice(0, 12) : [],
      favoriteChannels: Array.isArray(parsed.favoriteChannels) ? parsed.favoriteChannels.slice(0, 12) : [],
      recentTopics: Array.isArray(parsed.recentTopics) ? parsed.recentTopics.slice(0, 14) : [],
      learnedFacts: Array.isArray(parsed.learnedFacts) ? parsed.learnedFacts.slice(0, 24) : [],
      conversationCount: Number(parsed.conversationCount || 0),
      updatedAtMs: Number(parsed.updatedAtMs || 0),
    };
  } catch {
    return createEmptyMemoryProfile(key);
  }
}

export function saveUserAiMemory(profile: UserAiMemoryProfile): UserAiMemoryProfile {
  const clean: UserAiMemoryProfile = {
    ...profile,
    userKey: sanitizeKey(profile.userKey),
    updatedAtMs: Date.now(),
  };
  try {
    localStorage.setItem(`${PROFILE_PREFIX}${clean.userKey}`, JSON.stringify(clean));
  } catch {
    // ignore storage quota errors
  }
  return clean;
}

export function learnFromAiExchange(
  profile: UserAiMemoryProfile,
  userPrompt: string,
  mediaItems: MediaItem[] = [],
): UserAiMemoryProfile {
  const trimmed = userPrompt.trim();
  if (!trimmed) return profile;

  const lower = trimmed.toLowerCase();
  let displayName = profile.displayName;
  const nameMatch = trimmed.match(/(?:my\s+name\s+is|call\s+me|amar\s+nam|আমার\s+নাম)\s+([a-zA-Z\u0980-\u09FF]{2,24})/i);
  if (nameMatch?.[1]) {
    displayName = nameMatch[1].trim();
  }

  let preferredLanguage = profile.preferredLanguage;
  if (/[\u0980-\u09FF]/.test(trimmed)) {
    preferredLanguage = 'bn';
  } else if (/\b(ami|amar|tumi|dao|koro|lagbe|natok|chobi|gaan|bangla|mone rakho)\b/i.test(lower)) {
    preferredLanguage = 'banglish';
  } else if (/[\u0900-\u097F]/.test(trimmed)) {
    preferredLanguage = 'hi';
  } else if (/[\u0600-\u06FF]/.test(trimmed)) {
    preferredLanguage = 'ur';
  } else if (preferredLanguage === 'auto') {
    preferredLanguage = 'en';
  }

  const genreMap: Array<[RegExp, string]> = [
    [/\b(movie|movies|cinema|film|full\s*movie)\b|মুভি|সিনেমা|ছবি/i, 'Movies'],
    [/\b(natok|drama|telefilm)\b|নাটক/i, 'Natok & Drama'],
    [/\b(action|thriller|fighting)\b|অ্যাকশন/i, 'Action & Thriller'],
    [/\b(comedy|funny|hasir)\b|কমেডি/i, 'Comedy'],
    [/\b(song|songs|music|gaan|gan|lofi)\b|গান/i, 'Music & Songs'],
    [/\b(islamic|waz|quran|nasheed|gojol)\b|ওয়াজ|ওয়াজ|গজল/i, 'Islamic & Waz'],
    [/\b(anime|cartoon|kids)\b|কার্টুন/i, 'Anime & Cartoons'],
    [/\b(coding|tech|android|ai|tutorial|programming)\b/i, 'Tech & Coding'],
    [/\b(bollywood|hindi|south\s*indian)\b|হিন্দি/i, 'Hindi & South Cinema'],
    [/\b(bangla|dhallywood|bengali)\b|বাংলা/i, 'Bangla Content'],
  ];

  const genres = new Set(profile.favoriteGenres);
  for (const [re, label] of genreMap) {
    if (re.test(trimmed)) genres.add(label);
  }

  const channels = new Set(profile.favoriteChannels);
  mediaItems
    .filter((m) => (m.isVerifiedChannel || m.isOfficialChannel) && m.channel)
    .slice(0, 2)
    .forEach((m) => channels.add(m.channel.trim()));

  const facts = new Set(profile.learnedFacts);
  if (/\b(remember|i\s+like|i\s+love|i\s+prefer|my\s+favorite|always|mone\s+rakho|ami\s+pochondo)\b|মনে\s+রাখো|আমি\s+পছন্দ/i.test(trimmed)) {
    facts.add(trimmed.replace(/\s+/g, ' ').slice(0, 140));
  }

  const topics = [
    trimmed.replace(/\s+/g, ' ').slice(0, 64),
    ...profile.recentTopics.filter((t) => t !== trimmed.slice(0, 64)),
  ].slice(0, 12);

  return saveUserAiMemory({
    ...profile,
    displayName,
    preferredLanguage,
    favoriteGenres: Array.from(genres).slice(-12),
    favoriteChannels: Array.from(channels).slice(-12),
    recentTopics: topics,
    learnedFacts: Array.from(facts).slice(-24),
    conversationCount: profile.conversationCount + 1,
  });
}

export function buildSystemMemoryPrompt(profile: UserAiMemoryProfile): string {
  if (
    !profile.displayName &&
    profile.favoriteGenres.length === 0 &&
    profile.favoriteChannels.length === 0 &&
    profile.learnedFacts.length === 0
  ) {
    return '';
  }
  const lines = ['[PERSONALIZED USER AI MEMORY — Self-trained from past conversations]'];
  if (profile.displayName) lines.push(`- User Name: ${profile.displayName}`);
  if (profile.preferredLanguage && profile.preferredLanguage !== 'auto') {
    lines.push(`- Preferred Language Style: ${profile.preferredLanguage}`);
  }
  if (profile.favoriteGenres.length) {
    lines.push(`- Favorite Genres/Topics: ${profile.favoriteGenres.join(', ')}`);
  }
  if (profile.favoriteChannels.length) {
    lines.push(`- Liked Verified Channels: ${profile.favoriteChannels.join(', ')}`);
  }
  if (profile.learnedFacts.length) {
    lines.push('- Remembered User Preferences:');
    profile.learnedFacts.slice(-10).forEach((f) => lines.push(`  • ${f}`));
  }
  return lines.join('\n');
}

export function loadPersistedAiChat(userKey = DEFAULT_USER_KEY): AiChatMessage[] {
  const key = sanitizeKey(userKey);
  try {
    const raw = localStorage.getItem(`${CHAT_PREFIX}${key}`);
    if (!raw) return [];
    const arr = JSON.parse(raw);
    return Array.isArray(arr) ? arr.slice(-120) : [];
  } catch {
    return [];
  }
}

export function savePersistedAiChat(messages: AiChatMessage[], userKey = DEFAULT_USER_KEY): void {
  const key = sanitizeKey(userKey);
  try {
    localStorage.setItem(`${CHAT_PREFIX}${key}`, JSON.stringify(messages.slice(-120)));
  } catch {
    // ignore quota errors
  }
}

const QUOTA_PREFIX = 'a4if_ai_daily_quota_v1_';

function currentLocalDateKey(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  const d = String(now.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function getDailyAiUsedCount(userKey = DEFAULT_USER_KEY): number {
  const key = sanitizeKey(userKey);
  const today = currentLocalDateKey();
  try {
    const raw = localStorage.getItem(`${QUOTA_PREFIX}${key}`);
    if (!raw) return 0;
    const parsed = JSON.parse(raw) as { date?: string; count?: number };
    if (parsed.date !== today) return 0;
    return Math.max(0, Math.floor(Number(parsed.count || 0)));
  } catch {
    return 0;
  }
}

export function incrementDailyAiUsage(userKey = DEFAULT_USER_KEY): number {
  const key = sanitizeKey(userKey);
  const today = currentLocalDateKey();
  const next = getDailyAiUsedCount(key) + 1;
  try {
    localStorage.setItem(`${QUOTA_PREFIX}${key}`, JSON.stringify({ date: today, count: next }));
  } catch {
    // ignore storage errors
  }
  return next;
}

export function getRemainingDailyAiChats(dailyLimit: number, userKey = DEFAULT_USER_KEY): number {
  if (!Number.isFinite(dailyLimit) || dailyLimit <= 0) return Number.POSITIVE_INFINITY;
  return Math.max(0, Math.floor(dailyLimit) - getDailyAiUsedCount(userKey));
}

