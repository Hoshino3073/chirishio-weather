package com.weiweian.weather.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Open-Meteo 适配器：使用免密钥 Forecast/Geocoding API，
 * 将 WMO 代码和供应商 JSON 转换为应用统一天气模型。
 */
class OpenMeteoApi {
    fun searchLocations(query: String): List<SavedLocation> {
        val encoded = URLEncoder.encode(query.trim(), Charsets.UTF_8.name())
        val json = request(
            "https://geocoding-api.open-meteo.com/v1/search" +
                "?name=$encoded&count=20&language=zh&format=json&countryCode=CN"
        )
        val results = json.optJSONArray("results") ?: JSONArray()
        val locations = buildList {
            for (index in 0 until results.length()) {
                val item = results.optJSONObject(index) ?: continue
                add(
                    SavedLocation(
                        id = "open-meteo-${item.optLong("id")}",
                        name = item.optString("name").ifBlank { query.trim() },
                        province = item.optString("admin1"),
                        city = item.optString("admin2"),
                        country = item.optString("country").ifBlank { "中国" },
                        latitude = item.optDouble("latitude"),
                        longitude = item.optDouble("longitude"),
                    )
                )
            }
        }
        if (locations.isNotEmpty()) return locations

        // Open-Meteo 的中文区县词库有限，至少保证用户仍能搜索到新增的默认岳麓区。
        return if (query.contains("岳麓") || query.contains("Yuelu", ignoreCase = true)) {
            listOf(
                SavedLocation(
                    id = "chirishio-yuelu",
                    name = "岳麓区",
                    province = "湖南省",
                    city = "长沙市",
                    country = "中国",
                    latitude = 28.23500,
                    longitude = 112.93100,
                )
            )
        } else {
            emptyList()
        }
    }

    fun fetchWeather(location: SavedLocation): WeatherBundle {
        val lat = String.format(Locale.US, "%.5f", location.latitude)
        val lon = String.format(Locale.US, "%.5f", location.longitude)
        val currentVariables = listOf(
            "temperature_2m",
            "apparent_temperature",
            "relative_humidity_2m",
            "precipitation",
            "weather_code",
            "pressure_msl",
            "visibility",
            "wind_speed_10m",
            "wind_direction_10m",
        ).joinToString(",")
        val hourlyVariables = listOf(
            "temperature_2m",
            "weather_code",
            "precipitation_probability",
        ).joinToString(",")
        val dailyVariables = listOf(
            "weather_code",
            "temperature_2m_max",
            "temperature_2m_min",
            "precipitation_probability_max",
            "sunrise",
            "sunset",
        ).joinToString(",")
        val json = request(
            "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$lat&longitude=$lon" +
                "&current=$currentVariables" +
                "&hourly=$hourlyVariables" +
                "&daily=$dailyVariables" +
                "&timezone=Asia%2FShanghai&forecast_days=7&forecast_hours=24"
        )
        return WeatherBundle(
            current = parseCurrent(json.optJSONObject("current") ?: JSONObject()),
            daily = parseDaily(json.optJSONObject("daily") ?: JSONObject()),
            hourly = parseHourly(json.optJSONObject("hourly") ?: JSONObject()),
        )
    }

    private fun request(urlText: String): JSONObject {
        val connection = (URL(urlText).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty(
                "User-Agent",
                "ChirishioWeather/1.1 (https://github.com/Hoshino3073/chirishio-weather)",
            )
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(body) }.getOrElse {
                throw WeatherApiException("Open-Meteo 返回了无法解析的数据。")
            }
            if (status !in 200..299 || json.optBoolean("error")) {
                throw WeatherApiException(
                    json.optString("reason").ifBlank { "Open-Meteo 请求失败（HTTP $status）。" }
                )
            }
            return json
        } catch (error: WeatherApiException) {
            throw error
        } catch (error: Exception) {
            throw WeatherApiException("Open-Meteo 网络请求失败，请检查网络后再试。")
        } finally {
            connection.disconnect()
        }
    }

    private fun parseCurrent(json: JSONObject): CurrentWeather {
        val weatherCode = json.optInt("weather_code")
        return CurrentWeather(
            validTime = json.optString("time"),
            condition = WeatherCodeMapper.condition(weatherCode),
            code = WeatherCodeMapper.iconCode(weatherCode),
            temperature = json.optDouble("temperature_2m"),
            feelsLike = json.nullableDouble("apparent_temperature"),
            humidity = json.nullableDouble("relative_humidity_2m")?.div(100.0),
            windDirection = degreesToCompass(json.optDouble("wind_direction_10m")),
            windScale = json.nullableDouble("wind_speed_10m")?.let(::beaufortScale),
            windSpeed = json.nullableDouble("wind_speed_10m"),
            precipitation = json.nullableDouble("precipitation"),
            pressure = json.nullableDouble("pressure_msl"),
            visibility = json.nullableDouble("visibility"),
        )
    }

    private fun parseDaily(json: JSONObject): List<DailyForecast> {
        val times = json.optJSONArray("time") ?: JSONArray()
        val codes = json.optJSONArray("weather_code") ?: JSONArray()
        val maxTemperatures = json.optJSONArray("temperature_2m_max") ?: JSONArray()
        val minTemperatures = json.optJSONArray("temperature_2m_min") ?: JSONArray()
        val probabilities = json.optJSONArray("precipitation_probability_max") ?: JSONArray()
        val sunrises = json.optJSONArray("sunrise") ?: JSONArray()
        val sunsets = json.optJSONArray("sunset") ?: JSONArray()
        return buildList {
            for (index in 0 until times.length()) {
                val weatherCode = codes.optInt(index)
                val condition = WeatherCodeMapper.condition(weatherCode)
                add(
                    DailyForecast(
                        forecastTime = times.optString(index),
                        maxTemperature = maxTemperatures.optDouble(index),
                        minTemperature = minTemperatures.optDouble(index),
                        dayCondition = condition,
                        dayCode = WeatherCodeMapper.iconCode(weatherCode),
                        nightCondition = condition,
                        nightCode = WeatherCodeMapper.iconCode(weatherCode),
                        precipitationProbability = probabilities.nullableDouble(index),
                        sunrise = sunrises.optString(index).ifBlank { null },
                        sunset = sunsets.optString(index).ifBlank { null },
                    )
                )
            }
        }
    }

    private fun parseHourly(json: JSONObject): List<HourlyForecast> {
        val times = json.optJSONArray("time") ?: JSONArray()
        val temperatures = json.optJSONArray("temperature_2m") ?: JSONArray()
        val codes = json.optJSONArray("weather_code") ?: JSONArray()
        val probabilities = json.optJSONArray("precipitation_probability") ?: JSONArray()
        return buildList {
            for (index in 0 until times.length()) {
                val weatherCode = codes.optInt(index)
                add(
                    HourlyForecast(
                        forecastTime = times.optString(index),
                        temperature = temperatures.optDouble(index),
                        condition = WeatherCodeMapper.condition(weatherCode),
                        code = WeatherCodeMapper.iconCode(weatherCode),
                        precipitationProbability = probabilities.nullableDouble(index),
                    )
                )
            }
        }
    }

    private fun degreesToCompass(degrees: Double): String = when {
        !degrees.isFinite() || degrees < 0 -> "none"
        degrees < 22.5 || degrees >= 337.5 -> "n"
        degrees < 67.5 -> "ne"
        degrees < 112.5 -> "e"
        degrees < 157.5 -> "se"
        degrees < 202.5 -> "s"
        degrees < 247.5 -> "sw"
        degrees < 292.5 -> "w"
        else -> "nw"
    }

    private fun beaufortScale(speedKmh: Double): Int = when {
        speedKmh < 1 -> 0
        speedKmh < 6 -> 1
        speedKmh < 12 -> 2
        speedKmh < 20 -> 3
        speedKmh < 29 -> 4
        speedKmh < 39 -> 5
        speedKmh < 50 -> 6
        speedKmh < 62 -> 7
        speedKmh < 75 -> 8
        speedKmh < 89 -> 9
        speedKmh < 103 -> 10
        speedKmh < 118 -> 11
        else -> 12
    }

    private fun JSONObject.nullableDouble(name: String): Double? =
        if (has(name) && !isNull(name)) optDouble(name) else null

    private fun JSONArray.nullableDouble(index: Int): Double? =
        if (index >= 0 && index < length() && !isNull(index)) optDouble(index) else null
}

private object WeatherCodeMapper {
    fun condition(code: Int): String = when (code) {
        0 -> "晴"
        1 -> "基本晴"
        2 -> "局部多云"
        3 -> "阴"
        45 -> "雾"
        48 -> "冻雾"
        51 -> "小毛毛雨"
        53 -> "毛毛雨"
        55 -> "大毛毛雨"
        56, 57 -> "冻毛毛雨"
        61 -> "小雨"
        63 -> "中雨"
        65 -> "大雨"
        66, 67 -> "冻雨"
        71 -> "小雪"
        73 -> "中雪"
        75 -> "大雪"
        77 -> "米雪"
        80 -> "小阵雨"
        81 -> "阵雨"
        82 -> "强阵雨"
        85 -> "小阵雪"
        86 -> "强阵雪"
        95 -> "雷暴"
        96, 99 -> "雷暴伴冰雹"
        else -> "未知天气"
    }

    fun iconCode(code: Int): String = when (code) {
        0 -> "100"
        1, 2 -> "102"
        3 -> "104"
        45, 48 -> "501"
        in 71..77, in 85..86 -> "400"
        in 95..99 -> "302"
        in 51..67, in 80..82 -> "305"
        else -> "104"
    }
}
