package com.example.data.service

import com.example.data.model.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class WeatherService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchWeather(cityQuery: String): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        try {
            val safeCity = cityQuery.trim().ifBlank { "Kathmandu" }
            val encoded = URLEncoder.encode(safeCity, "UTF-8")
            val geoReq = Request.Builder()
                .url("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json")
                .build()
            val geoBody = client.newCall(geoReq).execute().use { resp ->
                if (!resp.isSuccessful) error("Weather lookup failed (${resp.code})")
                resp.body?.string().orEmpty()
            }
            val geoJson = JSONObject(geoBody)
            val results = geoJson.optJSONArray("results")
                ?: return@withContext Result.failure(IllegalStateException("City \"$safeCity\" not found."))
            if (results.length() == 0) {
                return@withContext Result.failure(IllegalStateException("City \"$safeCity\" not found."))
            }
            val loc = results.getJSONObject(0)
            val lat = loc.getDouble("latitude")
            val lon = loc.getDouble("longitude")
            val resolvedName = loc.optString("name", safeCity)

            val wxReq = Request.Builder()
                .url(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,relative_humidity_2m,is_day,weather_code,wind_speed_10m" +
                        "&timezone=auto"
                )
                .build()
            val wxBody = client.newCall(wxReq).execute().use { resp ->
                if (!resp.isSuccessful) error("Weather service unavailable (${resp.code})")
                resp.body?.string().orEmpty()
            }
            val current = JSONObject(wxBody).getJSONObject("current")
            val code = current.optInt("weather_code", 0)
            Result.success(
                WeatherSnapshot(
                    city = resolvedName,
                    temperatureC = current.optDouble("temperature_2m", 0.0),
                    condition = describeWmoCode(code),
                    humidityPercent = current.optInt("relative_humidity_2m", 0),
                    windKmh = current.optDouble("wind_speed_10m", 0.0),
                    isDay = current.optInt("is_day", 1) == 1
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun describeWmoCode(code: Int): String = when (code) {
        0 -> "Clear sky"
        1, 2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Light drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Rain showers"
        85, 86 -> "Snow showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Variable skies"
    }
}
