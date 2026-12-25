package com.example.util

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.model.DubbingLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "VideoDubbingSpeaker"

class VideoDubbingSpeaker(context: Context) {
    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady: Boolean = false
    private var lastLocaleVoiceKey: String = ""
    @Volatile
    private var activeUtteranceId: String? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _missingVoiceLanguage = MutableStateFlow<String?>(null)
    val missingVoiceLanguage: StateFlow<String?> = _missingVoiceLanguage.asStateFlow()

    private val femaleVoiceHints = listOf(
        "female", "woman", "sfg", "sfb", "tpf", "bng-local", "ind-local", "network",
        "heera", "kalpana", "swara", "tanishaa", "lekha", "samantha", "victoria", "zira", "aria"
    )
    private val maleVoiceHints = listOf(
        "male", "man", "sfm", "tpm", "rishi", "prabhat", "madhur", "david", "daniel", "guy", "alex", "hemant"
    )
    private val speakerPrefixRegex = Regex("^\\s*(?:\\[(?:male|female|man|woman|boy|girl)]|(?:male|female)\\s*[:\\-])\\s*", RegexOption.IGNORE_CASE)

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            isReady = (status == TextToSpeech.SUCCESS)
            if (isReady) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        if (utteranceId == null || utteranceId == activeUtteranceId) {
                            _isSpeaking.value = true
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == null || utteranceId == activeUtteranceId) {
                            _isSpeaking.value = false
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId == null || utteranceId == activeUtteranceId) {
                            _isSpeaking.value = false
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (utteranceId == null || utteranceId == activeUtteranceId) {
                            _isSpeaking.value = false
                        }
                    }

                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        if (utteranceId == null || utteranceId == activeUtteranceId) {
                            _isSpeaking.value = false
                        }
                    }
                })
            } else {
                Log.w(TAG, "TextToSpeech engine initialization failed with status=$status")
            }
        }
    }

    private fun pickGenderVoice(engine: TextToSpeech, locale: Locale, gender: String): Voice? {
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        if (voices.isEmpty()) return null
        val langCode = locale.language.lowercase()
        val matchingLang = voices.filter { voice ->
            voice.locale?.language?.lowercase() == langCode && !voice.isNetworkConnectionRequired
        }.ifEmpty {
            voices.filter { it.locale?.language?.lowercase() == langCode }
        }
        if (matchingLang.isEmpty()) return null

        val targetHints = if (gender.equals("female", ignoreCase = true)) femaleVoiceHints else maleVoiceHints
        val oppositeHints = if (gender.equals("female", ignoreCase = true)) maleVoiceHints else femaleVoiceHints

        val exactHit = matchingLang.firstOrNull { v ->
            val name = v.name.lowercase()
            targetHints.any { name.contains(it) } && oppositeHints.none { name.contains(it) }
        }
        if (exactHit != null) return exactHit

        // Deterministic voice separation when engine exposes multiple voices for the same language
        val sorted = matchingLang.sortedBy { it.name }
        return if (sorted.size >= 2) {
            if (gender.equals("female", ignoreCase = true)) sorted.last() else sorted.first()
        } else {
            sorted.firstOrNull()
        }
    }

    fun speak(
        text: String,
        language: DubbingLanguage,
        playbackSpeed: Float = 1.0f,
        dubVoiceSpeed: Float = 1.0f,
        speakerGender: String = "male"
    ) {
        val engine = tts ?: return
        val cleanText = text.replace(speakerPrefixRegex, "").trim()
        if (!isReady || cleanText.isBlank() || language == DubbingLanguage.OFF) return

        val normalizedGender = if (speakerGender.equals("female", ignoreCase = true)) "female" else "male"
        val localeVoiceKey = "${language.langCode}_${language.countryCode}_$normalizedGender"
        if (localeVoiceKey != lastLocaleVoiceKey) {
            val locale = if (language.countryCode.isNotBlank()) {
                Locale(language.langCode, language.countryCode)
            } else {
                Locale(language.langCode)
            }
            val result = engine.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                val fallbackResult = engine.setLanguage(Locale(language.langCode))
                if (fallbackResult == TextToSpeech.LANG_MISSING_DATA || fallbackResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.w(TAG, "TTS voice data missing for $localeVoiceKey, using default locale")
                    _missingVoiceLanguage.value = "${language.label} (${language.langCode})"
                } else {
                    _missingVoiceLanguage.value = null
                }
            } else {
                _missingVoiceLanguage.value = null
            }
            pickGenderVoice(engine, locale, normalizedGender)?.let { chosen ->
                runCatching { engine.voice = chosen }
            }
            lastLocaleVoiceKey = localeVoiceKey
        }

        val targetRate = computeEffectiveRate(playbackSpeed, dubVoiceSpeed, normalizedGender)
        val targetPitch = if (normalizedGender == "female") 1.15f else 0.86f
        engine.setSpeechRate(targetRate)
        engine.setPitch(targetPitch)
        val utteranceId = "dub_${System.nanoTime()}"
        activeUtteranceId = utteranceId
        _isSpeaking.value = true
        val speakStatus = engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (speakStatus != TextToSpeech.SUCCESS) {
            _isSpeaking.value = false
        }
    }

    private fun computeEffectiveRate(
        playbackSpeed: Float,
        dubVoiceSpeed: Float,
        normalizedGender: String
    ): Float {
        val baseRate = if (normalizedGender == "female") 1.05f else 0.99f
        val safePlayback = playbackSpeed.takeIf { it.isFinite() }?.coerceIn(0.5f, 2.0f) ?: 1.0f
        val safeDubSpeed = dubVoiceSpeed.takeIf { it.isFinite() }?.coerceIn(0.5f, 2.0f) ?: 1.0f
        return (safePlayback * safeDubSpeed * baseRate).coerceIn(0.5f, 2.0f)
    }

    fun updateSpeechRate(
        playbackSpeed: Float,
        dubVoiceSpeed: Float,
        speakerGender: String = "male"
    ) {
        val engine = tts ?: return
        if (!isReady) return
        val normalizedGender = if (speakerGender.equals("female", ignoreCase = true)) "female" else "male"
        runCatching { engine.setSpeechRate(computeEffectiveRate(playbackSpeed, dubVoiceSpeed, normalizedGender)) }
    }

    fun stop() {
        activeUtteranceId = null
        _isSpeaking.value = false
        runCatching { tts?.stop() }
    }

    fun clearMissingVoiceNotice() {
        _missingVoiceLanguage.value = null
    }

    fun checkLanguageSupport(language: DubbingLanguage) {
        val engine = tts ?: return
        if (!isReady || language == DubbingLanguage.OFF) {
            _missingVoiceLanguage.value = null
            return
        }
        val locale = if (language.countryCode.isNotBlank()) {
            Locale(language.langCode, language.countryCode)
        } else {
            Locale(language.langCode)
        }
        val status = runCatching { engine.isLanguageAvailable(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        val fallbackStatus = if (status < TextToSpeech.LANG_AVAILABLE) {
            runCatching { engine.isLanguageAvailable(Locale(language.langCode)) }
                .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        } else {
            status
        }
        _missingVoiceLanguage.value = if (fallbackStatus < TextToSpeech.LANG_AVAILABLE) {
            "${language.label} (${language.langCode})"
        } else {
            null
        }
    }

    fun shutdown() {
        isReady = false
        activeUtteranceId = null
        _isSpeaking.value = false
        _missingVoiceLanguage.value = null
        runCatching {
            tts?.setOnUtteranceProgressListener(null)
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }
}
