import type { AppLanguage, CountryFilter } from '../types';

export interface LanguageOption {
  code: AppLanguage;
  label: string;
  nativeLabel: string;
  bcp47: string;
  rtl: boolean;
}

export const APP_LANGUAGES: LanguageOption[] = [
  { code: 'en', label: 'English', nativeLabel: 'English', bcp47: 'en-US', rtl: false },
  { code: 'bn', label: 'Bangla', nativeLabel: 'বাংলা', bcp47: 'bn-BD', rtl: false },
  { code: 'hi', label: 'Hindi', nativeLabel: 'हिन्दी', bcp47: 'hi-IN', rtl: false },
  { code: 'ur', label: 'Urdu', nativeLabel: 'اردو', bcp47: 'ur-PK', rtl: true },
];

export function isRtlLanguage(lang: AppLanguage): boolean {
  return lang === 'ur';
}

export function normalizeAppLanguage(raw: string | null | undefined): AppLanguage {
  const clean = String(raw || '').trim().toLowerCase();
  if (clean === 'bn' || clean === 'hi' || clean === 'ur' || clean === 'en') return clean;
  return 'en';
}

export function getCountryLabel(country: CountryFilter, lang: AppLanguage): string {
  const labels: Record<AppLanguage, Record<CountryFilter, string>> = {
    en: { ALL: 'Global', BD: 'Bangladesh', IN: 'India' },
    bn: { ALL: 'গ্লোবাল', BD: 'বাংলাদেশ', IN: 'ভারত' },
    hi: { ALL: 'ग्लोबल', BD: 'बांग्लादेश', IN: 'भारत' },
    ur: { ALL: 'گلوبل', BD: 'بنگلہ دیش', IN: 'بھارت' },
  };
  return labels[lang]?.[country] || labels.en[country];
}

export interface UiStrings {
  explore: string;
  queue: string;
  offline: string;
  searchPlaceholder: string;
  searchButton: string;
  verifiedOnly: string;
  verifiedOnlyHint: string;
  verifiedBadge: string;
  officialBadge: string;
  cautionFakeBadge: string;
  regionLabel: string;
  languageLabel: string;
  zonesTab: string;
  playlistsTab: string;
  safetyTab: string;
  aiBotTab: string;
  safe18Plus: string;
  kidsZone: string;
  islamicMode: string;
  blockShorts: string;
  contentShieldTitle: string;
  blockFakeVideos: string;
  blockTrailers: string;
  blockRoasting: string;
  blockExplainClickbait: string;
  autoRecoverQuality: string;
  lockResolution: string;
  shieldBlockedCount: string;
  autoQueue: string;
  bilingualCaptions: string;
  sleepGuard: string;
  noiseFilter: string;
  hdClarity: string;
  aiAskPlaceholder: string;
  aiSend: string;
  aiThinking: string;
  aiGreeting: string;
  dubVoiceLabel: string;
  dubVoiceAuto: string;
  dubVoiceMale: string;
  dubVoiceFemale: string;
  dubMuteOriginal: string;
  dubVoiceSpeak: string;
  dubSubtitles: string;
  dubVoiceSpeedLabel: string;
  dubVoiceSpeedReset: string;
  dubVoiceSpeedHint: string;
  summarizerTitle: string;
  summarizeButton: string;
  summarizingButton: string;
  summaryOverview: string;
  summaryTimestamps: string;
  summaryTechSteps: string;
  summaryEmptyHint: string;
  adminTrainTitle: string;
  adminTrainPlaceholder: string;
  adminTrainSave: string;
  adminTrainTest: string;
  adminTrainClear: string;
  downloadQueueTitle: string;
  downloadClearDone: string;
  downloadPause: string;
  downloadResume: string;
  downloadRetry: string;
  downloadCancel: string;
  watchHistoryTitle: string;
  watchHistoryClear: string;
  sleepTimerTitle: string;
  sleepTimerOff: string;
  sleepTimerEndOfVideo: string;
  sleepTimerExtend5m: string;
}

const TRANSLATIONS: Record<AppLanguage, UiStrings> = {
  en: {
    explore: 'Explore',
    queue: 'Queue',
    offline: 'Offline',
    searchPlaceholder: 'Search movies, songs, natok, waz, tutorials...',
    searchButton: 'Search',
    verifiedOnly: 'Verified & Official Only',
    verifiedOnlyHint: 'Prioritize verified badges, official labels, studios & filter fake uploads',
    verifiedBadge: 'Verified',
    officialBadge: 'Official',
    cautionFakeBadge: 'Verify Upload',
    regionLabel: 'Country / Region',
    languageLabel: 'Language',
    zonesTab: 'Zones',
    playlistsTab: 'Playlists',
    safetyTab: 'Safety',
    aiBotTab: 'TRICK A4IF',
    safe18Plus: 'Safe 18+ Filter',
    kidsZone: 'Kids Safe Zone',
    islamicMode: 'Islamic Mode',
    blockShorts: 'Block Shorts',
    contentShieldTitle: 'TRICK A4IF Content Shield',
    blockFakeVideos: 'Block Fake & Dummy Videos',
    blockTrailers: 'Block Trailers & Teasers',
    blockRoasting: 'Block Roasting Videos',
    blockExplainClickbait: 'AI Explain / Clickbait Block',
    autoRecoverQuality: 'Auto Recover Quality',
    lockResolution: 'Lock Resolution',
    shieldBlockedCount: 'Blocked',
    autoQueue: 'Auto-Play Next',
    bilingualCaptions: 'Bilingual Captions',
    sleepGuard: 'Sleep Guard',
    noiseFilter: 'Noise Filter',
    hdClarity: 'HD Clarity Boost',
    aiAskPlaceholder: 'Ask anything, check if a movie is real on YouTube, or search...',
    aiSend: 'Send',
    aiThinking: 'Thinking...',
    aiGreeting:
      'Hi! I am TRICK A4IF AI. Chat with me normally, ask about YouTube or Google, check if a movie/video is officially uploaded or fake, or ask me to find any video.',
    dubVoiceLabel: 'Dub Voice',
    dubVoiceAuto: 'Auto M/F',
    dubVoiceMale: 'Male',
    dubVoiceFemale: 'Female',
    dubMuteOriginal: 'Mute Original',
    dubVoiceSpeak: 'AI Voice',
    dubSubtitles: 'Subtitles',
    dubVoiceSpeedLabel: 'Dub Voice Speed',
    dubVoiceSpeedReset: 'Reset 1.0x',
    dubVoiceSpeedHint: 'Independent of video speed • Applies to bilingual caption AI dubbing',
    summarizerTitle: 'AI Video Summarizer',
    summarizeButton: 'Summarize Video',
    summarizingButton: 'Analyzing Captions...',
    summaryOverview: 'Overall Summary',
    summaryTimestamps: 'Timestamp Breakdown (Tap to Jump)',
    summaryTechSteps: 'Step-by-Step Build / Key Guide',
    summaryEmptyHint:
      'Tap Summarize Video to extract real captions, clickable timestamps, and step-by-step tech takeaways.',
    adminTrainTitle: 'Train TRICK A4IF AI',
    adminTrainPlaceholder:
      'Enter custom brand rules, app shortcuts, support answers, and preferred reply style for TRICK A4IF AI...',
    adminTrainSave: 'Save Training',
    adminTrainTest: 'Test Trained AI',
    adminTrainClear: 'Clear',
    downloadQueueTitle: 'Download Queue',
    downloadClearDone: 'Clear Done',
    downloadPause: 'Pause',
    downloadResume: 'Resume',
    downloadRetry: 'Retry',
    downloadCancel: 'Cancel',
    watchHistoryTitle: 'Watch History',
    watchHistoryClear: 'Clear History',
    sleepTimerTitle: 'Sleep Timer',
    sleepTimerOff: 'Off',
    sleepTimerEndOfVideo: 'End of Video',
    sleepTimerExtend5m: '+5 min',
  },
  bn: {
    explore: 'এক্সপ্লোর',
    queue: 'কিউ',
    offline: 'অফলাইন',
    searchPlaceholder: 'মুভি, গান, নাটক, ওয়াজ বা টিউটোরিয়াল খুঁজুন...',
    searchButton: 'খুঁজুন',
    verifiedOnly: 'শুধু ভেরিফাইড ও অফিসিয়াল',
    verifiedOnlyHint: 'ভেরিফাইড চ্যানেল, অফিসিয়াল স্টুডিও আগে দেখাবে ও ফেক ভিডিও ফিল্টার করবে',
    verifiedBadge: 'ভেরিফাইড',
    officialBadge: 'অফিসিয়াল',
    cautionFakeBadge: 'যাচাই করুন',
    regionLabel: 'দেশ / ফিড',
    languageLabel: 'ভাষা',
    zonesTab: 'জোন',
    playlistsTab: 'প্লেলিস্ট',
    safetyTab: 'সেফটি',
    aiBotTab: 'AI বট',
    safe18Plus: '১৮+ সেফ ফিল্টার',
    kidsZone: 'কিডস সেফ জোন',
    islamicMode: 'ইসলামিক মোড',
    blockShorts: 'শর্টস ব্লক',
    contentShieldTitle: 'TRICK A4IF কন্টেন্ট শিল্ড',
    blockFakeVideos: 'ফেক ও ডামি ভিডিও ব্লক',
    blockTrailers: 'ট্রেলার ও টিজার অফ',
    blockRoasting: 'রোস্টিং ভিডিও ব্লক',
    blockExplainClickbait: 'AI এক্সপ্লেইন ও ভংচং ব্লক',
    autoRecoverQuality: 'অটো রেজোলিউশন আপগ্রেড',
    lockResolution: 'রেজোলিউশন লক',
    shieldBlockedCount: 'ব্লক হয়েছে',
    autoQueue: 'অটো নেক্সট',
    bilingualCaptions: 'দ্বিভাষিক সাবটাইটেল',
    sleepGuard: 'স্লিপ গার্ড',
    noiseFilter: 'নয়েজ ফিল্টার',
    hdClarity: 'HD ক্লিয়ারিটি',
    aiAskPlaceholder: 'স্বাভাবিকভাবে কথা বলুন, মুভি আসল কি না যাচাই করুন বা ভিডিও খুঁজুন...',
    aiSend: 'পাঠান',
    aiThinking: 'ভাবছে...',
    aiGreeting:
      'হাই! আমি TRICK A4IF AI। সাধারণভাবে কথা বলুন, ইউটিউব বা গুগল নিয়ে প্রশ্ন করুন, কোনো মুভি/ভিডিও আসল নাকি ফেক তা যাচাই করুন, অথবা ভিডিও খুঁজতে বলুন।',
    dubVoiceLabel: 'ডাবিং ভয়েস',
    dubVoiceAuto: 'অটো (ছেলে/মেয়ে)',
    dubVoiceMale: 'ছেলে ভয়েস',
    dubVoiceFemale: 'মেয়ে ভয়েস',
    dubMuteOriginal: 'আসল সাউন্ড মিউট',
    dubVoiceSpeak: 'AI ভয়েস',
    dubSubtitles: 'সাবটাইটেল',
    dubVoiceSpeedLabel: 'ডাবিং ভয়েস স্পিড',
    dubVoiceSpeedReset: 'রিসেট 1.0x',
    dubVoiceSpeedHint: 'ভিডিওর গতি থেকে আলাদা • দ্বিভাষিক ক্যাপশন ও AI ডাবিংয়ে প্রযোজ্য',
    summarizerTitle: 'AI ভিডিও সামারাইজার',
    summarizeButton: 'ভিডিও সামারি করুন',
    summarizingButton: 'ক্যাপশন বিশ্লেষণ হচ্ছে...',
    summaryOverview: 'মূল সারসংক্ষেপ',
    summaryTimestamps: 'টাইমস্ট্যাম্প পয়েন্ট (ট্যাপ করে যান)',
    summaryTechSteps: 'ধাপে ধাপে গাইড / যেভাবে বানানো হয়েছে',
    summaryEmptyHint:
      'ভিডিও সামারি বাটনে চাপলে আসল ক্যাপশন থেকে মূল সারাংশ, টাইমস্ট্যাম্প ও টেক স্টেপ বের হবে।',
    adminTrainTitle: 'TRICK A4IF AI ট্রেইন করুন',
    adminTrainPlaceholder:
      'TRICK A4IF AI-এর জন্য কাস্টম তথ্য, অ্যাপ গাইড, সাপোর্ট উত্তর ও বলার ধরন লিখুন...',
    adminTrainSave: 'ট্রেইনিং সেভ করুন',
    adminTrainTest: 'AI টেস্ট করুন',
    adminTrainClear: 'ক্লিয়ার',
    downloadQueueTitle: 'ডাউনলোড কিউ',
    downloadClearDone: 'সম্পন্ন মুছুন',
    downloadPause: 'বিরতি',
    downloadResume: 'চালু করুন',
    downloadRetry: 'আবার চেষ্টা',
    downloadCancel: 'বাতিল',
    watchHistoryTitle: 'দেখার ইতিহাস',
    watchHistoryClear: 'ইতিহাস মুছুন',
    sleepTimerTitle: 'স্লিপ টাইমার',
    sleepTimerOff: 'বন্ধ',
    sleepTimerEndOfVideo: 'ভিডিও শেষে',
    sleepTimerExtend5m: '+৫ মিনিট',
  },
  hi: {
    explore: 'एक्सप्लोर',
    queue: 'क्यू',
    offline: 'ऑफ़लाइन',
    searchPlaceholder: 'मूवी, गाना, नाटक, या ट्यूटोरियल खोजें...',
    searchButton: 'खोजें',
    verifiedOnly: 'केवल वेरिफाइड और ऑफिशियल',
    verifiedOnlyHint: 'वेरिफाइड चैनल और बड़े स्टूडियो पहले दिखाएं, फेक अपलोड हटाएं',
    verifiedBadge: 'वेरिफाइड',
    officialBadge: 'ऑफिशियल',
    cautionFakeBadge: 'जांचें',
    regionLabel: 'देश / फ़ीड',
    languageLabel: 'भाषा',
    zonesTab: 'ज़ोन',
    playlistsTab: 'प्लेलिस्ट',
    safetyTab: 'सेफ्टी',
    aiBotTab: 'AI बॉट',
    safe18Plus: '18+ सेफ फ़िल्टर',
    kidsZone: 'किड्स सेफ ज़ोन',
    islamicMode: 'इस्लामिक मोड',
    blockShorts: 'शॉर्ट्स ब्लॉक',
    contentShieldTitle: 'TRICK A4IF कंटेंट शील्ड',
    blockFakeVideos: 'फेक और डमी वीडियो ब्लॉक',
    blockTrailers: 'ट्रेलर और टीज़र ऑफ',
    blockRoasting: 'रोस्टिंग वीडियो ब्लॉक',
    blockExplainClickbait: 'AI एक्सप्लेन / क्लिकबेट ब्लॉक',
    autoRecoverQuality: 'ऑटो क्वालिटी अपग्रेड',
    lockResolution: 'रेज़ोल्यूशन लॉक',
    shieldBlockedCount: 'ब्लॉक हुए',
    autoQueue: 'ऑटो-प्ले नेक्स्ट',
    bilingualCaptions: 'द्विभाषी कैप्शन',
    sleepGuard: 'स्लीप गार्ड',
    noiseFilter: 'नॉइज़ फ़िल्टर',
    hdClarity: 'HD क्लैरिटी',
    aiAskPlaceholder: 'सामान्य चैट करें, मूवी असली है या फेक जांचें, या वीडियो खोजें...',
    aiSend: 'भेजें',
    aiThinking: 'सोच रहा है...',
    aiGreeting:
      'नमस्ते! मैं TRICK A4IF AI हूँ। सामान्य बातचीत करें, YouTube या Google के बारे में पूछें, कोई मूवी असली अपलोड है या फेक यह जांचें, या वीडियो खोजें।',
    dubVoiceLabel: 'डबिंग वॉइस',
    dubVoiceAuto: 'ऑटो (M/F)',
    dubVoiceMale: 'मेल वॉइस',
    dubVoiceFemale: 'फीमेल वॉइस',
    dubMuteOriginal: 'ओरिजिनल म्यूट',
    dubVoiceSpeak: 'AI वॉइस',
    dubSubtitles: 'सबटाइटल',
    dubVoiceSpeedLabel: 'डबिंग वॉइस स्पीड',
    dubVoiceSpeedReset: 'रीसेट 1.0x',
    dubVoiceSpeedHint: 'वीडियो स्पीड से अलग • द्विभाषी कैप्शन AI डबिंग पर लागू',
    summarizerTitle: 'AI वीडियो समराइज़र',
    summarizeButton: 'वीडियो सारांश बनाएं',
    summarizingButton: 'कैप्शन विश्लेषित हो रहे हैं...',
    summaryOverview: 'मुख्य सारांश',
    summaryTimestamps: 'टाइमस्टैम्प (सीधे जाने के लिए टैप करें)',
    summaryTechSteps: 'स्टेप-बाय-स्टेप गाइड / कैसे बनाया गया',
    summaryEmptyHint:
      'असली कैप्शन से सारांश, क्लिकेबल टाइमस्टैम्प और टेक स्टेप्स निकालने के लिए टैप करें।',
    adminTrainTitle: 'TRICK A4IF AI को ट्रेन करें',
    adminTrainPlaceholder:
      'TRICK A4IF AI के लिए कस्टम नियम, सपोर्ट जानकारी और जवाब देने का तरीका लिखें...',
    adminTrainSave: 'ट्रेनिंग सेव करें',
    adminTrainTest: 'AI टेस्ट करें',
    adminTrainClear: 'साफ़ करें',
    downloadQueueTitle: 'डाउनलोड क्यू',
    downloadClearDone: 'पूर्ण हटाएं',
    downloadPause: 'रोकें',
    downloadResume: 'जारी रखें',
    downloadRetry: 'पुनः प्रयास',
    downloadCancel: 'रद्द करें',
    watchHistoryTitle: 'वॉच हिस्ट्री',
    watchHistoryClear: 'हिस्ट्री साफ़ करें',
    sleepTimerTitle: 'स्लीप टाइमर',
    sleepTimerOff: 'बंद',
    sleepTimerEndOfVideo: 'वीडियो के अंत में',
    sleepTimerExtend5m: '+5 मिनट',
  },
  ur: {
    explore: 'ایکسپلور',
    queue: 'قطار',
    offline: 'آف لائن',
    searchPlaceholder: 'مووی، گانا، ڈرامہ یا ٹیوٹوریل تلاش کریں...',
    searchButton: 'تلاش',
    verifiedOnly: 'صرف ویریفائیڈ اور آفیشل',
    verifiedOnlyHint: 'ویریفائیڈ چینلز اور بڑے اسٹوڈیوز پہلے دکھائیں اور جعلی اپلوڈ ہٹائیں',
    verifiedBadge: 'ویریفائیڈ',
    officialBadge: 'آفیشل',
    cautionFakeBadge: 'تصدیق کریں',
    regionLabel: 'ملک / فیڈ',
    languageLabel: 'زبان',
    zonesTab: 'زونز',
    playlistsTab: 'پلے لسٹ',
    safetyTab: 'سیفٹی',
    aiBotTab: 'AI بوٹ',
    safe18Plus: '18+ سیف فلٹر',
    kidsZone: 'کڈز سیف زون',
    islamicMode: 'اسلامک موڈ',
    blockShorts: 'شارٹس بلاک',
    contentShieldTitle: 'TRICK A4IF کنٹینٹ شیلڈ',
    blockFakeVideos: 'جعلی اور ڈمی ویڈیوز بلاک',
    blockTrailers: 'ٹریلر اور ٹیزر آف',
    blockRoasting: 'روسٹنگ ویڈیوز بلاک',
    blockExplainClickbait: 'AI ایکسپلین / کلک بیٹ بلاک',
    autoRecoverQuality: 'آٹو کوالٹی اپ گریڈ',
    lockResolution: 'ریزولوشن لاک',
    shieldBlockedCount: 'بلاک ہوئے',
    autoQueue: 'آٹو نیکسٹ',
    bilingualCaptions: 'دو لسانی کیپشنز',
    sleepGuard: 'سلیپ گارڈ',
    noiseFilter: 'شور فلٹر',
    hdClarity: 'HD کلیرٹی',
    aiAskPlaceholder: 'عام گفتگو کریں، مووی اصلی ہے یا جعلی چیک کریں، یا ویڈیو تلاش کریں...',
    aiSend: 'بھیجیں',
    aiThinking: 'سوچ رہا ہے...',
    aiGreeting:
      'سلام! میں TRICK A4IF AI ہوں۔ مجھ سے عام بات کریں، یوٹیوب یا گوگل کے بارے میں پوچھیں، چیک کریں کہ کوئی مووی اصلی ہے یا جعلی، یا ویڈیو تلاش کریں۔',
    dubVoiceLabel: 'ڈبنگ آواز',
    dubVoiceAuto: 'آٹو (مرد/عورت)',
    dubVoiceMale: 'مردانہ آواز',
    dubVoiceFemale: 'زنانہ آواز',
    dubMuteOriginal: 'اصل آواز بند',
    dubVoiceSpeak: 'AI آواز',
    dubSubtitles: 'سب ٹائٹلز',
    dubVoiceSpeedLabel: 'ڈبنگ آواز کی رفتار',
    dubVoiceSpeedReset: 'ری سیٹ 1.0x',
    dubVoiceSpeedHint: 'ویڈیو کی رفتار سے الگ • دو لسانی کیپشن AI ڈبنگ پر لاگو',
    summarizerTitle: 'AI ویڈیو سمرائزر',
    summarizeButton: 'ویڈیو کا خلاصہ بنائیں',
    summarizingButton: 'کیپشنز کا تجزیہ جاری ہے...',
    summaryOverview: 'مکمل خلاصہ',
    summaryTimestamps: 'ٹائم اسٹیمپ (جھٹ سے جانے کے لیے ٹیپ کریں)',
    summaryTechSteps: 'قدم بہ قدم گائیڈ / بنانے کا طریقہ',
    summaryEmptyHint:
      'اصل کیپشنز سے خلاصہ، کلک ایبل ٹائم اسٹیمپ اور ٹیک اسٹیپس کے لیے ٹیپ کریں۔',
    adminTrainTitle: 'TRICK A4IF AI کو ٹرین کریں',
    adminTrainPlaceholder:
      'TRICK A4IF AI کے لیے کسٹم معلومات، ایپ گائیڈ اور جواب دینے کا انداز لکھیں...',
    adminTrainSave: 'ٹریننگ محفوظ کریں',
    adminTrainTest: 'AI ٹیسٹ کریں',
    adminTrainClear: 'صاف کریں',
    downloadQueueTitle: 'ڈاؤن لوڈ قطار',
    downloadClearDone: 'مکمل صاف کریں',
    downloadPause: 'روکیں',
    downloadResume: 'جاری رکھیں',
    downloadRetry: 'دوبارہ کوشش',
    downloadCancel: 'منسوخ',
    watchHistoryTitle: 'واچ ہسٹری',
    watchHistoryClear: 'ہسٹری صاف کریں',
    sleepTimerTitle: 'سلیپ ٹائمر',
    sleepTimerOff: 'بند',
    sleepTimerEndOfVideo: 'ویڈیو کے آخر میں',
    sleepTimerExtend5m: '+5 منٹ',
  },
};

export function t(lang: AppLanguage, key: keyof UiStrings): string {
  return TRANSLATIONS[lang]?.[key] || TRANSLATIONS.en[key];
}

export function getLanguageNameForPrompt(lang: AppLanguage): string {
  switch (lang) {
    case 'bn':
      return 'Bangla (বাংলা)';
    case 'hi':
      return 'Hindi (हिन्दी)';
    case 'ur':
      return 'Urdu (اردو)';
    default:
      return 'English';
  }
}
