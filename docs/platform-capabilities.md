# 四端平台能力矩阵（M4/R10）

> 定位：演示/教学用途。本文记录字符集解码、本地存储与播放器能力在各端的实际实现与取舍依据，
> 作为 `docs/prd.md` R10「should：iOS 解码能力补齐评估」的结论文档。

## 1. 字符集解码能力矩阵

| 端 | 实现文件 | UTF-8 | GBK/GB2312 | Big5 | 依据与取舍 |
| --- | --- | --- | --- | --- | --- |
| Android | `core/network/CharsetDecode.android.kt` | ✅ | ✅ | ✅ | 使用 JVM `Charset.forName`，平台完整支持 |
| Desktop (JVM) | `core/network/CharsetDecode.desktop.kt` | ✅ | ✅ | ✅ | 同上 |
| WasmJS | `core/network/CharsetDecode.wasm.kt` | ✅ | ✅（归一化到 `gb18030`） | ✅ | R10 新增浏览器 `TextDecoder` external 互操作；标签不受支持或解码抛错时回退 UTF-8 并写 `Log.w` |
| iOS | `core/network/CharsetDecode.ios.kt` | ✅ | ⚠️ 尚未支持 | ⚠️ 尚未支持 | 现有实现只使用 `NSUTF8StringEncoding`；评估见 §3 |

归一化规则：`gb2312/gbk/gb18030/cp936/ms936/x-gbk → gb18030`（GB18030 为 GBK 超集），
`big5/big5-hkscs/cp950 → big5`；空标签与 `utf8` 归一为 `utf-8`，直接走 Kotlin 内建 `decodeToString()`。

Wasm 方案选型（实测两次编译后的最终方案）：
1. `js("...")` 桥在 Kotlin/Wasm 目标不可用；
2. `@JsName("TextDecoder") external class ... fun decode(input: ByteArray)` 编译报错
   "Type 'ByteArray' cannot be used as value parameter type of JS interop function"；
3. 最终采用**外部 JS 适配函数**：Kotlin 侧 `@JsName("auroraDecodeBytes") external fun`
   传 Latin-1 字符串 + 归一化标签，`index.html` 中的 `window.auroraDecodeBytes` 用
   `Uint8Array.from(...)` 还原字节并调用浏览器原生 `TextDecoder`，不支持时返回 `null`，
   Kotlin 侧回退 UTF-8。签名只含 String/String?，已在 `compileKotlinWasmJs` 通过编译验证。

浏览器对 `gb18030`/`big5` 的支持由浏览器 ICU 决定；不支持时回退 UTF-8，不会导致页面崩溃。
**未做真机浏览器运行时验证**（本机为 Windows，无浏览器自动化环境），QA 需手工验证 GBK/Big5 页面。

## 2. iOS 解码能力补齐评估结论（should）

**结论：本期不扩充 iOS 非 UTF-8 解码，保留 UTF-8 回退策略并在 UI 上通过既有错误态暴露解析失败。**

依据：

1. Kotlin/Native 的 `platform.Foundation` 绑定对 `NSStringEncoding` 常量暴露不完整，
   GB18030/Big5 对应常量在本工程的 iOS 编译路径中没有可验证的映射表；
2. 本机为 Windows，无 macOS/Xcode 工具链，**任何改动都无法在本机编译验证**，
   在发布门禁里提交未验证的 Darwin 原生互操作代码风险高于收益；
3. 内置演示源与 `data:` 测试源统一 UTF-8，iOS 用户当前路径不受影响；
4. 真实 GBK/Big5 站点在 iOS 上会走到仓储层的 `DataFailure` / `ErrorBox`，用户可见而非静默空白。

后续若 Q5 决策要求补齐，建议路径：在 `iosMain` 使用 `NSMutableData` + `NSString.init(data:encoding:)`
配合显式数值编码常量，并在 macOS CI 上先加一条 `decodeBytes` 单测再启用。

## 3. 播放器与触控

- Wasm：`HtmlElementView` 中的 `<video>` DOM 层位于 Compose Canvas 之上，已设置
  `pointer-events:none`，播放/暂停/进度仍由 Compose 控制条处理；原生控件保持关闭。
- iOS：`AVPlayerItem.playerWithURL(NSURL.URLWithString(url)!!)` 的强解包**确实存在**，
  证据为 `composeApp/src/iosMain/kotlin/com/aurorahub/app/core/player/PlayerSurface.ios.kt`；
  Swift 壳层 `iosApp/` 中未发现 `NSURL` 或 `!!`。本期已把 Kotlin 侧改为安全解包，
  非法/空 URL 降级为可空播放器（空 layer + Compose 海报/控制条）并写日志。
- Android：Media3 ExoPlayer；Desktop：VLCJ，失败时降级模拟播放器。

## 4. 本地存储与全局状态

| 端 | 文件系统 | 容量治理 | 目录来源 |
| --- | --- | --- | --- |
| Android / Desktop / iOS | `FileSystem.SYSTEM` | 由 OS 管理；写失败走 `Log.e` + UI 提示 | `appDataDir()` |
| WasmJS | `localStorage` 模拟 FS | R11 新增 `QuotaExceededError` 捕获 → `IOException` → `LocalStore.storageWarning` → 「我的」页提示 | 浏览器 origin |

Android 目录来源由 `AndroidPlatform` 的公开可变 `lateinit` 改为 `AndroidPlatform.init(applicationContext)`
显式注入 + 只读派生；`appDataDir()` 通过 `requireAppDataDir()` 取值，未初始化时快速失败并给出中文指引。
