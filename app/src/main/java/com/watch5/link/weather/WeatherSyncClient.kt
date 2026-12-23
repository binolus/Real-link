package com.watch5.link.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class WeatherSnapshot(
    val city: String,
    val currentTempC: Int,
    val minTempC: Int,
    val maxTempC: Int,
    val wmoCode: Int,
    val conditionLabel: String
)

/**
 * Zero-API-key weather client powered by Open-Meteo.
 */
object WeatherSyncClient {

    suspend fun fetchCurrentWeather(
        city: String = "Jakarta",
        latitude: Double = -6.2088,
        longitude: Double = 106.8456
    ): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val urlStr = "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude" +
                "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
            }
            if (conn.responseCode !in 200..299) {
                error("Weather service returned HTTP ${conn.responseCode}")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val json = JSONObject(body)
            val current = json.getJSONObject("current")
            val daily = json.getJSONObject("daily")
            val curTemp = Math.round(current.getDouble("temperature_2m")).toInt()
            val code = current.getInt("weather_code")
            val maxTemp = Math.round(daily.getJSONArray("temperature_2m_max").getDouble(0)).toInt()
            val minTemp = Math.round(daily.getJSONArray("temperature_2m_min").getDouble(0)).toInt()

            WeatherSnapshot(
                city = city,
                currentTempC = curTemp,
                minTempC = minTemp,
                maxTempC = maxTemp,
                wmoCode = code,
                conditionLabel = wmoToLabel(code)
            )
        }
    }

    fun wmoToVeryFitType(wmo: Int): Byte = when (wmo) {
        0 -> 0x01 // Sunny
        1, 2 -> 0x02 // Partly cloudy
        3 -> 0x03 // Cloudy
        45, 48 -> 0x0A // Fog
        51, 53, 55, 61, 63, 65, 80, 81, 82 -> 0x04 // Rain
        95, 96, 99 -> 0x06 // Thunderstorm
        71, 73, 75, 85, 86 -> 0x07 // Snow
        else -> 0x02
    }

    private fun wmoToLabel(wmo: Int): String = when (wmo) {
        0 -> "Clear"
        1, 2 -> "Partly Cloudy"
        3 -> "Cloudy"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        61, 63, 65, 80, 81, 82 -> "Rain"
        71, 73, 75 -> "Snow"
        95, 96, 99 -> "Thunderstorm"
        else -> "Fair"
    }
}
