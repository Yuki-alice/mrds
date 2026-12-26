# 工作区技能

本项目的 Agent Skills 维护在 `.agent/skills/<技能名>/SKILL.md`。按当前任务选用相关技能，先读 `SKILL.md`，再按需读取同一目录下的参考资料或脚本。

- `.agents/skills` 是 Codex、Antigravity 等代理的工作区发现入口。
- `.claude/skills` 是 Claude Code 的工作区发现入口。

两个入口都是指向 `.agent/skills` 的相对目录链接。新增或编辑技能时，使用 `.agent/skills` 中的源文件。

## 技能分层与路由（精简集）

当前保留 20 个技能（16 个原有技能；`adaptive` 与 `jetpack-compose-performance` 已于 2026-12-26 通过官方 Android CLI 更新到最新版，并新装 4 个官方技能；其余归档在 `E:\mrds\.skills-parked\`）。

- **实现主权威（Compose/CMP 代码形态）**：`compose`（入口）→ `compose-architecture` / `compose-feature` / `compose-ui` / `compose-data` / `compose-platform` / `compose-project`。MVI/BaseViewModel、Koin、状态、错误层、模块图、Nav3 用法、Room、DTO 映射以它为准。
- **设计**：`material-3`（组件实现，含 M3 Expressive）。
- **专项**：`navigation-3`（Nav3 API）、`adaptive`（自适应/insets/播放进度恢复）、`jetpack-compose-performance`（帧/重组）、`testing-setup`（测试策略）、`kotlin-multiplatform-libraries-expert`（依赖版本/target 核验）。
- **任务补充（仅命中具体任务时加载）**：`kmp-build-failure-triage`（构建/链接/Xcode 报错分诊）、`kmp-xcframework-distribution`（Shared.framework / XCFramework 分发）、`kmp-secure-storage`（Keystore / Keychain / KVault 凭证）。
- **官方 Android CLI 技能（2026-12-26 安装）**：`android-cli`（官方 `android` CLI 使用说明）、`play-policy-insights`（Google Play 政策审核）、`anr-audit-and-fix`（ANR 扫描与堆栈分诊）、`navigation-event`（NavigationEvent / NavigationBackHandler 返回手势拦截，遵循 `navigation-3` 与 `compose` 的优先返回约束）。

规则：
1. Compose/CMP 代码任务先加载 `compose`，由其路由；其他技能做参考，不覆盖其 house style。
2. 同主题以"实现主权威/专项"为准；`kmp-*` 任务补充只在具体任务（构建失败、XCFramework、安全存储）命中时加载。
3. 依赖新增/升级用 `kotlin-multiplatform-libraries-expert`（klibs.io）核验版本与 target。
4. `adaptive` 为 Android 通用版指南：涉及 `NavigationSuiteScaffold` 等尚未在 JetBrains CMP `material3-adaptive:1.3.0` 发布的组件时，以本仓库 KMP 实际可用 API 与已批准方案为准，保留 `AdaptiveNavShell` 壳。

> 本机 Android CLI 安装在 `%USERPROFILE%\AppData\AndroidCLI\android.exe`（已加入用户 PATH）。后续增删技能用 `android.exe --no-metrics skills add <skill> --agent=common --project=E:\mrds` 并放入 `.agent/skills/` 源目录，保持与 `.agents/skills` / `.claude/skills` junction 同步。

> 归档说明：footguns 审计层、其余 Kushpawan 任务技能、`edge-to-edge`、`material-design-3-ui` 等已移至 `E:\mrds\.skills-parked\`，不在发现路径内；需要哪一项就把对应目录移回 `.agent/skills/`。若之后仍觉偏多，可继续按此白名单方式精简。
