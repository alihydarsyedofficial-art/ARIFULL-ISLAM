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
}
