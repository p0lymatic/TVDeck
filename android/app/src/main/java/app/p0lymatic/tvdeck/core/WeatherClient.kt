package app.p0lymatic.tvdeck.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class WeatherClient {
    @Volatile
    private var cached: WeatherInfo? = null
    @Volatile
    private var cachedKey: String = ""

    suspend fun getWeather(city: String, lang: String, enabled: Boolean, force: Boolean = false): WeatherInfo =
        withContext(Dispatchers.IO) {
            if (!enabled) {
                return@withContext WeatherInfo("", 0, 0, "", "", 0L, false)
            }
            val key = "${city.trim().lowercase()}|$lang"
            val now = System.currentTimeMillis()
            val cur = cached
            if (!force && cur != null && cur.error == null && cachedKey == key && (now - cur.updatedAt) < CACHE_TTL_MS) {
                return@withContext cur
            }

            try {
                val cleanCity = city.trim()
                val encodedCity = if (cleanCity.isEmpty()) "" else URLEncoder.encode(cleanCity, "UTF-8").replace("+", "%20")
                val url = "https://wttr.in/$encodedCity?format=j1&lang=$lang"
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 10000
                    setRequestProperty("User-Agent", "curl/8.0")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(body)
                val current = root.getJSONArray("current_condition").getJSONObject(0)
                val tempC = current.optString("temp_C", "0").toIntOrNull() ?: 0
                val feelsC = current.optString("FeelsLikeC", tempC.toString()).toIntOrNull() ?: tempC
                val code = current.optString("weatherCode", "113").toIntOrNull() ?: 113

                val desc = if (lang == "ru") {
                    current.optJSONArray("lang_ru")?.optJSONObject(0)?.optString("value")
                        ?: current.optJSONArray("weatherDesc")?.optJSONObject(0)?.optString("value")
                        ?: ""
                } else {
                    current.optJSONArray("weatherDesc")?.optJSONObject(0)?.optString("value") ?: ""
                }

                val area = root.optJSONArray("nearest_area")?.optJSONObject(0)
                    ?.optJSONArray("areaName")?.optJSONObject(0)?.optString("value")
                    ?: cleanCity.ifEmpty { "Auto" }

                val result = WeatherInfo(
                    location = cleanCity.ifEmpty { area },
                    tempC = tempC,
                    feelsLikeC = feelsC,
                    description = desc.trim(),
                    iconEmoji = codeToEmoji(code),
                    updatedAt = now,
                    enabled = true
                )
                cached = result
                cachedKey = key
                result
            } catch (e: Exception) {
                WeatherInfo(
                    location = city.trim(),
                    tempC = 0,
                    feelsLikeC = 0,
                    description = "",
                    iconEmoji = "🌡️",
                    updatedAt = now,
                    enabled = true,
                    error = e.message ?: "Weather unavailable"
                )
            }
        }

    fun invalidate() {
        cached = null
    }

    private fun codeToEmoji(code: Int): String = when (code) {
        113 -> "☀️"
        116 -> "⛅"
        119, 122 -> "☁️"
        143, 248, 260 -> "🌫️"
        176, 263, 266, 293, 296, 299, 302, 305, 308, 353, 356, 359 -> "🌧️"
        200, 386, 389, 392, 395 -> "⛈️"
        179, 182, 185, 227, 230, 281, 284, 311, 314, 317, 320, 323, 326, 329, 332, 335, 338, 350, 362, 365, 368, 371, 374, 377 -> "❄️"
        else -> "🌤️"
    }

    companion object {
        private const val CACHE_TTL_MS = 30 * 60 * 1000L
    }
}
