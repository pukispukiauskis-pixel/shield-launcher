package com.shieldlauncher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class LithuanianAndWeatherTest {

    @Test
    fun lithuanianGreeting_matchesTimeOfDay() {
        assertEquals("Labas rytas", LithuanianTimeHelper.greetingForHour(7))
        assertEquals("Laba diena", LithuanianTimeHelper.greetingForHour(14))
        assertEquals("Labas vakaras", LithuanianTimeHelper.greetingForHour(20))
        assertEquals("Labanakt", LithuanianTimeHelper.greetingForHour(2))
        assertEquals("Labanakt", LithuanianTimeHelper.greetingForHour(23))
    }

    @Test
    fun lithuanianDate_formatsWeekdayAndGenitiveMonth() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 27, 19, 5, 0)
        }
        assertEquals("Sekmadienis, gruodžio 27 d.", LithuanianTimeHelper.formatDate(cal))
        assertEquals("19:05", LithuanianTimeHelper.formatClock(cal))
    }

    @Test
    fun openMeteoParser_parsesValidResponse() {
        val json = """
            {
              "latitude": 56.06,
              "longitude": 24.40,
              "current": {
                "temperature_2m": -2.6,
                "weather_code": 73,
                "is_day": 0
              }
            }
        """.trimIndent()

        val weather = OpenMeteoParser.parse(json, "Pasvalys")
        assertNotNull(weather)
        assertEquals("Pasvalys", weather!!.city)
        assertEquals(-3, weather.temperatureCelsius)
        assertEquals(WeatherCondition.SNOW, weather.condition)
    }

    @Test
    fun openMeteoParser_returnsNullOnMalformedJson() {
        assertNull(OpenMeteoParser.parse("{}"))
        assertNull(OpenMeteoParser.parse("not json"))
    }

    @Test
    fun openMeteoParser_parsesFiveDayDailyForecastAndShortLithuanianWeekdays() {
        val json = """
            {
              "current": {
                "temperature_2m": -2.6,
                "weather_code": 73,
                "is_day": 0
              },
              "daily": {
                "time": ["2026-12-28", "2026-12-29", "2026-12-30", "2026-12-31", "2027-01-01"],
                "weather_code": [0, 2, 61, 73, 95],
                "temperature_2m_max": [1.6, 0.4, -2.5, -3.2, -5.8],
                "temperature_2m_min": [-2.4, -4.7, -6.1, -7.4, -10.2]
              }
            }
        """.trimIndent()

        val weather = OpenMeteoParser.parse(json, "Pasvalys")
        assertNotNull(weather)
        val forecast = weather!!.dailyForecast
        assertEquals(5, forecast.size)

        assertEquals(listOf("Pir", "Ant", "Tre", "Ket", "Pen"), forecast.map { it.shortWeekdayLt })
        assertEquals(listOf(2, 0, -2, -3, -6), forecast.map { it.maxTempC })
        assertEquals(listOf(-2, -5, -6, -7, -10), forecast.map { it.minTempC })
        assertEquals(
            listOf(
                WeatherCondition.CLEAR_DAY,
                WeatherCondition.PARTLY_CLOUDY,
                WeatherCondition.RAIN,
                WeatherCondition.SNOW,
                WeatherCondition.THUNDERSTORM,
            ),
            forecast.map { it.condition },
        )

        // Verify Saturday & Sunday short labels too
        assertEquals("Šeš", OpenMeteoParser.shortWeekdayFromIsoDate("2027-01-02"))
        assertEquals("Sek", OpenMeteoParser.shortWeekdayFromIsoDate("2027-01-03"))

        // Missing daily block returns empty list gracefully
        assertEquals(emptyList<DailyForecastDay>(), OpenMeteoParser.parseDailyForecast("{}"))
    }
}
