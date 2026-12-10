# 尘汐天气交接文档

> 新对话先读本文件。目标是在 30 秒内恢复项目全局认知，不需要重读聊天历史。
>
> 最后核对：2026-12-10  
> 当前版本：1.1.1（versionCode 3）  
> 当前分支：main  
> 交接文档基线提交：8596d98 Configure signed release builds for v1.1.1

## 项目是什么

尘汐天气是一个原生 Android 天气应用。它支持 Open-Meteo 和和风天气两种数据源，
可以搜索并保存多个地区，展示当前天气、未来 7 天和未来 24 小时预报。

- GitHub：<https://github.com/Hoshino3073/chirishio-weather>
- 最新 Release：<https://github.com/Hoshino3073/chirishio-weather/releases/tag/v1.1.1>
- 包名：`com.weiweian.weather`
- 应用显示名：`尘汐天气`
- 默认数据源：Open-Meteo（无需密钥）
- 默认地区：湖南省长沙市岳麓区

## 已完成功能

- Open-Meteo / 和风天气数据源切换
- 接口选择界面明确显示“无需密钥”或“需要 API Host 和 API Key”
- Open-Meteo 当前天气、7 天预报、24 小时预报和地理搜索
- 和风天气当前天气、7 天预报、24 小时预报和 GeoAPI 地区搜索
- 多地区保存、标签切换、长按或关闭按钮删除
- 当前温度、体感、湿度、风、降水、能见度和气压
- 7 天最高/最低温度、天气描述和降水概率
- 24 小时逐小时温度、天气和降水概率
- 加载、网络错误、配置错误和重试状态
- 正式 Release 签名配置
- GitHub Release 已发布签名 APK 和 AAB

## 未完成与已知限制

1. Open-Meteo 的中文区县地理词库较弱。中文“长沙”可能得到多个同名地点，
   使用 `Changsha` 更可靠；代码对“岳麓”保留了默认地区回退。
2. 没有 GPS 自动定位，地区由用户手动搜索或默认地区决定。
3. 没有天气预警、空气质量、生活指数和分钟级降水。
4. 和风天气 API Key 保存在应用私有 SharedPreferences 中。它不会进入源码，
   但对于正式商业产品，仍建议改为后端代理或短时 JWT。
5. 当前没有自动化单元测试和 UI 测试，主要依赖编译、接口样本和真机检查。
6. `.tooling/maven-repo` 是当前开发机的离线构建加速缓存，不属于源码交付物。
7. 在缺少签名属性文件时，Release 构建会退化为未签名任务；正式发布必须确认签名配置已加载。

## 技术栈

- Kotlin
- Android Views + Material Components
- 单 Activity
- AGP 9.0.1
- Gradle 9.1.0
- compileSdk / targetSdk 37
- minSdk 23
- Java / Kotlin JVM target 17
- Android 内置 `HttpURLConnection`、`org.json`
- SharedPreferences

## 目录结构

```text
.
├── app/
│   ├── build.gradle.kts             # 版本、Release 签名、依赖
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/weiweian/weather/
│       │   ├── MainActivity.kt      # 页面、弹窗、交互和异步刷新
│       │   ├── data/
│       │   │   ├── Models.kt        # Provider、地点、天气模型
│       │   │   ├── Preferences.kt   # 配置、地点持久化与迁移
│       │   │   ├── OpenMeteoApi.kt  # Open-Meteo 接口与字段转换
│       │   │   ├── QWeatherApi.kt   # 和风天气接口与字段转换
│       │   │   └── WeatherRepository.kt
│       │   └── ui/
│       │       └── WeatherPresentation.kt
│       └── res/                     # 页面、弹窗、图标与主题
├── ARCHITECTURE.md
├── DECISIONS.md
├── CHANGELOG.md
├── README.md
└── HANDOFF.md
```

## 核心技术决策

- 用 `WeatherRepository` 按 `WeatherProvider` 路由，而不是把接口判断散落在 UI。
- Open-Meteo 是默认源，因为无需注册即可使用，降低首次启动门槛。
- 和风天气保留，因为中文地区和中文天气数据更完整。
- 地点统一保存为 `SavedLocation` 经纬度和行政区文本；天气接口不依赖地点名称。
- Open-Meteo 的 WMO 天气代码在 `OpenMeteoApi.kt` 中转换为中文描述和现有图标代码，
  这样 UI 不需要认识两套天气代码。
- 当前规模使用 SharedPreferences，而不是数据库。
- 网络请求使用单线程 `ExecutorService`，用请求 generation 丢弃过期结果。
- Release 密钥和密码放在仓库外，由 Gradle 通过 `keystore.properties` 读取。

详细原因见 [DECISIONS.md](DECISIONS.md)。

## 运行时数据流

```text
MainActivity
  ├── ConfigStore.provider() / load()
  ├── LocationStore.selected()
  └── WeatherRepository
        ├── OpenMeteoApi.fetchWeather()
        └── QWeatherApi.fetchWeather()
              ↓
          WeatherBundle
              ↓
      renderWeather / renderHourly / renderDaily
```

## 持久化

`ConfigStore` 使用 SharedPreferences 文件 `qweather_config`：

- `weather_provider`：`open_meteo` 或 `qweather`
- `api_host`
- `api_key`

`LocationStore` 使用 SharedPreferences 文件 `saved_locations`：

- `locations`：JSON 数组
- `selected`：当前地点 ID
- `data_version`：地点数据迁移版本

旧版只有一个北京朝阳默认地点时，数据版本升级会把默认地点替换为岳麓区；
已有多个地点时保留用户数据。

## 如何启动

1. Android Studio 打开项目根目录。
2. 确认 `local.properties` 中的 `sdk.dir` 指向本机 Android SDK。
3. Gradle Sync。
4. 运行 `app`，或构建 Debug APK：

```powershell
.\gradlew.bat assembleDebug
```

Open-Meteo 在首次启动时可直接工作，不需要 API Key。

## 正式构建与签名

签名属性默认从项目外读取：

```text
<project-parent>/AndroidKeys/keystore.properties
```

可用环境变量覆盖：

```text
CHIRISHIO_KEYSTORE_PROPERTIES
```

正式构建：

```powershell
.\gradlew.bat assembleRelease bundleRelease
```

产物：

```text
app/build/outputs/apk/release/app-release.apk
app/build/outputs/bundle/release/app-release.aab
```

当前签名证书：

```text
CN=Chirishio Weather, OU=Mobile, O=Chirishio,
L=Changsha, ST=Hunan, C=CN
```

证书 SHA-256：

```text
D1:54:89:5A:99:08:75:76:A9:C3:EE:E2:17:F5:F4:6D:32:F4:F8:3F:90:53:03:3F:EF:63:F8:3F:90:6E:94:C3
```

密钥库和密码必须离线备份。丢失密钥将无法为直接安装 APK 的老用户提供升级。

## 测试与验证

最低验证流程：

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease bundleRelease
```

APK 签名验证：

```powershell
apksigner verify --verbose --print-certs app\build\outputs\apk\release\app-release.apk
```

Release 发布前检查：

- `versionCode` 必须高于已发布版本。
- 默认 Open-Meteo 无需配置即可加载岳麓区。
- 切换和风天气时出现 API Host / API Key 配置。
- 添加、切换、删除地区后重启应用，状态仍保留。
- 检查当前、7 天、24 小时数据都有内容。
- 验证签名证书指纹没有变化。

## 发布流程

1. 更新 `versionCode` 和 `versionName`。
2. 更新 `CHANGELOG.md`。
3. 构建签名 APK 和 AAB。
4. 用 `apksigner` 验证 APK。
5. 提交并推送 `main`。
6. 创建 `vX.Y.Z` GitHub Release，附上 APK；AAB 可选上传。
7. 如果签名发生变化，明确提示用户先卸载旧版。

## 下一步优先级

1. 为 WMO 映射、QWeather JSON 解析、地点迁移增加单元测试。
2. 增加中文区县无密钥搜索方案，或内置可维护的中国行政区坐标表。
3. 为 Key/Token 增加安全存储或后端代理。
4. 增加天气预警和空气质量。
5. 增加定位权限、当前位置查询和边界状态处理。
6. 配置 GitHub Actions：构建、测试、签名和 Release 自动化。
7. 准备 Google Play 商店资料、隐私政策、截图和 AAB 上传。

## 重要警告

- 不要把 `*.jks`、`keystore.properties`、API Key 或密码提交到 Git。
- 不要为已经公开的版本重新使用相同 `versionCode`。
- 不要更换正式签名密钥，除非明确接受老用户无法升级。
- 修改天气字段时同时检查 Open-Meteo 和和风天气两条路径。
- 后续对话若发现文档与代码不一致，以代码和 Git 最近提交为准，并更新本文档。
