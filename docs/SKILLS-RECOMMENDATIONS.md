# Mrds 项目 Agent Skills 选型调研

> 目标：基于本项目技术栈，联网检索官方与社区**热门且优秀**的 Agent Skills（`SKILL.md` 格式，兼容 Claude Code / Codex / Cursor / Gemini CLI 等），给出候选清单与推荐理由。
> 检索时间：2026-12-12。热度（★）为检索时 GitHub 数据，会随时间变化。

---

## 0. 调研时的技术栈画像

此表保留 2026-12-12 选取技能时的背景，含当时计划采用的组件。当前实际依赖、计划接入的库与 Ketch 的 Android 限制见[架构文档第 2 节](ARCHITECTURE.md#2-工具链与技术选型)。

| 维度 | 调研依据（含计划） | 出处 |
| --- | --- | --- |
| 语言/框架 | Kotlin **2.5.0** + Kotlin Multiplatform（Android / iOS / Desktop-JVM） | `gradle/libs.versions.toml` |
| UI | Compose Multiplatform **1.13.0**、Material 3 **Expressive**（`MaterialExpressiveTheme`） | `libs.versions.toml`、`docs/ARCHITECTURE.md` |
| 导航 | **Navigation 3**（`org.jetbrains.androidx.navigation3` 1.1.1） | `libs.versions.toml` |
| 依赖注入 | **Koin 4.2.2（纯 DSL，非 Hilt）** | `libs.versions.toml`、`ARCHITECTURE.md §2` |
| 数据库 | **Room 3.0.3** + `sqlite-bundled 2.7.1` + `BundledSQLiteDriver`；仅 `:core:database` 用 **KSP2 2.3.15** | `libs.versions.toml`、`ARCHITECTURE.md §3` |
| 序列化/协程 | kotlinx.serialization **1.11.0**、kotlinx.coroutines **1.11.0** | `libs.versions.toml` |
| 网络/解析 | **Ktor Client 3**（OkHttp / Darwin / CIO）、**Ksoup** 解析 HTML | `ARCHITECTURE.md §2` |
| 图片/播放 | Coil 3、ZoomImage、**MediaMP 0.6.0**（ExoPlayer / AVKit / MPV） | `ARCHITECTURE.md §2` |
| 下载/文件 | Ketch、FileKit、Kompress、cryptography-kotlin | `ARCHITECTURE.md §2` |
| 质量/调试 | Kermit、**Power-Assert（快照契约）**、compose-stability-analyzer | `ARCHITECTURE.md §2` |
| 凭证/缓存 | KVault、cache4k | `ARCHITECTURE.md §2` |
| 构建工具链 | **AGP 9.3.1**、Gradle 9.x、JDK 21、KSP2；插件 `com.android.kotlin.multiplatform.library` | `build.gradle.kts`、`libs.versions.toml` |
| 平台参数 | Android `compileSdk 37.1 / minSdk 24 / targetSdk 37`；iOS；Desktop | `build.gradle.kts`、`libs.versions.toml` |
| 架构 | Koin 在 `:shared` 装配，`core`、`data`、`feature` 按包划分，数据库和解析器独立，页面计划采用 **MVI + StateFlow** | `ARCHITECTURE.md §2、§3` |
| 技能落位约定 | `.agent/skills/<name>/SKILL.md`（`.agents`、`.claude` 为软链） | `AGENTS.md` |

**一句话画像**：KMP + CMP（Material 3 Expressive）+ Navigation 3 + **Koin** + Room 3 + Ktor + 手写 MVI 的模块化三端客户端，工具链在 **AGP 9.x / KSP2**。

### 与技能匹配度最高的 5 个“痛点”
1. **AGP 9 + KMP 新插件 `com.android.kotlin.multiplatform.library` 的构建/迁移**（版本很新，最容易踩坑）。
2. **Navigation 3**（仍是 alpha，Nav2 资料多、Nav3 资料少）。
3. **Koin（而非 Hilt）** 的装配与作用域（大量社区技能默认 Hilt，需甄别）。
4. **Room 3 + KSP2**（多数教程还是 Room 2）。
5. **Compose Multiplatform 自适应布局 + MVI 状态管理 + 离线下载**（业务主战场）。

---

## 1. 官方 Skills（建议优先采用，权威且与工具链对齐）

| ★ | 仓库 | 发布方 | 与本项目直接相关的技能 | 推荐理由 |
| --- | --- | --- | --- | --- |
| **10.9k** | [android/skills](https://github.com/android/skills) | Google / Android 官方 | `build-system/agp/agp-9-upgrade`、`system/edge-to-edge`、`system/glance-*`、`security/android-permissions-security`、`camera/camerax`、`device-ai/*` 等 | 官方以 `developer.android.com` 为基准，**专注 LLM 容易出错的工作流**。其中 `agp-9-upgrade` 正好覆盖本项目 AGP 9.3.1 + 内置 Kotlin + KSP/kapt 迁移；`edge-to-edge` 对应 targetSdk 37 全面屏适配。提供 `android skills add` CLI 与 Claude/Codex 插件。 |
| **1.17k** | [Kotlin/kotlin-agent-skills](https://github.com/Kotlin/kotlin-agent-skills) | JetBrains / Kotlin 官方 | **`kotlin-tooling-agp9-migration`**、`kotlin-tooling-cocoapods-spm-migration`、`kotlin-tooling-java-to-kotlin` | `kotlin-tooling-agp9-migration` 与本项目**逐字对齐**：讲 `com.android.kotlin.multiplatform.library` 插件替换、Android 侧模块拆分（shared / androidApp / desktopApp）、DSL 迁移、KSP≥2.3.4 要求（本项目 2.3.15 达标）。插件还自带 **kotlinlang 文档 MCP 服务器**。 |
| **408** | [JetBrains/skills](https://github.com/JetBrains/skills) | JetBrains 官方（精选校验） | 129 个 skill 的 *verified 快照*：`kotlin-tooling-agp9-migration`、`debugging-code`、`refactoring-code`、`gradle-kotlin-dsl-doctor`、`dependency-conflict-resolver`、`compose-ui-test-server`、`teamcity-cli` 等 | JetBrains 过滤并校验的上游技能合集，**含 Cisco `skill-scanner` 安全扫描 CI**，可信度高；一站可取多个 Kotlin/JVM/Compose 相关技能。 |
| **109** | [JetBrains/klibs-io](https://github.com/JetBrains/klibs-io) → `kmp-libraries-expert` | JetBrains 官方 | KMP 库「版本 / Maven 坐标 / 目标平台支持」核验 | 查 KMP 依赖最新稳定版与 target 矩阵时以 **klibs.io / 其 MCP** 为准，避免 AI 编造版本。适合依赖升级、选型阶段。 |
| **207k** | [anthropics/skills](https://github.com/anthropics/skills) | Anthropic 官方 | `docx`/`pdf`/`pptx`/`xlsx`、`mcp-builder`、`webapp-testing`、`skill-creator` | 通用能力官方实现。对本项目：`mcp-builder`（若接入 klibs/kotlinlang 等 MCP）、文档类技能（生成架构/评审文档）、`skill-creator`（自制项目专属 skill）最有用。 |

> 备注：**OpenAI** 也有官方 [openai/skills](https://github.com/openai/skills)（`gh-fix-ci`、`security-*`、`doc` 等），已收录进 `JetBrains/skills` 精选目录，可按需取用。

---

## 1.5 官方 Skills 逐项评估（android/skills 与 Kotlin/kotlin-agent-skills 全量）

### android/skills（Google 官方，10.9k★）目录：build-system / camera / cars / device-ai / devtools / identity / jetpack-compose / media / migration / navigation / performance / play / profilers / security / system / testing / tv / wear / xr

| 技能路径 | 与本项目关系 | 结论 |
| --- | --- | --- |
| `navigation/navigation-3` | Nav3 安装/迁移、深链、多返回栈、Scenes（dialog/bottom-sheet/list-detail/two-pane/supporting-pane）、结果回传、ViewModel 互操作；**内置 `modular-koin.md`（Koin 装配）** | ✅ 强烈建议（核心） |
| `jetpack-compose/adaptive` | NavigationSuiteScaffold、list-detail/supporting-pane（Nav3 Scenes）、自适应网格、`rememberSaveable`/`rememberLazyListState` 状态恢复、**播放器进度恢复**、桌面键盘/折叠屏 | ✅ 强烈建议（核心） |
| `jetpack-compose/jetpack-compose-performance` | 重组/稳定性/惰性列表/图形性能 7 类审计 | ✅ 建议 |
| `testing/testing-setup` | 测试策略：**KMP 选 Koin**、Room 内存库 instrumented、9 尺寸截图 | ✅ 建议 |
| `performance/r8-analyzer` | R8 keep 规则分析，要求 AGP≥9.3（本项目 9.3.1），任务 `analyzeReleaseR8Config` | 🟡 打包阶段 |
| `performance/anr-audit-and-fix` | ANR 审计 | 🟡 稳定期 |
| `system/edge-to-edge` | targetSdk 37 全屏适配 | 🟡 建议 |
| `security/android-permissions-security`、`android-intent-security` | 权限 / Intent·深链安全 | 🟡 按需 |
| `build-system/agp/agp-9-upgrade` | 已迁移完成 | ⚪ 仅参考 |
| `media/media3-cast-integration` | Cast；本项目用 MediaMP | ⚪ 跳过 |
| `system/glance-*`、`jetpack-compose/migration/migrate-xml-views-to-jetpack-compose`、`jetpack-compose/ink` | 无对应场景 | ⚪ 跳过 |

### Kotlin/kotlin-agent-skills（JetBrains/Kotlin 官方，1.17k★）—— 整体偏“迁移/工具链 + 后端”

| 技能 | 结论 |
| --- | --- |
| `kotlin-native-swift-export-migration` | 🟡 iOS 互操作参考 / 将来转 Swift Export 用（Kotlin 2.5.x 验证，含 Kotlin↔Swift 映射、gradle-xcode、known-issues）；现用 ObjC 导出，不常驻 |
| `kotlin-tooling-immutable-collections-0-5-x-migration` | 🟡 采用 `kotlinx.collections.immutable` 0.5.x 时用 |
| `kotlin-tooling-native-build-performance` | 🟡 iOS `Shared.framework` 构建提速时用 |
| `kotlin-tooling-agp9-migration` | ⚪ 已迁移，仅取 references 作文档 |
| `kotlin-tooling-kotlin-toolchain` / `-plugin` / `-plugin-authoring` / `-gradle-to-toolchain-*` | ⚪ 低优先（已用 foojay + JDK21） |
| `kotlin-tooling-cocoapods-spm-migration` | ⚪ 跳过（直连 framework，无 CocoaPods） |
| `kotlin-tooling-java-to-kotlin`、`kotlin-backend-jpa-entity-mapping` | ⚪ 跳过（无 Java、非后端） |

### KMP 兼容性提醒（重要）
`android/skills` 的 `navigation-3`、`adaptive` 以 Android/Jetpack 表述：
- **可迁移**：Nav3 核心 API（`NavKey`/`NavDisplay`/`entryProvider`/`SceneStrategy`）在 CMP 同一套（`org.jetbrains.androidx.navigation3`），`modular-koin.md` 直接可用。
- **需改造**：`NavigationSuiteScaffold`、`androidx.compose.material3.adaptive:adaptive-navigation3`、`ExoPlayer`、`LocalContext`/`Activity` 为 Android 专属；进 `shared/commonMain` 需替换（播放进度用 MediaMP，非 ExoPlayer；adaptive 具体库先确认 CMP 是否提供），Android 专属逻辑放 `androidMain`。
- `testing-setup` 天生支持 KMP（Koin + Room 内存库），契合度高。

### 官方来源“该装清单”
- **常驻（P0）**：`navigation-3`、`adaptive`、`jetpack-compose-performance`、`testing-setup`、`kmp-libraries-expert`（+ `edge-to-edge`）
- **按需/参考（不常驻）**：`r8-analyzer`、`anr-audit-and-fix`、`permissions/intent-security`；Kotlin 侧 `swift-export-migration`、`immutable-collections-0-5-x-migration`、`native-build-performance`；`agp9-migration` references
- **跳过**：`media3-cast`、`glance-*`、`xml→compose`、`cocoapods-spm`、`java-to-kotlin`、`backend-jpa`

---

## 2. 社区热门 Skills（按与本项目的匹配度排序）

| ★ | 仓库 | 覆盖重点 | 与本项目匹配点 | 注意 |
| --- | --- | --- | --- | --- |
| **308** | [Meet-Miyani/compose-skill](https://github.com/Meet-Miyani/compose-skill)（Compose Kit） | 7 个技能：`compose`(入口决策树) + architecture / feature / ui / data / project / platform | **匹配度最高**：明确的 **MVI on BaseViewModel + Koin + Navigation 3 + Ktor + Room + DataStore + Paging3 + Coil** 全家桶；渐进式加载（~1.3k token 入口）；有 **7 模型 A/B 盲测**与人效证据 | 其“house style”正是 Koin 版，与本项目一致；安装需 7 个一起装（相互引用） |
| **610** | [aldefy/compose-skill](https://github.com/aldefy/compose-skill) | 35 篇参考，含 **Compose Multiplatform、Nav 2→Nav 3 迁移、adaptive layouts、Material 3 motion、Media3、崩溃模式**，附 androidx 源码佐证 | 深度 Compose/CMP 参考库，Nav3、自适应、Material3 都能对上；社区 star 最高之一 | 偏“知识参考”，非固定 house style，需自行取舍 |
| **148** | [Drjacky/claude-android-ninja](https://github.com/Drjacky/claude-android-ninja) | Kotlin + Compose、**模块化架构、Navigation3、Gradle 约定、依赖管理、测试** | 模块化 + Nav3 + Gradle 约定贴合；KMP 语境 | 默认 **Hilt**，本项目用 Koin，需替换 DI 部分 |
| **99** | [mmiani/kotlin-kmp-claude-agent-skills](https://github.com/mmiani/kotlin-kmp-claude-agent-skills) | 15 个 KMP 技能：architecture-review、code-review、modularization、state-management、adaptive、navigation、data-layer、testing、gradle 治理、bugfix、refactor-safety | **DI/DB 中立**（不绑定 Koin/Hilt/Room 版本），以官方 Android/KMP/Gradle 指南为基准；**最适合架构评审 / Code Review / 模块化治理** | 偏“评审/规范”，偏生成实现较少 |
| **5** | [rinkuniks/android-claude-skill](https://github.com/rinkuniks/android-claude-skill) | NowInAndroid 架构 + **10 维代码审计 & 重构工作流** | 存量代码审计、逐步消除技术债 | star 少，作为审计补充 |
| — | [maxrave-dev footgun 系列](https://composables.com/skills)（Footgun Scan / KMP Architecture Footguns / Remote API Footguns） | 扫 KMP 结构陷阱、expect/actual、Koin/ViewModel 作用域、Ktor/解析/重试/下载 | 提交前自检、Review 时定位陷阱 | 上架于 composables.com 目录，按需取 |
| **0** | [naufalprakoso/Compose-Circuit-Skills](https://github.com/naufalprakoso/Compose-Circuit-Skills) | KMP / CMP / Slack **Circuit** | 通用 KMP 部分可参考 | 强绑定 Circuit 框架，本项目无 Circuit 依赖，**低优先** |

> 选型建议：社区技能优先“可读原文、DI 与导航框架与本项目一致”。**默认 Hilt / Nav2 / Room2 的技能需要人工改造成 Koin / Nav3 / Room3。**

### 2.1 社区补充：`iammohdzaki/kmp-skills`（KMP 专用 monorepo，5★）
一个 KMP 专用技能集合，含 `create-project/kmp-mvi-setup`（交互式 MVI 脚手架，问 DI/网络/序列化/导航/存储后按需加载）、`kmp-project-structure`（AGP 9.0+ 项目结构）、`kmp-versions`（防版本幻觉）、`design-system/material3`（见 2.5）。MVI 脚手架与版本治理思路与本项目一致，值得参考；星少、更新至 2026-07，用前读原文。

## 2.5 MD3 / MD3E 设计 Skills（本项目用 Material 3 Expressive，重点看这里）

| ★ | 仓库 | 类型 | 覆盖 | 推荐/注意 |
| --- | --- | --- | --- | --- |
| **1662** | [hamen/material-3-skill](https://github.com/hamen/material-3-skill) | **Compose 实现型（MD3）** | `MaterialTheme`+30+ 组件、adaptive、动态色、M3 Expressive 平台矩阵、无障碍；已跟进 Google I/O 2026（Expressive layout/scaffold、8dp 间距、expressive lists/menus/search、Compose-first） | **社区最热门最全，维护活跃**；Compose-first，CMP 的 material3 API 基本同源可用 |
| **486** | [skydashnet/material-design-3-ui-skill](https://github.com/skydashnet/material-design-3-ui-skill) | **设计 + 评审型** | 语义 design tokens、`color-system`/`typography`/`shape-and-elevation`/`motion`/`adaptive-design`/**`m3-expressive`**/`anti-patterns`/`component-selection` 等 references | 平台无关的“设计系统+审计”最佳，适合做设计规范与 Review |
| **14** | [dinoy-raj/material-3-expressive-skill](https://github.com/dinoy-raj/material-3-expressive-skill) | **M3E 设计系统 + Compose 主题** | tokens(JSON/CSS)、**25 形状库+shape morphing**、motion+haptics、10 屏 pattern、评审 checklist；附 `android/ExpressiveTheme.kt`/`ExpressiveMotion.kt`/`ExpressiveComponents.kt` | **M3E 最具体、可直接落地**（2026-11 更新）；含 Compose 主题文件 |
| **5** | [iammohdzaki/kmp-skills](https://github.com/iammohdzaki/kmp-skills) → `design-system/material3` | **CMP 实现 + 审计** | 由 hamen 改编，**剥离 web/Flutter、纯 CMP API**，加 **12 类 A–F 合规审计** | 与本项目 **CMP 最贴合**；星少、略旧（2026-07），用前核对 API |
| **5** | [sanikantv/m3-expressive-skill](https://github.com/sanikantv/m3-expressive-skill) | M3E Compose 代码 | 保证能编译，校验于 material3 1.5.0-beta02 | 近期（2026-12）、代码生成向 |
| 0 | [300Ech/android-m3-expressive-review](https://github.com/300Ech/android-m3-expressive-review) | 评审型 | 按 Android UI 指南 + M3E 评审 Compose 屏，尊重自有设计系统（per-project map） | 审计补充 |
| 0 | [ShlomyShLev/codex-md3-expressive](https://github.com/ShlomyShLev/codex-md3-expressive) | Codex 工具 + MCP | design tokens/typography/lint/对比度检查 | 需 Codex + MCP |

**MD3/M3E 推荐组合**
- **P0（互补双子）**：`hamen/material-3-skill`（实现）+ `skydashnet/material-design-3-ui-skill`（设计+审计）——两者社区头部、覆盖实现与规范两端。
- **P1（Expressive 专补）**：`dinoy-raj/material-3-expressive-skill`——补 M3E tokens / 25 形状 / spring 动效 / Compose 主题，正对 `MaterialExpressiveTheme`。
- **CMP 原生 + A–F 审计**：`iammohdzaki/kmp-skills` 的 `material3-design-system`。
- **提醒**：hamen/skydashnet 以 Jetpack Compose/平台表述；CMP 的 material3 API 与 Android 基本同源，但 `androidx...adaptive`、`LocalContext/Activity` 等 Android 专属需放 `androidMain` 或换 CMP 对应物。本项目已有 `MaterialExpressiveTheme`，这些技能主要补“设计规范 + 审计 + M3E 组件配方”，不是换主题。

## 2.6 专门面向 KMP / CMP 的 Skills（专项清单）

> 已装：`compose` 套件（CMP 专用，7 个）、`material-3`、`material-design-3-ui`。以下为其余“专为 KMP/CMP”的社区库。

### 社区 · 通用 KMP/CMP（按热度/契合度）

| ★ | 仓库 | 专用点 | 覆盖 / 与本项目契合 | 注意 |
| --- | --- | --- | --- | --- |
| **3221** | [maxrave-dev/kotlin-footguns](https://github.com/maxrave-dev/kotlin-footguns) | **Kotlin + CMP + Desktop-JVM 的“坑”库** | 10 个 area skill + 扫描器，228 个 trap，来自生产级 CMP 音乐 App(SimpMusic)。含 `kmp-architecture-footguns`、`compose-screens/visuals-footguns`、`data-layer-footguns`、`remote-api-footguns`、`state-and-background-footguns`、**`media-playback-footguns`**、`desktop-and-build-footguns`、`webview-footguns`、`footgun-scan` | **最热门、最贴合**（媒体/后台/数据/桌面全都命中本项目）；“坑清单”式，适合 Review 与提交前自检 |
| **99** | [mmiani/kotlin-kmp-claude-agent-skills](https://github.com/mmiani/kotlin-kmp-claude-agent-skills) | KMP 架构/评审 | architecture-review、code-review、modularization、state-management、adaptive、navigation、data-layer、testing、gradle、bugfix、refactor | DI/DB 中立，做 KMP 评审/规范首选 |
| **18** | [Kushpawan/kmp-mobile-skills](https://github.com/Kushpawan/kmp-mobile-skills) | **KMP Android+iOS 任务集** | 39 个：`kmp-koin-di`、`kmp-room-database`、`kmp-data-layer`、`kmp-expect-actual`、`compose-multiplatform-navigation/screen/localization/ui-testing`、`kmp-xcframework-distribution`、`kmp-swiftui-interop`、`kmp-build-failure-triage`、`kmp-screenshot-testing`、`mobile-feature-implement/plan` 等 | **任务覆盖最全、最贴本项目**（Koin/Room/Ktor/Nav3/Shared.framework 全对上）；星不高，装前抽读 |
| **16** | [TalissonVitorino/kmp-ios-skills](https://github.com/TalissonVitorino/kmp-ios-skills) | KMP + iOS 超全集 | 108 个：`android/*`（compose-adaptive、m3-expressive、koin-patterns、room-patterns、ktor-patterns…）、`cross-platform/*`（mvi-architecture、navigation、offline-first、pagination…）、`ios/*`（大量 iOS 原生框架） | 覆盖面最大，但含大量 iOS 原生 framework，需**挑选**；部分与已装重叠 |
| **7** | [ronjunevaldoz/kmp-agent-skills](https://github.com/ronjunevaldoz/kmp-agent-skills) | KMP+CMP 细分技能 | `kmp-compose-adaptive-layout/design-system/state-hoisting`、`kmp-koin`、`kmp-room`、`kmp-navigation`、`kmp-expect-actual`、`kmp-feature-scaffold`、`kmp-expert` 等 | 细分齐全、体量大，按需取 |
| 7 | [wh173d3v11/kotlin-compose-multiplatform-skill](https://github.com/wh173d3v11/kotlin-compose-multiplatform-skill) | 单包 CMP 工程规范 | 一份便携 KMP+CMP 工程指南 | 轻量、入门用 |
| 7 | [firdaus1453/kmp-skill](https://github.com/firdaus1453/kmp-skill) | KMP/CMP 项目模板 | 生产级 KMP+CMP 脚手架模板 | 偏脚手架，非日常 coding |
| 5 | [SOSMex/kmp-spec-driven-skills](https://github.com/SOSMex/kmp-spec-driven-skills) | spec-driven KMP | 规格驱动设计 + 跨平台真实验证 | 方法论型 |
| 5 | [Aks-4125/kmp-glassmorphism-skill](https://github.com/Aks-4125/kmp-glassmorphism-skill) | CMP 玻璃拟态设计 | KMP/CMP glassmorphism 设计系统 | 特定视觉风格 |
| 5 | [iammohdzaki/kmp-skills](https://github.com/iammohdzaki/kmp-skills) | KMP monorepo | `kmp-mvi-setup`、`kmp-project-structure`(AGP9+)、`kmp-versions`、`material3`(CMP 审计) | 星少略旧 |

### 官方 · KMP 工具链（Kotlin/kotlin-agent-skills，1.17k★）
非“日常写码”型，但属官方 KMP 专项：`kotlin-tooling-agp9-migration`（已迁移，留 references）、`kotlin-native-swift-export-migration`（iOS Swift Export，Kotlin 2.5.x）、`kotlin-tooling-native-build-performance`（Native 构建提速）、`kotlin-tooling-immutable-collections-0-5-x-migration`、`kotlin-tooling-cocoapods-spm-migration`。另 JetBrains/skills 收录 `compose-ui-test-server`（Compose 测试服务器）。

### 针对本项目的 KMP/CMP 推荐子集
- **P0**：`maxrave-dev/kotlin-footguns`（全量 10+scanner，坑清单式审计，媒体/后台/桌面/数据全覆盖）
- **P0**：`Kushpawan/kmp-mobile-skills`（KMP Android+iOS 任务集，Koin/Room/Ktor/Nav3/xcframework 全对味；可全装或选装）
- **P1**：`mmiani/kotlin-kmp-claude-agent-skills`（KMP 架构/评审，DI 中立）
- **按需**：`TalissonVitorino/kmp-ios-skills`（挑 android/cross-platform 子集）、`ronjunevaldoz/kmp-agent-skills`（挑细分）
- 提醒：这些多为新库/低星，与已装 `compose` 套件有重叠（architecture/feature/ui/data），采用时避免同一主题双份 guidance 冲突；先读 `SKILL.md` 再定。

> **安装与精简记录（2026-12-12）**：先装 `maxrave-dev/kotlin-footguns`(11) + `Kushpawan/kmp-mobile-skills`(39)，合计 65；因“过度审计”已精简为 **16 个核心技能**，其余 49 个（footguns 审计层、多数 Kushpawan 任务技能、edge-to-edge、material-design-3-ui 等）移至 `E:\mrds\.skills-parked\`（不删除、可移回恢复）。精简后的分层与路由见 `AGENTS.md`「技能分层与路由（精简集）」。

---

## 3. 推荐组合与优先级

> ⚠️ **关于“迁移类”技能（重要更正）**：`kotlin-tooling-agp9-migration`、`android/skills` 的 `agp-9-upgrade` 属于**一次性迁移指南**。经核对，本项目**已经是 AGP9 迁移完成态**（`:shared`、`:core:database`、`:core:parser` 均用 `com.android.kotlin.multiplatform.library`；已拆分 `androidApp`/`desktopApp`/`iosApp`；无 `org.jetbrains.kotlin.android`；已用 `kotlin { compilerOptions }` 新写法；KSP 2.3.15≥2.3.4；gradle.properties 无 legacy workaround）。因此：
> - **不把迁移流程当常驻技能**（触发条件“升级 AGP / KMP+AGP 构建失败”在稳态几乎不触发，加载只占上下文）。
> - 只把它附带的 `references/`（KNOWN-ISSUES、PLUGIN-COMPATIBILITY、VERSION-MATRIX、DSL-REFERENCE、gradle 默认值变更表）**当人类文档留在仓库**或**遇构建报错时临时 on-demand 载入**。
> - 已知会咬人的点：`shared` 现为 `kotlin { android {} }` 空块，**将来用 Compose Multiplatform 资源（`Res.*`）需补 `androidResources { enable = true }`，否则触发 CMP-9547 崩溃**。

**P0 — 稳态每天都在触发，先装**
- `Meet-Miyani/compose-skill`（**MVI + Koin + Nav3 + Ktor + Room** 与项目几乎一一对应，作为日常实现主力）。
- `JetBrains/klibs-io` 的 **`kmp-libraries-expert`**（依赖版本 / Maven 坐标 / target 支持核验，走 klibs.io MCP）。

**P0′ — 仅作参考，不常驻**
- `Kotlin/kotlin-agent-skills` 的 `kotlin-tooling-agp9-migration`、`android/skills` 的 `agp-9-upgrade`：**留 references 文档 / 按需载入**即可，迁移动作本项目已完成。

**P1 — 补深度与评审**
- `aldefy/compose-skill`（Compose/CMP 深度参考：Nav3、自适应、Material3 motion）。
- `mmiani/kotlin-kmp-claude-agent-skills`（**架构评审 / Code Review / 模块化治理**，DI 中立）。

**P2 — 工程化与文档**
- `JetBrains/skills`：`debugging-code`、`refactoring-code`、`gradle-kotlin-dsl-doctor`、`dependency-conflict-resolver`、`compose-ui-test-server`（配合本项目 Power-Assert 快照测试）。
- `anthropics/skills`：`docx/pdf/pptx/xlsx`（架构/评审文档）、`mcp-builder`（自建 MCP 时）。

---

## 4. 落地方式（落到本仓库 `.agent/skills`）

本仓库约定：源文件放 `.agent/skills/<技能名>/SKILL.md`，`.agents/skills` 与 `.claude/skills` 已软链到它（见 `AGENTS.md`）。可选安装路径：

```bash
# 1) 官方 Kotlin 技能（迁移类仅取 references 作文档；kotlinlang MCP 另配）
#    agp9-migration 本项目已迁移完成，不常驻
npx skills add Kotlin/kotlin-agent-skills   # 只需参考时手动取 skills/kotlin-tooling-agp9-migration/references/

# 2) 官方 Android 技能（稳态有用的如 edge-to-edge；agp-9-upgrade 仅参考）
android skills add edge-to-edge --project=.

# 3) 社区 Compose Kit（7 个技能）
npx skills add Meet-Miyani/compose-skill --skill '*' -a claude-code

# 4) 手动法（任一仓库）：把目标技能目录拷入 .agent/skills/
# git clone --depth 1 <repo> /tmp/x && cp -r /tmp/x/<skill> .agent/skills/
```

> 由于本项目发现入口是 `.agent/skills`，`npx skills`/`claude plugin` 默认写入 `.claude/skills`（软链目标一致，可直接用）；或手动拷入 `.agent/skills`。

---

## 5. 风险与核对清单

- **版本/框架错配**：Room 3、Navigation 3、AGP 9 都很新，**大量社区技能仍假设 Room 2 / Nav 2 / AGP 8 / Hilt**。采用前先读 `SKILL.md`，确认 DI=Koin、导航=Nav3、DB=Room3。
- **官方定位差异**：`android/skills` 明确“只做 LLM 不擅长的流程型任务（AGP 升级、R8、权限、edge-to-edge、Glance 等）”，不覆盖 Compose 基础写法——基础 UI 仍靠 CMP 官方文档 + 社区技能。
- **第三方质量参差**：优先选带测评/CI/安全扫描的仓库（Meet-Miyani 有 A/B 数据，JetBrains/skills 有 skill-scanner）。
- **安全**：技能含脚本时先审阅（尤其带 `scripts/` 的执行型技能），`JetBrains/skills` 已含 Cisco skill-scanner 结果，可作为可信来源之一。

---

## 6. 下一步（待确认）

建议先落 P0：`Meet-Miyani/compose-skill` + `kmp-libraries-expert`，并在 `AGENTS.md` 增加一行路由（Compose/CMP 工作先加载 compose 入口）。迁移类（`kotlin-tooling-agp9-migration`、`agp-9-upgrade`）只把 `references/` 存成文档、不常驻。确认后即可拉取并写入 `.agent/skills/`。
