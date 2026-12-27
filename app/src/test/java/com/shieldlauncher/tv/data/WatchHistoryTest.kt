package com.shieldlauncher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchHistoryTest {

    @Test
    fun computeProgressFraction_handlesEdgeCases() {
        assertNull(WatchHistoryHelper.computeProgressFraction(0L, 1000L))
        assertNull(WatchHistoryHelper.computeProgressFraction(500L, 0L))
        assertEquals(0.5f, WatchHistoryHelper.computeProgressFraction(500L, 1000L)!!, 0.001f)
        assertEquals(1.0f, WatchHistoryHelper.computeProgressFraction(1500L, 1000L)!!, 0.001f)
    }

    @Test
    fun extractPackageFromIntentUri_extractsPackageOrComponent() {
        assertEquals(
            "com.google.android.youtube.tv",
            WatchHistoryHelper.extractPackageFromIntentUri(
                "intent://watch?v=abc#Intent;scheme=https;package=com.google.android.youtube.tv;end",
            ),
        )
        assertEquals(
            "org.xbmc.kodi",
            WatchHistoryHelper.extractPackageFromIntentUri(
                "intent://play/1#Intent;component=org.xbmc.kodi/.Splash;end",
            ),
        )
        assertNull(WatchHistoryHelper.extractPackageFromIntentUri("https://example.com/video"))
    }

    @Test
    fun groupAndDeduplicate_normalizesPackageAndPrioritizesWatchNext() {
        val items = listOf(
            WatchHistoryItem(
                id = "pv_1",
                packageName = "Com.Stremio.One ",
                title = "Dune: Part Two",
                subtitle = null,
                posterUri = "https://example.com/dune.jpg",
                intentUri = "stremio://detail/movie/tt15239678",
                progressFraction = null,
                isWatchNext = false,
                sortKey = 100L,
            ),
            WatchHistoryItem(
                id = "wn_1",
                packageName = "com.stremio.one",
                title = "Dune: Part Two",
                subtitle = null,
                posterUri = "https://example.com/dune.jpg",
                intentUri = "stremio://detail/movie/tt15239678",
                progressFraction = 0.42f,
                isWatchNext = true,
                sortKey = 2000L,
            ),
            WatchHistoryItem(
                id = "wn_2",
                packageName = "com.stremio.one",
                title = "Severance",
                subtitle = "S2E04",
                posterUri = "https://example.com/sev.jpg",
                intentUri = "stremio://detail/series/tt11280740",
                progressFraction = 0.75f,
                isWatchNext = true,
                sortKey = 5000L,
            ),
        )

        val grouped = WatchHistoryHelper.groupAndDeduplicate(items)
        val stremio = grouped["com.stremio.one"]!!
        assertEquals(2, stremio.size)
        assertEquals("Severance", stremio[0].title)
        assertEquals("Dune: Part Two", stremio[1].title)
        assertTrue(stremio[1].isWatchNext)
    }

    @Test
    fun diagnosticsStatusLine_reportsBlockedAndCountsClearly() {
        val blocked = WatchHistoryDiagnostics(blockedByPermissions = true)
        assertTrue(blocked.formatStatusLine().contains("ACCESS_ALL_EPG_DATA"))

        val populated = WatchHistoryDiagnostics(
            watchNextCount = 2,
            previewChannelsCount = 4,
            previewProgramsCount = 18,
            matchedAppsCount = 3,
        )
        assertEquals("Watch Next: 2 · Kanalai: 4 · Programos: 18 (3 prog.)", populated.formatStatusLine())
    }
}
