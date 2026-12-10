# Architecture

## Overview

尘汐天气使用单 Activity 的轻量分层结构。UI 负责交互和渲染，数据层负责
Provider 路由、网络请求、JSON 转换与持久化。当前不引入数据库、依赖注入框架
或响应式架构，目的是保持工程体积和调试成本可控。

## Runtime Components

### MainActivity

职责：

- 绑定页面控件和按钮
- 加载当前 Provider 与地区
- 发起异步天气/地区搜索
- 渲染当前、逐小时和未来 7 天数据
- 显示数据源选择、和风天气配置、错误和加载状态

线程规则：

- 网络请求运行在单线程 `ExecutorService`
- UI 更新通过 `runOnUiThread`
- `weatherRequestGeneration` 和 `searchRequestGeneration` 用于丢弃过期结果

### WeatherRepository

唯一的天气 Provider 路由层：

```kotlin
fetchWeather(provider, config, location)
searchLocations(provider, config, query)
```

新增 Provider 时，应扩展 `WeatherProvider` 和本类，不应在 `MainActivity`
中按接口名称直接写请求代码。

### OpenMeteoApi

- Forecast API：当前、24 小时、7 天
- Geocoding API：地点搜索
- 不需要密钥
- 将 WMO 天气代码转换为中文描述和现有 UI 图标代码
- 将温度、湿度、风速、风向、能见度转换成 `WeatherBundle` 统一模型

### QWeatherApi

- `/weather/v1/current`
- `/weather/v1/daily`
- `/weather/v1/hourly`
- `/geo/v2/city/lookup`
- 需要专属 API Host 和 API Key/JWT
- 请求头由凭据形式自动选择 `X-QW-Api-Key` 或 Bearer JWT

### Persistence

`ConfigStore` 和 `LocationStore` 使用应用私有 SharedPreferences。

优点：

- 数据量小，启动读取简单
- 不需要数据库迁移框架

限制：

- 不适合大量历史天气或复杂查询
- Key 不是硬件级安全存储

## Domain Models

- `WeatherProvider`：数据源标识和是否需要密钥
- `SavedLocation`：地点 ID、行政区、经纬度
- `CurrentWeather`：当前天气
- `DailyForecast`：日预报
- `HourlyForecast`：小时预报
- `WeatherBundle`：一次刷新所需的完整结果

所有 Provider 必须输出同一套模型，UI 不直接读取供应商 JSON。

## UI Structure

- `activity_main.xml`：主滚动页面
- `dialog_provider.xml`：接口选择
- `dialog_settings.xml`：和风天气配置
- `dialog_location_search.xml`：地区搜索
- `item_hourly.xml` / `item_daily.xml`：动态列表项

动态列表直接添加到 `LinearLayout`，当前数据量最多约 24 + 7 项，不需要 RecyclerView。

## Build and Release

- AGP 9.0.1
- Gradle 9.1.0
- Release 启用 R8 和资源压缩
- 签名属性在项目外读取
- `signingPropertiesFile.exists()` 用于允许没有密钥的开发环境继续 Debug 构建

正式 Release 构建必须确认 `validateSigningRelease` 执行成功，并用 `apksigner` 验证。

## Security Boundaries

- GitHub 不保存签名密钥
- 和风天气 Key 只保存在设备应用私有目录
- HTTP 只允许 HTTPS
- 后续商业化建议把第三方 Key 放到受控后端
