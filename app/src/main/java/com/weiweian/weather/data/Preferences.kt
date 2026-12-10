package com.weiweian.weather.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 保存当前天气接口选择以及和风天气 API Host/Key。 */
class ConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("qweather_config", Context.MODE_PRIVATE)

    fun load(): ApiConfig = ApiConfig(
        host = prefs.getString(KEY_HOST, "").orEmpty(),
        key = prefs.getString(KEY_KEY, "").orEmpty(),
    )

    fun save(config: ApiConfig) {
        prefs.edit()
            .putString(KEY_HOST, config.host.trim())
            .putString(KEY_KEY, config.key.trim())
            .apply()
    }

    fun provider(): WeatherProvider = WeatherProvider.fromStorage(
        prefs.getString(KEY_PROVIDER, WeatherProvider.OPEN_METEO.storageValue)
    )

    fun saveProvider(provider: WeatherProvider) {
        prefs.edit()
            .putString(KEY_PROVIDER, provider.storageValue)
            .apply()
    }

    private companion object {
        const val KEY_HOST = "api_host"
        const val KEY_KEY = "api_key"
        const val KEY_PROVIDER = "weather_provider"
    }
}

/** 保存用户地点列表、当前地点，并处理旧版默认地点的数据迁移。 */
class LocationStore(context: Context) {
    private val prefs = context.getSharedPreferences("saved_locations", Context.MODE_PRIVATE)

    init {
        if (!prefs.contains(KEY_LOCATIONS)) {
            save(defaultLocations(), DEFAULT_LOCATION_ID)
        } else if (prefs.getInt(KEY_DATA_VERSION, 1) < 2) {
            val existing = all()
            if (existing.size == 1 && existing.first().id == LEGACY_DEFAULT_LOCATION_ID) {
                save(defaultLocations(), DEFAULT_LOCATION_ID)
            }
        }
        prefs.edit().putInt(KEY_DATA_VERSION, 2).apply()
    }

    fun all(): List<SavedLocation> {
        val raw = prefs.getString(KEY_LOCATIONS, null) ?: return defaultLocations()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    add(item.toLocation())
                }
            }
        }.getOrElse { defaultLocations() }
    }

    fun selected(): SavedLocation {
        val locations = all()
        val selectedId = prefs.getString(KEY_SELECTED, DEFAULT_LOCATION_ID)
        return locations.firstOrNull { it.id == selectedId } ?: locations.first()
    }

    fun select(locationId: String) {
        prefs.edit().putString(KEY_SELECTED, locationId).apply()
    }

    /**
     * 返回 true 表示新增成功；地点已存在时返回 false 并自动选中已有地点。
     */
    fun add(location: SavedLocation): Boolean {
        val locations = all().toMutableList()
        val existing = locations.firstOrNull {
            it.id == location.id ||
                (it.latitude == location.latitude && it.longitude == location.longitude)
        }
        if (existing != null) {
            select(existing.id)
            return false
        }
        locations.add(location)
        save(locations, location.id)
        return true
    }

    /**
     * 至少保留一个地区，返回删除后的当前选中地区。
     */
    fun remove(locationId: String): SavedLocation {
        val locations = all().toMutableList()
        if (locations.size > 1) {
            locations.removeAll { it.id == locationId }
        }
        val nextSelected = if (selected().id == locationId) {
            locations.first().id
        } else {
            selected().id
        }
        save(locations, nextSelected)
        return locations.first { it.id == nextSelected }
    }

    private fun save(locations: List<SavedLocation>, selectedId: String) {
        val array = JSONArray()
        locations.forEach { array.put(it.toJson()) }
        prefs.edit()
            .putString(KEY_LOCATIONS, array.toString())
            .putString(KEY_SELECTED, selectedId)
            .apply()
    }

    private fun JSONObject.toLocation(): SavedLocation = SavedLocation(
        id = optString("id"),
        name = optString("name"),
        province = optString("province"),
        city = optString("city"),
        country = optString("country"),
        latitude = optDouble("latitude"),
        longitude = optDouble("longitude"),
    )

    private fun SavedLocation.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("province", province)
        .put("city", city)
        .put("country", country)
        .put("latitude", latitude)
        .put("longitude", longitude)

    private fun defaultLocations(): List<SavedLocation> = listOf(
        SavedLocation(
            id = DEFAULT_LOCATION_ID,
            name = "岳麓区",
            province = "湖南省",
            city = "长沙市",
            country = "中国",
            latitude = 28.23500,
            longitude = 112.93100,
        )
    )

    private companion object {
        const val KEY_LOCATIONS = "locations"
        const val KEY_SELECTED = "selected"
        const val KEY_DATA_VERSION = "data_version"
        const val DEFAULT_LOCATION_ID = "chirishio-yuelu"
        const val LEGACY_DEFAULT_LOCATION_ID = "101010300"
    }
}
