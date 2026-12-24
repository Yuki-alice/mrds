# 第三阶段 UI/UX 计划：品牌质感、桌面交互与三端验收

2026-12-24 · 前置基线：第一阶段「止血清单」与第二阶段「MD3E 设计系统与核心阅读动线」已落地（解析/媒体基础修复与 UI 分组提交见 git 历史）。当前自动验证基线：`:shared:jvmTest` 130 项、`:shared:testAndroidHostTest` 31 项，common metadata、Android debug APK 与 iOS Simulator Arm64 编译通过；**Android/iOS 真机全流程尚未完成本轮验证**。

本文件只规划第三阶段剩余任务，不改变 [DESIGN_SPEC.md](DESIGN_SPEC.md) 已定的基础规则。非目标保持不变：评论发布、账号同步、云端收藏。

## 工作包与优先级

### P3-0 · 真实数据分布截图矩阵与视觉回归门禁（0.5–1 人日，先行阻塞项）

**问题**：现有截图夹具仍是渐变椭圆图，标题约 24–30 字，低于真实中位 39 / P75 45 / 最长 59 字；README 的 `docs/screenshots/` 仍是 2026-12-21 旧画面。

**任务**：
1. 在 `DesignShotsTest` 中把标题样本扩到 **24 / 39 / 45 / 59 / 64 字**混合分布，补 8–12 字长作者名、6 字分类名、约 57% HOT，以及无作者、无分类、缺封面边界样本。
2. 建立截图矩阵：宽度 **320 / 360 / 400 / 600 / 700 / 840 / 938 / 1147 / 1280 / 1360dp**（覆盖扣轨后分栏阈值），`fontScale` **1.0 / 1.3 / 1.6**，浅色/深色/AMOLED × 松绿/海蓝/陶土；窗格场景传入真实 pane 宽度，不只模拟整窗宽度。
3. 使用可授权的本地摄影样片放入 `shared/build/design-shots/input/0.jpg`–`9.jpg`（版权照片不强制入库），README 发布截图改用可公开再分发的样片；定稿经维护者审阅后统一刷新 `docs/screenshots/`。
4. 除「渲染成功」外增加布局断言：底部导航不裁切卡片标题、卡片文字不越界、悬浮工具栏右缘不超过窗格宽、Settings 选项组不与标签重叠、超大字体下按钮文字不横向裁断。

**验收**：矩阵测试无失败；缺图/长标题/大字体至少各有 1 个独立语义或尺寸断言；README 截图与当前构建一致。

---

### P3-1 · 真封面像素取色、纸感底色与品牌色克制（1.5–2.5 人日）

**问题**：「阅读点缀色」目前只是按文章键在 6 个固定色中稳定取模（文案已诚实改名，但仍非像素取色），且嵌套 `MaterialTheme` 包住整页详情，正文链接色也会被偏移；浅色阅读底纯白、静态小标题仍大量使用 `primary`。

**任务**：
1. **真实取色**：从 Coil 已解码或低采样缩略图获取 Bitmap 像素（先验证 Coil 3.7 KMP 位图 API 在 JVM/Android/iOS 的可用性），做轻量主色聚类、色度/明度约束与对比度修正。若引入 Material Color Utilities KMP 库，先按仓库规则用 `kotlin-multiplatform-libraries-expert` 核验 klibs 坐标与三类 target；否则用纯 Kotlin 色彩工具实现并用 JVM 单测覆盖对比度。
2. **稳定且局部作用**：以 `postId + coverUrl` 缓存取色结果；进入详情先渲染稳定中性主题，取色完成后用 `animateColorAsState` 单次柔和过渡，避免加载前后二次跳色；仅包裹顶栏、工具栏、进度等局部铬层 CompositionLocal，不包裹正文阅读区 `MaterialTheme`。
3. **表面与用色**：外观页增加阅读底色偏好（中性纸白如 `#FAF9F6` / 纯白），AMOLED 仍最高优先级；深色正文/标题 `onSurface` 微降到柔和白，减少夜间粗体刺眼；静态分组标题（`主题模式`、`阅读预览`、计数、`继续阅读` 等）退出 `primary`，改 `onSurface`/`onSurfaceVariant`。
4. 评估 MD3 标准/中/高三档对比度偏好：若实现，放进 `AppPreferences` 并在 `appColorScheme` 统一生成，不在各页面手动加对比。

**验收**：同封面两次进入颜色一致、无 mid-screen 二次跳色；取色结果经单测验证 `onPrimary` 配对 ≥4.5:1；正文链接色不受封面铬层染色；三主题与 AMOLED 截图矩阵通过。

---

### P3-2 · 「我的」与下载中心体验闭环（2–3 人日）

**「我的」任务**（文件边界：`ProfileScreen.kt`、`ProfileLibraryRow.kt`、`SecondaryLibraryScreens.kt`）：
1. 宽屏左栏就地切换行去掉误导性 `›`；历史列表移除不可点击的尾端书签图标；保留真实快捷操作时才允许可点击 IconButton。
2. 库内搜索区分「库本身为空」与「搜索无匹配（带清除筛选动作）」；无背景裸 `BasicTextField` 换成标准 M3 SearchBar/带边框输入容器并进入自动聚焦。
3. 历史分组改用本地时区（`TimeZone.currentSystemDefault()`）按「今天 / 昨天 / 具体月日」分组，替换写死 UTC+8 与单一「更早」组。
4. 手机「继续阅读」提到目录行之上（首屏可见）；顶部月亮快捷开关按**实际生效明暗**（包含 `ThemeMode.SYSTEM`）切换，或直接改为跳转外观设置，消除默认跟随系统时点错方向。

**下载与归档任务**（文件边界：`DownloadScreen.kt`、`DownloadCards.kt`、`DownloadContract.kt`、`DownloadViewModel.kt`、`DownloadTabs.kt`）：
5. 统一计数口径：全局角标、页内「下载中」和任务列表区分 `QUEUED/RUNNING`（传输中）、`PAUSED`（暂停）、`FAILED`（失败待处理，使用 error 色提示）；失败原因与「重试」直接展示在列表行（≥48dp 热区），不再藏在详情页。归档完整性警告改独立警告图标/徽标，不拼在 `maxLines = 1` 的 meta 末尾被省略。
6. 底栏上方存储占用条加细 `LinearProgressIndicator` 占用比例，或收进存储页；顶栏齿轮说明为「下载设置」；把「排序」与「完整性校验」拆成独立动作或清晰菜单项。
7. **导出与离线归档命名分开**：看图器提供「导出到相册/文件」（接现有 `ArchiveExporter` + FileKit，先验证现有调用与权限处理），与应用内「保存到离线库」明确区分，不再用同一个下载图标混指两件事。

**验收**：`SYSTEM` 深色下快捷切换首次即切浅色；库内过滤无结果一键清空恢复；下载失败任务在列表层可见可重试且角标计数与口径一致；JVM/Host 测试覆盖计数与过滤函数。

---

### P3-3 · 桌面键盘、指针与媒体控制（2–3 人日）

开始前**必须**阅读仓库技能参考：`.agent/skills/adaptive/references/keyboard_shortcuts.md`、`tooltips.md`、`custom_cursors.md`，以及 `compose-ui` 的 `keyboard-and-focus.md`。

**快捷键（文本输入框聚焦时不劫持字符键）**：
- 全局：`Ctrl/Cmd+K` 或 `/` 打开搜索；`Esc` 严格按视觉层级一次只退一层（菜单 → 下拉/全屏媒体 → 评论面板 → 详情/原页），与 Navigation 3 `onBack` 只生效一次。
- 看图器：`←/→` 上一张/下一张（与 `pagerState` 同步当前缩略图）；视频：`Space` 或 `K` 播放/暂停、`←/→` 快退/快进 10 秒、`F` 进入/退出全屏；信息流/列表可选 `J/K` 移动选中项、`Enter` 打开。

**指针、Tooltip 与窗口**：
1. 视频控制层支持**鼠标移动唤醒**（当前仅点按/拖动唤醒），鼠标静止 3 秒且播放中自动隐藏；播放器底部控制区在窄屏内联播放器下考虑换行或收起下载/倍速到溢出菜单。
2. 图标按钮统一 `Tooltip`（阅读工具栏、顶栏、视图切换、频道溢出）与手型光标；看图左右裸白箭头加半透明 scrim 圆形底衬（或仅桌面悬停显示），解决浅色照片上看不清的问题。
3. 看图器缩放胶囊从图片上方移到缩略图条上方独立固定 chrome 行（或放在顶栏右侧组合内），不再遮挡图片底边；翻页箭头行为统一（按钮循环与滑动边界规则一致并写测试）。
4. 桌面窗口位置、尺寸与最大化状态持久化（`main.kt` 用持久化 `WindowState` Saver 或偏好存储），并设置合理最小窗口尺寸；长横向列表补鼠标滚轮横滑支持检查。

**验收**：Compose Scene/JVM 单测覆盖快捷键映射纯函数与「文本输入中不触发全局快捷键」规则；桌面实机跑一遍全部快捷键与 tooltip 显示；窗口重启后尺寸恢复。

---

### P3-4 · 窗格实得宽度排版、无障碍与平台诚实收尾（1.5–2.5 人日，与 P3-2 错开同文件）

1. **窗格宽度而非窗口宽度**：详情、设置、我的在各自窗格根部测量可用宽度（传递 `paneWidthDp` 或 `BoxWithConstraints`），替换内部重新调用 `rememberWindowLayout()` 判断 `compact` 的做法；专门覆盖 938dp（COLUMN 阈值）与 1147dp（DUO 阈值）临界宽度下标题字号、封面宽与左右留白。
2. **导航与非 NavKey 子页状态**：评估把下载详情选中项、设置当前分组纳入 NavKey 或持久化（至少记住上次 `SettingsSection`），保证桌面重开/进程恢复后行为一致；验证 Android 预测式返回与桌面 Esc 只退一层。
3. **语义与无障碍**：阅读工具栏收藏/稍后看/评论从手写背景色 `IconButton` 升级为 `IconToggleButton`（或补明确 `checked`/`stateDescription` 语义，避免播报状态不明）；「稍后看」取消状态文案明确；补齐剩余自绘分组选中语义；在 `fontScale = 1.6–2.0` 下验证卡片 meta、评论首行与设置按钮组不重叠。
4. **平台与字体诚实**：
   - Android `ReadingSerif` 的 `FontFamily.Serif` 在部分 OEM 会回退为黑体——真机检查，若失败则随包提供开源 Noto Serif SC 子集字体（记录许可）或明确名称回退链。
   - 「跟随系统配色」在 Desktop/iOS 永远返回 null：在这些平台显示禁用态并注明「仅 Android 12 及以上支持」，遵循「禁用且给出原因」；网络页中 `staleHits`、请求合并数、`ms` 等工程指标折叠进「高级诊断」分组。

**验收**：临界宽度测试与 1.6 字体截图通过；TalkBack/桌面读屏抽样朗读无「未收藏」装饰图标噪音或重复标签；非 Android 动态色开关有明确原因说明。

---

### P3-5 · 三端真机核心路径与性能验收（2–4 人日，需设备环境）

对齐 [ROADMAP.md](ROADMAP.md) 的「首个可用版本」路径，在 Android 真机、iOS 模拟器/真机与 Desktop 可分发产物上各执行一次并留存记录：

1. **主链路**：打开含长图与两段视频的文章 → 播放第二段到中段并暂停/续播 → 跨 Compact↔Expanded 缩放窗口继续播放不重播 → 整帖离线下载并校验完成 → 清临时缓存、断网并彻底杀进程重开 → 下载中心本地搜索打开该帖 → 回到原阅读锚点并从第二段视频上次进度继续。
2. **来源返回链**：搜索 → 结果 A → 详情 → 返回 A；话题 → 结果 B → 详情 → 返回 B；宽屏从搜索/话题进入详情不出现左栏偷换成首页。
3. **平台专项**：Android 真机系统返回/手势导航/后台下载限制；iOS 灵动岛/底部 Home 指示器安全区与本地 HLS/MP4 播放；macOS 与 Windows 分发产物快捷键、多显示器 DPI、窗口缩放。
4. **性能基线**：同设备同样本记录长图滚动 P95 帧耗时、首屏图片峰值内存、视频首帧耗时、离线冷启动耗时。若要把「首次冷加载图片撑高」也消掉，需独立数据任务把解析图片 `width/height` 持久化到缓存/归档元数据并设计向后兼容默认值（当前 `ArticleImageAspectRatioCache` 只覆盖会话内复用）。

## 并行执行顺序与写入边界建议

按依赖关系分三波推进，避免多人同时改 `SettingsScreen.kt` / `DetailScreen.kt` / `ProfileScreen.kt`：

| 波次 | 可并行工作包 | 主责文件边界与协调点 |
| --- | --- | --- |
| 第 1 波 | P3-0（1 人先行） | 独占 `DesignShotsTest.kt` 与新增截图测试辅助；先冻结真实分布样本和临界宽度场景 |
| 第 2 波 | P3-1 与 P3-3 并行；P3-2 并行 | P3-1 主改 `core/ui/theme/*` + 新建封面取色模块，详情接入只改一个收敛入口函数；P3-2 独占 Profile/Download 文件；P3-3 独占 `main.kt`、播放器/看图器媒体组件与根键盘处理 |
| 第 3 波（串行整合） | P3-4 → P3-5 | P3-4 在第 2 波合并后再动 `SettingsScreen`/`ProfileScreen`/`DetailScreen` 剩余窗格与平台开关行，避免互相覆盖；P3-5 真机验收不与大范围重构并行 |

## 每个工作包的统一验收门禁

每个逻辑提交前至少运行：

```bash
./gradlew :core:parser:jvmTest :core:database:jvmTest \
  :shared:jvmTest :shared:compileCommonMainKotlinMetadata \
  :shared:testAndroidHostTest :androidApp:assembleDebug \
  :shared:compileKotlinIosSimulatorArm64
```

并要求：
- 所有新 `UiState` 字段被 UI 读取、新 `UiAction` 由 UI 派发；无 `TODO`/`FIXME`/空实现占位。
- 颜色、形状、字号走主题 token；新增颜色配对有对比度测试；裸 `clickable` 小按钮热区 ≥48dp。
- 涉及可见变化的包在截图矩阵中人工走查至少手机、Medium、宽屏与深色四张代表图；参考截图 `docs/screenshots/` 仅在维护者确认后批量更新。
- 变更了规格中约定的行为时同步更新 `DESIGN_SPEC.md`；不提交 git push，除非维护者明确要求。

---

## 实施进度注记（2026-12-24 本轮执行后更新）

- **P3-0 已完成**：多层合成风景封面生成器、精确 24/39/45/59/64 字分布、55 组宽度/`fontScale`/主题/窗格矩阵测试与 README 10 张预览刷新已提交。
- **P3-1 已完成核心项**：Coil 64px 采样 + 跨平台像素提取（Skia `getColor` 通道顺序实测确认）+ 色相桶与 ≥4.5 对比度色板，种子缓存并仅包局部阅读铬层、平滑过渡；暖纸白阅读底偏好与静态小标题主色退出已落地。三档对比度偏好未加。
- **P3-2 大部分完成**：我的与个人库搜索/空态/本地时区日期分组/继续阅读前置/`SYSTEM` 明暗判断、下载失败原因行内重试/汇总/完整性徽标/存储比例条与计数口径已落地。看图器按钮文案明确为「保存到离线库」，但**未接入 FileKit 系统另存为对话框**（仓库只声明了 `filekit-core`，未声明 `filekit-dialogs` 依赖，本轮未新增库依赖）。非 NavKey 详情持久化留待后续。
- **P3-3 已完成主要项**：修饰键全局快捷键、作用域内媒体/看图快捷键、`Esc` 只关临时 UI、Tooltip 与手型光标（rail/bottom item 也加了手型光标）、鼠标移动唤醒控制层、看图缩放条移出图片、窗口尺寸/最大化持久化已落地。CMP 1.13 `ui-desktop` 无 `onProvideKeyboardShortcuts` API 故未发布系统快捷键助手；分栏分隔条不可拖所以未加 Resize 光标；`SplitButton` 左右子按钮未包 `TooltipBox` 以保自定义布局测量。
- **P3-4 核心项已完成**：详情/我的/下载按窗格实得宽排版、收藏/稍后看/评论改 `IconToggleButton`、平台动态配色能力开关禁用与 `enabled` 语义守卫（Scene 测试证实未禁用守卫时禁用态行仍可能被语义点击触发 `UpdatePrefs`）、高级网络诊断折叠。设置分组/下载详情的 NavKey 化与上次分组记忆未做。
- **P3-5 本轮已做运行级验证与额外修复**：
  - **Android API 36 模拟器**（`emulator-5554`，1080×2400）：安装 debug APK 并启动成功，验证动态壁纸配色 + 暖纸白底、首页/我的/下载中心/设置导航；模拟器网络下内容源返回连接失败时正确显示「加载失败 / 重试」页。`fonts.xml` 与 `/system/fonts` 确认 `NotoSerifCJK-Regular.ttc` 带 `fallbackFor="serif"`。**发现并修复**自定义页头（我的目录/右栏、SettingsTopBar、DetailReadBar）缺 `statusBarsPadding` 导致标题/返回键压状态栏的真机 Bug。
  - **iOS 26.5 iPhone 17 模拟器**：完整跑通 `xcodebuild`（含 `Shared.framework` Kotlin/Native 链接），安装并启动成功，真实内容源信息流、封面、HOT 徽标与长标题正常渲染。**发现并修复** iOS 官方 `NavigationBarItem` 中文标签只显示首字的 Bug（字形 advance 测量偏窄导致两字被裁，设 `widthIn(min = 48.dp)` + 居中不换行后真机截图确认显示完整「首页/下载/我的」）。
  - **未完成项**：Android 模拟器网络未连通目标内容源，因此 Android 端的「两段视频续播 + 整帖离线清缓存断网重开」完整主链路、物理手机真机验证、桌面录屏级快捷键走查与帧耗时/内存基线量化仍需在具备外网线路与真机的环境补测。
