package com.shieldlauncher.tv.data

import java.util.Locale

enum class DayPeriod(
    val tag: String,
    val displayNameLt: String,
) {
    DAY("day", "Diena"),
    NIGHT("night", "Vakaras"),
}

enum class DynamicWeatherTag(
    val tag: String,
    val displayNameLt: String,
) {
    STORM("storm", "Audra"),
    SNOW("snow", "Sniegas"),
    RAIN("rain", "Lietus"),
    FOG("fog", "Rūkas"),
}

data class DynamicWallpaperUiState(
    val enabled: Boolean = false,
    val cityName: String = "",
    val hasStoragePermission: Boolean = false,
    val detectedFileCount: Int = 0,
    val stateSummary: String = "",
    val matchedFileName: String? = null,
    val isRefreshing: Boolean = false,
    val isSavingCity: Boolean = false,
    val cityFeedback: String? = null,
    val cityFeedbackIsError: Boolean = false,
)

/**
 * Pure, unit-testable resolution logic for the 12-month + sunrise/sunset + live-weather
 * Dynamic Wallpaper System.
 */
object DynamicWallpaperLogic {

    /** Supported extensions in exact preference order (video preferred over static images). */
    val SUPPORTED_EXTENSIONS: List<String> = listOf("mp4", "webp", "jpg", "jpeg", "png")

    private val SUPPORTED_EXTENSION_SET: Set<String> = SUPPORTED_EXTENSIONS.toSet()

    fun isSupportedFileName(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in SUPPORTED_EXTENSION_SET
    }

    fun isVideoFileName(fileName: String): Boolean {
        return fileName.endsWith(".mp4", ignoreCase = true)
    }

    fun countSupportedFiles(fileNames: Collection<String>): Int {
        return fileNames.count(::isSupportedFileName)
    }

    /**
     * Maps Open-Meteo WMO weather codes to dynamic wallpaper weather tags:
     * - storm: 95, 96, 99
     * - snow: 71, 73, 75, 77, 85, 86
     * - rain: 51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82
     * - fog: 45, 48
     * - null (no weather override): all other codes / clear / cloudy
     */
    fun mapWmoCodeToWeatherTag(wmoCode: Int?): DynamicWeatherTag? = when (wmoCode) {
        95, 96, 99 -> DynamicWeatherTag.STORM
        71, 73, 75, 77, 85, 86 -> DynamicWeatherTag.SNOW
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> DynamicWeatherTag.RAIN
        45, 48 -> DynamicWeatherTag.FOG
        else -> null
    }

    /**
     * Offline fallback when no cached or live Open-Meteo `is_day` value is available:
     * 07:00..19:59 -> DAY, otherwise NIGHT.
     */
    fun periodFromLocalHour(hourOfDay: Int): DayPeriod {
        return if (hourOfDay in 7..19) DayPeriod.DAY else DayPeriod.NIGHT
    }

    fun resolveDayPeriod(isDayFromApi: Boolean?, localHourOfDay: Int): DayPeriod {
        return when (isDayFromApi) {
            true -> DayPeriod.DAY
            false -> DayPeriod.NIGHT
            null -> periodFromLocalHour(localHourOfDay)
        }
    }

    fun formatMonthTwoDigits(month1To12: Int): String {
        return month1To12.coerceIn(1, 12).toString().padStart(2, '0')
    }

    fun formatStateSummary(
        month1To12: Int,
        period: DayPeriod,
        weather: DynamicWeatherTag?,
    ): String {
        val mm = formatMonthTwoDigits(month1To12)
        return if (weather != null) {
            "$mm • ${period.displayNameLt} • ${weather.displayNameLt}"
        } else {
            "$mm • ${period.displayNameLt}"
        }
    }

    /**
     * Exact 7 external base-name priority levels (level 8 is the built-in default wallpaper):
     * 1) {MM}_{period}_{weather}
     * 2) {MM}_{weather}
     * 3) {period}_{weather}
     * 4) {weather}
     * 5) {MM}_{period}
     * 6) {MM}
     * 7) {period}
     */
    fun buildPriorityBaseNames(
        month1To12: Int,
        period: DayPeriod,
        weather: DynamicWeatherTag?,
    ): List<String> {
        val mm = formatMonthTwoDigits(month1To12)
        val p = period.tag
        val w = weather?.tag
        return buildList {
            if (w != null) {
                add("${mm}_${p}_${w}")
                add("${mm}_${w}")
                add("${p}_${w}")
                add(w)
            }
            add("${mm}_${p}")
            add(mm)
            add(p)
        }
    }

    /**
     * Resolves the highest-priority matching filename from [availableFileNames] using
     * case-insensitive matching and `.mp4` > `.webp` > `.jpg` > `.jpeg` > `.png` precedence.
     *
     * Returns the original filesystem filename (preserving exact case for file opening),
     * or `null` (level 8: fall back to the built-in default wallpaper).
     */
    fun resolveBestMatchingFileName(
        availableFileNames: Collection<String>,
        month1To12: Int,
        period: DayPeriod,
        weather: DynamicWeatherTag?,
    ): String? {
        if (availableFileNames.isEmpty()) return null

        val normalizedToOriginal = LinkedHashMap<String, String>(availableFileNames.size)
        for (rawName in availableFileNames) {
            if (!isSupportedFileName(rawName)) continue
            val lower = rawName.trim().lowercase(Locale.ROOT)
            normalizedToOriginal.putIfAbsent(lower, rawName)
        }
        if (normalizedToOriginal.isEmpty()) return null

        val priorityBaseNames = buildPriorityBaseNames(month1To12, period, weather)
        for (baseName in priorityBaseNames) {
            for (ext in SUPPORTED_EXTENSIONS) {
                val match = normalizedToOriginal["$baseName.$ext"]
                if (match != null) return match
            }
        }
        return null
    }
}
