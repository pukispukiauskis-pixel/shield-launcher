package com.shieldlauncher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DynamicWallpaperLogicTest {

    @Test
    fun mapWmoCodeToWeatherTag_mapsAllSpecifiedCategoriesAccurately() {
        // Storm: 95, 96, 99
        for (code in listOf(95, 96, 99)) {
            assertEquals(DynamicWeatherTag.STORM, DynamicWallpaperLogic.mapWmoCodeToWeatherTag(code))
        }

        // Snow: 71, 73, 75, 77, 85, 86
        for (code in listOf(71, 73, 75, 77, 85, 86)) {
            assertEquals(DynamicWeatherTag.SNOW, DynamicWallpaperLogic.mapWmoCodeToWeatherTag(code))
        }

        // Rain: 51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82
        for (code in listOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82)) {
            assertEquals(DynamicWeatherTag.RAIN, DynamicWallpaperLogic.mapWmoCodeToWeatherTag(code))
        }

        // Fog: 45, 48
        for (code in listOf(45, 48)) {
            assertEquals(DynamicWeatherTag.FOG, DynamicWallpaperLogic.mapWmoCodeToWeatherTag(code))
        }

        // Clear / cloudy / unknown -> null (no weather override)
        for (code in listOf(null, 0, 1, 2, 3, 10, 44, 100)) {
            assertNull(DynamicWallpaperLogic.mapWmoCodeToWeatherTag(code))
        }
    }

    @Test
    fun offlineLocalClockFallback_mapsDay07To19AndNightOtherwise() {
        assertEquals(DayPeriod.NIGHT, DynamicWallpaperLogic.periodFromLocalHour(0))
        assertEquals(DayPeriod.NIGHT, DynamicWallpaperLogic.periodFromLocalHour(6))
        assertEquals(DayPeriod.DAY, DynamicWallpaperLogic.periodFromLocalHour(7))
        assertEquals(DayPeriod.DAY, DynamicWallpaperLogic.periodFromLocalHour(12))
        assertEquals(DayPeriod.DAY, DynamicWallpaperLogic.periodFromLocalHour(19))
        assertEquals(DayPeriod.NIGHT, DynamicWallpaperLogic.periodFromLocalHour(20))
        assertEquals(DayPeriod.NIGHT, DynamicWallpaperLogic.periodFromLocalHour(23))

        // API is_day takes precedence when present; null falls back to local hour
        assertEquals(DayPeriod.NIGHT, DynamicWallpaperLogic.resolveDayPeriod(false, 12))
        assertEquals(DayPeriod.DAY, DynamicWallpaperLogic.resolveDayPeriod(true, 22))
        assertEquals(DayPeriod.DAY, DynamicWallpaperLogic.resolveDayPeriod(null, 14))
        assertEquals(DayPeriod.NIGHT, DynamicWallpaperLogic.resolveDayPeriod(null, 21))
    }

    @Test
    fun eightLevelFallbackPriority_resolvesInExactOrder() {
        val allSevenLevels = mutableListOf(
            "01_night_rain.mp4",
            "01_rain.mp4",
            "night_rain.mp4",
            "rain.mp4",
            "01_night.mp4",
            "01.mp4",
            "night.mp4",
        )

        // Level 1: {MM}_{period}_{weather}
        assertEquals(
            "01_night_rain.mp4",
            DynamicWallpaperLogic.resolveBestMatchingFileName(allSevenLevels, 1, DayPeriod.NIGHT, DynamicWeatherTag.RAIN),
        )

        // Level 2: {MM}_{weather}
        allSevenLevels.remove("01_night_rain.mp4")
        assertEquals(
            "01_rain.mp4",
            DynamicWallpaperLogic.resolveBestMatchingFileName(allSevenLevels, 1, DayPeriod.NIGHT, DynamicWeatherTag.RAIN),
        )

        // Level 3: {period}_{weather}
        allSevenLevels.remove("01_rain.mp4")
        assertEquals(
            "night_rain.mp4",
            DynamicWallpaperLogic.resolveBestMatchingFileName(allSevenLevels, 1, DayPeriod.NIGHT, DynamicWeatherTag.RAIN),
        )

        // Level 4: {weather}
        allSevenLevels.remove("night_rain.mp4")
        assertEquals(
            "rain.mp4",
            DynamicWallpaperLogic.resolveBestMatchingFileName(allSevenLevels, 1, DayPeriod.NIGHT, DynamicWeatherTag.RAIN),
        )

        // Level 5: {MM}_{period}
        allSevenLevels.remove("rain.mp4")
        assertEquals(
            "01_night.mp4",
            DynamicWallpaperLogic.resolveBestMatchingFileName(allSevenLevels, 1, DayPeriod.NIGHT, DynamicWeatherTag.RAIN),
        )

        // Level 6: {MM}
        allSevenLevels.remove("01_night.mp4")
        assertEquals(
            "01.mp4",
            DynamicWallpaperLogic.resolveBestMatchingFileName(allSevenLevels, 1, DayPeriod.NIGHT, DynamicWeatherTag.RAIN),
        )

        // Level 7: {period}
        allSevenLevels.remove("01.mp4")
        assertEquals(
            "night.mp4",
            DynamicWallpaperLogic.resolveBestMatchingFileName(allSevenLevels, 1, DayPeriod.NIGHT, DynamicWeatherTag.RAIN),
        )

        // Level 8: null -> built-in default wallpaper
        allSevenLevels.remove("night.mp4")
        assertNull(
            DynamicWallpaperLogic.resolveBestMatchingFileName(allSevenLevels, 1, DayPeriod.NIGHT, DynamicWeatherTag.RAIN),
        )
    }

    @Test
    fun caseInsensitiveMatching_andExtensionPrecedencePreferMp4OverImages() {
        val mixedFiles = listOf(
            "01_Night_Rain.JPG",
            "01_NIGHT_RAIN.MP4",
            "01_night_rain.png",
            "notes.txt",
        )
        assertEquals(
            "01_NIGHT_RAIN.MP4",
            DynamicWallpaperLogic.resolveBestMatchingFileName(mixedFiles, 1, DayPeriod.NIGHT, DynamicWeatherTag.RAIN),
        )
        assertEquals(3, DynamicWallpaperLogic.countSupportedFiles(mixedFiles))

        val imagesOnly = listOf(
            "12_Night_Snow.PNG",
            "12_night_snow.jpg",
            "12_Night_Snow.WEBP",
        )
        assertEquals(
            "12_Night_Snow.WEBP",
            DynamicWallpaperLogic.resolveBestMatchingFileName(imagesOnly, 12, DayPeriod.NIGHT, DynamicWeatherTag.SNOW),
        )
    }

    @Test
    fun openMeteoParsers_parseGeocodingAndDynamicWeatherCleanly() {
        val geoJson = """
            {
              "results": [
                {
                  "name": "Vilnius",
                  "latitude": 54.68916,
                  "longitude": 25.2798,
                  "country_code": "LT"
                }
              ]
            }
        """.trimIndent()
        val city = OpenMeteoParser.parseGeocodingResult(geoJson)
        assertNotNull(city)
        assertEquals("Vilnius, LT", city!!.displayName)
        assertEquals(54.68916, city.latitude, 0.0001)
        assertEquals(25.2798, city.longitude, 0.0001)

        assertNull(OpenMeteoParser.parseGeocodingResult("""{"generationtime_ms": 0.4}"""))

        val forecastJson = """
            {
              "current": {
                "weather_code": 73,
                "is_day": 0
              }
            }
        """.trimIndent()
        val snapshot = OpenMeteoParser.parseDynamicWeather(forecastJson, fetchedAtMs = 123456L)
        assertNotNull(snapshot)
        assertEquals(73, snapshot!!.weatherCode)
        assertFalse(snapshot.isDay)
        assertEquals(123456L, snapshot.fetchedAtMs)
        assertTrue(DynamicWallpaperLogic.mapWmoCodeToWeatherTag(snapshot.weatherCode) == DynamicWeatherTag.SNOW)
        assertEquals(
            "12 • Vakaras • Sniegas",
            DynamicWallpaperLogic.formatStateSummary(12, DayPeriod.NIGHT, DynamicWeatherTag.SNOW),
        )
    }

    @Test
    fun externalWallpaperRef_detectsSamePathOverwritesViaTimestampAndSize() {
        val path = File("/storage/emulated/0/Download/ShieldWallpapers/01_night.mp4")
        val original = ExternalWallpaperRef(file = path, lastModified = 1000L, sizeBytes = 5_000_000L)
        val unchanged = ExternalWallpaperRef(file = path, lastModified = 1000L, sizeBytes = 5_000_000L)
        val overwrittenTime = ExternalWallpaperRef(file = path, lastModified = 2000L, sizeBytes = 5_000_000L)
        val overwrittenSize = ExternalWallpaperRef(file = path, lastModified = 1000L, sizeBytes = 6_000_000L)

        assertEquals(original, unchanged)
        assertEquals(original.fingerprint, unchanged.fingerprint)
        assertNotEquals(original, overwrittenTime)
        assertNotEquals(original.fingerprint, overwrittenTime.fingerprint)
        assertNotEquals(original, overwrittenSize)
        assertNotEquals(original.fingerprint, overwrittenSize.fingerprint)
    }
}
