package com.shieldlauncher.tv.data

import androidx.compose.ui.graphics.Color

/**
 * Pure-Kotlin resolver for OLED-friendly, high-contrast Adaptive Accent colors.
 *
 * Priority order:
 * 1. Disabled -> classic warm orange (`#FF8C24`)
 * 2. Active weather override (`STORM`, `SNOW`, `RAIN`, `FOG`)
 * 3. Seasonal fallback by month (`1..12`)
 */
object AdaptiveAccentLogic {

    const val CLASSIC_ORANGE_ARGB: Long = 0xFFFF8C24L

    // Weather override palette (high-contrast on dark OLED surfaces)
    const val WEATHER_STORM_ARGB: Long = 0xFF38BDF8L // Electric Blue
    const val WEATHER_SNOW_ARGB: Long = 0xFF7DD3FCL  // Ice Blue
    const val WEATHER_RAIN_ARGB: Long = 0xFF60A5FAL  // Cool Steel Blue
    const val WEATHER_FOG_ARGB: Long = 0xFFCBD5E1L   // Soft Silver Mist

    // Seasonal fallback palette (clear / cloudy / offline)
    const val SEASON_WINTER_ARGB: Long = 0xFF7DD3FCL // Ice Blue (12, 01, 02)
    const val SEASON_SPRING_ARGB: Long = 0xFF34D399L // Fresh Emerald (03, 04, 05)
    const val SEASON_SUMMER_ARGB: Long = 0xFFFBBF24L // Warm Gold (06, 07, 08)
    const val SEASON_AUTUMN_ARGB: Long = 0xFFF97316L // Warm Amber (09, 10, 11)

    fun resolveAccentArgb(
        enabled: Boolean,
        month1To12: Int,
        weather: DynamicWeatherTag?,
    ): Long {
        if (!enabled) return CLASSIC_ORANGE_ARGB

        if (weather != null) {
            return when (weather) {
                DynamicWeatherTag.STORM -> WEATHER_STORM_ARGB
                DynamicWeatherTag.SNOW -> WEATHER_SNOW_ARGB
                DynamicWeatherTag.RAIN -> WEATHER_RAIN_ARGB
                DynamicWeatherTag.FOG -> WEATHER_FOG_ARGB
            }
        }

        return when (month1To12.coerceIn(1, 12)) {
            12, 1, 2 -> SEASON_WINTER_ARGB
            3, 4, 5 -> SEASON_SPRING_ARGB
            6, 7, 8 -> SEASON_SUMMER_ARGB
            else -> SEASON_AUTUMN_ARGB // 9, 10, 11
        }
    }

    fun resolveAccentColor(
        enabled: Boolean,
        month1To12: Int,
        weather: DynamicWeatherTag?,
    ): Color {
        return Color(resolveAccentArgb(enabled, month1To12, weather))
    }

    fun mapWeatherConditionToTag(condition: WeatherCondition?): DynamicWeatherTag? = when (condition) {
        WeatherCondition.THUNDERSTORM -> DynamicWeatherTag.STORM
        WeatherCondition.SNOW -> DynamicWeatherTag.SNOW
        WeatherCondition.DRIZZLE, WeatherCondition.RAIN -> DynamicWeatherTag.RAIN
        WeatherCondition.FOG -> DynamicWeatherTag.FOG
        else -> null
    }

    fun describeActiveAccentLt(
        enabled: Boolean,
        month1To12: Int,
        weather: DynamicWeatherTag?,
    ): String {
        if (!enabled) return "Klasikinė oranžinė"

        if (weather != null) {
            return when (weather) {
                DynamicWeatherTag.STORM -> "Audra · Elektrinė mėlyna"
                DynamicWeatherTag.SNOW -> "Sniegas · Ledinė mėlyna"
                DynamicWeatherTag.RAIN -> "Lietus · Plieno mėlyna"
                DynamicWeatherTag.FOG -> "Rūkas · Sidabrinė"
            }
        }

        return when (month1To12.coerceIn(1, 12)) {
            12, 1, 2 -> "Žiema · Ledinė mėlyna"
            3, 4, 5 -> "Pavasaris · Smaragdinė"
            6, 7, 8 -> "Vasara · Šilta auksinė"
            else -> "Ruduo · Šilta gintarinė"
        }
    }
}
