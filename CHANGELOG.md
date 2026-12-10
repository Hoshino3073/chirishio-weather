# Changelog

本项目版本采用 `MAJOR.MINOR.PATCH`，Android `versionCode` 每次发布递增。

## [Unreleased]

### Planned

- 自动化测试
- 更完整的中文区县搜索
- 天气预警与空气质量
- GitHub Actions 构建和发布

## [1.1.1] - 2026-12-09

### Changed

- 配置正式 Release 签名
- `versionCode` 提升到 3
- 发布正式签名 APK 和 AAB

### Notes

- 1.1.0 使用 Debug 签名，用户需要卸载后才能安装 1.1.1

## [1.1.0] - 2026-12-08

### Added

- Open-Meteo 与和风天气多接口切换
- Open-Meteo 当前天气、7 天和逐小时预报
- Provider 选择界面及密钥要求提示
- Open-Meteo 地理搜索

### Changed

- 默认数据源改为 Open-Meteo
- 默认地区改为湖南省长沙市岳麓区

### Notes

- 1.1.0 GitHub APK 为 Debug 签名

## [1.0.0] - 2026-12-08

### Added

- 首个 Android 版本
- 和风天气当前、7 天和 24 小时预报
- 多地区搜索、添加、切换和删除
- 接口配置和错误处理

### Fixed

- 天气描述与预报次行文字截断
- 滚动内容进入状态栏区域

### Changed

- 应用正式命名为“尘汐天气”
- 页面英文品牌改为 `CHIRISHIO WEATHER`
