# 尘汐天气

一个支持 Open-Meteo 与和风天气数据源的原生 Android 天气 App。

## 功能

- 支持 Open-Meteo 与和风天气两种天气数据源切换
- Open-Meteo 无需密钥并作为默认数据源
- 按城市、区县搜索并添加地区
- 保存多个地区并在顶部快速切换
- 长按地区标签或点击关闭图标删除地区
- 当前气温、体感温度、天气现象、湿度、风、降水、能见度和气压
- 未来 7 天最高/最低气温、白天/夜间天气和降水概率
- 未来 24 小时逐小时天气
- API Host 与 API Key 在 App 内单独配置，不写入源码
- 刷新失败时保留明确的重试或设置入口

## 运行

1. 用 Android Studio 打开本目录。
2. 等待 Gradle Sync 完成，或执行：

   ```powershell
   .\gradlew.bat assembleDebug
   ```

3. 在 Android 设备或模拟器中运行 `app`。
4. 首次启动默认使用 Open-Meteo，不需要填写密钥。
5. 点击主界面的“数据源”或设置按钮可切换接口：
   - **Open-Meteo**：无需密钥
   - **和风天气**：需要 API Host 和 API Key
6. 如果选择和风天气，请填写和风天气控制台提供的：
   - API Host，例如 `abcxyz.qweatherapi.com`
   - API Key

配置保存在本机应用的私有 SharedPreferences 中。正式发布时，建议把密钥迁移到自己的后端或采用短时 JWT，避免长期凭据直接保存在客户端。

默认地区为湖南省长沙市岳麓区。Open-Meteo 的中文区县搜索能力有限，添加地区时可以尝试城市英文或拼音，例如 `Changsha`。

## 正式签名

Release 构建会从项目外的 `../AndroidKeys/keystore.properties` 读取签名信息：

```powershell
.\gradlew.bat assembleRelease bundleRelease
```

也可以通过 `CHIRISHIO_KEYSTORE_PROPERTIES` 环境变量指定签名属性文件。密钥库、密码和属性文件均不得提交到 Git 仓库。

## 代码结构

```text
app/src/main/java/com/weiweian/weather/
├── MainActivity.kt                 # 页面、地区切换、搜索和设置交互
├── data/
│   ├── Models.kt                   # 配置、地区与天气数据模型
│   ├── Preferences.kt              # API 配置和多地区持久化
│   ├── OpenMeteoApi.kt             # Open-Meteo 天气与地理搜索
│   ├── QWeatherApi.kt              # 和风天气天气与地理搜索
│   └── WeatherRepository.kt        # 多数据源路由
└── ui/
    └── WeatherPresentation.kt      # 天气图标、风向、日期时间和文案
```

使用的主要接口：

- Open-Meteo Forecast API 与 Geocoding API
- `GET /geo/v2/city/lookup`：城市/区县搜索
- `GET /weather/v1/current/{latitude}/{longitude}`：当前天气
- `GET /weather/v1/daily/{latitude}/{longitude}?days=7`：7 天预报
- `GET /weather/v1/hourly/{latitude}/{longitude}?hours=24`：24 小时逐小时预报

接口文档：<https://dev.qweather.com/docs/api/>

## 项目文档

- [HANDOFF.md](HANDOFF.md)：跨对话交接与当前状态
- [ARCHITECTURE.md](ARCHITECTURE.md)：模块和运行数据流
- [DECISIONS.md](DECISIONS.md)：关键技术决策
- [CHANGELOG.md](CHANGELOG.md)：版本变更记录

## 构建信息

- `minSdk 23`
- `targetSdk 37`
- Android Gradle Plugin 9.0.1 + Gradle 9.1
- Kotlin + Android Views + Material Components
- 调试 APK：`app/build/outputs/apk/debug/app-debug.apk`
