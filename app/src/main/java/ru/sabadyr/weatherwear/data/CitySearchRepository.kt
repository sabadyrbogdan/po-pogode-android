package ru.sabadyr.weatherwear.data

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import ru.sabadyr.weatherwear.domain.City
import ru.sabadyr.weatherwear.domain.canonicalCity

class CitySearchRepository {
    suspend fun search(query: String): List<City> = withContext(Dispatchers.IO) {
        val text = query.trim()
        if (text.length < 3) return@withContext emptyList()
        val encoded = URLEncoder.encode(text, "UTF-8")
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=10&language=ru&format=json"
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 12_000
        connection.readTimeout = 12_000
        connection.setRequestProperty("Accept", "application/json")
        val payload = try {
            check(connection.responseCode == 200) { "Поиск городов временно недоступен" }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
        val json = JSONObject(payload)
        check(!json.optBoolean("error")) { "Поиск городов временно недоступен" }
        val matches = json.optJSONArray("results") ?: return@withContext emptyList()
        (0 until matches.length()).mapNotNull { index ->
            val item = matches.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optLong("id", -1)
            if (id < 0) return@mapNotNull null
            City(
                id = "geonames:$id",
                name = item.optString("name").trim(),
                latitude = item.optDouble("latitude", Double.NaN),
                longitude = item.optDouble("longitude", Double.NaN),
                timezone = item.optString("timezone"),
                region = item.optString("admin1"),
                country = item.optString("country"),
            ).takeIf { it.isValid() }?.let(::canonicalCity)
        }.distinctBy { it.id }
    }
}
