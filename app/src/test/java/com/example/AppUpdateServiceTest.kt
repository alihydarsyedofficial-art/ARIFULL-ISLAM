package com.example

import com.example.data.AppUpdateService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AppUpdateServiceTest {

    @Test
    fun semverEqualityTreatsShortAndThreePartVersionsAsEqual() {
        assertEquals(0, AppUpdateService.compareSemver("1.0", "1.0.0"))
        assertEquals(0, AppUpdateService.compareSemver("v1.2.0", "1.2"))
        assertFalse(
            AppUpdateService.isNewerVersion(
                currentVersion = "1.0",
                currentVersionCode = 1,
                latestVersion = "1.0.0",
                latestVersionCode = 1
            )
        )
    }

    @Test
    fun semverDetectsNewerVersionAndNumericOrdering() {
        assertTrue(
            AppUpdateService.isNewerVersion(
                currentVersion = "1.0",
                currentVersionCode = 1,
                latestVersion = "1.0.1",
                latestVersionCode = 1
            )
        )
        assertTrue(
            AppUpdateService.isNewerVersion(
                currentVersion = "1.2.0",
                currentVersionCode = 2,
                latestVersion = "1.10.0",
                latestVersionCode = 10
            )
        )
        assertTrue(
            AppUpdateService.isNewerVersion(
                currentVersion = "1.0.0",
                currentVersionCode = 1,
                latestVersion = "1.0.0",
                latestVersionCode = 2
            )
        )
        assertFalse(
            AppUpdateService.isNewerVersion(
                currentVersion = "2.0.0",
                currentVersionCode = 5,
                latestVersion = "1.9.9",
                latestVersionCode = 10
            )
        )
    }

    @Test
    fun urlValidationAllowsOnlyTrustedGitHubHttpsUrls() {
        assertTrue(
            AppUpdateService.isTrustedDownloadUrl(
                "https://github.com/alihydarsyedofficial-art/TRICK-A4IF/releases/download/latest/TRICK-A4IF-TUBE-Android.apk"
            )
        )
        assertTrue(
            AppUpdateService.isTrustedDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/test.exe"
            )
        )
        assertFalse(
            AppUpdateService.isTrustedDownloadUrl(
                "http://github.com/alihydarsyedofficial-art/TRICK-A4IF/releases/download/latest/app.apk"
            )
        )
        assertFalse(AppUpdateService.isTrustedDownloadUrl("javascript:alert(1)"))
        assertFalse(AppUpdateService.isTrustedDownloadUrl("file:///sdcard/app.apk"))
        assertFalse(AppUpdateService.isTrustedDownloadUrl("https://evil.example.com/app.apk"))
        assertFalse(AppUpdateService.isTrustedDownloadUrl("https://github.com.evil.com/app.apk"))
    }

    @Test
    fun manifestJsonParserSanitizesUntrustedDownloadUrls() {
        val raw = """
            {
              "appName": "TRICK A4IF TUBE",
              "version": "1.2.0",
              "versionCode": 3,
              "releaseDate": "2026-11-26",
              "mandatory": false,
              "releaseNotes": ["Faster downloads", "Bug fixes"],
              "apkUrl": "https://github.com/alihydarsyedofficial-art/TRICK-A4IF/releases/download/latest/TRICK-A4IF-TUBE-Android.apk",
              "exeUrl": "https://evil.example.com/fake.exe",
              "exePortableUrl": "https://github.com/alihydarsyedofficial-art/TRICK-A4IF/releases/download/latest/TRICK-A4IF-TUBE-Portable.exe"
            }
        """.trimIndent()

        val parsed = AppUpdateService.parseManifestJson(raw)
        assertNotNull(parsed)
        assertEquals("1.2.0", parsed?.version)
        assertEquals(3, parsed?.versionCode)
        assertEquals(2, parsed?.releaseNotes?.size)
        assertNotNull(parsed?.apkUrl)
        assertNull(parsed?.exeUrl)
        assertNotNull(parsed?.exePortableUrl)
    }
}
