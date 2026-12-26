# MRDS · MD3E 主题色彩设计说明（最终版）

本文记录当前已落地的主题色彩方案与实现结构。设计参考了官方 [Reply（compose-samples）](https://github.com/android/compose-samples/tree/main/Reply) 和社区 [animeko](https://github.com/open-ani/animeko) 的同板色板生成与柔和选中态做法，同时保留项目自己的 **Material 3 Expressive** 组件与动效底座，用 **6 个归一化种子 × 5 种调色板** 提升色彩活力。

---

## 1. 核心原则

1. **单一 HCT 引擎整套生成**：在 `commonMain` 运行时通过 `com.materialkolor:material-color-utilities:6.1.0`（`SPEC_2021`、标准对比度 `0.0`）为当前（主题色 × 调色板）构造单个 `DynamicScheme`，映射为完整的 **48 个 `ColorScheme` 角色**（含全部 12 个 `*Fixed` 角色）。不在业务层或 `.copy()` 补丁链里拼贴不同色温的 hex。
2. **画布与容器同 Neutral 板，天然柔白**：浅色默认直接使用当前方案的 `surface`（Neutral 板 Tone 98 柔白）作为阅读画布，所有 `surfaceContainer*` 取自同一个 Neutral 板，保证画布和导航/容器色温一致。AMOLED 开启时仅将 `surface`/`background`/`surfaceDim`/`surfaceContainerLowest` 置为 `#000000`，其余暗容器沿用同板暗色阶梯自然抬升。
3. **固定标准对比度，不做三档开关**：所有调色板固定 `contrastLevel = 0.0`，不为用户暴露多档对比度偏好；通过单元测试保证全部合法文本配对 ≥4.5:1。
4. **柔和选中 + 三色分工（去大色块刷墙）**：
   - 导航栏 / 侧栏 / `SegmentedButton` / `FilterChip` 使用官方默认 `secondaryContainer` 柔和胶囊与默认文字色，不覆写为实色深底。
   - 列表 / 目录选中使用实色 `secondaryContainer` + `onSecondaryContainer`（禁止容器色 `copy(alpha)` 叠底）。
   - `primary` 负责主按钮、进度、Tab 指示条、关键链接与激活图标；`tertiaryContainer` 负责撞色点缀（如返回顶部小 FAB）。
   - 详情封面取色保持局部作用域：只包裹阅读顶栏与浮动工具栏，不污染正文纸面与正文链接。

## 2. 主题色种子（归一化 HCT）

种子不直接使用手工 hex 的 HCT，而是固定色度 `40`、明度 `40`，按色相角构造 `Hct.from(hue, 40, 40)`，确保各主题色明度与纯度一致、无脏灰/芥末偏色：

| 枚举 `ThemeAccent` | 名称 | 色相角 `hue` | 归一化种子 Hex（约） |
|---|---|---|---|
| `GREEN`（默认） | 松绿 | 168° | `#016C4E` |
| `BLUE` | 海蓝 | 245° | `#1B6391` |
| `CLAY` | 陶土 | 45° | `#914B25` |
| `ROSE` | 茜粉 | 8° | `#924656` |
| `AMBER` | 琥珀 | 82° | `#7C5800` |
| `VIOLET` | 藤紫 | 295° | `#615597` |

> 精确值由 [BrandColorSchemes.kt](../../shared/src/commonMain/kotlin/com/app/mrds/core/ui/theme/BrandColorSchemes.kt) 中的 `ThemeAccent.hue` 与 `seedColor` 计算。

## 3. 五种调色板（`PaletteStyle`）

| 枚举 `PaletteStyle` | 名称 | MCU 实现 | 特点 |
|---|---|---|---|
| `TONAL_SPOT`（默认） | 柔彩 | `SchemeTonalSpot` | 经典 M3 平衡，主色忠于种子色相，柔 pastel 容器 |
| `VIBRANT` | 鲜明 | `SchemeVibrant` | 主色高彩鲜亮（电光紫、正玫红等）；带浅色容器彩度护栏（chroma > 36 时收至 34、tone 90）防荧光绿容器 |
| `RAINBOW` | 净白 | `SchemeRainbow` | 画布为中性柔白 `#F9F9F9`，主色鲜亮不偏色相 |
| `NEUTRAL` | 雾彩 | `SchemeNeutral` | 低饱和灰雾调，纸感柔白画布，最克制 |
| `EXPRESSIVE` | 撞色 | `SchemeExpressive` | Material You 官方对比撞色风格：主色色相主动旋转偏移，容器仍为浅 pastel；设置卡明示「主色对比偏移」 |

固定 `MaterialExpressiveTheme` + `MotionScheme.expressive()`；换主题时全 48 角色以 300ms `tween` 平滑过渡（见 [AppTheme.kt](../../shared/src/commonMain/kotlin/com/app/mrds/core/ui/theme/AppTheme.kt)）。

## 4. 持久化与向后兼容

- `ThemeAccent` 按枚举 `name` 持久化（原有 3 项名称未变，新增 `ROSE / AMBER / VIOLET`）。
- `AppPreferencesDto` 以 JSON 字符串存于 `app_settings` 键值表（`ignoreUnknownKeys = true`）。新增 `paletteStyle` 缺省回退 `TONAL_SPOT`；早期实验期的 `"CONTENT"` 或未知字符串也自动回退 `TONAL_SPOT`。
- 已废弃并移除早期的 `warmPaperSurface` 全局暖米色覆盖：旧版写入 JSON 的 `"warmPaperSurface": true` 会被 `ignoreUnknownKeys` 忽略，下次写入偏好时自动清理，不会把暖米底强套在冷色主题上。

## 5. 依赖说明

- 坐标：`com.materialkolor:material-color-utilities:6.1.0`（klibs.io 最新稳定版：[klibs.io/package/com.materialkolor/material-color-utilities](https://klibs.io/package/com.materialkolor/material-color-utilities)），target 覆盖 `androidJvm`、`jvm`、`iosArm64`、`iosSimulatorArm64`。
- 未采用 `material-kolor` 封装函数的原因：其 `toColorScheme` 只映射 33 个角色，遗漏全部 12 个 `*Fixed` 角色，且其版本绑定 Compose Material3 `1.7.3`（项目使用 CMP Material3 `1.13.0`）。直接使用底层色彩引擎并自行映射 48 个角色最干净可控。

## 6. 验证与真实渲染截图

自动化验证结果：
- `:shared:compileCommonMainKotlinMetadata`、`:shared:jvmTest`（170 项）、`:shared:testAndroidHostTest`（31 项）、`:androidApp:assembleDebug`、`:shared:compileKotlinIosSimulatorArm64` 全部通过。
- `AppThemeTokensTest` 覆盖 6 主题色 × 5 调色板 × 3 表面模式（Natural 浅色 / 标准深色 / AMOLED）共 90 套色板的全部文本与 Fixed 配对对比度、容器单调阶梯、AMOLED 纯黑画布；另覆盖全部语义色 `success`/`warning`/`hot` 4 角色配对。
- `PaletteShowcaseShotsTest` 离屏渲染以下组件截图（合成数据夹具），已人工检查排版与无溢出：
  - [松绿 × 柔彩（默认天然柔白）](previews/real-settings-default-green-tonal.png)
  - [藤紫 × 鲜明 Vibrant](previews/real-settings-violet-vibrant.png)
  - [陶土 × 撞色 Expressive](previews/real-settings-expressive-clay.png)
  - [琥珀 × 净白 Rainbow（360dp 窄屏）](previews/real-settings-compact-360-rainbow.png)
  - [茜粉 × 鲜明宽屏分栏](previews/real-wide-rose-vibrant-split.png)
  - [海蓝 × 净白 Rainbow 首页](previews/real-feed-blue-rainbow-light.png)
  - [藤紫 × 鲜明 AMOLED 首页](previews/real-feed-violet-vibrant-amoled.png)
- 真实桌面进程验证（`screencapture` 截取实际运行窗口顶栏与导航区域）：
  - [真实桌面窗口铬层区域](previews/live-desktop-chrome-crop.png)

## 7. 后续可选方向（未纳入本次）

- 首页顶栏进一步减负（更醒目的胶囊搜索入口 + 独占一行的分类胶囊行）与设置分组卡片化（`medium = 16dp` 圆角已就位）。
- 若后续需要「纸张感阅读模式」，建议做成详情正文阅读区内部的局部纸面背景，而不是覆盖全局 `ColorScheme.surface`。
