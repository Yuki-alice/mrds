# 开发与交接文档（M3 Expressive 设计打磨 · Step 1 完成）

最后更新：2026-12-26 · 分支：`main`（远端 `origin` = `https://github.com/Yuki-alice/mrds.git`）

> 本文档交接「前端设计打磨」阶段进度、本机已装工具/技能、已验证的 CMP API 事实、尚未实施的 Step 2/Step 3 范围，以及可复现的验证方法。当前行为规格仍以 [DESIGN_SPEC.md](DESIGN_SPEC.md) 与源码为准。
>
> **2026-12-26 后续修订**：按用户要求，宽屏评论已改回原行为（打开评论收起左侧列表，正文与 438dp 评论栏并排）。第 5 节的 Side Sheet 描述与第 7 节默认 1 已过时，以 DESIGN_SPEC 与源码为准。
>
> **2026-12-26 Step 2 已完成**：首页收口落地记录见 §9；§7 的 Step 2 待办已全部处理。

---

## 1. 本次推送包含的 4 个主题提交

| 顺序 | 提交主题 | 包含文件范围 | 来源说明 |
| --- | --- | --- | --- |
| 1 | `fix(media): ...` | `ArticleImageLoader` / `ArticleMediaOrigins` / `MediaOriginPolicy.kt`（新） / `MediaStore` / `VideoPlaybackConnection` / `ArticleDownloadStore` / `JvmMediaDownloadEngine` / `MediaRuntimePrewarm.jvm.kt`、媒体重定向与策略单测、`ARCHITECTURE.md` / `CORE_VALIDATION.md` | 会话早先已验证的图片/视频加载与来源策略修复，完整保留 |
| 2 | `chore(skills): ...` | `.agent/skills/` 下 `android-cli`、`anr-audit-and-fix`、`navigation-event`、`play-policy-insights` 4 个新目录 + `adaptive` 官方同步更新 + `AGENTS.md` | 按用户要求安装官方 Android CLI 技能 |
| 3 | `feat(feed): ...` | `strings.xml`、`FeedHeader.kt`、`FeedLayout.kt`、`FeedScreen.kt`、`FeedPost.kt`（新）、`DesignMatrixTest.kt`、`FeedInlineErrorUiTest.kt` | **会话开始前用户已在工作区写的未提交首页改动**（FilterChip 频道行 + 统一 `FeedPost` 雏形 + 对应测试调整）。原样单独成提交保存基线，Step 2 在此基础上增量演进，**不要回退** |
| 4 | `feat(ui): ...` | `WindowLayout.kt`、`AppNavigation.kt`、`DetailNavigationPolicy.kt`、`DetailRoute.kt`、`DetailScreen.kt`、`DESIGN_SPEC.md`、`DesignShotFixtures.kt`、`DetailNavigationPolicyTest.kt`、`WindowLayoutAndNavChromeTest.kt`（新）、`docs/HANDOFF.md`（新）、`docs/README.md` | 已批准的 M3 Expressive 重构方案 **Step 1**（默认选项） |

工作区在该提交序列后应为干净状态（无未提交源码/未跟踪源文件）。`docs/screenshots/` 旧基线截图**刻意未覆盖**（仓库规定发布截图需维护者确认），最新预览由测试生成到 `shared/build/design-shots/`（构建产物不入库）。

---

## 2. 本机新增工具与 Agent Skills

### 2.1 Android CLI

- 版本：`1.1.17205650`。
- 可执行文件：`%USERPROFILE%\AppData\AndroidCLI\android.exe`（已加入 Windows 用户 `Path`；新开的终端可直接用 `android`）。
- SDK 参数：本机若环境未自动识别，命令后加 `--sdk="D:\DevCache\Android\Sdk"`；建议附加 `--no-metrics` 关闭用量上报。
- 已验证可用：`android.exe --no-metrics --sdk="D:\DevCache\Android\Sdk" skills list`、`skills add`、`init`。
- **受网络影响的命令（已实测报错，非代码问题）**：`android analyze <APK>` 需先下载约 76.4MB optimization pack，`android docs search` 需下载 `https://dl.google.com/dac/dac_kb.zip`，两者在下载阶段遭遇连接中断 / SSL handshake terminated。后续网络条件允许重试即可。
- Compose `@Preview` 渲染：`run-and-see.md` 已注明 KMP `shared` 模块的 preview 不被 `android preview` 支持；本项目可视验证统一走 `ImageComposeScene` 离屏截图测试（见第 6 节）。

### 2.2 Agent Skills（`.agent/skills/`，共 20 个活跃目录）

- 发现入口：`.agents/skills`（Codex/Antigravity/DSH）与 `.claude/skills`（Claude Code）均为指向 `.agent/skills` 的 junction，编辑技能只改 `.agent/skills` 源目录。
- 原有 16 个技能中：`adaptive` 已通过官方 CLI 更新到最新，`jetpack-compose-performance` 核对本就已是最新；其余 14 个原样保留。归档技能仍在 `.skills-parked/`。
- 新装 4 个目录：`android-cli`、`play-policy-insights`、`anr-audit-and-fix`、`navigation-event`。
- 后续用官方 CLI 增删/更新技能的标准方式（在项目根目录执行）：
  - 注意：`--agent` 的有效值是 **`common`**（不是 `claude`），或 `--agent=claude-code,codex`。
  - 安装进暂存目录再拷贝可避免覆盖现有 `.agent/skills`：例如指定 `--project="F:\Temp\skill-staging"` 安装后从 `.agents/skills/<name>` 复制到 `.agent/skills/<name>`；若直接对 `--project=E:\mrds --agent=common` 执行，会写入 `.agents/skills`（因 junction 落回 `.agent/skills`），同名技能会被官方版直接覆盖，更新前先确认 git diff。
  - `AGENTS.md` 已记录路由优先级与规则 4：`compose` 为代码形态主权威；`adaptive` 为 Android 通用指南，其中 `NavigationSuiteScaffold` 等在 CMP 1.3.0 不存在的组件不强行套用，保留项目自研 `AdaptiveNavShell`。

---

## 3. 已完成的资料调研（已全文读取，附原文链接）

### 3.1 M3 官方博客与组件/布局规范

- 博客：
  - [Material 2026 Wrapped](https://m3.material.io/blog/2026-wrapped)（2026-12-17）：FilterChip 未选 12dp 圆角→选中全圆形变；Filter/Input Chip 之外的 Assist/Suggestion Chip 用 XS 按钮替代；Compose Material 3 1.5.0 / Compose 1.13 线转正 M3E API；Nav3 并入 Material adaptive；提到 Design for desktop 新指南。
  - [What's new at Google I/O 2026](https://m3.material.io/blog/whats-new-at-io26)：Expressive layout scaffold（bars / rails / panes / safety region）、8dp 间距系统（`space100 = 8dp`）、expressive lists（segmented 形态、`ListItemShapes` 选中圆角形变、分组用 gaps 替代通栏分割线）、contained 搜索样式。
  - [Building with M3 Expressive](https://m3.material.io/blog/building-with-m3-expressive)、[Motion & MotionScheme](https://m3.material.io/blog/m3-expressive-motion-theming)：spatial 弹簧用于位置/尺寸/形状（可回弹），effects 弹簧用于颜色/透明度（不可过冲），分快/中/慢速。
- 组件与布局页正文（M3 Angular 站点内容由 `https://m3.material.io/_dsm/content/m3/2026-12-17_12-20-16/<exportedCarbonFileId>` 接口取回）：
  - `components/{lists,search,navigation-bar,navigation-rail,app-bars,button-groups,chips,toolbars}` 与 `foundations/layout/{breakpoints,scaffold,canonical-examples,grids-spacing,layout-overview}`、`foundations/desktop`。
  - 对 Mrds 的结论：官方 5 档断点 Compact `<600`、Medium `600–839`、Expanded `840–1199`、Large `1200–1599`、Extra-large `1600+`；**Medium 高密度信息推荐单窗格**；三大 canonical 布局（Feed / List-detail / Supporting pane）一一对应首页、分栏阅读、评论面板；desktop 规范推荐单窗格限宽居中、不拉伸按钮/输入框、桌面优先无遮罩 Side Sheet 而非底部弹层、标签 rail 文案在 2x 字阶完整显示、工具栏一次只强调一个主行动且不混方形按钮；`WideNavigationRail` 取代 baseline `NavigationRail`，`ShortNavigationBar` 取代 baseline `NavigationBar`（官方 chip 的 Assist 替换为 XS 小按钮）。

### 3.2 Android Developers 博客与官方示例项目

- 博客全文：
  - [利用最新 Jetpack Compose 更新，针对各种屏幕构建应用](https://developer.android.com/blog/posts/build-for-every-screen-jetpack-compose-updates)（2026-10）
  - [Jetpack Compose 2026 年 8 月版最新动态](https://developer.android.com/blog/posts/what-s-new-in-the-jetpack-compose-august-26-release)（`DeferredAnimatedContent` 预测性返回两阶段过渡、`SelectionContainer` 可编程选择等；AndroidX 版本号不可直接套到 KMP CMP 坐标，落地前需核验）
  - [通过自适应开发支持 Googlebook 等桌面设备](https://developer.android.com/blog/posts/land-your-apps-on-googlebook-with-adaptive-development)
- 官方示例源码（GitHub raw 已读）：
  - `android/nowinandroid`：`NiaApp.kt`（顶层才显示顶栏、`consumeWindowInsets` 纪律、Nav3 场景策略）、`Navigation.kt`、`NewsFeed.kt`（`StaggeredGridCells.Adaptive(300.dp)` —— **手机长标题不采纳瀑布流**）、`SettingsDialog.kt`（Dialog 最大宽度上限）。
  - `android/compose-samples` JetNews：2026 版 `JetnewsNavDisplay.kt`（`rememberSceneState` + `NavigationBackHandler` + `predictivePopTransitionSpec`）、`PostContent.kt`（克制正文与 28sp 行高）、`PostCards.kt`（标题 `maxLines = 3`、`customActions` 无障碍动作）；Reply：`ReplyApp.kt` 三档导航类型映射。
  - `android/nav3-recipes`：`material/listdetail` 与 `material/supportingpane`（`calculatePaneScaffoldDirective(...).copy(horizontalPartitionSpacerSize = 0.dp)`、`.mainPane()` / `.supportingPane()`）。

---

## 4. 本地核验过的 API 事实（不要在编码时再凭记忆猜）

以下均通过本地 CMP Material3 `1.13.0` jar / sources jar、`material3-adaptive` `1.3.0` 各 desktop jar 的 `javap` 与 Maven Central `.module` 验证：

1. **已在 CMP Material3 1.13.0 中、无需新增依赖**：`WideNavigationRail` / `WideNavigationRailItem` / `ModalWideNavigationRail` / `rememberWideNavigationRailState`；`ShortNavigationBar` / `ShortNavigationBarItem`；`HorizontalFloatingToolbar` / `VerticalFloatingToolbar` 及 `FloatingToolbarDefaults.standardFloatingToolbarColors()` / `vibrantFloatingToolbarColors()` / `exitAlwaysScrollBehavior` / `floatingToolbarVerticalNestedScroll`；`Typography` 的全部 **15 个 `*Emphasized` 槽位**；`ListItemShapes` / `SegmentedListItem`；`FilterChipDefaults.shapes()` / `tonalFilterChipColors()`；`ButtonGroup` / `ToggleButton` / `FilledTonalToggleButton` / `ButtonGroupDefaults.connected*`；`IconButtonDefaults.toggleableShapes(...)`；`LoadingIndicator`。
2. **`WideNavigationRail` 宽度**：官方折叠 token `NavigationRailCollapsedTokens.ContainerWidth` = **96.dp**；`WideNavigationRail` 的内部测量策略在 `constraints.minWidth != 0`（调用方给了显式宽度如 `Modifier.width(82.dp)`）时尊重调用方宽度。本项目 Step 1 显式传 `NavRailWidth = 82.dp` 保持扣轨后 856/1065 阈值不变；若后续改成 96dp，**必须同步** `WindowLayout.contentWidthDp` 扣轨计算、`NavigationChromeUiTest` 和分栏阈值断言。
3. **CMP 1.13 `ShortNavigationBar` 的 Fixed 约束坑（重要，已踩过并修复）**：`Modifier.fillMaxWidth()` 生成的约束在 CMP 中属于 Fixed，`hasBoundedWidth` 返回 false；`EqualWeightContentMeasurePolicy` 因此走「无界宽度」分支，把每个 item 测成整栏宽 400px 并排放在 `x = 0, 400, 800`（只有第 1 个可见）。**修复写法**：给 `ShortNavigationBar` 传 `modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally, unbounded = false)`，使约束变为 `minWidth=0` 的 Bounded，子项即恢复三等分。已有回归测试 `WindowLayoutAndNavChromeTest.compactShortBarDistributesAllThreeItemsInsideWindowAndRailStacksVertically` 守护。
4. **KMP Material3 Adaptive `1.3.0`**：仓库已有 `libs.material3.adaptive`（核心 `adaptive` 工件），但**核心 `adaptive` 不含 `adaptive-layout` / `adaptive-navigation3`**。Maven Central 已确认存在 `org.jetbrains.compose.material3.adaptive:adaptive-navigation3:1.3.0` 稳定包，`.module` 覆盖 `android` / `desktop` / `iosArm64` / `iosSimulatorArm64`，传递 `navigation3-ui:1.1.0`（会被项目 `1.1.1` 覆盖），包含 `ListDetailSceneStrategy`（`listPane` / `detailPane` / `extraPane` / `preferredPaneSize` / `paneAnimation`）与 `SupportingPaneSceneStrategy`。
5. **未发布/签名差异项（不可写进代码）**：
   - `NavigationSuiteScaffold` 在 JetBrains CMP `material3-adaptive:1.3.0` 的已发布工件里**没有该类**（因此保留自研 `AdaptiveNavShell`）。
   - CMP 1.3.0 的 `rememberSupportingPaneSceneStrategy(...)` **没有 Android 示例里的 `backNavigationBehavior` 参数**。
6. `WindowSizeClass`（window-core `1.5.0`）已有 `WIDTH_DP_MEDIUM_LOWER_BOUND` / `WIDTH_DP_EXPANDED_LOWER_BOUND` / `WIDTH_DP_LARGE_LOWER_BOUND` / **`WIDTH_DP_EXTRA_LARGE_LOWER_BOUND`**。

---

## 5. Step 1 已实施内容与关键行为契约

- **五档断点**：`WidthBucket` 含 `EXTRA_LARGE`，`widthBucketFor(widthDp)` 为唯一纯映射入口；`WindowLayout` 与 `DesignShotFixtures.wide` 共用。
- **导航壳**：Compact 默认 `ShortNavigationBar`；Medium+ `WideNavigationRail`（折叠态，82dp 槽位，容器背景由官方默认色提供）；浮悬胶囊偏好保留且选中为 `secondaryContainer`。
- **分栏与评论（2026-12-26 已回退为原行为）**：宽屏打开评论时 `shouldShowFeedDetailSplit` 因 `commentsOpen = true` 收起左侧列表，详情窗格占满内容宽，正文与右侧 438dp 评论栏（`DetailCommentsSideWidth`）并排，中间 `VerticalDivider`；`pendingSplitCollapse` 防止收紧前一帧闪出底部面板。手机（`< 600dp`）仍为 `ModalBottomSheet`（74% 高、`isCompact = true`）。Step 1 的 `commentsPresentationForPane` / `commentsSideSheetWidth` / `CommentsPresentation` 已删除。
- **返回优先级**（纯函数 `resolveDetailBackStep`）：
  - `DetailRoute` 在 `DisposableEffect` 中注册 `DetailCommentsBackCallbacks(closeComments, isCommentsOpen)`，`onDispose` 解绑；`AppNavigation` 持有 `CommentsBackBridge`（普通非 snapshot 字段），在**事件发生时同步读** `viewModel.state.value.commentsOpen`——没有跨层 `mutableState` 镜像，没有同步 `LaunchedEffect` 回写。
  - 手势/硬件 Back 的非对话框评论部分继续由 `CommentsPane` 原有 `PaneBackHandler` 拦截（先退楼中楼 `path` 再关评论）；`ModalBottomSheet` 由 Dialog 自身处理 Back/Esc。
  - `Alt+Left`（`GlobalShortcutAction.NavigateBack`）与 `NavDisplay.onBack` 走 `requestDetailBack()`：先关评论 → 再退 `detailImmersiveFullscreen` → 再 `popSafely(activeBackStack)`。
  - **`Esc`**：只关非对话框侧边评论层并消费事件；绝不做全局页面 Back（保持 `AppShortcutAndTooltipTest` 既有契约）。

---

## 6. 已通过的验证门禁与复现命令

最近完整验证（2026-12-26 本轮收尾重跑）：

```powershell
.\gradlew.bat :shared:compileCommonMainKotlinMetadata :shared:jvmTest :shared:testAndroidHostTest :androidApp:assembleDebug :shared:compileKotlinIosSimulatorArm64
```

结果：`BUILD SUCCESSFUL`；`jvmTest` **182 项 / 0 失败 / 0 错误**（含 55 组 `DesignMatrixTest` 宽度 × fontScale 1.0/1.3/1.6 × 主题矩阵），`testAndroidHostTest` **31 项 / 0 失败**，Android Debug APK 打包与 iOS Simulator Arm64 编译均通过。

如需重新生成本地离屏设计截图（PNG 输出在 `shared/build/design-shots/`）：

```powershell
.\gradlew.bat :shared:jvmTest --tests "com.app.mrds.design.*" --rerun
```

`ImageComposeScene` 在无 `LocalNavigationEventDispatcherOwner` 的离屏环境会自动跳过 `PaneBackHandler`，因此截图测试不会触发真实 ViewModel 返回；返回优先级逻辑用纯函数单测覆盖。

---

## 7. 下一步待办（用户已批准方案与默认选项）

用户原指令为「按默认开始，先做 Step 1」，两个默认取舍均已锁定：
- 默认 1（2026-12-26 已回退）：宽屏评论改回原行为——打开评论收起左侧列表，正文与 438dp 评论栏并排。
- 默认 2：**首页视图切换保留单按钮，升级为 `FilledTonalIconButton` 柔和胶囊**，不改成两段 `ButtonGroup`。

### Step 2：首页收口（下一步，用户回复「继续 Step 2」后开始）

基线：提交 3 已保存用户的 `FeedHeader` / `FeedScreen` / `FeedLayout` / `FeedPost.kt` / `strings.xml` 方向，**只做增量改进，不回退 FilterChip 方向**。

1. `FeedHeader`：
   - 单行合并条件加内容宽门槛（建议 `contentWidthDp >= 1024` 或同等预算），让 700 / 938 中屏自动两行，消除胶囊截断和孤 `∨` 挤压。
   - 「首页」标题用 `MaterialTheme.typography.headlineSmallEmphasized`（本地 1.13 已验证）。
   - 视图切换单按钮改 `FilledTonalIconButton`；全频道入口改带柔和容器边的 `OutlinedIconButton`（保持 48dp 热区与 `contentDescription`）。
   - `FilterChip` 去掉强制 `shape = AppShapeTokens.pill`，改用 `FilterChipDefaults.shapes()` + `tonalFilterChipColors()` 表达官方 12dp→全圆形状形变，选中态可加 `Check` 图标；去掉 `feedBackground` RGB 均值去色偏，遮罩用纯 `surface`。
   - 手机顶栏精简图标数量（刷新主要由下拉刷新承担，宽屏指针场景保留刷新按钮）。
2. 统一条目解剖：
   - 抽共享 `PostFeedItem` 到 `core/ui/component`（不依赖 feature 的 `FeedLayout`；颜色全走 `MaterialTheme.colorScheme` / `ThemeExtras`，禁止 `Color(0x` 与容器 `copy(alpha)`），让 `FeedPost` 薄映射并统一搜索/话题条目。
   - 缩略图固定 **3:2** 比例，不再被 `textHeight` 撑成近方形；meta 复用 `PostListItem` 的 `postMetaAnnotatedString`（带 `·` 分隔，避免多个 Text 连成串；分类文字注意不可点却用 `primary` 的点击误导，可统一 `onSurfaceVariant` 或保留样式慎评）。
   - `HotBadge` 用 `hot.container` / `hot.onContainer` 实心成对色，去掉 `lerp` 与 `alpha` 叠加（保证 90 套色板对比度测试通过）。
   - 列表选中/hover 圆角衬底内缩包住文字、外缘与页头文字左缘对齐；宽屏大图标题从 2 行放宽到 **3 行**；`EXTRA_LARGE` 单栏/列表加最大内容宽限宽居中。
   - Lazy 容器保留 `key` + `contentType`（项目 house rule）。

### Step 3：详情页与工具栏

1. `DetailReadBar`：光学对齐（返回图标视觉左缘与正文 20dp 左缘对齐，compact `contentPadding` 改 `start = 8.dp` 左右）；频道名改 tonal 胶囊按钮（48dp 触控高度）。
2. `DetailHeader`：衬线标题 compact 24sp / `SemiBold` / `letterSpacing = 0.sp`（消除 400dp 下最后一行孤字「步」；不只靠 `LineBreak.Heading`）；meta 行整行 48dp 垂直居中；标签把 `AssistChip` 改为紧凑小号按钮（视觉高约 32dp、触控热区保持 48dp）。
3. 底部工具栏：换官方 `HorizontalFloatingToolbar`（`FloatingToolbarDefaults.standardFloatingToolbarColors()`）替代自绘 `Surface` 胶囊；内部保留下载 `SplitButtonLayout` 作为唯一 `primary` 强主行动，其余开关用 `IconToggleButton` + `toggleableShapes`、选中 `secondaryContainer`。非专注阅读保持工具栏稳定不自动隐藏（DESIGN_SPEC 既有约定）。同时决定 Side Sheet 与工具栏右端的遮挡处理。
4. 完成后更新 `DESIGN_SPEC.md` 相关条款并跑第 6 节全套门禁 + `read_image` 人工逐张检查离屏 PNG。

### 后续可选独立阶段（不在 Step 2/3 混入导航引擎迁移）

- 用 `adaptive-navigation3:1.3.0` 的 `ListDetailSceneStrategy`（配合自定义 `PaneScaffoldDirective` 与 `ListDetailSceneStrategy.preferredPaneSize`）替换自研 `FeedDetailStrategy`，参考 JetNews `rememberSceneState` + `predictivePopTransitionSpec` 补齐预测性返回过渡；前提是先补齐 `pushLinkedDetail` 多详情栈尾与 `openSelectedDetail` 原位替换的语义测试。

---

## 8. 仓库红线提醒（改 UI 时继续遵守）

- 不执行未经许可的 `git commit` / `push`（本次为用户明确指令）；不覆盖用户未提交改动。
- `core/ui`、`core/model` 保持 Koin-free；颜色全用主题角色（禁 feature 内 `Color(0x` 与语义色容器 `copy(alpha)` 叠加）；`UiState` 不存放 `Animatable`/`LazyListState`；Lazy 列表/网格必须带 `key` + `contentType`；新用户可见文案进 `strings.xml`（CMP 资源，禁 MaterialIcons）；insets 消费一次，不重复叠加 `statusBarsPadding()`；详情叶子组件不读 `WindowSizeClass`，按外层传入的 `compact` / pane 宽度排版。

---

## 9. Step 2 完成记录（2026-12-26）

- `FeedLayout.inlineHeader`：扣轨内容宽 `>= FeedHeaderInlineMinContentWidthDp`（1024）才单行合并；700 / 938 中屏回落两行页头（`FeedHeader.inline`）。
- `FeedHeader`：标题 `headlineSmallEmphasized`；视图切换 `FilledTonalIconButton`，全频道入口 `OutlinedIconButton`（48dp 热区与 contentDescription 保持）；`FilterChipDefaults.shapes()` + `tonalFilterChipColors()` + 选中 `Check`；删除 `feedBackground` 均值去色偏，底色与渐变遮罩用纯 `surface`；宽屏保留刷新入口，手机不显示。
- 新 `core/ui/component/PostFeedItem.kt`（`PostFeedItemStyle` 七档）：`FeedPost` 薄映射（`FeedLayout.toPostFeedItemStyle`），SearchScreen / TopicListRoute 改用它。3:2 封面（不再被 textHeight 撑成近方形）、`postMetaAnnotatedString` 单串 `·` meta（分类同 `onSurfaceVariant`）、HOT 用 `hot.container` / `hot.onContainer` 实心成对色（无 lerp/alpha）、列表内缩衬底（WIDE_LIST 8dp、PANE 8+12、PHONE_LIST 8）、宽屏大图标题 3 行、EXTRA_LARGE 超宽限宽居中（1190 / 978）。
- 测试：新增 `FeedStep2LayoutTest` 3 项；`PostListItemAnatomyTest` / `DesignShotsTest` 的 WIDE 标题行数期望更新为 3。
- 门禁：`:shared:compileCommonMainKotlinMetadata :shared:jvmTest :shared:testAndroidHostTest :androidApp:assembleDebug :shared:compileKotlinIosSimulatorArm64` 全过；jvmTest 184/0/0、testAndroidHostTest 31/0/0、DesignMatrix 55/55。
