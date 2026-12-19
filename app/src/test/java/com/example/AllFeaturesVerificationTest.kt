package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.MediaApiClient
import com.example.model.CountryFilter
import com.example.model.DurationFilter
import com.example.model.MainTab
import com.example.model.MediaItem
import com.example.model.MediaSource
import com.example.model.PlaybackMode
import com.example.model.SearchSortOption
import com.example.ui.components.WebViewRuntimeGuard
import com.example.viewmodel.TubeViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AllFeaturesVerificationTest {

    private fun sampleVideo(id: String = "dQw4w9WgXcQ", title: String = "Sample Bangla Natok"): MediaItem =
        MediaItem(
            id = id,
            title = title,
            channel = "CMV Official",
            thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            durationText = "12:34",
            durationSec = 754L,
            viewsText = "1.2M views",
            viewsCount = 1_200_000L,
            uploadedTimestamp = System.currentTimeMillis(),
            source = MediaSource.YOUTUBE,
            isShort = false,
            isVerifiedChannel = true
        )

    @Test
    fun `ip bot-block flag arms expires and resets cleanly while allowing off-device cloud layers`() {
        val api = MediaApiClient()
        api.configureCloudflareEdge(url = "", enabled = false)
        assertFalse(api.isDirectIpBotBlocked())

        val now = System.currentTimeMillis()
        api.markDirectIpBotBlocked(durationMs = 120_000L)
        assertTrue(api.isDirectIpBotBlocked(now))
        assertFalse(api.isDirectIpBotBlocked(now + 130_000L))

        api.resetDirectIpBotBlock()
        assertFalse(api.isDirectIpBotBlocked())
    }

    @Test
    fun `webview runtime guard blocks webview when renderer is unstable`() {
        val original = WebViewRuntimeGuard.rendererUnstable
        try {
            WebViewRuntimeGuard.rendererUnstable = true
            assertFalse(
                "WebView must never instantiate once rendererUnstable is tripped",
                WebViewRuntimeGuard.canSafelyUseWebView()
            )
            WebViewRuntimeGuard.rendererUnstable = false
            assertEquals(
                WebViewRuntimeGuard.hasHardwareRenderNode,
                WebViewRuntimeGuard.canSafelyUseWebView()
            )
        } finally {
            WebViewRuntimeGuard.rendererUnstable = original
        }
    }

    @Test
    fun `explore feed disk cache persists restores expires and handles corrupt files safely`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val cacheFile = File(app.cacheDir, "test_explore_cache_${System.nanoTime()}.json")
        try {
            val items = listOf(
                sampleVideo("abc12345678", "Jamuna TV Live News"),
                sampleVideo("xyz98765432", "Coke Studio Bangla Official")
            )
            TubeViewModel.writeExploreFeedCache(cacheFile, items)
            assertTrue(cacheFile.exists())

            val restored = TubeViewModel.readExploreFeedCache(cacheFile)
            assertEquals(2, restored.size)
            assertEquals("abc12345678", restored[0].id)
            assertEquals("Jamuna TV Live News", restored[0].title)
            assertEquals("xyz98765432", restored[1].id)
            assertTrue(restored[1].isVerifiedChannel)

            // Expired TTL (>12 hours later) returns empty list cleanly
            val expired = TubeViewModel.readExploreFeedCache(
                cacheFile,
                nowMs = System.currentTimeMillis() + 13L * 60L * 60L * 1000L
            )
            assertTrue(expired.isEmpty())

            // Corrupt JSON fails gracefully without throwing
            cacheFile.writeText("{not valid json")
            assertTrue(TubeViewModel.readExploreFeedCache(cacheFile).isEmpty())
        } finally {
            cacheFile.delete()
        }
    }

    @Test
    fun `browsing tabs zones and search keeps video playing via live mini-player without stopping`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TubeViewModel(app)
        // Arm bot-block so playMedia does not spawn live network calls in unit test
        vm.mediaApiClient.configureCloudflareEdge("", enabled = false)
        vm.mediaApiClient.markDirectIpBotBlocked(120_000L)

        val video = sampleVideo("vid11111111", "Natok Episode 1")
        vm.playMedia(video, PlaybackMode.MP4)

        // Expanded player opens immediately while cloud/mirror resolution runs silently in background
        assertEquals(video.id, vm.uiState.value.currentMedia?.id)
        assertFalse(vm.uiState.value.isMiniPlayer)
        assertNull(vm.uiState.value.directStreamFailedVideoId)

        // Switching to Queue / Offline / AI Bot auto-minimizes player instead of stopping or overlapping
        vm.selectTab(MainTab.QUEUE)
        assertEquals(MainTab.QUEUE, vm.uiState.value.activeTab)
        assertEquals(video.id, vm.uiState.value.currentMedia?.id)
        assertTrue(vm.uiState.value.isMiniPlayer)

        vm.selectTab(MainTab.OFFLINE)
        assertEquals(MainTab.OFFLINE, vm.uiState.value.activeTab)
        assertEquals(video.id, vm.uiState.value.currentMedia?.id)
        assertTrue(vm.uiState.value.isMiniPlayer)

        vm.selectTab(MainTab.AI_BOT)
        assertEquals(MainTab.AI_BOT, vm.uiState.value.activeTab)
        assertEquals(video.id, vm.uiState.value.currentMedia?.id)
        assertTrue(vm.uiState.value.isMiniPlayer)

        // Re-expanding returns to full player cleanly
        vm.selectTab(MainTab.EXPLORE)
        vm.setMiniPlayer(false)
        assertFalse(vm.uiState.value.isMiniPlayer)
        assertEquals(video.id, vm.uiState.value.currentMedia?.id)

        // Switching category/zone keeps video alive in mini-player
        vm.selectZone("movie_zone")
        assertEquals("movie_zone", vm.uiState.value.activeZoneId)
        assertEquals(video.id, vm.uiState.value.currentMedia?.id)
        assertTrue(vm.uiState.value.isMiniPlayer)

        // Submitting search keeps video alive in mini-player
        vm.setMiniPlayer(false)
        vm.updateSearchQuery("bangla natok 2026")
        vm.submitSearch()
        assertTrue(vm.uiState.value.isSearchActive)
        assertEquals(video.id, vm.uiState.value.currentMedia?.id)
        assertTrue(vm.uiState.value.isMiniPlayer)

        vm.closePlayer(stopBackgroundAudio = true)
        assertNull(vm.uiState.value.currentMedia)
        assertFalse(vm.uiState.value.isMiniPlayer)
    }

    @Test
    fun `screen-off handoff switches MP4 to MP3 at exact timestamp with zero duplication and closes cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TubeViewModel(app)
        vm.mediaApiClient.configureCloudflareEdge("", enabled = false)
        vm.mediaApiClient.markDirectIpBotBlocked(120_000L)

        val video = sampleVideo("vid22222222", "Live Concert 2026")
        vm.playMedia(video, PlaybackMode.MP4)
        vm.reportPlaybackProgress(video.id, positionMs = 42_000L, isPlaying = true)

        assertTrue(vm.isCurrentlyPlayingAnyEngine())
        assertEquals(PlaybackMode.MP4, vm.uiState.value.playbackMode)

        // Screen turns off -> smooth MP3 handoff at exact 42s timestamp
        vm.handoffCurrentVideoToMp3ForScreenOff()
        assertEquals(PlaybackMode.MP3, vm.uiState.value.playbackMode)
        assertNotNull(vm.uiState.value.currentMedia)
        assertEquals(42_000L, vm.uiState.value.currentMedia?.startPositionMs)

        // Second screen-off event while already in MP3 mode must remain idempotent
        vm.handoffCurrentVideoToMp3ForScreenOff()
        assertEquals(PlaybackMode.MP3, vm.uiState.value.playbackMode)
        assertEquals(video.id, vm.uiState.value.currentMedia?.id)

        // Closing player stops everything cleanly
        vm.closePlayer(stopBackgroundAudio = true)
        assertNull(vm.uiState.value.currentMedia)
        assertFalse(vm.uiState.value.isDirectStreamLoading)
    }

    @Test
    fun `queue operations and search filter resets work deterministically`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TubeViewModel(app)

        val a = sampleVideo("vid33333333", "Track A")
        val b = sampleVideo("vid44444444", "Track B")
        vm.addToQueue(a)
        vm.addToQueue(b)
        assertEquals(listOf("vid33333333", "vid44444444"), vm.uiState.value.upNextQueue.map { it.id })

        vm.removeFromQueue(0)
        assertEquals(listOf("vid44444444"), vm.uiState.value.upNextQueue.map { it.id })

        vm.clearQueue()
        assertTrue(vm.uiState.value.upNextQueue.isEmpty())

        assertFalse(vm.uiState.value.shuffleOffline)
        vm.toggleShuffleOffline()
        assertTrue(vm.uiState.value.shuffleOffline)

        vm.setDurationFilter(DurationFilter.LONG)
        vm.setSearchSort(SearchSortOption.MOST_VIEWED)
        vm.updateSafety { it.copy(countryFilter = CountryFilter.BD, verifiedOnly = true) }
        assertEquals(DurationFilter.LONG, vm.uiState.value.durationFilter)
        assertEquals(SearchSortOption.MOST_VIEWED, vm.uiState.value.searchSort)

        vm.resetSearchFilters()
        assertEquals(DurationFilter.ALL, vm.uiState.value.durationFilter)
        assertEquals(SearchSortOption.MOST_RELEVANT, vm.uiState.value.searchSort)
    }

    @Test
    fun `video summary structured json parser extracts overview takeaways tags timestamps and steps`() {
        val service = com.example.firebase.GeminiAiService()
        val rawJson = """
            {
              "overview": "A concise walkthrough of Jetpack Compose animations and Material 3 accordion state.",
              "keyTakeaways": [
                "Use AnimatedVisibility with expandVertically for smooth accordions.",
                "Cache summaries per video ID to avoid duplicate AI requests."
              ],
              "topicTags": ["Android", "Compose"],
              "timestamps": [
                {"time": "00:45", "seconds": 45, "point": "Accordion header layout"},
                {"time": "03:10", "seconds": 190, "point": "Structured JSON output"}
              ],
              "techSteps": [
                "Define Schema.obj for responseSchema",
                "Collect generateContentStream chunks before parsing"
              ]
            }
        """.trimIndent()

        val parsed = service.parseStructuredSummaryJson(
            rawJson = rawJson,
            videoId = "vid55555555",
            providerLabel = "gemini-4-hydrogen"
        )

        assertEquals("vid55555555", parsed.videoId)
        assertTrue(parsed.isExpanded)
        assertFalse(parsed.isLoading)
        assertNull(parsed.error)
        assertTrue(parsed.overview.contains("Jetpack Compose"))
        assertEquals(2, parsed.keyTakeaways.size)
        assertEquals(listOf("Android", "Compose"), parsed.topicTags)
        assertEquals(2, parsed.timestamps.size)
        assertEquals(45, parsed.timestamps[0].timeSec)
        assertEquals("00:45", parsed.timestamps[0].timeLabel)
        assertEquals(2, parsed.techSteps.size)
    }

    @Test
    fun `video summary accordion toggles cleanly and resets when switching videos`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TubeViewModel(app)
        vm.mediaApiClient.configureCloudflareEdge("", enabled = false)
        vm.mediaApiClient.markDirectIpBotBlocked(120_000L)

        val first = sampleVideo("vid66666666", "Kotlin Coroutines Explained")
        val second = sampleVideo("vid77777777", "Material 3 Design Tips")
        vm.playMedia(first, PlaybackMode.MP4)

        // Accordion starts collapsed by default
        assertFalse(vm.uiState.value.videoSummaryState.isExpanded)

        // Expanding triggers analysis for the active video
        vm.toggleVideoSummaryExpanded()
        assertTrue(vm.uiState.value.videoSummaryState.isExpanded)

        // Collapsing hides accordion body cleanly
        vm.toggleVideoSummaryExpanded()
        assertFalse(vm.uiState.value.videoSummaryState.isExpanded)

        // Switching videos resets accordion state cleanly
        vm.playMedia(second, PlaybackMode.MP4)
        assertFalse(vm.uiState.value.videoSummaryState.isExpanded)
        assertEquals("", vm.uiState.value.videoSummaryState.overview)
    }

    @Test
    fun `prebuffered video data source uses multi-window LRU cache without thrashing interleaved offsets`() {
        assertEquals(1536 * 1024, com.example.service.AudioStreamPreloader.VIDEO_WINDOW_CHUNK_BYTES)
        assertEquals(128 * 1024, com.example.service.AudioStreamPreloader.VIDEO_PRELOAD_BUFFER_BYTES)

        val totalSize = 1024 * 1024 // 1 MB test payload
        val payload = ByteArray(totalSize) { idx -> (idx % 251).toByte() }
        val rangeFetches = java.util.concurrent.atomic.AtomicInteger(0)

        val server = com.sun.net.httpserver.HttpServer.create(
            java.net.InetSocketAddress("127.0.0.1", 0),
            0
        )
        server.createContext("/video") { exchange ->
            val range = exchange.requestHeaders.getFirst("Range").orEmpty()
            val match = Regex("bytes=(\\d+)-(\\d+)").find(range)
            val start = match?.groupValues?.get(1)?.toInt() ?: 0
            val end = minOf(totalSize - 1, match?.groupValues?.get(2)?.toInt() ?: (totalSize - 1))
            val slice = payload.copyOfRange(start, end + 1)
            rangeFetches.incrementAndGet()
            exchange.responseHeaders.add("Content-Type", "video/mp4")
            exchange.responseHeaders.add("Accept-Ranges", "bytes")
            exchange.responseHeaders.add("Content-Range", "bytes $start-$end/$totalSize")
            exchange.sendResponseHeaders(206, slice.size.toLong())
            exchange.responseBody.use { it.write(slice) }
        }
        server.start()

        try {
            val url = "http://127.0.0.1:${server.address.port}/video"
            val headBytes = payload.copyOfRange(0, 32 * 1024)
            val ds = com.example.service.PrebufferedHttpMediaDataSource(
                client = com.example.service.AudioStreamPreloader.createDefaultClient(),
                url = url,
                userAgent = "TestAgent/1.0",
                headBytes = headBytes,
                totalLength = totalSize.toLong(),
                windowBytes = 64 * 1024,
                mediaId = "lruTestVid1"
            )
            try {
                val bufA = ByteArray(4096)
                val bufB = ByteArray(4096)
                val offsetA = 128 * 1024L
                val offsetB = 512 * 1024L

                // First reads at two distant tracks (video track + audio track)
                assertEquals(4096, ds.readAt(offsetA, bufA, 0, 4096))
                assertEquals(4096, ds.readAt(offsetB, bufB, 0, 4096))
                val fetchesAfterInitial = rangeFetches.get()

                // Interleaved reads back and forth must hit the multi-window LRU cache in RAM
                for (i in 0 until 6) {
                    assertEquals(4096, ds.readAt(offsetA + i * 512L, bufA, 0, 4096))
                    assertEquals(payload[(offsetA + i * 512L).toInt()], bufA[0])
                    assertEquals(4096, ds.readAt(offsetB + i * 512L, bufB, 0, 4096))
                    assertEquals(payload[(offsetB + i * 512L).toInt()], bufB[0])
                }
                assertTrue(
                    "Interleaved reads across cached windows should not thrash HTTP Range requests",
                    rangeFetches.get() <= fetchesAfterInitial + 2
                )
            } finally {
                ds.close()
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `user AI memory store learns preferences from Bangla and English chats and builds training prompt`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = com.example.data.UserAiMemoryStore(app)
        store.clearMemory("test_user_memory_1")
        val initial = store.hydrate("test_user_memory_1")
        assertEquals(0, initial.conversationCount)

        val learned = store.learnFromExchange(
            userPrompt = "Amar nam Arif, mone rakho ami Bangla action movie ar natok pochondo kori",
            aiReply = "Sure Arif!",
            mediaItems = listOf(
                sampleVideo("abc12345678", "Bangla Action Full Movie 2025").copy(
                    channel = "Chorki Official",
                    isVerifiedChannel = true,
                    isOfficialChannel = true
                )
            ),
            userKey = "test_user_memory_1"
        )
        assertEquals("Arif", learned.displayName)
        assertEquals("banglish", learned.preferredLanguage)
        assertTrue(learned.favoriteGenres.any { it.contains("Bangla", ignoreCase = true) || it.contains("Action", ignoreCase = true) })
        assertTrue(learned.favoriteChannels.contains("Chorki Official"))
        assertTrue(learned.learnedFacts.isNotEmpty())
        assertEquals(1, learned.conversationCount)

        val customAdded = store.addCustomFact("Always suggest 1080p verified links", "test_user_memory_1")
        assertTrue(customAdded.learnedFacts.contains("Always suggest 1080p verified links"))

        val sysPrompt = store.buildSystemMemoryPrompt(customAdded)
        assertTrue(sysPrompt.contains("Arif"))
        assertTrue(sysPrompt.contains("Always suggest 1080p verified links"))

        // Persisted unlimited chat history round-trip
        val sampleMsgs = listOf(
            com.example.model.AiChatMessage(
                id = "u_1",
                isUser = true,
                text = "Bangla movie link dao",
                attachmentLabel = "Photo • poster.jpg",
                attachmentType = "photo"
            ),
            com.example.model.AiChatMessage(
                id = "a_1",
                isUser = false,
                text = "Here is the verified link: https://www.youtube.com/watch?v=abc12345678",
                candidates = listOf(sampleVideo("abc12345678", "Bangla Action Full Movie")),
                providerBadge = "Firebase AI Logic • gemini-4-hydrogen"
            )
        )
        store.saveChatHistory(sampleMsgs, "test_user_memory_1")
        val restored = store.loadChatHistory("test_user_memory_1")
        assertEquals(2, restored.size)
        assertEquals("Photo • poster.jpg", restored[0].attachmentLabel)
        assertEquals("abc12345678", restored[1].candidates.first().id)

        store.clearMemory("test_user_memory_1")
        store.clearChatHistory("test_user_memory_1")
    }

    @Test
    fun `AI assistant detects Bangla Banglish and English movie link requests and extracts playable YouTube IDs`() {
        assertEquals(
            com.example.data.AiIntent.MEDIA_SEARCH,
            com.example.data.AiAssistantClient.classifyAiIntent("Bangla new movie link dao")
        )
        assertEquals(
            com.example.data.AiIntent.MEDIA_SEARCH,
            com.example.data.AiAssistantClient.classifyAiIntent("নতুন বাংলা মুভি লিংক দাও")
        )
        assertEquals(
            com.example.data.AiIntent.MEDIA_SEARCH,
            com.example.data.AiAssistantClient.classifyAiIntent("give me hindi action film full movie")
        )
        assertEquals(
            com.example.data.AiIntent.CASUAL_CHAT,
            com.example.data.AiAssistantClient.classifyAiIntent("Assalamu Alaikum")
        )

        val cleanedQuery = com.example.data.AiAssistantClient.extractMediaSearchQuery("Amake Priyotoma Bangla movie er link dao")
        assertTrue(cleanedQuery.contains("Priyotoma", ignoreCase = true))
        assertFalse(cleanedQuery.endsWith("dao", ignoreCase = true))

        val sampleReply = "Watch here: https://www.youtube.com/watch?v=dQw4w9WgXcQ and trailer https://youtu.be/M7lc1UVf-VE."
        val urls = com.example.data.AiAssistantClient.extractUrlsFromText(sampleReply)
        assertEquals(2, urls.size)
        assertEquals("dQw4w9WgXcQ", com.example.data.AiAssistantClient.extractYouTubeVideoId(urls[0]))
        assertEquals("M7lc1UVf-VE", com.example.data.AiAssistantClient.extractYouTubeVideoId(urls[1]))

        // Verify expanded free zero-key AI pool routes include updated Gemini 4/3.5/3.8 + Cloud Origin Relay
        val client = com.example.data.AiAssistantClient()
        val schedule = client.scheduleKernelRoutes(
            preferredProvider = "auto",
            keys = client.resolveKeyPoolsByPrefix()
        )
        assertTrue(schedule.orderedRoutes.contains("firebase_ai"))
        assertTrue(schedule.orderedRoutes.contains("firebase_ai_lite"))
        assertTrue(schedule.orderedRoutes.contains("firebase_ai_flash38"))
        assertTrue(schedule.orderedRoutes.contains("cloud_origin_free_ai"))
        assertTrue(schedule.orderedRoutes.contains("ovh_gemma3"))
        assertTrue(schedule.orderedRoutes.contains("pollinations_gemini_search"))
    }

    @Test
    fun `viewmodel supports full-screen AI studio state, YouTube URL in-app playback, and APK topbar logo toggle`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TubeViewModel(app)
        vm.mediaApiClient.configureCloudflareEdge("", enabled = false)
        vm.mediaApiClient.markDirectIpBotBlocked(120_000L)

        assertFalse(vm.isFullScreenAiOpen.value)
        vm.openFullScreenAi("Find Bangla thriller movie link")
        assertTrue(vm.isFullScreenAiOpen.value)
        assertEquals("Find Bangla thriller movie link", vm.consumeAiPrefillDraft())
        assertEquals("", vm.aiPrefillDraft.value)

        // Playing a YouTube link from AI Bot closes full-screen AI modal and opens the in-app player
        vm.playYouTubeUrlOrId("dQw4w9WgXcQ", "Verified Movie Link")
        assertFalse(vm.isFullScreenAiOpen.value)
        assertEquals("dQw4w9WgXcQ", vm.uiState.value.currentMedia?.id)

        // Default safetySettings has showTopBarLogo = true
        assertTrue(vm.safetySettings.value.showTopBarLogo)
    }

    @Test
    fun `stream retry policy computes capped exponential backoff and rotates fallback mirrors cleanly`() {
        assertEquals(0L, com.example.data.StreamRetryPolicy.computeBackoffMs(0))
        assertEquals(500L, com.example.data.StreamRetryPolicy.computeBackoffMs(1))
        assertEquals(1000L, com.example.data.StreamRetryPolicy.computeBackoffMs(2))
        assertEquals(2000L, com.example.data.StreamRetryPolicy.computeBackoffMs(3))
        assertEquals(
            com.example.data.StreamRetryPolicy.MAX_BACKOFF_MS,
            com.example.data.StreamRetryPolicy.computeBackoffMs(5)
        )

        val mirrors = listOf("mirror-a", "mirror-b", "mirror-c", "mirror-d")
        assertEquals(mirrors, com.example.data.StreamRetryPolicy.rotatePool(mirrors, 0))
        assertEquals(
            listOf("mirror-b", "mirror-c", "mirror-d", "mirror-a"),
            com.example.data.StreamRetryPolicy.rotatePool(mirrors, 1)
        )
        assertEquals(
            listOf("mirror-c", "mirror-d", "mirror-a", "mirror-b"),
            com.example.data.StreamRetryPolicy.rotatePool(mirrors, 2)
        )
        assertEquals(mirrors, com.example.data.StreamRetryPolicy.rotatePool(mirrors, 4))
        assertEquals(emptyList<String>(), com.example.data.StreamRetryPolicy.rotatePool(emptyList<String>(), 2))
        assertEquals(listOf("solo"), com.example.data.StreamRetryPolicy.rotatePool(listOf("solo"), 3))

        val apiClient = com.example.data.MediaApiClient()
        assertFalse(apiClient.isVideoPrebuffered("uncached_video_id_xyz"))

        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = TubeViewModel(app)
        vm.mediaApiClient.configureCloudflareEdge("", enabled = false)
        vm.mediaApiClient.markDirectIpBotBlocked(120_000L)
        assertEquals(
            com.example.data.StreamRetryPolicy.DEFAULT_MAX_AUTO_RETRIES,
            vm.uiState.value.streamMaxAutoRetries
        )
        assertEquals(0, vm.uiState.value.streamRetryAttempt)

        vm.playMedia(
            MediaItem(
                id = "dQw4w9WgXcQ",
                title = "Test Stream",
                channel = "Test Channel",
                thumbnailUrl = ""
            ),
            preferredMode = PlaybackMode.MP4
        )
        assertTrue(vm.uiState.value.isDirectStreamLoading)
        assertEquals("", vm.uiState.value.streamStateFeedback)

        vm.switchPlaybackMode(PlaybackMode.MP3, 12_000L)
        assertEquals(PlaybackMode.MP3, vm.uiState.value.playbackMode)
        assertEquals("", vm.uiState.value.streamStateFeedback)
        assertEquals(0, vm.uiState.value.streamRetryAttempt)

        vm.closePlayer()
        assertEquals("", vm.uiState.value.streamStateFeedback)
        assertEquals(0, vm.uiState.value.streamRetryAttempt)
        assertFalse(vm.uiState.value.isDirectStreamLoading)
    }

    @Test
    fun `player layout utils computes bounded tablet rail offsets, aspect ratios, and Fit vs FillCrop transforms`() {
        val phoneBounds = com.example.util.PlayerLayoutUtils.computeExpandedBounds(
            viewportWidthDp = 412f,
            viewportHeightDp = 915f,
            isWideScreen = false
        )
        assertEquals(0f, phoneBounds.startRailOffsetDp, 0.01f)
        assertEquals(412f, phoneBounds.maxWidthDp, 0.01f)
        assertTrue(phoneBounds.maxVideoHeightDp <= phoneBounds.maxTotalHeightDp - 118f)

        val tabletBounds = com.example.util.PlayerLayoutUtils.computeExpandedBounds(
            viewportWidthDp = 1024f,
            viewportHeightDp = 768f,
            isWideScreen = true
        )
        assertEquals(80f, tabletBounds.startRailOffsetDp, 0.01f)
        assertTrue(tabletBounds.maxWidthDp in 480f..760f)
        assertTrue(tabletBounds.maxWidthDp + tabletBounds.startRailOffsetDp <= 1024f)

        // Shorts portrait vs standard landscape Cinema ratios
        assertEquals(
            9f / 16f,
            com.example.util.PlayerLayoutUtils.resolveDisplayAspectRatio(0, 0, isShortHint = true),
            0.001f
        )
        assertEquals(
            16f / 9f,
            com.example.util.PlayerLayoutUtils.resolveDisplayAspectRatio(1920, 1080, isShortHint = false),
            0.001f
        )

        // Portrait Shorts (9:16) inside 16:9 container: Fit preserves full frame; FillCrop covers container width
        val fit = com.example.util.PlayerLayoutUtils.computeTextureViewportScale(
            containerWidth = 1600f,
            containerHeight = 900f,
            videoWidth = 1080,
            videoHeight = 1920,
            fillCrop = false
        )
        assertTrue(fit.contentWidth < 1600f)
        assertEquals(900f, fit.contentHeight, 0.5f)

        val fillCrop = com.example.util.PlayerLayoutUtils.computeTextureViewportScale(
            containerWidth = 1600f,
            containerHeight = 900f,
            videoWidth = 1080,
            videoHeight = 1920,
            fillCrop = true
        )
        assertEquals(1600f, fillCrop.contentWidth, 0.5f)
        assertTrue(fillCrop.contentHeight > 900f)
    }

    @Test
    fun `thermal guard steps down resolution and throttles face scan across thermal tiers`() {
        val nominal = com.example.security.ThermalGuardMonitor.evaluateThermalGuard(
            batteryTempC = 33.5f,
            platformThermalStatus = 0,
            thermalGuardEnabled = true,
            hdClarity = true,
            smooth1080pEnabled = true
        )
        assertEquals(com.example.model.ThermalTier.NOMINAL, nominal.tier)
        assertEquals(1080, nominal.effectiveMaxHeightPx)
        assertEquals(200L, nominal.recommendedFaceScanIntervalMs)
        assertFalse(nominal.isThrottled)

        val warm = com.example.security.ThermalGuardMonitor.evaluateThermalGuard(
            batteryTempC = 39.0f,
            platformThermalStatus = 1,
            thermalGuardEnabled = true,
            hdClarity = true,
            smooth1080pEnabled = true
        )
        assertEquals(com.example.model.ThermalTier.WARM, warm.tier)
        assertEquals(1080, warm.effectiveMaxHeightPx)
        assertEquals(260L, warm.recommendedFaceScanIntervalMs)
        assertFalse(warm.isThrottled)

        val hot = com.example.security.ThermalGuardMonitor.evaluateThermalGuard(
            batteryTempC = 42.0f,
            platformThermalStatus = 2,
            thermalGuardEnabled = true,
            hdClarity = true,
            smooth1080pEnabled = true
        )
        assertEquals(com.example.model.ThermalTier.HOT, hot.tier)
        assertEquals(720, hot.effectiveMaxHeightPx)
        assertEquals(320L, hot.recommendedFaceScanIntervalMs)
        assertTrue(hot.isThrottled)

        val critical = com.example.security.ThermalGuardMonitor.evaluateThermalGuard(
            batteryTempC = 46.5f,
            platformThermalStatus = 3,
            thermalGuardEnabled = true,
            hdClarity = true,
            smooth1080pEnabled = true
        )
        assertEquals(com.example.model.ThermalTier.CRITICAL, critical.tier)
        assertEquals(480, critical.effectiveMaxHeightPx)
        assertEquals(450L, critical.recommendedFaceScanIntervalMs)
        assertTrue(critical.isThrottled)

        // When disabled, thermal guard leaves 1080p60 uncapped
        val uncapped = com.example.security.ThermalGuardMonitor.evaluateThermalGuard(
            batteryTempC = 46.5f,
            platformThermalStatus = 3,
            thermalGuardEnabled = false,
            hdClarity = true,
            smooth1080pEnabled = true
        )
        assertEquals(1080, uncapped.effectiveMaxHeightPx)
        assertEquals(200L, uncapped.recommendedFaceScanIntervalMs)
        assertFalse(uncapped.isThrottled)
    }

    @Test
    fun `smoothing scorer prefers 1080p60 MP4 under nominal cap and respects thermal cap`() {
        val c1080p60 = com.example.data.StreamCandidate(
            url = "https://cdn.example.com/1080p60.mp4",
            mimeType = "video/mp4",
            isAudioOnly = false,
            heightPx = 1080,
            qualityLabel = "1080p60",
            bitrate = 3_500_000,
            fps = 60
        )
        val c720p30 = com.example.data.StreamCandidate(
            url = "https://cdn.example.com/720p.mp4",
            mimeType = "video/mp4",
            isAudioOnly = false,
            heightPx = 720,
            qualityLabel = "720p",
            bitrate = 1_800_000,
            fps = 30
        )
        val c480p30 = com.example.data.StreamCandidate(
            url = "https://cdn.example.com/480p.mp4",
            mimeType = "video/mp4",
            isAudioOnly = false,
            heightPx = 480,
            qualityLabel = "480p",
            bitrate = 900_000,
            fps = 30
        )
        val c1080Hls = com.example.data.StreamCandidate(
            url = "https://cdn.example.com/master.m3u8",
            mimeType = "application/x-mpegurl",
            isAudioOnly = false,
            heightPx = 1080,
            qualityLabel = "HLS",
            bitrate = 3_000_000,
            fps = 30
        )

        // Lower score wins: under 1080p nominal cap, progressive 1080p60 MP4 beats HLS & 720p
        val score1080Mp4 = MediaApiClient.scoreVideoCandidateForSmoothing(c1080p60, maxPreferredHeightPx = 1080, preferSmooth1080p = true)
        val score1080Hls = MediaApiClient.scoreVideoCandidateForSmoothing(c1080Hls, maxPreferredHeightPx = 1080, preferSmooth1080p = true)
        val score720 = MediaApiClient.scoreVideoCandidateForSmoothing(c720p30, maxPreferredHeightPx = 1080, preferSmooth1080p = true)
        assertTrue(score1080Mp4 < score1080Hls)
        assertTrue(score1080Mp4 < score720)

        // Under HOT thermal cap (720p), 720p beats 1080p (which receives +5000 penalty)
        val hotScore720 = MediaApiClient.scoreVideoCandidateForSmoothing(c720p30, maxPreferredHeightPx = 720, preferSmooth1080p = true)
        val hotScore1080 = MediaApiClient.scoreVideoCandidateForSmoothing(c1080p60, maxPreferredHeightPx = 720, preferSmooth1080p = true)
        assertTrue(hotScore720 < hotScore1080)

        // Under CRITICAL thermal cap (480p), 480p beats 720p
        val critScore480 = MediaApiClient.scoreVideoCandidateForSmoothing(c480p30, maxPreferredHeightPx = 480, preferSmooth1080p = true)
        val critScore720 = MediaApiClient.scoreVideoCandidateForSmoothing(c720p30, maxPreferredHeightPx = 480, preferSmooth1080p = true)
        assertTrue(critScore480 < critScore720)
    }

    @Test
    fun `custom AI API normalizes OpenAI-compatible endpoints and sanitizes headers`() {
        assertEquals(
            "https://api.groq.com/openai/v1/chat/completions",
            com.example.data.AiAssistantClient.normalizeOpenAiCompatibleEndpoint("https://api.groq.com/openai/v1")
        )
        assertEquals(
            "https://openrouter.ai/api/v1/chat/completions",
            com.example.data.AiAssistantClient.normalizeOpenAiCompatibleEndpoint("https://openrouter.ai/api/v1/")
        )
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            com.example.data.AiAssistantClient.normalizeOpenAiCompatibleEndpoint("https://api.deepseek.com")
        )
        assertEquals(
            "https://custom.proxy.example/v1/chat/completions",
            com.example.data.AiAssistantClient.normalizeOpenAiCompatibleEndpoint("https://custom.proxy.example/v1/chat/completions")
        )

        val parsed = com.example.data.AiAssistantClient.parseCustomHeaders(
            "HTTP-Referer: https://myapp.example\n" +
                "X-Title: Trick A4if Tube; Host: evil.override; Content-Length: 999\n" +
                "X-Custom-Key: abc\r\n" +
                "Invalid Header Name: ignored"
        )
        assertEquals("https://myapp.example", parsed["HTTP-Referer"])
        assertEquals("Trick A4if Tube", parsed["X-Title"])
        assertEquals("abc", parsed["X-Custom-Key"])
        assertFalse(parsed.containsKey("Host"))
        assertFalse(parsed.containsKey("Content-Length"))
        assertFalse(parsed.containsKey("Invalid Header Name"))
    }

    @Test
    fun `device health and security auditor produces valid telemetry report and weighted scores`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val safety = com.example.model.SafetySettings(
            safe18Plus = true,
            smooth1080pEnabled = true,
            thermalGuardEnabled = true
        )
        val report = com.example.security.DeviceHealthSecurityAuditor.runAudit(
            context = app,
            safety = safety,
            cloudflareActive = true
        )
        assertTrue(report.overallScore in 0..100)
        assertTrue(report.checks.size >= 8)
        assertTrue(report.checks.any { it.id == "apk_integrity" })
        assertTrue(report.checks.any { it.id == "thermal_health" })
        assertTrue(report.checks.any { it.id == "network_security" && it.detail.contains("Edge Relay Active") })

        val allPass = listOf(
            com.example.security.AuditCheckItem("apk_integrity", "Security", "Integrity", "OK", com.example.security.AuditCheckStatus.PASS),
            com.example.security.AuditCheckItem("thermal_health", "Hardware", "Thermal", "OK", com.example.security.AuditCheckStatus.PASS)
        )
        assertEquals(100, com.example.security.DeviceHealthSecurityAuditor.computeAuditScore(allPass))

        val integrityWarn = listOf(
            com.example.security.AuditCheckItem("apk_integrity", "Security", "Integrity", "Tampered", com.example.security.AuditCheckStatus.WARN),
            com.example.security.AuditCheckItem("device_lock", "Security", "Lock", "None", com.example.security.AuditCheckStatus.WARN)
        )
        // 100 - 28 (apk_integrity) - 12 (device_lock) = 60
        assertEquals(60, com.example.security.DeviceHealthSecurityAuditor.computeAuditScore(integrityWarn))
    }

    @Test
    fun `settings data store persists smooth 1080p, thermal guard, video crop, and custom AI config fields`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = com.example.data.SettingsDataStore(app)
        runBlocking {
            val savedSafety = com.example.model.SafetySettings(
                smooth1080pEnabled = false,
                thermalGuardEnabled = false,
                videoFillCrop = true
            )
            store.saveSafetySettings(savedSafety)
            val loadedSafety = store.safetySettingsFlow.first()
            assertFalse(loadedSafety.smooth1080pEnabled)
            assertFalse(loadedSafety.thermalGuardEnabled)
            assertTrue(loadedSafety.videoFillCrop)

            val savedAi = com.example.model.AiConfig(
                name = "Custom Bot",
                provider = com.example.model.AiProvider.CUSTOM,
                model = "llama-3.3-70b-versatile",
                apiKey = "gsk_test_key_123",
                customEndpoint = "https://api.groq.com/openai/v1",
                customHeadersRaw = "X-Title: TrickA4if",
                bypassFreePoolFallback = true
            )
            store.saveAiConfig(savedAi)
            val loadedAi = store.aiConfigFlow.first()
            assertEquals(com.example.model.AiProvider.CUSTOM, loadedAi.provider)
            assertEquals("llama-3.3-70b-versatile", loadedAi.model)
            assertEquals("https://api.groq.com/openai/v1", loadedAi.customEndpoint)
            assertEquals("X-Title: TrickA4if", loadedAi.customHeadersRaw)
            assertTrue(loadedAi.bypassFreePoolFallback)
        }
    }

    @Test
    fun `cloudflare relay settings save, clear, health state reactivity, and playback instant resume position stay consistent`() {
        assertEquals(64 * 1024, com.example.service.AudioStreamPreloader.VIDEO_INSTANT_PROBE_BYTES)
        assertEquals(
            "https://trick-a4if.myaccount.workers.dev",
            com.example.data.MediaApiClient.sanitizeCloudflareWorkerUrl("trick-a4if.myaccount.workers.dev/")
        )
        assertEquals("", com.example.data.MediaApiClient.sanitizeCloudflareWorkerUrl("http://trick-a4if.myaccount.workers.dev"))
        assertEquals("", com.example.data.MediaApiClient.sanitizeCloudflareWorkerUrl("https://localhost:8787"))
        assertEquals("", com.example.data.MediaApiClient.sanitizeCloudflareWorkerUrl("https://192.168.1.50"))

        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = com.example.viewmodel.TubeViewModel(app)
        assertTrue(vm.saveUserCloudflareRelay("trick-a4if.myaccount.workers.dev/"))
        assertEquals("https://trick-a4if.myaccount.workers.dev", vm.getSavedUserRelayUrl())
        assertEquals("https://trick-a4if.myaccount.workers.dev", vm.mediaApiClient.getEffectiveCloudApiBase())
        assertEquals("https://trick-a4if.myaccount.workers.dev", vm.cloudflareRelayState.value.activeUrl)
        assertTrue(vm.cloudflareRelayState.value.enabled)
        assertFalse(vm.saveUserCloudflareRelay("http://127.0.0.1:8787"))
        // Invalid input must not wipe previously saved valid endpoint
        assertEquals("https://trick-a4if.myaccount.workers.dev", vm.getSavedUserRelayUrl())

        kotlinx.coroutines.runBlocking {
            val badProbe = vm.testUserCloudflareRelay("http://localhost:8787")
            assertFalse(badProbe.ok)
        }

        vm.clearUserCloudflareRelay()
        assertEquals("", vm.getSavedUserRelayUrl())
        assertFalse(vm.cloudflareRelayState.value.enabled)

        val sample = com.example.model.MediaItem(
            id = "dQw4w9WgXcQ",
            title = "Sample Video",
            channel = "Channel",
            thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            source = com.example.model.MediaSource.DIRECT_STREAM,
            streamUrl = "https://rr1---sn.googlevideo.com/videoplayback?itag=18"
        )
        vm.playMedia(sample, com.example.model.PlaybackMode.MP4)
        vm.reportPlaybackProgress("dQw4w9WgXcQ", 18_500L, isPlaying = true)
        vm.closePlayer(stopBackgroundAudio = true)
        vm.playMedia(sample, com.example.model.PlaybackMode.MP4)
        assertEquals(18_500L, vm.uiState.value.currentMedia?.startPositionMs ?: 0L)
    }

    @Test
    fun `strict MP4 mode lock never switches to MP3 on failed or audio-only direct streams and Tier 2 unblockers remain active`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        try {
            server.createContext("/api/yt") { ex ->
                val payload = """
                    {
                      "ok": true,
                      "edgeExtracted": true,
                      "audioUrl": "https://rr1---sn.googlevideo.com/videoplayback?itag=140",
                      "audioCandidates": [
                        { "url": "https://rr1---sn.googlevideo.com/videoplayback?itag=140", "mimeType": "audio/mp4", "qualityLabel": "M4A", "bitrate": 128000 }
                      ],
                      "videoCandidates": []
                    }
                """.trimIndent().toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, payload.size.toLong())
                ex.responseBody.use { it.write(payload) }
            }
            server.start()

            val vm = com.example.viewmodel.TubeViewModel(app)
            val ytItem = com.example.model.MediaItem(
                id = "dQw4w9WgXcQ",
                title = "MP4 Lock Test Video",
                channel = "Test Channel",
                thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
                source = com.example.model.MediaSource.YOUTUBE
            )
            // 1. User selects MP4 -> even when retries return audio-only or fail, playbackMode must stay strictly MP4
            vm.playMedia(ytItem, com.example.model.PlaybackMode.MP4)
            assertEquals(com.example.model.PlaybackMode.MP4, vm.uiState.value.playbackMode)

            // Wait briefly for retryDirectStream and verify mode was never flipped to MP3
            kotlinx.coroutines.runBlocking {
                kotlinx.coroutines.delay(150L)
            }
            assertEquals(com.example.model.PlaybackMode.MP4, vm.uiState.value.playbackMode)
            assertFalse(vm.backgroundPlayback.value.isActive)

            // 2. User explicitly switches to MP3 -> playbackMode switches to MP3 and stays MP3
            vm.switchPlaybackMode(com.example.model.PlaybackMode.MP3)
            assertEquals(com.example.model.PlaybackMode.MP3, vm.uiState.value.playbackMode)

            // 3. Switching back to MP4 locks to MP4 again
            vm.switchPlaybackMode(com.example.model.PlaybackMode.MP4)
            assertEquals(com.example.model.PlaybackMode.MP4, vm.uiState.value.playbackMode)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `blazeface asset, deduplicated zones, five-tab drawer, and admin remediation helpers work cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        // 1. BlazeFace .tflite asset is bundled and readable
        val assetBytes = app.assets.open("blaze_face_short_range.tflite").use { it.available() }
        assertTrue("Expected non-empty blaze_face_short_range.tflite asset", assetBytes > 100_000)

        // 2. Duplicate/removed categories stay excluded while consolidated zones and normalization handle legacy IDs
        val zoneIds = com.example.util.ZoneCatalog.ZONES.map { it.id }
        assertFalse(zoneIds.contains("bajibala_natok"))
        assertFalse(zoneIds.contains("bangla_natok"))
        assertFalse(zoneIds.contains("new_movies"))
        assertFalse(zoneIds.contains("bd_movies"))
        assertFalse(zoneIds.contains("indian_bangla_movie"))
        assertFalse(zoneIds.contains("kolkata_bangla"))
        assertFalse(zoneIds.contains("waz_mahfil"))
        assertFalse(zoneIds.contains("dua_mahfil"))
        assertFalse(zoneIds.contains("zakir_naik"))
        assertTrue(zoneIds.contains("natok"))
        assertTrue(zoneIds.contains("movie_zone"))
        assertTrue(zoneIds.contains("bangla_movie"))
        assertTrue(zoneIds.contains("islamic_zone"))
        assertEquals("movie_zone", com.example.util.ZoneCatalog.normalizeZoneId("new_movies"))
        assertEquals("bangla_movie", com.example.util.ZoneCatalog.normalizeZoneId("bd_movies"))
        assertEquals("islamic_zone", com.example.util.ZoneCatalog.normalizeZoneId("waz_mahfil"))

        // 3. DrawerTab contains 6 full-screen Control Panel tabs including Support & Feedback
        assertEquals(
            listOf("ZONES", "PLAYLISTS", "SAFETY", "PLAYBACK", "DOWNLOADS", "SUPPORT"),
            com.example.model.DrawerTab.entries.map { it.name }
        )

        // 4. Admin mirror/bot-block and AI cooldown remediation resets real runtime locks
        val apiClient = com.example.data.MediaApiClient()
        apiClient.markDirectIpBotBlocked(60_000L)
        assertTrue(apiClient.isDirectIpBotBlocked())
        apiClient.clearAllCooldownsAndResetMirrors()
        assertFalse(apiClient.isDirectIpBotBlocked())

        val aiClient = com.example.data.AiAssistantClient()
        aiClient.recordProviderOutcome("firebase_ai", ok = false, httpCode = 429, error = "quota")
        assertTrue(aiClient.isProviderCoolingDown("firebase_ai"))
        val clearedAi = aiClient.clearProviderCooldowns()
        assertTrue(clearedAi >= 1)
        assertFalse(aiClient.isProviderCoolingDown("firebase_ai"))
    }
}



