package com.aurorahub.app.core.network

/** 按指定 charset 解码字节（iOS 侧仅支持 UTF-8/ASCII，其余回退 UTF-8） */
expect fun decodeBytes(bytes: ByteArray, charset: String): String
