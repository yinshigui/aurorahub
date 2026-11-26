package com.aurorahub.app.core.network

import java.nio.charset.Charset

actual fun decodeBytes(bytes: ByteArray, charset: String): String = try {
    String(bytes, Charset.forName(charset))
} catch (_: Exception) {
    String(bytes, Charsets.UTF_8)
}
