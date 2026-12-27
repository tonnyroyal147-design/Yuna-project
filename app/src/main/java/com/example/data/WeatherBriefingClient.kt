package com.example.data

import com.example.model.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

/**
 * Fetches current weather over HTTPS using Open-Meteo (zero API key, zero location permission).
 * Users pick any city name, and offline/airplane mode gracefully falls back without crashing.
 */
class WeatherBriefingClient {

    suspend fun fetchWeather(cityName: String): WeatherSnapshot = withContext(Dispatchers.IO) {
        val cleanCity = cityName.trim().ifBlank { "Nairobi" }
        runCatching {
            val encoded = URLEncoder.encode(cleanCity, "UTF-8")
            val geoJson = getHttps("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json")
            val results = JSONObject(geoJson).optJSONArray("results")
            if (results == null || results.length() == 0) {
                return@withContext WeatherSnapshot(
                    cityLabel = cleanCity,
                    tempC = null,
                    condition = "City not found",
                    isOfflineFallback = true
                )
            }
            val first = results.getJSONObject(0)
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")
            val resolvedName = first.optString("name", cleanCity)

            val weatherJson = getHttps(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&timezone=auto"
            )
            parseForecastJson(resolvedName, weatherJson)
        }.getOrElse {
            WeatherSnapshot(
                cityLabel = cleanCity,
                tempC = null,
                condition = "Offline — weather unavailable",
                isOfflineFallback = true
            )
        }
    }

    internal fun parseForecastJson(cityLabel: String, json: String): WeatherSnapshot {
        val current = JSONObject(json).optJSONObject("current")
            ?: return WeatherSnapshot(cityLabel = cityLabel, isOfflineFallback = true)
        val temp = current.optDouble("temperature_2m", Double.NaN)
        val code = current.optInt("weather_code", -1)
        return WeatherSnapshot(
            cityLabel = cityLabel,
            tempC = if (temp.isNaN()) null else temp.roundToInt(),
            condition = mapWeatherCode(code),
            isOfflineFallback = temp.isNaN()
        )
    }

    private fun mapWeatherCode(code: Int): String = when (code) {
        0 -> "Clear"
        1, 2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Foggy"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67 -> "Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Mild"
    }

    private fun getHttps(urlString: String): String {
        val url = URL(urlString)
        if (!"https".equals(url.protocol, ignoreCase = true)) {
            throw SecurityException("HTTPS is required.")
        }
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = false
            useCaches = false
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
