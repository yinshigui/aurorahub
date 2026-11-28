package com.aurorahub.app.core.store

/** iOS/Native 存在真实并发线程，写临界区需要正常的竞争等待。 */
internal actual val storeWriteSupportsParallelism: Boolean = true

/**
 * Native 端无跨平台线程身份 API，这里每次返回新对象，不做 owner 精确判定；
 * 同栈重入由 LocalStore 的 5 秒安全网截断，正常并发不会误判。
 */
internal actual fun currentWriteOwnerKey(): Any = Any()
