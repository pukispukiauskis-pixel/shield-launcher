package com.shieldlauncher.tv.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaHistoryStoreTest {

    @Test
    fun upsertAndPrune_deduplicatesByTitlePreservesArtAndCapsAtSix() {
        var list = emptyList<MediaHistoryItem>()
        for (i in 1..8) {
            val incoming = MediaHistoryItem(
                id = MediaHistoryLogic.buildItemId("com.stremio.one", "Episode $i"),
                packageName = "com.stremio.one",
                title = "Episode $i",
                subtitle = "Season 1",
                thumbPath = "/tmp/ep$i.jpg",
                artUri = null,
                timestampMs = i * 1000L,
            )
            val (kept, pruned) = MediaHistoryLogic.upsertAndPrune(list, incoming)
            list = kept
            if (i > 6) {
                assertEquals(1, pruned.size)
            }
        }

        assertEquals(6, list.size)
        assertEquals("Episode 8", list.first().title)
        assertEquals("Episode 3", list.last().title)

        // Playing "episode 4" again without artwork should move it to front and preserve prior thumbPath
        val replay = MediaHistoryItem(
            id = MediaHistoryLogic.buildItemId("com.stremio.one", "episode 4"),
            packageName = "com.stremio.one",
            title = "Episode 4",
            subtitle = null,
            thumbPath = null,
            artUri = null,
            timestampMs = 99_000L,
        )
        val (replayed, pruned) = MediaHistoryLogic.upsertAndPrune(list, replay)
        assertEquals(6, replayed.size)
        assertTrue(pruned.isEmpty())
        assertEquals("Episode 4", replayed.first().title)
        assertEquals("/tmp/ep4.jpg", replayed.first().thumbPath)
        assertEquals("Season 1", replayed.first().subtitle)
    }

    @Test
    fun serializeAndDeserialize_roundTripsCleanly() {
        val original = mapOf(
            "org.xbmc.kodi" to listOf(
                MediaHistoryItem(
                    id = "kodi_1",
                    packageName = "org.xbmc.kodi",
                    title = "Interstellar",
                    subtitle = "2014",
                    thumbPath = "/files/history_thumbs/kodi_1.jpg",
                    artUri = "https://example.com/poster.jpg",
                    timestampMs = 1700000000000L,
                    mediaId = "dQw4w9WgXcQ",
                    mediaUri = "https://example.com/watch/interstellar",
                ),
            ),
        )

        val json = MediaHistoryLogic.serialize(original)
        val restored = MediaHistoryLogic.deserialize(json)
        assertEquals(1, restored.size)
        val kodi = restored["org.xbmc.kodi"]!!
        assertEquals(1, kodi.size)
        assertEquals("Interstellar", kodi[0].title)
        assertEquals("2014", kodi[0].subtitle)
        assertEquals("/files/history_thumbs/kodi_1.jpg", kodi[0].thumbPath)
        assertEquals("https://example.com/poster.jpg", kodi[0].artUri)
        assertEquals("dQw4w9WgXcQ", kodi[0].mediaId)
        assertEquals("https://example.com/watch/interstellar", kodi[0].mediaUri)
    }

    @Test
    fun resolveDeepLinkUri_handlesExplicitUriYouTubeIdAndFallback() {
        val withExplicitUri = MediaHistoryItem(
            id = "1",
            packageName = "org.xbmc.kodi",
            title = "Movie",
            subtitle = null,
            thumbPath = null,
            artUri = null,
            timestampMs = 100L,
            mediaId = "ignored",
            mediaUri = "kodi://play/123",
        )
        assertEquals("kodi://play/123", MediaHistoryLogic.resolveDeepLinkUri(withExplicitUri))

        val smartTubeItem = MediaHistoryItem(
            id = "2",
            packageName = "com.teamsmart.videomanager.tv",
            title = "4K HDR Demo",
            subtitle = null,
            thumbPath = null,
            artUri = null,
            timestampMs = 200L,
            mediaId = "dQw4w9WgXcQ",
            mediaUri = null,
        )
        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            MediaHistoryLogic.resolveDeepLinkUri(smartTubeItem),
        )

        val nonYouTubeItem = smartTubeItem.copy(packageName = "com.stremio.one")
        assertNull(MediaHistoryLogic.resolveDeepLinkUri(nonYouTubeItem))

        val invalidLengthId = smartTubeItem.copy(mediaId = "short")
        assertNull(MediaHistoryLogic.resolveDeepLinkUri(invalidLengthId))
    }

    @Test
    fun historyForPackage_filtersStrictlyPerAppSortsDescendingAndCapsAtSix() {
        val smartTubeItems = (1..8).map { i ->
            MediaHistoryItem("st_$i", "org.smarttube.stable", "Video $i", null, null, null, i * 1000L)
        }
        val map = mapOf(
            "org.smarttube.stable" to smartTubeItems,
            "org.xbmc.kodi" to listOf(
                MediaHistoryItem("kodi_1", "org.xbmc.kodi", "Kodi Movie", null, null, null, 99_000L),
            ),
        )

        val filtered = MediaHistoryLogic.historyForPackage(map, "ORG.SMARTTUBE.STABLE")
        assertEquals(6, filtered.size)
        assertEquals(listOf("Video 8", "Video 7", "Video 6", "Video 5", "Video 4", "Video 3"), filtered.map { it.title })

        val empty = MediaHistoryLogic.historyForPackage(map, "com.netflix.ninja")
        assertTrue(empty.isEmpty())
    }

    @Test
    fun resolveLaunchPlan_prioritizesDeepLinkThenSmartTubeTitleSearchThenMainLaunch() {
        val withMediaId = MediaHistoryItem(
            id = "1",
            packageName = "org.smarttube.stable",
            title = "4K Nature",
            subtitle = null,
            thumbPath = null,
            artUri = null,
            timestampMs = 100L,
            mediaId = "dQw4w9WgXcQ",
            mediaUri = null,
        )
        assertEquals(
            MediaLaunchPlan.DeepLink("https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
            MediaHistoryLogic.resolveLaunchPlan(withMediaId),
        )

        val smartTubeNoId = withMediaId.copy(mediaId = null, title = "Lietuva 4K HDR")
        val searchPlan = MediaHistoryLogic.resolveLaunchPlan(smartTubeNoId)
        assertEquals(
            MediaLaunchPlan.YouTubeTitleSearch(
                query = "Lietuva 4K HDR",
                searchUrl = "https://www.youtube.com/results?search_query=Lietuva%204K%20HDR",
            ),
            searchPlan,
        )

        val kodiNoId = smartTubeNoId.copy(packageName = "org.xbmc.kodi")
        assertEquals(MediaLaunchPlan.AppMainLaunch, MediaHistoryLogic.resolveLaunchPlan(kodiNoId))
    }

    @Test
    fun mediaHistoryStatus_formatsGrantedAndMissingPermission() {
        val missing = MediaHistoryStatus(hasNotificationAccess = false, totalItems = 0, appsWithHistory = 0)
        assertEquals("Reikalingas leidimas (Notification Access)", missing.formatStatusLine())

        val granted = MediaHistoryStatus(hasNotificationAccess = true, totalItems = 7, appsWithHistory = 3)
        assertEquals("Aktyvuota · 7 įrašų (3 prog.)", granted.formatStatusLine())

        val cleared = MediaHistoryStatus(hasNotificationAccess = true, totalItems = 0, appsWithHistory = 0)
        assertEquals("Aktyvuota · 0 įrašų (0 prog.)", cleared.formatStatusLine())
    }
}
