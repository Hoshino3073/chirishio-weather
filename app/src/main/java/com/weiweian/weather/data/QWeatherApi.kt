package com.weiweian.weather.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * 和风天气适配器：使用开发者专属 API Host/密钥，
 * 对外提供与 Open-Meteo 相同的 WeatherBundle 和地点搜索模型。
 */
class QWeatherApi {
    fun searchLocations(config: ApiConfig, query: String): List<SavedLocation> {
        checkConfiguration(config)
        val encoded = URLEncoder.encode(query.trim(), Charsets.UTF_8.name())
        val root = request(
            config,
            "/geo/v2/city/lookup?location=$encoded&range=cn&number=20&lang=zh",
        )
        ensureApiSuccess(root)
        val locations = root.optJSONArray("location") ?: JSONArray()
        return buildList {
            for (index in 0 until locations.length()) {
                val item = locations.optJSONObject(index) ?: continue
                add(
                    SavedLocation(
                        id = item.optString("id"),
                        name = item.optString("name"),
                        province = item.optString("adm1"),
                        city = item.optString("adm2"),
                        country = item.optString("country"),
                        latitude = item.optDouble("lat"),
                        longitude = item.optDouble("lon"),
                    )
                )
            }
        }
    }

    fun fetchWeather(config: ApiConfig, location: SavedLocation): WeatherBundle {
        checkConfiguration(config)
        val lat = String.format(Locale.US, "%.2f", location.latitude)
        val lon = String.format(Locale.US, "%.2f", location.longitude)

        val currentJson = request(
            config,
            "/weather/v1/current/$lat/$lon?localTime=true&lang=zh",
        ).also(::ensureApiSuccess)
        val dailyJson = request(
            config,
            "/weather/v1/daily/$lat/$lon?days=7&localTime=true&lang=zh",
        ).also(::ensureApiSuccess)
        val hourlyJson = request(
            config,
            "/weather/v1/hourly/$lat/$lon?hours=24&localTime=true&lang=zh",
        ).also(::ensureApiSuccess)

        return WeatherBundle(
            current = parseCurrent(currentJson),
            daily = parseDaily(dailyJson),
            hourly = parseHourly(hourlyJson),
        )
    }

    private fun checkConfiguration(config: ApiConfig) {
        if (!config.isConfigured) {
            throw WeatherApiException(
                "还没有填写和风天气 API Host 与 API Key。",
                configurationError = true,
            )
        }
    }

    private fun request(config: ApiConfig, path: String): JSONObject {
        val baseUrl = config.normalizedHost()
        if (!baseUrl.startsWith("https://", ignoreCase = true)) {
            throw WeatherApiException(
                "API Host 必须使用 HTTPS。",
                configurationError = true,
            )
        }

        val connection = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Accept-Encoding", "gzip")
            setRequestProperty("User-Agent", "ChirishioWeather/1.0 Android")
            if (config.usesJwt) {
                setRequestProperty("Authorization", "Bearer ${config.key.trim()}")
            } else {
                setRequestProperty("X-QW-Api-Key", config.key.trim())
            }
        }

        try {
            val status = connection.responseCode
            val responseText = readBody(connection, status !in 200..299)
            if (status !in 200..299) {
                val parsed = runCatching { JSONObject(responseText) }.getOrNull()
                val apiMessage = parsed?.optString("message").orEmpty()
                val apiCode = parsed?.optString("code").orEmpty()
                val reason = when {
                    apiMessage.isNotBlank() -> apiMessage
                    status == 401 || status == 403 ->
                        "API Key、JWT 或 API Host 不正确，请重新检查设置。"
                    else -> "和风天气返回 HTTP $status。"
                }
                throw WeatherApiException(
                    if (apiCode.isNotBlank()) "$reason（$apiCode）" else reason,
                    configurationError = status == 401 || status == 403,
                )
            }
            return runCatching { JSONObject(responseText) }.getOrElse {
                throw WeatherApiException("和风天气返回了无法解析的数据。")
            }
        } catch (error: WeatherApiException) {
            throw error
        } catch (error: Exception) {
            throw WeatherApiException(
                "网络请求失败，请检查手机网络后再试。",
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun readBody(connection: HttpURLConnection, useErrorStream: Boolean): String {
        val raw: InputStream? = if (useErrorStream) {
            connection.errorStream
        } else {
            connection.inputStream
        }
        if (raw == null) return ""
        val decoded = if (
            connection.contentEncoding?.contains("gzip", ignoreCase = true) == true
        ) {
            GZIPInputStream(raw)
        } else {
            raw
        }
        return decoded.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun ensureApiSuccess(json: JSONObject) {
        val code = json.optString("code")
        if (code.isBlank() || code == "200") return
        val message = json.optString("message")
        val readable = when {
            message.isNotBlank() -> message
            code == "401" || code == "403" ->
                "API Key、JWT 或 API Host 不正确，请重新检查设置。"
            code == "404" -> "和风天气 API Host 或请求地址不正确。"
            code == "429" -> "请求次数过多，请稍后再试。"
            else -> "和风天气返回错误代码 $code。"
        }
        throw WeatherApiException(
            "$readable（$code）",
            configurationError = code == "401" || code == "403" || code == "404",
        )
    }

    private fun parseCurrent(json: JSONObject): CurrentWeather {
        val condition = json.optJSONObject("condition")
        val wind = json.optJSONObject("wind")
        val precipitation = json.optJSONObject("precipitation")
        return CurrentWeather(
            validTime = json.optString("validTime"),
            condition = condition?.optString("text").orEmpty().ifBlank { "未知天气" },
            code = condition?.optString("code").orEmpty(),
            temperature = json.optJSONObject("temperature")?.optDouble("value") ?: 0.0,
            feelsLike = json.optJSONObject("feelsLike")?.nullableDouble("value"),
            humidity = json.nullableDouble("humidity"),
            windDirection = wind?.optJSONObject("direction")
                ?.optString("compass")
                .orEmpty()
                .ifBlank { "--" },
            windScale = wind?.nullableInt("scale"),
            windSpeed = wind?.optJSONObject("speed")?.nullableDouble("value"),
            precipitation = precipitation?.optJSONObject("amount")?.nullableDouble("value"),
            pressure = json.optJSONObject("pressure")?.nullableDouble("value"),
            visibility = json.optJSONObject("visibility")?.nullableDouble("value"),
        )
    }

    private fun parseDaily(json: JSONObject): List<DailyForecast> {
        val days = json.optJSONArray("days") ?: JSONArray()
        return buildList {
            for (index in 0 until days.length()) {
                val item = days.optJSONObject(index) ?: continue
                val day = item.optJSONObject("daytime")
                val night = item.optJSONObject("nighttime")
                add(
                    DailyForecast(
                        forecastTime = item.optString("forecastStartTime"),
                        maxTemperature = item.optJSONObject("temperatureMax")
                            ?.optDouble("value") ?: 0.0,
                        minTemperature = item.optJSONObject("temperatureMin")
                            ?.optDouble("value") ?: 0.0,
                        dayCondition = day?.optJSONObject("condition")
                            ?.optString("text").orEmpty().ifBlank { "未知" },
                        dayCode = day?.optJSONObject("condition")
                            ?.optString("code").orEmpty(),
                        nightCondition = night?.optJSONObject("condition")
                            ?.optString("text").orEmpty().ifBlank { "未知" },
                        nightCode = night?.optJSONObject("condition")
                            ?.optString("code").orEmpty(),
                        precipitationProbability = day?.optJSONObject("precipitation")
                            ?.nullableDouble("probability"),
                        sunrise = item.optJSONObject("astro")?.optString("sunrise"),
                        sunset = item.optJSONObject("astro")?.optString("sunset"),
                    )
                )
            }
        }
    }

    private fun parseHourly(json: JSONObject): List<HourlyForecast> {
        val hours = json.optJSONArray("hours") ?: JSONArray()
        return buildList {
            for (index in 0 until hours.length()) {
                val item = hours.optJSONObject(index) ?: continue
                add(
                    HourlyForecast(
                        forecastTime = item.optString("forecastTime"),
                        temperature = item.optJSONObject("temperature")
                            ?.optDouble("value") ?: 0.0,
                        condition = item.optJSONObject("condition")
                            ?.optString("text").orEmpty().ifBlank { "未知" },
                        code = item.optJSONObject("condition")
                            ?.optString("code").orEmpty(),
                        precipitationProbability = item.optJSONObject("precipitation")
                            ?.nullableDouble("probability"),
                    )
                )
            }
        }
    }

    private fun JSONObject.nullableDouble(name: String): Double? =
        if (has(name) && !isNull(name)) optDouble(name) else null

    private fun JSONObject.nullableInt(name: String): Int? =
        if (has(name) && !isNull(name)) optInt(name) else null
}
