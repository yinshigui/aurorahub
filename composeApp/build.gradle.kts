import org.gradle.api.GradleException
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kover)
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "composeApp"
            isStatic = true
        }
    }

    wasmJs {
        outputModuleName = "auroraHub"
        browser {
            commonWebpackConfig {
                outputFileName = "auroraHub.js"
            }
        }
        binaries.executable()
    }

    // 加速 Web 首载：分发构建后向 index.html 注入预加载链接，
    // 让 auroraHub.js 与全部 wasm 在文档解析期并行下载（否则需等 JS 执行后才串行发现）；
    // skiko 的二次 wasm 请求也会命中 HTTP 缓存。
    val optimizeWebIndex by tasks.registering {
        doLast {
            val distDir = layout.buildDirectory.dir("dist/wasmJs/productionExecutable").get().asFile
            val index = File(distDir, "index.html")
            if (!index.exists()) return@doLast
            val base = distDir.toPath()
            val wasmLinks = distDir.walkTopDown()
                .filter { it.isFile && it.extension == "wasm" }
                .map { base.relativize(it.toPath()).toString().replace('\\', '/') }
                .map { "<link rel=\"preload\" href=\"$it\" as=\"fetch\" crossorigin fetchpriority=\"high\">" }
                .toList()
            val inject = "<!--web-preload-->" +
                "<link rel=\"preload\" href=\"auroraHub.js\" as=\"script\" fetchpriority=\"high\">" +
                wasmLinks.joinToString("") +
                "<!--/web-preload-->"
            var html = index.readText()
            html = html.replace(Regex("<!--web-preload-->.*?<!--/web-preload-->", RegexOption.DOT_MATCHES_ALL), "")
            html = html.replace("</title>", "</title>\n    $inject")
            index.writeText(html)
        }
    }
    tasks.matching { it.name == "wasmJsBrowserDistribution" }.configureEach {
        finalizedBy(optimizeWebIndex)
    }

    sourceSets {
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.koin.android)
            implementation(libs.coil.network.okhttp)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.media3.exoplayer)
            implementation(libs.media3.exoplayer.hls)
            implementation(libs.media3.ui)
        }
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(libs.navigation.compose)
            implementation(libs.material.icons.core)
            implementation(libs.ktor.client.core)
            implementation(libs.coil.compose)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            // M3/R07：Compose Multiplatform 官方 ViewModel API（2.11.0，四端均发布 wasmJs 变体）
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.ksoup)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            // M4/R11：跨端 CAS 原子变量，用于 LocalStore 同步写入临界区
            implementation(libs.atomicfu)
            implementation(libs.kotlinx.datetime)
            implementation(libs.okio)
            implementation(libs.napier)
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.coil.network.okhttp)
                implementation(libs.ktor.client.okhttp)
                implementation(libs.vlcj)
            }
        }
        iosMain.dependencies {
            implementation(libs.coil.network.darwin)
            implementation(libs.ktor.client.darwin)
        }
        val wasmJsMain by getting {
            dependencies {
                implementation(libs.coil.network.ktor3)
            }
        }
        // M1/R02：单测统一放在 commonTest，JVM(desktopTest) 执行，WasmJs 至少编译验证
        val commonTest by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
            }
        }
        val desktopTest by getting {
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }
}

// M4/R13：release 签名占位。密钥绝不入库：优先 local.properties，其次环境变量。
// 演示定位下 buildTypes.release 只提供 minify/shrink 骨架，未配置密钥时仍为 unsigned。
val releaseSigning = Properties().apply {
    val local = rootProject.file("local.properties")
    if (local.exists()) local.inputStream().use { load(it) }
}
fun releaseSecret(key: String): String? =
    releaseSigning.getProperty(key)?.takeIf { it.isNotBlank() } ?: System.getenv(key)?.takeIf { it.isNotBlank() }

android {
    namespace = "com.aurorahub.app"
    compileSdk = 37
    compileSdkMinor = 0

    signingConfigs {
        create("release") {
            val storePath = releaseSecret("AURORA_RELEASE_KEYSTORE")
            val storePwd = releaseSecret("AURORA_RELEASE_STORE_PASSWORD")
            val alias = releaseSecret("AURORA_RELEASE_KEY_ALIAS")
            val keyPwd = releaseSecret("AURORA_RELEASE_KEY_PASSWORD")
            if (!storePath.isNullOrBlank() && !storePwd.isNullOrBlank() && !alias.isNullOrBlank()) {
                storeFile = rootProject.file(storePath)
                storePassword = storePwd
                keyAlias = alias
                keyPassword = keyPwd ?: storePwd
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // 只有显式提供密钥时才绑定签名配置，避免演示构建误用空 keystore
            if (signingConfigs.getByName("release").storeFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    defaultConfig {
        minSdk = 24
        targetSdk = 36
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/LICENSE*"
            excludes += "META-INF/NOTICE*"
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.aurorahub.app.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Msi, TargetFormat.Dmg)
            packageName = "AuroraHub"
            packageVersion = "1.0.0"
        }
    }
}

// ---------------------------------------------------------------------------
// M1/R01：静态分析 + 架构守护
// ---------------------------------------------------------------------------

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt.yml"))
    // 只分析公共源集：平台 actual 文件允许使用平台 SDK，不应被 ForbiddenImport 误报
    source.setFrom(
        layout.projectDirectory.dir("src/commonMain/kotlin"),
        layout.projectDirectory.dir("src/commonTest/kotlin"),
    )
}

/**
 * 源码级分层守护：commonTest 在 JVM/Wasm 运行时无法可移植地读取源码目录，
 * 因此把真正的 import 文本扫描放在 Gradle 侧。规则与 docs/package-boundaries.md 一致。
 */
val checkArchitecture by tasks.registering {
    group = "verification"
    description = "检查 commonMain 不反向依赖 ui.*，且不直接 import 平台具体类"

    val commonMainDir = layout.projectDirectory.dir("src/commonMain/kotlin").asFile
    val forbiddenUiImport = "com.aurorahub.app.ui."
    val forbiddenPlatformImports = listOf(
        "android.",
        "androidx.activity.",
        "java.",
        "javax.",
        "kotlinx.browser.",
        "org.w3c.dom.",
        "platform.Foundation",
        "platform.UIKit",
        "uk.co.caprica.",
        "io.ktor.client.okhttp",
        "io.ktor.client.darwin",
        "coil3.network.okhttp",
        "coil3.network.darwin",
        "com.aurorahub.app.platform.AndroidPlatform",
    )
    val forbiddenBusinessImports = listOf(
        "com.aurorahub.app.core.data.",
        "com.aurorahub.app.core.source.",
        "com.aurorahub.app.core.store.",
    )

    doLast {
        val violations = mutableListOf<String>()
        if (commonMainDir.exists()) {
            commonMainDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
                val relativePath = file.relativeTo(commonMainDir).path.replace('\\', '/')
                // 相对路径包含包名前缀 com/aurorahub/app/；App.kt 属于 L5 装配层，
                // ui.* 内部互相引用也合法。基础设施层只允许向下依赖平台抽象。
                val isUiOrAssembly = relativePath.contains("/ui/") || relativePath.endsWith("/App.kt")
                val isInfrastructure =
                    relativePath.contains("/core/log/") || relativePath.contains("/core/network/")
                file.useLines { lines ->
                    lines.forEachIndexed { index, rawLine ->
                        val line = rawLine.trim()
                        if (!line.startsWith("import ")) return@forEachIndexed
                        val imported = line.removePrefix("import ").removeSuffix(";").trim()
                        if (!isUiOrAssembly && imported.startsWith(forbiddenUiImport)) {
                            violations += "$relativePath:${index + 1} core.* 反向依赖 UI：$imported"
                        }
                        if (forbiddenPlatformImports.any { imported.startsWith(it) }) {
                            violations += "$relativePath:${index + 1} commonMain 直接依赖平台具体类：$imported"
                        }
                        if (isInfrastructure && forbiddenBusinessImports.any { imported.startsWith(it) }) {
                            violations += "$relativePath:${index + 1} 基础设施层反向依赖业务层：$imported"
                        }
                    }
                }
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException(
                "架构边界检查失败（${violations.size} 处），详见 docs/package-boundaries.md：\n" +
                    violations.joinToString("\n") { "  - $it" },
            )
        }
    }
}

// ./gradlew detekt 必须同时执行真实的分层守护
tasks.matching { it.name == "detekt" }.configureEach {
    dependsOn(checkArchitecture)
}

// ---------------------------------------------------------------------------
// M4/R12：覆盖率报告（仅 desktop/JVM 目标）
// AGP 9.5.2 下 Kover 默认会为 Android 变体生成插桩任务，因 Kotlin 编译任务 API 变化而失败；
// 这里显式关闭默认变体，只保留 desktop 变体并排除 Android 源集。
// ---------------------------------------------------------------------------
kover {
    currentProject {
        createVariant("desktopCoverage") {
            add("desktop")
        }
        sources {
            excludedSourceSets.addAll(
                "androidMain",
                "androidDebug",
                "androidRelease",
                "androidUnitTest",
                "androidInstrumentedTest",
            )
        }
    }
    reports {
        variant("desktopCoverage") {
            // PRD R12 口径：「核心层（仓储/规则/存储/源管理）」= core.data、core.source、
            // core.source.rule、core.store 四个业务包；model 是纯值对象，UI / 装配层不计入。
            // 过滤器同时作用于 XML 报告与 verify，保证 CI Summary 数字与门禁判定完全同口径。
            filters {
                includes {
                    packages(
                        "com.aurorahub.app.core.data",
                        "com.aurorahub.app.core.source",
                        "com.aurorahub.app.core.source.rule",
                        "com.aurorahub.app.core.store",
                    )
                }
                excludes {
                    packages(
                        "com.aurorahub.app.core.data.model",
                        "com.aurorahub.app.core.source.model",
                    )
                }
            }
            verify {
                // minBound 默认为 LINE / COVERED_PERCENTAGE：行覆盖率跌破 60% 即任务失败
                rule("核心层四包行覆盖率") {
                    minBound(60)
                }
            }
        }
    }
}
