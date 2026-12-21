# 文档审阅记录 · 2026-12-21

审阅对象：`README.md`、`AGENTS.md`、`docs/*.md` 共 11 篇 1,220 行（审阅时）。对照 HEAD `49d0cf6`、2026-12-19 至 2026-12-21 的 UI 重构提交，以及本机 macOS 的构建/测试实测。

## 结论

文档整体分层清晰：产品入口（README）→ 架构基线（ARCHITECTURE）→ 设计规格（DESIGN_SPEC / UI_GUIDELINES）→ 验证证据（CORE_VALIDATION / NETWORK_VALIDATION）→ 计划/调研快照（ROADMAP / SKILLS-RECOMMENDATIONS）→ 已标注的历次评审。主要问题集中在 **2026-12-19 至 21 的大规模界面重构后，较早的架构/计划文字没有跟上实现**。

- 原有 11 篇文档的 163 个本地相对链接全部可解析（0 个坏链），所有被引用的源码文件路径存在。
- 3 个明确过期的事实已在本轮勘误（见下）。
- 本次新增 [docs/README.md](README.md) 作为文档导航，补齐了原先没有 docs 入口的问题。

## 已核对通过

- 技术版本与 `gradle/libs.versions.toml` 一致：Kotlin 2.5.0、CMP 1.13.0、AGP 9.3.1、Gradle 9.9.3、Koin 4.2.2、Room 3.0.3、Ktor 3.6.2、Coil 3.7.0、MediaMP 0.6.0、FileKit 0.17.1、Ksoup 0.2.6。
- `README.md` 的构建命令、`docs/UI_GUIDELINES.md` 的验证命令与 2026-12-21 实测一致。
- 验证数字按批次是快照口径，不是矛盾：31（首轮）→ 59（阶段 B）→ 64（C-0+C-1）→ 103（2026-12-21 复跑：核心 5+4+4+59+31）。NETWORK_VALIDATION 的 82 是 12-14 当时口径，已补注。
- `DESIGN_REDESIGN_REVIEW.md` 与 `DESIGN_FUSION_REVIEW.md` 已在开头标注「历史评审，当前实现以 DESIGN_SPEC 为准」，不会被误当作现行规范。
- `SKILLS-RECOMMENDATIONS.md` 开头已说明是 2026-12-12 的背景快照；Ketch 的限制与 ARCHITECTURE §2.3 一致。
- docs 里对 `feature/account`（仅 .gitkeep）、`core/media`、`core/download` 未注册 Gradle 的说明属实。

## 发现与修正（本轮已改）

| # | 位置 | 过期表述 | 事实 | 处理 |
| --- | --- | --- | --- | --- |
| 1 | ARCHITECTURE §1.1 开头 | 「当前工程只有信息流空状态，以下为目标设计」 | 12-19/21 的提交已实现全部界面 | 改为「以下为设计基线；界面已按设计规格实现」 |
| 2 | ARCHITECTURE §2.1 UI 行 | 「正式页面计划采用 MVI 和 StateFlow」 | 已是实现（`core/mvi/BaseViewModel`） | 改为「页面采用 MVI 与 StateFlow（BaseViewModel）」 |
| 3 | ARCHITECTURE §2.1 数据 行 | 「已升级至 schema v3（1→2→3）」 | `AppDatabase.kt` 的 `version = 4`，有 `app_settings` 与 `offline_archive.isFullPost` | 改为 schema v4 与 1→2→3→4 |
| 4 | ARCHITECTURE §3.2 开头 | 「界面层（除现有 feed/ 占位…）按阶段 C–D 顺序接入」 | 全部 feature 已接入（feed/search/detail/download/profile/settings） | 改为已完成表述 |
| 5 | ARCHITECTURE §4 开头 | 「以下描述目标架构…正式界面实现后置」 | 同上 | 改为「以下描述当前架构与约束」 |
| 6 | ROADMAP 全文 | 仍以「当前优先级 · 验证核心能力」开头 | 这是 12-13 的计划快照 | 顶部加状态注：历史计划，最新看 README/DESIGN_SPEC/CORE_VALIDATION |
| 7 | NETWORK_VALIDATION §工程检查 | 「82 项、shared jvm 41、android host 28」 | 12-21 复跑 103 项（4/5/4/59/31） | 补 12-21 复跑注记 |
| 8 | CORE_VALIDATION 末句 | 「需另行补充…macOS 环境下的 iOS 构建验证」 | 12-21 已在本机 macOS/Xcode 完成编译、link 和 xcodebuild | 追加 2026-12-21 macOS 验证补记（见该文末尾） |
| 9 | CORE_VALIDATION 实现边界 | 「正式 UI 界面（阶段 C/D）…将在后续阶段接入」「阶段 B 新增的 Room v3 数据库」 | 界面已接入；数据库为 v4 | 改为已接入 + v4 表述 |

> 以上改动只动叙述，不改任何 12-13 验证数据或设计结论。

## 仍待验证（文档已如实保留）

- iOS 媒体播放、iOS 真机、Android 真机/模拟器运行未做；本次只在 macOS 完成 iOS 框架链接与 xcodebuild 模拟器构建。
- CORE_VALIDATION 多处以 2026-12-13 的 Windows 环境为准；macOS 的差异（Zulu 21、Gradle 9.9.3）已写入新补记。
- 文档量大（CORE_VALIDATION 31.6 KB），可考虑后续按「阶段」拆子文档；当前以保留历史记录为优先，未拆。
