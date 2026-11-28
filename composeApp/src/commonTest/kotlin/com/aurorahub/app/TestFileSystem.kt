package com.aurorahub.app

import okio.Buffer
import okio.FileHandle
import okio.FileMetadata
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.Sink
import okio.Source

/**
 * 测试用内存文件系统（commonTest 跨端替身）。
 *
 * 背景：okio 的 `FileSystem.SYSTEM` 在 WasmJs 端不存在，`FakeFileSystem` 也未随
 * wasmJs klib 发布。M4/R11 需要验证版本化迁移与并发写入，因此把原来的「只丢弃写入」
 * 替身升级为真正按路径保存 UTF-8 文本的内存 FS；公开构造方式不变，既有测试仍可直接使用。
 *
 * 未实现的能力（openReadOnly / openReadWrite / symlink）继续抛 UnsupportedOperationException，
 * 一旦有测试误用会立刻暴露，而不是静默给出错误结果。
 */
internal class TestMemoryFileSystem(
    /** 仅测试注入：路径以此结尾时 source() 抛 IOException，用于验证 R11 读取异常兜底。 */
    private val failReadFor: String? = null,
) : FileSystem() {

    /** key = Path.toString()，value = 写入的 UTF-8 文本。 */
    private val files = LinkedHashMap<String, String>()

    override fun canonicalize(path: Path): Path = path

    override fun metadataOrNull(path: Path): FileMetadata? {
        val content = files[path.toString()] ?: return null
        return FileMetadata(isRegularFile = true, size = content.encodeToByteArray().size.toLong())
    }

    override fun list(dir: Path): List<Path> = files.keys.map { it.toPath() }

    override fun listOrNull(dir: Path): List<Path>? = list(dir)

    override fun source(file: Path): Source {
        if (failReadFor != null && file.toString().endsWith(failReadFor)) {
            throw IOException("测试模拟读取失败：$file")
        }
        val content = files[file.toString()] ?: throw IOException("测试文件系统无此文件：$file")
        return Buffer().apply { writeUtf8(content) }
    }

    override fun sink(file: Path, mustCreate: Boolean): Sink {
        if (mustCreate && files.containsKey(file.toString())) {
            throw IOException("测试文件系统文件已存在：$file")
        }
        return MemorySink(file.toString(), files)
    }

    override fun appendingSink(file: Path, mustExist: Boolean): Sink {
        if (mustExist && !files.containsKey(file.toString())) {
            throw IOException("测试文件系统文件不存在：$file")
        }
        val existing = files[file.toString()].orEmpty()
        return MemorySink(file.toString(), files, existing)
    }

    override fun createDirectory(dir: Path, mustCreate: Boolean) = Unit

    override fun atomicMove(source: Path, target: Path) {
        val content = files.remove(source.toString()) ?: throw IOException("测试文件系统文件不存在：$source")
        files[target.toString()] = content
    }

    override fun delete(path: Path, mustExist: Boolean) {
        if (mustExist && !files.containsKey(path.toString())) {
            throw IOException("测试文件系统文件不存在：$path")
        }
        files.remove(path.toString())
    }

    override fun createSymlink(source: Path, target: Path): Unit =
        throw UnsupportedOperationException("TestMemoryFileSystem: createSymlink 不支持")

    override fun openReadOnly(file: Path): FileHandle =
        throw UnsupportedOperationException("TestMemoryFileSystem: openReadOnly 不支持")

    override fun openReadWrite(file: Path, mustCreate: Boolean, mustExist: Boolean): FileHandle =
        throw UnsupportedOperationException("TestMemoryFileSystem: openReadWrite 不支持")

    override fun close() = Unit

    /** 写入先缓存到 Buffer，close 时一次性提交，语义与 okio 文件 Sink 一致。 */
    private class MemorySink(
        private val key: String,
        private val target: MutableMap<String, String>,
        initial: String = "",
    ) : Sink {
        private val buffer = Buffer().apply { writeUtf8(initial) }
        private var closed = false

        override fun write(source: Buffer, byteCount: Long) {
            check(!closed) { "MemorySink 已关闭" }
            source.read(buffer, byteCount)
        }

        override fun flush() = Unit

        override fun close() {
            if (closed) return
            closed = true
            target[key] = buffer.readUtf8()
        }

        override fun timeout(): okio.Timeout = okio.Timeout.NONE
    }
}
