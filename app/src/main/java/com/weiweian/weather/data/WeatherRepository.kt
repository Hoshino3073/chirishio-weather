package com.weiweian.weather.data

/**
 * 天气数据源路由层。新增 Provider 时扩展 WeatherProvider 并在此接入，
 * 对外统一返回 WeatherBundle 和 SavedLocation。
 */
class WeatherRepository {
    private val openMeteoApi = OpenMeteoApi()
    private val qWeatherApi = QWeatherApi()

    fun fetchWeather(
        provider: WeatherProvider,
        config: ApiConfig,
        location: SavedLocation,
    ): WeatherBundle = when (provider) {
        WeatherProvider.OPEN_METEO -> openMeteoApi.fetchWeather(location)
        WeatherProvider.QWEATHER -> qWeatherApi.fetchWeather(config, location)
    }

    fun searchLocations(
        provider: WeatherProvider,
        config: ApiConfig,
        query: String,
    ): List<SavedLocation> = when (provider) {
        WeatherProvider.OPEN_METEO -> openMeteoApi.searchLocations(query)
        WeatherProvider.QWEATHER -> qWeatherApi.searchLocations(config, query)
    }
}
