# 前端组件约定

目标是让页面由「设计系统 → 通用组件 → feature 组件」三层拼装，而不把页面写成一整块。

## 目录

- `shared/.../core/ui/theme/`：颜色、字阶、形状、动效等 token。
- `shared/.../core/ui/component/`：零 feature 依赖的通用组件（状态占位、文章列表项、滚动条等）。
- `shared/.../core/ui/component/media/`：视频播放器与图片查看器（`VideoPlayerBox`、
  `VideoPlayerFullscreen`、`VideoControlBar`、`MediaGalleryViewer`、`VideoPlaybackConnection`）。
- `shared/.../feature/<name>/presentation/`：Route（唯一接触 ViewModel 的地方）、Screen（无状态）、
  以及只属于该 feature 的组件。

## 约定

1. Route 只做 ViewModel 状态接线；Screen 接收 state 和回调；叶子组件只收自己需要的子状态与具体 lambda，
   不接收整份 `UiState` 或 `onAction: (全量 Action) -> Unit`。
2. 一个组件一个 concept。通用组件放 `core/ui/component`，feature 专属组件放 feature 自己的 `components/`；
   feature 之间不互相 import。
3. 新文件、组件、函数名不带产品前缀；历史 `Mrds` 前缀 API 已统一改名为 `AppTheme`、`AppIcons` 等无前缀名。
4. 颜色、字号、形状走 `MaterialTheme` token：`XContainer` 只配 `onXContainer`（不把裸 `primary` 文字放在 `primaryContainer` 上），选中态优先官方默认柔和胶囊（导航栏/分段按钮/Chip 用默认 `secondaryContainer`）或列表实色 `secondaryContainer`+`onSecondaryContainer`（不用 `copy(alpha)`，不用大面积深底 `primaryContainer` 刷列表），FAB/主点缀可用 `tertiaryContainer`，分割线只用 `outlineVariant`、交互描边只用 `outline`。业务自定义语义色只用 `ThemeExtras.semantic` 的 `success` / `warning` / `hot`（4 角色 `CustomColorGroup`）；播放器与图库固定深色用 `MediaColors`。feature 代码不写任何 `Color(0x…)` 裸色值。
5. 卡片/播放器等反复出现的组合做成 slot 或组件，例如 `DetailBlockContent(videoContent = { ... })`。
6. 新增可见组件要有预览样例（`@Preview` 或临时 `ImageComposeScene` 截图）；lazy 列表条目必须带
   key + contentType。
7. Screen 超过 300 行就考虑按 section 拆文件；`DetailScreen` 已拆为
   `DetailHeader` / `DetailBlock` / `DetailActionBars` / `DetailComments` / `DetailVideoPlayer`。

## 验证

`./gradlew :shared:compileCommonMainKotlinMetadata :shared:jvmTest :shared:testAndroidHostTest :androidApp:assembleDebug`
