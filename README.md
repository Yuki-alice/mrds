# Mrds

Mrds 是面向 Android、iOS 和 Desktop（JVM）的 Kotlin Multiplatform 客户端。三端共用 Compose 界面。目前可启动到信息流空状态，已接入 Navigation 3、Koin、Room 帖子索引和播放进度。内容解析、阅读和离线下载的计划见 [架构与里程碑](docs/ARCHITECTURE.md)。

当前按[交付计划](docs/ROADMAP.md)优先做[核心验证](docs/CORE_VALIDATION.md)。Windows / JVM 已用公开新闻帖验证动态域名发现、Coil 3 图片解密与缓存、ZoomImage 分块渲染、MediaMP 0.6.0 在线 HLS 播放、定位、暂停恢复和本地续播。Android API 35 模拟器已用真实视频验证触控、前后台恢复和断网冷启动后的离线重播。图片加载无需浏览器。正式文章页尚未接入，移动端仍需实机验证。

技术选型见[架构文档第 2 节](docs/ARCHITECTURE.md#2-工具链与技术选型)，其中区分了已接入的依赖、从 [kmp-awesome](https://github.com/terrakok/kmp-awesome) 选定的库和平台兼容性限制。

## 工程结构

[Gradle 配置](settings.gradle.kts) 注册了五个有独立构建脚本的模块。iOS 由 Xcode 构建。

| 路径 | 职责 |
| --- | --- |
| [androidApp](androidApp/) 和 [desktopApp](desktopApp/) | Android Activity、桌面窗口与各平台打包，均依赖 `:shared` |
| [iosApp](iosApp/) | Swift 入口和 Xcode 工程，通过 `Shared.framework` 加载共享界面 |
| [shared](shared/) | KMP 共享应用，负责 UI、导航、依赖装配、数据访问和平台适配 |
| [core/database](core/database/) | Room 3、Bundled SQLite、DAO 和 [数据库结构快照](core/database/schemas/)，仅此模块启用 KSP |
| [core/parser](core/parser/) | KMP 网页解析、广告过滤、媒体提取和快照测试 |

[共享源码](shared/src/commonMain/kotlin/com/app/mrds/) 按 Kotlin 包划分。应用入口为 `App.kt`，`di/` 装配依赖，`navigation/` 管理导航栈，`core/` 放通用能力，`data/` 放业务数据实现，`feature/` 按功能组织页面。新增页面通常只需在 `shared` 内添加包。根目录的 `core/media/` 与 `core/download/` 仅预留位置，当前不参与构建。

## 构建与运行

使用 JDK 21 和仓库自带的 Gradle Wrapper。Android 需要 SDK 37.1，应用最低支持 API 24。在 Windows 上将 `./gradlew` 换成 `.\gradlew.bat`。

| 目标 | 命令 |
| --- | --- |
| 共享代码元数据编译 | `./gradlew :shared:compileCommonMainKotlinMetadata` |
| Android 宿主机测试（无需模拟器） | `./gradlew :shared:testAndroidHostTest` |
| Android 模拟器播放验证 | [独立验证包与 ADB 脚本](docs/CORE_VALIDATION.md#android-模拟器播放) |
| Android 调试 APK | `./gradlew :androidApp:assembleDebug` |
| Desktop 打包镜像 | `./gradlew :desktopApp:createDistributable` |
| Desktop 启动 | `./gradlew :desktopApp:run` |
| JVM 上验证导航序列化、Koin 装配、Room 迁移与持久化 | `./gradlew :core:database:jvmTest :shared:jvmTest` |
| Windows 上用真实新闻帖验证 MediaMP（联网） | `./gradlew :shared:jvmTest -PverifyPlayback --tests "*LivePlaybackTest*"` |
| iOS | 在 macOS 上用 Xcode 打开 `iosApp/iosApp.xcodeproj` 并运行，Xcode 会调用 `:shared:embedAndSignAppleFrameworkForXcode`。 |
