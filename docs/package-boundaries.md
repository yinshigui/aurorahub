# AuroraHub 包边界约定表（M1 / R01）

> 本文件是 Code Review 与自动检查的共同依据。单 Gradle 模块 `:composeApp` 不做物理拆分，
> 以「逻辑分层 + 包级边界 + 机检守护」治理，对应 PRD R01 与架构设计 T01。
> 自动检查入口：`./gradlew detekt`（内含 `checkArchitecture` 前置任务）；CI 的 `quality` job 每次 PR 必跑。

## 1. 分层与允许依赖方向

| 层 | 包 / 源集 | 允许依赖 | 禁止依赖 |
|---|---|---|---|
| L5 应用装配 | `com.aurorahub.app.App`、各平台入口（`MainActivity` / `Main`） | L4、L3、L2、L1、Koin、平台 SDK | 无 |
| L4 UI | `com.aurorahub.app.ui.**`（`feature` / `components` / `navigation` / `theme`） | L3、L2 抽象、L1 的 `expect` 声明、Compose / Navigation | 具体平台类、反向写文件 |
| L3 领域与数据 | `com.aurorahub.app.core.data.**`、`core.source.**`、`core.store.**` | L2、L1 抽象、同层单向（`data → source → store`） | `ui.**`、具体平台类、L3 内部环路 |
| L2 基础设施 | `com.aurorahub.app.core.network.**`、`core.di.**`、`core.log.**` | L1 抽象、第三方网络/序列化库 | `ui.**`、`core.data.**`、`core.source.**`、`core.store.**`、具体平台类 |
| L1 平台抽象 | `com.aurorahub.app.core.platform.**`、`core.player.**`、`CharsetDecode` 的 expect/actual | 平台 SDK（仅 actual 文件） | `ui.**`、业务层 |

依赖铁律：**上层 → 下层单向**。`core.*` 不得 import `ui.*`；`commonMain` 不得 import 平台具体类。

## 2. 平台具体类黑名单（commonMain / commonTest 适用）

以下前缀出现在 `commonMain` 或 `commonTest` 的 import 中即判定违规：

- `android.` / `androidx.activity.` / `java.` / `javax.` / `kotlinx.browser.` / `org.w3c.dom.`
- `platform.Foundation` / `platform.UIKit` / `platform.Security`（Kotlin/Native 平台包）
- `uk.co.caprica.`（vlcj，Desktop 专用）
- `com.aurorahub.app.platform.AndroidPlatform`（隐式全局状态，见 D13）
- `coil3.network.okhttp` / `coil3.network.darwin` / `io.ktor.client.okhttp` / `io.ktor.client.darwin`（各端引擎只能在自己的 sourceSet 引入）

例外：`androidx.compose.*`、`androidx.navigation.*`、`androidx.lifecycle.*` 属于 KMP 多平台 API，允许在 `commonMain` 使用。

## 3. 检查手段与分工

| 手段 | 检查内容 | 违规后果 |
|---|---|---|
| `config/detekt.yml` 的 `ForbiddenImport` | `commonMain` / `commonTest` 直接 import 平台具体类 | `./gradlew detekt` 失败 |
| `:composeApp:checkArchitecture`（Gradle 任务，源码文本扫描） | ① `core.*` 不得 import `com.aurorahub.app.ui.*`；② `commonMain` 不得 import 第 2 节黑名单；③ `core.log` 等 L2 不得反向依赖业务层 | 构建失败；`./gradlew detekt` 前置执行 |
| `commonTest/ArchitectureTest.kt` | 声明式包边界矩阵自洽性 + 核心公共 API 可在不接触 `ui.*` / 平台类的前提下从公共源集访问 | 单测失败 |

说明：KMP 的 `commonTest` 运行在 JVM/Wasm 上时没有可移植的「源码目录文件访问」能力，因此真正的文本级 import 扫描放在 Gradle 任务中完成（见 `composeApp/build.gradle.kts` 的 `checkArchitecture`），`commonTest` 承担可编译可运行的边界契约与 API 冒烟验证。两者与 detekt 一起构成三层守护。

## 4. 新增代码时的自检清单

1. 新文件放在正确的层/包；`core` 下新增顶层包需同步更新本表。
2. `commonMain` 里需要平台能力时，使用 `expect/actual`，不要直接 import 平台类。
3. 依赖通过 Koin 获取，不在 `commonMain` 直接构造平台实现。
4. 提交前执行 `./gradlew detekt :composeApp:desktopTest`。
