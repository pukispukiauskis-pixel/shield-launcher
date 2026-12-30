package com.shieldlauncher.tv.config

import com.shieldlauncher.tv.BuildConfig
import com.shieldlauncher.tv.data.WallpaperCatalog

object LauncherDefaults {
    const val DOCK_SLOTS: Int = 6
    const val DEFAULT_MONOCHROME_DOCK: Boolean = true
    const val DEFAULT_BACKGROUND_VIDEO_MUTED: Boolean = true
    const val DEFAULT_ADAPTIVE_ACCENT: Boolean = true

    const val GITHUB_OWNER: String = BuildConfig.GITHUB_OWNER
    const val GITHUB_REPO: String = BuildConfig.GITHUB_REPO

    // Pasvalys, Lithuania (free Open-Meteo API, no API key required)
    const val WEATHER_CITY_NAME: String = "Pasvalys"
    const val WEATHER_LATITUDE: Double = 56.0604
    const val WEATHER_LONGITUDE: Double = 24.4036
}

enum class BackgroundMode {
    DEFAULT_VIDEO,
    UPLOADED_FILE,
    PURE_BLACK,
    CUSTOM_URI,
}

data class BackgroundSelection(
    val mode: BackgroundMode,
    val assetFileName: String = WallpaperCatalog.DEFAULT_WALLPAPER_FILE,
    val uploadedFileName: String? = null,
    val customUri: String? = null,
)
