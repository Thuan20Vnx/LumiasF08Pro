package com.lumias.f08pro

import com.lumias.f08pro.network.OtaUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaUpdateManagerTest {

    @Test
    fun normalizeSourceUrl_handlesGithubShorthandWebUrlAndDirectJson() {
        assertEquals(
            "https://api.github.com/repos/myuser/lumias-f08pro/releases/latest",
            OtaUpdateManager.normalizeSourceUrl("myuser/lumias-f08pro")
        )
        assertEquals(
            "https://api.github.com/repos/myuser/lumias-f08pro/releases/latest",
            OtaUpdateManager.normalizeSourceUrl("https://github.com/myuser/lumias-f08pro/releases")
        )
        assertEquals(
            "https://raw.githubusercontent.com/myuser/lumias-f08pro/main/update.json",
            OtaUpdateManager.normalizeSourceUrl("https://raw.githubusercontent.com/myuser/lumias-f08pro/main/update.json")
        )
    }

    @Test
    fun compareSemanticVersions_handlesMajorMinorPatchCorrectly() {
        assertTrue(OtaUpdateManager.compareSemanticVersions("v1.0.1", "1.0.0") > 0)
        assertTrue(OtaUpdateManager.compareSemanticVersions("1.10.0", "1.2.9") > 0)
        assertEquals(0, OtaUpdateManager.compareSemanticVersions("v1.0.0", "1.0.0"))
        assertTrue(OtaUpdateManager.compareSemanticVersions("1.0.0", "1.0.1") < 0)
    }

    @Test
    fun parseReleaseJson_parsesGithubReleaseAndPrefersReleaseApk() {
        val ghJson = """
            {
              "tag_name": "v1.1.0",
              "name": "Lumias F08 Pro v1.1.0",
              "body": "- Thêm tự học nhiệt độ\n- Thêm cập nhật OTA",
              "published_at": "2026-12-16T15:00:00Z",
              "assets": [
                {
                  "name": "LUMIAS-F08PRO-debug.apk",
                  "size": 12000000,
                  "browser_download_url": "https://github.com/u/r/releases/download/v1.1.0/LUMIAS-F08PRO-debug.apk"
                },
                {
                  "name": "LUMIAS-F08PRO-release.apk",
                  "size": 7500000,
                  "browser_download_url": "https://github.com/u/r/releases/download/v1.1.0/LUMIAS-F08PRO-release.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = OtaUpdateManager.parseReleaseJson(ghJson, 1L, "1.0.0")
        assertTrue(parsed.isNewer)
        assertEquals("1.1.0", parsed.versionName)
        assertEquals(7_500_000L, parsed.apkSizeBytes)
        assertTrue(parsed.apkUrl.endsWith("LUMIAS-F08PRO-release.apk"))

        val sameVer = OtaUpdateManager.parseReleaseJson(ghJson, 2L, "1.1.0")
        assertFalse(sameVer.isNewer)
    }

    @Test
    fun parseReleaseJson_parsesCustomManifestJson() {
        val customJson = """
            {
              "versionCode": 2,
              "versionName": "1.1.0",
              "title": "Bản cập nhật 1.1.0",
              "changelog": "- Sửa lỗi tắt quạt nhầm ở 29.8°C",
              "apkUrl": "https://example.com/LUMIAS-F08PRO-release.apk",
              "apkSizeBytes": 8200000
            }
        """.trimIndent()

        val newer = OtaUpdateManager.parseReleaseJson(customJson, 1L, "1.0.0")
        assertTrue(newer.isNewer)
        assertEquals(2L, newer.versionCode)
        assertEquals("1.1.0", newer.versionName)

        val current = OtaUpdateManager.parseReleaseJson(customJson, 2L, "1.1.0")
        assertFalse(current.isNewer)
    }
}
