package com.kairos.app

import com.kairos.app.platform.ApkAsset
import com.kairos.app.platform.AppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun apiUrlFromReleaseUrl_mapsGitHubLatestProperly() {
        assertEquals(
            "https://api.github.com/repos/notdropkun/Kairo/releases/latest",
            AppUpdater.apiUrlFromReleaseUrl("https://github.com/notdropkun/Kairo/releases/latest")
        )
        assertEquals(
            "https://api.github.com/repos/notdropkun/Kairo/releases/latest",
            AppUpdater.apiUrlFromReleaseUrl("https://github.com/notdropkun/Kairo/releases")
        )
        assertNull(AppUpdater.apiUrlFromReleaseUrl("https://example.com/latest"))
    }

    @Test
    fun isNewerVersion_comparesSemverCorrectly() {
        assertTrue(AppUpdater.isNewerVersion("v1.1.1", "1.1.0"))
        assertTrue(AppUpdater.isNewerVersion("v1.2.0", "1.1.9"))
        assertTrue(AppUpdater.isNewerVersion("2.0", "1.9.9"))
        assertFalse(AppUpdater.isNewerVersion("v1.1.0", "1.1.0"))
        assertFalse(AppUpdater.isNewerVersion("v1.0.9", "1.1.0"))
        assertFalse(AppUpdater.isNewerVersion("invalid", "1.1.0"))
    }

    @Test
    fun selectApkAsset_picksSignedHttpsReleaseAndRejectsDebugOrHttp() {
        val assets = listOf(
            ApkAsset("Kairo-v1.2.0-debug.apk", "https://example.com/debug.apk"),
            ApkAsset("Kairo-v1.2.0-unsigned.apk", "https://example.com/unsigned.apk"),
            ApkAsset("Kairo-v1.2.0.apk", "http://example.com/insecure.apk"),
            ApkAsset("SHA256SUMS.txt", "https://example.com/sums.txt"),
            ApkAsset("Kairo-v1.2.0.apk", "https://github.com/notdropkun/Kairo/releases/download/v1.2.0/Kairo-v1.2.0.apk")
        )
        val picked = AppUpdater.selectApkAsset(assets)
        assertEquals("Kairo-v1.2.0.apk", picked?.name)
        assertTrue(picked?.downloadUrl?.startsWith("https://") == true)
    }
}
