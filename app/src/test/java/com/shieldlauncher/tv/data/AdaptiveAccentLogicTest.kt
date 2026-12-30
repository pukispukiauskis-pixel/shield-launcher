package com.shieldlauncher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdaptiveAccentLogicTest {

    @Test
    fun disabledAdaptiveAccent_alwaysReturnsClassicOrange() {
        assertEquals(
            AdaptiveAccentLogic.CLASSIC_ORANGE_ARGB,
            AdaptiveAccentLogic.resolveAccentArgb(
                enabled = false,
                month1To12 = 1,
                weather = DynamicWeatherTag.STORM,
            ),
        )
        assertEquals(
            AdaptiveAccentLogic.CLASSIC_ORANGE_ARGB,
            AdaptiveAccentLogic.resolveAccentArgb(
                enabled = false,
                month1To12 = 4,
                weather = null,
            ),
        )
        assertEquals(
            "Klasikinė oranžinė",
            AdaptiveAccentLogic.describeActiveAccentLt(enabled = false, month1To12 = 7, weather = DynamicWeatherTag.RAIN),
        )
    }

    @Test
    fun weatherOverride_takesPriorityOverAllSeasons() {
        // Spring (April) + Storm -> Electric Blue (not Emerald)
        assertEquals(
            AdaptiveAccentLogic.WEATHER_STORM_ARGB,
            AdaptiveAccentLogic.resolveAccentArgb(enabled = true, month1To12 = 4, weather = DynamicWeatherTag.STORM),
        )
        // Summer (July) + Snow -> Ice Blue (not Gold)
        assertEquals(
            AdaptiveAccentLogic.WEATHER_SNOW_ARGB,
            AdaptiveAccentLogic.resolveAccentArgb(enabled = true, month1To12 = 7, weather = DynamicWeatherTag.SNOW),
        )
        // Autumn (October) + Rain -> Cool Steel Blue (not Amber)
        assertEquals(
            AdaptiveAccentLogic.WEATHER_RAIN_ARGB,
            AdaptiveAccentLogic.resolveAccentArgb(enabled = true, month1To12 = 10, weather = DynamicWeatherTag.RAIN),
        )
        // Winter (January) + Fog -> Soft Silver Mist (not Ice Blue)
        assertEquals(
            AdaptiveAccentLogic.WEATHER_FOG_ARGB,
            AdaptiveAccentLogic.resolveAccentArgb(enabled = true, month1To12 = 1, weather = DynamicWeatherTag.FOG),
        )
    }

    @Test
    fun seasonalFallback_mapsAllTwelveMonthsToFourSeasons() {
        // Winter: 12, 01, 02 -> Ice Blue (#7DD3FC)
        for (month in listOf(12, 1, 2)) {
            assertEquals(
                AdaptiveAccentLogic.SEASON_WINTER_ARGB,
                AdaptiveAccentLogic.resolveAccentArgb(enabled = true, month1To12 = month, weather = null),
            )
        }
        // Spring: 03, 04, 05 -> Fresh Emerald (#34D399)
        for (month in listOf(3, 4, 5)) {
            assertEquals(
                AdaptiveAccentLogic.SEASON_SPRING_ARGB,
                AdaptiveAccentLogic.resolveAccentArgb(enabled = true, month1To12 = month, weather = null),
            )
        }
        // Summer: 06, 07, 08 -> Warm Gold (#FBBF24)
        for (month in listOf(6, 7, 8)) {
            assertEquals(
                AdaptiveAccentLogic.SEASON_SUMMER_ARGB,
                AdaptiveAccentLogic.resolveAccentArgb(enabled = true, month1To12 = month, weather = null),
            )
        }
        // Autumn: 09, 10, 11 -> Warm Amber (#F97316)
        for (month in listOf(9, 10, 11)) {
            assertEquals(
                AdaptiveAccentLogic.SEASON_AUTUMN_ARGB,
                AdaptiveAccentLogic.resolveAccentArgb(enabled = true, month1To12 = month, weather = null),
            )
        }
    }

    @Test
    fun weatherConditionMapping_mapsSpecialConditionsAndClearsOthers() {
        assertEquals(DynamicWeatherTag.STORM, AdaptiveAccentLogic.mapWeatherConditionToTag(WeatherCondition.THUNDERSTORM))
        assertEquals(DynamicWeatherTag.SNOW, AdaptiveAccentLogic.mapWeatherConditionToTag(WeatherCondition.SNOW))
        assertEquals(DynamicWeatherTag.RAIN, AdaptiveAccentLogic.mapWeatherConditionToTag(WeatherCondition.RAIN))
        assertEquals(DynamicWeatherTag.RAIN, AdaptiveAccentLogic.mapWeatherConditionToTag(WeatherCondition.DRIZZLE))
        assertEquals(DynamicWeatherTag.FOG, AdaptiveAccentLogic.mapWeatherConditionToTag(WeatherCondition.FOG))
        assertNull(AdaptiveAccentLogic.mapWeatherConditionToTag(WeatherCondition.CLEAR_DAY))
        assertNull(AdaptiveAccentLogic.mapWeatherConditionToTag(WeatherCondition.CLEAR_NIGHT))
        assertNull(AdaptiveAccentLogic.mapWeatherConditionToTag(WeatherCondition.CLOUDY))
        assertNull(AdaptiveAccentLogic.mapWeatherConditionToTag(null))
    }
}
