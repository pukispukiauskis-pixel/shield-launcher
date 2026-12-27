package com.shieldlauncher.tv.data

import com.shieldlauncher.tv.config.LauncherDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

enum class WeatherCondition {
    CLEAR_DAY,
    CLEAR_NIGHT,
    PARTLY_CLOUDY,
    CLOUDY,
    FOG,
    DRIZZLE,
    RAIN,
    SNOW,
    THUNDERSTORM,
}

data class WeatherInfo(
    val city: String,
    val temperatureCelsius: Int,
    val condition: WeatherCondition,
)

object OpenMeteoParser {

    fun parse(jsonBody: String, city: String = LauncherDefaults.WEATHER_CITY_NAME): WeatherInfo? {
        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
        val current = root.optJSONObject("current") ?: return null
        if (!current.has("temperature_2m")) return null

        val temp = current.optDouble("temperature_2m", Double.NaN)
        if (temp.isNaN()) return null

        val code = current.optInt("weather_code", 0)
        val isDay = current.optInt("is_day", 1) == 1

        return WeatherInfo(
            city = city,
            temperatureCelsius = temp.roundToInt(),
            condition = mapWmoCode(code, isDay),
        )
    }

    fun mapWmoCode(code: Int, isDay: Boolean): WeatherCondition = when (code) {
        0 -> if (isDay) WeatherCondition.CLEAR_DAY else WeatherCondition.CLEAR_NIGHT
        1, 2 -> WeatherCondition.PARTLY_CLOUDY
        3 -> WeatherCondition.CLOUDY
        45, 48 -> WeatherCondition.FOG
        51, 53, 55, 56, 57 -> WeatherCondition.DRIZZLE
        61, 63, 65, 66, 67, 80, 81, 82 -> WeatherCondition.RAIN
        71, 73, 75, 77, 85, 86 -> WeatherCondition.SNOW
        95, 96, 99 -> WeatherCondition.THUNDERSTORM
        else -> WeatherCondition.CLOUDY
    }
}

class WeatherRepository {

    suspend fun fetchCurrentWeather(): WeatherInfo? = withContext(Dispatchers.IO) {
        val urlString = buildString {
            append("https://api.open-meteo.com/v1/forecast")
            append("?latitude=${LauncherDefaults.WEATHER_LATITUDE}")
            append("&longitude=${LauncherDefaults.WEATHER_LONGITUDE}")
            append("&current=temperature_2m,weather_code,is_day")
            append("&timezone=Europe%2FVilnius")
        }

        runCatching {
            val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (connection.responseCode !in 200..299) return@runCatching null
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                OpenMeteoParser.parse(body, LauncherDefaults.WEATHER_CITY_NAME)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }
}
