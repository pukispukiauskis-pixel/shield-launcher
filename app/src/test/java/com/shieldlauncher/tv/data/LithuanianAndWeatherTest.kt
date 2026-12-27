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
}
