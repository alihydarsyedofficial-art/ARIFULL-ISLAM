package com.example.util

import com.example.model.AppLanguage
import com.example.model.CountryFilter

object AppStrings {
    fun searchPlaceholder(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Search Bangla/Hindi movies, natok, waz, songs…"
        AppLanguage.BN -> "বাংলা/হিন্দি মুভি, নাটক, ওয়াজ, গান খুঁজুন…"
        AppLanguage.HI -> "बांग्ला/हिंदी मूवी, नाटक, वाज़, गाने खोजें…"
        AppLanguage.UR -> "بنگلہ/ہندی فلمیں، ڈرامے، وعظ، گانے تلاش کریں…"
    }

    fun exploreTab(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Explore"
        AppLanguage.BN -> "এক্সপ্লোর"
        AppLanguage.HI -> "एक्सप्लोर"
        AppLanguage.UR -> "ایکسپلور"
    }

    fun queueTab(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Queue"
        AppLanguage.BN -> "কিউ"
        AppLanguage.HI -> "क्यू"
        AppLanguage.UR -> "قطار"
    }

    fun offlineTab(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Offline"
        AppLanguage.BN -> "অফলাইন"
        AppLanguage.HI -> "ऑफ़लाइन"
        AppLanguage.UR -> "آف لائن"
    }

    fun aiBotTab(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "TRICK A4IF"
        AppLanguage.BN -> "এআই বট"
        AppLanguage.HI -> "एआई बॉट"
        AppLanguage.UR -> "اے آئی بوٹ"
    }

    fun regionLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Country / Region"
        AppLanguage.BN -> "দেশ / অঞ্চল"
        AppLanguage.HI -> "देश / क्षेत्र"
        AppLanguage.UR -> "ملک / خطہ"
    }

    fun countryName(lang: AppLanguage, country: CountryFilter): String = when (country) {
        CountryFilter.BD -> when (lang) {
            AppLanguage.EN -> "Bangladesh"
            AppLanguage.BN -> "বাংলাদেশ"
            AppLanguage.HI -> "बांग्लादेश"
            AppLanguage.UR -> "بنگلہ دیش"
        }
        CountryFilter.IN -> when (lang) {
            AppLanguage.EN -> "India"
            AppLanguage.BN -> "ভারত"
            AppLanguage.HI -> "भारत"
            AppLanguage.UR -> "بھارت"
        }
        CountryFilter.ALL -> when (lang) {
            AppLanguage.EN -> "Global"
            AppLanguage.BN -> "গ্লোবাল"
            AppLanguage.HI -> "ग्लोबल"
            AppLanguage.UR -> "گلوبل"
        }
    }

    fun regionDescription(lang: AppLanguage, country: CountryFilter): String = when (country) {
        CountryFilter.BD -> when (lang) {
            AppLanguage.EN -> "Prioritize Bangladesh trending & search (gl=BD)"
            AppLanguage.BN -> "বাংলাদেশের ট্রেন্ডিং ও সার্চ আগে দেখাবে (gl=BD)"
            AppLanguage.HI -> "बांग्लादेश ट्रेंडिंग और सर्च प्राथमिकता (gl=BD)"
            AppLanguage.UR -> "بنگلہ دیش ٹرینڈنگ اور سرچ کو ترجیح (gl=BD)"
        }
        CountryFilter.IN -> when (lang) {
            AppLanguage.EN -> "Prioritize India trending & search (gl=IN)"
            AppLanguage.BN -> "ভারতের ট্রেন্ডিং ও সার্চ আগে দেখাবে (gl=IN)"
            AppLanguage.HI -> "भारत ट्रेंडिंग और सर्च प्राथमिकता (gl=IN)"
            AppLanguage.UR -> "بھارت ٹرینڈنگ اور سرچ کو ترجیح (gl=IN)"
        }
        CountryFilter.ALL -> when (lang) {
            AppLanguage.EN -> "Worldwide & international feeds (gl=US)"
            AppLanguage.BN -> "বিশ্বব্যাপী ও আন্তর্জাতিক ফিড (gl=US)"
            AppLanguage.HI -> "विश्वव्यापी और अंतर्राष्ट्रीय फ़ीड (gl=US)"
            AppLanguage.UR -> "عالمی اور بین الاقوامی فیڈز (gl=US)"
        }
    }

    fun languageLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "App Language"
        AppLanguage.BN -> "অ্যাপের ভাষা"
        AppLanguage.HI -> "ऐप भाषा"
        AppLanguage.UR -> "ایپ کی زبان"
    }

    fun verifiedOnlyLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Verified & Official Only"
        AppLanguage.BN -> "শুধু ভেরিফায়েড ও অফিসিয়াল"
        AppLanguage.HI -> "केवल वेरिफ़ाइड और ऑफिशियल"
        AppLanguage.UR -> "صرف تصدیق شدہ اور آفیشل"
    }

    fun verifiedOnlyHint(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Prioritize verified badges & official studios; hide fake re-uploads"
        AppLanguage.BN -> "ভেরিফায়েড চ্যানেল ও অফিসিয়াল স্টুডিও আগে দেখাবে; ফেক ভিডিও লুকাবে"
        AppLanguage.HI -> "वेरिफ़ाइड और ऑफिशियल चैनल प्राथमिकता; नकली री-अपलोड छिपाएं"
        AppLanguage.UR -> "تصدیق شدہ اور آفیشل چینلز کو ترجیح؛ جعلی ویڈیوز چھپائیں"
    }

    fun summarizerTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Video Summary"
        AppLanguage.BN -> "ভিডিও সারসংক্ষেপ"
        AppLanguage.HI -> "वीडियो सारांश"
        AppLanguage.UR -> "ویڈیو خلاصہ"
    }

    fun summarizeAction(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Generate Summary"
        AppLanguage.BN -> "সারসংক্ষেপ তৈরি করুন"
        AppLanguage.HI -> "सारांश बनाएं"
        AppLanguage.UR -> "خلاصہ بنائیں"
    }

    fun summarizerOverview(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Brief Overview"
        AppLanguage.BN -> "সংক্ষিপ্ত বিবরণ"
        AppLanguage.HI -> "संक्षिप्त विवरण"
        AppLanguage.UR -> "مختصر جائزہ"
    }

    fun summarizerTakeaways(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Key Takeaways"
        AppLanguage.BN -> "মূল বিষয়গুলো"
        AppLanguage.HI -> "मुख्य बातें"
        AppLanguage.UR -> "اہم نکات"
    }

    fun summarizerTimestamps(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Key Moments (tap to jump)"
        AppLanguage.BN -> "গুরুত্বপূর্ণ অংশ (ট্যাপ করে যান)"
        AppLanguage.HI -> "मुख्य पल (टैप करके जाएं)"
        AppLanguage.UR -> "اہم لمحات (ٹیپ کر کے جائیں)"
    }

    fun summarizerSteps(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Action Steps"
        AppLanguage.BN -> "ধাপে ধাপে গাইড"
        AppLanguage.HI -> "स्टेप-बाय-स्टेप गाइड"
        AppLanguage.UR -> "قدم بہ قدم رہنمائی"
    }

    fun aiGreeting(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "Hi! I'm your TRICK A4IF Assistant. Ask me anything about YouTube, Google, tech, or verify whether a movie/video is real or fake."
        AppLanguage.BN -> "হাই! আমি TRICK A4IF এআই অ্যাসিস্ট্যান্ট। ইউটিউব, গুগল বা যেকোনো প্রশ্ন করুন, অথবা কোনো মুভি/ভিডিও আসল না ফেক তা যাচাই করুন।"
        AppLanguage.HI -> "नमस्ते! मैं TRICK A4IF एआई असिस्टेंट हूं। YouTube, Google या किसी भी विषय पर पूछें, या जांचें कि कोई मूवी/वीडियो असली है या नकली।"
        AppLanguage.UR -> "سلام! میں TRICK A4IF اے آئی اسسٹنٹ ہوں۔ YouTube، Google یا کسی بھی سوال کے لیے پوچھیں یا ویڈیو کی تصدیق کریں۔"
    }

    fun promptLanguageName(lang: AppLanguage): String = when (lang) {
        AppLanguage.EN -> "English"
        AppLanguage.BN -> "Bangla (বাংলা)"
        AppLanguage.HI -> "Hindi (हिन्दी)"
        AppLanguage.UR -> "Urdu (اردو)"
    }
}
