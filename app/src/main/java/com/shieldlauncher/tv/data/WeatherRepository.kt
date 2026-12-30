package com.shieldlauncher.tv.data

import com.shieldlauncher.tv.config.LauncherDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.LocalDate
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

data class DailyForecastDay(
    val isoDate: String,
    val shortWeekdayLt: String,
    val weatherCode: Int,
    val condition: WeatherCondition,
    val maxTempC: Int,
    val minTempC: Int,
)

data class WeatherInfo(
    val city: String,
    val temperatureCelsius: Int,
    val condition: WeatherCondition,
    val dailyForecast: List<DailyForecastDay> = emptyList(),
)

data class GeocodedCity(
    val displayName: String,
    val latitude: Double,
    val longitude: Double,
)

data class DynamicWeatherSnapshot(
    val weatherCode: Int,
    val isDay: Boolean,
    val fetchedAtMs: Long,
)

sealed interface CityGeocodeResult {
    data class Success(val city: GeocodedCity) : CityGeocodeResult
    data object NotFound : CityGeocodeResult
    data object NetworkError : CityGeocodeResult
}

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
            dailyForecast = parseDailyForecast(jsonBody),
        )
    }

    fun parseDailyForecast(jsonBody: String, maxDays: Int = 5): List<DailyForecastDay> {
        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return emptyList()
        val daily = root.optJSONObject("daily") ?: return emptyList()
        val times = daily.optJSONArray("time") ?: return emptyList()
        val codes = daily.optJSONArray("weather_code") ?: return emptyList()
        val maxTemps = daily.optJSONArray("temperature_2m_max") ?: return emptyList()
        val minTemps = daily.optJSONArray("temperature_2m_min") ?: return emptyList()

        val count = minOf(maxDays, times.length(), codes.length(), maxTemps.length(), minTemps.length())
        if (count <= 0) return emptyList()

        val result = ArrayList<DailyForecastDay>(count)
        for (i in 0 until count) {
            val isoDate = times.optString(i, "").trim()
            if (isoDate.isEmpty()) continue
            val maxVal = maxTemps.optDouble(i, Double.NaN)
            val minVal = minTemps.optDouble(i, Double.NaN)
            if (maxVal.isNaN() || minVal.isNaN()) continue
            val wmoCode = codes.optInt(i, 0)
            result.add(
                DailyForecastDay(
                    isoDate = isoDate,
                    shortWeekdayLt = shortWeekdayFromIsoDate(isoDate),
                    weatherCode = wmoCode,
                    condition = mapWmoCode(wmoCode, isDay = true),
                    maxTempC = maxVal.roundToInt(),
                    minTempC = minVal.roundToInt(),
                ),
            )
        }
        return result
    }

    fun shortWeekdayFromIsoDate(isoDate: String): String {
        val dayOfWeek = runCatching { LocalDate.parse(isoDate).dayOfWeek }.getOrNull()
            ?: return isoDate.takeLast(2)
        return when (dayOfWeek) {
            DayOfWeek.MONDAY -> "Pir"
            DayOfWeek.TUESDAY -> "Ant"
            DayOfWeek.WEDNESDAY -> "Tre"
            DayOfWeek.THURSDAY -> "Ket"
            DayOfWeek.FRIDAY -> "Pen"
            DayOfWeek.SATURDAY -> "Šeš"
            DayOfWeek.SUNDAY -> "Sek"
        }
    }

    fun parseDynamicWeather(
        jsonBody: String,
        fetchedAtMs: Long = System.currentTimeMillis(),
    ): DynamicWeatherSnapshot? {
        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
        val current = root.optJSONObject("current") ?: return null
        if (!current.has("weather_code") || !current.has("is_day")) return null

        val weatherCode = current.optInt("weather_code", -1)
        if (weatherCode < 0) return null
        val isDay = current.optInt("is_day", 1) == 1

        return DynamicWeatherSnapshot(
            weatherCode = weatherCode,
            isDay = isDay,
            fetchedAtMs = fetchedAtMs,
        )
    }

    fun parseGeocodingResult(jsonBody: String): GeocodedCity? {
        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
        val results = root.optJSONArray("results") ?: return null
        if (results.length() == 0) return null

        val first = results.optJSONObject(0) ?: return null
        val name = first.optString("name", "").trim()
        if (name.isEmpty()) return null

        val lat = first.optDouble("latitude", Double.NaN)
        val lon = first.optDouble("longitude", Double.NaN)
        if (lat.isNaN() || lon.isNaN()) return null

        val countryCode = first.optString("country_code", "").trim()
        val displayName = if (countryCode.isNotEmpty()) "$name, $countryCode" else name

        return GeocodedCity(
            displayName = displayName,
            latitude = lat,
            longitude = lon,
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

    suspend fun fetchCurrentWeather(
        latitude: Double = LauncherDefaults.WEATHER_LATITUDE,
        longitude: Double = LauncherDefaults.WEATHER_LONGITUDE,
        city: String = LauncherDefaults.WEATHER_CITY_NAME,
    ): WeatherInfo? = withContext(Dispatchers.IO) {
        val urlString = buildString {
            append("https://api.open-meteo.com/v1/forecast")
            append("?latitude=$latitude")
            append("&longitude=$longitude")
            append("&current=temperature_2m,weather_code,is_day")
            append("&daily=weather_code,temperature_2m_max,temperature_2m_min")
            append("&forecast_days=5")
            append("&timezone=auto")
        }

        val body = httpGet(urlString) ?: return@withContext null
        OpenMeteoParser.parse(body, city)
    }

    suspend fun fetchDynamicWeather(
        latitude: Double,
        longitude: Double,
    ): DynamicWeatherSnapshot? = withContext(Dispatchers.IO) {
        val urlString =
            "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude&current=weather_code,is_day"
        val body = httpGet(urlString) ?: return@withContext null
        OpenMeteoParser.parseDynamicWeather(body)
    }

    suspend fun geocodeCity(cityQuery: String): CityGeocodeResult = withContext(Dispatchers.IO) {
        val trimmed = cityQuery.trim()
        if (trimmed.isEmpty()) return@withContext CityGeocodeResult.NotFound

        val encoded = runCatching { URLEncoder.encode(trimmed, "UTF-8") }.getOrNull()
            ?: return@withContext CityGeocodeResult.NotFound
        val urlString =
            "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json"

        val body = httpGet(urlString) ?: return@withContext CityGeocodeResult.NetworkError
        val parsed = OpenMeteoParser.parseGeocodingResult(body)
        if (parsed != null) {
            CityGeocodeResult.Success(parsed)
        } else {
            CityGeocodeResult.NotFound
        }
    }

    private fun httpGet(urlString: String): String? {
        return runCatching {
            val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (connection.responseCode !in 200..299) return@runCatching null
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    companion object {
        private const val TIMEOUT_MS = 5_000
    }
}
