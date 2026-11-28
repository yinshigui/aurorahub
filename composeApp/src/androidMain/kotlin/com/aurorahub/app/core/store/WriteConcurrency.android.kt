package com.aurorahub.app.core.store

/** Android 运行在多线程 JVM 上，写临界区需要正常的竞争等待。 */
internal actual val storeWriteSupportsParallelism: Boolean = true

/** Thread 对象在同一线程内稳定、跨线程不同，可精确识别同栈重入。 */
internal actual fun currentWriteOwnerKey(): Any = java.lang.Thread.currentThread()
