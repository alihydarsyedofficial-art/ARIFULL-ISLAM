package com.example

import com.example.security.PinBiometricLockHelper
import com.example.util.DownloadHealthRepair
import com.example.util.NetworkDataSaver
import com.example.util.VideoChaptersParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Advanced14FeaturesUnitTest {

    @Test
    fun videoChaptersParser_parsesTimestampsAndFindsActiveIndex() {
        val desc = """
            0:00 Intro
            1:30 - Main Topic
            1:02:05 Conclusion
        """.trimIndent()
        val chapters = VideoChaptersParser.parse(desc)
        assertEquals(3, chapters.size)
        assertEquals(0, chapters[0].startSec)
        assertEquals(90, chapters[1].startSec)
        assertEquals(3725, chapters[2].startSec)
        assertEquals(1, VideoChaptersParser.activeChapterIndex(chapters, 120))
    }

    @Test
    fun pinLock_hashesDeterministicallyWithSalt() {
        val h1 = PinBiometricLockHelper.hashPinSalted("1234")
        val h2 = PinBiometricLockHelper.hashPinSalted("1234")
        val h3 = PinBiometricLockHelper.hashPinSalted("9999")
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
        assertNotEquals("1234", h1)
    }

    @Test
    fun downloadHealth_detectsEmptyHtmlAndHealthyFiles() {
        val empty = File.createTempFile("empty_dl", ".mp4")
        val html = File.createTempFile("html_dl", ".mp4")
        val ok = File.createTempFile("ok_dl", ".mp4")
        try {
            html.writeText("<!DOCTYPE html><html><body>Error 403</body></html>")
            ok.writeBytes(ByteArray(32 * 1024) { 1 })

            assertFalse(DownloadHealthRepair.inspectFile(empty.absolutePath).healthy)
            assertFalse(DownloadHealthRepair.inspectFile(html.absolutePath).healthy)
            assertTrue(DownloadHealthRepair.inspectFile(ok.absolutePath).healthy)
            assertTrue(DownloadHealthRepair.isStalled(1024, 1024, 20_000L))
            assertFalse(DownloadHealthRepair.isStalled(1024, 4096, 20_000L))
        } finally {
            empty.delete()
            html.delete()
            ok.delete()
        }
    }

    @Test
    fun dataSaver_capsQualityCorrectly() {
        assertEquals(360, NetworkDataSaver.recommendedMaxVideoHeight(dataSaverEnabled = true, isWifi = false))
        assertEquals(480, NetworkDataSaver.recommendedMaxVideoHeight(dataSaverEnabled = true, isWifi = true))
        assertEquals(1080, NetworkDataSaver.recommendedMaxVideoHeight(dataSaverEnabled = false, isWifi = true))
    }
}
