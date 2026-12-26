# Mrds UI/UX 与客户端设计规格书（路线 C 基线）

2026-12-14 · 对齐 [ARCHITECTURE.md](ARCHITECTURE.md) 与 [ROADMAP.md](ROADMAP.md) · Android / iOS / Desktop（JVM）

---

## 1. 数据现实与解析净化基线

基于 [ListParser.kt](../core/parser/src/commonMain/kotlin/com/app/mrds/core/parser/ListParser.kt)、[DetailParser.kt](../core/parser/src/commonMain/kotlin/com/app/mrds/core/parser/DetailParser.kt) 与真实镜像抓取统计，UI 设计严格对齐以下真实内容特征，绝不虚构不存在的字段（如列表视频数、评论数、用户头像）：

| 维度 | 真实站点统计特征 | 设计与工程约束 |
| --- | --- | --- |
| **站内软广横幅** | 首页每 30 条归档中包含数条无 `.post-card-title` 且 `.post-card-info` 为空的宣传横幅 | `ListParser` 直接过滤「无标题且无元信息」的卡片，客户端界面 100% 面向规范内容帖子 |
| **列表标题** | 19–59 字（中位数 39 字，P75 达 45 字） | 默认用单列紧凑列表给足横宽；手机「大图」视图按定稿允许双列，但首帖必须横跨两列，其余列宽 ≥ 150dp、标题最多 3 行；窄于 360dp，或每列容不下约 10 个按系统字号缩放的汉字时改为单列 |
| **封面与元信息** | 100% 具备横向封面图、`author`、`publishedAt`、`1–2` 个分类、`~57%` 带 `HOT` | 封面作视觉锚点，但剥离原站“白字直接压图”的浑浊做法；`HOT` 极度克制，不做全屏高饱和红标 |
| **分类数量** | 20 个分类，长度工整（4–6 字）；列表分页 2,132 页 | 横向分类条吸顶高频切换，右侧一键展开 20 分类完整网格面板；重视流畅分页与滚动位置保留 |
| **详情正文** | 正文总字数约 480–540 字（短句串场）+ **9–15 张图片（含长图）+ 1–2 段视频** | **多媒体社区消费流**（看图/长图缩放、独立多段视频播放、快捷整帖/单项下载），不堆“阅读时长/媒体汇总横条” |
| **评论特征** | 主楼 400+，总评论可超 1,400+（单楼最高 677 条回复），短评中位数 8 字，**全员无头像** | 去掉左列大圆头像浪费空间，采用高密度无头像短评排版；主楼默认折叠，仅展示前 2–3 条高价值预览，超长楼中楼弹窗/右侧窗格二级展开 |

---

## 2. 视觉调性与色彩系统（MD3 Expressive + 中性内容底色）

1. **视觉分区克制原则**：
   - **信息展示区（正文阅读底、列表底色）**：默认使用当前（主题色 × 调色板）HCT 色板自带的同板 Neutral `surface` 天然柔白（Tone 98，肉眼接近浅白但与 `surfaceContainer*` 同色相零冲突）（不再提供独立暖黄画布开关，避免与紫色/蓝色冷色 accent 产生冷暖冲突；旧版 JSON 中遗留的 `warmPaperSurface` 字段在反序列化时自动忽略）。深色画布由同板 Neutral 深色 `surface` 给出，可选 **AMOLED 纯黑模式（`#000000`，`surfaceDim` 同步纯黑）**。静态分组小标题用 `onSurfaceVariant` 而非主色。
   - **控制铬层（顶栏、导航栏、悬浮工具栏、相连按钮组、进度条、选中胶囊）**：严格使用 Material 3 Expressive（`MaterialExpressiveTheme` + `MotionScheme.expressive()`）。
2. **双层动态取色**：
   - **Android 12+ 系统动态取色**（设置可控开关）；Desktop / iOS 使用克制低饱和墨蓝种子色方案。
   - **详情页封面取色**（设置可控开关，UI 文案为「封面取色」）：从封面 64px 低采样位图提取像素，经色相桶聚类与对比度修正得到封面种子色并缓存；平滑过渡只作用于阅读顶栏与底部工具栏等局部铬层的 `primary` 系列和 `surfaceTint`，正文阅读底、正文链接与评论保持基础主题色。
3. **图标与字体**
   - 应用内图标统一使用 [Google Material Symbols Rounded](https://fonts.google.com/icons?icon.style=Rounded)，光学尺寸 24、字重 400、GRAD 0。通过 `AppIcon` 使用，常规操作用轮廓，有填充版本的选中项切换为填充图标。图标随控件尺寸变化，按钮保留中文无障碍说明。
   - 图标字体随包分发。新增图标时更新 `tools/sync_material_symbols.py` 的名称映射，安装 `fonttools[woff]` 后运行 `python tools/sync_material_symbols.py`，同步更新字体与 `AppIcons.kt`。构建和运行应用均无需请求 Google Fonts。
   - 界面与正文采用无衬线字体，文章标题、小标题采用衬线字体。桌面优先使用已安装的 Noto Sans SC 和 Noto Serif SC，缺失时回退到系统可用中文字体。阅读设置预览与正文共用字号和行距计算。

---

## 3. 导航架构与响应式五档断点

严格通过 `WindowSizeClass` 宽度常量（`WIDTH_DP_MEDIUM_LOWER_BOUND`、`WIDTH_DP_EXPANDED_LOWER_BOUND`、`WIDTH_DP_LARGE_LOWER_BOUND`、`WIDTH_DP_EXTRA_LARGE_LOWER_BOUND`）驱动，禁止按设备名称分支。使用 Navigation 3 独立多回退栈保留各一级页签位置与状态。

### 3.1 一级与次级导航规则
- **三个一级入口（固定顺序）**：`首页`、`下载`、`我的`。导航仅展示目的地图标、文字和任务角标，省去应用图标。
- Compact（`< 600dp`）：默认采用 M3 Expressive 官方 **`ShortNavigationBar` / `ShortNavigationBarItem`**（始终显示标签与标准胶囊指示器，默认柔和选中色）；可在「设置 → 外观与交互」切换为悬浮胶囊底栏（选中项同为 `secondaryContainer`）。
- Medium（`600–839dp`）及以上：左侧使用 M3 Expressive 官方 **`WideNavigationRail` / `WideNavigationRailItem`**（折叠态，`railExpanded = false`；项目容器宽显式保持 **82dp** 以维持扣轨后 856/1065dp 分栏阈值不变，`windowInsets` 避让状态栏）。注：CMP `1.3.0` 未发布 `NavigationSuiteScaffold`，一级壳继续使用项目自研 `AdaptiveNavShell` 包官方 M3E 导航组件。
- **次级页面的主导航可见性（以 Complete 定稿为准）**：
  - Compact（手机）：所有次级页面（搜索、话题、详情、收藏/稍后看/历史、设置、下载详情）隐藏底部导航；详情页返回放在悬浮工具栏左侧，其他页面放在左上角。
  - Medium 及以上：左侧 82dp 导航轨**保留**在嵌入的次级页面上（宽屏分栏阅读、下载中心两栏、我的/设置两栏都保留导航轨），只有专注阅读、全屏视频、全屏看图等沉浸态才隐藏；返回仍放在页面左上或悬浮工具栏左侧。

### 3.2 五档窗口变形矩阵
| 宽度区间 | 首页列表形态 | 详情与分栏策略 |
| --- | --- | --- |
| **Compact** (`< 600dp`) | 默认**单列紧凑列表**（16.5sp 标题 + 108×78 缩略图）；可切「大图」视图：首帖横跨两列、其余等宽双列（1.51 封面、15sp 标题、隐藏分类）。页头两行：标题 + 搜索 + 相连视图切换，下一行可横滑频道条 + 全部频道 | 独立全屏页面推进，隐藏底栏 |
| **Medium** (`600–839dp`) | 左侧 82dp 导航轨，单列紧凑列表 / 双列大图，页头保留频道与视图切换 | 阅读独立推进（官方建议 Medium 单窗格，不硬拆双栏） |
| **Expanded** (`840–1199dp`) | 宽屏页头：大标题 + 频道 tabs + 搜索 + 视图切换（扣轨内容宽 < 1024 时频道另起一行）；大图 3 列、标题最多 3 行，紧凑列表单列 | 从首页选帖后，扣掉导航轨的内容宽不足 856dp 时整页阅读。达到 856dp 使用 374dp 单列。达到 1065dp 且首页为大图模式时使用 584dp 双列。紧凑模式始终用 374dp 单列分栏 |
| **Large** (`1200–1599dp`) | 同一套页头，大图 4 列（1360 参考） | 延用扣轨后分栏规则，1360dp 大图模式为 82dp 导航 + 584dp 双列 + 1dp 分隔线 + 693dp 正文；沉浸阅读隐藏导航与列表 |
| **Extra-large** (`>= 1600dp`，`WIDTH_DP_EXTRA_LARGE_LOWER_BOUND`) | 保留左侧导航轨与 4 列上限；超宽内容限宽居中（大图 1190、单列列表 978） | 延用扣轨后分栏规则，超宽不继续塞入新内容列 |

### 3.3 首页与阅读区的设计取舍

- 借鉴 [FeedFlow 的桌面工作区](https://github.com/prof18/feed-flow/blob/5f8a5188e63e79d4a2ac81f1ef6c7e6d7b759bf9/desktopApp/src/jvmMain/kotlin/com/prof18/feedflow/desktop/home/DesktopHomeScaffold.kt) 对列表和阅读区的分配。Mrds 的侧栏只承载首页、下载、我的。频道在列表上方，宽窗放得下的频道直接显示，完整目录通过「全部频道」弹窗选择。阅读时保留列表位置和选中状态。
- 导航与页头只用浅色容器底（`surfaceContainerLow`）区分，正文与列表**不再套圆角卡片**，靠留白与 1px 细线分层；封面保持 4–8dp 小圆角。宽窗采用 [Material 3 相连按钮组](https://developer.android.com/develop/ui/compose/components/button-group) 切换视图，按钮以连贯的形状变化表示选择和按压。
- 参考 [Han1meViewer 的媒体卡片](https://github.com/daisukiKaffuChino/Han1meViewer/blob/ec1bf00dc84723673be9ee5a9ad5410a0a05dfae/app/src/main/java/io/github/daisukikaffuchino/han1meviewer/ui/component/VideoCardItem.kt) 和[主题](https://github.com/daisukiKaffuChino/Han1meViewer/blob/ec1bf00dc84723673be9ee5a9ad5410a0a05dfae/app/src/main/java/io/github/daisukikaffuchino/han1meviewer/ui/theme/Theme.kt)。在频道、视图切换和当前文章上使用主题色，按下卡片时收紧圆角，鼠标移入时改变容器明度。图片保持原色，分类、标题和作者时间分层显示。
- 首页、搜索、话题与个人收藏共用图文条目。窄窗保留单列和轻分隔线，大图模式保留横向封面。只有正文能够确定的媒体信息留在阅读页显示。
- 首页、搜索、话题统一由 `core/ui/component` 的 `PostFeedItem` 渲染：封面固定 3:2，meta 用单个 `postMetaAnnotatedString`（作者 · 时间 · 分类）；HOT 徽标用 `hot.container` / `hot.onContainer` 实心成对色；列表选中/hover 用内缩的圆角衬底并与页头文字左缘对齐；宽屏大图标题最多 3 行。宽屏页头仅扣轨内容宽 ≥1024 时单行合并（中屏 700/938 自动两行）。

---

## 4. 详情阅读器、多媒体与评论规范

1. **阅读锚点独立恢复**：
   - 只记录正文滚动位置（`postId + blockId + offsetFraction`），**不混入图片或视频时间戳**；
   - 默认在顶部展示温和恢复条（`回到上次看到的位置` / 关闭）；可在设置切为“离线或历史重开自动跳回”。
2. **纯粹正文与图片浏览**：
   - **不显示**顶部媒体统计横条；**不在**正文图片或视频上叠加「已离线」「视频 1/2」「HLS/MP4」「mediaId」标签；
   - 长图与多图直接按顺序呈现，长图依托 `ArticleZoomImage` 分块加载不爆内存；点击任意图片进入纯黑沉浸全屏看图器，底部提供缩放、上一张/下一张、单图保存与 `FileKit` 导出。
   - 解析失败占位块（`PostBlock.Missing`）保留原位温和提示。
3. **独立多段视频播放**：
   - 在线首段视频可用文章封面作为播放前背景。无可用封面、离线阅读或后续视频使用深色背景，不编造视频帧或时长。
   - 同帖内多个视频完全分离、互不连播，点击播放另一段时自动暂停并保存前一段进度；
   - 有已保存播放进度时：**点击播放前显式询问**（`从 mm:ss 继续` / `从头播放`），选择继续后在画面角落浮现 **4 秒『从头播放』轻提示**；全屏切换复用同一播放器并显示完整控制控件与时间/码率切换。
4. **评论区**：
   - 宽屏打开评论时收起左侧列表，正文与右侧 438dp 讨论栏并排（不出现三栏挤压）；手机为底部面板（74% 高、顶部圆角 28）。
   - 返回优先级统一走 `resolveDetailBackStep`：手势/硬件 Back 与 `Alt+Left` 先退评论楼中楼或关闭评论面板，再退出沉浸阅读，最后才弹详情回退栈；`Esc` 只关闭评论层，绝不退出详情页。
   - **统一采用无头像高密度块**（消解 §1 与旧 §4.4 的矛盾，按数据现实优先）：昵称与徽标、时间同一行，正文 14–15sp 紧随其下，单条上下内边距 12dp；楼中楼逐级进入并各自保留滚动位置。徽标使用 tonal 容器色，按「作者 > 官方 > 置顶 > 神评 > 系统」最多显示 2 个；「N 条回复」统计所有嵌套后代总数。根列表默认预览前 **3** 条讨论，超过时提供「展开全部 N 条讨论 / 收起讨论」。
   - 当前只有读取能力：发布、点赞等无后端支持的动作不呈现。
5. **详情悬浮工具栏**
   - 参考 [FeedFlow 的阅读工具栏](https://github.com/prof18/feed-flow/blob/main/androidApp/src/main/kotlin/com/prof18/feedflow/android/readermode/ReaderModeFloatingToolbar.kt)，使用 `surfaceContainerHigh` + 细 `outlineVariant` 边的圆角 Surface 与官方 `SplitButton` 组成。工具栏悬浮在正文窗格底部中央，打开评论侧栏时随正文重新居中；专注阅读之外**稳定常驻**（不再因滚动或视频穿过底部窄带频繁闪现）。正文末尾留出 112dp，最后一段可以滚到工具栏上方。
   - **返回只保留在顶部阅读条左侧**，底部工具栏不重复返回；底部依次为收藏、稍后看、评论（宽屏增加专注阅读），右侧 `SplitButton` 主按钮下载整帖并反映任务状态，下拉菜单单独下载视频或图片。顶部阅读条右侧只保留收藏、字号与更多菜单；专注模式顶部保留收藏和下载入口。

---

## 5. 下载中心与离线归档

1. 参考 [Han1meViewer 的下载页](https://github.com/daisukiKaffuChino/Han1meViewer/blob/main/app/src/main/java/io/github/daisukikaffuchino/han1meviewer/ui/screen/home/DownloadScreen.kt)，通过「已下载」和「下载中」两个页签区分本地内容和任务。标题栏提供完整性校验，已下载页另有排序菜单。
2. **已下载**支持本地搜索和整帖、视频、图片分类，可按时间、大小或标题排序。内容宽度达到 960dp 时使用「内容宽 44%、夹在 420–550dp」的左列表与右侧详情，较窄时逐级进入。缩略图读取本地归档，视频可借用同帖图片作封面。缺图时列表显示类型图标，详情省去空白大图。列表工具行的排序与完整性校验拆分为独立动作；底部存储卡展示 `LinearProgressIndicator` 占用比例。
3. **下载中**逐项展示进度、大小、任务状态和失败原因；失败任务在列表行直接露出错误原因与「重试」按钮，顶部汇总失败/暂停数量并提供全部失败重试。归档完整性警告独立徽标展示，不拼在易省略的单行 meta 末尾。全局导航角标只统计 `QUEUED/RUNNING` 顶层任务。删除归档、删除媒体或移除任务均需确认。
4. 收藏、稍后看、浏览历史与归档分开管理。

---

## 6. 我的与设置

1. **我的**（Complete 定稿）：宽屏左侧约 340–395dp 自适应目录（内容宽 < 1060dp 时 340dp，否则 395dp）——「我的」标题、圆形头像与「本地用户 / 内容保存在此设备」、我的收藏 / 稍后看 / 浏览历史（带数量，默认选中浏览历史）、下载中心、设置；就地切换项行尾不画 `›`，右侧窄于 560dp 用紧凑条目，历史行不画不可点击的装饰书签。历史按设备本地时区分组为「今天 / 昨天 / 前天 / M月d日」，库内搜索区分库空与无匹配并给「清除搜索」。手机为单栏：头像块之后先展示「继续阅读」，再接目录，逐级进入二级页；顶栏明暗快捷开关按当前实际生效明暗切换。
2. **设置**参考 [Han1meViewer 的设置项](https://github.com/daisukiKaffuChino/Han1meViewer/blob/main/app/src/main/java/io/github/daisukikaffuchino/han1meviewer/ui/component/SettingItem.kt)，以图标、标题和简短说明组织七个分组（外观、浏览与阅读、视频播放、网络、下载设置、存储与缓存、关于）。扣除导航轨后内容宽度不足 900dp 时单栏逐级进入，达到 900dp 时并排展示分组与选项（左 395dp 目录 + 右正文），选中分组以主题色高亮，默认显示外观。
   - **外观与交互**提供跟随系统、浅色和深色的三张配色预览卡（随当前主题色与调色板实时取色）、**6 种归一化主题色**（松绿/海蓝/陶土/茜粉/琥珀/藤紫，`Hct.from(hue, 40, 40)` 统一色度明度种子）× **5 种调色板**（柔彩 `TONAL_SPOT` / 鲜明 `VIBRANT` / 净白 `RAINBOW` / 雾彩 `NEUTRAL` / 撞色 `EXPRESSIVE`，固定标准对比度 0.0）。色彩在 `commonMain` 通过 `com.materialkolor:material-color-utilities:6.1.0` 运行时 `DynamicScheme` 生成完整 48 角色（含全部 `*Fixed` 角色），主题切换以 300ms 平滑过渡。鲜明调色板带容器色度护栏防荧光绿；撞色调色板为官方 Expressive 对比偏移（卡片明示「主色对比偏移」）。主题色圆点显示当前调色板下的真实 `primary` 并配 `onPrimary` 勾号，窄屏按 3×2 网格排列；调色板卡在宽屏 5 张单行、窄屏 3+2 网格，保证首屏可见「默认布局」。选中态恢复官方柔和默认（导航栏/分段按钮/Chip 默认 `secondaryContainer` 胶囊与默认文字色；列表/目录选中实色 `secondaryContainer` + `onSecondaryContainer`）；`primary` 用于主按钮、进度与关键文字；`tertiaryContainer` 用于悬浮小 FAB 点缀。另有纯黑背景（AMOLED）、动态配色、封面取色、悬浮导航栏与首页默认布局。手动选择主题色或调色板时退出跟随系统配色。
   - **阅读与播放**分别管理字号、行宽（默认 640dp，可选 600 / 640 / 680 / 720dp）、阅读位置，以及视频续播与画质偏好；宽屏普通阅读正文栏默认约 36–40 个汉字宽，配图在文字栏两侧做适度出血。所有分段单选组使用官方 `SegmentedButton` 相连形态，不在选中项内重复放勾选图标。
   - **网络与下载**分别展示网络线路信息和下载策略偏好。
   - **数据与存储**展示本地占用，提供归档校验和图片缓存清理。**关于**展示应用简介与技术信息。
