# 性能与体验记录（M4/R13）

> 定位：演示/教学。本文只记录**可验证**的配置与测量方法；未能量化的数据明确标注，不编造数字。

## 1. 图片缓存

- 四端统一通过 Coil 3.6.3 的 `AsyncImage`（`ui/components/Common.kt` 的 `CoverImage`、漫画页图、首页 Banner）加载封面。
- Coil 的 `ImageLoader` 默认启用内存缓存（弱引用 + 强引用 LRU），同一 URL 在列表滚动/页面往返时复用位图。
- 网络层按端注册 fetcher：Android/Desktop 为 OkHttp（复用 OkHttp 应用层缓存与连接复用），
  iOS 为 Darwin（NSURLCache），Wasm 为 Ktor 3 fetcher（复用浏览器 HTTP 缓存）。
- Wasm 端 `setSingletonImageLoaderFactory` 在 `wasmJsMain/Main.kt` 显式注册 `KtorNetworkFetcherFactory()`，
  未在 Coil 之外再引入第二套磁盘缓存，避免重复占用浏览器存储（localStorage 仅用于 LocalStore）。

## 2. 列表滚动稳定性

- `HomeScreen` 的 5 个横向列表（继续观看/小说/漫画/视频/直播）均补充了 `key`，
  以 `sourceId|id`（历史额外加 `kind`）作为稳定标识。
- `NovelScreens` 的目录列表补充 `itemsIndexed(key = { i, ch -> "$i|${ch.url}" })`。
  **注意**：BuiltinData 的演示目录 5 章共用同一个 `url`，因此 key 必须带下标，否则 Compose 会因重复 key 崩溃。
- 其他列表（视频/漫画/直播/我的子页）保持原样，避免大范围改动引入回归。

## 3. 启动耗时打点

- 新增 `core/perf/StartupTimer.kt`（commonMain，`kotlin.time.Clock` 四端可用）：
  `App()` 组合开始调用 `markAppStart()`，首帧 `LaunchedEffect` 调用 `markFirstFrame()`，
  输出 `Log.i("启动耗时 首帧=XXms")`。Release 构建由 Log 收敛规则自动过滤 INFO。
- 本次**没有可信任的前后对比数字**：优化前代码没有打点，本机也无法在 GUI 环境稳定采集桌面端首帧数据。
  因此不声称启动耗时降低了多少，也不编造基线；本次实际做的是配置层优化（稳定 key + 缓存配置说明）。
- 采集方法（供后续 QA/性能测试执行）：
  1. Debug 构建启动 App，过滤日志关键字 `启动耗时`；
  2. 冷启动连续采集 5 次，去掉最大/最小值后取平均；
  3. 后续如做架构调整，用同一方法对比，并在此文件补充真实数字与日期。

## 4. 本地存储容量

- Wasm 端 `LocalStorageFileSystem` 在 `close()` 捕获浏览器 `QuotaExceededError` 并转译为 `IOException`，
  日志与异常消息包含 `estimatedUsedBytes()` 估算值；`LocalStore.storageWarning` 在「我的」页可见。
- Android/Desktop/iOS 由 OS 文件系统管理容量，写失败同样经 `Log.e` + 「我的」页提示。
