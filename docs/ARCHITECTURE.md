# `mrds.com` 第三方客户端架构设计文档（v1.6）

2026-12-13 · Android、iOS、Desktop（JVM）· 首版设计基线（2026-12-21 校对）

## 1. 首版目标

用 Kotlin Multiplatform（KMP）共享内容、进度与下载逻辑，用 Compose Multiplatform（CMP）实现 **Material 3 Expressive（MD3 Expressive）信息流、自适应阅读器和离线下载**。客户端面向源站公开的免费内容。首次获取内容及更新资源地址需要源站可用，完整归档后的阅读、播放、搜索和进度恢复均在本机完成。付费业务及绕过访问验证沿用既有的范围约束。

**首个里程碑**：在三端以游客身份打开含长图和两段视频的帖子，阅读时切换宽窄布局并继续播放，保存整帖，断网后重启应用，从「下载 → 已下载」打开该帖，回到原阅读位置和第二段视频的上次进度。三端均须能独立完成这条路径。

| 首版能力 | 用户可观察到的行为 |
| --- | --- |
| 浏览与阅读 | 浏览信息流、搜索、按标签筛选，按原顺序阅读图文、打开长图和播放视频。返回列表保留筛选、选中项与滚动位置。 |
| 本地收藏与稍后看 | 游客可收藏、加入稍后看和查看历史。分别显示收藏状态和下载状态，一篇帖子可以同时为「稍后看」和「已可离线」。 |
| 独立离线下载 | 用户可保存单项媒体、批量选择或保存整帖。客户端排队、暂停、校验、恢复和归档，整个过程无需官方 App 或官方下载服务。 |
| 跨端交互 | 手机单栏、宽窗列表与详情并排，随当前窗口改变布局。触屏、平台返回、桌面鼠标与键盘均能完成阅读和保存。 |

本地收藏、阅读进度和离线文件归当前本地资料库管理。后续可在确认远端接口后增加账号同步。Miuix 列为后续外观选项。

### 1.1 一级导航与页面归属

首版固定为 **首页、下载、我的**，默认进入「首页」。手机底部导航和宽窗侧边导航使用相同的入口顺序。以下为设计基线；界面已按[设计规格](DESIGN_SPEC.md)实现（2026-12-21），实施顺序见[项目计划](ROADMAP.md)。

| 一级入口 | 默认内容 | 页面内操作 |
| --- | --- | --- |
| 首页 | 「全部」按源站顺序展示帖子，顶部横向切换分类，可展开完整分类面板 | 点击顶部搜索框进入「搜索与筛选」，切换分类、进入详情。分类使用源站返回的名称和 slug，HOT 只作卡片角标 |
| 下载 | 默认显示「已下载」，支持本地搜索，按全部、整帖、视频、图片筛选，断网可直接打开 | 「下载中」管理队列、暂停、继续、失败重试和缺项修复。存储管理从此处进入 |
| 我的 | 游客直接查看收藏、浏览历史、稍后看和设置 | 从历史恢复阅读，管理本地标记与应用偏好。账号功能后续接入，首版无需登录 |

首页可提供下载快捷操作，直接切换到已有的「下载」入口。详情、图片查看器、播放器与设置均为下级页面。

切换一级入口时，分别保留首页分类和列表位置、下载页签和筛选条件、我的页面位置。详情返回到打开它的列表。切换窗口宽度只改变布局。收藏、稍后看和文件保存状态独立，取消收藏不删除下载文件，删除下载不清除收藏或历史。

### 1.2 搜索与筛选

**首页顶部搜索框 → 搜索与筛选 → 帖子详情**。首页保留分类快捷切换。搜索框整区域可点击，也可用键盘激活。打开独立二级页后才聚焦输入框，首页保持原列表。

- **站内搜索**　首页的「搜索与筛选」二级页只查源站内容。顶部提供返回和关键词输入，下方显示可用的筛选条件和结果。可直接按标签浏览。重置筛选保留关键词，退出后恢复首页原分类与滚动位置。
- **本地搜索**　在「下载 → 已下载」顶部提供「搜索已下载内容」输入框，直接在当前列表显示匹配结果。支持叠加全部、整帖、视频、图片类型筛选。仅查询本机已下载内容的索引，断网可用，无匹配时不请求源站。清空关键词后保留当前类型。
- **状态恢复**　两个入口独立保存关键词、筛选条件和列表位置，不提供在线与本地范围切换。从详情返回时恢复各自的结果列表。

### 1.3 日期筛选（首版后）

源站「往期归档」提供按月组织的帖子索引，后续从 **首页搜索框 → 搜索与筛选 → 发布日期** 使用，不设独立页面或一级入口。用户的浏览历史按访问时间记录，本地离线归档按下载清单管理，三者分别维护。

旧解析器能从 `/archives.html` 及后续分页提取月份、日期、标题、帖子 ID 和链接。按月建立本地索引，通过帖子 ID 补充已有封面和已读状态。缺少封面时展示日期和标题，不为补图逐条请求详情。源站直达任意日期、分类与日期联合查询的能力尚未验证。索引不完整时显示已覆盖范围和继续加载操作，避免把未加载的日期显示为无内容。

## 2. 工具链与技术选型

**优先复用成熟库。** 从 [terrakok/kmp-awesome](https://github.com/terrakok/kmp-awesome) 筛选跨端库，再核对上游文档、[Klibs](https://klibs.io/) 和发布产物。项目保留站点规则、资源身份、进度与整帖归档等业务逻辑。通用缓存、缩放、播放和传输优先交给库或系统组件。

### 2.1 已接入

实际依赖见[版本目录](../gradle/libs.versions.toml)、[共享模块](../shared/build.gradle.kts)、[解析模块](../core/parser/build.gradle.kts)和[数据库模块](../core/database/build.gradle.kts)。各平台实测范围见[核心验证记录](CORE_VALIDATION.md)。

| 领域 | 现有实现 |
| --- | --- |
| 构建 | Kotlin 与 Compose Compiler 插件 `2.5.0`、CMP `1.13.0`、KSP2 `2.3.15`。Android 使用 `compileSdk 37.1+`、`minSdk 24`，采用 AGP 9.3.1、Gradle Wrapper 9.9.3 和 JDK 21。 |
| UI 与装配 | CMP Material 3、Navigation 3、Koin `4.2.2`。Koin 使用 DSL，在 `:shared` 装配，JVM 测试用 `verify()` 检查依赖图。页面采用 MVI 与 `StateFlow`（`BaseViewModel`）。 |
| 网络与解析 | Ktor Client `3.6.2`（Android OkHttp、iOS Darwin、Desktop CIO、测试 MockEngine）已统一用于图片请求与 `commonMain` 的站点发现（`SiteDirectory`）、公开页面请求（`PublicPages`）；接入 [Connectivity 2.5.4](https://klibs.io/package/dev.jordond.connectivity/connectivity-core) 监控移动端网络，桌面端读取系统网络接口变化。保留 [Fleeksoft Ksoup](https://github.com/fleeksoft/ksoup) 和 kotlinx.serialization，项目编写网页选择器、去广告及业务映射。 |
| 图片 | [Coil 3.7.0](https://klibs.io/package/io.coil-kt.coil3/coil-compose-core) 和 [Ktor 3 适配](https://klibs.io/package/io.coil-kt.coil3/coil-network-ktor3) 负责下载、去重和缓存，cryptography-kotlin `0.6.0` 还原图床响应。[ZoomImage 1.7.0](https://klibs.io/package/io.github.panpf.zoomimage/zoomimage-compose-coil3-core) 负责缩放、平移和[区域采样](https://github.com/panpf/zoomimage/blob/1.7.0/docs/subsampling.md)。 |
| 视频与归档 | [MediaMP 0.6.0](https://github.com/open-ani/mediamp/blob/v0.6.0/README.md) 提供共享播放接口，Android 使用 ExoPlayer，iOS 使用 AVKit，Desktop 使用 MPV。Android 已接入 Media3 `1.9.0`（`media3-exoplayer-hls`、`media3-datasource-okhttp`、`DownloadService`、`SimpleCache`、`OkHttpDataSource`）用于原生 HLS/MP4 下载、断点续传、过期刷新、空间守卫、后台 `dataSync` 前台服务及版本化归档导出/校验（`VideoArchiveManifest` / `ArticleArchiveVerifier`），保持 `minSdk 24`。Desktop 使用 `MediaStore.downloadResumable` 支持 HLS 分片级续传、MP4 `Range`/`If-Range` 续传、过期刷新与同格式 `manifest.json` 导出，FFmpeg/FFplay 用作独立对照。跨端文件导出与核验接入 [FileKit 0.17.1](https://klibs.io/package/io.github.vinceglb/filekit-core)（`ArchiveExporter`）。 |
| 数据 | Room 3 `3.0.3`、`sqlite-bundled 2.7.1`、`BundledSQLiteDriver` 已升级至 schema v4（`1 → 2 → 3 → 4` 自动迁移，含 `app_settings` 与 `offline_archive.isFullPost`），覆盖帖子索引（`post_index`）、播放进度（`playback_progress`）、本地资料库（`library_post`）、阅读锚点（`reading_anchor`）、下载任务队列（`download_task`）、离线归档（`offline_archive`）、应用设置（`app_settings`）与 SQLite FTS4 全文检索（`offline_archive_fts`）。 |

### 2.2 从 kmp-awesome 选定的库

上述表格中的图片、长图、播放器、`Connectivity 2.5.4` 与 `FileKit 0.17.1` 均已接入（均保持 Android `minSdk 24`）。各库承担边界与实测结论详见[核心验证记录](CORE_VALIDATION.md)。

| 顺序 | 库与版本 | 状态 | 交给库的工作 | 项目保留的逻辑与验收 |
| --- | --- | --- | --- | --- |
| 4 · 网络 | [Connectivity 2.5.4](https://klibs.io/package/dev.jordond.connectivity/connectivity-core) | 已接入 | [移动端网络事件](https://github.com/jordond/connectivity) | 网络恢复触发复测。保留发布页解析、候选域名校验、健康度和切换阈值。网络连通不代表旧域名仍有效 |
| 5 · 文件 | [FileKit 0.17.1](https://klibs.io/package/io.github.vinceglb/filekit-core) | 已接入 | [文件选择、保存对话框及文件操作](https://github.com/vinceglb/FileKit) | 管理归档清单、校验、缺项修复与持久授权。已验证导出后 SHA-256 可读一致、失败导出不损伤原归档 |

**图片兼容性。** ZoomImage 1.7.0 的 `zoomimage-compose-coil3-core` 依赖 Coil Compose Core 3.6.0，项目解析为 3.7.0。ZoomImage 传递的旧版 Skiko 由 CMP 1.13.0 自带的运行库统一提供。这个组合已通过 JVM 实际组件离屏渲染，移动端仍需实机验证。

**视频兼容性。** [MediaMP 发布说明](https://github.com/open-ani/mediamp/blob/v0.6.0/README.md)列出了各端后端和原生运行库。桌面端的 `mediamp-all` 只约束原生库版本，`shared/jvmMain` 额外引入当前系统的 `mediamp-mpv-runtime-<os>-<arch>`。桌面包还包含站点发现和离线下载需要的 `java.net.http`。分发前应分别核对各平台原生运行库的许可证。

### 2.3 下载选型与限制

**保留 Android API 24。** [Ketch 0.10.5](https://klibs.io/package/com.linroid.ketch/hls) 先在 Desktop 验证直链任务。实查 Maven Central 的 `core-android`、`ktor-android`、`hls-android` 三个 AAR，清单均要求 API 26，与[上游配置](https://github.com/linroid/Ketch/blob/v0.10.5/gradle/libs.versions.toml)一致。该版本不加入 `commonMain`，也不提高项目最低版本。

[Ketch HLS 模块](https://github.com/linroid/Ketch/blob/v0.10.5/docs/media.md)支持 AES-128 点播，合并输出单个媒体文件。暂停或失败后会从头下载，且不支持 HLS 不连续标记，尚不能满足分片级恢复和本地播放列表归档。当前 Desktop 已通过增强版 [MediaStore](../shared/src/jvmMain/kotlin/com/app/mrds/core/media/MediaStore.kt)（`downloadResumable`）实现 HLS 分片级断点续传、MP4 `Range`/`If-Range` 断点续传、过期签名刷新及与 Android 一致的 `manifest.json` 归档，不再计划把 Ketch 接入 `commonMain`。

### 2.4 按需求启用

偏好设置优先 [Multiplatform Settings](https://github.com/russhwolf/multiplatform-settings)，移动端凭证评估 KVault，桌面策略见第 5 节。跨端诊断使用 [Kermit](https://github.com/touchlab/Kermit) 时只记录脱敏字段。ZIP 交换明确后评估 [Kompress](https://github.com/karmakrafts/Kompress)。Adaptive、Haze、不可变集合、Power-Assert 与 compose-stability-analyzer 按界面和性能验证需求引入。

参考资料包括 [CMP Expressive 主题](https://kotlinlang.org/api/compose-multiplatform/material3/androidx.compose.material3/-material-expressive-theme.html) 和 [Koin JVM 验证](https://lts.insert-koin.io/docs/reference/koin-test/verify/)。

## 3. 模块与包的职责

### 3.1 当前工程

[settings.gradle.kts](../settings.gradle.kts) 注册五个具有构建脚本的模块。`:core` 是 Gradle 自动创建的父项目。iOS 入口由 Xcode 管理。

| 工程 | 直接工程依赖 | 职责 |
| --- | --- | --- |
| `:androidApp` | `:shared` | Activity 和 Android 打包 |
| `:desktopApp` | `:shared` | 桌面窗口和 JVM 打包 |
| `iosApp` | `Shared.framework` | Swift 入口，Xcode 调用 `:shared:embedAndSignAppleFrameworkForXcode` |
| `:shared` | `:core:database`、`:core:parser` | 共享应用、平台适配和 iOS 静态框架 |
| `:core:database` | 无 | Room 数据库、DAO、实体和 schema 导出，单独使用 KSP |
| `:core:parser` | 无 | 独立 Ksoup 解析库，提取列表、有序正文、地址候选、评论和归档索引 |

两个独立库都不能依赖 `:shared`。解析器按输入返回解析结果，数据库负责持久化。共享应用在数据层把解析结果和数据库实体转换成业务模型。根目录的 `core/media/` 和 `core/download/` 预留给未来需要独立编译和平台依赖的能力，当前未注册 Gradle 项目。

### 3.2 共享应用

三端共用 [App.kt](../shared/src/commonMain/kotlin/com/app/mrds/App.kt)。各平台在 `androidMain`、`iosMain`、`jvmMain` 中提供数据库构造器。共享图片与字符串资源放入 `shared/src/commonMain/composeResources/`。

下表路径相对于 [shared/src/commonMain/kotlin/com/app/mrds](../shared/src/commonMain/kotlin/com/app/mrds/)。阶段 B–C 与 2026-12-19/21 的界面重构已完成：`core/model/`、`core/domain/`、`data/content/`、`data/library/`、`data/download/` 及平台适配与 Koin DI 已接入，`feature/feed`、`feature/search`、`feature/detail`、`feature/download`、`feature/profile`、`feature/settings` 与 `navigation/`、共享主题/组件均已落地。

| 包路径 | 职责 |
| --- | --- |
| `di/` | Koin DSL 装配数据库、DAO、跨平台端口与业务仓库（`appModule` + `androidPlatformModule` / `jvmPlatformModule` / `iosPlatformModule`） |
| `navigation/` | 管理 Navigation 3 返回栈、路由序列化和页面注册 |
| `core/model/`、`core/domain/` | 零序列化纯 Kotlin 领域值类型（统一使用 `kotlin.time.Instant`）、`ContentRepository` / `LibraryRepository` / `DownloadRepository`（`Flow` 接口统一以 `*Stream` 结尾）及 `ArchiveFileSystem` / `MediaDownloadEngine` 平台端口 |
| `core/network/`、`core/datastore/` | Ktor 网络客户端、线路策略（`SiteDirectory` / `PublicPages`）、网络监控与平台存储适配 |
| `core/ui/theme/`、`core/ui/component/`、`core/ui/adaptive/` | Material 3 Expressive 主题、通用组件与自适应布局 |
| `data/content/` | `DefaultContentRepository` 与解析/索引边界映射（按帖子 ID 拉取详情并索引至 `post_index`，不吞掉传输异常） |
| `data/library/` | `DefaultLibraryRepository` 与资料库/锚点/播放进度映射（与下载删除完全解耦） |
| `data/download/` | `DownloadCoordinator`（单项/整帖编排、去重、进度聚合、版本化 `post.json` 原子提交、启动对账、单项修复、CJK+ASCII FTS4 本地检索）及 `DefaultDownloadRepository` |
| `feature/feed/` | 首页信息流、分类切换和搜索框入口 |
| `feature/search/` | 「搜索与筛选」二级页，管理站内关键词、筛选条件和结果列表 |
| `feature/detail/`、`feature/download/` | 阅读与播放界面、已下载内容的本地搜索和任务队列 |
| `feature/profile/` | 「我的」入口，汇集最近看过、收藏、历史、稍后看与设置入口（含 `Favorites` / `WatchLater` / `History` 二级页） |
| `feature/settings/` | 7 分组应用设置（外观与交互、阅读、播放、网络、下载、数据与存储、关于），宽屏采用 List-Detail 双栏布局 |
| `feature/account/` | 预留账号同步与远端收藏适配 |

**新增功能**时，在 `feature/<功能名>/` 下按需创建 `presentation/`、`navigation/` 等包，并在应用的 `navigation/` 注册目的地。功能之间通过回调与导航协作。页面通过领域接口访问数据，避免直接引用其他功能的 ViewModel、DAO 或网络客户端。同一 Gradle 模块内的包共享 `internal` 可见性，代码评审时需检查这些依赖方向。

**测试**按运行环境组织。跨平台导航序列化测试放在 `shared/src/commonTest/`。Koin 依赖图与 Room 跨会话持久化测试使用 JVM 文件系统，放在 `shared/src/jvmTest/`。运行 `./gradlew :shared:jvmTest` 可覆盖两者。项目根目录的 `.composekit.conf` 指定实际包路径，使用 Bash 执行 `bash .agent/skills/compose-architecture/scripts/run-checks.sh .` 可检查包结构和导航约定。

## 4. 核心子系统

以下描述当前架构与约束。平台完成度与验证证据见[核心验证记录](CORE_VALIDATION.md)。

### 4.1 MD3 Expressive 与自适应阅读

`core/ui/` 统一颜色角色、字阶、形状、动效和间距。信息流突出标题、作者与已读状态。阅读器允许调整字号，限制正文最大行宽，按图片尺寸预留空间。下载面板用文字、图标和进度共同表达「排队中」「已暂停」「缺少资源」「已可离线」。对大字号、屏幕阅读器、减少动效和键盘焦点提供等效操作。

布局读取**当前窗口可用空间**。依据窗口尺寸类别、字体大小和正文所需宽度决定分栏。Navigation 3 保留同一份目的地栈和选中帖子，列表和详情只是这份状态在不同宽度下的呈现。[CMP 自适应布局](https://kotlinlang.org/docs/multiplatform/compose-adaptive-layouts.html) · [CMP Navigation 3](https://kotlinlang.org/docs/multiplatform/compose-navigation-3.html)

[AppNavigation](../shared/src/commonMain/kotlin/com/app/mrds/navigation/AppNavigation.kt) 在响应式外壳之上为三个栈分别调用 `rememberDecoratedNavEntries`。每个栈独立持有 SaveableStateHolder 和 ViewModelStore，条目身份包含所属 Tab、栈深和路由标识。单双栏切换由 SceneStrategy 处理，双栏直接展示同一组装饰过的首页和详情条目。页面离开组合时只保留必要状态，实际出栈才清除对应 ViewModel。首页统一用 LazyVerticalGrid，每个分类独立保存位置，滚动中接近底部才自动翻页。话题列表由条目级 ViewModel 管理。进程重启后只恢复可保存的状态，内容缓存需要重新填充。

| 场景 | 导航与阅读行为 |
| --- | --- |
| 窄窗 | 底部导航，列表推进到详情。系统返回或 iOS 返回手势回到原列表位置和筛选条件。 |
| 中等宽度 | 侧边导航栏。根据剩余宽度保留可读的正文，必要时显示单栏。 |
| 宽窗 | 列表与详情并排，正文居于受限宽度内。键盘上下选择帖子、Enter 打开、Esc 逐层退出全屏或详情。 |

筛选条件、列表锚点、所选帖子和阅读锚点由页面状态持有。播放器会话跟随选中媒体，由详情层管理，切换单栏、双栏或全屏时复用同一会话。离开帖子或应用进入后台前保存进度，播放中定期写入检查点。业务向界面提供语义状态与动作，日后可用同一个下载面板验证 Miuix 外观。

### 4.2 解析、阅读锚点与资源身份

从原始正文按文档顺序生成 `List<ContentBlock>`，保留段落、标题、引用、链接、图片、视频、FAQ 和关联卡片的位置。遇到媒体节点先生成对应块，再清理广告与装饰元素。图片沿用现有样本验证的随机 `data-*` 属性识别规则。视频读取播放器节点中的配置并保留视频 ID 和各编码版本。单个媒体解析失败时保留其位置和可读提示。合成用例在 `core/parser/src/commonTest/`，旧版多视频快照回放在 `jvmTest/`。

- **阅读锚点**使用 `postId + blockId`，文本保存块内字符位置，长图保存图内相对位置。优先采用源数据稳定 ID，段落可用规范化文本指纹，同内容重复时用相邻块消歧。正文修订导致锚点消失时，回到最近可识别的前序块。
- **播放进度**由 [ArticlePlayback](../shared/src/commonMain/kotlin/com/app/mrds/core/media/ArticlePlayback.kt) 管理。每次打开视频都新建播放器，按 `postId + mediaId` 读取 [Room 记录](../core/database/src/commonMain/kotlin/com/app/mrds/core/database/PlaybackDao.kt)，在打开资源时传入位置和播放意图。首次打开默认暂停。播放时每跨过 5 秒区间、暂停、暂停时拖动和会话退出时保存，播完清除该条记录。缺少稳定视频 ID 时只播放，不持久化。后续阅读历史还需记录每帖最后一次观看的是哪段视频。
- **资源身份**使用帖子、媒体 ID 与所选版本，临时签名 URL 只表示本次访问位置。刷新链接、检查缓存命中和续传都要确认内容版本。缺少可靠身份时重新获取受影响项。

[Android 验证页](../shared/src/androidPlaybackCheck/kotlin/com/app/mrds/PlaybackCheckActivity.kt) 使用 `repeatOnLifecycle(STARTED)` 管理会话。当 Activity 停止时释放播放器并保留用户原先的播放意图。返回前台时重新读取 Room，用户主动暂停的视频保持暂停。共享播放会话允许在加载媒体前挂起等待平台准备完成。Android 先挂载播放表面，收到有效尺寸后再打开媒体，避免暂停续播时丢失首帧。该页仅用于模拟器验证，待正式详情页接入时沿用这一策略。

#### 正文图片加载

[ArticleImageLoader](../shared/src/commonMain/kotlin/com/app/mrds/core/media/ArticleImageLoader.kt) 由 Koin 单例管理。详情解析器从动态 `data-*` 和 `src` 中选择实际资源，排除占位图。每张图片用包含查询参数的完整地址摘要标识。缺少可信版本号时，签名改变会重新请求图片，缓存键和模型日志不包含明文地址。

1. 自定义 [Fetcher 和 Keyer](https://coil-kt.github.io/coil/image_pipeline/) 校验请求来源，复用 Coil NetworkFetcher 的磁盘缓存与并发去重。生产默认允许公网 HTTPS（443 端口、非公网私有地址段、无用户信息/片段）的媒体源，以兼容图床域名轮换；测试与受控夹具显式传入 `origins` 时仍严格按白名单与回环地址校验。3xx 跳转最多跟随 3 跳，每一跳都重新校验目标来源；单次传输限制大小和时长。
2. 网络未命中缓存时，[格式适配](../shared/src/commonMain/kotlin/com/app/mrds/core/media/ArticleImageFormat.kt) 识别普通文件，或对站点二进制响应执行 AES-128-CBC 解密。校验格式与尺寸后，Coil 缓存还原的文件字节，并按预览尺寸解码。解码失败时移除错误条目。
3. [ArticleZoomImage](../shared/src/commonMain/kotlin/com/app/mrds/core/ui/component/ArticleZoomImage.kt) 使用同一个加载器的预览和原图来源，由 ZoomImage 根据视口调度图块。用户保存原图时单独复制文件字节，清理 Coil 缓存不会删除用户归档。

### 4.3 内容获取、账号与线路

公开内容按帖子 ID 和相对路径寻址。域名可能整批更换，持久化的文章与阅读进度都不依赖当前域名。评论等写入发生超时时保留草稿并提示核对结果。

[站点发现](../shared/src/commonMain/kotlin/com/app/mrds/core/network/SiteDirectory.kt) 和 [页面传输](../shared/src/commonMain/kotlin/com/app/mrds/core/network/PublicPages.kt) 处理匿名公开请求。Koin 的 PublicTransport 拥有 Ktor 引擎，图片客户端共享引擎并单独设置超时和响应处理。禁止自动跳转，移除认证、代理认证和 Cookie 头。

1. 冷启动优先验证最近一次成功的 HTTPS 根域名。命中时直接使用有效首页。超过 750 ms 时启动种子及目录发现。无历史时先试种子，150 ms 后启动目录发现。发布页须包含永久站，入口最多读取四跳，保留最多八条主备候选。首页探测分批竞速，最多四个并发槽位，首个满足分类和帖子约束的结果即可返回。单次自动选线预算 8 秒。手动刷新会等待整组测速。
2. 根地址拒绝非 HTTPS、用户信息、非标准端口、路径、查询、片段和 IP 字面量。三端均检查 DNS 返回的全部地址。桌面代理使用的合成地址仅在系统将其路由到对应的活动 /30 Tunnel、目标在隧道直连子网之外时识别。回环 HTTP 仅用于显式注入的测试节点。
3. 目录有效期 15 分钟，到期后由下一次读取发起后台更新。保留可读旧池，更新失败后一分钟再试。切网或健康度过期后重新探测。页面传输与解析不占用线路状态锁。首个页面请求限时 3.5 秒，失败最多换线一次，第二次限时 8 秒。4xx 不重放。只有有效内容才更新持久化的域名。
4. [内容缓存](../shared/src/commonMain/kotlin/com/app/mrds/data/content/ContentCache.kt) 按类型和规范化相对路径合并并发读取。仓库拥有加载任务，取消单个等待者不会取消其他读者。缓存只保存成功解析的对象。过期宽限期内先返回旧值，单次后台更新供后续读取。主动刷新跳过已完成的缓存，可合并进行中的请求。已有页面不会因切 Tab 自动刷新。首页另保留最多六个近期分类的分页快照，单份最多 200 项，有效期一分钟。
5. 设置中的请求计数覆盖目录、探测和页面 GET，含已发起后取消的竞速请求，不包含图片或视频。镜像延迟为平滑耗时，选线耗时和页面耗时分开计量。只记录计数、耗时、脱敏主机、错误类型与 HTTP 状态码。

[Windows 实网计时与导航回归记录](NETWORK_VALIDATION.md)给出了测量方法、冷启动和分类访问样本，以及仅保留域名文件时的重启表现。

| 缓存内容 | 最近使用条目上限 | 新鲜期 | 额外宽限期 |
| --- | ---: | ---: | ---: |
| 首页首屏与分类 | 1 | 60 秒 | 240 秒 |
| 分类、搜索、标签、作者和其他分页 | 24 | 90 秒 | 210 秒 |
| 归档索引 | 4 | 120 秒 | 180 秒 |
| 详情（含临时媒体地址） | 8 | 120 秒 | 0 |
| 评论 | 6 | 30 秒 | 60 秒 |

账号服务根据已验证的协议使用 token 或限定域的 Cookie，按可信主机和请求用途显式附加。切线与重定向时重新判定凭证范围，新增公开镜像默认匿名。现有调研记录了 token 登录，远端收藏同步仍需验证接口。本地收藏、历史和下载的读写独立于账号状态。

### 4.4 播放、下载与版本化归档

**传输与复用。** `commonMain` 通过 `ArchiveFileSystem` 与 `MediaDownloadEngine` 端口屏蔽平台差异：Android 适配层委托 `ArticleDownloadStore`（Media3 1.9.0 `DownloadService` + `SimpleCache`）、`ArticleArchiveVerifier` 与 `ArticleImageLoader`；Desktop/JVM 适配层委托 `MediaStore.downloadResumable` 与 `ArticleImageLoader`；iOS 适配层提供 `NSFileManager` 沙盒文件读写、原图下载与清单元整性核验，并显式保留视频下载端口给 macOS/Xcode `AVAssetDownloadURLSession` 阶段补齐。

**任务与断点。** [DownloadCoordinator](../shared/src/commonMain/kotlin/com/app/mrds/data/download/DownloadCoordinator.kt) 负责单项（`enqueueImage` / `enqueueVideo`）与整帖（`enqueueFullPost`）任务的去重入队、父子进度聚合、暂停/继续/重试/取消状态持久化。遇到部分媒体失败时仍保留已完成部分并将归档标为 `PARTIAL`，支持单独调用 `repairAsset` 只重下缺项而不影响已校验资源。

**文件与完成状态。** 所有包内相对路径均经 `ArchiveRelativePaths` 严格校界（拒绝绝对路径、`..` 遍历与盘符/协议头）。版本化归档清单 `post.json`（`schemaVersion = 1`）通过原子写入提交；启动对账 `reconcileArchives` 逐项复核 `post.json`、原图字节与 SHA-256、MP4 大小与 SHA-256，以及 HLS `manifest.json`（`index.m3u8` 与全部分片大小/SHA-256），自动区分 `COMPLETE`、`PARTIAL`、`NEEDS_REPAIR` 与 `MISSING`。`deleteArchive` 清理归档目录、`download_task` 与 `offline_archive`，从不触及收藏、历史、阅读锚点或播放进度。

**离线格式与本地检索。** `post.json` 保存 `schemaVersion`、帖子元信息、有序 `PostBlock` 及通过校验的 `ArchiveAsset` 清单（零网络可经 `loadOfflinePost` 重建完整离线帖子）。[ArchiveSearchTokenizer](../shared/src/commonMain/kotlin/com/app/mrds/data/download/ArchiveSearchTokenizer.kt) 在入库时提取小写 ASCII/数字词及中文单字/二元组索引词，使 `searchArchivesStream` 能在零外网前提下同时响应单字/多字中文查询、ID 检索与 `ArchiveTypeFilter`（全部 / 整帖 / 视频 / 图片）组合筛选。

### 4.5 Room 持久化与本地检索

| 数据 | 关键表及用途 |
| --- | --- |
| 帖子索引与资料库 | `post_index`（帖子轻量索引）；`library_post`（`postId`、`title`、独立维护的 `favoriteAtEpochMillis` / `watchLaterAtEpochMillis` / `lastOpenedAtEpochMillis` 时间戳索引，取消收藏/清历史互不误删，也不影响下载文件）。 |
| 阅读与播放进度 | `reading_anchor`（`postId + blockId + offsetFraction` 阅读锚点，夹紧至 `0..1`）；`playback_progress`（按 `postId + mediaId` 单独保存每段视频的断点与播放意图）。 |
| 归档与本地全文检索 | `offline_archive`（`postId`、`schemaVersion`、`manifestPath`、`integrityStatus`、占用大小、图/视频计数、标题/标签/正文提取与索引分词）+ `@Fts4` 内容同步虚拟表 `offline_archive_fts`（随增删改自动触发同步，断网可执行零外网局部搜索）。 |
| 下载任务队列 | `download_task`（`taskId`、`parentTaskId`、`postId`、`mediaId`、`kind`、`state`、已下载/总字节、`stopReason` 及失败原因）。 |
| 线路 | `OriginCache` 持久化最近可用域名，探测健康度与延迟保留在内存，移动端通过 Connectivity、桌面端通过地址集合变化识别切网。下次实网读取时复测。 |

## 5. 平台边界

| 能力 | Android | iOS | Desktop |
| --- | --- | --- | --- |
| 后台传输 | 用户启动的下载使用合适的系统任务或前台服务，通知栏显示进度。面向 API 35+ 时处理 `dataSync` 后台时限，到期保存断点并结束服务。 | 对适用的文件传输使用后台 `URLSession`，持久化系统任务与下载任务的映射。进程内校验、整理分片和封装记录检查点，下次获得执行时间后继续。 | 窗口关闭与退出进程区分处理。启用托盘时可继续传输，退出后从持久化断点恢复。 |
| 文件与封装 | 私有目录或经用户授权的目录，按需通过 Media3 / MediaMuxer 导出。 | Application Support 保存归档，使用系统分享和 AVFoundation 导出。 | 应用数据目录保存归档，平台适配器调用受支持的封装工具导出。 |
| 凭证与隐私 | 使用平台加密凭证存储。私有媒体可用 `.nomedia` 控制图库索引。 | 使用 Keychain 保存凭证，归档置于应用沙盒。 | 使用操作系统凭证库。适配尚未就绪的平台仅在内存中保持会话。 |
| 数据库与输入 | 提供数据库路径、系统返回和触控适配。 | 提供数据库路径、返回手势和系统生命周期适配。 | 提供数据库路径、窗口尺寸变化、键盘焦点和托盘适配。 |

跨端共同约定是任务中断后可恢复。下载与平台后台时限分别验收，系统暂停应用时允许在下一次启动继续。媒体私有目录与加密保险箱是两项能力，加密保险箱另行设计。[Apple 后台文件下载](https://developer.apple.com/documentation/foundation/downloading-files-in-the-background) · [Android 前台服务时限](https://developer.android.com/develop/background-work/services/fgs/timeout)

## 6. 开发顺序

| 阶段 | 交付顺序 | 退出条件 |
| --- | --- | --- |
| 第一阶段 · 三端首个里程碑 | 完成核心验证并复核各端证据 → 接入三个一级入口、首页分类与自适应阅读器 → 接入播放与进度 → 在「下载 → 已下载」离线打开整帖。 | 在三端完成第 1 节的整条路径。媒体使用可控测试源，切断源服务后重新启动应用验证归档。 |
| 第二阶段 · 首版功能补全 | 接入公开内容线路，完成「搜索与筛选」二级页、「我的」中的收藏、历史与稍后看、单项及批量下载、队列控制与本地全文索引。 | 游客从发现帖子到离线取回的流程可用，单项失败能够定位和修复。 |
| 第三阶段 · 首版发布验证 | 完善后台适配、重启对账、权限与磁盘异常处理。用真实窗口、移动设备和桌面打包产物回归布局、播放、性能与可访问性。 | 第 7 节每项均有三端结果或明确的平台专属结果，记录构建版本及测试样本。 |
| 后续迭代 | 用源站往期索引支持「搜索与筛选」页的发布日期筛选。按接口验证结果接入账号同步与评论写入。再评估 Miuix 外观、ZIP 交换、加密保险箱、Haze 与 Desktop AppCDS/AOT。 | 每项沿用首版的阅读状态和归档兼容测试。 |

## 7. 首版验收标准

以下为发布时应执行的场景。三端客户端的实现与实测由上述阶段交付。

| 验收项 | 操作与通过条件 |
| --- | --- |
| 构建与边界 | 在 Android、iOS 和桌面目标构建并启动。检查 KSP2 仅应用于 `:core:database`，按实际目标声明处理器并导出 Room schema。Koin 依赖验证与平台入口冒烟测试均通过。 |
| 一级导航 | 窄窗与宽窗均只有首页、下载、我的三个入口。首页切换分类并滚动，依次进入下载和我的再返回，分类与位置保持。断网冷启动可进入下载和我的。 |
| 搜索与筛选 | 激活首页搜索框后进入独立二级页。分别验证关键词查询、无关键词的标签浏览、重置筛选及详情返回。退出后首页分类与位置不变。 |
| 下载页本地搜索 | 断网后在「已下载」输入关键词并切换类型，确认只返回本机已下载的匹配项。清空关键词保留类型，无匹配时不联网，首页查询状态不变。 |
| 正文顺序 | 用脱敏的多视频样本断言两段视频 ID 及各自在相邻正文块之间的位置。补充一份包含长图和两段可播放测试媒体的固定夹具。在线和归档阅读器渲染相同的块序列。 |
| 自适应阅读 | 筛选列表、选中帖子、读到长图中段并播放第二段视频。宽窗缩至窄窗后再放宽，或在移动端改变可用窗口，选帖、阅读锚点和播放会话连续。返回后列表筛选与位置一致。 |
| Expressive 与输入 | 三个一级页面与阅读器使用同一主题。大字号下主要操作可达，读屏可辨收藏、暂停和下载失败。移动端使用返回操作，桌面仅用键盘也能选帖、打开、保存、返回。 |
| 「我的」与游客数据 | 离线添加或移除已知帖子的收藏和稍后看标记，重启后仍可查找。从「我的」查看历史，取消收藏后已下载文件与进度仍可读取。 |
| 整帖离线 | 保存样本帖，清空临时播放和图片缓存，关闭外网并重启。从「下载 → 已下载」搜索并打开该帖，正文、长图和两段视频均可读播，恢复第二段视频的上次位置。记录请求以确认归档阅读零外网请求。 |
| 下载恢复 | 分别验证单项、批量和整帖。在下载中暂停、重复入队、结束进程、模拟磁盘不足及链接过期。重启后只有一份有效任务与归档。版本一致时复用已校验文件，清单变化时重取受影响媒体。 |
| 归档修复 | 删除一个已存资源或改变其内容。对账后显示具体缺项或损坏项，已有内容仍可阅读。仅重试该项，校验完成后恢复「已可离线」。 |
| 平台后台行为 | Android 触发前台服务超时，iOS 分别验证系统后台传输和进程内处理暂停，桌面验证退出并重开。各端正确显示等待或暂停原因，重新获得执行条件后可继续。 |
| 凭证与回归 | 用受控测试主机验证公开镜像及跨域重定向均收不到账号凭证。日志和快照移除 Cookie、token 和签名 URL。对固定长图帖记录滚动帧耗时、点击至视频首帧、离线冷启动耗时，以及设备、窗口、构建类型和缓存条件，作为后续回归基线。 |
