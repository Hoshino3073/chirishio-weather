package com.weiweian.weather

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.weiweian.weather.data.ApiConfig
import com.weiweian.weather.data.ConfigStore
import com.weiweian.weather.data.DailyForecast
import com.weiweian.weather.data.HourlyForecast
import com.weiweian.weather.data.LocationStore
import com.weiweian.weather.data.SavedLocation
import com.weiweian.weather.data.WeatherApiException
import com.weiweian.weather.data.WeatherBundle
import com.weiweian.weather.data.WeatherProvider
import com.weiweian.weather.data.WeatherRepository
import com.weiweian.weather.ui.WeatherPresentation
import java.util.concurrent.Executors

/**
 * 单 Activity 天气主页：负责接口/地区选择、异步刷新和 WeatherBundle 渲染。
 * 网络与 Provider 路由应留在 data 层，本类只处理 UI 状态和用户交互。
 */
class MainActivity : AppCompatActivity() {
    private lateinit var repository: WeatherRepository
    private lateinit var configStore: ConfigStore
    private lateinit var locationStore: LocationStore

    private lateinit var root: View
    private lateinit var mainScroll: NestedScrollView
    private lateinit var locationChips: LinearLayout
    private lateinit var loading: ProgressBar
    private lateinit var loadingScrim: View
    private lateinit var errorCard: MaterialCardView
    private lateinit var errorTitle: TextView
    private lateinit var errorMessage: TextView
    private lateinit var errorAction: MaterialButton
    private lateinit var currentLocation: TextView
    private lateinit var currentUpdated: TextView
    private lateinit var currentIcon: TextView
    private lateinit var currentTemp: TextView
    private lateinit var currentCondition: TextView
    private lateinit var currentFeels: TextView
    private lateinit var currentDetails: TextView
    private lateinit var hourlyContainer: LinearLayout
    private lateinit var dailyContainer: LinearLayout
    private lateinit var subtitleText: TextView
    private lateinit var providerStatus: TextView
    private lateinit var manageHint: TextView

    private val executor = Executors.newSingleThreadExecutor()
    private var weatherRequestGeneration = 0
    private var searchRequestGeneration = 0
    private var errorActionMode = ErrorAction.PROVIDER

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        repository = WeatherRepository()
        configStore = ConfigStore(this)
        locationStore = LocationStore(this)
        bindViews()
        applyInsets()
        bindActions()

        subtitleText.text = WeatherPresentation.nowDescription()
        renderLocationChips()
        updateProviderStatus()

        when (configStore.provider()) {
            WeatherProvider.OPEN_METEO -> loadWeather()
            WeatherProvider.QWEATHER -> {
                if (configStore.load().isConfigured) {
                    loadWeather()
                } else {
                    showConfigurationRequired()
                }
            }
        }
    }

    private fun bindViews() {
        root = findViewById(R.id.root)
        mainScroll = findViewById(R.id.mainScroll)
        locationChips = findViewById(R.id.locationChips)
        loading = findViewById(R.id.loading)
        loadingScrim = findViewById(R.id.loadingScrim)
        errorCard = findViewById(R.id.errorCard)
        errorTitle = findViewById(R.id.errorTitle)
        errorMessage = findViewById(R.id.errorMessage)
        errorAction = findViewById(R.id.errorAction)
        currentLocation = findViewById(R.id.currentLocation)
        currentUpdated = findViewById(R.id.currentUpdated)
        currentIcon = findViewById(R.id.currentIcon)
        currentTemp = findViewById(R.id.currentTemp)
        currentCondition = findViewById(R.id.currentCondition)
        currentFeels = findViewById(R.id.currentFeels)
        currentDetails = findViewById(R.id.currentDetails)
        hourlyContainer = findViewById(R.id.hourlyContainer)
        dailyContainer = findViewById(R.id.dailyContainer)
        subtitleText = findViewById(R.id.subtitleText)
        providerStatus = findViewById(R.id.providerStatus)
        manageHint = findViewById(R.id.manageHint)
    }

    private fun applyInsets() {
        WindowInsetsControllerCompat(window, root).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            mainScroll.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
    }

    private fun bindActions() {
        findViewById<MaterialButton>(R.id.settingsButton).setOnClickListener {
            showProviderDialog()
        }
        providerStatus.setOnClickListener {
            showProviderDialog()
        }
        findViewById<MaterialButton>(R.id.refreshButton).setOnClickListener {
            loadWeather()
        }
        errorAction.setOnClickListener {
            when (errorActionMode) {
                ErrorAction.PROVIDER -> showProviderDialog()
                ErrorAction.QWEATHER_SETTINGS -> showSettingsDialog(firstRun = false)
                ErrorAction.RETRY -> loadWeather()
            }
        }
    }

    private fun renderLocationChips() {
        val locations = locationStore.all()
        val selected = locationStore.selected()
        locationChips.removeAllViews()
        manageHint.isVisible = locations.size > 1

        locations.forEach { location ->
            val checked = location.id == selected.id
            val chip = Chip(this).apply {
                text = location.shortLabel
                isCheckable = true
                isChecked = checked
                isClickable = true
                textSize = 14f
                chipStrokeWidth = resources.displayMetrics.density
                setTextColor(chipTextColors())
                chipBackgroundColor = chipBackgroundColors()
                chipStrokeColor = chipStrokeColors()
                isCloseIconVisible = locations.size > 1
                if (locations.size > 1) {
                    setCloseIconResource(android.R.drawable.ic_menu_close_clear_cancel)
                    closeIconTint = ColorStateList.valueOf(
                        ContextCompat.getColor(
                            this@MainActivity,
                            if (checked) R.color.night_950 else R.color.cloud_200,
                        )
                    )
                }
            }
            chip.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(42),
            ).apply {
                marginEnd = dp(8)
            }
            chip.setOnClickListener {
                if (locationStore.selected().id != location.id) {
                    locationStore.select(location.id)
                    renderLocationChips()
                    loadWeather()
                }
            }
            chip.setOnLongClickListener {
                if (locations.size > 1) {
                    confirmRemoveLocation(location)
                } else {
                    Toast.makeText(
                        this,
                        "至少保留一个地区",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                true
            }
            chip.setOnCloseIconClickListener {
                if (locations.size > 1) confirmRemoveLocation(location)
            }
            locationChips.addView(chip)
        }

        val addButton = MaterialButton(this).apply {
            text = "＋ 区域"
            textSize = 13f
            minWidth = 0
            minimumWidth = 0
            cornerRadius = dp(22)
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.sun_400))
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#22FFFFFF"))
            strokeColor = ColorStateList.valueOf(Color.parseColor("#44FFCF70"))
            strokeWidth = dp(1)
            setOnClickListener { showLocationSearch() }
        }
        addButton.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            dp(42),
        )
        locationChips.addView(addButton)
    }

    private fun confirmRemoveLocation(location: SavedLocation) {
        MaterialAlertDialogBuilder(this)
            .setTitle("移除 ${location.shortLabel}？")
            .setMessage("这个地区会从“我的区域”中删除，随时可以重新搜索并添加。")
            .setNegativeButton("取消", null)
            .setPositiveButton("移除") { _, _ ->
                val next = locationStore.remove(location.id)
                renderLocationChips()
                loadWeather()
                Toast.makeText(this, "已切换到 ${next.shortLabel}", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun loadWeather() {
        val provider = configStore.provider()
        val config = configStore.load()
        if (provider.requiresKey && !config.isConfigured) {
            showConfigurationRequired()
            return
        }
        val location = locationStore.selected()
        val generation = ++weatherRequestGeneration
        setLoading(true)
        executor.execute {
            val result = runCatching {
                repository.fetchWeather(provider, config, location)
            }
            runOnUiThread {
                if (generation != weatherRequestGeneration) return@runOnUiThread
                setLoading(false)
                result.onSuccess { renderWeather(location, it) }
                    .onFailure { showWeatherError(it) }
            }
        }
    }

    private fun renderWeather(location: SavedLocation, weather: WeatherBundle) {
        errorCard.isVisible = false
        val current = weather.current
        currentLocation.text = location.fullLabel
        currentUpdated.text = "更新于 ${WeatherPresentation.timeOnly(current.validTime)}"
        currentIcon.text = WeatherPresentation.emoji(current.code)
        currentTemp.text = Math.round(current.temperature).toString()
        currentCondition.text = current.condition
        currentFeels.text = "体感 ${current.feelsLike?.let { "${Math.round(it)}°" } ?: "--"}"

        val humidity = current.humidity?.let { "${Math.round(it * 100)}%" } ?: "--"
        val wind = buildString {
            append(WeatherPresentation.compassToChinese(current.windDirection))
            current.windScale?.let { append(" $it 级") }
        }
        val precipitation = current.precipitation?.let { String.format("%.1f mm", it) } ?: "--"
        val visibilityMeters = current.visibility
        val visibility = when {
            visibilityMeters == null -> "--"
            visibilityMeters >= 1000 -> String.format("%.0f km", visibilityMeters / 1000)
            else -> String.format("%.0f m", visibilityMeters)
        }
        val pressure = current.pressure?.let { "${Math.round(it)} hPa" } ?: "--"
        currentDetails.text =
            "湿度 $humidity   ·   $wind   ·   能见度 $visibility\n" +
                "降水 $precipitation   ·   气压 $pressure"

        renderHourly(weather.hourly)
        renderDaily(weather.daily)
    }

    private fun renderHourly(hours: List<HourlyForecast>) {
        hourlyContainer.removeAllViews()
        hours.forEachIndexed { index, hour ->
            val item = LayoutInflater.from(this)
                .inflate(R.layout.item_hourly, hourlyContainer, false)
            item.findViewById<TextView>(R.id.hourTime).text =
                if (index == 0) "现在" else WeatherPresentation.timeOnly(hour.forecastTime)
            item.findViewById<TextView>(R.id.hourIcon).text =
                WeatherPresentation.emoji(hour.code)
            item.findViewById<TextView>(R.id.hourTemp).text =
                "${Math.round(hour.temperature)}°"
            item.findViewById<TextView>(R.id.hourCondition).text = hour.condition
            val probability = hour.precipitationProbability.toPercent()
            item.findViewById<TextView>(R.id.hourRain).text =
                if (probability > 0) "降水 $probability%" else " "
            hourlyContainer.addView(item)
        }
    }

    private fun renderDaily(days: List<DailyForecast>) {
        dailyContainer.removeAllViews()
        days.forEachIndexed { index, day ->
            val row = LayoutInflater.from(this)
                .inflate(R.layout.item_daily, dailyContainer, false)
            row.findViewById<TextView>(R.id.dayLabel).text = if (index == 0) {
                "今天\n${WeatherPresentation.compactDate(day.forecastTime)}"
            } else {
                WeatherPresentation.dayAndDate(day.forecastTime, index)
            }
            row.findViewById<TextView>(R.id.dayIcon).text =
                WeatherPresentation.emoji(day.dayCode)
            row.findViewById<TextView>(R.id.dayCondition).text =
                if (day.dayCondition == day.nightCondition) {
                    day.dayCondition
                } else {
                    "${day.dayCondition}转${day.nightCondition}"
                }
            val probability = day.precipitationProbability.toPercent()
            row.findViewById<TextView>(R.id.dayRain).text =
                "降水 $probability%"
            row.findViewById<TextView>(R.id.dayMin).text =
                "${Math.round(day.minTemperature)}°"
            row.findViewById<TextView>(R.id.dayMax).text =
                "${Math.round(day.maxTemperature)}°"
            dailyContainer.addView(row)
            if (index != days.lastIndex) {
                dailyContainer.addView(
                    LayoutInflater.from(this).inflate(R.layout.row_divider, dailyContainer, false)
                )
            }
        }
    }

    private fun showWeatherError(error: Throwable) {
        if (error is WeatherApiException && error.configurationError) {
            setErrorCard(
                title = "需要检查天气连接",
                message = error.message ?: "请检查和风天气设置。",
                action = ErrorAction.QWEATHER_SETTINGS,
                actionText = "去设置",
            )
            return
        }
        setErrorCard(
            title = "天气暂时没有回来",
            message = (error as? WeatherApiException)?.message
                ?: "网络请求失败，请稍后重试。",
            action = ErrorAction.RETRY,
            actionText = "重新加载",
        )
    }

    private fun showConfigurationRequired() {
        setLoading(false)
        setErrorCard(
            title = "需要配置和风天气",
            message = "填写你的 API Host 和 API Key 后，就能获取当前天气、7 天预报和逐小时天气。",
            action = ErrorAction.QWEATHER_SETTINGS,
            actionText = "去设置",
        )
    }

    private fun setErrorCard(
        title: String,
        message: String,
        action: ErrorAction,
        actionText: String,
    ) {
        errorActionMode = action
        errorTitle.text = title
        errorMessage.text = message
        errorAction.text = actionText
        errorCard.isVisible = true
    }

    private fun updateProviderStatus() {
        val provider = configStore.provider()
        val keyRequirement = if (provider.requiresKey) {
            "需要 API Host 和 API Key"
        } else {
            "无需密钥"
        }
        providerStatus.text = "数据源：${provider.displayName} · $keyRequirement"
    }

    private fun showProviderDialog() {
        val content = layoutInflater.inflate(R.layout.dialog_provider, null)
        val openMeteoCard = content.findViewById<MaterialCardView>(R.id.openMeteoCard)
        val qWeatherCard = content.findViewById<MaterialCardView>(R.id.qWeatherCard)
        val openMeteoRadio = content.findViewById<RadioButton>(R.id.openMeteoRadio)
        val qWeatherRadio = content.findViewById<RadioButton>(R.id.qWeatherRadio)
        var selection = configStore.provider()

        fun renderSelection() {
            openMeteoRadio.isChecked = selection == WeatherProvider.OPEN_METEO
            qWeatherRadio.isChecked = selection == WeatherProvider.QWEATHER
            openMeteoCard.strokeWidth = dp(
                if (selection == WeatherProvider.OPEN_METEO) 2 else 1
            )
            qWeatherCard.strokeWidth = dp(
                if (selection == WeatherProvider.QWEATHER) 2 else 1
            )
            openMeteoCard.strokeColor =
                if (selection == WeatherProvider.OPEN_METEO) {
                    ContextCompat.getColor(this, R.color.sun_400)
                } else {
                    Color.parseColor("#44C8D7E9")
                }
            qWeatherCard.strokeColor =
                if (selection == WeatherProvider.QWEATHER) {
                    ContextCompat.getColor(this, R.color.sun_400)
                } else {
                    Color.parseColor("#44C8D7E9")
                }
        }

        openMeteoCard.setOnClickListener {
            selection = WeatherProvider.OPEN_METEO
            renderSelection()
        }
        qWeatherCard.setOnClickListener {
            selection = WeatherProvider.QWEATHER
            renderSelection()
        }
        renderSelection()

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("选择天气接口")
            .setView(content)
            .setNegativeButton("取消", null)
            .setNeutralButton("和风配置", null)
            .setPositiveButton("使用此接口", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener {
                    configStore.saveProvider(selection)
                    weatherRequestGeneration++
                    updateProviderStatus()
                    dialog.dismiss()
                    when (selection) {
                        WeatherProvider.OPEN_METEO -> loadWeather()
                        WeatherProvider.QWEATHER -> {
                            if (configStore.load().isConfigured) {
                                loadWeather()
                            } else {
                                showSettingsDialog(firstRun = true)
                            }
                        }
                    }
                }
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL)
                .setOnClickListener {
                    configStore.saveProvider(WeatherProvider.QWEATHER)
                    weatherRequestGeneration++
                    updateProviderStatus()
                    dialog.dismiss()
                    showSettingsDialog(firstRun = false)
                }
        }
        dialog.show()
        dialog.window?.setBackgroundDrawable(
            ColorDrawable(ContextCompat.getColor(this, R.color.night_900))
        )
    }

    private fun showSettingsDialog(firstRun: Boolean) {
        val content = layoutInflater.inflate(R.layout.dialog_settings, null)
        val hostLayout = content.findViewById<TextInputLayout>(R.id.apiHostLayout)
        val keyLayout = content.findViewById<TextInputLayout>(R.id.apiKeyLayout)
        val hostInput = content.findViewById<TextInputEditText>(R.id.apiHostInput)
        val keyInput = content.findViewById<TextInputEditText>(R.id.apiKeyInput)
        val current = configStore.load()
        hostInput.setText(current.host)
        keyInput.setText(current.key)

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (firstRun) "连接和风天气" else "和风天气设置")
            .setView(content)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener {
                    val host = hostInput.text?.toString()?.trim().orEmpty()
                    val key = keyInput.text?.toString()?.trim().orEmpty()
                    hostLayout.error = when {
                        host.isBlank() -> "请填写 API Host"
                        !host.contains('.') -> "API Host 格式看起来不正确"
                        else -> null
                    }
                    keyLayout.error = if (key.isBlank()) "请填写 API Key" else null
                    if (hostLayout.error == null && keyLayout.error == null) {
                        configStore.save(ApiConfig(host, key))
                        configStore.saveProvider(WeatherProvider.QWEATHER)
                        dialog.dismiss()
                        renderLocationChips()
                        updateProviderStatus()
                        loadWeather()
                    }
                }
        }
        dialog.setOnDismissListener {
            if (
                configStore.provider() == WeatherProvider.QWEATHER &&
                !configStore.load().isConfigured
            ) {
                showConfigurationRequired()
            }
        }
        dialog.show()
        dialog.window?.setBackgroundDrawable(
            ColorDrawable(ContextCompat.getColor(this, R.color.night_900))
        )
    }

    private fun showLocationSearch() {
        val provider = configStore.provider()
        val config = configStore.load()
        if (provider.requiresKey && !config.isConfigured) {
            showSettingsDialog(firstRun = true)
            return
        }
        val content = layoutInflater.inflate(R.layout.dialog_location_search, null)
        val intro = content.findViewById<TextView>(R.id.searchIntro)
        val input = content.findViewById<TextInputEditText>(R.id.searchInput)
        val searchButton = content.findViewById<MaterialButton>(R.id.searchButton)
        val progress = content.findViewById<ProgressBar>(R.id.searchProgress)
        val hint = content.findViewById<TextView>(R.id.searchHint)
        val resultsScroll = content.findViewById<ScrollView>(R.id.searchResultsScroll)
        val results = content.findViewById<LinearLayout>(R.id.searchResults)
        intro.text = when (provider) {
            WeatherProvider.OPEN_METEO ->
                "使用 Open-Meteo 搜索地区。中文区县支持有限，也可以尝试 Changsha 这样的英文或拼音。"
            WeatherProvider.QWEATHER ->
                "输入城市或区县名称，搜索结果由和风天气 GeoAPI 返回。"
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("添加地区")
            .setView(content)
            .setNegativeButton("取消", null)
            .create()
        dialog.window?.setBackgroundDrawable(
            ColorDrawable(ContextCompat.getColor(this, R.color.night_900))
        )

        fun search() {
            val query = input.text?.toString()?.trim().orEmpty()
            if (query.isBlank()) {
                input.error = "请输入城市或区县名称"
                return
            }
            input.error = null
            val generation = ++searchRequestGeneration
            progress.isVisible = true
            resultsScroll.isVisible = false
            results.removeAllViews()
            hint.isVisible = true
            hint.text = "正在搜索“$query”..."
            searchButton.isEnabled = false
            executor.execute {
                val result = runCatching {
                    repository.searchLocations(provider, config, query)
                }
                runOnUiThread {
                    if (generation != searchRequestGeneration || !dialog.isShowing) {
                        return@runOnUiThread
                    }
                    progress.isVisible = false
                    searchButton.isEnabled = true
                    result.onSuccess { locations ->
                        if (locations.isEmpty()) {
                            hint.text = when (provider) {
                                WeatherProvider.OPEN_METEO ->
                                    "没有找到地区。可以尝试城市英文或拼音，例如 Changsha。"
                                WeatherProvider.QWEATHER ->
                                    "没有找到地区，试试只输入城市或区县名。"
                            }
                            return@onSuccess
                        }
                        hint.isVisible = false
                        resultsScroll.isVisible = true
                        locations.forEach { location ->
                            val row = layoutInflater.inflate(
                                R.layout.row_search_result,
                                results,
                                false,
                            )
                            row.findViewById<TextView>(R.id.resultName).text =
                                location.shortLabel
                            row.findViewById<TextView>(R.id.resultRegion).text =
                                buildString {
                                    append(location.regionLine)
                                    if (location.country.isNotBlank()) {
                                        if (isNotEmpty()) append(" · ")
                                        append(location.country)
                                    }
                                    if (location.id.isNotBlank()) {
                                        append(" · ")
                                        append(location.id)
                                    }
                                }
                            row.setOnClickListener {
                                val added = locationStore.add(location)
                                renderLocationChips()
                                dialog.dismiss()
                                loadWeather()
                                Toast.makeText(
                                    this,
                                    if (added) {
                                        "已添加 ${location.fullLabel}"
                                    } else {
                                        "已切换到 ${location.shortLabel}"
                                    },
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                            results.addView(row)
                        }
                    }.onFailure { error ->
                        hint.text = (error as? WeatherApiException)?.message
                            ?: "搜索失败，请稍后重试"
                    }
                }
            }
        }

        searchButton.setOnClickListener { search() }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                search()
                true
            } else {
                false
            }
        }
        dialog.setOnDismissListener { searchRequestGeneration++ }
        dialog.show()
        input.requestFocus()
    }

    private fun setLoading(isLoading: Boolean) {
        loading.isVisible = isLoading
        loadingScrim.isVisible = isLoading
        loadingScrim.isClickable = isLoading
        findViewById<MaterialButton>(R.id.refreshButton).isEnabled = !isLoading
    }

    private fun chipTextColors(): ColorStateList = ColorStateList(
        arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(),
        ),
        intArrayOf(
            ContextCompat.getColor(this, R.color.night_950),
            ContextCompat.getColor(this, R.color.cloud_50),
        ),
    )

    private fun chipBackgroundColors(): ColorStateList = ColorStateList(
        arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(),
        ),
        intArrayOf(
            ContextCompat.getColor(this, R.color.sun_400),
            Color.parseColor("#26FFFFFF"),
        ),
    )

    private fun chipStrokeColors(): ColorStateList = ColorStateList(
        arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(),
        ),
        intArrayOf(
            ContextCompat.getColor(this, R.color.sun_400),
            Color.parseColor("#38FFFFFF"),
        ),
    )

    private fun Double?.toPercent(): Int {
        if (this == null) return 0
        return Math.round(if (this <= 1.0) this * 100 else this).toInt()
    }

    private fun dp(value: Int): Int =
        Math.round(value * resources.displayMetrics.density)

    override fun onDestroy() {
        weatherRequestGeneration++
        searchRequestGeneration++
        executor.shutdownNow()
        super.onDestroy()
    }

    private enum class ErrorAction {
        PROVIDER,
        QWEATHER_SETTINGS,
        RETRY,
    }
}
