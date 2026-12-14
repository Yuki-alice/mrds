# 工作区技能

本项目的 Agent Skills 维护在 `.agent/skills/<技能名>/SKILL.md`。按当前任务选用相关技能，先读 `SKILL.md`，再按需读取同一目录下的参考资料或脚本。

- `.agents/skills` 是 Codex、Antigravity 等代理的工作区发现入口。
- `.claude/skills` 是 Claude Code 的工作区发现入口。

两个入口都是指向 `.agent/skills` 的相对目录链接。新增或编辑技能时，使用 `.agent/skills` 中的源文件。

## 技能分层与路由（精简集）

当前保留 16 个技能（其余归档到 `E:\mrds\.skills-parked\`，可随时移回 `.agent/skills/` 恢复）。

- **实现主权威（Compose/CMP 代码形态）**：`compose`（入口）→ `compose-architecture` / `compose-feature` / `compose-ui` / `compose-data` / `compose-platform` / `compose-project`。MVI/BaseViewModel、Koin、状态、错误层、模块图、Nav3 用法、Room、DTO 映射以它为准。
- **设计**：`material-3`（组件实现，含 M3 Expressive）。
- **专项**：`navigation-3`（Nav3 API）、`adaptive`（自适应/insets/播放进度恢复）、`jetpack-compose-performance`（帧/重组）、`testing-setup`（测试策略）、`kotlin-multiplatform-libraries-expert`（依赖版本/target 核验）。
- **任务补充（仅命中具体任务时加载）**：`kmp-build-failure-triage`（构建/链接/Xcode 报错分诊）、`kmp-xcframework-distribution`（Shared.framework / XCFramework 分发）、`kmp-secure-storage`（Keystore / Keychain / KVault 凭证）。

规则：
1. Compose/CMP 代码任务先加载 `compose`，由其路由；其他技能做参考，不覆盖其 house style。
2. 同主题以"实现主权威/专项"为准；`kmp-*` 任务补充只在具体任务（构建失败、XCFramework、安全存储）命中时加载。
3. 依赖新增/升级用 `kotlin-multiplatform-libraries-expert`（klibs.io）核验版本与 target。

> 归档说明：footguns 审计层、其余 Kushpawan 任务技能、`edge-to-edge`、`material-design-3-ui` 等已移至 `E:\mrds\.skills-parked\`，不在发现路径内；需要哪一项就把对应目录移回 `.agent/skills/`。若之后仍觉偏多，可继续按此白名单方式精简。
