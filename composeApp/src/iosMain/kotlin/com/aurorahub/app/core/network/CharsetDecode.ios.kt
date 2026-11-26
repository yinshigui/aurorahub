package com.aurorahub.app.core.network

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataWithBytes

/**
 * Darwin 平台解码：系统字符集转换有限，UTF-8 之外一律回退 UTF-8。
 * （内置演示源统一 UTF-8；GBK 等仅 Android/Desktop 生效。）
 */
actual fun decodeBytes(bytes: ByteArray, charset: String): String = decodeUtf8(bytes)

private fun decodeUtf8(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""
    val data: NSData = bytes.toNSData()
    val str = NSString.create(data = data, encoding = NSUTF8StringEncoding)
    return str as String? ?: ""
}

private fun ByteArray.toNSData(): NSData = usePinned { pinned ->
    NSData.dataWithBytes(pinned.addressOf(0), size.toULong())
}
