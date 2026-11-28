package com.aurorahub.app.core.store

/**
 * 平台是否允许同一时刻有多个执行流进入 LocalStore 的同步临界区。
 *
 * WasmJs 只有单线程事件循环：同步代码块内不存在其他执行流能抢到锁，
 * 因此 CAS 失败只可能是同一调用栈重入（回调内再次调用存储写入方法），
 * 可以立即失败而无需等待。JVM / Native 存在真实并发，仍需有限的竞争等待。
 */
internal expect val storeWriteSupportsParallelism: Boolean

/**
 * 当前执行上下文的身份标识，用于区分「同栈重入」与「其他线程竞争」。
 *
 * 必须是同一执行流内稳定、跨执行流不同的对象：JVM 端返回当前 Thread 对象，
 * Wasm 单线程端返回固定标记（该分支不使用 owner 判定），iOS/Native 端返回
 * 每次调用的新对象（不做精确判定，仅靠 5s 安全网避免永久自旋）。
 */
internal expect fun currentWriteOwnerKey(): Any
