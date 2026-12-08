package com.weiweian.weather.data

enum class WeatherProvider(
    val storageValue: String,
    val displayName: String,
    val requiresKey: Boolean,
) {
    OPEN_METEO(
        storageValue = "open_meteo",
        displayName = "Open-Meteo",
        requiresKey = false,
    ),
    QWEATHER(
        storageValue = "qweather",
        displayName = "和风天气",
        requiresKey = true,
    );

    companion object {
        fun fromStorage(value: String?): WeatherProvider =
            entries.firstOrNull { it.storageValue == value } ?: OPEN_METEO
    }
}

data class ApiConfig(
    val host: String,
    val key: String,
) {
    val isConfigured: Boolean
        get() = host.isNotBlank() && key.isNotBlank()

    internal val usesJwt: Boolean
        get() = key.count { it == '.' } >= 2

    internal fun normalizedHost(): String {
        val trimmed = host.trim().trimEnd('/')
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) ->
                "https://" + trimmed.substringAfter("://")
            else -> "https://$trimmed"
        }
    }
}

data class SavedLocation(
    val id: String,
    val name: String,
    val province: String,
    val city: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
) {
    val shortLabel: String
        get() = name.ifBlank { city.ifBlank { "未命名地区" } }

    val fullLabel: String
        get() = listOf(province, city, name)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" · ")

    val regionLine: String
        get() = listOf(province, city)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" / ")
}

data class CurrentWeather(
    val validTime: String,
    val condition: String,
    val code: String,
    val temperature: Double,
    val feelsLike: Double?,
    val humidity: Double?,
    val windDirection: String,
    val windScale: Int?,
    val windSpeed: Double?,
    val precipitation: Double?,
    val pressure: Double?,
    val visibility: Double?,
)

data class DailyForecast(
    val forecastTime: String,
    val maxTemperature: Double,
    val minTemperature: Double,
    val dayCondition: String,
    val dayCode: String,
    val nightCondition: String,
    val nightCode: String,
    val precipitationProbability: Double?,
    val sunrise: String?,
    val sunset: String?,
)

data class HourlyForecast(
    val forecastTime: String,
    val temperature: Double,
    val condition: String,
    val code: String,
    val precipitationProbability: Double?,
)

data class WeatherBundle(
    val current: CurrentWeather,
    val daily: List<DailyForecast>,
    val hourly: List<HourlyForecast>,
)

class WeatherApiException(
    message: String,
    val configurationError: Boolean = false,
) : Exception(message)
