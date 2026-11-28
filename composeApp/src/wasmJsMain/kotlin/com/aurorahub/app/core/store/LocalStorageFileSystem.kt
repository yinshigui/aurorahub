package com.aurorahub.app.core.store

import com.aurorahub.app.core.log.Log
import kotlinx.browser.window
import okio.Buffer
import okio.FileMetadata
import okio.FileNotFoundException
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Sink
import okio.Source
import okio.Timeout
import org.w3c.dom.Storage

/**
 * 用浏览器 localStorage 模拟 okio FileSystem：
 * 每个文件路径映射为一个 localStorage 键，整文件读写。
 * 仅实现 LocalStore 所需的 exists/read/write/createDirectories/delete 语义。
 *
 * R11：写入时捕获浏览器 QuotaExceededError，转换为带容量上下文的 IOException；
 * LocalStore.save 会记日志并通过 storageWarning 让「我的」页给出可见提示。
 */
class LocalStorageFileSystem(
    private val storage: Storage = window.localStorage,
    private val keyPrefix: String = DEFAULT_KEY_PREFIX,
) : FileSystem() {

    private fun key(path: Path): String = keyPrefix + path.toString()

    /** 估算本应用占用的 localStorage 字节数（JS 字符串按 UTF-16 双字节计）。 */
    fun estimatedUsedBytes(): Long = estimatedUsedBytes(storage, keyPrefix)

    override fun canonicalize(path: Path): Path = path

    override fun metadataOrNull(path: Path): FileMetadata? {
        val content = storage.getItem(key(path)) ?: return null
        return FileMetadata(isRegularFile = true, size = content.length.toLong())
    }

    override fun list(path: Path): List<Path> = emptyList()

    override fun listOrNull(path: Path): List<Path>? = emptyList()

    override fun openReadOnly(path: Path): Nothing = throw IOException("localStorage 不支持随机读取: $path")

    override fun openReadWrite(path: Path, mustCreate: Boolean, mustExist: Boolean): Nothing =
        throw IOException("localStorage 不支持随机读写: $path")

    override fun source(path: Path): Source =
        Buffer().apply { writeUtf8(storage.getItem(key(path)) ?: throw FileNotFoundException(path.toString())) }

    override fun sink(path: Path, mustCreate: Boolean): Sink =
        LocalStorageSink(key(path), storage, keyPrefix)

    override fun appendingSink(path: Path, mustExist: Boolean): Nothing =
        throw IOException("localStorage 不支持追加写入: $path")

    override fun createDirectory(path: Path, mustCreate: Boolean) {
        // localStorage 为扁平键值存储，无需建目录
    }

    override fun atomicMove(from: Path, to: Path) {
        val content = storage.getItem(key(from)) ?: throw FileNotFoundException(from.toString())
        storage.setItem(key(to), content)
        storage.removeItem(key(from))
    }

    override fun delete(path: Path, mustExist: Boolean) {
        storage.removeItem(key(path))
    }

    override fun createSymlink(source: Path, target: Path): Nothing = throw IOException("localStorage 不支持符号链接")

    private class LocalStorageSink(
        private val key: String,
        private val storage: Storage,
        private val keyPrefix: String,
    ) : Sink {
        private val buffer = Buffer()

        override fun write(source: Buffer, byteCount: Long) {
            source.read(buffer, byteCount)
        }

        override fun flush() = Unit

        override fun close() {
            val text = buffer.readUtf8()
            try {
                storage.setItem(key, text)
            } catch (error: Throwable) {
                // DOMException 在 Kotlin/Wasm 中不是 okio.IOException，需显式转译
                val used = estimatedUsedBytes(storage, keyPrefix)
                val detail = "${error::class.simpleName.orEmpty()}: ${error.message.orEmpty()}"
                Log.e("localStorage 写入失败，疑似容量超限 key=$key used=$used 字节 detail=$detail", error)
                throw IOException(
                    "浏览器本地存储容量不足（已用约 $used 字节，$detail）；请清理历史/收藏或更换浏览器后重试",
                )
            }
        }

        override fun timeout(): Timeout = Timeout.NONE
    }

    companion object {
        const val DEFAULT_KEY_PREFIX: String = "aurorahub-fs:"

        private fun estimatedUsedBytes(storage: Storage, prefix: String): Long {
            var total = 0L
            for (index in 0 until storage.length) {
                val key = storage.key(index) ?: continue
                if (!key.startsWith(prefix)) continue
                val valueLength = storage.getItem(key)?.length ?: 0
                total += (key.length + valueLength) * 2L
            }
            return total
        }
    }
}
