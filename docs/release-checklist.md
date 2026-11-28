# 发布检查清单（M4/R13）

> 当前定位：演示/教学（Q1 默认）。正式签名与市场上架待 Q1/Q9 决策后启用，本清单先固化可自动执行的门禁。

## A. 四端构建

- [ ] `./gradlew detekt`（含 `checkArchitecture` 分层守护，core.* 不得反向依赖 ui.*）
- [ ] `./gradlew :composeApp:desktopTest`（commonTest 在 JVM 执行；当前 65 个测试）
- [ ] `./gradlew :composeApp:koverXmlReportDesktopCoverage`（核心层行覆盖率 ≥60%）
- [ ] `./gradlew :composeApp:compileTestKotlinWasmJs`（Wasm 主源与测试源编译验证）
- [ ] `./gradlew :composeApp:wasmJsBrowserDistribution`（浏览器分发产物；CI 中 allowed-to-fail）
- [ ] `./gradlew :composeApp:assembleDebug`（Android debug APK）
- [ ] `./gradlew :composeApp:packageDistributionForCurrentOS`（Debian/Windows/macOS 安装包）
- [ ] macOS 环境：`./gradlew :composeApp:compileKotlinIosSimulatorArm64 :composeApp:compileKotlinIosArm64`（本机 Windows 无法执行，CI 必跑）

## B. 测试与覆盖率

- [ ] 54 个 M1–M3 既有测试仍全部通过（含 `TestMemoryFileSystem` 跨端替身）
- [ ] R11 迁移/并发/读写单测、R12 关键流程集成测试、ViewModel 状态测试均在 desktopTest 中执行
- [ ] CI `quality` job 的测试清单与覆盖率摘要写入 GitHub Step Summary
- [ ] `composeApp/build/reports/kover/reportDesktopCoverage.xml` 已上传 artifact

## C. 日志与可观测性

- [ ] Debug 构建输出全量日志；Release 仅 WARNING 及以上，不打印完整堆栈（`core/log/Log.kt`）
- [ ] 网络/解析/存储失败均有 `Log.w`/`Log.e`，UI 通过 `ErrorBox`/「我的」页提示可见
- [ ] 启动打点 `启动耗时 首帧=...` 可在 Debug 日志中过滤到（数值需 QA 实测，参见 `docs/performance-notes.md`）

## D. 合规与内容

- [ ] 内置源与兜底数据均标注「演示用途」（`ContentSource.complianceNote`、`ErrorBox` 角标）
- [ ] 自定义源要求维护者填写授权说明；源导入 UI 保留规则校验入口
- [ ] 发布说明/应用描述明确标注「演示用途，不含商业内容授权」

## E. Android 发布配置（骨架）

- [ ] `buildTypes.release` 已启用 `isMinifyEnabled` + `isShrinkResources`，规则见 `composeApp/proguard-rules.pro`
- [ ] 签名配置从 `local.properties` 或环境变量读取：`AURORA_RELEASE_KEYSTORE`、
      `AURORA_RELEASE_STORE_PASSWORD`、`AURORA_RELEASE_KEY_ALIAS`、`AURORA_RELEASE_KEY_PASSWORD`
- [ ] **禁止**把 keystore 或密码提交到仓库；未配置密钥时 release 产物为 unsigned，仅供本地验证
- [ ] Q1 决策后再收紧 ProGuard keep 规则、执行 release 冒烟测试并申请上架

## F. 仓库与分支保护

- [ ] Branch protection 将 `quality` job 设为必需检查（架构守护 + detekt + 单测 + 覆盖率）
- [ ] 要求 PR 至少 1 名 reviewer，禁止 force push 到 main
- [ ] CI 四端 job（wasm/android/desktop/ios）状态检查，iOS job 依赖 quality
- [ ] 发布前打 tag，记录对应 commit 与 artifacts

## G. 已知限制

- iOS 非 UTF-8 字符集解码未实现（评估见 `docs/platform-capabilities.md`），本机无 macOS 工具链只能静态审查
- Wasm TextDecoder 方案已通过编译验证，未做真机浏览器运行时验证
- 启动耗时未给出可信前后对比数字（见 `docs/performance-notes.md`）
