package com.shieldlauncher.tv.data

import android.content.Context
import android.content.SharedPreferences
import com.shieldlauncher.tv.config.BackgroundMode
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.config.LauncherDefaults

class LauncherPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // --- Background settings ---

    fun getBackgroundSelection(): BackgroundSelection {
        val rawMode = prefs.getString(KEY_BACKGROUND_MODE, BackgroundMode.DEFAULT_GIF.name)
        val mode = runCatching { BackgroundMode.valueOf(rawMode.orEmpty()) }
            .getOrDefault(BackgroundMode.DEFAULT_GIF)
        val uri = prefs.getString(KEY_WALLPAPER_URI, null)?.takeIf { it.isNotBlank() }
        return if (mode == BackgroundMode.CUSTOM_URI && uri == null) {
            BackgroundSelection(BackgroundMode.DEFAULT_GIF)
        } else {
            BackgroundSelection(mode = mode, customUri = uri)
        }
    }

    fun setBackgroundSelection(selection: BackgroundSelection) {
        prefs.edit()
            .putString(KEY_BACKGROUND_MODE, selection.mode.name)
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

    // --- Dock & Grid ordering ---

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

    fun resolveGridApps(allInstalled: List<AppInfo>, dockApps: List<AppInfo>): List<AppInfo> {
        val hidden = getHiddenPackages()
        val dockSet = dockApps.mapTo(HashSet()) { it.packageName }
        val remaining = allInstalled.filter {
            it.packageName !in hidden && it.packageName !in dockSet
        }

        val savedOrder = getGridOrderPackages()
        if (savedOrder.isEmpty()) return remaining

        val byPackage = remaining.associateBy { it.packageName }
        val ordered = mutableListOf<AppInfo>()
        val seen = HashSet<String>()

        for (pkg in savedOrder) {
            val app = byPackage[pkg]
            if (app != null && seen.add(pkg)) {
                ordered.add(app)
            }
        }
        for (app in remaining) {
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
        private const val KEY_WALLPAPER_URI = "wallpaper_uri"
        private const val SEPARATOR = "|"
    }
}
