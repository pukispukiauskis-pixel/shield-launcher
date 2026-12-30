package com.shieldlauncher.tv.data

import android.content.Context
import android.content.SharedPreferences
import com.shieldlauncher.tv.config.BackgroundMode
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.config.LauncherDefaults

class LauncherPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // --- Background & Appearance settings ---

    fun isMonochromeDockEnabled(): Boolean {
        return prefs.getBoolean(KEY_MONOCHROME_DOCK, LauncherDefaults.DEFAULT_MONOCHROME_DOCK)
    }

    fun setMonochromeDockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MONOCHROME_DOCK, enabled).apply()
    }

    fun isBackgroundVideoMuted(): Boolean {
        return prefs.getBoolean(KEY_BACKGROUND_VIDEO_MUTED, LauncherDefaults.DEFAULT_BACKGROUND_VIDEO_MUTED)
    }

    fun setBackgroundVideoMuted(muted: Boolean) {
        prefs.edit().putBoolean(KEY_BACKGROUND_VIDEO_MUTED, muted).apply()
    }

    fun isAdaptiveAccentEnabled(): Boolean {
        return prefs.getBoolean(KEY_ADAPTIVE_ACCENT, LauncherDefaults.DEFAULT_ADAPTIVE_ACCENT)
    }

    fun setAdaptiveAccentEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ADAPTIVE_ACCENT, enabled).apply()
    }

    // --- Dynamic Wallpapers (12 months + sunrise/sunset + live Open-Meteo weather) ---

    fun isDynamicWallpapersEnabled(): Boolean {
        return prefs.getBoolean(KEY_DYNAMIC_WALLPAPERS_ENABLED, false)
    }

    fun setDynamicWallpapersEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_WALLPAPERS_ENABLED, enabled).apply()
    }

    fun getDynamicCityName(): String {
        return prefs.getString(KEY_DYNAMIC_CITY_NAME, LauncherDefaults.WEATHER_CITY_NAME)
            ?.takeIf { it.isNotBlank() }
            ?: LauncherDefaults.WEATHER_CITY_NAME
    }

    fun getDynamicLatitude(): Double {
        return java.lang.Double.longBitsToDouble(
            prefs.getLong(
                KEY_DYNAMIC_LATITUDE_BITS,
                java.lang.Double.doubleToRawLongBits(LauncherDefaults.WEATHER_LATITUDE),
            ),
        )
    }

    fun getDynamicLongitude(): Double {
        return java.lang.Double.longBitsToDouble(
            prefs.getLong(
                KEY_DYNAMIC_LONGITUDE_BITS,
                java.lang.Double.doubleToRawLongBits(LauncherDefaults.WEATHER_LONGITUDE),
            ),
        )
    }

    fun saveDynamicCity(displayName: String, latitude: Double, longitude: Double) {
        prefs.edit()
            .putString(KEY_DYNAMIC_CITY_NAME, displayName)
            .putLong(KEY_DYNAMIC_LATITUDE_BITS, java.lang.Double.doubleToRawLongBits(latitude))
            .putLong(KEY_DYNAMIC_LONGITUDE_BITS, java.lang.Double.doubleToRawLongBits(longitude))
            // Clear cached weather so the new city fetches fresh weather immediately
            .remove(KEY_DYNAMIC_WEATHER_FETCHED_AT)
            .apply()
    }

    fun getCachedDynamicWeather(): DynamicWeatherSnapshot? {
        val fetchedAt = prefs.getLong(KEY_DYNAMIC_WEATHER_FETCHED_AT, 0L)
        if (fetchedAt <= 0L) return null
        val code = prefs.getInt(KEY_DYNAMIC_WEATHER_CODE, -1)
        if (code < 0) return null
        val isDay = prefs.getBoolean(KEY_DYNAMIC_WEATHER_IS_DAY, true)
        return DynamicWeatherSnapshot(
            weatherCode = code,
            isDay = isDay,
            fetchedAtMs = fetchedAt,
        )
    }

    fun saveCachedDynamicWeather(snapshot: DynamicWeatherSnapshot) {
        prefs.edit()
            .putInt(KEY_DYNAMIC_WEATHER_CODE, snapshot.weatherCode)
            .putBoolean(KEY_DYNAMIC_WEATHER_IS_DAY, snapshot.isDay)
            .putLong(KEY_DYNAMIC_WEATHER_FETCHED_AT, snapshot.fetchedAtMs)
            .apply()
    }

    fun getBackgroundSelection(): BackgroundSelection {
        val rawMode = prefs.getString(KEY_BACKGROUND_MODE, BackgroundMode.DEFAULT_VIDEO.name)
        val mode = when (rawMode) {
            "DEFAULT_GIF", "DEFAULT_STORM", "DEFAULT_VIDEO", null, "" -> BackgroundMode.DEFAULT_VIDEO
            else -> runCatching { BackgroundMode.valueOf(rawMode) }
                .getOrDefault(BackgroundMode.DEFAULT_VIDEO)
        }
        val assetFile = prefs.getString(KEY_WALLPAPER_ASSET, WallpaperCatalog.DEFAULT_WALLPAPER_FILE)
            ?.takeIf { it.isNotBlank() }
            ?: WallpaperCatalog.DEFAULT_WALLPAPER_FILE
        val uploadedFile = prefs.getString(KEY_WALLPAPER_UPLOADED, null)?.takeIf { it.isNotBlank() }
        val uri = prefs.getString(KEY_WALLPAPER_URI, null)?.takeIf { it.isNotBlank() }
        return when {
            mode == BackgroundMode.UPLOADED_FILE && uploadedFile == null ->
                BackgroundSelection(mode = BackgroundMode.DEFAULT_VIDEO, assetFileName = assetFile)

            mode == BackgroundMode.CUSTOM_URI && uri == null ->
                BackgroundSelection(mode = BackgroundMode.DEFAULT_VIDEO, assetFileName = assetFile)

            else -> BackgroundSelection(
                mode = mode,
                assetFileName = assetFile,
                uploadedFileName = uploadedFile,
                customUri = uri,
            )
        }
    }

    fun setBackgroundSelection(selection: BackgroundSelection) {
        prefs.edit()
            .putString(KEY_BACKGROUND_MODE, selection.mode.name)
            .putString(KEY_WALLPAPER_ASSET, selection.assetFileName)
            .putString(KEY_WALLPAPER_UPLOADED, selection.uploadedFileName?.takeIf { it.isNotBlank() })
            .putString(KEY_WALLPAPER_URI, selection.customUri?.takeIf { it.isNotBlank() })
            .apply()
    }

    // --- Hidden apps ---

    fun getHiddenPackages(): Set<String> {
        return prefs.getStringSet(KEY_HIDDEN_PACKAGES, emptySet())
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()
    }

    fun hidePackage(packageName: String) {
        val updated = getHiddenPackages().toMutableSet().apply { add(packageName) }
        prefs.edit().putStringSet(KEY_HIDDEN_PACKAGES, updated).apply()
    }

    fun unhidePackage(packageName: String) {
        val updated = getHiddenPackages().toMutableSet().apply { remove(packageName) }
        prefs.edit().putStringSet(KEY_HIDDEN_PACKAGES, updated).apply()
    }

    fun clearHiddenPackages() {
        prefs.edit().putStringSet(KEY_HIDDEN_PACKAGES, emptySet()).apply()
    }

    // --- Dock & All Apps Drawer ordering ---

    fun hasCustomizedDock(): Boolean = prefs.getBoolean(KEY_DOCK_CUSTOMIZED, false)

    fun getPinnedPackages(): List<String> = readOrderedList(KEY_DOCK_PACKAGES)

    fun savePinnedPackages(packages: List<String>) {
        val cleaned = packages.filter { it.isNotBlank() }.distinct().take(LauncherDefaults.DOCK_SLOTS)
        prefs.edit()
            .putString(KEY_DOCK_PACKAGES, cleaned.joinToString(SEPARATOR))
            .putBoolean(KEY_DOCK_CUSTOMIZED, true)
            .apply()
    }

    fun getGridOrderPackages(): List<String> = readOrderedList(KEY_GRID_ORDER)

    fun saveGridOrderPackages(packages: List<String>) {
        val cleaned = packages.filter { it.isNotBlank() }.distinct()
        prefs.edit()
            .putString(KEY_GRID_ORDER, cleaned.joinToString(SEPARATOR))
            .apply()
    }

    fun resolveDockApps(allInstalled: List<AppInfo>): List<AppInfo> {
        val hidden = getHiddenPackages()
        val visible = allInstalled.filterNot { it.packageName in hidden }
        val byPackage = visible.associateBy { it.packageName }

        if (!hasCustomizedDock()) {
            val leanbackFirst = visible.sortedByDescending { it.isLeanback }
            return leanbackFirst.take(LauncherDefaults.DOCK_SLOTS)
        }

        return getPinnedPackages()
            .mapNotNull { byPackage[it] }
            .take(LauncherDefaults.DOCK_SLOTS)
    }

    fun resolveVisibleDrawerApps(allInstalled: List<AppInfo>): List<AppInfo> {
        val hidden = getHiddenPackages()
        val visible = allInstalled.filterNot { it.packageName in hidden }

        val savedOrder = getGridOrderPackages()
        if (savedOrder.isEmpty()) return visible

        val byPackage = visible.associateBy { it.packageName }
        val ordered = mutableListOf<AppInfo>()
        val seen = HashSet<String>()

        for (pkg in savedOrder) {
            val app = byPackage[pkg]
            if (app != null && seen.add(pkg)) {
                ordered.add(app)
            }
        }
        for (app in visible) {
            if (seen.add(app.packageName)) {
                ordered.add(app)
            }
        }
        return ordered
    }

    fun resolveHiddenApps(allInstalled: List<AppInfo>): List<AppInfo> {
        val hidden = getHiddenPackages()
        return allInstalled
            .filter { it.packageName in hidden }
            .sortedBy { it.label.lowercase() }
    }

    fun pinToDock(packageName: String, currentDock: List<AppInfo>) {
        val existing = currentDock.map { it.packageName }.toMutableList()
        if (existing.contains(packageName)) return
        if (existing.size >= LauncherDefaults.DOCK_SLOTS) {
            existing.removeAt(existing.lastIndex)
        }
        existing.add(packageName)
        savePinnedPackages(existing)
    }

    fun unpinFromDock(packageName: String, currentDock: List<AppInfo>) {
        val updated = currentDock.map { it.packageName }.filterNot { it == packageName }
        savePinnedPackages(updated)
    }

    private fun readOrderedList(key: String): List<String> {
        val raw = prefs.getString(key, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(SEPARATOR).filter { it.isNotBlank() }.distinct()
    }

    companion object {
        private const val PREFS_NAME = "shield_launcher_prefs"
        private const val KEY_DOCK_PACKAGES = "dock_packages"
        private const val KEY_DOCK_CUSTOMIZED = "dock_customized"
        private const val KEY_GRID_ORDER = "grid_order_packages"
        private const val KEY_HIDDEN_PACKAGES = "hidden_packages"
        private const val KEY_BACKGROUND_MODE = "background_mode"
        private const val KEY_WALLPAPER_ASSET = "wallpaper_asset_file"
        private const val KEY_WALLPAPER_UPLOADED = "wallpaper_uploaded_file"
        private const val KEY_WALLPAPER_URI = "wallpaper_uri"
        private const val KEY_MONOCHROME_DOCK = "monochrome_dock"
        private const val KEY_BACKGROUND_VIDEO_MUTED = "background_video_muted"
        private const val KEY_ADAPTIVE_ACCENT = "adaptive_accent_enabled"
        private const val KEY_DYNAMIC_WALLPAPERS_ENABLED = "dynamic_wallpapers_enabled"
        private const val KEY_DYNAMIC_CITY_NAME = "dynamic_city_name"
        private const val KEY_DYNAMIC_LATITUDE_BITS = "dynamic_latitude_bits"
        private const val KEY_DYNAMIC_LONGITUDE_BITS = "dynamic_longitude_bits"
        private const val KEY_DYNAMIC_WEATHER_CODE = "dynamic_weather_code"
        private const val KEY_DYNAMIC_WEATHER_IS_DAY = "dynamic_weather_is_day"
        private const val KEY_DYNAMIC_WEATHER_FETCHED_AT = "dynamic_weather_fetched_at"
        private const val SEPARATOR = "|"
    }
}
