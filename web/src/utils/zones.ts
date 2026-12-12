import type { CountryFilter, MediaItem, SafetySettings } from '../types';

export interface ZoneDefinition {
  id: string;
  label: string;
  query: string;
  keywords: string[];
  /** Every group in requiredGroups must have at least one keyword present in title+channel. */
  requiredGroups?: string[][];
  /** If any term appears in title+channel, the video is rejected from this category. */
  excludeKeywords?: string[];
  isKidsSafe?: boolean;
  isIslamic?: boolean;
}

const ASCII_TERM_RE = /^[a-z0-9\s.'+\-#]+$/i;
const WORD_REGEX_CACHE = new Map<string, RegExp>();

/**
 * Matches ASCII terms on word boundaries so short tokens like "cid", "dua", "waz",
 * "bar", "old", or "gun" never falsely match inside unrelated words.
 * Non-ASCII scripts (Bengali/Hindi/Arabic) use direct normalized substring matching.
 */
export function containsZoneTerm(haystackLower: string, rawTerm: string): boolean {
  const term = rawTerm.trim().toLowerCase();
  if (!term) return false;
  if (!ASCII_TERM_RE.test(term) || term.includes('+') || term.startsWith('#')) {
    return haystackLower.includes(term);
  }
  let re = WORD_REGEX_CACHE.get(term);
  if (!re) {
    const escaped = term.replace(/[.*+?^${}()|[\]\\]/g, '\\$&').replace(/\s+/g, '\\s+');
    re = new RegExp(`(?<![a-z0-9])${escaped}(?![a-z0-9])`, 'i');
    WORD_REGEX_CACHE.set(term, re);
  }
  return re.test(haystackLower);
}

export const ZONES: ZoneDefinition[] = [
  { id: 'explore', label: 'Normal YouTube', query: 'bangla natok bollywood hindi songs bangladesh india cricket trending', keywords: [] },
  {
    id: 'shorts',
    label: 'Shorts',
    query: 'viral trending youtube shorts #shorts',
    keywords: ['shorts', '#shorts', '#short', 'short'],
  },
  {
    id: 'new_movies',
    label: 'New Movies & Natok',
    query: 'new full movie 2026 2025 bangla hindi latest natok full drama hd',
    keywords: [
      'new movie', 'latest movie', 'full movie', 'new natok', 'latest natok',
      'natok', 'telefilm', 'cinema', 'film', 'মুভি', 'নতুন মুভি', 'নাটক', 'নতুন নাটক', 'টেলিফিল্ম', 'সিনেমা',
    ],
    requiredGroups: [
      ['full movie', 'movie', 'film', 'cinema', 'natok', 'telefilm', 'drama', 'মুভি', 'সিনেমা', 'নাটক', 'টেলিফিল্ম'],
    ],
    excludeKeywords: ['trailer', 'teaser', 'reaction', 'shorts', '#shorts', 'status', 'ringtone', 'waz', 'ওয়াজ', 'news', 'সংবাদ', 'vlog', 'blog', 'daily vlog', 'travel vlog', 'food vlog', 'podcast', 'interview', 'review', 'explained', 'recap', 'gameplay', 'unboxing', 'roast', 'prank', 'ভ্লগ', 'ব্লগ', 'রিভিউ', 'এক্সপ্লেইনড'],
  },
  {
    id: 'movie_zone',
    label: 'Movie Zone',
    query: 'full movie action thriller 2025 hd',
    keywords: ['movie', 'film', 'cinema', 'সিনেমা', 'মুভি'],
    requiredGroups: [['movie', 'film', 'cinema', 'মুভি', 'সিনেমা']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'dua mahfil', 'দোয়া মাহফিল', 'cartoon', 'gopal bhar', 'crime patrol', 'full song', 'audio song', 'jukebox', 'ringtone', 'vlog', 'blog', 'daily vlog', 'travel vlog', 'podcast', 'review', 'explained', 'recap', 'reaction', 'gameplay', 'ভ্লগ', 'ব্লগ'],
  },
  {
    id: 'bangla_movie',
    label: 'বাংলা মুভি',
    query: 'bangla full movie hd new',
    keywords: ['bangla', 'বাংলা', 'bengali', 'movie', 'মুভি', 'সিনেমা'],
    requiredGroups: [
      ['bangla', 'বাংলা', 'bengali', 'dhallywood', 'shakib', 'tollywood'],
      ['movie', 'film', 'cinema', 'মুভি', 'সিনেমা', 'ছায়াছবি'],
    ],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'dua mahfil', 'cartoon', 'gopal bhar', 'hindi dubbed', 'bhojpuri', 'full song', 'jukebox'],
  },
  {
    id: 'hindi_movie',
    label: 'হিন্দি মুভি',
    query: 'hindi full movie bollywood hd',
    keywords: ['hindi', 'bollywood', 'হিন্দি', 'movie', 'film'],
    requiredGroups: [
      ['hindi', 'bollywood', 'হিন্দি', 'south hindi', 'हिन्दी'],
      ['movie', 'film', 'cinema', 'মুভি', 'फिल्म'],
    ],
    excludeKeywords: ['bangla dubbed', 'বাংলা ডাবিং', 'natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'jukebox', 'audio song'],
  },
  {
    id: 'hindi_bangla_dub',
    label: 'হিন্দি বাংলা ডাবিং',
    query: 'hindi movie bangla dubbed full movie',
    keywords: ['dubbed', 'ডাবিং', 'bangla', 'hindi', 'south'],
    requiredGroups: [
      ['dubbed', 'ডাবিং', 'dubbing', 'বাংলায় ডাবিং'],
      ['bangla', 'বাংলা', 'bengali'],
    ],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon'],
  },
  {
    id: 'bd_movies',
    label: 'বাংলাদেশি মুভিজ',
    query: 'bangladeshi new full movie shakib khan dhallywood',
    keywords: ['bangladeshi', 'dhallywood', 'shakib', 'বাংলাদেশি', 'bangla'],
    requiredGroups: [
      ['bangladeshi', 'dhallywood', 'shakib', 'বাংলাদেশি', 'bangla', 'বাংলা', 'chorki', 'jaaz'],
      ['movie', 'film', 'cinema', 'মুভি', 'সিনেমা'],
    ],
    excludeKeywords: ['kolkata', 'tollywood', 'dev', 'jeet', 'natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'hindi'],
  },
  {
    id: 'kolkata_bangla',
    label: 'ভারতীয় বাংলা মুভি',
    query: 'kolkata bangla full movie dev jeet tollywood',
    keywords: ['kolkata', 'tollywood', 'dev', 'jeet', 'ভারতীয়', 'svf'],
    requiredGroups: [
      ['kolkata', 'tollywood', 'dev', 'jeet', 'svf', 'hoichoi', 'prosenjit', 'ankush', 'ভারতীয়', 'কলকাতা'],
      ['movie', 'film', 'cinema', 'মুভি', 'সিনেমা', 'bangla', 'বাংলা'],
    ],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon'],
  },
  {
    id: 'natok',
    label: 'নাটক (Natok)',
    query: 'bangla new natok full drama 2025',
    keywords: ['natok', 'নাটক', 'telefilm', 'টেলিফিল্ম'],
    requiredGroups: [['natok', 'নাটক', 'telefilm', 'টেলিফিল্ম']],
    excludeKeywords: ['full movie', 'waz', 'ওয়াজ', 'ওয়াজ', 'dua mahfil', 'cartoon', 'gopal bhar', 'crime patrol', 'cid', 'jukebox'],
  },
  {
    id: 'bajibala_natok',
    label: 'বাজিবালা নাটক',
    query: 'bajibala natok bangla comedy drama',
    keywords: ['bajibala', 'বাজিবালা', 'baji bala'],
    requiredGroups: [['bajibala', 'বাজিবালা', 'baji bala']],
    excludeKeywords: ['waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'hindi movie'],
  },
  {
    id: 'anime',
    label: 'Anime',
    query: 'anime episode amv hindi bangla sub',
    keywords: ['anime', 'naruto', 'one piece', 'jujutsu', 'demon slayer', 'dragon ball', 'attack on titan', 'bleach', 'amv'],
    requiredGroups: [['anime', 'naruto', 'one piece', 'jujutsu', 'demon slayer', 'dragon ball', 'bleach', 'amv', 'manga', 'otaku', 'boruto', 'solo leveling']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'bollywood', 'cid', 'crime patrol'],
    isKidsSafe: true,
  },
  {
    id: 'cid',
    label: 'CID',
    query: 'CID full episode sony pal hindi',
    keywords: ['cid', 'c.i.d', 'acp', 'pradyuman', 'daya', 'abhijeet'],
    requiredGroups: [['cid', 'c.i.d', 'pradyuman', 'abhijeet', 'daya', 'fredricks', 'salunkhe']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'gopal bhar', 'crime patrol', 'adaalat'],
  },
  {
    id: 'gopal_bhar',
    label: 'Gopal Bhar',
    query: 'gopal bhar bangla cartoon new episode',
    keywords: ['gopal bhar', 'গোপাল ভাঁড়', 'গোপাল ভাড়', 'gopal var'],
    requiredGroups: [['gopal bhar', 'gopal var', 'গোপাল ভাঁড়', 'গোপাল ভাড়', 'গোপাল']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'full movie', 'cid', 'crime patrol'],
    isKidsSafe: true,
  },
  {
    id: 'adaalat',
    label: 'Adaalat',
    query: 'adaalat full episode kd pathak sony',
    keywords: ['adaalat', 'adalat', 'kd pathak', 'ronit roy'],
    requiredGroups: [['adaalat', 'adalat', 'kd pathak', 'k.d. pathak', 'ronit roy']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'gopal bhar', 'cid'],
  },
  {
    id: 'crime_patrol',
    label: 'Crime Patrol',
    query: 'crime patrol full episode sony hindi',
    keywords: ['crime patrol', 'satark', 'dastak', 'anup soni'],
    requiredGroups: [['crime patrol', 'crimepatrol', 'satark', 'anup soni']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'gopal bhar', 'cid', 'adaalat'],
  },
  {
    id: 'cartoon_zone',
    label: 'Cartoon Zone',
    query: 'bangla hindi cartoon kids full episode',
    keywords: ['cartoon', 'কার্টুন', 'motu', 'patlu', 'doraemon', 'tom and jerry', 'oggy', 'chhota bheem', 'rupkotha', 'thakurmar jhuli'],
    requiredGroups: [['cartoon', 'কার্টুন', 'motu patlu', 'doraemon', 'tom and jerry', 'oggy', 'chhota bheem', 'shinchan', 'thakurmar jhuli', 'animation', 'kids']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'crime patrol', 'cid', '18+', 'horror movie'],
    isKidsSafe: true,
  },
  {
    id: 'b_praak',
    label: 'B Praak (B Parak)',
    query: 'B Praak hit songs official music video jukebox',
    keywords: ['b praak', 'bpraak', 'b parak', 'bparak', 'বি প্রাক', 'বি পারাক', 'filhall', 'mann bharryaa', 'teri mitti', 'ranjha', 'pachtaoge', 'qismat', 'jaani'],
    requiredGroups: [['b praak', 'bpraak', 'b parak', 'bparak', 'বি প্রাক', 'বি পারাক', 'filhall', 'mann bharryaa', 'teri mitti', 'pachtaoge', 'qismat', 'ranjha', 'saari duniya jalaa denge']],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'dua mahfil', 'cartoon', 'gopal bhar', 'cid', 'crime patrol'],
  },
  {
    id: 'old_is_gold',
    label: 'Old Is Gold',
    query: 'old is gold classic hindi bangla evergreen song',
    keywords: ['old', 'classic', '90s', '80s', '70s', 'retro', 'evergreen', 'kishore', 'lata', 'rafi', 'kumar sanu', 'alka', 'udit'],
    requiredGroups: [
      ['old', 'classic', '90s', '80s', '70s', 'retro', 'evergreen', 'kishore', 'lata', 'rafi', 'kumar sanu', 'alka', 'udit', 'golden', 'purano', 'পুরনো'],
      ['song', 'songs', 'gaan', 'গান', 'music', 'jukebox', 'hits', 'melody'],
    ],
    excludeKeywords: ['natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'cid', 'crime patrol'],
  },
  {
    id: 'hindi_song',
    label: 'Hindi Song',
    query: 'bollywood hit hindi songs 2025 arijit singh',
    keywords: ['hindi', 'bollywood', 'song', 'songs', 'music', 'arijit', 'jukebox', 'lyrical'],
    requiredGroups: [
      ['song', 'songs', 'music', 'jukebox', 'lyrical', 'audio', 'gaana', 'gana', 'mashup', 'unplugged'],
      ['hindi', 'bollywood', 'arijit', 'shreya', 'jubin', 'atif', 'neha', 't-series', 'sony music india', 'zee music'],
    ],
    excludeKeywords: ['full movie', 'natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'cid', 'crime patrol'],
  },
  {
    id: 'bangla_natok',
    label: 'Bangla Natok',
    query: 'bangla natok apurba afran nisho full',
    keywords: ['bangla', 'বাংলা', 'natok', 'নাটক', 'telefilm'],
    requiredGroups: [
      ['bangla', 'বাংলা', 'apurba', 'nisho', 'tawsif', 'jovan', 'mosharraf', 'niloy', 'cmv', 'eagle', 'cd choice'],
      ['natok', 'নাটক', 'telefilm', 'টেলিফিল্ম', 'drama'],
    ],
    excludeKeywords: ['full movie', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'cid', 'hindi movie', 'jukebox'],
  },
  {
    id: 'bangla_gaan',
    label: 'Bangla Gaan',
    query: 'bangla gaan new song music video',
    keywords: ['bangla', 'বাংলা', 'gaan', 'গান', 'song', 'music'],
    requiredGroups: [
      ['bangla', 'বাংলা', 'bengali', 'gaan', 'গান'],
      ['gaan', 'গান', 'song', 'songs', 'music', 'jukebox', 'lyrical', 'audio', 'folk', 'baul'],
    ],
    excludeKeywords: ['full movie', 'natok', 'নাটক', 'waz', 'ওয়াজ', 'ওয়াজ', 'cartoon', 'cid', 'crime patrol'],
  },
  {
    id: 'islamic_zone',
    label: 'ইসলামিক জোন (Islamic)',
    query: 'bangla islamic waz dua mahfil quran tilawat tafsir',
    keywords: ['islamic', 'islam', 'waz', 'ওয়াজ', 'ওয়াজ', 'dua mahfil', 'দোয়া মাহফিল', 'দোয়া মাহফিল', 'mahfil', 'মাহফিল', 'quran', 'কুরআন', 'কোরআন', 'tilawat', 'tafsir', 'তাফসীর', 'hadith', 'হাদিস', 'monajat', 'মোনাজাত'],
    requiredGroups: [['islamic', 'islam', 'ইসলামিক', 'ইসলামী', 'waz', 'ওয়াজ', 'ওয়াজ', 'mahfil', 'মাহফিল', 'dua', 'দোয়া', 'দোয়া', 'monajat', 'মোনাজাত', 'quran', 'কুরআন', 'কোরআন', 'tafsir', 'তাফসীর', 'তাফসির', 'bayan', 'বয়ান', 'বয়ান', 'hadith', 'হাদিস', 'khutbah', 'খুতবা', 'mizanur', 'azhari', 'আযহারী', 'ahmadullah', 'আহমাদুল্লাহ', 'zakir naik', 'জাকির', 'sayedee', 'সাঈদী', 'amir hamza', 'আমির হামজা', 'abu taha', 'আবু ত্বহা', 'mufti', 'মুফতি', 'maulana', 'মাওলানা', 'gojol', 'গজল', 'nasheed']],
    excludeKeywords: ['natok', 'নাটক', 'full movie', 'movie', 'মুভি', 'bollywood', 'hindi song', 'bangla gaan', 'gaan', 'গান', 'item song', 'dj remix', 'cartoon', 'কার্টুন', 'cid', 'crime patrol', 'adaalat', 'anime', 'b praak', 'trailer', 'prank', 'roast'],
    isKidsSafe: true,
    isIslamic: true,
  },
  {
    id: 'waz_mahfil',
    label: 'ওয়াজ মাহফিল (Waz)',
    query: 'bangla new waz mahfil tafsir bayan islamic lecture',
    keywords: ['waz', 'ওয়াজ', 'ওয়াজ', 'tafsir', 'তাফসীর', 'তাফসির', 'bayan', 'বয়ান', 'বয়ান', 'mahfil', 'মাহফিল', 'azhari'],
    requiredGroups: [['waz', 'waaz', 'ওয়াজ', 'ওয়াজ', 'tafsir', 'তাফসীর', 'তাফসির', 'bayan', 'বয়ান', 'বয়ান', 'khutbah', 'খুতবা', 'জলসা', 'jalsa', 'ওয়াজ মাহফিল', 'ওয়াজ মাহফিল', 'waz mahfil', 'mizanur rahman', 'azhari', 'আযহারী', 'আজহারী', 'ahmadullah', 'আহমাদুল্লাহ', 'sayedee', 'সাঈদী', 'amir hamza', 'আমির হামজা', 'abu taha', 'আবু ত্বহা', 'mufti', 'মুফতি', 'maulana', 'মাওলানা', 'allama', 'আল্লামা', 'hujur', 'হুজুর']],
    excludeKeywords: ['natok', 'নাটক', 'full movie', 'movie', 'মুভি', 'bollywood', 'item song', 'hindi song', 'bangla gaan', 'gaan', 'গান', 'music video', 'dj remix', 'cartoon', 'কার্টুন', 'gopal bhar', 'cid', 'crime patrol', 'adaalat', 'anime', 'b praak', 'trailer', '#shorts', 'prank', 'roast', 'comedy', 'tiktok', 'reels'],
    isKidsSafe: true,
    isIslamic: true,
  },
  {
    id: 'dua_mahfil',
    label: 'দোয়া মাহফিল (Dua Mahfil)',
    query: 'bangla dua mahfil monajat munajat special dua',
    keywords: ['dua', 'doa', 'দোয়া', 'দোয়া', 'monajat', 'munajat', 'মোনাজাত', 'মুনাজাত', 'dua mahfil', 'দোয়া মাহফিল', 'দোয়া মাহফিল'],
    requiredGroups: [['dua', 'doa', 'দোয়া', 'দোয়া', 'monajat', 'munajat', 'মোনাজাত', 'মুনাজাত', 'dua mahfil', 'doa mahfil', 'দোয়া মাহফিল', 'দোয়া মাহফিল', 'দোয়ার মাহফিল', 'দোয়ার মাহফিল']],
    excludeKeywords: ['natok', 'নাটক', 'full movie', 'movie', 'মুভি', 'bollywood', 'item song', 'hindi song', 'bangla gaan', 'gaan', 'গান', 'music video', 'dj remix', 'cartoon', 'কার্টুন', 'gopal bhar', 'cid', 'crime patrol', 'adaalat', 'anime', 'b praak', 'trailer', '#shorts', 'prank', 'roast', 'comedy', 'tiktok', 'reels'],
    isKidsSafe: true,
    isIslamic: true,
  },
  {
    id: 'zakir_naik',
    label: 'Dr. Zakir Naik (Bangla/Hindi)',
    query: 'dr zakir naik bangla hindi lecture qa',
    keywords: ['zakir', 'naik', 'জাকির', 'নায়েক'],
    requiredGroups: [['zakir', 'জাকির'], ['naik', 'নায়েক', 'islam', 'lecture', 'qa', 'question']],
    excludeKeywords: ['natok', 'নাটক', 'movie', 'song', 'gaan', 'গান', 'cartoon', 'cid', 'crime patrol'],
    isKidsSafe: true,
    isIslamic: true,
  },
];

export const KidsModeFilter = {
  whitelistTerms: [
    'cartoon', 'কার্টুন', 'kids', 'child', 'children', 'anime', 'gopal bhar', 'গোপাল',
    'motu patlu', 'doraemon', 'tom and jerry', 'oggy', 'chhota bheem', 'shinchan',
    'animation', 'nursery', 'rhymes', 'abc', 'phonics', 'moral story', 'fairy tale',
    'rupkotha', 'thakurmar jhuli', 'ঠাকুরমার ঝুলি', 'education', 'learning', 'science for kids',
    'nasheed', 'quran', 'waz', 'zakir naik', 'math', 'drawing', 'craft', 'toy', 'lego',
    'dua', 'doa', 'mahfil', 'tafsir', 'bayan', 'monajat', 'munajat', 'islamic', 'islam',
    'ওয়াজ', 'ওয়াজ', 'দোয়া', 'দোয়া', 'মাহফিল', 'মোনাজাত', 'মুনাজাত', 'ইসলামিক', 'ইসলামী', 'কুরআন',
    'naruto', 'one piece', 'jujutsu', 'demon slayer', 'dragon ball', 'bleach', 'manga', 'amv', 'boruto', 'solo leveling',
  ],
  prohibitedTerms: [
    '18+', '১৮+', 'nsfw', 'xxx', 'adult', 'uncensored', 'crime', 'murder', 'horror', 'blood',
    'gun', 'violence', 'thriller', 'scary', 'ghost', 'kill', 'kiss', 'romance', 'romantic',
    'bikini', 'hot scene', 'hot', 'sexy', 'sex', 'item song', 'alcohol', 'gambling', 'natok', 'নাটক', 'telefilm',
    'gossip', 'roast', 'prank', 'bollywood', 'tollywood', 'dhallywood', 'crime patrol', 'adaalat',
    'full movie', 'web series', 'dating', 'nude', 'porn', 'erotic', 'bhojpuri', 'dj remix',
  ],
  isAllowed(item: MediaItem): boolean {
    const haystack = `${item.title} ${item.channel}`.toLowerCase();
    if (isAdultOrExplicitText(haystack)) return false;
    if (this.prohibitedTerms.some((term) => containsZoneTerm(haystack, term))) return false;
    return this.whitelistTerms.some((term) => containsZoneTerm(haystack, term));
  },
};

export const IslamicModeFilter = {
  whitelistTerms: [
    'islam', 'islamic', 'quran', "qur'an", 'tilawat', 'recitation', 'surah', 'hadith', 'tafsir',
    'waz', 'waaz', 'ওয়াজ', 'ওয়াজ', 'mahfil', 'মাহফিল', 'zakir naik', 'জাকির', 'azhari', 'আযহারী', 'আজহারী',
    'mizanur', 'মিজানুর', 'ahmadullah', 'আহমাদুল্লাহ', 'amir hamza', 'আমির হামজা', 'abu taha', 'আবু ত্বহা',
    'sayedee', 'সাঈদী', 'delwar', 'দেলোয়ার', 'dua mahfil', 'doa mahfil', 'দোয়া মাহফিল', 'দোয়া মাহফিল',
    'monajat', 'munajat', 'মোনাজাত', 'মুনাজাত', 'দোয়া', 'দোয়া', 'jalsa', 'জলসা', 'khutbah', 'খুতবা',
    'mufti', 'মুফতি', 'maulana', 'মাওলানা', 'allama', 'আল্লামা', 'hujur', 'হুজুর', 'shaykh', 'sheikh',
    'menk', 'nouman ali khan', 'omar suleiman', 'nasheed', 'hamd', 'naat', 'dua', 'doa',
    'namaz', 'নামাজ', 'salah', 'ramadan', 'রমজান', 'seerah', 'sunnah', 'dawah',
    'bayan', 'বয়ান', 'বয়ান', 'তাফসীর', 'তাফসির', 'হাদিস', 'সূরা',
    'gojol', 'গজল', 'ইসলামিক', 'ইসলামী', 'ইসলাম', 'কোরআন', 'কুরআন', 'তেলাওয়াত', 'আল্লাহ', 'নবী', 'রাসূল',
  ],
  prohibitedTerms: [
    'item song', 'dance', 'dj remix', 'dj', 'club', 'party song', 'romantic song', 'sad song',
    'love song', 'bollywood song', 'hindi song', 'bangla song', 'bengali song', 'bangla gaan',
    'music video', 'video song', 'audio song', 'film song', 'movie song', 'concert', 'rap',
    'hip hop', 'edm', 'remix', 'bikini', 'hot scene', 'hot', 'kiss', 'sexy', '18+', '১৮+', 'nsfw',
    'xxx', 'porn', 'erotic', 'nude', 'adult', 'romance', 'romantic', 'glamour', 'nightclub',
    'alcohol', 'full movie', 'movie', 'মুভি', 'cinema', 'natok', 'নাটক', 'telefilm', 'drama',
    'web series', 'serial', 'bollywood', 'tollywood', 'dhallywood', 'bhojpuri', 'tiktok',
    'reels', 'roast', 'prank', 'vlog', 'dating', 'comedy', 'cartoon', 'কার্টুন', 'anime',
    'gopal bhar', 'cid', 'crime patrol', 'adaalat', 'b praak', 'arijit', 't-series',
    'zee music', 'sony music', 'gaan', 'গান', 'trailer', 'teaser',
  ],
  isAllowed(item: MediaItem): boolean {
    const haystack = `${item.title} ${item.channel}`.toLowerCase();
    if (isAdultOrExplicitText(haystack)) return false;
    if (this.prohibitedTerms.some((term) => containsZoneTerm(haystack, term))) return false;
    return this.whitelistTerms.some((term) => containsZoneTerm(haystack, term));
  },
};

const BLOCKED_18_PLUS = [
  '18+',
  '১৮+',
  'nsfw',
  'xxx',
  'uncensored',
  'adult only',
  'hot video',
  'hot scene',
  'hot romance',
  'bold scene',
  'intimate scene',
  'bed scene',
  'nude',
  'nudity',
  'porn',
  'pornography',
  'erotic',
  'sex',
  'sexy',
  'bikini',
  'lingerie',
  'topless',
  'strip',
  'stripping',
  'camgirl',
  'onlyfans',
  'xvideos',
  'pornhub',
  'xhamster',
  'xnxx',
  'hentai',
  'ecchi',
  'lewd',
  'bdsm',
  'fetish',
  'অশ্লীল',
  'হট সিন',
  'রোমান্টিক সিন',
];

export function isAdultOrExplicitText(textLower: string): boolean {
  if (!textLower.trim()) return false;
  if (BLOCKED_18_PLUS.some((t) => containsZoneTerm(textLower, t))) return true;
  if (/(?:^|[^a-z0-9])(?:18|21)\s*\+(?=$|[^a-z0-9])|\b(?:18|21)\s*plus\b/i.test(textLower)) return true;
  return false;
}

export function isAdultOrExplicitItem(item: MediaItem): boolean {
  const haystack = `${item.title || ''} ${item.channel || ''}`.toLowerCase();
  return isAdultOrExplicitText(haystack);
}

const SEARCH_STOP_WORDS = new Set([
  'the', 'and', 'for', 'with', 'from', 'new', 'full', 'hd', 'video', 'videos',
  'official', '2024', '2025', '2026', 'best', 'top', 'all', 'in', 'of', 'to', 'a', 'an',
]);

export function validateSafetySearchQuery(
  query: string,
  safety: SafetySettings,
  zoneId = 'explore',
): { allowed: boolean; isIslamic: boolean; isKidsSafe: boolean; reason?: string } {
  const effectiveZoneId = (safety.lockedCategoryId || '').trim() || zoneId;
  const zone = resolveZoneById(effectiveZoneId);
  const isIslamic = Boolean(safety.islamicMode || zone.isIslamic);
  const isKidsSafe = Boolean(safety.kidsZone || zone.isKidsSafe);
  const qLower = query.trim().toLowerCase();
  if (!qLower) {
    return { allowed: true, isIslamic, isKidsSafe };
  }

  if (safety.safe18Plus && isAdultOrExplicitText(qLower)) {
    return {
      allowed: false,
      isIslamic,
      isKidsSafe,
      reason: 'Blocked by Safe 18+ Filter: Adult or explicit search terms are not allowed.',
    };
  }

  if (isIslamic) {
    const hasIslamicSongTerm = [
      'islamic', 'ইসলামিক', 'ইসলামী', 'gojol', 'গজল', 'nasheed', 'hamd', 'naat',
      'waz', 'ওয়াজ', 'ওয়াজ', 'dua', 'দোয়া', 'দোয়া', 'quran', 'কুরআন',
    ].some((t) => containsZoneTerm(qLower, t));
    const hasGenericMusicWord = ['song', 'songs', 'music', 'gaan', 'গান'].some((t) =>
      containsZoneTerm(qLower, t),
    );
    if (
      IslamicModeFilter.prohibitedTerms.some((t) => containsZoneTerm(qLower, t)) ||
      (hasGenericMusicWord && !hasIslamicSongTerm)
    ) {
      return {
        allowed: false,
        isIslamic,
        isKidsSafe,
        reason: 'Blocked by Islamic Safety Filter: Non-Islamic entertainment, movie, music, or drama searches are not permitted.',
      };
    }
  }

  if (isKidsSafe && KidsModeFilter.prohibitedTerms.some((t) => containsZoneTerm(qLower, t))) {
    return {
      allowed: false,
      isIslamic,
      isKidsSafe,
      reason: 'Blocked by Kids Safe Filter: Mature, crime, horror, romance, or non-kids search terms are not permitted.',
    };
  }

  if (zone.id !== 'explore' && zone.excludeKeywords?.some((ex) => containsZoneTerm(qLower, ex))) {
    return {
      allowed: false,
      isIslamic,
      isKidsSafe,
      reason: `Blocked by "${zone.label}" Category Filter: That query belongs to an excluded category.`,
    };
  }

  return { allowed: true, isIslamic, isKidsSafe };
}

const OFFICIAL_CHANNEL_RE =
  /(t-series|sony music|sony pal|sony pictures|set india|sony liv|zee music|zee studios|zee tv|zeetv|zee5|colors tv|starplus|star plus|yrf|yash raj|dharma productions|red chillies|pen movies|goldmines|shemaroo|tips official|saregama|eros now|rkd studios|aditya movies|wamindiamovies|ultra movie|b4u movies|nh studioz|sun nxt|svf|hoichoi|chorki|bongo|cmv|cd choice|eagle music|g series|sangeeta|laser vision|soundtek|anupam|jaaz multimedia|eskay movies|sultan entertainment|ntv|atn bangla|channel i|somoy tv|jamuna tv|independent tv|dbc news|ekattor tv|maasranga|rtv|boishakhi|deepto tv|bongo bd|coke studio|vevo|netflix|prime video|disney|hotstar|warner bros|universal pictures|paramount)/i;

const FAKE_REUPLOAD_TITLE_RE =
  /(reaction|review|explained|recap|roast|whatsapp status|status video|fan made|concept trailer|fake|prank|making of|behind the scenes|teaser review|box office collection|public review|daily vlog|travel vlog|food vlog|\bvlog\b|\bblog\b|podcast|unboxing|gameplay)/i;

export function annotateWebItemAuthenticity(item: MediaItem): MediaItem {
  if (
    typeof item.authenticityScore === 'number' &&
    typeof item.isOfficialChannel === 'boolean' &&
    typeof item.possibleFakeMismatch === 'boolean'
  ) {
    return item;
  }
  const titleLower = String(item.title || '').toLowerCase();
  const channelLower = String(item.channel || '').toLowerCase();
  const isVerified = Boolean(item.isVerified || item.isVerifiedChannel);
  const isOfficial = isVerified || OFFICIAL_CHANNEL_RE.test(channelLower);
  const claimsFullMovie =
    /(full\s*movie|full\s*film|পূর্ণদৈর্ঘ্য\s*সিনেমা|সম্পূর্ণ\s*মুভি|ফুল\s*মুভি)/i.test(titleLower);
  const durationSec = Number(item.durationSec || 0);
  const viewsCount = Number(item.viewsCount || 0);
  const shortFakeMovie = claimsFullMovie && durationSec > 0 && durationSec < 25 * 60;
  const spamReupload = !isOfficial && FAKE_REUPLOAD_TITLE_RE.test(titleLower);
  const possibleFakeMismatch = Boolean(shortFakeMovie || (claimsFullMovie && spamReupload));

  let score = 0;
  if (isVerified) score += 60;
  if (isOfficial) score += 45;
  if (viewsCount >= 1_000_000) score += 20;
  else if (viewsCount >= 100_000) score += 12;
  else if (viewsCount >= 10_000) score += 5;
  if (claimsFullMovie && durationSec >= 60 * 60) score += 20;
  if (shortFakeMovie) score -= 90;
  if (spamReupload) score -= 35;

  return {
    ...item,
    isVerified,
    isVerifiedChannel: isVerified,
    isOfficialChannel: isOfficial,
    authorityScore: score,
    authenticityScore: score,
    possibleFakeMismatch,
  };
}

const BD_COUNTRY_SIGNAL_RE =
  /(bangladesh|bangladeshi|বাংলাদেশ|dhaka|ঢাকা|chittagong|chattogram|sylhet|rajshahi|khulna|barisal|rangpur|mymensingh|comilla|narayanganj|somoy tv|jamuna tv|independent tv|ekattor tv|dbc news|channel i|ntv|atn bangla|atn news|rtv|maasranga|boishakhi|deepto tv|bongo bd|chorki|cmv|cd choice|eagle music|g series|sangeeta|laser vision|soundtek|anupam|jaaz multimedia|coke studio bangla|bangla natok|বাংলা নাটক|bangla waz|বাংলা ওয়াজ|dhallywood|shakib khan|mosharraf karim|afran nisho|ziaul faruq apurba|tanjin tisha|mehazabien|tasnia farin|mizanur rahman azhari|ahmadullah|delwar hossain sayeedi|desh tv|ekushey tv|banglavision|channel 24|news24|kalbela|prothom alo|jugantor|ittefaq|kaler kantho|nagorik tv|gaan bangla|bangla song|বাংলা গান)/i;

const BD_EXCLUSIVE_BLEED_RE =
  /(bangladesh|bangladeshi|বাংলাদেশ|dhaka|ঢাকা|chittagong|chattogram|sylhet|rajshahi|khulna|barisal|rangpur|mymensingh|comilla|somoy tv|jamuna tv|independent tv|ekattor tv|dbc news|channel i|ntv|atn bangla|atn news|rtv|maasranga|boishakhi|deepto tv|bongo bd|chorki|cmv|cd choice|eagle music|g series|sangeeta|laser vision|soundtek|jaaz multimedia|coke studio bangla|bangla natok|বাংলা নাটক|bangla waz|বাংলা ওয়াজ|dhallywood|shakib khan|mosharraf karim|afran nisho|apurba|mehazabien|tanjin tisha|tasnia farin|mizanur rahman azhari|shaikh ahmadullah|kalbela|prothom alo|channel 24|banglavision|nagorik tv|desh tv|ekushey tv|gaan bangla|taka\b|\bbdt\b)/i;

const IN_COUNTRY_SIGNAL_RE =
  /(india|indian|भारत|हिन्दी|हिंदी|bollywood|tollywood|kollywood|sandalwood|mollywood|mumbai|delhi|bangalore|bengaluru|hyderabad|chennai|pune|ahmedabad|jaipur|lucknow|kolkata|t-series|sony music india|sony sab|sony pal|set india|sony liv|zee music|zee tv|zeetv|zee news|colors tv|starplus|star plus|yrf|yash raj|dharma productions|red chillies|pen movies|goldmines|shemaroo|tips official|saregama|eros now|aaj tak|abp news|ndtv|republic bharat|india tv|news18|times now|wion|jio cinema|jiocinema|hotstar|voot|sun tv|sun nxt|svf|hoichoi|arijit singh|b praak|neha kakkar|jubin nautiyal|shreya ghoshal|badshah|yo yo honey singh|diljit dosanjh|kapil sharma|carryminati|bb ki vines|ashish chanchlani|amit bhadana|harsh beniwal|round2hell|triggered insaan|techno gamerz|total gaming|technical guruji|dhruv rathee|khan sir|physics wallah|allen|upsc|ipl|bcci|virat kohli|rohit sharma|ms dhoni|narendra modi|hindi song|hindi movie|hindi dubbed|south indian|bhojpuri|punjabi song|tamil movie|telugu movie|marathi|gujarati|kannada|malayalam)/i;

const IN_EXCLUSIVE_BLEED_RE =
  /(india\b|indian\b|भारत|हिन्दी|हिंदी|mumbai|delhi|bengaluru|hyderabad|chennai|pune|jaipur|lucknow|t-series|sony music india|sony sab|sony pal|set india|sony liv|zee music|zee tv|zeetv|zee news|colors tv|starplus|star plus|yrf|yash raj|dharma productions|red chillies|goldmines|shemaroo|tips official|saregama|aaj tak|abp news|ndtv|republic bharat|india tv|news18|times now|jiocinema|sun tv|sun nxt|bhojpuri|marathi|gujarati|kannada|malayalam|tamil\s*movie|telugu\s*movie|kapil sharma|carryminati|bb ki vines|ashish chanchlani|triggered insaan|dhruv rathee|khan sir|physics wallah|narendra modi|lok sabha|rupee|\binr\b|bollywood|hindi\s*(?:song|movie|natok|comedy|news|dubbed|vlog|serial|status)|punjabi\s*song)/i;

const KOLKATA_IN_EXCEPTION_RE =
  /(kolkata|west bengal|tollywood|svf|hoichoi|zee bangla|star jalsha|colors bangla|abp ananda|bengali film kolkata|dev\b|jeet\b|prosenjit|anupam roy|fossils|shreya ghoshal|arijit singh|india|indian)/i;

const BENGALI_SCRIPT_RE = /[\u0980-\u09FF]/;
const DEVANAGARI_SCRIPT_RE = /[\u0900-\u097F]/;

export function matchesCrossCountryBleed(
  haystack: string,
  countryFilter: CountryFilter | undefined,
  query = '',
): boolean {
  const cf = (countryFilter || 'ALL').toUpperCase();
  if (cf !== 'IN' && cf !== 'BD') return false;
  const text = String(haystack || '');
  const q = String(query || '').trim();

  if (cf === 'IN') {
    const queryExplicitlyBd =
      q.length > 0 && (BD_EXCLUSIVE_BLEED_RE.test(q) || BENGALI_SCRIPT_RE.test(q));
    if (queryExplicitlyBd) return false;
    if (BD_EXCLUSIVE_BLEED_RE.test(text)) return true;
    if (
      BENGALI_SCRIPT_RE.test(text) &&
      !KOLKATA_IN_EXCEPTION_RE.test(text) &&
      !IN_COUNTRY_SIGNAL_RE.test(text)
    ) {
      return true;
    }
    return false;
  }

  // cf === 'BD'
  const queryExplicitlyIn =
    q.length > 0 && (IN_EXCLUSIVE_BLEED_RE.test(q) || DEVANAGARI_SCRIPT_RE.test(q));
  if (queryExplicitlyIn) return false;
  if (BD_COUNTRY_SIGNAL_RE.test(text)) return false;
  if (DEVANAGARI_SCRIPT_RE.test(text) || IN_EXCLUSIVE_BLEED_RE.test(text)) return true;
  return false;
}

export function scoreCountryRelevance(
  item: MediaItem,
  countryFilter: CountryFilter | undefined,
): number {
  const cf = (countryFilter || 'ALL').toUpperCase();
  const hay = `${item.title || ''} ${item.channel || ''}`;
  if (cf === 'IN') {
    return IN_COUNTRY_SIGNAL_RE.test(hay) || DEVANAGARI_SCRIPT_RE.test(hay) ? 28 : 0;
  }
  if (cf === 'BD') {
    return BD_COUNTRY_SIGNAL_RE.test(hay) || BENGALI_SCRIPT_RE.test(hay) ? 28 : 0;
  }
  return 0;
}

export function getCountryTrendingSuggestions(
  countryFilter: CountryFilter | undefined,
  safety?: Partial<SafetySettings>,
): string[] {
  const cf = (countryFilter || 'BD').toUpperCase();
  const isIslamic = Boolean(safety?.islamicMode);
  const isKidsSafe = Boolean(safety?.kidsZone);

  if (isIslamic) {
    if (cf === 'IN') {
      return [
        'Urdu Islamic Bayan Official',
        'Mufti Tariq Masood New Bayan',
        'Quran Tilawat Beautiful Voice',
        'Hindi Islamic Nasheed Official',
        'Naat Sharif Official India',
        'Ramadan Dua & Tafsir Urdu',
      ];
    }
    if (cf === 'BD') {
      return [
        'Mizanur Rahman Azhari New Waz',
        'Shaikh Ahmadullah New Waz',
        'বাংলা ওয়াজ ২০২৬',
        'Quran Tilawat Beautiful Voice',
        'Bangla Islamic Gojol Official',
        'Sunnah & Dua Bangla Waz',
      ];
    }
    return [
      'Quran Tilawat Beautiful Voice',
      'Mufti Menk Lecture Official',
      'Omar Suleiman Reminder',
      'Maher Zain Official Nasheed',
      'Islamic History Documentary',
      'Daily Morning Dua',
    ];
  }

  if (isKidsSafe) {
    if (cf === 'IN') {
      return [
        'Motu Patlu New Episode Hindi',
        'Chhota Bheem Full Episode',
        'Hindi Kids Cartoon Stories',
        'Panchatantra Stories in Hindi',
        'Hindi Rhymes for Kids Official',
        'Science Experiments for Kids India',
      ];
    }
    if (cf === 'BD') {
      return [
        'Meena Cartoon Bangla Full Episode',
        'Thakurmar Jhuli Bangla Cartoon',
        'Bangla Kids Rhymes ছড়া গান',
        'Bangla Rupkothar Golpo',
        'Kids Learning ABC Bangla',
        'Sisimpoor Bangla Kids Show',
      ];
    }
    return [
      'Educational Kids Cartoons Official',
      'Science Experiments for Kids',
      'Bedtime Moral Stories for Kids',
      'Learn Colors and Numbers Kids',
      'Kids Animal Documentary',
      'Space Facts for Kids',
    ];
  }

  if (cf === 'IN') {
    return [
      'Bollywood New Songs 2026 T-Series',
      'Arijit Singh Best Songs Official',
      'B Praak Latest Songs Official',
      'South Indian Hindi Dubbed Full Movie',
      'India Trending Shorts Comedy',
      'IPL & Indian Cricket Highlights',
      'Hindi Comedy Show Kapil Sharma',
      'Tech & Gadget Reviews India',
    ];
  }
  if (cf === 'BD') {
    return [
      'Bangla New Natok 2026 Official',
      'Bangla New Song 2026 Official',
      'Coke Studio Bangla Songs',
      'Bangladesh Latest News Live',
      'Bangla Full Movie Official Channel',
      'Dhaka Street Food & Travel Vlog',
      'Bangladesh Cricket Highlights',
      'Bangla Funny Shorts Video',
    ];
  }
  return [
    'Bangla New Natok 2026 Official',
    'Bollywood New Songs 2026 T-Series',
    'Bangla New Song 2026 Official',
    'South Indian Hindi Dubbed Full Movie',
    'Bangladesh & India Cricket Highlights',
    'Coke Studio Bangla & Arijit Singh Hits',
    'CID & Bangla Comedy Full Episode',
    'Bangla & Hindi Tech Reviews 2026',
  ];
}

export function passesSafetyFilter(
  item: MediaItem,
  safety: SafetySettings,
  query = '',
): boolean {
  if (safety.safe18Plus && isAdultOrExplicitItem(item)) return false;
  if (safety.kidsZone && !KidsModeFilter.isAllowed(item)) return false;
  if (safety.islamicMode && !IslamicModeFilter.isAllowed(item)) return false;
  if (safety.verifiedOnly) {
    const annotated = annotateWebItemAuthenticity(item);
    if (annotated.possibleFakeMismatch) return false;
    if (!annotated.isVerifiedChannel && !annotated.isOfficialChannel) return false;
  }
  if (
    safety.countryFilter &&
    safety.countryFilter !== 'ALL' &&
    matchesCrossCountryBleed(`${item.title || ''} ${item.channel || ''}`, safety.countryFilter, query)
  ) {
    return false;
  }
  return true;
}

export function resolveZoneById(zoneId: string): ZoneDefinition {
  const normalized = zoneId === 'b_farak' ? 'b_praak' : zoneId;
  return ZONES.find((z) => z.id === normalized) || ZONES[0];
}

export function matchesZoneCategory(
  item: MediaItem,
  zoneId: string,
  customTopicLock: string,
  safety: SafetySettings,
  query = '',
): boolean {
  if (!passesSafetyFilter(item, safety, query)) return false;
  const haystack = `${item.title} ${item.channel}`.toLowerCase();
  const lock = customTopicLock.trim().toLowerCase();
  if (lock) {
    const tokens = lock.split(/[\s,]+/).filter(Boolean);
    if (!tokens.every((tok) => containsZoneTerm(haystack, tok))) return false;
  }
  const effectiveZoneId = (safety.lockedCategoryId || '').trim() || zoneId;
  if (effectiveZoneId === 'explore') return true;
  if (effectiveZoneId === 'shorts') {
    return Boolean(
      item.isShort ||
        (item.durationSec > 0 && item.durationSec <= 75) ||
        String(item.durationText || '').toUpperCase() === 'SHORTS' ||
        containsZoneTerm(haystack, '#shorts') ||
        containsZoneTerm(haystack, '#short') ||
        containsZoneTerm(haystack, 'shorts'),
    );
  }
  const zone = resolveZoneById(effectiveZoneId);
  if (!zone || zone.id === 'explore') return true;
  if (zone.excludeKeywords?.some((ex) => containsZoneTerm(haystack, ex))) return false;
  if (zone.requiredGroups && zone.requiredGroups.length > 0) {
    return zone.requiredGroups.every((group) =>
      group.some((kw) => containsZoneTerm(haystack, kw)),
    );
  }
  if (!zone.keywords.length) return true;
  return zone.keywords.some((kw) => containsZoneTerm(haystack, kw));
}

function normalizePhoneticToken(raw: string): string {
  return raw
    .normalize('NFC')
    .toLowerCase()
    .replace(/ph/g, 'f')
    .replace(/ck/g, 'k')
    .replace(/sh/g, 's')
    .replace(/ee|ea/g, 'i')
    .replace(/oo/g, 'u')
    .replace(/([a-z])\1+/g, '$1');
}

function editDistanceWithin(a: string, b: string, maxDist: number): boolean {
  if (a === b) return true;
  if (Math.abs(a.length - b.length) > maxDist) return false;
  const m = a.length;
  const n = b.length;
  let prev = new Array<number>(n + 1);
  let curr = new Array<number>(n + 1);
  for (let j = 0; j <= n; j++) prev[j] = j;
  for (let i = 1; i <= m; i++) {
    curr[0] = i;
    let rowMin = curr[0];
    const ca = a.charCodeAt(i - 1);
    for (let j = 1; j <= n; j++) {
      const cost = ca === b.charCodeAt(j - 1) ? 0 : 1;
      const val = Math.min(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost);
      curr[j] = val;
      if (val < rowMin) rowMin = val;
    }
    if (rowMin > maxDist) return false;
    const swap = prev;
    prev = curr;
    curr = swap;
  }
  return prev[n] <= maxDist;
}

export function filterAndRankSearchResults(
  items: MediaItem[],
  query: string,
  safety: SafetySettings,
  activeZoneId = 'explore',
  customTopicLock = '',
): MediaItem[] {
  const effectiveZoneId = (safety.lockedCategoryId || '').trim() || activeZoneId;
  const annotatedItems = items.map((it) => annotateWebItemAuthenticity(it));
  const categoryScoped = annotatedItems.filter((it) =>
    matchesZoneCategory(it, effectiveZoneId, customTopicLock, safety, query),
  );
  const rawTokens = query
    .trim()
    .toLowerCase()
    .split(/[\s,.\-_/|]+/)
    .filter((t) => t.length >= 2);
  const meaningful = rawTokens.filter((t) => !SEARCH_STOP_WORDS.has(t));
  const tokens = meaningful.length > 0 ? meaningful : rawTokens;
  if (!tokens.length || !categoryScoped.length) {
    return [...categoryScoped].sort((a, b) => {
      const aScore = (a.authenticityScore ?? 0) + scoreCountryRelevance(a, safety.countryFilter);
      const bScore = (b.authenticityScore ?? 0) + scoreCountryRelevance(b, safety.countryFilter);
      return bScore - aScore;
    });
  }

  const fullPhrase = query.trim().toLowerCase();
  const scored = categoryScoped.map((item, origIdx) => {
    const titleLower = item.title.toLowerCase();
    const channelLower = item.channel.toLowerCase();
    const combined = `${titleLower} ${channelLower}`;
    const combinedWords = combined.split(/[\s,.\-_/|()[\]!?]+/).filter((w) => w.length >= 2);
    const phoneticWords = combinedWords.map((w) => normalizePhoneticToken(w));
    let matchedTokens = 0;
    let score = 0;
    const phraseHit = fullPhrase.length >= 3 && titleLower.includes(fullPhrase);
    if (phraseHit) {
      score += 120;
    }
    for (const tok of tokens) {
      if (titleLower.includes(tok)) {
        matchedTokens++;
        score += 30;
      } else if (channelLower.includes(tok)) {
        matchedTokens++;
        score += 18;
      } else if (tok.length >= 4 && combined.includes(tok.slice(0, tok.length - 1))) {
        matchedTokens++;
        score += 12;
      } else {
        const pTok = normalizePhoneticToken(tok);
        const maxDist = tok.length >= 7 ? 2 : tok.length >= 4 ? 1 : 0;
        const fuzzyHit =
          (pTok.length >= 3 && phoneticWords.some((pw) => pw.includes(pTok) || pTok.includes(pw))) ||
          (maxDist > 0 &&
            (combinedWords.some((w) => editDistanceWithin(tok, w, maxDist)) ||
              phoneticWords.some((pw) => editDistanceWithin(pTok, pw, maxDist))));
        if (fuzzyHit) {
          matchedTokens++;
          score += 14;
        }
      }
    }
    // Always prioritize Verified / Official channels, active country lock, and push suspected fake uploads down
    if (item.isVerifiedChannel) score += 28;
    if (item.isOfficialChannel) score += 20;
    if (item.possibleFakeMismatch) score -= 75;
    score += scoreCountryRelevance(item, safety.countryFilter);
    return { item, matchedTokens, score, phraseHit, origIdx };
  });

  const minRequiredTokens = tokens.length >= 3 ? 2 : 1;
  const strong = scored.filter(
    (s) => s.score > 0 && (s.phraseHit || s.matchedTokens >= minRequiredTokens),
  );
  const anyMatch = scored.filter((s) => s.matchedTokens > 0);
  // Never wipe YouTube's relevance/spell-corrected results to [] when typos or Banglish/Bangla scripts differ
  const chosen = ifNonEmpty(strong, ifNonEmpty(anyMatch, scored));
  return chosen
    .sort((a, b) => (b.score !== a.score ? b.score - a.score : a.origIdx - b.origIdx))
    .map((s) => s.item);
}

const LATEST_MOVIE_NATOK_INCLUDE_RE =
  /\b(full\s*movie|new\s*movie|latest\s*movie|movie|film|cinema|natok|new\s*natok|latest\s*natok|telefilm|full\s*drama|eid\s*natok|web\s*film|hindi\s*dubbed|bangla\s*dubbed)\b|মুভি|সিনেমা|ছায়াছবি|নাটক|টেলিফিল্ম/i;
const LATEST_MOVIE_NATOK_EXCLUDE_RE =
  /\b(trailer|teaser|shorts|#shorts|reaction|review|recap|explained|story\s*explained|ending\s*explained|ringtone|status|breaking\s*news|live\s*news|waz|mahfil|vlog|vlogger|blog|blogger|daily\s*vlog|travel\s*vlog|food\s*vlog|podcast|interview|unboxing|gameplay|gaming|prank|roast|cooking|recipe)\b|ট্রেলার|টিজার|ওয়াজ|সংবাদ|ভ্লগ|ব্লগ|রিভিউ|এক্সপ্লেইনড/i;

export function isLatestMovieOrNatok(item: MediaItem): boolean {
  if (item.isShort) return false;
  if (item.source === 'YOUTUBE' && !/^[a-zA-Z0-9_-]{11}$/.test(String(item.id || ''))) return false;
  const hay = `${item.title || ''} ${item.channel || ''}`;
  if (LATEST_MOVIE_NATOK_EXCLUDE_RE.test(hay)) return false;
  if (!LATEST_MOVIE_NATOK_INCLUDE_RE.test(hay)) return false;
  return !item.durationSec || item.durationSec >= 840;
}

function ifNonEmpty<T>(primary: T[], fallback: T[]): T[] {
  return primary.length > 0 ? primary : fallback;
}

export function validateStrictHttpsEndpoint(rawUrl: string): { valid: boolean; reason?: string } {
  try {
    const parsed = new URL(rawUrl.trim());
    if (parsed.protocol !== 'https:') return { valid: false, reason: 'Endpoint must use https://' };
    const h = parsed.hostname.toLowerCase();
    if (
      !h ||
      h === 'localhost' ||
      h === '0.0.0.0' ||
      h === '::1' ||
      h.startsWith('[') ||
      h.endsWith('.local') ||
      /^127\./.test(h) ||
      /^10\./.test(h) ||
      /^192\.168\./.test(h) ||
      /^169\.254\./.test(h) ||
      /^172\.(1[6-9]|2\d|3[01])\./.test(h)
    ) {
      return { valid: false, reason: 'Private or loopback network hosts are blocked.' };
    }
    return { valid: true };
  } catch {
    return { valid: false, reason: 'Invalid URL format.' };
  }
}

export async function hashPin(pin: string): Promise<string> {
  const data = new TextEncoder().encode(`trick_a4if_pin_${pin}`);
  const digest = await crypto.subtle.digest('SHA-256', data);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}
