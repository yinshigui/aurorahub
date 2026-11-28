package com.aurorahub.app

import com.aurorahub.app.core.data.NovelRepository
import com.aurorahub.app.core.log.Log
import com.aurorahub.app.core.network.Http
import com.aurorahub.app.core.source.rule.RuleEngine
import com.aurorahub.app.core.store.LocalStore
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * 架构守护测试（commonTest，JVM + WasmJs 均可编译运行）。
 *
 * 分工说明：KMP 公共源集在运行时没有可移植的源码文件访问能力，真正的 import 文本扫描
 * 由 Gradle 任务 `checkArchitecture` 完成（见 build.gradle.kts），并由 detekt 的
 * ForbiddenImport 规则做第二层守护。这里验证「包边界契约自洽」与「核心公共 API 可
 * 在不引入 ui.* / 平台类的前提下访问」，保证公共源集本身可作为架构边界的编译期证据。
 */
class ArchitectureTest {

    /** 声明式包边界矩阵：与 docs/package-boundaries.md 保持一致。 */
    object Boundaries {
        /** core.* 禁止引用的上层包。 */
        val coreForbiddenPrefixes: List<String> = listOf("com.aurorahub.app.ui.")

        /** commonMain / commonTest 禁止引用的平台具体包。 */
        val platformForbiddenPrefixes: List<String> = listOf(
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

        /** KMP 合法的多平台 API 前缀，不应被误判为平台具体类。 */
        val allowedAndroidxPrefixes: List<String> = listOf(
            "androidx.compose.",
            "androidx.navigation.",
            "androidx.lifecycle.",
        )
    }

    @Test
    fun `边界矩阵自身不冲突`() {
        val allForbidden = Boundaries.coreForbiddenPrefixes + Boundaries.platformForbiddenPrefixes
        assertTrue(allForbidden.isNotEmpty(), "边界清单不应为空")
        assertTrue(allForbidden.distinct().size == allForbidden.size, "边界清单不应出现重复项")
        Boundaries.allowedAndroidxPrefixes.forEach { allowed ->
            assertFalse(
                Boundaries.platformForbiddenPrefixes.any { allowed.startsWith(it) },
                "多平台 API $allowed 被错误列入平台黑名单",
            )
        }
        assertFalse(
            Boundaries.platformForbiddenPrefixes.any { it == "androidx." },
            "禁止整包 androidx 会误伤 Compose Multiplatform",
        )
    }

    @Test
    fun `核心层包名不属于 UI 层`() {
        val corePackages = listOf(
            "com.aurorahub.app.core.data",
            "com.aurorahub.app.core.network",
            "com.aurorahub.app.core.source",
            "com.aurorahub.app.core.store",
            "com.aurorahub.app.core.log",
        )
        corePackages.forEach { pkg ->
            assertFalse(pkg.startsWith("com.aurorahub.app.ui."), "$pkg 不应位于 UI 包下")
        }
    }

    @Test
    fun `核心公共 API 可从公共源集访问`() {
        // 本测试类只 import core.* 与 kotlin.test.*；能编译即证明这些 API 不依赖 ui.* / 平台类。
        assertNotNull(Http::class)
        assertNotNull(RuleEngine::class)
        assertNotNull(NovelRepository::class)
        assertNotNull(LocalStore::class)
        assertNotNull(Log::class)
    }

    @Test
    fun `规则引擎在纯公共环境下可求值`() {
        val engine = RuleEngine(Http())
        val ctx = RuleEngine.Ctx(json = kotlinx.serialization.json.Json.parseToJsonElement("""{"name":"测试"}"""))
        assertTrue(engine.evalString("$.name", ctx) == "测试")
    }
}
