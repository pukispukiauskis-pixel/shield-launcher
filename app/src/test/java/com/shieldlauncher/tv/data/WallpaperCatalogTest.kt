package com.shieldlauncher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class WallpaperCatalogTest {

    @Test
    fun formatDisplayName_cleansExtensionAndFormatsWordsAndAcronyms() {
        assertEquals("Sunset", WallpaperCatalog.formatDisplayName("sunset.mp4"))
        assertEquals("Cosmo", WallpaperCatalog.formatDisplayName("cosmo.mp4"))
        assertEquals("Cosmo HDR", WallpaperCatalog.formatDisplayName("cosmo hdr.mp4"))
        assertEquals("Mountain", WallpaperCatalog.formatDisplayName("mountain.mp4"))
        assertEquals("Night Sky 4K OLED", WallpaperCatalog.formatDisplayName("night_sky-4k_oled.MP4"))
    }

    @Test
    fun resolveValidAssetFileName_fallsBackGracefully() {
        val available = listOf(
            BundledWallpaper("cosmo.mp4", "Cosmo"),
            BundledWallpaper("sunset.mp4", "Sunset"),
        )
        assertEquals("cosmo.mp4", WallpaperCatalog.resolveValidAssetFileName("cosmo.mp4", available))
        assertEquals("sunset.mp4", WallpaperCatalog.resolveValidAssetFileName("deleted.mp4", available))
        assertEquals("sunset.mp4", WallpaperCatalog.resolveValidAssetFileName(null, available))
    }
}
