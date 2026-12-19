package com.example

import com.example.data.MediaApiClient
import com.example.model.MediaItem
import com.example.model.SafetySettings
import com.example.util.IslamicModeFilter
import com.example.util.UrlSecurity
import com.example.util.ZoneCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun strictHttpsValidatorBlocksLocalAndPrivateHosts() {
        assertTrue(UrlSecurity.validateStrictHttpsUrl("https://api.openai.com/v1/chat/completions").valid)
        assertFalse(UrlSecurity.validateStrictHttpsUrl("http://api.openai.com/v1/chat/completions").valid)
        assertFalse(UrlSecurity.validateStrictHttpsUrl("https://localhost:8080/api").valid)
        assertFalse(UrlSecurity.validateStrictHttpsUrl("https://127.0.0.1/api").valid)
        assertFalse(UrlSecurity.validateStrictHttpsUrl("https://192.168.1.5/api").valid)
        assertFalse(UrlSecurity.validateStrictHttpsUrl("https://169.254.169.254/latest/meta-data").valid)
    }

    @Test
    fun zoneFilterEnforcesSafetyAndTopicLock() {
        val cidItem = MediaItem(
            id = "abc12345678",
            title = "CID Full Episode Sony TV",
            channel = "SET India",
            thumbnailUrl = ""
        )
        val adultItem = MediaItem(
            id = "def12345678",
            title = "18+ Hot Uncensored Clip",
            channel = "Test",
            thumbnailUrl = ""
        )
        val safety = SafetySettings(safe18Plus = true)
        assertTrue(ZoneCatalog.matchesZoneCategory(cidItem, "cid", "", safety))
        assertFalse(ZoneCatalog.matchesZoneCategory(adultItem, "explore", "", safety))
        assertFalse(ZoneCatalog.matchesZoneCategory(cidItem, "cid", "Arijit", safety))
    }

    @Test
    fun islamicModeFilterEnforcesWhitelistAndBlacklist() {
        val lecture = MediaItem(
            id = "lec12345678",
            title = "Dr. Zakir Naik Quran Science Lecture",
            channel = "Islamic Education",
            thumbnailUrl = ""
        )
        val scienceDoc = MediaItem(
            id = "sci12345678",
            title = "Astronomy Documentary: Stars and Planets",
            channel = "Science Academy",
            thumbnailUrl = ""
        )
        val djRemix = MediaItem(
            id = "dj123456789",
            title = "Party DJ Remix Bollywood Song",
            channel = "Club Mix",
            thumbnailUrl = ""
        )
        val prohibitedVisual = MediaItem(
            id = "vis12345678",
            title = "Islamic History Glamour Fashion Runway",
            channel = "Style TV",
            thumbnailUrl = ""
        )
        val nonWhitelisted = MediaItem(
            id = "rnd12345678",
            title = "Random Prank Vlog Challenge",
            channel = "Daily Vlogger",
            thumbnailUrl = ""
        )

        val islamicHistory = MediaItem(
            id = "his12345678",
            title = "Islamic History Golden Age Seerah Documentary",
            channel = "Islamic Academy",
            thumbnailUrl = ""
        )

        assertTrue(IslamicModeFilter.isAllowed(lecture))
        assertTrue(IslamicModeFilter.isAllowed(islamicHistory))
        assertFalse(IslamicModeFilter.isAllowed(scienceDoc))
        assertFalse(IslamicModeFilter.isAllowed(djRemix))
        assertFalse(IslamicModeFilter.isAllowed(prohibitedVisual))
        assertFalse(IslamicModeFilter.isAllowed(nonWhitelisted))
    }

    @Test
    fun durationAndViewsParsersHandleStandardFormats() {
        assertEquals(295L, MediaApiClient.parseDurationTextToSec("4:55"))
        assertEquals(900L, MediaApiClient.parseDurationTextToSec("15:00"))
        assertEquals(3905L, MediaApiClient.parseDurationTextToSec("1:05:05"))
        assertEquals(1_500_000L, MediaApiClient.parseViewsTextToLong("1.5M views"))
        assertEquals(42_000L, MediaApiClient.parseViewsTextToLong("42K views"))
    }

    @Test
    fun strictWazAndDuaMahfilIsolationAndWordBoundaries() {
        val wazVideo = MediaItem(
            id = "waz12345678",
            title = "Mizanur Rahman Azhari New Bangla Waz 2026",
            channel = "Islamic TV",
            thumbnailUrl = ""
        )
        val duaVideo = MediaItem(
            id = "dua12345678",
            title = "আখেরি মোনাজাত ও দোয়া মাহফিল - Akheri Monajat Dua",
            channel = "Islamic Mahfil",
            thumbnailUrl = ""
        )
        val musicVideo = MediaItem(
            id = "mus12345678",
            title = "Awaz De Bollywood DJ Remix Song",
            channel = "Music Hub",
            thumbnailUrl = ""
        )
        val akbarNasheed = MediaItem(
            id = "akb12345678",
            title = "Allahu Akbar Eid Mubarak Islamic Nasheed",
            channel = "Halal Audio",
            thumbnailUrl = ""
        )
        val chhotaBheem = MediaItem(
            id = "bhm12345678",
            title = "Chhota Bheem Cartoon Episode",
            channel = "Green Gold",
            thumbnailUrl = ""
        )
        val bPraakSong = MediaItem(
            id = "bpk12345678",
            title = "B Praak New Emotional Song Official Video",
            channel = "DM Desi Melodies",
            thumbnailUrl = ""
        )

        val defaultSafety = SafetySettings(safe18Plus = true)
        assertEquals("islamic_zone", ZoneCatalog.normalizeZoneId("waz_mahfil"))
        assertEquals("islamic_zone", ZoneCatalog.normalizeZoneId("dua_mahfil"))
        assertEquals("islamic_zone", ZoneCatalog.normalizeZoneId("zakir_naik"))
        assertEquals("movie_zone", ZoneCatalog.normalizeZoneId("new_movies"))
        assertEquals("bangla_movie", ZoneCatalog.normalizeZoneId("bd_movies"))
        assertEquals("bangla_movie", ZoneCatalog.normalizeZoneId("indian_bangla_movie"))

        assertTrue(ZoneCatalog.matchesZoneCategory(wazVideo, "islamic_zone", "", defaultSafety))
        assertTrue(ZoneCatalog.matchesZoneCategory(duaVideo, "islamic_zone", "", defaultSafety))
        assertFalse(ZoneCatalog.matchesZoneCategory(musicVideo, "islamic_zone", "", defaultSafety))
        assertTrue(IslamicModeFilter.isAllowed(akbarNasheed))
        assertTrue(ZoneCatalog.matchesZoneCategory(chhotaBheem, "cartoon_zone", "", SafetySettings(kidsZone = true)))
        assertTrue(ZoneCatalog.matchesZoneCategory(bPraakSong, "b_praak", "", defaultSafety))

        val lockedIslamicSafety = SafetySettings(safe18Plus = true, lockedCategoryId = "islamic_zone")
        assertTrue(ZoneCatalog.matchesZoneCategory(wazVideo, "explore", "", lockedIslamicSafety))
        assertFalse(ZoneCatalog.matchesZoneCategory(bPraakSong, "b_praak", "", lockedIslamicSafety))
    }

    @Test
    fun safetySearchQueryValidationBlocksNonCompliantSearches() {
        val islamicSafety = SafetySettings(islamicMode = true, safe18Plus = true)
        val kidsSafety = SafetySettings(kidsZone = true, safe18Plus = true)

        assertTrue(ZoneCatalog.validateSafetySearchQuery("mizanur rahman azhari waz", islamicSafety).allowed)
        assertFalse(ZoneCatalog.validateSafetySearchQuery("bollywood dj remix song", islamicSafety).allowed)
        assertTrue(ZoneCatalog.validateSafetySearchQuery("tom and jerry cartoon", kidsSafety).allowed)
        assertFalse(ZoneCatalog.validateSafetySearchQuery("horror ghost murder", kidsSafety).allowed)
    }
}
