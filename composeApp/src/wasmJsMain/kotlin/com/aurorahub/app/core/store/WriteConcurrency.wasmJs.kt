package com.aurorahub.app.core.store

/** WasmJs 为单线程事件循环，同步临界区内不可能有其他执行流释放锁。 */
internal actual val storeWriteSupportsParallelism: Boolean = false

/** 单线程事件循环只有一个执行上下文；该分支直接按 CAS 失败判定重入，不使用 owner。 */
internal actual fun currentWriteOwnerKey(): Any = Unit
