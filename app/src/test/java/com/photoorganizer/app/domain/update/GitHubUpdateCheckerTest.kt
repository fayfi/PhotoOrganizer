package com.photoorganizer.app.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateCheckerTest {

    @Test
    fun semVerComparatorHandlesOrderingPrefixesAndPreReleases() {
        assertTrue(SemVerComparator.compare("1.1.0", "1.2.0") < 0)
        assertEquals(0, SemVerComparator.compare("v1.2.0", "1.2.0"))
        assertEquals(0, SemVerComparator.compare("V1.2.0", "1.2.0"))
        assertTrue(SemVerComparator.compare("1.10.0", "1.2.0") > 0)
        assertTrue(SemVerComparator.compare("1.2.0-rc1", "1.2.0") < 0)
        assertTrue(SemVerComparator.compare("1.2.0-beta.2", "1.2.0-beta.1") > 0)

        assertTrue(SemVerComparator.isRemoteNewer("1.1.0", "v1.2.0"))
        assertTrue(SemVerComparator.isRemoteNewer("1.2.0", "v1.10.0"))
        assertFalse(SemVerComparator.isRemoteNewer("1.2.0", "v1.2.0"))
        assertFalse(SemVerComparator.isRemoteNewer("1.2.0", "v1.1.9"))
    }

    @Test
    fun parsesGitHubReleasePreferringReleaseApkAsset() {
        val json = """
            {
              "tag_name": "v1.3.0",
              "name": "PhotoOrganizer v1.3.0",
              "body": "- 适配平板横屏三栏体验\n- 新增动态子标签",
              "html_url": "https://github.com/fayfi/PhotoOrganizer/releases/tag/v1.3.0",
              "assets": [
                {
                  "name": "PhotoOrganizer-v1.3.0-debug.apk",
                  "browser_download_url": "https://github.com/fayfi/PhotoOrganizer/releases/download/v1.3.0/PhotoOrganizer-v1.3.0-debug.apk"
                },
                {
                  "name": "PhotoOrganizer-v1.3.0-release.apk",
                  "browser_download_url": "https://github.com/fayfi/PhotoOrganizer/releases/download/v1.3.0/PhotoOrganizer-v1.3.0-release.apk"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubUpdateChecker.parseReleaseJson(json)
        assertNotNull(info)
        assertEquals("v1.3.0", info!!.tagName)
        assertEquals(
            "https://github.com/fayfi/PhotoOrganizer/releases/download/v1.3.0/PhotoOrganizer-v1.3.0-release.apk",
            info.downloadUrl
        )
        assertTrue(info.hasDirectApkAsset)

        val result = GitHubUpdateChecker.evaluateRelease("1.2.0", json)
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        assertEquals("v1.3.0", (result as UpdateCheckResult.UpdateAvailable).release.tagName)
    }

    @Test
    fun fallsBackToHtmlUrlWhenNoApkAssetAndDetectsUpToDate() {
        val json = """
            {
              "tag_name": "v1.2.0",
              "name": "v1.2.0",
              "body": "Initial v1.2.0 release",
              "html_url": "https://github.com/fayfi/PhotoOrganizer/releases/tag/v1.2.0",
              "assets": []
            }
        """.trimIndent()

        val info = GitHubUpdateChecker.parseReleaseJson(json)
        assertNotNull(info)
        assertEquals("https://github.com/fayfi/PhotoOrganizer/releases/tag/v1.2.0", info!!.downloadUrl)
        assertFalse(info.hasDirectApkAsset)

        val result = GitHubUpdateChecker.evaluateRelease("1.2.0", json)
        assertTrue(result is UpdateCheckResult.UpToDate)
    }
}
