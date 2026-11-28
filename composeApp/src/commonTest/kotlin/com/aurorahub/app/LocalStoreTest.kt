package com.aurorahub.app

import com.aurorahub.app.core.data.model.MediaHistoryItem
import com.aurorahub.app.core.store.LocalStore
import com.aurorahub.app.core.store.SCHEMA_VERSION
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

/**
 * R11 存储层单测：读写往返、v1 裸 JSON 迁移、高版本拒绝、损坏数据兜底、并发写入一致性。
 * 全部基于 commonTest 的 [TestMemoryFileSystem]，不依赖 FileSystem.SYSTEM（Wasm 无此 API）。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LocalStoreTest {

    private fun newDir(): String =
        "build/test-fixtures/store-${Clock.System.now().toEpochMilliseconds()}-${Random.nextInt(1_000_000)}"

    private fun history(id: String) = MediaHistoryItem(
        kind = MediaHistoryItem.Kind.NOVEL,
        sourceId = "src",
        id = id,
        name = "条目$id",
        cover = "",
        detailRoute = "novel/src/$id",
        timestamp = 1L,
    )

    @Test
    fun `写入后重新构造实例可读取且落盘带版本号`() {
        val fs = TestMemoryFileSystem()
        val dir = newDir()
        val store = LocalStore(fs, dir)

        store.setProgress("novel:src:book", 3)
        store.addHistory(history("book"))
        store.toggleFavorite(history("book"))

        val reloaded = LocalStore(fs, dir)
        assertEquals(3, reloaded.getProgress("novel:src:book"))
        assertEquals(1, reloaded.history.value.size)
        assertEquals(1, reloaded.favorites.value.size)

        val raw = fs.read((dir + "/store/progress.json").toPath()) { readUtf8() }
        assertTrue(raw.contains("\"version\":$SCHEMA_VERSION"), "新写入应带版本号：$raw")
        assertTrue(raw.contains("\"data\""), "新写入应使用版本化包装：$raw")
        assertNull(reloaded.storageWarning.value)
    }

    @Test
    fun `v1裸JSON自动迁移到当前版本且数据不丢失`() {
        val fs = TestMemoryFileSystem()
        val dir = newDir()
        val legacyPath = (dir + "/store/progress.json").toPath()
        fs.createDirectories(legacyPath.parent!!)
        fs.write(legacyPath) { writeUtf8("""{"novel:src:old":7}""") }

        val store = LocalStore(fs, dir)
        assertEquals(7, store.getProgress("novel:src:old"))

        val migrated = fs.read(legacyPath) { readUtf8() }
        assertTrue(migrated.contains("\"version\":$SCHEMA_VERSION"), "v1 数据应被迁移写回：$migrated")
        assertTrue(migrated.contains("\"novel:src:old\""), "迁移不能丢数据：$migrated")

        // 迁移后的文件再次读取仍然正确
        assertEquals(7, LocalStore(fs, dir).getProgress("novel:src:old"))
    }

    @Test
    fun `高于当前版本的数据被拒绝加载且不崩溃`() {
        val fs = TestMemoryFileSystem()
        val dir = newDir()
        val path = (dir + "/store/progress.json").toPath()
        fs.createDirectories(path.parent!!)
        fs.write(path) { writeUtf8("""{"version":${SCHEMA_VERSION + 10},"data":{"k":99}}""") }

        val store = LocalStore(fs, dir)
        assertEquals(emptyMap(), store.progress.value)
        assertNull(store.getProgress("k"))
    }

    @Test
    fun `损坏数据回退默认值且不影响后续写入`() {
        val fs = TestMemoryFileSystem()
        val dir = newDir()
        val path = (dir + "/store/history.json").toPath()
        fs.createDirectories(path.parent!!)
        fs.write(path) { writeUtf8("这不是 JSON") }

        val store = LocalStore(fs, dir)
        assertEquals(emptyList(), store.history.value)
        store.addHistory(history("fresh"))
        assertEquals(1, LocalStore(fs, dir).history.value.size)
    }

    @Test
    fun `文件读取IO异常回退默认值并给出可见提示`() {
        val fs = TestMemoryFileSystem(failReadFor = "progress.json")
        val dir = newDir()
        val path = (dir + "/store/progress.json").toPath()
        fs.createDirectories(path.parent!!)
        fs.write(path) { writeUtf8("""{"version":$SCHEMA_VERSION,"data":{"old":9}}""") }

        // exists() 成功但 source() 抛 IOException：构造必须成功，不得把异常传播给 App
        val store = LocalStore(fs, dir)
        assertEquals(emptyMap(), store.progress.value)
        assertNull(store.getProgress("old"))
        val warning = store.storageWarning.value
        assertNotNull(warning, "读取失败应设置 storageWarning 供「我的」页提示")
        assertTrue(warning.contains("读取失败"), "提示文案应说明是读取失败：$warning")

        // 故障不影响后续写入：写成功会清空提示
        store.setProgress("fresh", 1)
        assertEquals(1, store.getProgress("fresh"))
        assertNull(store.storageWarning.value)
    }

    @Test
    fun `回调内重入写入快速失败且异常后锁已释放`() {
        val fs = TestMemoryFileSystem()
        val dir = newDir()
        val store = LocalStore(fs, dir)

        // 模拟 updateReaderSettings 的 lambda 内再次调用写方法：旧实现会在单线程平台永久自旋
        val error = runCatching {
            store.updateReaderSettings {
                store.addHistory(history("reentrant"))
                it
            }
        }.exceptionOrNull()

        assertNotNull(error, "同栈重入必须快速失败，而不是静默死锁")
        assertTrue(error is IllegalStateException, "应抛出 IllegalStateException，实际：${error::class.simpleName}")
        assertTrue(
            error.message?.contains("临界区不可重入") == true,
            "错误信息必须明确说明不可重入：${error.message}",
        )

        // finally 已释放锁：后续写入仍正常，且不会把重入时的半成品状态落盘
        store.addHistory(history("after"))
        assertEquals(1, store.history.value.size)
        assertEquals("after", store.history.value.first().id)
        store.updateReaderSettings { it.copy(fontSizeSp = 20) }
        assertEquals(20, store.readerSettings.value.fontSizeSp)
        assertEquals(1, LocalStore(fs, dir).history.value.size, "落盘数据应与内存状态一致")
        assertNull(store.storageWarning.value)
    }

    @Test
    fun `多协程并发写不误判重入且无数据丢失`() = runTest {
        val fs = TestMemoryFileSystem()
        val dir = newDir()
        val store = LocalStore(fs, dir)

        // 真实多线程竞争：50 个协程同时写，覆盖旧实现「50ms 超时误判同栈重入」的回归
        val workers = List(50) { index ->
            async(Dispatchers.Default) {
                repeat(2) { round ->
                    store.addHistory(history("c$index-$round"))
                    store.setProgress("key$index-$round", round)
                    store.toggleFavorite(history("f$index-$round"))
                }
            }
        }
        workers.forEach { it.await() }

        val expected = 100
        assertEquals(expected, store.history.value.size, "并发写历史不应丢失")
        assertEquals(expected, store.progress.value.size, "并发写进度不应丢失")
        assertEquals(expected, store.favorites.value.size, "并发写收藏不应丢失")
        val reloaded = LocalStore(fs, dir)
        assertEquals(expected, reloaded.history.value.size, "落盘历史不应少于内存状态")
        assertEquals(expected, reloaded.progress.value.size)
        assertEquals(expected, reloaded.favorites.value.size)
        assertNull(store.storageWarning.value)
    }

    @Test
    fun `并发写入后内存与落盘保持一致`() = runTest {
        val fs = TestMemoryFileSystem()
        val dir = newDir()
        val store = LocalStore(fs, dir)

        launch(Dispatchers.Default) {
            repeat(40) { index ->
                store.setProgress("key$index", index)
                store.addHistory(history("h$index"))
            }
        }.join()

        assertEquals(40, store.progress.value.size, "并发写进度不应丢失")
        assertEquals(40, store.history.value.size, "并发写历史不应丢失")
        val reloaded = LocalStore(fs, dir)
        assertEquals(40, reloaded.progress.value.size, "落盘数据不应少于内存状态")
        assertEquals(40, reloaded.history.value.size)
    }
}
