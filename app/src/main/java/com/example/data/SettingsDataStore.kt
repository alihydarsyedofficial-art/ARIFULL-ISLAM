package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.example.model.AiConfig
import com.example.model.AiProvider
import com.example.model.AppLanguage
import com.example.model.CountryFilter
import com.example.model.DownloadDestination
import com.example.model.DownloadQuality
import com.example.model.DubVoiceGender
import com.example.model.EqPreset
import com.example.model.FaceBlurMode
import com.example.model.SafetySettings
import com.example.model.ThemeMode
import com.example.model.VideoQualityMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.WeakHashMap

private val dataStoreCache = WeakHashMap<Context, DataStore<Preferences>>()

private fun Context.getOrCreateTubeDataStore(): DataStore<Preferences> {
    val appContext = applicationContext ?: this
    return synchronized(dataStoreCache) {
        dataStoreCache.getOrPut(appContext) {
            PreferenceDataStoreFactory.create(
                produceFile = { appContext.preferencesDataStoreFile("trick_a4if_tube_prefs") }
            )
        }
    }
}

class SettingsDataStore(context: Context) {

    private val dataStore: DataStore<Preferences> = context.getOrCreateTubeDataStore()

    private object Keys {
        val SAFE_18_PLUS = booleanPreferencesKey("safe_18_plus")
        val KIDS_ZONE = booleanPreferencesKey("kids_zone")
        val ISLAMIC_MODE = booleanPreferencesKey("islamic_mode")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val IS_LOCKED = booleanPreferencesKey("is_locked")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SLEEP_GUARD = booleanPreferencesKey("sleep_guard")
        val EYE_WARMTH = floatPreferencesKey("eye_warmth")
        val NOISE_FILTER = booleanPreferencesKey("noise_filter")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val AUDIO_BOOST = floatPreferencesKey("audio_boost")
        val HD_CLARITY = booleanPreferencesKey("hd_clarity")
        val SMOOTH_1080P_ENABLED = booleanPreferencesKey("smooth_1080p_enabled")
        val THERMAL_GUARD_ENABLED = booleanPreferencesKey("thermal_guard_enabled")
        val VIDEO_FILL_CROP = booleanPreferencesKey("video_fill_crop")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val AB_LOOP_A = intPreferencesKey("ab_loop_a")
        val AB_LOOP_B = intPreferencesKey("ab_loop_b")
        val DOWNLOAD_DEST = stringPreferencesKey("download_dest")
        val DOWNLOAD_QUALITY = stringPreferencesKey("download_quality")
        val AUTO_SPONSOR_SKIP = booleanPreferencesKey("auto_sponsor_skip")
        val AUTO_QUEUE = booleanPreferencesKey("auto_queue")
        val FACE_BLUR_MODE = stringPreferencesKey("face_blur_mode")
        val BLOCK_SHORTS = booleanPreferencesKey("block_shorts")
        val BLOCK_FAKE_VIDEOS = booleanPreferencesKey("block_fake_videos")
        val BLOCK_TRAILERS = booleanPreferencesKey("block_trailers")
        val BLOCK_ROASTING = booleanPreferencesKey("block_roasting")
        val BLOCK_EXPLAIN_CLICKBAIT = booleanPreferencesKey("block_explain_clickbait")
        val VIDEO_QUALITY_MODE = stringPreferencesKey("video_quality_mode")
        val AUTO_RECOVER_RESOLUTION = booleanPreferencesKey("auto_recover_resolution")
        val IS_RESOLUTION_LOCKED = booleanPreferencesKey("is_resolution_locked")
        val BILINGUAL_CAPTIONS = booleanPreferencesKey("bilingual_captions")
        val PRIORITY_CHANNELS = stringSetPreferencesKey("priority_channels")
        val LOCKED_CATEGORY_ID = stringPreferencesKey("locked_category_id")
        val VERIFIED_ONLY = booleanPreferencesKey("verified_only")
        val COUNTRY_FILTER = stringPreferencesKey("country_filter")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val DUB_VOICE_GENDER = stringPreferencesKey("dub_voice_gender")
        val DUB_VOICE_SPEED = floatPreferencesKey("dub_voice_speed")
        val SHOW_TOP_BAR_LOGO = booleanPreferencesKey("show_top_bar_logo")
        val SUBSCRIBED_CHANNELS = stringSetPreferencesKey("subscribed_channels")

        val AI_NAME = stringPreferencesKey("ai_name")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val AI_API_KEY = stringPreferencesKey("ai_api_key")
        val AI_CUSTOM_ENDPOINT = stringPreferencesKey("ai_custom_endpoint")
        val AI_CUSTOM_HEADERS = stringPreferencesKey("ai_custom_headers")
        val AI_BYPASS_FREE_FALLBACK = booleanPreferencesKey("ai_bypass_free_fallback")

        val CUSTOM_TOPIC_LOCK = stringPreferencesKey("custom_topic_lock")
        val DISMISSED_UPDATE_VERSION = stringPreferencesKey("dismissed_update_version")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
    }

    val safetySettingsFlow: Flow<SafetySettings> = dataStore.data.map { prefs ->
        SafetySettings(
            safe18Plus = prefs[Keys.SAFE_18_PLUS] ?: true,
            kidsZone = prefs[Keys.KIDS_ZONE] ?: false,
            islamicMode = prefs[Keys.ISLAMIC_MODE] ?: false,
            pinHash = prefs[Keys.PIN_HASH]?.ifBlank { null },
            isLocked = prefs[Keys.IS_LOCKED] ?: false,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.OLED,
            sleepGuard = prefs[Keys.SLEEP_GUARD] ?: false,
            eyeWarmth = prefs[Keys.EYE_WARMTH] ?: 0f,
            noiseFilter = prefs[Keys.NOISE_FILTER] ?: false,
            eqPreset = prefs[Keys.EQ_PRESET]?.let { runCatching { EqPreset.valueOf(it) }.getOrNull() }
                ?: EqPreset.FLAT,
            audioBoost = prefs[Keys.AUDIO_BOOST] ?: 1.0f,
            hdClarity = prefs[Keys.HD_CLARITY] ?: true,
            smooth1080pEnabled = prefs[Keys.SMOOTH_1080P_ENABLED] ?: true,
            thermalGuardEnabled = prefs[Keys.THERMAL_GUARD_ENABLED] ?: true,
            videoFillCrop = prefs[Keys.VIDEO_FILL_CROP] ?: false,
            playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
            abLoopA = prefs[Keys.AB_LOOP_A]?.takeIf { it >= 0 },
            abLoopB = prefs[Keys.AB_LOOP_B]?.takeIf { it >= 0 },
            downloadDestination = prefs[Keys.DOWNLOAD_DEST]?.let {
                runCatching { DownloadDestination.valueOf(it) }.getOrNull()
            } ?: DownloadDestination.GALLERY_FILES,
            downloadQuality = prefs[Keys.DOWNLOAD_QUALITY]?.let {
                runCatching { DownloadQuality.valueOf(it) }.getOrNull()
            } ?: DownloadQuality.HD_720,
            autoSponsorSkip = prefs[Keys.AUTO_SPONSOR_SKIP] ?: false,
            autoQueue = prefs[Keys.AUTO_QUEUE] ?: true,
            faceBlurMode = prefs[Keys.FACE_BLUR_MODE]?.let { raw ->
                when (raw) {
                    "FACE_ZONE" -> FaceBlurMode.ALL_FACES
                    else -> runCatching { FaceBlurMode.valueOf(raw) }.getOrNull()
                }
            } ?: FaceBlurMode.OFF,
            blockShorts = prefs[Keys.BLOCK_SHORTS] ?: false,
            blockFakeVideos = prefs[Keys.BLOCK_FAKE_VIDEOS] ?: true,
            blockTrailers = prefs[Keys.BLOCK_TRAILERS] ?: true,
            blockRoasting = prefs[Keys.BLOCK_ROASTING] ?: false,
            blockExplainClickbait = prefs[Keys.BLOCK_EXPLAIN_CLICKBAIT] ?: false,
            videoQualityMode = prefs[Keys.VIDEO_QUALITY_MODE]?.let {
                runCatching { VideoQualityMode.valueOf(it) }.getOrNull()
            } ?: VideoQualityMode.AUTO_SMART,
            autoRecoverResolution = prefs[Keys.AUTO_RECOVER_RESOLUTION] ?: true,
            isResolutionLocked = prefs[Keys.IS_RESOLUTION_LOCKED] ?: false,
            bilingualCaptions = prefs[Keys.BILINGUAL_CAPTIONS] ?: true,
            priorityChannels = prefs[Keys.PRIORITY_CHANNELS] ?: emptySet(),
            lockedCategoryId = prefs[Keys.LOCKED_CATEGORY_ID] ?: "",
            verifiedOnly = prefs[Keys.VERIFIED_ONLY] ?: false,
            countryFilter = prefs[Keys.COUNTRY_FILTER]?.let {
                runCatching { CountryFilter.valueOf(it) }.getOrNull()
            } ?: CountryFilter.ALL,
            appLanguage = prefs[Keys.APP_LANGUAGE]?.let {
                runCatching { AppLanguage.valueOf(it) }.getOrNull()
            } ?: AppLanguage.EN,
            dubVoiceGender = prefs[Keys.DUB_VOICE_GENDER]?.let {
                runCatching { DubVoiceGender.valueOf(it) }.getOrNull()
            } ?: DubVoiceGender.AUTO,
            dubVoiceSpeed = (prefs[Keys.DUB_VOICE_SPEED] ?: 1.0f).takeIf { it.isFinite() }?.coerceIn(0.5f, 2.0f) ?: 1.0f,
            showTopBarLogo = prefs[Keys.SHOW_TOP_BAR_LOGO] ?: true,
            subscribedChannels = prefs[Keys.SUBSCRIBED_CHANNELS] ?: emptySet()
        )
    }

    val aiConfigFlow: Flow<AiConfig> = dataStore.data.map { prefs ->
        val rawModel = prefs[Keys.AI_MODEL]?.trim().orEmpty()
        val normalizedModel = when {
            rawModel.isBlank() -> "gemini-4-hydrogen"
            Regex("^gemini-(?:1\\.5|2\\.0|2\\.5)-flash-lite$", RegexOption.IGNORE_CASE).matches(rawModel) ->
                "gemini-3.5-flash-lite"
            Regex("^gemini-(?:1\\.5|2\\.0|2\\.5)-flash$", RegexOption.IGNORE_CASE).matches(rawModel) ->
                "gemini-4-hydrogen"
            Regex("^gemini-(?:1\\.5|2\\.0|2\\.5)-pro$", RegexOption.IGNORE_CASE).matches(rawModel) ->
                "gemini-3.8-flash"
            else -> rawModel
        }
        AiConfig(
            name = prefs[Keys.AI_NAME] ?: "A4IF Assistant",
            provider = prefs[Keys.AI_PROVIDER]?.let { runCatching { AiProvider.valueOf(it) }.getOrNull() }
                ?: AiProvider.GEMINI,
            model = normalizedModel,
            apiKey = prefs[Keys.AI_API_KEY] ?: "",
            customEndpoint = prefs[Keys.AI_CUSTOM_ENDPOINT] ?: "",
            customHeadersRaw = prefs[Keys.AI_CUSTOM_HEADERS] ?: "",
            bypassFreePoolFallback = prefs[Keys.AI_BYPASS_FREE_FALLBACK] ?: false
        )
    }

    val customTopicLockFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[Keys.CUSTOM_TOPIC_LOCK] ?: ""
    }

    val dismissedUpdateVersionFlow: Flow<String?> = dataStore.data.map { prefs ->
        prefs[Keys.DISMISSED_UPDATE_VERSION]?.ifBlank { null }
    }

    val lastUpdateCheckMsFlow: Flow<Long?> = dataStore.data.map { prefs ->
        prefs[Keys.LAST_UPDATE_CHECK_MS]?.takeIf { it > 0L }
    }

    suspend fun saveSafetySettings(settings: SafetySettings) {
        dataStore.edit { prefs ->
            prefs[Keys.SAFE_18_PLUS] = settings.safe18Plus
            prefs[Keys.KIDS_ZONE] = settings.kidsZone
            prefs[Keys.ISLAMIC_MODE] = settings.islamicMode
            prefs[Keys.PIN_HASH] = settings.pinHash ?: ""
            prefs[Keys.IS_LOCKED] = settings.isLocked
            prefs[Keys.THEME_MODE] = settings.themeMode.name
            prefs[Keys.SLEEP_GUARD] = settings.sleepGuard
            prefs[Keys.EYE_WARMTH] = settings.eyeWarmth
            prefs[Keys.NOISE_FILTER] = settings.noiseFilter
            prefs[Keys.EQ_PRESET] = settings.eqPreset.name
            prefs[Keys.AUDIO_BOOST] = settings.audioBoost
            prefs[Keys.HD_CLARITY] = settings.hdClarity
            prefs[Keys.SMOOTH_1080P_ENABLED] = settings.smooth1080pEnabled
            prefs[Keys.THERMAL_GUARD_ENABLED] = settings.thermalGuardEnabled
            prefs[Keys.VIDEO_FILL_CROP] = settings.videoFillCrop
            prefs[Keys.PLAYBACK_SPEED] = settings.playbackSpeed
            prefs[Keys.AB_LOOP_A] = settings.abLoopA ?: -1
            prefs[Keys.AB_LOOP_B] = settings.abLoopB ?: -1
            prefs[Keys.DOWNLOAD_DEST] = settings.downloadDestination.name
            prefs[Keys.DOWNLOAD_QUALITY] = settings.downloadQuality.name
            prefs[Keys.AUTO_SPONSOR_SKIP] = settings.autoSponsorSkip
            prefs[Keys.AUTO_QUEUE] = settings.autoQueue
            prefs[Keys.FACE_BLUR_MODE] = settings.faceBlurMode.name
            prefs[Keys.BLOCK_SHORTS] = settings.blockShorts
            prefs[Keys.BLOCK_FAKE_VIDEOS] = settings.blockFakeVideos
            prefs[Keys.BLOCK_TRAILERS] = settings.blockTrailers
            prefs[Keys.BLOCK_ROASTING] = settings.blockRoasting
            prefs[Keys.BLOCK_EXPLAIN_CLICKBAIT] = settings.blockExplainClickbait
            prefs[Keys.VIDEO_QUALITY_MODE] = settings.videoQualityMode.name
            prefs[Keys.AUTO_RECOVER_RESOLUTION] = settings.autoRecoverResolution
            prefs[Keys.IS_RESOLUTION_LOCKED] = settings.isResolutionLocked
            prefs[Keys.BILINGUAL_CAPTIONS] = settings.bilingualCaptions
            prefs[Keys.PRIORITY_CHANNELS] = settings.priorityChannels
            prefs[Keys.LOCKED_CATEGORY_ID] = settings.lockedCategoryId
            prefs[Keys.VERIFIED_ONLY] = settings.verifiedOnly
            prefs[Keys.COUNTRY_FILTER] = settings.countryFilter.name
            prefs[Keys.APP_LANGUAGE] = settings.appLanguage.name
            prefs[Keys.DUB_VOICE_GENDER] = settings.dubVoiceGender.name
            prefs[Keys.DUB_VOICE_SPEED] = settings.dubVoiceSpeed.takeIf { it.isFinite() }?.coerceIn(0.5f, 2.0f) ?: 1.0f
            prefs[Keys.SHOW_TOP_BAR_LOGO] = settings.showTopBarLogo
            prefs[Keys.SUBSCRIBED_CHANNELS] = settings.subscribedChannels
        }
    }

    suspend fun saveAiConfig(config: AiConfig) {
        dataStore.edit { prefs ->
            prefs[Keys.AI_NAME] = config.name
            prefs[Keys.AI_PROVIDER] = config.provider.name
            prefs[Keys.AI_MODEL] = config.model
            prefs[Keys.AI_API_KEY] = config.apiKey
            prefs[Keys.AI_CUSTOM_ENDPOINT] = config.customEndpoint
            prefs[Keys.AI_CUSTOM_HEADERS] = config.customHeadersRaw
            prefs[Keys.AI_BYPASS_FREE_FALLBACK] = config.bypassFreePoolFallback
        }
    }

    suspend fun saveCustomTopicLock(topic: String) {
        dataStore.edit { prefs ->
            prefs[Keys.CUSTOM_TOPIC_LOCK] = topic
        }
    }

    suspend fun saveDismissedUpdateVersion(version: String?) {
        dataStore.edit { prefs ->
            prefs[Keys.DISMISSED_UPDATE_VERSION] = version.orEmpty()
        }
    }

    suspend fun saveLastUpdateCheckMs(timestampMs: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_UPDATE_CHECK_MS] = timestampMs
        }
    }
}
