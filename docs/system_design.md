# AuroraHub（极光盒）架构规划与演进任务拆解

> 文档类型：基于现有真实代码的架构评审 + 演进规划（非从零设计）
> 架构师：高见远（Gao） · 面向：开发团队与主理人
> 代码基线：单提交 `09a34db`，`:composeApp` 单模块，52 个 Kotlin 源文件 / 约 4804 行
> 说明：本文所有结论均来自对 `composeApp/src` 下真实源码的逐文件核实，未臆造不存在的模块。团队角色职责与协作流程由主理人在最终汇编时补充，本文聚焦技术选型、模块职责/依赖、现状评估与任务拆解。

---

## 目录

- [第一部分：技术选型与模块划分](#第一部分技术选型与模块划分)
- [第二部分：各模块职责与依赖关系](#第二部分各模块职责与依赖关系)
- [第三部分：现状评估（优点与技术债）](#第三部分现状评估优点与技术债)
- [第四部分：分阶段任务拆解](#第四部分分阶段任务拆解)
- [第五部分：待明确事项](#第五部分待明确事项)
- [第六部分：团队角色、职责范围与协作流程](#第六部分团队角色职责范围与协作流程)
- [附录：关键 Mermaid 图索引](#附录关键-mermaid-图索引)

---

# 第一部分：技术选型与模块划分

## 1.1 项目定位与形态

AuroraHub 是一个 **Kotlin Multiplatform + Compose Multiplatform 的跨端聚合阅读/视听应用**，一套 `commonMain` 代码覆盖四端：

| 目标平台 | sourceSet | 产物形态 | 入口 |
|---|---|---|---|
| Android | `androidMain` | Debug APK（minSdk 24 / targetSdk 36 / compileSdk 37） | `MainActivity.kt` |
| Desktop(JVM) | `desktopMain` | Deb / Msi / Dmg 原生安装包（JVM 17） | `Main.kt` |
| iOS | `iosMain` | 静态 framework（iosArm64 / iosSimulatorArm64） | `AuroraHubApp.swift` 壳工程 |
| Web | `wasmJsMain` | wasmJs 可执行产物（`auroraHub.js`） | `Main.kt`（ComposeViewport） |

业务上以「内容源 + 规则引擎」为核心：内置 5 个演示源（HTML 规则源、JSONPath 源、data: 内嵌源），覆盖**小说 / 漫画 / 视频 / 直播**四大频道，具备列表、详情、阅读/播放、收藏、历史、书架、源管理等完整链路。

## 1.2 现有技术栈盘点与选型理由

以下全部来自 `gradle/libs.versions.toml` 与 `composeApp/build.gradle.kts` 的核实。

### 核心框架

| 技术 | 版本 | 用途 | 选型理由（结合代码实际） |
|---|---|---|---|
| Kotlin Multiplatform | 2.4.21 | 跨端共享代码基础 | 四端共用 `commonMain`， expect/actual 处理平台差异（播放器、文件系统、字符集解码），是目前唯一能用一套 Kotlin 覆盖 Android/iOS/JVM/Wasm 的方案 |
| Compose Multiplatform | 1.12.2 | 跨端声明式 UI | 四端共用 `App()` 及全部 Composable；`HorizontalPager`、`LazyVerticalGrid`、`Material3` 均跨端可用 |
| Material3 | （Compose 内置） | 设计系统 | `AuroraTheme` 基于 `darkColorScheme/lightColorScheme` 定义极光配色，UI 组件统一使用 `MaterialTheme` |
| Jetpack Navigation Compose (KMP) | 2.10.0 | 路由导航 | `org.jetbrains.androidx.navigation:navigation-compose`，用 `@Serializable data class` 类型安全参数 + `toRoute()`；因历史/收藏用字符串路由，额外在 `Routes.parseRoute()` 做字符串→类型参数转换 |

### 依赖注入与异步

| 技术 | 版本 | 用途 | 选型理由 |
|---|---|---|---|
| Koin | 4.2.2 | 依赖注入 | `core/di/AppModule.kt` 用 `module { single {} }` 注册 8 个单例；`KoinApplication` 在 `App()` 组合根装配，`@Composable` 内用 `getKoin().get<T>()` 取依赖。Koin 纯 Kotlin、无注解处理器，KMP 友好度高 |
| kotlinx-coroutines | 1.11.0 | 异步与响应式 | 仓储 `suspend` 函数、UI `LaunchedEffect/rememberCoroutineScope`、`LocalStore` 的 `StateFlow` 均基于协程 |
| kotlinx-datetime | 0.8.0 | 跨平台时间 | UI 用 `Clock.System.now().toEpochMilliseconds()` 打历史时间戳（`kotlin.time.Clock`），datetime 库为跨端时间处理预留 |

### 网络与数据

| 技术 | 版本 | 用途 | 选型理由 |
|---|---|---|---|
| Ktor Client | 3.6.1 | 跨平台 HTTP | `Http.kt` 用 `HttpClient` + `HttpTimeout`，各端切换引擎：OkHttp(Android/Desktop)、Darwin(iOS)、ktor3-fetch(Wasm) |
| Coil | 3.6.3 | 跨平台图片加载 | `CoverImage` 用 `AsyncImage`；各端网络引擎 okhttp/darwin/ktor3 分离，Wasm 端在 `Main.kt` 显式注册 `KtorNetworkFetcherFactory` |
| KSoup | 0.2.6 | 跨平台 HTML 解析 | `HtmlSelect` 基于 `Ksoup.parse()`，是 Jsoup 的 KMP 移植，支撑 legado 风格 CSS/链式选择器 |
| kotlinx-serialization-json | 1.13.0 | 序列化 | 实体与源模型全部 `@Serializable`；用途有三：①规则引擎解析 JSON 上下文 ②`LocalStore` 文件持久化 ③Navigation 类型安全路由参数 |
| Okio | 3.18.2 | 跨平台文件 IO | `LocalStore` 用 `okio.FileSystem` 读写 JSON；Wasm 端以 `LocalStorageFileSystem` 模拟同一抽象，实现存储层跨端统一 |

### 平台播放器（expect/actual 差异实现）

| 平台 | 方案 | 版本 | 选型理由 |
|---|---|---|---|
| Android | Media3 ExoPlayer + PlayerView | 1.11.1 | Android 原生最佳 HLS/MP4 支持，`AndroidView` 承载 |
| Desktop | vlcj `EmbeddedMediaPlayerComponent` + SwingPanel | 4.12.1 | JVM 端 ffmpeg 能力最强；`runCatching` 失败时降级 `SimulatedPlayer` |
| iOS | AVPlayer + AVPlayerLayer + UIKitView | 系统 AVFoundation | iOS 原生方案，无额外依赖 |
| Wasm | HTML5 `<video>` + HtmlElementView | 浏览器原生 | 复用浏览器解码；初始 muted 规避自动播放策略 |
| 公共 | `SimulatedPlayer` + `PlayerState` | — | 无解码器环境的统一降级方案，保证任何端都有可交互播放界面 |

### 构建与工程

| 技术 | 版本 | 说明 |
|---|---|---|
| Android Gradle Plugin | 9.5.2 | 配合 compileSdk 37；已通过 `android.builtInKotlin=false`、`android.newDsl=false`、`android.suppressUnsupportedCompileSdk=37` 做 AGP9 过渡兼容 |
| Gradle Toolchains | foojay-resolver 1.0.0 | 自动解析 JDK 17 |
| XcodeGen | （外部工具） | `iosApp/project.yml` 生成 Xcode 工程，framework 静态链接（`embed: false`） |
| GitHub Actions | — | `build.yml` 覆盖 Android / Desktop(三系统) / iOS(编译验证) |

> ⚠️ 关键观察：`lifecycle-viewmodel-compose`（2.11.0）在版本目录中**已声明但未被任何 sourceSet 引入依赖**。这意味着当前架构**没有 ViewModel / Presentation 层**——这是后文架构演进的核心着力点（见 T07）。

## 1.3 当前物理结构：单模块

```
aurorahub/
├── settings.gradle.kts              # rootProject.name = "AuroraHub"; include(":composeApp")
├── build.gradle.kts                 # 仅声明插件（apply false）
├── gradle/libs.versions.toml        # 统一版本目录
├── gradle.properties                # AGP9 过渡 flag / JVM 参数
├── .github/workflows/build.yml      # CI
├── composeApp/                      # 唯一 Gradle 模块
│   ├── build.gradle.kts             # 全部 target / sourceSet / 依赖 / 打包配置
│   └── src/
│       ├── commonMain/...           # 共享业务与 UI（约 80% 代码）
│       ├── androidMain/...          # Android 入口 + 3 类 actual
│       ├── desktopMain/...          # Desktop 入口 + 2 类 actual + desktopTest
│       ├── iosMain/...              # 2 类 actual
│       ├── wasmJsMain/...           # Wasm 入口 + 3 类 actual + index.html
│       └── desktopTest/...          # 唯一测试文件 RuleEngineTest.kt
└── iosApp/                          # Swift 壳工程（XcodeGen）
    ├── project.yml
    └── iosApp/{AuroraHubApp.swift, ContentView.swift, Info.plist}
```

**核实修正（相对主理人初勘）**：
- `Entities.kt` 实际位于 `core/data/model/Entities.kt`（非 `core/data/Entities.kt`）；
- `Source.kt` 实际位于 `core/source/model/Source.kt`（非 `core/source/Source.kt`）；
- 存在 `wasmJsMain/resources/index.html`（Wasm 宿主页），初勘未提及；
- 版本目录中 `lifecycle-viewmodel-compose` 已声明但未引入；`kotlinx-datetime` 已引入。

## 1.4 逻辑模块（分层）划分

虽是单 Gradle 模块，代码已呈现清晰的**五层逻辑架构**：

```
┌──────────────────────────────────────────────────────────────┐
│ L5 应用装配层   App.kt（KoinApplication / Theme / NavHost）    │
│                 各平台入口 MainActivity / Main / Swift 壳      │
├──────────────────────────────────────────────────────────────┤
│ L4 UI 层        ui/feature/{home,discover,mine,novel,comic,   │
│                 video,live} · ui/components · ui/navigation   │
│                 · ui/theme           （当前无 ViewModel 层）   │
├──────────────────────────────────────────────────────────────┤
│ L3 领域/数据层  core/data/{Repositories, model, BuiltinData}  │
│                 core/source/{SourceManager, BuiltinSources,   │
│                 model, rule/*}                                │
│                 core/store/LocalStore                         │
├──────────────────────────────────────────────────────────────┤
│ L2 基础设施层   core/network/{Http, UrlResolver, CharsetDecode}│
│                 core/di/AppModule                             │
├──────────────────────────────────────────────────────────────┤
│ L1 平台抽象层   expect/actual：AppDirs · CharsetDecode ·      │
│                 Player(PlayerSurface) · LocalStorageFileSystem│
└──────────────────────────────────────────────────────────────┘
依赖方向：上层 → 下层（单向）；同层通过接口/模型协作；严禁下层反向依赖上层
```

各逻辑模块一句话职责：

| 层 | 模块 | 职责 |
|---|---|---|
| L1 | `core/platform` | 提供应用私有目录与文件系统抽象（`appDataDir` / `appFileSystem`） |
| L1 | `core/network/CharsetDecode` | 字符集解码平台实现（Android/Desktop 全字符集，iOS/Wasm 仅 UTF-8） |
| L1 | `core/player` | 播放器 surface 平台实现 + 公共 `PlayerState` 与 `SimulatedPlayer` |
| L1(wasm) | `core/store/LocalStorageFileSystem` | 用 localStorage 模拟 okio FileSystem |
| L2 | `core/network/Http` | 统一 UA/Referer/超时，支持 `data:` 伪协议零网络演示 |
| L2 | `core/network/UrlResolver` | 相对 URL 绝对化（协议相对/根相对/`../` 回溯） |
| L2 | `core/di/AppModule` | 8 个单例的依赖装配图 |
| L3 | `core/source/model` | 内容源与规则的数据模型（类 legado 书源简化版） |
| L3 | `core/source/rule` | 规则引擎：JSONPath-lite / HTML 链式选择器 / 模板 / 正则 / 备选 |
| L3 | `core/source/SourceManager` | 内置源 + 自定义源合并、启停过滤、频道首源选择 |
| L3 | `core/source/BuiltinSources` | 5 个内置演示源定义 |
| L3 | `core/data/model` | 领域实体（Book/Chapter/Comic/Video/Live/History/ReaderSettings） |
| L3 | `core/data/Repositories` | 4 个仓储：源规则抓取解析 + 内存缓存 + BuiltinData 兜底 |
| L3 | `core/data/BuiltinData` | 解析失败时的静态兜底数据，保证 UI 不空白 |
| L3 | `core/store/LocalStore` | 收藏/历史/进度/设置/自定义源的 StateFlow + JSON 文件持久化 |
| L4 | `ui/feature/*` | 7 个业务页面族，直接经 Koin 取仓储/Store 并用 Composable 状态驱动 |
| L4 | `ui/components` `ui/theme` `ui/navigation` | 通用组件、主题、类型安全路由与字符串路由解析 |
| L5 | `App.kt` + 平台入口 | 组合根与端侧启动 |

## 1.5 是否需要物理拆 Gradle 模块：建议与理由

**结论：当前不建议立即拆模块；采用「逻辑分层 + 包级边界约束 + 架构守护测试」的渐进治理，待触发条件出现再分步拆分。**

理由（基于实际规模与团队成本权衡）：

1. **规模尚未越过临界点**：4804 行、单模块、无编译瓶颈迹象。KMP 拆模块需为每个 module 重复配置 4 个 target + sourceSets + 依赖，配置复杂度与构建图维护成本会陡增。
2. **依赖方向目前是干净的单向流**：`App → ui → core.data/source → core.network → 平台`，没有发现循环依赖或跨层反向引用。既然逻辑边界清晰，先用规范固化即可。
3. **拆分会放大平台 expect/actual 碎片**：播放器/文件系统/解码的 actual 实现散在 4 个 sourceSet，若拆成 `:core:*` 多模块，每个模块都要各自声明 actual，迁移成本高、收益低。
4. **测试与 CI 是更紧迫的短板**：当前仅 1 个测试文件、CI 无 Wasm 验证。相比拆模块，补齐质量门禁的 ROI 更高（见阶段一/四）。

**建议的治理手段（阶段一落地）**：
- 用 `detekt`/自定义 lint 规则禁止反向依赖（如 `core.*` 不得 import `ui.*`、`ui.*` 不得 import `androidMain/iosMain` 具体类）；
- 编写架构守护测试（`commonTest`），断言关键类只依赖允许的包；
- 在 `docs/` 维护包边界约定表，Code Review 对照。

**未来的拆分触发条件（满足任一即评估）**：
- 代码量翻倍（>10k 行）或 `core.source.rule` 需要独立发布/复用；
- 多团队并行导致 `composeApp` 目录频繁冲突；
- 增量编译时间显著影响开发效率；
- 出现需要独立版本管理的子系统（如规则引擎 SDK 化）。

**届时建议的拆分目标（预留，不在本期执行）**：

```
:core:model   ← 实体与源模型
:core:network ← Http / UrlResolver / CharsetDecode
:core:source  ← SourceManager / BuiltinSources / rule/*
:core:store   ← LocalStore / LocalStorageFileSystem
:ui:common    ← components / theme / navigation
:app          ← App.kt + 各平台入口（保持 com.android.application）
```

---

# 第二部分：各模块职责与依赖关系

## 2.1 分层依赖总览（Mermaid）

> 图文件：`docs/architecture.mermaid`

```mermaid
graph TD
    subgraph L5["L5 应用装配层"]
        APP["App.kt<br/>KoinApplication/Theme/NavHost"]
        ENTRY["平台入口<br/>MainActivity/Main/Swift壳"]
    end
    subgraph L4["L4 UI 层（无 ViewModel）"]
        FEAT["ui/feature/*<br/>home/discover/mine/novel<br/>comic/video/live"]
        UICOMP["ui/components·theme·navigation"]
    end
    subgraph L3["L3 领域与数据层"]
        REPO["core/data<br/>4*Repository·model·BuiltinData"]
        SOURCE["core/source<br/>SourceManager·BuiltinSources·rule/*"]
        STORE["core/store<br/>LocalStore"]
    end
    subgraph L2["L2 基础设施层"]
        HTTP["core/network<br/>Http·UrlResolver"]
        DI["core/di AppModule"]
    end
    subgraph L1["L1 平台抽象层 expect/actual"]
        PLAT["AppDirs·CharsetDecode<br/>PlayerSurface·LocalStorageFS"]
    end

    ENTRY --> APP
    APP --> FEAT
    APP --> DI
    FEAT --> UICOMP
    FEAT -->|"getKoin().get"| REPO
    FEAT -->|"getKoin().get"| STORE
    FEAT -->|"getKoin().get"| SOURCE
    REPO --> SOURCE
    REPO --> HTTP
    REPO --> STORE
    SOURCE --> STORE
    SOURCE --> HTTP
    HTTP --> PLAT
    STORE --> PLAT
    FEAT -.->|"PlayerSurface"| PLAT
    DI -.->|"装配单例"| REPO
    DI -.-> SOURCE
    DI -.-> STORE
    DI -.-> HTTP

    classDef l5 fill:#7C6BFF,color:#fff
    classDef l4 fill:#22D3EE,color:#000
    classDef l3 fill:#FF7EB6,color:#000
    classDef l2 fill:#F59E0B,color:#000
    classDef l1 fill:#9AA3B5,color:#000
    class APP,ENTRY l5
    class FEAT,UICOMP l4
    class REPO,SOURCE,STORE l3
    class HTTP,DI l2
    class PLAT l1
```

**依赖铁律**：
- ✅ 允许：`App → UI → (data/source/store) → network → 平台抽象`；UI 只通过 Koin 接口取 L3 对象。
- ❌ 禁止：L1/L2/L3 反向 import `ui.*` 或具体平台类（如 `core` 引用 `MainActivity`、`AndroidPlatform`）；L3 之间不得出现环路（当前 `SourceManager → LocalStore` 单向，`Repositories → SourceManager/LocalStore` 单向，健康）。
- ⚠️ 例外说明：`AppModule` 直接调用 `appFileSystem()/appDataDir()`（L2→L1）属允许的向下依赖；`AndroidPlatform.filesDir` 由 `MainActivity` 写入，`AppDirs.android.kt` 读取，是 L5→L1 的一处**隐式反向耦合**，建议后续改为在入口统一注入（见 T10）。

## 2.2 核心类关系（classDiagram）

> 图文件：`docs/class-diagram.mermaid`

```mermaid
classDiagram
    class App {
        +@Composable App()
    }
    class AppModule {
        +Module appModule
    }
    class Http {
        +HttpClient client
        +getBytes(url, referer, timeoutMs) ByteArray
        +getText(url, charset, referer) String
        +decodeBytes(bytes, charset) String~expect~
    }
    class UrlResolver {
        +resolve(baseUrl, ref) String
    }
    class RuleEngine {
        -Http http
        +Ctx(element, json, baseUrl)
        +fetchCtx(url, charset, referer) Ctx
        +ctxFrom(text, url) Ctx
        +evalString(rule, ctx, vars) String
        +evalNodes(rule, ctx) List~Ctx~
        +evalStrings(rule, ctx, vars) List~String~
        +evalUrl(rule, ctx, vars) String
        +buildUrl(template, vars) String
    }
    class JsonPathLite {
        +query(root, path) List~JsonElement~
        +str(el) String
    }
    class HtmlSelect {
        +parse(html) Document
        +select(root, chain) List~Element~
        +evaluate(el, op, baseUrl) String
    }
    class ContentSource {
        +String id
        +String name
        +String baseUrl
        +String charset
        +Boolean enabled
        +NovelSource? novel
        +ComicSource? comic
        +VideoSource? video
        +LiveSource? live
    }
    class SourceManager {
        -LocalStore store
        +Flow~List~ContentSource~~ sourcesFlow
        +enabledSources() List~ContentSource~
        +byId(id) ContentSource?
        +firstNovel/Comic/Video/Live() ContentSource?
    }
    class BuiltinSources {
        +List~ContentSource~ all
    }
    class LocalStore {
        -FileSystem fs
        -String baseDir
        +StateFlow~List~MediaHistoryItem~~ history
        +StateFlow~List~MediaHistoryItem~~ favorites
        +StateFlow~Map~String,Int~~ progress
        +StateFlow~ReaderSettings~ readerSettings
        +StateFlow~List~ContentSource~~ customSources
        +StateFlow~Set~String~~ disabledSourceIds
        +addHistory/clearHistory()
        +toggleFavorite/isFavorite()
        +setProgress/getProgress()
        +addCustomSource/removeCustomSource()
    }
    class Repository {
        <<abstract 概念>>
        +explore/search/detail/toc/content()
        -mutableMapOf 内存缓存
    }
    class NovelRepository
    class ComicsRepository
    class VideosRepository
    class LivesRepository
    class BuiltinData {
        +novels/comics/videos/liveRooms
        +novelById/comicById/videoById/liveById()
    }
    class PlayerState {
        +StateFlow~Boolean~ playing
        +StateFlow~Long~ positionMs
        +StateFlow~Long~ durationMs
        +StateFlow~Boolean~ simulated
        +seekHandler
        +toggle()/seekTo()/update()
    }
    class PlayerSurface {
        <<expect/actual @Composable>>
        +PlayerSurface(url,isLive,poster,state,modifier)
    }
    class SimulatedPlayer {
        +@Composable SimulatedPlayer()
    }
    class MediaHistoryItem {
        +Kind kind
        +String sourceId
        +String id
        +String detailRoute
        +Long timestamp
    }

    App --> AppModule : 装配
    AppModule --> Http
    AppModule --> RuleEngine
    AppModule --> LocalStore
    AppModule --> SourceManager
    AppModule --> Repository
    Http --> RuleEngine : 提供字节
    Http ..> UrlResolver : 使用
    RuleEngine --> JsonPathLite
    RuleEngine --> HtmlSelect
    RuleEngine --> UrlResolver
    SourceManager --> LocalStore
    SourceManager --> BuiltinSources
    Repository --> Http
    Repository --> RuleEngine
    Repository --> SourceManager
    Repository --> BuiltinData : 失败兜底
    Repository --> MediaHistoryItem : 产出模型
    LocalStore --> MediaHistoryItem : 持久化
    LocalStore --> ContentSource : 持久化自定义源
    PlayerSurface --> PlayerState
    PlayerSurface ..> SimulatedPlayer : 平台无解码器时降级
```

## 2.3 关键调用链（sequenceDiagram）

以「用户打开小说详情 → 加入历史 → 进入阅读器翻章」为例，覆盖仓储抓取、规则求值、兜底与持久化。

> 图文件：`docs/sequence-diagram.mermaid`

```mermaid
sequenceDiagram
    actor U as 用户
    participant App as App.kt/NavHost
    participant Screen as NovelDetailScreen
    participant Repo as NovelRepository
    participant SM as SourceManager
    participant RE as RuleEngine
    participant HTTP as Http
    participant Store as LocalStore

    U->>App: 点击小说卡片 (Routes.novelDetail)
    App->>Screen: 组合 NovelDetailArgs(sourceId,bookId)
    Screen->>Repo: detail(sourceId, bookId)
    Repo->>Repo: cachedBook(bookId) 查内存 listCache
    alt 命中缓存
        Repo->>Repo: enrich(cached) 补全详情
    else 未命中
        Repo->>SM: byId(sourceId)
        SM-->>Repo: ContentSource(含 novel.detail 规则)
        Repo->>RE: fetchCtx(bookId, charset)
        RE->>HTTP: getBytes(url, referer)
        HTTP-->>RE: ByteArray
        RE->>RE: decodeBytes + ctxFrom 识别 JSON/HTML
        RE-->>Repo: Ctx
        Repo->>RE: evalString/evalUrl(name/author/cover/intro)
        RE-->>Repo: 字段值
    end
    alt 解析异常/源不可达
        Repo->>Repo: runCatching.getOrElse → BuiltinData.novelById()
    end
    Repo-->>Screen: BookInfo
    Screen->>Repo: toc(sourceId, book)
    Repo-->>Screen: List~ChapterInfo~ (tocCache / 兜底)
    Screen->>Store: addHistory(MediaHistoryItem)
    Store->>Store: 更新 _history StateFlow + 写 history.json
    Screen-->>U: 渲染详情与目录

    U->>App: 点击「开始阅读」
    App->>Screen: 组合 NovelReaderScreen(chapterIndex)
    Screen->>Repo: content(sourceId, book, chapter)
    Repo->>RE: fetchCtx(chapter.url) + evalStrings(contentList)
    RE-->>Repo: paragraphs（含最多 3 页分页跟随）
    Repo-->>Screen: NovelChapterContent
    Screen->>Store: setProgress("novel:sourceId:id", idx)
    Screen-->>U: PagedReader/VerticalReader 渲染正文
```

## 2.4 共享约定（工程师需共同遵守）

| 约定 | 内容 |
|---|---|
| 包名 | 统一 `com.aurorahub.app`，子包 `core.{di,network,data,store,source,player,platform}` / `ui.{feature,components,navigation,theme}` |
| 依赖获取 | 一律经 Koin：`getKoin().get<T>()`；禁止在 `commonMain` 直接 new 平台类 |
| 实体定义 | 所有跨层数据类加 `@Serializable`，放 `core/data/model`（领域实体）或 `core/source/model`（源配置），只含数据与默认值，不含行为 |
| 网络访问 | 统一走 `Http.getBytes/getText`；新源必须声明 `charset`；URL 拼接统一用 `UrlResolver.resolve` 或 `RuleEngine.evalUrl` |
| 规则语法 | legado 兼容子集：`$.a.b[*]` / `css:sel@text` / `class.x@tag.y@href` / `##正则##` / `{{key}}` / `A||B` / `A&&B`，详见 `RuleEngine` 文件头注释 |
| 兜底策略 | 仓储解析失败统一 `runCatching` 后回退 `BuiltinData`，保证 UI 不空白；**演进方向是让错误可见**（见 T06） |
| 状态管理 | 当前 UI 用 `mutableStateOf/StateFlow`；持久化状态统一收口在 `LocalStore`，UI 不直接读写文件 |
| 历史条目 | `MediaHistoryItem.Kind` 与 `detailRoute` 前缀（`novel/`,`comic/`,`video/`,`live/`）强绑定，新增频道需同步 `kindOf()` |
| 平台差异 | 只通过 `expect/actual` 暴露；actual 实现禁止被 `commonMain` 直接 import |
| 时间 | 统一用 `Clock.System.now().toEpochMilliseconds()` 存 Long 时间戳 |

---

# 第三部分：现状评估（优点与技术债）

## 3.1 架构优点（值得保留）

1. **一套代码四端覆盖度高**：`commonMain` 承载绝大部分业务与 UI，平台层仅 5 类 expect/actual，抽象面小且边界清晰。
2. **规则驱动的内容源架构有扩展性**：`ContentSource` 数据模型 + `RuleEngine` 让"新增内容源"无需改业务代码，类 legado 设计方向正确；HTML/JSON/data: 三类源均已验证。
3. **依赖方向整体单向、无循环**：`App→UI→data/source/store→network→platform`，Koin 集中装配，便于替换实现。
4. **失败兜底保证演示体验**：`BuiltinData` + `runCatching` 让任何网络异常下 UI 都有内容，适合演示/教学场景。
5. **播放体验有统一降级路径**：`PlayerState` + `SimulatedPlayer` 让无解码器环境（如 CI、受限桌面）仍可交互。
6. **类型安全路由 + 字符串路由双通道**：`@Serializable Args` 与 `Routes.parseRoute()` 兼顾了类型安全与"从历史记录字符串跳转"的灵活需求。
7. **CI 已有三端覆盖**：Android 打包、Desktop 三系统打包、iOS 双 target 编译验证均已配置。

## 3.2 主要技术债与风险点（后续任务依据）

| # | 风险点 | 证据（真实代码） | 影响 | 关联任务 |
|---|---|---|---|---|
| D1 | **缺失 ViewModel/Presentation 层** | `lifecycle-viewmodel-compose` 声明但 build.gradle.kts 未引入；各 Screen 用 `getKoin()` + `mutableStateOf` + `LaunchedEffect` 直接编排业务 | 业务逻辑与 UI 强耦合，配置变更（旋转）状态丢失，无法独立单测 | T07 |
| D2 | **4 个 Repository 大量重复** | `Repositories.kt` 中 explore/search/detail/fetchList/parseItems 四套近似实现 | 改动需四处同步，易不一致 | T04 |
| D3 | **内存缓存无并发/无失效** | `listCache/tocCache/pagesCache` 均为 `mutableMapOf`，无锁、无 TTL、无容量上限 | 并发写风险、内存增长、数据陈旧 | T04 |
| D4 | **规则引擎健壮性不足** | `evalWithRegex` 用 `indexOf("##")` 朴素切分（正则内含 `##` 会错乱）；`evalTemplate` 手写循环；`JsonPathLite` 仅支持字段/索引/`[*]`，无过滤/递归；规则正则来自不可信源，存在 ReDoS 风险 | 复杂源解析失败、潜在卡顿/异常 | T05 |
| D5 | **错误被兜底掩盖，用户无感知** | 仓储普遍 `runCatching{}.getOrNull() ?: BuiltinData.*`；`ErrorBox` 组件已定义但基本未使用 | 无法区分"网络失败/解析失败/无数据"，排障困难 | T06 / T03 |
| D6 | **测试覆盖极低** | 仅 `desktopTest/RuleEngineTest.kt`（含 UrlResolverTest），只在 Ubuntu CI 跑；Repository/Store/UI/平台零测试 | 回归无保障，重构风险高 | T02 / T12 |
| D7 | **CI 缺口** | `build.yml` 无 Wasm 构建/编译验证；无 lint/静态分析；无测试覆盖率门槛；无 release 签名/混淆配置 | Wasm 端回归不可见，发布能力不足 | T02 / T13 |
| D8 | **平台能力不一致** | iOS/Wasm 解码仅 UTF-8（GBK/Big5 失效）；Wasm localStorage 有容量上限且模拟 FS 只实现部分方法（随机读写抛异常）；Wasm `<video>` DOM 层位于 Canvas 之上会拦截触控；Desktop 依赖 libvlc 原生库 | 中文 GBK 源在 iOS/Web 不可用，平台体验参差 | T10 / T11 |
| D9 | **iOS 播放器空安全** | `PlayerSurface.ios.kt` 中 `NSURL.URLWithString(url)!!` 强解包 | 非法/空 URL 直接崩溃 | T10 |
| D10 | **源码中的未完成交互** | `NovelReaderScreen` 中"目录"与"设置"两个入口都执行 `showSettings = !showSettings`（第 298/300 行），目录实际未实现；`VideoListScreen` 分类 chip 的 `clickable {}` 为空 | 用户可见功能缺口 | T08 |
| D11 | **内容合规风险** | 内置源抓取第三方站点（toscrape 教学站、dummyjson 测试 API、公共 HLS 测试流），均为演示用途；未来接真实源涉及版权/合规 | 上架与商业化风险 | 待明确事项 Q2 / T09 |
| D12 | **版本激进与兼容 flag** | compileSdk 37 + AGP 9.5.2 + Kotlin 2.4.21，靠 `suppressUnsupportedCompileSdk=37`、`builtInKotlin=false` 等 flag 过渡 | 升级维护与工具链不确定性 | T01 |
| D13 | **隐式全局状态** | `AndroidPlatform.filesDir` 为 `lateinit var`，由 MainActivity 在 `setContent` 前写入，供 `AppDirs.android` 读取 | 时序耦合，测试/多入口易出错 | T10 |
| D14 | **无日志/可观测性** | 无任何日志框架（无 napier/kermit），异常静默吞掉 | 线上/测试排障困难 | T03 |
| D15 | **直播互动为本地模拟** | `LiveRoomScreen` 的弹幕/聊天用 `Random` + `delay` 本地生成，关注状态仅内存 | 无真实互动，非产品级能力 | 待明确事项 Q9 |

---

# 第四部分：分阶段任务拆解

## 4.1 阶段总览与里程碑

| 阶段 | 主题 | 任务 | 优先级 | 里程碑 | 建议周期 |
|---|---|---|---|---|---|
| 阶段一 | 架构治理与基础设施 | T01–T03 | P0 | **M1**：分层基线 + 质量门禁可运行 | 第 1–2 周 |
| 阶段二 | 核心层加固 | T04–T06 | P0/P1 | **M2**：仓储与规则引擎稳定、错误可见 | 第 3–5 周 |
| 阶段三 | 业务模块完善 | T07–T09 | P1 | **M3**：UI 架构升级、交互缺口补齐 | 第 6–9 周 |
| 阶段四 | 质量与平台覆盖 | T10–T13 | P1/P2 | **M4**：四端质量达标、发布候选 | 第 10–12 周 |

> 周期仅为相对排期建议，实际以团队规模与决策结果为准。

## 4.2 任务清单（按依赖排序）

### 阶段一：架构治理与基础设施（P0）

**T01 — 建立分层包结构与依赖约束基线**
- 涉及文件：`docs/system_design.md`（本文）、`composeApp/build.gradle.kts`、新增 `config/detekt.yml`、新增 `composeApp/src/commonTest/.../ArchitectureTest.kt`、`core/**`（补充包级 `README` 或包注释）
- 依赖：无
- 优先级：P0
- 交付节点：M1
- 验收：detekt 配置接入 Gradle 并能执行；架构守护测试断言 `core.*` 不 import `ui.*`、`commonMain` 不 import 平台具体类；CI 可运行该检查。

**T02 — 补齐多端 CI 矩阵与质量门禁**
- 涉及文件：`.github/workflows/build.yml`、`gradle/libs.versions.toml`、`composeApp/build.gradle.kts`、新增 `composeApp/src/commonTest/kotlin/...`（统一测试源集）
- 依赖：T01
- 优先级：P0
- 交付节点：M1
- 验收：CI 新增 `wasmJs` 编译验证（`compileKotlinWasmJs` / `wasmJsBrowserDistribution`）；单测从 desktopTest 迁移或复制到 commonTest 并在 JVM+Wasm 运行；PR 必须通过 detekt + 单测方可合并。

**T03 — 引入日志/可观测性基础设施**
- 涉及文件：`composeApp/build.gradle.kts`、`gradle/libs.versions.toml`、`core/**`（替换静默 catch）、各平台入口 `MainActivity.kt`/`Main.kt`/Swift 壳
- 依赖：T01
- 优先级：P1
- 交付节点：M1
- 验收：引入 KMP 日志库（如 napier）；统一日志初始化入口；`Http`/`RuleEngine`/`Repository`/`LocalStore` 的关键异常有日志输出，不再静默吞掉。

### 阶段二：核心层加固（P0/P1）

**T04 — 仓储层重构：消除重复 + 线程安全缓存**
- 涉及文件：`core/data/Repositories.kt`、新增 `core/data/BaseRepository.kt`、`core/data/CachePolicy.kt`、`composeApp/src/commonTest/.../RepositoryTest.kt`
- 依赖：T02
- 优先级：P0
- 交付节点：M2
- 验收：抽取泛型基类统一 explore/search/parseItems 流程，四个仓储仅保留频道差异；缓存改为带 TTL + 容量上限 + 线程安全（如 `Mutex` 或 `ConcurrentHashMap` 抽象）；单测覆盖缓存命中/失效/兜底。

**T05 — 规则引擎健壮性加固**
- 涉及文件：`core/source/rule/RuleEngine.kt`、`JsonPathLite.kt`、`HtmlSelect.kt`、`commonTest/.../RuleEngineTest.kt`（扩充）
- 依赖：T02
- 优先级：P0
- 交付节点：M2
- 验收：修复 `##` 切分与模板解析的边界 bug；正则来自源规则时增加超时/危险模式防护（ReDoS）；`JsonPathLite` 增加过滤/递归支持的评估与测试；扩充异常输入、畸形 JSON/HTML、超长规则的单测。

**T06 — 统一结果模型与错误可见化**
- 涉及文件：新增 `core/data/Result.kt`（或 `Resource` 密封类）、`core/data/Repositories.kt`、`ui/components/Common.kt`、各 `ui/feature/*` 页面
- 依赖：T04, T05
- 优先级：P1
- 交付节点：M2
- 验收：仓储返回区分「成功/网络失败/解析失败/兜底数据」的结果类型；UI 接入 `ErrorBox` 展示错误态与重试；不再让兜底数据无声替代真实失败。

### 阶段三：业务模块完善（P1）

**T07 — 引入 ViewModel / Presentation 层**
- 涉及文件：`composeApp/build.gradle.kts`（引入 `lifecycle-viewmodel-compose`）、`core/di/AppModule.kt`、`ui/feature/**`（逐个 Screen 迁移）、新增 `ui/feature/*/*ViewModel.kt`
- 依赖：T06
- 优先级：P1
- 交付节点：M3
- 验收：至少完成 novel/comic/video/live 四个频道列表-详情-阅读/播放页的 ViewModel 化；UI 不再直接调用仓储编排业务；ViewModel 有独立单测；配置变更后状态保持。

**T08 — 补齐交互缺口与功能完善**
- 涉及文件：`ui/feature/novel/NovelScreens.kt`、`ui/feature/video/VideoScreens.kt`、`ui/feature/comic/ComicScreens.kt`、`ui/feature/live/LiveScreens.kt`、`ui/feature/mine/MineSubScreens.kt`
- 依赖：T07
- 优先级：P1
- 交付节点：M3
- 验收：修复小说阅读器"目录"入口（当前误开设置）；视频分类 chip 切换生效；详情页收藏按钮落地并接入 `LocalStore.toggleFavorite`；列表分页/加载更多方案明确并至少在小说频道实现。

**T09 — 源系统增强与合规标注**
- 涉及文件：`core/source/SourceManager.kt`、`core/source/model/Source.kt`、`ui/feature/mine/MineSubScreens.kt`、`docs/`（源合规说明）
- 依赖：T06
- 优先级：P2
- 交付节点：M3
- 验收：自定义源导入/编辑/规则校验 UI（当前仅有启用/删除）；源模型增加合规/授权标注字段；内置源明确标注"演示用途"；新增源的规则校验有单测。

### 阶段四：质量与平台覆盖（P1/P2）

**T10 — 平台差异收口与空安全**
- 涉及文件：`core/network/CharsetDecode.ios.kt`、`CharsetDecode.wasm.kt`、`core/player/PlayerSurface.ios.kt`、`PlayerSurface.wasm.kt`、`core/platform/AppDirs.android.kt`、`androidMain/.../AndroidPlatform.kt`、`MainActivity.kt`
- 依赖：T03
- 优先级：P1
- 交付节点：M4
- 验收：Wasm 接入 `TextDecoder` 支持 GBK/Big5（或明确降级策略并文档化）；iOS 解码能力补齐评估；消除 `NSURL...!!` 强解包；Wasm `<video>` 触控拦截问题处理；`AndroidPlatform.filesDir` 隐式全局状态改为显式注入。

**T11 — 存储层演进：版本化、并发与容量治理**
- 涉及文件：`core/store/LocalStore.kt`、`wasmJsMain/.../LocalStorageFileSystem.kt`、`commonTest/.../LocalStoreTest.kt`
- 依赖：T04
- 优先级：P2
- 交付节点：M4
- 验收：`LocalStore` 数据结构增加版本号与迁移策略；并发写入保护；Wasm localStorage 容量监控与超限降级；文件读写异常有日志与用户提示；单测覆盖读写/迁移/并发。

**T12 — 测试体系补全**
- 涉及文件：`commonTest/...`（新增 Repository/LocalStore/SourceManager/UI 状态测试）、`desktopTest/RuleEngineTest.kt`（保留/迁移）
- 依赖：T04, T05, T07
- 优先级：P1
- 交付节点：M4
- 验收：核心层（仓储/规则/存储/源管理）单测覆盖率达标（建议 ≥60%）；关键流程（详情→阅读→进度）有集成测试；CI 展示覆盖率报告。

**T13 — 性能、体验与发布准备**
- 涉及文件：`ui/components/Common.kt`、`ui/feature/**`、`composeApp/build.gradle.kts`、`build.yml`、`gradle/libs.versions.toml`
- 依赖：T07, T12
- 优先级：P2
- 交付节点：M4
- 验收：图片缓存与列表滚动优化；启动耗时优化；Android release 签名/混淆配置、Desktop 打包验证、Wasm 部署产物验证；形成发布检查清单。

## 4.3 任务依赖图（Mermaid）

> 图文件：`docs/task-dependency.mermaid`

```mermaid
graph LR
    T01["T01 分层基线与依赖约束<br/>P0·M1"] --> T02["T02 CI矩阵与质量门禁<br/>P0·M1"]
    T01 --> T03["T03 日志/可观测性<br/>P1·M1"]
    T02 --> T04["T04 仓储重构+缓存<br/>P0·M2"]
    T02 --> T05["T05 规则引擎加固<br/>P0·M2"]
    T04 --> T06["T06 结果模型+错误可见<br/>P1·M2"]
    T05 --> T06
    T06 --> T07["T07 引入ViewModel层<br/>P1·M3"]
    T07 --> T08["T08 交互缺口补齐<br/>P1·M3"]
    T06 --> T09["T09 源系统增强+合规<br/>P2·M3"]
    T03 --> T10["T10 平台差异收口<br/>P1·M4"]
    T04 --> T11["T11 存储层演进<br/>P2·M4"]
    T04 --> T12["T12 测试体系补全<br/>P1·M4"]
    T05 --> T12
    T07 --> T12
    T07 --> T13["T13 性能体验+发布准备<br/>P2·M4"]
    T12 --> T13

    subgraph M1["里程碑 M1·架构治理"]
        T01;T02;T03
    end
    subgraph M2["里程碑 M2·核心加固"]
        T04;T05;T06
    end
    subgraph M3["里程碑 M3·业务完善"]
        T07;T08;T09
    end
    subgraph M4["里程碑 M4·质量平台"]
        T10;T11;T12;T13
    end

    classDef p0 fill:#E11D48,color:#fff
    classDef p1 fill:#F59E0B,color:#000
    classDef p2 fill:#9AA3B5,color:#000
    class T01,T02,T04,T05 p0
    class T03,T06,T07,T08,T10,T12 p1
    class T09,T11,T13 p2
```

## 4.4 阶段/任务与团队角色映射（供主理人汇编参考）

| 阶段 | 主要承担角色 | 协作要点 |
|---|---|---|
| 阶段一 | 架构师 + 基础设施/DevOps 工程师 | 架构师定边界规范，DevOps 落地 CI，全员遵守新约定 |
| 阶段二 | 后端/数据层工程师 + 测试工程师 | 数据层重构与规则引擎加固并行，测试同步补单测 |
| 阶段三 | 客户端/UI 工程师 + 产品经理 | UI 层 ViewModel 迁移与交互缺口补齐，产品确认功能优先级 |
| 阶段四 | 全端工程师 + 测试工程师 + DevOps | 平台差异逐端收口，测试补覆盖，DevOps 支撑发布 |

> 具体的团队成员分工、协作流程与会议机制由主理人补充，此处仅给出技术工作与角色的对应关系建议。

---

# 第五部分：待明确事项

以下开放问题需要用户/主理人决策，会直接影响任务优先级与范围：

| # | 问题 | 影响的任务 | 建议默认假设 |
|---|---|---|---|
| Q1 | 项目定位是**演示/教学项目**还是**正式上架产品**？ | 整体范围、D11 合规投入、T13 发布准备 | 若演示优先，T09/T13 可降级；若上架，合规与发布为 P0 |
| Q2 | 内容来源策略：是否接入真实第三方书源？版权/授权如何处理？ | T09、D11 | 默认保持演示源 + 明确"演示用途"标注 |
| Q3 | **是否确定要物理拆 Gradle 模块**，还是接受"单模块 + 规范约束"？ | T01、未来拆分路径 | 默认单模块 + 边界约束（见 1.5） |
| Q4 | 引入 ViewModel 层的动机与接受度（可测试性/状态保持 vs 依赖增加）？ | T07 | 默认引入，因当前状态管理与业务耦合明显 |
| Q5 | Wasm/iOS 对 GBK/Big5 等中文字符集的支持优先级？ | T10 | 默认 Wasm 接入 TextDecoder；iOS 视投入评估 |
| Q6 | 直播弹幕/礼物是否需要真实后端，还是保持本地模拟？ | D15、T08 | 默认保持本地模拟（演示定位） |
| Q7 | 历史记录 200 条上限、缓存容量/TTL 的具体数值有无业务要求？ | T04、T11 | 默认 200 条历史，TTL 与容量取经验值并文档化 |
| Q8 | 目标用户规模与性能要求（是否需离线缓存/预加载）？ | T11、T13 | 默认无离线缓存，仅在线抓取 + 演示兜底 |
| Q9 | 发版节奏与版本管理：是否需要正式签名、混淆、应用市场上架流程？ | T13 | 默认先完成构建产物验证，签名/上架待 Q1 决策 |
| Q10 | 团队规模与并行开发强度（是否多组同时改 `composeApp`）？ | 1.5 拆模块触发条件、T01 | 默认单小组，暂不拆模块 |

---

# 第六部分：团队角色、职责范围与协作流程

> 本部分由主理人齐活林（Qi）· 交付总监汇编。团队遵循 SOP 理念（代码 = SOP(团队)），设 1 名主理人 + 4 类专业角色。小团队下一人可兼任多角，但**职责边界与质量关卡不可省略**。

## 6.1 团队角色与职责范围

| 角色 | 姓名 | 核心职责 | 在本项目中的职责范围 | 主要产出物 |
|---|---|---|---|---|
| 交付总监（主理人） | 齐活林（Qi） | 编排工作流、任务分派、信息中转、质量关卡把关、最终汇编 | 判定工作流类型（本次为「仅规划」部分工作流）；建团队、调度成员、中转上下游产出；维护项目上下文；主持里程碑评审 | 任务分派单、评审结论、交付总结 |
| 产品经理 | 许清楚（Xu） | PRD、需求澄清、市场/竞品研究、优先级 | 澄清第五部分 Q1/Q2/Q6/Q9 的产品定位与合规口径；界定「演示 vs 上架」范围；确定功能优先级与交互验收标准（T08 的需求口径） | 增量 PRD / 需求确认清单、功能验收标准 |
| 架构师 | 高见远（Gao） | 系统设计、任务分解、依赖分析、技术决策 | 已产出本文第一~五部分（技术选型、模块职责/依赖、现状评估、13 任务拆解、待明确事项）；后续评审并修订 T01/T04/T05/T07 的设计变更 | `docs/system_design.md`、四张 Mermaid 图、设计评审结论 |
| 工程师 | 寇豆码（Kou） | 批量编码、全局一致性审查、自测 | T01–T03 基础设施/CI/日志；T04–T06 数据层与规则引擎；T07–T09 UI 与 ViewModel/源系统；T10–T11 平台与存储；T13 性能与发布 | 代码提交、全局一致性审查结论（IS_PASS） |
| QA 工程师 | 严过关（Yan） | 编写测试、执行验证、智能路由判定 | 落地 T02 统一测试源集、T12 测试体系补全；为核心层（仓储/规则/存储/ViewModel）写单测；执行回归与多端验证；每轮测试后判定缺陷归属 | 测试用例、测试报告、路由判定（Engineer/QA/NoOne） |

## 6.2 阶段—角色—任务映射（RACI 速查）

| 阶段 | 里程碑 | 主责(R) | 最终负责(A) | 协作(C) | 知会(I) | 核心任务 |
|---|---|---|---|---|---|---|
| 一 架构治理 | M1 | 架构师 + 工程师(DevOps) | 主理人 | QA | 全员 | T01–T03 |
| 二 核心加固 | M2 | 工程师(数据层) | 架构师 | QA | 产品经理 | T04–T06 |
| 三 业务完善 | M3 | 工程师(UI/客户端) | 产品经理 | 架构师、QA | 主理人 | T07–T09 |
| 四 质量平台 | M4 | 工程师(全端) + QA | 主理人 | 架构师 | 产品经理 | T10–T13 |

## 6.3 协作流程

**6.3.1 工作流路由**：需求分四类——完整软件开发走标准 SOP（PM→架构师→工程师→QA）；明确 Bug 走 BugFix 快捷路径（工程师定位修复→QA 回归）；仅需分析走部分工作流。**本次即「仅规划」部分工作流**：主理人 → 架构师 → 汇编交付，跳过 PRD/编码/测试。后续各阶段进入实现时按标准 SOP 顺序流转。

**6.3.2 信息流铁律**：所有跨成员信息流必须经主理人中转，禁止成员间直连；上一步的完整产出作为下一步输入（如本设计文档整份转给工程师）；成员产出经 SendMessage 回传主理人，不直接面向用户。

**6.3.3 三道质量关卡**：
1. 工程师完成每批代码后执行全局一致性审查，输出 `IS_PASS: YES/NO`；NO 则修复后重审（最多 2 轮）。
2. QA 每轮测试后做智能路由判定：源码 Bug → 工程师；测试 Bug → QA 自修；全通过 → 报告成功（最多 2 轮，仍不过则标注遗留问题）。
3. 主理人在 M1–M4 节点对照验收标准逐项核验，未达标不得进入下一阶段。

**6.3.4 反馈回路**：QA 发现源码 Bug → 主理人附具体错误与失败用例转工程师；工程师发现设计问题 → 主理人转架构师修订；架构师发现 PRD 歧义 → 主理人转产品经理澄清；需求变更 → 主理人评估影响面，必要时回退重做增量 PRD/设计。

**6.3.5 执行节奏**：阶段启动会（对齐任务与验收标准）→ 每日站会（可选，同步进度/阻塞）→ 里程碑评审会（M1–M4，主理人主持）→ 阶段回顾会（复盘技术债变化）。

## 6.4 交付节点与门禁

| 里程碑 | 交付节点 | 门禁条件 | 评审人 |
|---|---|---|---|
| M1 架构治理 | 第 1–2 周 | detekt + 架构守护测试 + CI 矩阵 + 日志入口全部可运行 | 主理人 |
| M2 核心加固 | 第 3–5 周 | 仓储重构 + 规则引擎加固 + 错误可见，核心层单测通过 | 架构师 |
| M3 业务完善 | 第 6–9 周 | ViewModel 化 + 交互缺口修复 + 合规标注，UI 验收通过 | 产品经理 |
| M4 质量平台 | 第 10–12 周 | 四端构建通过 + 覆盖率达标 + 发布产物验证 | 主理人 |

> **启动建议**：进入任何阶段前，先由产品经理推动决策第五部分 **Q1（演示项目还是上架产品）**——它直接决定 T09/T13 的优先级与合规投入，是后续排期的总开关。

---

# 附录：关键 Mermaid 图索引

| 图 | 文件 | 内容 |
|---|---|---|
| 分层依赖总览 | `docs/architecture.mermaid` | 五层架构与依赖方向（含禁止反向依赖说明） |
| 核心类关系 | `docs/class-diagram.mermaid` | 关键数据模型与服务类的关系 |
| 关键调用链 | `docs/sequence-diagram.mermaid` | 小说详情→阅读的抓取/规则/兜底/持久化全流程 |
| 任务依赖图 | `docs/task-dependency.mermaid` | 13 个任务、4 个里程碑的依赖与优先级 |

> 说明：本文件内嵌的 Mermaid 图与上述独立文件保持一致，便于不同工具链渲染。
