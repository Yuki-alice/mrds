# 核心验证记录

2026-12-13 · Windows / JDK 21 · [开发顺序](ROADMAP.md) · [技术选型与兼容性](ARCHITECTURE.md#2-工具链与技术选型)

图片验证使用 Coil 3.7.0、ZoomImage 1.7.0 和 Ktor 3.6.2。视频播放接入 MediaMP 0.6.0，Android 下载接入 Media3 1.9.0，跨端网络发现与事件监听接入 Ktor 3.6.2 与 Connectivity 2.5.4，文件导出校验接入 FileKit 0.17.1；Ketch 尚未参与这些测试。替换验证实现时，沿用下方样本和判定标准，单独记录新库版本、平台及结果。

## 如何复现

在项目根目录运行。常规测试不访问网站。存在 `未命名文件夹/test/fixtures/` 时，解析器 JVM 测试额外回放旧 HTML 与 JSON。没有这些本地文件时，不能把普通单测通过记为快照回放通过。

```powershell
.\gradlew.bat :core:parser:jvmTest :core:parser:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest
.\gradlew.bat :shared:jvmTest -PverifyMedia --tests "*MediaPipelineTest*"
.\gradlew.bat :shared:jvmTest -PverifyWebsite --tests "*LiveWebsiteTest*"
.\gradlew.bat :shared:jvmTest -PverifyArticle --tests "*LiveArticleTest.renderNewsImages*" --tests "*LiveArticleTest.renderTallNewsTiles*"
.\gradlew.bat :shared:jvmTest -PverifyArticle --tests "*LiveArticleTest*"
.\gradlew.bat :shared:jvmTest -PverifyPlayback --tests "*LivePlaybackTest*"
.\gradlew.bat :core:database:jvmTest :shared:jvmTest
```

- `verifyMedia` 需 PATH 中的 FFmpeg 与 FFplay，使用本机回环服务、合成视频和长图。每次运行在 `shared/build/media-check/run-*/` 下生成 `rendered.png`、`mp4/video.mp4`、`hls/index.m3u8`、分片及解码帧哈希。可用 FFplay 直接打开本地视频或播放列表。测试使用无窗口输出，不验证音频、交互或实际显示效果。
- `verifyWebsite` 匿名读取[地址发布页](https://ajagnafdfbmwjpvabc.qqhixzqh.cc/ybml.html)、跳转入口、主备目录和候选站点。不执行网页脚本，不取媒体。测试输出含候选数量、选中域名及前一域名是否从目录消失。
- `verifyArticle` 从当前可用域名读取[火箭发射新闻帖](https://mrds.com/archives/8316/)和[通报文章](https://mrds.com/archives/46368/)。两项图片测试无需浏览器、Python 或 FFmpeg。运行全部真实媒体测试还需 PATH 中的 FFmpeg 和 FFplay，会重复访问视频流。网络、源站、媒体域名或文章内容变化都可能导致在线测试失败。
- [真实媒体测试](../shared/src/jvmTest/kotlin/com/app/mrds/core/LiveArticleTest.kt) 生成的图片、HLS 目录、`rocket.mp4` 与三份哈希位于 `shared/build/article-check/`。每次测试生成单独目录，清理构建产物会删除这些样本。可用本机播放器打开 MP4 或 `offline/index.m3u8`。
- [verifyPlayback](../shared/src/jvmTest/kotlin/com/app/mrds/core/LivePlaybackTest.kt) 在 Windows x64 上用 MediaMP 的 MPV 后端直连帖子 8316 的 H.264 HLS。运行时会访问网站和 CDN，再下载完整视频。每轮在 `shared/build/playback-check/video-*/` 生成独立测试数据库、`metrics.txt`、三个离屏 PNG 和 `offline/index.m3u8`。使用库自带的原生运行时，不调用系统 FFmpeg 或 FFplay。
- 测试报告在各模块的 `build/reports/tests/` 下。Gradle 的 Android 宿主机测试在开发机上运行。

## 实网结果

2026-12-12 至 13 日，在开发机当前网络上完成。没有切换 VPN、修改网络配置或使远端站点停服。

| 检查 | 结果 |
| --- | --- |
| 发现与换域 | 发布页的最新、备用入口分别经过加载页和 HTTP 跳转到线路目录。两次查询各返回 3 主 3 备，每轮 6 个候选都通过首页校验。一次实测从 `can.nrydmgeda.cc` 切到 `art.qqhixzqh.cc`，新目录不含前者，两次都取到帖子 8316 并更新本地缓存。这些域名仅是当时的观测值 |
| 触发条件 | 测试把目录有效期从 15 分钟设为零，使第二次请求立即重新发现。候选及响应均来自真实网络。旧域名退出目录不能证明它当时已经断网。若复测时目录未更换，需查看 `retired`、`switched` 输出，不能单凭测试成功判定发生了轮换 |
| 两张正文图 | [原生加载器](../shared/src/commonMain/kotlin/com/app/mrds/core/media/ArticleImageLoader.kt) 从图床取得 18,496 和 9,120 字节，得到 18,484 和 9,116 字节的 JPEG。两张 JPEG 的 SHA-256 与此前浏览器加载出的原图分别一致。两张 800×450 Compose 位图与此前 JPEG 的 JVM 解码结果逐像素相同，两张 400×225 缩略图与此前缩略图差异也均为 0。人工核对为发射台和升空画面 |
| 真实下载 | H.264 视频 852×480，AAC 音轨，约 53 秒。保存 11 个 TS 分片、共 12,114,156 字节。离线清单仅引用本地分片。无转码封装的 MP4 为 11,627,463 字节，视频 1,591 帧 |
| 真实播放与对照 | FFplay 在线和本地各无窗口播放到结束。自动测试用 FFmpeg 重新从 CDN 读取在线分片，对比在线、离线 HLS、MP4 的全片解码视频帧，再用 FFplay 播放本地 HLS。三份视频帧 SHA-256 均为 `27fcf6b348c9412ec98c2bfcbba225f31dad1f6317930337e8af1a1befe0f43f`。未试听音质，也未验证平台播放器界面 |

### Windows 上的 MediaMP 与播放进度

[共享播放会话](../shared/src/commonMain/kotlin/com/app/mrds/core/media/ArticlePlayback.kt) 负责播放器生命周期和进度。以下是 Windows x64 的一次独立测量。计时从创建播放会话开始，已完成文章解析和清单预检，包含等待播放时钟推进的时间。

| 验证 | 观测 |
| --- | --- |
| 在线 | MediaMP 0.6.0 的 MPV 后端直接打开当次解析到的 HLS 地址。3.086 秒时观察到播放时钟到达 300 毫秒，解码画面 852×480。此时尚未开始归档下载 |
| 定位与暂停 | 播放中定位到 30 秒，原生时钟到达 30.333 秒。暂停观察 1 秒，漂移 0 毫秒。恢复后到 31.366 秒。暂停中回拖到 15 秒并保持暂停。前后两个画面不同，MediaMP 时间与 MPV 的 `time-pos` 同时进入目标范围 |
| 进度与离线 | 先在播放会话内读取已写入的 15,000 毫秒记录，再关闭播放器和数据库。下载 11 段视频后，重新打开文件数据库并创建新播放器，用本地清单恢复到 15,000 毫秒，保持暂停。回到开头播放，在 5,000 毫秒时读到自动保存的新进度。进入 `Ended` 时为 53,033 毫秒，随后该条进度为空 |
| 数据库 | [迁移测试](../core/database/src/jvmTest/kotlin/com/app/mrds/core/database/PlaybackMigrationTest.kt) 用 v1 结构和已有帖子打开 v2 数据库，核对旧索引和新进度读写。[跨会话测试](../shared/src/jvmTest/kotlin/com/app/mrds/AppModuleTest.kt) 用合成记录验证同帖不同视频、不同帖子同名视频的更新和删除互不影响 |

本轮 Gradle 回归共 31 项通过，含解析器、数据库、共享 JVM 和 Android 宿主机测试。另通过共享元数据编译、Android Debug APK 和 Windows 桌面打包。APK 内含 ExoPlayer 工厂及 Media3 HLS，桌面镜像内含 Windows x64 MPV 0.6.0 和 `java.net.http`。独立 JVM 使用打包后的依赖和相同的 Java 模块清单，从本地 15 秒位置播放至 16 秒，解码尺寸 852×480。此项未启动正式界面。

离线阶段要求清单逐字匹配仅引用相对 TS 文件的本地版本，将 MPV 解封装器的协议限制为 `file`，并检查媒体来源。测试保留系统网络，未模拟整机断网或进程重启。定位由自动化调用 `seekTo`，画面通过离屏渲染取帧，播放器静音。Windows 的手势、音质与后台生命周期仍需实测。

### Android 模拟器播放

验证包使用独立应用 ID `com.app.mrds.playbackcheck`。仅在指定 Gradle 参数后才会编译[验证页](../shared/src/androidPlaybackCheck/kotlin/com/app/mrds/PlaybackCheckActivity.kt)。普通应用入口不变。运行需要 Python 3、ADB、可联网的专用模拟器和 Android SDK。以下命令假定模拟器序列号为 `emulator-5582`，可用 `adb devices` 确认。

```powershell
.\gradlew.bat -PverifyAndroidPlayback :shared:jvmTest --tests "*AndroidPlaybackFixtureTest*" :androidApp:assembleDebug
python tools/verify_android_playback.py emulator-5582
```

- [准备任务](../shared/src/jvmTest/kotlin/com/app/mrds/core/AndroidPlaybackFixtureTest.kt) 通过站点目录发现当前域名，使用现有 JVM 下载器保存 8316 的 H.264 视频。只将公开文章地址、稳定视频 ID 和不含远端引用的本地 HLS 复制到验证包，逐文件核对 SHA-256。
- 模拟器自己请求文章、解析视频并比对 ID，使用 MediaMP 的 Android 后端直连在线 HLS。验证页在前台持有播放器，离开前台进入 `STOPPED` 时通过共享会话保存位置及播放意图并释放播放器，重回前台按记录打开。此策略不提供后台音频播放。
- [ADB 验证脚本](../tools/verify_android_playback.py) 读取控件实际位置，注入触屏点击、滑动和系统 Home 事件，以 ExoPlayer 播放位置和 Room 记录核对结果。脚本会对指定模拟器开启飞行模式，禁用 Wi-Fi 和移动数据，确认没有默认网络后强制停止验证应用。新进程仅打开本地播放列表，检查首帧、暂停状态与续播位置，再拖回开头重播至结束。脚本在 `finally` 中恢复模拟器原网络设置。运行中请勿强行结束脚本。
- 冷启动时，ExoPlayer 的首帧回调曾在实际画面仍为黑色时触发。现在先挂载 MediaMP 播放表面，等待 ExoPlayer 报告有效的输出尺寸，再打开媒体。自动化同时检查首帧回调、原生播放状态及暂停画面中央区域的像素明暗差异，避免仅根据进度条验收。
- 本轮数据及截图保存在 `shared/build/android-playback/run-*/`，清理构建产物会移除测试文件。使用播放器静音测试，未评估音质。

**API 35 x86_64 模拟器实测** · 720×1600，Android 15，MediaMP 0.6.0 / ExoPlayer。以下数据来自同一轮，位置由 ExoPlayer 读取。

| 检查项 | 结果 |
| --- | --- |
| 在线与触控 | 通过 HTTPS 获取文章，视频 ID 匹配。解码 852×480，首次向前拖动产生 11 次值变化，目标 28,221 毫秒，继续播放后首次读到 28,316 毫秒。暂停时向后拖动产生 21 次变化，落在 16,791 毫秒 |
| 暂停与恢复 | 暂停在 28,709 毫秒，间隔至少 1.2 秒复测，漂移为 0。点击恢复后读到 29,878 毫秒 |
| Home 键返回 | 播放时退出保存 31,347 毫秒，返回后读到 31,350 毫秒并继续推进。暂停时退出保存 16,791 毫秒，返回后仍暂停在相同位置 |
| 断网冷启动 | 进程从 5481 变为 6259。系统默认网络为 `none`，应用报告无活动网络。Room 恢复 16,791 毫秒并保持暂停。另对比联网暂停与断网冷启动截图中的 642×361 视频区域，231,762 个像素差异为 0 |
| 重播 | 触控回拖至 0 毫秒，重播中读到 5,034 毫秒的自动保存记录。离线播放至 ExoPlayer 报告结束，末次读数为 53,082 毫秒，较清单时长多 49 毫秒，进度已清除。此时仍无默认网络，随后恢复网络。该测试覆盖应用进程冷启动，不涉及重启 Android 系统 |

### Android Media3 原生下载与离线归档

隔离验证包使用 `com.app.mrds.downloadcheck`，仅在指定 `-PverifyAndroidDownload` 时编译[下载验证页](../shared/src/androidDownloadCheck/kotlin/com/app/mrds/DownloadCheckActivity.kt)，普通应用入口保持 `com.app.mrds`（`minSdk 24`）。Android 端复用生产侧的[下载服务](../shared/src/androidMain/kotlin/com/app/mrds/core/media/ArticleDownloadService.kt)、[下载存储与导出](../shared/src/androidMain/kotlin/com/app/mrds/core/media/ArticleDownloadStore.kt)、[归档校验器](../shared/src/androidMain/kotlin/com/app/mrds/core/media/ArticleArchiveVerifier.kt)与[共享归档清单](../shared/src/commonMain/kotlin/com/app/mrds/core/media/VideoArchive.kt)。

```powershell
.\gradlew.bat -PverifyAndroidDownload :shared:jvmTest --tests "*AndroidDownloadFixtureTest*" :androidApp:assembleDebug
python tools/verify_android_download.py emulator-5582
```

- [参考清单准备](../shared/src/jvmTest/kotlin/com/app/mrds/core/AndroidDownloadFixtureTest.kt)不向模拟器推送任何视频文件，只生成用于逐文件比对的 JVM 独立 SHA-256 参考清单 `reference.json` 以及仅含公开文章地址和视频 ID 的 `article` 文件；视频均由模拟器通过 HTTPS 经 Media3 `DownloadService` + `OkHttpDataSource` + `SimpleCache(NoOpCacheEvictor)` 原生下载。
- 为确保按 Home 键切后台后能稳定观测 `dataSync` 前台服务下载状态，验证探测在仅限探测页启用的测试拦截器中对 `.ts` 响应施加 `2500 kbps` 限速；生产代码默认不挂载该拦截器。
- [下载验证脚本](../tools/verify_android_download.py)串联原生下载暂停、强杀断点续传、后台下载、缓存审计、零联网导出归档与篡改/清缓存自检、飞行模式断网冷启动重播（`SimpleCache` 与导出归档两路），并在 `finally` 中恢复原网络状态。产物保存在 `shared/build/android-download/run-*/`。

**API 35 x86_64 模拟器实测** · Android 15，Media3 `1.9.0` / MediaMP `0.6.0`，结果来自 `shared/build/android-download/run-20261213-142247/metrics.json`：

| 检查项 | 结果 |
| --- | --- |
| 原生下载与中途暂停 | PID 4169 实时解析帖子 8316 并经 Media3 `DownloadService` 下载加密 HLS；完成 4 个 TS 分片（`1.ts`、`0.ts`、`2.ts`、`3.ts`）后触发用户暂停（`stop=1`），`DefaultDownloadIndex` 落盘 `3,890,432 / 12,114,156` 字节（38.5%），网络累计读入 `3,895,776` 字节 |
| 强杀与断点续传 | `am force-stop` 终止 PID 4169 后冷启动 PID 4348，从持久化索引精确恢复 `STATE_STOPPED` 与 `3,890,432` 字节；恢复后仅请求剩余分片 `4.ts`–`10.ts`，已完成分片重下数为 0，续传网络读入 `8,220,752` 字节 |
| 后台前台服务下载 | 恢复后在 `3,895,776` 字节处注入 `KEYCODE_HOME`（Activity 进入 `STOPPED`），`dumpsys activity services` 确认 `ArticleDownloadService` 以 `isForeground=true`、`types=0x00000001`（`dataSync`）及下载通知持续运行直至后台达到 `STATE_COMPLETED`（`100%`、`fail=0`），空闲后自动停止服务；服务覆写 `onTimeout` 在 API 35+ 超时时保存断点并退出 |
| 归档完整性与防篡改 | `SimpleCache` 审计确认 11 个分片与 1 个 AES-128 密钥完整（`12,114,304` 字节）；纯离线从缓存解密并原子导出至 `files/archives/8316/8316001/`（导出期间网络增量 `0` 字节，总计 11 分片、`12,114,156` 字节，`index.m3u8` 不含远端链接与 `#EXT-X-KEY`）；全部 12 个文件 SHA-256 与 JVM 独立参考清单 100% 一致；篡改自检确认 1 字节翻转与缺失分片均被检出，清空 `cacheDir` 后持久归档完好 |
| 断网冷启动离线重播 | 开启飞行模式并关闭 Wi-Fi 与移动数据（默认网络 `none`）。首次强杀冷启动 PID 4703 由 MediaMP + `OfflineOnlyDataSource` 直接播放 Media3 `SimpleCache`，渲染可见画面（`pixelSpan=148`），触控定位至 `11,906` ms（实落 `12,076` ms）并保存 Room 进度 `12,582` ms；二次强杀冷启动 PID 4896 校验并仅打开导出归档，恢复 `12,582` ms 暂停画面（`pixelSpan=108`），回拖至 `0` ms 重播并记录 `5,078` ms 检查点，播至结束（`53,075` ms，进度清除），全程无默认网络，随后恢复网络（`103`） |

### Android 跨端网络、长图与下载边界（阶段 A）

隔离验证包使用 `com.app.mrds.stageacheck`，仅在指定 `-PverifyAndroidStageA` 时编译[阶段 A 验证页](../shared/src/androidStageACheck/kotlin/com/app/mrds/StageACheckActivity.kt)，普通应用入口保持 `com.app.mrds`（`minSdk 24`）。

```powershell
.\gradlew.bat -PverifyAndroidStageA :androidApp:assembleDebug
python tools/verify_android_stage_a.py emulator-5582
```

- 跨端单元测试补充了 [SiteDirectoryCommonTest](../shared/src/commonTest/kotlin/com/app/mrds/core/network/SiteDirectoryCommonTest.kt)（Ktor `MockEngine` 验证目录发现、防循环跳转、切网复测与 4xx 不重放）、[ResumableDownloadTest](../shared/src/jvmTest/kotlin/com/app/mrds/core/ResumableDownloadTest.kt)（Desktop/JVM 分片级 HLS 续传、403 刷新续传、MP4 `Range`/`If-Range` 续传与 ETag 变更重下、空间不足守卫）以及 [ArchiveExporterTest](../shared/src/jvmTest/kotlin/com/app/mrds/core/media/ArchiveExporterTest.kt)（`FileKit 0.17.1` 读写与失败保护）。
- 阶段 A 实测产物保存在 `shared/build/android-stage-a/run-*/`。

**API 35 x86_64 模拟器实测** · Android 15，Ktor `3.6.2` / Connectivity `2.5.4` / FileKit `0.17.1` / Coil `3.7.0` + ZoomImage `1.7.0` / Media3 `1.9.0`，结果来自 `shared/build/android-stage-a/run-20261213-160229/metrics.json`：

| 检查项 | 结果 |
| --- | --- |
| 跨端 Ktor 线路发现与 Connectivity（A-1） | PID 12219 使用 `commonMain` 共享 [站点目录](../shared/src/commonMain/kotlin/com/app/mrds/core/network/SiteDirectory.kt) 与 [公共页请求](../shared/src/commonMain/kotlin/com/app/mrds/core/network/PublicPages.kt) 发现 6 条线路并选中 `bet.kwwsejru.cc`，读取首页 20 个分类、30 条帖子与文章 `8316`；飞行模式切换断网/复网时 [AndroidNetworkMonitor](../shared/src/androidMain/kotlin/com/app/mrds/core/network/AndroidNetwork.kt)（`Connectivity 2.5.4`）连续推进 `generation` `0 → 1 (OFFLINE) → 2 (CELLULAR)`；向 `FileOriginCache` 写入失效域名后自动恢复至 `assume.ndiaqgvt.cc` 并读取同一文章 `8316` |
| 移动端长图、缩放内存与 FileKit（A-2） | PID 12767 在线解析文章 `46368` 并于 `ArticleZoomImage` 渲染 `800×1736` 竖图（`maxScale=39.91`）；双击放大至 `12.6×` 并上下拖拽平移，`foregroundTiles=6`、`sampleSize=1`，顶/底截屏内容不同；`dumpsys meminfo` 录得 Java 堆 `16 MiB`、Native 堆 `34 MiB`、进程 `TOTAL PSS` `160,044 KiB`；经 `FileKit 0.17.1`（[ArchiveExporter](../shared/src/commonMain/kotlin/com/app/mrds/core/media/ArchiveExporter.kt)）导出原图 `116,478` 字节（SHA-256 `820d220e9bd67fc7721dbbb93f4291fdff6c45c9f087e41baa31cb7c688964af`）且失败导出不损伤原文件；开启飞行模式强杀冷启动 PID 13113 确认从 Coil 磁盘缓存离线渲染同一竖图 |
| Android Media3 MP4 刷新续传与空间守卫（A-2） | PID 13319 对本机受控 1 MiB MP4 在 512 KiB 处中断并模拟 `403` 签名过期，通过 `refreshDownloadUri`（保留 `customCacheKey`）切换新签名后从 `Range: bytes=524288-` 续传完成，导出 `1,048,576` 字节并通过 `FileKit` 二次导出核对 SHA-256 100% 一致；`ensureDiskSpace(Long.MAX_VALUE)` 准确触发 `InsufficientStorageException` |

### 阶段 B：Room v3、领域契约与跨端下载协调器

```powershell
.\gradlew.bat :core:database:jvmTest :core:parser:jvmTest :core:parser:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :shared:compileCommonMainKotlinMetadata :androidApp:assembleDebug --console=plain
```

- **Room v3 与迁移（[DatabaseV3MigrationTest](../core/database/src/jvmTest/kotlin/com/app/mrds/core/database/DatabaseV3MigrationTest.kt)）**：`:core:database` 已升级至 `version = 3` 并导出 [3.json](../core/database/schemas/com.app.mrds.core.database.AppDatabase/3.json)；实测覆盖 `v1 → v3`（保留 `post_index`）与 `v2 → v3`（同时保留 `post_index` 与 `playback_progress`）并验证 `library_post`、`reading_anchor`、`download_task`、`offline_archive` 与 `offline_archive_fts`（FTS4 检索与删除触发器）。
- **内容仓库边界（[ContentRepositoryTest](../shared/src/jvmTest/kotlin/com/app/mrds/data/content/ContentRepositoryTest.kt)）**：通过 Ktor `MockEngine` + 真实 `SiteDirectory` + Room 验证首页、分类、详情解析映射（`kotlin.time.Instant`、`blockId`、`mediaId`）、`post_index` 写入及传输异常向调用方传播。
- **资料库独立持久化（[LibraryRepositoryTest](../shared/src/jvmTest/kotlin/com/app/mrds/data/library/LibraryRepositoryTest.kt)）**：验证收藏、稍后看、历史开关互不干扰，阅读锚点 `offsetFraction` 夹紧至 `0..1` 与 `PlaybackCheckpoint` 跨库重开保持一致。
- **清单校验与本地分词（[PostArchiveFormatTest](../shared/src/commonTest/kotlin/com/app/mrds/data/download/PostArchiveFormatTest.kt)）**：验证 `post.json`（`schemaVersion = 1`）序列化、路径越界/遍历（`../`、`/etc/passwd`、跨帖路径）拦截与中文单字/二元组 + ASCII/数字 `FTS4` 分词与查询转义。
- **下载协调器全链路（[DownloadCoordinatorTest](../shared/src/jvmTest/kotlin/com/app/mrds/data/download/DownloadCoordinatorTest.kt)）**：以可控 `FakeMediaDownloadEngine` 配合真实 `JvmArchiveFileSystem` 与 Room，验证部分失败保存为 `PARTIAL`、单资源 `repairAsset` 精准恢复 `COMPLETE`、重复入队去重、`reconcileArchives` 识别分片损坏（`NEEDS_REPAIR`）与清单丢失（`MISSING`）、断网零请求加载与 `FTS4` + `ArchiveTypeFilter` 本地检索，以及 `deleteArchive` 不清除收藏/历史/锚点/播放断点。
- **Koin 依赖图与边界守卫（[AppModuleTest](../shared/src/jvmTest/kotlin/com/app/mrds/AppModuleTest.kt)）**：`graph.verify(...)` 与跨会话读写验证全数通过；PowerShell 边界扫描确认 `commonMain` 零 `java.*`/`javax.*`/`android.*`/`LocalContext`/`R`/`withTransaction`，领域模型零 `@Serializable`/DTO/Entity 泄漏，11 个 `Flow` 读接口均以 `*Stream` 命名。
- **本轮离线测试统计**：`:core:database:jvmTest`（3/3）、`:core:parser:jvmTest`（5/5）、`:core:parser:testAndroidHostTest`（4/4）、`:shared:jvmTest`（28/28）、`:shared:testAndroidHostTest`（19/19）共 59 项全部通过，`commonMain` 元数据编译与 `:androidApp:assembleDebug`（`com.app.mrds`）构建绿色通过。

### 阶段 C-0 + C-1：数据扩展、MD3 Expressive 主题、多回退栈 Navigation 3 与核心界面骨架

- **列表推广横幅过滤（[ListParser](../core/parser/src/commonMain/kotlin/com/app/mrds/core/parser/ListParser.kt)）**：依据真实快照核验结果剔除空白标题+空信息行站内广告卡，首页真实样本收口为 `27/27` 完整图文条目（0 空白标题），并同步更新 [ParserTest](../core/parser/src/commonTest/kotlin/com/app/mrds/core/parser/ParserTest.kt) 与 [WebsiteSnapshotTest](../core/parser/src/jvmTest/kotlin/com/app/mrds/core/parser/WebsiteSnapshotTest.kt)。
- **Room v4 与偏好/诊断仓库（[DatabaseV4MigrationTest](../core/database/src/jvmTest/kotlin/com/app/mrds/core/database/DatabaseV4MigrationTest.kt)、[DefaultPreferencesRepositoryTest](../shared/src/jvmTest/kotlin/com/app/mrds/data/settings/DefaultPreferencesRepositoryTest.kt)）**：新增 `app_settings` 键值表与 `offline_archive.isFullPost`（`3 → 4` 自动迁移校验含 FTS4），接入 `PreferencesRepository`（主题/AMOLED 纯黑/动态取色/悬浮胶囊底栏/阅读与播放偏好/仅 Wi-Fi 下载/最大并行数/最近搜索）与 `NetworkDiagnosticsRepository`（脱敏线路状态）。
- **下载汇总与并发控制（[DownloadCoordinatorTest](../shared/src/jvmTest/kotlin/com/app/mrds/data/download/DownloadCoordinatorTest.kt)）**：新增 `Semaphore` 并发控制、`getDownloadedVideosStream` / `getDownloadedImagesStream`（汇聚单下媒体与整帖归档媒体并共用磁盘路径）、`deleteMediaAsset`、`pauseAll` / `resumeAll` 与 `removeTask`。
- **共享主题、导航与 MVI 切片**：完成 `core/error/` + `core/mvi/`（`BaseViewModel`）、`core/ui/`（中性内容底色 + MD3 Expressive `MotionScheme.expressive()` + Android 12+ 动态取色 + 封面取色 + `AdaptiveNavShell` 所有次级页在窄宽屏一律隐藏底部与左侧主导航栏）、Navigation 3 三独立回退栈与宽屏 List-Detail 2 栏拆分、完整 `feature/feed` MVI 切片（[FeedViewModelTest](../shared/src/jvmTest/kotlin/com/app/mrds/feature/feed/FeedViewModelTest.kt)）及 `search` / `detail` / `download` / `profile` / `settings` 非占位功能宿主，并扩展 [AppNavigationTest](../shared/src/commonTest/kotlin/com/app/mrds/navigation/AppNavigationTest.kt)（6 组 NavKey + 保留 `"com.app.mrds.FeedRoute"`）与 [AppModuleTest](../shared/src/jvmTest/kotlin/com/app/mrds/AppModuleTest.kt)。
- **本轮离线测试与守卫统计**：`:core:database:jvmTest`（4/4）、`:core:parser:jvmTest`（5/5）、`:core:parser:testAndroidHostTest`（4/4）、`:shared:jvmTest`（31/31）、`:shared:testAndroidHostTest`（20/20）共 **64 项全部通过**（0 失败 / 0 跳过）；`:shared:compileCommonMainKotlinMetadata` 与 `:androidApp:assembleDebug` 绿色通过；静态扫描确认 `commonMain` 零平台泄漏与硬编码色值，`*Contract.kt` 均严格只含 State/Action/Effect。

### 图片加载、缓存与分块渲染

站点通过占位图和动态属性延迟加载图片。共享 Fetcher 在图床响应进入 Coil 磁盘缓存前，直接还原并检查图片字节。测试使用独立缓存目录，避免旧数据导致首次访问误报。火箭帖保留此前浏览器取得的 JPEG 摘要作为基准，复测无需原文件。若站点替换图片，需先核对新图再更新摘要。

| 测试 | 2026-12-13 Windows / JVM 结果 |
| --- | --- |
| [真实文章与缓存](../shared/src/jvmTest/kotlin/com/app/mrds/core/LiveArticleTest.kt) | 8316 的两张图和 46368 的第二张图均依次命中网络、内存缓存和磁盘。磁盘验证关闭并重建加载器，禁用该次请求的网络读取。两张火箭图的原始摘要及解码像素均与基准一致 |
| 真实竖图 | 46368 的原图为 800×1736，预览为 176×384。通过 ZoomImage 解码 28 个边长至多 256 像素的图块，与测试专用 ImageIO 参考图逐像素比较，1,388,800 个像素中差异为 0。额外核验 2 倍采样时 256×256 区域输出 128×128 |
| [实际组件离屏渲染](../shared/src/jvmTest/kotlin/com/app/mrds/core/ZoomFrameCheck.kt) | 在 320×480 Compose 窗口中渲染 ArticleZoomImage，放大后分别定位到顶部、中部和底部。三处都等到目标区域的图块完全显示，三帧内容不同。本次各有 6 个前景图块，采样因子为 1。图块数量可能随环境变化 |
| [超长图与断网](../shared/src/jvmTest/kotlin/com/app/mrds/core/NativeImageTest.kt) | 回环服务提供 1024×16384 的受控 PNG，三个并发请求只产生一次 HTTP GET。停服后用新加载器从磁盘读出 32×512 预览，核对首、中、尾三个图块的像素。此项与网站竖图分开验收 |

`shared/build/article-check/images-*/` 内的 `article-*.jpg` 是原图，`native-*.png` 来自 Coil 解码像素，`rendered-*.png` 是 JVM 缩略图。`tiles-*/tiles.txt` 保存分块比较结果。每轮真实图片验证会在测试目录内缓存已还原的文件，清理构建产物会将其删除。

单次响应限 32 MiB，源图限 6,400 万像素，单边不超过 65,535 像素。默认预览最长边 1,280 像素，上限 2,048。缓存键包含完整 URL 的摘要，签名改变时保守地重新获取。分块测试证明视口按需读取图块，不能据此断言底层解码器从不分配整图内存。三端峰值内存、动图、移动端手势与进程重启后位置恢复仍待验证。

## 解析和受控回归

| 项目 | 证据 |
| --- | --- |
| 列表与去广告 | [列表解析](../core/parser/src/commonMain/kotlin/com/app/mrds/core/parser/ListParser.kt) 和合成反例覆盖带合法帖子链接的广告卡片。旧首页保留 30 条内容，其中 3 条无标题。分类 20 个，作者和标签列表各 30 条 |
| 有序正文 | [详情解析](../core/parser/src/commonMain/kotlin/com/app/mrds/core/parser/DetailParser.kt) 在收集媒体前排除推广区、地址通知和已知尾部导航。两份旧样本分别有 9 图 1 视频、15 图 2 视频。合成输入验证正文、重复图片、普通引用和表格不被整体丢弃，损坏播放器保留缺失标记 |
| 其他结构 | [快照回放](../core/parser/src/jvmTest/kotlin/com/app/mrds/core/parser/WebsiteSnapshotTest.kt) 覆盖 296 条往期记录、1469 条评论及 3 个静态页。往期数据只供后续日期筛选 |
| 公开网页 | [在线测试](../shared/src/jvmTest/kotlin/com/app/mrds/core/LiveWebsiteTest.kt) 抽查首页、分类、搜索、地址发布页和详情。分类页和搜索页各返回 30 条，首页及地址页得到 30 条帖子、20 个分类、3 个候选地址，抽查详情得到 17 张图片和 1 个视频节点，媒体地址是否仍有效另测 |
| 长图与视频 | [媒体测试](../shared/src/jvmTest/kotlin/com/app/mrds/core/MediaPipelineTest.kt) 通过 HTTP 获取受控文章、解析并绘制 320×1200 长图到 160×600，核对首尾像素。两秒 H.264 测试片分别以 MP4 和 HLS 传输，在线、停服后各播放一次。四份解码帧 SHA-256 与原片一致。错误 MP4 响应和缺分片均未发布目标目录 |
| 网络变化 | [线路集成测试](../shared/src/jvmTest/kotlin/com/app/mrds/core/PublicPagesTest.kt) 以两个回环节点模拟网络切换、延迟反转和故障。超时或 503 最多换线一次，403/404 不重放。策略单测覆盖冷却恢复与小幅波动 |

### 2026-12-26 图片与视频加载修复

实测发现两个直接原因：

1. **图床域名轮换导致全量封面与大部分正文图被拒**：当前首页 20/20 封面和约 90% 正文图位于新图床 `pic.ljsjlr.cn`，而 `ArticleMediaOrigins.images` 仍只写死 `pic.utukdp.cn` / `pic.tukqxb.cn`，Fetcher 全部抛出 `Unapproved image origin`。生产 `ArticleImageLoader` 改为默认允许公网 HTTPS 媒体源（拒绝私有/回环 IP、用户信息与非 443 端口），同时支持最多 3 跳的安全重定向（每跳重校验来源）；显式传入 `origins` 的测试保持严格白名单。
2. **视频 CDN 拒绝 HTTP keep-alive 连接复用**：当前 H265 为 fMP4 `.m4s`（`#EXT-X-MAP`），在线 H265 播放约 18 秒内出现 45 次 keep-alive 复用 `400 Bad Request`（mpm/ffmpeg 日志实测，换全新连接重试返回 206）。mpv 端在 `configureMediaPlayerNetworkTimeout` 设置 `demuxer-lavf-o` 的 `http_persistent=0`（iOS 为 AVKit 不走 mpv）；共享 `VideoPlaybackConnection` 对远端 HTTPS 流通过 `UriMediaData` 传 `Connection: close`，供 Android ExoPlayer `DefaultHttpDataSource` 关闭连接复用。此外，桌面 `MediaStore` 与 Android Media3 下载对分片/密钥主机不再只认写死的几个旧主机（生产允许公网 HTTPS，显式白名单参数仍兼容测试）。

验证结果：修复后默认生产加载器线上 20/20 封面、20/20 抽样正文图全部加载成功；H265 在线播放 12 秒时钟推进至 `12012ms`（`Ready` 且不缓冲），截图确认解码画面正常；当前帖 H264 完整离线下载（23 分片 / 63.9MB）并在本地 HLS 播放通过。新增 8 项离线回归单测（`MediaOriginPolicyTest`、`ArticleImageRedirectTest`），常规 `:shared:jvmTest`（178 项）、`:shared:testAndroidHostTest`、`:androidApp:assembleDebug`、`:shared:compileKotlinIosSimulatorArm64` 均通过。Android/iOS 真机上的本次复验未执行（无已连接模拟器/设备）。

## 实现边界

- 共享代码已包含 Ksoup 网页解析、JSON 解析、图片请求与原生位图解码、节点选择策略、基于 Ktor 的跨端 `SiteDirectory` / `PublicPages` 与 `NetworkMonitor`（`Connectivity 2.5.4`）、HLS 清单解析、版本化归档清单校验（`VideoArchiveManifest`）、`FileKit 0.17.1` 归档导出（`ArchiveExporter`），以及阶段 B 引入、阶段 C-0 升级至 v4 的 Room 数据库（含 FTS4）、纯领域模型/仓库契约（`ContentRepository` / `LibraryRepository` / `DownloadRepository`）与 `DownloadCoordinator`（含 `post.json` 原子清单、启动对账、单项修复与跨端平台适配模块）。Android 与 Desktop 已具备生产引擎适配并完成受控测试覆盖，iOS 已完成端口与文件/图片/校验适配；共享界面（阶段 C/D 与 2026-12-19/21 重构）已接入；macOS/Xcode 下的 iOS `AVAssetDownloadURLSession` 视频下载与真机实测仍待后续阶段。
- [域名发现策略](ARCHITECTURE.md#43-内容获取账号与线路)仅保存最近成功域名，延迟和失败记录留在内存；`SiteDirectory` 通过 `NetworkMonitor` 订阅移动端（`connectivity-device`）与桌面（`connectivity-http`）网络变化事件，在断网复网、Wi-Fi/蜂窝切换或 JVM 网卡签名变化时自动重置健康度并复测。真实多轮 Wi-Fi 与蜂窝切换及 iOS 网络事件仍待 macOS/真机复核。
- 支持普通 MP4（含 `Range`/`If-Range` 续传）、明文或标准 AES-128 identity 的 MPEG-TS 点播。使用清单声明的公开密钥，密钥与远程清单仅在内存中处理。覆盖显式 IV、按分片序号推导 IV、密钥轮换和无效密钥清理。Android 与 Desktop 均已验证分片/字节断点续传、过期签名刷新、空间不足拦截与导出完整性核验；平台后台恢复（含 API 35 `dataSync` 超时后重启恢复与 iOS `BGTaskScheduler`/`URLSession`）仍待实测。
- 下一轮进入数据层契约与三端首个里程碑界面前，需另行补充脱敏多视频样本复核及 macOS 环境下的 iOS 构建与媒体验证。（2026-12-21 已在 macOS 完成 iOS 框架链接与 xcodebuild 模拟器构建，见文末补记；iOS 媒体播放与真机仍未验证）

## 2026-12-21 macOS 构建验证补记

2026-12-21 在 macOS 26.6.2（Apple M2，Xcode 26.6，JDK 21，Gradle 9.9.3）上复跑。`./gradlew :shared:compileCommonMainKotlinMetadata :androidApp:assembleDebug :desktopApp:compileKotlin :desktopApp:createDistributable :shared:linkDebugFrameworkIosSimulatorArm64` 与 `xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -destination 'generic/platform=iOS Simulator' build` 均成功。五组测试共 103 项（core/database 4、core/parser jvm 5、core/parser androidHost 4、shared jvm 59、shared androidHost 31），0 失败。

本轮修复两处构建阻塞：`:shared:compileCommonMainKotlinMetadata` 缺 `androidx.navigationevent:navigationevent-compose:1.1.1`（在 `gradle/libs.versions.toml` 与 `shared/build.gradle.kts` 的 commonMain 添加）；`shared/src/iosMain/kotlin/com/app/mrds/core/ui/theme/ReadingSerif.ios.kt` 的 `FontFamily("Songti SC")` 改为 `FontFamily.Serif`。

---

## 2026-12-24 · P0 主链路跨进程离线与 iOS 下载/本地播放实测（macOS）

本轮把主链路验证从「依赖公网源站可达」改为**本地可控 HTTP 媒体源 + 生产解析/下载/播放/数据库/文件系统全链路**，并在 Android 与 iOS 模拟器上以**真实杀进程与关闭源端口**的方式分三阶段运行同一套共享场景代码（`src/p0Scenario/kotlin/com/app/mrds/verification/`），不新增应用商店/常规构建中的测试依赖。

### 可控源与隔离宿主

- 夹具（`tools/p0_fixture_media.py`）：PIL 合成普通封面、800×2200 长图与尾图（普通 JPEG，符合 `ArticleImageFormat` 已知头直通）；ffmpeg 生成 14s H.264 Baseline + AAC 的 `video-b.mp4` 和 12s AES-128 加密 VOD HLS（4 个分片、固定 key/IV），HTML 满足 `ListParser`/`DetailParser` 选择器。
- 服务器（`tools/p0_local_server.py`）：支持 `Range` / `206`、只对 `.mp4`/`.ts` 限速的控制文件与 `/__control` 动态开关、请求 JSONL 记录与优雅停止端口（`ConnectionRefused` 实证源不可达）。
- Android 隔离包 `-PverifyAndroidP0`：`com.app.mrds.p0check`，仅在验证 APK 的 manifest 开 `usesCleartextTraffic="true"` 并开启 `ArticleDownloadStore.allowLoopbackForVerification`，生产 manifest 不变；使用隔离的 `p0-<runId>.db` Room 文件和 `p0-archives-<runId>` 目录。主机经 `adb reverse tcp:<port> tcp:<port>` 让设备访问 `http://127.0.0.1:<port>`。
- iOS 隔离包 `MRDS_VERIFY_IOS_P0=1` + `PRODUCT_BUNDLE_IDENTIFIER=com.app.mrds.p0check` + `SWIFT_ACTIVE_COMPILATION_CONDITIONS=MRDS_VERIFY_IOS_P0`：构建独立 bundle id 的 `Mrds.app`（不覆盖 `com.app.mrds.Mrds`），自测界面仅在启动参数带 `--mrds-p0-selftest` 时进入；不带参数时返回原 `AppRoot`。

### 运行命令（macOS）

```bash
# 0. 启动专用模拟器（Android han1me-16kb / iPhone 17 EF7A2C18-...）
# 1. Android 三阶段（约 30–45s；脚本自动起本地源、adb reverse、跨阶段 force-stop 与恢复网络）
./gradlew -PverifyAndroidP0 :androidApp:assembleDebug
python3 tools/verify_android_p0.py \
  --apk androidApp/build/outputs/apk/debug/androidApp-debug.apk \
  --serial emulator-5554
./gradlew :androidApp:assembleDebug   # 结束后恢复普通 APK 产物

# 2. iOS 三阶段（环境变量与 Swift 编译开关必须成对传，否则 Xcode phase 重编框架会漏掉 P0 源码）
MRDS_VERIFY_IOS_P0=1 xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -configuration Debug -sdk iphonesimulator \
  -destination 'platform=iOS Simulator,id=EF7A2C18-B96F-429F-9500-208999CA9E04' \
  -derivedDataPath /tmp/mrds-ios-p0-derived CODE_SIGNING_ALLOWED=NO \
  PRODUCT_BUNDLE_IDENTIFIER=com.app.mrds.p0check \
  'SWIFT_ACTIVE_COMPILATION_CONDITIONS=$(inherited) MRDS_VERIFY_IOS_P0' build
python3 tools/verify_ios_p0.py \
  --app-path /tmp/mrds-ios-p0-derived/Build/Products/Debug-iphonesimulator/Mrds.app \
  --bundle-id com.app.mrds.p0check \
  --udid EF7A2C18-B96F-429F-9500-208999CA9E04
```

### 实测结果

| 阶段 | Android（API 36 `emulator-5554`，ExoPlayer/Media3） | iOS 26.5（iPhone 17 模拟器，AVPlayer `mediamp-avkit` / 新 `IosMediaDownloadEngine`） |
| --- | --- | --- |
| online：HTML 列表/详情解析、双视频互斥切换与独立检查点、锚点持久化、整帖下载中途暂停 | 全部通过（连续两轮及最终轮均通过） | 全部通过（多轮复跑均通过） |
| 前后台切换（Home / 切到系统设置再返回） | `pidSurvived=true`、捕获新 `ON_STOP` 与 `ON_START`、进程未死 | 同一 PID 存活、前后台通知日志记录完整 |
| 杀进程重开 resume：跨进程恢复持久化 `PAUSED` 任务、SHA 篡改检测与 `repairAsset` 修复 | 全部通过，全部任务 COMPLETE，`tamperDetected=NEEDS_REPAIR` 后恢复 COMPLETE | 全部通过，4 个分片 AES-128 解密与 SHA 校验、篡改检出与修复后 COMPLETE |
| 离线冷启动：彻底关闭源服务器端口（Android 叠加飞行模式）后杀进程重开 | 外部源 0 请求；3 张本地图、自动 `ScrollToBlock` 锚点（`scrollEffect=true`）、本地 MP4 检查点续播推进、本地 HLS 播放 | 外部源端口 `ConnectionRefused`；本地图 3 张、自动锚点恢复、本地 MP4 续播推进、本地 HLS 播放 |
| 下载中心本地搜索与离线查看器入口 | FTS 搜索命中该帖，离线查看器解析出 2 段本地视频及本地播放 URI | 同左（HLS 播放 URI 为本机回环 HTTP 地址） |

结果产物保存在本机 `shared/build/p0-verification/<platform>-<时间>/`（`metrics.json`、三阶段报告、`requests.jsonl`、各阶段截图）；关键离线通过证据图随文档归档在 `docs/verification/`：

- Android 离线通过截图：[p0-android-offline.png](verification/p0-android-offline.png)（同一未改代码二进制连续两轮 runId `p01c56faaff5`、`p0b87a46854f` 全绿，图为前一轮）
- iOS 离线通过截图：[p0-ios-offline.png](verification/p0-ios-offline.png)（runId `p02958e947e1`）

### 本轮实机运行抓出并已修复的产品缺陷

1. **播放会话回调串台与位置重置竞态（`VideoPlaybackConnection`）**：`rememberUpdatedState` 会在切换 `uri` 或关闭 session 时把旧 effect `finally` 的回调换成新 mediaId 的 lambda（或空 lambda）；同时新视频 `playUri` 重置共享播放器进度后，旧 effect 在 `finally` 再读 `player.currentPositionMillis` 会把新视频的起始位置写进旧视频检查点。修复为回调按 effect 生命周期绑定、在 `onEach` 持续跟踪本媒体最近位置，`finally` 用跟踪值；保留原 5s 桶 Room 写入节流。补了 `VideoPlaybackConnectionTest` 两个 JVM Compose 测试。
2. **Android Media3 暂停后跨进程无法恢复（`AndroidMediaDownloadEngine`）**：暂停设置的非零 `stopReason` 持久化在 Media3 自身 DB 中，跨进程重开后仅 `sendAddDownload` 不会清除，`STATE_STOPPED(reason=1)` 使续传直接失败；同时异步 intent 处理窗口和 `currentDownloads` 内存完成早于 `downloadIndex` SQLite 落盘提交会导致过早导出报 `Download not completed: 0`。修复为重新入队后显式 `store.resume`（清除 stopReason）、对失败实体先移除保留缓存再重入队、`STATE_STOPPED` 宽限窗口以及导出前等待 `downloadIndex` 持久化 COMPLETE。
3. **iOS 离线视频下载完全未实现（`IosMediaDownloadEngine`）**：原实现对 HLS/MP4 抛 `UnsupportedOperationException`。本轮实现 Ktor 下载（`expectSuccess` + 超时不截断大文件）、MP4 64KB 流式落盘到 `.staging/video.mp4.part` 与 `Range`（校验 206 和 `Content-Range` 起始偏移）断点续传、HLS Master→VOD 展开、AES-128 解密与 `0x47` MPEG-TS 校验、按 `progress.json` 的 size+SHA-256 跳过已完成分片、生成无外链 `index.m3u8` 和 `VideoArchiveManifest`、取消清理暂存、HTTPS/HTTP 错误码透传到失败原因。清理了 `IosArchiveFileSystem` 的 `BetaInteropApi` 警告并在 Koin 关闭时释放引擎自持的 HttpClient。
4. **iOS AVPlayer 无法直接打开本地 `file://` m3u8**：离线打开本地 `index.m3u8` 时 AVFoundation 走 `FigStreamPlayer`/`HLSPersistentStore` 报 `err=-16913`，item 一直卡在 `Opening`（固定 `file://` 的 `.ts` 原始流也报 `-11828 Cannot Open`）。新增 `LocalPlaybackUriResolver` 注入端口与 iOS 实现：在设备本机回环 `127.0.0.1` 上启动内置轻量 HTTP 服务，仅向已注册的本地归档目录提供 `.m3u8` 与 `.ts`（带 `Range` 支持，无目录穿越），让 AVPlayer 走其原生网络 HLS 路径离线播放；详情页与下载中心离线查看器（`DownloadedMediaViewer`）均已接入该解析器。MP4 与图片继续使用 `file://`。

### 回归与常规构建门禁

- `:shared:jvmTest`：167/167 通过（含新增 12 个 HLS 辅助/解密单测、2 个播放连接竞态测试和离线查看器本地 URI 解析单测）。
- `:shared:testAndroidHostTest`（31）、`:core:parser:jvmTest`（7）、`:core:database:jvmTest`（4）：全部通过。
- 常规构建（不带 P0 参数）：common metadata、普通 `androidApp:assembleDebug`、`:desktopApp:compileKotlin`、`:shared:compileKotlinIosSimulatorArm64`、常规 `xcodebuild`（`com.app.mrds.Mrds`）全部通过；普通 Android APK 和 iOS App 重新安装启动均存活、无 FATAL。

### 仍未验证项

- **物理 Android 手机与 iPhone 真机**：未在本轮测试；后台 FGS/后台音频限制、通知权限与真机扬声器音质仍需真机。
- **公网内容源直连主链路**：Android 模拟器直连公网内容源仍失败（此前截图已记录为「加载失败/重试」页），因此本轮用本地可控源隔离验证了端内主链路；公网 CDN 与线路轮换在新 UI 上的真机/模拟器直连仍待有外网线路环境复验。
- **播放中跨窗口拖动/旋转实时切换**：本次覆盖进程杀死后重开和前后台切换；Compact↔Expanded 连续拖动调宽时的播放连续性未在脚本里用 `wm size` 逐帧断言。
- **iOS 回环服务边界**：服务随 App 进程常驻绑定 `127.0.0.1` 随机端口，仅暴露已播放本地归档目录内的 `.m3u8`/`.ts`；源 HLS 若含带独立音轨的 `#EXT-X-MEDIA` Master 或非 TS 分片，仍受既有 `HlsPlaylist` 解析器白名单限制。
