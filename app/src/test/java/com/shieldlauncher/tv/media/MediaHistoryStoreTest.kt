package com.shieldlauncher.tv.media

import org.junit.Assert.assertEquals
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
