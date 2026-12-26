# 文档导航

最后审阅：2026-12-24 · 历史审阅记录见 [DOCS_REVIEW.md](DOCS_REVIEW.md)

本目录是 Mrds 的设计与验证文档。项目入口、界面预览和构建方法先看根目录的 [README.md](../README.md)。

## 建议阅读顺序

1. [README.md](../README.md) — 项目是什么、界面预览、构建与运行。
2. [ARCHITECTURE.md](ARCHITECTURE.md) — 首版目标、技术选型、模块职责、核心子系统、平台边界、验收标准。
3. [DESIGN_SPEC.md](DESIGN_SPEC.md) — UI/UX 设计规格（导航、五档窗口、阅读器、下载中心、设置）。
4. [UI_GUIDELINES.md](UI_GUIDELINES.md) — 前端组件目录与写法约定。
5. [CORE_VALIDATION.md](CORE_VALIDATION.md) — 核心验证记录与可复现命令。
6. [NETWORK_VALIDATION.md](NETWORK_VALIDATION.md) — 线路发现与导航的实网计时、回归。
7. [ROADMAP.md](ROADMAP.md) — 首版交付计划（2026-12-13 的计划快照）。
8. [UI_NEXT_PHASE_PLAN.md](UI_NEXT_PHASE_PLAN.md) — 第三阶段 UI/UX 任务计划（截图矩阵、取色、我的/下载、桌面交互与真机验收）。
9. [SKILLS-RECOMMENDATIONS.md](SKILLS-RECOMMENDATIONS.md) — Agent Skills 选型调研（2026-12-12 的调研快照）。

## 文档一览

| 文档 | 日期 | 定位 |
| --- | --- | --- |
| [README.md](../README.md) | 2026-12-21 | 项目入口、功能、截图、构建/测试命令 |
| [ARCHITECTURE.md](ARCHITECTURE.md) | v1.6 基线，2026-12-21 校对 | 架构设计基线（长期有效） |
| [DESIGN_SPEC.md](DESIGN_SPEC.md) | 2026-12-14 基线，2026-12-24 同步实现 | UI/UX 与客户端设计规格（当前实现的视觉基准） |
| [UI_NEXT_PHASE_PLAN.md](UI_NEXT_PHASE_PLAN.md) | 2026-12-24 | 第三阶段 UI/UX 任务拆解、依赖波次与验收门禁 |
| [HANDOFF.md](HANDOFF.md) | 2026-12-26 | M3E 打磨 Step 1 交接：工具与技能安装、API 核验事实、Step 2/3 待办与验证命令 |
| [UI_GUIDELINES.md](UI_GUIDELINES.md) | 2026-12-19 | 前端组件约定与验证命令 |
| [CORE_VALIDATION.md](CORE_VALIDATION.md) | 2026-12-13 起，含 2026-12-21 macOS 补记 | 核心验证记录（证据清单） |
| [NETWORK_VALIDATION.md](NETWORK_VALIDATION.md) | 2026-12-14 | 网络与导航验证记录 |
| [ROADMAP.md](ROADMAP.md) | 2026-12-13 | 首版交付计划（历史计划快照） |
| [SKILLS-RECOMMENDATIONS.md](SKILLS-RECOMMENDATIONS.md) | 2026-12-12 | Agent Skills 选型调研（历史调研） |
| [DESIGN_REDESIGN_REVIEW.md](DESIGN_REDESIGN_REVIEW.md) | 2026-12-20 | 历史评审：三方案评审与推荐（已归档，以 DESIGN_SPEC 为准） |
| [DESIGN_FUSION_REVIEW.md](DESIGN_FUSION_REVIEW.md) | 2026-12-20 | 历史评审：融合方案原型评审（已归档，以 DESIGN_SPEC 为准） |
| [DOCS_REVIEW.md](DOCS_REVIEW.md) | 2026-12-21 | 本次文档审阅记录与勘误 |

## 口径与优先级

- 实现事实：源码与构建文件（`gradle/libs.versions.toml`、各 `build.gradle.kts`）为准。
- 验证事实：最新一次可复现的 [CORE_VALIDATION.md](CORE_VALIDATION.md) / [NETWORK_VALIDATION.md](NETWORK_VALIDATION.md) 记录为准。
- 设计约束：[DESIGN_SPEC.md](DESIGN_SPEC.md) ＞ [ARCHITECTURE.md](ARCHITECTURE.md)（同主题以 DESIGN_SPEC 为准）。
- 历史文档（带「历史评审」「计划快照」「调研快照」标记的文件）只作背景，不作为当前行为依据。
