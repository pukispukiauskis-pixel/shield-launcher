package com.shieldlauncher.tv.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateLogicTest {

    @Test
    fun versionComparator_detectsNewerVersions() {
        assertTrue(VersionComparator.isNewer("v1.0.1", "1.0.0"))
        assertTrue(VersionComparator.isNewer("v1.0.3", "1.0.2"))
        assertTrue(VersionComparator.isNewer("v1.0.4", "1.0.3"))
        assertTrue(VersionComparator.isNewer("v1.0.5", "1.0.4"))
        assertTrue(VersionComparator.isNewer("v1.0.6", "1.0.5"))
        assertTrue(VersionComparator.isNewer("v1.0.7", "1.0.6"))
        assertTrue(VersionComparator.isNewer("v1.0.8", "1.0.7"))
        assertTrue(VersionComparator.isNewer("v1.0.9", "1.0.8"))
        assertTrue(VersionComparator.isNewer("v1.0.10", "1.0.9"))
        assertTrue(VersionComparator.isNewer("v1.0.11", "1.0.10"))
        assertTrue(VersionComparator.isNewer("v1.0.12", "1.0.11"))
        assertTrue(VersionComparator.isNewer("v1.0.13", "1.0.12"))
        assertTrue(VersionComparator.isNewer("v1.0.14", "1.0.13"))
        assertTrue(VersionComparator.isNewer("v1.0.15", "1.0.14"))
        assertTrue(VersionComparator.isNewer("v1.0.16", "1.0.15"))
        assertTrue(VersionComparator.isNewer("v1.0.17", "1.0.16"))
        assertTrue(VersionComparator.isNewer("v1.0.18", "1.0.17"))
        assertTrue(VersionComparator.isNewer("v1.1.0", "1.0.18"))
        assertTrue(VersionComparator.isNewer("v2.0.0", "1.9.9"))
        assertTrue(VersionComparator.isNewer("v1.10.0", "1.2.0"))
        assertTrue(VersionComparator.isNewer("v1.0.0", "1.0.0-debug"))
    }

    @Test
    fun versionComparator_rejectsSameOrOlderVersions() {
        assertFalse(VersionComparator.isNewer("v1.0.0", "1.0.0"))
        assertFalse(VersionComparator.isNewer("1.0.0", "v1.0.0"))
        assertFalse(VersionComparator.isNewer("v0.9.9", "1.0.0"))
        assertFalse(VersionComparator.isNewer("v1.2.0", "1.2.1"))
    }

    @Test
    fun releaseParser_extractsSignedApkAsset() {
        val sampleJson = """
            {
              "tag_name": "v1.1.0",
              "name": "Shield Launcher v1.1.0",
              "draft": false,
              "html_url": "https://github.com/pukispukiauskis-pixel/shield-launcher/releases/tag/v1.1.0",
              "body": "Initial polish release",
              "assets": [
                {
                  "name": "notes.txt",
                  "size": 120,
                  "browser_download_url": "https://example.com/notes.txt"
                },
                {
                  "name": "shield-launcher-v1.1.0-release.apk",
                  "size": 5242880,
                  "browser_download_url": "https://github.com/pukispukiauskis-pixel/shield-launcher/releases/download/v1.1.0/shield-launcher-v1.1.0-release.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubReleaseParser.parseLatestRelease(sampleJson)
        assertNotNull(parsed)
        assertEquals("v1.1.0", parsed!!.tagName)
        assertEquals("1.1.0", parsed.versionName)
        assertEquals("shield-launcher-v1.1.0-release.apk", parsed.apkName)
        assertEquals(5242880L, parsed.apkSizeBytes)
        assertTrue(parsed.apkDownloadUrl.endsWith(".apk"))
    }

    @Test
    fun releaseParser_ignoresDraftsAndReleasesWithoutApk() {
        val draftJson = """
            {
              "tag_name": "v1.2.0",
              "draft": true,
              "assets": [
                { "name": "app.apk", "browser_download_url": "https://example.com/app.apk" }
              ]
            }
        """.trimIndent()
        assertNull(GitHubReleaseParser.parseLatestRelease(draftJson))

        val noApkJson = """
            {
              "tag_name": "v1.2.0",
              "draft": false,
              "assets": [
                { "name": "checksums.txt", "browser_download_url": "https://example.com/checksums.txt" }
              ]
            }
        """.trimIndent()
        assertNull(GitHubReleaseParser.parseLatestRelease(noApkJson))
    }
}
