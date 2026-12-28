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
    fun buildUnifiedRecentList_mergesAndSortsDescendingAcrossApps() {
        val map = mapOf(
            "com.google.android.youtube.tv" to listOf(
                MediaHistoryItem("a", "com.google.android.youtube.tv", "Older YT", null, null, null, 1000L),
                MediaHistoryItem("b", "com.google.android.youtube.tv", "Newest YT", null, null, null, 5000L),
            ),
            "org.xbmc.kodi" to listOf(
                MediaHistoryItem("c", "org.xbmc.kodi", "Mid Kodi", null, null, null, 3000L),
            ),
        )
        val unified = MediaHistoryLogic.buildUnifiedRecentList(map)
        assertEquals(listOf("Newest YT", "Mid Kodi", "Older YT"), unified.map { it.title })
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
