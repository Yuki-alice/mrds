# 网络与导航验证记录

2026-12-14，Windows、JDK 21、Desktop JVM、Ktor CIO。本机由 Meta Tunnel 提供合成 DNS 映射。实现细节见[架构说明](ARCHITECTURE.md#43-内容获取账号与线路)。

## 实网计时

[LiveWebsiteTest.feedTiming](../shared/src/jvmTest/kotlin/com/app/mrds/core/LiveWebsiteTest.kt) 每次创建临时索引库和空域名文件。首屏从并发读取首页与分类到两者解析成功，接着访问同一分类，再重复两种操作。计时不含 JVM 启动、建库、Compose 绘制和图片。毫秒数向下取整。

| 样本 | 空缓存首屏 | 首次分类 | 重访首页 | 重访分类 |
| --- | ---: | ---: | ---: | ---: |
| 修改前 | 9,219 ms | 717 ms | 1,085 ms | 451 ms |
| 首轮改造 | 1,331 ms | 723 ms | <1 ms | <1 ms |
| 发生重新选线的中间版本 | 1,813 ms | 8,143 ms | <1 ms | <1 ms |
| 缩短首次请求预算后 | 1,873 ms | 432 ms | <1 ms | <1 ms |
| 最终选线策略，第 1 次 | 4,438 ms | 1,534 ms | <1 ms | <1 ms |
| 最终选线策略，第 2 次 | 3,872 ms | 1,557 ms | <1 ms | <1 ms |

最后两次空缓存首页各发起 14 和 9 次 HTTP 请求，包含发布页、入口、并行探测和未完成就取消的尝试。首页数据与分类读取合并一次。首次分类均新增一次请求，无重试。两次重访均未增加请求数。最后一次关闭仓库与客户端后，只保留域名文件，再建客户端读取首页用时 4,859 ms，发起 11 次请求。缓存域名响应慢时仍会竞速，持久化地址不能保证加速。一次中间验证因合成 DNS 被拒而未产生计时，核对系统隧道路由后恢复。

**解读**　冷启动与重复读取有改善。最终两次首次分类比单次旧版样本慢，不能据此宣称首次分类加速。最后一次首次分类耗时中，1,553 ms 用于实际页面请求与解析。测量未控制远端负载、镜像、代理链路、系统 DNS 或 TLS 缓存，不能推导稳定的百分位数。

## 可重复回归

- [SiteDirectoryCommonTest](../shared/src/commonTest/kotlin/com/app/mrds/core/network/SiteDirectoryCommonTest.kt) 用 MockEngine 验证缓存域名快速返回时只取一次首页、慢节点和慢文章不阻塞其他请求、失活入口回退、切网复测、拒绝非公开 DNS、匿名请求及 4xx 不重放。
- [ContentCacheTest](../shared/src/commonTest/kotlin/com/app/mrds/core/network/ContentCacheTest.kt) 使用可注入时钟与受控挂起点，覆盖并发合并、单读者取消、LRU、TTL、后台更新、强制刷新、错误保留旧值和地址规则。
- [NavigationRetentionTest](../shared/src/jvmTest/kotlin/com/app/mrds/NavigationRetentionTest.kt) 使用离屏 Compose、实际 NavDisplay、响应式导航外壳、FeedViewModel 和计数仓库。列表使用固定高度测试项，详情为测试 ViewModel。首页滚至索引 24、偏移 11 px，切换下载和我的后返回，打开详情，切到双栏，再切到下载并返回，恢复窄窗后退出详情。断言首页只加载一次、每个条目只创建一个 ViewModel，并恢复原滚动位置。
- [FeedViewModelTest](../shared/src/jvmTest/kotlin/com/app/mrds/feature/feed/FeedViewModelTest.kt) 验证分类往返保留分页、主动刷新去重，以及重连时仅恢复失败的空页面。
- 网络设置页使用模拟指标在 360 × 660 和 960 × 660 的桌面离屏场景中检查。未测 Android 真机帧率、图片首帧或 iOS 运行时。

实网测试需要主动启用，普通测试不会访问站点。

```powershell
.\gradlew.bat :shared:jvmTest -PverifyWebsite --tests "*LiveWebsiteTest*" --console=plain
```

## 工程检查

下列全量命令最终构建成功。五组 XML 报告共 82 项测试，失败、错误和跳过各 0 项。数据库 JVM 4 项，解析器 JVM 5 项和 Android Host 4 项，共享模块 JVM 41 项和 Android Host 28 项。公共元数据、桌面编译和 Android Debug APK 均通过。

> 2026-12-21 复跑注记：上行为 12-14 当时的统计；在 macOS 复跑为 103 项、0 失败（core/database 4、core/parser jvm 5、core/parser androidHost 4、shared jvm 59、shared androidHost 31）。

```powershell
.\gradlew.bat :core:database:jvmTest :core:parser:jvmTest :core:parser:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :shared:compileCommonMainKotlinMetadata :desktopApp:compileKotlin :androidApp:assembleDebug --console=plain
```

此前一次全量运行中，下载归档单项修复后仍显示部分完成。随后单独连续运行该用例 100 次，未复现。已将模拟引擎的并发调用记录换成线程安全列表，新增视频任务完成状态断言。该次间歇性失败的原因尚未证实。

三个 Android 验证开关分别配合 `:androidApp:compileDebugKotlin` 编译。验证过程不启动 Apple 工具链。额外的 Compose 架构脚本在 Windows 下使用正斜杠路径运行，分层、契约、包、错误处理、占位符、语言资源、颜色和跨平台导入共八项通过。其余三项报告项目已有差异，保留了现有的跨模块 Room 实体可见性、Android 下载存储单例和 NavKey 手工多态注册方式。路由使用 `polymorphic(NavKey::class)` 和显式 `subclass`，检查脚本只识别 `subclassesOfSealed`。序列化行为由 [AppNavigationTest](../shared/src/commonTest/kotlin/com/app/mrds/navigation/AppNavigationTest.kt) 单独验证。

## 补充加固（Fake-IP 跨端兼容与抑制竞速风暴）

- **Fake-IP 跨端适配**：在 [NetworkPort](../shared/src/commonMain/kotlin/com/app/mrds/core/network/NetworkPort.kt) 提取 RFC 2544 判定 `isFakeIpAddress`（含 IPv4-mapped / NAT64，排除 `.0`/`.1`）；Desktop（[JvmNetwork](../shared/src/jvmMain/kotlin/com/app/mrds/core/network/JvmNetwork.kt)）、Android（[AndroidNetwork](../shared/src/androidMain/kotlin/com/app/mrds/core/network/AndroidNetwork.kt) 通过 `TRANSPORT_VPN` 与出站虚拟网卡核验）与 iOS（[IosNetwork](../shared/src/iosMain/kotlin/com/app/mrds/core/network/IosNetwork.kt) 通过 `getifaddrs` 活跃 `utun*` 核验）均在代理开启时安全放行 `198.18.0.0/15` Fake-IP，无 VPN/TUN 时仍严格拒绝非公网地址。
- **收敛冷启动竞速风暴**：[SiteDirectory](../shared/src/commonMain/kotlin/com/app/mrds/core/network/SiteDirectory.kt)、[PublicPages](../shared/src/commonMain/kotlin/com/app/mrds/core/network/PublicPages.kt) 与 [PublicHttpClient](../shared/src/commonMain/kotlin/com/app/mrds/core/network/PublicHttpClient.kt) 将缓存域名首请求保护窗口扩展为 `1,800 ms`（通过 `CompletableDeferred` 在快速失败/拒连时零等待立即唤醒备用线路），并将请求与探活超时放宽至与代理链路匹配（默认 `10,000 ms`、并发槽收口至 `3`），由 [SiteDirectoryCommonTest](../shared/src/commonTest/kotlin/com/app/mrds/core/network/SiteDirectoryCommonTest.kt) 补充覆盖。
