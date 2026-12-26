# Mrds

Mrds 是一款面向 Android 和桌面的图文视频阅读器，使用 Kotlin Multiplatform 和 Compose Multiplatform 开发。你可以从频道里挑选文章，按原文顺序阅读图文、播放视频，也可以把整篇内容存到本地，离线接着看。

[界面预览](#界面预览) · [功能](#功能) · [构建与运行](#构建与运行) · [测试与截图](#测试与截图) · [工程结构](#工程结构) · [文档导航](docs/README.md)

## 界面预览

**宽屏分栏阅读**　左侧保留浏览位置，右侧打开正文。窗口变窄时，左侧网格先收为单列，再切换为整页阅读。

![宽屏分栏阅读，左侧双列信息流与右侧图文正文并排显示](docs/screenshots/wide-split-read.png)

**手机端**　首页可切换网格和列表。进入详情后，图片和视频穿插在正文中，下载的内容可以在下载中心集中管理。

| 首页网格 | 图文与视频 | 下载中心 |
| :---: | :---: | :---: |
| ![手机首页的首篇大图和双列网格](docs/screenshots/phone-feed-grid.png) | ![手机详情页中的正文、配图和内联视频](docs/screenshots/phone-read.png) | ![手机端按整帖、视频和图片筛选本地下载](docs/screenshots/phone-download.png) |

<details>
<summary>查看更多手机界面 · 图片浏览、我的、设置</summary>

| 图片浏览 | 我的 | 设置 |
| :---: | :---: | :---: |
| ![深色图片浏览器与底部缩略图](docs/screenshots/phone-gallery.png) | ![本地收藏、稍后看与继续阅读](docs/screenshots/phone-profile.png) | ![手机端设置分组](docs/screenshots/phone-settings.png) |

</details>

<details>
<summary>查看更多宽屏界面 · 评论、离线内容、外观设置</summary>

**评论**　展开评论时收起左侧文章列表，给正文和讨论留出空间。

![宽屏正文与评论侧栏](docs/screenshots/wide-split-comments.png)

**下载中心**　左侧筛选本地内容，右侧查看所选文章、图片和视频。

![宽屏下载列表与离线文章详情](docs/screenshots/wide-download.png)

**外观设置**　并排查看设置目录和选项，预览浅色、深色与主题色。

![宽屏外观设置与三种主题色](docs/screenshots/wide-settings.png)

</details>

以上截图由桌面 JVM 上的 Compose 组件离屏渲染，使用混合真实长度分布的合成数据与程序生成的多层风景封面（不含外部摄影素材或水印），手机布局为 400 × 872，宽屏布局为 1360 × 888。点击截图可查看原图。

## 功能

| 场景 | 可用功能 |
| --- | --- |
| 浏览与发现 | 切换频道、搜索文章、进入话题页。选择大图网格或紧凑列表，窄屏和大字号下自动调整列数。 |
| 阅读与评论 | 调整正文字号和宽屏行宽，恢复阅读位置，切换专注阅读。评论支持查看和逐级展开回复，暂不支持发布。 |
| 图片与视频 | 缩放长图、通过缩略图切换图片。视频在正文原位点按播放，可全屏观看、拖动进度和续播。 |
| 下载与离线 | 下载整帖、单张图片或视频，暂停、继续、重试或取消任务。已下载内容支持本地搜索、筛选、排序和完整性校验。 |
| 我的 | 在本机管理收藏、稍后看和浏览历史，从最近读过的文章继续阅读。 |
| 外观 | 采用 Material 3 Expressive 和 Material Symbols Rounded。提供 6 种归一化主题色（松绿、海蓝、陶土、茜粉、琥珀、藤紫，HCT 统一色度/明度种子）× 5 种调色板（柔彩 Tonal Spot、鲜明 Vibrant、净白 Rainbow、雾彩 Neutral、撞色 Expressive，标准对比度 0.0），画布为同板 Natural 天然柔白，采用 Material 3 Expressive 组件与弹簧动效，支持深色、纯黑背景、封面取色和 Android 12 及以上的系统动态配色。 |

首次加载文章和媒体需要连接内容源。离线阅读前，请在下载中心确认所需内容已下载完成。收藏、历史和进度保存在当前设备上。

## 构建与运行

当前主要在 Windows 桌面端和 Android 上开发，也包含 iOS 工程。截至 2026-12-24，Android（API 36）模拟器与 iPhone 17（iOS 26.5）模拟器已完成安装启动及受控源「在线双视频 → 暂停下载 → 杀进程续传/修复 → 断网冷启动离线播放」主链路验证；公网线路直连回归与 Android/iPhone 物理真机验证仍未完成。详见 [核心验证记录](docs/CORE_VALIDATION.md)。

### 准备环境

1. 安装 Git 和 JDK 21，设置 `JAVA_HOME`。仓库已包含 Gradle Wrapper，无需单独安装 Gradle。[Gradle 守护进程配置](gradle/gradle-daemon-jvm.properties)使用 Azul Zulu 21，首次构建可能需要联网下载工具链和依赖。
2. 克隆仓库，在项目根目录执行命令。下文使用 Windows PowerShell，macOS 和 Linux 请将 `.\gradlew.bat` 换成 `./gradlew`。

```powershell
git clone https://github.com/Yuki-alice/mrds.git
Set-Location mrds
.\gradlew.bat --version
```

### Windows 桌面端

```powershell
# 启动开发版
.\gradlew.bat :desktopApp:run

# 生成带运行时的应用目录
.\gradlew.bat :desktopApp:createDistributable
```

打包完成后，运行 `desktopApp/build/compose/binaries/main/app/com.app.mrds/com.app.mrds.exe`。分发时请保留整个 `com.app.mrds` 目录。需要 MSI 安装包时，可在 Windows 上执行 `.\gradlew.bat :desktopApp:packageMsi`。

### Android

使用 Android Studio 的 SDK Manager 安装 **Android SDK Platform 37.1**。最低运行版本为 Android 7.0（API 24）。通过 `ANDROID_HOME` 指向 SDK，或在仓库根目录新建 `local.properties`，按本机路径填写，例如 `sdk.dir=D:/Android/Sdk`。

```powershell
.\gradlew.bat :androidApp:assembleDebug
```

调试包输出到 `androidApp/build/outputs/apk/debug/androidApp-debug.apk`。如已安装 Platform Tools 并连接设备，可执行以下命令安装。

```powershell
adb install -r .\androidApp\build\outputs\apk\debug\androidApp-debug.apk
```

### iOS

在 macOS 上用 Xcode 打开 [iosApp.xcodeproj](iosApp/iosApp.xcodeproj/)，选择目标设备或 Apple Silicon 模拟器后运行。工程的构建脚本会调用 `:shared:embedAndSignAppleFrameworkForXcode` 生成并嵌入共享框架。

## 测试与截图

```powershell
# 共享代码、内容解析和数据库测试
.\gradlew.bat :shared:jvmTest :core:parser:jvmTest :core:database:jvmTest

# Android 宿主机测试，无需连接设备
.\gradlew.bat :shared:testAndroidHostTest

# 只运行界面截图与连续宽度布局测试
.\gradlew.bat :shared:jvmTest --tests "com.app.mrds.design.*" --rerun
```

[DesignShotsTest](shared/src/jvmTest/kotlin/com/app/mrds/design/DesignShotsTest.kt) 将截图写入 `shared/build/design-shots/`。默认使用程序生成的多层风景画封面。想使用自己的照片，可在运行前将 10 张 JPEG 文件以 `0.jpg` 至 `9.jpg` 命名，放进该目录下的 `input/`。README 使用的[截图](docs/screenshots/)独立存放，运行测试不会覆盖它们。

## 工程结构

| 路径 | 职责 |
| --- | --- |
| [androidApp](androidApp/) · [desktopApp](desktopApp/) · [iosApp](iosApp/) | 平台入口、窗口和打包配置 |
| [shared](shared/src/commonMain/kotlin/com/app/mrds/) | 共享界面、Navigation 3 导航、Koin 依赖装配、数据访问与媒体逻辑 |
| [feature](shared/src/commonMain/kotlin/com/app/mrds/feature/) | 首页、搜索、详情、下载、我的和设置 |
| [core/parser](core/parser/) | 网页解析、内容过滤和媒体提取 |
| [core/database](core/database/) | Room、SQLite、数据库迁移和结构快照 |

[架构设计](docs/ARCHITECTURE.md) · [界面设计规范](docs/DESIGN_SPEC.md) · [核心验证记录](docs/CORE_VALIDATION.md) · [依赖版本](gradle/libs.versions.toml) · [图标字体许可](shared/src/commonMain/composeResources/files/material_symbols_LICENSE.txt)
