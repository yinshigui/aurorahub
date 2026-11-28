package com.aurorahub.app.core.network

import com.aurorahub.app.core.log.Log
import kotlin.js.JsName

/**
 * 浏览器端字符集解码（R10）。
 *
 * 方案选型：`js("...")` 桥在 Kotlin/Wasm 目标不可用；external 声明又不支持 ByteArray
 * 作为互操作参数（编译期错误："Type 'ByteArray' cannot be used as value parameter type..."）。
 * 因此采用「Kotlin 传 Latin-1 字符串 + 浏览器端 JS 适配函数」：
 * `index.html` 中定义的 `window.auroraDecodeBytes` 用 Uint8Array.from 还原字节后调用
 * 浏览器原生 `TextDecoder`。该外部函数签名只有 String/String?，可在 wasmJs 编译期验证。
 *
 * 兼容策略：标签归一化（gb2312/cp936 → gb18030）；标签不受支持或解码抛错时返回 null，
 * Kotlin 侧回退 UTF-8 并写 `Log.w`，不会导致页面崩溃。
 */
@JsName("auroraDecodeBytes")
external fun decodeWithTextDecoder(latin1: String, label: String): String?

/** 浏览器端解码：UTF-8 走 Kotlin 内建；GBK/Big5 走 TextDecoder；失败回退 UTF-8。 */
actual fun decodeBytes(bytes: ByteArray, charset: String): String {
    if (bytes.isEmpty()) return ""
    val label = normalizeCharset(charset)
    if (label == "utf-8") return bytes.decodeToString()
    return try {
        decodeWithTextDecoder(bytes.toLatin1(), label) ?: run {
            Log.w("Wasm 字符集解码器不支持该标签，已回退 UTF-8：charset=$charset label=$label")
            bytes.decodeToString()
        }
    } catch (error: Throwable) {
        Log.w("Wasm 字符集解码失败，已回退 UTF-8：charset=$charset label=$label", error)
        bytes.decodeToString()
    }
}

/**
 * 归一化常见中文字符集别名；未知标签交回浏览器自行判定，仍失败则回退 UTF-8。
 * 抽出为 internal 便于将来在 wasmJsTest 中覆盖映射规则。
 */
internal fun normalizeCharset(charset: String): String = when (charset.trim().lowercase()) {
    "utf-8", "utf8", "" -> "utf-8"
    "gbk", "gb2312", "gb18030", "cp936", "ms936", "x-gbk" -> "gb18030"
    "big5", "big5-hkscs", "cp950" -> "big5"
    else -> charset.trim().lowercase()
}

/** 把字节逐位映射为 Latin-1 字符，JS 端用 charCodeAt 还原，保证二进制无损。 */
private fun ByteArray.toLatin1(): String = buildString(size) {
    for (byte in this@toLatin1) {
        append((byte.toInt() and 0xFF).toChar())
    }
}
