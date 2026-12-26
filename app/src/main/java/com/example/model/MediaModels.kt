package com.example.model

enum class ThemeMode(val label: String) {
    OLED("OLED"),
    AMOLED("AMOLED"),
    CINEMA("Cinema")
}

enum class DownloadDestination(val label: String) {
    OFFLINE_APP("Offline App"),
    GALLERY_FILES("Gallery / Files")
}

enum class DownloadQuality(val label: String, val maxHeight: Int) {
    AUTO("Best HD", 1080),
    HD_720("720p HD", 720),
    SD_360("360p Fast", 360)
}

enum class FaceBlurMode(val label: String) {
    OFF("Blur Off"),
    WOMEN_FACES("Women Blur"),
    MEN_FACES("Men Blur"),
    ALL_FACES("All Faces Blur"),
    FULL_BLUR("Full Blur");

    /** True only when female face masking is explicitly active (WOMEN_FACES or ALL_FACES). */
    val isWomenBlurEnabled: Boolean
        get() = this == WOMEN_FACES || this == ALL_FACES

    /** True only when male face masking is explicitly active (MEN_FACES or ALL_FACES). */
    val isMenBlurEnabled: Boolean
        get() = this == MEN_FACES || this == ALL_FACES

    /** Strictly true ONLY for explicit FULL_BLUR mode; guaranteed false whenever targeted gender face blur is active. */
    val isFullFrameBlurEnabled: Boolean
        get() = this == FULL_BLUR && !isWomenBlurEnabled && !isMenBlurEnabled

    val blurWomen: Boolean
        get() = isWomenBlurEnabled

    val blurMen: Boolean
        get() = isMenBlurEnabled

    val needsFaceDetection: Boolean
        get() = isWomenBlurEnabled || isMenBlurEnabled

    companion object {
        fun fromGenderToggles(blurWomen: Boolean, blurMen: Boolean): FaceBlurMode =
            fromGenderTogglesStrict(isWomenBlurEnabled = blurWomen, isMenBlurEnabled = blurMen)

        fun fromGenderTogglesStrict(
            isWomenBlurEnabled: Boolean,
            isMenBlurEnabled: Boolean
        ): FaceBlurMode = when {
            isWomenBlurEnabled && isMenBlurEnabled -> ALL_FACES
            isWomenBlurEnabled -> WOMEN_FACES
            isMenBlurEnabled -> MEN_FACES
            else -> OFF
        }
    }
}

enum class EqPreset(val label: String) {
    FLAT("Flat"),
    CINEMA("Cinema"),
    VOCAL("Vocal / Waz"),
    BASS("Bass Boost"),
    NIGHT("Night")
}

enum class AppLanguage(
    val code: String,
    val label: String,
    val nativeLabel: String,
    val bcp47: String,
    val isRtl: Boolean = false
) {
    EN("en", "English", "English", "en-US", false),
    BN("bn", "Bangla", "বাংলা", "bn-BD", false),
    HI("hi", "Hindi", "हिन्दी", "hi-IN", false),
    UR("ur", "Urdu", "اردو", "ur-PK", true);

    val aiInstruction: String
        get() = when (this) {
            EN -> "Respond naturally in clear English."
            BN -> "Respond naturally in Bengali (বাংলা) unless the user asks in another language."
            HI -> "Respond naturally in Hindi (हिन्दी) unless the user asks in another language."
            UR -> "Respond naturally in Urdu (اردو) unless the user asks in another language."
        }
}

enum class CountryFilter(
    val code: String,
    val gl: String,
    val label: String,
    val flag: String
) {
    BD("BD", "BD", "Bangladesh", "🇧🇩"),
    IN("IN", "IN", "India", "🇮🇳"),
    ALL("ALL", "BD", "All (BD+IN)", "🌍")
}

enum class DubVoiceGender(val code: String, val label: String) {
    AUTO("auto", "Auto M/F"),
    MALE("male", "Male"),
    FEMALE("female", "Female")
}

enum class AiProvider(val label: String, val defaultModel: String) {
    GEMINI("TRICK A4IF Engine (Custom Key)", "gemini-4-hydrogen"),
    CLAUDE("Anthropic Claude", "claude-3-5-sonnet-latest"),
    OPENAI("OpenAI", "gpt-4o-mini"),
    CUSTOM("Universal Custom API", "gpt-4o-mini")
}

enum class MediaSource {
    YOUTUBE,
    DIRECT_STREAM,
    OFFLINE_LOCAL
}

enum class PlaybackMode {
    MP4,
    MP3
}

enum class MainTab {
    EXPLORE,
    QUEUE,
    OFFLINE,
    AI_BOT
}

enum class DrawerTab {
    ZONES,
    PLAYLISTS,
    SAFETY,
    PLAYBACK,
    DOWNLOADS,
    SUPPORT
}

enum class DurationFilter(val label: String) {
    ALL("Any Length"),
    SHORT("Short (<5m)"),
    MEDIUM("Medium (5-20m)"),
    LONG("Long (>20m)")
}

enum class SearchSortOption(val label: String) {
    MOST_RELEVANT("Most Relevant"),
    LATEST_UPLOADS("Latest Uploads"),
    MOST_VIEWED("Most Viewed")
}

data class MediaItem(
    val id: String,
    val title: String,
    val channel: String,
    val thumbnailUrl: String,
    val durationSec: Long = 0L,
    val durationText: String = "",
    val viewsText: String = "",
    val viewsCount: Long = 0L,
    val uploadedTimestamp: Long = 0L,
    val source: MediaSource = MediaSource.YOUTUBE,
    val streamUrl: String? = null,
    val audioUrl: String? = null,
    val localFilePath: String? = null,
    val mimeType: String? = null,
    val startPositionMs: Long = 0L,
    val streamCandidates: List<String> = emptyList(),
    val streamUserAgents: List<String> = emptyList(),
    val isShort: Boolean = false,
    val isVerifiedChannel: Boolean = false,
    val isOfficialChannel: Boolean = false,
    val authenticityScore: Int = 0,
    val possibleFakeMismatch: Boolean = false
)

data class ZoneDefinition(
    val id: String,
    val label: String,
    val query: String,
    val keywords: List<String>,
    val requiredGroups: List<List<String>> = emptyList(),
    val excludeKeywords: List<String> = emptyList(),
    val isKidsSafe: Boolean = false,
    val isIslamic: Boolean = false
)

data class SponsorSegment(
    val startSec: Double,
    val endSec: Double,
    val category: String
)

data class BackgroundPlaybackState(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val isPreparing: Boolean = false,
    val mediaId: String = "",
    val title: String = "",
    val channel: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null
)

enum class ThermalTier(val label: String) {
    NOMINAL("Nominal"),
    WARM("Warm"),
    HOT("Hot"),
    CRITICAL("Critical")
}

data class ThermalGuardSnapshot(
    val tier: ThermalTier = ThermalTier.NOMINAL,
    val batteryTempCelsius: Float? = null,
    val platformThermalStatus: Int = -1,
    val effectiveMaxHeightPx: Int = 1080,
    val recommendedFaceScanIntervalMs: Long = 200L,
    val isThrottled: Boolean = false,
    val statusLabel: String = "1080p Smooth"
)

enum class VideoQualityMode(val label: String, val maxHeightPx: Int) {
    AUTO_SMART("Auto Smart", 1080),
    P1080("1080p", 1080),
    P720("720p", 720),
    P480("480p", 480),
    P360("360p", 360)
}

data class SafetySettings(
    val safe18Plus: Boolean = true,
    val kidsZone: Boolean = false,
    val islamicMode: Boolean = false,
    val pinHash: String? = null,
    val isLocked: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.OLED,
    val sleepGuard: Boolean = false,
    val eyeWarmth: Float = 0f,
    val noiseFilter: Boolean = false,
    val eqPreset: EqPreset = EqPreset.FLAT,
    val audioBoost: Float = 1.0f,
    val hdClarity: Boolean = true,
    val smooth1080pEnabled: Boolean = true,
    val thermalGuardEnabled: Boolean = true,
    val videoFillCrop: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val abLoopA: Int? = null,
    val abLoopB: Int? = null,
    val downloadDestination: DownloadDestination = DownloadDestination.GALLERY_FILES,
    val downloadQuality: DownloadQuality = DownloadQuality.HD_720,
    val autoSponsorSkip: Boolean = false,
    val autoQueue: Boolean = true,
    val faceBlurMode: FaceBlurMode = FaceBlurMode.OFF,
    val blockShorts: Boolean = false,
    val blockFakeVideos: Boolean = true,
    val blockTrailers: Boolean = true,
    val blockRoasting: Boolean = false,
    val blockExplainClickbait: Boolean = false,
    val videoQualityMode: VideoQualityMode = VideoQualityMode.AUTO_SMART,
    val autoRecoverResolution: Boolean = true,
    val isResolutionLocked: Boolean = false,
    val bilingualCaptions: Boolean = true,
    val priorityChannels: Set<String> = emptySet(),
    val lockedCategoryId: String = "",
    val verifiedOnly: Boolean = false,
    val countryFilter: CountryFilter = CountryFilter.ALL,
    val appLanguage: AppLanguage = AppLanguage.EN,
    val dubVoiceGender: DubVoiceGender = DubVoiceGender.AUTO,
    val dubVoiceSpeed: Float = 1.0f,
    val showTopBarLogo: Boolean = true,
    val subscribedChannels: Set<String> = emptySet()
) {
    val hasPin: Boolean get() = !pinHash.isNullOrBlank()
    val hasCategoryLock: Boolean get() = lockedCategoryId.isNotBlank()
}

data class AiConfig(
    val name: String = "A4IF Assistant",
    val provider: AiProvider = AiProvider.GEMINI,
    val model: String = "gemini-4-hydrogen",
    val apiKey: String = "",
    val customEndpoint: String = "",
    val customHeadersRaw: String = "",
    val bypassFreePoolFallback: Boolean = false
)

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val candidates: List<MediaItem> = emptyList(),
    val attachmentLabel: String? = null,
    val attachmentType: String? = null,
    val providerBadge: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class DubbingLanguage(
    val label: String,
    val shortLabel: String,
    val langCode: String,
    val countryCode: String
) {
    OFF("Off", "Off", "", ""),
    BANGLA("বাংলা (Bangla)", "বাংলা", "bn", "BD"),
    HINDI("हिन्दी (Hindi)", "हिन्दी", "hi", "IN"),
    ENGLISH("English", "EN", "en", "US"),
    URDU("اردو (Urdu)", "اردو", "ur", "PK"),
    ARABIC("العربية (Arabic)", "AR", "ar", "SA"),
    SPANISH("Español", "ES", "es", "ES")
}

data class TimedCaptionCue(
    val startSec: Int,
    val endSec: Int,
    val text: String
)

data class DubbedCue(
    val startSec: Int,
    val endSec: Int,
    val dubbedText: String,
    val originalText: String = "",
    val speakerGender: String = "male"
)

data class AutoDubState(
    val language: DubbingLanguage = DubbingLanguage.OFF,
    val isLoading: Boolean = false,
    val isSyncedCaptions: Boolean = false,
    val cues: List<DubbedCue> = emptyList(),
    val muteOriginalAudio: Boolean = true,
    val showSubtitles: Boolean = true,
    val voiceEnabled: Boolean = true,
    val voiceGender: DubVoiceGender = DubVoiceGender.AUTO,
    val voiceSpeed: Float = 1.0f,
    val statusText: String? = null,
    val errorText: String? = null
)

data class VideoSummaryTimestamp(
    val timeSec: Int,
    val timeLabel: String,
    val text: String
)

data class VideoSummaryState(
    val videoId: String = "",
    val isExpanded: Boolean = false,
    val isLoading: Boolean = false,
    val overview: String = "",
    val keyTakeaways: List<String> = emptyList(),
    val topicTags: List<String> = emptyList(),
    val timestamps: List<VideoSummaryTimestamp> = emptyList(),
    val techSteps: List<String> = emptyList(),
    val providerLabel: String = "",
    val error: String? = null
)

enum class MovieVerifyVerdict {
    UNKNOWN,
    VERIFIED_REAL,
    NON_VERIFIED_FAKE
}

data class ViewerComment(
    val author: String,
    val text: String,
    val likesText: String = "",
    val publishedText: String = "",
    val flagsFake: Boolean = false,
    val flagsReal: Boolean = false
)

enum class ChannelTrustStatus {
    TRUSTED_OFFICIAL,
    NEUTRAL,
    SUSPICIOUS,
    FAKE_UPLOADER_CHANNEL
}

enum class CommunityFakeReasonCode {
    HERO_THUMBNAIL_MISMATCH,
    DIFFERENT_MOVIE_INSIDE,
    OLD_REUPLOAD,
    CUT_OR_FAKE_CLIP,
    CLICKBAIT_TITLE
}

data class ChannelReputation(
    val channelName: String,
    val channelId: String = "",
    val status: ChannelTrustStatus = ChannelTrustStatus.NEUTRAL,
    val label: String = "",
    val fakeUploadCount: Int = 0,
    val verifiedUploadCount: Int = 0,
    val inspectedVideoCount: Int = 0,
    val communityReportCount: Int = 0,
    val reasons: List<String> = emptyList(),
    val auditedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L
)

data class MovieVerificationState(
    val videoId: String = "",
    val isExpanded: Boolean = false,
    val isLoading: Boolean = false,
    val verdict: MovieVerifyVerdict = MovieVerifyVerdict.UNKNOWN,
    val detectedRealTitle: String = "",
    val uploadedTitle: String = "",
    val fakeTitleDetected: Boolean = false,
    val thumbnailVsVideoMismatch: Boolean = false,
    val heroMismatchDetected: Boolean = false,
    val isNonMovieBlogOrVlog: Boolean = false,
    val inVideoFramesChecked: Int = 0,
    val videoCategory: String = "",
    val channelId: String = "",
    val channelReputation: ChannelReputation? = null,
    val verifiedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val thumbnailMatchSummary: String = "",
    val commentSummary: String = "",
    val webCrossCheckSummary: String = "",
    val confidencePercent: Int = 0,
    val fakeCommentCount: Int = 0,
    val realCommentCount: Int = 0,
    val comments: List<ViewerComment> = emptyList(),
    val communityFakeReports: Int = 0,
    val communityFlagged: Boolean = false,
    val fromCloudCache: Boolean = false,
    val providerLabel: String = "",
    val error: String? = null
)

data class AppUpdateManifest(
    val appName: String = "TRICK A4IF TUBE",
    val version: String,
    val versionCode: Int,
    val releaseDate: String = "",
    val mandatory: Boolean = false,
    val releaseNotes: List<String> = emptyList(),
    val apkUrl: String? = null,
    val exeUrl: String? = null,
    val exePortableUrl: String? = null,
    val releasesPageUrl: String? = null
)

data class AppUpdateState(
    val currentVersion: String = "1.0",
    val currentVersionCode: Int = 1,
    val isChecking: Boolean = false,
    val isUpdateAvailable: Boolean = false,
    val manifest: AppUpdateManifest? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val lastCheckedAtMs: Long? = null,
    val bannerDismissed: Boolean = false
)

enum class DownloadTaskStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class DownloadQueueTask(
    val taskId: String,
    val item: MediaItem,
    val format: String,
    val qualityLabel: String = "HD 720p",
    val qualityOverride: DownloadQuality? = null,
    val destinationOverride: DownloadDestination? = null,
    val status: DownloadTaskStatus = DownloadTaskStatus.QUEUED,
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val partialFilePath: String = "",
    val resumableUrl: String = "",
    val resumableUserAgent: String = "",
    val resumableContentType: String = "",
    val statusMessage: String = "Queued…",
    val completedMedia: MediaItem? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)
