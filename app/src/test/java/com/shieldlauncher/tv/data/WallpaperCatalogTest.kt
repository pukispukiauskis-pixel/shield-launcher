package com.shieldlauncher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperCatalogTest {

    @Test
    fun formatDisplayName_cleansExtensionAndFormatsWordsAndAcronyms() {
        assertEquals("Sunset", WallpaperCatalog.formatDisplayName("sunset.mp4"))
        assertEquals("Cosmo", WallpaperCatalog.formatDisplayName("cosmo.mp4"))
        assertEquals("Cosmo HDR", WallpaperCatalog.formatDisplayName("cosmo hdr.mp4"))
        assertEquals("Mountain", WallpaperCatalog.formatDisplayName("mountain.mp4"))
        assertEquals("Night Sky 4K OLED", WallpaperCatalog.formatDisplayName("night_sky-4k_oled.MP4"))
        assertEquals("Ocean View", WallpaperCatalog.formatDisplayName("ocean_view.jpg"))
        assertEquals("Forest Mist", WallpaperCatalog.formatDisplayName("forest-mist.PNG"))
    }

    @Test
    fun supportedExtensions_acceptMp4JpgPngOnly() {
        assertTrue(WallpaperCatalog.isSupportedWallpaperFile("clip.mp4"))
        assertTrue(WallpaperCatalog.isSupportedWallpaperFile("photo.JPG"))
        assertTrue(WallpaperCatalog.isSupportedWallpaperFile("photo.jpeg"))
        assertTrue(WallpaperCatalog.isSupportedWallpaperFile("bg.png"))
        assertFalse(WallpaperCatalog.isSupportedWallpaperFile("payload.apk"))
        assertFalse(WallpaperCatalog.isSupportedWallpaperFile("script.sh"))
    }

    @Test
    fun resolveValidAssetFileName_fallsBackGracefully() {
        val available = listOf(
            WallpaperEntry("cosmo.mp4", "Cosmo", WallpaperSourceType.BUNDLED_ASSET, isVideo = true),
            WallpaperEntry("sunset.mp4", "Sunset", WallpaperSourceType.BUNDLED_ASSET, isVideo = true),
        )
        assertEquals("cosmo.mp4", WallpaperCatalog.resolveValidAssetFileName("cosmo.mp4", available))
        assertEquals("sunset.mp4", WallpaperCatalog.resolveValidAssetFileName("deleted.mp4", available))
        assertEquals("sunset.mp4", WallpaperCatalog.resolveValidAssetFileName(null, available))
    }
}
