package io.github.abhishekkaisar.glassos

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.util.concurrent.Executors

data class WeatherNow(
    val temperature: Int,
    val description: String,
    val icon: String
) {
    val compact: String get() = "$icon $temperature°"
}

data class WeatherCity(val name: String, val latitude: Double, val longitude: Double)

object Weather {
    private const val CACHE_MS = 30 * 60 * 1000L
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun cached(context: Context): WeatherNow? {
        val prefs = Prefs(context)
        if (prefs.weatherTemperature == Int.MIN_VALUE || prefs.weatherIcon.isBlank()) return null
        return WeatherNow(prefs.weatherTemperature, prefs.weatherDescription, prefs.weatherIcon)
    }

    fun refresh(context: Context, force: Boolean = false, callback: (WeatherNow?) -> Unit) {
        val app = context.applicationContext
        val prefs = Prefs(app)
        val cached = cached(app)
        if (!force && cached != null && System.currentTimeMillis() - prefs.weatherCacheAt < CACHE_MS) {
            callback(cached)
            return
        }
        worker.execute {
            val result = runCatching {
                if (!prefs.weatherLatitude.isFinite() || !prefs.weatherLongitude.isFinite()) {
                    if (!prefs.weatherLocationAttempted && prefs.weatherCity.isBlank()) detectCity(prefs)
                }
                if (!prefs.weatherLatitude.isFinite() || !prefs.weatherLongitude.isFinite()) null
                else fetchNow(prefs.weatherLatitude, prefs.weatherLongitude)?.also { weather ->
                    prefs.weatherTemperature = weather.temperature
                    prefs.weatherIcon = weather.icon
                    prefs.weatherDescription = weather.description
                    prefs.weatherCacheAt = System.currentTimeMillis()
                }
            }.getOrNull()
            main.post { callback(result ?: cached(app)) }
        }
    }

    fun searchCity(query: String, callback: (Result<List<WeatherCity>>) -> Unit) {
        worker.execute {
            val result = runCatching {
                val encoded = URLEncoder.encode(query.trim(), "UTF-8")
                val json = getJson("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=8&language=es&format=json")
                val rows = json.optJSONArray("results")
                buildList {
                    if (rows != null) for (i in 0 until rows.length()) {
                        val row = rows.optJSONObject(i) ?: continue
                        val lat = row.optDouble("latitude", Double.NaN)
                        val lon = row.optDouble("longitude", Double.NaN)
                        if (!lat.isFinite() || !lon.isFinite()) continue
                        val parts = listOfNotNull(
                            row.optString("name").takeIf { it.isNotBlank() },
                            row.optString("admin1").takeIf { it.isNotBlank() },
                            row.optString("country").takeIf { it.isNotBlank() }
                        ).distinct()
                        add(WeatherCity(parts.joinToString(", "), lat, lon))
                    }
                }
            }
            main.post { callback(result) }
        }
    }

    fun setCity(context: Context, city: WeatherCity, callback: (WeatherNow?) -> Unit = {}) {
        val prefs = Prefs(context)
        prefs.weatherCity = city.name
        prefs.weatherLatitude = city.latitude
        prefs.weatherLongitude = city.longitude
        prefs.weatherLocationAttempted = true
        prefs.weatherCacheAt = 0L
        refresh(context, force = true, callback = callback)
    }

    private fun detectCity(prefs: Prefs) {
        prefs.weatherLocationAttempted = true
        val json = getJson("https://ipwho.is/")
        if (!json.optBoolean("success", false)) return
        val lat = json.optDouble("latitude", Double.NaN)
        val lon = json.optDouble("longitude", Double.NaN)
        if (!lat.isFinite() || !lon.isFinite()) return
        prefs.weatherLatitude = lat
        prefs.weatherLongitude = lon
        prefs.weatherCity = listOf(json.optString("city"), json.optString("country"))
            .filter { it.isNotBlank() && it != "null" }.joinToString(", ")
    }

    private fun fetchNow(latitude: Double, longitude: Double): WeatherNow? {
        val json = getJson(
            "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude" +
                "&current=temperature_2m,weather_code,is_day&timezone=auto"
        )
        val current = json.optJSONObject("current") ?: return null
        val temp = current.optDouble("temperature_2m", Double.NaN)
        if (!temp.isFinite()) return null
        return describe(temp.toInt(), current.optInt("weather_code", -1), current.optInt("is_day", 1) == 1)
    }

    private fun describe(temperature: Int, code: Int, day: Boolean): WeatherNow {
        val (text, icon) = when (code) {
            0 -> if (day) "Despejado" to "☀" else "Despejado" to "☾"
            1, 2 -> if (day) "Parcialmente nublado" to "☀" else "Parcialmente nublado" to "☾"
            3 -> "Nublado" to "☁"
            45, 48 -> "Niebla" to "☁"
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> "Lluvia" to "☂"
            71, 73, 75, 77, 85, 86 -> "Nieve" to "❄"
            95, 96, 99 -> "Tormenta" to "⚡"
            else -> if (day) "Clima actual" to "☀" else "Clima actual" to "☾"
        }
        return WeatherNow(temperature, text, icon)
    }

    private fun getJson(address: String): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "VitroTV")
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (connection.responseCode !in 200..299) error("Weather request failed")
            return JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }
}
